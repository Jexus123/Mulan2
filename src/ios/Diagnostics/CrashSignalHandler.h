#import <Foundation/Foundation.h>
#include <signal.h>

NS_ASSUME_NONNULL_BEGIN

/// Installs signal handlers for SIGABRT, SIGSEGV, SIGBUS, SIGTRAP, SIGFPE,
/// SIGILL and an NSUncaughtExceptionHandler. On crash, walks the crashing
/// thread's frame-pointer chain and writes the stack to a file at
/// `last_crash_stack.txt` inside Application Support, using only
/// async-signal-safe calls (open/write/close, no malloc/ObjC).
///
/// CrashReporter reads this file on the next launch and includes it in the
/// crash report. The file is deleted after reading.
@interface CrashSignalHandler : NSObject

/// Install handlers. Safe to call once at app launch.
+ (void)install;

/// Path to the crash stack file. Same directory as CrashReporter.hangSnapshotURL.
+ (NSString *)crashStackPath;

/// [FEAT-261107-04] Guard pages made read-only at install (0 when the
/// diagnostics switch turned them off: defaults key `diagGuardPagesDisabled`).
+ (NSInteger)guardPagesArmed;

/// [FEAT-261107-07] Guard page fail-safe: 0 on, 1 off by the user's switch,
/// 2 off automatically because Mulan2 kept crashing on a guard page.
+ (NSInteger)guardPagesMode;
/// Why they were switched off automatically (reason, hits, last page /
/// offset / frames), or nil.
+ (nullable NSString *)guardPagesAutoOffReport;
/// Forget the recorded guard page crashes, so the pages are on again at the
/// next launch (unless the user's switch keeps them off).
+ (void)resetGuardPagesAutoOff;
/// [INV-261110-02] The main thread's crash altstack, set up by `install`:
/// 1 installed, 2 it already had one, 0 failed, -1 install has not run.
+ (NSInteger)mainAltstackState;
#if DEBUG
/// [FEAT-261107-07] Tests only: a one-byte write into the armed guard page
/// `index` - the app crashes there (debug.crashDiag.guardSelfTest).
+ (void)guardSelfTestWrite:(NSInteger)index;
/// [INV-261110-02] Tests only: unbounded recursion on the calling thread
/// (debug.crashDiag.mainStackOverflow).
+ (void)debugOverflowCurrentThread;
#endif

/// [T-crash-signal-refault] The previous run's minimal crash context (signal,
/// si_code, si_addr, pc/lr/sp/fp, far/esr, thread, time), kept by `install`
/// when that run wrote one. Empty file / absent when it did not crash on a
/// signal.
+ (NSString *)previousCrashContextPath;

@end

/// [T-crash-signal-refault] For a handler installed on top of this one (iSH's
/// JIT recovery handler): record a signal from a thread that handler does not
/// own. Async-signal-safe. Does not end the signal; the caller does.
void mulan2_crash_signal_record(int sig, siginfo_t *info, void *_Nullable ucontext, const char *via);

/// [FEAT-261027-15] iSH's diagnostic counters as "key=value ..." text (numbers
/// only), or nil when this build's iSH has no probes.
NSString *_Nullable mulan2_ish_diag_counters(void);
/// [FEAT-261027-15] Bracket the span an app thread runs iSH kernel code
/// (become_new_init_child ... restoring `current`), so a crash on that thread
/// can tell. No-ops without the probes.
void mulan2_ish_diag_borrow_begin(void);
void mulan2_ish_diag_borrow_end(void);

/// [FEAT-261027-20] LLM streaming session pool counters (LLMStreamingSessionPool):
/// relaxed atomics, read by the periodic snapshot and written out by the
/// crash handler. Counters only grow; Size and InUse are gauges.
typedef NS_ENUM(NSInteger, Mulan2NetPoolCounter) {
    Mulan2NetPoolAcquires = 0,
    Mulan2NetPoolHits,               // acquires that reused a pooled session
    Mulan2NetPoolNew,                // sessions created
    Mulan2NetPoolEvictGeneration,    // retired: Settings > Network changed (old generation)
    Mulan2NetPoolEvictIdle,          // retired: idle past 45 s
    Mulan2NetPoolEvictLifetime,      // retired: older than 5 min
    Mulan2NetPoolEvictFailed,        // retired: its connection failed (before the retry)
    Mulan2NetPoolEvictAll,           // retired by evictAll
    Mulan2NetPoolRetries,
    Mulan2NetPoolRetryOK,
    Mulan2NetPoolRequestsOK,
    Mulan2NetPoolRequestsFailed,
    Mulan2NetPoolRequestsCancelled,
    Mulan2NetPoolSize,               // gauge: sessions in the pool
    Mulan2NetPoolInUse,              // gauge: streams in flight on pooled sessions
    Mulan2NetPoolCounterCount
};
void mulan2_netpool_add(Mulan2NetPoolCounter counter, int64_t delta);
void mulan2_netpool_set(Mulan2NetPoolCounter counter, int64_t value);
/// "acq=12 hit=10 new=2 ..." for the snapshot.
NSString *mulan2_netpool_counters(void);

