---
title: "Indeling, vensters en focusmodi"
description: "Editorgroepen en twee weergaven van een bestand, de indeling van toolvensters, de Welkomstpagina, de focusmodi Zen en Eenvoudige UI, en het vensterkader en de werkbalk."
source: a4af86f17b1a
---

Onderdeel van [Projecten, vensters en bestanden](/docs/workspace): hoe een venster is ingedeeld en hoeveel je ervan ziet.

## Editorgroepen: twee bestanden tegelijk

Het editorgebied splitst in onafhankelijke **editorgroepen**, elk met eigen tabs
en een eigen selectie, zodat een header naast zijn implementatie kan staan of
een test naast wat hij test.

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| De groep naar rechts splitsen | `view.splitEditorRight` | (palet) |
| De groep naar onderen splitsen | `view.splitEditorDown` | (palet) |
| Het bestand naar de volgende groep verplaatsen | `view.moveToNextGroup` | (palet) |
| De focus naar de volgende groep zetten | `view.focusNextGroup` | (palet) |
| Alle groepen weer tot één samenvoegen | `view.unsplitEditorGroups` | (palet) |

Aan alle vijf kun je in Instellingen → Sneltoetsenschema's een sneltoets koppelen, zoals
aan elke andere opdracht.

- Splitsingen zijn **genest**, dus een paar naast elkaar kan een gestapeld paar
  bevatten en kun je een L-vormige indeling bouwen. **Dezelfde** richting twee
  keer splitsen verbreedt de bestaande rij in plaats van te ketenen, wat je drie
  gelijke kolommen geeft in plaats van één kolom en een steeds kleiner restant.
- **Sleep een tab naar een andere groep** om hem daarheen te verplaatsen, of naar
  de **rand** van een groep om die groep te splitsen en het bestand aan die kant
  neer te zetten; een doorschijnende markering toont waar het terechtkomt.
- Het laatste bestand in een groep sluiten **klapt** de groep **in**, zodat je
  nooit naar een leeg deelvenster kijkt.
- De indeling wordt **met de sessie opgeslagen** en bij de volgende start
  hersteld. Een bestand dat inmiddels is verdwenen, laat geen leeg deelvenster
  achter.

![Twee editorgroepen naast elkaar: Shelf.java links en ShelfTest.java rechts, elk met een eigen tabbalk, cursor en schuifbalk](/screenshots/docs/editor-groups.png "Editorgroep rechts splitsen: een test naast wat hij test, elke groep met eigen tabs.")

### Twee weergaven van één bestand

Los van editorgroepen kun je het *huidige bestand* splitsen in twee weergaven van
dezelfde buffer, handig om het ene deel te lezen terwijl je een ander bewerkt. De
twee kunnen worden gecombineerd.

Beide weergaven delen **één geschiedenis voor ongedaan maken**: een bewerking in
het ene deelvenster kan vanuit het andere ongedaan worden gemaakt, precies één
keer, en ongedaan maken verplaatst de cursor van het deelvenster waarin het werd
gegeven.

| Splitsing | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Naast elkaar | `view.splitVertical` | `C-x 3` | VS Code: Ctrl+\ |
| Gestapeld | `view.splitHorizontal` | `C-x 2` | — |
| Splitsing opheffen | `view.unsplit` | `C-x 1` | — |

Deze opdrachten zijn uitgeschakeld op tabs die geen tekstbuffers zijn: de
Welkomstpagina en de pagina Doctor en de viewers voor afbeeldingen, hex, PDF en
diffs.

## Indeling van toolvensters

Toolvensters staan op drie balken (links, rechts en onder), en je kunt ze
herschikken zonder het toetsenbord los te laten of een voorkeur op te zoeken.

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Het toolvenster maximaliseren / herstellen | `view.maximizeToolWindow` | `C-x f` |
| Het losmaken in een eigen venster | `view.floatToolWindow` | (palet) |
| Een tweede venster aan één kant openen | `view.splitToolWindow` | (palet) |
| Een toolvenster met de focus sluiten | `view.closeFocusedToolWindow` | `C-x 0`, of `M-g` terwijl het toolvenster de focus heeft |

