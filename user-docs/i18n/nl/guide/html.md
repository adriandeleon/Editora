---
title: HTML
description: "Tags automatisch sluiten en hernoemen, commentaar en inspringing binnen style en script, links die je kunt volgen, markupcontroles, sjablonen en opmaak."
source: 645205c73e42
---

Bestanden die eindigen op `.html`, `.htm` en `.xhtml` openen als HTML. Het meeste van wat deze
pagina beschrijft, werkt meteen: kleuring, tags bewerken, commentaar,
vouwen, Structuur, spellingcontrole, fragmenten, links volgen, markupcontroles
en Document opmaken hebben niets geïnstalleerd nodig. De
[HTML-taalserver](/docs/html-language-server) voegt aanvulling, hover,
problemen in ingebedde CSS en JavaScript, en een eigen formatter toe. Het
[live voorbeeld](/docs/html-live-preview) opent de pagina in je browser en herlaadt haar terwijl
je bewerkt.

## HTML-bestanden openen

Naast de drie extensies opent een bestand waarvan de naam niets zegt (geen extensie)
als HTML als het begint met `<!doctype html` of een `<html>`-tag, in hoofd- of kleine letters,
na een eventuele byte-order mark, lege regels en `<!-- -->`-commentaar.
Een `.txt`-bestand blijft platte tekst.

**Sjablonen** openen ook als HTML:

- Jinja-, Nunjucks-, Twig-, Liquid-, Mustache-, ERB-, EJS- en Elixir-bestanden voor EEx en
  HEEx (`.html.erb`, `.erb`, `.ejs`, `.njk`, `.jinja`, `.jinja2`, `.j2`,
  `.twig`, `.liquid`, `.mustache`, `.html.eex`, `.leex`, `.heex`) heten **HTML
  Template** in de statusbalk. EEx en HEEx kleuren de Elixir erin als
  Elixir: `<%= %>`, en in HEEx `{@assigns}` en attributen zoals
  `:if={…}`, met `<.component>`-tags.
- Handlebars-bestanden (`.hbs`, `.handlebars`) heten **Handlebars**.

