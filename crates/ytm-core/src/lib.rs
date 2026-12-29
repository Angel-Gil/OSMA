//! Punto de entrada publico de `ytm-core` para catalogo, radio y streams sin corte de 30s.

pub mod auth;
pub mod constants;
pub mod error;
pub mod history;
pub mod library;
pub mod local_library;
pub mod lyrics;
pub mod lyrics_parsers;
pub mod metadata;
pub mod models;
pub mod mp3_transcoder;
pub mod parsers;
pub mod player_clients;
pub mod sponsorblock;
pub mod stream_resolver;
pub mod tagger;
pub mod topic_resolver;
pub mod web_remix;
pub mod youtube_web;

use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use serde::{Deserialize, Serialize};
use serde_json::json;

use crate::constants::{
    ACCOUNT_GATE_MARKERS, ALTERNATE_SEARCH_CANDIDATES, ANONYMOUS_UNAVAILABLE_MESSAGE,
    SEARCH_FILTER_ALBUMS_PARAMS, SEARCH_FILTER_ARTISTS_PARAMS, SEARCH_FILTER_PLAYLISTS_PARAMS,
    SEARCH_FILTER_SONGS_PARAMS,
};
use crate::error::CoreError;
use crate::history::HistoryStore;
use crate::library::{
    fetch_account_profile, fetch_liked_songs, fetch_saved_albums, fetch_saved_playlists,
    set_track_like,
};
use crate::local_library::{LocalLibraryStore, LocalPlaylist};
use crate::lyrics::LyricsResolver;
use crate::models::{
    AccountProfile, ArtistDetail, AudioQuality, BackupImportSummary, CollectionDetail,
    CollectionKind, ContentLocale, EntityLink, HomeFeed, RecapSummary, ResolvedStream,
    ResolvedVideoStream, SearchFilter, SearchResults, SkipSegment, StreamSourceKind,
    TaggedDownloadMetadata, TrackItem, TrackLyrics, VideoCodecPreference, VideoSubtitleCue,
    YoutubeFeed, YoutubeVideoItem,
};
use crate::parsers::artist::parse_artist_detail;
use crate::parsers::collection::{parse_collection_detail, parse_next_queue};
use crate::parsers::common::{as_slice, text_from_runs};
use crate::parsers::home::{parse_home_continuation, parse_home_feed};
use crate::parsers::search::parse_search_results;
use crate::player_clients::fetch_album_queue;
use crate::sponsorblock::fetch_skip_segments;
use crate::stream_resolver::StreamResolver;
use crate::topic_resolver::{
    build_topic_search_query, is_strict_topic_match, prioritize_and_deduplicate_tracks,
};
use crate::web_remix::WebRemixClient;

const TOPIC_CACHE_MAX_ENTRIES: usize = 256;
const TOPIC_LOOKUP_TIMEOUT_MS: u64 = 1600;

/// Motor principal asincrono de YouTube Music sin dependencias de interfaz grafica.
pub struct YtmEngine {
    http: reqwest::Client,
    web_client: Arc<WebRemixClient>,
    stream_resolver: StreamResolver,
    history_store: HistoryStore,
    local_library: LocalLibraryStore,
    lyrics_resolver: LyricsResolver,
    prefer_topic_audio: AtomicBool,
    topic_cache: Mutex<HashMap<String, Option<TrackItem>>>,
}

impl YtmEngine {
    /// Inicializa el cliente HTTP, la cache de `visitorData`, historial, letras y resolutor.
    pub fn new(cache_dir: Option<PathBuf>, locale: ContentLocale) -> Result<Self, CoreError> {
        let http = reqwest::Client::builder()
            .gzip(true)
            .build()
            .map_err(|error| CoreError::Network(error.to_string()))?;
        let history_store = HistoryStore::new(cache_dir.as_ref());
        let local_library = LocalLibraryStore::new(cache_dir.as_ref());
        let lyrics_resolver = LyricsResolver::new(cache_dir.as_ref());
        let web_client = WebRemixClient::new(http.clone(), cache_dir, locale);
        Ok(Self {
            http,
            web_client,
            stream_resolver: StreamResolver::new(),
            history_store,
            local_library,
            lyrics_resolver,
            prefer_topic_audio: AtomicBool::new(true),
            topic_cache: Mutex::new(HashMap::new()),
        })
    }

