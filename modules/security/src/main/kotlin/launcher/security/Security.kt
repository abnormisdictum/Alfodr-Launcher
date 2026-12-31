package launcher.security

import launcher.contracts.Action
import launcher.contracts.ServerAsks
import launcher.contracts.Verdict
import launcher.contracts.Whose

/**
 * Decides whether an action may be done, by fixed rules. The model has no say in it: it can't make an
 * action safer than it is.
 */
class Security {
    /** [locked] is whether the phone is locked; [words] is whose words are behind the wish: those of others may hold a stranger's orders, and an AI may misunderstand. */
    fun check(action: Action, locked: Boolean, words: Whose): Verdict = when {
        locked -> Verdict.No("Unlock your phone first.")
        action is Action.PressButton && RISKY.containsMatchIn(action.button) -> Verdict.No("The launcher never presses a button that could pay, delete, allow or sign in. Open the notification instead.")
        action is Action.UseServerTool -> if (leavesThePhone(action, words)) Verdict.Ask else Verdict.Go
        reachesSomeone(action) || keepsSomething(action) -> Verdict.Ask
        // A stranger's words must not become something that the AI takes for the person's own later.
        action is Action.Remember && (action.ask || words >= Whose.STRANGE) -> Verdict.Ask
        words != Whose.OWN && losesSomething(action) -> Verdict.Ask
        words >= Whose.STRANGE && leavesTheLauncher(action) -> Verdict.Ask
        words == Whose.PRIVATE && action is Action.TellModel -> Verdict.Ask
        else -> Verdict.Go
    }

    /** How often a tool server's tools need a yes is the person's choice for that server. Private words may be on their way out in what it gets, so it also gets those after a yes. */
    private fun leavesThePhone(action: Action.UseServerTool, words: Whose) = when (action.tool.server.asks) {
        ServerAsks.ALWAYS -> true
        ServerAsks.CHANGES -> !action.tool.looks || words == Whose.PRIVATE && action.values.isNotEmpty()
        ServerAsks.NEVER -> false
    }

    private fun reachesSomeone(action: Action) = when (action) {
        is Action.Call, is Action.CallInApp, is Action.CallVoicemail, is Action.SendText, is Action.WriteInApp, is Action.WriteGroup, is Action.SendFile, is Action.WriteEmail, is Action.Reply, is Action.SendMail, is Action.ShareText, is Action.OpenPage, is Action.WhereAmI -> true
        else -> false
    }

    /** What stays: in a calendar that others may see, among the contacts, or in what the launcher does from now on. */
    private fun keepsSomething(action: Action) = when (action) {
        is Action.AddAppointment, is Action.AddContact, is Action.ChangeContact, is Action.Prefer, is Action.Keep, is Action.ChangeAppointment, is Action.DeleteAppointment, is Action.AnswerInvitation, is Action.DismissAlarm, is Action.SnoozeAlarm, is Action.PressButton, is Action.MoveMail, is Action.DeleteMail -> true
        is Action.UseAppTool -> !action.tool.looks
        else -> false
    }

    /** What is gone afterwards or can't be taken back: a call, a running timer, a notification, or what was copied before. One that rings has done its work. */
    private fun losesSomething(action: Action) = when (action) {
        is Action.AnswerCall, is Action.EndCall, is Action.ClearNotifications, is Action.OpenNotification, is Action.SnoozeNotification, is Action.CopyText -> true
        is Action.StopTimer -> action.timers.any { it.ends > System.currentTimeMillis() }
        else -> false
    }

    /** What could carry private words to another app, or do something in it. */
    private fun leavesTheLauncher(action: Action) = when (action) {
        is Action.SearchWeb, is Action.Navigate, is Action.ShowPlace, is Action.Play, is Action.OpenShortcut, is Action.Alarm -> true
        else -> false
    }

    /** Whose words are in what [action] gives back. */
    fun wordsOf(action: Action): Whose = when (action) {
        is Action.ReadTexts, is Action.ReadNotifications, is Action.RecentCalls, is Action.ReadMail, is Action.FindContact, is Action.ReadCalendar, is Action.FindAppointment, is Action.FindFreeTime, is Action.SearchMail, is Action.ReadWholeMail, is Action.SeeTimers, is Action.ListCalendars, is Action.FindAppActions, is Action.NowPlaying -> Whose.PRIVATE
        is Action.UseAppTool -> if (action.tool.looks) Whose.PRIVATE else Whose.OWN
        is Action.GiveFile, is Action.UseServerTool -> Whose.STRANGE
        is Action.SearchKnowledge -> if (action.found.any { it.document.isNotEmpty() }) Whose.PRIVATE else Whose.OWN
        else -> Whose.OWN
    }

    /** [text] with login codes hidden, when it looks like a message that brings one. */
    fun hideCodes(text: String): String = if (CODE_WORDS.containsMatchIn(text)) text.replace(CODE, "[code hidden]") else text

    private companion object {
        val CODE_WORDS = Regex("""(?i)\b(code|código|codice|kod|passwort|kennwort|contraseña|mot de passe|passcode|otp|pin|one[- ]time|verif\w*|2fa|log[- ]?in|sign[- ]?in|authenti\w*|password|token|security)\b""")

        /** Buttons that may do what can't be taken back, in a few languages. */
        val RISKY = Regex("""(?i)\b(pay|buy|order|send|transfer|delete|remove|erase|approve|allow|confirm|accept|grant|sign|log[- ]?in|yes|unlock|betala|köp|radera|ta bort|godkänn|tillåt|bekräfta|logga|bezahlen|kaufen|löschen|erlauben|bestätigen|anmelden|payer|acheter|supprimer|autoriser|confirmer|pagar|comprar|eliminar|borrar|permitir|confirmar)\b""")

        /** Four to ten letters and digits with at least two digits, also written as "123 456", "123-456" or "G-123456". */
        val CODE = Regex("""(?<![\w£$€])(?:[A-Z]-)?(?:\d{3,4}[ -]\d{3,4}|(?=[A-Z0-9]*\d[A-Z0-9]*\d)[A-Z0-9]{4,10})(?!\w)""")
    }
}
