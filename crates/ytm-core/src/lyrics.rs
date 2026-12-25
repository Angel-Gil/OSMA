//! Resolucion y cache en disco de letras respetando estrictamente los proveedores habilitados:
//! 1. Better Lyrics (silaba)  2. Unison (silaba)  3. BiniLyrics (silaba)
//! 4. Unison (palabra)  5. QQ Music / Portato (palabra)
//! 6. Better Lyrics (verso)  7. Unison (verso)  8. BiniLyrics (verso)
//! 9. LRCLib (verso)  10. KuGou / Legato (verso)
//! 11. Sincronizada a partir de la original (verso/palabra/silaba)
//! 12. Unison (plano)  13. LRCLib (plano)  14. YouTube Music (plano).
//! NetEase Cloud Music esta explicitamente desactivado en todas las modalidades.

use std::path::PathBuf;
use std::time::Duration;

use base64::Engine;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use crate::lyrics_parsers::{
    clean_original_song_title, clean_song_title, parse_lrc_lyrics, parse_plain_lyrics,
    parse_ttml_lyrics,
};
use crate::models::{LyricsSyncMode, TrackLyrics};
use crate::parsers::common::as_slice;
use crate::web_remix::{WebRemixClient, current_unix_secs};

const BETTER_LYRICS_API: &str = "https://lyrics-api.boidu.dev/getLyrics";
const UNISON_API: &str = "https://unison.betterlyrics.org/lyrics";
const BINILYRICS_API: &str = "https://lyrics-api.binimum.org/";
const LRCLIB_SEARCH_API: &str = "https://lrclib.net/api/search";
const KUGOU_SEARCH_API: &str = "https://lyrics.kugou.com/search";
const KUGOU_DOWNLOAD_API: &str = "https://lyrics.kugou.com/download";
const LYRICS_USER_AGENT: &str = "YTMA/0.1.0 (https://github.com/Angel-Gil/YTMA)";
const LYRICS_CACHE_DIR: &str = "lyrics_cache";
const LYRICS_CACHE_TTL_SECS: u64 = 7 * 24 * 3600;
const LYRICS_CACHE_VERSION: u8 = 2;
const REQUEST_TIMEOUT_SECS: u64 = 7;

#[derive(Serialize, Deserialize)]
struct CachedLyricsEntry {
    #[serde(default)]
    cache_version: u8,
    saved_at_secs: u64,
    lyrics: TrackLyrics,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum LyricsProviderId {
    BetterLyrics,
    Unison,
    BiniLyrics,
    QqMusicPortato,
    LrcLib,
    KuGouLegato,
    OriginalSynced,
    YouTubeMusic,
}

impl LyricsProviderId {
    pub fn display_name(self) -> &'static str {
        match self {
            Self::BetterLyrics => "Better Lyrics",
            Self::Unison => "Unison",
            Self::BiniLyrics => "BiniLyrics",
            Self::QqMusicPortato => "QQ Music (Portato)",
            Self::LrcLib => "LRCLib",
            Self::KuGouLegato => "KuGou (Legato)",
            Self::OriginalSynced => "Original (Sincronizada)",
            Self::YouTubeMusic => "YouTube Music",
        }
    }
}

