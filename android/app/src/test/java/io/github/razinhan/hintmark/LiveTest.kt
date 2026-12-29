package io.github.razinhan.hintmark

import io.github.razinhan.hintmark.languages.Korean
import io.github.razinhan.hintmark.languages.TARGETS
import java.util.Collections
import java.util.concurrent.TimeUnit
import okhttp3.Response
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A pretend Google answers the way the real one does. */
class LiveTest {
    private val google = MockWebServer()
    private val setups = Collections.synchronizedList(mutableListOf<JSONObject>())
    private val asked = Collections.synchronizedList(mutableListOf<Pair<String, String>>())
    private val news = Collections.synchronizedList(mutableListOf<String>())
    @Volatile private var answer: (model: String, said: String) -> MockResponse = { _, said -> english("[$said]") }
    @Volatile private var talk: (WebSocket, Int) -> Unit = { _, _ -> } // gets the number of the sound piece
    @Volatile private var greet: (WebSocket, JSONObject) -> Boolean = { _, _ -> true }
    private lateinit var live: Live

    private fun english(text: String) = MockResponse().setBody(JSONObject().put("candidates", JSONArray().put(JSONObject().put("content",
        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "hm").put("thought", true)).put(JSONObject().put("text", text)))))).toString())
    private fun WebSocket.soon(text: String) = send("""{"serverContent":{"interimInputTranscription":{"text":"$text"}}}""")
    private fun WebSocket.sure(text: String) {
        send("""{"serverContent":{"inputTranscription":{"text":"$text"}}}""")
        send("""{"serverContent":{"generationComplete":true}}""")
        send("""{"voiceActivity":{"voiceActivityType":"ACTIVITY_END"}}""")
    }

    @Before fun setUp() {
        Translator.reset()
        google.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path!!.startsWith("/live")) return MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                    private var pieces = 0
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val message = JSONObject(text)
                        message.optJSONObject("setup")?.let {
                            setups += it
                            if (greet(webSocket, it)) webSocket.send("""{"setupComplete":{}}""")
                        }
                        if (message.optJSONObject("realtimeInput")?.has("audio") == true) talk(webSocket, ++pieces)
                    }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {}
                })
                val model = request.path!!.substringAfterLast('/').substringBefore(':')
                val question = JSONObject(request.body.readUtf8()).getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text")
                val said = question.substringAfterLast('\n')
                if ("still talking" in question) return english("so far")
                asked += model to said
                return answer(model, said)
            }
        }
        google.start()
        Live.sockets = google.url("/live").toString()
        Live.texts = google.url("/models").toString()
        val pack = Pack(names = listOf(Word("태오", "Teo")), words = listOf(Word("불맛", "smoky")))
        live = Live("k", pack, Korean, TARGETS.first(), object : LiveNews {
            override fun state(state: Live.State, problem: String) { news += "$state $problem".trim() }
            override fun draft(text: String, steady: Boolean) { news += "draft $text" }
            override fun line(text: String) { news += "line $text" }
        })
    }

    @After fun tearDown() {
        live.stop()
        runCatching { google.shutdown() }
        Live.turn = 510_000
    }

    /** Talks until the news is there. */
    private fun until(seconds: Int = 12, done: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds.toLong())
        while (!done()) {
            assertTrue("too late: $news", System.nanoTime() < end)
            live.hear(ShortArray(2048) { 900 }, 2048)
            Thread.sleep(40)
        }
    }
    private val lines get() = synchronized(news) { news.filter { it.startsWith("line ") }.map { it.drop(5) } }

    @Test fun silencesAreFound() {
        val silence = Silence()
        val loud = ShortArray(2048) { if (it % 2 == 0) 5000 else -5000 }
        val still = ShortArray(2048)
        repeat(20) { assertEquals(false, silence.ends(loud, 2048)) }
        assertEquals(listOf(false, false, true, false), List(4) { silence.ends(still, 2048) })
    }

    @Test fun phrasesAreTranslatedInOrder() {
        talk = { google, n ->
            when (n) {
                3 -> google.soon("태오 형이 김치찌개를 다 먹었는데")
                25 -> google.sure("태오 형이 김치찌개를 다 먹었어요.")
                26 -> google.soon(" 손님")
                60 -> google.sure(" 손님 잘 지냈어요?")
            }
        }
        live.start()
        until { lines.size == 2 }
        assertEquals(listOf("[태오 형이 김치찌개를 다 먹었어요.]", "[손님 잘 지냈어요?]"), lines)
        val input = setups[0].getJSONObject("inputAudioTranscription")
        assertEquals("[\"태오\",\"불맛\"]", input.getJSONArray("customVocabulary").toString())
        assertTrue("draft so far" in news)
    }

    @Test fun aPauseDoesNotCutTheSentence() {
        talk = { google, n ->
            when (n) {
                3 -> google.sure("저는 항상.")
                20 -> google.sure("마지막에 소금으로 간을 봐요.")
                25 -> google.sure("그래서 이번에는")
            }
        }
        live.start()
        until { lines.size == 2 }
        assertEquals(listOf("[저는 항상 마지막에 소금으로 간을 봐요.]", "so far"), lines) // nothing more came, so what was shown stays
    }

    @Test fun nothingIsLostWhenGoogleIsBusy() {
        var refused = 0
        answer = { model, said ->
            if (refused < 4) { refused++; MockResponse().setResponseCode(503).setBody("""{"error":{"message":"overloaded"}}""") }
            else if (model == "gemini-3.5-flash-lite") english("*   *Step 1: Identify the target") else english("*tap tap* [$said]")
        }
        talk = { google, n -> if (n == 2) google.sure("첫 번째 문장이에요.") else if (n == 30) google.sure("두 번째 문장이에요.") }
        live.start()
        until(20) { lines.joinToString().contains("두 번째") }
        assertTrue(lines.toString(), lines.joinToString().contains("첫 번째 문장이에요."))
        assertTrue(lines.toString(), lines.none { "Step" in it } && lines.any { it.startsWith("tap tap [") })
    }

    @Test fun slowModelGetsHelp() {
        answer = { model, said -> english("$model [$said]").apply { if (model == "gemini-3.5-flash-lite") setHeadersDelay(9, TimeUnit.SECONDS) } }
        talk = { google, n -> if (n == 2) google.sure("첫 번째 문장이에요.") }
        live.start()
        until(5) { lines.isNotEmpty() }
        assertEquals("gemini-3.1-flash-lite [첫 번째 문장이에요.]", lines[0])
    }

    @Test fun connectionsAreReplaced() {
        Live.turn = 1500
        greet = { google, setup ->
            if (setup.getString("model").endsWith("transcribe-live-1")) { google.close(1008, "models/x is not found for API version v1beta"); false } else true
        }
        talk = { google, n -> if (setups.size == 3 && n == 3) google.close(1011, "internal") else if (setups.size > 4 && n == 5) google.sure("다시 왔어요 여러분.") }
        live.start()
        until(15) { lines.isNotEmpty() }
        assertEquals("models/gemini-3.5-transcribe-live", setups[1].getString("model"))
        assertTrue(news.toString(), "Again" in news)
    }

    @Test fun usedUpGoesOnTheSimplerWay() {
        answer = { _, _ -> MockResponse().setResponseCode(429).setBody("""{"error":{"message":"quota","details":[{"quotaId":"GenerateRequestsPerDayPerProject"}]}}""") }
        talk = { google, n ->
            if (setups.last().has("outputAudioTranscription")) {
                if (n == 2) google.send("""{"serverContent":{"inputTranscription":{"text":"안녕"},"outputTranscription":{"text":"Hello every"}}}""")
                if (n == 4) google.send("""{"serverContent":{"outputTranscription":{"text":"one. Today "}}}""")
            } else if (n == 2) google.sure("첫 번째 문장이에요.")
        }
        live.start()
        until { lines.isNotEmpty() }
        assertEquals("Hello everyone.", lines[0])
    }

    @Test fun wrongKeyIsSaidPlainly() {
        greet = { google, _ -> google.close(1007, "API key not valid. Please pass a valid API key."); false }
        live.start()
        until { news.any { it.startsWith("Off") } }
        assertTrue("Off Google did not accept your Gemini key. Add it again in Settings." in news)
    }
}
