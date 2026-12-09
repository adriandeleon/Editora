---
title: "Projektkarte: Notizen, Änderungen & Rundgänge"
description: "Notizen an Karten, letzte Änderungen und Verantwortliche, Änderungen prüfen, Abhängigkeiten und Metriken, Arbeitsansichten, Rundgänge, große Ordner und den Export der Projektkarte."
source: d54ae3533471
---

Teil der [Projektkarte](/docs/project-map): was die Projektkarte über ein Projekt legt, und die Ansichten, Rundgänge und Bilder, die Sie daraus behalten.

## Notizen an Karten

Markieren Sie Text in einer Vorschaukarte (der einer Datei oder einer Deklaration), und eine kleine Leiste
erscheint über der Auswahl mit **Persönliche Notiz hinzufügen**; die Eingabe für die Notiz öffnet sich über
dem Kartenfenster und nennt die Datei und die Zeilen. Dieselben Tastenkürzel, die in einem Editor eine Notiz
hinzufügen oder ein Lesezeichen umschalten (`C-c n` und `C-c m` in der Emacs-Tastenbelegung), funktionieren
in einer fokussierten Karte für die Datei dieser Karte.

Die Schaltfläche **Notizen** vor **Öffnen** zählt die Notizen zu dem, was die Karte zeigt, und
heftet sie als kleine bearbeitbare Zettel daneben, jeder durch eine Verbindungslinie an seine
Zeile gebunden, die im Bernstein der Notiz markiert ist.

- Die Cursortasten der Tastenbelegung funktionieren in einem Zettel wie im Notizfeld des Editors (`C-f`,
  `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f`, `M-b` in der Emacs-Tastenbelegung), und
  ebenso in einer Notizkarte.
- Das **×** eines Zettels nimmt diese eine Notiz von der Karte; sie bleibt gespeichert und kommt
  wieder, wenn die Karte ihre Notizen das nächste Mal zeigt.
- Bis zu zwei Stapel von Zetteln passen neben eine Karte; der Rest sammelt sich in einem Zettel **+K
  weitere Notizen**, der die Notizkarte der Datei öffnet.
- Notizen folgen Änderungen, die außerhalb von Editora an der Datei vorgenommen werden; eine, deren Text nicht
  mehr gefunden werden kann, wird als verwaist markiert.
- Solange **Alle geöffneten persönlichen Notizen ausblenden** eingeschaltet ist, sagt die Schaltfläche Notizen das.

Das Abzeichen Persönliche Notizen einer Datei auf der Projektkarte und **Persönliche Notizen** im Menü
ihrer Zeile öffnen die Karte der Datei mit ihren Notizen bereits ausgebreitet. Die Notizen eines Ordners öffnen sich in
einer eigenen Notizkarte. In einer Notizkarte steht über jeder Notiz ihre Zeile;
klicken Sie auf diese Überschrift, um die Datei dort zu öffnen.

## Letzte Änderungen und Verantwortliche

⋯ → **Letzte Änderungen zeigen** färbt jede Zeile wärmer, je öfter sie sich in den letzten
90 Tagen geändert hat, mit einem Wärmebalken am Fuß der Zeile. Fahren Sie mit der Maus über eine Zeile, um zu sehen, wie viele
Commits sie berührt haben und wer sie zuletzt geändert hat. Die Option ist standardmäßig aus.

- Merges werden ausgelassen, und eine sehr lange Historie wird nur bis zu einer Grenze gelesen, damit
  die Projektkarte schnell bleibt; eine umbenannte oder verschobene Datei behält ihre Historie.
- Ein Ordner ist nie wärmer als der Ordner, in dem er liegt.
- Ein flacher Klon zählt nur die Historie, die er enthält, sodass ein Klon mit einem Commit
  keine Wärme zeigt.
- Wenn es nichts zu zeigen gibt (ein flacher Klon, keine Git-Historie, keine Commits im
  Zeitraum) oder nur die neuesten Commits gelesen wurden, sagt das Einschalten der Option das
  in der Statuszeile der Projektkarte.

