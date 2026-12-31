package launcher.drawing

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import launcher.contracts.App
import launcher.contracts.PlacedWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingTest {
    @Test fun `every theme can be read`() {
        listOf(LIGHT, DARK, BLACK, HIGH_CONTRAST).forEach { theme ->
            listOf(theme.ink to theme.ground, theme.ink to theme.surface, theme.soft to theme.ground, theme.soft to theme.surface, theme.accent to theme.ground, theme.onAccent to theme.accent)
                .forEach { (words, ground) -> assertTrue("$theme $words on $ground is ${contrast(words, ground)}", contrast(words, ground) >= 4.5f) }
        }
        assertTrue(contrast(HIGH_CONTRAST.accent, HIGH_CONTRAST.ground) >= 7f)
    }

    @Test fun `search puts names that start with it first`() {
        val apps = listOf(App("1", "Bandcamp"), App("2", "Camera"), App("3", "My Camera"), App("4", "Maps"))
        assertEquals(listOf("Camera", "My Camera", "Bandcamp"), searched(apps, "cam").map(App::label))
        assertEquals(4, searched(apps, " ").size)
    }

    @Test fun `puts apps under their first letter`() {
        val apps = listOf(App("1", "7 Minutes"), App("2", "\u00c9tude"), App("3", "maps"), App("4", "Music"))
        assertEquals(mapOf("#" to listOf("7 Minutes"), "\u00c9" to listOf("\u00c9tude"), "M" to listOf("maps", "Music")), byLetter(apps).mapValues { (_, some) -> some.map(App::label) })
    }

    @Test fun `the voice line shows an ordinary voice clearly, and a quiet room hardly`() {
        assertEquals(0f, level(0f), 0f)
        assertTrue(level(0.004f) < 0.1f)
        assertTrue(level(0.04f) > 0.6f)
        assertEquals(1f, level(0.5f), 0f)
    }

    @Test fun `takes wake words that the model can hear`() {
        listOf("Hey Luna", "O'Brien", "Lucía").forEach { assertTrue(it, fits(it)) }
        listOf("", "Hey", "Hal 9000", "Hey_Luna").forEach { assertFalse(it, fits(it)) }
    }

    @Test fun `moves a widget up`() {
        val widgets = listOf("a", "b", "c").mapIndexed { id, name -> PlacedWidget(id, name, 100) }
        assertEquals("acb", widgets.movedUp(2).joinToString("") { it.name })
    }

    @Test fun `adds an example wish once`() {
        assertEquals("Be brief.\nBe kind.", added("Be brief.", "Be kind."))
        assertEquals("Be brief.", added("Be brief.", "Be brief."))
    }

    private fun toneOn(spots: List<Color>, wanted: Float) = toneOf(veils(spots, ON_LIGHT, wanted), veils(spots, ON_DARK, wanted))

    @Test fun `words on a picture can always be read`() {
        val parts = (0..255 step 15).map { Color(it, it, it) } + listOf(Color.Red, Color.Green, Color.Blue, Color.Yellow, Color.Cyan, Color.Magenta)
        for (one in parts) for (other in parts) for (wanted in listOf(4.5f, 7f)) {
            val tone = toneOn(listOf(one, other), wanted)
            listOf(one, other).map { tone.palette.ground.copy(alpha = tone.veil).compositeOver(it) }.forEach { behind ->
                assertTrue("$tone on $one and $other", contrast(tone.palette.ink, behind) >= wanted && contrast(tone.palette.soft, behind) >= wanted)
            }
        }
    }

    @Test fun `words are dark on a light picture and light on a dark one, which stays as it is`() {
        assertEquals(Tone(ON_LIGHT, 0f), toneOn(listOf(Color.White, Color(0xFFBFD9EE)), 4.5f))
        assertEquals(Tone(ON_DARK, 0f), toneOn(listOf(Color.Black, Color(0xFF203040)), 4.5f))
    }

    @Test fun `a few stars don't change the words on a night sky`() {
        assertEquals(Tone(ON_DARK, 0f), toneOn(List(97) { Color.Black } + List(3) { Color.White }, 4.5f))
    }

    @Test fun `finds the part of a picture behind something`() {
        val screen = Size(100f, 200f)
        assertEquals(0..9 to 0..4, spotsBehind(Rect(0f, 0f, 99f, 49f), screen, 10, 20))
        // Of a wide picture, the middle shows.
        assertEquals(15..24 to 10..19, spotsBehind(Rect(0f, 100f, 99f, 200f), screen, 40, 20))
        // Before the screen has a size, any one spot will do.
        assertEquals(1 to 1, spotsBehind(Rect.Zero, Size.Zero, 10, 20).let { (columns, rows) -> columns.count() to rows.count() })
    }
}
