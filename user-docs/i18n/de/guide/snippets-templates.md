---
title: Snippets & Vorlagen
description: "Erweitern Sie Standardcode mit Tabstopp-Snippets und legen Sie neue Dateien aus Vorlagen an."
source: 8aca0b1f1e29
---

Editora bietet zwei verwandte Wege, Standardcode nicht immer wieder neu zu tippen: **Snippets** für
Erweiterungen im Text und **Dateivorlagen** für ganze neue Dateien. Die beiden haben
unterschiedliche Syntaxen: Der Rumpf eines Snippets verwendet die Tabstopp-Syntax von VS Code / TextMate,
und der Rumpf einer Vorlage ist eine Datei mit benannten `${variable}`-Platzhaltern.

## Snippets

Tippen Sie einen Auslöser und drücken Sie **Tab**, oder wählen Sie aus der Liste **Snippet: Einfügen…**
(`C-c i`). Nach dem Erweitern gilt:

- Platzhalter sind vorausgewählt, sodass Sie sie überschreiben können.
- **Tab** / **Shift-Tab** wechseln zwischen den Feldern, und Spiegelungen werden live aktualisiert.
- Ein Auswahlfeld zeigt eine Dropdown-Liste.
- `$0` ist die Stelle, an der der Cursor landet, wenn Sie fertig sind.
- Jedes Feld ist umrandet, Spiegelungen sind unterstrichen, und die endgültige Cursorposition
  ist markiert. Die Statusleiste zeigt, wo Sie sind, etwa **Snippet 2/3**.
- **Esc**, ein Klick auf dieses Segment der Statusleiste oder **Snippet: Tabstopps verlassen**
  (`snippets.endSession`) verlässt die Felder und behält den Text. Den Cursor
  aus den Feldern herauszubewegen bewirkt dasselbe, sodass Tab wieder einrückt.