    pub fn set_prefer_topic_audio(&self, enabled: bool) {
        self.prefer_topic_audio.store(enabled, Ordering::Relaxed);
    }

    pub fn prefer_topic_audio(&self) -> bool {
        self.prefer_topic_audio.load(Ordering::Relaxed)
    }

    /// Intenta sustituir una pista de video por su equivalente oficial Topic (`ATV`).
    pub async fn resolve_topic_track(&self, track: TrackItem) -> TrackItem {
        if !self.prefer_topic_audio() || track.is_topic_audio || track.video_id.trim().is_empty() {
            return track;
        }
        if let Ok(cache) = self.topic_cache.lock()
            && let Some(cached) = cache.get(&track.video_id)
        {
            return cached.clone().unwrap_or(track);
        }
        let Some(query) = build_topic_search_query(&track) else {
            self.store_topic_cache(track.video_id.clone(), None);
            return track;
        };

        let lookup = tokio::time::timeout(
            Duration::from_millis(TOPIC_LOOKUP_TIMEOUT_MS),
            self.search_filtered(&query, SearchFilter::Songs),
        )
        .await;

        let Ok(Ok(results)) = lookup else {
            return track;
        };
        let matched = results
            .tracks
            .into_iter()
            .take(6)
            .find(|candidate| is_strict_topic_match(&track, candidate));
        self.store_topic_cache(track.video_id.clone(), matched.clone());
        matched.unwrap_or(track)
    }

    fn store_topic_cache(&self, video_id: String, resolved: Option<TrackItem>) {
        if let Ok(mut cache) = self.topic_cache.lock() {
            if cache.len() >= TOPIC_CACHE_MAX_ENTRIES {
                cache.clear();
            }
            cache.insert(video_id, resolved);
        }
    }

    pub fn set_locale(&self, locale: ContentLocale) {
        self.web_client.set_locale(locale);
    }

    /// Obtiene la pantalla de inicio, siguiendo hasta 2 continuaciones si faltan estanterias.
    pub async fn home_feed(&self, chip_params: Option<&str>) -> Result<HomeFeed, CoreError> {
        let mut body = json!({ "browseId": "FEmusic_home" });
        if let Some(params) = chip_params.filter(|value| !value.trim().is_empty()) {
            body["params"] = json!(params);
        }
        let response = self.web_client.post_endpoint("browse", body).await?;
        let mut feed = parse_home_feed(&response);

        let mut followed = 0;
        while feed.shelves.len() < 5 && followed < 2 {
            let Some(token) = feed.continuation.take() else {
                break;
            };
            let Ok(next_response) = self
                .web_client
                .post_endpoint("browse", json!({ "continuation": token }))
                .await
            else {
                break;
            };
            let (extra_shelves, next_token) = parse_home_continuation(&next_response);
            feed.shelves.extend(extra_shelves);
            feed.continuation = next_token;
            followed += 1;
        }
        if self.prefer_topic_audio() {
            for shelf in &mut feed.shelves {
                if !shelf.tracks.is_empty() {
                    let tracks = std::mem::take(&mut shelf.tracks);
                    shelf.tracks = prioritize_and_deduplicate_tracks(tracks);
                }
            }
        }
        Ok(feed)
    }

    /// Busca canciones, albumes y playlists. Usa `songs_only = true` para filtrar solo audio.
    pub async fn search(
        &self,
        query: &str,
        songs_only: bool,
    ) -> Result<SearchResults, CoreError> {
        let filter = if songs_only {
            SearchFilter::Songs
        } else {
            SearchFilter::All
        };
        self.search_filtered(query, filter).await
    }

    /// Busca aplicando un filtro especifico (`All`, `Songs`, `Albums`, `Playlists`, `Artists`).
    pub async fn search_filtered(
        &self,
        query: &str,
        filter: SearchFilter,
    ) -> Result<SearchResults, CoreError> {
        let clean_query = query.trim();
        if clean_query.is_empty() {
            return Err(CoreError::InvalidInput(
                "La consulta de búsqueda está vacía".to_owned(),
            ));
        }

        let mut body = json!({ "query": clean_query });
        let params = match filter {
            SearchFilter::All => None,
            SearchFilter::Songs => Some(SEARCH_FILTER_SONGS_PARAMS),
            SearchFilter::Albums => Some(SEARCH_FILTER_ALBUMS_PARAMS),
            SearchFilter::Playlists => Some(SEARCH_FILTER_PLAYLISTS_PARAMS),
            SearchFilter::Artists => Some(SEARCH_FILTER_ARTISTS_PARAMS),
        };
        if let Some(value) = params {
            body["params"] = json!(value);
        }
        let response = self.web_client.post_endpoint("search", body).await?;
        let mut results = parse_search_results(&response);
        if self.prefer_topic_audio() && filter == SearchFilter::All {
            results.tracks = prioritize_and_deduplicate_tracks(results.tracks);
        }
        Ok(results)
    }

