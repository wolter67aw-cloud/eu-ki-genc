import SwiftUI

struct RootView: View {
    @EnvironmentObject private var settings: AppSettings
    @State private var tab = 5
    @State private var showOnboarding = false
    @State private var whatsNew: [WhatsNewEntry] = []

    var body: some View {
        TabView(selection: $tab) {
            StartView(openTab: { tab = $0 })
                .tabItem { Label(L("Start"), systemImage: "house") }.tag(5)
            ChatView()
                .tabItem { Label(L("Chat"), systemImage: "bubble.left.and.bubble.right") }.tag(0)
            // Neues Design: vier Tabs – „Studio“ und „Code“ stehen ganz oben unter „Werkzeuge“
            ToolsView()
                .tabItem { Label(L("Werkzeuge"), systemImage: "square.grid.2x2") }.tag(2)
            SettingsView()
                .tabItem { Label(L("Optionen"), systemImage: "gearshape") }.tag(4)
        }
        .onAppear {
            let appearance = UITabBarAppearance()
            appearance.configureWithOpaqueBackground()
            appearance.backgroundColor = UIColor(Theme.navy)
            UITabBar.appearance().standardAppearance = appearance
            UITabBar.appearance().scrollEdgeAppearance = appearance
            let nav = UINavigationBarAppearance()
            nav.configureWithTransparentBackground()
            nav.titleTextAttributes = [.foregroundColor: UIColor(Theme.text)]
            nav.largeTitleTextAttributes = [.foregroundColor: UIColor(Theme.text)]
            UINavigationBar.appearance().standardAppearance = nav
            UINavigationBar.appearance().scrollEdgeAppearance = nav
            if settings.aiConsent && !settings.onboardingDone { showOnboarding = true }
            // „Was ist neu“ einmal nach einem Update – nicht bei einer Neuinstallation
            whatsNew = WhatsNew.pending(freshInstall: !settings.onboardingDone)
            refreshModelsIfNeeded()
            // Musik beim Start (falls eingeschaltet): Nr. 1 der Charts als Hörprobe
            ChartMusic.shared.playOnStart(settings: settings)
        }
        // Leiste „Nr. 1 der Charts“ über der Tab-Leiste, solange die Hörprobe läuft
        .overlay(alignment: .bottom) { NowPlayingBar().padding(.bottom, 56) }
        // Datenschutz-Hinweis: einmal zustimmen, bevor Daten an KI-Dienste gehen (auch für bisherige Nutzer)
        .fullScreenCover(isPresented: Binding(get: { !settings.aiConsent }, set: { _ in })) {
            ConsentView {
                settings.aiConsent = true
                Task { await Plus.shared.refresh() }
                if !settings.onboardingDone {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.7) { showOnboarding = true }
                }
            }
            .interactiveDismissDisabled()
        }
        .sheet(isPresented: $showOnboarding) {
            OnboardingView { settings.onboardingDone = true; showOnboarding = false; if !settings.hasKey && !Plus.shared.freeOpen { tab = 4 } }
                .interactiveDismissDisabled()
        }
        .sheet(isPresented: Binding(get: { !whatsNew.isEmpty && !showOnboarding && settings.aiConsent },
                                    set: { if !$0 { WhatsNew.markSeen(); whatsNew = [] } })) {
            WhatsNewView(entries: whatsNew) { WhatsNew.markSeen(); whatsNew = [] }
                .presentationDetents([.medium, .large])
        }
    }
}

extension RootView {
    /// Hält die KI-Modelle aktuell: lädt einmal pro Woche die Mistral-Modellliste neu und
    /// stellt auf das Standardmodell um, falls ein gewähltes Modell abgeschaltet wurde.
    func refreshModelsIfNeeded() {
        let own = settings.apiKey.trimmingCharacters(in: .whitespacesAndNewlines)
        let last = UserDefaults.standard.double(forKey: "models_refreshed_at")
        guard !own.isEmpty, Date().timeIntervalSince1970 - last > 7 * 86_400 else { return }
        Task {
            guard let models = try? await MistralClient.shared.listModels(key: own), !models.isEmpty else { return }
            UserDefaults.standard.set(Date().timeIntervalSince1970, forKey: "models_refreshed_at")
            settings.cachedModels = models
            if !models.contains(settings.chatModel) { settings.chatModel = "mistral-small-latest" }
            if !models.contains(settings.codeModel) { settings.codeModel = "codestral-latest" }
        }
    }
}

/// Datenschutz-Hinweis mit Zustimmung vor der ersten KI-Nutzung.
struct ConsentView: View {
    let accept: () -> Void
    @State private var declined = false

