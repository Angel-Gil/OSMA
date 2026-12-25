//! Enriquecimiento de metadatos (Deezer + iTunes + Letras) y nombre de archivo descargado.

use std::time::Duration;

use serde_json::Value;

use crate::lyrics::LyricsResolver;
use crate::lyrics_parsers::clean_song_title;
use crate::models::{LyricsSyncMode, TrackItem};
use crate::web_remix::WebRemixClient;

const METADATA_TIMEOUT_SECS: u64 = 5;
const MAX_FILE_STEM_CHARS: usize = 160;
const DURATION_TOLERANCE_SECS: i64 = 18;

#[derive(Clone, Debug, Default)]
pub struct EnrichedTrackMetadata {
    pub title: String,
    pub artists: Vec<String>,
    pub album: Option<String>,
    pub album_artist: Option<String>,
    pub track_number: Option<u32>,
    pub total_tracks: Option<u32>,
    pub disc_number: Option<u32>,
    pub total_discs: Option<u32>,
    pub release_date: Option<String>,
    pub year: Option<u32>,
    pub genre: Option<String>,
    pub isrc: Option<String>,
    pub bpm: Option<u32>,
    pub copyright: Option<String>,
    pub lyrics: Option<String>,
    pub cover_bytes: Option<Vec<u8>>,
}

#[derive(Default)]
struct DeezerInfo {
    title: Option<String>,
    artists: Vec<String>,
    album: Option<String>,
    album_artist: Option<String>,
    track_number: Option<u32>,
    disc_number: Option<u32>,
    release_date: Option<String>,
    isrc: Option<String>,
    bpm: Option<u32>,
    cover_url: Option<String>,
}

#[derive(Default)]
struct ItunesInfo {
    title: Option<String>,
    artists: Vec<String>,
    album: Option<String>,
    track_number: Option<u32>,
    total_tracks: Option<u32>,
    disc_number: Option<u32>,
    total_discs: Option<u32>,
    release_date: Option<String>,
    genre: Option<String>,
    copyright: Option<String>,
    cover_url: Option<String>,
}

/// Construye el nombre base `"Nombre Canción - Artista, Colaboradores"` seguro para disco.
pub fn build_download_file_stem(title: &str, artists: &[String]) -> String {
    let clean_title = clean_song_title(title);
    let base_title = if clean_title.is_empty() {
        title.trim().to_owned()
    } else {
        clean_title
    };
    let clean_artists: Vec<String> = artists
        .iter()
        .map(|name| name.trim())
        .filter(|name| !name.is_empty())
        .map(str::to_owned)
        .collect();
    let raw = if clean_artists.is_empty() {
        base_title
    } else {
        format!("{base_title} - {}", clean_artists.join(", "))
    };
    sanitize_file_stem(&raw)
}

/// Reune los metadatos mas precisos disponibles desde Deezer, iTunes, Letras y YouTube Music.
pub async fn enrich_track_metadata(
    http: &reqwest::Client,
    web_client: &WebRemixClient,
    lyrics_resolver: &LyricsResolver,
    track: &TrackItem,
) -> EnrichedTrackMetadata {
    let (base_title, title_feats) = split_title_and_features(&track.title);
    let mut base_artists: Vec<String> = track
        .artists
        .iter()
        .map(|link| link.name.trim().to_owned())
        .filter(|name| !name.is_empty())
        .collect();
    for feat in title_feats {
        push_unique_ci(&mut base_artists, &feat);
    }
    let main_artist = base_artists.first().cloned().unwrap_or_default();
    let query = format!("{base_title} {main_artist}").trim().to_owned();

    let (deezer_opt, itunes_opt, track_lyrics) = tokio::join!(
        fetch_deezer_info(http, &query, &base_title, &main_artist, track.duration_seconds),
        fetch_itunes_info(http, &query, &base_title, &main_artist, track.duration_seconds),
        lyrics_resolver.fetch_lyrics(
            http,
            web_client,
            &track.video_id,
            &base_title,
            &main_artist,
            track.duration_seconds,
        )
    );

    let deezer = deezer_opt.unwrap_or_default();
    let itunes = itunes_opt.unwrap_or_default();

    let title = deezer
        .title
        .filter(|value| !value.trim().is_empty())
        .or_else(|| itunes.title.filter(|value| !value.trim().is_empty()))
        .unwrap_or(base_title);

    let mut artists = Vec::new();
    for source_list in [&deezer.artists, &itunes.artists, &base_artists] {
        for artist in source_list {
            push_unique_ci(&mut artists, artist);
        }
    }
    if artists.is_empty() {
        artists.push("Artista desconocido".to_owned());
    }

    let album = deezer
        .album
        .or(itunes.album)
        .or_else(|| track.album.as_ref().map(|a| a.name.clone()));
    let album_artist = deezer
        .album_artist
        .or_else(|| artists.first().cloned());
    let release_date = deezer.release_date.or(itunes.release_date);
    let year = release_date
        .as_deref()
        .and_then(|date| date.get(0..4))
        .and_then(|raw| raw.parse::<u32>().ok());
    let lyrics = if track_lyrics.sync_mode != LyricsSyncMode::Unavailable {
        let joined = track_lyrics
            .lines
            .iter()
            .filter(|line| !line.is_instrumental && !line.text.trim().is_empty())
            .map(|line| line.text.trim())
            .collect::<Vec<_>>()
            .join("\n");
        (!joined.is_empty()).then_some(joined)
    } else {
        None
    };

    let yt_cover = track
        .thumbnails
        .iter()
        .max_by_key(|t| u64::from(t.width) * u64::from(t.height))
        .map(|t| t.url.clone());
    let cover_bytes = download_first_cover(
        http,
        [deezer.cover_url, itunes.cover_url, yt_cover],
    )
    .await;

    EnrichedTrackMetadata {
        title,
        artists,
        album,
        album_artist,
        track_number: deezer.track_number.or(itunes.track_number),
        total_tracks: itunes.total_tracks,
        disc_number: deezer.disc_number.or(itunes.disc_number),
        total_discs: itunes.total_discs,
        release_date,
        year,
        genre: itunes.genre,
        isrc: deezer.isrc,
        bpm: deezer.bpm,
        copyright: itunes.copyright,
        lyrics,
        cover_bytes,
    }
}

