package launcher.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import java.io.InputStream
import launcher.contracts.Access
import launcher.contracts.FileKind

/** A file that the person picked. */
class Picked(val name: String, val open: () -> InputStream)

/** What the orchestrator needs from Android that only an open screen can give. */
interface Phone {
    val granted: Set<Access>
    val offered: Set<Access>
    val isLocked: Boolean
    val isHome: Boolean

    /** Asks Android's own question for [access] unless it was given before; true when the launcher has it. */
    suspend fun allow(access: Access): Boolean

    suspend fun becomeHome()

    /** Brings the launcher to the front. Android lets only the home app do this from behind another app. */
    fun show()

    /** Shows one of Android's own [question]s; true when the person agrees. */
    suspend fun agrees(question: Intent): Boolean

    /** Lets [open] show another app's page on the screen, which answers under the code that it is given; true when the person finishes it. */
    suspend fun answers(open: (Activity, Int) -> Unit): Boolean

    /** Whether data costs money now, as mobile data may. */
    val metered: Boolean

    /** Lets the person pick a file; null when they don't. */
    suspend fun pickFile(): Picked?

    /** The address of the file or photo that the person picks, or takes with the camera into [place]; null when they don't. */
    suspend fun pick(kind: FileKind, place: Uri): Uri?

    /** Lets the person choose where a new text file called [name] goes; null when they don't. */
    suspend fun newFile(name: String): Uri?
}
