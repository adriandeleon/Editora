---
title: Designs & Schriften
description: "Farbdesigns für den Editor, mitgelieferte dicktengleiche Schriften und Text-Zoom."
source: 3556a63ceb37
---

Die Einstellungen zum Aussehen finden Sie unter **Einstellungen → Erscheinungsbild**, mit einer Live-Vorschau,
die sich beim Ändern sofort umfärbt.

## Designs

**Editora Light** und **Editora Dark** sind das eigene Paar der App, entnommen der
Palette ihres Symbols: ein Petrol als Akzent, ein tintenblauer Grund und ein Lavendelblau, das
Tastenkürzeln vorbehalten ist. Mit ihnen startet eine frische Installation.

Insgesamt werden dreißig Designs mitgeliefert:

- **Editora** (hell und dunkel), der Standard
- **High Contrast Light** und **High Contrast Dark**, mit schwarzem oder weißem
  Grund und Text, Akzenten und Syntaxfarben mit einem Kontrast von 7:1 oder besser
- **Primer** (im GitHub-Stil), **Nord** und **Cupertino**, jeweils hell und dunkel
- **Dracula**
- Eine Sammlung von neunzehn Designs aus der Community in zwölf Familien: Army, Autumn, Blacky,
  Blue, Browny, Fall, Navy, News, Spring, Summer, Winter und Yacht (sieben
  davon hell und dunkel)

**System**, der erste Eintrag in der Auswahl des App-Designs, ist kein eigenes Design: Es ist
Editora Light, solange Ihr System auf hell eingestellt ist, und Editora Dark, solange es
auf dunkel eingestellt ist, und es wechselt, sobald das System wechselt, ohne Neustart.

Solange der Kontrastmodus von Windows an ist, wechselt Editora von selbst zu High Contrast
Light oder High Contrast Dark, je nachdem, welches zum Windows-Schema passt,
und kehrt zu Ihrem Design zurück, wenn der Modus endet.

Die Oberfläche der App wird von AtlantaFX gestaltet; Editorfläche, Randspalte, Syntax-Token
und Projektbaum werden getrennt gestaltet. Die Auswahl **Editor-Design** beginnt mit
**Automatisch**, das dem App-Design folgt. Ein Design, das Sie dort wählen, bleibt, wenn
sich das App-Design ändert; wählen Sie wieder **Automatisch**, um ihm erneut zu folgen.
Das Editor-Design kann auch für sich auf **System** gestellt werden, um der Hell- oder
Dunkel-Einstellung Ihres Systems zu folgen, ganz gleich, welches App-Design aktiv ist.

Beide Auswahlen gruppieren die Designs unter den Überschriften **Hell** und **Dunkel**, wobei die
Mitglieder einer Familie nebeneinander stehen. Ihre eigenen Designs stehen zuletzt, unter
**Eigene Designs**. Die Überschriften sind nur Titel: Maus und Pfeiltasten gehen
über sie hinweg.

![Die Auswahl App-Design festlegen über dem Editor: ein Filterfeld über einer Liste, die mit Editora Light, Editora Dark, Primer, Nord, Cupertino, Dracula und den Designs Army und Autumn beginnt](/screenshots/docs/theme-picker.png "App-Design festlegen listet jedes Design auf; tippen Sie, um zu filtern.")