/// Extrae colaboradores dentro de parentesis o tras `feat.`/`ft.` y devuelve titulo limpio.
pub fn split_title_and_features(raw_title: &str) -> (String, Vec<String>) {
    let mut feats = Vec::new();
    let cleaned = clean_song_title(raw_title);
    let mut base = cleaned.clone();

    for marker in [" (feat. ", " (ft. ", " (featuring ", " (con ", " feat. ", " ft. ", " featuring "] {
        if let Some(pos) = base.to_lowercase().find(marker) {
            let tail = &base[pos + marker.len()..];
            let end = tail.find(')').unwrap_or(tail.len());
            let names_part = &tail[..end];
            for name in split_artist_list(names_part) {
                push_unique_ci(&mut feats, &name);
            }
            let suffix = if end < tail.len() { &tail[end + 1..] } else { "" };
            base = format!("{}{suffix}", base[..pos].trim_end()).trim().to_owned();
        }
    }
    let final_title = if base.is_empty() { cleaned } else { base };
    (final_title, feats)
}

async fn fetch_deezer_info(
    http: &reqwest::Client,
    query: &str,
    target_title: &str,
    target_artist: &str,
    duration_secs: Option<u32>,
) -> Option<DeezerInfo> {
    if query.is_empty() {
        return None;
    }
    let response = http
        .get("https://api.deezer.com/search")
        .query(&[("q", query), ("limit", "5")])
        .timeout(Duration::from_secs(METADATA_TIMEOUT_SECS))
        .send()
        .await
        .ok()?;
    let payload: Value = response.json().await.ok()?;
    let best = payload["data"].as_array()?.iter().find(|item| {
        let title_ok = titles_roughly_match(item["title"].as_str().unwrap_or(""), target_title);
        let artist_ok = target_artist.is_empty()
            || item["artist"]["name"]
                .as_str()
                .is_some_and(|a| artists_roughly_match(a, target_artist));
        let duration_ok = match (duration_secs, item["duration"].as_i64()) {
            (Some(want), Some(got)) => (i64::from(want) - got).abs() <= DURATION_TOLERANCE_SECS,
            _ => true,
        };
        title_ok && artist_ok && duration_ok
    })?;

    let track_id = best["id"].as_u64()?;
    let detail_resp = http
        .get(format!("https://api.deezer.com/track/{track_id}"))
        .timeout(Duration::from_secs(METADATA_TIMEOUT_SECS))
        .send()
        .await
        .ok()?;
    let detail: Value = detail_resp.json().await.ok()?;

    let mut artists = Vec::new();
    if let Some(contribs) = detail["contributors"].as_array() {
        for item in contribs {
            if let Some(name) = item["name"].as_str() {
                push_unique_ci(&mut artists, name);
            }
        }
    }
    if artists.is_empty()
        && let Some(main) = detail["artist"]["name"].as_str()
    {
        artists.push(main.to_owned());
    }

    let raw_bpm = detail["bpm"].as_f64().unwrap_or(0.0);
    let bpm = (raw_bpm >= 20.0 && raw_bpm <= 400.0).then_some(raw_bpm.round() as u32);
    let cover_url = detail["album"]["cover_xl"]
        .as_str()
        .or_else(|| detail["album"]["cover_big"].as_str())
        .map(str::to_owned);

    Some(DeezerInfo {
        title: detail["title_short"]
            .as_str()
            .or_else(|| detail["title"].as_str())
            .map(str::to_owned),
        artists,
        album: detail["album"]["title"].as_str().map(str::to_owned),
        album_artist: detail["artist"]["name"].as_str().map(str::to_owned),
        track_number: detail["track_position"].as_u64().map(|v| v as u32),
        disc_number: detail["disk_number"].as_u64().map(|v| v as u32),
        release_date: detail["release_date"]
            .as_str()
            .filter(|d| !d.is_empty())
            .map(str::to_owned),
        isrc: detail["isrc"]
            .as_str()
            .filter(|v| !v.is_empty())
            .map(str::to_owned),
        bpm,
        cover_url,
    })
}

