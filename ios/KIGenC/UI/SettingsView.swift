import SwiftUI

struct SettingsView: View {
    @EnvironmentObject private var settings: AppSettings
    @ObservedObject private var music = ChartMusic.shared
    @ObservedObject private var memory = MemoryStore.shared
    @ObservedObject private var plus = Plus.shared
    @State private var versionTaps = 0
    @State private var keyInput = ""
    @State private var bflInput = ""
    @State private var testStatus: String?
    @State private var testing = false
    @State private var showLog = false
    @State private var showWhatsNew = false
    @State private var showRevoke = false
    @State private var confirmDelete = false
    @State private var codeInput = ""
    @State private var codeError: String?
    @State private var codeBusy = false

    private var version: String {
        let v = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0"
        let b = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"
        return "\(v) (\(b))"
    }

    var body: some View {
        NavigationStack {
            Form {
                // KI-GenC Plus (Abo): vorerst nur für Tester sichtbar (siehe PlusConfig.isPublic)
                if plus.visible { PlusSection() }

                Section {
                    if Beta.isExpired && !settings.hasKey {
                        Text(L("Die Testphase ist beendet – der eingebaute Test-Schlüssel gilt nicht mehr. Trage hier deinen eigenen Mistral-Schlüssel ein."))
                            .font(.callout).foregroundStyle(.orange)
                    }
                    if settings.usesTestKey {
                        Text(L("✓ Test-Schlüssel aktiv – für die Testversion ist bereits ein Mistral-Schlüssel hinterlegt. Du musst nichts eintragen. Optional kannst du deinen eigenen verwenden."))
                            .font(.callout).foregroundStyle(Theme.cyan)
                    }
                    SecureField(L(!settings.apiKey.isEmpty ? "•••••••• (gespeichert)" : "Eigenen Mistral-API-Schlüssel einfügen"), text: $keyInput)
                        .textInputAutocapitalization(.never).autocorrectionDisabled()
                        .accessibilityLabel(L(!settings.apiKey.isEmpty ? "Mistral-API-Schlüssel, bereits gespeichert" : "Eigenen Mistral-API-Schlüssel einfügen"))
                    HStack {
                        Button(L("Speichern")) { settings.apiKey = keyInput; keyInput = ""; Task { await test() } }
                            .disabled(keyInput.trimmingCharacters(in: .whitespaces).isEmpty)
                            .accessibilityLabel(L("Mistral-Schlüssel speichern"))
                        Spacer()
                        Button { Task { await test() } } label: { HStack { if testing { ProgressView() }; Text(L("Testen")) } }
                            .disabled(!settings.hasKey || testing)
                            .accessibilityLabel(L("Mistral-Schlüssel testen"))
                            .accessibilityValue(testing ? L("läuft …") : "")
                    }
                    if let testStatus { Text(L(testStatus)).font(.caption).foregroundStyle(testStatus.hasPrefix("✅") ? .green : .orange) }
                    Link(L("Kostenlosen Schlüssel holen (console.mistral.ai)"), destination: URL(string: "https://console.mistral.ai/api-keys")!).font(.callout)
                    if !settings.apiKey.isEmpty { Button(L("Schlüssel entfernen"), role: .destructive) { settings.apiKey = "" } }
                } header: { sectionTitle("Mistral AI") } footer: { Text(L("Der Schlüssel wird nur im iOS-Schlüsselbund dieses Geräts gespeichert.")) }
                .listRowBackground(Theme.card)

                Section {
                    Picker(selection: $settings.appLanguage) {
                        // Sprachnamen nicht übersetzen – außer „Gerätesprache“
                        ForEach(I18n.languages, id: \.id) { l in Text(l.id == "system" ? L(l.name) : l.name).tag(l.id) }
                    } label: {
                        Label(L("App-Sprache"), systemImage: "globe")
                    }
                } header: { Text(L("App-Sprache") + " · Language").accessibilityAddTraits(.isHeader) } footer: { Text(L("Gilt für die ganze App und die Antworten der KI.")) }
                .listRowBackground(Theme.card)

                Section {
                    Picker(L("Erscheinungsbild"), selection: Binding(get: { Theme.current.dark }, set: { settings.setDarkAppearance($0) })) {
                        Text(L("Hell")).tag(false)
                        Text(L("Dunkel")).tag(true)
                    }
                    .pickerStyle(.segmented)
                    .accessibilityLabel(L("Erscheinungsbild"))
                    DesignPicker(selected: $settings.design)
                        .listRowInsets(EdgeInsets(top: 8, leading: 12, bottom: 8, trailing: 12))
                } header: { sectionTitle("Design") } footer: { Text(L("Wähle eine Oberfläche – wie die Skins eines Synthesizers. Die Änderung gilt sofort.")) }
                .listRowBackground(Theme.card)

                Section {
                    AppIconPicker()
                        .listRowInsets(EdgeInsets(top: 8, leading: 12, bottom: 8, trailing: 12))
                } header: { sectionTitle("App-Symbol") } footer: { Text(L("Symbol auf dem Home-Bildschirm. iOS bestätigt den Wechsel kurz mit einer Meldung.")) }
                .listRowBackground(Theme.card)

                Section {
                    Picker(selection: $settings.textSize) {
                        ForEach(AppSettings.textSizes, id: \.steps) { Text(L($0.name)).tag($0.steps) }
                    } label: {
                        Label(L("Schriftgröße"), systemImage: "textformat.size")
                    }
                    .pickerStyle(.segmented)
                    .accessibilityLabel(L("Schriftgröße"))
                    Text(L("So sieht Text in der App aus."))
                        .font(.body)
                        .foregroundStyle(.secondary)
                } header: { sectionTitle("Schriftgröße") } footer: { Text(L("Gilt zusätzlich zur Textgröße in den iOS-Einstellungen (Anzeige & Helligkeit).")) }
                .listRowBackground(Theme.card)

                Section {
                    Picker(L("Chat"), selection: $settings.chatModel) { ForEach(models(AppSettings.defaultChatModels, settings.chatModel), id: \.self) { Text(L($0)) } }
                    Picker(L("Code"), selection: $settings.codeModel) { ForEach(models(AppSettings.defaultCodeModels, settings.codeModel), id: \.self) { Text(L($0)) } }
                    Toggle(L("Antworten automatisch vorlesen"), isOn: $settings.autoSpeak)
                } header: { sectionTitle("Modelle") }
                .listRowBackground(Theme.card)

                Section {
                    Toggle(L("Gedächtnis nutzen"), isOn: $settings.memoryEnabled)
                    if settings.memoryEnabled {
                        Toggle(L("Automatisch dazulernen"), isOn: $settings.memoryAuto)
                    }
                    NavigationLink {
                        MemoryView()
                    } label: {
                        LabeledContent(L("Gemerktes ansehen"), value: memory.facts.isEmpty ? L("leer") : "\(memory.facts.count)")
                    }
                } header: { sectionTitle("Gedächtnis") } footer: {
                    Text(L("Die KI kennt in jedem Chat, was sie sich über dich gemerkt hat – z. B. nach „Merk dir, dass …“. Gespeichert nur auf diesem Gerät, bei Anfragen an Mistral mitgeschickt. Keine sensiblen Angaben beim automatischen Lernen."))
                }
                .listRowBackground(Theme.card)

                Section {
                    Toggle(L("Nr. 1 der Charts beim Start"), isOn: $settings.startMusic)
                    if settings.startMusic {
                        Picker(L("Genre"), selection: $settings.musicGenre) {
                            ForEach(ChartMusic.genres, id: \.id) { Text(L($0.name)).tag($0.id) }
                        }
                        if music.track != nil || music.loading {
                            Button { music.stop() } label: { Label(L("Stoppen"), systemImage: "stop.circle") }
                        } else {
                            Button { music.play(genre: settings.musicGenre) } label: { Label(L("Jetzt anhören"), systemImage: "music.note") }
                        }
                        if let e = music.error { Text(L(e)).font(.caption).foregroundStyle(.orange) }
                    }
                } header: { sectionTitle("Musik beim Start") } footer: {
                    Text(L("Beim Öffnen der App läuft eine 30-Sekunden-Hörprobe der aktuellen Nr. 1 (Deezer) – nicht bei Lautlos-Schalter und nicht, wenn schon Musik läuft. Dazu verbindet sich die App mit Deezer."))
                }
                .listRowBackground(Theme.card)

                Section {
                    Picker(L("Bildgenerator"), selection: $settings.imageProvider) { ForEach(ImageProvider.allCases) { Text(L($0.title)).tag($0) } }
                    Text(L(settings.imageProvider.detail)).font(.caption).foregroundStyle(Theme.secondaryText)
                    if settings.usesTestBflKey {
                        Text(L("✓ Test-Schlüssel aktiv – in der Testversion ist bereits ein Black-Forest-Labs-Schlüssel hinterlegt. Du musst nichts eintragen."))
                            .font(.caption).foregroundStyle(Theme.cyan)
                    }
                    SecureField(L(settings.hasOwnBflKey ? "•••••••• (gespeichert)" : "Black-Forest-Labs-Schlüssel (optional)"), text: $bflInput)
                        .textInputAutocapitalization(.never).autocorrectionDisabled()
                        .accessibilityLabel(L(settings.hasOwnBflKey ? "Black-Forest-Labs-Schlüssel, bereits gespeichert" : "Black-Forest-Labs-Schlüssel (optional)"))
                    HStack {
                        Button(L("Speichern")) { settings.bflKey = bflInput; bflInput = "" }.disabled(bflInput.isEmpty)
                            .accessibilityLabel(L("Black-Forest-Labs-Schlüssel speichern"))
                        Spacer()
                        if settings.hasOwnBflKey { Button(L("Entfernen"), role: .destructive) { settings.bflKey = "" }.accessibilityLabel(L("Black-Forest-Labs-Schlüssel entfernen")) }
                    }
                    Link(L("Schlüssel holen (dashboard.bfl.ai)"), destination: URL(string: "https://dashboard.bfl.ai")!).font(.callout)
                } header: { sectionTitle("Bilder") } footer: { Text(L("Mit Black-Forest-Labs-Schlüssel werden Fotos gesichtstreu bearbeitet (FLUX Kontext).")) }
                .listRowBackground(Theme.card)

                if Beta.isBeta && !Beta.isExpired {
                    Section {
                        LabeledContent(L("Gültig bis"), value: Beta.expiryText)
                        LabeledContent(L("Verbleibend"), value: L("\(Beta.daysLeft) Tage"))
                        if let c = Beta.storedCode {
                            LabeledContent(L("Zugangscode"), value: c)
                        } else if Beta.autoKeyAvailable && Beta.sharedKey != nil {
                            Text(L("✓ Test-Schlüssel ist bereits hinterlegt (bis \(Beta.expiryText)) – du musst nichts eintragen."))
                                .font(.callout).foregroundStyle(Theme.cyan)
                        } else {
                            // Freiwillig: schaltet den Test-Schlüssel frei (dann ist kein eigener Mistral-Schlüssel nötig)
                            HStack(spacing: 4) {
                                Text(L("KIG-")).font(.body.monospaced()).foregroundStyle(Theme.secondaryText)
                                TextField(L("Tester-Zugangscode (optional)"), text: $codeInput)
                                    .textInputAutocapitalization(.characters).autocorrectionDisabled()
                                    .keyboardType(.asciiCapable).font(.body.monospaced())
                            }
                            Button {
                                guard Beta.isValid(codeInput) else { codeError = "Dieser Code ist nicht gültig."; return }
                                let c = codeInput
                                Beta.store(c)
                                codeError = nil; codeInput = ""; codeBusy = true
                                Task {
                                    _ = await Task.detached(priority: .userInitiated) { Beta.unlockSharedKey(c) }.value
                                    codeBusy = false
                                    settings.objectWillChange.send()
                                }
                            } label: { HStack { if codeBusy { ProgressView() }; Text(L("Code einlösen")) } }
                            .disabled(codeInput.trimmingCharacters(in: .whitespaces).isEmpty || codeBusy)
                            if let codeError { Text(L(codeError)).font(.caption).foregroundStyle(.orange) }
                        }
                        ShareLink(item: feedbackText) { Label(L("Feedback senden"), systemImage: "paperplane") }
                        Text(L("Updates kommen automatisch über die TestFlight-App.")).font(.caption).foregroundStyle(Theme.secondaryText)
                    } header: { sectionTitle("Testversion") }
                    .listRowBackground(Theme.card)
                }

                Section {
                    Button { showLog = true } label: { Label(L("Fehlerprotokoll"), systemImage: "ladybug") }
                    Link(destination: URL(string: "https://github.com/wolter67aw-cloud/eu-ki-genc/blob/main/docs/datenschutz.md")!) { Label(L("Datenschutz"), systemImage: "hand.raised") }
                    Button { showRevoke = true } label: { Label(L("Zustimmung zur KI-Nutzung widerrufen"), systemImage: "lock.shield") }
                    Button { settings.onboardingDone = false } label: { Label(L("Einführung erneut zeigen (beim nächsten Start)"), systemImage: "questionmark.circle") }
                    Button(role: .destructive) { confirmDelete = true } label: { Label(L("Alle Chats & Ergebnisse löschen"), systemImage: "trash") }
                } header: { sectionTitle("Hilfe & Daten") }
                .listRowBackground(Theme.card)

                Section {
                    LabeledContent(L("Version"), value: version)
                        // Fünfmal tippen schaltet die Plus-Vorschau für Tester frei (solange Plus noch nicht öffentlich ist)
                        .contentShape(Rectangle())
                        .onTapGesture {
                            versionTaps += 1
                            if versionTaps >= 5 { versionTaps = 0; plus.unlockPreview() }
                        }
                    Button { showWhatsNew = true } label: { Label(L("Was ist neu?"), systemImage: "sparkles") }
                    LabeledContent(L("KI-Anbieter"), value: "Mistral AI (Paris, EU)")
                }
                .listRowBackground(Theme.card)
            }
            .clearListBackground()
            // VoiceOver: Ergebnis von „Testen“ bzw. „Code einlösen“ ansagen
            .announceChanges(testStatus, music.error, codeError)
            .navigationTitle(L("Optionen"))
            .confirmationDialog(L("Wirklich alle Chats, Aufgaben und Ergebnisse löschen?"), isPresented: $confirmDelete, titleVisibility: .visible) {
                Button(L("Löschen"), role: .destructive) {
                    Store.deleteAll()
                    ConversationStore.shared.conversations = []
                    ResultStore.shared.results = []
                    TaskStore.shared.tasks = []
                }
            }
            .sheet(isPresented: $showLog) { LogView() }
            .sheet(isPresented: $showWhatsNew) { WhatsNewView(entries: WhatsNew.all()) { showWhatsNew = false } }
            .confirmationDialog(L("Zustimmung widerrufen?"), isPresented: $showRevoke, titleVisibility: .visible) {
                Button(L("Widerrufen"), role: .destructive) { settings.aiConsent = false }
                Button(L("Abbrechen"), role: .cancel) {}
            } message: {
                Text(L("Ohne deine Zustimmung sendet KI-GenC keine Daten mehr an KI-Dienste. Der Datenschutz-Hinweis erscheint sofort erneut; deine gespeicherten Daten bleiben erhalten."))
            }
        }
    }