    static let privacyURL = URL(string: "https://github.com/wolter67aw-cloud/eu-ki-genc/blob/main/docs/datenschutz.md")!

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Image(systemName: "lock.shield").font(.system(size: 44)).foregroundStyle(Theme.cyan)
                    .frame(maxWidth: .infinity)
                    .accessibilityHidden(true)
                Text(L("Datenschutz-Hinweis")).font(.title.bold())
                    .frame(maxWidth: .infinity)
                    .accessibilityAddTraits(.isHeader)
                Text(L("KI-GenC arbeitet mit künstlicher Intelligenz externer Anbieter. Wenn du eine KI-Funktion nutzt, werden deine Eingaben – Texte, angehängte Fotos, Videos, Dateien und Sprachaufnahmen – an Mistral AI (Paris, Rechenzentren in der EU) gesendet und dort verarbeitet. Für Bilder kann je nach Einstellung Pollinations.ai oder Black Forest Labs genutzt werden. Im kostenlosen Mistral-Tarif können Anfragen zum Training der KI-Modelle verwendet werden."))
                Text(L("Ohne eigenen Schlüssel laufen Anfragen in der Gratis-Stufe und mit KI-GenC Plus über den KI-GenC-Server in Frankreich, der keine Inhalte speichert."))
                Text(L("Unterhaltungen, Bilder und Einstellungen bleiben auf deinem Gerät. Es gibt keine Werbung und kein Tracking."))
                Text(L("Bitte gib keine sensiblen Daten wie Passwörter oder Gesundheitsdaten ein. Deine Zustimmung kannst du jederzeit unter Optionen widerrufen."))
                    .foregroundStyle(Theme.secondaryText)
                Link(destination: Self.privacyURL) {
                    Label(L("Datenschutzerklärung lesen"), systemImage: "arrow.up.right.square")
                }
                .foregroundStyle(Theme.cyan)
                if declined {
                    Text(L("Ohne deine Zustimmung kann KI-GenC keine Anfragen an die KI senden. Du kannst jederzeit später zustimmen."))
                        .font(.callout).foregroundStyle(.orange)
                }
                GradientButton(title: "Zustimmen", icon: "checkmark", action: accept)
                Button(L("Ablehnen")) { declined = true }
                    .frame(maxWidth: .infinity)
                    .foregroundStyle(Theme.secondaryText)
            }
            .padding(24)
        }
        .background(Theme.backgroundGradient.ignoresSafeArea())
        .preferredColorScheme(Theme.current.dark ? .dark : .light)
    }
}

struct OnboardingView: View {
    @EnvironmentObject private var settings: AppSettings
    let done: () -> Void

    private let items: [(String, String, String)] = [
        ("bubble.left.and.bubble.right", "Chat", "Frag die KI, häng Fotos, Videos oder Dateien an und lass dir Antworten vorlesen."),
        ("wand.and.stars", "Studio", "Texte, E-Mails, Berichte, Übersetzungen und Bilder erzeugen – mit Vorlagen."),
        ("square.grid.2x2", "Werkzeuge", "Fotos bearbeiten, Audio transkribieren, recherchieren, Daten analysieren, Aufgaben planen."),
        ("chevron.left.forwardslash.chevron.right", "Code", "Programme und Automationen erstellen und erklären lassen."),
        ("lock.shield", "Datenschutz", "Die KI läuft bei Mistral AI in der EU. Dein Schlüssel liegt sicher im Schlüsselbund."),
    ]

    var body: some View {
        ScrollView {
            VStack(spacing: 18) {
                Image("Logo").resizable().scaledToFit().frame(width: 110, height: 110)
                Text(L("Willkommen bei KI-GenC")).font(.title.bold())
                Picker(selection: $settings.appLanguage) {
                    ForEach(I18n.languages, id: \.id) { l in Text(l.id == "system" ? L(l.name) : l.name).tag(l.id) }
                } label: { Label("Sprache · Language", systemImage: "globe") }
                .pickerStyle(.menu).tint(Theme.cyan)
                ForEach(items, id: \.1) { icon, title, text in
                    HStack(alignment: .top, spacing: 14) {
                        Image(systemName: icon).font(.title2).foregroundStyle(Theme.cyan).frame(width: 34)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(L(title)).font(.headline)
                            Text(L(text)).font(.callout).foregroundStyle(Theme.secondaryText)
                        }
                        Spacer()
                    }
                    .card()
                }
                Text(L(Beta.sharedKey != nil ? "In der Testversion ist bereits ein Mistral-Schlüssel hinterlegt – du kannst sofort loslegen."
                       : Plus.shared.freeOpen ? "Du kannst sofort loslegen: 10 KI-Anfragen am Tag sind kostenlos, ohne Anmeldung."
                       : "Zum Start brauchst du einen API-Schlüssel von console.mistral.ai (Konto mit Guthaben). Er wird unter „Optionen“ eingetragen. Hast du einen Tester-Zugangscode, kannst du ihn dort ebenfalls eintragen – dann ist kein eigener Schlüssel nötig."))
                    .font(.footnote).foregroundStyle(Theme.secondaryText).multilineTextAlignment(.center)
                GradientButton(title: "Los geht's", icon: "arrow.right", action: done)
            }
            .padding(20)
        }
        .background(Theme.backgroundGradient.ignoresSafeArea())
        .preferredColorScheme(Theme.current.dark ? .dark : .light)
    }
}

