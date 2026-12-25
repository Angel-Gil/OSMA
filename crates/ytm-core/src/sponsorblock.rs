//! Consulta anonima a SponsorBlock usando prefijo SHA-256 de 4 caracteres hex.

use std::time::Duration;

use serde::Deserialize;
use sha2::{Digest, Sha256};

use crate::error::CoreError;
use crate::models::SkipSegment;

const SPONSORBLOCK_API: &str = "https://sponsor.ajay.app/api/skipSegments";
const CATEGORIES_JSON: &str = r#"["music_offtopic","sponsor","selfpromo","interaction"]"#;
const REQUEST_TIMEOUT_SECS: u64 = 5;
const DURATION_TOLERANCE_SECS: f64 = 3.0;
const MIN_SEGMENT_SECS: f64 = 0.5;

#[derive(Deserialize)]
struct VideoEntry {
    #[serde(rename = "videoID")]
    video_id: String,
    segments: Vec<RawSegment>,
}

#[derive(Deserialize)]
struct RawSegment {
    segment: [f64; 2],
    #[serde(rename = "category", default)]
    category: String,
    #[serde(rename = "actionType")]
    action_type: String,
    #[serde(rename = "videoDuration", default)]
    video_duration: f64,
}

/// Obtiene segmentos no musicales u omitibles ordenados por `start_ms`.
pub async fn fetch_skip_segments(
    http: &reqwest::Client,
    video_id: &str,
    duration_secs: Option<u32>,
) -> Result<Vec<SkipSegment>, CoreError> {
    let clean_id = video_id.trim();
    if clean_id.is_empty() {
        return Ok(Vec::new());
    }

    let hash = Sha256::digest(clean_id.as_bytes());
    let prefix = format!("{:02x}{:02x}", hash[0], hash[1]);
    let endpoint = format!("{SPONSORBLOCK_API}/{prefix}");

    let response = http
        .get(&endpoint)
        .query(&[("categories", CATEGORIES_JSON), ("actionType", "skip")])
        .timeout(Duration::from_secs(REQUEST_TIMEOUT_SECS))
        .send()
        .await?;

    if response.status().as_u16() == 404 {
        return Ok(Vec::new());
    }
    if !response.status().is_success() {
        return Err(CoreError::HttpStatus {
            status: response.status().as_u16(),
            message: "Fallo SponsorBlock".to_owned(),
        });
    }

    let videos: Vec<VideoEntry> = response.json().await?;
    let expected_duration = duration_secs.map(f64::from);

    let mut segments: Vec<SkipSegment> = videos
        .into_iter()
        .filter(|entry| entry.video_id == clean_id)
        .flat_map(|entry| entry.segments)
        .filter(|raw| raw.action_type == "skip" && raw.segment[1] > raw.segment[0] + MIN_SEGMENT_SECS)
        .filter(|raw| matches_cut_duration(raw.video_duration, expected_duration))
        .map(|raw| SkipSegment {
            start_ms: (raw.segment[0].max(0.0) * 1000.0).round() as u64,
            end_ms: (raw.segment[1].max(0.0) * 1000.0).round() as u64,
            category: raw.category,
        })
        .collect();

    segments.sort_by_key(|segment| segment.start_ms);
    Ok(segments)
}

fn matches_cut_duration(segment_duration: f64, expected_duration: Option<f64>) -> bool {
    let Some(expected) = expected_duration.filter(|value| *value > 0.0) else {
        return true;
    };
    segment_duration <= 0.0 || (segment_duration - expected).abs() <= DURATION_TOLERANCE_SECS
}
