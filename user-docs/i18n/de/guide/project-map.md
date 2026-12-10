---
title: Projektkarte
description: "Durchsuchen Sie ein Projekt als Spalten auf einer Zeichenfläche, sehen Sie Dateien in Karten an, durchsuchen Sie die Projektkarte und finden Sie sich mit dem Überblick zurecht."
source: 6da82e76ffcf
---

Die Projektkarte zeigt das Projekt auf einer räumlichen Zeichenfläche, in einem **eigenen
Fenster**: eine Spalte pro Ordner, die Struktur einer Datei dahinter und schreibgeschützte
Codekarten, die die Code-Fragen des Editors neben der Projektkarte beantworten. Das
[Werkzeugfenster Projekt](/docs/workspace#projects) zeigt weiterhin den Baum.

## Schnellstart

1. Drücken Sie `Alt+Shift+1` (`⇧⌘1` unter macOS, `C-c o m` in Emacs), um das Kartenfenster zu öffnen.
2. Klicken Sie auf einen Ordner, um seine Spalte zu öffnen; klicken Sie auf eine Datei, um sie im Editor zu öffnen.
3. Klicken Sie auf das **Auge** einer Datei oder drücken Sie `Shift+Enter`, um eine schreibgeschützte Vorschaukarte zu erhalten.
4. Tippen Sie in **Karte durchsuchen…** (`Ctrl+F`, `C-s` in Emacs), um jede Datei, `@declaration` oder `%text` zu finden.
5. `Alt+Left` / `Alt+Right` gehen zurück und vorwärts; **?** listet jede Geste und jede Taste auf.

## Tastatur

Die Zeichenfläche lässt sich vollständig mit der Tastatur bedienen.

| Taste | Ergebnis |
| --- | --- |
| `Alt+Shift+1` (`⇧⌘1` unter macOS, `C-c o m` in Emacs) | Das Kartenfenster öffnen oder schließen, von überall aus |
| `Alt+F1` (`C-c o r` in Emacs) | Die aktive Datei auf der Projektkarte anzeigen, von überall aus |
| Pfeiltasten | Entlang der Flussrichtung bewegen (in einen Ordner, die Struktur einer Datei oder eine Deklaration; zurück zum übergeordneten Element) und zwischen Geschwistern |
| `Ctrl+N` / `Ctrl+P` | Das nächste oder vorherige Geschwister auswählen |
| `Page Down` / `Page Up` | Zehn Zeilen weiter, mit Halt am Ende der Spalte |
| `Home` / `End` | Die erste oder letzte Zeile der Spalte auswählen (`Shift+Home`: die erste Zeile der ersten Spalte) |
| Einen Namen tippen | Zur nächsten Zeile der Spalte springen, deren Name mit dem Getippten beginnt |
| `Enter` oder `Space` | Die ausgewählte Datei oder die Karte einer Deklaration öffnen oder den ausgewählten Ordner auf- oder zuklappen |
| `Shift+Enter` | Die Vorschaukarte der ausgewählten Datei oder Deklaration öffnen oder schließen |
| `Backspace` | Das übergeordnete Element auswählen (von der ersten Spalte aus den Projektordner) |
| `Alt+Left` / `Alt+Right` | Durch die besuchten Orte zurück- oder vorwärtsgehen |
| `Ctrl+F` (`⌘F` unter macOS, `C-s` in Emacs) | Das Suchfeld der Projektkarte fokussieren |
| `F3` / `Shift+F3` | Zum nächsten / vorherigen Suchtreffer gehen |
| `/` | Den Filter der aktuellen Spalte fokussieren; `Enter` dort kehrt beim ersten Treffer zur Projektkarte zurück |
| `Ctrl+0` (`⌘0` unter macOS) | Die ganze Projektkarte einpassen |
| `F2` | Die ausgewählte Datei oder den ausgewählten Ordner umbenennen |
| `Delete` | Die Auswahl löschen, wie im Baum |
| Menütaste oder `Shift+F10` | Das Kontextmenü der ausgewählten Zeile öffnen, mit Vorschau, Struktur, Persönliche Notizen, Abhängigkeiten, Spalte schließen und Andere Zweige schließen |
| `Alt`+Pfeiltasten / `Alt`+`Shift`+Pfeiltasten | In einer fokussierten Karte: sie verschieben / ihre Größe ändern |
| `Ctrl+F` (`⌘F` unter macOS, `C-s` in Emacs) | In einer fokussierten Karte: in der Karte suchen; `Enter` / `Shift+Enter` oder `F3` / `Shift+F3` gehen die Treffer durch |
| `Alt+Page Up` / `Alt+Page Down` | In einer Deklarationskarte: die vorherige / nächste Deklaration der Datei zeigen. In einer Dateikarte: den Cursor zur Deklaration davor / danach bewegen |
| `Ctrl+Right` / `Ctrl+Left` (`⌘` unter macOS) | Während ein Rundgang läuft: die nächste / vorherige Station |
| Menütaste oder `Shift+F10` | In einer fokussierten Karte: ihr Menü am Cursor öffnen (siehe [Code in einer Karte lesen](/docs/project-map-code#reading-code-in-a-card)) |
| `Alt+7` (Tastenbelegungen Emacs und IntelliJ; `⌘7` in IntelliJ unter macOS) | In einer fokussierten Karte: ihre Strukturspalte öffnen und hineinwechseln oder zurück zur Karte |
| `F12` / `Shift+F12` (Tastenbelegungen CUA und VS Code) | In einer fokussierten Karte oder auf einer Deklarationszeile: Zur Definition gehen / Verwendungen suchen, beantwortet als Karten auf der Projektkarte |
| `Ctrl+Shift`+Pfeiltasten | Die Tastatur zur nächstgelegenen Karte in dieser Richtung bewegen, von einer Karte oder von der ausgewählten Zeile aus |
| Taste für zuletzt geöffnete Dateien (`Ctrl+E` in IntelliJ, `Ctrl+R` in VS Code) | Nach Namen zu einer anderen offenen Karte wechseln |
| `F7` / `Shift+F7` | Die nächste / vorherige Änderung in der Karte Änderungen |
| `Escape` | In einer Karte: zuerst ihre Suchleiste schließen, dann die Karte. Auf der Projektkarte: einen laufenden Rundgang beenden, offene Karten schließen (keine angehefteten), dann die Suche leeren (Ihre Position bleibt; `Alt+Left` geht zurück zum Stand davor), dann zum Editorfenster zurückkehren |

Diese Tasten erreichen die Projektkarte in jeder Tastenbelegung, solange sie den Fokus hat, auch
Tastenkombinationen, die eine Tastenbelegung für etwas anderes verwendet, etwa `Ctrl+N` oder `Ctrl+0`. `Tab`
wechselt nur zwischen Bedienelementen, die Sie sehen können.

**Jede Zeile und jede Schaltfläche der Projektkarte ist ein Befehl.** Die Optionen und
Einträge des ⋯-Menüs, die Filter und **Zurücksetzen**, die Zoomleiste, die Pfeile und die
Liste der Suchergebnisse, Versteckte anzeigen, Sperre und Schließen einer Spalte, die Zeilen der Menüs einer Zeile, einer
Deklaration und einer Karte, die Schaltflächen, die Suchleiste und die Leiste einer Karte sowie die
Leisten und Menüs der Karten Änderungen, Verlauf, Abhängigkeiten, Code-Metriken und Symbolgraph
haben jeweils einen *Projektkarte:*-Befehl (`projectMap.toggleFollowDebugger`,
`projectMap.showSymbolGraph`, `projectMap.cardPin`, …).

- Führen Sie sie aus der Befehlspalette aus oder weisen Sie ihnen unter Einstellungen → Tastenbelegungen
  Tasten zu; eine Menüzeile zeigt ihre Taste.
- Jeder wirkt auf das, worauf die Tastatur der Projektkarte gerade steht: die ausgewählte Zeile, die Karte, die
  Stelle in einer Karte.
- Arbeitsansichten, Rundgänge, die Orte der Pfadleiste und die offenen Karten werden
  aus einer Liste gewählt (`projectMap.showWorkingSet`, `projectMap.playTrail`,
  `projectMap.breadcrumb`, `projectMap.switchCard`).
- Wo die Zeile oder Schaltfläche nichts bewirken würde, sagt die Statuszeile der Projektkarte, warum.

## Das Kartenfenster

Klicken Sie auf **Karte** neben dem Suchfeld des Werkzeugfensters Projekt, drücken Sie
`Alt+Shift+1` (`⇧⌘1` unter macOS, `C-c o m` in Emacs) oder führen Sie *Projekt:
Projektkartenfenster öffnen / schließen* (`project.toggleMapView`) aus, um es zu öffnen; ist es
bereits offen, kommt es nach vorn. Die Taste und der Befehl funktionieren auch bei geschlossenem
Werkzeugfenster Projekt und schließen das Kartenfenster, wenn es das Fenster ist, das gerade
verwendet wird.

![Das Kartenfenster: Spalten für die Ordner debug, java und src, eine Spalte mit dem Titel main / java / com / example / shelf für eine Kette von Ordnern mit nur einem Kind, darin Shelf.java ausgewählt, die Strukturspalte der Datei und eine Spalte, die Record, Feld, Konstruktor und Methoden der Klasse Shelf auflistet](/screenshots/docs/project-map.png "Die Projektkarte folgt der geöffneten Datei: eine Spalte pro Ordner, Ordner mit nur einem Kind zu einer Spalte verkettet und die Struktur einer Datei dahinter.")

- **Ein eigenes Fenster.** Das Kartenfenster lässt sich in der Größe ändern und kann neben dem Editorfenster
  oder auf einem anderen Bildschirm stehen. Es bleibt nicht über dem Editorfenster:
  Das Öffnen einer Datei aus der Projektkarte holt das Editorfenster nach vorn. Es schließt sich mit
  seinem Editorfenster oder Projekt.
- **Gemerkt.** Ob das Fenster offen war, wo und ob es
  maximiert war, wird pro Arbeitsbereich gespeichert, sodass ein Arbeitsbereich, in dem die Projektkarte zuletzt
  offen war, sie wieder öffnet, auch bei geschlossenem Werkzeugfenster Projekt.
- **Ohne Projekt** bleibt die Projektkarte auf dem Ordner, für den Sie sie geöffnet haben, während Sie
  Dateien öffnen und Tabs wechseln; schließen und öffnen Sie sie erneut, um den Ordner des aktuellen Tabs
  abzubilden.
- **Eine eigene Statuszeile.** Alles, was die Projektkarte Ihnen mitzuteilen hat, erscheint in der
  Statuszeile unter der Projektkarte, nicht im Editorfenster: ein Ordner, den sie nicht lesen kann,
  die Zeilengrenze, was die Suche gefunden hat, und das Ergebnis eines Verschiebens, eines Rückgängig oder
  eines Löschens.
- **Hilfe.** Die Schaltfläche **?** listet jede Mausgeste und jede Taste auf, einschließlich Karten,
  Notizen, der Suche und wie Sie herausfinden, wo Sie sind, in Ihrer Sprache.
- **Screenreader** lesen die Zeilen auf dem Bildschirm als Baum, und die ausgewählte Zeile hat
  den Fokus des Readers. Sie sagen ihre Zustände an, den Ordner, in dem sie liegt, ihre Position
  unter den sichtbaren Zeilen und während einer Suche, der wievielte Treffer sie ist („Treffer 2 von
  14“).

## Spalten

Die Projektkarte zeigt das Projekt als Spalten im Miller-Stil: Die Auswahl eines Ordners zeigt
seine Kinder in der nächsten Spalte, und mehrere offene Zweige stehen nebeneinander,
ohne sich zu vermischen.

Die erste Spalte listet die eigenen Dateien und Ordner des Projekts unter dem Namen des
Projekts auf. Klicken Sie auf diesen Titel (oder das erste Element der Pfadleiste), um den Projektordner auszuwählen,
und klicken Sie mit der rechten Maustaste darauf, um das Menü des Ordners zu öffnen.

Eine Kette von Ordnern mit nur einem Kind, etwa `src/main/java/com/acme` in einem
Java-Projekt, öffnet sich mit einem Klick und erscheint als **eine Spalte** mit dem Titel
`src / main / java / com / acme`; jeder Ordner der Kette steht weiterhin in der
Pfadleiste.

- **Klicken Sie auf eine Datei**, um sie in einem Editor-Tab zu öffnen. Wenn Sie Dateien lieber
  mit einem Klick auswählen und mit einem Doppelklick oder `Enter` öffnen möchten, schalten Sie **Einfacher Klick
  öffnet Dateien** im ⋯-Menü aus.
- **Klicken Sie auf einen Ordner**, um ihn auszuwählen und seine Spalte zu zeigen; ein Klick auf einen Ordner, der
  bereits offen ist, wählt ihn aus und holt seine Spalte ins Bild. Der
  **Pfeil** eines Ordners klappt ihn auf oder zu, und das **×** einer Spalte schließt diesen Zweig
  (eine ganze Ordnerkette auf einmal).
- ⋯ → **Alle einklappen** räumt die Projektkarte bis auf den Pfad auf, auf dem Sie sich befinden: Es schließt
  jede Spalte außer der ersten und denen, die zur Auswahl führen, samt den
  Karten, die aus ihnen geöffnet wurden. **Andere Zweige schließen** einer Zeile behält nur den Weg zu
  dieser Zeile.
- ⋯ → **Richtung** legt die Richtung fest: Links → Rechts (der Standard), Rechts → Links,
  Oben → Unten oder Unten → Oben. Die Richtung der Verbindungslinien und die Navigation mit den Pfeiltasten
  ändern sich gemeinsam, und die Richtung wird pro Arbeitsbereich gespeichert.
- Ziehen Sie einen Spaltenkopf, um die Spalte neu zu positionieren, und verwenden Sie ihr Schloss, um versehentliches
  Verschieben zu verhindern. Das Schloss erscheint nur, während Sie diese Spalte benutzen (der Mauszeiger ist darüber
  oder die Tastatur ist darin), oder sobald sie gesperrt ist.
- Spalten passen ihre Breite dem längsten geladenen Namen an, bis zu einer Grenze. Ein längerer
  Name wird dort gekürzt, wo er sich von seinen Nachbarn unterscheidet, wobei seine
  Endung erhalten bleibt, sodass ähnliche Namen unterscheidbar bleiben; der Tooltip zeigt den vollständigen Namen.
- Ignorierte, Abhängigkeits- (`node_modules`), eingebundene (vendored) und generierte Dateien und Ordner
  werden **abgeblendet dargestellt**, und ihr Tooltip sagt, warum. ⋯ → **Ignoriertes und
  Generiertes ausblenden** nimmt sie von der Projektkarte.
- Klicken Sie auf das **Struktursymbol** einer Datei, direkt vor dem Auge, um eine Spalte mit
  ihren Klassen, Methoden oder Überschriften zu öffnen. Siehe [Dateistruktur](/docs/project-map-code#file-structure).

Versteckte (Punkt-)Dateien folgen **Einstellungen → Arbeitsbereich → Versteckte Dateien im
Projektbaum anzeigen**, was standardmäßig eingeschaltet ist: `.github/`, `.editorconfig`,
`.gitignore` und `.env` sind Projektdateien. Das eigene `.git` des Repositorys wird nie
aufgeführt, ob die Einstellung an oder aus ist. Das Kontrollkästchen **Versteckte anzeigen** einer Spalte
überschreibt die Einstellung nur für diesen Ordner.

### Verschieben und Zoomen

- Ziehen Sie an einer beliebigen Stelle, um die Ansicht zu verschieben, auch von einer Zeile aus, und zoomen Sie mit dem Mausrad
  um den Mauszeiger; `Shift` oder `Alt` mit dem Mausrad verschiebt stattdessen.
- **Einpassen**, **Auswahl zentrieren** und **Zurücksetzen** richten die Anordnung neu aus. Der Zoom reicht
  von 15 % bis 225 %, sodass Einpassen auch eine große Projektkarte zeigen kann.
- Unter 60 % werden die Spalten zu **beschrifteten Blöcken**: Jede Zeile ist ein Balken, Treffer
  sind in der Akzentfarbe, und jede Spalte ist mit ihrem Titel beschriftet, damit, wie
  viele Einträge sie auflistet und wie viele davon passen.
- Der Überblick in der Ecke lässt sich anklicken oder ziehen; er bleibt auf der Projektkarte und
  ist in kleinen Fenstern ausgeblendet. Wenn die Zoomleiste oder der Überblick eine Zeile
  unter dem Mauszeiger verdeckt, wird er durchscheinend und lässt den Mauszeiger zu dieser Zeile durch.

### Filter

Filtern Sie global nach dem Zustand geöffnet, ungespeichert, von Git geändert, mit Lesezeichen, Persönliche Notizen,
**Probleme** oder **TODOs** und nach Dateityp. Treffer und die Ordner, die sie enthalten,
bleiben hervorgehoben, während alles andere verblasst (aber lesbar bleibt) oder mit
**Rest ausblenden** ganz verschwindet. Der Git-Chip umfasst auch die Dateien in einem neuen, nicht verfolgten
Ordner. **Zurücksetzen** schaltet die Filter aus und leert die Suche. Jede Spalte außer der
Wurzel hat außerdem einen unscharfen Namensfilter und ein Kontrollkästchen **Versteckte anzeigen**.

**Rest ausblenden**, ein Kontrollkästchen in der Filterzeile, nimmt die Zeilen, auf die ein Filter
nicht passt, von der Projektkarte, statt sie verblassen zu lassen, sodass nur die Treffer und die
Ordner, die zu ihnen führen, bleiben. Ohne aktiven Filter bewirkt es nichts.

- Ausgeblendete Zeilen werden immer gezählt: Ein bernsteinfarbenes Abzeichen **N Zeilen ausgeblendet** erscheint
  neben dem Kontrollkästchen, und die Anzahl im Kopf jeder Spalte lautet *gezeigt/gesamt* (zum
  Beispiel `1/5`).
- Eine kursive Zeile *N ausgeblendet* steht unter den Zeilen der Spalte oder auf ihrer leeren Zeile,
  wenn in der Spalte nichts übrig ist.
- Die Zeilen **+N weitere…** und **Leerer Ordner** bleiben, und die offenen Spalten eines ausgeblendeten Ordners
  verschwinden mit ihm.
- Deaktivieren Sie das Kontrollkästchen, um die verblassten Zeilen zurückzuholen. Die Wahl wird pro
  Arbeitsbereich gespeichert.

### Das Optionsmenü

Das **Optionsmenü (⋯)** enthält, in drei Gruppen:

- die Optionen **Aktuellen Zoom beibehalten**, **Neue Spalte fokussieren**, **Einfacher Klick öffnet
  Dateien**, **Ordnerketten zusammenfassen**, **Kompakte Zeilen**, **Ignoriertes und
  Generiertes ausblenden**, **Letzte Änderungen zeigen**, **Abhängigkeiten der Auswahl zeigen**,
  **Dem Debugger folgen**, **Aufrufer als Karten zeigen**, **Karten beiseiteschieben**, **Alle geöffneten persönlichen
  Notizen ausblenden**, **Geöffnete Datei immer auswählen**, **Richtung ▸** und **Höchstzahl offener Karten ▸**;
- **Aktive Datei anzeigen**, **Projektüberblick**, **Projektabhängigkeiten**,
  **Code-Metriken des Projekts**, **Änderungen prüfen**, **Offene Karten**, **Karten aufräumen**,
  **Karten sammeln**, **Alle einklappen**, **Arbeitsansichten ▸** und **Rundgänge ▸**;
- **Drucken…**, **PDF…** und **Exportieren ▸**.

Aktuellen Zoom beibehalten, Neue Spalte fokussieren, Einfacher Klick öffnet Dateien, Ordnerketten
zusammenfassen, Dem Debugger folgen, Aufrufer als Karten zeigen und Karten beiseiteschieben sind standardmäßig eingeschaltet; jede Ein/Aus-Option außer
Alle geöffneten persönlichen Notizen ausblenden wird pro Arbeitsbereich gespeichert.

Mit Aktuellen Zoom beibehalten und Neue Spalte fokussieren behält das Öffnen eines Ordners den
aktuellen Maßstab bei und holt seine neue Spalte ins Bild, und eine neue Karte wird im
Fenster zentriert. Wird das Beibehalten des Zooms ausgeschaltet, kehrt das Einpassen an den Inhalt zurück, wenn sich die Projektkarte
ausdehnt.

**Kompakte Zeilen** bringt mehr Zeilen auf den Bildschirm; jede Spalte zeigt dann ihren Filter,
Versteckte anzeigen und das Schloss nur, solange der Mauszeiger über ihr ist, sie die Auswahl enthält
oder eines davon gesetzt ist.

### Zeilenmenüs

Klicken Sie mit der rechten Maustaste auf einen Knoten für **Vorschau**, **Struktur anzeigen**, **Persönliche Notizen**,
**Spalte schließen** und **Andere Zweige schließen**, dann dieselben Aktionen für Neu, Maven, Umbenennen,
Löschen, Anzeigen, Terminal, Lokaler Verlauf und Git, die im Baum verfügbar sind.

- Das Menü einer Datei ergänzt **Zugehöriger Test / Gegenstand**, das eines Ordners **Im Ordner
  suchen…** und Git ▸ **Git-Verlauf anzeigen** (siehe
  [Dem Code folgen](/docs/project-map-code#following-the-code)).
- Eine Datei oder ein Ordner hat außerdem **Permalink kopieren**; ein Ordner oder eine Quelldatei
  **Abhängigkeiten**, ein Ordner **Code-Metriken** und eine geänderte Datei oder ein geänderter Ordner
  **Änderungen zeigen** (siehe [Abhängigkeiten und Code-Metriken](/docs/project-map-review#dependencies-and-code-metrics)
  und [Änderungen prüfen](/docs/project-map-review#reviewing-changes)).
- Umbenennen, Neuer Ordner, Löschen, Verschieben rückgängig machen und Anzeigen bleiben im Kartenfenster und
  fragen dort nach; ein Ordner oder eine Datei, die aus der Projektkarte angelegt wird, wird dort gezeigt und ausgewählt.
  Die anderen Aktionen holen das Editorfenster nach vorn.

## Vorschaukarten

Klicken Sie auf das **Auge** einer Datei (oder wählen Sie sie aus und drücken Sie `Shift+Enter`), um eine verschiebbare,
in der Größe veränderbare, syntaxhervorgehobene, schreibgeschützte Vorschaukarte in der Schrift des Editors zu erhalten;
klicken Sie erneut auf das Auge oder drücken Sie erneut `Shift+Enter`, um sie zu schließen.

- Die Vorschau verwendet ungespeicherten Puffertext, wenn vorhanden, sagt das und folgt
  späteren Änderungen. **Öffnen** macht daraus einen normalen Editor-Tab.
- Eine Codekarte öffnet sich hinter dem Lizenzkopf der Datei.
- Das Abzeichen Persönliche Notizen einer Datei öffnet ihre Vorschaukarte mit den Notizen
  daneben (siehe [Notizen an Karten](/docs/project-map-review#notes-on-cards)). Das Abzeichen eines Ordners öffnet eine
  bearbeitbare Notizkarte für den Ordner.

![Eine schreibgeschützte Vorschaukarte für Shelf.java auf der Projektkarte, hinter der Spalte der Datei geöffnet und über eine Verbindungslinie mit ihrer Zeile verbunden, mit syntaxhervorgehobenem Java, der letzten Änderung der Datei und den Schaltflächen der Karte in ihrem Kopf](/screenshots/docs/project-map-card.png "Eine Vorschaukarte öffnet sich in Flussrichtung der Projektkarte, hinter der Spalte der Datei.")

Karten sind für einen kurzen Blick neben der Projektkarte gedacht; **Öffnen** bringt die Datei zum Lesen und
Bearbeiten in den Editor. Das Schloss einer Karte sagt das: *Vorschau – schreibgeschützt; zum Bearbeiten
öffnen*.

### Wo sich eine Karte öffnet

Eine Karte, ob Code oder Notiz, öffnet sich so wie eine neue Spalte: hinter der Spalte ihrer Zeile
in Flussrichtung der Projektkarte (rechts davon, wenn die Projektkarte von links nach rechts verläuft, darunter,
wenn sie nach unten verläuft, und so weiter), auf Höhe ihrer Zeile und hinter jeder Spalte oder Karte,
die dort bereits offen ist.

- Eine zweite Karte, die aus einer Zeile derselben Spalte geöffnet wird, richtet sich an der ersten aus:
  an derselben linken Kante und darunter, wenn die Projektkarte seitwärts verläuft, an derselben
  Oberkante und daneben, wenn sie nach oben oder unten verläuft.
- Die Projektkarte verschiebt sich dann so, dass die Karte in der Mitte des Fensters steht und ihre Zeile
  weiterhin sichtbar bleibt. Das folgt **Neue Spalte fokussieren** im Optionsmenü (⋯), wie
  bei Spalten.
- Mit ausgeschaltetem Neue Spalte fokussieren verschiebt sich die Projektkarte nie für eine Karte: Eine Karte öffnet sich hinter
  ihrer Spalte, wenn im Fenster Platz ist, und sonst neben der
  Spalte, auf Höhe ihrer Zeile, ohne die Ordner zu verdecken, die zur
  Datei führen, die Stelle, an der sich ihre nächste Spalte öffnen wird, die Zoomleiste oder den
  Überblick.
- Eine Deklarationskarte, die aus der Strukturspalte einer Karte geöffnet wird, öffnet sich rechts davon,
  auf Höhe ihrer Zeile, und eine, die aus der Strukturspalte der Projektkarte geöffnet wird, öffnet sich hinter
  dieser Spalte.
- **In freien Bereich verschieben** im Menü einer Karte platziert sie neu.
- **Karten gehen einander aus dem Weg.** Wenn sich eine Codekarte öffnet oder Sie
  sie ziehen, in der Größe ändern oder mit den Tasten verschieben, weichen die Karten, die sie verdeckt,
  quer zur Flussrichtung der Projektkarte aus (nach unten oder oben, wenn sie seitwärts verläuft, nach rechts oder links, wenn sie
  nach unten oder oben verläuft), und schieben ihrerseits die Karten weg, die sie dann verdecken. Die Karte, die Sie
  bewegt haben, bleibt, wo Sie sie hingesetzt haben. Eine Karte, die über den oberen Rand der Projektkarte
  (oder über ihren linken Rand hinaus) geschoben würde, weicht stattdessen in die andere Richtung aus, sodass ihre Titelleiste in
  Reichweite bleibt. Schalten Sie das mit ⋯ → **Karten beiseiteschieben** aus;
  Karten, die aus einer Arbeitsansicht oder der letzten Sitzung zurückgeholt werden, schieben nie.
- ⋯ → **Karten aufräumen** verschiebt die Karten, die einander verdecken, bis keine mehr eine andere verdeckt.
  Jede bewegt sich quer zur Flussrichtung der Projektkarte (nach unten, wenn sie seitwärts verläuft, nach rechts, wenn sie
  nach unten oder oben verläuft), an der Karte vorbei, die sie verdeckt hat, mit ihrer Strukturspalte und ihren
  Notizen; Karten, die nichts verdecken, bleiben, wo sie sind.
- ⋯ → **Karten sammeln** ordnet jede offene Karte in Reihen im Fenster an, die zuletzt
  verwendete zuerst, frei von Zoomleiste und Überblick: ein schneller Weg zurück
  zu Karten, die beim Verschieben zurückgeblieben sind. Reihen, die nicht passen, gehen darunter weiter.

### Zwischen Karten wechseln

Vorschau- und Notizkarten liegen auf der Projektkarte wie Spalten: Das Verschieben nimmt sie mit,
das Zoomen skaliert sie mit den Spalten um sie herum, und Sie können eine Karte über den
Rand des Fensters hinausziehen und später wieder zu ihr zurückschieben.

- Der Überblick markiert jede offene Karte, und ⋯ → **Offene Karten** listet sie auf, die
  zuletzt verwendete zuerst; klicken Sie auf eine Markierung oder wählen Sie einen Eintrag, um diese Karte wieder
  ins Bild zu holen, mit der Tastatur darin.
- **Karte wechseln…**, das Erste in diesem Menü, oder die Taste für zuletzt geöffnete Dateien, auf der Projektkarte gedrückt
  (`Ctrl+E` in der IntelliJ-Tastenbelegung, `Ctrl+R` in der von VS Code), listet die offenen Karten
  nach Namen auf, beginnend bei der, in der Sie zuvor waren: Tippen Sie zum Filtern, `Enter`, um
  dorthin zu gehen.
- `Ctrl+Shift`+Pfeiltasten bewegen die Tastatur zur nächstgelegenen Karte in dieser
  Richtung, von einer Karte oder von der ausgewählten Zeile der Projektkarte aus; die Projektkarte bewegt sich nur,
  wenn diese Karte teilweise außer Sicht ist.
- Bei fokussierter Karte verschieben `Alt`+Pfeiltasten sie, und `Alt`+`Shift`+Pfeiltasten
  ändern ihre Größe. Die Ecke zum Ändern der Größe einer Karte bleibt bei jedem Zoom unter dem Mauszeiger.
- Karten, die Zoomleiste und der Überblick verdecken einander nie. Jede Karte behält außerdem
  eine lebende Verbindungslinie zu ihrer Quellzeile.

### Was eine Karte zeigt

- Bildvorschauen unterstützen gängige Bitmap-Formate.
- Die Karte einer Binärdatei zeigt deren Größe, Typ und Datum mit **Im Dateimanager
  anzeigen** statt ihrer Bytes.
- Eine sehr lange Datei wird für ihre ersten Zeilen eingefärbt, und die Karte sagt, für wie
  viele. Eine Karte, die an ihrer Anzeigegrenze abgeschnitten ist, sagt, wie viel sie zeigt (*Zeigt Zeilen
  1–7.515 von 9.135*), und endet mit einer Zeile, *Die Vorschau endet hier; mit Öffnen den Rest
  lesen*, die die Datei öffnet, wenn Sie darauf klicken.
- Die eigenen Schaltflächen **−** und **+** einer Text- oder Bildkarte skalieren ihren Inhalt zusätzlich zum
  Zoom der Projektkarte, sodass eine Karte lesbar bleiben kann, wenn die Projektkarte herausgezoomt ist.

Standardmäßig sind höchstens **acht Karten** gleichzeitig offen, Vorschauen und Notizen
zusammen; das Öffnen einer weiteren ersetzt die am längsten nicht verwendete, die nicht
angeheftet ist. ⋯ → **Höchstzahl offener Karten ▸** wählt eine andere Grenze (6, 8, 12, 16 oder 24),
die pro Arbeitsbereich gespeichert wird; **Projektkarte: Mehr offene Karten** und **Weniger offene
Karten** schalten durch sie. Das Senken schließt die am längsten nicht verwendeten nicht angehefteten
Karten über der neuen Grenze. Eine Frage, die als Karten beantwortet wird (Verwendungen suchen, Aufrufer…),
öffnet zwei weniger als die Grenze, standardmäßig sechs. Jede offene Codekarte ist ein eigener lebender
Editor mit etwa 2,3 MB Speicher, sodass eine höhere Grenze Speicher kostet, nicht
Geschwindigkeit. Die Karten Überblick, Änderungen, Verlauf, Abhängigkeiten, Code-Metriken, Symbolgraph
und Dokumentation gibt es jeweils einmal, und sie zählen nicht zur Grenze.

- **Heften Sie** eine Karte über ihre Titelleiste **an** oder mit **Karte** ▸ **Karte anheften** in ihrem Menü, um
  sie offen zu halten, bis Sie sie mit ihrem eigenen **×** schließen: Sie wird nie geschlossen, um
  Platz zu schaffen, und das Schließen ihres Ordners, **Alle einklappen**, **Andere Zweige schließen**,
  `Escape` auf der Projektkarte oder ein weiterziehender Rundgang lassen sie alle offen. Wenn jede Karte
  angeheftet ist, wird eine neue Karte abgelehnt, und die Statuszeile bittet Sie, eine zu lösen.
- **Suchen Sie in einer Karte** mit `Ctrl+F` (`⌘F` unter macOS, `C-s` in Emacs), während die
  Karte die Tastatur hat, oder mit **In Karte suchen…** in ihrem Menü. Eine Suchleiste öffnet sich
  unter der Titelleiste mit *k von N*, Zurück und Weiter sowie **Aa** für Groß-/Kleinschreibung
  beachten. Jeder Treffer wird hervorgehoben, der aktuelle stärker. `Enter` und
  `Shift+Enter` (oder `F3` und `Shift+F3`) gehen die Treffer durch. `Escape`
  schließt die Suchleiste, wobei der Treffer ausgewählt bleibt; ein zweites `Escape` schließt
  die Karte.
- **Wer sie zuletzt geändert hat.** In einem Git-Projekt endet die Statuszeile einer Karte mit der
  letzten Änderung an ihrer Datei oder an den Zeilen einer Deklarationskarte: *Letzte Änderung: Ada,
  vor 3 Tagen*. Fahren Sie mit der Maus darüber, um den Betreff des Commits zu sehen. **Annotieren**, im Untermenü
  **Git** ▸ des Kartenmenüs neben **Git-Verlauf der Datei anzeigen**, öffnet die Datei mit
  [Blame-Annotationen](/docs/git#blame).

## Die Projektkarte durchsuchen

Das Kartenfenster hat ein eigenes Suchfeld, **Karte durchsuchen…**, oben (das
Feld des Werkzeugfensters Projekt filtert nur den Baum). `Ctrl+F` (`⌘F` unter macOS,
`C-s` in Emacs) springt im Kartenfenster dorthin. Die Suche umfasst **das ganze
Projekt**, bis zu 200.000 Dateien und 64 Ebenen tief, und antwortet schon beim Tippen.

- Tippen Sie einen **Namen**, um Dateien und Ordner zu finden. Ein passender Ordner wird ausgewählt und
  geöffnet.
- Tippen Sie einen Teil eines **Pfads**, etwa `core/v1/types.go` oder `cmd/kube-scheduler`,
  um einen häufigen Dateinamen einzugrenzen; mehrere Wörter müssen alle auf den Pfad passen. Beenden Sie die
  Anfrage mit `/`, um nur Ordner zu finden.
- Beginnen Sie mit **`#`**, um nur Dateien zu finden, oder mit **`@`**, um Deklarationen zu finden
  (`@NewScheduler`), wie in [Überall suchen](/docs/navigation#search-everywhere).
  Eine Deklaration wird in der Strukturspalte ihrer Datei gezeigt.
- Beginnen Sie mit **`%`**, um **Text in den Dateien** zu finden (`%needle`) statt in ihren
  Namen. Die Dateien, die ihn enthalten, heben sich auf der Projektkarte ab, und jeder Schritt durch
  die gefundenen Zeilen öffnet die Karte der Deklaration, die die Zeile enthält, mit
  ausgewähltem Text. Der nächste Schritt ersetzt diese Karte, es sei denn, Sie behalten sie mit
  `Ctrl+Enter`, verschieben sie oder heften sie an. In Dateien suchen (`search.inFiles`), im
  Kartenfenster ausgelöst, startet dieselbe Suche, und **Im Ordner suchen…** auf einem Ordner der
  Projektkarte startet sie beschränkt auf diesen Ordner; die Statuszeile nennt den durchsuchten
  Ordner.

Der beste Treffer kommt zuerst: der exakte Name, dann ganze Wörter, dann
Teiltreffer; ein Name in der Schreibweise, die Sie getippt haben; Quelltext vor Tests, Fixtures, Ressourcen
und Dokumentation; Ihr Code vor eingebundenem (vendored) Code; und eine `README.md` auf oberster Ebene vor
verschachtelten. Eine Anfrage aus einem Zeichen filtert nur, was bereits auf der Projektkarte ist;
tippen Sie mindestens zwei Zeichen, um das ganze Projekt zu durchsuchen. Die Anfrage
passt auch auf die Deklarationen in offenen Strukturspalten.

Während eine Anfrage sucht, zählt ein **Ergebnisstreifen** unter dem Suchfeld die
Treffer (*3 von 49*), mit Schaltflächen für Zurück und Weiter und einer Dropdown-Liste aller
Treffer mit ihrem Ordner; Ordner und Deklarationen sind markiert.

| Taste (im Suchfeld) | Ergebnis |
| --- | --- |
| `Enter` / `Shift+Enter` | Zum nächsten / vorherigen Treffer gehen (beide springen am Ende um) |
| `F3` / `Shift+F3` | Dasselbe, auch auf der Projektkarte |
| `Ctrl+Enter` (`⌘Enter` unter macOS) | Den aktuellen Treffer öffnen: eine Datei im Editor, eine Deklaration in ihrer Karte |

Grenzen halten eine breite Suche lesbar:

- Die Suche behält die besten 2.000 Treffer und öffnet nur die Ordner der **besten
  30**, sodass eine breite Suche die Projektkarte nicht in einen Turm aus Spalten verwandelt;
  der Schritt zu einem späteren Treffer öffnet dessen Ordner.
- Während einer Suche lautet die Zeile **+N weitere** einer Spalte **+N ohne Treffer**, sodass kein
  Treffer dahinter verborgen bleibt.
- Die Statuszeile sagt, wenn mehr gepasst haben, als behalten wurden, und wenn die Suche
  nicht das ganze Projekt erreicht hat (sie listet bis zu 200.000 Dateien auf, 64 Ebenen
  tief), und der Streifen zeigt dann *unvollständig*.
- Wenn nichts passt, nennt **Keine Datei passt** Ihre Anfrage. Solange **.gitignore-Dateien
  und -Ordner von der Suche ausschließen** (Einstellungen → Suche) eingeschaltet ist, werden ignorierte
  Dateien nicht durchsucht, und Keine Datei passt sagt das.
- Bei einem [SSH-Projekt](/docs/remote) listet der Host die Dateien des Projekts mit einem einzigen
  Befehl auf.

**Das Leeren der Suche behält Ihre Position.** Drücken Sie `Escape`, das **×** des Felds oder
**Zurücksetzen**: Die Zeile, zu der die Suche Sie gebracht hat, bleibt ausgewählt, und die Ordner, die
zu ihr führen, sowie alle, die Sie während der Suche geöffnet haben, bleiben offen. **Zurück** bringt Sie
dorthin zurück, wo Sie vor der Suche waren.

## Sich zurechtfinden

**Zurück** und **Vorwärts** (`Alt+Left` / `Alt+Right`) gehen durch die **Orte**,
die Sie besucht haben: Dateien, die Sie geöffnet oder in der Vorschau angesehen haben, wo eine Suche gelandet ist, Anzeigen von Dateien,
Sprünge über die Pfadleiste und Zeilen, die Sie angeklickt haben, sowie die Karten, durch die Sie
[dem Code gefolgt](/docs/project-map-code#following-the-code) sind, in der Reihenfolge Ihrer Besuche.

- Eine Folge von Pfeiltasten ist ein Schritt, sodass Zurück dorthin zurückkehrt, wo die Folge begann.
- Derselbe Verlauf bedient die Schaltflächen, `Alt+Left` / `Alt+Right` auf der Projektkarte
  und Zurück und Vorwärts Ihrer Tastenbelegung (`nav.back`, `nav.forward`), überall
  im Kartenfenster gedrückt, auch in einer Karte; sie bewegen nie den Editor.
- Eine Karte kommt mit ihrem Cursor dort zurück, wo Sie ihn gelassen haben, und eine, die Sie inzwischen
  geschlossen haben, öffnet sich wieder an dieser Zeile.
- Klicken Sie mit der rechten Maustaste auf eine der beiden Schaltflächen oder führen Sie *Projektkarte: Verlauf…*
  (`projectMap.history`) aus, um die Liste der Orte zu sehen; der Ort einer Karte sagt, an welcher
  Zeile sie war.

*Projektkarte: Aktive Datei anzeigen* (`projectMap.revealActiveFile`; `Alt+F1`,
`C-c o r` in Emacs) öffnet das Kartenfenster oder holt es nach vorn und wählt die
Datei aus, die Sie gerade bearbeiten.

- Die Schaltfläche mit dem **Fadenkreuz** nach der Pfadleiste und ⋯ → **Aktive Datei anzeigen**
  tun dasselbe, und **In der Karte zeigen** in
  [Überall suchen](/docs/navigation#search-everywhere) tut es für die
  hervorgehobene Datei.
- Um eine andere Datei auf der Projektkarte zu finden, klicken Sie mit der rechten Maustaste auf ihren Editor-Tab oder auf die Datei im
  Projektbaum und wählen Sie **In der Karte anzeigen**.
- Schalten Sie **Geöffnete Datei immer auswählen** im ⋯-Menü ein, damit die Projektkarte
  jeder Datei folgt, die Sie öffnen. Eine Projektkarte, die ohne Auswahl geöffnet wird, beginnt bei der aktuellen
  Datei.

Eine angezeigte Zeile wird, wie eine Suchlandung oder ein Schritt zurück, ein Drittel
der Höhe von oben gezeigt, mit den Ordnern, die zu ihr führen (wobei auf nicht weniger als 70 % herausgezoomt wird, wenn
das mehr zeigt), und blinkt kurz auf (nicht, wenn die Systemeinstellung für reduzierte Bewegung
eingeschaltet ist).

In einer Spalte **tippen Sie die ersten Buchstaben eines Namens**, um dorthin zu springen; eine Pause von einer Sekunde
beginnt von vorn, und derselbe Buchstabe noch einmal geht zur nächsten Zeile mit diesem
Anfangsbuchstaben. `Home` und `End` gehen zur ersten und letzten Zeile der Spalte.

### Projektüberblick

Wenn die Projektkarte in einer Sitzung zum ersten Mal einen Ordner zeigt (nicht erneut, wenn Sie das
Fenster schließen und später in derselben Sitzung wieder öffnen), zeigt eine Karte **Projektüberblick**
seine README, sein Build-System und seine Module, Sprachen, Ordner der obersten Ebene mit ihren
Dateianzahlen, wahrscheinliche Einstiegspunkte und wo die Tests und die Dokumentation liegen. Klicken Sie auf einen
dieser Einträge, um ihn auf der Projektkarte zu sehen.

- Sie öffnet sich vor der eigenen Spalte des Projekts, in Flussrichtung der Projektkarte gesehen (links davon,
  rechts davon, darüber oder darunter), und die Projektkarte rückt gerade so weit zur Seite, dass
  Platz entsteht.
- Ihre Schaltflächen **−** und **+** machen ihren Text kleiner oder größer, wie bei einer Dateikarte, und
  der nächste Überblick öffnet sich in derselben Größe.
- Öffnen Sie sie erneut über ⋯ → **Projektüberblick**; sie zählt nicht zu den acht
  Karten.

Modulordner tragen ein kleines Paket-Abzeichen, und der Tooltip eines Ordners nennt seinen
projektrelativen Pfad und wie viele Ordner und Dateien er enthält.

### Was sich die Projektkarte merkt

**Die Projektkarte merkt sich Ihre Erkundung** eines lokalen Projekts über Neustarts hinweg: die
Ordner, die Sie geöffnet haben, die ausgewählte Zeile, Zurück und Vorwärts, Zoom und Verschiebung sowie die
Codekarten, die Sie offen hatten, mit ihrer Position, Größe, Strukturspalte, Cursor- und
Scrollposition. Die Antworten, die aus einer Karte angefragt wurden (Referenzen, Aufrufer, eine
Definition und der Rest), kommen mit ihren Kanten und ihrer Liste **+N weitere** zurück,
ohne den Sprachserver erneut zu fragen.

All das wird kurz nach jeder Änderung gespeichert, sodass es auch einen Absturz übersteht. Es
kommt zurück, wenn die Projektkarte diesen Ordner zum ersten Mal wieder zeigt; alles, was
inzwischen gelöscht wurde, fällt weg. Notizkarten werden nicht behalten. Um eine Ansicht zu behalten, zu der Sie
gezielt zurückkehren möchten, speichern Sie sie als [Arbeitsansicht](/docs/project-map-review#working-sets).

## Mehr zur Projektkarte

- [Projektkarte: Code lesen](/docs/project-map-code): die Struktur einer Datei auf der Projektkarte, Code in Karten lesen, Definitionen, Aufrufern und Tests folgen, Hierarchien, Probleme und der Debugger.
- [Projektkarte: Notizen, Änderungen & Rundgänge](/docs/project-map-review): Notizen an Karten, letzte Änderungen und Verantwortliche, Änderungen prüfen, Abhängigkeiten und Metriken, Arbeitsansichten, Rundgänge, große Ordner und den Export der Projektkarte.
