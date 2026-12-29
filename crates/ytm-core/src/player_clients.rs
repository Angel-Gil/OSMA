//! Llamadas InnerTube `/player` y `/next` (`ANDROID_VR`) y seleccion de pistas HLS/progresivas.

use std::time::Duration;

use base64::Engine;
use serde_json::{Value, json};
use url::Url;

use crate::constants::{
    AAC_ONLY_ITAGS, ANDROID_APP_PROFILE, ANDROID_APP_SDK_VERSION, ANDROID_VR_DEVICE_MAKE,
    ANDROID_VR_DEVICE_MODEL, ANDROID_VR_ID, ANDROID_VR_NAME, ANDROID_VR_OS_NAME,
    ANDROID_VR_OS_VERSION, ANDROID_VR_SDK_VERSION, ANDROID_VR_USER_AGENT, ANDROID_VR_VERSION,
    ClientProfile, ENGLISH_GL, ENGLISH_HL, HLS_AAC_GROUP_ID, HLS_LOW_AAC_GROUP_ID,
    IOS_APP_PROFILE, IOS_PRODUCER_PROFILE, LOW_AAC_ONLY_ITAGS, LOW_AUDIO_ITAGS, NORMAL_AUDIO_ITAGS,
    PLAYER_TIMEOUT_SECS, PREFERRED_AUDIO_ITAGS, VISIONOS_PROFILE, YTM_ORIGIN, YTM_PLAYER_ENDPOINT,
    YT_NEXT_ENDPOINT, YT_ORIGIN, YT_PLAYER_ENDPOINT, YT_VISITOR_ID_ENDPOINT,
};
use crate::error::CoreError;
use crate::models::{
    AudioQuality, ResolvedStream, ResolvedVideoStream, StreamSourceKind, VideoAudioTrackOption,
    VideoCaptionTrack, VideoCodecPreference, VideoSubtitleCue,
};

/// Solicita la respuesta cruda `/player` para el perfil InnerTube indicado, con respaldo
/// automatico en `music.youtube.com` si el endpoint principal responde `LOGIN_REQUIRED`.
pub async fn fetch_player_response(
    http: &reqwest::Client,
    video_id: &str,
    visitor_data: &str,
    profile: &ClientProfile,
) -> Result<Value, CoreError> {
    match fetch_player_response_at(
        http,
        YT_PLAYER_ENDPOINT,
        YT_ORIGIN,
        video_id,
        visitor_data,
        profile,
    )
    .await
    {
        Ok(payload) => Ok(payload),
        Err(CoreError::StreamUnavailable(detail)) if detail.contains("LOGIN_REQUIRED") => {
            fetch_player_response_at(
                http,
                YTM_PLAYER_ENDPOINT,
                YTM_ORIGIN,
                video_id,
                visitor_data,
                profile,
            )
            .await
        }
        Err(other) => Err(other),
    }
}

/// Solicita `/player` contra un endpoint y cabecera `Origin` especificos.
pub async fn fetch_player_response_at(
    http: &reqwest::Client,
    endpoint: &str,
    origin: &str,
    video_id: &str,
    visitor_data: &str,
    profile: &ClientProfile,
) -> Result<Value, CoreError> {
    let mut client_map = serde_json::Map::new();
    client_map.insert("clientName".to_owned(), json!(profile.name));
    client_map.insert("clientVersion".to_owned(), json!(profile.version));
    client_map.insert("deviceMake".to_owned(), json!(profile.device_make));
    client_map.insert("deviceModel".to_owned(), json!(profile.device_model));
    client_map.insert("osName".to_owned(), json!(profile.os_name));
    client_map.insert("osVersion".to_owned(), json!(profile.os_version));
    client_map.insert("hl".to_owned(), json!(ENGLISH_HL));
    client_map.insert("gl".to_owned(), json!(ENGLISH_GL));
    if !visitor_data.is_empty() {
        client_map.insert("visitorData".to_owned(), json!(visitor_data));
    }
    if profile.os_name == "Android" {
        client_map.insert("androidSdkVersion".to_owned(), json!(ANDROID_APP_SDK_VERSION));
    }
    // Enviar User-Agent solo como header HTTP evita discrepancias que disparan LOGIN_REQUIRED.

    let body = json!({
        "context": {
            "client": Value::Object(client_map)
        },
        "videoId": video_id,
        "contentCheckOk": true,
        "racyCheckOk": true,
    });

    let mut request = http
        .post(endpoint)
        .header("User-Agent", profile.user_agent)
        .header("X-YouTube-Client-Name", profile.id)
        .header("X-YouTube-Client-Version", profile.version)
        .header("Origin", origin)
        .timeout(Duration::from_secs(PLAYER_TIMEOUT_SECS))
        .json(&body);

    if !visitor_data.is_empty() {
        request = request.header("X-Goog-Visitor-Id", visitor_data);
    }

    let response = request.send().await?;

    let status = response.status();
    if !status.is_success() {
        return Err(CoreError::HttpStatus {
            status: status.as_u16(),
            message: format!("Fallo /player con cliente {}", profile.name),
        });
    }

    let payload: Value = response.json().await?;
    let playability = &payload["playabilityStatus"];
    if playability["status"].as_str() != Some("OK") {
        let code = playability["status"].as_str().unwrap_or("UNPLAYABLE");
        let reason = playability["reason"]
            .as_str()
            .unwrap_or("Sin motivo especificado");
        return Err(CoreError::StreamUnavailable(format!("{code}: {reason}")));
    }
    Ok(payload)
}

