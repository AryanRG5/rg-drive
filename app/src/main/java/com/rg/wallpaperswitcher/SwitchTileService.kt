package com.rg.wallpaperswitcher

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

class SwitchTileService : TileService() {
    override fun onStartListening() = refresh()

    override fun onClick() {
        val next = if (Wallpapers.mode(this) == Mode.FAMILY) Mode.PRIVATE else Mode.FAMILY
        // Private mode on karne ke liye phone unlock hona zaroori hai.
        if (next == Mode.PRIVATE && isLocked) unlockAndRun { apply(next) } else apply(next)
    }

    private fun apply(m: Mode) = Wallpapers.switch(this, m) { error ->
        Toast.makeText(applicationContext, error ?: "${m.title} mode on", Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val m = Wallpapers.mode(this)
        tile.label = "RG: ${m.title}"
        tile.subtitle = "RG Switch"
        tile.state = if (m == Mode.PRIVATE) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
