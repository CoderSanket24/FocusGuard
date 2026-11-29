package com.sanketbotre.focusguard.tile

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.sanketbotre.focusguard.MainActivity
import com.sanketbotre.focusguard.R
import com.sanketbotre.focusguard.data.PrefsManager
import com.sanketbotre.focusguard.util.AccessibilityUtils
import java.time.LocalTime

data class TilePresentation(
    val state: Int,
    val subtitle: String,
    val opensAppOnClick: Boolean
)

/**
 * Pure state-resolution logic for Quick Settings tile presentation, unit-testable on JVM.
 */
object TileStateResolver {
    fun resolve(
        isAccessibilityEnabled: Boolean,
        isProtectionPaused: Boolean,
        enabledAppCount: Int,
        isWithinSchedule: Boolean
    ): TilePresentation {
        if (!isAccessibilityEnabled) {
            return TilePresentation(
                state = Tile.STATE_UNAVAILABLE,
                subtitle = "Setup required",
                opensAppOnClick = true
            )
        }
        if (enabledAppCount <= 0) {
            return TilePresentation(
                state = Tile.STATE_INACTIVE,
                subtitle = "No apps enabled",
                opensAppOnClick = true
            )
        }
        if (isProtectionPaused) {
            return TilePresentation(
                state = Tile.STATE_INACTIVE,
                subtitle = "Paused",
                opensAppOnClick = false
            )
        }
        if (!isWithinSchedule) {
            return TilePresentation(
                state = Tile.STATE_INACTIVE,
                subtitle = "Outside study hours",
                opensAppOnClick = true
            )
        }
        val appWord = if (enabledAppCount == 1) "app" else "apps"
        return TilePresentation(
            state = Tile.STATE_ACTIVE,
            subtitle = "Active • $enabledAppCount $appWord",
            opensAppOnClick = false
        )
    }
}

/**
 * Quick Settings tile allowing one-tap pausing/resuming of FocusGuard from the notification shade.
 */
class FocusGuardTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val prefsManager = PrefsManager.getInstance(this)
        val presentation = computeCurrentPresentation(prefsManager)

        if (presentation.opensAppOnClick) {
            openMainActivity()
            return
        }

        val nextPaused = !prefsManager.isProtectionPaused()
        prefsManager.setProtectionPaused(nextPaused)
        refreshTile()
    }

    private fun computeCurrentPresentation(prefsManager: PrefsManager): TilePresentation {
        val isServiceEnabled = AccessibilityUtils.isServiceEnabled(this)
        val isPaused = prefsManager.isProtectionPaused()
        val enabledApps = prefsManager.getEnabledPackages().size
        val withinSchedule = prefsManager.getStudySchedule().isBlockingAllowed(LocalTime.now())

        return TileStateResolver.resolve(
            isAccessibilityEnabled = isServiceEnabled,
            isProtectionPaused = isPaused,
            enabledAppCount = enabledApps,
            isWithinSchedule = withinSchedule
        )
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val prefsManager = PrefsManager.getInstance(this)
        val presentation = computeCurrentPresentation(prefsManager)

        tile.label = getString(R.string.tile_label)
        tile.state = presentation.state
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = presentation.subtitle
        }
        tile.updateTile()
    }

    private fun openMainActivity() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        fun requestTileUpdate(context: Context) {
            try {
                val appContext = context.applicationContext
                requestListeningState(
                    appContext,
                    ComponentName(appContext, FocusGuardTileService::class.java)
                )
            } catch (_: Exception) {
                // Ignore if Quick Settings tile host is unavailable
            }
        }
    }
}
