//! Bindings UniFFI para invocar `ytm-core` desde la app Android Kotlin/Compose.

use std::path::PathBuf;
use std::sync::{Arc, Once};

use tokio::runtime::Runtime;
use ytm_core::error::CoreError;
use ytm_core::local_library::LocalPlaylist;
use ytm_core::models::{
    AccountProfile, ArtistDetail, AudioQuality, BackupImportSummary, CollectionDetail,
    CollectionKind, CollectionSummary, ContentLocale, EntityLink, HomeChip, HomeFeed, HomeShelf,
    LyricLine, LyricWord, LyricsSyncMode, RecapArtistStat, RecapSummary, RecapTrackStat,
    ResolvedStream, ResolvedVideoStream, SearchFilter, SearchResults, SkipSegment,
    StreamSourceKind, TaggedDownloadMetadata, Thumbnail, TrackItem, TrackLyrics,
    VideoAudioTrackOption, VideoCaptionTrack, VideoCodecPreference, VideoSubtitleCue, YoutubeFeed,
    YoutubeVideoItem,
};
use ytm_core::YtmEngine;

uniffi::setup_scaffolding!("ytm_ffi");

static LOGGING_INIT: Once = Once::new();

fn init_logging_once() {
    LOGGING_INIT.call_once(|| {
        #[cfg(target_os = "android")]
        {
            android_logger::init_once(
                android_logger::Config::default()
                    .with_tag("OsmaRust")
                    .with_max_level(log::LevelFilter::Info),
            );
        }
    });
}

#[derive(Clone, Debug, thiserror::Error, uniffi::Error)]
pub enum FfiError {
    #[error("{detail}")]
    Core { code: String, detail: String },
}