/// Pide un `visitorData` emitido para el propio cliente (`/visitor_id`), que reduce el
/// bot-check anonimo frente a reutilizar el visitor de `WEB_REMIX`.
pub async fn fetch_client_visitor_data(
    http: &reqwest::Client,
    profile: &ClientProfile,
) -> Result<String, CoreError> {
    let body = json!({
        "context": {
            "client": {
                "clientName": profile.name,
                "clientVersion": profile.version,
                "deviceMake": profile.device_make,
                "deviceModel": profile.device_model,
                "osName": profile.os_name,
                "osVersion": profile.os_version,
                "hl": ENGLISH_HL,
                "gl": ENGLISH_GL,
            }
        }
    });
    let response = http
        .post(YT_VISITOR_ID_ENDPOINT)
        .header("User-Agent", profile.user_agent)
        .header("X-YouTube-Client-Name", profile.id)
        .header("X-YouTube-Client-Version", profile.version)
        .timeout(Duration::from_secs(PLAYER_TIMEOUT_SECS))
        .json(&body)
        .send()
        .await?;
    if !response.status().is_success() {
        return Err(CoreError::HttpStatus {
            status: response.status().as_u16(),
            message: "Fallo /visitor_id".to_owned(),
        });
    }
    let payload: Value = response.json().await?;
    payload["responseContext"]["visitorData"]
        .as_str()
        .filter(|value| !value.is_empty())
        .map(str::to_owned)
        .ok_or_else(|| CoreError::Parse("visitor_id sin visitorData".to_owned()))
}

/// Obtiene la cola de canciones de estudio de un album (`OLAK5uy_...`) via `ANDROID_VR`.
pub async fn fetch_album_queue(
    http: &reqwest::Client,
    playlist_id: &str,
) -> Result<Value, CoreError> {
    let body = json!({
        "context": {
            "client": {
                "clientName": ANDROID_VR_NAME,
                "clientVersion": ANDROID_VR_VERSION,
                "deviceMake": ANDROID_VR_DEVICE_MAKE,
                "deviceModel": ANDROID_VR_DEVICE_MODEL,
                "osName": ANDROID_VR_OS_NAME,
                "osVersion": ANDROID_VR_OS_VERSION,
                "androidSdkVersion": ANDROID_VR_SDK_VERSION,
                "hl": ENGLISH_HL,
                "gl": ENGLISH_GL,
            }
        },
        "playlistId": playlist_id,
        "contentCheckOk": true,
        "racyCheckOk": true,
    });

    let response = http
        .post(YT_NEXT_ENDPOINT)
        .header("User-Agent", ANDROID_VR_USER_AGENT)
        .header("X-YouTube-Client-Name", ANDROID_VR_ID)
        .header("X-YouTube-Client-Version", ANDROID_VR_VERSION)
        .timeout(Duration::from_secs(PLAYER_TIMEOUT_SECS))
        .json(&body)
        .send()
        .await?;

    if !response.status().is_success() {
        return Err(CoreError::HttpStatus {
            status: response.status().as_u16(),
            message: "Fallo /next ANDROID_VR".to_owned(),
        });
    }
    Ok(response.json().await?)
}

/// Extrae el mejor stream progresivo respetando la calidad solicitada.
pub fn extract_progressive_audio(
    player_json: &Value,
    video_id: &str,
    source_kind: StreamSourceKind,
    quality: AudioQuality,
) -> Result<ResolvedStream, CoreError> {
    let default_itags = match quality {
        AudioQuality::High => PREFERRED_AUDIO_ITAGS,
        AudioQuality::Normal => NORMAL_AUDIO_ITAGS,
        AudioQuality::Low => LOW_AUDIO_ITAGS,
    };
    let producer_itags = if quality == AudioQuality::Low {
        LOW_AAC_ONLY_ITAGS
    } else {
        AAC_ONLY_ITAGS
    };
    let (profile, allowed_itags) = match source_kind {
        StreamSourceKind::VisionOsProgressive => (&VISIONOS_PROFILE, default_itags),
        StreamSourceKind::IosAppProgressive => (&IOS_APP_PROFILE, default_itags),
        StreamSourceKind::AndroidAppProgressive => (&ANDROID_APP_PROFILE, default_itags),
        StreamSourceKind::IosProducerProgressive => (&IOS_PRODUCER_PROFILE, producer_itags),
        StreamSourceKind::VisionOsHls
        | StreamSourceKind::IosAppHls
        | StreamSourceKind::IosProducerHls => {
            return Err(CoreError::InvalidInput(
                "Las fuentes HLS requieren extract_hls_audio_playlist".to_owned(),
            ));
        }
    };

    let formats = player_json["streamingData"]["adaptiveFormats"]
        .as_array()
        .map(Vec::as_slice)
        .unwrap_or_default();

    for itag in allowed_itags {
        let Some(format) = select_original_audio_format(formats, *itag) else {
            continue;
        };
        let Some(url) = format["url"].as_str().filter(|text| !text.is_empty()) else {
            continue;
        };
        let mime_type = format["mimeType"]
            .as_str()
            .unwrap_or(if *itag == 251 {
                "audio/webm; codecs=\"opus\""
            } else {
                "audio/mp4; codecs=\"mp4a.40.2\""
            })
            .to_owned();
        let content_length = format["contentLength"]
            .as_str()
            .and_then(|raw| raw.parse::<u64>().ok())
            .or_else(|| format["contentLength"].as_u64());
        let duration_ms = format["approxDurationMs"]
            .as_str()
            .and_then(|raw| raw.parse::<u64>().ok())
            .unwrap_or(0);
        let bitrate_bps = format["averageBitrate"]
            .as_u64()
            .or_else(|| format["bitrate"].as_u64())
            .filter(|value| *value > 0);

        return Ok(ResolvedStream {
            video_id: video_id.to_owned(),
            url: url.to_owned(),
            user_agent: profile.user_agent.to_owned(),
            is_hls: false,
            source_kind,
            mime_type,
            itag: *itag as u32,
            bitrate_bps,
            content_length,
            duration_ms,
            loudness_db: extract_loudness_db(player_json, format),
        });
    }

    Err(CoreError::StreamUnavailable(format!(
        "No hay stream progresivo disponible en {}",
        profile.name
    )))
}

