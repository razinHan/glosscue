package io.github.razinhan.glosscue

import android.app.NotificationManager
import android.content.Intent
import android.media.session.PlaybackState
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class PhoneTest : Phone() {
    private val lines = listOf(SubLine(20.0, 100.0, "Printed line", true, "인쇄"), SubLine(20.0, 100.0, "Spoken line", false, "말한 줄"), SubLine(200.0, 300.0, "After skipping", false))

    @Before fun before() = start()
    @After fun after() = end()

    private fun twoVideos() {
        put(Video("aaaaaaaaaaa", "Soup", 1747), lines)
        put(Video("bbbbbbbbbbb", "Second 비디오🎁", 900), listOf(SubLine(0.0, 900.0, "Second video line", false)))
        length(1_747_000, "Soup")
        play(21_000)
        phone.pressHome()
        appears("Spoken line")
    }

    @Test fun subsFollowTheVideo() {
        twoVideos()
        appears("Printed line")
        picture("video-tall")
        play(210_000) // skip forward
        appears("After skipping")
        assertNull(phone.findObject(By.text("Spoken line")))
        length(15_000, "Soup") // an ad starts
        gone("After skipping")
        length(1_747_000, "Soup")
        play(21_000)

        val before = appears("Spoken line").visibleBounds
        phone.drag(before.centerX(), before.centerY(), before.centerX(), before.centerY() + 400, 20)
        phone.waitForIdle()
        assertTrue("dragging should move the line", appears("Spoken line").visibleBounds.top > before.top + 200)
        tap("Spoken line")
        tap("Later")
        appears("+0.25 s")
        picture("video-controls")
        tap("Fix this line")
        appears("말한 줄")
        picture("video-fix")
        type(0, "Corrected line")
        tap("Save")
        play(22_000)
        appears("Corrected line")
        assertEquals("Corrected line", Library.pack.waiting.single().new)
        tap("Corrected line")
        tap("Hide subs")
        gone("Corrected line")
    }

    @Test fun anotherVideoHasOtherSubs() {
        twoVideos()
        length(900_000, "Second 비디오") // opened inside YouTube, not from our app
        appears("Second video line")
        length(900_000, "Somebody else's video")
        gone("Second video line")
        Library.tapped = "bbbbbbbbbbb" // the same video under a translated title
        appears("Second video line")
        length(1_747_000, "Soup")
        play(25_000)
        appears("Spoken line")
        play(26_000, PlaybackState.STATE_PAUSED)
        Thread.sleep(3000)
        appears("Spoken line")
        gone("Spoken line", 20) // after a long pause you may have left YouTube
    }

    /** The whole way: add a key, share a video, and see the subs that this phone made. */
    @Test(timeout = 240_000) fun fromTheKeyToTheSubs() {
        GeminiKey.forget(context)
        var full = false
        val asked = Collections.synchronizedList(mutableListOf<String>())
        Net.fake = { url, body ->
            when {
                "oembed" in url -> 200 to """{"title":"전화 테스트","author_name":"Kitchen"}"""
                body == null -> (if (url.endsWith("gemini-3.8-flash")) 200 else 404) to "{}"
                "start_offset" !in body -> answer("""["Phone test"]""")
                "\"start_offset\":\"0s\"" in body -> { asked += "first"; answer(JSONArray().put(row("00:20.0", "01:30.0", "speech", "안녕", "Made on the phone")).toString()) }
                full -> answer("[]")
                else -> { asked += "second"; Thread.sleep(1500); 429 to """{"error":{"details":[{"violations":[{"quotaId":"GenerateRequestsPerDayPerProjectPerModel-FreeTier","quotaValue":"20"}]}]}}""" }
            }
        }
        open()
        appears("Add your free Gemini key")
        picture("setup")
        tap("Add the key")
        appears("Get a free key from Google")
        type(0, "test-key")
        begins("I am 18 or older").click()
        picture("setup-key")
        tap("Save")
        appears("Add a link")
        assertTrue("the key may not be saved as plain text", settings(context).all.values.none { "test-key" in it.toString() })

        share("https://youtu.be/phonetest01")
        begins("I still need the length") // it was not open in YouTube yet
        picture("confirm-length")
        length(700_000, "전화 테스트")
        until(10, "the length") { Watched.find("전화 테스트") != null }
        tap("Look again")
        begins("Needs about 2 Gemini requests. Used today: 0 of about 20.")
        picture("confirm")
        tap("Make subs")
        appears("Phone test", 20)
        begins("You used all free requests of today", 30)
        appears("Ready up to 6:00")
        picture("videos-paused")
        play(30_000) // the finished part can be watched already
        Thread.sleep(1500)
        assertNull("nothing floats over Glosscue itself", phone.findObject(By.text("Made on the phone")))
        phone.pressHome()
        appears("Made on the phone")
        open()
        val notices = context.getSystemService(NotificationManager::class.java)
        fun told(title: String) = notices.activeNotifications.any { it.notification.extras.getString("android.title") == title }
        until(10, "the news") { told("Making subs stopped") }

        full = true
        Models.reset()
        settings(context).edit().remove("count limit").commit()
        tap("Try now")
        until(30, "ready") { Library.videos.first().status == "ready" }
        assertEquals("the finished part may not be asked again", 1, asked.count { it == "first" })
        until(10, "the news") { told("Subs are ready") }
        find(By.desc("More for Phone test")).click()
        tap("Remove video")
        appears("Remove this video?")
        tap("Remove")
        gone("Phone test")
        assertTrue(!java.io.File(context.filesDir, "videos/phonetest01").exists())
    }

    /** The best model is often busy, and Google counts that. So it is asked once, and another one does the work. */
    @Test fun anotherModelHelps() {
        Models.pause = 60_000
        MakerService.gap = 2500
        val asked = Collections.synchronizedList(mutableListOf<String>())
        Net.fake = { url, body ->
            val model = url.substringAfterLast("/").substringBefore(":")
            if (body != null && "start_offset" in body) asked += model
            if ("lite" !in model) 503 to "" else answer(JSONArray().put(row("00:20.0", "00:30.0", "speech", "안녕", "Hello")).toString())
        }
        open()
        appears("Add a link")
        MakerService.start(context, Video("helpvideo01", "Help video", 1000)) // three parts
        until(40, "ready") { Library.videos.first().status == "ready" }
        assertEquals("Made with the lighter Gemini model.", Library.videos.first().message)
        assertEquals(asked.toString(), listOf(1, 1, 3), listOf("3.8", "3.6", "lite").map { part -> asked.count { part in it } })
    }

    /** A tone plays the part of the live, and a pretend Google hears words in it. */
    @Test(timeout = 180_000) fun liveSubsFloatOverTheApp() {
        shell("pm grant ${context.packageName} android.permission.RECORD_AUDIO")
        context.getSystemService(android.media.AudioManager::class.java).setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 8, 0)
        Translator.reset()
        val heard = AtomicInteger()
        val google = MockWebServer()
        google.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path!!.startsWith("/live")) return MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                    private var pieces = 0
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val message = JSONObject(text)
                        if (message.has("setup")) webSocket.send("""{"setupComplete":{}}""")
                        val sound = message.optJSONObject("realtimeInput")?.optJSONObject("audio")?.getString("data") ?: return
                        if (android.util.Base64.decode(sound, 0).none { it.toInt() != 0 }) return
                        heard.incrementAndGet()
                        when (++pieces) {
                            8 -> webSocket.send("""{"serverContent":{"inputTranscription":{"text":"안녕하세요 여러분."}}}""")
                            16 -> webSocket.send("""{"serverContent":{"interimInputTranscription":{"text":"오늘은 형이 김치찌개를 다 먹었는데"}}}""")
                        }
                    }
                })
                val words = if ("still talking" in request.body.readUtf8()) "Today he ate the whole stew" else "Hello everyone."
                return MockResponse().setBody("""{"candidates":[{"content":{"parts":[{"text":"$words"}]}}]}""")
            }
        }
        google.start()
        Live.sockets = "ws://localhost:${google.port}/live"
        Live.texts = "http://localhost:${google.port}/models"
        val player = android.media.AudioTrack.Builder()
            .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(android.media.AudioFormat.Builder().setSampleRate(48000).setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(android.media.AudioTrack.MODE_STATIC).setBufferSizeInBytes(96000).build()
        player.write(ShortArray(48000) { (9000 * kotlin.math.sin(it * 2 * Math.PI * 440 / 48000)).toInt().toShort() }, 0, 48000)
        player.setLoopPoints(0, 48000, -1)
        try {
            open()
            tab("Live")
            appears("Another app")
            tap("Korean")
            appears("Japanese (beta)")
            picture("live-language")
            phone.pressBack()
            picture("live-page")
            tap("Choose an app")
            appears("Where is the live?")
            find(By.text(java.util.regex.Pattern.compile("Calendar|Camera|Chrome|Clock|Contacts|Files")), 15)
            picture("live-apps")
            phone.pressBack()
            phone.pressHome()

            context.startActivity(Intent(context, LiveActivity::class.java).putExtra(LiveActivity.APP, "com.google.android.deskclock").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            find(By.clazz("android.widget.Button").text(java.util.regex.Pattern.compile("(?i)start.*|allow|share.*")), 25).click()
            appears("Tap the Glosscue logo when the live starts.", 25)
            picture("live-hint")
            player.play()
            val logo = By.desc("Glosscue live subs")
            find(logo).click()
            val line = appears("Hello everyone.", 25)
            assertTrue("above a chat, it was ${line.visibleBounds}", line.visibleBounds.bottom in phone.displayHeight / 2..phone.displayHeight * 65 / 100)
            appears("Today he ate the whole stew", 25)
            picture("live-lines")
            find(logo).click()
            appears("Pause subs")
            picture("live-menu")
            tap("Pause subs")
            Thread.sleep(1500)
            val before = heard.get()
            Thread.sleep(1500)
            assertEquals("nothing is sent while paused", before, heard.get())
            find(logo).click()
            appears("Hello everyone.", 25)
            find(logo).click()
            tap("Close Glosscue")
            assertTrue("the logo should be gone", phone.wait(Until.gone(logo), 8000))
        } finally {
            player.release()
            LiveService.close(context)
            runCatching { google.shutdown() }
        }
    }

    @Test fun channelsWithoutASecondKey() {
        val channel = "UCaaaaaaaaaaaaaaaaaaaaaa"
        var uploads = listOf("oldvideo001")
        var away = false
        Net.fake = { url, _ ->
            when {
                "/feeds/" in url && away -> 404 to ""
                "/feeds/" in url -> 200 to "<feed><title>Test kitchen</title>${uploads.joinToString("") { "<entry><yt:videoId>$it</yt:videoId><title>Upload $it</title><published>${java.time.OffsetDateTime.now()}</published></entry>" }}</feed>"
                url.endsWith("/@test") -> 200 to """<html><link rel="alternate" type="application/rss+xml" title="RSS" href="https://www.youtube.com/feeds/videos.xml?channel_id=$channel">"""
                else -> 404 to ""
            }
        }
        open()
        tap("Edit")
        appears("Channels")
        type(0, "@test")
        tap("Follow")
        appears("Test kitchen", 20)
        tap("Close")
        appears("Following 1 channel")
        assertTrue("what is there already is not new", Library.videos.isEmpty())
        away = true
        tap("Refresh")
        begins("YouTube's list of new videos does not answer")
        away = false
        uploads = listOf("newvideo001", "oldvideo001")
        gone("Checking", 20)
        tap("Refresh", 20)
        appears("Upload newvideo001")
        picture("videos-new")
        assertEquals("new", Library.videos.single().status)
        tap("Skip")
        appears("You skipped it.")
    }

    @Test fun wordsPacksAndStyle() {
        put(Video("aaaaaaaaaaa", "Soup", 1747), lines)
        open()
        tab("Context")
        tap("Add a word")
        appears("Word or joke")
        type(0, "태오")
        type(1, "Teo")
        Thread.sleep(800)
        picture("context-word")
        tap("Save")
        appears("Teo")
        assertEquals(Word("태오", "Teo"), Library.pack.names.single())
        Library.changePack(context) { addPack(it, readPackFile("""{"format":"glosscue-pack","version":1,"name":"Friend","about":"Two brothers cook.","names":[["태오","Wrong"],["누나","Big sis"]],"words":[["국룰","house rule"]]}""")) }
        appears("Big sis")
        appears("Teo")
        picture("context")

        tab("Settings")
        picture("settings-day")
        scrollTo("Subtitle style").click()
        appears("Ready-made")
        picture("style")
        tap("Playful")
        until(5, "the look") { Style.now.spoken == LOOKS.first { it.name == "Playful" }.spoken }
        phone.pressBack()
        appears("Subtitle style")
        shell("cmd uimode night yes")
        Thread.sleep(1500)
        open()
        tab("Settings")
        picture("settings-night")
        tab("Videos")
        picture("videos-night")
        shell("cmd uimode night no")
        tab("Settings")
        scrollTo("Delete everything").click()
        appears("Delete everything?")
        picture("delete")
        phone.findObjects(By.text("Delete everything")).maxBy { it.visibleCenter.x }.click()
        appears("Add your free Gemini key", 15) // like on the first day
        assertTrue(Library.videos.isEmpty() && Library.pack == Pack() && !GeminiKey.exists(context) && java.io.File(context.filesDir, "videos").list().isNullOrEmpty())
    }
}