impl From<CoreError> for FfiError {
    fn from(error: CoreError) -> Self {
        let code = match &error {
            CoreError::Network(_) => "NETWORK",
            CoreError::HttpStatus { .. } => "HTTP_STATUS",
            CoreError::Parse(_) => "PARSE",
            CoreError::StreamUnavailable(_) => "STREAM_UNAVAILABLE",
            CoreError::InvalidInput(_) => "INVALID_INPUT",
        };
        Self::Core {
            code: code.to_owned(),
            detail: error.to_string(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiThumbnail {
    pub url: String,
    pub width: u32,
    pub height: u32,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiEntityLink {
    pub name: String,
    pub browse_id: Option<String>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiTrackItem {
    pub video_id: String,
    pub title: String,
    pub artists: Vec<FfiEntityLink>,
    pub album: Option<FfiEntityLink>,
    pub duration_seconds: Option<u32>,
    pub thumbnails: Vec<FfiThumbnail>,
    pub is_explicit: bool,
    pub is_topic_audio: bool,
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiCollectionKind {
    Album,
    Playlist,
    Artist,
    Mix,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiCollectionSummary {
    pub browse_id: String,
    pub playlist_id: Option<String>,
    pub title: String,
    pub subtitle: String,
    pub kind: FfiCollectionKind,
    pub thumbnails: Vec<FfiThumbnail>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiHomeChip {
    pub title: String,
    pub params: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiHomeShelf {
    pub title: String,
    pub tracks: Vec<FfiTrackItem>,
    pub collections: Vec<FfiCollectionSummary>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiHomeFeed {
    pub chips: Vec<FfiHomeChip>,
    pub shelves: Vec<FfiHomeShelf>,
    pub continuation: Option<String>,
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiSearchFilter {
    All,
    Songs,
    Albums,
    Playlists,
    Artists,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiSearchResults {
    pub tracks: Vec<FfiTrackItem>,
    pub collections: Vec<FfiCollectionSummary>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiArtistDetail {
    pub browse_id: String,
    pub name: String,
    pub subtitle: String,
    pub description: Option<String>,
    pub thumbnails: Vec<FfiThumbnail>,
    pub radio_playlist_id: Option<String>,
    pub top_songs: Vec<FfiTrackItem>,
    pub albums: Vec<FfiCollectionSummary>,
    pub singles: Vec<FfiCollectionSummary>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiRecapTrackStat {
    pub track: FfiTrackItem,
    pub play_count: u32,
    pub total_seconds: u64,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiRecapArtistStat {
    pub name: String,
    pub browse_id: Option<String>,
    pub thumbnail_url: Option<String>,
    pub play_count: u32,
    pub total_seconds: u64,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiRecapSummary {
    pub total_plays: u32,
    pub total_minutes: u64,
    pub top_tracks: Vec<FfiRecapTrackStat>,
    pub top_artists: Vec<FfiRecapArtistStat>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiBackupImportSummary {
    pub likes_added: u32,
    pub playlists_added: u32,
    pub history_added: u32,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiCollectionDetail {
    pub summary: FfiCollectionSummary,
    pub description: Option<String>,
    pub tracks: Vec<FfiTrackItem>,
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiAudioQuality {
    Low,
    Normal,
    High,
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiStreamSourceKind {
    VisionOsProgressive,
    VisionOsHls,
    IosAppProgressive,
    IosAppHls,
    AndroidAppProgressive,
    IosProducerProgressive,
    IosProducerHls,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiLocalPlaylist {
    pub id: String,
    pub title: String,
    pub tracks: Vec<FfiTrackItem>,
    pub created_at_secs: u64,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiResolvedStream {
    pub video_id: String,
    pub url: String,
    pub user_agent: String,
    pub is_hls: bool,
    pub source_kind: FfiStreamSourceKind,
    pub mime_type: String,
    pub itag: u32,
    pub bitrate_bps: Option<u64>,
    pub content_length: Option<u64>,
    pub duration_ms: u64,
    pub loudness_db: Option<f32>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiAccountProfile {
    pub name: String,
    pub handle: String,
    pub avatar_url: Option<String>,
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiLyricsSyncMode {
    Syllable,
    Word,
    Line,
    Plain,
    Unavailable,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiLyricWord {
    pub start_ms: u64,
    pub end_ms: u64,
    pub text: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiLyricLine {
    pub start_ms: u64,
    pub end_ms: u64,
    pub text: String,
    pub words: Vec<FfiLyricWord>,
    pub is_instrumental: bool,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiTrackLyrics {
    pub provider: String,
    pub sync_mode: FfiLyricsSyncMode,
    pub lines: Vec<FfiLyricLine>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiSkipSegment {
    pub start_ms: u64,
    pub end_ms: u64,
    pub category: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiTaggedDownloadMetadata {
    pub file_stem: String,
    pub title: String,
    pub artists_display: String,
    pub album: Option<String>,
    pub release_year: Option<u32>,
    pub genre: Option<String>,
}

/// Objeto compartido entre Kotlin y Rust con su propio runtime Tokio multi-hilo.
#[derive(uniffi::Object)]
pub struct FfiYtmClient {
    engine: YtmEngine,
    runtime: Runtime,
}

#[uniffi::export]
impl FfiYtmClient {
    #[uniffi::constructor]
    pub fn new(cache_dir: String, hl: String, gl: String) -> Result<Arc<Self>, FfiError> {
        init_logging_once();
        let cache_path = (!cache_dir.trim().is_empty()).then(|| PathBuf::from(cache_dir));
        let locale = ContentLocale::normalized(&hl, &gl);
        let engine = YtmEngine::new(cache_path, locale)?;
        let runtime = Runtime::new().map_err(|error| FfiError::Core {
            code: "RUNTIME".to_owned(),
            detail: format!("No se pudo crear el runtime Tokio: {error}"),
        })?;
        Ok(Arc::new(Self { engine, runtime }))
    }

    pub fn set_locale(&self, hl: String, gl: String) {
        self.engine.set_locale(ContentLocale::normalized(&hl, &gl));
    }

    pub fn set_prefer_topic_audio(&self, enabled: bool) {
        self.engine.set_prefer_topic_audio(enabled);
    }

    pub fn resolve_topic_track(&self, track: FfiTrackItem) -> FfiTrackItem {
        let resolved = self
            .runtime
            .block_on(self.engine.resolve_topic_track(unmap_track(track)));
        map_track(resolved)
    }

    pub fn get_home_feed(&self, chip_params: Option<String>) -> Result<FfiHomeFeed, FfiError> {
        let feed = self
            .runtime
            .block_on(self.engine.home_feed(chip_params.as_deref()))?;
        Ok(map_home_feed(feed))
    }

    pub fn search(&self, query: String) -> Result<FfiSearchResults, FfiError> {
        let results = self
            .runtime
            .block_on(self.engine.search(&query, false))?;
        Ok(map_search_results(results))
    }

    pub fn search_filtered(
        &self,
        query: String,
        filter: FfiSearchFilter,
    ) -> Result<FfiSearchResults, FfiError> {
        let results = self
            .runtime
            .block_on(self.engine.search_filtered(&query, map_ffi_search_filter(filter)))?;
        Ok(map_search_results(results))
    }

    pub fn search_suggestions(&self, query: String) -> Result<Vec<String>, FfiError> {
        let items = self
            .runtime
            .block_on(self.engine.search_suggestions(&query))?;
        Ok(items)
    }

    pub fn get_artist_detail(&self, browse_id: String) -> Result<FfiArtistDetail, FfiError> {
        let detail = self
            .runtime
            .block_on(self.engine.artist_detail(&browse_id))?;
        Ok(map_artist_detail(detail))
    }

    pub fn get_collection(&self, browse_id: String) -> Result<FfiCollectionDetail, FfiError> {
        let detail = self
            .runtime
            .block_on(self.engine.collection_detail(&browse_id))?;
        Ok(map_collection_detail(detail))
    }

    pub fn get_radio_queue(&self, video_id: String) -> Result<Vec<FfiTrackItem>, FfiError> {
        let tracks = self
            .runtime
            .block_on(self.engine.radio_queue(&video_id))?;
        Ok(tracks.into_iter().map(map_track).collect())
    }

    pub fn resolve_stream(&self, video_id: String) -> Result<FfiResolvedStream, FfiError> {
        let stream = self
            .runtime
            .block_on(self.engine.resolve_stream(&video_id))?;
        Ok(map_resolved_stream(stream))
    }

    pub fn resolve_stream_for_track(
        &self,
        video_id: String,
        title: String,
        artist: String,
        quality: FfiAudioQuality,
    ) -> Result<FfiResolvedStream, FfiError> {
        let stream = self.runtime.block_on(self.engine.resolve_stream_for_track(
            &video_id,
            &title,
            &artist,
            map_ffi_audio_quality(quality),
        ))?;
        Ok(map_resolved_stream(stream))
    }

    pub fn report_stream_refused(&self, video_id: String, source_kind: FfiStreamSourceKind) {
        self.engine
            .report_stream_refused(&video_id, map_ffi_source_kind(source_kind));
    }

    pub fn reset_network_state(&self) {
        self.engine.reset_network_state();
    }

    pub fn set_cookie_session(&self, cookie: Option<String>) -> bool {
        self.engine.set_cookie_session(cookie)
    }

    pub fn is_signed_in(&self) -> bool {
        self.engine.is_signed_in()
    }

    pub fn get_account_profile(&self) -> Result<Option<FfiAccountProfile>, FfiError> {
        let profile = self.runtime.block_on(self.engine.account_profile())?;
        Ok(profile.map(|AccountProfile { name, handle, avatar_url }| FfiAccountProfile {
            name,
            handle,
            avatar_url,
        }))
    }

    pub fn get_liked_songs(&self) -> Result<Vec<FfiTrackItem>, FfiError> {
        let tracks = self.runtime.block_on(self.engine.liked_songs())?;
        Ok(tracks.into_iter().map(map_track).collect())
    }

    pub fn get_saved_playlists(&self) -> Result<Vec<FfiCollectionSummary>, FfiError> {
        let items = self.runtime.block_on(self.engine.saved_playlists())?;
        Ok(items.into_iter().map(map_collection_summary).collect())
    }

    pub fn get_saved_albums(&self) -> Result<Vec<FfiCollectionSummary>, FfiError> {
        let items = self.runtime.block_on(self.engine.saved_albums())?;
        Ok(items.into_iter().map(map_collection_summary).collect())
    }

    pub fn set_track_like(&self, video_id: String, liked: bool) -> Result<(), FfiError> {
        self.runtime
            .block_on(self.engine.set_track_like(&video_id, liked))?;
        Ok(())
    }

    pub fn record_history(&self, track: FfiTrackItem) {
        self.engine.record_history(unmap_track(track));
    }

    pub fn get_history(&self) -> Vec<FfiTrackItem> {
        self.engine.history().into_iter().map(map_track).collect()
    }

    pub fn clear_history(&self) {
        self.engine.clear_history();
    }

    pub fn get_recap_summary(&self, window_days: Option<u32>) -> FfiRecapSummary {
        map_recap_summary(self.engine.get_recap_summary(window_days))
    }

    pub fn export_local_backup_json(&self) -> Result<String, FfiError> {
        Ok(self.engine.export_local_backup_json()?)
    }

    pub fn import_local_backup_json(
        &self,
        raw_json: String,
    ) -> Result<FfiBackupImportSummary, FfiError> {
        let BackupImportSummary {
            likes_added,
            playlists_added,
            history_added,
        } = self.engine.import_local_backup_json(&raw_json)?;
        Ok(FfiBackupImportSummary {
            likes_added,
            playlists_added,
            history_added,
        })
    }

    pub fn toggle_local_like(&self, track: FfiTrackItem) -> bool {
        self.engine.toggle_local_like(unmap_track(track))
    }

    pub fn get_local_likes(&self) -> Vec<FfiTrackItem> {
        self.engine.local_likes().into_iter().map(map_track).collect()
    }

    pub fn get_local_playlists(&self) -> Vec<FfiLocalPlaylist> {
        self.engine
            .local_playlists()
            .into_iter()
            .map(map_local_playlist)
            .collect()
    }

    pub fn get_local_playlist(&self, playlist_id: String) -> Option<FfiLocalPlaylist> {
        self.engine
            .get_local_playlist(&playlist_id)
            .map(map_local_playlist)
    }

    pub fn create_local_playlist(&self, title: String) -> Option<FfiLocalPlaylist> {
        self.engine
            .create_local_playlist(&title)
            .map(map_local_playlist)
    }

    pub fn rename_local_playlist(&self, playlist_id: String, title: String) -> bool {
        self.engine.rename_local_playlist(&playlist_id, &title)
    }

    pub fn delete_local_playlist(&self, playlist_id: String) -> bool {
        self.engine.delete_local_playlist(&playlist_id)
    }

    pub fn add_track_to_local_playlist(&self, playlist_id: String, track: FfiTrackItem) -> bool {
        self.engine
            .add_track_to_local_playlist(&playlist_id, unmap_track(track))
    }

    pub fn remove_track_from_local_playlist(&self, playlist_id: String, video_id: String) -> bool {
        self.engine
            .remove_track_from_local_playlist(&playlist_id, &video_id)
    }

    pub fn get_lyrics(
        &self,
        video_id: String,
        title: String,
        artist: String,
        duration_seconds: Option<u32>,
    ) -> Result<FfiTrackLyrics, FfiError> {
        let lyrics = self.runtime.block_on(self.engine.lyrics(
            &video_id,
            &title,
            &artist,
            duration_seconds,
        ));
        Ok(map_track_lyrics(lyrics))
    }

    pub fn get_skip_segments(
        &self,
        video_id: String,
        duration_seconds: Option<u32>,
    ) -> Vec<FfiSkipSegment> {
        self.runtime
            .block_on(self.engine.skip_segments(&video_id, duration_seconds))
            .unwrap_or_default()
            .into_iter()
            .map(|SkipSegment { start_ms, end_ms, category }| FfiSkipSegment {
                start_ms,
                end_ms,
                category,
            })
            .collect()
    }

    pub fn prepare_and_tag_download(
        &self,
        file_path: String,
        track: FfiTrackItem,
    ) -> Result<FfiTaggedDownloadMetadata, FfiError> {
        let TaggedDownloadMetadata {
            file_stem,
            title,
            artists_display,
            album,
            release_year,
            genre,
        } = self
            .runtime
            .block_on(self.engine.prepare_and_tag_download(&file_path, unmap_track(track)))?;
        Ok(FfiTaggedDownloadMetadata {
            file_stem,
            title,
            artists_display,
            album,
            release_year,
            genre,
        })
    }

    pub fn encode_pcm_to_mp3_file(
        &self,
        pcm_path: String,
        mp3_path: String,
        sample_rate: u32,
        channels: u8,
        quality: FfiAudioQuality,
    ) -> Result<(), FfiError> {
        self.engine.encode_pcm_to_mp3_file(
            &pcm_path,
            &mp3_path,
            sample_rate,
            channels,
            map_ffi_audio_quality(quality),
        )?;
        Ok(())
    }

    pub fn get_youtube_home(&self, chip_params: Option<String>) -> Result<FfiYoutubeFeed, FfiError> {
        let feed = self
            .runtime
            .block_on(self.engine.youtube_home(chip_params.as_deref()))?;
        Ok(map_youtube_feed(feed))
    }

    pub fn search_youtube(&self, query: String) -> Result<Vec<FfiYoutubeVideoItem>, FfiError> {
        let items = self.runtime.block_on(self.engine.youtube_search(&query))?;
        Ok(items.into_iter().map(map_youtube_video).collect())
    }

    pub fn get_youtube_related(&self, video_id: String) -> Result<Vec<FfiYoutubeVideoItem>, FfiError> {
        let items = self
            .runtime
            .block_on(self.engine.youtube_related(&video_id))?;
        Ok(items.into_iter().map(map_youtube_video).collect())
    }

    pub fn resolve_video_stream(
        &self,
        video_id: String,
        max_height: u32,
    ) -> Result<FfiResolvedVideoStream, FfiError> {
        let stream = self
            .runtime
            .block_on(self.engine.resolve_video_stream(&video_id, max_height))?;
        Ok(map_video_stream(stream))
    }

    pub fn resolve_video_stream_with_options(
        &self,
        video_id: String,
        max_height: u32,
        codec: FfiVideoCodecPreference,
        preferred_audio_track_id: Option<String>,
    ) -> Result<FfiResolvedVideoStream, FfiError> {
        let stream = self.runtime.block_on(
            self.engine.resolve_video_stream_with_options(
                &video_id,
                max_height,
                map_ffi_video_codec(codec),
                preferred_audio_track_id.as_deref(),
            ),
        )?;
        Ok(map_video_stream(stream))
    }

    pub fn fetch_video_subtitles(
        &self,
        base_url: String,
    ) -> Result<Vec<FfiVideoSubtitleCue>, FfiError> {
        let cues = self
            .runtime
            .block_on(self.engine.fetch_video_subtitles(&base_url))?;
        Ok(cues
            .into_iter()
            .map(|VideoSubtitleCue { start_ms, end_ms, text }| FfiVideoSubtitleCue {
                start_ms,
                end_ms,
                text,
            })
            .collect())
    }

    pub fn resolve_video_download_stream(
        &self,
        video_id: String,
        max_height: u32,
    ) -> Result<FfiResolvedVideoStream, FfiError> {
        let stream = self
            .runtime
            .block_on(self.engine.resolve_video_download_stream(&video_id, max_height))?;
        Ok(map_video_stream(stream))
    }
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiVideoCodecPreference {
    Auto,
    Av1,
    Vp9,
    Avc,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiVideoAudioTrackOption {
    pub id: String,
    pub display_name: String,
    pub language_code: String,
    pub is_original: bool,
    pub is_default: bool,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiVideoCaptionTrack {
    pub language_code: String,
    pub name: String,
    pub base_url: String,
    pub is_auto_generated: bool,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiVideoSubtitleCue {
    pub start_ms: u64,
    pub end_ms: u64,
    pub text: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiResolvedVideoStream {
    pub video_id: String,
    pub url: String,
    pub audio_url: Option<String>,
    pub user_agent: String,
    pub is_hls: bool,
    pub width: u32,
    pub height: u32,
    pub mime_type: String,
    pub content_length: Option<u64>,
    pub audio_content_length: Option<u64>,
    pub duration_ms: u64,
    pub loudness_db: Option<f32>,
    pub video_codec: String,
    pub available_codecs: Vec<String>,
    pub audio_tracks: Vec<FfiVideoAudioTrackOption>,
    pub selected_audio_track_id: Option<String>,
    pub caption_tracks: Vec<FfiVideoCaptionTrack>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiYoutubeVideoItem {
    pub video_id: String,
    pub title: String,
    pub channel_name: String,
    pub channel_id: Option<String>,
    pub views_text: String,
    pub published_text: String,
    pub duration_seconds: Option<u32>,
    pub duration_text: String,
    pub thumbnails: Vec<FfiThumbnail>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiYoutubeFeed {
    pub chips: Vec<FfiHomeChip>,
    pub videos: Vec<FfiYoutubeVideoItem>,
}

fn map_ffi_video_codec(codec: FfiVideoCodecPreference) -> VideoCodecPreference {
    match codec {
        FfiVideoCodecPreference::Auto => VideoCodecPreference::Auto,
        FfiVideoCodecPreference::Av1 => VideoCodecPreference::Av1,
        FfiVideoCodecPreference::Vp9 => VideoCodecPreference::Vp9,
        FfiVideoCodecPreference::Avc => VideoCodecPreference::Avc,
    }
}

fn map_video_stream(stream: ResolvedVideoStream) -> FfiResolvedVideoStream {
    FfiResolvedVideoStream {
        video_id: stream.video_id,
        url: stream.url,
        audio_url: stream.audio_url,
        user_agent: stream.user_agent,
        is_hls: stream.is_hls,
        width: stream.width,
        height: stream.height,
        mime_type: stream.mime_type,
        content_length: stream.content_length,
        audio_content_length: stream.audio_content_length,
        duration_ms: stream.duration_ms,
        loudness_db: stream.loudness_db,
        video_codec: stream.video_codec,
        available_codecs: stream.available_codecs,
        audio_tracks: stream
            .audio_tracks
            .into_iter()
            .map(
                |VideoAudioTrackOption {
                     id,
                     display_name,
                     language_code,
                     is_original,
                     is_default,
                 }| FfiVideoAudioTrackOption {
                    id,
                    display_name,
                    language_code,
                    is_original,
                    is_default,
                },
            )
            .collect(),
        selected_audio_track_id: stream.selected_audio_track_id,
        caption_tracks: stream
            .caption_tracks
            .into_iter()
            .map(
                |VideoCaptionTrack {
                     language_code,
                     name,
                     base_url,
                     is_auto_generated,
                 }| FfiVideoCaptionTrack {
                    language_code,
                    name,
                    base_url,
                    is_auto_generated,
                },
            )
            .collect(),
    }
}

fn map_youtube_video(item: YoutubeVideoItem) -> FfiYoutubeVideoItem {
    FfiYoutubeVideoItem {
        video_id: item.video_id,
        title: item.title,
        channel_name: item.channel_name,
        channel_id: item.channel_id,
        views_text: item.views_text,
        published_text: item.published_text,
        duration_seconds: item.duration_seconds,
        duration_text: item.duration_text,
        thumbnails: item.thumbnails.into_iter().map(map_thumbnail).collect(),
    }
}

fn map_youtube_feed(feed: YoutubeFeed) -> FfiYoutubeFeed {
    FfiYoutubeFeed {
        chips: feed
            .chips
            .into_iter()
            .map(|HomeChip { title, params }| FfiHomeChip { title, params })
            .collect(),
        videos: feed.videos.into_iter().map(map_youtube_video).collect(),
    }
}

fn map_thumbnail(item: Thumbnail) -> FfiThumbnail {
    FfiThumbnail {
        url: item.url,
        width: item.width,
        height: item.height,
    }
}

fn map_link(item: EntityLink) -> FfiEntityLink {
    FfiEntityLink {
        name: item.name,
        browse_id: item.browse_id,
    }
}

fn map_track(item: TrackItem) -> FfiTrackItem {
    FfiTrackItem {
        video_id: item.video_id,
        title: item.title,
        artists: item.artists.into_iter().map(map_link).collect(),
        album: item.album.map(map_link),
        duration_seconds: item.duration_seconds,
        thumbnails: item.thumbnails.into_iter().map(map_thumbnail).collect(),
        is_explicit: item.is_explicit,
        is_topic_audio: item.is_topic_audio,
    }
}

fn map_collection_kind(kind: CollectionKind) -> FfiCollectionKind {
    match kind {
        CollectionKind::Album => FfiCollectionKind::Album,
        CollectionKind::Playlist => FfiCollectionKind::Playlist,
        CollectionKind::Artist => FfiCollectionKind::Artist,
        CollectionKind::Mix => FfiCollectionKind::Mix,
    }
}

fn map_collection_summary(item: CollectionSummary) -> FfiCollectionSummary {
    FfiCollectionSummary {
        browse_id: item.browse_id,
        playlist_id: item.playlist_id,
        title: item.title,
        subtitle: item.subtitle,
        kind: map_collection_kind(item.kind),
        thumbnails: item.thumbnails.into_iter().map(map_thumbnail).collect(),
    }
}

fn map_home_feed(feed: HomeFeed) -> FfiHomeFeed {
    FfiHomeFeed {
        chips: feed
            .chips
            .into_iter()
            .map(|HomeChip { title, params }| FfiHomeChip { title, params })
            .collect(),
        shelves: feed
            .shelves
            .into_iter()
            .map(|HomeShelf { title, tracks, collections }| FfiHomeShelf {
                title,
                tracks: tracks.into_iter().map(map_track).collect(),
                collections: collections
                    .into_iter()
                    .map(map_collection_summary)
                    .collect(),
            })
            .collect(),
        continuation: feed.continuation,
    }
}

fn map_search_results(results: SearchResults) -> FfiSearchResults {
    FfiSearchResults {
        tracks: results.tracks.into_iter().map(map_track).collect(),
        collections: results
            .collections
            .into_iter()
            .map(map_collection_summary)
            .collect(),
    }
}

fn map_collection_detail(detail: CollectionDetail) -> FfiCollectionDetail {
    FfiCollectionDetail {
        summary: map_collection_summary(detail.summary),
        description: detail.description,
        tracks: detail.tracks.into_iter().map(map_track).collect(),
    }
}

fn map_ffi_audio_quality(quality: FfiAudioQuality) -> AudioQuality {
    match quality {
        FfiAudioQuality::Low => AudioQuality::Low,
        FfiAudioQuality::Normal => AudioQuality::Normal,
        FfiAudioQuality::High => AudioQuality::High,
    }
}

fn map_local_playlist(playlist: LocalPlaylist) -> FfiLocalPlaylist {
    FfiLocalPlaylist {
        id: playlist.id,
        title: playlist.title,
        tracks: playlist.tracks.into_iter().map(map_track).collect(),
        created_at_secs: playlist.created_at_secs,
    }
}

fn map_source_kind(kind: StreamSourceKind) -> FfiStreamSourceKind {
    match kind {
        StreamSourceKind::VisionOsProgressive => FfiStreamSourceKind::VisionOsProgressive,
        StreamSourceKind::VisionOsHls => FfiStreamSourceKind::VisionOsHls,
        StreamSourceKind::IosAppProgressive => FfiStreamSourceKind::IosAppProgressive,
        StreamSourceKind::IosAppHls => FfiStreamSourceKind::IosAppHls,
        StreamSourceKind::AndroidAppProgressive => FfiStreamSourceKind::AndroidAppProgressive,
        StreamSourceKind::IosProducerProgressive => FfiStreamSourceKind::IosProducerProgressive,
        StreamSourceKind::IosProducerHls => FfiStreamSourceKind::IosProducerHls,
    }
}

fn map_ffi_source_kind(kind: FfiStreamSourceKind) -> StreamSourceKind {
    match kind {
        FfiStreamSourceKind::VisionOsProgressive => StreamSourceKind::VisionOsProgressive,
        FfiStreamSourceKind::VisionOsHls => StreamSourceKind::VisionOsHls,
        FfiStreamSourceKind::IosAppProgressive => StreamSourceKind::IosAppProgressive,
        FfiStreamSourceKind::IosAppHls => StreamSourceKind::IosAppHls,
        FfiStreamSourceKind::AndroidAppProgressive => StreamSourceKind::AndroidAppProgressive,
        FfiStreamSourceKind::IosProducerProgressive => StreamSourceKind::IosProducerProgressive,
        FfiStreamSourceKind::IosProducerHls => StreamSourceKind::IosProducerHls,
    }
}

fn map_resolved_stream(stream: ResolvedStream) -> FfiResolvedStream {
    FfiResolvedStream {
        video_id: stream.video_id,
        url: stream.url,
        user_agent: stream.user_agent,
        is_hls: stream.is_hls,
        source_kind: map_source_kind(stream.source_kind),
        mime_type: stream.mime_type,
        itag: stream.itag,
        bitrate_bps: stream.bitrate_bps,
        content_length: stream.content_length,
        duration_ms: stream.duration_ms,
        loudness_db: stream.loudness_db,
    }
}

fn unmap_track(item: FfiTrackItem) -> TrackItem {
    TrackItem {
        video_id: item.video_id,
        title: item.title,
        artists: item
            .artists
            .into_iter()
            .map(|link| EntityLink {
                name: link.name,
                browse_id: link.browse_id,
            })
            .collect(),
        album: item.album.map(|link| EntityLink {
            name: link.name,
            browse_id: link.browse_id,
        }),
        duration_seconds: item.duration_seconds,
        thumbnails: item
            .thumbnails
            .into_iter()
            .map(|thumb| Thumbnail {
                url: thumb.url,
                width: thumb.width,
                height: thumb.height,
            })
            .collect(),
        is_explicit: item.is_explicit,
        is_topic_audio: item.is_topic_audio,
    }
}

fn map_ffi_search_filter(filter: FfiSearchFilter) -> SearchFilter {
    match filter {
        FfiSearchFilter::All => SearchFilter::All,
        FfiSearchFilter::Songs => SearchFilter::Songs,
        FfiSearchFilter::Albums => SearchFilter::Albums,
        FfiSearchFilter::Playlists => SearchFilter::Playlists,
        FfiSearchFilter::Artists => SearchFilter::Artists,
    }
}

fn map_artist_detail(detail: ArtistDetail) -> FfiArtistDetail {
    FfiArtistDetail {
        browse_id: detail.browse_id,
        name: detail.name,
        subtitle: detail.subtitle,
        description: detail.description,
        thumbnails: detail.thumbnails.into_iter().map(map_thumbnail).collect(),
        radio_playlist_id: detail.radio_playlist_id,
        top_songs: detail.top_songs.into_iter().map(map_track).collect(),
        albums: detail.albums.into_iter().map(map_collection_summary).collect(),
        singles: detail.singles.into_iter().map(map_collection_summary).collect(),
    }
}

fn map_recap_summary(summary: RecapSummary) -> FfiRecapSummary {
    FfiRecapSummary {
        total_plays: summary.total_plays,
        total_minutes: summary.total_minutes,
        top_tracks: summary
            .top_tracks
            .into_iter()
            .map(|RecapTrackStat { track, play_count, total_seconds }| FfiRecapTrackStat {
                track: map_track(track),
                play_count,
                total_seconds,
            })
            .collect(),
        top_artists: summary
            .top_artists
            .into_iter()
            .map(|RecapArtistStat { name, browse_id, thumbnail_url, play_count, total_seconds }| {
                FfiRecapArtistStat {
                    name,
                    browse_id,
                    thumbnail_url,
                    play_count,
                    total_seconds,
                }
            })
            .collect(),
    }
}

fn map_track_lyrics(lyrics: TrackLyrics) -> FfiTrackLyrics {
    let sync_mode = match lyrics.sync_mode {
        LyricsSyncMode::Syllable => FfiLyricsSyncMode::Syllable,
        LyricsSyncMode::Word => FfiLyricsSyncMode::Word,
        LyricsSyncMode::Line => FfiLyricsSyncMode::Line,
        LyricsSyncMode::Plain => FfiLyricsSyncMode::Plain,
        LyricsSyncMode::Unavailable => FfiLyricsSyncMode::Unavailable,
    };
    FfiTrackLyrics {
        provider: lyrics.provider,
        sync_mode,
        lines: lyrics
            .lines
            .into_iter()
            .map(|LyricLine { start_ms, end_ms, text, words, is_instrumental }| FfiLyricLine {
                start_ms,
                end_ms,
                text,
                words: words
                    .into_iter()
                    .map(|LyricWord { start_ms, end_ms, text }| FfiLyricWord {
                        start_ms,
                        end_ms,
                        text,
                    })
                    .collect(),
                is_instrumental,
            })
            .collect(),
    }
}
