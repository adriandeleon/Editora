---
title: Intelligente Dateivorschauen
description: "Gerenderte und in Klartext übersetzte Vorschauen von Daten- und Konfigurationsdateien, von JSON-, YAML- und TOML-Bäumen und OpenAPI-Dokumentation bis zu systemd-, ssh- und crontab-Dateien."
source: 67fdd1b02919
---

Viele Dateitypen bekommen dieselbe Vorschau mit drei Modi (Editor / Geteilt / Vorschau) wie
Markdown, die rohe Daten und Konfiguration in etwas Lesbares verwandelt. Jede ist **standardmäßig
eingeschaltet**, und jeder Vorschautyp hat einen eigenen Schalter auf der Karte **Dateivorschauen**
unter **Einstellungen → Editor**.

Egal welche Datei, dieselben zwei Befehle wechseln die Ansicht: **`view.togglePreview`**
wechselt zwischen dem Editor und der vollen Vorschau, und **`view.toggleSplitPreview`**
wechselt zwischen dem Editor und einer geteilten Ansicht aus Editor und Vorschau. Sie wirken auf die Vorschau, die
die aktive Datei gerade hat, es gibt also nichts je Typ zu merken. Ein schwebender
Umschalter mit drei Modi erscheint außerdem oben rechts in jeder Datei mit Vorschau.

## Strukturierte Daten und API-Dokumentation

- `.json`, `.yaml` und `.toml` zeigen einen einklappbaren, nach Typ gefärbten **Datenbaum**.
- JSON Lines (`.jsonl`, `.ndjson`, `.jsonlines`) zeigt seine Datensätze als Baum,
  geordnet nach Zeilennummer; eine Zeile, die kein einzelner JSON-Wert ist, zeigt stattdessen einen Link
  zu ihr.
