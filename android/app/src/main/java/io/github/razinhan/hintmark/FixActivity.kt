package io.github.razinhan.hintmark

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A small window over YouTube where you correct one line. The video waits, then goes on. */
class FixActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val video = video
        val line = line
        if (video == null || line == null) return finish() // Android closed the app in between
        enableEdgeToEdge()
        setContent { Look { FixWindow(video, line, ::finish) } }
    }

    override fun finish() {
        super.finish()
        afterwards?.invoke()
        afterwards = null
    }

    companion object {
        var video: String? = null
        var line: SubLine? = null
        var afterwards: (() -> Unit)? = null
    }
}

@Composable
private fun FixWindow(id: String, line: SubLine, close: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(line.text) }
    var problem by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
        .clickable(remember { MutableInteractionSource() }, null, onClick = close).safeDrawingPadding().padding(12.dp), Alignment.BottomCenter) {
        Card(Modifier.clickable(remember { MutableInteractionSource() }, null) {}) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
                Text("Fix this line", style = Type.Name)
                if (line.from.isNotEmpty()) Text(line.from, color = soft, style = Type.Body)
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(Library.target.name) }, maxLines = 4)
                if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error, style = Type.Small)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
                    QuietButton("Cancel", action = close)
                    StrongButton(if (saving) "Saving" else "Save", enabled = !saving && text.isNotBlank() && text.trim() != line.text) {
                        saving = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) { Library.fix(context, id, line, text) }
                                close()
                            } catch (error: Exception) {
                                problem = if (error is Problem) error.message.orEmpty() else "Something went wrong. Please try again."
                                saving = false
                            }
                        }
                    }
                }
            }
        }
    }
}
