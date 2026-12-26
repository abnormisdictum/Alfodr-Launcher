package launcher.drawing

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import launcher.contracts.Thought

/** [content] with a bulb to its right when there are [thoughts] behind it. A tap opens them in a bubble above, and another closes it. While the AI still thinks, it is [live]. */
@Composable
internal fun WithThoughts(thoughts: List<Thought>, title: String, live: Boolean = false, content: @Composable () -> Unit) {
    if (thoughts.isEmpty()) return content()
    var open by remember { mutableStateOf(false) }
    val row = remember { BringIntoViewRequester() }
    LaunchedEffect(open) { if (open) row.bringIntoView() }
    Column {
        if (open) ThoughtBubble(thoughts, title, live)
        Row(Modifier.fillMaxWidth().bringIntoViewRequester(row), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { content() }
            Bulb(open, live) { open = !open }
        }
    }
}

@Composable
private fun Bulb(open: Boolean, live: Boolean, onClick: () -> Unit) {
    val colours = LocalPalette.current
    val strong = open || live
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(if (strong) colours.surface else colours.ground.copy(alpha = 0f)).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Show thinking"; stateDescription = if (open) "Open" else "Closed" },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.bulb, null, if (live) Modifier.glowing() else Modifier, tint = if (strong) colours.accent else colours.soft) }
}

/** Grows fainter and stronger, for as long as something goes on. */
@Composable
private fun Modifier.glowing(): Modifier {
    val light by rememberInfiniteTransition().animateFloat(1f, FAINT, infiniteRepeatable(tween(GLOW_MS), RepeatMode.Reverse))
    return graphicsLayer { alpha = light }
}

/** The [thoughts], the newest in view while they still come. */
@Composable
private fun ThoughtBubble(thoughts: List<Thought>, title: String, live: Boolean) {
    val colours = LocalPalette.current
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue) { if (live) scroll.scrollTo(scroll.maxValue) }
    Box(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(SHAPE).background(colours.surface).border(1.dp, colours.line, SHAPE).heightIn(max = 300.dp).verticalScroll(scroll).padding(horizontal = 18.dp, vertical = 16.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            Text(title, style = Type.small, color = colours.soft)
            thoughts.forEach { if (it.tool.isEmpty()) Text(it.text.trim(), style = Type.small, color = colours.ink) else Step(it) }
        }
        Tail(Modifier.align(Alignment.BottomEnd).offset(x = (-17).dp, y = 7.dp))
    }
}

/** The corner of the bubble that points at the bulb. */
@Composable
private fun Tail(modifier: Modifier) {
    val colours = LocalPalette.current
    Box(modifier.size(14.dp).rotate(45f).background(colours.surface).drawBehind {
        drawLine(colours.line, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx())
        drawLine(colours.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
    })
}

@Composable
private fun Step(step: Thought) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Icon(Icons.step, null, Modifier.size(20.dp), tint = LocalPalette.current.accent)
    Column {
        Text(nameOf(step.tool), style = Type.button, color = LocalPalette.current.ink)
        if (step.text.isNotEmpty()) Text(step.text, style = Type.small, color = LocalPalette.current.soft)
    }
}

/** What was done with [tool], in words. Tools of other servers come as "server__tool". */
internal fun nameOf(tool: String): String = TOOLS[tool] ?: "Used “${tool.substringAfterLast("__").replace(Regex("[_-]+"), " ").trim()}”"

/** 9200 as "9 seconds". */
internal fun seconds(ms: Long): String = (ms / 1000f).roundToInt().coerceAtLeast(1).let { if (it == 1) "1 second" else "$it seconds" }

private val TOOLS = mapOf(
    "search_collection" to "Searched your Knowledge", "search_knowledge" to "Searched your Knowledge",
    "web_search" to "Searched the web", "web_fetch" to "Read a web page",
    "read_file" to "Read a file", "read_document" to "Read a file",
    "search_phone_tools" to "Looked at what your phone can do", "search_mail" to "Searched your mail", "read_mail" to "Read a mail",
)
private val SHAPE = RoundedCornerShape(20.dp)
private const val FAINT = 0.45f
private const val GLOW_MS = 800
