---
title: Lokaler Verlauf
description: "Jedes Speichern auf Ihrem Rechner aufbewahrt, mit Labels, Diffs gegen den aktuellen Text, dem Wiederherstellen einer Version oder einer gelöschten Datei, und seine Grenzen."
source: 2168ead55f41
---

Teil von [Projekte, Fenster & Dateien](/docs/workspace).

Der **Lokale Verlauf** hält Ihre lokalen Dateien über die Zeit in Schnappschüssen fest, unabhängig von
jeder Versionsverwaltung, sodass Sie auch außerhalb von Git ein Sicherheitsnetz haben. Eine Version wird
beim Speichern und beim automatischen Speichern aufgezeichnet. Das erste Speichern einer Sitzung bewahrt
auch den Text auf, den die Datei vorher hatte, aufgeführt als *Vor dem ersten Speichern*, sodass auch die
Version, mit der Sie begonnen haben, im Verlauf steht; ein späteres Speichern, das die Datei durch etwas
anderes verändert vorfindet, bewahrt diese Version als *Externe Änderung* auf. Ein Speichern, das nichts
ändert, fügt keine Version hinzu, und automatische Speicherungen, die weniger als fünf Minuten auseinanderliegen,
werden zu einer zusammengefasst, sodass eine Reihe davon frühere Versionen nicht hinausdrängt.
[Verschlüsselte Dateien](/docs/encrypted-files) erhalten keine Versionen: Ihr Text bleibt aus dem
Verlauf heraus.

Editora bewahrt außerdem den Text der Datei auf, bevor irgendetwas anderes ihn ersetzt oder entfernt,
und jede Zeile sagt, warum:

