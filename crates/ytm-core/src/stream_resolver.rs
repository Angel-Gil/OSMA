//! Resolucion de audio con sonda preventiva de 1 MiB y failover automatico multi-cliente.

use std::collections::HashMap;
use std::sync::Mutex;
use std::sync::atomic::{AtomicBool, Ordering};
use std::time::{Duration, Instant};

use serde_json::Value;

use crate::constants::{
    ANDROID_APP_PROFILE, ClientProfile, IOS_APP_PROFILE, IOS_PRODUCER_PROFILE, ONE_MIB_OFFSET,
    ONE_MIB_PROBE_END, PROBE_TIMEOUT_SECS, REFUSAL_TTL_SECS, VISIONOS_PROFILE,
};
use crate::error::CoreError;
use crate::models::{
    AudioQuality, ResolvedStream, ResolvedVideoStream, StreamSourceKind, VideoCodecPreference,
};
use crate::player_clients::{
    extract_adaptive_mp4_video, extract_adaptive_video_with_options, extract_hls_audio_playlist,
    extract_hls_master_video, extract_muxed_mp4_video, extract_progressive_audio,
    fetch_client_visitor_data, fetch_player_response,
};
use crate::web_remix::WebRemixClient;

/// Resultado de probar si `googlevideo` permite leer mas alla de 1 MiB.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ProbeOutcome {
    Allowed,
    RefusedAtOneMib,
    Inconclusive,
}

/// Mantiene el estado por sesion/red sobre si los archivos progresivos sufren corte de 1 MiB
/// y cachea `visitorData` aislado por perfil de cliente para evitar `LOGIN_REQUIRED`.
pub struct StreamResolver {
    visionos_file_cutoff: AtomicBool,
    one_mib_probed: AtomicBool,
    refusals: Mutex<HashMap<(String, StreamSourceKind), Instant>>,
    client_visitors: Mutex<HashMap<&'static str, String>>,
}

impl Default for StreamResolver {
    fn default() -> Self {
        Self::new()
    }
}

impl StreamResolver {
    pub fn new() -> Self {
        Self {
            visionos_file_cutoff: AtomicBool::new(false),
            one_mib_probed: AtomicBool::new(false),
            refusals: Mutex::new(HashMap::new()),
            client_visitors: Mutex::new(HashMap::new()),
        }
    }

    pub fn is_visionos_file_cutoff(&self) -> bool {
        self.visionos_file_cutoff.load(Ordering::Relaxed)
    }

    /// Compatibilidad con llamadas existentes en calidad alta.
    pub async fn resolve_stream(
        &self,
        http: &reqwest::Client,
        _web_client: &WebRemixClient,
        video_id: &str,
    ) -> Result<ResolvedStream, CoreError> {
        self.resolve_stream_with_quality(http, video_id, AudioQuality::High)
            .await
    }

    /// Cascada: VisionOS -> iOS App -> iOS Producer -> Android App usando visitorData propio.
    pub async fn resolve_stream_with_quality(
        &self,
        http: &reqwest::Client,
        video_id: &str,
        quality: AudioQuality,
    ) -> Result<ResolvedStream, CoreError> {
        let mut last_error: Option<CoreError> = None;

        if let Some(stream) = self
            .try_profile_with_hls(
                http,
                video_id,
                &VISIONOS_PROFILE,
                StreamSourceKind::VisionOsProgressive,
                StreamSourceKind::VisionOsHls,
                quality,
                true,
                &mut last_error,
            )
            .await
        {
            return Ok(stream);
        }

        if let Some(stream) = self
            .try_profile_with_hls(
                http,
                video_id,
                &IOS_APP_PROFILE,
                StreamSourceKind::IosAppProgressive,
                StreamSourceKind::IosAppHls,
                quality,
                false,
                &mut last_error,
            )
            .await
        {
            return Ok(stream);
        }

        if let Some(stream) = self
            .try_profile_with_hls(
                http,
                video_id,
                &IOS_APP_PROFILE,
                StreamSourceKind::IosAppProgressive,
                StreamSourceKind::IosAppHls,
                quality,
                true,
                &mut last_error,
            )
            .await
        {
            return Ok(stream);
        }

        if let Some(stream) = self
            .try_profile_with_hls(
                http,
                video_id,
                &IOS_PRODUCER_PROFILE,
                StreamSourceKind::IosProducerProgressive,
                StreamSourceKind::IosProducerHls,
                quality,
                true,
                &mut last_error,
            )
            .await
        {
            return Ok(stream);
        }

        if let Some(stream) = self
            .try_progressive_only(
                http,
                video_id,
                &ANDROID_APP_PROFILE,
                StreamSourceKind::AndroidAppProgressive,
                quality,
                "",
                &mut last_error,
            )
            .await
        {
            return Ok(stream);
        }

        Err(last_error.unwrap_or_else(|| {
            CoreError::StreamUnavailable(format!("Sin fuentes reproducibles para {video_id}"))
        }))
    }

