---
title: Tastaturbelegung & Tastenkürzel
description: "Zwischen fünf eingebauten Tastenbelegungen wechseln und jeden Befehl neu belegen."
source: 9460edf453f0
---

Editora ist auf die Tastatur ausgelegt, und jede Aktion ist ein Befehl, daher gehört die Tastaturebene
ganz Ihnen.

## Die fünf Tastenbelegungen

Editora bringt fünf vollständige Tastenbelegungen mit, auswählbar unter **Einstellungen → Tastenbelegungen** oder mit
`keymap.select`:

- **Emacs** (Vorgabe)
- **CUA**
- **Sublime Text**
- **VS Code**
- **IntelliJ IDEA**

Keine davon ist modal: Es sind verschiedene Zuordnungen von Kürzeln zu Befehlen
über dieselben Befehls-IDs, daher ändert ein Wechsel die Tastenkürzel, ohne
eine Funktion unerreichbar zu machen. Für das modale Bearbeiten von Vim schalten Sie den
[Vim-Modus](/docs/vim) über einer beliebigen davon ein. Der Wechsel wirkt **sofort, ohne Neustart**, und jeder Hinweis
auf ein Kürzel ändert sich mit: die Menüleiste, Kontextmenüs und Dropdown-Listen, die Tooltips der Symbolleiste
und der Schaltflächen, die Befehlspalette, die Tooltips der Werkzeugfenster und die Kürzel
auf der Willkommensseite. Hinweise stehen in der Schreibweise der
aktiven Tastenbelegung und Plattform: `Ctrl+Shift+P`, `⇧⌘P` oder Emacs-Schreibweise in der
Emacs-Tastenbelegung.

Rückgängig und Kommentar umschalten haben außerdem Kürzel, die sich auf Tastaturen tippen lassen, auf denen
`/` eine Umschalttaste braucht: `C-x u`, `C-_` und Ctrl+Shift+7 machen in der Emacs-Tastenbelegung rückgängig,
und Ctrl+Shift+7 oder der Schrägstrich des Ziffernblocks schalten in den anderen Tastenbelegungen einen Kommentar um.

Unter macOS verwenden die Nicht-Emacs-Tastenbelegungen meist ⌘, wo die
[Tastenkürzel-Referenz](/keybindings) Ctrl zeigt. Einige Kürzel unterscheiden sich über den
Modifikator hinaus, wo macOS das naheliegende reserviert: Ersetzen ist zum Beispiel ⌥⌘F statt
Ctrl+H in den Tastenbelegungen CUA, Sublime Text und VS Code. Die Befehlspalette
zeigt immer das Kürzel, das auf Ihrem Rechner gilt. Emacs verwendet Control
auf jeder Plattform.

Die Emacs-Schreibweise liest `C-` als Ctrl, `M-` als Alt (Option unter macOS) und `S-` als
Shift, und ein Leerzeichen trennt die Schritte einer Folge: `C-x C-s` ist Ctrl+X, dann
Ctrl+S.

## Tasten, die auf ein Präfix folgen können

Drücken Sie die erste Taste einer Folge, etwa `C-x` in der Emacs-Tastenbelegung oder
`Ctrl+K` in der VS-Code-Tastenbelegung, und warten Sie einen Moment: Eine Karte unten im
Fenster listet jede Taste auf, die als Nächstes kommen kann, mit dem Befehl, den sie ausführt. Eine Taste, die
weiterführt, etwa `C-x v`, zeigt, wie viele Befehle dahinter liegen, und
wenn Sie sie drücken, werden wiederum deren Tasten aufgelistet. Die Liste folgt der geltenden Tastenbelegung und
Ihren eigenen Belegungen, verteilt sich auf Spalten, wenn sie lang ist, und verschwindet, sobald
die Folge ausgeführt oder abgebrochen ist.

Die Karte nimmt nie die Tastatur ein: Die nächste Taste tut, was sie auch
ohne sie getan hätte. Eine schnell getippte Folge wie `C-x C-s` ist fertig, bevor die
Karte erscheint, daher wird sie dann nie angezeigt.

