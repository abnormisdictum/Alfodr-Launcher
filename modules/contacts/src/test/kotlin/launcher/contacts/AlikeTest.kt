package launcher.contacts

import launcher.contracts.Alike
import launcher.contracts.ContactForm
import launcher.contracts.Person
import org.junit.Assert.assertEquals
import org.junit.Test

class AlikeTest {
    private val people = listOf(Person("Sam Frostberg Office", "+46701234567"), Person("Sam Reyes", "+46709999999"), Person("Lucía Marín", "lucia@example.org"))

    private fun alike(name: String, number: String = "", email: String = "") = alike(ContactForm(name, number, email), people)

    @Test fun `finds a longer name for the same person`() = assertEquals(listOf(Alike("Sam Frostberg Office")), alike("Sam Frostberg", "0711111111"))

    @Test fun `finds a shorter name, and one without accents`() {
        assertEquals(listOf(Alike("Sam Reyes")), alike("Sam Reyes Work"))
        assertEquals(listOf(Alike("Lucía Marín")), alike("Lucia Marin"))
    }

    @Test fun `puts who has the number first, whatever the name`() =
        assertEquals(listOf(Alike("Sam Reyes", "+46709999999"), Alike("Sam Frostberg Office")), alike("Sam Frostberg", "070-999 99 99"))

    @Test fun `knows an address in any case`() = assertEquals(listOf(Alike("Lucía Marín", "lucia@example.org")), alike("L. M.", email = "Lucia@Example.org"))

    @Test fun `leaves others alone`() = assertEquals(emptyList<Alike>(), alike("Boris", "123"))
}
