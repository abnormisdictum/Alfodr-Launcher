package launcher.catalogue

import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.AppKind
import launcher.contracts.Domain
import launcher.contracts.END_CONVERSATION
import launcher.contracts.FileKind
import launcher.contracts.Habit
import launcher.contracts.Loudness
import launcher.contracts.MediaKey
import launcher.contracts.Problem
import launcher.contracts.RingMode
import launcher.contracts.SayWho
import launcher.contracts.SettingsPage
import launcher.contracts.Tool
import launcher.contracts.Way

/** The tools for apps, music, places and the phone's settings. */

internal val APP_TOOLS = listOf(
    Offer(Tool("open_app", "Open an app.", mapOf("app" to "")), Domain.APPS, basic = true) { Action.OpenApp(app(need("app"))) },
    Offer(Tool("find_app", "Find installed apps by name or kind.", mapOf("words" to "part of the name", "kind" to listed<AppKind>()), setOf("words", "kind")), Domain.APPS) { Action.FindApp(maybe("words"), if (maybe("kind").isEmpty()) null else oneOf<AppKind>("kind")) },
    Offer(Tool("share_text", "Hand text to an app, such as a notes app.", mapOf("text" to "", "app" to "only if named"), setOf("app")), Domain.APPS) { Action.ShareText(need("text"), maybe("app").ifEmpty { null }?.let(::app)) },
    Offer(Tool("open_link", "Open a web page in the browser.", mapOf("address" to "https://…")), Domain.APPS) { Action.OpenPage(webAddress(need("address"))) },
    Offer(Tool("app_page", "Open an app's Android settings, to remove it or change its permissions.", mapOf("app" to "")), Domain.APPS) { Action.AboutApp(app(need("app"))) },
    Offer(Tool("set_default_choice", "Remember which app to use from now on.", mapOf("kind" to listed<AppKind>(), "app" to "")), Domain.APPS) { Action.PreferApp(oneOf("kind"), need("app")) },
    Offer(Tool("find_app_actions", "Find what apps can do, such as a new note, for run_app_action.", mapOf("words" to "app or action")), Domain.APPS, basic = true) { Action.FindAppActions(need("words")) },
    Offer(Tool("run_app_action", "Run an action from find_app_actions.", mapOf("id" to "")), Domain.APPS, basic = true) { Action.OpenShortcut(shortcut(need("id"))) },
)

internal val MEDIA_TOOLS = listOf(
    Offer(Tool("play", "Play music.", mapOf("what" to "song, artist or mood", "app" to "only if named"), setOf("app")), Domain.MEDIA, basic = true) { Action.Play(need("what"), maybe("app").ifEmpty { null }?.let(::app)) },
    Offer(Tool("media_control", "Control what plays.", mapOf("key" to listed<MediaKey>())), Domain.MEDIA) { Action.PressMedia(oneOf("key")) },
    Offer(Tool("now_playing", "See what plays, and in which app."), Domain.MEDIA, needs = Access.NOTIFICATIONS) { Action.NowPlaying },
    Offer(Tool("sound_output", "Let the user choose speakers or headphones."), Domain.MEDIA) { Action.ChooseOutput },
)

private val PLACE = mapOf("place" to "address, name or home")

internal val PLACE_TOOLS = listOf(
    Offer(Tool("navigate", "Show the way in the maps app.", PLACE + mapOf("person" to "instead of place: a contact", "way" to listed<Way>(), "app" to "only if named"), setOf("place", "person", "way", "app")), Domain.PLACES) { Action.Navigate(if (maybe("person").isEmpty()) need("place") else maybe("place"), oneOf("way", Way.DRIVE), maybe("person"), maybe("app")) },
    Offer(Tool("show_place", "Show a place on the map, or what is near.", mapOf("place" to "such as petrol station")), Domain.PLACES) { Action.ShowPlace(need("place")) },
    Offer(Tool("where_am_i", "Get the phone's position."), Domain.PLACES, needs = Access.LOCATION) { Action.WhereAmI },
    Offer(Tool("save_place", "Remember an address under a name.", mapOf("name" to "such as home", "address" to "")), Domain.PLACES) { Action.Keep(Habit("place:" + plain(need("name")), "Address of ${plain(need("name"))}", need("address"), need("address"))) },
    Offer(Tool("navigate", "Show the way to a place in the maps app.", PLACE), null, basic = true) { Action.Navigate(need("place")) },
)

