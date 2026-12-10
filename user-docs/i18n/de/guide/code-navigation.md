---
title: Code-Navigation
description: "Der Projekt-Symbolindex, fixiertes Scrollen, Definition einsehen, Vorschau-Tabs, zugehörige Dateien und Sprünge, ohne die eigene Position zu verlieren."
source: edbc2620efc9
---

Diese Seite behandelt zwei Seiten der Bewegung im Code. **Reichweite** heißt, ob sich etwas
überhaupt finden lässt; darum kümmert sich der Symbolindex, der ohne Server auskommt. **Fluss**
heißt, ob Sie springen können, ohne Ihre Position zu verlieren; darum kümmern sich die Befehle zum
Einsehen, für Vorschauen und für zugehörige Dateien.

Für Auswahllisten, Suchen und die projektweite Suche siehe
[Navigation & Suche](/docs/navigation).

## Zu Symbol im Projekt springen

**Zu Symbol im Projekt springen** (`index.gotoSymbol`) findet eine Klasse, Methode oder
Funktion irgendwo im Projekt, **ohne dass ein Sprachserver installiert ist**. Editora
bringt einen eigenen Scanner für Deklarationen mit, daher funktioniert der Befehl schon beim ersten
Start und in jeder Sprache, die eine Grammatik mitbringt, aber keinen Server hat. Ein Projekt in einem
[Remote-Ordner](/docs/remote) hat keine Symbole.

![Die Auswahlliste „Zu Symbol im Projekt springen“ mit Klassen und Methoden, deren Namen zu Keymap passen, jeweils mit Datei und Zeile](/screenshots/features/code-navigation.png "Zu Symbol im Projekt springen, ohne laufenden Sprachserver.")

Er deckt Java, Kotlin, Groovy, Scala, Clojure, C#, Python, JavaScript, JSX,
TypeScript, TSX, Go, Dart, Rust, C, C++, Ruby, Elixir, PHP, Shell und Lua ab. Er
erfasst
die Arten von Symbolen, die ein Muster zuverlässig erkennen kann: Typ, Interface, Enum,
Methode, Funktion, Feld, Variable und Modul. LSP kennt sechsundzwanzig Arten, und die meisten
davon lassen sich nur mit echter Typauflösung auseinanderhalten.

In Clojure erfasst er den Namespace und die Definitionen, die in der ersten Spalte stehen
(`def`, `defonce`, `defn`, `defn-`, `defmacro`, `defmulti`, `deftest`,
`defprotocol`, `definterface`, `defrecord`, `deftype`), sodass eine Form in einem
`(comment …)`-Block ausgelassen wird. In Groovy werden `task foo(…)` und die anderen Aufrufe
eines Gradle-Builds nicht für Methoden gehalten.

In Shell-Skripten erfasst er Funktionen in jeder üblichen Form (`name()`,
`function name`, `name ()` mit der Klammer in der nächsten Zeile), einschließlich Namen
wie `mylib::helper`, `lib.fn` und `my-fn`. Er erfasst auch Variablen auf Skriptebene,
die am Zeilenanfang mit `readonly`, `declare`, `typeset`
oder `export NAME=` deklariert werden. Die `local`-Variablen einer Funktion und einfache
Zuweisungen wie `x=1` werden ausgelassen. Text in einem Here-Document oder in einer Zeichenkette in
Anführungszeichen, die über mehrere Zeilen geht, wird übersprungen, sodass ein generiertes Skript oder
eine Hilfemeldung nichts hinzufügt. Ein Skript ohne Dateiendung, etwa `bin/release`, wird anhand seiner
`#!`-Zeile indiziert.

In Python erfasst er Klassen, Funktionen und Methoden (auch `async def`),
in Großbuchstaben geschriebene Konstanten am Zeilenanfang (`MAX_SIZE = 10`) und Typ-Aliase
(`type Vector = list[float]`, `Json: TypeAlias = dict[str, object]`). Eine
Methode zeigt die Klasse, unter der sie eingerückt ist, verschachtelte Klassen eingeschlossen, sodass
`Point.norm` und das `norm` einer anderen Klasse unterscheidbar sind. Ein `def` oder `class` in
einer Zeichenkette oder einem Docstring wird übersprungen.