async fn fetch_itunes_info(
    http: &reqwest::Client,
    query: &str,
    target_title: &str,
    target_artist: &str,
    duration_secs: Option<u32>,
) -> Option<ItunesInfo> {
    if query.is_empty() {
        return None;
    }
    let response = http
        .get("https://itunes.apple.com/search")
        .query(&[("entity", "song"), ("limit", "5"), ("term", query)])
        .timeout(Duration::from_secs(METADATA_TIMEOUT_SECS))
        .send()
        .await
        .ok()?;
    let payload: Value = response.json().await.ok()?;
    let best = payload["results"].as_array()?.iter().find(|item| {
        let title_ok = titles_roughly_match(item["trackName"].as_str().unwrap_or(""), target_title);
        let artist_ok = target_artist.is_empty()
            || item["artistName"]
                .as_str()
                .is_some_and(|a| artists_roughly_match(a, target_artist));
        let duration_ok = match (duration_secs, item["trackTimeMillis"].as_i64()) {
            (Some(want), Some(ms)) => (i64::from(want) - (ms / 1000)).abs() <= DURATION_TOLERANCE_SECS,
            _ => true,
        };
        title_ok && artist_ok && duration_ok
    })?;

    let artist_line = best["artistName"].as_str().unwrap_or("");
    let artists = split_artist_list(artist_line);
    let cover_url = best["artworkUrl100"]
        .as_str()
        .map(|url| url.replace("100x100bb", "1000x1000bb"));
    let release_date = best["releaseDate"]
        .as_str()
        .and_then(|raw| raw.get(0..10))
        .map(str::to_owned);

    Some(ItunesInfo {
        title: best["trackName"].as_str().map(str::to_owned),
        artists,
        album: best["collectionName"].as_str().map(str::to_owned),
        track_number: best["trackNumber"].as_u64().map(|v| v as u32),
        total_tracks: best["trackCount"].as_u64().map(|v| v as u32),
        disc_number: best["discNumber"].as_u64().map(|v| v as u32),
        total_discs: best["discCount"].as_u64().map(|v| v as u32),
        release_date,
        genre: best["primaryGenreName"].as_str().map(str::to_owned),
        copyright: best["copyright"].as_str().map(str::to_owned),
        cover_url,
    })
}

async fn download_first_cover(
    http: &reqwest::Client,
    candidates: [Option<String>; 3],
) -> Option<Vec<u8>> {
    for url in candidates.into_iter().flatten() {
        if url.trim().is_empty() {
            continue;
        }
        let Ok(response) = http
            .get(&url)
            .timeout(Duration::from_secs(METADATA_TIMEOUT_SECS))
            .send()
            .await
        else {
            continue;
        };
        if !response.status().is_success() {
            continue;
        }
        if let Ok(bytes) = response.bytes().await
            && bytes.len() > 256
        {
            return Some(bytes.to_vec());
        }
    }
    None
}

fn split_artist_list(raw: &str) -> Vec<String> {
    raw.replace(" & ", ", ")
        .replace(" x ", ", ")
        .replace(" feat. ", ", ")
        .replace(" ft. ", ", ")
        .split(',')
        .map(str::trim)
        .filter(|part| !part.is_empty())
        .map(str::to_owned)
        .collect()
}

fn push_unique_ci(list: &mut Vec<String>, candidate: &str) {
    let trimmed = candidate.trim();
    if trimmed.is_empty() {
        return;
    }
    let lower = trimmed.to_lowercase();
    if !list.iter().any(|existing| existing.to_lowercase() == lower) {
        list.push(trimmed.to_owned());
    }
}

fn titles_roughly_match(left: &str, right: &str) -> bool {
    let a = normalize_match_text(left);
    let b = normalize_match_text(right);
    !a.is_empty() && !b.is_empty() && (a.contains(&b) || b.contains(&a))
}

fn artists_roughly_match(left: &str, right: &str) -> bool {
    let a = normalize_match_text(left);
    let b = normalize_match_text(right);
    !a.is_empty() && !b.is_empty() && (a.contains(&b) || b.contains(&a))
}

fn normalize_match_text(raw: &str) -> String {
    raw.to_lowercase()
        .chars()
        .filter(|ch| ch.is_alphanumeric() || ch.is_whitespace())
        .collect::<String>()
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

fn sanitize_file_stem(raw: &str) -> String {
    let replaced: String = raw
        .chars()
        .map(|ch| match ch {
            '/' | '\\' | ':' | '*' | '?' | '"' | '<' | '>' | '|' => ' ',
            other if other.is_control() => ' ',
            other => other,
        })
        .collect();
    let collapsed = replaced
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .trim_matches([' ', '.'])
        .to_owned();
    let truncated: String = collapsed.chars().take(MAX_FILE_STEM_CHARS).collect();
    let trimmed = truncated.trim_matches([' ', '.']).to_owned();
    if trimmed.is_empty() {
        "cancion_ytma".to_owned()
    } else {
        trimmed
    }
}
