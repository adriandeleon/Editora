---
title: "HTML-Sprachserver"
description: "Den HTML-Sprachserver installieren, die Vervollständigung, Hover-Infos und Prüfungen, die er bringt, die Farbauswahl, seine Einstellungen und was er nicht tut."
source: f42e420f7a7a
---

Teil von [HTML](/docs/html).

Der HTML-Server ist **vscode-html-language-server** aus dem npm-Paket
**vscode-langservers-extracted**: den Servern für HTML, CSS und JSON,
die aus VS Code herausgelöst wurden. Eine Installation bringt alle drei
(auch `vscode-css-language-server` und `vscode-json-language-server`). Er ist ein
Node.js-Programm, daher braucht er **Node.js**.

Sind Sprachserver ausgeschaltet, fragt die erste HTML- (oder CSS-)Datei, die ein Fenster öffnet,
**HTML-Code-Intelligenz einschalten?**, mit **Einschalten** und **Jetzt nicht**. Der
Schalter ist **LSP aktivieren (Sprachserver)** unter Einstellungen → LSP. Siehe
[Sprachserver](/docs/lsp).

Der Server liest `.html`-, `.htm`- und `.xhtml`-Dateien, Handlebars-Dateien und
HTML-Vorlagen (siehe [HTML-Vorlagen](#html-templates)). Er läuft einmal pro Arbeitsbereichswurzel: dem Projekt, sonst dem nächsten
Ordner mit einem `package.json` oder `.git` (eines in Ihrem Home-Ordner oder darüber
zählt nicht). Eine lose Seite einer statischen Website ohne beides hat ihre Wurzel in ihrer
[Website-Wurzel](/docs/html-live-preview#what-is-served), demselben Ordner, den die Live-Vorschau bereitstellt. Welche
Fälle sich eine Wurzel mit der Vorschau teilen, steht unter
[Was bereitgestellt wird](/docs/html-live-preview#what-is-served). HTML-Dateien behalten ihren Server bis zu 50.000
Zeilen.

## Installation

**Installieren** im Banner einer HTML-Datei, **Installieren…** auf der HTML-Karte unter
Einstellungen → LSP, **Installieren…** in Doctor oder **Installieren: Sprachserver…**
(`install.languageServer`) führt npm aus, um **vscode-langservers-extracted
4.10.0** in Editoras eigenen Ordner zu legen, `plugins/lsp/web` unter dem
[Konfigurationsordner](/docs/configuration), nicht per `npm install -g`. 4.10.0 ist die
Version, mit der Editora getestet wird, nicht die neueste von npm. Nur Node.js und npm werden
gebraucht. Das Banner sagt, was Installieren tut, bevor Sie klicken:

> Der HTML-Sprachserver ist nicht installiert. Installieren fügt
> vscode-langservers-extracted 4.10.0 per npm (benötigt Node.js) in Editoras
> eigenem Ordner hinzu; das eine Paket bringt die Server für HTML, CSS und JSON.

Ist auf der Karte **Node.js** unter **Einstellungen → Build-Werkzeuge** ein Node.js gewählt
und liegt npm daneben, verwendet Installieren dieses npm, sodass es auch
ohne etwas in Ihrem `PATH` funktioniert; sonst verwendet es das npm in Ihrem `PATH`. Wird keines
gefunden, sagt das Banner das, bevor Sie klicken: npm *wurde weder im PATH noch neben dem in den
Einstellungen gewählten Node.js gefunden*, mit dem Rat, Node.js zu installieren
oder eines in den Einstellungen zu wählen.

Die Installation verknüpft auch die TypeScript-Bibliotheken, nach denen der HTML-Server sucht, sodass
JavaScript in einer Seite DOM und Standardbibliothek bekommt. Eine Kopie, die
allein mit npm installiert wurde (`npm install -g vscode-langservers-extracted`), kann sie nicht
laden: Nach `document.` wird nichts vervollständigt, und es gibt keine Parameterhilfe.
Ist der verwendete HTML-Server eine solche Kopie, sagt die erste HTML-Seite, die ein Fenster öffnet,
das einmal in einem Banner:

> Diese Kopie des HTML-Sprachservers (aus einer früheren npm-Installation) kann
> die TypeScript-Bibliotheken nicht laden, daher vervollständigt JavaScript in \<script\> weder DOM noch
> Standardbibliothek. Aktualisieren installiert Editoras eigene Kopie, die
> sie hat.

Sein **Aktualisieren** installiert die Kopie von Editora und stellt die laufenden Server darauf um.
Das Banner erscheint nicht, wenn der HTML-Befehl Ihr eigener ist.
Die HTML-Zeile in [Doctor](/docs/doctor) warnt ebenfalls vor einer solchen Kopie
und bietet **Aktualisieren** an.

Bleiben die Befehle für HTML, CSS und JSON unter Einstellungen → LSP leer, führt Editora
zuerst seine eigene Kopie aus, dann eine in Ihrem `PATH`. Ein Befehl, den Sie festlegen, hat immer
Vorrang; ein Befehl, der nur der Standardtext ist
(`vscode-html-language-server --stdio`), zählt als leer. Der Server läuft auf dem
Node.js, das auf der Karte **Node.js** unter **Einstellungen → Build-Werkzeuge** gewählt ist, sonst auf
`node` in Ihrem `PATH`. Ein `.nvmrc` oder `.node-version` des Projekts
ändert das nicht, sodass ein altes, für das Projekt festgelegtes Node.js den Server nicht kaputt machen kann.

## Was der Server hinzufügt

- **Vervollständigung** von Elementen, Attributen und ihren Werten, mit der
  MDN-Dokumentation jedes Eintrags neben der Liste als formatierter Text mit einem funktionierenden Link **MDN
  Reference**. CSS in einem `<style>` oder `style=""` wird wie ein
  Stylesheet vervollständigt, und JavaScript in einem `<script>` oder einem Attribut `on…=""` bekommt DOM
  und Standardbibliothek: Vervollständigung nach `document.`, Parameterhilfe und
  Hover-Infos. Ist das automatische Schließen an, bietet die Liste das End-Tag nicht an, das Editora
  bereits eingefügt hat. **Enter** und **Tab** übernehmen den ausgewählten Eintrag, während die
  Dokumentation angezeigt wird; Links darin öffnen sich per Klick. Das Dokumentationsfeld
  ist so hoch wie sein Text, bis zu einer Grenze, sodass eine lange Beschreibung nicht
  abgeschnitten wird.
- **Zweistufige Vervollständigungen.** Das Übernehmen einer CSS-Eigenschaft öffnet die Liste ihrer
  Werte, und das Übernehmen eines Ordners in einem `href` oder `src` öffnet die Liste seiner
  Dateien. Die zweite Liste bleibt offen, als hätten Sie dort die Vervollständigung
  aufgerufen.
- **Hover**-Dokumentation für Elemente, Attribute und CSS-Eigenschaften, die
  am Anfang ihres Textes öffnet.
- **Probleme** in eingebetteten Skripten und Stilen (jede Prüfung lässt sich abschalten, siehe unten),
  ergänzt um die [Markup-Prüfungen](/docs/html#markup-checks) von Editora.
- **Farbfelder.** Eine Farbe in einem `<style>`, einem Attribut `style=""` oder einer CSS-Datei
  zeigt davor ein kleines Quadrat in ihrer Farbe. Die Quadrate bewegen sich mit dem
  Text, wenn Sie davor tippen; ein Quadrat, dessen Farbe Sie ersetzen, verschwindet,
  bis der Server wieder antwortet. Ein Quadrat öffnet die
  [Farbauswahl](#colour-picker).
- **Struktur** jedes Elements, wie [oben](/docs/html#folding-and-structure).
- **Dokument formatieren** und **Auswahl formatieren**, wie [oben](/docs/html#formatting).

## Farbauswahl

Klicken Sie auf das Farbfeld einer Farbe, oder führen Sie **LSP: Farbe wählen…** (im Menü **Code**)
mit dem Cursor auf oder direkt hinter der Farbe aus, um sie zu ändern:

- Wählen Sie die Farbe mit den Schiebereglern **Farbton**, **Sättigung**, **Helligkeit** und
  **Deckkraft**, oder tippen Sie sie in das Hex-Feld (`#f00`, `#ff000080` …).
- **Schreiben als** listet die Schreibweisen auf, in denen der Sprachserver diese Farbe schreibt. Der CSS-Server
  bietet `rgb()`, Hex, `hsl()`, `hwb()`, `lab()`, `lch()`, `oklab()` und
  `oklch()` an; die Form, in der die Farbe jetzt geschrieben ist, ist ausgewählt.
- **Enter** schreibt die ausgewählte Form über die Farbe, als ein Rückgängig-Schritt;
  **Escape** oder ein Klick außerhalb schließt, ohne zu schreiben. **Tab** wechselt
  zwischen Hex-Feld, Schiebereglern und Liste, und **Up** und **Down** im
  Hex-Feld bewegen sich durch die Liste.

Nichts wird geschrieben, wenn sich die Datei geändert hat, während die Auswahl offen war. Ein Server,
der keine Form für eine Farbe anbietet, lässt Sie eine Hex-Farbe trotzdem in ihrer
eigenen Form neu schreiben (`#f00` bleibt dreistellig, wenn die neue Farbe hineinpasst).

## Einstellungen → LSP → HTML

Die HTML-Karte unter Einstellungen → LSP hat den Schalter des Servers, seinen Befehl und die Zeile
**Erkannt** sowie zwei Gruppen mit den eigenen Einstellungen des Servers:

| Einstellung | Standard | Was sie tut |
| --- | --- | --- |
| **Formatierung (HTML-Server)** | | |
| Zeilen umbrechen bei Spalte | 120 | Dokument formatieren bricht längere Zeilen um; 0 bricht nie um. `max_line_length` aus der EditorConfig einer Datei hat Vorrang |
| Attribute beim Formatieren | Nur umbrechen, wenn die Zeile zu lang ist | Wie die Attribute eines Elements angeordnet werden: außerdem *Nach dem ersten eines pro Zeile*, *Eines pro Zeile, am ersten ausgerichtet*, *Eines pro Zeile, jedes in einer neuen Zeile*, *Umbrechen, wenn zu lang, am ersten ausgerichtet*, *Wie geschrieben lassen* und *Wie geschrieben lassen, am ersten ausgerichtet* |
| Inhalt unverändert lassen in | `pre`, `code`, `textarea` | Die Elemente, deren Inhalt Dokument formatieren genau so lässt, wie er geschrieben ist, durch Kommas getrennt. Code in `<script>` wird immer als JavaScript formatiert, nie als HTML |
| **Eingebetteter Code (HTML-Server)** | | |
| Eingebettete Skripte prüfen | An | Probleme in den `<script>`-Elementen einer HTML-Datei melden |
| Eingebettete Stile prüfen | An | Probleme in den `<style>`-Elementen einer HTML-Datei melden |

Die Anführungszeichen, die ein Attribut nach seinem `=` bekommt, getippt oder aus der Vervollständigung gewählt,
werden unter Einstellungen → Editor → Bearbeiten eingestellt, mit **Anführungszeichen nach einem getippten oder vervollständigten
=** neben **HTML/XML-Tags automatisch schließen** (siehe [Attribut-Anführungszeichen](/docs/html#editing-tags)).
Eine Suche in den Einstellungen nach *Anführungszeichen* findet es.

Ein Projekt kann sie für alle festlegen, die es öffnen, mit einem Objekt `html` in seiner
`.editora/settings.json` (siehe
[Konfiguration](/docs/configuration#inside-a-project)). Es verwendet die Namen der
`html.*`-Einstellungen von VS Code, ohne das Präfix `html.`:

```json
{
  "html": {
    "format": { "wrapAttributes": "force-aligned", "wrapLineLength": 100 },
    "validate": { "scripts": false }
  }
}
```

Die Schlüssel mit Punkten von VS Code funktionieren auch, innerhalb des Objekts (`"format.wrapAttributes"`)
oder auf oberster Ebene der Datei mit dem Präfix, wie in einer `settings.json`
von VS Code:

```json
{
  "html.format.wrapAttributes": "force-aligned",
  "html.validate.scripts": false
}
```

Die Schlüssel sind ein Objekt `format` (`wrapLineLength`, `wrapAttributes`,
`contentUnformatted`, `unformatted`, `indentInnerHtml`, `preserveNewLines`,
`maxPreserveNewLines`, `indentHandlebars`, `extraLiners`, `templating`,
`unformattedContentDelimiter`, `endWithNewline`, `wrapAttributesIndentSize`,
`indentScripts`), `validate` (`scripts`, `styles`), `suggest` (`html5`),
`hover` (`documentation`, `references`) und `completion`
(`attributeDefaultValue`). `format.endWithNewline` wird nicht an den Server geschickt:
Es ist Editoras eigene Wahl für den abschließenden Zeilenumbruch, wenn die EditorConfig der Datei
nichts sagt (siehe [Formatierung](/docs/html#formatting)). Ein Schlüssel, den das Projekt weglässt, behält Ihre
eigene Einstellung.

Die `html`-Einstellungen des Projekts gelten, sobald sein Fenster eine Seite öffnet, auch die
erste, sodass Dokument formatieren sie von Anfang an verwendet.

Ein Schlüssel, den Editora nicht verwendet, oder ein Wert vom falschen Typ wird ignoriert, und die
Statusleiste nennt ihn einmal, sobald das Fenster eine Seite öffnet, hier für einen
falsch geschriebenen Schlüssel: *Nicht verwendet aus
.editora/settings.json (html): format.wrapAtributes*. Das gilt auch für
`customData` und `dataPaths`, die nicht unterstützt werden, und `autoClosingTags`,
das immer dem eigenen Schalter **HTML/XML-Tags automatisch schließen** von Editora folgt.

Nichts in dem Objekt führt ein Programm aus, daher gilt es auch in nicht vertrauenswürdigen Ordnern.
Es gilt
nur für die eigenen Dateien des Projekts: Eine Seite aus einem anderen Ordner, die im selben
Fenster geöffnet wird, behält Ihre Einstellungen. `max_line_length` und
`insert_final_newline` aus der EditorConfig einer Datei haben weiterhin Vorrang.

## HTML-Vorlagen

Eine HTML-Vorlage (Jinja, Django, Twig, Nunjucks, Liquid, Mustache, ERB, EJS,
EEx und HEEx; siehe [HTML](/docs/html)) geht als HTML an den Server, wobei ihre
Vorlagen-Tags ausgeblendet werden und jedes Zeichen an seiner Stelle bleibt:

- Ein Tag, das einen Wert in die Seite setzt (`{{ user.name }}`, `{{{ html }}}`,
  `<%= @title %>`, `<%- raw %>`), wird zu einem Wort aus Unterstrichen. Innerhalb von
  `<script>` und `<style>` lässt sich der Code drumherum weiterhin parsen, sodass
  `var count = {{ items|length }};` nicht als Fehler gemeldet wird und
  `class="{{ cls }}"` weiterhin ein Attributwert ist.
- Eine Anweisung oder ein Kommentar (`{% for %}`, `{# note #}`, `<% if %>`,
  `<%# note %>`, `{{#each}}`, `{{! note }}`) wird zu Leerzeichen.

So funktioniert das HTML rund um den Vorlagencode wie in einer Seite:
- Vervollständigung von Elementen und Attributen, auch innerhalb eines `{% for %}` oder eines
  `<% if %>`;
- Hover-Infos;
- die Elementpaare, die **Tag umbenennen** gemeinsam bearbeitet;
- die Gliederung in Struktur;
- Links und Farben;
- die Prüfungen des Servers für `<script>` und `<style>` der Seite.

Die Vorlagensprache selbst wird nicht verstanden. Es gibt keine Vervollständigung von
Vorlagenvariablen oder Filtern, und ein Element, das in einem `{% if %}`-Zweig geöffnet
und in einem anderen geschlossen wird, gilt als zwei getrennte Elemente.

**Vorlagen werden nie vom Server formatiert.** Er sieht nur den ausgeblendeten Text,
daher würde das Formatieren den Vorlagencode durch Leerzeichen ersetzen. **Dokument formatieren**
und das Formatieren beim Speichern lassen eine Vorlage, wie sie ist.

## Was er nicht tut

- **Keine Markup-Validierung.** Der Server meldet keine unbekannten Elemente oder
  Attribute, keine falsche Verschachtelung und keine kaputten Anker; seine einzigen Probleme kommen aus
  eingebettetem `<style>` und `<script>`. Die eigenen
  [Markup-Prüfungen](/docs/html#markup-checks) von Editora decken nicht geschlossene Elemente, verirrte End-Tags und
  fehlende lokale Dateien ab.
- **Kein Emmet vom Server.** Editora erweitert Emmet-Abkürzungen selbst; siehe
  [Emmet](/docs/html#emmet).
- **Keine Formatierung von HTML-Vorlagen.** Siehe [HTML-Vorlagen](#html-templates).
