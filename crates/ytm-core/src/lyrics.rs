//! Resolucion y cache en disco de letras en el orden exacto solicitado:
//! 1. QQ Music (silaba/palabra/verso)  2. Better Lyrics (silaba/palabra/verso)
//! 3. BiniLyrics (silaba/palabra/verso)  4. LRCLib (sincronizado)
//! 5. Original sincronizada (Remix/Live/Acoustic)  6. LRCLib (plano)  7. YouTube Music (plano).
//! Unison, KuGou y NetEase Cloud Music permanecen desactivados.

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
const BINILYRICS_API: &str = "https://lyrics-api.binimum.org/";
const LRCLIB_SEARCH_API: &str = "https://lrclib.net/api/search";
const QQ_SEARCH_API: &str = "https://c.y.qq.com/soso/fcgi-bin/client_search_cp";
const QQ_LYRIC_API: &str = "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg";
const QQ_REFERER: &str = "https://y.qq.com/portal/player.html";
const QQ_USER_AGENT: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36";
const LYRICS_USER_AGENT: &str = "OSMA/0.3.0 (https://github.com/Angel-Gil/OSMA)";
const LYRICS_CACHE_DIR: &str = "lyrics_cache";
const LYRICS_CACHE_TTL_SECS: u64 = 7 * 24 * 3600;
const LYRICS_CACHE_VERSION: u8 = 3;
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
            Self::QqMusicPortato => "QQ Music",
            Self::LrcLib => "LRCLib",
            Self::KuGouLegato => "KuGou (Legato)",
            Self::OriginalSynced => "Original (Sincronizada)",
            Self::YouTubeMusic => "YouTube Music",
        }
    }
}

