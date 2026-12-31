package launcher.app

import kotlin.coroutines.cancellation.CancellationException
import launcher.contracts.Problem

/** Does [work] for one action. A fault in it is told like anything else that goes wrong, so that it ends neither the request nor the launcher. */
internal inline fun <T> safely(modules: Modules, work: () -> T): T = try {
    work()
} catch (known: Problem) {
    throw known
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (fault: Exception) {
    modules.note("An action had a fault", fault)
    throw Problem("That went wrong in the launcher. The debug log says more.", cause = fault)
}
