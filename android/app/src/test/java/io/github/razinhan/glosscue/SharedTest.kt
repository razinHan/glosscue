package io.github.razinhan.glosscue

import io.github.razinhan.glosscue.languages.SPOKEN
import io.github.razinhan.glosscue.languages.TARGETS
import io.github.razinhan.glosscue.languages.isWhole
import io.github.razinhan.glosscue.languages.letters
import io.github.razinhan.glosscue.languages.spokenLanguage
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The phone must give the same answers as the browser. tools/make-shared-cases.mjs wrote down what the browser says. */
class SharedTest {
    private val cases = JSONObject(javaClass.getResource("/shared.json")!!.readText())
    private val target = TARGETS.first()
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.lists() = (0 until length()).map { getJSONArray(it) }
    private fun JSONArray.texts() = (0 until length()).map { getString(it) }
    private fun JSONArray.pair() = getInt(0) to getInt(1)
    private fun raw(rows: JSONArray) = rows.objects().map { RawLine(it.getDouble("start"), it.getDouble("end"), it.getString("text"), it.getString("source"), it.getString("from")) }
    private fun words(pack: Pack) = listOf(pack.name, pack.about, pack.names, pack.words)
    private fun pack(data: JSONObject): Pack {
        fun rows(name: String) = data.getJSONArray(name).lists().map { Word(it.getString(0), it.getString(1)) }
        return Pack(data.getString("name"), data.getString("about"), true, rows("names"), rows("words"))
    }

    @Test fun piecesAndClocks() {
        for (one in cases.getJSONArray("pieces").objects()) {
            val length = one.getInt("length")
            assertEquals(one.getJSONArray("pieces").lists().map { it.pair() }, splitVideo(length))
            assertEquals(one.getJSONArray("asked").lists().map { it.pair() }, splitVideo(length).map { askedPart(it, length) })
        }
        for (one in cases.getJSONArray("clocks").lists()) assertEquals(one.getString(1), clock(one.getInt(0)))
    }

    @Test fun joinedPieces() = cases.getJSONArray("joins").objects().forEachIndexed { number, one ->
        val made = joinPieces(one.getJSONArray("pieces").lists().associate { it.getInt(0) to raw(it.getJSONArray(1)) })
        val right = one.getJSONArray("lines").objects()
        assertEquals("join $number", right.map { listOf(it.getString("text"), it.getString("from"), it.getString("lane") == "top") }, made.map { listOf(it.text, it.from, it.top) })
        right.zip(made).forEach { (theirs, mine) ->
            assertEquals("join $number", theirs.getDouble("start"), mine.start, .001)
            assertEquals("join $number", theirs.getDouble("end"), mine.end, .001)
        }
    }

    @Test fun answersOfTheAi() = cases.getJSONArray("answers").objects().forEachIndexed { number, one ->
        val made = readPiece(one.getString("text"), one.getJSONArray("piece").pair(), one.getInt("length"))
        val right = raw(one.getJSONArray("lines"))
        assertEquals("answer $number", right.map { listOf(it.text, it.from, it.source) }, made.map { listOf(it.text, it.from, it.source) })
        right.zip(made).forEach { (theirs, mine) -> assertEquals("answer $number", theirs.start, mine.start, .06) }
    }

    @Test fun sameWordsInTwoLines() {
        for (one in cases.getJSONArray("same").lists()) assertEquals("${one.getString(0)} / ${one.getString(1)}", one.getBoolean(2), sameWords(one.getString(0), one.getString(1)))
    }

    @Test fun whatWeAsk() {
        for (one in cases.getJSONArray("prompts").objects())
            assertEquals(one.getString("prompt"), promptFor(one.getInt("from"), one.getInt("to"), target, one.getString("context")))
        val request = subsRequest("abcdefghijk", 355, 725, "Prompt \"x\"")
        assertTrue(request.toString(2), cases.getJSONObject("request").similar(JSONObject(request.toString())))
        val title = cases.getJSONObject("title")
        val asked = titleRequest(title.getString("title"), target, title.getString("context"))
        assertTrue(asked.toString(2), title.getJSONObject("request").similar(JSONObject(asked.toString())))
    }

    @Test fun packsFromStrangers() {
        for (one in cases.getJSONArray("packs").objects()) {
            if (one.has("problem")) try {
                readPackFile(one.getString("text"))
                fail("should be refused: ${one.getString("text")}")
            } catch (problem: Problem) {
                assertEquals(one.getString("problem"), problem.message)
            } else {
                val made = readPackFile(one.getString("text"))
                assertEquals(words(pack(one.getJSONObject("pack"))), words(made))
                assertEquals(one.getString("context"), contextFor(made))
                assertEquals("my own copy", words(made), words(readPack(made.toJson().toString())))
                assertEquals("a file that I made", words(made), words(readPackFile(writePackFile(made))))
            }
        }
        val added = cases.getJSONObject("added")
        assertEquals(words(pack(added.getJSONObject("both"))), words(addPack(pack(added.getJSONObject("mine")), pack(added.getJSONObject("theirs")))))
    }

    @Test fun wholeSentences() {
        assertEquals(cases.getJSONArray("live").objects().map { it.getString("language") }, SPOKEN.map { it.code })
        for (one in cases.getJSONArray("whole").lists()) {
            assertEquals(one.toString(), one.getBoolean(2), isWhole(one.getString(1), spokenLanguage(one.getString(0))))
            assertEquals(one.getString(3), letters(one.getString(1)))
        }
    }

    @Test fun liveSpeechIsCutAtTheSamePlaces() = cases.getJSONArray("speeches").objects().forEachIndexed { number, one ->
        val language = spokenLanguage(one.getString("language"))
        val finished = mutableListOf<String>()
        val phrases = Phrases(language) { finished += it }
        for (heard in one.getJSONArray("heard").objects()) {
            heard.getJSONArray("versions").texts().forEach(phrases::hear)
            phrases.end(heard.getString("end"))
        }
        assertEquals("speech $number", one.getJSONArray("finished").texts(), finished)
        val sentence = Sentence(language)
        val lines = mutableListOf<String>()
        fun close() { lines += sentence.text; sentence.parts = emptyList() }
        for (phrase in finished) {
            if (sentence.isFull(phrase)) close()
            sentence.parts += phrase
            if (sentence.whole) close()
        }
        assertEquals("speech $number", one.getJSONArray("lines").texts(), lines)
        assertEquals("speech $number", one.getString("left"), sentence.text)
    }

    @Test fun liveOrdersAndAnswers() {
        val both = pack(cases.getJSONObject("added").getJSONObject("both"))
        for (one in cases.getJSONArray("live").objects()) {
            val language = spokenLanguage(one.getString("language"))
            assertEquals(one.getString("speech"), language.speech)
            assertEquals(one.getBoolean("tested"), language.tested)
            assertEquals(one.getString("orders"), liveOrders(both, language, target))
        }
        for (one in cases.getJSONArray("readings").lists()) assertEquals(if (one.isNull(2)) null else one.getString(2), readAnswer(one.getString(0), one.getString(1)))
        for (one in cases.getJSONArray("links").lists())
            if (one.isNull(1)) assertNull(videoId(one.getString(0))) else assertEquals(one.getString(1), videoId(one.getString(0)))
    }
}
