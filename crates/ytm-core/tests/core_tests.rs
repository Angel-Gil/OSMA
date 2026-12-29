//! Pruebas unitarias y de integracion real para `ytm-core`.

use base64::Engine;
use serde_json::json;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpListener;
use ytm_core::auth::AuthSession;
use ytm_core::constants::VISIONOS_PROFILE;
use ytm_core::error::CoreError;
use ytm_core::history::HistoryStore;
use ytm_core::local_library::LocalLibraryStore;
use ytm_core::lyrics_parsers::{clean_song_title, parse_lrc_lyrics, parse_ttml_lyrics};
use ytm_core::metadata::{EnrichedTrackMetadata, build_download_file_stem, split_title_and_features};
use ytm_core::models::{
    AudioQuality, ContentLocale, LyricsSyncMode, ResolvedStream, StreamSourceKind, TrackItem,
};
use ytm_core::tagger::write_tags_to_file;
use ytm_core::parsers::common::parse_duration_label;
use ytm_core::parsers::search::parse_search_results;
use ytm_core::player_clients::{
    extract_hls_audio_playlist, is_original_audio_track, pick_hls_audio_uri,
    select_original_audio_format,
};
use ytm_core::stream_resolver::{
    ProbeOutcome, StreamResolver, append_range_param, probe_past_one_mib,
};
use ytm_core::YtmEngine;

#[test]
fn append_range_param_handles_query_ampersand_and_fragment() {
    assert_eq!(
        append_range_param("https://rr1.googlevideo.com/videoplayback", 0, 100),
        "https://rr1.googlevideo.com/videoplayback?range=0-100"
    );
    assert_eq!(
        append_range_param("https://rr1.googlevideo.com/videoplayback?itag=251", 1048576, 1048579),
        "https://rr1.googlevideo.com/videoplayback?itag=251&range=1048576-1048579"
    );
    assert_eq!(
        append_range_param("https://rr1.googlevideo.com/videoplayback?itag=140#frag", 10, 20),
        "https://rr1.googlevideo.com/videoplayback?itag=140&range=10-20#frag"
    );
}

#[test]
fn original_audio_track_skips_dubbed_entries() {
    let dubbed_xtags = base64::engine::general_purpose::URL_SAFE_NO_PAD
        .encode(b"\x0a\x05acont\x12\x06dubbed");
    let original_xtags = base64::engine::general_purpose::URL_SAFE_NO_PAD
        .encode(b"\x0a\x05acont\x12\x08original");

    assert!(!is_original_audio_track(&dubbed_xtags));
    assert!(is_original_audio_track(&original_xtags));

    let formats = vec![
        json!({ "itag": 140, "xtags": dubbed_xtags, "url": "https://dubbed.example" }),
        json!({ "itag": 140, "xtags": original_xtags, "url": "https://original.example" }),
    ];
    let picked = select_original_audio_format(&formats, 140).expect("debe elegir formato");
    assert_eq!(picked["url"].as_str(), Some("https://original.example"));
}

#[test]
fn pick_hls_audio_uri_prefers_original_track_id_in_group_234() {
    let master = "\
#EXTM3U
#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"233\",NAME=\"Low\",URI=\"https://cdn/233.m3u8\"
#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"234\",NAME=\"Arabic\",YT-EXT-AUDIO-CONTENT-ID=\"ar.1\",URI=\"https://cdn/234_ar.m3u8\"
#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"234\",NAME=\"Original\",DEFAULT=YES,YT-EXT-AUDIO-CONTENT-ID=\"en.0\",URI=\"https://cdn/234_en.m3u8\"
";
    assert_eq!(
        pick_hls_audio_uri(master, "234", Some("en.0")).as_deref(),
        Some("https://cdn/234_en.m3u8")
    );
    assert_eq!(
        pick_hls_audio_uri(master, "234", None).as_deref(),
        Some("https://cdn/234_en.m3u8")
    );
}

#[test]
fn duration_label_parses_mm_ss_and_hh_mm_ss() {
    assert_eq!(parse_duration_label("3:45"), Some(225));
    assert_eq!(parse_duration_label("1:02:10"), Some(3730));
    assert_eq!(parse_duration_label("0:00"), None);
    assert_eq!(parse_duration_label("Song"), None);
}

#[test]
fn resolver_state_machine_promotes_hls_on_visionos_refusal() {
    let resolver = StreamResolver::new();
    assert!(!resolver.is_visionos_file_cutoff());

    resolver.report_stream_refused("abc123", StreamSourceKind::VisionOsProgressive);
    assert!(resolver.is_visionos_file_cutoff());
    assert!(resolver.is_refused("abc123", StreamSourceKind::VisionOsProgressive));
    assert!(!resolver.is_refused("abc123", StreamSourceKind::VisionOsHls));

    resolver.reset_network_state();
    assert!(!resolver.is_visionos_file_cutoff());
}

