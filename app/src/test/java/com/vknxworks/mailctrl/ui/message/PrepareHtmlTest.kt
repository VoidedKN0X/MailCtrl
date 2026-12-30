package com.vknxworks.mailctrl.ui.message

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a message may bring along: nothing that the phone would be drawing for ever. */
class PrepareHtmlTest {
    private fun page(html: String, images: Map<String, String> = emptyMap()) = prepareHtml(html, images, remote = false)

    /** The message's own part of the page. */
    private fun body(html: String, images: Map<String, String> = emptyMap()) = page(html, images).substringAfterLast("</style>\n")

    private fun plainStyles(html: String) = "style-src 'nonce-" in page(html) && "img-src 'none'" in page(html)

    @Test fun drawingsAreNoDrawings() {
        assertEquals("a<x-svg viewBox='0 0 9 9'><mask/><text>words</text></x-svg>b", body("a<svg viewBox='0 0 9 9'><mask/><text>words</text></svg>b"))
        for (s in listOf("<SVG>", "<svg/>", "<svg\n>", "</sVg >", "x<svg\ta=1>")) assertFalse(s, Regex("(?i)</?svg[\\s/>]").containsMatchIn(body(s)))
        assertEquals("<svgx> svg", body("<svgx> svg"))
    }

    @Test fun drawnPicturesAreLeftOut() {
        assertEquals("<img src=\"data:,\"><img src=\"data:image/png;base64,AA\">", body("<img src=\"data:image/svg+xml;base64,PHN2Zz4=\"><img src=\"data:image/png;base64,AA\">"))
        assertEquals("<img src=\"data:,\">", body("<img src=\"cid:a\">", mapOf("a" to "data:image/svg+xml;base64,AA")))
        assertEquals("<img src=\"data:image/png;base64,AA\">", body("<img src=\"cid:a\">", mapOf("a" to "data:image/png;base64,AA")))
    }

    @Test fun costlyStylesHaveNoEffect() {
        for (n in listOf("filter", "mask", "mask-image", "-webkit-mask-image", "-webkit-mask-box-image", "backdrop-filter", "clip-path", "-webkit-clip-path", "FILTER", "-webkit-box-reflect")) {
            for (s in listOf("<p style=\"$n:x(1)\">", "<p style='color:red;$n : x(1)'>", "<p style=$n:x(1)>", "<style>p{$n:x(1)}</style>", "<style>p{/* */$n/* */:x(1)}</style>", "<style>p{b{}$n:x(1)}</style>")) {
                val b = body(s)
                assertTrue(s, "$n\u2060" in b)
                assertEquals(s, b.replace("\u2060", ""))
                assertFalse(s, plainStyles(s))
            }
        }
        // Everything else stays, also the same words elsewhere.
        for (s in listOf("<p style=\"color:red;background:url(a.png);opacity:.5\">", "<a href=\"https://example.org/?q=filter:new&mask:1#filter:x\">", "a filter and a mask", "<style>.filter{color:red}#mask{top:0}</style>")) assertEquals(s, body(s))
    }

    @Test fun hiddenOnesCostTheMessageItsStyles() {
        for (s in listOf(
            "<p style=\"&#102;ilter:x(1)\">", "<p style=\"&#x66;ilter:x(1)\">", "<p style=\"filter&colon;x(1)\">", "<p style=\"f\\69lter:x(1)\">", "<p style=\"f\\69 lter:x(1)\">", "<p style=\"f\\ilter:x(1)\">",
            "<p style=\"f&#92;69lter:x(1)\">", "<p style=\"filter/&ast;*/:x(1)\">", "<style>p{m\\61sk:x(1)}</style>",
            "<img src=\"&#100;ata:image/svg+xml,x\">", "<img src=\"data&colon;image/svg&plus;xml,x\">", "<img src=\"da\nta:image/sv\tg+xml,x\">", "<p style=\"background:url(data:image/s\\76g+xml,x)\">",
        )) assertTrue(s, plainStyles(s))
        for (s in listOf("a&nbsp;b &#8203; &#39;c&#39;", "<style>.a\\:b{color:red}</style>", "C:\\filter\\mask", "<p style=\"font-family:&quot;Arial&quot;\">")) assertFalse(s, plainStyles(s))
    }

    @Test fun aStyleWithThousandsOfValuesToo() {
        val shadows = List(500) { "1px 1px 90px red" }.joinToString(",")
        assertTrue(plainStyles("<p style=\"box-shadow:$shadows\">"))
        assertTrue(plainStyles("<style>p{--a: $shadows}</style>"))
        assertFalse(plainStyles("<style>p{background:url(data:image/png;base64,${"A".repeat(9000)})}</style>"))
        assertFalse(plainStyles("<p style=\"${"color:red;".repeat(900)}\">"))
        assertFalse(plainStyles("<p>Dear all: ${"we met, and it was good. ".repeat(100)}</p>"))
    }

    @Test fun anotherMarkEachTime() {
        fun mark(p: String) = Regex("nonce=\"([^\"]+)\"").find(p)!!.groupValues[1]
        val one = page("<p style=\"&#102;ilter:x(1)\">")
        assertTrue("'nonce-${mark(one)}'" in one)
        assertFalse(mark(one) == mark(page("")))
    }

    @Test fun largeMessagesDontTakeLong() {
        val usual = "<tr><td style=\"color:red;padding:0 4px\">Hello &nbsp; world &#8203;</td></tr>\n"
        for (s in listOf(usual, "filter ", "filter/*", "<svg", "&#102;", "\\66", "data:", "          ", "-webkit-", "a:", "a: ")) {
            val html = s.repeat(1_000_000 / s.length)
            page(html)
            val t = System.nanoTime()
            page(html)
            val ms = (System.nanoTime() - t) / 1_000_000
            assertTrue("$ms ms: $s", ms < 3_000)
        }
    }

    @Test fun photosInsideStayAsTheyAre() {
        val lines = ("QUJD".repeat(19) + "\r\n").repeat(50) + "QUI="
        val one = "QUJD".repeat(500_000)
        val html = "<p style=\"filter:blur(9px)\">a</p><img src=\"data:image/jpeg;base64,$one\"><img src='data:image/png;base64,$lines'>"
        assertEquals(html.replace("filter:", "filter\u2060:"), body(html))
        val taken = ArrayList<String>()
        assertTrue(withoutPhotos(html, taken).length < 300)
        assertEquals(2, taken.size)
        // A drawing isn't a photo, and nothing after one is missed.
        assertEquals("<img src=\"data:,\">", body("<img src=\"data:image/svg+xml;base64,$one\">"))
        val long = "A".repeat(500)
        for (s in listOf("\nstyle=filter:", " style=\"filter:", "/style=filter:", "\nfilter:", "/ filter\n:", "\n\nfilter:", "\nfilter" + "\n".repeat(90) + ":")) {
            assertTrue(s, "\u2060" in body("<p data:image/png;base64,$long${s}blur(9px)\">") || plainStyles("<p data:image/png;base64,$long${s}blur(9px)\">"))
        }
        // The mark in a message is no mark.
        assertEquals("a b<img src=\"data:image/png;base64,$long\">", body("a\uFFFFb<img src=\"data:image/png;base64,$long\">"))
    }
}
