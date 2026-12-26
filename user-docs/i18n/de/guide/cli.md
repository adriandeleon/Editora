---
title: Kommandozeile
description: "Kommandozeilen-Optionen zum Öffnen von Dateien, Projekten, Konfigurationsordnern und den Fokusmodi sowie zum Ausführen von .http-Dateien auf der Kommandozeile."
source: 073a67f7f622
---

Editora nimmt einige Kommandozeilen-Argumente entgegen. Bei den nativen Installationspaketen
akzeptiert sie das Startprogramm; aus dem Quellcode bauen Sie das JAR und übergeben sie diesem:
`java -jar target/Editora-*.jar <flags>`.

## Wo ist das Startprogramm?

Die Beispiele auf dieser Seite schreiben das Startprogramm als `editora`. Ob es diesen Befehl
gibt, hängt davon ab, wie Sie installiert haben:

| Paket | Startprogramm |
| --- | --- |
| **Linux `.deb`** | `editora` in Ihrem `PATH` (ein Link `/usr/bin/editora` auf `/opt/editora/bin/editora`) |
| **Linux `.tar.gz`** | `editora` in Ihrem `PATH` nach `./install.sh` (`~/.local/bin/editora`, oder `/usr/local/bin/editora` mit `sudo`); oder führen Sie `./Editora/bin/Editora` an Ort und Stelle aus |
| **Linux `.rpm`** | `/opt/editora/bin/editora`; es wird kein Befehl `editora` hinzugefügt, legen Sie also bei Bedarf selbst einen symbolischen Link an |
| **Linux `.AppImage`** | Die `.AppImage`-Datei selbst; Ihrem `PATH` wird nichts hinzugefügt |
| **macOS `.dmg`** | Das eigene Startprogramm der installierten Anwendung; Ihrem `PATH` wird kein Befehl `editora` hinzugefügt |
| **macOS Homebrew Cask** | Wie bei der `.dmg`: Die App landet in „Programme“, und Ihrem `PATH` wird kein Befehl `editora` hinzugefügt |
| **Windows `.msi`** | `editora` in Ihrem `PATH`: Das Installationsprogramm fügt ihm den Ordner von Editora hinzu (und entfernt ihn bei der Deinstallation). Für Ausgaben im Terminal verwenden Sie `editora-cli` (siehe unten) |
| **Fat-JAR** | `java -jar Editora-<version>-<platform>.jar` (braucht JDK 25) |

Unter Linux ist `bin/editora` ein kleines Skript, das die App (`bin/Editora`) mit
`MALLOC_ARENA_MAX=2` startet; das hält die C-Bibliothek davon ab, pro Thread Speicher
zu reservieren, und senkt den Speicherverbrauch von Editora; ein Wert, den Sie selbst setzen, bleibt
erhalten. Die Menüeinträge von `.deb` und Tarball, der Befehl `editora` und das AppImage starten alle
darüber; der Menüeintrag des `.rpm` startet `bin/Editora` direkt.

Wo es keinen Befehl `editora` gibt, setzen Sie in den Beispielen Ihr Startprogramm ein.

Unter Windows ist `Editora.exe` ein Fensterprogramm: Es öffnet Dateien aus jedem
Terminal, aber alles, was es ausgibt, geht verloren, und das Terminal wartet nicht darauf.
Daneben liegt ein Konsolen-Startprogramm, **`editora-cli.exe`**, für die Befehle, die etwas
ausgeben: `editora-cli --version`, `editora-cli --help` und
`editora-cli http api.http` schreiben ins Terminal und liefern ihren Exit-Status zurück.

## Optionen

