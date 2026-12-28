(function () {
  "use strict";

  window.YTMA = window.YTMA || {};

  // Contenido estructurado y amigable de toda la documentación de YTMA
  window.YTMA.DOCS_DATA = [
    {
      id: "introduccion",
      group: "Inicio Rápido",
      icon: "✦",
      title: "Introducción a YTMA",
      lead: "YTMA es un cliente nativo de YouTube Music para Android (arm64-v8a) con motor puro en Rust, interfaz Material 3 en Jetpack Compose y reproducción continua sin el corte de 30 segundos.",
      blocks: [
        {
          type: "callout",
          variant: "tip",
          title: "100% utilizable sin cuenta",
          text: "No necesitas iniciar sesión en Google para escuchar música, crear playlists, marcar favoritos, ver letras sincronizadas o descargar tus canciones en MP3/M4A."
        },
        {
          type: "heading",
          id: "pilares",
          text: "Pilares del proyecto"
        },
        {
          type: "grid",
          items: [
            {
              title: "Motor Rust anti-corte",
              text: "Core nativo (ytm-core) comunicado mediante UniFFI 0.29 que resuelve flujos resistentes al bloqueo de 1 MiB (~30 s) en googlevideo.com."
            },
            {
              title: "Audio pro y sin interrupciones",
              text: "Gapless, Crossfade ping-pong A/B real (0 ms), Autoplay infinito, ecualizador de 5 bandas, Virtualizer 3D y perfiles automáticos por salida."
            },
            {
              title: "Offline inteligente",
              text: "Pre-descarga automática de la canción actual + 4 siguientes, modo Solo Wi-Fi y descargas paralelas MP3/M4A con metadatos completos."
            },
            {
              title: "Visuales fluidos 120 Hz",
              text: "Tasa de refresco nativa (90/120/144 Hz), portada reactiva al beat/bajo (PCM), fondo Aurora GPU, diseño horizontal/tablet y tema AMOLED puro."
            }
          ]
        },
        {
          type: "heading",
          id: "requisitos",
          text: "Requisitos del dispositivo"
        },
        {
          type: "table",
          headers: ["Característica", "Requisito"],
          rows: [
            ["Sistema operativo", "Android 8.0 Oreo (API 26) o superior"],
            ["Android objetivo", "Android 15 (targetSdk 35)"],
            ["Arquitectura CPU", "arm64-v8a (64 bits)"],
            ["Permiso de micrófono", "No requerido (el Beat Pulse lee PCM interno de reproducción)"],
            ["Licencia", "GPL-3.0-only (inspirado en grapedjuice/ytm-rs)"]
          ]
        }
      ]
    },
    {
      id: "instalacion",
      group: "Inicio Rápido",
      icon: "↓",
      title: "Instalación y Actualizaciones",
      lead: "Cómo instalar YTMA por primera vez, actualizar sin perder tus listas locales y aprovechar el gestor integrado contra GitHub Releases.",
      blocks: [
        {
          type: "heading",
          id: "pasos-instalacion",
          text: "Instalar el APK oficial"
        },
        {
          type: "steps",
          items: [
            "Abre la sección Releases en github.com/Angel-Gil/YTMA/releases y selecciona la versión más reciente (por ejemplo v0.2.0).",
            "Descarga el archivo app-release.apk (compilado y firmado para arm64-v8a).",
            "Ábrelo en tu teléfono, habilita la instalación desde fuentes desconocidas si Android lo solicita y confirma."
          ]
        },
        {
          type: "callout",
          variant: "info",
          title: "Conserva tus datos al actualizar",
          text: "Instala siempre la nueva versión encima de la anterior sin desinstalar la app. Tus playlists locales, favoritos, historial, preferencias DSP y descargas se mantendrán intactos."
        },
        {
          type: "callout",
          variant: "warning",
          title: "Diferencia entre debug y release",
          text: "Los APKs debug y release utilizan firmas distintas. Si instalaste previamente una compilación debug para pruebas, sí deberás desinstalarla una sola vez antes de pasar al release oficial."
        },
        {
          type: "heading",
          id: "gestor-updates",
          text: "Gestor automático de actualizaciones"
        },
        {
          type: "paragraph",
          text: "Cada vez que abres YTMA desde cero, AppUpdateManager consulta la API pública de GitHub Releases del repositorio Angel-Gil/YTMA y compara versiones SemVer (admite tanto tags 0.2.5 como v0.2.5)."
        },
        {
          type: "list",
          items: [
            "Si existe una versión superior, recibirás una notificación del sistema y un diálogo dentro de la app con el resumen de cambios.",
            "Si el release adjunta app-release.apk, el botón de actualización apunta directo a la descarga del APK.",
            "También puedes comprobar actualizaciones manualmente desde Ajustes."
          ]
        }
      ]
    },
    {
      id: "reproduccion-dsp",
      group: "Guía de Uso",
      icon: "♫",
      title: "Reproducción y Audio DSP",
      lead: "Todo lo que ocurre entre tus oídos: Crossfade ping-pong A/B real sin cortes, normalización de volumen, ecualizador inteligente y controles avanzados.",
      blocks: [
        {
          type: "heading",
          id: "crossfade-gapless",
          text: "Gapless, Crossfade 0 ms y Autoplay"
        },
        {
          type: "list",
          items: [
            "Crossfade ping-pong A/B (0 ms): dos instancias de ExoPlayer ejecutan una rampa de potencia constante (cos/sin) e intercambian la sesión activa sin re-buffering ni reinicios a 0:00.",
            "Reproducción Gapless: transiciones continuas entre pistas de un mismo álbum o concierto en vivo.",
            "Micro-fade de 120 ms: suaviza cada pausa y reanudación para eliminar chasquidos secos.",
            "Autoplay infinito: cuando termina tu cola, YTMA continúa sugiriendo música relacionada automáticamente.",
            "Recuperación silenciosa: si se pierde la red momentáneamente y regresa, el reproductor reintenta la pista sin bloquearte.",
            "Restauración de sesión: al reabrir la app, LastSessionStore recupera la última cola y posición exacta."
          ]
        },
        {
          type: "heading",
          id: "ajuste-audio",
          text: "Velocidad, tono y normalización"
        },
        {
          type: "paragraph",
          text: "Desde el panel AudioTuningSheet puedes ajustar la velocidad de reproducción, modificar el tono, activar el salto automático de silencios y habilitar la normalización de volumen mediante LoudnessEnhancer para que canciones antiguas y recientes suenen parejas."
        },
        {
          type: "heading",
          id: "ecualizador",
          text: "Ecualizador, Virtualizer 3D y perfiles por salida"
        },
        {
          type: "table",
          headers: ["Componente DSP", "Función principal"],
          rows: [
            ["Equalizer (5 bandas)", "Ajuste fino entre 60 Hz y 14 kHz con presets: Plano, Bajos, Latino, Pop, Rock, Voces y Acústico."],
            ["BassBoost", "Refuerzo configurable de frecuencias graves sin distorsionar voces."],
            ["Virtualizer 3D", "Amplía la escena estéreo espacial para audífonos (compatible desde Android 8.0)."],
            ["Perfiles automáticos", "AudioDeviceCallback detecta si escuchas en Altavoz o Audífonos/Bluetooth y aplica su perfil EQ guardado."]
          ]
        }
      ]
    },
    {
      id: "offline-descargas",
      group: "Guía de Uso",
      icon: "⤓",
      title: "Pre-descarga, MP3/M4A y Offline",
      lead: "Descargas paralelas rápidas, conversión MP3 integrada en Rust, metadatos enriquecidos y pre-descarga preventiva para no quedarte sin música en carretera.",
      blocks: [
        {
          type: "heading",
          id: "precarga",
          text: "Pre-descarga inteligente (actual + 4 pistas)"
        },
        {
          type: "paragraph",
          text: "Mientras escuchas música, QueuePreloader guarda temporalmente en caché la canción en curso antes que las 4 siguientes de la cola. Si pierdes internet, el reproductor hace un hot-swap automático a la copia local y muestra un banner indicando qué pistas seguirán sonando sin cortes."
        },
        {
          type: "callout",
          variant: "tip",
          title: "Modo Solo Wi-Fi",
          text: "Activa Solo Wi-Fi en ajustes para evitar que las pre-descargas o descargas manuales consuman tus datos móviles."
        },
        {
          type: "heading",
          id: "descargas-formatos",
          text: "Descargas paralelas MP3 / M4A"
        },
        {
          type: "list",
          items: [
            "Velocidad acelerada: descarga hasta en 4 bloques paralelos para streams progresivos y 5 segmentos paralelos en HLS, con barra de porcentaje % visible también dentro del reproductor.",
            "Selector de formato: elige MP3 real (codificado en Rust puro con shine-rs) o M4A (sin recodificar), con casilla 'Usar siempre' para no repetir la pregunta.",
            "Selector de calidad: Alta, Estándar o Ahorro para equilibrar fidelidad y espacio.",
            "Recuperación automática: DownloadRecoveryScanner detecta y repara descargas previas o truncadas tras actualizaciones."
          ]
        },
        {
          type: "heading",
          id: "metadatos",
          text: "Metadatos enriquecidos y carpeta de destino"
        },
        {
          type: "paragraph",
          text: "Cada archivo descargado se nombra con el formato 'Nombre Canción - Artista, Colaboradores', se enriquece automáticamente desde Deezer, iTunes y Letras, y se etiqueta con lofty 0.26 (título, colaboradores, álbum, género, año, ISRC, BPM, letra y portada 1000×1000)."
        },
        {
          type: "table",
          headers: ["Prioridad de destino", "Ubicación en Android"],
          rows: [
            ["Carpeta personalizada", "Seleccionada por el usuario mediante SAF (Storage Access Framework)."],
            ["Predeterminada 1", "Música/YTMA/ (vía MediaStore)."],
            ["Respaldo automático 2", "Descargas/YTMA/ si el fabricante restringe Música/."],
            ["Respaldo automático 3", "Almacenamiento interno propio de la app."]
          ]
        },
        {
          type: "heading",
          id: "musica-local",
          text: "Música local del dispositivo"
        },
        {
          type: "paragraph",
          text: "DeviceAudioScanner indexa automáticamente los archivos de audio ya guardados en tu teléfono mediante MediaStore.Audio para que puedas reproducirlos junto a tu biblioteca de YTMA."
        }
      ]
    },
    {
      id: "letras-visual",
      group: "Guía de Uso",
      icon: "✧",
      title: "Letras, Visuales 120 Hz y Compartir",
      lead: "Letras karaoke interpoladas a alta frecuencia, efectos visuales reactivos al ritmo, enlaces clicables en WhatsApp y diseño adaptable a cualquier pantalla.",
      blocks: [
        {
          type: "heading",
          id: "cascada-letras",
          text: "Cascada exacta de proveedores de letras"
        },
        {
          type: "paragraph",
          text: "YTMA prioriza sincronización por sílaba, luego por palabra, por verso y finalmente texto plano. Por decisión de diseño y calidad, NetEase Cloud Music permanece desactivado en todos los modos."
        },
        {
          type: "table",
          headers: ["Tipo", "Orden de proveedores activos"],
          rows: [
            ["Por sílaba", "Better Lyrics → Unison → BiniLyrics"],
            ["Por palabra", "Unison → QQ Music (Portato)"],
            ["Por verso", "Better Lyrics → Unison → BiniLyrics → LRCLib → KuGou (Legato) → Original sincronizada"],
            ["Texto plano", "Unison → LRCLib → YouTube Music"]
          ]
        },
        {
          type: "list",
          items: [
            "Desplazamiento fluido a 120 Hz mediante withFrameNanos estilo karaoke.",
            "Menú desplegable de sincronización (-5 s a +5 s) para corregir letras adelantadas o atrasadas y ver cuántos segundos se añadieron o quitaron.",
            "Tarjeta PNG compartible generada dinámicamente con portada redondeada, tipografía auto-escalable y pie YTMA limpio."
          ]
        },
        {
          type: "heading",
          id: "compartir-enlaces",
          text: "Compartir canciones (YouTube y WhatsApp)"
        },
        {
          type: "paragraph",
          text: "En la barra superior del reproductor hay un botón Compartir independiente con dos opciones: el enlace original de YouTube Music y un enlace HTTPS clicable que abre la canción directamente en YTMA."
        },
        {
          type: "code",
          lang: "url",
          label: "Formato de enlace clicable para WhatsApp",
          code: "https://angel-gil.github.io/YTMA/?v=<videoId>"
        },
        {
          type: "heading",
          id: "visuales-120hz",
          text: "Efectos visuales, tasa de refresco y AMOLED"
        },
        {
          type: "grid",
          items: [
            {
              title: "90 / 120 / 144 Hz nativos",
              text: "DisplayRefreshRateController desbloquea la máxima fluidez del panel y baja automáticamente a 60 Hz cuando entra el protector OLED."
            },
            {
              title: "Beat Pulse PCM (activable)",
              text: "Un filtro pasa-bajos (~150 Hz) analiza el bajo de la pista en tiempo real para hacer pulsar la portada sin pedir permiso de micrófono."
            },
            {
              title: "Aurora GPU y ondas",
              text: "Fondo Aurora dinámico extraído de los colores del álbum, visualizador de ondas de 16 barras y barras EQ animadas."
            },
            {
              title: "Responsive y OLED Saver",
              text: "NavigationRail y reproductor de 2 paneles en horizontal/tablet, tema negro puro AMOLED global y protector anti-quemado que desplaza reloj y portada cada 12 s."
            }
          ]
        },
        {
          type: "heading",
          id: "gestos",
          text: "Gestos rápidos del reproductor"
        },
        {
          type: "list",
          items: [
            "Deslizar la portada horizontalmente para cambiar de canción.",
            "Doble toque izquierdo o derecho en la portada para retroceder o avanzar 10 segundos.",
            "Arrastrar verticalmente hacia abajo para minimizar el reproductor con respuesta háptica.",
            "Deslizar el MiniPlayer para saltar pistas rápidamente."
          ]
        }
      ]
    },
    {
      id: "biblioteca-privacidad",
      group: "Guía de Uso",
      icon: "◈",
      title: "Biblioteca, Privacidad e Integraciones",
      lead: "Todo funciona en local por defecto, con respaldo JSON portátil, login opcional cifrado, Android Auto y SponsorBlock anónimo.",
      blocks: [
        {
          type: "heading",
          id: "sin-cuenta-login",
          text: "Modo local y login opcional cifrado"
        },
        {
          type: "paragraph",
          text: "Tus favoritos, listas creadas, historial y Recap se guardan localmente en el dispositivo. Si deseas sincronizar con tu cuenta de YouTube Music, puedes usar el flujo guiado de WebViewLoginActivity: las credenciales de sesión se almacenan cifradas con AES-256-GCM en Android Keystore."
        },
        {
          type: "heading",
          id: "herramientas-biblioteca",
          text: "Funciones de organización y descubrimiento"
        },
        {
          type: "list",
          items: [
            "Búsqueda inteligente: sugerencias en vivo (music/get_search_suggestions), filtros (Todo, Canciones, Álbumes, Playlists, Artistas) y búsquedas recientes.",
            "Página de Artista: cabecera, canciones principales, álbumes, sencillos y radio continua.",
            "Cola avanzada: reordena pistas, desliza para descartar, limpia la cola o guárdala como una nueva playlist.",
            "Respaldo JSON portable: exporta e importa tu biblioteca local desde Ajustes usando SAF.",
            "Recap local: estadísticas de escucha generadas en tu teléfono sin enviar datos a terceros."
          ]
        },
        {
          type: "heading",
          id: "integraciones",
          text: "Privacidad e integraciones del sistema"
        },
        {
          type: "table",
          headers: ["Integración", "Descripción"],
          rows: [
            ["SponsorBlock anónimo", "Salta introducciones o segmentos no musicales usando únicamente prefijos hash SHA-256."],
            ["Android Auto", "PlaybackService implementa MediaLibraryService para explorar y controlar tu música desde el vehículo."],
            ["Widget de inicio", "YtmaWidgetProvider muestra portada, pista y controles rápidos en el escritorio."],
            ["Reanudación Bluetooth", "BluetoothResumeReceiver permite reanudar opcionalmente al conectar audífonos o el estéreo del auto."]
          ]
        }
      ]
    },
    {
      id: "arquitectura",
      group: "Arquitectura Técnica",
      icon: "◫",
      title: "Arquitectura del Sistema",
      lead: "Diseño modular con flujo unidireccional estricto entre Jetpack Compose, servicios Android Media3 y el núcleo multiplataforma escrito en Rust.",
      blocks: [
        {
          type: "heading",
          id: "flujo-datos",
          text: "Flujo unidireccional"
        },
        {
          type: "code",
          lang: "text",
          label: "Capas y dirección de dependencias",
          code: "Compose UI (Material 3)\n  -> ViewModels (StateFlow inmutable)\n  -> MusicRepository / QueuePlaybackManager / AudioOfflineStore / QueuePreloader\n  -> UniFFI 0.29 (libytm_ffi.so)\n  -> ytm-core (Rust: InnerTube, letras, shine-rs, lofty)"
        },
        {
          type: "heading",
          id: "estructura-carpetas",
          text: "Estructura del repositorio"
        },
        {
          type: "table",
          headers: ["Ruta", "Responsabilidad"],
          rows: [
            ["crates/ytm-core/", "Clientes InnerTube (WEB_REMIX, VISIONOS, IOS, ANDROID, IOS_PRODUCER, ANDROID_VR), biblioteca local/remota, historial, letras, SponsorBlock, resolutor anti-corte, shine-rs (MP3) y lofty (metadatos)."],
            ["crates/ytm-ffi/", "Puente UniFFI 0.29 compilado como libytm_ffi.so (arm64-v8a) consumido desde Kotlin."],
            ["crates/uniffi-bindgen/", "Generador de bindings Kotlin ejecutado automáticamente por Gradle."],
            ["android/", "Aplicación nativa Kotlin + Jetpack Compose Material 3 + Media3 (minSdk 26, targetSdk 35)."],
            ["docs/open/", "Página estática ligera de redirección para deep links (referencia)."],
            ["web/", "Sitio web estático de presentación y documentación listo para Firebase Hosting."]
          ]
        }
      ]
    },
    {
      id: "motor-anticorte",
      group: "Arquitectura Técnica",
      icon: "⚡",
      title: "Motor Anti-Corte de 30 s",
      lead: "Cómo YTMA resuelve el bloqueo de 1 MiB (HTTP 403) en googlevideo.com que interrumpe a la mayoría de clientes alternativos hacia los 28–30 segundos.",
      blocks: [
        {
          type: "heading",
          id: "problema",
          text: "Por qué ocurre el corte a ~30 segundos"
        },
        {
          type: "paragraph",
          text: "Algunas URLs progresivas entregadas por InnerTube responden correctamente durante el primer megabyte de audio y devuelven HTTP 403 al solicitar el siguiente bloque. En pistas estándar de 128–160 kbps esto coincide con los 28–30 segundos de reproducción."
        },
        {
          type: "heading",
          id: "estrategia",
          text: "Estrategia de resolución en 5 capas"
        },
        {
          type: "steps",
          items: [
            "Sonda preventiva en 1 MiB: verifica la URL antes de comprometer la reproducción cuando aplica.",
            "Selección de pista original: filtra manifiestos HLS por acont=original evitando pistas dobladas o incorrectas.",
            "Promoción automática a HLS AAC: prefiere flujos resilientes itag 234 (alta) e itag 233 (estándar) según la calidad elegida.",
            "Cascada multi-cliente aislada: recorre VISIONOS -> IOS -> IOS_PRODUCER -> ANDROID con visitorData aislado y respaldo automático a pistas de estudio (ATV) si un video exige sesión.",
            "Chunked DataSource y failover en caliente: GooglevideoChunkedDataSource solicita bloques con &range= sin header Range duplicado; ante un error 403 o 416, QueuePlaybackManager renegocia un stream nuevo preservando la posición exacta."
          ]
        },
        {
          type: "callout",
          variant: "info",
          title: "Caché progresiva dedicada",
          text: "AudioDiskCache mantiene un SimpleCache LRU de 256 MB para reducir re-descargas y acelerar repeticiones inmediatas."
        }
      ]
    },
    {
      id: "mapa-estado",
      group: "Arquitectura Técnica",
      icon: "⊞",
      title: "Mapa de Estado (Providers & Stores)",
      lead: "Referencia rápida y filtrable de los 16 ViewModels, gestores y servicios principales documentados en YTMA.",
      blocks: [
        {
          type: "state-table",
          headers: ["Provider / Store", "Estado expuesto", "Servicios que consume", "Vistas que lo usan"],
          rows: [
            ["HomeViewModel", "StateFlow<HomeUiState> (chips, shelves, carga, error)", "MusicRepository.getHomeFeed", "YtmaRootScreen, HomeScreen"],
            ["SearchViewModel", "StateFlow<SearchUiState> (query, filtro, sugerencias, recientes, resultados)", "MusicRepository, SecureSessionStore", "YtmaRootScreen, SearchScreen"],
            ["CollectionViewModel", "StateFlow<CollectionUiState> (álbum/playlist remota o local, carga, error)", "MusicRepository.getCollection / getLocalPlaylist", "YtmaRootScreen, CollectionScreen"],
            ["ArtistViewModel", "StateFlow<ArtistUiState> (cabecera, top canciones, álbumes, sencillos, radio)", "MusicRepository.getArtistDetail", "YtmaRootScreen, ArtistScreen"],
            ["LibraryViewModel", "StateFlow<LibraryUiState> (favoritos, listas, dispositivo, recap, respaldo, preferencias)", "MusicRepository, SecureSessionStore, AudioOfflineStore, DeviceAudioScanner", "YtmaRootScreen, LibraryScreen, AccountSettingsSheet, RecapSheet"],
            ["PlayerViewModel", "StateFlow<PlaybackState> (cola, Gapless, Crossfade, velocidad/tono, silencios, offline)", "QueuePlaybackManager", "YtmaRootScreen, MiniPlayerBar, NowPlayingScreen, QueueBottomSheet, AudioTuningSheet"],
            ["QueuePlaybackManager", "MutableStateFlow<PlaybackState> + Gapless/Crossfade/failover/sesión", "MusicRepository, AudioOfflineStore, LastSessionStore, NetworkMonitor, AudioEqualizerController, YtmaWidgetProvider", "PlayerViewModel, PlaybackService, QueuePreloader, PlaybackExtrasCoordinator"],
            ["AudioOfflineStore", "StateFlow<List<DownloadedTrack>>, activeProgress, preloadedIds", "MusicRepository, StreamFileDownloader, DeviceAudioScanner, NetworkMonitor", "LibraryViewModel, QueuePlaybackManager, QueuePreloader"],
            ["QueuePreloader", "Pre-descarga temporal LRU actual + 4 pistas (respeta Solo Wi-Fi)", "QueuePlaybackManager, AudioOfflineStore, NetworkMonitor, SecureSessionStore", "AppContainer, YtmaRootScreen"],
            ["NetworkMonitor", "StateFlow<Boolean> (isOnline, isWifiConnected)", "ConnectivityManager", "QueuePlaybackManager, QueuePreloader, AudioOfflineStore"],
            ["AudioEqualizerController", "StateFlow<EqualizerUiState> (bandas, preset, graves, Virtualizer 3D, ruta activa, normalización)", "Equalizer, BassBoost, Virtualizer, LoudnessEnhancer, AudioDeviceCallback, SecureSessionStore", "PlaybackService, QueuePlaybackManager, EqualizerBottomSheet"],
            ["AudioBeatMonitor", "StateFlow<Float> (bassEnergy), StateFlow<List<Float>> (waveBands 16 barras)", "BeatAnalyzerAudioProcessor (PCM16 en PlaybackService)", "NowPlayingScreen, SwipeableCoverPager, AuroraBackdrop, AudioWaveVisualizer"],
            ["DisplayRefreshRateController", "Modo de pantalla (AUTO / MAX_HIGH 90-144 Hz / BATTERY_60)", "WindowManager / Display.supportedModes", "YtmaRootScreen, OledSaverOverlay"],
            ["AppUpdateManager", "StateFlow<AppUpdateInfo?>, checkStatusMessage", "GitHub Releases API (Angel-Gil/YTMA), NotificationManagerCompat", "AppContainer, YtmaRootScreen, UpdateAvailableDialog, AccountSettingsSheet"],
            ["PlaybackExtrasCoordinator", "StateFlow<PlaybackExtrasState> (letras + offset, SponsorBlock, Favoritos, avisos)", "MusicRepository, SecureSessionStore, QueuePlaybackManager", "YtmaRootScreen, NowPlayingScreen, KaraokeLyricsView"],
            ["PlaybackService", "MediaLibraryService (Android Auto + BluetoothResumeReceiver)", "QueuePlaybackManager, AudioEqualizerController, MusicRepository", "Sistema Android, Android Auto, YtmaWidgetProvider"]
          ]
        }
      ]
    },
    {
      id: "compilacion",
      group: "Desarrollo y Despliegue",
      icon: "⌘",
      title: "Compilación desde Código Fuente",
      lead: "Cómo ejecutar las pruebas unitarias del núcleo Rust y compilar los APKs debug/release firmados con R8.",
      blocks: [
        {
          type: "heading",
          id: "herramientas",
          text: "Requisitos previos"
        },
        {
          type: "list",
          items: [
            "Rust estable con el target aarch64-linux-android instalado.",
            "JDK 17 configurado en JAVA_HOME.",
            "Android SDK 35 y NDK 28.2.13676358.",
            "Gradle 8.14 (incluido mediante el wrapper en android/gradlew.bat)."
          ]
        },
        {
          type: "heading",
          id: "comandos-build",
          text: "Pruebas y generación de APK"
        },
        {
          type: "code",
          lang: "powershell",
          label: "Tests Rust y compilación Android",
          code: "# Ejecutar tests del core Rust\ncargo test -p ytm-core\n\n# Compilar y probar Android (Windows PowerShell)\ncd android\n.\\gradlew.bat testDebugUnitTest assembleDebug assembleRelease"
        },
        {
          type: "heading",
          id: "firma-release",
          text: "Configuración de firma release"
        },
        {
          type: "paragraph",
          text: "Crea el archivo android/keystore.properties (ignorado automáticamente por Git) con las credenciales de tu keystore local antes de ejecutar assembleRelease:"
        },
        {
          type: "code",
          lang: "properties",
          label: "android/keystore.properties (no versionar)",
          code: "storeFile=ytma-release.jks\nstorePassword=TU_PASSWORD\nkeyAlias=ytma_release\nkeyPassword=TU_PASSWORD"
        },
        {
          type: "callout",
          variant: "warning",
          title: "Seguridad de credenciales",
          text: "Nunca subas android/keystore.properties ni archivos *.jks/*.keystore al repositorio. Ambos patrones ya están excluidos en .gitignore."
        }
      ]
    },
    {
      id: "despliegue-firebase",
      group: "Desarrollo y Despliegue",
      icon: "▲",
      title: "Despliegue en Firebase Hosting",
      lead: "Esta web está lista para publicarse en Firebase Hosting sin necesidad de Node build steps ni bundlers: solo HTML, CSS y JavaScript puro dentro de web/public/.",
      blocks: [
        {
          type: "heading",
          id: "firebase-archivos",
          text: "Configuración ya incluida"
        },
        {
          type: "list",
          items: [
            "web/firebase.json: define hosting.public = 'public', cleanUrls: true (/docs sin .html), cabeceras de seguridad (nosniff, SAMEORIGIN, Referrer-Policy) y caché óptimo para CSS/JS/SVG.",
            "web/.firebaserc: plantilla lista para colocar el ID de tu proyecto de Firebase.",
            "web/public/404.html: página personalizada de error servida automáticamente ante rutas inexistentes."
          ]
        },
        {
          type: "heading",
          id: "firebase-pasos",
          text: "Publicar en 4 pasos"
        },
        {
          type: "code",
          lang: "powershell",
          label: "Instalar Firebase CLI y desplegar web/",
          code: "# 1. Instalar Firebase CLI (requiere Node.js)\nnpm install -g firebase-tools\n\n# 2. Iniciar sesión con tu cuenta de Google\nfirebase login\n\n# 3. Vincular tu proyecto de Firebase (o editar web/.firebaserc)\ncd web\nfirebase use --add\n\n# 4. Publicar el sitio en Firebase Hosting\nfirebase deploy --only hosting"
        },
        {
          type: "callout",
          variant: "tip",
          title: "Actualizar el proyecto por defecto",
          text: "Si prefieres editar el archivo manualmente, reemplaza 'tu-proyecto-firebase' dentro de web/.firebaserc por el Project ID exacto de tu consola de Firebase."
        },
        {
          type: "heading",
          id: "firebase-custom-domain",
          text: "Dominio personalizado y preview channels"
        },
        {
          type: "paragraph",
          text: "Antes de publicar en producción puedes probar un canal temporal con firebase hosting:channel:deploy preview. Para usar tu propio dominio, agrégalo desde Firebase Console → Hosting → Add custom domain; el certificado SSL se emite automáticamente."
        }
      ]
    },
    {
      id: "changelog",
      group: "Historial de Versiones",
      icon: "⏱",
      title: "Registro de Cambios",
      lead: "Evolución completa de YTMA desde el primer corte nativo en Rust hasta la experiencia 120 Hz con Beat Pulse y esta web de documentación.",
      blocks: [
        {
          type: "timeline",
          items: [
            {
              version: "Web 1.0",
              date: "2026-12-27",
              title: "Web de presentación y documentación para Firebase Hosting",
              text: "Sitio estático modular en web/public/ con landing interactiva (mockup con Beat Pulse y tema AMOLED), documentación navegable con búsqueda en vivo, tabla filtrable de 16 Providers/Stores, bloques de código copiables y configuración lista para Firebase Hosting."
            },
            {
              version: "v0.2.0",
              date: "2026-12-25",
              title: "Motor 120 Hz, Beat Pulse PCM, Aurora GPU, Autoplay, Virtualizer y AMOLED",
              text: "Alta tasa de refresco nativa (90/120/144 Hz, 60 Hz en OLED Saver), analizador PCM16 pasa-bajos para portada reactiva al bajo, fondo Aurora GPU, visualizador de ondas, letras karaoke 120 Hz, micro-fade 120 ms, Autoplay infinito, Virtualizer 3D, perfiles EQ automáticos por salida y tema negro puro AMOLED global."
            },
            {
              version: "v0.1.x",
              date: "2026-12-25",
              title: "Enlaces compartibles clicables en WhatsApp",
              text: "Botón Compartir independiente en la barra superior con enlace original de YouTube Music y enlace HTTPS https://angel-gil.github.io/YTMA/?v=<videoId> compatible con el intent-filter de la app."
            },
            {
              version: "v0.1.x",
              date: "2026-12-24",
              title: "Crossfade ping-pong A/B real sin cortes y fix de horizontal/PNG",
              text: "Doble ExoPlayer con intercambio atómico sin re-buffering ni reinicio a 0:00, menú desplegable de sincronización de letras (-5 s a +5 s), ajuste responsive en horizontal donde la letra reemplaza portada/título y tarjeta PNG rediseñada."
            },
            {
              version: "v0.1.x",
              date: "2026-12-24",
              title: "Fases 1–4 completas y diseño responsive tablet/horizontal",
              text: "Cascada exacta de letras sin NetEase, Gapless + Crossfade, LoudnessEnhancer, velocidad/tono/salto de silencios, restauración de sesión, NavigationRail + reproductor 2 paneles, búsqueda inteligente, página de Artista, respaldo JSON, música local, Android Auto, widget y Recap local."
            },
            {
              version: "v0.1.0",
              date: "2026-12-24",
              title: "Gestor de actualizaciones GitHub, fix de descargas y README",
              text: "Cascada MediaStore (Música/YTMA → Descargas/YTMA → almacenamiento interno), AppUpdateManager contra Releases de Angel-Gil/YTMA y documentación inicial para GitHub."
            },
            {
              version: "v0.1.0-beta",
              date: "2026-12-23",
              title: "Ecualizador real, MP3/M4A paralelos, lofty y protector OLED",
              text: "Ecualizador de 5 bandas + BassBoost, descargas paralelas con porcentaje %, transcodificación MP3 con shine-rs, metadatos Deezer/iTunes con lofty 0.26, pre-descarga actual + 4 pistas, modo sin cuenta, listas locales, SwipeableCoverPager y protector anti-quemado OLED."
            },
            {
              version: "MVP",
              date: "2026-12-22",
              title: "Primer corte Android anti-corte de 30 s (UniFFI + Compose + Media3)",
              text: "Núcleo Rust ytm-core con sonda en 1 MiB, HLS acont=original, cascada VISIONOS → IOS → ANDROID → IOS_PRODUCER, GooglevideoChunkedDataSource, autenticación opcional AES-256-GCM en Keystore, SponsorBlock SHA-256, caché 256 MB y carátulas HD."
            }
          ]
        }
      ]
    }
  ];
})();
