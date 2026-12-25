//! Parser de pagina de artista (`/youtubei/v1/browse` con `browseId` `UC...`).

use serde_json::Value;

use crate::models::{ArtistDetail, CollectionKind, CollectionSummary, TrackItem};
use crate::parsers::common::{as_slice, extract_thumbnails, text_from_runs};
use crate::parsers::track::{
    ParsedTwoRowItem, parse_responsive_track, parse_two_row_item,
};

/// Extrae cabecera, canciones populares, albumes, sencillos y playlist de radio del artista.
pub fn parse_artist_detail(response: &Value, browse_id: &str) -> ArtistDetail {
    let header = extract_artist_header(response);
    let name = text_from_runs(&header["title"]).unwrap_or_else(|| "Artista".to_owned());
    let subtitle = text_from_runs(&header["subscriptionButton"]["subscribeButtonRenderer"]["subscriberCountText"])
        .or_else(|| text_from_runs(&header["subtitle"]))
        .unwrap_or_default();
    let description = text_from_runs(&header["description"]);
    let thumbnails = extract_thumbnails(&header["thumbnail"]);
    let radio_playlist_id = extract_radio_playlist_id(header);

    let sections = as_slice(
        &response["contents"]["singleColumnBrowseResultsRenderer"]["tabs"][0]["tabRenderer"]
            ["content"]["sectionListRenderer"]["contents"],
    );

    let mut top_songs: Vec<TrackItem> = Vec::new();
    let mut albums: Vec<CollectionSummary> = Vec::new();
    let mut singles: Vec<CollectionSummary> = Vec::new();

    for section in sections {
        if let Some(shelf) = section.get("musicShelfRenderer") {
            for entry in as_slice(&shelf["contents"]) {
                if let Some(track) = parse_responsive_track(&entry["musicResponsiveListItemRenderer"])
                    && !top_songs.iter().any(|existing| existing.video_id == track.video_id)
                {
                    top_songs.push(track);
                }
            }
        } else if let Some(carousel) = section.get("musicCarouselShelfRenderer") {
            let heading = text_from_runs(&carousel["header"]["musicCarouselShelfBasicHeaderRenderer"]["title"])
                .unwrap_or_default()
                .to_ascii_lowercase();
            let is_single_section = heading.contains("single")
                || heading.contains("sencillo")
                || heading.contains("ep");
            let is_album_section = heading.contains("album") || heading.contains("álbum");

            for entry in as_slice(&carousel["contents"]) {
                let Some(ParsedTwoRowItem::Collection(summary)) =
                    parse_two_row_item(&entry["musicTwoRowItemRenderer"])
                else {
                    continue;
                };
                if is_single_section {
                    push_unique_collection(&mut singles, summary);
                } else if is_album_section || summary.kind == CollectionKind::Album {
                    push_unique_collection(&mut albums, summary);
                }
            }
        }
    }

    ArtistDetail {
        browse_id: browse_id.to_owned(),
        name,
        subtitle,
        description,
        thumbnails,
        radio_playlist_id,
        top_songs,
        albums,
        singles,
    }
}

fn extract_artist_header(response: &Value) -> &Value {
    if let Some(immersive) = response["header"].get("musicImmersiveHeaderRenderer") {
        return immersive;
    }
    if let Some(visual) = response["header"].get("musicVisualHeaderRenderer") {
        return visual;
    }
    &response["header"]["musicDetailHeaderRenderer"]
}

fn extract_radio_playlist_id(header: &Value) -> Option<String> {
    let radio_id = header["startRadioButton"]["buttonRenderer"]["navigationEndpoint"]
        ["watchEndpoint"]["playlistId"]
        .as_str();
    if let Some(id) = radio_id.filter(|value| !value.is_empty()) {
        return Some(id.to_owned());
    }
    header["playButton"]["buttonRenderer"]["navigationEndpoint"]["watchEndpoint"]["playlistId"]
        .as_str()
        .filter(|value| !value.is_empty())
        .map(str::to_owned)
}

fn push_unique_collection(target: &mut Vec<CollectionSummary>, item: CollectionSummary) {
    if !target.iter().any(|existing| existing.browse_id == item.browse_id) {
        target.push(item);
    }
}
