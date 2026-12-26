package launcher.catalogue

import launcher.contracts.Action
import launcher.contracts.Domain
import launcher.contracts.Problem
import launcher.contracts.SettingsPage
import launcher.contracts.Tool

/** The tools for apps, music, places and the phone's settings. */

internal val APP_TOOLS = listOf(
    Offer(Tool("open_app", "Open an app.", mapOf("app" to "The app's name")), Domain.APPS, basic = true) { Action.OpenApp(app(need("app"))) },
    Offer(Tool("find_app", "Find installed apps by name.", mapOf("words" to "A part of the name")), Domain.APPS) { Action.FindApp(need("words")) },
    Offer(Tool("find_app_actions", "Find what installed apps can do, such as a new note or a playlist. Then use run_app_action.", mapOf("words" to "The app's name or what to do")), Domain.APPS, basic = true) { Action.FindAppActions(need("words")) },
    Offer(Tool("run_app_action", "Run an action that find_app_actions found.", mapOf("id" to "Its id")), Domain.APPS, basic = true) { Action.OpenShortcut(shortcut(need("id"))) },
)

internal val MEDIA_TOOLS = listOf(
    Offer(Tool("play", "Play music.", mapOf("what" to "A song, artist or mood", "app" to "The music app, when the user names one"), setOf("app")), Domain.MEDIA, basic = true) { Action.Play(need("what"), maybe("app").ifEmpty { null }?.let(::app)) },
)

internal val PLACE_TOOLS = listOf(
    Offer(Tool("navigate", "Show the way to a place in the maps app.", mapOf("place" to "An address or place name; home for the user's home")), Domain.PLACES, basic = true) { Action.Navigate(need("place")) },
)

internal val DEVICE_TOOLS = listOf(
    Offer(Tool("set_volume", "Set how loud music and media are.", mapOf("value" to "0 to 100")), Domain.DEVICE) { Action.Volume(number("value", 0..100)) },
    Offer(Tool("set_brightness", "Set how bright the screen is.", mapOf("value" to "0 to 100")), Domain.DEVICE) { Action.Brightness(number("value", 0..100)) },
    Offer(Tool("torch", "Switch the torch.", mapOf("value" to "on or off")), Domain.DEVICE) { Action.Torch(!need("value").equals("off", ignoreCase = true)) },
    Offer(Tool("open_setting", "Open a page of Android's settings, for what apps can't switch themselves.", mapOf("page" to listed<SettingsPage>())), Domain.DEVICE) { Action.OpenSettings(oneOf("page")) },
    Offer(Tool("phone_setting", "Change a phone setting, or open its page when apps can't change it.", mapOf("setting" to "volume, brightness, torch, " + listed<SettingsPage>(), "value" to "0 to 100 for volume and brightness; on or off for torch"), setOf("value")), null, basic = true) { setting() },
)

/** What only the server or the launcher itself does. An agent has its own ways to search, remember and translate. */
internal val OWN_TOOLS = listOf(
    Offer(Tool("search_web", "Open a web search in the user's browser. Only when the user asks for the browser or for a web search: you don't see the results. Answer questions yourself.", mapOf("words" to "What to search for")), null, basic = true) { Action.SearchWeb(need("words")) },
    Offer(Tool("search_knowledge", "Search the user's own documents. Use it for questions about their life, home and papers.", mapOf("words" to "What to look for")), null, basic = true) { Action.SearchKnowledge(need("words")) },
    Offer(Tool("translate", "Translate text and show it to the user.", mapOf("text" to "The text", "language" to "The language to translate into, in English")), null, basic = true) { Action.Translate(need("text"), need("language")) },
    Offer(Tool("remember", "Remember something about the user for later chats. The user is asked first.", mapOf("note" to "One short sentence")), null, basic = true) { Action.Remember(need("note")) },
    Offer(Tool(SEARCH, "Get more tools for one part of the phone. Use it when no other tool fits.", mapOf("domain" to listed<Domain>())), null, basic = true) { Action.SearchTools(oneOf("domain")) },
)

/** The one tool that an AI needs to find all others. */
internal const val SEARCH = "search_phone_tools"

private fun Wish.setting(): Action = when (val name = need("setting").lowercase()) {
    "volume" -> Action.Volume(number("value", 0..100))
    "sound" -> if (maybe("value").trimEnd('%').toIntOrNull() == null) Action.OpenSettings(SettingsPage.SOUND) else Action.Volume(number("value", 0..100))
    "brightness" -> Action.Brightness(number("value", 0..100))
    "torch" -> Action.Torch(!need("value").equals("off", ignoreCase = true))
    else -> Action.OpenSettings(SettingsPage.entries.find { it.name.lowercase() == name } ?: throw Problem("There is no setting $name."))
}
