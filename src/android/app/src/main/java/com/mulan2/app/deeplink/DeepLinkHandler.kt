package com.mulan2.app.deeplink

import android.net.Uri
import com.mulan2.app.ui.navigation.Routes

/**
 * Parses mulan2:// deep link URIs into navigation actions.
 *
 * Supported routes (matching iOS):
 *   mulan2://share                              → open share flow
 *   mulan2://views/alarm                        → open alarm list
 *   mulan2://open_terminal?init_command=...      → open terminal with command
 *   mulan2://session/<id>                        → open specific session
 *   mulan2://sessions/<id>                       → the same (what iOS and mulan2-sessions-cli print)
 *   mulan2://settings                            → Settings home
 *   mulan2://settings/providers                  → Provider list
 *   mulan2://settings/providers/<instanceId>     → Provider detail
 *   mulan2://settings/model-groups               → Model Groups (incl. Agent Loop section)
 *   mulan2://settings/model-groups/<groupId>     → Model Group detail
 *   mulan2://settings/usage                      → Token usage
 *   mulan2://settings/skills                     → Skills management
 *   mulan2://settings/mcp-servers[/<name>]       -> MCP Integrations
 *   mulan2://settings/memory                     → Memory management
 *   mulan2://settings/storage                    → Storage management
 *   mulan2://settings/mount-external             → Mount External Folders list
 *   mulan2://settings/mounts                     → alias for mount-external
 *   mulan2://settings/shared-folders             → Shared Folders list (T235)
 *   mulan2://settings/shared_folders             → alias for shared-folders
 *   mulan2://settings/logs                       → Log management
 *   mulan2://settings/appearance                 → Appearance
 *   mulan2://settings/background                 → Background settings
 *   mulan2://settings/about                      → About
 *   mulan2://settings/permissions                → Permissions
 *   mulan2://settings/environments[?create_key=...&create_value=...&create_note=...]
 *                                               → Environment variables
 *   mulan2://settings/rootfs                     → Rootfs management (mirror config lives here)
 *   mulan2://settings/mirrors                    → alias for rootfs (mirrors live inside Rootfs UI)
 *
 * Unknown settings paths fall back to Settings home rather than
 * Unknown — matches iOS's "best-effort land somewhere reasonable"
 * behavior so an LLM-generated link can never strand the user.
 *
 * Resource-class URIs (`mulan2://workspace/...`, `mulan2://skills/...`,
 * etc.) are intentionally NOT handled here — they resolve to on-disk
 * files and go through `ChatLinkResolver` at the chat-view layer. This
 * parser only handles *navigation* targets that change the app's top-
 * level screen.
 */
sealed class DeepLinkAction {
    data object OpenShare : DeepLinkAction()
    data object OpenAlarmList : DeepLinkAction()
    data class OpenTerminal(val initCommand: String?) : DeepLinkAction()
    data class CreateEnvironmentVariable(val key: String, val value: String, val note: String) : DeepLinkAction()
    data object OpenPermissionSettings : DeepLinkAction()
    data class OpenSession(val sessionId: String) : DeepLinkAction()

    /**
     * App-icon long-press quick actions (mirrors iOS QuickActionRouter).
     *
     *  - [NewChat] — plain new draft chat
     *  - [NewVoiceChat] — new chat + auto-trigger voice input mic on first compose
     *  - [NewCameraChat] — new chat + auto-launch camera attachment on first compose
     *
     * Encoded as `mulan2://action/<name>` so the static shortcuts XML can
     * point to them via plain Intent.data without any custom extras —
     * matches the existing mulan2:// deep-link conventions.
     */
    data object NewChat : DeepLinkAction()
    data object NewVoiceChat : DeepLinkAction()
    data object NewCameraChat : DeepLinkAction()

    /**
     * T183: any settings screen reachable by route string. Extends the
     * sealed family so consumers don't have to learn 14 new case types
     * — they `safeNavigate(action.route)` and the route table in
     * [com.mulan2.app.ui.navigation.Routes] does the rest. Routes
     * with arguments (provider detail, model-group detail) carry the
     * already-formatted route ("provider/<id>", "model_group/<id>").
     */
    data class OpenSettingsScreen(val route: String) : DeepLinkAction()

    /**
     * Launch the in-chat HTML preview, fullscreen, for a pinned home-screen
     * shortcut.
     *
     * Encoded as `mulan2://session/<sessionId>/<resource-path>` —
     * [sessionId] selects which chat to land in; [resourcePath] is the
     * resource path under `/var/mulan2/` (e.g. `/browser/snake.html`).
     * [title] is the cached page title at pin time, used as the fallback
     * while WebView re-reports its own.
     */
    data class OpenHtmlPreview(
        val sessionId: String,
        val resourcePath: String,
        val title: String,
    ) : DeepLinkAction()