Maximaliseren en losmaken hebben ook elk een knop in de kop van het toolvenster,
en het rechtsklikmenu van de kop bevat alle drie. Elk werkt op het toolvenster
met de focus, of op het enige open venster; met twee open en de focus elders
zegt de opdracht dat in plaats van te gokken.

- **Maximaliseren** vergroot een toolvenster over zijn splitsing en schakelt
  terug. Het geldt alleen voor de sessie en wordt nooit opgeslagen, dus een
  gemaximaliseerd venster kan bij de volgende start niet opnieuw openen over de
  editor heen.
- **Zet een venster ergens anders vast door zijn balkknop** naar een andere balk
  te slepen. Laat je hem op een bestaande knop vallen, dan wordt hij ervoor of
  erna ingevoegd; laat je hem op lege ruimte van de balk vallen, dan komt hij
  achteraan aan die kant. Een venster dat open was, blijft open aan zijn nieuwe
  kant.
- **Twee vensters kunnen een kant delen**, bijvoorbeeld Project boven Structuur.
  Gebruik **Openen in gesplitste weergave** in het rechtsklikmenu van de
  balkknop, of `view.splitToolWindow`, dat alleen de vensters toont die nu bij
  een kant kunnen komen. Links
  en rechts splitsen verticaal; onder splitst **horizontaal**, zodat twee
  consoles naast elkaar allebei leesbaar blijven. Een derde venster verdrijft
  de metgezel, niet het hoofdvenster. Een toolvenster op een andere manier
  openen *vervangt* het venster aan zijn kant.
- **Losmaken** zet een toolvenster in een eigen venster, dat bij de editor hoort.
  Het zweeft boven de editor, wordt samen ermee geminimaliseerd, en sluit samen
  ermee. De afmetingen worden onthouden, en alleen hergebruikt wanneer ze nog
  een scherm overlappen, dus een venster dat is opgeslagen op een inmiddels
  losgekoppelde monitor wordt opnieuw gecentreerd in plaats van ergens geopend
  waar je er niet bij kunt. Een zwevend venster sluiten sluit het toolvenster;
  het opnieuw openen vanaf de balk zet het weer vast.

Elk toolvenster onthoudt **zijn eigen grootte**, in plaats van één getal per kant
te delen, en de hele indeling wordt met de sessie opgeslagen.

De balkknop van een toolvenster voert de opdracht van het venster uit, dus een
knop waarvan de functie uit staat, of het venster TODO voor een bestand zonder
treffers, zegt in de statusbalk waarom in plaats van te openen. Een venster op
het scherm verbergt zich bij een klik op zijn knop, en elke opdracht
Toolvenster (Git-log en die van de build-tools inbegrepen) verbergt zijn venster
wanneer je haar opnieuw uitvoert. De tooltip van een knop volgt de titel van
zijn venster.

**Instellingen → Toolvensters** toont de vensters onder **Links**, **Rechts** en
**Onder**, in de volgorde waarin hun knoppen op elke balk staan. Elke rij heeft
een schakelaar die de balkknop van het venster toont of verbergt, de kant waaraan
het vastzit, en ▲ ▼ om het één plaats te verplaatsen tussen de knoppen die aan
die kant worden getoond; de lijst volgt elke wijziging. De kant van een verborgen
venster kan ook worden ingesteld. Een venster waarvan de functie uit staat
(Project, Commit, Persoonlijke notities, Problemen, Debuggen) heeft een grijze
rij, met de pagina van Instellingen die het aanzet. De rij **Indeling** zegt dat
de indeling per project wordt opgeslagen (of per venster als er geen project
open is), zodat andere projecten de hunne houden, en dat **Standaardwaarden
herstellen** haar niet verandert. De knop **Standaardindeling herstellen** zet
elk venster terug aan zijn eigen kant, getoond of verborgen zoals bij een verse
installatie, in de standaardvolgorde; hij vraagt het eerst, tenzij de indeling
al de standaardindeling is.

