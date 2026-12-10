---
title: Programma's uitvoeren
description: "Bestanden uitvoeren vanuit de marge, de hoofdklasse van een project uitvoeren en uitvoerconfiguraties opslaan, lokaal, op een externe host of in een container."
source: 831d3358d5ac
---

Deze pagina gaat over programma's uitvoeren en uitvoerconfiguraties opslaan. Breakpoints,
stappen en het venster Debuggen staan op [Debugging](/docs/debugging), en wat
eigen is aan één taal staat op de pagina daarvan onder **Talen** in de zijbalk.

## Bestanden uitvoeren

Je kunt Java-programma's uit één bestand, Python-, Node.js-, Deno- en shellscripts,
Groovy-, Kotlin-, Clojure-, Scala-, PHP-, Ruby-, Elixir-, PowerShell- en Dart-bestanden,
en C-, C++-, Go- en Rust-programma's uitvoeren, ook met
[taalservices](/docs/lsp) uit. Een groene ▶ verschijnt in de marge van een
uitvoerbaar bestand:

- een **compact Java-bronbestand** (JEP 512, een `.java` met een `void main` op het hoogste niveau)
  of een Java-bestand zonder extensie met een `java --source 25+`-shebang,
- een **Java-programma uit één bestand**: een `.java` buiten een Maven- of Gradle-project
  waarvan de eerste klasse een `static void main(String[] args)` heeft. De ▶ staat bij die
  `main`, en Bestand uitvoeren voert het bestand uit met de bronlauncher
  (`java Hello.java`), die het eerst in het geheugen compileert. Een `public` main draait
  op JDK 11 of nieuwer; een die niet `public` is, heeft JDK 25 nodig. De launcher voert
  de eerste klasse in het bestand uit, dus een `main` in een latere klasse krijgt geen ▶. In een
  Maven- of Gradle-project draait de `main` van een klasse in plaats daarvan via de build, vanuit
  zijn eigen ▶ (zie [De hoofdklasse van een project uitvoeren](#running-a-projects-main-class)),
- een **Python**-script (de ▶ staat bij de `if __name__ == "__main__"`-guard,
  in welke volgorde ook geschreven, met elk soort aanhalingsteken of tussen haakjes; zie
  [Python-scripts](/docs/python#running)),
- een **JavaScript- of TypeScript**-bestand (`.js`, `.mjs`, `.cjs`, `.ts`, `.mts`,
  `.cts`) of een script waarvan de shebang `node` noemt (zie
  [Node.js-scripts](/docs/javascript-typescript#running)). In een
  **Deno**-project (de dichtstbijzijnde map boven het bestand met een `deno.json` of
  `deno.jsonc`) draait het bestand met `deno run --allow-all` vanuit die map,
  en een testbestand met `deno test`,
- een **shell**script: `.sh`, `.bash`, `.zsh`, `.ksh` en de andere shelltypen,
  of een bestand waarvan de shebang een shell noemt (zie
  [Shellscripts](/docs/shell#running)). Opstartbestanden die een shell leest in plaats van
  uitvoert, zoals `.bashrc`, `.profile`, `.zshrc`, `.bash_logout`,
  `.xinitrc` en `.envrc`, krijgen geen ▶.
- een **Groovy**-script of -klasse (`.groovy`): de ▶ staat bij de
  `static void main` als die er is, anders op de eerste regel. Zie
  [Groovy-scripts](/docs/groovy#running).
- een **Kotlin**-script (`.kts`, `.main.kts`), met de ▶ op de eerste regel, of een
  `.kt`-bestand met een `fun main` op het hoogste niveau, met de ▶ op die regel. Zie
  [Kotlin-bestanden](/docs/kotlin#running).
- een **Clojure**-bestand (`.clj`, `.cljc`, `.bb`, of een script met een `clojure`- of
  `bb`-shebang): de ▶ staat bij de `(defn -main` als die er is, anders op de
  eerste regel. EDN-bestanden (`deps.edn` en dergelijke), `project.clj` en
  ClojureScript (`.cljs`) krijgen geen ▶. Zie [Clojure-bestanden](/docs/clojure#running).
- een **Scala**-programma: de ▶ staat bij een `@main def`, een `object … extends App`
  of de `def main(args: Array[String])` van een object, en op de eerste regel van een
  `.sc`-script. Een builddefinitie (`build.sbt`, `build.mill`, `build.sc`) krijgt
  er geen. Zie [Scala-bestanden](/docs/scala#running).
- een **PHP**-script met eigen code, de `index.php` van een webapp, `artisan` van Laravel
  (de ▶ op de eerste regel), of een PHPUnit-testbestand (de ▶ bij de
  klasse). Een bestand met alleen klassen krijgt er geen. Zie [PHP-bestanden](/docs/php#running).
- een **Ruby**-script, een RSpec- of Minitest-bestand, of het startpunt van een Rails- of Rack-app,
  zoals `config.ru`. Een bestand met alleen klassen, modules en methoden krijgt er geen.
  Zie [Ruby-bestanden](/docs/ruby#running).
- een **Elixir**-testbestand (`…_test.exs`, de ▶ bij de `defmodule`) of -script
  (`.exs`, de ▶ op de eerste regel): `mix test` of `mix run` in een Mix-project,
  `elixir file` daarbuiten. Een module (`.ex`) krijgt geen ▶. Zie
  [Elixir](/docs/elixir#running).
- een **PowerShell**-script (`.ps1`), de ▶ op de eerste regel, uitgevoerd met `pwsh`.
  Een module (`.psm1`) of databestand (`.psd1`) krijgt er geen. Zie
  [PowerShell](/docs/powershell#running).
- een **C-, C++-, Go- of Rust**-programma: een los C- of C++-bestand, of een uit een CMake- of
  Make-project, met een `main`; een Go-bestand van `package main` (of een Go-testbestand);
  een Rust-bestand van een Cargo-pakket met een `main`. Bestand uitvoeren bouwt het zoals
  [Bestand debuggen](/docs/debugging#start-debugging) dat doet (`cc -g -O0` voor een los C-bestand, anders de
  eigen build van het project) en voert het programma uit in de Uitvoeren-console, met
  de uitvoer en exitcode.
- een **Dart**-bestand met een `main` op het hoogste niveau, uitgevoerd met `dart run`, of met
  `flutter run` in een Flutter-app. Zie [Dart](/docs/dart#running).

Klik op de ▶, gebruik *Bestand uitvoeren* in het rechtsklikmenu, of druk op de toets van **Bestand uitvoeren**
(`file.run`: `C-c r` in Emacs, Ctrl+Shift+B in VS Code). De uitvoer
stroomt naar het toolvenster **Uitvoeren** (`M-9`), dat **stdin** accepteert, zodat
consoleprogramma's werken. Dubbelklik op een **stacktraceregel** om naar het
bestand en de regel te springen: JVM-frames uit Java-, Kotlin-, Groovy-, Scala- en Clojure-code
(en Clojures eigen `at my-app.core/f (core.clj:4)`), Python- en Node-frames, en
shellfouten zoals `deploy.sh: line 12: …`. Een Node-frame of een `tsc`-fout opent
ook op de kolom, ook voor het `file://`-pad van een ES-module en een pad met spaties.
Voor Python geldt dat voor tracebackframes van elk bestand (ook een script zonder `.py`-extensie),
`app.py:12:`-locaties in waarschuwingen en in de uitvoer van pytest, mypy of Ruff,
en de `> app.py(12)`-regels van pdb; `<stdin>`- en `<frozen …>`-frames hebben
geen bestand om te openen.

De eerste regel van de console, gedempt weergegeven, is de opdracht die een script of
een testrun startte: welke interpreter draaide, met welke opties, op welk bestand.

![hello.py met een groene uitvoerpijl in de marge bij de __main__-guard, en daaronder het toolvenster Uitvoeren met de runtimechip Python 3.13, Process finished with exit code 0, de gedempte opdrachtregel en de uitvoer van het script](/screenshots/docs/run-file.png "Een Python-script na een run: de ▶ in de marge, de runtimechip en de opdrachtregel boven de uitvoer.")

De console leest de terminalcodes die programma's afdrukken: kleuren worden getekend in de
kleuren van het thema, een carriage return (`\r`) herschrijft de huidige regel, zodat een
voortgangsbalk op één regel blijft, en `clear` maakt de console leeg. Andere cursorcodes
worden genegeerd. Stoppen beëindigt het programma en alles wat het startte, en de
console zegt dan **Gestopt**. Op macOS en Linux krijgt een Python- of Node.js-programma
(en npm, pnpm, yarn of bun) dat op deze computer is gestart eerst Ctrl-C
(SIGINT), zodat het kan opruimen (de `finally`-blokken en `atexit`-handlers van een
Python-programma draaien), en wordt het pas beëindigd als het een moment later nog draait.

De console bewaart de nieuwste uitvoer. Als een programma sneller afdrukt dan de
console kan tonen, worden sommige regels overgeslagen (het programma wordt nooit vertraagd),
maar het laatste scherm vol is altijd volledig, en de console meldt dat er uitvoer
is overgeslagen. Als de console zijn maximale grootte bereikt, laat hij de oudste
uitvoer vallen en meldt dat bovenaan. **Invoer beëindigen** in de kop van de console, of
`Ctrl+D` in het lege invoerveld, sluit de invoer van het programma, zodat een lus die
regels leest tot het einde van de invoer kan eindigen (*Uitvoeren: Programma-invoer beëindigen*,
`run.endInput`).

Terwijl een programma draait, draait er een kleine **spinner** naast de status van het venster Uitvoeren,
vanaf de start (inclusief de opdracht vóór het starten van een configuratie) tot het
programma eindigt, wordt gestopt of niet start, zodat een script dat weinig afdrukt
niet vastgelopen lijkt. De knop Uitvoeren op de toolvensterstrook toont dezelfde
spinner op zijn pictogram, wat laat zien dat een run actief is terwijl het venster Uitvoeren gesloten is of
er een ander venster op zijn plaats open staat.

### Onder welke runtime een programma draait

Naast de status noemt het venster Uitvoeren de runtime waaronder het programma draait:
**Java 25.0.4 (Temurin)**, **Python 3.13.5**, **Node.js 24.18.1**,
**Groovy 5.1.3 (Java 25.0.4)**, **Kotlin 2.4.21 (Java 25.0.4)**, **Clojure CLI 1.12.6.1673**,
**Leiningen 2.13.0**, **Babashka 1.13.226**, **Scala CLI 1.18.0 (Scala 3.9.0)**, **Bash 5.2.37** of **GNU Make 4.4.1**. Een Java-runtime toont ook zijn
distributie (Temurin, Corretto, Zulu, GraalVM CE en andere) als de JDK
er een noemt. Beweeg de muis over de naam voor de eigen versietekst van de runtime en, voor Java,
de map van de JDK.

De naam komt van precies het programma dat de run start, gevraagd in de map van de run
en met zijn omgeving. De JDK van een uitvoerconfiguratie, de `python` van een virtuele omgeving,
een versie gekozen door pyenv en de eigen runtime van een externe host of container
zijn daarom wat hij toont, in plaats van wat er als eerste in je
PATH staat. Hij verschijnt een moment na de start (het programma wacht er niet
op), blijft staan nadat het programma is beëindigd, en wordt vervangen door de volgende run. Een gewoon
`sh`-script en een gecompileerd programma tonen geen runtime, en de opdracht vóór het starten
van een configuratie ook niet.

Een aangeklikt **Java**-frame in de console Uitvoeren, Test of Build wordt opgelost door de
taalserver, zodat een frame in een dependency of de JDK de broncode opent
in plaats van "niet gevonden" te melden. Frames in je eigen code openen zoals gewoonlijk, en
het matchen op bestandsnaam handelt alles af wat de server niet kan plaatsen, plus elke
niet-Java-trace.

Geef per bestand **programma-argumenten** mee met `file.runWithArgs` (onthouden tussen
runs en hergebruikt door de debugger), en herhaal de laatste run met `run.rerun`.
Opnieuw uitvoeren slaat eerst het bestand op dat het uitvoert, ook als er een ander tabblad vooraan staat. *Uitvoeren: Zoeken in
uitvoer* (`run.findInOutput`) opent een zoekbalk boven de Uitvoeren-console, met elk
resultaat gemarkeerd.

Loguitvoer wordt per onderdeel gekleurd, zoals een terminal het zou tonen: de
tijdstempel, het niveau, het proces-id, de thread, de logger, de uitzonderingen die een
bericht noemt, en de frames van een stacktrace met hun `File.java:12`-locaties.
De lay-outs van Spring Boot, Logback, Log4j, java.util.logging en Python's `logging`
worden gelezen zoals ze zijn; een regel die het programma zelf heeft gekleurd, houdt zijn eigen kleuren.
De knop **Filter** (de trechter), of *Uitvoeren: Uitvoer filteren*
(`run.filterOutput`), opent de filterbalk van de [logviewer](/docs/log-viewer) boven
de console: een minimumniveau, een patroon van regels om te tonen en een om te verbergen. Een
ERROR-regel houdt zijn stacktrace, en uitvoer die binnenkomt terwijl een filter actief is,
wordt gefilterd zodra hij binnenkomt. Sluit de balk om alles weer te zien.
Argumenten worden gesplitst zoals een shell ze splitst: zet een argument dat
spaties bevat tussen aanhalingstekens (`"two words"` of `'two words'`), en zet een backslash vóór een
spatie, aanhalingsteken of backslash om die te behouden (`O\'Brien`). Binnen dubbele aanhalingstekens zijn `\"`
en `\\` escapes; een backslash vóór een ander teken blijft staan, zodat een
Windows-pad zoals `C:\tools\x.exe` behouden blijft zoals getypt. Een niet-gesloten aanhalingsteken
stopt de run met een melding in plaats van de rest van de regel samen te voegen tot één
argument. `$NAME` in een argument wordt doorgegeven zoals geschreven.
Een compact Java-bronbestand heeft JDK 25 of nieuwer nodig; een programma uit één bestand heeft
de hierboven genoemde JDK nodig. Editora controleert vóór het uitvoeren de exacte launcher die het
heeft gekozen, en een shebang zonder extensie kan een nieuwere bronrelease vragen.

De JDK die Java uitvoert, is die van het project als het er een noemt, anders
**Instellingen → Buildtools → Standaard-JDK**, anders de `java` in je `PATH`. Een
project noemt hem in `.sdkmanrc`; in `jkit.toml`, `.tool-versions` of
`.java-version` als [jkit](/docs/build-tools#jkit) is geïnstalleerd; of in
`.editora/settings.json` in een vertrouwde map (zie
[De JDK van het project](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm)).
Die JDK wordt gebruikt door Uitvoeren, Debuggen, het bepalen van het Maven-classpath, Maven-taken en
stappen vóór het starten, in een Maven-project en net zo goed voor een Java-bestand of -map zonder
Maven of Gradle, en de Java-taalserver bouwt voor die JDK. Geïnstalleerde
JDK's worden gevonden op de gebruikelijke locaties van het platform en in gangbare versiebeheerders.
Het veld **JDK** van een uitvoerconfiguratie kan die keuze overnemen of
voor één configuratie overschrijven. Een gewijzigde
Standaard-JDK bereikt een draaiende taalserver meteen, zonder herstart.

### Uitvoeren met trace

**Uitvoeren: Uitvoeren met trace** (`run.trace`, ook in het menu Uitvoeren en het
rechtsklikmenu van de editor op een shellscript) voert het actieve shellscript uit met `-x`,
met behoud van de interpreter van de shebang. Onder bash wordt elke opdracht afgedrukt voordat
hij draait, met zijn bestand en regel:

```
+/home/me/deploy.sh:12: tar czf site.tgz public
```

Dubbelklik op een traceregel om die regel te openen. Traceregels worden gedempt weergegeven, niet
als fouten. Een script dat door `sh` of `dash` wordt uitgevoerd, wordt ook getraceerd, maar de traceregels
hebben geen bestand en regel, omdat die shells ze niet kunnen afdrukken. zsh-scripts en
scripts in andere talen kunnen niet worden getraceerd.

Om een [uitvoerconfiguratie](#run-configurations) te traceren, zet je `-x` in de
**Interpreteropties** ervan; de traceregels linken op dezelfde manier naar hun bron.

### Uitvoeren op een externe host

Een bestand in een [externe map](/docs/remote) draait op zijn host, als die host
[opdrachten mag uitvoeren](/docs/remote#allowing-a-host-to-run-commands); anders
meldt Uitvoeren dat bij het starten. Extern is in bèta. Dat geldt voor Uitvoeren op een bestand, de hoofdklasse
van een Java-project (de ▶ in de marge, *Hoofdklasse uitvoeren*, of een opgeslagen configuratie, met het classpath
dat de `jdtls` of Maven van de host geeft), en script-, make- en npm-configuraties
van een extern project. Een shellscript draait onder de interpreter
die de shebang noemt, gevonden op de host, en Uitvoeren met trace werkt daar ook; de
hierboven beschreven `read -p`-prompts verschijnen alleen bij een lokale run. Uitvoer, invoer en
Stoppen werken zoals bij een lokale run, via dezelfde SSH-verbinding, en een makefile in de root van een extern project
toont de werkbalk voor uitvoerconfiguraties zoals lokaal. De
werkmap van een configuratie is een map op de host.

De eigen `java` van de host wordt gebruikt, of de **JDK-map** die voor die host is ingesteld in
Instellingen → Extern. Je lokale Standaard-JDK en de JDK-overschrijving van een configuratie
zijn paden op deze machine, dus ze worden niet naar de host gestuurd.

Een Python-script of -configuratie draait onder de **Interpreter** van de configuratie,
de interpreter die voor het project is gekozen, of de venv van het project
op de host (een map `.venv`, `venv`, `env` of `.env` daar). Zonder een daarvan
gebruikt het de **Python voor uitvoeren en tests** van de host uit Instellingen → Extern → Deze host
(zie [Extern](/docs/remote#what-runs-on-the-host)), daarna de **Python-interpreter**
op **Instellingen → LSP → Python** als dat een gewone opdrachtnaam is
in plaats van een pad op deze machine, en daarna de `python3` van de host. `PYTHONPATH` krijgt
de projectroot en de map `src/` ervan; de eigen `PYTHONPATH` van de host wordt niet
behouden, omdat Editora die niet kent. Stoppen beëindigt een extern programma meteen,
zonder de Ctrl-C die een lokaal Python-programma eerst krijgt.

Een Node.js-script draait daar vanuit zijn pakketmap, de dichtstbijzijnde map erboven
op de host met een `package.json`, zoals het lokaal doet. Dat geldt ook in een
container en in WSL. Een `.nvmrc` of `.node-version` op de host kiest zijn
Node.js uit de nvm van de host (zie [Node.js-scripts](/docs/javascript-typescript#running)).

Een project op deze machine kan ook op een host draaien: zet **Uitvoeren
op** van een configuratie op een [deployment](/docs/deployments), en Editora kopieert wat er in het
project is gewijzigd vóór elke run naar een map op de host, en voert het programma daar uit.

### Uitvoeren in een container of WSL

Een project waarvan de tools [in een container draaien](/docs/remote#tools-in-a-container)
of, op Windows, [in een WSL-distributie](/docs/remote#tools-in-wsl-windows), voert
zijn programma's daar uit: Uitvoeren op een bestand, een hoofdklasse, en elk soort uitvoerconfiguratie,
met de `java`, interpreters en omgeving die de container of
distributie heeft. Uitvoer, invoer en Stoppen werken zoals bij een lokale run, en Stoppen beëindigt
wat het programma binnenin heeft gestart. De bestanden worden doorgegeven met de namen die ze
binnenin hebben, en een absolute werkmap van een configuratie wordt gelezen als een
map daar. Containers en WSL horen bij [Extern](/docs/remote), dat in
bèta is.

Een Python-script kiest zijn interpreter zoals op een externe host: de **Interpreter**
van de configuratie, de keuze van het project, of de venv van het project (een die binnen
de container of distributie is gemaakt, genoemd met zijn pad daar), anders de `python3`
die binnenin wordt gevonden. Stoppen beëindigt het meteen, zoals op een externe host.

## De hoofdklasse van een project uitvoeren

Naast losse bestanden kiezen **Uitvoeren: Hoofdklasse uitvoeren…** (`run.mainClass`) en
**Debuggen: Main-klasse debuggen…** (`debug.mainClass`) een willekeurige hoofdklasse in het
**Maven- of Gradle-project** van het actieve bestand en voeren die uit in de Uitvoeren-console of debuggen
die met breakpoints. Een groene ▶ verschijnt ook in de marge naast elke
`public static void main`, en het rechtsklikmenu van de editor biedt
*'….main()' uitvoeren* en *'….main()' debuggen* (**Debuggen: Hoofdklasse bij cursor
debuggen**, `debug.mainClassAtCaret`).

**Uitvoeren: Context bij cursor uitvoeren** (`run.context`; Ctrl+Shift+F10, of ⌃⇧R op
macOS, in de IntelliJ-sneltoetsenschema's) voert uit waar de cursor in staat: de test bij de
cursor (de hele testklasse als de cursor boven de declaratie ervan staat), anders de
`main` van de klasse zoals zijn ▶ dat doet, anders het bestand. Een Java-klasse zonder een van beide meldt dat.

Daaronder zijn er twee paden, die automatisch worden gekozen:

- Met de **Java-taalserver** ingesteld vraagt Editora die om de hoofdklassen en het
  bepaalde classpath van het project. Dit is het snelle pad voor het hele project, en
  het is het enige dat kan debuggen. In een map die je niet hebt vertrouwd, draait de
  server zonder de build, dus kent hij alleen de klassen van de JDK en de
  bronnen van het project (zie
  [Servers die de build van een project laden](/docs/lsp#servers-that-load-a-projects-build)).
- Zonder de taalserver valt gewoon **Uitvoeren** terug op de **buildtool**: Maven bepaalt het
  classpath (`compile dependency:build-classpath`) en voert de `main` van het
  bestand uit, en Gradle delegeert naar zijn `run`-taak, of `bootRun` in een Spring Boot-project.
  In een Maven-build met meerdere modules vindt de terugval de reactor van de module
  via de `<modules>` van de poms (een aggregator één niveau lager, of een
  map `modules/` zonder eigen pom, telt mee; de zoektocht verlaat nooit
  het open project) en voert, als de root de module vermeldt, uit vanaf de root
  met `-pl <module> -am`, zodat een submodule die afhangt van een niet-geïnstalleerde zustermodule
  toch draait. Een module die de reactor niet bevat, bouwt afzonderlijk, en een build die
  mislukt met "Could not find the selected project in the reactor" wordt opnieuw geprobeerd
  voor de module alleen; de Uitvoeren-console zegt welke modus is gebruikt. De aangevinkte
  profielen en vlaggen van het venster Maven worden toegevoegd (de schakelaar *Reactor* ervan
  niet: de terugval beslist dat zelf). De Maven die het uitvoert, is die welke het
  venster Maven uitvoert (`./mvnw` zodra vertrouwd, de opdrachtoverschrijving, anders `mvn` in
  je `PATH`), in de Uitvoeren-console: de uitvoer stroomt daarheen, Stoppen beëindigt het, en
  een tweede Uitvoeren wordt geweigerd zolang het draait. Als het mislukt, citeert de status
  de eerste `[ERROR]`-regel van Maven. Het classpath van het programma bevat alleen de compile- en
  runtime-scopes; een klasse onder `src/test` krijgt het testclasspath. Het
  programma draait op de `java` van de Standaard-JDK; als er geen is geselecteerd, op
  `$JAVA_HOME/bin/java`, de JDK waarmee Maven compileerde, en alleen zonder een
  `JAVA_HOME` op de `java` in je `PATH`.

De terugval compileert als onderdeel van het bepalen van het classpath, en in een Maven- of
Gradle-project op deze computer **bouwt** het pad via de taalserver ook **eerst**:
`compile` van Maven (`test-compile` voor een klasse onder `src/test`) of
`compileJava` van Gradle (`compileTestJava`) draait in de console Uitvoeren of Debuggen vóór het
starten, via de wrapper van het project zodra vertrouwd, de opdrachtoverschrijving, of
de tool in je `PATH`. De Maven-compilatie bouwt vanaf de reactor-root met
`-pl <module> -am` als de root de module vermeldt, anders de module alleen, en
neemt de aangevinkte profielen en vlaggen van het venster Maven mee, zoals de terugval doet.
Een mislukte build breekt het starten af, zodat een verse kloon
niet stopt met `ClassNotFoundException` en een bewerkt bestand nooit het
vorige binaire bestand uitvoert. Om deze build over te slaan, zet je **Bouwen vóór Uitvoeren en Debuggen** uit
in **Instellingen → Buildtools** (het staat standaard aan); een uitvoerconfiguratie met een eigen
[stap vóór het starten](#a-step-before-the-launch) houdt die stap en wordt niet
twee keer gebouwd. Een start die zonder de build draaide, toont een hint om te bouwen als
de JVM de hoofdklasse niet kan vinden.

## Tests uitvoeren

Een testbestand heeft een ▶ naast elke test die het bevat, in de talen waarvan
Editora de tests uitvoert. **Test bij cursor uitvoeren** (`test.runAtCaret`) voert de test uit waar de cursor
in staat, **Test bij cursor debuggen** (`test.debugAtCaret`) debugt hem, en
**Tests uitvoeren** (`test.run`) voert de testtaak van de buildtool uit. De resultaten vullen
het venster [Testresultaten](/docs/test-runner), met een rij per test
om opnieuw uit te voeren, te debuggen of te openen. De pagina van elke taal onder **Talen** zegt welke
testframeworks hij uitvoert.

## Uitvoerconfiguraties

Een uitvoerconfiguratie slaat op hoe iets wordt gestart: een naam, wat er moet worden
gestart, **programma-argumenten**, **VM-argumenten**, **omgevingsvariabelen**, een
optionele **JDK-overschrijving** en een werkmap.

Uitvoerconfiguraties horen bij een [project](/docs/workspace#projects): elk
projectvenster houdt zijn eigen lijst bij. Het venster Geen project heeft er geen; daar
draait een script of een compact Java-bestand vanuit zijn ▶ in de marge of **Bestand: Uitvoeren**
(`file.run`), zoals beschreven in [Bestanden uitvoeren](#running-files).

**Omgeving** neemt `KEY=value`-paren, met aanhalingstekens en escapes zoals bij
[programma-argumenten](#running-files). `$NAME` en `${NAME}` in een waarde worden uitgevouwen
tot die variabele: een die eerder in hetzelfde veld is gezet, of anders de omgeving
die het programma toch al zou krijgen, zodat `PATH=/opt/tools/bin:$PATH` een map toevoegt aan
de echte `PATH`. Enkele aanhalingstekens laten `$` zoals het is. In een extern project wordt een
variabele die niet eerder in het veld is gezet, doorgegeven aan de host zoals geschreven.

Een item `@path`, zonder `=`, laadt een **`.env`-bestand**, zoals `envFile` van VS Code
doet: `@.env`, of `"@config/dev env/.env"` tussen aanhalingstekens als het pad spaties heeft.
Een relatief pad is relatief ten opzichte van de werkmap van de configuratie. Het bestand
bevat één `NAME=value` per regel, gelezen zoals dotenv-tools het lezen:

- lege regels en regels die beginnen met `#` worden overgeslagen, en een `export` vóór
  de naam wordt weggelaten;
- een waarde tussen enkele aanhalingstekens wordt genomen zoals geschreven;
- een waarde tussen dubbele aanhalingstekens vouwt `$NAME` en `${NAME}` uit, en leest `\n`, `\t`,
  `\"` en `\\` als escapes;
- een waarde zonder aanhalingstekens eindigt bij een ` #`-commentaar, wordt bijgesneden, en vouwt `$NAME` en
  `${NAME}` uit.

Een naam wordt uitgevouwen tot een variabele die eerder in het bestand of het veld is gezet, anders tot de
omgeving die het programma toch al zou krijgen. De variabelen van het bestand worden gezet waar
het item staat, dus een latere `NAME=value` overschrijft er een van en kan die gebruiken
als `$NAME`: `@.env DEBUG=1` houdt de waarden van het bestand maar zet `DEBUG` aan. Als
het bestand niet kan worden gelezen, stoppen Uitvoeren en Debuggen vóór het starten, en noemt de statusbalk
de configuratie en het bestand, zoals *Run configuration "API":
cannot read the environment file /home/me/api/.env*.

Een relatieve **Werkmap** is relatief ten opzichte van de projectroot, en een lege
betekent de projectroot, behalve voor een Python-script: dat draait in de
eigen map van het script, zoals zijn ▶ in de marge doet. Een relatief scriptpad is ook relatief
ten opzichte van de projectroot, wat de werkmap ook is.
Uitvoeren noemt een werkmap of script dat niet bestaat, en opent de
configuratie bij het veld dat moet worden gecorrigeerd.

**Uitvoeren op** kiest waar de configuratie draait: **Deze machine**, of een van de
[deployments](/docs/deployments) van het project, een map op een SSH-host waarnaar het
project vóór de run wordt gekopieerd. **Deployments…** ernaast opent de lijst.

### Wat een configuratie kan starten

Kies een **Type** in het venster **Uitvoerconfiguraties** van het project:

| Type | Start |
| --- | --- |
| Java-hoofdklasse | een `main` in het project, via de taalserver of de buildtool |
| Spring Boot-app | de `main` van een Spring Boot-applicatie, zoals een Java-hoofdklasse draait, met de actieve profielen en live gegevens aan (zie [Spring Boot](/docs/spring-boot#running-a-spring-boot-app)) |
| Python-script | een `.py`-bestand met de Python van het project (zie [Python-scripts](/docs/python#running)) |
| Python-module | een module op naam, zoals `python -m app.main` doet, vanuit de projectroot |
| Shellscript | een script met de interpreter die de shebang noemt (of `bash`), tenzij **Interpreter** is ingesteld |
| Node.js-script | een `.js`- of `.ts`-bestand onder Node.js |
| Groovy-script | een `.groovy`-bestand met `groovy`, op de JDK van de configuratie; de VM-argumenten gaan naar `JAVA_OPTS` |
| Kotlin-bestand | een `.kts`-script met `kotlinc -script`, of een `.kt`-programma gecompileerd en uitgevoerd met `java -jar`, op de JDK van de configuratie |
| Clojure-script | een Clojure-bestand met de tool die [Bestand uitvoeren kiest](/docs/clojure#running), op de JDK van de configuratie; de VM-argumenten gaan naar de JVM van het programma (`-J`-argumenten voor de Clojure CLI, `JVM_OPTS` voor Leiningen) |
| Scala (Scala CLI) | een `.scala`- of `.sc`-bestand met Scala CLI, op de JDK van de configuratie; de VM-argumenten worden doorgegeven als `--java-opt` |
| C-programma / C++-programma | een C- of C++-bestand, gebouwd zoals Debuggen het bouwt: het CMake- of Make-project, of het bestand alleen met `cc` of `c++` |
| Go-programma | het pakket van een Go-bestand (of het bestand alleen buiten een module); een testbestand voert al zijn tests uit |
| Rust-programma (Cargo) | het Cargo-pakket van een Rust-bestand; een testbestand voert al zijn tests uit |
| Dart-programma (dart of flutter) | een Dart-bestand met `dart run`, of met `flutter run` in een Flutter-app, zoals [Bestand uitvoeren](/docs/dart#running) het uitvoert |
| Make-doel | een doel in een makefile |
| npm-script | een benoemd `package.json`-script, uitgevoerd met de pakketbeheerder van het project |

Een C-, C++-, Go-, Rust- of Dart-configuratie noemt een bronbestand en bouwt het zoals
Debuggen dat doet, waarna Uitvoeren het programma start in de Uitvoeren-console (of een Terminal-tabblad)
en Debuggen het start onder CodeLLDB (GDB als dat de debugger voor C en C++
is), Delve of de debugger van de Dart SDK. Beide gebruiken de argumenten, omgevingsvariabelen, werkmap
en stap vóór het starten van de configuratie; een lege werkmap is de map die Debuggen
voor het bestand gebruikt. Deze configuraties bouwen en draaien alleen op deze computer,
niet op een externe host, in een container of op een deployment, en Uitvoeren op een Go-bestand
van een ander pakket dan `main` meldt dat het bestand geen programma heeft om uit te voeren.

Het formulier **toont alleen de velden die het geselecteerde type gebruikt**. Een Java-hoofdklasse
heeft geen veld Script / doel; een Python-, Node.js-, shell-, Make- of npm-configuratie
heeft geen Hoofdklasse, Module, VM-argumenten of JDK, en een Groovy-,
Clojure- of Scala-configuratie houdt daarvan alleen VM-argumenten en JDK. Een verborgen veld
behoudt zijn waarde, dus van type wisselen en terug verliest niets. Een Python-,
Node.js-, shell-, Groovy-, Clojure- of Scala-bestand kan worden gekozen met **Bladeren…**
naast Script / doel;
een script binnen het project wordt opgeslagen relatief ten opzichte van de projectroot. Een Clojure-configuratie
zonder werkmap draait in de map van zijn project. Voor een
npm-configuratie toont **Bladeren…** in plaats daarvan de scripts in de `package.json`.

Een configuratie voor een Java-hoofdklasse heeft **Bladeren…** naast **Hoofdklasse**: kies een
`.java`-bestand en de volledig gekwalificeerde klassenaam wordt ingevuld, zodat
`src/main/java/test/App.java` test.App geeft. De naam komt van een `main`-methode
die het bestand declareert, of anders van het pakket en de naam van het bestand. Een
configuratie die nog "Nieuwe configuratie" heet, of die is genoemd naar de klasse die ze
eerder startte, wordt hernoemd naar de nieuwe klasse; een naam die je hebt getypt, blijft behouden.

Een configuratie voor een **Node.js-script** heeft **Script**, **Node.js-opties** (zoals
`--max-old-space-size=4096`), **Node.js**, programma-argumenten en
omgeving. Leeg gelaten wordt **Node.js** gekozen zoals Uitvoeren het kiest (zie
[Node.js-scripts](/docs/javascript-typescript#running)), en een lege werkmap is de
pakketmap, de dichtstbijzijnde met een `package.json`. Een **Node.js**-pad dat
niet bestaat, stopt de run met een melding die het noemt, en de
configuratie opent zodat je het kunt corrigeren. **Vóór het starten** kan eerst een opdracht
uitvoeren, zoals `npm run build`.

Een configuratie voor een **npm-script** voert `<manager> run <name>` uit, met de argumenten
na `--`. De beheerder is die welke het project gebruikt (npm, pnpm, yarn of bun), zoals
in het venster [Pakketscripts](/docs/build-tools#npm-and-other-package-managers),
dus een lid van een pnpm-werkruimte draait ook pnpm. De npm-opdracht die is ingesteld in
Instellingen → Buildtools geldt alleen als die dezelfde beheerder noemt, of een
wrapperscript is. Een pakketscript voert ook zijn `pre`- en `post`-scripts uit, dus
vragen Uitvoeren en Debuggen op een npm-configuratie je eerst
[de map te vertrouwen](/docs/trusted-folders), zoals het venster Pakketscripts
doet; weigeren voert niets uit.

Een shellconfiguratie heeft ook **Interpreter** en **Interpreteropties**.
Leeg gelaten beslist de shebang van het script (zie [Shellscripts](/docs/shell#running));
ingesteld vervangen ze die, bijvoorbeeld `/opt/homebrew/bin/bash` met `-eu`. Alleen opties
houden de interpreter van de shebang en vervangen de opties ervan.

Een configuratie voor een Python-script of -module heeft ze ook. **Interpreter** noemt de
Python voor deze configuratie (een pad relatief ten opzichte van de projectroot, zoals
`.venv-311/bin/python`, werkt); leeg gelaten voert de Python van het project het uit, gekozen
zoals beschreven in [Python-scripts](/docs/python#running). **Interpreteropties** staan
tussen de interpreter en het script, bijvoorbeeld `-X dev -W error`. Een configuratie voor een Python-module
neemt de modulenaam in Script / doel, het deel na
`python -m` (bijvoorbeeld app.main).

Script- en make-configuraties hebben **geen taalserver** nodig.
Elk type behalve shellscript en Make-doel kan worden gedebugd: Java, Python-script
en -module, Node.js-script, npm-script, Groovy, Kotlin, Clojure, Scala,
C, C++, Go, Rust en Dart. Een Node.js-
of npm-configuratie wordt gedebugd zoals Uitvoeren hem start, met dezelfde Node.js,
pakketbeheerder, map en omgeving (zie
[JavaScript en TypeScript debuggen](/docs/javascript-typescript#debugging)).
Een Node.js- of npm-configuratie van een extern project debuggen wordt nog niet
ondersteund. Debuggen op een ander type meldt dat. Voor een shellconfiguratie zegt het dat je
het Bash-script moet openen en [het daar moet debuggen](/docs/shell#debugging), of
[Uitvoeren met trace](#run-with-trace) moet gebruiken.

### De keuzelijst in de werkbalk

De werkbalk heeft een keuzelijst met configuraties met **Uitvoeren**, **Debuggen** en **Stoppen**
ernaast; je keuze wordt onthouden na een herstart. De keuzelijst eindigt met
**Configuraties bewerken…**, dat het aparte venster Uitvoerconfiguraties opent
met de configuratie die je had geselecteerd al gekozen. Hetzelfde venster is
beschikbaar als **Uitvoeren: Uitvoerconfiguraties bewerken…** (`run.editConfigs`).

Als er geen configuratie is geselecteerd, noemt de keuzelijst in plaats daarvan de laatste run, zoals
*HelloApp (laatste run)* na een ▶ in de marge, en de knop **Uitvoeren** start
die opnieuw, zoals **Uitvoeren: Laatste opnieuw uitvoeren** (`run.rerun`) doet. Sla hem op met **Uitvoeren: Uitvoerconfiguratie
opslaan…** om hem te bewaren.

Een bestand of configuratie starten opent en focust altijd het toolvenster **Uitvoeren**.
Als dat proces al actief is, haalt Uitvoeren de bestaande console terug
in plaats van de nuttige uitvoer te verbergen achter een bezig-melding.

De groep verschijnt alleen in een projectvenster waarin je iets kunt starten: een
Maven-, Gradle-, npm-, Cargo- of Go-buildbestand *binnen* het project, of een makefile
in de root ervan. Alles wat je al hebt opgeslagen, houdt de groep hoe dan ook
zichtbaar, omdat een configuratie alleen een `main`-methode nodig heeft en een gewone Java-map
er een kan bevatten. De paletopdrachten werken hoe dan ook in elk project. Het
venster Geen project toont de groep nooit, en de opdrachten voor uitvoerconfiguraties zeggen daar
dat je een project moet openen.

Elke configuratie **wordt ook een echte opdracht**, dus verschijnt ze in het palet
op naam en kan ze een eigen sneltoets krijgen in Instellingen → Sneltoetsenschema's, op
dezelfde manier als opgeslagen [macro's](/docs/macros) en
[externe tools](/docs/external-tools) werken.

### Een stap vóór het starten

Een configuratie kan een opdracht noemen die eerst moet draaien, zoals een build- of een codegeneratiestap.
Een
**exitcode anders dan nul breekt het starten af**, zodat een verouderd binair bestand nooit per ongeluk wordt uitgevoerd.
De stap draait in de werkmap van de configuratie; voor een Python-script
met een lege werkmap draait hij in de projectroot. De stap van een Java-configuratie
draait altijd in de projectroot, wat de werkmap ook is, omdat het
meestal een build is.

De stap kan een buildtool noemen in plaats van een programma: `maven:compile` of
`gradle:compileJava` voert dat doel of die taak uit via de eigen Maven of
Gradle van het project (de wrapper zodra vertrouwd, de opdrachtoverschrijving, anders de tool in je
`PATH`), bepaald op het moment van uitvoeren, zodat de opgeslagen configuratie geen
opdracht vastlegt die verouderd raakt als je Maven verhuist. Een project dat is gegenereerd met
[Nieuw Maven-project](/docs/maven#new-maven-project) slaat `maven:compile` op
en laat de werkmap leeg, wat de projectroot betekent. Een opgeslagen
Java-configuratie bouwt en draait in de module waartoe haar projectnaam (de `artifactId`
van de pom) of het bronbestand van haar hoofdklasse behoort, welk bestand ook
actief is wanneer je haar uitvoert.
Een Java-configuratie met een eigen stap voert die stap uit in plaats van de
automatische build vóór een start.

### Uitvoeren in een Terminal-tabblad

De optie **Console** van een configuratie, **Uitvoeren in een Terminal-tabblad**, voert het
programma uit in het toolvenster [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
in plaats van in de Uitvoeren-console. Gebruik het voor programma's die op het
scherm tekenen, losse toetsen lezen of om een wachtwoord vragen, die een echte terminal nodig hebben.
Het werkt voor elk type, op deze computer, op de host van het project, en in de
container of WSL-distributie ervan.

- **De stap vóór het starten** draait nog steeds eerst in de Uitvoeren-console.
- **Het tabblad** is genoemd naar de configuratie. Als het programma eindigt,
  blijft het staan, met de exitcode van het programma in de hoek, en de statusbalk geeft
  de exitcode ook. Het tabblad sluiten terwijl het programma draait, vraagt eerst bevestiging.
- **De eigen hulpmiddelen van de Uitvoeren-console gelden niet.** Stacktracelinks, de runtimechip,
  Invoer beëindigen en Stoppen horen bij de console. Opnieuw uitvoeren herhaalt de laatste run
  die de console gebruikte, dus na een run in de terminal is het niet beschikbaar tot de
  volgende run in de console.

### Delen met je team

| Actie | Opdracht |
| --- | --- |
| Ze naar het project schrijven | `run.exportConfigs` |
| Die van het project terug samenvoegen | `run.importConfigs` |

**Configuraties naar project exporteren** schrijft ze naar
`.editora/run-configurations.json` in het project, waar ze kunnen worden
gecommit naast de [gecommitte instellingen](/docs/workspace) van het project.
**Importeren** voegt ze terug samen **op naam**, zodat twee keer importeren niets dubbel maakt en
de bewerking van een collega een configuratie bijwerkt in plaats van haar te verdubbelen.

#### Wat het bestand bevat

Exporteren schrijft elke configuratie van het venster, en de
[deployments](/docs/deployments#sharing-them) van het project, en vervangt het bestand. Het is gewone
JSON, één object per configuratie:

```json
{
  "configurations": [
    {
      "name": "App",
      "type": "java",
      "mainClass": "com.example.App",
      "args": "--port 8080",
      "vmArgs": "-Xmx512m",
      "env": "LOG_LEVEL=debug",
      "beforeLaunch": "maven:compile"
    },
    {
      "name": "serve.py",
      "type": "python",
      "target": "scripts/serve.py",
      "workingDir": ""
    }
  ]
}
```

`type` is `java`, `python`, `python-module`, `shell`, `make`, `npm`, `node`,
`groovy`, `kotlin`, `scala`, `clojure`, `c`, `cpp`, `go`, `rust` of `dart`. Een weggelaten veld is leeg, en een
leeg veld betekent de standaard die hierboven is beschreven. Relatieve paden in `target` en
`workingDir` zijn relatief ten opzichte van de projectroot.

Voordat je het commit:

- **Machinepaden reizen mee.** Een JDK (`jdkHome`), een interpreter- of Node.js-pad
  (`interpreter`), of het sleutelbestand van een deployment wordt geschreven zoals je het instelt,
  dus een pad dat alleen op jouw computer bestaat, mislukt op die van een collega. Laat
  deze leeg om de standaard van elke machine te gebruiken. Een Python-interpreter kan ook
  een pad zijn relatief ten opzichte van de projectroot, zoals `.venv/bin/python`.
- **Omgevingswaarden worden geschreven zoals getypt.** Houd geheimen uit een
  configuratie die je deelt.
- **Een bestand dat niet kan worden gelezen, telt als leeg.** Een handmatige bewerking die de
  JSON breekt, laat Importeren zeggen dat er geen gedeelde configuraties zijn, in plaats van
  de fout te noemen. Onbekende sleutels worden genegeerd.

### Aanmaken en bewerken

Het venster **Uitvoerconfiguraties** (`run.editConfigs`, of **Configuraties
bewerken…** in de keuzelijst van de werkbalk) is een master-detaileditor voor de
lijst, en
**Uitvoeren: Uitvoerconfiguratie opslaan…** maakt er een aan vanuit het palet;
**Uitvoeren: Uitvoerconfiguratie uitvoeren…** voert er een uit en **Uitvoeren: Uitvoerconfiguratie verwijderen…**
verwijdert er een.

![Het venster Uitvoerconfiguraties met een item hello.py in de lijst en het formulier ervan: Naam, Type (Python-script), Script, Interpreter, Interpreteropties, Programma-argumenten, Werkmap, Omgeving, Vóór het starten, Console en Uitvoeren op](/screenshots/docs/run-configurations.png "Toevoegen begint vanuit het open bestand: hier een configuratie voor een Python-script, vooraf ingevuld vanuit hello.py.")

**Toevoegen** (`run.addConfig`) begint vanuit het bestand waar je naar kijkt in plaats van een
leeg item. Voor een actief Python-, Node.js- of shellscript voegt het een configuratie
van dat type toe voor het script, genoemd naar het bestand; een C-, C++-, Go- of Rust-bestand krijgt
ook een configuratie van zijn type. Met een makefile vooraan maakt Toevoegen een configuratie **Make-doel**,
en met een `package.json` een **npm-script**, elk ingesteld
om in de map van dat bestand te draaien. Een Python-, shell-, Node.js-, Groovy-, Kotlin-, Scala- of
Clojure-bestand dat nog niet is opgeslagen, krijgt ook een configuratie van zijn type, en een
bestand dat geen enkel type start (een notitie, een C#-bestand) krijgt een Java-configuratie. Het vak **Type** toont
elk type met het pictogram dat de bestanden ervan dragen in de tabbladen en de projectboom. Voor een Java-bestand
vult het de hoofdklasse vooraf in vanuit het actieve Java-bestand (of degene die je Gradle-build
declareert als `mainClass`, `mainClass.set(…)` of de oude `mainClassName`), noemt
de configuratie naar die klasse, en zet de cursor in het veld dat nog
jouw invoer nodig heeft. Twee keer toevoegen vanuit hetzelfde bestand geeft je "App" en "App (2)" in plaats van
twee items met dezelfde naam.

**Uitvoeren: Uitvoerconfiguratie opslaan…** slaat de hoofdklasse van het actieve Java-bestand op, of het
actieve Python-, Node.js- of shellscript, met de programma-argumenten van het bestand. Voor
een script schrijven Toevoegen en Opslaan de map waarin zijn ▶ in de marge het uitvoert in **Werkmap**,
zodat de configuratie precies zo draait als ▶ doet. Het blijft leeg als
die map de projectroot is, en voor een Node.js-script, dat vanuit zijn
pakketmap draait.

Een **onvolledige** configuratie uitvoeren opent het formulier bij het veld dat je moet
invullen, in plaats van het probleem te noemen en het aan jou over te laten om het te vinden. VM-argumenten
en omgevingsvariabelen gelden voor zowel Uitvoeren als Debuggen. Voordat een scriptconfiguratie
draait, slaat Editora dat script op als het niet-opgeslagen bewerkingen heeft in een
tabblad.

Een opgeslagen configuratie hangt niet af van welk tabblad vooraan staat: elk open Java-bestand
in het project volstaat, en ze meldt alleen een fout als er geen is.
