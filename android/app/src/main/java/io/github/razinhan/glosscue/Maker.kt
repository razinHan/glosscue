package io.github.razinhan.glosscue

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Makes the subs of one video. Every finished part is saved, so nothing is made twice. */
class Making(private val context: Context, private val video: Video, private val pool: ExecutorService, private val tell: (String) -> Unit) {
    private val id = video.id
    private val pieces = splitVideo(video.seconds)
    private val stopped = AtomicBoolean(false)
    private fun file(piece: Pair<Int, Int>) = Library.pieceFile(context, id, piece.first)

    /** A video keeps the context it started with. Otherwise a new word would not fit its finished parts. */
    private val words = Library.contextFile(context, id).let { file ->
        if (!file.exists()) Library.write(file, contextFor(Library.pack))
        file.readText()
    }

    /** Returns when the video is finished, paused or stopped. */
    fun run() {
        join()
        show("working", "")
        if (video.titleTo.isEmpty()) runCatching { // a title never stops the real work
            val title = JSONArray(Gemini.ask(context, TITLES_MODEL, titleRequest(video.title, Library.target, words), main = false)).getString(0)
            Library.change(context, id) { it.copy(titleTo = title.trim().take(200)) }
        }
        val todo = pieces.filter { !file(it).exists() }
        val jobs = ExecutorCompletionService<Boolean>(pool)
        todo.forEachIndexed { number, piece ->
            jobs.submit {
                if (number < 4) Thread.sleep(number * MakerService.gap) // if Google is busy, only the first part finds out
                stopped.get() || make(piece)
            }
        }
        var why = ""
        try {
            repeat(todo.size) {
                try {
                    jobs.take().get()
                } catch (error: ExecutionException) {
                    stopped.set(true) // start nothing new, but let running parts finish, because their requests are spent
                    if (why.isEmpty()) why = error.cause.let { if (it is Problem || it is Refused) it.message.orEmpty() else "Something unexpected went wrong." }
                }
                join()
                show("working", "")
            }
        } catch (_: InterruptedException) {
            pool.shutdownNow()
            return show("paused", "Stopped. Finished parts are saved.")
        }
        if (why.isNotEmpty()) return show("paused", why)
        val failed = pieces.filter { !file(it).exists() }
        when (failed.size) {
            0 -> show("ready", madeBy())
            else -> show(if (failed.size < pieces.size) "incomplete" else "failed", "These parts did not work: ${failed.joinToString { "${clock(it.first)} to ${clock(it.second)}" }}")
        }
    }