#[tokio::test]
async fn http_403_at_one_mib_promotes_hls_234_stream() {
    let listener = TcpListener::bind("127.0.0.1:0")
        .await
        .expect("debe abrir puerto local");
    let addr = listener.local_addr().expect("direccion local valida");
    let base_url = format!("http://{addr}");

    let server_base = base_url.clone();
    let server = tokio::spawn(async move {
        for _ in 0..3 {
            let Ok((mut socket, _)) = listener.accept().await else {
                break;
            };
            let mut buffer = [0u8; 2048];
            let read_len = socket.read(&mut buffer).await.unwrap_or(0);
            let request = String::from_utf8_lossy(&buffer[..read_len]);
            let first_line = request.lines().next().unwrap_or_default();

            let (status, content_type, body) = if first_line.contains("range=1048576-1048579") {
                ("403 Forbidden", "text/plain", "cutoff at 1 MiB".to_owned())
            } else if first_line.contains("/master.m3u8") {
                let master = format!(
                    "#EXTM3U\n\
                     #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"234\",DEFAULT=YES,URI=\"{server_base}/audio234.m3u8\"\n"
                );
                ("200 OK", "application/vnd.apple.mpegurl", master)
            } else if first_line.contains("/audio234.m3u8") {
                let media = format!(
                    "#EXTM3U\n#EXTINF:6.0,\n{server_base}/seg0.aac\n#EXT-X-ENDLIST\n"
                );
                ("200 OK", "application/vnd.apple.mpegurl", media)
            } else {
                ("404 Not Found", "text/plain", "not found".to_owned())
            };

            let response = format!(
                "HTTP/1.1 {status}\r\nContent-Type: {content_type}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
                body.len()
            );
            let _ = socket.write_all(response.as_bytes()).await;
        }
    });

    let http = reqwest::Client::builder()
        .no_proxy()
        .build()
        .expect("cliente http local");

    let progressive = ResolvedStream {
        video_id: "mock123".to_owned(),
        url: format!("{base_url}/videoplayback?itag=251"),
        user_agent: VISIONOS_PROFILE.user_agent.to_owned(),
        is_hls: false,
        source_kind: StreamSourceKind::VisionOsProgressive,
        mime_type: "audio/webm; codecs=\"opus\"".to_owned(),
        itag: 251,
        bitrate_bps: Some(128_000),
        content_length: Some(3_500_000),
        duration_ms: 180_000,
        loudness_db: None,
    };

    assert_eq!(
        probe_past_one_mib(&http, &progressive).await,
        ProbeOutcome::RefusedAtOneMib
    );

    let player_json = json!({
        "streamingData": {
            "hlsManifestUrl": format!("{base_url}/master.m3u8"),
            "adaptiveFormats": []
        }
    });
    let hls = extract_hls_audio_playlist(
        &http,
        &player_json,
        "mock123",
        &VISIONOS_PROFILE,
        StreamSourceKind::VisionOsHls,
        AudioQuality::High,
    )
    .await
    .expect("debe extraer playlist HLS itag 234");

    assert!(hls.is_hls);
    assert_eq!(hls.itag, 234);
    assert_eq!(hls.url, format!("{base_url}/audio234.m3u8"));
    let _ = server.await;
}

#[test]
fn search_parser_extracts_item_section_renderer_and_artist_card() {
    let payload = json!({
        "contents": {
            "tabbedSearchResultsRenderer": {
                "tabs": [{
                    "tabRenderer": {
                        "content": {
                            "sectionListRenderer": {
                                "contents": [
                                    {
                                        "musicCardShelfRenderer": {
                                            "title": {
                                                "runs": [{
                                                    "text": "Bad Bunny",
                                                    "navigationEndpoint": {
                                                        "browseEndpoint": { "browseId": "UCiY3z8HAGD6BlSNKVn2kSvQ" }
                                                    }
                                                }]
                                            },
                                            "subtitle": { "runs": [{ "text": "Artista" }] }
                                        }
                                    },
                                    {
                                        "itemSectionRenderer": {
                                            "contents": [{
                                                "musicResponsiveListItemRenderer": {
                                                    "playlistItemData": { "videoId": "song123" },
                                                    "flexColumns": [
                                                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Tití Me Preguntó" }] } } },
                                                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Bad Bunny" }, { "text": " · " }, { "text": "4:03" }] } } }
                                                    ]
                                                }
                                            }]
                                        }
                                    }
                                ]
                            }
                        }
                    }
                }]
            }
        }
    });

    let results = parse_search_results(&payload);
    assert_eq!(results.collections.len(), 1);
    assert_eq!(results.collections[0].browse_id, "UCiY3z8HAGD6BlSNKVn2kSvQ");
    assert_eq!(results.tracks.len(), 1);
    assert_eq!(results.tracks[0].video_id, "song123");
}

#[test]
fn auth_session_generates_sapisidhash_header() {
    let session = AuthSession::from_cookie_header("SID=x; SAPISID=secret123; __Secure-1PAPISID=p1");
    assert!(session.is_authenticated());
    let header = session
        .build_authorization_header("https://music.youtube.com", 1_700_000_000)
        .expect("debe construir header Authorization");
    assert!(header.contains("SAPISIDHASH 1700000000_"));
    assert!(header.contains("SAPISID1PHASH 1700000000_"));
    assert!(!header.contains("secret123"));
}

#[test]
fn history_store_deduplicates_and_keeps_latest_first() {
    let temp_dir = std::env::temp_dir().join("osma_history_test");
    let store = HistoryStore::new(Some(&temp_dir));
    store.clear();

    let make_track = |id: &str| TrackItem {
        video_id: id.to_owned(),
        title: format!("Track {id}"),
        artists: Vec::new(),
        album: None,
        duration_seconds: Some(180),
        thumbnails: Vec::new(),
        is_explicit: false,
        is_topic_audio: false,
    };

    store.record(make_track("a"));
    store.record(make_track("b"));
    store.record(make_track("a"));
    let items = store.list();
    assert_eq!(items.len(), 2);
    assert_eq!(items[0].video_id, "a");
    assert_eq!(items[1].video_id, "b");

    store.clear();
    let _ = std::fs::remove_dir_all(&temp_dir);
}

