---
title: Haltepunkte
description: "Zeilen-, bedingte, Logpoint-, temporäre, ausgelöste, Lambda-, Inline-, Methoden-, Feld- und Ausnahme-Haltepunkte sowie deren Verwaltung, Gruppierung und Weitergabe."
source: c3e0b7b9a38c
---

Teil von [Debuggen](/docs/debugging): Dort wird eine Sitzung gestartet, das Debug-Fenster beschrieben und jeder Debugger-Befehl aufgelistet.

Haltepunkte sitzen in einem Streifen ganz links in der Randspalte und werden pro Projekt gespeichert. Klicken Sie
in den Streifen, um einen zu setzen oder zu entfernen; jede der unten beschriebenen Arten hat einen eigenen Befehl und ein eigenes Symbol.

## Haltepunkt bearbeiten

**Haltepunkt bearbeiten** (`debug.editBreakpoint`, `C-c C-d e` in der Tastenbelegung Emacs,
auch im Rechtsklickmenü eines Haltepunkts) ist ein Formular mit einer **Bedingung**, einer **Trefferzahl**, einer **Protokollmeldung**
(die ihn zu einem [Logpoint](#logpoints) macht, der protokolliert und nie anhält), einem
Schalter **Aktiviert**, **Nach Treffer entfernen**, das ihn zu einem
[temporären Haltepunkt](#temporary-breakpoints) macht, **Aufzeichnen und weiter**,
das ihn zu einem [aufzeichnenden Haltepunkt](#recording-breakpoints) macht, **Warten auf**,
das ihn zu einem [ausgelösten Haltepunkt](#triggered-breakpoints) macht,
**Gruppe**, das ihn in eine [Gruppe](#breakpoint-groups) legt, und drei
[Filtern](#breakpoint-filters), die ihn auf bestimmte Threads, Aufrufer oder ein
Objekt beschränken. Sein Titel nennt Datei und Zeile, etwa *Haltepunkt
bearbeiten — Main.java:27*, und der Code der Zeile steht über den Feldern, da
das Formular diese Zeile verdecken kann. Die Trefferzahl lässt ihn nur bei diesem Treffer anhalten: `5`
hält beim fünften an. Python nimmt auch Formen wie `>= 3` oder `% 2`; die anderen
Debugger nehmen nur eine Zahl, und der Hinweis des Felds sagt, welches gilt. Ein Haltepunkt
mit einer Bedingung oder einer Trefferzahl wird als bedingter Haltepunkt gezeichnet. Haltepunkte in geschlossenen
Dateien werden ebenfalls berücksichtigt.

![Das Formular Haltepunkt bearbeiten für Zeile 50 von Shelf.java über dem Editor: der Code der Zeile über den Feldern, ein Feld Bedingung mit eingetipptem item.price() > 1.0, eine leere Protokollmeldung, ein Feld Trefferzahl mit dem Hinweis Jeder Treffer – oder eine Zahl: 5 hält beim fünften Treffer, Aktiviert angehakt, Nach Treffer entfernen und die Schaltflächen Abbrechen und OK](/screenshots/docs/edit-breakpoint.png "Haltepunkt bearbeiten: eine Bedingung, eine Trefferzahl oder eine Protokollmeldung, die ihn zu einem Logpoint macht.")

## Verschobene und nicht bestätigte Haltepunkte

Der Debugger kann einen Haltepunkt auf eine andere Zeile setzen als die, die Sie gewählt haben: In
Python wandert ein Haltepunkt auf einer leeren Zeile oder Kommentarzeile auf eine nahe Zeile mit Code.
Der Haltepunkt wird dann auf diese Zeile verschoben, und die Statusleiste sagt das. Hat diese Zeile
bereits einen Haltepunkt, wird der verschobene entfernt, und der dort vorhandene
bleibt mit seiner Bedingung erhalten.

Während eine Sitzung läuft, wird ein Haltepunkt, den der Debugger **nicht bestätigt** hat (sein Code
ist noch nicht geladen, oder die Zeile hat keinen Code), als hohler Ring gezeichnet, mit der
Erklärung des Debuggers beim Darüberfahren. Jeder Haltepunkt ist vom Start der
Sitzung an hohl, bis der Debugger antwortet, und die Markierungen werden wieder normal, wenn
die Sitzung endet.

## Haltepunkte verwalten

Das Symbol eines Haltepunkts zeigt seine Art durch die Form wie durch die Farbe: einen Punkt für einen
einfachen Haltepunkt, eine Raute für einen Logpoint, zwei „=“-Striche für einen Haltepunkt mit
einer Bedingung oder einer Trefferzahl, eine „1“ für einen
[temporären Haltepunkt](#temporary-breakpoints), ein λ für einen
[Lambda-Haltepunkt](#lambda-breakpoints), violett mit einem Ring für einen
[aufzeichnenden Haltepunkt](#recording-breakpoints), eine Sanduhr für einen
[ausgelösten Haltepunkt](#triggered-breakpoints) und grau für einen deaktivierten.
[Methoden-Haltepunkte und Feld-Überwachungspunkte](#method-breakpoints-and-field-watchpoints)
von Java haben eigene Markierungen auf der Zeile ihres Members.
Sein Hover-Text nennt Bedingung, Protokollmeldung, Trefferzahl und Gruppe und sagt, wenn er
deaktiviert ist, nach dem Treffer entfernt, im Debug-Verlauf aufgezeichnet wird oder auf einen anderen
Haltepunkt wartet. Eine
Trefferzahl hält auch in Java bei diesem Treffer an: `3` hält beim dritten Durchlauf der Zeile an.

Klicken Sie mit der rechten Maustaste auf ein Symbol für **Haltepunkt bearbeiten…**, **Haltepunkt aktivieren** oder
**Haltepunkt deaktivieren**, **Haltepunkt entfernen**, **Ausgelösten Haltepunkt hinzufügen…**,
**Haltepunkt in Gruppe verschieben…** und **Haltepunkte…**; auf einer Zeile, die ein
Lambda oder, in JavaScript und TypeScript, eine Funktion beginnt, hat das Menü außerdem
**In der Zeile anhalten** und **In Lambda n anhalten** (siehe
[Lambda-Haltepunkte](#lambda-breakpoints)). Das Rechtsklickmenü des Editors hat ein
Untermenü **Haltepunkte** mit jeder Haltepunkt-Aktion für die Zeile: Haltepunkt
umschalten, Temporären Haltepunkt umschalten, Aufzeichnenden Haltepunkt umschalten, Haltepunkt im
Lambda umschalten auf einer Zeile, die ein Lambda beginnt, Logpoint hinzufügen, Ausgelösten
Haltepunkt hinzufügen, Haltepunkt bearbeiten, Haltepunkt in Gruppe verschieben, Haltepunkt aktivieren /
deaktivieren, dann Haltepunkte… und Haltepunkte stummschalten. Während das Programm
angehalten ist, hat das Menü des Editors außerdem Bis zum Cursor ausführen,
[Bis zum Cursor ausführen (Haltepunkte ignorieren)](/docs/debugging-values#force-run-to-cursor), Wert am Cursor anzeigen,
[Ausdruck auswerten](/docs/debugging-values#the-evaluate-window) und Zu Überwachungen hinzufügen.

Klicken Sie in den Streifen der Randspalte, um einen Haltepunkt umzuschalten; Shift+Klick fügt einen
[Logpoint](#logpoints) hinzu. Auf einer leeren Zeile oder einer Zeile, die nur einen
Kommentar enthält, lässt sich kein Haltepunkt setzen; die Statusleiste sagt das. Entfernen ist immer möglich. Eine Zeile mit
nur einer schließenden `}` nimmt einen Haltepunkt an.

Einen Haltepunkt zu entfernen, den Sie eingerichtet haben, fragt nicht nach: einen mit einer Bedingung, einer Protokollmeldung,
einer Trefferzahl, einer Gruppe oder einem Filter, einen Methoden-Haltepunkt oder Feld-Überwachungspunkt
mit einer Bedingung oder einen
[Ausnahme-Haltepunkt nach Typ](#exception-breakpoints-by-type). Die Statusleiste
sagt, dass er entfernt wurde, und
[**Bearbeiten: Letztes Entfernen rückgängig machen**](/docs/undo-history#undo-last-removal)
(`edit.undoRemoval`, im Menü Bearbeiten; ohne Taste, bis Sie ihm eine geben) stellt den
letzten so wieder her, wie er war, mit seiner Bedingung, Gruppe und seinen Filtern. Dasselbe tut er
für eine [Überwachung](/docs/debugging-values#watches) und einen [angehefteten Wert](/docs/debugging-values#pinned-values). Kann der Haltepunkt
nicht an seinen Platz zurück (die Datei wurde geschlossen, die Zeile lautet anders,
oder ein neuer Haltepunkt sitzt darauf), sagt er das und ändert nichts. Ein einfacher
Haltepunkt wird nicht festgehalten: Ein Klick setzt ihn wieder.

**Debuggen: Haltepunkte…** (`C-c C-d l`; Ctrl+Shift+F8 in der Tastenbelegung IntelliJ,
⇧⌘F8 unter macOS) listet jeden Haltepunkt auf. Jede Zeile hat das Symbol der Randspalte für seine Art, seine Datei,
Zeile und seinen Code, darunter, was er tut (seine Bedingung oder Protokollmeldung), und
seinen Ordner, relativ zum Projekt (keiner bei einer Datei im Projektstamm) oder mit
Ihrem Home-Ordner als `~` abgekürzt. Gibt es keine Haltepunkte, sagt die Liste, wie man
einen setzt. Ein Haltepunkt, der auf einen anderen wartet, sagt, auf welchen, etwa *Wartet, bis
shelf.js:12 erreicht wird*, und einer in einer [Gruppe](#breakpoint-groups) nennt sie, etwa
*Gruppe: checkout*. Tippen Sie, um die Liste nach Datei, Code oder Gruppenname zu filtern; Enter springt
zum ausgewählten Haltepunkt, Alt+E aktiviert oder deaktiviert ihn, Alt+D entfernt ihn,
Alt+G schaltet seine ganze Gruppe ein oder aus, und Alt+M schaltet alle stumm. Diese Tasten gehören
in jeder Tastenbelegung der Liste selbst: In Emacs startet Alt+G hier nicht die Gehe-zu-Tasten
`M-g`. [Methoden-Haltepunkte und Feld-Überwachungspunkte](#method-breakpoints-and-field-watchpoints)
von Java werden nach den Zeilen-Haltepunkten aufgeführt.

**Debuggen: Haltepunkte stummschalten** (`C-c C-d m`) schaltet jeden Haltepunkt aus, ohne
ihn zu entfernen, bis Sie den Befehl erneut ausführen. Er hindert auch Ausnahme-Haltepunkte daran,
das Programm anzuhalten; Ihre Wahl für abgefangene und nicht abgefangene Ausnahmen kehrt zurück, wenn Sie
ihn ausschalten. Solange Haltepunkte stummgeschaltet sind, ist jedes Symbol verblasst, der Hover-Text eines Symbols sagt,
dass keiner von ihnen das Programm anhält, Haltepunkte stummschalten ist unter
Ausführen ▸ Haltepunkte abgehakt, und die Zustandszeile des Debug-Fensters sagt „Haltepunkte stummgeschaltet“.
Editora merkt sich die Wahl für jedes Projekt, sodass ein stummgeschaltetes Projekt stummgeschaltet bleibt,
wenn Sie es wieder öffnen. **Debuggen: Haltepunkt aktivieren / deaktivieren** (`C-c C-d t`)
schaltet den Haltepunkt auf der Cursorzeile um. Diese Befehle stehen unter
**Ausführen ▸ Haltepunkte**.

## Logpoints

Ein Logpoint protokolliert bei jedem Durchlauf seiner Zeile eine Meldung, und das Programm läuft
weiter, ohne anzuhalten, wie ein `print`, das Sie nicht in den Code einfügen und wieder
entfernen müssen. IntelliJ IDEA nennt sie nicht anhaltende Haltepunkte mit einer Protokollmeldung,
und VS Code nennt sie Logpoints.

Um einen in einem Schritt hinzuzufügen, klicken Sie mit **Shift+Klick** in die Haltepunktspalte auf der Zeile,
wie in IntelliJ, oder führen Sie **Debuggen: Logpoint hinzufügen…** (`debug.addLogpoint`;
`C-c C-d g` in der Tastenbelegung Emacs) auf der Cursorzeile aus. Er steht auch im Rechtsklick-Untermenü
**Haltepunkte** des Editors und unter **Ausführen ▸ Haltepunkte**. Ein kleines Formular,
*Logpoint hinzufügen* mit Datei und Zeile im Titel, fragt nur nach der
**Protokollmeldung**. Setzen Sie einen Ausdruck in geschweifte Klammern, um seinen Wert einzufügen:
`{item.name}: total = {total}`. Während das Programm angehalten ist, vervollständigt das Feld
den `{expression}` am Cursor, wie es das vollständige Formular
[Haltepunkt bearbeiten](#edit-breakpoint) tut.

![Das Formular Logpoint hinzufügen — shelf.js:13 über dem Editor: der Code der Zeile total += subtotal; über einem Feld Protokollmeldung mit {item.name}: total = {total}, ein Hinweis, dass bei jedem Durchlauf der Zeile protokolliert wird und das Programm nicht anhält, und die Schaltflächen Abbrechen und OK](/screenshots/docs/debug-add-logpoint.png "Logpoint hinzufügen fragt nur nach der Meldung; geschweifte Klammern fügen einen Wert ein.")

OK macht die Zeile zu einem Logpoint, gezeichnet als blaue Raute, und die Statusleiste sagt,
dass er protokolliert und nie anhält. OK ist ausgegraut, solange die Meldung leer ist, sodass das
Formular nie einen Haltepunkt hinterlässt, der das Programm anhält; Abbrechen fügt nichts hinzu.
Auf einer Zeile, die bereits einen Haltepunkt hat, öffnet sich das Formular mit dessen aktueller
Meldung, und OK ändert nur die Meldung: Bedingung und Trefferzahl bleiben.
Eine Zeile ohne Code wird abgelehnt, wie bei einem Haltepunkt. Ein einfacher Klick in die
Randspalte schaltet weiterhin einen gewöhnlichen Haltepunkt um.

Bei jedem Durchlauf der Zeile erscheint die Meldung mit den eingesetzten Werten in
der Konsole des Debug-Fensters. Eine Bedingung oder eine Trefferzahl, gesetzt in
**Haltepunkt bearbeiten**, entscheidet, welche Durchläufe der Zeile protokollieren.

Eine Meldung kann auch sagen, wo sie lief, mit den Tracepoint-Platzhaltern von Visual Studio:
`$FUNCTION` für die Funktion oder Methode, `$CALLER` für die, die sie aufgerufen hat,
`$CALLSTACK` für die ganze Aufrufliste (ein Frame pro Zeile, unter der Meldung)
sowie `$TID` und `$TNAME` für ID und Namen des Threads, wie in
`total = {total} in $FUNCTION, called from $CALLER`. Kein Debugger kennt diese
Platzhalter, daher hält ein Logpoint, der einen davon verwendet, das Programm bei jedem Treffer kurz an,
während Editora die Meldung schreibt, und lässt es dann weiterlaufen.

![Eine JavaScript-Sitzung, angehalten in Zeile 20 von shelf.js, die blaue Raute des Logpoints in Zeile 13 und die Konsole des Debug-Fensters mit vier protokollierten Zeilen: 'Pencil': total = 0, 'Notebook': total = 4.800000000000001, 'Stapler': total = 13.05 und 'Marker': total = 21.950000000000003](/screenshots/docs/debug-logpoint-console.png "Jeder Durchlauf der Schleife protokolliert eine Zeile in der Konsole; das Programm hat dort nie angehalten.")

Der eigene JVM-Debugger von Editora, der [Groovy](/docs/groovy#debugging),
[Kotlin](/docs/kotlin#debugging), [Clojure](/docs/clojure#debugging) und
[Scala-Skripte](/docs/scala#debugging) debuggt, unterstützt noch keine Logpoints: Ein
Logpoint wird dort nicht gesetzt, und sein Hover-Text sagt, warum. netcoredbg, der C#-Debugger, protokolliert sie nicht selbst, daher
tut Editora es: Bei jedem Treffer hält das Programm kurz an, jeder `{expression}` wird
dort ausgewertet, wo es angehalten hat, die Meldung wird in die Debug-Konsole geschrieben, und
das Programm läuft weiter. Der Editor springt nicht zur Zeile, und der Halt wird nicht
im [Debug-Verlauf](/docs/debugging-threads#debug-history) behalten.

## Temporäre Haltepunkte

Ein temporärer Haltepunkt wird entfernt, sobald das Programm an ihm anhält, daher hält er
das Programm nur einmal an. **Debuggen: Temporären Haltepunkt umschalten**
(`C-c C-d 1`; Ctrl+Alt+Shift+F8 in der Tastenbelegung IntelliJ, ⌥⇧⌘F8 unter macOS) wirkt
auf die Cursorzeile:

- auf einer Zeile ohne Haltepunkt fügt er einen temporären hinzu;
- auf einer Zeile mit einem gewöhnlichen Haltepunkt macht er diesen Haltepunkt temporär
  und behält seine Bedingung und Trefferzahl;
- auf einer Zeile mit einem temporären Haltepunkt entfernt er ihn.

Der Befehl steht auch unter **Ausführen ▸ Haltepunkte** und im Rechtsklick-Untermenü
**Haltepunkte** des Editors. In **Haltepunkt bearbeiten** macht **Nach Treffer entfernen** jeden Haltepunkt zu einem
temporären oder wieder zurück.

Der Punkt eines temporären Haltepunkts trägt eine „1“ (einer mit einer Bedingung oder einer Trefferzahl
zeigt stattdessen die „=“-Striche), und sein Hover-Text und seine Zeile in **Debuggen: Haltepunkte…**
sagen *Wird nach dem Treffer entfernt*. Hält das Programm an ihm an, entfernt Editora ihn, auch
aus der laufenden Sitzung, und die Statusleiste sagt *Temporärer Haltepunkt in Zeile
N erreicht und entfernt.* Ein temporärer Haltepunkt mit einer Bedingung oder einer Trefferzahl wird
erst entfernt, wenn er das Programm tatsächlich anhält. Ein Logpoint hält das
Programm nie an, daher wird er nie entfernt.

## Aufzeichnende Haltepunkte

Ein aufzeichnender Haltepunkt behält einen Halt, statt angehalten zu bleiben. Bei jedem
Treffer behält der [Debug-Verlauf](/docs/debugging-threads#debug-history) diesen Halt, mit seiner Aufrufliste,
den lokalen Werten des angehaltenen Frames, Ihren Überwachungen und den Inline-Werten der Zeile,
und das Programm läuft sofort weiter. Der Editor springt nicht zur Zeile, und die
Debug-Konsole vermerkt jeden als *Halt n aufgezeichnet:*, gefolgt von der Stelle, an der er war.
Danach lesen Zurück, Vorwärts und Werteverlauf anzeigen die aufgezeichneten Halte wie
jeden anderen, sodass Sie verfolgen können, wie sich ein Wert über viele Durchläufe einer Schleife geändert hat,
ohne jeden einzeln durchzugehen. Das ist es, was die Tracepoints von Visual Studio und
die nicht anhaltenden Haltepunkte von IntelliJ tun, nur dass die Werte behalten statt
protokolliert werden.

**Debuggen: Aufzeichnenden Haltepunkt umschalten** (`debug.toggleRecordingBreakpoint`, unter
**Ausführen ▸ Haltepunkte** und im Rechtsklick-Untermenü **Haltepunkte** des Editors) wirkt
auf die Cursorzeile:

- auf einer Zeile ohne Haltepunkt fügt er einen aufzeichnenden hinzu;
- auf einer Zeile mit einem gewöhnlichen Haltepunkt lässt er diesen Haltepunkt aufzeichnen
  und behält seine Bedingung und Trefferzahl;
- auf einer Zeile mit einem aufzeichnenden Haltepunkt entfernt er ihn.

In **Haltepunkt bearbeiten** macht **Aufzeichnen und weiter** jeden Haltepunkt zu einem
aufzeichnenden oder wieder zurück. Ein aufzeichnender Haltepunkt wird violett mit einem Ring gezeichnet,
und sein Hover-Text sagt *Wird im Debug-Verlauf aufgezeichnet; das Programm läuft weiter*. Eine
Bedingung oder eine Trefferzahl entscheidet weiterhin, wann er aufzeichnet. Ein Logpoint hält
das Programm nie an, daher zeichnet er nichts auf.

Eine Sitzung zeichnet höchstens 500 Halte auf. Danach hält ein aufzeichnender Haltepunkt
das Programm an, wie es ein gewöhnlicher tut, und die Statusleiste sagt, warum. Er hält auch
wie üblich an, wenn der Debug-Verlauf unter **Einstellungen → Debuggen →
Verlauf** ausgeschaltet ist, da es keinen Ort gibt, an dem der Halt behalten werden könnte.

## Ausgelöste Haltepunkte

Ein ausgelöster Haltepunkt wartet, bis ein anderer Haltepunkt erreicht wird. Bis dahin
hält er das Programm nicht an; von da an hält er an wie jeder andere Haltepunkt,
für den Rest dieser Debug-Sitzung. In der nächsten Sitzung wartet er wieder. Verwenden Sie einen,
wenn eine Zeile oft läuft, aber erst wichtig ist, nachdem etwas anderes geschehen ist: ein
Haltepunkt in einer Schleife, der erst anhalten soll, wenn eine bestimmte Anfrage
eingegangen ist, zum Beispiel. Das ist der ausgelöste Haltepunkt von VS Code, das
*Disable until hitting the following breakpoint* von IntelliJ IDEA und das *Only
enable when the following breakpoint is hit* von Visual Studio.

**Debuggen: Ausgelösten Haltepunkt hinzufügen…** (`debug.addTriggeredBreakpoint`) wirkt auf
die Cursorzeile. Er listet die anderen Zeilen-Haltepunkte mit ihrer Datei, Zeile und
ihrem Code auf; wählen Sie den, auf den gewartet werden soll. Die Zeile bekommt einen Haltepunkt, wenn sie keinen hat,
und ein gewöhnlicher behält seine Bedingung und Trefferzahl. Der Haltepunkt, auf den er bereits
wartet, ist abgehakt, und ihn erneut zu wählen, lässt den Haltepunkt wieder wie
üblich anhalten. Die Liste lässt jeden Haltepunkt weg, der direkt oder über
andere auf diesen wartet, sodass zwei Haltepunkte nie aufeinander warten. Gibt es keinen
anderen Haltepunkt, auf den gewartet werden kann, sagt die Statusleiste, dass Sie diesen zuerst setzen sollen. Der
Befehl steht in der Befehlspalette, unter **Ausführen ▸ Haltepunkte**, im Rechtsklick-Untermenü
**Haltepunkte** des Editors und im Randspaltenmenü eines Haltepunkts. In **Haltepunkt
bearbeiten** tut das Feld **Warten auf** dasselbe; wählen Sie *Keinen anderen
Haltepunkt*, um nicht mehr zu warten.

![shelf.js mit Haltepunkten in den Zeilen 12 und 13 und, in Zeile 21, einem Haltepunkt mit Sanduhr; über dem Editor die Liste Debuggen: Ausgelösten Haltepunkt hinzufügen… für Zeile 21 mit shelf.js:12 const subtotal = item.price * item.qty; angehakt und shelf.js:13 total += subtotal; darunter](/screenshots/docs/debug-triggered-breakpoint.png "Ein ausgelöster Haltepunkt in Zeile 21 wartet auf den in Zeile 12.")

Ein ausgelöster Haltepunkt trägt eine Sanduhr auf seinem Punkt, und sein Hover-Text sagt
*Wartet, bis shelf.js:12 erreicht wird*. Solange eine Sitzung läuft und sein Auslöser noch nicht
erreicht wurde, wird er hohl gezeichnet, und sein Hover-Text sagt *Wartet: shelf.js:12 wurde
in dieser Sitzung noch nicht erreicht*. Hält der Auslöser das Programm an, sagen das die Statusleiste
und die Debug-Konsole, etwa *shelf.js:12 wurde erreicht: der Haltepunkt, der
darauf wartet, hält jetzt*. Ein [aufzeichnender Haltepunkt](#recording-breakpoints) kann
ebenfalls ein Auslöser sein: Er zeichnet den Halt auf und lässt die wartenden Haltepunkte anhalten.

Das Warten übernimmt Editora, nicht der Debugger, daher funktionieren ausgelöste Haltepunkte
mit jedem Debugger, den Editora ausführt, und in Dateien, die nicht offen sind. Sie werden
mit den Haltepunkten des Projekts gespeichert, und die Verbindung hält, wenn Sie die Datei bearbeiten
und sich die Zeilen verschieben. Entfernen Sie den Haltepunkt, auf den er wartet, wird ein ausgelöster
Haltepunkt zu einem gewöhnlichen und hält sofort an. Nur Zeilen-Haltepunkte können
Auslöser sein; ein [Methoden-Haltepunkt oder
Feld-Überwachungspunkt](#method-breakpoints-and-field-watchpoints) nicht.

## Haltepunktfilter

Einem Haltepunkt auf einer Zeile, die viele Threads oder Aufrufer durchlaufen, lässt sich sagen,
nur für die anzuhalten, die Sie interessieren, wie es die Haltepunktfilter von IntelliJ IDEA tun.
[Haltepunkt bearbeiten](#edit-breakpoint) hat dafür drei Felder:

- **Nur in Threads:** hält nur in Threads an, deren Name passt, etwa
  `worker-*`.
- **Nur bei Aufruf aus:** hält nur an, wenn die Funktion, die diese aufgerufen hat,
  passt, etwa `OrderService.save`.
- **Nur beim Objekt mit Markierung:** hält nur an, wenn `this` (`self` in Python, Ruby
  und Rust, `$this` in PHP) das Objekt ist, dem Sie diese Bezeichnung mit
  [Objekt markieren](/docs/debugging-values#marking-objects) gegeben haben.

Muster werden durch Kommas getrennt, `*` und `?` sind Platzhalter, `!` vor einem
Muster schließt es aus, und Groß- und Kleinschreibung wird ignoriert: `worker-*, !worker-0` ist jeder
Worker außer dem ersten. Ein Haltepunkt mit Filtern wird als bedingter Haltepunkt gezeichnet, und
sein Hover-Text und die Haltepunktliste nennen sie, etwa *Nur in Threads:
`worker-*`*.

Die Filter prüft Editora, nicht der Debugger, daher funktionieren sie mit
jeder Sprache. Bei jedem Treffer sieht sich Editora den Thread, den Aufrufer und das
Objekt an, und wenn eines nicht passt, lässt es das Programm weiterlaufen, ohne den
Halt zu zeigen. Die [Trefferzahl](#edit-breakpoint) und die
[Protokollmeldung](#logpoints) eines gefilterten Haltepunkts zählen nur die Treffer, die die Filter passieren.

Um bei einem bestimmten Objekt anzuhalten, markieren Sie es beim ersten Halt des Haltepunkts: Solange kein Objekt
die Bezeichnung trägt, lässt der Instanzfilter jeden Treffer durch, und sobald eines sie
trägt, gehören die nächsten Halte diesem Objekt.

## Haltepunktgruppen

Haltepunkte lassen sich in benannte Gruppen legen, wie in IntelliJ IDEA, und eine ganze Gruppe
auf einmal ein- oder ausschalten: Die Haltepunkte für einen Fehler oder für einen Teil des
Programms können gesetzt bleiben, während Sie an etwas anderem arbeiten.

**Debuggen: Haltepunkt in Gruppe verschieben…** (`debug.moveBreakpointToGroup`) fragt nach
der Gruppe des Haltepunkts der Cursorzeile: Wählen Sie eine der vorhandenen Gruppen,
tippen Sie einen neuen Namen, oder lassen Sie das Feld für keine Gruppe leer. Der Befehl steht unter **Ausführen ▸ Haltepunkte**, im
Rechtsklick-Untermenü **Haltepunkte** des Editors und im Randspaltenmenü eines Haltepunkts. Auf
einer Zeile ohne Haltepunkt sagt das die Statusleiste. In **Haltepunkt bearbeiten**
tut das Feld **Gruppe** dasselbe.

**Debuggen: Haltepunktgruppe aktivieren/deaktivieren…** (`debug.toggleBreakpointGroup`)
listet die Gruppen auf, jede mit der Anzahl ihrer Haltepunkte, abgehakt (✓), wenn alle
an sind, und mit – markiert, wenn nur einige es sind. Eine Gruppe zu wählen, schaltet alle ihre
Haltepunkte ein, oder alle aus, wenn sie bereits alle an sind. Eine laufende Sitzung
erfährt es sofort. Haltepunkte in Dateien, die nicht offen sind, folgen ebenfalls, und ebenso
Methoden-Haltepunkte und Feld-Überwachungspunkte, die aus
[einer importierten Datei](#exporting-and-importing-breakpoints) in eine Gruppe gekommen sind.

In **Debuggen: Haltepunkte…** nennt jede Zeile ihre Gruppe, das Tippen des Namens einer Gruppe
listet ihre Haltepunkte auf, und Alt+G schaltet die Gruppe der ausgewählten Zeile ein oder aus.

![Die Haltepunktliste über shelf.js: shelf.js:12 und shelf.js:13, hohl, markiert mit Deaktiviert · Gruppe: checkout, und shelf.js:21 markiert mit Wartet, bis shelf.js:12 erreicht wird · Gruppe: report; die Tastenzeile endet mit Alt+G Gruppe ein/aus und Alt+M alle stumm](/screenshots/docs/debug-breakpoint-groups.png "Die Haltepunktliste mit ausgeschalteter Gruppe checkout.")

## Haltepunkte exportieren und importieren

**Debuggen: Haltepunkte exportieren…** (`debug.exportBreakpoints`) schreibt Ihre
Haltepunkte in eine Datei, die Sie behalten oder mit einem Teammitglied teilen können, wie es
Export Breakpoints von Visual Studio tut. Liegen einige Haltepunkte in Gruppen, fragt er zuerst,
ob alle oder die einer Gruppe geschrieben werden sollen. Die Datei behält von jedem
Haltepunkt Bedingung, Protokollmeldung, Trefferzahl, Lambdas, ob er aufzeichnet oder
nach dem Treffer entfernt wird, seine Gruppe und den Haltepunkt, auf den er wartet, dazu
Methoden-Haltepunkte und Feld-Überwachungspunkte. Dateien innerhalb des Projekts werden
relativ dazu geschrieben, sodass die Datei in einer anderen Kopie des Projekts funktioniert. Der Code einer
Zeile in einer [verschlüsselten Datei](/docs/encrypted-files) wird darin weggelassen.

**Debuggen: Haltepunkte importieren…** (`debug.importBreakpoints`) setzt die Haltepunkte
einer solchen Datei wieder. Jeder kommt auf die Zeile, auf der sein Code jetzt steht, sodass Änderungen
seit dem Export ihn nicht auf die falsche Zeile setzen. Eine Zeile, die bereits einen
Haltepunkt hat, behält ihren eigenen, und Haltepunkte in Dateien, die es nicht gibt, werden
übersprungen. Die Statusleiste zählt sie, etwa *5 Haltepunkte importiert; 1 schon
gesetzt, 0 in nicht gefundenen Dateien.* Eine laufende Sitzung bekommt die importierten Haltepunkte
sofort, in offenen wie in geschlossenen Dateien. Eine Datei, die keine Editora-Haltepunktdatei ist,
oder eine, die von einem neueren Editora geschrieben wurde, wird abgelehnt, und nichts wird importiert.

Beide Befehle stehen unter **Ausführen ▸ Haltepunkte** und in der Befehlspalette.

## Lambda-Haltepunkte

In Java hält ein Zeilen-Haltepunkt einmal an, wenn seine Zeile läuft, und nie in einem
Lambda auf dieser Zeile. Bei `items.forEach(x -> System.out.println(x));` hält er
an, bevor `forEach` aufgerufen wird, nicht jedes Mal, wenn der Rumpf des Lambdas läuft, denn der Rumpf
läuft später, als eigener Code. Ein Lambda-Haltepunkt hält dort an. In JavaScript
und TypeScript gilt dasselbe für Pfeilfunktionen und Funktionsausdrücke:
bei `items.filter((item) => item.price < 1)` hält ein Lambda-Haltepunkt in
`item.price < 1` einmal für jedes Element an.

**Debuggen: Haltepunkt im Lambda umschalten** (`debug.toggleLambdaBreakpoint`) setzt einen
Haltepunkt, der in dem Lambda anhält, in dem der Cursor steht, oder im ersten auf
der Zeile des Cursors, jedes Mal, wenn sein Rumpf läuft, mit den Parametern des Lambdas unter
Variablen. Seine Tasten sind Shift+F9 (⇧F9 unter macOS) in den Tastenbelegungen VS Code, CUA und Sublime
Text und `C-c C-d S-l` in der Tastenbelegung Emacs. Er steht unter
**Ausführen ▸ Haltepunkte** und im Rechtsklick-Untermenü **Haltepunkte** des Editors auf
einer Zeile, die ein Lambda beginnt.

- Auf einer Zeile ohne Haltepunkt fügt er einen hinzu, der nur in diesem Lambda anhält.
- Auf einer Zeile mit einem Haltepunkt fügt er dieses Lambda zu den Stellen hinzu, an denen er anhält.
- Auf einem Lambda, in dem der Haltepunkt bereits anhält, nimmt er das Lambda weg und
  entfernt den Haltepunkt, wenn er sonst nirgends anhält.

Die Statusleiste sagt, was geschehen ist, etwa *Haltepunkt in Lambda 1 in Zeile 12.* Auf einer
Zeile, die kein Lambda beginnt, sagt sie das, und in anderen Sprachen sagt sie, dass Lambda-Haltepunkte
für Java-, JavaScript- und TypeScript-Dateien gedacht sind.

Klicken Sie mit der rechten Maustaste auf den Punkt eines Haltepunkts auf einer Zeile mit Lambdas, um zu wählen, wo er
anhält, in beliebiger Kombination: **In der Zeile anhalten** (**Debuggen: Halt in der
Zeile ein/aus**, `debug.toggleStopOnLine`, auf der Zeile des Cursors) und **In Lambda 1 anhalten**,
**In Lambda 2 anhalten**… für jedes Lambda, das die Zeile beginnt, von links nummeriert,
jeweils gefolgt vom Anfang seines Lambdas.
Mindestens eine Stelle bleibt an: Ist kein Lambda abgehakt, hält der Haltepunkt wieder
auf der Zeile an.

![Shelf.java mit einem Haltepunkt in Zeile 56, .filter(item -> item.price() < 1.0), dessen Punkt ein λ trägt, und das Rechtsklickmenü des Punkts: Haltepunkt bearbeiten…, Haltepunkt deaktivieren, Haltepunkt entfernen, In der Zeile anhalten nicht abgehakt, In Lambda 1 anhalten: item -> item.price() < 1.0) abgehakt und Haltepunkte…](/screenshots/docs/debug-lambda-breakpoint.png "Ein Lambda-Haltepunkt: das λ auf seinem Punkt und das Menü, das wählt, wo er anhält.")

Ein solcher Haltepunkt trägt ein λ auf seinem Punkt, und sein Hover-Text sagt *Hält auch in
Lambda 1 an* oder *Hält nur in Lambda 1 an*. Er behält seine Bedingung, Trefferzahl und
Protokollmeldung für jede Stelle, an der er anhält, und wird mit den Haltepunkten des Projekts
gespeichert. Lambdas werden über ihre Nummer auf der Zeile behalten, sodass Bearbeitungen weiter vorne
in der Zeile sie nicht verlieren; hat die Zeile dieses Lambda nicht mehr, hält der
Haltepunkt stattdessen auf der Zeile an.

In JavaScript und TypeScript sind die Lambdas einer Zeile ihre Pfeilfunktionen
(einschließlich `async`-Pfeilfunktionen und solcher mit einem TypeScript-Rückgabetyp, etwa
`async (id): Promise<Item> => …`) und die `function`-Ausdrücke,
die nicht am Zeilenanfang stehen, etwa ein als
`function (item) { … }` übergebener Callback. Eine Funktionsdeklaration, die ihre Zeile beginnt, braucht keinen
Lambda-Haltepunkt: Ein Zeilen-Haltepunkt dort hält bereits in ihr an. Pfeile innerhalb von
Zeichenketten, Template-Literalen und Kommentaren zählen nicht. Der Haltepunkt hält dort an, wo
der Rumpf der Funktion beginnt: beim Ausdruck nach `=>` oder bei der ersten Anweisung
in ihren geschweiften Klammern.

Java, JavaScript und TypeScript haben Lambda-Haltepunkte. Die anderen JVM-Sprachen
und die anderen Debugger verwenden Zeilen-Haltepunkte.

## Inline-Haltepunkte

Ein Zeilen-Haltepunkt hält dort an, wo seine Zeile beginnt. Bei `load(); render(items);`
hält er an, bevor `load()` läuft. Ein Inline-Haltepunkt hält stattdessen an einer späteren Position in
der Zeile an: vor `render(items)`, nachdem `load()` gelaufen ist.

**Debuggen: Inline-Haltepunkt umschalten** (`debug.toggleInlineBreakpoint`) setzt einen
am Cursor. Er steht im Rechtsklick-Untermenü **Haltepunkte** des Editors in
Java-, JavaScript- und TypeScript-Dateien und in der Befehlspalette; er hat keine
eigene Taste. Wo er hinkommt, hängt vom Debugger ab:

- **Beim Debuggen mit dem JavaScript-Debugger oder mit dem Java-Debugger auf einer
  Zeile, die bereits einen Haltepunkt hat,** fragt Editora den Debugger, wo die
  Zeile anhalten kann. Der Haltepunkt kommt an die letzte dieser Positionen am oder
  vor dem Cursor.
- **In JavaScript und TypeScript ohne laufenden Debugger** kommt er an den
  Anfang des Worts am Cursor. Der Debugger verschiebt ihn beim Start der Sitzung an die nächste Stelle,
  an der er anhalten kann.
- **In Java, mit dem Cursor in einem Lambda,** ist er ein
  [Lambda-Haltepunkt](#lambda-breakpoints) in diesem Lambda.
- **Andere Sprachen** brauchen einen laufenden Debugger, der sagt, wo seine Zeilen
  anhalten können. Der Python-Debugger und die Rust/C/C++-Debugger (CodeLLDB, GDB) melden keine
  Spalten, daher gilt das vorerst für JavaScript, TypeScript und Java.

Auf einer Zeile ohne Haltepunkt fügt er einen hinzu, der nur dort anhält. Auf einer Zeile
mit einem Haltepunkt fügt er diese Position zu den Stellen hinzu, an denen er anhält. Erneut an derselben
Position nimmt er die Position weg und entfernt den Haltepunkt, wenn er
sonst nirgends anhält. Die Statusleiste sagt, was geschehen ist, etwa
*Inline-Haltepunkt in Zeile 12, Spalte 9.*

Jede Position zeigt einen kleinen roten Punkt im Code, grau, solange der Haltepunkt
aus ist. Der Punkt des Haltepunkts in der Randspalte trägt das λ, das Lambda-Haltepunkte
haben, und sein Hover-Text sagt *Hält auch in Spalte 9 an* oder *Hält nur in Spalte 9 an*.
Die Positionen werden mit den Haltepunkten des Projekts gespeichert. Sie folgen dem Tippen auf
ihrer Zeile; eine Position nach einem Zeilenumbruch, den Sie dort tippen oder löschen, wird
verworfen.

## Methoden-Haltepunkte und Feld-Überwachungspunkte

In Java kann ein Haltepunkt statt auf einer Zeile auf einer Methode oder einem Feld sitzen.

**Debuggen: Methoden-Haltepunkt umschalten** (`debug.toggleMethodBreakpoint`,
`C-c C-d S-m`) hält das Programm an, wenn die Methode, in der der Cursor steht, betreten wird,
bevor ihr Rumpf läuft. Er deckt jede Überladung dieses Namens in dieser Klasse ab, aber
nicht die Methode in einer Unterklasse. **Debuggen: Feld-Überwachungspunkt umschalten**
(`debug.toggleFieldWatchpoint`, `C-c C-d S-w`) hält das Programm an, wenn dem auf der
Cursorzeile deklarierten Feld etwas zugewiesen wird, in jeder Instanz der Klasse.
Führen Sie einen der beiden erneut auf derselben Methode oder demselben Feld aus, um ihn zu entfernen; die Statusleiste sagt,
was hinzugefügt oder entfernt wurde. Beide stehen unter **Ausführen ▸ Haltepunkte**. Die Tastenbelegung IntelliJ IDEA
hat keine Tasten für sie.

Abseits einer Methode oder eines Felds fragen sie nach einem Namen: die Klasse, `#` und das
Member, etwa `com.example.Order#total` oder `com.example.Order#count`. Die
Eingabe beginnt mit der Klasse des Cursors. Eine verschachtelte Klasse wird mit
`$` geschrieben, wie in `com.example.Order$Line#price`. `com.example.Order::total` und
`com.example.Order.total()` werden genauso gelesen.

Während das Programm angehalten ist, setzt **Anhalten, wenn sich der Wert ändert** im Rechtsklickmenü des
Variablenbaums (`debug.watchSelectedField`) einen Feld-Überwachungspunkt auf das Feld, das eine Zeile zeigt, etwa
ein Feld von `this` oder eines Objekts, das Sie aufgeklappt haben. Eine lokale Variable lässt sich nicht
überwachen, und die Statusleiste sagt das.

Methoden-Haltepunkte und Feld-Überwachungspunkte werden pro Projekt mit den Zeilen-Haltepunkten
gespeichert, und jede Java-Sitzung bekommt sie. **Debuggen: Haltepunkte…** listet
sie nach den Zeilen-Haltepunkten auf, als *Methoden-Haltepunkt* oder *Feld-Überwachungspunkt,
hält an bei: Zuweisung*. Dort aktiviert oder deaktiviert Alt+E einen, Alt+D entfernt ihn,
und Enter öffnet die Methode oder das Feld, gefunden über den Java-Sprachserver.
**Haltepunkte stummschalten** schaltet sie mit den anderen stumm, und
[Bis zum Cursor ausführen (Haltepunkte ignorieren)](/docs/debugging-values#force-run-to-cursor) läuft an ihnen vorbei. Hält einer das Programm an,
sagt die Zustandszeile des Debug-Fensters *Beim Betreten einer Methode angehalten* oder
*Bei einem Feldzugriff angehalten*.

Jeder ist in einer offenen Java-Datei in der Randspalte auf der Deklarationszeile seines Members
markiert: ein Punkt mit einem hineinzeigenden Pfeil für einen Methoden-Haltepunkt, auf der Zeile
jeder Überladung, in der er anhält, und ein Punkt mit einem Auge für einen Feld-Überwachungspunkt. Eine
Markierung ist golden, wenn der Haltepunkt eine Bedingung oder eine Trefferzahl hat, grau, wenn er
deaktiviert ist, und verblasst, solange Haltepunkte stummgeschaltet sind. Zeigen Sie darauf, um zu sehen, was sie ist,
etwa den Namen der Methode und *Methoden-Haltepunkt*; klicken Sie darauf, um sie zu entfernen.
Ein Rechtsklick bietet **Haltepunkt deaktivieren** oder **Haltepunkt aktivieren**,
**Methoden-Haltepunkt entfernen** oder **Feld-Überwachungspunkt entfernen** und
**Haltepunkte…**. Per Tastatur wirken **Debuggen: Methodenhaltepunkte der Zeile aktivieren oder
deaktivieren** (`debug.toggleMarkedMembersEnabled`) und **Debuggen: Methodenhaltepunkte
der Zeile entfernen** (`debug.removeMarkedMembers`) auf die Markierungen
der Cursorzeile. Die Markierung folgt ihrem Member, während Sie bearbeiten. Hat eine Zeile zusätzlich einen
Zeilen-Haltepunkt, zeigt die Randspalte den Zeilen-Haltepunkt, und ein Klick auf eine
nicht markierte Zeile setzt weiterhin einen Zeilen-Haltepunkt.

![Shelf.java mit der Markierung eines Feld-Überwachungspunkts, einem Punkt mit Auge, neben Zeile 13, private final List\<Item\> items;, und der Markierung eines Methoden-Haltepunkts, einem Punkt mit hineinzeigendem Pfeil, neben Zeile 39, Receipt checkout(int limit) {](/screenshots/docs/debug-member-marks.png "Ein Feld-Überwachungspunkt, markiert an seinem Feld, und ein Methoden-Haltepunkt an seiner Methode.")

Die Markierungen werden anhand der Gliederung der Datei durch den Java-Sprachserver gesetzt, daher
gibt es ohne ihn keine; die Haltepunkte halten das Programm trotzdem an. Nur der
Java-Debugger hat Methoden-Haltepunkte und Feld-Überwachungspunkte.

## Ausnahme-Haltepunkte

**Debuggen: Ausnahme-Haltepunkte** (`debug.toggleExceptionBreakpoints`) listet
die Ausnahmefilter des Debuggers für die Sprache der aktuellen Sitzung auf (oder
die der aktiven Datei, wenn keine Sitzung läuft). Ein Häkchen markiert die, die
an sind; einen zu wählen, schaltet ihn ein oder aus, auch während einer Sitzung.

| Sprache | Filter | Beim Start an |
| --- | --- | --- |
| Python | Ausgelöste Ausnahmen, Nicht abgefangene Ausnahmen, Nicht abgefangene Ausnahmen im eigenen Code | Nicht abgefangene Ausnahmen |
| Java | Abgefangene Ausnahmen, Nicht abgefangene Ausnahmen | keine |
| JavaScript | Abgefangene Ausnahmen, Nicht abgefangene Ausnahmen | keine |
| Groovy, Kotlin, Clojure, Scala | Abgefangene Ausnahmen, Nicht abgefangene Ausnahmen | Nicht abgefangene Ausnahmen |
| Rust | Rust: on panic | Rust: on panic |
| C und C++ (CodeLLDB) | C++: on throw, C++: on catch | C++: on throw |
| C# | C#: user-unhandled exceptions, C#: all exceptions | C#: user-unhandled exceptions |
| Ruby | Ruby: any raised exception, Ruby: RuntimeError | keine |
| PHP | PHP: exceptions, errors, warnings, notices, deprecations, everything | keine |
| Dart und Flutter | Alle Ausnahmen, Nicht abgefangene Ausnahmen | Nicht abgefangene Ausnahmen |
| JavaScript in Firefox | Alle Ausnahmen, Nicht abgefangene Ausnahmen, Debugger Statements | Debugger Statements |

Go hat keine zur Auswahl: Delve hält von selbst bei einem Panic an. Der Lua-Debugger hält
ebenfalls von selbst bei einem nicht abgefangenen Fehler an. Elixir und PowerShell haben keine, und Bash
hat keine Ausnahmen.

### Bedingungen für Ausnahmefilter

Manche Debugger nehmen eine Bedingung für ihre eigenen Ausnahmefilter an: zum Beispiel
Abgefangene Ausnahmen und Nicht abgefangene Ausnahmen des JavaScript-Debuggers.
**Debuggen: Bedingung für Ausnahmefilter…** (`debug.exceptionFilterCondition`)
bietet die Filter des Debuggers der laufenden Sitzung an, die eine annehmen, und fragt
nach der Bedingung, die der Debugger prüft, wenn eine Ausnahme geworfen wird: Er
hält nur an, wenn die Bedingung gilt. Was eine Bedingung nennen darf, bestimmt der
Debugger; der JavaScript-Debugger nennt die Ausnahme `error`, wie in
`error.name === "TypeError"` oder `error.message.includes("timeout")`. Die Eingabeaufforderung
sagt, was der Debugger Editora darüber mitgeteilt hat. Einem ausgeschalteten Filter eine Bedingung zu geben,
schaltet den Filter ein; eine leere Bedingung löscht sie. Die Liste der Ausnahme-Haltepunkte
zeigt die Bedingung jedes Filters hinter seinem Namen, und die
Bedingungen werden mit dem Projekt gespeichert.

Das ist nicht die Bedingung eines
[Ausnahme-Haltepunkts nach Typ](#exception-breakpoints-by-type), die Editora
im Frame auswertet, der die Ausnahme geworfen hat, für jeden Debugger. Eine Filterbedingung gehört
dem Debugger, daher haben nur Debugger, die eine anbieten, solche Bedingungen, und erst wenn eine
Sitzung gestartet ist, kann Editora erkennen, welche ihrer Filter eine annehmen.

**Debuggen: Bei abgefangenen Ausnahmen anhalten** hält überall an, wo eine Ausnahme geworfen wird,
auch bei einer, die das Programm abfängt. **Debuggen: Bei nicht abgefangenen Ausnahmen anhalten** hält bei
einer Ausnahme an, die nichts abfängt. Beide stehen unter Ausführen ▸ Haltepunkte, abgehakt, wenn sie an sind,
und im Menü der Schaltfläche ⚠ in der Werkzeugleiste des Debug-Fensters. Solange einer
an ist, wird das ⚠ in der Akzentfarbe gezeichnet, und sein Tooltip sagt, welche an sind.
Sie wirken auf die Sprache der laufenden Sitzung, sonst auf die der aktiven Datei, und
Editora merkt sich Ihre Wahl für jedes Projekt. Um nur bei bestimmten
Java-Ausnahmeklassen anzuhalten, listen Sie sie, durch Kommas getrennt, unter **Ausnahme-Haltepunkte: nur diese
Klassen** auf der Karte Java von **Einstellungen → Debuggen** auf (zum Beispiel
java.lang.IllegalStateException). Bleibt das leer, halten beide bei jeder Ausnahme an.

Bei einem Ausnahme-Halt wird die Zeile, die geworfen hat, rot gezeichnet, die
[Ausnahmekarte](#exception-card) öffnet sich darunter, und Typ und
Meldung der Ausnahme bilden die oberste Zeile unter Variablen.

Eine Sitzung startet mit den Filtern, die ihr Debugger standardmäßig einschaltet, daher hält ein
Python-Programm dort an, wo eine nicht abgefangene Ausnahme ausgelöst wird, mit Typ und Meldung der
Ausnahme im Debug-Fenster und in der Statusleiste. In
Python zählt auch `sys.exit()` mit einem Code ungleich null als nicht abgefangene Ausnahme;
Fortsetzen beendet dann das Programm. Editora merkt sich Ihre Wahl für jede Sprache und
jedes Projekt.

## Ausnahme-Haltepunkte nach Typ

Um nur bei bestimmten Ausnahmen anzuhalten, nennen Sie ihren Typ, wie es die Ausnahme-Haltepunkte
von IntelliJ IDEA tun. **Debuggen: Ausnahme-Haltepunkt hinzufügen…**
(`debug.addExceptionBreakpoint`, auch unter **Ausführen ▸ Haltepunkte**) öffnet ein Formular
mit:

- **Ausnahmetyp**: ein Typ oder durch Kommas getrennte Muster. `*` und `?` sind
  Platzhalter, und `!` vor einem Muster schließt es aus, daher funktionieren `java.io.*`, `*Error`
  und `!InterruptedException`. Ein Muster passt auf den vollen Typ oder seinen
  letzten Teil, daher passt `KeyError` auf `KeyError` von Python. Leer ist jeder Typ.
- **Sprache**: die Sprache, für deren Ausnahmen er gilt.
- **Bedingung** (optional): ein Ausdruck, der dort ausgewertet wird, wo die Ausnahme
  geworfen wurde. `KeyError` mit `order.id == 42` hält beim Fehler dieser einen Bestellung an und
  lässt den Rest vorbei.
- **Aktiviert**.

Ist das Programm bei einer Ausnahme angehalten, bietet das Formular den Typ dieser Ausnahme
an. Unterklassen passen nicht von selbst: Nennen Sie sie, oder verwenden Sie ein Muster
wie `*IOException`.

Das Programm hält dann nur bei einer passenden Ausnahme an; die anderen gehen vorbei.
Eine Ausnahme, die nichts abfängt, hält immer an, und solange **Bei abgefangenen Ausnahmen
anhalten** an ist, hält jede Ausnahme wie zuvor an. Lässt sich die Bedingung nicht
auswerten, hält das Programm an, und die Statusleiste sagt, warum.

Ausnahme-Haltepunkte werden in **Debuggen: Ausnahme-Haltepunkte** aufgeführt, nach
den eigenen Filtern des Debuggers. Wählen Sie einen, um ihn zu bearbeiten, auszuschalten oder zu entfernen.
Sie werden pro Projekt gespeichert, mit den anderen Haltepunkten, und funktionieren mit jeder
Sprache, deren Debugger bei Ausnahmen anhält.

## Ausnahmekarte

Hält das Programm bei einer Ausnahme an, öffnet sich eine Karte unter der Zeile, die sie
geworfen hat, einmal pro Halt. Ihr Titel sagt, welche Art von Halt es ist:

- **Nicht abgefangene Ausnahme**, in Rot, für eine Ausnahme, die nichts abfängt;
- **Ausnahme (abgefangen)** für eine, die das Programm abfängt;
- **Ausnahme**, wenn der Debugger nicht sagt, welches von beiden. Der Java-Debugger sagt
  es.

Unter dem Titel stehen Typ und Meldung der Ausnahme. Wenn der Debugger
sie sendet, listet die Karte auch die Ausnahmen auf, die sie verursacht haben, jede in einer Zeile
**Verursacht durch**, sowie den Stacktrace. Der Python- und der JavaScript-Debugger
senden sie; der Java-Debugger sendet nur Typ und Meldung.

- **Kopieren** kopiert Typ, Meldung, Ursachen und Stacktrace; dasselbe
  tut **Debuggen: Ausnahme kopieren** (`debug.copyException`).
- **Bei abgefangenen Ausnahmen nicht anhalten** erscheint bei einer abgefangenen Ausnahme, solange
  **Bei abgefangenen Ausnahmen anhalten** an ist, und schaltet das aus, sodass das Programm
  nicht mehr bei Ausnahmen anhält, die es abfängt.

Die Karte nimmt nie den Fokus, daher bleibt das Tippen im Editor. Esc im Editor,
das ✕ der Karte oder ein Klick irgendwo anders schließt sie, ebenso Fortsetzen, ein Schritt,
die Wahl eines anderen Frames in der Aufrufliste oder das Ende der Sitzung. Sie folgt ihrer
Zeile beim Scrollen und schließt sich, wenn die Zeile den Bildschirm verlässt.

**Debuggen: Ausnahme anzeigen** (`debug.showException`, unter **Ausführen ▸ Debugger**, solange
das Programm angehalten ist) öffnet die Karte erneut. Wird ein anderer Frame gezeigt, geht sie
zuerst zum Frame zurück, der geworfen hat. Hat das Programm nicht bei einer
Ausnahme angehalten, sagt das die Statusleiste.
