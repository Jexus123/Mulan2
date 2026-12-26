# Mulan2 URL Scheme Specification

**Status:** Draft
**Date:** 2026-02-16

## 1. Overview

`mulan2://` is a **session-scoped** unified resource locator for persistent, addressable resources within the Mulan2 ecosystem. It bridges three layers — the AI agent, the iSH Linux shell, and the iOS host app — with a single URL that works in tool results, Markdown rendering, and inter-component references.

**`mulan2://` URLs are inherently session-bound.** Every resolution, read, write, and render operation is performed in the context of the current active session. There is no cross-session resource visibility — a `mulan2://attachments/photo.png` in Session A and the same URL in Session B refer to completely independent files. The agent, the shell, and the UI all see only the resources belonging to the active session.

### Design Principles

1. **Session-scoped**: All resource access is bound to the current session. `mulan2://` URLs are opaque identifiers — they carry no session ID, because they are always resolved against the active session's storage. Cross-session access is neither supported nor exposed.
2. **Agent-first**: Every persistent resource produced by a tool MUST be returned to the model as a `mulan2://` URL so the agent can reference it in subsequent turns.
3. **Render-ready**: The chat UI resolves `mulan2://` URLs inline — images, audio, video, and downloadable files render natively in Markdown.
4. **Bidirectional**: Files written by the shell or the host app are both addressable via the same URL scheme.
5. **Persistent within session**: Resources survive app restarts. Each session's files are isolated in persistent storage and mounted into `/var/mulan2/` on session load.

## 2. URL Format

```
mulan2://<namespace>/<path>
```

| Component     | Description |
|---------------|-------------|
| `mulan2://`    | Scheme. Always lowercase. |
| `<namespace>` | Top-level category (see §3). Mapped to URL host component. |
| `<path>`      | Relative path within the namespace. May include subdirectories. Mapped to URL path component. |

### Examples

```
mulan2://attachments/screenshot.png
mulan2://attachments/photos/vacation/img_001.jpg
mulan2://workspace/report.csv
mulan2://workspace/project/src/main.py
mulan2://offloads/shell_execute_1707000000_abc12345.txt
mulan2://browser/snapshot_1707000000.jpg
```

## 3. Session Model

`mulan2://` is a **session-relative** addressing scheme. The same URL string in different sessions resolves to different physical files.

### 3.1 Why No Session ID in the URL

The URL deliberately omits the session ID:
- The **agent** operates within a single session and has no concept of other sessions.
- The **shell** (`/var/mulan2/`) only ever sees one session's files at a time.
- The **chat UI** renders messages in the context of their owning session.
- Embedding session IDs would leak an implementation detail and create a temptation for cross-session references, which are not supported.

### 3.2 Resolution Context

Every `mulan2://` URL is resolved with an implicit session context:

| Layer | How session context is determined |
|-------|-----------------------------------|
| Agent (tool execution) | `AIChatViewModel.sessionId` — set when the session is loaded |
| Shell (iSH filesystem) | `/var/mulan2/` is mounted from the active session's persistent storage |
| Chat UI (Markdown render) | Messages belong to a session; the renderer resolves against the current session's files |
| Persistent storage | `Library/Mulan2Chat/mulan2/<sessionId>/` — each session has its own directory tree |

### 3.3 Cross-Session Semantics

- **No cross-session reads:** An agent cannot access files from another session. There is no `mulan2://other-session/...` syntax.
- **No cross-session writes:** Writing to `/var/mulan2/` always targets the active session's storage.
- **Session deletion:** When a session is deleted, its entire `Library/Mulan2Chat/mulan2/<sessionId>/` tree is removed. All `mulan2://` URLs from that session become permanently unresolvable.
- **History rendering:** When viewing chat history from a past session, `mulan2://` URLs resolve against that session's persisted files (loaded on session switch).

## 4. Namespaces

### 4.1 `attachments` — Media & Displayable Files

**Purpose:** Images, audio, video, and other media intended for inline display in chat.

