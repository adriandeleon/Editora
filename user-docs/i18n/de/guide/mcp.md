---
title: MCP-Server
description: "Einen LLM-Agenten über einen eingebetteten Model-Context-Protocol-Server den Zustand des Editors beobachten und Befehle ausführen lassen."
source: e6aa0442acfb
---

Editora kann einen kleinen [Model Context Protocol](https://modelcontextprotocol.io)-Server
im Editor betreiben, sodass ein LLM-Agent (zum Beispiel Claude Code) sehen kann, woran
Sie arbeiten, und über die eigenen Befehle von Editora handeln kann. Er ist **standardmäßig aus**
und durch einen Dialog mit Sicherheitshinweis geschützt; aktivieren Sie ihn unter **Einstellungen → MCP-Server**.

Sitzungen in der [ADE](/docs/ade) bekommen die Werkzeuge von Editora ohne diese Einstellung. Ist sie
aus, läuft der Server für sie trotzdem, aber nur sie können ihn aufrufen: Der Agent jeder Sitzung
hat einen eigenen Schlüssel, und seine Aufrufe bleiben in seinem eigenen Ordner. MCP-Clients, die Sie
selbst verbinden, werden abgewiesen, bis Sie die Einstellung einschalten. **Einstellungen → KI-Agent →
Dem Agenten die Werkzeuge von Editora geben** schaltet die Werkzeuge der Sitzungen aus.

## Was er bereitstellt

Ein **nur über Loopback erreichbarer** HTTP/JSON-RPC-Server mit **Bearer-Token-Authentifizierung** stellt
diese Werkzeuge bereit, in vier Gruppen:

| Gruppe | Werkzeuge |
| --- | --- |
| **Lesen** | `list_open_files`, `list_tabs`, `read_buffer`, `get_selection`, `get_diagnostics`, `document_symbols`, `lsp_definition`, `lsp_references`, `lsp_hover`, `workspace_symbols`, `local_history`, `test_results`, `debug_state`, `spring_beans`, `spring_mappings`, `spring_live`, `git_status`, `todo_scan`, `find_in_files`, `list_commands` |
| **Schreiben** | `edit_buffer` (rückgängig machbare Ersetzungen), `propose_edit` (dieselbe Änderung, Ihnen zuerst zum Annehmen oder Ablehnen gezeigt), `save_buffer` |
| **Aktionen** | `open_file`, `execute_command`, [`debug_test`, `debug_step`, `evaluate`, `debug_stop`, `breakpoints`](#debugging) |
| **Review** | `list_review_comments`, `add_review_comment`, `reply_to_review_comment`, `resolve_review_comment` |

Ein Chat, den die ADE ausführt, bekommt außerdem `start_session`, `send_to_session` und
`list_sessions`, um seine [Nebensitzungen](/docs/ade#side-sessions) zu starten und zu erreichen,
und `terminal_read`, das den [Bereich Terminal](/docs/ade#terminal) seines Ordners liest: die
Namen der Tabs und die letzten Zeilen (höchstens 400) des aktiven oder eines benannten Tabs, mit
verborgenen Geheimnissen. Es liest nur; kein Werkzeug tippt in Ihr Terminal. Sie sind über ein
Token in der Umgebung des MCP-Relays dieses Chats an ihn gebunden, sodass MCP-Clients, die Sie
selbst verbinden, sie nie sehen.

So kann ein Agent den Live-Zustand beobachten, **rückgängig machbare Änderungen** vornehmen und den Editor
über dieselbe Befehlsregistrierung steuern, die die Palette verwendet. Er läuft auf dem eingebauten
HTTP-Server des JDK, es gibt also keine neue Abhängigkeit.

Jedes Werkzeug sagt, ob es nur liest (`readOnlyHint`), und die, die etwas
ändern, sagen, ob die Änderung verloren gehen kann (`destructiveHint`): `save_buffer`
schreibt eine Datei und `execute_command` kann alles ausführen, während `edit_buffer`
rückgängig machbar ist und im Puffer bleibt. Ein Agent kann daran entscheiden, was er Sie
fragt, bevor er ein Werkzeug aufruft.

### Ressourcen

Neben Werkzeugen bietet der Server **Ressourcen**, die ein Agent auflisten, lesen
und beobachten kann:

| Ressource | Was sie liest |
| --- | --- |
| `file:///…` | Den Live-Text jeder im Fenster geöffneten Datei, einschließlich ungespeicherter Änderungen |
| `editora://diagnostics` | Die Diagnosen der Sprachserver für jede geöffnete Datei, nach Pfad (JSON) |
| `editora://reviews` | Die offenen [Review-Threads](/docs/code-review) des Repositorys des Fensters (JSON) |
| `editora://git/status` | Den Git-Status des Fensters: Branch, Upstream, voraus/zurück, geänderte Dateien (JSON) |

Nur geöffnete Dateien sind Ressourcen: Eine Datei, die in Editora nicht geöffnet ist, lässt sich auf diesem
Weg nicht lesen. Ein Agent, der Ressourcen beobachtet, erfährt, wenn Sie eine Datei öffnen oder schließen
und wenn sich eine beobachtete Datei, die Diagnosen oder der Git-Status ändern. Editora sieht
einmal pro Sekunde nach, und nur, solange ein Agent zuhört.

### Protokollversionen

Der Server spricht die aktuelle MCP-Revision, **2026-07-28**, und die früheren
von **2024-11-05** bis **2025-11-25**. Ein Agent mit einer älteren Revision beginnt
mit `initialize` und bekommt die Revision, nach der er gefragt hat; einer mit der aktuellen
Revision fragt mit `server/discover`. Claude Code findet die richtige von selbst.

### Bearbeiten und Speichern

`edit_buffer` ersetzt `old_text` durch `new_text` in einem geöffneten Puffer, über den
Rückgängig-Verlauf des Editors. Nichts wird auf die Festplatte geschrieben, bis `save_buffer` aufgerufen wird.

- `old_text` muss der genaue zu ersetzende Text sein und genau einmal im
  Puffer vorkommen, es sei denn, `replace_all` ist `true`.
- Um den gesamten Text des Puffers zu ersetzen, übergibt der Agent
  `replace_whole_buffer: true` und kein `old_text`. Eine Änderung mit fehlendem oder leerem
  `old_text` wird abgelehnt, nie auf den ganzen Puffer ausgeweitet. Ein Ersetzen des ganzen Puffers
  wird außerdem abgelehnt, wenn sich der Puffer geändert hat, seit der Agent ihn zuletzt
  mit `read_buffer` gelesen hat; er liest den Puffer erneut und versucht es noch einmal.

### Vorgeschlagene Änderungen

`propose_edit` nimmt die Argumente von `edit_buffer` und eine optionale `reason` und
zeigt Ihnen die Änderung, bevor sie übernommen wird: einen Tab **Vorschlag** mit einem Diff des
Puffers jetzt und danach, der Begründung des Agenten, **Ablehnen** und **Annehmen**. Der Agent
wartet bis zu 4 Minuten auf Ihre Antwort.

- **Annehmen** übernimmt die Änderung als einen rückgängig machbaren Schritt. Nichts wird gespeichert.
- **Bearbeiten** zeigt den vorgeschlagenen Text in einem Editor statt des Diffs, sodass Sie ihn
  zuerst ändern können (**Diff anzeigen** geht zurück; der Diff zeigt weiter den Vorschlag des Agenten,
  und ein Hinweis sagt, dass Ihr Text der ist, den Annehmen übernimmt). Der Agent erfährt
  `accepted_with_changes`, mit dem Text, wie Sie ihn angenommen haben.
- **Ablehnen** schickt dem Agenten, was Sie gegebenenfalls in das Feld daneben getippt haben,
  damit er etwas anderes versuchen kann. Auch das Schließen des Tabs lehnt ab.
- Kommt in 4 Minuten keine Antwort, schließt sich der Tab, und nichts ändert sich; der Agent
  erfährt, dass die Zeit abgelaufen ist. Ein Vorschlag über die IDE-Verbindung von Claude Code wartet bis zu
  30 Minuten, da Claude Code auf seiner Seite so lange wartet, wie seine Abfrage
  offen ist; Bearbeiten funktioniert dort auch, und Claude Code schreibt den Text, den Sie angenommen haben.
- Ein Agent, dessen MCP-Client **Tasks** unterstützt (MCP 2025-11-25 oder die
  Tasks-Erweiterung von 2026-07-28), bekommt sofort eine Antwort, einen Task, und fragt
  später nach Ihrer Entscheidung; ein solcher Vorschlag wartet bis zu 30 Minuten, da in der Zwischenzeit
  keine Anfrage offen gehalten wird. Bricht der Agent den Task ab, schließt sich der Tab,
  und nichts ändert sich. Ein Client ohne Tasks wartet wie oben, und
  das Abbrechen seines Aufrufs (`notifications/cancelled`) schließt den Tab genauso.
- Sobald Sie auf Annehmen geklickt haben, ist die Änderung übernommen, und der Agent erfährt das:
  Ein Abbruch, der danach eintrifft, wird abgelehnt.
- Das Schließen des Fensters lehnt seine offenen Vorschläge ab, und der Agent erfährt, dass das
  Fenster geschlossen wurde.
- Tippen Sie in der Datei, während der Vorschlag offen ist, übernimmt Annehmen nichts,
  und der Agent wird angewiesen, die Datei erneut zu lesen: Ihr Getipptes wird nie
  überschrieben.

Jede Änderung eines Agenten wird so vorgeschlagen, es sei denn, Sie schalten **Einstellungen → MCP-Server
→ Vor dem Übernehmen von Agenten-Änderungen fragen** aus (oder führen **MCP: vor dem Übernehmen von
Agenten-Änderungen fragen** aus der Palette aus): `edit_buffer` wartet ebenfalls auf Ihre Antwort,
und eine Ablehnung kommt beim Agenten als Fehler mit Ihrer Begründung an. Die Option
ist standardmäßig an, und das Update, das das eingeführt hat, hat sie auch für eine bestehende
Installation eingeschaltet; ausgeschaltet übernimmt `edit_buffer` sofort.

![Ein Tab Vorschlag: Shelf.java: Claude Code schlägt diese Änderung an Shelf.java vor, weil jede Zwischensumme auf Cent gerundet werden soll, ein Feld Warum nicht für eine Begründung, die mit Ablehnen zurückgeschickt wird, die Schaltflächen Bearbeiten, Ablehnen und Annehmen und ein Diff nebeneinander mit der einen geänderten Zeile](/screenshots/docs/mcp-proposed-edit.png "Die vorgeschlagene Änderung eines Agenten, die auf Annehmen oder Ablehnen wartet.")

### Befehle, die ein Agent ausführt

Bevor `execute_command` einen Befehl ausführt, fragt Editora: *„Git: Push“ für
Claude Code ausführen?*, mit der ID des Befehls. Ein Befehl kann Programme ausführen, Dateien ändern
und pushen, daher ist **Nicht ausführen** die Standardschaltfläche.

- **Ausführen** führt ihn dieses eine Mal aus; beim nächsten Befehl des Agenten wird erneut gefragt.
- **Immer erlauben** führt ihn aus und merkt sich diesen Befehl: Ein Agent führt ihn
  von da an ohne Rückfrage aus. **MCP: immer erlaubte Agenten-Befehle vergessen**
  fragt wieder bei allen.
- **Nicht ausführen**, das Schließen der Frage oder keine Antwort in 4 Minuten führt nichts aus,
  und der Agent bekommt einen Fehler, der das sagt.

Um Befehle von Agenten ohne Rückfrage auszuführen, schalten Sie **Einstellungen → MCP-Server → Vor dem
Ausführen von Agenten-Befehlen fragen** aus (oder führen **MCP: vor dem Ausführen von Agenten-Befehlen
fragen** aus).

`save_buffer` wartet auf das Schreiben. Sein Ergebnis ist `saved` nur, wenn die Datei
auf der Festplatte ist, und ein Fehler, wenn das Speichern abgelehnt wurde, fehlgeschlagen ist oder noch aussteht.
`execute_command` meldet nur, dass ein Befehl gelaufen ist, daher verwendet ein Agent, der wissen
muss, ob ein Speichern die Festplatte erreicht hat, `save_buffer` statt `file.save` auszuführen.

Bei `save_buffer` wird nie gefragt, auch nicht bei eingeschalteter Option **Vor dem Übernehmen von
Agenten-Änderungen fragen**. Diese Einstellung schützt Änderungen am Text eines Puffers; ein Speichern ändert keinen
Text, es schreibt, was der Puffer bereits enthält: Ihr Getipptes und die bereits
übernommenen Änderungen. Ein Agent kann also jeden geöffneten Puffer speichern, der eine Datei hat,
einschließlich Text, den Sie getippt und noch nicht gespeichert haben. Er kann keinen unbenannten
Puffer speichern (dafür braucht es „Speichern unter“ im Editor) und keine Datei, die er nicht schreiben darf (siehe
[Welche Dateien ein Agent erreichen kann](#which-files-an-agent-can-reach)). Es ist das
übliche Speichern des Editors, und der [Lokale Verlauf](/docs/local-history) zeichnet es,
wenn er an ist, so auf wie Ihres.

### Code-Intelligenz und Lokaler Verlauf

Diese Lese-Werkzeuge antworten so, wie es der Editor täte, für eine im Fenster geöffnete Datei:

- `lsp_definition`, `lsp_references` und `lsp_hover` nehmen eine 1-basierte `line` und
  `column` in einer geöffneten Datei (der aktiven, wenn `path` fehlt) und fragen
  deren Sprachserver. Eine Stelle in einer Bibliothek hat als Pfad einen URI wie `jdt://`.
- `workspace_symbols` findet die Symbole des Projekts anhand eines Teils ihres Namens,
  über den Sprachserver der aktiven Datei.
- `spring_beans`, `spring_mappings` und `spring_live` antworten aus dem
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live)-Sprachserver:
  die Beans des Projekts und wie sie verdrahtet sind, seine Request-Mappings
  und die Live-Daten der laufenden App.
- `local_history` listet die Versionen einer geöffneten Datei im Lokalen Verlauf auf, die neueste zuerst
  (Zeit, Grund, Label, Größe), oder gibt mit `revision` den Text einer Version zurück
  (0 ist die neueste).

Eine Datei, die kein Sprachserver bedient, eine Datei, die nicht geöffnet ist, und eine verschlüsselte
Datei werden mit dem Grund abgelehnt.

Zwei weitere lesen, was ein Fenster zeigt, ohne etwas auszuführen:

- `test_results` gibt den letzten Testlauf im Fenster Testergebnisse wieder: ob
  er noch läuft, seinen Exit-Code und seine Zählungen sowie jeden Test, der nicht bestanden hat,
  mit Meldung, Stacktrace (bis zu 4.000 Zeichen) sowie Datei und Zeile.
  `include_passed` listet auch die bestandenen Tests auf.
- `debug_state` gibt die fokussierte Debug-Sitzung wieder: ihren Zustand (`SUSPENDED`, solange sie
  angehalten ist), den Aufrufstapel, den ausgewählten Frame und die Variablen, so weit Sie
  sie im Fenster Debuggen aufgeklappt haben. Damit ein Agent in eine
  Variable hineinsehen kann, klappen Sie sie dort auf.

### Debuggen

Ein Agent kann auch selbst einen Test unter dem Debugger ausführen, mit denselben Werkzeugen
und Antworten wie der [Editora-Agent](/docs/ai):

- `debug_test` führt den Test in Zeile `line` der Datei unter `path` aus (oder seine ganze
  Klasse, mit `whole_class`), mit den `breakpoints`, die er nennt (absolute
  `path:line`-Paare, durch Kommas getrennt), und antwortet, wo er angehalten hat: mit dem
  Aufrufstapel und den Variablen des angehaltenen Frames. Er wartet bis zu `timeout`
  Sekunden (standardmäßig 180) auf einen Halt oder das Ende.
- `debug_step` bewegt das angehaltene Programm weiter (`continue`, `over`, `into`, `out`)
  und antwortet, wo es als Nächstes anhält; `evaluate` wertet einen Ausdruck im
  angehaltenen Frame aus; `debug_stop` beendet die Sitzung.
- `breakpoints` listet (`action: list`), setzt oder entfernt (`set`, `remove`,
  mit `at` als absolutem `path:line`) Zeilenhaltepunkte. Es sind Ihre eigenen
  Haltepunkte: Der Editor zeigt sie.

In einem Ordner, den ein IDE-Fenster geöffnet hat, gehört der Lauf diesem Fenster: Er erscheint in dessen
Fenster Debuggen. In einem Ordner, in dem nur eine [ADE](/docs/ade#the-agent-debugs-a-test)-Sitzung
arbeitet, führt ihn der eigene Debugger des Ordners aus, für Java- (Maven, Gradle),
Python- und Node-Tests. `debug_test`, `debug_step`, `evaluate` und `debug_stop`
sind als Werkzeuge markiert, die Code ausführen, daher fragt Ihr Agent Sie vor ihnen, wie
er es vor jedem solchen Werkzeug tut.

### Review-Kommentare

Ein Agent kann am [Code-Review](/docs/code-review) jeder Datei eines Git-Repositorys
teilnehmen, ohne dass Sie zuerst etwas öffnen müssen (siehe
[Welche Dateien ein Agent erreichen kann](#which-files-an-agent-can-reach)):

- `list_review_comments` listet die Threads auf (einer Datei, mit `path`; des
  Repositorys unter `root`, siehe unten), jeden
  mit seinen Zeilen, wo sie jetzt sind, seinem Zustand und seinen Kommentaren.
- `add_review_comment` beginnt einen Thread an Zeilen einer Datei, mit einem optionalen
  `suggestion` und für einen Befund mit einer `severity` (`blocker`, `important`,
  `minor`, `nit`) und einer `category`. Er erscheint im Editor nach diesen Zeilen,
  wie jeder Review-Kommentar, als der des Agenten markiert.
- `reply_to_review_comment` antwortet auf einen Thread.
- `resolve_review_comment` markiert einen offenen Thread als erledigt, mit einer Notiz, die sagt, was
  getan wurde; die Notiz bleibt erhalten und nennt den Agenten.

Ein Befund, den Sie an bestimmten Zeilen abgelehnt haben, wird dort nicht erneut hinzugefügt:
`add_review_comment` lehnt ihn ab und gibt dem Agenten Ihre Begründung.

Diese Werkzeuge ändern keine Datei: Sie schreiben nur die Review-Threads. Ein Kommentar kommt
nur an eine Datei, die der Agent öffnen darf (siehe unten), und die Datei wird in einem Fenster geöffnet,
bevor der Kommentar geschrieben wird, sodass Sie ihn sehen. Keiner erreicht GitHub.

### Prompts

Der Server bietet außerdem **Prompts**, die Claude Code als Slash-Befehle zeigt
(`/mcp__editora__<name>`). Jeder wird aus dem geschrieben, was das Fenster in diesem
Moment hat:

| Prompt | Worum er den Agenten bittet |
| --- | --- |
| `review_changes` | Die nicht festgeschriebenen Änderungen des Repositorys prüfen (die geänderten Dateien werden aufgeführt; der Agent liest den Diff mit `git`) und jeden Befund mit `add_review_comment` festhalten. Optional `focus`, z. B. `security`, und `root`: das zu prüfende Repository. |
| `fix_open_comments` | Tun, worum jeder offene Review-Kommentar bittet, und ihn mit einer Notiz als erledigt markieren, oder antworten, wenn er anderer Meinung ist. Optional `path`: die Kommentare einer Datei; `root`: die des Repositorys. |
| `explain_selection` | Den im Editor ausgewählten Code erklären, oder die Zeile des Cursors. |

### Welche Dateien ein Agent erreichen kann

Ein Werkzeug, das eine Datei nennt, handelt in dem Fenster, um das es geht: dem Fenster, das die
Datei zeigt, sonst dem Fenster, dessen Projektordner sie enthält. So erreicht ein Agent
die Dateien jedes Fensters, gleich welches Fenster den Server gestartet hat oder den Fokus hat, und
`list_open_files` listet die geöffneten Dateien jedes Fensters auf. Ein Werkzeug, das keine
Datei nennt, handelt in dem Fenster, zu dem der MCP-Server gehört (dem ersten, das ihn eingeschaltet
hat): `find_in_files` und `todo_scan` durchsuchen das Projekt dieses Fensters, zusammen
mit dem ungespeicherten Text seiner geöffneten Puffer, und `todo_scan` gibt für jede Markierung
Datei, Zeile und Spalte an. Der Agent einer ADE-Sitzung kann `todo_scan` `added_by_session`
übergeben, um nur die Kommentare TODO, FIXME, XXX, HACK und NOTE und die übersprungenen
Tests zu bekommen, die seine eigenen Änderungen hinzugefügt haben, so wie der Schritt **Liegen geblieben**
der Sitzung sie auflistet. Er kann auch `coverage_of_changes` aufrufen, um die Zeilen zu bekommen, die seine
Änderung hinzugefügt hat und von denen der Abdeckungsbericht des Ordners sagt, dass kein Test sie ausgeführt hat,
so wie der Bereich Ausführen sie unter [Ungetestete Änderungen](/docs/ade#untested-changes) auflistet, mit dem
Alter des Berichts und jeder seitdem geänderten Datei als veraltet markiert; ohne Bericht sagt
er, welcher Befehl einen schreiben würde. `get_selection` ist die Ausnahme: Es liest das Fenster, in dem Sie
zuletzt waren, wo Sie den Text ausgewählt haben.

Ein Agent, der in einem anderen Checkout oder Worktree arbeitet, nennt ihn mit **`root`**, dem
absoluten Pfad des Repositorys (oder eines Ordners darin): `git_status`,
`find_in_files`, `todo_scan`, `list_review_comments` und die Prompts `review_changes` und
`fix_open_comments` antworten dann für dieses Repository, aus dem Fenster,
dessen Projekt es enthält, gleich welches Fenster den Server gestartet hat. Hat kein Fenster
es, öffnet sich sein Repository als Projekt in einem eigenen Fenster, wie bei
`open_file` weiter unten. Ein `root`, das sich nicht erreichen lässt (etwa in keinem Git-Repository), wird
abgelehnt, nie mit dem Status eines anderen Repositorys beantwortet. Ohne `root` antworten diese
für das Fenster des Servers, wie bisher; die Ressourcen `git-status` und `reviews`
tun das immer.

Editora errät das Repository nicht aus dem, was der Agent zuletzt geöffnet hat: Ein
Server bedient jeden verbundenen Client, daher würden eine CLI-Sitzung, die einen Worktree prüft,
und eine Desktop-Sitzung in einem anderen sich gegenseitig die Antworten verstellen. Nichts aus einer [verschlüsselten Datei](/docs/encrypted-files)
erreicht einen Agenten: `read_buffer` lehnt sie ab, `find_in_files` und `todo_scan`
lassen sie aus, und `get_selection` gibt keinen in ihr ausgewählten Text zurück.

`open_file` wählt eine Datei dort aus, wo sie bereits geöffnet ist, oder öffnet sie in dem Fenster,
dessen **Projektordner** sie enthält. Hat kein Fenster sie, öffnet sich eine Datei eines **Git-Repositorys**
trotzdem, ohne einen Schritt Ihrerseits: Das Repository wird ein
Projekt in einem eigenen Fenster, wie es **Ordner öffnen…** machen würde, und das Fenster
kommt nach vorn, sodass Sie sehen, was der Agent geöffnet hat. `add_review_comment` tut dasselbe
für eine Datei, die kein Fenster hat, bevor es den Kommentar schreibt. Das Prüfen eines Branches,
der in einem anderen Worktree ausgecheckt ist, funktioniert einfach. Bei ausgeschalteten Projekten öffnet sich die Datei
stattdessen im Fenster des Servers.

Ein so geöffnetes Repository wird dadurch nicht vertrauenswürdig: Seine Sprachserver, Build- und
Ausführungskonfigurationen warten auf Ihr Vertrauen wie bei jedem Ordner, den Sie öffnen. `open_file`
lehnt eine Datei in **keinem Git-Repository und keinem geöffneten Projekt** ab (etwa eine Datei
in Ihrem Home-Ordner), eine Datei eines Repositorys, das Ihren Home-Ordner enthält (ein
Dotfiles-Repository), Metadaten der Versionsverwaltung wie `.git/` und den
[Konfigurationsordner](/docs/configuration) von Editora. Ein Link zählt dort, wohin er führt. Eine abgelehnte
Anfrage teilt dem Agenten mit, dass Sie die Datei selbst öffnen müssen.

Dateien, die Sie selbst öffnen, wo auch immer sie liegen, kann der Agent lesen und bearbeiten
wie jeden anderen geöffneten Puffer, mit einer Ausnahme: `edit_buffer` und
`save_buffer` lehnen einen Puffer ab, dessen Datei im
[Konfigurationsordner](/docs/configuration) von Editora liegt, in Metadaten der Versionsverwaltung wie
`.git/` oder im eigenen `.editora/`-Ordner eines Projekts. Einstellungen, Tastenbelegungen, Plug-ins
und Git-Hooks können den Editor oder Git Befehle ausführen lassen, und das
`.editora/` eines Projekts enthält seine Sprachserver-Befehle, geteilten Ausführungskonfigurationen und
Reviews, die Editora bei Ihrem nächsten Neustart oder Ausführen verwendet; daher wird nichts davon
im Auftrag eines Agenten geschrieben, auch nicht über einen Link darauf. Ein Agent kann sie trotzdem
lesen, und `propose_edit` lehnt sie ebenfalls ab. Der
[KI-Agent](/docs/ai#ai-agent) hat dieselbe Grenze.

### Plug-ins und Vertrauen

Plug-ins einzuschalten und zu installieren sind Ihre Entscheidungen, nie die eines Agenten,
und ebenso, einem Ordner zu vertrauen. `execute_command` lehnt jeden Befehl ab, dessen ID
Vertrauen erwähnt (etwa `workspace.trustFolder` und
`lsp.trustProjectSettings`), und lässt sie in `list_commands` weg.
`execute_command` lehnt **Ansicht: Plug-ins umschalten** (`view.togglePlugins`) und
jeden Befehl **Plug-ins:** ab: Durchsuchen und Installieren (`plugins.browse`,
`plugins.installFromDisk`), die Anforderung der signierten Registry
(`plugins.toggleRequireSignature`) und die Adresse der Registry
(`plugins.setRegistryUrl`). Sie fehlen in `list_commands`, und eine abgelehnte
Anfrage sagt dem Agenten, er solle Sie bitten, den Befehl auszuführen. Ein Plug-in wird nur über
Einstellungen → Plug-ins entfernt, und `edit_buffer` und `save_buffer` lehnen Dateien im
Plug-in-Ordner und `plugins.json` ab, die im Konfigurationsordner liegen.

`execute_command` lehnt außerdem die Befehle ab, die entscheiden, was ein Agent ohne
Rückfrage tun darf: die MCP-Freigabeschalter (`mcp.toggleEditApproval`,
`mcp.toggleCommandApproval`), das Ein- oder Ausschalten von MCP oder der Claude-Code-Verbindung,
das Übergeben der Werkzeuge von Editora an den KI-Agenten und die Sicherheitsnetze, auf die sich eine Änderung
verlässt: Nur-Lese-Modus, Lokaler Verlauf, Absturzwiederherstellung, Speichern als Administrator, entfernte
Ausführung und entfernte Bilder. Auch sie fehlen in `list_commands`.

Ein Agent kann weiterhin die Befehle ausführen, die ein aktiviertes Plug-in hinzufügt.

### Argumentprüfungen

Jedes Werkzeug prüft seine Argumente, bevor es irgendetwas tut:

- Ein Argument, das das Werkzeug nicht definiert, wird abgelehnt, mit den akzeptierten Namen in der
  Fehlermeldung, sodass ein falsch geschriebenes Argument nicht stillschweigend ignoriert werden kann.
- Ein `path` muss absolut sein. Ein leerer oder relativer Pfad wird abgelehnt. Werkzeuge, die
  einen optionalen `path` nehmen, verwenden den aktiven Puffer, wenn er fehlt.

## Aktivieren und Verbinden

1. Schalten Sie ihn unter **Einstellungen → MCP-Server** ein (oder führen Sie **Ansicht: MCP-Server umschalten**,
   `view.toggleMcp`, aus) und bestätigen Sie den Sicherheitshinweis.
2. Klicken Sie auf der Einstellungsseite auf **Verbindungsbefehl kopieren**, klicken Sie auf die Anzeige
   **MCP** in der Statusleiste oder führen Sie **MCP: Verbindungsbefehl kopieren** (`mcp.copyEndpoint`) aus.
   Das kopiert eine Zeile wie diese, mit dem Startprogramm Ihrer Installation:

   ```bash
   claude mcp add --scope user editora -- editora mcp
   ```

   Fügen Sie sie einmal in ein Terminal ein. Claude Code startet dann
   [`editora mcp`](/docs/cli#connecting-an-agent-over-mcp), das an den
   laufenden Editor weiterleitet und ihn nach einem Neustart oder einem neuen Token wiederfindet, sodass
   nichts erneut einzurichten ist. Mit `--scope user` funktioniert es in jedem Ordner, in dem Sie
   Claude Code ausführen.
3. Die Zeile **Server** der Seite zeigt **Läuft unter** und die Endpunkt-URL oder **Aus**.
   Der Endpunkt wird außerdem zur Erkennung in `mcp-endpoint.json` in Ihrem
   [Konfigurationsordner](/docs/configuration) geschrieben.

Startet Claude Code vor Editora oder ist der Server aus, sieht es die
Werkzeuge trotzdem, und jeder Aufruf antwortet, dass Editora mit eingeschaltetem MCP-Server gestartet werden
muss.

### Das Claude-Code-Plug-in

Statt `claude mcp add` können Sie das Claude-Code-Plug-in von Editora installieren. Es richtet
`editora mcp` für Sie ein und fügt zwei Skills hinzu: einen, um eine Änderung zu prüfen und die
Befunde als [Review-Kommentare](/docs/code-review) zu hinterlassen, und einen, um die Dateien zu bearbeiten, die Sie
geöffnet haben, ohne ungespeicherte Änderungen zu verlieren. Aus dem Wurzelverzeichnis eines Editora-Checkouts:

```bash
claude plugin marketplace add ./integrations/claude-code
claude plugin install editora@editora
```

Liegt `editora` nicht in Ihrem `PATH`, fügen Sie `--config editora_bin=` und das Startprogramm hinzu,
das **Verbindungsbefehl kopieren** zeigt. Die Skills geben vorab nur die Lese-Werkzeuge von Editora
frei: Claude Code fragt weiterhin vor einem, das etwas ändert.

Das Plug-in erreicht das Editora, das den üblichen Konfigurationsordner verwendet. Um eines zu erreichen, das
mit `--dev` gestartet wurde, starten Sie Claude Code mit gesetztem `EDITORA_DEV=1`; für eines, das
mit einem anderen Konfigurationsordner gestartet wurde, setzen Sie `EDITORA_CONFIG_DIR` auf diesen Ordner (wie Sie es
für Editora vielleicht schon tun). Der Server und die Hooks des Plug-ins reichen beide weiter.

Die Hooks des Plug-ins teilen Editora mit, wenn Claude Code gerade eine Datei ändern will und
wenn sein Zug endet, sodass **Agent: Änderungen prüfen** jeden Zug zeigt. Ein Zug, den Sie
unterbrechen, endet, wenn Sie den nächsten Prompt senden; ein fertig werdender Subagent beendet
den Zug nicht.

### Über HTTP verbinden

Für einen Agenten, der sich mit einer URL verbindet, statt ein Programm zu starten, kopiert **HTTP-Befehl
kopieren** (**MCP: HTTP-Befehl kopieren**, `mcp.copyHttpEndpoint`) einen
`claude mcp add --transport http`-Befehl mit Endpunkt-URL und Token. Dieser
Befehl gilt nur, bis der Server stoppt oder ein neues Token bekommt: Kopieren Sie ihn
nach einem Neustart erneut.

![Einstellungen auf der Seite MCP-Server: der Schalter MCP-Server aktivieren eingeschaltet und die Zeile Server mit Läuft unter einem http://127.0.0.1-Endpunkt und den Schaltflächen Verbindungsbefehl kopieren und Neues Token](/screenshots/docs/settings-mcp.png "Einstellungen → MCP-Server, während der Server läuft, mit der Schaltfläche, die den Verbindungsbefehl kopiert.")

## Claude Desktop

Claude Desktop kann dieselben Werkzeuge über die Erweiterung **Editora** in
[`integrations/claude-desktop`](https://github.com/adriandeleon/Editora/tree/master/integrations/claude-desktop) verwenden.
Öffnen Sie ihre `editora.mcpb` mit Claude Desktop, und wenn sie nach dem
**Editora command** fragt, behalten Sie `editora` oder geben Sie den vollständigen Pfad an, den **Verbindungsbefehl
kopieren** zeigt. Editora muss laufen, mit eingeschaltetem MCP-Server. Für
ein mit `--dev` gestartetes Editora schalten Sie die Einstellung **Development
instance** der Erweiterung ein; für eines, das mit einem anderen Konfigurationsordner gestartet wurde, geben Sie diesen
Ordner als ihren **Config folder** an.

## Die IDE-Verbindung von Claude Code (experimentell)

Claude Code kann sich auch mit einem Editor so verbinden, wie es seine Plug-ins für VS Code und JetBrains
tun. **Einstellungen → MCP-Server → Claude Code wie mit einer IDE verbinden lassen**
(oder **Claude Code: IDE-Verbindung umschalten**) schaltet das für jedes Fenster ein,
zusammen mit dem Schalter des MCP-Servers:

- Das Fenster schreibt eine Sperrdatei in `~/.claude/ide` (`$CLAUDE_CONFIG_DIR/ide`,
  wenn das gesetzt ist). Die Datei nennt den Projektordner des Fensters und enthält ein
  zufälliges Token, und nur Sie können sie lesen. Das Schließen des Fensters oder das Ausschalten der
  Einstellung entfernt die Datei.
- Führen Sie in Claude Code `/ide` aus und wählen Sie Editora. Ein `claude`, das in einem der
  Terminals von Editora gestartet wurde, verbindet sich von selbst mit dem Fenster dieses Terminals.
- Wenn Claude Code Sie um Erlaubnis für eine Änderung bittet, öffnet sich die Änderung in
  Editora als Diff-Tab **Vorschlag**. **Annehmen** lässt Claude Code die
  Änderung schreiben, und Ihre geöffnete Datei zeigt sie; **Ablehnen** weist sie zurück. Eine Datei, die Claude
  Code gerade anlegt, wird als neu angezeigt. Antworten Sie stattdessen in Claude Code, schließt sich der
  Tab. Im Auto-Modus fragt Claude Code nicht, also öffnet sich kein Diff.
- Was Sie auswählen, wird an Claude Code gesendet, während Sie es auswählen, sodass es weiß, was
  „das hier“ bedeutet. **Claude Code: Auswahl senden** sendet die ausgewählten Zeilen als
  @-Erwähnung. Claude Code kann außerdem nach den geöffneten Dateien, den Diagnosen (mit
  ihren Bereichen) und dem Ungespeichert-Zustand fragen, und es kann Dateien öffnen und speichern.

Anthropic dokumentiert diese Verbindung nicht. Editora folgt dem Verhalten der Plug-ins,
wie andere es beschrieben haben, daher kann ein Update von Claude Code sie kaputt machen.
Der MCP-Server und `editora mcp` bleiben der unterstützte Weg.

## Sicherheit

Der Server bindet sich nur an Loopback (nie an das Netzwerk), verlangt das Bearer-Token,
bleibt aus, bis Sie ihn aktivieren, und zeigt zuerst einen Sicherheitshinweis.
`open_file` öffnet nur Dateien geöffneter Projekte und Git-Repositorys, nie eine
der eigenen Dateien Ihres Home-Ordners, und die Schreib-Werkzeuge lehnen den Konfigurationsordner
und Metadaten der Versionsverwaltung ab (siehe
[Welche Dateien ein Agent erreichen kann](#which-files-an-agent-can-reach)). Trotzdem
kann `execute_command` fast jeden Befehl ausführen (nicht die zu Plug-ins oder Vertrauen;
siehe [Plug-ins und Vertrauen](#plugins-and-trust)), daher wird bei jedem zuerst gefragt,
es sei denn, Sie schalten das aus (siehe [Befehle, die ein Agent ausführt](#commands-an-agent-runs)),
und Änderungen von Agenten werden Ihnen zuerst gezeigt. Verbinden Sie nur Agenten, denen Sie vertrauen.
Kein MCP-Werkzeug kann den Text einer geöffneten
[verschlüsselten Datei](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file) lesen. Der einfache
UI-Modus schaltet ihn aus.

`mcp-endpoint.json` enthält die Endpunkt-URL **und das Bearer-Token**. Wo das
Dateisystem POSIX-Berechtigungen unterstützt (also nicht unter Windows), beschränkt Editora die
Datei auf Ihr Benutzerkonto. Es löscht die Datei, wenn der Server stoppt, und lässt
sie bei „Konfiguration exportieren“ weg. Das Token ist das Einzige, was ein anderes
Programm auf Ihrem Rechner davon abhält, den Editor zu steuern, daher kann sich jedes Programm, das
diese Datei lesen kann, verbinden. Port und Token sind bei jedem Start des Servers neu.
`editora mcp` liest sie für jede Nachricht aus der Datei, sodass ein Agent, der
mit dem Verbindungsbefehl eingerichtet wurde, weiter funktioniert; einer, der mit dem HTTP-Befehl eingerichtet wurde, braucht
ihn erneut. Der Verbindungsbefehl selbst enthält kein Token.

**Neues Token** unter Einstellungen → MCP-Server ersetzt das Token, während der Server weiter
auf demselben Port läuft, und schreibt `mcp-endpoint.json` neu. Jeder Agent, der
mit dem HTTP-Befehl eingerichtet wurde, wird von da an abgewiesen, und seine offenen Benachrichtigungs-Streams
werden geschlossen; geben Sie ihm den neuen Befehl. Agenten, die über `editora mcp` verbunden sind, übernehmen
das neue Token von selbst: Das alte Token funktioniert weiter, bis die Datei das
neue enthält.

`editora mcp` sendet das Token nur an eine einfache `http://`-Adresse auf der
Loopback-Schnittstelle dieses Rechners; eine Endpunkt-Datei, die eine andere nennt, ignoriert es.

Eine Anfrage, die von einer Webseite gesendet wird (eine, deren `Origin` nicht dieser Rechner ist), wird
abgelehnt, auch mit dem Token, sodass eine in Ihrem Browser geöffnete Website den
Editor nicht erreichen kann.

Befehle: `view.toggleMcp`, `mcp.copyEndpoint`, `mcp.copyHttpEndpoint`.
