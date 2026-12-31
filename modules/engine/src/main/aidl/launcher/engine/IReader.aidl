package launcher.engine;

/** A search model in a process of its own. What it gets is the open file and the texts, nothing else of the app. */
interface IReader {
    /** What the text, as UTF-8, means to the model in file, which is called name. */
    float[] meaning(String name, in ParcelFileDescriptor file, in byte[] text);
}
