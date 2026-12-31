import Foundation

/// App-Sprache: Deutsch ist die Grundsprache im Code; für die anderen Sprachen liegen Übersetzungen in
/// i18n_<sprache>.json (Schlüssel = deutscher Text, Platzhalter {0}, {1} … für eingesetzte Werte) – dieselben
/// Dateien wie in der Android-App. Übersetzt wird beim Anzeigen mit `L(…)`.
enum I18n {
    /// Auswahl unter Optionen: Kennung → Name in der eigenen Sprache.
    static let languages: [(id: String, name: String)] = [
        ("system", "Gerätesprache"), ("de", "Deutsch"), ("en", "English"), ("fr", "Français"), ("it", "Italiano"),
        ("es", "Español"), ("nl", "Nederlands"), ("pl", "Polski"), ("pt", "Português"), ("cs", "Čeština"), ("sv", "Svenska"),
        ("tr", "Türkçe"), ("uk", "Українська"), ("el", "Ελληνικά"), ("da", "Dansk"), ("nb", "Norsk"),
        ("fi", "Suomi"), ("hu", "Magyar"), ("ro", "Română"), ("hr", "Hrvatski"), ("bg", "Български"),
        ("sk", "Slovenčina"), ("sl", "Slovenščina"), ("et", "Eesti"), ("lv", "Latviešu"), ("lt", "Lietuvių"),
        ("ru", "Русский"), ("ar", "العربية"), ("zh", "中文"), ("ja", "日本語"), ("ko", "한국어"),
        ("hi", "हिन्दी"),
    ]
    private static let supported = Set(languages.map(\.id).filter { $0 != "system" })
    private static let nameDE = ["en": "Englisch", "fr": "Französisch", "it": "Italienisch", "es": "Spanisch",
                                 "nl": "Niederländisch", "pl": "Polnisch", "pt": "Portugiesisch", "cs": "Tschechisch",
                                 "sv": "Schwedisch",
                                 "tr": "Türkisch", "uk": "Ukrainisch", "el": "Griechisch", "da": "Dänisch", "nb": "Norwegisch",
                                 "fi": "Finnisch", "hu": "Ungarisch", "ro": "Rumänisch", "hr": "Kroatisch", "bg": "Bulgarisch",
                                 "sk": "Slowakisch", "sl": "Slowenisch", "et": "Estnisch", "lv": "Lettisch", "lt": "Litauisch",
                                 "ru": "Russisch", "ar": "Arabisch", "zh": "Chinesisch", "ja": "Japanisch", "ko": "Koreanisch",
                                 "hi": "Hindi"]
    private static let speech = ["de": "de-DE", "en": "en-GB", "fr": "fr-FR", "it": "it-IT", "es": "es-ES", "nl": "nl-NL",
                                 "pl": "pl-PL", "pt": "pt-PT", "cs": "cs-CZ", "sv": "sv-SE",
                                 "tr": "tr-TR", "uk": "uk-UA", "el": "el-GR", "da": "da-DK", "nb": "nb-NO",
                                 "fi": "fi-FI", "hu": "hu-HU", "ro": "ro-RO", "hr": "hr-HR", "bg": "bg-BG",
                                 "sk": "sk-SK", "sl": "sl-SI", "et": "et-EE", "lv": "lv-LV", "lt": "lt-LT",
                                 "ru": "ru-RU", "ar": "ar-SA", "zh": "zh-CN", "ja": "ja-JP", "ko": "ko-KR",
                                 "hi": "hi-IN"]

    private struct Pattern { let prefix: String; let suffix: String; let regex: NSRegularExpression; let translation: String }

    private(set) static var lang = "de"
    private static var exact: [String: String] = [:]
    private static var patterns: [Pattern] = []
    private static var cache: [String: String] = [:]
    private static let lock = NSLock()

    /// Gewählte Einstellung (system, de, en, …).
    static var choice: String { UserDefaults.standard.string(forKey: "app_lang") ?? "system" }

