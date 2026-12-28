package launcher.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import launcher.communication.spokenPieces
import launcher.contracts.Access
import launcher.contracts.Problem
import launcher.contracts.Sound
import launcher.contracts.Use
import launcher.sound.Leveller
import launcher.sound.SoundBox
import launcher.sound.loudness

/** Listens and speaks, by passing sound between the modules for sound, speech and routing. Speech becomes text in [scope], once the models are [ready]. */
class Voice(private val modules: Modules, private val phone: Phone, private val scope: CoroutineScope, private val ready: suspend () -> Unit) {
    @Volatile private var done = false

    /** Hears one thing said, until a pause, and gives it as text; null when nothing was said for [patience] seconds. [speaking] when the launcher talks meanwhile. */
    suspend fun listen(speaking: Boolean = false, patience: Int = Take.PATIENCE_S): String? {
        if (!phone.allow(Access.MICROPHONE)) throw Problem(NOT_ALLOWED)
        return record(speaking, patience)?.let { text(it) }
    }

    /** Says [words], and gives what the person says meanwhile or after it. */
    suspend fun talk(words: String, patience: Int = Take.PATIENCE_S): String? = listenDuring(words, patience) { say(words) }

    /**
     * Hears the person from now on, while [speak] says the launcher's [own] words and for [patience] seconds after. It stops
     * speaking once they talk. Gives what they said; null when that was nothing. With a headset, the microphone doesn't hear the launcher.
     */
    suspend fun listenDuring(own: String, patience: Int = Take.PATIENCE_S, speak: suspend () -> Unit): String? = coroutineScope {
        val headset = modules.surroundings.use { it.headset }
        val speaking = launch { speak() }
        try {
            if (!phone.allow(Access.MICROPHONE)) throw Problem(NOT_ALLOWED)
            overhear(if (headset) "" else own, patience, speaking, echo = !headset)
        } catch (deaf: Problem) {
            // Its words are still worth hearing.
            speaking.join()
            throw deaf
        } finally {
            speaking.cancel()
        }
    }

    private suspend fun overhear(own: String, patience: Int, speaking: Job, echo: Boolean): String? = modules.engine.use { detector ->
        val pause = modules.settings.use { it.read() }.pause
        detector.start()
        done = false
        val hush = { speaking.cancel(); modules.detail("Stopped speaking: the person talks") }
        val ear = Overhearing(own, scope, { Take(pause, scope, patience, ::understand) }, ::understand, speaking::isActive, hush)
        try {
            modules.sound.use { sound ->
                sound.microphone(echo).takeWhile { piece ->
                    show(listening = true, loudness(piece))
                    ear.add(piece, detector.hears(piece)) && !done
                }.collect()
            }
            if (done) ear.end()
        } catch (ended: Throwable) {
            ear.drop()
            throw ended
        } finally {
            show(listening = false)
        }
        ear.text
    }

    /** Waits for the wake word [words], calls [heard], and gives what is said next, in the same breath or after a pause: see [text]. */
    suspend fun listenAfter(words: String, heard: () -> Unit): Deferred<String?>? = modules.wakeWord.use { ear ->
        ear.start(words)
        val leveller = Leveller()
        record { piece -> ear.hears(leveller.level(piece)).also { if (it) heard() } }
    }

    /** Waits for the text that is [coming]. Who stops waiting doesn't want it any more. */
    suspend fun text(coming: Deferred<String?>): String? = try { coming.await() } finally { coming.cancel() }

    /** Ends listening now, with what was said so far. */
    fun finish() {
        done = true
    }

    /** Reads [text] aloud. */
    suspend fun say(text: String) = say(spokenPieces(text).asFlow())

    /** Reads [sentences] aloud as they come: the next is made while one is heard. */
    suspend fun say(sentences: Flow<String>) = coroutineScope {
        val made = Channel<Channel<Sound>>(Channel.UNLIMITED)
        launch {
            sentences.collect { sentence -> Channel<Sound>(Channel.UNLIMITED).let { made.send(it); make(sentence, it) } }
            made.close()
        }
        modules.sound.use { sound -> sound.play(made.consumeAsFlow().map { it.consumeAsFlow() }) }
    }

    /** Makes the sound of [sentence]. What goes wrong is told in [pieces], so that what came before is still heard. */
    private suspend fun make(sentence: String, pieces: Channel<Sound>) = try {
        val began = modules.stopwatch("First sound of ${sentence.length} letters")
        modules.router.use { router -> router.ask(Use.SPEAK) { mind -> mind.speak(sentence) { began(); pieces.trySend(it) } } }
        pieces.close()
    } catch (wrong: Problem) {
        pieces.close(wrong)
    }

    /** Records what is said once [begins] is true of a piece of sound: at once, unless there is something to wait for. */
    private suspend fun record(speaking: Boolean = false, patience: Int = Take.PATIENCE_S, begins: (FloatArray) -> Boolean = { true }): Deferred<String?>? = modules.engine.use { detector ->
        val pause = modules.settings.use { it.read() }.pause
        detector.start()
        done = false
        var before = emptyList<FloatArray>()
        var take: Take? = null
        fun add(piece: FloatArray, to: Take): Boolean {
            show(listening = true, loudness(piece))
            return to.add(piece, detector.hears(piece)) && !done
        }
        try {
            modules.sound.use { sound ->
                sound.microphone(speaking).takeWhile { piece ->
                    val now = take ?: if (begins(piece)) Take(pause, scope, patience, ::understand).also { new -> take = new; before.forEach { add(it, new) } } else null
                    before = (before + piece).takeLast(LATE_PIECES)
                    now?.let { add(piece, it) } ?: true
                }.collect()
            }
        } catch (ended: Throwable) {
            take?.drop()
            throw ended
        } finally {
            show(listening = false)
        }
        take?.end()
    }

    private suspend fun understand(speech: FloatArray): String? {
        ready()
        return modules.router.use { router -> router.ask(Use.HEAR) { it.hear(Sound(speech, SoundBox.RATE)) } }.text.ifBlank { null }
    }

    private fun show(listening: Boolean, loudness: Float = 0f) = modules.communication.use { talk -> talk.show { it.copy(listening = listening, loudness = loudness) } }

    private companion object {
        const val NOT_ALLOWED = "The launcher can't hear you until you allow the microphone."

        /** The wake word is noticed a little late, when the next words may have begun: that much sound is kept for them. */
        const val LATE_PIECES = 1
    }
}
