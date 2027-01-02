import SwiftUI

struct CodeView: View {
    var body: some View { NavigationStack { CodeContent() } }
}

/// Code-Assistent (auch aus Werkzeuge und Start erreichbar).
struct CodeContent: View {
    var initialInput = ""
    @EnvironmentObject private var settings: AppSettings
    @State private var mode = "Erstellen"
    @State private var language = "Python"
    @State private var input = ""
    @State private var attachments: [Attachment] = []
    @State private var result = ""
    @State private var error: String?
    @State private var busy = false
    @State private var task: Task<Void, Never>?
    /// Verlauf für Nachfragen (erste Anfrage + Antworten), damit die KI am selben Code weiterarbeitet
    @State private var history: [ApiMessage] = []
    @State private var followUps: [CodeTurn] = []

    private let modes = ["Erstellen", "Erklären", "Fehler finden", "Verbessern", "Automation", "Tests schreiben", "Umwandeln"]
    private let languages = ["Python", "JavaScript", "TypeScript", "Kotlin", "Swift", "Java", "C#", "C++", "Go", "Rust", "PHP", "SQL", "Bash", "PowerShell", "HTML/CSS", "Excel-Formel", "VBA", "Apple Kurzbefehle"]

    var body: some View {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if !settings.hasKey { NeedsKeyView() }
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack {
                            ForEach(modes, id: \.self) { m in
                                Button { mode = m } label: {
                                    Text(L(m)).font(.callout).padding(.horizontal, 12).padding(.vertical, 8)
                                        .background(mode == m ? AnyShapeStyle(Theme.accentGradient) : AnyShapeStyle(Theme.card), in: Capsule())
                                        .foregroundStyle((mode == m) ? Theme.onAccent : Theme.text)
                                }
                            }
                        }
                    }
                    HStack {
                        Picker(mode == "Umwandeln" ? "Zielsprache" : "Sprache", selection: $language) { ForEach(languages, id: \.self) { Text(L($0)) } }
                        Spacer()
                        Picker(L("Modell"), selection: $settings.codeModel) { ForEach(AppSettings.defaultCodeModels, id: \.self) { Text(L($0)) } }
                    }
                    .tint(Theme.cyan)
                    TextField(mode == "Erstellen" || mode == "Automation" ? "Was soll das Programm tun?" : "Code hier einfügen …", text: $input, axis: .vertical)
                        .lineLimit(5...16)
                        .font(.system(.callout, design: mode == "Erstellen" || mode == "Automation" ? .default : .monospaced))
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                        .padding(12).background(Theme.card, in: RoundedRectangle(cornerRadius: 14))
                    AttachmentBar(attachments: $attachments)
                    GradientButton(title: busy ? "Arbeitet …" : mode, icon: "chevron.left.forwardslash.chevron.right", busy: busy) { run() }
                        .disabled(input.trimmingCharacters(in: .whitespaces).isEmpty && attachments.isEmpty || !settings.hasKey)
                    if busy && followUps.isEmpty { Button(L("Abbrechen")) { task?.cancel(); busy = false }.frame(maxWidth: .infinity) }
                    if let error, followUps.isEmpty { ErrorCard(message: error) }
                    if !result.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            MarkdownView(text: result)
                            if !busy || !followUps.isEmpty { ResultActions(text: result, kind: "Code", followUp: false) }
                        }
                        .card()
                    }
                    // Nachfragen: jede mit eigener Antwort, am selben Code
                    ForEach(followUps) { turn in
                        Text(turn.question)
                            .font(.callout)
                            .foregroundStyle(Theme.text)
                            .padding(.horizontal, 14).padding(.vertical, 10)
                            .background(Theme.card, in: RoundedRectangle(cornerRadius: 16))
                            .frame(maxWidth: .infinity, alignment: .trailing)
                            .accessibilityLabel(L("Du: ") + turn.question)
                        if !turn.answer.isEmpty {
                            VStack(alignment: .leading, spacing: 10) {
                                MarkdownView(text: turn.answer)
                                if !busy || turn.id != followUps.last?.id { ResultActions(text: turn.answer, kind: "Code", followUp: false) }
                            }
                            .card()
                        }
                    }
                    if let error, !followUps.isEmpty { ErrorCard(message: error) }
                    if busy && !followUps.isEmpty { Button(L("Abbrechen")) { task?.cancel(); busy = false }.frame(maxWidth: .infinity) }
                    // Nach jeder Antwort: Eingabefeld, um gleich weiterzuarbeiten
                    if !result.isEmpty && !busy && !history.isEmpty {
                        InlineFollowUp(placeholder: "Weiter am Code: z. B. „Füge Fehlerbehandlung hinzu“") { runFollowUp($0) }
                    }
                }
                .padding()
            }
            .scrollDismissesKeyboard(.interactively)
            .background(Theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle(L("Code"))
            .navigationBarTitleDisplayMode(.inline)
            .onAppear { if input.isEmpty && !initialInput.isEmpty { input = initialInput } }
    }

    private func run() {
        let instruction: String
        switch mode {
        case "Erklären": instruction = "Erkläre diesen Code Schritt für Schritt auf Deutsch, verständlich auch für Einsteiger:"
        case "Fehler finden": instruction = "Finde Fehler, Sicherheitsprobleme und Schwachstellen in diesem Code. Erkläre sie und gib den korrigierten Code vollständig aus:"
        case "Verbessern": instruction = "Verbessere Lesbarkeit, Struktur und Performance dieses Codes. Gib den überarbeiteten Code vollständig aus und erkläre die Änderungen kurz:"
        case "Automation": instruction = "Erstelle ein robustes Automations-Skript in \(language) mit Kommentaren, Fehlerbehandlung und kurzer Anleitung zur Einrichtung für:"
        case "Tests schreiben": instruction = "Schreibe sinnvolle, vollständige Unit-Tests für diesen Code:"
        case "Umwandeln": instruction = "Übersetze diesen Code nach \(language), idiomatisch und vollständig:"
        default: instruction = "Schreibe vollständigen, lauffähigen \(language)-Code mit Kommentaren und kurzer Erklärung für:"
        }
        let (extra, images) = AttachmentLoader.prompt(for: attachments)
        result = ""; error = nil; busy = true
        followUps = []
        let first = ApiMessage(role: "user", text: "\(instruction)\n\n\(input)\(extra)", images: images)
        history = []
        let model = images.isEmpty ? settings.codeModel : "mistral-small-latest"
        task = Task { @MainActor in
            do {
                let msgs = [Self.system, first]
                for try await c in MistralClient.shared.stream(key: settings.key, model: model, messages: msgs, temperature: 0.2) { result += c }
                if !Task.isCancelled && !result.isEmpty { history = [first, ApiMessage(role: "assistant", text: result)] }
            } catch {
                ErrorLog.report(error, context: "Code")
                if !Task.isCancelled { self.error = friendly(error) }
            }
            busy = false
        }
    }

    private static let system = ApiMessage(role: "system", text: "Du bist ein erfahrener Software-Entwickler. Antworte auf Deutsch, Code immer in Markdown-Codeblöcken mit Sprachangabe.")

    /// Nachfrage zum bisherigen Ergebnis (z. B. „Füge Fehlerbehandlung hinzu“) – die KI kennt die erste Anfrage und alle Antworten.
    private func runFollowUp(_ question: String) {
        guard !busy, !history.isEmpty, settings.hasKey else { return }
        error = nil; busy = true
        followUps.append(CodeTurn(question: question))
        let idx = followUps.count - 1
        let ask = ApiMessage(role: "user", text: question)
        // Erste Anfrage immer mitschicken, danach höchstens die letzten 10 Nachrichten (Kosten, Länge)
        var context = history
        if context.count > 11 { context = [context[0]] + context.suffix(10) }
        let model = context.contains { !$0.images.isEmpty } ? "mistral-small-latest" : settings.codeModel
        task = Task { @MainActor in
            do {
                for try await c in MistralClient.shared.stream(key: settings.key, model: model, messages: [Self.system] + context + [ask], temperature: 0.2) {
                    if idx < followUps.count { followUps[idx].answer += c }
                }
                if !Task.isCancelled, idx < followUps.count, !followUps[idx].answer.isEmpty {
                    history += [ask, ApiMessage(role: "assistant", text: followUps[idx].answer)]
                }
            } catch {
                ErrorLog.report(error, context: "Code")
                if !Task.isCancelled { self.error = friendly(error) }
            }
            busy = false
        }
    }
}

/// Eine Nachfrage im Code-Assistenten mit ihrer Antwort.
struct CodeTurn: Identifiable {
    let id = UUID()
    let question: String
    var answer = ""
}