![Instellingen op de pagina Toolvensters: een rij Indeling met Standaardindeling herstellen, daarna de vensters onder Links en Rechts, elke rij met een schakelaar, een menu voor de kant en pijlen omhoog en omlaag](/screenshots/docs/settings-tool-windows.png "Instellingen → Toolvensters: toon of verberg de knop van elk venster, kies zijn kant en orden de balken.")

## De Welkomstpagina

Zonder sessie om te herstellen opent Editora een **Welkomstpagina** (een echte
tab). Open haar opnieuw met **Help → Welkomstpagina** (`view.welcome`). Van boven naar beneden heeft ze:

![De tab Welkom met het Editora-logo, een lijst Starten (Nieuw bestand, Bestand openen, Map openen als project, Git-repository klonen, Opdrachtpalet) met sneltoetsen, en de lijsten Recente projecten en Recente bestanden](/screenshots/docs/welcome.png "De Welkomstpagina, met het toolvenster Project ernaast open.")

- **Starten**: Nieuw bestand, Bestand openen, Map openen (als project),
  Git-repository klonen en het Opdrachtpalet, elk met zijn sneltoets wanneer het
  sneltoetsenschema er een koppelt.
- **Recente projecten**, nieuwste eerst. Er een kiezen opent het venster van dat
  project of geeft het de focus. Een project waarvan de map niet meer bestaat,
  wordt weggelaten.
- **Recente bestanden**. Elke rij toont de bestandsnaam, het project waartoe het
  hoort (of de host van een extern bestand) en de map ervan: relatief aan het
  project, of beginnend met `~`. Een lange map wordt vanaf het begin ingekort.
  Klik met de rechtermuisknop op een rij om het pad te kopiëren of de rij uit de
  lijst te verwijderen.
- **Externe sites**: je opgeslagen SFTP-sites; er een kiezen opent het
  verbindingsformulier, ingevuld.
- **Aanpassen**: het huidige sneltoetsenschema en het huidige thema; klik op een van
  beide om het te wijzigen. Met het Emacs-sneltoetsenschema legt het ook de notatie uit
  (`C-` is Ctrl, `M-` is Alt). Bij de eerste start, voordat er iets recents is,
  staat dit blok direct onder Starten.
- **Help**: Documentatie, Wat is er nieuw (de release notes van de versie die je
  gebruikt) en Doctor.

De eerste negen projecten en bestanden zijn genummerd: druk op **1**–**9** om er
een te openen. Wanneer de pagina opent, heeft het eerste item de focus, dus Enter
opent het. Lange lijsten tonen vijf items en een link "N meer tonen".

De laatste tab sluiten brengt de Welkomstpagina niet terug. Het editorgebied
toont in plaats daarvan een korte lijst (Bestand openen, Map openen,
Opdrachtpalet, Welkomstpagina) met hun sneltoetsen.

## Focusmodi

- **Zenmodus** verbergt het kader om zonder afleiding te schrijven, met een
  kleine zwevende "Z" om hem te verlaten. Zet hem aan of uit vanuit het palet
  (`view.toggleZen`), `C-c z`, of start met de vlag `--zen`.
- **Expertmodus** is een lichtere focusmodus dan Zen: hij haalt alleen het
  vensterkader weg (de menubalk, werkbalk, tabbalk, breadcrumb, toolbalken,
  witruimtehulplijnen) maar **houdt de volledige editorweergave**, regelnummers,
  statusbalk, minimap, linialen, inspringlijnen en markering van de huidige
  regel, zodat je je oriëntatie houdt. Zet hem aan of uit vanuit het palet
  (`view.toggleExpert`), `C-c C-e`, Instellingen → Interface → Modi, de
  zwevende knop "E", of de vlag `--expert`. Expert en Zen sluiten elkaar uit, en
  net als Zen geldt hij per venster en verandert hij nooit je opgeslagen
  instellingen. Met de menubalk samengevoegd in de titelbalk verdwijnen alleen de
  menu's; de venstertitel en de knoppen blijven. Opdrachten blijven op hun
  toetsen en in het palet.
