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
- **Modo Wi-Fi Fibra automático (con protección térmica y de CPU):** al conectarse a un **Wi-Fi rápido y no medido** (`≥ 50 Mbps` sin ahorro de batería ni sobrecalentamiento), OSMA acelera automáticamente la red con descargas multi-pista (hasta 3 en paralelo), conexiones `keep-alive`, read-ahead de 1 bloque (`900 KB`), ventana ampliada a 8 canciones precargadas, caché adaptativo de **512 MB** y pre-carga ligera de portadas/letras. Las tareas pesadas de CPU (MP3/etiquetado) permanecen **serializadas en 1 solo hilo con prioridad baja** y el modo se desactiva solo si la red es medida/lenta o sube la temperatura (`THERMAL_STATUS_MODERATE`+).
- **Descargas rápidas (`MP3` / `M4A`) con metadatos completos:**
  - Descarga paralela (4 bloques progresivos / 5 segmentos HLS) con barra y porcentaje `%` visible también dentro del reproductor.
  - Selector de formato (**MP3** real vía codificador puro Rust `shine-rs`, o **M4A** sin recodificar) y calidad (`Alta`, `Estándar`, `Ahorro`) con opción *"Usar siempre"*.
  - Enriquecimiento automático desde **Deezer**, **iTunes** y **Letras** con etiquetado [`lofty`](https://crates.io/crates/lofty) (título, colaboradores, álbum, género, año, ISRC, BPM, letra y portada 1000×1000) usando el formato `"Nombre Canción - Artista, Colaboradores"`.
  - Destino configurable: `Música/OSMA` (con respaldo automático a `Descargas/OSMA` o carpeta de app en dispositivos restrictivos) o carpeta personalizada mediante SAF.
- **Ecualizador DSP real:** 5 bandas (`60 Hz`–`14 kHz`), presets (*Plano, Bajos, Latino, Pop, Rock, Voces, Acústico*) y refuerzo de graves (`BassBoost`).
- **Experiencia visual:** paleta ambiental multi-color extraída de la portada, carátulas HD, cambio de canción deslizando la portada (`HorizontalPager`), letras **karaoke** (TTML / Rich-LRC / LRC) con salto por línea, **SponsorBlock** anónimo y **protector de pantalla OLED/AMOLED** anti-quemado.
- **Gestor de actualizaciones:** al abrir la app desde cero consulta [GitHub Releases](https://github.com/Angel-Gil/OSMA/releases) y envía notificación + diálogo si existe una versión superior (por ejemplo `v0.1.1` frente a `v0.1.0`).

## Consumo real de datos y batería

Todas las cifras provienen de **mediciones directas reales** (sin valores estimados ni inventados).

### Consumo de datos por hora de audio
Medición directa sobre **10 pistas reales de YouTube Music** (`2,631 s` = `43 min 51 s`) mediante los perfiles InnerTube de OSMA y segmentos HLS (`234`/`233`):

| Modo | Formato real | Bitrate medido | Audio puro / hora | Con pre-descarga (4 pistas) + portadas/API |
| :--- | :--- | :--- | :--- | :--- |
| **Alta (`HIGH`)** | Opus VBR (`itag 251`) / HLS `234` | `128.8 kbps` (`122.7–134.0`) · HLS `130.8 kbps` | **`57.94 MB/h`** (`55.25 MiB/h`, `0.058 GB/h`) · HLS `58.87 MB/h` | `~72–76 MB/h` (`~0.074 GB/h`) |
| **Estándar / Medio (`NORMAL`)** | AAC-LC (`itag 140`) | `129.5 kbps` (CBR) | **`58.29 MB/h`** (`55.59 MiB/h`, `0.058 GB/h`) | `~72–76 MB/h` (`~0.074 GB/h`) |
| **Ahorro de datos (`LOW`)** | HE-AAC (`itag 139`) / HLS `233` | `48.8 kbps` (CBR) · HLS `49.7 kbps` | **`21.98 MB/h`** (`20.96 MiB/h`, `0.022 GB/h`) · HLS `22.35 MB/h` | `~29–32 MB/h` (`~0.030 GB/h`) |

> - **Opus `251` vs AAC `140`:** ambos consumen prácticamente los mismos MB/h (~58 MB/h), pero Opus ofrece mayor fidelidad perceptual a ~129 kbps.
> - **Ahorro real:** el modo **Ahorro de datos** reduce **`62.1%`** del consumo de audio puro frente a Alta/Estándar.
> - Las canciones ya reproducidas o descargadas quedan cacheadas en `SimpleCache` (256 MB) / `Música/OSMA` y **no vuelven a consumir datos**.

### Consumo real de batería por hora
Medición directa vía `adb shell dumpsys batterystats` para `com.osma.app` (`UID u0a558`) en dispositivo real **`2412DPC0AG`** (Android 17, capacidad aprendida real **`5,129 mAh`** / nominal `5,436 mAh`, `AudioTrack` `FLAG_DEEP_BUFFER` a `48 kHz`, Wi-Fi 5 GHz):

| Escenario | Medición directa (`batterystats`) | Consumo / hora | % batería / hora (`5,129 mAh` real) | % batería / hora (`5,436 mAh` nominal) |
| :--- | :--- | :--- | :--- | :--- |
| **Segundo plano (`fgs`, pantalla apagada)** | `3.13 mAh` en `2m 35s` (`cpu: 1.92` + `audio: 1.21 mAh`) | **`72.7 mAh/h`** | **`1.42 %/h`** | `1.34 %/h` |
| **Primer plano — solo app OSMA (`fg`, sin pantalla)** | `47.5 mAh` en `21m 23s` (`cpu: 36.0` + `audio: 11.4` + `wifi: 0.045 mAh`) | **`133.3 mAh/h`** | **`2.60 %/h`** | `2.45 %/h` |
| **Primer plano — total con pantalla encendida** | App (`133.3 mAh/h`) + pantalla promedio del ciclo (`3,176 mAh` en `9h 22m 24s` = `338.8 mAh/h`) | **`~472.1 mAh/h`** | **`~9.21 %/h`** | `~8.68 %/h` |

> *Nota:* la muestra de segundo plano corresponde a una sesión corta (`2m 35s`) medida directamente del contador del sistema; en sesiones largas con **Modo AMOLED puro** y **Protector OLED** activo el gasto total con pantalla baja de forma significativa.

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
2. Descarga `OSMA.apk` de la última versión (actualmente `0.3.0`). Opcionalmente verifica su integridad con `OSMA.apk.sha256`.
3. Instálalo en tu teléfono Android (`arm64-v8a`, Android 8.0 o superior) habilitando orígenes desconocidos. Las futuras actualizaciones se descargan e instalan desde el **actualizador in-app** con verificación SHA-256 automática.

> **Nota:** la versión `debug` y la versión `release` usan firmas distintas. Si instalaste antes una versión `debug`, desinstálala primero antes de instalar `OSMA.apk`.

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
