import SwiftUI
import PhotosUI
import UniformTypeIdentifiers

// MARK: Bedienungshilfen

/// VoiceOver: kurze Ansage, z. B. wenn ein Ergebnis fertig ist. Ohne VoiceOver passiert nichts.
enum A11y {
    static func announce(_ message: String) {
        guard UIAccessibility.isVoiceOverRunning else { return }
        let text = L(message)
        // kurz warten, damit die Ansage nicht vom Neuaufbau der Ansicht verschluckt wird
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) {
            UIAccessibility.post(notification: .announcement, argument: text)
        }
    }
}

/// VoiceOver: liest Status-, Hinweis- und Fehlertexte vor, sobald sie erscheinen oder sich ändern.
private struct AnnounceChanges: ViewModifier {
    let texts: [String?]
    func body(content: Content) -> some View {
        content.onChange(of: texts) { old, new in
            var message: String?
            for (i, t) in new.enumerated() where i < old.count && t != old[i] {
                if let t, !t.isEmpty { message = t }
            }
            if let message { A11y.announce(message) }
        }
    }
}

extension View {
    /// Wichtigsten Text zuletzt angeben (z. B. Fehler) – ändern sich mehrere zugleich, wird der letzte angesagt.
    func announceChanges(_ texts: String?...) -> some View { modifier(AnnounceChanges(texts: texts)) }
}

// MARK: Neues Design (Dez. 2026): Kennfarben, Symbol-Felder, Abschnitts-Überschriften

/// Kennfarben für Kategorien und Werkzeuge – hell für dunkle Designs, kräftig-dunkel für helle Designs.
enum TileHue {
    case cyan, violet, amber, green, pink, orange, blue, teal

    var color: Color {
        let dark = Theme.current.dark
        switch self {
        case .cyan: return Color(hex: dark ? 0x22C3F5 : 0x0E7490)
        case .violet: return Color(hex: dark ? 0xA78BFA : 0x6D28D9)
        case .amber: return Color(hex: dark ? 0xFBBF24 : 0xB45309)
        case .green: return Color(hex: dark ? 0x5EE6A8 : 0x047857)
        case .pink: return Color(hex: dark ? 0xF472B6 : 0xBE185D)
        case .orange: return Color(hex: dark ? 0xFB923C : 0xC2410C)
        case .blue: return Color(hex: dark ? 0x7CB0FF : 0x1D4ED8)
        case .teal: return Color(hex: dark ? 0x2DD4BF : 0x0F766E)
        }
    }
}

/// Farbiges Symbol-Feld: Symbol in der Kennfarbe auf zart getönter Fläche. Rein dekorativ (VoiceOver überspringt es).
struct IconTile: View {
    let symbol: String
    let hue: TileHue
    var size: CGFloat = 56

    var body: some View {
        Image(systemName: symbol)
            .font(.system(size: size * 0.4, weight: .medium))
            .foregroundStyle(hue.color)
            .frame(width: size, height: size)
            .background(hue.color.opacity(Theme.current.dark ? 0.2 : 0.12), in: RoundedRectangle(cornerRadius: min(Theme.corner, size * 0.32)))
            .accessibilityHidden(true)
    }
}

/// Abschnitts-Überschrift im neuen Design: klein, in Großbuchstaben, gedämpft – für VoiceOver als Überschrift markiert.
struct SectionLabel: View {
    let title: String

    var body: some View {
        Text(L(title).uppercased())
            .font(.caption.weight(.semibold)).kerning(0.8)
            .foregroundStyle(Theme.secondaryText)
            .accessibilityLabel(L(title))
            .accessibilityAddTraits(.isHeader)
    }
}

// MARK: Markdown mit Codeblöcken

struct MarkdownView: View {
    let text: String

    private struct Block: Identifiable {
        let id = UUID()
        let isCode: Bool
        let language: String
        let content: String
    }

