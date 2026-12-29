package io.github.razinhan.glosscue

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.razinhan.glosscue.languages.TARGETS
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** What you should know before spending requests. seconds is 0 when the length is not known yet. */
data class VideoCheck(val id: String, val title: String, val channel: String, val seconds: Int, val status: String, val cost: Int, val count: Count,
    /** The length comes from an open video with another title. */
    val otherTitle: String = "")

/** Your videos, their subs and your context. Everything is kept on this phone. */
object Library {
    var videos by mutableStateOf(emptyList<Video>())
        private set
    var pack by mutableStateOf(Pack())
        private set
    var translatedTitles by mutableStateOf(true)
        private set
    @Volatile var tapped: String? = null
    @Volatile var appOpen = false // Glosscue itself is on the screen, so nothing floats over it
    @Volatile var hidden = false // you chose "Hide subs". It ends when you open another video
    private val lines = ConcurrentHashMap<String, List<SubLine>>()
    private var opened = false

    /** The language of the subs. */
    val target = TARGETS.first()

    // ---------- files ----------
    private fun folder(context: Context) = File(context.filesDir, "videos").apply { mkdirs() }
    private fun folder(context: Context, id: String): File {
        require(isVideoId(id))
        return File(folder(context), id).apply { mkdirs() }
    }
    private fun listFile(context: Context) = File(context.filesDir, "list.json")
    private fun packFile(context: Context) = File(context.filesDir, "context.json")
    private fun subsFile(context: Context, id: String) = File(folder(context, id), "subs.json")
    private fun fixesFile(context: Context, id: String) = File(folder(context, id), "fixes.json")
    fun pieceFile(context: Context, id: String, start: Int) = File(folder(context, id), "piece-$start.json")
    fun contextFile(context: Context, id: String) = File(folder(context, id), "context.txt")

    fun write(file: File, text: String) {
        val temporary = File(file.path + ".tmp") // so a crash can't leave half a file
        temporary.writeText(text)
        temporary.renameTo(file)
    }

    /** Reads what is kept on the phone. Slow the first time. */
    @Synchronized fun open(context: Context) {
        if (opened) return
        opened = true
        translatedTitles = settings(context).getBoolean("titles", true)
        try {
            if (packFile(context).exists()) pack = readPack(packFile(context).readText())
            if (listFile(context).exists()) videos = readVideos(JSONArray(listFile(context).readText())).map {
                if (it.status != "working" && it.status != "waiting") it else it.copy(status = "paused", message = "Android stopped it. Finished parts are saved.")
            }
            for (video in videos.filter { it.watchable && subsFile(context, it.id).exists() }) lines[video.id] = withFixes(readLines(subsFile(context, video.id).readText()), fixes(context, video.id))
        } catch (_: JSONException) { // a damaged file. The videos can be added again
        }
    }

    // ---------- the list ----------
    @Synchronized private fun store(context: Context, list: List<Video>) {
        videos = list
        write(listFile(context), JSONArray(list.map { it.toJson() }).toString())
    }

    @Synchronized fun change(context: Context, id: String, how: (Video) -> Video) = store(context, videos.map { if (it.id == id) how(it) else it })

    /** Puts a video on the list, or takes the place of the one that is there. */
    @Synchronized fun add(context: Context, video: Video) {
        if (!isVideoId(video.id)) throw Problem("That is not a YouTube video link.")
        val old = videos.find { it.id == video.id }
        val new = video.copy(title = video.title.take(200), channel = video.channel.take(100), added = old?.added ?: (System.currentTimeMillis() / 1000),
            titleTo = video.titleTo.ifEmpty { old?.titleTo.orEmpty() }, published = if (video.published > 0) video.published else old?.published ?: 0)
        store(context, listOf(new) + videos.filter { it.id != video.id })
    }

    @Synchronized fun remove(context: Context, id: String) {
        val video = videos.find { it.id == id } ?: return
        if (video.status == "working") throw Problem("Its subs are being made right now. Remove it when they are done.")
        folder(context, id).deleteRecursively()
        lines.remove(id)
        store(context, videos - video)
    }

    fun name(video: Video) = if (translatedTitles && video.titleTo.isNotEmpty()) video.titleTo else video.title

