package com.mitra.assistant.shortcuts

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.mitra.assistant.data.RuntimeState
import com.mitra.assistant.voice.MitraForegroundService

/**
 * Android Quick Settings tile allowing one-tap ON/OFF activation of Project Mitra
 * from the notification shade.
 */
class MitraTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val running = RuntimeState.uiState.value.isRunning
        if (running) {
            MitraForegroundService.stop(this)
        } else {
            MitraForegroundService.start(this)
        }
        refreshTile(!running)
    }

    private fun refreshTile(activeOverride: Boolean? = null) {
        val tile = qsTile ?: return
        val isActive = activeOverride ?: RuntimeState.uiState.value.isRunning
        tile.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = if (isActive) "Listening" else "Off"
        tile.updateTile()
    }
}
