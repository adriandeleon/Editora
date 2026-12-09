---
title: "Anfragen ausführen & Antworten"
description: "Eine Anfrage oder eine Datei ausführen, Ergebnisse an den Anfragezeilen, die Antwortansicht, fehlgeschlagene Anfragen, die Ergebnisse von Alle ausführen und der Anfrageverlauf."
source: 15b148cf72ec
---

Teil des [HTTP-Clients](/docs/http-client).

| Aktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Die Anfrage am Cursor ausführen | `http.runRequest` | `C-c C-c` (oder das ▶ in der Randspalte) | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+R |
| Jede Anfrage der Datei ausführen | `http.runFile` | `C-c C-r` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+Enter |
| Die laufende Anfrage abbrechen | `http.cancelRequest` | `C-c C-k` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+K |
| Umgebung auswählen | `http.selectEnvironment` | (Befehlspalette, Umgebungsplakette oder Statusleiste) | — |
| Die Ergebnisse hinter den Anfragezeilen ein- oder ausblenden | `http.toggleInlineResults` | (Befehlspalette) | — |
| Die Anfrage als curl-Befehl kopieren | `http.copyAsCurl` | (Symbol Als cURL kopieren) | — |
| Einen curl-Befehl aus der Zwischenablage in eine Anfrage umwandeln | `http.importCurl` | (Befehlspalette) | — |
| Den Body der Antwort in einem eigenen Tab öffnen | `http.openResponseInTab` | (Symbol In Tab öffnen) | — |

Die Spalte **Emacs-Taste** ist die Standard-Emacs-Tastenbelegung; **Andere Tastenbelegungen** nennt
die Tastenkombinationen, die die Tastenbelegungen CUA, Sublime Text, VS Code und IntelliJ IDEA zuweisen (—, wo
keine es tut). Unter macOS verwenden diese meist ⌘ statt Ctrl; die
[Tastenkürzel-Referenz](/keybindings) listet jede Tastenbelegung auf.

![Eine .http-Datei mit einer GET-Anfrage und ihrem Antwort-Handler, daneben der Antwortbereich: eine Schaltfläche Ausführen, eine Statusplakette 200 OK, die Antwortauswahl, die Tabs Body, Header, Anfrage und Hinweise sowie der formatierte JSON-Body](/screenshots/docs/http-response.png "Eine Anfrage ausführen: Die Antwort öffnet sich neben der Datei.")

In den anderen Tastenbelegungen ist Anfrage ausführen `Ctrl+Alt+R`, Alle ausführen ist
`Ctrl+Alt+Shift+Enter` und Abbrechen ist `Ctrl+Alt+K` (`Option+Cmd+R`,
`Option+Cmd+Shift+Enter` und `Option+Cmd+K` unter macOS in den Tastenbelegungen CUA, Sublime und VS
Code). Der Cursor kann irgendwo im Abschnitt einer Anfrage stehen, einschließlich ihrer
Zeile `###`. **Datei ausführen** und das Kontextmenü des Editors in einer `.http`-Datei
führen ihre Anfragen ebenfalls aus. Während eine Anfrage läuft, wird ihr ▶ zu einem ■; klicken Sie darauf,
um abzubrechen.

Eine `.http`-Datei muss nicht gespeichert sein, um Anfragen zu senden. Eine unbenannte verwendet
die Umgebungsdateien des Projekts, und ihre Antworten bleiben erhalten, wenn Sie sie speichern. Eine
Anfrage, die den Ordner der Datei braucht (eine Body-Datei, ein `>>`-Ziel, `$dotenv`), wird
nicht gesendet, bis die Datei gespeichert ist. Anfragen aus einer Remote-Datei (SFTP) können noch nicht
von diesem Rechner aus laufen; Editora sagt das, statt sie zu senden.

Die Antwort erscheint als eigene **Vorschau** der `.http`-Datei, in derselben
Ansicht Editor / Geteilt / Vorschau, die jeder andere reichhaltige Dateityp verwendet, sodass die Antwort
neben der Anfrage steht, die sie erzeugt hat. Eine Anfrage über das ▶ in der Randspalte auszuführen,
öffnet die geteilte Ansicht automatisch, und der Ansichtsmodus wird pro Datei gespeichert. Wechseln Sie
die Ansicht mit `view.togglePreview` und `view.toggleSplitPreview` oder mit dem schwebenden
Umschalter mit drei Modi oben rechts. Escape in der Antwortansicht kehrt zum
Editor zurück, und der Body, die Header und der Text unter Anfrage reagieren auf die Bewegungs-
und Kopiertasten Ihrer Tastenbelegung (`M-w`, `C-n`, `M->` in Emacs).

## Ergebnisse an den Anfragezeilen

