# Licensing — Mulan2

**Owner direction (26 Dec 2026): Mulan2 code authored for this fork is
MIT-licensed, and the full app stays complete.** No feature, sandbox, media,
or networking component has been deleted or stubbed out for licensing
reasons. This file is the audit behind that decision: what is MIT, what is
not, and what a *fully* MIT distribution would additionally require.

## The short version

- [LICENSE](LICENSE) (MIT, Copyright (c) 2026 Fedrick Uchechukwu Favour)
  covers code authored for the Mulan2 fork.
- Upstream [OpenMinis](https://github.com/OpenMinis/OpenMinis) application
  code remains under GPL-3.0. The full upstream text is preserved verbatim
  in [LICENSES/GPL-3.0.txt](LICENSES/GPL-3.0.txt). Only a work's copyright
  holders can relicense it — editing a LICENSE file cannot turn other
  authors' GPL code into MIT code.
- Bundled/linked third-party components keep their own licences. The full
  inventory is in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md); the
  per-component audit is below.
- So today the repository is **compliantly mixed-licensed**: MIT for fork
  code, GPL/LGPL/permissive terms preserved for everything else. Calling a
  distribution of the combined app "MIT licensed" without qualification
  would be inaccurate.

## Audit by layer

### 1. Mulan2 fork-authored code — MIT

The fork's own commits (the OpenMinis → Mulan2 rename, the iOS test
allowlist fix, the Linux CI workflow, and future fork work) may be licensed
MIT by their author. [LICENSE](LICENSE) is the unmodified MIT text for
this layer, and [NOTICE](NOTICE) records the scope.

### 2. Upstream OpenMinis application code — GPL-3.0 (blocker)

Base commit `91901db` (OpenMinis v1.16) carries a GPL-3.0 root LICENSE,
with upstream authors including Ethan Wang / OpenMinis contributors. That
code — the iOS and Android apps in `src/` — is therefore **not** MIT, and
the fork author cannot relicense it alone. Making this layer MIT would
require written relicensing permission from every upstream copyright
holder, or replacing the upstream code wholesale.

### 3. Native components the app links or bundles — kept complete

| Component | Licence | MIT status |
|---|---|---|
| iSH ARM64 fork (`deps/ish` submodule, iOS sandbox) | GPL-3.0 (+ App Store exception in its own repo) | **Blocker** — copyleft, linked into the iOS app |
| PRoot fork (`deps/proot` submodule, Android sandbox) | GPL-2.0 | **Blocker** — copyleft |
| Termux proot ELF loaders (vendored `libproot-loader*.so`) | GPL-2.0 | **Blocker** — shipped binaries |
| Alpine rootfs (downloaded at build) + AOJITRestore APKs (vendored) | BusyBox/ssl_client GPL-2.0; musl MIT | **Blocker** in the shipped rootfs |
| FFmpeg 6.1.2 (built `--enable-libmp3lame`, LGPL config) | LGPL-2.1-or-later | Not MIT — weak copyleft; keep LGPL build, notices, relinkability |
| LAME 3.100 (vendored `deps/lame-3.100`, incl. its `COPYING`/`LICENSE`) | LGPL-2.0-or-later | Not MIT — weak copyleft |
| talloc (vendored `deps/talloc`, required by PRoot) | LGPL-3.0-or-later | Not MIT — weak copyleft |
| rclone v1.75.0 (`deps/rclone-mobile`) | MIT, but Go deps include MPL-2.0 and LGPL-3.0 (`cloudsoda/sddl` via SMB) | Not fully MIT as linked |
| Tailscale v1.94.2 + wireguard-go + gVisor | BSD-3-Clause / MIT / Apache-2.0 | Permissive — MIT-compatible with notices |

### 4. App libraries and bundled assets — MIT-compatible (notices retained)

iOS Swift packages (SwiftAnthropic, SwiftMath, RealTimeCutVADLibrary —
MIT; swift-cmark — BSD-2-Clause; Apple/Swift Server packages — Apache-2.0;
bundled ONNX Runtime/WebRTC/Silero — MIT/BSD-3-Clause/MIT), Android Gradle
libraries (AndroidX, OkHttp, Coil, kotlinx, ACRA — Apache-2.0; Shizuku,
RealTimeCutVADLibraryForAndroid — MIT), and bundled assets (KaTeX,
cppjieba + dictionaries, models.dev snapshot, tiktoken ranks — all MIT)
are permissive and can coexist with an MIT top-level licence **for the
code that depends on them**, provided their copyright/permission notices
are kept. Test-only dependencies (e.g. JUnit EPL-1.0) are not shipped in
the app but remain in the repository's test graph. Details and versions:
[THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).

## Completeness-versus-licence trade-offs (explicit)

1. **Keep the full app (chosen).** iSH, PRoot, the Alpine/BusyBox rootfs,
   FFmpeg/LAME, talloc, and rclone all stay exactly as upstream built
   them: the Linux sandbox, shell, media handling, and backup features
   work complete. The price is honest mixed licensing — MIT covers fork
   code only, and *distributing* the combined app must comply with the
   GPL/LGPL terms for those components (notices, source availability for
   the GPL parts, LGPL relinkability). While the repo is private and the
   build is for personal use, no conveyance duties are triggered.
2. **Strip or stub the copyleft pieces.** Removing iSH/PRoot/BusyBox (and
   working around FFmpeg/LAME/talloc) would leave a cleaner MIT story
   for what remains — by deleting the on-device Linux sandbox that is
   the core of the product. There is no drop-in permissive replacement
   for iSH on iOS or PRoot on Android in this tree. Owner instruction
   rules this out: completeness wins.
3. **Relabel only.** Leaving a bare MIT LICENSE while deleting GPL
   notices would look "fully MIT" and be non-compliant (upstream GPL
   code and components would be misrepresented). Rejected.
4. **Permission route.** The only way to keep the app complete *and*
   license the whole distribution MIT is written relicensing permission
   from the OpenMinis copyright holders (and, for a bundled binary, the
   GPL component holders — impractical for aggregate sets like a Linux
   rootfs). Not pursued unless the owner decides to distribute publicly
   under MIT-only terms.

## Compliance checklist applied in this repository

- [x] MIT [LICENSE](LICENSE) retained verbatim for fork-authored code,
      with scope recorded in [NOTICE](NOTICE) and this file.
- [x] Upstream GPL-3.0 text restored verbatim at
      [LICENSES/GPL-3.0.txt](LICENSES/GPL-3.0.txt) (from upstream base
      commit `91901db`) — the earlier MIT-only LICENSE edit no longer
      hides it.
- [x] [README.md](README.md) restored from the rebranded fork version
      (`41f7604`, replacing the one-line web edit) with its license
      section corrected to the scoped statement above.
- [x] [BUILDING.md](BUILDING.md), [CONTRIBUTING.md](CONTRIBUTING.md), and
      [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) aligned: no
      longer claim the whole combined work is simply "GPLv3" **or**
      simply "MIT"; both layers are named.
- [x] Vendored notices untouched (`deps/lame-3.100/COPYING`/`LICENSE`,
      cppjieba `LICENSE` files, submodule URLs in `.gitmodules`).
- [x] **No source, feature, dependency, or build script deleted or
      stubbed.** Diff is documentation/licence files only; `src/`,
      `deps/` build scripts, submodules, and app targets are unchanged.

## Before any public distribution

Decide deliberately: distribute the combined app under GPL terms for the
GPL parts (with MIT for fork code), pursue holder permissions for a
fully-MIT release, or fund permissive replacements for the sandbox
stack. Until then, do not describe the combined app as "MIT licensed"
without the scope qualification in this file.
