package launcher.contacts

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.Data
import launcher.contracts.About
import launcher.contracts.Alike
import launcher.contracts.App
import launcher.contracts.AppCall
import launcher.contracts.ContactForm
import launcher.contracts.Person
import launcher.contracts.Problem

/** Finds people in the phone's contacts. */
class Contacts(private val context: Context) {

    /** Who [said] can mean, with one entry for each of their numbers. A number is taken as it is. */
    fun find(said: String): List<Person> {
        if (isNumber(said)) return listOf(Person(said, said.filter { it.isDigit() || it in "+*#" }))
        return matching(said, all()).ifEmpty { atWork(said) }.distinctBy { endOf(it.number) }
    }

    /** The email addresses of those whom [said] can mean, each as a [Person] with the address for a number. An address is taken as it is. */
    fun addresses(said: String): List<Person> = if ('@' in said) listOf(Person(said, said)) else matching(said, emails()).distinctBy { it.number.lowercase() }

    /** Where those live whom [said] can mean, each as a [Person] with the postal address for a number. */
    fun homes(said: String): List<Person> = matching(said, others().filter { it.kind == LINES[StructuredPostal.CONTENT_ITEM_TYPE] })

    /** What there is about everyone whom [said] can mean. */
    fun about(said: String): List<About> = matching(said, all() + emails() + others()).groupBy(Person::name).map { (name, rows) -> About(name, rows.map { "${it.kind}: ${it.number}" }.distinct()) }

    /** Those in the contacts who may be the person in [form] already: they share the number or the address, or have a similar name. */
    fun alike(form: ContactForm): List<Alike> = alike(form, all() + emails())

    /** The calls that other apps, such as WhatsApp and Signal, offer for the people whom [said] can mean. */
    fun appCalls(said: String): List<AppCall> {
        val ways = rows(Data.CONTENT_URI, arrayOf(Data.DISPLAY_NAME, Data._ID, Data.MIMETYPE), "${Data.MIMETYPE} IN (${APP_CALLS.keys.joinToString { "'$it'" }})") { row ->
            APP_CALLS.getValue(row.getString(2)).let { (app, video) -> AppCall(row.getString(0).orEmpty(), app, row.getLong(1), row.getString(2), video) }
        }
        val meant = find(said).map(Person::name).toSet()
        return ways.filter { it.person in meant }
    }

    /** The name that belongs to [number], or the number itself. */
    fun nameOf(number: String): String {
        val end = endOf(number)
        return if (end.length < COMPARED) number else all().find { endOf(it.number) == end }?.name ?: number
    }

    private fun isNumber(said: String) = said.count(Char::isDigit) >= 3 && said.none(Char::isLetter)

    private fun all(): List<Person> = numbers(Phone.CONTENT_URI)

    /** Contacts of a work profile, as far as the company lets other apps search them. */
    private fun atWork(said: String): List<Person> = numbers(Phone.ENTERPRISE_CONTENT_FILTER_URI.buildUpon().appendPath(said).appendQueryParameter(ContactsContract.DIRECTORY_PARAM_KEY, "${ContactsContract.Directory.ENTERPRISE_DEFAULT}").build()).let { matching(said, it) }

    private fun numbers(where: Uri) = rows(where, NUMBERS, order = Phone.IS_SUPER_PRIMARY + " DESC", read = ::person).filter { it.name.isNotBlank() && it.number.isNotBlank() }

    private fun emails(): List<Person> = rows(Email.CONTENT_URI, arrayOf(Email.DISPLAY_NAME_PRIMARY, Email.ADDRESS, Email.TYPE, Email.LABEL, Email.IS_SUPER_PRIMARY)) { row ->
        Person(row.getString(0).orEmpty(), row.getString(1).orEmpty(), Email.getTypeLabel(context.resources, row.getInt(2), row.getString(3)).toString(), row.getInt(4) == 1)
    }.filter { it.name.isNotBlank() && '@' in it.number }

    /** Birthdays, postal addresses and companies, each as a line of its own. */
    private fun others(): List<Person> = rows(Data.CONTENT_URI, arrayOf(Data.DISPLAY_NAME, Data.MIMETYPE, Data.DATA1, Data.DATA2), "${Data.MIMETYPE} IN (${LINES.keys.joinToString { "'$it'" }})") { row ->
        val kind = if (row.getString(1) == Event.CONTENT_ITEM_TYPE && row.getInt(3) != Event.TYPE_BIRTHDAY) "Date" else LINES.getValue(row.getString(1))
        Person(row.getString(0).orEmpty(), row.getString(2).orEmpty(), kind)
    }.filter { it.name.isNotBlank() && it.number.isNotBlank() }

    private fun <T> rows(where: Uri, columns: Array<String>, which: String? = null, order: String? = null, read: (Cursor) -> T): List<T> = try {
        context.contentResolver.query(where, columns, which, null, order)?.use { row -> generateSequence { if (row.moveToNext()) read(row) else null }.toList() }.orEmpty()
    } catch (refused: SecurityException) {
        throw Problem("The launcher may not see your contacts yet. Allow it in Settings, Phone access.", cause = refused)
    }

    private fun person(row: Cursor) = Person(
        name = row.getString(0).orEmpty(),
        number = row.getString(2) ?: row.getString(1).orEmpty(),
        kind = Phone.getTypeLabel(context.resources, row.getInt(3), row.getString(4)).toString(),
        usual = row.getInt(5) == 1,
    )

    private companion object {
        val NUMBERS = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.NORMALIZED_NUMBER, Phone.TYPE, Phone.LABEL, Phone.IS_SUPER_PRIMARY)
        val LINES = mapOf(Event.CONTENT_ITEM_TYPE to "Birthday", StructuredPostal.CONTENT_ITEM_TYPE to "Address", Organization.CONTENT_ITEM_TYPE to "Company")

        private const val ROW = "vnd.android.cursor.item/vnd."
        private val WHATSAPP = App("com.whatsapp", "WhatsApp")
        private val WHATSAPP_BUSINESS = App("com.whatsapp.w4b", "WhatsApp Business")
        private val SIGNAL = App("org.thoughtcrime.securesms", "Signal")
        private val TELEGRAM = App("org.telegram.messenger", "Telegram")

        /** The marks that these apps leave in the contacts, each with its app and whether it is for a video call. */
        val APP_CALLS = mapOf(
            ROW + "com.whatsapp.voip.call" to (WHATSAPP to false), ROW + "com.whatsapp.video.call" to (WHATSAPP to true),
            ROW + "com.whatsapp.w4b.voip.call" to (WHATSAPP_BUSINESS to false), ROW + "com.whatsapp.w4b.video.call" to (WHATSAPP_BUSINESS to true),
            ROW + "org.thoughtcrime.securesms.call" to (SIGNAL to false), ROW + "org.thoughtcrime.securesms.videocall" to (SIGNAL to true),
            ROW + "org.telegram.messenger.android.call" to (TELEGRAM to false), ROW + "org.telegram.messenger.android.call.video" to (TELEGRAM to true),
        )
    }
}
