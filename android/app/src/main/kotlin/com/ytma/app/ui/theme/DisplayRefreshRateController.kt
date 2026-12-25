package com.ytma.app.ui.theme

import android.app.Activity
import android.os.Build
import android.view.Display
import com.ytma.app.domain.model.RefreshRatePreference

/**
 * Solicita al compositor de Android la tasa de refresco preferida (90/120/144 Hz o 60 Hz)
 * respetando la resolucion actual de la pantalla para evitar modos incompatibles.
 */
object DisplayRefreshRateController {

    fun apply(activity: Activity, preference: RefreshRatePreference, forceBattery60: Boolean = false) {
        val window = activity.window ?: return
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay
        } ?: return

        val effective = if (forceBattery60) RefreshRatePreference.BATTERY_60 else preference
        val currentMode = display.mode
        val sameResolutionModes = display.supportedModes.filter { mode ->
            mode.physicalWidth == currentMode.physicalWidth &&
                mode.physicalHeight == currentMode.physicalHeight
        }.ifEmpty { listOf(currentMode) }

        val targetMode: Display.Mode? = when (effective) {
            RefreshRatePreference.AUTO -> null
            RefreshRatePreference.MAX_HIGH -> sameResolutionModes.maxByOrNull { it.refreshRate }
            RefreshRatePreference.BATTERY_60 -> sameResolutionModes.minByOrNull {
                kotlin.math.abs(it.refreshRate - 60f)
            }
        }

        val params = window.attributes
        params.preferredDisplayModeId = targetMode?.modeId ?: 0
        params.preferredRefreshRate = targetMode?.refreshRate ?: 0f
        window.attributes = params
    }
}
