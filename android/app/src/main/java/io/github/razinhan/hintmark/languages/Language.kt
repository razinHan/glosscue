package io.github.razinhan.hintmark.languages

// The same rules as app/languages in the browser. A shared test file proves that both give the same answers.

/** Rules that fit every language. A file for one language only has to say what is different. */
open class Language(
    val code: String,
    val name: String,
    /** The code for Google's live speech recognition. Empty: it finds the language itself. */
    val speech: String,
    /** Live subs say "beta" until somebody has really tested this language. */
    val tested: Boolean = false,
    /** One more sentence for the AI, if a language needs it. */
    val hint: String = "",
) {
    /** Letters that fill one subtitle line. */
    open fun lineLength(text: String) = if (isDense(text)) 45 else 95

    /** Is this the end of a sentence? A full stop, a question mark or an exclamation mark, also in other scripts. */
    open fun ends(text: String) = SIGN.containsMatchIn(text)

    val label get() = if (tested) name else "$name (beta)"

    private companion object {
        val SIGN = Regex("""[.!?…。！？؟।]["'”’»)」』]*\s*$""")
    }
}

private val DENSE = Regex("[\\u3040-\\u30ff\\u3400-\\u9fff\\uac00-\\ud7a3]")

/** Scripts where one letter is a whole syllable or word. A subtitle line needs fewer of them. */
fun isDense(text: String) = DENSE.containsMatchIn(text)

private val SIGNS = Regex("""[\s\p{Z}.,?!~…·'"“”‘’。、！？«»-]""")

/** The text without spaces and signs. Speech recognition changes those all the time. */
fun letters(text: String) = text.replace(SIGNS, "")

/** Is this the end of a line? Either the sentence is finished, or there is enough for one line. */
fun isWhole(text: String, language: Language) = letters(text).length >= language.lineLength(text) || language.ends(text)

val AnyLanguage = Language("auto", "Any language", "")

/** Languages that people speak in a live. In finished videos the AI finds the language itself. A new one is one small file and one word here. */
val SPOKEN = listOf(Korean, Japanese, Malay, Spanish, AnyLanguage)
fun spokenLanguage(code: String?) = SPOKEN.firstOrNull { it.code == code } ?: AnyLanguage

/** A language of the subs. */
data class Target(val code: String, val name: String)

/** English is the only one for now. */
val TARGETS = listOf(Target("en", "English"))