    fun showTranslatedTitles(context: Context, on: Boolean) {
        translatedTitles = on
        settings(context).edit().putBoolean("titles", on).apply()
    }

    // ---------- the subs ----------
    fun linesOf(video: Video): List<SubLine> = lines[video.id].orEmpty()

    @Synchronized fun saveLines(context: Context, id: String, new: List<SubLine>) {
        write(subsFile(context, id), writeLines(new))
        lines[id] = withFixes(new, fixes(context, id))
    }

    private fun fixes(context: Context, id: String): Map<String, String> {
        val file = fixesFile(context, id)
        if (!file.exists()) return emptyMap()
        val data = JSONObject(file.readText())
        return data.keys().asSequence().associateWith { data.getString(it) }
    }

    /** Changes one line. It also waits on the Context page, because the fix may hold a word worth keeping. */
    @Synchronized fun fix(context: Context, id: String, line: SubLine, text: String) {
        val new = text.trim().take(500)
        if (new.isEmpty() || new == line.text) return
        write(fixesFile(context, id), JSONObject(fixes(context, id) + (lineKey(line) to new)).toString())
        lines[id] = withFixes(lines[id].orEmpty(), fixes(context, id))
        changePack(context) { withFix(it, line, new) }
    }

    // ---------- the context ----------
    @Synchronized fun changePack(context: Context, how: (Pack) -> Pack) {
        pack = how(pack)
        write(packFile(context), pack.toJson().toString())
    }

    // ---------- a new video ----------
    /** Finds out what a video is. This spends no Gemini requests. */
    fun check(context: Context, link: String): VideoCheck {
        val id = videoId(link) ?: throw Problem("That is not a YouTube video link.")
        val known = videos.find { it.id == id }
        val watch = URLEncoder.encode("https://www.youtube.com/watch?v=$id", "UTF-8")
        val (code, answer) = try {
            Net.call("https://www.youtube.com/oembed?format=json&url=$watch")
        } catch (_: IOException) {
            throw Problem("I can't reach YouTube. Check your internet.")
        }
        if (code != 200) throw Problem("I can't use that video. It may be private or deleted.")
        val about = JSONObject(answer)
        val title = about.getString("title")
        val seen = Watched.find(title)
        val seconds = if ((known?.seconds ?: 0) > 0) known!!.seconds else seen?.seconds ?: 0
        val cost = splitVideo(seconds).count { !pieceFile(context, id, it.first).exists() }
        return VideoCheck(id, title, about.optString("author_name"), seconds, known?.status.orEmpty(), cost, Requests.today(context),
            otherTitle = if ((known?.seconds ?: 0) == 0 && seen != null && !seen.same) seen.title else "")
    }

    /** Your key, videos, subs, words and style. */
    @Synchronized fun deleteEverything(context: Context) {
        folder(context).deleteRecursively()
        listFile(context).delete()
        packFile(context).delete()
        lines.clear()
        videos = emptyList()
        pack = Pack()
        settings(context).edit().clear().commit()
        Overlay.saved(context).edit().clear().commit()
        Models.reset()
        Style.forget()
    }
}

/** Lengths of the videos that were open in the YouTube app. This is how the phone knows a length without another key. */
object Watched {
    class Found(val title: String, val seconds: Int, val same: Boolean)

    private val lengths = LinkedHashMap<String, Long>()

    @Synchronized fun add(title: String, length: Long) {
        if (title.isEmpty() || length <= 0) return
        val longest = maxOf(lengths.remove(title) ?: 0, length) // during an ad, YouTube reports the length of the ad
        lengths[title] = longest
        if (lengths.size > 20) lengths.remove(lengths.keys.first())
    }

    /** The video with this title, or else the last one, because YouTube may show a translated title. */
    @Synchronized fun find(title: String): Found? {
        val same = lengths.keys.lastOrNull { sameTitle(it, title) }
        val name = same ?: lengths.keys.lastOrNull() ?: return null
        val seconds = (lengths.getValue(name) / 1000).toInt()
        return if (seconds < 45) null else Found(name, seconds, same != null) // shorter is probably an ad
    }

    @Synchronized fun forget() = lengths.clear()
}
