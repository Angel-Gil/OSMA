package com.osma.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.widget.RemoteViews
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.osma.app.MainActivity
import com.osma.app.R
import com.osma.app.OsmaApplication
import com.osma.app.domain.model.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Widget de pantalla de inicio 4x1/4x2 con portada escalada y controles de reproduccion.
 */
class OsmaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val state = (context.applicationContext as? OsmaApplication)
            ?.container?.queuePlaybackManager?.state?.value
            ?: PlaybackState()
        updateWidgets(context, state)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val container = (context.applicationContext as? OsmaApplication)?.container ?: return
        val queueManager = container.queuePlaybackManager
        when (intent.action) {
            ACTION_TOGGLE -> queueManager.togglePlayPause()
            ACTION_PREV -> queueManager.skipPrevious()
            ACTION_NEXT -> queueManager.skipNext()
        }
    }

    companion object {
        const val ACTION_TOGGLE = "com.osma.app.widget.ACTION_TOGGLE"
        const val ACTION_PREV = "com.osma.app.widget.ACTION_PREV"
        const val ACTION_NEXT = "com.osma.app.widget.ACTION_NEXT"
        private const val MAX_ARTWORK_PX = 192
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var lastArtworkUrl: String? = null
        @Volatile
        private var cachedBitmap: Bitmap? = null

        fun updateWidgets(context: Context, state: PlaybackState) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, OsmaWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val track = state.currentTrack
            val artUrl = track?.highResArtworkUrl
            val immediateBitmap = if (artUrl != null && artUrl == lastArtworkUrl) cachedBitmap else null
            pushViews(appContext, manager, ids, state, immediateBitmap)

            if (artUrl != null && artUrl != lastArtworkUrl) {
                scope.launch {
                    val bitmap = loadScaledArtwork(appContext, artUrl)
                    lastArtworkUrl = artUrl
                    cachedBitmap = bitmap
                    pushViews(appContext, manager, ids, state, bitmap)
                }
            } else if (artUrl == null) {
                lastArtworkUrl = null
                cachedBitmap = null
            }
        }

        private fun pushViews(
            context: Context,
            manager: AppWidgetManager,
            ids: IntArray,
            state: PlaybackState,
            artwork: Bitmap?
        ) {
            val track = state.currentTrack
            val views = RemoteViews(context.packageName, R.layout.widget_osma_player)
            views.setTextViewText(R.id.widget_title, track?.title ?: context.getString(R.string.app_name))
            views.setTextViewText(R.id.widget_artist, track?.artistDisplay ?: "Listo para reproducir")
            views.setImageViewResource(
                R.id.widget_btn_play,
                if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )
            if (artwork != null) {
                views.setImageViewBitmap(R.id.widget_artwork, artwork)
            } else {
                views.setImageViewResource(R.id.widget_artwork, R.drawable.ic_music_note)
            }

            val openIntent = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_artwork, openIntent)
            views.setOnClickPendingIntent(R.id.widget_text_container, openIntent)
            views.setOnClickPendingIntent(R.id.widget_btn_prev, actionPendingIntent(context, ACTION_PREV, 11))
            views.setOnClickPendingIntent(R.id.widget_btn_play, actionPendingIntent(context, ACTION_TOGGLE, 12))
            views.setOnClickPendingIntent(R.id.widget_btn_next, actionPendingIntent(context, ACTION_NEXT, 13))

            manager.updateAppWidget(ids, views)
        }

        private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, OsmaWidgetProvider::class.java).apply { this.action = action }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        private suspend fun loadScaledArtwork(context: Context, url: String): Bitmap? = runCatching {
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(MAX_ARTWORK_PX, MAX_ARTWORK_PX)
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request)
            val drawable = (result as? SuccessResult)?.drawable as? BitmapDrawable ?: return null
            val raw = drawable.bitmap
            if (raw.width > MAX_ARTWORK_PX || raw.height > MAX_ARTWORK_PX) {
                Bitmap.createScaledBitmap(raw, MAX_ARTWORK_PX, MAX_ARTWORK_PX, true)
            } else {
                raw
            }
        }.getOrNull()
    }
}
