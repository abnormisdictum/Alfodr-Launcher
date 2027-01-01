package launcher.app

import launcher.contracts.Access
import launcher.contracts.Problem

/**
 * The [phone] as far as the person switched it on in the launcher, and without what is [theirs]: about that, another app decides by itself. Android asks about some kinds of access together, such as
 * placing and answering calls. Here each has its own switch, and one that is off isn't used, whatever Android allowed.
 */
class SwitchedPhone(private val phone: Phone, private val switches: () -> Map<Access, Boolean>, private val keep: (Access, Boolean) -> Unit, private val theirs: () -> Set<Access> = { emptySet() }, private val explain: suspend (Access) -> Boolean) : Phone by phone {
    override val offered: Set<Access> get() = phone.offered - theirs()

    override val granted: Set<Access> get() = phone.granted.filter { it in ANDROIDS || switches()[it] == true }.toSet()

    /** The first time, the launcher says what [access] is for before Android asks. A no switches it off, so that it isn't asked for again and again. */
    override suspend fun allow(access: Access): Boolean {
        if (access in theirs()) throw Problem("Access denied. The user has switched that off in the app that does it. Do not try again or look for another way. Tell the user.")
        if (access in granted) return true
        if (access !in ANDROIDS && access in offered && !mayAsk(access)) return false
        return phone.allow(access).also { if (it) keep(access, true) }
    }

    /** The person moved the switch themselves, next to the words that say what it is for. False when only Android can do that. */
    suspend fun switch(access: Access, on: Boolean): Boolean {
        if (!on && access in ANDROIDS) return false
        keep(access, on)
        if (on) phone.allow(access)
        return true
    }

    private suspend fun mayAsk(access: Access) = switches()[access] ?: explain(access).also { keep(access, it) }

    private companion object {
        /** What the launcher can't hold back by itself, so that only Android's own switch counts. */
        val ANDROIDS = setOf(Access.NOTIFY, Access.HOME_NETWORK)
    }
}

/** As [Phone.allow], for something that can't be done without. */
suspend fun Phone.need(access: Access) {
    if (!allow(access)) throw Problem("“${access.label}” isn't allowed. You can switch it on in Settings, Phone access.", denied = access)
}