/// Calcula el rango de prioridad exacto segun la configuracion activa del usuario.
/// Devuelve `None` si la combinacion proveedor/sincronizacion esta desactivada.
pub fn provider_priority_rank(provider: LyricsProviderId, mode: LyricsSyncMode) -> Option<u8> {
    match (provider, mode) {
        (LyricsProviderId::BetterLyrics, LyricsSyncMode::Syllable) => Some(1),
        (LyricsProviderId::Unison, LyricsSyncMode::Syllable) => Some(2),
        (LyricsProviderId::BiniLyrics, LyricsSyncMode::Syllable) => Some(3),
        (LyricsProviderId::Unison, LyricsSyncMode::Word) => Some(4),
        (LyricsProviderId::QqMusicPortato, LyricsSyncMode::Word) => Some(5),
        (LyricsProviderId::BetterLyrics, LyricsSyncMode::Line) => Some(6),
        (LyricsProviderId::Unison, LyricsSyncMode::Line) => Some(7),
        (LyricsProviderId::BiniLyrics, LyricsSyncMode::Line) => Some(8),
        (LyricsProviderId::LrcLib, LyricsSyncMode::Line) => Some(9),
        (LyricsProviderId::KuGouLegato, LyricsSyncMode::Line) => Some(10),
        (LyricsProviderId::OriginalSynced, LyricsSyncMode::Syllable) => Some(11),
        (LyricsProviderId::OriginalSynced, LyricsSyncMode::Word) => Some(12),
        (LyricsProviderId::OriginalSynced, LyricsSyncMode::Line) => Some(13),
        (LyricsProviderId::Unison, LyricsSyncMode::Plain) => Some(14),
        (LyricsProviderId::LrcLib, LyricsSyncMode::Plain) => Some(15),
        (LyricsProviderId::YouTubeMusic, LyricsSyncMode::Plain) => Some(16),
        _ => None,
    }
}

/// Resuelve letras priorizando sincronizacion por silaba, palabra, verso y respaldo plano.
pub struct LyricsResolver {
    cache_dir: Option<PathBuf>,
}

impl LyricsResolver {
    pub fn new(root_cache_dir: Option<&PathBuf>) -> Self {
        let cache_dir = root_cache_dir.map(|dir| {
            let lyrics_dir = dir.join(LYRICS_CACHE_DIR);
            let _ = std::fs::create_dir_all(&lyrics_dir);
            lyrics_dir
        });
        Self { cache_dir }
    }

    pub async fn fetch_lyrics(
        &self,
        http: &reqwest::Client,
        web_client: &WebRemixClient,
        video_id: &str,
        title: &str,
        artist: &str,
        duration_secs: Option<u32>,
    ) -> TrackLyrics {
        let clean_id = video_id.trim();
        if let Some(cached) = self.read_cache(clean_id) {
            return cached;
        }

        let clean_title = clean_song_title(title);
        let original_title = clean_original_song_title(title);
        let main_artist = artist.split(',').next().unwrap_or(artist).trim();
        let duration_ms = u64::from(duration_secs.unwrap_or(0)) * 1000;

        let (better, unison, bini, portato, lrclib, kugou) = tokio::join!(
            fetch_better_lyrics(http, &clean_title, main_artist, duration_secs, duration_ms, None),
            fetch_unison(http, clean_id, &clean_title, main_artist, duration_secs),
            fetch_binilyrics(http, &clean_title, main_artist, duration_secs, duration_ms),
            fetch_qq_portato(http, &clean_title, main_artist, duration_secs, duration_ms),
            fetch_lrclib(http, &clean_title, main_artist, duration_secs, duration_ms),
            fetch_kugou_legato(http, &clean_title, main_artist, duration_ms),
        );

        let mut synced_candidates = Vec::new();
        let mut plain_candidates = Vec::new();

        for (provider, maybe_lyrics) in [
            (LyricsProviderId::BetterLyrics, better),
            (LyricsProviderId::Unison, unison),
            (LyricsProviderId::BiniLyrics, bini),
            (LyricsProviderId::QqMusicPortato, portato),
            (LyricsProviderId::LrcLib, lrclib),
            (LyricsProviderId::KuGouLegato, kugou),
        ] {
            if let Some(item) = maybe_lyrics {
                classify_candidate(provider, item, &mut synced_candidates, &mut plain_candidates);
            }
        }

        if let Some(best_synced) = pick_best_ranked(synced_candidates) {
            self.write_cache(clean_id, &best_synced);
            return best_synced;
        }

        // Paso 11: Sincronizada a partir de la original (Remix, Live, Acoustic, Slowed, feat.).
        if !original_title.is_empty() && original_title.to_lowercase() != clean_title.to_lowercase() {
            if let Some(original_synced) =
                fetch_original_synced(http, &original_title, main_artist, duration_secs, duration_ms)
                    .await
            {
                self.write_cache(clean_id, &original_synced);
                return original_synced;
            }
        }

        if let Some(unison_or_lrc_plain) = pick_best_ranked(plain_candidates) {
            self.write_cache(clean_id, &unison_or_lrc_plain);
            return unison_or_lrc_plain;
        }

        if let Some(youtube_plain) = fetch_youtube_plain_lyrics(web_client, clean_id).await {
            self.write_cache(clean_id, &youtube_plain);
            return youtube_plain;
        }

        TrackLyrics {
            provider: String::new(),
            sync_mode: LyricsSyncMode::Unavailable,
            lines: Vec::new(),
        }
    }

