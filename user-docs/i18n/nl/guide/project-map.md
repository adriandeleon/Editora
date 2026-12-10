---
title: Projectkaart
description: "Blader door een project als kolommen op een canvas, bekijk bestanden in kaarten, doorzoek de kaart, en vind je weg met het overzicht."
source: 6da82e76ffcf
---

De Projectkaart toont het project op een ruimtelijk canvas, in een **eigen
venster**: één kolom per map, de structuur van een bestand daarachter, en
alleen-lezen codekaarten die de codevragen van de editor naast de kaart
beantwoorden. Het [toolvenster Project](/docs/workspace#projects) blijft de boom
tonen.

## Snel aan de slag

1. Druk op `Alt+Shift+1` (`⇧⌘1` op macOS, `C-c o m` in Emacs) om het Kaartvenster te openen.
2. Klik op een map om de kolom ervan te openen; klik op een bestand om het in de editor te openen.
3. Klik op het **oog** van een bestand, of druk op `Shift+Enter`, voor een alleen-lezen voorbeeldkaart.
4. Typ in **De kaart doorzoeken…** (`Ctrl+F`, `C-s` in Emacs) om elk bestand, `@declaration` of `%text` te vinden.
5. `Alt+Left` / `Alt+Right` gaan terug en vooruit; **?** toont elk gebaar en elke toets.

## Toetsenbord

Het canvas is volledig met het toetsenbord te bedienen.

| Toets | Resultaat |
| --- | --- |
| `Alt+Shift+1` (`⇧⌘1` op macOS, `C-c o m` in Emacs) | Het Kaartvenster openen of sluiten, van overal |
| `Alt+F1` (`C-c o r` in Emacs) | Het actieve bestand op de kaart tonen, van overal |
| Pijltoetsen | Langs de flow bewegen (een map in, de structuur van een bestand of een declaratie in; terug naar de bovenliggende) en tussen items op hetzelfde niveau |
| `Ctrl+N` / `Ctrl+P` | Het volgende of vorige item op hetzelfde niveau selecteren |
| `Page Down` / `Page Up` | Tien rijen verplaatsen, met een stop aan het eind van de kolom |
| `Home` / `End` | De eerste of laatste rij van de kolom selecteren (`Shift+Home`: de eerste rij van de eerste kolom) |
| Een naam typen | Naar de volgende rij in de kolom springen waarvan de naam begint met wat je typte |
| `Enter` of `Space` | Het geselecteerde bestand of de kaart van een declaratie openen, of de geselecteerde map uit- of samenvouwen |
| `Shift+Enter` | De voorbeeldkaart van het geselecteerde bestand of de geselecteerde declaratie openen of sluiten |
| `Backspace` | De bovenliggende selecteren (de projectmap vanuit de eerste kolom) |
| `Alt+Left` / `Alt+Right` | Terug of vooruit gaan door de plekken die je hebt bezocht |
| `Ctrl+F` (`⌘F` op macOS, `C-s` in Emacs) | Het zoekveld van de kaart focussen |
| `F3` / `Shift+F3` | Naar het volgende / vorige zoekresultaat gaan |
| `/` | Het filter van de huidige kolom focussen; `Enter` daar gaat terug naar de kaart op het eerste resultaat |
| `Ctrl+0` (`⌘0` op macOS) | De hele kaart passend maken |
| `F2` | Het geselecteerde bestand of de geselecteerde map hernoemen |
| `Delete` | De selectie verwijderen, zoals in de boom |
| Menutoets of `Shift+F10` | Het contextmenu van de geselecteerde rij openen, met Voorbeeld, Structuur, Persoonlijke notities, Dependencies, Kolom sluiten en Andere vertakkingen sluiten |
| `Alt`+pijltoetsen / `Alt`+`Shift`+pijltoetsen | In een gefocuste kaart: die verplaatsen / van formaat veranderen |
| `Ctrl+F` (`⌘F` op macOS, `C-s` in Emacs) | In een gefocuste kaart: zoeken in de kaart; `Enter` / `Shift+Enter` of `F3` / `Shift+F3` lopen door de resultaten |
| `Alt+Page Up` / `Alt+Page Down` | In een declaratiekaart: de vorige / volgende declaratie van het bestand tonen. In een bestandskaart: de cursor naar de declaratie ervoor / erna verplaatsen |
| `Ctrl+Right` / `Ctrl+Left` (`⌘` op macOS) | Terwijl een route speelt: de volgende / vorige halte |
| Menutoets of `Shift+F10` | In een gefocuste kaart: het menu ervan openen bij de cursor (zie [Code lezen in een kaart](/docs/project-map-code#reading-code-in-a-card)) |
| `Alt+7` (Emacs- en IntelliJ-sneltoetsenschema's; `⌘7` in IntelliJ op macOS) | In een gefocuste kaart: de kolom Structuur ervan openen en erin gaan, of terug naar de kaart |
| `F12` / `Shift+F12` (CUA- en VS Code-sneltoetsenschema's) | In een gefocuste kaart, of op een declaratierij: Ga naar definitie / Gebruik zoeken, beantwoord als kaarten op de kaart |
| `Ctrl+Shift`+pijltoetsen | Het toetsenbord naar de dichtstbijzijnde kaart in die richting verplaatsen, vanuit een kaart of vanuit de geselecteerde rij |
| Toets voor Recente bestanden (`Ctrl+E` in IntelliJ, `Ctrl+R` in VS Code) | Op naam naar een andere geopende kaart wisselen |
| `F7` / `Shift+F7` | De volgende / vorige wijziging in de kaart Wijzigingen |
| `Escape` | In een kaart: eerst de zoekbalk sluiten, dan de kaart. Op de kaart: een spelende route beëindigen, geopende kaarten sluiten (geen vastgezette), dan de zoekopdracht wissen (je plek blijft; `Alt+Left` gaat terug naar daarvoor), en dan terug naar het editorvenster |

Deze toetsen bereiken de kaart in elk sneltoetsenschema zolang die de focus heeft,
inclusief de toetscombinaties die een sneltoetsenschema aan iets anders koppelt, zoals `Ctrl+N` of `Ctrl+0`. `Tab`
gaat alleen tussen bedieningselementen die je kunt zien.

**Elke rij en knop van de kaart is een opdracht.** De opties en items van het
⋯-menu, de filters en **Wissen**, de zoombalk, de pijlen en de lijst van de
zoekresultaten, Verborgen tonen, het slot en sluiten van een kolom, de rijen van
de menu's van een rij, een declaratie en een kaart, de knoppen, de zoekbalk en
de marge van een kaart, en de balken en menu's van de kaarten Wijzigingen,
Geschiedenis, Dependencies, Codemetrieken en Symboolgrafiek hebben elk een
opdracht *Projectkaart:* (`projectMap.toggleFollowDebugger`,
`projectMap.showSymbolGraph`, `projectMap.cardPin`, …).

- Voer ze uit vanuit het opdrachtpalet, of geef ze toetsen onder Instellingen →
  Sneltoetsenschema's; een menurij toont haar toets.
- Elke opdracht werkt op waar het toetsenbord van de kaart is: de geselecteerde
  rij, de kaart, de plek in een kaart.
- Werksets, routes, de plekken van de broodkruimel en de geopende kaarten kies je
  uit een lijst (`projectMap.showWorkingSet`, `projectMap.playTrail`,
  `projectMap.breadcrumb`, `projectMap.switchCard`).
- Waar de rij of knop niets zou doen, zegt de statusregel van de kaart waarom.

## Het Kaartvenster

Klik op **Kaart** naast het zoekveld van het toolvenster Project, druk op
`Alt+Shift+1` (`⇧⌘1` op macOS, `C-c o m` in Emacs), of voer *Project:
Projectkaartvenster openen / sluiten* (`project.toggleMapView`) uit om het te
openen; als het al open is, komt het naar voren. De toets en de opdracht werken
ook als het toolvenster Project gesloten is, en sluiten het Kaartvenster als dat
het venster is dat in gebruik is.

![Het Kaartvenster: kolommen voor de mappen debug, java en src, één kolom met de titel main / java / com / example / shelf voor een keten van mappen met één kind en Shelf.java geselecteerd, de kolom Structuur van het bestand, en een kolom met het record, het veld, de constructor en de methoden van de klasse Shelf](/screenshots/docs/project-map.png "De Projectkaart volgt het geopende bestand: één kolom per map, mappen met één kind samengevoegd tot één kolom, en de structuur van een bestand daarachter.")

- **Een eigen venster.** Het Kaartvenster kan van formaat veranderen en kan naast
  het editorvenster of op een ander scherm staan. Het blijft niet boven het
  editorvenster: een bestand openen vanuit de kaart brengt het editorvenster naar
  voren. Het sluit samen met zijn editorvenster of project.
- **Onthouden.** Of het venster open was, waar, en of het gemaximaliseerd was,
  wordt per werkruimte onthouden, zodat een werkruimte die de kaart als laatste
  open had, die weer opent, ook met het toolvenster Project gesloten.
- **Zonder project** blijft de kaart op de map waarop je haar opende terwijl je
  bestanden opent en van tabblad wisselt; sluit en heropen haar om de map van
  het huidige tabblad in kaart te brengen.
- **Een eigen statusregel.** Alles wat de kaart je te vertellen heeft, verschijnt
  in de statusregel onder de kaart, niet in het editorvenster: een map die ze
  niet kan lezen, de rijlimiet, wat de zoekopdracht vond, en de uitkomst van een
  verplaatsing, een ongedaanmaking of een verwijdering.
- **Help.** De knop **?** toont elk muisgebaar en elke toets, inclusief kaarten,
  notities, het zoeken en hoe je ontdekt waar je bent, in jouw taal.
- **Schermlezers** lezen de rijen op het scherm als een boom, en de geselecteerde
  rij heeft de focus van de lezer. Ze melden de toestanden ervan, de map waarin
  ze staat, haar plaats tussen de zichtbare rijen en, tijdens een zoekopdracht,
  welk resultaat het is ("resultaat 2 van 14").

## Kolommen

De kaart toont het project als kolommen in Miller-stijl: een map selecteren toont
de kinderen ervan in de volgende kolom, en meerdere geopende vertakkingen staan
naast elkaar zonder door elkaar te lopen.

De eerste kolom toont de eigen bestanden en mappen van het project onder de naam
van het project. Klik op die titel (of op de eerste broodkruimel) om de
projectmap te selecteren, en klik er met de rechtermuisknop op voor het menu van
de map.

Een keten van mappen met één kind, zoals `src/main/java/com/acme` in een
Java-project, opent met één klik en wordt getoond als **één kolom** met de titel
`src / main / java / com / acme`; elke map van de keten staat nog steeds in de
broodkruimel.

- **Klik op een bestand** om het in een editortabblad te openen. Als je bestanden
  liever met een klik selecteert en met een dubbelklik of `Enter` opent, zet dan
  **Enkele klik opent bestanden** uit in het ⋯-menu.
- **Klik op een map** om haar te selecteren en haar kolom te tonen; een klik op
  een map die al open is, selecteert haar en brengt haar kolom in beeld. De
  **punthaak** van een map vouwt haar uit of samen, en de **×** van een kolom
  sluit die vertakking (een hele mapketen tegelijk).
- ⋯ → **Alles samenvouwen** ruimt de kaart op tot het pad waarop je bent: het
  sluit elke kolom behalve de eerste en de kolommen die naar de selectie leiden,
  samen met de kaarten die eruit zijn geopend. **Andere vertakkingen sluiten** van
  een rij houdt alleen de weg naar die rij over.
- ⋯ → **Flow** stelt de richting in: van links naar rechts (de standaard), van
  rechts naar links, van boven naar beneden, of van beneden naar boven. De
  richting van de verbindingslijnen en de navigatie met de pijltoetsen veranderen
  mee, en de flow wordt per werkruimte onthouden.
- Sleep een kolomkop om de kolom te verplaatsen en gebruik het slot ervan om
  per ongeluk verplaatsen te voorkomen. Het slot verschijnt alleen terwijl je die
  kolom gebruikt (de aanwijzer staat erboven of het toetsenbord is erin) of als
  hij vergrendeld is.
- Kolommen passen hun breedte aan de langste geladen naam aan, tot een limiet.
  Een langere naam wordt ingekort waar hij van zijn buren verschilt, met behoud
  van de extensie, zodat vergelijkbare namen te onderscheiden blijven; de tooltip
  toont de volledige naam.
- Genegeerde bestanden en mappen, dependencies (`node_modules`), vendored en
  gegenereerde bestanden en mappen worden **gedimd weergegeven**, en hun tooltip
  zegt waarom. ⋯ → **Genegeerde en gegenereerde verbergen** haalt ze van de kaart.
- Klik op het **Structuur-pictogram** van een bestand, net vóór het oog, om een
  kolom te openen met de klassen, methoden of koppen ervan. Zie [Bestandsstructuur](/docs/project-map-code#file-structure).

Verborgen bestanden (met een punt) volgen **Instellingen → Werkruimte →
Verborgen bestanden tonen in de projectboom**, dat standaard aan staat: `.github/`, `.editorconfig`,
`.gitignore` en `.env` zijn projectbestanden. De eigen `.git` van de repository
wordt nooit getoond, of de instelling nu aan of uit staat. Het selectievakje
**Verborgen tonen** van een kolom overschrijft de instelling alleen voor die map.

### Pannen en zoomen

- Sleep ergens om te pannen, ook vanaf een rij, en gebruik het muiswiel om rond
  de aanwijzer te zoomen; `Shift` of `Alt` met het wiel pant in plaats daarvan.
- **Passend** (Fit), **Selectie centreren** (Center selection) en
  **Terugzetten** (Reset) centreren de indeling opnieuw. Zoomen loopt van 15% tot
  225%, zodat Passend zelfs een grote kaart kan tonen.
- Onder 60% worden de kolommen **gelabelde blokken**: elke rij is een balk,
  resultaten hebben de accentkleur, en elke kolom heeft als label de titel,
  hoeveel items ze bevat en hoeveel er overeenkomen.
- Op het overzicht in de hoek kun je klikken of slepen; het blijft op de kaart en
  is verborgen in kleine vensters. Als de zoombalk of het overzicht een rij onder
  de aanwijzer bedekt, vervaagt het en laat het de aanwijzer door naar die rij.

### Filters

Filter globaal op de toestand geopend, niet-opgeslagen, gewijzigd in Git, met
bladwijzer, Persoonlijke notities, **Problemen** of **TODO's**, en op bestandstype.
Resultaten en de mappen die ze bevatten blijven op de voorgrond terwijl al het
andere vervaagt (nog leesbaar), of verdwijnt met **Niet-overeenkomende
verbergen**. De Git-chip omvat de bestanden in een nieuwe, niet-gevolgde map.
**Wissen** zet de filters uit en wist de zoekopdracht. Elke kolom behalve de
eerste heeft ook een fuzzy naamfilter en een selectievakje **Verborgen tonen**.

**Niet-overeenkomende verbergen**, een selectievakje in de filterrij, haalt de
rijen waarop een filter niet past van de kaart in plaats van ze te laten
vervagen, zodat alleen de resultaten en de mappen die ernaartoe leiden
overblijven. Zonder actief filter doet het niets.

- Verborgen rijen worden altijd geteld: een oranje badge **N rijen verborgen**
  verschijnt naast het selectievakje, en de teller in de kop van elke kolom toont
  *getoond/totaal* (bijvoorbeeld `1/5`).
- Een cursieve regel *N verborgen* staat onder de rijen van de kolom, of op haar
  lege rij als er in de kolom niets over is.
- Rijen **+N meer…** en **Lege map** blijven staan, en de geopende kolommen van
  een verborgen map verdwijnen mee.
- Haal het vinkje weg om de vervaagde rijen terug te halen. De keuze wordt per
  werkruimte onthouden.

### Het optiemenu

Het **optiemenu (⋯)** bevat, in drie groepen:

- de opties **Huidige zoom behouden**, **Focus op nieuwe kolom**, **Enkele klik
  opent bestanden**, **Mapketens compact tonen**, **Compacte rijen**,
  **Genegeerde en gegenereerde verbergen**, **Recente wijzigingen tonen**,
  **Dependencies van de selectie tonen**, **De debugger volgen**, **Aanroepers
  als kaarten tonen**, **Kaarten opzij schuiven**, **Alle geopende persoonlijke
  notities verbergen**, **Geopend bestand altijd selecteren**, **Flow ▸** en
  **Maximaal aantal open kaarten ▸**;
- **Actief bestand tonen**, **Projectoverzicht**, **Projectdependencies**,
  **Codemetrieken van project**, **Wijzigingen beoordelen**, **Geopende kaarten**,
  **Kaarten opruimen**, **Kaarten verzamelen**, **Alles samenvouwen**,
  **Werksets ▸** en **Routes ▸**;
- **Afdrukken…**, **PDF…** en **Exporteren ▸**.

Huidige zoom behouden, Focus op nieuwe kolom, Enkele klik opent bestanden,
Mapketens compact tonen, De debugger volgen, Aanroepers als kaarten tonen en
Kaarten opzij schuiven staan standaard aan; elke aan/uit-optie behalve Alle
geopende persoonlijke notities verbergen wordt per werkruimte onthouden.

Met Huidige zoom behouden en Focus op nieuwe kolom behoudt het openen van een map
de huidige schaal en brengt het de nieuwe kolom in beeld, en wordt een nieuwe
kaart in het venster gecentreerd. Als je het behouden van de zoom uitzet, wordt
de inhoud weer passend gemaakt wanneer de kaart groter wordt.

**Compacte rijen** past meer rijen op het scherm; elke kolom toont dan haar
filter, Verborgen tonen en slot alleen als de aanwijzer erboven staat, de kolom
de selectie bevat, of een daarvan is ingesteld.

### Rijmenu's

Klik met de rechtermuisknop op een knooppunt voor **Voorbeeld**, **Structuur
tonen**, **Persoonlijke notities**, **Kolom sluiten** en **Andere vertakkingen
sluiten**, en daarna dezelfde acties voor Nieuw, Maven, hernoemen, verwijderen,
tonen, terminal, Lokale geschiedenis en Git als in de boom.

- Het menu van een bestand voegt **Gerelateerde test / onderwerp** toe, en dat van
  een map **Zoeken in map…** en Git ▸ **Git-geschiedenis tonen** (zie
  [De code volgen](/docs/project-map-code#following-the-code)).
- Een bestand of map heeft ook **Permalink kopiëren**; een map of een bronbestand
  **Dependencies**, een map **Codemetrieken**, en een gewijzigd bestand of een
  gewijzigde map **Wijzigingen tonen** (zie [Dependencies en codemetrieken](/docs/project-map-review#dependencies-and-code-metrics)
  en [Wijzigingen beoordelen](/docs/project-map-review#reviewing-changes)).
- Hernoemen, Nieuwe map, Verwijderen, Verplaatsing ongedaan maken en Tonen
  blijven in het Kaartvenster en stellen daar hun vragen; een map of bestand dat
  vanuit de kaart is gemaakt, wordt erop getoond en geselecteerd. De andere acties
  brengen het editorvenster naar voren.

## Voorbeeldkaarten

Klik op het **oog** van een bestand (of selecteer het en druk op `Shift+Enter`)
voor een verplaatsbare, van formaat te veranderen alleen-lezen voorbeeldkaart met
syntaxiskleuring in het lettertype van de editor; klik nogmaals op het oog, of
druk nogmaals op `Shift+Enter`, om haar te sluiten.

- Het voorbeeld gebruikt de niet-opgeslagen buffertekst als die er is, meldt dat,
  en volgt latere bewerkingen. **Openen** maakt er een normaal editortabblad van.
- Een codekaart opent voorbij de licentiekop van het bestand.
- De badge Persoonlijke notities van een bestand opent de voorbeeldkaart met de
  notities ernaast geplakt (zie [Notities bij kaarten](/docs/project-map-review#notes-on-cards)).
  De badge van een map opent een bewerkbare notitiekaart voor de map.

![Een alleen-lezen voorbeeldkaart voor Shelf.java op de Projectkaart, geopend voorbij de kolom van het bestand en met een verbindingslijn aan de rij gekoppeld, met Java in syntaxiskleuring, en de laatste wijziging van het bestand en de knoppen van de kaart in de kop](/screenshots/docs/project-map-card.png "Een voorbeeldkaart opent in de richting waarin de kaart loopt, voorbij de kolom van het bestand.")

Kaarten zijn voor een snelle blik naast de kaart; **Openen** brengt het bestand
naar de editor om te lezen en te bewerken. Het slot van een kaart zegt het:
*Voorbeeld — alleen-lezen; Open om te bewerken*.

### Waar een kaart opent

Een kaart, code of notitie, opent zoals een nieuwe kolom: voorbij de kolom van
haar rij in de richting waarin de kaart loopt (rechts ervan als de kaart van
links naar rechts loopt, eronder als ze naar beneden loopt, enzovoort), op
gelijke hoogte met haar rij, en voorbij elke kolom of kaart die daar al open is.

- Een tweede kaart die vanuit een rij van dezelfde kolom wordt geopend, sluit aan
  bij de eerste: met dezelfde linkerrand en eronder als de kaart zijwaarts loopt,
  met dezelfde bovenkant en ernaast als ze omhoog of omlaag loopt.
- De kaart pant daarna zodat de nieuwe kaart midden in het venster staat, met haar
  rij nog in zicht. Dit volgt **Focus op nieuwe kolom** in het optiemenu (⋯),
  zoals kolommen dat doen.
- Met Focus op nieuwe kolom uit pant de kaart nooit voor een kaart: een kaart
  opent voorbij haar kolom als er ruimte is in het venster, en anders naast de
  kolom, op gelijke hoogte met haar rij, zonder de mappen te bedekken die naar
  het bestand leiden, de plek waar haar volgende kolom zal openen, de zoombalk
  of het overzicht.
- Een declaratiekaart die vanuit de kolom Structuur van een kaart wordt geopend,
  opent rechts ervan, op gelijke hoogte met haar rij, en een die vanuit de kolom
  Structuur van de kaart zelf wordt geopend, opent voorbij die kolom.
- **Naar vrije ruimte verplaatsen** in het menu van een kaart plaatst haar opnieuw.
- **Kaarten blijven uit elkaars weg.** Als een codekaart opent, of je haar
  sleept, van formaat verandert of met de toetsen verplaatst, schuiven de kaarten
  die ze bedekt opzij, dwars op de flow van de kaart (omlaag of omhoog als die
  dwars loopt, rechts of links als die omlaag of omhoog loopt), en duwen die op
  hun beurt de kaarten opzij die zij dan bedekken. De kaart die je verplaatste,
  blijft waar je haar neerzette. Een kaart die boven de bovenkant van de kaart
  (of voorbij de linkerrand) zou worden geduwd, gaat in plaats daarvan de andere
  kant op, zodat haar titelbalk bereikbaar blijft. Zet dit uit met ⋯ →
  **Kaarten opzij schuiven**; kaarten die worden teruggehaald uit een werkset of
  de vorige sessie duwen nooit.
- ⋯ → **Kaarten opruimen** verplaatst de kaarten die elkaar bedekken totdat geen
  enkele dat nog doet. Elke kaart beweegt dwars op de flow van de kaart (omlaag
  als die dwars loopt, rechts als die omlaag of omhoog loopt), voorbij de kaart die
  ze bedekte, met haar kolom Structuur en notities; kaarten die niets bedekken,
  blijven waar ze zijn.
- ⋯ → **Kaarten verzamelen** zet elke geopende kaart in rijen in het venster, de
  laatst gebruikte eerst, vrij van de zoombalk en het overzicht: een snelle manier
  om terug te komen bij kaarten die door pannen zijn achtergebleven. Rijen die
  niet passen, gaan eronder verder.

### Tussen kaarten bewegen

Voorbeeld- en notitiekaarten staan op de kaart als kolommen: pannen neemt ze mee,
zoomen schaalt ze samen met de kolommen eromheen, en je kunt een kaart voorbij de
rand van het venster slepen en er later naartoe terug pannen.

- Het overzicht markeert elke geopende kaart, en ⋯ → **Geopende kaarten** toont
  ze, de laatst gebruikte eerst; klik op een markering of kies er een om die
  kaart weer in beeld te brengen met het toetsenbord erin.
- **Kaart wisselen…**, het eerste item in dat menu, of de toets voor Recente
  bestanden getypt op de kaart (`Ctrl+E` in het IntelliJ-sneltoetsenschema, `Ctrl+R` in dat van VS Code), toont de geopende kaarten
  op naam, beginnend bij de kaart waarin je hiervoor was: typ om te filteren, `Enter` om
  erheen te gaan.
- `Ctrl+Shift`+pijltoetsen verplaatsen het toetsenbord naar de dichtstbijzijnde
  kaart in die richting, vanuit een kaart of vanuit de geselecteerde rij van de
  kaart; de kaart beweegt alleen als die kaart gedeeltelijk buiten beeld is.
- Met een kaart gefocust verplaatsen `Alt`+pijltoetsen haar en veranderen `Alt`+`Shift`+pijltoetsen
  haar formaat. De formaathoek van een kaart blijft bij elke zoom onder de aanwijzer.
- Kaarten, de zoombalk en het overzicht verbergen elkaar nooit. Elke kaart houdt
  ook een live verbindingslijn met haar bronrij.

### Wat een kaart toont

- Afbeeldingsvoorbeelden ondersteunen de gangbare bitmapformaten.
- De kaart van een binair bestand toont de grootte, het type en de datum met
  **Tonen in bestandsbeheer** in plaats van de bytes.
- Een heel lang bestand wordt voor de eerste regels gekleurd, en de kaart zegt
  hoeveel. Een kaart die bij haar weergavelimiet is afgekapt, zegt hoeveel ze
  toont (*Regels 1–7.515 van 9.135 worden getoond*) en eindigt met een regel,
  *Voorbeeld eindigt hier; Open om de rest te lezen*, die het bestand opent als je
  erop klikt.
- De eigen knoppen **−** en **+** van een tekst- of afbeeldingskaart bepalen de
  grootte van de inhoud bovenop de zoom van de kaart, zodat een kaart leesbaar
  kan blijven als de kaart is uitgezoomd.

Standaard zijn er hoogstens **acht kaarten** tegelijk open, voorbeelden en notities
samen; nog een openen vervangt de minst recent gebruikte die niet is vastgezet.
⋯ → **Maximaal aantal open kaarten ▸** kiest een andere grens (6, 8, 12, 16 of
24), per werkruimte onthouden; **Projectkaart: Meer open kaarten** en **Minder
open kaarten** lopen erdoorheen. Als je de grens verlaagt, worden de minst recent
gebruikte niet-vastgezette kaarten boven de nieuwe grens gesloten. Een vraag die
als kaarten wordt beantwoord (Gebruik zoeken, aanroepers…) opent er twee minder
dan de grens, standaard zes. Elke geopende codekaart is een eigen live editor,
ongeveer 2,3 MB geheugen, dus een hogere grens kost geheugen, geen snelheid. De
kaarten Overzicht, Wijzigingen, Geschiedenis, Dependencies, Codemetrieken,
Symboolgrafiek en Documentatie bestaan elk één keer en tellen niet mee voor de
grens.

- **Zet een kaart vast** vanuit haar titelbalk, of met **Kaart** ▸ **Kaart vastzetten** in haar menu, om
  haar open te houden totdat je haar sluit met haar eigen **×**: ze wordt nooit
  gesloten om ruimte te maken, en het sluiten van haar map, **Alles samenvouwen**,
  **Andere vertakkingen sluiten**,
  `Escape` op de kaart of een route die verdergaat, laten haar allemaal open. Als
  elke kaart is vastgezet, wordt een nieuwe kaart geweigerd, en vraagt de
  statusregel je er een los te maken.
- **Zoeken in een kaart** met `Ctrl+F` (`⌘F` op macOS, `C-s` in Emacs) terwijl de
  kaart het toetsenbord heeft, of met **Zoeken in kaart…** in haar menu. Er opent
  een zoekbalk onder de titelbalk met *k van N*, vorige en volgende, en **Aa**
  voor hoofdlettergevoelig zoeken. Elk resultaat wordt gemarkeerd, het huidige
  sterker. `Enter` en
  `Shift+Enter` (of `F3` en `Shift+F3`) lopen door de resultaten. `Escape`
  sluit de zoekbalk met het resultaat nog geselecteerd; een tweede `Escape` sluit
  de kaart.
- **Wie het het laatst wijzigde.** In een Git-project eindigt de statusregel van
  een kaart met de laatste wijziging van haar bestand, of van de regels van een
  declaratiekaart: *Laatste wijziging: Ada, 3 dagen geleden*. Beweeg erboven voor
  het onderwerp van de commit. **Annoteren**, in het submenu **Git** ▸ van het
  kaartmenu naast **Git-geschiedenis tonen**, opent het bestand met
  [blame-annotaties](/docs/git#blame).

## De kaart doorzoeken

Het Kaartvenster heeft een eigen zoekveld, **De kaart doorzoeken…**, bovenaan (het
zoekveld van het toolvenster Project filtert alleen de boom). `Ctrl+F` (`⌘F` op macOS,
`C-s` in Emacs) in het Kaartvenster springt ernaartoe. De zoekopdracht dekt **het
hele project**, tot 200.000 bestanden en 64 niveaus diep, en antwoordt terwijl je typt.

- Typ een **naam** om bestanden en mappen te vinden. Een gevonden map wordt
  geselecteerd en geopend.
- Typ een deel van een **pad**, zoals `core/v1/types.go` of `cmd/kube-scheduler`,
  om een veelvoorkomende bestandsnaam te verfijnen; meerdere woorden moeten allemaal
  in het pad voorkomen. Eindig de zoekopdracht met `/` om alleen mappen te vinden.
- Begin met **`#`** om alleen bestanden te vinden, of met **`@`** om declaraties
  te vinden (`@NewScheduler`), zoals in [Overal zoeken](/docs/navigation#search-everywhere).
  Een declaratie wordt getoond in de kolom Structuur van haar bestand.
- Begin met **`%`** om **tekst in de bestanden** te vinden (`%needle`) in plaats van
  hun namen. De bestanden die de tekst bevatten, springen eruit op de kaart, en
  elke stap door de gevonden regels opent de kaart van de declaratie die de regel
  bevat, met de tekst geselecteerd. De volgende stap vervangt die kaart, tenzij je
  haar houdt met
  `Ctrl+Enter`, haar verplaatst of vastzet. Zoeken in bestanden (`search.inFiles`) getypt in
  het Kaartvenster start dezelfde zoekopdracht, en **Zoeken in map…** op een map
  van de kaart start haar beperkt tot die map; de statusregel noemt de doorzochte
  map.

Het beste resultaat komt eerst: de exacte naam, dan hele woorden, dan gedeeltelijke
overeenkomsten; een naam in de hoofdletters die je typte; broncode vóór tests,
fixtures, resources en docs; je eigen code vóór vendored code; en een `README.md` op het hoogste niveau vóór
dieper geneste. Een zoekopdracht van één teken filtert alleen wat al op de kaart
staat; typ minstens twee tekens om het hele project te doorzoeken. De zoekopdracht
komt ook overeen met de declaraties in geopende kolommen Structuur.

Terwijl een zoekopdracht zoekt, telt een **resultatenstrook** onder het zoekveld de
resultaten (*3 van 49*), met knoppen voor vorige en volgende en een
vervolgkeuzelijst van elk resultaat en zijn map; mappen en declaraties zijn
gemarkeerd.

| Toets (in het zoekveld) | Resultaat |
| --- | --- |
| `Enter` / `Shift+Enter` | Naar het volgende / vorige resultaat gaan (beide beginnen weer vooraan) |
| `F3` / `Shift+F3` | Hetzelfde, ook op de kaart |
| `Ctrl+Enter` (`⌘Enter` op macOS) | Het huidige resultaat openen: een bestand in de editor, een declaratie in haar kaart |

Limieten houden een brede zoekopdracht leesbaar:

- De zoekopdracht houdt de beste 2.000 resultaten en opent alleen de mappen van de
  **beste 30**, zodat een brede zoekopdracht de kaart niet in een toren van kolommen
  verandert; naar een later resultaat gaan opent de mappen ervan.
- Tijdens een zoekopdracht toont de rij **+N meer** van een kolom **+N niet
  overeenkomend**, zodat er geen resultaat achter verborgen zit.
- De statusregel zegt het als er meer overeenkwamen dan er zijn bewaard en als de
  zoekopdracht niet het hele project bereikte (er worden tot 200.000 bestanden
  getoond, 64 niveaus diep), en de strook toont dan *gedeeltelijk*.
- Als niets overeenkomt, noemt **Geen bestanden komen overeen met** je zoekopdracht.
  Terwijl **Bestanden en mappen uit .gitignore uitsluiten van zoeken** (Instellingen →
  Zoeken) aan staat, worden genegeerde bestanden niet doorzocht, en Geen bestanden
  komen overeen met zegt dat.
- Bij een [SSH-project](/docs/remote) somt de host de bestanden van het project op
  met één opdracht.

**Het wissen van de zoekopdracht houdt je plek vast.** Druk op `Escape`, de **×** van
het veld of **Wissen**: de rij waar de zoekopdracht je naartoe bracht, blijft
geselecteerd, met de mappen die ernaartoe leiden en de mappen die je tijdens het
zoeken opende nog open. **Terug** brengt je naar waar je was voordat je zocht.

## Je weg vinden

**Terug** en **Vooruit** (`Alt+Left` / `Alt+Right`) lopen door de **plekken**
die je hebt bezocht: bestanden die je opende of bekeek, waar een zoekopdracht
landde, keren dat iets werd getoond, sprongen via de broodkruimel en rijen waarop
je klikte, en de kaarten waarlangs je
[de code hebt gevolgd](/docs/project-map-code#following-the-code), in de volgorde
waarin je ze bezocht.

- Een reeks pijltoetsen is één stap, dus Terug gaat naar waar de reeks begon.
- Dezelfde geschiedenis beantwoordt de knoppen, `Alt+Left` / `Alt+Right` op de kaart,
  en Terug en Vooruit van je sneltoetsenschema (`nav.back`, `nav.forward`) getypt waar
  dan ook in het Kaartvenster, ook in een kaart; ze verplaatsen nooit de editor.
- Een kaart komt terug met haar cursor waar je die liet, en een die je intussen
  hebt gesloten, opent weer op die regel.
- Klik met de rechtermuisknop op een van beide knoppen, of voer *Projectkaart:
  Geschiedenis…* (`projectMap.history`) uit, voor de lijst met plekken; de plek
  van een kaart zegt op welke regel die stond.

*Projectkaart: Actief bestand tonen* (`projectMap.revealActiveFile`; `Alt+F1`,
`C-c o r` in Emacs) opent het Kaartvenster, of brengt het naar voren, en selecteert
het bestand dat je bewerkt.

- De knop met het **vizier** na de broodkruimel en ⋯ → **Actief bestand tonen**
  doen hetzelfde, en **op kaart tonen** in
  [Overal zoeken](/docs/navigation#search-everywhere) doet het voor het gemarkeerde
  bestand.
- Om een ander bestand op de kaart te vinden, klik je met de rechtermuisknop op het
  editortabblad ervan, of op het bestand in de projectboom, en kies je **Op kaart
  tonen**.
- Zet **Geopend bestand altijd selecteren** aan in het ⋯-menu om de kaart elk
  bestand te laten volgen dat je opent. Een kaart die zonder selectie wordt
  geopend, begint bij het huidige bestand.

Een getoonde rij wordt, net als een zoekresultaat of een stap Terug, op een derde
van de hoogte getoond met de mappen die ernaartoe leiden (uitgezoomd tot niet
minder dan 70% als dat meer laat zien), en knippert even (niet als de
systeeminstelling voor minder beweging aan staat).

In een kolom **typ je de eerste letters van een naam** om ernaartoe te springen;
een pauze van een seconde begint opnieuw, en dezelfde letter nog eens gaat naar de
volgende rij met die beginletter. `Home` en `End` gaan naar de eerste en laatste
rij van de kolom.

### Projectoverzicht

De eerste keer dat de kaart in een sessie een map toont (niet opnieuw als je het
venster sluit en later in dezelfde sessie weer opent), toont een kaart
**Projectoverzicht** de README, het buildsysteem en de modules, de talen, de
mappen op het hoogste niveau met hun aantal bestanden, waarschijnlijke
ingangspunten, en waar de tests en docs staan. Klik op een van die items om het op
de kaart te zien.

- De kaart opent vóór de eigen kolom van het project, in de richting waarin de
  kaart loopt (links ervan, rechts ervan, erboven of eronder), en de kaart schuift
  net genoeg opzij om ruimte te maken.
- De **−** en **+** ervan maken de tekst kleiner of groter, zoals die van een
  bestandskaart, en het volgende overzicht opent op dezelfde grootte.
- Open het opnieuw via ⋯ → **Projectoverzicht**; het telt niet mee voor de acht
  kaarten.

Modulemappen hebben een kleine pakketbadge, en de tooltip van een map geeft het
pad ten opzichte van het project en hoeveel mappen en bestanden ze bevat.

### Wat de kaart onthoudt

**De kaart onthoudt je verkenning** van een lokaal project over herstarts heen: de
mappen die je opende, de geselecteerde rij, Terug en Vooruit, de zoom en de
panpositie, en de codekaarten die je open had, met hun plek, grootte, kolom
Structuur, cursor en scrollpositie. De antwoorden die vanuit een kaart zijn gevraagd
(referenties, aanroepers, een definitie en de rest) komen terug met hun verbindingen
en hun lijst **+N meer**, zonder de taalserver opnieuw te vragen.

Dit alles wordt kort na elke wijziging opgeslagen, dus het overleeft ook een crash.
Het komt terug de eerste keer dat de kaart die map weer toont; wat intussen is
verwijderd, valt weg. Notitiekaarten worden niet bewaard. Om een weergave te bewaren
waar je bewust naar terug wilt komen, sla je haar op als [werkset](/docs/project-map-review#working-sets).

## Meer over de Projectkaart

- [Projectkaart: code lezen](/docs/project-map-code): de structuur van een bestand op de kaart, code lezen in kaarten, definities, aanroepers en tests volgen, hiërarchieën, problemen en de debugger.
- [Projectkaart: notities, wijzigingen en routes](/docs/project-map-review): notities bij kaarten, recente wijzigingen en eigenaars, wijzigingen beoordelen, dependencies en metrieken, werksets, routes, grote mappen en de kaart exporteren.
