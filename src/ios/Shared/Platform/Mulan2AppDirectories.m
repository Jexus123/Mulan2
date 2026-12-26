//
//  Mulan2AppDirectories.m
//
//  See Mulan2AppDirectories.h.
//

#import "Mulan2AppDirectories.h"

#if TARGET_OS_OSX
#include <errno.h>
#include <signal.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#endif

static NSString *Mulan2SearchPath(NSSearchPathDirectory directory) {
    return NSSearchPathForDirectoriesInDomains(directory, NSUserDomainMask, YES).firstObject;
}

#if TARGET_OS_OSX
static NSString *Mulan2BundleFolderName(void) {
    return NSBundle.mainBundle.bundleIdentifier ?: @"com.mulan2.mac";
}

/// Creates `path` (and parents) once per process; returns it.
static NSString *Mulan2Ensured(NSString *path) {
    static NSMutableSet<NSString *> *made;
    static dispatch_once_t once;
    dispatch_once(&once, ^{ made = [NSMutableSet set]; });
    @synchronized (made) {
        if (![made containsObject:path]) {
            [NSFileManager.defaultManager createDirectoryAtPath:path withIntermediateDirectories:YES
                                                     attributes:nil error:NULL];
            [made addObject:path];
        }
    }
    return path;
}

static char *Mulan2FakeDataRootToRemove;

static void Mulan2RemoveFakeDataRoot(void) {
    if (Mulan2FakeDataRootToRemove) {
        [NSFileManager.defaultManager removeItemAtPath:@(Mulan2FakeDataRootToRemove) error:NULL];
    }
}

/// `--fake-data` (screenshots, demos): the whole data root - every store's
/// database, Documents (the iSH rootfs too), Library, Caches and the
/// AppGroup folder Swift derives from Mulan2HomeDirectory() - moves to
/// <tmp>/<bundle id>-fake/<pid>, so nothing reads the user's chats, usage or
/// providers. One directory per process, because several runs often take
/// screenshots at once; it is removed when the process exits, and at launch
/// the directories of processes that are gone (crashed runs) are removed.
/// Decided once per process.
///
/// Not isolated: UserDefaults and the keychain do not live under the data
/// root, so a --fake-data run still reads and writes the real ones; nor do
/// URLSession's own HTTP cache and cookie store (~/Library/Caches/<bundle
/// id>/Cache.db, ~/Library/HTTPStorages/<bundle id>), which the system
/// keeps.
/// With `--terminal-source ish` the shell boots for real: the rootfs is
/// unpacked into this temporary root on every run and removed with it.
///
/// nil without --fake-data.
static NSString *Mulan2FakeDataRoot(void) {
    static NSString *root;
    static dispatch_once_t once;
    dispatch_once(&once, ^{
        if (![NSProcessInfo.processInfo.arguments containsObject:@"--fake-data"]) return;
        NSFileManager *fm = NSFileManager.defaultManager;
        NSString *parent = [NSTemporaryDirectory() stringByAppendingPathComponent:
                            [Mulan2BundleFolderName() stringByAppendingString:@"-fake"]];
        for (NSString *name in [fm contentsOfDirectoryAtPath:parent error:NULL]) {
            pid_t pid = (pid_t)name.intValue;
            if (pid <= 0 || pid == getpid()) continue;
            // Only a process that no longer exists; a live one is another run.
            if (kill(pid, 0) == -1 && errno == ESRCH) {
                [fm removeItemAtPath:[parent stringByAppendingPathComponent:name] error:NULL];
            }
        }
        NSString *mine = [parent stringByAppendingPathComponent:@(getpid()).stringValue];
        // A reused pid's leftovers are not this run's.
        [fm removeItemAtPath:mine error:NULL];
        [fm createDirectoryAtPath:mine withIntermediateDirectories:YES attributes:nil error:NULL];
        Mulan2FakeDataRootToRemove = strdup(mine.fileSystemRepresentation);
        atexit(Mulan2RemoveFakeDataRoot);
        root = mine;
    });
    return root;
}

static NSString *Mulan2MacRoot(void) {
    NSString *fake = Mulan2FakeDataRoot();
    if (fake) return fake;
    return [Mulan2SearchPath(NSApplicationSupportDirectory) stringByAppendingPathComponent:Mulan2BundleFolderName()];
}
#endif

NSString *Mulan2HomeDirectory(void) {
#if TARGET_OS_OSX
    return Mulan2Ensured(Mulan2MacRoot());
#else
    return NSHomeDirectory();
#endif
}

NSString *Mulan2DocumentsDirectory(void) {
#if TARGET_OS_OSX
    return Mulan2Ensured([Mulan2MacRoot() stringByAppendingPathComponent:@"Documents"]);
#else
    return Mulan2SearchPath(NSDocumentDirectory);
#endif
}

NSString *Mulan2LibraryDirectory(void) {
#if TARGET_OS_OSX
    return Mulan2Ensured([Mulan2MacRoot() stringByAppendingPathComponent:@"Library"]);
#else
    return Mulan2SearchPath(NSLibraryDirectory);
#endif
}

NSString *Mulan2ApplicationSupportDirectory(void) {
#if TARGET_OS_OSX
    return Mulan2Ensured([Mulan2MacRoot() stringByAppendingPathComponent:@"Library/Application Support"]);
#else
    return Mulan2SearchPath(NSApplicationSupportDirectory);
#endif
}

NSString *Mulan2CachesDirectory(void) {
#if TARGET_OS_OSX
    NSString *fake = Mulan2FakeDataRoot();
    if (fake) return Mulan2Ensured([fake stringByAppendingPathComponent:@"Library/Caches"]);
    return Mulan2Ensured([Mulan2SearchPath(NSCachesDirectory) stringByAppendingPathComponent:Mulan2BundleFolderName()]);
#else
    return Mulan2SearchPath(NSCachesDirectory);
#endif
}
