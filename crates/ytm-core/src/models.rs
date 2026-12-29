//! Modelos inmutables compartidos por los parsers y el resolutor de audio.

use serde::{Deserialize, Serialize};

use crate::constants::{DEFAULT_GL, DEFAULT_HL};

/// Idioma (`hl`) y pais (`gl`) enviados en el contexto de InnerTube.
#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ContentLocale {
    pub hl: String,
    pub gl: String,
}

impl Default for ContentLocale {
    fn default() -> Self {
        Self {
            hl: DEFAULT_HL.to_owned(),
            gl: DEFAULT_GL.to_owned(),
        }
    }
}

impl ContentLocale {
    /// Normaliza codigos vacios usando los valores por defecto.
    pub fn normalized(hl: &str, gl: &str) -> Self {
        let clean_hl = hl.trim();
        let clean_gl = gl.trim();
        Self {
            hl: if clean_hl.is_empty() {
                DEFAULT_HL.to_owned()
            } else {
                clean_hl.to_owned()
            },
            gl: if clean_gl.is_empty() {
                DEFAULT_GL.to_owned()
            } else {
                clean_gl.to_ascii_uppercase()
            },
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct Thumbnail {
    pub url: String,
    pub width: u32,
    pub height: u32,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct EntityLink {
    pub name: String,
    pub browse_id: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct TrackItem {
    pub video_id: String,
    pub title: String,
    pub artists: Vec<EntityLink>,
    pub album: Option<EntityLink>,
    pub duration_seconds: Option<u32>,
    pub thumbnails: Vec<Thumbnail>,
    pub is_explicit: bool,
    #[serde(default)]
    pub is_topic_audio: bool,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum CollectionKind {
    Album,
    Playlist,
    Artist,
    Mix,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct CollectionSummary {
    pub browse_id: String,
    pub playlist_id: Option<String>,
    pub title: String,
    pub subtitle: String,
    pub kind: CollectionKind,
    pub thumbnails: Vec<Thumbnail>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct HomeChip {
    pub title: String,
    pub params: String,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct HomeShelf {
    pub title: String,
    pub tracks: Vec<TrackItem>,
    pub collections: Vec<CollectionSummary>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct HomeFeed {
    pub chips: Vec<HomeChip>,
    pub shelves: Vec<HomeShelf>,
    pub continuation: Option<String>,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum SearchFilter {
    All,
    Songs,
    Albums,
    Playlists,
    Artists,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct SearchResults {
    pub tracks: Vec<TrackItem>,
    pub collections: Vec<CollectionSummary>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ArtistDetail {
    pub browse_id: String,
    pub name: String,
    pub subtitle: String,
    pub description: Option<String>,
    pub thumbnails: Vec<Thumbnail>,
    pub radio_playlist_id: Option<String>,
    pub top_songs: Vec<TrackItem>,
    pub albums: Vec<CollectionSummary>,
    pub singles: Vec<CollectionSummary>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct RecapTrackStat {
    pub track: TrackItem,
    pub play_count: u32,
    pub total_seconds: u64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct RecapArtistStat {
    pub name: String,
    pub browse_id: Option<String>,
    pub thumbnail_url: Option<String>,
    pub play_count: u32,
    pub total_seconds: u64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct RecapSummary {
    pub total_plays: u32,
    pub total_minutes: u64,
    pub top_tracks: Vec<RecapTrackStat>,
    pub top_artists: Vec<RecapArtistStat>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct BackupImportSummary {
    pub likes_added: u32,
    pub playlists_added: u32,
    pub history_added: u32,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct CollectionDetail {
    pub summary: CollectionSummary,
    pub description: Option<String>,
    pub tracks: Vec<TrackItem>,
}

/// Preferencia de calidad para streaming y descargas sin conexion.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum AudioQuality {
    Low,
    Normal,
    #[default]
    High,
}

/// Fuente empleada para resolver un stream, utilizada para failover y cacheo de rechazos.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum StreamSourceKind {
    VisionOsProgressive,
    VisionOsHls,
    IosAppProgressive,
    IosAppHls,
    AndroidAppProgressive,
    IosProducerProgressive,
    IosProducerHls,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct ResolvedStream {
    pub video_id: String,
    pub url: String,
    pub user_agent: String,
    pub is_hls: bool,
    pub source_kind: StreamSourceKind,
    pub mime_type: String,
    pub itag: u32,
    pub bitrate_bps: Option<u64>,
    pub content_length: Option<u64>,
    pub duration_ms: u64,
    pub loudness_db: Option<f32>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct AccountProfile {
    pub name: String,
    pub handle: String,
    pub avatar_url: Option<String>,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum LyricsSyncMode {
    Syllable,
    Word,
    Line,
    Plain,
    Unavailable,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct LyricWord {
    pub start_ms: u64,
    pub end_ms: u64,
    pub text: String,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct LyricLine {
    pub start_ms: u64,
    pub end_ms: u64,
    pub text: String,
    pub words: Vec<LyricWord>,
    pub is_instrumental: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct TrackLyrics {
    pub provider: String,
    pub sync_mode: LyricsSyncMode,
    pub lines: Vec<LyricLine>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct SkipSegment {
    pub start_ms: u64,
    pub end_ms: u64,
    pub category: String,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct TaggedDownloadMetadata {
    pub file_stem: String,
    pub title: String,
    pub artists_display: String,
    pub album: Option<String>,
    pub release_year: Option<u32>,
    pub genre: Option<String>,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub enum VideoCodecPreference {
    Auto,
    Av1,
    Vp9,
    Avc,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct VideoAudioTrackOption {
    pub id: String,
    pub display_name: String,
    pub language_code: String,
    pub is_original: bool,
    pub is_default: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct VideoCaptionTrack {
    pub language_code: String,
    pub name: String,
    pub base_url: String,
    pub is_auto_generated: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct VideoSubtitleCue {
    pub start_ms: u64,
    pub end_ms: u64,
    pub text: String,
}

/// Stream de video resuelto (HLS maestro adaptativo, MP4+AAC adaptativo o MP4 muxado).
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct ResolvedVideoStream {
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
    #[serde(default)]
    pub video_codec: String,
    #[serde(default)]
    pub available_codecs: Vec<String>,
    #[serde(default)]
    pub audio_tracks: Vec<VideoAudioTrackOption>,
    #[serde(default)]
    pub selected_audio_track_id: Option<String>,
    #[serde(default)]
    pub caption_tracks: Vec<VideoCaptionTrack>,
}

/// Elemento de video del catálogo general de YouTube (exclusivo del Modo YouTube oculto).
#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct YoutubeVideoItem {
    pub video_id: String,
    pub title: String,
    pub channel_name: String,
    pub channel_id: Option<String>,
    pub views_text: String,
    pub published_text: String,
    pub duration_seconds: Option<u32>,
    pub duration_text: String,
    pub thumbnails: Vec<Thumbnail>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct YoutubeFeed {
    pub chips: Vec<HomeChip>,
    pub videos: Vec<YoutubeVideoItem>,
}
