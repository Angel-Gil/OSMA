//! Escritura de etiquetas enriquecidas y portada en `.m4a` (MP4 Ilst) y `.opus` (Vorbis).

use std::path::Path;

use lofty::config::WriteOptions;
use lofty::file::{AudioFile, TaggedFileExt};
use lofty::picture::{MimeType, Picture, PictureType};
use lofty::probe::Probe;
use lofty::tag::{Accessor, ItemKey, ItemValue, Tag, TagItem};

use crate::error::CoreError;
use crate::metadata::EnrichedTrackMetadata;

/// Escribe todas las etiquetas disponibles y la portada frontal en `path`.
pub fn write_tags_to_file(path: &Path, meta: &EnrichedTrackMetadata) -> Result<(), CoreError> {
    let mut tagged_file = Probe::open(path)
        .map_err(|error| CoreError::Parse(format!("No se pudo abrir audio: {error}")))?
        .guess_file_type()
        .map_err(|error| CoreError::Parse(format!("Tipo de audio desconocido: {error}")))?
        .read()
        .map_err(|error| CoreError::Parse(format!("No se pudieron leer tags: {error}")))?;

    let tag_type = tagged_file.primary_tag_type();
    if tagged_file.tag(tag_type).is_none() {
        tagged_file.insert_tag(Tag::new(tag_type));
    }
    let tag = tagged_file
        .tag_mut(tag_type)
        .ok_or_else(|| CoreError::Parse("No se pudo crear el contenedor de etiquetas".to_owned()))?;

    apply_core_fields(tag, meta);
    apply_extended_fields(tag, meta);
    apply_cover_art(tag, meta.cover_bytes.as_deref());

    tagged_file
        .save_to_path(path, WriteOptions::default())
        .map_err(|error| CoreError::Parse(format!("No se pudieron guardar tags: {error}")))
}

fn apply_core_fields(tag: &mut Tag, meta: &EnrichedTrackMetadata) {
    if !meta.title.trim().is_empty() {
        tag.set_title(meta.title.clone());
    }
    if !meta.artists.is_empty() {
        tag.set_artist(meta.artists.join(", "));
    }
    if let Some(album_artist) = meta.album_artist.as_deref().filter(|s| !s.trim().is_empty()) {
        tag.insert(TagItem::new(
            ItemKey::AlbumArtist,
            ItemValue::Text(album_artist.to_owned()),
        ));
    }
    if let Some(album) = meta.album.as_deref().filter(|s| !s.trim().is_empty()) {
        tag.set_album(album.to_owned());
    }
    if let Some(genre) = meta.genre.as_deref().filter(|s| !s.trim().is_empty()) {
        tag.set_genre(genre.to_owned());
    }
    if let Some(track) = meta.track_number {
        tag.set_track(track);
    }
    if let Some(total) = meta.total_tracks {
        tag.set_track_total(total);
    }
    if let Some(disc) = meta.disc_number {
        tag.set_disk(disc);
    }
    if let Some(total) = meta.total_discs {
        tag.set_disk_total(total);
    }
    if let Some(year) = meta.year {
        tag.insert(TagItem::new(
            ItemKey::Year,
            ItemValue::Text(year.to_string()),
        ));
    }
}

fn apply_extended_fields(tag: &mut Tag, meta: &EnrichedTrackMetadata) {
    if let Some(date) = meta.release_date.as_deref().filter(|s| !s.trim().is_empty()) {
        tag.insert(TagItem::new(
            ItemKey::RecordingDate,
            ItemValue::Text(date.to_owned()),
        ));
    }
    if let Some(isrc) = meta.isrc.as_deref().filter(|s| !s.trim().is_empty()) {
        tag.insert(TagItem::new(
            ItemKey::Isrc,
            ItemValue::Text(isrc.to_owned()),
        ));
    }
    if let Some(bpm) = meta.bpm {
        tag.insert(TagItem::new(
            ItemKey::IntegerBpm,
            ItemValue::Text(bpm.to_string()),
        ));
        tag.insert(TagItem::new(
            ItemKey::Bpm,
            ItemValue::Text(bpm.to_string()),
        ));
    }
    if let Some(copyright) = meta.copyright.as_deref().filter(|s| !s.trim().is_empty()) {
        tag.insert(TagItem::new(
            ItemKey::CopyrightMessage,
            ItemValue::Text(copyright.to_owned()),
        ));
    }
    if let Some(lyrics) = meta.lyrics.as_deref().filter(|s| !s.trim().is_empty()) {
        tag.insert(TagItem::new(
            ItemKey::Lyrics,
            ItemValue::Text(lyrics.to_owned()),
        ));
    }
}

fn apply_cover_art(tag: &mut Tag, cover_bytes: Option<&[u8]>) {
    let Some(bytes) = cover_bytes.filter(|slice| slice.len() > 16) else {
        return;
    };
    let mime = if bytes.starts_with(&[0x89, b'P', b'N', b'G']) {
        MimeType::Png
    } else {
        MimeType::Jpeg
    };
    tag.remove_picture_type(PictureType::CoverFront);
    let picture = Picture::unchecked(bytes.to_vec())
        .pic_type(PictureType::CoverFront)
        .mime_type(mime)
        .build();
    tag.push_picture(picture);
}
