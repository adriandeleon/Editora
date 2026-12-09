---
title: Code navigieren & lesen
description: "Gehe zur Definition, Referenzen, Symbole, Aufruf- und Typhierarchie, Hover, Signaturhilfe, Inlay-Hinweise, Code-Lenses und Diagnosen von einem Sprachserver."
source: f992b4dadda2
---

Was ein [Sprachserver](/docs/lsp) beiträgt, um sich im Code zurechtzufinden und ihn zu lesen.

## Navigation

| Funktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Gehe zur Definition | `lsp.gotoDefinition` | `M-.` | CUA, Sublime Text, VS Code: F12; IntelliJ: Ctrl+B |
| Definition einsehen | `lsp.peekDefinition` | (Palette) | VS Code: Alt+F12; IntelliJ: Ctrl+Shift+I |
| Definition im geteilten Fenster öffnen | `lsp.gotoDefinitionInSplit` | (Palette) | — |
| Gehe zur Implementierung | `lsp.gotoImplementation` | `C-c l i` | VS Code: Ctrl+F12; IntelliJ: Ctrl+Alt+B |
| Gehe zur Typdefinition | `lsp.gotoTypeDefinition` | `C-c l d` | IntelliJ: Ctrl+Shift+B |
| Gehe zur Deklaration | `lsp.gotoDeclaration` | (Palette) | — |
| Referenzen suchen | `lsp.findReferences` | `M-S-/` | CUA, VS Code: Shift+F12; IntelliJ: Alt+F7 |
| Zu Symbol im Arbeitsbereich springen | `lsp.gotoSymbol` | `M-g s` | Sublime Text: Ctrl+Shift+R; VS Code: Ctrl+T; IntelliJ: Ctrl+N |
| Aufrufhierarchie | `lsp.callHierarchy` | `C-c l c` | IntelliJ: Ctrl+Alt+H |
| Typhierarchie | `lsp.typeHierarchy` | `C-c l h` | IntelliJ: Ctrl+H |
| Nächstes / vorheriges Problem | `lsp.nextProblem`, `lsp.previousProblem` | `M-g M-n`, `M-g M-p` | CUA, Sublime Text, VS Code: F8; IntelliJ: F2 |
| Problem an der Einfügemarke zeigen | `lsp.problemAtCaret` | `C-c l e` | IntelliJ: Ctrl+F1 |

Die Spalte **Emacs-Taste** ist die Standard-Tastenbelegung Emacs; **Andere Tastenbelegungen** nennt
die Tastenkombinationen, die die Tastenbelegungen CUA, Sublime Text, VS Code und IntelliJ IDEA belegen (— wo
keine es tut). Unter macOS verwenden diese meist ⌘ statt Ctrl; die
[Tastenkürzel-Referenz](/keybindings) listet jede Tastenbelegung auf.

![Shelf.java mit dem Cursor auf discountFor und darunter dem Werkzeugfenster Verweise: 2 Verweise auf discountFor in 2 Dateien, einer in Shelf.java bei 48:41 mit seiner Zeile und einer in ShelfTest.java](/screenshots/docs/lsp-references.png "Referenzen in einem Java-Projekt suchen, nach Datei gruppiert.")

In den Werkzeugfenstern Verweise und Hierarchie hat das Kontextmenü einer Zeile (oder die
Menütaste, Shift+F10) Öffnen und Kopieren, und das Kürzel zum Kopieren kopiert die ausgewählte Zeile;
die Befehle sind Verweise: Verweis öffnen / Zeile kopieren
(`references.openSelected`, `references.copySelected`) und Hierarchie: Deklaration
öffnen / Namen kopieren (`hierarchy.openSelected`, `hierarchy.copySelected`).

