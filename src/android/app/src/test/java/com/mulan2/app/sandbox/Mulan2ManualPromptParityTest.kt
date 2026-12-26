package com.mulan2.app.sandbox

import com.mulan2.app.ProductionSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * [FEAT-261103-02] The system prompt line that discloses /var/mulan2/docs is
 * the same text on iOS, Android and Windows, and sits right after the
 * /var/mulan2 directory list.
 *
 * Another platform's source is checked once it mentions the manual: it must
 * then carry [GOLDEN] verbatim as one string piece (not split across a
 * concatenation), so a reword on any side fails here until all three agree.
 */
class Mulan2ManualPromptParityTest {

    private val GOLDEN =
        "Mulan2 manual: /var/mulan2/docs/ (read-only). For anything about Mulan2 itself — config, providers, models, " +
            "image/voice, env vars, mounts, network, scheduled tasks, deeplinks, Mulan2 CLI commands, or an " +
            "unclear tool error — search it before guessing: rg -il '<keyword>' /var/mulan2/docs ; " +
            "errors: rg -F '<text>' /var/mulan2/docs/errors"

    private val repo: File by lazy {
        var dir: File? = ProductionSources.mainRoot()
        while (dir != null && !File(dir, "src/shared").isDirectory) dir = dir.parentFile
        dir ?: error("repository root not found")
    }

    @Test
    fun `android carries the golden line`() {
        assertEquals(GOLDEN, Mulan2Manual.PROMPT_LINE)
    }

    @Test
    fun `android puts it right after the var-mulan2 directory list`() {
        val vm = ProductionSources.read("ui/chat/ChatViewModel.kt")
        val mounts = vm.indexOf("  /var/mulan2/mounts/<name>/      — User-mounted external folders")
        assertTrue("mounts line not found", mounts >= 0)
        val next = vm.substring(vm.indexOf('\n', mounts) + 1).substringBefore('\n')
        assertEquals("\${com.mulan2.app.sandbox.Mulan2Manual.PROMPT_LINE}", next)
    }

    @Test
    fun `ios and windows say the same thing once they mention the manual`() {
        val sources = mapOf(
            "iOS" to listOf(File(repo, "src/ios/Agent/Chat/AIChatViewModel+SystemPrompt.swift")),
            "Windows" to listOf(File(repo, "src/windows/crates/mulan2-agent/src/chat/prompt.rs")),
        )
        for ((platform, files) in sources) {
            val text = files.filter { it.isFile }.joinToString("\n") { it.readText() }
            if (!text.contains("Mulan2 manual:")) {
                println("$platform prompt does not mention the Mulan2 manual yet; skipped")
                continue
            }
            assertTrue(
                "$platform prompt mentions the Mulan2 manual but not with the shared line verbatim",
                text.contains(GOLDEN),
            )
        }
    }
}