    private var blocks: [Block] {
        var result: [Block] = []
        let parts = text.components(separatedBy: "```")
        for (i, part) in parts.enumerated() {
            if i % 2 == 1 {
                var lines = part.components(separatedBy: "\n")
                let lang = lines.first?.trimmingCharacters(in: .whitespaces) ?? ""
                if !lines.isEmpty { lines.removeFirst() }
                result.append(Block(isCode: true, language: lang, content: lines.joined(separator: "\n").trimmingCharacters(in: .newlines)))
            } else if !part.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                result.append(Block(isCode: false, language: "", content: part.trimmingCharacters(in: .newlines)))
            }
        }
        return result
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(blocks) { b in
                if b.isCode {
                    CodeBlock(code: b.content, language: b.language)
                } else {
                    ForEach(Array(b.content.components(separatedBy: "\n").enumerated()), id: \.offset) { _, line in
                        lineView(line)
                    }
                }
            }
        }
        .textSelection(.enabled)
    }

    @ViewBuilder
    private func lineView(_ raw: String) -> some View {
        let line = raw.trimmingCharacters(in: .whitespaces)
        if line.isEmpty {
            Spacer().frame(height: 2)
        } else if line.hasPrefix("### ") {
            Text(inline(String(line.dropFirst(4)))).font(.headline)
        } else if line.hasPrefix("## ") {
            Text(inline(String(line.dropFirst(3)))).font(.title3.bold())
        } else if line.hasPrefix("# ") {
            Text(inline(String(line.dropFirst(2)))).font(.title2.bold())
        } else if line.hasPrefix("- ") || line.hasPrefix("* ") || line.hasPrefix("• ") {
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(L("•")).foregroundStyle(Theme.cyan)
                Text(inline(String(line.dropFirst(2))))
            }
            .padding(.leading, raw.hasPrefix("  ") ? 16 : 0)
        } else if line.hasPrefix("> ") {
            Text(inline(String(line.dropFirst(2)))).italic().foregroundStyle(Theme.secondaryText)
                .padding(.leading, 10)
                .overlay(alignment: .leading) { Rectangle().fill(Theme.cyan).frame(width: 3) }
        } else if line.hasPrefix("|") {
            Text(line.replacingOccurrences(of: "|", with: "  ").trimmingCharacters(in: .whitespaces))
                .font(.system(.footnote, design: .monospaced))
                .opacity(line.contains("---") ? 0.3 : 1)
        } else {
            Text(inline(raw))
        }
    }

    private func inline(_ s: String) -> AttributedString {
        // Nackte Adressen (https://…) als Links, damit man sie antippen kann
        let md = LinkFinder.linkify(s)
        return (try? AttributedString(markdown: md, options: .init(interpretedSyntax: .inlineOnlyPreservingWhitespace))) ?? AttributedString(s)
    }
}

struct CodeBlock: View {
    let code: String
    let language: String
    @State private var copied = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text(language.isEmpty ? "Code" : language).font(.caption.bold()).foregroundStyle(Theme.cyan)
                Spacer()
                Button {
                    UIPasteboard.general.string = code
                    copied = true
                    DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { copied = false }
                } label: {
                    Label(copied ? "Kopiert" : "Kopieren", systemImage: copied ? "checkmark" : "doc.on.doc").font(.caption)
                }
            }
            .padding(.horizontal, 10).padding(.vertical, 6)
            .background(Color.black.opacity(0.35))
            ScrollView(.horizontal, showsIndicators: false) {
                Text(L(code)).font(.system(.footnote, design: .monospaced)).padding(10)
            }
        }
        .background(Color.black.opacity(0.5), in: RoundedRectangle(cornerRadius: 10))
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(Theme.cyan.opacity(0.25)))
    }
}

// MARK: Kleine Bausteine

struct GradientButton: View {
    let title: String
    var icon: String? = nil
    var busy = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                if busy { ProgressView().tint(Theme.onAccent) } else if let icon { Image(systemName: icon) }
                Text(L(title)).bold()
            }
            .frame(maxWidth: .infinity).padding(.vertical, 13)
            .background(Theme.accentGradient, in: RoundedRectangle(cornerRadius: Theme.corner))
            .foregroundStyle(Theme.onAccent)
        }
        .disabled(busy)
        .opacity(busy ? 0.75 : 1)
        // VoiceOver: während der Arbeit „läuft“ ansagen statt nur „gedimmt“
        .accessibilityValue(busy ? L("läuft …") : "")
    }
}