Hat das Projekt eine `CODEOWNERS`-Datei (in `.github/`, im Wurzelordner, in `docs/` oder in
`.gitlab/`, mit GitLab-Abschnitten und ihren Standard-Verantwortlichen) oder `OWNERS`-Dateien im Kubernetes-Stil,
sagt der Tooltip jeder Zeile, wem sie gehört und wer sie prüft, wenn eine
`OWNERS`-Datei Reviewer nennt. Ein Ordner, dessen `OWNERS`-Datei nur Reviewer nennt,
zeigt sie als Reviewer, und seine Verantwortlichen kommen aus dem nächsten Ordner darüber, der
Approver nennt. Teams und Aliase erscheinen so, wie die Datei sie schreibt: Alles wird
aus den eigenen Dateien des Projekts gelesen, ohne Netzwerk, und eine bearbeitete Verantwortlichen-Datei wird
erneut gelesen.

Die Karte [Projektüberblick](/docs/project-map#project-overview) ergänzt beides: **Am häufigsten geändert (90
Tage)** listet die Ordner auf, in denen die meiste Arbeit geschieht, wobei die Commits an den
eigenen Dateien jedes Ordners gezählt und generierte, eingebundene (vendored) und ignorierte Ordner ausgelassen werden,
und **Verantwortliche** listet auf, wem das Projekt und seine Ordner der obersten Ebene gehören. Die
Statuszeile einer Karte endet mit der letzten Änderung an ihrer Datei oder Deklaration; in einem flachen
Klon lautet eine Änderung, die älter als die Historie des Klons ist, *vor der Historie dieses flachen Klons*.

**Deklarationsverlauf**, im Untermenü **Git** ▸ einer Deklarationskarte oder im Menü einer
Strukturzeile (`projectMap.declarationHistory`), öffnet daneben eine Karte,
die jeden Commit auflistet, der diese Methode, Klasse oder dieses Feld geändert hat, den neuesten
zuerst, mit der Zahl der Commits und Autoren und wer sie hinzugefügt hat.

- Unter der Liste zeigt **Änderungen**, was der gewählte Commit darin geändert hat, und
  **Blame** zeigt, wer jede ihrer Zeilen zuletzt geändert hat.
- `Enter` oder ein Doppelklick (oder **Commit öffnen**) öffnet den Diff des Commits für die
  Datei im Editor.
- Noch nicht committete Zeilen haben keine Historie, und die Karte sagt das.

## Änderungen prüfen

⋯ → **Änderungen prüfen** (`projectMap.reviewChanges`) oder **Änderungen zeigen**
(`projectMap.changes`) auf einer geänderten Datei oder einem geänderten Ordner öffnet die Karte **Änderungen**:
jede gegenüber HEAD geänderte Datei unterhalb des Ordners der Projektkarte, auch nicht verfolgte, mit
den Zeilen, die jede hinzufügt und entfernt, und darunter der Diff der gewählten Datei, seine
Zeilen nummeriert wie in der alten und der neuen Datei und die Wörter, die eine geänderte Zeile
ändert, markiert.

- `F7` / `Shift+F7`, die Pfeiltasten oder die Tasten Ihrer Tastenbelegung für Nächste / Vorherige Änderung
  (`git.nextChange`, `git.previousChange`), auf der Projektkarte gedrückt, gehen durch die
  Hunks jeder Datei.
