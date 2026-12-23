import SwiftUI
import StoreKit

/// Abschnitt „KI-GenC Plus“ in den Optionen: Stand, Kauf, Wiederherstellen und Tester-Code.
/// Erst sichtbar, wenn ein Plus-Server eingetragen ist (PlusConfig.serverURL).
struct PlusSection: View {
    @ObservedObject private var plus = Plus.shared
    @ObservedObject private var settings = AppSettings.shared
    @State private var busy = false
    @State private var message: String?
    @State private var testerCode = ""
    @State private var showTester = false

    private static let termsURL = URL(string: "https://www.apple.com/legal/internet-services/itunes/dev/stdeula/")!
    private static let manageURL = URL(string: "https://apps.apple.com/account/subscriptions")!

    private func dateText(_ date: Date) -> String {
        let f = DateFormatter()
        f.dateStyle = .long
        return f.string(from: date)
    }

    private func act(_ work: @escaping () async -> String?) {
        Task { @MainActor in
            busy = true
            message = nil
            message = await work()
            busy = false
        }
    }

    var body: some View {
        Section {
            if plus.active {
                Text(L(plus.plan == "tester" ? "✓ Tester-Zugang aktiv – du brauchst keinen eigenen Mistral-Schlüssel."
                       : "✓ KI-GenC Plus ist aktiv – du brauchst keinen eigenen Mistral-Schlüssel."))
                    .font(.callout).foregroundStyle(Theme.cyan)
                if let end = plus.entitlementExpiresAt {
                    Text(plus.plan == "tester" ? L("Gültig bis \(dateText(end)).") : L("Aktueller Abrechnungszeitraum bis \(dateText(end))."))
                        .font(.caption).foregroundStyle(Theme.secondaryText)
                }
                ProgressView(value: Double(min(100, max(0, plus.usedPercent))), total: 100) {
                    Text(L("Diesen Monat verbraucht: \(plus.usedPercent) %")).font(.callout)
                }
                if plus.exhausted {
                    Text(L("Dein Kontingent für diesen Monat ist aufgebraucht. Am Monatsersten steht es wieder voll zur Verfügung."))
                        .font(.caption).foregroundStyle(.orange)
                    if !settings.apiKey.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        Text(L("Bis dahin nutzt die App deinen eigenen Mistral-Schlüssel.")).font(.caption)
                    }
                }
                if plus.plan == "tester" {
                    Button(L("Tester-Zugang entfernen"), role: .destructive) { plus.forgetTester() }.disabled(busy)
                } else {
                    Link(L("Abo verwalten"), destination: Self.manageURL)
                }
            } else {
                Text(L("Mit KI-GenC Plus nutzt du alle KI-Funktionen ohne eigenen Mistral-Schlüssel. Enthalten ist ein Monatskontingent; ist es aufgebraucht, geht es am Monatsersten weiter."))
                    .font(.callout)
                if !plus.productsLoaded {
                    ProgressView()
                } else if plus.products.isEmpty {
                    Text(L("Das Abo ist im App Store gerade nicht verfügbar. Bitte später erneut versuchen."))
                        .font(.caption).foregroundStyle(Theme.secondaryText)
                } else {
                    ForEach(plus.products, id: \.id) { product in
                        Button {
                            act { await plus.buy(product) }
                        } label: {
                            Text(product.id == PlusConfig.yearlyID ? L("Jährlich – \(product.displayPrice) pro Jahr")
                                 : L("Monatlich – \(product.displayPrice) pro Monat"))
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .disabled(busy)
                    }
                }
                Text(L("Das Abo verlängert sich automatisch, bis du es kündigst. Kündigen kannst du jederzeit in den Einstellungen deines Apple-Kontos unter „Abonnements“."))
                    .font(.caption).foregroundStyle(Theme.secondaryText)
                Button(L("Käufe wiederherstellen")) { act { await plus.restore() } }.disabled(busy)
                if showTester {
                    TextField(L("Tester-Code"), text: $testerCode)
                        .textInputAutocapitalization(.characters).autocorrectionDisabled()
                    Button(L("Code einlösen")) { act { await plus.redeemTester(testerCode) } }
                        .disabled(busy || testerCode.trimmingCharacters(in: .whitespaces).isEmpty)
                } else {
                    Button(L("Ich habe einen Tester-Code")) { showTester = true }
                }
            }
            if busy { ProgressView() }
            if let message { Text(L(message)).font(.caption).foregroundStyle(.orange) }
            Link(L("Nutzungsbedingungen (Apple-Standardvertrag)"), destination: Self.termsURL).font(.callout)
            Link(L("Datenschutz"), destination: PlusLinks.privacy).font(.callout)
        } header: {
            Text(L("KI-GenC Plus")).accessibilityAddTraits(.isHeader)
        } footer: {
            Text(L("Mit KI-GenC Plus laufen deine KI-Anfragen über den KI-GenC-Server in Frankreich zu Mistral. Der Server speichert keine Inhalte, nur den Verbrauch je Abo."))
        }
        .listRowBackground(Theme.card)
        .task {
            await plus.loadProducts()
            await plus.loadUsage()
        }
    }
}

/// Feste Adressen, die an mehreren Stellen gebraucht werden.
enum PlusLinks {
    static let privacy = URL(string: "https://github.com/wolter67aw-cloud/eu-ki-genc/blob/main/docs/datenschutz.md")!
}
