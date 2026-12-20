import SwiftUI
import AVFoundation

/// Ein frei nutzbares Musikstück aus Openverse (nur CC0, gemeinfrei oder CC BY).
struct FreeTrack: Identifiable, Hashable {
    let id: String
    let title: String
    let creator: String
    let url: URL
    let durationMs: Int
    let license: String
    let licenseVersion: String
    let landingURL: String
    let provider: String
    let filetype: String

    /// CC0 und gemeinfreie Stücke brauchen keine Namensnennung.
    var needsCredit: Bool { !["cc0", "pdm"].contains(license) }

    var licenseLabel: String {
        switch license {
        case "cc0": return "CC0 – frei nutzbar"
        case "pdm": return "Gemeinfrei"
        default: return "CC \(license.uppercased()) \(licenseVersion) – Nennung nötig"
        }
    }

    /// Musik-Nachweis zum Kopieren in die Beitragsbeschreibung.
    var credit: String {
        let lic: String
        switch license {
        case "cc0": lic = "CC0"
        case "pdm": lic = "gemeinfrei"
        default: lic = "CC \(license.uppercased()) \(licenseVersion)".trimmingCharacters(in: .whitespaces)
        }
        return "Musik: „\(title)“ von \(creator) (\(lic))" + (landingURL.isEmpty ? "" : " – \(landingURL)")
    }
}

/// Freie Musik aus dem Internet über die offene Openverse-Suche (api.openverse.org, ohne Schlüssel).
/// Es werden nur Lizenzen angefragt, die Bearbeitung und Veröffentlichung – auch geschäftlich – erlauben.
enum FreeMusic {
    static let moods: [(String, String)] = [
        ("Fröhlich", "happy upbeat"), ("Ruhig", "calm ambient"), ("Elektronisch", "electronic"), ("Techno", "techno"),
        ("Business", "corporate"), ("Filmisch", "cinematic"), ("Akustisch", "acoustic guitar"), ("Lounge", "lounge chill"),
        ("Rock", "rock"), ("Klavier", "piano"),
    ]

    static func search(_ query: String) async throws -> [FreeTrack] {
        let q = query.trimmingCharacters(in: .whitespaces).isEmpty ? "background" : query
        // Ohne Anmeldung erlaubt Openverse höchstens 20 Treffer je Anfrage (mehr → Fehler 401)
        do {
            return try await request(q, music: true)
        } catch let e as APIError where e.code == 401 {
            return try await request(q, music: false) // Ausweich ohne Filter, der eine Anmeldung verlangen könnte
        }
    }

    /// Kurze Loops für den Musik-Baukasten (Openverse: u. a. Freesound, ccMixter), 1–60 Sekunden.
    static func searchLoops(_ query: String) async throws -> [FreeTrack] {
        let q = query.trimmingCharacters(in: .whitespaces).isEmpty ? "drum loop" : query
        return try await request(q, music: false, minMs: 1_000, maxMs: 60_000)
    }

