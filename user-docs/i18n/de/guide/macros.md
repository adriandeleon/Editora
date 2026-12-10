---
title: Tastaturmakros
description: "Eine Folge von Bearbeitungen aufzeichnen und abspielen, Makros benennen und speichern und Tasten zuweisen."
source: 93c381730e3f
---

Editora zeichnet **Tastaturmakros** im Stil von Emacs auf und spielt sie ab. Die Aufzeichnung erfasst
den getreuen, verzahnten Strom aus aufgerufenen Befehlen und wörtlich getipptem Text, und
das Abspielen gibt genau diese Folge wieder, sodass abgespieltes Tippen dieselben
Hilfen für automatisches Schließen und Einrücken durchläuft wie Tippen von Hand.

## Aufzeichnen und abspielen

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Aufzeichnung starten | `macro.startRecording` | `F3` |
| Aufzeichnung beenden | `macro.stopRecording` | `F4` |
| Aufzeichnung starten oder beenden | `macro.toggleRecording` | (Palette) |
| Aufzeichnung abbrechen | `macro.cancelRecording` | (Palette) |
| Letztes Makro abspielen | `macro.replayLast` | `C-x e` |
| N-mal abspielen | `macro.replayLastN` | (Palette) |

Die anderen Tastenbelegungen belegen standardmäßig weniger: **Ctrl+Shift+R** startet oder
beendet eine Aufzeichnung in der CUA-Tastenbelegung, und **Ctrl+Shift+Q** spielt das letzte Makro
in der Tastenbelegung Sublime Text ab. **Aufzeichnung starten**, **Aufzeichnung beenden** und
**Letztes abspielen** stehen direkt im Menü **Werkzeuge**; **Aufzeichnung abbrechen**, **Letztes
N-mal abspielen** und die Befehle für gespeicherte Makros stehen in seinem Untermenü **Makros**. Jeder
Makrobefehl ist in der Befehlspalette und kann unter
[Einstellungen → Tastenbelegungen](/docs/keymaps) eine Taste erhalten.

Während Sie aufzeichnen, zeigt die Statusleiste **● REC**; klicken Sie darauf, um zu beenden. **Esc** (oder
`C-g` in der Emacs-Tastenbelegung) bricht die Aufzeichnung ab, wenn der Fokus im Dokument liegt, und
behält das vorherige Makro. Eine Aufzeichnung ohne Inhalt lässt das
vorherige Makro ebenfalls bestehen.

### Was aufgezeichnet wird

- Befehle, die Sie aufrufen, per Taste, Menü oder Palette.
- Text, den Sie tippen, auch Tippen an mehreren Cursorn und Text aus einer
  Eingabemethode.
- Tasten, die etwas auslösen statt zu tippen: Enter, Tab, Shift+Tab, Backspace, die Pfeiltasten,
  Escape. Sie werden über denselben Weg abgespielt wie die Taste, sodass ein abgespieltes Tab
  ein Snippet erweitert oder genau so einrückt wie von Hand.
- **Eingabefelder.** Text und Tasten, die in die Suchleiste, ein eingeblendetes Eingabefeld oder ein
  Auswahlfenster getippt werden, werden aufgezeichnet und in dieses Eingabefeld abgespielt. Die Aufzeichnung von `C-s`, `foo`,
  Enter, Esc wird als Suche nach *foo* abgespielt. Esc in einem Eingabefeld schließt das
  Eingabefeld und wird aufgezeichnet; es bricht die Aufzeichnung nicht ab.
- Ein numerisches Präfix: `C-u 5` gefolgt von einer Taste wird so aufgezeichnet, wie es getippt wurde.

Mausklicks werden nicht aufgezeichnet, bewegen Sie den Cursor also mit der Tastatur. Ein Befehl,
der einen blockierenden Dialog öffnet, lässt sich nicht als Skript ablaufen: Was Sie im Dialog tun, wird
nicht aufgezeichnet, und beim Abspielen wartet das Makro an diesem Schritt auf Sie. In beiden Fällen erscheint während der Aufzeichnung ein Hinweis in
der Statusleiste.

![Shelf.java während einer Makroaufzeichnung: ein gerade am Zeilenende getippter Kommentar, Makro wird aufgezeichnet… links in der Statusleiste und ein roter REC-Chip rechts darin](/screenshots/docs/macro-recording.png "Während Sie aufzeichnen, zeigt die Statusleiste REC; klicken Sie darauf, um zu beenden.")

### Abspielen