| Property | Value |
|----------|-------|
| Linux path | `/var/mulan2/attachments/<path>` |
| Persistent storage | `Library/Mulan2Chat/mulan2/<sessionId>/attachments/<path>` |
| Writable by | Agent (file_write, shell_execute), Host app (saveAttachment), User (input attachments) |
| Inline rendering | Yes — images, audio, video auto-render in Markdown |

**Supported inline media types:**
- Images: `.png`, `.jpg`, `.jpeg`, `.gif`, `.webp`, `.bmp`, `.tiff`, `.svg`
- Audio: `.mp3`, `.m4a`, `.wav`, `.aac`, `.ogg`, `.flac`
- Video: `.mp4`, `.mov`, `.m4v`, `.avi`, `.mkv`, `.webm`

**Markdown usage:**
```markdown
![description](mulan2://attachments/filename.png)
![audio](mulan2://attachments/recording.mp3)
![video](mulan2://attachments/demo.mp4)
```

### 4.2 `workspace` — General Working Files

**Purpose:** Scripts, data files, configuration, project files, and any non-media artifacts the agent creates or the user works with.

| Property | Value |
|----------|-------|
| Linux path | `/var/mulan2/workspace/<path>` |
| Persistent storage | `Library/Mulan2Chat/mulan2/<sessionId>/workspace/<path>` |
| Writable by | Agent (file_write, shell_execute) |
| Inline rendering | No (text link only) |

**Markdown usage:**
```markdown
[report.csv](mulan2://workspace/report.csv)
```

### 4.3 `offloads` — Truncated Tool Outputs

**Purpose:** Automatically saved when a tool result exceeds `maxToolResultLength` (20,000 chars). The agent receives the truncated output plus a reference to the full file.

| Property | Value |
|----------|-------|
| Linux path | `/var/mulan2/offloads/<filename>` |
| Persistent storage | `Library/Mulan2Chat/mulan2/<sessionId>/offloads/<filename>` |
| Writable by | Host app (automatic offload) |
| Inline rendering | No |
| Filename pattern | `<toolName>_<timestamp>_<toolIdPrefix>.txt` |

### 4.4 `browser` — Browser Snapshots (New)

**Purpose:** Screenshots and readable-text extracts from `browser_use` tool actions, addressable for the agent to reference later.

| Property | Value |
|----------|-------|
| Linux path | `/var/mulan2/browser/<filename>` |
| Persistent storage | `Library/Mulan2Chat/mulan2/<sessionId>/browser/<filename>` |
| Writable by | Host app (after browser_use actions) |
| Inline rendering | Yes (images) |

## 5. Path Resolution

### 5.1 `mulan2://` → Linux Path

```
mulan2://<namespace>/<path>  →  /var/mulan2/<namespace>/<path>
```

Extract `host` as namespace, concatenate with `path`:
```swift
let linuxPath = "/var/mulan2/\(url.host!)\(url.path)"
```

### 5.2 Linux Path → Host Filesystem

```
/var/mulan2/<namespace>/<path>  →  <dataPath>/var/mulan2/<namespace>/<path>
```

Where `dataPath` = `~/Documents/alpine-rootfs/data/`.

```swift
func resolveHostPath(_ linuxPath: String) -> URL? {
    guard linuxPath.hasPrefix("/"), !linuxPath.contains("..") else { return nil }
    let relative = String(linuxPath.dropFirst())
    return RootfsManager.shared.dataPath.appendingPathComponent(relative)
}
```

### 5.3 Host Filesystem → Persistent Storage (Session Isolation)

```
<dataPath>/var/mulan2/<namespace>/<path>  →  Library/Mulan2Chat/mulan2/<sessionId>/<namespace>/<path>
```

The iSH-visible directory (`/var/mulan2/`) is a **session-unaware working copy** — a transient mount point that always reflects exactly one session's files. The agent and the shell never see a session ID; they simply read and write `/var/mulan2/`. The host app is responsible for swapping the backing storage on session transitions.