Beide krijgen de HTML-kleuren, tags automatisch sluiten en hernoemen, vouwen, Structuur,
spellingcontrole, de HTML-fragmenten en `<!-- -->`-commentaar (een regel sjablooncode
krijgt het eigen commentaar van de engine; zie
[Commentaar en inspringing](#comments-and-indentation)). De HTML-taalserver
leest een HTML Template met de sjabloontags weggepoetst, zodat de
HTML eromheen aanvulling, hover, tagparen en het overzicht krijgt, en de
sjabloonsyntaxis nooit als fout wordt gemeld. Sjablonen worden niet opgemaakt
(zie [HTML-sjablonen op de server](/docs/html-language-server#html-templates)).
Handlebars-bestanden krijgen de aanvulling, hover en opmaak van de server zoals ze
zijn. Een sjabloon dat is genoemd naar het bestand dat het weergeeft,
zoals `nginx.conf.j2`, `config.yml.erb` of `theme.css.liquid`, opent in plaats daarvan in de taal van dat
bestand, zodat een Ansible- of Chef-sjabloon niet HTML wordt genoemd.
`page.html.erb` blijft een HTML Template. Om zelf een taal te kiezen, klik je op de
taal in de statusbalk (zie [Talen](/docs/languages#when-the-file-name-says-nothing)).

## Tags bewerken

- **Automatisch sluiten.** Het typen van de `>` die een begintag afsluit, voegt de eindtag
  na de cursor in: `<section>` geeft `<section>|</section>`. Lege elementen
  zoals `<br>`, `<img>` en `<input>` krijgen er geen.
- **Toch de eindtag typen.** Als je uit gewoonte `</section>` typt, voegt de `/`
  zich bij de eindtag die er al staat en stapt de rest eroverheen, zodat je
  geen tweede krijgt. Alleen de eindtag van het element dat je sluit, wordt
  samengevoegd: `</b>` typen binnen `<p>Hello <b>world|</p>` schrijft `</b>` vóór de
  `</p>`. Tagnamen komen overeen ongeacht hoofd- of kleine letters. Er verschijnt geen aanvullingslijst terwijl je
  eroverheen typt.
- **Automatisch hernoemen.** De naam van een begintag bewerken, hernoemt de eindtag, en
  andersom. Waar de taalserver weet welke tags bij elkaar horen (de
  HTML-server, lemminx voor XML, de TypeScript-server voor JSX- en TSX-tags,
  fragmenten inbegrepen, en de Astro-server), vraagt Editora het hem zodra de cursor
  in een tagnaam stilstaat, en volgt het zijn antwoord. Een spatie of iets anders typen
  dat geen deel van een naam kan zijn, beëindigt de koppeling, zodat `<div class` de
  eindtag niet hernoemt. Eén keer Ongedaan maken neemt een toetsaanslag en zijn hernoemde partner
  samen terug.
- **Aanhalingstekens van attributen.** In een begintag voegt het typen van `=` direct na een attribuutnaam
  de aanhalingstekens in die zijn gekozen in **Aanhalingstekens na een getypte of aangevulde =**
  (Instellingen → Editor → Bewerken, naast **HTML-/XML-tags automatisch sluiten**), met de
  cursor ertussen: `<a class=` geeft `<a class="|">` met *Dubbele aanhalingstekens* (de
  standaard), of `<a class='|'>` met *Enkele aanhalingstekens*; *Geen aanhalingstekens* laat de `=`
  met rust. Dezelfde keuze geldt voor een attribuut dat uit de aanvulling van de taalserver
  wordt gekozen, en kan worden gewijzigd met taalservers uit.
  - Angular-bindingen tellen als attribuutnamen: `=` na `(click)`, `[value]`,
    `[(ngModel)]` of `*ngIf` brengt ook aanhalingstekens mee, zoals in
    `<button (click)="|">`.
  - Als je daarna zelf hetzelfde aanhalingsteken typt, telt het als het openende
    aanhalingsteken, dus `class="x"` typen geeft nog steeds `class="x"`.
  - Het andere aanhalingsteken typen vervangt het paar, dus `class='x'` typen geeft
    `class='x'`, ook met dubbele aanhalingstekens gekozen.
  - Een spatie of `>` getypt terwijl het paar nog leeg is, neemt het paar terug,
    dus `a=>` typen geeft `a=>`.
  - Er worden geen aanhalingstekens toegevoegd binnen sjabloontags (`{% %}`, `{{ }}`, `<% %>`), of
    in de code van een `<script>`, zelfs een lange.

  Dit hoort bij automatisch sluiten, in HTML-pagina's en sjablonen, niet in XML.

Automatisch sluiten en automatisch hernoemen staan standaard aan. Zet ze uit met **HTML-/XML-tags
automatisch sluiten** en **Gepaarde HTML-/XML-tag automatisch hernoemen** in Instellingen → Editor →
Bewerken, of met *Beeld: Tags automatisch sluiten in-/uitschakelen* (`view.toggleAutoCloseTags`)
en *Beeld: Tag automatisch hernoemen in-/uitschakelen* (`view.toggleAutoRenameTag`).

## Commentaar en inspringing

**Bewerken: Commentaar in-/uitschakelen** (`edit.toggleComment`; `M-;` in het Emacs-sneltoetsenschema,
Ctrl+/ in de andere, ⌘/ op macOS) gebruikt de syntaxis van de plek waar de selectie staat:

- `<!-- -->` in de markup,
- `/* */` binnen een `<style>`,
- `//` binnen een `<script>`.

Op een regel die ook de tags bevat, zoals `<script>init()</script>`, wordt alleen
de code in commentaar gezet, met `/* */`. Een selectie die van de markup doorloopt in
een script of style, wordt geweigerd, en de statusbalk zegt *De selectie loopt van de HTML naar een
script-, style- of PHP-blok: zet elk deel afzonderlijk in commentaar*. De
inhoud van `<script type="text/x-template">` telt als markup.

**In een sjabloon** wordt een regel met sjablooncode (`{% %}`, `{{ }}`, `{# #}`,
`<% %>`) in commentaar gezet in de eigen syntaxis van de engine, omdat een HTML-commentaar
een sjabloonengine niet tegenhoudt: `<!-- {% include "x" %} -->` voegt nog steeds in, en
`<!-- <% deleteAll() %> -->` draait nog steeds.

| Engine | Bestanden | Commentaar |
| --- | --- | --- |
| Jinja, Twig, Nunjucks | `.jinja`, `.jinja2`, `.j2`, `.twig`, `.njk` | `{# … #}` |
| Liquid | `.liquid` | `{% comment %} … {% endcomment %}` |
| ERB, EJS | `.erb`, `.ejs` | elke tag wordt een commentaartag: `<%= x %>` geeft `<%#= x %>` |
| Handlebars | `.hbs`, `.handlebars` | `{{!-- … --}}` |
| Mustache | `.mustache` | `<!-- … -->`, met elke tag als commentaartag: `{{x}}` geeft `{{!x}}` |

Mustache heeft geen blokcommentaar: zijn `{{! }}` eindigt bij de eerste `}}`, dus een
regel in commentaar zou te vroeg eindigen. In plaats daarvan wordt elke tag op de regel een commentaartag
(`{{{x}}}` geeft `{{!{x}}`, en een commentaar `{{! c}}` geeft `{{!! c}}`),
en wordt de regel omringd door `<!-- -->`. Commentaar weghalen maakt beide ongedaan.

In ERB en EJS krijgt een tag die al commentaar is (`<%# note %>`), een tweede
`#` als je het blok waarin hij staat in commentaar zet, en commentaar weghalen haalt één `#` van
elke tag af, dus een blok in en uit commentaar zetten geeft je eigen
`<%# … %>`-commentaar terug.

Een `.html`-pagina wordt beoordeeld op wat ze gebruikt:

- `<% %>` is ERB.
- `{%` of `{#` is Liquid in een pagina met front matter of onder `_includes/` of
  `_layouts/` (Jekyll). Anders is het Django of Jinja, en krijgt elke regel zijn
  eigen `{# #}`, omdat het commentaar van Django maar één regel lang mag zijn.
- Handlebars-blokken (`{{#each}}`, `{{/if}}`) krijgen `{{!-- --}}`.
- Acties van Go-sjablonen (`{{ if }}`, `{{ range }}` van Hugo) krijgen `{{/* */}}`.
- Een pagina met alleen `{{ value }}` van Angular of Vue houdt `<!-- -->`.

Regels zonder sjablooncode houden `<!-- -->`, en een commentaar dat genest zou worden, wordt
geweigerd.

**In een PHP-bestand** wordt het HTML-deel in commentaar gezet met `<!-- -->`, en wordt de code van een
regel die een PHP-blok opent, binnen dat blok in commentaar gezet: `<?php echo 1; ?>` geeft
`<?php /* echo 1; */ ?>`. Een selectie die begint op een kale `<?php`-regel,
zet de coderegels eronder in commentaar. Op een regel met alleen `<?php`, of een `<?=`-echo,
zegt de statusbalk *Deze regel opent een PHP-blok: zet de code na de opener in commentaar,
of selecteer de regels eronder*.

**Enter** na een begintag laat de volgende regel inspringen. Binnen een `<script>` of
`<style>` volgt Enter in plaats daarvan de regels voor accolades: het springt in na `{`, en een
getypte `}` lijnt uit met zijn opener. Enter tussen `<style>` en `</style>` (of
`<script>` en `</script>`) opent een ingesprongen regel en zet de eindtag op een
eigen regel eronder.

**Tab** in de witruimte aan het begin van een regel laat de regel opnieuw inspringen:

- In een inline `<script>` of `<style>` volgt Tab de accolades van de code
  daar. De eerste coderegel staat één niveau binnen de begintag, en
  `</script>` lijnt uit met `<script>`.
- Op een regel binnen `<pre>` of `<textarea>` (of `<listing>`, `<xmp>`,
  `<plaintext>`) behoudt Tab de witruimte van de regel en zet de cursor aan het
  eind van de inspringing. Op een lege regel, of met de cursor midden in de regel, voegt het
  één inspringing in.

Deze regels worden nooit naar de taalserver gestuurd om opnieuw in te springen, dus code en
voorgeformatteerde tekst worden niet naar de inspringing van de markup geduwd.

Enter en Tab vinden het `<script>` of `<style>` waarin ze staan zoals een browser
dat doet, door tot 100.000 tekens terug te lezen: een lang inline script houdt de
accoladeregels helemaal tot onderaan, en een string in een script die `'<style>'`
of `'<pre>'` bevat, beëindigt het niet, omdat alleen `</script>` dat doet.

## Vouwen en Structuur

Elementen die over meerdere regels lopen, kunnen worden samengevouwen. Zonder de taalserver vouwt Editora
ze zelf in: tagnamen komen overeen ongeacht hoofd- of kleine letters (`<DIV>`…`</div>`), lege
elementen openen niets, en de inhoud van `<script>` en `<style>` wordt overgeslagen,
zodat een script met `a < b` de vouwgebieden eronder niet breekt. Als de server
draait, worden zijn vouwbereiken gebruikt (zie
[Vouwen en selectie](/docs/lsp-editing#folding-and-selection)).

**Structuur** geeft een overzicht van de pagina:

- **Met de server** tonen Structuur, **Structuur: Springen naar…** en de breadcrumb
  elk element, herhaalde broers en zussen inbegrepen (elke link van een `<nav>`, een tweede
  `<script>`), en de functies van elk inline script.
- **Zonder de server** benoemt Editora elementen zoals de server dat doet
  (`header#hero.card`, eerst de tag, dan `#id`, dan `.class`) en toont het de elementen die
  over meerdere regels lopen, plus koppen van één regel (`<h1>` tot `<h6>`) en elementen
  met een `id`. Weggelaten eindtags, lege elementen en scriptinhoud worden afgehandeld.
  De **Limiet voor structuurelementen** van de XML-server (zie
  [XML-instellingen](/docs/xml#xml-settings), standaard 5.000) begrenst hoeveel er
  worden getoond.

![widget.html met het toolvenster Structuur open en geen taalserver: html, head, body, main.widget, h1, p#count.count en div.buttons, elk met zijn regel](/screenshots/docs/html-structure.png "Structuur zonder de taalserver: elementen benoemd met eerst de tag, dan #id, dan .class.")

## Spellingcontrole

In een HTML-pagina wordt de tekst gecontroleerd die bezoekers lezen, en het commentaar. Tags en
attribuutnamen niet, en de meeste attribuutwaarden ook niet. De waarden die
bezoekers wel lezen, worden gecontroleerd: `alt`, `title`, `placeholder`, `aria-label` en
`aria-description`. De inhoud van `<script>`, `<style>`, `<pre>`, `<code>`,
`<kbd>`, `<samp>` en `<var>` wordt overgeslagen, terwijl de rest van een regel met
een inline `<script>` wel wordt gecontroleerd. Een tag die in een commentaar wordt genoemd, zet
de controle niet uit, en zijn naam wordt niet als woord gecontroleerd. Sjabloon-expressies
en -tags (`{{ … }}`, `{% … %}`, `<% … %>`) worden overgeslagen waar ze
ook staan, ook in waarden van `title` en `alt`; sjablooncommentaar (`{# #}`,
`<%# %>`) wordt als proza gecontroleerd. Zie
[Spellingcontrole](/docs/languages#spell-checking).

## Fragmenten en nieuwe bestanden

Fragmenten dekken de elementen op naam, met de vormen `div.` en `div#`, `!` en
`html5` voor een hele pagina, en CSS- en JavaScript-fragmenten binnen `<style>` en
`<script>`; zie [HTML-fragmenten](/docs/snippets-templates#html-snippets).

**Nieuw bestand uit sjabloon** (`template.new`) heeft **HTML Page** (een minimale
HTML5-pagina) en **HTML Page + CSS** (de pagina en een stylesheet waarnaar ze linkt), beide
met `<!DOCTYPE html>`, `UTF-8` en de viewport-meta. **Bestand: Nieuw bestand van
type…** (`file.newFileOfType`) → **HTML** begint hetzelfde soort pagina.

## Emmet

Tab na een [Emmet](https://emmet.io)-afkorting vouwt haar uit, in HTML-bestanden
en HTML-sjablonen:

| Je typt | Je krijgt |
| --- | --- |
| `ul>li.item$*3` | een lijst met drie items, met de klassen `item1` tot `item3` |
| `nav>a{Home}+a{About}` | een nav met twee links |
| `.card>h2+p` | een `div` met klasse `card` met een kop en een alinea |
| `table>tr*2>td*3` | een tabel met twee rijen en drie kolommen |
| `form>label+input[type=email name=email]` | een formulier met een veld met label |

De syntaxis is die van Emmet: een elementnaam (geen naam geeft `div`, of wat de ouder
impliceert: `li` in een lijst, `td` in een rij), `#id`, `.class`, `[attr=value]` en
`{text}`; `>` gaat naar binnen, `+` voegt een broer of zus toe, `^` klimt naar buiten, `*N` herhaalt en
`(…)` groepeert. `$` nummert een herhaald element (`$$` vult aan met nullen, `$@3` begint bij 3,
`$@-` telt af). Lege attributen en elementen zijn tabstops: Tab gaat er
langs, zoals in een fragment. Tekst tussen accolades mag spaties bevatten.

Tab vouwt alleen uit wat duidelijk een afkorting is: een die een operator gebruikt, of
één HTML-element noemt. Een gewoon woord zoals `hello`, `file.txt` of
`self-contained` blijft zoals getypt, en dat geldt ook voor alles in een `<script>`, een
`<style>`, binnen een tag of binnen een sjabloontag (`{{ … }}`, `{% … %}`). Als de trigger van een
fragment een afkorting afsluit (`ul>li`), wordt de hele afkorting
uitgevouwen; een trigger die op zichzelf wordt getypt (`a`), is nog steeds het fragment. **Emmet: Afkorting uitvouwen** (`emmet.expandAbbreviation`)
vouwt elke afkorting uit, een custom element zoals `my-card` inbegrepen. **Emmet-afkortingen
uitvouwen met Tab in HTML** in Instellingen → Fragmenten zet het uitvouwen met Tab
uit.

## Links volgen

**Ga naar definitie** (`lsp.gotoDefinition`: `M-.` in het Emacs-sneltoetsenschema, F12 in
de sneltoetsenschema's van VS Code, CUA en Sublime, Ctrl+B in dat van IntelliJ) of **Ctrl/Cmd-klik**
op een `href`, `src`, `poster`, `action` of vergelijkbaar attribuut opent het bestand dat het
noemt. Dit werkt met of zonder de HTML-taalserver, en met LSP uit.

Editora lost de link eerst zelf op, zoals een browser dat doet, en vraagt de
taalserver alleen als dat niets op schijf oplevert:

- De `<base href>` van de pagina wordt gevolgd, een `?query` wordt weggelaten, `%20`, `%23` en
  andere escapes worden gedecodeerd. Zo openen een cache-busting `style.css?v=3`, een pagina die
  `<base href>` gebruikt en een bestand met de naam `C#notes.html` (gelinkt als
  `C%23notes.html`) hun bestand, ook als de HTML-server draait.
- Een root-relatieve link (`/css/site.css`) begint bij de root die de
  [HTML-taalserver](/docs/html-language-server) voor de pagina heeft, of er nu
  een server draait of niet: het project voor een pagina erin. Voor een pagina buiten
  het project is het de dichtstbijzijnde map, vanaf die van de pagina omhoog, met een
  `package.json` of `.git` (een in je thuismap of daarboven telt
  niet), anders de eigen site van de pagina, de map met haar bovenste `index.html`,
  zoals het [live voorbeeld](/docs/html-live-preview#what-is-served) die vindt. De
  [markupcontroles](#markup-checks) gebruiken dezelfde root.
- Een link met een `#fragment` opent het bestand bij het element waarvan de `id` (of
  `<a name>`) overeenkomt. Een link die alleen `#top` is, verplaatst binnen de pagina. Een fragment
  dat geen element noemt, zegt *Geen element met id "top"*.
- Een link naar een map opent de `index.html` ervan. Een map zonder die zegt
  *pages/ is een map zonder index.html*.
- Een webadres vraagt **https://… in de browser openen?** met **Openen**, elke
  keer, en opent dan in je browser.
- Een link naar een bestand dat niet bestaat, zegt *Bestand niet gevonden: missing.html*.
  `mailto:`, `javascript:` en sjabloonwaarden (`{{ url }}`) zeggen *Niets om te
  openen voor …*.

## Markupcontroles

Editora controleert de markup van een HTML-pagina zelf en markeert drie dingen als
waarschuwing:

- een element dat nooit wordt gesloten: *Element \<div\> is niet gesloten*;
- een eindtag die niets sluit: *Eindtag \</span\> sluit geen geopend element*;
- een link naar een lokaal bestand dat niet bestaat: *Bestand niet gevonden: missing.html*.

Elementen waarvan de eindtag optioneel is (`<li>`, `<p>`, `<td>`, `<option>` en de
andere die HTML toestaat), lege elementen, commentaar en de inhoud van `<script>` en
`<style>` tellen nooit mee. Net als in een browser sluit `/>` alleen een leeg element of een
element binnen `<svg>` of `<math>`: `<div/>` en `<x-icon/>` openen hun element,
en een geminificeerde `<a href=/about/>` is een gewone begintag.

**Angular-sjablonen** worden gecompileerd door Angular, dat elk element sluit met
`/>`, dus `<app-header />` is daar gesloten. Een pagina telt als Angular-sjabloon
als het een `*.component.html`-bestand is, als er een `angular.json` in een map
erboven staat (tot de projectroot), of als ze Angular-syntaxis gebruikt (`@if (…) {`,
`@for`, `@switch`, `@defer`, `*ngIf=`, `[value]="…"`, `(click)="…"`) buiten
code die ze alleen toont. Een gewone HTML-pagina meldt `<my-el />` nog steeds als niet gesloten.

De controle op ontbrekende bestanden kijkt alleen naar links waarvan het laatste deel een extensie heeft, dus
routes zoals `/about` en `docs/` worden niet gemarkeerd, en slaat webadressen, de
`action` van formulieren en `<base>` over. Ze draait alleen voor pagina's op deze computer. Een link wordt niet
gemeld als het bestand er is voor de buildtool van de site:

- een root-relatieve link (of een link onder een root-relatieve `<base href>`) noemt
  een bestand in de `public/`- of `static/`-map van het project (Vite, Create React
  App, Angular, SvelteKit, Hugo); zonder project tellen die mappen naast de
  pagina;
- een pagina-relatieve link noemt een bestand op hetzelfde pad onder `public/` of
  `static/`, in een project waarvan de root een bestand van een buildtool heeft: `package.json`,
  `angular.json`, `vite.config.*`, `svelte.config.*`, `hugo.toml` (`.yaml`,
  `.json`) of `config.toml`. Op een gewone statische site, zonder een van die bestanden, wordt een
  pagina-relatieve link waarvan het bestand alleen onder `public/` bestaat, als
  ontbrekend gemeld, omdat niets het daarvandaan zal serveren;
- `assets/` is niet een van deze mappen (Angular serveert `src/assets` op
  `/assets/`, en Hugo bouwt zijn `assets/` in plaats van ze te publiceren): een link
  naar `img/logo.png` waarvan het bestand alleen op `assets/img/logo.png` staat, wordt als
  ontbrekend gemeld;
- in een Angular-sjabloon noemt een pagina-relatieve link een bestand in de bronmap
  van de app (de dichtstbijzijnde map erboven met een `index.html`, meestal `src/`) of
  in de `public/` of `static/` van het project, dus de `assets/logo.svg` van een component
  wordt gevonden in `src/assets/`;
- de link bevat een buildplaceholder zoals `%PUBLIC_URL%`;
- een ontbrekende `.css` heeft een `.scss`-, `.sass`- of `.less`-bron met dezelfde naam
  in dezelfde map (Jekyll bouwt `assets/css/style.css` uit zo'n bron).

Een root-relatieve link begint bij dezelfde root als
[Ga naar definitie](#following-links), ook voor een pagina buiten het project.

De markeringen volgen de schijf: een gelinkt bestand maken, verwijderen of hernoemen werkt
ze bij zonder de pagina te bewerken.

**Sjabloonpagina's.** Een `.html`-pagina die sjabloonsyntaxis gebruikt (Django, Jinja,
Jekyll, Hugo, Handlebars, ERB: `{% %}`, `{# #}`, `<% %>`, `{{#each}}`,
`{{ if }}`…), wordt niet gecontroleerd op niet-gesloten elementen en losse eindtags, omdat
haar tags over bestanden verdeeld zijn; haar links wel. Hetzelfde geldt voor een pagina
in een sjabloonmap (`templates/`, `_includes/`, `_layouts/`, `layouts/`,
`partials/`, `_partials/` of `includes/`) tussen de projectroot en de
pagina. Een pagina die alleen `{{ value }}` van Angular of Vue heeft, wordt zoals gewoonlijk gecontroleerd.
Sjabloonsyntaxis telt alleen in de eigen markup van de pagina, niet in code die ze toont of
als data bevat: een pagina die `{% if %}` toont in een `<pre>` of `<code>` (of een
`<textarea>`, commentaar, `<style>` of `<script>`), of een Underscore-sjabloon
bewaart in een `<script type="text/template">`, wordt nog steeds gecontroleerd op niet-gesloten
elementen, en wordt nog steeds opgemaakt.

Met de HTML-taalserver komen deze waarschuwingen bij de eigen
diagnostiek van de server in het venster Problemen en de probleemteller, met `editora` als
bron. Zonder de server verschijnen ze als kronkellijnen in de pagina, met de melding
bij hover, maar niet in het venster Problemen.

De controles gelden voor `.html`- en `.htm`-bestanden, niet voor `.xhtml` of sjablonen. Ze
staan standaard aan; zet ze uit met **HTML-markupcontroles** in Instellingen →
Editor → Bewerken.

## Gerelateerd bestand

**Ga naar: Gerelateerd bestand** (`nav.relatedFile`) vanaf een pagina biedt eerst de stylesheets en
scripts aan die ze laadt (`<link href>`, `<script src>`), de exemplaren die bestaan.
Vanaf een `.css`-, `.js`- of `.mjs`-bestand biedt het de pagina's van het project aan die het laden.
Die richting leest de geïndexeerde pagina's van het project, dus ze heeft de
[symboolindex](/docs/code-navigation#go-to-symbol-in-project) nodig. Zie
[Gerelateerd bestand openen](/docs/code-navigation#go-to-related-file).

## Opmaak

**Document opmaken** (`lsp.formatDocument`: `C-c l f` in het Emacs-sneltoetsenschema,
Shift+Alt+F in de sneltoetsenschema's van VS Code, CUA en Sublime, Ctrl+Alt+L in dat van IntelliJ)
maakt een HTML-bestand op, met of zonder de taalserver.

**Met de server** wordt zijn formatter gebruikt, met de instellingen op de
[HTML-kaart](/docs/html-language-server#settings--lsp--html):

- De inhoud van `<pre>`, `<code>` en `<textarea>` blijft precies zoals geschreven,
  zodat codevoorbeelden en de standaardwaarde van een textarea hun spaties houden. Code in `<script>`
  wordt nooit als HTML herschikt; ze wordt als JavaScript opgemaakt.
- Editora regelt de laatste nieuwe regel zelf, in plaats van de server: het bestand
  eindigt met een nieuwe regel als zijn EditorConfig-`insert_final_newline` dat zegt, anders als
  het `html`-object van het project `format.endWithNewline` instelt, anders als het er
  eerder een had. Zo verschijnt er geen lege regel vóór elke `</style>`, en zegt het opmaken van een
  pagina die al is opgemaakt *Al opgemaakt* zonder een stap om ongedaan te maken achter te laten,
  ook met `insert_final_newline = true`.
- Code in een `<script>` krijgt de JavaScript-spatiëring van VS Code
  (`function f() { return 1 }`), en een `<style>` de CSS-opmaak van VS Code.
- Lange regels worden afgebroken bij de EditorConfig-`max_line_length` van het bestand (nooit, bij
  `off`), anders bij **Regels afbreken bij kolom** (standaard 120).
- De inspringing is die van het bestand zelf: `indent_style` en
  `indent_size` van EditorConfig, anders wat het bestand al gebruikt.

**Selectie opmaken** maakt alleen de geselecteerde regels op. Als de server een time-out
krijgt, stopt of weigert, zegt de statusbalk *Opmaken mislukt: …* met de reden
in plaats van *Al opgemaakt*.

**Zonder de server** (LSP uit, of geen HTML-server actief) zet Editora's eigen
formatter één blokelement per regel en springt het in volgens nesting, in de
inspringeenheid van het bestand.

- Alleen blokelementen krijgen een eigen regel. Al het andere blijft in de
  tekstregel waarin het staat: `<select>`, `<textarea>`, `<svg>`, `<video>`, custom
  elements, en een commentaar binnen een woord (`foo<!-- x -->bar`), zodat opmaken
  geen spaties aan de weergegeven pagina toevoegt.
- De inhoud van `<pre>` en `<textarea>` blijft precies behouden. De code in een
  `<style>`, of in een JavaScript- of JSON-`<script>`, behoudt haar eigen relatieve
  inspringing en verschuift mee met haar begintag, één niveau erbinnen, en een eindtag op
  een eigen regel lijnt uit met de begintag. Als een string in de code over meerdere
  regels loopt, verschuift alleen de eindtag.
- Elk ander script, zoals een `<script type="text/x-template">` met een
  Vue- of Underscore-sjabloon, blijft precies zoals geschreven.
- In een pagina die de control flow van Angular gebruikt, springen de regels van een `@if`-, `@for`-,
  `@switch`-, `@case`- of `@defer`-blok (en na een `} @else {`)
  één niveau in, en lijnt de `}` die het blok beëindigt uit met zijn `@`.
- Je regeleinden rond tekst blijven behouden, en tot één lege regel achter elkaar.

Het zegt *Opgemaakt met de ingebouwde HTML-formatter*. Als een tag, commentaar,
script of `<pre>` open is gelaten, zegt het *Niet opgemaakt: een tag, commentaar, script
of \<pre\> is open gelaten* en verandert het niets.

**Sjabloonpagina's worden niet opgemaakt**, met of zonder de server: een `.html`-pagina
die sjabloonsyntaxis gebruikt (Django, Jinja, Hugo, Handlebars, ERB: `{% %}`,
`<% %>`, `{{#each}}`, `{{ if }}`…) in haar eigen markup, zoals bij de
[markupcontroles](#markup-checks), blijft ongemoeid met *Niet opgemaakt: deze pagina
gebruikt sjabloonsyntaxis*, omdat een formatter haar tags zou breken. In een HTML
Template-bestand (Jinja, Twig, ERB…), dat geen server leest, zegt Document opmaken
*Geen opmaakprogramma beschikbaar voor dit bestand*, met LSP aan of uit. Handlebars-bestanden
(`.hbs`) worden nog steeds opgemaakt met de server.

## Meer over HTML

- [HTML-taalserver](/docs/html-language-server): de HTML-taalserver installeren, de aanvulling, hover en controles die hij toevoegt, de kleurkiezer, zijn instellingen, en wat hij niet doet.
- [Live voorbeeld van HTML](/docs/html-live-preview): open een HTML-pagina in je browser vanaf de lokale server van Editora en laat haar herladen terwijl je typt, voor lokale, versleutelde en externe bestanden.