    /// Abschnittstitel – als Überschrift markiert, damit VoiceOver von Abschnitt zu Abschnitt springen kann.
    private func sectionTitle(_ text: String) -> some View {
        Text(L(text)).accessibilityAddTraits(.isHeader)
    }

    private var feedbackText: String {
        "Feedback zu KI-GenC (iOS \(version), Code \(Beta.storedCode ?? "-")):\n\n"
    }

    private func models(_ defaults: [String], _ current: String) -> [String] {
        var list = settings.cachedModels.isEmpty ? defaults : settings.cachedModels
        if !list.contains(current) { list.insert(current, at: 0) }
        return list
    }

    @MainActor
    private func test() async {
        testing = true
        testStatus = nil   // damit auch ein gleiches Ergebnis erneut angesagt wird
        defer { testing = false }
        do {
            let models = try await MistralClient.shared.listModels(key: settings.key)
            settings.cachedModels = models
            testStatus = "✅ Schlüssel funktioniert – \(models.count) Modelle verfügbar."
        } catch {
            testStatus = "⚠️ " + friendly(error)
        }
    }
}

struct LogView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var text = ErrorLog.text

    var body: some View {
        NavigationStack {
            ScrollView {
                Text(text.isEmpty ? L("Keine Fehler protokolliert. 🎉") : text)
                    .font(.system(.footnote, design: .monospaced)).textSelection(.enabled)
                    .frame(maxWidth: .infinity, alignment: .leading).padding()
            }
            .background(Theme.backgroundGradient.ignoresSafeArea())
            .navigationTitle(L("Fehlerprotokoll"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button(L("Fertig")) { dismiss() } }
                ToolbarItem(placement: .topBarLeading) { ShareLink(item: text) { Image(systemName: "square.and.arrow.up") }.disabled(text.isEmpty).accessibilityLabel(L("Fehlerprotokoll teilen")) }
                ToolbarItem(placement: .destructiveAction) { Button(L("Leeren")) { ErrorLog.clear(); text = "" } }
            }
        }
        .preferredColorScheme(Theme.current.dark ? .dark : .light)
    }
}

