//! Cliente `WEB_REMIX` para `music.youtube.com` con cache de `visitorData` y version.

use std::path::PathBuf;
use std::sync::{Arc, RwLock};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};
use serde_json::{Value, json};
use tokio::sync::Mutex;

use crate::auth::AuthSession;
use crate::constants::{
    API_TIMEOUT_SECS, CACHE_FILE_NAME, CONSENT_COOKIE, WEB_CACHE_TTL_SECS,
    WEB_REMIX_CLIENT_ID, WEB_REMIX_CLIENT_NAME, WEB_REMIX_FALLBACK_VERSION,
    WEB_REMIX_USER_AGENT, WEB_RETRY_BACKOFF_SECS, YTM_API_BASE, YTM_ORIGIN,
};
use crate::error::CoreError;
use crate::models::ContentLocale;

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
struct CachedWebMetadata {
    version: String,
    visitor_data: String,
    fetched_at_secs: u64,
}

/// Gestiona la sesion anonima de YouTube Music y las peticiones POST a InnerTube.
pub struct WebRemixClient {
    http: reqwest::Client,
    cache_file: Option<PathBuf>,
    locale: RwLock<ContentLocale>,
    session: RwLock<Option<AuthSession>>,
    metadata: Mutex<Option<CachedWebMetadata>>,
    last_failed_secs: Mutex<Option<u64>>,
}

impl WebRemixClient {
    /// Crea un cliente cargando metadatos previos desde `cache_dir` si existen.
    pub fn new(http: reqwest::Client, cache_dir: Option<PathBuf>, locale: ContentLocale) -> Arc<Self> {
        let cache_file = cache_dir.map(|dir| {
            let _ = std::fs::create_dir_all(&dir);
            dir.join(CACHE_FILE_NAME)
        });
        let initial_metadata = cache_file
            .as_ref()
            .and_then(|path| std::fs::read(path).ok())
            .and_then(|bytes| serde_json::from_slice::<CachedWebMetadata>(&bytes).ok());

        Arc::new(Self {
            http,
            cache_file,
            locale: RwLock::new(locale),
            session: RwLock::new(None),
            metadata: Mutex::new(initial_metadata),
            last_failed_secs: Mutex::new(None),
        })
    }

    /// Establece o limpia la sesion por cookies. Nunca registra las cookies en logs.
    pub fn set_cookie_session(&self, cookie: Option<String>) -> bool {
        let parsed = cookie
            .as_deref()
            .map(str::trim)
            .filter(|raw| !raw.is_empty())
            .map(AuthSession::from_cookie_header)
            .filter(AuthSession::is_authenticated);
        let authenticated = parsed.is_some();
        if let Ok(mut guard) = self.session.write() {
            *guard = parsed;
        }
        authenticated
    }

    pub fn is_signed_in(&self) -> bool {
        self.session
            .read()
            .map(|guard| guard.as_ref().is_some_and(AuthSession::is_authenticated))
            .unwrap_or(false)
    }

    pub fn auth_session(&self) -> Option<AuthSession> {
        self.session.read().ok().and_then(|guard| guard.clone())
    }

    pub fn set_locale(&self, locale: ContentLocale) {
        if let Ok(mut guard) = self.locale.write() {
            *guard = locale;
        }
    }

    pub fn locale(&self) -> ContentLocale {
        self.locale
            .read()
            .map(|guard| guard.clone())
            .unwrap_or_default()
    }

    /// Devuelve `visitorData` vigente, refrescandolo si expiro o si `force_refresh` es true.
    pub async fn visitor_data(&self, force_refresh: bool) -> Result<String, CoreError> {
        let metadata = self.get_or_refresh_metadata(force_refresh).await;
        if !metadata.visitor_data.is_empty() {
            return Ok(metadata.visitor_data);
        }

        // Respaldo liviano cuando la pagina HTML no entrega visitorData directo.
        let response = self
            .post_endpoint_with_metadata(
                "music/get_search_suggestions",
                json!({ "input": "" }),
                &metadata,
            )
            .await?;
        let extracted = extract_response_visitor(&response).unwrap_or_default();
        if extracted.is_empty() {
            return Err(CoreError::Parse(
                "No se pudo obtener visitorData de YouTube Music".to_owned(),
            ));
        }

        let updated = CachedWebMetadata {
            version: non_empty_version(&metadata.version),
            visitor_data: extracted.clone(),
            fetched_at_secs: current_unix_secs(),
        };
        self.store_metadata(updated).await;
        Ok(extracted)
    }

