package launcher.catalogue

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

private const val WHO = "A name from the contacts, or a number"
private const val WORDS = "The exact words to send, in the user's language"
private const val LANGUAGE = "Only when the user wants it sent in another language: that language, in English"
private const val SIM = "The SIM card, only when the user names one"

internal val PHONE_TOOLS = listOf(
    Offer(Tool("call", "Call someone. The user is asked first.", mapOf("person" to WHO, "sim" to SIM, "speaker" to "yes to turn the speaker on"), setOf("sim", "speaker")), Domain.PHONE) { Action.Call(person(), maybe("sim"), yes("speaker")) },
    Offer(Tool("recent_calls", "List the latest calls.", mapOf("kind" to listed<CallKind>()), setOf("kind")), Domain.PHONE) { Action.RecentCalls(oneOf("kind", CallKind.ALL)) },
    Offer(Tool("call_in_app", "Call someone through an app such as WhatsApp or Signal. The user is asked first.", mapOf("person" to WHO, "app" to "The app, only when the user names one", "video" to "yes for a video call"), setOf("app", "video")), Domain.PHONE, needs = Access.CONTACTS) { Action.CallInApp(person(), maybe("app"), yes("video")) },
    Offer(Tool("answer_call", "Pick up the call that is ringing."), Domain.PHONE, needs = Access.ANSWER_CALLS) { Action.AnswerCall },
    Offer(Tool("end_call", "Hang up, or decline the call that is ringing."), Domain.PHONE, needs = Access.ANSWER_CALLS) { Action.EndCall },
    Offer(Tool("call_voicemail", "Call the voicemail. The user is asked first.", mapOf("sim" to SIM), setOf("sim")), Domain.PHONE) { Action.CallVoicemail(maybe("sim")) },
    // Few fields: small models fill in what they should leave out.
    Offer(Tool("call", "Call someone. The user is asked first.", mapOf("person" to WHO)), null, basic = true) { Action.Call(person()) },
    Offer(Tool("missed_calls", "List the calls the user missed lately."), null, basic = true) { Action.RecentCalls(CallKind.MISSED) },
)

internal val MESSAGE_TOOLS = listOf(
    Offer(Tool("send_sms", "Send a text message (SMS). The user is asked first.", mapOf("person" to WHO, "message" to WORDS, "language" to LANGUAGE, "sim" to SIM), setOf("language", "sim")), Domain.MESSAGES) { Action.SendText(person(), need("message"), language(), simSaid = maybe("sim")) },
    Offer(Tool("write_in_app", "Fill in a message in a messenger app. The user is asked first, and presses Send there.", mapOf("person" to WHO, "message" to WORDS, "app" to "One of ${Messenger.entries.joinToString { it.label }}. Leave it out when the user named none", "language" to LANGUAGE), setOf("app", "language")), Domain.MESSAGES) { Action.WriteInApp(person(), messenger(), need("message"), language()) },
    Offer(Tool("read_sms", "Read or search text messages (SMS).", mapOf("person" to "Only those from this person", "words" to "Only those with these words", "days" to "How many days back, 2 if you leave it out"), setOf("person", "words", "days")), Domain.MESSAGES, needs = Access.READ_TEXTS) { Action.ReadTexts(maybe("person"), maybe("words"), if (maybe("days").isEmpty()) 2 else number("days", 1..365)) },
    Offer(Tool("write_group_message", "Open the messages app with several people and the words filled in. The user is asked first, and presses Send there.", mapOf("people" to "Names or numbers, with commas between them", "message" to WORDS)), Domain.MESSAGES) { Action.WriteGroup(people("people"), need("message")) },
    Offer(Tool("send_attachment", "Let the user pick a photo or file, and hand it to a messages app, where they choose who gets it.", mapOf("app" to "The app's name", "kind" to "photo, file or camera", "message" to "Words to go with it"), setOf("message")), Domain.MESSAGES) { Action.SendFile(oneOf("kind"), app(need("app")), maybe("message")) },
    Offer(Tool("send_message", "Send a text message, or fill in a WhatsApp message. The user is asked first.", mapOf("person" to WHO, "message" to WORDS, "language" to LANGUAGE, "app" to "sms or whatsapp"), setOf("language", "app")), null, basic = true) {
        if (maybe("app").equals("whatsapp", ignoreCase = true)) Action.WriteInApp(person(), Messenger.WHATSAPP, need("message"), language()) else Action.SendText(person(), need("message"), language())
    },
    Offer(Tool("read_messages", "Read the latest text messages (SMS).", mapOf("person" to "Only those from this person"), setOf("person")), null, basic = true, needs = Access.READ_TEXTS) { Action.ReadTexts(maybe("person")) },
)

