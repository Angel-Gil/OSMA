//! Biblioteca 100% local (Favoritos y Playlists) que funciona sin cuenta de Google.

use std::path::{Path, PathBuf};
use std::sync::Mutex;
use std::time::{SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};

use crate::models::TrackItem;

const LIBRARY_FILE_NAME: &str = "local_library.json";
const MAX_PLAYLIST_TITLE_CHARS: usize = 80;

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct LocalPlaylist {
    pub id: String,
    pub title: String,
    pub tracks: Vec<TrackItem>,
    pub created_at_secs: u64,
}

#[derive(Clone, Debug, Default, Serialize, Deserialize)]
struct LibrarySnapshot {
    likes: Vec<TrackItem>,
    playlists: Vec<LocalPlaylist>,
}

/// Persiste Me gusta y playlists en un unico JSON con escritura atomica.
pub struct LocalLibraryStore {
    file_path: Option<PathBuf>,
    snapshot: Mutex<LibrarySnapshot>,
}

impl LocalLibraryStore {
    pub fn new(cache_dir: Option<&PathBuf>) -> Self {
        let file_path = cache_dir.map(|dir| {
            let _ = std::fs::create_dir_all(dir);
            dir.join(LIBRARY_FILE_NAME)
        });
        let initial = file_path
            .as_deref()
            .and_then(load_snapshot)
            .unwrap_or_default();
        Self {
            file_path,
            snapshot: Mutex::new(initial),
        }
    }

    /// Alterna el Me gusta local; devuelve `true` si la pista quedo marcada.
    pub fn toggle_like(&self, track: TrackItem) -> bool {
        if track.video_id.trim().is_empty() {
            return false;
        }
        self.mutate(|data| {
            let before = data.likes.len();
            data.likes.retain(|item| item.video_id != track.video_id);
            let was_liked = data.likes.len() != before;
            if !was_liked {
                data.likes.insert(0, track);
            }
            !was_liked
        })
        .unwrap_or(false)
    }

    pub fn likes(&self) -> Vec<TrackItem> {
        self.read(|data| data.likes.clone()).unwrap_or_default()
    }

    pub fn playlists(&self) -> Vec<LocalPlaylist> {
        self.read(|data| data.playlists.clone()).unwrap_or_default()
    }

    pub fn get_playlist(&self, playlist_id: &str) -> Option<LocalPlaylist> {
        self.read(|data| data.playlists.iter().find(|p| p.id == playlist_id).cloned())
            .flatten()
    }

    /// Crea una playlist con titulo saneado; `None` si el titulo queda vacio.
    pub fn create_playlist(&self, title: &str) -> Option<LocalPlaylist> {
        let clean_title: String = title.trim().chars().take(MAX_PLAYLIST_TITLE_CHARS).collect();
        if clean_title.is_empty() {
            return None;
        }
        let created_at_secs = now_secs();
        let playlist = LocalPlaylist {
            id: format!("local_{}", now_nanos()),
            title: clean_title,
            tracks: Vec::new(),
            created_at_secs,
        };
        let stored = playlist.clone();
        self.mutate(move |data| data.playlists.insert(0, stored))?;
        Some(playlist)
    }

    pub fn rename_playlist(&self, playlist_id: &str, title: &str) -> bool {
        let clean_title: String = title.trim().chars().take(MAX_PLAYLIST_TITLE_CHARS).collect();
        if clean_title.is_empty() {
            return false;
        }
        self.mutate(|data| match find_playlist(data, playlist_id) {
            Some(playlist) => {
                playlist.title = clean_title;
                true
            }
            None => false,
        })
        .unwrap_or(false)
    }

    pub fn delete_playlist(&self, playlist_id: &str) -> bool {
        self.mutate(|data| {
            let before = data.playlists.len();
            data.playlists.retain(|item| item.id != playlist_id);
            before != data.playlists.len()
        })
        .unwrap_or(false)
    }

