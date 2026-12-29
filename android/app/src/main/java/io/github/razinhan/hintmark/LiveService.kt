package io.github.razinhan.hintmark

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.razinhan.hintmark.languages.spokenLanguage
import kotlin.concurrent.thread

/** An app on this phone that can show a live. */
data class OtherApp(val id: String, val name: String)

/** The apps that you can open, without Hintmark itself. */
fun otherApps(context: Context): List<OtherApp> = context.packageManager.let { apps ->
    apps.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { OtherApp(it.activityInfo.packageName, it.loadLabel(apps).toString()) }.filter { it.id != context.packageName }.distinctBy { it.id }.sortedBy { it.name.lowercase() }
}
fun appName(context: Context, id: String): String? = try {
    context.packageManager.run { getApplicationLabel(getApplicationInfo(id, 0)).toString() }
} catch (_: PackageManager.NameNotFoundException) {
    null
}

/** Asks Android for the sound of the phone. It asks every time, and no app can change that. Then the other app opens. */
class LiveActivity : ComponentActivity() {
    private val manager by lazy { getSystemService(MediaProjectionManager::class.java) }
    private val app get() = intent.getStringExtra(APP) ?: SubsService.YOUTUBE
    private val sound = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { answer ->
        val data = answer.data
        if (answer.resultCode == Activity.RESULT_OK && data != null) {
            startForegroundService(Intent(this, LiveService::class.java).putExtra(LiveService.ANSWER, data).putExtra(APP, app))
            openApp()
        }
        finish()
    }
    private val recording = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) ask() else finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return // turned while Android asks
        if (LiveService.app.isNotEmpty() && LiveService.app == app) { // it floats already, so Android need not ask again
            openApp()
            finish()
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) ask()
        else recording.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun openApp() {
        val video = intent.getStringExtra(VIDEO).orEmpty()
        (if (video.isEmpty()) packageManager.getLaunchIntentForPackage(app) else youTubeLink(video))?.let { open(it) }
    }

    // The whole screen, because Android lets you choose a single app only for the picture. The picture is never used
    private fun ask() = sound.launch(if (Build.VERSION.SDK_INT >= 34) manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        else manager.createScreenCaptureIntent())

    companion object {
        const val APP = "app"
        private const val VIDEO = "video"
        fun open(context: Context, app: String, video: String = "") =
            context.startActivity(Intent(context, LiveActivity::class.java).putExtra(APP, app).putExtra(VIDEO, video))
    }
}

/** Floats over a live. While it is on, the sound of the phone goes to Google and the subs appear. Nothing is saved. */
class LiveService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var floating: LiveOverlay? = null
    @Volatile private var live: Live? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        @Suppress("DEPRECATION") val answer = intent?.getParcelableExtra<Intent>(ANSWER)
        if (answer == null) { // the button in the notification
            stopSelf()
            return START_NOT_STICKY
        }
        end()
        problem = ""
        app = intent.getStringExtra(LiveActivity.APP).orEmpty()
        startForeground(NOTICE, notice(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        val mine = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, answer)
        projection = mine
        mine.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                if (projection !== mine) return // we ended it ourselves
                if (on) problem = "Android stopped the live subs. It does that when you lock the phone. Start them again here."
                stopSelf()
            }
        }, handler)
        floating = LiveOverlay(this, app, onStart = ::begin, onPause = ::pause, onClose = ::stopSelf)
        floating?.say("Tap the Hintmark logo when the live starts.", 9000)
        listen(mine)
        return START_NOT_STICKY
    }

    // ---------- on and off ----------
    private fun begin() {
        if (live != null) return
        val key = try { GeminiKey.read(this) } catch (missing: Problem) {
            floating?.say(missing.message.orEmpty(), 6000)
            return
        }
        var mine: Live? = null
        fun show(what: () -> Unit) = handler.post { if (live === mine) what() } // not from a live that has ended
        mine = Live(key, Library.pack, spokenLanguage(spoken(this)), Library.target, object : LiveNews {
            override fun state(state: Live.State, problem: String) {
                show {
                    when (state) {
                        Live.State.Starting -> floating?.say("Connecting.", 8000)
                        Live.State.On -> floating?.listening()
                        Live.State.Again -> floating?.say("The connection was lost. Trying again.", 8000)
                        Live.State.Off -> {
                            pause()
                            floating?.say(problem, 12_000)
                        }
                    }
                }
            }
            override fun draft(text: String, steady: Boolean) { show { floating?.draft(text, steady) } }
            override fun line(text: String) { show { floating?.line(text) } }
        })
        live = mine
        on = true
        floating?.turnedOn(true)
        mine.start()
    }

    private fun pause() {
        live?.stop()
        live = null
        on = false
        floating?.turnedOn(false)
    }

    // ---------- the sound ----------
    @SuppressLint("MissingPermission") // LiveActivity asked for it
    private fun listen(from: MediaProjection) {
        val what = AudioPlaybackCaptureConfiguration.Builder(from).addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME).addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build()
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
        fun open() = try {
            AudioRecord.Builder().setAudioFormat(format).setBufferSizeInBytes(RATE * 2).setAudioPlaybackCaptureConfig(what).build().also { it.startRecording() }
        } catch (_: Exception) { // Android has several kinds for this
            null
        }
        thread(name = "live sound") {
            var recorder: AudioRecord? = null
            for (time in 1..5) { // right after your yes, Android is sometimes not ready yet
                if (projection !== from) return@thread
                recorder = open()
                if (recorder != null) break
                Thread.sleep(400)
            }
            if (recorder == null) {
                handler.post { floating?.say("Android does not share the sound. Close Hintmark and start it again.", 12_000) }
                return@thread
            }
            val piece = ShortArray(PIECE)
            val silence = Silence()
            var nothing = 0 // pieces without any sound: nothing plays
            while (projection === from) {
                val count = recorder.read(piece, 0, PIECE)
                if (count <= 0) break
                nothing = if ((0 until count).any { piece[it].toInt() != 0 }) 0 else nothing + 1
                val live = live ?: continue
                if (nothing > 16) continue
                live.hear(piece, count)
                if (silence.ends(piece, count) || nothing == 16) live.pause()
            }
            recorder.stop()
            recorder.release()
        }
    }

    private fun notice(): Notification {
        val notices = getSystemService(NotificationManager::class.java)
        notices.createNotificationChannel(NotificationChannel("live", "Live subs", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val close = PendingIntent.getService(this, 2, Intent(this, LiveService::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "live").setSmallIcon(R.drawable.logo_small).setContentTitle("Live subs for ${appName(this, app) ?: "another app"}")
            .setContentText("Tap the floating logo to turn them on.").setContentIntent(open).setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Close", close).build()).build()
    }

    private fun end() {
        pause()
        val old = projection
        projection = null
        old?.stop()
        floating?.close()
        floating = null
        app = ""
    }

    override fun onDestroy() {
        end()
        super.onDestroy()
    }

    companion object {
        const val ANSWER = "answer"
        private const val RATE = 16000
        private const val PIECE = 2048 // an eighth of a second, like in the browser
        private const val NOTICE = 40

        /** The app that it floats over, or empty. */
        var app by mutableStateOf("")
            private set
        var on by mutableStateOf(false)
            private set
        var problem by mutableStateOf("")
            private set

        /** The language that people speak in lives. */
        fun spoken(context: Context) = settings(context).getString("spoken", null) ?: "ko"
        fun close(context: Context) = context.stopService(Intent(context, LiveService::class.java))
    }
}
