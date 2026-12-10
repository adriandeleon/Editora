---
title: TODO-Hervorhebung
description: "TODO, FIXME und eigene reguläre Ausdrücke im Editor hervorheben und in einem Werkzeugfenster sammeln."
source: 1b34f6e98c1a
---

Editora hebt **TODO-/FIXME-artige Muster** überall hervor, wo sie vorkommen,
wie in IntelliJ, und sammelt sie in einem Werkzeugfenster **TODO**. Die Funktion ist standardmäßig eingeschaltet.

![Eine Java-Datei mit hervorgehobenen TODO-Kommentaren im Editor und darunter das TODO-Werkzeugfenster, nach Datei gruppiert](/screenshots/features/todo-highlighting.png "TODO-Kommentare, im Editor hervorgehoben und im TODO-Werkzeugfenster gesammelt.")

## Im Editor und im Werkzeugfenster

- Treffer werden im Text hervorgehoben und im Werkzeugfenster **TODO**
  (`tool.todo`, `M-g o`) aufgelistet, nach Datei gruppiert. Ein Doppelklick auf ein Ergebnis springt dorthin.
- In einem Projektfenster durchsucht das Werkzeugfenster den Baum des Projekts sowie alle geöffneten
  Dateien außerhalb davon. Es überspringt, was `.gitignore` ausschließt, und jeden
  Ordner `node_modules`, solange **.gitignore-Dateien und -Ordner von der Suche
  ausschließen** eingeschaltet ist (Einstellungen → Suche).
- Im Fenster **Kein Projekt** listet das Werkzeugfenster nur den aktuellen Tab auf und
  hält beim Bearbeiten mit. Es ist ausgeblendet, samt Seitenleisten-Schaltfläche, solange der Tab
  keine TODOs enthält; eine ungespeicherte neue Datei gilt als ohne TODOs. War es geöffnet, als
  es ausgeblendet wurde, kehrt es beim nächsten Tab oder der nächsten Bearbeitung mit TODOs zurück.
- Treffer erscheinen außerdem als **Übersichtsstreifen** über der Bildlaufleiste und am Rand der
  Minimap, jeweils in der Farbe ihres Musters. Ein Klick auf einen Streifen springt dorthin, Darüberfahren zeigt
  die Zeile.

## Muster

Die Muster richten Sie unter **Einstellungen → TODO → TODO-Hervorhebung** ein. Jede Zeile hat
ein Kontrollkästchen zum Aktivieren, einen Namen, einen regulären Ausdruck, eine Farbauswahl, **Aa** (Groß-/Kleinschreibung beachten) und eine
Schaltfläche zum Entfernen. Sechs sind vorgegeben, jedes in seiner eigenen Farbe: **TODO**,
**FIXME**, **HACK**, **NOTE**, **XXX** und **DONE**. Schnell eines hinzufügen können Sie aus der
Palette mit **TODO: Muster hinzufügen…** (`todo.addPattern`).

- **Muster hinzufügen** fügt eine leere Zeile ein, mit dem Cursor im Namen. Tippen Sie einen Namen
  wie `BUG`, und der reguläre Ausdruck wird zu `\bBUG\b` ergänzt, also der Name als ganzes Wort.
  Solange der reguläre Ausdruck noch der des Namens ist, ändert ihn ein Umbenennen des Musters mit;
  einen selbst geschriebenen regulären Ausdruck lässt es unverändert.
- Eine Zeile braucht einen Namen und einen regulären Ausdruck. Ein leerer Name, ein leerer regulärer Ausdruck oder ein regulärer Ausdruck, der
  ungültig ist, färbt das Feld rot, mit dem Grund im Tooltip, und wird erst
  gespeichert, wenn Sie ihn beheben.
- Die Schaltfläche zum Entfernen fragt nach, bevor sie ein Muster löscht; **Abbrechen** ist die
  Vorgabe.

## Strukturierte TODOs

Ein Treffer kann nach seinem Schlüsselwort ein Tag und eine Priorität tragen:

```
// TODO [auth] (high) fix token refresh
```

Die Form ist `KEYWORD [tag] (priority) description`. Nur das Schlüsselwort ist
Pflicht; Tag und Priorität sind optional und stehen in dieser Reihenfolge. Ein Doppelpunkt
direkt nach dem Schlüsselwort ist erlaubt (`TODO: fix it`). Die Priorität ist eine von
`critical`, `high`, `medium` oder `low`, in beliebiger Groß- und Kleinschreibung. Jeder Teil bekommt seine
eigene Farbe, festgelegt unter **Einstellungen → TODO → TODO-Teilfarben** oder mit
`todo.setPartColor`.

Die Auswahl **Gruppieren nach** im Werkzeugfenster gruppiert Treffer nach **Datei**,
**Priorität**, **Tag** oder **Schlüsselwort**. Ein Rechtsklick auf einen Treffer bearbeitet ihn in Ihrem
Quelltext: **Als erledigt markieren** schreibt sein Schlüsselwort zu `DONE` um (**Wieder öffnen** macht das rückgängig),
**Priorität** setzt oder entfernt die Priorität, und **Beschreibung bearbeiten…** ändert den
Text. Dieselben Aktionen wirken aus der Palette auf den ausgewählten Treffer:
`todo.markSelectedDone`, `todo.reopenSelected`, `todo.setSelectedPriority` und
`todo.editSelectedDescription`.

## Befehle

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Das TODO-Werkzeugfenster ein- und ausblenden | `tool.todo` | `M-g o` |
| Die Suche aktualisieren | `todo.refresh` | (Palette) |
| Ein Muster hinzufügen | `todo.addPattern` | (Palette) |
| Nächstes / vorheriges TODO | `todo.next` / `todo.previous` | `M-g ]` / `M-g [` |
| Eine Teilfarbe festlegen | `todo.setPartColor` | (Palette) |

Die Hervorhebung läuft außerhalb des UI-Threads und verzögert, und die Projektsuche ist
träge (nur wenn das Werkzeugfenster offen ist oder aktualisiert wird), daher bleibt sie günstig.
Ohne Projekt melden `tool.todo` und `todo.refresh` auf einem Tab ohne TODOs das
in der Statusleiste, statt ein leeres Fenster zu öffnen. Mit
*Ansicht: TODO-Hervorhebung umschalten* schalten Sie die Funktion aus.
