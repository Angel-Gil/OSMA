//! Historial local de reproduccion y eventos de escucha para el Resumen (Recap).

use std::collections::HashMap;
use std::path::PathBuf;
use std::sync::Mutex;
use std::time::{SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};

use crate::models::{RecapArtistStat, RecapSummary, RecapTrackStat, TrackItem};

const HISTORY_FILE_NAME: &str = "listening_history.json";
const EVENTS_FILE_NAME: &str = "listening_events.json";
const MAX_HISTORY_ENTRIES: usize = 200;
const MAX_EVENT_ENTRIES: usize = 2000;
const DEFAULT_TRACK_SECS: u64 = 180;
const MAX_RECAP_ITEMS: usize = 10;

#[derive(Clone, Debug, Serialize, Deserialize)]
struct ListeningEvent {
    track: TrackItem,
    played_at_secs: u64,
    listened_secs: u64,
}

/// Mantiene hasta 200 pistas recientes y hasta 2000 eventos para estadisticas locales.
pub struct HistoryStore {
    file_path: Option<PathBuf>,
    events_path: Option<PathBuf>,
    entries: Mutex<Vec<TrackItem>>,
    events: Mutex<Vec<ListeningEvent>>,
}

impl HistoryStore {
    pub fn new(cache_dir: Option<&PathBuf>) -> Self {
        let (file_path, events_path) = match cache_dir {
            Some(dir) => {
                let _ = std::fs::create_dir_all(dir);
                (Some(dir.join(HISTORY_FILE_NAME)), Some(dir.join(EVENTS_FILE_NAME)))
            }
            None => (None, None),
        };
        let initial = file_path
            .as_ref()
            .and_then(|path| std::fs::read(path).ok())
            .and_then(|bytes| serde_json::from_slice::<Vec<TrackItem>>(&bytes).ok())
            .unwrap_or_default();
        let initial_events = events_path
            .as_ref()
            .and_then(|path| std::fs::read(path).ok())
            .and_then(|bytes| serde_json::from_slice::<Vec<ListeningEvent>>(&bytes).ok())
            .unwrap_or_default();

        Self {
            file_path,
            events_path,
            entries: Mutex::new(initial),
            events: Mutex::new(initial_events),
        }
    }

    pub fn record(&self, track: TrackItem) {
        if track.video_id.trim().is_empty() {
            return;
        }
        let listened_secs = track
            .duration_seconds
            .map(u64::from)
            .filter(|secs| *secs > 0)
            .unwrap_or(DEFAULT_TRACK_SECS);
        let event = ListeningEvent {
            track: track.clone(),
            played_at_secs: current_unix_secs(),
            listened_secs,
        };
        let snapshot = {
            let Ok(mut list) = self.entries.lock() else {
                return;
            };
            list.retain(|existing| existing.video_id != track.video_id);
            list.insert(0, track);
            list.truncate(MAX_HISTORY_ENTRIES);
            list.clone()
        };
        let events_snapshot = {
            let Ok(mut ev) = self.events.lock() else {
                self.persist_atomically(&self.file_path, &snapshot);
                return;
            };
            ev.insert(0, event);
            ev.truncate(MAX_EVENT_ENTRIES);
            ev.clone()
        };
        self.persist_atomically(&self.file_path, &snapshot);
        self.persist_atomically(&self.events_path, &events_snapshot);
    }

    pub fn list(&self) -> Vec<TrackItem> {
        self.entries
            .lock()
            .map(|list| list.clone())
            .unwrap_or_default()
    }

    /// Combina pistas importadas desde un respaldo JSON sin duplicar entradas existentes.
    pub fn merge_history(&self, imported: Vec<TrackItem>) -> u32 {
        let mut added = 0u32;
        let snapshot = {
            let Ok(mut list) = self.entries.lock() else {
                return 0;
            };
            for track in imported {
                if track.video_id.trim().is_empty()
                    || list.iter().any(|existing| existing.video_id == track.video_id)
                {
                    continue;
                }
                list.push(track);
                added += 1;
            }
            list.truncate(MAX_HISTORY_ENTRIES);
            list.clone()
        };
        if added > 0 {
            self.persist_atomically(&self.file_path, &snapshot);
        }
        added
    }

