---
title: Debuggen
description: "Debuggen über das Debug Adapter Protocol starten: das Debug-Fenster, seine Tasten und seine Konsole sowie jeder Debugger-Befehl und jedes Debugger-Menü."
source: 74f8dddb1091
---

Editora debuggt [**Java**](/docs/java#debugging), [**Python**](/docs/python#debugging),
[**JavaScript und TypeScript**](/docs/javascript-typescript#debugging) (Node.js und Browser),
[**Groovy**](/docs/groovy#debugging), [**Kotlin**](/docs/kotlin#debugging),
[**Clojure**](/docs/clojure#debugging), [**Scala**](/docs/scala#debugging), [**Go**](/docs/go#debugging),
[**Rust**](/docs/rust#debugging), [**C und C++**](/docs/c-cpp#debugging),
[**C#**](/docs/csharp#debugging), [**Ruby**](/docs/ruby#debugging),
[**PHP**](/docs/php#debugging), [**Bash**](/docs/shell#debugging),
[**Elixir**](/docs/elixir#debugging), [**PowerShell**](/docs/powershell#debugging),
[**Dart und Flutter**](/docs/dart#debugging) und [**Lua**](/docs/lua#debugging) über das Debug Adapter Protocol, mit einem Debug-Werkzeugfenster im Stil von IntelliJ (`M-g d` in Emacs,
Ctrl+Shift+Y in CUA und Sublime Text, Ctrl+Shift+D in VS Code, Alt+5 in
IntelliJ IDEA; unter macOS ⌘ statt Ctrl und ⌘5 in IntelliJ IDEA). Debuggen
ist **standardmäßig an**, und der Debugger einer Sprache startet, sobald sein Adapter
gefunden ist ([Adapter installieren](/docs/debugging-adapters#installing-adapters)); der Schalter ist **Debuggen
(DAP) aktivieren** unter **Einstellungen → Debuggen**. Die Konfigurationen der
`.vscode/launch.json` eines Projekts starten so, wie VS Code sie startet
([launch.json-Konfigurationen](/docs/debugging-sessions#launchjson-configurations)), und jeder andere
Debugger, der das Protokoll spricht, lässt sich hinzufügen
([Eigene Debug-Adapter](/docs/debugging-adapters#debug-adapters-of-your-own)). Mehrere Programme
lassen sich gleichzeitig debuggen, jedes in einer eigenen Sitzung
([Mehrere Sitzungen](/docs/debugging-sessions#several-sessions)), und ein [Verbund](/docs/debugging-sessions#compounds) startet
mehrere zusammen. Skripte anderer Shells als Bash, etwa zsh oder fish,
lassen sich nicht debuggen; [Mit Ablaufverfolgung ausführen](/docs/run-debug#run-with-trace) zeigt jede Zeile eines
Skripts, während sie läuft.

Diese Seite startet eine Sitzung und behandelt das Debug-Fenster und jeden Debugger-Befehl;
Sitzungen, Haltepunkte, Werte, Threads und Adapter haben jeweils eine eigene
Seite ([Mehr zum Debuggen](#more-on-debugging)). Die eigene Einrichtung jeder Sprache,
das Debuggen von Tests und ihre Eigenheiten stehen auf ihrer Seite unter **Sprachen** in der Seitenleiste.

## Debuggen starten

1. **Setzen Sie einen Haltepunkt** auf die Zeile, an der das Programm anhalten soll: Klicken Sie in den
   Streifen links neben den Zeilennummern, oder verwenden Sie **Debuggen: Haltepunkt umschalten**
   (`debug.toggleBreakpoint`) auf der Zeile des Cursors. Die Taste ist F9 in den Tastenbelegungen VS
   Code, CUA und Sublime Text, Ctrl+F8 (⌘F8 unter macOS) in der Tastenbelegung IntelliJ
   IDEA und `C-c C-b` in Emacs. Ein Punkt markiert die Zeile.
2. **Starten Sie das Programm** im Debugger mit **Debuggen: Starten / Fortsetzen**
   (`debug.start`): F5 in den Tastenbelegungen VS Code, CUA und Sublime Text, Shift+F9
   (⌃D unter macOS) in der Tastenbelegung IntelliJ IDEA und `C-c C-d d` in Emacs. Es
   debuggt die aktuelle Datei, wie es **Datei debuggen** im Rechtsklickmenü des Editors
   tut. In einem Maven- oder Gradle-Projekt wählt **Debuggen: Hauptklasse debuggen…**
   (`debug.mainClass`) stattdessen eine Hauptklasse.
3. Erreicht das Programm den Haltepunkt, hält es dort an: Die Zeile wird markiert,
   und das [Debug-Fenster](#the-debug-window) öffnet sich mit der Aufrufliste, den
   Variablen und der Konsole. Gehen Sie mit Überspringen, Hineinspringen
   und Heraustreten durch den Code, laufen Sie mit Starten / Fortsetzen bis zum nächsten Haltepunkt, und beenden Sie
   die Sitzung mit Stoppen. Die Tasten stehen unter
   [Befehle und Menüs](#commands-and-menus).

Was Starten / Fortsetzen für eine Datei ausführt, etwa einen Test, den Server einer Web-App oder ein
Skript, steht auf der Seite der jeweiligen Sprache unter **Sprachen**. Um eine Sitzung
auf andere Weise zu starten, aus einer launch.json-Konfiguration, einer gespeicherten Ausführungskonfiguration oder einem
bereits laufenden Programm, siehe [Eine Sitzung starten](/docs/debugging-sessions).

Lässt sich eine Datei nicht debuggen, sagt die Statusleiste, warum und was zu tun ist: Das Debuggen von Python
oder JavaScript ist ausgeschaltet, debugpy wurde für den Python-Interpreter
nicht gefunden, oder vscode-js-debug bzw. Node.js wurde nicht gefunden.

## Das Debug-Fenster

![Ein Java-Programm, angehalten an einem Haltepunkt in Shelf.java, mit dem Debug-Werkzeugfenster darunter: die Aufrufliste, ein Variablenbaum mit aufgeklappter Liste items und die Konsole](/screenshots/features/debugging.png "An einem Haltepunkt angehalten: Aufrufliste, Variablen und Konsole im Debug-Fenster.")

Das Debug-Fenster hat eine Ansicht der Threads und der Aufrufliste, einen bei Bedarf geladenen Variablenbaum mit
**Wert setzen**, **Überwachungen**, einem [Auswertungsfeld](/docs/debugging-values#evaluating-expressions) und einer
Konsole. Während das Programm angehalten ist, erscheinen **Inline-Werte**
hinter jeder Zeile, und wenn Sie mit der Maus auf eine Variable zeigen, sehen Sie ihren Wert.
Zeigen Sie auf ein Attribut, sehen Sie den ganzen Ausdruck: Das `x` von `p.x` zeigt
`p.x`, keine Variable namens `x`. Das Zeigen endet an einem Aufruf oder einem Index, daher
führt es nie Code aus.

In Variablen und Überwachungen sind Name, Wert und Typ jeder Zeile eingefärbt wie
Code im aktuellen Editor-Design: Zeichenketten, Zahlen, Konstanten wie `true`,
`null` und `None` sowie Typnamen, auch jedes Element eines Listen- oder Dict-Werts.
Eine Überwachung, die sich nicht auswerten lässt, zeigt stattdessen die Meldung des Debuggers in roter
Kursivschrift.

Ist das Fenster breit genug, stehen Aufrufliste, Variablen und Konsole
nebeneinander; ist es schmal, stehen sie untereinander. Eine tiefe Aufrufliste zeigt zuerst ihre obersten 50
Frames und weitere, wenn Sie danach fragen ([Die Aufrufliste](/docs/debugging-values#the-call-stack)). Die
Konsole bricht lange Zeilen um.
Sie wird bei jedem Start geleert und bleibt nach dem Ende der Sitzung erhalten, und ihr
Rechtsklickmenü hat **Konsole leeren**. Die Suchtaste Ihrer Tastenbelegung in der Konsole
oder **Debuggen: In der Konsole suchen** (`debug.findInConsole`) von überall öffnet eine
Suchleiste darüber, die schon beim Tippen sucht: Enter springt zum nächsten Treffer,
Shift+Enter zum vorigen, und den Befehl erneut auszuführen springt ebenfalls zum
nächsten Treffer. Sie behält die letzten 200.000 Zeichen;
wurde ältere Ausgabe verworfen, sagt das die Zustandszeile des Debug-Fensters.

Ein Ladekreis neben dem Status des Debug-Fensters dreht sich, solange der Build vor dem Start,
der Start der Sitzung oder das Programm läuft, und steht still, solange das Programm
angehalten ist (an einem Haltepunkt, nach einem Schritt oder durch Pausieren). Pausieren wirkt nur auf ein laufendes
Programm, daher ist es ausgegraut, solange das Programm angehalten ist, startet oder
gebaut wird. In Java hält Pausieren jeden Thread des Programms an, und Fortsetzen setzt
sie alle fort (siehe [Threads in einem Java-Programm](/docs/java#threads-in-a-java-program)).
**Neu starten** ist für einen Debugger deaktiviert, der an einen Test- oder Build-Lauf angehängt ist (sein
Tooltip sagt, warum); eine mit *Debuggen → Anhängen* gestartete Sitzung lässt sich weiterhin
neu starten.

### Unter welcher Laufzeit eine Sitzung läuft

Neben diesem Status nennt das Debug-Fenster die Laufzeit, unter der das debuggte Programm
läuft, wie es das [Ausführungsfenster tut](/docs/run-debug#which-runtime-a-program-runs-under): das
JDK eines Java-Starts, das Python, mit dem debugpy das Skript ausführt, oder das
Node.js eines JavaScript-Starts. Der Name verschwindet, wenn die Sitzung endet. Eine
mit *Debuggen → Anhängen* gestartete Sitzung zeigt keinen, weil das Programm
bereits lief.

### Tasten im Debug-Fenster

Eine Sitzung zu starten oder an einem Haltepunkt anzuhalten, verschiebt den Tastaturfokus nie
ins Debug-Fenster: Der Fokus bleibt im Editor, mit dem Cursor auf der
angehaltenen Zeile. Ein Halt öffnet das Debug-Fenster wieder, wenn Sie es geschlossen haben.

Wenn Sie ins Debug-Fenster klicken, steuern einzelne Tasten die Sitzung, wie in
gdb:

| Taste | Aktion |
| --- | --- |
| `c` | Starten oder fortsetzen |
| `p` | Pausieren |
| `n` | Überspringen |
| `s` | Hineinspringen |
| `f` | Heraustreten (finish) |
| `u` | Bis zum Cursor ausführen |
| `b` | [Schritt zurück](/docs/debugging-values#stepping-backward) |
| Shift+C | [Rückwärts fortsetzen](/docs/debugging-values#stepping-backward) |
| Shift+K | Stoppen |
| Shift+R | Neu starten |

Stoppen und Neu starten brauchen Shift, damit ein versehentlich in einer Liste getipptes `k` oder `r` dem Programm
nichts tut. Die Tasten gelten nicht, während Sie im Auswertungsfeld oder im
Eingabefeld der Konsole tippen.
Ein Schritt lässt den Fokus im Debug-Fenster, sodass Sie wieder und wieder einen Schritt gehen können.
Der Tooltip einer Schaltfläche der Werkzeugleiste zeigt sowohl ihre Taste in Ihrer Tastenbelegung als auch ihre Taste im
Debug-Fenster, zum Beispiel „Überspringen (F10 · in diesem Fenster: N)“.

### Programmeingabe in der Debug-Konsole

Ein debuggtes **Java**-, **Python**-, **JavaScript**- oder **Rust**-Programm kann seine
Standardeingabe aus der Debug-Konsole lesen, sodass ein Python-Programm, das `input()` aufruft, auf
eine dort getippte Zeile wartet.
Das Feld tut eines von zwei Dingen, und sein Platzhaltertext sagt, welches:

- Während das Programm **läuft**, sendet Enter die Zeile an das Programm (auch eine leere
  Zeile zählt).
- Während es **angehalten** ist, wertet Enter einen Ausdruck aus.

Das Feld versteht die Bearbeitungstasten Ihrer Tastenbelegung, wie es die
[Auswertungsfelder](/docs/debugging-values#typing-an-expression) tun.

Beenden Sie die Eingabe mit `Ctrl+D` im Feld, über das Rechtsklickmenü der Konsole oder mit
*Debuggen: Programmeingabe beenden (EOF)* (`debug.endProgramInput`).

In diesem Modus startet Editora das Programm selbst, statt es dem
Debugger zu überlassen, und beendet es bei Stoppen, Neu starten, einem neuen Start, einem fehlgeschlagenen Start oder
beim Schließen des Fensters. Die Sitzung endet, wenn das Programm sich beendet, nach seiner letzten
Ausgabe, und die Konsole meldet den Exit-Code. Die Ausgabe eines Python-Programms ist
ungepuffert, sodass eine Eingabeaufforderung erscheint, bevor das Programm wartet. Zeilen, die fast gleichzeitig nach stdout
und stderr geschrieben werden, können in beliebiger Reihenfolge erscheinen.

Das ist **standardmäßig an**. Der Schalter **Das debuggte Programm in der Debug-Konsole
ausführen (Programmeingabe)** steht auf der Karte **Debuggte Programme** von
**Einstellungen → Debuggen** (oder verwenden Sie
*Debuggen: Programmeingabe in der Debug-Konsole umschalten*,
`debug.toggleProgramConsole`) und gilt ab dem nächsten Start. Er betrifft
ein gestartetes Java- oder Rust-Programm sowie ein Python- oder JavaScript-Programm,
das auf diesem Computer gestartet wird; eine Python- oder JavaScript-Datei auf einem entfernten Host, in WSL oder in einem
Container ist nicht betroffen, ebenso wenig angehängte Sitzungen.

**Programm stattdessen in einem Terminal-Tab ausführen**, direkt darunter, führt dieses Programm
in einem Tab des Werkzeugfensters [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
statt in der Debug-Konsole aus. Verwenden Sie es für ein Programm, das auf den
Bildschirm zeichnet, einzelne Tasten liest oder nach einem Passwort fragt. Seine Ausgabe und Eingabe sind
dann in diesem Tab, der *Debug: \<file\>* heißt und erhalten bleibt, wenn das Programm
endet. Die erste Zeile der Debug-Konsole nennt den Tab. Das Ende des Programms beendet weiterhin
die Sitzung, und Stoppen beendet das Programm. Es ist standardmäßig aus und braucht den
eingeschalteten Schalter für die Programmkonsole.

Ist der Schalter aus, startet der Debugger ein Java-Programm selbst. Ein Programm, das
viel ausgibt, bekommt seine Ausgabe dann erst lange nach dem Schreiben in die Konsole; die
Sitzung endet, und die Exit-Zeile erscheint, sobald der letzte Rest angekommen ist. Bis
dahin lautet der Zustand des Debug-Fensters *Programm beendet, Ausgabe kommt noch an*. Die
Konsole meldet unter Linux und macOS weiterhin den Exit-Code des Programms, wenn das
Programm auf diesem Rechner läuft. Unter Windows sowie auf einem entfernten Host, in WSL oder in einem Container
sagt sie stattdessen „Das Programm wurde beendet.“. Die Ausgabe eines JavaScript-Programms, auch
`process.stdout.write`, erreicht weiterhin die Konsole, aber das Programm kann keine
Eingabe lesen.

### Werte und Gruppen in der Debug-Konsole

Ein Objekt in der Debug-Konsole lässt sich an Ort und Stelle aufklappen, wie im Variablenbaum.
Eine Zeile, die mit ▸ beginnt, hat Felder: Klicken Sie darauf, oder setzen Sie den Cursor darauf
und drücken Sie Enter, um sie eingerückt darunter anzuzeigen. Ein Feld mit eigenen Feldern
klappt genauso auf, und ein zweiter Klick schließt den Wert. Das funktioniert für:

- Einen Ausdruck, den Sie in der Konsole auswerten, während das Programm angehalten ist, mit
  jedem Debugger. Hat der Debugger den Wert nicht mehr, nachdem das Programm
  weitergelaufen ist (java-debug vergisst sie), sagt das Aufklappen das.
- Ein Objekt, das ein JavaScript-Programm protokolliert (`console.log("user", user)`), wenn der
  JavaScript-Debugger den Aufruf selbst meldet: in einem Browser und wenn Sie
  sich an Node.js anhängen.

Meldet der JavaScript-Debugger ein `console.log`, zeigt er außerdem:

- **Gruppen.** Die Zeilen von `console.group()` sind unter ihrer Beschriftung eingerückt,
  die Sie zum Zu- und Aufklappen anklicken können, sobald die Gruppe beendet ist.
  Eine Gruppe von `console.groupCollapsed()` klappt sich von selbst zu, wenn sie endet.
- **Quelle.** Die Datei und Zeile, die die Zeile ausgegeben hat, hinter ihrem Text
  (`app.js:12`). Klicken Sie darauf, um diese Zeile zu öffnen.

Ein Node.js-Programm, das Editora startet, zeigt seine eigene Ausgabe als Text, daher
erscheinen protokollierte Objekte dort ebenfalls als einfacher Text. Um sie an Ort und Stelle aufzuklappen, starten Sie das
Programm mit `--inspect` und verwenden Sie [An Prozess anhängen](/docs/debugging-sessions#attach-to-process).
Ausdrücke, die Sie auswerten, während das Programm angehalten ist, klappen in beiden Fällen an Ort und Stelle auf.

## Befehle und Menüs

Jede Debugger-Aktion ist ein Befehl, daher steht sie in der Befehlspalette und kann unter
Einstellungen → Tastenbelegungen eine Taste bekommen.

Lässt sich eine Datei nicht debuggen, weil ihr Debugger nicht installiert ist, und
kann Editora ihn installieren, zeigt die Datei ein Banner mit einer Schaltfläche **Installieren**.
**Debuggen: Debug-Adapter-Protokoll anzeigen** (`debug.showAdapterLog`) öffnet, was der
Debugger der letzten Sitzung in seine Fehlerausgabe geschrieben hat; endet eine Sitzung,
weil sich ihr Debugger beendet hat, nennt die Meldung den Debugger und fügt seine letzten
Zeilen an.

Das Menü **Ausführen** graut aus, was das Fenster nicht verwenden kann, und sagt, warum, wenn Sie
auf die Zeile zeigen:

- Eine Zeile, die nur für einige Sprachen gilt, nennt sie: **Hauptklasse debuggen (Java)…**,
  **An entferntes Delve anhängen (Go)…**, **Auf Xdebug warten (PHP)**, **Im Browser
  debuggen (JavaScript)…**, **Methoden-Haltepunkt umschalten (Java)**. Sie ist ausgegraut,
  solange eine Datei einer anderen Sprache oder eine Sitzung eines anderen Debuggers im
  Vordergrund ist. Ohne debugbare Datei und ohne Sitzung bleiben die Startzeilen aktiv.
- Die Haltepunkt-Zeilen sind in einer Datei ausgegraut, in der der Debugger nicht anhalten kann.
- Während eine Sitzung läuft, sind die Zeilen ausgegraut, die ihr Debugger nicht anbietet: Gezielt
  hineinspringen, die Anweisungsschritte, Frame neu starten, Disassembly, Speicher, Geladene
  Quellen, Module und Logpoints, je nach Debugger.

| Aktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Starten / fortsetzen | `debug.start` | `C-c C-d d` | CUA, Sublime Text, VS Code: F5; IntelliJ: Shift+F9 |
| Fortsetzen | `debug.continue` | `C-c C-d c` | IntelliJ: F9 |
| Pausieren | `debug.pause` | `C-c C-d p` | CUA, VS Code: F6 |
| Stoppen | `debug.stop` | `C-c C-d k` | CUA, Sublime Text, VS Code: Shift+F5; IntelliJ: Ctrl+F2 |
| Jede Sitzung stoppen ([Mehrere Sitzungen](/docs/debugging-sessions#several-sessions)) | `debug.stopAll` | (Befehlspalette) | — |
| Neu starten | `debug.restart` | `C-c C-d r` | CUA, Sublime Text, VS Code: Ctrl+Shift+F5; IntelliJ: Ctrl+F5 |
| Überspringen | `debug.stepOver` | `C-c C-d n` | CUA, Sublime Text, VS Code: F10; IntelliJ: F8 |
| Hineinspringen | `debug.stepInto` | `C-c C-d i` | VS Code: F11; CUA, Sublime Text: F11 im angehaltenen Zustand (sonst Vollbild); IntelliJ: F7 |
| Heraustreten | `debug.stepOut` | `C-c C-d o` | CUA, Sublime Text, VS Code: Shift+F11; IntelliJ: Shift+F8 |
| Eine Maschinenanweisung überspringen / hineinspringen ([Disassembly](/docs/debugging-threads#disassembly-and-memory)) | `debug.stepOverInstruction`, `debug.stepIntoInstruction` | (Befehlspalette) | — |
| Bis zum Cursor ausführen | `debug.runToCursor` | `C-c C-d u` | IntelliJ: Alt+F9 |
| Bis zum Cursor ausführen, an jedem Haltepunkt vorbei | `debug.forceRunToCursor` | `C-c C-d S-u` | IntelliJ: Ctrl+Alt+F9 |
| Zu Zeile springen | `debug.jumpToLine` | `C-c C-d j` | — |
| Hineinspringen den Code eines Frames überspringen lassen ([Nicht hineinspringen](/docs/debugging-values#dont-step-into)) | `debug.dontStepIntoFrame` | (Befehlspalette) | — |
| [Schritt zurück oder rückwärts fortsetzen](/docs/debugging-values#stepping-backward) | `debug.stepBack`, `debug.reverseContinue` | (Befehlspalette) | — |
| GDB das Programm aufzeichnen lassen ([Ausführung aufzeichnen](/docs/debugging-values#stepping-backward)) | `debug.toggleRecording` | (Befehlspalette) | — |
| Haltepunkt umschalten | `debug.toggleBreakpoint` | `C-c C-b` | CUA, Sublime Text, VS Code: F9; IntelliJ: Ctrl+F8 |
| Temporären Haltepunkt umschalten | `debug.toggleTemporaryBreakpoint` | `C-c C-d 1` | IntelliJ: Ctrl+Alt+Shift+F8 |
| [Aufzeichnenden Haltepunkt](/docs/debugging-breakpoints#recording-breakpoints) umschalten | `debug.toggleRecordingBreakpoint` | (Befehlspalette) | — |
| Methoden-Haltepunkt umschalten (Java) | `debug.toggleMethodBreakpoint` | `C-c C-d S-m` | — |
| Feld-Überwachungspunkt umschalten (Java) | `debug.toggleFieldWatchpoint` | `C-c C-d S-w` | — |
| [Lambda-Haltepunkt](/docs/debugging-breakpoints#lambda-breakpoints) umschalten (Java, JavaScript, TypeScript) | `debug.toggleLambdaBreakpoint` | `C-c C-d S-l` | CUA, Sublime Text, VS Code: Shift+F9 |
| [Inline-Haltepunkt](/docs/debugging-breakpoints#inline-breakpoints) umschalten (JavaScript, TypeScript, Java) | `debug.toggleInlineBreakpoint` | (Befehlspalette) | — |
| Haltepunkt bearbeiten | `debug.editBreakpoint` | `C-c C-d e` | — |
| Einen [Logpoint](/docs/debugging-breakpoints#logpoints) hinzufügen | `debug.addLogpoint` | `C-c C-d g` | — |
| Einen [ausgelösten Haltepunkt](/docs/debugging-breakpoints#triggered-breakpoints) hinzufügen, der auf einen anderen wartet | `debug.addTriggeredBreakpoint` | (Befehlspalette) | — |
| Den Haltepunkt der Cursorzeile in eine [Gruppe](/docs/debugging-breakpoints#breakpoint-groups) legen | `debug.moveBreakpointToGroup` | (Befehlspalette) | — |
| Die Haltepunkte einer Gruppe ein- oder ausschalten | `debug.toggleBreakpointGroup` | (Befehlspalette) | — |
| [Haltepunkte exportieren oder importieren](/docs/debugging-breakpoints#exporting-and-importing-breakpoints) | `debug.exportBreakpoints`, `debug.importBreakpoints` | (Befehlspalette) | — |
| Ausnahme-Haltepunkte wählen | `debug.toggleExceptionBreakpoints` | (Befehlspalette) | — |
| Einem Ausnahmefilter eine [Bedingung geben, die der Debugger prüft](/docs/debugging-breakpoints#exception-filter-conditions) | `debug.exceptionFilterCondition` | (Befehlspalette) | — |
| Bei einer Ausnahme [eines von Ihnen genannten Typs](/docs/debugging-breakpoints#exception-breakpoints-by-type) anhalten | `debug.addExceptionBreakpoint` | (Befehlspalette) | — |
| Die [Ausnahmekarte](/docs/debugging-breakpoints#exception-card) erneut zeigen | `debug.showException` | (Befehlspalette) | — |
| Die aktuelle Datei für sich debuggen, wie **Datei debuggen** es tut | `debug.debugFile` | (Befehlspalette) | — |
| Eine Hauptklasse des Projekts debuggen | `debug.mainClass` | (Befehlspalette) | — |
| Die Hauptklasse debuggen, in der der Cursor steht | `debug.mainClassAtCaret` | (Befehlspalette) | — |
| Eine gespeicherte Ausführungskonfiguration debuggen | `debug.config` | (Befehlspalette) | — |
| Eine [launch.json-Konfiguration](/docs/debugging-sessions#launchjson-configurations) starten | `debug.startConfiguration` | (Befehlspalette) | — |
| Einen [Verbund](/docs/debugging-sessions#compounds) starten | `debug.startCompound` | (Befehlspalette) | — |
| Die Verbünde des Projekts anlegen oder ändern | `debug.editCompounds` | (Befehlspalette) | — |
| [`debug-adapters.json`](/docs/debugging-adapters#debug-adapters-of-your-own) öffnen | `debug.editCustomAdapters` | (Befehlspalette) | — |
| Über das Build-Tool debuggen | `debug.viaBuild` | (Befehlspalette) | — |
| An eine laufende JVM oder ein laufendes Node.js anhängen | `debug.attach` | `C-c C-d a` | — |
| An ein Programm auf diesem Rechner anhängen ([An Prozess anhängen](/docs/debugging-sessions#attach-to-process)) | `debug.attachToProcess` | (Befehlspalette) | — |
| An ein Programm unter gdbserver auf einem anderen Rechner anhängen ([An entferntes Programm anhängen](/docs/debugging-sessions#attach-to-a-remote-program)) | `debug.attachRemote` | (Befehlspalette) | — |
| An ein Go-Programm unter einem Headless-Delve anhängen ([An entferntes Delve anhängen](/docs/debugging-sessions#attach-to-a-remote-go-program)) | `debug.attachRemoteGo` | (Befehlspalette) | — |
| Erneut an die letzte Adresse anhängen | `debug.reattach` | `C-c C-d S-a` | — |
| Einen [Core-Dump](/docs/debugging-sessions#opening-a-core-dump) öffnen | `debug.openCoreDump` | (Befehlspalette) | — |
| [Auf Xdebug warten](/docs/php#debugging) | `debug.listenXdebug` | (Befehlspalette) | — |
| Das [Auswertungsfenster](/docs/debugging-values#the-evaluate-window) öffnen | `debug.evaluate` | `C-c C-d x` | IntelliJ: Alt+F8 |
| Zum [Auswertungsfeld](/docs/debugging-values#the-evaluate-field-in-variables) in Variablen gehen | `debug.focusEvaluate` | (Befehlspalette) | — |
| Einen Wert an die Zeile des Cursors anheften ([angeheftete Werte](/docs/debugging-values#pinned-values)) | `debug.pinValue` | (Befehlspalette) | — |
| Die angehefteten Werte der Cursorzeile lösen | `debug.unpinLine` | (Befehlspalette) | — |
| Zahlen hexadezimal anzeigen | `debug.toggleHex` | (Befehlspalette) | — |
| Eine Zahl in einer anderen Basis anzeigen ([Wert anzeigen als](/docs/debugging-values#show-value-as)) | `debug.showSelectedAsHex`, `debug.showSelectedAsDecimal`, `debug.showSelectedAsBinary`, `debug.showSelectedAsOctal`, `debug.showSelectedAsCharacter`, `debug.showSelectedAsDefault` | (Befehlspalette) | — |
| Werte ohne Ihre [Typ-Renderer](/docs/debugging-values#type-renderers) anzeigen | `debug.muteRenderers` | (Befehlspalette) | — |
| Jeden Thread anzeigen ([Threads-Ansicht](/docs/debugging-threads#threads-view)) | `debug.threads` | (Befehlspalette) | — |
| Die Goroutinen der Go-Laufzeit ausblenden oder auflisten oder sie filtern ([Goroutinen](/docs/go#goroutines)) | `debug.toggleRuntimeGoroutines`, `debug.filterGoroutines` | (Befehlspalette) | — |
| Einen [Thread-Dump](/docs/debugging-threads#thread-dump) erstellen | `debug.threadDump` | (Befehlspalette) | — |
| Den Stapel jedes Threads als einen Baum zeichnen ([Parallele Stapel](/docs/debugging-threads#parallel-stacks)) | `debug.parallelStacks` | (Befehlspalette) | — |
| Durch frühere Halte zurück- oder vorwärtsgehen ([Debug-Verlauf](/docs/debugging-threads#debug-history)) | `debug.historyBack`, `debug.historyForward` | (Befehlspalette) | — |
| Die Halte der Sitzung auflisten | `debug.showHistory` | (Befehlspalette) | — |
| Die [Disassembly- oder Speicheransicht](/docs/debugging-threads#disassembly-and-memory) zeigen | `debug.showDisassembly`, `debug.showMemory` | (Befehlspalette) | — |
| Die [geladenen Quellen oder Module](/docs/debugging-threads#loaded-sources-and-modules) des Programms auflisten | `debug.loadedSources`, `debug.modules` | (Befehlspalette) | — |
| Den Debugger einer Sprache ein- oder ausschalten, außer dem von Java und Firefox | `debug.toggleAdapter` | (Befehlspalette) | — |
| Den Pfad eines Adapters festlegen | `debug.setAdapterPath` | (Befehlspalette) | — |
| Eine Einstellung von **Einstellungen → Debuggen** ändern | `debug.changeSetting` | (Befehlspalette) | — |

Die Spalte **Emacs-Taste** ist die Standard-Tastenbelegung Emacs; **Andere Tastenbelegungen** nennt
die Tastenkombinationen, die die Tastenbelegungen CUA, Sublime Text, VS Code und IntelliJ IDEA belegen (—, wo
keine es tut). Unter macOS verwenden diese meist ⌘ statt Ctrl; die
[Tastenkürzel-Referenz](/keybindings) listet jede Tastenbelegung, und
[Debugger-Tasten](/docs/keymaps#debugger-keys) vergleicht sie.

Die Schrittbefehle sind auch
Schaltflächen im Debug-Fenster, und die meisten Debugger-Aktionen stehen im Menü **Ausführen**.
Seine oberste Ebene hat Starten / Fortsetzen, Hauptklasse debuggen, Anhängen, Stoppen, Alle stoppen
und Neu starten. Der Rest steht in vier Untermenüs:

- **Starten und Anhängen**: Ausgewählte Konfiguration ausführen und debuggen (`run.selectedConfig`, `debug.selectedConfig`), Konfiguration
  starten, Verbund starten, Verbünde bearbeiten, An Prozess anhängen, An entferntes
  Programm anhängen, An entferntes Delve anhängen, Debugger erneut anhängen, Core-Dump öffnen, Auf
  Xdebug warten, Im Browser debuggen und An Browser anhängen.
- **Schrittweise Ausführung**: Pausieren, schrittweise Ausführung nach Zeile oder nach Anweisung, Gezielt hineinspringen
  ([Java](/docs/java#stepping-through-java-code)), Bis zum Cursor ausführen, Bis zum Cursor ausführen
  (Haltepunkte ignorieren), Frame neu starten, Nicht hineinspringen sowie Ausführung aufzeichnen, Schritt zurück
  und Rückwärts fortsetzen.
- **Haltepunkte**: Haltepunkt umschalten und die anderen Arten von Haltepunkten (mit
  Logpoints und ausgelösten Haltepunkten), Haltepunkt bearbeiten, die Haltepunktliste,
  Gruppen, Export und Import, Haltepunkte stummschalten, die Ausnahme-Haltepunkte und
  Ausnahme-Haltepunkt hinzufügen.
- **Debugger**: Codeänderungen übernehmen, Auswerten, Überwachungen, angeheftete Werte,
  hexadezimale Werte, Typ-Renderer stummschalten, Ausnahme anzeigen, Debug-Verlauf, die
  Threads-Ansicht, Thread-Dump, Parallele Stapel, die Ansichten Geladene Quellen, Module,
  Disassembly und Speicher sowie Debug-Adapter bearbeiten.

## Mehr zum Debuggen

Der Rest des Debuggers hat eigene Seiten:

- [Debug-Sitzungen & Anhängen](/docs/debugging-sessions): mehrere Sitzungen gleichzeitig, launch.json-Konfigurationen, Verbünde, Anhängen an ein laufendes oder entferntes Programm und Öffnen eines Core-Dumps.
- [Haltepunkte](/docs/debugging-breakpoints): Zeilen-, bedingte, Logpoint-, temporäre, ausgelöste, Lambda-, Inline-, Methoden-, Feld- und Ausnahme-Haltepunkte sowie deren Verwaltung, Gruppierung und Weitergabe.
- [Schrittweise ausführen & Werte prüfen](/docs/debugging-values): schrittweise Ausführung, Ausführen bis zum Cursor und Schritte rückwärts; der Variablenbaum, Überwachungen, das Auswerten von Ausdrücken und die Arten, einen Wert anzuzeigen.
- [Threads, Verlauf & Speicher](/docs/debugging-threads): Debug-Verlauf, die Threads-Ansicht, Thread-Dumps, Parallele Stapel, Disassembly und Speicher, geladene Quellen und Code ohne Datei.
- [Debug-Adapter & Remote-Debugging](/docs/debugging-adapters): den Debug-Adapter jeder Sprache installieren, einen eigenen Debugger hinzufügen und auf einem entfernten Host, in einem Container oder in WSL debuggen.

## Verwandte Seiten

Zum Senden von HTTP-Anfragen aus `.http`-Dateien siehe den
[HTTP-Client](/docs/http-client). Für Aufgaben von Maven, Gradle, npm, Cargo, Go, sbt,
Mill, Scala CLI, Clojure CLI, Leiningen und Babashka siehe
[Build-Werkzeuge](/docs/build-tools). Der erste Build in einem Ordner, ob mit Wrapper oder
ohne, bittet Sie zuerst, [dem Ordner zu vertrauen](/docs/trusted-folders),
weil der Build Code ausführt, den das Repository mitbringt; nur bei Go-Builds wird nicht
gefragt, da `go build` nie Code eines Moduls ausführt.
