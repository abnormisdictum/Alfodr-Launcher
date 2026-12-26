package launcher.app

import android.os.SystemClock
import launcher.contracts.Thought

/** Gathers what the AI thinks and does for one request, over all the times it is asked, and has it [show]n as it grows. */
class Thinking(private val show: (List<Thought>) -> Unit) {
    private val began = SystemClock.elapsedRealtime()
    private var before = emptyList<Thought>()
    private var now = emptyList<Thought>()

    /** How long it took, up to the last of the [thoughts]. */
    @get:Synchronized var ms = 0L
        private set

    val thoughts: List<Thought> @Synchronized get() = before + now

    /** Takes in all that the AI thought since it was last asked. */
    @Synchronized fun hears(thoughts: List<Thought>) {
        now = thoughts.map { it.copy(text = it.text.take(MOST_LETTERS)) }
        ms = SystemClock.elapsedRealtime() - began
        show(before + now)
    }

    /** The AI used [step], a tool of this phone, and is asked again after it. */
    @Synchronized fun does(step: Thought) {
        before = before + now
        hears(listOf(step))
        before = before + now
        now = emptyList()
    }

    private companion object {
        const val MOST_LETTERS = 6_000
    }
}
