package launcher.calls

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import launcher.contracts.Arrived
import launcher.contracts.CallKind
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.Sim

/** Places calls and lists the latest ones. */
class Calls(private val context: Context) {

    /** Calls [person], from [sim] if one is given. False when the phone app was only opened with the number: Android leaves emergency numbers and codes to it. */
    fun call(person: Person, sim: Sim?, speaker: Boolean): Boolean = allowed("make calls") {
        val atOnce = person.number.none { it in "*#" } && !isEmergency(person.number)
        val intent = Intent(if (atOnce) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.fromParts("tel", person.number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (sim != null) intent.putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, line(sim))
        if (speaker) intent.putExtra(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, true)
        try {
            context.startActivity(intent)
        } catch (missing: ActivityNotFoundException) {
            throw Problem("This device can't make calls.", cause = missing)
        }
        atOnce
    }

    /** The calls of this [kind] since [since] (milliseconds), the latest first. */
    fun recent(kind: CallKind, since: Long): List<Arrived> = allowed("see your calls") {
        val types = TYPES.filterKeys { kind == CallKind.ALL || kind == it }.values.flatten()
        val query = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${CallLog.Calls.TYPE} IN (${types.joinToString()}) AND ${CallLog.Calls.DATE} > ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(since.toString()))
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${CallLog.Calls.DATE} DESC")
        }
        context.contentResolver.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.PHONE_ACCOUNT_ID), query, null)
            ?.use { row -> generateSequence { if (row.moveToNext()) oneCall(row) else null }.take(MOST).toList() }.orEmpty()
    }

    private fun oneCall(row: Cursor) = Arrived(row.getString(1)?.ifBlank { null } ?: row.getString(0)?.ifBlank { null } ?: "Unknown", nameOf(row.getInt(3)), row.getLong(2), row.getString(4)?.toIntOrNull())

    private fun nameOf(type: Int) = when (type) {
        in TYPES.getValue(CallKind.MISSED) -> "Missed call"
        in TYPES.getValue(CallKind.MADE) -> "Call made"
        else -> "Call received"
    }

    private fun isEmergency(number: String) = runCatching { context.getSystemService(TelephonyManager::class.java).isEmergencyNumber(number) }.getOrDefault(false)

    /** Android's own name for calling with [sim]. */
    private fun line(sim: Sim): PhoneAccountHandle = context.getSystemService(TelecomManager::class.java).callCapablePhoneAccounts.find { numberOf(it) == sim.id } ?: throw Problem("${sim.name} can't make calls now.")

    private fun numberOf(line: PhoneAccountHandle): Int? = if (Build.VERSION.SDK_INT >= 30) context.getSystemService(TelephonyManager::class.java).getSubscriptionId(line) else line.id.toIntOrNull()

    private fun <T> allowed(what: String, block: () -> T): T = try {
        block()
    } catch (refused: SecurityException) {
        throw Problem("The launcher may not $what yet. Allow it in Settings, Phone access.", cause = refused)
    }

    private companion object {
        const val MOST = 20
        val TYPES = mapOf(
            CallKind.MISSED to listOf(CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE),
            CallKind.RECEIVED to listOf(CallLog.Calls.INCOMING_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE),
            CallKind.MADE to listOf(CallLog.Calls.OUTGOING_TYPE),
        )
    }
}
