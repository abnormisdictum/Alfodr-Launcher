package launcher.background

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import java.io.File
import launcher.contracts.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackgroundTest {
    private val context = RuntimeEnvironment.getApplication()
    private val background = Background(context)

    private fun file(wide: Int, tall: Int): Uri {
        val file = File(context.cacheDir, "mine.png")
        file.outputStream().use { Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(file)
    }

    @Test fun `keeps a copy that is no larger than needed`() {
        val picture = background.picture(background.keep(file(4800, 1200)))!!
        assertEquals(2400 to 600, picture.width to picture.height)
        assertEquals(255f, Color.red(picture.getPixel(300, 300)).toFloat(), 3f)
    }

    @Test fun `deletes the copies that aren't used any more`() {
        val old = background.keep(file(10, 10))
        Thread.sleep(2)
        val new = background.keep(file(10, 10))
        background.keepOnly(new)
        assertNull(background.picture(old))
        assertNotNull(background.picture(new))
        background.keepOnly("")
        assertNull(background.picture(new))
    }

    @Test fun `says when a file is no picture`() {
        val file = File(context.cacheDir, "notes.txt").apply { writeText("Not a picture") }
        assertThrows(Problem::class.java) { background.keep(Uri.fromFile(file)) }
    }

    @Test fun `keeps the shape of any picture`() {
        assertEquals(100 to 50, fitting(100, 50))
        assertEquals(1800 to 2400, fitting(3000, 4000))
        assertEquals(2400 to 1, fitting(100_000, 1))
    }
}
