---
title: KI-Unterstützung
description: "Einmalige KI-Aktionen und ein eingebetteter Coding-Agent, über die Anthropic-API, ein lokales OpenAI-kompatibles Modell, den Anbieter des Editora-Agenten, Codex oder die Claude Code CLI. Standardmäßig aus."
source: 084558b7a2a6
---

Editora hat optionale KI, **standardmäßig aus** und von Ihnen zu konfigurieren. Sie
besteht aus zwei Teilen: schnellen einmaligen Aktionen und einem vollwertigen eingebetteten Agenten.
Um mehrere Agent-Chats nebeneinander laufen zu lassen, jeden in einem eigenen Worktree, gibt es
außerdem die [ADE](/docs/ade), ein Fenster, das um Agent-Sitzungen herum gebaut ist (Alpha).

## Einschalten

1. Schalten Sie **KI aktivieren** unter **Einstellungen → KI** ein (oder `view.toggleAiEnabled`). Dieser
   Hauptschalter steuert alles auf dieser Seite: Solange er aus ist, ist jede KI-Funktion
   deaktiviert, was auch immer ihre eigene Einstellung sagt.
2. Schalten Sie den Teil ein, den Sie möchten: **KI-Aktionen** (`view.toggleAi`), den **KI-Agenten**
   (`view.toggleAgent`) oder beide.