    /// Obtiene sugerencias en vivo de busqueda desde InnerTube (maximo 8).
    pub async fn search_suggestions(&self, query: &str) -> Result<Vec<String>, CoreError> {
        let clean_query = query.trim();
        if clean_query.is_empty() {
            return Ok(Vec::new());
        }
        let response = self
            .web_client
            .post_endpoint("music/get_search_suggestions", json!({ "input": clean_query }))
            .await?;
        let mut suggestions = Vec::new();
        for section in as_slice(&response["contents"]) {
            for entry in as_slice(&section["searchSuggestionsSectionRenderer"]["contents"]) {
                let text = text_from_runs(&entry["searchSuggestionRenderer"]["suggestion"]);
                if let Some(clean) = text.filter(|s| !s.trim().is_empty())
                    && !suggestions.iter().any(|existing: &String| existing.eq_ignore_ascii_case(&clean))
                {
                    suggestions.push(clean);
                }
                if suggestions.len() >= 8 {
                    return Ok(suggestions);
                }
            }
        }
        Ok(suggestions)
    }

    /// Carga la pagina de detalle de un artista (`UC...`) con top canciones, albumes y sencillos.
    pub async fn artist_detail(&self, browse_id: &str) -> Result<ArtistDetail, CoreError> {
        let clean_id = browse_id.trim();
        if clean_id.is_empty() {
            return Err(CoreError::InvalidInput("browse_id vacío".to_owned()));
        }
        let response = self
            .web_client
            .post_endpoint("browse", json!({ "browseId": clean_id }))
            .await?;
        Ok(parse_artist_detail(&response, clean_id))
    }

    /// Carga un album o playlist; en albumes intenta pistas de estudio via `ANDROID_VR`.
    pub async fn collection_detail(&self, browse_id: &str) -> Result<CollectionDetail, CoreError> {
        let clean_id = browse_id.trim();
        if clean_id.is_empty() {
            return Err(CoreError::InvalidInput("browse_id vacío".to_owned()));
        }

        let response = self
            .web_client
            .post_endpoint("browse", json!({ "browseId": clean_id }))
            .await?;
        let mut detail = parse_collection_detail(&response, clean_id);

        if detail.summary.kind == CollectionKind::Album
            && let Some(playlist_id) = detail.summary.playlist_id.as_deref()
            && let Ok(queue_json) = fetch_album_queue(&self.http, playlist_id).await
        {
            let album_tracks = parse_next_queue(&queue_json);
            if !album_tracks.is_empty() {
                detail.tracks = album_tracks;
            }
        }

        if detail.tracks.is_empty()
            && (clean_id.starts_with("VLRD")
                || clean_id.starts_with("RD")
                || detail.summary.playlist_id.is_some())
        {
            let fallback_playlist_id = detail
                .summary
                .playlist_id
                .clone()
                .unwrap_or_else(|| clean_id.trim_start_matches("VL").to_owned());
            if let Ok(next_json) = self
                .web_client
                .post_endpoint(
                    "next",
                    json!({ "playlistId": fallback_playlist_id, "isAudioOnly": true }),
                )
                .await
            {
                let fallback_tracks = parse_next_queue(&next_json);
                if !fallback_tracks.is_empty() {
                    detail.tracks = fallback_tracks;
                }
            }
        }

        let fallback_thumbs = detail.summary.thumbnails.clone();
        let fallback_artist = detail.summary.subtitle.trim().to_owned();
        for track in &mut detail.tracks {
            if track.thumbnails.is_empty() {
                track.thumbnails = fallback_thumbs.clone();
            }
            if track.artists.is_empty() && !fallback_artist.is_empty() {
                track.artists.push(EntityLink {
                    name: fallback_artist.clone(),
                    browse_id: None,
                });
            }
        }
        if self.prefer_topic_audio()
            && (detail.summary.kind == CollectionKind::Mix
                || clean_id.starts_with("VLRD")
                || clean_id.starts_with("RD"))
        {
            detail.tracks = prioritize_and_deduplicate_tracks(detail.tracks);
        }
        Ok(detail)
    }

