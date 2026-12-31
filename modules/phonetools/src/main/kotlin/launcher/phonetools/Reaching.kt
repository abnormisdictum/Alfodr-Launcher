package launcher.phonetools

import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.CallKind
import launcher.contracts.ContactForm
import launcher.contracts.Domain
import launcher.contracts.Habit
import launcher.contracts.MailSearch
import launcher.contracts.Messenger
import launcher.contracts.Person
import launcher.contracts.Preference
import launcher.contracts.Problem
import launcher.contracts.Tool

/** The tools that reach other people, or read what they sent. */

private const val WHO = "name or number"
private const val WORDS = "exact words"
private const val LANGUAGE = "if asked: the phone translates the message into it"
private const val SIM = "only if named"

internal val PHONE_TOOLS = listOf(
    Offer(Tool("call", "Call or ring someone.", mapOf("person" to WHO, "sim" to SIM, "speaker" to "yes or no"), setOf("sim", "speaker")), Domain.CALLS, needs = Access.PHONE) { Action.Call(person(), maybe("sim"), yes("speaker")) },
    Offer(Tool("recent_calls", "List the latest calls.", mapOf("kind" to listed<CallKind>()), setOf("kind")), Domain.CALLS, needs = Access.MISSED_CALLS) { Action.RecentCalls(oneOf("kind", CallKind.ALL)) },
    Offer(Tool("call_in_app", "Call someone in an app such as WhatsApp.", mapOf("person" to WHO, "app" to "only if named", "video" to "yes or no"), setOf("app", "video")), Domain.CALLS, needs = Access.CONTACTS) { Action.CallInApp(person(), maybe("app"), yes("video")) },
    Offer(Tool("answer_call", "Pick up the ringing call."), Domain.CALLS, needs = Access.ANSWER_CALLS) { Action.AnswerCall },
    Offer(Tool("end_call", "Hang up, or decline the ringing call."), Domain.CALLS, needs = Access.ANSWER_CALLS) { Action.EndCall },
    Offer(Tool("call_voicemail", "Call the voicemail.", mapOf("sim" to SIM), setOf("sim")), Domain.CALLS, needs = Access.PHONE) { Action.CallVoicemail(maybe("sim")) },
    // Few fields: small models fill in what they should leave out.
    Offer(Tool("call", "Call or ring someone.", mapOf("person" to WHO)), Domain.CALLS, basic = true, listed = false, needs = Access.PHONE) { Action.Call(person()) },
    Offer(Tool("missed_calls", "List the calls the user missed lately."), Domain.CALLS, basic = true, listed = false, needs = Access.MISSED_CALLS) { Action.RecentCalls(CallKind.MISSED) },
)

internal val MESSAGE_TOOLS = listOf(
    Offer(Tool("send_sms", "Send an SMS.", mapOf("person" to WHO, "message" to WORDS, "language" to LANGUAGE, "sim" to SIM), setOf("language", "sim")), Domain.MESSAGES, needs = Access.SEND_TEXTS) { Action.SendText(person(), need("message"), language(), simSaid = maybe("sim")) },
    Offer(Tool("write_in_app", "Fill in a message in a chat app, where the user presses Send.", mapOf("person" to WHO, "message" to WORDS, "app" to "${Messenger.entries.joinToString { it.label }}; only if named", "language" to LANGUAGE), setOf("app", "language")), Domain.MESSAGES) { Action.WriteInApp(person(), messenger(), need("message"), language()) },
    Offer(Tool("read_sms", "Read or search SMS.", mapOf("person" to "from whom", "words" to "", "days" to "how many days back, else 2"), setOf("person", "words", "days")), Domain.MESSAGES, needs = Access.READ_TEXTS) { Action.ReadTexts(maybe("person"), maybe("words"), if (maybe("days").isEmpty()) 2 else number("days", 1..365)) },
    Offer(Tool("write_group_message", "Fill in an SMS to several people, where the user presses Send.", mapOf("people" to "names or numbers, with commas", "message" to WORDS)), Domain.MESSAGES) { Action.WriteGroup(people("people"), need("message")) },
    Offer(Tool("send_attachment", "Have the user pick a photo or file for a chat app, and choose there who gets it.", mapOf("app" to "", "kind" to "photo, file or camera", "message" to ""), setOf("message")), Domain.MESSAGES) { Action.SendFile(oneOf("kind"), app(need("app")), maybe("message")) },
    Offer(Tool("send_message", "Send an SMS or WhatsApp message.", mapOf("person" to WHO, "message" to WORDS, "language" to LANGUAGE, "app" to "sms or whatsapp"), setOf("language", "app")), Domain.MESSAGES, basic = true, listed = false) {
        if (maybe("app").equals("whatsapp", ignoreCase = true)) Action.WriteInApp(person(), Messenger.WHATSAPP, need("message"), language()) else Action.SendText(person(), need("message"), language())
    },
    Offer(Tool("read_messages", "Read the latest SMS.", mapOf("person" to "from whom"), setOf("person")), Domain.MESSAGES, basic = true, listed = false, needs = Access.READ_TEXTS) { Action.ReadTexts(maybe("person")) },
)

