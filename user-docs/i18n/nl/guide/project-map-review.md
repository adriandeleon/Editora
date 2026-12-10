---
title: "Projectkaart: notities, wijzigingen en routes"
description: "Notities bij kaarten, recente wijzigingen en eigenaars, wijzigingen beoordelen, dependencies en metrieken, werksets, routes, grote mappen en de kaart exporteren."
source: d54ae3533471
---

Onderdeel van de [Projectkaart](/docs/project-map): wat de kaart over een project heen legt, en de sets, routes en afbeeldingen die je ervan bewaart.

## Notities bij kaarten

Selecteer tekst in een voorbeeldkaart (van een bestand of een declaratie) en er
verschijnt een kleine balk boven de selectie met **Persoonlijke notitie toevoegen**;
de notitieprompt opent boven het Kaartvenster en noemt het bestand en de regels.
Dezelfde sneltoetsen die in een editor een notitie toevoegen of een bladwijzer aan-
of uitzetten (`C-c n` en `C-c m` in het Emacs-sneltoetsenschema) werken in een gefocuste
kaart op het bestand van die kaart.

De knop **Notities** vóór **Openen** telt de notities op wat de kaart toont en plakt
ze ernaast als kleine bewerkbare blaadjes, elk met een verbindingslijn gekoppeld aan
zijn regel, die in het amber van de notitie is gemarkeerd.

- De cursortoetsen van het sneltoetsenschema werken in een blaadje zoals in het
  notitievak van de editor (`C-f`,
  `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f`, `M-b` in het Emacs-sneltoetsenschema), en
  ook in een notitiekaart.
- De **×** van een blaadje haalt die ene notitie van de kaart; ze blijft opgeslagen en
  komt terug de volgende keer dat de kaart haar notities toont.
- Er passen maximaal twee stapels blaadjes naast een kaart; de rest komt samen in één
  blaadje **+K meer notities** dat de notitiekaart van het bestand opent.
- Notities volgen wijzigingen die buiten Editora in het bestand zijn gemaakt; een
  notitie waarvan de tekst niet meer kan worden gevonden, wordt als verweesd gemarkeerd.
- Terwijl **Alle geopende persoonlijke notities verbergen** aan staat, zegt de knop
  Notities dat.

De badge Persoonlijke notities van een bestand op de kaart, en **Persoonlijke
notities** in het menu van zijn rij, openen de kaart van het bestand met de notities
al ernaast. De notities van een map openen in een eigen notitiekaart. In een
notitiekaart heeft elke notitie haar regel als kop; klik op de kop om het bestand
daar te openen.

## Recente wijzigingen en eigenaars

⋯ → **Recente wijzigingen tonen** kleurt elke rij warmer naarmate ze in de laatste
90 dagen vaker is gewijzigd, met een warmtebalk langs de onderkant van de rij. Beweeg
boven een rij om te zien hoeveel commits haar raakten en wie haar het laatst wijzigde.
De optie staat standaard uit.

- Merges worden weggelaten, en een heel lange geschiedenis wordt maar tot een limiet
  gelezen, zodat de kaart snel blijft; een hernoemd of verplaatst bestand houdt zijn
  geschiedenis.
- Een map is nooit warmer dan de map waarin ze staat.
- Een shallow clone telt alleen de geschiedenis die hij bevat, dus een clone van één
  commit toont geen warmte.
- Als er niets te tonen is (een shallow clone, geen Git-geschiedenis, geen commits in
  de periode) of alleen de nieuwste commits zijn gelezen, zegt het aanzetten van de
  optie dat in de statusregel van de kaart.

Als het project een bestand `CODEOWNERS` heeft (in `.github/`, de hoofdmap, `docs/` of
`.gitlab/`, met GitLab-secties en hun standaardeigenaars) of bestanden `OWNERS` in
Kubernetes-stijl, zegt de tooltip van elke rij wie de eigenaar is, en wie haar
beoordeelt als een bestand `OWNERS` reviewers noemt. Een map waarvan het bestand
`OWNERS` alleen reviewers noemt, toont die als reviewers, en haar eigenaars komen uit
de dichtstbijzijnde map erboven die approvers noemt. Teams en aliassen worden getoond
zoals het bestand ze schrijft: alles wordt gelezen uit de eigen bestanden van het
project, zonder netwerk, en een bewerkt eigenaarsbestand wordt opnieuw gelezen.

