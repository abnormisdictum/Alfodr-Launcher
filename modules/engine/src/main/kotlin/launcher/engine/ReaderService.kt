package launcher.engine

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process

/** Keeps the search model in memory while the launcher holds on to this service. */
class ReaderService : Service() {
    private var name = ""
    private var model: ReadingModel? = null

    private val binder = object : IReader.Stub() {
        @Synchronized override fun meaning(name: String, file: ParcelFileDescriptor, text: ByteArray): FloatArray = file.use { model(name, it) }.meaning(text)
    }

    private fun model(name: String, file: ParcelFileDescriptor): ReadingModel {
        model?.takeIf { this.name == name }?.let { return it }
        model?.close()
        model = null
        return ReadingModel(file.fd).also { model = it; this.name = name }
    }

    override fun onBind(intent: Intent): IBinder = binder

    /** Ends the process too, so that the model's memory is free at once. */
    override fun onDestroy() = Process.killProcess(Process.myPid())
}
