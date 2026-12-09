---
title: HTML-taalserver
description: "De HTML-taalserver installeren, de aanvulling, hover en controles die hij toevoegt, de kleurkiezer, zijn instellingen, en wat hij niet doet."
source: f42e420f7a7a
---

Onderdeel van [HTML](/docs/html).

De HTML-server is **vscode-html-language-server**, uit het npm-pakket
**vscode-langservers-extracted**: de HTML-, CSS- en JSON-servers die uit
VS Code zijn gehaald. Eén installatie levert alle drie
(ook `vscode-css-language-server` en `vscode-json-language-server`). Het is een
Node.js-programma, dus het heeft **Node.js** nodig.

Als taalservers uit staan, vraagt het eerste HTML-bestand (of CSS-bestand) dat een venster opent
**Code-intelligentie voor HTML inschakelen?**, met **Inschakelen** en **Niet nu**. De
schakelaar is **LSP inschakelen (taalservers)** in Instellingen → LSP. Zie
[Taalservers](/docs/lsp).

De server leest `.html`-, `.htm`- en `.xhtml`-bestanden, Handlebars-bestanden en
HTML-sjablonen (zie [HTML-sjablonen](#html-templates)). Hij draait één keer per werkruimteroot: het project, anders de dichtstbijzijnde
map met een `package.json` of `.git` (een in je thuismap of daarboven
telt niet). Een losse pagina van een statische site zonder beide krijgt als root de
[siteroot](/docs/html-live-preview#what-is-served), dezelfde map die het live voorbeeld serveert. Welke
gevallen een root delen met het voorbeeld, staat onder
[Wat er wordt geserveerd](/docs/html-live-preview#what-is-served). HTML-bestanden houden hun server tot 50.000
regels.

## Installeren

**Installeren** op de banner van een HTML-bestand, **Installeren…** op de HTML-kaart in
Instellingen → LSP, **Installeren…** in Doctor, of **Installeren: Taalserver…**
(`install.languageServer`) laat npm **vscode-langservers-extracted
4.10.0** in Editora's eigen map zetten, `plugins/lsp/web` onder de
[configuratiemap](/docs/configuration), niet `npm install -g`. 4.10.0 is de
versie waarmee Editora is getest, niet de nieuwste van npm. Alleen Node.js en npm zijn
nodig. De banner zegt wat Installeren doet voordat je klikt:

> De taalserver HTML is niet geïnstalleerd. Installeren voegt
> vscode-langservers-extracted 4.10.0 toe met npm (vereist Node.js) in de
> eigen map van Editora; dat ene pakket levert de HTML-, CSS- en JSON-servers.

Als er een Node.js is gekozen op de **Node.js**-kaart onder **Instellingen → Build-tools**
en daarnaast npm staat, gebruikt Installeren die npm, dus het werkt met
niets op je `PATH`; anders gebruikt het de npm op je `PATH`. Als geen van beide
wordt gevonden, zegt de banner dat voordat je klikt: npm *is niet op het PATH gevonden en ook niet
naast de in Instellingen gekozen Node.js*, met het advies om Node.js te installeren
of er een te kiezen in Instellingen.

De installatie koppelt ook de TypeScript-bibliotheken waar de HTML-server naar zoekt, zodat
JavaScript in een pagina de DOM en de standaardbibliotheek krijgt. Een kopie die
los met npm is geïnstalleerd (`npm install -g vscode-langservers-extracted`) kan
ze niet laden: na `document.` wordt niets aangevuld en er is geen parameterhulp.
Als de gebruikte HTML-server zo'n kopie is, zegt de eerste HTML-pagina die een venster opent
dat eenmalig op een banner:

> Deze kopie van de HTML-taalserver (van een eerdere npm-installatie) kan de
> bibliotheken van TypeScript niet laden, dus JavaScript in \<script\> krijgt geen aanvulling voor DOM of
> standaardbibliotheek. Bijwerken installeert de eigen kopie van Editora, die ze wel heeft.

**Bijwerken** daarop installeert de kopie van Editora en verplaatst de draaiende servers ernaar.
De banner wordt niet getoond als de HTML-opdracht je eigen opdracht is.
De HTML-rij van [Doctor](/docs/doctor) waarschuwt ook voor zo'n kopie
en biedt **Bijwerken** aan.

Met de HTML-, CSS- en JSON-opdrachten leeg gelaten in Instellingen → LSP draait Editora
eerst zijn eigen kopie, daarna een op je `PATH`. Een opdracht die je instelt, wint altijd;
een opdracht die alleen de standaardtekst is
(`vscode-html-language-server --stdio`) telt als leeg. De server draait op de
Node.js die is gekozen op de **Node.js**-kaart onder **Instellingen → Build-tools**, anders
`node` op je `PATH`. De `.nvmrc` of `.node-version` van een project verandert
dat niet, dus een oude Node.js die voor het project is vastgezet, kan de server niet breken.

## Wat de server toevoegt

- **Aanvulling** van elementen, attributen en hun waarden, met bij elk item de
  MDN-documentatie naast de lijst als opgemaakte tekst met een werkende link **MDN
  Reference**. CSS in een `<style>` of `style=""` wordt aangevuld als een
  stylesheet, en JavaScript in een `<script>` of `on…=""`-attribuut krijgt de DOM
  en de standaardbibliotheek: aanvulling na `document.`, parameterhulp en
  hovers. Met automatisch sluiten aan biedt de lijst de eindtag niet aan die Editora
  al heeft ingevoegd. **Enter** en **Tab** accepteren het geselecteerde item terwijl de
  documentatie zichtbaar is; links erin open je met een klik. Het documentatiepaneel
  is zo hoog als de tekst, tot een grens, dus een lange beschrijving wordt niet
  afgekapt.
- **Aanvullingen in twee stappen.** Een CSS-eigenschap accepteren opent de lijst met haar
  waarden, en een map accepteren in een `href` of `src` opent de lijst met de
  bestanden erin. De tweede lijst blijft open, alsof je daar om aanvulling
  had gevraagd.
- **Hover**-documentatie voor elementen, attributen en CSS-eigenschappen, die opent
  aan het begin van de tekst.
- **Problemen** in ingebedde scripts en stijlen (elk kan worden uitgeschakeld, zie hieronder),
  aangevuld met Editora's [markupcontroles](/docs/html#markup-checks).
- **Kleurstalen.** Een kleur in een `<style>`, een `style=""`-attribuut of een CSS-bestand
  toont ervoor een klein vierkantje in die kleur. De vierkantjes schuiven mee met de
  tekst als je ervoor typt; een vierkantje waarvan je de kleur vervangt, verdwijnt
  totdat de server opnieuw antwoordt. Een vierkantje opent de
  [kleurkiezer](#colour-picker).
- **Structuur** van elk element, zoals [hierboven](/docs/html#folding-and-structure).
- **Document opmaken** en **Selectie opmaken**, zoals [hierboven](/docs/html#formatting).

## Kleurkiezer

Klik op het staal van een kleur, of voer **LSP: Kleur kiezen…** uit (in het menu **Code**)
met de cursor op of net na de kleur, om haar te wijzigen:

- Kies de kleur met de schuifregelaars **Tint**, **Verzadiging**, **Helderheid** en
  **Dekking**, of typ haar in het hexveld (`#f00`, `#ff000080` …).
- **Schrijven als** somt de manieren op waarop de taalserver die kleur schrijft. De CSS-server
  biedt `rgb()`, hex, `hsl()`, `hwb()`, `lab()`, `lch()`, `oklab()` en
  `oklch()`; de vorm waarin de kleur nu geschreven is, is geselecteerd.
- **Enter** schrijft de geselecteerde vorm over de kleur, als één stap om ongedaan te maken;
  **Escape**, of een klik erbuiten, sluit zonder te schrijven. **Tab** gaat
  tussen het hexveld, de schuifregelaars en de lijst, en **Up** en **Down** in
  het hexveld gaan door de lijst.

Er wordt niets geschreven als het bestand is gewijzigd terwijl de kiezer open was. Een server
die geen vorm voor een kleur aanbiedt, laat je toch een hexkleur in haar eigen
vorm herschrijven (`#f00` blijft drie cijfers als de nieuwe kleur past).

## Instellingen → LSP → HTML

De HTML-kaart in Instellingen → LSP heeft de schakelaar van de server, zijn opdracht en de
regel **Gedetecteerd**, en twee groepen eigen instellingen van de server:

| Instelling | Standaard | Wat het doet |
| --- | --- | --- |
| **Opmaak (HTML-server)** | | |
| Regels afbreken bij kolom | 120 | Document opmaken breekt regels af die langer zijn dan dit; 0 breekt nooit af. De EditorConfig-`max_line_length` van een bestand wint |
| Attributen bij opmaken | Alleen afbreken als de regel te lang is | Hoe de attributen van een element worden ingedeeld: ook *Eén per regel na de eerste*, *Eén per regel, uitgelijnd met de eerste*, *Eén per regel, elk op een nieuwe regel*, *Afbreken als te lang, uitgelijnd met de eerste*, *Laten zoals geschreven* en *Laten zoals geschreven, uitgelijnd met de eerste* |
| Inhoud behouden zoals geschreven in | `pre`, `code`, `textarea` | De elementen waarvan Document opmaken de inhoud precies laat zoals geschreven, gescheiden door komma's. Code in `<script>` wordt altijd als JavaScript opgemaakt, nooit als HTML |
| **Ingebedde code (HTML-server)** | | |
| Ingebedde scripts controleren | Aan | Problemen melden in de `<script>`-elementen van een HTML-bestand |
| Ingebedde stijlen controleren | Aan | Problemen melden in de `<style>`-elementen van een HTML-bestand |

De aanhalingstekens die een attribuut na zijn `=` krijgt, getypt of gekozen uit de aanvulling,
stel je in onder Instellingen → Editor → Bewerken, met **Aanhalingstekens na een getypte of aangevulde
=** naast **HTML-/XML-tags automatisch sluiten** (zie [Aanhalingstekens van attributen](/docs/html#editing-tags)).
Zoeken in Instellingen naar *attribute quotes* vindt het.

Een project kan ze instellen voor iedereen die het opent, met een `html`-object in zijn
`.editora/settings.json` (zie
[Configuratie](/docs/configuration#inside-a-project)). Het gebruikt de namen van de
`html.*`-instellingen van VS Code, zonder het voorvoegsel `html.`:

```json
{
  "html": {
    "format": { "wrapAttributes": "force-aligned", "wrapLineLength": 100 },
    "validate": { "scripts": false }
  }
}
```

De sleutels met punten van VS Code werken ook, binnen het object (`"format.wrapAttributes"`)
of op het hoogste niveau van het bestand met het voorvoegsel, zoals in een
`settings.json` van VS Code:

```json
{
  "html.format.wrapAttributes": "force-aligned",
  "html.validate.scripts": false
}
```

De sleutels zijn een `format`-object (`wrapLineLength`, `wrapAttributes`,
`contentUnformatted`, `unformatted`, `indentInnerHtml`, `preserveNewLines`,
`maxPreserveNewLines`, `indentHandlebars`, `extraLiners`, `templating`,
`unformattedContentDelimiter`, `endWithNewline`, `wrapAttributesIndentSize`,
`indentScripts`), `validate` (`scripts`, `styles`), `suggest` (`html5`),
`hover` (`documentation`, `references`) en `completion`
(`attributeDefaultValue`). `format.endWithNewline` wordt niet naar de server gestuurd:
het is Editora's eigen keuze voor een laatste nieuwe regel als de EditorConfig van het bestand
niets zegt (zie [Opmaak](/docs/html#formatting)). Een sleutel die het project weglaat, behoudt je
eigen instelling.

De `html`-instellingen van het project gelden zodra het venster een pagina opent, de
eerste inbegrepen, dus Document opmaken gebruikt ze vanaf het begin.

Een sleutel die Editora niet gebruikt, of een waarde van het verkeerde type, wordt genegeerd, en de
statusbalk noemt hem eenmalig, zodra het venster een pagina opent, hier voor een
verkeerd gespelde sleutel: *Niet gebruikt uit
.editora/settings.json (html): format.wrapAtributes*. Dat geldt ook voor
`customData` en `dataPaths`, die niet worden ondersteund, en `autoClosingTags`,
dat altijd Editora's eigen schakelaar **HTML-/XML-tags automatisch sluiten** volgt.

Niets in het object voert een programma uit, dus het geldt ook in niet-vertrouwde mappen.
Het geldt
alleen voor de eigen bestanden van het project: een pagina uit een andere map die in hetzelfde
venster wordt geopend, houdt jouw instellingen. De EditorConfig-`max_line_length` en
`insert_final_newline` van een bestand winnen nog steeds.

## HTML-sjablonen

Een HTML-sjabloon (Jinja, Django, Twig, Nunjucks, Liquid, Mustache, ERB, EJS,
EEx en HEEx; zie [HTML](/docs/html)) gaat als HTML naar de server, met de
sjabloontags weggepoetst en elk teken op zijn plaats:

- Een tag die een waarde in de pagina zet (`{{ user.name }}`, `{{{ html }}}`,
  `<%= @title %>`, `<%- raw %>`), wordt een woord van underscores. Binnen
  `<script>` en `<style>` blijft de code eromheen parseerbaar, dus
  `var count = {{ items|length }};` wordt niet als fout gemeld, en
  `class="{{ cls }}"` is nog steeds een attribuutwaarde.
- Een statement of commentaar (`{% for %}`, `{# note #}`, `<% if %>`,
  `<%# note %>`, `{{#each}}`, `{{! note }}`) wordt spaties.

Zo werkt de HTML rond de sjablooncode net als in een pagina:
- aanvulling van elementen en attributen, zelfs binnen een `{% for %}` of een
  `<% if %>`;
- hover;
- de elementparen die **Tag hernoemen** samen bewerkt;
- het overzicht in Structuur;
- links en kleuren;
- de controles van de server op de `<script>` en `<style>` van de pagina.

De sjabloontaal zelf wordt niet begrepen. Er is geen aanvulling van
sjabloonvariabelen of filters, en een element dat in de ene `{% if %}`-tak wordt geopend
en in een andere wordt gesloten, telt als twee aparte elementen.

**Sjablonen worden nooit door de server opgemaakt.** Hij ziet alleen de weggepoetste tekst,
dus opmaken zou de sjablooncode door lege ruimte vervangen. **Document opmaken**
en opmaken bij opslaan laten een sjabloon zoals het is.

## Wat hij niet doet

- **Geen validatie van de opmaak.** De server meldt geen onbekende elementen of
  attributen, verkeerde nesting of kapotte ankers; zijn enige problemen komen uit
  ingebedde `<style>` en `<script>`. Editora's eigen
  [markupcontroles](/docs/html#markup-checks) dekken niet-gesloten elementen, losse eindtags en
  ontbrekende lokale bestanden.
- **Geen Emmet van de server.** Editora vouwt Emmet-afkortingen zelf uit; zie
  [Emmet](/docs/html#emmet).
- **Geen opmaak van HTML-sjablonen.** Zie [HTML-sjablonen](#html-templates).
