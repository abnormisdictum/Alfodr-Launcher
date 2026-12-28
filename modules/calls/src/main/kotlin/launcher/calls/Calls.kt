package launcher.calls

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.Settings
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import launcher.contracts.Arrived
import launcher.contracts.CallKind
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.Sim

/** Places calls and lists the latest ones. */
@SuppressLint("MissingPermission") // The app asks before, and [allowed] tells what is missing.
class Calls(private val context: Context) {

    /** Calls [person], from [sim] if one is given. False when the phone app was only opened with the number: Android leaves emergency numbers and codes to it. */
    fun call(person: Person, sim: Sim?, speaker: Boolean): Boolean = allowed("make calls") {
        val number = Uri.fromParts("tel", person.number, null)
        val atOnce = person.number.none { it in "*#" } && !isEmergency(person.number)
        if (atOnce) place(number, sim, speaker) else openPhoneApp(number)
        atOnce
    }

    fun callVoicemail(sim: Sim?) = allowed("make calls") {
        place(Uri.fromParts("voicemail", "", null), sim, speaker = false)
    }

    /** Hands the call to Android itself, which shows it in the person's own phone app. Another phone app may answer a mere wish to call, and then Android asks which one to use. */
    private fun place(number: Uri, sim: Sim?, speaker: Boolean) {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) throw Problem("This device can't make calls.")
        val extras = Bundle()
        if (sim != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, line(sim))
        if (speaker) extras.putBoolean(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, true)
        telecom.placeCall(number, extras)
    }

    private fun openPhoneApp(number: Uri) = try {
        context.startActivity(Intent(Intent.ACTION_DIAL, number).setPackage(telecom.defaultDialerPackage).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (missing: ActivityNotFoundException) {
        throw Problem("There is no phone app on this device.", cause = missing)
    }

    @Suppress("DEPRECATION") // Android has no other way for an app that isn't the phone app
    fun answer() = allowed("answer calls") { telecom.acceptRingingCall() }

    /** Hangs up, or declines the call that rings. */
    @Suppress("DEPRECATION") // as above
    fun end() = allowed("end calls") { if (!telecom.endCall()) throw Problem("There is no call that the launcher can end.") }

    /** What may keep a call from working now, or "". */
    fun warning(): String = when {
        context.getSystemService(AudioManager::class.java).mode == AudioManager.MODE_IN_CALL -> "You are in a call already"
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 -> "Flight mode is on, so this can only work over Wi-Fi"
        else -> ""
    }

    private val telecom get() = context.getSystemService(TelecomManager::class.java)
    private val phone get() = context.getSystemService(TelephonyManager::class.java)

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

    private fun isEmergency(number: String) = runCatching { phone.isEmergencyNumber(number) }.getOrDefault(false)

    /** Android's own name for calling with [sim]. */
    private fun line(sim: Sim): PhoneAccountHandle = telecom.callCapablePhoneAccounts.find { numberOf(it) == sim.id } ?: throw Problem("${sim.name} can't make calls now.")

    private fun numberOf(line: PhoneAccountHandle): Int? = if (Build.VERSION.SDK_INT >= 30) phone.getSubscriptionId(line) else line.id.toIntOrNull()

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