Auch das [Terminal](/docs/terminal#colors-and-font) folgt dem Editor-Design,
es sei denn, Sie geben ihm unter **Einstellungen → Terminal →
Farbschema** ein eigenes Farbschema.

### Was die Farben bedeuten

Farben haben in der ganzen Oberfläche eine feste Bedeutung, und sie folgen dem
Design, statt feste Werte zu sein, die nur zu einem Hintergrund passen:

| Farbe | Bedeutet |
| --- | --- |
| Bernstein | Noch nicht gespeichert — ein ungespeicherter Tab, ein schreibgeschützter oder eingeschränkter Puffer, ein Schnappschuss |
| Rot | Defekt |
| Grün | Geprüft |
| Oliv / Violett | Bei Git nicht verfolgt / umbenannt |
| Lavendelblau | Ein Tastenkürzel, und ausschließlich ein Tastenkürzel |

Tastenchips (in der Befehlspalette, auf der Willkommensseite, in Menüs sowie auf der Seite
Tastenkürzel und in den Kürzelfeldern des Einstellungsfensters) nehmen ihre Farben aus dem
App-Design, ganz gleich, welches Editor-Design aktiv ist, und bleiben so in jedem mitgelieferten
Design lesbar.

Die Markdown-Vorschau lässt sich unabhängig von der App gestalten, mit einem eigenen
Hell/Dunkel-Umschalter (eine Sonne/Mond-Schaltfläche am Zoom-Regler der Vorschau), sodass Sie
eine helle Seite im GitHub-Stil in einem dunklen Editor lesen können.

**Eigene Designs**: Legen Sie Ihr eigenes Design-CSS in einen Ordner `themes/` (App- und Editor-Design) oder
`editor-themes/` (nur Editor) in Ihrem [Konfigurationsverzeichnis](/docs/configuration),
und es erscheint in der Auswahl unter seinem Dateinamen. Die Zeile **Eigene Designs** auf der
Seite Erscheinungsbild hat die Links **Designordner öffnen** und **Designs neu laden**;
*Design: Eigene Designs neu laden* (`theme.reloadUserThemes`) lädt ebenso neu, aus
der Palette und ohne Neustart.

## Schriften

Fünf dicktengleiche Schriftfamilien werden mit der App ausgeliefert, sodass nichts im System installiert werden muss:

- **JetBrains Mono** (Standard)
- **Cascadia Code**
- **Fira Code**
- **IBM Plex Mono**
- **Source Code Pro**

Sie stehen in der Schriftauswahl ganz oben, markiert mit „(mitgeliefert)“, vor den
dicktengleichen Schriftfamilien Ihres Systems. Es werden nur dicktengleiche Schriften aufgeführt. Ein Schnitt oder Stil,
den eine Schrift als eigene Familie installiert (etwa „IBM Plex Mono Light“), wird
weggelassen, wenn die Familie selbst aufgeführt ist, ebenso Mathematik- und Symbolschriften.

Die **Oberfläche selbst** ist auf jeder Plattform in **Inter** gesetzt, sodass Editora
überall gleich aussieht, statt die Standard-UI-Schrift des jeweiligen Systems zu
übernehmen. Auch die Markdown-Vorschau und der Fließtext in PDFs verwenden Inter.

## Text-Zoom

Zoomen Sie den Editortext unabhängig von der eingestellten Schriftgröße:

| Aktion | Standardtaste |
| --- | --- |
| Vergrößern | `C-=` |
| Verkleinern | `C--` |
| Zurücksetzen | `C-0` |

Die Befehle sind **Ansicht: Text vergrößern**, **Ansicht: Text verkleinern** und **Ansicht:
Text-Zoom zurücksetzen** (`view.textZoomIn`, `view.textZoomOut`, `view.textZoomReset`),
in der Menüleiste unter **Ansicht → Zoom**. Auch Ctrl+Mausrad zoomt, und die Statusleiste
hat die Schaltflächen `−` / `+`. Ist der aktive Puffer eine Markdown-Vorschau, zoomen dieselben
Gesten die Vorschau statt des Editortexts, und mit einem Bild oder einem
PDF im aktiven Tab zoomen sie dieses, wie es seine Schaltflächen `−`, `+` und `1:1` tun. Die
Zoomstufe wird als `fontZoom` gespeichert. Sie hat kein Feld in den Einstellungen,
aber solange der Text gezoomt ist, sagt die Seite Erscheinungsbild das unter **Schriftgröße**
(„Der Text-Zoom ist 160 %, daher zeigen Editor und Vorschau 29 px.“) mit einem
Link **Zoom zurücksetzen**, und die Live-Vorschau verwendet die gezoomte Größe.

## Oberflächen-Zoom

Der **Oberflächen-Zoom** skaliert Menüs, Symbolleiste, Tabs, Werkzeugfenster, Dialoge
und Statusleiste gemeinsam, von 80 % bis 200 % in Schritten von 10 %. Der Text des Editors
behält seinen eigenen [Text-Zoom](#text-zoom), sodass sich beide getrennt einstellen lassen.

| Aktion | Befehl |
| --- | --- |
| Vergrößern | `view.uiZoomIn` (**Ansicht: Oberfläche vergrößern**) |
| Verkleinern | `view.uiZoomOut` (**Ansicht: Oberfläche verkleinern**) |
| Auf 100 % zurücksetzen | `view.uiZoomReset` (**Ansicht: Oberflächen-Zoom zurücksetzen**) |

Sie stehen unter **Ansicht → Zoom**, neben den Befehlen des Text-Zooms, und haben keine
Standardtaste. **Oberflächen-Zoom** auf der Seite Erscheinungsbild der Einstellungen setzt
denselben Wert. Eine Änderung gilt sofort für alle offenen Fenster und bleibt über
Neustarts hinweg erhalten.

Gedruckte und exportierte Seiten sind nicht betroffen. Leiste und Größe des Fensters
[Druckvorschau](/docs/print-pdf) folgen dem Oberflächen-Zoom,
während seine Seite bei 100 % so groß gezeichnet wird wie der Text um sie herum und
genau wie bisher gedruckt wird.
