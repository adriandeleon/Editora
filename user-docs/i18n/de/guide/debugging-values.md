---
title: "Schrittweise ausführen & Werte prüfen"
description: "Schrittweise ausführen, bis zum Cursor ausführen und rückwärts gehen; der Variablenbaum, Überwachungen, das Auswerten von Ausdrücken und die Arten, einen Wert anzuzeigen."
source: 6388f083492c
---

Teil von [Debuggen](/docs/debugging): Dort wird eine Sitzung gestartet, das Debug-Fenster beschrieben und jeder Debugger-Befehl aufgelistet.

## Schrittweise Ausführung

Überspringen, Hineinspringen und Heraustreten bewegen das Programm Zeile für Zeile, Fortsetzen
lässt es bis zum nächsten Haltepunkt laufen, und Pausieren hält es dort an, wo es gerade ist; ihre Tasten stehen
unter [Befehle und Menüs](/docs/debugging#commands-and-menus).

### Bis zum Cursor ausführen (Haltepunkte ignorieren)

**Bis zum Cursor ausführen** (`debug.runToCursor`) lässt das Programm bis zur Zeile des Cursors laufen
und hält dort an, sofern es nicht vorher ein Haltepunkt auf dem Weg anhält.
**Bis zum Cursor ausführen (Haltepunkte ignorieren)** (`debug.forceRunToCursor`) läuft wie Bis zum Cursor ausführen bis zur Zeile des Cursors, aber kein
Haltepunkt und kein Logpoint auf dem Weg hält es an, in keiner Datei. Ausnahme-Haltepunkte
halten das Programm weiterhin an. Die Haltepunkte sind beim nächsten Halt wieder da, wo auch immer
er ist: die Zeile des Cursors, eine Ausnahme oder Pausieren. Seine Tasten sind `C-c C-d S-u` in
der Emacs-Tastenbelegung und Ctrl+Alt+F9 (⌥⌘F9 unter macOS) in der IntelliJ-IDEA-Tastenbelegung;
es steht auch unter **Ausführen ▸ Schrittweise Ausführung** und, solange das Programm pausiert ist, im
Kontextmenü des Editors.

Solange das Programm pausiert ist, wird eine Zeilennummer zu einem Pfeil, wenn Sie auf sie zeigen,
und ihr Tooltip nennt die Zeile: Klicken Sie darauf, um bis zu dieser Zeile zu laufen, wie es Bis zum Cursor ausführen
tut, oder klicken Sie mit Shift darauf, um an jedem Haltepunkt auf dem Weg vorbei dorthin zu gelangen, wie es Bis zum Cursor ausführen
(Haltepunkte ignorieren) tut.

### Zu Zeile springen

**Zu Zeile springen** versetzt das Programm in eine andere Zeile, ohne den Code
dazwischen auszuführen. Dafür braucht es einen Debugger, der das kann: debugpy von Python kann es. Die Debugger für Java
und JavaScript können es nicht, und Zu Zeile springen sagt dann, dass es nicht unterstützt wird.

### Schrittdauer

Nach einem Schritt oder Fortsetzen erscheint die Zeit, die das Programm lief, bis es anhielt,
blass hinter der Zeile, in der es angehalten hat, wie es die PerfTips von Visual Studio zeigen.
**Dauer jedes Schritts anzeigen**, ganz oben unter **Einstellungen → Debuggen** (standardmäßig
an), schaltet das aus.

### Nicht hineinspringen

**Nicht hineinspringen** unter **Einstellungen → Debuggen** listet Code auf, über den Hineinspringen
hinweggeht: Ein Schritt, der dort landet, verlässt ihn sofort. Ein Eintrag kann nennen:

- eine Klasse oder ein Paket: `com.shop.util.*`
- ein Modul: `requests`
- eine Funktion: `fmt.*`, `std::*`
- eine Datei: `**/vendor/**`

`*` steht für beliebigen Text. Jeder Eintrag gilt für eine Sprache oder für alle Sprachen und
hat seinen eigenen Ein/Aus-Schalter. **Hinzufügen…**, **Bearbeiten…** und **Entfernen** ändern die Liste.

Um den Code hinzuzufügen, in dem Sie sich befinden, klicken Sie mit der rechten Maustaste auf einen Frame in der Aufrufliste und wählen
**Nicht hineinspringen…** (`debug.dontStepIntoFrame`, auch unter
**Ausführen ▸ Schrittweise Ausführung**). Es bietet den Code des Frames so an, wie seine Sprache ihn benennt: die
Klasse in Java, die Datei in Python (oder das npm-Paket in JavaScript), das
Paket in Go und C# oder den äußeren Namespace in C++ und Rust.

Ein Haltepunkt in Code auf der Liste hält trotzdem an. Die Debugger für Java, Python und
JavaScript sowie die der anderen JVM-Sprachen überspringen den Code selbst;
bei Go, Rust, C und C++ und den übrigen tritt Editora wieder heraus, wenn ein Schritt
dort landet.

### Rückwärts gehen

In einer Sitzung, die das Programm rückwärts laufen lassen kann, hat das Debug-Fenster zwei weitere
Schaltflächen: **Schritt zurück** (`debug.stepBack`) geht über die letzte Anweisung zurück, mit den
Variablen, wie sie davor waren, und **Rückwärts fortsetzen**
(`debug.reverseContinue`) läuft rückwärts bis zum vorherigen Haltepunkt oder so weit
zurück, wie das Programm aufgezeichnet wurde. Beide stehen auch unter **Ausführen ▸ Schrittweise Ausführung** und,
im Debug-Fenster, auf den Tasten `b` und Shift+C. Anders als der
[Debug-Verlauf](/docs/debugging-threads#debug-history), der einen Halt so zeigt, wie er war, ohne das Programm
anzurühren, bewegen diese das Programm selbst zurück, und Sie können von dort wieder vorwärts
gehen.

Für C und C++, die mit **GDB** debuggt werden (**C- und C++-Debugger** auf der
[Karte Rust, C und C++](/docs/c-cpp#debugging) unter **Einstellungen → Debuggen**), schalten Sie
**Ausführung aufzeichnen** (`debug.toggleRecording`, eine Umschaltfläche im Debug-Fenster
und unter **Ausführen ▸ Schrittweise Ausführung**) ein, während das Programm pausiert ist. GDB zeichnet das Programm ab dort auf, die Zustandszeile des Debug-Fensters
sagt *Aufzeichnung*, und Schritt zurück und Rückwärts fortsetzen gehen über das zurück,
was seitdem gelaufen ist. Führen Sie es erneut aus, um die Aufzeichnung zu beenden. Die Aufzeichnung verlangsamt das Programm
erheblich, schalten Sie sie also kurz vor dem Teil ein, den Sie wiederholen möchten, nicht
am Anfang. Der Recorder von GDB braucht keine Installation und zeichnet standardmäßig bis zu
200.000 Maschinenanweisungen auf. In einer GDB-Sitzung sind Schritt zurück und
Rückwärts fortsetzen von Anfang an da, aber deaktiviert, bis Ausführung aufzeichnen
eingeschaltet ist.

Ein Debugger, der von sich sagt, dass er selbst rückwärts gehen kann, wird so verwendet, wie er ist: Die Schaltflächen
erscheinen in seinen Sitzungen, und Ausführung aufzeichnen wird nicht gebraucht. In einer Sitzung, die
nicht rückwärts laufen kann, sind die Befehle in der Befehlspalette ausgegraut und sagen,
warum.

## Werte prüfen

Die Zeile, in der das Programm angehalten ist, ist bernsteinfarben, mit einem Pfeil in der Randspalte, und
sie wird unterhalb einer fixierten Kopfzeile in den sichtbaren Bereich gescrollt. Inline-Werte erscheinen nur in
den Zeilen bis zur angehaltenen Zeile. Wenn der Sprachserver der Datei sagen kann,
welche Werte in welche Zeilen gehören (LSP-Inline-Werte, die der C#-Server Roslyn
anbietet, wenn Sie ihn als C#-Server festlegen; die meisten Server können das noch nicht),
zeigt Editora die Werte des Servers statt seiner eigenen Vermutung.
Ausdrücke, die er nennt, werden nur angezeigt, wenn ihre Auswertung Ihr
Programm nicht verändern kann. Das Überfahren eines Namens mit der Maus zeigt seinen Wert, sobald die
Maus ruht; Namen in Kommentaren und Zeichenketten werden übersprungen. **Debuggen: Wert am
Cursor anzeigen** (`C-c C-d v`) tut dasselbe über die Tastatur.

Ein einfacher Wert, etwa eine Zahl, erscheint in einer Zeile. Ein Objekt, ein Array oder eine
Sammlung erscheint als Baum, der sich mit aufgeklappter erster Ebene öffnet; klappen Sie eine
Zeile auf, um ihre Felder oder Elemente zu sehen. Ein Java-`String` zeigt seinen ganzen Text,
umbrochen, unter einer Zeile, die seine Länge angibt, mit einer Schaltfläche **Wert kopieren**. Ein
großes Array kommt seitenweise: Seine letzte Zeile ist „N weitere anzeigen…“. Klicken Sie mit der rechten Maustaste auf eine
Zeile für **Wert kopieren**, **Zu Überwachungen hinzufügen** und **An Zeile anheften**, das
seinen Ausdruck an die Zeile [anheftet](#pinned-values), für die sich das Popup geöffnet hat; das Menü eines
einzeiligen Werts hat Wert kopieren und An Zeile anheften. Das Popup schließt sich mit Esc oder wenn die Maus es verlässt. Wenn Sie es
mit Wert am Cursor anzeigen öffnen, bedient die Tastatur es, solange es offen ist:

| Taste | Aktion |
| --- | --- |
| Up / Down | Zwischen Zeilen wechseln |
| Right | Die Zeile aufklappen |
| Left | Die Zeile zuklappen oder zu ihrer übergeordneten Zeile gehen |
| Enter | Die Zeile auf- oder zuklappen oder bei „N weitere anzeigen…“ die nächste Seite laden |
| Shift+Enter | Den Ausdruck der Zeile zu den Überwachungen hinzufügen |
| Ctrl+C (⌘C unter macOS) | Den Wert der Zeile kopieren |
| Esc | Das Popup schließen |

Jede andere Taste schließt das Popup und tut im Editor das Übliche. Wenn das
Popup mit der Maus geöffnet wurde, schließt es jede Taste.

Emoji und andere Zeichen außerhalb der Basic Multilingual Plane erscheinen so, wie sie
in Java-Zeichenkettenwerten geschrieben sind: unter Variablen, in Überwachungen, im Hover-Popup und in
Inline-Werten. Eine Einschränkung bleibt, durch einen Fehler im Debugger des Java-Sprachservers:
Eine Zeichenkette, die eine Auswertung zusammensetzt, etwa `name + "!"`, und der
Text in einem Ergebnis von `toString()` können solche Zeichen weiterhin verstümmelt zeigen.

Nach einem Schritt oder einem anderen Halt wird ein Wert unter Variablen oder Überwachungen, der sich
seit dem vorherigen Halt geändert hat, **hervorgehoben**: Seine Zeile ist eingefärbt und der Wert ist
fett, mit seinen Farben. Jeder Frame wird mit dem verglichen, was derselbe Frame
beim vorherigen Halt zeigte, sodass nach dem Heraustreten aus einem Aufruf die Variablen des Aufrufers
mit dem verglichen werden, was sie vor dem Aufruf waren. Eine Variable, die
vorher nicht da war, etwa eine gerade deklarierte, wird nicht hervorgehoben, und eine neue
Sitzung beginnt ohne etwas zum Vergleichen. Einen anderen Frame zu wählen und zurückzukehren
oder einen Wert zu setzen, behält die Hervorhebungen des aktuellen Halts.

### Der Variablenbaum

Im Variablenbaum hat das Kontextmenü **Wert kopieren** (eine Zeichenkette wird
ohne ihre Anführungszeichen und Escapes kopiert), **Namen kopieren**, **Als Ausdruck kopieren**,
**Zu Überwachungen hinzufügen**, das den ganzen Ausdruck der Zeile hinzufügt, etwa
`order.items`, **Wert setzen…**, **Zur Quelle des Typs springen**,
[Gehe zu Index…](#long-lists-and-arrays) bei einer langen Liste oder einem langen Array, in Java
[Anhalten, wenn sich der Wert ändert](/docs/debugging-breakpoints#method-breakpoints-and-field-watchpoints) bei einem
Feld, [Objekt markieren…](#marking-objects) bei einem Objekt,
[Anzeigen als](#viewing-a-string-as-json-xml-or-text) bei einer Zeichenkette und **Zahlen
hexadezimal anzeigen**. Ctrl+C (⌘C unter macOS) kopiert den ausgewählten Wert, und Delete entfernt die ausgewählte
[Überwachung](#watches) oder das ausgewählte Auswertungsergebnis.

**Als Ausdruck kopieren** kopiert, was im angehaltenen Code den Wert liefert, so wie der
Debugger selbst ihn benennt: `items.get(0)` in Java oder `d['k']` in Python, statt
`items[0]`. Zu Überwachungen hinzufügen, Wert setzen und Anzeigen als verwenden denselben
Ausdruck. **Zur Quelle des Typs springen** öffnet die Klasse, die der Wert tatsächlich hat, was
eine Unterklasse des Variablentyps sein kann, in Ihrem Code oder dem des JDK; es wird
angeboten, wo der Sprachserver der Datei einen Typ anhand seines Namens finden kann.

Jede dieser Zeilen ist auch ein Befehl, der auf die ausgewählte Zeile wirkt, sodass ihm
unter Einstellungen → Tastenbelegungen eine Taste zugewiesen werden kann: **Debuggen: Ausgewählten Wert kopieren**
(`debug.copySelectedValue`), **Debuggen: Ausgewählten Namen kopieren**
(`debug.copySelectedName`), **Debuggen: Ausgewählte Variable als Ausdruck kopieren**
(`debug.copySelectedExpression`), **Debuggen: Ausgewähltes zu Überwachungen hinzufügen…**
(`debug.watchSelected`) und **Debuggen: Zur Quelle des Typs des ausgewählten Werts springen**
(`debug.jumpToSelectedType`); die Befehle der anderen Zeilen sind in ihren
Abschnitten unten genannt.

In Java setzt **Wert setzen…** eine Zahl, einen Boolean, ein Zeichen oder einen String direkt,
und eine Variable vom Typ `Integer`, eines Records oder eines Enums, indem es das Eingetippte als
Ausdruck zuweist, etwa `Color.RED`.

In Java zeigt ein Objekt, dessen Klasse ein eigenes `toString()` hat, etwa ein Record, ein
Enum oder ein Datum, diesen Text hinter seinem Typ, zum Beispiel
`Main$Point@17 "Point[x=3, y=4]"`, und lässt sich weiterhin zu seinen Feldern aufklappen. Eine geboxte
Zahl, etwa ein `Integer`, zeigt nur ihren Wert: `42`. Ein Lambda lautet
`lambda@19`. Variablen, Überwachungen, Inline-Werte und das Hover-Popup zeigen
Werte alle so. Eine Zeile unter Variablen zeigt höchstens 200 Zeichen eines Werts; Wert
anzeigen und Wert kopieren liefern den ganzen Text.

Jedes `toString()` ist der eigene Code Ihres Programms, einmal pro Objekt bei jedem Halt ausgeführt,
daher gibt ihnen ein Halt insgesamt 1,5 Sekunden. Eine Zeile, deren `toString()` bis dahin nicht
geantwortet hat, lautet *(toString() noch nicht geladen: zum Laden klicken)* und lädt,
wenn Sie darauf klicken, Enter darauf drücken oder sie aufklappen. Nach Pausieren lauten Objekte
`Type@id` mit *(toString() nach Pause nicht verfügbar)*. Solange ein `toString()`
nicht zurückgekehrt ist, nimmt der Debugger keine andere Anfrage an, und die Statusleiste sagt
das: Warten Sie oder drücken Sie Stoppen. **toString()-Werte anzeigen** auf der Java-Karte unter
**Einstellungen → Debuggen** (standardmäßig an) schaltet diese Aufrufe aus: Objekte lauten dann
`Type@id`, ab der nächsten Debug-Sitzung.

### Auto

Bei jedem Halt hat das Ende der Variablenansicht eine Liste **Auto**, wie sie Visual
Studio hat: Öffnen Sie sie, um die Werte der Variablen und Felder zu sehen, die in der
Zeile verwendet werden, in der das Programm angehalten hat, und in der Zeile davor. Sobald Sie sie öffnen, bleibt sie
von Halt zu Halt offen. Sie funktioniert mit jedem Debugger, den Editora ausführt.

### Rückgabewerte

Wenn ein Schritt eine Funktion verlässt, zeigt Variablen, was die Funktion zurückgegeben hat,
zuerst unter den lokalen Variablen des Aufrufers, als `(return) name`. Das funktioniert in Python sowie in
Kotlin, Groovy und Clojure mit Editoras eigenem JVM-Debugger, für die Funktion, aus der Sie
heraustreten. Der Debugger von JavaScript zeigt einen eigenen „Return value“.

### Die Aufrufliste

Die Thread-Liste lässt die eigenen Verwaltungs-Threads der JVM weg und stellt den
angehaltenen Thread an den Anfang, markiert mit „(pausiert)“. Die [Thread-Ansicht](/docs/debugging-threads#threads-view)
zeigt alle Threads auf einmal. Nachdem das Programm beendet ist, behält die Zustandszeile
„Beendet mit Code N“.

Eine tiefe Aufrufliste zeigt zuerst ihre obersten 50 Frames, dann eine Zeile wie
*… 250 weitere Frames (zum Anzeigen klicken)*: Sie zu wählen listet die Frames darunter auf,
bis zu 1.000 insgesamt. Schritte bleiben in einer tiefen Rekursion oder einem tiefen Framework-Stapel schnell.

**Aufrufliste kopieren** im Kontextmenü der Aufrufliste kopiert den ganzen Stapel des angezeigten
Threads als Text (die noch nicht aufgelisteten Frames werden zuerst abgerufen), bereit zum Einfügen in einen Fehlerbericht oder einen Chat.
Ctrl+C (⌘C unter macOS) in der Aufrufliste tut dasselbe. Frames, die in eine
Zeile zusammengefaltet sind, werden ebenfalls kopiert. Der Text liest sich wie ein Java-Stacktrace: der Name des Threads,
dann eine Zeile pro Frame, der oberste Frame zuerst:

```text
Thread "main"
    at Main.total(Main.java:12)
    at Main.main(Main.java:5)
```

Ein Frame ohne Quelldatei wird nur mit seinem Namen kopiert.

### Ausdrücke auswerten

Solange das Programm pausiert ist, kann ein Ausdruck in dem Frame ausgewertet werden, der in
der Aufrufliste ausgewählt ist, wie in IntelliJ IDEA: im Feld oben unter
Variablen, in einem Auswerten-Fenster oder mit Alt+Klick im Editor. Ein
Ausdruck darf eine Methode aufrufen, etwa `items.add(7)`, und der Aufruf läuft in
Ihrem Programm. Nach einer Auswertung werden Variablen, Überwachungen und Inline-Werte
neu abgerufen, sodass eine Zuweisung wie `count = 5` sofort sichtbar ist. Ein
Ausdruck, der eine Ausnahme wirft, sagt, was er geworfen hat, etwa *Der Ausdruck hat
NullPointerException in length() ausgelöst*.

Ausdrücke werden nur bei einem Halt ausgewertet. Solange Sie einen früheren Halt im
[Debug-Verlauf](/docs/debugging-threads#debug-history) ansehen, sagen die Felder, dass Sie zuerst zum aktuellen Halt
zurückkehren sollen. Ein Schritt, der gedrückt wird, während eine Auswertung läuft, wird abgelehnt, und die Statusleiste
sagt, warum.

#### Das Auswertungsfeld unter Variablen

Die Variablen des Debug-Fensters beginnen mit einem Auswertungsfeld. Tippen Sie einen Ausdruck ein
und drücken Sie Enter: Sein Ergebnis ist die erste Zeile des Baums, und ein Objekt, eine Liste
oder eine Map öffnet sich darunter, eine Zeile pro Feld oder Element. Diese Zeilen funktionieren wie jede
andere Zeile unter Variablen, mit **Wert setzen…**, **Wert kopieren**, **Namen kopieren** und
**Zu Überwachungen hinzufügen** in ihrem Kontextmenü. Das Ergebnis bleibt, bis das
Programm weiterläuft; **Ergebnis entfernen** im Menü der Ergebniszeile oder Delete darauf
entfernt es früher (`debug.clearResult`).

Die Schaltfläche neben dem Feld fügt den Ausdruck zu den [Überwachungen](#watches) hinzu, sodass Sie
ihn bei jedem Halt verfolgen können (`debug.watchEvaluated`). **Debuggen: Auswertungsfeld fokussieren**
(`debug.focusEvaluate`) bringt die Tastatur von überall aus in das Feld.

#### Das Auswerten-Fenster

**Debuggen: Ausdruck auswerten** (`debug.evaluate`: Alt+F8 in der IntelliJ-IDEA-Tastenbelegung,
`C-c C-d x` in Emacs und im Kontextmenü des Editors, solange das
Programm pausiert ist) öffnet ein Fenster **Auswerten**. Es öffnet sich mit der Auswahl
oder dem Ausdruck am Cursor, bereit zum Auswerten oder Überschreiben. Das Fenster
ist nicht modal: Behalten Sie es neben dem Editor, während Sie schrittweise vorgehen, oder öffnen Sie mehrere
gleichzeitig, jedes mit seinem eigenen Ausdruck.

Enter oder die Schaltfläche **Auswerten** zeigt das Ergebnis darunter als Baum, der
sich wie der unter Variablen öffnet, mit Wert kopieren, Namen kopieren und Zu Überwachungen hinzufügen
in seinen Zeilen. Ein Fehlschlag zeigt an seiner Stelle die Begründung des Debuggers. Die Zeile
neben den Schaltflächen, *Wertet aus in …*, nennt den Frame, in dem das Fenster auswertet,
mit seiner Zeile und Datei. Solange das Programm läuft, sagt die Zeile, dass es nicht angehalten ist, und Auswerten ist
ausgegraut. **Zu Überwachungen hinzufügen** fügt den Ausdruck zu den Überwachungen hinzu, und die
Verlaufsschaltfläche neben dem Feld (`debug.evaluateHistory`) listet Ihre letzten Ausdrücke auf; wählen Sie einen aus, um ihn
wieder in das Feld zu setzen. Esc oder **Schließen** schließt das Fenster. Nachdem das Programm
weitergelaufen ist, lässt sich das letzte Ergebnis noch lesen, aber nicht aufklappen; werten Sie für den
neuen Halt erneut aus.

Um stattdessen in das Auswertungsfeld unter Variablen zu tippen, verwenden Sie
[Auswertungsfeld fokussieren](#the-evaluate-field-in-variables).

#### Einen Ausdruck eintippen

Das Auswertungsfeld und das Feld des Auswerten-Fensters sind kleine Code-Editoren:

- Sie sind in der Sprache **hervorgehoben**, in der das Programm angehalten ist.
- Sie übernehmen die Bewegungs- und Bearbeitungstasten Ihrer **Tastenbelegung**. In der Emacs-Tastenbelegung
  sind das `C-a` und `C-e`, `M-f` und `M-b`, `C-d`, `C-k`, `M-d`, `M-DEL`,
  `C-w`, `M-w` und `C-y` sowie `C-/` zum Rückgängigmachen.
- **Vervollständigung** listet auf, was der Debugger vervollständigen kann: Drücken Sie Ctrl+Space oder
  tippen Sie `.` (siehe unten).
- Sie teilen sich einen **Verlauf**, der zwischen Sitzungen erhalten bleibt. Up und Down holen
  die Ausdrücke zurück, die Sie zuvor ausgewertet haben; in Emacs tun das auch `C-p` und `C-n` in der
  ersten und letzten Zeile, ebenso `M-p` und `M-n`.
- **Shift+Enter** oder die Erweitern-Schaltfläche neben dem Feld macht daraus ein Code-Fragment
  mit mehreren Zeilen, in dem Enter eine neue Zeile beginnt und **Ctrl+Enter**
  auswertet.

Java und JavaScript liefern den Wert eines Fragments: `int x = 2; return x * 3;` in
Java oder `let x = 2; x * 3` in JavaScript zeigt 6. Python führt ein Fragment aus, zeigt aber
keinen Wert; werten Sie einen Ausdruck für sich aus, um einen zu sehen.

Solange das Programm pausiert ist, funktioniert die **Vervollständigung** im
[Auswertungsfeld](#the-evaluate-field-in-variables) über Variablen, im
[Auswerten-Fenster](#the-evaluate-window), im Eingabefeld der Debug-Konsole, in den Abfragen
Überwachung hinzufügen und Überwachung bearbeiten sowie in der Bedingung und der Log-Nachricht eines Haltepunkts.
Drücken Sie Ctrl+Space oder tippen Sie `.`, um aufzulisten, was der Debugger im
angehaltenen Frame vervollständigen kann. Tippen Sie weiter, um die Liste einzugrenzen, verwenden Sie Up und Down, um sich darin zu bewegen,
Enter oder Tab, um den ausgewählten Eintrag einzufügen, und Esc, um sie zu schließen. In einem Feld, das
auswertet, fügt Enter den Eintrag ein und wertet noch nicht aus. In einer Log-Nachricht wird nur der Teil `{expression}` am Cursor vervollständigt.
Wenn das Programm nicht pausiert ist, sagt Ctrl+Space unter dem Feld, dass
die Vervollständigung eine Pause braucht. Die Bedingung eines Haltepunkts wird für den
Frame vervollständigt, in dem das Programm angehalten ist, nicht für die eigene Zeile des Haltepunkts.

#### Schnellauswertung

Solange das Programm pausiert ist, **Alt+Klicken** Sie auf einen Ausdruck im Editor, um
ihn sofort auszuwerten. Ein Klick auf einen Namen wertet ihn mit den Namen davor aus, wie es
das Überfahren mit der Maus tut: `order.total` für das `total` von `order.total` und `order`
allein für `order`. Ein Klick auf den Namen einer Methode schließt den Aufruf und seine
Argumente ein, sodass er bei `get` in `list.get(i + 1)` den Ausdruck `list.get(i + 1)` ausführt, was
das Überfahren mit der Maus nie tut. Alt+Klick in einer Auswahl wertet stattdessen die Auswahl
aus. Der Wert erscheint im selben
Popup wie beim [Überfahren mit der Maus](#inspecting-values), als Baum bei einem Objekt, und ein
Ausdruck, der fehlschlägt, zeigt die Begründung des Debuggers. Anders als das Überfahren mit der Maus führt die Schnellauswertung
Code aus, sodass ein Aufruf, den sie auswertet, seine Wirkung hat. **Debuggen: Schnellauswertung
am Cursor** (`debug.quickEvaluate`) tut dasselbe über die Tastatur,
für die Auswahl oder den Ausdruck am Cursor.

#### Zeitlimit

Ein Ausdruck, der eine Funktion aufruft, die nie zurückkehrt, in einer Überwachung, der
Debug-Konsole oder beim Überfahren mit der Maus, würde das pausierte Programm für immer festhalten. Bei GDB und dem
Debugger von Python wird der Aufruf nach einem Zeitlimit gestoppt: Das Programm bleibt
in derselben Zeile pausiert, und der nächste Ausdruck wird dort ausgewertet. Legen Sie es
mit **Zeitlimit** unter **Ausdrücke auswerten** in
**Einstellungen → Debuggen** fest: standardmäßig 10 s, oder 5 s, 30 s, 60 s, 300 s oder
**Vorgabe des Debuggers** (das eigene Limit jedes Debuggers). Es gilt ab der nächsten Sitzung.

CodeLLDB stoppt einen solchen Aufruf in einer Überwachung oder beim Überfahren mit der Maus von selbst. Die Debugger für Java,
JavaScript und Go haben kein einstellbares Limit: Nach 30 Sekunden hört Editora
auf zu warten und sagt, dass das Programm den Ausdruck noch ausführt.

### Überwachungen

Eine Überwachung ist ein Ausdruck, der bei jedem Halt ausgewertet und unter **Überwachungen**
in Variablen aufgelistet wird. Fügen Sie eine mit **Zu Überwachungen hinzufügen** im Menü einer Zeile unter Variablen hinzu, mit der
Schaltfläche neben dem [Auswertungsfeld](#the-evaluate-field-in-variables), dem
Auswerten-Fenster, dem Kontextmenü des Editors während einer Pause (**Debuggen: Ausdruck
an Cursorposition zu Überwachungen hinzufügen…**, `debug.addWatchAtCaret`) oder
*Debuggen: Überwachung hinzufügen* (`C-c C-d w`). Delete oder **Debuggen: Ausgewählte Überwachung entfernen**
(`debug.removeSelectedWatch`) entfernt die ausgewählte Überwachung, und
[Letztes Entfernen rückgängig machen](/docs/undo-history#undo-last-removal) setzt sie an ihren Platz zurück, pausiert
oder nicht. **Überwachung bearbeiten…** (`debug.editSelectedWatch`) ändert ihren Ausdruck.

Das Kontextmenü einer Überwachungszeile hat:

- **Überwachung pausieren**: Die Überwachung bleibt aufgelistet, markiert mit *(pausiert)*, wird aber
  nicht bei jedem Halt ausgewertet. Verwenden Sie das für einen Ausdruck, der langsam ist oder den Sie
  nur ab und zu brauchen. **Überwachung fortsetzen** wertet sie wieder bei jedem Halt aus.
  Eine pausierte Überwachung bleibt in späteren Sitzungen pausiert. Beide sind
  `debug.pauseSelectedWatch`.
- **Einmal auswerten** (`debug.evaluateSelectedWatchOnce`), bei einer pausierten Überwachung,
  solange das Programm pausiert ist: wertet sie für den angezeigten Halt aus, und sie bleibt
  pausiert.
- **Wert setzen…**, solange das Programm pausiert ist und die Überwachung einen Wert hat: gibt
  dem Ausdruck der Überwachung einen neuen Wert, etwa einer Variablen, einem Feld oder einem
  Element. Die Abfrage beginnt mit dem aktuellen Wert, und jede Überwachung und jeder angezeigte Wert
  wird danach neu ausgewertet. Python und JavaScript setzen den Ausdruck
  selbst; Java, Go sowie C und C++ setzen die Variable, die die Überwachung nennt, und Java
  wertet für ein Feld wie `o.n` eine Zuweisung aus.
- **Alle Überwachungen entfernen**, auch auf der Überschrift Überwachungen: entfernt jede Überwachung.

### Angeheftete Werte

Ein angehefteter Wert ist ein Ausdruck, der an einer Zeile festgehalten und bei jedem Halt am Ende dieser
Zeile angezeigt wird, wie die angehefteten DataTips von Visual Studio und die Inline-Überwachungen
von IntelliJ, sodass Sie ihn neben dem Code statt unter Überwachungen verfolgen können.

**Debuggen: Wert an Zeile anheften** (`debug.pinValue`, unter **Ausführen ▸ Debugger**) heftet die
Auswahl oder den Ausdruck am Cursor an die Zeile des Cursors. Ohne beides
fragt es nach einem Ausdruck. Erneut auf denselben Ausdruck ausgeführt, löst es ihn wieder.
**An Zeile anheften** im Kontextmenü des [Wert-Popups](#inspecting-values),
angezeigt als *`total` an Zeile 12 anheften*, heftet den Ausdruck des Popups an die Zeile, für die es sich
geöffnet hat (`debug.pinShownValue`). Eine Zeile nimmt höchstens vier angeheftete Werte auf. **Debuggen: Angeheftete Werte der
Zeile lösen** (`debug.unpinLine`) entfernt jeden an die Zeile des Cursors angehefteten Wert. Die
Statusleiste sagt, was angeheftet oder gelöst wurde, und
[Letztes Entfernen rückgängig machen](/docs/undo-history#undo-last-removal) holt einen Wert oder die Werte einer Zeile
zurück, die Sie gelöst haben.

Bei jedem Halt und wenn Sie einen anderen Frame wählen, wird jeder angeheftete Wert in den geöffneten
Dateien im ausgewählten Frame ausgewertet und hinter die Werte gezeichnet, die der
Editor von selbst zeigt, in der Info-Farbe:

```
◆ total = 3  ·  items.size() = 2
```

Ein Wert wird auf 60 Zeichen gekürzt. Einer, der sich dort nicht auswerten lässt, etwa eine
Variable außerhalb des Gültigkeitsbereichs, zeigt *nicht verfügbar:* und die Meldung des Debuggers. Die
Werte werden gelöscht, solange das Programm läuft und wenn die Sitzung endet.

![Shelf.java pausiert in Zeile 52 in checkout, mit total, subtotal und item.name() angeheftet an Zeile 54, die schließende Klammer der Schleife, die ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook" zeigt, und das Debug-Fenster darunter mit der Aufrufliste und Variablen](/screenshots/docs/debug-pinned-values.png "Drei an eine Zeile angeheftete Werte, beim Halt ausgewertet.")

Angeheftete Werte bleiben erhalten, wenn keine Sitzung läuft, auch wenn sie nur angezeigt werden, solange das Programm
pausiert ist. Sie folgen ihrer Zeile, wenn Sie darüber bearbeiten, werden mit den Haltepunkten des
Projekts gespeichert und erscheinen wieder in ihrer Zeile, wenn die Datei erneut geöffnet wird.

### Variablen filtern

Das Feld **Filtern** neben der Überschrift Variablen grenzt jeden Gültigkeitsbereich auf die
Variablen ein, deren Name das Eingetippte enthält, ohne Rücksicht auf Groß- und Kleinschreibung: `id` behält `id`,
`userId` und `ID_PREFIX`. Zeilen, die später eintreffen, etwa die nächste Seite eines
Gültigkeitsbereichs, werden beim Eintreffen gefiltert. Überwachungen werden nie gefiltert. Im Feld leert Esc
es, und Down wechselt in den Variablenbaum.

### Lange Listen und Arrays

Eine Liste oder ein Array öffnet sich unter Variablen und Überwachungen mit jeweils 100 Elementen; die letzte
Zeile lautet *N weitere anzeigen… (M verbleibend)*. Sobald eine Liste oder ein Array mit mehr als
100 Elementen geöffnet ist, hat ihr Kontextmenü **Gehe zu Index…**
(`debug.goToSelectedIndex`), das nach
einem Index von 0 bis zum letzten fragt und die Elemente ab dort zeigt, weiterhin 100 auf
einmal. Der Index kann als `250`, `[250]`, `1_000` oder `1,000` geschrieben werden. Gehe zu
Index 0 kehrt zum Anfang zurück. Solange Sie so einen Teil einer Liste ansehen,
werden ihre anderen Kinder, etwa die Felder einer Java-Liste, weggelassen.

### Hexadezimale Werte

**Debuggen: Zahlen hexadezimal anzeigen** (`debug.toggleHex`), auch unter
**Ausführen ▸ Debugger** und als Häkchen-Eintrag im Kontextmenü des Variablenbaums,
zeigt
ganzzahlige Werte hexadezimal unter Variablen, in Überwachungen, im Hover-Popup und in Inline-Werten,
sodass `255` als `0xff` erscheint. Führen Sie es erneut aus, um zu dezimal zurückzukehren. Die Werte
werden sofort neu abgerufen, und die Einstellung gilt für spätere Sitzungen, bis Sie sie
ausschalten oder Editora beenden. Das Umschalten markiert nicht jede Zahl als
[geändert](#inspecting-values).

Der Debugger formatiert die Zahlen: Die Debugger für Java und Python tun das,
der von JavaScript nicht, sodass die Zahlen eines JavaScript-Programms dezimal bleiben. CodeLLDB
und Delve ignorieren es ebenfalls; [Wert anzeigen als](#show-value-as) funktioniert mit jedem
Debugger.

### Wert anzeigen als

Klicken Sie mit der rechten Maustaste auf eine ganze Zahl unter Variablen oder in einer Überwachung und wählen Sie **Wert anzeigen als ▸
Dezimal**, **Hexadezimal**, **Binär**, **Oktal** oder **Zeichen**, um diesen
einen Wert so zu sehen, während die anderen bleiben, wie sie sind. **Wie der Debugger ihn
zeigt** kehrt zurück.

- Eine negative Zahl erscheint als ihr Zweierkomplement für ihren Typ: `-42` als
  `int` ist `0xffffffd6`. Ein `char` zeigt seinen Code.
- Bei einem Array oder einem Objekt gewählt, gilt es für die Zahlen darin, außer
  einer mit eigener Wahl.
- Die Wahl gilt beim nächsten Halt und in der nächsten Sitzung, bis das Fenster
  geschlossen wird.
- **Wert kopieren** kopiert, was angezeigt wird.
- Bei einem Wert, der keine Zahl ist, ist das Untermenü ausgegraut und sagt, warum.

Es funktioniert mit jedem Debugger. GDB und Delve liefern den Typ eines Werts nicht, daher behält
bei ihnen eine negative Zahl ihr Vorzeichen, etwa `-0x2a`.

### Objekte markieren

**Objekt markieren…** im Kontextmenü einer Zeile unter Variablen, einer Überwachung oder eines
[Auswertungsergebnisses](#evaluating-expressions), die ein Objekt zeigt, gibt
diesem Objekt eine eigene Beschriftung, wie es Mark Object in IntelliJ IDEA tut. Die
Abfrage beginnt mit dem Namen der Zeile; tippen Sie einen anderen mit bis zu 40 Zeichen ein und
drücken Sie Enter. Die Beschriftung erscheint dann in eckigen Klammern vor dem Wert des Objekts,
überall, wo dieses Objekt in der Sitzung auftaucht: unter Variablen, in Überwachungen, Auswertungsergebnissen,
dem Wert-Popup und im [Debug-Verlauf](/docs/debugging-threads#debug-history). Wenn also dasselbe
Objekt in einer anderen Variablen, einem Feld oder einer Sammlung auftaucht, erkennen Sie, dass es
das ist, das Sie markiert haben. Auf einer markierten Zeile hat das Menü **Markierung bearbeiten…** und
**Markierung entfernen**, und sobald etwas markiert ist, **Alle Markierungen entfernen**. **Debuggen:
Ausgewähltes Objekt markieren…** (`debug.markSelectedObject`) und **Debuggen: Markierung des
ausgewählten Objekts entfernen** (`debug.unmarkSelectedObject`) tun das für die ausgewählte Zeile.

![Shelf.java pausiert in Zeile 48 in checkout und darunter die Variablen des Debug-Fensters: die Überwachung items.get(0) und die lokale Variable item lauten beide [pencil] Item@11 "Item[sku=A-1, name=Pencil, quantity=12, price=0.4]"](/screenshots/docs/debug-mark-object.png "Das als pencil markierte Objekt, wiedererkannt in einer Überwachung und einer Variablen.")

Ein Objekt wird an der Identität erkannt, die sein Debugger dafür zeigt, daher wird Objekt
markieren dort angeboten, wo der Debugger eine zeigt: Java-Objekte (`Item@11`),
Python-Objekte mit einer Adresse (`<Box object at 0x7f…>`) und Zeiger in
nativem Code, etwa C und C++. Der JavaScript-Debugger zeigt keine Identität für
ein Objekt, daher lassen sich JavaScript- und TypeScript-Objekte nicht markieren, ebenso wenig
eine Zahl oder eine Zeichenkette.

Markierungen gehören zur Debug-Sitzung. Sie bleiben nach Stoppen erhalten, sodass der Debug-Verlauf
sie weiterhin zeigt, und werden gelöscht, wenn das Programm erneut debuggt wird, da ein
Objekt eines Laufs nicht dasselbe Objekt im nächsten ist. Eine Beschriftung zeigt nur das
Objekt; sie lässt sich nicht in einem Ausdruck verwenden. *Referring
Objects* von IntelliJ IDEA wird nicht angeboten: Der Java-Debugger hat keine Möglichkeit herauszufinden, welche Objekte
auf ein anderes verweisen.

### Eine Zeichenkette als JSON, XML oder Text anzeigen

**Anzeigen als ▸ JSON**, **Anzeigen als ▸ XML** und **Anzeigen als ▸ Text** im
Kontextmenü einer Zeile unter Variablen, einer Überwachung oder eines Auswertungsergebnisses, die eine
Zeichenkette enthält, öffnen den ganzen Text der Zeichenkette in einem schreibgeschützten Tab, sodass Sie ihn einklappen,
durchsuchen und kopieren können. JSON und XML werden formatiert und hervorgehoben; Text öffnet ihn so,
wie er ist. Der Tab ist nach der Zeile benannt, etwa *order (JSON)*. Eine Zeichenkette, die
kein gültiges JSON oder XML ist, öffnet sich als Text, und die Statuszeile sagt, warum, etwa
*Kein gültiges JSON, daher als Text angezeigt: …*. Die drei sind auch
`debug.viewSelectedAsJson`, `debug.viewSelectedAsXml` und
`debug.viewSelectedAsText`, für die ausgewählte Zeile.

![Ein schreibgeschützter Tab namens order (JSON), der die Zeichenkette als eingerücktes JSON zeigt, mit lines, sku, qty und total, und das Debug-Fenster darunter mit Variablen auf order gefiltert, dessen Zeile '{"customer":"Ada","lines":[{"sku":"A-1","qty":12},…' lautet](/screenshots/docs/debug-view-as-json.png "Eine JavaScript-Zeichenkette, geöffnet mit Anzeigen als ▸ JSON.")

Der Text ist der der Zeichenkette selbst, ohne die Anführungszeichen und Escapes, die der Debugger zeigt,
und er wird, solange das Programm pausiert ist, vollständig neu abgerufen, sodass eine lange
Zeichenkette, die eine Zeile abschneidet (JavaScript zeigt etwa 1.000 Zeichen), sich
vollständig öffnet. Bei einem früheren Halt im Debug-Verlauf öffnet es, was dieser Halt behalten hat.
XML wird ohne seine DTD gelesen und ohne etwas außerhalb des Texts zu laden.

### Eine Sammlung als Tabelle anzeigen

**Als Tabelle anzeigen** (`debug.viewSelectedAsTable`) im Kontextmenü einer
Zeile unter Variablen, einer Überwachung oder eines Auswertungsergebnisses, die eine Liste, ein Array, einen Slice, ein Set
oder eine Map enthält, öffnet die Sammlung in
einem eigenen Fenster, wie es IntelliJ IDEA und Visual Studio tun: eine Zeile für jedes
Element und eine Spalte für jedes seiner Felder, sodass sich eine Liste von Bestellungen als
Tabelle ihrer IDs, Kunden und Summen liest. Die erste Spalte ist der Index des Elements
oder der Schlüssel einer Map; ein Element ohne Felder, etwa eine Zahl, zeigt seinen
Wert. Die eigenen Zeilen des Debuggers unter einer Sammlung, etwa die *special
variables* von Python oder die `length` eines Arrays, werden weggelassen.

- Klicken Sie auf die Überschrift einer Spalte, um danach zu sortieren. Zahlen werden nach Wert sortiert, sodass `10`
  nach `9` kommt.
- Das Feld **Zeilen filtern** behält die Zeilen, die das Eingetippte in irgendeiner
  Zelle enthalten.
- **Kopieren** (Ctrl+C) legt die ausgewählten Zeilen oder alle angezeigten Zeilen als
  tabulatorgetrennten Text in die Zwischenablage, bereit zum Einfügen in eine Tabellenkalkulation.
- **Als CSV öffnen** (`debug.openTableAsCsv`) öffnet die angezeigten Zeilen in einem
  [CSV](/docs/csv)-Tab.
- **Aktualisieren** (`debug.refreshTable`) wertet die Sammlung beim
  aktuellen Halt erneut aus und zeigt, was sie jetzt enthält; dafür muss das Programm pausiert sein.

Die Tabelle behält die Werte des Halts, bei dem sie geöffnet wurde, und ihr Hinweis sagt das,
etwa *12 Elemente, Stand bei diesem Halt*, sodass Sie weitergehen und vergleichen können. Eine große
Sammlung zeigt ihre ersten 1.000 Elemente, und der Hinweis sagt, wie viele es
sind. Jede Sammlung öffnet ihr eigenes Fenster. [Typ-Renderer](#type-renderers)
gelten für die Zellen. Geprüft mit Python, Java und Go.

#### DataFrames und numpy-Arrays

In einem Python-Programm heißt der Eintrag bei einem pandas-DataFrame oder einer pandas-Series **Als DataFrame anzeigen**
und bei einem numpy-Array **Als Array anzeigen**, wie es der Datenbetrachter
von PyCharm tut. Er öffnet die Zeilen der Daten, nicht die Attribute des Objekts:

- Spalten behalten ihre Namen, und das Überfahren der Überschrift einer Spalte mit der Maus zeigt ihren dtype.
  Die Kopfzeile des Fensters nennt die Art und die Form.
- Eine Series oder ein eindimensionales Array ist eine einzelne Spalte von Werten. Die Felder
  eines strukturierten Arrays sind seine Spalten.
- Ein Array mit mehr Dimensionen wird als Zeilen seiner letzten Dimension angeordnet, jede Zeile
  benannt nach den Indizes davor, etwa `(1, 2)`.
- Die ersten 1.000 Zeilen werden angezeigt; **Mehr laden** holt die nächsten 1.000.

Filtern, Sortieren, Kopieren und Als CSV öffnen funktionieren wie bei jeder Tabelle, und Aktualisieren liest
die ersten Zeilen erneut, solange das Programm pausiert ist.

### Typ-Renderer

Ein Typ-Renderer bestimmt, wie der Debugger einen Wert eines Typs zeigt, wie es die Type Renderers
von IntelliJ IDEA und natvis von Visual Studio tun: ein `Money` als `12.50 EUR`
statt `Money@1f3a` und, aufgeklappt, die Felder oder Ausdrücke, auf die es
ankommt, statt jedes Felds. Die eigenen Kinder des Debuggers bleiben unter einer letzten
Zeile, **[Raw View]**.

Klicken Sie mit der rechten Maustaste auf einen Wert unter Variablen und wählen Sie **Darstellung anpassen…**
(`debug.customizeSelectedRendering`), um einen für den Typ dieses Werts zu erstellen oder den zu ändern, den er hat. Das Formular hat:

- **Typ:** den Namen des Typs, aus der Zeile übernommen, etwa `com.shop.Money`
  oder `Money`.
- **Sprache:** die debuggte Sprache, für die er gilt, oder **Jede Sprache**.
- **Wert:** einen Ausdruck für den Wert, der in der Zeile angezeigt wird, etwa
  `this.amount + " " + this.currency`. Leer behält den des Debuggers.
- **Kinder:** ein `name = expression` pro Zeile, etwa
  `owner = this.owner.name`. Leer behält die eigenen Kinder des Debuggers.
- **Aktiviert**, um einen Renderer zu behalten, ohne ihn zu verwenden.

Ausdrücke werden in der Sprache des debuggten Programms geschrieben und dort ausgewertet, wo
es angehalten hat, mit `this` (oder `self`) für den Wert. Ein Wert einer Unterklasse hat seinen
eigenen Typ, daher gilt ein Renderer für `Item` nicht für ein `SpecialItem`. Ein Wert
oder ein Kind, das sich nicht auswerten lässt, behält den Wert des Debuggers oder zeigt seine
Meldung.

Renderer sind unter **Einstellungen → Debuggen → Typ-Renderer** aufgelistet, wo
**Hinzufügen…**, **Bearbeiten…** und **Entfernen** sie verwalten. Sie gelten unter Variablen,
in [Überwachungen](#watches), im [Auswerten-Fenster](#the-evaluate-window), im Hover-Popup
und in [Als Tabelle anzeigen](#viewing-a-collection-as-a-table). Eine Überwachung oder
Auswertung, deren Ausdruck eine Methode aufruft oder zuweist, wird für ihren Renderer kein zweites
Mal ausgewertet, sodass sie nie zweimal läuft. Den Wert eines Kinds eines
Renderers zu setzen, weist seinem Ausdruck zu.

**Typ-Renderer stummschalten** (`debug.muteRenderers`) im Kontextmenü des Variablenbaums
und unter **Ausführen ▸ Debugger** zeigt jeden Wert so, wie der Debugger ihn liefert;
führen Sie es erneut aus, um die Renderer wieder einzuschalten. Geprüft mit Java, Python und
Go.
