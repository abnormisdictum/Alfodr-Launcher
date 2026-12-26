package launcher.sims

import android.content.Context
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import launcher.contracts.Problem
import launcher.contracts.Sim

/** Tells the phone's SIM cards apart. */
class Sims(private val context: Context) {
    private val phone get() = context.getSystemService(TelephonyManager::class.java)

    /** Whether there is more than one in use. This takes no access. */
    fun several(): Boolean = (0 until slots()).count { phone.getSimState(it) == TelephonyManager.SIM_STATE_READY } > 1

    fun all(): List<Sim> = try {
        val cards = context.getSystemService(SubscriptionManager::class.java)
        cards?.activeSubscriptionInfoList.orEmpty().map { Sim(it.subscriptionId, it.displayName?.toString().orEmpty().ifEmpty { "SIM ${it.simSlotIndex + 1}" }, cards.isNetworkRoaming(it.subscriptionId)) }
    } catch (refused: SecurityException) {
        throw Problem("The launcher may not tell your SIM cards apart yet. Allow it in Settings, Phone access.", cause = refused)
    }

    /** The one that Android is set to call with, or null when it is set to ask. */
    fun usualForCalls(): Int? = known(SubscriptionManager.getDefaultVoiceSubscriptionId())

    /** The one that Android is set to text with, or null when it is set to ask. */
    fun usualForTexts(): Int? = known(SubscriptionManager.getDefaultSmsSubscriptionId())

    private fun known(id: Int) = id.takeIf { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID }

    @Suppress("DEPRECATION") // the replacement is only in Android 11 and newer
    private fun slots() = phone?.run { if (Build.VERSION.SDK_INT >= 30) activeModemCount else phoneCount } ?: 0
}
