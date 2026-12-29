package io.github.razinhan.glosscue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@Composable
fun VideosScreen(work: Work) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var looking by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var sort by remember { mutableStateOf(Sort.entries.firstOrNull { it.name == settings(context).getString("sort", null) } ?: Sort.Made) }
    var turned by remember { mutableStateOf(settings(context).getBoolean("sort turned", false)) }
    fun sortBy(by: Sort, turn: Boolean) {
        sort = by
        turned = turn
        settings(context).edit().putString("sort", by.name).putBoolean("sort turned", turn).apply()
    }
    val videos = sortVideos(Library.videos, sort, turned, Library::name)
    val busy = videos.filter { it.status in listOf("working", "waiting", "paused", "failed") }
    val ready = videos.filter { it.status == "ready" || it.status == "incomplete" }
    val skipped = videos.filter { it.status == "skipped" }
    val fresh = videos.filter { it.status == "new" }
    val channels = Channels.all

    LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Videos", Modifier.weight(1f), style = Type.Title)
                if (channels.isNotEmpty()) TextButton({ looking = true; work.look { looking = false } }, enabled = !looking) {
                    Text(if (looking) "Checking" else "Refresh", style = Type.Strong)
                }
                StrongButton("Add a link") { adding = true }
            }
        }
        if (videos.size > 1) item { SortRow(sort, turned, ::sortBy) }
        if (fresh.isNotEmpty()) item { Heading("New on your channels", Modifier.padding(top = 8.dp)) }
        items(fresh, key = { it.id }) { NewCard(it, work) }
        items(busy, key = { it.id }) { BusyCard(it, work) }
        if (ready.isNotEmpty()) item { Heading("Ready", Modifier.padding(top = 8.dp)) }
        items(ready, key = { it.id }) { ReadyRow(it, work, sort) }
        if (videos.isEmpty()) item {
            Text("No videos yet. Add a link, or press Share in YouTube and choose Glosscue.", color = soft, style = Type.Body)
        }
        if (skipped.isNotEmpty()) item { Heading("Skipped", Modifier.padding(top = 8.dp)) }
        items(skipped, key = { it.id }) { SkippedRow(it, work) }
        item {
            HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Following ${channels.size} ${if (channels.size == 1) "channel" else "channels"}", style = Type.Body)
                    Text(if (channels.isEmpty()) "Follow a channel to see its new videos here." else channels.joinToString { it.title }, color = soft, style = Type.Small)
                }
                TextButton({ editing = true }) { Text("Edit", style = Type.Strong) }
            }
        }
    }

    if (adding) TextDialog("Add a link", "YouTube link", "Check", onClose = { adding = false }) { link ->
        adding = false
        ConfirmActivity.open(context, link)
    }
    if (editing) ChannelsDialog(work) { editing = false }
}

@Composable
private fun SortRow(sort: Sort, turned: Boolean, choose: (Sort, Boolean) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Sort by", color = soft, style = Type.Small)
        Box {
            TextButton({ menu = true }) { Text("${sort.label} ▾", style = Type.Strong) }
            DropdownMenu(menu, { menu = false }) {
                Sort.entries.forEach { DropdownMenuItem({ Text(it.label, style = Type.Body) }, { menu = false; choose(it, false) }) }
            }
        }
        TextButton({ choose(sort, !turned) }) { Text("${if (turned) sort.turned else sort.usual} ⇅", style = Type.Strong) }
    }
}

/** The date that the list is sorted by. */
private fun dateLine(video: Video, sort: Sort): String {
    val made = if (video.made > 0) video.made else video.added
    val (words, date) = if (sort == Sort.Made) "Subs made" to made else "Uploaded" to video.published
    if (date == 0L) return "Saved on this phone"
    return "$words ${java.time.Instant.ofEpochSecond(date).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH))}"
}

