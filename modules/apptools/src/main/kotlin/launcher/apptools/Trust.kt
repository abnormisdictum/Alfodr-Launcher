package launcher.apptools

import android.content.Context
import android.content.pm.PackageManager

/** Tells whether an app is really the one that it says it is. Another app could take a name, but not a signature. */
internal class Trust(private val context: Context) {
    private val packages = context.packageManager

    fun trusts(id: String) = isFamily(id) || isMailDaemon(id)

    /** Whether the app [id] is signed with the launcher's own key. */
    fun isFamily(id: String) = packages.checkSignatures(context.packageName, id) == PackageManager.SIGNATURE_MATCH

    private fun isMailDaemon(id: String) = id == MAILDAEMON && packages.hasSigningCertificate(id, MAILDAEMON_KEY.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), PackageManager.CERT_INPUT_SHA256)

    private companion object {
        const val MAILDAEMON = "io.github.abnormisdictum.maildaemon"
        const val MAILDAEMON_KEY = "aff9f629f19d9c9822a4b7e32c0807a56ca61b7ddc33a1d8680a1f08db3720dd"
    }
}
