---
title: HTML
description: "Automatisches Schließen und Umbenennen von Tags, Kommentare und Einrückung in style und script, Links, denen Sie folgen können, Markup-Prüfungen, Vorlagen und Formatierung."
source: 645205c73e42
---

Dateien mit den Endungen `.html`, `.htm` und `.xhtml` öffnen sich als HTML. Das meiste, was diese
Seite beschreibt, funktioniert sofort: Hervorhebung, Tag-Bearbeitung, Kommentare,
Falten, Struktur, Rechtschreibprüfung, Snippets, das Folgen von Links, Markup-Prüfungen
und Dokument formatieren brauchen keine Installation. Der
[HTML-Sprachserver](/docs/html-language-server) bringt Vervollständigung, Hover-Infos,
Probleme in eingebettetem CSS und JavaScript und seinen eigenen Formatierer. Die
[Live-Vorschau](/docs/html-live-preview) öffnet die Seite in Ihrem Browser und lädt sie neu, während
Sie bearbeiten.

## HTML-Dateien öffnen

Außer den drei Endungen öffnet sich eine Datei, deren Name nichts sagt (keine Endung),
als HTML, wenn sie mit `<!doctype html` oder einem `<html>`-Tag beginnt, in beliebiger
Groß- und Kleinschreibung, nach einer optionalen Byte-Order-Mark, Leerzeilen und `<!-- -->`-Kommentaren.
Eine `.txt`-Datei bleibt reiner Text.

**Vorlagen** öffnen sich ebenfalls als HTML:

- Jinja-, Nunjucks-, Twig-, Liquid-, Mustache-, ERB-, EJS- sowie EEx- und
  HEEx-Dateien von Elixir (`.html.erb`, `.erb`, `.ejs`, `.njk`, `.jinja`, `.jinja2`, `.j2`,
  `.twig`, `.liquid`, `.mustache`, `.html.eex`, `.leex`, `.heex`) sind **HTML
  Template** in der Statusleiste. EEx und HEEx färben das Elixir darin als
  Elixir: `<%= %>` und in HEEx `{@assigns}` und Attribute wie
  `:if={…}`, mit `<.component>`-Tags.
- Handlebars-Dateien (`.hbs`, `.handlebars`) sind **Handlebars**.

