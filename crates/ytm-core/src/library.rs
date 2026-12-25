//! Operaciones autenticadas de perfil, biblioteca privada y "Me gusta".

use serde_json::{Value, json};

use crate::error::CoreError;
use crate::models::{AccountProfile, CollectionSummary, TrackItem};
use crate::parsers::collection::parse_collection_detail;
use crate::parsers::common::{as_slice, extract_thumbnails, text_from_runs};
use crate::parsers::track::{ParsedTwoRowItem, parse_two_row_item};
use crate::web_remix::WebRemixClient;

const LIKED_SONGS_BROWSE_ID: &str = "FEmusic_liked_videos";
const SAVED_PLAYLISTS_BROWSE_ID: &str = "FEmusic_liked_playlists";
const SAVED_ALBUMS_BROWSE_ID: &str = "FEmusic_liked_albums";

/// Obtiene nombre, handle y avatar de la cuenta autenticada en YouTube Music.
pub async fn fetch_account_profile(
    web_client: &WebRemixClient,
) -> Result<Option<AccountProfile>, CoreError> {
    if !web_client.is_signed_in() {
        return Ok(None);
    }
    let response = web_client
        .post_endpoint("account/account_menu", json!({}))
        .await?;
    let header = &response["actions"][0]["openPopupAction"]["popup"]["multiPageMenuRenderer"]
        ["header"]["activeAccountHeaderRenderer"];

    let Some(name) = text_from_runs(&header["accountName"]) else {
        return Ok(None);
    };
    let handle = text_from_runs(&header["channelHandle"])
        .or_else(|| text_from_runs(&header["email"]))
        .unwrap_or_default();
    let avatar_url = extract_thumbnails(&header["accountPhoto"])
        .into_iter()
        .max_by_key(|thumb| thumb.width * thumb.height)
        .map(|thumb| thumb.url);

    Ok(Some(AccountProfile {
        name,
        handle,
        avatar_url,
    }))
}

pub async fn fetch_liked_songs(web_client: &WebRemixClient) -> Result<Vec<TrackItem>, CoreError> {
    ensure_signed_in(web_client)?;
    let response = web_client
        .post_endpoint("browse", json!({ "browseId": LIKED_SONGS_BROWSE_ID }))
        .await?;
    let detail = parse_collection_detail(&response, LIKED_SONGS_BROWSE_ID);
    Ok(detail.tracks)
}

pub async fn fetch_saved_playlists(
    web_client: &WebRemixClient,
) -> Result<Vec<CollectionSummary>, CoreError> {
    fetch_saved_collections(web_client, SAVED_PLAYLISTS_BROWSE_ID).await
}

pub async fn fetch_saved_albums(
    web_client: &WebRemixClient,
) -> Result<Vec<CollectionSummary>, CoreError> {
    fetch_saved_collections(web_client, SAVED_ALBUMS_BROWSE_ID).await
}

/// Marca o desmarca una cancion como "Me gusta" en la cuenta autenticada.
pub async fn set_track_like(
    web_client: &WebRemixClient,
    video_id: &str,
    liked: bool,
) -> Result<(), CoreError> {
    ensure_signed_in(web_client)?;
    let clean_id = video_id.trim();
    if clean_id.is_empty() {
        return Err(CoreError::InvalidInput("video_id vacio".to_owned()));
    }
    let endpoint = if liked {
        "like/like"
    } else {
        "like/removelike"
    };
    web_client
        .post_endpoint(endpoint, json!({ "target": { "videoId": clean_id } }))
        .await?;
    Ok(())
}

async fn fetch_saved_collections(
    web_client: &WebRemixClient,
    browse_id: &str,
) -> Result<Vec<CollectionSummary>, CoreError> {
    ensure_signed_in(web_client)?;
    let response = web_client
        .post_endpoint("browse", json!({ "browseId": browse_id }))
        .await?;
    Ok(extract_grid_or_carousel_collections(&response))
}

fn extract_grid_or_carousel_collections(response: &Value) -> Vec<CollectionSummary> {
    let sections = as_slice(
        &response["contents"]["singleColumnBrowseResultsRenderer"]["tabs"][0]["tabRenderer"]
            ["content"]["sectionListRenderer"]["contents"],
    );

    let mut collections = Vec::new();
    for section in sections {
        let items = section["gridRenderer"]["items"]
            .as_array()
            .or_else(|| section["musicCarouselShelfRenderer"]["contents"].as_array());
        let Some(entries) = items else {
            continue;
        };
        for entry in entries {
            let Some(two_row) = entry.get("musicTwoRowItemRenderer") else {
                continue;
            };
            if let Some(ParsedTwoRowItem::Collection(summary)) = parse_two_row_item(two_row)
                && !collections
                    .iter()
                    .any(|existing: &CollectionSummary| existing.browse_id == summary.browse_id)
            {
                collections.push(summary);
            }
        }
    }
    collections
}

fn ensure_signed_in(web_client: &WebRemixClient) -> Result<(), CoreError> {
    if !web_client.is_signed_in() {
        return Err(CoreError::InvalidInput(
            "Inicia sesión con YouTube Music para acceder a tu biblioteca".to_owned(),
        ));
    }
    Ok(())
}
