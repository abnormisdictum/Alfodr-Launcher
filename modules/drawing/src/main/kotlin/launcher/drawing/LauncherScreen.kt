package launcher.drawing

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.view.View as AndroidView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.toSize
import androidx.core.view.WindowCompat
import launcher.contracts.App
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.PlacedWidget
import launcher.contracts.View

/** Draws [view], and nothing it isn't given; what the person does on it goes to [on]. */
@Composable
fun LauncherScreen(view: View, icons: (App) -> Drawable?, widgets: (PlacedWidget) -> AndroidView?, pictures: (String) -> Bitmap?, on: (Event) -> Unit) {
    val palette = palette(view.choices.theme, isSystemInDarkTheme(), LocalContext.current)
    val backdrop = backdrop(view.choices.background, if (palette == HIGH_CONTRAST) STRONGEST else READABLE, pictures)
    val behind = backdrop?.takeIf { view.page in ON_PICTURE }
    AndroidsIcons(top = behind?.edge(top = true) ?: palette, bottom = behind?.edge(top = false) ?: palette)
    MaterialTheme(scheme(palette)) {
        CompositionLocalProvider(LocalPalette provides palette, LocalAppIcons provides icons, LocalWidgets provides widgets, LocalBackdrop provides backdrop) {
            Box(Modifier.fillMaxSize().background(palette.ground)) {
                behind?.let { Image(it.picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) { PageOnScreen(view, on) }
            }
            view.menu?.let { MenuSheet(it, on) }
            // A request comes first: its answer may be waiting for a yes.
            view.update?.let { if (view.doing.isEmpty()) UpdateDialog(it, on) }
        }
    }
}

@Composable
private fun PageOnScreen(view: View, on: (Event) -> Unit) = when (view.page) {
    Page.LOG -> LogPage(view, on)
    Page.SETUP -> SetupPage(view, on)
    Page.HOME -> HomePage(view, on)
    Page.DRAWER -> DrawerPage(view, on)
    Page.SETTINGS -> SettingsList(view, on)
    Page.SERVER -> ServerPage(view, on)
    Page.TALKING -> TalkingPage(view, on)
    Page.ACCESS -> AccessPage(view, on)
    Page.BACKGROUND -> BackgroundPage(view, on)
    Page.THEME -> ThemePage(view, on)
    Page.DRAWER_STYLE -> DrawerStylePage(view, on)
    Page.AGENTS -> AgentsPage(view, on)
    Page.AGENT -> AgentPage(view, on)
    Page.AGENT_TOOLS -> AgentToolsPage(view, on)
    Page.AGENT_SERVER -> AgentServerPage(view, on)
    Page.TOOL_SERVERS -> ToolServersPage(view, on)
    Page.TOOL_SERVER -> ToolServerPage(view, on)
    Page.EDIT_SERVER -> EditServerPage(view, on)
    Page.SERVER_TOOLS -> ServerToolsPage(view, on)
    Page.MEMORY -> MemoryPage(view, on)
    Page.NOTE -> NotePage(view, on)
    Page.MEMORY_SETTINGS -> MemorySettingsPage(view, on)
    Page.KNOWLEDGE -> KnowledgePage(view, on)
    Page.COLLECTION -> CollectionPage(view, on)
    Page.DOCUMENT -> DocumentPage(view, on)
    Page.WEB_PAGE -> WebPagePage(view, on)
    Page.KNOWLEDGE_SETTINGS -> KnowledgeSettingsPage(view, on)
    Page.SEARCH_MODEL -> SearchModelPage(view, on)
    Page.AGENT_KNOWLEDGE -> AgentKnowledgePage(view, on)
    Page.WAKE -> WakePage(view, on)
    Page.WIDGETS -> WidgetsPage(view, on)
    Page.ADD_WIDGET -> AddWidgetPage(view, on)
    Page.CONNECTIONS -> ConnectionsPage(view, on)
    Page.CHATS -> ChatsPage(view, on)
    Page.CALENDARS -> CalendarsPage(view, on)
    Page.HABITS -> HabitsPage(view, on)
    Page.HOME_APP -> HomeAppPage(view, on)
    Page.UPDATES -> UpdatesPage(view, on)
    Page.PHRASES -> PhrasesPage(view, on)
    Page.COMMAND -> CommandPage(view, on)
    Page.PHRASE -> PhrasePage(view, on)
    Page.CALLS -> CallsPage(view, on)
}

/** The colours of words at the [top] or bottom edge of the screen, on the picture there. */
@Composable
private fun Backdrop.edge(top: Boolean): Palette {
    val screen = LocalWindowInfo.current.containerSize.toSize()
    val from = if (top) 0f else screen.height * (1 - EDGE)
    return remember(this, screen, top) { tone(Rect(Offset(0f, from), Size(screen.width, screen.height * EDGE)), screen).palette }
}

/** Android's own icons at the [top] and the [bottom] stay readable on every theme and picture. */
@Composable
private fun AndroidsIcons(top: Palette, bottom: Palette) {
    val root = LocalView.current
    SideEffect {
        val window = (root.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, root).run { isAppearanceLightStatusBars = !isDark(top); isAppearanceLightNavigationBars = !isDark(bottom) }
    }
}

/** The pages that lie on the person's picture. The others are for reading and setting, and stay plain. */
private val ON_PICTURE = setOf(Page.HOME, Page.DRAWER)

/** How much of the screen's height Android's own icons take at its top and its bottom. */
private const val EDGE = 0.04f
