import SwiftUI

// Werkzeug „Sport“: Sportart wählen, dann Trainingsplan, Technik, Regeln & Taktik oder Wettkampf-Vorbereitung.
// Jede Sportart ist EIN Eintrag in `Sport.all` (gleiche Liste wie in der Android-App, SportTool.kt) –
// eine weitere Sportart braucht nur einen neuen Eintrag, keinen neuen Bildschirm.

/// Auswahlgruppe, die nur eine Sportart hat (z. B. „Position“ beim Fußball, „Bahnart“ beim Kegeln).
struct SportGroup: Hashable {
    let label: String
    let options: [String]
}

struct Sport: Identifiable, Hashable {
    let id: String
    let title: String
    let symbol: String
    let hue: TileHue
    /// Typische Ziele für den Trainingsplan.
    let goals: [String]
    /// Beispiele im Feld „Welche Übung oder Technik?“.
    let hint: String
    var extra: SportGroup? = nil

    static let all: [Sport] = [
        Sport(id: "laufen", title: "Laufen", symbol: "figure.run", hue: .cyan,
              goals: ["Fit bleiben", "5 km schaffen", "10 km schaffen", "Halbmarathon", "Marathon"],
              hint: "z. B. Lauf-ABC, Atmung, Schrittfrequenz"),
        Sport(id: "kraft", title: "Krafttraining", symbol: "dumbbell", hue: .orange,
              goals: ["Muskelaufbau", "Kraft steigern", "Abnehmen", "Fit bleiben"],
              hint: "z. B. Kniebeuge, Kreuzheben, Klimmzug",
              extra: SportGroup(label: "Ausrüstung", options: ["Fitnessstudio", "Hanteln zu Hause", "Nur Körpergewicht"])),
        Sport(id: "rad", title: "Radfahren", symbol: "bicycle", hue: .green,
              goals: ["Fit bleiben", "Längere Touren", "Schneller werden", "Radmarathon"],
              hint: "z. B. Trittfrequenz, Bergauffahren, Kurventechnik"),
        Sport(id: "schwimmen", title: "Schwimmen", symbol: "figure.pool.swim", hue: .blue,
              goals: ["Fit bleiben", "Technik verbessern", "Längere Strecken", "Wettkampfvorbereitung"],
              hint: "z. B. Kraul-Atmung, Wende, Beinschlag",
              extra: SportGroup(label: "Schwimmlage", options: ["Kraul", "Brust", "Rücken", "Gemischt"])),
        Sport(id: "fussball", title: "Fußball", symbol: "soccerball", hue: .teal,
              goals: ["Kondition", "Technik am Ball", "Schnelligkeit", "Saisonvorbereitung"],
              hint: "z. B. Passspiel, Torschuss, Abseitsregel",
              extra: SportGroup(label: "Position", options: ["Tor", "Abwehr", "Mittelfeld", "Sturm"])),
        Sport(id: "yoga", title: "Yoga", symbol: "figure.yoga", hue: .violet,
              goals: ["Beweglichkeit", "Entspannung", "Kraft & Haltung", "Tägliche Routine"],
              hint: "z. B. Sonnengruß, herabschauender Hund, Atemübung"),
        Sport(id: "wandern", title: "Wandern", symbol: "figure.hiking", hue: .amber,
              goals: ["Ausdauer aufbauen", "Lange Tagestour", "Mehrtagestour", "Höhenmeter schaffen"],
              hint: "z. B. Stockeinsatz, Bergabgehen, Pausen einteilen"),
        Sport(id: "tennis", title: "Tennis", symbol: "tennisball", hue: .green,
              goals: ["Technik verbessern", "Aufschlag verbessern", "Kondition", "Turniervorbereitung"],
              hint: "z. B. Vorhand, Aufschlag, Zählweise"),
        Sport(id: "handball", title: "Handball", symbol: "figure.handball", hue: .pink,
              goals: ["Kondition", "Wurfkraft", "Schnelligkeit", "Saisonvorbereitung"],
              hint: "z. B. Sprungwurf, Schrittregel, Abwehrarbeit",
              extra: SportGroup(label: "Position", options: ["Tor", "Rückraum", "Außen", "Kreis"])),
        Sport(id: "basketball", title: "Basketball", symbol: "basketball", hue: .orange,
              goals: ["Wurf verbessern", "Ballhandling", "Sprungkraft", "Kondition"],
              hint: "z. B. Korbleger, Dribbling, Schrittfehler"),
        Sport(id: "kampfsport", title: "Kampfsport", symbol: "figure.martial.arts", hue: .blue,
              goals: ["Technik verbessern", "Kondition", "Beweglichkeit", "Prüfung oder Wettkampf"],
              hint: "z. B. Fauststoß, Fallschule, Kombinationen"),
        Sport(id: "tanzen", title: "Tanzen", symbol: "figure.dance", hue: .pink,
              goals: ["Grundschritte lernen", "Haltung & Führung", "Kondition", "Auftritt oder Turnier"],
              hint: "z. B. Walzer-Grundschritt, Drehung, Taktgefühl"),
        Sport(id: "kegeln", title: "Kegeln", symbol: "figure.bowling", hue: .violet,
              goals: ["Mehr Holz im Schnitt", "Abräumen verbessern", "Konstanz", "Wettkampfvorbereitung"],
              hint: "z. B. Anlauf, Abwurf, Gassenspiel",
              extra: SportGroup(label: "Bahnart", options: ["Classic", "Bohle", "Schere"])),
    ]

