# CLI 通用规则与坑 / CLI rules and gotchas
keywords: CLI, 命令, command, Mulan2 CLI commands, unknown option, 未知参数, --help, -h, --compact, -q, quiet, JSON 输出, exit code, 退出码, stderr, mulan2-open, 权限, permission, not_available, 1000 字符
kind: cli
platform: ios,macos,android,windows
source: src/ios/NativeOffloads/NativeOffloadUtils.m, src/ios/default_mount/usr/local/bin/mulan2-open, src/ios/Shared/Platform/PlatformCapabilities.swift, src/android/app/src/main/java/com/mulan2/app/sandbox/offload/OffloadKnownOptions.kt, src/windows/crates/mulan2-agent/src/offload/mulan2_cmds
see_also: cli/_map.md, errors/config-errors.md, platforms.md

<!--@platform ios,macos,windows-->
- `--help` / `-h` is the source of truth for options. Help is printed to stderr (exit 0); there is no per-subcommand help, `cmd sub --help` shows the whole help.
<!--@end-->
<!--@platform android-->
- `--help` / `-h` is the source of truth for options. Help is printed to stdout.
<!--@end-->
<!--@platform ios,macos-->
- Unknown options are rejected, not ignored. Text: `unknown option: <opt> (<hint>).` then `<cmd> accepts <list>` (or `<cmd> takes no options besides --compact / --quiet / --help.`). Fix the call from the list; do not retry the same option.
<!--@end-->
<!--@platform android-->
- Unknown options are rejected, not ignored. Text: `unknown option: <opt>. <cmd> accepts <list>` (or `<cmd> takes no options`). Fix the call from the list; do not retry the same option.
<!--@end-->
- Output is JSON. `--compact` minifies, `-q` / `--quiet` prints data only.
<!--@platform ios,macos-->
- `mulan2-open --help` prints a short usage (exit 0); without arguments it prints the usage and exits 1. `--float` asks for a floating window (iOS: a web page, image, video or audio file; macOS: a floating panel for a web page or image; anything else opens as usual).
<!--@end-->
<!--@platform android,windows-->
- `mulan2-open` has no --help: `mulan2-open --help` prints `mulan2-open: not a URL or chat resource, ignoring: --help` and exits 0. Without arguments it prints usage and exits 1.
<!--@end-->
- `mulan2-mcp-cli --help` prints to stdout.
- Prefixes: <!--@platform ios,macos-->`apple-*` system features<!--@end--><!--@platform android-->`android-*` system features<!--@end--><!--@platform windows-->`windows-*` system features<!--@end-->, `mulan2-*` Mulan2 itself (cli/_map.md). A command not listed there does not exist here (`command not found`).
<!--@platform macos-->
- An `apple-*` command with no page in cli/ (it exists on iPhone, not on the Mac) answers every call, incl. --help, with a `not_available` JSON.
<!--@end-->
<!--@platform ios,macos-->
- `mulan2-debug`: Release builds have only `mulan2-debug logs`.
<!--@end-->
<!--@platform windows-->
- `mulan2-debug`: only `mulan2-debug logs`.
<!--@end-->
- shell_execute commands must stay under 1000 characters: write a script with file_write, then run it.
- Long commands like image generation can take minutes: give shell_execute a large timeout (e.g. 600).
- If a command is refused for permission, the user controls it in Settings → Permissions (`mulan2://settings/permissions`).

## 常见问法
- 命令报 unknown option 怎么办 / command says unknown option
- 怎么看命令的参数 / how do I see a command's options
- mulan2-open --help 没反应 / mulan2-open --help prints nothing useful
