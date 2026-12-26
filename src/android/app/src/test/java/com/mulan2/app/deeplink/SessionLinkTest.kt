package com.mulan2.app.deeplink

import android.net.Uri
import com.mulan2.app.ui.chat.ChatLinkAction
import com.mulan2.app.ui.chat.ChatLinkResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [FIX-261126-03] A chat link opens its chat whether it is written
 * `mulan2://session/<id>` or `mulan2://sessions/<id>` (the form iOS and
 * mulan2-sessions-cli print). `sessions` used to be unknown to the parser, so
 * a link tapped in a reply was looked up as a file named after the id.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SessionLinkTest {

    private val id = "70D1E141-4743-4d89-B2FD-b1c09065e09a"

    private fun parse(link: String) = DeepLinkHandler.parse(Uri.parse(link))

    @Test
    fun `session and sessions both open the chat, with the id as written`() {
        assertEquals(DeepLinkAction.OpenSession(id), parse("mulan2://session/$id"))
        assertEquals(DeepLinkAction.OpenSession(id), parse("mulan2://sessions/$id"))
        assertEquals(DeepLinkAction.OpenSession(id), parse("mulan2://sessions/$id/"))
        assertEquals(DeepLinkAction.OpenSession(id), parse("mulan2://sessions/$id?from=cli"))
    }

    @Test
    fun `the id is the first path segment, and a resource after it still lands in that chat`() {
        for (host in listOf("session", "sessions")) {
            val a = parse("mulan2://$host/$id/browser/page.html?title=Page")
            assertEquals(DeepLinkAction.OpenHtmlPreview(id, "/browser/page.html", "Page"), a)
        }
    }

    @Test
    fun `without an id nothing is opened`() {
        assertEquals(DeepLinkAction.Unknown, parse("mulan2://sessions"))
        assertEquals(DeepLinkAction.Unknown, parse("mulan2://sessions/"))
        assertEquals(DeepLinkAction.Unknown, parse("mulan2://session/"))
    }

    /** Replies, the Mulan2 Computer panel, file previews and floating windows all classify through this. */
    @Test
    fun `a chat link in a reply is an app link, not a file of the session`() {
        for (link in listOf("mulan2://session/$id", "mulan2://sessions/$id")) {
            val action = ChatLinkResolver.resolve(link, sessionId = "current-chat")
            assertTrue("$link -> $action", action is ChatLinkAction.DeepLink)
            assertEquals(DeepLinkAction.OpenSession(id), (action as ChatLinkAction.DeepLink).action)
        }
    }
}
