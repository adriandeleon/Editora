---
title: "Projektkarte: Code lesen"
description: "Die Struktur einer Datei auf der Projektkarte, Code in Karten lesen, Definitionen, Aufrufern und Tests folgen, Hierarchien, Probleme und der Debugger."
source: 0c5e8092f569
---

Teil der [Projektkarte](/docs/project-map): was die Projektkarte innerhalb einer Datei zeigt, und die Karten, die ihren Code lesen und ihm folgen.

## Dateistruktur

Eine Datei, deren Sprache das Werkzeugfenster **Struktur** gliedern kann (Java, Python,
JavaScript und TypeScript, Go, Kotlin, Markdown-Überschriften, Typst, `.http`-Anfragen,
Clojure, YAML, Dockerfiles, Makefiles, Maven-POMs und mehr), hat ein
**Struktursymbol**, drei gestufte Linien, direkt vor ihrem Auge. Klicken Sie darauf, um eine
**Strukturspalte** neben der Datei zu öffnen: ihre Deklarationen, in der Reihenfolge, in der sie
geschrieben sind, so wie das Werkzeugfenster Struktur sie auflistet.

- Eine Deklaration, die andere enthält, etwa die Member einer Klasse oder die Unterabschnitte
  einer Überschrift, hat einen eigenen Pfeil und öffnet eine weitere Spalte, wie ein Ordner.
- Eine Datei mit einer einzigen Klasse auf oberster Ebene öffnet sofort die Member dieser Klasse.
- Klicken Sie erneut auf das Symbol oder auf das **×** der Spalte, um sie zu schließen.

**Klicken Sie auf eine Deklaration**, um eine Vorschaukarte **nur mit ihren Zeilen** zu öffnen: ihr Block,
mit dem Doku-Kommentar und den Annotationen, die darüber stehen. Ihre Zeilennummern sind die
der Datei selbst, in dem Bernstein, das der Editor für eine eingeschränkte Datei verwendet, und der
Kartentitel nennt die Deklaration mit ihren Parametertypen, zum Beispiel
*App.java › add(int, int)*, sodass Überladungen leicht zu unterscheiden sind. In der Karte:

