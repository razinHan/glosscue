package io.github.razinhan.glosscue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
private fun Window(title: String, onClose: () -> Unit, confirm: @Composable () -> Unit, content: @Composable () -> Unit) = AlertDialog(
    onDismissRequest = onClose, confirmButton = confirm, title = { Text(title, style = Type.Name) }, text = content,
    dismissButton = { TextButton(onClose) { Text("Cancel") } }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)

@Composable
fun TextDialog(title: String, label: String, button: String, start: String = "", onClose: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(start) }
    Window(title, onClose, { TextButton({ onDone(text.trim()) }, enabled = text.isNotBlank()) { Text(button) } }) {
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(label) }, maxLines = 3)
    }
}

@Composable
fun RemoveDialog(video: Video, onClose: () -> Unit, onRemove: () -> Unit) = Window("Remove this video?", onClose,
    { TextButton(onRemove) { Text("Remove", color = MaterialTheme.colorScheme.error) } }) {
    Text("${Library.name(video)}\n\nIts subs and your fixes are deleted. Making them again spends new Gemini requests.", style = Type.Body)
}

/** Add or change a word. before is the word you are changing, or null for a new one. */
@Composable
fun WordDialog(work: Work, names: Boolean, before: Word?, start: Fixed? = null, onClose: () -> Unit) {
    var isName by remember { mutableStateOf(names) }
    var from by remember { mutableStateOf(before?.from ?: start?.from.orEmpty().take(WORD_LENGTH)) }
    var to by remember { mutableStateOf(before?.to ?: start?.new.orEmpty().take(WORD_LENGTH)) }
    fun save(to: String) = work.change({ pack ->
        setWord(pack, isName, from, to, before?.from.orEmpty()).let { new -> if (start == null) new else new.copy(waiting = new.waiting.filter { it.id != start.id }) }
    }, onClose)
    Window(if (before == null) "Add a word" else "Change a word", onClose,
        { TextButton({ save(to) }, enabled = from.isNotBlank() && to.isNotBlank()) { Text("Save") } }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (before == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(isName, { isName = true }, { Text("Name") })
                FilterChip(!isName, { isName = false }, { Text("Word or joke") })
            }
            OutlinedTextField(from, { from = it }, Modifier.fillMaxWidth(), label = { Text("As it is said or written") }, maxLines = 3)
            OutlinedTextField(to, { to = it }, Modifier.fillMaxWidth(), label = { Text("In ${Library.target.name}, as you want it") }, maxLines = 3)
            if (before != null) TextButton({ from = before.from; save("") }) { Text("Remove this word", color = MaterialTheme.colorScheme.error) }
            else Text("Keep only the word itself, not the whole sentence. New videos use it.", color = soft, style = Type.Small)
        }
    }
}

/** What the context is about, for the AI. */
@Composable
fun AboutDialog(work: Work, pack: Pack, onClose: () -> Unit) {
    var name by remember { mutableStateOf(pack.name) }
    var about by remember { mutableStateOf(pack.about) }
    Window("What is this about?", onClose, { TextButton({ work.change({ it.copy(name = clean(name, 60).ifEmpty { it.name }, about = clean(about, ABOUT_LENGTH)) }, onClose) }) { Text("Save") } }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
            OutlinedTextField(about, { about = it }, Modifier.fillMaxWidth(), label = { Text("One or two sentences for the AI") }, minLines = 3, maxLines = 5)
        }
    }
}

/** Shows what is in a pack before anything of it is used. */
@Composable
fun PackDialog(work: Work, theirs: Pack, onClose: () -> Unit) = Window("Add this pack?", onClose, { TextButton({ work.change({ addPack(it, theirs) }, onClose) }) { Text("Add to my words") } }) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(theirs.name, style = Type.Strong)
        if (theirs.about.isNotEmpty()) Text(theirs.about, color = soft, style = Type.Small)
        Text("${theirs.names.size} names and ${theirs.words.size} words. Look through them first. A pack from somebody else can hold wrong or rude words, and they will show up in your subs.",
            color = soft, style = Type.Small)
        LazyColumn(Modifier.heightIn(max = 240.dp)) {
            items(theirs.names + theirs.words) { word ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), Arrangement.spacedBy(12.dp)) {
                    Text(word.from, Modifier.weight(1f), style = Type.Small)
                    Text(word.to, Modifier.weight(1f), style = Type.Small, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text("When you both have a word, yours stays.", color = soft, style = Type.Small)
    }
}

@Composable
fun ChannelsDialog(work: Work, onClose: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Channels", style = Type.Name) }, confirmButton = { TextButton(onClose) { Text("Close") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Channels.all.forEach { channel ->
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(channel.title, Modifier.weight(1f), style = Type.Body)
                        TextButton({ work.run { Channels.unfollow(context, channel.id); null } }) { Text("Remove") }
                    }
                }
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Link of a channel, or @name") }, singleLine = true)
                StrongButton(if (busy) "Looking" else "Follow", enabled = name.isNotBlank() && !busy) {
                    busy = true
                    work.run({ name = ""; News.plan(context) }, { busy = false }) { Channels.follow(context, name.trim()); null }
                }
            }
        })
}
