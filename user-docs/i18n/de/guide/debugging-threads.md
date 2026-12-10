---
title: "Threads, Verlauf & Speicher"
description: "Debug-Verlauf, die Thread-Ansicht, Thread-Dumps, Parallele Stapel, Disassembly und Speicher, geladene Quellen und Code ohne Datei."
source: 575ac7a824dc
---

Teil von [Debuggen](/docs/debugging): Dort wird eine Sitzung gestartet, das Debug-Fenster beschrieben und jeder Debugger-Befehl aufgelistet.

Diese Ansichten zeigen eine Sitzung von anderen Seiten: ihre früheren Halte, alle Threads
auf einmal und den Code und Speicher unter dem Quelltext.

## Debug-Verlauf

Das Debug-Fenster behält jeden Halt einer Sitzung so, wie er angezeigt wurde: die Aufrufliste,
die Werte, die Sie sich unter Variablen angesehen haben, Ihre Überwachungen, die Inline-Werte und die
angehefteten Werte. Nachdem das Programm weitergelaufen ist, können Sie zu einem früheren
Halt zurückgehen und sie erneut lesen. Editora behält die Halte selbst und fragt den Debugger
nach nichts, daher funktioniert das mit dem Debugger jeder Sprache.

- **Zurück** und **Vorwärts**, die Schaltflächen ‹ und › in der Werkzeugleiste des Debug-Fensters
  (oder **Debuggen: Zurück (Verlauf)** und **Debuggen: Vorwärts (Verlauf)**), gehen zum Halt vor oder nach
  dem angezeigten.
- **Debuggen: Verlauf anzeigen…** (`debug.showHistory`) listet die Halte auf, jeden mit
  seiner Nummer, Uhrzeit, dem Grund des Halts und dem Ort. Wählen Sie einen aus, um zu ihm zurückzugehen.

![Die Liste des Debug-Verlaufs: Halt 7, Haltepunkt, main.checkout — shelf.go:46, dann die Halte 6 bis 1, jeder ein Haltepunkt in main.checkout bei shelf.go:42, mit der Uhrzeit jedes Halts](/screenshots/docs/debug-history-list.png "Debuggen: Verlauf anzeigen… listet die Halte der Sitzung auf, die neuesten zuerst.")