private const val NOTIFICATION = "such as notification 2, or whom it is from"

internal val NOTIFICATION_TOOLS = listOf(
    Offer(Tool("read_notifications", "Read what came in, from any app such as WhatsApp.", mapOf("from" to "person or app"), setOf("from")), Domain.NOTIFICATIONS, needs = Access.NOTIFICATIONS) { Action.ReadNotifications(maybe("from")) },
    Offer(Tool("read_notifications", "Read what came in, from any app such as WhatsApp."), Domain.NOTIFICATIONS, basic = true, listed = false, needs = Access.NOTIFICATIONS) { Action.ReadNotifications() },
    Offer(Tool("clear_notifications", "Clear notifications.", mapOf("from" to "person or app"), setOf("from")), Domain.NOTIFICATIONS, basic = true, needs = Access.NOTIFICATIONS) { Action.ClearNotifications(maybe("from")) },
    Offer(Tool("reply_to_notification", "Reply to a message from read_notifications.", mapOf("person" to "who wrote it", "message" to WORDS, "language" to LANGUAGE), setOf("language")), Domain.NOTIFICATIONS, basic = true, needs = Access.NOTIFICATIONS) { Action.Reply(Alert(need("person")), need("message"), language()) },
    Offer(Tool("press_notification_button", "Press a button of a notification.", mapOf("id" to NOTIFICATION, "button" to "its name")), Domain.NOTIFICATIONS, needs = Access.NOTIFICATIONS) { Action.PressButton(need("id"), need("button")) },
    Offer(Tool("open_notification", "Open a notification in its app.", mapOf("id" to NOTIFICATION)), Domain.NOTIFICATIONS, needs = Access.NOTIFICATIONS) { Action.OpenNotification(need("id")) },
    Offer(Tool("snooze_notification", "Hide a notification for some minutes.", mapOf("id" to NOTIFICATION, "minutes" to "")), Domain.NOTIFICATIONS, needs = Access.NOTIFICATIONS) { Action.SnoozeNotification(need("id"), number("minutes", 1..10_080)) },
)

private val MAIL = mapOf("to" to "names or addresses, with commas", "subject" to "", "message" to WORDS, "cc" to "", "bcc" to "", "app" to "only if named")

private const val MAIL_ID = "such as mail 2"

