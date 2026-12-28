package launcher.phrases

import launcher.contracts.Blank
import launcher.contracts.Command
import launcher.contracts.Phrase

/** The phrases that the launcher comes with. */
internal val ORIGINALS: List<Phrase> =
    phrases(Command.CALL, "call [person]", "phone [person]", "ring [person]", "dial [person]") +
    phrases(Command.TEXT, "text [person]: [message]", "text [person] that [message]", "text [person] saying [message]", "text [person] in [language]: [message]", "text [person] in [language] that [message]", "send a text to [person] saying [message]", "tell [person] that [message]", "message [person]: [message]") +
    phrases(Command.WHATSAPP, "WhatsApp [person]: [message]", "WhatsApp [person] that [message]", "WhatsApp [person] in [language]: [message]", "WhatsApp [person] in [language] that [message]") +
    phrases(Command.REPLY, "reply to [person]: [message]", "reply to [person] that [message]", "reply to [person] saying [message]", "reply to [person] with [message]", "reply to [person] in [language]: [message]", "reply to [person] in [language] that [message]") +
    phrases(Command.MISSED_CALLS, "who called", "who called me", "any missed calls", "missed calls", "show missed calls", "read missed calls") +
    phrases(Command.TIMER, "set a timer for [length]", "start a timer for [length]", "timer for [length]", "set a [length] timer", "start a [length] timer", "[length] timer", "set a timer for the [name], [length]", "set a timer for [length] for the [name]") +
    phrases(Command.STOP_TIMER, "stop the timer", "cancel the timer", "end the timer", "turn off the timer", "stop the [timer] timer", "cancel the [timer] timer", "stop the timer for [timer]", "cancel the timer for [timer]", "cancel the timer called [timer]") +
    listOf("stop all timers", "cancel all timers", "stop timers", "cancel timers").map { Phrase(Command.STOP_TIMER, it, mapOf(Blank.TIMER to "all")) } +
    phrases(Command.SEE_TIMERS, "what timer did I set", "what timers did I set", "what timers did I just set", "what did I just set", "what reminders did I just set", "did you set the timer", "how long is left", "how much time is left", "how long is left on the timer", "how much time is left on the timer", "is there a timer running", "do I have any timers", "show timers", "check the timer", "when is the next alarm", "what alarms are set") +
    phrases(Command.ALARM, "set an alarm for [time]", "set an alarm at [time]", "wake me up at [time]", "wake me at [time]") +
    phrases(Command.CALENDAR, "what's on [day]", "what is on [day]", "what's on my calendar", "what's on my calendar [day]", "show me my calendar", "show me my calendar for [day]", "read my calendar", "read my agenda", "what do I have [day]", "am I free [day]") +
    phrases(Command.READ_NOTIFICATIONS, "read my notifications", "show my notifications", "show me my notifications", "check my notifications", "what are my notifications", "any notifications", "any new notifications", "do I have any notifications", "do I have any new notifications", "read my notifications from [sender]", "show me my notifications from [sender]") +
    phrases(Command.CLEAR_NOTIFICATIONS, "clear my notifications", "clear all my notifications", "dismiss my notifications", "clear my notifications from [sender]") +
    phrases(Command.VOLUME, "volume [number]", "volume to [number]", "set the volume to [number]", "turn the volume up to [number]", "turn the volume down to [number]") +
    phrases(Command.TORCH, "torch [on or off]", "turn [on or off] the torch", "turn the torch [on or off]", "flashlight [on or off]", "turn [on or off] the flashlight", "turn the flashlight [on or off]") +
    phrases(Command.OPEN_APP, "open the [app]", "open the [app] app", "launch the [app]", "start the [app]") +
    phrases(Command.SETTINGS, "open the [setting] settings", "show the [setting] settings", "turn on the [setting]", "turn off the [setting]", "turn the [setting] on", "turn the [setting] off") + Phrase(Command.SETTINGS, "open settings", mapOf(Blank.SETTING to "phone")) +
    phrases(Command.THEME, "switch to [theme]", "switch to [theme] mode", "switch to the [theme] theme", "use the [theme] theme") +
    phrases(Command.PLAY, "play [music]", "play [music] on [app]") +
    phrases(Command.NAVIGATE, "navigate to [place]", "take me to [place]", "take me [place]", "directions to [place]") +
    phrases(Command.TRANSLATE, "translate [words] to [language]", "translate [words] into [language]", "how do I say [words] in [language]", "how do you say [words] in [language]") +
    phrases(Command.END, "that's all", "that is all", "that's it", "that will be all", "goodbye", "bye", "stop listening", "end the conversation", "I'm done", "we're done")

private fun phrases(command: Command, vararg words: String) = words.map { Phrase(command, it) }