struct ErrorCard: View {
    let message: String
    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: "exclamationmark.triangle.fill").foregroundStyle(.orange).accessibilityHidden(true)
            Text(L(message)).font(.callout).textSelection(.enabled)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background(Color.orange.opacity(0.15), in: RoundedRectangle(cornerRadius: 12))
    }
}

struct ResultActions: View {
    let text: String
    var image: UIImage? = nil
    var kind = "Ergebnis"
    /// Eingabefeld zum Weiterarbeiten unter dem Ergebnis (im Chat/Code-Assistenten gibt es ein eigenes)
    var followUp = true
    @State private var saved = false
    @ObservedObject private var speaker = Speaker.shared
    @Environment(\.followUpHost) private var host

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            actionsRow
            if followUp && image == nil && !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                if let host {
                    // Der Bildschirm zeigt die Eingabeleiste unten fest (wie bei Claude)
                    HostedFollowUp(ctl: host, base: text, kind: kind)
                } else {
                    ResultFollowUp(base: text, kind: kind).id(text)
                }
            }
        }
    }

    private var actionsRow: some View {
        HStack(spacing: 18) {
            Button { UIPasteboard.general.string = text } label: { Image(systemName: "doc.on.doc") }
                .accessibilityLabel("Kopieren")
            // Links der Antwort öffnen oder kopieren (nur sichtbar, wenn es welche gibt)
            if image == nil { LinksMenu(text: text) }
            if let image {
                ShareLink(item: Image(uiImage: image), preview: SharePreview("KI-GenC Bild", image: Image(uiImage: image))) { Image(systemName: "square.and.arrow.up") }
                    .accessibilityLabel("Teilen")
                Button { UIImageWriteToSavedPhotosAlbum(image, nil, nil, nil); saved = true } label: { Image(systemName: saved ? "checkmark" : "square.and.arrow.down") }
                    .accessibilityLabel(saved ? "Gespeichert" : "In Fotos speichern")
            } else if !text.isEmpty {
                ShareLink(item: text) { Image(systemName: "square.and.arrow.up") }
                    .accessibilityLabel("Teilen")
                Button { speaker.speaking ? speaker.stop() : speaker.speak(text) } label: { Image(systemName: speaker.speaking ? "stop.circle" : "speaker.wave.2") }
                    .accessibilityLabel(speaker.speaking ? "Vorlesen stoppen" : "Vorlesen")
            }
            if image == nil && !text.isEmpty { LivePreviewButton(text: text) }
            if image == nil && !text.isEmpty { ExportMenu(text: text) }
            Button {
                ResultStore.shared.add(kind: kind, title: text.isEmpty ? kind : text, text: text, image: image?.jpegData(compressionQuality: 0.9))
                saved = true
            } label: { Image(systemName: saved ? "bookmark.fill" : "bookmark") }
            .accessibilityLabel(saved ? "In Ergebnissen gespeichert" : "In Ergebnissen speichern")
        }
        .font(.callout)
        .foregroundStyle(Theme.cyan)
    }
}

/// „Als Datei“: Antwort als Word, PDF, Excel (bei Tabellen) oder Textdatei erzeugen und teilen/sichern.
struct ExportMenu: View {
    let text: String
    @State private var file: ExportFile?
    @State private var error: String?

    struct ExportFile: Identifiable { let id = UUID(); let url: URL }