/// [FEAT-261030-03] One failed LLM request (LLMRequestTrace), into a fixed ring
/// of the last 8 that the crash handler writes out as `[net-fail]` lines: the
/// request id and attempt, the error ("url-1005", at most 15 bytes kept),
/// whether the session was reused, its use count and age, the request's
/// duration, whether the session is still pooled, and the session's tag
/// (NetTrail.sessionTag). Lock-free; callable from any thread.
void mulan2_netpool_note_fail(uint32_t req, int32_t attempt, const char *err, BOOL reused, int32_t uses,
                             int32_t ageMs, int32_t totalMs, BOOL pooled, uint32_t session);

// MARK: - [FEAT-261107-03] PC=0 / BoringSSL teardown diagnostics (INV-261107-03)
//
// State the crash handler writes into the crash context, kept up to date by
// the app so the handler only reads memory (no system API, no lock, no
// malloc). See CrashSignalHandler.m "DiagCore" for the line formats.

/// Gauges: relaxed atomic stores, written where the value changes.
typedef NS_ENUM(NSInteger, Mulan2DiagGauge) {
    Mulan2DiagGaugeCancelGateDepth = 0,  // LLMCancelGate operations queued
    Mulan2DiagGaugeURLTasks,             // URLSession tasks NetTrail sees in flight
    Mulan2DiagGaugeAppState,             // 0 unknown, 1 active, 2 inactive, 3 background
    Mulan2DiagGaugeISHBooted,            // 0 / 1
    Mulan2DiagGaugeISHGuestProcs,        // live guest processes at the last sample
    Mulan2DiagGaugeShellDisabled,        // the diagnostics switch "Do Not Start the Shell Runtime"
    Mulan2DiagGaugeGuardPages,           // [FEAT-261107-04] guard pages armed (0 = switched off / none)
    Mulan2DiagGaugeGuardMode,            // [FEAT-261107-07] 0 on, 1 switched off by the user, 2 switched off automatically
    Mulan2DiagGaugeGuardHits24h,         // [FEAT-261107-07] guard page crashes in the last 24 h (this build)
    Mulan2DiagGaugePathChangeMs,         // [FEAT-261107-06] Unix ms of the last network path update
    Mulan2DiagGaugePathFlips60,          // [FEAT-261107-06] path updates in the 60 s before it
    Mulan2DiagGaugeGateRunMs,            // [FEAT-261107-06] Unix ms of the last LLMCancelGate run
    Mulan2DiagGaugeTeardownMs,           // [FEAT-261107-06] Unix ms of the last network teardown / failed end line
    Mulan2DiagGaugeAnthPoolSessions,     // [FEAT-261107-08] pooled Anthropic inner sessions
    Mulan2DiagGaugeAnthReuseOff,         // [FEAT-261107-08] 1 = diagAnthropicSessionReuseDisabled (one session per request)
    Mulan2DiagGaugeTxnLen,               // [FIX-261107-10] iOS 16: last sampled sidebar transaction description length
    Mulan2DiagGaugeTxnLenMax,            // [FIX-261107-10] iOS 16: longest seen this run
    Mulan2DiagGaugeTxnTurnMax,           // [FIX-261107-10] iOS 16: most sidebar transactions in one main-loop turn
    Mulan2DiagGaugeTxnSite,              // [FIX-261107-10] iOS 16: TxnSite of the last tagged write
    Mulan2DiagGaugeCount
};
void mulan2_diag_gauge_set(Mulan2DiagGauge gauge, int64_t value);

/// The network environment summary ("sat if=wifi,other vpn=1 px=pac lowdata
/// relay=unknown"), at most 127 bytes kept. Numbers and kinds only - never a
/// host, port or credential.
void mulan2_diag_set_net_env(const char *line);

/// [INV-261110-02] A short line of what the app was doing, kept as the name
/// of a parked thread ("Mulan2 pg=home sh=none lay=split txn=24k/310/del"):
/// crash reports list thread names, so it reaches the .ips and the
/// TestFlight crash log even when no in-app handler runs. Fields, most
/// important first (the end is cut to fit): "page", "layout", "plist",
/// "top", "sheet", "txn"; other keys are ignored. Values are kinds,
/// counts and hashes only, cut short to fit 63 bytes. Any thread.
void mulan2_crash_info_set_field(const char *key, const char *_Nullable value);

