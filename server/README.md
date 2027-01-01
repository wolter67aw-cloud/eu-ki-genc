# KI-GenC Plus – Server

Kleiner Dienst für das Abo „KI-GenC Plus“. Er hält den Mistral-Schlüssel (der damit nicht mehr in der App liegt),
prüft Abos bei Google Play und im App Store sowie Tester-Codes und setzt eine Monatsgrenze je Abo.
Läuft als Scaleway Serverless Container (Paris) mit einer Scaleway Serverless SQL Database.

Inhalte von Anfragen werden weder gespeichert noch protokolliert. Gespeichert wird je Abo nur: eine Prüfsumme des
Kaufbelegs, das Ablaufdatum und der Verbrauch des Monats (Kosten in Millionstel Dollar, Anzahl der Anfragen).

## Schnittstelle

| Aufruf | Zweck |
|---|---|
| `POST /v1/session` mit `{"platform":"android"\|"ios"\|"tester"\|"free","token":"…"}` | Abo bzw. Tester-Code prüfen → Sitzungs-Token (gilt höchstens 12 Stunden und nie länger als das Abo) |
| `… /v1/mistral/<Pfad>` mit `Authorization: Bearer <Sitzung>` | Weiterleitung an Mistral: `chat/completions`, `conversations`, `agents`, `models`, `audio/transcriptions`, `files/<id>/content` |
| `GET /v1/usage` | Verbrauch des laufenden Monats in Prozent |
| `GET /healthz` | Lebenszeichen |

`token` ist bei Android der Kauf-Token (purchaseToken), bei iOS die Nummer der ersten Transaktion des Abos
(originalTransactionId), bei Testern der Code, bei der Gratis-Stufe
eine zufällige Kennung der App-Installation (nur als Prüfsumme gespeichert).

Fehler kommen als `{"message":"…","code":"…"}`: 401 keine/abgelaufene Sitzung, 402 Monatskontingent aufgebraucht,
403 kein gültiges Abo, 429 zu viele Anfragen, 503 Store nicht erreichbar.

## Einstellungen (Umgebungsvariablen)

Geheim (bei Scaleway als „Secret“ anlegen):

| Name | Inhalt |
|---|---|
| `MISTRAL_API_KEY` | Mistral-Schlüssel mit Ausgabenlimit in der Mistral-Konsole |
| `SESSION_SECRET` | zufällige Zeichenfolge, mindestens 32 Zeichen |
| `DATABASE_URL` | `postgres://<ID>:<Schlüssel>@<Host>:5432/<Datenbank>?sslmode=require` |
| `GOOGLE_SERVICE_ACCOUNT_JSON` | Inhalt der Schlüsseldatei des Google-Dienstkontos (für Android-Abos) |
| `APPLE_ISSUER_ID`, `APPLE_KEY_ID`, `APPLE_PRIVATE_KEY` | In-App-Kauf-Schlüssel aus App Store Connect (für iPhone-Abos) |
| `TESTER_CODES` | Tester-Codes, durch Komma getrennt |

Nicht geheim (Standardwert in Klammern):

`TESTER_EXPIRES` (leer = keine Tester), `PLUS_BUDGET_USD` (2.5), `TESTER_BUDGET_USD` (1), `PLUS_PRODUCT_IDS`
(kigenc_plus_monthly,kigenc_plus_yearly), `ALLOWED_MODELS` (alle Mistral-Modellfamilien: mistral-*, codestral-*, devstral-*, magistral-*, ministral-*, pixtral-*, voxtral-*; ein * am Ende steht für „beginnt mit“),
`DEFAULT_MODEL` (mistral-small-latest), `REQUESTS_PER_MINUTE` (30), `MAX_BODY_MB` (20), `SESSION_HOURS` (12),
`RECHECK_HOURS` (6), `ANDROID_PACKAGE` und `APPLE_BUNDLE_ID` (eu.kigenc.app), `FREE_DAILY_REQUESTS` (10; 0 = Gratis-Stufe aus), `FREE_FROM` (2027-02-01), `FREE_TOTAL_USD` (10, Obergrenze je Monat für
alle Gratis-Nutzer zusammen), `FREE_MODEL` (mistral-small-latest), `FREE_MAX_TOKENS` (2000), `FREE_MAX_BODY_MB` (6), `PRICES_JSON` (Preise, siehe `src/config.js`).

Ohne Google- bzw. Apple-Angaben startet der Server trotzdem; Abos der jeweiligen Plattform werden dann abgelehnt.

## Kosten und Grenzen

Jede Antwort von Mistral enthält die verbrauchten Tokens; daraus rechnet der Server mit der Preistabelle in
`src/config.js` die Kosten. Ist das Monatskontingent (`PLUS_BUDGET_USD`) erreicht, gibt es bis zum Monatsersten
(UTC) den Fehler 402. Nicht freigegebene Modelle laufen auf dem Standardmodell. Bilder und Transkription werden
pauschal berechnet. **Die Preise vor dem Start in der Mistral-Konsole gegenprüfen.**

**Gratis-Stufe:** Ohne Abo 10 Chat-Anfragen je Installation und Tag (deutsche Zeit), immer mit Mistral Small. Websuche,
Transkription und Bilder über Mistral sind gesperrt. Die Kennung lässt sich durch Neuinstallation erneuern; gegen
Missbrauch schützt deshalb `FREE_TOTAL_USD`. Das Ausgabenlimit des Mistral-Schlüssels muss Gratis-Stufe und Abos decken.

## Lokal ausprobieren und testen

```
cd server
npm ci
npm test
MISTRAL_API_KEY=… SESSION_SECRET=$(openssl rand -hex 32) TESTER_CODES=KIG-TEST-0001 TESTER_EXPIRES=2027-12-31 npm start
```

## Veröffentlichen

Der Workflow `.github/workflows/server.yml` testet bei jeder Änderung unter `server/`. Auf `main` baut er das
Container-Abbild und lädt es in die Scaleway Container Registry, sobald im Repository das Secret `SCW_SECRET_KEY`
und die Variable `SCW_REGISTRY` (z. B. `rg.fr-par.scw.cloud/kigenc`) gesetzt sind. Mit der Variablen
`SCW_CONTAINER_ID` wird der Container danach neu gestartet.
