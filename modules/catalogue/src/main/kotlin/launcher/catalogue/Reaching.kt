package launcher.catalogue

import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.CallKind
import launcher.contracts.Domain
import launcher.contracts.Messenger
import launcher.contracts.Problem
import launcher.contracts.Tool

/** The tools that reach other people, or read what they sent. */

private const val WHO = "A name from the contacts, or a number"
private const val WORDS = "The exact words to send, in the user's language"
private const val LANGUAGE = "Only when the user wants it sent in another language: that language, in English"
private const val SIM = "The SIM card, only when the user names one"

internal val PHONE_TOOLS = listOf(
    Offer(Tool("call", "Call someone. The user is asked first.", mapOf("person" to WHO, "sim" to SIM, "speaker" to "yes to turn the speaker on"), setOf("sim", "speaker")), Domain.PHONE) { Action.Call(person(), maybe("sim"), yes("speaker")) },
    Offer(Tool("recent_calls", "List the latest calls.", mapOf("kind" to listed<CallKind>()), setOf("kind")), Domain.PHONE) { Action.RecentCalls(oneOf("kind", CallKind.ALL)) },
    // Few fields: small models fill in what they should leave out.
    Offer(Tool("call", "Call someone. The user is asked first.", mapOf("person" to WHO)), null, basic = true) { Action.Call(person()) },
    Offer(Tool("missed_calls", "List the calls the user missed lately."), null, basic = true) { Action.RecentCalls(CallKind.MISSED) },
)

internal val MESSAGE_TOOLS = listOf(
    Offer(Tool("send_sms", "Send a text message (SMS). The user is asked first.", mapOf("person" to WHO, "message" to WORDS, "language" to LANGUAGE, "sim" to SIM), setOf("language", "sim")), Domain.MESSAGES) { Action.SendText(person(), need("message"), language(), simSaid = maybe("sim")) },
    Offer(Tool("write_in_app", "Fill in a message in a messenger app. The user is asked first, and presses Send there.", mapOf("person" to WHO, "message" to WORDS, "app" to "One of ${Messenger.entries.joinToString { it.label }}. Leave it out when the user named none", "language" to LANGUAGE), setOf("app", "language")), Domain.MESSAGES) { Action.WriteInApp(person(), messenger(), need("message"), language()) },
    Offer(Tool("read_sms", "Read the latest text messages (SMS).", mapOf("person" to "Only those from this person"), setOf("person")), Domain.MESSAGES, needs = Access.READ_TEXTS) { Action.ReadTexts(maybe("person")) },
    Offer(Tool("send_message", "Send a text message, or fill in a WhatsApp message. The user is asked first.", mapOf("person" to WHO, "message" to WORDS, "language" to LANGUAGE, "app" to "sms or whatsapp"), setOf("language", "app")), null, basic = true) {
        if (maybe("app").equals("whatsapp", ignoreCase = true)) Action.WriteInApp(person(), Messenger.WHATSAPP, need("message"), language()) else Action.SendText(person(), need("message"), language())
    },
    Offer(Tool("read_messages", "Read the latest text messages (SMS).", mapOf("person" to "Only those from this person"), setOf("person")), null, basic = true, needs = Access.READ_TEXTS) { Action.ReadTexts(maybe("person")) },
)

internal val NOTIFICATION_TOOLS = listOf(
    Offer(Tool("read_notifications", "Read what came in from all apps, such as WhatsApp and mail.", mapOf("from" to "Only those from this person or app"), setOf("from")), Domain.NOTIFICATIONS, needs = Access.NOTIFICATIONS) { Action.ReadNotifications(maybe("from")) },
    Offer(Tool("read_notifications", "Read what came in from all apps, such as WhatsApp and mail."), null, basic = true, needs = Access.NOTIFICATIONS) { Action.ReadNotifications() },
    Offer(Tool("clear_notifications", "Clear the notifications that wait on the phone.", mapOf("from" to "Only those from this person or app"), setOf("from")), Domain.NOTIFICATIONS, basic = true, needs = Access.NOTIFICATIONS) { Action.ClearNotifications(maybe("from")) },
    Offer(Tool("reply_to_notification", "Reply to a message that read_notifications showed. The user is asked first.", mapOf("person" to "Who wrote it", "message" to WORDS, "language" to LANGUAGE), setOf("language")), Domain.NOTIFICATIONS, basic = true, needs = Access.NOTIFICATIONS) { Action.Reply(Alert(need("person")), need("message"), language()) },
)

/** The messenger that was named, or none when it is still to be chosen. */
private fun Wish.messenger(): Messenger? = maybe("app").ifEmpty { null }?.let { name -> Messenger.entries.find { plain(it.label) == plain(name) } ?: throw Problem("app must be one of ${Messenger.entries.joinToString { it.label }}.") }
