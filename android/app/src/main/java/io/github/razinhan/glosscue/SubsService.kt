package io.github.razinhan.glosscue

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Follows the YouTube app and shows our subs on top of it. It only works while a video plays, to save battery. */
class SubsService : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private val sessions by lazy { getSystemService(MediaSessionManager::class.java) }
    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }
    private var overlay: Overlay? = null
    private var youtube: MediaController? = null
    private var playing = Playing("", 0)
    private var video: Video? = null
    private var lastPlaying = 0L

    private data class Playing(val title: String, val length: Long)

    // ---------- starting and ending ----------
    override fun onListenerConnected() {
        end()
        overlay = Overlay(this, onHide = { Library.hidden = true }, onFix = ::fix)
        val me = ComponentName(this, SubsService::class.java)
        sessions.addOnActiveSessionsChangedListener(sessionsChanged, me, handler)
        follow(sessions.getActiveSessions(me))
        registerReceiver(awake, IntentFilter(Intent.ACTION_USER_PRESENT)) // only Android can send this
        listening = true
        lookForNews()
    }

    override fun onListenerDisconnected() = end()

    override fun onDestroy() {
        end()
        super.onDestroy()
    }

    private fun end() {
        if (listening) unregisterReceiver(awake)
        listening = false
        sessions.removeOnActiveSessionsChangedListener(sessionsChanged)
        follow(emptyList())
        overlay?.close()
        overlay = null
    }

    // ---------- looking for news ----------
    // Android keeps this service alive, so it notices new videos much sooner than a planned job.
    private var listening = false
    private val looking = AtomicBoolean()
    private val awake = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = lookForNews()
    }

    private fun lookForNews() {
        if (looking.compareAndSet(false, true)) thread { try { News.look(this) } finally { looking.set(false) } }
    }

    // ---------- listening to YouTube ----------
    private val news = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            wake()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            remember(metadata)
            wake()
        }

        override fun onSessionDestroyed() = follow(emptyList())
    }

    private fun follow(active: List<MediaController>) {
        val found = active.firstOrNull { it.packageName == watchedApp }
        if (found != null && found.sessionToken == youtube?.sessionToken) return
        youtube?.unregisterCallback(news)
        youtube = found
        playing = Playing("", 0) // so the next video counts as newly opened
        found?.registerCallback(news, handler)
        remember(found?.metadata)
        wake()
    }

    private fun remember(data: MediaMetadata?) = Watched.add(
        data?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(), data?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0)

    // ---------- showing the subs ----------
    private val tick = Runnable { wake() }

    private fun wake() {
        handler.removeCallbacks(tick)
        if (step()) handler.postDelayed(tick, 100) else overlay?.show(null, null)
    }

    /** Returns false when there is nothing to show until YouTube reports something new. */
    private fun step(): Boolean {
        val overlay = overlay ?: return false
        val state = youtube?.playbackState ?: return false
        val now = SystemClock.elapsedRealtime()
        if (isPlaying(state)) lastPlaying = now
        if (now - lastPlaying > 10_000) return false // a long pause: you may have left YouTube

        recognise(now)
        val video = video
        if (video == null || Library.hidden || Library.appOpen || LiveService.on) { // live subs take the place of finished ones
            overlay.show(null, null)
        } else {
            val time = (place(state, now) - overlay.shift) / 1000.0
            val lines = Library.linesOf(video)
            overlay.show(lineAt(lines, true, time), lineAt(lines, false, time))
        }
        return true
    }

    /** Pause the video and open the small window where you can correct the line. */
    private fun fix(line: SubLine) {
        FixActivity.video = video?.id ?: return
        FixActivity.line = line
        val player = youtube?.transportControls
        player?.pause()
        FixActivity.afterwards = { player?.play() }
        startActivity(Intent(this, FixActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun recognise(now: Long) {
        val data = youtube?.metadata
        val current = Playing(data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "",
            data?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0)
        val isNew = current != playing
        playing = current
        if (isNew) Library.hidden = false
        video = findVideo(Library.videos, current.title, current.length, Library.tapped)
    }

    private fun isPlaying(state: PlaybackState) = state.state == PlaybackState.STATE_PLAYING

    private fun place(state: PlaybackState, now: Long) =
        positionNow(state.position, state.lastPositionUpdateTime, now, state.playbackSpeed, isPlaying(state))

    companion object {
        const val YOUTUBE = "com.google.android.youtube"
        @Volatile var watchedApp = YOUTUBE // the automated tests play the part of YouTube
    }
}
