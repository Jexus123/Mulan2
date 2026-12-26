package com.mulan2.app.browser

import com.mulan2.app.ProductionSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FIX-261122-ANDROID-FETCH] mulan2:// pages load from a synthetic https origin
 * (https://<host>.mulan2.localhost) so fetch()/XHR work; everything the agent
 * sees is mapped back to mulan2://.
 */
class Mulan2WebOriginTest {

    @Test fun `mulan2 url maps to its host origin and back`() {
        val m = "mulan2://workspace/game/index.html?v=3#top"
        val w = Mulan2WebOrigin.toWeb(m)
        assertEquals("https://workspace.mulan2.localhost/game/index.html?v=3#top", w)
        assertEquals(m, Mulan2WebOrigin.toMulan2(w!!))
    }

    @Test fun `each mulan2 host gets its own origin`() {
        assertEquals("https://shared.mulan2.localhost/bct/a.json", Mulan2WebOrigin.toWeb("mulan2://shared/bct/a.json"))
        assertEquals("https://attachments.mulan2.localhost/x.png", Mulan2WebOrigin.toWeb("mulan2://attachments/x.png"))
    }

    @Test fun `host is lowercased and an empty path becomes slash`() {
        assertEquals("https://workspace.mulan2.localhost/", Mulan2WebOrigin.toWeb("MULAN2://Workspace"))
        assertEquals("https://workspace.mulan2.localhost/?a=1", Mulan2WebOrigin.toWeb("mulan2://workspace?a=1"))
        assertEquals("mulan2://workspace/", Mulan2WebOrigin.toMulan2("https://workspace.mulan2.localhost"))
    }

    @Test fun `percent encoding in the path is kept as is`() {
        val m = "mulan2://workspace/%E4%B8%AD%20a.html"
        assertEquals("https://workspace.mulan2.localhost/%E4%B8%AD%20a.html", Mulan2WebOrigin.toWeb(m))
        assertEquals(m, Mulan2WebOrigin.toMulan2(Mulan2WebOrigin.toWeb(m)!!))
    }

    @Test fun `hosts that cannot be a dns label keep mulan2 scheme`() {
        assertNull(Mulan2WebOrigin.toWeb("mulan2:///var/mulan2/workspace/a.html"))
        assertNull(Mulan2WebOrigin.toWeb("mulan2://bad_host/a.html"))
        assertNull(Mulan2WebOrigin.toWeb("mulan2://-x/a.html"))
        assertNull(Mulan2WebOrigin.toWeb("https://example.com/"))
    }

    @Test fun `only the synthetic domain maps back`() {
        assertNull(Mulan2WebOrigin.toMulan2("https://example.com/a"))
        assertNull(Mulan2WebOrigin.toMulan2("https://workspace.mulan2.localhost.evil.com/a"))
        assertNull(Mulan2WebOrigin.toMulan2("https://a.b.mulan2.localhost/a"))
        assertNull(Mulan2WebOrigin.toMulan2("https://evilminis.localhost/a"))
    }

    @Test fun `any host on the domain is intercepted even if it does not map`() {
        assertTrue(Mulan2WebOrigin.isWebHost("workspace.mulan2.localhost"))
        assertTrue(Mulan2WebOrigin.isWebHost("a.b.mulan2.localhost"))
        assertTrue(Mulan2WebOrigin.isWebHost("MULAN2.LOCALHOST"))
        assertFalse(Mulan2WebOrigin.isWebHost("evilminis.localhost"))
        assertFalse(Mulan2WebOrigin.isWebHost("example.com"))
        assertFalse(Mulan2WebOrigin.isWebHost(null))
    }

    @Test fun `display maps synthetic urls and leaves others`() {
        assertEquals("mulan2://workspace/a.html", Mulan2WebOrigin.display("https://workspace.mulan2.localhost/a.html"))
        assertEquals("https://example.com/", Mulan2WebOrigin.display("https://example.com/"))
        assertNull(Mulan2WebOrigin.display(null))
    }

    @Test fun `display text rewrites every synthetic origin in free text`() {
        val t = "Navigated to https://workspace.mulan2.localhost/i.html\n[URL Changed] about:blank -> https://Shared.mulan2.localhost/x"
        assertEquals("Navigated to mulan2://workspace/i.html\n[URL Changed] about:blank -> mulan2://shared/x", Mulan2WebOrigin.displayText(t))
        assertEquals("plain https://example.com text", Mulan2WebOrigin.displayText("plain https://example.com text"))
        val evil = "see https://workspace.mulan2.localhost.evil.com/x"
        assertEquals(evil, Mulan2WebOrigin.displayText(evil))
        assertEquals("mulan2://workspace/?q=1", Mulan2WebOrigin.toMulan2("https://workspace.mulan2.localhost?q=1"))
    }

    @Test fun `cors is granted only to another synthetic origin`() {
        assertEquals("https://workspace.mulan2.localhost", Mulan2WebOrigin.corsOrigin("https://workspace.mulan2.localhost"))
        assertNull(Mulan2WebOrigin.corsOrigin("https://evil.com"))
        assertNull(Mulan2WebOrigin.corsOrigin("null"))
        assertNull(Mulan2WebOrigin.corsOrigin(null))
        assertNull(Mulan2WebOrigin.corsOrigin("https://workspace.mulan2.localhost/path"))
    }

    @Test fun `decoded paths that climb out are refused`() {
        assertTrue(Mulan2WebOrigin.isSafePath("/game/models/cube.glb"))
        assertTrue(Mulan2WebOrigin.isSafePath("/a..b/c..txt"))
        assertFalse(Mulan2WebOrigin.isSafePath("/a/../../../data/x"))
        assertFalse(Mulan2WebOrigin.isSafePath("/.."))
        assertFalse(Mulan2WebOrigin.isSafePath("/a\\..\\b"))
        assertFalse(Mulan2WebOrigin.isSafePath("/a\u0000b"))
    }

    @Test fun `shim rewrites absolute mulan2 urls to the same origin form`() {
        val s = Mulan2WebOrigin.FETCH_SHIM
        assertTrue(s.contains("'.mulan2.localhost'"))
        assertTrue(s.contains("window.fetch = function"))
        assertTrue(s.contains("XMLHttpRequest.prototype.open = function"))
        assertEquals(setOf("https://*.mulan2.localhost"), Mulan2WebOrigin.SHIM_ORIGIN_RULES)
    }

    @Test fun `manager is wired to the synthetic origin`() {
        val src = ProductionSources.read("browser/BrowserUseManager.kt")
        val intercept = src.substringAfter("override fun shouldInterceptRequest(").substringBefore("private var mainFrameIsMulan2Web")
        assertTrue(intercept.contains("Mulan2WebOrigin.isWebHost(url.host)"))
        assertTrue(intercept.contains("return interceptMulan2WebRequest(request, url)"))
        val web = src.substringAfter("private fun interceptMulan2WebRequest(").substringBefore("private fun interceptMulan2URL(")
        // A website's page or iframe is refused; only GET/HEAD; never null.
        assertTrue(web.contains("plain(403, \"Forbidden\")"))
        assertTrue(web.contains("plain(405, \"Method Not Allowed\")"))
        assertTrue(web.contains("?: plain(500, \"Internal Error\")"))
        val resolve = src.substringAfter("private fun resolveMulan2File(").substringBefore("private fun ensureMetaViewport")
        assertTrue(resolve.contains("Mulan2WebOrigin.isSafePath(path)"))
        val nav = src.substringAfter("private suspend fun navigate(").substringBefore("private suspend fun navigationMetadata")
        assertTrue(nav.contains("Mulan2WebOrigin.toWeb(normalized) ?: normalized"))
        assertTrue(src.contains("webView.loadUrl(Mulan2WebOrigin.toWeb(normalized) ?: normalized)"))
        // Page-initiated mulan2:// navigations load instead of being dropped.
        val override = src.substringAfter("override fun shouldOverrideUrlLoading(").substringBefore("BrowserExternalSchemeHandler")
        assertTrue(override.contains("Mulan2WebOrigin.toWeb(urlStr ?: \"\")"))
        // Results and the address bar show mulan2://.
        assertTrue(src.contains("Mulan2WebOrigin.displayText(result.text)"))
        assertTrue(src.contains("val shownUrl = Mulan2WebOrigin.display(url)"))
    }
}
