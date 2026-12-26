package `in`.livetv.app
import org.junit.Assert.assertEquals
import org.junit.Test
class ParseM3uTest {
    @Test fun parsesGroupsAndLogos() {
        val text = "#EXTM3U\n#EXTINF:-1 tvg-logo=\"http://x/logo.png\" group-title=\"News\",Test News\nhttps://example.com/a.m3u8\n#EXTINF:-1,Plain\nhttps://example.com/b.m3u8\n"
        val out = parseM3u(text)
        assertEquals(2, out.size); assertEquals("News", out[0].cat); assertEquals("Test News", out[0].name)
    }
    @Test fun malformedIgnored() { assertEquals(0, parseM3u("hello").size) }
}