    fn read_cache(&self, video_id: &str) -> Option<TrackLyrics> {
        let path = self.cache_file_path(video_id)?;
        let bytes = std::fs::read(path).ok()?;
        let entry: CachedLyricsEntry = serde_json::from_slice(&bytes).ok()?;
        if entry.cache_version < LYRICS_CACHE_VERSION {
            return None;
        }
        let age = current_unix_secs().saturating_sub(entry.saved_at_secs);
        (age < LYRICS_CACHE_TTL_SECS).then_some(entry.lyrics)
    }

    fn write_cache(&self, video_id: &str, lyrics: &TrackLyrics) {
        let Some(path) = self.cache_file_path(video_id) else {
            return;
        };
        let entry = CachedLyricsEntry {
            cache_version: LYRICS_CACHE_VERSION,
            saved_at_secs: current_unix_secs(),
            lyrics: lyrics.clone(),
        };
        if let Ok(encoded) = serde_json::to_vec(&entry) {
            let _ = std::fs::write(path, encoded);
        }
    }

    fn cache_file_path(&self, video_id: &str) -> Option<PathBuf> {
        let dir = self.cache_dir.as_ref()?;
        let safe_name: String = video_id
            .chars()
            .filter(|ch| ch.is_ascii_alphanumeric() || *ch == '_' || *ch == '-')
            .collect();
        (!safe_name.is_empty()).then(|| dir.join(format!("{safe_name}.json")))
    }
}

fn classify_candidate(
    provider: LyricsProviderId,
    lyrics: TrackLyrics,
    synced: &mut Vec<(u8, TrackLyrics)>,
    plain: &mut Vec<(u8, TrackLyrics)>,
) {
    let Some(rank) = provider_priority_rank(provider, lyrics.sync_mode) else {
        return;
    };
    if matches!(
        lyrics.sync_mode,
        LyricsSyncMode::Syllable | LyricsSyncMode::Word | LyricsSyncMode::Line
    ) {
        synced.push((rank, lyrics));
    } else if lyrics.sync_mode == LyricsSyncMode::Plain {
        plain.push((rank, lyrics));
    }
}

pub fn pick_best_ranked(mut ranked: Vec<(u8, TrackLyrics)>) -> Option<TrackLyrics> {
    ranked.sort_by_key(|(rank, _)| *rank);
    ranked.into_iter().next().map(|(_, lyrics)| lyrics)
}

async fn fetch_original_synced(
    http: &reqwest::Client,
    original_title: &str,
    artist: &str,
    duration_secs: Option<u32>,
    duration_ms: u64,
) -> Option<TrackLyrics> {
    let (better, unison, bini, lrclib) = tokio::join!(
        fetch_better_lyrics(http, original_title, artist, duration_secs, duration_ms, None),
        fetch_unison(http, "", original_title, artist, duration_secs),
        fetch_binilyrics(http, original_title, artist, duration_secs, duration_ms),
        fetch_lrclib(http, original_title, artist, duration_secs, duration_ms),
    );
    let mut synced = Vec::new();
    let mut unused_plain = Vec::new();
    for (provider, maybe_item) in [
        (LyricsProviderId::BetterLyrics, better),
        (LyricsProviderId::Unison, unison),
        (LyricsProviderId::BiniLyrics, bini),
        (LyricsProviderId::LrcLib, lrclib),
    ] {
        if let Some(mut item) = maybe_item
            && matches!(
                item.sync_mode,
                LyricsSyncMode::Syllable | LyricsSyncMode::Word | LyricsSyncMode::Line
            )
        {
            item.provider = LyricsProviderId::OriginalSynced.display_name().to_owned();
            classify_candidate(provider, item, &mut synced, &mut unused_plain);
        }
    }
    pick_best_ranked(synced)
}

