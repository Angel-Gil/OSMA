# OSMA

Cliente nativo de **YouTube Music** para Android (`arm64-v8a`) construido con un core en **Rust** (`ytm-core`), puente **UniFFI**, interfaz en **Jetpack Compose Material 3** y motor de reproducción en segundo plano con **AndroidX Media3**. Inspirado en [ytm-rs](https://github.com/grapedjuice/ytm-rs) y diseñado para reproducir música sin cortes a ~30 segundos, funcionar 100% sin cuenta y ofrecer descargas etiquetadas de alta calidad.

![Plataforma](https://img.shields.io/badge/Android-8.0%2B%20(arm64--v8a)-3DDC84?logo=android&logoColor=white)
![Rust](https://img.shields.io/badge/Core-Rust%20%2B%20UniFFI%200.29-000000?logo=rust)
![Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4?logo=jetpackcompose&logoColor=white)
![Licencia](https://img.shields.io/badge/Licencia-GPL--3.0-blue)

## Características principales

- **Reproducción continua sin corte de 30 s:** sonda preventiva en `1 MiB`, selección de pista de audio original (`acont=original`), promoción automática a HLS AAC (`itag 234`/`233`) y cascada multi-cliente (`VISIONOS → IOS → IOS_PRODUCER → ANDROID`) con failover en caliente ante HTTP `403`/`416`.
- **100% sin cuenta (opcional):** Favoritos (`♥`), listas personalizadas, historial y descargas se guardan localmente en el dispositivo sin necesidad de iniciar sesión en Google. También incluye respaldo automático a versiones de estudio (`ATV`) cuando un video musical exige sesión.
- **Inicio de sesión opcional simplificado:** flujo `WebView` con barra de progreso, instrucciones y botón **Conectar** cifrado con **AES-256-GCM** en Android Keystore.
- **Pre-descarga inteligente y modo offline:** pre-descarga temporalmente la **canción actual + las 4 siguientes**, hace *hot-swap* automático a copia local si se pierde internet y muestra un banner indicando qué canciones seguirán sin cortes hasta recuperar la conexión.
- **Descargas rápidas (`MP3` / `M4A`) con metadatos completos:**
  - Descarga paralela (4 bloques progresivos / 5 segmentos HLS) con barra y porcentaje `%` visible también dentro del reproductor.
  - Selector de formato (**MP3** real vía codificador puro Rust `shine-rs`, o **M4A** sin recodificar) y calidad (`Alta`, `Estándar`, `Ahorro`) con opción *"Usar siempre"*.
  - Enriquecimiento automático desde **Deezer**, **iTunes** y **Letras** con etiquetado [`lofty`](https://crates.io/crates/lofty) (título, colaboradores, álbum, género, año, ISRC, BPM, letra y portada 1000×1000) usando el formato `"Nombre Canción - Artista, Colaboradores"`.
  - Destino configurable: `Música/OSMA` (con respaldo automático a `Descargas/OSMA` o carpeta de app en dispositivos restrictivos) o carpeta personalizada mediante SAF.
- **Ecualizador DSP real:** 5 bandas (`60 Hz`–`14 kHz`), presets (*Plano, Bajos, Latino, Pop, Rock, Voces, Acústico*) y refuerzo de graves (`BassBoost`).
- **Experiencia visual:** paleta ambiental multi-color extraída de la portada, carátulas HD, cambio de canción deslizando la portada (`HorizontalPager`), letras **karaoke** (TTML / Rich-LRC / LRC) con salto por línea, **SponsorBlock** anónimo y **protector de pantalla OLED/AMOLED** anti-quemado.
- **Gestor de actualizaciones:** al abrir la app desde cero consulta [GitHub Releases](https://github.com/Angel-Gil/OSMA/releases) y envía notificación + diálogo si existe una versión superior (por ejemplo `v0.1.1` frente a `v0.1.0`).

## Arquitectura

```mermaid
flowchart LR
    UI["Compose UI (Material 3)"] --> VM["ViewModels / StateFlow"]
    VM --> Media["Media3 ExoPlayer + Equalizer + OfflineStore"]
    VM --> Repo["MusicRepository"]
    Repo --> FFI["UniFFI 0.29 (libytm_ffi.so)"]
    FFI --> Core["ytm-core (Rust: InnerTube, shine-rs, lofty)"]
```

- `crates/ytm-core/`: clientes InnerTube, resolutor anti-corte, biblioteca local, historial, letras, SponsorBlock, metadatos Deezer/iTunes, tagger `lofty` y codificador MP3 `shine-rs`.
- `crates/ytm-ffi/`: bindings UniFFI 0.29 para Kotlin/Android.
- `android/`: aplicación nativa Kotlin/Compose (`minSdk 26`, `targetSdk 35`, `arm64-v8a`).

## Descarga e instalación

1. Ve a la sección de [**Releases**](https://github.com/Angel-Gil/OSMA/releases).
2. Descarga el archivo `app-release.apk` de la última versión (ej. `v0.1.0`).
3. Instálalo en tu teléfono Android (`arm64-v8a`, Android 8.0 o superior) habilitando orígenes desconocidos.

> **Nota:** la versión `debug` y la versión `release` usan firmas distintas. Si instalaste antes una versión `debug`, desinstálala primero antes de instalar `app-release.apk`.

## Compilación desde código fuente

Requisitos:
- **Rust** estable con target `aarch64-linux-android`
- **JDK 17** (`JAVA_HOME`)
- **Android SDK 35** y **NDK 28.2.13676358**
- **Gradle 8.14** (incluido vía wrapper)

```bash
# Ejecutar tests del core Rust
cargo test -p ytm-core

# Compilar APK debug y release
cd android
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

Para firmar `app-release.apk`, crea `android/keystore.properties` (ignorado por Git):

```properties
storeFile=osma-release.jks
storePassword=TU_PASSWORD
keyAlias=osma_release
keyPassword=TU_PASSWORD
```

## Créditos y licencia

- Basado en la investigación de protocolos de [grapedjuice/ytm-rs](https://github.com/grapedjuice/ytm-rs).
- Distribuido bajo licencia **GPL-3.0-only**.
