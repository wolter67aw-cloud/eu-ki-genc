/// Code, mit dem die App den hinterlegten Test-Schlüssel beim Start selbst freischaltet (Tester müssen nichts eingeben).
/// Steht NICHT im Repository: ios.yml setzt ihn beim Build aus dem GitHub-Secret PLAY_AUTO_CODE ein. Leer = aus.
enum BetaAuto {
    static let code = ""
    /// Neuer Mistral-Test-Schlüssel, beim Build aus dem Secret MISTRAL_TEST_KEY mit [code] verschlüsselt
    /// (PBKDF2 + AES-GCM, scripts/ios_key_blob.swift). Hat Vorrang vor den älteren Blobs. Leer = wie bisher.
    static let keyBlob = ""
}
