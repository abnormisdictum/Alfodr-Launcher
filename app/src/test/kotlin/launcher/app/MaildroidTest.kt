package launcher.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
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

/** Maildroid's side of the door, which gives [answer] to everything. */
class FakeMaildroid(var answer: String?) : ContentProvider() {
    val asked = mutableListOf<Pair<String, JSONObject>>()

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        asked += method to JSONObject(extras!!.getString("request")!!)
        return answer?.let { Bundle().apply { putString("answer", it) } }
    }

    override fun onCreate() = true
    override fun query(uri: Uri, columns: Array<String>?, where: String?, values: Array<String>?, order: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, where: String?, values: Array<String>?) = 0
    override fun update(uri: Uri, change: ContentValues?, where: String?, values: Array<String>?) = 0
}

/** Robolectric can't check signatures, so this says which one the installed app has. */
@Implements(className = "android.app.ApplicationPackageManager", isInAndroidSdk = false)
class SignedPackages : ShadowApplicationPackageManager() {
    @Implementation
    fun hasSigningCertificate(name: String, certificate: ByteArray, kind: Int) = kind == PackageManager.CERT_INPUT_SHA256 && certificate.joinToString("") { "%02x".format(it) } == signedWith

    companion object { var signedWith = "" }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SignedPackages::class], application = android.app.Application::class)
class MaildroidTest {
    private val context = RuntimeEnvironment.getApplication()
    private val fake = FakeMaildroid("{}")

    private fun installed(signedWith: String = "aff9f629f19d9c9822a4b7e32c0807a56ca61b7ddc33a1d8680a1f08db3720dd"): Maildroid {
        SignedPackages.signedWith = signedWith
        val door = ProviderInfo().apply { packageName = "mail"; name = "Door"; authority = Maildroid.AUTHORITY; exported = true }
        shadowOf(context.packageManager).installPackage(PackageInfo().apply { packageName = "mail"; providers = arrayOf(door) })
        fake.attachInfo(context, door)
        ShadowContentResolver.registerProviderInternal(Maildroid.AUTHORITY, fake)
        return Maildroid(context)
    }

    private fun problem(block: () -> Unit) = assertThrows(Problem::class.java, block).message

    @Test fun `says where to switch it on when the door is closed`() = assertTrue("Maildroid's settings" in problem { Maildroid(context).accounts() })

    @Test fun `asks nothing of an app that isn't the real Maildroid`() {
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