/// Zugangscode-Abfrage und Ablauf-Sperre der Testversion.
struct BetaGateView<Content: View>: View {
    @ViewBuilder let content: () -> Content
    @State private var unlocked = Beta.storedCode != nil
    @State private var keyReady = !Beta.hasSharedKey && !Beta.hasSharedBflKey
    @State private var code = ""
    @State private var error: String?

    var body: some View {
        if !Beta.isBeta || Beta.isExpired {
            // Nach dem Ende der Testphase bleibt die App offen: nutzbar mit eigenem Mistral-Schlüssel oder KI-GenC Plus.
            // Es endet nur der eingebaute Test-Schlüssel (siehe Beta.sharedKey).
            content()
        } else if unlocked || !Beta.codeRequired {
            if keyReady || (Beta.storedCode == nil && !Beta.autoKeyAvailable) {
                content()
            } else {
                ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(Theme.backgroundGradient.ignoresSafeArea())
                    .task {
                        // Test-Schlüssel freischalten, damit Tester keinen eigenen Mistral-Schlüssel brauchen
                        _ = await Task.detached(priority: .userInitiated) { Beta.ensureSharedKey() }.value
                        AppSettings.shared.objectWillChange.send()
                        keyReady = true
                    }
            }
        } else {
            gate {
                Image("Logo").resizable().scaledToFit().frame(width: 100, height: 100)
                Text(L("KI-GenC Testversion")).font(.title.bold())
                Text(L("Bitte gib deinen persönlichen Zugangscode ein. Gültig bis \(Beta.expiryText)."))
                    .multilineTextAlignment(.center).foregroundStyle(Theme.secondaryText)
                // „KIG-“ steht fest davor – getippt werden nur die 8 Zeichen dahinter
                HStack(spacing: 4) {
                    Text(L("KIG-")).font(.title3.monospaced()).foregroundStyle(Theme.secondaryText)
                    TextField(L("XXXX-XXXX"), text: $code)
                        .textInputAutocapitalization(.characters)
                        .autocorrectionDisabled()
                        .keyboardType(.asciiCapable)
                        .font(.title3.monospaced())
                }
                .padding(12)
                .background(Theme.cardHigh, in: RoundedRectangle(cornerRadius: 12))
                Text(L("Nur die 8 Zeichen nach „KIG-“ eingeben, z. B. ABCD-1234."))
                    .font(.footnote).foregroundStyle(Theme.secondaryText)
                if let error { Text(L(error)).foregroundStyle(.orange).font(.callout) }
                GradientButton(title: "Freischalten", icon: "lock.open") {
                    if Beta.isValid(code) {
                        Beta.store(code)
                        unlocked = true
                    } else {
                        error = "Dieser Code ist nicht gültig."
                    }
                }
            }
        }
    }

    private func gate<V: View>(@ViewBuilder _ inner: () -> V) -> some View {
        // Scrollbar, damit im Querformat (wenig Höhe, Tastatur) nichts abgeschnitten wird; hochkant weiterhin mittig
        let content = inner()
        return GeometryReader { geo in
            ScrollView {
                VStack(spacing: 18) { content }
                    .padding(28)
                    .frame(maxWidth: 560)
                    .frame(maxWidth: .infinity, minHeight: geo.size.height)
            }
            .scrollDismissesKeyboard(.interactively)
        }
        .background(Theme.backgroundGradient.ignoresSafeArea())
    }
}

/// Kleine Leiste „Nr. 1 der Charts“ mit Stopp und „Ganzen Song öffnen“.
struct NowPlayingBar: View {
    @ObservedObject private var music = ChartMusic.shared
    @Environment(\.openURL) private var openURL

    var body: some View {
        if let t = music.track {
            HStack(spacing: 10) {
                Image(systemName: "music.note").foregroundStyle(Theme.cyan)
                VStack(alignment: .leading, spacing: 2) {
                    Text(L("Nr. 1 · \(t.genre) · Hörprobe via Deezer")).font(.caption2).foregroundStyle(Theme.secondaryText)
                    Text(L("\(t.title) – \(t.artist)")).font(.callout.weight(.semibold)).lineLimit(1).foregroundStyle(Theme.text)
                }
                Spacer(minLength: 0)
                Button { music.stop(); openURL(t.link) } label: { Image(systemName: "arrow.up.right.square").font(.title3) }
                    .accessibilityLabel("Ganzen Song öffnen")
                Button { music.stop() } label: { Image(systemName: "xmark.circle.fill").font(.title3) }
                    .accessibilityLabel("Musik stoppen")
            }
            .padding(.horizontal, 14).padding(.vertical, 10)
            .background(Theme.cardHigh, in: RoundedRectangle(cornerRadius: 16))
            .shadow(radius: 6, y: 2)
            .padding(.horizontal, 12)
            .transition(.move(edge: .bottom).combined(with: .opacity))
            .accessibilityElement(children: .contain)
        }
    }
}
