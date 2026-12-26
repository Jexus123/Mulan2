// Tests for [FEAT-261108-03] M5: `mulan2-open --float`, `apple-player play
// --float`, the master switch, and the agent-facing docs. Runs the real
// mulan2-open script, compiles the real Mulan2URLMarker on its own (both keys,
// the float flag, markers stripped from the output), plus source guards.
// Standalone: `swift FloatingAgentEntryTests.swift` from this directory.
import Foundation

var failures = 0
func check(_ l: String, _ ok: Bool) {
    if ok { print("  ✅ \(l)") } else { print("  ❌ \(l)"); failures += 1 }
}
let root = FileManager.default.currentDirectoryPath + "/../../"
func src(_ p: String) -> String { (try? String(contentsOfFile: root + p, encoding: .utf8)) ?? "" }
let scriptPath = root + "default_mount/usr/local/bin/mulan2-open"
let broker = src("Agent/Chat/ChatURLBrokerage.swift")
let tools = src("Agent/Chat/AIChatViewModel+ConcurrentTools.swift")
let terminal = src("iSH/Terminal/TerminalEmulator.swift")
let chatFloat = src("Views/Chat/AIChatView/AIChatView+Floating.swift")
let factory = src("Views/Chat/AIChatView/Floating/FloatingContentFactory.swift")
let store = src("Views/Chat/AIChatView/Floating/FloatingWindowStore.swift")
let objc = src("NativeOffloads/PlayerOffload.m")
let settings = src("Views/Settings/AppearanceSettingsView.swift")
let prompt = src("Agent/Chat/AIChatViewModel+SystemPrompt.swift")
let manualOpen = (try? String(contentsOfFile: root + "../shared/manual/cli/mulan2-open.md", encoding: .utf8)) ?? ""
let manualPlayer = (try? String(contentsOfFile: root + "../shared/manual/cli/apple-player.md", encoding: .utf8)) ?? ""
check("sources readable", [broker, tools, terminal, chatFloat, factory, store, objc, settings, prompt, manualOpen, manualPlayer]
      .allSatisfy { !$0.isEmpty })

func run(_ exe: String, _ args: [String]) -> (Int32, String) {
    let pr = Process(); pr.executableURL = URL(fileURLWithPath: exe); pr.arguments = args
    let pipe = Pipe(); pr.standardOutput = pipe; pr.standardError = pipe
    try! pr.run()
    let out = String(data: pipe.fileHandleForReading.readDataToEndOfFile(), encoding: .utf8) ?? ""
    pr.waitUntilExit()
    return (pr.terminationStatus, out)
}

print("▶️  mulan2-open script")
let (r1, o1) = run("/bin/sh", [scriptPath, "--float", "https://example.com"])
check("--float emits the Mulan2OpenFloat key", r1 == 0 && o1.contains("\u{1B}]1337;Mulan2OpenFloat=https://example.com\u{07}"))
let (r2, o2) = run("/bin/sh", [scriptPath, "/var/mulan2/workspace/a.png", "--float"])
check("--float works after the path too, /var/mulan2 converted",
      r2 == 0 && o2.contains("Mulan2OpenFloat=mulan2://workspace/a.png") && !o2.contains("Mulan2OpenURL="))
let (r3, o3) = run("/bin/sh", [scriptPath, "https://example.com"])
check("without --float: the old Mulan2OpenURL key, unchanged", r3 == 0 && o3.contains("Mulan2OpenURL=https://example.com"))
let (r4, o4) = run("/bin/sh", [scriptPath, "--float"])
check("--float alone is not a resource: usage, exit 1", r4 == 1 && o4.contains("Usage: mulan2-open [--float]"))
let (r5, o5) = run("/bin/sh", [scriptPath, "--help"])
check("--help prints the usage, exit 0", r5 == 0 && o5.contains("Usage: mulan2-open"))

print("▶️  host side (source guards)")
check("both shell capture sites pass the float flag", tools.components(separatedBy: "float: capture.float").count == 3)
check("the terminal accepts the float key and opens as usual (no chat)",
      terminal.contains("payload[..<eq] == \"Mulan2OpenFloat\""))
check("the chat page floats it when it can, else the ordinary preview",
      chatFloat.contains("if float, FloatingWindowStore.shared.canFloatInActiveChat,")
      && chatFloat.contains("FloatingContentFactory.content(for: url, sessionId: vm.sessionId)"))
check("a background chat's request is registered unseen for that chat",
      store.contains("Mulan2OpenURLBroker.shared.deferredFloatHandler = { request in")
      && store.contains("open(content, sessionKey: request.ownerSessionId)"))