Die Befehle für Sprünge, Referenzen und Hover stehen auch im Kontextmenü des Editors,
solange ein Server aktiv ist, in einem einzigen Untermenü **LSP**, und Sie können
ein Symbol mit **Ctrl/Cmd-Klick** anklicken, um zu seiner Definition zu springen. **Gehe zur Implementierung**
und **Gehe zur Typdefinition** kommen nur dann in dieses Menü, wenn der Server
sie unterstützt; es bietet also nie einen toten Eintrag an. **Gehe zur Supermethode** (Menü
Navigieren und, für Java, dieses Untermenü) springt von überall in einer Methode, ihr `@Override`
und Javadoc eingeschlossen, zu der Methode, die sie überschreibt oder implementiert. Das gilt auch für die
Methode einer anonymen Klasse, wo immer die Klasse steht: in einer Methode, einem Feld, einem
Initialisierer oder einer Enum-Konstante. Die Typhierarchie ergänzt, was der Server
übersieht, sodass eine Default-Methode eines Interfaces und eine Methode, die zwei Interfaces deklarieren, beide
ein Ziel haben; von zwei, bei denen eine die andere überschreibt, wird die nähere
angeboten. Eine statische oder private Methode oder eine andere Überladung hat keine Supermethode. In
einem Lambda springt es zur Methode des funktionalen Interfaces, in einem Konstruktor zum
Superkonstruktor, den er aufruft (auch über `this(...)`), und von einer Klasse zu ihren
Supertypen, die Oberklasse zuerst, und jeder mit seinem Typ benannt (nie
`java.lang.Object`, wie in IntelliJ). Auf einer anonymen Klasse selbst (ihrem Kopf,
vom Namen des Typs bis zu ihrer `{`, oder einem Feld darin) öffnet es den Typ, den die Klasse
instanziiert, auch bei einem verschachtelten Typ, der mit `<>` geschrieben ist, etwa
`new Outer.Mid.Sink<>() {…}` oder einem importierten `Map.Entry`. Ein Kommentar direkt über einer
Methode, Javadoc oder `//`, zählt zur Methode. Mehrere Ziele öffnen eine Auswahlliste,
und es funktioniert genauso in einem Tab mit Bibliotheksquelltext.

Das Untermenü ändert nicht, welche Aktionen ein Server beisteuert. Ein
Server mit vollem Funktionsumfang bietet bis zu acht. Sie zu gruppieren hält Ausschneiden, Kopieren, Einfügen
und die Rechtschreibvorschläge oben im Menü und kennzeichnet Einträge wie
„Gehe zur Definition“ als vom Sprachserver stammend.

Wenn eine Implementierung im JDK oder in einer Abhängigkeit liegt, listet Gehe zur Implementierung
jede Implementierung in einer Auswahlliste auf, jede mit ihrem Paket und eine verschachtelte
Klasse mit ihrem eigenen Namen (`AbstractList.SubList`), und öffnet die gewählte als
schreibgeschützten Quelltext.

**Referenzen suchen** und Gehe zur Implementierung listen mehrere Ergebnisse in einem durchsuchbaren
Werkzeugfenster **Verweise** (`tool.references`) auf, nach Datei gruppiert, mit Zeile und
Vorschau; ein einzelnes Ergebnis springt direkt dorthin. Hat die Datei einen offenen Tab,
ist die Vorschau die Zeile des Verweises mit der Syntaxhervorhebung des Editors, im
aktiven Farbdesign des Editors; bei einer Datei ohne Tab wird die Zeile im Hintergrund von der Festplatte gelesen
und einen Moment später eingefügt. Der Kopf jeder Datei nennt ihren
Ordner, sodass sich zwei `Main.java` in verschiedenen Paketen unterscheiden lassen, die Zusammenfassung
nennt, wonach gesucht wurde („5 Verweise auf area in 4 Dateien“), und ein Verweis,
der das Symbol schreibt (eine Zuweisung, `+=`, `++`), ist mit **(Schreibzugriff)** markiert. Die
Deklaration selbst wird nicht aufgeführt; Referenzen suchen auf einem unbenutzten Symbol sagt also,
dass es keine gibt. Eine Anfrage, die fehlschlägt oder in eine Zeitüberschreitung läuft, sagt das, statt „Keine
Verweise“.