#[test]
fn local_library_persists_likes_and_playlists() {
    let temp_dir = std::env::temp_dir().join("osma_local_library_test");
    let _ = std::fs::remove_dir_all(&temp_dir);
    let make_track = |id: &str| TrackItem {
        video_id: id.to_owned(),
        title: format!("Song {id}"),
        artists: Vec::new(),
        album: None,
        duration_seconds: Some(200),
        thumbnails: Vec::new(),
        is_explicit: false,
        is_topic_audio: false,
    };

    let store = LocalLibraryStore::new(Some(&temp_dir));
    assert!(store.toggle_like(make_track("v1")));
    assert_eq!(store.likes().len(), 1);
    let created = store.create_playlist("  Favoritas mamá  ").expect("playlist creada");
    assert_eq!(created.title, "Favoritas mamá");
    assert!(store.add_track(&created.id, make_track("v1")));
    assert!(!store.add_track(&created.id, make_track("v1")));

    // Recarga desde disco para confirmar persistencia atomica.
    let reloaded = LocalLibraryStore::new(Some(&temp_dir));
    assert_eq!(reloaded.likes().len(), 1);
    let loaded_playlist = reloaded.get_playlist(&created.id).expect("playlist persistida");
    assert_eq!(loaded_playlist.tracks.len(), 1);
    assert!(reloaded.remove_track(&created.id, "v1"));
    assert!(reloaded.get_playlist(&created.id).unwrap().tracks.is_empty());
    assert!(reloaded.delete_playlist(&created.id));
    assert!(reloaded.playlists().is_empty());
    assert!(!reloaded.toggle_like(make_track("v1")));
    let _ = std::fs::remove_dir_all(&temp_dir);
}

#[test]
fn download_filename_and_lofty_opus_tagging_work() {
    use lofty::file::TaggedFileExt;
    use lofty::tag::{Accessor, ItemKey};

    let (title, feats) = split_title_and_features("Despacito (feat. Daddy Yankee) (Official Video)");
    assert_eq!(title, "Despacito");
    assert_eq!(feats, vec!["Daddy Yankee"]);

    let stem = build_download_file_stem(
        "Mi Canción: Live? (Official Audio)",
        &["Artista Principal".to_owned(), "Colab 1".to_owned(), "Colab 2".to_owned()],
    );
    assert_eq!(stem, "Mi Canción Live - Artista Principal, Colab 1, Colab 2");

    // Construye un contenedor Ogg Opus minimo valido (OpusHead + OpusTags) para probar lofty.
    let mut ogg = Vec::new();
    let opus_head: [u8; 19] = [
        b'O', b'p', b'u', b's', b'H', b'e', b'a', b'd', 1, 2, 0x38, 0x01, 0x80, 0xbb, 0, 0, 0, 0, 0,
    ];
    let mut opus_tags = b"OpusTags".to_vec();
    opus_tags.extend_from_slice(&4u32.to_le_bytes());
    opus_tags.extend_from_slice(b"osma");
    opus_tags.extend_from_slice(&0u32.to_le_bytes());
    push_ogg_page(&mut ogg, 0x02, 0, 1, 0, &opus_head);
    push_ogg_page(&mut ogg, 0x04, 0, 1, 1, &opus_tags);

    let temp_path = std::env::temp_dir().join("osma_lofty_test.opus");
    std::fs::write(&temp_path, &ogg).expect("escribir opus de prueba");

    let meta = EnrichedTrackMetadata {
        title: "Despacito".to_owned(),
        artists: vec!["Luis Fonsi".to_owned(), "Daddy Yankee".to_owned()],
        album: Some("VIDA".to_owned()),
        album_artist: Some("Luis Fonsi".to_owned()),
        track_number: Some(9),
        total_tracks: Some(15),
        disc_number: Some(1),
        total_discs: Some(1),
        release_date: Some("2017-01-12".to_owned()),
        year: Some(2017),
        genre: Some("Pop Latino".to_owned()),
        isrc: Some("USUM71607007".to_owned()),
        bpm: Some(89),
        copyright: Some("UMG".to_owned()),
        lyrics: Some("Sí, sabes que ya llevo un rato mirándote".to_owned()),
        cover_bytes: Some(vec![0xFF, 0xD8, 0xFF, 0xE0, 0, 16, b'J', b'F', b'I', b'F', 0, 1, 1, 0, 0, 1, 0, 1, 0, 0]),
    };

    write_tags_to_file(&temp_path, &meta).expect("lofty debe etiquetar opus");
    let read_back = lofty::read_from_path(&temp_path).expect("re-leer opus etiquetado");
    let tag = read_back.primary_tag().expect("tag presente");
    assert_eq!(tag.title().as_deref(), Some("Despacito"));
    assert_eq!(tag.artist().as_deref(), Some("Luis Fonsi, Daddy Yankee"));
    assert_eq!(tag.album().as_deref(), Some("VIDA"));
    assert_eq!(tag.genre().as_deref(), Some("Pop Latino"));
    assert_eq!(tag.get_string(ItemKey::Isrc), Some("USUM71607007"));
    assert_eq!(tag.pictures().len(), 1);
    let _ = std::fs::remove_file(&temp_path);
}

