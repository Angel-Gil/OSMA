package com.ytma.app.media

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager

/**
 * Reanuda la reproduccion opcionalmente cuando se conectan audifonos por cable o Bluetooth.
 */
class BluetoothResumeReceiver(
    private val shouldAutoResume: () -> Boolean,
    private val onAudioOutputConnected: () -> Unit
) : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!shouldAutoResume()) return
        when (intent.action) {
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    onAudioOutputConnected()
                }
            }
            AudioManager.ACTION_HEADSET_PLUG -> {
                if (intent.getIntExtra("state", 0) == 1) {
                    onAudioOutputConnected()
                }
            }
        }
    }
}
