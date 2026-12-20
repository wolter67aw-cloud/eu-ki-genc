import SwiftUI
import WebKit
import AVFoundation

/// Fertiges Stück aus dem Musik-Baukasten. `credit` ist nur bei Internet-Loops mit Namensnennung gesetzt.
struct MusicKitResult: Identifiable {
    let id = UUID()
    let url: URL
    let name: String
    let credit: String?
}

/// Musik-Baukasten: die Seite liegt im Bundle (baukasten.html, Quelle: web/baukasten, siehe scripts/baukasten_build.py)
/// und läuft komplett im Gerät. Die Seite selbst lädt nichts aus dem Internet – die Loop-Suche (Openverse) und das
/// Herunterladen erledigt die App und reicht die Dateien über das eigene Schema „kigenc-kit“ durch.
enum MusicKit {
    static let scheme = "kigenc-kit"
    static var netDir: URL {
        let d = FileManager.default.temporaryDirectory.appendingPathComponent("baukasten_net", isDirectory: true)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d
    }

    /// Alle Texte der Seite in der App-Sprache (leer bei Deutsch).
    static func translations() -> String {
        guard I18n.lang != "de",
              let url = Bundle.main.url(forResource: "baukasten_strings", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let keys = try? JSONSerialization.jsonObject(with: data) as? [String] else { return "{}" }
        var map: [String: String] = [:]
        for k in keys { let v = L(k); if v != k { map[k] = v } }
        guard let out = try? JSONSerialization.data(withJSONObject: map) else { return "{}" }
        return String(decoding: out, as: UTF8.self)
    }

    static func mime(_ ext: String) -> String {
        switch ext.lowercased() {
        case "html": return "text/html; charset=utf-8"
        case "mp3": return "audio/mpeg"
        case "wav": return "audio/wav"
        case "m4a", "aac", "mp4": return "audio/mp4"
        case "flac": return "audio/flac"
        case "png": return "image/png"
        case "json": return "application/json"
        default: return "application/octet-stream"
        }
    }
}

/// Liefert Seite, Symbol und Samples aus dem Bundle und geladene Loops aus dem Zwischenspeicher.
final class MusicKitSchemeHandler: NSObject, WKURLSchemeHandler {
    func webView(_ webView: WKWebView, start task: WKURLSchemeTask) {
        guard let url = task.request.url else { task.didFailWithError(URLError(.badURL)); return }
        let name = url.lastPathComponent
        let ext = url.pathExtension
        let stem = url.deletingPathExtension().lastPathComponent
        let safe = name.range(of: "^[A-Za-z0-9._-]+$", options: .regularExpression) != nil
        var file: URL?
        if safe {
            if url.path.hasPrefix("/net/") { file = MusicKit.netDir.appendingPathComponent(name) }
            else if url.path.hasPrefix("/samples/") { file = Bundle.main.url(forResource: "bk_" + stem, withExtension: ext) }
            else if url.path == "/index.html" { file = Bundle.main.url(forResource: "baukasten", withExtension: "html") }
            else if url.path == "/icon.png" { file = Bundle.main.url(forResource: "baukasten_icon", withExtension: "png") }
        }
        guard let file, let data = try? Data(contentsOf: file) else {
            task.didFailWithError(URLError(.fileDoesNotExist))
            return
        }
        let resp = HTTPURLResponse(url: url, statusCode: 200, httpVersion: "HTTP/1.1",
                                   headerFields: ["Content-Type": MusicKit.mime(ext), "Content-Length": "\(data.count)"])!
        task.didReceive(resp)
        task.didReceive(data)
        task.didFinish()
    }

    func webView(_ webView: WKWebView, stop task: WKURLSchemeTask) {}
}

/// Verbindung Seite ↔ App: Loop-Suche, Laden, fertiges Stück übernehmen.
@MainActor
final class MusicKitBridge: NSObject, WKScriptMessageHandlerWithReply {
    var onDone: (MusicKitResult, Bool) -> Void
    private var part: URL?
    private var tracks: [String: FreeTrack] = [:]

    init(onDone: @escaping (MusicKitResult, Bool) -> Void) { self.onDone = onDone }

    private func json(_ o: [String: Any]) -> String {
        guard let d = try? JSONSerialization.data(withJSONObject: o) else { return "{}" }
        return String(decoding: d, as: UTF8.self)
    }

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) async -> (Any?, String?) {
        guard let body = message.body as? [String: Any], let cmd = body["cmd"] as? String else { return (nil, "Ungültige Nachricht") }
        let args = (body["args"] as? String).flatMap { try? JSONSerialization.jsonObject(with: Data($0.utf8)) as? [String: Any] } ?? [:]
        return (await handle(cmd, args), nil)
    }

