package io.github.razinhan.glosscue

import io.github.razinhan.glosscue.languages.Language
import io.github.razinhan.glosscue.languages.Target
import io.github.razinhan.glosscue.languages.letters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

// Live subs, the same as app/core/live.js. The sound goes to Google in small pieces, the words come back, and every whole sentence
// is translated with your context. Nothing is saved.

private const val TURN = 510_000L // Google ends a connection after 10 minutes, so a new one takes over before that
private const val HOLD = 2200L // how long an unfinished sentence waits for its other half
private const val DRAFT_EVERY = 2500L

/** The newest first. The older one helps when Google does not offer it. */
private val HEARS = listOf("gemini-transcribe-live-1", "gemini-3.5-transcribe-live")
/** Hears and translates in one go. Simpler and less exact with names, so it is only the reserve. */
private val RESERVE = listOf("gemini-4-live-translate", "gemini-3.5-live-translate-preview")

/** What the live tells the screen. It is called on the thread of the live. */
interface LiveNews {
    fun state(state: Live.State, problem: String = "")
    /** The newest phrase while somebody still talks. steady means that its words don't change any more. */
    fun draft(text: String, steady: Boolean)
    /** A finished line. Empty when the sentence had no meaning. */
    fun line(text: String)
}

class Live(private val key: String, private val pack: Pack, private val language: Language, private val target: Target, private val news: LiveNews) {
    enum class State { Starting, On, Again, Off }

