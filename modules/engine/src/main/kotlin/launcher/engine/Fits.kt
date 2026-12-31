package launcher.engine

import android.app.ActivityManager
import android.content.Context
import java.io.File
import launcher.contracts.Problem

/** A model that fills most of the memory would make Android close everything else. */
internal fun checkFits(context: Context, file: File) {
    val memory = ActivityManager.MemoryInfo().also(context.getSystemService(ActivityManager::class.java)::getMemoryInfo)
    if (file.length() > memory.totalMem / 2) throw Problem("This AI model is too large for your phone's memory. Choose a smaller one.")
    if ("asimddp" !in File("/proc/cpuinfo").readText()) throw Problem("This phone's processor is too old for the AI on the phone.")
}
