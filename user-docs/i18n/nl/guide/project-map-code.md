---
title: "Projectkaart: code lezen"
description: "De structuur van een bestand op de kaart, code lezen in kaarten, definities, aanroepers en tests volgen, hiërarchieën, problemen en de debugger."
source: 0c5e8092f569
---

Onderdeel van de [Projectkaart](/docs/project-map): wat de kaart binnen een bestand toont, en de kaarten die de code ervan lezen en volgen.

## Bestandsstructuur

Een bestand waarvan het toolvenster **Structuur** de taal kan omlijnen (Java, Python,
JavaScript en TypeScript, Go, Kotlin, Markdown-koppen, Typst, `.http`-verzoeken,
Clojure, YAML, Dockerfiles, Makefiles, Maven-poms en meer) heeft een
**Structuur-pictogram**, drie getrapte lijnen, net vóór het oog. Klik erop om een
**structuurkolom** naast het bestand te openen: de declaraties ervan, in de
volgorde waarin ze geschreven zijn, zoals het toolvenster Structuur ze toont.

- Een declaratie die andere bevat, zoals de leden van een klasse of de subsecties
  van een kop, heeft een eigen punthaak en opent een volgende kolom, zoals een map.
- Een bestand met één klasse op het hoogste niveau opent meteen de leden van die klasse.
- Klik nogmaals op het pictogram, of op de **×** van de kolom, om haar te sluiten.

**Klik op een declaratie** om een voorbeeldkaart te openen met **alleen haar regels**:
haar blok, met het doc-commentaar en de annotaties erboven. De regelnummers zijn die
van het bestand zelf, in het amber dat de editor gebruikt voor een beperkt bestand,
en de titel van de kaart noemt de declaratie met haar parametertypen, bijvoorbeeld
*App.java › add(int, int)*, zodat overloads makkelijk uit elkaar te houden zijn. In
de kaart:

