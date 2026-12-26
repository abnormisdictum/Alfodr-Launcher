package launcher.drawing

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.View

/** What the person answered with "always". Forgetting one makes the launcher ask again. */
@Composable
internal fun HabitsPage(view: View, on: (Event) -> Unit) = PageOf("Remembered choices", { on(Event.Go(Page.SETTINGS)) }) {
    val habits = view.choices.habits
    Words(if (habits.isEmpty()) "None yet. When the launcher asks which SIM card, number or app you mean, you can answer “always”." else "The launcher uses these without asking. Forget one, and it asks again.")
    habits.forEach { habit -> SettingRow(habit.about, habit.label, { on(Event.Choose(view.choices.copy(habits = habits - habit))) }) { Text("Forget", style = Type.button, color = LocalPalette.current.accent) } }
}