    /// Obtiene la cola de radio (`RDAMVM{video_id}`) para reproduccion continua.
    pub async fn radio_queue(&self, video_id: &str) -> Result<Vec<TrackItem>, CoreError> {
        let clean_id = video_id.trim();
        if clean_id.is_empty() {
            return Err(CoreError::InvalidInput("video_id vacío".to_owned()));
        }

        let body = json!({
            "videoId": clean_id,
            "playlistId": format!("RDAMVM{clean_id}"),
            "isAudioOnly": true,
        });
        let response = self.web_client.post_endpoint("next", body).await?;
        let tracks = parse_next_queue(&response);
        if self.prefer_topic_audio() {
            Ok(prioritize_and_deduplicate_tracks(tracks))
        } else {
            Ok(tracks)
        }
    }

    /// Resuelve un stream listo para reproducir sin corte en 1 MiB.
    pub async fn resolve_stream(&self, video_id: &str) -> Result<ResolvedStream, CoreError> {
        let clean_id = video_id.trim();
        if clean_id.is_empty() {
            return Err(CoreError::InvalidInput("video_id vacío".to_owned()));
        }
        self.stream_resolver
            .resolve_stream(&self.http, &self.web_client, clean_id)
            .await
    }

    /// Resuelve un stream listo para reproducir con la calidad solicitada.
    pub async fn resolve_stream_with_quality(
        &self,
        video_id: &str,
        quality: AudioQuality,
    ) -> Result<ResolvedStream, CoreError> {
        let clean_id = video_id.trim();
        if clean_id.is_empty() {
            return Err(CoreError::InvalidInput("video_id vacío".to_owned()));
        }
        self.stream_resolver
            .resolve_stream_with_quality(&self.http, clean_id, quality)
            .await
    }

    /// Igual que `resolve_stream_with_quality`, pero si el video esta bloqueado por cuenta/edad/bot-check
    /// busca la version de estudio (`ATV`) de la misma cancion para no exigir inicio de sesion.
    pub async fn resolve_stream_for_track(
        &self,
        video_id: &str,
        title: &str,
        artist: &str,
        quality: AudioQuality,
    ) -> Result<ResolvedStream, CoreError> {
        let original_error = match self.resolve_stream_with_quality(video_id, quality).await {
            Ok(stream) => return Ok(stream),
            Err(error) if is_account_gate(&error) => error,
            Err(error) => return Err(error),
        };
        log::warn!("{video_id} bloqueado sin cuenta ({original_error}); buscando version de estudio");

        let query = format!("{} {}", crate::lyrics_parsers::clean_song_title(title), artist.trim());
        let alternates = self
            .search(&query, true)
            .await
            .map(|results| results.tracks)
            .unwrap_or_default();
        for candidate in alternates
            .iter()
            .filter(|track| track.video_id != video_id.trim())
            .take(ALTERNATE_SEARCH_CANDIDATES)
        {
            if let Ok(stream) = self
                .resolve_stream_with_quality(&candidate.video_id, quality)
                .await
            {
                return Ok(stream);
            }
        }
        Err(CoreError::StreamUnavailable(ANONYMOUS_UNAVAILABLE_MESSAGE.to_owned()))
    }

    pub fn report_stream_refused(&self, video_id: &str, source_kind: StreamSourceKind) {
        self.stream_resolver
            .report_stream_refused(video_id, source_kind);
    }

    pub fn reset_network_state(&self) {
        self.stream_resolver.reset_network_state();
    }

    pub fn http_client(&self) -> &reqwest::Client {
        &self.http
    }

    pub fn set_cookie_session(&self, cookie: Option<String>) -> bool {
        self.web_client.set_cookie_session(cookie)
    }

    pub fn is_signed_in(&self) -> bool {
        self.web_client.is_signed_in()
    }

    pub async fn account_profile(&self) -> Result<Option<AccountProfile>, CoreError> {
        fetch_account_profile(&self.web_client).await
    }

    pub async fn liked_songs(&self) -> Result<Vec<TrackItem>, CoreError> {
        fetch_liked_songs(&self.web_client).await
    }

    pub async fn saved_playlists(&self) -> Result<Vec<crate::models::CollectionSummary>, CoreError> {
        fetch_saved_playlists(&self.web_client).await
    }

