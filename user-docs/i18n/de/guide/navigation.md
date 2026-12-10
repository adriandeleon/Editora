---
title: Navigation & Suche
description: "Sprung-Auswahlfenster, die Dateisuche, der Tab-Umschalter, die Suche in der Datei, die projektweite Suche und AceJump."
source: 5e3acdff0514
---

Diese Seite behandelt die unscharfen Auswahlfenster und Suchbefehle, die Sie überallhin bringen,
ohne die Maus zu benutzen.

Wie Sie sich gezielt in *Code* bewegen (Symbole, Definitionen, der Gültigkeitsbereich, in dem Sie
sich befinden), steht unter [Code-Navigation](/docs/code-navigation).

## Befehlspalette

Die **Befehlspalette** (`palette.show`) listet jeden Befehl mit Namen auf. Tippen Sie ein paar
Buchstaben (der Abgleich ist unscharf, siehe [So funktioniert der Abgleich](/docs/navigation#how-matching-works)),
drücken Sie Enter, und der Befehl läuft.

| Tastenbelegung | Tastenkürzel |
| --- | --- |
| Emacs | `M-x` |
| CUA, Sublime, VS Code | `Ctrl`/`Cmd`+`Shift`+`P` (VS Code auch `F1`) |
| IntelliJ | `Ctrl`/`Cmd`+`Shift`+`A` |

Jede Zeile zeigt das aktuelle Tastenkürzel des Befehls, und die Beschreibung der hervorgehobenen Zeile
erscheint unter der Liste. Die **Hilfetaste** öffnet die Dokumentation dieses Befehls in Ihrem Browser:
`C-h` in der Emacs-Tastenbelegung, und `F1` oder
`Shift+F1` in den Tastenbelegungen, die `Ctrl+H` oder `F1` bereits für etwas anderes verwenden.
Die Hinweiszeile am unteren Rand nennt die Taste, die gilt.

Ein Befehl wird auch über das erste Wort seiner ID gefunden, wenn sein Titel es nicht
enthält, sodass „markdown table“ die *Table: …*-Befehle von Markdown findet (in der deutschen Oberfläche *Tabelle: …*). Diese
Treffer stehen unter jedem Treffer im Titel.

Ein Befehl, der gerade nicht ausgeführt werden kann, bleibt abgeblendet in der Liste, mit einer Erklärung,
was ihn aktivieren würde, statt zu verschwinden.

Ein Screenreader liest die ausgewählte Zeile vor, während die Pfeiltasten sie bewegen, mit dem
Titel und den Tasten des Befehls und dem Grund, wenn der Befehl nicht ausgeführt werden kann. Die anderen
Auswahlfenster kündigen ihre ausgewählte Zeile auf dieselbe Weise an.

Die Palette erreicht auch jede Einstellung. Die meisten Einstellungsseiten haben einen Befehl, der
die Einstellungen der Seite mit ihren Werten auflistet und die gewählte ändert, etwa
**Terminal: Einstellung ändern…** oder **Debuggen: Einstellung ändern…**; siehe
[Das Einstellungsfenster](/docs/configuration#the-settings-window).

![Die Befehlspalette über einer Java-Datei, mit eingetipptem fold: View: Fold, Fold All, Toggle Fold und Fold Level 1 bis 5, jeweils mit Tastenkürzel, darunter die Beschreibung der hervorgehobenen Zeile und eine Hinweiszeile mit den Tasten](/screenshots/docs/command-palette.png "Die Palette nach Eingabe von fold: jeder passende Befehl, seine Taste und was der hervorgehobene tut.")

## Überall suchen

**Überall suchen** (`search.everywhere`) ist ein Auswahlfenster über **Befehle,
Projektdateien und Symbole**, sodass Sie den *Namen* des Gesuchten tippen können, statt
erst zu entscheiden, in welchem der fünf Auswahlfenster von Editora, jedes hinter einem eigenen Tastenkürzel, es
steckt.

![Überall suchen geöffnet über einer Java-Datei mit der Anfrage theme, mit passenden Projektdateien und danach passenden Symbolen, jeweils mit Pfad](/screenshots/features/search-everywhere.png "Überall suchen: Dateien und Symbole aus einer Anfrage.")

Läuft ein Java-Sprachserver, umfassen die Symbole auch die Klassen des JDK und Ihrer
Abhängigkeiten (`List`, `Assertions`), aufgeführt nach den projekteigenen und
als schreibgeschützter Bibliotheksquelltext geöffnet.

Ein vorangestelltes Zeichen beschränkt die Suche auf eine einzige Quelle, wenn Sie diese schon kennen:

| Präfix | Durchsucht |
| --- | --- |
| (keins) | Befehle, Dateien und Symbole zusammen |
| `>` | nur Befehle |
| `#` | nur Dateien |
| `@` | nur Symbole |

Das sind die Präfixzeichen von VS Code, gewählt, weil die Gewohnheit dafür bereits
existiert.

**Zu Datei springen** (`nav.gotoFile`: Ctrl+P in den Tastenbelegungen VS Code und Sublime,
Ctrl+Shift+N in der von IntelliJ, ⌘P und ⌘⇧O unter macOS) öffnet es mit bereits eingetipptem `#`,
sodass der Name, den Sie danach tippen, eine Projektdatei findet, wo auch immer sie liegt. In einem
Fenster ohne Projekt öffnet es stattdessen Datei suchen (`file.find`). Quelltexte kommen
zuerst: Build-Ausgaben (`.class`-Dateien und Dateien unter Ordnern wie `target/`
und `build/`) werden nach jeder passenden Quelldatei aufgeführt.

Solange der erste Index eines Projekts noch aufgebaut wird, zeigt das Auswahlfenster
**Projekt wird indiziert…** statt **Nichts gefunden**, und ein in dieser Zeit gedrücktes Enter
öffnet die oberste Datei, sobald der Index fertig ist.

Die Ergebnisse bleiben **nach Quelle gruppiert**, statt nach rohem Punktwert gemischt zu werden. Die
Quellen unterscheiden sich in ihrer Größe um Größenordnungen (Zehntausende Symbole,
Tausende Dateien, einige hundert Befehle), sodass eine flache Mischung die
Liste aus der größten Quelle füllen und die beiden anderen verdrängen würde. Jede
Quelle erhält einen garantierten Anteil (8 Zeilen, 24 insgesamt), die Gruppen konkurrieren mit ihrem
*besten* Ergebnis statt mit ihrer Masse, und die Gesamtgrenze kürzt das Ende einer Gruppe,
statt eine Quelle ganz wegzulassen.

**Eine Anfrage an eine einzige Quelle ist nicht begrenzt.** Wenn ein Präfixzeichen das Auswahlfenster auf
eine Quelle beschränkt oder die Anfrage leer ist (was Befehle auflistet), gibt es keine
kleinere Quelle, die eine große verdrängen könnte, also erhalten Sie die ganze Liste: Eine `>`-Suche
listet so viele Befehle auf wie die Befehlspalette.

Eine **leere Anfrage listet jeden Befehl auf** und berührt keinen anderen Bestand, sodass das Öffnen
eine durchblätterbare Liste statt eines leeren Felds ergibt. Ein bloßes Präfixzeichen ist ein *Bereich*,
keine leere Anfrage: Es nennt, was es durchsuchen wird, und durchläuft nichts.

Eine einzeilige Auswahl wird als Anfrage übernommen, genauso wie bei der Suchleiste und bei In Dateien
suchen.

**Dateiergebnisse** stammen aus derselben Liste der Projektdateien wie die Suche der
[Projektkarte](/docs/project-map#searching-the-map) und der
[Filter des Projektbaums](/docs/workspace#projects), die während der Arbeit aktuell gehalten wird,
und sie werden gleich gereiht: zuerst der Name so, wie Sie ihn getippt haben, dann der eigene
Quelltext des Projekts, dann mitgelieferter Fremdcode, dann Tests. So finden alle drei zuerst dieselbe
Datei. Projekte werden bis zu 200.000 Dateien und 64 Ebenen tief durchsucht, und ein Pfad wie
`core/v1/types.go` grenzt einen häufigen Namen ein.

**In der Karte zeigen** wählt die hervorgehobene Datei oder die Datei eines Symbols auf der
[Projektkarte](/docs/project-map) aus und öffnet bei Bedarf das Kartenfenster.
Die Taste dafür ist `Alt-Enter`, wo die Tastenbelegung sie frei lässt, sonst `Shift-Enter` oder
`Alt-M`; die Hinweiszeile nennt sie.

Die Symbolhälfte stützt sich auf Editoras eigenen
[Symbolindex des Projekts](/docs/code-navigation#go-to-symbol-in-project) und
funktioniert daher auch ohne installierten Sprachserver.

In einem [Remote-Projekt](/docs/remote), dessen Host
[Befehle ausführen darf](/docs/remote#allowing-a-host-to-run-commands), listet der Host
die Dateien des Projekts mit einem einzigen Befehl auf, sodass Dateien angeboten werden, ohne den
Ordner über das Netzwerk zu durchlaufen. Für ein Remote-Projekt gibt es keine Symbole: Sie zu finden,
hieße, jede Quelldatei über die Verbindung zu lesen.

### Befehle, die Sie noch nicht ausführen können

Ein Befehl, dessen Funktion ausgeschaltet ist, wird **ausgegraut aufgeführt, mit einer Erklärung,
die die Einstellung nennt, die ihn aktivieren würde**, genauso wie die
[Befehlspalette](/docs/navigation#command-palette) ihn behandelt, sodass Sie erfahren, dass der
Befehl existiert. Ausgegraute Zeilen stehen nach allem, was Sie ausführen können, und sowohl der Cursor als auch die Maus überspringen sie.

Die **Beschreibung** der hervorgehobenen Zeile erscheint unter der Liste, und die Hilfetaste
(**`C-h`** in der Emacs-Tastenbelegung) öffnet die Dokumentation dieses Befehls in Ihrem
Browser. Beides entspricht der Palette. Die Hinweiszeile am unteren Rand nennt sie, neben `C-n`/`C-p`.

### Öffnen

| Tastenbelegung | Tastenkürzel |
| --- | --- |
| Emacs | `M-S-x` |
| CUA, Sublime, VS Code, IntelliJ | `Ctrl`/`Cmd`+`Shift`+`E` |

`M-S-x` wurde gewählt, weil es neben `M-x` liegt.

Es kann auch **das Tastenkürzel der Befehlspalette übernehmen**: Schalten Sie *Palettenkürzel
öffnet Überall suchen* unter **Einstellungen → Oberfläche → Auswahlfenster** ein, oder
führen Sie `view.togglePaletteSearchEverywhere` aus. Standardmäßig ist es aus, denn welches Auswahlfenster ein
Tastenkürzel öffnet, ist Gewohnheit, und ein Release sollte das nicht für Sie ändern. Durch das Umschalten geht nichts verloren: Eine leere Anfrage
listet jeden Befehl genau wie die Palette auf, und Tippen erreicht zusätzlich Projektdateien
und Symbole. Überall suchen behält in jedem Fall sein eigenes Tastenkürzel.

## So funktioniert der Abgleich

Jedes Auswahlfenster bewertet, was Sie getippt haben, statt nur zu prüfen, ob es
passt, und hebt die Zeichen fett hervor, die für den Treffer verantwortlich sind.

- **Zusammenhang, Grenzen und Groß-/Kleinschreibung.** Ein Zeichen erhält einen Bonus, wenn es auf
  einer Wortgrenze landet (am Anfang, nach einem Trennzeichen, auf einem camelCase-Höcker, an einem
  Übergang von Buchstabe zu Ziffer) oder wenn es eine Folge fortsetzt. Verstreute Treffer werden
  abgewertet. So schlägt ein exaktes Präfix ein Akronym, und ein Akronym schlägt eine verstreute Teilfolge.
- **Die beste Zuordnung, nicht die erste.** Der Treffer wird mit dynamischer
  Programmierung berechnet statt gierig von links nach rechts, sodass `mc` die beiden
  Höcker von `MainController` trifft statt des `c`, das zuerst kommt.
- **Mehrere Begriffe, beliebige Reihenfolge.** Leerraum teilt die Anfrage in Begriffe, die alle
  passen müssen, in beliebiger Reihenfolge, sodass `toggle git` in der englischen Oberfläche *Git: Toggle Blame* findet.
- **Pfade kennen ihren Dateinamen.** Der Filter des Projektbaums, die Dateien von Überall
  suchen und die Suche der Projektkarte gleichen den Namen einer Datei ab, und eine
  Anfrage mit einem `/` darin gleicht den relativen Pfad ab, sodass `core/v1/types.go` oder
  `cmd/kube-scheduler` sowohl einen Ordner als auch eine Datei benennen kann.

Gruppierte und strukturierte Listen (Build-Aktionen, Branches, der Struktur-Baum)
verwenden denselben Abgleich, behalten aber ihre eigene Reihenfolge, denn ein Baum, der sich
unter einem Filter umsortiert, ist schwerer zu lesen.

## Sprung-Auswahlfenster

Jedes davon öffnet ein Auswahlfenster in der Szene mit einer Legende seiner Tasten in der Fußzeile. Tippen Sie zum
Filtern; Enter öffnet.

| Springen zu | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Zuletzt geöffnete Dateien | `recent.jump` | `C-x C-r` | VS Code: Ctrl+R; IntelliJ: Ctrl+E |
| Symbole / Dateistruktur | `structure.jump` | `M-g i` | Sublime Text: Ctrl+R; VS Code: Ctrl+Shift+O; IntelliJ: Ctrl+F12 |
| Offene Tabs | `buffer.jump` | `C-x b` | — |
| Werkzeugfenster | `tool.jump` | `M-g t` | — |
| Lesezeichen (dateiübergreifend) | `bookmarks.jump` | `M-g b` | — |
| Notizen (dateiübergreifend) | `notes.jump` | `M-g n` | — |
| Markdown-Überschriften, projektweit ([mehr](/docs/markdown#completion-and-navigation)) | `project.gotoMarkdownHeading` | (Palette) | — |

Die Spalte **Emacs-Taste** ist die Standard-Emacs-Tastenbelegung; **Andere Tastenbelegungen** nennt
die Tastenkürzel, die die Tastenbelegungen CUA, Sublime Text, VS Code und IntelliJ IDEA vergeben (— wo
keine es tut). Unter macOS verwenden diese meist ⌘ statt Ctrl; die
[Tastenkürzel-Referenz](/keybindings) listet jede Tastenbelegung auf.

Die Auswahlfenster teilen sich Gestaltung und Markierungen für ungespeicherte Dateien, sodass ein ungespeicherter Puffer denselben
Punkt zeigt, den Sie auf seinem Tab sehen. Ein Auswahlfenster, das nichts aufzulisten hat, sagt das („Keine
Lesezeichen in diesem Projekt“), und zeigt „Keine Treffer“, wenn das Getippte
auf nichts passt.

## Die Dateisuche

`C-x C-f` öffnet eine Pfadsuche im Stil von Emacs' `find-file` mit Präfixvervollständigung.
Tippen Sie und drücken Sie Tab zum Vervollständigen, Enter, um in einen Ordner zu wechseln oder
eine Datei zu öffnen (oder anzulegen). Es gibt eine entsprechende Ordnersuche, um einen
Ordner auszuwählen.

**`C-d` öffnet einen Ordner als Projekt**, genauso wie
[*Projekt: Ordner öffnen…*](/docs/workspace) (`project.open`), und schließt die Suche.
Der Ordner, den es öffnet, ist:

- der hervorgehobene Ordner, wenn Sie ihn ausgewählt haben: seinen Namen getippt oder die
  Hervorhebung auf ihn bewegt;
- der aufgelistete Ordner, wenn das Feld mit einem Pfadtrenner endet und Sie die
  Hervorhebung nicht bewegt haben (die erste Zeile ist nur der erste Eintrag des Ordners,
  keine Auswahl);
- auf einer Dateizeile der Ordner, in dem diese Datei liegt.

Die Tastenlegende zeigt es als „C-d als Projekt öffnen“. Es wird nur angeboten, wenn
Projekte eingeschaltet sind (Einstellungen → Arbeitsbereich), nicht im Auswahlfenster *Projekt: Ordner öffnen…*
(dessen Enter bereits einen Ordner wählt) und nicht in der IntelliJ-macOS-Tastenbelegung,
in der `C-d` das Debuggen startet.

**Speichern unter per Tastatur** (`file.saveAs`: `C-x C-w` in der Emacs-Tastenbelegung,
`Ctrl+Shift+S` oder `Cmd+Shift+S` unter macOS in den anderen)
verwendet dieselbe Karte. Sie beginnt mit dem aktuellen Pfad der Datei, wobei der Name
markiert ist, sodass ein neu getippter Name ihn ersetzt. Der Ordner, in dem Sie tippen, wird
aufgelistet, und Tab vervollständigt Ordner- und Dateinamen. Enter auf einem Ordner wechselt hinein
und behält den Namen der Datei, sodass ein zweites Enter dort speichert. Andernfalls speichert Enter
unter genau dem, was Sie getippt haben: Die erste Zeile ist nur hervorgehoben, sodass das Tippen von
`notes` neben `notes.txt` die Datei `notes` speichert. Bewegen Sie die Hervorhebung mit den Pfeiltasten auf eine Zeile,
um diese Datei oder diesen Ordner zu wählen. Ein relativer Name wird neben
der aktuellen Datei gespeichert, und `~` ist Ihr Home-Ordner.

## Der Tab-Umschalter

`C-x C-b` (`switcher.show`) öffnet einen Umschalter im Stil von IntelliJ über die geöffneten
Dateien, in Tab-Reihenfolge aufgelistet und mit vorausgewähltem aktuellen Tab. `C-n` / `C-p` oder
die Pfeiltasten bewegen sich durch die Liste, Loslassen von Ctrl oder Drücken von Enter wechselt,
und `C-g` oder Esc bricht ab. Das Tastenkürzel ist das der Emacs-Tastenbelegung; die anderen Tastenbelegungen
lassen den Befehl unbelegt, führen Sie ihn also aus der Palette aus oder belegen Sie ihn unter
Einstellungen → Tastenbelegungen.

**Puffer: Nächster** (`buffer.next`) und **Puffer: Vorheriger** (`buffer.previous`)
wechseln zum Tab nach oder vor dem ausgewählten und springen an den Enden auf die andere Seite.
Beide stehen im Menü **Fenster** und haben keine Taste, bis Sie ihnen eine geben.

## In der aktuellen Datei suchen

`C-s` / `C-r` öffnen die Leiste Suchen/Ersetzen oben im Editor. Sie sucht während
der Eingabe (inkrementell), hebt jeden Treffer hervor und zeigt eine Zählung „{n} of {total}“.
Ein wiederholtes `C-s` / `C-r` springt zum nächsten oder vorherigen Treffer, ebenso
Enter und Shift+Enter im Suchfeld; `C-g` schließt die Leiste. Schalter für Groß-/Kleinschreibung, reguläre Ausdrücke und ganze Wörter sind auf der Leiste, zusammen mit
**`AB`** (Groß-/Kleinschreibung erhalten) und **`Sel`** (in der Auswahl suchen); eine Leeren-Schaltfläche (`✕`)
leert ein Feld mit einem Klick.

**Groß-/Kleinschreibung erhalten** passt jede Ersetzung an die Schreibung des ersetzten Textes an, sodass
das Ersetzen von `foo` durch `bar` aus `FOO` `BAR` und aus `Foo` `Bar` macht, statt
alles in Kleinbuchstaben umzuwandeln. `snake_case` und `kebab-case` werden je
Segment angepasst. **In der Auswahl suchen** wird automatisch übernommen, wenn Sie die Leiste
mit einer *mehrzeiligen* Auswahl öffnen; es beschränkt sowohl die Suche als auch Alle ersetzen darauf und
folgt dem Bereich, während Sie bearbeiten; eine einzeilige Auswahl wird stattdessen als
Anfrage übernommen.

Ersetzen versteht **Erfassungsgruppen regulärer Ausdrücke**: Suchen Sie `(\w+)_(\w+)` und ersetzen Sie
durch `$2-$1`. Im Regex-Modus fügen `\n` und `\t` in der Ersetzung einen Zeilenumbruch und
einen Tabulator ein, und `\\` und `\$` einen Backslash und ein Dollarzeichen. Eine Ersetzung, die eine
Gruppe nennt, die das Muster nicht hat, meldet den Fehler und lässt den Puffer
unberührt. Im wörtlichen Modus (ohne Regex) werden `$` und `\` unverändert eingefügt.
**Alt+Enter** setzt auf jeden Treffer gleichzeitig einen Cursor (siehe
[Mehrere Cursor](/docs/editing#multiple-cursors)).

Öffnen Sie die Leiste im Ersetzen-Modus mit `Ctrl+H` in den Tastenbelegungen CUA, Sublime und VS Code
oder mit `Ctrl+R` in IntelliJ (`Option+Cmd+F` und `Cmd+R` unter macOS). Die
**Emacs-Tastenbelegung** hat dafür kein Tastenkürzel: Dort führt `M-%` stattdessen
[query-replace](/docs/editing#the-emacs-editing-model) aus, die
Ersetzungsschleife mit Bestätigung, und das eigene Ersetzen der Suchleiste ist weiterhin auf der
Leiste und in der Palette.

Die Schalter der Suchleiste sind auch Befehle, sodass eine eigene Taste sie umschalten kann:
**Suchen: Groß-/Kleinschreibung beachten ein/aus**, **Suchen: Regulärer Ausdruck ein/aus**, **Suchen: Ganzes
Wort ein/aus**, **Suchen: Groß-/Kleinschreibung erhalten ein/aus** und **Suchen: In der Auswahl ein/aus**.
**Bearbeiten: Suchfeld leeren** (`edit.clearSearchField`) leert das Such- oder
Filterfeld, in dem sich die Tastatur befindet, wie sein `✕` es tut.

## In einer Konsole suchen

Die Konsolen Ausgabe, Ausführen, Externe Werkzeuge und Debuggen, die Testausgabe in den
Testergebnissen und das Anwendungsprotokoll haben jeweils eine Suchleiste. Drücken Sie die Suchtaste Ihrer Tastenbelegung,
während die Konsole die Tastatur hat (das Anwendungsprotokoll hat außerdem eine Schaltfläche **Suchen**),
oder führen Sie den eigenen Befehl der Konsole aus der Palette aus:

| Konsole | Befehl |
| --- | --- |
| Ausgabe (Builds) | `buildOutput.find` |
| Ausführen | `run.findInOutput` |
| Externe Werkzeuge | `externalTool.findInOutput` |
| Debuggen | `debug.findInConsole` |
| Testergebnisse | `test.findInOutput` |
| Anwendungsprotokoll | `debugLog.find` |

Keiner davon hat eine Standardtaste; vergeben Sie eine unter Einstellungen → Tastenbelegungen. Jeder
zeigt sein Panel und öffnet die Leiste. Die Leiste sucht während der Eingabe, ab
der Stelle, an der der Cursor beim Öffnen stand, hebt jeden Treffer hervor und zeigt eine Zählung.
Enter geht zum nächsten Treffer und Shift+Enter zum vorherigen, mit Umlauf
an den Enden, und erneutes Drücken der Suchtaste oder erneutes Ausführen des Befehls geht ebenfalls zum
nächsten Treffer. Escape schließt die Leiste und gibt die Tastatur an den Text zurück. Auch im
Terminal geht die Suchtaste bei geöffneter Leiste zum nächsten Treffer; siehe
[Im Terminal suchen](/docs/terminal#find-in-the-terminal).

## Occur

**Bearbeiten: Vorkommen…** (`edit.occur`; `M-s o` in der Emacs-Tastenbelegung) ist **Suchen ▸ Passende
Zeilen auflisten…** in der Menüleiste. Es listet jede Zeile des aktuellen Puffers, die auf einen
regulären Ausdruck passt, in einem Tastatur-Auswahlfenster auf, und die Wahl einer Zeile springt dorthin. Es ist das
auf den Puffer beschränkte Gegenstück zu In Dateien suchen, und der eigene Filter des Auswahlfensters grenzt die
Liste beim Tippen weiter ein.

## In Dateien suchen

`C-S-f` öffnet das Werkzeugfenster **In Dateien suchen** und setzt den Cursor in sein
Anfragefeld; ist das Fenster bereits offen, bewegt es den Cursor dorthin, und
erneutes Drücken aus dem Fenster heraus schließt es. Es durchsucht das
aktive Projekt (ohne Punkt-Ordner, Binärdateien und Dateien über 2 MB) sowie den
Text offener Puffer im Speicher, sodass ungespeicherte Änderungen eingeschlossen sind. Die Ergebnisse sind
nach Datei gruppiert; Enter oder ein Doppelklick springt zu einem Treffer. Groß-/Kleinschreibung, Regex und
ganzes Wort gelten auch hier. Das Kontextmenü eines Treffers (oder die Menütaste oder
Shift+F10) hat **Öffnen** und **Kopieren**, und die Kopiertaste Ihrer Tastenbelegung kopiert die Zeile
des ausgewählten Treffers oder den Pfad einer Dateiüberschrift. Als Befehle heißen sie
**In Dateien suchen: Treffer öffnen** (`searchResults.openSelected`) und
**In Dateien suchen: Zeile kopieren** (`searchResults.copySelected`).

![Das Werkzeugfenster In Dateien suchen neben einer Java-Datei: die Anfrage discountFor, Schalter für Groß-/Kleinschreibung, Regex und ganzes Wort, Felder zum Ersetzen, Einschließen und Ausschließen, darunter 4 Treffer in 4 Dateien, gruppiert unter Pricing.java, Shelf.java, ShelfTest.java und README.md](/screenshots/docs/find-in-files.png "In Dateien suchen: Treffer nach Datei gruppiert, mit einer ripgrep-Plakette, wenn ripgrep gesucht hat.")

Solange **.gitignore-Dateien und -Ordner von der Suche ausschließen** eingeschaltet ist (Einstellungen →
Suche, standardmäßig an), überspringt In Dateien suchen, was die `.gitignore` des Projekts
ausschließt. Es überspringt außerdem jeden `node_modules`-Ordner, auch in einem Projekt ohne
`.gitignore`, denn ein `node_modules` enthält oft Zehntausende
Dateien. Der Symbolindex, Zu Datei springen, Überall suchen, das TODO-Fenster und der
Filter des Projektbaums überspringen ihn ebenso. Um darin zu suchen, fügen Sie
`!node_modules/` zur `.gitignore` hinzu, oder nennen Sie ihn in einem Einschluss-Glob wie
`node_modules/react/**`. Mit ausgeschalteter Einstellung nehmen der Symbolindex und Zu Datei springen
zuerst die eigenen Dateien des Projekts und `node_modules` danach, sodass ihr Dateilimit
nicht aufgebraucht ist, bevor Ihr eigener Code erreicht wird.

In Dateien suchen hält bei 5.000 Treffern an und sagt es, wenn es dort anhält. Die
integrierte Suche und ripgrep überspringen beide Dateien über 2 MB, etwa ein gebautes
`dist/bundle.min.js`, ohne sie zu zählen, sodass die Ergebnisse *(abgeschnitten)* nur dann
anzeigen, wenn die Suche vorzeitig anhielt: am Treffer- oder Dateilimit oder an einem Ordner,
den sie nicht lesen konnte.

**In Dateien ersetzen** schreibt Treffer im ganzen Projekt nach einer Bestätigung um:
Offene Puffer werden im Speicher bearbeitet (rückgängig machbar), und geschlossene Dateien werden auf
der Festplatte neu geschrieben, wobei ihre Zeilenenden erhalten bleiben. Die Suche läuft danach erneut, um das
Panel zu aktualisieren.

Es gibt außerdem ein schlankes **Popup In Dateien suchen** (`search.inFilesPopup`), wenn Sie
eine schnelle, tastaturorientierte Suche bevorzugen, ohne das Werkzeugfenster zu öffnen.

Wenn ripgrep installiert ist, verwendet In Dateien suchen es für eine schnellere Suche (**Ripgrep verwenden,
wenn verfügbar** unter Einstellungen → Suche, standardmäßig an). In einem
[Remote-Ordner](/docs/remote) übernimmt das ripgrep des Hosts die Suche mit einem einzigen
Befehl, wenn der Host [Befehle ausführen darf](/docs/remote#allowing-a-host-to-run-commands)
und `rg` hat; andernfalls wird jede Datei über die Verbindung gelesen. Ob dieser
Rechner ripgrep hat, spielt dort keine Rolle.

## Falten

Die Randspalte trägt neben jedem einklappbaren Bereich ein Falt-Symbol. Neben dem Klick
darauf:

| Aktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Am Cursor einklappen | `view.fold` | `C-c C-f` | Sublime Text: Ctrl+Shift+[ |
| Am Cursor ausklappen | `view.unfold` | `C-c C-u` | Sublime Text: Ctrl+Shift+] |
| Faltung am Cursor umschalten | `view.toggleFold` | `C-c C-t` | — |
| Alles einklappen | `view.foldAll` | `C-c f` | IntelliJ: Ctrl+Shift+- |
| Alles ausklappen | `view.unfoldAll` | `C-c u` | Sublime Text: Ctrl+K Ctrl+0; IntelliJ: Ctrl+Shift+= |
| Nach Verschachtelungsebene einklappen (1 bis 7) | `view.foldLevel1` … `7` | (Palette) | — |
| Rekursiv ein- / ausklappen | `view.foldRecursively` / `view.unfoldRecursively` | (Palette) | — |
| Zur übergeordneten / nächsten / vorherigen Faltung | `view.gotoParentFold` … | (Palette) | — |
| Faltung aus Auswahl erstellen | `view.createFoldFromSelection` | (Palette) | — |
| Eigene manuelle Faltungen entfernen | `view.removeManualFolds` | (Palette) | — |
| Alle Blockkommentare einklappen | `view.foldAllBlockComments` | (Palette) | — |
| Alle `#region`-Markierungen ein- / ausklappen | `view.foldAllMarkerRegions` | (Palette) | — |
| Alles außer dem Cursor ein- / ausklappen | `view.foldAllExcept` / `view.unfoldAllExcept` | (Palette) | — |

![Shelf.java nach Alles einklappen: jede Methode und die Javadoc-Kommentare auf je eine Zeile eingeklappt, mit einem Falt-Symbol in der Randspalte neben jedem Bereich](/screenshots/docs/fold-all.png "Alles einklappen klappt jeden Bereich ein; die Symbole in der Randspalte öffnen sie einzeln.")

**Ebene *n* einklappen** klappt alles auf dieser Verschachtelungstiefe ein, wie
`Ctrl+K Ctrl+1..7` in VS Code. **Rekursiv einklappen** klappt den Bereich am Cursor *und*
alles darin Verschachtelte ein, und rekursives Ausklappen zeigt den ganzen Teilbaum.
Die drei Befehle **Zu … Faltung** bewegen den Cursor zum Kopf einer Faltung und machen ihn
vorher sichtbar, falls er verborgen ist. Keiner davon hat eine Standardtaste; belegen Sie sie unter
Einstellungen → Tastenbelegungen.

### Eigene Faltungen

**Faltung aus Auswahl erstellen** legt einen Faltbereich aus den Zeilen an, die Sie gewählt haben, ohne
syntaktische Grundlage. Anders als ein erkannter Bereich, der beim Tippen aus dem Text neu berechnet
wird, wird ein manueller Bereich durch Ihre Änderungen hindurch verfolgt, und er **bleibt über
Neustarts erhalten**, zusammen mit dem Rest Ihrer Sitzung. **Manuelle Faltbereiche entfernen** löscht
sie für die Datei, nach einer Rückfrage; der Text selbst ändert sich nicht.

**Alle Blockkommentare einklappen** und **Alle `#region`-Markierungen einklappen** klappen genau
diese ein. Erkannt werden die Markierungsfamilien `//#region`, `//region`, `#region`,
`# region`, `#pragma region`, `<!-- #region -->` und `--region`; Markdown und
Markwhen sind ausgenommen, da `# region` dort eine gültige Überschrift ist.
**Alles außer Cursor einklappen** klappt alles ein außer dem Block, in dem Sie sich befinden. Alles
einklappen, Alles ausklappen und die anderen lassen den Cursor, wo er war, oder setzen ihn auf die
Faltung, die ihn jetzt verbirgt.

All diese **vereinigen sich** mit den Faltungen, die Editora erkennt, und mit allen, die ein Sprachserver
meldet, statt sie zu ersetzen.

Wo ein [Sprachserver](/docs/lsp-editing#folding-and-selection) läuft, stammen die Faltbereiche
vom Server statt aus der Suche nach Klammern und Einrückung, sodass
Import-Blöcke und Javadoc als einzelne Bereiche gefaltet werden. Eingeklappte Bereiche werden je
Datei gespeichert und mit Ihrer Sitzung wiederhergestellt.

## Zurück und vorwärts

Springen Sie umher und gehen Sie mit **Gehe zu: Zurück**
(`nav.back`) und **Gehe zu: Vorwärts** (`nav.forward`) durch Ihren Navigationsverlauf, wie mit Zurück/Vorwärts
im Browser, nur für den Cursor.

| Tastenbelegung | Zurück | Vorwärts |
| --- | --- | --- |
| Emacs | `M-,` | `C-M-,` |
| CUA | `Ctrl+Alt+Left` (`Cmd+[` unter macOS) | `Ctrl+Alt+Right` (`Cmd+]` unter macOS) |
| Sublime | `Alt+-` (`Ctrl+-` unter macOS) | `Alt+Shift+-` (`Ctrl+Shift+-` unter macOS) |
| VS Code | `Ctrl+Alt+-` (`Ctrl+-` unter macOS) | `Ctrl+Shift+-` |
| IntelliJ | `Ctrl+Alt+Left` (`Option+Cmd+Left` oder `Cmd+[` unter macOS) | `Ctrl+Alt+Right` (`Option+Cmd+Right` oder `Cmd+]` unter macOS) |

### Zuletzt besuchte Stellen

**Gehe zu: Zuletzt besuchte Stellen…** (`nav.recentLocations`) listet die Spur der Sitzung
mit der neuesten zuerst auf, wobei jede Zeile **die Zeile zeigt, auf der Sie waren**. Eine Stelle wie
`Foo.java:214` sagt nichts darüber, warum Sie dort waren, der Text der Zeile
meistens schon.

Es liest dieselbe Spur, die Zurück abläuft, statt ein zweites Protokoll zu führen, sodass das
Auswahlfenster und Zurück nie uneins darüber sein können, wo Sie gewesen sind.

Das Auswahlfenster bietet auch eine **Vorschau**: Die hervorgehobene Zeile wird im Editor gezeigt, während die
Auswahl wandert, und das Schließen des Auswahlfensters stellt alles wieder her, wie es war.
Ohne diese Wiederherstellung würden Sie nach dem Durchgehen einer Liste mit den Pfeiltasten und Escape
dort landen, wo der Cursor gerade stehen blieb. Die Vorschau navigiert, ohne den Fokus zu übernehmen und ohne
Verlauf aufzuzeichnen, sodass das Durchblättern eines Auswahlfensters nicht selbst zu etwas wird, zu dem man zurücknavigiert,
und eine Stelle, deren Datei nicht offen ist, landet im
[Vorschau-Tab](/docs/code-navigation#preview-tabs), sodass eine Liste von zwanzig Stellen
einen Tab kostet statt zwanzig.

## AceJump

`M-g j` beschriftet jedes sichtbare Vorkommen des nächsten Zeichens, das Sie tippen. Tippen Sie eine
Beschriftung, um den Cursor dorthin springen zu lassen. **Esc** oder `C-g` bricht ab. Es ist der schnellste Weg,
den Cursor zu etwas zu bewegen, das Sie sehen können. Der **Zeilenmodus** (`nav.aceJumpLine`,
`M-g S-l`) beschriftet jede sichtbare Zeile, sodass Sie direkt zu einer springen können.

## Zwischen dem Editor und den Werkzeugfenstern

**Fenster: Anderes** (`window.other`) bewegt die Tastatur vom Editor zum
nächsten offenen Werkzeugfenster und reihum wieder zum Editor. **Fenster: Anderes,
rückwärts** (`window.otherReverse`) geht in die andere Richtung. Jede Tastenbelegung belegt beide,
und beide stehen im Menü **Fenster**:

| Tastenbelegung | Anderes | Anderes, rückwärts |
| --- | --- | --- |
| Emacs | `C-x o` | `C-x S-o` |
| CUA, Sublime, VS Code, IntelliJ | `Alt+Page Down` (`Option+Page Down` unter macOS) | `Alt+Page Up` (`Option+Page Up` unter macOS) |

## Werkzeugfenster schließen

`M-g` schließt ein fokussiertes Werkzeugfenster (jedes beliebige) und gibt den Fokus an den
Editor zurück. *Ansicht: Aktuelles Werkzeugfenster schließen* (`view.closeFocusedToolWindow`,
`C-x 0`) tut dasselbe als regulärer Befehl.