#[test]
fn shine_mp3_encoding_and_id3_tagging_work() {
    use lofty::file::TaggedFileExt;
    use lofty::tag::Accessor;
    use ytm_core::mp3_transcoder::encode_pcm_s16le_file_to_mp3;

    let pcm_path = std::env::temp_dir().join("osma_shine_test.pcm");
    let mp3_path = std::env::temp_dir().join("osma_shine_test.mp3");
    let sample_rate = 44_100u32;
    let mut pcm_bytes = Vec::with_capacity((sample_rate as usize) * 4);
    for idx in 0..sample_rate {
        let angle = 2.0 * std::f32::consts::PI * 440.0 * (idx as f32) / (sample_rate as f32);
        let sample = (angle.sin() * 12_000.0) as i16;
        pcm_bytes.extend_from_slice(&sample.to_le_bytes());
        pcm_bytes.extend_from_slice(&sample.to_le_bytes());
    }
    std::fs::write(&pcm_path, &pcm_bytes).expect("escribir pcm");

    encode_pcm_s16le_file_to_mp3(&pcm_path, &mp3_path, sample_rate, 2, AudioQuality::Normal)
        .expect("shine-rs debe codificar mp3");
    assert!(std::fs::metadata(&mp3_path).expect("mp3 creado").len() > 2_000);

    let meta = EnrichedTrackMetadata {
        title: "Tono Prueba".to_owned(),
        artists: vec!["Artista".to_owned(), "Invitado".to_owned()],
        album: Some("Álbum Test".to_owned()),
        genre: Some("Electronic".to_owned()),
        year: Some(2026),
        cover_bytes: Some(vec![0xFF, 0xD8, 0xFF, 0xE0, 0, 16, b'J', b'F', b'I', b'F', 0, 1, 1, 0, 0, 1, 0, 1, 0, 0]),
        ..Default::default()
    };
    write_tags_to_file(&mp3_path, &meta).expect("lofty debe escribir ID3v2 en mp3");
    let parsed = lofty::read_from_path(&mp3_path).expect("re-leer mp3");
    let tag = parsed.primary_tag().expect("ID3v2 presente");
    assert_eq!(tag.title().as_deref(), Some("Tono Prueba"));
    assert_eq!(tag.artist().as_deref(), Some("Artista, Invitado"));
    assert_eq!(tag.pictures().len(), 1);
    let _ = std::fs::remove_file(&pcm_path);
    let _ = std::fs::remove_file(&mp3_path);
}

fn push_ogg_page(out: &mut Vec<u8>, header_type: u8, granule: u64, serial: u32, seq: u32, payload: &[u8]) {
    let start = out.len();
    out.extend_from_slice(b"OggS");
    out.push(0);
    out.push(header_type);
    out.extend_from_slice(&granule.to_le_bytes());
    out.extend_from_slice(&serial.to_le_bytes());
    out.extend_from_slice(&seq.to_le_bytes());
    out.extend_from_slice(&0u32.to_le_bytes());
    out.push(1);
    out.push(payload.len() as u8);
    out.extend_from_slice(payload);
    let mut crc = 0u32;
    for &byte in &out[start..] {
        crc ^= u32::from(byte) << 24;
        for _ in 0..8 {
            crc = if (crc & 0x8000_0000) != 0 { (crc << 1) ^ 0x04C1_1DB7 } else { crc << 1 };
        }
    }
    out[start + 22..start + 26].copy_from_slice(&crc.to_le_bytes());
}

#[test]
fn lyrics_parsers_handle_clean_title_rich_lrc_and_ttml() {
    assert_eq!(
        clean_song_title("Get Lucky (Official Audio) [Visualizer]"),
        "Get Lucky"
    );

    let rich_lrc = "[00:10.00]<00:10.00>Hello <00:10.50>world\n[00:12.00]<00:12.00>Again";
    let (mode, lines) = parse_lrc_lyrics(rich_lrc, 20_000);
    assert_eq!(mode, LyricsSyncMode::Word);
    assert!(lines.iter().any(|line| line.is_instrumental));
    let first_sung = lines.iter().find(|line| !line.is_instrumental).unwrap();
    assert_eq!(first_sung.words.len(), 2);
    assert_eq!(first_sung.words[0].text, "Hello");

    let ttml = r#"
        <tt><body><div>
          <p begin="00:01.000" end="00:03.000">
            <span begin="00:01.000" end="00:01.800">Hola</span>
            <span begin="00:01.800" end="00:02.900">mundo</span>
          </p>
        </div></body></tt>
    "#;
    let (ttml_mode, ttml_lines) = parse_ttml_lyrics(ttml, 10_000).expect("TTML valido");
    assert_eq!(ttml_mode, LyricsSyncMode::Word);
    assert_eq!(ttml_lines[0].text, "Hola mundo");
    assert_eq!(ttml_lines[0].words.len(), 2);

    let syllable_ttml = r#"
        <tt><body><div>
          <p begin="00:01.000" end="00:02.500"><span begin="00:01.000" end="00:01.500">Ho</span><span begin="00:01.500" end="00:02.000">la</span></p>
        </div></body></tt>
    "#;
    let (syl_mode, syl_lines) = parse_ttml_lyrics(syllable_ttml, 10_000).expect("TTML silaba");
    assert_eq!(syl_mode, LyricsSyncMode::Syllable);
    assert_eq!(syl_lines[0].text, "Hola");
}

