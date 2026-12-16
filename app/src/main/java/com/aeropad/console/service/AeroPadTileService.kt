package com.aeropad.console.service

import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.aeropad.console.domain.HidController
import com.aeropad.console.model.HidAction
import com.aeropad.console.model.HidConsumer
import com.aeropad.console.diagnostics.Timber

/**
 * V2 MATRIX 8 — Quick Settings tile.
 *
 * Connected → tap sends media Play/Pause to the host WITHOUT opening the
 * app (fastest possible control: two swipes from anywhere).
 * Not connected → tap opens AeroPad to connect.
 *
 * Tile state is honest: ACTIVE only when the HID link is really up
 * (read from the same StateFlow the whole app uses — no duplicate truth).
 */

class AeroPadTileService : TileService() {

    val hid: HidController get() = com.aeropad.console.di.StudioGraph.hidEngine

    private val listeningScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listener: Job? = null
    override fun onStartListening() {
        super.onStartListening()
        listener?.cancel()
        listener = listeningScope.launch { hid.state.collect { updateTile() } }
    }
    override fun onStopListening() { listener?.cancel(); listener = null; super.onStopListening() }
    override fun onDestroy() { listeningScope.cancel(); super.onDestroy() }

    private fun updateTile() {
        val tile = qsTile ?: return
        val connected = runCatching { hid.state.value.isConnected }.getOrDefault(false)
        tile.state = if (connected) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(com.aeropad.console.R.string.app_name)
        // Tile.subtitle was added in API 29; the app also supports 24–28 for offline use.
        tile.subtitle = if (connected) "Play / pause" else "Open pairing"
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val connected = runCatching { hid.state.value.isConnected }.getOrDefault(false)
        if (connected) {
            // Media toggle straight through the normal HID path.
            runCatching { hid.send(HidAction.MediaTap(HidConsumer.PLAY_PAUSE)) }
                .onFailure { Timber.w(it, "tile media tap failed") }
        } else {
            // Open pairing instead of silently attempting a stale host from a locked tile.
            val intent = Intent(this, com.aeropad.console.MainActivity::class.java)
                .setAction(com.aeropad.console.domain.ShortcutActions.OPEN_PAIRING)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching {
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    startActivityAndCollapse(
                        android.app.PendingIntent.getActivity(
                            this, 0, intent,
                            android.app.PendingIntent.FLAG_IMMUTABLE or
                                android.app.PendingIntent.FLAG_UPDATE_CURRENT
                        )
                    )
                } else {
                    @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
                    startActivityAndCollapse(intent)
                }
            }.onFailure { Timber.w(it, "tile open app failed") }
        }
        updateTile()
    }
}