![Shelf.java nach C-x in der Emacs-Tastenbelegung: Eine Karte unten im Fenster listet in vier Spalten jede Taste auf, die folgen kann, mit ihrem Befehl, etwa C-s Speichern, C-f Datei suchen…, o Anderes (Editor / Werkzeugfenster) und v +11 Befehle für eine Taste, die weiterführt](/screenshots/docs/keymap-prefix-card.png "Die Karte nach C-x: jede nächste Taste und der Befehl, den sie ausführt.")

## Menüs und Schaltflächen per Tastatur

**Ansicht: Menüleiste fokussieren** (`view.focusMenuBar`) öffnet das erste Menü, und die
Pfeiltasten bewegen sich von dort durch die Menüleiste. Der Befehl liegt auf F10 in den Tastenbelegungen Emacs und IntelliJ
IDEA und auf Ctrl+Shift+F10 in den Tastenbelegungen CUA, VS Code und Sublime Text,
wo F10 im Debugger einen Schritt ausführt. Unter macOS ist die Menüleiste die des Systems, daher
sagt der Befehl, dass Sie stattdessen das Tastenkürzel des Systems dafür verwenden sollen.

Die **Menütaste** oder **Shift+F10** (auch unter macOS) öffnet das Kontextmenü der ausgewählten Zeile
in jeder Liste, jedem Baum und jeder Tabelle, an dieser Zeile. Eine Zeile eines
Kontextmenüs oder einer Dropdown-Liste zeigt die Taste des Befehls, den sie ausführt, wie es die
Menüleiste tut, und eine Zeile, die etwas löscht, verwirft, zurücknimmt oder zurücksetzt, ist
rot dargestellt.

