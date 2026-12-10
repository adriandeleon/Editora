---
title: Afdrukken en PDF-export
description: "Druk elk bestand, een selectie, een weergegeven voorbeeld, een CSV-tabel, een afbeelding of de Projectkaart af of exporteer het, met een afdrukvoorbeeld en pagina-instellingen."
source: 9285a07a9035
---

Editora drukt af en exporteert naar PDF in twee vormen: de **tekst** van een
bestand, zoals je die in de editor ziet, en het **weergegeven voorbeeld** van een
bestand dat er een heeft (Markdown, een diagram, een databoom, een CSV-tabel).
Afgedrukte pagina's en geëxporteerde PDF's zijn altijd licht, welk thema de
editor ook gebruikt.

![Het afdrukvoorbeeld van een Java-bestand: de eerste pagina met regelnummers en afgebroken regels, paginanavigatie met Pagina 1 van 5, en de knoppen Afdrukken en Sluiten](/screenshots/features/export-pdf-print.png "Het afdrukvoorbeeld, licht welk editorthema er ook actief is.")

## Opdrachten

| Actie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| De tekst van het huidige bestand afdrukken | `editor.print` | (palet) | CUA: Ctrl+P |
| De tekst van het huidige bestand exporteren naar PDF | `editor.exportPdf` | (palet) | — |
| De geselecteerde regels afdrukken | `editor.printSelection` | (palet) | — |
| De geselecteerde regels exporteren naar PDF | `editor.exportSelectionPdf` | (palet) | — |
| Het weergegeven voorbeeld afdrukken | `preview.print` | (palet) | — |
| Het weergegeven voorbeeld exporteren naar PDF | `preview.exportPdf` | (palet) | — |
| Een lopende PDF-export annuleren | `file.cancelPdfExport` | (palet) | — |
| Het laatst geëxporteerde bestand openen | `file.openLastExport` | (palet) | — |

De kolom **Emacs-toets** is het standaardsneltoetsenschema van Emacs; **Andere sneltoetsenschema's** geeft
de toetscombinaties die de sneltoetsenschema's van CUA, Sublime Text, VS Code en IntelliJ IDEA koppelen (— waar
geen enkele dat doet). Op macOS gebruiken die meestal ⌘ voor Ctrl; het
[sneltoetsenoverzicht](/keybindings) toont elk sneltoetsenschema.

**Afdrukken…** voor het huidige bestand staat in het menu **Bestand**, en
**Exporteren naar PDF…** onder **Bestand ▸ Exporteren**, bij de exportformaten
van het voorbeeld (de Eenvoudige UI-modus houdt beide direct in zijn menu
Bestand). Beide staan ook in het rechtermuisknopmenu van een tabblad en in dat
van de editor. Het rechtermuisknopmenu van de editor heeft ook **Selectie afdrukken…**
en **Selectie exporteren naar PDF…**.

In het palet heten de voorbeeldopdrachten *Bestand: Weergegeven voorbeeld afdrukken…* en
*Bestand: Voorbeeld exporteren naar PDF…*. Ze zijn niet beschikbaar wanneer het
actieve bestand geen voorbeeld heeft dat geëxporteerd kan worden, wanneer een
JSON-, YAML-, TOML- of XML-bestand niet te parsen is, en voor `.http`-bestanden.
Het eigen rechtermuisknopmenu van een voorbeeld biedt de export ook aan.

## Wat er wordt afgedrukt

- **Brontekst** wordt in een monospace-lettertype afgedrukt met regelnummers en
  syntaxiskleuring (beide optioneel). Een lange regel wordt afgebroken bij een
  spatie als die er is; de PDF markeert een afgebroken regel met `↪`.
