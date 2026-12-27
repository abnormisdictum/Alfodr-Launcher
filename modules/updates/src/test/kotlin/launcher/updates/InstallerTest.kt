package launcher.updates

import android.app.Application
import android.content.Intent
import android.content.pm.PackageInstaller
import java.security.MessageDigest
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import launcher.contracts.Problem
import launcher.contracts.Release
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35])
class InstallerTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val installer = Installer(app)
    private val apk = installer.fileFor("2.apk").apply { writeText("apk") }
    private val print = MessageDigest.getInstance("SHA-256").digest("apk".toByteArray()).joinToString("") { "%02x".format(it) }

    /** Installs the file while Android answers [status], then [last]. */
    private fun install(vararg answers: Intent) = runBlocking {
        val work = async { runCatching { installer.install(apk, Release("2", "", 3, print)) } }
        while (shadowOf(app).registeredReceivers.none { it.intentFilter.hasAction("${app.packageName}.UPDATED") }) delay(5)
        answers.forEach { app.sendBroadcast(it.setAction("${app.packageName}.UPDATED").setPackage(app.packageName)) }
        while (!work.isCompleted) { shadowOf(android.os.Looper.getMainLooper()).idle(); delay(5) }
        work.await()
    }

    private fun answer(status: Int) = Intent().putExtra(PackageInstaller.EXTRA_STATUS, status)

    @Test fun `opens Android's question and waits for the answer`() {
        val question = Intent("android.question")
        assertTrue(install(answer(PackageInstaller.STATUS_PENDING_USER_ACTION).putExtra(Intent.EXTRA_INTENT, question), answer(PackageInstaller.STATUS_SUCCESS)).isSuccess)
        assertEquals("android.question", shadowOf(app).nextStartedActivity.action)
    }

    @Test fun `says why Android refused`() =
        assertEquals(reason(PackageInstaller.STATUS_FAILURE_CONFLICT), install(answer(PackageInstaller.STATUS_FAILURE_CONFLICT)).exceptionOrNull()?.message)

    @Test fun `a file with another fingerprint never reaches Android`() {
        assertThrows(Problem::class.java) { runBlocking { installer.install(apk, Release("2", "", 3, "ab".repeat(32))) } }
        assertFalse(apk.exists())
        assertTrue(app.packageManager.packageInstaller.mySessions.isEmpty())
    }

    @Test fun `keeps one file only`() {
        installer.fileFor("3.apk")
        assertFalse(apk.exists())
    }
}
