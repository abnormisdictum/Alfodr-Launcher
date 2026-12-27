package launcher.app

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.io.File
import launcher.contracts.MailSearch
import launcher.contracts.NewMail
import launcher.contracts.Problem
import launcher.maildroid.Maildroid
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowApplicationPackageManager
import org.robolectric.shadows.ShadowContentResolver

/** MailDaemon's side of the door, which gives [answer] to everything. */
class FakeMaildroid(var answer: String?) : EmptyProvider() {
    val asked = mutableListOf<Pair<String, JSONObject>>()

    /** The files that it gives as pictures of a mail; null while that is switched off there. */
    var pictures: List<File>? = null

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        asked += method to JSONObject(extras!!.getString("request")!!)
        if (method == "picture") return Bundle().apply {
            putString("answer", if (pictures == null) """{"error":"off"}""" else """{"count":${pictures!!.size}}""")
            putParcelableArrayList("pictures", ArrayList(pictures.orEmpty().map { ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY) }))
        }
        return answer?.let { Bundle().apply { putString("answer", it) } }
    }
}

/** Robolectric can't check signatures, so this says which one the installed app has. */
@Implements(className = "android.app.ApplicationPackageManager", isInAndroidSdk = false)
class SignedPackages : ShadowApplicationPackageManager() {
    @Implementation
    fun hasSigningCertificate(name: String, certificate: ByteArray, kind: Int) = kind == PackageManager.CERT_INPUT_SHA256 && certificate.joinToString("") { "%02x".format(it) } == signedWith

    companion object { var signedWith = "" }
}

const val REAL_MAILDROID = "aff9f629f19d9c9822a4b7e32c0807a56ca61b7ddc33a1d8680a1f08db3720dd"

/** Puts [fake] on the simulated phone as the MailDaemon app. */
fun installMaildroid(context: Context, fake: FakeMaildroid, signedWith: String = REAL_MAILDROID) {
    SignedPackages.signedWith = signedWith
    val door = ProviderInfo().apply { packageName = "mail"; name = "Door"; authority = Maildroid.AUTHORITY; exported = true }
    shadowOf(context.packageManager).installPackage(PackageInfo().apply { packageName = "mail"; providers = arrayOf(door) })
    fake.attachInfo(context, door)
    ShadowContentResolver.registerProviderInternal(Maildroid.AUTHORITY, fake)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SignedPackages::class], application = android.app.Application::class)
class MaildroidTest {
    private val context = RuntimeEnvironment.getApplication()
    private val fake = FakeMaildroid("{}")

    private fun installed(signedWith: String = REAL_MAILDROID): Maildroid {
        installMaildroid(context, fake, signedWith)
        return Maildroid(context)
    }

    private fun problem(block: () -> Unit) = assertThrows(Problem::class.java, block).message

    @Test fun `says where to switch it on when the door is closed`() = assertTrue("MailDaemon's settings" in problem { Maildroid(context).accounts() })

    @Test fun `asks nothing of an app that isn't the real MailDaemon`() {
        val door = installed(signedWith = "00ff")
        assertTrue("isn't the real one" in problem { door.accounts() })
        assertEquals(0, fake.asked.size)
    }

    @Test fun `searches with only what was given`() {
        val door = installed()
        fake.answer = """{"mails":[{"id":"7","account":"a","from":"Anna","fromAddress":"anna@example.org","subject":"Hi","at":5,"unread":true,"start":"Are"}]}"""
        assertEquals("anna@example.org", door.search(MailSearch(words = "hi")).single().fromAddress)
        assertEquals("search", fake.asked.single().first)
        assertEquals(setOf("words", "unreadOnly", "limit"), fake.asked.single().second.keys().asSequence().toSet())
    }

    @Test fun `sends once, and never says that a lost answer means it failed`() {
        val door = installed()
        val mail = NewMail("a", listOf("anna@example.org"), emptyList(), emptyList(), "Late", "Sorry")
        fake.answer = null
        assertTrue("Nobody can tell" in problem { door.send(mail) })
        assertEquals(1, fake.asked.size)
        assertEquals("""["anna@example.org"]""", fake.asked.single().second.getJSONArray("to").toString())
        assertTrue(fake.asked.single().second.getString("requestId").isNotEmpty())
    }
}
