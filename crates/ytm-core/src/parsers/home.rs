//! Parser de la pantalla de inicio (`FEmusic_home`).

use serde_json::Value;

use crate::models::{HomeChip, HomeFeed, HomeShelf};
use crate::parsers::common::{as_slice, text_from_runs};
use crate::parsers::track::{ParsedTwoRowItem, parse_responsive_track, parse_two_row_item};

/// Extrae chips de filtro, estanterias de canciones/colecciones y token de continuacion.
pub fn parse_home_feed(response: &Value) -> HomeFeed {
    let section_list = &response["contents"]["singleColumnBrowseResultsRenderer"]["tabs"][0]
        ["tabRenderer"]["content"]["sectionListRenderer"];

    let chips = parse_chips(&section_list["header"]["chipCloudRenderer"]["chips"]);
    let shelves = parse_shelves(as_slice(&section_list["contents"]));
    let continuation = section_list["continuations"][0]["nextContinuationData"]["continuation"]
        .as_str()
        .map(str::to_owned);

    HomeFeed {
        chips,
        shelves,
        continuation,
    }
}

/// Extrae estanterias adicionales y el siguiente token desde `sectionListContinuation`.
pub fn parse_home_continuation(response: &Value) -> (Vec<HomeShelf>, Option<String>) {
    let section_list = &response["continuationContents"]["sectionListContinuation"];
    let shelves = parse_shelves(as_slice(&section_list["contents"]));
    let continuation = section_list["continuations"][0]["nextContinuationData"]["continuation"]
        .as_str()
        .map(str::to_owned);
    (shelves, continuation)
}

fn parse_chips(value: &Value) -> Vec<HomeChip> {
    as_slice(value)
        .iter()
        .filter_map(|entry| {
            let chip = &entry["chipCloudChipRenderer"];
            let title = text_from_runs(&chip["text"])?;
            let params = chip["navigationEndpoint"]["browseEndpoint"]["params"]
                .as_str()
                .filter(|raw| !raw.is_empty())?
                .to_owned();
            Some(HomeChip { title, params })
        })
        .collect()
}

fn parse_shelves(contents: &[Value]) -> Vec<HomeShelf> {
    contents
        .iter()
        .filter_map(|section| {
            if let Some(carousel) = section.get("musicCarouselShelfRenderer") {
                return parse_carousel_shelf(carousel);
            }
            if let Some(shelf) = section.get("musicShelfRenderer") {
                return parse_list_shelf(shelf);
            }
            None
        })
        .collect()
}

fn parse_carousel_shelf(carousel: &Value) -> Option<HomeShelf> {
    let title = text_from_runs(
        &carousel["header"]["musicCarouselShelfBasicHeaderRenderer"]["title"],
    )
    .unwrap_or_default();
    let mut tracks = Vec::new();
    let mut collections = Vec::new();

    for entry in as_slice(&carousel["contents"]) {
        if let Some(item) = entry.get("musicResponsiveListItemRenderer") {
            if let Some(track) = parse_responsive_track(item) {
                tracks.push(track);
            }
        } else if let Some(item) = entry.get("musicTwoRowItemRenderer") {
            match parse_two_row_item(item) {
                Some(ParsedTwoRowItem::Track(track)) => tracks.push(track),
                Some(ParsedTwoRowItem::Collection(collection)) => collections.push(collection),
                None => {}
            }
        }
    }

    if tracks.is_empty() && collections.is_empty() {
        return None;
    }
    Some(HomeShelf {
        title,
        tracks,
        collections,
    })
}

fn parse_list_shelf(shelf: &Value) -> Option<HomeShelf> {
    let title = text_from_runs(&shelf["title"]).unwrap_or_default();
    let tracks: Vec<_> = as_slice(&shelf["contents"])
        .iter()
        .filter_map(|entry| parse_responsive_track(&entry["musicResponsiveListItemRenderer"]))
        .collect();

    if tracks.is_empty() {
        return None;
    }
    Some(HomeShelf {
        title,
        tracks,
        collections: Vec::new(),
    })
}
