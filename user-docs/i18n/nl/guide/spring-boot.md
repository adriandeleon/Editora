---
title: Spring Boot
description: "Aanvulling, hover en controles voor de application.properties en application.yml van een Spring Boot-project, en de beans en request mappings ervan in Java-bestanden, van Spring's eigen taalserver."
source: f6dbe4fcd349
---

In een Spring Boot-project kennen `application.properties` en `application.yml`
de configuratiesleutels van Spring Boot, en kennen de Java-bestanden de beans
en request mappings van het project. Je krijgt aanvulling terwijl je een sleutel typt, het
type, de standaardwaarde en de beschrijving van de sleutel bij hover, en een melding van sleutels en waarden
die fout zijn. De hulp komt van de Spring Boot-taalserver in Spring
Tools, dezelfde server die VS Code en Eclipse gebruiken. Hij leest de configuratie-metadata
van elke bibliotheek op het classpath van het project, dus hij kent ook de
sleutels van die bibliotheek.

De rest van een Spring Boot-project is Java, Maven en Gradle: zie [Java](/docs/java)
voor de taalserver, uitvoeren en debuggen (*Debuggen via buildtool* voert
`spring-boot:run` of `bootRun` uit), en [Maven](/docs/maven) en
[Build-tools](/docs/build-tools) voor de build.

## Een Spring Boot-project maken

