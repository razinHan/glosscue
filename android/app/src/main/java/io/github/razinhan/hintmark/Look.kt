package io.github.razinhan.hintmark

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

private fun scheme(paint: Paint, night: Boolean): ColorScheme {
    val (bg, nav, card, track, text) = listOf(paint.bg, paint.nav, paint.card, paint.track, paint.text).map { Color(it) }
    val usual = if (night) darkColorScheme() else lightColorScheme()
    return usual.copy(
        primary = Color(paint.main), onPrimary = Color(paint.onMain), background = bg, onBackground = text,
        surface = bg, onSurface = text, onSurfaceVariant = Color(paint.soft),
        secondaryContainer = track, onSecondaryContainer = text, surfaceContainer = nav, surfaceContainerHigh = card, surfaceContainerHighest = track,
        outline = Color(paint.edge), outlineVariant = Color(paint.line),
        error = if (night) Color(0xFFFF9A91) else Color(0xFFB3261E), inverseSurface = text, inverseOnSurface = bg)
}

/** Your color, by day or by night. */
@Composable
fun Look(content: @Composable () -> Unit) {
    val context = LocalContext.current
    remember { Style.open(context) }
    val style = Style.now
    val night = style.mode == "night" || style.mode == "auto" && isSystemInDarkTheme()
    val theme = THEMES.first { it.id == style.theme }
    val window = (context as? Activity)?.window
    if (window != null) SideEffect { // the clock and the battery of Android have to stay readable
        WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
    }
    MaterialTheme(colorScheme = scheme(if (night) theme.night else theme.day, night), content = content)
}

val soft @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

object Type {
    val Title = TextStyle(fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
    val Name = TextStyle(fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold)
    val Strong = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(fontSize = 16.sp, lineHeight = 23.sp)
    val Small = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(content = content)
    }

@Composable
fun StrongButton(words: String, modifier: Modifier = Modifier, enabled: Boolean = true, action: () -> Unit) =
    Button(action, modifier.heightIn(min = 48.dp), enabled) { Text(words, style = Type.Strong) }

@Composable
fun QuietButton(words: String, modifier: Modifier = Modifier, action: () -> Unit) =
    OutlinedButton(action, modifier.heightIn(min = 48.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Text(words, style = Type.Strong, color = MaterialTheme.colorScheme.onSurface)
    }

@Composable
fun Heading(words: String, modifier: Modifier = Modifier) = Text(words, modifier, soft, style = Type.Strong)