/// Resuelve la playlist media `.m3u8` de solo audio (`233` para ahorro o `234` para alta/normal).
pub async fn extract_hls_audio_playlist(
    http: &reqwest::Client,
    player_json: &Value,
    video_id: &str,
    profile: &ClientProfile,
    source_kind: StreamSourceKind,
    quality: AudioQuality,
) -> Result<ResolvedStream, CoreError> {
    let master_url_raw = player_json["streamingData"]["hlsManifestUrl"]
        .as_str()
        .filter(|text| !text.is_empty())
        .ok_or_else(|| {
            CoreError::StreamUnavailable(format!(
                "Sin hlsManifestUrl en respuesta {}",
                profile.name
            ))
        })?;

    let (resolved_master_url, master_body) =
        fetch_playlist_text(http, master_url_raw, profile.user_agent).await?;
    let formats = player_json["streamingData"]["adaptiveFormats"]
        .as_array()
        .map(Vec::as_slice)
        .unwrap_or_default();
    let reference_itag = if quality == AudioQuality::Low { 139 } else { 140 };
    let original_aac = select_original_audio_format(formats, reference_itag)
        .or_else(|| select_original_audio_format(formats, 140));
    let preferred_track_id = original_aac.and_then(|item| item["audioTrack"]["id"].as_str());

    let (primary_group, fallback_group) = if quality == AudioQuality::Low {
        (HLS_LOW_AAC_GROUP_ID, HLS_AAC_GROUP_ID)
    } else {
        (HLS_AAC_GROUP_ID, HLS_LOW_AAC_GROUP_ID)
    };
    let (selected_group, media_uri) = pick_hls_audio_uri(&master_body, primary_group, preferred_track_id)
        .map(|uri| (primary_group, uri))
        .or_else(|| {
            pick_hls_audio_uri(&master_body, fallback_group, preferred_track_id)
                .map(|uri| (fallback_group, uri))
        })
        .ok_or_else(|| {
            CoreError::StreamUnavailable("No se encontro audio HLS itag 234/233".to_owned())
        })?;
    let selected_itag: u32 = selected_group.parse().unwrap_or(234);

    let media_url = resolved_master_url
        .join(&media_uri)
        .map_err(|error| CoreError::Parse(format!("URI HLS invalida: {error}")))?;
    let (final_media_url, media_body) =
        fetch_playlist_text(http, media_url.as_str(), profile.user_agent).await?;

    if !media_body.contains("#EXTINF:") {
        return Err(CoreError::StreamUnavailable(
            "La playlist HLS de audio no contiene segmentos".to_owned(),
        ));
    }

    let duration_ms = original_aac
        .and_then(|item| item["approxDurationMs"].as_str())
        .and_then(|raw| raw.parse::<u64>().ok())
        .unwrap_or_else(|| (sum_hls_duration_secs(&media_body) * 1000.0) as u64);
    let bitrate_bps = original_aac
        .and_then(|item| item["averageBitrate"].as_u64().or_else(|| item["bitrate"].as_u64()))
        .filter(|value| *value > 0);
    let loudness_db = original_aac
        .and_then(|item| extract_loudness_db(player_json, item))
        .or_else(|| extract_loudness_db(player_json, &Value::Null));

    Ok(ResolvedStream {
        video_id: video_id.to_owned(),
        url: final_media_url.into(),
        user_agent: profile.user_agent.to_owned(),
        is_hls: true,
        source_kind,
        mime_type: "application/x-mpegURL".to_owned(),
        itag: selected_itag,
        bitrate_bps,
        content_length: None,
        duration_ms,
        loudness_db,
    })
}

/// Selecciona el formato con `itag` priorizando la pista original (`acont=original`).
pub fn select_original_audio_format(formats: &[Value], itag: u64) -> Option<&Value> {
    let candidates = || formats.iter().filter(|item| item["itag"].as_u64() == Some(itag));
    candidates()
        .find(|item| item["xtags"].as_str().is_some_and(is_original_audio_track))
        .or_else(|| candidates().find(|item| item["audioTrack"]["audioIsDefault"] == true))
        .or_else(|| candidates().next())
}

