package launcher.app

import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import launcher.contracts.Pause
import launcher.engine.SpeechDetector

/**
 * One recording, up to a silence as long as [pause]. Its text is made at the first short silence already,
 * so that it is often there when the long one is over. Who goes on talking makes it start again. After [patience] seconds without a word, the person isn't going to say anything.
 */
internal class Take(pause: Pause, private val scope: CoroutineScope, patience: Int = PATIENCE_S, private val understand: suspend (FloatArray) -> String?) {
    private val pieces = mutableListOf<FloatArray>()
    private val mostQuiet = ((pause.seconds - SpeechDetector.SILENCE_S) * PIECES_A_SECOND).roundToInt()
    private val mostSilent = patience * PIECES_A_SECOND
    private var began: Int? = null
    private var quiet = 0
    private var text: Deferred<String?>? = null

    /** Whether anybody spoke yet. */
    val begun: Boolean get() = began != null

    /** Adds [piece], in which someone is [speaking] or not; false when everything was said. */
    fun add(piece: FloatArray, speaking: Boolean): Boolean {
        pieces += piece
        if (speaking) spoken() else silent()
        return pieces.size < MOST_PIECES && if (began == null) pieces.size < mostSilent else quiet <= mostQuiet
    }

    /** The text of it, which may still be on its way; null when nobody spoke. */
    fun end(): Deferred<String?>? = if (began == null) null else text ?: understood()

    /** Nobody wants the text of what was said so far. */
    fun drop() {
        text?.cancel()
        text = null
    }

    private fun spoken() {
        began = began ?: pieces.lastIndex
        quiet = 0
        drop()
    }

    private fun silent() {
        if (began != null && quiet++ == 0) text = understood()
    }

    private fun understood(): Deferred<String?> {
        val speech = pieces.drop(((began ?: 0) - LEAD_PIECES).coerceAtLeast(0)).flatMap(FloatArray::asList).toFloatArray()
        return scope.async { understand(speech) }
    }

    companion object {
        const val PATIENCE_S = 8
        private const val PIECES_A_SECOND = 10

        /** Speech is noticed a little late: that much sound before it is kept. */
        private const val LEAD_PIECES = 5
        private const val MOST_PIECES = 300
    }
}