async fn fetch_better_lyrics(
    http: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<u32>,
    duration_ms: u64,
    source_override: Option<&str>,
) -> Option<TrackLyrics> {
    if title.is_empty() {
        return None;
    }
    let duration_param = duration_secs.unwrap_or(0).to_string();
    let mut query = vec![("s", title), ("a", artist), ("d", duration_param.as_str())];
    if let Some(source) = source_override {
        query.push(("source", source));
    }
    let response = http
        .get(BETTER_LYRICS_API)
        .query(&query)
        .header("User-Agent", LYRICS_USER_AGENT)
        .timeout(Duration::from_secs(REQUEST_TIMEOUT_SECS))
        .send()
        .await
        .ok()?;
    if !response.status().is_success() {
        return None;
    }
    let payload: Value = response.json().await.ok()?;
    let ttml = payload["ttml"].as_str()?;
    let (raw_mode, lines) = parse_ttml_lyrics(ttml, duration_ms)?;
    if lines.is_empty() {
        return None;
    }
    // En Better Lyrics el TTML de palabra suele venir marcado como Syllable/Word.
    let mode = if raw_mode == LyricsSyncMode::Word && source_override.is_none() {
        LyricsSyncMode::Syllable
    } else {
        raw_mode
    };
    let provider_name = if source_override == Some("qq") {
        LyricsProviderId::QqMusicPortato.display_name()
    } else {
        LyricsProviderId::BetterLyrics.display_name()
    };
    Some(TrackLyrics {
        provider: provider_name.to_owned(),
        sync_mode: mode,
        lines,
    })
}

async fn fetch_qq_portato(
    http: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<u32>,
    duration_ms: u64,
) -> Option<TrackLyrics> {
    let mut item = fetch_better_lyrics(http, title, artist, duration_secs, duration_ms, Some("qq"))
        .await?;
    if item.sync_mode == LyricsSyncMode::Syllable {
        item.sync_mode = LyricsSyncMode::Word;
    }
    (item.sync_mode == LyricsSyncMode::Word).then_some(item)
}

async fn fetch_binilyrics(
    http: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<u32>,
    duration_ms: u64,
) -> Option<TrackLyrics> {
    if title.is_empty() {
        return None;
    }
    let response = http
        .get(BINILYRICS_API)
        .query(&[("track", title), ("artist", artist)])
        .header("User-Agent", LYRICS_USER_AGENT)
        .timeout(Duration::from_secs(REQUEST_TIMEOUT_SECS))
        .send()
        .await
        .ok()?;
    if !response.status().is_success() {
        return None;
    }
    let payload: Value = response.json().await.ok()?;
    let results = payload["results"].as_array()?;
    let target_secs = duration_secs.filter(|secs| *secs > 0).map(f64::from);

    let best = results
        .iter()
        .filter(|entry| {
            let Some(target) = target_secs else {
                return true;
            };
            entry["duration"]
                .as_f64()
                .is_some_and(|dur| (dur - target).abs() <= 5.0)
        })
        .min_by_key(|entry| {
            let is_word = entry["timing_type"].as_str() == Some("word");
            let delta = target_secs
                .and_then(|target| {
                    entry["duration"]
                        .as_f64()
                        .map(|dur| ((dur - target).abs() * 10.0) as u64)
                })
                .unwrap_or(0);
            (!is_word, delta)
        })?;
    let lyrics_url = best["lyricsUrl"].as_str()?;
    let ttml = http
        .get(lyrics_url)
        .header("User-Agent", LYRICS_USER_AGENT)
        .timeout(Duration::from_secs(REQUEST_TIMEOUT_SECS))
        .send()
        .await
        .ok()?
        .text()
        .await
        .ok()?;
    let (raw_mode, lines) = parse_ttml_lyrics(&ttml, duration_ms)?;
    if lines.is_empty() {
        return None;
    }
    let mode = if raw_mode == LyricsSyncMode::Word {
        LyricsSyncMode::Syllable
    } else {
        raw_mode
    };
    Some(TrackLyrics {
        provider: LyricsProviderId::BiniLyrics.display_name().to_owned(),
        sync_mode: mode,
        lines,
    })
}

