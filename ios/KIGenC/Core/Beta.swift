import Foundation
import CryptoKit
import CommonCrypto

/// Seit 23.12.2026 (Entscheidung des Nutzers): Nach dem Ablaufdatum sperrt sich die App nicht mehr – es endet nur der eingebaute
/// Test-Schlüssel. Die App bleibt mit eigenem Mistral-Schlüssel oder KI-GenC Plus nutzbar (wie die Play-Store-Version auf Android).
/// Das Ablaufdatum selbst ist unverändert.
/// Testversion: persönliche Zugangscodes (12 gemeinsame mit Android + 11 nur iPhone), gültig bis einschließlich 31.01.2027 (verlängert am 30.11.2026, vorher 05.12.2026).
/// Seit 12.12.2026 zusätzlich automatisch freigeschalteter Test-Schlüssel (BetaAuto, Code aus GitHub-Secret) – kein Code nötig.
enum Beta {
    /// Testphase aktiv? (Für die spätere App-Store-Version auf `false` setzen.)
    static let isBeta = true

    static let expiresAt: Date = {
        var c = DateComponents()
        c.year = 2027; c.month = 1; c.day = 31; c.hour = 23; c.minute = 59; c.second = 59
        c.timeZone = TimeZone(identifier: "Europe/Berlin")
        return Calendar(identifier: .gregorian).date(from: c) ?? Date.distantFuture
    }()

    /// SHA-256-Prüfsummen der Codes (die Codes selbst stehen nicht im Quelltext).
    static let codeHashes: Set<String> = Set(BetaHashes.value.split(separator: ",").map(String.init))

    /// Muss beim Start ein Zugangscode eingegeben werden? Seit 03.12.2026 nicht mehr: Neue iPhone-Tester (öffentlicher
    /// TestFlight-Link) legen sofort los und nutzen ihren eigenen Mistral-Schlüssel. Ein Code ist freiwillig
    /// (Optionen → Testversion) und schaltet den hinterlegten Test-Schlüssel frei.
    static let codeRequired = false

    static var isExpired: Bool { isBeta && Date() > expiresAt }
    static var daysLeft: Int { max(0, Int(expiresAt.timeIntervalSinceNow / 86_400)) }
    static var expiryText: String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "de_DE")
        f.dateStyle = .long
        return f.string(from: expiresAt)
    }

    static func normalize(_ input: String) -> String {
        // Nur Buchstaben/Ziffern; das Präfix „KIG“ ist optional und wird großzügig erkannt
        // (z. B. „KG“, „K1G“, „KLG“), falls sich das I nicht eintippen lässt.
        let raw = Array(input.uppercased().filter { ($0.isLetter || $0.isNumber) && $0.isASCII })
        guard (8...11).contains(raw.count) else { return input.trimmingCharacters(in: .whitespaces).uppercased() }
        let prefix = String(raw.dropLast(8))
        guard prefix.isEmpty || prefix.hasPrefix("K") || prefix.hasSuffix("G") else {
            return input.trimmingCharacters(in: .whitespaces).uppercased()
        }
        let body = String(raw.suffix(8))
        return "KIG-\(body.prefix(4))-\(body.suffix(4))"
    }

    static func isValid(_ code: String) -> Bool {
        let digest = SHA256.hash(data: Data("kigenc-beta:\(normalize(code))".utf8))
        let hex = digest.map { String(format: "%02x", $0) }.joined()
        return codeHashes.contains(hex)
    }

    static var storedCode: String? {
        guard let c = UserDefaults.standard.string(forKey: "beta_code"), isValid(c) else { return nil }
        return c
    }

    static func store(_ code: String) {
        UserDefaults.standard.set(normalize(code), forKey: "beta_code")
    }

    /// Gemeinsamer Mistral-Schlüssel der Testversion (nur im Arbeitsspeicher). Nach dem Ende der Testphase nicht mehr nutzbar.
    static var sharedKey: String? {
        get { isExpired ? nil : unlockedKey }
        set { unlockedKey = newValue }
    }
    private static var unlockedKey: String?

    static var hasSharedKey: Bool { isBeta && !BetaHashes.keyBlobs.isEmpty }

    /// Test-Schlüssel ohne Code-Eingabe verfügbar (Code kommt beim Build aus einem GitHub-Secret)?
    static var autoKeyAvailable: Bool { isBeta && !isExpired && !BetaAuto.code.isEmpty && hasSharedKey }

    /// Schaltet den Test-Schlüssel frei: mit dem gespeicherten persönlichen Code, sonst automatisch.
    /// Ein eigener Schlüssel in den Optionen hat weiterhin Vorrang.
    static func ensureSharedKey() -> String? {
        // Nach dem Ende der Testphase gibt es keinen Test-Schlüssel mehr (die App bleibt mit eigenem Schlüssel oder KI-GenC Plus nutzbar)
        guard !isExpired else { return nil }
        if let sharedKey { return sharedKey }
        if let c = storedCode, let k = unlockSharedKey(c) { return k }
        return autoKeyAvailable ? unlockSharedKey(BetaAuto.code) : nil
    }

    /// Gemeinsamer Black-Forest-Labs-Schlüssel der Testversion (nur im Arbeitsspeicher). Nach dem Ende der Testphase nicht mehr nutzbar.
    static var sharedBflKey: String? {
        get { isExpired ? nil : unlockedBflKey }
        set { unlockedBflKey = newValue }
    }
    private static var unlockedBflKey: String?

    static var hasSharedBflKey: Bool { isBeta && !BetaBflBlobs.value.isEmpty }

    /// Entschlüsselt die Test-Schlüssel (Mistral und – falls hinterlegt – Black Forest Labs) mit dem Zugangscode.
    /// Ohne gültigen Code nicht lesbar. Liefert den Mistral-Schlüssel.
    static func unlockSharedKey(_ code: String) -> String? {
        guard !isExpired else { return nil }
        if hasSharedBflKey && sharedBflKey == nil {
            sharedBflKey = decrypt(code, salt: "kigenc-beta-bfl-v1", blobs: BetaBflBlobs.value)
        }
        if let sharedKey { return sharedKey }
        guard hasSharedKey else { return nil }
        // Neuer Test-Schlüssel (beim Build verschlüsselt eingesetzt) hat Vorrang vor den älteren Blobs
        if !BetaAuto.keyBlob.isEmpty, !BetaAuto.code.isEmpty,
           let k = decrypt(BetaAuto.code, salt: "kigenc-beta-key-v1", blobs: BetaAuto.keyBlob) {
            sharedKey = k
            return k
        }
        sharedKey = decrypt(code, salt: "kigenc-beta-key-v1", blobs: BetaHashes.keyBlobs)
        return sharedKey
    }

    private static func decrypt(_ code: String, salt saltText: String, blobs: String) -> String? {
        let password = Array(normalize(code).utf8).map { Int8(bitPattern: $0) }
        let salt = Array(saltText.utf8)
        var derived = [UInt8](repeating: 0, count: 32)
        let status = CCKeyDerivationPBKDF(CCPBKDFAlgorithm(kCCPBKDF2), password, password.count, salt, salt.count,
                                          CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256), 120_000, &derived, derived.count)
        guard status == kCCSuccess else { return nil }
        let key = SymmetricKey(data: Data(derived))
        for blob in blobs.split(separator: ",") {
            guard let raw = Data(base64Encoded: String(blob)),
                  let box = try? AES.GCM.SealedBox(combined: raw),
                  let plain = try? AES.GCM.open(box, using: key),
                  let text = String(data: plain, encoding: .utf8) else { continue }
            return text
        }
        return nil
    }
}