internal val DEVICE_TOOLS = listOf(
    Offer(Tool("set_volume", "Set how loud something is.", mapOf("value" to "0 to 100", "of" to listed<Loudness>() + "; else media"), setOf("of")), Domain.DEVICE) { Action.Volume(number("value", 0..100), oneOf("of", Loudness.MEDIA)) },
    Offer(Tool("set_ring_mode", "Let the phone ring, only vibrate, or be silent.", mapOf("mode" to listed<RingMode>())), Domain.DEVICE) { Action.Ring(oneOf("mode")) },
    Offer(Tool("do_not_disturb", "Turn quiet mode on or off.", mapOf("value" to "on or off", "minutes" to "only if said"), setOf("minutes")), Domain.DEVICE) { Action.Quiet(yes("value"), if (maybe("minutes").isEmpty()) null else number("minutes", 1..1440)) },
    Offer(Tool("say_who_calls", "Say aloud who calls.", mapOf("value" to "always, headset or never")), Domain.CALLS) { Action.Announce(SayWho.entries.find { it.name.equals(need("value"), ignoreCase = true) } ?: throw Problem("Say always, headset or never.")) },
    Offer(Tool("set_rotation", "Let the screen turn with the phone.", mapOf("value" to "on or off")), Domain.DEVICE) { Action.Rotation(yes("value")) },
    Offer(Tool("set_screen_timeout", "Set how long the screen stays on.", mapOf("length" to "such as 2 minutes")), Domain.DEVICE) { Action.ScreenTimeout(length()) },
    Offer(Tool("phone_status", "See the battery, storage, network, sound and SIM cards."), Domain.DEVICE) { Action.PhoneStatus },
    Offer(Tool("set_brightness", "Set the screen's brightness.", mapOf("value" to "0 to 100")), Domain.DEVICE) { Action.Brightness(number("value", 0..100)) },
    Offer(Tool("torch", "Switch the torch.", mapOf("value" to "on or off")), Domain.DEVICE) { Action.Torch(!need("value").equals("off", ignoreCase = true)) },
    Offer(Tool("open_setting", "Open a page of Android's settings, for what you can't switch.", mapOf("page" to listed<SettingsPage>())), Domain.DEVICE) { Action.OpenSettings(oneOf("page")) },
    Offer(Tool("phone_setting", "Change a phone setting, or open its page when apps can't change it.", mapOf("setting" to "volume, brightness, torch, " + listed<SettingsPage>(), "value" to "0 to 100 for volume and brightness; on or off for torch"), setOf("value")), null, basic = true) { setting() },
)

internal val FILE_TOOLS = listOf(
    Offer(Tool("pick_file", "Get a file that the user picks."), Domain.FILES) { Action.GiveFile(FileKind.FILE) },
    Offer(Tool("pick_photo", "Get a photo that the user picks."), Domain.FILES) { Action.GiveFile(FileKind.PHOTO) },
    Offer(Tool("take_photo", "Get a photo that the user takes now."), Domain.FILES) { Action.GiveFile(FileKind.CAMERA) },
    Offer(Tool("open_camera", "Show the camera; you get nothing.", mapOf("kind" to "photo or video")), Domain.FILES) { Action.OpenCamera(need("kind").equals("video", ignoreCase = true)) },
    Offer(Tool("copy_text", "Put text on the clipboard.", mapOf("text" to "")), Domain.FILES) { Action.CopyText(need("text")) },
    Offer(Tool("save_text", "Save text as a file.", mapOf("name" to "file name", "text" to "")), Domain.FILES) { Action.SaveText(need("name"), need("text")) },
)

/** Only real web pages: other addresses could make apps do things. */
private fun webAddress(said: String): String = said.takeIf { Regex("(?i)https?://[^\\s/]+\\S*").matches(it) } ?: throw Problem("The address must begin with https://.")

/** What only the server or the launcher itself does. */
internal val OWN_TOOLS = listOf(
    Offer(Tool("search_web", "Open a web search in the user's browser. Only when the user asks for the browser or for a web search: you don't see the results. Answer questions yourself.", mapOf("words" to "What to search for")), null, basic = true) { Action.SearchWeb(need("words")) },
    Offer(Tool(SEARCH_KNOWLEDGE, "Search the user's own documents. Use it for questions about their life, home and papers.", mapOf("words" to "key words, such as: washing machine warranty")), null, basic = true) { Action.SearchKnowledge(need("words")) },
    Offer(Tool("translate", "Translate text and show it to the user.", mapOf("text" to "", "language" to "to translate into, in English")), null, basic = true) { Action.Translate(need("text"), need("language")) },
    Offer(Tool(REMEMBER, "Remember something about the user for later chats.", mapOf("note" to "One short sentence")), null, basic = true) { Action.Remember(need("note")) },
    Offer(Tool(SEARCH, "Get more tools for one part of the phone. Use it when no other tool fits.", mapOf("domain" to listed<Domain>())), null, basic = true) { Action.SearchTools(oneOf("domain")) },
)

/** Offered apart from all others, as it only makes sense while a conversation goes on by itself. */
internal val ENDING_TOOL = Offer(Tool(END_CONVERSATION, "End this conversation once the user wants to, and say a short goodbye."), null) { Action.EndConversation }

/** The tool that adds to the memory. */
internal const val REMEMBER = "remember"

/** The tool that looks into the person's documents. */
internal const val SEARCH_KNOWLEDGE = "search_knowledge"

/** The one tool that an AI needs to find all others. */
internal const val SEARCH = "search_phone_tools"

private fun Wish.setting(): Action = when (val name = need("setting").lowercase()) {
    "volume" -> Action.Volume(number("value", 0..100))
    "sound" -> if (maybe("value").trimEnd('%').toIntOrNull() == null) Action.OpenSettings(SettingsPage.SOUND) else Action.Volume(number("value", 0..100))
    "brightness" -> Action.Brightness(number("value", 0..100))
    "torch" -> Action.Torch(!need("value").equals("off", ignoreCase = true))
    else -> Action.OpenSettings(SettingsPage.entries.find { it.name.lowercase() == name } ?: throw Problem("There is no setting $name."))
}
