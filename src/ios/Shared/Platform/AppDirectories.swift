import Foundation

/// The app's data directories, on iOS and macOS. Use these instead of
/// `FileManager.default.urls(for:in:)` / `NSHomeDirectory()` in shared code.
///
/// iOS: the same URLs as before (the app sandbox). macOS: one root,
/// ~/Library/Application Support/<bundle id>/, laid out like the iOS sandbox
/// (Documents/, Library/, Library/Application Support/); caches in
/// ~/Library/Caches/<bundle id>/. Never the user's own ~/Documents.
/// The paths come from Mulan2AppDirectories.m, which Objective-C code calls
/// directly.
enum AppDirectories {
    /// iOS `.documentDirectory`.
    static var documents: URL { URL(fileURLWithPath: Mulan2DocumentsDirectory(), isDirectory: true) }
    /// iOS `.libraryDirectory`.
    static var library: URL { URL(fileURLWithPath: Mulan2LibraryDirectory(), isDirectory: true) }
    /// iOS `.applicationSupportDirectory`.
    static var applicationSupport: URL { URL(fileURLWithPath: Mulan2ApplicationSupportDirectory(), isDirectory: true) }
    /// iOS `.cachesDirectory`.
    static var caches: URL { URL(fileURLWithPath: Mulan2CachesDirectory(), isDirectory: true) }
    /// iOS `NSHomeDirectory()` (the sandbox root); macOS the data root.
    static var home: String { Mulan2HomeDirectory() }

    /// The App Group container (`group.com.mulan2.app`). iOS: the system's
    /// group container, unchanged. macOS: <root>/AppGroup - the native app has
    /// no app group, and ~/Library/Group Containers/group.com.mulan2.app
    /// belongs to the iPad app installed on the same Mac, whose data must not
    /// be read or written here.
    static func appGroupContainer(_ groupID: String) -> URL? {
        #if os(iOS)
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: groupID)
        #else
        let url = URL(fileURLWithPath: Mulan2HomeDirectory(), isDirectory: true)
            .appendingPathComponent("AppGroup", isDirectory: true)
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
        #endif
    }

    /// Non-optional app-group container for call sites that must produce a
    /// URL unconditionally (the FileProvider roots, the launch migration).
    /// When the group container is unavailable — e.g. a dev/simulator build
    /// without the app-group entitlement, where `containerURL(...)` returns
    /// nil — falls back to the app's own Application Support directory so
    /// launch cannot crash on a force-unwrap. Entitled builds return the
    /// real group container, unchanged.
    static func appGroupContainerOrFallback(_ groupID: String) -> URL {
        appGroupContainer(groupID) ?? applicationSupport
    }
}
