---
title: Rückgängig-Verlauf
description: "Zu jedem kürzlichen Bearbeitungs-Checkpoint der Sitzung zurückspringen und ungespeicherte Änderungen nach einem Absturz zurückholen."
source: 23a070508669
---

Editora führt während der Bearbeitung eine **Zeitleiste von Checkpoints** für die Sitzung, einen pro
Tippphase. Sie ist feiner als der speicherbasierte
[Lokale Verlauf](/docs/local-history) und gilt nur für die Sitzung
(sie wird nicht gespeichert und ist im Modus für große Dateien und bei Dokumenten über einer
Million Zeichen aus).

![Eine Python-Datei mit dem Bereich Rückgängig-Verlauf rechts, der Checkpoints mit Zeitstempel auflistet, jeweils mit der Zeile, die er betroffen hat](/screenshots/features/undo-history.png "Der Bereich Rückgängig-Verlauf: ein Checkpoint pro Tippphase.")

Bis zu **50** Checkpoints werden aufbewahrt, innerhalb eines Speicherbudgets, je nachdem, welche Grenze
zuerst erreicht wird: Eine gewöhnliche Datei bekommt alle 50, eine große behält weniger. Das Budget
teilen sich **alle geöffneten Dateien zusammen** (64 Millionen Zeichen), und die ältesten
Checkpoints fallen zuerst weg. Das Schließen eines Tabs gibt seine Checkpoints sofort frei.

Das gewöhnliche Rückgängig (**Bearbeiten: Rückgängig**, `C-/` in der Emacs-Tastenbelegung, `Ctrl+Z` in den
anderen, `Cmd+Z` unter macOS) nimmt jeweils ein Wort oder eine Zeile zurück, nicht eine ganze
Tippphase. Ein Rückgängig-Schritt endet nach Tippen, das mit einem Leerzeichen oder einem Zeilenumbruch
endet, nach dem Löschen über ein Leerzeichen hinweg und nach einer Pause von 400 Millisekunden. Ein
Einfügen, ein Snippet oder eine Formatierung ist ein eigener Schritt.

Das gewöhnliche Rückgängig ist auf dieselbe Weise begrenzt wie die Checkpoints: Ein Dokument behält bis
zu 300 Rückgängig-Schritte, und die Rückgängig-Schritte aller geöffneten Dokumente zusammen halten nicht
mehr als 64 Millionen Zeichen Text. Darüber hinaus gibt das am längsten nicht bearbeitete Dokument zuerst seine
ältesten Schritte ab, und jedes Dokument behält mindestens seinen letzten Schritt. Das Schließen
eines Tabs gibt seine Rückgängig-Schritte sofort frei.

## Das Popup (empfohlen)

`undoHistory.jump` (`M-g v` in der Emacs-Tastenbelegung) öffnet die Checkpoints des aktiven Puffers als
filterbares Popup, jeden mit einer Vorschau der Cursorzeile und dem Zeitpunkt der Aufnahme. Tippen Sie, um
zu filtern, und wählen Sie dann einen aus, um zu diesem Stand zurückzuspringen. Der Sprung ist eine einzige
Wiederherstellung, die sich rückgängig machen lässt (`edit.undo`).

![Das Popup Rückgängig-Verlauf über shelf.py: ein Filterfeld und fünf Checkpoints, die neuesten zuerst, jeweils mit der Zeile, die er betroffen hat, und der Uhrzeit, zu der er aufgenommen wurde](/screenshots/docs/undo-history-popup.png "Das Popup Rückgängig-Verlauf: Wählen Sie einen Checkpoint, um zu ihm zurückzukehren.")

## Das Werkzeugfenster

Das Werkzeugfenster **Rückgängig-Verlauf** (`M-g u`) zeigt dieselbe Zeitleiste; ein Doppelklick
oder Enter auf einem Checkpoint springt zurück. Das Kontextmenü eines Checkpoints (oder die
Menütaste oder Shift+F10) enthält **Diesen Stand wiederherstellen**, was auch der Befehl
**Rückgängig-Verlauf: Diesen Stand wiederherstellen** (`undoHistory.restoreSelected`) ist. Seine Schaltfläche in der Seitenleiste ist standardmäßig aus
(das Popup ist der wichtigste Einstieg); aktivieren Sie sie unter **Einstellungen → Werkzeugfenster**
oder mit `tool.undoHistory`.

## Dateien ohne Rückgängig

