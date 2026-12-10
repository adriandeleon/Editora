---
title: Markdown, Mermaid & Vorschau
description: "Die Live-Vorschau für Markdown, Formatierungsbefehle, Wiki-Links, Linting, LaTeX-Mathematik, Mermaid und der Export als PDF, HTML, Word oder OpenDocument."
source: f4bb37411445
---

Editora stellt Markdown nativ dar (ohne eingebetteten Browser) und gibt Markdown-Dateien
obendrein einen vollständigen Satz an Bearbeitungshilfen. Dateien mit den Endungen `.md`, `.markdown`, `.mdown`,
`.mkd`, `.mkdn`, `.mdwn`, `.mdx`, `.Rmd` und `.qmd` öffnen sich alle als Markdown.

Diese Seite behandelt die [Vorschau](#live-preview), das [Bearbeiten](#editing),
[Tabellen](#tables), das [Formatieren](#formatting),
[Vervollständigung und Navigation](#completion-and-navigation),
[Links, Wiki-Links und Rückverweise](#links-wiki-links-and-backlinks),
das [Linting](#linting-math-and-editing-aids), [Mermaid](#mermaid-diagrams),
den [Export](#export-and-print) und die [Einstellungen](#settings).

## Live-Vorschau

Markdown-Dateien bekommen eine Ansicht mit drei Modi wie in IntelliJ, über ein schwebendes Bedienelement
oben rechts im Editor:

- **Editor**: nur der Quelltext.
- **Geteilt**: links der Quelltext, rechts die Vorschau.
- **Vorschau**: nur die gerenderte Seite.

![Eine Markdown-Datei in der geteilten Ansicht: links der Quelltext und rechts die gerenderte Vorschau mit einer Überschrift, einer Aufgabenliste, einer Tabelle und einem Codeblock, oben rechts das Bedienelement Editor / Geteilt / Vorschau](/screenshots/docs/markdown-preview.png "Geteilte Ansicht: links der Quelltext, rechts die Live-Vorschau.")

Eine Datei öffnet sich in der Ansicht, in der sie zuletzt gezeigt wurde. Eine Datei ohne gemerkte Ansicht
und ein neuer, unbenannter Markdown-Puffer öffnen sich in der Standardansicht, die unter
**Einstellungen → Markdown** festgelegt ist (*Markdown-Dateien öffnen in*, standardmäßig Editor).

In der geteilten Ansicht bleiben beide Bereiche beim Scrollen in einem von ihnen auf demselben Block (schalten Sie
das mit *Ansicht: Scroll-Synchronisierung der Markdown-Vorschau umschalten* aus), und der Block, der
den Cursor enthält, ist in der Vorschau markiert. Der Wechsel zur Vorschau öffnet die Seite an
der Stelle, an der Sie bearbeitet haben. Der Zoom und die Position des Trenners der geteilten Ansicht werden
je Datei gemerkt.

Die Vorschau baut auf CommonMark + GFM auf und will GitHub entsprechen: echte
Kontrollkästchen in Aufgabenlisten, Inline-Code als Pillen, unterstrichene Überschriften, Tabellen und Bilder
(lokal und aus dem Web, einschließlich SVG-Badges; siehe [Bilder aus dem Web](#remote-images)).
Sie aktualisiert sich live beim Tippen, folgt
dem aktiven Design oder ihrem eigenen Hell/Dunkel-Umschalter und merkt sich ihren Modus je Datei.
Eine Bearbeitung baut nur den Block neu auf, den sie berührt, und ein langes Dokument wird
Stück für Stück aufgebaut.

Über GFM hinaus stellt sie auch dar:

- **YAML-Front-Matter**, als Tabelle oben. *Front Matter in der Vorschau
  ausblenden* lässt es weg, auch aus Ausdrucken.
- **GitHub-Hinweisblöcke**: `> [!NOTE]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]` und
  `[!CAUTION]` als farbige Kästen mit Titel.
- **Fußnoten**, nummeriert und in beide Richtungen verlinkt, einschließlich Inline-Fußnoten
  (`^[…]`).
- **Emoji-Kurzcodes** (`:rocket:`), Text mit `==highlight==`, `^superscript^`,
  `~subscript~` und `++inserted++`. Ein einzelnes Tilde-Paar, das am Wort davor
  hängt, ist eine Tiefstellung (`H~2~O`); frei stehend ist `~struck~`
  durchgestrichen, ebenso `~~struck~~`.
- **Definitionslisten** und **Überschriften-Anker**.
- **LaTeX-Mathematik** (siehe [LaTeX-Mathematik](#latex-math)) und **Mermaid**-Diagramme (siehe
  [Mermaid-Diagramme](#mermaid-diagrams)).
- **Eine sichere Teilmenge von HTML**: `<br>`, `<kbd>`, `<sub>` / `<sup>`, `<b>`, `<i>`,
  `<em>`, `<strong>`, `<code>`, `<a>`, `<img>`, `<details>` / `<summary>` und
  `align="center"`.

Codeblöcke zeigen ihre Sprache und scrollen seitwärts, statt umzubrechen, ebenso
breite Tabellen. Zeigen Sie auf einen umzäunten oder eingerückten Codeblock, erscheint eine Kopierschaltfläche
in seiner oberen rechten Ecke, neben der Sprache: Ein Klick kopiert den Code des Blocks,
und ein Häkchen bestätigt es. Ein Codeblock ` ```console ` oder ` ```shell-session ` wird als Terminalsitzung
gezeigt: Der Prompt (`$ `, `# `, `user@host:~$ `, `(venv) $ `) ist gedämpft, der
Befehl danach wird als Shell hervorgehoben, und die ausgegebenen Zeilen bleiben schlicht. Ein fehlendes Bild zeigt seinen Alternativtext, und ein lokales Bild, das sich
auf der Festplatte ändert, wird neu geladen. Ein leeres Dokument meldet *Noch nichts für die Vorschau*. Das
Werkzeugfenster Struktur zeigt die Überschriftengliederung `#`…`######` des Dokuments zur schnellen
Navigation.

Eine Markdown-Datei mit mehr als 2 Millionen Zeichen, die außerdem im
[Modus für große Dateien](/docs/troubleshooting#performance) geöffnet wurde, ist zu viel, als dass die Vorschau jeder
Bearbeitung folgen könnte: Ein Streifen sagt das, und seine Schaltfläche **Aktualisieren** (`preview.refresh`) stellt
sie erneut dar. Bis zu 2 Millionen Zeichen bleibt die Vorschau live, selbst im Modus für große
Dateien (ein eingefügtes `data:`-Bild kann eine Zeile lang genug dafür machen).

Die Vorschau begrenzt Tabellenzellen sowie die Verschachtelung von Blöcken und Inline-Elementen. Text, der über die
Grenze hinaus verschachtelt ist, erscheint als reiner Text. Eine Tabelle über der **Tabellengrenze** (eine Tabelle von 2,3 MB
erreicht sie) wird in der Vorschau gemeldet, statt sie leer zu lassen.

### In der Vorschau arbeiten

Zoomen Sie mit dem Bedienelement `−` / `+` oder mit Ctrl+Mausrad. Im Vorschaumodus scrollen **Space** /
**PageDown** und **Backspace** / **PageUp** die Seite. Die Hell/Dunkel-Schaltfläche der Vorschau
wechselt vom Folgen des App-Designs zum jeweils anderen Design, dann zum
festgehaltenen eigenen Design der App und dann zurück zum Folgen.

Ein **Link in der Vorschau ist anklickbar** und zeigt einen Handcursor. `http`-, `https`-
und `mailto`-Links öffnen sich in Ihrem Systembrowser oder E-Mail-Programm; ein relativer oder
`file:`-Link öffnet sich in Editora, wenn er auf eine Datei im Projekt oder im Ordner des
Dokuments zeigt; `#heading`-, `other.md#heading`-, Referenz- und Wiki-Links springen
zu ihrem Ziel (siehe [Links folgen](#following-links)). Jeder andere Link wird
mit einer Statusmeldung abgelehnt. Ein Rechtsklick auf einen Link öffnet ihn nie.

- **Aufgaben-Kontrollkästchen** lassen sich anklicken, um den Eintrag im Quelltext ab- oder anzuhaken.
- **Ein Bild oder Diagramm** öffnet sich vergrößert per Klick, mit **Größer anzeigen** im
  Kontextmenü oder mit Enter oder Space, wenn es den Tastaturfokus hat. Esc
  schließt es.
- **Tab** wandert durch die Links und Bilder der Seite.
- **Suchen** durchsucht den gerenderten Text, wenn nur die Vorschau zu sehen ist, mit denselben
  Optionen für Groß-/Kleinschreibung, ganze Wörter und reguläre Ausdrücke wie im Editor.
- **Zur Quelle gehen**: Doppelklicken Sie neben den Text eines Blocks (oder
  Ctrl/Cmd+Doppelklick irgendwo darauf) oder wählen Sie **Zur Quellzeile gehen** im
  Kontextmenü, und der Cursor des Editors landet in der Zeile, aus der der Block stammt.

Solange nur die Vorschau zu sehen ist, werden Bearbeitungsbefehle mit einer Statusmeldung
abgelehnt, statt den verborgenen Quelltext zu ändern; wechseln Sie zum Bearbeiten zu Editor oder Geteilt.

### Auswählen und kopieren

Text in der Vorschau lässt sich wie Text in einem Dokument auswählen: Ziehen, Doppelklick auf ein Wort,
Dreifachklick auf einen Block, Shift-Klick, Shift+Pfeiltasten und Alles auswählen funktionieren über
Absätze, Überschriften, Listen, Tabellen, Codeblöcke und Hinweisblöcke hinweg. Kopieren legt sowohl reinen
Text als auch formatiertes HTML in die Zwischenablage, sodass das Einfügen in eine Textverarbeitung oder
eine E-Mail die Formatierung behält.

Das Kontextmenü bietet **Kopieren** (wenn es eine Auswahl gibt), **Alles kopieren**,
**Alles auswählen**, **Zur Quellzeile gehen**, **Größer anzeigen** (auf einem Bild), **Linkadresse
kopieren** (auf einem Link), **Codeblock kopieren** (auf einem Codeblock) und **Als
HTML kopieren**, dann die Exporte und **Drucken…**.

| Aktion | Befehl |
| --- | --- |
| Die Auswahl oder die ganze gerenderte Seite als formatierten Text kopieren | `preview.copy` |
| Die gerenderte Seite als HTML-Markup kopieren | `preview.copyHtml` |
| Den ganzen gerenderten Text kopieren | `preview.copyAll` |
| Den Codeblock oder Link kopieren, in dem die Auswahl beginnt | `preview.copyCode` / `preview.copyLink` |
| Das Bild oder Diagramm, in dem die Auswahl liegt, in voller Größe zeigen | `preview.enlarge` |
| Den Cursor des Editors zur Quelle der Auswahl bewegen | `preview.goToSource` |

### Vorschau an der Seite oder in einem Tab

Die Vorschau kann auch in einem eigenen Tab leben:

| Aktion | Befehl |
| --- | --- |
| Einen Vorschau-Tab in der nächsten Editorgruppe öffnen | `view.markdownPreviewToSide` |
| Einen Vorschau-Tab in dieser Editorgruppe öffnen | `view.markdownPreviewTab` |
| Den Vorschau-Tab an seine Datei binden oder ihn wieder folgen lassen | `view.toggleMarkdownPreviewLock` |

Ein Vorschau-Tab folgt der aktiven Markdown-Datei (seine Kopfzeile zeigt *Folgt*),
bis Sie ihn an die Datei binden, die er zeigt (*Gebunden*). *Markdown: Vorschau an der
Seite öffnen* steht auch im Menü **Ansicht**.

### Bilder aus dem Web

**Bilder aus dem Web in der Vorschau laden** unter Einstellungen → Markdown legt fest, was
mit Bildern aus dem Web geschieht:

- **Immer** lädt sie.
- **Für jedes Dokument fragen** (die Vorgabe) lädt nichts, wenn sich ein Dokument
  öffnet; eine Leiste oben in der Vorschau sagt, dass das Dokument Bilder aus dem Web enthält,
  und bietet **Laden** an. Eine README aus einem Repository, das Sie gerade geklont haben, kann so
  kein Tracking-Bild abrufen, sobald Sie sie in der Vorschau ansehen.
- **Nie** zeigt ihren Alternativtext und lädt nichts.

*Markdown: Laden von Bildern aus dem Web festlegen…* wählt eine der drei, und *Ansicht: Bilder aus dem Web
in der Markdown-Vorschau umschalten* wechselt zwischen Immer und Nie.

## Die Formatleiste

Wählen Sie Text in einer Markdown-Datei aus, erscheint eine kleine Formatleiste über der
Auswahl mit Fett, Kursiv, Durchgestrichen, Inline-Code, Link, Aufzählung,
nummerierter Liste und Aufgabenliste, Zitatblock, Tabelle einfügen und einer Auswahl der Überschriftenebene.
Die Leiste zeigt die aktuelle Überschriftenebene und welche Stile aktiv sind, und ihre
Tooltips nennen das Tastenkürzel jedes Befehls, wenn die Tastenbelegung eines hat. Dieselben
Aktionen sind Befehle mit Tastenkürzeln aus Emacs’ `markdown-mode`:

![Eine Markdown-Datei mit drei ausgewählten Wörtern und der Formatleiste darüber: Fett, Kursiv, Durchgestrichen, Code, Link, Aufzählung, nummerierte Liste und Aufgabenliste, Zitatblock, Tabelle und eine Auswahl der Überschriftenebene mit der Anzeige Normal](/screenshots/docs/markdown-format-bar.png "Text auswählen, und die Formatleiste erscheint darüber.")

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Fett / kursiv / durchgestrichen / Code | `markdown.bold` … | `C-c C-s b` / `i` / `s` / `c` |
| Aufzählung | `markdown.bulletList` | `C-c C-s u` |
| Link einfügen | `markdown.link` | `C-c C-a l` |
| Überschrift höher- / tieferstufen | `markdown.headingPromote` / `Demote` | `C-c C-h p` / `d` |
| Link unter dem Cursor öffnen | `markdown.openLink` | `C-c C-o` |
| Tabelle neu formatieren | `markdown.reflowTable` | `C-c C-s t` |

Ohne Auswahl schalten Fett und Kursiv das Wort unter dem Cursor um. Listen und
Zitate werden bei Enter automatisch fortgesetzt. Ctrl/Cmd-Klick öffnet einen Link.
Die Formatleiste lässt sich unter **Einstellungen → Markdown → Bearbeitung** ausschalten (oder mit
`markdown.toggleFormatBar`).

Sie können auch ein **Inhaltsverzeichnis** (`markdown.toc`) und eine **Aufgabenliste**
(`markdown.taskList`, `C-c C-s k`) einfügen.

## Bearbeiten

### Bearbeitungsbefehle

Diese stehen in der Palette und im Untermenü **Markdown** des Kontextmenüs
des Editors. Markdown-Befehle lassen den Cursor, wo er war, statt
auszuwählen, was sie geändert haben, und bei mehreren Cursorn fassen sie diese zu einem zusammen und
sagen das.

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Eine nummerierte Liste umschalten | `markdown.orderedList` | (Palette) |
| Einen Zitatblock umschalten | `markdown.blockquote` | (Palette) |
| Die Zeilen in einen umzäunten Codeblock einschließen oder einen auflösen | `markdown.codeFence` | (Palette) |
| Die Aufgabeneinträge ab- oder anhaken | `markdown.toggleTaskDone` | (Palette) |
| Eine nummerierte Liste wieder fortlaufend nummerieren | `markdown.renumberList` | (Palette) |
| Einen Fußnotenverweis und seine Definition einfügen | `markdown.insertFootnote` | (Palette) |
| Das heutige Datum einfügen (JJJJ-MM-TT) | `markdown.insertDate` | (Palette) |
| Eine horizontale Linie einfügen | `markdown.insertHorizontalRule` | (Palette) |
| Ein Bild wählen, in den Asset-Ordner kopieren und verlinken | `markdown.insertImage` | (Palette) |
| HTML oder Tabellenkalkulationszellen als Markdown einfügen | `markdown.pasteAsMarkdown` | (Palette) |

Ein Überschriftenbefehl auf einer Listen- oder Zitatzeile setzt die Überschrift hinter die Markierung,
und das Höherstufen einer H1 lässt sie eine H1.

### Listen, Zitate und Tippen

- **Tab** / **Shift-Tab** rücken einen Listeneintrag zusammen mit seinen
  Untereinträgen ein und aus.
- **Enter** setzt eine Liste oder ein Zitat fort; bei einem leeren verschachtelten Eintrag geht es eine
  Ebene nach außen, und in der leeren letzten Zeile einer Tabelle verlässt es die Tabelle.
- Eine nummerierte Liste wird nach Enter, einer verschobenen Zeile oder dem Löschen bzw.
  Ausschneiden und Einfügen ganzer Einträge neu nummeriert.
- `*` und `_` werden wie Backticks paarweise getippt, und das Tippen von `*`, `_` oder `~` über einer
  Auswahl umschließt sie.
- Mit eingeschalteter **Intelligenter Typografie** (Einstellungen → Markdown, standardmäßig aus) werden gerade
  Anführungszeichen, doppelte Bindestriche und drei Punkte beim Tippen von Fließtext zu typografischen Anführungszeichen, Gedankenstrichen und einer
  Ellipse.
- Listen und Zitatblöcke lassen sich wie andere Blöcke einklappen.

Auch der Quelltext selbst ist gestaltet: Setext-Überschriften, abgehakte und offene Aufgabenkästchen,
Durchgestrichenes, Zitate, Listenmarkierungen, Tabellen-Pipes, nackte URLs, Front Matter und
Inline-HTML bekommen jeweils eine eigene Farbe, und umzäunter Code wird nach seiner
Sprache hervorgehoben. Shell-Blöcke können als `sh`, `bash`, `zsh`, `shell` oder
`shellscript` markiert werden.

### Bilder und Einfügen

Fügen Sie ein Bild aus der Zwischenablage ein oder legen Sie Bilddateien auf einem gespeicherten Markdown-Puffer
ab, und die Datei wird in den Asset-Ordner des Dokuments geschrieben, mit eingefügtem
`![](…)`-Link. Der Ordner (standardmäßig `assets`, relativ zum
Dokument) und der Dateiname (`pasted-image`) werden unter **Einstellungen → Markdown →
Bearbeitung** festgelegt, wo sich auch einstellen lässt, dass bei jedem Einfügen nach dem Alternativtext gefragt wird. Ohne das ist der
Alternativtext der Name der Datei. Ein Bild, das aus dem eigenen Ordner des Dokuments abgelegt wird,
wird dort verlinkt, wo es liegt, statt kopiert zu werden.

Wenn ein Dokument gespeichert wird, wird ein in dieser Sitzung eingefügtes oder abgelegtes Bild, das
das Dokument nicht mehr erwähnt, in den Papierkorb verschoben (*Unbenutzte eingefügte Bilder beim Speichern in den
Papierkorb verschieben*, standardmäßig an).

Ein gewöhnliches Einfügen macht aus kopiertem HTML, das eine Tabelle, einen Link, eine Liste oder eine Überschrift enthält,
Markdown; *Markdown: Als Markdown einfügen* tut dasselbe für beliebiges HTML und für
Tabellenkalkulationszellen, einschließlich verbundener Zellen, verschachtelter Tabellen und Definitionslisten.
Enthält die Zwischenablage sowohl ein Bild als auch Text, fügt das Einfügen den Text ein.
Einen Weblink auf ein Dokument zu ziehen, fügt einen Link ein.

### Wortzahl und Schreibmaschinenmodus

Bei Markdown- und Textdateien zeigt die Statusleiste die **Wortzahl** und eine
geschätzte **Lesezeit** (bei 200 Wörtern pro Minute), oder die der Auswahl, wenn
es eine gibt. Schalten Sie das mit *Wortzahl in der Statusleiste anzeigen* unter
**Einstellungen → Editor → Anzeige** aus (oder mit `view.toggleStatusBarWordCount`).

Der **Schreibmaschinenmodus** (`view.toggleTypewriterMode`, dieselbe Einstellungsseite, standardmäßig
aus) hält die Zeile, in der Sie tippen, in der Mitte des Fensters.

## Tabellen

Die Bearbeitungsaktionen für Markdown liegen in einem einzigen Untermenü **Markdown** im
Kontextmenü des Editors, darin verschachtelt das Untermenü Tabelle.

Über das Neuformatieren der Formatleiste hinaus bearbeitet das Untermenü **Tabelle** des Kontextmenüs (und die
Palette) die Tabelle unter dem Cursor: eine Tabelle **einfügen**
(`markdown.insertTable`), Zeilen und Spalten **hinzufügen / löschen**
(`markdown.tableAddRow` / `tableAddColumn` / `tableDeleteRow` /
`tableDeleteColumn`), und Tab wechselt zwischen Zellen, wobei Enter eine Zeile hinzufügt. Die
Größenauswahl von *Tabelle: Einfügen…* öffnet sich am Cursor und funktioniert mit der Tastatur.
Einträge, die eine Tabelle brauchen, sind deaktiviert, wenn der Cursor nicht in einer steht, und ein Tabellenbefehl,
der nicht anwendbar ist, sagt warum.

![Die Abfrage Tabelle einfügen über einer Markdown-Datei, die nach einer Größe in Zeilen x Spalten fragt, mit eingetragenem 3x3 und den Schaltflächen Abbrechen und OK](/screenshots/docs/markdown-insert-table.png "Tabelle: Einfügen… fragt nach der Größe und baut die Tabelle am Cursor.")

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Eine Zeile oberhalb einfügen | `markdown.tableAddRowAbove` | (Palette) |
| Eine Spalte links einfügen | `markdown.tableAddColumnLeft` | (Palette) |
| Die Zeile nach oben / unten verschieben | `markdown.tableMoveRowUp` / `tableMoveRowDown` | (Palette) |
| Die Spalte nach links / rechts verschieben | `markdown.tableMoveColumnLeft` / `tableMoveColumnRight` | (Palette) |
| Die Zeilen nach der Spalte des Cursors sortieren | `markdown.tableSortAscending` / `tableSortDescending` | (Palette) |
| Die Spalte ausrichten | `markdown.tableAlignLeft` / `tableAlignCenter` / `tableAlignRight` | (Palette) |
| Die ganze Tabelle löschen | `markdown.tableDelete` | (Palette) |

Das Sortieren vergleicht Zahlen nach ihrem Wert. Tabellentasten lassen Codeblöcke in Ruhe, funktionieren in
Tabellen innerhalb eines Zitatblocks und richten Spalten mit CJK-Text aus.

Tabellen arbeiten mit CSV und Tabellenkalkulationen zusammen:

- Umwandeln **in CSV und aus CSV** (`markdown.tableToCsv` / `markdown.tableFromCsv`,
  Trennzeichen automatisch erkannt, Anführungszeichen nach RFC 4180).
- Die Tabelle als **CSV**-, **Excel-(`.xlsx`)** oder **ODF-(`.ods`)**-Datei exportieren
  (`markdown.tableExportCsv` / `tableExportExcel` / `tableExportOds`).

Siehe [CSV & TSV](/docs/csv) zum direkten Bearbeiten von Datendateien.

## Formatieren

*Markdown: Dokument formatieren* (`markdown.formatDocument`) gibt dem Dokument eine
einheitliche Form, ohne zu ändern, was es aussagt: Listenmarkierungen und Nummerierung,
Stil für Betonung und Fettdruck, ATX-Überschriften, Linienstil, Leerzeilen um Blöcke,
ausgerichtete Tabellen und kein Leerraum am Zeilenende. Code, Front Matter und HTML bleiben
genau so, wie sie geschrieben sind, und das Formatieren eines formatierten Dokuments ändert nichts.
*Markdown: Auswahl formatieren* (`markdown.formatSelection`) tut dasselbe für die
ausgewählten Zeilen oder die Zeile des Cursors.

*Markdown: Überschriftennummern hinzufügen/aktualisieren* (`markdown.numberHeadings`) schreibt
Abschnittsnummern (1., 1.1., …) in die Überschriften oder nummeriert sie neu; eine einzelne oberste
Überschrift ist der Titel und bleibt unnummeriert. *Markdown: Überschriftennummern entfernen*
(`markdown.removeHeadingNumbers`) nimmt sie wieder heraus.

*Markdown: Inhaltsverzeichnis einfügen/aktualisieren* (`markdown.toc`) fügt am Cursor ein Inhaltsverzeichnis
ein oder erzeugt den vorhandenen `<!-- toc -->`-Block neu. Seinen
Links kann man wie jedem anderen folgen. Einstellungen → Markdown → Bearbeitung legt fest, welche
Überschriftenebenen es aufführt, ob es den Dokumenttitel weglässt, ob es
nummeriert ist und ob es bei jedem Speichern aktualisiert wird.

## Vervollständigung und Navigation

Die Vervollständigung in Markdown bietet neben Wörtern aus dem Wörterbuch an:

- **Relative Pfade** nach `](`.
- **Überschriften-Anker** nach `#`, für dieses Dokument oder für eine andere Datei
  (`guide.md#`).
- **Referenzbezeichner** nach `[text][`.
- **Wiki-Notizen** nach `[[`, und ihre Überschriften nach `[[note#`.
- **Emoji** nach `:`.
- **Sprachen** nach einem öffnenden Code-Zaun, und **Mermaid-Schlüsselwörter** in einem
  Mermaid-Block.

Links im Dokumentations-Popup der Vervollständigung lassen sich folgen.

Der Datei-Breadcrumb zeigt den Pfad der Überschriften am Cursor, und *Projekt: Zu
Markdown-Überschrift gehen…* (`project.gotoMarkdownHeading`) durchsucht die Überschriften jeder
Markdown-Datei im Projekt und springt zu der, die Sie wählen.

## Links, Wiki-Links und Rückverweise

### Links folgen

*Markdown: Link öffnen* (`markdown.openLink`, `C-c C-o`), Ctrl/Cmd-Klick im
Quelltext und ein Klick in der Vorschau folgen:

- Web- und E-Mail-Links, im Browser oder E-Mail-Programm.
- Relativen Dateilinks, in Editora.
- `#heading`-Links innerhalb des Dokuments, `other.md#heading`-Links in eine andere
  Datei und Referenzlinks (`[text][label]`).
- Wiki-Links (siehe unten).

Der Sprung wird aufgezeichnet, sodass *Gehe zu: Zurück* zum Link zurückkehrt. Linkziele mit
Klammern oder in der Form `<…>` werden korrekt gelesen.

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Text und Adresse des Links bearbeiten oder die Auswahl zu einem Link machen | `markdown.editLink` | (Palette) |
| Den Link durch seinen Text ersetzen | `markdown.removeLink` | (Palette) |
| Einen Inline-Link in einen Referenzlink umwandeln | `markdown.linkToReference` | (Palette) |
| Einen Referenzlink in einen Inline-Link umwandeln | `markdown.linkToInline` | (Palette) |
| Einen Wiki-Link in einen Markdown-Link umwandeln und zurück | `markdown.convertWikiLink` | (Palette) |

### Wiki-Links

`[[note]]`, `[[note|label]]`, `[[note#heading]]` und `![[image.png]]` sind Links,
in der Vorschau und in jedem Export. Ein Name findet:

1. Mit einem Ordner darin (`[[guides/setup]]`) diesen Pfad, relativ zum
   Ordner des Dokuments oder sonst zum Projektstamm.
2. Andernfalls die Datei dieses Namens neben dem Dokument oder sonst die einzige Datei
   dieses Namens im Projekt. Zwei Kandidaten machen den Link mehrdeutig, und er
   führt nirgendwohin.

Namen ignorieren Groß- und Kleinschreibung, und die Endung einer Markdown-Datei ist optional. Wiki-Links lassen sich
aus dem Quelltext und der Vorschau folgen, werden nach `[[` vervollständigt, werden umgeschrieben,
wenn eine Notiz umbenannt wird, und vom Lint geprüft (`LINK003`). Schalten Sie sie mit
**Wiki-Verweise** unter Einstellungen → Markdown aus (oder mit *Ansicht: Markdown-Wiki-Verweise umschalten*).

### Rückverweise

Das Werkzeugfenster **Rückverweise** (`markdown.showBacklinks` oder *Werkzeugfenster:
Rückverweise*) listet jeden Link in den Markdown-Dateien des Projekts auf, der auf die
aktive Datei zeigt, nach Datei gruppiert.

![ideas.md geöffnet mit dem Werkzeugfenster Rückverweise darunter: 6 Links auf diese Datei, gruppiert unter archive/old-plan.md und index.md, jeweils mit Zeilennummer und Linktext](/screenshots/docs/markdown-backlinks.png "Das Fenster Rückverweise listet jede Notiz auf, die auf die geöffnete verlinkt.")

### Wenn eine Datei umbenannt oder verschoben wird

Das Umbenennen oder Verschieben einer Datei im Projekt bietet an, die Markdown-Links zu aktualisieren, die
auf sie zeigen, sowie die eigenen relativen Links eines verschobenen Dokuments. Inline- und Referenzlinks,
HTML-Pfade in `src` / `href` und Wiki-Links werden alle umgeschrieben. *Verweise aktualisieren,
wenn eine Datei umbenannt oder verschoben wird* unter Einstellungen → Markdown wählt **Jedes Mal fragen**
(die Vorgabe), **Immer** oder **Nie**.

Editora führt einen Index der Links des Projekts, solange es geöffnet ist, sodass die Aktualisierung
nicht jede Datei neu einliest. Eine Datei, die nicht geöffnet ist, bekommt einen Eintrag im lokalen Verlauf
(*Vor Link-Aktualisierung*), bevor sie geändert wird, und eine Datei, die in einem anderen Fenster geöffnet ist, wird über dieses
Fenster geändert, als ein einziger Rückgängig-Schritt.

## Linting, Mathematik und Bearbeitungshilfen

- **Linting**: ein breiter Ausschnitt des markdownlint-Regelsatzes plus drei Regeln von
  Editora selbst erscheint als Wellenlinien im Text mit Meldungen beim Darüberfahren, **Streifen in Bildlaufleiste und
  Minimap**, einer Anzahl der Probleme in der Statusleiste und einem Werkzeugfenster **Markdown-Lint**.
  **Automatische Korrektur** (`markdownLint.fix`) behebt die sicher mechanisch lösbaren
  Probleme in einer einzigen, rückgängig machbaren Bearbeitung und meldet, wie viele sie behoben hat und wie viele eine
  manuelle Änderung brauchen. Einzelne Regeln schalten Sie unter *Einstellungen → Markdown →
  Linting* aus oder mit
  `markdownLint.toggleRule`, mit Inline-Kommentaren `<!-- markdownlint-disable -->`
  oder über eine markdownlint-Konfiguration im Projekt. Standardmäßig an; umschalten mit *Ansicht: Markdown-Lint
  umschalten*.
- **LaTeX-Mathematik**: siehe [LaTeX-Mathematik](#latex-math) weiter unten.
- **Bilder einfügen und per Ziehen ablegen**: siehe [Bilder und Einfügen](#images-and-pasting).
- **Intelligentes Einfügen von Links**: Fügen Sie eine URL über einer Auswahl ein, um sie als
  `[selection](url)` zu umschließen.
- **Tabellen bearbeiten**: **Tab** / **Shift-Tab** wechseln zwischen den Zellen einer Pipe-Tabelle, und
  **Enter** in der letzten Zeile fügt eine Zeile hinzu, wobei die Tabelle laufend neu formatiert wird.

![lint.md mit Wellenlinien unter den absichtlichen Problemen und dem Werkzeugfenster Markdown-Lint darunter: lint.md 18 Probleme, dann Zeilen wie Ln 1:1 MD041 First line in a file should be a top-level heading und Ln 6:1 MD001 Heading levels should increment by one level at a time; die Statusleiste zählt 18 Lint-Probleme](/screenshots/docs/markdown-lint.png "Lint-Probleme als Wellenlinien, eine Anzahl in der Statusleiste und das Fenster Markdown-Lint mit der Regel hinter jedem Problem.")

### Lint-Regeln

| Regel | Prüft | Regel | Prüft |
| --- | --- | --- | --- |
| MD001 | Überschriftenebenen steigen um eins | MD031 | Umzäunter Code von Leerzeilen umgeben |
| MD003 | Überschriftenstil | MD032 | Listen von Leerzeilen umgeben ✎ |
| MD004 | Stil der Markierung ungeordneter Listen ✎ | MD033 | Kein Inline-HTML (aus) |
| MD005 | Einheitliche Einrückung von Listeneinträgen | MD034 | Keine nackten URLs oder E-Mail-Adressen |
| MD007 | Einrückung verschachtelter ungeordneter Listen | MD035 | Stil horizontaler Linien ✎ |
| MD009 | Leerraum am Zeilenende ✎ | MD036 | Keine Betonung als Überschrift |
| MD010 | Harte Tabulatoren ✎ | MD037 | Keine Leerzeichen innerhalb von Betonungszeichen ✎ |
| MD011 | Keine umgekehrte Link-Syntax ✎ | MD038 | Keine Leerzeichen innerhalb von Code-Spans ✎ |
| MD012 | Mehrere aufeinanderfolgende Leerzeilen ✎ | MD039 | Keine Leerzeichen innerhalb von Linktext ✎ |
| MD013 | Zeilenlänge (aus) | MD040 | Umzäunter Code sollte eine Sprache angeben |
| MD018 | Kein Leerzeichen nach der Überschriftenmarkierung ✎ | MD041 | Erste Zeile sollte eine Überschrift der obersten Ebene sein |
| MD019 | Mehrere Leerzeichen nach der Überschriftenmarkierung ✎ | MD042 | Keine leeren Links |
| MD022 | Überschriften von Leerzeilen umgeben | MD045 | Bilder haben Alternativtext |
| MD023 | Überschriften beginnen am Zeilenanfang ✎ | MD046 | Codeblock-Stil |
| MD024 | Keine doppelten Überschriften (unter Geschwistern) | MD047 | Datei sollte mit genau einem Zeilenumbruch enden ✎ |
| MD025 | Eine einzige Überschrift der obersten Ebene | MD048 | Stil der Code-Zäune |
| MD026 | Keine Satzzeichen am Ende einer Überschrift ✎ | MD049 | Betonungsstil ✎ |
| MD029 | Nummerierung geordneter Listen | MD050 | Fettdruckstil ✎ |
| MD030 | Leerzeichen nach Listenmarkierungen | MD051 | Link-Fragmente passen zu einer Überschrift |
| LINK001 | Die Datei eines relativen Links oder Bildes existiert | MD052 | Referenzlinks haben eine Definition |
| LINK002 | Die Überschrift eines Links existiert in der anderen Datei | MD053 | Referenzdefinitionen werden verwendet ✎ |
| LINK003 | Ein Wiki-Link führt zu einer Notiz | MD055 | Stil der Tabellen-Pipes |
| | | MD056 | Spaltenanzahl der Tabelle |
| | | MD058 | Tabellen von Leerzeilen umgeben ✎ |

✎ markiert die Regeln, die die automatische Korrektur beheben kann. MD013 und MD033 sind aus, bis Sie sie
einschalten. Die `LINK`-Regeln sind Editoras eigene. Ein `title:` im Front Matter zählt als die
Überschrift der obersten Ebene des Dokuments, wie in markdownlint. Das Lint und jede Korrektur lassen
Code (umzäunt, eingerückt oder in Listen und Zitaten verschachtelt), HTML-Blöcke und Kommentare
sowie YAML- oder TOML-Front-Matter genau so, wie sie geschrieben sind.

Jede Regel hat einen **Schweregrad** (standardmäßig Warnung, oder Fehler oder Hinweis), festgelegt neben
ihr unter Einstellungen → Markdown → Linting oder mit **Markdown-Lint: Schweregrad einer Regel
festlegen…** (`markdownLint.setRuleSeverity`). **Lint-Probleme beim Speichern beheben** wendet die sicheren
Korrekturen an, sobald eine Markdown-Datei gespeichert wird.

### Auf ein Problem reagieren

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Zum nächsten / vorherigen Problem gehen | `markdownLint.next` / `markdownLint.previous` | (Palette) |
| Das Problem am Cursor beheben | `markdownLint.fixAtCaret` | (Palette) |
| Die Probleme in den ausgewählten Zeilen beheben | `markdownLint.fixSelection` | (Palette) |
| Die Regel für diese Zeile deaktivieren (ein `disable-next-line`-Kommentar) | `markdownLint.disableLine` | (Palette) |
| Die Regel für diese Datei deaktivieren (ein `disable-file`-Kommentar) | `markdownLint.disableFile` | (Palette) |
| Die Regel in der markdownlint-Konfiguration des Projekts deaktivieren | `markdownLint.disableProject` | (Palette) |
| Die Regel in den Einstellungen ausschalten | `markdownLint.disableRule` | (Palette) |
| Die markdownlint-Dokumentation der Regel öffnen | `markdownLint.ruleHelp` | (Palette) |
| Jede Markdown-Datei des Projekts prüfen | `markdownLint.lintProject` | (Palette) |
| Die aktive Datei erneut prüfen | `markdownLint.refresh` | (Palette) |

Dieselben Aktionen stehen im Kontextmenü des Editors auf einem Problem und im
Werkzeugfenster **Markdown-Lint** (`tool.markdownLint`), das dem aktiven Tab folgt,
den Dateinamen zeigt, eine Schaltfläche **Beheben** hat und im Menü jeder Zeile **Kopieren**
anbietet. **Schwerwiegendste zuerst** (`markdownLint.toggleBySeverity`) listet Fehler
vor Warnungen und Hinweisen auf. Die Befehle `Markdown Lint: … Selected Issue`
(Beheben, Kopieren, Deaktivieren für seine Zeile, Datei oder das Projekt, Regeldokumentation öffnen) wirken
auf die dort ausgewählte Zeile. *Projekt prüfen* listet seine Ergebnisse nach Datei gruppiert auf. *Für dieses
Projekt deaktivieren* bietet an, eine Konfiguration anzulegen, wenn das Projekt keine hat, und bearbeitet JSON-,
YAML- und `.markdownlint-cli2`-Konfigurationen gleichermaßen. Wenn die Minimap angezeigt wird, tritt der
Streifen in der Bildlaufleiste zur Seite, da die Minimap dieselben Markierungen trägt.

### Projektkonfiguration

Die nächstgelegene `.markdownlint.jsonc`, `.markdownlint.json`, `.markdownlint.yaml`,
`.markdownlint.yml`, `.markdownlint-cli2.jsonc` oder `.markdownlint-cli2.yaml`,
gesucht bis zum Projekt- oder Git-Stamm, wird so gelesen, wie markdownlint sie liest:
Kommentare, YAML, Regel-Aliasse und -Tags, `extends` und die Optionen der Regeln,
die Editora implementiert. Eine Regel, die das Projekt einschaltet, gewinnt gegen das globale „aus“,
und die Karte Linting in den Einstellungen sagt, wenn eine Projektkonfiguration die Regelliste
ändert. Geöffnete Dateien werden erneut geprüft, wenn sich eine Konfigurationsdatei ändert; außerhalb eines Projekts wird die
Änderung bemerkt, wenn das Fenster wieder den Fokus erhält.

Die Inline-Kommentare `markdownlint-disable`, `enable`, `disable-line`,
`disable-next-line`, `disable-file`, `enable-file`, `capture`, `restore` und
`configure-file` werden beachtet und nennen eine Regel über ihren Code oder ihren Alias.

### LaTeX-Mathematik

Inline-Mathematik `$…$` und abgesetzte Mathematik `$$…$$` werden in der Vorschau (und in jedem Export)
über JLaTeXMath dargestellt, mit Begrenzerregeln wie bei GitHub, sodass Dollarbeträge im Fließtext und
Shell-Variablen wie `$HOME/bin:$PATH` unberührt bleiben. ```` ```math ````-Blöcke
und die Begrenzer `\(…\)` / `\[…\]` funktionieren ebenfalls, ein abgesetzter Block darf sich über
mehrere Zeilen erstrecken, und Mathematik in Code wird nie für eine Formel gehalten. Formeln werden
für das eigene helle oder dunkle Design der Vorschau gezeichnet. **Standardmäßig an**; umschalten unter
**Einstellungen → Markdown → Vorschau & PDF** (*LaTeX-Mathematik darstellen*) oder mit *Ansicht:
Mathematik-Darstellung umschalten* (`view.toggleMath`).

## Mermaid-Diagramme

Mermaid wird direkt im Text dargestellt. Ein umzäunter ` ```mermaid `-Block in Markdown wird in der Vorschau zu einem
Diagramm, und eigenständige `.mmd`-Dateien bekommen dieselbe Vorschau mit drei Modi.
In einem Mermaid-Block bietet die Vervollständigung Mermaid-Schlüsselwörter an, und Diagramme werden
für das eigene helle oder dunkle Design der Vorschau gezeichnet.

![Eine Mermaid-Flussdiagrammdatei in der geteilten Ansicht: links der Quelltext und rechts das gerenderte Flussdiagramm mit einem Entscheidungsknoten, der in Ja und Nein verzweigt](/screenshots/features/mermaid.png "Ein Mermaid-Flussdiagramm, in der Vorschau dargestellt.")

Mermaid ist **standardmäßig an** und schaltet sich über die Erkennung selbst frei, sodass es untätig bleibt, bis
der Befehl `mmdc` (mermaid-cli) gefunden wird. Installieren Sie ihn mit
`npm i -g @mermaid-js/mermaid-cli` (dafür braucht es Node.js) oder über die Schaltfläche
**Installieren…** in der App unter **Einstellungen → Mermaid** (`install.mermaidSupport`). Dieselbe
Seite enthält den Schalter und die zwei Werkzeugpfade: Ein leerer `mmdc`-Pfad löst
`mmdc` über Ihren `PATH` auf, und ein leerer `maid`-Pfad (der optionale Linter) führt ihn
als `npx -y @probelabs/maid` aus. Installieren Sie maid mit `npm i -g @probelabs/maid`.
Mit dieser Vorgabe findet Editora maid anhand seiner Dateien und führt nie `npx` aus, um nachzufragen,
da `npx` ein fehlendes Paket herunterladen würde. Es sucht nach einer globalen Installation
(neben dem in den Einstellungen festgelegten Node.js, `node` in Ihrem `PATH` oder Ihrem npm-Präfix),
einem `maid` in Ihrem `PATH`, das dieses Paket ist, und dem eigenen Cache von `npx`.
Ein eigener `maid`-Pfad wird zur Prüfung ausgeführt. Unter jedem Pfad sagt eine Zeile **Erkannt**,
ob das Werkzeug vorhanden ist, zum Beispiel
*mmdc: gefunden (/usr/local/bin/mmdc)* oder
*maid: gefunden (0.0.29 · /usr/local/lib/node_modules/@probelabs/maid)*. Ohne
maid werden Mermaid-Dateien nicht gelintet; Diagramme werden trotzdem dargestellt. Editora behält diese
Antwort, bis sich ein Pfad ändert; drücken Sie daher nach der Installation eines Werkzeugs in einem Terminal
**Erneut prüfen**.

`mmdc` steuert ein Headless-Chrome. Schlägt das Rendern mit *"Could not find
Chrome"* fehl, installieren Sie es einmalig mit
`npx puppeteer browsers install chrome-headless-shell`; der Installer in der App
erledigt das für Sie.

Das Rendern verwendet `mmdc` und wird je Diagramm zwischengespeichert; `.mmd`-Dateien bekommen ein Live-Linting,
das Fehler mit genauen Meldungen zu Zeile und Spalte unterstreicht. Exportieren Sie ein Diagramm
als SVG, PNG oder PDF mit `mermaid.export`.

## HTML-Live-Vorschau

Die Live-Vorschau von HTML-Dateien, die eine Seite in Ihrem Browser öffnet und sie beim Bearbeiten
neu lädt, ist auf der Seite [HTML](/docs/html-live-preview) beschrieben.

## Export und Druck

Exportieren Sie Code als PDF mit Syntaxhervorhebung oder die Markdown-/Mermaid-Vorschau als
reich formatiertes PDF mit Überschriften, Listen, Tabellen, Codeblöcken und Bildern als
nativer Vektortext. In der Palette sind das *Datei: Als PDF exportieren…* für den
Quelltext und *Datei: Vorschau als PDF exportieren…* für das formatierte Dokument, mit
*Datei: Drucken…* und *Datei: Vorschau drucken…* daneben. Sie können die Vorschau einer
Markdown-Datei auch als **eigenständige `.html`-Datei** exportieren, mit *Datei:
Vorschau als HTML exportieren…*, das das Ergebnis in einem neuen Tab öffnet, oder als **MS Word
(`.docx`)** und **OpenDocument-Text (`.odt`)** mit *Datei: Vorschau als
Word (.docx) exportieren…* und *Datei: Vorschau als OpenDocument (.odt) exportieren…*. Alle
stehen im Menü **Datei ▸ Exportieren**. Überschriften, Formatierung, Listen, Tabellen, Code, Mathematik,
Mermaid-Diagramme und Bilder werden alle übernommen. Oder drucken Sie beides, mit einer
seitenweisen Vorschau vorab (was Sie in der Vorschau sehen, wird gedruckt). PDFs und Ausdrucke
sind immer hell gestaltet, und alle Ausgaben werden außerhalb des UI-Threads erzeugt.

Der Titel des Dokuments, in der HTML-Seite und in den Word- und OpenDocument-Dateien, ist
das `title:` des Front Matter, sonst die erste Überschrift, sonst der Dateiname. Hinweisblöcke
sind farbig und mit Titel und Definitionslisten eingerückt, in PDF, Word und
OpenDocument gleichermaßen, und ein Wiki-Link wird als Link geschrieben.

**Die exportierte HTML-Seite** ist eigenständig: Sie bringt ihr Stylesheet mit, bettet
die lokalen Bilder des Dokuments ein (*Lokale Bilder in exportiertes HTML einbetten*; Bilder aus
dem Web bleiben Links), hebt Codeblöcke hervor (*Code im exportierten HTML hervorheben*),
zeichnet Mathematik als Bilder und Mermaid-Diagramme, wenn die Mermaid-CLI verfügbar ist, und
gibt jeder Überschrift einen Anker. Sie folgt der Hell/Dunkel-Einstellung des Lesers,
die Code-Hervorhebung eingeschlossen, und verbietet Skripte. Beide Einstellungen stehen unter
**Einstellungen → Markdown → HTML-Export** und sind standardmäßig an.

**Word-Dokumente** bekommen echte Überschriftenformatvorlagen, nummerierte Listen und Aufzählungen, Tabellenausrichtung,
eingebettete Bilder, funktionierende `#heading`-Links und einen Dokumenttitel.
**OpenDocument**-Dateien bekommen ebenfalls die Tabellenausrichtung. In beiden wird ein weicher Zeilenumbruch
als Leerzeichen geschrieben, sodass Absätze neu umbrechen.

Ein Markdown-PDF oder -Ausdruck enthält:

- **Tabellen** mit Fettdruck, Code und Links in den Zellen, ihrer Spaltenausrichtung,
  an ihren Inhalt angepassten Spalten und der auf jeder Seite wiederholten
  Kopfzeile.
- **Aufgabenlisten** mit ihren Kontrollkästchen, und `~~strikethrough~~` durchgestrichen.
- **Hervorhebung**, **Hochstellung** und **Tiefstellung** sowie **Emoji**, gezeichnet mit einer
  mitgelieferten einfarbigen Emoji-Schrift (Noto Emoji).
- **Umzäunten Code** in einer Festbreitenschrift, nach seiner Sprache syntaxgefärbt, mit
  jeder Zeile gedruckt, wie lang der Block auch ist.
- **Bilder**, einschließlich Badges innerhalb einer Textzeile, sowie Mathematik und Mermaid-Diagramme
  in der Größe des umgebenden Textes, statt auf eine Seite aufgeblasen.
  Ein Bild, das sich nicht laden lässt, druckt seinen Alternativtext.
- Im PDF **anklickbare Links** (Web-, E-Mail- und `#heading`-Links innerhalb des
  Dokuments), aus den Überschriften gebildete **Lesezeichen** sowie Titel, Ersteller und
  Datum. Auf Papier zeigt ein Link seine Adresse.

Befehle: `editor.exportPdf`, `preview.exportPdf`, `preview.exportHtml`,
`preview.exportDocx`, `preview.exportOdt`, `editor.print`, `preview.print`. Zeilennummern,
Syntaxhervorhebung, die Fußzeile sowie Seitengröße,
Ausrichtung und Ränder des PDF liegen unter **Einstellungen → Editor → Export & Druck**. Die
Druckvorschau, der Speichern-Dialog und worauf sich jede Einstellung bezieht, sind beschrieben in
[Drucken & PDF-Export](/docs/print-pdf).

### Lange Dokumente

Gedrucktes Markdown füllt jede Seite. Eine lange Liste, ein langes Zitat, ein langer Codeblock, eine lange Tabelle oder ein langer
Absatz beginnt auf der aktuellen Seite und setzt sich auf der nächsten fort, statt
auf eine neue Seite zu springen, und eine Überschrift bleibt bei dem Text, der ihr folgt.
Langer Inline-Code bricht um, statt über den Seitenrand hinauszulaufen. Eine Tabelle teilt sich zwischen
Zeilen und wiederholt ihre Kopfzeile.

Der Text bleibt Vektortext, statt als Bild zerschnitten zu werden, und ist daher auf
Papier gestochen scharf. Lange Abschnitte werden an Leerraum getrennt, und kein Wort wird zerteilt.

Ein Dokument, das größtenteils aus einer sehr langen Liste besteht, wird daher auf so vielen Seiten gedruckt,
wie sein Text braucht, in voller Größe. Nichts wird passend verkleinert außer einem einzelnen Block,
etwa einem übergroßen Bild, der sich nicht teilen lässt.

## Einstellungen

**Einstellungen → Markdown** hat vier Karten. Jede Einstellung ist auch ein Befehl in der Palette.

| Einstellung | Vorgabe | Befehl |
| --- | --- | --- |
| **Bearbeitung** | | |
| Formatleiste bei Textauswahl anzeigen | An | `markdown.toggleFormatBar` |
| Ordner für eingefügte Bilder | assets | `markdown.setAssetsFolder` |
| Dateiname für eingefügte Bilder | pasted-image | `markdown.setImageName` |
| Beim Einfügen eines Bildes nach dem Alternativtext fragen | Aus | `view.toggleMarkdownImageAltPrompt` |
| Unbenutzte eingefügte Bilder beim Speichern in den Papierkorb verschieben | An | `view.toggleMarkdownTrashUnusedImages` |
| Ebenen des Inhaltsverzeichnisses | 1–6 | *Markdown: Oberste Ebene des Inhaltsverzeichnisses festlegen…* / *Tiefste Ebene des Inhaltsverzeichnisses festlegen…* |
| Dokumenttitel im Inhaltsverzeichnis weglassen | Aus | `view.toggleMarkdownTocSkipTitle` |
| Inhaltsverzeichnis nummerieren | Aus | `view.toggleMarkdownTocOrdered` |
| Inhaltsverzeichnis beim Speichern aktualisieren | Aus | `view.toggleMarkdownTocOnSave` |
| Intelligente Typografie | Aus | `view.toggleMarkdownSmartTypography` |
| Wiki-Verweise | An | `view.toggleMarkdownWikiLinks` |
| Verweise aktualisieren, wenn eine Datei umbenannt oder verschoben wird | Jedes Mal fragen | `markdown.setUpdateLinksOnRename` |
| **Vorschau & PDF** | | |
| Markdown-Dateien öffnen in | Editor | `markdown.setDefaultViewMode` |
| Schriftgröße der Vorschau (Pixel; 0 ist die eingebaute Größe) | 0 | `markdown.setPreviewFontSize` |
| Textbreite der Vorschau (Pixel; 0 ist die eingebaute Breite) | 0 | `markdown.setPreviewWidth` |
| Editor und Vorschau gemeinsam scrollen | An | `view.toggleMarkdownScrollSync` |
| Front Matter in der Vorschau ausblenden | Aus | `view.toggleMarkdownFrontMatter` |
| Design der Vorschau (Folgt dem App-Design / Hell / Dunkel) | Folgt dem App-Design | `view.toggleMarkdownPreviewTheme` |
| Bilder aus dem Web in der Vorschau laden | Für jedes Dokument fragen | `markdown.setRemoteImagePolicy` |
| LaTeX-Mathematik darstellen ($…$, $$…$$) | An | `view.toggleMath` |
| **HTML-Export** | | |
| Lokale Bilder in exportiertes HTML einbetten | An | `view.toggleHtmlExportEmbedImages` |
| Code im exportierten HTML hervorheben | An | `view.toggleHtmlExportHighlightCode` |
| **Linting** | | |
| Markdown-Dateien prüfen | An | `view.toggleMarkdownLint` |
| Lint-Probleme beim Speichern beheben | Aus | `view.toggleMarkdownLintFixOnSave` |
| Jede Regel: an oder aus, und ihr Schweregrad | Siehe [Lint-Regeln](#lint-rules) | `markdownLint.toggleRule` |

Der Dateiname für eingefügte Bilder wird ohne Endung angegeben und darf `{name}`
(den Namen des Dokuments), `{date}` und `{time}` verwenden; eine Zahl wird angehängt, wenn der Name
vergeben ist. **Einstellungen → Editor → Anzeige** enthält *Wortzahl in der Statusleiste
anzeigen* (an) und *Schreibmaschinenmodus* (aus), die auch für Markdown gelten.
