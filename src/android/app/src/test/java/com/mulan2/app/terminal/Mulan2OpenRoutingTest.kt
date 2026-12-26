package com.mulan2.app.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [FEAT-261111-08] mulan2-open session ownership and the --float marker. */
class Mulan2OpenRoutingTest {
    private fun req(url: String, float: Boolean, at: Long = 0L) = Mulan2OpenRouting.Request(url, "A", float, at)

    @Test fun ownerlessOrOnScreenPresents() {
        assertEquals(Mulan2OpenRouting.Route.PRESENT, Mulan2OpenRouting.route(null, "B"))
        assertEquals(Mulan2OpenRouting.Route.PRESENT, Mulan2OpenRouting.route("A", "A"))
        assertEquals(Mulan2OpenRouting.Route.DEFER_TO_OWNER, Mulan2OpenRouting.route("A", "B"))
        assertEquals(Mulan2OpenRouting.Route.DEFER_TO_OWNER, Mulan2OpenRouting.route("A", null))
    }

    @Test fun plainReplacesPlainFloatsCappedAtThree() {
        var q = emptyList<Mulan2OpenRouting.Request>()
        q = Mulan2OpenRouting.enqueue(req("p1", false), q)
        q = Mulan2OpenRouting.enqueue(req("p2", false), q)
        assertEquals(listOf("p2"), q.map { it.url })
        for (i in 1..4) q = Mulan2OpenRouting.enqueue(req("f$i", true), q)
        assertEquals(listOf("p2", "f2", "f3", "f4"), q.map { it.url })
    }

    @Test fun oldPlainExpiresFloatsDoNot() {
        val q = listOf(req("p", false, 0L), req("f", true, 0L))
        val later = Mulan2OpenRouting.DEFERRED_LIFETIME_MS + 1
        assertEquals(listOf("f"), Mulan2OpenRouting.live(q, later).map { it.url })
        assertEquals(2, Mulan2OpenRouting.live(q, 1000L).size)
    }

    @Test fun markerKeepsFloatFlagAndStripsBoth() {
        val esc = "\u001B"
        val bel = "\u0007"
        val text = "a${esc}]1337;Mulan2OpenURL=https://x.test/1${bel}b${esc}]1337;Mulan2OpenFloat=mulan2://attachments/v.mp4${bel}c"
        val (cleaned, captures) = Mulan2UrlMarker.extractCaptures(text)
        assertEquals("abc", cleaned)
        assertEquals(
            listOf(Mulan2UrlMarker.Capture("https://x.test/1", false), Mulan2UrlMarker.Capture("mulan2://attachments/v.mp4", true)),
            captures,
        )
        assertEquals(listOf("https://x.test/1", "mulan2://attachments/v.mp4"), Mulan2UrlMarker.extract(text).second)
        assertEquals("abc", Mulan2UrlMarker.stripMarkers(text))
        assertEquals("mulan2://attachments/v.mp4", Mulan2UrlMarker.extractUrl("${esc}]1337;Mulan2OpenFloat=mulan2://attachments/v.mp4$bel"))
    }

    @Test fun plainMarkerBytesUnchanged() {
        val (cleaned, captures) = Mulan2UrlMarker.extractCaptures("no marker here")
        assertEquals("no marker here", cleaned)
        assertTrue(captures.isEmpty())
    }
}
