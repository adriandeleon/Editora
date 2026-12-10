---
title: Maven
description: "Het toolvenster Maven: wat de boom leest, profielen, modules, elk plug-in-goal, het menu Bouwen en de Uitvoer-console, nieuwe Maven-projecten en versies bijwerken."
source: 44eb6b318416
---

Onderdeel van [Buildtools](/docs/build-tools).

![Het toolvenster Maven naast een geopende pom.xml: een werkbalk, de buildroot gemarkeerd als Vertrouwd, een zoekveld, de Lifecycle-fasen van clean tot deploy, en de profielen van het project](/screenshots/docs/maven.png "Het toolvenster Maven toont de lifecycle-fasen en de profielen die de pom declareert.")

## Wat de boom leest

De boom wordt opgebouwd uit de dichtstbijzijnde `pom.xml`, **samengevoegd met de `<parent>`-keten
die ernaast op schijf wordt gevonden**, gevolgd via `<relativePath>` (de standaard
`../pom.xml` van Maven) zolang het bestand binnen het open project ligt en de
coördinaten ervan die zijn die het kind noemt. In de gebruikelijke indeling met meerdere modules worden de
profielen, plug-ins en `<pluginManagement>` één keer in de parent gedeclareerd, dus
draagt de boom van een module de profielen en plug-ins van zijn parent, krijgt een
`pluginManagement`-item een goalgroep met de titel *(beheerd)*, en wordt een plug-in-versie
die als `${property}` is geschreven opgelost via de samengevoegde properties, zodat
de goallijst wordt gelezen uit de versie die de build uitvoert. Het is geen
effectieve pom: er wordt niets uit een repository gelezen, en een parent die niet op
schijf onder het project staat, draagt niets bij.