#[test]
fn lyrics_priority_matches_enabled_providers_without_netease() {
    use ytm_core::lyrics::{
        LyricsProviderId, decode_qq_html_entities, pick_best_ranked, provider_priority_rank,
    };
    use ytm_core::lyrics_parsers::clean_original_song_title;
    use ytm_core::models::TrackLyrics;

    assert_eq!(clean_original_song_title("Song Name (Remix) [Live]"), "Song Name");
    assert_eq!(clean_original_song_title("Track - Live at Arena"), "Track");
    assert_eq!(
        decode_qq_html_entities("I&apos;m&#32;here&#58; &quot;ok&quot; &amp; ready"),
        "I'm here: \"ok\" & ready"
    );

    let r_qq_syl = provider_priority_rank(LyricsProviderId::QqMusicPortato, LyricsSyncMode::Syllable).unwrap();
    let r_qq_word = provider_priority_rank(LyricsProviderId::QqMusicPortato, LyricsSyncMode::Word).unwrap();
    let r_qq_line = provider_priority_rank(LyricsProviderId::QqMusicPortato, LyricsSyncMode::Line).unwrap();
    let r_better_syl = provider_priority_rank(LyricsProviderId::BetterLyrics, LyricsSyncMode::Syllable).unwrap();
    let r_better_word = provider_priority_rank(LyricsProviderId::BetterLyrics, LyricsSyncMode::Word).unwrap();
    let r_better_line = provider_priority_rank(LyricsProviderId::BetterLyrics, LyricsSyncMode::Line).unwrap();
    let r_bini_syl = provider_priority_rank(LyricsProviderId::BiniLyrics, LyricsSyncMode::Syllable).unwrap();
    let r_bini_word = provider_priority_rank(LyricsProviderId::BiniLyrics, LyricsSyncMode::Word).unwrap();
    let r_bini_line = provider_priority_rank(LyricsProviderId::BiniLyrics, LyricsSyncMode::Line).unwrap();
    let r_lrc_line = provider_priority_rank(LyricsProviderId::LrcLib, LyricsSyncMode::Line).unwrap();
    let r_orig_line = provider_priority_rank(LyricsProviderId::OriginalSynced, LyricsSyncMode::Line).unwrap();
    let r_lrc_plain = provider_priority_rank(LyricsProviderId::LrcLib, LyricsSyncMode::Plain).unwrap();
    let r_yt_plain = provider_priority_rank(LyricsProviderId::YouTubeMusic, LyricsSyncMode::Plain).unwrap();

    assert!(r_qq_syl < r_qq_word);
    assert!(r_qq_word < r_qq_line);
    assert!(r_qq_line < r_better_syl);
    assert!(r_better_syl < r_better_word);
    assert!(r_better_word < r_better_line);
    assert!(r_better_line < r_bini_syl);
    assert!(r_bini_syl < r_bini_word);
    assert!(r_bini_word < r_bini_line);
    assert!(r_bini_line < r_lrc_line);
    assert!(r_lrc_line < r_orig_line);
    assert!(r_orig_line < r_lrc_plain);
    assert!(r_lrc_plain < r_yt_plain);

    assert!(provider_priority_rank(LyricsProviderId::Unison, LyricsSyncMode::Syllable).is_none());
    assert!(provider_priority_rank(LyricsProviderId::Unison, LyricsSyncMode::Word).is_none());
    assert!(provider_priority_rank(LyricsProviderId::Unison, LyricsSyncMode::Line).is_none());
    assert!(provider_priority_rank(LyricsProviderId::Unison, LyricsSyncMode::Plain).is_none());
    assert!(provider_priority_rank(LyricsProviderId::KuGouLegato, LyricsSyncMode::Line).is_none());

    let winner = pick_best_ranked(vec![
        (r_better_syl, TrackLyrics { provider: "Better Lyrics".into(), sync_mode: LyricsSyncMode::Syllable, lines: vec![] }),
        (r_qq_line, TrackLyrics { provider: "QQ Music".into(), sync_mode: LyricsSyncMode::Line, lines: vec![] }),
    ]).unwrap();
    assert_eq!(winner.provider, "QQ Music");
}

#[test]
fn artist_parser_recap_and_backup_roundtrip_work() {
    use ytm_core::parsers::artist::parse_artist_detail;

    let payload = json!({
        "header": {
            "musicImmersiveHeaderRenderer": {
                "title": { "runs": [{ "text": "Artista Demo" }] },
                "subscriptionButton": { "subscribeButtonRenderer": { "subscriberCountText": { "runs": [{ "text": "1M suscriptores" }] } } },
                "startRadioButton": { "buttonRenderer": { "navigationEndpoint": { "watchEndpoint": { "playlistId": "RDAMART1" } } } }
            }
        },
        "contents": {
            "singleColumnBrowseResultsRenderer": {
                "tabs": [{
                    "tabRenderer": {
                        "content": {
                            "sectionListRenderer": {
                                "contents": [
                                    {
                                        "musicShelfRenderer": {
                                            "contents": [{
                                                "musicResponsiveListItemRenderer": {
                                                    "playlistItemData": { "videoId": "top1" },
                                                    "flexColumns": [
                                                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Hit 1" }] } } },
                                                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Artista Demo" }] } } }
                                                    ]
                                                }
                                            }]
                                        }
                                    }
                                ]
                            }
                        }
                    }
                }]
            }
        }
    });
    let artist = parse_artist_detail(&payload, "UC_DEMO");
    assert_eq!(artist.name, "Artista Demo");
    assert_eq!(artist.radio_playlist_id.as_deref(), Some("RDAMART1"));
    assert_eq!(artist.top_songs.len(), 1);

    let dir_a = std::env::temp_dir().join("osma_backup_a");
    let dir_b = std::env::temp_dir().join("osma_backup_b");
    let _ = std::fs::remove_dir_all(&dir_a);
    let _ = std::fs::remove_dir_all(&dir_b);

    let eng_a = YtmEngine::new(Some(dir_a.clone()), ContentLocale::default()).unwrap();
    let sample_track = TrackItem {
        video_id: "vid_recap".to_owned(),
        title: "Canción Test".to_owned(),
        artists: vec![ytm_core::models::EntityLink { name: "Artista Test".to_owned(), browse_id: Some("UC1".to_owned()) }],
        album: None,
        duration_seconds: Some(240),
        thumbnails: Vec::new(),
        is_explicit: false,
        is_topic_audio: false,
    };
    eng_a.toggle_local_like(sample_track.clone());
    let pl = eng_a.create_local_playlist("Viaje").unwrap();
    eng_a.add_track_to_local_playlist(&pl.id, sample_track.clone());
    eng_a.record_history(sample_track.clone());
    eng_a.record_history(sample_track.clone());

    let recap = eng_a.get_recap_summary(Some(30));
    assert_eq!(recap.total_plays, 2);
    assert_eq!(recap.total_minutes, 8);
    assert_eq!(recap.top_tracks[0].play_count, 2);

    let json_backup = eng_a.export_local_backup_json().expect("exportar backup");
    let eng_b = YtmEngine::new(Some(dir_b.clone()), ContentLocale::default()).unwrap();
    let summary = eng_b.import_local_backup_json(&json_backup).expect("importar backup");
    assert_eq!(summary.likes_added, 1);
    assert_eq!(summary.playlists_added, 1);
    assert_eq!(summary.history_added, 1);

    let _ = std::fs::remove_dir_all(&dir_a);
    let _ = std::fs::remove_dir_all(&dir_b);
}