private const val NOTIFICATION = "Its id, such as notification 2, or whom it is from"

internal val NOTIFICATION_TOOLS = listOf(
    Offer(Tool("read_notifications", "Read what came in from all apps, such as WhatsApp and mail.", mapOf("from" to "Only those from this person or app"), setOf("from")), Domain.NOTIFICATIONS, needs = Access.NOTIFICATIONS) { Action.ReadNotifications(maybe("from")) },
    Offer(Tool("read_notifications", "Read what came in from all apps, such as WhatsApp and mail."), null, basic = true, needs = Access.NOTIFICATIONS) { Action.ReadNotifications() },
    Offer(Tool("clear_notifications", "Clear the notifications that wait on the phone.", mapOf("from" to "Only those from this person or app"), setOf("from")), Domain.NOTIFICATIONS, basic = true, needs = Access.NOTIFICATIONS) { Action.ClearNotifications(maybe("from")) },
    Offer(Tool("reply_to_notification", "Reply to a message that read_notifications showed. The user is asked first.", mapOf("person" to "Who wrote it", "message" to WORDS, "language" to LANGUAGE), setOf("language")), Domain.NOTIFICATIONS, basic = true, needs = Access.NOTIFICATIONS) { Action.Reply(Alert(need("person")), need("message"), language()) },
    Offer(Tool("press_notification_button", "Press a button that a notification has, such as Archive. The user is asked first.", mapOf("id" to NOTIFICATION, "button" to "The button's name, as read_notifications showed it")), Domain.NOTIFICATIONS, needs = Access.NOTIFICATIONS) { Action.PressButton(need("id"), need("button")) },
    Offer(Tool("open_notification", "Open a notification in its app.", mapOf("id" to NOTIFICATION)), Domain.NOTIFICATIONS, needs = Access.NOTIFICATIONS) { Action.OpenNotification(need("id")) },
    Offer(Tool("snooze_notification", "Hide a notification for a while.", mapOf("id" to NOTIFICATION, "minutes" to "How many minutes")), Domain.NOTIFICATIONS, needs = Access.NOTIFICATIONS) { Action.SnoozeNotification(need("id"), number("minutes", 1..10_080)) },
)

private val MAIL = mapOf("to" to "Names from the contacts or addresses, with commas between them", "subject" to "The subject", "message" to WORDS, "cc" to "As to", "bcc" to "As to", "app" to "The mail app, only when the user names one")

private const val MAIL_ID = "Its id, such as mail 2"

internal val EMAIL_TOOLS = listOf(
    Offer(Tool("search_mail", "Search the user's mail, the newest first. It gives only an id, the subject and the first words of each. To know what a mail says, read it with read_mail.", mapOf("words" to "Words in it", "from" to "Only those from this person", "account" to "Only this account", "unread" to "yes for unread mail only", "since" to "Such as yesterday or 2026-12-01"), setOf("words", "from", "account", "unread", "since")), Domain.EMAIL, needs = Access.MAILDROID) { Action.SearchMail(MailSearch(maybe("words"), maybe("from"), unread = yes("unread"), since = since()), maybe("account")) },
    Offer(Tool("read_mail", "Read all the text of a mail that search_mail found.", mapOf("id" to MAIL_ID)), Domain.EMAIL, needs = Access.MAILDROID) { Action.ReadWholeMail(need("id")) },
    Offer(Tool("send_mail", "Send an email. The user is asked first.", MAIL - "app" + ("account" to "The account to send it from, only when the user names one"), setOf("cc", "bcc", "account")), Domain.EMAIL, needs = Access.MAILDROID) { Action.SendMail(people("to"), others("cc"), others("bcc"), need("subject"), need("message"), maybe("account")) },
    Offer(Tool("reply_to_mail", "Reply to a mail that search_mail found. The user is asked first.", mapOf("id" to MAIL_ID, "message" to WORDS)), Domain.EMAIL, needs = Access.MAILDROID) { Action.SendMail(emptyList(), emptyList(), emptyList(), "", need("message"), answers = need("id")) },
    Offer(Tool("move_mail", "Move a mail to another folder. The user is asked first.", mapOf("id" to MAIL_ID, "folder" to "The folder's name")), Domain.EMAIL, needs = Access.MAILDROID) { Action.MoveMail(need("id"), need("folder")) },
    Offer(Tool("delete_mail", "Delete a mail. The user is asked first.", mapOf("id" to MAIL_ID, "everywhere" to "yes to delete it at the mail provider too"), setOf("everywhere")), Domain.EMAIL, needs = Access.MAILDROID) { Action.DeleteMail(need("id"), yes("everywhere")) },
    Offer(Tool("write_email", "Fill in an email in the user's mail app. The user is asked first, and presses Send there.", MAIL, setOf("cc", "bcc", "app")), Domain.EMAIL) { email(withFile = false) },
    Offer(Tool("write_email_with_file", "As write_email, with a file that the user picks.", MAIL, setOf("cc", "bcc", "app")), Domain.EMAIL) { email(withFile = true) },
    Offer(Tool("read_mail_notifications", "Read the notifications of new mail that wait: only who wrote and the subject, never what a mail says.", mapOf("from" to "Only those from this person or app"), setOf("from")), Domain.EMAIL, needs = Access.NOTIFICATIONS) { Action.ReadMail(maybe("from")) },
    Offer(Tool("reply_to_mail_notification", "Reply to a mail that read_mail_notifications showed, if its app allows that. The user is asked first.", mapOf("person" to "Who wrote it", "message" to WORDS, "language" to LANGUAGE), setOf("language")), Domain.EMAIL, needs = Access.NOTIFICATIONS) { Action.Reply(Alert(need("person"), mail = true), need("message"), language()) },
    Offer(Tool("open_mail_app", "Open the mail app.", mapOf("app" to "Which one, only when the user names one"), setOf("app")), Domain.EMAIL) { Action.OpenMail(maybe("app")) },
)