    /** One part. False when Gemini gave an odd answer, which costs only this part. */
    private fun make(piece: Pair<Int, Int>): Boolean {
        val (from, to) = askedPart(piece, video.seconds)
        return try {
            val (text, model) = askPatiently(subsRequest(id, from, to, promptFor(from, to, Library.target, words)))
            val rows = JSONArray(readPiece(text, piece, video.seconds).map {
                JSONObject().put("start", it.start).put("end", it.end).put("text", it.text).put("source", it.source).put("from", it.from)
            })
            Library.write(file(piece), JSONObject().put("model", model).put("lines", rows).toString())
            true
        } catch (_: JSONException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    /** Asks the best model that has room. When none has, it waits and tries again a few times. Returns the answer and the model. */
    private fun askPatiently(body: JSONObject): Pair<String, String> {
        for (seconds in MakerService.waits + null) {
            val tried = mutableSetOf<String>()
            var problem = Refused("Google is too busy right now.", later = true)
            while (true) {
                val model = Models.next(context, tried) ?: break
                tried += model
                try {
                    return Gemini.ask(context, model, body) to model
                } catch (refused: Refused) {
                    if (!refused.other || stopped.get()) throw refused
                    if (refused.later) problem = refused
                }
            }
            if (Models.allUsedUp(context)) throw Refused(Gemini.noneLeft(), later = false)
            if (seconds == null) throw problem
            tell("${problem.message} Trying again in ${seconds / 60 + 1} min")
            Thread.sleep(seconds * 1000L)
            if (stopped.get()) throw problem
        }
        error("not reached")
    }

    private fun read(piece: Pair<Int, Int>) = JSONObject(file(piece).readText())

    @Synchronized private fun join() {
        val done = pieces.filter { file(it).exists() }.associate { piece ->
            val rows = read(piece).getJSONArray("lines")
            piece.first to (0 until rows.length()).map { rows.getJSONObject(it) }
                .map { RawLine(it.getDouble("start"), it.getDouble("end"), it.getString("text"), it.getString("source"), it.getString("from")) }
        }
        if (done.isNotEmpty()) Library.saveLines(context, id, joinPieces(done))
    }

    private fun show(status: String, message: String) {
        val count = pieces.count { file(it).exists() }
        Library.change(context, id) {
            it.copy(status = status, message = message, done = count, total = pieces.size, readyUntil = pieces.takeWhile { piece -> file(piece).exists() }.lastOrNull()?.second ?: 0,
                made = if (status == "ready") System.currentTimeMillis() / 1000 else it.made)
        }
        tell(if (count > 0) "$count of ${pieces.size} parts done" else "Gemini is watching the video")
    }

    /** You should know when the lighter model did it, because its subs can be worse. */
    private fun madeBy(): String = when (pieces.count { "lite" in read(it).optString("model") }) {
        0 -> ""
        pieces.size -> "Made with the lighter Gemini model."
        else -> "Made partly with the lighter Gemini model."
    }
}

/** Keeps the work going while you use other apps. Android shows a notification for as long as it runs. */
class MakerService : Service() {
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var working: Thread? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            stopWork()
            return START_NOT_STICKY
        }
        startForeground(NOTICE, notice("Getting ready"), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        worker.execute {
            working = Thread.currentThread()
            val awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "glosscue:making")
            awake.acquire(3 * 3_600_000L)
            try {
                while (true) {
                    val video = Library.videos.lastOrNull { it.status == "waiting" } ?: break
                    val pool = Executors.newFixedThreadPool(4) // more would pass the free limit for one minute
                    News.tell(this, show = false) // from here on, only what happens to this video is news
                    Making(this, video, pool, ::tell).run()
                    pool.shutdown()
                    News.tell(this)
                }
            } finally {
                working = null
                awake.release()
                handler.post { stopSelf(startId) } // does nothing if you added another video in the meantime
            }
        }
        return START_NOT_STICKY
    }

    private fun stopWork() {
        Library.videos.filter { it.status == "waiting" }.forEach { waiting -> Library.change(this, waiting.id) { it.copy(status = "paused", message = "Stopped.") } }
        working?.interrupt()
    }

    /** Android allows this kind of work for 6 hours a day. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopWork()
        News.notify(this, 2, "Making subs stopped", "Android allows this for 6 hours a day. Finished parts are saved, so you can go on tomorrow.", Intent(this, MainActivity::class.java))
        stopSelf()
    }

    private fun tell(words: String) = getSystemService(NotificationManager::class.java).notify(NOTICE, notice(words))

    private fun notice(words: String): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Making subs", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, MakerService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.logo_small).setContentTitle("Making subs").setContentText(words)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).addAction(Notification.Action.Builder(null, "Stop", stop).build()).build()
    }

    companion object {
        private const val STOP = "stop"
        private const val CHANNEL = "making"
        private const val NOTICE = 7
        @Volatile var gap = 6000L // milliseconds between the first parts
        @Volatile var waits = listOf(65, 130, 260) // seconds. Over a minute, because of the limit for one minute

        /** Only works while Glosscue is on the screen, because Android wants you to know about it. */
        fun start(context: Context, video: Video) {
            if (video.seconds !in 1 until 12 * 3600) throw Problem("I can't use this video. It may be live, private or deleted.")
            Library.add(context, video.copy(status = "waiting", message = ""))
            context.startForegroundService(Intent(context, MakerService::class.java))
        }
    }
}
