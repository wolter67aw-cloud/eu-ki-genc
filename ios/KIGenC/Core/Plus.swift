import Foundation
import StoreKit

/// Feste Angaben zum Abo „KI-GenC Plus“.
enum PlusConfig {
    /// Adresse des Plus-Servers, ohne Schrägstrich am Ende (z. B. "https://….scw.cloud").
    /// Leer = KI-GenC Plus ist in der App noch nicht sichtbar und es wird nichts an den Server gesendet.
    static let serverURL = "https://kigence4d1eff5-plus-server.functions.fnc.fr-par.scw.cloud"
    /// false = der Plus-Bereich ist für Nutzer noch versteckt (Abos sind in den Stores noch nicht kaufbar).
    /// Zum Testen: in den Optionen fünfmal auf „Version“ tippen. Vor der Einreichung im App Store auf true setzen
    /// (Apple erlaubt keine versteckten Funktionen).
    static let isPublic = false
    /// Ab hier (1.2.2027, 0 Uhr deutsche Zeit) gibt es die Gratis-Stufe; vorher gilt der Test-Schlüssel. Siehe FREE_FROM im Server.
    static let freeFrom = Date(timeIntervalSince1970: 1_801_436_400)
    /// Anfragen je Tag in der Gratis-Stufe – nur für die Anzeige, es zählt der Server (FREE_DAILY_REQUESTS).
    static let freeDaily = 10
    static let planFree = "free"
    static let monthlyID = "kigenc_plus_monthly"
    static let yearlyID = "kigenc_plus_yearly"
    static let productIDs = [monthlyID, yearlyID]
    /// Kennzeichnet in `AppSettings.key` ein Plus-Ticket statt eines Mistral-Schlüssels.
    static let credentialPrefix = "kigenc-plus:"
    static let mistralPath = "/v1/mistral"
    /// Fehlerkennungen, die der Plus-Server selbst vergibt (siehe server/src/app.js).
    static let serverCodes: Set<String> = ["no_session", "no_entitlement", "budget", "rate", "too_large", "not_found", "bad_request", "upstream", "store",
                                           "free_closed", "free_limit", "free_pool", "plus_only"]

    static var enabled: Bool { !serverURL.isEmpty }
}

/// KI-GenC Plus: hält das Ticket des Plus-Servers. Die App schickt dem Server die Nummer des Kaufs (oder einen Tester-Code),
/// der Server prüft sie bei Apple und gibt ein Ticket zurück. Mit dem Ticket laufen die KI-Anfragen über den Server –
/// ein Mistral-Schlüssel ist dann in der App nicht nötig.
final class Plus: ObservableObject {
    static let shared = Plus()
    private let d = UserDefaults.standard

    @Published private(set) var session: String
    @Published private(set) var sessionExpiresAt: Date
    /// "plus" (Abo), "tester" (Tester-Code) oder "free" (Gratis-Stufe ohne Abo).
    @Published private(set) var plan: String
    @Published private(set) var entitlementExpiresAt: Date?
    @Published private(set) var usedPercent: Int
    /// Monat (JJJJ-MM, UTC), in dem die Monatsgrenze erreicht wurde.
    @Published private(set) var exhaustedMonth: String
    @Published private(set) var products: [Product] = []
    @Published private(set) var productsLoaded = false
    /// Vorschau für Tester freigeschaltet (fünfmal auf die Versionsnummer getippt)?
    @Published private(set) var previewUnlocked = UserDefaults.standard.bool(forKey: "plus_preview")

    /// Soll der Plus-Bereich in den Optionen erscheinen?
    var visible: Bool { PlusConfig.enabled && (PlusConfig.isPublic || previewUnlocked || (!session.isEmpty && !isFree)) }

    func unlockPreview() {
        guard PlusConfig.enabled else { return }
        previewUnlocked = true
        d.set(true, forKey: "plus_preview")
    }

    private var refreshing = false
    private var updates: Task<Void, Never>?

