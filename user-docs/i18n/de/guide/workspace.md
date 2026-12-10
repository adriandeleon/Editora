---
title: Projekte, Fenster & Dateien
description: "Projekte und mehrere Fenster, der Projektbaum, Tabs, Speichern und Zurücksetzen, Dateikodierungen und die Erkennung externer Änderungen."
source: d74d636e5b0a
---

**Auf dieser Seite:** [Projekte](#projects) · [Projektkarte](#project-map) ·
[Ein Projekt aus einer Vorlage beginnen](#starting-a-project-from-a-template) ·
[Einstellungen, die ein Projekt committen kann](#settings-a-project-can-commit) ·
[Mehrere Fenster](#multiple-windows) · [Tabs](#tabs) ·
[Speichern und Zurücksetzen](#saving-and-reverting) ·
[Dateikodierungen](#file-encodings) ·
[Erkennung externer Änderungen](#external-change-detection). Editorgruppen, Werkzeugfenster
und Fokusmodi stehen unter [Anordnung, Fenster & Fokusmodi](/docs/workspace-layout);
[Lokaler Verlauf](/docs/local-history) und [Vertrauenswürdige Ordner](/docs/trusted-folders)
haben eigene Seiten.

## Projekte

Ein Projekt ist ein Arbeitsbereich mit einem einzigen Ordner, wie in VS Code: ein Wurzelordner plus seine
**eigene gespeicherte Sitzung** (offene Dateien mit Cursorn und Anheftungen, der aktive Tab, Faltungen,
die Anordnung der Editorgruppen und die Anordnung der Werkzeugfenster). Projekte sind **standardmäßig eingeschaltet**;
Einstellungen → Arbeitsbereich schaltet sie aus.

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Einen Ordner als Projekt öffnen | `project.open` | `C-x C-p` |
| Projekt wechseln | `project.switch` | `C-x p` |
| Neues Projekt aus einer Vorlage | `project.newFromTemplate` | (Palette) |
| Die Einstellungen dieses Projekts bearbeiten | `project.editSettings` | (Palette) |

Aus der [Dateisuche](/docs/navigation#the-file-finder) (`C-x C-f`) heraus öffnet `C-d`
den hervorgehobenen Ordner ebenfalls als Projekt.

Das Werkzeugfenster **Projekt** zeigt den Ordnerbaum mit Tastaturnavigation, einen
Filter, der das ganze Projekt nach Dateinamen durchsucht, Symbole je Dateityp und
Kontextmenü-Aktionen: neue Datei, **neuer Ordner**, neu aus Vorlage, umbenennen, anzeigen,
**In der Karte anzeigen**, Terminal öffnen, Lokalen Verlauf anzeigen und Git vormerken/zurücksetzen. Das
Menü eines Ordners hat außerdem **Im Ordner suchen…** und Git ▸ **Git-Verlauf anzeigen**.
Tippen in den Filter hebt den ersten Treffer hervor, sodass Enter ihn öffnet und Down
von dort weitergeht. Der **Projektwurzelordner hat ebenfalls ein eigenes Menü** (ohne
Umbenennen, damit Sie nicht das ganze Projekt verschieben können).

Der Filter durchsucht jede Datei im Projekt, wie tief sie auch liegt, und listet nie
`.git` auf. Ein Pfad wie `core/v1/types.go` grenzt einen häufigen Namen ein. Überall
suchen, die Suche der Projektkarte und der Filter des Baums teilen sich eine Liste der
Dateien des Projekts, die während der Arbeit aktuell gehalten wird, und ordnen Treffer gleich: zuerst der
Name in der Schreibweise, die Sie getippt haben, dann der eigene Quelltext des Projekts, dann eingebundener (vendored) Code,
dann Tests. So findet jede von ihnen zuerst dieselbe Datei.
Von der Tastatur aus benennt **F2** die ausgewählte Datei um und **Delete** löscht sie, und
die **Menütaste** oder **Shift+F10** öffnet das Kontextmenü der ausgewählten Zeile (auch in
den Werkzeugfenstern Lesezeichen, Notizen, TODO, Git-Log und Struktur). Das Umbenennen oder
Verschieben einer Datei oder eines Ordners behält ihre Lesezeichen, persönlichen Notizen, Haltepunkte, den Faltungszustand
und andere dateibezogene Einstellungen bei.
Lesezeichen und Notizen gelten pro Projekt. Das Schließen eines Projekts bringt Sie zurück zur
globalen Sitzung ohne Projekt.

Auch ein Ordner auf einem anderen Rechner kann ein Projekt sein: Eine Verbindung über SFTP
öffnet ihn als Projekt in einem eigenen Fenster. Siehe
[Remote-Ordner als Projekte](/docs/remote#remote-folders-as-projects).

**Delete** verschiebt Dateien unter Linux und macOS in den Papierkorb des Systems, und die
Bestätigung sagt, was geschehen wird. Windows löscht endgültig, ebenso wie bei jeder
Datei, die der Papierkorb nicht aufnehmen kann; ein endgültiges Löschen fragt mit **Abbrechen** als
Standardschaltfläche.

Wählen Sie im Baum mit Ctrl/Cmd- und Shift-Klick mehrere Dateien und Ordner aus und
ziehen Sie sie auf einen Ordner, um sie zu verschieben, wobei offene Tabs dem neuen Pfad folgen; ein
Namenskonflikt wird übersprungen statt überschrieben, und ein Ordner kann nicht in seinen
eigenen Unterbaum verschoben werden. Das Ziehen einer einzelnen Datei verschiebt sie sofort; das Ziehen eines **Ordners** oder
**mehrerer Elemente** fragt zuerst. **Verschieben rückgängig machen** im Kontextmenü des Baums setzt die
letzte Verschiebung durch Ziehen zurück. **Delete** wirkt auf die ganze Auswahl auf einmal: Ungespeicherte Dateien
bekommen eine einzige Entscheidung Speichern/Verwerfen/Abbrechen, bevor der Stapel beginnt, und Editora legt
von jeder Textdatei (bis 5 MB) eine Kopie im Lokalen Verlauf an, bevor etwas entfernt wird.

Dateien, die in einem Editor-Tab offen sind, tragen im Baum eine Markierung in der Akzentfarbe; die aktive Datei
hat eine stärkere Markierung. Das Menü einer Datei oder eines Ordners kann auch direkt ein Lesezeichen
oder eine persönliche Notiz auf der ersten Zeile hinzufügen, mit kompakten Anzeigen für beide Anmerkungen.

Ist kein Projekt offen, wird das Werkzeugfenster Projekt zu einem Explorer
**Aktueller Ordner** mit dem übergeordneten Verzeichnis der aktiven Datei als Wurzel und
folgt dem fokussierten Tab, wenn Sie die Datei wechseln. Das Fenster [Projektkarte](/docs/project-map)
folgt ihm nicht: Es bleibt bei dem Ordner, für den es geöffnet wurde.

### Projektkarte

Die **Projektkarte** zeigt das Projekt auf einer räumlichen Zeichenfläche in einem eigenen
Fenster: Spalten im Miller-Stil für die Ordner, die Struktur einer Datei und schreibgeschützte Code-
Karten, die Gehe zur Definition, Verwendungen suchen und die anderen Code-Fragen
neben der Projektkarte beantworten. Öffnen Sie sie mit **Karte** neben dem Suchfeld des Werkzeugfensters
Projekt, mit `Alt+Shift+1` (`⇧⌘1` unter macOS, `C-c o m` in Emacs) oder mit
`project.toggleMapView`. Siehe [Projektkarte](/docs/project-map) für die ganze
Anleitung.

### Ein Projekt aus einer Vorlage beginnen

**Neues Projekt aus Vorlage** (`project.newFromTemplate`) legt einen neuen Ordner
aus einer Vorlage mit mehreren Dateien an und öffnet ihn als Projekt in einem eigenen Fenster; siehe
[Ein Projekt beginnen](/docs/snippets-templates#starting-a-project).

### Einstellungen, die ein Projekt committen kann

Ein Projekt kann eine Datei `.editora/settings.json` mitbringen, deren Werte Ihre
eigenen für jeden überschreiben, der dieses Projekt öffnet, sodass sie mit dem Repository reisen:

- wie seine Dateien bearbeitet werden: Einrückungsstil, Tabulatorbreite, Lineale (auch je Sprache),
  Zeilenumbruch für Code und für Fließtext, das Entfernen von Leerraum am Zeilenende und das Beenden
  von Dateien mit einem Zeilenumbruch beim Speichern sowie die Sprache der Rechtschreibprüfung;
- der Befehl, den jedes Build-Werkzeug ausführt, und das Programm der Debugger für Java, Python und
  JavaScript;
- **welcher Sprachserver für eine Sprache laufen soll und ob er laufen soll**, sowie
  die Optionen des Bash-Servers wie die Argumente von ShellCheck und der Stil von shfmt
  (siehe [Optionen des Bash-Servers](/docs/shell#bash-server-options)).

Ein Repository kann dann Einrückung mit zwei Leerzeichen und einen Sprachserver mit JDK 17
verwenden, während ein anderes Tabs und einen mit JDK 25 verwendet, und niemand muss beim Wechsel zwischen ihnen
eine globale Einstellung umstellen.

Die Werte gelten erst, wenn dem Ordner vertraut wird: Führen Sie *Projekt: Einstellungen dieses
Projekts vertrauen* (`lsp.trustProjectSettings`) aus oder verwenden Sie **Ordner vertrauen…** in
den Einstellungen. Die `.editorconfig`-Regeln einer Datei haben weiterhin Vorrang vor den
Werten des Projekts.

In einem Projektfenster haben die Einstellungen oben einen Umschalter **Einstellungen bearbeiten für Alle Projekte | Dieses Projekt: Name**.
Wählen Sie **Dieses Projekt** (der Fenstertitel nennt dann auch das
Projekt), um die Werte des Projekts in denselben Zeilen zu ändern, die Sie für
Ihre eigenen verwenden; die Änderung wird in `.editora/settings.json` geschrieben. Unter **Alle Projekte** sagt eine Zeile,
die das Projekt festlegt, „Von diesem Projekt überschrieben“, und unter **Dieses Projekt** sagt sie
„Für dieses Projekt festgelegt“ und bietet **Meine Einstellung verwenden** an.

**Projekt: Projekteinstellungen bearbeiten…** (`project.editSettings`) legt die Datei
mit einem Beispiel an und öffnet sie. Erscheinungsbild, Tastenbelegung und Schriften bleiben persönlich,
denn das Auschecken eines Repositorys sollte nicht den Editor eines anderen umräumen.
Die ganze Liste, die Schlüssel der Datei und die Vertrauensregeln stehen unter
[Konfiguration](/docs/configuration#inside-a-project). Ausführungskonfigurationen haben
eine eigene gemeinsame Datei, beschrieben unter [Ausführen & Debuggen](/docs/run-debug).

## Mehrere Fenster

Wenn Projekte eingeschaltet sind, **öffnet sich jedes Projekt in einem eigenen Fenster**, mit eigenen
Tabs, Werkzeugfenstern und eigener Sitzung. Die Projektauswahl des Fensters dient als Fenster-
umschalter: Die Wahl eines Projekts fokussiert oder öffnet dieses Fenster. Die Menge der offenen
Fenster wird gemerkt und beim nächsten Start wiederhergestellt. Bei ausgeschalteten Projekten
bleibt Editora ein einziges Fenster.

Alles in einem Fenster wirkt auf das Projekt dieses Fensters, egal welches Fenster Sie zuletzt
verwendet haben: Git, *Projekt: Projekteinstellungen bearbeiten…*, das Exportieren und Importieren von Ausführungs-
konfigurationen, wo eine neue Datei angeboten wird und wo die Dateisuche beginnt, das
`${projectName}` einer Vorlage, Snippet-Variablen wie `$WORKSPACE_FOLDER`, der
Arbeitsordner des KI-Agenten und das Finden der Dateien eines Stacktraces. Eine zuletzt geöffnete
Datei, die zu einem anderen offenen Projekt gehört, öffnet sich im Fenster dieses Projekts.

Wird Editora erneut gestartet, während es läuft, übergibt es den Start an den laufenden
Editor, statt einen zweiten Prozess zu starten. Starten Sie mit `--new-instance`, wenn
Sie einen separaten möchten; siehe [Kommandozeile](/docs/cli).

## Tabs

Tabs lassen sich zum Umordnen ziehen und können **angeheftet** werden. Die Tableiste, der
Umschalter und die Auswahl Geöffnete Dateien zeigen alle dieselbe Markierung für ungespeicherte Dateien. Schließen
Sie den letzten Tab, bleibt der Editor leer (er legt keinen unbenannten
Puffer neu an). Zwei offene Dateien mit demselben Namen zeigen ihren Ordner im Tab
(`pom.xml · core`, `pom.xml · web`); der Zusatz erscheint, wenn sich die zweite öffnet,
und verschwindet, wenn sie sich schließt.

Bild-, PDF- und Hex-Tabs sind Tabs wie alle anderen: Ihr Kontextmenü hat
Schließen, Andere Tabs schließen, Alle Tabs schließen, Unveränderte Tabs schließen, Tabs links
und Tabs rechts schließen, In der Karte anzeigen, Im Dateimanager anzeigen, Terminal hier öffnen,
Pfad kopieren und Tab anheften, und eine Anheftung bleibt über einen Neustart erhalten. Ein Diff, ein Pull-Request-
Review, eine Markdown-Vorschau, ein in den Editor verschobenes Terminal, Willkommen und Doctor
haben die Schließen-Einträge ebenfalls, nach ihren eigenen. Der Tooltip eines Tabs ist der vollständige Pfad der Datei
und darunter ihr Git-Status („Git: geändert“, „Git: nicht verfolgt“), und Bild-, PDF-
und Hex-Tabs sind nach diesem Status getönt, wie es Editor-Tabs sind.

Eine Datei, die Sie nur *kurz ansehen*, etwa beim Durchgehen einer Auswahl mit den Pfeiltasten
oder beim Folgen einer Definition, landet in einem einzigen wiederverwendbaren **Vorschau-Tab**, kursiv dargestellt, sodass
das Stöbern einen Tab kostet statt einen pro Blick. Bearbeiten Sie ihn oder öffnen Sie ihn
ausdrücklich, wird er dauerhaft. Siehe
[Vorschau-Tabs](/docs/code-navigation#preview-tabs).

Versehentlich einen Tab geschlossen? **Puffer: Geschlossenen Tab wieder öffnen** (`buffer.reopenClosed`)
holt die Datei zurück, deren Tab Sie zuletzt geschlossen haben, mit dem Cursor, wo er war.
Führen Sie ihn erneut aus für den davor, bis zu den letzten 20 Tabs, die in dem Fenster
während dieser Sitzung geschlossen wurden. Eine inzwischen gelöschte Datei wird übersprungen, und eine Datei, die wieder offen
ist, wird einfach fokussiert. Er zählt die Tabs, die Sie selbst schließen (der Schließen-
Befehl, *Andere Tabs schließen* und die anderen Schließen-Einträge des Tab-Menüs oder das **×** eines Tabs), nicht die,
die verschwinden, wenn sich ein Fenster schließt oder Sie das Projekt wechseln, und er holt nur
Dateien zurück, keine Diff- oder Vorschau-Tabs; ein Bild-, PDF- oder Hex-Tab kommt im
Betrachter zurück, in dem er war. Er ist `Ctrl+Shift+T` (`⇧⌘T` unter macOS) in
den Tastenbelegungen VS Code, Sublime Text und CUA, und er steht im Menü **Datei**
unter Ordner öffnen…. In IntelliJ IDEA bleibt `Ctrl+Shift+T` Zum Test springen, sodass er dort,
wie in der Emacs-Tastenbelegung, ein Befehl der Palette ist.

## Speichern und Zurücksetzen

| Aktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Jede geänderte Datei im Fenster speichern | `file.saveAll` | `C-x s` | VS Code: Ctrl+K S |
| Ungespeicherte Änderungen verwerfen und die Datei neu lesen | `file.revert` | (Palette) | — |

Die Spalte **Emacs-Taste** ist die Standard-Emacs-Tastenbelegung; **Andere Tastenbelegungen** nennt
die Tastenkürzel, die die Tastenbelegungen CUA, Sublime Text, VS Code und IntelliJ IDEA vergeben (— wo
keine es tut). Unter macOS verwenden diese meist ⌘ statt Ctrl; die
[Tastenkürzel-Referenz](/keybindings) listet jede Tastenbelegung auf.

**Datei: Alle speichern** speichert jede geänderte Datei, die im Fenster offen ist, in allen seinen
Editorgruppen, genau so, wie es *Datei: Speichern* für jede einzelne täte, sodass für eine Datei, die
Administratorrechte braucht, die Markdown-Korrekturen beim Speichern und die Prüfung auf eine auf der Festplatte geänderte
Datei alles gilt. Unbenannte Puffer werden übersprungen. Wenn er fertig ist, nennt eine Zeile in der
Statusleiste die Zahlen: wie viele gespeichert wurden, wie viele nicht gespeichert werden konnten und wie
viele unbenannte Puffer übersprungen wurden. In der Tastenbelegung von VS Code ist er `Ctrl+K S` (`⌥⌘S`
unter macOS), und er steht im Menü **Datei** unter Speichern unter….

**Datei: Datei zurücksetzen** liest die Datei erneut von der Festplatte. Er fragt nur dann zuerst, wenn
das ungespeicherte Änderungen verwerfen würde, und der [Lokale Verlauf](/docs/local-history)
behält eine Kopie davon. Cursor, Scrollposition und Faltungen bleiben, wo sie waren,
und die Datei wird in der [für sie gewählten Kodierung](#file-encodings) gelesen, falls es eine gibt. Ein
unbenannter Puffer oder eine Datei, die es auf der Festplatte nicht mehr gibt, hat nichts, worauf zurückgesetzt werden kann,
und die Statusleiste sagt das. Er steht im Menü **Datei** unter Als
Administrator speichern.

## Dateikodierungen

Editora liest eine Datei als UTF-8, es sei denn, eine Byte-Reihenfolge-Markierung oder eine `charset`-Regel in einer
[`.editorconfig`](/docs/editorconfig) sagt etwas anderes. Eine Datei, die in dieser
Kodierung nicht gültig ist, öffnet sich trotzdem, ohne ein Byte zu verlieren: Sie wird über einen
Ein-Byte-Ersatz (Windows-1252 oder ISO-8859-1) angezeigt, und die Statusleiste zeigt ihre
Kodierung in der **Warnfarbe**, mit einem Tooltip, der sagt, dass die tatsächliche Kodierung
unbekannt ist. Bis Sie sie in ihrer tatsächlichen Kodierung erneut öffnen, verweigert die Datei ein Speichern, das
sie neu kodieren würde. Tippen Sie ein Zeichen, das der Ersatz nicht speichern kann, nennt die
Statusleiste das Zeichen und seine Zeile, und die Datei lässt sich wieder speichern,
sobald es entfernt ist.

Klicken Sie auf die Kodierung in der Statusleiste (*Puffer: Kodierung ändern…*,
`buffer.chooseEncoding`), um sie zu korrigieren, oder verwenden Sie die beiden Befehle, die sie anbietet, aus der
Palette:

| Aktion | Befehl |
| --- | --- |
| Die Datei in einer anderen Kodierung neu lesen | `buffer.reopenWithEncoding` |
| Die Kodierung wählen, in der die Datei geschrieben wird | `buffer.saveWithEncoding` |

Die Liste stellt etwa 45 gängige Kodierungen an den Anfang, nach Schrift gruppiert (Unicode,
Westeuropäisch, Mitteleuropäisch, Kyrillisch, Griechisch, Türkisch, Hebräisch, Arabisch, Baltisch,
Vietnamesisch, Thai, Japanisch, Chinesisch, Koreanisch und DOS), darunter Shift_JIS, EUC-JP,
ISO-2022-JP, GB18030, GBK, Big5, EUC-KR, windows-1251 und KOI8-R,
gefolgt von jeder anderen verfügbaren Kodierung. Die Liste ist auf jedem
Betriebssystem dieselbe.

- **Mit Kodierung erneut öffnen…** liest die Datei erneut von der Festplatte in der Kodierung, die Sie
  wählen. Sind die Bytes darin nicht gültig, ändert sich nichts, und die Statusleiste
  nennt die erste Zeile und Spalte, die nicht gelesen werden konnte. Bei ungespeicherten Änderungen
  fragt er zuerst, und der Lokale Verlauf behält eine Kopie davon.
- **Mit Kodierung speichern…** legt die Kodierung fest, in der die Datei ab ihrem nächsten
  Speichern geschrieben wird, egal was die `.editorconfig` sagt. Der Tab erscheint als geändert, bis Sie
  speichern; die Wahl der Kodierung, die die Datei auf der Festplatte bereits hat, macht ihn wieder unverändert.
  Enthält der Text ein Zeichen, das die Kodierung nicht speichern kann, verweigert der Befehl
  und nennt das Zeichen und seine Zeile, und ein Speichern, das später auf ein solches Zeichen trifft,
  verweigert ebenfalls, statt stillschweigend UTF-8 zu schreiben. Für eine Datei, deren
  Kodierung Editora nicht erkennen konnte, öffnen Sie sie zuerst in der richtigen Kodierung erneut.

Die gewählte Kodierung wird **für diese Datei gemerkt**: Sie wird beim nächsten
Öffnen verwendet, nach einem Neustart und wenn eine Sitzung wiederhergestellt wird, sie folgt der Datei,
wenn Sie sie umbenennen, und sie funktioniert auch für [Remote-Dateien](/docs/remote). Ist die
Datei später in dieser Kodierung nicht mehr gültig, vergisst Editora die Wahl und
sagt das in der Statusleiste. Eine Kopie zur Absturzwiederherstellung behält eine Wahl, die noch nicht
gespeichert war.

Das Werkzeugfenster **Dateiinformationen** (`tool.fileInformation`) zeigt die
Kodierung der Datei.

Keiner der drei hat eine Standardtaste oder einen Platz im Menü **Datei**; erreichen Sie sie
über die Statusleiste oder die Palette, und weisen Sie ihnen unter Einstellungen → Tastenbelegungen Tasten zu, wenn Sie
sie oft verwenden.

## Erkennung externer Änderungen

Wenn sich eine Datei unter Ihnen auf der Festplatte ändert, bemerkt Editora das, wenn das Fenster den Fokus bekommt oder Sie den Tab
wechseln, und fragt, ob neu geladen oder Ihre Version behalten werden soll. Hat der Puffer ungespeicherte
Änderungen, sagt die Abfrage das, und **Meine behalten** ist die Standardschaltfläche, sodass Enter
Ihre Version behält; ohne ungespeicherte Änderungen ist **Neu laden** die Standardschaltfläche. Der Projektbaum
liest beim Fokus ebenfalls neu ein, sodass außerhalb des Editors hinzugefügte oder entfernte Dateien erscheinen, wobei
Ihre aufgeklappten Ordner und die Auswahl erhalten bleiben, und ein Ordner wird jedes Mal neu aufgelistet, wenn Sie
ihn öffnen.

Eine außerhalb von Editora **gelöschte** Datei behält ihren Tab und ihren Text: Der Tab wird als
ungespeichert markiert, die Statusleiste sagt, dass die Datei auf der Festplatte nicht mehr existiert, und das automatische Speichern
schreibt sie nicht zurück. Speichern Sie sie selbst, um die Datei neu anzulegen.

Der Ordner eines [Remote-Projekts](/docs/remote) wird auf seinem Host überwacht, wenn dieser Host
[Befehle ausführen darf](/docs/remote#allowing-a-host-to-run-commands), sodass ein
`git pull` oder ein Build dort den Projektbaum, Git, die Sprachserver und
eine geänderte offene Datei aktualisiert, wie bei einem lokalen Ordner. Ein Host mit `inotifywait`
meldet Änderungen sofort; andere werden alle paar Sekunden geprüft.

Ein Projekt, dessen Werkzeuge in einem Container laufen, wird hier überwacht, da ein per Bind-Mount eingebundener
Ordner der eigene Ordner dieses Rechners ist. Ein Projekt innerhalb einer WSL-Distribution wird
aus der Distribution heraus überwacht, während seine Werkzeuge [dort laufen](/docs/remote#outside-changes-in-wsl),
weil Windows die Freigabe `\\wsl.localhost` nicht überwachen kann.

## Mehr zum Arbeitsbereich

- [Anordnung, Fenster & Fokusmodi](/docs/workspace-layout): Editorgruppen und zwei Ansichten einer Datei, die Anordnung der Werkzeugfenster, die Willkommensseite, die Fokusmodi Zen und einfacher UI-Modus sowie Fensterrahmen und Symbolleiste.
- [Lokaler Verlauf](/docs/local-history): jedes Speichern auf Ihrem Rechner aufbewahrt, mit Beschriftungen, Diffs gegen den aktuellen Text, dem Wiederherstellen einer Version oder einer gelöschten Datei und seinen Grenzen.
- [Vertrauenswürdige Ordner](/docs/trusted-folders): was Editora fragt, bevor es den eigenen Code eines Ordners ausführt: Builds, Sprachserver, die den Build eines Projekts laden, und Schemas, die es abruft.