    private func handle(_ cmd: String, _ a: [String: Any]) async -> String {
        switch cmd {
        case "begin":
            let f = FileManager.default.temporaryDirectory.appendingPathComponent("baukasten.part")
            try? FileManager.default.removeItem(at: f)
            guard FileManager.default.createFile(atPath: f.path, contents: nil) else { return json(["error": L("Speichern nicht möglich.")]) }
            part = f
            return "{}"
        case "chunk":
            guard let f = part, let s = a["d"] as? String, let data = Data(base64Encoded: s) else { return json(["error": L("Speichern nicht möglich.")]) }
            do {
                let h = try FileHandle(forWritingTo: f)
                defer { try? h.close() }
                try h.seekToEnd()
                try h.write(contentsOf: data)
                return "{}"
            } catch {
                ErrorLog.report(error, context: "Baukasten: Speichern")
                return json(["error": L("Speichern nicht möglich.")])
            }
        case "done":
            guard let f = part else { return json(["error": L("Speichern nicht möglich.")]) }
            part = nil
            var name = (a["name"] as? String) ?? "KI-GenC Musik"
            name = name.replacingOccurrences(of: "[^\\p{L}\\p{N} ._-]", with: "", options: .regularExpression).trimmingCharacters(in: .whitespaces)
            if name.isEmpty { name = "KI-GenC Musik" }
            let out = FileManager.default.temporaryDirectory.appendingPathComponent("\(name).wav")
            try? FileManager.default.removeItem(at: out)
            do { try FileManager.default.moveItem(at: f, to: out) } catch {
                ErrorLog.report(error, context: "Baukasten: Speichern")
                return json(["error": L("Speichern nicht möglich.")])
            }
            let use = (a["use"] as? Bool) ?? false
            let credit = (a["credit"] as? String).flatMap { $0.isEmpty ? nil : $0 }
            onDone(MusicKitResult(url: out, name: name, credit: credit), use)
            return json(["message": L(use ? "Fertig – die Musik ist im Video." : "Fertig.")])
        case "search":
            do {
                let list = try await FreeMusic.searchLoops((a["q"] as? String) ?? "")
                for t in list { tracks[t.url.absoluteString] = t }
                let items: [[String: Any]] = list.map { t in
                    ["id": t.id, "title": t.title, "creator": t.creator, "dur": t.durationMs, "license": t.license,
                     "needsCredit": t.needsCredit, "credit": t.credit.replacingOccurrences(of: "Musik:", with: "Loop:"),
                     "url": t.url.absoluteString, "type": t.filetype, "source": t.provider]
                }
                return json(["items": items])
            } catch {
                ErrorLog.report(error, context: "Baukasten: Loops suchen")
                return json(["error": L(error.localizedDescription)])
            }
        case "load":
            guard let s = a["url"] as? String, s.hasPrefix("https://"), let u = URL(string: s) else { return json(["error": L("Loop konnte nicht geladen werden.")]) }
            let t = tracks[s] ?? FreeTrack(id: (a["id"] as? String) ?? String(s.hashValue), title: "", creator: "", url: u, durationMs: 0,
                                           license: "", licenseVersion: "", landingURL: "", provider: "", filetype: (a["type"] as? String) ?? "mp3")
            do {
                let tmp = try await FreeMusic.download(t, prefix: "loop")
                let dest = MusicKit.netDir.appendingPathComponent(tmp.lastPathComponent)
                try? FileManager.default.removeItem(at: dest)
                try FileManager.default.moveItem(at: tmp, to: dest)
                return json(["src": "\(MusicKit.scheme)://app/net/\(dest.lastPathComponent)"])
            } catch {
                ErrorLog.report(error, context: "Baukasten: Loop laden")
                return json(["error": L("Loop konnte nicht geladen werden.")])
            }
        case "open":
            if let s = a["url"] as? String, s.hasPrefix("https://"), let u = URL(string: s) { _ = await UIApplication.shared.open(u) }
            return "{}"
        default:
            return json(["error": "Unbekannter Befehl"])
        }
    }
}

/// Hält die Web-Ansicht, damit die Musik beim Verlassen oder im Hintergrund angehalten werden kann.
final class MusicKitController: ObservableObject {
    weak var web: WKWebView?
    func stop() { web?.evaluateJavaScript("window.__kgStop&&window.__kgStop()", completionHandler: nil) }
}

