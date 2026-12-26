//
//  Mulan2AppDirectories.h
//
//  The app's data directories, for Swift (AppDirectories) and Objective-C.
//
//  iOS: exactly what NSSearchPathForDirectoriesInDomains returns for the app
//  sandbox (Documents, Library, Library/Application Support, Library/Caches)
//  and NSHomeDirectory().
//
//  macOS: the app is not sandboxed, so those APIs point at the user's own
//  ~/Documents and ~/Library. Everything goes under one root instead,
//  ~/Library/Application Support/<bundle id>/ (ROADMAP 4.4), with the same
//  layout as the iOS sandbox - Documents/, Library/, Library/Application
//  Support/ - so relative paths (backup, iCloud sync) match on both. Caches go
//  to ~/Library/Caches/<bundle id>/. A sandboxed build resolves the same
//  paths inside its container. Directories are created on first use.
//

#ifndef Mulan2AppDirectories_h
#define Mulan2AppDirectories_h

#import <Foundation/Foundation.h>

NS_ASSUME_NONNULL_BEGIN

/// iOS: NSHomeDirectory(). macOS: the data root.
NSString *Mulan2HomeDirectory(void);
/// iOS: <sandbox>/Documents. macOS: <root>/Documents.
NSString *Mulan2DocumentsDirectory(void);
/// iOS: <sandbox>/Library. macOS: <root>/Library.
NSString *Mulan2LibraryDirectory(void);
/// iOS: <sandbox>/Library/Application Support. macOS: <root>/Library/Application Support.
NSString *Mulan2ApplicationSupportDirectory(void);
/// iOS: <sandbox>/Library/Caches. macOS: ~/Library/Caches/<bundle id>.
NSString *Mulan2CachesDirectory(void);

NS_ASSUME_NONNULL_END

#endif /* Mulan2AppDirectories_h */
