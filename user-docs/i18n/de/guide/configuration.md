---
title: Konfiguration
description: "Der Konfigurationsordner, settings.json, der Sitzungszustand und wie Sie das alles exportieren oder zurücksetzen."
source: 865b15f87257
---

Editora bewahrt Einstellungen und Sitzungszustand in einem Konfigurationsordner auf. Die meisten Einstellungen
haben eine Oberfläche im Einstellungsfenster; alles darunter ist reiner Text, den Sie
von Hand bearbeiten können.

## Das Einstellungsfenster

Öffnen Sie es mit **Ansicht: Einstellungen** (`view.settings`: `Ctrl+,` in den Tastenbelegungen CUA, Sublime
und VS Code, `Ctrl+Alt+S` in IntelliJ, `⌘,` in allen vier unter macOS). Die
Seitenleiste gruppiert die Seiten, jede mit einem Symbol vor ihrem Namen (Seiten, die anderswo in Editora ein Symbol haben, etwa Git oder Terminal,
verwenden dasselbe); eine Seite, deren Funktion noch in der Beta ist (KI, KI-Agent, KI-Aktionen, Remote, Synchronisierung, MCP-Server,
Plug-ins), trägt in der Seitenleiste und neben ihrem Titel eine **Beta**-Plakette, und GitLab, das noch früher
dran ist, eine **Alpha**-Plakette. Jeder
Seitentitel hat einen Link **?**, der die Dokumentation dieser Seite für die
Editora-Version öffnet, die Sie verwenden. Das Fenster passt in jeder Sprache in seine Mindestbreite
von 900 px.

![Das Einstellungsfenster auf der Seite Erscheinungsbild: die Bereichsschaltflächen Benutzer und Projekt, ein Suchfeld, eine Seitenleiste mit Seiten und Symbolen, und die Einstellungen der Seite für Sprache, Schrift, Design und Editor-Design über einer Live-Vorschau](/screenshots/docs/settings.png "Das Einstellungsfenster: Seiten in der Seitenleiste, jede mit ihrem Symbol.")