/// Calcula el rango de prioridad exacto:
/// QQ Music -> Better Lyrics -> BiniLyrics -> LRCLib (sincronizado) -> Original -> LRCLib (plano) -> YouTube Music.
/// Devuelve `None` si la combinacion proveedor/sincronizacion esta desactivada.
pub fn provider_priority_rank(provider: LyricsProviderId, mode: LyricsSyncMode) -> Option<u8> {
    match (provider, mode) {
        (LyricsProviderId::QqMusicPortato, LyricsSyncMode::Syllable) => Some(1),
        (LyricsProviderId::QqMusicPortato, LyricsSyncMode::Word) => Some(2),
        (LyricsProviderId::QqMusicPortato, LyricsSyncMode::Line) => Some(3),
        (LyricsProviderId::BetterLyrics, LyricsSyncMode::Syllable) => Some(4),
        (LyricsProviderId::BetterLyrics, LyricsSyncMode::Word) => Some(5),
        (LyricsProviderId::BetterLyrics, LyricsSyncMode::Line) => Some(6),
        (LyricsProviderId::BiniLyrics, LyricsSyncMode::Syllable) => Some(7),
        (LyricsProviderId::BiniLyrics, LyricsSyncMode::Word) => Some(8),
        (LyricsProviderId::BiniLyrics, LyricsSyncMode::Line) => Some(9),
        (LyricsProviderId::LrcLib, LyricsSyncMode::Line) => Some(10),
        (LyricsProviderId::OriginalSynced, LyricsSyncMode::Syllable) => Some(11),
        (LyricsProviderId::OriginalSynced, LyricsSyncMode::Word) => Some(12),
        (LyricsProviderId::OriginalSynced, LyricsSyncMode::Line) => Some(13),
        (LyricsProviderId::LrcLib, LyricsSyncMode::Plain) => Some(14),
        (LyricsProviderId::YouTubeMusic, LyricsSyncMode::Plain) => Some(15),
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

        let (qq_music, better, bini, lrclib) = tokio::join!(
            fetch_qq_music(http, &clean_title, main_artist, duration_secs, duration_ms),
            fetch_better_lyrics(http, &clean_title, main_artist, duration_secs, duration_ms, None),
            fetch_binilyrics(http, &clean_title, main_artist, duration_secs, duration_ms),
            fetch_lrclib(http, &clean_title, main_artist, duration_secs, duration_ms),
        );

        let mut synced_candidates = Vec::new();
        let mut plain_candidates = Vec::new();

        for (provider, maybe_lyrics) in [
            (LyricsProviderId::QqMusicPortato, qq_music),
            (LyricsProviderId::BetterLyrics, better),
            (LyricsProviderId::BiniLyrics, bini),
            (LyricsProviderId::LrcLib, lrclib),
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

        if let Some(lrclib_plain) = pick_best_ranked(plain_candidates) {
            self.write_cache(clean_id, &lrclib_plain);
            return lrclib_plain;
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
    let (qq_music, better, bini, lrclib) = tokio::join!(
        fetch_qq_music(http, original_title, artist, duration_secs, duration_ms),
        fetch_better_lyrics(http, original_title, artist, duration_secs, duration_ms, None),
        fetch_binilyrics(http, original_title, artist, duration_secs, duration_ms),
        fetch_lrclib(http, original_title, artist, duration_secs, duration_ms),
    );
    let mut synced = Vec::new();
    let mut unused_plain = Vec::new();
    for (provider, maybe_item) in [
        (LyricsProviderId::QqMusicPortato, qq_music),
        (LyricsProviderId::BetterLyrics, better),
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

/// Decodifica entidades HTML comunes devueltas por el endpoint directo de QQ Music.
pub fn decode_qq_html_entities(raw: &str) -> String {
    raw.replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&#32;", " ")
        .replace("&#58;", ":")
        .replace("&#40;", "(")
        .replace("&#41;", ")")
        .replace("&#45;", "-")
        .replace("&#46;", ".")
        .replace("&quot;", "\"")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
}

async fn fetch_qq_music(
    http: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<u32>,
    duration_ms: u64,
) -> Option<TrackLyrics> {
    if let Some(proxy_hit) =
        fetch_better_lyrics(http, title, artist, duration_secs, duration_ms, Some("qq")).await
        && matches!(
            proxy_hit.sync_mode,
            LyricsSyncMode::Syllable | LyricsSyncMode::Word | LyricsSyncMode::Line
        )
    {
        return Some(proxy_hit);
    }
    fetch_qq_music_direct(http, title, artist, duration_secs, duration_ms).await
}

async fn fetch_qq_music_direct(
    http: &reqwest::Client,
    title: &str,
    artist: &str,
    duration_secs: Option<u32>,
    duration_ms: u64,
) -> Option<TrackLyrics> {
    if title.is_empty() {
        return None;
    }
    let query_text = format!("{title} {artist}");
    let search_response = http
        .get(QQ_SEARCH_API)
        .query(&[
            ("w", query_text.as_str()),
            ("format", "json"),
            ("p", "1"),
            ("n", "5"),
        ])
        .header("Referer", QQ_REFERER)
        .header("User-Agent", QQ_USER_AGENT)
        .timeout(Duration::from_secs(REQUEST_TIMEOUT_SECS))
        .send()
        .await
        .ok()?;
    if !search_response.status().is_success() {
        return None;
    }
    let search_json: Value = search_response.json().await.ok()?;
    let list = search_json["data"]["song"]["list"].as_array()?;
    let target_secs = duration_secs.filter(|secs| *secs > 0).map(f64::from);

    let best_song = list
        .iter()
        .filter(|song| {
            let Some(target) = target_secs else {
                return true;
            };
            song["interval"]
                .as_f64()
                .is_some_and(|dur| (dur - target).abs() <= 6.0)
        })
        .min_by_key(|song| {
            target_secs
                .and_then(|target| {
                    song["interval"]
                        .as_f64()
                        .map(|dur| ((dur - target).abs() * 10.0) as u64)
                })
                .unwrap_or(0)
        })?;
    let song_mid = best_song["songmid"]
        .as_str()
        .or_else(|| best_song["mid"].as_str())?
        .trim();
    if song_mid.is_empty() {
        return None;
    }

    let lyric_response = http
        .get(QQ_LYRIC_API)
        .query(&[
            ("songmid", song_mid),
            ("format", "json"),
            ("g_tk", "5381"),
            ("nobase64", "1"),
        ])
        .header("Referer", QQ_REFERER)
        .header("User-Agent", QQ_USER_AGENT)
        .timeout(Duration::from_secs(REQUEST_TIMEOUT_SECS))
        .send()
        .await
        .ok()?;
    if !lyric_response.status().is_success() {
        return None;
    }
    let lyric_json: Value = lyric_response.json().await.ok()?;
    let raw_lyric = lyric_json["lyric"].as_str()?.trim();
    if raw_lyric.is_empty() {
        return None;
    }
    let decoded_lrc = if raw_lyric.contains('[') {
        raw_lyric.to_owned()
    } else {
        let bytes = base64::engine::general_purpose::STANDARD
            .decode(raw_lyric)
            .ok()?;
        String::from_utf8(bytes).ok()?
    };
    let clean_lrc = decode_qq_html_entities(&decoded_lrc);
    let (sync_mode, lines) = parse_lrc_lyrics(&clean_lrc, duration_ms);
    if lines.is_empty()
        || !matches!(
            sync_mode,
            LyricsSyncMode::Syllable | LyricsSyncMode::Word | LyricsSyncMode::Line
        )
    {
        return None;
    }
    Some(TrackLyrics {
        provider: LyricsProviderId::QqMusicPortato.display_name().to_owned(),
        sync_mode,
        lines,
    })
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
