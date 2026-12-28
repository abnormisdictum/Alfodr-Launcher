package launcher.logbook

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.text.format.Formatter
import androidx.annotation.RequiresApi
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** The phone, Android and the launcher's version. */
internal fun aboutPhone(context: Context): String {
    val app = context.packageManager.getPackageInfo(context.packageName, 0)
    val memory = ActivityManager.MemoryInfo().also(context.getSystemService(ActivityManager::class.java)::getMemoryInfo)
    return """
        ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), ${Build.DISPLAY}
        Launcher ${app.versionName} (${app.longVersionCode})
        Memory: ${Formatter.formatShortFileSize(context, memory.availMem)} free of ${Formatter.formatShortFileSize(context, memory.totalMem)}
    """.trimIndent()
}

/** Why Android says that the launcher's processes ended after the moment [since]: crashes, too little memory, no answer. */
internal fun lastEnds(context: Context, since: Long): String =
    if (Build.VERSION.SDK_INT < 30) "Android tells this from version 11 on."
    else context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, MOST_ENDS).filter { it.timestamp > since }.joinToString("\n", transform = ::oneEnd)

@RequiresApi(30)
private fun oneEnd(end: ApplicationExitInfo): String {
    val at = Instant.ofEpochMilli(end.timestamp).atZone(ZoneId.systemDefault()).toLocalDateTime()
    return "$at  ${end.processName}: ${nameOf(end.reason)}, status ${end.status}, with ${maxOf(end.pss, end.rss) / 1024} MB. ${end.description.orEmpty()}" + if (end.reason == ApplicationExitInfo.REASON_ANR) "\n" + stuckAt(end) else ""
}

/** What the launcher was doing while it gave no answer. */
@RequiresApi(30)
private fun stuckAt(end: ApplicationExitInfo): String = try {
    end.traceInputStream?.bufferedReader()?.useLines { it.take(MOST_LINES).joinToString("\n") }.orEmpty()
} catch (_: IOException) {
    ""
}

@RequiresApi(30)
private fun nameOf(reason: Int) = when (reason) {
    ApplicationExitInfo.REASON_CRASH -> "crashed"
    ApplicationExitInfo.REASON_CRASH_NATIVE -> "crashed in an engine"
    ApplicationExitInfo.REASON_ANR -> "gave no answer"
    ApplicationExitInfo.REASON_LOW_MEMORY -> "too little memory"
    ApplicationExitInfo.REASON_SIGNALED -> "ended by the system"
    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "used too much"
    ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED -> "ended by the person"
    ApplicationExitInfo.REASON_EXIT_SELF -> "ended itself"
    else -> "reason $reason"
}

/** Android's own log after the moment [since], or its end when that is 0. An app sees only the lines about itself there. */
internal fun systemNotes(since: Long): String = try {
    ProcessBuilder("logcat", "-d", "-v", "threadtime", "-t", if (since == 0L) "$MOST_SYSTEM_LINES" else secondsOf(since)).redirectErrorStream(true).start()
        .inputStream.bufferedReader().use { it.readLines() }.filterNot { it.startsWith("--------- ") }.takeLast(MOST_SYSTEM_LINES).joinToString("\n")
} catch (_: IOException) {
    ""
}

/** [moment] as logcat takes it. */
private fun secondsOf(moment: Long) = "%d.%03d".format(Locale.ROOT, moment / 1000, moment % 1000)

private const val MOST_ENDS = 10
private const val MOST_LINES = 200
private const val MOST_SYSTEM_LINES = 3000
