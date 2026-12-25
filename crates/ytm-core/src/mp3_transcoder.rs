//! Codificador MP3 puro Rust (`shine-rs`) para exportar archivos `.mp3` reales desde PCM s16le.

use std::fs::File;
use std::io::{BufReader, BufWriter, Read, Write};
use std::path::Path;

use shine_rs::{
    Mp3Encoder, Mp3EncoderConfig, SUPPORTED_BITRATES, SUPPORTED_SAMPLE_RATES, StereoMode,
};

use crate::error::CoreError;
use crate::models::AudioQuality;

const READ_BUFFER_BYTES: usize = 64 * 1024;
const FALLBACK_SAMPLE_RATE: u32 = 44_100;

/// Convierte un archivo PCM interleaved signed 16-bit little-endian a MP3.
pub fn encode_pcm_s16le_file_to_mp3(
    pcm_path: &Path,
    mp3_path: &Path,
    sample_rate: u32,
    channels: u8,
    quality: AudioQuality,
) -> Result<(), CoreError> {
    let safe_channels = if channels <= 1 { 1 } else { 2 };
    let needs_resample = !SUPPORTED_SAMPLE_RATES.contains(&sample_rate);
    let target_rate = if needs_resample {
        FALLBACK_SAMPLE_RATE
    } else {
        sample_rate
    };
    let bitrate = pick_compatible_bitrate(target_rate, quality);
    let stereo_mode = if safe_channels == 1 {
        StereoMode::Mono
    } else {
        StereoMode::JointStereo
    };

    let config = Mp3EncoderConfig::new()
        .sample_rate(target_rate)
        .bitrate(bitrate)
        .channels(safe_channels)
        .stereo_mode(stereo_mode);
    let mut encoder = Mp3Encoder::new(config)
        .map_err(|error| CoreError::Parse(format!("No se pudo iniciar codificador MP3: {error}")))?;

    let input_file = File::open(pcm_path)
        .map_err(|error| CoreError::Parse(format!("No se pudo abrir PCM: {error}")))?;
    let output_file = File::create(mp3_path)
        .map_err(|error| CoreError::Parse(format!("No se pudo crear MP3: {error}")))?;
    let mut reader = BufReader::with_capacity(READ_BUFFER_BYTES, input_file);
    let mut writer = BufWriter::with_capacity(READ_BUFFER_BYTES, output_file);
    let mut byte_buf = vec![0u8; READ_BUFFER_BYTES];
    let mut carry: Vec<u8> = Vec::new();

    loop {
        let read_len = reader
            .read(&mut byte_buf)
            .map_err(|error| CoreError::Parse(format!("Error leyendo PCM: {error}")))?;
        if read_len == 0 {
            break;
        }
        carry.extend_from_slice(&byte_buf[..read_len]);
        let frame_unit = usize::from(safe_channels) * 2;
        let usable = (carry.len() / frame_unit) * frame_unit;
        if usable == 0 {
            continue;
        }

        let mut samples = Vec::with_capacity(usable / 2);
        for chunk in carry[..usable].chunks_exact(2) {
            samples.push(i16::from_le_bytes([chunk[0], chunk[1]]));
        }
        carry.drain(..usable);

        let processed = if needs_resample && sample_rate > 0 {
            resample_linear_interleaved(&samples, sample_rate, target_rate, usize::from(safe_channels))
        } else {
            samples
        };
        if processed.is_empty() {
            continue;
        }
        let encoded_frames = encoder
            .encode_interleaved(&processed)
            .map_err(|error| CoreError::Parse(format!("Error codificando MP3: {error}")))?;
        for frame in encoded_frames {
            writer
                .write_all(&frame)
                .map_err(|error| CoreError::Parse(format!("Error escribiendo MP3: {error}")))?;
        }
    }

    let tail = encoder
        .finish()
        .map_err(|error| CoreError::Parse(format!("Error cerrando MP3: {error}")))?;
    if !tail.is_empty() {
        writer
            .write_all(&tail)
            .map_err(|error| CoreError::Parse(format!("Error escribiendo cierre MP3: {error}")))?;
    }
    writer
        .flush()
        .map_err(|error| CoreError::Parse(format!("Error volcando MP3 a disco: {error}")))?;
    Ok(())
}

fn pick_compatible_bitrate(sample_rate: u32, quality: AudioQuality) -> u32 {
    let desired = match quality {
        AudioQuality::High => 192,
        AudioQuality::Normal => 128,
        AudioQuality::Low => 64,
    };
    let max_allowed = if sample_rate <= 12_000 {
        64
    } else if sample_rate <= 24_000 {
        160
    } else {
        320
    };
    let target = desired.min(max_allowed);
    SUPPORTED_BITRATES
        .iter()
        .copied()
        .filter(|&rate| rate <= max_allowed)
        .min_by_key(|&rate| rate.abs_diff(target))
        .unwrap_or(128)
}

fn resample_linear_interleaved(
    input: &[i16],
    from_rate: u32,
    to_rate: u32,
    channels: usize,
) -> Vec<i16> {
    let input_frames = input.len() / channels;
    if input_frames < 2 {
        return input.to_vec();
    }
    let ratio = f64::from(from_rate) / f64::from(to_rate);
    let out_frames = ((input_frames as f64) / ratio).round().max(1.0) as usize;
    let mut output = Vec::with_capacity(out_frames * channels);

    for out_idx in 0..out_frames {
        let src_pos = (out_idx as f64) * ratio;
        let left_idx = (src_pos.floor() as usize).min(input_frames - 1);
        let right_idx = (left_idx + 1).min(input_frames - 1);
        let frac = src_pos - (left_idx as f64);
        for ch in 0..channels {
            let a = f64::from(input[left_idx * channels + ch]);
            let b = f64::from(input[right_idx * channels + ch]);
            output.push((a + (b - a) * frac).round().clamp(-32768.0, 32767.0) as i16);
        }
    }
    output
}
