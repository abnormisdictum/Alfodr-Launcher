package launcher.security

import launcher.contracts.Action
import launcher.contracts.ServerAsks
import launcher.contracts.Verdict
import launcher.contracts.Whose

/**
 * Decides whether the launcher may do an action of its own, by fixed rules. The model has no say in it: it can't make an
 * action safer than it is. What needs a yes on the phone is decided by the phone tools, and by the other apps for theirs.
 */
class Security {
    /** [locked] is whether the phone is locked; [words] is whose words are behind the wish: those of others may hold a stranger's orders, and an AI may misunderstand. */
    fun check(action: Action.Own, locked: Boolean, words: Whose): Verdict = when {
        locked -> Verdict.No("Unlock your phone first.")
        action is Action.UseServerTool -> if (leavesThePhone(action, words)) Verdict.Ask else Verdict.Go
        action is Action.UseAppTool -> if (action.tool.looks) Verdict.Go else Verdict.Ask
        // A stranger's words must not become something that the AI takes for the person's own later.
        action is Action.Remember && (action.ask || words >= Whose.STRANGE) -> Verdict.Ask
        words == Whose.PRIVATE && action is Action.TellModel -> Verdict.Ask
        else -> Verdict.Go
    }

    /** How often a tool server's tools need a yes is the person's choice for that server. Private words may be on their way out in what it gets, so it also gets those after a yes. */
    private fun leavesThePhone(action: Action.UseServerTool, words: Whose) = when (action.tool.server.asks) {
        ServerAsks.ALWAYS -> true
        ServerAsks.CHANGES -> !action.tool.looks || words == Whose.PRIVATE && action.values.isNotEmpty()
        ServerAsks.NEVER -> false
    }

    /** Whose words are in what [action] gives back. */
    fun wordsOf(action: Action.Own): Whose = when (action) {
        is Action.UseAppTool -> if (action.tool.looks) Whose.PRIVATE else Whose.OWN
        is Action.UseServerTool -> Whose.STRANGE
        is Action.SearchKnowledge -> if (action.found.any { it.document.isNotEmpty() }) Whose.PRIVATE else Whose.OWN
        else -> Whose.OWN
    }

    /** [text] with login codes hidden, when it looks like a message that brings one. */
    fun hideCodes(text: String): String = if (CODE_WORDS.containsMatchIn(text)) text.replace(CODE, "[code hidden]") else text

    private companion object {
        val CODE_WORDS = Regex("""(?i)\b(code|código|codice|kod|passwort|kennwort|contraseña|mot de passe|passcode|otp|pin|one[- ]time|verif\w*|2fa|log[- ]?in|sign[- ]?in|authenti\w*|password|token|security)\b""")

        /** Four to ten letters and digits with at least two digits, also written as "123 456", "123-456" or "G-123456". */
        val CODE = Regex("""(?<![\w£$€])(?:[A-Z]-)?(?:\d{3,4}[ -]\d{3,4}|(?=[A-Z0-9]*\d[A-Z0-9]*\d)[A-Z0-9]{4,10})(?!\w)""")
    }
}