/// Gedächtnis ansehen, bearbeiten, ergänzen und löschen.
struct MemoryView: View {
    @ObservedObject private var memory = MemoryStore.shared
    @ObservedObject private var plus = Plus.shared
    @State private var versionTaps = 0
    @State private var newFact = ""
    @State private var editing: MemoryFact?
    @State private var editText = ""
    @State private var confirmClear = false

    var body: some View {
        List {
            Section {
                Text(L("Das weiß die KI über dich. Im Chat kannst du sagen „Merk dir, dass …“."))
                    .font(.caption).foregroundStyle(Theme.secondaryText)
            }
            .listRowBackground(Color.clear)
            Section {
                if memory.facts.isEmpty { Text(L("Noch nichts gemerkt.")).foregroundStyle(Theme.secondaryText) }
                ForEach(memory.facts) { f in
                    Button { editing = f; editText = f.text } label: { Text(L(f.text)).foregroundStyle(Theme.text) }
                        .accessibilityHint(L("Bearbeiten"))
                }
                .onDelete { idx in idx.map { memory.facts[$0].id }.forEach(memory.delete) }
            }
            .listRowBackground(Theme.card)
            Section(L("Selbst hinzufügen")) {
                HStack {
                    TextField(L("z. B. „Heißt Andy und wohnt in Köln“"), text: $newFact)
                    Button(L("Merken")) { memory.add(newFact); newFact = "" }
                        .disabled(newFact.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .listRowBackground(Theme.card)
        }
        .clearListBackground()
        .navigationTitle(L("Gedächtnis"))
        .toolbar {
            if !memory.facts.isEmpty {
                ToolbarItem(placement: .destructiveAction) { Button(L("Alles vergessen"), role: .destructive) { confirmClear = true } }
            }
        }
        .alert(L("Bearbeiten"), isPresented: Binding(get: { editing != nil }, set: { if !$0 { editing = nil } })) {
            TextField(L("Eintrag"), text: $editText)
            Button(L("Speichern")) { if let e = editing { memory.update(e.id, editText) }; editing = nil }
            Button(L("Abbrechen"), role: .cancel) { editing = nil }
        }
        .confirmationDialog(L("Alle \(memory.facts.count) Einträge vergessen?"), isPresented: $confirmClear, titleVisibility: .visible) {
            Button(L("Alles vergessen"), role: .destructive) { memory.clear() }
        }
    }
}