    // Everything below happens on this one thread, so nothing can get in the way of something else
    private val thread = Executors.newSingleThreadExecutor { Thread(it, "live") }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + thread)
    private val translator = Translator(key, pack, language, target, scope)
    private val phrases = Phrases(language, ::finish)
    private val sentence = Sentence(language)
    private val queue = ArrayDeque<Pair<String, Long>>()
    private val waiting = ArrayDeque<String>()
    private var socket: WebSocket? = null
    private var reserve = false
    private var older = 0
    private var tries = 0
    private var over = false
    private var working = false
    private var sentenceAt = 0L
    private var shown: String? = null // the unfinished sentence, as it is on the screen
    private var drafting = false
    private var drafted = 0L
    private var lastDraft = ""
    private var round = 0
    private var sentAt = now()
    private var next: Job? = null
    private var missing: Job? = null
    private var quiet: Job? = null
    private var fast = ""

    private fun now() = System.nanoTime() / 1_000_000

    fun start() {
        news.state(State.Starting)
        scope.launch { open() }
        scope.launch {
            // Google ends a connection that is quiet for two minutes, for example while you paused
            while (true) {
                delay(10_000)
                if (now() - sentAt > 50_000) send(Base64.getEncoder().encodeToString(ByteArray(3200)))
            }
        }
    }

    fun stop() {
        scope.launch {
            over = true
            socket?.close(1000, null)
            scope.cancel()
            thread.close()
        }
    }

    /** One piece of sound: 16 kHz, one channel. */
    fun hear(piece: ShortArray, count: Int) {
        val bytes = ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until count) bytes.putShort(piece[i])
        val sound = Base64.getEncoder().encodeToString(bytes.array())
        scope.launch { send(sound) }
    }

    /** A short silence, or the video was paused. Google then sends the final text at once. */
    fun pause() {
        scope.launch { socket?.send("""{"realtimeInput":{"audioStreamEnd":true}}""") }
    }

    private fun setup(): JSONObject {
        if (reserve) return JSONObject().put("model", "models/${RESERVE[older]}")
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", liveOrders(pack, language, target)))))
            .put("inputAudioTranscription", JSONObject()).put("outputAudioTranscription", JSONObject())
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO"))
                .put("translationConfig", JSONObject().put("targetLanguageCode", target.code)))
        val hears = JSONObject().put("languageCodes", JSONArray(listOf(language.speech).filter { it.isNotEmpty() })).put("mode", "VERBATIM")
        val vocabulary = vocabularyOf(pack)
        if (vocabulary.isNotEmpty()) hears.put("customVocabulary", JSONArray(vocabulary))
        return JSONObject().put("model", "models/${HEARS[older]}").put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("TEXT")))
            .put("inputAudioTranscription", hears)
    }

    /** Opens a connection. The old one goes on until the new one is ready, so nothing is lost. */
    private fun open() {
        if (over) return
        var ready = false
        fun begin(new: WebSocket) {
            if (ready || over) return
            ready = true
            val old = socket
            socket = new
            if (old != null) scope.launch { delay(2500); old.close(1000, null) } // its last words may still come
            while (waiting.isNotEmpty()) send(waiting.removeFirst())
            news.state(State.On)
            next?.cancel()
            next = scope.launch { delay(turn); open() }
        }
        fun ended(old: WebSocket, why: String) {
            if (over || (socket != null && socket !== old)) return // an old one
            socket = null
            next?.cancel()
            closed(why)
        }
        web.newWebSocket(Request.Builder().url("$sockets?key=$key").build(), object : WebSocketListener() {
            private var told = false
            private fun tell(socket: WebSocket, why: String) {
                if (told) return
                told = true
                scope.launch { ended(socket, why) }
            }
            override fun onOpen(webSocket: WebSocket, response: Response) {
                scope.launch {
                    webSocket.send(JSONObject().put("setup", setup()).toString())
                    delay(2000) // in case Google does not say that it is ready
                    if (!told) begin(webSocket)
                }
            }
            override fun onMessage(webSocket: WebSocket, text: String) { scope.launch { receive(webSocket, text) { begin(webSocket) } } }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = onMessage(webSocket, bytes.utf8())
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                tell(webSocket, reason)
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = tell(webSocket, reason)
            // The key is part of the address, so only the kind of problem is kept
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = tell(webSocket, t.javaClass.simpleName)
        })
    }

    private fun closed(why: String) {
        fun says(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(why)
        if (says("not found|not supported") && older == 0) {
            older = 1
            return open()
        }
        val problem = when {
            says("api.?key|permission|not valid|unauth") -> "Google did not accept your Gemini key. Add it again in Settings."
            says("not found|not supported|invalid argument|unknown name") -> "Google does not offer this live model any more. Look for a new version of Glosscue."
            ++tries <= 6 -> ""
            says("quota|exhaust|rate") -> "Google's free limit for live subs is reached. Try again later."
            else -> "I can't reach Google's live service. Check your internet and try again."
        }
        if (problem.isNotEmpty()) {
            over = true
            return news.state(State.Off, problem)
        }
        news.state(State.Again)
        scope.launch { delay(minOf(10_000L, 600L shl tries)); open() }
    }

    private fun send(sound: String) {
        sentAt = now()
        val socket = socket
        if (socket != null) socket.send("""{"realtimeInput":{"audio":{"data":"$sound","mimeType":"audio/pcm;rate=16000"}}}""")
        else {
            waiting += sound
            if (waiting.size > 60) waiting.removeFirst() // the last 8 seconds
        }
    }

    private fun receive(from: WebSocket, text: String, begin: () -> Unit) {
        val message = try { JSONObject(text) } catch (_: JSONException) { return }
        if (message.has("setupComplete")) begin()
        if (message.has("goAway") && socket === from) open()
        message.optJSONObject("serverContent")?.let {
            tries = 0
            read(it)
        }
        // Sometimes a phrase ends without a final text
        val activity = message.optJSONObject("voiceActivity") ?: message.optJSONObject("serverContent")?.optJSONObject("voiceActivity")
        if (!reserve && activity != null && "ACTIVITY_END" in activity.toString()) {
            missing?.cancel()
            if (phrases.text.isNotEmpty()) missing = scope.launch { delay(1500); phrases.end("") }
        }
    }

    private fun read(content: JSONObject) {
        fun words(name: String) = content.optJSONObject(name)?.optString("text").orEmpty()
        if (reserve) return readBoth(content, words("outputTranscription"))
        val soon = words("interimInputTranscription")
        val sure = words("inputTranscription")
        if (soon.isNotEmpty()) {
            missing?.cancel() // the next phrase has begun, or this one goes on
            phrases.hear(soon)
            draft()
        }
        if (sure.isNotEmpty()) {
            missing?.cancel()
            phrases.end(sure)
        } else if (content.optBoolean("generationComplete")) phrases.end("")
    }

    /** The reserve: the translation comes ready, in small bits. */
    private fun readBoth(content: JSONObject, new: String) {
        fast += new
        val done = content.optBoolean("turnComplete") || content.optBoolean("generationComplete")
        while (true) {
            val end = Regex("""^(.*?[.?!…]+)(\s+|$)""", RegexOption.DOT_MATCHES_ALL).find(fast) ?: break
            if (end.groupValues[2].isEmpty() && !done) break
            end.groupValues[1].trim().let { if (it.length > 1) news.line(it) }
            fast = fast.substring(end.value.length)
        }
        if (fast.length > 110) {
            news.line(fast.trim())
            fast = ""
        }
        quiet?.cancel()
        if (fast.isNotBlank()) quiet = scope.launch {
            delay(1800)
            news.line(fast.trim())
            fast = ""
        }
        if (new.isNotEmpty()) news.draft(fast.trim(), true)
    }

    // ---------- whole sentences ----------
    /** A finished phrase. What comes in while Google still translates waits in a row, so nothing is lost. */
    private fun finish(phrase: String) {
        round++
        queue += phrase to now()
        if (!working) scope.launch { work() }
    }

    private suspend fun work() {
        if (working) return
        working = true
        while ((queue.isNotEmpty() || sentence.parts.isNotEmpty()) && !over && !reserve) step()
        working = false
    }

    private suspend fun step() {
        if (queue.isEmpty()) { // an unfinished sentence waits for its other half
            return if (now() - sentenceAt < (if (phrases.rest.isEmpty()) HOLD else 7000)) delay(100) else close()
        }
        if (sentence.isFull(queue.first().first)) return close() // too long to read as one line
        val next = queue.removeFirst()
        val before = sentence.parts
        sentence.parts = before + next.first
        sentenceAt = next.second
        val whole = sentence.whole
        val text = sentence.text
        if (!whole && (queue.isNotEmpty() || sentence.tiny)) { // the next part is here already, or it means little alone
            shown = null
            return
        }
        val found = translator.say(text, open = !whole)
        if (over) return
        when {
            found != null && whole -> line(text, found)
            found != null -> { // shown at once, but it can still grow
                shown = found
                if (found.isNotEmpty() && queue.isEmpty()) news.draft(found, false)
            }
            translator.usedUp -> { // the reserve needs no translating requests
                reserve = true
                older = 0
                queue.clear()
                sentence.parts = emptyList()
                open()
            }
            now() - next.second < 15_000 -> { // once more
                sentence.parts = before
                queue.addFirst(next)
                delay(500)
            }
            else -> sentence.parts = emptyList()
        }
    }

    /** Nothing more came, or it is long enough: what is there becomes a line. */
    private suspend fun close() {
        val text = sentence.text
        val found = shown ?: translator.say(text)
        if (over) return
        if (found != null) line(text, found)
        sentence.parts = emptyList()
        shown = null
    }

    private fun line(from: String, text: String) {
        if (text.isNotEmpty()) translator.remember(from, text)
        news.line(text)
        sentence.parts = emptyList()
        shown = null
    }

    /** The newest phrase, while the person is still talking. */
    private fun draft() {
        val new = phrases.rest
        val text = asOne(sentence.parts + new)
        if (drafting || letters(new).length < language.lineLength(new) * .3 || now() - drafted < DRAFT_EVERY || text == lastDraft) return
        drafting = true
        drafted = now()
        lastDraft = text
        val mine = round
        scope.launch {
            val found = translator.say(text, draft = true)
            drafting = false
            if (!found.isNullOrEmpty() && mine == round && !over) news.draft(found, false)
        }
    }

    companion object {
        // The automated tests put their own Google here
        @Volatile var sockets = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        @Volatile var texts = "https://generativelanguage.googleapis.com/v1beta/models"
        @Volatile var turn = TURN
        private val web by lazy { OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build() }
        private val short by lazy { web.newBuilder().callTimeout(5, TimeUnit.SECONDS).build() }

        fun ask(url: String, body: String, key: String): Pair<Int, String> = short.newCall(Request.Builder().url(url).header("x-goog-api-key", key)
            .post(body.toRequestBody("application/json".toMediaType())).build()).execute().use { it.code to it.body?.string().orEmpty() }
    }
}