    private static func request(_ q: String, music: Bool, minMs: Int = 15_000, maxMs: Int = .max) async throws -> [FreeTrack] {
        var c = URLComponents(string: "https://api.openverse.org/v1/audio/")!
        var items = [URLQueryItem(name: "q", value: q), URLQueryItem(name: "license", value: "cc0,by,pdm"),
                     URLQueryItem(name: "page_size", value: "20")]
        if music { items.append(URLQueryItem(name: "category", value: "music")) }
        c.queryItems = items
        var r = URLRequest(url: c.url!)
        r.setValue("application/json", forHTTPHeaderField: "Accept")
        r.setValue("KI-GenC/1.0 (iOS; Musik fuer Werbevideos)", forHTTPHeaderField: "User-Agent")
        r.timeoutInterval = 20
        let (data, resp) = try await URLSession.shared.data(for: r)
        let status = (resp as? HTTPURLResponse)?.statusCode ?? 0
        if status == 429 { throw APIError(code: 429, message: "Die Musik-Suche ist gerade ausgelastet. Bitte in einer Minute erneut versuchen.") }
        guard (200...299).contains(status) else { throw APIError(code: status, message: "Musik-Suche nicht erreichbar (\(status)).") }
        let obj = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let results = obj?["results"] as? [[String: Any]] ?? []
        var skipped: [String: Int] = [:]
        let list: [FreeTrack] = results.compactMap { r in
            guard var s = r["url"] as? String else { skipped["url", default: 0] += 1; return nil }
            if s.hasPrefix("http://") { s = "https://" + s.dropFirst(7) }
            guard s.hasPrefix("https://"), let u = URL(string: s) else { skipped["url", default: 0] += 1; return nil }
            let lic = (r["license"] as? String ?? "").lowercased()
            guard ["cc0", "pdm", "by"].contains(lic) else { skipped["lizenz \(lic)", default: 0] += 1; return nil }
            let type = normType((r["filetype"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? u.pathExtension)
            // iOS spielt kein Ogg/Opus und kein MIDI ab
            if ["ogg", "webm", "mid", "midi"].contains(type) { skipped["typ \(type)", default: 0] += 1; return nil }
            let dur = (r["duration"] as? NSNumber)?.intValue ?? 0
            if dur > 0 && dur < minMs { skipped["kurz", default: 0] += 1; return nil }
            if dur > maxMs { skipped["lang", default: 0] += 1; return nil }
            return FreeTrack(id: r["id"] as? String ?? UUID().uuidString,
                             title: (r["title"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "Ohne Titel",
                             creator: (r["creator"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "unbekannt",
                             url: u, durationMs: dur, license: lic, licenseVersion: r["license_version"] as? String ?? "",
                             landingURL: r["foreign_landing_url"] as? String ?? "",
                             provider: (r["source"] as? String) ?? (r["provider"] as? String) ?? "", filetype: type)
        }
        // Für die Fehlersuche: was kam an, was wurde aussortiert (Optionen → Fehlerprotokoll)
        if list.isEmpty {
            ErrorLog.report(APIError(code: 0, message: "\(results.count) Treffer, 0 passend; aussortiert: \(skipped)"), context: "Freie Musik")
        }
        return list
    }

    /// Dateityp vereinheitlichen (Jamendo meldet z. B. „mp32“).
    private static func normType(_ raw: String) -> String {
        let t = raw.lowercased().trimmingCharacters(in: .whitespaces)
        if t.hasPrefix("mp3") || t == "mpeg" || t == "mpga" { return "mp3" }
        if t == "oga" || t == "opus" { return "ogg" }
        if t.isEmpty || t.count > 5 || t.contains("/") { return "mp3" }
        return t
    }

    /// Lädt das Stück in den temporären Ordner (für das Video).
    static func download(_ t: FreeTrack, prefix: String = "freie-musik") async throws -> URL {
        var r = URLRequest(url: t.url)
        r.setValue("KI-GenC/1.0 (iOS)", forHTTPHeaderField: "User-Agent")
        r.timeoutInterval = 60
        let (tmp, resp) = try await URLSession.shared.download(for: r)
        let status = (resp as? HTTPURLResponse)?.statusCode ?? 0
        guard (200...299).contains(status) else { throw APIError(code: status, message: "Musik konnte nicht geladen werden (\(status)).") }
        let ext = t.filetype.isEmpty ? "mp3" : t.filetype
        let dest = FileManager.default.temporaryDirectory.appendingPathComponent("\(prefix)-\(t.id.prefix(12)).\(ext)")
        try? FileManager.default.removeItem(at: dest)
        try FileManager.default.moveItem(at: tmp, to: dest)
        return dest
    }
}

/// Auswahl freier Musik: Stimmung oder Suchbegriff, Hörprobe, „Verwenden“ lädt das Stück herunter.
struct FreeMusicView: View {
    var onChosen: (URL, FreeTrack) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""
    @State private var mood = 0
    @State private var results: [FreeTrack] = []
    @State private var loading = false
    @State private var error: String?
    @State private var playing: String?
    @State private var downloading: String?
    @State private var player: AVPlayer?

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Text(L("Musik aus dem Internet (Openverse: Jamendo, Wikimedia, Freesound) – nur Stücke, die du in Videos verwenden und veröffentlichen darfst. Bei „Nennung nötig“ bekommst du den Musik-Nachweis zum Kopieren."))
                        .font(.caption).foregroundStyle(Theme.secondaryText)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack {
                            ForEach(FreeMusic.moods.indices, id: \.self) { i in
                                let on = mood == i && query.isEmpty
                                Button { mood = i; query = ""; Task { await run(FreeMusic.moods[i].1) } } label: {
                                    Text(L(FreeMusic.moods[i].0)).font(.subheadline)
                                        .padding(.horizontal, 12).padding(.vertical, 6)
                                        .background(on ? Theme.cyan.opacity(0.25) : Theme.card, in: Capsule())
                                }
                                .buttonStyle(.plain)
                                .accessibilityAddTraits(on ? .isSelected : [])
                            }
                        }
                    }
                    HStack {
                        TextField(L("Eigener Suchbegriff (englisch, z. B. „summer“)"), text: $query)
                            .submitLabel(.search)
                            .onSubmit { Task { await run(query) } }
                        Button { Task { await run(query) } } label: { Image(systemName: "magnifyingglass") }
                            .accessibilityLabel(L("Suchen"))
                    }
                }
                if let error { Text(L(error)).font(.caption).foregroundStyle(.orange) }
                if loading {
                    HStack { Spacer(); ProgressView().accessibilityLabel(L("Musik wird gesucht …")); Spacer() }
                } else {
                    ForEach(results) { t in
                        HStack(spacing: 10) {
                            Button { toggle(t) } label: {
                                Image(systemName: playing == t.id ? "pause.circle.fill" : "play.circle.fill").font(.title)
                            }
                            .buttonStyle(.plain).foregroundStyle(Theme.cyan)
                            .accessibilityLabel(L(playing == t.id ? "Hörprobe stoppen" : "Hörprobe abspielen"))
                            VStack(alignment: .leading, spacing: 2) {
                                Text(t.title).font(.subheadline.bold()).lineLimit(1)
                                Text([t.creator, mmss(t.durationMs), t.provider].filter { !$0.isEmpty }.joined(separator: " · "))
                                    .font(.caption).foregroundStyle(Theme.secondaryText).lineLimit(1)
                                Text(L(t.licenseLabel)).font(.caption2).foregroundStyle(t.needsCredit ? .orange : Theme.cyan)
                            }
                            Spacer()
                            if downloading == t.id {
                                ProgressView().accessibilityLabel(L("Musik wird geladen …"))
                            } else {
                                Button(L("Verwenden")) { Task { await use(t) } }
                                    .buttonStyle(.borderedProminent).tint(Theme.cyan).disabled(downloading != nil)
                            }
                        }
                    }
                }
                Text(L("Quelle: openverse.org")).font(.caption2).foregroundStyle(Theme.secondaryText)
            }
            .navigationTitle(L("Freie Musik"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(L("Schließen")) { stop(); dismiss() } } }
        }
        .task { if results.isEmpty { await run(FreeMusic.moods[0].1) } }
        .onDisappear { stop() }
    }

    private func mmss(_ ms: Int) -> String { ms <= 0 ? "" : String(format: "%d:%02d", ms / 60_000, ms / 1000 % 60) }

    private func stop() { player?.pause(); player = nil; playing = nil }

    private func toggle(_ t: FreeTrack) {
        if playing == t.id { stop(); return }
        stop()
        try? AVAudioSession.sharedInstance().setCategory(.playback)
        let p = AVPlayer(url: t.url)
        player = p
        playing = t.id
        p.play()
    }

    @MainActor
    private func run(_ q: String) async {
        stop()
        loading = true; error = nil
        defer { loading = false }
        do {
            results = try await FreeMusic.search(q)
            if results.isEmpty { error = "Nichts gefunden – probier eine andere Stimmung oder einen englischen Begriff (z. B. „summer“)." }
        } catch {
            ErrorLog.report(error, context: "Freie Musik suchen")
            results = []
            self.error = friendly(error)
        }
    }

    @MainActor
    private func use(_ t: FreeTrack) async {
        stop()
        downloading = t.id; error = nil
        defer { downloading = nil }
        do {
            let url = try await FreeMusic.download(t)
            onChosen(url, t)
            dismiss()
        } catch {
            ErrorLog.report(error, context: "Freie Musik laden")
            self.error = friendly(error)
        }
    }
}

/// Musik-Nachweis (CC BY): bitte in die Beitragsbeschreibung übernehmen.
struct MusicCreditView: View {
    let credit: String
    @State private var copied = false
    var body: some View {
        HStack(alignment: .top) {
            VStack(alignment: .leading, spacing: 2) {
                Text(L("Musik-Nachweis – bitte in die Beschreibung deines Beitrags kopieren:")).font(.caption2).foregroundStyle(Theme.secondaryText)
                Text(credit).font(.caption)
            }
            Spacer()
            Button {
                UIPasteboard.general.string = credit
                copied = true
            } label: { Image(systemName: copied ? "checkmark" : "doc.on.doc") }
            .accessibilityLabel(L("Musik-Nachweis kopieren"))
        }
        .padding(10)
        .background(Theme.card, in: RoundedRectangle(cornerRadius: 10))
    }
}
