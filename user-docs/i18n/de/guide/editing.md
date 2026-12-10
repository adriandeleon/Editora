---
title: Bearbeiten
description: "Mehrere Cursor, automatisches Einrücken, Klammerabgleich, Kommentare und die kleinen Textoperationen."
source: 50d95a4fcc89
---

Der Editor hat Zeilennummern, einen Faltungsrand, eine Minimap und eine Hervorhebung der aktuellen
Zeile. Die meiste Hilfe beim Bearbeiten geschieht automatisch;
der Rest ist nur einen Befehl entfernt. Die vollständige Liste steht auf der Seite [Befehle](/commands).

## Mehrere Cursor

Bearbeiten Sie viele Stellen auf einmal, wie in VS Code.

![Shelf.java mit allen Vorkommen von Item gleichzeitig ausgewählt: jedes Vorkommen hervorgehoben mit einem eigenen Cursor, die Beispielliste hinunter und in den Methoden darunter](/screenshots/docs/multiple-cursors.png "Alle Vorkommen auswählen macht jedes Item in der Datei zu einem Cursor.")

- **Einen Cursor beim nächsten Vorkommen** der Auswahl hinzufügen
  (`edit.addCaretNextOccurrence`: `Ctrl+D` in den Tastenbelegungen VS Code und Sublime,
  `⌘D` unter macOS; `Alt+J` in IntelliJ, `Ctrl+G` unter macOS), oder **oberhalb** /
  **unterhalb** der aktuellen Zeile (`edit.addCaretAbove` / `Below`: `Ctrl+Alt+Up` /
  `Down` in den Tastenbelegungen VS Code und Sublime, `⌥⌘↑` / `⌥⌘↓` unter macOS). Die
  Tastenbelegungen Emacs und CUA überlassen diese der Palette.
- **Alle Vorkommen auswählen** (`edit.selectAllOccurrences`: `Ctrl+Shift+L` in der
  Tastenbelegung VS Code, `Alt+F3` in Sublime, `Ctrl+Cmd+G` unter macOS in Sublime) macht jedes
  Vorkommen der Auswahl oder des Worts unter dem Cursor auf einmal zu einem
  Cursor. Der Abgleich ist wörtlich und beachtet Groß-/Kleinschreibung.
- **Vorkommen überspringen** (`edit.skipOccurrence`: `Ctrl+K Ctrl+D` in den Tastenbelegungen VS Code
  und Sublime) verschiebt die neueste Auswahl zum nächsten Vorkommen,
  statt eines hinzuzufügen, sodass Sie an einem Treffer vorbeigehen können, den Sie nicht wollen. Am Ende springt es
  zurück zum Anfang und übergeht Vorkommen, die andere Cursor schon belegen.
- **Zuletzt hinzugefügten Cursor entfernen** (`edit.undoLastCaret`: `Ctrl+U` in den Tastenbelegungen VS Code
  und Sublime, `Alt+Shift+J` in IntelliJ) nimmt den Cursor zurück, den Sie
  zuletzt hinzugefügt haben, dann den davor. Der Hauptcursor wird nie entfernt.
- **Auswahl in Zeilen aufteilen** (`edit.splitSelectionIntoLines`:
  `Ctrl+Shift+L` in der Tastenbelegung Sublime und im Menü Bearbeiten) macht aus einer Auswahl
  eine Auswahl pro abgedeckter Zeile, jede mit dem ausgewählten Teil dieser Zeile.
  Eine Auswahl, die ganz am Anfang einer Zeile endet, lässt diese Zeile aus.
- **Cursor an Zeilenenden hinzufügen** (`edit.addCaretsToLineEnds`: `Shift+Alt+I` in den
  Tastenbelegungen VS Code und CUA, `Alt+Shift+G` in IntelliJ) setzt einen bloßen Cursor an das
  Ende jeder ausgewählten Zeile, bereit, an alle etwas anzuhängen.
- In der Suchleiste tut **Alt+Enter** (`find.selectAllMatches`) dasselbe für
  jeden Treffer der aktuellen Suche und schließt die Leiste, sodass die Schalter der Suche für
  Groß-/Kleinschreibung, Regex und ganzes Wort entscheiden, was einen Cursor bekommt.
- **Alt-Ziehen** erzeugt eine Spalten- oder Rechteckauswahl.
- Tippen Sie, und die Bearbeitung verteilt sich auf jeden Cursor. Rückgängig nimmt eine Tippfolge an
  allen Cursorn in einem Schritt zurück, so wie bei einem Cursor. **Esc** reduziert wieder
  auf einen.
  Auswahlen, die beim Erweitern ineinanderwachsen, verschmelzen zu einer.
- Mit mehr als einem Cursor treten die Hilfen für einen Cursor zurück: Enter fügt einen
  einfachen Zeilenumbruch ohne Einrückung ein, Klammern und Anführungszeichen werden nicht automatisch geschlossen, und eine
  getippte schließende Klammer wird nicht auf die Einrückung ihres Blocks zurückgesetzt. Reduzieren Sie auf einen
  Cursor (**Esc**), um sie wieder zu haben.

Unter macOS verwenden die Tastenbelegungen VS Code und Sublime `Cmd`, wo hier `Ctrl` steht
(`Cmd+D`, `Cmd+K Cmd+D`, `Cmd+U`, `Cmd+Shift+L`). Die Emacs-Tastenbelegung überlässt all
diese der Palette.

Bewegungskürzel verteilen sich ebenfalls: `C-f`, `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f` und
`M-b` bewegen jeden Cursor, wie die Pfeiltasten. Bewegungen über Dokument, Absatz, Satz und
Seite bleiben beim primären Cursor. Mehrere Cursor lassen sich mit
**Mehrere Cursor & Spaltenauswahl aktivieren** (Einstellungen → Editor → Bearbeiten) ausschalten,
und im einfachen UI-Modus sind sie deaktiviert.

## Automatisches Einrücken

