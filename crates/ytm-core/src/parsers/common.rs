//! Utilidades seguras de extraccion JSON compartidas por los parsers.

use serde_json::Value;

use crate::models::{CollectionKind, EntityLink, Thumbnail};

pub fn as_slice(value: &Value) -> &[Value] {
    value.as_array().map(Vec::as_slice).unwrap_or_default()
}

pub fn text_from_runs(value: &Value) -> Option<String> {
    if let Some(simple) = value["simpleText"].as_str() {
        let trimmed = simple.trim();
        return (!trimmed.is_empty()).then(|| trimmed.to_owned());
    }
    let runs = value["runs"].as_array()?;
    let joined: String = runs
        .iter()
        .filter_map(|run| run["text"].as_str())
        .collect();
    let trimmed = joined.trim();
    (!trimmed.is_empty()).then(|| trimmed.to_owned())
}

pub fn extract_thumbnails(container: &Value) -> Vec<Thumbnail> {
    let candidates = container["musicThumbnailRenderer"]["thumbnail"]["thumbnails"]
        .as_array()
        .or_else(|| container["thumbnails"].as_array());
    let Some(list) = candidates else {
        return Vec::new();
    };

    list.iter()
        .filter_map(|item| {
            let url = item["url"].as_str()?.trim();
            if url.is_empty() {
                return None;
            }
            let normalized_url = if url.starts_with("//") {
                format!("https:{url}")
            } else {
                url.to_owned()
            };
            Some(Thumbnail {
                url: normalized_url,
                width: item["width"].as_u64().unwrap_or(0) as u32,
                height: item["height"].as_u64().unwrap_or(0) as u32,
            })
        })
        .collect()
}

/// Convierte etiquetas `"3:45"` o `"1:02:10"` a segundos.
pub fn parse_duration_label(label: &str) -> Option<u32> {
    let trimmed = label.trim();
    if trimmed.is_empty() || !trimmed.contains(':') {
        return None;
    }
    let mut total: u32 = 0;
    for part in trimmed.split(':') {
        let value = part.trim().parse::<u32>().ok()?;
        total = total.checked_mul(60)?.checked_add(value)?;
    }
    (total > 0).then_some(total)
}

pub fn extract_navigation_browse_id(value: &Value) -> Option<String> {
    value["navigationEndpoint"]["browseEndpoint"]["browseId"]
        .as_str()
        .or_else(|| value["browseEndpoint"]["browseId"].as_str())
        .or_else(|| {
            value["title"]["runs"][0]["navigationEndpoint"]["browseEndpoint"]["browseId"].as_str()
        })
        .or_else(|| {
            value["flexColumns"][0]["musicResponsiveListItemFlexColumnRenderer"]["text"]["runs"][0]
                ["navigationEndpoint"]["browseEndpoint"]["browseId"]
                .as_str()
        })
        .filter(|id| !id.is_empty())
        .map(str::to_owned)
}

pub fn extract_video_id(item: &Value) -> Option<String> {
    item["playlistItemData"]["videoId"]
        .as_str()
        .or_else(|| item["navigationEndpoint"]["watchEndpoint"]["videoId"].as_str())
        .or_else(|| item["overlay"]["musicItemThumbnailOverlayRenderer"]["content"]["musicPlayButtonRenderer"]["playNavigationEndpoint"]["watchEndpoint"]["videoId"].as_str())
        .filter(|id| !id.is_empty())
        .map(str::to_owned)
}

pub fn extract_playlist_id(item: &Value) -> Option<String> {
    item["navigationEndpoint"]["watchEndpoint"]["playlistId"]
        .as_str()
        .or_else(|| item["overlay"]["musicItemThumbnailOverlayRenderer"]["content"]["musicPlayButtonRenderer"]["playNavigationEndpoint"]["watchPlaylistEndpoint"]["playlistId"].as_str())
        .or_else(|| item["navigationEndpoint"]["watchPlaylistEndpoint"]["playlistId"].as_str())
        .filter(|id| !id.is_empty())
        .map(str::to_owned)
}

pub fn extract_flex_column_runs(item: &Value, column_index: usize) -> &[Value] {
    as_slice(
        &item["flexColumns"][column_index]["musicResponsiveListItemFlexColumnRenderer"]["text"]["runs"],
    )
}