/// Verifica en `xtags` (base64 URL-safe de pares protobuf) que el audio no sea doblaje.
pub fn is_original_audio_track(xtags: &str) -> bool {
    const ORIGINAL_MARKER: &[u8] = b"\x05acont\x12\x08original";
    let trimmed = xtags.trim_end_matches('=');
    base64::engine::general_purpose::URL_SAFE_NO_PAD
        .decode(trimmed)
        .is_ok_and(|bytes| {
            bytes
                .windows(ORIGINAL_MARKER.len())
                .any(|window| window == ORIGINAL_MARKER)
        })
}

/// Extrae el manifiesto HLS maestro con pistas de video y audio sincronizadas.
pub fn extract_hls_master_video(
    player_json: &Value,
    video_id: &str,
    profile: &ClientProfile,
) -> Result<ResolvedVideoStream, CoreError> {
    let url = player_json["streamingData"]["hlsManifestUrl"]
        .as_str()
        .filter(|text| !text.is_empty())
        .ok_or_else(|| {
            CoreError::StreamUnavailable(format!("Sin hlsManifestUrl en {}", profile.name))
        })?;
    let duration_ms = player_json["videoDetails"]["lengthSeconds"]
        .as_str()
        .and_then(|raw| raw.parse::<u64>().ok())
        .map(|secs| secs * 1000)
        .unwrap_or(0);
    let loudness_db = extract_loudness_db(player_json, &Value::Null);
    Ok(ResolvedVideoStream {
        video_id: video_id.to_owned(),
        url: url.to_owned(),
        audio_url: None,
        user_agent: profile.user_agent.to_owned(),
        is_hls: true,
        width: 0,
        height: 0,
        mime_type: "application/x-mpegURL".to_owned(),
        content_length: None,
        audio_content_length: None,
        duration_ms,
        loudness_db,
        video_codec: "HLS".to_owned(),
        available_codecs: extract_available_video_codecs(player_json),
        audio_tracks: extract_video_audio_tracks(player_json),
        selected_audio_track_id: None,
        caption_tracks: extract_video_caption_tracks(player_json),
    })
}

/// Lista ordenada de códecs disponibles en `adaptiveFormats` (`AV1`, `VP9`, `H.264`).
pub fn extract_available_video_codecs(player_json: &Value) -> Vec<String> {
    let formats = player_json["streamingData"]["adaptiveFormats"]
        .as_array()
        .map(Vec::as_slice)
        .unwrap_or_default();
    let mut has_av1 = false;
    let mut has_vp9 = false;
    let mut has_avc = false;
    for item in formats {
        if item["url"].as_str().is_none_or(|u| u.is_empty()) {
            continue;
        }
        let mime = item["mimeType"].as_str().unwrap_or_default().to_ascii_lowercase();
        if !mime.starts_with("video/") {
            continue;
        }
        if mime.contains("av01") {
            has_av1 = true;
        } else if mime.contains("vp9") || mime.contains("vp09") {
            has_vp9 = true;
        } else if mime.contains("avc1") {
            has_avc = true;
        }
    }
    let mut codecs = Vec::new();
    if has_av1 {
        codecs.push("AV1".to_owned());
    }
    if has_vp9 {
        codecs.push("VP9".to_owned());
    }
    if has_avc {
        codecs.push("H.264".to_owned());
    }
    codecs
}

/// Extrae pistas de audio únicas (original y doblajes) desde `adaptiveFormats`.
pub fn extract_video_audio_tracks(player_json: &Value) -> Vec<VideoAudioTrackOption> {
    let formats = player_json["streamingData"]["adaptiveFormats"]
        .as_array()
        .map(Vec::as_slice)
        .unwrap_or_default();
    let mut tracks: Vec<VideoAudioTrackOption> = Vec::new();
    for item in formats {
        let mime = item["mimeType"].as_str().unwrap_or_default().to_ascii_lowercase();
        if !mime.starts_with("audio/") || item["url"].as_str().is_none_or(|u| u.is_empty()) {
            continue;
        }
        let Some(id) = item["audioTrack"]["id"].as_str().filter(|s| !s.is_empty()) else {
            continue;
        };
        let is_original = item["xtags"].as_str().is_some_and(is_original_audio_track);
        let is_default = item["audioTrack"]["audioIsDefault"] == true;
        if let Some(existing) = tracks.iter_mut().find(|t| t.id == id) {
            existing.is_original = existing.is_original || is_original;
            existing.is_default = existing.is_default || is_default;
            continue;
        }
        let display_name = item["audioTrack"]["displayName"]
            .as_str()
            .filter(|s| !s.is_empty())
            .unwrap_or(id)
            .to_owned();
        let language_code = id.split('.').next().unwrap_or(id).to_owned();
        tracks.push(VideoAudioTrackOption {
            id: id.to_owned(),
            display_name,
            language_code,
            is_original,
            is_default,
        });
    }
    tracks.sort_by(|a, b| {
        b.is_original
            .cmp(&a.is_original)
            .then_with(|| b.is_default.cmp(&a.is_default))
            .then_with(|| a.display_name.to_lowercase().cmp(&b.display_name.to_lowercase()))
    });
    tracks
}

