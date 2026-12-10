---
title: Java
description: "De Java-taalserver en zijn refactorings, Java-projecten, en Java debuggen: hot code replace, threads, en debuggen via Maven of Gradle."
source: 189317ad4854
---

Java krijgt code-intelligentie van Eclipse JDT LS (`jdtls`), voert een compact bronbestand, een programma uit één bestand of elke hoofdklasse uit vanuit de marge, en debugt met de Java-debugadapter. Wat alle talen gemeen hebben, staat op de pagina's over [taalservers](/docs/lsp), [uitvoeren](/docs/run-debug) en [debuggen](/docs/debugging); deze pagina gaat over wat eigen is aan Java.

## Taalserver

<a id="the-java-server-and-your-project"></a>

- **Niet-vertrouwde mappen.** In een map die je niet hebt vertrouwd, start jdtls
  zonder de Maven- of Gradle-build van het project, en het bestand meldt dat met
  **Map vertrouwen**; zie
  [Servers die de build van een project laden](/docs/lsp#servers-that-load-a-projects-build).
- **Welke jdtls.** Installeren haalt jdtls **1.63.0** op. [Doctor](/docs/doctor)
  noemt de geïnstalleerde versie en waarschuwt als die ouder is, met een knop
  [Bijwerken…](/docs/doctor#update-for-servers-older-than-editoras)
  die 1.63.0 installeert en de server daarop opnieuw start.
- **Welke JDK.** jdtls zelf heeft een recente Java nodig (25 voor jdtls 1.63, gelezen uit
  de geïnstalleerde jdtls), en krijgt er een die Editora vindt, ook als `JAVA_HOME`
  ouder is; als er geen is, meldt hij dat, en de jdtls-rij van Doctor noemt de Java
  waarop hij draait en de versie daarvan. Van twee JDK's van dezelfde versie krijgt een project
  die met de bronnen, zodat parameternamen en documentatie van de JDK zichtbaar zijn; als geen JDK van die
  versie ze heeft, zegt Doctor welk pakket ze toevoegt, op basis van de JDK waarmee de build
  compileert (de `<release>` van de compiler-plug-in, een parent-pom, een Gradle-toolchain
  of versiecatalogus). De
  standaard-JDK voor je projecten, waarop ook Gradle draait, is Instellingen → Buildtools
  → Standaard-JDK, anders de JDK van de `java` op je `PATH`, anders
  `JAVA_HOME`, anders de nieuwste geïnstalleerde JDK. Het is de JDK waarop een Java-bestand zonder
  buildtool draait, dus jdtls bouwt een los bestand of een gewone map voor de
  Java die het uitvoert, en een JDK-klasse die je tijdens het debuggen opent, toont de
  broncode van die JDK. Een gewijzigde standaard-JDK bereikt een draaiende jdtls meteen; alleen de Java
  waarop jdtls zelf draait, wacht op **LSP: Server opnieuw starten…** (of een herstart van alle
  servers). De Gradle-daemons
  die jdtls voor zijn imports start, stoppen na 10 minuten zonder werk.
- **Bibliotheekbronnen.** Een klasse uit een Maven-bibliotheek die je opent (met Ga naar definitie,
  bijvoorbeeld) krijgt haar bronnen als een repository ze heeft: het tabblad toont de echte code,
  met de parameternamen en Javadoc. Een klasse zonder bronnen wordt
  gedecompileerd getoond, en haar tabblad meldt dat met twee knoppen: **Bronnen downloaden** zoekt in
  je lokale repository en op Maven Central (waarvan het de zoekfunctie kan bevragen met de
  checksum van de jar), en **Bronnen kiezen…** koppelt een `-sources.jar` of
  zip van schijf, voor een jar in `lib/` of een artefact dat alleen lokaal is geïnstalleerd. Het
  palet heeft beide als **LSP: Bibliotheekbronnen downloaden**
  (`lsp.downloadLibrarySources`) en **LSP: Bibliotheekbronnen kiezen…**
  (`lsp.attachLibrarySources`). De bronnen van een Gradle-bibliotheek komen uit de build,
  en een JDK-klasse zonder bronnen is een JDK zonder `src.zip` (zie Welke JDK
  hierboven). Zodra een bibliotheek haar bronnen heeft, tonen alle open tabbladen ervan ze
  meteen. Om de bronnen van elke dependency vooraf op te halen, zet je Instellingen → LSP →
  **Bibliotheekbronnen downloaden wanneer een Java-project wordt geïmporteerd** aan (standaard uit;
  alleen Maven), of voer je **Beeld: Bibliotheekbronnen downloaden bij import in-/uitschakelen** uit
  (`view.toggleJavaDownloadSources`). Het geldt bij de volgende import; **LSP: Java-werkruimte opschonen
  en opnieuw starten** past het nu toe. De eerste keer dat een Maven-project importeert
  terwijl het uit staat, biedt een Java-bestand ervan het één keer aan (aanvulling toont `arg0` voor de
  parameters van een bibliotheekmethode totdat de bronnen er zijn): **Bronnen downloaden**
  zet het aan en importeert het project opnieuw; **Niet nu** laat het uit.
- **Een mislukte import zegt waarom.** Als jdtls het project niet kan importeren, noemt de
  statusbalk de reden, zegt elk van de open bestanden **Niet gecontroleerd**, en toont Problemen
  de eigen fouten van het buildbestand. Dat geldt voor een Gradle-build die niet draait
  (een settings-bestand dat een map die niet bestaat met `include` opneemt, bijvoorbeeld), een pom die
  niet te parsen is, en een pom waarvan Maven geen model kan bouwen: een dependency zonder
  `<version>`, een parent die het niet kan resolven. Een fout die bij één module of
  map hoort, wordt daarbij genoemd, zoals **jdtls (app): the project did not import**, en
  de rest van het project blijft gecontroleerd. Een module met
  `<packaging>pom</packaging>` die Java-bronnen bevat, meldt dat Maven er geen van
  compileert. Herstel het buildbestand en sla het op, of voer **Projectconfiguratie opnieuw laden** uit:
  het project importeert opnieuw, na een modelfout in een pom met een opgeschoonde werkruimte,
  en een oplossing die binnenkomt via `git pull` of een andere editor doet hetzelfde. Een project
  dat importeert met buildproblemen (een Maven- of Gradle-dependency die niet
  te vinden is) wordt geladen en gecontroleerd, en Problemen toont ze. Een bestand dat de build
  bewust weglaat (een genest voorbeeldproject, `buildSrc`, een uitgesloten bron)
  laat een gezond project er niet kapot uitzien.
- **Je projectmap blijft schoon.** jdtls bewaart Eclipse's `.project`,
  `.classpath` en `.settings/` in zijn eigen werkruimte, niet in je project.
- **Buildbestanden synchroniseren bij opslaan.** Een wijziging in `pom.xml` of `build.gradle` bereikt
  het classpath zodra je het opslaat, ook die van een module in een map die je nooit hebt uitgeklapt,
  en dat geldt ook voor een wijziging buiten Editora (een `git pull`, een branchwissel).
- **Eén server per build.** Bestanden van de modules van één Maven-reactor of Gradle-build
  delen een server, ook zonder geopend project. Een gewone map met `.java`-bestanden
  met packages, en zonder buildbestand, krijgt de juiste bronmap zodra
  er een bestand opengaat. Java-bestanden houden hun server tot 50.000 regels.
- **De eigen codestijl van het project.** De importinstellingen van IntelliJ in de
  `.editorconfig` van het project (`ij_java_imports_layout`,
  `ij_java_class_count_to_use_import_on_demand`,
  `ij_java_names_count_to_use_import_on_demand`) bepalen de importvolgorde en wanneer
  imports `*` worden. Het Eclipse-formatterprofiel waarmee je build opmaakt
  (Spotless' `<eclipse><file>` of `eclipse().configFile(…)`, anders
  `eclipse-formatter.xml` in de hoofdmap van het project) is wat Document opmaken gebruikt.
  Het profiel bewerken of verwijderen werkt zonder de server opnieuw te starten,
  ook voor een profiel in Eclipse's `.settings` of een `config`-map, en een
  profiel dat werd verwijderd terwijl Editora gesloten was, maakt niet meer op de oude manier op. Een
  project dat al een Eclipse-map `.settings` heeft, krijgt de compilerinstellingen van jdtls
  erin geschreven (een gecommitte `org.eclipse.jdt.core.prefs` verandert);
  een project zonder zo'n map krijgt niets.
- **Lombok.** Voor een project waarvan de build Lombok declareert, draait jdtls met Lombok als
  agent, met de nieuwste Lombok-jar die al in je lokale Maven- of Gradle-cache staat,
  zodat de leden die Lombok genereert, gezien worden. Als er nog geen is gedownload,
  biedt Editora aan Lombok van Maven Central te downloaden en start het de
  server ermee opnieuw.
- **Null-analyse.** In een project met JSpecify-, `javax.annotation`-, Spring- of
  Eclipse-null-annotaties controleert jdtls het gebruik van `@Nullable` en `@NonNull`:
  het dereferencen van een `@Nullable`, of null teruggeven waar `@NonNull` is
  gedeclareerd. Het blijft stil over code die het project zelf niet annoteert: een
  waarde uit de JDK of een bibliotheek is geen "unchecked conversion", en
  het overschrijven van een niet-geannoteerde bibliotheekmethode (`Application.start(Stage)`) in een
  `@NullMarked`-package is geen "illegal redefinition", net als bij NullAway.
- **Een frisse start.** **LSP: Java-werkruimte opschonen en opnieuw starten**
  (`lsp.cleanJavaWorkspace`) verwijdert de jdtls-index van het project en het
  classpath dat hij had uitgezocht, en importeert het project dan opnieuw: de remedie voor een verouderde
  of beschadigde index.

![Shelf.java met de cursor op een regel waarvan het type fout is en de lijst met codeacties open bij de cursor: twee rijen Repareren, Change type of label to double en Change type of total to String, dan een rij Hulp, Add final modifier for label, elk in woorden gelabeld](/screenshots/docs/lsp-code-actions.png "Codeacties openen bij de cursor: eerst oplossingen, dan hulpacties en refactorings.")

### Java-refactorings die een vraag stellen

Drie refactorings in het menu Codeacties hebben meer nodig dan de cursorpositie,
dus elk ervan vraagt iets voordat het wordt uitgevoerd. Ze hebben de Java-taalserver nodig.

**Verplaatsen** hangt af van waar de cursor op staat:

| Op | Verplaatst het naar |
| --- | --- |
| Een klasse | een ander package, gekozen uit een lijst |
| Een geneste klasse | een eigen nieuw bestand, of een andere klasse |
| Een statisch lid | een andere klasse |
| Een instantiemethode | een van haar parameters of velden |

Het verplaatsen van een klasse toont de packages van haar eigen bronmappen (een klasse in de
main-code: alleen de main-packages), en eindigt met **Nieuw pakket…**: typ een package dat nog niet bestaat en de map ervan
wordt aangemaakt onder de huidige bronmap. Een Move Instance Method waarbij jdtls
problemen vindt, toont die eerst en verplaatst alleen als je doorgaat.

**Interface extraheren** (Extract Interface) toont de methoden van de klasse als een lijst met selectievakjes, en vraagt dan
naar de naam van de interface en het package ervan.

**Signatuur wijzigen** toont de signatuur van de methode als één regel tekst om te
bewerken:

```java
public String greet(Helper helper, int n)
```

In die regel kun je de methode hernoemen, de zichtbaarheid of het returntype wijzigen,
en parameters herordenen, hernoemen, een ander type geven of verwijderen. Om een parameter **toe te voegen**, schrijf je
hem als `type name = value`; de waarde is wat bestaande aanroepen ervoor doorgeven:

```java
public String greet(Helper helper, int n, boolean loud = false)
```

Een regel die niet als methodesignatuur te lezen is, wordt geweigerd en er
verandert niets. Als Signatuur wijzigen of Verplaatsen andere bestanden wijzigt, worden die
eerst getoond, aangevinkt, zoals bij [hernoemen](/docs/lsp-editing#rename-preview), en een bestand dat je uitvinkt, blijft
ongemoeid.

### Hulpacties alleen voor Java

**Geplakte code importeert zichzelf.** Plak een fragment in een Java-bestand en de server
wordt gevraagd welke imports de geplakte tekst nodig heeft; ze worden voor je toegevoegd, en alleen
voor namen die de geplakte tekst gebruikt. Alleen de
taalserver kan dit, omdat het de typeresolver nodig heeft. Een antwoord dat
een race met je typen verloor, wordt weggegooid in plaats van toegepast op tekst waarvoor het niet
berekend is. In het Emacs-sneltoetsenschema krijgen een yank (`C-y`) en elke `M-y` de imports
die hun tekst nodig heeft, elk item van de kill ring met het bestand waaruit het werd geknipt, en `M-y`
blijft werken nadat die imports zijn toegevoegd.

**Plakken in een string escapet de tekst.** Geplakt tussen de aanhalingstekens van een Java-string
wordt `C:\temp "x"` tot `C:\\temp \"x\"`, en geplakte regels worden
aaneengeschakelde strings, elk eindigend op `\n`. Tekst die gekopieerd is van binnen een stringliteral
wordt geplakt zoals hij is, al ge-escapet. In een text block worden alleen backslashes (en een
`"""`) ge-escapet, en in een char-literal de backslash en het aanhalingsteken. Eén keer Ongedaan maken
draait het plakken terug.

**Slimme plaatsing van puntkomma.** Een `;` die je halverwege een expressie typt, komt
aan het eind van de statement: `compute(1, 2|)` wordt `compute(1, 2);|`. De
puntkomma wordt nooit tegengehouden in afwachting van de server, omdat een
toetsaanslag dan op een rondreis zou moeten wachten. Hij komt waar je hem typte en verplaatst zich daarna
als de server het oneens is, als één ongedaan-maakstap. Als je doortypt (het zeer
gebruikelijke `;` gevolgd door Enter), is het document al voorbij het antwoord, dus de
correctie wordt overgeslagen in plaats van te laat toegepast.

Beide hebben een draaiende Java-taalserver nodig. Imports bij geplakte code staan **standaard
aan**; slimme plaatsing van puntkomma staat **standaard uit**. Schakel elk ervan om in
Instellingen → Code-aanvulling, of met `view.togglePasteImports` en
`view.toggleSmartSemicolon`.

**Opnieuw inspringen tijdens typen** doet hetzelfde bij `;`, `}` en Enter. Het gaat alleen om
inspringing, nooit om het opnieuw opmaken van de regel onder je handen, en de lokale automatische inspringing werkt nog steeds
eerst, dus niets voelt trager en de server corrigeert alleen de gevallen die de
heuristiek fout heeft. Standaard uit: zet het aan in Instellingen → Code-aanvulling of
met `view.toggleOnTypeFormatting`.

**Een Javadoc voor de declaratie eronder.** Als je `/**` boven een methode of klasse typt,
wordt het commentaar gesloten en wordt het sjabloon **Javadoc comment** van de server aangeboden, met
`@param`, `@return` en `@throws` voor die declaratie. Druk je in plaats daarvan op Enter,
dan wordt het commentaar zoals gewoonlijk gesplitst.

**Imports ordenen en opmaken bij opslaan.** **Imports ordenen bij opslaan (Java)** en
**Opmaken bij opslaan (Java)** in Instellingen → Code-aanvulling → Functies van de
taalserver ruimen een Java-bestand op nadat je het opslaat, en slaan het opnieuw op als dat
iets veranderde, zoals de Actions on Save van IntelliJ. Beide staan standaard uit. Automatisch opslaan
voert ze nooit uit, omdat het ordenen van imports tijdens het typen een import zou verwijderen die je
net hebt toegevoegd, en een dubbelzinnige import wordt weggelaten in plaats van dat ernaar wordt gevraagd. Terwijl
Imports organiseren je vraagt welke klasse je wilt importeren, voert opslaan geen van beide uit,
zodat je antwoord nog steeds geldt.

**Opschoonacties.** **Code → Bestand opschonen** past de opschoonacties van jdtls toe die je aanvinkt
onder **Java-opschoonacties → Kiezen…** op dezelfde instellingenpagina: `@Override`
en `@Deprecated` toevoegen, overbodige modifiers en `super()`-aanroepen verwijderen,
leden kwalificeren, `final` toevoegen, pattern matching voor `instanceof` gebruiken, switch-expressies,
lambda's, try-with-resources en text blocks, en meer (19 in totaal). De eerste
vier staan standaard aan; de andere herschrijven code, dus die kies je zelf.
**Opschonen bij opslaan (Java)** voert ze uit na een expliciete opslag, vóór Imports
organiseren en Opmaken.

## Uitvoeren

**Bestand uitvoeren** (`file.run`: `C-c r` in het Emacs-sneltoetsenschema, Ctrl+Shift+B (⌘⇧B op macOS) in VS Code) voert een compact bronbestand
uit, een programma uit één bestand (`java File.java`) of een `java --source`-shebangscript.
In een Maven- of Gradle-project krijgt elke `main` een ▶ in de marge en
draait die met het classpath van het project. Een JavaFX-applicatie draait ook: haar JavaFX-jars
gaan op het modulepad met `--add-modules`, zoals `javafx:run` ze plaatst,
tenzij de VM-opties van de configuratie al `--module-path` of
`--add-modules` instellen. Uitvoeren en Debuggen doen dit allebei. Met JavaFX 24 of later
krijgen de JavaFX-modules die native code laden ook `--enable-native-access`, zodat
JDK 24 en later niet bij elke uitvoering een waarschuwing "restricted method" tonen. Zie
[Bestanden uitvoeren](/docs/run-debug#running-files) en
[De hoofdklasse van een project uitvoeren](/docs/run-debug#running-a-projects-main-class).

## Tests

JUnit-tests in een Maven- of Gradle-project krijgen een ▶ in de marge bij elke test
en testklasse. **Test bij cursor uitvoeren** (`test.runAtCaret`) voert de test uit waarin de
cursor staat, via de buildtool, en de resultaten vullen Testresultaten; zie de
[testrunner](/docs/test-runner). Tests die containers starten met Testcontainers,
draaien op dezelfde manier, met Docker of Podman; zie
[Testcontainers](/docs/test-runner#testcontainers).

![Het toolvenster Testresultaten na een Maven-run: 9 van 9 tests geslaagd met een volle groene balk en 2,0 s, een filterveld, de boom met de methoden van ShelfTest, elk afgevinkt met zijn tijd, en rechts de samenvatting van de run: 9 geslaagd, 0 mislukt, 0 overgeslagen](/screenshots/docs/test-results.png "Testresultaten na een Maven-testrun: aantallen in de kop, elke test in de boom.")

## Debuggen

Compacte `.java`-bronnen en Java-shebangbestanden zonder extensie met `--source 25+` kunnen
worden gedebugd met breakpoints, stappen en lokale variabelen. Editora koppelt
breakpoints en stackframes aan het oorspronkelijke bestand en verwijdert de tijdelijke
gecompileerde bestanden na de sessie. Java debuggen heeft de Java-taalserver
en de hieronder beschreven debugadapter nodig. In een map die je niet hebt
[vertrouwd](/docs/trusted-folders), draait de Java-taalserver
zonder de Maven- of Gradle-build van het project, dus vertrouw de map voordat je
de code van een project debugt.

JUnit-tests debug je via hun margepictogram, met *Test bij cursor debuggen*, of
met Debuggen in het testbestand (zie [Een Java-sessie starten](#starting-a-java-session)),
ook tests in `@Nested`-klassen; zie de
[testrunner](/docs/test-runner).

### Een Java-sessie starten

**Debuggen** op een Java-bestand debugt de eigen `main` van dat bestand. Als het bestand geen
`main` heeft en de map ervan één hoofdklasse heeft, voert Debuggen die klasse uit, en de
Debug-console zegt welk programma draait. De Debuggen-▶ in de marge en Debuggen op een bestand
gebruiken de opgeslagen [uitvoerconfiguratie](/docs/run-debug#run-configurations) die dezelfde
klasse noemt, zodat de argumenten, VM-opties, omgeving, werkmap en JDK ervan
gelden, net als bij Uitvoeren ▶. Vóór een Java-start slaat Editora elk niet-opgeslagen
Java-bestand van het project op.

In een JUnit-testbestand van een Maven- of Gradle-project debugt Debuggen de test bij de
cursor, of de hele klasse als de cursor buiten een test staat, zoals Test debuggen
doet. De cursor op de annotaties van een test, zoals `@Test`, telt als in die
test. Een bestand met een eigen `main` wordt in plaats daarvan als programma gestart.

In een Maven- of Gradle-project bouwt Debuggen eerst, zodat het programma de code draait
die je ziet. Debuggen op een bestand bouwt het project met de Java-taalserver: als
die build compileerfouten vindt, wordt er niets gestart, toont de Debug-console
de fouten als links naar hun regels (met paden relatief aan het project), geeft de
statusbalk hun aantal, en toont het venster Debuggen "Niet gestart: de
build is mislukt". Als het project niet kon worden geïmporteerd, zegt de console dat
in plaats daarvan; als de fouten een Java-versie noemen, kies dan een andere standaard-JDK in
**Instellingen → Buildtools**. Als de build niet kan draaien, start het programma toch,
en waarschuwt de console je als een classbestand ontbreekt of ouder is dan de
bron ervan.

*Main-klasse debuggen* en Debuggen op een opgeslagen configuratie compileren met de buildtool
als **Bouwen vóór Uitvoeren en Debuggen** aan staat (de standaard): Maven `compile`,
of `test-compile` voor een klasse onder `src/test`; Gradle `compileJava` of
`compileTestJava`. De build draait in de Debug-console, via dezelfde Maven
of Gradle die de takenboom gebruikt, en een mislukte build breekt de start af.
Met de instelling uit bouwen ze met de Java-taalserver, zoals Debuggen op een bestand doet.
In een Gradle-project bouwt de Java-taalserver ook na Gradle, omdat
het programma draait vanuit de classbestanden die hij schrijft, zodat het programma de code draait
die je hebt bewerkt. De Gradle-daemon die deze build start, stopt na 10 minuten
zonder werk. Stoppen tijdens een van beide builds annuleert de start. Een uitvoerconfiguratie
met een [stap vóór de start](/docs/run-debug#a-step-before-the-launch) gebruikt die stap in plaats daarvan als
build. De stap van een Java-configuratie draait in de hoofdmap van het project, wat de
werkmap van de configuratie ook is.

Een klasse met een `package`-regel in een map zonder `pom.xml` of Gradle-build
kan ook worden gedebugd, en zo'n klasse heeft **Bestand debuggen** in het
contextmenu van de editor. In een projectvenster voor zo'n map werken *Main-klasse debuggen* en
Debuggen op een opgeslagen Java-configuratie, en draait het programma in de hoofdmap
van het project.

Een los `.java`-bestand, of een projectmap zonder Maven of Gradle, wordt vóór elke
Debuggen gebouwd door de Java-taalserver, zodat het programma altijd de
code draait die je hebt opgeslagen. Als die build fouten meldt of niet kan draaien (een map met
meerdere packages kan meer zijn dan de taalserver zonder
buildtool uitzoekt), compileert Editora het bestand met `javac` vanuit de bronhoofdmap die de
`package`-regel noemt. `javac` compileert alleen de code die het programma gebruikt, dus alleen
fouten daar stoppen de start, getoond in de Debug-console zoals in een Maven-project;
een kapot bestand dat het programma nooit gebruikt, of een JUnit-test zonder JUnit,
niet. Code die niet compileert, draait nooit. De stap vóór de start van een configuratie
draait eerst, en de build daarna. Het programma draait op de
standaard-JDK, anders op de `java` op je `PATH` (zie
[Onder welke runtime een programma draait](/docs/run-debug#which-runtime-a-program-runs-under)).
Als de map van de standaard-JDK niet meer bestaat, zegt de Debug-console dat en
voert de `java` op je `PATH` het programma uit. Een compact bronbestand wordt altijd
gecompileerd door `javac`.

Terwijl de taalserver vóór een start bouwt, toont het venster Debuggen
*Bouwen…* vanaf het moment dat je op Debuggen drukt, en Stoppen annuleert de start.

**Starten / Hervatten** (en de groene ▶ van het venster Debuggen), **Bestand debuggen** in het
contextmenu van de editor en Test debuggen doen één controle voordat ze starten.
Starten / Hervatten op een gepauzeerde sessie hervat die. Voor een ander bestand wordt een sessie
die gepauzeerd is, draait of nog start (bouwen, compileren, wachten tot een
test start, of wachten tot jij een hoofdklasse kiest) alleen vervangen
nadat je akkoord gaat, bijvoorbeeld met *Main.java is gepauzeerd in de debugger. Stoppen
en in plaats daarvan App.java debuggen?* Voor hetzelfde bestand zegt de statusbalk dat het
al wordt gedebugd en of het draait, gepauzeerd is of nog start. Esc
in de keuzelijst voor de hoofdklasse annuleert de start.

**Debuggen: Koppelen aan draaiend programma…** (`debug.attach`) op een Java-bestand koppelt
aan een JVM die op een debugger wacht. De eerste keer in een project vraagt het om de
`host:port`, met `localhost:5005` als voorstel. Daarna toont het de adressen waaraan dit
project koppelde, hoogstens acht en het recentste eerst, dan **Een ander
adres…**, dat om een adres vraagt met het recentste als voorstel, en als laatste
**Een programma op deze machine…**, dat
[Aan proces koppelen](/docs/debugging-sessions#attach-to-process) opent. De lijst wordt
bij het project bewaard, dus hij is er nog na een herstart. Als er niets luistert op het
adres, toont de Debug-console de optie `-agentlib:jdwp` die een JVM start
die erop luistert.

**Debuggen: Opnieuw koppelen** (`debug.reattach`, `C-c C-d S-a`) koppelt opnieuw aan het
adres waaraan dit project het laatst koppelde, zonder te vragen. Vóór de eerste koppeling
zegt de statusbalk dat je Koppelen aan draaiend programma moet gebruiken. Opnieuw koppelen staat in
**Uitvoeren ▸ Starten en koppelen**.

Als Java debuggen niet kan starten, noemt de statusbalk het ontbrekende
onderdeel: LSP staat uit, de Java-taalserver is uitgeschakeld, of jdtls of
java-debug is niet gevonden. De Java-kaart van **Instellingen → Debugging** heeft een
knop **Installeren…** voor wat ontbreekt.

### Stap voor stap door Java-code

Stap in slaat JDK-klassen (`java.*`, `javax.*`, `jdk.*`, `sun.*`, `com.sun.*`
en nog een paar) en synthetische methoden over, en de variabelen van een stackframe omvatten de
statische velden van de klasse. Je kunt elk van beide uitzetten op de Java-kaart van
**Instellingen → Debugging**: **Stap in slaat JDK-klassen en synthetische methoden over**
en **Statische velden tonen in Variabelen**. Om Stap in ook over je eigen klassen of
die van een bibliotheek te laten gaan, voeg je ze toe aan [Niet instappen](/docs/debugging-values#dont-step-into).

Als je toch in JDK- of bibliotheekcode stapt, of op zo'n stackframe klikt in de
aanroepstack, opent de broncode ervan in een alleen-lezen tabblad. Een stop bij een breakpoint, een
Pauzeren of een uitzondering selecteert nog steeds het dichtstbijzijnde stackframe van je eigen code.

**Debuggen: Slim instappen…** (`C-c C-d s`, ook in Uitvoeren ▸ Stappen) toont de
aanroepen op de huidige regel in de volgorde waarin ze worden uitgevoerd, bijvoorbeeld `twice(1)`,
`twice(2)` en `add(twice(1), twice(2))`. Kies er een om erin te stappen. Op een regel
met één aanroep stapt het er direct in. De lijst sluit als het programma
verder draait.

**Debuggen: Stackframe herstarten** (`C-c C-d f`, het contextmenu van de aanroepstack, of
Uitvoeren ▸ Stappen) voert de methode van het geselecteerde stackframe opnieuw uit vanaf de eerste regel
en pauzeert daar. Het is uitgegrijsd op het onderste stackframe.

Als de verbinding met de debugger verloren gaat, beëindigt Editora het programma meteen en
meldt dat in de Debug-console en de statusbalk.

![Shelf.java gepauzeerd op regel 52 in checkout, met total, subtotal en item.name() vastgezet op regel 54, de sluitaccolade van de lus, die ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook" toont, en daaronder het venster Debuggen met de aanroepstack en Variabelen](/screenshots/docs/debug-pinned-values.png "Drie waarden vastgezet op één regel, geëvalueerd bij de stop.")

### Threads in een Java-programma

**Pauzeren** stopt het hele Java-programma: elke thread wordt onderbroken, niet alleen
die op het scherm. **Hervatten** na Pauzeren hervat elke thread. Een stap tussen
die twee voert alleen de thread uit waarin je stapt, en het volgende Hervatten hervat ze nog steeds
allemaal.

Standaard stopt een breakpoint, een uitzondering of een stap alleen de thread die
erop stuitte, en blijven de andere threads van het programma draaien. Om ze allemaal te stoppen, zet je
**Alle threads onderbreken wanneer er een stopt** aan op de Java-kaart van **Instellingen →
Debugging** (standaard uit). Hervatten hervat dan elke thread. De instelling
gaat in bij de volgende debugsessie.

Om één thread te pauzeren of te hervatten en de andere te laten zoals ze zijn, gebruik je de
[weergave Threads](/docs/debugging-threads#threads-view).

### Bewerken tijdens een sessie

Het draaiende programma houdt de code waarmee het werd gestart. Als je tijdens een sessie een bestand bewerkt,
stemt Editora breakpoints en de gestopte regel af op de code
die het programma draait, zodat ze op de juiste regels blijven. Bij een stop in een bewerkt bestand
zegt de statusbalk dat het programma nog de code draait waarmee het startte. Een
breakpoint op een regel die je ter plekke wijzigt, opnieuw laat inspringen of in een blok plaatst (zoals
een `if`), blijft werken en daar stoppen; als je een regel in tweeën splitst, blijft het
breakpoint op de eerste helft. Een breakpoint op een regel die je tijdens
de sessie toevoegde, blijft bewaard, en de hover ervan zegt dat het pas in de volgende
sessie werkt. Om de nieuwe code uit te voeren, herstart je de sessie, of laat je
[hot code replace](#hot-code-replace) een wijziging in een methodebody laden.

### Hot code replace

Tijdens een Java-sessie laadt het opslaan van een `.java`-bestand de wijziging in het draaiende
programma zonder het opnieuw te starten. Editora bouwt het project met de Java-taalserver
en stuurt de gewijzigde klassen naar het programma. De Debug-console
en de statusbalk zeggen welke klassen zijn vervangen, of waarom er niets
werd vervangen:

- het project heeft compileerfouten: herstel ze en sla opnieuw op;
- het programma weigerde de wijziging, met de reden. Een wijziging in de body van een methode
  kan worden geladen; een wijziging zoals het toevoegen of verwijderen van een methode of een veld vereist
  een herstart, en de console zegt dat;
- voor een bestand zonder Maven of Gradle draait het programma een oudere Java dan die waarvoor de
  code is gebouwd ("het programma draait op Java N, maar de code is gebouwd voor
  Java M"): kies de JDK van het programma als standaard-JDK in **Instellingen → Buildtools**,
  of herstart de sessie;
- de Java-taalserver kon het project niet bouwen;
- de sessie draait klassen die met `javac` zijn gecompileerd, omdat de Java-taalserver
  de map niet kan bouwen: herstart de sessie om je bewerkingen uit te voeren;
- het programma draait deze code al.

Een wijziging in een methode die draait wanneer je opslaat, wordt ook toegepast. Die methode
gaat door met haar oude code totdat ze terugkeert, en haar stackframe in de aanroepstack
toont "oude code (vervangen terwijl het draaide)". Om haar opnieuw met de nieuwe code uit te voeren,
selecteer je haar stackframe en gebruik je **Debuggen: Stackframe herstarten**. De eerste methode van een
thread, zoals `main`, heeft geen aanroeper die haar opnieuw kan uitvoeren, dus ze houdt haar oude code
totdat het programma herstart, en de console zegt dat.

Kies wanneer dit gebeurt met **Codewijzigingen toepassen op een draaiend Java-programma**
op de Java-kaart van **Instellingen → Debugging**:

| Keuze | Wat opslaan doet |
| --- | --- |
| **Bij opslaan** (standaard) | laadt de wijziging als je zelf een bestand opslaat; automatisch opslaan niet |
| **Alleen met Debuggen: Codewijzigingen toepassen** | toont een hint in de statusbalk; voer **Debuggen: Codewijzigingen toepassen** uit (`C-c C-d h`, Uitvoeren ▸ Debugger) om de opgeslagen wijzigingen te laden |
| **Nooit** | niets; Debuggen: Codewijzigingen toepassen zegt dat het uit staat |

Debuggen: Codewijzigingen toepassen laadt alleen wat is opgeslagen. Als het actieve Java-tabblad
niet-opgeslagen bewerkingen heeft, zegt de console dat.

Hot code replace werkt ook in een gekoppelde sessie en in sessies van Test debuggen en Debuggen
via buildtool. Daar draait het programma de klassen die je buildtool
compileerde, dus een wijziging kan worden geweigerd die een sessie die Editora startte, zou
accepteren; de console zegt dan dat je moet herstarten.

## Debuggen via de buildtool

Sommige applicaties zijn bedoeld om door de buildtool te worden gestart in plaats van door een kale
`java`-opdracht. **Debuggen: Debuggen via buildtool** (`debug.viaBuild`) start de
app in een onderbroken JVM via Gradle (`run` of `bootRun`) of, voor een Spring
Boot-Maven-project, `spring-boot:run` met een JDWP-agent. Editora
houdt de build-uitvoer in de gaten voor de JDWP-banner en koppelt de debugger zodra de
app luistert. Het vult *Main-klasse debuggen* aan, dat de taalserver
gebruikt; een gewone Maven-`main` heeft geen uniform debugmechanisme via de buildtool, dus gebruik daar
*Main-klasse debuggen*. Twee gevallen worden in de statusbalk gemeld: een
`spring-boot-maven-plugin` waarvan de configuratie eigen `<jvmArguments>` instelt,
vervangt de debugagent die Editora doorgeeft, dus de start waarschuwt vooraf, en een
build die na 45 seconden nog draait zonder banner, zegt dat de app mogelijk
zonder de agent is gestart en verwijst naar *Main-klasse debuggen* of de configuratie
van de plug-in.

Voor [Test debuggen](/docs/test-runner) en Debuggen via buildtool, in
Maven en in Gradle, luistert elke JVM die de build start op een vrije poort, zodat een
bezette poort 5005 niet in de weg zit. Gradle en `spring-boot:run` tonen de
JDWP-banner, die Editora leest voor de poort. Een Maven-test-JVM is anders:
Surefire 3 toont die banner pas nadat de test is gedraaid, dus Editora kiest
de poort zelf, geeft hem door in `-Dmaven.surefire.debug` en koppelt zodra de
fork luistert; de ene regel "Debugger failed to attach: handshake failed" die
de JVM toont, is de poortcontrole van Editora, geen fout. Voor Gradle geeft Editora
een init-script door dat de debugagent toevoegt aan
de taak `test`, `run` of `bootRun`. Een Gradle-build die op een andere
machine draait, gebruikt in plaats daarvan `--debug-jvm` en de vaste poort 5005. Als een run
meerdere JVM's start, bijvoorbeeld geforkte test-JVM's, koppelt Editora aan elk ervan om de beurt,
zodra de sessie ervoor eindigt. **Stoppen** op
zo'n sessie beëindigt ook de test- of buildrun die de JVM startte, met eventuele
JVM's die nog wachten.
