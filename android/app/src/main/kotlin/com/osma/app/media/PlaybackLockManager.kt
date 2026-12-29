package com.osma.app.media

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.osma.app.constants.PlaybackConstants

/**
 * Controla WakeLock, WifiLock y el reinicio de la sonda de red al cambiar Wi-Fi/datos.
 */
class PlaybackLockManager(
    context: Context,
    private val onNetworkChanged: () -> Unit
) {
    private val appContext = context.applicationContext
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val wakeLock: PowerManager.WakeLock = powerManager.newWakeLock(
        PowerManager.PARTIAL_WAKE_LOCK,
        PlaybackConstants.WAKE_LOCK_TAG
    ).apply { setReferenceCounted(false) }

    private val wifiLock: WifiManager.WifiLock = wifiManager.createWifiLock(
        resolveWifiLockMode(),
        PlaybackConstants.WIFI_LOCK_TAG
    ).apply { setReferenceCounted(false) }

    @Volatile
    private var lastNetworkHandle: Long? = null

    private var callbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val handle = network.networkHandle
            val previous = lastNetworkHandle
            lastNetworkHandle = handle
            if (previous != null && previous != handle) {
                Log.i(PlaybackConstants.LOG_TAG, "Red cambiada; reiniciando sonda de 1 MiB")
                onNetworkChanged()
            }
        }
    }

    fun registerNetworkListener() {
        if (callbackRegistered) return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            connectivityManager.registerNetworkCallback(request, networkCallback)
            callbackRegistered = true
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo registrar callback de red", error)
        }
    }

    fun setLocksActive(active: Boolean) {
        if (active) {
            if (!wakeLock.isHeld) wakeLock.acquire(4 * 60 * 60 * 1000L)
            if (!wifiLock.isHeld) wifiLock.acquire()
        } else {
            if (wakeLock.isHeld) wakeLock.release()
            if (wifiLock.isHeld) wifiLock.release()
        }
    }

    fun release() {
        setLocksActive(false)
        if (callbackRegistered) {
            runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
                .onFailure { error ->
                    Log.w(PlaybackConstants.LOG_TAG, "Error liberando callback de red", error)
                }
            callbackRegistered = false
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveWifiLockMode(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
}
