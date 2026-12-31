package launcher.contracts

/**
 * One of the launcher's own tools for this phone, [lent] in the same way as the tools of other apps. [needs] is the access without which
 * it can't work, as some editions are built without it. A model gets a [basic] tool at once, and one that is [listed] when it asks
 * for that part of the phone. The [few] are those that a small model chooses well from.
 */
data class PhoneTool(val lent: AppTool, val needs: Access?, val basic: Boolean, val listed: Boolean, val few: Boolean)

/** Whether the launcher's own phone tools lend this one, and no other app. */
val AppTool.isOwn: Boolean get() = door.isEmpty()

/** Who wants something of the phone tools: [words] is whose words are behind it, [aloud] whether the person is talking, and [byAI] whether a model chose the tool. */
data class Wanted(val words: Whose, val aloud: Boolean, val byAI: Boolean)

/** What came of an action, in words, with the [pictures] that belong to it. */
class Done(val text: String, val pictures: List<Attachment> = emptyList())

/** Does what the phone tools decide, with the modules for each part of the phone. The phone tools know none of those. */
interface Hands {
    val locked: Boolean

    /** Fills in what [action] leaves open. After that nothing about it changes any more, so a yes is to exactly that. */
    suspend fun complete(action: Action.OnPhone, aloud: Boolean): Action.OnPhone

    suspend fun act(action: Action.OnPhone, aloud: Boolean): Done
}
