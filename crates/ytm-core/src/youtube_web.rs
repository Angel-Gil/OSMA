//! Cliente YouTube general (`WEB`) aislado para el Modo YouTube oculto.

use std::collections::HashSet;
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use serde_json::{Value, json};

use crate::auth::AuthSession;
use crate::constants::{
    ANDROID_APP_PROFILE, ANDROID_APP_SDK_VERSION, API_TIMEOUT_SECS, CONSENT_COOKIE, YT_ORIGIN,
};
use crate::error::CoreError;
use crate::models::{ContentLocale, HomeChip, Thumbnail, YoutubeFeed, YoutubeVideoItem};
use crate::parsers::common::{as_slice, parse_duration_label, text_from_runs};

const YT_WEB_API_BASE: &str = "https://www.youtube.com/youtubei/v1";
const YT_WEB_CLIENT_NAME: &str = "WEB";
const YT_WEB_CLIENT_ID: &str = "1";
const YT_WEB_CLIENT_VERSION: &str = "2.20260401.01.00";
const YT_WEB_USER_AGENT: &str =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
const YT_SEARCH_VIDEOS_PARAMS: &str = "EgIQAQ%3D%3D";
const FALLBACK_HOME_QUERY: &str = "tendencias musica juegos tecnologia";

fn current_unix_secs() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|duration| duration.as_secs())
        .unwrap_or(0)
}

fn attach_auth_headers(
    mut request: reqwest::RequestBuilder,
    session: Option<&AuthSession>,
    visitor_data: Option<&str>,
) -> reqwest::RequestBuilder {
    if let Some(auth) = session {
        // No enviar visitorData de music.youtube.com junto a cookies autenticadas de www.youtube.com.
        request = request
            .header("Cookie", auth.raw_cookie())
            .header("X-Origin", YT_ORIGIN)
            .header("X-Goog-AuthUser", "0");
        if let Some(auth_header) = auth.build_authorization_header(YT_ORIGIN, current_unix_secs()) {
            request = request.header("Authorization", auth_header);
        }
    } else {
        if let Some(visitor) = visitor_data.filter(|v| !v.is_empty()) {
            request = request.header("X-Goog-Visitor-Id", visitor);
        }
        request = request.header("Cookie", CONSENT_COOKIE);
    }
    request
}

async fn post_youtube_web(
    http: &reqwest::Client,
    endpoint: &str,
    locale: &ContentLocale,
    session: Option<&AuthSession>,
    visitor_data: Option<&str>,
    body: Value,
) -> Result<Value, CoreError> {
    let mut web_body = body.clone();
    let mut client = json!({
        "clientName": YT_WEB_CLIENT_NAME,
        "clientVersion": YT_WEB_CLIENT_VERSION,
        "hl": locale.hl,
        "gl": locale.gl,
    });
    if session.is_none()
        && let Some(visitor) = visitor_data.filter(|v| !v.is_empty())
    {
        client["visitorData"] = json!(visitor);
    }
    if let Some(map) = web_body.as_object_mut() {
        map.insert("context".to_owned(), json!({ "client": client }));
    }

    let url = format!("{YT_WEB_API_BASE}/{endpoint}?prettyPrint=false");
    let request = http
        .post(&url)
        .header("User-Agent", YT_WEB_USER_AGENT)
        .header("X-YouTube-Client-Name", YT_WEB_CLIENT_ID)
        .header("X-YouTube-Client-Version", YT_WEB_CLIENT_VERSION)
        .header("Origin", YT_ORIGIN)
        .header("Referer", format!("{YT_ORIGIN}/"))
        .timeout(Duration::from_secs(API_TIMEOUT_SECS))
        .json(&web_body);
    let response = attach_auth_headers(request, session, visitor_data)
        .send()
        .await?;

    if response.status().is_success() {
        return Ok(response.json().await?);
    }

    let status = response.status().as_u16();
    log::warn!("YouTube WEB /{endpoint} respondió HTTP {status}; reintentando con ANDROID");
    post_youtube_android(http, endpoint, locale, session, visitor_data, body)
        .await
        .map_err(|_| CoreError::HttpStatus {
            status,
            message: format!("Fallo YouTube WEB /{endpoint}"),
        })
}

