package main

// C entry points for the embedded Tailscale node (deps/rclone-mobile/tsnet).
// Functions returning char* return a malloc'd JSON string the caller frees
// with Mulan2TsFreeString: {"ok":true[,"result":...]} or {"ok":false,"error":"..."}.

/*
#include <stdlib.h>

typedef void (*mulan2_ts_log_fn)(const char *line);
static void mulan2_ts_call_log(mulan2_ts_log_fn fn, const char *line) { if (fn) fn(line); }
*/
import "C"

import (
	"encoding/json"
	"sync"
	"time"
	"unsafe"

	"github.com/cedrickfavour2000-source/mulan2-rclone/tsnet"
)

var (
	tsLogMu sync.Mutex
	tsLogFn C.mulan2_ts_log_fn
)

func tsResult(extra string, err error) *C.char {
	if err != nil {
		b, _ := json.Marshal(map[string]any{"ok": false, "error": err.Error()})
		return C.CString(string(b))
	}
	if extra != "" {
		return C.CString(`{"ok":true,"result":` + extra + `}`)
	}
	return C.CString(`{"ok":true}`)
}

// Mulan2TsSetLogger registers where the node's log lines go (the app forwards
// them to AppLogger). NULL turns logging off.
//
//export Mulan2TsSetLogger
func Mulan2TsSetLogger(fn C.mulan2_ts_log_fn) {
	tsLogMu.Lock()
	tsLogFn = fn
	tsLogMu.Unlock()
	if fn == nil {
		tsnet.SetLogger(nil)
		return
	}
	tsnet.SetLogger(func(line string) {
		tsLogMu.Lock()
		f := tsLogFn
		tsLogMu.Unlock()
		cs := C.CString(line)
		C.mulan2_ts_call_log(f, cs)
		C.free(unsafe.Pointer(cs))
	})
}

// Mulan2TsSetDefaultRouteInterface passes the OS default interface name (from
// NWPathMonitor, e.g. "en0" / "pdp_ip0") to the node's network monitor.
//
//export Mulan2TsSetDefaultRouteInterface
func Mulan2TsSetDefaultRouteInterface(ifName *C.char) {
	tsnet.SetDefaultRouteInterface(C.GoString(ifName))
}

// Mulan2TsSetControlURL sets the coordination server for the next
// Mulan2TsStart ("" = Tailscale's own; FEAT-261108-01). Only https URLs are
// accepted; the error says why a value was refused.
//
//export Mulan2TsSetControlURL
func Mulan2TsSetControlURL(controlURL *C.char) *C.char {
	return tsResult("", tsnet.SetControlURL(C.GoString(controlURL)))
}

// Mulan2TsStart starts the node. authKey may be empty (interactive login; the
// AuthURL then shows up in Mulan2TsStatus).
//
//export Mulan2TsStart
func Mulan2TsStart(authKey, hostname, stateDir *C.char) *C.char {
	return tsResult("", tsnet.Start(C.GoString(authKey), C.GoString(hostname), C.GoString(stateDir)))
}

// Mulan2TsSetAcceptRoutes accepts (1) or ignores (0) subnet routes that
// peers advertise. Tailscale defaults to accepting; the app sets its own
// setting (default off) after Mulan2TsStart.
//
//export Mulan2TsSetAcceptRoutes
func Mulan2TsSetAcceptRoutes(on C.int) *C.char {
	return tsResult("", tsnet.SetAcceptRoutes(on != 0))
}

// Mulan2TsStop stops the SOCKS listener and the node (the login is kept).
//
//export Mulan2TsStop
func Mulan2TsStop() *C.char {
	return tsResult("", tsnet.Stop())
}

// Mulan2TsLogout signs the node out and stops it.
//
//export Mulan2TsLogout
func Mulan2TsLogout() *C.char {
	return tsResult("", tsnet.Logout())
}

// Mulan2TsStatus returns the node status as JSON.
//
//export Mulan2TsStatus
func Mulan2TsStatus() *C.char {
	return tsResult(tsnet.StatusJSON(), nil)
}

// Mulan2TsRoutes returns the prefixes currently reachable through the tailnet
// and the MagicDNS suffix.
//
//export Mulan2TsRoutes
func Mulan2TsRoutes() *C.char {
	return tsResult(tsnet.RoutesJSON(), nil)
}

// Mulan2TsDialTest dials addr ("host:port") through the tailnet.
//
//export Mulan2TsDialTest
func Mulan2TsDialTest(addr *C.char, timeoutMs C.int) *C.char {
	d, err := tsnet.DialTest(C.GoString(addr), time.Duration(timeoutMs)*time.Millisecond)
	if err != nil {
		return tsResult("", err)
	}
	b, _ := json.Marshal(map[string]any{"ms": d.Milliseconds()})
	return tsResult(string(b), nil)
}

// Mulan2TsListenSocks starts a local SOCKS5 proxy on addr ("127.0.0.1:0" picks
// a port). The result carries the bound address and generated credentials.
//
//export Mulan2TsListenSocks
func Mulan2TsListenSocks(addr *C.char) *C.char {
	return tsResult(tsnet.ListenSocks(C.GoString(addr)))
}

// Mulan2TsFreeString frees a string returned by the functions above.
//
//export Mulan2TsFreeString
func Mulan2TsFreeString(s *C.char) {
	C.free(unsafe.Pointer(s))
}
