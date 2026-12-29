//! Priorización, deduplicación y verificación estricta de pistas Topic / Art Track (`ATV`).

use std::collections::{HashMap, HashSet};

use crate::lyrics_parsers::clean_song_title;
use crate::models::TrackItem;

const VERSION_MODIFIERS: &[&str] = &[
    "remix",
    "live",
    "en vivo",
    "acoustic",
    "acustico",
    "slowed",
    "sped up",
    "instrumental",
    "karaoke",
    "cover",
    "demo",
    "session",
];

const PLACEHOLDER_ARTISTS: &[&str] = &["youtube music", "artista desconocido", "unknown artist"];

const GENERIC_ARTIST_TOKENS: &[&str] = &[
    "artista", "artist", "banda", "grupo", "orquesta", "music", "musica", "oficial", "official",
    "records", "canal", "channel", "studio", "studios", "feat", "with", "from", "los", "las",
    "the",
];

/// Limpia sufijos habituales de canales como `" - Topic"`, `"VEVO"` u `"Official"`.
pub fn clean_artist_name(raw: &str) -> String {
    let mut cleaned = raw.trim().to_owned();
    for suffix in [" - topic", " vevo", "vevo", " official"] {
        if cleaned.len() > suffix.len() && cleaned.to_ascii_lowercase().ends_with(suffix) {
            let cut = cleaned.len() - suffix.len();
            cleaned.truncate(cut);
            cleaned = cleaned.trim().to_owned();
        }
    }
    cleaned
}

fn normalize_text(raw: &str) -> String {
    let mut out = String::with_capacity(raw.len());
    let mut last_space = true;
    for ch in raw.chars() {
        let mapped = fold_accent(ch);
        if mapped.is_alphanumeric() {
            for lower in mapped.to_lowercase() {
                out.push(lower);
            }
            last_space = false;
        } else if !last_space {
            out.push(' ');
            last_space = true;
        }
    }
    out.trim().to_owned()
}

fn fold_accent(ch: char) -> char {
    match ch {
        'á' | 'à' | 'ä' | 'â' | 'ã' | 'Á' | 'À' | 'Ä' | 'Â' | 'Ã' => 'a',
        'é' | 'è' | 'ë' | 'ê' | 'É' | 'È' | 'Ë' | 'Ê' => 'e',
        'í' | 'ì' | 'ï' | 'î' | 'Í' | 'Ì' | 'Ï' | 'Î' => 'i',
        'ó' | 'ò' | 'ö' | 'ô' | 'õ' | 'Ó' | 'Ò' | 'Ö' | 'Ô' | 'Õ' => 'o',
        'ú' | 'ù' | 'ü' | 'û' | 'Ú' | 'Ù' | 'Ü' | 'Û' => 'u',
        'ñ' | 'Ñ' => 'n',
        'ç' | 'Ç' => 'c',
        other => other,
    }
}

fn primary_artist_clean(track: &TrackItem) -> String {
    track
        .artists
        .first()
        .map(|artist| clean_artist_name(&artist.name))
        .unwrap_or_default()
}

fn is_placeholder_artist(norm_artist: &str) -> bool {
    norm_artist.is_empty() || PLACEHOLDER_ARTISTS.contains(&norm_artist)
}

/// Genera una clave normalizada `"<titulo>|<artista>"` para deduplicar Topic vs. video.
pub fn normalized_track_signature(track: &TrackItem) -> String {
    let title_norm = normalize_text(&clean_song_title(&track.title));
    if title_norm.is_empty() {
        return String::new();
    }
    let artist_norm = normalize_text(&primary_artist_clean(track));
    if is_placeholder_artist(&artist_norm) {
        return format!("{title_norm}|");
    }
    format!("{title_norm}|{artist_norm}")
}

/// Deduplica pistas equivalentes conservando la versión Topic y las coloca primero.
pub fn prioritize_and_deduplicate_tracks(tracks: Vec<TrackItem>) -> Vec<TrackItem> {
    let mut selected: Vec<TrackItem> = Vec::with_capacity(tracks.len());
    let mut seen_ids: HashSet<String> = HashSet::new();
    let mut sig_to_index: HashMap<String, usize> = HashMap::new();

    for track in tracks {
        if !seen_ids.insert(track.video_id.clone()) {
            continue;
        }
        let sig = normalized_track_signature(&track);
        if !sig.is_empty()
            && let Some(&existing_idx) = sig_to_index.get(&sig)
        {
            if track.is_topic_audio && !selected[existing_idx].is_topic_audio {
                selected[existing_idx] = track;
            }
            continue;
        }
        if !sig.is_empty() {
            sig_to_index.insert(sig, selected.len());
        }
        selected.push(track);
    }

    let (topic, normal): (Vec<_>, Vec<_>) =
        selected.into_iter().partition(|track| track.is_topic_audio);
    let mut ordered = Vec::with_capacity(topic.len() + normal.len());
    ordered.extend(topic);
    ordered.extend(normal);
    ordered
}