/// One network teardown / cancel / failure event into the ring of the last 32
/// (at most 119 bytes kept each). Lock-free; callable from any thread.
void mulan2_diag_net_event(const char *line);

/// A canary: two words, the second the complement of the first.
typedef struct { volatile uint64_t a; volatile uint64_t b; } Mulan2Canary;
#define MULAN2_CANARY_MAGIC(id) (0x4d43414e00000000ULL | ((uint64_t)(id) << 16) | 0xa55aULL)
/// Registers a canary (from a constructor). `arm` stores the pattern now (a
/// zero-initialised canary in __bss); otherwise it was initialised by the
/// compiler (__data). At most 24.
void mulan2_canary_register(volatile Mulan2Canary *canary, uint64_t magic, const char *name, int arm);
/// Two canaries per object file - one in __data, one in __bss - registered
/// at image load. `tag` is a C identifier, ids are unique small numbers.
#define MULAN2_DIAG_CANARIES(tag, idData, idBss) \
    static volatile Mulan2Canary mulan2_canary_data_##tag = { MULAN2_CANARY_MAGIC(idData), ~MULAN2_CANARY_MAGIC(idData) }; \
    static volatile Mulan2Canary mulan2_canary_bss_##tag; \
    __attribute__((constructor)) static void mulan2_canary_register_##tag(void) { \
        mulan2_canary_register(&mulan2_canary_data_##tag, MULAN2_CANARY_MAGIC(idData), #tag ".data", 0); \
        mulan2_canary_register(&mulan2_canary_bss_##tag, MULAN2_CANARY_MAGIC(idBss), #tag ".bss", 1); \
    }

/// Checks every canary and the main image's TLV descriptors. Returns a report
/// ("[canary] ..." lines) only when the set of damaged ones changed since the
/// last report, and not more often than every `minIntervalMs` (0 = no limit);
/// nil otherwise. A few microseconds. Any thread.
NSString *_Nullable mulan2_canary_check_report(int64_t minIntervalMs);

/// The same checks, as text, regardless of earlier reports (tests, debug).
NSString *mulan2_canary_describe(void);

/// [FIX-261107-06] Whether thread-local storage can still be read: every TLV
/// descriptor of the main image keeps the thunk it had at install. 1 intact,
/// 0 damaged (a read would jump to the zeroed thunk, i.e. PC 0), -1 unknown
/// (no registry: the handler was never installed). Async-signal-safe: loads
/// only, about 30 of them.
int mulan2_tlv_state(void);

// MARK: - [FEAT-261107-04] Read-only guard pages in __DATA
//
// A page of the app's static data made read-only at install: a stray write
// into it faults AT ONCE, in the writer, and the crash record says
// "[guard] hit" with the writer's registers and frame-pointer backtrace.
// Nothing references these pages; nothing reads or polls them.
#define MULAN2_GUARD_PAGE_SIZE 16384
/// Registers a guard page (from a constructor; at most 4).
void mulan2_guard_register(volatile void *page, size_t size, const char *name);
/// 1 + the index of the guard page holding `addr`, or 0. Async-signal-safe.
int mulan2_guard_hit(const void *_Nullable addr);
/// One 16 KB guard page in `sect` ("__DATA,__data", "__DATA,__mguard").
#define MULAN2_DIAG_GUARD_PAGE(tag, sect) \
    __attribute__((section(sect), aligned(MULAN2_GUARD_PAGE_SIZE), used)) \
    static volatile uint8_t mulan2_guard_##tag[MULAN2_GUARD_PAGE_SIZE]; \
    __attribute__((constructor)) static void mulan2_guard_register_##tag(void) { \
        mulan2_guard_register(mulan2_guard_##tag, sizeof(mulan2_guard_##tag), #tag); \
    }
/// The same in this file's zero-filled static data (__bss).
#define MULAN2_DIAG_GUARD_PAGE_BSS(tag) \
    __attribute__((aligned(MULAN2_GUARD_PAGE_SIZE), used)) \
    static volatile uint8_t mulan2_guard_##tag[MULAN2_GUARD_PAGE_SIZE]; \
    __attribute__((constructor)) static void mulan2_guard_register_##tag(void) { \
        mulan2_guard_register(mulan2_guard_##tag, sizeof(mulan2_guard_##tag), #tag); \
    }

NS_ASSUME_NONNULL_END