    /// Registra un rechazo 403/416 reportado por ExoPlayer y promueve HLS de inmediato.
    pub fn report_stream_refused(&self, video_id: &str, source_kind: StreamSourceKind) {
        if source_kind == StreamSourceKind::VisionOsProgressive {
            self.visionos_file_cutoff.store(true, Ordering::Relaxed);
            self.one_mib_probed.store(true, Ordering::Relaxed);
        }
        if let Ok(mut map) = self.refusals.lock() {
            map.insert((video_id.to_owned(), source_kind), Instant::now());
        }
    }

    /// Reinicia el estado de sonda y visitorData cuando cambia la red (Wi-Fi <-> datos).
    pub fn reset_network_state(&self) {
        self.visionos_file_cutoff.store(false, Ordering::Relaxed);
        self.one_mib_probed.store(false, Ordering::Relaxed);
        if let Ok(mut visitors) = self.client_visitors.lock() {
            visitors.clear();
        }
    }

    pub fn is_refused(&self, video_id: &str, source_kind: StreamSourceKind) -> bool {
        let Ok(mut map) = self.refusals.lock() else {
            return false;
        };
        let ttl = Duration::from_secs(REFUSAL_TTL_SECS);
        map.retain(|_, recorded_at| recorded_at.elapsed() < ttl);
        map.contains_key(&(video_id.to_owned(), source_kind))
    }

    async fn visitor_for_profile(
        &self,
        http: &reqwest::Client,
        profile: &ClientProfile,
        force_refresh: bool,
    ) -> String {
        if !force_refresh
            && let Ok(map) = self.client_visitors.lock()
            && let Some(cached) = map.get(profile.name)
        {
            return cached.clone();
        }
        let fetched = fetch_client_visitor_data(http, profile)
            .await
            .unwrap_or_default();
        if !fetched.is_empty()
            && let Ok(mut map) = self.client_visitors.lock()
        {
            map.insert(profile.name, fetched.clone());
        }
        fetched
    }

    #[allow(clippy::too_many_arguments)]
    async fn try_profile_with_hls(
        &self,
        http: &reqwest::Client,
        video_id: &str,
        profile: &ClientProfile,
        progressive_kind: StreamSourceKind,
        hls_kind: StreamSourceKind,
        quality: AudioQuality,
        use_own_visitor: bool,
        last_error: &mut Option<CoreError>,
    ) -> Option<ResolvedStream> {
        let player_json = match self
            .fetch_player(http, video_id, profile, use_own_visitor)
            .await
        {
            Ok(json) => json,
            Err(error) => {
                log::warn!("Fallo /player {} para {video_id}: {error}", profile.name);
                *last_error = Some(error);
                return None;
            }
        };

        if let Some(stream) = self
            .try_progressive_from_json(http, &player_json, video_id, progressive_kind, quality)
            .await
        {
            return Some(stream);
        }

        if !self.is_refused(video_id, hls_kind) {
            match extract_hls_audio_playlist(http, &player_json, video_id, profile, hls_kind, quality).await {
                Ok(hls_stream) => return Some(hls_stream),
                Err(error) => {
                    log::warn!("Fallo HLS {} para {video_id}: {error}", profile.name);
                    *last_error = Some(error);
                }
            }
        }
        None
    }

    #[allow(clippy::too_many_arguments)]
    async fn try_progressive_only(
        &self,
        http: &reqwest::Client,
        video_id: &str,
        profile: &ClientProfile,
        source_kind: StreamSourceKind,
        quality: AudioQuality,
        visitor_data: &str,
        last_error: &mut Option<CoreError>,
    ) -> Option<ResolvedStream> {
        if self.is_refused(video_id, source_kind) {
            return None;
        }
        let player_json = match fetch_player_response(http, video_id, visitor_data, profile).await {
            Ok(json) => json,
            Err(error) => {
                log::warn!("Fallo /player {} para {video_id}: {error}", profile.name);
                *last_error = Some(error);
                return None;
            }
        };
        let stream = match extract_progressive_audio(&player_json, video_id, source_kind, quality) {
            Ok(item) => item,
            Err(error) => {
                *last_error = Some(error);
                return None;
            }
        };
        if probe_past_one_mib(http, &stream).await == ProbeOutcome::RefusedAtOneMib {
            *last_error = Some(CoreError::StreamUnavailable(format!(
                "{} rechazado tras 1 MiB",
                profile.name
            )));
            return None;
        }
        Some(stream)
    }