- Änderungen gelten sofort. Es gibt keine Schaltfläche OK oder Speichern, und die Fußzeile
  sagt das. Jede Einstellung ist auch ein Paletten-Befehl; siehe
  [Einstellungen aus der Palette](#settings-from-the-palette).
- Das Fenster öffnet sich beim ersten Mal zentriert über dem Editorfenster. Danach
  bleibt es für den Rest der Sitzung dort, wo Sie es hingestellt haben.
- Ein Textfeld wird übernommen, wenn Sie Enter drücken, wenn Sie es verlassen und wenn Sie
  das Fenster schließen.
- Ein Zahlenfeld nimmt eine ganze Zahl in seinem Bereich an. Eine Zahl außerhalb des Bereichs oder
  anderer Text bleibt im Feld stehen, rot markiert, mit einem Tooltip, der den
  Bereich nennt; die Einstellung behält ihren Wert, bis Sie den Text korrigieren oder die Pfeile verwenden.
- Andere unbrauchbare Eingaben, etwa eine Lineal-Liste, ein TODO-Muster, ein
  Remote-Host oder -Port, eine URL der Plug-in-Registry oder ein Sync-Branch, färben ihr
  Feld ebenfalls rot, nennen den Grund und behalten, was Sie getippt haben.
- Zeilen, die nur zählen, solange ein Schalter an ist, sind ausgegraut, solange er aus ist,
  mit dem Hinweis „Schalte „…“ ein, um diese Einstellungen zu ändern.“ Das gilt auf jeder
  Seite. Ein ausgeschalteter Schalter wird so gezeichnet, dass er in jedem Design sichtbar ist, und ein
  deaktivierter ist grau.
- Die Listeneditoren (Snippets, Vorlagen, Abkürzungen, Externe Werkzeuge und
  Remote-Sites) speichern ebenfalls jede Änderung sofort; nur Makros behält Speichern
  und Verwerfen. Das Löschen eines Eintrags aus einer Liste fragt zuerst „„…“ löschen?“, mit
  Abbrechen als Standardschaltfläche.
- Jede Liste auf einer Seite (Abkürzungen, Externe Werkzeuge, Makros und ihre Schritte,
  Vorlagen, Snippets, das persönliche Wörterbuch, Vertrauenswürdige Ordner, die Symbolleisten-Listen,
  Remote-Sites, Typdarsteller und der Rest) hat ein Kontextmenü mit dem,
  was ihre Schaltflächen mit einer Zeile tun: Bearbeiten…, Umbenennen…, Nach oben und Nach unten, Entfernen,
  Deaktivieren oder Aktivieren, und Kopieren, wo die Zeile Text hat. Die Menütaste oder Shift+F10
  öffnet es an der ausgewählten Zeile. Die Befehle **Liste** (*Liste: Öffnen*,
  *Liste: Kopieren*, *Liste: Umbenennen…*, *Liste: Ein- oder ausschalten*, *Liste: Entfernen*,
  *Liste: Nach oben*, *Liste: Nach unten*) tun dasselbe aus der Palette oder über eine eigene
  Taste und holen dabei zuerst das Einstellungsfenster nach vorn.
- Die Schaltflächen und Links des Fensters, die etwas tun, sind ebenfalls Befehle, etwa
  **Einstellungen: Alles auf Standard zurücksetzen…**, **Einstellungen: Einstellungssicherung wiederherstellen…**,
  **Einstellungen: Hilfe zur gezeigten Seite öffnen** und **Einstellungen: Nur geänderte ein/aus**.
- Die Seite Editor ist gegliedert in Anzeige, Bearbeiten, Zwischenablage, Einrückung und
  Speichern, gefolgt von Leistung, Logs, CSV, Dateivorschauen und Export & Druck.
  Updates, Vertrauenswürdige Ordner und
  [Anwendungsprotokoll anzeigen…](/docs/troubleshooting#seeing-errors-in-a-packaged-build)
  stehen auf der Seite Erweitert.
- Die **Sprache** auf der Seite Erscheinungsbild legt die Sprache der Oberfläche fest:
  **Automatisch (System)**, das der Sprache des Systems folgt und auf
  Englisch zurückfällt, oder Englisch, Spanisch, Französisch, Deutsch, Italienisch, Portugiesisch, Niederländisch,
  Polnisch, Russisch, vereinfachtes Chinesisch oder Hindi. Jedes
  Menü, jeder Dialog und jede Meldung ist in jeder davon übersetzt. Hindi verwendet eine Schrift,
  die mit Editora geliefert wird; Chinesisch wird mit der chinesischen Schrift Ihres Systems gezeichnet.
- Einige Einstellungen gelten erst, wenn Editora startet: die **Sprache** auf der
  Seite Erscheinungsbild, das Zusammenführen der Menüleiste mit der Titelleiste und das Ein- oder
  Ausschalten von Plug-ins. Sobald Sie eine davon ändern, sagt ihre Zeile, dass sie nach einem Neustart gilt, und
  die Fußzeile sagt „Starte Editora neu, um N Änderungen zu übernehmen.“ mit einer Schaltfläche **Jetzt neu starten**.
  Jetzt neu starten oder **Anwendung:
  Neu starten** (`app.restart`) in der Palette beendet Editora auf die übliche Weise, fragt nach
  ungespeicherten Dateien und startet Editora erneut; das Abbrechen des Beendens bricht den
  Neustart ab.

### Einstellungen aus der Palette

Jede Einstellung lässt sich ändern, ohne das Fenster zu öffnen. Die meisten Seiten haben einen
Befehl, der die Einstellungen der Seite mit Namen und Werten auflistet: Wählen Sie eine, um
sie umzuschalten, aus ihren Möglichkeiten zu wählen oder ihren Wert einzutippen.

| Befehl | Umfasst |
| --- | --- |
| **Terminal: Einstellung ändern…** | Die Shell, das Design, die Textgröße, den Cursor, Desktop-Benachrichtigungen und den Rest der Seite Terminal |
| **Debuggen: Einstellung ändern…** | Die Seite Debuggen |
| **LSP: Spracheinstellung ändern…** | ShellCheck und shfmt, XML- und HTML-Formatierung, ESLint und die Formatierer, die Aktionen beim Speichern |
| **Build: Einstellung ändern…** | Den Befehl jedes Build-Werkzeugs, Mavens Standard-JDK, Node.js, Vor dem Ausführen bauen |
| **Verschlüsselung: Einstellung ändern…** | Die Seite Verschlüsselung |
| **Einstellungssynchronisierung: Einstellung ändern…** | Die Seite Synchronisierung |
| **Web: Einstellung ändern…** | Die Skripte des HTTP-Clients und den Browser, den er öffnet |
| **Editor: PDF-Einstellung ändern…** | Ausrichtung, Ränder und Code-Schriftgröße exportierter und gedruckter PDFs |

Einstellungen, die für sich stehen, haben einen eigenen Befehl, darunter **Ansicht:
Dateivorschau umschalten…**, **Ansicht: Zeilenumbruch in Prosa umschalten**, **Ansicht: Glühbirne
für Schnellkorrekturen umschalten**, **Ansicht: Problemzähler umschalten**, **GitHub: gh-Befehl
festlegen…**, **Remote: Container-Engine festlegen…**, **Rechtschreibprüfung: Standardsprache
festlegen…**, **KI: API-Schlüssel festlegen…** (in ein Feld mit Punkten getippt), **KI-Agent: Befehl
eines Clients festlegen…** und **Markdown-Lint: Schweregrad einer Regel festlegen…**.

Jeder speichert, was seine Zeile in den Einstellungen speichern würde, und ein offenes Einstellungsfenster zeigt
die Änderung sofort. Die Rückfrage vor dem Einfügen mehrerer Zeilen in ein Terminal
hat keinen Befehl: Sie schützt Sie, deshalb schaltet nur ihre Zeile sie aus.

### Geänderte Einstellungen

Eine Zeile, deren Wert vom Standard abweicht, hat eine Markierung an ihrem vorderen Rand,
und ein Screenreader liest sie als „Geändert“ vor. Die Seitenleiste zeigt neben jeder Seite,
wie viele ihrer Einstellungen vom Standard abweichen.

Eine geänderte Zeile hat unter ihrem Text einen Link **Auf Standard zurücksetzen** und denselben
Eintrag in ihrem Kontextmenü. Er setzt die Einstellungen dieser Zeile auf ihre
Standardwerte zurück und lässt jede andere Zeile in Ruhe. API-Schlüssel und die Grenzen des Lokalen Verlaufs
werden nie markiert oder zeilenweise zurückgesetzt. Eine versehentlich zurückgesetzte Zeile kommt
mit [Bearbeiten: Letztes Entfernen rückgängig machen](/docs/undo-history#undo-last-removal) zurück, ausgeführt im
Editorfenster.

Der Schalter **Geändert** neben dem Suchfeld listet nur die Einstellungen auf, die
von ihrem Standard abweichen; `@modified` in die Suche zu tippen bewirkt dasselbe. Eine
Zeile, die Sie auf ihren Standard zurückstellen, verschwindet aus der Liste.

In einem Projektfenster wählt der Umschalter **Einstellungen bearbeiten für Alle Projekte | Dieses Projekt: Name**
oben im Fenster, wessen Einstellungen die Seiten bearbeiten; siehe
[In einem Projekt](#inside-a-project).

![Das Einstellungsfenster mit eingeschaltetem Geändert: Die Seite Editor zeigt nur ihre vier geänderten Einstellungen, Minimap anzeigen und Fixiertes Scrollen aus, Lange Zeilen in Code umbrechen an und Tabulatorbreite 2, jeweils mit Auf Standard zurücksetzen, und die Kategorien ohne Änderungen in der Seitenleiste ausgegraut](/screenshots/docs/settings-changed.png "Einstellungen, gefiltert auf die Werte, die Sie geändert haben.")

### Suche

Das Suchfeld oben in der Seitenleiste findet eine Einstellung über ihren Titel, ihre
Beschreibung, die Namen ihrer Karte und Seite, die Möglichkeiten einer Liste und zusätzliche
Schlüsselwörter. Jedes getippte Wort muss vorkommen, in beliebiger Reihenfolge. Seiten ohne Treffer
werden in der Seitenleiste ausgegraut, und Zeilen, deren Titel oder Beschreibung passt, werden
eingefärbt.

Die Seite mit dem besten Treffer öffnet sich. Ein Treffer im Titel einer Zeile zählt mehr als
einer in ihrer Beschreibung oder ihren Schlüsselwörtern, und ein ganzes Wort mehr als ein Teil davon;
Wörter, die eine Seite benennen (*keymaps*, *build tools*), öffnen diese Seite. Manche Einstellungen
werden auch unter anderen Namen gefunden: *zoom* findet Schriftgröße, *line endings* und *crlf*
die EditorConfig-Zeile (Zeilenende), *encoding* deren Zeichensatz, *hotkey* und
*keybinding* die Tastenkürzel, *colour scheme* die Designs, *soft wrap* die Umbruchzeilen
und *gutter* die Zeilennummern. Ein Befehlsname findet die Seite Tastenbelegungen und
setzt Ihre Wörter in deren Tastenkürzel-Filter.

- `Ctrl+F` (`Cmd+F` unter macOS) springt von überall im Fenster zum Suchfeld.
  Ein Buchstabe oder eine Ziffer, getippt während die Seitenleiste den Fokus hat, startet eine
  Suche, und Down im Suchfeld führt zurück zur Seitenleiste.
- Escape leert die Suche; ein zweites Escape schließt das Fenster.
- `@modified` im Suchfeld zeigt nur die Einstellungen, die Sie geändert haben; siehe
  [Geänderte Einstellungen](#settings-you-changed).
- Ein Befehl, der die Einstellungen auf einer Seite öffnet, etwa **Snippet: Verwalten…** oder
  **Einstellungssynchronisierung: Einrichten…**, leert zuerst die Suche. Ein erneutes Öffnen des Fensters
  behält die letzte Suche, markiert, sodass Tippen sie ersetzt.

## Konfigurationsordner

Der Ordner wird nach dieser Rangfolge gewählt:

| Quelle | Ort |
| --- | --- |
| `--config-dir <path>` (CLI) | dieser Pfad |
| Flag `--dev` | `~/.editora-dev/` |
| `EDITORA_CONFIG_DIR` (Umgebungsvariable) | dieser Pfad |
| Standard | `~/.editora/` |

`--dev` hat Vorrang vor der Variable, sodass ein Entwicklungsstart nie Ihren alltäglichen
Ordner verwendet; um eine Entwicklungsinstanz auf einem anderen Ordner auszuführen, nennen Sie ihn mit
`--config-dir`.

`~` ist Ihr Home-Verzeichnis; unter Windows ist das `%USERPROFILE%`, der Standardordner
ist also `%USERPROFILE%\.editora`.

Verwenden Sie `--dev`, um eine Entwicklungsinstanz auszuführen, die Ihre alltäglichen
Einstellungen und Ihre Sitzung nie berührt. Der aktive Pfad wird in **Über Editora** angezeigt. Alle Flags
stehen in der [Kommandozeilen-Referenz](/docs/cli).

### Zwei Editoren auf einem Konfigurationsordner

Ein zweiter Start geht normalerweise an den Editor, der bereits auf demselben
Konfigurationsordner läuft, sodass ein Ordner einen Prozess hat. Wenn Sie einen weiteren mit
[`--new-instance`](/docs/cli#one-editor-not-two) starten, erhalten Sie zwei Prozesse, die sich
den Ordner teilen. Das ist sicher: Jeder schreibt nur, was er geändert hat, sodass Einstellungen,
Sitzungen, Projekte, Notizen, Lesezeichen, Haltepunkte, Makros, das Wörterbuch und der
Lokale Verlauf aus beiden erhalten bleiben.

Der zweite Prozess zeigt einmalig einen Hinweis in seiner Statusleiste. Eine Änderung, die in
einem Prozess gemacht wird, erscheint im anderen erst, nachdem dieser neu gestartet ist, und wenn beide
dieselbe Einstellung oder denselben Eintrag ändern, gewinnt der zuletzt gespeicherte.
Die [Einstellungssynchronisierung](/docs/settings-sync) läuft nur im ersten Prozess.

## Dateien

| Datei | Enthält |
| --- | --- |
| `settings.json` | Einstellungen: Schrift, Design, Tastenbelegung, Tabulatorbreite, Ansichtsoptionen, automatisches Speichern, überschriebene Tastenkürzel. Nie KI-API-Schlüssel |
| `workspace-state.json` | Sitzung des Fensters ohne Projekt: offene Dateien, Faltungen, Anordnung der Werkzeugfenster, Fenstergeometrie und der für lose Dateien gewählte [Python-Interpreter](/docs/python#the-python-interpreter) |
| `windows/<id>.json` | Sitzung jedes weiteren Fensters ohne Projekt |
| `recent-files.json` | Liste der zuletzt geöffneten Dateien |
| `search-history.json` | Ihre letzten Anfragen in [In Dateien suchen](/docs/navigation#find-in-files) |
| `agent-sessions.json` | Ihre letzten Chats mit dem [KI-Agenten](/docs/ai#ai-agent), damit Sie sie fortsetzen können. Der Titel jedes Chats stammt aus seinem ersten Prompt |
| `projects.json` + `projects/<id>.json` | Projektindex und die Sitzung jedes Projekts, einschließlich des dafür gewählten [Python-Interpreters](/docs/python#the-python-interpreter) |
| `bookmarks.json` | Lesezeichen (je Projekt) |
| `notes.json` | Persönliche Notizen (je Projekt) |
| `reviews.json` | Threads des [Code-Reviews](/docs/code-review) (je Repository) |
| `breakpoints.json` | Haltepunkte des Debuggers (je Projekt) |
| `debug-adapters.json` | Ihre eigenen [Debug-Adapter](/docs/debugging-adapters#debug-adapters-of-your-own), geöffnet mit **Debuggen: Debug-Adapter bearbeiten** |
| `languages.json`, `grammars/*.json` | Ihre eigenen [Sprachen](/docs/languages#languages-of-your-own) und deren TextMate-Grammatiken, geöffnet mit **Sprachen: Eigene Sprachen bearbeiten** |
| `language-servers.json` | Ihre eigenen [Sprachserver](/docs/lsp#language-servers-of-your-own), geöffnet mit **LSP: Sprachserver bearbeiten** |
| `connections.json` | Gespeicherte SFTP-Verbindungen (ohne Geheimnisse), mit der Angabe, ob jeder Host [Befehle ausführen](/docs/remote) darf, seinen Werkzeugbefehlen und welche Container und WSL-Distributionen die Werkzeuge eines Projekts ausführen dürfen |
| `plugins.json` + `plugins/<id>/` | Aktivierte Plug-ins und ihre Ordner |
| `dictionary.txt` | Ihre hinzugefügten Wörter für die Rechtschreibprüfung |
| `macros.json` | Gespeicherte Tastaturmakros (Formatversion 2; eine ältere Datei wird beim Lesen umgewandelt, und ihre Tastenkürzel bleiben erhalten) |
| `abbreviations.json` | Ihre Abkürzungen |
| `trusted-folders.json` | Ordner, denen Sie vertraut haben: Ihre Builds, Projekteinstellungen, JavaScript-Werkzeuge und HTTP-Skripte dürfen laufen, und Sprachserver dürfen ihre Builds laden ([was Vertrauen erlaubt](/docs/trusted-folders)) |
| `snippets/<lang>.json`, `templates/*.json` | Ihre Snippets und Dateivorlagen |
| `themes/*.css`, `editor-themes/*.css` | Ihre [eigenen Designs](/docs/themes-fonts) |
| `history/` | [Lokaler Verlauf](/docs/local-history) |
| `http-history/` | Die letzten Antworten des [HTTP-Clients](/docs/http-client) und die gewählte Umgebung für jede `.http`-Datei |
| `keys/secrets.enc` + `keys/secrets.key` | KI-API-Schlüssel, verschlüsselt mit AES-256-GCM, nur wo kein Schlüsselbund des Systems antwortet (siehe [wo API-Schlüssel aufbewahrt werden](/docs/ai#where-api-keys-are-kept)). Der Einstellungsexport lässt den Ordner aus |
| `cache/` | Daten, die Editora herunterlädt oder erstellt und neu erstellen kann: XML-Schemas, der Maven-Archetyp-Katalog, kompilierte Kotlin-Skripte, der Skript-Runner des HTTP-Clients. Der Einstellungsexport lässt ihn aus |

Einstellungen, Sitzungen und Listendateien sind **JSON**. Fehlt `settings.json`,
wandelt Editora eine vorhandene `settings.toml` automatisch um. Sobald der JSON-Ersatz
sicher geschrieben ist, wird die alte Datei in
`settings.toml.migrated` umbenannt und aufbewahrt, weil die JSON-Datei ihre
Kommentare nicht übernimmt.

### Sicherheitskopien

Diese Ordner und Dateien enthalten Kopien, die Editora anlegt, bevor es etwas ersetzt.
Sie werden nur bei Bedarf angelegt.

| Pfad | Enthält |
| --- | --- |
| `recovery/` | Den Text von Tabs mit ungespeicherten Änderungen, für die [Wiederherstellung nach einem Absturz](/docs/undo-history#crash-recovery). Wird beim Speichern oder Schließen entfernt |
| `save-backups/` | Den vorherigen Inhalt einer Datei, die an Ort und Stelle überschrieben wird, bis dieses Speichern abgeschlossen ist. Eine Kopie, die ein unterbrochenes Speichern hinterlassen hat, wird beim nächsten Start angeboten |
| `line-ending-originals/` | Die ursprünglichen Bytes der letzten 30 Dateien, deren [gemischte Zeilenenden](/docs/editorconfig#files-with-mixed-line-endings) ein Speichern umgeschrieben hat |
| `sync/` | Die Arbeitskopie der [Einstellungssynchronisierung](/docs/settings-sync) (`sync/repo/`) und Kopien von Dateien, die eine Synchronisierung ersetzt hat (`sync/backups/`) |
| `settings.json.before-reset-<date>.bak` | Die Einstellungen, wie sie vor **Auf Standard zurücksetzen** oder **Aus Sicherung wiederherstellen…** waren |
| `backups/config.before-import-<date>.zip` | Die gesamte Konfiguration, wie sie vor **Konfiguration importieren…** war, einschließlich des HTTP-Verlaufs (nie der KI-API-Schlüssel), nur für Sie lesbar |
| `<name>.v<n>.bak` | Eine von einem neueren Editora geschriebene Datei, von einem älteren beiseitegelegt (siehe [Schema-Versionierung](#schema-versioning)) |
| `<name>.corrupt.bak` | Eine Konfigurationsdatei, die beim Lesen leer, beschädigt oder kein gültiges UTF-8 war |

Eine Konfigurationsdatei, die nicht gelesen werden kann, wird nie stillschweigend durch Standardwerte ersetzt: Das
Original wird nach `<name>.corrupt.bak` kopiert, und das Problem wird beim Start in der
Statusleiste gemeldet.

### In einem Projekt

Diese Dateien liegen im Projekt selbst statt in Ihrem Konfigurationsordner, sodass
sie committet und geteilt werden können:

| Datei | Enthält |
| --- | --- |
| `.editora/settings.json` | Die eigenen Werte dieses Projekts dafür, wie seine Dateien bearbeitet werden, seine Build-Befehle, Debugger-Programme und Sprachserver (die Liste folgt) |
| `.editora/run-configurations.json` | Für das Team exportierte [Ausführungskonfigurationen](/docs/run-debug) |
| `.editora/debug-adapters.json` | Die eigenen [Debug-Adapter](/docs/debugging-adapters#debug-adapters-of-your-own) des Projekts, verwendet, sobald dem Ordner vertraut wird |

Die `.editora/settings.json` eines Projekts kann nur diese festlegen:

| Einstellung | In der Datei |
| --- | --- |
| Einrückungsstil (erkennen, Leerzeichen oder Tabs) und Tabulatorbreite (1 bis 16) | `editor` → `indentStyle`, `tabSize` |
| Lineale und Lineale je Sprache (Spalten 1 bis 1000) | `editor` → `rulers`, `languageRulers` |
| Lange Zeilen in Code umbrechen, und in Markdown und reinem Text | `editor` → `wordWrap`, `wordWrapProse` |
| Leerzeichen am Zeilenende beim Speichern entfernen, und Dateien beim Speichern mit Zeilenumbruch beenden | `editor` → `trimTrailingWhitespace`, `insertFinalNewline` |
| Sprache der Rechtschreibprüfung (`en_US`, `en_GB`, `es`, `es_MX` oder `fr`) | `editor` → `spellLanguage` |
| Der Befehl, den jedes Build-Werkzeug ausführt (Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, Clojure, Leiningen, Babashka) | `buildCommands`, je Werkzeug |
| Das Programm der Debugger für Java, Python, JavaScript, Go, Rust, C#, Ruby und PHP sowie GDB | `debugTools`, je Debugger |
| Welcher Sprachserver für eine Sprache laufen soll und ob er laufen soll | `lspCommands`, `lspEnabled`, je Server |
| Die [Optionen des Bash-Servers](/docs/shell#bash-server-options) | `bashIde` |
| Die [Optionen des HTML-Servers](/docs/html-language-server#settings--lsp--html) (die `html.*`-Namen von VS Code) | `html`, oder die punktierten `html.…`-Schlüssel von VS Code auf oberster Ebene |

```json
{
  "version": 2,
  "editor": { "tabSize": 2, "rulers": [100], "trimTrailingWhitespace": true },
  "buildCommands": { "maven": "./mvnw" },
  "lspEnabled": { "rust": false }
}
```

Erscheinungsbild, Tastenbelegung und Schriften bleiben persönlich, denn das Auschecken eines Repositorys
sollte nicht den Editor eines anderen umräumen. Das Entfernen von Leerzeichen am Zeilenende und
der abschließende Zeilenumbruch existieren nur je Projekt: Für Ihre eigenen Einstellungen bleiben sie
`.editorconfig` überlassen. Ein Wert außerhalb des Bereichs wird ignoriert, statt passend gemacht zu werden.

- **Vertrauen.** Die Werte des Projekts gelten erst, wenn Sie dem Ordner vertrauen
  (*Projekt: Einstellungen dieses Projekts vertrauen*, `lsp.trustProjectSettings`, oder
  **Ordner vertrauen…** in den Einstellungen). Ohne Vertrauen kann ein Projekt trotzdem einen
  Sprachserver ausschalten, da dann nur weniger läuft, die Optionen des Bash-Servers außer
  seinen Programmpfaden und dem explainshell-Server festlegen und die
  Optionen des HTML-Servers festlegen, von denen keine ein Programm ausführt.
- **`.editorconfig` hat Vorrang**, wo es etwas festlegt: Die Werte des Projekts treten an
  die Stelle Ihrer, und die `.editorconfig`-Regeln einer Datei kommen trotzdem zuerst.
- **In den Einstellungen.** In einem Projektfenster steht oben in den Einstellungen **Einstellungen
  bearbeiten für Alle Projekte | Dieses Projekt: Name**. *Dieses Projekt* nennt das
  Projekt (den Namen, den der Fenstertitel zeigt, mit dem Ordner im Tooltip);
  der Tooltip von *Alle Projekte* sagt, dass es in jedem Fenster gilt, außer ein Projekt
  legt eigene Werte fest. Solange **Dieses Projekt** gewählt ist, ist die Leiste eingefärbt, das Fenster
  heißt *Einstellungen — Projekt: Name*, und der Hinweis unter der Leiste nennt das
  Projekt und die `.editora/settings.json`, in die die Änderungen gehen. In **Alle
  Projekte** bearbeitet jede Zeile Ihre eigenen Einstellungen, und eine Zeile,
  die das Projekt festlegt, sagt „Von diesem Projekt überschrieben“. In **Dieses Projekt** lassen sich nur die
  oben aufgeführten Zeilen ändern; jede zeigt den Wert des Projekts oder Ihren
  als Ausgangspunkt, und eine Änderung wird in die Datei des Projekts geschrieben, wobei
  der Rest erhalten bleibt. Eine Zeile, die das Projekt festlegt, sagt „Für dieses Projekt festgelegt“ und hat
  **Meine Einstellung verwenden**, was den Wert des Projekts entfernt. Solange dem Ordner
  nicht vertraut wird, sagt die Leiste das und bietet **Ordner vertrauen…**, und die Zeilen sagen, dass der
  Wert erst angewendet wird, wenn dem Ordner vertraut wird.
- Eine von einem neueren Editora geschriebene Datei wird nicht aus den Einstellungen geändert; bearbeiten Sie sie als
  Datei. Die Datei eines Remote-Projekts wird nicht gelesen.

**Projekt: Projekteinstellungen bearbeiten…** (`project.editSettings`) legt die Datei
mit einem Beispiel an. Eine vorhandene TOML-Datei eines Projekts bleibt lesbar und wird
umgewandelt, wenn Sie **Projekteinstellungen bearbeiten** öffnen. Siehe
[Projekte](/docs/workspace#settings-a-project-can-commit).

## Einstellungen (settings.json)

Bearbeiten Sie sie im Einstellungsfenster oder direkt:

```json
{
  "fontFamily": "JetBrains Mono",
  "fontSize": 14,
  "theme": "Editora Dark",
  "tabSize": 4,
  "autoSave": "afterDelay"
}
```

`autoSave` akzeptiert `off`, `afterDelay` oder `onFocusChange`. Der Text-Zoom wird
getrennt als `fontZoom` gespeichert (eingestellt mit `C-=` / `C--` / `C-0` oder Ctrl+Mausrad).
Solange er nicht 100 % beträgt, sagt die Seite Erscheinungsbild das, mit einem Link
**Zoom zurücksetzen**.

### settings.json von Hand bearbeiten

Der Link **Pfad** auf der Seite Erweitert öffnet `settings.json` in einem Editor-Tab.
Wenn Sie sie dort speichern, gilt sie sofort in jedem Fenster, Einstellungsfenster eingeschlossen,
und die Statusleiste sagt „Die gespeicherte settings.json wurde übernommen.“ Eine Datei, die kein
gültiges JSON ist, wendet nichts an; korrigieren Sie sie und speichern Sie erneut. Änderungen mit einem anderen
Programm gelten beim nächsten Start von Editora.

Unter dem Pfad listet die Seite Erweitert die Werte auf, die nicht so verwendet werden,
wie sie geschrieben sind:

- ein Schlüssel, der keine Einstellung ist: Er wird ignoriert und beim nächsten Speichern entfernt;
- ein Wert vom falschen Typ: Der Standardwert wird verwendet;
- ein Wert, der passend gemacht wurde, etwa eine Schriftgröße von -5, die als 6 verwendet wird.

### Container

`containerEngine` ist der Befehl, den Editora für ein Projekt ausführt, dessen
[Werkzeuge in einem Container laufen](/docs/remote#tools-in-a-container): leer (der
Standard) bedeutet `docker`; `podman` funktioniert ebenso, und auch eine Befehlszeile wie
`flatpak-spawn --host docker`. Es ist das Feld **Container-Engine**
unter Einstellungen → Remote. `containerBindings` merkt sich den Container, den Sie
für jeden Projektordner mit *Container: Werkzeuge dieses Projekts in einem
Container ausführen…* gewählt haben, vom Ordnerpfad zum Containernamen; *Container: Werkzeuge dieses
Projekts hier ausführen* entfernt den Eintrag des Ordners. Ob ein Container oder eine WSL-Distribution
die Werkzeuge eines Projekts ausführen darf, steht in `connections.json`, zusammen mit den
Antworten der Hosts.

### Werkzeuge für JavaScript und TypeScript

`nodePath` ist das Node.js, das Ausführen, Ausführungskonfigurationen, Debuggen, Paket-Skripte,
die Sprachserver und HTTP-Skripte verwenden. Es ist das Feld **Node.js** auf seiner
eigenen Karte unter **Einstellungen → Build-Werkzeuge**, neben npm. Leer (der Standard) bedeutet
automatisch: die Version aus `.nvmrc` oder `.node-version` des Projekts, wenn nvm sie hat,
sonst `node` im PATH.

ESLint und Formatierung sind die Zeilen **ESLint und Formatierung** der TypeScript-Karte
unter **Einstellungen → LSP**. ESLint, Prettier und Biome laufen nur in einem vertrauenswürdigen
Ordner:

| Schlüssel | Zeile in den Einstellungen | Standard |
| --- | --- | --- |
| `eslintEnabled` | Mit ESLint prüfen | `true` |
| `jsFormatter` | Formatierer: `auto` (Automatisch), `prettier`, `biome` oder `server` (TypeScript-Server) | `auto` |
| `jsOrganizeImportsOnSave` | Importe beim Speichern organisieren | `false` |
| `eslintFixOnSave` | ESLint-Korrekturen beim Speichern anwenden | `false` |
| `jsFormatOnSave` | Beim Speichern formatieren | `false` |

**Automatisch** formatiert mit dem eigenen Prettier oder Biome des Projekts, wenn es eines hat,
sonst mit dem TypeScript-Server. Die drei Aktionen beim Speichern laufen in dieser Reihenfolge
nach einem Speichern, das Sie selbst auslösen, nie nach dem automatischen Speichern. Wenn sie die
Datei ändern, wird sie erneut gespeichert, und ihre Änderungen werden in einem Schritt rückgängig gemacht. Siehe
[Sprachserver](/docs/lsp).

### Python

Die Python-Einstellungen stehen auf der Karte **Python** unter **Einstellungen → LSP**. Die
Karte bleibt bearbeitbar, auch wenn Sprachserver und Debuggen ausgeschaltet sind, denn Ausführen
und Tests verwenden den Interpreter ebenfalls:

| Schlüssel | Zeile in den Einstellungen | Standard |
| --- | --- | --- |
| `pythonDebugCommand` | Python-Interpreter (Rückfall für Ausführen, Debuggen und Code-Intelligenz) | leer (das erste Python im `PATH`) |
| `pythonFormatOnSave` | Beim Speichern formatieren (Ruff/Black) | `false` |

Der Interpreter ist der Rückfall: Er wird verwendet, wenn ein Projekt keine virtuelle
Umgebung (`.venv` oder `venv`) hat und keine dafür gewählt wurde. Ein Pfad oder ein bloßer
Name wie `python3.12` funktioniert; ein bloßer Name wird im `PATH` gesucht, für
Ausführen und Debuggen ebenso wie für Pyright. Die Schaltfläche **Wählen…** der Karte führt
**Python: Interpreter auswählen** (`python.selectInterpreter`) aus, das den
Interpreter für das Projekt des Fensters wählt; diese Wahl wird mit der Sitzung des Projekts
gespeichert, nicht in `settings.json`. Siehe
[Der Python-Interpreter](/docs/python#the-python-interpreter).

**Beim Speichern formatieren (Ruff/Black)** formatiert eine Python-Datei mit Ruff oder Black (zuerst dem
eigenen des Projekts) nach einem Speichern, das Sie selbst auslösen, und speichert sie erneut, wenn
das sie verändert hat. Automatisches Speichern formatiert nicht.

### Java debuggen

Die Einstellungen des Java-Debuggers stehen auf der Karte **Java** unter **Einstellungen →
Debuggen**:

| Schlüssel | Zeile in den Einstellungen | Standard |
| --- | --- | --- |
| `debugHotCodeReplace` | Codeänderungen in ein laufendes Java-Programm übernehmen: `auto` (Beim Speichern), `manual` (Nur mit „Debuggen: Codeänderungen übernehmen“) oder `off` (Nie) | `auto` |
| `debugStepFilters` | Hineinspringen überspringt JDK-Klassen und synthetische Methoden | `true` |
| `debugShowStatics` | Statische Felder unter Variablen anzeigen | `true` |
| `debugShowToString` | toString()-Werte anzeigen | `true` |
| `debugSuspendAllThreads` | Alle Threads anhalten, wenn einer anhält | `false` |
| `debugExceptionTypes` | Ausnahme-Haltepunkte: nur diese Klassen (durch Kommas getrennt) | leer (jede Ausnahme) |

**toString()-Werte anzeigen** zeigt, was `toString()` jedes Objekts zurückgibt,
wofür bei jedem Halt Code Ihres Programms läuft; ausgeschaltet lauten Objekte `Type@id`. Es
wirkt ab der nächsten Debug-Sitzung. Siehe
[Werte prüfen](/docs/debugging-values#inspecting-values).

**Alle Threads anhalten, wenn einer anhält** lässt einen Haltepunkt, eine Ausnahme oder einen
Schritt jeden Thread des Programms anhalten, und Fortsetzen setzt sie alle fort; ausgeschaltet hält nur
der Thread an, der darauf traf. Es wirkt ab der nächsten Debug-Sitzung. Siehe
[Threads in einem Java-Programm](/docs/java#threads-in-a-java-program).

### Python debuggen

Die Karte **Python** unter **Einstellungen → Debuggen** hat:

| Schlüssel | Zeile in den Einstellungen | Standard |
| --- | --- | --- |
| `debugPythonSubprocesses` | Python-Unterprozesse debuggen | `true` |
| `debugPythonTemplates` | Haltepunkte in Templates: `auto` (Automatisch), `on` (Django und Jinja) oder `off` (Aus) | `auto` |

Eingeschaltet wird ein Prozess, den ein debuggtes Python-Programm startet (`multiprocessing`, ein
Python-Unterprozess), ebenfalls debuggt, in einer eigenen Sitzung; ausgeschaltet läuft er
ohne den Debugger. **Haltepunkte in Templates** lässt einen Haltepunkt in einem Django-
oder Jinja-Template an seiner Zeile anhalten; Automatisch schaltet es für ein Projekt ein, das
Django oder Jinja verwendet. Siehe
[Python debuggen](/docs/python#debugging).

### Go debuggen

Die Zeilen **Go-Goroutinen** unter **Einstellungen → Debuggen** wählen, welche
Goroutinen die Threads-Ansicht auflistet:

| Schlüssel | Zeile in den Einstellungen | Standard |
| --- | --- | --- |
| `debugGoHideRuntimeGoroutines` | Laufzeit-Goroutinen ausblenden | `true` |
| `debugGoPprofLabels` | pprof-Labels in Namen (`*` für jedes Label oder Schlüssel wie `job, region`) | `*` |
| `debugGoGoroutineFilter` | Goroutinen-Filter, in der Syntax von Delve (`-with label job=*`) | leer (jede Goroutine) |

Siehe [Goroutinen](/docs/go#goroutines).

### Ausdrücke auswerten

**Ausdrücke auswerten** unter **Einstellungen → Debuggen** hat:

| Schlüssel | Zeile in den Einstellungen | Standard |
| --- | --- | --- |
| `debugEvaluationTimeLimit` | Zeitlimit, in Sekunden (`0` ist der eigene Wert jedes Debuggers) | `10` |

GDB und der Debugger von Python brechen den Aufruf eines Ausdrucks nach dieser Zeit ab, und das
Programm bleibt angehalten, wo es war. Siehe
[Zeitlimit](/docs/debugging-values#time-limit).

### Lineale und Einrückungslinien

Das sind die Zeilen unter **Einstellungen → Editor → Anzeige**:

| Schlüssel | Zeile in den Einstellungen | Standard |
| --- | --- | --- |
| `showColumnRuler` | Lineale anzeigen | `true` |
| `rulers` | Lineale, etwa `80, 120` (leer für keine) | `[80]` |
| `languageRulers` | Lineale je Sprache, etwa `java: 100; python: 79, 88` | keine |
| `showIndentGuides` | Einrückungslinien anzeigen | `true` |

`languageRulers` ordnet einer Sprache ihre eigenen Spalten zu, die statt `rulers` für
Dateien in dieser Sprache verwendet werden; eine leere Liste bedeutet, dass diese Sprache keine Lineale hat.
Spalten reichen von 1 bis 1000. Ein `max_line_length` in `.editorconfig` ersetzt das
erste Lineal (siehe [EditorConfig](/docs/editorconfig#rulers-and-max_line_length)).
Im Modus für große Dateien sind die Einrückungslinien aus, egal was die Einstellung sagt.

Die Paletten-Befehle, die sie festlegen, und wie Lineale und Einrückungslinien
gezeichnet werden, stehen unter
[Leerraum und das Spaltenlineal](/docs/editing#whitespace-and-the-column-ruler).

```json
{
  "rulers": [80, 120],
  "languageRulers": { "java": [100], "python": [79, 88], "markdown": [] },
  "showIndentGuides": true
}
```

### Zeilenumbruch

Zwei Zeilen unter **Einstellungen → Editor → Anzeige**, eine für Code und eine für Prosa
(siehe [Zeilenumbruch](/docs/editing#word-wrap)):

| Schlüssel | Zeile in den Einstellungen | Standard |
| --- | --- | --- |
| `wordWrap` | Lange Zeilen in Code umbrechen | `false` |
| `wordWrapProse` | Lange Zeilen in Markdown und reinem Text umbrechen | `true` |

*Ansicht: Zeilenumbruch umschalten* (`view.toggleWordWrap`) schaltet diejenige der beiden um,
die für die vorne liegende Datei gilt.

## Schema-Versionierung

Jede strukturierte Konfigurationsdatei trägt eine `schemaVersion`. Editora migriert ältere Dateien beim Lesen
automatisch auf den neuen Stand. Eine Datei, die von einem **neueren** Editora geschrieben wurde als dem, das Sie verwenden,
wird nach `<name>.v<n>.bak` gesichert, und es werden Standardwerte geladen, sodass ein älterer Build
eine neuere Konfiguration nie überschreibt. Wenn Sie zum neueren Build zurückkehren, legt dieser die
Kopie zurück, sofern die an ihrer Stelle verbliebene Datei noch nur Standardwerte enthält.

## Exportieren und zurücksetzen

- **Konfiguration exportieren…** (Einstellungen → Erweitert, oder `config.export`) packt den
  aktiven Konfigurationsordner in ein ZIP-Archiv mit Zeitstempel in Ihrem Home-Verzeichnis.
  `.bak`-Sicherungen und installierte Plug-ins sind enthalten. Der Lokale Verlauf wird ausgelassen,
  weil er den Text Ihrer Dateien enthält und keine Konfiguration. Ein Dialog
  fragt vor dem Exportieren, wenn es etwas Sensibles auszulassen gibt:
  - KI-API-Schlüssel werden nie exportiert: weder der Schlüsselbund des Systems noch der
    verschlüsselte Ordner `keys/`, der sie dort enthält, wo es keinen Schlüsselbund gibt (siehe
    [Wo API-Schlüssel aufbewahrt werden](/docs/ai#where-api-keys-are-kept)).
  - Der Antwortverlauf des HTTP-Clients wird ausgelassen, außer Sie setzen das Häkchen bei **HTTP-Antwortverlauf
    einschließen**: Gespeicherte Antworten enthalten Antwortinhalte und vollständige
    Anfrage-URLs, die Tokens oder Schlüssel enthalten können.

  Ein Passwort oder Token in der Repository-URL der [Einstellungssynchronisierung](/docs/settings-sync)
  wird immer aus dem Export entfernt. Laufzeitdateien werden nie aufgenommen:
  heruntergeladene Sprachserver und Debug-Adapter, das installierte ShellCheck und
  shfmt, die Typst-CLI, `jdtls`-Arbeitsbereiche, der Ordner `sync/`, die Sperrdateien,
  die Datei des MCP-Endpunkts mit ihrem aktiven Token und das Sitzungsprotokoll.
- **Auf Standard zurücksetzen** (in der Fußzeile des Fensters oder unter Einstellungen → Erweitert) fragt
  zuerst, und **Abbrechen** ist die Standardschaltfläche. Der Dialog listet auf, was zurückgesetzt wird
  und was erhalten bleibt, und nennt die Sicherung, die er gleich schreiben wird.
  - Zurückgesetzt: Erscheinungsbild, Editor- und Spracheinstellungen, die Wahl der Tastenbelegung (zurück auf
    Emacs), Werkzeug- und Serverbefehle, KI- und Sprachserver-Optionen, externe
    Werkzeuge, TODO-Muster, die Anordnung der Symbolleiste und Plug-ins (ausgeschaltet).
  - Erhalten: KI-API-Schlüssel, die Sync-Verbindung, gespeicherte Remote-Sites, der Text-Zoom, Ihre
    eigenen Tastenkürzel (gespeichert mit der Tastenbelegung, in der Sie sie angelegt haben; Tastenkürzel von
    Makros, externen Werkzeugen und Ausführungskonfigurationen wandern mit in die Standard-Tastenbelegung),
    Snippets, Vorlagen, Abkürzungen, Makros und das persönliche
    Wörterbuch. Eine Grenze des Lokalen Verlaufs, die höher als der Standard ist, bleibt
    ebenfalls erhalten, sodass ein Zurücksetzen nie Revisionen löscht.

  Bevor etwas zurückgesetzt wird, werden die aktuellen Einstellungen neben
  `settings.json` als `settings.json.before-reset-<date>.bak` gespeichert, und die Statusleiste
  nennt diese Datei. Kann die Kopie nicht geschrieben werden, wird nichts zurückgesetzt.
- **Konfiguration importieren…** (Einstellungen → Erweitert, oder *Konfiguration: Aus
  ZIP importieren*, `config.import`) liest eine mit Konfiguration exportieren erstellte ZIP-Datei. Ihr
  Dialog listet die Teile auf: Einstellungen, Tastenbelegung und Tastenkürzel, externe
  Werkzeuge, Snippets, Dateivorlagen, Abkürzungen, das persönliche Wörterbuch,
  Makros, eigene Designs, Remote-Sites, Lesezeichen, Notizen und Haltepunkte sowie
  Plug-ins. Jeder Teil sagt, ob die ZIP-Datei ihn enthält und was er hier ersetzen,
  hinzufügen und entfernen würde. Entfernen Sie das Häkchen bei einem Teil, um Ihren zu behalten. Lesezeichen, Notizen und
  Haltepunkte (sie benennen Dateien mit den Pfaden des anderen Rechners) und Plug-ins
  (sie führen Code aus) beginnen ohne Häkchen.
  - Ein importierter Teil ersetzt Ihren als Ganzes. Ein leerer KI-API-Schlüssel in der ZIP-Datei
    behält den Schlüssel, den Sie haben, und ein Plug-in, dessen Kopie in der ZIP-Datei kein `data/` hat,
    behält hier seine Daten.
  - Sicherheitseinstellungen werden nie importiert: die Plug-in-Unterstützung, die URL der Plug-in-Registry
    und deren Signaturprüfung, die MCP-Unterstützung, ihre Freigaben für Bearbeitungen und Befehle
    und die Befehle, die Sie erlaubt haben, sowie die Verbindung zur Claude Code IDE bleiben, wie sie
    hier sind, was auch immer die ZIP-Datei sagt. Der Dialog sagt das unter
    Einstellungen.
  - Importierte Plug-ins, die in der ZIP-Datei eingeschaltet waren, sind auch hier eingeschaltet, aber keines
    davon läuft, bis Sie erneut zustimmen, was es tut: Einstellungen → Plug-ins zeigt
    jedes als *Seit dem Aktivieren geändert*, und ein Häkchen zeigt, was es
    tun kann. Updates oder Entfernungen, die auf dem anderen
    Rechner auf einen Neustart warteten, werden nie importiert.
  - Fensteranordnungen, zuletzt geöffnete Dateien, Projekte, vertrauenswürdige Ordner und der Lokale Verlauf
    gehören zum anderen Rechner und werden nie importiert; der Dialog sagt, wie
    viele Dateien er auslässt.
  - Bevor etwas ersetzt wird, wird Ihre aktuelle Konfiguration nach
    `backups/` im Konfigurationsordner kopiert.
  - Einstellungen, Tastenkürzel, externe Werkzeuge, Snippets, Vorlagen,
    Abkürzungen und das Wörterbuch gelten sofort in jedem offenen Fenster.
    Makros, Designs, Remote-Sites, Lesezeichen und Plug-ins gelten nach einem Neustart,
    den der letzte Dialog mit **Jetzt neu starten** anbietet.
  - Eine Datei, die keine ZIP-Datei ist, eine ZIP-Datei ohne `settings.json` auf oberster Ebene, ein
    Eintrag außerhalb des Konfigurationsordners, eine ZIP-Datei, die größer ist, als ein Export sein könnte, oder
    ein Export aus einem neueren Editora wird abgelehnt, und nichts wird importiert.
- **Aus Sicherung wiederherstellen…** (Einstellungen → Erweitert, neben **Auf Standard zurücksetzen**)
  listet diese Sicherungen, die neueste zuerst, in einem Auswahlfenster auf (tippen zum Filtern, Enter zum
  Wählen, Esc zum Abbrechen) und stellt die gewählte wieder her. Die
  aktuell geltenden Einstellungen werden zuerst als neue Sicherung gespeichert, sodass sich eine Wiederherstellung
  auf dieselbe Weise rückgängig machen lässt.

## Mehr

- Tastenbelegungen und Neubelegen: [Tastenbelegungen & Tastenkürzel](/docs/keymaps).
- Designs, Schriften und Zoom: [Designs & Schriften](/docs/themes-fonts).
- Snippets und Vorlagen: [Snippets & Vorlagen](/docs/snippets-templates).
- Dieselben Snippets, Abkürzungen, Vorlagen, dasselbe Wörterbuch und dieselben Tastenkürzel auf
  jedem Rechner: [Einstellungssynchronisierung](/docs/settings-sync).

Alle internen Details stehen in der
[README](https://github.com/adriandeleon/Editora/blob/master/README.md).