    /// Ejecuta una llamada POST a `/youtubei/v1/<endpoint>` con contexto `WEB_REMIX`.
    pub async fn post_endpoint(&self, endpoint: &str, body: Value) -> Result<Value, CoreError> {
        let metadata = self.get_or_refresh_metadata(false).await;
        self.post_endpoint_with_metadata(endpoint, body, &metadata)
            .await
    }

    async fn post_endpoint_with_metadata(
        &self,
        endpoint: &str,
        mut body: Value,
        metadata: &CachedWebMetadata,
    ) -> Result<Value, CoreError> {
        let locale = self.locale();
        let version = non_empty_version(&metadata.version);
        if let Some(object) = body.as_object_mut() {
            let mut client_context = serde_json::Map::new();
            client_context.insert("clientName".to_owned(), json!(WEB_REMIX_CLIENT_NAME));
            client_context.insert("clientVersion".to_owned(), json!(version));
            client_context.insert("hl".to_owned(), json!(locale.hl));
            client_context.insert("gl".to_owned(), json!(locale.gl));
            if !metadata.visitor_data.is_empty() {
                client_context.insert("visitorData".to_owned(), json!(metadata.visitor_data));
            }
            object.insert(
                "context".to_owned(),
                json!({ "client": Value::Object(client_context) }),
            );
        }

        let url = format!("{YTM_API_BASE}/{endpoint}?prettyPrint=false");
        let active_session = self
            .session
            .read()
            .ok()
            .and_then(|guard| guard.clone());
        let mut request = self
            .http
            .post(&url)
            .header("User-Agent", WEB_REMIX_USER_AGENT)
            .header("Origin", YTM_ORIGIN)
            .header("Referer", format!("{YTM_ORIGIN}/"))
            .header("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
            .header("X-YouTube-Client-Version", &version)
            .timeout(Duration::from_secs(API_TIMEOUT_SECS))
            .json(&body);

        if let Some(session) = active_session
            && let Some(auth_header) =
                session.build_authorization_header(YTM_ORIGIN, current_unix_secs())
        {
            request = request
                .header("Cookie", session.raw_cookie())
                .header("Authorization", auth_header)
                .header("X-Goog-AuthUser", "0");
        } else {
            request = request.header("Cookie", CONSENT_COOKIE);
        }

        if !metadata.visitor_data.is_empty() {
            request = request.header("X-Goog-Visitor-Id", &metadata.visitor_data);
        }

        let response = request.send().await?;
        let status = response.status();
        if !status.is_success() {
            let text = response.text().await.unwrap_or_default();
            return Err(CoreError::HttpStatus {
                status: status.as_u16(),
                message: truncate_error_text(&text),
            });
        }

        let json_value: Value = response.json().await?;
        if metadata.visitor_data.is_empty()
            && let Some(visitor) = extract_response_visitor(&json_value)
        {
            self.store_metadata(CachedWebMetadata {
                version,
                visitor_data: visitor,
                fetched_at_secs: current_unix_secs(),
            })
            .await;
        }
        Ok(json_value)
    }

    async fn get_or_refresh_metadata(&self, force_refresh: bool) -> CachedWebMetadata {
        let now = current_unix_secs();
        let current = self.metadata.lock().await.clone();
        let is_stale = current.as_ref().is_none_or(|cached| {
            force_refresh
                || cached.visitor_data.is_empty()
                || now.saturating_sub(cached.fetched_at_secs) > WEB_CACHE_TTL_SECS
        });

        if !is_stale && let Some(cached) = current {
            return cached;
        }

        let last_fail = *self.last_failed_secs.lock().await;
        let in_backoff = !force_refresh
            && last_fail.is_some_and(|ts| now.saturating_sub(ts) < WEB_RETRY_BACKOFF_SECS);
        if in_backoff {
            return current.unwrap_or_else(fallback_metadata);
        }

        match self.fetch_web_metadata().await {
            Ok(fetched) => {
                self.store_metadata(fetched.clone()).await;
                *self.last_failed_secs.lock().await = None;
                fetched
            }
            Err(error) => {
                log::warn!("No se pudo leer metadata web de YouTube Music: {error}");
                *self.last_failed_secs.lock().await = Some(current_unix_secs());
                current.unwrap_or_else(fallback_metadata)
            }
        }
    }

    async fn fetch_web_metadata(&self) -> Result<CachedWebMetadata, CoreError> {
        let response = self
            .http
            .get(YTM_ORIGIN)
            .header("User-Agent", WEB_REMIX_USER_AGENT)
            .header("Cookie", CONSENT_COOKIE)
            .header("Accept-Language", "en-US,en;q=0.9")
            .timeout(Duration::from_secs(API_TIMEOUT_SECS))
            .send()
            .await?;

        let status = response.status();
        if !status.is_success() {
            return Err(CoreError::HttpStatus {
                status: status.as_u16(),
                message: "Fallo al cargar la pagina principal".to_owned(),
            });
        }

        let cookie_visitor = response
            .headers()
            .get_all("set-cookie")
            .iter()
            .find_map(|header| {
                let raw = header.to_str().ok()?;
                let value = raw.strip_prefix("__Secure-YEC=")?.split(';').next()?;
                (!value.is_empty()).then(|| value.to_owned())
            });

        let html = response.text().await?;
        let visitor_data = cookie_visitor
            .or_else(|| slice_between(&html, "\"VISITOR_DATA\":\"", "\"").map(str::to_owned))
            .unwrap_or_default();
        let version = slice_between(&html, "\"INNERTUBE_CLIENT_VERSION\":\"", "\"")
            .or_else(|| slice_between(&html, "\"INNERTUBE_CONTEXT_CLIENT_VERSION\":\"", "\""))
            .unwrap_or(WEB_REMIX_FALLBACK_VERSION)
            .to_owned();

        if visitor_data.is_empty() {
            return Err(CoreError::Parse("La pagina no incluyo visitorData".to_owned()));
        }

        Ok(CachedWebMetadata {
            version,
            visitor_data,
            fetched_at_secs: current_unix_secs(),
        })
    }

    async fn store_metadata(&self, metadata: CachedWebMetadata) {
        if let Some(path) = &self.cache_file
            && let Ok(encoded) = serde_json::to_vec(&metadata)
        {
            let _ = std::fs::write(path, encoded);
        }
        *self.metadata.lock().await = Some(metadata);
    }
}

fn fallback_metadata() -> CachedWebMetadata {
    CachedWebMetadata {
        version: WEB_REMIX_FALLBACK_VERSION.to_owned(),
        visitor_data: String::new(),
        fetched_at_secs: 0,
    }
}

fn non_empty_version(version: &str) -> String {
    if version.is_empty() {
        WEB_REMIX_FALLBACK_VERSION.to_owned()
    } else {
        version.to_owned()
    }
}

fn slice_between<'a>(haystack: &'a str, start_marker: &str, end_marker: &str) -> Option<&'a str> {
    let start_index = haystack.find(start_marker)? + start_marker.len();
    let rest = &haystack[start_index..];
    let end_index = rest.find(end_marker)?;
    Some(&rest[..end_index])
}

fn extract_response_visitor(value: &Value) -> Option<String> {
    value["responseContext"]["visitorData"]
        .as_str()
        .filter(|text| !text.is_empty())
        .map(str::to_owned)
}

fn truncate_error_text(raw: &str) -> String {
    raw.split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .chars()
        .take(200)
        .collect()
}

pub(crate) fn current_unix_secs() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|duration| duration.as_secs())
        .unwrap_or(0)
}