#[tokio::test]
async fn live_home_and_search_and_optional_stream() {
    let engine = YtmEngine::new(None, ContentLocale::normalized("es", "US"))
        .expect("debe inicializar YtmEngine");

    let home = engine.home_feed(None).await.expect("home_feed debe responder");
    assert!(!home.shelves.is_empty(), "home_feed debe incluir al menos un shelf");
    println!("Home shelves: {}, chips: {}", home.shelves.len(), home.chips.len());

    let results = engine
        .search("Bad Bunny", false)
        .await
        .expect("search debe responder");
    assert!(!results.tracks.is_empty(), "search debe devolver canciones");
    assert!(!results.collections.is_empty(), "search debe devolver artistas/albumes");
    let first_track = &results.tracks[0];
    println!(
        "Search: {} pistas, {} colecciones. Primera pista: {} ({})",
        results.tracks.len(),
        results.collections.len(),
        first_track.title,
        first_track.video_id
    );

    match engine.resolve_stream(&first_track.video_id).await {
        Ok(stream) => {
            println!(
                "Stream resuelto: source={:?}, is_hls={}, itag={}, len={:?}",
                stream.source_kind, stream.is_hls, stream.itag, stream.content_length
            );
            let http = engine.http_client();
            if stream.is_hls {
                let playlist = http
                    .get(&stream.url)
                    .header("User-Agent", &stream.user_agent)
                    .send()
                    .await
                    .expect("playlist HLS debe descargar")
                    .text()
                    .await
                    .expect("texto HLS valido");
                let segment_url = playlist
                    .lines()
                    .map(str::trim)
                    .find(|line| !line.is_empty() && !line.starts_with('#'))
                    .expect("playlist HLS debe listar al menos un segmento");
                let response = http
                    .get(segment_url)
                    .header("User-Agent", &stream.user_agent)
                    .send()
                    .await
                    .expect("segmento HLS debe descargar");
                assert!(response.status().is_success());
            } else {
                let probe_url = append_range_param(&stream.url, 1_048_576, 1_310_719);
                let response = http
                    .get(&probe_url)
                    .header("User-Agent", &stream.user_agent)
                    .send()
                    .await
                    .expect("rango > 1 MiB debe descargar");
                assert!(response.status().is_success());
            }
        }
        Err(CoreError::StreamUnavailable(message)) if message.contains("LOGIN_REQUIRED") => {
            println!("Aviso: IP actual con bot-check anonimo en /player ({message})");
        }
        Err(other) => panic!("resolve_stream fallo inesperadamente: {other}"),
    }
}

#[test]
fn youtube_web_parsers_extract_feed_search_and_related() {
    use ytm_core::youtube_web::{
        parse_youtube_feed_json, parse_youtube_related_json, parse_youtube_search_json,
    };

    let sample = json!({
        "header": {
            "feedFilterChipBarRenderer": {
                "contents": [{
                    "chipCloudChipRenderer": {
                        "text": { "runs": [{ "text": "Música" }] },
                        "navigationEndpoint": {
                            "continuationCommand": { "token": "chip_music_tok" }
                        }
                    }
                }]
            }
        },
        "contents": [{
            "videoRenderer": {
                "videoId": "abcDEF12345",
                "title": { "runs": [{ "text": "Video de prueba" }] },
                "ownerText": { "runs": [{ "text": "Canal Demo", "navigationEndpoint": { "browseEndpoint": { "browseId": "UC123" } } }] },
                "shortViewCountText": { "simpleText": "1,2 M vistas" },
                "publishedTimeText": { "simpleText": "hace 2 días" },
                "lengthText": { "simpleText": "12:34" },
                "thumbnail": { "thumbnails": [{ "url": "//i.ytimg.com/vi/abcDEF12345/hqdefault.jpg", "width": 480, "height": 360 }] }
            }
        }, {
            "compactVideoRenderer": {
                "videoId": "xyzXYZ98765",
                "title": { "simpleText": "Relacionado 1" },
                "shortBylineText": { "runs": [{ "text": "Otro Canal" }] },
                "lengthText": { "simpleText": "4:05" }
            }
        }]
    });

    let feed = parse_youtube_feed_json(&sample);
    assert_eq!(feed.chips.len(), 1);
    assert_eq!(feed.chips[0].title, "Música");
    assert_eq!(feed.videos.len(), 2);
    assert_eq!(feed.videos[0].video_id, "abcDEF12345");
    assert_eq!(feed.videos[0].channel_name, "Canal Demo");
    assert_eq!(feed.videos[0].duration_seconds, Some(754));
    assert!(feed.videos[0].thumbnails[0].url.starts_with("https://"));

    let search = parse_youtube_search_json(&sample);
    assert_eq!(search.len(), 2);

    let related = parse_youtube_related_json(&sample, "abcDEF12345");
    assert_eq!(related.len(), 1);
    assert_eq!(related[0].video_id, "xyzXYZ98765");
}

