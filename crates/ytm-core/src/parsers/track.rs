//! Parsers de pistas (`TrackItem`) y tarjetas de coleccion (`CollectionSummary`).

use serde_json::Value;

use crate::models::{CollectionKind, CollectionSummary, EntityLink, TrackItem};
use crate::parsers::common::{
    as_slice, classify_collection_kind, extract_flex_column_runs, extract_music_video_type,
    extract_navigation_browse_id, extract_playlist_id, extract_thumbnails, extract_video_id,
    has_explicit_badge, infer_is_topic_audio, is_separator_run, parse_duration_label,
    parse_link_run, text_from_runs,
};

/// Convierte un `musicResponsiveListItemRenderer` en `TrackItem` cuando tiene `videoId`.
pub fn parse_responsive_track(item: &Value) -> Option<TrackItem> {
    let video_id = extract_video_id(item)?;
    let title_runs = extract_flex_column_runs(item, 0);
    let title = title_runs
        .first()
        .and_then(|run| run["text"].as_str())
        .map(str::trim)
        .filter(|text| !text.is_empty())?
        .to_owned();

    let (artists, album, duration_seconds) = parse_metadata_runs(extract_flex_column_runs(item, 1));
    let fixed_duration = as_slice(&item["fixedColumns"])
        .first()
        .and_then(|col| text_from_runs(&col["musicResponsiveListItemFixedColumnRenderer"]["text"]))
        .and_then(|label| parse_duration_label(&label));

    let thumbnails = extract_thumbnails(&item["thumbnail"]);
    let is_topic_audio = infer_is_topic_audio(
        extract_music_video_type(item),
        &title,
        &artists,
        album.as_ref(),
        &thumbnails,
    );

    Some(TrackItem {
        video_id,
        title,
        artists,
        album,
        duration_seconds: fixed_duration.or(duration_seconds),
        thumbnails,
        is_explicit: has_explicit_badge(item),
        is_topic_audio,
    })
}

/// Convierte un `musicTwoRowItemRenderer` en pista directa o resumen de coleccion.
pub enum ParsedTwoRowItem {
    Track(TrackItem),
    Collection(CollectionSummary),
}

pub fn parse_two_row_item(item: &Value) -> Option<ParsedTwoRowItem> {
    let title = text_from_runs(&item["title"])?;
    let subtitle = text_from_runs(&item["subtitle"]).unwrap_or_default();
    let thumbnails = extract_thumbnails(&item["thumbnailRenderer"]);

    if let Some(browse_id) = extract_navigation_browse_id(item) {
        let kind = classify_collection_kind(&browse_id);
        let playlist_id = extract_playlist_id(item);
        return Some(ParsedTwoRowItem::Collection(CollectionSummary {
            browse_id,
            playlist_id,
            title,
            subtitle,
            kind,
            thumbnails,
        }));
    }

    let video_id = extract_video_id(item);
    let playlist_id = extract_playlist_id(item);
    if video_id.is_none()
        && let Some(pl_id) = playlist_id
    {
        let browse_id = if pl_id.starts_with("VL") {
            pl_id.clone()
        } else {
            format!("VL{pl_id}")
        };
        return Some(ParsedTwoRowItem::Collection(CollectionSummary {
            browse_id,
            playlist_id: Some(pl_id),
            title,
            subtitle,
            kind: CollectionKind::Mix,
            thumbnails,
        }));
    }

    let video_id = video_id?;
    let (artists, album, duration_seconds) = parse_metadata_runs(as_slice(&item["subtitle"]["runs"]));
    let is_topic_audio = infer_is_topic_audio(
        extract_music_video_type(item),
        &title,
        &artists,
        album.as_ref(),
        &thumbnails,
    );
    Some(ParsedTwoRowItem::Track(TrackItem {
        video_id,
        title,
        artists,
        album,
        duration_seconds,
        thumbnails,
        is_explicit: has_explicit_badge(item),
        is_topic_audio,
    }))
}

