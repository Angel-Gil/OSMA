package com.ytma.app.data.cast

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.domain.model.StreamInfo
import com.ytma.app.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI

data class DlnaCastDevice(
    val id: String,
    val friendlyName: String,
    val host: String,
    val port: Int,
    val controlPath: String,
    val locationUrl: String
)

data class CastUiState(
    val isScanning: Boolean = false,
    val devices: List<DlnaCastDevice> = emptyList(),
    val connectedDevice: DlnaCastDevice? = null,
    val isCasting: Boolean = false,
    val statusMessage: String? = null
)

/**
 * Utilidades puras de protocolo SSDP / UPnP AVTransport (probables en JVM).
 */
object DlnaProtocolParser {
    private val IPV4_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val LOCATION_REGEX = Regex("(?im)^location\\s*:\\s*(http://\\S+)\\s*$")
    private val FRIENDLY_NAME_REGEX = Regex("<friendlyName[^>]*>(.*?)</friendlyName>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val SERVICE_BLOCK_REGEX = Regex("<service[^>]*>(.*?)</service>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val SERVICE_TYPE_REGEX = Regex("<serviceType[^>]*>(.*?)</serviceType>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val CONTROL_URL_REGEX = Regex("<controlURL[^>]*>(.*?)</controlURL>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    fun isPrivateLanHost(host: String): Boolean {
        val match = IPV4_REGEX.matchEntire(host.trim()) ?: return false
        val octets = match.groupValues.drop(1).map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val (a, b) = octets[0] to octets[1]
        return a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168)
    }

    fun extractSsdpLocation(rawPacket: String): String? =
        LOCATION_REGEX.find(rawPacket)?.groupValues?.getOrNull(1)?.trim()

    fun parseDeviceDescription(locationUrl: String, xml: String): DlnaCastDevice? {
        val baseUri = runCatching { URI(locationUrl) }.getOrNull() ?: return null
        val host = baseUri.host ?: return null
        if (!isPrivateLanHost(host)) return null
        val port = if (baseUri.port > 0) baseUri.port else 80

        val friendlyName = FRIENDLY_NAME_REGEX.find(xml)
            ?.groupValues?.getOrNull(1)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Dispositivo DLNA ($host)"

        val controlUrlRaw = SERVICE_BLOCK_REGEX.findAll(xml)
            .map { it.groupValues[1] }
            .firstOrNull { block ->
                val type = SERVICE_TYPE_REGEX.find(block)?.groupValues?.getOrNull(1).orEmpty()
                type.contains("AVTransport", ignoreCase = true)
            }
            ?.let { block -> CONTROL_URL_REGEX.find(block)?.groupValues?.getOrNull(1)?.trim() }
            ?.takeIf { it.isNotEmpty() }
            ?: return null

        val controlPath = if (controlUrlRaw.startsWith("http://", ignoreCase = true)) {
            val resolved = runCatching { URI(controlUrlRaw) }.getOrNull() ?: return null
            val path = resolved.rawPath.orEmpty().ifEmpty { "/" }
            if (resolved.rawQuery != null) "$path?${resolved.rawQuery}" else path
        } else if (controlUrlRaw.startsWith("/")) {
            controlUrlRaw
        } else {
            val baseDir = baseUri.rawPath.orEmpty().substringBeforeLast('/', "")
            "$baseDir/$controlUrlRaw"
        }

        return DlnaCastDevice(
            id = "$host:$port$controlPath",
            friendlyName = friendlyName,
            host = host,
            port = port,
            controlPath = controlPath,
            locationUrl = locationUrl
        )
    }

    fun buildSetAvTransportSoap(mediaUrl: String, title: String, artist: String): String {
        val safeUrl = escapeXml(mediaUrl)
        val didl = escapeXml(
            """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="-1" restricted="1"><dc:title>${escapeXml(title)}</dc:title><dc:creator>${escapeXml(artist)}</dc:creator><upnp:class>object.item.audioItem.musicTrack</upnp:class><res protocolInfo="http-get:*:audio/mpeg:*">$safeUrl</res></item></DIDL-Lite>"""
        )
        return """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
      <InstanceID>0</InstanceID>
      <CurrentURI>$safeUrl</CurrentURI>
      <CurrentURIMetaData>$didl</CurrentURIMetaData>
    </u:SetAVTransportURI>
  </s:Body>
</s:Envelope>"""
    }

    fun buildSimpleTransportSoap(action: String): String =
        """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:$action xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
      <InstanceID>0</InstanceID>${if (action == "Play") "\n      <Speed>1</Speed>" else ""}
    </u:$action>
  </s:Body>
</s:Envelope>"""

    fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}

/**
 * Descubre y controla dispositivos DLNA/UPnP MediaRenderer exclusivamente en la red Wi-Fi privada
 * (RFC1918) mediante sockets TCP directos, manteniendo `usesCleartextTraffic="false"`.
 */
class DlnaCastController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scanJob: Job? = null

