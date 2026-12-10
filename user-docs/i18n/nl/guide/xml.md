---
title: XML & pom.xml
description: "De XML-server lemminx, zijn instellingen, werken zonder hem, en de Maven-bewuste pom.xml-server."
source: e6ec81625364
---

XML-bestanden krijgen code-intelligentie van lemminx, en een Maven-`pom.xml` van lemminx met zijn Maven-extensie.

## Taalserver

XML-bestanden gebruiken **lemminx**, de XML-taalserver van Red Hat. Editora installeert een
vaste release ervan (zie [lemminx installeren](#installing-lemminx)), en een
`pom.xml` in een vertrouwde map krijgt in plaats daarvan de
[Maven-bewuste server](#pomxml-and-the-maven-server). Als
taalservers uit staan (Instellingen → LSP), vraagt het eerste XML-bestand dat een venster opent
of je ze wilt inschakelen, één keer per venster.

Naast `.xml`, `.xsd`, `.xsl` en de andere gebruikelijke extensies openen deze XML-dialecten
als XML, met kleuring, invouwen, commentaar en de taalserver:
DTD's en hun entiteit- en modulebestanden (`.dtd`, `.ent`, `.mod`),
RELAX NG (`.rng`), XSL-FO (`.fo`), XSpec, Schematron (`.sch`), MSBuild- en
NuGet-bestanden (`.csproj`, `.vbproj`, `.fsproj`, `.props`, `.targets`, `.nuspec`),
`.resx`, XAML, XLIFF (`.xlf`, `.xliff`), property lists (`.plist`), XUL, KML,
GPX, JSP-tagbibliotheken (`.tld`), Java Web Start (`.jnlp`), XMI en DITA
(`.dita`, `.ditamap`). Een bestand waarvan de naam geen taal aangeeft en dat begint met
`<?xml` (bijvoorbeeld een `AndroidManifest`) is ook XML; zie
[Als de bestandsnaam niets zegt](/docs/languages#when-the-file-name-says-nothing).

Vijf van die extensies horen ook bij andere formaten, dus een `.mod`-, `.sch`-,
`.props`-, `.targets`- of `.fo`-bestand opent alleen als XML wanneer de tekst begint met
`<` (na eventuele lege regels of byte-ordermarkering). Een Modula-2-module of een KiCad-schema
opent als platte tekst en bereikt de XML-server nooit. Een `<` typen
bovenaan zo'n bestand maakt het weer XML; een taal die je zelf hebt gekozen of een
shebang blijft behouden.

De XML-bestanden van het project delen één server, en elk XML-bestand buiten het
project deelt **nog één per venster**, in welke map of Maven-module het ook
staat, in plaats van één server per map; de statusregel noemt de map van die
server *bestanden buiten het project*. Een XML-bestand houdt de server actief
tot **100.000 regels**, zelfs boven de limiet **Taalserver uitschakelen boven**
(standaard 50.000 regels); vanaf 200.000 regels (of 16 MB) opent elk bestand
in de modus voor grote bestanden, zonder taalserver (zie
[Prestaties](/docs/troubleshooting#performance)).

### Wat de XML-server toevoegt

- **Validatie** tegen de XSD-, DTD- of RELAX NG-grammatica van het bestand. Een bestand dat
  geen grammatica noemt, krijgt geen probleem "No grammar constraints"; zie
  [Bestanden zonder grammatica](#xml-settings).
- **Aanvulling** van de elementen, attributen en opsommingswaarden van het schema.
  Ze komen eerst na `<` en binnen een element; *Insert Comment* en *Insert
  CDATA* staan als laatste.
- **Ga naar definitie** en Ctrl/Cmd-klik op een `schemaLocation`, een DOCTYPE-system-id
  of een `xml-model`-href opent dat schema of die DTD, en op de `href`
  van een `xsl:include` of `xsl:import` (of een XInclude `xi:include`) opent het
  dat bestand, opgelost ten opzichte van de map van het document. Een procent-gecodeerde href
  (`sub%20dir/lib.xsl`), een `file:`-URI en een XInclude in de standaardnamespace
  werken ook, net als `file://localhost/…` en een href met een `?query`. Op een
  `schemaLocation` binnen een XSD (`xs:include`, `xs:import`) opent het het
  ingesloten schema. Wanneer het bestand dat een link noemt ontbreekt (een include, een schemalocatie,
  een DOCTYPE), zegt de statusregel *lib.xsl bestaat niet*. Op een
  element of attribuut dat aan een XSD is gebonden, gaat het naar de declaratie in de XSD.
  Een `pom.xml` op de Maven-server krijgt hetzelfde: F12 op de schemalocatie of
  op een element dat de Maven-extensie niet afhandelt, gaat naar het POM-schema.
- **Documentatie tonen** en **Probleem bij cursor tonen** tonen het hele probleem
  bij de cursor boven eventuele documentatie, inclusief de lijst van lemminx met de
  elementen of waarden die daar zijn toegestaan.
- **Document opmaken** maakt op via de server, met de XML-standaarden van VS Code
  onder de [instellingen hieronder](#xml-settings): tot twee
  lege regels op een rij blijven behouden, een starttag die over meerdere regels is geschreven (de
  `<project>`-kop van een pom, bijvoorbeeld) behoudt zijn regeleinden, met zijn vervolgregels
  twee posities ingesprongen, en commentaar en CDATA blijven zoals geschreven. Reeksen
  spaties en regeleinden binnen de tekst van een element worden samengevoegd, tenzij het
  element onder **Tekst behouden zoals geschreven in** valt of
  `xml:space="preserve"` heeft.
- **Tab** laat de huidige regel opnieuw inspringen zoals de server hem zou opmaken,
  ook met de cursor binnen de starttag van een element. Als de server geen
  antwoord geeft, springt Tab in zoals zonder server.
- **Snelle oplossingen.** Op een bestand zonder grammatica schrijven de oplossingen *Generate … and
  bind* van lemminx (XSD, DTD of RelaxNG) het grammaticabestand naast het document
  en koppelen het document eraan met `xsi:noNamespaceSchemaLocation`, een DOCTYPE
  of `xml-model`. Deze oplossingen worden alleen aangeboden zolang
  [Bestanden zonder grammatica](#xml-settings) iets meldt; **XML: Grammatica
  genereren…** biedt ze aan, ongeacht hoe die is ingesteld. *Bind to existing
  grammar/schema* doet wat **XML: Aan grammatica koppelen…** doet. Een oplossing die niet kan worden
  toegepast, sluit elk tabblad dat ze heeft geopend. Gegenereerde grammatica's en oplossingen springen in
  zoals het bestand, zoals het nu is ingesprongen in plaats van toen het werd geopend.
  *Minify XML* wordt niet aangeboden als oplossing voor een probleem; het staat onder Generate,
  en in Codeacties op een regel zonder probleem.
- **Hernoemen** zegt dat het niet kan hernoemen waar de server weigert, in plaats van
  een dialoogvenster te openen dat niets doet.
- **Codelenzen** op XSD- en DTD-declaraties tellen hun verwijzingen, wanneer
  codelenzen aan staan. Ze worden opnieuw opgevraagd wanneer de server zegt dat ze zijn veranderd,
  bijvoorbeeld nadat je de XML-catalogi hebt gewijzigd.

Er horen vier paletopdrachten bij:

| Opdracht | Wat het doet |
| --- | --- |
| **XML: Bestand opnieuw valideren** | Valideert het bestand opnieuw, nadat het schema of de DTD op schijf is veranderd. Werkt ook op een `pom.xml` op de Maven-server. |
| **XML: Alle geopende bestanden opnieuw valideren** | Vergeet de gecachete grammatica's en valideert elk geopend XML-bestand opnieuw. |
| **XML: Aan grammatica koppelen…** | Kiest een XSD-, DTD- of RELAX NG-bestand en koppelt het document er dan aan met een schemalocatie (`xsi:noNamespaceSchemaLocation` of `xsi:schemaLocation`), een DOCTYPE of een `<?xml-model?>`-instructie. Alleen lokale bestanden. Een Schematron-`xml-model` bevat regels, geen grammatica, dus het telt niet als koppeling. |
| **XML: Grammatica genereren…** | Vraagt de server om een grammatica die uit het bestand is gemaakt (een XSD, een DTD of RELAX NG, gekoppeld via een schemalocatie, een DOCTYPE of `xml-model`), laat je er een kiezen, schrijft die dan naast het bestand en koppelt het bestand eraan. Alleen lokale bestanden met een rootelement. Een XSD kan in elke map worden gegenereerd, vertrouwd of niet: Editora levert het W3C-schema mee dat lemminx daarvoor nodig heeft. Een bestand dat al een DOCTYPE heeft, krijgt geen tweede aangeboden. |

Beide koppelopdrachten laten een bestand dat al gekoppeld is met rust: de statusregel
zegt waaraan het is gekoppeld en waarmee (een externe DOCTYPE, een
`xml-model` of een schemalocatie op de root), dus verwijder die koppeling eerst.
Een DOCTYPE die alleen een interne subset bevat, is geen koppeling; een DTD wordt dan
gekoppeld met `xml-model` in plaats van een tweede DOCTYPE. Voor een document waarvan het rootelement
in een namespace staat, worden de twee XSD-keuzes weggelaten: het schema dat lemminx
genereert, heeft geen namespace en zou het document meteen afkeuren.

Een schema-, DTD- of RELAX NG-bestand dat buiten Editora is gewijzigd (elders bewerkt,
opnieuw gegenereerd door een build, of gewijzigd door een pull of checkout) valideert de geopende
XML-bestanden die het gebruiken opnieuw, ook wanneer de map ervan in de Project-boom is ingeklapt,
wanneer het schema zelf in een achtergrondtabblad open is, en nadat je het opnieuw laadt.

![config.xml met een verkeerd getypte eindtag op regel 11 en het venster Problemen met de fout van de XML-server: The element type author must be terminated by the matching end-tag </author> (ETagRequired); de statusbalk toont LSP: lemminx](/screenshots/docs/xml-problems.png "Een well-formedness-fout van lemminx, in de editor en in Problemen.")

### XML-instellingen

De kaart **XML** in **Instellingen → LSP** bevat de instellingen van de server, onder
drie koppen: **Validatie**, **Opmaak (XML-server)** en **Structuur**.
Een zoekopdracht in de instellingen die een rij vindt, toont ook de kop ervan. Editora stuurt ze
wanneer de server start (de Maven-server voor `pom.xml` krijgt ze ook), en een
wijziging bereikt de draaiende server zonder herstart.

| Instelling | Keuzes | Standaard |
| --- | --- | --- |
| **Schema’s downloaden** | Nooit · Alleen in vertrouwde mappen · Altijd | Alleen in vertrouwde mappen |
| **Bestanden zonder grammatica** | Niets · Hint · Waarschuwing | Niets |
| **XML-catalogi** | OASIS-catalogusbestanden, gescheiden door puntkomma's | geen |
| **Schema-koppelingen** | `pattern=schema`-items, gescheiden door puntkomma's | geen |
| **Lange tekst afbreken bij opmaken** | aan · uit | uit |
| **Tekst behouden zoals geschreven in** | elementnamen, gescheiden door puntkomma's | `xsl:text`, `xsl:comment`, `xsl:processing-instruction`, `literallayout`, `programlisting`, `screen`, `synopsis`, `pre`, `xd:pre` |
| **Attributen bij opmaken** | Laten zoals geschreven · Eén per regel · Eén per regel, uitgelijnd met de eerste | Laten zoals geschreven |
| **Lege elementen bij opmaken** | Laten zoals geschreven · Samenvouwen tot `<a/>` · Uitvouwen tot `<a></a>` | Laten zoals geschreven |
| **Spatie vóór />** | aan (`<a />`) · uit (`<a/>`) | aan |
| **Limiet voor structuurelementen** | een getal | 5.000 |

- **Schema’s downloaden** bepaalt of lemminx de XSD's, DTD's en
  RELAX NG-grammatica's die een bestand noemt (`xsi:schemaLocation`, DOCTYPE, `xml-model`)
  van internet mag ophalen, gewone http inbegrepen. Met *Alleen in vertrouwde mappen* krijgt een
  bestand in een [vertrouwde map](/docs/trusted-folders) zijn
  schema's, en een map vertrouwen zet downloads voor die map aan. Bestanden buiten het
  geopende project staan nooit in een vertrouwde map. Wanneer een schema niet is gedownload
  omdat de map van het bestand niet wordt vertrouwd, zegt het bestand dat met een
  knop **Map vertrouwen**, en de statusregel noemt **Werkruimte: Deze map
  vertrouwen** en deze instelling. Vertrouwen zet de download aan zonder herstart.
  De statusregel noemt alleen wat zou helpen: de instelling wanneer die op *Nooit* staat,
  en de map als project openen voor een bestand daarbuiten.
  Externe entiteiten worden nooit opgelost.
- **Bestanden zonder grammatica**: een hint wordt in het venster Problemen getoond, net
  als een waarschuwing.
- **XML-catalogi** wijzen schema- en DTD-adressen toe aan lokale kopieën, zodat ze werken
  zonder downloads. Een relatief pad wordt gezocht in de hoofdmap van elk project.
- **Schema-koppelingen** koppelen bestanden op naam aan een grammatica, bijvoorbeeld
  `*.myconf.xml=schemas/myconf.xsd`. Een patroon zonder map komt overeen met de
  bestandsnaam in elke map, en een relatief schemapad ligt onder de hoofdmap van het
  project. Een relatief pad geldt dus alleen voor bestanden in het geopende project;
  bestanden daarbuiten krijgen de koppelingen waarvan het schema een absoluut pad of een
  URL is. Hetzelfde geldt voor een relatief cataloguspad.
- **Lange tekst afbreken** breekt tekst en lange tags af op de opvulkolom van de editor
  (de kolom waarop Alinea opvullen afbreekt). Uit wordt er niets afgebroken, maar reeksen
  spaties en regeleinden in de tekst van een element worden nog steeds samengevoegd. Inspringing
  volgt altijd die van het bestand zelf.
- **Tekst behouden zoals geschreven in** noemt de elementen waarvan de server de tekst nooit
  herschikt: standaard `xsl:text` van XSLT en verwante elementen, en de letterlijke elementen van DocBook en HTML,
  zoals `pre` en `programlisting`. Een element met
  `xml:space="preserve"` blijft altijd zoals geschreven. Een lege lijst herschikt
  de tekst van elk element.
- De instellingen **Attributen**, **Lege elementen** en **Spatie vóór />** werken,
  net als Afbreken, alleen via de server.
- **Limiet voor structuurelementen** beperkt hoeveel elementen Structuur en invouwen
  voor één bestand tonen, met of zonder de server. Wanneer een bestand de limiet bereikt, noemt de statusregel
  deze instelling. Open het bestand opnieuw om een nieuwe limiet toe te passen.

De schema's die lemminx downloadt, worden bewaard in `cache/lemminx` onder de
configuratiemap van Editora, niet in `~/.lemminx`, en het exporteren van instellingen laat ze weg.
De rij **XML-schemacache** van [Doctor](/docs/doctor) toont hun
grootte en map, met **Wissen**.

### Zonder de XML-server

- **Document opmaken** werkt nog steeds op XML: een ingebouwde formatter zet één element
  per regel, in de eigen inspringing van het bestand. Tekst, CDATA en
  inhoud met `xml:space="preserve"` blijven precies zoals geschreven, tot twee lege
  regels op een rij blijven behouden, commentaar op de regel van wat het volgt, blijft
  daar staan, en de cursor blijft op het teken waarop hij stond. Een bestand waarvan de tags
  niet goed genest zijn, blijft ongemoeid, met een melding "not well-formed". Het maakt op
  op de achtergrond, zodat een groot bestand het venster niet bevriest. Als je intussen van
  tabblad wisselt, komt het resultaat toch in dat bestand terecht en noemt de statusregel
  het; als je het bestand intussen bewerkt, wordt er niets gewijzigd en zegt de statusregel
  dat je het opnieuw moet uitvoeren. Document opmaken op hetzelfde bestand terwijl het wordt opgemaakt, zegt
  dat; een ander tabblad kan tegelijk worden opgemaakt. In de modus voor grote bestanden vraagt het eerst
  (*big.xml opmaken?*) voor een opmaak die het aantal regels meer dan zou
  verdubbelen. Deze formatter negeert de opmaakinstellingen hierboven,
  die alleen via lemminx gelden.
- **Structuur** toont elk element, bladeren inbegrepen, genoemd naar zijn gekwalificeerde
  naam en zijn attribuut `name`, `id`, `match` of `ref`, bijvoorbeeld
  `xs:element name="note"` of `xsl:template match="/"`. Met de server toont het
  overzicht alleen het document, zonder de rijen *Grammars* van lemminx.
- **Een DTD** (`.dtd`, `.ent`, `.mod`) toont zijn declaraties in Structuur: elk
  element met zijn attributen, dan zijn entiteiten (`&name;` en `%name;`) en
  notaties. Commentaar en `IGNORE`-secties worden overgeslagen. Met de server wordt
  het eigen overzicht van lemminx gebruikt. Een DTD heeft geen XML-boomvoorbeeld.
- **HTML-/XML-tags automatisch sluiten**: als je uit gewoonte de sluittag typt na de tag die
  Editora heeft ingevoegd (`x</from>`), stap je eroverheen in plaats van een tweede te schrijven,
  maar alleen wanneer het de eindtag is van het element dat je sluit. Als je
  `</b>` typt binnen `<p>Hello <b>world|</p>`, wordt `</b>` vóór de `</p>` geschreven, en een
  typfout zoals `</itme>` wordt een eigen tag in plaats van de eindtag erna
  te hernoemen. Terwijl je over de eindtag heen stapt, werkt elke toets op wat je
  hebt getypt, niet op de eindtag: Backspace, Ctrl/Shift/Alt+Backspace, Delete,
  Enter, Tab, plakken en de Emacs-kills. Een spatie vóór `>` is prima, en
  de cursor verplaatsen beëindigt het overstappen. Hetzelfde geldt in HTML, waar tagnamen
  in elke hoofdletterschrijfwijze overeenkomen. Met automatisch hernoemen aan houden de Emacs-woordkills (M-DEL, M-d) op
  een tagnaam de cursor in die tag, zodat het opnieuw typen van de naam van een sluittag
  het eigen element hernoemt.

### lemminx installeren

**Installeren…** op de XML-kaart, de banner op een XML-bestand, of **Installeren: Taalserver…**
installeert **lemminx 0.31.2**, de native build uit de release
vscode-xml 0.29.3 van Red Hat op GitHub (ongeveer 17 MB). Zowel de download als het
programma erin worden gecontroleerd tegen de SHA-256 die de release publiceert. De
geïnstalleerde server krijgt één verzoek voordat hij wordt behouden. Instellingen en
[Doctor](/docs/doctor) tonen welke lemminx draait, en Doctor
biedt **Bijwerken…** aan wanneer een latere Editora naar een nieuwere versie overstapt.

De installatie laat de XML-opdracht in Instellingen leeg, en een lege opdracht voert
de eigen kopie van Editora uit vóór alles in je `PATH`. **Standaardwaarde herstellen**, of
instellingen die van een andere computer zijn geïmporteerd, houden hem daardoor verbonden.

De banner wordt niet aangeboden zolang de XML-server is uitgeschakeld. Wanneer de XML-opdracht
die je hebt ingesteld naar een programma wijst dat ontbreekt, opent hij Instellingen in plaats van
eroverheen te installeren.

De native build van lemminx heeft op Linux **glibc 2.34** of nieuwer nodig. Op een ouder
systeem zegt Installeren dat en installeert niets; als de
[Maven-server voor `pom.xml`](#pomxml-and-the-maven-server)
geïnstalleerd is, draaien XML-bestanden in plaats daarvan zijn Java-lemminx, getoond als *Java-lemminx
0.30.1 (terugval)* in Instellingen en Doctor. Die terugval is gewone XML: hij
laadt nooit de Maven-extensie, dus een pom in een niet-vertrouwde map blijft alleen schema-gebaseerd,
en hij valideert en vult ook RELAX NG aan. Editora verwijdert de handtekeningbestanden
uit de jars van de server wanneer het ze installeert (en repareert een eerdere
installatie bij de volgende start), wat de RELAX NG-ondersteuning nodig heeft. Een eigen XML-opdracht
die lemminx-maven zou laden, wordt niet gestart: de statusbalk
zegt waarom, Instellingen → LSP toont het als probleem en Doctor als fout.
Het bijwerken van de Maven-server stopt ook XML zolang XML op zijn Java-lemminx draait. Een server die afsluit zodra
hij start, toont zijn eigen foutmelding in de statusregel, Instellingen en
Doctor, in plaats van *gevonden* en *OK*.

### pom.xml en de Maven-server

Een `pom.xml` krijgt de **Maven-bewuste server**: JVM-lemminx plus de
extensie lemminx-maven, getoond als **lemminx-maven** in Instellingen, Doctor en de
statusbalk. Hij voegt aanvulling van dependencies, plug-ins en GAV toe, aanvulling van
`<scope>`, `<packaging>`, fasen, goals en `<configuration>`-parameters van plug-ins,
hover met de beheerde versie van een dependency en waar die wordt beheerd,
Ga naar definitie op parents, properties, modules en plug-ins, de eigen
controles van Maven (een artifact dat niet kan worden opgelost, een ontbrekende of dubbele beheerde
versie, een ontbrekende module), en refactorings zoals *Extract as new property*.
Elk ander XML-bestand houdt de snelle native lemminx, en de
[XML-instellingen](#xml-settings) gelden voor beide.

Hij draait op de **Standaard-JDK** die is gekozen onder Instellingen → Build-tools (anders de `java` in je `PATH`), zowel voor Installeren… als voor de
server zelf. Zijn root is de buitenste pom van een aaneengesloten keten, dus een
reactor met meerdere modules wordt door één JVM bediend: in het geopende project, geopend zonder
project, en voor een Maven-project naast het geopende. De statusbalk zegt
*geladen en gereed* pas zodra de server meldt dat zijn eigen Maven-initialisatie
klaar is, omdat hij de handshake al lang beantwoordt voordat hij een verzoek kan beantwoorden. Zijn
diagnostiek is naar de server genoemd, de melding "resource is downloading" van het schema
wordt getoond als informatie in plaats van als fout, en `${…}`-property-items
worden weggelaten uit een artifactaanvulling, tenzij je `$` hebt getypt.

**Mapvertrouwen.** Om het Maven-model van een pom op te bouwen, haalt lemminx-maven de
parents, BOM's, plug-ins en extensies op die de pom noemt, uit de repository's die de
pom noemt, en laadt het plug-incode in zijn JVM. Daarom bedient het alleen een pom in een
[vertrouwde map](/docs/trusted-folders): de map waarop het zou draaien
(de top van de reactor) moet vertrouwd zijn. Elke andere `pom.xml` wordt bewerkt met de
gewone XML-server, die hem valideert en aanvult tegen het meegeleverde POM-schema,
en het tabblad ervan zegt *Maven-bewuste bewerking staat uit totdat je deze map vertrouwt*
met **Map vertrouwen** en **Niet nu**. **Map vertrouwen**, of
**Werkruimte: Deze map vertrouwen** uit het palet, vraagt het eerst (Annuleren is de
standaard) en vertrouwt dan het geopende project wanneer het bestand erin staat, anders de
eigen reactor van de pom. Voor elk ander bestand buiten het project vertrouwt het niets:
open eerst de map van dat bestand als project. In elk venster gaan de geopende
poms van de map, achtergrondtabbladen inbegrepen, dan meteen naar de Maven-server. Dat vertrouwen
intrekken (Instellingen → Geavanceerd → Vertrouwde mappen) stopt de Maven-server op
de map en zet de poms ervan terug op de XML-server, met hun diagnostiek.
Zolang de Maven-server niet is geïnstalleerd, biedt een pom in een niet-vertrouwde map in plaats daarvan
aan om hem te installeren, met de vermelding dat hij alleen draait in mappen die je vertrouwt.

**Meegeleverde POM-schema's.** Editora levert de schema's van Maven POM 4.0.0 en 4.1.0 mee
en geeft beide XML-servers op deze machine er een catalogus voor, vóór je
eigen catalogi. Een pom die `maven-4.0.0.xsd` noemt (via http of https, of de oudere
`maven-v4_0_0.xsd`) valideert en vult daardoor aan met schemadownloads
uit, in een niet-vertrouwde map of buiten elk project. De kopieën staan in `cache/schemas` onder
de configuratiemap van Editora; **Wissen** van Doctor op de XML-schemacache laat ze staan.

**Aanvulling** toont de artifacts in je lokale repository (`~/.m2`). **Maven Central
doorzoeken bij het aanvullen van pom.xml-coördinaten**, op de kaart van de server onder
Instellingen → LSP en standaard uit, vraagt ook search.maven.org terwijl je typt, dus
wat je typt, wordt daarheen gestuurd; er wordt vooraf niets gedownload. De
instelling wijzigen herstart de server. Editora vertelt de server welke lokale repository
hij moet gebruiken, waarbij `${env.…}` en systeemproperties in `<localRepository>` worden uitgebreid zoals
Maven doet. lemminx-maven bewaart wat het oplost in `.lemminx-maven` naast
die repository: standaard `~/.m2/.lemminx-maven`, of naast de map die
`<localRepository>` noemt in `~/.m2/settings.xml`. Aanvullingen van `${env.*}`-properties
tonen de namen van de variabelen maar nooit hun waarden. [Doctor](/docs/doctor) toont het als
**lemminx-maven-artifactopslag** met **Wissen**.

**Installeren.** Zolang de Maven-server niet is geïnstalleerd, biedt een `pom.xml` in een
vertrouwde map hem aan in een banner die zegt wat hij toevoegt, met **Installeren**
en **Niet nu**. Installeren downloadt lemminx-maven 0.12.0 en de drie bibliotheken
die de bundel ervan weglaat (Guava, Commons Lang en jsoup), ongeveer 16 MB in totaal, uit
de Eclipse-repository en Maven Central, elk vastgezet op versie en checksum,
in één map. Daarna start het de server en stuurt het hem één hoververzoek voordat
de installatie wordt behouden. Een server die niet kan antwoorden, wordt geweigerd met de reden,
en de vorige installatie blijft staan. Wanneer de opdracht die je voor de
server hebt ingesteld naar een programma wijst dat ontbreekt, biedt de banner in plaats daarvan **Instellingen…**
aan. De installatie laat de opdracht in Instellingen leeg, en een lege opdracht
voert de eigen kopie van Editora uit, dus **Standaardwaarde herstellen** behoudt hem.

Een map waarin een van de jars ontbreekt, of waarvan de jsoup geen 1.14-release is,
telt niet als geïnstalleerd: `pom.xml` valt terug op de XML-server, de kaart in Instellingen →
LSP toont *lemminx-maven: onvolledig — Installeren… herstelt het*, en
[Doctor](/docs/doctor) noemt de ontbrekende jars naast een
knop **Installeren…**. Klik er één keer op om de map te herstellen. Installeren zet jsoup
1.14.3 neer, de lijn die de documentatierenderer van de server nodig heeft; met een nieuwere jsoup
mislukt elke hover op een element dat in het schema is gedocumenteerd.

**Terwijl je een pom bewerkt:**

- **Structuur** noemt een `dependency`, `plugin`, `exclusion` of `extension` naar
  zijn `groupId:artifactId`, en een `profile`, `execution`, `repository` of
  `pluginRepository` naar zijn `id`, op de Maven-server net als op de XML-server.
- **Hover** op een plug-in of dependency linkt naar de pom waarin die wordt beheerd;
  de link volgen opent die pom op de beherende regel. Elke `file:`-link
  die eindigt op `#L28` of `#L28,22` opent het bestand op die regel en kolom, tenzij
  een Markdown-kop dezelfde naam heeft.
- ***Extract as new property in parent*** werkt met de parent-pom geopend of
  gesloten. Als de parent niet-opgeslagen wijzigingen heeft, of sinds het
  verzoek op schijf is veranderd, wordt de bewerking geweigerd met een reden; sla hem op en probeer het opnieuw.
- Een **misvormde pom** (een pom die op schijf geen well-formed XML is) zou de
  dependencyaanvulling van lemminx-maven overal stoppen, zodat alleen *Insert
  Comment* en *Insert CDATA* worden aangeboden. Editora haalt zo'n pom in plaats daarvan uit de
  workspace van de Maven-server, zodat aanvulling van groupId, artifactId en version
  blijft werken, en de statusbalk noemt hem: *broken/pom.xml weggelaten (geen
  well-formed XML, regel 11)…*. Het kijkt naar de bestanden die de Maven-server leest:
  `pom*.xml`, `*pom.xml` en `*.pom` tot tien mappen diep, `node_modules` en
  `build` inbegrepen, maar geen verborgen mappen of `target`. Editora grijpt alleen in wanneer
  de Maven-server zelf de fout meldt, dus een eerlijk leeg antwoord
  verandert niets.
- lemminx-maven faalt ook op sommige poms die well-formed XML zijn: een tag die
  twee keer voorkomt of verkeerd is gespeld, of een DOCTYPE die entiteiten declareert, onder een parent die het
  offline niet kan oplossen. Dan zegt de statusbalk één keer dat Maven-aanvulling
  uit staat en noemt de waarschijnlijke pom en regel, bijvoorbeeld *…waarschijnlijk
  dup/pom.xml (`<dependencies>` komt twee keer voor, regel 13)*; het Applicatielog bevat
  de eigen melding van de server.
- Zodra die pom is gerepareerd (opgeslagen in Editora, of gerepareerd door een checkout of een andere
  editor, in welke map ook), herstart Editora de Maven-server alleen voor dat project,
  en de geopende poms ervan gaan meteen naar de nieuwe server. De Maven-server van elk project
  meldt zelf *geladen en gereed*.
- **XML: Bestand opnieuw valideren** valideert de pom opnieuw.
