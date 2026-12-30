package com.rg.wallpaperswitcher

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import kotlinx.coroutines.*

abstract class ModeTileService : TileService() {
    private var job: Job? = null

    protected abstract fun next(current: Mode): Mode
    protected abstract fun render(tile: Tile, current: Mode)

    // Panel khula ho to DataStore dekhta hai, is liye dono tiles sync rehte hain.
    override fun onStartListening() {
        job?.cancel()
        job = MainScope().launch {
            ModeManager.data(this@ModeTileService).collect { p ->
                val tile = qsTile ?: return@collect
                render(tile, ModeManager.mode(p))
                tile.updateTile()
            }
        }
    }

    override fun onStopListening() { job?.cancel() }
    override fun onDestroy() { job?.cancel(); super.onDestroy() }

    protected fun switchNow() {
        val app = applicationContext
        ModeManager.switch(app, ::next) { m, error ->
            Toast.makeText(app, error ?: "${m.title} mode on", Toast.LENGTH_SHORT).show()
        }
    }
}

class PrivateTileService : ModeTileService() {
    override fun next(current: Mode) = Mode.PRIVATE
    override fun onClick() { if (isLocked) unlockAndRun { switchNow() } else switchNow() }
    override fun render(tile: Tile, current: Mode) {
        val on = current == Mode.PRIVATE
        tile.label = "PRIVATE"
        tile.subtitle = if (on) "On" else "Off"
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    }
}

class PublicTileService : ModeTileService() {
    override fun next(current: Mode) = if (current == Mode.FAMILY) Mode.PROFESSIONAL else Mode.FAMILY
    override fun onClick() = switchNow()
    override fun render(tile: Tile, current: Mode) {
        val on = current != Mode.PRIVATE
        tile.label = when (current) {
            Mode.FAMILY -> "PUBLIC: Family"
            Mode.PROFESSIONAL -> "PUBLIC: Pro"
            Mode.PRIVATE -> "PUBLIC"
        }
        tile.subtitle = if (on) current.title else "Off"
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    }
}
