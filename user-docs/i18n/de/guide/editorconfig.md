---
title: EditorConfig
description: "Editora beachtet die .editorconfig eines Projekts für Einrückung, Zeilenenden, Zeichensatz und Korrekturen beim Speichern."
source: ec6f2e534037
---

Editora liest die [`.editorconfig`](https://editorconfig.org) eines Projekts, damit Ihre
Dateien den Konventionen des Projekts folgen, ohne dass Sie jede Datei einzeln einstellen müssen. Das ist **standardmäßig
an**; schalten Sie es unter **Einstellungen → Editor → Einrückung** oder mit *Ansicht:
EditorConfig-Unterstützung umschalten* um.

## So funktioniert die Auflösung

Wenn Sie eine Datei öffnen, sucht Editora die nächstgelegene `.editorconfig`, indem es den
Verzeichnisbaum nach oben durchläuft, bis es auf eine Datei mit `root = true` trifft. Nähere Verzeichnisse gewinnen,
sodass eine verschachtelte Konfiguration eine übergeordnete überschreibt.

Eine Datei auf einem [entfernten Host](/docs/remote) folgt den `.editorconfig`-Dateien über
ihr auf diesem Host. Jeder Ordner kostet ein oder zwei Roundtrips, daher wird, was dort gelesen wurde,
eine Minute lang aufbewahrt: Eine Konfiguration, die auf dem Host von etwas anderem geändert wurde, erreicht die
geöffneten Dateien innerhalb dieser Minute, und eine, die Sie in Editora speichern, erreicht sie sofort.

## Unterstützte Schlüssel

| Schlüssel | Wirkung |
| --- | --- |
| `indent_style`, `indent_size`, `tab_width` | Einrückung durch Tab und Enter sowie die Einrückung [neuer Dateien aus Vorlagen](/docs/snippets-templates#file-templates) |
| `end_of_line` | LF / CRLF / CR, beim Speichern unverändert beibehalten |
| `charset` | utf-8, utf-8-bom, latin1, utf-16le/be, beim Lesen und Speichern unverändert beibehalten |
| `max_line_length` | Setzt das erste Lineal; `off` blendet alle aus |
| `trim_trailing_whitespace` | Beim Speichern kürzen |
| `insert_final_newline` | Beim Speichern einen abschließenden Zeilenumbruch sicherstellen |

Die Korrekturen beim Speichern (Kürzen, abschließender Zeilenumbruch) und das Beibehalten der Kodierung greifen, wenn
die Datei geschrieben wird, sodass das, was auf dem Datenträger steht, der Konfiguration entspricht.

Wenn eine `charset`-Regel dazu führt, dass beim Speichern die Datei in einer anderen Kodierung geschrieben wird, oder
wenn sie ihre Byte-Order-Mark hinzufügt oder entfernt, sagt die Speichermeldung in der Statusleiste
das: Sie nennt die alte Kodierung, die neue und die `charset`-Regel, die die
Änderung verursacht hat. Sie sagt es auch, wenn `insert_final_newline = false` abschließende
Zeilenumbrüche weggelassen hat.

Eine Kodierung, die Sie selbst mit *Puffer: Mit Kodierung erneut öffnen…* oder *Puffer:
Mit Kodierung speichern…* wählen, hat Vorrang vor `charset`: Editora liest und schreibt diese Datei in
Ihrer Wahl und merkt sie sich für die Datei. Siehe
[Dateikodierungen](/docs/workspace#file-encodings).

### Lineale und max_line_length

Ein `max_line_length` ersetzt nur das **erste**
[Lineal](/docs/editing#whitespace-and-the-column-ruler), sodass die anderen bleiben, wo
Sie sie hingesetzt haben (sind keine Lineale gesetzt, fügt es eines hinzu), und `max_line_length = off`
blendet sie alle für die Dateien aus, die die Regel abdeckt.

![Eine Datei notes.txt in einem Ordner, dessen .editorconfig für Textdateien max_line_length = 40 und end_of_line = crlf setzt: Das Lineal steht bei Spalte 40, und die Statusleiste zeigt EditorConfig und CRLF](/screenshots/docs/editorconfig.png "Ein max_line_length von 40 verschiebt das erste Lineal auf Spalte 40; die Statusleiste zeigt, dass die Datei einer .editorconfig folgt, und ihre CRLF-Zeilenenden.")

## Dateien mit gemischten Zeilenenden

Eine Datei, die mehr als eine Art von Zeilenende verwendet (etwa eine CRLF-Datei mit ein paar reinen
LF-Zeilen), wird in der Statusleiste als **Gemischt** angezeigt, mit ihrem überwiegenden
Zeilenende in Klammern: „Gemischt (LF)“. Das gilt mit oder ohne
`.editorconfig`.

- **Speichern ohne Bearbeitung schreibt die Datei Byte für Byte zurück.** Nichts
  wird vereinheitlicht.
- **Speichern nach einer Bearbeitung** schreibt in jeder Zeile das überwiegende Zeilenende. Die Statusleiste
  sagt das, und die Bytes, die die Datei vorher hatte, werden zuerst nach
  `line-ending-originals/` im [Konfigurationsordner](/docs/configuration) kopiert, der
  die letzten 30 aufbewahrt.
- Enthält die Datei außerdem **Binärdaten**, würde das Umschreiben ihrer Zeilenumbrüche
  diese Daten ändern, daher fragt das Speichern zuerst nach (**Neu schreiben und speichern**).

## Shell-Skripte

Bash kann kein Skript mit Windows-Zeilenenden (CRLF) ausführen, und eine UTF-8-Byte-Order-Mark
(BOM) am Anfang eines Skripts verdeckt dessen `#!`-Zeile und wird
Teil des ersten Befehls. Deshalb gelten für Shell-Skripte zwei besondere Regeln:

- **Ein Shell-Skript behält LF und keine BOM.** In einem Shell-Puffer werden eine
  `end_of_line = crlf`-Regel (oder `cr`) und eine `charset = utf-8-bom`-Regel nicht
  angewendet, weder beim Öffnen noch beim Speichern. Jede andere Regel gilt weiterhin. Neue Shell-Dateien
  aus [Vorlagen und Datei: Neue Datei nach Typ…](/docs/snippets-templates) werden
  ebenfalls mit LF geschrieben.
- **Ein Hinweis bietet an, ein Skript zu reparieren, das sie hat.** Wenn ein Shell-Skript
  mit CRLF-Zeilenenden oder einer BOM geöffnet wird, sagt eine Leiste über dem Editor das, mit
  **In LF umwandeln** (oder **BOM entfernen**) und **So lassen**. Die Aktion wandelt
  den Puffer in LF ohne BOM um, und das nächste Speichern schreibt ihn. Über den Hinweis wird
  bei jedem Laden der Datei neu entschieden, daher verschwindet er, sobald die Datei
  repariert ist.

Andere Dateien mit CRLF-Zeilenenden sind nicht betroffen. Um eine beliebige Datei von
Hand umzuwandeln, verwenden Sie **Puffer: Zeilenenden umwandeln (LF/CRLF)…**
(`buffer.convertLineEndings`).

## Ohne .editorconfig

Die Einrückungseinheit wird normalerweise pro Datei ermittelt. Sie können sie mit einer globalen
Einstellung **Einrückungsstil** (Aus Datei erkennen / Leerzeichen / Tabulatoren) unter **Einstellungen → Editor →
Einrückung** erzwingen, oder
mit dem Befehl *Editor: Einrückungsstil festlegen…*. Ist eine `.editorconfig` vorhanden, hat ihr
`indent_style` Vorrang vor der globalen Einstellung.

Der Befehl *EditorConfig: Aktive Datei öffnen* (`editorConfig.openActive`, auch das
EditorConfig-Segment der Statusleiste) öffnet die `.editorconfig`, die für die aktuelle
Datei gilt.