    var body: some View {
        Menu {
            Button { make { try DocExport.docx(text) } } label: { Label(L("Word-Datei (.docx)"), systemImage: "doc.richtext") }
            Button { make { try DocExport.pdf(text) } } label: { Label(L("PDF"), systemImage: "doc.text") }
            if DocExport.hasTable(text) {
                Button { make { try DocExport.xlsx(text) } } label: { Label(L("Tabelle als Excel (.xlsx)"), systemImage: "tablecells") }
            }
            Button {
                make {
                    let url = FileManager.default.temporaryDirectory.appendingPathComponent(DocExport.fileName(text, ext: "md"))
                    try text.write(to: url, atomically: true, encoding: .utf8)
                    return url
                }
            } label: { Label(L("Textdatei (.md)"), systemImage: "doc.plaintext") }
        } label: {
            Image(systemName: "arrow.down.doc")
        }
        .accessibilityLabel("Als Datei (Word, PDF, Excel)")
        .sheet(item: $file) { f in ShareSheet(items: [f.url]) }
        .alert(L("Datei konnte nicht erstellt werden"), isPresented: Binding(get: { error != nil }, set: { if !$0 { error = nil } })) {
            Button(L("OK"), role: .cancel) { error = nil }
        } message: { Text(L(error ?? "")) }
    }

    @MainActor
    private func make(_ build: @MainActor () throws -> URL) {
        do { file = ExportFile(url: try build()) } catch {
            ErrorLog.report(error, context: "Datei erzeugen")
            self.error = friendly(error)
        }
    }
}

/// System-Teilen-Dialog (z. B. „In Dateien sichern“, Mail, WhatsApp).
struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}

/// Leiste zum Anhängen von Fotos, Videos und Dateien (mehrere auf einmal).
struct AttachmentBar: View {
    @Binding var attachments: [Attachment]
    var allowFiles = true
    var maxItems = 8
    @EnvironmentObject private var session: SessionController
    @State private var picks: [PhotosPickerItem] = []
    @State private var showFiles = false
    @State private var showCamera = false
    @State private var loading = false
    @State private var error: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 10) {
                PhotosPicker(selection: $picks, maxSelectionCount: maxItems, matching: .any(of: [.images, .videos])) {
                    Label(L("Fotos/Videos"), systemImage: "photo.on.rectangle.angled")
                }
                Button { session.externalPickerActive = true; showCamera = true } label: { Label(L("Kamera"), systemImage: "camera") }
                if allowFiles {
                    Button { session.externalPickerActive = true; showFiles = true } label: { Label(L("Datei"), systemImage: "paperclip") }
                }
                if loading { ProgressView() }
            }
            .font(.callout)
            .buttonStyle(.bordered)
            .tint(Theme.cyan)

            if !attachments.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(attachments) { a in
                            ZStack(alignment: .topTrailing) {
                                Group {
                                    if let img = a.images.first {
                                        Image(uiImage: img).resizable().scaledToFill()
                                    } else {
                                        VStack(spacing: 4) {
                                            Image(systemName: a.icon).font(.title3)
                                            Text(L(a.name)).font(.caption2).lineLimit(2).multilineTextAlignment(.center)
                                        }.padding(4)
                                    }
                                }
                                .frame(width: 64, height: 64)
                                .background(Theme.cardHigh)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                                .overlay(alignment: .bottomLeading) {
                                    if a.kind == .video { Image(systemName: "film").font(.caption2).padding(3).background(.black.opacity(0.6), in: Circle()).padding(3) }
                                }
                                Button { attachments.removeAll { $0.id == a.id } } label: {
                                    Image(systemName: "xmark.circle.fill").foregroundStyle(.white, .black.opacity(0.7))
                                }
                                .accessibilityLabel("Anhang entfernen")
                                .offset(x: 5, y: -5)
                            }
                        }
                    }
                    .padding(.top, 5)
                }
            }
            if let error { Text(L(error)).font(.caption).foregroundStyle(.orange) }
        }
        .onChange(of: picks) { _, items in
            guard !items.isEmpty else { return }
            Task { await load(items) }
        }
        .fileImporter(isPresented: $showFiles, allowedContentTypes: [.pdf, .plainText, .commaSeparatedText, .json, .data, .item], allowsMultipleSelection: true) { result in
            session.externalPickerActive = false
            switch result {
            case .success(let urls):
                Task { await loadFiles(urls) }
            case .failure(let e):
                error = e.localizedDescription
            }
        }
        .fullScreenCover(isPresented: $showCamera, onDismiss: { session.externalPickerActive = false }) {
            CameraPicker { img in
                if let img { attachments.append(Attachment(kind: .image, name: "Kamera", images: [img])) }
            }
            .ignoresSafeArea()
        }
    }

    @MainActor
    private func load(_ items: [PhotosPickerItem]) async {
        loading = true
        error = nil
        for item in items where attachments.count < maxItems {
            if item.supportedContentTypes.contains(where: { $0.conforms(to: .movie) }) {
                if let v = try? await item.loadTransferable(type: VideoFile.self) {
                    attachments.append(await AttachmentLoader.video(v.url, name: "Video"))
                } else { error = "Ein Video konnte nicht geladen werden." }
            } else if let data = try? await item.loadTransferable(type: Data.self), let img = UIImage(data: data) {
                attachments.append(Attachment(kind: .image, name: "Foto", images: [img]))
            } else {
                error = "Ein Foto konnte nicht geladen werden."
            }
        }
        picks = []
        loading = false
    }

    @MainActor
    private func loadFiles(_ urls: [URL]) async {
        loading = true
        for url in urls where attachments.count < maxItems {
            do {
                var a = try AttachmentLoader.file(url)
                if a.kind == .video, let f = a.fileURL { a = await AttachmentLoader.video(f, name: a.name) }
                attachments.append(a)
            } catch {
                self.error = friendly(error)
            }
        }
        loading = false
    }
}

