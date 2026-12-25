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
use crate::models::{AudioQuality, ResolvedStream, StreamSourceKind};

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
