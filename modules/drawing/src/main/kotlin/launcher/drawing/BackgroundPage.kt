package launcher.drawing

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.View

/** The picture behind the home screen: which one it is, another one, or none. */
@Composable
internal fun BackgroundPage(view: View, on: (Event) -> Unit) = PageOf("Background", { on(Event.Go(Page.SETTINGS)) }) {
    val chosen = view.choices.background.isNotEmpty()
    if (view.notice.isNotEmpty()) Text(view.notice, style = Type.body, color = LocalPalette.current.accent)
    Words("A picture of yours behind the home screen and the list of all apps. Text on it turns light or dark by itself, so that you can always read it.")
    LocalBackdrop.current?.let { Image(it.picture, "Your picture", Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(28.dp)), contentScale = ContentScale.Crop) }
    WideButton(if (chosen) "Choose another picture" else "Choose a picture", Modifier.fillMaxWidth(), strong = true) { on(Event.PickBackground) }
    if (chosen) WideButton("Remove the picture", Modifier.fillMaxWidth()) { on(Event.DropBackground) }
    Words("The launcher keeps its own copy on this phone. It never leaves it.")
}