- **Öffnen** öffnet die Datei, eingeschränkt auf den Block der Deklaration.
- **Eingegrenzt öffnen**, im Kontextmenü der Karte, tut dasselbe, wie es der Schalter
  [Auf Block einschränken](/docs/editing#the-emacs-editing-model) des Werkzeugfensters
  Struktur tut.

Das eigene Kontextmenü einer Deklarationszeile hat **Vorschau**, **An der Deklaration
öffnen** und **Eingegrenzt öffnen**; dann die Fragen der Projektkarte dazu (Verweise,
Aufrufer, Aufgerufene, Implementierungen, Obertypen oder Untertypen als Karten zeigen,
Gehe zur Typdefinition, Gehe zur Supermethode, **Aufrufhierarchie anzeigen**, **Typhierarchie
anzeigen** und **Symbolgraph**, siehe [Dem Code folgen](#following-the-code));
**Im Editor** ▸; und **Zugehöriger Test / Gegenstand**, **Deklarationsverlauf** und
**Git-Verlauf der Datei anzeigen**.

**Verwendungszähler.** Eine Methoden-, Klassen- oder Feldzeile, in den Strukturspalten der
Projektkarte und in denen einer Karte, sagt, wie oft sie verwendet wird (*12 Verwendungen*, *keine Verwendungen*), wie es
die Code Lens des Editors tut. Die Zähler stammen von einem Sprachserver, der für die Datei bereits läuft
(die Projektkarte startet nie einen), und sie werden einen Moment, nachdem Sie aufhören zu tippen,
aktualisiert. Ohne Server zeigt eine Zeile keinen Zähler.

**Überschreibungsmarkierungen.** Sobald der Zähler einer Zeile bekannt ist, wird derselbe Server gefragt,
ob die Methode oder der Typ etwas überschreibt oder erweitert (**↑**) und ob
sie bzw. er anderswo überschrieben, implementiert oder erweitert wird (**↓**), wie IntelliJ es im
Rand markiert; die Pfeile stehen vor dem Zähler, und der Tooltip der Zeile sagt,
welches zutrifft. Gehe zur Supermethode und Implementierungen als Karten zeigen im Menü der Zeile
gehen dorthin. Gefragt wird nur nach Methoden, Funktionen und Typen, den ersten 40 einer
Datei.

Die Schaltflächen **‹ ›** einer Deklarationskarte oder `Alt+Page Up` / `Alt+Page Down` zeigen
die vorherige oder nächste Deklaration derselben Datei in derselben Karte. **In Struktur
zeigen**, im Untermenü **Karte** ▸ des Kartenmenüs, wählt die Deklaration in der
Strukturspalte der Datei aus und öffnet die Spalte, wenn sie geschlossen ist.

Mehrere Deklarationen einer Datei können nebeneinander offen sein, innerhalb der
Grenze von acht Karten. Die Spalten und Karten folgen Ihren Bearbeitungen:

- Eine Karte folgt ihrer Deklaration, wenn sich Zeilen darüber verschieben oder ihre Signatur
  sich ändert. Eine Karte, deren Deklaration entfernt wurde, behält ihre letzten Zeilen und sagt
  das.
- Eine Datei, die in einem Tab offen ist, wird aus ihrem ungespeicherten Text gelesen, mit den
  Symbolen des Sprachservers, wenn das Werkzeugfenster Struktur sie hat.
- Wenn für die Sprache einer Datei bereits ein Sprachserver läuft, verwenden die
  Strukturspalten seine Gliederung auch für Dateien, die Sie nicht geöffnet haben. Die Projektkarte
  startet dafür nie einen Server und verwendet ihre eigene Gliederung, wenn keiner
  läuft.
- Eine geschlossene Datei wird erneut gelesen, wenn sie sich auf der Festplatte ändert.

Strukturspalten werden mitgedruckt, wenn die Projektkarte gedruckt wird, und sie werden nicht
gemerkt, wenn Editora neu startet.

Gliederungen folgen den eigenen Konventionen der Sprache, hier und im Werkzeugfenster
Struktur:

- **Go**-Dateien werden so aufgelistet, wie gopls sie auflistet: Methoden nach Empfänger
  (`(*Kubelet).Run`) unter ihrem Typ, Struct-Felder, Interface-Methoden und
  Konstanten, eine typisierte unter ihrem Typ. Parameterlisten erscheinen als `(…)`.
- **Java**-Felder werden aufgelistet, und eine Java- oder Kotlin-Klasse, deren Kopf auf eine
  `extends`- oder `implements`-Zeile umbricht, enthält trotzdem ihre Member. Kotlin-Annotationen
  werden nicht als Typen aufgelistet.
- **Gradle-Kotlin-Skripte** (`*.gradle.kts`) listen ihre Blöcke `plugins`,
  `dependencies` und Tasks auf.
- Die Karte eines **YAML**-Schlüssels zeigt seinen ganzen Block oder seine ganze Liste. **Dockerfiles** werden
  nach Build-Stufe gegliedert, und ein **Makefile**-Ziel, das in mehreren Zweigen definiert ist,
  wird nach Zeile beschriftet und enthält sein Rezept. Einzeilige Member, CSS-Regeln und
  eine `.http`-Anfrage mit ihren Headern und ihrem Body werden ebenfalls aufgelistet.

Eine Strukturspalte liest Dateien bis **4 MB**, sodass selbst eine sehr große Quelldatei
alle ihre Deklarationen auflistet, und eine Deklarationskarte zeigt ihre eigenen Zeilen auch
jenseits der Anzeigegrenze der Karte für die ganze Datei. Eine größere Datei sagt, dass nur ihr Anfang
gegliedert wurde.

### Die Strukturspalte einer Karte

**Auch eine Vorschaukarte hat eine Strukturspalte.** Wenn sich die Datei der Karte
gliedern lässt, hat ihre Titelleiste eine Schaltfläche **Struktur**, vor **Notizen**. Sie heftet
die Deklarationen der Datei als eingerückte Liste neben die Karte, so eingefärbt, wie der
Editor sie einfärbt.

Die Spalte gehört zur Karte: Sie funktioniert auch, wenn die Zeile der Datei herausgefiltert
oder aus der Projektkarte gescrollt ist, verschiebt, zoomt und schließt sich mit der Karte und
zählt nicht zu den acht Karten. Sie steht immer rechts von der Karte, sodass sich die
Deklarationen an den Code anschließen; wird sie an einer Karte nahe dem rechten Rand geöffnet, rückt die
Karte zuerst nach links, um Platz zu machen. Sie ist nur so breit, wie die Zeilen, die Sie
sehen können, es brauchen, von 200 bis 360 Pixel, sodass ein langer Name in einer geschlossenen Zeile
sie nicht verbreitert; das Öffnen oder Schließen einer Zeile passt sie neu an.

- **Klicken Sie auf eine Deklaration** oder drücken Sie darauf `Enter`, um sie in einer eigenen Karte
  zu öffnen, rechts von der Spalte, auf Höhe ihrer Zeile und mit ihr verbunden. Wenn dort kein
  Platz ist, rückt die Dateikarte nach links, um welchen zu schaffen.
- **Shift-Klick** oder `Shift+Enter` scrollt stattdessen die Dateikarte zur Deklaration
  und hebt ihre Zeilen hervor.
- Eine Deklarationskarte folgt der Strukturspalte, aus der Sie sie zuletzt geöffnet haben. Ist
  die Strukturspalte der Datei auf der Projektkarte ebenfalls offen, verschiebt ein Klick auf dieselbe
  Deklaration dort ihre Karte neben diese Spalte, mit ihrer Linie von dieser
  Zeile; ein Klick darauf in der Spalte der Karte holt sie zurück. Eine angeheftete Karte bleibt,
  wo sie ist, und nur ihre Linie bewegt sich.
- Von der Tastatur aus öffnen die Taste des Werkzeugfensters Struktur (`Alt+7` in den Tastenbelegungen Emacs und
  IntelliJ, `⌘7` in IntelliJ unter macOS) oder **Karte** ▸ **Struktur dieser
  Vorschau anzeigen** im Menü der Karte die Spalte und setzen die
  Tastatur hinein; dieselbe Taste geht zurück zur Karte. Die Pfeiltasten und `C-n`,
  `C-p`, `C-f` und `C-b` bewegen sich in der Spalte, ihr Kontextmenü ist das einer
  Deklarationszeile, und `Escape` oder ihr **×** nimmt sie weg.

## Code in einer Karte lesen

Eine Codekarte liest sich wie der Editor. Sie zeigt die semantische Hervorhebung und die
Inlay-Hinweise des Sprachservers und heftet die Köpfe der Klasse oder Methode an, in die Sie
gescrollt haben, wie es das [fixierte Scrollen](/docs/code-navigation#sticky-scroll)
tut; jedes folgt seiner Editor-Einstellung.

- **Der Rand.** Neben jeder Zeilennummer zeigt eine Karte den Haltepunkt der Zeile, ihr
  Lesezeichen und ihren Git-Änderungsbalken sowie ein **▶** an einem JUnit-Test oder einer Java-`main`-Methode,
  das ihn ausführt, wie es der Rand des Editors tut. Jede Spalte erscheint nur,
  wenn die Datei darin etwas zu zeigen hat, und eine Deklarationskarte markiert die
  eigenen Zeilen der Datei.
- **Haltepunkte.** Klicken Sie in die Haltepunktspalte, um einen Haltepunkt zu setzen oder zu entfernen,
  ob die Datei in einem Tab offen ist oder nicht; eine laufende Debug-Sitzung
  erfährt es sofort. *Projektkarte: Haltepunkt in Karte setzen/entfernen*
  (`projectMap.cardToggleBreakpoint`) und *Projektkarte: Aus dem Kartenrand ausführen*
  (`projectMap.cardRun`) tun dasselbe an der Zeile des Cursors.
- **Probleme.** Während für die Datei ein Sprachserver läuft, unterstreicht eine Karte
  ihre Fehler und Warnungen wie der Editor, und ihre Statuszeile zählt sie;
  eine Deklarationskarte zeigt nur die ihrer Deklaration. Lassen Sie die Maus auf dem Text ruhen,
  um die Probleme dort zu sehen und, auf einem Namen, seine Dokumentation.
- **Bewegen.** Die Tasten Ihrer Tastenbelegung bewegen den Cursor der Karte, nie den des
  Editors. Zu Zeile springen (`nav.goToLine`) öffnet eine kleine Leiste unter dem Titel der Karte,
  nummeriert, wie die Datei ihre Zeilen nummeriert, sodass eine Deklarationskarte die
  Zeilennummern ihrer Datei behält; die passende Klammer und Anfang / Ende der Definition
  funktionieren ebenfalls.
- **Einklappen.** Eine Karte klappt wie der Editor ein, um mehr von einer Datei unterzubringen: Der
  Rand hat die Pfeile des Editors (▾ offen, ▸ eingeklappt; klicken Sie auf einen, um seinen
  Block umzuschalten), und die Tasten Ihrer Tastenbelegung für Faltung umschalten, Einklappen, Ausklappen, Alles einklappen und Alles ausklappen
  wirken auf die Karte (`view.toggleFold`, `view.fold`, `view.unfold`,
  `view.foldAll`, `view.unfoldAll`). **Rümpfe einklappen** (das Kartenmenü oder Alles
  einklappen) klappt die Rümpfe ein – die Methoden einer Klasse, die Funktionen eines Skripts – und lässt
  die Deklaration um sie herum offen, sodass die Gestalt des Codes übrig bleibt;
  **Alles ausklappen** öffnet sie wieder. Ein Halt des Debuggers in einem eingeklappten Rumpf öffnet
  diese Faltung.
- **Springen.** In einer Dateikarte bewegen `Alt+Page Up` / `Alt+Page Down` den Cursor
  zur Deklaration davor oder danach. Nächstes Problem und Vorheriges Problem
  (`lsp.nextProblem`, `lsp.previousProblem`) gehen durch die Probleme der Karte.
  Wenn der Cursor auf einem Namen ruht, werden seine anderen Verwendungen in der Karte hervorgehoben.
- **Kopieren.** Die Tasten Ihrer Tastenbelegung für Kopieren und Alles auswählen (`M-w` und `C-x h` in
  Emacs, Ctrl+C und Ctrl+A (⌘C, ⌘A) in den anderen) funktionieren in einer Karte. **Kopieren** im Menü der Karte kopiert die
  Auswahl oder den ganzen Text (**Alles kopieren**), wenn nichts ausgewählt ist.

**Das Kontextmenü der Karte** enthält, in dieser Reihenfolge:

- Kopieren, Alles auswählen, **In Karte suchen…** und **Zu Zeile springen…**, dann **Rümpfe
  einklappen** und **Alles ausklappen**, wenn sich der Text der Karte einklappen lässt (eine Deklarationskarte
  stellt **Eingegrenzt öffnen** an den Anfang);
- die Code-Fragen: **Gehe zur Definition** und **Verweise als Karten zeigen**, ein
  Untermenü **Navigieren** ▸ (Gehe zur Deklaration, Gehe zur Typdefinition, Implementierungen
  als Karten zeigen, Gehe zur Supermethode), ein Untermenü **Hierarchie** ▸
  (Aufrufer, Aufgerufene, Obertypen und Untertypen als Karten zeigen, Aufrufhierarchie
  anzeigen, Typhierarchie anzeigen und Symbolgraph), **Schnelldokumentation** und
  **Im Editor** ▸;
- **Zugehöriger Test / Gegenstand**, **Abhängigkeiten**, ein Untermenü **Git** ▸
  (Deklarationsverlauf, Git-Verlauf der Datei anzeigen, Annotieren, Permalink kopieren), Lesezeichen
  hinzufügen und Persönliche Notiz hinzufügen;
- ein Untermenü **Karte** ▸ (die Strukturspalte der Karte, Vorherige und Nächste
  Deklaration, In Struktur zeigen, Karte anheften, In freien Bereich verschieben).

Ein Eintrag, den die Sprache der Datei nicht beantworten kann, etwa Aufrufer zeigen in einer `pom.xml`,
ist ausgegraut, und sein Tooltip sagt, warum.

## Dem Code folgen

Die Code-Navigation des Editors funktioniert in Karten der Projektkarte und antwortet mit Karten
daneben, ohne die Projektkarte zu verlassen: Gehe zur Definition (und Definition einsehen),
Gehe zur Deklaration, Gehe zur Typdefinition, Gehe zur Implementierung, Gehe zur
Supermethode, Verwendungen suchen, Aufrufhierarchie und Typhierarchie.

- **Fragen** Sie, indem Sie die Tasten Ihrer Tastenbelegung in einer Karte drücken (`lsp.gotoDefinition`,
  `lsp.findReferences` und die übrigen), aus dem Menü einer Karte oder einer Deklarationszeile
  oder mit `Ctrl`+Klick (`⌘`+Klick unter macOS) auf einen Namen. Ist eine Deklarationszeile
  ausgewählt, fragen dieselben Tasten nach dieser Deklaration.
- **Antworten** sind Karten, jede mit der Karte, aus der sie kam, durch eine beschriftete
  Kante verbunden (*Definition*, *implementiert*, *erweitert*, *ruft auf*…). Die Tastatur folgt einer
  Definition zu ihrer Karte, und [Zurück und Vorwärts](/docs/project-map#finding-your-way) gehen
  zwischen den Karten, denen Sie gefolgt sind.
- **Schnelldokumentation** (`lsp.hover`) zeigt den Hover des Sprachservers über
  einer Karte. **Als Karte behalten**, unter der Dokumentation, behält sie auf der Projektkarte als
  Dokumentationskarte neben dem Code, sodass sie im Blick bleibt, während Sie weiterlesen;
  **Dokumentation als Karte behalten** im Kartenmenü
  (`projectMap.keepDocumentation`) tut dasselbe in einem Schritt. Es ist immer nur eine
  Dokumentationskarte offen: Das Behalten der Dokumentation eines anderen Namens
  füllt sie neu. Escape oder ihr × schließt sie.
- **Wer antwortet.** Ein Sprachserver, der für die Sprache bereits läuft,
  antwortet, auch für Dateien ohne Editor-Tab, und der Editor bleibt, wo er
  ist. Ohne einen findet Gehe zur Definition die Deklarationen dieses Namens.
- **Eine Karte für eine Kette von Schritten.** Wie ein
  [Vorschau-Tab](/docs/code-navigation#preview-tabs) des Editors ist eine Karte, die mit Gehe zur
  Definition, Deklaration, Typdefinition oder Supermethode geöffnet wurde, eine Vorschau, mit
  kursivem Titel. Das nächste Gehe zu von dort öffnet sich, wo sie stand, und
  ersetzt sie, sodass eine Kette von Schritten eine Karte im Blick behält. Heften Sie eine Vorschau an,
  ziehen Sie sie oder ändern Sie ihre Größe, um sie zu behalten.
- **In Bibliotheken.** In einem Java-Projekt öffnet eine Definition, ein Aufrufer oder ein Obertyp im
  JDK oder in einer Abhängigkeit den Quelltext dieser Klasse als Karte, wie es die
  Bibliotheks-Tabs des Editors tun. Sie ist hervorgehoben, gegliedert und durchsuchbar wie jede andere
  Karte und sagt, dass sie Bibliotheksquelltext ist; ihr **Öffnen** öffnet den Bibliotheks-Tab des
  Editors für diese Klasse.
- **Im Editor** ▸, im Menü einer Karte und einer Deklarationszeile, führt Gehe zur
  Definition, Verwendungen suchen, Gehe zur Implementierung, Typhierarchie und Aufrufhierarchie
  stattdessen im Editor aus, an dieser Stelle, und holt das Editorfenster
  nach vorn.
- **Datei suchen und Zu Symbol springen.** Im Kartenfenster gedrückt, öffnen sich die Dateisuche
  (`file.find` oder `nav.gotoFile`; `Ctrl+P` in VS Code, `Ctrl+Shift+N` in IntelliJ, `C-x C-f` in
  Emacs) und Zu Symbol im Arbeitsbereich springen (`lsp.gotoSymbol`) über der Projektkarte, und
  was Sie wählen, öffnet sich dort als Karte, mit ausgewähltem Namen. Die Dateisuche beginnt im
  Ordner der Karte, in der Sie sind, Zu Symbol springen fragt den Sprachserver dieser Karte,
  und Zurück kehrt zu der Karte zurück, von der Sie kamen. Ohne Sprachserver
  startet Zu Symbol springen stattdessen eine `@name`-Suche auf der Projektkarte.

### Aufrufer, Verweise und Aufgerufene als Karten

Um zu sehen, wo eine Deklaration verwendet wird, klicken Sie mit der rechten Maustaste darauf oder auf einen Namen in einer Karte und
wählen Sie **Aufrufer als Karten zeigen**, **Verweise als Karten zeigen**, **Implementierungen
als Karten zeigen** oder **Untertypen als Karten zeigen**. **Aufgerufene als Karten
zeigen** (`projectMap.showCallees`, das Sie einer Taste zuweisen können) öffnet eine Karte für
jede Deklaration, die die Funktion aufruft, aus der Aufrufhierarchie des Sprachservers,
mit der Zahl der Aufrufstellen an ihrer Kante.

- Die gefundenen Stellen öffnen sich als Karten darum herum, jede durch eine Kante damit verbunden, die
  sagt, wie: *ruft auf*, *verweist* oder *nach Name*. Jede öffnet sich am Aufruf oder an der Verwendung,
  mit ausgewähltem Namen.
- Bis zu sechs öffnen sich (zwei weniger als ⋯ → **Höchstzahl offener Karten**), der Code, der der Deklaration am nächsten ist, zuerst und Tests zuletzt, und ein
  Chip **+N weitere** an der Karte enthält den Rest. Wenn angeheftete Karten keinen Platz lassen,
  kommen die übrigen Stellen ebenfalls unter den Chip, und die Statuszeile sagt das.
- Das Schließen der Karte, aus der Sie gefragt haben, schließt die Karten, die sie geöffnet hat, außer angehefteten,
  und das Weiterschalten auf eine andere Deklaration beendet ihre Frage.
- Läuft kein Server, oder schlägt er fehl oder antwortet nicht rechtzeitig, sucht Editora
  den Namen stattdessen in den Dateien des Projekts: Diese Kanten sind gestrichelt und
  sagen *nach Name*, und die Statuszeile sagt, warum.

Der Chip **+N weitere** öffnet neben der Karte eine Liste mit **jeder Stelle**,
nach Datei gruppiert, jede mit dem Text ihrer Zeile; die Stellen, die eine Karte haben, sind
markiert. Tippen Sie, um nach Datei oder Text zu filtern, und deaktivieren Sie **Tests**, um Testdateien
und -ordner auszulassen. `Enter` oder ein Doppelklick öffnet eine Stelle als Karte genau an dieser
Zeile. *Projektkarte: Alle Fundstellen zeigen* (`projectMap.allPlaces`) öffnet die
Liste von der Tastatur aus.

### Tests, Verlauf und Ordner

- **Zugehöriger Test / Gegenstand**, im Menü einer Dateizeile und einer Karte, findet den
  Test der Datei oder die Klasse, die ein Test testet, und zeigt sie auf der Projektkarte; gibt es
  mehrere, wählen Sie einen aus.
- **Git-Verlauf der Datei anzeigen** im Untermenü **Git** ▸ einer Karte zeigt das Log der Datei. Das
  Menü eines Ordners hat Git ▸ **Git-Verlauf anzeigen**, das
  [Git-Log](/docs/git#git-log) dieses Ordners.
- **Im Ordner suchen…**, im Menü eines Ordners, durchsucht den Text des Ordners auf der
  Projektkarte (siehe [Die Projektkarte durchsuchen](/docs/project-map#searching-the-map)); im Projektbaum
  öffnet es [In Dateien suchen](/docs/navigation#find-in-files) für diesen Ordner.

## Hierarchien und der Symbolgraph

**Aufrufhierarchie anzeigen** und **Typhierarchie anzeigen**, im Menü einer Karte oder einer
Deklarationszeile, oder Aufrufhierarchie und Typhierarchie dort gedrückt
(`lsp.callHierarchy`, `lsp.typeHierarchy`), öffnen einen **Baum** neben der Karte. Er
beginnt mit den Aufrufern (oder, bei einem Typ, seinen Untertypen); öffnen Sie eine Zeile, um ihre
eigenen Aufrufer zu sehen, eine Ebene nach der anderen, so tief Sie möchten.

- Er funktioniert mit einem Sprachserver und, für Aufrufer, ohne einen, indem er
  Namen abgleicht.
- Eine Funktion, die sich über andere selbst aufruft, wird als *(rekursiv)* markiert, statt
  sich endlos zu wiederholen.
- Die Schaltfläche **⇄** (`projectMap.hierarchyFlip`) kehrt den Baum um:
  Aufrufer ⇄ Aufgerufene, Untertypen ⇄ Obertypen.
- `Enter` oder ein Doppelklick öffnet die Deklaration dieser Zeile als Karte, und Zurück
  kehrt dorthin zurück, wo Sie waren; `Escape` schließt den Baum.

**Symbolgraph** (`projectMap.showSymbolGraph`), im Menü einer Karte oder einer Deklarationszeile,
öffnet eine Karte mit der Methode oder Klasse in der Mitte: links, wer sie aufruft,
rechts, was sie selbst aufruft, darüber die Typen, die sie erweitert oder implementiert,
und darunter die, die sie erweitern oder implementieren. `Enter` auf einem davon
verschiebt den Graphen dorthin (**Seinen Graphen zeigen**), sodass Sie durch den Code gehen können;
`Backspace` geht zurück. Drücken Sie auf die Mitte oder wählen Sie **Als Karte öffnen**, um ihre
Karte zu öffnen. Es ist immer nur eine Symbolgraph-Karte offen.

## Probleme auf der Projektkarte

Dateien mit Fehlern oder Warnungen und die Ordner, die sie enthalten, sind auf der
Projektkarte mit einem roten oder bernsteinfarbenen Punkt und eingefärbten Namen markiert, so wie das Fenster Probleme
sie auflistet; ihr Tooltip sagt, wie viele. Der Chip **Probleme** in der Filterzeile
(`projectMap.filterProblems`) hebt sie hervor. Nächstes Problem und Vorheriges Problem
(`lsp.nextProblem`, `lsp.previousProblem`), auf der Projektkarte gedrückt, gehen durch die
Probleme des ganzen Projekts und öffnen jeweils die Karte dazu; in einer Karte gedrückt, gehen sie
zuerst durch die Probleme dieser Karte.

## Mit KI erklären

Ist ein [KI-Anbieter](/docs/ai) eingerichtet, sendet **Mit KI erklären** im Menü einer Codekarte
(`projectMap.explainWithAi`) den Code, den die Karte zeigt – eine ganze Datei
oder die Zeilen einer Deklaration –, und die Erklärung strömt in die
Dokumentationskarte daneben, mit dem Titel *Erklärung*, mit dem Anbieter und dem Modell
am Ende. **Ordner mit KI erklären** im Menü einer Ordnerzeile
(`projectMap.explainFolderWithAi`) sendet die Auflistung des Ordners und die ersten
16 KB seiner Text-README (eine `README.pdf` oder ein Bild wird ausgelassen) und erklärt,
wozu der Ordner da ist. Geheimnisse im Gesendeten werden zuerst verborgen, wie es
[KI-Aktionen](/docs/ai#what-leaves-your-machine) tun. Ohne Anbieter sind beide Einträge ausgegraut
und sagen, warum. Eine verschlüsselte Datei wird nie gesendet.

## Testabdeckung auf der Projektkarte

Solange die [Codeabdeckung](/docs/test-runner#code-coverage) eingeschaltet ist und ein Bericht
gefunden wird, hat jede Datei und jeder Ordner der Projektkarte, über die der Bericht etwas sagt, einen dünnen
Streifen an der Oberkante: grün für den Anteil ihrer Zeilen, die die Tests ausgeführt haben, rot
für den Rest. Ein Ordner summiert die Dateien unter ihm. Der Tooltip gibt den
Prozentsatz und die Zeilenzahlen an, wie es die Statusleiste für die aktive Datei tut. Der
Rand einer Karte hat den Abdeckungsstreifen des Editors neben ihren Zeilennummern, verblasst,
wie der Editor ihn verblassen lässt, wenn sich die Datei nach dem Bericht geändert hat. In der ausgewählten
Zeile werden der Teil „ausgeführt“ des Streifens und der TODO-Punkt in der Textfarbe der Zeile gezeichnet,
sodass sie auf der Akzentfarbe sichtbar bleiben. Die Projektkarte
findet die Dateien des Berichts im Projekt selbst (ein JaCoCo-Bericht nennt sie nach
Paket), lässt aus, was `.gitignore` auslässt, und folgt einem neuen Bericht.

## TODOs auf der Projektkarte

Dateien mit TODO-Kommentaren und die Ordner, die sie enthalten, haben einen kleinen Punkt in der Akzentfarbe
an der oberen Ecke ihres Symbols; ihr Tooltip sagt, wie viele. Es sind die Funde des
[TODO-Fensters](/docs/todo): Die Projektkarte durchsucht das ganze Projekt, wenn sie
gezeigt wird, und einen Moment, nachdem eine Datei darunter gespeichert, angelegt oder gelöscht wurde, liest sie
nur die Dateien der geänderten Ordner erneut. Das TODO-Fenster zeigt, wenn es offen ist,
dieselbe Antwort, und sein Aktualisieren durchsucht das ganze Projekt erneut. Der Chip **TODOs** in der
Filterzeile (`projectMap.filterTodos`) hebt sie hervor. Nächstes TODO und Vorheriges
TODO (`todo.next`, `todo.previous`), auf der Projektkarte gedrückt, gehen durch die TODOs des ganzen
Projekts und öffnen jeweils die Karte dazu, und die Statuszeile zeigt die Zeile des
TODOs. Ist die TODO-Hervorhebung aus, markiert die Projektkarte keine.

## Spring-Beans auf der Projektkarte

In einem [Spring-Boot](/docs/spring-boot)-Projekt haben Dateien, die Spring-Beans deklarieren,
einen kleinen grünen Punkt an der unteren linken Ecke ihres Symbols. Der Tooltip einer Datei nennt
ihre Beans nach Stereotyp, etwa `@Controller OrderController (GET /orders)`.
Der Tooltip eines Ordners sagt, wie viele Beans er enthält. Der Chip **Spring** in der
Filterzeile (`projectMap.filterSpring`) hebt sie hervor. Er erscheint erst, wenn das
Projekt Beans hat.

Ist **Abhängigkeiten der Auswahl zeigen** eingeschaltet, zählen die Dateien, mit denen eine Bean verdrahtet ist,
als verwendet, und die Dateien, deren Beans sie injizieren, als Verwender. Spring verdrahtet
nach Typ, sodass auch die Implementierung eines injizierten Interfaces und eine Klasse im selben
Paket zählen, ohne Import.

Die Beans kommen aus dem Index des Spring-Boot-Servers. Die Projektkarte fragt nach ihnen, wenn
sie gezeigt wird, einen Moment, nachdem eine Datei darunter gespeichert, angelegt oder gelöscht wurde, und
immer dann, wenn der Server meldet, dass sich sein Index des Projekts geändert hat: sobald er
das Projekt gelesen hat, und nach jeder Java-Datei, die Sie speichern. Sie fragt nur einen Server, der für das Projekt bereits
läuft, sodass, solange noch keine Java-Datei des Projekts offen ist, nichts
markiert ist; die Beans erscheinen, sobald eine offen ist und der Server das
Projekt gelesen hat.

## Dem Debugger folgen

Wenn eine Debug-Sitzung anhält, während das Kartenfenster offen ist, öffnet die Projektkarte die Karte
der Methode, in der sie angehalten hat, markiert die Zeile mit der bernsteinfarbenen Ausführungszeile
und dem Pfeil des Editors (rot bei einer Ausnahme) und zeigt die **Aufrufliste** daneben.

- Klicken Sie dort auf einen Frame oder drücken Sie `Enter`, um ihn im Debugger zu zeigen; die Karte
  folgt.
- Ist **Aufrufer als Karten zeigen** aus, ersetzt jeder Schritt die Haltekarte dort, wo sie
  stand, es sei denn, Sie haben sie angeheftet, verschoben oder in der Größe geändert.
- Die Projektkarte schwenkt zur Karte, lässt die Tastatur aber, wo sie ist.
- Die Methoden, die sie aufgerufen haben, bekommen ebenfalls Karten, bis zu vier Frames Ihres Projekts:
  Jede öffnet sich neben der Karte der Methode, die sie aufgerufen hat, ihr Aufruf grau markiert,
  mit einem Pfeil zu dieser Karte (gestrichelt, wenn Bibliothekscode dazwischen liegt).
- Die Karte jedes Frames zeigt die Werte seiner lokalen Variablen am Ende ihrer
  Zeilen, wie es der Editor im angehaltenen Zustand tut.
- Eine Karte, die ein Schritt zurücklässt, bleibt als *früherer Halt*: abgeblendet, mit einem
  gestrichelten Rahmen, ihre Zeile grau und ihre Werte so, wie sie damals waren. Die letzten
  drei bleiben; ein älterer schließt sich, es sei denn, Sie haben ihn angeheftet, verschoben oder in der Größe geändert.
- Ein Fortsetzen nimmt die lebenden Markierungen und Werte weg; frühere Halte bleiben. Wenn die
  Sitzung endet (Stopp oder das Programm beendet sich), gehen auch ihre früheren Halte und die Karten der
  Aufrufer.
- Schalten Sie die Karten der Aufrufer mit ⋯ → **Aufrufer als Karten zeigen** aus
  (`projectMap.toggleCallerCards`).
- Schalten Sie alles mit ⋯ → **Dem Debugger folgen** aus
  (`projectMap.toggleFollowDebugger`). Beide Einstellungen werden pro
  Arbeitsbereich gespeichert.

Haltepunkte, die im Rand einer Karte gesetzt werden, sind unter
[Code in einer Karte lesen](#reading-code-in-a-card) beschrieben.