    pub fn recap_summary(&self, window_days: Option<u32>) -> RecapSummary {
        let cutoff = window_days.map(|days| current_unix_secs().saturating_sub(u64::from(days) * 86_400));
        let events = self
            .events
            .lock()
            .map(|list| list.clone())
            .unwrap_or_default();

        let mut total_plays = 0u32;
        let mut total_seconds = 0u64;
        let mut track_stats: HashMap<String, RecapTrackStat> = HashMap::new();
        let mut artist_stats: HashMap<String, RecapArtistStat> = HashMap::new();

        for event in events {
            if let Some(min_ts) = cutoff
                && event.played_at_secs < min_ts
            {
                continue;
            }
            total_plays += 1;
            total_seconds += event.listened_secs;

            let entry = track_stats
                .entry(event.track.video_id.clone())
                .or_insert_with(|| RecapTrackStat {
                    track: event.track.clone(),
                    play_count: 0,
                    total_seconds: 0,
                });
            entry.play_count += 1;
            entry.total_seconds += event.listened_secs;

            let primary_artist = event.track.artists.first();
            let artist_name = primary_artist
                .map(|a| a.name.trim())
                .filter(|name| !name.is_empty())
                .unwrap_or("Artista desconocido")
                .to_owned();
            let artist_thumb = event
                .track
                .thumbnails
                .last()
                .map(|thumb| thumb.url.clone());
            let artist_entry = artist_stats
                .entry(artist_name.to_lowercase())
                .or_insert_with(|| RecapArtistStat {
                    name: artist_name,
                    browse_id: primary_artist.and_then(|a| a.browse_id.clone()),
                    thumbnail_url: artist_thumb,
                    play_count: 0,
                    total_seconds: 0,
                });
            artist_entry.play_count += 1;
            artist_entry.total_seconds += event.listened_secs;
            if artist_entry.browse_id.is_none() {
                artist_entry.browse_id = primary_artist.and_then(|a| a.browse_id.clone());
            }
        }

        let mut top_tracks: Vec<RecapTrackStat> = track_stats.into_values().collect();
        top_tracks.sort_by(|a, b| {
            b.play_count
                .cmp(&a.play_count)
                .then_with(|| b.total_seconds.cmp(&a.total_seconds))
        });
        top_tracks.truncate(MAX_RECAP_ITEMS);

        let mut top_artists: Vec<RecapArtistStat> = artist_stats.into_values().collect();
        top_artists.sort_by(|a, b| {
            b.play_count
                .cmp(&a.play_count)
                .then_with(|| b.total_seconds.cmp(&a.total_seconds))
        });
        top_artists.truncate(MAX_RECAP_ITEMS);

        RecapSummary {
            total_plays,
            total_minutes: (total_seconds + 30) / 60,
            top_tracks,
            top_artists,
        }
    }

    pub fn clear(&self) {
        if let Ok(mut list) = self.entries.lock() {
            list.clear();
        }
        if let Ok(mut ev) = self.events.lock() {
            ev.clear();
        }
        self.persist_atomically(&self.file_path, &Vec::<TrackItem>::new());
        self.persist_atomically(&self.events_path, &Vec::<ListeningEvent>::new());
    }

    fn persist_atomically<T: Serialize>(&self, path_opt: &Option<PathBuf>, payload: &T) {
        let Some(path) = path_opt else {
            return;
        };
        let Ok(encoded) = serde_json::to_vec(payload) else {
            return;
        };
        let temp_path = path.with_extension("tmp");
        if std::fs::write(&temp_path, encoded).is_ok() {
            let _ = std::fs::rename(&temp_path, path);
        }
    }
}

fn current_unix_secs() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|elapsed| elapsed.as_secs())
        .unwrap_or_default()
}