@Composable
private fun NewCard(video: Video, work: Work) = Card {
    val context = LocalContext.current
    Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Picture(video.id, video.seconds)
            Text(Library.name(video), style = Type.Strong, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (video.channel.isNotEmpty()) Text(video.channel, color = soft, style = Type.Small)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton({ work.run { Library.change(context, video.id) { it.copy(status = "skipped", message = "You skipped it.") }; null } }) { Text("Skip", style = Type.Strong) }
            QuietButton("Make subs") { ConfirmActivity.open(context, "https://youtu.be/${video.id}") }
        }
    }
}

@Composable
private fun BusyCard(video: Video, work: Work) = Card {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
        val working = video.status == "working"
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(when (video.status) {
                "working" -> "Making subs"
                "waiting" -> "Waiting"
                "paused" -> "Paused"
                else -> "Did not work"
            }, color = if (video.status == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = Type.Small, fontWeight = FontWeight.SemiBold)
            Text(if (video.total > 0) "${video.done} of ${video.total} parts" else clock(video.seconds), color = soft, style = Type.Small)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Library.name(video), Modifier.weight(1f), style = Type.Strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!working) More(video, work)
        }
        if (video.total > 0) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(video.total) {
                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(
                    if (it < video.done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest))
            }
        }
        if (video.message.isNotEmpty()) Text(video.message, color = soft, style = Type.Small)
        val again = video.status == "paused" || video.status == "failed"
        if (video.readyUntil > 0) Text("Ready up to ${clock(video.readyUntil)}", color = soft, style = Type.Small)
        if (video.watchable || again) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) {
                if (again) QuietButton("Try now") { work.tryAgain(video) }
                if (video.watchable) QuietButton("Start watching") { work.watch(video) }
            }
        }
    }
}

@Composable
private fun ReadyRow(video: Video, work: Work, sort: Sort) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Watch") { work.watch(video) },
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Picture(video.id, video.seconds)
        Column(Modifier.weight(1f)) {
            Text(Library.name(video), style = Type.Body.copy(fontSize = 15.sp, lineHeight = 21.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (video.status != "ready" || "lighter" in video.message) video.message else dateLine(video, sort), color = soft, style = Type.Small.copy(fontSize = 13.sp))
        }
        if (video.status != "ready") TextButton({ work.tryAgain(video) }) { Text("Try again") }
        More(video, work)
    }
}

@Composable
private fun SkippedRow(video: Video, work: Work) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(Library.name(video), style = Type.Body.copy(fontSize = 15.sp, lineHeight = 21.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(video.message, color = soft, style = Type.Small.copy(fontSize = 13.sp))
        }
        TextButton({ ConfirmActivity.open(context, "https://youtu.be/${video.id}") }) { Text("Make subs") }
        More(video, work)
    }
}

/** The three dots behind a video. */
@Composable
private fun More(video: Video, work: Work) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    Box {
        IconButton({ menu = true }, Modifier.semantics { contentDescription = "More for ${Library.name(video)}" }) {
            Text("⋮", color = soft, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text("Remove video", style = Type.Body) }, { menu = false; sure = true })
        }
    }
    if (sure) RemoveDialog(video, { sure = false }) {
        sure = false
        work.run { Library.remove(context, video.id); null }
    }
}

/** The picture from YouTube. Until it has loaded, a small drawing of our two lines of subs. */
@Composable
fun Picture(id: String, seconds: Int) {
    val tints = listOf(0xFF5A4B8A, 0xFF2F6673, 0xFF7A4A5C, 0xFF3F5F95, 0xFF5C6B3E)
    val line = Modifier.height(5.dp).clip(RoundedCornerShape(3.dp))
    Box(Modifier.size(112.dp, 63.dp).clip(RoundedCornerShape(10.dp)).background(Color(tints[id.hashCode().mod(tints.size)]))) {
        Box(Modifier.align(Alignment.TopCenter).padding(top = 9.dp).then(line).width(68.dp).background(Color(0xFFFFE169)))
        Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp).then(line).width(48.dp).background(Color.White))
        AsyncImage("https://i.ytimg.com/vi/$id/mqdefault.jpg", null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        if (seconds > 0) Text(clock(seconds), Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.75f)).padding(horizontal = 4.dp),
            Color.White, 11.sp, fontWeight = FontWeight.SemiBold, lineHeight = 15.sp)
    }
}
