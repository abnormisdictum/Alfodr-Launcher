package launcher.contracts

/**
 * Something that can go wrong in normal use, such as a server that doesn't answer or a permission
 * that is missing. [message] is a sentence for the person. Any other exception out of a module is a
 * fault in that module, and the orchestrator restarts it. [unreachable] when the server can't do it
 * now, so the phone may. [secret] when [message] tells something private from the phone, which an AI only
 * gets after a yes.
 */
class Problem(override val message: String, val unreachable: Boolean = false, val secret: Boolean = false, cause: Throwable? = null) : Exception(message, cause)