pub fn classify_collection_kind(browse_id: &str) -> CollectionKind {
    if browse_id.starts_with("MPREb_") {
        CollectionKind::Album
    } else if browse_id.starts_with("UC") {
        CollectionKind::Artist
    } else if browse_id.starts_with("VLRD") || browse_id.starts_with("RD") {
        CollectionKind::Mix
    } else {
        CollectionKind::Playlist
    }
}

pub fn has_explicit_badge(item: &Value) -> bool {
    as_slice(&item["badges"]).iter().any(|badge| {
        badge["musicInlineBadgeRenderer"]["icon"]["iconType"].as_str()
            == Some("MUSIC_EXPLICIT_BADGE")
    })
}

pub fn is_separator_run(text: &str) -> bool {
    matches!(text.trim(), "•" | "·" | "|" | "," | "&" | "")
}

pub fn parse_link_run(run: &Value) -> Option<EntityLink> {
    let name = run["text"].as_str()?.trim();
    if is_separator_run(name) {
        return None;
    }
    Some(EntityLink {
        name: name.to_owned(),
        browse_id: extract_navigation_browse_id(run),
    })
}

const VIDEO_TITLE_MARKERS: &[&str] = &[
    "official video",
    "official music video",
    "music video",
    "video oficial",
    "lyric video",
    "en vivo",
    "live at",
    "live from",
    "live performance",
];

fn music_video_type_from_endpoint(endpoint: &Value) -> Option<&str> {
    endpoint["watchEndpoint"]["watchEndpointMusicSupportedConfigs"]["watchEndpointMusicConfig"]
        ["musicVideoType"]
        .as_str()
        .filter(|value| !value.is_empty())
}

/// Extrae `musicVideoType` de los endpoints de InnerTube disponibles en el renderer.
pub fn extract_music_video_type(item: &Value) -> Option<&str> {
    music_video_type_from_endpoint(&item["navigationEndpoint"])
        .or_else(|| {
            music_video_type_from_endpoint(
                &item["overlay"]["musicItemThumbnailOverlayRenderer"]["content"]
                    ["musicPlayButtonRenderer"]["playNavigationEndpoint"],
            )
        })
        .or_else(|| {
            music_video_type_from_endpoint(
                &item["flexColumns"][0]["musicResponsiveListItemFlexColumnRenderer"]["text"]["runs"]
                    [0]["navigationEndpoint"],
            )
        })
        .or_else(|| music_video_type_from_endpoint(&item["title"]["runs"][0]["navigationEndpoint"]))
        .or_else(|| music_video_type_from_endpoint(&item["buttons"][0]["buttonRenderer"]["command"]))
        .or_else(|| {
            as_slice(&item["menu"]["menuRenderer"]["items"])
                .iter()
                .find_map(|entry| {
                    music_video_type_from_endpoint(
                        &entry["menuNavigationItemRenderer"]["navigationEndpoint"],
                    )
                })
        })
}

/// Determina si una pista corresponde a un Art Track / Topic oficial (`MUSIC_VIDEO_TYPE_ATV`).
pub fn infer_is_topic_audio(
    music_video_type: Option<&str>,
    title: &str,
    artists: &[EntityLink],
    album: Option<&EntityLink>,
    thumbnails: &[Thumbnail],
) -> bool {
    match music_video_type {
        Some("MUSIC_VIDEO_TYPE_ATV") => return true,
        Some(
            "MUSIC_VIDEO_TYPE_OMV"
            | "MUSIC_VIDEO_TYPE_UGC"
            | "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"
            | "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC",
        ) => return false,
        _ => {}
    }

    let lower_title = title.to_lowercase();
    if VIDEO_TITLE_MARKERS
        .iter()
        .any(|marker| lower_title.contains(marker))
    {
        return false;
    }

    if artists
        .iter()
        .any(|artist| artist.name.trim().to_ascii_lowercase().ends_with(" - topic"))
    {
        return true;
    }
    if album
        .and_then(|item| item.browse_id.as_deref())
        .is_some_and(|id| id.starts_with("MPREb_"))
    {
        return true;
    }
    thumbnails.iter().any(|thumb| {
        thumb.width > 0
            && thumb.width == thumb.height
            && thumb.url.contains("lh3.googleusercontent.com")
    })
}
