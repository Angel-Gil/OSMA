package com.ytma.app.media

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

/**
 * Redirige controles de notificacion/Bluetooth (Next/Previous) hacia QueuePlaybackManager.
 */
@OptIn(UnstableApi::class)
class QueueForwardingPlayer(
    player: Player,
    private val queueManager: QueuePlaybackManager
) : ForwardingPlayer(player) {

    override fun getAvailableCommands(): Player.Commands =
        super.getAvailableCommands()
            .buildUpon()
            .add(COMMAND_SEEK_TO_NEXT)
            .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(COMMAND_SEEK_TO_PREVIOUS)
            .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .build()

    override fun seekToNext() {
        queueManager.skipNext()
    }

    override fun seekToNextMediaItem() {
        queueManager.skipNext()
    }

    override fun seekToPrevious() {
        queueManager.skipPrevious()
    }

    override fun seekToPreviousMediaItem() {
        queueManager.skipPrevious()
    }
}