**Zu Symbol im Arbeitsbereich springen** öffnet eine Live-Suche über jedes Symbol im
Projekt, Methoden eingeschlossen, mit JDK- und Bibliothekstypen nach den eigenen des Projekts,
gekennzeichnet mit ihrem Modul oder Jar. Wo der Server seine Treffer sendet, während er sie
findet (Pyright tut das), füllt sich die Liste, während die Suche noch läuft, und die
Zeile, zu der Sie gegangen sind, bleibt ausgewählt. Mit einem laufenden Java-Server listet
[Überall suchen](/docs/navigation#search-everywhere) diese Bibliotheksklassen
ebenfalls auf, in derselben Reihenfolge. Wo kein Server läuft, beantwortet Editoras eigener
[Projekt-Symbolindex](/docs/code-navigation#go-to-symbol-in-project) dieselbe
Frage.

**Definition einsehen** zeigt die Definition über dem Editor, statt Sie
dorthin zu bringen, und lässt Ihre Position, die Bildlaufposition und die Anzahl der Tabs, wo sie waren; Enter
führt den echten Sprung aus. **Definition im geteilten Fenster öffnen** zeigt die Definition in
einer neuen Editorgruppe neben dem Code, der auf sie verweist. Beides wird unter
[Code-Navigation](/docs/code-navigation) behandelt.

**Definitionen in Bibliotheken funktionieren auch.** Eine Java-Definition, die im
JDK oder in einer Abhängigkeit liegt, wird vom Server geholt und in einem schreibgeschützten,
hervorgehobenen Tab auf der Deklaration geöffnet, nicht am Anfang ihres Javadoc. In diesem
Tab arbeitet der Sprachserver weiter: Gehe zur Definition, Hover, Referenzen suchen
(das die Aufrufe Ihres Projekts findet), Gehe zur Implementierung, Typdefinition und
Deklaration, Definition einsehen und beide Hierarchien, weiter in eine andere Bibliotheksklasse
oder zurück in Ihren eigenen Code. Definition einsehen auf einem Bibliotheksmitglied zeigt dessen
Quelltext im Einsehen-Fenster, statt einen Tab zu öffnen.

**Aufruf- und Typhierarchie** öffnen sich in einem Werkzeugfenster **Hierarchie**. Die Aufrufhierarchie
zeigt, wer die Methode unter dem Cursor aufruft oder was sie aufruft (umschalten mit
Aufrufer / Aufgerufene); ein Mitglied, das mehr als einmal aufgerufen wird, ist eine Zeile mit seiner
Anzahl, wie in `append(String) ×2`. Die Typhierarchie zeigt die Supertypen und
Subtypen eines Typs, und auf einem Interface öffnet sie sich mit den Subtypen, seinen Implementierungen.
Jede Ebene wird beim Aufklappen vom Server geholt, und Enter oder ein
Doppelklick springt zu jedem Eintrag, auch zu einem aus dem JDK oder einer Bibliothek.

**Nächstes Problem** und **Vorheriges Problem** bewegen den Cursor zum nächsten oder
vorherigen Fehler der Datei, am Ende wieder von vorn (zu ihren Warnungen, wenn sie keine Fehler hat), und sagen,
was er ist; **Problem an der Einfügemarke zeigen** nennt das Problem unter dem Cursor oder das
schwerste in seiner Zeile. In einer Logdatei gehen sie stattdessen durch deren Warnungen und Fehler
(siehe [den Log-Viewer](/docs/log-viewer)). Die Tastenbelegungen CUA und Sublime
legen sie auf F8 und Shift+F8, wie VS Code.

## Den Code lesen

| Funktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Hover-Dokumentation | `lsp.hover` | `C-c h` | VS Code: Ctrl+K Ctrl+I; IntelliJ: Ctrl+Q |
| Signaturhilfe | `lsp.signatureHelp` | `C-c l s` (auch automatisch) | VS Code: Ctrl+Shift+Space; IntelliJ: Ctrl+P |
| Inlay-Hinweise umschalten | `view.toggleInlayHints` | (Palette) | — |
| Code-Lenses umschalten | `view.toggleCodeLens` | (Palette) | — |

Die **Hover-Dokumentation** öffnet sich in einem Popup am Cursor. Lange Dokumentation, etwa die
Manpage, die bash-language-server für einen Befehl wie `ls` zeigt, scrollt in einem
Popup, das nicht höher als ein Teil des Fensters ist. **Page Down** und **Page Up** scrollen es
mit der Tastatur (und `C-v` / `M-v` in der Emacs-Tastenbelegung); Escape schließt es. Eine
Manpage bekommt ihre vollen 80 Spalten.

![Ein Hover-Popup über discountFor in Shelf.java mit der Signatur Discount com.example.shelf.Pricing.discountFor(Item item), ihrem Javadoc und ihrem Parameter](/screenshots/docs/lsp-hover.png "Hover-Dokumentation: Signatur und Javadoc am Cursor.")

Die **Signaturhilfe** zeigt die Liste der Überladungen des Servers, wenn Sie in einem Aufruf `(` oder `,`
tippen: die aktive Signatur mit dem aktuellen Parameter hervorgehoben, einen Zähler *n/m*
für die Überladungen und die Dokumentation der Signatur (für Java das Javadoc der Methode,
angeführt vom eigenen `@param`-Text des aktuellen Parameters). Sie folgt Ihrem Tippen, während
Argumente eingegeben werden, bleibt bei mehrzeiligen Aufrufen offen und lässt Sie mit
`lsp.nextSignature` und `lsp.previousSignature` zwischen Überladungen wechseln. Sie
schließt sich, wenn der Cursor den Aufruf verlässt, bei Escape oder beim Scrollen. Abgeschlossene
Aufrufe ohne Argumente und Methodenreferenzen öffnen kein überflüssiges Signatur-Popup.


**Inlay-Hinweise** sind die Anmerkungen des Servers zu Parameternamen und abgeleiteten Typen,
in grauer Kursivschrift inline gezeichnet, an der Stelle, die sie beschreiben. Sie sind **standardmäßig
aus**; schalten Sie sie in der Karte **Sprachserver-Funktionen** unter Einstellungen →
Code-Vervollständigung oder mit `Toggle Inlay Hints` ein. Ein Hinweis behält den Abstand, den der Server
verlangt, sodass sich der Typ eines Lambdas als `String s ->` liest. Fährt man mit der Maus über einen Hinweis, zeigt sich, was der
Server dazu sagt (rust-analyzer und der TypeScript-Server erklären dort einen Typ),
und Ctrl-Klick (Cmd-Klick unter macOS) auf einen Hinweis, dessen Typ der Server
findet, springt zur Definition dieses Typs. Ein Hinweis, den der Server in den
Code schreiben kann (`: i32` von rust-analyzer nach einem `let`, die Typannotationen von basedpyright),
sagt das beim Darüberfahren: Doppelklicken Sie darauf, und er wird zu Text, als ein Rückgängig-Schritt.
Standardmäßig erscheint ein Hinweis für Parameternamen
nur dort, wo das Argument ein Literal ist; **LSP: Filter für Inlay-Hinweise festlegen**
(`lsp.setInlayHintMode`) wechselt zwischen dem und Hinweisen bei allen Argumenten. Typhinweise werden nie gefiltert; in Java
zeigen sie den abgeleiteten Typ eines `var` und der Parameter eines Lambdas. Argumente,
die nur nummeriert benannt sind (`List.of(e1: 1, e2: 2)`), bekommen keinen Hinweis. Ausgeschaltet kosten sie
nichts. Nicht jeder Server liefert sie; Pyright zum Beispiel nicht. Wer in einer solchen Datei Inlay-Hinweise
einschaltet, bekommt das in der Statusleiste gesagt (*Inlay-Hinweise sind an, aber
Pyright liefert für diese Datei keine.*), und **Filter für Inlay-Hinweise festlegen** sagt, dass es
nichts zu filtern gibt, statt seine Liste zu öffnen. Das Einschalten von **Ansicht: Semantische
Hervorhebung umschalten** (`view.toggleSemanticHighlight`) gibt denselben Hinweis,
wenn der Server der Datei keine semantischen Tokens sendet, und die Datei behält die Farben ihrer
Grammatik.

**Code-Lenses** sind die Zahlen der Referenzen und Implementierungen vom Server, gezeichnet
nach einer Deklaration (`3 references`, `2 implementations`). Ein Lens leuchtet
unter dem Mauszeiger auf, und ein Klick öffnet, was er zählt. Ein Referenzen-Lens öffnet immer
das Werkzeugfenster **Verweise** mit ausgewählter erster Zeile, auch bei einer
einzigen Referenz und bei `0 references`, was die leere Liste zeigt. Ein
Implementierungen-Lens führt Gehe zur Implementierung aus. Hat eine Deklaration mehr
als einen Lens, fragt eine kurze Liste, welchen. Sie sind **standardmäßig aus**,
weil jede Zahl eine Suche auf dem Server ist; schalten Sie sie unter Einstellungen → Code-Vervollständigung
(„Code-Lenses“) oder mit `view.toggleCodeLens` (**Ansicht: Code-Lenses
umschalten**) ein. Wer sie in einer Datei einschaltet, deren Server keine liefert, etwa einer Python-Datei
unter Pyright, bekommt das in der Statusleiste gesagt.

Die **Hervorhebung von Vorkommen** braucht keinen Befehl: Lassen Sie den Cursor auf einem Symbol ruhen, und
jedes Vorkommen in der Datei bekommt eine dezente Tönung, wobei Schreibzugriffe (Zuweisungen) wärmer
getönt sind als Lesezugriffe. Sie ist semantisch statt textuell, sodass ein lokales `x` kein
unabhängiges Feld `x` aufleuchten lässt, und sie verschwindet, sobald sich der Cursor bewegt.

**Diagnosen** erscheinen als Wellenlinien im Text, im Werkzeugfenster **Probleme**
(`M-8`) und als Markierungen auf der Minimap und der Bildlaufleiste. Ein Hinweis (etwa die
Stufe „style“ von ShellCheck) wird als blasse gepunktete Linie statt als volle
Wellenlinie gezeichnet, Code, den der Server als unbenutzt markiert, etwa eine Variable, die nichts liest,
wird verblasst gezeichnet, und ein Aufruf, den der Server als veraltet markiert, wird durchgestrichen.
Diese Markierungen für Unbenutztes und Veraltetes werden im Fenster Probleme nicht aufgeführt und
vom Problemzähler nicht mitgezählt.

![Shelf.java mit einer roten Wellenlinie unter einem Typfehler in Zeile 44, einer roten Markierung in der Randspalte, dem Problemzähler oben rechts im Editor mit 1 und darunter dem Werkzeugfenster Probleme: 1 Problem in 1 Datei, gruppiert unter Java und Shelf.java](/screenshots/docs/lsp-problems.png "Diagnosen: eine Wellenlinie im Editor, ein Zähler oben rechts und das Fenster Probleme mit der Liste.")

Der **Problemzähler** oben rechts im Editor zeigt die Fehler
und Warnungen der Datei und eine gedämpfte Zahl der Hinweise (Informationen und Tipps, etwa
die Ratschläge von ShellCheck zum Quoting). Das grüne Häkchen bedeutet, dass der Server überhaupt keine
Probleme gefunden hat. Bis der Server
die Datei geprüft hat, steht dort **Analyse…** (bei Java, bis das Projekt geladen ist,
und erneut nach einem Neustart), und **Nicht geprüft**, wenn das Projekt der Datei nicht
importiert wurde. Seine Pfeile gehen zum vorherigen und nächsten Problem in dieser
Datei, Hinweise eingeschlossen, und ein Klick auf die Zahlen blendet Probleme ein oder aus. Solange
das Fenster Probleme offen ist, wählen seine Pfeile und **Nächstes Problem** / **Vorheriges
Problem** das erreichte Problem auch dort aus, und der Fokus bleibt im
Editor. Er wird ausgeblendet, wenn der Codebereich
schmaler als 520 Pixel ist. Wenn der Cursor auf einer Zeile ruht, in der der
Server **einen Fehler beheben** kann, erscheint in der
Randspalte eine rote **Glühbirne** mit einem `!`; eine gelbe markiert andere Schnellaktionen, die Korrekturen einer Warnung eingeschlossen.
Ein Klick darauf zeigt die Liste, die **Code-Aktionen** (`C-c l a` in Emacs, `Ctrl+.` in den
anderen Tastenbelegungen, in IntelliJ auch `Alt+Enter`) zeigt, für ihre eigene Zeile.
Refactorings, Quellaktionen und Add Javadoc, die ein Server fast
überall anbietet, lassen keine Glühbirne aufleuchten, und die Glühbirne verschwindet, sobald Sie ihre Zeile bearbeiten. In einer
Teilung erscheint sie nur in der Ansicht, in der Sie tippen; ein Tab, zu dem Sie zurückkehren, behält
sie; und ihre Farben stammen aus dem Editor-Design (in Summer Dark, Navy Dark, Fall
Dark und Blacky, deren Akzent das Gelb der Lesezeichen ist, nimmt die Glühbirne für Schnellaktionen
die Textfarbe an). Beide
lassen sich unter Einstellungen → Code-Vervollständigung → Sprachserver-Funktionen ausschalten.
Die **Vervollständigung** ist in
das Popup der [Autovervollständigung](/docs/languages#autocomplete) eingebunden, das jede Zeile behält, die der
Server sendet (`os.` in Python listet alle Mitglieder des Moduls). Hat der
Server nach 300 ms nicht geantwortet, wie es Pyright bei einer sehr großen Datei passieren kann,
zeigt das Popup die Zeilen, die Editora ohne ihn hat, mit **Warte auf Pyright …**
(oder dem Namen des Servers der Datei) darunter, und die Antwort des Servers ersetzt
sie, wenn sie kommt. Das Werkzeugfenster **Struktur**
baut seine Gliederung aus den Dokumentsymbolen des Servers auf, mit echten
Arten, Symbolen pro Art und Methodensignaturen. Bei einem Server, der seine Symbole
flach auflistet, wie bash-language-server, sind sie unter der Funktion verschachtelt, die
sie enthält, und eine Variable, die in einem Gültigkeitsbereich mehrfach zugewiesen wird, wird
einmal aufgeführt. In einer `pom.xml` benennt die Gliederung, was der XML-Server nur nach
Element auflistet: eine `dependency`, `plugin`, `exclusion` oder `extension` nach ihrer
`groupId:artifactId` und ein `profile`, `execution`, `repository` oder
`pluginRepository` nach seiner `id`, sodass aus fünf Zeilen „dependency“ eine Liste wird, aus der Sie
wählen können.

Jede Zeile im Fenster Probleme endet mit dem Code der Regel, wenn der Server
einen liefert, zum Beispiel `[SC2086]` (nicht aber die numerischen Problem-IDs von jdtls, die nirgendwohin
verweisen). Ein Rechtsklick auf eine Zeile bietet **Regeldokumentation öffnen**,
das die Seite der Regel öffnet (ShellCheck verlinkt jeden Code mit seinem Wiki), und
**Code kopieren**, das den Code in die Zwischenablage legt.

Die Java-Vervollständigung reagiert sofort nach einem Memberzugriff und beginnt die Vervollständigung von Bezeichnern
nach einer kurzen Pause. Ihr Dokumentations-Popup zeigt das Javadoc des Eintrags;
die **ausgeschlossenen Typen** in der Karte Sprachserver-Funktionen (die Liste von vscode-java,
`sun.*`, `com.sun.*`, `jdk.*` und Ähnliches, plus standardmäßig `java.awt.*`) werden nicht
angeboten, importiert oder von Zu Symbol springen und Überall suchen aufgeführt; statische Methoden von JUnit und Mockito
wie `assertEquals` und `mock` werden ohne Import angeboten, der
dann hinzugefügt wird; und in einem Argument oder einer Zuweisung bietet sie auch eine Aufrufkette an, die
den erwarteten Typ liefert, etwa `Collectors.toList()` innerhalb von `collect(`. Die
Liste vergleicht das Getippte mit dem Namen, nicht mit der Parameterliste. Enter und Tab übernehmen den ausgewählten Eintrag, ohne
zusätzlich einen Zeilenumbruch oder eine Einrückung einzufügen; vollständige Ergebnislisten filtern lokal,
und veraltete Anfragen werden abgebrochen, während Sie weitertippen. Überladungen bleiben
getrennt, Commit-Zeichen und Bereiche des Servers werden beachtet, und die Vervollständigung
von Methoden verwendet bereits vorhandene Klammern in der Datei, bevor sie Signaturhilfe
anfordert. Automatische Importe können weiterem Tippen gefahrlos folgen und bleiben für Rückgängig und Wiederholen
mit der Vervollständigung gruppiert; eine Antwort, die sich nicht mehr übertragen lässt, wird
verworfen, statt neueren Text anzutasten.

Die **Typgerechte Vervollständigung** (Bearbeiten → Typgerechte Vervollständigung; Ctrl+Shift+Space in den
IntelliJ-Tastenbelegungen) öffnet die Liste nur mit dem, was zu dem Typ passt, den der Code
am Cursor erwartet, und die Statusleiste nennt diesen Typ. Editora liest den Typ aus:

- einer Deklaration (`String s = `);
- einer Zuweisung, mit dem Typ, mit dem der Name deklariert wurde;
- `return`, mit dem Rückgabetyp der Methode;
- einer Bedingung (`if (`, `while (`, nach `&&`, `||` oder `!`), die
  `boolean` erwartet;
- dem Argument eines Aufrufs, mit dem Parameter, den die Signaturhilfe zeigt, in jeder
  Überladung, die der Aufruf sein könnte: `System.out.println(` bietet ein `int` ebenso wie ein
  `char[]` an, und die Statusleiste nennt die anderen Typen.

Die Typvariable einer generischen Methode übernimmt den Typ, den die Zeile deklariert, abgeglichen
mit dem Rückgabetyp der Methode: `List<String> l = List.of(` erwartet einen `String`,
und `String[] a = names.toArray(` ein `String[]`. Im Argument eines anderen Aufrufs
(`names.contains(requireNonNull(`) bleibt sie offen.

Die Liste behält die Felder, Variablen und Methoden eines passenden Typs, `null` für
ein Objekt und `true` und `false` für einen Boolean. Nach `new` behält sie die
Klassen, die den Typ implementieren (`ArrayList` für eine `List`). Eine eigene Klasse,
die den erwarteten Typ implementiert oder erweitert, bleibt ebenfalls, weil jdtls sie
als Treffer einstuft. Wo der Code keinen bestimmten Typ erwartet, öffnet sich die volle Liste, und
die Statusleiste sagt das.

**Inline-Vorschläge** (Geistertext) kommen von einem Server, der sie anbietet, etwa
dem Copilot-Sprachserver (LSP 3.18 `textDocument/inlineCompletion`). Nach einer
kurzen Tipppause erscheint der Vorschlag des Servers in gedämpftem Text am
Cursor; einer, der sich über mehrere Zeilen erstreckt, zeigt seine weiteren Zeilen unter der Zeile des Cursors,
über den dortigen Zeilen, bis er übernommen oder verworfen wird. Nichts davon steht in der
Datei, bis Sie ihn übernehmen: Speichern, Rückgängig und die Probleme bleiben unberührt.

| Aktion | Befehl | Taste |
| --- | --- | --- |
| Den Vorschlag übernehmen | — | Tab |
| Ihn verwerfen | — | Escape |
| Sein nächstes Wort übernehmen | `edit.inlineCompletion.acceptWord` | Ctrl+Right (macOS: Option+Right) |
| Nächster / vorheriger Vorschlag | `edit.inlineCompletion.next` / `.previous` | Alt+] / Alt+[ |
| Sofort anfordern | `edit.inlineCompletion` | VS-Code-Tastenbelegungen: Alt+\ |
| Ein- oder ausschalten | `view.toggleInlineCompletion` | (Palette) |

Tab übernimmt nur, solange ein Vorschlag angezeigt wird; sonst rückt es ein, erweitert ein
Snippet oder übernimmt wie bisher die Zeile der Vervollständigungsliste. Bei offener Vervollständigungsliste
wird ihre Zeile mitgesendet, und die Liste behält Tab und Enter. Getippter Text, der
zum Vorschlag passt, lässt den Rest sichtbar; alles andere verwirft ihn, und jeder
Tastendruck bricht die laufende Anfrage ab. Ein übernommener Vorschlag ersetzt den Text,
den der Server nach eigener Angabe umschreibt (eine automatisch geschlossene `)`, die überdeckt wird, solange der Geistertext
angezeigt wird), wird als Snippet erweitert, wenn er eines ist, und führt dann den
Folgebefehl des Servers aus. Im Vim-Modus erscheint er nur im Einfügemodus. Schalten Sie ihn mit
**Inline-Vorschläge (Geistertext) vom Sprachserver** unter Einstellungen → Code-Vervollständigung
aus; solange ein Server der Datei sie anbietet, ersetzen sie dort die
[KI-Inline-Vervollständigung](/docs/ai).

Das Fenster Probleme hat einen Schalter **Geöffnete Dateien / Gesamtes Projekt**
(`lsp.toggleProjectProblems`), dazu einen Befehl **Projekt erstellen**
(`lsp.buildWorkspace`), der das Java-Projekt neu kompiliert und das Fenster füllt; er sagt,
wenn der Build Fehler gefunden hat. Mit **Geöffnete Dateien** kommen Probleme nur
aus Dateien, die Sie geöffnet haben; ein Kompilierfehler in einer Datei, die Sie nicht angefasst haben, wird also
nicht aufgeführt. Geöffnete Dateien ist die Voreinstellung, das Fenster listet also nur mehr auf, wenn Sie
danach fragen. Mit **Gesamtes Projekt** löst das Speichern einer Java-Datei einen stillen
inkrementellen Build aus, sodass ein Fehler in einer geschlossenen Datei verschwindet, sobald seine Ursache behoben ist.
Mit Geöffnete Dateien läuft derselbe Build, wenn eine andere Datei des Projekts geöffnet ist, in
diesem Fenster oder einem anderen mit demselben Projekt, sodass
eine Datei, die eine eben anderswo umbenannte Methode aufruft, den Fehler sofort zeigt.

Für Python lässt **Gesamtes Projekt** Pyright jede Python-Datei des
Projekts prüfen, geöffnet oder nicht, was bei einem großen Projekt eine Weile dauern kann; **Geöffnete Dateien**
lässt es nur die geöffneten prüfen. **Projekt erstellen** in einer Python-Datei schaltet
Probleme auf Gesamtes Projekt um und sagt das in der Statusleiste.

Ein Sprachserver, der auf Anfrage sein ganzes Projekt meldet (die Workspace-Diagnosen
von LSP, angeboten von Servern wie basedpyright, vtsls und Roslyn), füllt
**Gesamtes Projekt** auf dieselbe Weise: Die Dateien werden aufgeführt, während der Server sie prüft,
ein Speichern fragt erneut nach dem, was es geändert hat, und **Projekt erstellen** in einer seiner Dateien
fragt ihn ganz neu. Eine geöffnete Datei behält die Probleme, die der Server für ihren aktuellen
Text liefert. Pro Server werden höchstens 5.000 Dateien mit Problemen aufgeführt.

Probleme des Projekts statt einer Datei, etwa eine JDK-Version, die der Build
erwartet und der Rechner nicht hat, werden gemeldet, nachdem ein Maven- oder Gradle-Projekt
importiert wurde: in der Statuszeile genannt und in Probleme in beiden
Bereichen aufgeführt.