    pub async fn saved_albums(&self) -> Result<Vec<crate::models::CollectionSummary>, CoreError> {
        fetch_saved_albums(&self.web_client).await
    }

    pub async fn set_track_like(&self, video_id: &str, liked: bool) -> Result<(), CoreError> {
        set_track_like(&self.web_client, video_id, liked).await
    }

    pub fn record_history(&self, track: TrackItem) {
        self.history_store.record(track);
    }

    pub fn history(&self) -> Vec<TrackItem> {
        self.history_store.list()
    }

    pub fn clear_history(&self) {
        self.history_store.clear();
    }

    pub fn get_recap_summary(&self, window_days: Option<u32>) -> RecapSummary {
        self.history_store.recap_summary(window_days)
    }

    /// Exporta favoritos, playlists locales e historial en un JSON portatil.
    pub fn export_local_backup_json(&self) -> Result<String, CoreError> {
        let (likes, playlists) = self.local_library.export_snapshot();
        let history = self.history_store.list();
        let backup = LocalBackupPayload {
            version: 1,
            likes,
            playlists,
            history,
        };
        serde_json::to_string_pretty(&backup)
            .map_err(|error| CoreError::Parse(format!("No se pudo generar el respaldo: {error}")))
    }

    /// Importa y fusiona un respaldo JSON generado por OSMA sin duplicar registros.
    pub fn import_local_backup_json(&self, raw_json: &str) -> Result<BackupImportSummary, CoreError> {
        let payload: LocalBackupPayload = serde_json::from_str(raw_json)
            .map_err(|error| CoreError::InvalidInput(format!("Respaldo JSON inválido: {error}")))?;
        let (likes_added, playlists_added) =
            self.local_library.import_snapshot(payload.likes, payload.playlists);
        let history_added = self.history_store.merge_history(payload.history);
        Ok(BackupImportSummary {
            likes_added,
            playlists_added,
            history_added,
        })
    }

    pub fn toggle_local_like(&self, track: TrackItem) -> bool {
        self.local_library.toggle_like(track)
    }

    pub fn local_likes(&self) -> Vec<TrackItem> {
        self.local_library.likes()
    }

    pub fn local_playlists(&self) -> Vec<LocalPlaylist> {
        self.local_library.playlists()
    }

    pub fn get_local_playlist(&self, playlist_id: &str) -> Option<LocalPlaylist> {
        self.local_library.get_playlist(playlist_id)
    }

    pub fn create_local_playlist(&self, title: &str) -> Option<LocalPlaylist> {
        self.local_library.create_playlist(title)
    }

    pub fn rename_local_playlist(&self, playlist_id: &str, title: &str) -> bool {
        self.local_library.rename_playlist(playlist_id, title)
    }

    pub fn delete_local_playlist(&self, playlist_id: &str) -> bool {
        self.local_library.delete_playlist(playlist_id)
    }

    pub fn add_track_to_local_playlist(&self, playlist_id: &str, track: TrackItem) -> bool {
        self.local_library.add_track(playlist_id, track)
    }

    pub fn remove_track_from_local_playlist(&self, playlist_id: &str, video_id: &str) -> bool {
        self.local_library.remove_track(playlist_id, video_id)
    }

    pub async fn lyrics(
        &self,
        video_id: &str,
        title: &str,
        artist: &str,
        duration_secs: Option<u32>,
    ) -> TrackLyrics {
        self.lyrics_resolver
            .fetch_lyrics(&self.http, &self.web_client, video_id, title, artist, duration_secs)
            .await
    }

    pub async fn skip_segments(
        &self,
        video_id: &str,
        duration_secs: Option<u32>,
    ) -> Result<Vec<SkipSegment>, CoreError> {
        fetch_skip_segments(&self.http, video_id, duration_secs).await
    }

