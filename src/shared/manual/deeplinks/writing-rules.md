# 怎么写 mulan2:// 链接 / writing deep links
keywords: deeplink, 深链接, mulan2://, 链接写法, markdown link, open_terminal, init_command, settings 链接, 设置链接, action 链接, new_chat, 未知路径, percent-encode
kind: deeplink
platform: ios,macos,android,windows
source: src/ios/Shared/DeepLinkRouter.swift, src/ios/Agent/Chat/AIChatViewModel+SystemPrompt.swift, src/android/app/src/main/java/com/mulan2/app/deeplink/DeepLinkHandler.kt, src/windows/crates/mulan2-app/src/main.rs
see_also: deeplinks/routes.md, concepts/mulan2-url-scheme.md

- Write deep links as Markdown links in chat: `[Open Providers](mulan2://settings/providers)`. The user taps them; you cannot "open" them yourself.
- Never pass action links (settings, open_terminal, action, views, share) to browser_use — only resource URLs (`mulan2://workspace/...`) go there.
- Use an exact path from deeplinks/routes.md. Unknown settings paths silently open Settings home.
- Query values must be percent-encoded: `mulan2://open_terminal?init_command=ls%20-la`, `create_note=Used%20by%20XYZ`.
<!--@platform ios,macos,android-->
- Useful ones: `mulan2://settings/environments?create_key=K` (user enters the value), `mulan2://settings/logs?tab=config-audit` (config changes), `mulan2://settings/providers/<instanceId>`, `mulan2://settings/model-groups`, `mulan2://settings/permissions`, `mulan2://action/new_chat`.
<!--@end-->
<!--@platform windows-->
- Useful ones: `mulan2://settings/environments?create_key=K` (user enters the value), `mulan2://settings/logs?tab=config-audit` (config changes), `mulan2://settings/providers`, `mulan2://settings/model-groups`, `mulan2://settings/permissions`, `mulan2://action/new_chat`.
<!--@end-->

## 常见问法
- 怎么给用户一个打开设置的链接 / give the user a link to a setting
- 链接点了打开的是设置首页 / link opens Settings home instead