Nachdem eine Anfrage gelaufen ist, zeigt ihre Zeile mit Methode und URL hinter dem
Text, wie es gelaufen ist: `200 OK · 83 ms · ✗ 1 of 3 tests`, `404 Not Found · 1 ms`,
`Connection refused` oder `Not sent`. Der Status steht in der Farbe des Ergebnisses,
fehlgeschlagene Tests und Skriptfehler sind rot, und bestandene Tests erscheinen unauffällig
(`✓ 3 tests`). Auch das ▶ in der Randspalte nimmt die Farbe des Ergebnisses an: Bernstein bei einem
4xx, Rot bei einem 5xx, einem Fehlschlag oder fehlgeschlagenen Tests und die Akzentfarbe bei einem 3xx;
ein Erfolg behält das grüne ▶.

- Klicken Sie auf ein Ergebnis, um diese Antwort anzuzeigen (eine Editor-Ansicht wechselt zu Geteilt);
  fahren Sie mit der Maus darüber, um zu sehen, wann sie lief.
- Der Text wird hinter die Zeile gezeichnet, nie zu ihr hinzugefügt: Er wird nicht kopiert,
  durchsucht, gespeichert oder rückgängig gemacht.
- Die Ergebnisse kommen aus dem [Verlauf](#history) der Datei, sodass sie wieder da sind, wenn
  Sie die Datei erneut öffnen. Ein Ergebnis bleibt, solange die Zeile mit Methode und URL so lautet wie
  beim Lauf der Anfrage; bearbeiten Sie diese Zeile, und das Ergebnis verschwindet. Die
  Header oder den Body zu bearbeiten, behält es.
- Eine abgebrochene Anfrage lässt das vorherige Ergebnis stehen, da sie nicht im
  Verlauf behalten wird.

**Ergebnisse hinter jeder Anfragezeile anzeigen** im Abschnitt HTTP-Client unter
**Einstellungen → Web** schaltet sie aus (standardmäßig an), ebenso
**HTTP: Ergebnisse hinter Anfragezeilen umschalten**.

## Die Antwortansicht

Die Antwortansicht hat eine Kopfzeile, eine Reihe von Tabs und den Inhalt des Tabs.

**Die Kopfzeile** enthält **Ausführen**, mit der Ausführen-Taste daneben, dann den Status
als farbige Plakette (`200 OK`), die Zeit und Größe (`32 ms · 44 B`), die
Umgebung, in der die Anfrage gesendet wurde, und die Auswahl **Verlauf**. Fahren Sie mit der Maus über den
Status, um die vollständige Statuszeile zu sehen und wann die Anfrage gesendet wurde. **Ausführen** sendet
die Anfrage, von der die angezeigte Antwort stammt, erneut, gefunden über ihren Namen (oder ihre
Methode und URL), auch wenn sich die Datei seitdem geändert hat; es wird zu **Abbrechen**, während
eine Anfrage läuft.

**Die Tabs** sind:

| Tab | Was er zeigt |
| --- | --- |
| **Body** | Den Body der Antwort (der Standard-Tab) |
| **Header** | Das Protokoll und den Status (`HTTP/2 200 OK`), dann die Header als Tabelle aus Name und Wert, mit ihrer Anzahl auf dem Tab |
| **Tests** | Die [Tests](/docs/http-client-scripts) der Anfrage, das Log der Skripte und einen etwaigen Fehler; die Anzahl lautet bestanden von gesamt, rot, wenn einer fehlgeschlagen ist |
| **Anfrage** | Die Anfrage, wie sie gesendet wurde, mit ausgefüllten Variablen, und die Adresse, bei der eine Weiterleitung geendet hat |
| **Hinweise** | Die Warnungen (nicht aufgelöste Variablen, übersprungene Skripte, Header, die nicht gesendet werden konnten, eine Weiterleitung zu einem anderen Host, die eigene Header mitnahm) und die Dateien, die `>>` geschrieben hat; die Anzahl ist bernsteinfarben, wenn es eine Warnung gibt |

Header, Tests und Hinweise erscheinen nur, wenn sie etwas enthalten. Ein Lauf
öffnet sich auf **Tests**, wenn ein Test oder ein Skript fehlgeschlagen ist, und auf **Body**, wenn die
Anfrage keine Antwort bekommen hat; Warnungen wechseln nie den Tab. Andernfalls bleibt ein Tab, den Sie gewählt haben,
über Läufe hinweg, solange die Antwort ihn hat. Die Pfeiltasten, Home und End wechseln
zwischen den Tabs. Klicken Sie in der Header-Tabelle mit der rechten Maustaste, um einen Wert, einen Header oder alle
zu kopieren; die Kopiertaste kopiert die ausgewählten Zeilen (`http.copyHeaderValue`,
`http.copyAllHeaders`).

**Die Aktionen** stehen am Ende der Tab-Leiste als Symbole: **Umbrechen** (lange Body-Zeilen,
`http.toggleResponseWrap`; der Tab Anfrage bricht immer um), **Als cURL kopieren**, **In Tab öffnen** und
**Antwort speichern**. Ihre Tooltips zeigen ihre Tasten. **Leeren** steht im Menü **⋯**.
In einem schmalen Bereich wird zuerst die Auswahl Verlauf schmaler, dann werden Zeit und Größe
ausgeblendet, dann wandert Verlauf in eine zweite Zeile; die Symbole klappen in das Menü ⋯ ein, und
dann zeigen die Tabs nur noch ihre Anzahlen.

**Der Body** wird aus gzip oder deflate dekodiert und nach seinem Typ formatiert:

- JSON wird mit 2 Leerzeichen Einrückung formatiert, ein Feld oder Array-Element pro
  Zeile (`"id": 42`), und `[]` / `{}` für leere. NDJSON zeigt einen Wert pro
  Zeile, und **Antwort speichern** und **In Tab öffnen** geben einem Body, der als
  `application/x-ndjson` gesendet wurde, die Endung `.jsonl`, sodass er sich als
  [JSON Lines](/docs/languages#supported-languages) öffnet.
- Einzeiliges HTML wird eingerückt, ein Blockelement pro Zeile, wobei Inline-Text
  in der Zeile seines Blocks bleibt (`<h1>Not Found</h1>`). `pre`, `script`, `style` und
  Kommentare bleiben genau erhalten; HTML, das der Server bereits eingerückt hat, bleibt, wie es ist.
- Einzeiliges XML wird eingerückt.
- Ein Bild wird als Bild gezeigt, mit einer Beschriftung (`PNG · 160 × 160 · 858 B`), einem
  Schachbrettmuster unter transparenten Pixeln und **Einpassen** / **100 %**
  (`http.imageFit`, `http.imageActualSize`). Einpassen, die Vorgabe, verkleinert ein Bild
  immer nur.
- Andere binäre Bodys werden zusammengefasst.

Die Formatierung gilt nur für die Ansicht: **Antwort speichern** und **In Tab öffnen** haben den
Body genau so, wie er empfangen wurde. Antworten über 50 MB werden abgeschnitten, und die Ansicht sagt das.

**Als cURL kopieren** erzeugt einen Befehl für bash oder zsh, der sich sicher einfügen lässt und
nachbildet, was gesendet wurde, einschließlich Datei-Bodys, Formularen, Digest-Authentifizierung und
Weiterleitungen, Multipart-Teiltypen und der HTTP-Version, auch für eine Antwort,
die aus dem Verlauf wiederhergestellt wurde. **cURL aus Zwischenablage importieren** liest einen curl-Befehl aus der Zwischenablage
(das „Copy as cURL“ eines Browsers, `curl.exe` oder eine `$ curl`-Zeile aus einer README) in die aktive `.http`-Datei oder in einen neuen Tab, wenn
keine `.http`-Datei aktiv ist; Body-Zeilen, die das Format nicht senden würde (ab einer Zeile `>`,
`<>` oder `###`), werden zu Kommentaren, sodass ein eingefügter Befehl nie einen
Handler hinzufügt. **Antwort speichern** schreibt den Body genau so, wie er
empfangen wurde (ein Bild wird als Bild gespeichert); der Text aus Status und Headern ist die
zweite Wahl im Dialog.

## Vor, während und nach einem Lauf

- **Vor dem ersten Lauf** und nach **Leeren** sagt der Tab Body, was Ausführen
  senden wird („Ausführen sendet **Get a user**“, die Anfrage am Cursor), zeigt die Ausführen-Taste
  und listet die Anfragen der Datei auf. Klicken Sie auf eine oder gehen Sie zu ihr und drücken Sie Enter,
  um sie auszuführen.
- **Während eine Anfrage läuft**, lautet der Status „Get a user wird gesendet… 1,2 s“
  („3 von 10: …“ bei Alle ausführen), mit einer dünnen Fortschrittslinie unter der
  Kopfzeile. Der Tab Body zeigt statt des alten Bodys eine Zeile **Vorherige** („Vorherige: 200 OK ·
  16:42:31 · Get a user“); klicken Sie darauf, um diese Antwort zu sehen.
- **Nach Abbrechen** lautet der Status „Abgebrochen nach 4,2 s“, die Zeile Vorherige
  kommt zurück, und der Verlauf zeigt diese Antwort ausgewählt.
- **Während eine Vertrauensabfrage wartet** (für [Geheimnisse](/docs/http-client#secrets-and-trusted-folders) oder
  [Skripte](/docs/http-client-scripts#what-a-handler-may-do)), sagt der Bereich „Warte auf Ihre Antwort…“,
  ohne Uhr: Noch wurde nichts gesendet, und die Zeit beginnt, wenn Sie antworten.
  Abbrechen, während die Abfrage offen ist, kehrt zu dem zurück, was vorher angezeigt wurde.

## Wenn eine Anfrage fehlschlägt

Eine Anfrage, die keine Antwort bekommen hat, öffnet sich auf dem Tab Body mit einer Karte:

- einem Titel, der nennt, was schiefgegangen ist: **Verbindung abgelehnt**, **Host nicht gefunden**,
  **Host nicht erreichbar**, **Zeitüberschreitung**, **Zertifikatsproblem**, **Sichere
  Verbindung fehlgeschlagen**, **Verbindung geschlossen**, **Kein HTTP-Server**, **Ungültige
  URL**, **Nicht gesendet** oder **Skript vor der Anfrage nicht ausgeführt**;
- der Erklärung als Satz, den Sie auswählen und kopieren können, etwa
  „Verbindung abgelehnt — lauscht ein Server auf …?“;
- **Erneut ausführen** und **Als cURL kopieren** (aus bei einer Anfrage, die nie gesendet wurde),
  dazu **Skriptausgabe anzeigen**, wenn ein Pre-Request-Skript nicht gelaufen ist.

## Ergebnisse von Alle ausführen

Nach Alle ausführen steht eine Liste seiner Anfragen zwischen der Kopfzeile und den
Tabs.

- **Die Titelzeile** gibt das Ergebnis als farbige Plakette an („3 von 10 fehlgeschlagen“,
  „Alle 10 erfolgreich“, „Abgebrochen · 2 von 4 ausgeführt“), „Tests fehlgeschlagen in 2 Anfragen“ in
  Rot, wenn es welche gab, und wie lange der Lauf gedauert hat. **Nur Fehlschläge** behält die
  Anfragen, die fehlgeschlagen sind, nicht gesendet wurden oder einen fehlgeschlagenen Test hatten
  (`http.toggleOnlyFailures`), und der Winkelpfeil klappt die Liste zu.
- **Jede Zeile** zeigt den Status (den Code, „fehlgeschlagen“ oder „nicht gesendet“), den
  Namen der Anfrage mit ihrer Methode und ihrem Pfad, ihre Zeit und ihre Tests (`✗ 2/3`,
  `✓ 3` oder `—`).
- **Eine Zeile auswählen** zeigt diese Antwort in den Tabs. Die erste fehlgeschlagene
  Anfrage, sonst die erste, deren Tests fehlgeschlagen sind, wird ausgewählt, wenn der Lauf endet.
  Enter oder ein Doppelklick springt zur Anfrage im Editor; klicken Sie mit der rechten Maustaste für
  **Erneut ausführen**, **Als cURL kopieren** oder **Zur Anfrage springen**
  (`http.runSelectedAgain`, `http.goToSelectedRequest`).

Die Liste nimmt höchstens etwa 40 % des Bereichs ein und scrollt für sich. Sie verschwindet
beim nächsten Lauf und bei **Leeren**. Ein abgebrochenes Alle ausführen behält und listet die
Anfragen, die fertig waren.

## Verlauf

Die Auswahl **Verlauf** in der Kopfzeile enthält die letzten Antworten der Datei,
jede mit dem Namen ihrer Anfrage und der Zeit. Die letzten 10 werden im Konfigurationsordner
von Editora gespeichert und kommen zurück, wenn Sie die Datei erneut öffnen. Gespeicherte Bodys sind auf 1 MB begrenzt,
und die Werte von Anmeldedaten-Headern (Authorization, Cookies und Header, deren Namen
nach Tokens, Geheimnissen, API-Schlüsseln und Passwörtern klingen) werden maskiert, ebenso jeder Wert, den ein
Lauf aus `$processEnv`, `$env` oder `$dotenv` gelesen hat. Eine mit
`# @no-log` markierte Anfrage wird nie gespeichert. **HTTP: Antwortverlauf zeigen…**
(`http.showHistory`) öffnet die Auswahl über die Tastatur, und **HTTP: Gezeigte
Anfrage erneut ausführen** (`http.runShownAgain`) sendet die Anfrage der angezeigten früheren
Antwort. **Leeren** im Menü ⋯ (`http.clearHistory`) leert den Verlauf der Datei,
einschließlich der gespeicherten Kopie. Der Verlauf folgt einer umbenannten oder verschobenen Datei, wird
mit einer gelöschten entfernt und von jedem Fenster geteilt, das die Datei zeigt.
**Konfiguration exportieren** schließt ihn nur ein, wenn Sie „HTTP-Antwortverlauf
einschließen“ ankreuzen.

Cookies gelten für einen Lauf: Alle ausführen teilt sie zwischen seinen Anfragen, und eine
für sich ausgeführte Anfrage beginnt ohne welche.
