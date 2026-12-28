package launcher.tile

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import launcher.contracts.SayWho

/** Whoever makes the app a keeper of this choice lets the tile show and change it. */
interface SayWhoKeeper { var sayWho: SayWho }

/** A tile in Android's quick settings: each tap goes one further, from always to with a headset only to never. */
class SayWhoTile : TileService() {
    private val keeper get() = application as? SayWhoKeeper

    override fun onStartListening() { keeper?.let { draw(it.sayWho) } }

    override fun onClick() {
        val next = SayWho.entries.let { all -> all[((keeper ?: return).sayWho.ordinal + 1) % all.size] }
        keeper?.sayWho = next
        draw(next)
    }

    private fun draw(who: SayWho) {
        val tile = qsTile ?: return
        val words = getString(when (who) { SayWho.ALWAYS -> R.string.always; SayWho.HEADSET -> R.string.headset; SayWho.NEVER -> R.string.never })
        tile.label = getString(R.string.say_who)
        if (Build.VERSION.SDK_INT >= 30) tile.stateDescription = words
        tile.subtitle = words
        tile.state = if (who == SayWho.NEVER) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.updateTile()
    }
}
