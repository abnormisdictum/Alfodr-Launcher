package launcher.drawing

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import launcher.contracts.Access
import launcher.contracts.Asks
import launcher.contracts.Choices
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.Server
import launcher.contracts.SettingsPage
import launcher.contracts.Theme
import launcher.contracts.View
import launcher.contracts.Wake
import launcher.contracts.agent

/** The first start: each step can be skipped, and is in the settings later. */
@Composable
internal fun SetupPage(view: View, on: (Event) -> Unit) = PageOf("Make this your home screen", { on(Event.Go(Page.HOME)) }) {
    SettingRow("Connect to LocalAI", view.choices.server?.address ?: "Your own server, for the AI and the voice", { on(Event.Go(Page.SERVER)) }) { Done(view.check.models.isNotEmpty()) }
    SETUP.forEach { access -> SettingRow(access.label, access.why, { on(Event.Allow(access)) }) { Done(access in view.granted, "Allow") } }
    SettingRow("Your agent", "Optional: tell it how to behave, and what it may use", { on(Event.Go(Page.AGENTS)) }) { Done(view.choices.agent.behaviour.isNotEmpty()) }
    SettingRow("App drawer", nameOf(view.choices.drawer).first, { on(Event.Go(Page.DRAWER_STYLE)) }) { Done(false, "Choose") }
    SettingRow("Set as home app", "You can change back in Settings", { on(Event.BecomeHome) }) { Done(view.isHome) }
    SettingRow("Open it from anywhere", "Optional: choose it as your digital assistant app", { on(Event.OpenSettings(SettingsPage.ASSISTANT)) })
    WideButton("Start", Modifier.fillMaxWidth(), strong = true) { on(Event.Choose(view.choices.copy(setUp = true))); on(Event.Go(Page.HOME)) }
}

@Composable
private fun Done(done: Boolean, toDo: String = "Open") = Text(if (done) "Done" else toDo, style = Type.button, color = if (done) LocalPalette.current.soft else LocalPalette.current.accent)

@Composable
internal fun SettingsList(view: View, on: (Event) -> Unit) = PageOf("Settings", { on(Event.Go(Page.HOME)) }) {
    Title("Who answers")
    SettingRow("Agents", "${view.choices.agent.called} answers you", { on(Event.Go(Page.AGENTS)) })
    SettingRow("Memory", stateOf(view), { on(Event.Go(Page.MEMORY)) })
    SettingRow("Knowledge", inShort(view.collections), { on(Event.Go(Page.KNOWLEDGE)) })
    Title("Talking")
    SettingRow("Models and voice", "Who listens and speaks, and how you talk", { on(Event.Go(Page.TALKING)) })
    SettingRow("Wake word", if (view.choices.wake == Wake.NEVER) "Off" else "“${view.choices.wakeWords}”", { on(Event.Go(Page.WAKE)) })
    SettingRow("Fixed phrases", if (view.choices.fixedPhrases) "Simple commands are done at once, without your AI" else "Off: everything you say goes to your AI", { on(Event.Go(Page.PHRASES)) })
    SettingRow("Calls", nameOf(view.choices.sayWho).let { "Say who calls: ${it.first.lowercase()}" }, { on(Event.Go(Page.CALLS)) })
    Title("What it may use")
    SettingRow("Phone access", "One switch for each thing it may use", { on(Event.Go(Page.ACCESS)) })
    SettingRow("Tool servers", inShort(view.choices.toolServers), { on(Event.Go(Page.TOOL_SERVERS)) })
    SettingRow("Calendars", "Which ones it reads, and where new events go", { on(Event.Go(Page.CALENDARS)) })
    SettingRow("Remembered choices", "SIM cards, numbers and apps you chose for always", { on(Event.Go(Page.HABITS)) })
    Title("Your server")
    SettingRow("Address", view.choices.server?.address ?: "Not connected yet", { on(Event.Go(Page.SERVER)) })
    SettingRow("Chats on your server", "One chat for ${inWords(view.choices.chatMinutes)}", { on(Event.Go(Page.CHATS)) })
    SettingRow("Connections", allowed(view.choices), { on(Event.Go(Page.CONNECTIONS)) })
    Title("Look")
    SettingRow("Theme", nameOf(view.choices.theme).first, { on(Event.Go(Page.THEME)) })
    SettingRow("Background", if (view.choices.background.isEmpty()) "A picture behind the home screen" else "Your picture", { on(Event.Go(Page.BACKGROUND)) })
    SettingRow("App drawer", nameOf(view.choices.drawer).first, { on(Event.Go(Page.DRAWER_STYLE)) })
    SettingRow("Widgets", if (view.choices.widgets.isEmpty()) "None on the home screen" else "${view.choices.widgets.size} on the home screen", { on(Event.Go(Page.WIDGETS)) })
    Title("This app")
    SettingRow("Home app and assistant", if (view.isHome) "This launcher is your home app" else "Not your home app yet", { on(Event.Go(Page.HOME_APP)) })
    SettingRow("Updates", if (view.choices.lookEvery > 0) "Looks for a new version every ${every(view.choices.lookEvery)}" else "Off", { on(Event.Go(Page.UPDATES)) })
    SettingRow("Debug log", if (view.choices.verbose) "Verbose: every step is noted" else "Share it when something fails", { on(Event.Go(Page.LOG)) })
}