    /// Frei eingetippte Sportart („Andere Sportart“) – ohne eigene Auswahlfelder.
    static func custom(_ name: String) -> Sport {
        Sport(id: "custom", title: String(name.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40)), symbol: "trophy", hue: .teal,
              goals: ["Fit bleiben", "Technik verbessern", "Kondition", "Wettkampfvorbereitung"],
              hint: "z. B. eine Übung, eine Technik oder ein Bewegungsablauf")
    }

    static let levels = ["Einsteiger", "Fortgeschritten", "Erfahren"]
    static let days = ["2", "3", "4", "5"]
    static let weeks = [4, 8, 12].map { "\($0) Wochen" }
}

enum SportAction: String, CaseIterable, Identifiable {
    case plan, technique, rules, event
    var id: String { rawValue }

    var title: String {
        switch self {
        case .plan: return "Trainingsplan erstellen"
        case .technique: return "Übung oder Technik erklären"
        case .rules: return "Regeln & Taktik fragen"
        case .event: return "Wettkampf vorbereiten"
        }
    }
    var subtitle: String {
        switch self {
        case .plan: return "Wochenplan passend zu Ziel und Zeit"
        case .technique: return "Schritt für Schritt, mit typischen Fehlern"
        case .rules: return "Regeln, Zählweise und Taktik"
        case .event: return "Die letzten Tage vor dem Start"
        }
    }
    var symbol: String {
        switch self {
        case .plan: return "calendar"
        case .technique: return "book"
        case .rules: return "questionmark.circle"
        case .event: return "flag"
        }
    }
    var hue: TileHue {
        switch self {
        case .plan: return .cyan
        case .technique: return .violet
        case .rules: return .amber
        case .event: return .green
        }
    }
    var button: String {
        switch self {
        case .plan: return "Plan erstellen"
        case .technique: return "Erklären"
        case .rules: return "Frage stellen"
        case .event: return "Vorbereitung erstellen"
        }
    }
}

/// Karte mit farbigem Symbol, Titel und optionaler zweiter Zeile.
private struct SportRowCard: View {
    let symbol: String
    let hue: TileHue
    let title: String
    var subtitle: String? = nil
    var chevron = false

    var body: some View {
        HStack(spacing: 10) {
            IconTile(symbol: symbol, hue: hue, size: 36)
            VStack(alignment: .leading, spacing: 2) {
                Text(L(title)).font(.subheadline.weight(.medium)).foregroundStyle(Theme.text).multilineTextAlignment(.leading).lineLimit(2)
                if let subtitle { Text(L(subtitle)).font(.caption).foregroundStyle(Theme.secondaryText).multilineTextAlignment(.leading) }
            }
            Spacer(minLength: 0)
            if chevron { Image(systemName: "chevron.right").font(.caption).foregroundStyle(Theme.secondaryText).accessibilityHidden(true) }
        }
        .padding(.horizontal, 10).padding(.vertical, 8)
        .frame(maxWidth: .infinity, minHeight: 56, alignment: .leading)
        .background(Theme.card, in: RoundedRectangle(cornerRadius: Theme.corner))
    }
}

/// Übersicht: Suche, „Meine Sportarten“, alle Sportarten, „Andere Sportart“.
struct SportHubView: View {
    @State private var query = ""
    @State private var pinned: [String] = UserDefaults.standard.stringArray(forKey: "sport_pinned") ?? []
    @State private var askOther = false
    @State private var otherName = ""
    @State private var custom: Sport?