/// Extrae pistas de subtítulos manuales y auto-generados desde `captions`.
pub fn extract_video_caption_tracks(player_json: &Value) -> Vec<VideoCaptionTrack> {
    let raw_tracks = player_json["captions"]["playerCaptionsTracklistRenderer"]["captionTracks"]
        .as_array()
        .map(Vec::as_slice)
        .unwrap_or_default();
    let mut captions: Vec<VideoCaptionTrack> = raw_tracks
        .iter()
        .filter_map(|item| {
            let base_url = item["baseUrl"].as_str()?.trim();
            if base_url.is_empty() {
                return None;
            }
            let language_code = item["languageCode"].as_str().unwrap_or("und").to_owned();
            let name = item["name"]["simpleText"]
                .as_str()
                .map(str::to_owned)
                .or_else(|| {
                    item["name"]["runs"].as_array().map(|runs| {
                        runs.iter()
                            .filter_map(|r| r["text"].as_str())
                            .collect::<String>()
                    })
                })
                .filter(|s| !s.trim().is_empty())
                .unwrap_or_else(|| language_code.clone());
            let is_auto_generated = item["kind"].as_str() == Some("asr");
            Some(VideoCaptionTrack {
                language_code,
                name,
                base_url: base_url.to_owned(),
                is_auto_generated,
            })
        })
        .collect();
    captions.sort_by(|a, b| {
        a.is_auto_generated
            .cmp(&b.is_auto_generated)
            .then_with(|| a.name.to_lowercase().cmp(&b.name.to_lowercase()))
    });
    captions
}

/// Selecciona video adaptativo respetando calidad máxima, preferencia de códec e idioma de audio.
pub fn extract_adaptive_video_with_options(
    player_json: &Value,
    video_id: &str,
    profile: &ClientProfile,
    max_height: u32,
    codec_pref: VideoCodecPreference,
    preferred_audio_track_id: Option<&str>,
) -> Result<ResolvedVideoStream, CoreError> {
    let formats = player_json["streamingData"]["adaptiveFormats"]
        .as_array()
        .map(Vec::as_slice)
        .unwrap_or_default();

    let codec_order: [(&str, &str); 3] = match codec_pref {
        VideoCodecPreference::Av1 => [("av01", "AV1"), ("vp9", "VP9"), ("avc1", "H.264")],
        VideoCodecPreference::Vp9 => [("vp9", "VP9"), ("avc1", "H.264"), ("av01", "AV1")],
        VideoCodecPreference::Avc | VideoCodecPreference::Auto => {
            [("avc1", "H.264"), ("vp9", "VP9"), ("av01", "AV1")]
        }
    };

    let mut chosen: Option<(&Value, &str)> = None;
    for (codec_needle, codec_label) in codec_order {
        let mut candidates: Vec<&Value> = formats
            .iter()
            .filter(|item| {
                let mime = item["mimeType"].as_str().unwrap_or_default().to_ascii_lowercase();
                let has_url = item["url"].as_str().is_some_and(|u| !u.is_empty());
                let height = item["height"].as_u64().unwrap_or(0);
                let matches_codec = if codec_needle == "vp9" {
                    mime.contains("vp9") || mime.contains("vp09")
                } else {
                    mime.contains(codec_needle)
                };
                has_url && height > 0 && mime.starts_with("video/") && matches_codec
            })
            .collect();
        if !candidates.is_empty() {
            candidates.sort_by_key(|item| item["height"].as_u64().unwrap_or(0));
            let picked = if max_height > 0 {
                candidates
                    .iter()
                    .rev()
                    .find(|item| item["height"].as_u64().unwrap_or(0) <= u64::from(max_height))
                    .copied()
                    .unwrap_or(candidates[0])
            } else {
                candidates
                    .iter()
                    .rev()
                    .find(|item| item["height"].as_u64().unwrap_or(0) <= 1080)
                    .copied()
                    .unwrap_or(*candidates.last().unwrap())
            };
            chosen = Some((picked, codec_label));
            break;
        }
    }

    let (selected_video, video_codec_label) = chosen.ok_or_else(|| {
        CoreError::StreamUnavailable(format!("Sin video adaptativo en {}", profile.name))
    })?;

    let audio_format = preferred_audio_track_id
        .and_then(|target_id| {
            let matching = |itag: u64| {
                formats.iter().find(|item| {
                    item["itag"].as_u64() == Some(itag)
                        && item["audioTrack"]["id"].as_str() == Some(target_id)
                        && item["url"].as_str().is_some_and(|u| !u.is_empty())
                })
            };
            matching(140).or_else(|| matching(251)).or_else(|| matching(139)).or_else(|| {
                formats.iter().find(|item| {
                    item["mimeType"].as_str().unwrap_or_default().starts_with("audio/")
                        && item["audioTrack"]["id"].as_str() == Some(target_id)
                        && item["url"].as_str().is_some_and(|u| !u.is_empty())
                })
            })
        })
        .or_else(|| select_original_audio_format(formats, 140))
        .or_else(|| select_original_audio_format(formats, 251))
        .or_else(|| select_original_audio_format(formats, 139))
        .filter(|item| item["url"].as_str().is_some_and(|u| !u.is_empty()))
        .ok_or_else(|| {
            CoreError::StreamUnavailable("Sin pista de audio para video adaptativo".to_owned())
        })?;

    let selected_audio_track_id = audio_format["audioTrack"]["id"].as_str().map(str::to_owned);
    let duration_ms = parse_u64_field(&selected_video["approxDurationMs"])
        .or_else(|| parse_u64_field(&audio_format["approxDurationMs"]))
        .unwrap_or(0);

    Ok(ResolvedVideoStream {
        video_id: video_id.to_owned(),
        url: selected_video["url"].as_str().unwrap_or_default().to_owned(),
        audio_url: Some(audio_format["url"].as_str().unwrap_or_default().to_owned()),
        user_agent: profile.user_agent.to_owned(),
        is_hls: false,
        width: selected_video["width"].as_u64().unwrap_or(0) as u32,
        height: selected_video["height"].as_u64().unwrap_or(0) as u32,
        mime_type: selected_video["mimeType"]
            .as_str()
            .unwrap_or("video/mp4")
            .to_owned(),
        content_length: parse_u64_field(&selected_video["contentLength"]),
        audio_content_length: parse_u64_field(&audio_format["contentLength"]),
        duration_ms,
        loudness_db: extract_loudness_db(player_json, audio_format),
        video_codec: video_codec_label.to_owned(),
        available_codecs: extract_available_video_codecs(player_json),
        audio_tracks: extract_video_audio_tracks(player_json),
        selected_audio_track_id,
        caption_tracks: extract_video_caption_tracks(player_json),
    })
}