async fn fetch_unison(
    http: &reqwest::Client,
    video_id: &str,
    title: &str,
    artist: &str,
    duration_secs: Option<u32>,
) -> Option<TrackLyrics> {
    let duration_ms = u64::from(duration_secs.unwrap_or(0)) * 1000;
    let duration_param = duration_secs.unwrap_or(0).to_string();
    let response = http
        .get(UNISON_API)
        .query(&[
            ("v", video_id),
            ("song", title),
            ("artist", artist),
            ("duration", &duration_param),
        ])
        .header("User-Agent", LYRICS_USER_AGENT)
        .timeout(Duration::from_secs(REQUEST_TIMEOUT_SECS))
        .send()
        .await
        .ok()?;
    if !response.status().is_success() {
        return None;
    }
    let payload: Value = response.json().await.ok()?;
    let data = &payload["data"];
    let format = data["format"].as_str()?;
    let raw_text = data["lyrics"].as_str()?;

    let (sync_mode, lines) = match format {
        "ttml" => parse_ttml_lyrics(raw_text, duration_ms)?,
        "lrc" => parse_lrc_lyrics(raw_text, duration_ms),
        "plain" => (LyricsSyncMode::Plain, parse_plain_lyrics(raw_text)),
        _ => return None,
    };
    (!lines.is_empty()).then(|| TrackLyrics {
        provider: LyricsProviderId::Unison.display_name().to_owned(),
        sync_mode,
        lines,
    })
}

async fn fetch_lrclib(
    http: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<u32>,
    duration_ms: u64,
) -> Option<TrackLyrics> {
    if title.is_empty() {
        return None;
    }
    let response = http
        .get(LRCLIB_SEARCH_API)
        .query(&[("track_name", title), ("artist_name", artist)])
        .header("User-Agent", LYRICS_USER_AGENT)
        .timeout(Duration::from_secs(REQUEST_TIMEOUT_SECS))
        .send()
        .await
        .ok()?;
    if !response.status().is_success() {
        return None;
    }
    let hits: Vec<Value> = response.json().await.ok()?;
    let target_secs = duration_secs.filter(|secs| *secs > 0).map(f64::from);

    let best_hit = hits
        .iter()
        .filter(|hit| {
            let Some(target) = target_secs else { return true };
            hit["duration"]
                .as_f64()
                .is_some_and(|dur| (dur - target).abs() <= 4.0)
        })
        .min_by_key(|hit| {
            let has_synced = hit["syncedLyrics"].as_str().is_some_and(|s| !s.trim().is_empty());
            let delta = target_secs
                .and_then(|target| {
                    hit["duration"]
                        .as_f64()
                        .map(|d| ((d - target).abs() * 10.0) as u64)
                })
                .unwrap_or(0);
            (!has_synced, delta)
        })?;

    if let Some(synced) = best_hit["syncedLyrics"].as_str().filter(|s| !s.trim().is_empty()) {
        let (_, lines) = parse_lrc_lyrics(synced, duration_ms);
        if !lines.is_empty() {
            return Some(TrackLyrics {
                provider: LyricsProviderId::LrcLib.display_name().to_owned(),
                sync_mode: LyricsSyncMode::Line,
                lines,
            });
        }
    }
    let plain = best_hit["plainLyrics"].as_str().filter(|s| !s.trim().is_empty())?;
    let lines = parse_plain_lyrics(plain);
    (!lines.is_empty()).then(|| TrackLyrics {
        provider: LyricsProviderId::LrcLib.display_name().to_owned(),
        sync_mode: LyricsSyncMode::Plain,
        lines,
    })
}