De kaart [Projectoverzicht](/docs/project-map#project-overview) voegt beide toe: **Meest gewijzigd (90
dagen)** toont de mappen waar het meeste werk gebeurt, waarbij commits aan de eigen
bestanden van elke map worden geteld en gegenereerde, gevendorde en genegeerde mappen
worden weggelaten, en **Eigenaars** toont wie de eigenaar is van het project en van
de mappen op het hoogste niveau. De statusregel van een kaart eindigt met de laatste
wijziging van haar bestand of declaratie; in een shallow clone luidt een wijziging die
ouder is dan de geschiedenis van de clone *vóór de geschiedenis van deze shallow clone*.

**Declaratiegeschiedenis**, in het submenu **Git** ▸ van een declaratiekaart of in het
menu van een Structuur-rij (`projectMap.declarationHistory`), opent ernaast een kaart
die elke commit toont die die methode, klasse of dat veld heeft gewijzigd, de nieuwste
eerst, met hoeveel commits en auteurs er zijn en wie haar heeft toegevoegd.

- Onder de lijst toont **Wijzigingen** wat de gekozen commit erin heeft gewijzigd, en
  **Blame** wie elk van haar regels het laatst heeft gewijzigd.
- `Enter` of een dubbelklik (of **Commit openen**) opent de diff van het bestand in
  die commit in de editor.
- Regels die nog niet zijn gecommit, hebben geen geschiedenis, en de kaart zegt dat.

## Wijzigingen beoordelen

⋯ → **Wijzigingen beoordelen** (`projectMap.reviewChanges`), of **Wijzigingen tonen**
(`projectMap.changes`) op een gewijzigd bestand of een gewijzigde map, opent de kaart
**Wijzigingen**: elk bestand dat ten opzichte van HEAD is gewijzigd onder de map van
de kaart, ook niet-bijgehouden bestanden, met de regels die elk toevoegt en verwijdert,
en daaronder de diff van het gekozen bestand, met de regels genummerd zoals in het oude
en het nieuwe bestand en de woorden die een gewijzigde regel verandert gemarkeerd.

- `F7` / `Shift+F7`, de pijltoetsen, of de toetsen Volgende / Vorige wijziging van je
  sneltoetsenschema (`git.nextChange`, `git.previousChange`) getypt op de kaart lopen door
  de hunks van elk bestand.
