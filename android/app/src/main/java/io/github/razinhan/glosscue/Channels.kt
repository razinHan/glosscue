package io.github.razinhan.glosscue

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** since: when you followed it, in seconds. */
data class Channel(val id: String, val title: String, val since: Long)

/** Following channels without another key: YouTube has a public feed of the newest uploads of every channel. */
object Channels {
    var all by mutableStateOf(emptyList<Channel>())
        private set
    private var seen = listOf<String>() // uploads that were already there, or that you already answered
    private var opened = false

    private fun file(context: Context) = File(context.filesDir, "channels.json")

    @Synchronized fun open(context: Context) {
        if (opened) return
        opened = true
        if (file(context).exists()) try {
            val saved = JSONObject(file(context).readText())
            val rows = saved.getJSONArray("channels")
            all = (0 until rows.length()).map { rows.getJSONObject(it) }.map { Channel(it.getString("id"), it.getString("title"), it.getLong("since")) }
            val ids = saved.getJSONArray("seen")
            seen = (0 until ids.length()).map { ids.getString(it) }
        } catch (_: JSONException) { // a damaged file. The channels can be followed again
        }
    }

    private fun save(context: Context) {
        seen = seen.distinct().takeLast(1000)
        Library.write(file(context), JSONObject().put("seen", JSONArray(seen))
            .put("channels", JSONArray(all.map { JSONObject().put("id", it.id).put("title", it.title).put("since", it.since) })).toString())
    }

    private fun feed(id: String): Feed {
        val (code, text) = try { Net.call("https://www.youtube.com/feeds/videos.xml?channel_id=$id") } catch (_: IOException) { 0 to "" }
        if (code != 200) throw Problem("YouTube's list of new videos does not answer right now. This happens now and then. Try again later.")
        return readFeed(text)
    }

    /** The page of a channel says where its feed is, for programs like this one. */
    private fun idOf(name: String): String {
        channelIdIn(name)?.let { return it }
        val handle = Regex("""@[\p{L}\p{N}_.\-·]{3,60}""").find(name)?.value ?: throw Problem("Paste the link of the channel, or write it like @channelname.")
        val place = Regex("""application/rss\+xml[^>]*channel_id=(UC[\w-]{22})""")
        val (code, text) = try {
            Net.call("https://www.youtube.com/" + java.net.URLEncoder.encode(handle, "UTF-8").replace("%40", "@"), enough = place)
        } catch (_: IOException) {
            throw Problem("I can't reach YouTube. Check your internet.")
        }
        return place.find(text)?.groupValues?.get(1)?.takeIf { code == 200 } ?: throw Problem("I can't find that channel. Paste its link from the YouTube app.")
    }

    /** What is there already counts as seen, so only new videos appear. */
    @Synchronized fun follow(context: Context, name: String) {
        val id = idOf(name)
        val feed = feed(id)
        seen = seen + feed.uploads.map { it.id }
        all = all.filter { it.id != id } + Channel(id, feed.title.ifEmpty { name }.take(100), System.currentTimeMillis() / 1000)
        save(context)
    }

    @Synchronized fun unfollow(context: Context, id: String) {
        all = all.filter { it.id != id }
        save(context)
    }

    /** Looks for new uploads and gives how many are new. It spends no Gemini requests. */
    @Synchronized fun look(context: Context): Int {
        settings(context).edit().putLong("looked", System.currentTimeMillis()).apply()
        var found = 0
        var problem: Problem? = null
        for (channel in all) {
            val uploads = try { feed(channel.id).uploads } catch (trouble: Problem) { problem = trouble; continue }
            for (upload in uploads) {
                if (upload.id in seen || upload.published < channel.since - 86_400 || Library.videos.any { it.id == upload.id }) continue
                Library.add(context, Video(upload.id, upload.title, 0, "new", channel = channel.title, published = upload.published))
                found++
            }
            seen = seen + uploads.map { it.id }
        }
        save(context)
        if (found == 0) problem?.let { throw it }
        return found
    }

    @Synchronized fun deleteEverything(context: Context) {
        all = emptyList()
        seen = emptyList()
        file(context).delete()
    }
}