- **Eenvoudige UI-modus** brengt de editor terug tot het essentiële: hij
  verbergt de extra werkbalkgroepen, de toolvensterbalk, de breadcrumb, de marge
  en de minimap, en zet de zwaardere functies uit (LSP, debuggen, Git, meerdere
  cursors) voor een rustig oppervlak. Zet hem aan of uit vanuit Instellingen →
  Interface → Modi, de werkbalkknop aan het rechtereinde naast Instellingen (die
  nooit naar het overloopmenu verhuist), het palet
  (`view.toggleSimpleMode`), of de vlag `--simple` (alleen voor de sessie). Hem
  uitzetten herstelt alles.

  Hij **houdt een menubalk**, teruggebracht tot Bestand, Bewerken, Zoeken, Beeld
  en Help: de menu's voor functies die de modus uitzet (code-intelligentie,
  uitvoeren en debuggen, versiebeheer, toolvensters) zijn weggehaald. Het
  ingekorte menu Beeld houdt de schakelaar voor de Eenvoudige UI-modus, zodat je
  de modus kunt verlaten zoals je hem binnenkwam.

  De rechtsklikmenu's worden op dezelfde manier ingekort:

  - **Tab:** Opslaan, Opslaan als, Versleutelen… (Bestand vergrendelen bij een
    versleuteld bestand), Afdrukken, Exporteren naar PDF, Sluiten, Andere
    tabbladen sluiten, Alle tabbladen sluiten, Op kaart tonen (wanneer projecten
    aan staan), Tonen in bestandsbeheer, Pad kopiëren en Hernoemen. Tabblad
    losmaken blijft op een tab die eerder was vastgezet.
  - **Editor:** Commentaar in-/uitschakelen, de spellingsuggesties, Knippen,
    Kopiëren, Plakken, Ongedaan maken, Opnieuw, Alles selecteren, Afdrukken en
    Exporteren naar PDF.
  - **Projectboom:** Nieuw (een bestand of een map), Hernoemen, Verplaatsing
    ongedaan maken, Verwijderen, Op kaart tonen en Tonen in bestandsbeheer.
  - **Voorbeeld** (Markdown, Typst, Markwhen, diagrammen): de kopieeracties, Ga
    naar bronregel, Vergroot weergeven, Exporteren naar PDF en Afdrukken.
    Kopiëren als HTML en de andere exportformaten zijn verborgen.

  Git, Lokale geschiedenis, de vergelijkacties, Terminal hier openen, Tabblad
  vastzetten, bladwijzers en notities, Externe tools en plug-in-items, en de
  submenu's Uitvoeren, Debuggen, taalserver, build, AI, Markdown en Typst worden weggelaten. De Eenvoudige modus uitzetten brengt elk item terug.

## Vensterkader

Elke rij van het kader kan apart worden verborgen onder **Instellingen →
Interface → Vensterkader**: de menubalk, werkbalk, statusbalk, tabbalk,
breadcrumb en toolvensterbalk. (De toolbalk verbergen verbergt de knop van elk
toolvenster, wat de pagina Toolvensters ook zegt; de vensters openen nog steeds
met hun sneltoetsen en via het palet.)

**Menubalk samenvoegen met de titelbalk** gaat nog een stap verder: het venster
wordt getekend zonder titelbalk van het systeem, en de menu's, de venstertitel en
de systeemknoppen delen die ene rij, wat de editor een volledige balk verticale
ruimte teruggeeft. Minimaliseren, maximaliseren, sluiten, slepen om te
verplaatsen, dubbelklikken om te maximaliseren, formaat wijzigen aan de randen
en vastklikken blijven allemaal die van het platform; alleen de positie van de
menu's verandert. Het venster laat zich slepen aan de
titel in het midden van de balk en aan de lege delen ervan.

