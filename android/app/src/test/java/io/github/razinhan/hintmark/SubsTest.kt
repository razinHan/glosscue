package io.github.razinhan.hintmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubsTest {
    private val lines = listOf(SubLine(1.0, 3.0, "a", true), SubLine(2.0, 4.0, "b", true), SubLine(1.0, 2.0, "c", false))

    @Test fun newestLineWinsAndLanesStayApart() {
        assertEquals("a", lineAt(lines, true, 1.5)?.text)
        assertEquals("b", lineAt(lines, true, 2.5)?.text)
        assertEquals("c", lineAt(lines, false, 1.5)?.text)
        assertNull(lineAt(lines, false, 2.0))
    }

    @Test fun positionCountsOnOnlyWhilePlaying() {
        assertEquals(12_000, positionNow(10_000, 5_000, 7_000, 1f, true))
        assertEquals(13_000, positionNow(10_000, 5_000, 7_000, 1.5f, true))
        assertEquals(10_000, positionNow(10_000, 5_000, 7_000, 1f, false))
    }

    @Test fun adsAndOtherVideosDoNotMatch() {
        assertTrue(sameLength(1_747_321, 1747))
        assertFalse(sameLength(15_000, 1747))
        assertFalse(sameLength(0, 1747))
    }

    @Test fun videoIsFoundByTitleOrBecauseYouTappedIt() {
        val ours = listOf(Video("a", "김치찌개 | ＜1화＞ 요리🛫", 1604), Video("b", "Soup 261222", 1604))
        assertEquals("a", findVideo(ours, "김치찌개 | ＜1화＞ 요리", 1_604_300, null)?.id)
        assertNull(findVideo(ours, "Another video", 1_604_300, null))
        assertEquals("b", findVideo(ours, "Translated title", 1_604_300, "b")?.id)
        assertNull(findVideo(ours, "Soup 261222", 15_000, "b")) // an ad
    }

    @Test fun clockLooksLikeYouTube() {
        assertEquals(listOf("0:09", "29:07", "1:02:03"), listOf(9, 1747, 3723).map { clock(it) })
    }

    @Test fun videosAreSorted() {
        val videos = listOf(Video("a", "banana", 300, made = 30, published = 100), Video("b", "Apple", 900, added = 50, published = 300),
            Video("c", "cherry", 600, made = 10), Video("d", "Date", 100, made = 40, published = 200))
        fun ids(by: Sort, turned: Boolean = false) = sortVideos(videos, by, turned) { it.title }.joinToString("") { it.id }
        assertEquals("bdac", ids(Sort.Published)) // without a date: last, in both directions
        assertEquals("adbc", ids(Sort.Published, true))
        assertEquals("bdac", ids(Sort.Made))
        assertEquals("cadb", ids(Sort.Made, true))
        assertEquals("bacd", ids(Sort.Title))
        assertEquals("dcab", ids(Sort.Title, true))
        assertEquals("bcad", ids(Sort.Length))
        assertEquals("dacb", ids(Sort.Length, true))
        val real = videos[0].copy(id = "aaaaaaaaaaa")
        assertEquals(real, readVideos(org.json.JSONArray(listOf(real.toJson())))[0])
    }

    @Test
    fun `an odd video id never becomes the name of a file`() {
        fun row(id: String) = org.json.JSONObject().put("id", id).put("title", "a").put("seconds", 60).put("status", "ready")
        val rows = listOf("../../../ab", "..", "aaaaaaaaaa/", "aaaaaaaaaaa").map(::row)
        assertEquals(listOf("aaaaaaaaaaa"), readVideos(org.json.JSONArray(rows)).map { it.id })
    }

    @Test fun linesAndFixesAreKept() {
        val made = listOf(SubLine(3.4, 6.0, "Hi", true, "안녕"), SubLine(7.0, 8.0, "Old / \"new\"", false, "x"))
        assertEquals(made, readLines(writeLines(made)))
        assertEquals("Fixed", withFixes(made, mapOf(lineKey(made[1]) to "Fixed"))[1].text)
    }

    @Test fun translatedTitleAlsoFindsTheVideo() {
        val ours = listOf(Video("a", "된장국", 1604, titleTo = "Soybean soup🛫"), Video("b", "다른", 1604))
        assertEquals("a", findVideo(ours, "Soybean soup", 1_604_000, null)?.id)
        assertNull(findVideo(ours, "", 1_604_000, null))
    }

    @Test fun onlyRealNewsIsTold() {
        val stopped = Video("d", "D", 500, "paused", "You used all free requests of today.")
        assertTrue(news(stopped) != null && news(Video("a", "A", 500, made = 7)) != null && news(Video("b", "B", 0, "new")) != null)
        assertNull(news(stopped.copy(message = "Stopped. Finished parts are saved."))) // you did that yourself
        assertNull(news(Video("c", "C", 500, "working")))
        assertTrue(news(Video("a", "A", 500, made = 7)) != news(Video("a", "A", 500, made = 8))) // made again
    }

    @Test fun feedOfAChannel() {
        fun entry(id: String, title: String, link: String) = "<entry><yt:videoId>$id</yt:videoId><title>$title</title>" +
            "<link rel=\"alternate\" href=\"https://www.youtube.com/$link\"/><published>2026-12-01T10:00:00+00:00</published></entry>"
        val feed = readFeed("<feed><title>Kitchen &amp; co</title>" + entry("aaaaaaaaaaa", "Soup &lt;1&gt;", "watch?v=aaaaaaaaaaa") + entry("bbbbbbbbbbb", "Short", "shorts/bbbbbbbbbbb") + "</feed>")
        assertEquals("Kitchen & co", feed.title)
        assertEquals(listOf("aaaaaaaaaaa"), feed.uploads.map { it.id }) // no Shorts
        assertEquals("Soup <1>", feed.uploads[0].title)
        assertEquals(1_796_119_200L, feed.uploads[0].published)
        assertEquals("UCabcdefghijklmnopqrstuv", channelIdIn("https://www.youtube.com/channel/UCabcdefghijklmnopqrstuv/videos"))
        assertNull(channelIdIn("@kitchen"))
    }
}