- **Een selectie** drukt de geselecteerde regels af, genummerd zoals in het bestand.
- **Markdown** wordt afgedrukt als opgemaakt document. Zie
  [Markdown-export](/docs/markdown#export-and-print) voor wat erin staat.
- **CSV en TSV** worden afgedrukt als een tabel die tussen rijen wordt gesplitst
  en zijn koprij op elke pagina herhaalt. Zie [CSV & TSV](/docs/csv#print-and-export).
- **Afbeeldingstabbladen** drukken de afbeelding af en exporteren die. Een brede
  afbeelding zet de PDF-pagina liggend, en een heel brede wordt over meerdere
  pagina's verdeeld.
- **Boom-, tijdlijn- en samenvattingsvoorbeelden** (JSON, YAML, TOML, XML, poms
  en de gedecodeerde configuratiebestanden) breken pagina's af tussen rijen. Een
  OpenAPI-bestand geeft zijn documentatieweergave uit wanneer het voorbeeld die
  toont. Een boom stopt bij 4.000 rijen en de statusbalk meldt dat.
- PDF's van **Mermaid, Graphviz, PlantUML en Typst** worden door die tools
  gemaakt, die zelf het paginaformaat kiezen.
- **De Projectkaart** drukt de hele kaart af en exporteert die. Zie
  [De kaart afdrukken en exporteren](/docs/project-map-review#printing-and-exporting-the-map).

Een tabblad zonder tekst, zoals de PDF-viewer of de hexviewer, heeft niets om af
te drukken, en een leeg document meldt "Niets af te drukken".

## Afdrukvoorbeeld

Afdrukken opent eerst het **Afdrukvoorbeeld**, en wat het voorbeeld toont, is
wat er wordt afgedrukt. Het vel wordt op papierformaat getekend met de marges,
en het venster noemt de printer, het papier en de afdrukstand die worden gebruikt.

- **Pagina-instelling…** wijzigt het papier, de afdrukstand en de marges; het
  voorbeeld wordt opnieuw opgemaakt voor de nieuwe pagina. Als de indeling
  verandert in het afdrukdialoogvenster van het systeem, wordt er niets
  afgedrukt totdat je het nieuwe voorbeeld hebt gezien en opnieuw
  **Afdrukken…** hebt gekozen.
- **Zoom**: Pagina passend, Breedte passend of 50–400%, met `Ctrl` + muiswiel en
  `Ctrl +` / `Ctrl −` / `Ctrl 0`.
- **Bladeren**: `Page Up` / `Page Down`, `Left` / `Right` en `Home` / `End`, of
  typ een paginanummer in het paginaveld.
- Een paginabereik dat je in het afdrukdialoogvenster van het systeem kiest, wordt gerespecteerd.
- Terwijl de taak loopt, toont het venster "Pagina n van N afdrukken…" met een
  knop **Annuleren**.

Het voorbeeld blokkeert alleen het venster waar het bij hoort, en het houdt zijn
grootte en zoom vast voor de rest van de sessie. Koppelingen in een afgedrukt
document tonen hun adres, omdat je op papier niet kunt klikken.

Als er geen printer is geïnstalleerd, biedt Afdrukken in plaats daarvan
**Exporteren naar PDF…** aan.

## Exporteren naar PDF

Het dialoogvenster Opslaan opent naast het document (of, voor een bestand zonder
map, in de laatste exportmap). Het voegt de extensie `.pdf` toe als je die
weglaat en vraagt het eerst voordat het een bestaand bestand vervangt. Hetzelfde
geldt voor de exportdialoogvensters voor HTML, Word, OpenDocument, spreadsheets
en CSV.

De statusbalk toont de pagina die wordt geschreven. Een tweede export die je
start terwijl er een loopt, komt in de wachtrij, en de statusbalk zegt hoeveel
er voor staan. *Bestand: PDF-export annuleren* stopt de lopende export en alle
exports die erachter in de wachtrij staan. *Bestand: Laatst geëxporteerde
bestand openen* opent het bestand dat het venster het laatst heeft geëxporteerd:
een PDF of een HTML-pagina in een tabblad, een Word-, OpenDocument- of
spreadsheetbestand in de toepassing waarmee je systeem het opent.

Een geëxporteerde PDF bevat:

- **Klikbare koppelingen**: web- en e-mailadressen, en `#heading`-koppelingen binnen het
  document.
- **Bladwijzers** opgebouwd uit de koppen van het document, voor het
  overzichtspaneel van de lezer.
- **Metadata**: een titel, een maker en een datum.

Een PDF die in een tabblad open is, wordt opnieuw geladen wanneer een export het
bestand ervan vervangt.

## Instellingen

**Instellingen → Editor → Exporteren en afdrukken** bevat de pagina-opties. Afdrukken
haalt het papier, de afdrukstand en de marges uit Pagina-instelling, dus een
aantal ervan geldt alleen voor PDF.

| Instelling | Geldt voor |
| --- | --- |
| **Regelnummers opnemen** | Brontekst, afgedrukt en geëxporteerd |
| **Syntaxiskleuring** | Brontekst, afgedrukt en geëxporteerd |
| **Paginavoet** (documentnaam en "Pagina n van N") | Brontekst, Markdown en CSV-tabellen, afgedrukt en geëxporteerd |
| **PDF-paginaformaat** (Letter of A4) | PDF's die Editora zelf opmaakt: brontekst, Markdown, CSV-tabellen, afbeeldingen en boomvoorbeelden |
| **PDF-oriëntatie** (Staand of Liggend) | PDF's van brontekst, Markdown en CSV-tabellen |
| **PDF-marges** (Normaal, Smal 0,5 inch, Breed 1 inch) | PDF's van brontekst, Markdown en CSV-tabellen |
| **Lettergrootte van code in PDF** (7–12 pt) | PDF's van brontekst |

- Het **PDF-paginaformaat** van een nieuwe installatie volgt het papier van de
  regio: Letter waar dat het gangbare formaat is, elders A4.
- PDF's van afbeeldingen en bomen draaien elke pagina zodat de afbeelding past
  en houden hun eigen marge, dus afdrukstand en marges gelden er niet voor, en
  ze hebben geen voettekst.
- PDF's van Mermaid, Graphviz, PlantUML en Typst krijgen hun formaat van hun
  tools en negeren deze instellingen.

De drie selectievakjes zijn ook opdrachten in het palet (`view.togglePdfLineNumbers`,
`view.togglePdfSyntaxHighlighting`, `view.togglePageFooter`), en
`editor.setPdfPageSize` kiest het paginaformaat.
