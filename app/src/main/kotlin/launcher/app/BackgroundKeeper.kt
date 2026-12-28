package launcher.app

import android.net.Uri
import launcher.contracts.FileKind

/** Puts a picture of the person's behind the home screen, and takes it away. */
class BackgroundKeeper(private val modules: Modules, private val phone: Phone, private val upkeep: Upkeep) {

    /** Lets the person pick a picture; false when they don't. */
    suspend fun pick(): Boolean {
        val picture = phone.pick(FileKind.PHOTO, Uri.EMPTY) ?: return false
        show(modules.background.useAside { it.keep(picture) })
        return true
    }

    fun drop() = show("")

    /** The old picture goes only once the new one is chosen. */
    private fun show(name: String) {
        upkeep.choose { it.copy(background = name) }
        modules.background.use { it.keepOnly(name) }
    }
}
