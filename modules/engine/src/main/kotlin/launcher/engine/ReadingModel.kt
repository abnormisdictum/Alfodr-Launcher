package launcher.engine

/** A search model in memory, read from the open [file]. The work is done in cpp/reader.cpp. */
internal class ReadingModel(file: Int) : AutoCloseable {
    private val at = load(file)

    fun meaning(text: ByteArray): FloatArray = meaning(at, text)

    override fun close() = free(at)

    private external fun load(file: Int): Long
    private external fun meaning(at: Long, text: ByteArray): FloatArray
    private external fun free(at: Long)

    private companion object {
        init { System.loadLibrary("thinker") }
    }
}
