package com.osma.app.widget

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.osma.app.MainActivity
import com.osma.app.OsmaApplication

/**
 * Tile rapido de ajustes del sistema para pausar/reanudar OSMA sin abrir la app.
 */
class OsmaQuickSettingsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val app = application as? OsmaApplication ?: return
        val queueManager = app.container.queuePlaybackManager
        if (queueManager.state.value.currentTrack != null) {
            queueManager.togglePlayPause()
            refreshTile()
        } else {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivityAndCollapse(
                    android.app.PendingIntent.getActivity(
                        this,
                        0,
                        intent,
                        android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val app = application as? OsmaApplication ?: return
        val playback = app.container.queuePlaybackManager.state.value
        val track = playback.currentTrack
        tile.label = track?.title ?: "OSMA"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                track == null -> "Abrir reproductor"
                playback.isPlaying -> "Reproduciendo"
                else -> "En pausa"
            }
        }
        tile.state = if (playback.isPlaying) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