**Bestand → Nieuw project → Nieuw Spring Boot-project…** (of **Spring Boot: Nieuw
project…** in het opdrachtpalet, of **Nieuw → Spring Boot-project…** op een map
in de projectboom) maakt een nieuw project met
[Spring Initializr](https://start.spring.io), de dienst achter Spring's eigen
projectgenerator. Het formulier vraagt om:

- de naam van het project, de map waarin het komt, de group en het package
  (ingevuld op basis van de group en de naam totdat je het wijzigt). De map
  begint naast het project van het venster, niet erin; een map binnen een project
  is toegestaan, en het formulier zegt dat;
- de build (Maven, of Gradle met de Groovy- of Kotlin-DSL), de taal,
  de Spring Boot-versie, de Java-versie, de packaging (jar of war) en het
  configuratieformaat (`.properties` of YAML), elk beginnend bij wat
  start.spring.io voorstelt;
- de starters, gegroepeerd per categorie, elk met een beschrijving: typ om
  ze te zoeken op naam, id, group of beschrijving. <kbd>Enter</kbd> in het
  zoekveld kiest de eerste overeenkomst (die is gemarkeerd), en <kbd>Down</kbd> gaat
  de lijst in, waar <kbd>Space</kbd> of <kbd>Enter</kbd> de rij kiest.
  Wat je hebt gekozen, verschijnt als chips boven de lijst: klik op de × van een chip, of druk
  op <kbd>Enter</kbd> erop, om hem eruit te halen. Een starter die niet werkt met de
  gekozen Spring Boot-versie, wordt niet getoond, en een die je had gekozen, valt weg als
  je overstapt op een versie die hij niet ondersteunt: het formulier noemt wat het
  heeft weggehaald.

**Maken** (of <kbd>Ctrl</kbd>+<kbd>Enter</kbd>, <kbd>Cmd</kbd>+<kbd>Enter</kbd>
op macOS) downloadt het project van start.spring.io, pakt het uit in de
map en opent het in een eigen venster. Het formulier blijft open tijdens het downloaden;
als dat mislukt, staat de reden in het formulier en is alles wat je koos er nog
om het opnieuw te proberen. Een Java-project opent op zijn applicatieklasse,
met een uitvoerconfiguratie **Spring Boot** die het project eerst bouwt met
zijn eigen Maven- of Gradle-wrapper. Een Kotlin- of Groovy-project opent op zijn
buildbestand, zonder uitvoerconfiguratie, en de statusbalk zegt hoe je het uitvoert:
met **Debuggen via buildtool** (`spring-boot:run` of `bootRun`). **Maken** blijft uitgeschakeld zolang de map
iets bevat, en vervangt nooit een bestand of map die daar intussen
verschijnt.

Wat je kiest, wordt naar start.spring.io gestuurd, dat het project maakt; het formulier
zegt dat. Zonder verbinding met start.spring.io zegt de opdracht dat het
die niet kan bereiken en opent het niets. Voor een project uit een Maven-archetype gebruik je in plaats daarvan
**Bestand → Nieuw project → Nieuw Maven-project…** (zie [Maven](/docs/maven)).

### Starters aan een project toevoegen

**Spring Boot: Starters toevoegen…** in het opdrachtpalet (of **Starters toevoegen…** in
het toolvenster Spring Boot) voegt starters toe aan het project waarin je bent, zoals
*Edit Starters* van IntelliJ IDEA:

1. Het zoekt de `pom.xml`, `build.gradle` of `build.gradle.kts` van het project (de
   dichtstbijzijnde boven het actieve bestand, in een project dat Spring Boot gebruikt) en
   opent die.
2. Het vraagt Spring Initializr om de starters van de Spring Boot-versie van het project,
   gelezen uit de build: de versie van `spring-boot-starter-parent` of
   `spring-boot-dependencies` in een pom, of de versie van de plug-in
   `org.springframework.boot` in een Gradle-build. Als het
   buildbestand de versie niet noemt, komt die uit wat de build
   erft: de parent-poms van een module (en hun properties), of de root-build van een
   Gradle-subproject, de `pluginManagement` van `settings.gradle`, de
   versiecatalogus (`gradle/libs.versions.toml`) of `gradle.properties`. Het
   formulier noemt het bestand waaruit de versie is gelezen. Als niets haar noemt (een
   parent-pom van het bedrijf uit een repository), vraagt Editora jou om de versie in plaats van
   de nieuwste van Initializr te gebruiken, waarvan de starters misschien niet bestaan in de
   Spring Boot van je build.
3. De keuzelijst is die van Nieuw Spring Boot-project: starters gegroepeerd per categorie met
   hun beschrijvingen, een zoekveld waarin **Enter** de gemarkeerde overeenkomst kiest en
   **Down** de lijst in gaat, en je keuzes als chips. Starters die de
   build al heeft, ook die welke een Gradle-build via zijn
   versiecatalogus noemt (`libs.spring.boot.starter.web`), zijn aangevinkt en gemarkeerd met *in de
   build*. Kies de starters die je wilt toevoegen en kies **Wijzigingen bekijken**.
4. De wijziging opent als diff: elke starter geschreven zoals Initializr hem schrijft
   (scope, `optional` voor een annotatieprocessor zoals Lombok, de
   versie als Spring Boot die niet beheert), met de BOM die hij nodig heeft (een
   `dependencyManagement`-import in een pom, een `mavenBom` in Gradle, of een
   `platform`-dependency als de build de dependency-management-plug-in van Spring
   niet toepast) en elke repository waarin hij is gepubliceerd. Een
   annotatieprocessor komt ook in de `annotationProcessorPaths` van een pom,
   omdat JDK 23 geen processor uitvoert die alleen op het classpath staat: toegevoegd aan
   de paden die de pom heeft, of, in een pom zonder paden, aan `maven-compiler-plugin`
   zoals Initializr het schrijft, met de processors die Initializr kent en die de
   build al heeft (met ingestelde paden voert Maven alleen de daar vermelde processors
   uit; de diff zegt dat). De rest van de build blijft zoals je hem schreef.
5. Accepteer de wijziging en ze komt in het tabblad van het buildbestand, als één bewerking die je
   ongedaan kunt maken; sla het bestand op om haar te houden. Als het bestand veranderde terwijl je keek,
   wordt er niets toegevoegd.

Initializr kent alleen de Spring Boot-versies die het aan nieuwe projecten aanbiedt (4.0
en later op start.spring.io, op het moment van schrijven). Voor een ouder project,
zoals een Spring Boot 3-project, zegt een kaart welke versies die Initializr
levert en wat je kunt doen: de starters met de hand toevoegen, de build naar een
versie zetten die het levert, of een Initializr gebruiken die de jouwe nog levert (**Spring
Boot: Initializr-URL instellen…**).

### De eigen Initializr van je bedrijf

Als je bedrijf een eigen Spring Initializr heeft, met eigen starters en
standaardwaarden, stel dan het adres ervan in bij **Instellingen → Build-tools → Maven → Spring
Initializr-URL** (of voer **Spring Boot: Initializr-URL instellen…** uit in het
opdrachtpalet), bijvoorbeeld `https://start.example.com`. Het volgende Nieuw Spring Boot-project
leest dan die Initializr, maakt het project ermee, en noemt hem
op het formulier en in de statusbalk. Maak het veld leeg om terug te gaan naar
start.spring.io.

Het adres moet `https` gebruiken, of `http` naar deze computer (`http://localhost:8080`,
voor een Initializr die je zelf draait), omdat het project dat het stuurt, wordt geopend en
de build-wrapper ervan wordt uitgevoerd. Een ander adres wordt niet gebruikt: het instellingenveld wordt rood
en zegt waarom, en de opdracht meldt het in de statusbalk. Wat een Initializr
aanbiedt, wordt na een uur opnieuw gelezen, dus een versie die hij laat vallen, wordt niet meer aangeboden
zonder herstart. Om dezelfde reden laat een import van instellingen het
adres dat je hebt staan, en kan een AI-agent die via MCP is verbonden het niet wijzigen.

## Welke bestanden

Een bestand gaat naar de Spring Boot-server als aan beide voorwaarden is voldaan:

- De naam is die van Spring Boot: `application.properties`, `application.yml` of
  `application.yaml`, `application-<profile>.properties` of
  `.yml` van een profiel, of een `bootstrap`-bestand in dezelfde vormen.
- Het hoort bij een Spring Boot-project: een `pom.xml`, `build.gradle` of
  `build.gradle.kts` in zijn map of een map erboven (tot aan de
  hoofdmap van de repository) gebruikt Spring Boot als parent, als BOM, als starter of als
  Gradle-plug-in. Een module waarvan de Spring Boot-parent wordt gedeclareerd door de build
  erboven telt mee, en ook een Gradle-build die Spring Boot haalt uit een
  versiecatalogus (`alias(libs.plugins.spring.boot)` of
  `libs.spring.boot.starter.web`, uit `gradle/libs.versions.toml`).

Een bestand met dezelfde naam in een Quarkus-, Micronaut- of gewoon Java-project blijft
waar het was: `.properties` alleen met kleuring, `.yml` op de YAML-server.
Dat geldt ook voor een Spring Boot-bestand zolang de Spring Boot-server niet is geïnstalleerd of
is uitgeschakeld.

Het bestand houdt zijn eigen kleuring, invouwing en Structuur. Alleen de
taalserver verandert: een Spring Boot-`.yml` wordt bediend door de Spring Boot-server
in plaats van de YAML-server, zoals in VS Code.

## De server installeren

De server is één Java-programma, ongeveer 98 MB, gedownload van Spring's
`cdn.spring.io` en gecontroleerd tegen de hash die Editora verwacht. Installeer hem via
de banner op het eerste Spring Boot-configuratiebestand dat je opent, via de
kaart **Spring Boot** in Instellingen → LSP, of met **Installeren: Taalserver…**.
Hij heeft geen opdracht totdat hij is geïnstalleerd. Het installatieprogramma stelt de opdracht in op
`java … -jar` met de gedownloade jar. Editora voert hem uit met de JDK die is gekozen voor
Maven, Gradle en Uitvoeren, en dat moet Java 21 of nieuwer zijn.

De server start wanneer je het eerste Spring Boot-configuratiebestand of Java-bestand
van een project opent, niet eerder. Dat duurt een paar seconden, en hij gebruikt ongeveer een halve gigabyte
geheugen terwijl hij draait. Een project dat geen Spring Boot-project is, start hem nooit.
[Doctor](/docs/doctor) verwacht de server zolang er een Spring Boot-configuratiebestand
open is.

## Wat hij doet

- **Aanvulling** van sleutels (typ `server.` voor elke sleutel eronder), en in YAML
  van het volgende niveau van een sleutel.
- **Hover** op een sleutel: het type, de standaardwaarde en de beschrijving.
- **Controles**, gemeld terwijl je typt:
  - een sleutel die geen bibliotheek op het classpath definieert, met de dichtstbijzijnde echte sleutel
    als die er is (*Did you mean `server.port`?*);
  - een waarde van het verkeerde type (`server.port=eighty`);
  - dezelfde sleutel twee keer ingesteld in één bestand;
  - YAML die niet de vorm heeft die de waarde van een sleutel zou moeten hebben.

De dependencies van het project moeten zijn gedownload voordat de server hun
sleutels kent: bouw het project één keer, of laat de server ze resolven wanneer hij start.
Een sleutel uit je eigen `@ConfigurationProperties`-klasse is bekend zodra
het project is gecompileerd met de configuratieprocessor van Spring Boot.

## In Java-bestanden

De `.java`-bestanden van een Spring Boot-project houden jdtls als taalserver (zie
[Java](/docs/java)), en de Spring Boot-server bedient ze ook, ernaast:

- **Aanvulling van configuratiesleutels** binnen `@Value("${…}")`: typ
  `@Value("${server.` voor elke sleutel onder `server.`.
- **Beans en request mappings in Ga naar symbool in werkruimte**: zoek op `@/`
  om elke request mapping te tonen (`@/orders -- GET`), en op `@+` om elke
  bean te tonen, elk met zijn stereotype (`@RestController`, `@Service`, …). Als je
  er een kiest, opent de declaratie ervan.
- **De eigen controles van Spring Boot** op Java-code verschijnen, als die er zijn, naast
  die van jdtls in de editor en in Problemen.
- **Hover**: wat de Spring Boot-server over een symbool zegt, volgt op wat jdtls
  zegt, onder een lijn.
- **Margemarkeringen**: een groen blad naast de declaratie van elke bean (een
  `@Service`-, `@Component`-, `@Configuration`-…klasse, of een `@Bean`-methode), en
  een blauwe wereldbol naast elke request mapping. Hover erover om te zien wat het is. Klik op een
  blad om te kiezen waar de bean wordt geïnjecteerd of wat hij injecteert, en ga daarheen;
  klik op een wereldbol om een verzoek voor de mapping toe te voegen aan de
  [HTTP-client](/docs/http-client). De markeringen komen uit de index van de Spring Boot-server,
  dus ze verschijnen zodra die voor het project draait, en volgen
  hem als je opslaat. Een markering van een plug-in op dezelfde regel verschijnt in plaats daarvan.
- **Geen "0 references" bij de ingangspunten van Spring**: Spring roept de
  `main`, de request-mapping-, `@Bean`-, `@EventListener`- en
  `@Scheduled`-methoden en de stereotypeklassen van de applicatie zelf aan, dus de
  "0 references" van jdtls erboven wordt verborgen. Een aantal boven nul verschijnt nog steeds.

Al het andere (ga naar definitie, verwijzingen, hernoemen, snelle oplossingen, opmaak,
het overzicht in Structuur) blijft alleen van jdtls. Op het antwoord van de Spring Boot-server op een
aanvulling wordt hoogstens heel even gewacht: een traag antwoord houdt de items van jdtls nooit
tegen.

## Bijwerken naar de nieuwste patch

In de `pom.xml` van een Maven-project zegt de Spring Boot-server, als er een nieuwere patchrelease van de
Spring Boot-versie van het project uit is (3.5.3 → 3.5.16, bijvoorbeeld),
dat op de regel van de `<version>` van de parent: **Spring Boot bijwerken naar 3.5.16…**.

Klik erop, en de server werkt de wijziging uit: elke
`org.springframework.boot`-versie in de pom, die van de parent en elke die je
zelf schreef, gezet op die release (hij gebruikt OpenRewrite, zoals Spring Tools in
VS Code en Eclipse doen). De wijziging opent in een tabblad als diff van de pom, met een
link naar de release notes:

- **Accepteren** past haar toe op de geopende `pom.xml`, als één stap die je ongedaan kunt maken. Sla
  de pom op zodat de build haar gebruikt.
- **Bewerken** laat je eerst de voorgestelde tekst wijzigen; **Accepteren** past dan
  jouw versie toe.
- **Afwijzen**, of het tabblad sluiten, verandert niets.

Het aanbod komt van de Spring Boot-server. Met een XML-taalserver
(lemminx) geïnstalleerd draait hij ernaast op de pom; zonder die bedient de
Spring Boot-server de pom alleen, zodat het aanbod toch verschijnt.

Er wordt niets toegepast zonder die controle. Het aanbod volgt de tekst van de pom: zodra
die de nieuwste patch noemt, zegt de regel niets meer. Alleen patchreleases worden
aangeboden (een nieuwe minor- of majorversie vraagt meer dan een versiewijziging), en
alleen voor Maven-projecten; voor andere versies toont **Maven: Versies van dependencies en
plug-ins bijwerken…** wat er nieuwer is.

## Een Spring Boot-app uitvoeren

Een uitvoerconfiguratie **Spring Boot-app** voert de `main` van een Spring Boot-applicatie uit
zoals een configuratie voor een Java-hoofdklasse dat doet: Uitvoeren, Debuggen, de
keuzelijst in de werkbalk, stappen vóór de start en deployments werken allemaal hetzelfde. Live
gegevens (hieronder) komen met Uitvoeren en Opnieuw uitvoeren; een app gestart met Debuggen draait met dezelfde
opties maar is niet verbonden. Hij voegt onder **Hoofdklasse** toe:

- **Profielen**: de profielen die je wilt activeren, zoals `dev, local`. Ze worden doorgegeven
  als `--spring.profiles.active=dev,local`, vóór de programma-argumenten. Een
  eigen `--spring.profiles.active=…` in de programma-argumenten voegt zijn
  profielen toe aan deze: Spring Boot voegt de twee samen. Leeg draait het
  standaardprofiel. **Bladeren…** toont de profielen waarvoor het project bestanden heeft
  (`application-<profile>.properties`, `.yml` of `.yaml`): kies er een om het toe te voegen,
  of kies het nog eens om het eruit te halen.
- **Live gegevens** (aan tenzij je het uitvinkt): de app start met JMX ingeschakeld en
  zijn actuator-endpoints leesbaar via JMX (niet via HTTP), genoemd naar zijn
  project. Daardoor kan de Spring Boot-server de beans,
  mappings en omgeving van een draaiende app lezen. Elk van deze opties die je zelf in **VM-argumenten**
  instelt, blijft zoals je hem instelde. Uitgevinkt draait de app zonder een van deze
  en is hij niet verbonden.

Als een Spring Boot-project opent zonder enige uitvoerconfiguratie, maakt Editora
er een voor zijn `@SpringBootApplication`-klasse (in het project, of in een
module een of twee mappen dieper) en meldt dat in de statusbalk. Dit gebeurt
één keer per project: verwijder haar en ze wordt niet opnieuw gemaakt. Een project dat
zijn configuraties deelt in `.editora/run-configurations.json` krijgt er geen.

**Uitvoeren: Uitvoerconfiguratie opslaan…** (`run.saveConfig`) op een klasse met de annotatie
`@SpringBootApplication` maakt een configuratie Spring Boot-app. In het
venster Uitvoerconfiguraties van een Spring Boot-project maakt **Toevoegen** er ook een.

Live gegevens hebben de actuator (`spring-boot-starter-actuator`) nodig in de build
van het project. Zonder draait de app zoals gewoonlijk, en het tabblad Draaiende app zegt dat
meteen, met **Actuator toevoegen**: dat voegt de starter toe aan de `pom.xml` van het project
(of aan het bovenste `dependencies`-blok van zijn Gradle-build) in de editor,
als een wijziging die je ongedaan kunt maken. Sla het bestand op en voer de app opnieuw uit. Een Gradle-build
zonder zo'n blok krijgt in plaats daarvan de regel die je moet toevoegen.

### De live gegevens van de draaiende app

Terwijl de app van een uitvoerconfiguratie Spring Boot-app draait, toont het tabblad
**Draaiende app** van het toolvenster Spring Boot wat de app over zichzelf zegt:

- **Request mappings**: elke mapping met zijn methoden als badges, zoals op het
  tabblad Structuur, en de methode die hem afhandelt, eerst die van de app zelf, dan die van Spring (zoals `/error`), dan die van de
  actuator. **Enter** of dubbelklikken opent de broncode van de handler (via
  de rij van het tabblad Structuur voor dezelfde mapping). Het rijmenu van een mapping heeft
  **Openen** en **Nieuw HTTP-verzoek**, zoals op het tabblad Structuur.
- **Beans**: elke bean die de app maakte, die van de app zelf eerst.
- **Omgeving**: elke property en waar die vandaan komt. Spring Boot maskeert
  de waarden (`******`) tenzij de app ze toont. Om ze tijdens je werk te zien,
  stel je `management.endpoint.env.show-values=always` in een profiel in dat je uitvoert, nooit
  in productie.

Terwijl hij draait, tonen de Java-bestanden van de app **live notities** na hun regels, zoals
codelenzen dat doen, ook met codelenzen uitgeschakeld:

- Op een bean, waaraan hij is gekoppeld: `→ OrderController` (deze bean wordt daar
  geïnjecteerd) of `← OrderService` (die wordt hier geïnjecteerd). Klik erop om de
  hover van de draaiende app ervoor te zien, met de details.
- Op een request mapping, de URL ervan in de draaiende app, zoals
  `http://127.0.0.1:8080/orders`. Klik erop om hem in de browser te openen.

De notities verdwijnen als de app stopt.

Zolang er geen app draait die Editora startte, biedt het tabblad **Spring Boot-app uitvoeren** aan: dat
voert de configuratie Spring Boot-app van het project uit, of maakt er eerst een als het
project er geen heeft.

Het tabblad maakt verbinding als de app start, en laat hem los als hij eindigt. Het duurt
een paar seconden na het opstarten, terwijl de app opstart: het tabblad zegt dat. Om de
app te vinden, kijkt de Spring Boot-server naar de Java-processen van je eigen gebruiker
(via de attach-API van de JDK) en maakt alleen verbinding met het proces dat Editora startte. Hij
leest live gegevens in een app die vanuit de Uitvoeren-console is gestart. Een app die in een
Terminal-tabblad of op een deployment draait, wordt niet verbonden.

## Het toolvenster Spring Boot

**Toolvenster: Spring Boot** (`tool.springBoot`, ook in het menu **Venster**)
toont het project zoals de Spring
Boot-server het ziet. De knop ervan staat op de rechterstrook als het project van het venster
een Spring Boot-project is (de eigen `pom.xml` of Gradle-build ervan gebruikt Spring
Boot, of, bij een build met meerdere modules, die van een van de modules), en nergens
anders.

- Het **project**, de **packages**, en in elk daarvan de groepen die de server vindt:
  **Request Mappings**, **Configuration classes**, **Controllers**,
  **Services**, **Repositories** en de andere Spring-stereotypes, die elk
  hun klassen en methoden tonen, met een pictogram per soort. Request Mappings opent
  uitgeklapt, elke mapping met een badge voor de HTTP-methode.
- **Filter** (boven de boom) beperkt de rijen tot die waarvan de tekst bevat
  wat je typt, met de rijen die ze bevatten. Maak het leeg om de boom terug te krijgen
  zoals je hem had ingevouwen.
- **Dubbelklik** op een rij, of druk op **Enter** erop, om de broncode op die
  regel te openen.
- Op een request mapping (een rij zoals `@/orders -- GET`) voegt **Nieuw HTTP-verzoek**
  (de verzoekknop van de werkbalk, of het contextmenu van de rij) er een verzoek voor toe aan de
  [HTTP-client](/docs/http-client): aan het `.http`-bestand dat je open hebt, anders aan
  een nieuw tabblad `requests.http`. Het gaat naar `http://localhost:<port>`. Terwijl de
  app draait die je vanuit een Spring Boot-uitvoerconfiguratie startte, is het
  de poort die de webserver ervan volgens de Uitvoeren-console nam (*Tomcat started on port
  8081*), dus het bestand van een profiel, een `--server.port`-argument en een willekeurige poort
  (`server.port=0`) kloppen allemaal. Anders is het de poort die de app zou krijgen
  van de Spring Boot-uitvoerconfiguratie van het venster (de geselecteerde, anders de
  eerste): een `--server.port`-argument, een `-Dserver.port`-optie of een
  `SERVER_PORT`-variabele (een eigen, of een die de omgeving van Editora doorgeeft), anders de `server.port` van het project voor de
  profielen die hij activeert (zijn veld Profielen, een `--spring.profiles.active`-argument,
  een `-D`-optie of `SPRING_PROFILES_ACTIVE`; zonder een daarvan de
  `spring.profiles.active` van `application.properties` of `.yml`; zonder enig profiel
  `default`). Opgenomen profielen (`spring.profiles.include`, of hetzelfde
  argument, dezelfde optie of variabele) komen vóór de actieve, en elk profiel
  brengt de leden van zijn groep (`spring.profiles.group.<name>`) direct erna.
  Net als in Spring Boot wint het bestand `application-<profile>` van een profiel van `application`, wint het laatste
  profiel van het eerste, wint een bestand in `config/` van een bestand ernaast,
  wint `.properties` van YAML, en telt een document van een bestand met meerdere documenten alleen
  voor de profielen die zijn `spring.config.activate.on-profile` noemt. Een
  placeholder zoals `${PORT:8081}` wordt opgelost zoals Spring Boot dat zou doen: uit
  de argumenten, `-D`-opties en variabelen van de configuratie (of de
  omgeving die de app erft waar hij draait), dan uit de eigen properties van de
  configuratiebestanden, dan uit de standaardwaarde. Waar hij draait, bepaalt die
  omgeving: deze computer voor een lokaal project; de host van een extern
  project; en, voor een configuratie die op een deployment draait, de host van die
  deployment, alleen gelezen zolang er een verbinding mee open is (Editora
  logt nooit alleen hiervoor in, en gebruikt in plaats daarvan niet de variabelen van deze computer). 8080 als niets
  een poort instelt. Een `POST`, `PUT` of `PATCH`
  krijgt een JSON-body om in te vullen, en een padvariabele zoals `{id}` blijft staan zodat
  je die kunt vervangen.
- **Vernieuwen** (de pijl in de werkbalk), of **Spring Boot: structuur vernieuwen**
  (`springBoot.refresh`), vraagt de server opnieuw om het tabblad waarop je bent. Je hebt het zelden nodig: als je een Java-bestand opslaat, vraagt het
  venster het zelf opnieuw, en houdt het de boom zoals je hem achterliet (invouwing,
  selectie, scrollpositie) totdat de nieuwe structuur binnenkomt.

Het venster toont het project van het bestand dat je open hebt (een module, in een
build met meerdere modules), anders het project van het venster. Het start de
Spring Boot-server voor het project als die nog niet draait. In een build met meerdere modules bedient één
server, op de root van de build, elke module: het toolvenster, de
configuratiebestanden van de modules en hun Java-bestanden praten er allemaal mee. Een tweede venster op
hetzelfde project sluit aan bij die server, zoals het aansluit bij jdtls, in plaats van er nog een te starten;
de live notities van de draaiende app verschijnen in elk venster dat het bestand open heeft. Als het niet lukt, zegt het
waarom: het project is geen Spring Boot-project, de server is uitgeschakeld of niet
geïnstalleerd (met **Installeren**), of de map wordt niet vertrouwd.

## Op de Projectkaart

In een Spring Boot-project markeert de [Projectkaart](/docs/project-map-code#spring-beans-on-the-map)
de bestanden die Spring-beans declareren met een kleine groene stip, en de chip
**Spring** ervan markeert ze. Met **Dependencies van de selectie tonen** aan
kleurt het selecteren van een bestand ook de bestanden waaraan zijn beans zijn gekoppeld, en de bestanden
waarvan de beans het injecteren. Spring koppelt beans op type, dus een controller die
een `OrderService`-interface injecteert, wordt getoond als gebruiker van zijn `OrderServiceImpl`, zonder
import tussen de twee.

De kaart leest dit uit de index van de broncode van de Spring Boot-server, dus de
app hoeft niet te draaien. Hij vraagt het alleen aan een server die al draait voor het
project, zoals zodra een Java-bestand van het project open is, en vraagt het opnieuw telkens
als de index van het project bij de server verandert, zoals nadat je een
Java-bestand opslaat. Een geopend toolvenster Spring Boot toont dan ook de nieuwe structuur.
Terwijl de server draait maar het project nog niet heeft geïndexeerd, wordt de chip **Spring**
gedimd getoond en zegt hij dat hij op de index wacht.

## Voor agents: spring_beans, spring_mappings, spring_live

Drie alleen-lezen tools laten een agent Spring-vragen beantwoorden zonder
elk bestand te lezen. Het zijn zowel [MCP-tools](/docs/mcp) als tools van de
[Editora Agent](/docs/ai):

- **spring_beans** toont de beans van het project uit de index van de server: van elke
  bean het stereotype, het type en het bestand, wat hij injecteert en aan welke bean elke
  injectie is gekoppeld, de beans die hem injecteren, en zijn request mappings.
  Een injectie die aan geen enkele bean van het project is gekoppeld, is een `@Value`, een bean die Spring
  Boot zelf configureert, of een ontbrekende, wat de vraag "waarom wordt deze bean
  niet geïnjecteerd?" beantwoordt.
- **spring_mappings** toont de request mappings: methode, pad, handler en
  waar die staat. Het beantwoordt "welk endpoint handelt `/orders` af?".
- **spring_live** leest de request mappings, beannamen of
  omgeving van de draaiende app, zoals het [tabblad Draaiende app](#the-running-apps-live-data) doet. De
  waarden van properties zijn gemaskeerd zoals de actuator ze maskeert.

De eerste twee werken op het project van het actieve bestand, anders het project van het venster,
en starten de Spring Boot-server als die niet draait. Het eerste
antwoord kan een minuut duren terwijl de server het project indexeert.

## Omzetten tussen .properties en YAML

Met een `application.properties` geopend zet **Tools → Spring Boot → .properties
omzetten naar YAML**, of **Spring Boot: .properties omzetten naar
YAML** (`springBoot.propertiesToYaml`), het om naar `application.yml`, met
dezelfde instellingen: de tekst van het bestand wordt YAML en het bestand wordt hernoemd. **Spring
Boot: YAML omzetten naar .properties** (`springBoot.yamlToProperties`) doet het
omgekeerde. Elk wordt alleen aangeboden zolang een bestand van de soort waaruit het omzet
actief is. De omzetting is die van de Spring Boot-server, zoals in VS Code en Eclipse,
en het is één bewerking: **Ongedaan maken** draait haar terug.

- Commentaar overleeft de omzetting niet. Het nieuwe bestand begint met een commentaar dat
  dat zegt, en dat alles opsomt wat de omzetting verder moest wijzigen. Een voorbeeld: een
  sleutel die twee keer is ingesteld, wordt een lijst met beide waarden.
- Het bestand van een profiel houdt zijn naam: `application-dev.properties` wordt
  `application-dev.yml`.
- De omzetting stopt, en zegt dat, als er al een bestand met de nieuwe naam bestaat.

## Vertrouwen

Om het classpath te leren kennen, bouwt de server het Maven-model van het project, of het
Gradle-model, wat de Gradle-buildscripts uitvoert. In een map die je niet hebt
[vertrouwd](/docs/trusted-folders), blijft een Spring Boot-configuratiebestand op de
server van zijn gewone taal, en een Java-bestand alleen op jdtls, totdat je de
map vertrouwt (zie
[Servers die de build van een project laden](/docs/lsp#servers-that-load-a-projects-build)).

## Instellingen

**Instellingen → LSP → Spring Boot** zet de server aan of uit, en bevat zijn
opdracht. Uitzetten stuurt Spring Boot-configuratiebestanden terug naar de server
van hun gewone taal, en laat Java-bestanden alleen aan jdtls over.