// [FEAT-261108-03 G12] Changed: text, code, Markdown and PDF / Office float
// too (FloatingDocumentContent, nil for any other type).
check("types: web, html, image, audio, video, documents float; others fall back",
      factory.contains("FloatingWebContent(url: url, isLocalFile: false)")
      && factory.contains("FloatingWebContent(url: file, isLocalFile: true)")
      && factory.contains("FloatingImageContent(fileURL: file)") && factory.contains("FloatingAudioContent(fileURL: file)")
      && factory.contains("FloatingVideoContent(mediaId: mediaId")
      && factory.contains("return FloatingDocumentContent(fileURL: file, sessionId: sessionId)\n    }\n}"))
check("a video for a hidden chat stays silent until shown", factory.contains("content.startsOnFirstShow = true"))
check("apple-player: --float stripped before the shared parsers, passed to the bridge",
      objc.contains("strcmp(argv[i], \"--float\") == 0") && objc.contains("float:floatWindow")
      && objc.contains("return @[@\"--float\"];"))
check("master switch in Settings (default on)",
      settings.contains("@AppStorage(FloatingWindowSettings.enabledKey) private var floatingWindowsEnabled: Bool = true")
      && settings.contains("Toggle(\"Floating Windows\", isOn: $floatingWindowsEnabled)"))
check("system prompt and manuals document --float",
      prompt.contains("mulan2-open --float") && prompt.contains("apple-player play --float")
      && manualOpen.contains("--float") && manualPlayer.contains("--float"))

// Mulan2URLMarker compiled on its own.
guard let start = broker.range(of: "enum Mulan2URLMarker {") else { print("❌ Mulan2URLMarker not found"); exit(1) }
var depth = 0, end = broker.endIndex, i = start.lowerBound
while i < broker.endIndex {
    let c = broker[i]
    if c == "{" { depth += 1 }
    if c == "}" { depth -= 1; if depth == 0 { end = broker.index(after: i); break } }
    i = broker.index(after: i)
}
let marker = String(broker[start.lowerBound..<end])
let harness = "import Foundation\n" + marker + "\n" + #"""
func p(_ k: String, _ v: Bool) { print("\(k)=\(v)") }
let line = "a\u{1B}]1337;Mulan2OpenURL=https://x.y/1\u{07}b\u{1B}]1337;Mulan2OpenFloat=mulan2://workspace/v.mp4\u{07}c"
let (cleaned, caps) = Mulan2URLMarker.extractCaptures(from: line)
p("stripped", cleaned == "abc")
p("bothKeys", caps.map(\.url) == ["https://x.y/1", "mulan2://workspace/v.mp4"])
p("floatFlag", caps.map(\.float) == [false, true])
p("oldApi", Mulan2URLMarker.extract(from: line).urls == ["https://x.y/1", "mulan2://workspace/v.mp4"])
p("stTerminator", Mulan2URLMarker.extractCaptures(from: "\u{1B}]1337;Mulan2OpenFloat=https://a.b\u{1B}\\").captures.first?.float == true)
p("plainUntouched", Mulan2URLMarker.extractCaptures(from: "hello").cleaned == "hello")
"""#
let tmp = FileManager.default.temporaryDirectory.appendingPathComponent("fae-\(UUID().uuidString)")
try! FileManager.default.createDirectory(at: tmp, withIntermediateDirectories: true)
let main = tmp.appendingPathComponent("main.swift"); try! harness.write(to: main, atomically: true, encoding: .utf8)
let bin = tmp.appendingPathComponent("t").path
let (cs, cout) = run("/usr/bin/xcrun", ["swiftc", "-o", bin, main.path])
check("Mulan2URLMarker compiles on its own", cs == 0)
if cs != 0 { print(cout.split(separator: "\n").filter { $0.contains("error") }.prefix(8).joined(separator: "\n")); exit(1) }
let (_, o) = run(bin, [])
func ok(_ k: String) -> Bool { o.contains("\(k)=true") }

print("▶️  marker parsing")
check("both keys captured, in order, markers stripped", ok("stripped") && ok("bothKeys"))
check("float flag only for Mulan2OpenFloat", ok("floatFlag"))
check("the old extract() still returns the URLs", ok("oldApi"))
check("ST terminator accepted; plain text untouched", ok("stTerminator") && ok("plainUntouched"))

print(failures == 0 ? "\n🎉 all checks passed" : "\n💥 \(failures) check(s) failed")
exit(failures == 0 ? 0 : 1)