/// Kamera (UIImagePickerController) für Fotos.
struct CameraPicker: UIViewControllerRepresentable {
    var video = false
    var onImage: ((UIImage?) -> Void)? = nil
    var onVideo: ((URL?) -> Void)? = nil
    @Environment(\.dismiss) private var dismiss

    init(onImage: @escaping (UIImage?) -> Void) { self.onImage = onImage }
    init(video: Bool, onVideo: @escaping (URL?) -> Void) { self.video = video; self.onVideo = onVideo }

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let p = UIImagePickerController()
        p.sourceType = UIImagePickerController.isSourceTypeAvailable(.camera) ? .camera : .photoLibrary
        if video {
            p.mediaTypes = [UTType.movie.identifier]
            p.videoQuality = .typeHigh
            p.videoMaximumDuration = 300
        }
        p.delegate = context.coordinator
        return p
    }

    func updateUIViewController(_ vc: UIImagePickerController, context: Context) {}
    func makeCoordinator() -> Coordinator { Coordinator(self) }

    final class Coordinator: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        let parent: CameraPicker
        init(_ p: CameraPicker) { parent = p }

        func imagePickerController(_ picker: UIImagePickerController, didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            if parent.video {
                parent.onVideo?(info[.mediaURL] as? URL)
            } else {
                parent.onImage?(info[.originalImage] as? UIImage)
            }
            parent.dismiss()
        }

        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            parent.onImage?(nil)
            parent.onVideo?(nil)
            parent.dismiss()
        }
    }
}

struct NeedsKeyView: View {
    var body: some View {
        VStack(spacing: 10) {
            Image(systemName: "key.fill").font(.largeTitle).foregroundStyle(Theme.cyan)
            Text(L(Plus.shared.freeOpen ? "Keine Verbindung" : "Mistral-Schlüssel fehlt")).font(.headline)
            Text(L(Plus.shared.freeOpen ? "Die Gratis-Stufe ist gerade nicht erreichbar. Bitte prüfe deine Internetverbindung und öffne die App erneut."
                   : "Trage deinen API-Schlüssel unter „Optionen“ ein (console.mistral.ai › API Keys)."))
                .font(.callout).multilineTextAlignment(.center).foregroundStyle(Theme.secondaryText)
        }
        .padding().card().padding()
    }
}

/// Eingabefeld direkt unter der letzten Antwort (Chat und Code-Assistent), um ohne Umweg weiterzuarbeiten.
struct InlineFollowUp: View {
    let placeholder: String
    let onSend: (String) -> Void
    @State private var text = ""

    private var trimmed: String { text.trimmingCharacters(in: .whitespacesAndNewlines) }