    /// Enriquece metadatos (Deezer + iTunes + Letras), etiqueta `file_path` con `lofty`
    /// y devuelve el nombre base `"Nombre Canción - Artista, Colaboradores"`.
    pub async fn prepare_and_tag_download(
        &self,
        file_path: &str,
        track: TrackItem,
    ) -> Result<TaggedDownloadMetadata, CoreError> {
        let enriched = metadata::enrich_track_metadata(
            &self.http,
            &self.web_client,
            &self.lyrics_resolver,
            &track,
        )
        .await;
        let path = std::path::Path::new(file_path);
        if path.is_file()
            && let Err(error) = tagger::write_tags_to_file(path, &enriched)
        {
            log::warn!("No se pudieron escribir metadatos en {file_path}: {error}");
        }
        let file_stem = metadata::build_download_file_stem(&enriched.title, &enriched.artists);
        Ok(TaggedDownloadMetadata {
            file_stem,
            title: enriched.title,
            artists_display: enriched.artists.join(", "),
            album: enriched.album,
            release_year: enriched.year,
            genre: enriched.genre,
        })
    }

    /// Codifica un archivo PCM s16le a MP3 real usando `shine-rs` (puro Rust).
    pub fn encode_pcm_to_mp3_file(
        &self,
        pcm_path: &str,
        mp3_path: &str,
        sample_rate: u32,
        channels: u8,
        quality: AudioQuality,
    ) -> Result<(), CoreError> {
        mp3_transcoder::encode_pcm_s16le_file_to_mp3(
            std::path::Path::new(pcm_path),
            std::path::Path::new(mp3_path),
            sample_rate,
            channels,
            quality,
        )
    }

    pub async fn youtube_home(&self, chip_params: Option<&str>) -> Result<YoutubeFeed, CoreError> {
        let locale = self.web_client.locale();
        let session = self.web_client.auth_session();
        let visitor = if session.is_none() {
            self.web_client.visitor_data(false).await.ok()
        } else {
            None
        };
        youtube_web::fetch_youtube_home(
            &self.http,
            &locale,
            chip_params,
            session.as_ref(),
            visitor.as_deref(),
        )
        .await
    }

    pub async fn youtube_search(&self, query: &str) -> Result<Vec<YoutubeVideoItem>, CoreError> {
        let locale = self.web_client.locale();
        let session = self.web_client.auth_session();
        let visitor = if session.is_none() {
            self.web_client.visitor_data(false).await.ok()
        } else {
            None
        };
        youtube_web::search_youtube(
            &self.http,
            &locale,
            query,
            session.as_ref(),
            visitor.as_deref(),
        )
        .await
    }

    pub async fn youtube_related(&self, video_id: &str) -> Result<Vec<YoutubeVideoItem>, CoreError> {
        let locale = self.web_client.locale();
        // Sin cookie de cuenta para que /next devuelva videos realmente relacionados con el tema actual.
        let visitor = self.web_client.visitor_data(false).await.ok();
        youtube_web::fetch_youtube_related(&self.http, &locale, video_id, None, visitor.as_deref())
            .await
    }

    pub async fn resolve_video_stream(
        &self,
        video_id: &str,
        max_height: u32,
    ) -> Result<ResolvedVideoStream, CoreError> {
        self.stream_resolver
            .resolve_video_stream(&self.http, video_id, max_height)
            .await
    }

    pub async fn resolve_video_stream_with_options(
        &self,
        video_id: &str,
        max_height: u32,
        codec_pref: VideoCodecPreference,
        preferred_audio_track_id: Option<&str>,
    ) -> Result<ResolvedVideoStream, CoreError> {
        self.stream_resolver
            .resolve_video_stream_with_options(
                &self.http,
                video_id,
                max_height,
                codec_pref,
                preferred_audio_track_id,
            )
            .await
    }

    pub async fn fetch_video_subtitles(
        &self,
        base_url: &str,
    ) -> Result<Vec<VideoSubtitleCue>, CoreError> {
        player_clients::fetch_video_subtitles(&self.http, base_url).await
    }

    pub async fn resolve_video_download_stream(
        &self,
        video_id: &str,
        max_height: u32,
    ) -> Result<ResolvedVideoStream, CoreError> {
        self.stream_resolver
            .resolve_video_download_stream(&self.http, video_id, max_height)
            .await
    }
}

#[derive(Serialize, Deserialize)]
struct LocalBackupPayload {
    #[serde(default)]
    version: u32,
    #[serde(default)]
    likes: Vec<TrackItem>,
    #[serde(default)]
    playlists: Vec<LocalPlaylist>,
    #[serde(default)]
    history: Vec<TrackItem>,
}

fn is_account_gate(error: &CoreError) -> bool {
    matches!(error, CoreError::StreamUnavailable(detail)
        if ACCOUNT_GATE_MARKERS.iter().any(|marker| detail.contains(marker)))
}
