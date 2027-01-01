package launcher.phonetools

import launcher.contracts.Action
import launcher.contracts.Person
import launcher.contracts.Target

/** Whom or what [action] is about, for a yes that holds from now on. Null for what the person has to look at each time. */
internal fun targetOf(action: Action.OnPhone): Target? = when (action) {
    is Action.Call -> targetOf(action.to)
    is Action.CallInApp -> action.way?.let { Target("${it.app.id} ${it.row}", "${action.to.name} in ${it.app.label}") }
    is Action.SendText -> targetOf(action.to)
    is Action.Reply -> Target("${action.to.app} ${action.to.from}", "${action.to.from} in ${action.to.app}")
    is Action.SendMail -> action.mail?.run { (to + cc + bcc).singleOrNull() }?.let { Target(it, it) }
    is Action.DeleteMail -> action.mail?.let { Target(it.from, "from ${it.from}") }
    is Action.AddAppointment -> action.calendar?.let { Target(it.id.toString(), it.name) }
    is Action.ClearNotifications -> action.from.ifEmpty { "all" }.let { Target(it, it) }
    else -> null
}

private fun targetOf(person: Person) = if (person.number.isEmpty()) null else Target(person.number, person.name)
