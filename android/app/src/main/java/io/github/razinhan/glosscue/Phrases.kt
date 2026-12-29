package io.github.razinhan.glosscue

import io.github.razinhan.glosscue.languages.Language
import io.github.razinhan.glosscue.languages.isWhole
import io.github.razinhan.glosscue.languages.letters
import kotlin.math.abs
import kotlin.math.roundToInt

// Cutting live speech into sentences, the same as app/core/phrases.js. Speech recognition sends a text that keeps changing while somebody talks.

/** What comes after the first n letters. Spaces and signs don't count, because Google still changes those. */
fun after(text: String, n: Int): String {
    var left = n
    var i = 0
    while (i < text.length && left > 0) if (letters(text[i++].toString()).isNotEmpty()) left--
    while (i < text.length && letters(text[i].toString()).isEmpty()) i++
    return text.substring(i)
}

/** Parts as one sentence, without the full stops between them. */
fun asOne(parts: List<String>) = (parts.dropLast(1).map { it.trimEnd('.', ' ', '。') } + parts.takeLast(1)).joinToString(" ")

/** Turns the changing text into phrases that are finished. People can talk for a minute without a pause, so a sentence
 *  that stays the same twice counts as finished, and a very long one is cut at a word. */
class Phrases(private val language: Language, private val finished: (String) -> Unit) {
    var text = ""
        private set
    private var used = 0
    private var taken = ""
    private var before = ""
    private var last = ""
    val rest get() = after(text, used).trim()

    private fun reset() {
        text = ""
        used = 0
        taken = ""
        before = ""
    }

    /** The rules below were measured with Korean, where 45 letters fill a line. Other scripts need more letters for the same words. */
    private fun size(text: String, korean: Int) = (korean * language.lineLength(text) / 45.0).roundToInt()

    /** A new version of the text. Google rewrites words, so look for where the last finished phrase ended instead of only counting. */
    private fun now(new: String) {
        text = new
        val all = letters(new)
        for (n in minOf(size(new, 8), taken.length) downTo size(new, 2) + 1) {
            val end = taken.takeLast(n)
            val places = generateSequence(all.indexOf(end)) { all.indexOf(end, it + 1) }.takeWhile { it >= 0 }
                .map { it + n }.filter { abs(it - used) < size(new, 20) }.toList()
            used = places.minByOrNull { abs(it - used) } ?: continue
            return
        }
    }

    fun hear(new: String) {
        // A new text can begin with the last words of the one before
        val again = (minOf(size(new, 30), letters(new).length) downTo size(new, 2) + 1).firstOrNull { last.endsWith(letters(new).take(it)) }
        now(if (again == null) new else after(new, again))
        val rest = rest
        val end = END.findAll(rest).lastOrNull()
        if (end != null) {
            val done = rest.substring(0, end.range.last + 1)
            if (letters(done).length > size(rest, 3) && letters(before).startsWith(letters(done))) take(done)
        } else if (letters(rest).length > size(rest, 48)) {
            val words = rest.split(Regex("""\s+"""))
            val keep = if (words.size > 1) words.take(maxOf(1, words.size * 3 / 4)).joinToString(" ") else rest.take(size(rest, 36)) // Japanese has no spaces
            if (letters(before).startsWith(letters(keep))) take(keep)
        }
        before = this.rest
    }

    private fun take(part: String) {
        used += letters(part).length
        taken += letters(part)
        finished(part.trim())
    }

    /** Google says that this text is final. */
    fun end(final: String) {
        if (final.isNotEmpty()) now(final)
        val rest = rest
        if (letters(rest).length > 1) finished(rest)
        last = letters(text).takeLast(size(text, 30))
        reset()
    }

    private companion object {
        val END = Regex("""[.?!…]+(?=\s|$)|[。？！]+""")
    }
}

/** Puts phrases together until the sentence is whole. This is what stops lines like "We always." / "is the album." */
class Sentence(private val language: Language) {
    var parts = listOf<String>()
    val text get() = asOne(parts)

    /** Is there no room for this phrase any more? Then what is there has to become a line first. */
    fun isFull(phrase: String): Boolean = asOne(parts + phrase).let { parts.isNotEmpty() && letters(it).length > language.lineLength(it) + 10 }
    val whole get() = isWhole(parts.lastOrNull().orEmpty(), language) || isWhole(text, language)

    /** One word alone means little. */
    val tiny get() = letters(text).length < language.lineLength(text) * .15
}

/** Finds the short silences between phrases, so Google can finish a text at once. */
class Silence {
    private var level = 0.0 // how loud people talk
    private var talked = 0
    private var silent = 0

    /** Returns true when a phrase ends here. One piece is an eighth of a second. */
    fun ends(piece: ShortArray, count: Int): Boolean {
        var sum = 0.0
        for (i in 0 until count) (piece[i] / 32768.0).let { sum += it * it }
        val power = Math.sqrt(sum / count)
        level = maxOf(power, level * .985)
        if (power < maxOf(.003, level * .15)) silent++ else {
            silent = 0
            talked++
        }
        val enough = if (talked > 54) 2 else 3 // when somebody talks for long, a very short one is enough
        if (talked <= 11 || silent < enough) return false
        talked = 0
        silent = 0
        return true
    }
}