struct MusicKitWebView: UIViewRepresentable {
    let pick: Bool
    let seconds: Int
    let controller: MusicKitController
    var onDone: (MusicKitResult, Bool) -> Void

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> WKWebView {
        // Ton auch bei stummgeschaltetem Gerät (wie ein Musikprogramm)
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .default)
        let config = WKWebViewConfiguration()
        config.setURLSchemeHandler(MusicKitSchemeHandler(), forURLScheme: MusicKit.scheme)
        config.mediaTypesRequiringUserActionForPlayback = []
        config.allowsInlineMediaPlayback = true
        let bridge = MusicKitBridge(onDone: onDone)
        config.userContentController.addScriptMessageHandler(bridge, contentWorld: .page, name: "kigenc")
        config.userContentController.addUserScript(WKUserScript(
            source: "window.__kgTr=\(MusicKit.translations());", injectionTime: .atDocumentStart, forMainFrameOnly: true))
        let web = WKWebView(frame: .zero, configuration: config)
        web.isOpaque = false
        web.backgroundColor = UIColor(red: 0, green: 8 / 255, blue: 27 / 255, alpha: 1)
        web.navigationDelegate = context.coordinator
        controller.web = web
        let q = pick ? "?pick=1&len=\(max(0, seconds))" : ""
        web.load(URLRequest(url: URL(string: "\(MusicKit.scheme)://app/index.html\(q)")!))
        return web
    }

    func updateUIView(_ web: WKWebView, context: Context) {}

    static func dismantleUIView(_ web: WKWebView, coordinator: Coordinator) {
        web.evaluateJavaScript("window.__kgStop&&window.__kgStop()", completionHandler: nil)
        web.configuration.userContentController.removeAllScriptMessageHandlers()
        web.configuration.userContentController.removeAllUserScripts()
    }

    final class Coordinator: NSObject, WKNavigationDelegate {
        func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction, decisionHandler: @escaping @MainActor (WKNavigationActionPolicy) -> Void) {
            if let url = action.request.url, url.scheme != MusicKit.scheme {
                if url.scheme == "https" { UIApplication.shared.open(url) }
                decisionHandler(.cancel)
                return
            }
            decisionHandler(.allow)
        }
    }
}

/// Werkzeug „Musik-Baukasten“: fertiges Stück teilen oder in Dateien sichern.
struct MusicKitToolView: View {
    @StateObject private var controller = MusicKitController()
    @Environment(\.scenePhase) private var phase
    @State private var result: MusicKitResult?

    var body: some View {
        MusicKitWebView(pick: false, seconds: 0, controller: controller) { r, _ in result = r }
            .ignoresSafeArea(edges: .bottom)
            .onChange(of: phase) { _, p in if p != .active { controller.stop() } }
            .onDisappear { controller.stop() }
            .sheet(item: $result) { r in
                NavigationStack {
                    VStack(alignment: .leading, spacing: 12) {
                        Text(r.url.lastPathComponent).font(.headline)
                        Text(L("Du kannst sie speichern, teilen oder im Werbevideo als eigene Musik wählen."))
                            .font(.callout).foregroundStyle(Theme.secondaryText)
                        if let c = r.credit { MusicCreditView(credit: c) }
                        ShareLink(item: r.url) { Label(L("Teilen oder in Dateien sichern"), systemImage: "square.and.arrow.up") }
                            .buttonStyle(.borderedProminent).tint(Theme.cyan)
                        Spacer()
                    }
                    .padding()
                    .navigationTitle(L("Musik fertig")).navigationBarTitleDisplayMode(.inline)
                    .toolbar { ToolbarItem(placement: .confirmationAction) { Button(L("Fertig")) { result = nil } } }
                }
                .presentationDetents([.medium])
            }
    }
}

/// Baukasten aus dem Werbevideo heraus: „Im Video verwenden“ gibt das Stück direkt zurück.
struct MusicKitSheet: View {
    let seconds: Int
    var onUse: (MusicKitResult) -> Void
    @StateObject private var controller = MusicKitController()
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var phase

    var body: some View {
        NavigationStack {
            MusicKitWebView(pick: true, seconds: seconds, controller: controller) { r, use in
                guard use else { return }
                onUse(r)
                dismiss()
            }
            .ignoresSafeArea(edges: .bottom)
            .onChange(of: phase) { _, p in if p != .active { controller.stop() } }
            .navigationTitle(L("Musik-Baukasten")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("Schließen")) { controller.stop(); dismiss() } } }
        }
    }
}
