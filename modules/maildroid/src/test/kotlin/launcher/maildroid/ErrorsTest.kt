package launcher.maildroid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorsTest {
    @Test fun `never says that an uncertain mail failed`() = assertTrue("before you try again" in problemFor("unsure"))

    @Test fun `has words for errors that come later`() = assertEquals("MailDaemon couldn't do that.", problemFor("something_new"))
}
