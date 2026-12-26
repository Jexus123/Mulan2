package com.mulan2.app.sandbox.offload

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Review 2026-09-23 — guards eff4ac95f (T-android-a11y-screenshot-mount) for a
 * sub-agent / helper that shares its parent's workspace (T-p2-shared-workspace).
 *
 * For a helper, ExecutionCoordinator binds `/var/mulan2/attachments` to the
 * PARENT's `mulan2-sessions/<parent>/attachments` (fsSessionId), but exports
 * `MULAN2_CHAT_SESSION_ID=<helper id>` (dispatchSessionId). The a11y handler
 * resolves the screenshot directory from that env id, so the PNG is written to
 * `mulan2-sessions/<helper>/attachments/screenshots/`, while the returned path
 * `/var/mulan2/attachments/screenshots/a11y_<ts>.png` is looked up by the
 * helper's shell (parent mount) and by ReadImageTool (called with fsSessionId =
 * parent). Neither finds it: the exact "File not found" eff4ac95f fixed for the
 * main chat comes back for every helper.
 *
 * Invariant: the id the handler resolves `/var/mulan2/attachments` with must be
 * the id whose attachments directory the guest has mounted.
 */
class Review0923A11yHelperSessionTest {

    private fun src(path: String): String {
        val f = File(path)
        assertTrue("missing ${f.absolutePath}", f.exists())
        return f.readText()
    }

    private val coord by lazy { src("src/main/java/com/mulan2/app/sandbox/ExecutionCoordinator.kt") }
    private val a11y by lazy { src("src/main/java/com/mulan2/app/sandbox/offload/AccessibilityOffloadHandler.kt") }
    private val vm by lazy { src("src/main/java/com/mulan2/app/ui/chat/ChatViewModel.kt") }

    @Test
    fun `premise - helpers read images and mount dirs by the parent's id`() {
        // [PAR-261111-04] the same rule, now through ContextOffload.sandboxOwner (parent first).
        assertTrue(vm.contains("ContextOffload.sandboxOwner(helperConfig?.parentSessionId, activeSessionId)"))
        assertTrue(vm.contains("ReadImageTool.execute(argsJson, fsSessionId, context)"))
        assertTrue(coord.contains("buildSessionBindMounts(fsSessionId ?: sessionId)"))
    }

    @Test
    fun `BUG the screenshot directory is resolved with the mounted session id`() {
        // Currently: env carries the dispatch (helper) id, and the handler
        // resolves attachments with it. Either the coordinator must export the
        // fs session id (e.g. MULAN2_FS_SESSION_ID) and the handler prefer it, or
        // the handler must map a helper id to its parent before resolving.
        val envIsDispatchId = coord.contains("sessionId = sessionId,") &&
            !coord.contains("MULAN2_FS_SESSION_ID")
        val handlerKeysOnEnvId = a11y.contains("uiSub(args, request.sessionId)") &&
            a11y.contains("resolveSessionHostPath(it, VAR_MULAN2_ATTACHMENTS, context)")
        assertFalse(
            "a helper's a11y screenshot lands in the helper's own attachments dir, " +
                "which neither its shell nor read_image can see",
            envIsDispatchId && handlerKeysOnEnvId,
        )
    }
}