Beide bekommen die HTML-Farben, das automatische Schließen und Umbenennen von Tags, Falten, Struktur,
Rechtschreibprüfung, die HTML-Snippets und `<!-- -->`-Kommentare (eine Zeile mit Vorlagencode
bekommt den eigenen Kommentar der Engine; siehe
[Kommentare und Einrückung](#comments-and-indentation)). Der HTML-Sprachserver
liest eine HTML-Vorlage mit ausgeblendeten Vorlagen-Tags, sodass das
HTML darum herum Vervollständigung, Hover-Infos, Tag-Paare und die Gliederung bekommt und die
Vorlagensyntax nie als Fehler gemeldet wird. Vorlagen werden nicht formatiert
(siehe [HTML-Vorlagen auf dem Server](/docs/html-language-server#html-templates)).
Handlebars-Dateien bekommen Vervollständigung, Hover-Infos und Formatierung des Servers so, wie sie
sind. Eine Vorlage, die nach der Datei benannt ist, die sie erzeugt,
etwa `nginx.conf.j2`, `config.yml.erb` oder `theme.css.liquid`, öffnet sich stattdessen in der Sprache dieser
Datei, sodass eine Ansible- oder Chef-Vorlage nicht HTML genannt wird.
`page.html.erb` bleibt eine HTML-Vorlage. Um selbst eine Sprache zu wählen, klicken Sie auf die
Sprache in der Statusleiste (siehe [Sprachen](/docs/languages#when-the-file-name-says-nothing)).

## Tags bearbeiten

- **Automatisch schließen.** Wenn Sie das `>` tippen, das ein Start-Tag beendet, wird sein End-Tag
  hinter dem Cursor eingefügt: `<section>` ergibt `<section>|</section>`. Leere Elemente
  wie `<br>`, `<img>` und `<input>` bekommen keines.
- **Das End-Tag trotzdem tippen.** Tippen Sie aus Gewohnheit `</section>`, verbindet sich das `/`
  mit dem End-Tag, das schon da ist, und der Rest überschreibt es, sodass Sie
  kein zweites bekommen. Nur das End-Tag des Elements, das Sie schließen, wird
  verbunden: `</b>` in `<p>Hello <b>world|</p>` getippt schreibt `</b>` vor das
  `</p>`. Tag-Namen passen in beliebiger Groß- und Kleinschreibung. Keine Vervollständigungsliste springt auf, während Sie
  darüber tippen.
- **Automatisch umbenennen.** Das Bearbeiten des Namens eines Start-Tags benennt sein End-Tag um, und
  umgekehrt. Wo der Sprachserver weiß, welche Tags zusammengehören (der
  HTML-Server, lemminx für XML, der TypeScript-Server für JSX- und TSX-Tags,
  Fragmente eingeschlossen, und der Astro-Server), fragt Editora ihn, sobald der Cursor
  in einem Tag-Namen ruht, und folgt seiner Antwort. Ein Leerzeichen oder etwas anderes,
  das nicht Teil eines Namens sein kann, beendet die Paarung, sodass `<div class` das
  End-Tag nicht umbenennt. Ein einziges Rückgängig nimmt einen Tastendruck und sein umbenanntes Gegenstück
  zusammen zurück.
- **Attribut-Anführungszeichen.** In einem Start-Tag fügt ein `=` direkt nach einem Attributnamen
  die Anführungszeichen ein, die unter **Anführungszeichen nach einem getippten oder vervollständigten =** gewählt sind
  (Einstellungen → Editor → Bearbeiten, neben **HTML/XML-Tags automatisch schließen**), mit dem
  Cursor dazwischen: `<a class=` ergibt `<a class="|">` mit *Doppelte Anführungszeichen* (der
  Standard) oder `<a class='|'>` mit *Einfache Anführungszeichen*; *Keine Anführungszeichen* lässt das `=`
  allein. Dieselbe Wahl gilt für ein Attribut, das aus der Vervollständigung des Sprachservers
  gewählt wird, und sie lässt sich auch bei ausgeschalteten Sprachservern ändern.
  - Angular-Bindungen zählen als Attributnamen: `=` nach `(click)`, `[value]`,
    `[(ngModel)]` oder `*ngIf` bringt ebenfalls seine Anführungszeichen mit, wie in
    `<button (click)="|">`.
  - Tippen Sie danach selbst dasselbe Anführungszeichen, gilt es als öffnendes
    Anführungszeichen, sodass `class="x"` getippt weiterhin `class="x"` ergibt.
  - Das andere Anführungszeichen zu tippen ersetzt das Paar, sodass `class='x'` getippt
    `class='x'` ergibt, auch wenn doppelte Anführungszeichen gewählt sind.
  - Ein Leerzeichen oder `>`, getippt, solange das Paar noch leer ist, nimmt das Paar zurück,
    sodass `a=>` getippt `a=>` ergibt.
  - Innerhalb von Vorlagen-Tags (`{% %}`, `{{ }}`, `<% %>`) oder
    im Code eines `<script>`, auch eines langen, werden keine Anführungszeichen hinzugefügt.

  Das ist Teil des automatischen Schließens, in HTML-Seiten und Vorlagen, nicht in XML.

Automatisches Schließen und Umbenennen sind standardmäßig an. Schalten Sie sie mit **HTML/XML-Tags
automatisch schließen** und **Gepaartes HTML/XML-Tag automatisch umbenennen** unter Einstellungen → Editor →
Bearbeiten aus, oder mit *Ansicht: Automatisches Tag-Schließen umschalten* (`view.toggleAutoCloseTags`)
und *Ansicht: Automatisches Tag-Umbenennen umschalten* (`view.toggleAutoRenameTag`).

## Kommentare und Einrückung

**Bearbeiten: Kommentar umschalten** (`edit.toggleComment`; `M-;` in der Emacs-Tastenbelegung,
Ctrl+/ in den anderen, ⌘/ unter macOS) verwendet die Syntax der Stelle, an der die Auswahl steht:

- `<!-- -->` im Markup,
- `/* */` in einem `<style>`,
- `//` in einem `<script>`.

In einer Zeile, die auch die Tags enthält, etwa `<script>init()</script>`, wird nur
der Code auskommentiert, mit `/* */`. Eine Auswahl, die vom Markup in
ein Skript oder einen Stil reicht, wird abgelehnt, und die Statusleiste sagt *Die Auswahl reicht vom
HTML in ein Skript, einen Stil oder einen PHP-Block: Kommentieren Sie jeden Teil einzeln*. Der
Inhalt von `<script type="text/x-template">` zählt als Markup.

**In einer Vorlage** wird eine Zeile mit Vorlagencode (`{% %}`, `{{ }}`, `{# #}`,
`<% %>`) in der eigenen Syntax der Engine auskommentiert, weil ein HTML-Kommentar
eine Template-Engine nicht aufhält: `<!-- {% include "x" %} -->` bindet trotzdem ein, und
`<!-- <% deleteAll() %> -->` läuft trotzdem.

| Engine | Dateien | Kommentar |
| --- | --- | --- |
| Jinja, Twig, Nunjucks | `.jinja`, `.jinja2`, `.j2`, `.twig`, `.njk` | `{# … #}` |
| Liquid | `.liquid` | `{% comment %} … {% endcomment %}` |
| ERB, EJS | `.erb`, `.ejs` | jedes Tag wird zu einem Kommentar-Tag: `<%= x %>` ergibt `<%#= x %>` |
| Handlebars | `.hbs`, `.handlebars` | `{{!-- … --}}` |
| Mustache | `.mustache` | `<!-- … -->`, wobei jedes Tag ein Kommentar-Tag wird: `{{x}}` ergibt `{{!x}}` |

Mustache hat keinen Blockkommentar: Sein `{{! }}` endet beim ersten `}}`, sodass eine
auskommentierte Zeile zu früh enden würde. Stattdessen wird jedes Tag in der Zeile zu einem Kommentar-Tag
(`{{{x}}}` ergibt `{{!{x}}`, und ein Kommentar `{{! c}}` ergibt `{{!! c}}`),
und die Zeile wird in `<!-- -->` eingeschlossen. Das Entfernen des Kommentars macht beides rückgängig.

In ERB und EJS bekommt ein Tag, das schon ein Kommentar ist (`<%# note %>`), ein zweites
`#`, wenn Sie den Block auskommentieren, in dem es steht, und das Entfernen des Kommentars nimmt jedem
Tag ein `#` weg, sodass Auskommentieren und Entkommentieren eines Blocks Ihre eigenen
`<%# … %>`-Kommentare zurückgibt.

Eine `.html`-Seite wird nach dem beurteilt, was sie verwendet:

- `<% %>` ist ERB.
- `{%` oder `{#` ist Liquid in einer Seite mit Front Matter oder unter `_includes/` oder
  `_layouts/` (Jekyll). Sonst ist es Django oder Jinja, und jede Zeile bekommt ihr
  eigenes `{# #}`, da der Kommentar von Django nur eine Zeile lang ist.
- Handlebars-Blöcke (`{{#each}}`, `{{/if}}`) nehmen `{{!-- --}}`.
- Go-Template-Aktionen (`{{ if }}`, `{{ range }}` von Hugo) nehmen `{{/* */}}`.
- Eine Seite mit nur `{{ value }}` von Angular oder Vue behält `<!-- -->`.

Zeilen ohne Vorlagencode behalten `<!-- -->`, und ein Kommentar, der verschachtelt würde, wird
abgelehnt.

**In einer PHP-Datei** wird der HTML-Teil mit `<!-- -->` auskommentiert, und der Code einer
Zeile, die einen PHP-Block öffnet, wird darin auskommentiert: `<?php echo 1; ?>` ergibt
`<?php /* echo 1; */ ?>`. Eine Auswahl, die in einer reinen `<?php`-Zeile beginnt,
kommentiert die Codezeilen darunter aus. In einer Zeile mit nur `<?php` oder einem `<?=`-Echo
sagt die Statusleiste *Diese Zeile öffnet einen PHP-Block: Kommentieren Sie den Code nach dem Öffner
oder wählen Sie die Zeilen darunter aus*.

**Enter** nach einem Start-Tag rückt die nächste Zeile ein. In einem `<script>` oder
`<style>` folgt Enter stattdessen den Klammerregeln: Es rückt nach `{` ein, und eine
getippte `}` richtet sich an ihrem Gegenstück aus. Enter zwischen `<style>` und `</style>` (oder
`<script>` und `</script>`) öffnet eine eingerückte Zeile und setzt das End-Tag in eine eigene
Zeile darunter.

**Tab** im führenden Leerraum einer Zeile rückt sie neu ein:

- In einem Inline-`<script>` oder -`<style>` folgt Tab den Klammern des Codes
  dort. Die erste Codezeile steht eine Ebene innerhalb des Start-Tags, und
  `</script>` richtet sich an `<script>` aus.
- In einer Zeile in `<pre>` oder `<textarea>` (oder `<listing>`, `<xmp>`,
  `<plaintext>`) behält Tab den Leerraum der Zeile und setzt den Cursor ans
  Ende ihrer Einrückung. In einer Leerzeile oder mit dem Cursor mitten in der Zeile fügt es
  eine Einrückung ein.

Diese Zeilen werden nie zum Neueinrücken an den Sprachserver geschickt, sodass Code und
vorformatierter Text nicht auf die Einrückung des Markups geschoben werden.

Enter und Tab finden das `<script>` oder `<style>`, in dem sie stehen, so wie ein Browser
es tut, und lesen dazu bis zu 100.000 Zeichen zurück: Ein langes Inline-Skript behält die
Klammerregeln bis ganz unten, und ein String in einem Skript, der `'<style>'`
oder `'<pre>'` enthält, beendet es nicht, da das nur `</script>` tut.

## Falten und Struktur

Elemente, die sich über mehrere Zeilen erstrecken, lassen sich einklappen. Ohne den Sprachserver übernimmt Editora
das Einklappen selbst: Tag-Namen passen in beliebiger Groß- und Kleinschreibung (`<DIV>`…`</div>`), leere
Elemente öffnen nichts, und der Inhalt von `<script>` und `<style>` wird übersprungen,
sodass ein Skript mit `a < b` die Faltungen darunter nicht stört. Läuft der Server,
werden seine Faltbereiche verwendet (siehe
[Falten und Auswahl](/docs/lsp-editing#folding-and-selection)).

**Struktur** gliedert die Seite:

- **Mit dem Server** listen Struktur, **Struktur: Springen zu…** und die Brotkrumen
  jedes Element auf, wiederholte Geschwister eingeschlossen (jeden Link eines `<nav>`, ein zweites
  `<script>`), und die Funktionen jedes Inline-Skripts.
- **Ohne ihn** beschriftet Editora Elemente so, wie der Server es tut
  (`header#hero.card`, erst das Tag, dann `#id`, dann `.class`), und listet die Elemente auf, die sich
  über mehrere Zeilen erstrecken, dazu einzeilige Überschriften (`<h1>` bis `<h6>`) und Elemente
  mit einer `id`. Weggelassene End-Tags, leere Elemente und Skriptinhalt werden berücksichtigt.
  Das **Element-Limit der Struktur** des XML-Servers (siehe
  [XML-Einstellungen](/docs/xml#xml-settings), standardmäßig 5.000) begrenzt, wie viele
  aufgelistet werden.

![widget.html mit geöffnetem Werkzeugfenster Struktur und ohne Sprachserver: html, head, body, main.widget, h1, p#count.count und div.buttons, jeweils mit seiner Zeile](/screenshots/docs/html-structure.png "Struktur ohne den Sprachserver: Elemente beschriftet mit Tag, dann #id, dann .class.")

## Rechtschreibprüfung

In einer HTML-Seite wird der Text geprüft, den Besucher lesen, außerdem Kommentare. Tags und
Attributnamen nicht, und die meisten Attributwerte auch nicht. Die Werte, die
Besucher lesen, werden geprüft: `alt`, `title`, `placeholder`, `aria-label` und
`aria-description`. Der Inhalt von `<script>`, `<style>`, `<pre>`, `<code>`,
`<kbd>`, `<samp>` und `<var>` wird übersprungen, während der Rest einer Zeile, die
ein Inline-`<script>` enthält, weiterhin geprüft wird. Ein Tag, das in einem Kommentar erwähnt wird,
schaltet die Prüfung nicht aus, und sein Name wird nicht als Wort geprüft. Vorlagen-Ausdrücke
und -Tags (`{{ … }}`, `{% … %}`, `<% … %>`) werden übersprungen, wo immer sie
stehen, auch in Werten von `title` und `alt`; Vorlagenkommentare (`{# #}`,
`<%# %>`) werden als Fließtext geprüft. Siehe
[Rechtschreibprüfung](/docs/languages#spell-checking).

## Snippets und neue Dateien

Snippets decken die Elemente nach Namen ab, mit den Formen `div.` und `div#`, `!` und
`html5` für eine ganze Seite sowie CSS- und JavaScript-Snippets in `<style>` und
`<script>`; siehe [HTML-Snippets](/docs/snippets-templates#html-snippets).

**Neue Datei aus Vorlage** (`template.new`) hat **HTML Page** (eine minimale
HTML5-Seite) und **HTML Page + CSS** (die Seite und ein Stylesheet, auf das sie verlinkt), beide
mit `<!DOCTYPE html>`, `UTF-8` und dem Viewport-Meta-Tag. **Datei: Neue Datei nach
Typ…** (`file.newFileOfType`) → **HTML** beginnt dieselbe Art von Seite.

## Emmet

Tab nach einer [Emmet](https://emmet.io)-Abkürzung erweitert sie, in HTML-Dateien
und HTML-Vorlagen:

| Sie tippen | Sie bekommen |
| --- | --- |
| `ul>li.item$*3` | eine Liste mit drei Einträgen, mit den Klassen `item1` bis `item3` |
| `nav>a{Home}+a{About}` | ein nav mit zwei Links |
| `.card>h2+p` | ein `div` der Klasse `card` mit einer Überschrift und einem Absatz |
| `table>tr*2>td*3` | eine Tabelle mit zwei Zeilen und drei Spalten |
| `form>label+input[type=email name=email]` | ein Formular mit einem beschrifteten Feld |

Die Syntax ist die von Emmet: ein Elementname (keiner ergibt `div` oder das, was das Elternelement
nahelegt: `li` in einer Liste, `td` in einer Zeile), `#id`, `.class`, `[attr=value]` und
`{text}`; `>` geht hinein, `+` fügt ein Geschwister hinzu, `^` steigt heraus, `*N` wiederholt und
`(…)` gruppiert. `$` nummeriert ein wiederholtes Element (`$$` füllt mit Nullen auf, `$@3` beginnt bei 3,
`$@-` zählt rückwärts). Leere Attribute und Elemente sind Tabstopps: Tab bewegt sich
durch sie, wie in einem Snippet. Text in geschweiften Klammern darf Leerzeichen enthalten.

Tab erweitert nur, was eindeutig eine Abkürzung ist: eine, die einen Operator verwendet, oder
die ein einzelnes HTML-Element nennt. Ein einfaches Wort wie `hello`, `file.txt` oder
`self-contained` bleibt, wie es getippt wurde, ebenso alles in einem `<script>`, einem
`<style>`, innerhalb eines Tags oder innerhalb eines Vorlagen-Tags (`{{ … }}`, `{% … %}`). Wenn der
Auslöser eines Snippets eine Abkürzung beendet (`ul>li`), wird die ganze Abkürzung
erweitert; ein Auslöser, der allein getippt wird (`a`), bleibt das Snippet. **Emmet: Abkürzung erweitern** (`emmet.expandAbbreviation`)
erweitert jede Abkürzung, auch ein benutzerdefiniertes Element wie `my-card`. **Emmet-Abkürzungen
in HTML mit Tab erweitern** unter Einstellungen → Snippets schaltet die Erweiterung mit Tab
aus.

## Links folgen

**Gehe zur Definition** (`lsp.gotoDefinition`: `M-.` in der Emacs-Tastenbelegung, F12 in
den Tastenbelegungen VS Code, CUA und Sublime, Ctrl+B in der von IntelliJ) oder **Ctrl/Cmd-Klick**
auf ein Attribut `href`, `src`, `poster`, `action` oder ein ähnliches öffnet die Datei, die es
nennt. Das funktioniert mit oder ohne HTML-Sprachserver und auch bei ausgeschaltetem LSP.

Editora löst den Link zuerst selbst auf, so wie ein Browser, und fragt den
Sprachserver nur, wenn das nichts auf der Festplatte ergibt:

- Das `<base href>` der Seite wird befolgt, eine `?query` wird weggelassen, `%20`, `%23` und
  andere Escapes werden dekodiert. So öffnen ein mit Cache-Busting versehenes `style.css?v=3`, eine Seite, die
  `<base href>` verwendet, und eine Datei namens `C#notes.html` (verlinkt als
  `C%23notes.html`) ihre Datei, auch bei laufendem HTML-Server.
- Ein wurzelrelativer Link (`/css/site.css`) geht von der Wurzel aus, die der
  [HTML-Sprachserver](/docs/html-language-server) für die Seite hat, ob
  ein Server läuft oder nicht: dem Projekt für eine Seite darin. Für eine Seite außerhalb
  des Projekts ist es der nächste Ordner, vom eigenen der Seite aufwärts, mit einem
  `package.json` oder `.git` (eines in Ihrem Home-Ordner oder darüber zählt
  nicht), sonst die eigene Website der Seite, der Ordner mit ihrer obersten `index.html`,
  so wie die [Live-Vorschau](/docs/html-live-preview#what-is-served) ihn findet. Die
  [Markup-Prüfungen](#markup-checks) verwenden dieselbe Wurzel.
- Ein Link mit einem `#fragment` öffnet die Datei an dem Element, dessen `id` (oder
  `<a name>`) passt. Ein Link, der nur `#top` ist, bewegt sich innerhalb der Seite. Ein Fragment,
  das kein Element nennt, sagt *Kein Element mit der ID „top“*.
- Ein Link auf einen Ordner öffnet dessen `index.html`. Ein Ordner ohne eine sagt
  *pages/ ist ein Ordner ohne index.html*.
- Eine Webadresse fragt **https://… im Browser öffnen?** mit **Öffnen**, jedes
  Mal, und öffnet sich dann in Ihrem Browser.
- Ein Link auf eine Datei, die es nicht gibt, sagt *Datei nicht gefunden: missing.html*.
  `mailto:`, `javascript:` und Vorlagenwerte (`{{ url }}`) sagen *Für … gibt es nichts zu
  öffnen*.

## Markup-Prüfungen

Editora prüft das Markup einer HTML-Seite selbst und markiert drei Dinge als
Warnungen:

- ein Element, das nie geschlossen wird: *Element \<div\> wird nicht geschlossen*;
- ein End-Tag, das nichts schließt: *End-Tag \</span\> schließt kein offenes Element*;
- ein Link auf eine lokale Datei, die es nicht gibt: *Datei nicht gefunden: missing.html*.

Elemente, deren End-Tag optional ist (`<li>`, `<p>`, `<td>`, `<option>` und die
anderen, die HTML erlaubt), leere Elemente, Kommentare und der Inhalt von `<script>` und
`<style>` zählen nie. Wie in einem Browser schließt `/>` nur ein leeres Element oder ein
Element in `<svg>` oder `<math>`: `<div/>` und `<x-icon/>` öffnen ihr Element,
und ein minifiziertes `<a href=/about/>` ist ein gewöhnliches Start-Tag.

**Angular-Templates** werden von Angular kompiliert, das jedes Element mit
`/>` schließt, sodass `<app-header />` dort geschlossen ist. Eine Seite gilt als Angular-Template,
wenn sie eine Datei `*.component.html` ist, wenn ein `angular.json` in einem Ordner
darüber liegt (bis zur Projektwurzel) oder wenn sie Angular-Syntax verwendet (`@if (…) {`,
`@for`, `@switch`, `@defer`, `*ngIf=`, `[value]="…"`, `(click)="…"`) außerhalb von
Code, den sie nur anzeigt. Eine einfache HTML-Seite meldet `<my-el />` weiterhin als nicht geschlossen.

Die Prüfung auf fehlende Dateien betrachtet nur Links, deren letzter Teil eine Endung hat, sodass
Routen wie `/about` und `docs/` nicht markiert werden, und überspringt Webadressen, Formular-`action`s
und `<base>`. Sie läuft nur für Seiten auf diesem Rechner. Ein Link wird nicht
gemeldet, wenn die Datei für das Build-Werkzeug der Website vorhanden ist:

- ein wurzelrelativer Link (oder jeder Link unter einem wurzelrelativen `<base href>`) nennt
  eine Datei im Ordner `public/` oder `static/` des Projekts (Vite, Create React
  App, Angular, SvelteKit, Hugo); ohne Projekt zählen diese Ordner neben der
  Seite;
- ein seitenrelativer Link nennt eine Datei unter demselben Pfad in `public/` oder
  `static/`, in einem Projekt, dessen Wurzel die Datei eines Build-Werkzeugs hat: `package.json`,
  `angular.json`, `vite.config.*`, `svelte.config.*`, `hugo.toml` (`.yaml`,
  `.json`) oder `config.toml`. Auf einer einfachen statischen Website ohne eine davon wird ein
  seitenrelativer Link, dessen Datei nur unter `public/` existiert, als fehlend gemeldet,
  da nichts sie von dort ausliefern wird;
- `assets/` gehört nicht zu diesen Ordnern (Angular liefert `src/assets` unter
  `/assets/` aus, und Hugo baut sein `assets/`, statt es zu veröffentlichen): Ein Link
  auf `img/logo.png`, dessen Datei nur unter `assets/img/logo.png` liegt, wird als
  fehlend gemeldet;
- in einem Angular-Template nennt ein seitenrelativer Link eine Datei im Quellordner
  der App (dem nächsten Ordner darüber mit einer `index.html`, meist `src/`) oder
  in `public/` oder `static/` des Projekts, sodass `assets/logo.svg` einer Komponente
  in `src/assets/` gefunden wird;
- der Link enthält einen Build-Platzhalter wie `%PUBLIC_URL%`;
- ein fehlendes `.css` hat eine Quelle `.scss`, `.sass` oder `.less` mit demselben Namen
  im selben Ordner (Jekyll baut `assets/css/style.css` aus einer solchen).

Ein wurzelrelativer Link geht von derselben Wurzel aus wie
[Gehe zur Definition](#following-links), auch für eine Seite außerhalb des Projekts.

Die Markierungen folgen der Festplatte: Eine verlinkte Datei anzulegen, zu löschen oder umzubenennen, aktualisiert
sie, ohne dass die Seite bearbeitet wird.

**Vorlagenseiten.** Eine `.html`-Seite, die Vorlagensyntax verwendet (Django, Jinja,
Jekyll, Hugo, Handlebars, ERB: `{% %}`, `{# #}`, `<% %>`, `{{#each}}`,
`{{ if }}`…), wird nicht auf nicht geschlossene Elemente und überzählige End-Tags geprüft, da
ihre Tags auf mehrere Dateien verteilt sind; ihre Links schon. Dasselbe gilt für eine Seite
in einem Vorlagenordner (`templates/`, `_includes/`, `_layouts/`, `layouts/`,
`partials/`, `_partials/` oder `includes/`) zwischen der Projektwurzel und der
Seite. Eine Seite, die nur `{{ value }}` von Angular oder Vue hat, wird wie gewohnt geprüft.
Vorlagensyntax zählt nur im eigenen Markup der Seite, nicht in Code, den sie anzeigt oder
als Daten enthält: Eine Seite, die `{% if %}` in einem `<pre>` oder `<code>` (oder einer
`<textarea>`, einem Kommentar, `<style>` oder `<script>`) zeigt oder eine Underscore-Vorlage
in einem `<script type="text/template">` hält, wird weiterhin auf nicht geschlossene
Elemente geprüft und weiterhin formatiert.

Mit dem HTML-Sprachserver kommen diese Warnungen zu den eigenen
Diagnosen des Servers im Fenster Probleme und im Problemzähler hinzu, mit `editora` als
Quelle. Ohne ihn erscheinen sie als Wellenlinien in der Seite, mit der Meldung
beim Hovern, aber nicht im Fenster Probleme.

Die Prüfungen gelten für `.html`- und `.htm`-Dateien, nicht für `.xhtml` oder Vorlagen. Sie
sind standardmäßig an; schalten Sie sie mit **HTML-Markup prüfen** unter Einstellungen →
Editor → Bearbeiten aus.

## Zugehörige Datei

**Gehe zu: Zugehörige Datei** (`nav.relatedFile`) bietet von einer Seite aus zuerst die Stylesheets und
Skripte an, die sie lädt (`<link href>`, `<script src>`), soweit es sie gibt.
Von einer `.css`-, `.js`- oder `.mjs`-Datei aus bietet es die Seiten des Projekts an, die sie laden.
Diese Richtung liest die indizierten Seiten des Projekts, daher braucht sie den
[Symbolindex](/docs/code-navigation#go-to-symbol-in-project). Siehe
[Gehe zur zugehörigen Datei](/docs/code-navigation#go-to-related-file).

## Formatierung

**Dokument formatieren** (`lsp.formatDocument`: `C-c l f` in der Emacs-Tastenbelegung,
Shift+Alt+F in den Tastenbelegungen VS Code, CUA und Sublime, Ctrl+Alt+L in der von IntelliJ)
formatiert eine HTML-Datei mit oder ohne den Sprachserver.

**Mit dem Server** wird sein Formatierer verwendet, mit den Einstellungen auf der
[HTML-Karte](/docs/html-language-server#settings--lsp--html):

- Der Inhalt von `<pre>`, `<code>` und `<textarea>` bleibt genau so, wie er geschrieben ist,
  sodass Codebeispiele und der Standardwert einer Textarea ihre Leerzeichen behalten. Code in `<script>`
  wird nie als HTML neu umbrochen; er wird als JavaScript formatiert.
- Editora kümmert sich selbst um den abschließenden Zeilenumbruch, nicht der Server: Die Datei
  endet mit einem, wenn `insert_final_newline` aus ihrer EditorConfig das sagt, sonst wenn
  das `html`-Objekt des Projekts `format.endWithNewline` setzt, sonst wenn sie vorher einen
  hatte. So erscheint vor keinem `</style>` eine Leerzeile, und das Formatieren einer
  bereits formatierten Seite sagt *Bereits formatiert* und hinterlässt keinen Rückgängig-Schritt,
  auch mit `insert_final_newline = true`.
- Code in einem `<script>` bekommt die JavaScript-Abstände von VS Code
  (`function f() { return 1 }`), und ein `<style>` die CSS-Formatierung von VS Code.
- Lange Zeilen werden bei `max_line_length` aus der EditorConfig der Datei umbrochen (nie bei
  `off`), sonst bei **Zeilen umbrechen bei Spalte** (standardmäßig 120).
- Die Einrückung ist die eigene der Datei: `indent_style` und
  `indent_size` aus der EditorConfig, sonst das, was die Datei bereits verwendet.

**Auswahl formatieren** formatiert nur die ausgewählten Zeilen. Wenn der Server eine Zeitüberschreitung hat,
stoppt oder ablehnt, sagt die Statusleiste *Formatieren fehlgeschlagen: …* mit dem Grund
statt *Bereits formatiert*.

**Ohne den Server** (LSP aus oder kein HTML-Server läuft) setzt Editoras eigener
Formatierer ein Blockelement pro Zeile und rückt nach Verschachtelung ein, in der
Einrückungseinheit der Datei.

- Nur Blockelemente bekommen eine eigene Zeile. Alles andere bleibt in der
  Textzeile, in der es steht: `<select>`, `<textarea>`, `<svg>`, `<video>`, benutzerdefinierte
  Elemente und ein Kommentar mitten in einem Wort (`foo<!-- x -->bar`), sodass das Formatieren
  der gerenderten Seite keine Leerzeichen hinzufügt.
- Der Inhalt von `<pre>` und `<textarea>` bleibt genau erhalten. Der Code in einem
  `<style>` oder in einem JavaScript- oder JSON-`<script>` behält seine eigenen relativen
  Einrückungen und bewegt sich mit seinem Start-Tag, eine Ebene darin, und ein End-Tag in
  einer eigenen Zeile richtet sich am Start-Tag aus. Wenn ein String im Code über mehrere
  Zeilen läuft, bewegt sich nur das End-Tag.
- Jedes andere Skript, etwa ein `<script type="text/x-template">` mit einer
  Vue- oder Underscore-Vorlage, bleibt genau so, wie es geschrieben ist.
- In einer Seite, die den Kontrollfluss von Angular verwendet, werden die Zeilen eines Blocks `@if`, `@for`,
  `@switch`, `@case` oder `@defer` (und nach einem `} @else {`) eine Ebene
  darin eingerückt, und die `}`, die ihn beendet, richtet sich an seinem `@` aus.
- Ihre Zeilenumbrüche um Text bleiben erhalten, ebenso bis zu eine Leerzeile hintereinander.

Es sagt *Mit dem integrierten HTML-Formatierer formatiert*. Bleibt ein Tag, Kommentar,
Skript oder `<pre>` offen, sagt es *Nicht formatiert: Ein Tag, Kommentar, Skript
oder \<pre\> ist nicht geschlossen* und ändert nichts.

**Vorlagenseiten werden nicht formatiert**, weder mit dem Server noch ohne ihn: Eine `.html`-Seite,
die in ihrem eigenen Markup Vorlagensyntax verwendet (Django, Jinja, Hugo, Handlebars, ERB: `{% %}`,
`<% %>`, `{{#each}}`, `{{ if }}`…), wie bei den
[Markup-Prüfungen](#markup-checks), bleibt unverändert mit *Nicht formatiert: Diese Seite
verwendet Template-Syntax*, da ein Formatierer ihre Tags kaputt machen würde. In einer Datei vom Typ HTML
Template (Jinja, Twig, ERB…), die kein Server liest, sagt Dokument formatieren
*Kein Formatierer für diese Datei verfügbar*, ob LSP an oder aus ist. Handlebars-Dateien
(`.hbs`) werden weiterhin mit dem Server formatiert.

## Mehr zu HTML

- [HTML-Sprachserver](/docs/html-language-server): den HTML-Sprachserver installieren, die Vervollständigung, Hover-Infos und Prüfungen, die er bringt, die Farbauswahl, seine Einstellungen und was er nicht tut.
- [HTML-Live-Vorschau](/docs/html-live-preview): eine HTML-Seite vom lokalen Server von Editora im Browser öffnen und beim Tippen neu laden lassen, für lokale, verschlüsselte und entfernte Dateien.
