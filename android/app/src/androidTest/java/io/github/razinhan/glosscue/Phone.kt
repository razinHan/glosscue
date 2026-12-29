package io.github.razinhan.glosscue

import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

/** What all phone tests need: a real Android system, a pretend YouTube app and a pretend Google. */
open class Phone {
    val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    val phone: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    lateinit var session: MediaSession

    fun start() {
        phone.wakeUp()
        shell("svc power stayon true")
        shell("wm dismiss-keyguard")
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        phone.pressHome()
        Thread.sleep(800)
        shell("appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow")
        shell("cmd notification allow_listener ${context.packageName}/${SubsService::class.java.name}")
        SubsService.watchedApp = context.packageName
        Library.open(context)
        Channels.open(context)
        Channels.deleteEverything(context)
        Library.deleteEverything(context)
        Watched.forget()
        Library.tapped = null
        Library.hidden = false
        GeminiKey.save(context, "test")
        Net.fake = { _, _ -> throw java.io.IOException("offline") }
        Models.pause = 500
        MakerService.gap = 0
        MakerService.waits = listOf(1)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { session = MediaSession(context, "pretend YouTube").apply { isActive = true } }
    }

    fun end() {
        Library.tapped = null
        session.release()
    }

    fun shell(command: String): String = phone.executeShellCommand(command)
    fun picture(name: String) = shell("screencap -p /data/local/tmp/$name.png")
    fun open() = context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    fun share(link: String) = context.startActivity(Intent(context, ConfirmActivity::class.java).putExtra(Intent.EXTRA_TEXT, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun put(video: Video, lines: List<SubLine>) {
        Library.add(context, video)
        Library.saveLines(context, video.id, lines)
    }

    fun length(ms: Long, title: String) = session.setMetadata(MediaMetadata.Builder()
        .putString(MediaMetadata.METADATA_KEY_TITLE, title).putLong(MediaMetadata.METADATA_KEY_DURATION, ms).build())
    fun play(position: Long, state: Int = PlaybackState.STATE_PLAYING) = session.setPlaybackState(PlaybackState.Builder().setState(state, position, 1f).build())

    fun find(what: BySelector, seconds: Int = 10): UiObject2 {
        val found = phone.wait(Until.findObject(what), seconds * 1000L)
        if (found == null) picture("missing-${System.currentTimeMillis() % 100000}")
        assertNotNull("$what should be there", found)
        return found
    }
    fun appears(text: String, seconds: Int = 10) = find(By.text(text), seconds)
    fun begins(text: String, seconds: Int = 10) = find(By.textStartsWith(text), seconds)
    fun tap(text: String, seconds: Int = 10) = appears(text, seconds).click()
    /** The tab at the bottom, not a heading with the same word. */
    fun tab(name: String) {
        appears(name)
        phone.findObjects(By.text(name)).maxBy { it.visibleCenter.y }.click()
        phone.waitForIdle()
    }
    fun gone(text: String, seconds: Int = 10) = assertTrue("$text should be gone", phone.wait(Until.gone(By.text(text)), seconds * 1000L))
    fun type(field: Int, text: String) {
        find(By.clazz("android.widget.EditText"))
        phone.findObjects(By.clazz("android.widget.EditText"))[field].text = text
    }
    fun until(seconds: Int, what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!done()) {
            assertTrue("too late: $what", System.currentTimeMillis() < end)
            Thread.sleep(250)
        }
    }

    fun scrollTo(text: String, up: Boolean = false): UiObject2 {
        repeat(24) {
            if (Build.VERSION.SDK_INT >= 34) InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache() // Android's copy of the screen can be old
            phone.findObject(By.text(text))?.let { return it }
            val middle = phone.displayWidth / 2
            val (from, to) = if (up) 1000 to 1400 else 1500 to 1050 // small steps, or it goes past the line
            phone.swipe(middle, from, middle, to, 45)
            phone.waitForIdle()
        }
        picture("not-found")
        throw AssertionError("$text was not found by scrolling")
    }

    /** What Google answers when everything went well. */
    fun answer(text: String): Pair<Int, String> = 200 to JSONObject().put("candidates", JSONArray().put(JSONObject().put("finishReason", "STOP")
        .put("content", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))))).toString()
    fun row(start: String, end: String, source: String, original: String, translation: String): JSONObject = JSONObject().put("start", start).put("end", end)
        .put("source", source).put("original", original).put("translation", translation)
}
