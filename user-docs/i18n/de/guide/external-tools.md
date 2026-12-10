---
title: Externe Werkzeuge
description: "Eigene CLI-Befehle anlegen und auf der aktuellen Datei oder dem aktuellen Puffer ausführen, mit Makros, Eingabe über stdin und flexibler Ausgabe."
source: 9aa8961caeef
---

Legen Sie Ihre eigenen Kommandozeilenwerkzeuge unter **Einstellungen → Externe Werkzeuge** an und führen Sie sie
auf der aktuellen Datei oder dem aktuellen Puffer aus, wie in IntelliJ. Die Funktion ist standardmäßig verfügbar (die
Liste ist leer, bis Sie ein Werkzeug hinzufügen) und im **Einfachen UI-Modus** ausgeschaltet.

Die Seite listet links Ihre Werkzeuge und rechts die Felder des ausgewählten Werkzeugs:
**Name**, **Befehl** (mit **Durchsuchen…**), **Argumente**, **Arbeitsverzeichnis**
(mit **Durchsuchen…**; leer bedeutet das Verzeichnis der Datei), **Standardeingabe**,
**Ausgabe** und einen Schalter **Aktiviert**. Änderungen gelten sofort:
ein Feld, wenn Sie Enter drücken, es verlassen oder die Einstellungen schließen, die Listen und
der Schalter auf der Stelle. Es gibt keine Schaltfläche zum Speichern. **Entfernen** fragt zuerst nach („Name“ löschen?),
mit Abbrechen als Standard, und entfernt das Tastenkürzel des Werkzeugs. Beim Umbenennen eines
Werkzeugs bleibt sein Tastenkürzel erhalten. Ein Name, der denselben Befehl ergäbe wie der eines anderen
Werkzeugs, wird abgelehnt.

![Die Einstellungen auf der Seite Externe Werkzeuge mit einem Werkzeug, Prettier: Befehl npx, Argumente prettier --write $FilePath$, ein leeres Arbeitsverzeichnis, Standardeingabe Keine, Ausgabe In Konsole anzeigen und Aktiviert an, darunter die Liste der Makros](/screenshots/docs/settings-external-tools.png "Ein Werkzeug, das Prettier auf der aktuellen Datei ausführt.")

## Makros

Befehl und Argumente eines Werkzeugs erweitern `$Name$`-Makros aus der aktiven Datei:

| Makro | Wert |
| --- | --- |
| `$FilePath$` | Vollständiger Pfad der Datei |
| `$FileDir$` | Das Verzeichnis der Datei |
| `$FileName$` | Der Dateiname |
| `$FileNameWithoutExtension$` | Der Dateiname ohne Erweiterung |
| `$SelectedText$` | Die aktuelle Auswahl |
| `$LineNumber$` / `$ColumnNumber$` | Cursorposition |
| `$ProjectFileDir$` | Das Stammverzeichnis des Projekts |

## Eingabe und Ausgabe

Ein Werkzeug kann die **Auswahl** oder den **gesamten Puffer** an die Standardeingabe (stdin) des Befehls
weiterleiten. Dann legt es fest, was mit der Ausgabe geschieht:

- sie in einem schreibgeschützten Werkzeugfenster als **Konsole** anzeigen,
- **die Auswahl ersetzen**,
- **den gesamten Puffer ersetzen** (rückgängig machbar) oder
- **am Cursor einfügen**.

Das deckt beides ab: „einen Befehl ausführen und die Ausgabe lesen“ und Textumwandlungen mit
Filtern wie `jq`, `sort` oder `sed`.

**Auswahl ersetzen** ersetzt den Text, der beim Start des Werkzeugs ausgewählt war,
ganz gleich, wohin Cursor oder Auswahl sich bewegt haben, wenn es fertig ist.
In einer [großen Datei ohne Rückgängig](/docs/undo-history#files-without-undo) wird der
Text der Datei in der Local History gespeichert, bevor die Ausgabe eines Werkzeugs etwas davon
ersetzt.

## Ausführen

Jedes Werkzeug, das Sie anlegen, wird ein eigener Befehl in der Palette (unter
[Einstellungen → Tastenbelegungen](/docs/keymaps) auf eine Taste legbar). Außerdem gibt es **Externe Werkzeuge: Ausführen…**
(`externalTool.run`, eine Auswahl) und **Letztes erneut ausführen** (`externalTool.rerunLast`).
Werkzeuge laufen außerhalb des UI-Threads, ein Werkzeug, das nach 2 Minuten noch läuft, wird gestoppt,
und Konsolenausgabe erscheint im
Werkzeugfenster Externe Werkzeuge (`tool.externalTools`). Ein Werkzeug, das in die
Konsole schreibt, öffnet sie beim Start, mit einem Ladekreisel, der sich dreht, bis das Werkzeug endet; bei einem
Werkzeug, das in den Editor schreibt, dreht sich stattdessen der Kreisel in der Kopfzeile von Externe Werkzeuge.
Auf einer Datei in einem [entfernten Ordner](/docs/remote) läuft ein Werkzeug auf dem Host dieser Datei,
über dieselbe SSH-Verbindung: `$FilePath$`, `$FileDir$` und `$ProjectFileDir$`
sind die Pfade des Hosts, und ein **Arbeitsverzeichnis**, das Sie festlegen, ist ein Ordner auf dem
Host. Dafür muss *Befehle auf dem entfernten Host ausführen* eingeschaltet sein; ist es aus, meldet die Statuszeile
das, und nichts läuft.
Dasselbe gilt für ein lokales Projekt, dessen Werkzeuge
[in einem Container](/docs/remote#tools-in-a-container) oder
[in WSL](/docs/remote#tools-in-wsl-windows) laufen: Ein Werkzeug läuft dort, mit den Pfaden
dieses Containers oder dieser Distribution, sodass ein Werkzeug, das ein Programm auf diesem
Rechner öffnet (`open`, `code`, `explorer.exe`), dort nicht gefunden wird. Bis Sie
diesen Container oder diese Distribution zulassen, oder wenn der Schalter aus ist, laufen Werkzeuge hier.
