package com.osma.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.osma.app.domain.model.AppIncomingAction
import com.osma.app.domain.model.DeepLinkParser
import com.osma.app.domain.model.UniversalLinkParser
import com.osma.app.ui.screens.OsmaRootScreen
import com.osma.app.ui.theme.OsmaTheme

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()

        val container = (application as OsmaApplication).container
        handleIncomingIntent(intent)
        setContent {
            OsmaTheme {
                OsmaRootScreen(container = container)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val container = (application as OsmaApplication).container

        val shortcut = intent.getStringExtra("osma_shortcut")?.takeIf { it.isNotBlank() }
        if (shortcut != null) {
            container.emitIncomingAction(AppIncomingAction.OpenShortcut(shortcut))
            return
        }

        val rawText = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        } ?: return

        val extractedUrl = UniversalLinkParser.extractFirstUrl(rawText) ?: rawText
        val ytLink = DeepLinkParser.parse(extractedUrl)
        if (ytLink != null) {
            container.emitIncomingAction(AppIncomingAction.PlayDeepLink(ytLink))
            return
        }
        val externalLink = UniversalLinkParser.parseExternal(rawText)
        if (externalLink != null) {
            container.emitIncomingAction(AppIncomingAction.ResolveExternalLink(externalLink))
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