async fn fetch_kugou_legato(
    http: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_ms: u64,
) -> Option<TrackLyrics> {
    if title.is_empty() {
        return None;
    }
    let keyword = format!("{artist} - {title}");
    let duration_param = duration_ms.to_string();
    let search_response = http
        .get(KUGOU_SEARCH_API)
        .query(&[
            ("ver", "1"),
            ("man", "yes"),
            ("client", "pc"),
            ("keyword", keyword.as_str()),
            ("duration", duration_param.as_str()),
        ])
        .header("User-Agent", LYRICS_USER_AGENT)
        .timeout(Duration::from_secs(REQUEST_TIMEOUT_SECS))
        .send()
        .await
        .ok()?;
    if !search_response.status().is_success() {
        return None;
    }
    let search_json: Value = search_response.json().await.ok()?;
    let candidate = search_json["candidates"].as_array()?.first()?;
    let id = candidate["id"].as_str()?;
    let accesskey = candidate["accesskey"].as_str()?;

    let download_response = http
        .get(KUGOU_DOWNLOAD_API)
        .query(&[
            ("ver", "1"),
            ("client", "pc"),
            ("id", id),
            ("accesskey", accesskey),
            ("fmt", "lrc"),
            ("charset", "utf8"),
        ])
        .header("User-Agent", LYRICS_USER_AGENT)
        .timeout(Duration::from_secs(REQUEST_TIMEOUT_SECS))
        .send()
        .await
        .ok()?;
    if !download_response.status().is_success() {
        return None;
    }
    let download_json: Value = download_response.json().await.ok()?;
    let encoded = download_json["content"].as_str()?;
    let decoded_bytes = base64::engine::general_purpose::STANDARD.decode(encoded).ok()?;
    let lrc_text = String::from_utf8(decoded_bytes).ok()?;
    let (_, lines) = parse_lrc_lyrics(&lrc_text, duration_ms);
    (!lines.is_empty()).then(|| TrackLyrics {
        provider: LyricsProviderId::KuGouLegato.display_name().to_owned(),
        sync_mode: LyricsSyncMode::Line,
        lines,
    })
}

async fn fetch_youtube_plain_lyrics(
    web_client: &WebRemixClient,
    video_id: &str,
) -> Option<TrackLyrics> {
    let watch = web_client
        .post_endpoint("next", json!({ "videoId": video_id }))
        .await
        .ok()?;
    let tabs = as_slice(
        &watch["contents"]["singleColumnMusicWatchNextResultsRenderer"]["tabbedRenderer"]
            ["watchNextTabbedResultsRenderer"]["tabs"],
    );
    let lyrics_browse_id = tabs
        .iter()
        .filter_map(|tab| tab["tabRenderer"]["endpoint"]["browseEndpoint"]["browseId"].as_str())
        .find(|id| id.starts_with("MPLY"))?;

    let page = web_client
        .post_endpoint("browse", json!({ "browseId": lyrics_browse_id }))
        .await
        .ok()?;
    let text: String = as_slice(&page["contents"]["sectionListRenderer"]["contents"])
        .iter()
        .flat_map(|section| as_slice(&section["musicDescriptionShelfRenderer"]["description"]["runs"]))
        .filter_map(|run| run["text"].as_str())
        .collect();
    let lines = parse_plain_lyrics(&text);
    (!lines.is_empty()).then(|| TrackLyrics {
        provider: LyricsProviderId::YouTubeMusic.display_name().to_owned(),
        sync_mode: LyricsSyncMode::Plain,
        lines,
    })
}
