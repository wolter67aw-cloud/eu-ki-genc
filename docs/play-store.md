# Store-Eintrag – KI-GenC

**App-Name (max. 30 Zeichen):** KI-GenC – Europäische KI

**Kurzbeschreibung (max. 80 Zeichen):**
Europäische KI für Chat, Texte, Bilder, Sprache und Code – ohne Werbung.

**Ausführliche Beschreibung (ohne Emojis, Stand 21.12.2026, v1.0.178; höchstens 4000 Zeichen):**

```
KI-GenC ist deine vielseitige KI-Assistenz mit Mistral AI aus Europa. Sag einfach in eigenen Worten, was du brauchst – oder tippe auf einen der Schnellstarts wie Schreiben, Übersetzen, Recherche oder Bild.

CHAT
• Fragen stellen, Fotos (auch direkt mit der Kamera) und Dateien mitschicken, per Sprache eingeben, Antworten vorlesen lassen
• Websuche mit Quellenangaben für aktuelle Themen
• „Gründlich nachdenken“ für knifflige Fragen
• Code ausführen: genaue Berechnungen und Diagramme mit echtem Python-Code
• Antwortstil wählen: knapp, ausführlich, förmlich, locker oder einfach erklärt
• Projekte mit eigenen Anweisungen und Wissen (Texte, PDF, Word)
• Gedächtnis: Die KI merkt sich, was du ihr sagst – jederzeit ansehen und löschen
• Antworten als Word, PDF oder Excel speichern und teilen
• Live-Vorschau für Webseiten, Grafiken und Diagramme aus Antworten
• Bilder erzeugen direkt im Chat: einfach „Erstelle ein Bild von …“ schreiben

WERKZEUGE
• Studio: E-Mails, Briefe, Berichte und Social-Media-Texte, Übersetzen in 23 Sprachen (auch per Mikrofon), Bilder in vielen Stilen
• Sport: Trainingsplan, Technik, Regeln und Wettkampf-Vorbereitung für 13 Sportarten von Laufen bis Kegeln – und jede weitere zum Eintippen
• Foto-Editor: verbessern, Filter, mehrere Fotos zusammenfügen, KI-Bearbeitung
• Werbevideo: kurze Clips für Reels, TikTok und Status aus Fotos, Videos und Dateien – auf Wunsch führt die KI Regie und wählt passende freie Musik
• Musik-Baukasten: eigene Hintergrundmusik aus Bausteinen
• Video: analysieren und Diashows aus deinen Fotos erstellen
• Audio-Transkription: Sprache in Text, Protokoll und Zusammenfassung
• Daten-Analyse: Tabellen (CSV) auswerten, Statistiken und Prognosen
• Aufgaben und Termine mit Erinnerung
• Recherche mit Quellen
• Ideen-Sammlung mit Sprachmemo, Skizze und Zeitkapsel
• Code-Assistent: Programme schreiben, erklären und Fehler finden

DESIGN UND BEDIENUNG
• Aufgeräumte Oberfläche mit farbigen Symbolen und Suche in den Werkzeugen
• 16 Designs, Umschalter Hell, Dunkel oder Automatisch, mehrere App-Symbole
• App in 10 Sprachen, einstellbare Schriftgröße, für Vorlesefunktion (TalkBack) beschriftet

DATENSCHUTZ
Keine Werbung, kein Tracking, kein Benutzerkonto. Unterhaltungen, Bilder und Einstellungen bleiben auf deinem Gerät. Deine Anfragen gehen an Mistral AI (Rechenzentren in der EU). In der Gratis-Stufe und mit KI-GenC Plus laufen sie über den KI-GenC-Server in Frankreich, der keine Inhalte speichert.

KOSTEN
Kostenlos nutzbar mit Tageslimit: 10 KI-Anfragen am Tag ohne Anmeldung. Websuche, Transkription und weitere Funktionen gibt es mit dem Abo KI-GenC Plus (6,99 € im Monat oder 59,99 € im Jahr) oder mit einem eigenen Mistral-Schlüssel (kostenpflichtig bei Mistral).

HINWEIS ZU SPORT UND GESUNDHEIT
KI-GenC ist kein Medizinprodukt und dient nicht dazu, Krankheiten zu diagnostizieren, zu behandeln, zu heilen oder ihnen vorzubeugen. Trainingsvorschläge der KI ersetzen keinen ärztlichen Rat. Wende dich bei gesundheitlichen Fragen, Beschwerden oder Vorerkrankungen an eine Ärztin, einen Arzt oder eine andere medizinische Fachperson.

KI-Antworten können Fehler enthalten. Unangemessene KI-Inhalte kannst du direkt in der App melden.

KI-GenC ist ein unabhängiges Angebot und steht in keiner Verbindung zu Mistral AI.
```

**Kategorie:** Produktivität
**Zielgruppe:** 18 Jahre und älter
**Datenschutzerklärung (URL):** https://github.com/wolter67aw-cloud/eu-ki-genc/blob/main/docs/datenschutz.md

**Wichtig:** Der Abschnitt KOSTEN gilt erst ab 01.02.2027 und nur, wenn Gratis-Stufe und Abo laufen. Bis 31.01.2027 stattdessen: „Kostenlos testen bis 31.01.2027“.

## Grafiken
- App-Symbol 512 × 512: `docs/play-store-icon-512.png`
- Vorstellungsgrafik 1024 × 500: `docs/play-store/vorstellungsgrafik-1024x500.png`
- 6 Screenshots 1080 × 1920: `docs/play-store/screenshot-*.png` (Nachbauten der echten Ansichten,
  neu erzeugen mit `python3 scripts/play_store_grafiken.py`)
- 6 Screenshots für Foldables (aufgeklappt) 1840 × 2208: `docs/play-store/foldable-*.png`
  (`python3 scripts/play_store_foldable.py`)

## Checkliste
1. ✅ Datenschutzerklärung mit Name, Anschrift und E-Mail
2. ✅ `reportEmail` in `gradle.properties` (Meldungen von KI-Inhalten per E-Mail)
3. ✅ Ziel-API 37 (Google verlangt seit 31.08.2026 mindestens 36)
4. App in der Play Console anlegen, Store-Eintrag und App-Inhalte ausfüllen
5. **KI-GenC-PlayStore.aab** aus dem neuesten GitHub-Release im geschlossenen Test hochladen
6. Geschlossener Test: mindestens 12 Tester, 14 Tage ohne Unterbrechung
7. Produktionszugang beantragen
8. Erklärung zu Gesundheits-Apps (App-Inhalte → „Health Apps“): seit dem Werkzeug „Sport“ (v1.0.178) „Health and fitness → Activity and Fitness“ angeben; die Beschreibung oben enthält den dafür verlangten Hinweis (kein Medizinprodukt, ärztlichen Rat einholen)
9. Datensicherheit: „Fitness-Informationen“ und „Gesundheitsinformationen“ ergänzen (freiwillige Eingaben im Sport-Formular gehen an Mistral; Zweck: App-Funktionen)
10. Automatischer Upload: einmalig Dienstkonto einrichten und als Secret `PLAY_SERVICE_ACCOUNT_JSON` hinterlegen – danach lädt der Workflow „Google Play hochladen“ (`.github/workflows/play.yml`, `scripts/play_upload.py`) jede neue Version in den geschlossenen Test (Track per Repository-Variable `PLAY_TRACK`, Standard `alpha`)

Ausführliche Schritt-für-Schritt-Anleitung mit allen Formular-Antworten: Claude-Dokument
„KI-GenC im Google Play Store – Schritt für Schritt“ (19.11.2026).
