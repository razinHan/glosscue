package io.github.razinhan.hintmark

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.razinhan.hintmark.languages.SPOKEN
import io.github.razinhan.hintmark.languages.spokenLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Opens an app with Hintmark floating on top. */
@Composable
fun LiveScreen(work: Work) {
    val context = LocalContext.current
    var askLink by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(false) }
    var languages by remember { mutableStateOf(false) }
    var spoken by remember { mutableStateOf(LiveService.spoken(context)) }
    var other by remember { mutableStateOf(settings(context).getString("other app", "").orEmpty()) }
    val otherName = remember(other) { if (other.isEmpty()) null else appName(context, other) }
    val inside = Modifier.padding(16.dp)

    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(14.dp)) {
        Text("Live", style = Type.Title)
        if (LiveService.problem.isNotEmpty()) Text(LiveService.problem, color = MaterialTheme.colorScheme.error, style = Type.Body)
        if (LiveService.app.isNotEmpty()) Card {
            Column(inside, Arrangement.spacedBy(10.dp)) {
                Text(if (LiveService.on) "Live subs are on" else "Hintmark floats over ${appName(context, LiveService.app) ?: "another app"}", style = Type.Name)
                QuietButton("Close Hintmark there", Modifier.fillMaxWidth()) { LiveService.close(context) }
            }
        }
        Card {
            Row(inside, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text("People speak", Modifier.weight(1f), style = Type.Body)
                Box {
                    TextButton({ languages = true }) { Text(spokenLanguage(spoken).label, style = Type.Strong) }
                    DropdownMenu(languages, { languages = false }) {
                        SPOKEN.forEach { one ->
                            DropdownMenuItem({ Text(one.label) }, {
                                spoken = one.code
                                settings(context).edit().putString("spoken", one.code).apply()
                                languages = false
                                if (LiveService.on) work.tell("Pause the live subs and start them again to use it.")
                            })
                        }
                    }
                }
            }
        }
        Card {
            Column(inside, Arrangement.spacedBy(10.dp)) {
                Text("YouTube", style = Type.Name)
                Text("For lives, and for normal videos without subs. Tap the floating logo when it starts.", color = soft, style = Type.Small)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StrongButton("Open YouTube", Modifier.weight(1f)) { LiveActivity.open(context, SubsService.YOUTUBE) }
                    QuietButton("Open a link", Modifier.weight(1f)) { askLink = true }
                }
            }
        }
        Card {
            Column(inside, Arrangement.spacedBy(10.dp)) {
                Text("Another app", style = Type.Name)
                Text("For lives in any app that lets Android share its sound. Some apps don't allow it, and then there are no subs.", color = soft, style = Type.Small)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (otherName != null) QuietButton("Open $otherName", Modifier.weight(1f)) { LiveActivity.open(context, other) }
                    QuietButton(if (otherName == null) "Choose an app" else "Choose another", Modifier.weight(1f)) { pick = true }
                }
            }
        }
        Text("Android asks every time if Hintmark may record. The sound goes only to Google, with your own key, and nothing of it is saved.\n\n" +
            "Beta means that nobody has tested this language well yet. The subs work, but a sentence can be cut in the wrong place.", color = soft, style = Type.Small)
    }
    if (askLink) TextDialog("Open a link", "YouTube link", "Open", onClose = { askLink = false }) { link ->
        val id = videoId(link)
        if (id == null) work.tell("That is not a YouTube video link.") else LiveActivity.open(context, SubsService.YOUTUBE, id)
        askLink = false
    }
    if (pick) AppDialog({ pick = false }) { app ->
        other = app.id
        settings(context).edit().putString("other app", app.id).apply()
        pick = false
        LiveActivity.open(context, app.id)
    }
}

@Composable
private fun AppDialog(onClose: () -> Unit, choose: (OtherApp) -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf(emptyList<OtherApp>()) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { otherApps(context) } }
    AlertDialog(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Where is the live?", style = Type.Name) }, confirmButton = { TextButton(onClose) { Text("Cancel") } },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(apps, key = { it.id }) { app ->
                    Text(app.name, Modifier.fillMaxWidth().clickable { choose(app) }.padding(vertical = 13.dp), style = Type.Body)
                }
            }
        })
}