- **Openen** opent het bestand beperkt tot het blok van de declaratie.
- **Beperkt openen**, in het rechtermuisknopmenu van de kaart, doet hetzelfde, zoals
  de schakelaar
  [Beperken tot vouwgebied](/docs/editing#the-emacs-editing-model) van het
  toolvenster Structuur dat doet.

Het eigen rechtermuisknopmenu van een declaratierij heeft **Voorbeeld**, **Openen bij
declaratie** en **Beperkt openen**; dan de vragen van de kaart erover (Verwijzingen,
Aanroepers, Aangeroepenen, Implementaties, Supertypes of Subtypes als kaarten tonen,
Ga naar typedefinitie, Ga naar supermethode, **Aanroephiërarchie tonen**,
**Typehiërarchie tonen** en **Symboolgrafiek**, zie [De code volgen](#following-the-code));
**In de editor** ▸; en **Gerelateerde test / onderwerp**, **Declaratiegeschiedenis**
en **Git-geschiedenis tonen**.

**Aantallen gebruiken.** Een rij van een methode, klasse of veld, in de
Structuur-kolommen van de kaart en in die van een kaart, zegt hoe vaak ze wordt
gebruikt (*12 gebruiken*, *geen gebruiken*), zoals de codelens van de editor dat doet.
De aantallen komen van een taalserver die al voor het bestand draait (de kaart
start er nooit een), en ze worden bijgewerkt een moment nadat je stopt met typen.
Zonder server toont een rij geen aantal.

**Overschrijvingsmarkeringen.** Zodra het aantal van een rij bekend is, wordt
dezelfde server gevraagd of de methode of het type iets overschrijft of uitbreidt
(**↑**) en of het elders wordt overschreven, geïmplementeerd of uitgebreid (**↓**),
zoals IntelliJ ze in de marge aangeeft; de pijlen staan vóór het aantal, en de
tooltip van de rij zegt welke het is. Ga naar supermethode en Implementaties als
kaarten tonen in het menu van de rij gaan erheen. Alleen naar methoden, functies en
typen wordt gevraagd, de eerste 40 van een bestand.

De knoppen **‹ ›** van een declaratiekaart, of `Alt+Page Up` / `Alt+Page Down`, tonen
de vorige of volgende declaratie van hetzelfde bestand in dezelfde kaart. **In
Structuur tonen**, in het submenu **Kaart** ▸ van het kaartmenu, selecteert de
declaratie in de kolom Structuur van het bestand, en opent die kolom als ze
gesloten is.

Meerdere declaraties van één bestand kunnen naast elkaar open staan, binnen de
grens van acht kaarten. De kolommen en kaarten volgen je bewerkingen:

- Een kaart volgt haar declaratie als er regels erboven verschuiven of als haar
  signatuur verandert. Een kaart waarvan de declaratie is verwijderd, houdt haar
  laatste regels en zegt dat.
- Een bestand dat in een tabblad open is, wordt gelezen uit de niet-opgeslagen
  tekst, met de symbolen van de taalserver als het toolvenster Structuur die heeft.
- Als er al een taalserver voor de taal van een bestand draait, gebruiken de
  Structuur-kolommen diens outline, zelfs voor bestanden die je niet hebt geopend.
  De kaart start hiervoor nooit een server, en gebruikt haar eigen outline als er
  geen draait.
- Een gesloten bestand wordt opnieuw gelezen als het op schijf verandert.

Structuur-kolommen worden meegenomen als de kaart wordt afgedrukt, en ze worden niet
onthouden als Editora opnieuw start.

Outlines volgen de eigen conventies van de taal, hier en in het toolvenster Structuur:

- **Go**-bestanden worden getoond zoals gopls ze toont: methoden per receiver
  (`(*Kubelet).Run`) onder hun type, struct-velden, interfacemethoden en
  constanten, een getypeerde onder zijn type. Parameterlijsten worden getoond als `(…)`.
- **Java**-velden worden getoond, en een Java- of Kotlin-klasse waarvan de kop
  doorloopt op een regel met `extends` of `implements` bevat nog steeds haar leden.
  Kotlin-annotaties worden niet als typen getoond.
- **Gradle Kotlin-scripts** (`*.gradle.kts`) tonen hun blokken `plugins`,
  `dependencies` en taken.
- De kaart van een **YAML**-sleutel toont haar hele blok of lijst. **Dockerfiles**
  worden per buildfase omlijnd, en een **Makefile**-target die in meerdere takken is
  gedefinieerd, krijgt als label zijn regel en bevat zijn recept. Leden van één
  regel, CSS-regels, en een `.http`-verzoek met zijn headers en body worden ook getoond.

Een structuurkolom leest bestanden tot **4 MB**, zodat zelfs een heel groot
bronbestand al zijn declaraties toont, en een declaratiekaart toont haar eigen
regels zelfs voorbij de weergavelimiet van de kaart van het hele bestand. Een groter
bestand zegt dat alleen het begin ervan is omlijnd.

### De kolom Structuur van een kaart

**Een voorbeeldkaart heeft ook een kolom Structuur.** Als het bestand van de kaart
kan worden omlijnd, heeft haar titelbalk een knop **Structuur**, vóór **Notities**.
Die plakt de declaraties van het bestand naast de kaart als een ingesprongen lijst,
gekleurd zoals de editor ze kleurt.

De kolom hoort bij de kaart: ze werkt ook als de rij van het bestand is
weggefilterd of van de kaart is gescrold, verplaatst, zoomt en sluit samen met de
kaart, en telt niet mee voor de acht kaarten. Ze staat altijd rechts van de kaart,
zodat de declaraties doorlezen vanaf de code; geopend op een kaart dicht bij de
rechterrand, schuift de kaart eerst naar links om ruimte te maken. Ze is maar zo
breed als de rijen die je kunt zien nodig hebben, van 200 tot 360 pixels, zodat een
lange naam in een gesloten rij haar niet breder maakt; een rij openen of sluiten
past haar opnieuw aan.

- **Klik op een declaratie**, of druk er op `Enter`, om haar in een eigen kaart te
  openen, rechts van de kolom, op gelijke hoogte met haar rij en ermee verbonden. Als
  daar geen ruimte is, schuift de bestandskaart naar links om die te maken.
- **Shift-klik** of `Shift+Enter` scrolt in plaats daarvan de bestandskaart naar de
  declaratie en markeert haar regels.
- Een declaratiekaart volgt de kolom Structuur van waaruit je haar het laatst opende.
  Als de kolom Structuur van het bestand op de kaart ook open is, verplaatst een klik
  op dezelfde declaratie daar haar kaart naast die kolom, met haar verbindingslijn
  vanaf die rij; een klik erop in de kolom van de kaart brengt haar terug. Een
  vastgezette kaart blijft waar ze is, en alleen haar verbindingslijn verplaatst.
- Vanaf het toetsenbord opent de toets van het toolvenster Structuur (`Alt+7` in de
  Emacs- en IntelliJ-sneltoetsenschema's, `⌘7` in IntelliJ op macOS) of **Kaart** ▸
  **De structuur van dit voorbeeld tonen** in het menu van de kaart de kolom en zet
  het toetsenbord erin; dezelfde toets gaat terug naar de kaart. De pijltoetsen en
  `C-n`, `C-p`, `C-f` en `C-b` bewegen in de kolom, haar rechtermuisknopmenu is dat
  van een declaratierij, en `Escape` of haar **×** haalt haar weg.

## Code lezen in een kaart

Een codekaart leest als de editor. Ze toont de semantische markering en de
inlay-hints van de taalserver, en zet de koppen van de klasse of methode waarin je
bent gescrold vast, zoals [vastgezet scrollen](/docs/code-navigation#sticky-scroll)
dat doet; elk volgt zijn instelling van de editor.

- **De marge.** Naast elk regelnummer toont een kaart het breakpoint, de bladwijzer
  en de Git-wijzigingsbalk van de regel, en een **▶** op een JUnit-test of een
  Java-methode `main` die hem uitvoert, zoals de marge van de editor dat doet. Elke
  kolom verschijnt alleen als het bestand er iets in te tonen heeft, en een
  declaratiekaart markeert de eigen regels van het bestand.
- **Breakpoints.** Klik in de breakpointkolom om een breakpoint te zetten of te
  verwijderen, of het bestand nu in een tabblad open is of niet; een lopende
  debugsessie hoort het meteen. *Projectkaart: Breakpoint in kaart in-/uitschakelen*
  (`projectMap.cardToggleBreakpoint`) en *Uitvoeren vanuit margeknop van kaart*
  (`projectMap.cardRun`) doen hetzelfde op de regel van de cursor.
- **Problemen.** Terwijl er een taalserver voor het bestand draait, onderstreept een
  kaart de fouten en waarschuwingen ervan zoals de editor dat doet, en telt haar
  statusregel ze; een declaratiekaart toont alleen die van haar declaratie. Laat de
  muis op de tekst rusten om de problemen daar te zien en, op een naam, de
  documentatie ervan.
- **Bewegen.** De toetsen van je sneltoetsenschema verplaatsen de cursor van de kaart,
  nooit die van de editor. Ga naar regel (`nav.goToLine`) opent een kleine balk onder
  de titel van de kaart, genummerd zoals het bestand zijn regels nummert, zodat een
  declaratiekaart de regelnummers van haar bestand houdt; het bijpassende haakje en
  Begin / Einde van defun werken ook.
- **Samenvouwen.** Een kaart vouwt samen zoals de editor, om meer van een bestand te
  tonen: de marge heeft de punthaken van de editor (▾ open, ▸ samengevouwen; klik op een
  ervan om het blok in of uit te vouwen), en de toetsen Samenvouwen in-/uitschakelen,
  Samenvouwen, Uitvouwen, Alles samenvouwen en Alles uitvouwen van je sneltoetsenschema
  werken op de kaart (`view.toggleFold`, `view.fold`, `view.unfold`,
  `view.foldAll`, `view.unfoldAll`). **Lichamen samenvouwen** (het kaartmenu, of Alles
  samenvouwen) vouwt de lichamen samen — de methoden van een klasse, de functies van een
  script — en houdt de declaratie eromheen open, zodat de vorm van de code overblijft;
  **Alles uitvouwen** opent ze weer. Een stop van de debugger in een samengevouwen
  lichaam opent die vouw.
- **Springen.** In een bestandskaart verplaatsen `Alt+Page Up` / `Alt+Page Down` de
  cursor naar de declaratie ervoor of erna. Volgend probleem en Vorig probleem
  (`lsp.nextProblem`, `lsp.previousProblem`) lopen door de problemen van de kaart.
  Als de cursor op een naam staat, worden de andere gebruiken ervan in de kaart
  gemarkeerd.
- **Kopiëren.** De toetsen Kopiëren en Alles selecteren van je sneltoetsenschema (`M-w` en `C-x h` in
  Emacs, Ctrl+C en Ctrl+A (⌘C, ⌘A) in de andere) werken in een kaart. **Kopiëren** in het menu van de kaart
  kopieert de selectie, of de hele tekst (**Alles kopiëren**) als er niets is geselecteerd.

**Het rechtermuisknopmenu van de kaart** heeft, op volgorde:

- Kopiëren, Alles selecteren, **Zoeken in kaart…** en **Ga naar regel…**, dan
  **Lichamen samenvouwen** en **Alles uitvouwen** als de tekst van de kaart kan worden
  samengevouwen (een declaratiekaart zet **Beperkt openen** vooraan);
- de codevragen: **Ga naar definitie** en **Verwijzingen als kaarten tonen**, een
  submenu **Navigeren** ▸ (Ga naar declaratie, Ga naar typedefinitie, Implementaties
  als kaarten tonen, Ga naar supermethode), een submenu **Hiërarchie** ▸
  (Aanroepers, Aangeroepenen, Supertypes en Subtypes als kaarten tonen,
  Aanroephiërarchie tonen, Typehiërarchie tonen en Symboolgrafiek), **Snelle
  documentatie** en **In de editor** ▸;
- **Gerelateerde test / onderwerp**, **Dependencies**, een submenu **Git** ▸
  (Declaratiegeschiedenis, Git-geschiedenis tonen, Annoteren, Permalink kopiëren),
  Bladwijzer toevoegen en Persoonlijke notitie toevoegen;
- een submenu **Kaart** ▸ (de kolom Structuur van de kaart, Vorige en Volgende
  declaratie, In Structuur tonen, Kaart vastzetten, Naar vrije ruimte verplaatsen).

Een rij die de taal van het bestand niet kan beantwoorden, zoals Aanroepers tonen in
een `pom.xml`, is grijs, en de tooltip ervan zegt waarom.

## De code volgen

De codenavigatie van de editor werkt in kaarten van de Projectkaart en antwoordt met
kaarten ernaast, zonder de kaart te verlaten: Ga naar definitie (en Definitie
bekijken), Ga naar declaratie, Ga naar typedefinitie, Ga naar implementatie, Ga naar
supermethode, Gebruiken zoeken, Aanroephiërarchie en Typehiërarchie.

- **Vraag** door de toetsen van je sneltoetsenschema in een kaart te typen
  (`lsp.gotoDefinition`, `lsp.findReferences` en de rest), vanuit het menu van een
  kaart of een declaratierij, of door met `Ctrl` op een naam te klikken (`⌘`+klik op
  macOS). Met een declaratierij geselecteerd vragen dezelfde toetsen naar die declaratie.
- **Antwoorden** zijn kaarten, elk verbonden met de kaart waaruit ze kwamen door een
  verbindingslijn met een label (*definitie*, *implementeert*, *breidt uit*, *roept
  aan*…). Het toetsenbord volgt een definitie naar haar kaart, en [Terug en Vooruit](/docs/project-map#finding-your-way) lopen
  langs de kaarten die je hebt gevolgd.
- **Snelle documentatie** (`lsp.hover`) toont de hover van de taalserver boven een
  kaart. **Als kaart bewaren**, onder de documentatie, houdt haar op de kaart als een
  Documentatiekaart naast de code, zodat ze in beeld blijft terwijl je verder leest;
  **Documentatie als kaart bewaren** in het kaartmenu
  (`projectMap.keepDocumentation`) doet hetzelfde in één stap. Er is één
  Documentatiekaart tegelijk open: de documentatie van een andere naam bewaren vult
  die. Escape of haar × sluit haar.
- **Wie antwoordt.** Een taalserver die al voor de taal draait, antwoordt, zelfs voor
  bestanden zonder editortabblad, en de editor blijft waar hij is. Zonder server
  vindt Ga naar definitie de declaraties van die naam.
- **Eén kaart voor een reeks stappen.** Net als een
  [voorbeeldtabblad](/docs/code-navigation#preview-tabs) van de editor is een kaart die
  is geopend door Ga naar definitie, declaratie, typedefinitie of supermethode een
  voorbeeld, met haar titel cursief. De volgende Ga naar vanuit die kaart opent waar
  ze stond en vervangt haar, zodat een reeks stappen één kaart in beeld houdt. Zet
  een voorbeeld vast, sleep het of verander het formaat om het te houden.
- **In bibliotheken.** In een Java-project opent een definitie, aanroeper of
  supertype in de JDK of een dependency de broncode van die klasse als kaart, zoals
  de bibliotheektabbladen van de editor dat doen. Ze is gemarkeerd, omlijnd en
  doorzoekbaar zoals elke andere kaart, en zegt dat ze bibliotheekbroncode is; haar
  **Openen** opent het bibliotheektabblad van die klasse in de editor.
- **In de editor** ▸, in het menu van een kaart en van een declaratierij, voert Ga
  naar definitie, Gebruiken zoeken, Ga naar implementatie, Typehiërarchie en
  Aanroephiërarchie in plaats daarvan in de editor uit, op die plek, en brengt het
  editorvenster naar voren.
- **Ga naar bestand en Ga naar symbool.** Getypt in het Kaartvenster openen de
  bestandszoeker
  (`file.find` of `nav.gotoFile`; `Ctrl+P` in VS Code, `Ctrl+Shift+N` in IntelliJ, `C-x C-f` in
  Emacs) en Ga naar symbool in werkruimte (`lsp.gotoSymbol`) boven de kaart, en wat
  je kiest, opent daar als kaart, met de naam geselecteerd. De zoeker begint in de map
  van de kaart waarin je bent, Ga naar symbool vraagt het aan de taalserver van die
  kaart, en Terug brengt je naar de kaart waar je vandaan kwam. Zonder taalserver
  start Ga naar symbool in plaats daarvan een zoekopdracht `@name` op de kaart.

### Aanroepers, verwijzingen en aangeroepenen als kaarten

Om te zien waar een declaratie wordt gebruikt, klik je er met de rechtermuisknop op,
of op een naam in een kaart, en kies je **Aanroepers als kaarten tonen**,
**Verwijzingen als kaarten tonen**, **Implementaties als kaarten tonen** of
**Subtypes als kaarten tonen**. **Aangeroepenen als kaarten tonen**
(`projectMap.showCallees`, dat je aan een toets kunt koppelen) opent een kaart voor
elke declaratie die de functie aanroept, uit de aanroephiërarchie van de taalserver,
met het aantal aanroepplekken op de verbindingslijn.

- De gevonden plekken openen als kaarten eromheen, elk ermee verbonden door een
  verbindingslijn die zegt hoe: *roept aan*, *verwijst naar* of *op naam*. Elke kaart
  opent bij de aanroep of het gebruik, met de naam geselecteerd.
- Er openen er maximaal zes (twee minder dan ⋯ → **Maximaal aantal open kaarten**), de code die het dichtst bij de declaratie staat eerst en tests als laatste, en een
  chip **+N meer** op de kaart bevat de rest. Als vastgezette kaarten geen ruimte
  laten, gaan de overgebleven plekken ook onder de chip, en de statusregel zegt dat.
- Het sluiten van de kaart van waaruit je vroeg, sluit de kaarten die ze opende,
  behalve vastgezette, en haar naar een andere declaratie verplaatsen beëindigt haar
  vraag.
- Zonder draaiende server, of als die faalt of niet op tijd antwoordt, zoekt Editora
  in plaats daarvan de naam in de bestanden van het project: die verbindingslijnen
  zijn gestreept en zeggen *op naam*, en de statusregel zegt waarom.

De chip **+N meer** opent naast de kaart een lijst met **elke plek**, gegroepeerd per
bestand, elk met de tekst van zijn regel; de plekken die een kaart hebben, zijn
gemarkeerd. Typ om te filteren op bestand of tekst, en haal het vinkje bij **Tests**
weg om testbestanden en -mappen weg te laten. `Enter` of een dubbelklik opent een plek
als kaart op precies die regel. *Projectkaart: Alle plekken tonen*
(`projectMap.allPlaces`) opent de lijst vanaf het toetsenbord.

### Tests, geschiedenis en mappen

- **Gerelateerde test / onderwerp**, in het menu van een bestandsrij en van een kaart,
  vindt de test van het bestand, of de klasse die een test test, en toont die op de
  kaart; als er meerdere zijn, kies je er een.
- **Git-geschiedenis tonen** in het submenu **Git** ▸ van een kaart toont de log van
  het bestand. Het menu van een map heeft Git ▸ **Git-geschiedenis tonen**, de
  [Git-log](/docs/git#git-log) van die map.
- **Zoeken in map…**, in het menu van een map, doorzoekt de tekst van de map op de
  kaart (zie [De kaart doorzoeken](/docs/project-map#searching-the-map)); in de projectboom
  opent het [Zoeken in bestanden](/docs/navigation#find-in-files) op die map.

## Hiërarchieën en de Symboolgrafiek

**Aanroephiërarchie tonen** en **Typehiërarchie tonen**, in het menu van een kaart of
een declaratierij, of Aanroephiërarchie en Typehiërarchie daar getypt
(`lsp.callHierarchy`, `lsp.typeHierarchy`), openen een **boom** naast de kaart. Die
begint met de aanroepers (of, voor een type, de subtypes ervan); open een rij om haar
eigen aanroepers te zien, één niveau tegelijk, zo diep als je wilt.

- Het werkt met een taalserver en, voor aanroepers, zonder taalserver door namen te
  vergelijken.
- Een functie die zichzelf via andere aanroept, wordt gemarkeerd als *(recursief)* in
  plaats van zich eindeloos te herhalen.
- De knop **⇄** (`projectMap.hierarchyFlip`) draait de boom om: aanroepers ⇄
  aangeroepenen, subtypes ⇄ supertypes.
- `Enter` of een dubbelklik opent de declaratie van die rij als kaart, en Terug
  brengt je terug naar waar je was; `Escape` sluit de boom.

**Symboolgrafiek** (`projectMap.showSymbolGraph`), in het menu van een kaart of een
declaratierij, opent een kaart met de methode of klasse in het midden: wat haar
aanroept links, wat zij aanroept rechts, de typen die ze uitbreidt of implementeert
erboven, en de typen die haar uitbreiden of implementeren eronder. `Enter` op een van
die items verplaatst de grafiek daarheen (**Grafiek ervan tonen**), zodat je door de
code kunt lopen; `Backspace` gaat terug. Druk op het midden, of kies **Als kaart
openen**, om de kaart ervan te openen. Er is één Symboolgrafiek-kaart tegelijk open.

## Problemen op de kaart

Bestanden met fouten of waarschuwingen, en de mappen die ze bevatten, zijn op de kaart
gemarkeerd met een rode of amberkleurige stip en gekleurde namen, zoals het venster
Problemen ze toont; hun tooltip zegt hoeveel. De chip **Problemen** in de filterrij
(`projectMap.filterProblems`) laat ze opvallen. Volgend probleem en Vorig probleem
(`lsp.nextProblem`, `lsp.previousProblem`) getypt op de kaart lopen door de problemen
van het hele project en openen de kaart van elk ervan; getypt in een kaart lopen ze
eerst door de problemen van die kaart.

## Uitleggen met AI

Met een [AI-provider](/docs/ai) ingesteld stuurt **Uitleggen met AI** in het menu van
een codekaart (`projectMap.explainWithAi`) de code die de kaart toont — een heel
bestand, of de regels van één declaratie — en de uitleg stroomt in de
Documentatiekaart ernaast, met de titel *Uitleg*, met de provider en het model aan het
eind. **Map uitleggen met AI** in het menu van een maprij
(`projectMap.explainFolderWithAi`) stuurt de inhoudslijst van de map en de eerste
16 KB van haar tekst-README (een `README.pdf` of een afbeelding wordt weggelaten) en
legt uit waar de map voor is. Geheimen in wat wordt verstuurd, worden eerst verborgen,
zoals [AI-acties](/docs/ai#what-leaves-your-machine) dat doen. Zonder provider zijn
beide rijen grijs en zeggen ze waarom. Een versleuteld bestand wordt nooit verstuurd.

## Testdekking op de kaart

Terwijl [codedekking](/docs/test-runner#code-coverage) aan staat en er een rapport is
gevonden, heeft elk bestand en elke map van de kaart waarover het rapport iets zegt
een dunne streep langs de bovenrand: groen voor het deel van de regels dat de tests
hebben uitgevoerd, rood voor de rest. Een map telt de bestanden eronder op. De tooltip
geeft het percentage en de aantallen regels, zoals de statusbalk dat doet voor het
actieve bestand. De marge van een kaart heeft de dekkingsstreep van de editor naast de
regelnummers, vervaagd zoals de editor hem vervaagt als het bestand na het rapport is
gewijzigd. Op de geselecteerde rij worden het "uitgevoerde" deel van de streep en de
TODO-stip in de tekstkleur van de rij getekend, zodat ze nog zichtbaar zijn op de
accentkleur. De kaart
vindt de bestanden van het rapport in het project zelf (een JaCoCo-rapport noemt ze per
package), laat weg wat `.gitignore` weglaat, en volgt een nieuw rapport.

## TODO's op de kaart

Bestanden met TODO-commentaar, en de mappen die ze bevatten, hebben een kleine stip in
de accentkleur op de bovenhoek van hun pictogram; hun tooltip zegt hoeveel. Het zijn de
vondsten van het [TODO-venster](/docs/todo): de kaart doorzoekt het hele project als ze
wordt getoond, en een moment nadat een bestand eronder is opgeslagen, gemaakt of
verwijderd, leest ze alleen de bestanden van de gewijzigde mappen opnieuw. Het
TODO-venster toont, als het open is, hetzelfde antwoord, en Vernieuwen daarin doorzoekt het hele project opnieuw. De chip **TODO's** in de
filterrij (`projectMap.filterTodos`) laat ze opvallen. Volgende TODO en Vorige TODO
(`todo.next`, `todo.previous`) getypt op de kaart lopen door de TODO's van het hele
project en openen de kaart van elk ervan, en de statusregel toont de regel van de TODO.
Met TODO-markering uit markeert de kaart er geen.

## Spring-beans op de kaart

In een [Spring Boot](/docs/spring-boot)-project hebben bestanden die Spring-beans
declareren een kleine groene stip op de linkeronderhoek van hun pictogram. De tooltip
van een bestand noemt de beans ervan per stereotype, zoals `@Controller OrderController (GET /orders)`.
De tooltip van een map zegt hoeveel beans ze bevat. De chip **Spring** in de filterrij
(`projectMap.filterSpring`) laat ze opvallen. Die verschijnt pas zodra het project
beans heeft.

Met **Dependencies van de selectie tonen** aan tellen de bestanden waaraan een bean is
gekoppeld als gebruikt, en de bestanden waarvan de beans hem injecteren als gebruikers.
Spring koppelt op type, dus de implementatie van een geïnjecteerde interface en een
klasse in hetzelfde package tellen ook mee, zonder import.

De beans komen uit de index van de Spring Boot-server. De kaart vraagt erom als ze
wordt getoond, een moment nadat een bestand eronder is opgeslagen, gemaakt of
verwijderd, en telkens als de server zegt dat zijn index van het project is veranderd:
zodra hij het project heeft gelezen, en na elk Java-bestand dat je opslaat. Ze vraagt
het alleen aan een server die al voor het project draait, dus zolang er nog geen
Java-bestand van het project open is, wordt niets gemarkeerd; de beans verschijnen
zodra er een open is en de server het project heeft gelezen.

## De debugger volgen

Als een debugsessie pauzeert terwijl het Kaartvenster open is, opent de kaart de kaart
van de methode waarin hij stopte, markeert ze de regel met de amberkleurige
uitvoeringsregel en pijl van de editor (rood bij een exceptie), en toont ze de
**Aanroepstack** ernaast.

- Klik daar op een frame, of druk op `Enter`, om het in de debugger te tonen; de kaart
  volgt.
- Met **Aanroepers als kaarten tonen** uit vervangt elke stap de stopkaart waar die
  stond, tenzij je haar hebt vastgezet, verplaatst of van formaat hebt veranderd.
- De kaart pant naar de kaart, maar laat het toetsenbord waar het is.
- De methoden die haar aanriepen, krijgen ook kaarten, tot vier frames van je project:
  elk opent naast de kaart van de methode die het aanriep, met zijn aanroep grijs
  gemarkeerd, met een pijl naar die kaart (gestreept als er bibliotheekcode tussen ligt).
- De kaart van elk frame toont de waarden van zijn lokale variabelen aan het eind van
  zijn regels, zoals de editor dat doet tijdens een pauze.
- Een kaart die een stap achterlaat, blijft als *eerdere stop*: gedimd, met een
  gestreepte rand, haar regel grijs en haar waarden zoals ze toen waren. De laatste
  drie blijven; een oudere sluit, tenzij je haar hebt vastgezet, verplaatst of van
  formaat hebt veranderd.
- Hervatten haalt de live markeringen en waarden weg; eerdere stops blijven. Als de
  sessie eindigt (Stoppen, of het programma sluit af), verdwijnen ook haar eerdere
  stops en de kaarten van de aanroepers.
- Zet de kaarten van de aanroepers uit met ⋯ → **Aanroepers als kaarten tonen**
  (`projectMap.toggleCallerCards`).
- Zet het allemaal uit met ⋯ → **De debugger volgen**
  (`projectMap.toggleFollowDebugger`). Beide keuzes worden per werkruimte onthouden.

Breakpoints die vanuit de marge van een kaart worden gezet, worden beschreven onder
[Code lezen in een kaart](#reading-code-in-a-card).