async fn post_youtube_android(
    http: &reqwest::Client,
    endpoint: &str,
    locale: &ContentLocale,
    session: Option<&AuthSession>,
    visitor_data: Option<&str>,
    mut body: Value,
) -> Result<Value, CoreError> {
    let mut client = json!({
        "clientName": ANDROID_APP_PROFILE.name,
        "clientVersion": ANDROID_APP_PROFILE.version,
        "androidSdkVersion": ANDROID_APP_SDK_VERSION,
        "hl": locale.hl,
        "gl": locale.gl,
    });
    if session.is_none()
        && let Some(visitor) = visitor_data.filter(|v| !v.is_empty())
    {
        client["visitorData"] = json!(visitor);
    }
    if let Some(map) = body.as_object_mut() {
        map.insert("context".to_owned(), json!({ "client": client }));
    }

    let url = format!("{YT_WEB_API_BASE}/{endpoint}?prettyPrint=false");
    let request = http
        .post(&url)
        .header("User-Agent", ANDROID_APP_PROFILE.user_agent)
        .header("X-YouTube-Client-Name", "3")
        .header("X-YouTube-Client-Version", ANDROID_APP_PROFILE.version)
        .timeout(Duration::from_secs(API_TIMEOUT_SECS))
        .json(&body);
    let response = attach_auth_headers(request, session, visitor_data)
        .send()
        .await?;

    if !response.status().is_success() {
        return Err(CoreError::HttpStatus {
            status: response.status().as_u16(),
            message: format!("Fallo YouTube ANDROID /{endpoint}"),
        });
    }
    Ok(response.json().await?)
}

/// Obtiene el inicio de YouTube general; si `FEwhat_to_watch` anónimo viene vacío,
/// realiza un respaldo con búsqueda de tendencias para evitar una pantalla vacía.
pub async fn fetch_youtube_home(
    http: &reqwest::Client,
    locale: &ContentLocale,
    chip_params: Option<&str>,
    session: Option<&AuthSession>,
    visitor_data: Option<&str>,
) -> Result<YoutubeFeed, CoreError> {
    let mut body = json!({ "browseId": "FEwhat_to_watch" });
    if let Some(params) = chip_params.filter(|raw| !raw.trim().is_empty()) {
        body["params"] = json!(params);
    }

    let mut feed = match post_youtube_web(http, "browse", locale, session, visitor_data, body.clone()).await {
        Ok(payload) => parse_youtube_feed_json(&payload),
        Err(error) => {
            log::warn!("Fallo browse YouTube home: {error}");
            YoutubeFeed {
                chips: Vec::new(),
                videos: Vec::new(),
            }
        }
    };

    if feed.videos.is_empty() && session.is_some() {
        if let Ok(android_payload) =
            post_youtube_android(http, "browse", locale, session, None, body).await
        {
            let android_feed = parse_youtube_feed_json(&android_payload);
            if !android_feed.videos.is_empty() {
                if feed.chips.is_empty() {
                    feed.chips = android_feed.chips;
                }
                feed.videos = android_feed.videos;
            }
        }
    }

    if feed.videos.is_empty() {
        let fallback_videos = search_youtube(http, locale, FALLBACK_HOME_QUERY, session, visitor_data).await?;
        feed.videos = fallback_videos;
    }
    Ok(feed)
}

/// Busca videos en todo YouTube (`params = EgIQAQ%3D%3D` filtra solo videos).
pub async fn search_youtube(
    http: &reqwest::Client,
    locale: &ContentLocale,
    query: &str,
    session: Option<&AuthSession>,
    visitor_data: Option<&str>,
) -> Result<Vec<YoutubeVideoItem>, CoreError> {
    let clean = query.trim();
    if clean.is_empty() {
        return Ok(Vec::new());
    }
    let body = json!({
        "query": clean,
        "params": YT_SEARCH_VIDEOS_PARAMS,
    });
    let payload = post_youtube_web(http, "search", locale, session, visitor_data, body).await?;
    Ok(parse_youtube_search_json(&payload))
}

/// Obtiene videos relacionados y siguientes para reproducción continua.
pub async fn fetch_youtube_related(
    http: &reqwest::Client,
    locale: &ContentLocale,
    video_id: &str,
    session: Option<&AuthSession>,
    visitor_data: Option<&str>,
) -> Result<Vec<YoutubeVideoItem>, CoreError> {
    let body = json!({ "videoId": video_id });
    let payload = post_youtube_web(http, "next", locale, session, visitor_data, body).await?;
    Ok(parse_youtube_related_json(&payload, video_id))
}

