package io.github.razinhan.glosscue

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Asks before any free requests are spent. YouTube's Share button leads here, and so does every "Make subs". */
class ConfirmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().take(1500)
        enableEdgeToEdge()
        setContent { Look { ConfirmWindow(link, ::finish) } }
    }

    companion object {
        fun open(context: Context, link: String) = context.startActivity(
            Intent(context, ConfirmActivity::class.java).putExtra(Intent.EXTRA_TEXT, link))
    }
}

fun aboutCost(video: VideoCheck): String {
    val (used, free, sure) = video.count
    return "Needs about ${video.cost} Gemini ${if (video.cost == 1) "request" else "requests"}. Used today: $used of ${if (sure) "" else "about "}$free." +
        if (sure && used >= free) " The best model is used up for today, so another one helps." else ""
}

@Composable
private fun ConfirmWindow(link: String, close: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var info by remember { mutableStateOf<VideoCheck?>(null) }
    var problem by remember { mutableStateOf("") }

    var again by remember { mutableIntStateOf(0) }

    LaunchedEffect(link, again) {
        problem = ""
        try {
            info = withContext(Dispatchers.IO) { Library.open(context); Library.check(context, link) }
        } catch (error: Exception) {
            problem = error.words()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
        .clickable(remember { MutableInteractionSource() }, null, onClick = close).safeDrawingPadding().padding(12.dp), Alignment.BottomCenter) {
        Card(Modifier.clickable(remember { MutableInteractionSource() }, null) {}) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                val video = info
                val ready = video?.status == "ready"
                val busy = video?.status in listOf("working", "waiting")
                Text(when {
                    ready -> "You already have these subs"
                    busy -> "These subs are already on the way"
                    else -> "Make subs?"
                }, style = Type.Name)
                if (video == null) {
                    if (problem.isEmpty()) Text("Checking the video. This spends nothing.", color = soft, style = Type.Body)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Picture(video.id, video.seconds)
                        Text(video.title, style = Type.Strong, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    if (!ready && !busy) {
                        if (video.seconds == 0) Text("I still need the length of this video. Open it in YouTube and let it play for a moment. Then come back here and press Look again.", style = Type.Body)
                        else Text(aboutCost(video), color = soft, style = Type.Small)
                        if (video.otherTitle.isNotEmpty()) Text("The length ${clock(video.seconds)} comes from the video open in YouTube: " +
                            "“${video.otherTitle}”. Only go on if that is this video.", color = MaterialTheme.colorScheme.error, style = Type.Small)
                    }
                }
                if (problem.isNotEmpty()) Text(problem, color = MaterialTheme.colorScheme.error, style = Type.Body)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
                    QuietButton(if (ready || busy || video == null) "Close" else "No", action = close)
                    if (ready) StrongButton("Watch") {
                        Library.tapped = video!!.id
                        Library.hidden = false
                        context.open(youTubeLink(video.id))
                        close()
                    } else if (video != null && !busy && video.seconds == 0) {
                        QuietButton("Look again") { again++ }
                        StrongButton("Open YouTube") { context.open(youTubeLink(video.id)) }
                    } else if (video != null && !busy) StrongButton("Make subs") {
                        try {
                            if (!GeminiKey.exists(context)) throw Problem("Add your Gemini key in Settings first.")
                            MakerService.start(context, Video(video.id, video.title, video.seconds, channel = video.channel))
                            Toast.makeText(context.applicationContext, "Glosscue is making them. You can use other apps.", Toast.LENGTH_LONG).show()
                            close()
                        } catch (error: Problem) {
                            problem = error.words()
                        }
                    }
                }
            }
        }
    }
}
