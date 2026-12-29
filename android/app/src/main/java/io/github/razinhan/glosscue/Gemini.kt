package io.github.razinhan.glosscue

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

fun settings(context: Context) = context.getSharedPreferences("app", Context.MODE_PRIVATE)!!

/** Plain internet requests. Every call is slow, so never use it from the screen's own thread. */
object Net {
    @Volatile var fake: ((url: String, body: String?) -> Pair<Int, String>)? = null // for the automated tests

    /** Returns the status code and the text. enough: stop reading as soon as this is there, for very long pages. */
    fun call(url: String, body: String? = null, key: String? = null, enough: Regex? = null): Pair<Int, String> {
        fake?.let { return it(url, body) }
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = if (body == null) 20_000 else 600_000 // Gemini needs minutes for one part
        if (key != null) connection.setRequestProperty("x-goog-api-key", key)
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.toByteArray().size) // else Android may quietly send it twice, and it counts twice
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = connection.responseCode
            val reader = (if (code < 400) connection.inputStream else connection.errorStream)?.bufferedReader() ?: return code to ""
            if (enough == null) return code to reader.use { it.readText() }
            val text = StringBuilder()
            val piece = CharArray(32_768)
            while (text.length < 6_000_000) {
                val count = reader.read(piece)
                if (count < 0) break
                text.append(piece, 0, count)
                if (enough.containsMatchIn(text.substring(maxOf(0, text.length - count - 400)))) break
            }
            return code to text.toString()
        } finally {
            connection.disconnect()
        }
    }
}

/** Your own key. Android keeps the secret that locks it, so other apps can't read it. */
object GeminiKey {
    private const val SLOT = "gemini"
    private const val LOCK = "AES/GCM/NoPadding"

    fun exists(context: Context) = settings(context).contains(SLOT)

    fun forget(context: Context) = settings(context).edit().remove(SLOT).apply()

    fun save(context: Context, key: String) {
        val cipher = Cipher.getInstance(LOCK).apply { init(Cipher.ENCRYPT_MODE, secret()) }
        val locked = cipher.iv + cipher.doFinal(key.toByteArray())
        settings(context).edit().putString(SLOT, Base64.encodeToString(locked, Base64.NO_WRAP)).remove("count day").remove("count limit").apply()
        Models.reset() // another key has its own limits
    }

    fun read(context: Context): String {
        val saved = settings(context).getString(SLOT, null) ?: throw Problem("Add your Gemini key in Settings first.")
        try {
            val locked = Base64.decode(saved, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(LOCK).apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, locked, 0, 12)) }
            return String(cipher.doFinal(locked, 12, locked.size - 12))
        } catch (_: GeneralSecurityException) {
            throw Problem("Android can't open the saved key any more. Add your Gemini key again.")
        }
    }

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(SLOT, null) as SecretKey?)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(SLOT, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
}

/** The requests of today. sure = Google told us the real limit, which it only does when it is reached. */
data class Count(val used: Int, val free: Int, val sure: Boolean)

/** Counts what this phone sent. Google starts a new day at midnight in California. */
object Requests {
    private const val REPORTED = 20 // reported by developers. Google does not publish it
    private val california = ZoneId.of("America/Los_Angeles")

    @Synchronized fun today(context: Context, answered: Int = 0, limit: Int = 0): Count {
        val saved = settings(context)
        val day = LocalDate.now(california).toString()
        val known = if (limit > 0) limit else saved.getInt("count limit", 0)
        val used = maxOf((if (saved.getString("count day", "") == day) saved.getInt("count used", 0) else 0) + answered, limit)
        if (answered + limit > 0) saved.edit().putString("count day", day).putInt("count used", used).putInt("count limit", known).apply()
        return Count(used, if (known > 0) known else REPORTED, known > 0)
    }

    /** When the new day starts, on the clock of this phone. */
    fun newDay(): ZonedDateTime = LocalDate.now(california).plusDays(1).atStartOfDay(california).withZoneSameInstant(ZoneId.systemDefault())
}

/** later = the same request may work in a few minutes. other = another model may do it now. */
class Refused(message: String, val later: Boolean, val other: Boolean = later) : Exception(message)

/** Which model to ask. One that is busy or used up rests, so no request is wasted on it. */
object Models {
    @Volatile var pause = 60_000L // for a busy one
    private val resting = ConcurrentHashMap<String, Long>()

    fun reset() = resting.clear()
    fun rest(model: String, ms: Long = pause) { resting[model] = System.currentTimeMillis() + ms }
    fun restToday(model: String) = rest(model, Requests.newDay().toInstant().toEpochMilli() - System.currentTimeMillis())
    fun restLong(model: String) = rest(model, 6 * 3_600_000L)

    private fun usedUp(context: Context, model: String): Boolean {
        val count = Requests.today(context)
        return (resting[model] ?: 0) > System.currentTimeMillis() + 2 * pause || model == MODEL && count.sure && count.used >= count.free
    }

    fun next(context: Context, tried: Set<String>) = MODELS.firstOrNull {
        it !in tried && !usedUp(context, it) && (resting[it] ?: 0) <= System.currentTimeMillis()
    }

    fun allUsedUp(context: Context) = MODELS.all { usedUp(context, it) }
}

object Gemini {
    private const val ADDRESS = "https://generativelanguage.googleapis.com/v1/models"

    fun noneLeft() = "You used all free requests of today. New ones come at %tR.".format(Requests.newDay())

    /** Costs nothing: it only asks Google about the model. */
    fun checkKey(key: String) {
        val code = try {
            Net.call("$ADDRESS/$MODEL", key = key).first
        } catch (_: IOException) {
            throw Problem("I can't reach Google. Check your internet.")
        }
        if (code == 400 || code == 401 || code == 403) throw Problem("Google did not accept that key. Copy it again.")
        if (code != 200) throw Problem("Google had a problem ($code). Try again later.")
    }

    /** Sends one request and returns the text of the answer. main: a request for subs. Titles are extra, and never change which models rest. */
    fun ask(context: Context, model: String, body: JSONObject, main: Boolean = true): String {
        val best = main && model == MODEL
        val (code, answer) = try {
            Net.call("$ADDRESS/$model:generateContent", body.toString(), GeminiKey.read(context))
        } catch (_: IOException) {
            if (main) Models.rest(model)
            throw Refused("The connection to Google was lost.", later = true)
        }
        if (code == 200) {
            if (best) Requests.today(context, answered = 1)
            return answerText(answer)
        }
        val limit = if (code == 429) dailyLimit(answer) else null
        if (best && limit != null) Requests.today(context, limit = limit)
        else if (best && code < 500 && code != 429) Requests.today(context, answered = 1)
        if (main) when {
            limit != null -> Models.restToday(model)
            code == 429 || code >= 500 -> Models.rest(model)
            code == 404 || !best -> Models.restLong(model) // this one can't do it
        }
        throw when {
            limit != null -> Refused(noneLeft(), later = false, other = true)
            code == 429 -> Refused("You reached the free limit for now.", later = true)
            code == 400 || code == 401 || code == 403 -> Refused("Google refused. Check your Gemini key, and that the video is public.", later = false, other = main && !best)
            code == 404 -> Refused("Google can't find the model or the video.", later = false, other = true)
            else -> Refused("Google is too busy right now.", later = true)
        }
    }
}