pub fn parse_youtube_feed_json(payload: &Value) -> YoutubeFeed {
    let mut chips = Vec::new();
    let mut videos = Vec::new();
    let mut seen_chips = HashSet::new();
    let mut seen_videos = HashSet::new();
    collect_chips(payload, &mut chips, &mut seen_chips);
    collect_videos(payload, &mut videos, &mut seen_videos, None);
    YoutubeFeed { chips, videos }
}

pub fn parse_youtube_search_json(payload: &Value) -> Vec<YoutubeVideoItem> {
    let mut videos = Vec::new();
    let mut seen = HashSet::new();
    collect_videos(payload, &mut videos, &mut seen, None);
    videos
}

pub fn parse_youtube_related_json(payload: &Value, current_video_id: &str) -> Vec<YoutubeVideoItem> {
    let mut videos = Vec::new();
    let mut seen = HashSet::new();
    let secondary_web =
        &payload["contents"]["twoColumnWatchNextResults"]["secondaryResults"]["secondaryResults"]["results"];
    let secondary_android =
        &payload["contents"]["singleColumnWatchNextResults"]["results"]["results"]["contents"];
    if secondary_web.is_array() {
        collect_videos(secondary_web, &mut videos, &mut seen, Some(current_video_id));
    }
    if videos.is_empty() && secondary_android.is_array() {
        collect_videos(secondary_android, &mut videos, &mut seen, Some(current_video_id));
    }
    if videos.is_empty() {
        collect_videos(payload, &mut videos, &mut seen, Some(current_video_id));
    }
    videos
}

fn collect_chips(node: &Value, out: &mut Vec<HomeChip>, seen: &mut HashSet<String>) {
    match node {
        Value::Object(map) => {
            if let Some(chip) = map.get("chipCloudChipRenderer")
                && let Some(title) = text_from_runs(&chip["text"])
                && let Some(params) = chip["navigationEndpoint"]["continuationCommand"]["token"]
                    .as_str()
                    .or_else(|| chip["navigationEndpoint"]["browseEndpoint"]["params"].as_str())
                    .filter(|s| !s.is_empty())
                && seen.insert(params.to_owned())
            {
                out.push(HomeChip {
                    title,
                    params: params.to_owned(),
                });
            }
            for child in map.values() {
                collect_chips(child, out, seen);
            }
        }
        Value::Array(items) => {
            for item in items {
                collect_chips(item, out, seen);
            }
        }
        _ => {}
    }
}

fn collect_videos(
    node: &Value,
    out: &mut Vec<YoutubeVideoItem>,
    seen: &mut HashSet<String>,
    exclude_id: Option<&str>,
) {
    match node {
        Value::Object(map) => {
            if let Some(renderer) = map
                .get("videoRenderer")
                .or_else(|| map.get("compactVideoRenderer"))
                .or_else(|| map.get("videoWithContextRenderer"))
                && let Some(video) = parse_video_renderer(renderer)
                && exclude_id.is_none_or(|id| id != video.video_id)
                && seen.insert(video.video_id.clone())
            {
                out.push(video);
            }
            if let Some(lockup) = map.get("lockupViewModel")
                && let Some(video) = parse_lockup_video(lockup)
                && exclude_id.is_none_or(|id| id != video.video_id)
                && seen.insert(video.video_id.clone())
            {
                out.push(video);
            }
            for child in map.values() {
                collect_videos(child, out, seen, exclude_id);
            }
        }
        Value::Array(items) => {
            for item in items {
                collect_videos(item, out, seen, exclude_id);
            }
        }
        _ => {}
    }
}