**Enter** tut je nach Sprache das Richtige: Es behält die Einrückung der aktuellen Zeile,
fügt nach einem Blockanfang eine Ebene hinzu (geschweifte Klammern, ein abschließendes `:` in Python oder YAML,
`do` / `then` in der Shell, ein öffnendes Tag in XML oder HTML) und teilt ein passendes Paar
in einen eingerückten Abschnitt, mit dem schließenden Teil darunter. Das Tippen eines schließenden Zeichens wie
`)`, `]`, `}` oder eines Schlüsselworts wie `end` / `fi` / `done` richtet die Zeile an ihrem
Anfang neu aus. Innerhalb von `<script>` oder `<style>` einer HTML-Seite folgt Enter den Klammerregeln
des Codes dort: Es rückt nach `{` ein, und eine getippte `}` richtet sich an ihrem
Gegenstück aus. Enter zwischen `<style>` und `</style>` setzt das End-Tag in eine eigene Zeile,
und Tab innerhalb von `<pre>` oder `<textarea>` lässt die Zeile, wie sie geschrieben ist (siehe
[HTML](/docs/html#comments-and-indentation)).

In Sprachen mit geschweiften Klammern (JavaScript, TypeScript, Java, C, Go und die anderen) folgt Enter
außerdem diesen Formen:

- **`case`-Rümpfe.** Nach einem Label `case …:` oder `default:` wird der Rumpf
  eingerückt. Ein neues Label, das auf der Ebene des Rumpfs getippt wird, geht zurück auf die Ebene
  des Labels darüber.
- **Kopfzeilen ohne Klammern.** Die eine Anweisung unter einem klammerlosen `if (…)`,
  `for (…)`, `while (…)` oder `else` wird eingerückt, und die Zeile danach geht zurück
  auf die Ebene der Kopfzeile.
- **Offene Argumentlisten.** Nach `foo(a,` wird das nächste Argument eingerückt, und
  nach der Zeile, die den Aufruf schließt (`b);`), geht die nächste Zeile zurück auf die
  Ebene der Anweisung.
- **Aufrufketten.** Eine Zeile, die mit `.` beginnt, setzt die Anweisung darüber fort,
  etwa `.then(…)` unter `return fetch(url)`, und die Zeile nach dem Ende der Kette
  geht zurück auf die erste Zeile der Kette.
- **Doc-Kommentare.** Enter innerhalb eines `/** … */`-Kommentars (JSDoc, Javadoc) beginnt
  die neue Zeile mit ` * `. Enter direkt nach einem neuen `/**` fügt auch das schließende
  ` */` darunter ein.
- **JSX-Tags.** In JavaScript-, JSX- und TSX-Dateien rückt Enter nach einem öffnenden Tag
  wie `<div className="x">` die nächste Zeile eine Ebene ein. Enter zwischen
  `<div>` und `</div>` setzt den Cursor in eine eingerückte Zeile, mit dem schließenden Tag
  darunter auf der Einrückung des öffnenden Tags. Fragmente (`<>` und `</>`) funktionieren genauso.

**Intelligentes Backspace** löscht die Einrückung einer Zeile mit einem Druck. In einer leeren,
automatisch eingerückten Zeile springt ein einzelnes Backspace zurück an das Ende der vorherigen
Zeile. In Python und YAML, wo Einrückung Syntax ist, entfernt Backspace in der
Einrückung stattdessen eine Einrückungsebene und verbindet nie mit der Zeile darüber.
Die Einrückungseinheit (Tabs oder Leerzeichen) wird aus der Datei ermittelt, einschließlich ihrer
Breite: Eine Datei mit 2 Leerzeichen bekommt Tab, Enter und Shift-Tab mit 2 Leerzeichen, was auch immer die Einstellung
für die Tabulatorbreite sagt. Eine Datei, in der noch nichts eingerückt ist, etwa eine neue, übernimmt
die eigene Einheit ihrer Sprache: 2 Leerzeichen in JavaScript, TypeScript, JSON und YAML, sonst die
Tabulatorbreite. Eine Einrückungsregel aus `.editorconfig` oder ein **Einrückungsstil** mit
Leerzeichen oder Tabs hat weiterhin Vorrang. Ein Tabulatorzeichen wird mit der eingestellten
Tabulatorbreite gezeichnet (aus der Einstellung oder `.editorconfig`), standardmäßig 4 Spalten.

### Shell-Skripte

In einem Shell-Skript (welche Dateien als solches gelten, steht unter
[Sprachen](/docs/languages#shell-scripts)) ergibt sich die Einrückung aus der Struktur des Skripts,
nicht aus der Form einer einzelnen Zeile. Editora liest Anführungszeichen und `$( … )`, die über Zeilen gehen, Kommentare,
Here-Dokumente und die Schlüsselwortblöcke (`if … fi`, `for` / `while` / `until` /
`select … done`, `case … esac`, `{ … }` und `( … )`). Ein Schlüsselwort zählt nur dort,
wo die Shell es als solches behandelt, am Anfang eines Befehls, daher
öffnet `echo what to do` nichts.

- Ein Rumpf wird eine Ebene weiter eingerückt als die Zeile, in der seine Anweisung beginnt: nach
  `then`, `do`, `else`, `case … in`, einer `{` oder `(` und einem case-Muster wie
  `start|run)`.
- In einem `case`-Eintrag bleibt `;;` (oder `;&`, `;;&`) auf der Ebene des Eintragsrumpfs,
  das Layout, das shfmt und der Google-Styleguide für die Shell verwenden. Die nächste Zeile geht zurück
  auf die Ebene des Musters.
- `fi`, `else`, `elif`, `done` und `esac` richten sich an der Zeile aus, die ihren
  Block geöffnet hat. Der Anfang wird über den Abgleich gefunden, sodass eine umbrochene Bedingung oder ein
  `$( … )` dazwischen ihn nicht durcheinanderbringt. `done=false` ist eine Zuweisung, kein
  schließendes Schlüsselwort.
- Innerhalb eines Here-Dokuments wird nichts neu eingerückt, weil der Rumpf Daten sind. Wenn
  **Enter** die Begrenzerzeile (`EOF`) abschließt, wird ihre Einrückung entfernt, denn
  bash beendet `<<EOF` nur an einem nicht eingerückten Begrenzer (`<<-EOF` behält Tabs). Die
  nächste Zeile geht zurück auf die Ebene der Zeile mit `cat <<EOF`.
- **Tab** im führenden Leerraum einer Zeile folgt denselben Regeln.
- **Tab** oder **Zeilen einrücken** über eine Auswahl verschiebt deren Zeilen, lässt aber die
  Shebang-Zeile, den Text eines Here-Dokuments und dessen Begrenzer, wo sie sind (ein
  `<<-`-Here-Dokument bewegt sich nur um Tabs), denn sie zu verschieben würde ändern, was
  das Skript tut.

Bei ausgeschaltetem Sprachserver bietet die Vervollständigung in einem Shell-Skript nach den Snippets die
eigenen Funktions- und Variablennamen des Skripts an, und nach `$` oder `${` nur Variablen.
Mit eingeschaltetem [Bash-Server](/docs/shell#language-server) kommt die Vervollständigung
vom Server, und die Shell-Snippets von Editora bleiben in der Liste.

Shell-Blöcke lassen sich auch [einklappen](/docs/navigation#folding): Funktionen (ab der Zeile
mit ihrem Namen), `{ }`-Gruppen, `if … fi`, Schleifen, `case … esac` und jeder case-Eintrag,
mehrzeilige `( )` und `$( )` sowie Here-Dokumente. Sticky Scroll heftet dieselben
Blöcke an. Ein Doppelklick erfasst ein Shell-Wort mit Bindestrichen als Ganzes, etwa
`--long-flag`, `my-func` oder `a-b` in `a-b.sh`.

Ein Skript mit Windows-Zeilenenden (CRLF) oder einer Byte-Order-Mark bekommt einen Hinweis
über dem Editor, der es umwandelt. Siehe
[EditorConfig](/docs/editorconfig#shell-scripts).

### Python

In einer Python-Datei folgt Enter der Struktur von Python selbst, sodass ein Block, der Zeile
für Zeile getippt wird, so verschachtelt herauskommt, wie Python ihn liest:

- Nach einer Zeile, die auf `:` endet, geht die nächste Zeile eine Ebene hinein, gemessen ab
  der Zeile, in der die Anweisung beginnt. Der Rumpf eines umbrochenen
  `if (this_is_one_thing and` / `that_is_another_thing):` geht eine Ebene über
  das `if` hinaus, nicht über die Fortsetzungszeile.
- Nach `return`, `pass`, `raise`, `break` oder `continue` am Zeilenende
  geht Enter eine Ebene heraus, da in diesem Block nichts mehr ausgeführt wird.
- Das Tippen des `:` von `else`, `elif …`, `except …`, `finally` oder `case …` verschiebt
  die Zeile zu der Anweisung, zu der sie gehört: zum `if`, `for`, `while` oder `try` eines
  `else`, zum `try` eines `except` oder `finally`, zum vorherigen `case`. Ein
  `finally` nach einem `if`/`else` im Rumpf des `try` geht trotzdem zum `try`.
- Eine Klausel, über der nichts steht, an dem sie sich ausrichten könnte, bleibt, wo Sie sie getippt haben. Das
  erste `case` unter einem `match` bleibt eine Ebene innerhalb des `match`, und Enter am
  Ende einer `case`-Zeile, die schon richtig steht, lässt sie dort.
- Innerhalb einer offenen Klammer, die ihre Zeile beendet, hängt die nächste Zeile eine Ebene eingerückt.
  Folgt der Klammer ein Argument (`result = some_function(arg_one,`), richtet sich die
  nächste Zeile an diesem Argument aus, wie PEP 8 es zeigt. Nach der schließenden
  Klammer geht die nächste Zeile zurück auf die Einrückung der Anweisung.
- Ein abschließendes `\` setzt die Anweisung eine Ebene eingerückt fort.
- Innerhalb eines Docstrings oder einer anderen Zeichenkette in dreifachen Anführungszeichen behält Enter die eigene
  Einrückung der Zeile. Enter zwischen einem öffnenden `"""` und seinem schließenden `"""` setzt den
  Cursor in eine eigene eingerückte Zeile, mit den schließenden Anführungszeichen darunter.
- Anführungszeichen innerhalb der `{ }` eines f-Strings werden als Code gelesen, sodass ein f-String, der
  sein eigenes Anführungszeichen wiederverwendet (`f"{d["key"]}"`), die Einrückung nicht durcheinanderbringt.
- **Tab** im führenden Leerraum einer Zeile rückt sie dorthin ein, wohin Enter sie
  gesetzt hätte.
- Backspace in der Einrückung entfernt eine Ebene.

Die Einrückungsgröße wird aus den Zeilen geschätzt, die eine Anweisung beginnen, sodass die hängenden
Einrückungen umbrochener Aufrufe und Signaturen eine Datei mit 4 Leerzeichen nicht wie eine
mit 8 Leerzeichen aussehen lassen.

Eine Datei, die Tabs und Leerzeichen auf eine Weise mischt, die Python mit einem `TabError` ablehnt,
zeigt das in der Statusleiste: Das Einrückungssegment lautet `Tab 4 · mixed indent` in
der Warnfarbe, und sein Tooltip nennt die zu korrigierende Zeile.

**Auf Funktion einschränken** (`C-x n d`) schränkt in einer Python-Datei auf das innerste `def`
oder `class` um den Cursor ein, mit seinen Dekoratoren, wie es der python-mode von Emacs tut.
**Gehe zu: Anfang der Definition** und **Gehe zu: Ende der Definition** (`C-M-a`, `C-M-e`) verwenden dieselbe
Regel.

Python-Blöcke lassen sich nach Einrückung [einklappen](/docs/navigation#folding), mit oder ohne
Sprachserver. Eine Anweisung, die auf `:` endet, wird über ihren Rumpf eingeklappt, und eine
Anweisung, die über mehrere Zeilen geht (ein umbrochener Aufruf, eine mehrzeilige Liste oder ein Dict, ein
Docstring), wird über ihre eigenen Zeilen eingeklappt. Ein Kommentar auf der eigenen Ebene des Blocks beendet
ihn nicht. Sticky Scroll heftet dieselben Blöcke an.

## Klammern und Anführungszeichen

Das Tippen von `(`, `[`, `{`, `"`, `'` oder `` ` `` fügt das passende schließende Zeichen ein und hält
den Cursor dazwischen. Tippen Sie das schließende Zeichen, wenn es schon neben dem Cursor steht, und
Editora überschreibt es. Tippen Sie ein öffnendes Zeichen bei einer Auswahl, und es umschließt die
Auswahl. Backspace innerhalb eines leeren Paars löscht beide Hälften. Eine Klammer wird
nur dort gepaart, wo ihr schließendes Zeichen stehen kann: vor Leerraum, einer schließenden Klammer, einem
Trennzeichen (`;`, `:`, `.`, `,`, `=`, `>`), einem Anführungszeichen oder am Zeilenende.
Das Tippen von `(` direkt vor `foo` ergibt `(foo`, sodass Sie das schließende Zeichen dort tippen können, wo es
hingehört. Das gilt in jeder Sprache. Anführungszeichen werden neben einem Wortzeichen
nicht automatisch gepaart, sodass der Apostroph in `don't` unberührt bleibt. Wann immer der Cursor
neben einer Klammer steht, werden sie und ihr Gegenstück hervorgehoben.

In Python wird auch ein Anführungszeichen nach einem String-Präfix gepaart (`f`, `r`, `b`, `u`, `t` und
Paare wie `rb` oder `fr`), sodass `f'` zu `f''` wird. Das dritte Anführungszeichen von `"""` oder
`'''` fügt die schließenden dreifachen Anführungszeichen ein, mit dem Cursor dazwischen. Ein Backtick ist
keine Python-Syntax und wird dort daher nicht gepaart.

In einem HTML-Start-Tag fügt das Tippen von `=` nach einem Attributnamen die Anführungszeichen ein,
die unter **Anführungszeichen nach einem getippten oder vervollständigten =** (Einstellungen → Editor →
Bearbeiten) gewählt sind; siehe [Attribut-Anführungszeichen](/docs/html#editing-tags).

**Gehe zu: Zugehörige Klammer** (`nav.matchingBracket`, `Ctrl+Shift+\` in der Tastenbelegung VS Code)
springt mit dem Cursor zu der Klammer, die mit der daneben gepaart ist, und ein erneuter Druck
springt zurück. **Bearbeiten: Bis zur Klammer auswählen** wählt alles zwischen einem
Paar aus, beide Klammern eingeschlossen. Der Abgleich ist textbasiert, wie die Hervorhebung, daher kann eine
Klammer in einer Zeichenkette oder einem Kommentar mit der falschen gepaart werden.

### Einfärbung von Klammerpaaren

Unabhängig von dieser Hervorhebung wird jedes `()`, `[]` und `{}` **nach seiner
Verschachtelungstiefe eingefärbt**, sodass Sie sehen, wie tief Sie sind, ohne zu zählen. Die
Hervorhebung zeigt, wo *diese* Klammer schließt, die Farbe zeigt, wie tief sie liegt,
und beides kombiniert sich auf demselben Zeichen.

Klammern in Zeichenketten und Kommentaren werden übersprungen, weil eine verirrte `{` in einer
Zeichenkette sonst die Farbe jeder Klammer darunter verschieben würde. Sechs Tiefenfarben
wechseln sich ab, und ein schließendes Zeichen ohne Gegenstück ist rot.

Standardmäßig an. Schalten Sie es mit **Klammerpaare einfärben** (Einstellungen → Editor
→ Anzeige) oder mit `view.toggleBracketColors` aus.

## Auswahl erweitern und verkleinern

**Bearbeiten: Auswahl erweitern** vergrößert die Auswahl stufenweise über syntaktische Ebenen nach außen:
Wort, dann die umgebenden Klammern oder Zeichenkette, die Zeile, die umgebende Definition,
der Absatz, das ganze Dokument. **Bearbeiten: Auswahl verkleinern** geht dieselben
Schritte zurück. `Shift+Alt+Right` / `Left` in den Tastenbelegungen VS Code, CUA und Sublime
(`Ctrl+Cmd+Shift+Right` / `Left` unter macOS); `Ctrl+W` / `Ctrl+Shift+W` in
der Tastenbelegung IntelliJ (`Option+Up` / `Down` unter macOS); überall über die Palette auffindbar
und in der Emacs-Tastenbelegung nicht belegt.

Wo ein [Sprachserver](/docs/lsp-editing#folding-and-selection) läuft, kommt die Stufenfolge
aus der eigenen Analyse des Servers, sodass sie Zeichenketten und Kommentare berücksichtigt. Ohne
Server fällt sie auf textbasierten Klammer- und Zeichenkettenabgleich zurück, die
immer verfügbare Grundlage.

## Kommentare

`M-;` (comment-dwim von Emacs) kommentiert ein oder aus, mit der eigenen
Syntax der Sprache. Eine einzelne Zeile schaltet einen Zeilenkommentar um; eine mehrzeilige Auswahl schaltet einen
Block- oder Bereichskommentar um. Das deckt `//` und `/* */`, `#`, `<!-- -->`, `--` und
den Rest ab, behält die Einrückung bei und schaltet zurück, wenn der Text schon
auskommentiert ist. Wenn mehrere Zeilen auskommentiert werden, steht jede Markierung in einer Spalte,
auf der Einrückung der am wenigsten eingerückten Zeile, sodass die Markierungen bündig sind.

**Bearbeiten: Kommentar umschalten** (`edit.toggleComment`, auch im Menü Bearbeiten und als
**Ein-/Auskommentieren** im Kontextmenü des Editors) ist dieselbe Aktion.
Zwei Arten von Zeilen in einem Skript bleiben unberührt, und die Statusleiste sagt, warum:

- Eine `#!`-Shebang-Zeile am Anfang einer Datei ist kein Kommentar und wird daher nie
  umgeschaltet, in keiner Sprache: Das Entfernen ihres `#` macht ein Shell- oder Python-Skript kaputt,
  und `// #!/usr/bin/env node` macht ein Node.js-Skript kaputt. Eine Auswahl, die
  sie enthält, schaltet nur die Zeilen danach um. (Rusts `#![…]` ist Code und
  wird wie gewohnt umgeschaltet.)
- Rumpf und Begrenzer eines Here-Dokuments sind Daten. Eine Auswahl, die
  in eines hineinreicht, ohne seine `cat <<EOF`-Zeile, schaltet nichts um, weil ein `#` dort
  in der Ausgabe des Skripts landen würde. Wählen Sie die ganze Anweisung aus, wird sie
  als ein Block auskommentiert, und das Einkommentieren stellt sie wieder her.

In einer INI-Datei wie `setup.cfg`, `tox.ini` oder `.flake8` ist das Kommentarzeichen
das, das die Datei schon verwendet: `#`, wenn die meisten ihrer Kommentare mit
`#` beginnen, sonst `;`.

Eine pip-Datei `requirements.txt` kommentiert mit `#`. Ein Dateityp ohne Kommentarsyntax,
etwa reiner Text, bleibt, wie er ist.

In HTML-Seiten, Vorlagen und PHP-Dateien folgt die Syntax dem Ort der Auswahl
(Markup, `<style>`, `<script>`, Vorlagencode oder ein PHP-Block); siehe
[HTML-Kommentare](/docs/html#comments-and-indentation).

In JavaScript-, JSX- und TSX-Dateien bekommt eine Zeile JSX-Markup (zwischen einem öffnenden und
einem schließenden Tag, wo `//` Seitentext wäre) `{/* … */}`, und erneutes Umschalten
entfernt es. Eine mehrzeilige Auswahl von Markup wird in ein einziges
`{/* … */}` gehüllt. Codezeilen in derselben Datei behalten `//`.

## Kleine Operationen

| Operation | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Zeichen vertauschen | `edit.transposeChars` | `C-t` | — |
| Wörter vertauschen | `edit.transposeWords` | `M-t` | — |
| Zeilen vertauschen | `edit.transposeLines` | `C-x C-t` | — |
| Zeile duplizieren | `edit.duplicateLine` | (Palette) | CUA, Sublime Text: Ctrl+Shift+D; VS Code: Alt+Shift+Down; IntelliJ: Ctrl+D |
| Zeile nach oben / unten verschieben | `edit.moveLineUp` / `Down` | (Palette) | CUA, Sublime Text, VS Code: Alt+Up / Alt+Down; IntelliJ: Alt+Shift+Up / Alt+Shift+Down |
| Zeile darunter / darüber einfügen | `edit.insertLineBelow` / `Above` | (Palette) | CUA, Sublime Text, VS Code: Ctrl+Enter / Ctrl+Shift+Enter; IntelliJ: Shift+Enter / Ctrl+Alt+Enter |
| Anweisung vervollständigen | `edit.completeStatement` | (Palette) | IntelliJ: Ctrl+Shift+Enter |
| Zeile löschen | `edit.deleteLine` | (Palette) | CUA, Sublime Text, VS Code: Ctrl+Shift+K; IntelliJ: Ctrl+Y |
| Zeile auswählen | `edit.selectLine` | (Palette) | Sublime Text, VS Code: Ctrl+L |
| Zeilen einrücken / ausrücken | `edit.indentLines` / `edit.outdentLines` | (Palette) | Sublime Text, VS Code: Ctrl+] / Ctrl+[ |
| Zeilen neu einrücken | `edit.reindentLines` | (Palette) | Vim-Modus: `=` |
| Alles auswählen | `edit.selectAll` | `C-x h` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+A |
| Absatz umbrechen | `edit.fillParagraph` | `M-q` | — |
| Füllspalte festlegen | `edit.setFillColumn` | (Palette) | — |
| Teilwort vorwärts / rückwärts | `nav.subwordForward` / `Backward` | (Palette) | — |
| Teilwort vorwärts / rückwärts löschen | `edit.deleteSubword…` | (Palette) | — |
| Einrückung in Leerzeichen / Tabs umwandeln | `edit.indentationTo…` | (Palette) | — |
| Bereich in Tabulatoren / Leerzeichen umwandeln | `edit.tabify` / `edit.untabify` | (Palette) | — |
| An Regex ausrichten | `edit.alignRegexp` | (Palette) | — |
| Mit Syntaxhervorhebung kopieren | `edit.copyWithHighlighting` | (Palette) | — |

Die Spalte **Emacs-Taste** ist die Standard-Tastenbelegung Emacs; **Andere Tastenbelegungen** nennt
die Kürzel, die die Tastenbelegungen CUA, Sublime Text, VS Code und IntelliJ IDEA belegen (— wo
keine es tut). Unter macOS verwenden diese meist ⌘ statt Ctrl; die
[Tastenkürzel-Referenz](/keybindings) listet jede Tastenbelegung auf.

Absatz umbrechen bricht einen Absatz neu an der Füllspalte um (standardmäßig 70) und wiederholt jedes
Kommentar- oder Zitatpräfix in jeder umbrochenen Zeile. **Auto-Umbruch**
(`view.toggleAutoFill`, standardmäßig aus) tut das beim Tippen und bricht die Zeile um,
wenn sie die Füllspalte überschreitet. Er gilt nur für Fließtext, bricht also nie Code um, und
jede umbrochene Zeile behält die Einrückung des Absatzes. In Programmiersprachen wirken Absatz
umbrechen und Bereich umbrechen **nur auf Kommentare** (Zeilenkommentare und Blockkommentare,
die eine Zeile beginnen); sie verbinden nie Code-Anweisungen.

Zeile nach oben/unten verschieben und Zeile duplizieren wirken auf **jede Zeile einer Auswahl**, nicht
nur auf die Zeile des Cursors.

Die **Zeilenbefehle** funktionieren, wo auch immer der Cursor in der Zeile steht, und laufen an jedem
Cursor als ein Rückgängig-Schritt. Sie öffnen eine zugeklappte Faltung, bevor sie sie ändern, nummerieren
eine geordnete Markdown-Liste neu, die sie ändern, und funktionieren auch bei ausgeschalteten mehreren
Cursorn.

- **Zeile darunter einfügen** öffnet eine neue Zeile unter der aktuellen, eingerückt so, wie
  Enter am Zeilenende einrücken würde (eine Ebene tiefer nach `{`). Es setzt keine
  Markdown- oder Typst-Liste fort. **Zeile darüber einfügen** öffnet eine darüber, mit
  der Einrückung der aktuellen Zeile.
- **Anweisung vervollständigen** (Code → Anweisung vervollständigen) ist das Complete
  Current Statement von IntelliJ. Es schließt die Anweisung in der Zeile des Cursors ab, wo auch immer der
  Cursor steht: Es schließt eine offene Zeichenkette und die Klammern, die die Anweisung offen gelassen hat,
  auch solche, die in Zeilen darüber geöffnet wurden, und ergänzt, was die Anweisung braucht.
  - Ein Aufruf oder eine Zuweisung bekommt ihr `;`: Aus `println("done` wird
    `println("done");`.
  - Eine Kontrollkopfzeile, ein Typ oder eine Methode bekommt einen `{ }`-Block mit dem Cursor in
    dessen leerer Zeile: Aus `if (ready` wird `if (ready) {`, eine Rumpfzeile und `}`.
    Dasselbe gilt für `else`, `try`, `catch (…)`, `class Foo` und `void run(`.
  - Eine `abstract`-Methode oder eine in einem Interface bekommt stattdessen `;`.
  - Eine Zeile, die auf `{` oder `{}` endet, öffnet ihren Rumpf.
  - Eine Anweisung, die schon abgeschlossen ist, eine Annotation oder ein `case`-Label
    bekommt eine neue Zeile darunter.

  Es funktioniert in Java, C, C++, C#, JavaScript, TypeScript, PHP und Kotlin (wo es
  kein `;` ergänzt). Andere Sprachen bekommen Zeile darunter einfügen.
- **Zeile löschen** löscht die Zeile oder jede Zeile, die eine Auswahl berührt, und der
  Cursor behält seine Spalte in der Zeile, die nachrückt. Es berührt weder die
  Zwischenablage noch den Kill-Ring; *Ganze Zeile löschen* von Emacs (`C-S-backspace`) killt weiterhin.
  Zeile löschen steht auch im Menü Bearbeiten.
- **Zeile auswählen** wählt die ganze Zeile mit ihrem Zeilenumbruch aus; führen Sie es erneut aus, um
  die nächste Zeile hinzuzunehmen.
- **Zeilen einrücken** / **Zeilen ausrücken** verschieben die Zeile oder jede Zeile einer
  Auswahl um die eigene Einrückungseinheit der Datei, und der Cursor bleibt bei seinem Text.
- **Zeilen neu einrücken** rückt die Zeile oder jede Zeile einer Auswahl so ein, wie
  Tippen sie eingerückt hätte: wie Enter nach der Zeile darüber einrückt, mit einer schließenden
  `}`, `end`, `fi` oder `</tag>` an ihrem Gegenstück ausgerichtet. Leere Zeilen werden geleert.
  Es ist ein Rückgängig-Schritt, und es ist das, was `=` im Vim-Modus ausführt. Es funktioniert nicht in
  Python oder reinem Text, wo die Zeilen darüber nicht verraten, wie die Einrückung
  sein sollte.

| Zeilenbefehl | VS Code, Sublime | CUA | IntelliJ |
| --- | --- | --- | --- |
| Zeile darunter einfügen | `Ctrl+Enter` | `Ctrl+Enter` | `Shift+Enter` |
| Zeile darüber einfügen | `Ctrl+Shift+Enter` | `Ctrl+Shift+Enter` | `Ctrl+Alt+Enter` |
| Anweisung vervollständigen | (Palette) | (Palette) | `Ctrl+Shift+Enter` |
| Zeile löschen | `Ctrl+Shift+K` | `Ctrl+Shift+K` | `Ctrl+Y` |
| Zeile auswählen | `Ctrl+L` | (Palette) | (Palette) |
| Zeilen einrücken / ausrücken | `Ctrl+]` / `Ctrl+[` | (Palette) | (Palette) |

Unter macOS tritt `Cmd` in den Tastenbelegungen VS Code, Sublime und CUA an die Stelle von `Ctrl`,
außer bei Zeile löschen in Sublime, das `Ctrl+Shift+K` bleibt. Die
IntelliJ-Tastenbelegung unter macOS verwendet `Shift+Enter`, `Option+Cmd+Enter`, `Cmd+Shift+Enter` und
`Cmd+Backspace`. CUA
lässt Zeile auswählen unbelegt, weil `Cmd+L` unter macOS Zu Zeile springen ist. Die Emacs-Tastenbelegung
überlässt die Zeilenbefehle der Palette.

Ein **Rechtsklick außerhalb der Auswahl** setzt den Cursor an die Klickstelle und verwirft
zusätzliche Cursor, sodass Einfügen, Ausführen/Debuggen, die Einträge des Sprachservers, Rechtschreibvorschläge
und Lesezeichen hinzufügen an der Stelle wirken, auf die Sie geklickt haben. Ein Rechtsklick innerhalb
einer Auswahl lässt diese unverändert.

Die **Teilwort-Navigation** bewegt und löscht nach camelCase- und snake_case-Teilen:
Das Durchschreiten von `getUserName` landet auf `get`, `User`, `Name`, und Akronyme werden
korrekt getrennt (`HTMLParser` ergibt `HTML` und `Parser`). Diese haben keine Standardtaste, also
belegen Sie sie unter Einstellungen → Tastenbelegungen, wenn Sie `Ctrl+Alt+←/→` von VS Code möchten.

**Einrückung umwandeln** schreibt den *führenden* Leerraum der ganzen Datei zwischen
Tabs und Leerzeichen um. Ausrichtung innerhalb einer Zeile und der Inhalt von Zeichenketten bleiben unberührt, und
jede Richtung kehrt die andere um. **In Tabulatoren / in Leerzeichen umwandeln** (Tabify / Untabify) arbeiten
umgekehrt und wandeln Leerraumfolgen an beliebiger Stelle in der Auswahl (oder im Puffer) anhand
der Tabulatorbreite um. **An Regex ausrichten** füllt die Zeilen einer Auswahl mit Leerzeichen auf, sodass ein regulärer
Ausdruck in einer Spalte bündig steht; so richten Sie einen Block von `=`-Zuweisungen
aus. Es fügt nur Leerzeichen hinzu, daher ändert ein erneutes Ausführen nichts.

**Mit Syntaxhervorhebung kopieren** legt neben dem reinen Text ein farbiges HTML-Format in die
Zwischenablage, sodass Code, der in Slack, eine E-Mail oder ein Dokument eingefügt wird, seine
Hervorhebung behält. Das ist für gewöhnliches Kopieren standardmäßig an (Einstellungen → Editor →
Zwischenablage, oder `view.toggleCopyWithHighlighting`) und verwendet eine helle Palette im GitHub-Stil, da
eingefügter Code meist auf hellem Hintergrund landet. Der ausdrückliche Befehl ignoriert
sowohl die Einstellung als auch die Größenbegrenzung. Reiner Text liegt immer ebenfalls in der Zwischenablage, sodass
das Einfügen in ein Feld für reinen Text unverändert bleibt.

## Abkürzungen

Ein Wörterbuch für Textersetzungen: Definieren Sie eine kurze Abkürzung, die zu längerem
Text erweitert wird. Erweitern Sie das Wort vor dem Cursor bei Bedarf mit `C-x a e`, oder schalten Sie den
**Abkürzungsmodus** (`view.toggleAbbrevMode`) ein, damit beim Tippen eines
Leerzeichens oder Satzzeichens automatisch erweitert wird. Definieren Sie eine neue mit `C-x a g`, und verwalten Sie das ganze
Wörterbuch unter **Einstellungen → Abkürzungen** (`abbrev.manage`).

Auf dieser Seite kann eine Erweiterung mehrere Zeilen umfassen. Änderungen gelten sofort,
ohne Schaltfläche Speichern: die Erweiterung, sobald Sie beim Tippen innehalten, die
Abkürzung selbst, wenn Sie Enter drücken oder ihr Feld verlassen. **Entfernen** fragt nach,
bevor es eine Abkürzung löscht. Eine Abkürzung, die eine andere wiederholt, ohne Rücksicht auf
Groß-/Kleinschreibung, wird mit einer Meldung abgelehnt, und die alte wird wiederhergestellt, weil
die eine die andere verdecken würde.

Eine Abkürzung kann neben Buchstaben und Ziffern auch Satzzeichen enthalten: `;sig`,
`e.g`, `adl-fn`. Wenn mehr als eine Abkürzung am Cursor endet, gewinnt die längste,
sodass `adl-fn` als sie selbst erweitert wird, auch wenn `fn` ebenfalls definiert ist.

Ihre getippte Groß-/Kleinschreibung wird auf die Erweiterung übertragen, sodass `btw` *by the way* ergibt, `Btw`
*By the way* und `BTW` *BY THE WAY*; eine kleingeschriebene Abkürzung behält
alle Großbuchstaben innerhalb ihrer Erweiterung.

Bei eingeschaltetem Abkürzungsmodus zeigt eine am Zeilenende vollständig ausgeschriebene Abkürzung
als gedämpften Text nach dem Cursor, was aus ihr wird (`btw → by the way`),
so wie es ein Snippet-Auslöser tut. **Tab** erweitert sie sofort, **Esc** blendet den
Hinweis aus, und das Tippen eines Leerzeichens oder Satzzeichens erweitert sie wie gewohnt. Der Hinweis ist Teil
der Autovervollständigung, erscheint also nicht, solange die Autovervollständigung ausgeschaltet ist, und ein
an derselben Stelle getippter Snippet-Auslöser behält Tab für sich.

## Das Bearbeitungsmodell von Emacs

Über die Tastenbelegung hinaus setzt Editora die Konzepte um, zu denen ein Emacs-Nutzer greift.
Den vollständigen Rundgang finden Sie unter [Emacs-Erbe](/features/emacs-heritage).

| Funktion | Tasten |
| --- | --- |
| Kill-Ring, Yank, Yank-Pop | `C-k` / `M-d` / `M-DEL` …, `C-y`, `M-y` |
| Mark-Ring, Mark zurückholen | `C-SPC`, `C-x C-SPC` |
| Einschränken / Erweitern | `C-x n n` / `d` / `f`, `C-x n w` |
| Rechtecke | `C-x r k` / `M-w` / `y` / `d` / `c` / `o` / `t` / `N` |
| Register | `C-x r s` / `i` / `SPC` / `j` |
| Query-Replace, Regex | `M-%`, `C-M-%` |
| Occur | `M-s o` |
| Universelles Argument | `C-u` |

Der **Kill-Ring** hält die letzten 120 Kills, und aufeinanderfolgende Kills sammeln sich in
einem Eintrag, sodass `C-k C-k C-k` und danach `C-y` alle drei Zeilen wiederherstellt. Kills werden weiterhin
in die Zwischenablage des Systems geschrieben, und Text, der in einer anderen Anwendung kopiert wurde, gewinnt gegenüber
einem veralteten Eintrag im Ring. *Bearbeiten: Aus Kill-Ring einfügen…*
wählt direkt einen älteren Eintrag. Der Ring gilt pro Fenster und lebt für die Sitzung.

Der **Mark-Ring** gilt pro Puffer. `C-SPC` merkt sich die Stelle, `C-x C-SPC` springt zurück
durch ältere Marken und herum bis dorthin, wo Sie angefangen haben, und Marken folgen ihrem Text,
wenn Sie darüber bearbeiten.

**Einschränken** (Narrowing) begrenzt den Puffer selbst und ist mehr als ein Anzeigefilter:
Suchen, Ersetzen, Makros und Alles auswählen sehen nur den Bereich. Der Editor sagt das
dort, wo Sie hinsehen: Ein bernsteinfarbenes Banner über dem Text nennt die zugänglichen
Zeilen (*Eingeschränkt auf die Zeilen 32–36 von 81*) und hat eine Schaltfläche **Erweitern**, und der
Rand behält beim Einschränken die Zeilennummern der Datei, sodass die erste Zeile des Bereichs
weiterhin 32 zeigt, nicht 1. **Ln** in der Statusleiste und die Zeilennummern
des Strukturfensters zählen genauso. Das bernsteinfarbene Abzeichen **Eingeschränkt · Erweitern** in der Statusleiste
zeigt den Zustand ebenfalls und erweitert auf Klick. Das Speichern schreibt immer die ganze Datei.
Die Unterstützung durch den Sprachserver ist beim Einschränken ausgesetzt, Lesezeichen, Notizen und
Haltepunkte werden erst wieder gespeichert, wenn Sie erweitern, und der Rückgängig-Verlauf wird an der
Grenze des Einschränkens verworfen (Bearbeitungen während des Einschränkens lassen sich normal rückgängig machen).

Das Werkzeugfenster **Struktur** (`tool.structure`) schränkt nach Symbol ein, mit einem
Schalter am Ende seiner Sortierzeile: **Auf Block einschränken**. Ein Klick schränkt
den Editor auf den eigenen Block des gewählten Symbols ein — bei einer eingerückten Methode auf die Methode
selbst — und schaltet den Modus ein; ist keine Zeile gewählt, wird der Block um die
Zeile des Cursors verwendet. Ein zweiter Klick zeigt wieder die ganze Datei und beendet den
Modus. Solange er an ist, schränkt ein Klick auf ein anderes Symbol oder Enter darauf auf
dieses ein, statt nur dorthin zu scrollen, sodass Sie eine Datei Funktion für Funktion
durchgehen können. Nur ein Aktivieren schränkt ein: Die Pfeiltasten, das Filterfeld und ein
Rechtsklick wählen eine Zeile aus und bewegen den Cursor innerhalb des Bereichs, mehr nicht.
Die Gliederung bleibt beim Einschränken die der ganzen Datei, mit den Zeilennummern der Datei;
Zeilen außerhalb des Bereichs sind gedämpft, und bei ausgeschaltetem Modus erweitert Enter auf einer
und springt dorthin. In Markdown schränkt der Schalter eine Überschrift auf ihren
Abschnitt ein. Er ist für eine Datei, die sich nicht einschränken lässt, deaktiviert und im einfachen
UI-Modus ausgeblendet. Über die Tastatur schaltet `f` ihn um, solange die Gliederung den Fokus hat, und der
Befehl `structure.narrowFold` lässt sich in jeder Tastenbelegung belegen. Der Schalter spiegelt
den Puffer: bernsteinfarben leuchtend, solange das Fenster ihn eingeschränkt hat, unbeleuchtet mit bernsteinfarbenem Rahmen,
solange ein Kürzel wie `C-x n n` es getan hat (ein Klick schränkt dann stattdessen auf den Block
ein). Erweitern auf beliebigem Weg — das Abzeichen, das Banner, `C-x n w` — beendet den
Modus. `C-x n d` und `C-x n f` suchen ihre Definition und ihren Block im ganzen
Dokument, wie Emacs es tut, sodass ein eingeschränkter Puffer auf die
umgebende Definition eingeschränkt werden kann.

**Rechtecke** wirken auf die Spalten zwischen Point und Mark, und jeder Befehl ist ein
Rückgängig-Schritt. Es sind Zeichenspalten, daher zählt ein Tab als eine, und das Rechteck
wird getrennt vom Kill-Ring gemerkt, wie in Emacs.

**Register** halten ein Stück Text oder eine Stelle, zu der Sie zurückkehren möchten, jeweils unter einem
Namen aus einer Taste:

| Registerbefehl | Befehl | Emacs-Taste |
| --- | --- | --- |
| Die Auswahl in ein Register kopieren (`C-u` schneidet sie aus) | `edit.copyToRegister` | `C-x r s` |
| Den Text eines Registers einfügen, Cursor davor | `edit.insertRegister` | `C-x r i` |
| Datei und Position des Cursors speichern | `edit.pointToRegister` | `C-x r space` |
| Zu einer gespeicherten Position springen | `edit.jumpToRegister` | `C-x r j` |
| Register auflisten | `edit.viewRegisters` | (Palette) |

Jeder Befehl liest den Namen des Registers aus der nächsten Taste, die Sie tippen, mit einer Eingabeaufforderung
in der Statuszeile; Escape, eine Bewegung des Cursors oder das Verlassen des Editors bricht ab.
Ein Sprung öffnet die Datei der Position, wenn sie geschlossen ist, und eine gespeicherte Position folgt
den Bearbeitungen ihrer Datei, solange diese Datei geöffnet ist. Ein ungespeicherter Puffer hat keine Position zum
Speichern. *Bearbeiten: Register auflisten* zeigt alle in einem Auswahlfenster, und die Wahl eines davon fügt
seinen Text ein oder springt zu seiner Position. Register leben für die Sitzung, ein Satz pro
Fenster. Nur die Emacs-Tastenbelegung belegt sie, aber jeder Registerbefehl ist in der
Palette.

**Query-Replace** hält bei jedem Treffer an und wartet: `y` oder Leertaste ersetzt, `n` oder
Backspace überspringt, `!` ersetzt alle übrigen, `.` ersetzt diesen und hört auf, und
`q`, Enter oder Escape beendet. Der Regex-Modus erweitert Gruppenverweise wie `$1`. In der
Emacs-Tastenbelegung führt `M-%` Query-Replace aus, statt den Ersetzen-Modus der Suchleiste
zu öffnen; die anderen Tastenbelegungen sind unverändert.

Das **Präfixargument `C-u`** gibt dem nächsten Befehl eine Anzahl: `C-u 5 C-n` bewegt
fünf Zeilen nach unten, `C-u 3 C-k` killt drei, `C-u 40 -` fügt vierzig Bindestriche ein. Ein bloßes
`C-u` ist 4, und jede Wiederholung multipliziert mit vier; Ziffern danach sind diese Zahl,
und `C-g` bricht ein halb getipptes Argument ab. `C-u C-SPC` ist als Sonderfall
pop-mark. Nur die Emacs-Tastenbelegung belegt `C-u`.

Manches aus Emacs ist bei der Portierung weggelassen:

- Eine Anzahl mit `C-u` wiederholt den nächsten Befehl. Sie ist kein echtes numerisches Argument, daher
  kehrt eine negative Anzahl eine Bewegung nicht um.
- Register halten nur Text und Positionen: Es gibt keine Zahlen-, Rechteck- oder
  Fensterkonfigurations-Register.
- Der Mark-Ring gilt pro Puffer; es gibt keinen globalen Mark-Ring über Puffer hinweg.
- Es gibt kein dabbrev. `M-/` öffnet stattdessen die Vervollständigung, wie `C-M-i`.

## String-Manipulation

Wandeln Sie den **Namensstil** der Auswahl oder des Bezeichners am Cursor um
(camelCase, PascalCase, snake_case, SCREAMING_SNAKE_CASE, kebab-case, dot.case),
mit einem *Namensstil durchwechseln*, das ein Token bei wiederholtem Drücken durch die Stile führt
(`edit.case.cycle`), und einem *Groß-/Kleinschreibung invertieren* (`edit.case.swap`). Umwandlungen ganzer Zeilen
wirken auf die Auswahl oder die ganze Datei: aufsteigend/absteigend sortieren
(zahlenbewusst, ohne Rücksicht auf Groß-/Kleinschreibung), nach Länge sortieren, umkehren, mischen, doppelte
oder leere Zeilen entfernen und Leerraum am Zeilenende kürzen. Jede ist ein Befehl in der Palette,
oder Sie erreichen alle aus einem filterbaren Auswahlfenster, *Bearbeiten: String-Manipulation…* (`C-c x`).

Zwei weitere Sortierungen stehen daneben: *Zeilen sortieren (Groß-/Kleinschreibung)*
(`edit.sortLinesCaseSensitive`) verwendet die reine Zeichenreihenfolge, sodass Großbuchstaben vor
Kleinbuchstaben kommen und Ziffern einzeln verglichen werden, und *Zeilen sortieren, eindeutig*
(`edit.sortLinesUnique`) sortiert in natürlicher Reihenfolge und behält von jeder Zeile eine.

*Passende Zeilen behalten…* (`edit.keepLines`) und *Passende Zeilen entfernen…*
(`edit.removeLines`) fragen nach einem regulären Ausdruck und behalten oder entfernen die Zeilen,
die darauf passen, in den Zeilen der Auswahl oder der ganzen Datei, wie keep-lines und
flush-lines von Emacs.

*Zahl erhöhen* (`edit.incrementNumber`, `C-c =`) und *Zahl verringern*
(`edit.decrementNumber`, `C-c -`) ändern die Zahl an jedem Cursor oder die nächste
in seiner Zeile; bei einer Auswahl die erste Zahl darin. Sie verstehen
negative Zahlen (`x = -1`, während `a-1` eine Subtraktion ist), behalten führende Nullen (`007`
wird zu `008`), behalten Groß-/Kleinschreibung und Breite einer Hexadezimalzahl (`0x0f` wird zu
`0x10`) und kommen mit Zahlen jeder Größe zurecht. `C-u 10 C-c =` geht in Zehnerschritten. Die GUI-Tastenbelegungen
überlassen sie der Palette.

Die Befehle zum **Kodieren und Dekodieren** schreiben den ausgewählten Text um, an jeder Auswahl
gleichzeitig, als ein Rückgängig-Schritt. Sie brauchen eine Auswahl. Kann ein Dekodieren auch nur
eine der Auswahlen nicht lesen, ändert sich nirgends etwas, und die Statuszeile sagt das.

| Kodieren / Dekodieren | Befehle | Was es tut |
| --- | --- | --- |
| Base64 | `edit.encode.base64` / `edit.decode.base64` | Die UTF-8-Bytes des Texts als Base64; das Dekodieren akzeptiert das Standard- und das URL-sichere Alphabet und ignoriert Leerraum |
| URL | `edit.encode.url` / `edit.decode.url` | Prozentkodierung, mit Leerzeichen als `%20`; das Dekodieren liest auch `+` als Leerzeichen |
| JSON-String | `edit.escape.json` / `edit.unescape.json` | Maskiert für die Verwendung innerhalb eines JSON-Strings, ohne die Anführungszeichen hinzuzufügen |
| HTML | `edit.escape.html` / `edit.unescape.html` | Maskiert `&`, `<`, `>`, `"` und `'`; das Demaskieren kennt die gängigen benannten Entitäten und jede numerische und lässt unbekannte unverändert |
| Unicode | `edit.escape.unicode` / `edit.unescape.unicode` | Jedes Nicht-ASCII-Zeichen als `\uXXXX`-Escape, und zurück |

## Hex-Ansicht

Das Öffnen einer **Binärdatei** (eine ausführbare Datei, ein Archiv, `.class` und so weiter) zeigt einen
schreibgeschützten `offset | hex | ASCII`-Dump statt unleserlichem Text. PDFs und Bilder
sind die Ausnahme: Sie öffnen sich in ihrer eigenen Seiten- bzw. Bildansicht. Binärdateien
werden am Inhalt erkannt, und große Dateien zeigen ihren ersten Teil mit einem
Hinweis auf die Kürzung. *Ansicht: als Hex öffnen* (`view.openAsHex`) erzwingt das Öffnen der Bytes einer beliebigen Datei
als Hex, und *Ansicht: als Text öffnen* wechselt zurück.

Das Kontextmenü des Dumps hat **Kopieren** und **Alles auswählen**, und Bearbeiten → Kopieren und
Alles auswählen wirken mit ihren Tasten darauf, solange er die Tastatur hat. Sein Tab ist ein
Tab wie jeder andere: Er hat das vollständige Tab-Menü, kann angeheftet werden, und **Geschlossenen Tab
wieder öffnen** bringt ihn als Hex zurück.

![sample.bin schreibgeschützt in der Hex-Ansicht geöffnet: eine Offset-Spalte, sechzehn Bytes pro Zeile in Hex und die druckbaren Zeichen rechts](/screenshots/docs/hex-viewer.png "Eine Binärdatei öffnet sich als Dump aus Offset, Hex und ASCII.")

## Schreibschutz und Ansichtsmodus

Schalten Sie einen Puffer mit `C-x C-q` auf schreibgeschützt, damit er nicht versehentlich bearbeitet wird.
Tippen und Bearbeitungsbefehle sind gesperrt, während Hervorhebung, Faltung, Suche und
Kopieren weiter funktionieren. Eine Datei, die auf dem Datenträger nicht beschreibbar ist, öffnet sich automatisch schreibgeschützt
und wird nie stillschweigend ersetzt: Speichern fragt zuerst nach (einmal pro Datei),
und das automatische Speichern meldet, dass es nicht schreiben kann. Ein **Ansichtsmodus-Banner** wie in Word legt sich über den Editor, mit
einer Schaltfläche *Bearbeitung aktivieren*, wenn die Datei beschreibbar ist, und solange sie schreibgeschützt ist,
blättert **Leertaste** nach unten und **Backspace** nach oben wie in einem Pager.

Manche Dateien sind langsam oder riskant zu bearbeiten, daher öffnet ein Tab eine solche beim ersten Laden
im Ansichtsmodus, und das Banner sagt, warum:

- **Eine Datei mit 200.000 Zeilen oder mehr** oder mit 16 MB oder mehr. Sie öffnet sich im
  [Modus für große Dateien](/docs/troubleshooting#performance), der kein Rückgängig aufbewahrt.
- **Eine Datei mit einer Zeile von einer Million Zeichen oder mehr** (1.048.576). Eine solche
  Zeile ist zu breit, um schnell gesetzt zu werden, daher öffnet sich auch diese Datei ohne Rückgängig.
- **Minifizierter oder generierter Code**: eine Datei mit mindestens 100.000 Zeichen, deren
  Zeilen im Schnitt 500 Zeichen oder mehr lang sind, etwa `dist/bundle.min.js`. Sie behält
  Rückgängig. Markdown, Typst, reiner Text, Logs, CSV und TSV, Markwhen und Diffs gelten nie
  als minifiziert, da ihre langen Zeilen Absätze oder Datensätze sind.

**Bearbeitung aktivieren** macht die Datei bearbeitbar, und ein erneutes Laden versetzt sie nicht
zurück in den Ansichtsmodus. Solange eine bearbeitbare Datei kein Rückgängig hat, zeigt die Statusleiste
**Bearbeitbar, ohne Rückgängig**; ihr Tooltip sagt, warum, und ein Klick darauf macht die Datei
wieder schreibgeschützt. Unter [Dateien ohne Rückgängig](/docs/undo-history#files-without-undo)
steht, wie Massenbearbeitungen dort sicher bleiben.

![Eine Textdatei, die auf dem Datenträger schreibgeschützt ist, geöffnet mit dem Ansichtsmodus-Banner darüber: Diese Datei ist zum Ansehen geöffnet, Leertaste blättert nach unten, Rücktaste nach oben, und rechts Schreibgeschützt auf der Festplatte (keine Schreibberechtigung); die Statusleiste zeigt Schreibgeschützt](/screenshots/docs/view-mode.png "Eine Datei ohne Schreibberechtigung öffnet sich im Ansichtsmodus, und das Banner sagt, warum.")

Bei vorhandenen lokalen Dateien schreibt Speichern einen vorbereiteten Ersatz und tauscht ihn erst
dann ein, wenn der vollständige neue Inhalt bereit ist. Kann Editora keine
sichere Zwischendatei anlegen, schlägt das Speichern fehl, ohne die vorhandenen Bytes anzurühren. Eine
fest verlinkte Datei (Hardlink) oder eine, die einem anderen Benutzer gehört, wird stattdessen direkt überschrieben, sodass
jeder Name der Datei den neuen Inhalt bekommt und ihr Besitzer erhalten bleibt.

Eine Datei, deren Kodierung Editora nicht erkennen kann, etwa eine Shift_JIS- oder GBK-Datei,
öffnet sich, ohne ein Byte zu verlieren, mit ihrer Kodierung in der Warnfarbe; siehe
[Dateikodierungen](/docs/workspace#file-encodings).

## Leerraum und das Spaltenlineal

Die Karte **Anzeige** unter Einstellungen → Editor schaltet Leerraummarkierungen, die
Lineale, Einrückungslinien, die Minimap und Zeilennummern um. Diese werden als
leichte Überlagerungen nur für die sichtbaren Zeilen gezeichnet, sodass sie auch bei
großen Dateien günstig bleiben. Die anderen Karten der Seite sind **Bearbeiten** (mehrere Cursor, automatisches
Umbenennen und Schließen von Tags, [HTML-Markup-Prüfungen](/docs/html#markup-checks),
Auto-Umbruch, der Symbolindex des Projekts),
**Zwischenablage**, **Einrückung**, **Speichern** (automatisches Speichern, Speichern als Administrator),
**Leistung**, **Logs**, **CSV**, **Dateivorschauen** und **Export & Druck**.
Solange der einfache UI-Modus an ist, sagt die Karte Anzeige, dass Zeilennummern, die
Minimap und Einrückungslinien ausgeblendet bleiben, egal was ihre Schalter sagen.

**Lineale** sind senkrechte Linien an gewählten Spalten, standardmäßig bei 80. Unter Einstellungen →
Editor nimmt **Lineale** eine Liste (`80, 120`; leer für keine), und **Lineale je
Sprache** nimmt Listen, die sie für einen Dateityp ersetzen
(`java: 100; python: 79, 88`; ein Dateityp, nach dessen Doppelpunkt nichts steht, hat keine Lineale). Die Namen sind die
Dateitypen aus der Liste **Dateitypen** der Seite Rechtschreibung (`java`, `python`,
`shell`…), in beliebiger Groß-/Kleinschreibung; sie werden kleingeschrieben gespeichert. Text, der sich nicht
lesen lässt, etwa eine Spalte über 1000 oder ein Name, den kein Dateityp hat, färbt das Feld
rot, mit dem Grund im Tooltip, und nichts wird gespeichert, bis Sie es korrigieren. Beide
Zeilen sind abgeblendet, solange **Lineale anzeigen** aus ist. In der Palette legt
*Editor: Lineale festlegen…* (`editor.setRulers`) die globale Liste fest und *Editor: Lineale
für diese Sprache festlegen…* (`editor.setLanguageRulers`) die für die Sprache der aktuellen Datei,
wobei eine leere Antwort zu den globalen Linealen zurückkehrt. Eine
`.editorconfig` kann das erste Lineal verschieben oder alle ausblenden; siehe
[Lineale und max_line_length](/docs/editorconfig#rulers-and-max_line_length).
*Ansicht: Lineale umschalten* (`view.toggleColumnRuler`) blendet sie ein oder aus.

**Einrückungslinien** sind feine senkrechte Linien auf jeder Einrückungsebene, durch
leere Zeilen fortgeführt und über eingeklappte Zeilen hinweg ausgelassen, in einer Farbe, die dem
Design folgt. Jede Linie steht auf der Spalte, an der der Text ihrer Ebene beginnt, gemessen
am Text, wie er gesetzt ist: Sie folgt dem Text, wenn die Zeilennummern breiter
werden oder ausgeschaltet sind und wenn sich die Schrift ändert, und sie fällt auf die Tabstopps
einer mit Tabs eingerückten Datei und auf die Leerzeichen einer Proportionalschrift. Wenn Sie
seitwärts scrollen, wird eine Linie, deren Spalte unter die Zeilennummern gewandert ist, ausgeblendet. Sie
sind standardmäßig an; schalten Sie sie unter Einstellungen → Editor oder mit *Ansicht:
Einrückungslinien umschalten* (`view.toggleIndentGuides`) aus. Im Zen-Modus, im einfachen
UI-Modus und im Modus für große Dateien sind sie ausgeblendet.

### Zeilenumbruch

Der Zeilenumbruch wird pro Art von Datei eingestellt. Markdown und reiner Text brechen lange Zeilen standardmäßig
auf die Editorbreite um, weil ihre Zeilen Absätze sind; Code tut das nicht
und scrollt stattdessen seitwärts. Jede Art hat ihre eigene Zeile unter **Einstellungen → Editor →
Anzeige**:

| Einstellungszeile | Gilt für | Standard |
| --- | --- | --- |
| Lange Zeilen in Code umbrechen | Jede Sprache außer Markdown und reinem Text | Aus |
| Lange Zeilen in Markdown und reinem Text umbrechen | Markdown und reiner Text | An |

*Ansicht: Zeilenumbruch umschalten* (`view.toggleWordWrap`, ohne Standardtaste) schaltet die Zeile
um, die für die Datei im Vordergrund gilt, und die Statusleiste sagt, welche davon sie geändert hat.

Ein Puffer, der eine Zeile mit 10.000 Zeichen oder mehr bekommt oder eine Folge von 2.000
Zeichen ohne Leerzeichen darin (eine minifizierte Datei, ein eingefügter `data:`-URI), bleibt
ungebrochen, weil das Umbrechen solchen Texts sehr langsam ist. *Ansicht: Zeilenumbruch umschalten*
bricht diesen Puffer trotzdem um.