    static func resolve(_ c: String) -> String {
        if supported.contains(c) { return c }
        var device = Locale.preferredLanguages.first.map { String($0.prefix(2)) } ?? "de"
        if device == "no" || device == "nn" { device = "nb" }  // Norwegisch
        return supported.contains(device) ? device : "de"
    }

    /// Lädt die Übersetzungen der gewählten Sprache (beim Start und nach einem Wechsel).
    static func reload() {
        let l = resolve(choice)
        var map: [String: String] = [:]
        if l != "de", let url = Bundle.main.url(forResource: "i18n_\(l)", withExtension: "json"),
           let data = try? Data(contentsOf: url),
           let o = try? JSONSerialization.jsonObject(with: data) as? [String: String] {
            map = o.filter { !$0.value.trimmingCharacters(in: .whitespaces).isEmpty }
        }
        var pats: [Pattern] = []
        let ph = try! NSRegularExpression(pattern: "\\{(\\d+)\\}")
        for (k, v) in map where k.contains("{") {
            let ns = k as NSString
            let matches = ph.matches(in: k, range: NSRange(location: 0, length: ns.length))
            guard !matches.isEmpty else { continue }
            var parts: [String] = []
            var last = 0
            for m in matches {
                parts.append(ns.substring(with: NSRange(location: last, length: m.range.location - last)))
                last = m.range.location + m.range.length
            }
            parts.append(ns.substring(from: last))
            let rx = "^" + parts.map { NSRegularExpression.escapedPattern(for: $0) }.joined(separator: "(.*?)") + "$"
            if let re = try? NSRegularExpression(pattern: rx, options: [.dotMatchesLineSeparators]) {
                pats.append(Pattern(prefix: parts.first ?? "", suffix: parts.last ?? "", regex: re, translation: v))
            }
        }
        pats.sort { $0.prefix.count + $0.suffix.count > $1.prefix.count + $1.suffix.count }
        lock.lock()
        exact = map; patterns = pats; cache = [:]; lang = l
        lock.unlock()
    }

    /// Übersetzt einen deutschen Oberflächen-Text in die App-Sprache (unbekannte Texte bleiben unverändert).
    static func tr(_ s: String) -> String {
        lock.lock(); defer { lock.unlock() }
        if lang == "de" || s.isEmpty { return s }
        if let t = exact[s] { return t }
        if s.count > 600 { return s }
        if let t = cache[s] { return t }
        var result = s
        let ns = s as NSString
        for p in patterns where s.hasPrefix(p.prefix) && s.hasSuffix(p.suffix) {
            guard let m = p.regex.firstMatch(in: s, range: NSRange(location: 0, length: ns.length)) else { continue }
            var out = p.translation
            for i in 1..<m.numberOfRanges {
                let v = ns.substring(with: m.range(at: i))
                out = out.replacingOccurrences(of: "{\(i - 1)}", with: exact[v] ?? v)
            }
            result = out
            break
        }
        cache[s] = result
        return result
    }

    /// Zusatz für die KI: in der App-Sprache antworten (leer bei Deutsch).
    static func aiInstruction() -> String {
        guard let name = nameDE[lang] else { return "" }
        return "\n\nWICHTIG – Sprache: Die App ist auf \(name) eingestellt. Antworte und schreibe alle Texte für den Nutzer auf \(name) – das gilt auch dort, wo oben „auf Deutsch“ oder „deutsch“ steht. Ausnahmen: Der Nutzer verlangt selbst ausdrücklich eine andere Sprache (z. B. eine Übersetzung), oder ein englischer Bild-Prompt ist gefordert."
    }

    /// Sprache für Diktat und Vorlesen.
    static var speechTag: String { speech[lang] ?? "de-DE" }

    /// Sprachen, die von rechts nach links geschrieben werden (Oberfläche wird gespiegelt).
    static var isRTL: Bool { lang == "ar" }
}

/// Übersetzt einen Oberflächen-Text (String) in die App-Sprache.
func L(_ s: String) -> String { I18n.tr(s) }
/// Andere Typen (LocalizedStringKey, AttributedString …) bleiben unverändert.
func L<T>(_ x: T) -> T { x }