    async fn fetch_player(
        &self,
        http: &reqwest::Client,
        video_id: &str,
        profile: &ClientProfile,
        use_own_visitor: bool,
    ) -> Result<Value, CoreError> {
        if !use_own_visitor {
            return fetch_player_response(http, video_id, "", profile).await;
        }
        let visitor_data = self.visitor_for_profile(http, profile, false).await;
        match fetch_player_response(http, video_id, &visitor_data, profile).await {
            Ok(json) if json["streamingData"].is_object() => Ok(json),
            _ => {
                let fresh_visitor = self.visitor_for_profile(http, profile, true).await;
                fetch_player_response(http, video_id, &fresh_visitor, profile).await
            }
        }
    }

    /// Resuelve un stream de video para reproduccion priorizando HLS maestro adaptativo.
    pub async fn resolve_video_stream(
        &self,
        http: &reqwest::Client,
        video_id: &str,
        max_height: u32,
    ) -> Result<ResolvedVideoStream, CoreError> {
        self.resolve_video_stream_with_options(
            http,
            video_id,
            max_height,
            VideoCodecPreference::Auto,
            None,
        )
        .await
    }

    /// Resuelve video priorizando siempre HLS (`hlsManifestUrl`) para evitar HTTP 403 en 1 MiB
    /// y congelamientos al adelantar/retroceder; códec y pista de audio se aplican en ExoPlayer.
    pub async fn resolve_video_stream_with_options(
        &self,
        http: &reqwest::Client,
        video_id: &str,
        max_height: u32,
        codec_pref: VideoCodecPreference,
        preferred_audio_track_id: Option<&str>,
    ) -> Result<ResolvedVideoStream, CoreError> {
        let profiles: &[(&ClientProfile, bool)] = &[
            (&VISIONOS_PROFILE, true),
            (&IOS_APP_PROFILE, false),
            (&IOS_PRODUCER_PROFILE, true),
            (&ANDROID_APP_PROFILE, true),
        ];
        let mut last_error: Option<CoreError> = None;
        let mut fallback_streams: Vec<ResolvedVideoStream> = Vec::new();

        for &(profile, use_visitor) in profiles {
            let player_json = match self.fetch_player(http, video_id, profile, use_visitor).await {
                Ok(json) => json,
                Err(error) => {
                    log::warn!("Fallo /player video {} para {video_id}: {error}", profile.name);
                    last_error = Some(error);
                    continue;
                }
            };

            match extract_hls_master_video(&player_json, video_id, profile) {
                Ok(hls_stream) => return Ok(hls_stream),
                Err(error) => last_error = Some(error),
            }

            if let Ok(adaptive) = extract_adaptive_video_with_options(
                &player_json,
                video_id,
                profile,
                max_height,
                codec_pref,
                preferred_audio_track_id,
            ) {
                fallback_streams.push(adaptive);
            } else if let Ok(muxed) = extract_muxed_mp4_video(&player_json, video_id, profile) {
                fallback_streams.push(muxed);
            }
        }

        // Si ningún perfil ofreció HLS, usar un fallback que supere la sonda de 1 MiB.
        for candidate in &fallback_streams {
            let probe_target = ResolvedStream {
                video_id: candidate.video_id.clone(),
                url: candidate.url.clone(),
                user_agent: candidate.user_agent.clone(),
                is_hls: false,
                source_kind: StreamSourceKind::VisionOsProgressive,
                mime_type: candidate.mime_type.clone(),
                itag: 0,
                bitrate_bps: None,
                content_length: candidate.content_length,
                duration_ms: candidate.duration_ms,
                loudness_db: candidate.loudness_db,
            };
            if probe_past_one_mib(http, &probe_target).await != ProbeOutcome::RefusedAtOneMib {
                return Ok(candidate.clone());
            }
        }

        fallback_streams.into_iter().next().ok_or_else(|| {
            last_error.unwrap_or_else(|| {
                CoreError::StreamUnavailable("No se encontró stream de video disponible".to_owned())
            })
        })
    }

    /// Resuelve un stream de video para descarga MP4 priorizando H.264 adaptativo + AAC.
    pub async fn resolve_video_download_stream(
        &self,
        http: &reqwest::Client,
        video_id: &str,
        max_height: u32,
    ) -> Result<ResolvedVideoStream, CoreError> {
        self.resolve_video_internal(http, video_id, max_height, true)
            .await
    }