    private init() {
        let d = UserDefaults.standard
        session = PlusConfig.enabled ? Keychain.get("plus_session") : ""
        sessionExpiresAt = Date(timeIntervalSince1970: d.double(forKey: "plus_session_exp"))
        plan = d.string(forKey: "plus_plan") ?? ""
        let ent = d.double(forKey: "plus_ent_exp")
        entitlementExpiresAt = ent > 0 ? Date(timeIntervalSince1970: ent) : nil
        usedPercent = d.integer(forKey: "plus_used")
        exhaustedMonth = d.string(forKey: "plus_exhausted") ?? ""
    }

    static var month: String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = TimeZone(identifier: "UTC")
        f.dateFormat = "yyyy-MM"
        return f.string(from: Date())
    }

    var active: Bool { !session.isEmpty && sessionExpiresAt > Date() }
    var isFree: Bool { plan == PlusConfig.planFree }
    /// Abo oder Tester-Zugang – nicht die Gratis-Stufe.
    var paid: Bool { active && !isFree }
    /// Ist die Gratis-Stufe schon gestartet? (Testgeräte mit Plus-Vorschau dürfen früher – der Server entscheidet.)
    var freeOpen: Bool { PlusConfig.enabled && (Date() >= PlusConfig.freeFrom || previewUnlocked) }

    /// Zufällige Kennung dieser Installation für das Tageslimit – kein Konto, keine Gerätenummer.
    private var installID: String {
        let saved = Keychain.get("plus_install_id")
        if !saved.isEmpty { return saved }
        let fresh = UUID().uuidString.lowercased()
        Keychain.set(fresh, for: "plus_install_id")
        return fresh
    }

    var exhausted: Bool { !exhaustedMonth.isEmpty && exhaustedMonth == Self.month }
    /// Wert für den Mistral-Client: Ticket mit Kennzeichen, oder nil ohne gültiges Abo.
    var credential: String? { active ? PlusConfig.credentialPrefix + session : nil }

    // MARK: Zustand

    @MainActor
    private func apply(session: String, expires: Date, plan: String, entitlement: Date?, used: Int) {
        let changed = self.session.isEmpty != session.isEmpty
        self.session = session
        sessionExpiresAt = expires
        self.plan = plan
        entitlementExpiresAt = entitlement
        usedPercent = used
        exhaustedMonth = used >= 100 && plan != PlusConfig.planFree ? Self.month : ""
        Keychain.set(session, for: "plus_session")
        d.set(expires.timeIntervalSince1970, forKey: "plus_session_exp")
        d.set(plan, forKey: "plus_plan")
        d.set(entitlement?.timeIntervalSince1970 ?? 0, forKey: "plus_ent_exp")
        d.set(used, forKey: "plus_used")
        d.set(exhaustedMonth, forKey: "plus_exhausted")
        // Der Bild-Agent gehört zu einem Mistral-Konto – beim Wechsel zwischen Abo und eigenem Schlüssel neu anlegen
        if changed { AppSettings.shared.imageAgentID = "" }
        AppSettings.shared.objectWillChange.send()
    }

    @MainActor
    private func clear() {
        apply(session: "", expires: Date(timeIntervalSince1970: 0), plan: "", entitlement: nil, used: 0)
    }

    /// Der Server meldet: Monatsgrenze erreicht. Danach nutzt die App – falls vorhanden – den eigenen Schlüssel.
    func markExhausted() {
        Task { @MainActor in
            guard !self.session.isEmpty else { return }
            self.usedPercent = 100
            self.exhaustedMonth = Self.month
            self.d.set(100, forKey: "plus_used")
            self.d.set(self.exhaustedMonth, forKey: "plus_exhausted")
            AppSettings.shared.objectWillChange.send()
        }
    }

    /// Der Server meldet: Ticket ungültig oder abgelaufen → verwerfen und ein neues holen.
    func invalidate() {
        Task { @MainActor in
            guard !self.session.isEmpty else { return }
            self.sessionExpiresAt = Date(timeIntervalSince1970: 0)
            AppSettings.shared.objectWillChange.send()
            _ = await self.refresh(force: true)
        }
    }

    // MARK: Server

    private struct Reply {
        let status: Int
        let body: [String: Any]
        var message: String { (body["message"] as? String) ?? "" }
    }

    private func call(_ method: String, _ path: String, body: [String: Any]? = nil, bearer: String? = nil) async throws -> Reply {
        guard let url = URL(string: PlusConfig.serverURL + path) else { throw URLError(.badURL) }
        var r = URLRequest(url: url)
        r.httpMethod = method
        r.timeoutInterval = 30
        r.setValue("application/json", forHTTPHeaderField: "Accept")
        if let bearer { r.setValue("Bearer \(bearer)", forHTTPHeaderField: "Authorization") }
        if let body {
            r.setValue("application/json", forHTTPHeaderField: "Content-Type")
            r.httpBody = try? JSONSerialization.data(withJSONObject: body)
        }
        let (data, resp) = try await URLSession.shared.data(for: r)
        let o = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        return Reply(status: (resp as? HTTPURLResponse)?.statusCode ?? 0, body: o)
    }

    private static func millis(_ value: Any?) -> Double { (value as? NSNumber)?.doubleValue ?? 0 }

    /// Meldet sich mit Kauf-Nummer oder Tester-Code am Server an. Rückgabe: nil bei Erfolg, sonst eine Meldung.
    @MainActor
    private func login(platform: String, token: String, clearOnDenied: Bool = true) async -> String? {
        do {
            let r = try await call("POST", "/v1/session", body: ["platform": platform, "token": token])
            switch r.status {
            case 200:
                let ent = Self.millis(r.body["entitlementExpiresAt"])
                let used = ((r.body["usage"] as? [String: Any])?["usedPercent"] as? NSNumber)?.intValue ?? 0
                apply(session: (r.body["session"] as? String) ?? "",
                      expires: Date(timeIntervalSince1970: Self.millis(r.body["sessionExpiresAt"]) / 1000),
                      plan: (r.body["plan"] as? String) ?? "",
                      entitlement: ent > 0 ? Date(timeIntervalSince1970: ent / 1000) : nil,
                      used: used)
                return nil
            case 403:
                if clearOnDenied { clear() }
                return r.message.isEmpty ? "Kein gültiges KI-GenC-Plus-Abo gefunden." : r.message
            default:
                return r.message.isEmpty ? "Der Plus-Server antwortet gerade nicht. Bitte später erneut versuchen." : r.message
            }
        } catch {
            return "Keine Verbindung zum Plus-Server. Bitte Internetverbindung prüfen."
        }
    }

    /// Nummer des ersten Kaufs eines laufenden Abos (Apple prüft die Echtheit auf dem Gerät vor).
    private func currentTransactionID() async -> String? {
        for await result in Transaction.currentEntitlements {
            if case .verified(let t) = result, PlusConfig.productIDs.contains(t.productID), t.revocationDate == nil {
                return String(t.originalID)
            }
        }
        return nil
    }

    private var testerCode: String { Keychain.get("plus_tester") }

    /// Erneuert das Ticket, wenn es fehlt oder bald abläuft (beim App-Start und nach einem Kauf).
    /// Rückgabe: nil, wenn alles in Ordnung ist oder es nichts zu tun gibt, sonst eine Meldung.
    @MainActor
    @discardableResult
    func refresh(force: Bool = false) async -> String? {
        guard PlusConfig.enabled, !refreshing else { return nil }
        if !force, !isFree, !session.isEmpty, sessionExpiresAt.timeIntervalSinceNow > 30 * 60 { return nil }
        refreshing = true
        defer { refreshing = false }
        if let id = await currentTransactionID() {
            return await login(platform: "ios", token: id)
        }
        let code = testerCode
        if !code.isEmpty { return await login(platform: "tester", token: code) }
        // Kein Kauf gefunden: ein abgelaufenes Ticket wegräumen, ein noch gültiges behalten
        if !session.isEmpty, !active { clear() }
        // Gratis-Stufe: nur ohne eigenen Schlüssel und ohne Test-Schlüssel, erst nach Zustimmung zum Datenschutz-Hinweis
        let settings = AppSettings.shared
        if freeOpen, settings.aiConsent, !settings.hasOwnOrTestKey, !isFree || sessionExpiresAt.timeIntervalSinceNow < 30 * 60 {
            return await login(platform: PlusConfig.planFree, token: installID)
        }
        return nil
    }

    /// Beim App-Start: Ticket erneuern und auf Käufe achten, die außerhalb der App abgeschlossen werden.
    func start() {
        guard PlusConfig.enabled else { return }
        if updates == nil {
            updates = Task.detached { [weak self] in
                for await result in Transaction.updates {
                    if case .verified(let t) = result { await t.finish() }
                    _ = await self?.refresh(force: true)
                }
            }
        }
        Task { await refresh() }
    }

    // MARK: Store

    @MainActor
    func loadProducts() async {
        guard PlusConfig.enabled else { return }
        let list = (try? await Product.products(for: PlusConfig.productIDs)) ?? []
        products = list.sorted { $0.price < $1.price }
        productsLoaded = true
    }

    /// Startet den Kauf. Rückgabe: nil bei Erfolg oder Abbruch, sonst eine Meldung.
    @MainActor
    func buy(_ product: Product) async -> String? {
        do {
            switch try await product.purchase() {
            case .success(let verification):
                guard case .verified(let t) = verification else { return "Der Kauf konnte nicht bestätigt werden." }
                let error = await login(platform: "ios", token: String(t.originalID))
                await t.finish()
                return error
            case .userCancelled:
                return nil
            case .pending:
                return "Die Zahlung ist noch offen. Sobald sie abgeschlossen ist, schaltet sich KI-GenC Plus von selbst frei."
            @unknown default:
                return "Der Kauf wurde nicht abgeschlossen."
            }
        } catch {
            return "Der Kauf wurde nicht abgeschlossen."
        }
    }

    /// „Käufe wiederherstellen“: gleicht mit dem App Store ab und sucht ein laufendes Abo.
    @MainActor
    func restore() async -> String? {
        _ = try? await AppStore.sync()
        if let error = await refresh(force: true) { return error }
        return paid ? nil : "Kein laufendes Abo gefunden."
    }

    /// Tester-Code einlösen. Rückgabe: nil bei Erfolg, sonst eine Meldung.
    @MainActor
    func redeemTester(_ code: String) async -> String? {
        let clean = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard !clean.isEmpty else { return "Bitte einen Code eingeben." }
        let error = await login(platform: "tester", token: clean, clearOnDenied: false)
        if error == nil { Keychain.set(clean, for: "plus_tester") }
        return error
    }

    /// Tester-Zugang entfernen. Ein Abo kündigt man in den Einstellungen des Apple-Kontos, nicht hier.
    @MainActor
    func forgetTester() {
        Keychain.set("", for: "plus_tester")
        if plan == "tester" { clear() }
    }

    /// Verbrauch des Monats für die Anzeige laden.
    @MainActor
    func loadUsage() async {
        guard PlusConfig.enabled, paid else { return }
        guard let r = try? await call("GET", "/v1/usage", bearer: session), r.status == 200,
              let used = ((r.body["usage"] as? [String: Any])?["usedPercent"] as? NSNumber)?.intValue else { return }
        usedPercent = used
        exhaustedMonth = used >= 100 ? Self.month : ""
        d.set(used, forKey: "plus_used")
        d.set(exhaustedMonth, forKey: "plus_exhausted")
        AppSettings.shared.objectWillChange.send()
    }
}