Rümpfe verwenden die Standardsyntax: `$1`, `${1:default}`, Spiegelungen (eine wiederholte
Nummer), `${1|a,b|}`-Auswahlen und [Variablen](#snippet-variables). Snippets werden
für 35 Sprachen mitgeliefert, dazu ein globaler Satz, der für jede Datei gilt. Der TypeScript-Satz
gilt auch für JSX- und TSX-Dateien.

![Die Auswahl „Snippet einfügen“ über einer Java-Datei: jeder Auslöser (main, psvm, cmain, class, interface, record, enum, sealed, package, import, ctor, method) mit seiner Beschreibung und einer Vorschau seines Rumpfs](/screenshots/docs/snippet-picker.png "Snippet: Einfügen… listet die Snippets für die Sprache der Datei auf, jedes mit seinem Auslöser und einer Vorschau.")

### Erweitern mit Tab

Ein Auslöser kann ein Wort sein (`fori`), ein Token mit Satzzeichen (`#include`) oder bis zu
drei Wörter (`else if`). Tab erweitert einen Auslöser nicht in einem Kommentar oder einem
String und nicht in einer CSV-/TSV-Datei; dort rückt es wie gewohnt ein. Ein Name, der direkt
nach einem `.` getippt wird, ist ein Member, kein Auslöser, sodass Tab nach `self.property`,
`re.match` oder `os.s` nie ein Snippet erweitert, in keiner Sprache.

In Markdown und reinem Text, wo Auslöser wie `code`, `link`, `bold` oder
`note` auch gewöhnliche Wörter sind, achtet Tab darauf, keinen mitten
in einem Satz zu erweitern:

- Ein Snippet, das einen eigenen Block bildet (eine Überschrift, ein Zitat oder Hinweis, eine Liste,
  eine Tabelle, ein umzäunter Block oder irgendetwas über mehrere Zeilen), wird nur erweitert, wenn sein
  Auslöser die Zeile beginnt, nach einer etwaigen Einrückung oder `>`-Zitatzeichen.
- Ein Auslöser, der nur aus Buchstaben besteht, wird nur erweitert, wenn er allein in seiner Zeile steht.
  Einer mit Ziffern oder Satzzeichen (`h2`, `;sig`) oder einer, der am
  Zeichen davor hängt (`(code`), wird überall erweitert.

Die Vervollständigungsliste bietet das Snippet auch mitten im Satz an, sodass Sie es dort
auswählen können.

Ein vollständig ausgetippter Auslöser hat Vorrang vor anderen Vervollständigungen. In Markdown und
reinem Text wird über ihm kein Wörterbuch- oder KI-Inline-Vorschlag angezeigt, sodass Tab
das Snippet erweitert. Mit einem Sprachserver ist das Snippet des Auslösers die erste
und hervorgehobene Zeile der Vervollständigungsliste, sodass Tab oder Enter es übernimmt.

Die mitgelieferten Snippets `date` und `time` sind gewöhnliche Wörter, sodass Tab allein sie
in Ruhe lässt. Sie werden in der Vervollständigungsliste und in der Liste **Snippet: Einfügen…**
angeboten, und in Markdown und reinem Text als Inline-Vorschlag am Ende einer
Zeile (`date → Current date (YYYY-MM-DD)`), den Tab übernimmt.

### Shell-Snippets

Die mitgelieferten Shell-Snippets richten sich nach dem Skript, in dem sie erweitert werden. In einem Skript, dessen
`#!`-Zeile eine POSIX-Shell ohne das `[[ ]]` von bash nennt (`sh`, `dash`, `ash` oder
`posh`), schreiben `if`, `elif`, `while` und `until` ihre Bedingung als `[ condition ]`
statt `[[ condition ]]`. Ohne `#!`-Zeile wird ein Skript als bash behandelt.

Zu den Auslösern gehören `if`, `elif` (auch `elseif`), `else`, `for_in`, `for_i`,
`while`, `until`, `case`, `function`, `arith` (auch `expr`, für `$(( … ))`),
`echo`, `read` und `break`. Das Snippet `case` setzt jedes `;;` auf die Ebene des
Rumpfs seines Eintrags, so wie der Editor eines einrückt, das Sie tippen.

Mehrere dieser Auslöser sind auch Shell-Schlüsselwörter. Daher schließt in einem Shell-Skript
**Enter** auf einer Zeile der Vervollständigungsliste, die nur das gerade getippte Wort wiederholt, die
Liste und beginnt eine neue Zeile: `else` tippen, kurz innehalten und dann Enter drücken
ergibt eine neue Zeile, nicht das Snippet `else`. **Tab** erweitert es weiterhin, und Enter
übernimmt weiterhin eine längere Zeile wie `elseif`.

**Einstellungen → Snippets → Snippets mit Tab erweitern** (standardmäßig an, auch **Ansicht:
Snippet-Erweiterung mit Tab umschalten**, `view.toggleSnippetTabExpansion`) schaltet das Erweitern mit Tab
ganz aus. Snippets kommen dann nur noch aus der Vervollständigungsliste und aus
**Snippet: Einfügen…**.

### Python-Snippets

Die mitgelieferten Python-Snippets decken die üblichen Anweisungen ab: `def` und `defs` (eine
Methode mit `self`), `deft` und `defst` (mit Rückgabetyp), `class`, `classd`
(mit Basisklasse) und `classi` (mit Docstring und `__init__`), `if`,
`elif`, `else`, `ifelse`, `ifmain` (der `if __name__ == "__main__":`-Wächter),
`for`, `forr` (über ein `range`), `while`, `with`, `try`, `trya`, `tryf` und
`tryef` (mit `else`- und `finally`-Blöcken), `except`, `exceptas`, `match`,
`case`, `casew` (der Platzhalter `case _:`), `lambda`, `property`, `import` und
`fromim`. Die `except`-Rümpfe werfen mit einem bloßen `raise` erneut, was den
ursprünglichen Traceback erhält. `#env` schreibt eine `#!/usr/bin/env python3`-Zeile, und `#cell`
und `#mark` schreiben `# %%`-Zellmarkierungen.

Einige schreiben ein Stück einer Zeile: `self` schreibt `self.`, `dunder` einen
Namen im Stil von `__init__` mit ausgewähltem Namen, `doc` einen Docstring, dessen schließende
Anführungszeichen in der nächsten Zeile stehen, und `##` einen einzeiligen, und `#ignore` einen `# pyright: ignore[]`-Kommentar
mit dem Cursor in den Klammern. Kein Python-Auslöser besteht aus einem einzigen Zeichen, sodass
Tab nach einem einzelnen `s` oder `#` einrückt.

Mehrere davon sind nach einem Schlüsselwort benannt (`try`, `if`, `for`). Wenn die
Vervollständigungsliste ein Snippet aufführt, das nur das getippte Wort wiederholt, beendet Enter die Zeile
wie gewohnt; drücken Sie Tab, um das Snippet zu erweitern.

### Java-Snippets

Die mitgelieferten Java-Snippets umfassen:

- **Deklarationen:** `class`, `interface`, `record` und `enum`, benannt nach der
  Datei, `sealed` (ein versiegeltes Interface mit zwei Record-Implementierungen),
  `package` (das Paket des Ordners unter `src/main/java` oder
  `src/test/java`), `import`, `ctor` (ein Konstruktor für die Klasse der Datei),
  `main` (auch `psvm`) und `cmain` (das `void main()` einer kompakten
  Quelldatei).
- **Methoden und Felder:** `method`, `static_method` und `field` (jeweils mit einer
  Auswahl des Zugriffsmodifizierers), `private_method`, `public_method`,
  `protected_method`, `private_static_method`, `public_static_method`,
  `private_field`, `protected_field`, `public_field`, `const` (auch `psf`, eine
  `static final`-Konstante) und `new`.
- **Ausgabe und Logging:** `sysout` (auch `sout`), `soutv` (ein Wert mit seinem
  Namen), `souf` (auch `printf`), `syserr` (auch `serr`), `ioprintln` (auch
  `iop`) und `ioreadln` für die IO-Klasse von JDK 25, `logger` (ein Feld vom Typ
  `System.Logger`, ohne Abhängigkeit) und `slf4j` (ein SLF4J-Logger-Feld mit seinen
  Imports).
- **Anweisungen:** `if`, `ifelse`, `ifnull` (auch `ifn`), `ifnotnull` (auch
  `inn`), `instanceof` (auch `inst`, mit einer Mustervariablen), `switch` (mit
  Pfeil-Cases), `switchexpr` (auch `sw`), `fori`, `forr` (rückwärts zählend),
  `foreach` (auch `iter`), `formap` (über die Einträge einer Map), `while`,
  `dowhile`, `try_catch`, `try_finally`, `try_resources` (auch `twr`), `throw`
  (auch `thr`) und `synchronized`.
- **Ausdrücke und Threads:** `lambda`, `stream` (eine Pipeline aus filter, map und toList),
  `textblock` (auch `tb`), `vthread` (startet einen virtuellen Thread) und
  `vexecutor` (ein Executor mit einem virtuellen Thread pro Aufgabe, der am Ende geschlossen wird).
- **JUnit 5:** `test`, `ptest` (ein parametrisierter Test), `beforeeach`,
  `aftereach` und `assertthrows`.

**Umgeben mit.** Wählen Sie ganze Zeilen aus und wählen Sie `if`, `ifelse`, `ifnull`,
`ifnotnull`, `fori`, `forr`, `foreach`, `while`, `dowhile`, `try_catch`,
`try_finally`, `try_resources` oder `synchronized`, und die Zeilen werden zum
Rumpf des Blocks, passend neu eingerückt. **Code ▸ Umgeben mit…**
(`snippets.surround`; Ctrl+Alt+T, ⌥⌘T unter macOS, in der IntelliJ-Tastenbelegung) listet
nur die Snippets auf, die eine Auswahl umschließen; ohne Auswahl umschließt es die
aktuelle Zeile, und eine Auswahl über mehrere Zeilen umschließt die ganzen Zeilen, die sie
berührt. Esc gibt Ihnen den Cursor und die Auswahl zurück, die Sie hatten. **Snippet: Einfügen…**
(Ctrl+J, ⌘J unter macOS, in der IntelliJ-Tastenbelegung) bietet dieselben Snippets zwischen allen
anderen an, und ohne Auswahl werden sie wie gewohnt erweitert. Jedes Snippet, das
`$TM_SELECTED_TEXT` verwendet, umschließt eine Auswahl auf dieselbe Weise: Ein mehrzeiliger Variablenwert
übernimmt die Einrückung der Zeile, in der er steht.

Der Java-Sprachserver bietet unter einigen derselben Namen eigene Templates an
(`sysout`, `fori`, `try_catch` und andere). Ein Server-Template, das wie
eines Ihrer Snippets heißt, mitgeliefert oder eigenes, wird aus der Vervollständigungsliste weggelassen,
sodass die Liste eine einzige Zeile für den Auslöser zeigt: das Snippet, das Tab erweitert.

### HTML-Snippets

Die HTML-Snippets decken die Elemente nach Namen ab (`div`, `ul`, `table`, `form`,
`video` und die übrigen), dazu `div.`, `div#` und `div.#` (und dasselbe für `p`,
`ul` und `ol`) für ein Element mit einer Klasse, einer ID oder beidem.

- `!` und `html5` fügen eine ganze Seite ein. Das erste Feld ist der Wert von `lang`
  (`en`), und der Cursor endet im `<body>`. `html5` verlinkt außerdem ein Stylesheet.
- `doctype` fügt `<!DOCTYPE html>` ein und `link` einen Stylesheet-Link
  (`<link rel="stylesheet" href="">`).
- Veraltete Elemente (`big`, `command`, `keygen`, `menuitem`) werden nicht angeboten.

In einer HTML-Seite richten sich die angebotenen Snippets danach, wo Sie tippen:
CSS-Snippets innerhalb eines `<style>`, JavaScript-Snippets innerhalb eines `<script>` und keine
innerhalb eines Tags, sodass `col` in einem Stylesheet `color` anbietet statt `<col>`.
Wo Sie sich befinden, wird bis zum Start-Tag `<script>` oder `<style>` zurückgelesen, bis zu
100.000 Zeichen zurück, sodass auch ein langes Inline-Skript zählt. HTML-Templates
(Jinja, Twig, ERB…) und Handlebars-Dateien erhalten die HTML-Snippets. Wo kein
Snippet passt, erweitert Tab eine [Emmet-Abkürzung](/docs/html#emmet).

### XML-Snippets

Die 25 XML-Snippets umfassen:

- **Markup:** `?xml` (die XML-Deklaration), `tag` (ein Element, dessen Name im
  End-Tag gespiegelt wird), `tagc` (selbstschließend), `taga` (mit einem Attribut),
  `tagb` (sein Inhalt in eigenen, eingerückten Zeilen), `attr`, `comment`, `cdata` und
  `pi` (eine Verarbeitungsanweisung).
- **Eine Grammatik binden:** `xsi` (ein XSD ohne Ziel-Namespace), `xsins` (ein
  XSD mit Ziel-Namespace), `xml-model` (ein RELAX NG- oder anderes Schema) und
  `doctype` (eine externe DTD).
- **XSD:** `xsschema`, `xselement`, `xscomplex` (ein Element mit einem komplexen Typ
  und einer Sequenz), `xsattribute` und `xssimple` (ein einfacher Typ, eingeschränkt auf eine
  Aufzählung).
- **XSLT:** `xslstylesheet`, `xsltemplate`, `xslvalue`, `xslforeach`, `xslif`,
  `xslchoose` und `xslapply`.

`tag`, `taga`, `tagb`, `comment`, `cdata`, `xscomplex`, `xsltemplate`,
`xslforeach`, `xslif` und `xslchoose` umschließen die Auswahl, sodass **Umgeben mit**
in XML funktioniert: Wählen Sie einige Zeilen aus und umschließen Sie sie mit einem Element, einem Kommentar, CDATA oder
einem XSLT-Block.

### Maven-pom-Snippets

Eine `pom.xml` (oder jede Datei, die
[als pom in der Vorschau erscheint](/docs/previews#maven-poms)) erhält zusätzlich zu den
XML-Snippets eigene: `dep` (eine Abhängigkeit mit Gruppe, Artefakt und Version), `depm` (eine
Abhängigkeit ohne Version, verwaltet von einem Parent oder einer BOM), `dept` (eine
Abhängigkeit im Test-Scope), `bom` (ein BOM-Import für `<dependencyManagement>`),
`plugin` (ein Plug-in mit einem `<configuration>`-Block), `exec` (eine `<execution>`,
die ein Goal an eine Phase bindet), `profile` (ein Profil, das durch eine Property aktiviert wird),
`prop` (ein `<properties>`-Eintrag, dessen Name im schließenden Tag gespiegelt wird),
`module` und `repo`. Sie stehen in `maven-pom.json`, Ihre eigenen gehören also in
`snippets/maven-pom.json`.

### Snippet-Variablen

Eine Variable wird `$NAME` oder `${NAME}` geschrieben, und `${NAME:default}` liefert einen
Wert für den Fall, dass sie leer ist. Ein `$name`, das Editora nicht kennt, bleibt so im Text, wie es
getippt wurde.

| Variablen | Wert |
| --- | --- |
| `TM_FILENAME`, `TM_FILENAME_BASE`, `TM_DIRECTORY`, `TM_FILEPATH` | Der Name der Datei, der Name ohne Endung, der Ordner und der vollständige Pfad |
| `RELATIVE_FILEPATH` | Der Pfad der Datei relativ zum Projekt |
| `WORKSPACE_NAME`, `WORKSPACE_FOLDER` | Name und Ordner des Projekts, das im Fenster des Snippets geöffnet ist (leer ohne Projekt und in einem unbenannten Puffer) |
| `TM_SELECTED_TEXT`, `SELECTION` | Die Auswahl beim Einfügen des Snippets |
| `TM_CURRENT_LINE`, `TM_CURRENT_WORD` | Die Zeile und das Wort am Cursor |
| `TM_LINE_INDEX`, `TM_LINE_NUMBER` | Die Zeile des Cursors, gezählt ab 0 und ab 1 |
| `CLIPBOARD` | Der Text der Zwischenablage |
| `CURRENT_YEAR`, `CURRENT_YEAR_SHORT`, `CURRENT_MONTH`, `CURRENT_MONTH_NAME`, `CURRENT_MONTH_NAME_SHORT`, `CURRENT_DATE`, `CURRENT_DAY_NAME`, `CURRENT_DAY_NAME_SHORT` | Teile des heutigen Datums |
| `CURRENT_HOUR`, `CURRENT_MINUTE`, `CURRENT_SECOND`, `CURRENT_SECONDS_UNIX`, `CURRENT_TIMEZONE_OFFSET` | Teile der aktuellen Uhrzeit |
| `UUID`, `RANDOM`, `RANDOM_HEX` | Eine zufällige UUID, sechs zufällige Ziffern, sechs zufällige Hex-Ziffern |
| `LINE_COMMENT`, `BLOCK_COMMENT_START`, `BLOCK_COMMENT_END` | Die Kommentarzeichen der Sprache der Datei |

### Eigene Snippets

Benutzer-Snippets liegen in Ihrem Konfigurationsordner unter `snippets/<language>.json` (oder
`global.json`). Snippets werden nach Namen in der Reihenfolge mitgeliefert, Plug-in, Benutzer zusammengeführt,
sodass Ihr Snippet ein mitgeliefertes oder ein Plug-in-Snippet gleichen Namens ersetzt. Wenn sich zwei
Snippets einen Auslöser teilen, bleiben beide in der Vervollständigungsliste und in der Auswahl, und
Tab erweitert Ihres vor dem eines Plug-ins oder einem mitgelieferten. Drei Befehle verwalten
sie:

- **Snippet: Verwalten…** öffnet **Einstellungen → Snippets**, wo Sie sie hinzufügen, bearbeiten und
  entfernen, ohne das JSON anzufassen. Die Liste hat einen Filter und eine Spalte für Auslöser,
  und die Auswahl **Sprache** listet jede Sprache auf, die Editora kennt, sodass
  Sie Snippets für eine Sprache anlegen können, die noch keine hat.
- **Snippet: Benutzer-Snippets bearbeiten…** öffnet die Datei für die aktuelle Sprache. Sie wird
  beim Speichern neu geladen.
- **Snippet: Snippets neu laden** übernimmt Änderungen ohne Neustart.

Die Seite Snippets hat keine Schaltfläche zum Speichern. Eine Änderung gilt, wenn Sie Enter drücken,
wenn Sie das Feld verlassen oder einen Moment, nachdem Sie aufgehört haben zu tippen. Ein neuer **Name**
gilt nur bei Enter oder wenn Sie dieses Feld verlassen, sodass ein halb getippter Name das Snippet nie
umbenennt. **Entfernen** fragt nach, bevor es eines Ihrer Snippets löscht. Ein
Auslöser darf kein Leerzeichen enthalten, weil Tab ihn nie erweitern könnte: Das
Feld **Auslöser** wird rot und sagt, warum, und nichts wird gespeichert, bis Sie es
korrigieren.

Eine Änderung auf der Seite Snippets schreibt die ganze Sprachdatei als reines JSON neu,
sodass etwaige Kommentare darin verloren gehen. Enthält die Datei Kommentare, fragt Editora vor
der ersten Änderung nach; **Nein** schreibt nichts und lässt die Datei, wie sie war. Um
Ihre Kommentare zu behalten, bearbeiten Sie die Datei stattdessen mit **Snippet: Benutzer-Snippets bearbeiten…**.

Das Format ist das Snippet-JSON von VS Code, und der Leser ist nachsichtig gegenüber
Dateien aus der Praxis. Ein Snippet kann mehrere Auslöser haben: ein Array `prefix` im
JSON oder eine kommagetrennte Liste im Feld **Auslöser** in den Einstellungen. Ein Feld `scope`
(eine kommagetrennte Liste von Sprach-IDs) beschränkt ein Snippet auf diese
Sprachen. Eine Datei mit einem Fehler wird mit ihrem Namen, dem Grund und der
Zeile gemeldet, und nur der fehlerhafte Eintrag wird übersprungen.

Eine Snippet-Datei, die Editora schreibt, trägt `"schemaVersion": 1`, was angibt, in welchem
Format sie vorliegt. Eine Datei ohne diese Angabe wird wie bisher geladen und erhält die Markierung, wenn
Editora sie das nächste Mal speichert. Eine Snippet-Datei, die ein neueres Editora in einem neueren
Format geschrieben hat, wird nicht geladen: Sie bleibt genau so, wie sie ist, eine Kopie wird daneben aufbewahrt
(etwa `java.json.v2.bak`), das Speichern hinein wird abgelehnt, und die
[Einstellungssynchronisierung](/docs/settings-sync) führt sie nicht zusammen.

### Ein mitgeliefertes Snippet ändern oder deaktivieren

Mitgelieferte Snippets erscheinen in **Einstellungen → Snippets** neben Ihren eigenen. Wenn Sie eines bearbeiten,
wird Ihre eigene Fassung unter demselben Namen gespeichert, die das mitgelieferte Snippet
unter allen seinen Auslösern ersetzt; **Entfernen** holt das mitgelieferte zurück. **Deaktivieren**
schaltet ein Snippet ab, ohne etwas zu löschen, und **Aktivieren** stellt es wieder her. Im
JSON ist ein deaktiviertes mitgeliefertes Snippet ein Eintrag mit dem Namen dieses Snippets und
`"disabled": true`.

## Dateivorlagen

**Neue Datei aus Vorlage** (`C-c C-n`, auch eine Schaltfläche in der Symbolleiste) legt eine Datei
oder einen ganzen Satz von Dateien aus einer wiederverwendbaren Vorlage an. Eine Auswahl bestimmt die
Vorlage und zeigt, woher jede stammt (mitgeliefert, Ihre eigene oder aus einem Plug-in), dann
fragt ein kleiner Assistent nach allen Variablen, die sie deklariert und die Editora nicht selbst
ausfüllen kann.

![Die Auswahl „Neue Datei aus Vorlage“: Java Class, Java Compact Source, HTML Page, Markdown Document, Python Script, Node.js Script, Shell Script, Zsh Script, JUnit 5 Test und weitere, jede als mitgeliefert markiert und mit einer Beschreibung](/screenshots/docs/template-picker.png "Neue Datei aus Vorlage zeigt, woher jede Vorlage stammt und was sie anlegt.")

Editora liefert 37 Vorlagen mit:

- **Code:** eine Java-Klasse, eine kompakte Java-Quelldatei, ein JUnit-5-Test, ein
  Java-Shebang-Skript (eine Datei ohne Endung, die der `java`-Launcher direkt ausführt), eine
  Maven-`pom.xml` (nach Art von quickstart: Java 21, JUnit 5 über seine BOM,
  Surefire 3), ein Python-Skript, ein pytest-Testmodul, ein Node.js-Skript, Shell-
  und Zsh-Skripte, eine HTML-Seite (**HTML Page**) und eine HTML-Seite mit einem
  Stylesheet, das sie verlinkt (**HTML Page + CSS**), beide mit `<!DOCTYPE html>`,
  `UTF-8` und dem Viewport-Meta-Tag.
- **XML:** ein XML-Schema (XSD) mit einem Ziel-Namespace und einem Element, ein
  XSLT-Stylesheet mit dem Identity-Template und ein XML-Dokument, das an ein Schema gebunden ist
  (`xsi:noNamespaceSchemaLocation`), sodass der
  [XML-Server](/docs/xml#language-server) es von Anfang an validiert und vervollständigt.
- **Dateien, die Editora in der Vorschau zeigt oder ausführt:** ein Markdown-Dokument, ein Typst-Dokument
  (für sich allein oder mit seiner Seiteneinrichtung in einer wiederverwendbaren `template.typ`), ein
  Mermaid-Diagramm, eine Markwhen-Zeitleiste sowie HTTP-Anfragen mit Prüfungen per `@assert`
  und `@capture` plus Umgebungsdateien für dev und prod.
- **Schreiben:** eine README, ein Changelog im Format Keep a Changelog, ein
  Architecture Decision Record, ein Blogbeitrag mit YAML-Front-Matter und
  Besprechungsnotizen.
- **Projektdateien:** die MIT-Lizenz (mit dem aktuellen Jahr und Ihrem Autorennamen) und
  die Apache-2.0-Lizenz, `.gitignore`-Dateien für Java, Python und Node, eine
  `.editorconfig`, Vorlagen für Issues und Pull Requests auf GitHub und ein mehrstufiges
  Java-Dockerfile, für sich allein oder mit einer `compose.yaml` und `.dockerignore`.
- **Projekte:** ein Python-Projekt und ein Node.js-TypeScript-Projekt (das
  TypeScript 5.9 installiert; siehe [warum](/docs/javascript-typescript#language-server)). Das
  `npm start` des TypeScript-Projekts führt `tsx src/index.ts` aus, und sein `npm test`
  führt `node --import tsx --test` auf den Dateien `src/**/*.test.ts` aus; `tsx`,
  `typescript` und `@types/node` sind seine Entwicklungsabhängigkeiten, und `npm run build` kompiliert mit `tsc` nach
  `dist/`.

Jedes Feld, das der Assistent zeigt, ist bereits ausgefüllt, sodass **Erstellen** ohne
jede Änderung eine funktionierende Datei ergibt.

### Vorlagensyntax

Der Rumpf einer Vorlage ist eine Datei, kein Snippet. Genau drei Formen sind besonders, in einem
Rumpf, einem Dateinamen oder einem Pfad:

| Form | Bedeutung |
| --- | --- |
| `${variable}` | Eine Variable: eine eingebaute oder eine, nach der der Assistent fragt |
| `${variable:default}` | Dasselbe, mit dem Wert, der verwendet wird, wenn nichts einen liefert. Der Assistent trägt ihn vorab ein. |
| `${cursor}` | Wo der Cursor landet, wenn die Datei geöffnet wird. Es wird aus dem Text entfernt. |

Alles andere wird so geschrieben, wie es ist: `$1`, `$HOME`, `$@`, `${arr[0]}`, `$(date)`
und Backslashes sind wörtlich, sodass Shell- und awk-Inhalte kein Escaping brauchen. Um
ein wörtliches `${name}` zu schreiben, verdoppeln Sie das Dollarzeichen: `$${name}`.

Diese Variablen werden für Sie ausgefüllt, statt abgefragt zu werden: `${author}`,
`${projectName}`, `${packageName}`, `${packageDeclaration}`, `${fileName}`,
`${baseName}`, `${extension}`, `${date}`, `${year}` und `${time}`.
`${packageDeclaration}` ist eine ganze `package x.y;`-Zeile, gefolgt von einer Leerzeile,
oder nichts, wenn die Datei außerhalb eines Pakets liegt. Die Snippet-Variablen, die
mit `TM_` oder `CURRENT_` beginnen, funktionieren auch in Vorlagen.

### Der Assistent

Der Assistent fragt nach jeder Variablen, die nicht eingebaut ist, und nach den eingebauten, die er
nicht ermitteln kann. Dazu gehören der Hauptname der Vorlage (der Klassenname, der
Basisname der Datei oder das Paket), wenn der Dateiname davon abhängt, und der
Projektname, wenn kein Projekt geöffnet ist. Felder haben lesbare Beschriftungen: Eine Vorlage
kann eigene liefern, und sonst wird ein Name wie `issueTitle` als *Issue
title* angezeigt.

Der Assistent hat ein Feld **Ordner** (mit einer Schaltfläche Durchsuchen). Bei einer Vorlage mit einer einzigen Datei
ist es optional: Lassen Sie es leer, um einen ungespeicherten Puffer anzulegen, oder wählen Sie einen
Ordner, um die Datei auf die Festplatte zu schreiben. Eine Vorlage mit mehreren Dateien verlangt einen Ordner.
**Neu → Aus Vorlage…** aus dem Kontextmenü eines Projektordners
trägt diesen Ordner vorab ein. Die beiden Abläufe sind auch die Befehle `template.new` und
`template.newInFolder`.

Bevor irgendetwas geschrieben wird, listet der Assistent die Dateien auf, die im
Ordner bereits existieren. Sie bleiben, wie sie sind; erneutes Drücken von **Erstellen** legt nur die
fehlenden an. Eine Vorlage überschreibt nie eine Datei. Wenn sie fertig ist, öffnet sich die Datei, die
`${cursor}` enthält, mit dem Cursor an dieser Stelle.

Angelegte Dateien enden mit einem Zeilenumbruch und folgen der
[`.editorconfig`](/docs/editorconfig) des Projekts: ihren Zeilenenden sowie ihrem
`indent_style` und `indent_size`. Vorlagenrümpfe sind mit Ebenen zu vier Leerzeichen geschrieben,
und jede Ebene wird zu einem Tab oder zur eingestellten Anzahl Leerzeichen. Ein
Shell-Skript ist bei den Zeilenenden die Ausnahme: Es wird immer mit LF geschrieben,
weil bash ein Skript mit CRLF-Zeilenenden nicht ausführen kann.

Die Vorlage **Node.js Script** schreibt eine `.js`-Datei mit einem Shebang
`#!/usr/bin/env node` und einer `async function main(args)`. Ein Fehler, der aus `main` geworfen wird, wird
ausgegeben und setzt einen Exit-Code ungleich null. Sie läuft über ihr ▶ in der Leiste (siehe
[Node.js-Skripte](/docs/javascript-typescript#running)). **Neu ▸ Skripte ▸
Node.js** im Kontextmenü des Projektbaums legt dieselbe Art von Datei an,
ohne den Assistenten.

Eine Datei, die mit `#!` beginnt, etwa die Shell-, Zsh- und Node.js-Skripte, wird unter
Linux und macOS als ausführbar angelegt. Auf einem Dateisystem ohne diese Berechtigung
(Windows, FAT, manche Netzlaufwerke) sagt die Statusleiste das: Führen Sie das Skript mit
seinem Interpreter aus (`bash tool.sh`) und markieren Sie es in Git als ausführbar mit
`git update-index --chmod=+x tool.sh`.

### Java-Pakete

Eine Java-Vorlage, die in einem Ordner angelegt wird, erhält das Paket dieses Ordners. Editora
sucht oberhalb der Datei nach einem Ordner `src/main/java` oder `src/test/java` oder nach einem einfachen
`src` direkt unter dem Projektstamm und liest das Paket aus dem Pfad darunter
ab. Die Suche endet am Projektstamm, und Ordner wie
`src/main/resources` sind keine Quellwurzeln. Die Vorlage Java Class schreibt die
passende `package`-Zeile oder keine außerhalb eines Pakets.

### Eigene Vorlagen

Legen Sie Vorlagen-JSON-Dateien in Ihrem Konfigurationsordner unter `templates/` ab. Der Dateiname
ohne `.json` ist die ID der Vorlage, und Vorlagen überschreiben einander nach ID in
der Reihenfolge mitgeliefert, Plug-in, Benutzer. Der Autorenname, den `${author}` verwendet, kommt aus
**Einstellungen → Vorlagen → Autor** (standardmäßig Ihr Betriebssystembenutzer).

- **Vorlage: Verwalten…** öffnet **Einstellungen → Vorlagen**, um Vorlagen
  mit einer einzigen Datei hinzuzufügen, zu bearbeiten oder zu entfernen, auch solche, die Plug-ins liefern. Das Bearbeiten einer mitgelieferten
  oder einer Plug-in-Vorlage speichert eine Kopie in Ihrem `templates/`-Ordner, die sie überschreibt;
  **Entfernen** fragt zuerst nach, löscht Ihre Kopie, und das Original kommt zurück. Es gibt
  keine Schaltfläche zum Speichern: Eine Änderung gilt bei Enter, wenn Sie das Feld verlassen, oder einen
  Moment, nachdem Sie aufgehört haben zu tippen. Die **Id** ist der Dateiname, daher gilt sie nur
  bei Enter oder wenn Sie das Feld verlassen, und eine leere Id behält die alte.
- **Vorlage: Benutzervorlagen bearbeiten…** (`template.editUser`) öffnet eine Liste: Wählen Sie
  eine Ihrer Vorlagen, um sie als JSON zu öffnen, wählen Sie **Neue Vorlage…** für eine Startdatei,
  oder wählen Sie **Anpassen** bei einer mitgelieferten oder Plug-in-Vorlage, um sie in
  Ihren Ordner zu kopieren. Vorlagen mit mehreren Dateien werden auf diese Weise bearbeitet.
- **Vorlage: Vorlagen neu laden** liest den Ordner neu ein. Das Speichern einer Vorlagendatei in
  Editora wendet sie sofort an.

Eine Vorlage mit einer einzigen Datei sieht so aus:

```json
{
  "name": "Java Class",
  "description": "A public Java class with a main method",
  "language": "java",
  "fileName": "${className:Main}.java",
  "labels": { "className": "Class name" },
  "body": ["${packageDeclaration}public class ${className:Main} {", "    ${cursor}", "}"]
}
```

- `name` ist Pflicht. `body` ist ein String oder ein Array von Zeilen.
- `fileName` ist der Name der angelegten Datei und darf Variablen enthalten.
- `language` legt die Grammatik der angelegten Datei fest, wenn ihr Name allein keine
  auswählt.
- `labels` ordnet einer Variablen die Beschriftung zu, die ihr Feld im Assistenten zeigt.
- Eine Vorlage mit mehreren Dateien hat `"files": [{ "path": "...", "body": "..." }]`
  statt `fileName` und `body`. Pfade sind relativ zum gewählten Ordner, dürfen
  Variablen enthalten und können nicht aus diesem Ordner hinausführen.

Eine Datei, die nicht diese Form hat, wird übersprungen. Die Auswahl und **Vorlage: Vorlagen
neu laden** nennen die Datei, den Grund und die Zeile eines JSON-Syntaxfehlers.

Eine Vorlage, die Sie speichern, trägt `"schemaVersion": 1`, was angibt, in welchem Format sie
vorliegt; eine Vorlage ohne diese Angabe wird wie bisher geladen. Eine Vorlage, die ein neueres
Editora in einem neueren Format geschrieben hat, wird nicht geladen: Sie bleibt genau so, wie sie ist, und eine Kopie
wird daneben aufbewahrt (etwa `<id>.json.v2.bak`).

### Ein Projekt beginnen

**Neues Projekt aus Vorlage** (`project.newFromTemplate`) verwendet eine Vorlage mit mehreren Dateien,
um ein Projekt zu beginnen. Wählen Sie die Vorlage und geben Sie dann einen **Projektnamen**
und einen **Ort** ein; der Assistent zeigt den Ordner, den er anlegt. Editora legt
`<location>/<name>` an, schreibt die Dateien der Vorlage dorthin und öffnet den Ordner als
Projekt in einem eigenen Fenster mit der Hauptdatei der Vorlage. Der Ort ist standardmäßig
der Ordner neben dem aktiven Projekt oder Ihr Home-Ordner. Ein Ordner, der
bereits existiert und nicht leer ist, wird abgelehnt. Der eingegebene Name ist
`${projectName}` und, in einer für ein Paket gültigen Form (`my-app` wird zu `my_app`),
der Standardwert für `${packageName}`.

Die Vorlage **Python Project** schreibt ein `src`-Layout: `src/<package>/` mit
`__init__.py` und `main.py`, eine `tests/test_main.py`, die mit `unittest` oder
pytest läuft, eine `pyproject.toml` mit einem Konsolenbefehl für `main()` und den
pytest-Einstellungen, die `src/` finden, eine `.gitignore` und eine README. Die Befehle der README
funktionieren im frischen Projekt: Legen Sie eine virtuelle Umgebung an mit
`python3 -m venv .venv`, installieren Sie das Paket darin mit `pip install -e .`,
führen Sie es dann mit `python -m <package>.main` (oder dem installierten Befehl) aus und testen Sie
es mit `python -m unittest discover -s tests` oder `pytest`.

Die Vorlage **Node.js TypeScript Project** schreibt ein Modul, einen Test mit
`node:test`, `package.json`, `tsconfig.json`, eine `.gitignore` und eine README. Jede andere
Vorlage mit mehreren Dateien, Ihre eigenen eingeschlossen, erscheint in derselben Auswahl.

## Neue Dateien nach Typ

**Datei: Neue Datei nach Typ…** (`file.newFileOfType`, auch **Neu** im Kontextmenü des
Projektbaums) legt eine leere oder minimale Datei einer gewählten Art an
(eine Java-Klasse, ein Interface, ein Record oder ein Enum, eine Markdown-Datei, ein Python-Skript,
YAML und so weiter) im aktuellen Ordner. Es fragt nur nach einem Namen.

- Die Endung des Typs wird angehängt, sofern der Name nicht bereits auf eine bekannte endet, sodass
  `release-1.2` als Markdown-Datei zu `release-1.2.md` wird.
- Ein Java-Typ erhält die `package`-Zeile seines Ordners, wie unter
  [Java-Pakete](#java-packages) beschrieben.
- Eine Shell-Datei beginnt mit `#!/usr/bin/env bash` und `set -euo pipefail`, eine
  Zsh-Datei mit `#!/usr/bin/env zsh`, `emulate -L zsh` und
  `setopt errexit nounset pipefail` (dieselbe Präambel wie die Vorlage Zsh Script).
  Der Cursor wartet nach einer Leerzeile. Beide werden als ausführbar angelegt,
  und wie Vorlagen folgen sie der `.editorconfig`.
- Eine Python-Datei beginnt wie die Vorlage Python Script: eine
  `#!/usr/bin/env python3`-Zeile, ein Docstring, eine `main()`-Funktion und ein
  `if __name__ == "__main__":`-Wächter, mit dem Cursor in `main()`. Auch sie wird
  als ausführbar angelegt.
- **HTML** beginnt mit einer HTML5-Seite: dem Doctype, `lang="en"`, den Charset-
  und Viewport-Meta-Tags und einem `<title>` mit dem eingegebenen Namen, mit dem Cursor
  im `<body>`.
- **XML** beginnt mit einer XML-Deklaration und einem `<root>`-Element, mit dem Cursor
  darin. **XML Schema** (`.xsd`) beginnt mit einem `xs:schema` und einem
  Element, **XSLT** (`.xsl`) mit einem Stylesheet, das das Identity-Template enthält,
  und **SVG** mit einem `<svg>`-Element und seiner `viewBox`.
- Ein Name, der nicht funktionieren kann, wird mit Begründung abgelehnt: ein Name, den Windows reserviert
  (`CON`, `NUL`, `COM1`), eines der Zeichen `< > : " | ? *`, ein Punkt
  oder Leerzeichen am Ende oder ein Name, der mit `~` beginnt. Bei Java-Typen wird außerdem ein Schlüsselwort oder ein Name
  mit einer anderen Endung (`Foo.txt`) abgelehnt.

## Überschneidung mit der Autovervollständigung

Snippet-Präfixe erscheinen auch in der [Autovervollständigung](/docs/languages#autocomplete):
Ein Snippet aus der Vervollständigungsliste zu übernehmen startet eine vollständige Tabstopp-Sitzung,
statt reinen Text einzufügen.
