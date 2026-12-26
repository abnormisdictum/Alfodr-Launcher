package launcher.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location as Fix
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import launcher.contracts.Position
import launcher.contracts.Problem

/** Tells where the phone is, once each time it is asked. It uses the satellites only: finding a place by networks would tell another company. */
class Location(private val context: Context) {
    private val manager get() = context.getSystemService(LocationManager::class.java)

    suspend fun now(): Position = try {
        if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) throw Problem("Location is switched off in Android's settings.")
        val fix = withTimeoutOrNull(MOST_WAIT_MS) { fresh() } ?: manager.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: throw Problem("The phone can't see the satellites here. Try again near a window or outside.")
        Position(fix.latitude, fix.longitude, fix.accuracy.toInt(), fix.time)
    } catch (refused: SecurityException) {
        throw Problem("The launcher may not see where you are. You can switch it on in Settings, Phone access.", cause = refused)
    }

    @SuppressLint("MissingPermission") // [now] tells when it is missing
    @Suppress("DEPRECATION") // the replacement is only in Android 11 and newer
    private suspend fun fresh(): Fix? = suspendCancellableCoroutine { waiting ->
        if (Build.VERSION.SDK_INT >= 30) {
            val stop = CancellationSignal()
            waiting.invokeOnCancellation { stop.cancel() }
            manager.getCurrentLocation(LocationManager.GPS_PROVIDER, stop, context.mainExecutor) { waiting.resume(it) }
        } else {
            val listener = LocationListener { waiting.resume(it) }
            waiting.invokeOnCancellation { manager.removeUpdates(listener) }
            manager.requestSingleUpdate(LocationManager.GPS_PROVIDER, listener, Looper.getMainLooper())
        }
    }

    private companion object {
        const val MOST_WAIT_MS = 20_000L
    }
}