/// Construye una consulta limpia para buscar la versión Topic (`Songs`) de una pista.
pub fn build_topic_search_query(track: &TrackItem) -> Option<String> {
    let clean_title = clean_song_title(&track.title);
    if clean_title.trim().is_empty() {
        return None;
    }
    let artist = primary_artist_clean(track);
    let artist_norm = normalize_text(&artist);
    let query = if is_placeholder_artist(&artist_norm) {
        clean_title
    } else {
        format!("{clean_title} {artist}")
    };
    let trimmed = query.trim();
    (trimmed.chars().count() >= 3).then(|| trimmed.to_owned())
}

/// Valida que un candidato sea una versión Topic equivalente sin confundir remixes ni covers.
pub fn is_strict_topic_match(source: &TrackItem, candidate: &TrackItem) -> bool {
    if !candidate.is_topic_audio || candidate.video_id == source.video_id {
        return false;
    }
    if has_conflicting_modifier(&source.title, &candidate.title) {
        return false;
    }
    if !titles_match(&source.title, &candidate.title) {
        return false;
    }
    if !artists_match(source, candidate) {
        return false;
    }
    durations_compatible(source.duration_seconds, candidate.duration_seconds)
}

fn has_conflicting_modifier(source_title: &str, candidate_title: &str) -> bool {
    let src_norm = format!(" {} ", normalize_text(source_title));
    let cand_norm = format!(" {} ", normalize_text(candidate_title));
    VERSION_MODIFIERS.iter().any(|modifier| {
        let needle = format!(" {modifier} ");
        src_norm.contains(&needle) != cand_norm.contains(&needle)
    })
}

fn titles_match(source_title: &str, candidate_title: &str) -> bool {
    let src = normalize_text(&clean_song_title(source_title));
    let cand = normalize_text(&clean_song_title(candidate_title));
    if src.is_empty() || cand.is_empty() {
        return false;
    }
    if src == cand {
        return true;
    }
    let shorter = src.len().min(cand.len()) as f32;
    let longer = src.len().max(cand.len()) as f32;
    if (src.contains(&cand) || cand.contains(&src)) && (shorter / longer) >= 0.70 {
        return true;
    }
    token_jaccard(&src, &cand) >= 0.75
}

fn token_jaccard(left: &str, right: &str) -> f32 {
    let left_tokens: HashSet<&str> = left.split_whitespace().collect();
    let right_tokens: HashSet<&str> = right.split_whitespace().collect();
    if left_tokens.is_empty() || right_tokens.is_empty() {
        return 0.0;
    }
    let intersection = left_tokens.intersection(&right_tokens).count() as f32;
    let union = left_tokens.union(&right_tokens).count() as f32;
    intersection / union
}

fn artists_match(source: &TrackItem, candidate: &TrackItem) -> bool {
    let src_artist = normalize_text(&primary_artist_clean(source));
    let cand_artists: Vec<String> = candidate
        .artists
        .iter()
        .map(|a| normalize_text(&clean_artist_name(&a.name)))
        .filter(|a| !a.is_empty())
        .collect();
    if cand_artists.is_empty() {
        return false;
    }

    if is_placeholder_artist(&src_artist) {
        let src_title_norm = normalize_text(&source.title);
        return cand_artists
            .iter()
            .any(|cand| cand.len() >= 3 && src_title_norm.contains(cand.as_str()));
    }

    cand_artists.iter().any(|cand| {
        if cand == &src_artist {
            return true;
        }
        if cand.len() >= 3
            && src_artist.len() >= 3
            && (cand.contains(&src_artist) || src_artist.contains(cand.as_str()))
        {
            return true;
        }
        let src_tokens: HashSet<&str> = src_artist
            .split_whitespace()
            .filter(|t| t.len() >= 4 && !GENERIC_ARTIST_TOKENS.contains(t))
            .collect();
        let cand_tokens: HashSet<&str> = cand
            .split_whitespace()
            .filter(|t| t.len() >= 4 && !GENERIC_ARTIST_TOKENS.contains(t))
            .collect();
        if src_tokens.is_empty() || cand_tokens.is_empty() {
            return false;
        }
        let shared = src_tokens.intersection(&cand_tokens).count() as f32;
        let min_len = src_tokens.len().min(cand_tokens.len()) as f32;
        shared / min_len >= 0.50
    })
}

fn durations_compatible(source_secs: Option<u32>, candidate_secs: Option<u32>) -> bool {
    match (source_secs, candidate_secs) {
        (Some(src), Some(cand)) => {
            // Permite intros/outros de hasta 35s en videos musicales oficiales.
            (src >= cand && src - cand <= 35) || src.abs_diff(cand) <= 15
        }
        _ => true,
    }
}