Eine Datei mit 200.000 Zeilen oder mehr (oder 16 MB oder mehr) oder eine mit einer Zeile von einer Million Zeichen oder mehr öffnet sich im
[Ansichtsmodus](/docs/editing#read-only-and-view-mode) und, sobald Sie die Bearbeitung aktivieren, im
[Modus für große Dateien](/docs/troubleshooting#performance), der überhaupt keine Rückgängig-Schritte
aufbewahrt. Tippen lässt sich dort nicht rückgängig machen. Eine **Massenbearbeitung** wird anders behandelt,
weil sie Text ändert, den Sie gerade nicht sehen: Ersetzen in Dateien, eine Zeilenumwandlung,
die Ausgabe eines externen Werkzeugs, eine Umformulierung durch die KI, eine Bearbeitung durch den KI-Agenten,
den MCP-Server oder ein Plug-in, eine Bearbeitung durch den Sprachserver und das Übernehmen einer Änderung aus
einem Diff.

Vor einer solchen Bearbeitung speichert Editora den aktuellen Text der Datei, ungespeicherte Änderungen
eingeschlossen, im [Lokalen Verlauf](/docs/local-history) als
Revision mit der Bezeichnung „Vor ‹Vorgang› (kein Rückgängig)“, und die Statusleiste sagt, wo
die Kopie liegt. Die Bearbeitung wartet einen Moment, bis die Kopie den Datenträger erreicht hat. Wenn die
Kopie nicht angelegt werden kann (der Lokale Verlauf ist aus, die Datei ist unbenannt, eine entfernte Datei oder
verschlüsselt, oder das Schreiben schlägt fehl oder wird nicht rechtzeitig fertig), wird die Bearbeitung **nicht
angewendet**, und die Statusleiste sagt, warum.

## Wiederherstellung nach einem Absturz

Rückgängig-Schritte und Checkpoints liegen im Arbeitsspeicher. Um ungespeicherten Text vor einem
Absturz zu schützen, hält Editora außerdem eine **Wiederherstellungskopie** jedes Tabs mit
ungespeicherten Änderungen auf dem Datenträger vor, unbenannte Puffer eingeschlossen, in jedem Fenster. Die Kopien liegen im
Ordner `recovery/` des [Konfigurationsordners](/docs/configuration).

Eine Kopie wird innerhalb von ein oder zwei Sekunden nach einer Tipppause geschrieben, und mindestens
alle zehn Sekunden, solange Sie weitertippen; sehr große Dokumente werden seltener
kopiert. Sie wird entfernt, wenn Sie die Datei speichern, sie zurücksetzen, sie wieder auf ihren
gespeicherten Text zurückbearbeiten oder den Tab schließen. Ein normales Beenden hinterlässt keine.
[Verschlüsselte Dateien](/docs/encrypted-files) bekommen keine Wiederherstellungskopie, damit ihr Text
den Datenträger nie unverschlüsselt erreicht.

### Nach einem unnormalen Beenden

Wurde Editora nicht normal geschlossen (ein Absturz, ein Kill, eine Abmeldung, ein Stromausfall), öffnet
der nächste Start **Ungespeicherte Änderungen wiederherstellen**. Das Fenster listet jeden aufbewahrten Puffer mit seinem
Namen, seinem Ort und dem Zeitpunkt der Kopie auf und markiert die, die
Vorsicht brauchen:

- die Datei wurde seit den Änderungen **auf dem Datenträger geändert**,
- die Datei **existiert nicht mehr**, oder
- die Datei ist eine **entfernte Datei**.

| Schaltfläche | Wirkung |
| --- | --- |
| **Alle wiederherstellen** (Enter), **Auswahl wiederherstellen** | Den aufbewahrten Text als ungespeicherte Tabs öffnen |
| **Auswahl verwerfen…**, **Alle verwerfen…** | Die Kopien nach einer Bestätigung löschen |
| **Später entscheiden** (Escape) | Nichts ändern; die Liste wird beim nächsten Start erneut angeboten |

**Das Wiederherstellen schreibt nie in Ihre Dateien.** Der Text öffnet sich in einem als
ungespeichert markierten Tab, mit der Kodierung und den Zeilenenden der Datei, und nichts erreicht den
Datenträger, bis Sie speichern. Eine wiederhergestellte Datei, die sich inzwischen auf dem Datenträger geändert hat, wird
wie jede andere Datei behandelt, die sich unter ungespeicherten Änderungen geändert hat: Editora sagt es Ihnen
und fragt nach, bevor ein Speichern sie überschreibt. Ist die Datei bereits mit eigenen ungespeicherten
Änderungen geöffnet, oder ist sie eine entfernte Datei, deren Verbindung nicht offen ist, öffnet sich der
wiederhergestellte Text stattdessen in einem separaten unbenannten Puffer.

`file.recoverUnsavedEdits` (**Datei: Ungespeicherte Änderungen wiederherstellen…**) öffnet die Liste
jederzeit erneut.

### Grenzen und die Einstellung

- Ein Puffer über **16 Millionen Zeichen** bekommt keine Wiederherstellungskopie. Die Statusleiste
  sagt das einmal; speichern Sie die Datei, um Ihre Änderungen zu behalten.
- Tabs, die keine Texteditoren sind (Bild-, Hex-, PDF-, Diff- und Merge-Ansichten), ein
  verfolgtes Log und eine Datei, die nur teilweise geladen wurde, sind nicht abgedeckt.
- Eine Wiederherstellungskopie ist reiner Text in Ihrem Konfigurationsordner, lesbar nur für Ihr
  Benutzerkonto, wo die Plattform das unterstützt.

Die Einstellung heißt **Wiederherstellungskopie ungespeicherter Änderungen aufbewahren** unter **Einstellungen →
Arbeitsbereich** und ist standardmäßig an; `view.toggleCrashRecovery` (**Ansicht: Absturz-Wiederherstellung
umschalten**) schaltet sie ebenfalls um. Das Ausschalten entfernt die aktuellen Kopien. Kopien,
die ein früherer Lauf hinterlassen hat, werden trotzdem angeboten.

Andere Dinge, die Editora nach einer Unterbrechung zurückzulegen anbietet (ein Speichern, das nicht
fertig wurde, ein abgebrochenes Refactoring), sind unter
[Fehlerbehebung](/docs/troubleshooting#after-a-crash-or-an-interrupted-save) aufgeführt.

## Letztes Entfernen rückgängig machen

Editora fragt überall auf dieselbe Weise, bevor etwas verloren geht. Die Frage
nennt, was wegfällt, ihre bestätigende Schaltfläche trägt den Namen der Aktion selbst (Löschen, Verwerfen,
Ersetzen, Überschreiben, Zurücksetzen) in Rot, und **Abbrechen** ist die Standardschaltfläche: Enter
behält, was Sie haben, und nur ein Klick auf die rote Schaltfläche entfernt es. Wo die
Frage neben der roten eine sichere Aktion anbietet, etwa Speichern neben Verwerfen,
ist stattdessen die sichere Aktion die Standardschaltfläche. Jeder Dialog zeigt Abbrechen links von
seinen Aktionen, unter Windows, macOS und Linux gleichermaßen.

Manches wird mit einer Taste und ohne Rückfrage entfernt, weil eine Frage jedes
Mal lästig wäre: eine Überwachung; ein Haltepunkt mit einer Bedingung, einer Log-Meldung oder
einer Trefferanzahl; eine Haltepunktgruppe oder ein Filter; ein Methoden-Haltepunkt oder Feld-Watchpoint
mit einer Bedingung; ein Ausnahme-Haltepunkt; ein an eine Zeile angehefteter Wert;
ein Lesezeichen mit einem Kürzel; ein Tastenkürzel, das Sie entfernt oder zurückgesetzt haben; ein Wort Ihres
persönlichen Wörterbuchs; eine auf ihren Standard zurückgesetzte Einstellung; und der Wert eines Projekts,
der von einer Einstellung entfernt wurde. Die Statusleiste sagt, wenn eines davon wegfällt, und
**Bearbeiten: Letztes Entfernen rückgängig machen** (`edit.undoRemoval`, im Menü **Bearbeiten**) legt das
letzte so zurück, wie es war: an seinen Platz in seiner Liste, mit seiner Bedingung, seinem
pausierten Zustand oder seinem Kürzel. Der Befehl hat keine Taste, bis Sie ihm eine geben.

- Er behält die zwanzig neuesten Entfernungen eines Fensters, bis das Fenster geschlossen wird.
- Wenn etwas nicht mehr dorthin zurück kann, wo es war (seine Datei wurde geschlossen, die
  Zeile lautet anders, die Taste führt jetzt einen anderen Befehl aus, auf der Zeile liegt ein neuer
  Haltepunkt), sagt er das und ändert nichts.
- Ein einfacher Haltepunkt oder ein einfaches Lesezeichen wird nicht erfasst: Die Taste, die es entfernt hat, setzt
  es wieder.
- Eine Entfernung in den Einstellungen wird in der Statusleiste des Editorfensters gemeldet und
  im Editorfenster rückgängig gemacht.

## Verwandte Themen

Das ergänzt das **Rückgängig auf Wort- und Zeilenebene**, bei dem ein Rückgängig ein Wort oder eine Zeile
entfernt statt einer ganzen zusammenhängenden Tippphase. Für eine längerfristige Wiederherstellung über Sitzungen hinweg
siehe den [Lokalen Verlauf](/docs/local-history), der
Speichervorgänge aufzeichnet; die [Wiederherstellung nach einem Absturz](#crash-recovery) ist die einzige der drei, die
Text abdeckt, den Sie nicht gespeichert haben.
