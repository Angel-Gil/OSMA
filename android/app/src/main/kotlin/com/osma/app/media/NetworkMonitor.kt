package com.osma.app.media

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.osma.app.constants.PlaybackConstants
import com.osma.app.domain.model.BandwidthProfile
import com.osma.app.domain.model.BandwidthTurboPolicy
import com.osma.app.domain.model.NetworkSpeedSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Supervisa conectividad real a internet para informar qué pistas seguirán sin cortes offline.
 */
class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val powerManager =
        context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _isWifiConnected = MutableStateFlow(checkWifiConnectivity())
    val isWifiConnected: StateFlow<Boolean> = _isWifiConnected.asStateFlow()

    private val _isUnmeteredWifi = MutableStateFlow(checkUnmeteredWifi())
    val isUnmeteredWifi: StateFlow<Boolean> = _isUnmeteredWifi.asStateFlow()

    private val _bandwidthProfile = MutableStateFlow(evaluateCurrentProfile())
    val bandwidthProfile: StateFlow<BandwidthProfile> = _bandwidthProfile.asStateFlow()

    private var registered = false
    private var thermalListenerRegistered = false
    private val thermalListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        PowerManager.OnThermalStatusChangedListener {
            refreshState()
        }
    } else {
        null
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshState()
        }

        override fun onLost(network: Network) {
            refreshState()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            updateFromCapabilities(capabilities)
        }
    }

    fun start() {
        if (!registered) {
            runCatching {
                connectivityManager.registerDefaultNetworkCallback(callback)
                registered = true
            }.onFailure { error ->
                Log.w(PlaybackConstants.LOG_TAG, "No se pudo registrar NetworkMonitor", error)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !thermalListenerRegistered) {
            val listener = thermalListener as? PowerManager.OnThermalStatusChangedListener
            val pm = powerManager
            if (listener != null && pm != null) {
                runCatching {
                    pm.addThermalStatusListener(listener)
                    thermalListenerRegistered = true
                }.onFailure { error ->
                    Log.w(PlaybackConstants.LOG_TAG, "No se pudo registrar listener térmico", error)
                }
            }
        }
        refreshState()
    }

    fun stop() {
        if (registered) {
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
                .onFailure { error ->
                    Log.w(PlaybackConstants.LOG_TAG, "Error liberando NetworkMonitor", error)
                }
            registered = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListenerRegistered) {
            val listener = thermalListener as? PowerManager.OnThermalStatusChangedListener
            val pm = powerManager
            if (listener != null && pm != null) {
                runCatching { pm.removeThermalStatusListener(listener) }
                    .onFailure { error ->
                        Log.w(PlaybackConstants.LOG_TAG, "Error liberando listener térmico", error)
                    }
            }
            thermalListenerRegistered = false
        }
    }

    private fun refreshState() {
        val network = connectivityManager.activeNetwork
        val capabilities = network?.let { connectivityManager.getNetworkCapabilities(it) }
        if (capabilities == null) {
            _isOnline.value = false
            _isWifiConnected.value = false
            _isUnmeteredWifi.value = false
            _bandwidthProfile.value = BandwidthTurboPolicy.NORMAL
            return
        }
        updateFromCapabilities(capabilities)
    }

    private fun updateFromCapabilities(capabilities: NetworkCapabilities) {
        val online = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val wifiOrEth = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val unmetered = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        _isOnline.value = online
        _isWifiConnected.value = wifiOrEth
        _isUnmeteredWifi.value = wifiOrEth && unmetered
        _bandwidthProfile.value = BandwidthTurboPolicy.evaluate(
            NetworkSpeedSnapshot(
                isOnline = online,
                isWifiOrEthernet = wifiOrEth,
                isUnmetered = unmetered,
                downstreamKbps = capabilities.linkDownstreamBandwidthKbps,
                isPowerSaveMode = powerManager?.isPowerSaveMode == true,
                isThermallyThrottled = isThermallyThrottled()
            )
        )
    }

    private fun evaluateCurrentProfile(): BandwidthProfile {
        val network = connectivityManager.activeNetwork ?: return BandwidthTurboPolicy.NORMAL
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return BandwidthTurboPolicy.NORMAL
        val online = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val wifiOrEth = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val unmetered = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return BandwidthTurboPolicy.evaluate(
            NetworkSpeedSnapshot(
                isOnline = online,
                isWifiOrEthernet = wifiOrEth,
                isUnmetered = unmetered,
                downstreamKbps = capabilities.linkDownstreamBandwidthKbps,
                isPowerSaveMode = powerManager?.isPowerSaveMode == true,
                isThermallyThrottled = isThermallyThrottled()
            )
        )
    }

    private fun isThermallyThrottled(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val status = runCatching { powerManager?.currentThermalStatus ?: 0 }.getOrDefault(0)
        return status >= PowerManager.THERMAL_STATUS_MODERATE
    }

    private fun checkCurrentConnectivity(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun checkWifiConnectivity(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun checkUnmeteredWifi(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        val wifiOrEth = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return wifiOrEth && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}