    /// Agrega la pista al final; devuelve `false` si ya existia o la playlist no existe.
    pub fn add_track(&self, playlist_id: &str, track: TrackItem) -> bool {
        self.mutate(|data| match find_playlist(data, playlist_id) {
            Some(playlist) if !playlist.tracks.iter().any(|t| t.video_id == track.video_id) => {
                playlist.tracks.push(track);
                true
            }
            _ => false,
        })
        .unwrap_or(false)
    }

    pub fn remove_track(&self, playlist_id: &str, video_id: &str) -> bool {
        self.mutate(|data| match find_playlist(data, playlist_id) {
            Some(playlist) => {
                let before = playlist.tracks.len();
                playlist.tracks.retain(|item| item.video_id != video_id);
                before != playlist.tracks.len()
            }
            None => false,
        })
        .unwrap_or(false)
    }

    /// Devuelve copia de favoritos y playlists para exportacion de respaldo JSON.
    pub fn export_snapshot(&self) -> (Vec<TrackItem>, Vec<LocalPlaylist>) {
        self.read(|data| (data.likes.clone(), data.playlists.clone()))
            .unwrap_or_default()
    }

    /// Fusiona favoritos y playlists sin duplicar por `video_id` ni por titulo de lista.
    pub fn import_snapshot(&self, likes: Vec<TrackItem>, playlists: Vec<LocalPlaylist>) -> (u32, u32) {
        self.mutate(|data| {
            let mut likes_added = 0u32;
            for track in likes {
                if !track.video_id.trim().is_empty()
                    && !data.likes.iter().any(|existing| existing.video_id == track.video_id)
                {
                    data.likes.push(track);
                    likes_added += 1;
                }
            }
            let mut playlists_added = 0u32;
            for imported in playlists {
                let clean_title: String = imported.title.trim().chars().take(MAX_PLAYLIST_TITLE_CHARS).collect();
                if clean_title.is_empty() {
                    continue;
                }
                let already_exists = data
                    .playlists
                    .iter()
                    .any(|p| p.id == imported.id || p.title.eq_ignore_ascii_case(&clean_title));
                if already_exists {
                    continue;
                }
                let new_id = if imported.id.trim().is_empty() {
                    format!("local_{}", now_nanos())
                } else {
                    imported.id
                };
                data.playlists.push(LocalPlaylist {
                    id: new_id,
                    title: clean_title,
                    tracks: imported.tracks,
                    created_at_secs: imported.created_at_secs,
                });
                playlists_added += 1;
            }
            (likes_added, playlists_added)
        })
        .unwrap_or((0, 0))
    }

    fn read<T>(&self, reader: impl FnOnce(&LibrarySnapshot) -> T) -> Option<T> {
        self.snapshot.lock().ok().map(|data| reader(&data))
    }

    fn mutate<T>(&self, mutator: impl FnOnce(&mut LibrarySnapshot) -> T) -> Option<T> {
        let (result, copy) = {
            let mut data = self.snapshot.lock().ok()?;
            let result = mutator(&mut data);
            (result, data.clone())
        };
        self.persist_atomically(&copy);
        Some(result)
    }

    fn persist_atomically(&self, data: &LibrarySnapshot) {
        let Some(path) = &self.file_path else {
            return;
        };
        let Ok(encoded) = serde_json::to_vec(data) else {
            log::warn!("No se pudo serializar la biblioteca local");
            return;
        };
        let temp_path = path.with_extension("tmp");
        if let Err(error) = std::fs::write(&temp_path, encoded).and_then(|_| std::fs::rename(&temp_path, path)) {
            log::warn!("No se pudo guardar la biblioteca local: {error}");
        }
    }
}

fn find_playlist<'a>(data: &'a mut LibrarySnapshot, playlist_id: &str) -> Option<&'a mut LocalPlaylist> {
    data.playlists.iter_mut().find(|item| item.id == playlist_id)
}

fn load_snapshot(path: &Path) -> Option<LibrarySnapshot> {
    let bytes = std::fs::read(path).ok()?;
    serde_json::from_slice(&bytes).ok()
}

fn now_nanos() -> u128 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|elapsed| elapsed.as_nanos())
        .unwrap_or_default()
}

fn now_secs() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|elapsed| elapsed.as_secs())
        .unwrap_or_default()
}
