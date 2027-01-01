# Datenschutzerklärung – KI-GenC

Stand: Januar 2027

## 1. Verantwortlicher

Andreas Wolter
Pressatherstr. 28
92676 Eschenbach, Deutschland
E-Mail: wolter67.aw@gmail.com

## 2. Grundsatz

KI-GenC ist eine KI-Assistenz-App. Es gibt **keine Werbung, kein Tracking und keine Analyse-Dienste**.
Es gibt kein Benutzerkonto beim Anbieter. Unterhaltungen, Aufgaben, Bilder und Einstellungen werden
**nur lokal auf deinem Gerät** gespeichert.

## 3. Welche Daten an wen übertragen werden

Daten verlassen das Gerät nur, wenn du eine Funktion aktiv nutzt:

| Empfänger | Zweck | Übertragene Daten |
|---|---|---|
| **Mistral AI** (Paris, Frankreich; Server in der EU) | Chat, Texte, Code, Bild- und Videoanalyse, Transkription, Recherche, Bildgenerierung | deine Eingaben, angehängte Fotos/Video-Standbilder/Dateien, Audioaufnahmen |
| **Pollinations.ai** (nur wenn als Bildgenerator gewählt oder im Modus „Automatisch“ als Ausweich) | Bildgenerierung | nur der Bildtext (Prompt), keine Fotos |
| **Black Forest Labs** (Freiburg, Deutschland; nur mit eigenem Schlüssel) | Bildgenerierung und gesichtstreue Fotobearbeitung | Bildtext und ggf. das zu bearbeitende Foto |
| **Deezer** (Paris, Frankreich; nur wenn „Musik beim Start“ eingeschaltet ist oder du „Jetzt anhören“ tippst) | Aktuelle Charts und 30-Sekunden-Hörprobe | keine Inhalte von dir – nur der übliche Abruf (IP-Adresse, gewähltes Genre) |
| **Openverse** (WordPress.org, USA; nur wenn du bei Werbevideo oder Diashow auf „Freie Musik“ tippst oder im Musik-Baukasten nach freien Loops suchst) und die Musik-Quellen (z. B. Jamendo, Wikimedia Commons, Freesound) | Suche nach frei lizenzierter Musik bzw. Loops, Hörprobe und Herunterladen des gewählten Stücks (der Musik-Baukasten selbst läuft ohne Internet im Gerät) | keine Inhalte von dir – nur der übliche Abruf (IP-Adresse, Suchbegriff bzw. gewählte Stimmung) |
| **GitHub** (Microsoft) – nur in der GitHub-Version | Prüfung und Download von App-Updates | technische Verbindungsdaten (IP-Adresse) |

Nutzt du für Mistral oder Black Forest Labs **deinen eigenen API-Schlüssel**, gelten zusätzlich die
Datenschutzbestimmungen dieser Anbieter und die Einstellungen deines Kontos dort.

Vor der ersten Nutzung weist dich die App in einem **Datenschutz-Hinweis** auf diese Übertragung hin und
fragt nach deiner Zustimmung. Ohne Zustimmung werden keine Anfragen an KI-Dienste gesendet. Du kannst die
Zustimmung jederzeit unter **Optionen** widerrufen.

**Werkzeug „Sport“:** Sportart, Ziel und Niveau sowie – nur wenn du sie einträgst – Wettkampftermin und
körperliche Einschränkungen werden mit deiner Anfrage an Mistral gesendet, damit die KI den Plan anpassen
kann. Angaben zu Einschränkungen können Gesundheitsdaten sein; sie sind freiwillig – trag nur ein, was du
teilen möchtest. Angeheftete Sportarten bleiben auf deinem Gerät.

**KI-GenC Plus (Abo, sobald in der App verfügbar):** Wenn du KI-GenC Plus abschließt, brauchst du keinen
eigenen Mistral-Schlüssel. Deine KI-Anfragen laufen dann über den KI-GenC-Server (Betrieb bei Scaleway, Paris,
Frankreich) zu Mistral AI. Der Server leitet die Anfragen nur weiter und **speichert keine Inhalte** (keine
Texte, Bilder oder Sprachaufnahmen). Gespeichert werden: eine nicht zurückrechenbare Kennung deines Kaufbelegs,
der Tarif, das Ablaufdatum und der Verbrauch des laufenden Monats (Kosten und Anzahl der Anfragen). Zur
Prüfung des Abos sendet die App den Kaufbeleg (Google Play) bzw. die Nummer des Kaufs (App Store) an den
Server; dieser fragt bei Google bzw. Apple nach, ob das Abo läuft. Kauf und Zahlung wickeln Google Play bzw.
der App Store ab – Zahlungsdaten erhält KI-GenC nicht. 