@Composable
internal fun ServerPage(view: View, on: (Event) -> Unit) = PageOf("Connect to LocalAI", { on(Event.Go(Page.SETTINGS)) }) {
    val saved = view.choices.server
    var address by remember(saved) { mutableStateOf(saved?.address ?: "https://") }
    val key = remember(saved) { TextFieldState(saved?.apiKey.orEmpty()) }
    var plain by remember(saved) { mutableStateOf(saved?.plainAllowed ?: false) }
    Words("This is the only server the launcher talks to, unless you add tool servers in Settings.")
    OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), label = { Text("Server address") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
    OutlinedSecureTextField(key, Modifier.fillMaxWidth(), label = { Text("API key, if your server has one") })
    if (address.trim().startsWith("http://")) PlainWarning(plain) { plain = it }
    WideButton(if (view.check.busy) "Connecting" else "Connect", Modifier.fillMaxWidth(), strong = true) { if (!view.check.busy) on(Event.Connect(Server(address.trim(), key.text.trim().toString(), plain))) }
    if (view.check.problem.isNotEmpty()) Text(view.check.problem, style = Type.body, color = LocalPalette.current.accent)
    if (view.check.models.isNotEmpty()) Words("Connected. Your chats go to a project called Launcher on your server.")
}

@Composable
internal fun PlainWarning(allowed: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.toggleable(allowed, role = Role.Checkbox, onValueChange = onChange), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Checkbox(allowed, null)
        Text("This address isn't encrypted: others on the same network could read your key and your words. Use it only for a server at home.", Modifier.weight(1f), style = Type.small, color = LocalPalette.current.ink)
    }
}

@Composable
internal fun AccessPage(view: View, on: (Event) -> Unit) = PageOf("What it can use", { on(Event.Go(Page.SETTINGS)) }) {
    Words("Each switch is for one thing. Android may ask about several at once, but the launcher never uses one that is off here.")
    Access.entries.filter { it in view.offered }.forEach { access -> SwitchRow(access.label, access.why, access in view.granted) { on(Event.Allow(access, it)) } }
    DropDown("Before the AI reads something private", nameOf(view.choices.asks), Asks.entries.map(::nameOf)) { on(Event.Choose(view.choices.copy(asks = Asks.entries[it]))) }
    Words("Gjallarhorn Phone, Hermoder Messenger and MailDaemon ask you themselves. What they may do, and how often they ask before the AI reads, is set in each of them.")
    Words("Calls, texts, replies and WhatsApp messages always wait for your yes. Login codes in your texts and notifications are hidden and never sent to your server.")
    Words("If Android refuses texts, calls, notifications or the bubble because the app wasn't installed from a store: open the app's page, tap the three dots, then “Allow restricted settings”.")
    WideButton("Open the app's page", Modifier.fillMaxWidth()) { on(Event.OpenSettings(SettingsPage.THIS_APP)) }
}

@Composable
internal fun ThemePage(view: View, on: (Event) -> Unit) = PageOf("Theme", { on(Event.Go(Page.SETTINGS)) }) {
    Theme.entries.forEach { theme -> nameOf(theme).let { (name, about) -> ChoiceRow(name, about, theme == view.choices.theme) { on(Event.Choose(view.choices.copy(theme = theme))) } } }
    Words("All themes are packed into the app. You can also say “switch to dark”.")
}

@Composable
internal fun ConnectionsPage(view: View, on: (Event) -> Unit) = PageOf(allowed(view.choices), { on(Event.Go(Page.SETTINGS)) }) {
    if (view.visits.isEmpty()) Words("No connections since the launcher started.")
    view.visits.forEach { SettingRow(it.host, "Last connected " + DateUtils.getRelativeTimeSpanString(it.at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS), {}) }
    Words("This list is kept by the only part of the launcher that can open a connection. Apps you open from here use their own connections.")
}

/** The servers that the launcher may talk to by itself. */
private fun allowed(choices: Choices) = when (val more = choices.toolServers.count { it.on }) { 0 -> "One server, nothing else"; 1 -> "Your server and 1 tool server"; else -> "Your server and $more tool servers" }

@Composable
internal fun HomeAppPage(view: View, on: (Event) -> Unit) = PageOf("Home app and assistant", { on(Event.Go(Page.SETTINGS)) }) {
    SettingRow("Home app", if (view.isHome) "This launcher is your home app" else "Opens when you go home. You can change back here at any time", { on(if (view.isHome) Event.OpenSettings(SettingsPage.HOME) else Event.BecomeHome) })
    SettingRow("Assistant", "Listens when you hold the power button or swipe from a corner. Choose this launcher as the digital assistant app", { on(Event.OpenSettings(SettingsPage.ASSISTANT)) })
}

@Composable
internal fun SwitchRow(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) = SettingRow(title, detail, { onChange(!on) }) { Switch(on, onChange) }

@Composable
internal fun ChoiceRow(title: String, detail: String, chosen: Boolean, onChoose: () -> Unit) = SettingRow(title, detail, onChoose) { RadioButton(chosen, onChoose) }

private fun nameOf(theme: Theme) = when (theme) {
    Theme.FOLLOW_PHONE -> "Follow my phone" to "Light or dark, as your phone is set"
    Theme.LIGHT -> "Light" to "Always light"
    Theme.DARK -> "Dark" to "Always dark"
    Theme.BLACK -> "Black" to "Saves power on OLED screens"
    Theme.HIGH_CONTRAST -> "High contrast" to "Strongest text and outlines"
    Theme.WALLPAPER -> "Wallpaper colours" to "Android 12 or newer"
}

private val SETUP = listOf(Access.MICROPHONE, Access.CONTACTS)

private fun nameOf(asks: Asks) = when (asks) {
    Asks.EVERY_TIME -> "Ask every time"
    Asks.ONCE_PER_PART -> "Ask once per chat for each part, such as texts"
    Asks.ONCE_PER_CHAT -> "Ask once per chat for everything"
}