- `Enter` op een regel opent daar de kaart van dat bestand, `Ctrl+Enter` (**In editor
  openen**) de editor, en **Vergelijken met HEAD** de
  [diff](/docs/diff-merge#diff-viewer) naast elkaar.
- De kaart volgt de Git-status terwijl je opslaat en commit; **Vernieuwen** vraagt het
  Git opnieuw.

**Een branch beoordelen.** Het menu **Ten opzichte van** van de kaart kiest waarmee de
werkmap wordt vergeleken: *Niet-gecommitte wijzigingen (ten opzichte van HEAD)*,
*Deze branch, sinds hij* de standaardbranch *verliet*, of *Sinds hij een andere branch
verliet*. De laatste twee tonen alles wat je branch wijzigt, gecommit of niet, zoals
een pull request dat doet. De gewijzigde bestanden van de branch krijgen een streep op
de kaart, en de mappen die ze bevatten een gedempte streep, met een tooltip die dat
zegt. **Vergelijken met basis** opent de diff van de editor van een bestand ten
opzichte van de commit waar de branch afsplitste.

## Dependencies en codemetrieken

**Dependencies**, in het menu van een map of bronbestand op de kaart of in het menu
van een codekaart, en ⋯ → **Projectdependencies** openen een kaart die toont wat een
bestand of map van het project gebruikt en wat er gebruik van maakt.

- **Eromheen** tekent het in het midden, wat ervan gebruikmaakt links en waarvan het
  gebruikmaakt rechts, met **Bestanden** één vak per bestand of met **Mappen** één vak per map, en
  wat aan beide kanten staat, gemarkeerd met **⇄**.
- Voor een map toont **Binnenin** hoe de delen ervan elkaar gebruiken, als een matrix
  die zo is geordend dat cycli opvallen.
- Druk op iets (een vak of een cel) om de importregels erachter te tonen, en druk op
  een regel om die te openen; `Enter` verplaatst de kaart naar een bestand of map, en
  `Backspace` gaat terug.

De kaart leest de imports van de bestanden in Java, Kotlin, Groovy, Scala, C#, PHP,
Python, JavaScript, TypeScript, Go, Rust, C, C++, Ruby en Dart, zonder build of
taalserver.

⋯ → **Dependencies van de selectie tonen**
(`projectMap.toggleDependencyOverlay`) kleurt de rijen die het geselecteerde bestand
of de geselecteerde map gebruikt (violet), de rijen die het gebruiken (olijfgroen) en
de rijen aan beide kanten (amber), mappen inbegrepen, zodat een samengevouwen map nog
toont dat er iets in betrokken is. De tooltip zegt aan welke kant een rij staat, en de
statusregel hoeveel bestanden er in elke richting zijn. Het leest dezelfde imports als
de kaart Dependencies en wordt per werkruimte onthouden.

**Codemetrieken**, in het menu van een map op de kaart, of ⋯ → **Codemetrieken van
project**, opent een kaart met de bestanden van de map (**Bestanden**) of de
opgetelde submappen (**Delen**), met hun regels **Code** en **Commentaar**, hun
**Complexiteit** (beslispunten: `if`, lussen, `case`,
`catch`, `&&` en `||`, `?:`) en hun **Wijzigingen**, de commits van de laatste 90
dagen.

- **Hotspot** geeft een score aan code die zowel complex is als vaak wordt gewijzigd,
  100 voor de heetste, en de heetste komen eerst; zonder Git-geschiedenis komen de
  meest complexe eerst.
- Elke kolom kan sorteren. De samenvatting geeft de totalen van de map en haar code
  per taal.
- `Enter` opent de kaart van een bestand of kijkt in een submap, en `Backspace` gaat
  terug.

## Werksets

Een werkset is een weergave van de kaart waarnaar je kunt teruggaan.

- **Sla er een op.** Kies ⋯ → **Werksets** ▸ **Huidige opslaan als…** en geef haar
  een naam. Ze bewaart de geopende mappen, de geselecteerde rij, de zoom en de
  panpositie, en de geopende kaarten met hun kolommen Structuur, vastzettingen, cursor
  en scrollpositie, en de antwoorden die vanuit die kaarten zijn gevraagd (verwijzingen,
  aanroepers en de rest, met hun verbindingslijnen en lijst **+N meer**), die
  terugkomen zonder de taalserver opnieuw te vragen. Opslaan onder een naam die je al
  hebt gebruikt, vervangt die set.
- **Toon haar opnieuw.** Kies de set in hetzelfde menu. Ze komt terug zoals na een
  herstart: de zoekopdracht wordt gewist, een spelende route eindigt, de kaarten die
  je nu open hebt sluiten, en de mappen en kaarten van de set komen terug met de zoom
  en panpositie die je opsloeg. Wat intussen is verwijderd, valt weg.
- **Verwijderen** ▸ verwijdert er een.

### Meerdere werksets tegelijk

- **Aan kaart toevoegen** ▸ *set* (of **Projectkaart: Werkset aan kaart toevoegen**)
  opent de kaarten van een set naast de kaarten die je open hebt, zonder iets te
  sluiten, als een **groep**: haar kaarten staan binnen een zachte omlijning in de
  kleur van de groep, met linksboven een chip met haar naam. Voeg nog een set toe en
  die komt als een eigen groep. Er openen maar zoveel kaarten als **Maximaal aantal
  open kaarten** toestaat; geen van jouw kaarten sluit ervoor, en de statusregel zegt
  hoeveel er zijn weggelaten.
- **Verplaats een groep** door haar chip te slepen, of met `Alt` en de pijltoetsen
  terwijl de chip het toetsenbord heeft.
- **Het menu van de chip** (klik erop, of open het contextmenu): **Groep opslaan**
  slaat de kaarten van de groep op als de werkset met haar naam (als een werkset met
  die naam, in welke hoofdletters ook, al iets anders toont, vraagt het voordat het
  die vervangt), **Groep ordenen** verplaatst haar kaarten
  zodat ze elkaar niet bedekken, **Groep sluiten** sluit ze (vastgezette kaarten
  blijven), **Groep opheffen** houdt de kaarten en haalt de omlijning weg, en
  **Kleur** ▸ kiest een van zes kleuren.
- **Kaarten sluiten zich aan bij hun groep.** Een kaart die je opent vanuit een kaart
  in een groep — Ga naar definitie, aanroepers, verwijzingen — sluit zich aan bij de
  groep van die kaart. Het menu **Kaart** ▸ van een kaart heeft **Naar groep
  verplaatsen…** (een groep op de kaart, of een nieuwe die je een naam geeft) en
  **Uit groep halen**.
- **Kaarten verzamelen** houdt elke groep bij elkaar, in een eigen rij.
- De groepen, hun kleuren en hun kaarten komen terug na een herstart.

Werksets worden per werkruimte bewaard, en het menu toont alleen de sets van de map
die de kaart toont. Ze hebben een lokale map nodig.

## Routes

Een route is een rondleiding door de code. Ze wordt bewaard in de map
`.editora/map-trails/` van het project, zodat het team haar kan committen en iedereen
dezelfde rondleiding krijgt.

- **Maak een route.** Kies ⋯ → **Routes** ▸ **Nieuwe route…** en geef haar een naam.
  Open daarna een kaart op de code die je wilt laten zien en kies **Deze kaart als
  halte toevoegen**, in het menu van de kaart of in ⋯ → **Routes**. Schrijf een
  notitie bij de halte, of laat die leeg. Een halte bewaart het bestand van de kaart en
  de regels ervan: de declaratie van een declaratiekaart, anders de regels die je hebt
  geselecteerd, anders de regels in beeld.
- **Speel haar af.** Kies ⋯ → **Routes** ▸ **Afspelen** en de naam van de route. Een
  balk bovenaan de kaart toont *Halte 3 van 9* en de titel van de halte, met **‹ ›**
  om te stappen, of `Ctrl+Right` / `Ctrl+Left` (`⌘` op macOS) vanaf de kaart, de balk
  of een notitie. De paletopdrachten *Projectkaart: Volgende routehalte*
  (`projectMap.trailNext`), *Vorige routehalte* (`projectMap.trailPrevious`)
  en *Route sluiten* (`projectMap.trailClose`) doen hetzelfde en kunnen aan toetsen
  worden gekoppeld.
- **Elke halte** opent haar kaart op de regels van de halte, met je notitie ernaast
  geplakt; een kaart die je tijdens een halte vastzet, blijft open als de rondleiding
  verdergaat. Als je de kaart van de halte sluit, zegt de titel van de balk *(kaart
  gesloten)* en toont een klik erop de halte opnieuw.
- **Beëindig haar** met de **×** van de balk, of `Escape` op de kaart of in de balk.
  De rondleiding eindigt voordat er een kaart sluit, en laat de laatste kaart open.
- **Bewerk haar.** **Bewerken** in de balk of in ⋯ → **Routes** opent de haltes van de
  route in een kaart boven de kaart. **Omhoog** en **Omlaag** (`Alt+Up` /
  `Alt+Down`), **Verwijderen** (`Delete`), **Hernoemen…** en **Notitie…** wijzigen een
  halte; **Vanaf hier afspelen** (`Enter`, of een dubbelklik) start de rondleiding
  daar, en **Route hernoemen…** hernoemt de route. Elke wijziging wordt meteen
  opgeslagen, tenzij het bestand intussen op schijf is gewijzigd (door een pull,
  bijvoorbeeld): dan toont de editor de route zoals ze nu is en slaat niets op.

### Routebestanden

- Een nieuwe halte gaat naar de route die je het laatst hebt gemaakt, afgespeeld of
  bewerkt; als er nog geen is, vraagt Editora eerst om de naam van een nieuwe route.
- Een routebestand kan met de hand een naam krijgen of worden hernoemd.
- Een halte waarvan het bestand weg is, of waarvan de regels voorbij het eind van het
  bestand liggen, zegt dat in de statusregel.
- Een routebestand dat niet kan worden gelezen, wordt met de reden getoond en met rust
  gelaten, en een routebestand dat door een nieuwere Editora is geschreven, of met meer
  dan 200 haltes of velden die Editora niet kent, speelt af maar kan niet worden bewerkt.
- Routes hebben een lokale map nodig.

## Grote mappen

- **Een lokaal project.** Een kolom toont haar **hele map**, tot 50.000 items, zodat
  je een map met duizenden bestanden van boven tot onder kunt doorscrollen. Hele mappen
  tonen samen maximaal 60.000 rijen; daarna eindigt een map met **+N meer…**.
- **Een [SSH-project](/docs/remote).** Een kolom toont maximaal **300 rijen** van een
  map en eindigt met een rij **+N meer…** die de volgende 300 laadt; na het laden gaat
  de selectie verder bij de eerste nieuwe rij.
- De kop van een kolom toont *getoond/totaal* wanneer een filter of een limiet rijen
  verbergt, en haar eigen filter doorzoekt de hele map, niet alleen de rijen die al
  zijn geladen.

De kaart als geheel toont maximaal **1.200 rijen**; een lange map telt als één
schermvol daarvan, zodat ze de andere kolommen niet verdringt. De kolom die je leest,
houdt haar rijen als er andere kolommen openen.

- Als de limiet is bereikt, zegt de statusregel dat, en een map die niet past, blijft
  open met een rij **Niet geladen** totdat je een kolom sluit; als er geen andere kolom
  is om te sluiten, typ je in het filter van de lange map om de rest te vinden.
- Een lege of onleesbare map opent een kolom die dat zegt (een onleesbare ook in de
  statusregel).
- Een map op een trage of vastgelopen mount toont **Reageert niet** in plaats van de
  kaart op te houden; de kaart wacht er niet opnieuw op.

De kaart leest een map alleen opnieuw als die is gewijzigd. Een bestand openen vanuit
de kaart of tussen de vensters van Editora wisselen leest je mappen niet opnieuw, en
terugkomen uit een ander programma controleert alleen welke zijn gewijzigd. Bij een
SSH-project wordt de inhoud van een map 30 seconden hergebruikt.

Bestanden worden in natuurlijke volgorde gesorteerd (`note-2` vóór `note-10`), hier en
in de projectboom. Een map waarvan alle namen hashes zijn (een fuzz-corpus, een cache,
een objectopslag) wordt in gewone tekenvolgorde gesorteerd, zodat je naar een
hashprefix kunt zoeken.

## Bestandsbeheer

De kaart werkt op **één rij tegelijk**: haar contextmenu, `F2` en `Delete` werken op het
geselecteerde bestand of de geselecteerde map, met de acties Nieuw, Hernoemen,
Verwijderen en verplaatsen van de boom. Hernoemen naar een naam die al bestaat, zegt
dat, en een hernoeming die alleen hoofdletters verandert, werkt op hoofdletterongevoelige
schijven. Meervoudige selectie en slepen om te verplaatsen zitten in de
[projectboom](/docs/workspace#projects), niet in de kaart. Voorbeeld- en notitiekaarten
volgen een bestand dat je binnen Editora hernoemt of verplaatst.

## De kaart afdrukken en exporteren

**Afdrukken…** en **PDF…** in het optiemenu, of *Projectkaart: Afdrukken…*
(`projectMap.print`) en *Projectkaart: Exporteren naar PDF…*
(`projectMap.exportPdf`), geven de **hele kaart** uit, niet alleen het deel op het
scherm, met de huidige flow, filters, geopende vertakkingen en kolomposities. De
kolommen zijn licht, welk thema er ook actief is.

- Geopende voorbeeld-, notitie- en Overzichtskaarten, wat erop is geplakt en hun
  verbindingslijnen worden afgedrukt waar ze op de kaart staan, zoals ze er op het
  scherm uitzien; de pagina's worden groter om een kaart voorbij de kolommen mee te
  nemen.
- Een kaart die breder dan hoog is, komt op een liggende pagina.
- Een kaart die net te groot is voor één pagina, wordt iets verkleind, met labels niet
  kleiner dan 6 pt; een grotere wordt over meerdere pagina's verdeeld, en de statusbalk
  zegt hoeveel. Eén afdruk of PDF maakt maximaal 40 pagina's: een grotere kaart wordt
  verkleind om erin te passen, en de statusbalk zegt dat.
- Een lange map wordt uitgegeven als haar eerste 300 rijen en een rij **+N meer**, niet
  elk bestand.
- De PDF is doorzoekbaar: elke naam erop is tekst, zodat zoeken, selecteren en kopiëren
  in een PDF-viewer erbij kunnen.

Het Afdrukvoorbeeld en het dialoogvenster Opslaan openen boven het Kaartvenster. Zie
[Afdrukken en PDF-export](/docs/print-pdf) voor het voorbeeld en het dialoogvenster
Opslaan.

⋯ → **Exporteren** ▸ slaat de kaart op als afbeelding:

- **PNG…** slaat de hele kaart op, inclusief de delen die uit beeld zijn gescrold, zoals ze eruitziet bij de
  huidige zoom en op twee keer haar grootte, met de kaarten en hun verbindingslijnen maar zonder de zoombalk of
  het overzicht. Een heel grote kaart wordt kleiner opgeslagen, tot 8.192 pixels per zijde.
- **SVG…** slaat de hele kaart op, ingedeeld zoals Afdrukken en PDF haar indelen, met
  elke naam als tekst die je kunt doorzoeken en kopiëren. De geopende kaarten worden
  weggelaten.

Het dialoogvenster Opslaan opent boven het Kaartvenster in de projectmap, en de
statusregel zegt waar het bestand naartoe ging.