Het staat **standaard aan** en **geldt na een herstart**, omdat de stijl van een
venster vastligt zodra het is getoond. Zet het uit voor de titelbalk van het
systeem met de menubalk eronder. **Alleen Linux en Windows:** op
macOS staan de menu's in de menubalk van het systeem, dus het vakje is
uitgeschakeld, met een opmerking die zegt waarom. Ook in het palet als `view.toggleExtendedWindow`.

De **breadcrumb** staat direct onder het editorgebied, even breed als de editor.
Hij schrijft je thuismap als één kruimel `~`, die er nog steeds naartoe
navigeert. In een Markdown-bestand loopt hij door met het pad van kopjes bij
de cursor.

In de **statusbalk** zijn inspringing, regeleinden en codering één segment
(`Tab 4 · LF · UTF-8`). Elk deel is een eigen klikdoel, met een eigen tooltip
en opdracht, en het segment verschijnt alleen wanneer er een bestand open is. In
een Python-bestand dat tabs en spaties mengt op een manier die Python weigert,
toont het inspringdeel `Tab 4 · mixed indent` in de waarschuwingskleur (zie
[Bewerken](/docs/editing#python)). De codering
wordt in de waarschuwingskleur getekend wanneer Editora haar moest raden; zie
[Bestandscoderingen](/docs/workspace#file-encodings). Een bestand waarvan de
regels niet allemaal op dezelfde manier eindigen, toont **Gemengd** met het
meest voorkomende regeleinde, bijvoorbeeld `Mixed (LF)`; zie
[Bestanden met gemengde regeleinden](/docs/editorconfig#files-with-mixed-line-endings).

### De werkbalk

**Instellingen → Werkbalk** voegt pictogrammen toe, verwijdert ze en wijzigt hun
volgorde; klik met de rechtermuisknop op de werkbalk en kies *Werkbalk
aanpassen…* om ze direct op de balk te slepen (sleep er een weg om hem te
verwijderen). *Standaardindeling herstellen* zet hem terug.

De balk bestaat uit twee containers op één rij. De **pictogramgroep** is wat je
aanpast, en die klapt in tot de overloopchevron wanneer het venster smal wordt.
Het **staartstuk** is vastgezet aan het rechtereinde en loopt nooit over, zodat
een smal venster de knop die een run start niet kan verbergen. Het bevat de
keuzelijst voor runconfiguraties met de knoppen Uitvoeren, Debuggen en Stoppen,
de projectwisselaar, Map openen, de buildbadges en Instellingen. De keuzelijst
en de knoppen Uitvoeren, Debuggen en Stoppen zijn geen versleepbare items in
Instellingen → Werkbalk.

Een knop waarvan de opdracht niets kan doen (Opslaan als zonder bestand vooraan,
Commit buiten een repository) is grijs, net als zijn menuregel. Elke knop heet
naar zijn opdracht, met zijn toets in de tooltip, en Tab gaat langs de knoppen
van de balk heen.

**Recente bestanden staat in de pictogramgroep**, tussen Opslaan als en Ongedaan
maken, en kan naar elders worden gesleept of worden verwijderd zoals elk ander
pictogram.

De vervolgkeuzelijst ervan is zo breed als de langste bestandsnaam, tot een
grens, met het projectlabel van elk bestand uitgelijnd in één kolom. Beweeg over
een rij voor het volledige pad van het bestand. Het prullenbakpictogram van een
rij vraagt het eerst voordat het dat bestand uit de lijst verwijdert, en de vraag
toont het volledige pad, zodat twee bestanden met dezelfde naam makkelijk uit
elkaar te houden zijn.

Knippen, kopiëren en plakken staan niet in de standaardindeling. Het zijn items
uit de catalogus die je op de balk kunt slepen.
