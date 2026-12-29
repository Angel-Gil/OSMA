//! Parser de resultados de busqueda (`/youtubei/v1/search`).

use serde_json::Value;

use crate::models::SearchResults;
use crate::parsers::common::{as_slice, extract_video_id, text_from_runs};
use crate::parsers::track::{
    parse_card_shelf_collection, parse_responsive_collection, parse_responsive_track,
};

/// Extrae canciones y colecciones de la pestaña principal de resultados de busqueda.
pub fn parse_search_results(response: &Value) -> SearchResults {
    let section_list = &response["contents"]["tabbedSearchResultsRenderer"]["tabs"][0]
        ["tabRenderer"]["content"]["sectionListRenderer"];

    let mut tracks = Vec::new();
    let mut collections = Vec::new();

    for section in as_slice(&section_list["contents"]) {
        if let Some(card) = section.get("musicCardShelfRenderer") {
            parse_card_shelf(card, &mut tracks, &mut collections);
        } else if let Some(shelf) = section.get("musicShelfRenderer") {
            for entry in as_slice(&shelf["contents"]) {
                push_responsive_item(
                    &entry["musicResponsiveListItemRenderer"],
                    &mut tracks,
                    &mut collections,
                );
            }
        } else if let Some(item_section) = section.get("itemSectionRenderer") {
            for entry in as_slice(&item_section["contents"]) {
                if let Some(card) = entry.get("musicCardShelfRenderer") {
                    parse_card_shelf(card, &mut tracks, &mut collections);
                } else if let Some(shelf) = entry.get("musicShelfRenderer") {
                    for shelf_entry in as_slice(&shelf["contents"]) {
                        push_responsive_item(
                            &shelf_entry["musicResponsiveListItemRenderer"],
                            &mut tracks,
                            &mut collections,
                        );
                    }
                } else {
                    push_responsive_item(
                        &entry["musicResponsiveListItemRenderer"],
                        &mut tracks,
                        &mut collections,
                    );
                }
            }
        }
    }

    SearchResults { tracks, collections }
}

fn parse_card_shelf(
    card: &Value,
    tracks: &mut Vec<crate::models::TrackItem>,
    collections: &mut Vec<crate::models::CollectionSummary>,
) {
    if let Some(top_track) = parse_top_card_track(card) {
        if !tracks.iter().any(|existing| existing.video_id == top_track.video_id) {
            tracks.push(top_track);
        }
    } else if let Some(top_collection) = parse_card_shelf_collection(card)
        && !collections
            .iter()
            .any(|existing| existing.browse_id == top_collection.browse_id)
    {
        collections.push(top_collection);
    }
    for sub_item in as_slice(&card["contents"]) {
        push_responsive_item(
            &sub_item["musicResponsiveListItemRenderer"],
            tracks,
            collections,
        );
    }
}

fn push_responsive_item(
    item: &Value,
    tracks: &mut Vec<crate::models::TrackItem>,
    collections: &mut Vec<crate::models::CollectionSummary>,
) {
    if item.is_null() {
        return;
    }
    if let Some(track) = parse_responsive_track(item) {
        if !tracks.iter().any(|existing| existing.video_id == track.video_id) {
            tracks.push(track);
        }
    } else if let Some(collection) = parse_responsive_collection(item)
        && !collections
            .iter()
            .any(|existing| existing.browse_id == collection.browse_id)
    {
        collections.push(collection);
    }
}

fn parse_top_card_track(card: &Value) -> Option<crate::models::TrackItem> {
    let browse_id = crate::parsers::common::extract_navigation_browse_id(&card["title"]["runs"][0]);
    if browse_id.as_deref().is_some_and(|id| {
        id.starts_with("UC") || id.starts_with("MPREb_") || id.starts_with("VL")
    }) {
        return None;
    }
    let video_id = extract_video_id(&card["title"])
        .or_else(|| {
            card["buttons"][0]["buttonRenderer"]["command"]["watchEndpoint"]["videoId"]
                .as_str()
                .map(str::to_owned)
        })?;
    let title = text_from_runs(&card["title"])?;
    let subtitle = text_from_runs(&card["subtitle"]).unwrap_or_default();
    let artists = if subtitle.is_empty() {
        Vec::new()
    } else {
        vec![crate::models::EntityLink {
            name: subtitle,
            browse_id: None,
        }]
    };

    let thumbnails = crate::parsers::common::extract_thumbnails(&card["thumbnail"]);
    let is_topic_audio = crate::parsers::common::infer_is_topic_audio(
        crate::parsers::common::extract_music_video_type(card),
        &title,
        &artists,
        None,
        &thumbnails,
    );

    Some(crate::models::TrackItem {
        video_id,
        title,
        artists,
        album: None,
        duration_seconds: None,
        thumbnails,
        is_explicit: false,
        is_topic_audio,
    })
}