    var body: some View {
        HStack(alignment: .bottom, spacing: 8) {
            TextField(L(placeholder), text: $text, axis: .vertical)
                .lineLimit(1...6)
                .foregroundStyle(Theme.text)
                .padding(.vertical, 8)
            Button {
                let t = trimmed
                guard !t.isEmpty else { return }
                text = ""
                onSend(t)
            } label: {
                Image(systemName: "arrow.up")
                    .font(.body.weight(.semibold))
                    .frame(width: 36, height: 36)
                    .background(Theme.accentGradient, in: Circle())
                    .foregroundStyle(Theme.onAccent)
            }
            .disabled(trimmed.isEmpty)
            .opacity(trimmed.isEmpty ? 0.5 : 1)
            .accessibilityLabel(L("Senden"))
        }
        .padding(.leading, 14).padding(.trailing, 6).padding(.vertical, 6)
        .background(Theme.card, in: RoundedRectangle(cornerRadius: 22))
        .overlay(RoundedRectangle(cornerRadius: 22).stroke(Theme.cyan.opacity(0.35), lineWidth: 1))
    }
}

/// Links in KI-Antworten finden (Markdown-Links und nackte Adressen).
enum LinkFinder {
    private static let md = try! NSRegularExpression(pattern: #"\[[^\]]*\]\((https?://[^\s)]+)\)"#)
    /// Nackte Adresse – nicht direkt nach „(“, „[“, „<“ oder Anführungszeichen (dort steckt sie schon in einem Link).
    private static let bare = try! NSRegularExpression(pattern: #"(?<![(\[<"'=/])https?://[^\s<>()\[\]"'`]+"#)

    /// Satzzeichen am Ende gehören nicht zur Adresse.
    static func clean(_ url: String) -> String {
        var u = url
        while let last = u.last, ".,;:!?*_“”»«".contains(last) { u.removeLast() }
        return u
    }

    static func extract(_ text: String) -> [String] {
        let ns = text as NSString
        var out: [String] = []
        for m in md.matches(in: text, range: NSRange(location: 0, length: ns.length)) {
            out.append(clean(ns.substring(with: m.range(at: 1))))
        }
        for m in bare.matches(in: text, range: NSRange(location: 0, length: ns.length)) {
            out.append(clean(ns.substring(with: m.range)))
        }
        var seen = Set<String>()
        return Array(out.filter { $0.count > 10 && seen.insert($0).inserted }.prefix(10))
    }

    /// Macht aus nackten Adressen Markdown-Links.
    static func linkify(_ s: String) -> String {
        guard s.contains("http") else { return s }
        let ns = s as NSString
        var result = ""
        var last = 0
        for m in bare.matches(in: s, range: NSRange(location: 0, length: ns.length)) {
            let raw = ns.substring(with: m.range)
            let url = clean(raw)
            result += ns.substring(with: NSRange(location: last, length: m.range.location - last))
            result += "[\(url)](\(url))"
            last = m.range.location + (url as NSString).length
        }
        result += ns.substring(from: last)
        return result
    }

    /// Kurze Beschriftung: Domain und Anfang des Pfads.
    static func label(_ url: String) -> String {
        guard let u = URL(string: url), let host = u.host else { return url }
        var path = u.path
        if path.count > 28 { path = String(path.prefix(28)) + "…" }
        return host.replacingOccurrences(of: "www.", with: "") + (path.count > 1 ? path : "")
    }
}

/// Menü in der Aktionszeile: alle Links der Antwort öffnen oder kopieren. Ohne Links unsichtbar.
struct LinksMenu: View {
    let text: String
    @Environment(\.openURL) private var openURL

    var body: some View {
        let links = LinkFinder.extract(text)
        if !links.isEmpty {
            Menu {
                ForEach(links, id: \.self) { url in
                    Section(LinkFinder.label(url)) {
                        Button {
                            if let u = URL(string: url) { openURL(u) }
                        } label: { Label(L("Link öffnen"), systemImage: "safari") }
                        Button {
                            UIPasteboard.general.string = url
                        } label: { Label(L("Link kopieren"), systemImage: "doc.on.doc") }
                    }
                }
            } label: {
                Image(systemName: "link")
            }
            .accessibilityLabel(L("Links in der Antwort") + " (\(links.count))")
        }
    }
}

/// Weiterarbeiten an einem Ergebnis: hält Ergebnis, Anweisungen und Antworten. Ein Bildschirm
/// (Startseite, Werkzeug) stellt ihn bereit und zeigt unten fest die Eingabeleiste – wie bei Claude.
@MainActor
final class FollowUpController: ObservableObject {
    struct Turn: Identifiable {
        let id = UUID()
        let question: String
        var answer = ""
        var error: String?
    }

    @Published private(set) var base = ""
    @Published private(set) var turns: [Turn] = []
    @Published private(set) var busy = false
    @Published private(set) var owner: UUID?
    private(set) var kind = "Ergebnis"
    private var task: Task<Void, Never>?

    private static let system = "Du bist KI-GenC, ein hilfsbereiter Assistent. Der Nutzer arbeitet an einem Ergebnis weiter, das du vorher erstellt hast. Setze seine Anweisung um (z. B. kürzen, umformulieren, ergänzen, eine Variante schreiben oder eine Frage dazu beantworten). Gib bei Änderungen das überarbeitete Ergebnis vollständig aus. Antworte auf Deutsch, klar gegliedert in Markdown."

    /// Ergebnis anmelden; bei mehreren Ergebnis-Karten gewinnt die erste.
    func attach(_ key: UUID, text: String, kind: String) {
        if let owner, owner != key { return }
        owner = key
        if text != base { task?.cancel(); turns = []; busy = false; base = text }
        self.kind = kind
    }

    func detach(_ key: UUID) {
        guard owner == key else { return }
        task?.cancel(); turns = []; busy = false; base = ""; owner = nil
    }

    func stop() { task?.cancel() }

    func ask(_ q: String) {
        guard !busy, !base.isEmpty else { return }
        let settings = AppSettings.shared
        let before = turns.filter { !$0.answer.isEmpty }
        turns.append(Turn(question: q))
        let idx = turns.count - 1
        guard settings.hasKey else {
            turns[idx].error = "Bitte zuerst deinen Mistral-API-Schlüssel unter „Optionen“ eintragen."
            return
        }
        busy = true
        var msgs = [
            ApiMessage(role: "system", text: Self.system),
            ApiMessage(role: "user", text: "Bisheriges Ergebnis (\(kind)):\n\n\(base)"),
            ApiMessage(role: "assistant", text: "Verstanden. Was soll ich daran ändern oder ergänzen?"),
        ]
        for t in before.suffix(5) {
            msgs.append(ApiMessage(role: "user", text: t.question))
            msgs.append(ApiMessage(role: "assistant", text: t.answer))
        }
        msgs.append(ApiMessage(role: "user", text: q))
        let key = settings.key, model = settings.chatModel
        task = Task { @MainActor in
            do {
                for try await c in MistralClient.shared.stream(key: key, model: model, messages: msgs, temperature: 0.5) {
                    if idx < turns.count { turns[idx].answer += c }
                }
            } catch {
                ErrorLog.report(error, context: "Weiterarbeiten")
                if idx < turns.count && turns[idx].answer.isEmpty {
                    turns[idx].error = Task.isCancelled ? "Abgebrochen." : friendly(error)
                }
            }
            busy = false
        }
    }
}

private struct FollowUpHostKey: EnvironmentKey {
    static let defaultValue: FollowUpController? = nil
}

extension EnvironmentValues {
    /// Vom Bildschirm bereitgestellt: dann sitzt die Eingabe zum Weiterarbeiten unten fest.
    var followUpHost: FollowUpController? {
        get { self[FollowUpHostKey.self] }
        set { self[FollowUpHostKey.self] = newValue }
    }
}

/// Anweisungen und Antworten unter einem Ergebnis.
struct FollowUpTurnsView: View {
    @ObservedObject var ctl: FollowUpController

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            ForEach(ctl.turns) { t in
                let working = ctl.busy && t.id == ctl.turns.last?.id
                Text(t.question)
                    .font(.callout)
                    .foregroundStyle(Theme.text)
                    .padding(.horizontal, 12).padding(.vertical, 8)
                    .background(Theme.userBubble, in: RoundedRectangle(cornerRadius: 14))
                    .frame(maxWidth: .infinity, alignment: .trailing)
                    .accessibilityLabel(L("Du: ") + t.question)
                if let e = t.error {
                    Text(L(e)).font(.callout).foregroundStyle(.orange)
                } else if t.answer.isEmpty && working {
                    HStack(spacing: 8) { ProgressView(); Text(L("Arbeite daran …")).foregroundStyle(Theme.secondaryText) }
                } else {
                    MarkdownView(text: t.answer)
                    if !working {
                        HStack(spacing: 18) {
                            Button { UIPasteboard.general.string = t.answer } label: { Image(systemName: "doc.on.doc") }
                                .accessibilityLabel(L("Kopieren"))
                            LinksMenu(text: t.answer)
                            ShareLink(item: t.answer) { Image(systemName: "square.and.arrow.up") }
                                .accessibilityLabel(L("Teilen"))
                        }
                        .font(.callout)
                        .foregroundStyle(Theme.cyan)
                    }
                }
            }
        }
    }
}