Jede Zeile eines Kontextmenüs und jede Schaltfläche eines Panels ist auch ein Befehl,
daher erreicht die Palette sie, und Sie können ihr unter
[Befehle neu belegen](#rebinding-commands) eine Taste geben. Ein solcher Befehl wirkt auf das, worin
die Tastatur gerade ist: die ausgewählte Zeile, die Karte oder den aktiven Tab. Ist dort nichts,
oder steht man auf einer Zeile, deren Menü ihn nicht anbieten würde, meldet die Statusleiste das, und
nichts passiert. Der Tooltip einer Schaltfläche zeigt die Taste ihres Befehls. Für die Listen
der Einstellungsseiten und der anderen Fenster tun die **Liste**-Befehle, was das Menü einer
Zeile tut: *Liste: Öffnen*, *Liste: Kopieren*, *Liste: Umbenennen…*, *Liste: Ein- oder
ausschalten*, *Liste: Entfernen*, *Liste: Nach oben* und *Liste: Nach unten*.

Tab bewegt sich durch den Inhalt eines Fensters und überspringt die Symbolleiste, die
Leisten der Werkzeugfenster, die Kopfschaltflächen eines Werkzeugfensters und die Panel-Schaltflächen, die
auch ein Befehl ausführt; diese erreichen Sie über ihre Befehle, die Palette oder die Menüs.

## Tasten in Textfeldern

Die Bearbeitungstasten Ihrer Tastenbelegung funktionieren auch in den Textfeldern von Editora: in der Dateisuche
und jeder Auswahlliste und Abfrage, den Suchleisten des Editors, den Konsolen, dem
Terminal und den Karten der Projektkarte sowie in den Feldern von Dialogen. In der Emacs-Tastenbelegung
sind das `C-a` und `C-e`, `C-k` und `C-y` sowie `M-DEL`, das das
Wort vor dem Cursor löscht (in einem Pfad einen Ordner nach dem anderen); in den anderen Tastenbelegungen
Ctrl+V, Ctrl+X, Ctrl+C und Ctrl+Z (⌘ unter macOS). Ein Feld behält weiterhin sein eigenes
Enter, Tab und Esc.

## Debugger-Tasten

Jede Tastenbelegung belegt die Befehle des Debuggers. Die der Emacs-Tastenbelegung stehen unter
[Debuggen](/docs/debugging); außerdem startet `C-c C-d` gefolgt von
`r` neu, `v` zeigt den Wert am Cursor, `x` wertet aus, `w` fügt eine
Überwachung hinzu, `l` listet die Haltepunkte auf, `m` schaltet sie stumm, `t` aktiviert oder deaktiviert den
Haltepunkt der Cursorzeile, `1` schaltet einen temporären Haltepunkt um, `s` springt gezielt
hinein, `f` startet den Frame neu und `h` übernimmt Codeänderungen. Mit Shift
führt `C-c C-d S-u` bis zum Cursor aus, an allen Haltepunkten vorbei, `C-c C-d S-a`
hängt sich erneut an die letzte Adresse an, und in Java schaltet `C-c C-d S-m` einen Methoden-Haltepunkt
um, `C-c C-d S-w` einen Feld-Überwachungspunkt und `C-c C-d S-l` einen
[Lambda-Haltepunkt](/docs/debugging-breakpoints#lambda-breakpoints). Die anderen Tastenbelegungen haben
keine Tasten für Methoden-Haltepunkte und Feld-Überwachungspunkte.

Die Tastenbelegungen CUA und Sublime Text verwenden die Funktionstasten von VS Code:

| Taste | Aktion |
| --- | --- |
| F5 | Starten oder fortsetzen |
| Shift+F5 | Stoppen |
| Ctrl+Shift+F5 | Neu starten |
| F6 | Pausieren (nur CUA: in Sublime Text ist F6 die Rechtschreibprüfung) |
| F9 | Haltepunkt umschalten |
| Shift+F9 | Lambda-Haltepunkt umschalten (Java) |
| F10 | Überspringen |
| F11 | Hineinspringen, solange das Programm angehalten ist, sonst Vollbild |
| Shift+F11 | Heraustreten |
| Ctrl+Shift+Y | Das Fenster „Debuggen“ öffnen (⌘⇧Y unter macOS) |

Weil F11 nur hineinspringt, solange ein Programm angehalten ist, hat Vollbild in diesen beiden Tastenbelegungen
zusätzlich Ctrl+Alt+F (Ctrl+⌘F unter macOS). Die VS-Code-Tastenbelegung hat
dieselben Debugger-Tasten, wobei F11 immer Hineinspringen ist und Ctrl+Shift+D (⌘⇧D) das
Fenster „Debuggen“ öffnet. Sie hat keine Taste für Vollbild; verwenden Sie **Fenster ▸ Vollbild umschalten** oder die
Palette.

Die Tastenbelegung IntelliJ IDEA ergänzt ihre üblichen Debugger-Tasten um Ctrl+F5 Neu starten, Alt+F8 Auswerten, Ctrl+Alt+F8
Wert am Cursor anzeigen, Ctrl+Shift+F8 Haltepunkte, Ctrl+Alt+Shift+F8 Temporären
Haltepunkt umschalten (⌥⇧⌘F8 unter macOS), Ctrl+Alt+F9 Bis zum Cursor ausführen (Haltepunkte ignorieren) (⌥⌘F9
unter macOS), Shift+F7 Gezielt hineinspringen und Ctrl+F9 Codeänderungen übernehmen.

Einige Debugger-Tasten sind in jeder Tastenbelegung gleich. Während das Programm angehalten ist,
vervollständigt Ctrl+Space einen Ausdruck im Auswertungsfeld, im Fenster „Auswerten“,
in einer Überwachungsabfrage sowie in der Bedingung und der Protokollmeldung eines Haltepunkts, und das Tippen von `.`
öffnet dieselbe Liste. In den Auswertungsfeldern beginnt Shift+Enter ein Fragment aus
mehreren Zeilen, das Ctrl+Enter auswertet; die eigenen Bearbeitungstasten Ihrer Tastenbelegung funktionieren
dort ebenfalls. Alt+Klick auf einen Ausdruck im Editor wertet ihn aus
([Schnellauswertung](/docs/debugging-values#quick-evaluate)).
Im Wert-Popup von „Wert am Cursor anzeigen“ bewegen die Pfeiltasten und klappen auf,
Enter klappt eine Zeile auf oder lädt die nächste Seite, Shift+Enter fügt die Zeile den
Überwachungen hinzu, Ctrl+C (⌘C unter macOS) kopiert ihren Wert, und Esc schließt das Popup. Siehe
[Werte prüfen](/docs/debugging-values#inspecting-values).

## Java-Kürzel

Die Tastenbelegung **IntelliJ IDEA** verwendet die Kürzel von IntelliJ für die Java-Werkzeuge:

| Kürzel | Befehl |
| --- | --- |
| Alt+Enter | Schnellkorrekturen |
| Shift+F6 | Umbenennen |
| F2 / Shift+F2 | Nächstes / vorheriges Problem |
| Ctrl+F1 | Problem am Cursor zeigen |
| Alt+Insert | Generieren (Neu im Projektbaum) |
| Ctrl+O / Ctrl+I | Methoden überschreiben / implementieren |
| Ctrl+Alt+L / Ctrl+Alt+O | Formatieren / Importe organisieren |
| Ctrl+N, Ctrl+Alt+Shift+N | Zu Symbol im Arbeitsbereich springen |
| Ctrl+Alt+B / Ctrl+Shift+B | Gehe zur Implementierung / Typdefinition |
| Ctrl+H / Ctrl+Alt+H | Typ- / Aufrufhierarchie |
| Ctrl+P | Parameterinfo |
| Ctrl+Shift+I | Definition einsehen |
| Ctrl+Shift+T | Zugehörige Datei (Test ⇄ Klasse) |
| Ctrl+Alt+V / C / F / M / P / N | Variable / Konstante / Feld / Methode extrahieren, Parameter einführen, inline einsetzen |
| F6 / Ctrl+F6 | Verschieben / Signatur ändern |
| Ctrl+Alt+Shift+T | Refactoring hier |
| Ctrl+Alt+T | Umgeben mit |
| Ctrl+J | Snippet einfügen |
| Ctrl+Shift+Enter | Anweisung vervollständigen |
| Ctrl+Shift+Space | Typgerechte Vervollständigung |
| Ctrl+Alt+Left / Right | Zurück / vorwärts |
| Ctrl+Shift+F10 | Kontext am Cursor ausführen: den Test am Cursor (die Klasse oberhalb ihrer Deklaration), sonst die `main` der Klasse, sonst die Datei |
| Ctrl+U | Gehe zur Supermethode |
| Ctrl+Alt+Shift+C | Vollqualifizierten Namen kopieren („Copy Reference“ in IntelliJ) |
| Ctrl+Alt+F7 | Verwendungen suchen |
| Ctrl+Shift+= / Ctrl+Shift+- (auch auf dem Ziffernblock) | Alle Faltungen ausklappen / einklappen |

In dieser Tastenbelegung ist F2 also nicht Umbenennen (das ist Shift+F6), und Alt+Insert ist Neu nur im
Projektbaum; Neue Datei ist anderswo Ctrl+Alt+Insert. Unter macOS folgt die Tastenbelegung
der von IntelliJ: ⌘N ist Generieren im Editor und Neu im Projektbaum, Neue Datei
ist ⌃⌘N, ⌃I ist Methoden überschreiben/implementieren, ⌘J ist Snippet einfügen, ⌃⇧R führt den
Kontext am Cursor aus, ⌘U geht zur Supermethode, ⌘⇧= / ⌘⇧- klappen alle Faltungen aus und ein, und ⌘[ / ⌘] gehen zurück
und vorwärts. Der Text-Zoom behält Ctrl+= / Ctrl+- (⌘= / ⌘-). Die Befehlspalette
findet Befehle auch unter den Namen, die IntelliJ und VS Code ihnen geben: **Optimize Imports**,
**Show Context Actions**, **Reformat Code**, **Find Usages**, **Go to Test**,
**Copy Reference**, **Show Call Hierarchy**, **Find Action**, **Super Method** und weitere; vollständig
getippt, steht ein solcher Name an erster Stelle. Menüs in dieser Tastenbelegung zeigen Alt+Enter für Code-Aktionen. Die
Tastenbelegung **VS Code** belegt Ctrl+F12 Gehe zur Implementierung, Alt+F12 Definition einsehen,
Ctrl+T Zu Symbol im Arbeitsbereich springen, Shift+Alt+F Dokument formatieren, Shift+Alt+O
Importe organisieren und Ctrl+Shift+Space Signaturhilfe (⌘F12, ⌥F12, ⌘T, ⇧⌥F, ⇧⌥O
und ⇧⌘Space unter macOS). Die Tastenbelegung **CUA** hat dieselben Sprachserver-Tasten
wie VS Code: F2 Umbenennen, F12 Gehe zur Definition, Shift+F12 Referenzen suchen, Ctrl+.
Code-Aktionen (⌘. unter macOS) und Shift+Alt+F Dokument formatieren. Ctrl+Space öffnet
die Vervollständigungsliste in jeder Tastenbelegung außer Emacs, wo es die Marke setzt und
`C-M-i` oder `M-/` vervollständigt. **Sublime Text**
ergänzt Ctrl+Shift+R Zu Symbol im Arbeitsbereich springen (⌘⇧R) und Shift+Alt+F Dokument
formatieren. Die Standard-Tastenbelegung **Emacs** sammelt die Sprachserver-Befehle
unter einem Präfix `C-c l` (`C-c l a` Code-Aktionen, `C-c l g` generieren,
`C-c l t` Refactoring hier, `C-c l r` umbenennen, `C-c l f` formatieren, `C-c l o` Importe
organisieren, `C-c l e` Problem am Cursor, `C-c l u` letztes Refactoring rückgängig machen, und
weitere), `M-g s` für Zu Symbol im Arbeitsbereich springen, mit `M-g M-n` / `M-g M-p` für das nächste und vorherige Problem und `M-,` /
`C-M-,` für zurück und vorwärts. Jede Tastenbelegung belegt Zurück und Vorwärts. Die
Seite [Tastenkürzel](/keybindings) listet sie alle auf.

## Befehle neu belegen

Die Seite **Einstellungen → Tastenbelegungen** listet jeden Befehl mit seinem aktuellen Kürzel auf.
**Hilfe → Tastenkürzel** (`help.keyboardShortcuts`, *Tastenkürzel*
in der Palette) öffnet sie von überall. Klicken Sie auf eine Zeile, oder gehen Sie mit den
Pfeiltasten zu ihr und drücken Sie Enter, um ihre Schaltflächen anzuzeigen:

- **Aufnehmen** nimmt ein neues Kürzel auf. Folgen aus mehreren Tasten wie `C-x C-s` funktionieren.
  Das Feld zeigt das Kürzel in der Schreibweise der aktiven Tastenbelegung (`Ctrl+Shift+K`,
  `⇧⌘K` oder `C-S-k` in der Emacs-Tastenbelegung), ebenso die Rückfrage bei einem
  kollidierenden Kürzel und die Meldung in der Statusleiste. Enter speichert es, Esc bricht ab.
- **Zurücksetzen** stellt das Standardkürzel dieses Befehls wieder her. Hat ein anderer Befehl
  dieses Kürzel übernommen, fragt Editora zuerst, weil der andere Befehl es verliert.
- **Entfernen** hebt die Belegung des Befehls auf. Delete oder Backspace auf einer Zeile tut dasselbe.
  Eine Belegung, die Sie entfernt oder zurückgesetzt haben, holen Sie mit
  [Bearbeiten: Letztes Entfernen rückgängig machen](/docs/undo-history#undo-last-removal) zurück.
- **Alle Tastenkürzel zurücksetzen** löscht jede Anpassung der verwendeten Tastenbelegung. Anpassungen,
  die unter einer anderen Tastenbelegung gemacht wurden, bleiben bei dieser Tastenbelegung.

Ein Kürzel kann nicht mit einer Taste beginnen, die ein Zeichen tippt, etwa einem Buchstaben, einer
Ziffer, einem Satzzeichen oder Space ohne einen anderen Modifikator als Shift. Belegt würde diese Taste
den Befehl überall ausführen, wo Sie tippen, daher lehnt Editora sie ab und bittet Sie,
Ctrl, Alt oder einen anderen Modifikator hinzuzufügen. Kollidiert ein neues Kürzel mit bestehenden
Belegungen, listet Editora sie auf und fragt, bevor es das Kürzel belegt.

![Die Einstellungen auf der Seite „Tastenbelegungen“: das Menü der Tastenbelegung auf Emacs gestellt, darunter eine filterbare Liste aller Befehle mit ihrem Kürzel oder „Nicht zugewiesen“](/screenshots/docs/settings-keymaps.png "Einstellungen → Tastenbelegungen: Wählen Sie eine Tastenbelegung, und belegen Sie dann jeden Befehl in der Liste darunter neu.")

Das Feld **Befehle filtern…** findet jedes Wort, das Sie tippen, in beliebiger Reihenfolge, daher
findet `save file` den Befehl **Datei: Speichern**. Sie können auch ein Kürzel in beliebiger Schreibweise tippen:
`Ctrl+S`, `C-s`, `⇧⌘S` oder eine Folge wie `Ctrl+K Ctrl+W` listet die Befehle auf
diesem Kürzel auf, so geschrieben, wie die aktive Tastenbelegung es schreibt.

Änderungen gelten sofort in allen Fenstern. Ihre Anpassungen werden in
`settings.json` gespeichert (der Name `keymap` plus Einträge pro Befehl) und liegen über
der aktiven Tastenbelegung, sodass Sie nur speichern, was Sie ändern. Anpassungen gelten **pro
Tastenbelegung**: Ein Wechsel der Tastenbelegung hebt keine unbeteiligten Tasten auf, und beim Zurückwechseln
kehren die Neubelegungen zurück, die Sie dort gemacht haben. Tastenkürzel von Befehlen, die keine Tastenbelegung
standardmäßig belegt (gespeicherte Makros, externe Werkzeuge und Ausführungskonfigurationen), folgen Ihnen
stattdessen in die neue Tastenbelegung. Wenn die neue Tastenbelegung dieses Kürzel schon verwendet oder das
Kürzel mit einem ihrer Kürzel kollidieren würde, bleibt das Tastenkürzel bei der Tastenbelegung, in der es
angelegt wurde, und kehrt zurück, wenn Sie zurückwechseln.

Ihre Anpassungen sind **ein Satz für jedes Betriebssystem**. In einer Tastenbelegung mit einer
macOS-Form (CUA, VS Code, IntelliJ IDEA und Sublime Text) wird ein Kürzel, das Sie
mit Ctrl aufnehmen, auf einem Mac mit ⌘ verwendet, und ein auf einem Mac mit ⌘ aufgenommenes Kürzel wird
unter Windows und Linux mit Ctrl verwendet. Die Kürzel der Emacs-Tastenbelegung sind
überall gleich. Ein Kürzel, das nur ein Mac tippen kann (die Control-Taste in einer Tastenbelegung, die
⌘ dorthin legt, wo die anderen Ctrl haben, oder ⌘ in der Emacs-Tastenbelegung), bleibt dem Mac vorbehalten,
und Windows und Linux behalten das Kürzel, das sie für diesen Befehl hatten.
Die [Einstellungssynchronisierung](/docs/settings-sync#shortcuts) kann Ihre Anpassungen, für
jede Tastenbelegung, auf Ihre anderen Computer übertragen; welche Tastenbelegung jeder verwendet, bleibt
seine eigene Sache.

## Die Referenzseiten

- Die Seite [Befehle](/commands) listet jeden Befehl nach Bereich gruppiert auf, mit seiner
  Beschreibung und dem Standardkürzel pro Tastenbelegung.
- Die Seite [Tastenkürzel](/keybindings) zeigt die Belegungen jeder Tastenbelegung nach
  Bereich gruppiert, mit einem Tab pro Tastenbelegung.

## Vim-Modus

Der [Vim-Modus](/docs/vim) (Alpha) ist keine sechste Tastenbelegung, sondern eine Ebene über der, die Sie
wählen: Vim nimmt sich die Tasten, die es braucht, und die Kürzel der Tastenbelegung erledigen alles andere.
**Einstellungen → Tastenbelegungen → Vim** schaltet ihn ein und legt fest, welche Control-Tasten an Vim
und welche an die Tastenbelegung gehen.
