package io.github.razinhan.hintmark

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.concurrent.thread

/** Records the app for the demo video. The subs are Gemini's real answer for this cartoon, saved in docs/demo and played back.
 *  It only runs when somebody asks for it: GitHub, Actions, Android, Run workflow, DemoTest. */
@RunWith(AndroidJUnit4::class)
class DemoTest : Phone() {
    private val asked get() = "DemoTest" in InstrumentationRegistry.getArguments().getString("class").orEmpty()
    private val video get() = "${context.packageName}.test"

    @Before fun before() {
        assumeTrue(asked)
        start()
        shell("settings put secure immersive_mode_confirmations confirmed") // else Android explains full screen first
    }
    @After fun after() { if (asked) end() }

    private fun watch(from: Int, percent: Int = 100) = shell("am start -n $video/io.github.razinhan.hintmark.DemoVideo -f 0x20000000 --ei from $from --ei percent $percent")

    private fun record(name: String, size: String, what: () -> Unit) {
        val camera = thread { shell("screenrecord --time-limit 170 --bit-rate 4000000 --size $size /data/local/tmp/$name.mp4") }
        Thread.sleep(1500)
        what()
        shell("pkill -INT screenrecord")
        camera.join(10_000)
        Thread.sleep(1500)
    }

    private fun words() = Library.changePack(context) { it.copy(name = "Three disasters", about = "A cook who burns everything, a camping leader who can't put up a tent, and a captain who only catches boots.",
        names = listOf(Word("Chef Quemado", "Chef Burnt"), Word("Tía Cucharón", "Auntie Ladle"), Word("허당 대장", "Captain Clumsy"), Word("長靴さん", "Mr. Boot"))) }

    private fun pretendGoogle() {
        Net.fake = { url, body ->
            when {
                "oembed" in url -> 200 to """{"title":"대충 캠핑 1화","author_name":"Three disasters"}"""
                body == null -> 200 to "{}"
                "start_offset" !in body -> answer("""["Casual Camping, episode 1"]""")
                else -> { Thread.sleep(2500); answer(LINES.toString()) }
            }
        }
    }

    /** The pictures of docs/guide.md, from the first start to the first subs. */
    @Test(timeout = 300_000) fun guide() {
        GeminiKey.forget(context)
        val service = "${context.packageName}/${SubsService::class.java.name}"
        shell("cmd notification disallow_listener $service")
        shell("appops set ${context.packageName} SYSTEM_ALERT_WINDOW deny")
        pretendGoogle()
        fun shot(name: String) { phone.waitForIdle(); Thread.sleep(1500); picture("guide-$name") }
        open()
        appears("Add your free Gemini key", 20)
        shot("setup")
        tap("Add the key")
        type(0, "a-key-from-google")
        begins("I am 18 or older").click()
        shot("key")
        phone.pressBack()
        gone("Your Gemini key")
        phone.findObjects(androidx.test.uiautomator.By.text("Allow"))[0].click()
        shot("position")
        phone.pressBack()
        appears("Add your free Gemini key")
        phone.findObjects(androidx.test.uiautomator.By.text("Allow"))[1].click()
        shot("overlay")
        GeminiKey.save(context, "test")
        shell("appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow")
        shell("cmd notification allow_listener $service")

        SubsService.watchedApp = video
        android.service.notification.NotificationListenerService.requestRebind(listener(context))
        words()
        watch(2600)
        find(androidx.test.uiautomator.By.text("Share"), 30)
        until(20, "the length") { Watched.find("대충 캠핑 1화") != null }
        shot("share")
        tap("Share")
        begins("Needs about 1 Gemini request")
        shot("make")
        tap("Make subs")
        until(20, "ready") { Library.videos.firstOrNull()?.status == "ready" }
        watch(6000, SLOW)
        begins("Captain Clumsy", 20)
        shot("subs")
        open()
        appears("Casual Camping, episode 1")
        shot("videos")
        tab("Context")
        shot("context")
        tab("Live")
        shot("live")
    }

    @Test(timeout = 600_000) fun film() {
        SubsService.watchedApp = video
        android.service.notification.NotificationListenerService.requestRebind(listener(context))
        words()
        pretendGoogle()
        watch(2600)
        find(androidx.test.uiautomator.By.text("Share"), 30)
        until(20, "the length") { Watched.find("대충 캠핑 1화") != null }
        record("demo-make", "720x1600") {
            watch(2600)
            Thread.sleep(2500)
            tap("Share")
            begins("Needs about 1 Gemini request")
            Thread.sleep(1500)
            tap("Make subs")
            until(20, "ready") { Library.videos.firstOrNull()?.status == "ready" }
        }
        watch(2300, SLOW)
        record("demo-tall", "720x1600") {
            watch(2300, SLOW)
            Thread.sleep(9500L * 100 / SLOW)
        }
        open()
        appears("Casual Camping, episode 1")
        record("demo-app", "720x1600") {
            Thread.sleep(1500)
            tab("Context")
            Thread.sleep(2500)
        }
        shell("wm user-rotation lock 1")
        watch(14_000, SLOW)
        Thread.sleep(4000)
        record("demo-wide", "1600x720") {
            watch(13_900, SLOW)
            Thread.sleep(8500L * 100 / SLOW)
        }
        shell("wm user-rotation lock 0")
    }

    private companion object { const val SLOW = 20 } // percent

    private val LINES get() = JSONArray(listOf(
        row("00:00.0", "00:01.0", "screen", "line 0 aaaaaaaaa", "Casual Camping Episode 1"),
        row("00:02.0", "00:03.0", "speech", "line 1 bbbbbbbbb", "Alright, putting up the tent takes just 5 minutes."),
        row("00:04.0", "00:05.0", "screen", "line 2 ccccccccc", "Bursting with confidence!"),
        row("00:05.5", "00:07.5", "speech", "line 3 ddddddddd", "Captain Clumsy, you're holding the manual upside down, you know?"),
        row("00:08.5", "00:10.0", "speech", "line 4 eeeeeeeee", "This is how you read it. Trust me."),
        row("00:11.0", "00:12.0", "screen", "line 5 fffffffff", "3 hours later"),
        row("00:14.0", "00:15.0", "speech", "line 6 ggggggggg", "Why is the tent lying down?"),
        row("00:16.0", "00:17.0", "screen", "line 7 hhhhhhhhh", "\"The tent is tired too\""),
        row("00:19.0", "00:21.0", "speech", "line 8 iiiiiiiii", "Then today, the sky is our blanket."),
        row("00:22.5", "00:24.0", "screen", "line 9 jjjjjjjjj", "Today's accommodation: 5 stars")))
}