    private val _state = MutableStateFlow(CastUiState())
    val state: StateFlow<CastUiState> = _state.asStateFlow()

    fun scanDevices() {
        scanJob?.cancel()
        scanJob = scope.launch {
            _state.update { it.copy(isScanning = true, statusMessage = null) }
            val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val multicastLock = wifiManager?.createMulticastLock("ytma_dlna_ssdp")?.apply {
                setReferenceCounted(false)
            }
            val foundLocations = linkedSetOf<String>()
            try {
                runCatching { multicastLock?.acquire() }
                discoverLocations(foundLocations)
            } catch (error: Exception) {
                Log.w(PlaybackConstants.LOG_TAG, "Error en escaneo SSDP DLNA", error)
                _state.update { it.copy(statusMessage = "No se pudo escanear la red Wi-Fi.") }
            } finally {
                runCatching {
                    if (multicastLock?.isHeld == true) multicastLock.release()
                }
            }

            val devices = foundLocations.mapNotNull { location ->
                val xml = fetchLanHttpGet(location) ?: return@mapNotNull null
                DlnaProtocolParser.parseDeviceDescription(location, xml)
            }.distinctBy { it.id }

            _state.update { current ->
                current.copy(
                    isScanning = false,
                    devices = devices,
                    statusMessage = if (devices.isEmpty()) {
                        "No se encontraron altavoces o TVs DLNA en esta red Wi-Fi."
                    } else {
                        current.statusMessage
                    }
                )
            }
        }
    }

    fun castStream(
        device: DlnaCastDevice,
        track: Track,
        streamInfo: StreamInfo,
        onCastStarted: () -> Unit = {}
    ) {
        if (streamInfo.url.startsWith("file://") || streamInfo.url.startsWith("content://")) {
            _state.update {
                it.copy(statusMessage = "DLNA solo transmite pistas en streaming. Para archivos locales usa Bluetooth o Cast del sistema.")
            }
            return
        }
        scope.launch {
            _state.update { it.copy(statusMessage = "Conectando con ${device.friendlyName}…") }
            val setUriBody = DlnaProtocolParser.buildSetAvTransportSoap(
                mediaUrl = streamInfo.url,
                title = track.title,
                artist = track.artistDisplay
            )
            val setStatus = sendSoapAction(device, "SetAVTransportURI", setUriBody)
            if (setStatus !in 200..299) {
                _state.update { it.copy(statusMessage = "El dispositivo rechazó la pista (HTTP $setStatus).") }
                return@launch
            }
            val playStatus = sendSoapAction(device, "Play", DlnaProtocolParser.buildSimpleTransportSoap("Play"))
            if (playStatus in 200..299) {
                _state.update {
                    it.copy(
                        connectedDevice = device,
                        isCasting = true,
                        statusMessage = "Reproduciendo en ${device.friendlyName}"
                    )
                }
                onCastStarted()
            } else {
                _state.update { it.copy(statusMessage = "No se pudo iniciar la reproducción (HTTP $playStatus).") }
            }
        }
    }

    fun sendPlay() {
        val device = _state.value.connectedDevice ?: return
        scope.launch {
            val status = sendSoapAction(device, "Play", DlnaProtocolParser.buildSimpleTransportSoap("Play"))
            if (status in 200..299) _state.update { it.copy(isCasting = true, statusMessage = "Reproduciendo en ${device.friendlyName}") }
        }
    }

    fun sendPause() {
        val device = _state.value.connectedDevice ?: return
        scope.launch {
            val status = sendSoapAction(device, "Pause", DlnaProtocolParser.buildSimpleTransportSoap("Pause"))
            if (status in 200..299) _state.update { it.copy(isCasting = false, statusMessage = "Pausado en ${device.friendlyName}") }
        }
    }

