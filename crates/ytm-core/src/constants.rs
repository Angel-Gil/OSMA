//! Constantes de protocolo, perfiles de cliente InnerTube y umbrales de sonda.

pub const YTM_ORIGIN: &str = "https://music.youtube.com";
pub const YT_ORIGIN: &str = "https://www.youtube.com";
pub const YTM_API_BASE: &str = "https://music.youtube.com/youtubei/v1";
pub const YT_PLAYER_ENDPOINT: &str = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false";
pub const YTM_PLAYER_ENDPOINT: &str =
    "https://music.youtube.com/youtubei/v1/player?prettyPrint=false";
pub const YT_NEXT_ENDPOINT: &str = "https://youtubei.googleapis.com/youtubei/v1/next?prettyPrint=false";
pub const YT_VISITOR_ID_ENDPOINT: &str =
    "https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false";

/// Marcadores de `/player` que indican bloqueo por cuenta/edad/bot-check y justifican
/// buscar la version de estudio (`ATV`) de la cancion.
pub const ACCOUNT_GATE_MARKERS: &[&str] = &["LOGIN_REQUIRED", "AGE_", "UNPLAYABLE", "CONTENT_CHECK"];
pub const ALTERNATE_SEARCH_CANDIDATES: usize = 3;
pub const ANONYMOUS_UNAVAILABLE_MESSAGE: &str =
    "Esta canción no está disponible sin cuenta ahora mismo. Prueba otra versión o vuelve a intentarlo en unos minutos.";

pub const CONSENT_COOKIE: &str = "SOCS=CAISAiAD";
pub const WEB_REMIX_CLIENT_NAME: &str = "WEB_REMIX";
pub const WEB_REMIX_CLIENT_ID: &str = "67";
pub const WEB_REMIX_FALLBACK_VERSION: &str = "1.20261006.10.00";
pub const WEB_REMIX_USER_AGENT: &str =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36";

pub const DEFAULT_HL: &str = "es";
pub const DEFAULT_GL: &str = "US";
pub const ENGLISH_HL: &str = "en";
pub const ENGLISH_GL: &str = "US";

pub const CACHE_FILE_NAME: &str = "web_client_cache.json";
pub const WEB_CACHE_TTL_SECS: u64 = 24 * 3600;
pub const WEB_RETRY_BACKOFF_SECS: u64 = 30;
pub const API_TIMEOUT_SECS: u64 = 12;
pub const PLAYER_TIMEOUT_SECS: u64 = 8;
pub const PROBE_TIMEOUT_SECS: u64 = 4;

/// Offset donde los streams progresivos sin PO token suelen devolver HTTP 403.
pub const ONE_MIB_OFFSET: u64 = 1_048_576;
pub const ONE_MIB_PROBE_END: u64 = 1_048_579;
pub const HLS_AAC_GROUP_ID: &str = "234";
pub const HLS_LOW_AAC_GROUP_ID: &str = "233";
pub const PREFERRED_AUDIO_ITAGS: &[u64] = &[251, 140, 139];
pub const NORMAL_AUDIO_ITAGS: &[u64] = &[140, 251, 139];
pub const LOW_AUDIO_ITAGS: &[u64] = &[139, 249, 250, 140, 251];
pub const AAC_ONLY_ITAGS: &[u64] = &[140, 139];
pub const LOW_AAC_ONLY_ITAGS: &[u64] = &[139, 140];
pub const REFUSAL_TTL_SECS: u64 = 900;

pub const SEARCH_FILTER_SONGS_PARAMS: &str = "EgWKAQIIAWoMEAMQBBAJEAoQBRAREBA=";
pub const SEARCH_FILTER_ALBUMS_PARAMS: &str = "EgWKAQIYAWoKEAkQBRAKEAMQBA==";
pub const SEARCH_FILTER_PLAYLISTS_PARAMS: &str = "EgWKAQIoAWoKEAkQBRAKEAMQBA==";
pub const SEARCH_FILTER_ARTISTS_PARAMS: &str = "EgWKAQIgAWoKEAkQBRAKEAMQBA==";

/// Perfil estatico de un cliente InnerTube para peticiones `/player` y `/next`.
#[derive(Clone, Copy, Debug)]
pub struct ClientProfile {
    pub name: &'static str,
    pub id: &'static str,
    pub version: &'static str,
    pub user_agent: &'static str,
    pub device_make: &'static str,
    pub device_model: &'static str,
    pub os_name: &'static str,
    pub os_version: &'static str,
}

pub const VISIONOS_PROFILE: ClientProfile = ClientProfile {
    name: "VISIONOS",
    id: "101",
    version: "1.02",
    user_agent: "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
    device_make: "Apple",
    device_model: "RealityDevice17,1",
    os_name: "visionOS",
    os_version: "26.5.23O471",
};

pub const IOS_APP_PROFILE: ClientProfile = ClientProfile {
    name: "IOS",
    id: "5",
    version: "20.10.4",
    user_agent: "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
    device_make: "Apple",
    device_model: "iPhone16,2",
    os_name: "iPhone",
    os_version: "18.3.2.22D82",
};

pub const ANDROID_APP_PROFILE: ClientProfile = ClientProfile {
    name: "ANDROID",
    id: "3",
    version: "20.10.38",
    user_agent: "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip",
    device_make: "Google",
    device_model: "Pixel 8",
    os_name: "Android",
    os_version: "14",
};

pub const ANDROID_APP_SDK_VERSION: u32 = 34;

pub const IOS_PRODUCER_PROFILE: ClientProfile = ClientProfile {
    name: "IOS_PRODUCER",
    id: "92",
    version: "0.147.945",
    user_agent: "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
    device_make: "Apple",
    device_model: "iPhone16,2",
    os_name: "iPhone",
    os_version: "18.3.2.22D82",
};

pub const ANDROID_VR_NAME: &str = "ANDROID_VR";
pub const ANDROID_VR_ID: &str = "28";
pub const ANDROID_VR_VERSION: &str = "1.73.21";
pub const ANDROID_VR_DEVICE_MAKE: &str = "Pico";
pub const ANDROID_VR_DEVICE_MODEL: &str = "A8110";
pub const ANDROID_VR_OS_NAME: &str = "Android";
pub const ANDROID_VR_OS_VERSION: &str = "10";
pub const ANDROID_VR_SDK_VERSION: u32 = 29;
pub const ANDROID_VR_USER_AGENT: &str =
    "com.google.android.apps.youtube.vr.pico/1.73.21 (Linux; U; Android 10; A8110 Build/QKQ1) gzip";