- `Enter` auf einer Zeile öffnet die Karte dieser Datei an dieser Stelle, `Ctrl+Enter` (**Im Editor
  öffnen**) den Editor und **Mit HEAD vergleichen** den
  [Diff](/docs/diff-merge#diff-viewer) nebeneinander.
- Die Karte folgt dem Git-Status, während Sie speichern und committen; **Aktualisieren** fragt Git
  erneut.

**Einen Branch prüfen.** Das Menü **Gegenüber** der Karte wählt, womit der Arbeitsbaum
verglichen wird: *Nicht festgeschriebene Änderungen (gegenüber HEAD)*, *Dieser Branch, seit er*
den Standard-Branch *verlassen hat*, oder *Seit er einen anderen Branch verlassen hat*. Die letzten beiden zeigen
alles, was Ihr Branch ändert, committet oder nicht, wie es ein Pull Request tut. Die
geänderten Dateien des Branches bekommen einen Streifen auf der Projektkarte und die Ordner, die sie enthalten, einen
gedämpften, mit einem Tooltip, der das sagt. **Mit Basis vergleichen** öffnet den Diff des Editors
für eine Datei gegenüber dem Commit, an dem der Branch abgezweigt ist.

## Abhängigkeiten und Code-Metriken

**Abhängigkeiten**, im Menü eines Ordners oder einer Quelldatei auf der Projektkarte oder im Menü einer Code-Karte,
und ⋯ → **Projektabhängigkeiten** öffnen eine Karte, die zeigt, was eine
Datei oder ein Ordner vom Projekt verwendet und was sie oder ihn verwendet.

- **Umfeld** zeichnet die Datei oder den Ordner in die Mitte, links, wer sie verwendet, und rechts,
  was sie verwendet, **Dateien** mit einem Kasten pro Datei oder **Ordner** mit einem Kasten pro Ordner,
  wobei, was auf beiden Seiten steht, mit **⇄** markiert ist.
- Für einen Ordner zeigt **Innen**, wie seine Teile einander verwenden, als Matrix,
  so angeordnet, dass Zyklen hervortreten.
- Drücken Sie auf etwas (einen Kasten oder eine Zelle), um die Importzeilen dahinter aufzulisten, und
  drücken Sie auf eine Zeile, um sie zu öffnen; `Enter` setzt die Karte auf eine Datei oder einen Ordner, und
  `Backspace` geht zurück.

Die Karte liest die Importe der Dateien in Java, Kotlin, Groovy, Scala, C#, PHP,
Python, JavaScript, TypeScript, Go, Rust, C, C++, Ruby und Dart, ohne
Build oder Sprachserver.

⋯ → **Abhängigkeiten der Auswahl zeigen**
(`projectMap.toggleDependencyOverlay`) tönt die Zeilen, die die ausgewählte Datei oder der
ausgewählte Ordner verwendet (violett), die Zeilen, die sie verwenden (oliv), und die Zeilen auf beiden Seiten
(bernstein), Ordner eingeschlossen, sodass ein zugeklappter Ordner trotzdem zeigt, dass etwas in
ihm beteiligt ist. Der Tooltip sagt, auf welcher Seite eine Zeile steht, und die Statuszeile,
wie viele Dateien in jede Richtung. Es liest dieselben Importe wie die Karte Abhängigkeiten und
wird pro Arbeitsbereich gespeichert.

**Code-Metriken**, im Menü eines Ordners auf der Projektkarte, oder ⋯ → **Code-Metriken des
Projekts** öffnet eine Karte, die die Dateien des Ordners (**Dateien**) oder seine
Unterordner zusammengerechnet (**Teile**) auflistet, mit ihren Zeilen **Code** und
**Kommentare**, ihrer **Komplexität** (Entscheidungspunkte: `if`, Schleifen, `case`,
`catch`, `&&` und `||`, `?:`) und ihren **Änderungen**, den Commits der letzten 90
Tage.

- **Hotspot** bewertet Code, der sowohl komplex ist als auch oft geändert wird, mit 100 für den
  heißesten, und die heißesten kommen zuerst; ohne Git-Historie kommen die komplexesten
  zuerst.
- Jede Spalte lässt sich sortieren. Die Zusammenfassung gibt die Summen des Ordners und seinen Code nach
  Sprache an.
- `Enter` öffnet die Karte einer Datei oder sieht in einen Unterordner hinein, und `Backspace` geht
  zurück.

## Arbeitsansichten

Eine Arbeitsansicht ist eine Ansicht der Projektkarte, zu der Sie zurückkehren können.

- **Eine speichern.** Wählen Sie ⋯ → **Arbeitsansichten** ▸ **Aktuelle speichern unter…** und geben Sie ihr
  einen Namen. Sie behält die offenen Ordner, die ausgewählte Zeile, Zoom und Verschiebung sowie
  die offenen Karten mit ihren Strukturspalten, Anheftungen, Cursor und Scrollposition
  und den aus ihnen angefragten Antworten (Verweise, Aufrufer und der Rest, mit ihren
  Kanten und der Liste **+N weitere**), die zurückkommen, ohne den Sprachserver erneut
  zu fragen. Das Speichern unter einem bereits verwendeten Namen ersetzt diese Ansicht.
- **Wieder zeigen.** Wählen Sie die Ansicht im selben Menü. Sie kommt zurück wie nach einem
  Neustart: Die Suche wird geleert, ein laufender Rundgang endet, die Karten, die Sie
  jetzt offen haben, schließen sich, und die Ordner und Karten der Ansicht kommen mit dem Zoom
  und der Verschiebung zurück, die Sie gespeichert haben. Alles, was inzwischen gelöscht wurde, fällt weg.
- **Löschen** ▸ entfernt eine.

### Mehrere Arbeitsansichten gleichzeitig

- **Zur Karte hinzufügen** ▸ *Ansicht* (oder **Projektkarte: Arbeitsbereich zur Karte hinzufügen**) öffnet die
  Karten einer Ansicht neben den Karten, die Sie offen haben, ohne etwas zu schließen, als
  **Gruppe**: Ihre Karten liegen in einem weichen Umriss in der Farbe der Gruppe, mit einem
  Chip oben links, der sie benennt. Fügen Sie eine weitere Ansicht hinzu, und sie kommt als eigene
  Gruppe. Es öffnen sich nur so viele Karten, wie **Höchstzahl offener Karten** erlaubt; keine Ihrer Karten
  schließt sich für sie, und die Statuszeile sagt, wie viele ausgelassen wurden.
- **Verschieben Sie eine Gruppe**, indem Sie ihren Chip ziehen, oder mit `Alt` und den Pfeiltasten,
  während der Chip die Tastatur hat.
- **Das Menü des Chips** (klicken Sie darauf, oder sein Kontextmenü): **Gruppe speichern** speichert die
  Karten der Gruppe als Arbeitsansicht ihres Namens (zeigt eine Arbeitsansicht dieses
  Namens, in beliebiger Schreibweise, bereits etwas anderes, fragt es, bevor es sie
  ersetzt), **Gruppe ordnen** schiebt ihre Karten
  auseinander, **Gruppe schließen** schließt sie (angeheftete Karten bleiben), **Gruppe auflösen**
  behält die Karten und lässt den Umriss weg, und **Farbe** ▸ wählt eine von sechs
  Farben.
- **Karten treten ihrer Gruppe bei.** Eine Karte, die Sie aus einer gruppierten Karte öffnen – Gehe zur
  Definition, Aufrufer, Verweise –, tritt der Gruppe dieser Karte bei. Das Menü **Karte** ▸
  einer Karte hat **In Gruppe verschieben…** (eine Gruppe auf der Projektkarte oder eine neue, die Sie
  benennen) und **Aus Gruppe entfernen**.
- **Karten sammeln** hält jede Gruppe zusammen, in einer eigenen Reihe.
- Die Gruppen, ihre Farben und ihre Karten kommen nach einem Neustart zurück.

Arbeitsansichten werden pro Arbeitsbereich gespeichert, und das Menü listet nur die Ansichten des
Ordners auf, den die Projektkarte zeigt. Sie brauchen einen lokalen Ordner.

## Rundgänge

Ein Rundgang ist eine geführte Tour durch den Code. Er wird im Ordner
`.editora/map-trails/` des Projekts gespeichert, sodass das Team ihn committen kann und jeder dieselbe
Tour bekommt.

- **Einen Rundgang anlegen.** Wählen Sie ⋯ → **Rundgänge** ▸ **Neuer Rundgang…** und geben Sie ihm einen Namen.
  Öffnen Sie dann eine Karte für den Code, den Sie zeigen möchten, und wählen Sie **Diese Karte als
  Station hinzufügen**, aus dem Menü der Karte oder aus ⋯ → **Rundgänge**. Schreiben Sie eine Notiz für die Station
  oder lassen Sie sie leer. Eine Station behält die Datei der Karte und ihre Zeilen: bei einer Deklarationskarte
  die Deklaration, sonst die Zeilen, die Sie ausgewählt haben, sonst die sichtbaren Zeilen.
- **Abspielen.** Wählen Sie ⋯ → **Rundgänge** ▸ **… abspielen** mit dem Namen des Rundgangs. Eine Leiste
  oben auf der Projektkarte zeigt *Station 3 von 9* und den Titel der Station, mit **‹ ›** zum
  Weiterschalten, oder `Ctrl+Right` / `Ctrl+Left` (`⌘` unter macOS) von der Projektkarte, der Leiste
  oder einer Notiz aus. Die Befehle der Palette *Projektkarte: Nächste Station des Rundgangs*
  (`projectMap.trailNext`), *Projektkarte: Vorherige Station des Rundgangs* (`projectMap.trailPrevious`)
  und *Projektkarte: Rundgang schließen* (`projectMap.trailClose`) tun dasselbe und lassen sich
  Tasten zuweisen.
- **Jede Station** öffnet ihre Karte an den Zeilen der Station, mit Ihrer Notiz daneben
  geheftet; eine Karte, die Sie während einer Station anheften, bleibt offen, wenn die Tour weiterzieht. Wenn Sie
  die Karte der Station schließen, sagt der Titel der Leiste *(Karte geschlossen)*, und ein Klick darauf
  zeigt die Station wieder.
- **Beenden** Sie ihn mit dem **×** der Leiste oder mit `Escape` auf der Projektkarte oder in der Leiste. Die
  Tour endet, bevor sich eine Karte schließt, und lässt die letzte Karte offen.
- **Bearbeiten.** **Bearbeiten** in der Leiste oder in ⋯ → **Rundgänge** öffnet die
  Stationen des Rundgangs in einer Karte über der Projektkarte. **Nach oben** und **Nach unten** (`Alt+Up` /
  `Alt+Down`), **Entfernen** (`Delete`), **Umbenennen…** und **Notiz…** ändern eine Station;
  **Ab hier abspielen** (`Enter` oder ein Doppelklick) startet die Tour dort, und
  **Rundgang umbenennen…** benennt den Rundgang um. Jede Änderung wird sofort gespeichert, es sei denn,
  die Datei hat sich inzwischen auf der Festplatte geändert (etwa durch einen Pull): Dann zeigt der Editor den
  Rundgang so, wie er jetzt ist, und speichert nichts.

### Rundgangdateien

- Eine neue Station kommt in den Rundgang, den Sie zuletzt angelegt, abgespielt oder bearbeitet haben; gibt es noch keinen,
  fragt Editora zuerst nach dem Namen eines neuen Rundgangs.
- Eine Rundgangdatei lässt sich von Hand benennen oder umbenennen.
- Eine Station, deren Datei verschwunden ist oder deren Zeilen hinter dem Ende ihrer Datei liegen, sagt
  das in der Statuszeile.
- Eine Rundgangdatei, die nicht gelesen werden kann, wird mit dem Grund aufgelistet und in Ruhe gelassen,
  und eine, die von einem neueren Editora geschrieben wurde oder mehr als 200 Stationen oder Felder hat,
  die Editora nicht kennt, lässt sich abspielen, aber nicht bearbeiten.
- Rundgänge brauchen einen lokalen Ordner.

## Große Ordner

- **Ein lokales Projekt.** Eine Spalte listet ihren **ganzen Ordner** auf, bis zu 50.000
  Einträge, sodass Sie einen Ordner mit Tausenden von Dateien von oben bis unten durchscrollen können.
  Ganze Ordner listen zusammen höchstens 60.000 Zeilen auf; darüber hinaus endet ein Ordner
  mit **+N weitere…**.
- **Ein [SSH-Projekt](/docs/remote).** Eine Spalte zeigt bis zu **300 Zeilen** eines
  Ordners und endet mit einer Zeile **+N weitere…**, die die nächsten 300 lädt; nachdem sie
  geladen sind, geht die Auswahl bei der ersten neuen Zeile weiter.
- Der Kopf einer Spalte lautet *gezeigt/gesamt*, wann immer ein Filter oder eine Grenze Zeilen
  ausblendet, und ihr eigener Filter durchsucht den ganzen Ordner, nicht nur die bereits
  geladenen Zeilen.

Die Projektkarte als Ganzes zeigt höchstens **1.200 Zeilen**; ein langer Ordner zählt als ein
Bildschirm voll davon, sodass er die anderen Spalten nicht verdrängt. Die Spalte, die Sie
gerade lesen, behält ihre Zeilen, wenn sich andere Spalten öffnen.

- Ist die Grenze erreicht, sagt die Statuszeile das, und ein Ordner, der nicht
  passt, bleibt mit einer Zeile **Nicht geladen** offen, bis Sie eine Spalte schließen; gibt es
  keine andere Spalte zum Schließen, tippen Sie in den Filter des langen Ordners, um den
  Rest zu finden.
- Ein leerer oder nicht lesbarer Ordner öffnet eine Spalte, die das sagt (ein nicht lesbarer auch
  in der Statuszeile).
- Ein Ordner auf einem langsamen oder hängenden Mount zeigt **Reagiert nicht**, statt
  die Projektkarte aufzuhalten; die Projektkarte wartet nicht noch einmal auf ihn.

Die Projektkarte listet einen Ordner nur dann erneut auf, wenn er sich geändert hat. Das Öffnen einer Datei aus der
Projektkarte oder der Wechsel zwischen den Fenstern von Editora liest Ihre Ordner nicht erneut, und
die Rückkehr aus einem anderen Programm prüft nur, welche sich geändert haben. Bei einem SSH-Projekt
wird die Auflistung eines Ordners 30 Sekunden lang wiederverwendet.

Dateien werden hier und im Projektbaum in natürlicher Reihenfolge sortiert (`note-2` vor `note-10`).
Ein Ordner, dessen Namen alle Hashes sind (ein Fuzz-Korpus, ein Cache, ein Objektspeicher),
wird in schlichter Zeichenreihenfolge sortiert, sodass Sie nach einem Hash-Präfix suchen können.

## Dateiverwaltung

Die Projektkarte arbeitet mit **einer Zeile auf einmal**: Ihr Kontextmenü, `F2` und `Delete` wirken auf
die ausgewählte Datei oder den ausgewählten Ordner, mit den Aktionen Neu, Umbenennen, Löschen und Verschieben des Baums.
Das Umbenennen in einen vergebenen Namen sagt das, und ein Umbenennen, das nur die Groß-/Kleinschreibung ändert,
funktioniert auf Festplatten, die Groß-/Kleinschreibung nicht unterscheiden. Mehrfachauswahl und Verschieben durch Ziehen gibt es im
[Projektbaum](/docs/workspace#projects), nicht auf der Projektkarte. Vorschau- und Notizkarten folgen einer
Datei, die Sie innerhalb von Editora umbenennen oder verschieben.

## Die Projektkarte drucken und exportieren

**Drucken…** und **PDF…** im Optionsmenü oder *Projektkarte: Drucken…*
(`projectMap.print`) und *Projektkarte: Als PDF exportieren…*
(`projectMap.exportPdf`) geben die **ganze Projektkarte** aus, nicht nur den sichtbaren Teil,
mit der aktuellen Richtung, den Filtern, den offenen Zweigen und den Spaltenpositionen. Die Spalten
sind hell, unabhängig vom Design.

- Offene Vorschau-, Notiz- und Überblickskarten, was an ihnen haftet, und ihre
  Verbindungslinien werden dort gedruckt, wo sie auf der Projektkarte stehen, so wie sie auf dem Bildschirm aussehen;
  die Seiten wachsen, um eine Karte jenseits der Spalten aufzunehmen.
- Eine Projektkarte, die breiter als hoch ist, kommt auf eine Seite im Querformat.
- Eine Projektkarte, die etwas zu groß für eine Seite ist, wird ein wenig verkleinert, mit Beschriftungen nicht
  kleiner als 6 pt; eine größere wird auf mehrere Seiten aufgeteilt, und die
  Statusleiste sagt, auf wie viele. Ein Druck oder PDF umfasst höchstens 40 Seiten: Eine größere
  Projektkarte wird verkleinert, bis sie hineinpasst, und die Statusleiste sagt das.
- Ein langer Ordner wird mit seinen ersten 300 Zeilen und einer Zeile **+N weitere** ausgegeben, nicht
  mit jeder Datei.
- Das PDF ist durchsuchbar: Jeder Name darin ist Text, sodass Suchen,
  Markieren und Kopieren eines PDF-Betrachters ihn erreichen.

Die Druckvorschau und der Speichern-Dialog öffnen sich über dem Kartenfenster. Siehe
[Drucken & PDF-Export](/docs/print-pdf) für die Vorschau und den Speichern-Dialog.

⋯ → **Exportieren** ▸ speichert die Projektkarte als Bild:

- **PNG…** speichert die ganze Projektkarte, einschließlich der aus dem Blick gescrollten Teile, so wie sie beim
  aktuellen Zoom aussieht, und in doppelter Größe, mit den Karten und ihren Verbindungslinien, aber ohne die Zoomleiste oder
  den Überblick. Eine sehr große Projektkarte wird kleiner gespeichert, bis zu 8.192 Pixel pro Seite.
- **SVG…** speichert die ganze Projektkarte, so angeordnet, wie Drucken und PDF sie anordnen, mit jedem
  Namen als Text, den Sie durchsuchen und kopieren können. Die offenen Karten lässt es weg.

Der Speichern-Dialog öffnet sich über dem Kartenfenster im Projektordner, und die Statuszeile
sagt, wohin die Datei gegangen ist.
