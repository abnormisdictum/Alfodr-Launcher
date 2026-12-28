package launcher.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import launcher.communication.theirs

/**
 * Hears the person, also while the launcher itself [speaks]. The microphone catches the launcher's [own] words too, so
 * sound from that time is somebody's only when its text is mostly other words. Then the launcher [hush]es, and the person
 * is heard to the end. Every [newTake] is one recording; the text of the latest sound is made with [understand] in [scope].
 */
internal class Overhearing(
    private val own: String,
    private val scope: CoroutineScope,
    private val newTake: () -> Take,
    private val understand: suspend (FloatArray) -> String?,
    private val speaks: () -> Boolean,
    private val hush: () -> Unit,
) {
    private var take = newTake()

    /** Whether the launcher spoke during [take]. */
    private var mixed = false

    /** Whether it is certain that the person talks in [take]. */
    private var sure = false
    private var latest = emptyList<FloatArray>()
    private var pieces = 0
    private var guess: Deferred<String?>? = null

    /** What the person said, once [add] gave false; null when that was nothing. */
    var text: String? = null
        private set

    /** Adds [piece], in which someone is [speaking] or not; false when the person has said all, or says nothing. */
    suspend fun add(piece: FloatArray, speaking: Boolean): Boolean {
        val talks = speaks()
        // The time to begin an answer counts from the launcher's last word.
        if (mixed && !talks && !take.begun) startOver()
        mixed = mixed || talks
        latest = (latest + listOf(piece)).takeLast(LATEST)
        val goesOn = take.add(piece, speaking)
        if (talks && take.begun) interrupt()
        if (goesOn) return true
        end()
        if (text != null || !mixed) return false
        startOver()
        return true
    }

    /** Ends it now, with what was said so far. */
    suspend fun end() {
        guess?.cancel()
        guess = null
        text = take.end()?.await()?.let { if (mixed) theirs(it, own, sure) else it }
    }

    fun drop() {
        guess?.cancel()
        take.drop()
    }

    /** Once a second, looks whether the person is talking over the launcher. */
    private suspend fun interrupt() {
        val ready = guess?.takeIf { it.isCompleted }
        if (ready != null) {
            guess = null
            if (ready.await()?.let { theirs(it, own) } != null) {
                hush()
                // What the launcher said before that is left out.
                startOver()
                mixed = true
                sure = true
                latest.forEach { take.add(it, speaking = true) }
            }
        } else if (guess == null && pieces++ % A_SECOND == A_SECOND - 1) {
            val sound = latest.flatMap(FloatArray::asList).toFloatArray()
            guess = scope.async { understand(sound) }
        }
    }

    private fun startOver() {
        take = newTake()
        mixed = false
        sure = false
    }

    private companion object {
        const val A_SECOND = 10

        /** The last three seconds are enough to tell who speaks. */
        const val LATEST = 30
    }
}