**Gratis-Stufe (ab 01.02.2027):** Ohne Abo und ohne eigenen Schlüssel laufen deine KI-Anfragen ebenfalls über den
KI-GenC-Server zu Mistral AI; auch hier werden **keine Inhalte gespeichert**. Damit das Tageslimit gezählt werden kann,
erzeugt die App eine zufällige Kennung dieser Installation. Sie ist nicht mit deinem Namen oder einer Gerätenummer
verknüpft. Der Server speichert davon nur eine Prüfsumme mit der Anzahl der Anfragen des Tages und löscht sie, sobald
an einem späteren Tag die erste Gratis-Anfrage eingeht. Mit eigenem Schlüssel und ohne Abo wird nichts an diesen Server gesendet.

Rechtsgrundlage ist Art. 6 Abs. 1 lit. b DSGVO (Bereitstellung der von dir angeforderten Funktion) sowie
deine Einwilligung nach Art. 6 Abs. 1 lit. a DSGVO.

## 4. Speicherung auf dem Gerät

- API-Schlüssel werden mit dem **Android-Keystore verschlüsselt** gespeichert.
- Unterhaltungen, Aufgaben, erzeugte Bilder, Werkzeug-Ergebnisse und ein **Fehlerprotokoll** liegen im privaten App-Speicher.
- Das Fehlerprotokoll enthält technische Fehlermeldungen (keine Schlüssel) und wird nur geteilt, wenn du es selbst tust.
- **Projekte** (Anweisungen und Wissen) und das **Gedächtnis** (Fakten, die die KI sich über dich merkt) liegen ebenfalls nur im
  privaten App-Speicher. Sie werden bei Chat-Anfragen als Teil der Anfrage an Mistral AI übertragen. Das Gedächtnis lässt sich unter
  **Optionen → Gedächtnis** einsehen, bearbeiten, abschalten und vollständig löschen; beim automatischen Lernen schickt die App deine
  Nachricht zusätzlich einmal an ein kleines Mistral-Modell, um Fakten zu erkennen.
- Du kannst alles unter **Optionen → Alle Unterhaltungen & Bilder löschen** entfernen oder die App deinstallieren.

## 5. Berechtigungen

- **Internet:** Verbindung zu den oben genannten Diensten
- **Mikrofon:** nur für Spracheingabe und Audioaufnahmen, wenn du sie startest
- **Benachrichtigungen:** Erinnerungen an Aufgaben und (GitHub-Version) Update-Hinweise
- **Kamera** (über die Kamera-App): nur wenn du ein Foto oder Video aufnimmst
- **Käufe über Google Play** (nur Play-Store-Version): für das Abo KI-GenC Plus

## 6. Meldungen von KI-Inhalten

Über „Melden“ kannst du problematische KI-Inhalte an den Anbieter senden, direkt aus der App. Übertragen
werden der gewählte Grund, optionale Details, die Art des Inhalts, die App-Version und – nur wenn du zustimmst –
ein Ausschnitt des Inhalts (bei Bildern nur die Beschreibung bzw. der Wunsch, nicht das Bild). Keine Namen,
Konten oder Geräte-Kennungen. Die Meldung wird über ein Google-Formular des Anbieters übermittelt
(Google Ireland Limited, Gordon House, Barrow Street, Dublin 4, Irland) und dort gespeichert, bis sie bearbeitet
ist. Rechtsgrundlage: berechtigtes Interesse an sicheren Inhalten
(Art. 6 Abs. 1 lit. f DSGVO). Kann die Meldung nicht gesendet werden, kannst du sie stattdessen per E-Mail
schicken.

## 7. Deine Rechte

Du hast das Recht auf Auskunft, Berichtigung, Löschung, Einschränkung der Verarbeitung, Datenübertragbarkeit
und Widerspruch sowie das Recht auf Beschwerde bei einer Datenschutz-Aufsichtsbehörde. Da der Anbieter selbst
keine personenbezogenen Daten von dir speichert, wende dich für Daten bei Mistral AI, Pollinations,
Black Forest Labs, Deezer oder Openverse bitte direkt an diese Anbieter.

## 8. Kinder

Die App richtet sich nicht an Kinder unter 16 Jahren.