    async fn resolve_video_internal(
        &self,
        http: &reqwest::Client,
        video_id: &str,
        max_height: u32,
        prefer_mp4_download: bool,
    ) -> Result<ResolvedVideoStream, CoreError> {
        let profiles: &[(&ClientProfile, bool)] = &[
            (&VISIONOS_PROFILE, true),
            (&IOS_APP_PROFILE, false),
            (&IOS_PRODUCER_PROFILE, true),
            (&ANDROID_APP_PROFILE, true),
        ];
        let mut last_error: Option<CoreError> = None;

        for &(profile, use_visitor) in profiles {
            let player_json = match self.fetch_player(http, video_id, profile, use_visitor).await {
                Ok(json) => json,
                Err(error) => {
                    log::warn!("Fallo /player video {} para {video_id}: {error}", profile.name);
                    last_error = Some(error);
                    continue;
                }
            };

            let picked = if prefer_mp4_download {
                extract_adaptive_mp4_video(&player_json, video_id, profile, max_height)
                    .or_else(|_| extract_muxed_mp4_video(&player_json, video_id, profile))
                    .or_else(|_| extract_hls_master_video(&player_json, video_id, profile))
            } else {
                extract_hls_master_video(&player_json, video_id, profile)
                    .or_else(|_| {
                        extract_adaptive_mp4_video(&player_json, video_id, profile, max_height)
                    })
                    .or_else(|_| extract_muxed_mp4_video(&player_json, video_id, profile))
            };

            match picked {
                Ok(stream) => return Ok(stream),
                Err(error) => last_error = Some(error),
            }
        }

        Err(last_error.unwrap_or_else(|| {
            CoreError::StreamUnavailable("No se encontró stream de video disponible".to_owned())
        }))
    }

    async fn try_progressive_from_json(
        &self,
        http: &reqwest::Client,
        player_json: &Value,
        video_id: &str,
        source_kind: StreamSourceKind,
        quality: AudioQuality,
    ) -> Option<ResolvedStream> {
        let is_visionos = source_kind == StreamSourceKind::VisionOsProgressive;
        if (is_visionos && self.is_visionos_file_cutoff()) || self.is_refused(video_id, source_kind) {
            return None;
        }

        let candidate = extract_progressive_audio(player_json, video_id, source_kind, quality).ok()?;
        if is_visionos && self.one_mib_probed.load(Ordering::Relaxed) {
            return Some(candidate);
        }

        match probe_past_one_mib(http, &candidate).await {
            ProbeOutcome::Allowed => {
                if is_visionos {
                    self.one_mib_probed.store(true, Ordering::Relaxed);
                }
                Some(candidate)
            }
            ProbeOutcome::RefusedAtOneMib => {
                log::warn!("{source_kind:?} rechazado en 1 MiB para {video_id}; buscando alternativa");
                if is_visionos {
                    self.visionos_file_cutoff.store(true, Ordering::Relaxed);
                    self.one_mib_probed.store(true, Ordering::Relaxed);
                }
                None
            }
            ProbeOutcome::Inconclusive => Some(candidate),
        }
    }
}

/// Agrega el parametro query `range=start-end` respetando `?`, `&` y fragmentos `#`.
pub fn append_range_param(url: &str, start: u64, end_inclusive: u64) -> String {
    let (base, fragment) = match url.find('#') {
        Some(hash_index) => (&url[..hash_index], &url[hash_index..]),
        None => (url, ""),
    };
    let separator = if base.contains('?') {
        if base.ends_with('?') || base.ends_with('&') {
            ""
        } else {
            "&"
        }
    } else {
        "?"
    };
    format!("{base}{separator}range={start}-{end_inclusive}{fragment}")
}

/// Solicita 4 bytes en el offset 1 MiB para detectar antes de reproducir el corte por PO token.
pub async fn probe_past_one_mib(http: &reqwest::Client, stream: &ResolvedStream) -> ProbeOutcome {
    if stream
        .content_length
        .is_some_and(|length| length <= ONE_MIB_PROBE_END)
    {
        return ProbeOutcome::Allowed;
    }

    let probe_url = append_range_param(&stream.url, ONE_MIB_OFFSET, ONE_MIB_PROBE_END);
    let result = http
        .get(&probe_url)
        .header("User-Agent", &stream.user_agent)
        .timeout(Duration::from_secs(PROBE_TIMEOUT_SECS))
        .send()
        .await;

    match result {
        Ok(response) => match response.status().as_u16() {
            200 | 206 => ProbeOutcome::Allowed,
            401 | 403 => ProbeOutcome::RefusedAtOneMib,
            _ => ProbeOutcome::Inconclusive,
        },
        Err(_) => ProbeOutcome::Inconclusive,
    }
}
