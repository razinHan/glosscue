package io.github.razinhan.hintmark

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

/** Plain logic without any Android parts, so it can be tested quickly. */

/** One line of subs. top: text that is printed on the video. from: what was said or printed, in its own language. */
data class SubLine(val start: Double, val end: Double, val text: String, val top: Boolean, val from: String = "")

/** A video on your list. status is new, waiting, working, paused, failed, incomplete, ready or skipped.
 *  made, added and published are in seconds, 0 = not known. */
data class Video(
    val id: String, val title: String, val seconds: Int, val status: String = "ready", val message: String = "", val titleTo: String = "", val channel: String = "",
    val done: Int = 0, val total: Int = 0, val readyUntil: Int = 0, val made: Long = 0, val added: Long = 0, val published: Long = 0,
) {
    val watchable get() = status == "ready" || status == "incomplete" || readyUntil > 0

    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("seconds", seconds).put("status", status).put("message", message)
        .put("titleTo", titleTo).put("channel", channel).put("done", done).put("total", total).put("readyUntil", readyUntil)
        .put("made", made).put("added", added).put("published", published)
}

fun readVideos(list: JSONArray): List<Video> = (0 until list.length()).map { list.getJSONObject(it) }.filter { isVideoId(it.getString("id")) }.map {
    Video(it.getString("id"), it.getString("title"), it.getInt("seconds"), it.getString("status"), it.optString("message"), it.optString("titleTo"), it.optString("channel"),
        it.optInt("done"), it.optInt("total"), it.optInt("readyUntil"), it.optLong("made"), it.optLong("added"), it.optLong("published"))
}

fun readLines(json: String): List<SubLine> = JSONArray(json).let { rows ->
    (0 until rows.length()).map { rows.getJSONObject(it) }.map {
        SubLine(it.getDouble("start"), it.getDouble("end"), it.getString("text"), it.getString("lane") == "top", it.optString("from"))
    }
}
fun writeLines(lines: List<SubLine>): String = JSONArray(lines.map {
    JSONObject().put("start", it.start).put("end", it.end).put("text", it.text).put("from", it.from).put("lane", if (it.top) "top" else "bottom")
}).toString()

/** Fixes are kept apart, so making the missing parts of a video does not undo them. */
fun lineKey(line: SubLine) = "${if (line.top) "top" else "bottom"} ${"%.1f".format(Locale.ROOT, line.start)}"
fun withFixes(lines: List<SubLine>, fixes: Map<String, String>) = lines.map { line -> fixes[lineKey(line)]?.let { line.copy(text = it) } ?: line }

// ---------- what is on the screen ----------
/** If two lines clash, only the newest is shown, so nothing overlaps. */
fun lineAt(lines: List<SubLine>, top: Boolean, time: Double): SubLine? = lines.lastOrNull { it.top == top && it.start <= time && time < it.end }

/** YouTube only reports its position now and then, so we count on from the last report. Milliseconds. */
fun positionNow(position: Long, reportedAt: Long, now: Long, speed: Float, playing: Boolean): Long =
    if (playing && reportedAt > 0) position + ((now - reportedAt) * speed).toLong() else position

/** The length tells us whether our video is on, and not an ad or another video. */
fun sameLength(durationMs: Long, seconds: Int): Boolean = abs(durationMs / 1000.0 - seconds) <= 2

/** Emoji and signs may differ, so only letters and numbers count. */
fun sameTitle(a: String, b: String): Boolean {
    fun plain(text: String) = text.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    return plain(a) == plain(b)
}

/** Finds which of our videos YouTube is playing. YouTube may show the original title or a translated one.
 *  A video you tapped in our app may even have a third title. For the rest, the length alone is not proof enough. */
fun findVideo(videos: List<Video>, title: String, durationMs: Long, tapped: String?): Video? {
    val fits = videos.filter { it.watchable && sameLength(durationMs, it.seconds) }
    return fits.firstOrNull { sameTitle(title, it.title) || it.titleTo.isNotEmpty() && sameTitle(title, it.titleTo) } ?: fits.firstOrNull { it.id == tapped }
}

// ---------- the list ----------
/** The ways to sort the list, with the words for both directions. The first direction is the usual one. */
enum class Sort(val label: String, val usual: String, val turned: String) {
    Made("Subs made", "Newest first", "Oldest first"), Published("Upload date", "Newest first", "Oldest first"),
    Title("Title", "A to Z", "Z to A"), Length("Length", "Longest first", "Shortest first")
}

/** Videos without a known date are always last. */
fun sortVideos(videos: List<Video>, by: Sort, turned: Boolean, name: (Video) -> String): List<Video> {
    fun date(video: Video) = if (by == Sort.Published) video.published else if (video.made > 0) video.made else video.added
    return when (by) {
        Sort.Title -> videos.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, name)).let { if (turned) it.reversed() else it }
        Sort.Length -> if (turned) videos.sortedBy { it.seconds } else videos.sortedByDescending { it.seconds }
        else -> videos.partition { date(it) > 0 }.let { (known, unknown) -> (if (turned) known.sortedBy(::date) else known.sortedByDescending(::date)) + unknown }
    }
}

/** One word for what you can be told about a video, or null when there is nothing to tell. */
fun news(video: Video): String? = when (video.status) {
    "ready" -> "ready ${video.id} ${video.made}" // made again is news too
    "new" -> "new ${video.id}"
    "failed", "incomplete", "paused" -> if (video.message.startsWith("Stopped.")) null else "stopped ${video.id} ${video.status}" // you pressed Stop yourself
    else -> null
}

// ---------- YouTube's public feed of a channel ----------
class Upload(val id: String, val title: String, val published: Long)
class Feed(val title: String, val uploads: List<Upload>)

private fun plainText(text: String) = Regex("&(amp|lt|gt|quot|#39|apos);").replace(text) {
    when (it.groupValues[1]) { "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; else -> "'" }
}

/** The uploads in a feed, newest first. Shorts are left out. */
fun readFeed(text: String): Feed {
    fun inside(part: String, tag: String) = plainText(Regex("<$tag>([^<]*)</$tag>").find(part)?.groupValues?.get(1).orEmpty())
    val parts = text.split("<entry>")
    return Feed(inside(parts[0], "title"), parts.drop(1).filter { "youtube.com/shorts/" !in it }.map {
        Upload(inside(it, "yt:videoId"), inside(it, "title"), runCatching { java.time.OffsetDateTime.parse(inside(it, "published")).toEpochSecond() }.getOrDefault(0))
    }.filter { isVideoId(it.id) })
}

fun channelIdIn(text: String): String? = Regex("""(?<![\w-])UC[\w-]{22}(?![\w-])""").find(text)?.value