/// Ergebnis beim Bildschirm anmelden und die Antworten darunter zeigen (Eingabe unten fest).
struct HostedFollowUp: View {
    @ObservedObject var ctl: FollowUpController
    let base: String
    let kind: String
    @State private var key = UUID()

    var body: some View {
        Group {
            if ctl.owner == key { FollowUpTurnsView(ctl: ctl) }
        }
        .onAppear { ctl.attach(key, text: base, kind: kind) }
        .onChange(of: base) { _, new in ctl.attach(key, text: new, kind: kind) }
        .onDisappear { ctl.detach(key) }
    }
}

/// Ohne Bildschirm-Leiste: Feld direkt unter dem Ergebnis.
struct ResultFollowUp: View {
    let base: String
    var kind = "Ergebnis"
    @StateObject private var ctl = FollowUpController()
    @State private var key = UUID()

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            FollowUpTurnsView(ctl: ctl)
            if ctl.busy {
                Button(L("Stoppen")) { ctl.stop() }
                    .font(.callout).foregroundStyle(Theme.cyan)
                    .frame(maxWidth: .infinity, alignment: .trailing)
            } else {
                InlineFollowUp(placeholder: "Weiterarbeiten: z. B. „Kürzer“ oder „Noch eine Variante“") { ctl.ask($0) }
            }
        }
        .onAppear { ctl.attach(key, text: base, kind: kind) }
    }
}