**Session switch lifecycle:**
1. **Harvest** — copy any new/modified files from iSH data → outgoing session's persistent storage (captures shell-written files that haven't been persisted yet)
2. **Clear** — remove all files from the iSH-visible `/var/mulan2/` directory
3. **Mount** — copy all persistent files from the incoming session's storage → iSH-visible `/var/mulan2/`
4. **Register** — ensure all mounted files exist in meta.db so the iSH kernel can access them

**Isolation guarantee:** At no point during this lifecycle are files from two different sessions simultaneously visible under `/var/mulan2/`. The clear-then-mount sequence is atomic from the agent's perspective (it only runs within a session).

### 5.4 meta.db Registration

Every file written to the host filesystem (`dataPath/var/mulan2/...`) MUST be registered in iSH's `meta.db` for the Linux kernel to see it:

- `ensureFakefsMetadata(for: linuxPath, isDirectory: false)` — registers file inode
- `ensureParentDirsInMetaDB(for: linuxPath)` — ensures all ancestor directories exist

## 6. Tool Result Contract

**Core rule:** When a tool action produces or modifies a persistent, addressable resource, the tool result MUST include the `mulan2://` URL so the model can reference it.

### 6.1 `file_write` — Current Behavior & Enhancement

**Current** tool result:
```
Wrote to /var/mulan2/attachments/chart.png (1234 bytes)
```

**Enhanced** tool result for files under `/var/mulan2/`:
```
Wrote to /var/mulan2/attachments/chart.png (1234 bytes)
mulan2_url: mulan2://attachments/chart.png
```

The `mulan2_url` field is appended only when the written path falls under `/var/mulan2/`. This gives the model an explicit, copy-paste-ready URL to embed in Markdown responses.

**Implementation:** In `executeFileWrite`, after a successful write to any path under `/var/mulan2/`:
```swift
// After successful write
var result = "\(action) to \(path) (\(bytesWritten) bytes)"
if path.hasPrefix("/var/mulan2/") {
    let mulan2Path = String(path.dropFirst("/var/mulan2/".count))
    let namespace = mulan2Path.components(separatedBy: "/").first ?? ""
    let rest = String(mulan2Path.dropFirst(namespace.count))
    result += "\nmulan2_url: mulan2://\(namespace)\(rest)"
}
```

### 6.2 `shell_execute` — Post-Scan Enhancement

After a `shell_execute` completes, scan for new or modified files under `/var/mulan2/` and append their `mulan2://` URLs to the tool result.

**Enhanced** tool result:
```
<normal stdout/stderr output>

[mulan2] New files:
  mulan2://attachments/output.png
  mulan2://workspace/results.json
```

**Implementation:** Before and after execution, snapshot the set of files under each `/var/mulan2/` subdirectory. Diff to find new/modified files. Append their URLs.

### 6.3 `browser_use` — Screenshot URLs

When `browser_use` captures a screenshot, save it to `/var/mulan2/browser/` and include the URL in the tool result.

**Enhanced** tool result:
```
Screenshot captured (1280x720)
mulan2_url: mulan2://browser/screenshot_1707000000.jpg
```

### 6.4 Offload References

Already implemented. When tool output exceeds the limit:
```
<truncated output>

[OUTPUT TRUNCATED] Full output (50000 chars) saved to: /var/mulan2/offloads/shell_execute_1707000000_abc12345.txt
Use file_read tool to read the complete output.
```

**Enhancement:** Add `mulan2://` URL for consistency:
```
mulan2_url: mulan2://offloads/shell_execute_1707000000_abc12345.txt
```

### 6.5 User Attachment URLs

When the user attaches an image/file via the input bar and it's saved to `/var/mulan2/attachments/`, the `mulan2://` URL is included in the user message context so the agent knows the file path.

Already implemented via `saveAttachment()` → returns `mulan2://attachments/<filename>`.

## 7. System Prompt Update

The agent system prompt should be updated to document the URL scheme and the tool result contract:

```
Shared directory /var/mulan2/ (bidirectional read/write between shell and app):
  /var/mulan2/attachments/ — Media files (images, audio, video). Display inline with ![desc](mulan2://attachments/filename).
  /var/mulan2/workspace/   — Working files (scripts, data, configs). Link with [name](mulan2://workspace/filename).
  /var/mulan2/offloads/    — Auto-saved large outputs. Read with file_read.
  /var/mulan2/browser/     — Browser screenshots and extracts.

The mulan2:// URL scheme:
  mulan2://attachments/file.png  →  /var/mulan2/attachments/file.png
  mulan2://workspace/data.csv    →  /var/mulan2/workspace/data.csv

When you write files to /var/mulan2/, the tool result includes a mulan2_url you can embed directly in Markdown.
Supported inline types: images (.png/.jpg/.gif/.webp), audio (.mp3/.m4a/.wav), video (.mp4/.mov/.m4v).
For non-media files, use Markdown links: [filename](mulan2://workspace/filename).
```

## 8. Chat UI Rendering

### 8.1 Mulan2ImageProvider (Existing)

The `Mulan2ImageProvider` in `AIChatView.swift` handles all `mulan2://` URLs in Markdown image syntax (`![](mulan2://...)`). It dispatches based on file extension:

- **Image extensions** → `UIImage` with tap-to-fullscreen, retry-on-load (6 attempts, 500ms interval)
- **Audio extensions** → `Mulan2AudioPlayerView` with play/pause, seek, duration
- **Video extensions** → `Mulan2VideoPlayerView` with thumbnail + fullscreen player

### 8.2 Link Rendering (Enhancement)

Markdown links with `mulan2://` scheme (`[name](mulan2://...)`) should be rendered as tappable file chips that:
- Show the filename and a file-type icon
- On tap: open a preview (Quick Look) or share sheet for the file
- Non-media files (`.csv`, `.txt`, `.py`, `.json`, etc.) get a document icon + filename pill

### 8.3 Subdirectory Support

The current `resolveMulan2FileURL` already supports arbitrary path depth:
```swift
// mulan2://attachments/photos/img.jpg → /var/mulan2/attachments/photos/img.jpg
let linuxPath = "/var/mulan2/\(host)\(url.path)"
```

No changes needed for resolution. The persistent storage and mount logic should be extended to handle nested subdirectories (currently only handles flat file lists in `mountMulan2Subdir`).

## 9. Implementation Checklist

### Phase 1: Tool Result URLs
- [ ] `file_write`: Append `mulan2_url:` when path is under `/var/mulan2/`
- [ ] `shell_execute`: Scan for new/modified files under `/var/mulan2/` after execution, append URLs
- [ ] `offloadToolOutput`: Append `mulan2_url:` to truncation notice
- [ ] Update system prompt with full URL scheme documentation

### Phase 2: Browser Namespace
- [ ] Add `browser` namespace directories to session mount/persist logic
- [ ] Save browser screenshots to `/var/mulan2/browser/` with `mulan2://` URL in tool result
- [ ] Add `browser` directory to `mountMulan2Subdir` calls

### Phase 3: Enhanced Rendering
- [ ] Implement tappable file chip for `mulan2://` links (non-image Markdown links)
- [ ] Quick Look / share sheet integration for non-media files
- [ ] Recursive subdirectory support in `mountMulan2Subdir` (currently flat)

### Phase 4: Workspace Awareness
- [ ] `file_read`: When reading from `/var/mulan2/`, include `mulan2_url:` in result
- [ ] Consider `mulan2://` URL auto-complete or suggestion in agent context

## 10. Security Considerations

- **Session isolation**: The agent and shell MUST only access the active session's resources. The mount/unmount lifecycle (§5.3) enforces this at the filesystem level. No API or filesystem path exposes another session's data.
- **Path traversal**: `resolveHostPath` rejects paths containing `..`. Maintain this.
- **Namespace validation**: Only known namespaces (`attachments`, `workspace`, `offloads`, `browser`) should be accepted. Reject unknown namespaces.
- **No session ID in URLs**: Session IDs are never exposed in `mulan2://` URLs, tool results, or system prompts. This prevents the agent from attempting cross-session references.
- **File size limits**: Large files in `/var/mulan2/attachments/` could consume device storage. Consider per-session quotas (future).
- **meta.db integrity**: Always register files in meta.db atomically. Current implementation handles this correctly.