    data object Unknown : DeepLinkAction()
}

object DeepLinkHandler {
    fun parse(uri: Uri?): DeepLinkAction {
        if (uri == null || uri.scheme != "mulan2") return DeepLinkAction.Unknown
        val host = uri.host ?: return DeepLinkAction.Unknown
        val path = uri.path.orEmpty()

        return when (host) {
            "share" -> DeepLinkAction.OpenShare
            "views" -> when (path) {
                "/alarm" -> DeepLinkAction.OpenAlarmList
                else -> DeepLinkAction.Unknown
            }
            "open_terminal" -> DeepLinkAction.OpenTerminal(
                initCommand = uri.getQueryParameter("init_command")
            )
            // Quick-actions surface (app-icon long-press). Path drives which
            // pending action ChatScreen consumes on first compose. Mirrors iOS
            // QuickActionRouter.swift action ids 1:1.
            "action" -> when (path.removePrefix("/")) {
                "new_chat" -> DeepLinkAction.NewChat
                "voice_chat" -> DeepLinkAction.NewVoiceChat
                "camera_chat" -> DeepLinkAction.NewCameraChat
                else -> DeepLinkAction.Unknown
            }
            "settings" -> parseSettingsPath(uri)
            // [FIX-261126-03] `sessions` too: iOS and mulan2-sessions-cli write
            // mulan2://sessions/<id>. Unknown here, a link tapped in a reply fell
            // through ChatLinkResolver to the file lookup and the id was shown
            // as a missing file.
            "session", "sessions" -> {
                // mulan2://session/<sessionId>                → OpenSession
                // mulan2://session/<sessionId>/<resource-path> → OpenHtmlPreview
                val segments = path.removePrefix("/")
                    .split('/')
                    .filter { it.isNotEmpty() }
                val sid = segments.firstOrNull()
                when {
                    sid.isNullOrBlank() -> DeepLinkAction.Unknown
                    segments.size == 1 -> DeepLinkAction.OpenSession(sid)
                    else -> {
                        val resourcePath = "/" + segments.drop(1).joinToString("/")
                        val title = uri.getQueryParameter("title").orEmpty()
                        DeepLinkAction.OpenHtmlPreview(sid, resourcePath, title)
                    }
                }
            }
            else -> DeepLinkAction.Unknown
        }
    }

