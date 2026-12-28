package launcher.drawing

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The colours of words on a light and on a dark part of a picture. The ground is what the picture fades towards where it is too busy to read on. */
internal val ON_LIGHT = LIGHT.copy(ground = Color.White, ink = Color.Black, soft = Color(0xFF1C2A31), line = Color(0xFF1C2A31), accent = Color.Black, onAccent = Color.White)
internal val ON_DARK = DARK.copy(ground = Color.Black, ink = Color.White, soft = Color(0xFFDCE4E7), line = Color(0xFFDCE4E7), accent = Color.White, onAccent = Color.Black)

/** The person's picture behind the page, if there is one. */
internal val LocalBackdrop = compositionLocalOf<Backdrop?> { null }

/** A [picture] that fills the screen. It knows of each part how to write there, so that words stand out by [wanted]. */
internal class Backdrop(picture: Bitmap, wanted: Float) {
    val picture = picture.asImageBitmap()
    private val tiny = tiny(picture)
    private val spots = IntArray(tiny.width * tiny.height).also { tiny.getPixels(it, 0, tiny.width, 0, 0, tiny.width, tiny.height) }.map(::Color)
    private val forDarkWords = veils(spots, ON_LIGHT, wanted)
    private val forLightWords = veils(spots, ON_DARK, wanted)

    /** How to write on the [part] of a [screen]. */
    fun tone(part: Rect, screen: Size): Tone {
        val (columns, rows) = spotsBehind(part, screen, tiny.width, tiny.height)
        val behind = rows.flatMap { row -> columns.map { row * tiny.width + it } }
        return toneOf(behind.map(forDarkWords::get), behind.map(forLightWords::get))
    }
}

/** How words are written: in the colours of [palette], on a picture that its ground covers as strongly as [veil], from 0 to 1. */
internal data class Tone(val palette: Palette, val veil: Float)

/** Where something is on the screen. */
private data class Place(val part: Rect, val screen: Size)

/** The picture that [load] gives for [name], made ready off the main thread; null until then, and when there is none. */
@Composable
internal fun backdrop(name: String, wanted: Float, load: (String) -> Bitmap?): Backdrop? {
    val backdrop by produceState<Backdrop?>(null, name, wanted) { value = if (name.isEmpty()) null else withContext(Dispatchers.IO) { load(name)?.let { Backdrop(it, wanted) } } }
    return backdrop
}

/** [content], one below the other, in colours that can be read on the part of the picture behind it. Without a picture, in those of the theme. */
@Composable
internal fun OnPicture(content: @Composable ColumnScope.() -> Unit) {
    val backdrop = LocalBackdrop.current ?: return Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
    var place by remember { mutableStateOf(Place(Rect.Zero, Size.Zero)) }
    val tone by remember(backdrop) { derivedStateOf { backdrop.tone(place.part, place.screen) } }
    MaterialTheme(scheme(tone.palette)) {
        CompositionLocalProvider(LocalPalette provides tone.palette) {
            Column(Modifier.onGloballyPositioned { place = placeOf(it) }.drawBehind { drawVeil(tone, place) }, Arrangement.spacedBy(16.dp)) { content() }
        }
    }
}

private fun placeOf(it: LayoutCoordinates) = Place(Rect(it.positionInRoot(), it.size.toSize()), it.findRootCoordinates().size.toSize())

/** Covers the picture from one side of the screen to the other, and fades out above and below. */
private fun DrawScope.drawVeil(tone: Tone, place: Place) {
    if (tone.veil == 0f) return
    val fade = 16.dp.toPx()
    val tall = size.height + 2 * fade
    val full = tone.palette.ground.copy(alpha = tone.veil)
    val none = full.copy(alpha = 0f)
    val brush = Brush.verticalGradient(0f to none, fade / tall to full, 1 - fade / tall to full, 1f to none, startY = -fade, endY = size.height + fade)
    drawRect(brush, Offset(-place.part.left, -fade), Size(place.screen.width, tall))
}

/** How strongly words of [palette] need each of the [spots] covered to stand out from it by [wanted]. */
internal fun veils(spots: List<Color>, palette: Palette, wanted: Float): List<Float> = spots.map { spot -> VEILS.first { contrast(palette.soft, palette.ground.copy(alpha = it).compositeOver(spot)) >= wanted } }

/** Dark or light words, whichever leave more of the picture as it is, by how strongly each needs the spots behind them covered. */
internal fun toneOf(forDarkWords: List<Float>, forLightWords: List<Float>): Tone = listOf(Tone(ON_LIGHT, most(forDarkWords)), Tone(ON_DARK, most(forLightWords))).minBy(Tone::veil)

/** The strongest of [veils]. A few odd spots, such as stars at night, don't count. */
private fun most(veils: List<Float>): Float = veils.sorted()[veils.lastIndex - veils.size / 20]

/** How much two colours stand out from each other, from 1 to 21, as the web's accessibility rules (WCAG) measure it. */
internal fun contrast(one: Color, other: Color): Float = (maxOf(one.luminance(), other.luminance()) + 0.05f) / (minOf(one.luminance(), other.luminance()) + 0.05f)

/** Which columns and rows of a picture of [wide] by [tall] spots are behind [part], when the picture fills [screen] and is cut off evenly at its sides. */
internal fun spotsBehind(part: Rect, screen: Size, wide: Int, tall: Int): Pair<IntRange, IntRange> {
    val scale = maxOf(screen.width / wide, screen.height / tall).takeIf { it > 0 } ?: 1f
    val left = (wide * scale - screen.width) / 2
    val top = (tall * scale - screen.height) / 2
    return spots(part.left + left, part.right + left, scale, wide) to spots(part.top + top, part.bottom + top, scale, tall)
}

/** The spots between [from] and [to], of [count] that are each as long as [scale]. There is always one. */
private fun spots(from: Float, to: Float, scale: Float, count: Int): IntRange {
    val first = (from / scale).toInt().coerceIn(0, count - 1)
    return first..(to / scale).toInt().coerceIn(first, count - 1)
}

/** [picture] made half as large again and again, so that every spot is the average of what was there. */
private fun tiny(picture: Bitmap): Bitmap {
    var small = picture
    while (maxOf(small.width, small.height) > MOST_SPOTS) small = small.scale(maxOf(1, small.width / 2), maxOf(1, small.height / 2))
    return small
}

/** The contrast that WCAG asks for: for ordinary words, and for the strongest level. */
internal const val READABLE = 4.5f
internal const val STRONGEST = 7f
private const val MOST_SPOTS = 64

/** The veils to choose from, the weakest first. */
private val VEILS = (0..20).map { it / 20f }