    private var shown: [Sport] {
        let q = query.trimmingCharacters(in: .whitespaces)
        if q.isEmpty { return Sport.all }
        return Sport.all.filter { L($0.title).localizedCaseInsensitiveContains(q) || $0.title.localizedCaseInsensitiveContains(q) }
    }

    private var mine: [Sport] { Sport.all.filter { pinned.contains($0.id) } }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass").foregroundStyle(Theme.secondaryText).accessibilityHidden(true)
                    TextField(L("Sportart suchen …"), text: $query).autocorrectionDisabled()
                    if !query.isEmpty {
                        Button { query = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(Theme.secondaryText) }
                            .accessibilityLabel(L("Suche leeren"))
                    }
                }
                .padding(.horizontal, 14).frame(minHeight: 46)
                .background(Theme.card, in: Capsule())

                if query.isEmpty && !mine.isEmpty {
                    SectionLabel(title: "Meine Sportarten").padding(.top, 4)
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 150), spacing: 8)], spacing: 8) {
                        ForEach(mine) { s in
                            NavigationLink { SportDetailView(sport: s, pinned: $pinned) } label: { SportRowCard(symbol: s.symbol, hue: s.hue, title: s.title) }
                        }
                    }
                }

                SectionLabel(title: query.isEmpty ? "Alle Sportarten" : "Treffer").padding(.top, 4)
                if shown.isEmpty { Text(L("Nichts gefunden.")).foregroundStyle(Theme.secondaryText) }
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4, alignment: .top), count: 4), spacing: 12) {
                    ForEach(shown) { s in
                        NavigationLink { SportDetailView(sport: s, pinned: $pinned) } label: {
                            VStack(spacing: 6) {
                                IconTile(symbol: s.symbol, hue: s.hue)
                                Text(L(s.title)).font(.caption.weight(.medium)).foregroundStyle(Theme.text)
                                    .lineLimit(2).minimumScaleFactor(0.8).multilineTextAlignment(.center)
                            }
                            .frame(maxWidth: .infinity)
                        }
                    }
                }

                Button {
                    otherName = String(query.prefix(40))
                    askOther = true
                } label: {
                    SportRowCard(symbol: "plus", hue: .teal, title: "Andere Sportart", subtitle: "Einfach eintippen, z. B. Klettern oder Rudern", chevron: true)
                }
                .padding(.top, 4)
            }
            .padding()
        }
        .scrollDismissesKeyboard(.interactively)
        .background(Theme.backgroundGradient.ignoresSafeArea())
        .alert(L("Andere Sportart"), isPresented: $askOther) {
            TextField(L("Sportart"), text: $otherName)
            Button(L("Weiter")) {
                if !otherName.trimmingCharacters(in: .whitespaces).isEmpty { custom = Sport.custom(otherName) }
            }
            Button(L("Abbrechen"), role: .cancel) {}
        }
        .navigationDestination(item: $custom) { s in SportDetailView(sport: s, pinned: $pinned) }
    }
}

/// Eine Sportart: anheften und eine der vier Aktionen wählen.
struct SportDetailView: View {
    let sport: Sport
    @Binding var pinned: [String]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 14) {
                    IconTile(symbol: sport.symbol, hue: sport.hue)
                    Text(L(sport.title)).font(.title2.bold()).foregroundStyle(Theme.text).accessibilityAddTraits(.isHeader)
                    Spacer()
                    // Anheften: erscheint dann oben unter „Meine Sportarten“ (frei eingetippte Sportarten nicht)
                    if sport.id != "custom" {
                        let on = pinned.contains(sport.id)
                        Button {
                            if on { pinned.removeAll { $0 == sport.id } } else { pinned.append(sport.id) }
                            UserDefaults.standard.set(pinned, forKey: "sport_pinned")
                        } label: {
                            Image(systemName: on ? "pin.fill" : "pin").font(.body)
                                .foregroundStyle(on ? Theme.cyan : Theme.text)
                                .frame(width: 44, height: 44).background(Theme.cardHigh, in: Circle())
                        }
                        .accessibilityLabel(L(on ? "Lösen (nicht mehr angeheftet)" : "Unter „Meine Sportarten“ anheften"))
                    }
                }
                SectionLabel(title: "Was möchtest du tun?").padding(.top, 6)
                ForEach(SportAction.allCases) { a in
                    NavigationLink { SportActionView(sport: sport, action: a) } label: {
                        SportRowCard(symbol: a.symbol, hue: a.hue, title: a.title, subtitle: a.subtitle, chevron: true)
                    }
                }
            }
            .padding()
        }
        .background(Theme.backgroundGradient.ignoresSafeArea())
        .navigationTitle(L(sport.title))
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// Formular und Antwort für eine Aktion.
struct SportActionView: View {
    let sport: Sport
    let action: SportAction
    @EnvironmentObject private var settings: AppSettings
    @State private var goal = ""
    @State private var extra = ""
    @State private var level = Sport.levels[0]
    @State private var days = "3"
    @State private var weeks = Sport.weeks[1]
    @State private var text = ""
    @State private var date = ""
    @State private var limits = ""
    @State private var result = ""
    @State private var error: String?
    @State private var busy = false
    @State private var task: Task<Void, Never>?

