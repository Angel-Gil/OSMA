//! Parsers de colecciones (albumes, playlists) y colas de radio (`/next`).

use serde_json::Value;

use crate::models::{CollectionDetail, CollectionSummary, TrackItem};
use crate::parsers::common::{
    as_slice, classify_collection_kind, extract_thumbnails, text_from_runs,
};
use crate::parsers::track::{parse_panel_video_track, parse_responsive_track};

/// Extrae cabecera, `audioPlaylistId` (si es album) y lista de canciones de `/browse`.
pub fn parse_collection_detail(response: &Value, browse_id: &str) -> CollectionDetail {
    let header = extract_header(response);
    let title = text_from_runs(&header["title"]).unwrap_or_else(|| "Colección".to_owned());
    let subtitle = text_from_runs(&header["subtitle"]).unwrap_or_default();
    let description = text_from_runs(&header["description"]["musicDescriptionShelfRenderer"]["description"])
        .or_else(|| text_from_runs(&header["secondSubtitle"]));
    let mut thumbnails = extract_thumbnails(&header["thumbnail"]);
    if thumbnails.is_empty() {
        thumbnails = extract_thumbnails(&header["foregroundThumbnail"]);
    }
    if thumbnails.is_empty() {
        thumbnails = extract_thumbnails(&response["background"]);
    }
    let playlist_id = extract_collection_playlist_id(response);

    let tracks = parse_collection_tracks(response);

    CollectionDetail {
        summary: CollectionSummary {
            browse_id: browse_id.to_owned(),
            playlist_id,
            title,
            subtitle,
            kind: classify_collection_kind(browse_id),
            thumbnails,
        },
        description,
        tracks,
    }
}

/// Extrae el `playlistId` de audio (`OLAK5uy_...` en albumes) desde `/browse`.
pub fn extract_collection_playlist_id(response: &Value) -> Option<String> {
    let microformat_url = response["microformat"]["microformatDataRenderer"]["urlCanonical"].as_str();
    if let Some(url) = microformat_url
        && let Some(start) = url.find("list=")
    {
        let rest = &url[start + 5..];
        let id = rest.split('&').next().unwrap_or(rest);
        if !id.is_empty() {
            return Some(id.to_owned());
        }
    }

    let tabs = &response["contents"]["twoColumnBrowseResultsRenderer"]["tabs"][0]["tabRenderer"]
        ["content"]["sectionListRenderer"]["contents"][0]["musicResponsiveHeaderRenderer"];
    for button in as_slice(&tabs["buttons"]) {
        let play = &button["musicPlayButtonRenderer"]["playNavigationEndpoint"];
        if let Some(id) = play["watchPlaylistEndpoint"]["playlistId"].as_str() {
            return Some(id.to_owned());
        }
        if let Some(id) = play["watchEndpoint"]["playlistId"].as_str() {
            return Some(id.to_owned());
        }
    }
    None
}

/// Extrae la cola de pistas desde `/youtubei/v1/next` (radio o `ANDROID_VR` album queue).
pub fn parse_next_queue(response: &Value) -> Vec<TrackItem> {
    let primary_panel = &response["contents"]["singleColumnMusicWatchNextResultsRenderer"]
        ["tabbedRenderer"]["watchNextTabbedResultsRenderer"]["tabs"][0]["tabRenderer"]
        ["content"]["musicQueueRenderer"]["content"]["playlistPanelRenderer"]["contents"];

    let fallback_panel = &response["contents"]["twoColumnWatchNextResults"]["playlist"]
        ["playlist"]["contents"];

    let items = if primary_panel.is_array() {
        as_slice(primary_panel)
    } else {
        as_slice(fallback_panel)
    };

    items
        .iter()
        .filter_map(|entry| {
            let panel_item = entry.get("playlistPanelVideoRenderer")?;
            parse_panel_video_track(panel_item)
        })
        .collect()
}

fn extract_header(response: &Value) -> &Value {
    let two_col_header = &response["contents"]["twoColumnBrowseResultsRenderer"]["tabs"][0]
        ["tabRenderer"]["content"]["sectionListRenderer"]["contents"][0];
    if let Some(responsive_header) = two_col_header.get("musicResponsiveHeaderRenderer") {
        return responsive_header;
    }
    if let Some(detail) = response["header"].get("musicDetailHeaderRenderer") {
        return detail;
    }
    if let Some(immersive) = response["header"].get("musicImmersiveHeaderRenderer") {
        return immersive;
    }
    &response["header"]["musicEditablePlaylistDetailHeaderRenderer"]["header"]
        ["musicDetailHeaderRenderer"]
}

fn parse_collection_tracks(response: &Value) -> Vec<TrackItem> {
    let secondary_contents = &response["contents"]["twoColumnBrowseResultsRenderer"]
        ["secondaryContents"]["sectionListRenderer"]["contents"];
    let single_contents = &response["contents"]["singleColumnBrowseResultsRenderer"]["tabs"][0]
        ["tabRenderer"]["content"]["sectionListRenderer"]["contents"];

    let sections = if secondary_contents.is_array() {
        as_slice(secondary_contents)
    } else {
        as_slice(single_contents)
    };

    let mut tracks = Vec::new();
    for section in sections {
        let shelf_contents = section["musicShelfRenderer"]["contents"]
            .as_array()
            .or_else(|| section["musicPlaylistShelfRenderer"]["contents"].as_array());
        let Some(entries) = shelf_contents else {
            continue;
        };
        for entry in entries {
            if let Some(track) = parse_responsive_track(&entry["musicResponsiveListItemRenderer"]) {
                tracks.push(track);
            }
        }
    }
    tracks
}
