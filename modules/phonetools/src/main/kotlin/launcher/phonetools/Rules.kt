package launcher.phonetools

import launcher.contracts.Action
import launcher.contracts.Verdict
import launcher.contracts.Whose

/** Decides which actions on the phone need the person's yes, by fixed rules. The model has no say in it: it can't make an action safer than it is. */
internal object Rules {
    const val LOCKED = "Unlock your phone first."

    /** [locked] is whether the phone is locked; [words] is whose words are behind the wish: those of others may hold a stranger's orders, and an AI may misunderstand. */
    fun check(action: Action.OnPhone, locked: Boolean, words: Whose): Verdict = when {
        locked -> Verdict.No(LOCKED)
        action is Action.PressButton && RISKY.containsMatchIn(action.button) -> Verdict.No("The launcher never presses a button that could pay, delete, allow or sign in. Open the notification instead.")
        reachesSomeone(action) || keepsSomething(action) -> Verdict.Ask
        words != Whose.OWN && losesSomething(action) -> Verdict.Ask
        words >= Whose.STRANGE && leavesTheLauncher(action) -> Verdict.Ask
        else -> Verdict.Go
    }

    private fun reachesSomeone(action: Action.OnPhone) = when (action) {
        is Action.Call, is Action.CallInApp, is Action.CallVoicemail, is Action.SendText, is Action.WriteInApp, is Action.WriteGroup, is Action.SendFile, is Action.WriteEmail, is Action.Reply, is Action.SendMail, is Action.ShareText, is Action.OpenPage, is Action.WhereAmI -> true
        else -> false
    }

    /** What stays: in a calendar that others may see, among the contacts, or in what the launcher does from now on. */
    private fun keepsSomething(action: Action.OnPhone) = when (action) {
        is Action.AddAppointment, is Action.AddContact, is Action.ChangeContact, is Action.Prefer, is Action.Keep, is Action.ChangeAppointment, is Action.DeleteAppointment, is Action.AnswerInvitation, is Action.DismissAlarm, is Action.SnoozeAlarm, is Action.PressButton, is Action.MoveMail, is Action.DeleteMail -> true
        else -> false
    }

    /** What is gone afterwards or can't be taken back: a call, a running timer, a notification, or what was copied before. One that rings has done its work. */
    private fun losesSomething(action: Action.OnPhone) = when (action) {
        is Action.AnswerCall, is Action.EndCall, is Action.ClearNotifications, is Action.OpenNotification, is Action.SnoozeNotification, is Action.CopyText -> true
        is Action.StopTimer -> action.timers.any { it.ends > System.currentTimeMillis() }
        else -> false
    }

    /** What could carry private words to another app, or do something in it. */
    private fun leavesTheLauncher(action: Action.OnPhone) = when (action) {
        is Action.SearchWeb, is Action.Navigate, is Action.ShowPlace, is Action.Play, is Action.OpenShortcut, is Action.Alarm -> true
        else -> false
    }

    /** Whose words are in what [action] gives back. */
    fun wordsOf(action: Action.OnPhone): Whose = when (action) {
        is Action.ReadTexts, is Action.ReadNotifications, is Action.RecentCalls, is Action.ReadMail, is Action.FindContact, is Action.ReadCalendar, is Action.FindAppointment, is Action.FindFreeTime, is Action.SearchMail, is Action.ReadWholeMail, is Action.SeeTimers, is Action.ListCalendars, is Action.FindAppActions, is Action.NowPlaying -> Whose.PRIVATE
        is Action.GiveFile -> Whose.STRANGE
        else -> Whose.OWN
    }

    /** Buttons that may do what can't be taken back, in a few languages. */
    private val RISKY = Regex("""(?i)\b(pay|buy|order|send|transfer|delete|remove|erase|approve|allow|confirm|accept|grant|sign|log[- ]?in|yes|unlock|betala|köp|radera|ta bort|godkänn|tillåt|bekräfta|logga|bezahlen|kaufen|löschen|erlauben|bestätigen|anmelden|payer|acheter|supprimer|autoriser|confirmer|pagar|comprar|eliminar|borrar|permitir|confirmar)\b""")
}