Ein früherer Halt wird schreibgeschützt angezeigt. Ein Banner über dem Debug-Fenster sagt, welcher
Halt es ist, wann und wo er angehalten hat und dass die Werte so sind, wie sie
damals waren; seine Schaltfläche **Zurück zum aktuellen Halt** kehrt zum Programm in seinem jetzigen Zustand zurück.
Die Aufrufliste und die Werte des Halts füllen das Debug-Fenster, Werte, die sich
seit dem vorherigen Halt geändert haben, werden wie üblich [hervorgehoben](/docs/debugging-values#inspecting-values), und der
Editor markiert die Zeile des Halts grau, mit ihren Inline- und angehefteten Werten. Das Überfahren
eines Namens mit der Maus wertet dort nichts aus. Vorwärts vom letzten Halt aus, ein Schritt, Fortsetzen oder
ein neuer Halt kehren ebenfalls zum aktuellen Halt zurück.

![shelf.go während einer Go-Debug-Sitzung, angezeigt bei Halt 4 von 7: Zeile 42, total += subtotal, ist grau markiert mit ihren Inline-Werten, total: 19.919 und subtotal: 4.8; das Debug-Fenster darunter hat das Banner Halt 4 um 22:33:59, Haltepunkt: main.checkout (shelf.go:42). Werte wie damals; das Programm ist weitergelaufen, mit einem Link Zurück zum aktuellen Halt, die Aufrufliste bei main.checkout, Variablen mit den seit Halt 3 geänderten Werten hervorgehoben und die Konsole mit Halt 1 aufgezeichnet bis Halt 6 aufgezeichnet](/screenshots/docs/debug-history.png "Ein früherer Halt, aus dem Debug-Verlauf zurückgelesen: Ein aufzeichnender Haltepunkt hat sechs Halte behalten, während das Programm weiterlief.")

Nur Werte, die abgerufen wurden, während der Halt aktuell war, werden behalten. Eine Zeile, die bei diesem
Halt niemand aufgeklappt hat, lautet *(bei diesem Halt nicht geöffnet)*, da ihre Kinder
nie abgefragt wurden und das Programm weitergelaufen ist.

**Werteverlauf anzeigen**, im Kontextmenü einer Zeile unter Variablen oder Überwachungen
(`debug.selectedValueHistory`), listet den Wert dieser Zeile bei jedem behaltenen Halt desselben Frames auf und markiert die,
die sich geändert haben. Wählen Sie einen aus, um zu diesem Halt zurückzugehen. Bei einem früheren Halt hat das Menü
außerdem Wert kopieren und Namen kopieren, da dort nichts geändert werden kann.

Die Halte werden nur im Speicher behalten, nie auf der Festplatte. Eine Sitzung behält standardmäßig 200
und vergisst darüber hinaus die ältesten; **Behaltene Halte** unter **Einstellungen →
Debuggen → Verlauf** setzt den Wert auf Aus, 50, 200, 1.000 oder 5.000. Eine neue Sitzung
beginnt einen leeren Verlauf, aber nachdem das Programm endet, können Sie die Halte der
letzten Sitzung noch lesen, bis Sie die nächste starten.
[Aufzeichnende Haltepunkte](/docs/debugging-breakpoints#recording-breakpoints) fügen dem Verlauf Halte hinzu,
ohne das Programm anzuhalten.

## Thread-Ansicht

Die Aufrufliste zeigt jeweils einen Thread, den in der Thread-Auswahlliste darüber gewählten
(**Debuggen: Thread wählen…**, `debug.chooseThread`, öffnet sie
über die Tastatur). Der Schalter **Threads** neben dieser Auswahlliste
(`debug.toggleThreadsView`) ersetzt die Frames und die Auswahlliste durch alle
Threads des Programms. **Debuggen: Threads**
(`debug.threads`, auch unter **Ausführen ▸ Debugger**) öffnet das Debug-Fenster darauf.
Schalten Sie den Schalter aus, um die Frames wieder zu sehen.

Jede Zeile nennt einen Thread und seinen Zustand: **Läuft** oder angehalten und warum:

- **An einem Haltepunkt angehalten**
- **Nach einem Schritt angehalten**
- **Bei einer Ausnahme angehalten**
- **Pausiert**
- **Am Start angehalten**
- **Beim Betreten einer Methode angehalten**
- **Bei einem Feldzugriff angehalten**

Der angezeigte Thread, dessen Frames und Variablen das Debug-Fenster zeigt, ist
fett und mit ▶ markiert. Die eigenen Verwaltungs-Threads der JVM werden weggelassen, außer einer
von ihnen ist angehalten.

Klicken Sie mit der rechten Maustaste auf einen Thread, um nur auf ihn zu wirken:

- **Thread anhalten** (`debug.pauseSelectedThread`), bei einem laufenden Thread, hält nur diesen Thread an; die anderen
  laufen weiter. Sein Halt wird angezeigt, wie jeder Halt.
- **Thread fortsetzen** (`debug.resumeSelectedThread`), bei einem angehaltenen Thread, setzt nur diesen Thread fort; die
  anderen bleiben angehalten. War es der angezeigte Thread, wird der nächste angehaltene
  Thread angezeigt.
- **Aufrufliste anzeigen** (`debug.showSelectedThreadFrames`), bei einem angehaltenen Thread, schaltet den Schalter aus und zeigt die
  Aufrufliste und die Variablen dieses Threads. Enter oder ein Doppelklick auf die Zeile bewirkt
  dasselbe.
- **Thread beenden** (`debug.terminateSelectedThread`) beendet nur diesen Thread, nach einer Frage, die ihn nennt,
  da es sich nicht rückgängig machen lässt; das Programm läuft ohne ihn weiter. Es ist nur bei einem Debugger vorhanden, der einen
  einzelnen Thread beenden kann, etwa CodeLLDB, netcoredbg oder der JavaScript-Debugger für einen Worker. GDB kann es nicht.

Die Liste folgt jedem Halt und jedem Fortsetzen, und Threads, die starten oder enden, während
das Programm läuft, aktualisieren sie.

Bei Python (debugpy) halten Thread anhalten und Thread fortsetzen das ganze
Programm an oder setzen es fort, nicht einen Thread.

## Thread-Dump

**Debuggen: Thread-Dump** (`debug.threadDump`, auch unter **Ausführen ▸ Debugger** und in den
Kontextmenüs der [Thread-Ansicht](#threads-view) und der Aufrufliste)
zeigt alle Threads des Programms mit ihrer Aufrufliste in einem eigenen Fenster,
wie es Get Thread Dump in IntelliJ IDEA tut. Die Threads stehen links
mit ihrem Zustand, der angezeigte Thread zuerst; die Aufrufliste des ausgewählten steht
rechts.

Es funktioniert auch bei einem laufenden Programm: Editora hält es kurz an, erstellt den
Dump und lässt es weiterlaufen, ohne den Editor dorthin zu bewegen, wo es war. So
sehen Sie, was ein Programm tut, das hängt. Bei einem pausierten Programm zeigt der Dump
den Halt.

- **Gleiche Stapel zusammenfassen**, standardmäßig an, fasst Threads, deren Stapel
  gleich sind, in einer Zeile zusammen, etwa *worker-0 und 19 weitere*, sodass zwanzig Pool-Worker,
  die an derselben Stelle warten, sich wie einer lesen.
- Das Feld **Threads und Frames filtern** findet einen Thread an seinem Namen oder am
  Text eines Frames.
- Enter oder ein Doppelklick auf einen Frame öffnet seinen Code in seiner Zeile, auch nachdem das
  Programm weitergelaufen ist: Der Dump ist eine Momentaufnahme.
- **Kopieren** (`debug.copyDump`) legt den Dump als Text in die Zwischenablage, so
  aufgebaut, wie `jstack` einen ausgibt; **Als Text öffnen** (`debug.openDumpAsText`) öffnet
  ihn in einem schreibgeschützten Tab; **Erneut erstellen** erstellt einen neuen.

Ein Thread, der lief, als der Dump erstellt wurde, hat keine Aufrufliste, und das
Fenster sagt das und schlägt Anhalten vor, dann Erneut erstellen. Das passiert bei Java, wenn
ein Haltepunkt nur seinen eigenen Thread anhält (siehe
[Threads in einem Java-Programm](/docs/java#threads-in-a-java-program)). Thread-Dump funktioniert
mit Java, Python, Go und jedem anderen Debugger, der Threads auflistet; die Goroutinen von Go
werden als Threads aufgelistet.

## Parallele Stapel

**Debuggen: Parallele Stapel** (`debug.parallelStacks`, neben Thread-Dump unter
**Ausführen ▸ Debugger** und in den Menüs der Thread-Ansicht und der Aufrufliste) zeichnet die
Aufrufliste jedes Threads als einen Baum, wie es das Fenster Parallel Stacks von Visual Studio
tut. Die äußersten Aufrufe stehen unten. Threads, die durch dieselben
Aufrufe gegangen sind, teilen sich einen Kasten, der nennt, wie viele Threads er enthält, und der Baum verzweigt sich
dort, wo sie verschiedene Wege gegangen sind, sodass zwanzig Worker, die an derselben Stelle warten, ein
Kasten mit zwanzig Threads sind. Ein Frame, dessen Threads in verschiedenen Zeilen derselben
Funktion stehen, sagt *mehrere Zeilen*.

Der angezeigte Thread ist den ganzen Weg nach oben hervorgehoben, durch jeden Kasten, den er durchläuft,
und seinen eigenen obersten Frame. Ein Klick auf einen Frame oder Enter darauf öffnet seine Zeile.
**Kopieren** (ebenfalls `debug.copyDump`) legt den Baum als eingerückten
Text in die Zwischenablage, und **Erneut erstellen** zeichnet ihn neu. Wie bei Thread-Dump wird ein laufendes Programm kurz angehalten
und läuft weiter, und Threads, die bei einem Halt liefen und keinen Stapel zum Zeichnen haben,
werden in einem Hinweis gezählt. Geprüft mit Python, Java und Go.

## Disassembly und Speicher

Bei C, C++, Rust und Go zeigt der dritte Bereich des Debug-Fensters den Maschinencode
und den Speicher des Programms sowie seine Konsole, wie VS Code, Visual
Studio und IntelliJ es tun. Drei Umschalter in der Kopfzeile des Bereichs wechseln zwischen
**Konsole** (`debug.showConsoleArea`), **Disassembly** und **Speicher**. **Debuggen: Disassembly anzeigen**
(`debug.showDisassembly`) und **Debuggen: Speicher anzeigen** (`debug.showMemory`), auch
unter **Ausführen ▸ Debugger**, öffnen das Debug-Fenster darauf. Beide Ansichten brauchen einen
Debugger, der sie anbietet: CodeLLDB, das Rust, C und C++ debuggt, GDB, das
C und C++ debuggt, und Delve, das Go debuggt, tun das. Bei einem anderen Debugger sagt die Ansicht, dass sie es nicht kann.

**Disassembly** zeigt die Maschinenanweisungen um den ausgewählten Frame,
etwa 120 davon, mit ihren Adressen. Die Anweisung, an der der Frame steht, ist
markiert und ausgewählt, und jede Folge von Anweisungen ist mit der Quellzeile
beschriftet, aus der sie stammt. Doppelklicken Sie auf eine Anweisung, um ihre Quellzeile zu öffnen. Die
Liste wird bei jedem Halt neu gefüllt und wenn Sie in der Aufrufliste einen anderen Frame
wählen.

![shelf.go angehalten in Zeile 39 eines Go-Programms, mit der geöffneten Disassembly-Ansicht des Debug-Fensters neben Variablen: Maschinenanweisungen wie CALL main.discountFor(SB) und MOVSD_XMM X0, 0x58(SP) mit ihren Adressen, Folgen beschriftet mit shelf.go:37, shelf.go:38 und shelf.go:39, und die Anweisung, an der der Frame steht, hervorgehoben](/screenshots/docs/debug-disassembly.png "Die Disassembly-Ansicht: die Anweisungen um die angehaltene Zeile, jede Folge mit ihrer Quellzeile beschriftet.")

Solange die Disassembly-Liste den Tastaturfokus hat, gehen **Überspringen** und **Hineinspringen**
jeweils eine Anweisung weiter statt einer Zeile, wie in der Disassembly-Ansicht von VS Code.
**Debuggen: Anweisung überspringen**
(`debug.stepOverInstruction`) und **Debuggen: In Anweisung springen**
(`debug.stepIntoInstruction`), unter **Ausführen ▸ Schrittweise Ausführung**, tun das von überall aus; In
Anweisung springen folgt einem Aufruf in die aufgerufene Funktion. Bei einem Debugger, der
nur zeilenweise schreitet, sagen sie das in der Statusleiste.

**Speicher** zeigt den Speicher des Programms als Zeilen zu 16 Bytes: die Adresse, die
Bytes hexadezimal und dieselben Bytes als Text. Die Ansicht liest jeweils 256 Bytes;
die Schaltflächen ◀ und ▶ (`debug.memoryPreviousPage`, `debug.memoryNextPage`) zeigen
die 256 Bytes davor oder danach. Tippen Sie eine Adresse
(`0x…`) oder einen Ausdruck, etwa den Namen einer Variablen, in ihr Feld und drücken Sie
Enter: Ein Ausdruck zeigt den Speicher, an dem sein Wert liegt. **Speicher anzeigen**
(`debug.viewSelectedMemory`), im Kontextmenü einer Variablen unter Variablen,
öffnet die Ansicht an dieser Variablen.
Speicher, der sich nicht lesen lässt, oder ein Ausdruck ohne Adresse wird in der
Ansicht gemeldet.

Um Speicher zu ändern, während das Programm pausiert ist, doppelklicken Sie auf eine Zeile der
Speicheransicht, drücken F2 oder wählen **Bytes bearbeiten…** in ihrem Kontextmenü, und
tippen die neuen Bytes ein, hexadezimal oder als "Text in Anführungszeichen". Nur die Bytes, die Sie
geändert haben, werden geschrieben, und die Speicheransicht und Variablen zeigen die neuen Werte.
Das funktioniert mit CodeLLDB, GDB und Delve.

Wenn der Debugger meldet, dass sich Speicher geändert hat, etwa nachdem Sie den Wert einer
Variablen gesetzt haben, liest die Speicheransicht ihre Seite neu, wenn die Änderung
darauf fällt.

### Datenhaltepunkte an einer Adresse

**Debuggen: Datenhaltepunkt an Adresse hinzufügen…** (`debug.addDataBreakpointAtAddress`),
auch im Kontextmenü einer Zeile der Speicheransicht, hält das Programm an, wenn Bytes an
einer Adresse geschrieben werden, wie New Data Breakpoint in Visual Studio. Es fragt nach
der Adresse (vom ersten Byte der ausgewählten Zeile oder als `0x…` eingetippt) und wie viele
Bytes überwacht werden sollen, zunächst 4. Die Liste Haltepunkte zeigt jeden davon: Enter öffnet die
Speicheransicht daran, und Alt+D entfernt ihn. Eine Adresse gehört zu einem Lauf des
Programms und verschiebt sich von Lauf zu Lauf, daher gelten diese für die Debug-Sitzung und werden
nicht gespeichert. Sie brauchen einen Debugger, der Speicher nach Adresse überwacht (DAPs
`supportsDataBreakpointBytes`), etwa CodeLLDB; der Debug-Adapter von GDB bietet
keine Datenhaltepunkte an, daher sagt der Befehl das dort.

### Anweisungshaltepunkte

Klicken Sie in der Disassembly-Ansicht auf den Rand vor der Adresse einer Anweisung,
drücken Sie F9 oder verwenden Sie das Kontextmenü der Zeile, um einen Haltepunkt auf genau diese
Maschinenanweisung zu setzen. Das Programm hält dort an, und die Disassembly-Ansicht öffnet sich
daran. **Haltepunkt bearbeiten…** auf der Zeile gibt ihm eine Bedingung und eine Trefferanzahl,
wie sie ein Zeilenhaltepunkt hat. Die Liste Haltepunkte zeigt auch die
Anweisungshaltepunkte der Sitzung: Enter öffnet die Disassembly-Ansicht an einem, und
Alt+D entfernt ihn. Eine Adresse gehört zu einem Lauf des Programms, daher gelten Anweisungshaltepunkte
für die Debug-Sitzung. Sie funktionieren mit CodeLLDB, GDB und Delve.

## Geladene Quellen und Module

Während eine Sitzung läuft, zeigen zwei Listen, was das Programm geladen hat. Beide stehen unter
**Ausführen ▸ Debugger** und in der Befehlspalette, wo sie ausgegraut sind, wenn keine Sitzung
läuft.

**Debuggen: Geladene Quellen…** (`debug.loadedSources`), wie Loaded
Scripts in VS Code, listet die Skripte und Quelldateien auf, die das Programm geladen hat: zuerst die Dateien Ihres
Projekts, dann andere Dateien, dann Code, den der Debugger nur im
Speicher hat, etwa die eigenen Module von Node.js (`<node_internals>/…`) und Code, der
über `eval` ausgeführt wird. Tippen Sie, um die Liste zu filtern. Enter auf einer Datei öffnet sie in ihrem Tab, wo
Haltepunkte wie überall funktionieren. Enter auf Code im Speicher öffnet ihn schreibgeschützt, mit
dem Text, den der Debugger liefert, wie [Code ohne Datei](#code-without-a-file)
beschreibt.

![Die Liste Debuggen: Geladene Quellen… über einer pausierten JavaScript-Sitzung: shelf.js mit der Markierung Projektordner zuerst, dann \<node_internals\>/_http_agent, _http_client, async_hooks, buffer und weitere, jede markiert mit schreibgeschützt, vom Debugger · Skipped by skipFiles](/screenshots/docs/debug-loaded-sources.png "Geladene Quellen in einer Node.js-Sitzung: zuerst die Datei des Projekts, dann die eigenen Module von Node.js.")

**Debuggen: Module…** (`debug.modules`), wie das Fenster Modules von Visual Studio,
listet die Bibliotheken, Assemblys oder Module auf, die das Programm geladen hat, Ihren Code
zuerst. Jede Zeile zeigt, was der Debugger darüber sagt: ob seine Symbole
geladen sind, seine Version, ob es Ihr Code oder optimiert ist, seinen Adressbereich
und seinen Pfad. Enter oder Alt+C kopiert den Pfad des Moduls.

![Die Liste Debuggen: Module… über einer C#-Sitzung, pausiert in Checkout.cs: Shelf.dll zuerst mit Symbols loaded. und seinem Pfad im Ordner bin/Debug/net10.0 des Projekts, dann System.Collections.dll, System.Console.dll, System.Linq.dll, System.Private.CoreLib.dll, System.Runtime.dll und System.Runtime.InteropServices.dll, jede mit Symbols not found. und ihrem Pfad in der gemeinsamen .NET-Laufzeit](/screenshots/docs/debug-modules.png "Module in einer C#-Sitzung: zuerst die eigene Assembly des Programms mit geladenen Symbolen, dann die .NET-Assemblys, die es verwendet.")

Welche Liste ein Debugger füllt:

| Debugger | Geladene Quellen | Module |
| --- | --- | --- |
| JavaScript und TypeScript (vscode-js-debug) | ja | nein |
| Rust, C und C++ (CodeLLDB) | nein | ja, mit Symbolstatus |
| C# (netcoredbg) | nein | ja |
| Python (debugpy) | nein | die Module, deren Code unter dem Debugger gelaufen ist, etwa Ihr Skript als `__main__`; nicht jeder Import |
| Java, Go | nein | nein |

Wenn der Debugger eine Liste nicht füllt, wie die von Java und Go keine von beiden füllen, sagt der
Befehl das in der Statusleiste. Die Listen folgen dem Programm, während es
läuft: Eine Quelle oder ein Modul, das es entlädt, fällt heraus.

## Code ohne Datei

Wenn ein JavaScript- oder TypeScript-Programm in Code anhält oder in Code hineinspringt, den der
Debugger nur im Speicher hält, etwa Code, der über `eval` ausgeführt wird, öffnet sich dieser Code in einem schreibgeschützten Tab, benannt so, wie der Debugger ihn nennt
(etwa `<eval>/VM46947589`), mit markierter aktueller Zeile, wie VS Code ihn
zeigt. Der Tab öffnet sich einmal pro
Sitzung; ein späterer Halt im selben Code holt ihn nach vorn. Die Aufrufliste
zeigt solche Frames wie jeden anderen, und ein Klick auf einen öffnet seinen Code.

![Ein schreibgeschützter Tab namens \<eval\>/VM46947589 mit den fünf Zeilen einer Funktion report, Zeile 3 debugger; als aktuelle Zeile markiert, und das Debug-Fenster mit der Aufrufliste global.report:3, VM46947589 über \<anonymous\>:26, shelf.js](/screenshots/docs/debug-eval-source.png "Über eval ausgeführter Code, schreibgeschützt dort gezeigt, wo er angehalten hat.")

In diesem Tab lassen sich Haltepunkte setzen. Sie gelten nur für diese Debug-Sitzung:
Sie werden nicht gespeichert und verschwinden, wenn die Sitzung endet, da der Code nur
in diesem Lauf des Programms existiert.

Eine Pause, während das Programm in Node.js' eigenem Code wartet, etwa in einem Timer,
zeigt dennoch Ihre eigene Zeile, nicht die Interna von Node.js. Der Debugger von Python
lässt über `exec` ausgeführten Code standardmäßig aus der Aufrufliste weg, daher ist
das in der Praxis für JavaScript und TypeScript. Ein früherer Halt in solchem Code, angesehen im
[Debug-Verlauf](#debug-history), sagt weiterhin, dass es keinen Quelltext gibt.