Ein Abspielen ist **ein Rückgängig-Schritt**, und ebenso ein Abspielen mit Anzahl: Ein einziges Rückgängig
nimmt alles zurück, was es getan hat. Geben Sie eine Anzahl mit **Makro: Letztes N-mal abspielen**
oder mit einem Präfixargument (`C-u 50 C-x e`) an; die Anzahl ist auf 10.000 begrenzt.

Ein langes Abspielen läuft in Abschnitten, damit das Fenster reaktionsfähig bleibt. Die Statusleiste
zeigt den Fortschritt (*Makro wird abgespielt… 120 von 500*), und **Esc** hält es an. Wenn
Schritte nicht ausgeführt werden konnten, sagt die Statusleiste, warum: Tippen wird in einem schreibgeschützten
Puffer übersprungen, und ein Schritt, dessen Befehl nicht existiert, wird übersprungen und genannt.

## Speichern und wiederverwenden

| Aktion | Befehl |
| --- | --- |
| Das letzte Makro benennen und speichern | `macro.nameAndSave` |
| Ein gespeichertes Makro ausführen | `macro.runSaved` |
| Ein gespeichertes Makro löschen | `macro.deleteSaved` |

![Das Eingabefeld Makro: Letztes benennen und speichern über dem Editor, mit dem eingetippten Namen mark-reviewed, den Schaltflächen Abbrechen und Speichern und Makro aufgezeichnet (2 Schritte) in der Statusleiste](/screenshots/docs/macro-save.png "Letztes benennen und speichern bewahrt die Aufzeichnung unter einem Namen auf, den Sie später ausführen können.")

Gespeicherte Makros bleiben über Sitzungen hinweg erhalten (in `macros.json` in Ihrem
[Konfigurationsordner](/docs/configuration)). Jedes gespeicherte Makro wird zu einem eigenen Befehl in der Palette,
aufgeführt als **Makro: ‹Name›**, sodass Sie es unter
[Einstellungen → Tastenbelegungen](/docs/keymaps) wie jeden anderen Befehl **an ein Tastenkürzel binden** können. Beim Speichern unter einem Namen,
der bereits vergeben ist, wird vor dem Ersetzen nachgefragt, und das Löschen eines gespeicherten Makros fragt
zuerst nach und entfernt sein Tastenkürzel.

**Einstellungen → Makros** listet Ihre gespeicherten Makros auf; dort können Sie eines umbenennen, seine
Schritte bearbeiten, es löschen oder ihm ein Tastenkürzel zuweisen. Schritte werden nach Art bearbeitet: ein
Befehlsschritt mit einer Befehlsauswahl, ein Textschritt als mehrzeiliger Text und ein Tastenschritt
durch Drücken der Taste. Jede Taste kann ein Tastenschritt sein, auch Tab, Enter und Esc:
In diesem Feld wird Esc aufgezeichnet und schließt die Einstellungen nicht. Ein Schritt kann
als in ein Eingabefeld statt ins Dokument getippt markiert werden. **Nach oben** und
**Nach unten** ordnen den ausgewählten Schritt neu, und **Schritt entfernen** löscht ihn.

Ihre Änderungen gelten, wenn Sie auf **Speichern** klicken, zu einem anderen Makro wechseln oder die
Einstellungen schließen; **Zurücksetzen** verwirft sie. Zwei Makros können keinen gemeinsamen Namen haben: Die Seite sagt
das schon beim Tippen, und das Makro behält seinen alten Namen. **Makro löschen** fragt zuerst nach,
mit Abbrechen als Standardantwort. In der Zeile **Tastenkürzel** legt **Aufnehmen** das
Tastenkürzel des Makros fest, und **Entfernen** nimmt es wieder weg.

Ein Makro kann ein anderes gespeichertes Makro als einen seiner Schritte ausführen. Ein Makro, das
sich selbst ausführen würde, direkt oder über ein anderes, hält mit einer Meldung an.

`macros.json` ist eine versionierte Datei (Version 2). Jedes Makro wird mit einer ID gespeichert,
auf die sich sein Tastenkürzel bezieht, sodass das Umbenennen eines Makros sein Tastenkürzel behält. Eine Datei,
die ein früheres Editora geschrieben hat, wird beim ersten Lesen migriert, und vorhandene
Tastenkürzel bleiben erhalten.

## Hinweise

Die Aufzeichnungs-Hooks sind untätig, wenn Sie nicht aufzeichnen, daher kosten sie im Leerlauf
nichts. Makros sind nicht Teil der [Einstellungssynchronisierung](/docs/settings-sync). Ihre Tastenkürzel
werden mit Ihren anderen Kürzeln synchronisiert, aber auf einem Computer, der
das Makro nicht hat, tut das Tastenkürzel nichts.