Derselbe Index steht hinter der Datei- und der Symbolhälfte von
[Überall suchen](/docs/navigation#search-everywhere),
[Zugehörige Datei](#go-to-related-file) und
[Gehe zur Definition ohne Sprachserver](#go-to-definition-without-a-language-server).

### Er wird erst bei Bedarf aufgebaut

Der Index wird **nicht** beim Öffnen eines Projekts aufgebaut, denn alle Dateien durchzugehen wäre
verschwendete Arbeit, wenn Sie nie nach einem Symbol fragen. Die erste Anfrage übernimmt den Durchlauf.
Er dauert bei einem Projekt mit 650 Dateien weniger als eine Sekunde und wird in der Statusleiste
angekündigt, damit es nicht nach einem Hänger aussieht. Danach wird der Index inkrementell
aktualisiert: Das Speichern einer Datei scannt nur diese Datei neu, aus dem Text, der schon im
Speicher liegt.

Es gibt keine zweite Dateisystemüberwachung; der [Projektbaum](/docs/workspace)
betreibt bereits eine, und eine Datei, die er als außerhalb des Editors geändert meldet, wird
von selbst neu gescannt. Kann der Baum eine Änderung nicht zuordnen (etwa bei vielen Dateien
auf einmal), wird der Index als veraltet markiert, und die nächste Anfrage durchläuft das
Projekt erneut. **Symbolindex neu aufbauen** (`index.rebuild`) erzwingt diesen Durchlauf.

Er beachtet Ihre `.gitignore` genauso wie „In Dateien suchen“ und der Projektbaum,
überspringt `node_modules` auch ohne `.gitignore` (siehe
[In Dateien suchen](/docs/navigation#find-in-files)),
überspringt Dateien über 2 MB und ist auf 20.000 Dateien und 400.000 Symbole begrenzt, damit
er im Hintergrund nicht unbegrenzt wachsen kann. Ist **.gitignore-Dateien und -Ordner von der
Suche ausschließen** ausgeschaltet, wird auch `node_modules` durchlaufen, aber erst
nach den eigenen Dateien des Projekts, sodass ein großes `node_modules` den Index nicht füllen
und Ihren eigenen Code verdrängen kann.

### Er meldet absichtlich zu wenig

Wenn der Scanner nicht sicher ist, erfasst er nichts. Eine fehlende Deklaration kostet
Sie einen Rückgriff auf die Suche, eine erfundene dagegen schickt Sie an eine Stelle, die
es nicht gibt.

Der Index ist ein **Rückgriff** für den Fall, dass kein Sprachserver läuft. Wo ein
[Sprachserver](/docs/lsp) läuft, ist dieser in jeder Hinsicht besser darin,
verwenden Sie dort also **LSP: Zu Symbol im Arbeitsbereich springen** (`lsp.gotoSymbol`).

Schalten Sie ihn unter **Einstellungen → Editor → Bearbeiten** („Projekt-Symbolindex (kein
Sprachserver nötig)“) oder mit `view.toggleSymbolIndex` aus. Das Ausschalten gibt die Symbole des
Projekts frei.

## Gehe zur Definition ohne Sprachserver

**LSP: Gehe zur Definition** (`lsp.gotoDefinition`) fragt zuerst den
[Sprachserver](/docs/lsp). Ist LSP ausgeschaltet, ist kein
Server für die Datei zuständig oder findet der Server nichts, schlägt Editora den Namen
am Cursor selbst nach: zuerst in den eigenen Deklarationen der Datei, dann im Symbolindex des
Projekts. Ein Treffer springt dorthin; mehrere öffnen die Symbolauswahl.
Die Statusleiste sagt, wenn der Index geantwortet hat oder dass keine Deklaration gefunden wurde.

Das funktioniert für die Sprachen, die der Index liest (siehe die Liste oben). In
JavaScript und TypeScript richtet sich die Suche in der Datei nach dem Gültigkeitsbereich: Ein
Parameter, eine lokale Variable oder eine `catch`-Bindung führt zu ihrer Deklaration in der
umschließenden Funktion bzw. dem umschließenden Block, und ein importierter Name zu seiner
`import`-Zeile, statt zu einem Namen auf oberster Ebene, der zufällig gleich lautet (siehe
[Sprachen](/docs/languages#javascript-and-typescript)). In anderen
Sprachen braucht der Befehl weiterhin einen Server. Ctrl+Klick auf einen Namen braucht ebenfalls
einen laufenden Server.

In einer HTML-Seite öffnen Gehe zur Definition und Ctrl/Cmd-Klick auf ein `href` oder `src`
die Datei, die der Link nennt, bei dem Element, das sein `#fragment` nennt, mit oder
ohne Server; siehe [Links folgen](/docs/html#following-links).

Halten Sie Ctrl (Cmd unter macOS) über dem Code, um zu sehen, wohin Ctrl/Cmd-Klick führen würde:
Das Symbol unter der Maus wird unterstrichen und der Zeiger wird zur Hand, wenn Gehe zur
Definition Sie von dort irgendwohin bringen kann, also bei einem Symbol, das der Sprachserver
auflöst, oder beim `href` oder `src` einer HTML-Seite. Klicken Sie, um dorthin zu gehen; lassen Sie
die Taste los, verschwindet die Unterstreichung. Nichts wird unterstrichen, wo ein Klick nichts
finden würde, ebenso wenig in einer Markdown-Datei (deren Links sind bereits als Links gestaltet)
oder in einer Datei, die im Modus für große Dateien geöffnet ist.

## Fixiertes Scrollen

**Fixiertes Scrollen** heftet die Köpfe der umschließenden Bereiche über dem sichtbaren Ausschnitt
an, sodass Sie tief in einer langen Methode noch die Klasse, die Methode und den Block sehen, zu dem
die Stelle gehört. Ein Klick auf eine angeheftete Zeile springt zu diesem Kopf. Die Köpfe sind die
Blöcke, die sich einklappen lassen, in Python ergeben sie sich also aus der Einrückung und brauchen keinen
Sprachserver.

Zwei Regeln sorgen dafür, dass es nicht im Weg ist:

- **Ein Kopf, der bereits auf dem Bildschirm steht, wird nicht angeheftet.** Ihn anzuheften würde
  die echte Zeile mit einer Kopie ihrer selbst verdecken.
- **Ist die Kette tiefer als die Obergrenze (5 Zeilen), bleiben die *äußersten* Einträge
  erhalten.** Den innersten Bereich können Sie aus dem Code vor Ihren Augen erschließen; der Typ
  auf Dateiebene ist am längsten außer Sicht.

Die Zeilen werden aus der Hervorhebung neu aufgebaut, die der Editor bereits angewendet hat, sie
stimmen also mit dem Bildschirm überein und kosten keine zusätzliche Tokenisierung. Ein angehefteter
Kopf beginnt in derselben Spalte wie der Code, hinter dem Rand, sodass er mit den Zeilen darunter
bündig ist. Es ist standardmäßig eingeschaltet und im
[Modus für große Dateien](/docs/troubleshooting#performance) zusammen mit den anderen Arbeiten pro
sichtbarem Ausschnitt ausgeschaltet. Schalten Sie es unter **Einstellungen → Editor → Anzeige** oder
mit `view.toggleStickyScroll` um.

## Definition einsehen

**LSP: Definition einsehen** (`lsp.peekDefinition`) zeigt eine Definition *über* dem
Editor und lässt Ihre Position, die Scrollposition und die Anzahl der Tabs, wie sie waren.

Oft brauchen Sie von einer Definition nur die Signatur und ein paar Zeilen des Rumpfs,
und dafür lohnt es sich nicht, Ihre Position zu verlassen. Die Einsicht zeigt ein paar Zeilen
Kontext und ein Dutzend Zeilen der Definition, mit Syntaxhervorhebung. **Enter** springt
tatsächlich dorthin, und **Esc** schließt die Einsicht.

Ein Ziel in einer Bibliothek ohne lesbare Datei fällt auf das vollständige Gehe zur Definition
zurück, statt einen Fehler zu melden.

Braucht einen [Sprachserver](/docs/lsp) für die Datei.

![Ein Einsichtsfenster über Main.java mit der Methode checkout aus Shelf.java in Zeile 39, die Definitionszeile hervorgehoben zwischen den umgebenden Zeilen, unten „Enter zum Öffnen · Esc zum Schließen“](/screenshots/docs/peek-definition.png "Definition einsehen bei einem Aufruf von checkout: der Rumpf der Methode, gelesen, ohne Main.java zu verlassen.")

## Definition im geteilten Fenster öffnen

**LSP: Definition im geteilten Fenster öffnen** (`lsp.gotoDefinitionInSplit`) öffnet die
Definition in einer neuen [Editorgruppe](/docs/workspace-layout#editor-groups-two-files-at-once) und lässt
den Ausgangspunkt, wo er war, sodass der Aufruf und das Aufgerufene gemeinsam auf dem Bildschirm stehen.

Eine Definition in *derselben Datei* springt ohne Teilung: Es gibt nur einen Tab, daher
würde die Teilung ihn verschieben und die Gruppe, aus der er kam, leer zurücklassen.

## Vorschau-Tabs

Beim Stöbern wird ein einziger Tab verwendet, egal wie viele Dateien Sie kurz ansehen. Das Blättern
mit den Pfeiltasten durch eine Auswahlliste oder das Folgen einer Definition, um zu sehen, was etwas
ist, verwendet einen einzigen Platz wieder, dessen Titel **kursiv** ist, um zu zeigen, dass er noch
nicht dauerhaft ist, nach derselben Idee wie die Markierung für ungespeicherte Änderungen.

Er wird zu einem dauerhaften Tab, wenn Sie sich auf ihn festlegen:

- **Bearbeiten der Datei** macht ihn dauerhaft, und
- **ausdrückliches Öffnen** (aus der Dateisuche, dem Projektbaum, von überall, wo es nicht nur
  ein kurzer Blick ist) macht ihn dauerhaft.

Eine bereits geöffnete Datei wird **nie** in den Platz **zurückgestuft**. Sie haben sie absichtlich
geöffnet, und im Platz würde sie ersetzt, sobald Sie das nächste Mal kurz etwas anderes ansehen.
Eine Datei mit ungespeicherten Änderungen wird ebenfalls nie wiederverwendet.

## Zugehörige Datei

**Gehe zu: Zugehörige Datei** (`nav.relatedFile`) ordnet einer Datei ihr Gegenstück zu: einen
Test und die Klasse, die er testet, einen Header und seine Implementierung, eine Komponente und ihr
Stylesheet. Es funktioniert in beide Richtungen, und von einem Test aus wird die getestete Klasse
zuerst angeboten. Der Befehl steht im Menü **Navigieren**, liegt in der Emacs-Tastenbelegung auf
`C-c S-t` und in der IntelliJ-Tastenbelegung auf Ctrl+Shift+T.

| Von | Bietet an |
| --- | --- |
| `Foo.java` | `FooTest.java`, `FooTests.java`, `FooSpec.java`, `FooIT.java` |
| `FooTest.java` | `Foo.java` |
| `test_foo.py` | `foo.py` |
| `foo.c` | `foo.h` |
| `foo.cpp` | `foo.hpp`, `foo.hxx`, `foo.h` |
| `util.ts` | `util.d.ts`, `util.js` |
| `util.d.ts` | `util.ts`, `util.js` |
| `util.mts`, `util.cts` | `util.d.mts` und `util.mjs`, `util.d.cts` und `util.cjs` |
| `Button.tsx` | `Button.jsx`, `Button.css`, `Button.scss` |
| `Button.jsx` | `Button.tsx`, `Button.css`, `Button.scss` |
| `app.js` | `app.ts`, `app.d.ts`, `app.css`, `app.scss`, `app.html` |
| `index.html` | die Stylesheets und Skripte, die sie lädt (`<link href>`, `<script src>`) |
| `site.css`, `main.js`, `main.mjs` | zuerst die Seiten des Projekts, die sie laden |
| `x_test.go`, `x.test.ts`, `x.spec.ts` | `x.go`, `x.ts` |

Die beiden Zeilen für Webseiten ergeben sich aus den Links der Seiten statt aus den Namen. Von einem
Stylesheet oder Skript aus liest Editora bis zu 500 der indizierten Seiten des Projekts, um die zu
finden, die es laden; diese Richtung braucht daher den
[Symbolindex](#go-to-symbol-in-project).

Das sind Konventionen, daher schlägt Editora Kandidatennamen in der Reihenfolge ihres Vorrangs vor
und bietet nur die an, die **existieren**. Eine Konvention, die in Ihrem Projekt nicht gilt, kostet
nichts, deshalb kann die Liste großzügig sein. Ein
Gegenstück liegt selten direkt neben seinem Partner (ein Test liegt unter `src/test`, ein
Header unter `include`), daher ist das benachbarte Verzeichnis nur der erste Ort, an dem gesucht wird;
der [Symbolindex](#go-to-symbol-in-project) kennt jede Datei im Projekt und
findet den Rest.

Ein Treffer wird geöffnet. Mehrere bieten eine Auswahlliste an, denn `Foo.css` und `Foo.scss` können
beide existieren, und nur Sie wissen, welche gemeint war.

Für eine Java-Klasse unter `src/main/java` ohne Test wird einer angeboten: Editora fragt, ob es
einen JUnit-5-Test im selben Paket unter `src/test/java` anlegen soll, dem Ordner, in dem
Maven und Gradle suchen, und öffnet ihn.

## Die eigene Position behalten

Ein Sprung (Gehe zur Definition, ein Klick in Struktur, ein Suchergebnis) scrollt seitlich
zur Spalte des Ziels wie auch zu seiner Zeile, sodass die Zeile nie mit abgeschnittenem Anfang
gezeigt wird und ein Ziel weit hinten in einer langen Zeile auf dem Bildschirm ist.

Drei Dinge wirken hier zusammen, und jedes ist dort dokumentiert, wo es zu Hause ist:

- [**Zurück und Vorwärts**](/docs/navigation#back-and-forward) gehen schrittweise durch die
  Sprungliste.
- [**Zuletzt besuchte Stellen**](/docs/navigation#recent-locations) listet die Spur der Sitzung mit
  der Zeile, in der Sie waren, und zeigt eine Vorschau, während Sie mit den Pfeiltasten hindurchgehen.
- [**Lesezeichen**](/docs/bookmarks-notes) markieren Stellen, zu denen Sie gezielt zurückkehren
  wollen, und ein **Kürzel** (mnemonic) macht aus einem davon eine einzelne Tastenfolge.

Jede Tastenbelegung belegt Zurück und Vorwärts; Lesezeichen haben nur in der
Emacs-Tastenbelegung Standardtastenfolgen. Definition einsehen ist in der
[IntelliJ-Tastenbelegung](/docs/keymaps#java-chords) (`Ctrl+Shift+I`) und der VS-Code-Tastenbelegung
(`Alt+F12`) belegt, und Zugehörige Datei in IntelliJ (`Ctrl+Shift+T`) und Emacs
(`C-c S-t`). Zu Symbol im Projekt springen, Zuletzt besuchte Stellen und Definition im geteilten
Fenster öffnen haben keine Standardtastenfolge. Belegen Sie die, die Sie verwenden, unter
**Einstellungen → Tastenbelegungen**.
