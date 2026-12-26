import Foundation

// BEGIN Mulan2QuickAction
/// [T-deeplink-quick-action] The Quick Actions, by the name `mulan2://action/<name>`
/// uses for them (Mulan2#446). Same names as Android's DeepLinkHandler, so
/// one Shortcut "Open URL" action works on both platforms.
enum Mulan2QuickAction: String, CaseIterable {
    case newChat = "new_chat"
    case voiceChat = "voice_chat"
    case cameraChat = "camera_chat"

    /// The action named by a `mulan2://action/<name>` URL's path, or nil.
    /// Surrounding slashes are tolerated; anything else (unknown names, other
    /// case, extra segments) is not an action, as on Android.
    static func fromActionPath(_ path: String) -> Mulan2QuickAction? {
        Mulan2QuickAction(rawValue: path.trimmingCharacters(in: CharacterSet(charactersIn: "/")))
    }
}
// END Mulan2QuickAction

/// One-shot action consumed by `AIChatView` when a new chat opens from
/// a Home Screen shortcut.
enum ChatLaunchAction: Equatable {
    case startVoice
    case openCamera
}
