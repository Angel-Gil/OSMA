//! Parsers de letras en formato LRC, Rich-LRC palabra por palabra, TTML y texto plano.

use crate::models::{LyricLine, LyricWord, LyricsSyncMode};

const INSTRUMENTAL_GAP_MS: u64 = 5_000;
const NOISE_KEYWORDS: &[&str] = &[
    "official video",
    "official audio",
    "official music video",
    "lyric video",
    "lyrics",
    "visualizer",
    "audio oficial",
    "video oficial",
    "letra",
    "hd",
    "4k",
];

const ORIGINAL_NOISE_KEYWORDS: &[&str] = &[
    "official",
    "video",
    "audio",
    "lyrics",
    "lyric",
    "visualizer",
    "letra",
    "remix",
    "live",
    "en vivo",
    "acoustic",
    "acustico",
    "acústico",
    "slowed",
    "sped up",
    "reverb",
    "remaster",
    "remastered",
    "feat.",
    "feat ",
    "ft.",
    "ft ",
    "hd",
    "4k",
];

/// Limpia sufijos entre parentesis/corchetes como `(Official Video)` o `[Visualizer]`.
pub fn clean_song_title(raw: &str) -> String {
    strip_bracketed_keywords(raw, NOISE_KEYWORDS)
}

/// Limpia sufijos de version (`Remix`, `Live`, `Acoustic`, `Slowed`, `feat.`, `- Live`, etc.)
/// para buscar la letra sincronizada a partir de la version original.
pub fn clean_original_song_title(raw: &str) -> String {
    let base = strip_bracketed_keywords(raw, ORIGINAL_NOISE_KEYWORDS);
    let trimmed_dash = if let Some((head, tail)) = base.rsplit_once(" - ") {
        let lower_tail = tail.trim().to_ascii_lowercase();
        if ORIGINAL_NOISE_KEYWORDS.iter().any(|kw| lower_tail.contains(kw)) {
            head.trim()
        } else {
            base.as_str()
        }
    } else {
        base.as_str()
    };
    trimmed_dash
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

fn strip_bracketed_keywords(raw: &str, keywords: &[&str]) -> String {
    let mut cleaned = String::with_capacity(raw.len());
    let mut chars = raw.chars().peekable();

    while let Some(ch) = chars.next() {
        if ch == '(' || ch == '[' {
            let closer = if ch == '(' { ')' } else { ']' };
            let mut inner = String::new();
            let mut closed = false;
            for next_ch in chars.by_ref() {
                if next_ch == closer {
                    closed = true;
                    break;
                }
                inner.push(next_ch);
            }
            let lower = inner.trim().to_ascii_lowercase();
            let matches = keywords.iter().any(|keyword| lower.contains(keyword));
            if !closed || !matches {
                cleaned.push(ch);
                cleaned.push_str(&inner);
                if closed {
                    cleaned.push(closer);
                }
            }
        } else {
            cleaned.push(ch);
        }
    }

    cleaned
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .trim()
        .to_owned()
}

/// Parsea LRC estandar `[mm:ss.xx]` y Rich-LRC `<mm:ss.xx>palabra`.
pub fn parse_lrc_lyrics(lrc_text: &str, duration_ms: u64) -> (LyricsSyncMode, Vec<LyricLine>) {
    let mut raw_lines = Vec::new();
    let mut has_word_sync = false;

    for raw_line in lrc_text.lines() {
        let trimmed = raw_line.trim();
        let (timestamps, body) = extract_lrc_line_timestamps(trimmed);
        if timestamps.is_empty() {
            continue;
        }
        let words = parse_rich_lrc_words(body);
        if !words.is_empty() {
            has_word_sync = true;
        }
        let display_text = if !words.is_empty() {
            words
                .iter()
                .map(|word| word.text.as_str())
                .collect::<Vec<_>>()
                .join(" ")
        } else {
            body.trim().to_owned()
        };

        for start_ms in timestamps {
            raw_lines.push(LyricLine {
                start_ms,
                end_ms: 0,
                text: display_text.clone(),
                words: words.clone(),
                is_instrumental: display_text.is_empty(),
            });
        }
    }

    raw_lines.sort_by_key(|line| line.start_ms);
    let finalized = finalize_timings(raw_lines, duration_ms);
    let mode = if finalized.is_empty() {
        LyricsSyncMode::Unavailable
    } else if has_word_sync {
        LyricsSyncMode::Word
    } else {
        LyricsSyncMode::Line
    };
    (mode, finalized)
}

/// Parsea TTML XML (Better Lyrics / Unison / BiniLyrics) con soporte de silaba/palabra.
pub fn parse_ttml_lyrics(xml_text: &str, duration_ms: u64) -> Option<(LyricsSyncMode, Vec<LyricLine>)> {
    let doc = roxmltree::Document::parse(xml_text).ok()?;
    let root_timing = doc
        .root_element()
        .attributes()
        .find(|attr| attr.name() == "timing")
        .map(|attr| attr.value().to_ascii_lowercase());
    let mut lines = Vec::new();
    let mut has_word_sync = false;
    let mut has_syllable_split = false;

    for node in doc.descendants().filter(|item| item.has_tag_name("p")) {
        let Some(begin_ms) = node.attribute("begin").and_then(parse_timestamp_ms) else {
            continue;
        };
        let end_ms = node.attribute("end").and_then(parse_timestamp_ms).unwrap_or(0);
        let (words, joined_text, line_has_syllables) = extract_ttml_words_and_text(node);
        if !words.is_empty() {
            has_word_sync = true;
            if line_has_syllables {
                has_syllable_split = true;
            }
        }
        let plain_text = if !joined_text.is_empty() {
            joined_text
        } else {
            node.descendants()
                .filter(|child| child.is_text())
                .filter_map(|child| child.text())
                .collect::<String>()
                .split_whitespace()
                .collect::<Vec<_>>()
                .join(" ")
        };

        if plain_text.is_empty() {
            continue;
        }
        lines.push(LyricLine {
            start_ms: begin_ms,
            end_ms,
            text: plain_text,
            words,
            is_instrumental: false,
        });
    }

    if lines.is_empty() {
        return None;
    }
    lines.sort_by_key(|line| line.start_ms);
    let finalized = finalize_timings(lines, duration_ms);
    let mode = if has_syllable_split
        || (has_word_sync && root_timing.as_deref() == Some("syllable"))
    {
        LyricsSyncMode::Syllable
    } else if has_word_sync || root_timing.as_deref() == Some("word") {
        LyricsSyncMode::Word
    } else {
        LyricsSyncMode::Line
    };
    Some((mode, finalized))
}

pub fn parse_plain_lyrics(text: &str) -> Vec<LyricLine> {
    text.lines()
        .map(str::trim)
        .filter(|line| !line.is_empty())
        .map(|line| LyricLine {
            start_ms: 0,
            end_ms: 0,
            text: line.to_owned(),
            words: Vec::new(),
            is_instrumental: false,
        })
        .collect()
}

fn extract_ttml_words_and_text(paragraph: roxmltree::Node<'_, '_>) -> (Vec<LyricWord>, String, bool) {
    let mut words = Vec::new();
    let mut joined = String::new();
    let mut has_syllables = false;
    let mut last_was_span = false;
    let mut saw_whitespace_between_spans = true;

    for child in paragraph.children() {
        if child.is_text() {
            let raw = child.text().unwrap_or_default();
            if raw.chars().any(char::is_whitespace) {
                saw_whitespace_between_spans = true;
                if !joined.is_empty() && !joined.ends_with(' ') {
                    joined.push(' ');
                }
            }
            continue;
        }
        if !child.has_tag_name("span") {
            continue;
        }
        let Some(begin_ms) = child.attribute("begin").and_then(parse_timestamp_ms) else {
            continue;
        };
        let end_ms = child
            .attribute("end")
            .and_then(parse_timestamp_ms)
            .unwrap_or(begin_ms + 300);
        let raw_text = child
            .descendants()
            .filter(|desc| desc.is_text())
            .filter_map(|desc| desc.text())
            .collect::<String>();
        let trimmed = raw_text.trim();
        if trimmed.is_empty() {
            continue;
        }
        let has_leading_space = raw_text.starts_with(char::is_whitespace);
        let has_trailing_space = raw_text.ends_with(char::is_whitespace);
        let glued_to_prev = last_was_span && !saw_whitespace_between_spans && !has_leading_space;
        if glued_to_prev {
            has_syllables = true;
        } else if !joined.is_empty() && !joined.ends_with(' ') {
            joined.push(' ');
        }
        joined.push_str(trimmed);
        let stored_text = if glued_to_prev {
            trimmed.to_owned()
        } else if !words.is_empty() {
            format!(" {trimmed}")
        } else {
            trimmed.to_owned()
        };
        words.push(LyricWord {
            start_ms: begin_ms,
            end_ms: end_ms.max(begin_ms + 50),
            text: stored_text,
        });
        last_was_span = true;
        saw_whitespace_between_spans = has_trailing_space;
    }

    (words, joined.trim().to_owned(), has_syllables)
}

fn extract_lrc_line_timestamps(line: &str) -> (Vec<u64>, &str) {
    let mut timestamps = Vec::new();
    let mut rest = line;
    while rest.starts_with('[') {
        let Some(close_idx) = rest.find(']') else {
            break;
        };
        let tag = &rest[1..close_idx];
        if let Some(ms) = parse_timestamp_ms(tag) {
            timestamps.push(ms);
            rest = &rest[close_idx + 1..];
        } else {
            break;
        }
    }
    (timestamps, rest)
}

fn parse_rich_lrc_words(body: &str) -> Vec<LyricWord> {
    if !body.contains('<') || !body.contains('>') {
        return Vec::new();
    }
    let mut words: Vec<LyricWord> = Vec::new();
    let mut rest = body;

    while let Some(open_idx) = rest.find('<') {
        let after_open = &rest[open_idx + 1..];
        let Some(close_idx) = after_open.find('>') else {
            break;
        };
        let tag = &after_open[..close_idx];
        let after_tag = &after_open[close_idx + 1..];
        let next_open = after_tag.find('<').unwrap_or(after_tag.len());
        let word_text = after_tag[..next_open].trim();

        if let Some(start_ms) = parse_timestamp_ms(tag) {
            if let Some(previous) = words.last_mut()
                && previous.end_ms <= previous.start_ms
            {
                previous.end_ms = start_ms.max(previous.start_ms + 50);
            }
            if !word_text.is_empty() {
                words.push(LyricWord {
                    start_ms,
                    end_ms: 0,
                    text: word_text.to_owned(),
                });
            }
        }
        rest = &after_tag[next_open..];
    }

    if let Some(last) = words.last_mut()
        && last.end_ms <= last.start_ms
    {
        last.end_ms = last.start_ms + 450;
    }
    words
}

fn finalize_timings(mut lines: Vec<LyricLine>, duration_ms: u64) -> Vec<LyricLine> {
    let count = lines.len();
    for idx in 0..count {
        if lines[idx].end_ms <= lines[idx].start_ms {
            let next_start = lines.get(idx + 1).map(|item| item.start_ms).unwrap_or(duration_ms);
            lines[idx].end_ms = next_start.max(lines[idx].start_ms + 500);
        }
        let line_end_ms = lines[idx].end_ms;
        if let Some(last_word) = lines[idx].words.last_mut()
            && last_word.end_ms <= last_word.start_ms
        {
            last_word.end_ms = line_end_ms.max(last_word.start_ms + 150);
        }
    }

    let mut with_gaps = Vec::with_capacity(lines.len() + 2);
    if let Some(first) = lines.first()
        && first.start_ms > INSTRUMENTAL_GAP_MS
    {
        with_gaps.push(instrumental_line(0, first.start_ms));
    }
    for idx in 0..count {
        let current = lines[idx].clone();
        with_gaps.push(current.clone());
        if let Some(next) = lines.get(idx + 1)
            && next.start_ms > current.end_ms.saturating_add(INSTRUMENTAL_GAP_MS)
        {
            with_gaps.push(instrumental_line(current.end_ms, next.start_ms));
        }
    }
    with_gaps
}

fn instrumental_line(start_ms: u64, end_ms: u64) -> LyricLine {
    LyricLine {
        start_ms,
        end_ms,
        text: "♪".to_owned(),
        words: Vec::new(),
        is_instrumental: true,
    }
}

fn parse_timestamp_ms(raw: &str) -> Option<u64> {
    let trimmed = raw.trim().trim_end_matches('s');
    let parts: Vec<&str> = trimmed.split(':').collect();
    let total_secs = match parts.as_slice() {
        [secs] => secs.parse::<f64>().ok()?,
        [mins, secs] => mins.parse::<f64>().ok()? * 60.0 + secs.parse::<f64>().ok()?,
        [hours, mins, secs] => {
            hours.parse::<f64>().ok()? * 3600.0
                + mins.parse::<f64>().ok()? * 60.0
                + secs.parse::<f64>().ok()?
        }
        _ => return None,
    };
    (total_secs.is_finite() && total_secs >= 0.0).then(|| (total_secs * 1000.0).round() as u64)
}