#[test]
fn video_stream_extractors_select_hls_and_adaptive_mp4_respecting_max_height() {
    use ytm_core::constants::VISIONOS_PROFILE;
    use ytm_core::player_clients::{extract_adaptive_mp4_video, extract_hls_master_video};

    let player_json = json!({
        "videoDetails": { "lengthSeconds": "180" },
        "streamingData": {
            "hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/master.m3u8",
            "adaptiveFormats": [
                { "itag": 134, "url": "https://video.example/360.mp4", "mimeType": "video/mp4; codecs=\"avc1.4d401e\"", "width": 640, "height": 360, "contentLength": "1000" },
                { "itag": 136, "url": "https://video.example/720.mp4", "mimeType": "video/mp4; codecs=\"avc1.4d401f\"", "width": 1280, "height": 720, "contentLength": "2000" },
                { "itag": 137, "url": "https://video.example/1080.mp4", "mimeType": "video/mp4; codecs=\"avc1.640028\"", "width": 1920, "height": 1080, "contentLength": "4000" },
                { "itag": 140, "url": "https://audio.example/140.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "contentLength": "500", "approxDurationMs": "180000" }
            ]
        }
    });

    let hls = extract_hls_master_video(&player_json, "vid1", &VISIONOS_PROFILE).expect("hls ok");
    assert!(hls.is_hls);
    assert_eq!(hls.duration_ms, 180_000);

    let mp4_720 = extract_adaptive_mp4_video(&player_json, "vid1", &VISIONOS_PROFILE, 720)
        .expect("mp4 720 ok");
    assert_eq!(mp4_720.height, 720);
    assert_eq!(mp4_720.audio_url.as_deref(), Some("https://audio.example/140.m4a"));

    let mp4_1080 = extract_adaptive_mp4_video(&player_json, "vid1", &VISIONOS_PROFILE, 1080)
        .expect("mp4 1080 ok");
    assert_eq!(mp4_1080.height, 1080);
}

#[test]
fn topic_audio_detection_uses_music_video_type_and_heuristics() {
    use ytm_core::models::{EntityLink, Thumbnail};
    use ytm_core::parsers::common::{extract_music_video_type, infer_is_topic_audio};

    let atv_item = json!({
        "navigationEndpoint": {
            "watchEndpoint": {
                "videoId": "atv_1",
                "watchEndpointMusicSupportedConfigs": {
                    "watchEndpointMusicConfig": { "musicVideoType": "MUSIC_VIDEO_TYPE_ATV" }
                }
            }
        }
    });
    let omv_item = json!({
        "overlay": {
            "musicItemThumbnailOverlayRenderer": {
                "content": {
                    "musicPlayButtonRenderer": {
                        "playNavigationEndpoint": {
                            "watchEndpoint": {
                                "videoId": "omv_1",
                                "watchEndpointMusicSupportedConfigs": {
                                    "watchEndpointMusicConfig": { "musicVideoType": "MUSIC_VIDEO_TYPE_OMV" }
                                }
                            }
                        }
                    }
                }
            }
        }
    });

    assert_eq!(extract_music_video_type(&atv_item), Some("MUSIC_VIDEO_TYPE_ATV"));
    assert_eq!(extract_music_video_type(&omv_item), Some("MUSIC_VIDEO_TYPE_OMV"));
    assert!(infer_is_topic_audio(Some("MUSIC_VIDEO_TYPE_ATV"), "Track (Official Video)", &[], None, &[]));
    assert!(!infer_is_topic_audio(Some("MUSIC_VIDEO_TYPE_OMV"), "Track", &[], None, &[]));
    assert!(!infer_is_topic_audio(Some("MUSIC_VIDEO_TYPE_UGC"), "Track", &[], None, &[]));

    let album_ref = EntityLink {
        name: "Album".to_owned(),
        browse_id: Some("MPREb_12345".to_owned()),
    };
    let topic_artist = vec![EntityLink {
        name: "Artist - Topic".to_owned(),
        browse_id: Some("UC_TOPIC".to_owned()),
    }];
    let square_thumb = vec![Thumbnail {
        url: "https://lh3.googleusercontent.com/cover=w544-h544".to_owned(),
        width: 544,
        height: 544,
    }];
    let wide_thumb = vec![Thumbnail {
        url: "https://i.ytimg.com/vi/abc/hqdefault.jpg".to_owned(),
        width: 480,
        height: 270,
    }];

    assert!(infer_is_topic_audio(None, "Mi Canción", &[], Some(&album_ref), &[]));
    assert!(infer_is_topic_audio(None, "Mi Canción", &topic_artist, None, &[]));
    assert!(infer_is_topic_audio(None, "Mi Canción", &[], None, &square_thumb));
    assert!(!infer_is_topic_audio(None, "Mi Canción (Official Video)", &topic_artist, Some(&album_ref), &square_thumb));
    assert!(!infer_is_topic_audio(None, "Mi Canción", &[], None, &wide_thumb));
}

#[test]
fn topic_prioritization_deduplicates_and_matches_strictly() {
    use ytm_core::models::EntityLink;
    use ytm_core::topic_resolver::{
        build_topic_search_query, is_strict_topic_match, prioritize_and_deduplicate_tracks,
    };

    let make = |id: &str, title: &str, artist: &str, duration: Option<u32>, is_topic: bool| TrackItem {
        video_id: id.to_owned(),
        title: title.to_owned(),
        artists: vec![EntityLink { name: artist.to_owned(), browse_id: None }],
        album: None,
        duration_seconds: duration,
        thumbnails: Vec::new(),
        is_explicit: false,
        is_topic_audio: is_topic,
    };

    let ordered = prioritize_and_deduplicate_tracks(vec![
        make("vid_only", "Solo Video", "Banda X", Some(200), false),
        make("mv_dup", "Mi Canción (Official Video)", "Artista A", Some(230), false),
        make("atv_dup", "Mi Canción", "Artista A - Topic", Some(205), true),
        make("atv_2", "Otra Canción", "Artista B", Some(180), true),
    ]);
    let ids: Vec<&str> = ordered.iter().map(|t| t.video_id.as_str()).collect();
    assert_eq!(ids, vec!["atv_dup", "atv_2", "vid_only"]);

    let source_mv = make("mv_1", "Mi Canción (Official Video)", "Artista A", Some(230), false);
    let cand_topic = make("atv_1", "Mi Canción", "Artista A", Some(205), true);
    let cand_remix = make("atv_remix", "Mi Canción (Remix)", "Artista A", Some(205), true);
    let cand_live = make("atv_live", "Mi Canción (Live)", "Artista A", Some(205), true);
    let cand_other_artist = make("atv_other", "Mi Canción", "Otro Artista", Some(205), true);
    let cand_far_duration = make("atv_long", "Mi Canción", "Artista A", Some(320), true);

    assert!(is_strict_topic_match(&source_mv, &cand_topic));
    assert!(!is_strict_topic_match(&source_mv, &cand_remix));
    assert!(!is_strict_topic_match(&source_mv, &cand_live));
    assert!(!is_strict_topic_match(&source_mv, &cand_other_artist));
    assert!(!is_strict_topic_match(&source_mv, &cand_far_duration));
    assert_eq!(
        build_topic_search_query(&source_mv).as_deref(),
        Some("Mi Canción Artista A")
    );
}

#[test]
fn video_codecs_audio_tracks_captions_and_subtitles_parse_correctly() {
    use ytm_core::constants::VISIONOS_PROFILE;
    use ytm_core::models::VideoCodecPreference;
    use ytm_core::player_clients::{
        extract_adaptive_video_with_options, extract_available_video_codecs,
        extract_video_audio_tracks, extract_video_caption_tracks, parse_video_subtitle_cues,
    };

    let player_json = json!({
        "streamingData": {
            "adaptiveFormats": [
                { "itag": 398, "url": "https://v/av1_720", "mimeType": "video/mp4; codecs=\"av01.0.05M.08\"", "width": 1280, "height": 720 },
                { "itag": 247, "url": "https://v/vp9_720", "mimeType": "video/webm; codecs=\"vp9\"", "width": 1280, "height": 720 },
                { "itag": 136, "url": "https://v/avc_720", "mimeType": "video/mp4; codecs=\"avc1.4d401f\"", "width": 1280, "height": 720 },
                {
                    "itag": 140, "url": "https://a/en", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "audioTrack": { "id": "en.4", "displayName": "English", "audioIsDefault": true },
                    "xtags": "Cg0KBWFjb250EghvcmlnaW5hbA"
                },
                {
                    "itag": 140, "url": "https://a/es", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "audioTrack": { "id": "es.3", "displayName": "Español", "audioIsDefault": false }
                }
            ]
        },
        "captions": {
            "playerCaptionsTracklistRenderer": {
                "captionTracks": [
                    { "baseUrl": "https://cap/es-asr", "languageCode": "es", "name": { "simpleText": "Español (auto)" }, "kind": "asr" },
                    { "baseUrl": "https://cap/en", "languageCode": "en", "name": { "simpleText": "English" } }
                ]
            }
        }
    });

    assert_eq!(extract_available_video_codecs(&player_json), vec!["AV1", "VP9", "H.264"]);
    let audio_tracks = extract_video_audio_tracks(&player_json);
    assert_eq!(audio_tracks.len(), 2);
    assert!(audio_tracks[0].is_original);
    assert_eq!(audio_tracks[0].id, "en.4");

    let captions = extract_video_caption_tracks(&player_json);
    assert_eq!(captions.len(), 2);
    assert!(!captions[0].is_auto_generated);
    assert_eq!(captions[0].language_code, "en");

    let av1 = extract_adaptive_video_with_options(&player_json, "v1", &VISIONOS_PROFILE, 720, VideoCodecPreference::Av1, Some("es.3")).unwrap();
    assert_eq!(av1.video_codec, "AV1");
    assert_eq!(av1.audio_url.as_deref(), Some("https://a/es"));
    assert_eq!(av1.selected_audio_track_id.as_deref(), Some("es.3"));

    let vp9 = extract_adaptive_video_with_options(&player_json, "v1", &VISIONOS_PROFILE, 720, VideoCodecPreference::Vp9, None).unwrap();
    assert_eq!(vp9.video_codec, "VP9");
    assert_eq!(vp9.audio_url.as_deref(), Some("https://a/en"));

    let vtt = "WEBVTT\n\n00:00:01.200 --> 00:00:03.500\n<c>Hola &amp; mundo</c>\n\n00:05.000 --> 00:07.250\nSegunda línea";
    let vtt_cues = parse_video_subtitle_cues(vtt);
    assert_eq!(vtt_cues.len(), 2);
    assert_eq!(vtt_cues[0].start_ms, 1200);
    assert_eq!(vtt_cues[0].text, "Hola & mundo");
    assert_eq!(vtt_cues[1].start_ms, 5000);

    let xml = r#"<transcript><text start="2.5" dur="1.5">Prueba &quot;XML&quot;</text></transcript>"#;
    let xml_cues = parse_video_subtitle_cues(xml);
    assert_eq!(xml_cues.len(), 1);
    assert_eq!(xml_cues[0].start_ms, 2500);
    assert_eq!(xml_cues[0].text, "Prueba \"XML\"");
}