/// Descarga y parsea subtítulos de YouTube (WebVTT preferido con respaldo XML timedtext).
pub async fn fetch_video_subtitles(
    http: &reqwest::Client,
    base_url: &str,
) -> Result<Vec<VideoSubtitleCue>, CoreError> {
    let clean = base_url.trim();
    if clean.is_empty() {
        return Ok(Vec::new());
    }
    let vtt_url = if clean.contains("fmt=") {
        clean.to_owned()
    } else if clean.contains('?') {
        format!("{clean}&fmt=vtt")
    } else {
        format!("{clean}?fmt=vtt")
    };
    if let Ok(resp) = http
        .get(&vtt_url)
        .header("User-Agent", VISIONOS_PROFILE.user_agent)
        .timeout(Duration::from_secs(PLAYER_TIMEOUT_SECS))
        .send()
        .await
        && resp.status().is_success()
        && let Ok(text) = resp.text().await
    {
        let cues = parse_video_subtitle_cues(&text);
        if !cues.is_empty() {
            return Ok(cues);
        }
    }
    let fallback = http
        .get(clean)
        .header("User-Agent", VISIONOS_PROFILE.user_agent)
        .timeout(Duration::from_secs(PLAYER_TIMEOUT_SECS))
        .send()
        .await?;
    if !fallback.status().is_success() {
        return Ok(Vec::new());
    }
    let body = fallback.text().await.unwrap_or_default();
    Ok(parse_video_subtitle_cues(&body))
}

/// Parsea cues de subtítulos desde WebVTT o XML `timedtext` de YouTube.
pub fn parse_video_subtitle_cues(raw: &str) -> Vec<VideoSubtitleCue> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Vec::new();
    }
    if trimmed.contains("-->") {
        parse_vtt_cues(trimmed)
    } else if trimmed.contains("<text") {
        parse_xml_timedtext_cues(trimmed)
    } else {
        Vec::new()
    }
}

fn parse_vtt_cues(raw: &str) -> Vec<VideoSubtitleCue> {
    let mut cues = Vec::new();
    let mut lines = raw.lines().peekable();
    while let Some(line) = lines.next() {
        let header = line.trim();
        let Some((start_part, rest)) = header.split_once("-->") else {
            continue;
        };
        let end_part = rest.split_whitespace().next().unwrap_or_default();
        let (Some(start_ms), Some(end_ms)) = (parse_vtt_time(start_part), parse_vtt_time(end_part))
        else {
            continue;
        };
        let mut text_lines = Vec::new();
        while let Some(&next_line) = lines.peek() {
            if next_line.trim().is_empty() {
                lines.next();
                break;
            }
            text_lines.push(next_line.trim());
            lines.next();
        }
        let cleaned = clean_subtitle_text(&text_lines.join("\n"));
        if !cleaned.is_empty() && end_ms >= start_ms {
            cues.push(VideoSubtitleCue {
                start_ms,
                end_ms,
                text: cleaned,
            });
        }
    }
    cues
}

fn parse_vtt_time(raw: &str) -> Option<u64> {
    let cleaned = raw.trim().replace(',', ".");
    let parts: Vec<&str> = cleaned.split(':').collect();
    let (hours, minutes, sec_str) = match parts.as_slice() {
        [m, s] => (0u64, m.parse::<u64>().ok()?, *s),
        [h, m, s] => (h.parse::<u64>().ok()?, m.parse::<u64>().ok()?, *s),
        _ => return None,
    };
    let (secs, frac) = match sec_str.split_once('.') {
        Some((s, f)) => (s.parse::<u64>().ok()?, f),
        None => (sec_str.parse::<u64>().ok()?, "0"),
    };
    let millis_str = format!("{frac:0<3}");
    let millis = millis_str[..3].parse::<u64>().ok()?;
    Some((hours * 3600 + minutes * 60 + secs) * 1000 + millis)
}