Een gebonden execution met een eigen id draait als `prefix:goal@id`, dus een plug-in die
twee keer is gebonden, voert de execution uit die je hebt gekozen, niet beide. Een pom die niet kan worden geparseerd,
houdt de sectie **Lifecycle**, zodat `clean` of `compile` nog steeds draaien, en toont
de parseerfout onder de boom met een link **pom.xml openen**. **Uitvoeren** in de
mini-werkbalk is grijs totdat een taakrij is geselecteerd en zolang er een build draait.
In de [Eenvoudige UI-modus](/docs/workspace-layout#focus-modes) staan de build-tools uit, en
een buildopdracht meldt dat.

## Profielen

Elk `<profile>` is een schakelaar met **drie standen**. De eerste klik zet het aan
(`-Pid`); de tweede zet het uit, ook als Maven het zelf zou activeren
(`-P!id`); de derde laat het zoals de pom zegt. De rij van een profiel vermeldt waarom Maven
het zonder `-P` zou activeren: *actief tenzij een ander profiel dat is*
(`activeByDefault`), of de `<activation>`-voorwaarde ervan (`jdk [17,)`, `os linux`,
`property env.CI`, `file exists src/main/native`). Een profiel dat je
`~/.m2/settings.xml` onder `<activeProfiles>` vermeldt, wordt aangevinkt en
vergrendeld getoond: het staat aan, wat de opdrachtregel ook zegt. De boom en de
pop-up *Acties tonen* delen één set aangevinkte profielen per buildroot, en
elke taak van die root neemt ze mee.

## Projecten onder de root

Een project waarvan de buildbestanden een of twee mappen onder de root staan (een submap
`java/`, een repository met meerdere kleine builds) toont ze in een
sectie **Projecten** bovenaan de boom. Er een kiezen maakt het de buildroot
totdat je naar een bestand van een ander wisselt; het huidige is gemarkeerd met
*(huidig)*. Detectie gaat nooit hoger dan de map die je hebt geopend, dus een project
dat binnen een module is geopend, bouwt nooit de pom erboven.

## Elk goal dat een plug-in biedt

Een letterlijke lezing van `pom.xml` kan alleen een goal tonen dat binnen een expliciete
`<execution>` is geschreven. Een plug-in die is gedeclareerd voor **directe aanroep**, zoals
javafx-maven-plugin, spring-boot-maven-plugin of exec-maven-plugin, heeft alleen
`<configuration>` en geen executions, dus die lezing geeft hem geen rij, en
`javafx:run` zou alleen bereikbaar zijn door het te typen in *Aangepast uitvoeren…*.

Elke plug-in krijgt daarom een **samengevouwen sectie met elk goal dat hij biedt**,
gelezen uit de eigen descriptor van de plug-in, met de beschrijving van elk goal (zonder
Javadoc-opmaak) als tooltip. Omdat de goals uit de
descriptor komen en niet uit een ingebouwde tabel met bekende goals, dekt de sectie
alle plug-ins die in je pom staan. De tooltip van de groep noemt de versie
die hij heeft gelezen; als de pom geen versie vastlegt die Editora kan lezen, zegt hij dat de goals
die van de nieuwste geïnstalleerde versie zijn en dat de build mogelijk een andere uitvoert.

De platte sectie *Plug-ins* en deze groepen per plug-in overlappen bewust en
beantwoorden verschillende vragen: de platte is *wat deze build uitvoert* (met de
fase en het execution-id in de tooltip), een groep is *wat deze plug-in kan uitvoeren*.

Hij leest **alleen je lokale repository, nooit het netwerk**, dus een project openen
haalt nooit iets op en een plug-in die je niet hebt gedownload, draagt
niets bij. Resultaten worden gecachet, omdat de detectie opnieuw draait bij elke opslag en elke
tabbladwissel. Een goal van een plug-in die alleen binnen een profiel is gedeclareerd, wordt niet
getoond, ook niet als dat profiel is aangevinkt.

## Een module bouwen vanaf de reactor-root

In een project met meerdere modules begint het toolvenster Maven van een module met een
sectie **Reactor** met één schakelaar, *Bouwen vanaf \<root\> (-pl \<module\> -am)*.
Als die aan staat, draait elke taak vanaf de reactor-root als
`mvn -f <root>/pom.xml -pl <module> -am <task>`, zodat `compile` of `test` in een
module die afhangt van een zustermodule die zustermodule ook bouwt, in plaats van te mislukken met
"Could not find artifact" totdat de zustermodule is geïnstalleerd. De schakelaar wordt alleen aangeboden als de root-pom
de module vermeldt en de root binnen het open project ligt; een project op het hoogste niveau
heeft geen sectie Reactor.

## Aangepast uitvoeren… en Laatste opnieuw uitvoeren

**Aangepast uitvoeren…** (`maven.runCustom`) neemt een vrije goalreeks. De prompt
begint met de laatste reeks die je hebt uitgevoerd, aanhalingstekens groeperen een argument (`"a b"` is
er één), en hij zegt welke aangevinkte schakelaars (profielen, de reactorschakelaar) hij
*niet* toevoegt, zodat je ze typt als je ze wilt. Elk project bewaart een
**geschiedenis** van de reeksen die het heeft uitgevoerd, getoond als **Recent**-rijen bovenaan de
pop-up *Acties tonen*. **Laatste opnieuw uitvoeren** (`maven.rerunLast`) herhaalt de laatste
aanroep met dezelfde root, taak en schakelaars, en de statusregel noemt
de map waarin hij draait als dat niet die van het actieve bestand is.

## Het menu Bouwen en toetsen

Het submenu **Uitvoeren ▸ Bouwen** bevat *Acties tonen*, *Aangepaste goal(s) uitvoeren…*,
*Laatste opnieuw uitvoeren*, *Maven stoppen* en *pom.xml vernieuwen*, en daarna de toolvensters Maven en Uitvoer,
zodat ze zowel vanuit het menu als vanuit de strook en het
palet bereikbaar zijn.
**Laatste opnieuw uitvoeren** heeft in geen enkel sneltoetsenschema een standaardtoets. Het IntelliJ-sneltoetsenschema koppelt het
venster Uitvoer aan `Alt+Shift+B` (`⌥⇧B`), zoals IntelliJ IDEA doet; de andere
sneltoetsenschema's koppelen standaard niets, en elke `maven.*`-opdracht kan worden gekoppeld
in [Sneltoetsenschema's en sneltoetsen](/docs/keymaps).

## De Uitvoer-console

Het Maven-tabblad van de Uitvoer-console kleurt `[ERROR]`-, `[WARNING]`-,
`BUILD SUCCESS`- en `BUILD FAILURE`-regels onder elk editorthema (en, in elk tabblad, de
tijdstempel, het niveau, de thread, de logger, de uitzonderingen en de stackframes van een logregel), en een compiler-locatie
zoals `App.java:[5,18]` is een link die het bestand opent op die regel
en kolom, zoals stacktraceregels al deden. De kop heeft vier bedieningselementen
naast Stoppen en Wissen:

- **Zoeken** (het vergrootglas, of de zoeksneltoets van de editor terwijl de console de
  focus heeft) opent een zoekbalk boven de uitvoer. Elk resultaat wordt gemarkeerd zolang de
  balk open is, het huidige sterker, en uitvoer die intussen binnenkomt,
  wordt ook gemarkeerd en geteld.
- **Filter** (de trechter, of *Uitvoer: Filteren*, `buildOutput.filter`) toont alleen
  de regels van een niveau en hoger, of die overeenkomen met een patroon, zoals de
  [logviewer](/docs/log-viewer) een log filtert. Een stacktrace blijft bij zijn
  ERROR-regel, en nieuwe uitvoer wordt gefilterd zodra die binnenkomt.
- **Vorige run** bewaart de run vóór deze achter een schakelaar, zodat een mislukking
  kan worden vergeleken met de build ervoor zonder opnieuw uit te voeren; Wissen verwijdert die.
  De knoppen in de kop zijn ook opdrachten: *Uitvoer: Uitvoer wissen*
  (`buildOutput.clear`), *Uitvoer: Vorige uitvoering tonen* (`buildOutput.previousRun`)
  en *Uitvoer: Taak van Uitvoer stoppen* (`buildOutput.stop`).
- **Uitvoer opslaan…** schrijft de console naar een bestand (`maven-output.txt` wordt
  voorgesteld).
- **Stoppen** beëindigt de build, en de kop van de console, de statusbalk en Testresultaten
  tonen dan **Gestopt**, geen exitcode of "Uitvoeren mislukt".

Een taak starten terwijl een andere draait, vraagt **Stoppen en uitvoeren**: de nieuwe taak start
zodra de gestopte build is beëindigd. De console bewaart de nieuwste 200.000
tekens en meldt bovenaan wanneer oudere uitvoer is weggelaten.

## Het submenu Maven

Een submenu **Maven** verschijnt overal waar je een pom bij de hand hebt: op een `pom.xml` in het
rechtsklikmenu van de editor, en op een map of een `pom.xml`-rij in de projectboom.
Het bevat **Versies van dependencies en plug-ins bijwerken…**, **Acties tonen** en **Aangepaste goal(s) uitvoeren…**, en
elk werkt op de pom waarop het is geopend: klik met rechts op `moduleB/pom.xml` (of de
map ervan) en ze lezen, tonen en voeren die module uit, niet die waarin het actieve editortabblad
staat. Als die map niet die van het actieve tabblad is, noemt de statusregel hem.
*Laatste opnieuw uitvoeren* en *Maven stoppen* gelden voor het hele venster, dus ze staan niet in het submenu; het
palet en het toolvenster hebben ze wel. In het submenu laten de items
hun voorvoegsel "Maven:" weg, omdat het submenu dat al zegt.

Eén opbouwfunctie bedient alle drie de plekken, dus ze bieden altijd dezelfde acties.
Hij biedt niets als Maven uit staat, als er geen pom boven de map staat, of op
een bestand dat zelf geen `pom.xml` is.

## Nieuw Maven-project

**Maven: Nieuw Maven-project…** (`maven.newProject`) maakt een project aan vanuit een
archetype en opent het in een eigen venster. Het staat in het menu Bestand (**Nieuw project ▸
Nieuw Maven-project…**), in het submenu **Nieuw ▸** van de projectboom op een map, en in het palet, waar
**Maven: Nieuw Maven-project in map…** (`maven.newProjectHere`) eerst om de bovenliggende
map vraagt. Het voert je eigen Maven uit (de opdrachtoverschrijving, anders `mvn` in je
`PATH`), nooit een wrapper die in de doelmap wordt gevonden, en meldt het voordat de
wizard opent als er geen is. Die Maven draait op de **Standaard-JDK** die is gekozen
onder Buildtools, en tijdens het genereren opent het venster Uitvoer op een tabblad **Nieuw
project** en verschijnt er een achtergrondtaak in de statusbalk.

De archetypekiezer begint met een **samengestelde lijst van acht** die genereren en
bouwen op een actuele JDK: `maven-archetype-quickstart`, `-webapp`,
`-simple`, `-site` en `-plugin` (1.5) van Apache, `javafx-archetype-simple` en
`javafx-archetype-fxml` van OpenJFX, en `camel-archetype-java` van Apache Camel. Daaronder
neemt **Eigen archetype…** een `groupId:artifactId:version`, en haalt **Volledige
catalogus laden…** de catalogus van Maven Central op. Dat bestand is ongeveer 18 MB en bevat
elke gepubliceerde versie van elk archetype; Editora streamt het naar één rij per
archetype met de nieuwste versie (ongeveer 3.800 rijen) en cachet het resultaat onder
`~/.editora/cache/archetype-catalog.json` voor een dag, waarna de volgende keer laden
Central vraagt of het bestand is gewijzigd voordat het opnieuw wordt gedownload. Een ophaalpoging die
mislukt, valt terug op de gecachete rijen, of op de samengestelde lijst, met de fout
getoond. Elke rij luidt `groupId:artifactId:version — description`, typen
filtert op beide, en waar de catalogus een samengesteld archetype bevat, wint de
samengestelde versie. Een samengesteld archetype draait meteen; een dat je hebt getypt of geladen, is
code van derden, dus vraagt de wizard eerst voordat Maven het downloadt en uitvoert. De
vraag noemt de repository van het archetype; **Genereren** staat het één keer toe,
**Vertrouwen en genereren** slaat de vraag ook over voor dat archetype totdat
Editora wordt gesloten, en **Annuleren** keert terug naar het formulier met je velden behouden.
**Maven: URL van archetypecatalogus instellen…** (`maven.setArchetypeCatalogUrl`) laat
*Volledige catalogus laden…* ergens anders naar wijzen (alleen `https`).

Het formulier neemt daarna de naam, locatie en coördinaten. Het package wordt
afgeleid van de group- en artifact-id in kleine letters, zoals IntelliJ dat doet
(`my-app` wordt `my_app`). De statusregel onder het formulier zegt welk veld
**Maken** nog blokkeert, en zodra het formulier volledig is, zegt hij *\<folder\> wordt
gemaakt*, met een relatieve of `~`-locatie omgezet naar de map die ermee wordt bedoeld.
De map mag bestaan als hij leeg is; een map met bestanden erin wordt geweigerd. Een
samengevouwen sectie **Geavanceerd** neemt de project-`<url>`, de Java-release
(voor het quickstart-archetype wordt die doorgegeven als de eigen
`javaCompilerVersion` van het archetype) en de hieronder beschreven optie **Dependencies en plug-ins bijwerken
naar de nieuwste versies**. Zodra het archetype in je lokale
repository staat, toont een sectie **Archetype-properties** de properties die het
archetype declareert (een JavaFX- of JUnit-versie, bijvoorbeeld) met hun standaardwaarden; een
waarde die je leeg laat, houdt wat het archetype schrijft.

De gegenereerde `pom.xml` opent in het venster van het nieuwe project, en het project
krijgt een uitvoerconfiguratie voor zijn hoofdklasse waarvan de
[stap vóór het starten](/docs/run-debug#a-step-before-the-launch)
`maven:compile` is en waarvan de werkmap leeg is (de projectroot), zodat
de eerste Uitvoeren bouwt voordat het start. Een JavaFX-archetype krijgt geen uitvoerconfiguratie,
omdat de hoofdklasse ervan niet als gewoon classpath-programma
kan worden gestart; de statusregel zegt dat je het moet uitvoeren met `javafx:run`. Een project dat is gegenereerd
binnen een open aggregator, wordt toegevoegd aan de `<modules>` van die aggregator en blijft een
module ervan, in plaats van als tweede project te openen.

## De versies in een bestaand project bijwerken

**`maven.updateVersions`** controleert de dependencies en
plug-ins van de dichtstbijzijnde `pom.xml` tegen Maven Central en **toont wat er zou veranderen voordat er
iets wordt geschreven**. De opzoekingen draaien parallel onder een achtergrondtaak; ze stoppen bij
de eerste verbindingsfout (*Maven Central was niet bereikbaar.*), en
de opdracht opnieuw uitvoeren terwijl een controle loopt, annuleert de eerste. Het
dialoogvenster toont een **selectievakje per rij**, huidig → nieuwste, gegroepeerd onder
**Dependencies**, **BOM-imports**, **Plug-ins**, **Parent** en **Properties**;
een sprong van het eerste getal (JUnit 5 → 6) krijgt een label **major**, en een BOM-import
heeft een eigen groep omdat het ophogen ervan alles wat hij beheert opnieuw van een versie voorziet.
Vink de rijen uit die je niet wilt, of wijs het hele dialoogvenster af. Er wordt niets
geschreven totdat je accepteert.

De update wordt **via de open buffer als één bewerking** toegepast, dus één
`C-z` draait alles terug en de buffer blijft gewijzigd achter zodat je hem kunt opslaan.
Alleen een pom die niet open is, wordt naar schijf geschreven.

Er gelden drie beperkingen:

- De `<release>`-markering van Maven Central wordt **niet vertrouwd**. Die betekent "nieuwste
  gepubliceerde niet-snapshot", wat voor `maven-surefire-plugin` jarenlang een
  milestone was; in plaats daarvan wordt de volledige versielijst gefilterd op stabiliteit.
- Een versie wordt **nooit teruggezet**, wat een onbewaakt instellen-op-nieuwste
  zou doen met een pom die bewust is vastgezet. Versies worden geordend volgens de eigen
  regels van Maven (een port van zijn `ComparableVersion`), niet als semver, dus een getal wint van een
  qualifier en `guava 33.0.0-jre` wordt nooit "bijgewerkt" naar `r09`; een kandidaat waarvan
  het eerste getal lager is dan het huidige, wordt ook nooit aangeboden.
- Een **versie via een property** (`${junit.version}`) wordt nooit ter plekke herschreven,
  en een bereik (`[2.0,3.0)`) of `LATEST` / `RELEASE` ook niet. Als de
  property in deze pom is gedeclareerd en **alleen vanuit `<version>`-elementen**
  wordt gebruikt, biedt het dialoogvenster de property zelf aan onder **Properties**, zodat
  de moderne manier van vastzetten is gedekt. Een property die ook elders wordt gebruikt (een
  plug-inconfiguratie, een resourcefilter), blijft ongemoeid, net als een naam die de
  eigen `<properties>` van de pom niet declareren, zoals `${project.version}`.

De voettekst van het dialoogvenster telt wat niet is gecontroleerd en waarom: *3 versies zijn niet
gecontroleerd: 2 via property, 1 geërfd*. Een dependency of plug-in zonder
eigen `<version>` is *geërfd*: de versie ervan komt uit een parent of een
BOM, en er een schrijven zou veranderen hoe hij wordt opgelost. In een module biedt het dialoogvenster
de **versie van de parent** als rij aan en een knop **De parent-pom.xml controleren**
die dezelfde controle uitvoert op de parent die via `<relativePath>` wordt gevonden.
Een pom die zelf niets vastlegt, meldt dat met dezelfde twee aantallen. Elk
artefact wordt onafhankelijk opgelost, dus één coördinaat die ontbreekt op Central,
laat die versie ongemoeid in plaats van de rest te laten mislukken.

Dezelfde optie wordt vooraf aangeboden bij
[het genereren van een nieuw project](#new-maven-project): **Dependencies en plug-ins bijwerken
naar de nieuwste versies** in de wizard lost beide op via hetzelfde
Maven Central-pad en stabiliteitsfilter, zodat een gloednieuw project nooit
begint op een milestone of bèta, en de status meldt beide aantallen (*Versies
bijgewerkt: 3 dependencies, 2 plug-ins*).