    fun sendStopAndDisconnect() {
        val device = _state.value.connectedDevice
        _state.update { it.copy(connectedDevice = null, isCasting = false, statusMessage = null) }
        if (device != null) {
            scope.launch {
                sendSoapAction(device, "Stop", DlnaProtocolParser.buildSimpleTransportSoap("Stop"))
            }
        }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    fun release() {
        scanJob?.cancel()
        scope.cancel()
    }

    private fun discoverLocations(foundLocations: MutableSet<String>) {
        val message = buildString {
            append("M-SEARCH * HTTP/1.1\r\n")
            append("HOST: $SSDP_MULTICAST_HOST:$SSDP_PORT\r\n")
            append("MAN: \"ssdp:discover\"\r\n")
            append("MX: 2\r\n")
            append("ST: $SSDP_SEARCH_TARGET\r\n")
            append("\r\n")
        }.toByteArray(Charsets.UTF_8)

        DatagramSocket().use { socket ->
            socket.soTimeout = SOCKET_READ_TIMEOUT_MS
            val group = InetAddress.getByName(SSDP_MULTICAST_HOST)
            socket.send(DatagramPacket(message, message.size, group, SSDP_PORT))
            val deadline = System.currentTimeMillis() + SCAN_WINDOW_MS
            val buffer = ByteArray(4096)
            while (System.currentTimeMillis() < deadline) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val response = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val location = DlnaProtocolParser.extractSsdpLocation(response) ?: continue
                    val host = runCatching { URI(location).host }.getOrNull() ?: continue
                    if (DlnaProtocolParser.isPrivateLanHost(host)) {
                        foundLocations.add(location)
                    }
                } catch (_: SocketTimeoutException) {
                    break
                }
            }
        }
    }

    private fun fetchLanHttpGet(urlString: String): String? {
        val uri = runCatching { URI(urlString) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        if (!DlnaProtocolParser.isPrivateLanHost(host)) return null
        val port = if (uri.port > 0) uri.port else 80
        val path = uri.rawPath.orEmpty().ifEmpty { "/" } + (uri.rawQuery?.let { "?$it" }.orEmpty())
        val request = "GET $path HTTP/1.1\r\nHost: $host:$port\r\nConnection: close\r\n\r\n"
        return runCatching {
            val rawResponse = exchangeTcpHttp(host, port, request.toByteArray(Charsets.UTF_8))
            val splitIdx = rawResponse.indexOf("\r\n\r\n")
            if (splitIdx >= 0) rawResponse.substring(splitIdx + 4) else rawResponse
        }.getOrNull()
    }

    private fun sendSoapAction(device: DlnaCastDevice, action: String, soapXml: String): Int {
        if (!DlnaProtocolParser.isPrivateLanHost(device.host)) return -1
        val bodyBytes = soapXml.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("POST ${device.controlPath} HTTP/1.1\r\n")
            append("Host: ${device.host}:${device.port}\r\n")
            append("Content-Type: text/xml; charset=\"utf-8\"\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("SOAPACTION: \"urn:schemas-upnp-org:service:AVTransport:1#$action\"\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        return runCatching {
            val response = exchangeTcpHttp(device.host, device.port, headers + bodyBytes)
            val statusLine = response.lineSequence().firstOrNull().orEmpty()
            statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: -1
        }.getOrDefault(-1)
    }

    private fun exchangeTcpHttp(host: String, port: Int, payload: ByteArray): String {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), SOCKET_CONNECT_TIMEOUT_MS)
            socket.soTimeout = SOCKET_READ_TIMEOUT_MS
            socket.getOutputStream().apply {
                write(payload)
                flush()
            }
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            val input = socket.getInputStream()
            while (output.size() < MAX_HTTP_RESPONSE_BYTES) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
            }
            return output.toString(Charsets.UTF_8.name())
        }
    }

    companion object {
        private const val SSDP_MULTICAST_HOST = "239.255.255.250"
        private const val SSDP_PORT = 1900
        private const val SSDP_SEARCH_TARGET = "urn:schemas-upnp-org:device:MediaRenderer:1"
        private const val SCAN_WINDOW_MS = 2_500L
        private const val SOCKET_CONNECT_TIMEOUT_MS = 2_500
        private const val SOCKET_READ_TIMEOUT_MS = 2_500
        private const val MAX_HTTP_RESPONSE_BYTES = 128 * 1024
    }
}
