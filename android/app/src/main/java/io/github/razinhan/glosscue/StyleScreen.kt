package io.github.razinhan.glosscue

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
private fun Chip(words: String, chosen: Boolean, modifier: Modifier = Modifier, font: FontFamily? = null, choose: () -> Unit) = Surface(
    choose, modifier.semantics { selected = chosen }, shape = CircleShape,
    color = if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent,
    border = if (chosen) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
    Box(Modifier.heightIn(min = 44.dp).widthIn(min = 48.dp).padding(16.dp, 8.dp), Alignment.Center) {
        Text(words, style = Type.Body.copy(fontFamily = font, fontWeight = if (font == null) FontWeight.Medium else FontWeight.Normal), maxLines = 1,
            color = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
    }
}

/** A round color. With two colors, the second one is for the night. */
@Composable
private fun Swatch(name: String, chosen: Boolean, color: Long, second: Long = color, choose: () -> Unit) = Box(
    Modifier.size(48.dp).clip(CircleShape).clickable(onClick = choose).semantics { contentDescription = name; selected = chosen }
        .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier).padding(6.dp)
        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        .background(Brush.linearGradient(0f to Color(color), .5f to Color(color), .5f to Color(second), 1f to Color(second)), CircleShape))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(name: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(name, color = soft, style = Type.Small.copy(fontWeight = FontWeight.SemiBold))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
fun ColumnScope.ThemeChoice() {
    val context = LocalContext.current
    val now = Style.now
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
        Choices("App color") {
            THEMES.forEach { Swatch(it.name, now.theme == it.id, it.day.main, it.night.main) { Style.set(context, now.copy(theme = it.id)) } }
        }
        Choices("Day or night") {
            MODES.forEach { (id, name) -> Chip(name, now.mode == id) { Style.set(context, now.copy(mode = id)) } }
        }
    }
}

/** A small video with your subs, in the same proportions as sideways on this phone. */
@Composable
private fun Example(style: Style, size: Int) = BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(18.dp))) {
    val high = with(LocalDensity.current) { maxHeight.toPx() }
    val letters = high * .049f * SIZES[size].scale
    Canvas(Modifier.fillMaxSize()) { // a kitchen: a lamp, a counter and a pan
        val (w, h) = this.size.width to this.size.height
        drawRect(Color(0xFFC98F6B))
        drawRect(Color(0xFF8A5A44), Offset(0f, h * .66f))
        drawCircle(Color(0xFFFFE9B8), h * .15f, Offset(w * .74f, h * .2f))
        drawRect(Color(0xFF5A3A2A), Offset(w * .52f, h * .6f), androidx.compose.ui.geometry.Size(w * .24f, h * .035f))
        drawOval(Color(0xFF2F3437), Offset(w * .31f, h * .5f), androidx.compose.ui.geometry.Size(w * .24f, h * .24f))
    }
    @Composable
    fun line(words: String, look: LineLook, size: Float, modifier: Modifier) =
        AndroidView({ context -> SubView(context).apply { text = words } }, modifier) { it.dress(look, size) } // setting the text again would draw without end
    line("¡Era la última sartén limpia!", LineLook("white", "clean", "thin", "black", 0), high * .042f,
        Modifier.align(Alignment.BottomCenter).padding(bottom = maxHeight * .095f))
    line("Ten minutes earlier", style.printed, letters, Modifier.align(Alignment.TopCenter).padding(top = maxHeight * .05f))
    line("That was the last clean pan.", style.spoken, letters, Modifier.align(Alignment.BottomCenter).padding(bottom = maxHeight * usualBottom(style.spoken)))
}

@Composable
fun StyleScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val now = Style.now
    var printed by rememberSaveable { mutableStateOf(false) }
    var size by remember { mutableIntStateOf(Style.size(context)) }
    val look = if (printed) now.printed else now.spoken
    fun set(new: LineLook) = Style.set(context, if (printed) now.copy(printed = new) else now.copy(spoken = new))

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(20.dp, 4.dp, 20.dp, 12.dp)) { // stays while you scroll, so you see every change
            TextButton(onBack, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("‹ Settings", style = Type.Strong) }
            Example(now, size)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 4.dp, 20.dp, 20.dp), Arrangement.spacedBy(18.dp)) {
            Choices("Ready-made") {
                LOOKS.forEach { ready ->
                    Chip(ready.name, now.spoken == ready.spoken && now.printed == ready.printed) { Style.set(context, now.copy(spoken = ready.spoken, printed = ready.printed)) }
                }
            }
            Choices("Size") {
                SIZES.forEachIndexed { number, it -> Chip(it.name, size == number) { size = number; Style.setSize(context, number) } }
            }
            Row(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape).padding(4.dp)) {
                Tab("Spoken words", !printed, Modifier.weight(1f)) { printed = false }
                Tab("Text in the video", printed, Modifier.weight(1f)) { printed = true }
            }
            Card {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(18.dp)) {
                    Choices("Color") { COLORS.forEach { Swatch(it.name, look.color == it.id, it.argb) { set(look.copy(color = it.id)) } } }
                    Choices("Font") {
                        FONTS.forEach { font ->
                            Chip(font.name, look.font == font.id, font = remember { FontFamily(Fonts.get(context, font.id)) }) { set(look.copy(font = font.id)) }
                        }
                    }
                    Choices("Outline") { OUTLINES.forEach { Chip(it.name, look.outline == it.id) { set(look.copy(outline = it.id)) } } }
                    Choices("Background") {
                        BACKS.forEach { Swatch("${it.name} background", look.back == it.id, it.argb) { set(look.copy(back = it.id, opacity = if (look.opacity == 0) 75 else look.opacity)) } }
                    }
                    Choices("Background strength") {
                        OPACITIES.forEach { Chip(if (it == 0) "Off" else "$it%", look.opacity == it) { set(look.copy(opacity = it)) } }
                    }
                }
            }
            Text("Drag a line on YouTube to move it.", color = soft, style = Type.Small)
        }
    }
}

@Composable
private fun Tab(words: String, chosen: Boolean, modifier: Modifier, choose: () -> Unit) = Surface(
    choose, modifier.semantics { selected = chosen }, shape = CircleShape, color = if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent) {
    Box(Modifier.heightIn(min = 44.dp).padding(8.dp), Alignment.Center) {
        Text(words, style = Type.Strong, color = if (chosen) MaterialTheme.colorScheme.onPrimary else soft)
    }
}