    private var needsText: Bool { action != .plan }
    private var textEmpty: Bool { text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
    private var chosenGoal: String { goal.isEmpty ? sport.goals[0] : goal }
    private var chosenExtra: String { extra.isEmpty ? (sport.extra?.options.first ?? "") : extra }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                if !settings.hasKey { NeedsKeyView() }
                if action == .plan {
                    group("Dein Ziel", sport.goals, chosenGoal) { goal = $0 }
                } else {
                    TextField(L(fieldLabel), text: $text, prompt: Text(L(fieldHint)), axis: .vertical)
                        .lineLimit(2...5)
                        .padding(10).background(Theme.card, in: RoundedRectangle(cornerRadius: 10))
                        .accessibilityLabel(L(fieldLabel))
                }
                if let g = sport.extra { group(g.label, g.options, chosenExtra) { extra = $0 } }
                if action != .rules { group("Dein Niveau", Sport.levels, level) { level = $0 } }
                if action == .plan {
                    group("Trainingstage pro Woche", Sport.days, days) { days = $0 }
                    group("Dauer des Plans", Sport.weeks, weeks) { weeks = $0 }
                }
                if action == .plan || action == .event {
                    TextField(L("Wettkampf am"), text: $date, prompt: Text(L("Wettkampf am") + " – " + L("z. B. 14.03.")))
                        .padding(10).background(Theme.card, in: RoundedRectangle(cornerRadius: 10))
                        .accessibilityLabel(L("Wettkampf am"))
                    TextField(L("Einschränkungen"), text: $limits, prompt: Text(L("Einschränkungen") + " – " + L("z. B. Knie schonen")))
                        .padding(10).background(Theme.card, in: RoundedRectangle(cornerRadius: 10))
                        .accessibilityLabel(L("Einschränkungen"))
                    Text(L("Beide Angaben sind freiwillig und werden mit deiner Anfrage an die KI gesendet."))
                        .font(.caption).foregroundStyle(Theme.secondaryText)
                }
                GradientButton(title: action.button, icon: "sparkles", busy: busy) { task = Task { await generate() } }
                    .disabled(!settings.hasKey || (needsText && textEmpty))
                if busy {
                    Button(L("Abbrechen")) { task?.cancel(); task = nil; busy = false }
                        .frame(maxWidth: .infinity)
                }
                Text(L("Die KI macht einen Vorschlag. Er ersetzt keinen ärztlichen Rat."))
                    .font(.caption).foregroundStyle(Theme.secondaryText)
                    .frame(maxWidth: .infinity).multilineTextAlignment(.center)
                if let error { ErrorCard(message: error) }
                if !result.isEmpty {
                    VStack(alignment: .leading) {
                        Text(L("Ergebnis")).font(.caption.bold()).foregroundStyle(Theme.cyan).accessibilityAddTraits(.isHeader)
                        MarkdownView(text: result)
                        ResultActions(text: result, kind: "Sport")
                    }
                    .card()
                }
            }
            .padding()
        }
        .scrollDismissesKeyboard(.interactively)
        .background(Theme.backgroundGradient.ignoresSafeArea())
        .navigationTitle(L(action.title))
        .navigationBarTitleDisplayMode(.inline)
        .onDisappear { task?.cancel() }
    }

    private var fieldLabel: String {
        switch action {
        case .technique: return "Welche Übung oder Technik?"
        case .rules: return "Deine Frage zu Regeln oder Taktik"
        default: return "Welcher Wettkampf?"
        }
    }

    private var fieldHint: String {
        switch action {
        case .technique: return sport.hint
        case .rules: return "Deine Frage zu Regeln oder Taktik"
        default: return "z. B. Vereinsmeisterschaft, Volkslauf, Turnier"
        }
    }

    /// Auswahl-Chips mit Überschrift.
    private func group(_ label: String, _ options: [String], _ selected: String, _ onSelect: @escaping (String) -> Void) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(L(label)).font(.subheadline.weight(.semibold)).accessibilityAddTraits(.isHeader)
            FlowChips(options: options, selected: selected, onSelect: onSelect)
                .disabled(busy)
        }
    }

    private func prompts() -> (system: String, user: String) {
        let extraText = sport.extra.map { "\n\($0.label): \(chosenExtra)" } ?? ""
        let d = date.trimmingCharacters(in: .whitespacesAndNewlines)
        let l = limits.trimmingCharacters(in: .whitespacesAndNewlines)
        let whenText = d.isEmpty ? "" : "\nWettkampf am: \(d)"
        let limitText = l.isEmpty ? "" : "\nEinschränkungen: \(l)"
        let topic = text.trimmingCharacters(in: .whitespacesAndNewlines)
        let system = "Du bist ein erfahrener, verantwortungsvoller Trainer für die Sportart \(sport.title). Antworte auf Deutsch, klar und praxisnah, in Markdown. Stelle keine medizinischen Diagnosen. Bei Schmerzen, Vorerkrankungen oder genannten Einschränkungen: vorsichtig planen und kurz empfehlen, das mit einer Ärztin oder einem Arzt abzuklären. Keine Empfehlungen zu Medikamenten, leistungssteigernden Mitteln oder extremen Diäten."
        let user: String
        switch action {
        case .plan:
            user = "Erstelle einen Trainingsplan für \(sport.title).\nZiel: \(chosenGoal)\nNiveau: \(level)\nTrainingstage pro Woche: \(days)\nDauer: \(weeks)\(extraText)\(whenText)\(limitText)\n\nAufbau der Antwort: 1) kurze Übersicht in 2–3 Sätzen, 2) Woche 1 als Tabelle mit jedem Trainingstag (Einheit, Umfang, Intensität in einfachen Worten) und den Ruhetagen, 3) in Stichpunkten, wie sich die folgenden Wochen behutsam steigern, 4) drei Tipps zu Aufwärmen, Erholung und typischen Fehlern. Realistisch für das Niveau, keine erfundenen Bestzeiten."
        case .technique:
            user = "Erkläre mir für \(sport.title): \(topic)\nNiveau: \(level)\(extraText)\n\nErkläre Schritt für Schritt, nenne die drei häufigsten Fehler und zwei einfache Übungen zum Verbessern."
        case .rules:
            user = "Frage zu Regeln oder Taktik (\(sport.title)): \(topic)\(extraText)\n\nKurz und konkret beantworten. Weise darauf hin, falls Regeln je nach Verband, Liga oder Altersklasse abweichen können."
        case .event:
            user = "Ich bereite mich auf einen Wettkampf vor (\(sport.title)): \(topic)\nNiveau: \(level)\(extraText)\(whenText)\(limitText)\n\nErstelle einen Plan für die letzten sieben Tage davor: Training und Erholung je Tag, allgemeine Hinweise zu Essen und Trinken, eine Checkliste für Ausrüstung und Unterlagen sowie den Ablauf am Wettkampftag."
        }
        return (system, user)
    }

    @MainActor
    private func generate() async {
        guard !busy else { return }
        busy = true; error = nil; result = ""
        defer { busy = false }
        let p = prompts()
        do {
            for try await chunk in MistralClient.shared.stream(key: settings.key, model: settings.chatModel,
                messages: [ApiMessage(role: "system", text: p.system), ApiMessage(role: "user", text: p.user)], temperature: 0.4) {
                result += chunk
            }
            if !result.isEmpty {
                ResultStore.shared.add(kind: "Sport: \(sport.title)", title: action == .plan ? "\(L(action.title)): \(chosenGoal)" : text, text: result)
                A11y.announce("Antwort fertig – Ergebnis unten")
            }
        } catch {
            if !Task.isCancelled {
                ErrorLog.report(error, context: "Sport")
                self.error = friendly(error)
            }
        }
    }
}