internal val EMAIL_TOOLS = listOf(
    Offer(Tool("search_mail", "List or search mail, newest first. Gives ids, subjects and first words: then use read_mail.", mapOf("words" to "", "from" to "person", "account" to "", "unread" to "yes for unread only", "since" to "yesterday or 2026-12-01"), setOf("words", "from", "account", "unread", "since")), Domain.EMAIL, needs = Access.MAILDROID) { Action.SearchMail(MailSearch(maybe("words"), maybe("from"), unread = yes("unread"), since = since()), maybe("account")) },
    Offer(Tool("read_mail", "Read a whole mail from search_mail.", mapOf("id" to MAIL_ID)), Domain.EMAIL, needs = Access.MAILDROID) { Action.ReadWholeMail(need("id")) },
    Offer(Tool("send_mail", "Send an email.", MAIL - "app" + ("account" to "to send from, only if named"), setOf("cc", "bcc", "account")), Domain.EMAIL, needs = Access.MAILDROID) { Action.SendMail(people("to"), others("cc"), others("bcc"), need("subject"), need("message"), maybe("account")) },
    Offer(Tool("reply_to_mail", "Reply to a mail from search_mail.", mapOf("id" to MAIL_ID, "message" to WORDS)), Domain.EMAIL, needs = Access.MAILDROID) { Action.SendMail(emptyList(), emptyList(), emptyList(), "", need("message"), answers = need("id")) },
    Offer(Tool("move_mail", "Move a mail to a folder.", mapOf("id" to MAIL_ID, "folder" to "")), Domain.EMAIL, needs = Access.MAILDROID) { Action.MoveMail(need("id"), need("folder")) },
    Offer(Tool("delete_mail", "Delete a mail.", mapOf("id" to MAIL_ID, "everywhere" to "yes to delete it on the server too"), setOf("everywhere")), Domain.EMAIL, needs = Access.MAILDROID) { Action.DeleteMail(need("id"), yes("everywhere")) },
    Offer(Tool("write_email", "Fill in an email in a mail app, where the user presses Send.", MAIL, setOf("cc", "bcc", "app")), Domain.EMAIL) { email(withFile = false) },
    Offer(Tool("write_email_with_file", "The same with a file that the user picks.", MAIL, setOf("cc", "bcc", "app")), Domain.EMAIL) { email(withFile = true) },
    Offer(Tool("read_mail_notifications", "See which new mail was announced.", mapOf("from" to "person or app"), setOf("from")), Domain.EMAIL, needs = Access.NOTIFICATIONS) { Action.ReadMail(maybe("from")) },
    Offer(Tool("reply_to_mail_notification", "Reply to a mail from read_mail_notifications.", mapOf("person" to "who wrote it", "message" to WORDS, "language" to LANGUAGE), setOf("language")), Domain.EMAIL, needs = Access.NOTIFICATIONS) { Action.Reply(Alert(need("person"), mail = true), need("message"), language()) },
    Offer(Tool("open_mail_app", "Open the mail app.", mapOf("app" to "only if named"), setOf("app")), Domain.EMAIL) { Action.OpenMail(maybe("app")) },
)

private const val PERSON = "name"

internal val CONTACT_TOOLS = listOf(
    Offer(Tool("find_contact", "See someone's numbers, addresses and birthday.", mapOf("person" to PERSON)), Domain.CONTACTS, needs = Access.CONTACTS) { Action.FindContact(need("person")) },
    Offer(Tool("set_relation", "Remember who someone is to the user.", mapOf("relation" to "such as wife or boss", "person" to PERSON)), Domain.CONTACTS) { relation() },
    Offer(Tool("set_contact_preference", "Remember which number, SIM card or chat app to use for someone.", mapOf("person" to PERSON, "what" to listed<Preference>(), "value" to "the number or its end, or the SIM card's or app's name")), Domain.CONTACTS) { Action.Prefer(person(), oneOf("what"), need("value")) },
    Offer(Tool("change_contact", "Add a number or email to a contact, which the user saves.", mapOf("person" to PERSON, "number" to "", "email" to ""), setOf("number", "email")), Domain.CONTACTS, needs = Access.CONTACTS) { Action.ChangeContact(ContactForm(need("person"), maybe("number"), maybe("email"))) },
    Offer(Tool("add_contact", "Fill in a new contact, which the user saves.", mapOf("name" to "full name", "number" to "", "email" to ""), setOf("number", "email")), Domain.CONTACTS) { Action.AddContact(ContactForm(need("name"), maybe("number"), maybe("email"))) },
)

private fun Wish.relation(): Action.OnPhone = plain(need("relation")).removePrefix("my ").let { Action.Keep(Habit("relation:$it", "Your $it", need("person"), need("person"))) }

private fun Wish.email(withFile: Boolean) = Action.WriteEmail(people("to"), others("cc"), others("bcc"), need("subject"), need("message"), maybe("app"), withFile = withFile)

private fun Wish.since(): String = if (maybe("since").isEmpty()) "" else (day(need("since"), today) ?: throw Problem("since must look like 2026-12-01.")).toString()

private fun Wish.people(name: String): List<Person> = need(name).split(',', ';').map(String::trim).filter(String::isNotEmpty).map(::Person)

private fun Wish.others(name: String): List<Person> = if (maybe(name).isEmpty()) emptyList() else people(name)

/** The messenger that was named, or none when it is still to be chosen. */
private fun Wish.messenger(): Messenger? = maybe("app").ifEmpty { null }?.let { name -> Messenger.entries.find { plain(it.label) == plain(name) } ?: throw Problem("app must be one of ${Messenger.entries.joinToString { it.label }}.") }