/// Convierte un `musicResponsiveListItemRenderer` de busqueda/inicio en `CollectionSummary`.
pub fn parse_responsive_collection(item: &Value) -> Option<CollectionSummary> {
    let browse_id = extract_navigation_browse_id(item)?;
    let title = text_from_runs(&item["flexColumns"][0]["musicResponsiveListItemFlexColumnRenderer"]["text"])?;
    let subtitle = text_from_runs(&item["flexColumns"][1]["musicResponsiveListItemFlexColumnRenderer"]["text"])
        .unwrap_or_default();

    Some(CollectionSummary {
        kind: classify_collection_kind(&browse_id),
        browse_id,
        playlist_id: extract_playlist_id(item),
        title,
        subtitle,
        thumbnails: extract_thumbnails(&item["thumbnail"]),
    })
}

/// Convierte un `playlistPanelVideoRenderer` (de `/next` radio o album `ANDROID_VR`) en `TrackItem`.
pub fn parse_panel_video_track(item: &Value) -> Option<TrackItem> {
    let video_id = item["videoId"].as_str().filter(|id| !id.is_empty())?.to_owned();
    let title = text_from_runs(&item["title"])?;
    let duration_seconds = text_from_runs(&item["lengthText"]).and_then(|label| parse_duration_label(&label));
    let (artists, album, _) = parse_metadata_runs(as_slice(&item["longBylineText"]["runs"]));
    let fallback_artists = if artists.is_empty() {
        as_slice(&item["shortBylineText"]["runs"])
            .iter()
            .filter_map(parse_link_run)
            .collect()
    } else {
        artists
    };

    let thumbnails = extract_thumbnails(&item["thumbnail"]);
    let is_topic_audio = infer_is_topic_audio(
        extract_music_video_type(item),
        &title,
        &fallback_artists,
        album.as_ref(),
        &thumbnails,
    );

    Some(TrackItem {
        video_id,
        title,
        artists: fallback_artists,
        album,
        duration_seconds,
        thumbnails,
        is_explicit: has_explicit_badge(item),
        is_topic_audio,
    })
}

/// Convierte un `musicResponsiveListItemRenderer` en `TrackItem` o `CollectionSummary`.
pub fn parse_card_shelf_collection(card: &Value) -> Option<CollectionSummary> {
    let browse_id = extract_navigation_browse_id(card)?;
    let title = text_from_runs(&card["title"])?;
    let subtitle = text_from_runs(&card["subtitle"]).unwrap_or_default();
    Some(CollectionSummary {
        kind: classify_collection_kind(&browse_id),
        browse_id,
        playlist_id: extract_playlist_id(card),
        title,
        subtitle,
        thumbnails: extract_thumbnails(&card["thumbnail"]),
    })
}

fn parse_metadata_runs(runs: &[Value]) -> (Vec<EntityLink>, Option<EntityLink>, Option<u32>) {
    let mut artists = Vec::new();
    let mut album: Option<EntityLink> = None;
    let mut duration_seconds: Option<u32> = None;

    for run in runs {
        let Some(text) = run["text"].as_str().map(str::trim) else {
            continue;
        };
        if is_separator_run(text) {
            continue;
        }
        if let Some(duration) = parse_duration_label(text) {
            duration_seconds = Some(duration);
            continue;
        }
        if let Some(browse_id) = extract_navigation_browse_id(run) {
            let link = EntityLink {
                name: text.to_owned(),
                browse_id: Some(browse_id.clone()),
            };
            if browse_id.starts_with("MPREb_") {
                album = Some(link);
            } else if browse_id.starts_with("UC") || artists.is_empty() {
                artists.push(link);
            }
            continue;
        }
        if is_type_label(text) || is_year_or_plays_label(text) {
            continue;
        }
        if artists.is_empty() {
            artists.push(EntityLink {
                name: text.to_owned(),
                browse_id: None,
            });
        }
    }

    let _ = CollectionKind::Album;
    (artists, album, duration_seconds)
}

fn is_type_label(text: &str) -> bool {
    matches!(
        text.to_ascii_lowercase().as_str(),
        "song" | "video" | "album" | "single" | "ep" | "playlist" | "artist"
            | "canción" | "cancion" | "vídeo" | "álbum" | "sencillo" | "artista"
    )
}

fn is_year_or_plays_label(text: &str) -> bool {
    let lower = text.to_ascii_lowercase();
    lower.contains("play")
        || lower.contains("view")
        || lower.contains("reproduccion")
        || lower.contains("vista")
        || (text.len() == 4 && text.chars().all(|ch| ch.is_ascii_digit()))
}
