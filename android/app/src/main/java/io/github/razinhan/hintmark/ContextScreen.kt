package io.github.razinhan.hintmark

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private class Edit(val names: Boolean, val before: Word? = null, val fix: Fixed? = null)

/** Your names, nicknames and jokes. You can share them as a small file. */
@Composable
fun ContextScreen(work: Work) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pack = Library.pack
    var edit by remember { mutableStateOf<Edit?>(null) }
    var about by remember { mutableStateOf(false) }
    var theirs by remember { mutableStateOf<Pack?>(null) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) scope.launch {
            try {
                theirs = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(file)?.use { it.readNBytes(PACK_FILE_SIZE * 3 + 1) } ?: throw IOException()
                    if (bytes.size > PACK_FILE_SIZE * 3) throw Problem("This file is too big for a context pack.")
                    readPackFile(String(bytes))
                }
            } catch (problem: Exception) {
                work.tell(problem.words())
            }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { file ->
        if (file != null) work.run {
            context.contentResolver.openOutputStream(file, "wt")?.use { it.write(writePackFile(Library.pack).toByteArray()) } ?: throw IOException()
            "Saved. You can send this file to a friend."
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Context", style = Type.Title)
            StrongButton("Add a word") { edit = Edit(true) }
        }
        Text("Tell the AI what a fan of these videos knows. It uses this for new videos and lives.", color = soft, style = Type.Small)
        Card {
            Row(Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(pack.name, style = Type.Name)
                    Text(if (pack.on) pack.about.ifEmpty { "Used for all new subs" } else "Off. New subs don't know these words", color = soft, style = Type.Small)
                }
                Switch(pack.on, { on -> work.change({ it.copy(on = on) }) })
            }
            Row(Modifier.fillMaxWidth().padding(8.dp, 0.dp, 8.dp, 4.dp), Arrangement.End) {
                TextButton({ open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Open a pack") }
                if (pack.names.isNotEmpty() || pack.words.isNotEmpty())
                    TextButton({ save.launch(clean(pack.name, 60).replace(Regex("""[^\p{L}\p{N} _-]"""), "").trim().ifEmpty { "My words" } + ".hintmark.json") }) { Text("Save") }
                TextButton({ about = true }) { Text("Describe it") }
            }
        }
        if (pack.waiting.isNotEmpty()) {
            Heading("Lines you fixed")
            Text("Is there a name or a word in them that the AI should know next time?", color = soft, style = Type.Small)
            pack.waiting.asReversed().forEach { fix ->
                Card {
                    Column(Modifier.padding(16.dp, 12.dp), Arrangement.spacedBy(4.dp)) {
                        if (fix.from.isNotEmpty()) Text(fix.from, color = soft, style = Type.Small)
                        Text(fix.old, color = soft, style = Type.Body)
                        Text("→ ${fix.new}", style = Type.Strong)
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(8.dp, Alignment.End)) {
                            TextButton({ work.change({ old -> old.copy(waiting = old.waiting.filter { it.id != fix.id }) }) }) { Text("Nothing to keep") }
                            QuietButton("Keep a word") { edit = Edit(false, fix = fix) }
                        }
                    }
                }
            }
        }
        Group("Names", "People, places and brands. How they are said or written, and how you want to read them.", pack.names) { edit = Edit(true, it) }
        Group("Nicknames, jokes and words", "Everything else that a stranger would not understand.", pack.words) { edit = Edit(false, it) }
    }

    edit?.let { now -> WordDialog(work, now.names, now.before, now.fix) { edit = null } }
    if (about) AboutDialog(work, pack) { about = false }
    theirs?.let { PackDialog(work, it) { theirs = null } }
}

@Composable
private fun Group(name: String, about: String, words: List<Word>, onTap: (Word) -> Unit) {
    var all by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Heading(name)
        if (words.size > 8) TextButton({ all = !all }) { Text(if (all) "Show fewer" else "See all ${words.size}", style = Type.Strong) }
    }
    if (words.isEmpty()) Text(about, color = soft, style = Type.Small) else Words(if (all) words else words.take(8), onTap)
}

@Composable
private fun Words(words: List<Word>, onTap: (Word) -> Unit) {
    Card {
        words.forEachIndexed { i, word ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Change") { onTap(word) }.heightIn(min = 48.dp).padding(16.dp, 10.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(word.from, Modifier.weight(1f), style = Type.Body)
                Text(word.to, Modifier.weight(1f), style = Type.Strong)
            }
        }
    }
}