private const val PERSON = "A name from the contacts"

internal val CONTACT_TOOLS = listOf(
    Offer(Tool("find_contact", "See a person's numbers, addresses and birthday.", mapOf("person" to PERSON)), Domain.CONTACTS, needs = Access.CONTACTS) { Action.FindContact(need("person")) },
    Offer(Tool("add_contact", "Open the contacts app with a new person filled in. The user is asked first, and saves it there.", mapOf("name" to "The full name", "number" to "The phone number", "email" to "The email address"), setOf("number", "email")), Domain.CONTACTS) { Action.AddContact(ContactForm(need("name"), maybe("number"), maybe("email"))) },
    Offer(Tool("change_contact", "Open the contacts app to add a number or email address to someone. The user is asked first, and saves it there.", mapOf("person" to PERSON, "number" to "The number to add", "email" to "The address to add"), setOf("number", "email")), Domain.CONTACTS, needs = Access.CONTACTS) { Action.ChangeContact(ContactForm(need("person"), maybe("number"), maybe("email"))) },
    Offer(Tool("set_contact_preference", "Remember which number, SIM card or messenger app to use for someone. The user is asked first.", mapOf("person" to PERSON, "what" to listed<Preference>(), "value" to "The number or its end, or the name of the SIM card or app")), Domain.CONTACTS) { Action.Prefer(person(), oneOf("what"), need("value")) },
    Offer(Tool("set_relation", "Remember who someone is to the user, such as wife or boss. The user is asked first.", mapOf("relation" to "Such as wife, boss or dentist", "person" to PERSON)), Domain.CONTACTS) { relation() },
)

private fun Wish.relation(): Action = plain(need("relation")).removePrefix("my ").let { Action.Keep(Habit("relation:$it", "Your $it", need("person"), need("person"))) }

private fun Wish.email(withFile: Boolean) = Action.WriteEmail(people("to"), others("cc"), others("bcc"), need("subject"), need("message"), maybe("app"), withFile = withFile)

private fun Wish.since(): String = if (maybe("since").isEmpty()) "" else (day(need("since"), today) ?: throw Problem("since must look like 2026-12-01.")).toString()

private fun Wish.people(name: String): List<Person> = need(name).split(',', ';').map(String::trim).filter(String::isNotEmpty).map(::Person)

private fun Wish.others(name: String): List<Person> = if (maybe(name).isEmpty()) emptyList() else people(name)

/** The messenger that was named, or none when it is still to be chosen. */
private fun Wish.messenger(): Messenger? = maybe("app").ifEmpty { null }?.let { name -> Messenger.entries.find { plain(it.label) == plain(name) } ?: throw Problem("app must be one of ${Messenger.entries.joinToString { it.label }}.") }