    /**
     * T183: walk a `mulan2://settings/<path>` URI to the right NavHost
     * route. Two cases stay distinct:
     *
     *  - `environments?create_key=…` — keeps the dedicated
     *    [DeepLinkAction.CreateEnvironmentVariable] case because the
     *    target screen needs the parameters wired through
     *    `DeepLinkCoordinator.setPendingEnvVarCreate`.
     *  - `permissions` — keeps [DeepLinkAction.OpenPermissionSettings]
     *    so existing dispatch logic stays unchanged.
     *
     * Everything else funnels through [DeepLinkAction.OpenSettingsScreen]
     * carrying a route string from [Routes]. Unknown paths land on
     * Settings home rather than [DeepLinkAction.Unknown] so an LLM-
     * generated link can never strand the user; iOS does the same.
     */
    private fun parseSettingsPath(uri: Uri): DeepLinkAction {
        val path = uri.path?.trimStart('/').orEmpty()
        if (path.isEmpty()) return DeepLinkAction.OpenSettingsScreen(Routes.SETTINGS)
        val segments = path.split('/').filter { it.isNotEmpty() }
        val head = segments.firstOrNull() ?: return DeepLinkAction.OpenSettingsScreen(Routes.SETTINGS)
        val arg = segments.getOrNull(1)?.takeIf { it.isNotBlank() }

        return when (head) {
            "providers" ->
                if (arg != null) DeepLinkAction.OpenSettingsScreen(Routes.providerDetail(arg))
                else DeepLinkAction.OpenSettingsScreen(Routes.PROVIDER_LIST)
            "model-groups", "model_groups" ->
                if (arg != null) DeepLinkAction.OpenSettingsScreen(Routes.modelGroupDetail(arg))
                else DeepLinkAction.OpenSettingsScreen(Routes.MODEL_GROUPS)
            "usage", "usage-stats", "usage_stats" ->
                DeepLinkAction.OpenSettingsScreen(Routes.USAGE_STATS)
            "skills" -> DeepLinkAction.OpenSettingsScreen(Routes.SKILLS)
            // [FEAT-261129-01] (Mulan2#629) Settings > MCP Integrations, the
            // path the system prompt names. `mcp-servers/<name>` lands on the
            // same list: the screen has no per-server route yet.
            "mcp-servers", "mcp_servers", "mcp" -> DeepLinkAction.OpenSettingsScreen(Routes.MCP)
            // [PAR-261116-01] Settings > Soul, as on iOS; the user's picture in a chat leads here.
            "soul" -> DeepLinkAction.OpenSettingsScreen(Routes.SOUL)
            "system-permissions" -> DeepLinkAction.OpenSettingsScreen(Routes.SYSTEM_PERMISSIONS)
            "memory" -> DeepLinkAction.OpenSettingsScreen(Routes.MEMORY)
            // [T-p2-agent-settings] Settings › Agents; scheduled tasks list.
            "agents" -> DeepLinkAction.OpenSettingsScreen(Routes.AGENTS)
            "scheduled", "scheduled-tasks", "scheduled_tasks" -> DeepLinkAction.OpenSettingsScreen(Routes.SCHEDULED_TASKS)
            "storage" -> DeepLinkAction.OpenSettingsScreen(Routes.STORAGE)
            "mount-external", "mount_external", "mounts", "mounted-folders", "mounted_folders" ->
                DeepLinkAction.OpenSettingsScreen(Routes.MOUNTED_FOLDERS)
            "shared-folders", "shared_folders" ->
                DeepLinkAction.OpenSettingsScreen(Routes.SHARED_FOLDERS)
            "logs" -> {
                // Optional ?tab=… selects the segmented control on the
                // Logs screen. Currently recognized: "logs" (default),
                // "config-audit". Pushed onto DeepLinkCoordinator so the
                // screen can read it on appear and clear. Mirrors iOS
                // DeepLinkRouter.handleSettings logs handling.
                DeepLinkCoordinator.setPendingLogsTab(uri.getQueryParameter("tab"))
                DeepLinkAction.OpenSettingsScreen(Routes.LOGS)
            }
            "appearance" -> DeepLinkAction.OpenSettingsScreen(Routes.APPEARANCE)
            "background" -> DeepLinkAction.OpenSettingsScreen(Routes.BACKGROUND)
            "about" -> DeepLinkAction.OpenSettingsScreen(Routes.ABOUT)
            // [FEAT-261115-03] mulan2://settings/ext/<id>: a section another module
            // registered (com.mulan2.app.ext.SettingsExtensions). An id nobody
            // registered - every id, in this repository - opens the Settings home.
            "ext" ->
                if (arg != null && com.mulan2.app.ext.SettingsExtensions.find(arg) != null) {
                    DeepLinkAction.OpenSettingsScreen(Routes.settingsExtension(arg))
                } else {
                    DeepLinkAction.OpenSettingsScreen(Routes.SETTINGS)
                }
            "network" -> DeepLinkAction.OpenSettingsScreen(Routes.NETWORK)
            // [FEAT-261021-04] Same paths and aliases as iOS DeepLinkRouter.
            "tailscale" -> DeepLinkAction.OpenSettingsScreen(Routes.NETWORK_TAILSCALE)
            "proxy", "proxies" -> {
                // ?id=<proxy id> opens that proxy's editor (iOS FIX-261019-30).
                uri.getQueryParameter("id")?.takeIf { it.isNotBlank() }
                    ?.let { com.mulan2.app.network.NetworkHub.pendingProxyEditor.value = it }
                DeepLinkAction.OpenSettingsScreen(Routes.NETWORK_PROXIES)
            }
            "dns", "container-dns", "container_dns" -> DeepLinkAction.OpenSettingsScreen(Routes.CONTAINER_DNS)
            "permissions" -> DeepLinkAction.OpenPermissionSettings
            // mirrors live as a section inside Rootfs management — no
            // standalone destination, so route both /mirrors and /rootfs
            // there. The user lands on the same screen; mirror config is
            // visible as the "Mirrors" section inside.
            "mirrors", "rootfs", "rootfs-management", "rootfs_management" ->
                DeepLinkAction.OpenSettingsScreen(Routes.ROOTFS_MANAGEMENT)
            "environments" -> {
                // iOS parity (AIChatView.swift L1407-1411): only `create_key`
                // is required. Missing `create_value`/`create_note` default
                // to empty string so a link like
                //   mulan2://settings/environments?create_key=GH_TOKEN&create_value=
                // (where `create_value=` is present-but-blank) still opens
                // the prefilled form. Without create_key, plain navigation
                // to the Env Vars list.
                val key = uri.getQueryParameter("create_key")
                if (!key.isNullOrEmpty()) {
                    DeepLinkAction.CreateEnvironmentVariable(
                        key = key,
                        value = uri.getQueryParameter("create_value") ?: "",
                        note = uri.getQueryParameter("create_note") ?: "",
                    )
                } else {
                    DeepLinkAction.OpenSettingsScreen(Routes.ENV_VARS)
                }
            }
            // Unknown path — land on Settings home rather than failing,
            // so the user can find what they wanted by browsing.
            else -> DeepLinkAction.OpenSettingsScreen(Routes.SETTINGS)
        }
    }
}
