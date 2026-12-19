// Verschlüsselt den neuen Mistral-Test-Schlüssel für die iPhone-App (beim Build in ios.yml).
// Eingaben nur über Umgebungsvariablen (GitHub-Secrets): MISTRAL_TEST_KEY, PLAY_AUTO_CODE.
// Ausgabe: Base64(Nonce + Chiffretext + Tag), gleiches Format wie die übrigen Blobs (AES.GCM combined).
import Foundation
import CryptoKit
import CommonCrypto

let env = ProcessInfo.processInfo.environment
let key = (env["MISTRAL_TEST_KEY"] ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
let code = (env["PLAY_AUTO_CODE"] ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
guard !key.isEmpty, !code.isEmpty else { exit(0) }
let password = Array(code.utf8).map { Int8(bitPattern: $0) }
let salt = Array("kigenc-beta-key-v1".utf8)
var derived = [UInt8](repeating: 0, count: 32)
let status = CCKeyDerivationPBKDF(CCPBKDFAlgorithm(kCCPBKDF2), password, password.count, salt, salt.count,
                                  CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256), 120_000, &derived, derived.count)
guard status == kCCSuccess else { exit(1) }
let box = try AES.GCM.seal(Data(key.utf8), using: SymmetricKey(data: Data(derived)))
guard let combined = box.combined else { exit(1) }
print(combined.base64EncodedString())
