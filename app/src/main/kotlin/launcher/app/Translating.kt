package launcher.app

import launcher.contracts.Use

/** Has the AI translate, for the person or for a message of theirs. */
class Translating(private val modules: Modules, private val upkeep: Upkeep) {

    suspend fun translate(text: String, language: String): String {
        upkeep.needModel(Use.CHAT)
        val request = modules.translator.use { it.request(text, language) }
        val reply = modules.router.use { router -> router.ask(Use.CHAT) { it.answer(request, emptyList()) } }
        return modules.translator.use { it.read(text, reply) }
    }
}