fn parse_xml_timedtext_cues(raw: &str) -> Vec<VideoSubtitleCue> {
    let mut cues = Vec::new();
    let mut cursor = raw;
    while let Some(pos) = cursor.find("<text ") {
        cursor = &cursor[pos + 6..];
        let Some(tag_end) = cursor.find('>') else {
            break;
        };
        let attrs = &cursor[..tag_end];
        let rest = &cursor[tag_end + 1..];
        let Some(close_pos) = rest.find("</text>") else {
            break;
        };
        let inner = &rest[..close_pos];
        cursor = &rest[close_pos + 7..];
        let start_s = extract_xml_attr(attrs, "start")
            .and_then(|v| v.parse::<f64>().ok())
            .unwrap_or(-1.0);
        let dur_s = extract_xml_attr(attrs, "dur")
            .and_then(|v| v.parse::<f64>().ok())
            .unwrap_or(2.0);
        if start_s < 0.0 {
            continue;
        }
        let cleaned = clean_subtitle_text(inner);
        if !cleaned.is_empty() {
            let start_ms = (start_s * 1000.0) as u64;
            let end_ms = ((start_s + dur_s.max(0.4)) * 1000.0) as u64;
            cues.push(VideoSubtitleCue {
                start_ms,
                end_ms,
                text: cleaned,
            });
        }
    }
    cues
}

fn extract_xml_attr<'a>(attrs: &'a str, key: &str) -> Option<&'a str> {
    let token = format!("{key}=\"");
    let start = attrs.find(&token)? + token.len();
    let rest = &attrs[start..];
    let end = rest.find('"')?;
    Some(&rest[..end])
}

fn clean_subtitle_text(raw: &str) -> String {
    let mut out = String::with_capacity(raw.len());
    let mut in_tag = false;
    for ch in raw.chars() {
        match ch {
            '<' => in_tag = true,
            '>' => in_tag = false,
            _ if !in_tag => out.push(ch),
            _ => {}
        }
    }
    out.replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .trim()
        .to_owned()
}

/// Selecciona video H.264/MP4 adaptativo (`avc1`) respetando `max_height` (0 = sin límite)
/// emparejado con audio original AAC (`itag 140` / `139`) para reproducción o muxing MP4.
pub fn extract_adaptive_mp4_video(
    player_json: &Value,
    video_id: &str,
    profile: &ClientProfile,
    max_height: u32,
) -> Result<ResolvedVideoStream, CoreError> {
    let formats = player_json["streamingData"]["adaptiveFormats"]
        .as_array()
        .map(Vec::as_slice)
        .unwrap_or_default();

    let mut video_candidates: Vec<&Value> = formats
        .iter()
        .filter(|item| {
            let mime = item["mimeType"].as_str().unwrap_or_default().to_ascii_lowercase();
            let has_url = item["url"].as_str().is_some_and(|u| !u.is_empty());
            let height = item["height"].as_u64().unwrap_or(0);
            has_url && height > 0 && mime.starts_with("video/mp4") && mime.contains("avc1")
        })
        .collect();

    if video_candidates.is_empty() {
        return Err(CoreError::StreamUnavailable(format!(
            "Sin video MP4 adaptativo en {}",
            profile.name
        )));
    }

    video_candidates.sort_by_key(|item| item["height"].as_u64().unwrap_or(0));
    let selected_video = if max_height > 0 {
        video_candidates
            .iter()
            .rev()
            .find(|item| item["height"].as_u64().unwrap_or(0) <= u64::from(max_height))
            .copied()
            .unwrap_or(video_candidates[0])
    } else {
        video_candidates
            .iter()
            .rev()
            .find(|item| item["height"].as_u64().unwrap_or(0) <= 1080)
            .copied()
            .unwrap_or(*video_candidates.last().unwrap())
    };

    let audio_format = select_original_audio_format(formats, 140)
        .or_else(|| select_original_audio_format(formats, 139))
        .filter(|item| item["url"].as_str().is_some_and(|u| !u.is_empty()))
        .ok_or_else(|| {
            CoreError::StreamUnavailable("Sin pista AAC original para video adaptativo".to_owned())
        })?;

    let video_url = selected_video["url"].as_str().unwrap_or_default().to_owned();
    let audio_url = audio_format["url"].as_str().unwrap_or_default().to_owned();
    let width = selected_video["width"].as_u64().unwrap_or(0) as u32;
    let height = selected_video["height"].as_u64().unwrap_or(0) as u32;
    let content_length = parse_u64_field(&selected_video["contentLength"]);
    let audio_content_length = parse_u64_field(&audio_format["contentLength"]);
    let duration_ms = parse_u64_field(&selected_video["approxDurationMs"])
        .or_else(|| parse_u64_field(&audio_format["approxDurationMs"]))
        .unwrap_or(0);

    Ok(ResolvedVideoStream {
        video_id: video_id.to_owned(),
        url: video_url,
        audio_url: Some(audio_url),
        user_agent: profile.user_agent.to_owned(),
        is_hls: false,
        width,
        height,
        mime_type: selected_video["mimeType"]
            .as_str()
            .unwrap_or("video/mp4")
            .to_owned(),
        content_length,
        audio_content_length,
        duration_ms,
        loudness_db: extract_loudness_db(player_json, audio_format),
        video_codec: "H.264".to_owned(),
        available_codecs: extract_available_video_codecs(player_json),
        audio_tracks: extract_video_audio_tracks(player_json),
        selected_audio_track_id: audio_format["audioTrack"]["id"].as_str().map(str::to_owned),
        caption_tracks: extract_video_caption_tracks(player_json),
    })
}

