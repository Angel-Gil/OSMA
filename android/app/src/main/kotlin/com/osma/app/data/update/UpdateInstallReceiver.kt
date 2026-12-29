package com.osma.app.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import com.osma.app.OsmaApplication
import com.osma.app.constants.PlaybackConstants

/**
 * Recibe los eventos de `PackageInstaller.Session` y lanza la confirmación nativa del sistema.
 */
class UpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val manager = (context.applicationContext as? OsmaApplication)?.container?.appUpdateManager

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                        .onFailure { error ->
                            Log.w(PlaybackConstants.LOG_TAG, "No se pudo abrir confirmación de instalación", error)
                            manager?.onInstallFailed(error.message)
                        }
                }
                manager?.onInstallerConfirmationShown()
            }
            PackageInstaller.STATUS_SUCCESS -> manager?.onInstallSucceeded()
            PackageInstaller.STATUS_FAILURE_ABORTED -> manager?.onInstallCancelled()
            else -> manager?.onInstallFailed(message)
        }
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "com.osma.app.action.UPDATE_INSTALL_RESULT"
    }
}