3. Für die KI-Aktionen wählen Sie einen [Anbieter](#providers), geben ihm einen Schlüssel oder einen
   Endpunkt und drücken **Verbindung testen** auf der Seite KI-Aktionen (oder führen
   **KI: Verbindung testen**, `ai.testConnection`, aus). Für den Agenten installieren Sie einen ACP-Agenten
   und prüfen seinen Befehl unter Einstellungen → KI-Agent.
4. Die Inline-Vervollständigung hat ihren eigenen Schalter unter KI-Aktionen
   (`view.toggleAiCompletion`) und bleibt aus, bis Sie sie einschalten.

### Das Menü KI

Solange der Hauptschalter an ist, hat die Menüleiste ein Menü **KI**, zwischen Werkzeuge
und Fenster; schalten Sie KI aus, verschwindet das Menü. Es sammelt, was sonst
über die Palette und die Rechtsklickmenüs verteilt ist. Die Einträge, die Sie jeden Tag verwenden,
liegen auf der obersten Ebene; der Rest eine Ebene tiefer:

- der **KI-Agent**: ihn öffnen, eine Sitzung starten, zum Chat gehen, die
  Auswahl zum Prompt hinzufügen, ihn das Problem am Cursor beheben lassen, ihn stoppen;
  **Chats** enthält das Fortsetzen einer Sitzung, die Chatliste, den nächsten und vorherigen
  Chat, Chats in einem Worktree, das Kopieren der letzten Antwort, das Zeigen jedes Schritts und
  das Agent-Layout;
- die **KI-Aktionen** für den Code am Cursor (Erklären, Prüfen, Korrigieren, Fehler
  erklären, Namen vorschlagen), mit **Mit KI bearbeiten** für die, die ihn ändern
  (Umschreiben, Vereinfachen, Umwandeln, Typen hinzufügen, Dokumentation hinzufügen, Tests generieren) und
  **Mit KI erzeugen** für die, die etwas anderswo schreiben: eine Commit-Nachricht,
  eine Pull-Request-Beschreibung, eine Regex, einen Shell-Befehl;
- **Mit Agent prüfen** (Änderungen prüfen, Seit der letzten Prüfung, Nicht festgeschrieben,
  Branch und Review-Kommentare an den Agenten senden), **Agentenänderungen in der Datei** und
  **Zug zurücknehmen**, für das, was ein Agent geändert hat;
- der Hauptschalter der KI und drei Untermenüs mit Einstellungen, jedes mit dem Schalter seines
  Teils oben: das des Agenten, das des Anbieters der KI-Aktionen (mit Inline-Vervollständigung)
  und **MCP-Server und Claude Code** für die Verbindung, die externe
  Agenten verwenden.

Ein Eintrag, dessen Teil aus ist, ist ausgegraut, und sein Tooltip nennt den Schalter, der
ihn einschaltet.

![Einstellungen auf der Seite KI: der Hauptschalter KI aktivieren eingeschaltet, mit seiner Beschreibung, und die Seiten KI-Agent und KI-Aktionen in der Seitenleiste unter KI aufgeführt](/screenshots/docs/settings-ai.png "Einstellungen → KI: der Hauptschalter für jede KI-Funktion.")

## KI-Aktionen

Diese rufen das Modell direkt auf (gestreamt) und werden unter **Einstellungen → KI-Aktionen**
aktiviert:

| Aktion | Befehl |
| --- | --- |
| Eine Commit-Nachricht aus dem gestagten Diff generieren | `ai.generateCommitMessage` |
| Die Auswahl erklären (in einen neuen Markdown-Puffer) | `ai.explainSelection` |
| Die Auswahl nach einer Anweisung umschreiben (rückgängig machbar) | `ai.rewriteSelection` |
| Die Auswahl oder das Problem unter dem Cursor anhand der Diagnosen des Sprachservers korrigieren (rückgängig machbar) | `ai.fixSelection` |
| Die Auswahl vereinfachen, ohne zu ändern, was sie tut (rückgängig machbar) | `ai.simplifySelection` |
| Typannotationen, Type Hints oder Null-Annotationen hinzufügen (rückgängig machbar) | `ai.addTypes` |
| Die Auswahl umwandeln: funktionaler Stil, einfache Schleifen, async/await, JSON, YAML oder ein Ziel, das Sie eintippen (rückgängig machbar) | `ai.convertSelection` |
| Den Doc-Kommentar der Auswahl schreiben und einfügen (rückgängig machbar) | `ai.addDocs` |
| Unit-Tests für die Auswahl in einen neuen Tab schreiben | `ai.generateTests` |
| Die Auswahl auf Fehler prüfen (in einen neuen Markdown-Puffer) | `ai.reviewSelection` |
| Das Problem unter dem Cursor oder einen ausgewählten Fehler oder Stacktrace erklären | `ai.explainError` |
| Namen für das Symbol unter dem Cursor vorschlagen und es dann umbenennen | `ai.suggestName` |
| Einen regulären Ausdruck aus einer Beschreibung schreiben, in die Suchleiste | `ai.regexFromDescription` |
| Einen Shell-Befehl aus einer Beschreibung schreiben, an der Eingabeaufforderung des Terminals | `ai.shellCommandFromDescription` |
| Die Beschreibung eines Pull Requests aus dem Diff des Branches schreiben | `ai.generatePrDescription` |
| Die laufende Generierung stoppen | `ai.cancel` |
| Die Verbindung zum Anbieter testen | `ai.testConnection` |

**Auswahl umschreiben** und **Commit-Nachricht generieren** setzen den Text des Modells in
Ihre Arbeit ein, daher übernehmen sie eine Antwort nur, wenn sie **vollständig** ist. Eine Antwort, die
am Ausgabelimit des Modells abgeschnitten wurde, endete, weil die Verbindung geschlossen wurde, leer
zurückkam oder abgelehnt wurde, wird verworfen, und die Statusleiste sagt, was davon. Ein
Umschreiben wird auch verworfen, wenn sich der ausgewählte Text geändert hat, während die Antwort
erzeugt wurde. Erklären
schreibt in einen eigenen Puffer, daher wird eine unvollständige Erklärung behalten und als
unvollständig markiert.

Umschreiben lehnt eine Auswahl ab, die länger als 120.000 Zeichen ist, statt einen
Teil davon zu senden, weil die Antwort die ganze Auswahl ersetzt. Korrigieren, Vereinfachen, Typen
hinzufügen und Umwandeln sind Umschreiben mit einer eingebauten Anweisung, daher gelten für sie
dieselben Regeln.

Die schwebende Leiste über einer Auswahl hat **Erklären** und **Umschreiben** und ein
Menü **Mehr** mit dem Rest. Das Untermenü **KI-Aktionen** im Rechtsklickmenü des Editors
listet sie alle auf. Aktionen, die den Text ändern, fehlen in einem schreibgeschützten
Puffer.

- **Korrigieren** ohne Auswahl nimmt die Zeilen des Problems unter dem Cursor. Es
  teilt dem Modell die Meldungen des Sprachservers für diese Zeilen mit; ohne
  Server bittet es das Modell, die Fehler selbst zu finden. Es ist außerdem der letzte Eintrag der
  Schnellkorrekturen (**Alt+Enter** oder die Glühbirne) in einer Zeile mit einem Problem,
  und die Glühbirne erscheint in einer solchen Zeile auch dann, wenn der Server keine eigene
  Korrektur hat. Beim Überfahren eines Problems erscheinen die Links **Mit KI korrigieren** und **Erklären** unter seiner
  Meldung; der Tooltip bleibt, während der Zeiger darauf wandert.
- **Dokumentation hinzufügen** schreibt den Doc-Kommentar, den die Sprache verwendet (Javadoc, JSDoc, KDoc,
  `///` und so weiter), und fügt ihn über der ersten Zeile der Auswahl ein, mit deren
  Einrückung. In Python kommt der Docstring in die Definition, unter ihre
  erste Zeile.
- **Tests generieren** öffnet einen neuen, ungespeicherten Tab, der wie die Testdatei heißt
  (`FooTest.java`, `test_foo.py`, `foo.test.ts`, `foo_test.go`). Speichern Sie ihn dort, wo
  Ihre Tests liegen.
- **Namen vorschlagen** bietet fünf Namen in einer Auswahlliste an. Der gewählte kommt in
  die Abfrage **Umbenennen** des Sprachservers, sodass sich jede Verwendung ändert. Wo kein Server
  umbenennen kann, wird der Name stattdessen in die Zwischenablage kopiert.
- **Regex aus Beschreibung** (auch die KI-Schaltfläche am Ende der Optionen der Suchleiste)
  setzt das Muster in die Suchleiste, mit eingeschalteten regulären Ausdrücken. Ein Muster, das sich nicht kompilieren lässt, wird stattdessen
  in die Zwischenablage kopiert, und die Statusleiste sagt das.
- **Shell-Befehl aus Beschreibung** (auch die KI-Schaltfläche neben dem **+** des
  Terminals und das Rechtsklickmenü des Terminals) tippt den Befehl an der
  Eingabeaufforderung des Terminals ein, führt ihn aber nicht aus; prüfen Sie ihn und drücken Sie **Enter**. Ist kein Terminal
  bereit, öffnet es eines und legt den Befehl in die Zwischenablage.
- **Pull-Request-Beschreibung schreiben** öffnet **Pull Request erstellen**, während die
  Beschreibung geschrieben wird. In diesem Formular tut **Mit KI schreiben** unter
  *Beschreibung* jederzeit dasselbe. Es ersetzt, was das Beschreibungsfeld
  enthält.

Oben auf der Seite **KI-Aktionen** zeigt eine Statusplakette, ob der
Anbieter antwortet: ein grünes *Verbunden* oder ein rotes *Funktioniert nicht* mit dem Grund.
Das Öffnen der Einstellungen sendet keine Anfrage. Editora prüft nur, solange die Seite KI-Aktionen
angezeigt wird, mit einer winzigen Anfrage, und zeigt ein Ergebnis aus den letzten drei
Minuten erneut, statt zweimal zu fragen. **Verbindung testen** neben der Plakette
prüft immer erneut. Solange **KI aktivieren** oder **KI-Aktionen** aus ist, ist die Plakette
grau und nennt den Schalter, der aus ist, die Zeilen der Seite sind ausgegraut, und ein Hinweis
sagt, welchen Schalter Sie einschalten müssen.

Es gibt außerdem die **Inline-Vervollständigung**: Nach einer Tipppause erscheint am Cursor ein gedämpfter einzeiliger
Geistertext-Vorschlag, und **Tab** übernimmt ihn. Sie verwendet ein eigenes schnelles
Modell (Standard `claude-haiku-4-5`), getrennt vom Modell der Aktionen (Standard
`claude-opus-4-8`).

## KI-Agent

Der **KI-Agent** ist ein Chat mit einem eingebetteten Coding-Agenten über das
[Agent Client Protocol](https://agentclientprotocol.com) (ACP). Standard ist der
Adapter `claude-agent-acp` von Claude Code, aber jeder ACP-Agent funktioniert
(Einstellungen → KI-Agent). Der Agent ist ein **selbst installiertes externes Werkzeug, nie
mitgeliefert**. Jeder Client hat eine Karte mit seinem Befehl und einer Zeile, die sagt, ob
er vorhanden ist, zum Beispiel *claude-agent-acp: gefunden (/usr/local/bin/claude-agent-acp)*
oder *gemini: nicht gefunden*; die Karte des verwendeten Clients ist mit **Aktiv** markiert.

Wählen Sie einen Client in der Liste **Aktiver Agent-Client**. Acht sind externe Werkzeuge
mit eigenen Karten, bei denen das Befehlsfeld den Standardbefehl ersetzt;
der neunte, der [Editora-Agent](#editora-agent), ist eingebaut.

| Client | Standardbefehl |
| --- | --- |
| Claude Code | `claude-agent-acp` (der ACP-Adapter: `npm install -g @agentclientprotocol/claude-agent-acp`) |
| Claude Code CLI (Ihr Claude-Abo) | `claude`, das offizielle Programm selbst: siehe [Claude Code CLI](#claude-code-cli) |
| Gemini CLI | `gemini --acp` |
| GitHub Copilot CLI | `copilot --acp` |
| Codex CLI | `codex-acp` (der ACP-Adapter: `npm install -g @agentclientprotocol/codex-acp @openai/codex`, dann `codex login`) |
| Qwen Code | `qwen --acp` |
| OpenCode | `opencode acp` |
| LM Studio / Bionic (OpenCode) | `opencode acp`, ausgerichtet auf das Modell und den lokalen API-Endpunkt, die auf der Seite KI-Aktionen für LM Studio / Bionic festgelegt sind |
| Editora-Agent | keiner: Er läuft in Editora |

Der Adapter von Claude Code wurde umbenannt, und Editora startet nur noch den neuen Befehl, `claude-agent-acp`. Der alte, `claude-code-acp`, erhält keine Updates mehr und läuft nicht mehr an seiner Stelle: Meldet ein Chat, dass der Adapter von Claude Code nicht starten konnte, installieren Sie das oben genannte Paket.

- Solange der [MCP-Server](/docs/mcp) an ist, bekommt jede neue Sitzung außerdem
  **die eigenen Werkzeuge von Editora**: Ihre geöffneten Dateien, Änderungen, die Sie rückgängig machen oder freigeben können,
  Diagnosen, Suche, Definitionen und Verweise, Review-Kommentare, Testergebnisse
  und den Debug-Zustand. Der Agent startet dafür das `editora mcp` von Editora
  und fragt Sie vor jeder Aktion wie bei seinen anderen Werkzeugen. **Einstellungen → KI-Agent
  → Dem Agenten die Werkzeuge von Editora geben** schaltet das aus; es gilt ab der
  nächsten Sitzung. Chats in der [ADE](/docs/ade) bekommen sie ebenfalls, ohne dass ein
  IDE-Fenster geöffnet ist.
- Seine Dateilesezugriffe sehen den **ungespeicherten** Text Ihrer geöffneten Puffer.
- Seine Änderungen an geöffneten Dateien werden als **rückgängig machbare Pufferänderungen** übernommen, die Sie prüfen und
  speichern.
- Ein Schreibzugriff auf eine Datei, die **nicht geöffnet** ist, geht auf die Festplatte. Der vorherige Text der Datei
  wird zuerst im [Lokalen Verlauf](/docs/local-history) gesichert
  (ein Eintrag namens *Vor Änderung durch KI-Agent*), und der Schreibzugriff wird abgelehnt, wenn diese Kopie
  nicht angelegt werden kann. Bei ausgeschaltetem Lokalem Verlauf wird ohne Kopie geschrieben.
  Die Datei behält ihre Kodierung, ihr Byte-Order-Mark und ihre Zeilenenden.
- Er **kann keinen Text ersetzen, den er nicht gesehen hat**. Ein Schreibzugriff wird abgelehnt, wenn sich die Datei
  oder der Puffer geändert hat, seit der Agent sie zuletzt gelesen hat, einschließlich Text, den Sie in
  der Zwischenzeit getippt haben; der Agent wird angewiesen, die Datei erneut zu lesen.
- Eine Aktion, die eine Erlaubnis braucht, wird im Verlauf des Chats erfragt, als bernsteinfarbene
  Karte: was der Agent tun will und, bei einer Änderung an einer Datei, ihre ersten Zeilen
  (**Ganze Änderung zeigen** zeigt den Rest). Wählen Sie, wie lange die Antwort gilt:
  **Einmal erlauben**, **Für diese Sitzung erlauben** (bis die Agent-Sitzung endet;
  andere Chats fragen weiterhin) oder **In diesem Projekt immer erlauben**. Eine Zeile auf der
  Karte sagt, was eine gemerkte Antwort abdeckt: bei einem Befehl das Programm und seinen
  Unterbefehl (*Befehle, die mit „git status“ beginnen*, nie `git push`); bei einer
  Änderung Änderungen an Dateien in diesem Projekt. Ein Befehl, der eine Shell oder einen
  Interpreter ausführt oder der verkettet, über eine Pipe leitet, umleitet oder ersetzt, wird
  für genau diesen Text und nur für die Sitzung gemerkt. Bei einer Änderung außerhalb des Projekts
  oder an den eigenen Einstellungen von Editora wird jedes Mal gefragt. Ablehnen oder **Esc**
  verweigert dies einmal; eine Ablehnung wird nie gemerkt, außer Sie wählen die eigene
  „nie“-Antwort des Agenten.
- Tab erreicht die Antworten der Karte; **↑** und **↓** wechseln zwischen ihnen, **Enter**
  antwortet und **Esc** lehnt ab. Von überall beantworten **Agent: Erlauben**
  (`agent.permission.allow`), **Agent: Für diese Sitzung erlauben**
  (`agent.permission.allowAlways`) und **Agent: Ablehnen**
  (`agent.permission.reject`) sie; „Immer“ wird nur auf der Karte gewählt. Die Karte
  nimmt nie den Tastaturfokus, sodass das, was Sie im Editor tippen, dort bleibt, und für
  einen Moment nach ihrem Erscheinen beantworten Klicks, Tasten und Befehle sie nicht. Eine
  Anfrage, die noch offen ist, wenn der Zug endet, schließt sich unbeantwortet. Die
  Statusleiste sagt, wenn eine wartet.
- **Einstellungen → KI-Agent → Immer erlaubte Anfragen** listet jede Antwort „In diesem
  Projekt immer erlauben“ mit ihrem Projekt auf; **Entfernen** (oder das Kontextmenü der Zeile)
  nimmt eine zurück, und der Agent fragt wieder.
- In einem Projektordner, dem Sie nicht vertraut haben, bittet der erste Prompt Sie, dem
  Ordner zuerst zu vertrauen, wie es Sprachserver und Builds tun: Ein Agent kann beim Start
  die eigenen Einstellungen des Ordners laden (Claude Code führt die Hooks in seiner
  `.claude/settings.json` aus). Lehnen Sie ab, startet nichts.
- Er arbeitet in dem Projekt, das in seinem eigenen Fenster geöffnet ist: Dieser Ordner ist der Ort, an dem er
  läuft, und seine Dateilese- und -schreibzugriffe sind darauf beschränkt. Ohne Projekt
  ist der Ordner der der aktiven Datei. Ohne beides bekommt der Agent einen neuen,
  leeren eigenen Ordner, den nur Sie öffnen können und der gelöscht wird, wenn die
  Sitzung endet; er startet nie in Ihrem Home-Ordner. Er kann nie die
  eigene Konfiguration von Editora oder Metadaten der Versionsverwaltung wie
  `.git/` anfassen, und er kann den eigenen `.editora/`-Ordner des Projekts lesen, aber nicht schreiben
  (seine Sprachserver-Befehle, geteilten Ausführungskonfigurationen und Reviews).
- Wenn sich das Projekt des Fensters ändert (zum Beispiel, weil Projekte ausgeschaltet werden),
  endet die Sitzung, und das Panel sagt das. Der nächste Prompt startet eine neue Sitzung
  im neuen Ordner und fragt zuerst, wenn diesem Ordner nicht vertraut wird.
- In einer [großen Datei ohne Rückgängig](/docs/undo-history#files-without-undo) geht einer
  Änderung des Agenten eine Kopie im Lokalen Verlauf voraus, oder sie wird abgelehnt, wenn keine
  angelegt werden kann.
- Antworten erscheinen, während sie gestreamt werden. Entfernte Bilder in einer Antwort werden nicht geladen; stattdessen
  werden Alternativtext und URL gezeigt.
- Jeder Prompt beginnt einen Zug, markiert mit **Sie**, darunter die Datei und Zeile, die der Editor
  mitgeschickt hat.
- Jeder Werkzeugaufruf des Agenten ist eine einzeilige Karte: ein Symbol für seine Art
  (Lesen, Suchen, Bearbeiten, Ausführen, Abrufen), sein Titel und sein Status, der sich ändert,
  während er läuft, und mit ✓ oder ✗ und der benötigten Zeit endet. Klicken Sie auf die Karte oder
  drücken Sie darauf Enter oder Leertaste, um sie zu öffnen: Sie listet die Dateien auf, die der Aufruf berührt hat,
  jede ein Link zur Datei an ihrer Zeile, und was der Aufruf zurückgegeben hat. Ein Aufruf, der
  fehlgeschlagen ist, öffnet sich von selbst. Ein Aufruf, der beim Ende des Zugs noch läuft, wird als
  gestoppt markiert.
- Was der Agent denkt, bevor er antwortet (Modelle, die ihr Reasoning senden,
  etwa der Reasoner von DeepSeek), ist eine geschlossene Zeile, *Denkt nach…*, während es kommt,
  und danach *Hat 4 s nachgedacht*. Öffnen Sie sie, um es zu lesen.
- Der Verlauf des Chats folgt dem neuesten Text, während er kommt. Nur wenn Sie selbst nach oben scrollen
  (Mausrad, Scrollleiste oder Page Up), hört das auf: Er bleibt dann
  dort, wo Sie lesen, und **Zum Neuesten**, das Zurückscrollen ans Ende oder
  das Senden eines Prompts folgt wieder dem Ende.
- Ein Aufruf, der Dateien ändert, zeigt die Änderung: Der Kopf seiner Karte sagt, wie viele
  Zeilen er hinzugefügt und entfernt hat, und beim Editora-Agenten die Fehler und
  Warnungen, die der Sprachserver danach in diesen Dateien meldet (*Keine Probleme*,
  *2 Fehler*). Öffnen Sie die Karte, um die ersten geänderten Zeilen jeder Datei zu sehen.
- Ein Zug, der Dateien geändert hat, endet mit einer Leiste: wie viele Dateien, die hinzugefügten
  und entfernten Zeilen, ein Link zu jeder Datei, **Prüfen** (die Dateien vor dem Zug
  gegen jetzt, in einem Diff-Tab) und **Rückgängig** (stellt sie nach Rückfrage wieder her).
- Über dem Prompt zeigen Chips, was mit ihm mitgeht. Der erste nennt die Datei und
  Zeile (oder die ausgewählten Zeilen), die der Editor als Kontext sendet; sein × hält den
  Kontext nur aus dem nächsten Prompt heraus. **@ Kontext hinzufügen** oder das Tippen von `@` öffnet
  eine Liste, um mehr anzuhängen: die Auswahl, die Probleme in der aktiven Datei oder in
  allen geöffneten Dateien, die Git-Änderungen gegenüber `HEAD` sowie Projektdateien und
  Symbole aus dem [Projektindex](/docs/code-navigation#go-to-symbol-in-project). Hoch und Runter bewegen sich in der Liste,
  Enter oder Tab hängt an, Esc schließt sie. Eine Datei oder ein Symbol wird als Link gesendet,
  den der Agent liest; die Auswahl, Probleme und Git-Änderungen werden als Text gesendet.
- **📎 Dateien anhängen** fügt dem Prompt Dateien von überall auf der Festplatte hinzu; Sie können
  Dateien auch auf das Panel ziehen oder sie (oder einen Screenshot) in den
  Prompt einfügen. Ein Bild erscheint als Vorschaubild über dem Prompt (klicken Sie darauf, um es ganz zu sehen, × entfernt es); jede andere Datei als Chip. Eine Textdatei geht als ihr Text mit dem Prompt
  (bis zu 256 KB); ein Bild (PNG, JPEG, GIF, WebP, bis zu 5 MB) geht als Bild
  an einen Agenten, der Bilder liest, etwa Claude Code. Eine Datei, die zu
  groß ist, kein Text ist, oder ein Bild für einen Agenten, der keine Bilder liest (die
  DeepSeek-Modelle des Editora-Agenten tun das nicht), wird nicht gesendet, und der Verlauf des Chats
  sagt das. Ein eingefügter Screenshot wird in einer privaten temporären Datei gespeichert, die gelöscht wird,
  wenn Editora beendet wird.
- Das Tippen von `/` am Anfang des Prompts listet Befehle auf: `/new`, `/model`,
  `/mode`, `/agent`, `/history`, `/review`, `/undo`, `/copy` und die Befehle,
  die der Agent anbietet (der eigene Befehl eines Agenten wird für Sie ausgeschrieben, damit Sie ihn senden).
- Hoch am Anfang des Prompts holt die Prompts zurück, die Sie in diesem Chat gesendet haben
  (auch die eines wieder geöffneten Chats); Runter an seinem Ende geht wieder vorwärts, zurück zu dem, was Sie
  gerade geschrieben haben.
- Stoppen Sie einen Zug (Esc, **Stopp** oder **Agent: Stopp**), und sein Prompt kommt zurück in
  das Eingabefeld, mit dem Angehängten, sodass Sie ihn ändern und erneut senden können.
  Er ersetzt nichts, was Sie bereits zu schreiben begonnen haben. Ein Prompt, der nicht
  gesendet werden konnte (dem Ordner wird nicht vertraut, oder der Agent ist aus), kommt auf
  dieselbe Weise zurück.
- Der Prompt folgt den Bearbeitungstasten Ihrer Tastenbelegung, wie andere Eingabefelder: mit der
  Tastenbelegung Emacs C-a, C-e, C-f, C-b, M-f, M-b, C-d, C-k, M-d, C-y und der Rest.
  C-n und C-p bewegen sich in der @- und /-Liste und gehen die gesendeten Prompts durch, wie Runter
  und Hoch; C-g schließt die Liste; C-y fügt Dateien oder ein Bild ein, wie es Ctrl+V tut.
- Ein Prompt, der gesendet wird, während ein Zug läuft, wartet als Chip **Als Nächstes:** und wird gesendet, wenn
  der Zug endet; sein × verwirft ihn. Senden Sie mehr, wartet jeder mit einem eigenen
  Chip: Sie gehen einer nach dem anderen, Zug für Zug, in der Reihenfolge, in der Sie sie gesendet haben.
- Backspace in einem leeren Prompt nimmt den zuletzt angehängten Chip weg. Tab erreicht
  jede Schaltfläche des Eingabebereichs (das × der Chips, **@ Kontext hinzufügen**, **📎 Dateien
  anhängen**) und im Verlauf des Chats das **Kopieren** einer Antwort sowie **Einfügen** und **Neuer Tab**
  eines Codeblocks, die erscheinen, solange die Tastatur auf ihnen ist.
- In einem schmalen Dock wandern das Modell und der Verbrauch der Sitzung in eine eigene Zeile
  unter den Schaltflächen.
- Die Kopfzeile zeigt den Titel der Sitzung (ihren ersten Prompt). Unter dem Prompt
  stehen der Modus, das Modell, was die Sitzung verbraucht und gekostet hat, und ein Balken, wie
  voll das Kontextfenster des Modells ist (bernsteinfarben über 70 %, rot über 90 %).
- Ein Codeblock in einer Antwort hat **Einfügen** (setzt den Code am Cursor des
  aktiven Editors ein, ersetzt die Auswahl, als eine rückgängig machbare Änderung) und **Neuer
  Tab** (öffnet ihn in einem neuen ungespeicherten Tab, hervorgehoben für seine Sprache) neben
  seiner Schaltfläche Kopieren.
- Während ein Zug läuft, sagt die Statusleiste, was der Agent tut (*Agent:
  Read Foo.java*); sie wird bernsteinfarben, während der Agent auf Ihre Antwort wartet.
  Klicken Sie darauf, um das Panel anzuzeigen.
- Der Agent lässt sich dort fragen, wo das Problem ist: **Mit KI-Agent beheben** an einer
  Zeile des Fensters Probleme, **Agent: Problem am Cursor beheben**
  (`agent.fixProblemAtCaret`) im Editor und **KI-Agent zu diesem
  Fehlschlag fragen** an einem fehlgeschlagenen Test in den Testergebnissen (es sendet den Fehlschlag und den
  Stacktrace). Das Panel öffnet sich, und der Prompt wird gesendet oder wartet auf den
  Zug, der gerade läuft. **Mit Agent beheben** eines Review-Kommentars wartet auf dieselbe Weise.
- Solange noch nichts darin ist, bietet das Panel Einstiege für die aktive Datei
  und das Projekt an (die Datei erklären, ihre Probleme beheben, Ihre nicht festgeschriebenen
  Änderungen prüfen). Hat der Editora-Agent keinen API-Schlüssel, bietet es stattdessen **Einrichten**
  an, das seine Einstellungsseite öffnet.
- Ein Zug, der fehlschlägt, endet mit dem Fehler und **Erneut versuchen**, das denselben
  Prompt und dieselben Anhänge erneut sendet.
- Zeigen Sie auf einen Prompt oder eine Antwort (oder springen Sie mit Tab dorthin), um die
  Zeile darunter zu zeigen: wann er oder sie gesendet wurde (zeigen Sie auf die Uhrzeit für das
  volle Datum), **Kopieren** und bei einem Prompt **Im Eingabefeld bearbeiten** (setzt seinen
  Text in das Eingabefeld, hinter das, was Sie geschrieben haben, um ihn zu ändern und erneut zu
  senden) oder bei einer Antwort **In neuem Tab öffnen** (ihr Markdown in einem neuen,
  ungespeicherten Tab). Eine heute gesendete Nachricht zeigt nur die Uhrzeit; eine ältere zeigt
  auch das Datum, und ein Chat, den sein Agent erneut abgespielt hat, zeigt keine Zeiten. Sie
  können auch mit rechts auf eine Antwort oder einen Prompt klicken und **Kopieren** wählen. Eine
  Antwort wird als Markdown kopiert. **Agent: Letzte Antwort kopieren**
  (`agent.copyLastAnswer`) kopiert die neueste Antwort per Tastatur.
- Der Verlauf des Chats ist begrenzt: Ein Eintrag fasst bis zu 200.000 Zeichen (ein längeres
  Werkzeugergebnis behält seinen Anfang und sagt, wie viel abgeschnitten wurde), und der ganze
  Verlauf bis zu 1.000.000 Zeichen oder 2.000 Einträge, wobei die ältesten
  zuerst gehen.

### Claude Code CLI

**Claude Code CLI (Ihr Claude-Abo)** steuert das offizielle Programm `claude`
direkt, ohne einen Adapter zu installieren. Chats verwenden das Claude-Abo, bei dem `claude`
angemeldet ist (Pro, Max oder ein Team- oder Enterprise-Platz), so wie Claude Code es
in einem Terminal tut.

- Installieren Sie Claude Code von [claude.com/claude-code](https://claude.com/claude-code)
  und melden Sie sich einmal in einem Terminal mit `claude auth login` an. Editora liest nie
  die Anmeldedaten von Claude Code; es startet `claude` und lässt es sich selbst anmelden.
- Damit ein Chat über Ihr Abo abgerechnet wird, startet Editora `claude` ohne jede
  `ANTHROPIC_`-Umgebungsvariable (einen API-Schlüssel, ein Token oder einen anderen Endpunkt,
  den Sie vielleicht für andere Werkzeuge gesetzt haben).
- Ein leerer Befehl findet `claude` im `PATH` und dort, wo seine Installer es ablegen
  (`~/.local/bin`, `~/.claude/local`, Homebrew, der globale Ordner von npm, unter
  Windows `claude.exe` oder das `claude.cmd` von npm), sodass auch ein Editora, das aus dem
  Dock oder dem Startmenü gestartet wurde, es findet. Setzen Sie den Befehl der Karte auf einen Pfad, um
  ein anderes zu verwenden; Wörter nach dem Programm werden ihm übergeben.
- Fehlt `claude` oder ist es nicht angemeldet, sagt der Chat das und was zu tun ist.
  Die Agenten-Zeile des [Doctor](/docs/doctor) findet `claude` auf dieselbe Weise und sagt,
  ob es angemeldet ist.
- Bilder, die Sie an eine Nachricht anhängen (PNG, JPEG, GIF oder WebP), werden als Bilder an Claude
  Code gesendet; eine andere Art von Bild wird über ihren Pfad genannt.
- Claude Code führt seine eigenen Werkzeuge aus (Dateien lesen und bearbeiten, Befehle ausführen,
  suchen) und die Werkzeuge von Editora als MCP-Server, wie oben. Solange es die Werkzeuge von
  Editora hat, bitten einige Zeilen, die seinem System-Prompt hinzugefügt werden, es, diese dort
  zu bevorzugen, wo sie mehr leisten als seine eigenen: Diagnosen nach einer Änderung,
  Definitionen und Verweise statt einer Textsuche, der letzte Testlauf, der Lokale Verlauf. Es
  kann trotzdem seine eigenen verwenden. **Einstellungen → KI-Agent → Den Agenten bitten, die
  Werkzeuge von Editora zu bevorzugen** schaltet das aus; andere Agenten werden nicht
  gefragt. Die Liste **Modus**
  ist die von Claude Code: **Fragen** fragt vor jeder Änderung und jedem Befehl, **Bearbeiten**
  ändert Dateien ohne Rückfrage, fragt aber vor Befehlen, **Plan** schaut nur;
  das Freigeben eines Plans wechselt zu Fragen. **Auto** ist der Auto-Modus von Claude Code
  Desktop: Claude Code trifft die Berechtigungsentscheidungen selbst und prüft jede
  Aktion auf Risiken. Wo Ihr Abo oder das gewählte Modell kein Auto hat, bleibt Claude
  Code in einem anderen Modus oder fällt auf einen zurück, und die Liste Modus zeigt den, in dem
  es läuft. Die Liste **Modell** ist die, die Claude Code Ihrem Abo anbietet.
- Jede Berechtigung, um die Claude Code bittet, ist die übliche Berechtigungskarte, mit dem
  Diff einer Änderung und ihrem Menü für die Geltung; nichts wird in Ihre Claude-Code-Einstellungen
  geschrieben. Wo die Karte kein solches Menü hat, behält **Für diesen Chat erlauben** die
  eigene Regel von Claude Code nur für diesen Chat, und die Schaltfläche nennt die Regeln,
  die sie behält (zum Beispiel **Für diesen Chat erlauben: Bash(git log:\*)**); nur Regeln,
  die ein Werkzeug erlauben, werden behalten, nie ein hinzugefügter Ordner oder ein Moduswechsel.
- Claude Code schreibt Dateien selbst statt über die Puffer von Editora. Bevor
  es eine Datei ändert, in jedem Modus, bewahrt Editora eine Kopie im
  [Lokalen Verlauf](/docs/local-history) auf und fügt die Datei den Änderungen des Zugs
  hinzu, sodass [Prüfen](#reviewing-what-an-agent-changed) und Zurücknehmen sie sehen. Die
  Änderung wird abgelehnt, wenn diese Kopie nicht angelegt werden kann, wenn der Puffer der Datei
  ungespeicherte Änderungen hat (speichern oder verwerfen Sie sie zuerst) oder wenn die Datei zur
  Konfiguration von Editora, zu Metadaten der Versionsverwaltung oder zum `.editora`-Ordner eines Projekts gehört.
  Ein Befehl, den Claude Code ausführt, kann Dateien trotzdem ohne Kopie ändern. Wenn
  Claude Code eine Datei geändert hat, die ohne ungespeicherte Änderungen geöffnet ist, zeigt ihr Tab
  sofort den neuen Text.
- **Stopp** unterbricht Claude Code; eines, das nicht innerhalb weniger Sekunden stoppt, wird
  beendet, und die nächste Nachricht nimmt den Chat wieder auf. Das Wiederöffnen eines Chats aus
  **Chats** setzt die eigene Sitzung von Claude Code fort und zeigt den Chat, wie er war.
  Editora bewahrt auf, was jeder Chat gezeigt hat (Ihre Prompts, mit genannten, aber nicht
  kopierten Anhängen, die Antworten und die Werkzeugkarten), in Ihrem Konfigurationsordner,
  nur für Sie lesbar; die neuesten 40 Chats werden behalten, und **Löschen…**
  entfernt die Kopie eines Chats.

### Editora-Agent

Der **Editora-Agent** ist der eigene Agent von Editora. Er läuft im Editor, ohne dass
etwas zu installieren ist, und spricht mit einem Modellanbieter, den Sie auf seiner Karte unter
**Einstellungen → KI-Agent** wählen, mit eigenem Schlüssel und Modell, getrennt von den KI-Aktionen.
Jeder Anbieter behält seinen eigenen Schlüssel, sodass ein Anbieterwechsel nie den Schlüssel eines
Anbieters an einen anderen sendet:

| Anbieter | Endpunkt | Schlüssel |
| --- | --- | --- |
| DeepSeek (der Standard) | `https://api.deepseek.com/chat/completions` | nötig |
| OpenRouter | `https://openrouter.ai/api/v1/chat/completions` | nötig |
| LM Studio / Bionic | `http://127.0.0.1:1234/v1/chat/completions` | optional |
| Eigener | jede OpenAI-kompatible Chat-Completions-URL; eine Server-URL oder eine `/v1`-Basis wird ergänzt | optional |

- Jeder Prompt trägt eine kurze Beschreibung dessen, was Sie gerade ansehen: die
  aktive Datei, die Cursorzeile und die Methode oder Klasse darum herum, die
  Auswahl, die geöffneten Dateien und wo ein angehaltener Debugger stehen geblieben ist. So funktioniert
  „Was macht das hier?“ ohne eingefügten Code. **Editor-Kontext in Prompts einschließen**
  schaltet auch das aus.
- **Er sieht sich im Projekt so um, wie Sie es im Editor täten:** die **Gliederung** einer Datei,
  den Quelltext eines Symbols (**read_symbol**), **Definition**,
  **Verweise** und **Hover** vom Sprachserver, **Workspace-Symbole**
  und für den Rest **read_file**, **search**, **list_files**,
  **Diagnosen** und **Git-Status**. Jeder Aufruf ist eine Zeile im Panel.
- **Er ändert Code** mit **edit_file** (genauer Text, einmal ersetzt, es sei denn, er
  verlangt jedes Vorkommen), **write_file** (eine neue Datei oder eine kurze
  ganz) und **rename_symbol** (das Umbenennen des Sprachservers, über Dateien hinweg;
  **Letztes Refactoring rückgängig** nimmt es zurück). Seine Änderungen folgen den obigen Regeln für
  jeden Agenten: Eine geöffnete Datei bekommt eine rückgängig machbare, ungespeicherte Änderung, eine Datei, die nicht
  geöffnet ist, wird nach einer Kopie im Lokalen Verlauf geschrieben, und nichts, was er nicht gelesen hat, wird
  überschrieben. Nach jeder Änderung bekommt er die **Fehler und Warnungen des
  Sprachservers** für die Datei, sodass er ohne Build behebt, was er kaputt gemacht hat.
- **Er handelt im Editor:** **show_file** holt eine Datei an einer Zeile nach vorn,
  um Ihnen zu zeigen, wovon er spricht; **list_commands** und **run_command**
  finden und führen die eigenen Befehle von Editora aus (Build, Ausführen, Test, Formatieren, ein Werkzeugfenster),
  wie Sie es aus der Palette täten; **open_project** öffnet einen Ordner als
  Projekt in einem eigenen Fenster und lässt diesen Chat, wo er ist. Das Ausführen eines
  Befehls oder das Öffnen eines Projekts fragt immer zuerst, in jedem Modus, mit **Für diesen
  Chat erlauben** für diesen Befehl; der Modus Plan bietet sie nicht an. Er führt nie
  Befehle aus, die den Chat beenden würden (Beenden, Neustart, Schließen oder Wechseln des
  Projekts), den KI-Agenten oder die KI-Schalter steuern oder eine Einstellung zu Plug-ins, Vertrauen
  oder Sicherheit ändern.
- **Er führt aus und testet:** **run_tests** führt den Test an einer Zeile, eine ganze Testklasse
  oder alle Tests des Projekts mit dem eigenen Test-Runner von Editora aus, sodass der
  Lauf im Fenster **Testergebnisse** erscheint, und bekommt jeden Fehlschlag mit seiner
  Meldung, seinem Stacktrace und seiner Stelle zurück; **test_results** liest den letzten Lauf, Ihren
  oder seinen eigenen. **run_shell** führt eine Befehlszeile (einen Build, ein Skript, `git`) im
  Projektordner aus und bekommt Exit-Code und Ausgabe zurück; lange Ausgabe behält Anfang
  und Ende. Beide fragen zuerst, in jedem Modus, und der Modus Plan bietet sie nicht
  an. **Für diese Sitzung erlauben** oder **In diesem Projekt immer erlauben** gilt bei einem
  Befehl nur für dasselbe Programm und denselben Unterbefehl (`git status` zu erlauben, erlaubt
  nicht `git push`). Ein Befehl, dessen zweites Wort kein einfacher Unterbefehl ist (ein Flag,
  wie in `git --no-pager log`, oder ein Pfad), einer, der eine Shell, einen Interpreter, einen
  anderen Befehl oder einen anderen Rechner ausführt bzw. anspricht (`bash`, `sh`,
  `python`, `node`, `env`, `xargs`, `sudo`, `ssh` und Ähnliche), einer, dessen
  Unterbefehl ausführt, was ihm folgt (`npm exec`, `uv run`, `docker run`), oder einrichtet,
  was später läuft (`git config`), und einer, der verkettet, über eine Pipe leitet oder umleitet,
  werden nur für genau diesen Text erlaubt, und nur für die Sitzung.
  Bevor einer davon läuft, werden die Dateien, die der Agent bearbeitet hat, gespeichert, sodass der Lauf seine
  Änderungen sieht. **Stopp** beendet einen laufenden Befehl (und was er gestartet hat) oder Testlauf.
  In einem SSH-, WSL- oder Container-Projekt läuft run_shell auf diesem Host,
  dieser Distribution oder diesem Container (wenn das Ausführen von Befehlen dort eingeschaltet und
  dafür erlaubt ist), und Stopp beendet den Befehl auch dort.
- **Er debuggt den fehlschlagenden Test:** **debug_test** führt einen Test (oder seine Klasse)
  unter dem Debugger von Editora mit den Haltepunkten aus, die er wählt, und bekommt zurück,
  wo der Test angehalten hat: den Aufrufstapel und die Variablen des angehaltenen Frames.
  Von dort aus **evaluate** (einen Ausdruck in diesem Frame auswerten), **debug_step**
  (fortsetzen, über, hinein, heraus), **debug_state** und **debug_stop**. Die
  Sitzung ist die des Fensters Debuggen selbst, sodass Sie zusehen oder sie übernehmen können, und
  die Haltepunkte, die er gesetzt hat, bleiben in der Randspalte. Das Starten eines Debug-Laufs und
  das Auswerten (das Code ausführen kann) fragen zuerst; **Für diesen Chat erlauben** bei einer
  Auswertung gilt nur für denselben Ausdruck. Der Modus Plan liest nur den Zustand.
  **breakpoints** listet, setzt und entfernt Ihre Haltepunkte, sodass er einen für Sie
  stehen lassen oder seine eigenen entfernen kann. In einer [ADE](/docs/ade#the-agent-debugs-a-test)-Sitzung
  ohne IDE-Fenster auf ihrem Ordner führt stattdessen der eigene Debugger des Ordners den
  Test aus.
- **Er kennt ein Spring-Boot-Projekt:** **spring_mappings** findet den Handler
  einer URL, **spring_beans** zeigt, wie die Beans verdrahtet sind (und eine Injektion, für die kein
  Bean antwortet), und **spring_live** liest die Mappings, Beans oder die
  Umgebung der laufenden App. Alle drei lesen nur; siehe
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live).
- **Er antwortet im Editor, nicht nur im Chat:** **add_review_comment**
  hinterlässt einen Kommentar an Zeilen, in der Randspalte und im Fenster Review-Kommentare, den Sie
  beantworten und als erledigt markieren wie jeden Review-Kommentar (er kann Threads auch auflisten, auf sie antworten und
  sie als erledigt markieren); **propose_edit** zeigt eine Änderung als Diff, den Sie annehmen
  oder ablehnen, und nichts ändert sich, solange Sie nicht annehmen; **show_on_map** führt Sie
  durch die Stellen auf der Projektkarte, um die es in seiner Antwort geht, eine Karte pro Station
  mit seiner Notiz daneben, weitergeschaltet mit der Leiste des Rundgangs (ein ungespeicherter, schreibgeschützter
  Rundgang: nichts wird ins Projekt geschrieben). Keines davon ändert eine Datei
  von selbst, daher behält der Modus Plan sie.
- **Modi**, in der Modusliste des Panels: **Bearbeiten** (der Standard) ändert Dateien,
  ohne zu fragen; **Fragen** fragt vor jeder Änderung, mit **Für diesen
  Chat erlauben**, um nicht mehr zu fragen; **Plan** schaut nur und beschreibt Änderungen.
- Sprachserver-Abfragen öffnen die Datei in einem **Hintergrund-Tab**, nie in Ihrem
  aktiven, und diese Tabs schließen sich, wenn der Zug endet (ein Tab, den Sie in der Zwischenzeit geändert oder
  zu dem Sie gewechselt haben, bleibt). Jeder Pfad bleibt im Projektordner,
  und Dateilesezugriffe sehen Ihren ungespeicherten Text.
- Ein Zug stoppt nach 40 Modellanfragen, wenn derselbe Werkzeugaufruf dreimal
  fehlschlägt oder wenn er genau denselben Aufruf fünfmal macht (ab dem dritten wird ihm
  gesagt, dass er diese Antwort schon hat), und sagt das; Ihre nächste Nachricht lässt ihn
  weitermachen.
- **Geheimnisse bleiben auf Ihrem Rechner.** Bevor irgendetwas an das Modell geht, werden jedes
  Werkzeugergebnis (eine gelesene Datei, die Ausgabe eines Befehls, Suchtreffer), der Editor-Kontext
  und angehängte Dateien durchsucht, und Geheimnisse darin werden durch
  `[REDACTED:<kind>]` ersetzt: bekannte Schlüssel und Tokens (Cloud, GitHub, GitLab, KI-Anbieter,
  Slack, Stripe, Google, JWTs), private Schlüssel (ganze Blöcke, und der
  Teil davon, den ein Zeilenbereich, die abgeschnittene Ausgabe eines langen Befehls oder ein Suchtreffer zeigt),
  Passwörter in
  URLs, Werte, die Namen wie `password`, `token` oder `api_key` in
  Konfigurations- und `.env`-Dateien zugewiesen sind (keine Platzhalter wie `${API_KEY}` oder
  `changeme`), die eigenen API-Schlüssel von Editora und die Werte Ihrer Umgebungsvariablen,
  deren Namen auf ein Geheimnis hinweisen. Der Agent erfährt, dass Werte verborgen wurden, und ein
  Schreibzugriff, der einen Platzhalter zurück in eine Datei schreiben würde, wird abgelehnt, sodass ein echtes
  Geheimnis nie damit überschrieben wird. Was Sie selbst tippen, wird so gesendet, wie Sie es
  getippt haben. Die Werkzeugzeilen im Panel zeigen, was das Modell gesehen hat.
- **Er übersteht einen schlechten Moment beim Anbieter.** Ein Ratenlimit, ein überlasteter
  oder fehlerhafter Server oder eine abgebrochene Verbindung wird bis zu drei weitere
  Male erneut versucht, mit Wartezeiten von 1, 2, dann 4 Sekunden (oder dem, was der Anbieter verlangt, höchstens
  30), angezeigt als Gedanke; nie, sobald ein Teil der Antwort gezeigt wurde. Wenn
  der Chat nicht mehr in das Kontextfenster des Modells passt, wird er verdichtet (siehe
  unten) und der Schritt erneut gesendet; füllt ein einzelner langer Zug es allein, werden auch die
  älteren Werkzeugergebnisse dieses Zugs verworfen (die letzten paar bleiben ganz). Ein Zug,
  der fehlschlägt, nachdem seine Werkzeuge gelaufen sind, bleibt im Chat, mit einem Hinweis auf den Fehler,
  sodass der nächste Prompt weiß, was er geändert hat. Eine am Längenlimit des Modells abgeschnittene Antwort
  wird dort fortgesetzt, wo sie aufgehört hat (höchstens zweimal), und eine, die nur gedacht und
  nichts gesagt hat, wird einmal um ihre Antwort gebeten.
- `AGENTS.md` und `CLAUDE.md` des Projekts werden dem Modell als
  Anweisungen des Projekts gegeben.
- Die Kopfzeile des Panels zeigt, was der Chat bisher verbraucht und gekostet hat, zum Beispiel
  *$0.0031 · 12k / 128k tokens*. Die Kosten verwenden die eigene Angabe des Anbieters, wenn
  er eine liefert (OpenRouter), sonst seinen Listenpreis; ein Modell ohne bekannten Preis
  zeigt nur Tokens.
- **Kostengrenze pro Chat** (Standard $0.50; 0 für keine): Sobald ein Chat sie ausgegeben hat,
  stoppt der Agent und sagt das, statt den nächsten Prompt zu senden. Beginnen Sie einen neuen
  Chat oder erhöhen Sie die Grenze.
- Die Modellliste in der Kopfzeile des Panels wechselt das Modell für den Rest des
  Chats. Eine in den Einstellungen geänderte Einstellung gilt ab dem nächsten Chat.
- **Chats bleiben zwischen Programmstarts erhalten.** Öffnen Sie einen aus der Verlaufsliste wieder (**Agent:
  Sitzung fortsetzen** oder `/history`), und seine Prompts, Antworten und Werkzeugzeilen kommen
  zurück, und das Modell hat wieder den ganzen Chat. Nichts wird erneut ausgeführt: Ein Werkzeugaufruf,
  der abgeschnitten wurde (Editora wurde beendet oder ist abgestürzt, während er lief), erscheint als fehlgeschlagen,
  und der Agent erfährt, dass er gewirkt haben kann oder auch nicht. Die neuesten 40
  Chats werden behalten, im Ordner `agent-chats` des
  [Konfigurationsordners](/docs/configuration#config-directory), nur für Sie lesbar (unter macOS und Linux gehören
  der Ordner und jede Datei vom Moment ihrer Entstehung an nur Ihnen). Ein Chat,
  den Sie löschen, bleibt gelöscht, auch wenn sein Zug noch lief.
- **Lange Chats werden verdichtet.** Hat eine Anfrage drei Viertel des
  Kontextfensters des Modells verbraucht, werden die Inhalte alter Werkzeugergebnisse verworfen (der Agent
  liest erneut, was er braucht), und wenn das nicht reicht, fasst der Agent
  die ältesten Züge zusammen und macht von der Zusammenfassung aus weiter. Die letzten beiden Züge bleiben immer
  ganz. **/compact** tut das sofort.
- Der Schlüssel wird wie die Schlüssel der KI-Aktionen aufbewahrt, unter
  [Wo API-Schlüssel aufbewahrt werden](#where-api-keys-are-kept), und wird über
  einfaches `http` an alles außer diesem Rechner verweigert.

### Chats

Die Spalte **Chats** links im Panel des KI-Agenten listet die Chats dieses Projekts auf,
die neuesten zuerst, jeweils damit, wann er zuletzt verwendet wurde und welcher Agent ihn geführt hat; der
geöffnete ist markiert. Klicken Sie auf einen (oder wählen Sie ihn aus und drücken Enter), um ihn wieder zu öffnen, mit
seinem Verlauf, wenn der Agent ihn wiedergibt (der Editora-Agent tut das). Tippen Sie in
**Chats durchsuchen**, um nach Wörtern in den Titeln zu filtern. Klicken Sie mit rechts auf einen Chat (oder drücken Sie
F2 oder Entf), um ihn **umzubenennen** oder zu **löschen**; das Löschen eines Chats des Editora-Agenten
löscht auch seine gespeicherte Kopie, sodass er sich nicht wieder öffnen lässt. **Alle Chats…** unter einer
leeren Liste öffnet die Auswahl über die Chats aller Projekte (**Agent: Sitzung
fortsetzen**).

Die Spalte erscheint von selbst, wenn das Panel breit ist, wie im
[Agent-Layout](#agent-layout); die Uhr-Schaltfläche in der Kopfzeile des Panels (oder
**Agent: Chatliste ein-/ausblenden**) zeigt oder verbirgt sie, und diese Wahl bleibt dann bestehen.
Die neuesten 40 Chats werden behalten. Die Sitzungs-Seitenleiste des [ADE](/docs/ade)-Fensters
ist dieselbe Liste: Ein Chat, der in einem der beiden hinzugefügt, umbenannt oder gelöscht wird,
erscheint so in beiden.

**Agent: Nächster Chat** und **Agent: Vorheriger Chat** (`Ctrl+Shift+]` und
`Ctrl+Shift+[`, `Cmd` auf einem Mac; `Ctrl+Alt+Shift+]` und `[` in der Tastenbelegung Sublime
unter Linux und Windows, wo die kürzeren Tasten einklappen) öffnen den Chat darunter oder darüber
in der Liste, ob die Spalte angezeigt wird oder nicht. Ein Worktree-Chat holt sein Fenster
nach vorn, und der nächste Schritt geht von dort aus weiter.

### Chats in eigenen Worktrees

**Agent: Neuer Chat im Worktree…** (auch **Neuer Chat im Worktree…** in der Spalte
Chats) beginnt einen Chat, der getrennt von Ihren Dateien arbeitet: Er fragt, was der Agent
tun soll, legt dafür einen Git-Worktree neben dem Repository an
(`<repo>-agent-<task>`, auf einem neuen Branch `agent/<task>` ausgehend von dem Branch, auf dem Sie
sind; ist von einem früheren Chat noch ein Branch dieses Namens übrig, wird der nächste freie Name
genommen, `agent/<task>-2` und so weiter), öffnet ihn in einem eigenen Fenster im [Agent-Layout](#agent-layout) und
sendet die Aufgabe dort als ersten Prompt. Starten Sie so viele, wie Sie möchten; jeder läuft
für sich, während Sie weiterarbeiten, und keiner berührt die Dateien der anderen oder
Ihre. Ein Projekt, dem Sie vertrauen, nimmt seine Worktrees in dieses Vertrauen mit.

**Agent: An Worktree übergeben…** tut dasselbe für einen bereits laufenden Chat,
wenn er sich als größer herausstellt als gedacht. Es legt den Worktree ausgehend von dem
Branch an, auf dem Sie sind, benannt nach dem Titel des Chats, verschiebt Ihre nicht festgeschriebenen Änderungen
dorthin (auch neue Dateien; sie verlassen diesen Ordner), und derselbe Chat geht im
Fenster des Worktrees weiter, mit seinem ganzen Verlauf. Dieses Fenster beginnt einen neuen Chat. Es
funktioniert für Chats des Editora-Agenten, zwischen Zügen, wenn jede geöffnete Datei gespeichert ist.

Die Spalte Chats des Hauptfensters listet diese Chats ebenfalls auf, jeden mit seinem Branch und
damit, ob sein Agent **arbeitet** oder **wartet auf Sie** (eine Frage, die er gestellt hat).
Ein Klick auf einen holt sein Fenster nach vorn (oder öffnet es und öffnet den Chat wieder). Das
Menü eines Worktree-Chats ergänzt:

- **In \<branch\> zusammenführen**: committet alles, was der Chat in seinem Worktree geändert hat
  (mit dem Titel des Chats als Nachricht, wobei Ihre Commit-Hooks laufen), und führt
  seinen Branch nach Rückfrage in den Branch zusammen, auf dem Sie sind, wie es **Git: In aktuellen Branch mergen…** tut.
  Nicht, solange sein Agent noch arbeitet, und nicht, solange Dateien im Fenster
  seines Worktrees ungespeichert sind (der Commit nimmt, was auf der Festplatte steht): Speichern Sie sie
  zuerst.
- **Worktree entfernen…**: schließt sein Fenster (mit Rückfrage zu ungespeicherter Arbeit) und
  entfernt den Worktree, nach Rückfrage, wie es **Git: Worktrees verwalten…** tut. Der Branch
  bleibt.

Wenn der Agent eines Fensters, das Sie gerade nicht verwenden, Sie etwas fragt oder seinen
Zug beendet, zeigt Editora eine Desktop-Benachrichtigung mit dem Ordner des Fensters, sodass
Sie Chats laufen lassen und zurückkommen können, wenn einer Sie braucht. Schalten Sie das aus mit
**Einstellungen → KI → Benachrichtigen, wenn ein Chat in einem anderen Fenster mich braucht**.

### Agent-Layout

**Ansicht: Agent-Layout** (unter KI → Chats, `Ctrl+Shift+H`, `Cmd+Shift+H` auf einem Mac)
gibt dem Chat des KI-Agenten das ganze Fenster, wenn Sie eine Aufgabe delegieren, statt
sie selbst zu programmieren. Nichts startet neu: dasselbe Fenster, dieselben Puffer, Sprachserver
und derselbe Chat. Die Symbolleiste und die Leisten der Werkzeugfenster verschwinden; die Menüleiste,
die Tabs und die Statusleiste bleiben, und die Statusleiste beginnt mit der eigenen
Zeile des Chats: seinem Modus, wie voll sein Kontext ist und was er verbraucht hat.

Der Chat ist eine zentrierte Spalte: oben sein Titel, das Gespräch und der
Prompt mit Modus und Modell darunter. Schritte, die nur schauen (eine Datei lesen,
eine Suche), klappen sich zu einer unauffälligen Zeile zusammen, die Sie öffnen können. Eine Änderung des Agenten
erscheint geöffnet, mit ihren ersten geänderten Zeilen und **Diff neben dem Chat öffnen**; sie
schließt sich wieder, wenn Ihr nächster Prompt beginnt. **Agent: Jeden Schritt zeigen** öffnet
jede unauffällige Zeile, jede Werkzeugausgabe und jeden Gedanken des Chats, wenn Sie genau sehen
möchten, was der Agent getan hat; führen Sie es erneut aus, um alles wieder so zu stellen, wie es war.

Neben der Chatliste öffnen die Links unter **Arbeitsbereich** die Fenster Projekt, Commit, Terminal,
Testergebnisse, Probleme und Debuggen neben dem Chat, jedes mit dem, was es
gerade enthält (die geänderten Dateien, den letzten Testlauf, die Probleme). Wenn der Agent
Ihnen eine Datei zeigt oder Sie eine aus einer Werkzeugzeile oder über **Prüfen** öffnen, kommt der Editor
neben den Chat; das Layout bleibt an. **Agent: Zum Chat**
(`Ctrl+Shift+J`), die Schaltfläche oben im Chat oder ein Klick auf die Chatzeile der
Statusleiste schließt, was neben dem Chat ist, und gibt ihm wieder das Fenster.
Führen Sie **Ansicht: Agent-Layout** erneut aus, um das Layout zu verlassen. Jedes Fenster merkt es sich
mit seinem Projekt; Zen-Modus und Expertenmodus beenden es, und es beendet sie.

`Ctrl+Shift+N` oder `Ctrl+Shift+U` (`Ctrl+Alt+J` in der Tastenbelegung IntelliJ IDEA)
beginnt einen neuen Chat, und `Ctrl+Shift+.` zeigt oder verbirgt die Chatliste
(`⇧⌘U` und `⇧⌘.` auf einem Mac). Aus einem Terminal öffnet `editora --agent .` ein Projekt
auf diese Weise, und `--prompt "…"` und `--resume` senden einen ersten Prompt oder öffnen den
letzten Chat des Projekts wieder (siehe [Kommandozeile](/docs/cli#flags)).

### Code zum Prompt hinzufügen

Drei Befehle setzen Code in den Prompt, den Sie gerade schreiben, ohne ihn zu senden, sodass
Sie Ihre Frage darunter schreiben können:

- **Agent: Auswahl zum Prompt hinzufügen**: die ausgewählten Zeilen oder die Zeile des Cursors,
  mit dem Pfad der Datei und den Zeilennummern.
- **Review-Thread zum Agent-Prompt hinzufügen**: den [Review-Thread](/docs/code-review)
  am Cursor, seine Kommentare und seine Zeilen, wie sie jetzt sind.
- **Diff: Änderung zum Agent-Prompt hinzufügen**: die Änderung am Cursor eines Diffs (bewegen Sie ihn
  mit der nächsten und vorherigen Änderung des Diffs), als Unified-Hunk.

Jeder öffnet das Panel des KI-Agenten und fügt einen Block nach dem ein, was Sie bereits
geschrieben haben. Damit der Agent einen Thread stattdessen sofort behebt, verwenden Sie **Review-Thread
mit Agent beheben**.

### Prüfen, was ein Agent geändert hat

Jeder Zug des KI-Agenten (ein Prompt und seine Antwort) bewahrt die Dateien, die er geschrieben hat, so auf, wie sie
vor seinem ersten Schreibzugriff waren. Änderungen eines [MCP](/docs/mcp)-Clients werden auf dieselbe
Weise aufbewahrt; sie haben keine Züge, daher zählen sie als ein Zug, bis zwei Minuten
ohne Änderung vergehen. Auch Claude Code in einem Terminal wird verfolgt, wenn sein Editora-Plug-in
installiert ist: Bevor es eine Datei schreibt, meldet der Hook des Plug-ins das Editora,
das die Datei so aufbewahrt, wie sie war, und jeder Zug von Claude Code wird hier zu einem Zug. Hat ein Zug Dateien geändert, sagt die Statusleiste, wie viele, und
ein Zug des KI-Agenten endet mit einer Leiste, deren **Prüfen** und **Rückgängig** für diesen Zug tun, was die beiden
Befehle unten tun. Sobald Editora diesen Zug nicht mehr aufbewahrt (es
behält die letzten 20, bei sehr großen Dateien weniger), sagen die Schaltflächen seiner Leiste das.

- **Im Editor** hat jede von einem Agenten geänderte Zeile, die Sie nicht geprüft haben,
  eine bernsteinfarbene Markierung in der Randspalte, neben dem Git-Balken (ein Keil, wo er
  Zeilen entfernt hat), und in der Minimap. Die Markierungen vergleichen die Datei mit dem Text,
  den Sie zuletzt geprüft haben, sodass sie stimmen, während Sie tippen. Klicken Sie auf eine Markierung oder verwenden Sie
  **Agent: Änderung ansehen** (`agent.peekChange`) für eine Karte, die zeigt, was die
  Änderung ersetzt hat, mit **Behalten** (die Markierung verschwindet, der Text bleibt) und **Rückgängig**
  (die alten Zeilen kommen als eine Änderung zurück, die Bearbeiten → Rückgängig zurücknimmt).
  **Agent: Nächste Änderung** und **Agent: Vorherige Änderung** wechseln zwischen ihnen;
  **Agent: Änderung behalten**, **Agent: Änderung rückgängig machen**, **Agent: Alle Änderungen in der
  Datei behalten** und **Agent: Alle Änderungen in der Datei rückgängig machen** wirken am Cursor oder auf die
  ganze Datei. Ihre eigenen Änderungen innerhalb einer Agentenänderung zählen als Teil davon, bis
  Sie sie behalten. Direkt nach dem Tippen gedrückt, bevor die Markierungen nachgezogen haben, tun Behalten
  und Rückgängig nichts und bitten Sie, es gleich noch einmal zu versuchen; in einer eingeengten
  Datei bittet Rückgängig bei einer Änderung, die über den Bereich hinausreicht, Sie, ihn zuerst
  zu erweitern. Für eine Datei, die der Agent angelegt hat, zeigt „Alle rückgängig machen“ die Datei im
  Projektbaum, um sie dort zu löschen. Die Markierungen bleiben, bis Sie die
  Änderungen behalten oder Editora schließen, und reichen über die letzten 20 Züge zurück.
- Außerhalb des Editors hat eine Datei mit zu prüfenden Agentenänderungen einen bernsteinfarbenen Punkt auf
  ihrem Tab und eine bernsteinfarbene Markierung im Projektbaum, geöffnet oder nicht, und die Statusleiste
  zählt die Dateien (*2 Dateien mit Agentenänderungen zu prüfen*). Klicken Sie auf die
  Zahl oder verwenden Sie **Agent: Nächste Änderung prüfen** (`agent.reviewNext`), um zur
  nächsten Änderung zu gehen: in der aktiven Datei oder zur ersten der nächsten Datei. Die
  Zusammenfassungsleiste eines Zugs hat **Alle behalten**, das jede Änderung des Zugs behält,
  und **Alle speichern**, das die geöffneten Dateien speichert, die der Zug ungespeichert gelassen hat (eine Datei,
  die ein Agent geschrieben hat, während sie geschlossen war, ist schon auf der Festplatte). Sie können den
  Editora-Agenten auch bitten zu speichern: Sein Werkzeug **save_file** speichert die Dateien, die Sie nennen, als
  Änderung (der Modus Fragen fragt zuerst, der Modus Plan speichert nicht).
- **Agent: Änderungen prüfen** öffnet den letzten Zug, der Dateien geändert hat, als einen
  Review-Tab: jede Datei vor dem Zug gegen die Datei jetzt. Die rechte Seite
  ist Ihre Datei, sodass Sie eine einzelne Änderung von links zurücknehmen können, wie in jedem
  Diff Ihrer Datei.
- **Zug zurücknehmen** über diesem Review (oder **Agent: Zug zurücknehmen**) stellt nach Rückfrage jede
  Datei, die der Zug geändert hat, so wieder her, wie sie vor dem Zug war. Jede Datei
  bekommt eine rückgängig machbare Änderung, und nichts wird gespeichert. Eine Datei, die der Zug angelegt hat, wird
  Ihnen zum Löschen überlassen. Die Statusleiste zählt die wiederhergestellten Dateien, nicht eine,
  die schreibgeschützt, schon wie vorher oder gelöscht ist. Das Zurücknehmen eines älteren Zugs
  nimmt auch zurück, was spätere Züge in denselben Dateien geändert haben; die Frage
  nennt diese Züge.
- **Agent: Änderungen seit der letzten Prüfung prüfen** zeigt nur, was Agenten geändert haben,
  nachdem Sie zuletzt eines dieser Reviews geöffnet haben. Jede Datei wird so gezeigt, wie Sie sie
  damals gesehen haben, gegen die Datei jetzt. Eine Datei, die Sie nie geprüft haben, wird ab dem Stand vor
  dem ersten Schreibzugriff des Agenten gezeigt, und eine Datei ohne Neues seitdem wird weggelassen. Jedes
  Review von Agentenänderungen, das Sie öffnen, zählt so, als hätten Sie seine Dateien gesehen.
- **Der Bereichsumschalter** sitzt oben in diesen Reviews: **Letzter Zug**, **Seit
  Prüfung**, **Nicht festgeschrieben** und **Branch**. Wählen Sie einen, und sein Review öffnet sich
  anstelle des aktuellen, sodass das Review neben dem Chat dem folgt, was Sie
  sehen möchten. **Nicht festgeschrieben** ist jede Änderung seit dem letzten Commit, neue Dateien
  eingeschlossen. **Branch** ist, was dieser Branch geändert hat, seit er vom Standardbranch
  abgezweigt ist (dem von origin, sonst main, master, trunk oder develop), nicht festgeschriebene Änderungen
  eingeschlossen, wie es sein Pull Request zeigen würde. **Agent: Nicht festgeschriebene
  Änderungen prüfen** und **Agent: Änderungen des Branches prüfen** öffnen diese beiden aus der
  Befehlspalette.

Die letzten 20 Züge werden aufbewahrt, solange das Fenster offen ist, zusammen höchstens
etwa 64 MB Dateitext; darüber hinaus gehen die ältesten Züge zuerst, und ein Zug, der
verschwunden ist, lässt sich nicht mehr prüfen oder zurücknehmen. Ein Schreibzugriff, der dem Agenten verweigert wurde
oder fehlgeschlagen ist, gehört nicht zu seinem Zug. Werden mehrere Züge aufbewahrt, fragen beide
Befehle zuerst, welcher Zug, der neueste oben.

Bevor ein Zug zum ersten Mal eine geöffnete Datei ändert, bewahrt der [Dateiverlauf](/docs/local-history)
die Datei so auf, wie sie war, beschriftet mit dem Zug (zum Beispiel *Vor Zug 3 · Claude Code*),
sodass der Zug auch nach dem Schließen des Fensters einen Wiederherstellungspunkt hat. Eine
Datei, die geschrieben wurde, während sie nicht geöffnet war, bekommt bereits einen Eintrag *Vor Änderung durch KI-Agent*.

Befehle: `tool.agent` (das Werkzeugfenster), `agent.addSelection`, `agent.copyLastAnswer`, `agent.reviewNext`, `agent.peekChange`, `agent.keepChange`, `agent.undoChange`, `agent.nextChange`, `agent.previousChange`, `agent.keepFile`, `agent.undoFile`, `agent.fixProblemAtCaret`, `agent.permission.allow`, `agent.permission.allowAlways`, `agent.permission.reject`, `agent.reviewChanges`, `agent.reviewSinceLastReview`, `agent.reviewUncommitted`, `agent.reviewBranch`, `agent.revertTurn`, `agent.newSession`,
`agent.resumeSession`, `agent.selectClient`, `agent.selectMode`,
`agent.selectModel`, `agent.stop`. KI steht hinter einem Hauptschalter **KI aktivieren**
(standardmäßig aus) unter **Einstellungen → KI**.

![Der Tab MCP agent: changes (2 files): eine Schaltfläche Zug zurücknehmen, die beiden geänderten Dateien mit je einem Kontrollkästchen und 0 von 2 angesehen, und ein Diff nebeneinander der ersten Datei, links vor dem Agenten und rechts das Arbeitsverzeichnis](/screenshots/docs/agent-review-changes.png "Alles, was ein Agent in einem Zug geändert hat, Datei für Datei.")

## Anbieter

Wählen Sie in den Einstellungen einen Anbieter:

- **Anthropic-API**: Der API-Schlüssel kommt aus der Umgebungsvariable `ANTHROPIC_API_KEY`
  oder aus einer Überschreibung in den Einstellungen; die Modelle sind konfigurierbar.
- **Lokal (OpenAI-kompatibel)**: Richten Sie jede KI-Funktion auf **LM Studio**,
  **Ollama** oder einen beliebigen OpenAI-kompatiblen Server aus. Er hat einen eigenen Endpunkt, ein eigenes Aktionsmodell
  und Inline-Modell sowie einen optionalen Schlüssel für einen Server, der einen verlangt.
- **LM Studio / Bionic**: ein separater lokaler Anbieter mit eigenem Endpunkt,
  Aktionsmodell, Inline-Modell und optionalem Token. Er kann auch das Modell
  für die ACP-Agent-Vorgabe **OpenCode** liefern, ohne Konfigurationsdateien von OpenCode zu schreiben.
  Für die Vorgabe installieren Sie die OpenCode CLI, wählen auf der Seite KI-Aktionen **LM Studio / Bionic**
  und tragen dessen Modell ein (die Vorgabe braucht eines; die KI-Aktionen
  selbst müssen nicht aktiviert sein). Ein geändertes Modell, ein geänderter Endpunkt oder ein geändertes Token gilt
  ab der nächsten Agenten-Sitzung.
- **Editora-Agent**: Die KI-Aktionen verwenden Anbieter, Endpunkt, Modell und Schlüssel des
  [Editora-Agenten](#editora-agent), sodass ein DeepSeek- oder OpenRouter-Schlüssel
  beides bedient. Die Felder auf der Seite KI-Aktionen zeigen diese Werte, können sie aber nicht
  ändern; ändern Sie sie auf der Karte des Editora-Agenten. Die Inline-Vervollständigung verwendet dasselbe
  Modell.
- **Codex**: Verwenden Sie den selbst installierten Adapter `codex-acp` und eine vorhandene Codex-Anmeldung
  für jede KI-Aktion. Installieren Sie beides mit
  `npm install -g @agentclientprotocol/codex-acp @openai/codex` und melden Sie sich dann
  mit `codex login` an. Das einfache `codex` startet ein Terminalprogramm und kann hier nicht verwendet
  werden. Diese Aktionen verwenden
  separate reine Textsitzungen und lassen Ihren Agenten-Chat unberührt. Codex hat ein
  eigenes Feld **Modell** (leer verwendet den Standard von Codex). Die Inline-Vervollständigung ist
  mit diesem Anbieter nicht verfügbar, und er braucht weder API-Schlüssel noch Endpunkt.
- **Claude Code CLI**: Jede KI-Aktion läuft über das offizielle Programm `claude`,
  angemeldet mit `claude auth login`, verwendet also Ihr Claude-Abo Pro, Max,
  Team oder Enterprise statt eines API-Schlüssels. Es ist dasselbe Programm, das der
  Client **Claude Code CLI** des KI-Agenten verwendet: Legen Sie seinen Pfad einmal fest, unter
  **Einstellungen → KI-Agent → Claude Code CLI** (leer findet `claude` in Ihrem
  `PATH` oder in `~/.local/bin`). Jede Aktion startet `claude` einmal, in einem leeren
  temporären Ordner, mit allen seinen Werkzeugen und MCP-Servern ausgeschaltet: Es
  antwortet nur, und Editora übernimmt den Text. Es läuft im abgesicherten Modus von Claude Code,
  sodass Ihre eigene Einrichtung außen vor bleibt: Keine `CLAUDE.md`-Datei und kein Auto-Memory
  gehen mit dem Prompt mit, und Ihre Hooks, installierten Plug-ins und deren Skills,
  eigenen Befehle, Agenten und Ausgabestile werden nicht geladen. Ihre Anmeldung und
  das Modell funktionieren wie gewohnt; Einstellungen, die Ihre Organisation verwaltet (Richtlinieneinstellungen),
  gelten weiterhin. Ein `claude`, das zu alt für den abgesicherten Modus ist (`claude --help` listet
  `--safe-mode` auf), lädt Ihre Einrichtung, wie es das in einem Terminal täte. Abbrechen oder eine
  Zeitüberschreitung beendet `claude` und jedes Programm, das es gestartet hat. **Modell** ist optional (`haiku`,
  `sonnet`, `opus` oder eine vollständige Modell-ID; leer verwendet den Standard der CLI). **Verbindung
  testen** prüft, ohne etwas auszugeben, dass `claude` gefunden wird und angemeldet ist,
  und dass das Modell leer ist, einer der Aliase der CLI oder ein vollständiger
  Modellname: Ein falsch geschriebener Alias wie `sonet` erscheint rot statt als grüne
  Plakette, deren Aktionen dann alle fehlschlagen würden. Ist Codex oder die Claude Code CLI
  ausgewählt, zeigt die Seite KI-Aktionen den eigenen Hinweis dieses Anbieters unter
  **Anbieter** und blendet die Zeilen für Endpunkt, API-Schlüssel und Inline-Modell aus, und
  **Endpunkt festlegen**, **API-Schlüssel festlegen…** und **Vervollständigungsmodell festlegen** im Menü KI sind
  ausgegraut. Die Inline-Vervollständigung ist mit diesem Anbieter nicht verfügbar, und er braucht
  weder API-Schlüssel noch Endpunkt.

Wenn die KI-Aktionen aktiviert und verbunden sind, hat das Rechtsklickmenü des Editors ein
Untermenü **KI-Aktionen** mit jeder Aktion, die auf der Auswahl oder am
Cursor funktioniert (Erklären, Prüfen, Korrigieren, Fehler erklären, Namen vorschlagen, Umschreiben und die anderen
Bearbeitungen). Erzeugte Puffer `explanation.md`, `review.md` und `error.md` zeigen den
Anbieter und das Antwortmodell, wenn der Server es meldet. Eine Anfrage, die fehlschlägt
oder endet, bevor Text kam, schließt den leeren Ergebnis-Tab, den sie geöffnet hat (Erklären,
Prüfen, Fehler erklären, die Führung durchs Review und Tests generieren); die Statusleiste
sagt, warum.

Jeder Anbieter hat seinen **eigenen** gespeicherten Schlüssel, Endpunkt und eigene Modelle: Die Felder der
Einstellungen zeigen nur die des ausgewählten Anbieters, sodass ein Anbieterwechsel nie den
Schlüssel eines Anbieters an den Server eines anderen sendet. Der Rückgriff auf `ANTHROPIC_API_KEY` gilt nur für den Anbieter
Anthropic. Und Editora hängt keinen Schlüssel an einen einfachen `http://`-Endpunkt auf einem anderen
Rechner an, sondern lehnt ab, bevor es sich verbindet, und bittet Sie, `https` oder eine Loopback-Adresse
zu verwenden, sodass Ihr Schlüssel das Netzwerk nie im Klartext durchquert. Einfaches http auf
`127.0.0.1` (der übliche Weg für lokale Inferenz) ist davon nicht betroffen.

### Wo API-Schlüssel aufbewahrt werden

Ein in den Einstellungen eingegebener Schlüssel wird für jeden Anbieter im **Schlüsselbund des
Systems** aufbewahrt: im macOS-Schlüsselbund, in der Windows-Anmeldeinformationsverwaltung oder im Secret
Service unter Linux (GNOME Keyring oder KWallet, über libsecret). Ein Schlüssel, der in
`settings.json` gefunden wird, während ein Schlüsselbund verfügbar ist, wandert beim Start in den Schlüsselbund;
er verlässt die Datei erst, nachdem der Schlüsselbund ihn gespeichert und denselben
Text zurückgegeben hat. Der Hinweis unter **API-Schlüssel** auf der Seite KI-Aktionen
sagt, wo die Schlüssel liegen.

Wo kein Schlüsselbund antwortet (libsecret ist nicht installiert oder kein Secret Service
läuft, wie auf einem Rechner ohne Bildschirm oder in einer SSH-Sitzung), werden Schlüssel in einer
eigenen verschlüsselten Datei gespeichert, `keys/secrets.enc` in Ihrem
[Konfigurationsordner](/docs/configuration) (`~/.editora/keys/secrets.enc`), nie in
`settings.json`. Sie ist mit AES-256-GCM verschlüsselt, unter einem zufälligen Schlüssel, den Editora
daneben erzeugt, `keys/secrets.key`; wo das Dateisystem Berechtigungen kennt,
sind der Ordner und beide Dateien nur für Sie lesbar. Der Hinweis sagt das. Dasselbe
geschieht, wenn der Schlüsselbund, der Ihre Schlüssel enthält, bei einem Start nicht antwortet (ein
in dieser Sitzung eingegebener Schlüssel kommt in die Datei und wandert in den Schlüsselbund, sobald er
wieder antwortet), und wenn der Schlüsselbund einen Schlüssel verweigert.

Ein Schlüssel, den eine ältere Version von Editora in `settings.json` oder in einer Sicherung
davon hinterlassen hat, wird beim nächsten Start in den Schlüsselbund oder die verschlüsselte Datei verschoben und
in der Datei geleert. Lässt sich `secrets.enc` nicht entschlüsseln, sagt der Hinweis das, und
Editora liest sie so, als enthielte sie keine Schlüssel; das Speichern eines Schlüssels verschiebt die alte Datei dann
zur Seite, statt sie zu überschreiben. Die Datei schützt Schlüssel vor jedem, der Ihre
Einstellungen kopiert, nicht vor jemandem, der Ihren ganzen Konfigurationsordner so lesen kann wie Sie. Auf einem
gemeinsam genutzten Rechner ohne Schlüsselbund können Sie das Anthropic-Feld leer lassen und
stattdessen `ANTHROPIC_API_KEY` in Ihrer Umgebung setzen.

KI-API-Schlüssel werden nie exportiert, und die [Einstellungssynchronisierung](/docs/settings-sync) überträgt
sie nie, wo auch immer sie aufbewahrt werden. **Auf Standard zurücksetzen** behält Ihre Schlüssel; siehe
[Exportieren und zurücksetzen](/docs/configuration#export-and-reset).

## Was Ihren Rechner verlässt

Die KI-Aktionen senden Folgendes an den Anbieter, den Sie ausgewählt haben: die API von Anthropic,
den Endpunkt, den Sie für einen lokalen oder LM-Studio-Anbieter konfiguriert haben, oder den
Adapter `codex-acp`, der für Codex auf Ihrem Rechner läuft, oder das Programm `claude`
auf Ihrem Rechner (und von dort Anthropic) für die Claude Code CLI. Die externen
Clients des KI-Agenten, darunter die Claude Code CLI, senden, was Sie und ihre eigenen Werkzeuge ihnen geben,
an ihren eigenen Dienst.

- **Commit-Nachricht generieren** sendet den gestagten Diff (`git diff --cached`).
- **Erklären** sendet den ausgewählten Text und den Namen der Sprache der Datei.
- **Umschreiben** sendet den ausgewählten Text, den Namen der Sprache und Ihre Anweisung.
- **Korrigieren**, **Vereinfachen**, **Typen hinzufügen**, **Umwandeln**, **Dokumentation hinzufügen**, **Tests
  generieren** und **Prüfen** senden den ausgewählten Text und den Namen der Sprache. Korrigieren sendet außerdem
  die Meldungen des Sprachservers für diese Zeilen, und Tests generieren den
  Namen der Datei.
- **Fehler erklären** sendet die Meldung des Problems und bis zu 12 Zeilen auf jeder
  Seite davon, oder den ausgewählten Text, wenn kein Problem unter dem Cursor ist.
- **Namen vorschlagen** sendet den Namen unter dem Cursor und bis zu 25 Zeilen auf jeder
  Seite davon.
- **Regex aus Beschreibung** und **Shell-Befehl aus Beschreibung** senden, was
  Sie getippt haben (und beim Befehl die übliche Shell Ihrer Plattform).
- **Pull-Request-Beschreibung schreiben** sendet die Commit-Betreffzeilen des Branches und
  seinen festgeschriebenen Diff gegen den Basis-Branch (`git diff base...HEAD`).
- **Mit KI erklären** auf einer Karte der [Projektkarte](/docs/project-map-code#explain-with-ai)
  sendet den Code, den die Karte zeigt; **Ordner mit KI erklären** sendet die
  Auflistung des Ordners (bis zu 200 Namen, verborgene ausgenommen) und die ersten 16 KB
  seiner Text-README (`README`, `README.md`, `.txt`, `.rst`, `.adoc`…; eine
  Binärdatei, die wie eine heißt, wird nicht gesendet).
- **Führung durchs Review mit KI-Aktionen** sendet den Diff jeder geprüften Datei, insgesamt bis zu
  80.000 Zeichen.
- Ein gestagter Diff oder eine an Erklären gesendete Auswahl, die länger als 120.000 Zeichen ist,
  wird bei dieser Länge abgeschnitten. Umschreiben sendet eine Auswahl über dieser Länge
  gar nicht.
- **Geheimnisse werden verborgen** vor den Aktionen, die nur lesen: Commit-Nachricht,
  Pull-Request-Beschreibung, Erklären, Prüfen, Fehler erklären, die Führung durchs Review
  und das Erklären der Projektkarte. Bevor sie gesendet werden, werden Schlüssel, Tokens,
  Passwörter in URLs, Werte, die Namen wie `password` oder `api_key` zugewiesen sind,
  der API-Schlüssel des ausgewählten Anbieters und die Werte Ihrer Umgebungsvariablen mit Geheimnis-Namen
  zu `[REDACTED:<kind>]`, wie beim
  [Editora-Agenten](#editora-agent). Die Aktionen, die Ihren Text ersetzen (Umschreiben,
  Korrigieren, Vereinfachen und die anderen), und Tests generieren senden die Auswahl so, wie sie ist,
  da ihre Antwort zurückgeschrieben wird.
- **Inline-Vervollständigung** sendet den Namen der Sprache und den Text um den Cursor herum,
  bis zu 4.000 Zeichen davor und 1.000 danach, einmal pro Tipppause. Sie
  fragt nur, wenn der Cursor am Ende einer Zeile steht.

Der **KI-Agent** bekommt Ihren Prompt. Mit eingeschaltetem **Editor-Kontext in Prompts einschließen**
(der Standard; `view.toggleAgentContext`) wird jedem Prompt außerdem
der Pfad der aktiven Datei, die Cursorzeile und die ersten 200 Zeichen einer etwaigen
Auswahl vorangestellt. Alles andere, was der Agent liest, fordert er selbst an, innerhalb der Grenzen,
die unter [KI-Agent](#ai-agent) aufgeführt sind.

Der **Editora-Agent** sendet sein Gespräch an den Anbieter auf seiner Karte: Ihre
Prompts, seine Antworten, `AGENTS.md` und `CLAUDE.md` des Projekts, mit jedem
Prompt die obige Beschreibung des Editors (Pfade, die Cursorzeile und das Symbol, bis zu
4.000 Zeichen Auswahl und den Frame des angehaltenen Debuggers) sowie das Ergebnis
jedes Werkzeugs, das er aufruft: die Teile der Projektdateien, Gliederungen, Suchtreffer,
Diagnosen und den Git-Status, nach denen er gefragt hat, jeweils bis zu 20.000 Zeichen.

Der Text einer geöffneten [verschlüsselten Datei](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file)
wird nie gesendet: Die KI-Aktionen lehnen ihn ab, und der Editor-Kontext des Agenten lässt seine
Auswahl weg.

## Verwandte Themen

Für ein Fenster, das um Agent-Sitzungen statt um Dateien herum gebaut ist, mit einem Worktree,
einem Diff und einem Terminal pro Chat, siehe die [ADE](/docs/ade).

Wenn ein externer Agent Editora steuern soll (statt dass Editora ein
Modell aufruft), siehe den [MCP-Server](/docs/mcp).