/// Respaldo de MP4 progresivo ya muxado (`formats`: `itag 22` 720p o `itag 18` 360p).
pub fn extract_muxed_mp4_video(
    player_json: &Value,
    video_id: &str,
    profile: &ClientProfile,
) -> Result<ResolvedVideoStream, CoreError> {
    let formats = player_json["streamingData"]["formats"]
        .as_array()
        .map(Vec::as_slice)
        .unwrap_or_default();

    for itag in [22u64, 18u64] {
        let Some(format) = formats.iter().find(|item| {
            item["itag"].as_u64() == Some(itag)
                && item["url"].as_str().is_some_and(|u| !u.is_empty())
        }) else {
            continue;
        };
        return Ok(ResolvedVideoStream {
            video_id: video_id.to_owned(),
            url: format["url"].as_str().unwrap_or_default().to_owned(),
            audio_url: None,
            user_agent: profile.user_agent.to_owned(),
            is_hls: false,
            width: format["width"].as_u64().unwrap_or(0) as u32,
            height: format["height"].as_u64().unwrap_or(0) as u32,
            mime_type: format["mimeType"].as_str().unwrap_or("video/mp4").to_owned(),
            content_length: parse_u64_field(&format["contentLength"]),
            audio_content_length: None,
            duration_ms: parse_u64_field(&format["approxDurationMs"]).unwrap_or(0),
            loudness_db: extract_loudness_db(player_json, format),
            video_codec: "H.264".to_owned(),
            available_codecs: extract_available_video_codecs(player_json),
            audio_tracks: extract_video_audio_tracks(player_json),
            selected_audio_track_id: None,
            caption_tracks: extract_video_caption_tracks(player_json),
        });
    }

    Err(CoreError::StreamUnavailable(format!(
        "Sin MP4 muxado en {}",
        profile.name
    )))
}

fn parse_u64_field(value: &Value) -> Option<u64> {
    value
        .as_str()
        .and_then(|raw| raw.parse::<u64>().ok())
        .or_else(|| value.as_u64())
}

/// Selecciona la URI `#EXT-X-MEDIA:TYPE=AUDIO` de un `GROUP-ID`, evitando pistas dobladas.
pub fn pick_hls_audio_uri(
    master_playlist: &str,
    group_id: &str,
    preferred_track_id: Option<&str>,
) -> Option<String> {
    let group_token = format!("GROUP-ID=\"{group_id}\"");
    let matching_lines = || {
        master_playlist.lines().filter(|line| {
            line.starts_with("#EXT-X-MEDIA:")
                && line.contains("TYPE=AUDIO")
                && line.contains(&group_token)
                && line.contains("URI=\"")
        })
    };

    let selected = preferred_track_id
        .map(|track_id| format!("YT-EXT-AUDIO-CONTENT-ID=\"{track_id}\""))
        .and_then(|token| matching_lines().find(|line| line.contains(&token)))
        .or_else(|| matching_lines().find(|line| line.contains("DEFAULT=YES")))
        .or_else(|| matching_lines().next())?;

    let start = selected.find("URI=\"")? + 5;
    let rest = &selected[start..];
    let end = rest.find('"')?;
    Some(rest[..end].to_owned())
}

fn sum_hls_duration_secs(media_playlist: &str) -> f64 {
    media_playlist
        .lines()
        .filter_map(|line| line.trim().strip_prefix("#EXTINF:"))
        .filter_map(|value| value.split(',').next()?.trim().parse::<f64>().ok())
        .filter(|duration| duration.is_finite() && *duration > 0.0)
        .sum()
}

fn extract_loudness_db(player_json: &Value, format: &Value) -> Option<f32> {
    format["loudnessDb"].as_f64().map(|value| value as f32).or_else(|| {
        let audio_config = &player_json["playerConfig"]["audioConfig"];
        let track_loudness = audio_config["trackAbsoluteLoudnessLkfs"]
            .as_f64()
            .or_else(|| audio_config["perceptualLoudnessDb"].as_f64())?;
        let target = audio_config["loudnessTargetLkfs"].as_f64().unwrap_or(-14.0);
        Some((track_loudness - target) as f32)
    })
}

async fn fetch_playlist_text(
    http: &reqwest::Client,
    url: &str,
    user_agent: &str,
) -> Result<(Url, String), CoreError> {
    let response = http
        .get(url)
        .header("User-Agent", user_agent)
        .timeout(Duration::from_secs(PLAYER_TIMEOUT_SECS))
        .send()
        .await?;

    let status = response.status();
    if !status.is_success() {
        return Err(CoreError::HttpStatus {
            status: status.as_u16(),
            message: "No se pudo descargar la playlist HLS".to_owned(),
        });
    }

    let final_url = response.url().clone();
    let text = response.text().await?;
    Ok((final_url, text))
}