| Option | Wirkung |
| --- | --- |
| `--version`, `-V`, `-v` | Version ausgeben und beenden (ohne Oberfläche) |
| `--help`, `-h` | Verwendung ausgeben und beenden (ohne Oberfläche) |
| `--config-dir <path>`, `--config-dir=<path>` | Diesen Konfigurationsordner verwenden (oder `EDITORA_CONFIG_DIR` setzen) |
| `--dev` | Eine isolierte Konfiguration in `~/.editora-dev/` verwenden |
| `--project <dir>`, `--project=<dir>` | Diesen Ordner als Projekt öffnen (wenn Projekte aktiviert sind). Ein Ordner allein, wie in `editora .`, bewirkt dasselbe |
| `--new-file[=name]` | Einen neuen unbenannten Puffer öffnen (optional mit Namen) |
| `--zen` | Im Zen-Modus starten (nur für die Sitzung) |
| `--expert` | Im Expertenmodus starten, einem leichteren Fokusmodus (nur für die Sitzung) |
| `--simple` | Im einfachen UI-Modus starten (nur für die Sitzung) |
| `--agent` | Den KI-Agenten in der [Agenten-Anordnung](/docs/ai#agent-layout) öffnen: Der Chat bekommt das Fenster, und Dateien, die er zeigt, öffnen sich daneben. Mit einem Ordner, wie in `editora --agent .`, ist es das Fenster dieses Projekts |
| `--prompt <text>`, `--prompt=<text>` | `<text>` an den KI-Agenten senden, sobald das Fenster offen ist, wie in `editora --agent . --prompt "Fix the failing tests"` (impliziert `--agent`) |
| `--resume` | Den letzten Chat des KI-Agenten im Projekt wieder öffnen (impliziert `--agent`); mit `--prompt` geht der Prompt an diesen Chat |
| `--ade` | Die ADE, das Fenster für Agent-Sitzungen (Alpha), statt der IDE öffnen; mit `--project <dir>` auf diesem Ordner. Damit genannte Dateien öffnen sich weiterhin in der IDE. Einstellungen → Arbeitsbereich → **Starten mit** wählt das Fenster, das ein einfacher Start öffnet |
| `--minimized` | Die ADE hinter ihrem [Symbol im Infobereich](/docs/ade#the-tray-icon) starten, oder minimiert, wenn das Symbol ausgeschaltet ist oder keines erscheint (schließt `--ade` ein). Damit läuft der [Start bei der Anmeldung](/docs/ade#starting-at-login) |
| `--disable-plugins` | Ohne geladenes Plug-in starten (nur für die Sitzung) |
| `--single-window[=project]` | Nur ein Fenster öffnen, nicht die ganze gespeicherte Gruppe (nur für die Sitzung) |
| `--no-session` | Nur die hier angegebenen Dateien öffnen; die gespeicherte Sitzung nicht wiederherstellen |
| `--new-instance` | Einen separaten Editor-Prozess starten, statt den Start an den bereits laufenden mit demselben Konfigurationsordner zu übergeben |
| `--diff-ui LEFT RIGHT` | Dateien oder Ordner in einem isolierten Vergleichsarbeitsbereich öffnen |
| `--wait`, `-w` | Erst zurückkehren, wenn die angegebenen Dateien geschlossen sind (siehe [Editora als Editor für Git](#editora-as-gits-editor)) |
| `-` | Die Standardeingabe in einen neuen Tab einlesen (siehe [Ausgaben an Editora weiterleiten](#piping-into-editora)) |
| `--report` | Einen geschwärzten Problembericht (Systemdetails und die letzten beiden Sitzungsprotokolle) in den aktuellen Ordner schreiben und ein GitHub-Issue dafür öffnen, ohne den Editor zu starten (siehe [Ein Problem melden](/docs/troubleshooting#reporting-a-problem)) |
| `--` | Jedes Argument danach ist eine Datei (siehe [Dateien öffnen](#opening-files)) |

Eine Option, die Editora nicht kennt, bricht den Start ab: `editora --config-dri /tmp/x`
gibt `Editora: unknown option: --config-dri` und einen Hinweis zur Hilfe aus und beendet sich
mit Status 2, bevor sich ein Fenster öffnet, statt mit Ihren echten Einstellungen zu starten.
Das gilt auch für eine Option mit einem Bindestrich. Die JVM-Optionen, die ein Startprogramm
unter den Argumenten lassen kann (`--add-exports`, `--add-opens`, `-p`), werden samt ihren Werten
übergangen.

`--single-window` öffnet genau ein Fenster, statt jedes Fenster wiederherzustellen, das beim letzten
Beenden offen war: ohne Wert das Fenster ohne Projekt; mit einem Namen
(`--single-window=MyProject`) das Fenster dieses Projekts (mit Rückfall auf das Fenster ohne Projekt,
wenn kein Projekt passt). Es gilt nur für die Sitzung, Ihre gespeicherte Anordnung mehrerer Fenster
bleibt also unberührt, und der nächste normale Start stellt alles wieder her.

`--no-session` überspringt die Dateien der gespeicherten Sitzung vollständig und öffnet nur, was Sie
auf der Kommandozeile genannt haben. Es ist für den Start aus einem Dateimanager oder einem Skript
gedacht, wo das Wiederherstellen der letzten Sitzung nur Zeit kostet: Jede wiederhergestellte Datei ist
ein Puffer, der geladen werden muss, und, sobald sie angezeigt wird, eine Datei, die hervorgehoben
werden muss, und ein Sprachserver, der laufen muss, für Dateien, die Sie gar nicht sehen wollten. Es
gilt ebenfalls nur für die Sitzung, Ihre gespeicherten Tabs bleiben also, wie sie waren, und werden
nicht durch die geöffneten Dateien ersetzt.

`--disable-plugins` lädt für die Sitzung überhaupt kein Plug-in, egal was unter Einstellungen
→ Plug-ins steht, und speichert nichts: Es ist der Ausweg aus einem Plug-in, das Editora beim
Start hängen lässt oder kaputt macht. Einstellungen → Plug-ins und Doctor zeigen an, wenn die Option
aktiv ist. Schalten Sie das Plug-in dort aus oder entfernen Sie es; **Jetzt neu starten** startet
Editora ohne die Option neu. Siehe [Plug-ins](/docs/plugins#if-a-plugin-breaks-startup).

## Editora als Editor für Git

Mit `--wait` (oder `-w`) kehrt der Befehl erst zurück, wenn die Dateien, die er
geöffnet hat, geschlossen sind. Das erwarten Git und andere Werkzeuge von einem Editor:

```bash
git config --global core.editor "editora --wait"
export EDITOR="editora --wait"
```

`git commit` öffnet dann die Nachricht in Editora: Schreiben und speichern Sie sie, und
schließen Sie den Tab, um fortzufahren. Die Dateien öffnen sich dort, wo sie sich bei
jedem Start öffnen, im laufenden Editor. Läuft keiner, wird einer gestartet, und er
bleibt danach geöffnet. Bei mehreren Dateien wartet der Befehl auf alle. Auch das Beenden
von Editora beendet das Warten.

Mit `--diff-ui` wartet er, bis das Diff-Fenster geschlossen ist, für `git difftool`:

```bash
git config --global diff.tool editora
git config --global difftool.editora.cmd 'editora --wait --diff-ui "$LOCAL" "$REMOTE"'
```

Der Exit-Status ist 0, sobald alles geschlossen ist, 1, wenn der Editor nicht starten
konnte oder endete, ohne die Dateien zu schließen (etwa bei einem Absturz), und 2 bei
einem Aufruffehler, zum Beispiel `--wait` ohne etwas, worauf gewartet werden kann. Ctrl+C
beendet das Warten und lässt den Tab geöffnet. `--wait` lässt sich nicht mit
`--new-instance` oder `--disable-plugins` kombinieren. Verwenden Sie unter Windows
`editora-cli` anstelle von `editora`.

## Ausgaben an Editora weiterleiten

`-` liest die Standardeingabe:

```bash
git diff | editora -
kubectl logs -f deploy/api | editora -
```

- Endet der Befehl innerhalb einer Sekunde, öffnet sich seine Ausgabe in einem neuen Tab
  namens *stdin*, den Sie wie jeden ungespeicherten Text bearbeiten und speichern.
- Läuft er noch oder gibt er mehr als 16 MB aus, ist der Tab schreibgeschützt und folgt ihm
  als [Log](/docs/log-viewer): Die Level sind eingefärbt, und der Filter und „Folgen“
  funktionieren. Wie bei jedem Log-Stream bleibt von einem sehr langen nur das Ende
  erhalten. Das Schließen des Tabs beendet den Befehl.

Die Eingabe wird als UTF-8 gelesen. Mit `--wait` kehrt der Befehl erst zurück, wenn der
Tab geschlossen ist. Eine Datei, die wirklich `-` heißt, öffnen Sie mit `editora ./-`.

## .http-Dateien ausführen

`editora http` führt die Anfragen einer oder mehrerer `.http`-Dateien aus, ohne ein
Fenster zu öffnen, für CI und Skripte, nach Art von JetBrains' `ijhttp`:

```bash
editora http api.http
```

Jede Datei läuft so, wie **Alle ausführen** sie im Editor ausführt: ihre Anfragen der Reihe nach, ein
gemeinsamer Cookie-Speicher, spätere Anfragen lesen frühere Antworten, und die `# @assert`-Prüfungen
und JavaScript-Handler jeder Anfrage laufen nach ihrer Antwort (siehe den
[HTTP-Client](/docs/http-client-scripts)). Es gibt jede
Antwort und jedes Testergebnis aus. Umgebungsdateien werden so gefunden, wie der Editor sie
findet.

| Option | Wirkung |
| --- | --- |
| `-e`, `--env <name>` | Umgebung `<name>` aus den Umgebungsdateien verwenden |
| `--env-file <file>` | Die öffentliche Umgebungsdatei (Standard: `http-client.env.json`, gefunden wie im Editor) |
| `--private-env-file <file>` | Die private Umgebungsdatei (Standard: `http-client.private.env.json`) |
| `-V`, `--env-variables <name=value>` | Eine Variable über die Umgebungsdateien hinweg setzen; für weitere wiederholen |
| `-P`, `--private-env-variables <name=value>` | Dasselbe, wobei der Wert in der Ausgabe maskiert wird |
| `-L`, `--log-level <level>` | `BASIC` (Standard), `HEADERS` oder `VERBOSE` (auch die Bodys) |
| `-r`, `--report[=<dir>]` | Einen JUnit-XML-Bericht nach `<dir>/report.xml` schreiben (standardmäßig `reports`) |
| `--no-scripts` | Keine JavaScript-Handler oder Pre-Request-Skripte ausführen, die Node.js brauchen |
| `--node <path>` | Das Node.js, das sie ausführt (Standard: `node`) |
| `-h`, `--help` | Die Optionen ausgeben und beenden |

Geheimnisse (`$processEnv`, `$env`, `$dotenv`) werden gelesen und Skripte ausgeführt, ohne
nachzufragen: Das Ausführen des Befehls ist die Zustimmung, um die der Editor bitten würde. Der
Exit-Status ist 0, wenn jede Anfrage eine Antwort bekommen hat und jeder Test bestanden ist, 1, wenn
eine Anfrage fehlgeschlagen ist oder nicht gesendet wurde, ein Test fehlgeschlagen ist oder ein Handler
mit einem Fehler abgebrochen hat, und 2 bei einem Verwendungsfehler, etwa einer unbekannten Option,
einer Datei, die sich nicht lesen lässt, oder einer Umgebung, die keine Umgebungsdatei definiert. Ein
Status wie 404 allein ist kein Fehlschlag; ein `# @assert` sagt, was erwartet wird. Unter Windows
führen Sie es als `editora-cli http …` aus.

## Einen Agenten über MCP verbinden

`editora mcp` stellt Editoras [MCP-Werkzeuge](/docs/mcp) über die Standardeingabe und
-ausgabe bereit, für einen Agenten, der seine MCP-Server als Programme startet. Es findet den
laufenden Editor von selbst, muss also nur einmal eingerichtet werden:

```bash
claude mcp add --scope user editora -- editora mcp
```

**Verbindungsbefehl kopieren** unter Einstellungen → MCP-Server kopiert diese Zeile, wobei statt
`editora` das Startprogramm Ihrer Installation eingesetzt ist. Der Befehl öffnet kein Fenster; Editora
muss mit eingeschaltetem MCP-Server laufen, damit die Werkzeuge funktionieren. Übergeben Sie
`--config-dir <path>` oder `--dev`, um ein Editora zu erreichen, das damit gestartet wurde; ohne
diese Optionen bewirkt `EDITORA_DEV=1` dasselbe wie `--dev`, und `EDITORA_CONFIG_DIR` nennt den
Konfigurationsordner, wie bei Editora. `--root <folder>` (ein absoluter Pfad) sorgt dafür, dass sich die
Werkzeugaufrufe, die keine Datei nennen, etwa eine Suche oder der Git-Status, auf diesen Ordner
beziehen statt auf den des fokussierten Fensters; die eigenen Agenten von Editora übergeben ihn.
Unter Windows verwenden Sie `editora-cli mcp`.

## Dateien öffnen

Übergeben Sie eine oder mehrere Dateien als Ziele, jeweils optional mit Zeile und Spalte:

```
editora path/to/file.txt
editora src/Main.java:42
editora notes.md:10:5
```

Jedes Ziel öffnet sich in einem eigenen fokussierten Tab und springt an die angegebene Position.
Dateiziele, `--project` und `--new-file` lassen sich kombinieren, sodass Sie mit einem Befehl ein
Projekt öffnen und in eine Datei springen können.

Jedes Argument nach `--` ist eine Datei, sodass `editora -- -notes.txt` eine Datei öffnet,
deren Name mit einem Bindestrich beginnt. Dort ist auch ein einzelnes `-` ein Dateiname.

## Ein Editor, nicht zwei

Läuft Editora bereits mit demselben Konfigurationsordner, **geht** ein zweiter Start **an den
laufenden Editor und beendet sich**. Der laufende Prozess wird wiederverwendet, mit seinen
Sprachservern und seinem Speicher, und es wird kein zweiter Editor gestartet. Was der
laufende Editor tut, hängt davon ab, was der Start verlangt hat:

| Start | Ergebnis |
| --- | --- |
| Dateien (`editora notes.md`) | Die Dateien öffnen sich in einem neuen Fenster oder im Fenster eines geöffneten Projekts, zu dem sie gehören |
| `--project <dir>` | Das Fenster dieses Projekts öffnet sich oder kommt nach vorn, wenn es bereits offen ist; zusammen damit genannte Dateien öffnen sich als Tabs in diesem Fenster |
| `--new-file` | Der neue Puffer öffnet sich in einem neuen Fenster |
| `--diff-ui LEFT RIGHT` | Der Vergleich öffnet sich in einem eigenen Fenster |
| `--ade` | Das ADE-Fenster öffnet sich oder kommt nach vorn, wenn es schon geöffnet ist (auch hinter seinem Symbol im Infobereich hervor) |
| `--minimized` | Das ADE-Fenster öffnet sich hinter seinem Symbol im Infobereich; ein schon geöffnetes bleibt, wo es ist |
| Nichts zu öffnen (`editora` oder das Anwendungssymbol) | Das aktuelle Fenster des Editors wird nach vorn geholt |

Dateien öffnen sich in einem **neuen Fenster**, nach vorn geholt, mit dem Fokusmodus, den Sie
verlangt haben (etwa `--expert`), sodass ein Desktop-Eintrag wie „Editora Expert Mode“ weiterhin
im Expertenmodus öffnet. Das Fenster, in dem Sie gearbeitet haben, bleibt unberührt: Die Dateien
kommen dort nicht als Tabs an, und seine Bedienelemente werden nicht umgestaltet.

Die Ausnahme ist eine Datei, die **bereits geöffnet** ist. Das Fenster, das sie enthält, wird nach
vorn geholt, statt sie ein zweites Mal zu öffnen, denn zwei unabhängige Puffer für eine Datei
verlieren Änderungen: Speichert man den einen, ist der andere veraltet.

Dateien im Ordner eines Projekts, das **in einem Fenster geöffnet** ist, gehen an dieses
Fenster, wie bei `code FILE` oder `idea FILE`: Führen Sie
`editora src/App.java` in einem Terminal in Ihrem Projekt aus, öffnet es die Datei neben den anderen Dateien des
Projekts, mit dessen Build, Ausführungskonfigurationen und Vertrauensstatus, statt in einem
Fenster ohne Projekt.

Diese Fenster werden nicht in Ihre gespeicherte Anordnung aufgenommen, sodass eine aus dem
Dateimanager geöffnete Datei beim nächsten Start nicht als leeres Fenster zurückkommt.

Die Übergabe gibt es, weil unter Linux und Windows ein Dateimanager den Pfad als
Kommandozeilen-Argument übergibt, was einen neuen Prozess startet. Ohne die Übergabe würde jeder
Klick auf eine Datei einen vollständigen Kaltstart kosten und einen zweiten Editor im Speicher lassen.
macOS hat das Problem nicht, weil der Finder der laufenden App ein Ereignis zustellt, und die
Übergabe mündet in genau diesen Codepfad.

Zwei Arten von Starts starten immer einen eigenen Prozess:

- alles, was **`--new-instance`** übergibt
- `--disable-plugins`, da der laufende Editor seine Plug-ins geladen hat

Eine Instanz ist an ihren **Konfigurationsordner** gebunden. `--dev` und `--config-dir`
schalten die Übergabe nicht ab; sie wählen, zu welchem Ordner und damit zu welchem laufenden
Editor ein Start gehört. Ein Start mit `--dev` geht an den Editor, der bereits mit
`~/.editora-dev/` läuft, nie an Ihren alltäglichen, und zwei Sitzungen mit `--config-dir`
bleiben unabhängig. Schlägt die Übergabe aus irgendeinem Grund fehl, startet der Start
einen eigenen Editor.

`--new-instance` ergibt zwei Prozesse mit einem Konfigurationsordner. Keiner überschreibt
die Einstellungen oder Daten des anderen, aber jeder sieht die Änderungen des anderen erst nach einem
Neustart; siehe
[Konfiguration](/docs/configuration#two-editors-on-one-config-folder).

## Dateien aus dem Dateimanager öffnen

Editora registriert sich beim Desktop als Texteditor, sodass es dort erscheint, wo Ihr Dateimanager
eine Auswahl an Anwendungen anbietet. Was das Installationsprogramm beanspruchen kann, unterscheidet
sich je nach Plattform:

| Paket | Registrierung |
| --- | --- |
| **Windows `.msi`** | Editora erscheint im Explorer unter *Öffnen mit* für die Text- und Quellcodetypen, die es bearbeitet |
| **Linux `.deb`** | Ein Eintrag unter *Öffnen mit* und ein Befehl `editora` in Ihrem `PATH`; außerdem wird *Editora Expert Mode* als systemweiter Standard-Texteditor gesetzt, den Ihre eigene Auswahl pro Benutzer weiterhin übersteuert |
| **macOS `.dmg`** | *Öffnen mit* im Finder, über die im App-Bundle deklarierten Dokumenttypen |
| **Linux `.rpm`** | Keine Zuordnung – führen Sie `/opt/editora/bin/Editora` aus oder öffnen Sie Dateien aus Editora heraus |
| **Linux `.tar.gz`** | `install.sh` fügt einen Eintrag im Anwendungsmenü und den Befehl `editora` hinzu |
| **Linux `.AppImage`** | Es wird nichts registriert – die Datei läuft an Ort und Stelle |

Windows übergibt eine im Dateimanager gewählte Datei als Kommandozeilen-Argument an eine Anwendung,
und nichts ordnet eine Dateiendung Editora zu, solange das Installationsprogramm das nicht festlegt.
Das MSI registriert Editora für diese Typen, und erst das erlaubt es einem Dateimanager, ihm eine
Datei zu übergeben.

**Es übernimmt nicht Ihre bestehenden Standards.** Ab Windows 8 hat die Auswahl pro Benutzer in der
Shell Vorrang vor allem, was ein Installationsprogramm schreibt, sodass ein Typ, den Sie bereits mit
etwas anderem öffnen, weiterhin damit geöffnet wird und Editora daneben angeboten wird. Eine
Dateiendung, die sonst niemand beansprucht, öffnet sich mit Editora, was für Typen wie `.tfvars`
das gewünschte Ergebnis ist.

Die Liste umfasst jede Dateiendung, die Editora einer Sprache zuordnet, außer `.html`,
`.htm`, `.xhtml` und `.svg`, die dem Browser und dem Bildbetrachter überlassen werden.
Das Linux-Paket trifft dieselbe Wahl, sodass beide Installationsprogramme dieselben Typen
beanspruchen.

## Beispiele

```bash
# A throwaway instance that won't touch your real config
editora --dev

# Open a folder as a project and jump to a line
editora --project ~/code/app src/main/java/App.java:88

# Start a quick scratch buffer in Zen mode
editora --new-file=scratch.md --zen

# Open a file in a second editor rather than the running one
editora --new-instance notes.md

# Bring the running editor to the front
editora

# What a desktop "Open With" entry passes: just these files, no saved session
editora --expert --single-window --no-session README.md
```

`--zen`, `--expert` und `--simple` wirken sich nur auf die aktuelle Sitzung aus; sie ändern Ihre
gespeicherten Einstellungen nicht. Die Optionen für den Konfigurationsordner sind unter
[Konfiguration](/docs/configuration) dokumentiert.