| Zeile | Wann |
| --- | --- |
| *Externe Änderung* | Bevor ein Tab neu geladen wird, weil sich die Datei auf der Festplatte geändert hat, und bevor **In Datei entschlüsseln…** eine vorhandene Datei ersetzt |
| *Vor „Zurücksetzen“* | Bevor **Datei: Datei zurücksetzen** oder **Puffer: Mit Kodierung erneut öffnen…** ungespeicherte Änderungen verwirft |
| *Vor „In Dateien ersetzen“* | Bevor „In Dateien ersetzen“ oder **Versionen aktualisieren** von Maven eine Datei umschreibt, die nicht geöffnet ist |
| *Vor Link-Aktualisierung* | Bevor eine [Markdown-Link-Aktualisierung](/docs/markdown) eine Datei umschreibt, die nicht geöffnet ist |
| *Vor Änderung durch KI-Agent* | Bevor der [KI-Agent](/docs/ai) eine Datei schreibt, die nicht geöffnet ist |
| *Vor HTTP-Antwort* | Bevor eine `>>!`-Zeile des [HTTP-Clients](/docs/http-client) eine Datei ersetzt |
| *Vor Wiederherstellung* | Bevor eine Wiederherstellung aus der Ordneransicht eine Datei überschreibt |
| *Gelöscht* | Bevor Editora eine Datei löscht: aus dem Projektbaum, durch eine Änderung eines Sprachservers oder durch das Verwerfen nicht verfolgter Dateien in Git |
| *Vor ‹Vorgang› (kein Rückgängig)* | Vor einer Massenänderung in einer [Datei ohne Rückgängig](/docs/undo-history#files-without-undo) |

Auch **Rollback** und **Verwerfen** von verfolgten Dateien in Git bewahren zuerst den aktuellen Text auf
und werden abgelehnt, wenn diese Kopie nicht angelegt werden kann. **Als Administrator speichern**
bewahrt die Version auf, die es ersetzt, wie ein gewöhnliches Speichern.

Eine Änderung eines Sprachservers, die Ordner löscht, kopiert höchstens 200 ihrer Dateien.
Würde sie mehr löschen, sagt Editora, wie viele ohne Kopie wegfallen, und fragt nach,
bevor es weitergeht.

Die Versionen, die ein Speichern ersetzt, werden in jeder Größe aufbewahrt. Die Kopien, die vor einem
Löschen oder einer Wiederherstellung aus der Ordneransicht angelegt werden, umfassen Textdateien bis 5 MB: Eine Binärdatei
oder eine größere Datei wird ohne Kopie gelöscht oder ersetzt. Ein Schritt, der eine Kopie verspricht
(ein Löschen, ein Schreiben des Agenten, ein Verwerfen in Git), läuft ohne Kopie weiter, wenn der
Lokale Verlauf ausgeschaltet ist.

Das Werkzeugfenster **Lokaler Verlauf** listet die Versionen der aktiven Datei auf, die neueste
zuerst, unter Tagesüberschriften. Jede Zeile zeigt ihr Label, sofern sie eines hat, die Uhrzeit
und den Grund, aus dem sie aufgezeichnet wurde; Größe und vollständiges Datum stehen im Tooltip. Die
neueste Zeile trägt die Markierung *Aktuell*, wenn sie dem Text des Editors entspricht, und *Neueste*,
wenn der Editor weitergegangen ist (ungespeicherte Änderungen, ein Rückgängig oder die Wiederherstellung einer älteren
Zeile). Wenn Sie zu einem Tab ohne Datei wechseln, etwa einem Diff oder einem Terminal, tritt das
Fenster beiseite, und es kommt beim nächsten Tab mit einer lokalen Datei zurück.

| Aktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Lokalen Verlauf ein- oder ausblenden | `tool.fileHistory` | `M-g l` | CUA, Sublime Text, VS Code, IntelliJ: Alt+Shift+H (⌃⌘H unter macOS) |
| Den Verlauf der aktuellen Datei anzeigen (lässt ihn geöffnet) | `history.showActiveFile` | (Palette) | — |
| Label setzen | `history.putLabel` | (Palette) | — |
| Letzte Änderungen | `history.recentChanges` | (Palette) | — |
| Lokalen Verlauf ein- oder ausschalten | `view.toggleLocalHistory` | (Palette) | — |

![Das Werkzeugfenster Lokaler Verlauf neben einer Java-Datei: die Versionen der Datei, die neueste zuerst, unter Tagesüberschriften, jede mit Uhrzeit und Grund, die ausgewählte als Diff nebeneinander gegen den aktuellen Text mit Wiederherstellen](/screenshots/features/local-file-history.png "Lokaler Verlauf: jedes Speichern und automatische Speichern der Datei, jedes nur einen Diff entfernt.")

**Git ▸ Lokaler Verlauf** enthält das Werkzeugfenster, **Label setzen…** und **Letzte
Änderungen…**, und *Lokalen Verlauf anzeigen* steht im Kontextmenü eines Tabs und im
Projektbaum. Der Lokale Verlauf wird
in **Einstellungen → Arbeitsbereich → Lokaler Verlauf** (*Lokalen Verlauf aktivieren*) eingeschaltet. Das
Git-Log pro Datei ist ein eigener Befehl, [Git-Verlauf der Datei anzeigen](/docs/git#git-log).

Wählen Sie eine Version aus, um einen Diff nebeneinander gegen die aktuelle Datei zu sehen; der Diff
folgt den Änderungen, die Sie im Editor vornehmen. **Leerraum ignorieren**
(`history.toggleIgnoreWhitespace`) vergleicht Zeilen ohne ihre Abstände, und
**Wörter hervorheben** (`history.toggleHighlightWords`) markiert die geänderten Wörter
innerhalb geänderter Zeilen. **Wiederherstellen** ersetzt den Text der Datei durch diese Version,
oder Sie verwenden die **Übernahme-Pfeile, um einzelne Abschnitte** zurückzukopieren. So oder so
gelangt die Änderung als rückgängig machbare Bearbeitung in den geöffneten Tab, und nichts wird auf die
Festplatte geschrieben, bis Sie speichern; Rückgängig holt zurück, was die Wiederherstellung ersetzt hat.
Wiederherstellen fragt nur dann zuerst nach, wenn der Tab ungespeicherte Änderungen hat.

| Taste | Ergebnis |
| --- | --- |
| `Enter` | In den Diff der ausgewählten Version wechseln |
| `F2` | Das Label der Version setzen oder bearbeiten |
| `F5` | Die Liste neu laden (`history.refresh`) |
| Menütaste oder `Shift+F10` | Das Menü der Zeile öffnen (*Diese Version wiederherstellen*, *Label festlegen…*) |
| `Tab` | Den Diff in Richtung Filter und Liste verlassen |
| `Escape` | Einen eingetippten Filter leeren, dann zum Editor zurückkehren |

Die Einträge des Zeilenmenüs sind auch Befehle, für die ausgewählte Zeile:
`history.restoreSelected` und `history.labelSelected`.

Er bildet mehr vom Local History von IntelliJ nach:

- **Benannte Schnappschüsse** mit *Label setzen* (`history.putLabel`), in der Liste fett dargestellt,
  auch wenn sich der Inhalt nicht geändert hat.
- Ein **Filter** über die Versionsliste, der die Wörter abgleicht, die die Zeilen zeigen
  (Label, Grund, Uhrzeit und Tag), dazu eine Auswahl **Letzte Änderungen**
  (`history.recentChanges`) mit den neuesten Versionen des Projekts des Fensters
  (in einem Fenster ohne Projekt: von jeder Datei). Die Auswahl eines Eintrags öffnet ihn; bei einer
  gelöschten Datei öffnet sie die Ordneransicht mit dieser Version ausgewählt.
- Eine **Ordneransicht**: Klicken Sie im Projektbaum mit der rechten Maustaste auf einen Ordner und wählen Sie *Lokalen
  Verlauf anzeigen*, um jede Datei darunter aufzulisten, die einen Verlauf hat, wobei **gelöschte
  Dateien durchgestrichen und mit einem Abzeichen versehen** sind, und mit einem Filter, der den Namen einer Datei oder
  das Label, den Grund oder die Uhrzeit einer Version abgleicht. F2 (oder das Menü der Zeile) setzt das Label einer Version,
  und Delete auf einer Dateizeile löscht nach einer Rückfrage den Verlauf dieser Datei.
  Die Auswahl einer Version zeigt ihren Diff, und Enter oder **Wiederherstellen** stellt sie zurück
  und legt dabei eine gelöschte Datei neu an; eine Datei, die noch existiert, fragt nach, bevor sie
  überschrieben wird, und eine Datei, die in irgendeinem Fenster geöffnet ist, wird dort in ihren Tab wiederhergestellt.
  Die Ansicht bleibt bestehen und behält Ihre Position, während Sie mehrere Dateien wiederherstellen, und das
  Menü einer Dateizeile enthält *Verlauf löschen…* für genau diese Datei
  (`localHistory.purgeSelectedFile`). *Lokaler Verlauf: Zurück zum Dateiverlauf*
  (`history.backToFile`) verlässt sie. Das Löschen einer Textdatei bis 5 MB in
  Editora legt vorher einen Schnappschuss an, ob Sie sie geöffnet hatten oder nicht, sodass sich ein
  versehentliches Löschen rückgängig machen lässt.
- Der Verlauf **folgt der Datei**. Das Umbenennen oder Verschieben einer Datei aus dem Projektbaum
  behält ihre Versionen, und eine mit **Speichern unter** angelegte Datei beginnt mit einer Kopie des
  Verlaufs des Originals, aus jedem Fenster, sobald ihr erstes Speichern aufgezeichnet ist
  (das Original behält seinen eigenen). Die Kopie teilt sich den gespeicherten Inhalt und erhöht daher
  die Größe des Projekts nicht.
- **Verlauf endgültig löschen**: *Lokaler Verlauf: Verlauf der aktuellen
  Datei löschen…* (`localHistory.purgeFile`) und *Lokaler Verlauf: Verlauf des
  Projekts löschen…* (`localHistory.purgeProject`) entfernen Schnappschüsse dauerhaft, aus den
  Aufzeichnungen jedes Fensters, nach einer Bestätigung, die angibt, wie viele Schnappschüsse
  wegfallen. Wenn eine Kopie aus „Speichern unter“ einige Schnappschüsse einer Datei teilt, bietet die Frage
  an, auch die geteilten Schnappschüsse dieser Kopien zu löschen. Kann der Inhalt die Festplatte
  nicht sofort verlassen, sagt die Statusleiste, warum: Ein anderes laufendes Editora
  teilt die Konfiguration, eine Index-Sicherung führt ihn noch auf, oder dem Verlaufsindex
  kann noch nicht vertraut werden.

Wiederherstellen prüft die gespeicherte Version und stellt sicher, dass sich die Datei nicht
geändert hat, während sie geladen wurde. Schlägt eine der beiden Prüfungen fehl, bleiben die aktuelle Datei und der
Inhalt des Editors unangetastet, und die Statusleiste sagt, welche Prüfung fehlgeschlagen ist. Eine
Wiederherstellung aus der Ordneransicht, die eine Datei auf der Festplatte überschreibt, speichert zuerst eine Kopie
dessen, was sie ersetzt (*Vor Wiederherstellung*).

Der Lokale Verlauf einer Datei ist in jedem Fenster derselbe, gleich welches Projektfenster
ihn aufgezeichnet hat, und ein geöffnetes Panel folgt Speicherungen, Labels und Löschungen, die in
einem anderen Fenster vorgenommen werden.

Schnappschüsse werden nach Inhalt dedupliziert und gzip-komprimiert in Ihrem Konfigurationsordner
gespeichert und nach einstellbaren Grenzen bereinigt (**Einstellungen → Arbeitsbereich → Lokaler Verlauf**
oder die drei Befehle):

| Grenze | Befehl | Standard |
| --- | --- | --- |
| Max. Versionen pro Datei | `history.setMaxPerFile` | 50 |
| Max. Alter in Tagen; 0 bedeutet keine Altersgrenze | `history.setMaxAgeDays` | 30 |
| Max. Größe pro Projekt, in MB unkomprimierten Texts | `history.setMaxTotalMb` | 50 |

Die Größengrenze gilt für jedes Projekt und zählt Inhalte, die mehrere Versionen teilen,
einmal. Liegt ein Projekt darüber, verliert eine Datei, die über ihrem gerechten Anteil liegt, zuerst
ihre eigenen älteren Versionen, sodass eine große Datei den Verlauf der anderen Dateien nicht
hinausdrängt, selbst wenn die großen Dateien allein über der Grenze liegen. Die Grenze ist
weich: Die neueste Version einer Datei, Versionen mit Label und Kopien, die vor einem
Löschen angelegt wurden, werden nie wegen der Größe entfernt. Versionen mit Label und Kopien, die vor einem
Löschen angelegt wurden, zählen außerdem nicht zu den Versionen pro Datei, und zusammen mit der
neuesten Version einer Datei überdauern sie die Altersgrenze: Sie werden sechsmal so lange aufbewahrt (mindestens
180 Tage). Das Senken einer Grenze fragt zuerst nach, wenn dadurch vorhandener Verlauf gelöscht
würde, und gibt an, wie viele Schnappschüsse aus wie vielen Dateien wegfielen. Der Lokale Verlauf ist standardmäßig
eingeschaltet, rein lokal und im Einfachen UI-Modus ausgeschaltet.