/// Feste Eingabeleiste unten (wie bei Claude), sobald es ein Ergebnis gibt.
struct FollowUpBar: View {
    @ObservedObject var ctl: FollowUpController

    var body: some View {
        if !ctl.base.isEmpty {
            Group {
                if ctl.busy {
                    HStack(spacing: 8) {
                        ProgressView()
                        Text(L("Arbeite daran …")).foregroundStyle(Theme.secondaryText)
                        Spacer()
                        Button(L("Stoppen")) { ctl.stop() }.foregroundStyle(Theme.cyan)
                    }
                    .padding(.horizontal, 16).frame(height: 48)
                } else {
                    InlineFollowUp(placeholder: "Weiterarbeiten: z. B. „Kürzer“ oder „Noch eine Variante“") { ctl.ask($0) }
                }
            }
            .padding(.horizontal, 12).padding(.vertical, 8)
            .background(.ultraThinMaterial)
        }
    }
}

/// Stellt einem Bildschirm das Weiterarbeiten mit fester Eingabeleiste unten bereit.
struct FollowUpHostModifier: ViewModifier {
    @StateObject private var ctl = FollowUpController()

    func body(content: Content) -> some View {
        content
            .environment(\.followUpHost, ctl)
            .safeAreaInset(edge: .bottom) { FollowUpBar(ctl: ctl) }
    }
}

extension View {
    /// Weiterarbeiten wie bei Claude: Eingabeleiste unten, sobald ein Ergebnis angezeigt wird.
    func followUpHost() -> some View { modifier(FollowUpHostModifier()) }
}
