package launcher.phonetools

import java.util.UUID
import launcher.contracts.Action
import launcher.contracts.Wanted

/** What waits for the person's answer. */
internal class Waiting(val action: Action.OnPhone, val wanted: Wanted, val since: Long)

/** One-time codes for questions: each stands for one action, works once, and only for a few minutes. */
internal class Codes(private val now: () -> Long) {
    private val waiting = mutableMapOf<String, Waiting>()

    @Synchronized fun new(action: Action.OnPhone, wanted: Wanted): String {
        waiting.values.removeAll(::isOver)
        return UUID.randomUUID().toString().also { waiting[it] = Waiting(action, wanted, now()) }
    }

    /** What the [code] stands for, and never again; null when it is unknown or too old. */
    @Synchronized fun take(code: String): Waiting? = waiting.remove(code)?.takeUnless(::isOver)

    private fun isOver(one: Waiting) = now() - one.since > LASTS_MS

    private companion object {
        const val LASTS_MS = 5 * 60_000L
    }
}