- `.xml` (xsd, xsl, fxml, wsdl, rss und so weiter) zeigt einen originalgetreuen **DOM-Baum**
  aus Tags, Attributen und Text. Eine `pom.xml` bekommt stattdessen [ihre eigene
  Darstellung](#maven-poms). Lässt sich eine XML-Datei nicht darstellen, zeigt die
  Vorschau die Meldung des Parsers mit einem Link **Zeile N, Spalte M**, der
  zu der Stelle springt (eine reine Vorschau wechselt dafür zu Geteilt). Eine DTD
  (`.dtd`, `.ent`, `.mod`) ist kein Dokument und hat daher keine Vorschau; ihre
  Struktur listet stattdessen ihre Deklarationen auf (siehe
  [Ohne den XML-Server](/docs/xml#without-the-xml-server)).
- Eine JSON- oder YAML-Datei, die als **OpenAPI-3-/Swagger-2**-Spezifikation erkannt wird,
  erscheint stattdessen als durchsuchbare **API-Dokumentation**: Endpunkte mit farbigen Methodenkennzeichen,
  Parameter, Antworten und Schemas. Zwischen Baum und Dokumentation wechseln Sie mit
  `structured.toggleView`.

![petstore.yaml in der geteilten Ansicht: links das YAML und rechts die API-Dokumentation mit dem Titel Pet Store 1.0.0, ihrem Server und Karten für GET- und POST-Endpunkte mit Parametern und Antworten](/screenshots/docs/openapi-preview.png "Eine OpenAPI-Spezifikation erscheint als API-Dokumentation neben ihrem Quelltext.")

## Maven-poms

Eine `pom.xml` erscheint in der Vorschau als **Übersicht** statt als allgemeiner XML-Baum, der
jede Abhängigkeit über vier verschachtelte Zeilen verteilt. Sie sehen Koordinaten, Eltern-POM,
URL und SCM, dann Module, Abhängigkeiten, verwaltete Abhängigkeiten, Plug-ins, verwaltete
Plug-ins, Reporting-Plug-ins, Repositories, Eigenschaften und die eigenen Einträge jedes Profils.
Der Artefaktname und seine Version stehen in ausgerichteten Spalten, sodass sich die Versionen
in einer Spalte von oben nach unten lesen lassen, und ein Name wird in einer schmalen geteilten Ansicht nie mitten im Wort
umbrochen. Eine Repository-Zeile ist mit *Plug-in-Repository* gekennzeichnet, wo sie eines ist, und mit
*nicht Maven Central*, wo ihre URL woandershin zeigt. Die Zeile eines Profils sagt, wann
Maven es aktiviert (*aktiv wenn: jdk [17,), property env.CI*), neben seiner
Kennzeichnung *standardmäßig aktiv*.

Die Übersicht löst die Umwege auf, die Sie sonst in der Datei nach oben schicken:

- Eine **`${property}`-Version wird aufgelöst**, mit dem Verweis daneben
  (`5.10.2  ${junit.version}`), einschließlich Eigenschaften, die über andere
  Eigenschaften definiert sind, und der eingebauten `project.*`-Werte.
- Eine **leere Version wird ergänzt** aus dem eigenen `<dependencyManagement>`
  oder `<pluginManagement>` der Datei und als *verwaltet* gekennzeichnet (`2.0.17  managed`).
- Bei einer lokalen Datei wird auch die **Kette der Eltern-POMs daneben** gelesen, über
  `<relativePath>` (Mavens Vorgabe `../pom.xml`) oder, wenn das ins Leere geht, die
  pom des Elternprojekts in Ihrem lokalen Repository, und ebenso die **BOMs**, die die Datei
  importiert, nachgeschlagen im lokalen Repository. Eine Version, die sie verwalten, zeigt ihre
  Nummer mit ihrer Quelle: *aus reactor-parent 2.0.0*, *aus junit-bom 5.11.0
  (import)*. Die Zeile des Elternprojekts nennt die Dateien, die gelesen wurden.

Wo die Dateien keine Antwort geben, sagt die Übersicht das: Eine leere Version unter einem
deklarierten `<parent>`, das nicht gefunden wurde, lautet *geerbt*, ein offenes `${…}`
lautet *nicht auflösbar*, und eine Version, die vermutlich ein BOM verwaltet, die die Übersicht aber
nicht festlegen kann, lautet *vermutlich aus* diesem BOM. Eine entfernte (SFTP-)Datei bleibt bei der
Lesart einer einzelnen Datei. Die Übersicht ist trotzdem keine effektive pom: Profile, von einem
Elternprojekt importierte BOMs und `<relativePath>`-Umschreibungen über Einstellungen werden nicht
verfolgt.

Die Übersicht ist ein Ort zum Arbeiten, nicht nur zum Lesen. Eine Zeile bringt Sie zu ihrem
Element im Editor, ein Abschnittstitel klappt seine Zeilen ein (**Eigenschaften**
startet bei einer pom mit mehr als zwölf eingeklappt), und ein Feld **Zeilen filtern…**
oben schränkt jeden Abschnitt auf die Zeilen ein, die den Text erwähnen. Eine pom, die
sich nicht parsen lässt, nennt Zeile und Spalte des Fehlers, und die Meldung ist ein
Link dorthin.

Jede Datei namens `pom.xml` oder `*.pom` kommt in Frage, dazu alles, was sich beim Prüfen als
pom erweist, sodass eine `pom-template.xml` oder eine `effective-pom.xml` dieselbe Ansicht bekommt.
**`pom.toggleView`** oder **Als XML-Baum anzeigen** im Kontextmenü der Vorschau
wechselt zur normalen XML-Darstellung und zurück. Einstellungen → Editor → Dateivorschauen
schaltet die Übersicht ganz aus.

Poms haben außerdem ein [Maven-Untermenü](/docs/maven#the-maven-submenu) in ihrem
Kontextmenü.

![Eine pom.xml im Vorschaumodus: der Artefaktname shelf-debug-demo und seine Koordinaten, dann Abhängigkeiten mit junit-jupiter 5.13.4 im Scope test, Plug-ins mit ihren Versionen in einer Spalte und Eigenschaften mit ihren Werten, unter einem Zeilenfilter](/screenshots/docs/pom-preview.png "Die Übersichtsvorschau einer pom.xml: Versionen in einer Spalte lesbar.")

## Konfigurationsdateien, in Klartext übersetzt

![deploy.crontab in der geteilten Ansicht: rechts jeder Zeitplan entschlüsselt, etwa Every 15 minutes und At 02:30, Monday through Friday, mit den nächsten Ausführungszeiten, und eine fehlerhafte Zeile markiert mit minute 99 out of range](/screenshots/docs/crontab-preview.png "Eine crontab entschlüsselt: jeder Zeitplan in Klartext mit seinen nächsten Ausführungen und eine fehlerhafte Zeile markiert.")

- **crontab** (`crontab`, `*.cron`, `cron.d/*`): jeder Zeitplan in Klartext
  (aus `30 2 * * 1-5` wird „At 02:30, Monday through Friday“), die nächsten Ausführungszeiten
  und die Makros `@reboot` / `@daily`. Fehlerhafte Zeilen werden mit dem Fehler des Feldes
  markiert.
- **fstab**: jede Mount-Zeile entschlüsselt, die Gerätebezeichnung (UUID / LABEL / Pfad / CIFS
  / NFS), Einhängepunkt, Dateisystem und die Optionen.
- **systemd**-Units (`.service` / `.timer` / `.socket` / …): jede Direktive
  erläutert, wobei das `OnCalendar=` eines `.timer` in Klartext entschlüsselt wird, dazu die nächsten
  Auslösezeiten.
- **SSH-Konfiguration**: eine einzeilige Verbindungsübersicht je `Host`-Block plus Erläuterungen
  der Optionen.
- **Dockerfile**: eine Zusammenfassung je Build-Stufe (Basis-Image, Ports, Arbeitsverzeichnis, Benutzer,
  Entrypoint, Health Check).
- **GitHub Actions**-Workflows (am Inhalt erkannt): eine Zusammenfassung in Klartext
  der Auslöser (mit entschlüsselten `schedule:`-Cron-Ausdrücken) und des Runners und der Schritte jedes Jobs.

## Markwhen-Zeitleisten

Eine [Markwhen](https://markwhen.com)-Datei (`.mw` oder `.markwhen`) erscheint in der Vorschau als
**Zeitleiste**. Jede Zeile ist ein Ereignis: ein Datum oder ein Zeitraum, ein Doppelpunkt, dann der
Text, wie in `2026-02 / 2026-04: Design and prototype #Work`. Eine `#`-Überschrift
beginnt eine Gruppe, eine Zeile `#Tag: color` im Kopf färbt die Ereignisse mit diesem
Tag ein, und `title:` benennt die Zeitleiste. Eine Zeile, die die Vorschau nicht lesen kann, wird übersprungen, sodass
eine halb getippte Datei den Rest trotzdem zeigt.

- **Zeitleisten-/Kalenderansicht umschalten** (`markwhen.toggleView`, auch im
  Kontextmenü der Vorschau) wechselt zu einem Monats-**Kalender**. Editora
  merkt sich die Ansicht für jede Datei. Ereignisse, die mehr als zehn Jahre umfassen, sind
  zu breit für den Kalender, der dann auf die Zeitleiste verweist.
- **Zeitleiste als JSON exportieren…** (`markwhen.exportJson`, ebenfalls im Kontextmenü)
  speichert die eingelesene Zeitleiste: ihren Titel, die Tag-Farben, die Gruppen und für jedes
  Ereignis Beschriftung, Tags, Zeile und Daten.
- Die [Dateivorlage](/docs/snippets-templates#file-templates) **Markwhen Timeline**
  beginnt ein Jahr mit Gruppen, Zeiträumen und farbigen Tags.

## Jupyter-Notebooks

Ein Jupyter-Notebook (`.ipynb`) öffnet sich als sein JSON-Text. Seine Vorschau zeigt das
Notebook so, wie Jupyter es tut, anstelle des JSON-Baums:

- **Markdown-Zellen** werden als Markdown dargestellt, mit den Bildern, die an die
  Zelle angehängt sind.
- **Code-Zellen** werden in der Sprache des Notebooks hervorgehoben, unter ihrem
  `In [n]:`. `In [ ]:` markiert eine Zelle, die nie ausgeführt wurde.
- **Ausgaben** folgen auf ihre Zelle:
  - ausgegebener Text und was nach `stderr` ging;
  - jeder Wert in seiner Textform, so erscheint auch eine pandas-Tabelle; der
    eigene Wert der Zelle (ihr letzter Ausdruck) steht unter `Out [n]:`, wie in
    Jupyter;
  - Bilder (PNG, JPEG, GIF und SVG);
  - der Traceback eines Fehlers, ohne seine Farbcodes.

Nichts in einem Notebook wird ausgeführt. Eine Ausgabe, die nur aus HTML besteht, zeigt ihren Text, und
ein interaktives Widget wird benannt statt gezeichnet. Die Vorschau ist schreibgeschützt:
Bearbeiten Sie das JSON im Editor oder das Notebook in Jupyter, und die Vorschau
folgt. Ihre Zeilen sind nicht die des JSON, daher scrollt sie nicht mit dem
Editor mit, und ein Doppelklick springt nicht zur Quelle. Sie lässt sich drucken und als PDF exportieren
wie eine Markdown-Datei.

Ein Notebook im nbformat 3 oder älter oder eines, das kein gültiges JSON ist, zeigt, warum es
nicht gelesen werden kann. Schalten Sie die Vorschau mit **Jupyter-Notebook-Vorschau** auf der Karte
**Dateivorschauen** aus; ein Notebook bekommt dann den JSON-Baum.

## Betrachter

- `.pdf`-Dateien öffnen sich in einem schreibgeschützten **Seitenbetrachter** (gerastert über PDFBox). Seine
  obere Leiste blättert und zoomt: −, +, **Anpassen** und **1:1**. Das
  Mausrad zoomt um den Zeiger herum, Ctrl/Cmd+Mausrad zoomt schneller, und auch ein Zusammenziehen
  auf dem Touchpad zoomt; Shift+Mausrad verschiebt seitwärts, Alt+Mausrad verschiebt nach unten, ein seitliches
  Wischen verschiebt, und Ziehen verschiebt, wie auf der [Projektkarte](/docs/project-map#panning-and-zooming).
- Bilder (`.png`, `.jpg`, `.gif` und `.bmp`) öffnen sich in einem schreibgeschützten
  **Bildbetrachter** mit denselben Schaltflächen −, +, **Anpassen** und **1:1**; Ctrl+Mausrad zoomt.
- `.svg`-Dateien bleiben bearbeitbares XML, bekommen aber eine live aktualisierte **Vektor**-Vorschau: Sie wird
  über die JavaFX-Zeichenfläche von JSVG gezeichnet und in der Größe neu gezeichnet, in der sie angezeigt wird, sodass
  sie bei jedem Zoom scharf bleibt, statt ab 200 % unscharf zu werden, wie es eine skalierte
  Bitmap tut. Transparente Dateien bekommen ein Schachbrettmuster dahinter, sodass ein weißes Symbol
  auf transparentem Hintergrund sichtbar ist, statt wie eine leere Fläche auszusehen.
  Ein SVG, das sich nicht zeichnen lässt, zeigt die Meldung des Parsers und einen Link **Zeile N, Spalte
  M** zum Fehler, wie die XML-Vorschau.
  Markdown-Badges und jeder Exportweg (PDF, Druck, Word, ODF) rastern weiterhin.
- Binärdateien öffnen sich als schreibgeschützter [Hex-Dump](/docs/editing#hex-viewer).

Ist eine PDF oder ein Bild im aktiven Tab, zoomen **Ansicht: Text vergrößern**, **Text
verkleinern** und **Text-Zoom zurücksetzen** (`view.textZoomIn`, `view.textZoomOut`,
`view.textZoomReset`) und ihre Tasten es, wie es seine Schaltflächen −, + und 1:1 tun.

Jede Vorschau kann über ihr Kontextmenü **als PDF exportieren**, und *Datei:
Vorschau drucken…* (`preview.print`) und *Datei: Vorschau als
PDF exportieren…* (`preview.exportPdf`) wirken auf die Vorschau, die die aktive Datei gerade hat. Baum-
und Übersichtsvorschauen brechen Seiten zwischen Zeilen um, eine OpenAPI-Datei gibt ihre
Dokumentationsansicht aus, wenn diese gerade angezeigt wird, und eine Datei, die sich nicht parsen lässt,
hat nichts zu exportieren, bis der Syntaxfehler behoben ist. Ein sehr langer Baum endet bei
4.000 Zeilen und sagt das. Bild-Tabs werden mit *Datei: Drucken…* und
*Datei: Als PDF exportieren…* gedruckt und exportiert. Siehe [Drucken & PDF-Export](/docs/print-pdf).