fn parse_video_renderer(renderer: &Value) -> Option<YoutubeVideoItem> {
    let video_id = renderer["videoId"].as_str()?.trim();
    if video_id.is_empty() {
        return None;
    }
    let title = text_from_runs(&renderer["title"])
        .or_else(|| text_from_runs(&renderer["headline"]))?;
    let channel_node = &renderer["ownerText"];
    let fallback_channel = &renderer["shortBylineText"];
    let channel_name = text_from_runs(channel_node)
        .or_else(|| text_from_runs(fallback_channel))
        .unwrap_or_else(|| "YouTube".to_owned());
    let channel_id = channel_node["runs"][0]["navigationEndpoint"]["browseEndpoint"]["browseId"]
        .as_str()
        .or_else(|| fallback_channel["runs"][0]["navigationEndpoint"]["browseEndpoint"]["browseId"].as_str())
        .filter(|s| !s.is_empty())
        .map(str::to_owned);
    let views_text = text_from_runs(&renderer["shortViewCountText"])
        .or_else(|| text_from_runs(&renderer["viewCountText"]))
        .unwrap_or_default();
    let published_text = text_from_runs(&renderer["publishedTimeText"]).unwrap_or_default();
    let duration_text = text_from_runs(&renderer["lengthText"]).unwrap_or_default();
    let duration_seconds = parse_duration_label(&duration_text);
    let thumbnails = extract_raw_thumbnails(&renderer["thumbnail"]["thumbnails"]);

    Some(YoutubeVideoItem {
        video_id: video_id.to_owned(),
        title,
        channel_name,
        channel_id,
        views_text,
        published_text,
        duration_seconds,
        duration_text,
        thumbnails: fallback_thumbnails(thumbnails, video_id),
    })
}

fn parse_lockup_video(lockup: &Value) -> Option<YoutubeVideoItem> {
    let video_id = lockup["contentId"].as_str()?.trim();
    if video_id.len() != 11 {
        return None;
    }
    let content_type = lockup["contentType"].as_str().unwrap_or_default();
    if !content_type.is_empty() && !content_type.contains("VIDEO") {
        return None;
    }
    let meta = &lockup["metadata"]["lockupMetadataViewModel"];
    let title = meta["title"]["content"].as_str()?.trim();
    if title.is_empty() {
        return None;
    }
    let rows = as_slice(&meta["metadata"]["contentMetadataViewModel"]["metadataRows"]);
    let channel_name = rows
        .first()
        .and_then(|r| as_slice(&r["metadataParts"]).first())
        .and_then(|p| p["text"]["content"].as_str())
        .unwrap_or("YouTube")
        .to_owned();
    let second_parts = rows.get(1).map(|r| as_slice(&r["metadataParts"])).unwrap_or_default();
    let views_text = second_parts
        .first()
        .and_then(|p| p["text"]["content"].as_str())
        .unwrap_or_default()
        .to_owned();
    let published_text = second_parts
        .get(1)
        .and_then(|p| p["text"]["content"].as_str())
        .unwrap_or_default()
        .to_owned();

    let duration_text = find_badge_duration(&lockup["contentImage"]).unwrap_or_default();
    let duration_seconds = parse_duration_label(&duration_text);
    let raw_thumbs = &lockup["contentImage"]["thumbnailViewModel"]["image"]["sources"];
    let thumbnails = extract_raw_thumbnails(raw_thumbs);

    Some(YoutubeVideoItem {
        video_id: video_id.to_owned(),
        title: title.to_owned(),
        channel_name,
        channel_id: None,
        views_text,
        published_text,
        duration_seconds,
        duration_text,
        thumbnails: fallback_thumbnails(thumbnails, video_id),
    })
}

fn find_badge_duration(node: &Value) -> Option<String> {
    match node {
        Value::Object(map) => {
            if let Some(text) = map
                .get("thumbnailBadgeViewModel")
                .and_then(|b| b["text"].as_str())
                .map(str::trim)
                .filter(|t| t.contains(':'))
            {
                return Some(text.to_owned());
            }
            for child in map.values() {
                if let Some(found) = find_badge_duration(child) {
                    return Some(found);
                }
            }
            None
        }
        Value::Array(items) => items.iter().find_map(find_badge_duration),
        _ => None,
    }
}

fn extract_raw_thumbnails(node: &Value) -> Vec<Thumbnail> {
    as_slice(node)
        .iter()
        .filter_map(|item| {
            let url = item["url"].as_str()?.trim();
            if url.is_empty() {
                return None;
            }
            let normalized = if url.starts_with("//") {
                format!("https:{url}")
            } else {
                url.to_owned()
            };
            Some(Thumbnail {
                url: normalized,
                width: item["width"].as_u64().unwrap_or(0) as u32,
                height: item["height"].as_u64().unwrap_or(0) as u32,
            })
        })
        .collect()
}

fn fallback_thumbnails(mut list: Vec<Thumbnail>, video_id: &str) -> Vec<Thumbnail> {
    if list.is_empty() {
        list.push(Thumbnail {
            url: format!("https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"),
            width: 480,
            height: 360,
        });
    }
    list
}
