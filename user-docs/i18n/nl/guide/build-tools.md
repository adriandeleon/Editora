---
title: Build-tools
description: "Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, de Clojure CLI, Leiningen en Babashka krijgen elk een takentoolvenster in IntelliJ-stijl dat naar een gedeelde Uitvoer-console streamt."
source: 3e07b8f857c6
---

Elke gevonden buildtool krijgt een eigen **takentoolvenster** (de strook ervan verschijnt
als het markeringsbestand van de tool aanwezig is, standaard rechts vastgezet): een
doorzoekbare boom met de goals, scripts of doelen van de tool, met een mini-werkbalk
(Uitvoeren / Opnieuw laden / Stoppen / Aangepast uitvoeren…).
Dubbelklikken of Enter voert een taak uit, en de uitvoer stroomt naar het gedeelde venster **Uitvoer**,
dat **één tabblad per tool** heeft (aangemaakt bij de eerste run en
geselecteerd terwijl die draait), zodat twee builds die tegelijk draaien in aparte tabbladen blijven
in plaats van door elkaar te lopen. Een doorzoekbare actiepop-up is ook beschikbaar vanuit het
palet (`<tool>.showActions`, bijv. *Maven: Acties tonen*). `tool.<tool>` opent
het takenvenster; `tool.buildOutput` opent de Uitvoer-console. Het staat **standaard
aan**, en elke tool blijft inactief totdat zijn markeringsbestand is gevonden.

De console bevat meer dan builduitvoer. Naast een tabblad per buildtool
heeft hij een tabblad **CI** voor een [mislukt GitHub Actions-log](/docs/github), en een
tabblad **Git** en **GitHub** met een transcript van de `git` / `gh`-opdrachten
die Editora namens jou heeft uitgevoerd, elk met de uitvoer, exitcode en duur.

Terwijl een build draait, draait er een spinner naast de status en in de titel van zijn tabblad,
zodat een build in een tabblad waar je niet naar kijkt toch laat zien dat hij draait; een tabblad **Git**
draait terwijl een kloon binnenstroomt. In **Testresultaten** dekt de spinner ook
de compilatiestap voordat de eerste test rapporteert.

| Tool | Markering | Acties |
| --- | --- | --- |
| Maven | `pom.xml` | Lifecycle-fasen, profielen (drie standen: uit, `-P`, `-P!id`, met de voorwaarde die elk activeert), de gebonden goals van elke plug-in en zijn volledige lijst met goals, een schakelaar *Reactor* in een module, een sectie *Projecten* als de buildbestanden onder de root staan, en *Aangepast uitvoeren…* |
| npm (het venster **Pakketscripts**) | `package.json` | Eén item per `scripts`-naam, plus `install` / `ci` |
| Cargo | `Cargo.toml` | Standaardsubopdrachten, `[[bin]]` / `[[example]]`-doelen, en een `--release`-schakelaar |
| Go | `go.mod` / `go.work` | Standaardsubopdrachten over de hele module |
| Gradle | `build.gradle[.kts]` | Gangbare taken, plus *Alle taken laden…* |
| sbt | `build.sbt` | Gangbare taken (`compile`, `test`, `run`, `clean`, `package`, …), plus *Alle taken laden…*: `compile`, `test` en `run` van elk subproject |
| Mill | `build.mill` (of een `build.sc` van Mill 0.x) | `__.compile`, `__.test`, `clean` en `resolve _`, plus *Alle taken laden…*: `compile` en `run` van elke module, en elke testmodule |
| Scala CLI | `project.scala` | `compile`, `run`, `test`, `package`, `fmt` en `clean` over de projectmap |
| Clojure CLI | `deps.edn` | De aliassen die iets uitvoeren (`-M:test`, `-X:build`, `-T:build`), plus voorbereiden (`-P`), `deps tree`, `deps list` en het classpath |
| Leiningen | `project.clj` | `run`, `test`, `check`, `compile`, `jar`, `uberjar`, `install`, `deps`, `clean` |
| Babashka | `bb.edn` | Elke taak in `:tasks` (`bb run <task>`), plus `bb tasks` |

Maven, Gradle en Mill geven de voorkeur aan de eigen launcher `./mvnw` / `./gradlew` /
`./mill` van het project, en vallen terug op `mvn` / `gradle` / `mill` in je `PATH`. sbt
voert `sbt` uit en Scala CLI `scala-cli` uit je `PATH`; sbt voert elke taak uit als één
batchopdracht (`sbt compile`), die met sbt 2 de server van sbt op de
achtergrond start en die bewaart voor de volgende taak. *Alle taken laden…* voert de tool één keer uit
om de build op te sommen (`sbt projects`, `mill resolve __.compile`), wat de eerste keer
even duurt. Een `package.json`-project gebruikt zijn eigen pakketbeheerder
(npm, pnpm, yarn of bun); zie
[npm en andere pakketbeheerders](#npm-and-other-package-managers).

Een build voert code uit die de repository levert, met jouw rechten, naast de
taak die je kiest: een meegeleverde `./mvnw`, `./gradlew` of `./mill`, de plug-ins van de pom
en de bestanden onder `.mvn/`, elk Gradle-buildscript, `build.sbt` van sbt en
`project/` en `build.mill` van Mill (Scala die de build compileert en uitvoert),
`project.clj` van Leiningen en de plug-ins ervan, `:init` en
`:depends` van een Babashka-taak, de JVM-opties die een `deps.edn`-alias toevoegt (zoals een `-javaagent`),
de `build.rs`-scripts en procedurele macro's van Cargo, de macro's en compiler-plug-ins
die een Scala CLI-compilatie uitvoert, en de `pre`- en `post`-scripts van npm, install-hooks
en een yarn die de repository meelevert via `yarnPath` in `.yarnrc.yml`. Daarom
vraagt de **eerste build van welke soort ook** in een map die je niet hebt vertrouwd één keer om bevestiging,
of die nu de launcher van de repository zou uitvoeren of je eigen `mvn`, `sbt`,
`mill`, `lein`, `cargo` of `npm`. De prompt **Vertrouwen in werkruimte** somt op wat hij
heeft gevonden: het launcherscript, de plug-incoördinaten van de pom (de eerste acht, daarna
"en *n* meer"), de `.mvn/`-bestanden, de Gradle-buildscripts, de buildbestanden van sbt en Mill
met een `mill-build/`-metabuild, de optiebestanden van de launcher
(`.jvmopts`, `.sbtopts`, `.mill-jvm-opts`, `.lein-classpath`), de instellingen van Cargo en de
pakketbeheerder (`.cargo/config.toml`, `rust-toolchain.toml`,
`.npmrc`, `.yarnrc.yml`, `.pnpmfile.cjs`), en een `.editora/settings.json` van het project
die de buildopdracht vervangt, met de opdracht die het
instelt. Vertrouwen wordt onthouden
voor de map die de wrapper meelevert, anders het open project, en voor de
mappen daarbinnen; een module dekt nooit stilzwijgend een script één niveau hoger. De
kop van het takenvenster toont **Vertrouwd** of **Nog niet vertrouwd** met een
knop **Intrekken**. Dezelfde vraag komt vóór *Alle taken laden…*, Testresultaten,
de build vóór Uitvoeren en Debuggen, Uitvoeren en Debuggen op een bestand van een Leiningen-,
`deps.edn`-, `bb.edn`- of Scala CLI-project of van een sbt- of Mill-build, een npm-[uitvoerconfiguratie](/docs/run-debug#what-a-configuration-can-launch),
en
de classpath-terugval van Maven. Weigeren annuleert de run; er draait niets stillers
in de plaats. Bekijk of trek vertrouwen in onder
[Vertrouwde mappen](/docs/trusted-folders). Alleen voor Go-builds wordt niet
gevraagd: `go build` voert nooit code van een module uit, en `go run` en `go test`
voeren die uit omdat dat de taak is die je hebt gekozen.

Kies de JDK die voor Maven wordt gebruikt onder **Instellingen → Build-tools → Standaard-JDK**.
De keuzelijst vindt geïnstalleerde JDK's op de standaardlocaties van het platform en via SDKMAN, asdf, mise, Jabba en installaties die door JetBrains worden beheerd;
**Systeemstandaard** blijft `JAVA_HOME` / `PATH` gebruiken. De keuze levert zowel
`JAVA_HOME` als het bijbehorende `java`-programma aan Maven-taken, het bepalen van het Maven-classpath,
Uitvoeren en Debuggen van Java, en opdrachten vóór het starten, en dezelfde JDK
draait sbt, Mill, Scala CLI en Uitvoeren en Debuggen van Scala, de Maven van de wizard
[Nieuw Maven-project](/docs/maven#new-maven-project), en de
[Maven-server voor `pom.xml`](/docs/xml#pomxml-and-the-maven-server).
Een Java-bestand zonder buildtool (een los bestand, of een projectmap zonder
`pom.xml` of Gradle-build) draait en debugt er ook op, en het is de standaard-JDK
van de [Java-taalserver](/docs/java#language-server): de
JDK waarvoor hij die bestanden bouwt, waaruit hij JDK-bronnen toont en waarop hij Gradle-imports
uitvoert. Met **Systeemstandaard** gebruiken ze de `java` in je `PATH`. Een gewijzigde
Standaard-JDK bereikt een draaiende taalserver meteen, zonder herstart.
Een opgeslagen uitvoerconfiguratie kan hem overschrijven voor één project of start. Met
**Systeemstandaard** en geen `JAVA_HOME` gebruikt het programma dat een Maven-run start de
`java` in je `PATH`, wat misschien niet de versie is waarmee Maven compileerde.
De opdracht vóór het starten van een Java-uitvoerconfiguratie draait in de projectroot,
wat de werkmap van de configuratie ook is, zodat een `mvn compile`- of
`gradle classes`-stap het buildbestand vindt.

## De JDK, Maven, Gradle, sbt en GraalVM van het project

Een project kan zijn eigen JDK, Maven, Gradle, sbt en GraalVM noemen, zodat iedereen die
het opent met dezelfde versies bouwt. Editora leest ze, in deze volgorde voor
elke tool:

1. **De projectinstellingen van Editora** (`toolchain` in `.editora/settings.json`),
   alleen toegepast in een [vertrouwde map](/docs/trusted-folders).
2. **De bestanden van het project**, zoals [jkit](https://jkit-project.dev/) ze
   leest: `jkit.toml` (of `.jkit.toml`), of anders `.sdkmanrc`, `.tool-versions`
   (asdf, mise) en `.java-version` samen. Als jkit is geïnstalleerd, vraagt Editora
   het aan jkit zelf (`jkit status`), zodat de editor, je shells en CI het eens zijn;
   zonder jkit leest Editora de `.sdkmanrc`.
3. Je eigen keuze in Instellingen (de **Standaard-JDK** hierboven), anders `PATH`.

De JDK die zo wordt gevonden, draait Uitvoeren en Debuggen van Java, Maven- en Gradle-builds en de
Java-taalserver; de Maven, Gradle of sbt voert de builds van dat project uit als het
geen wrapper heeft. De versies worden gezocht onder wat jkit en SDKMAN hebben geïnstalleerd
en elke andere JDK op de machine. Als het project er een noemt die niet
is geïnstalleerd, zegt de statusregel dat één keer; **Java-toolchain: Tools van het project
installeren** (`toolchain.installProjectTools`) installeert hem met `jkit sync`.

**Java-toolchain: Project-JDK instellen…** (en Maven, Gradle, sbt, GraalVM) kiest een
installatie en vraagt waar de keuze moet worden bewaard: `jkit.toml` (geschreven door `jkit pin`,
overal door jkit gelezen), `.sdkmanrc`, of de projectinstellingen van Editora. Een nieuwe
`jkit.toml` neemt het voor jkit over van `.sdkmanrc`, `.tool-versions` en
`.java-version` van de map, dus de versies die die vastlegden, worden er eerst naartoe gekopieerd.
Kiezen voor **Mijn eigen (Instellingen)** verwijdert de keuze van het project uit alle drie.

### jkit

[jkit](https://jkit-project.dev/) installeert en wisselt JDK's, Maven, Gradle en
sbt. Editora stuurt het aan via de `--json`-uitvoer: elke jkit-opdracht staat in het
opdrachtpalet onder **Java-toolchain**, en in **Tools ▸ Java-toolchain**.
Ze zijn actief in het venster Geen project en in een project waarin Maven, Gradle,
sbt, Mill, Scala CLI of een Clojure-build is gevonden; in elk ander project zijn ze
grijs.

| Opdracht | jkit |
| --- | --- |
| JDK / GraalVM / Maven / Gradle / sbt installeren met jkit… | `jkit search`, `jkit install` |
| Project synchroniseren met jkit | `jkit sync` (eerst een proefrun; builds die jkit niet kan verifiëren alleen als jij dat zegt) |
| jkit-status tonen | `jkit status`: de vastgelegde versie van elke tool, wat hij kiest, en de hints van jkit |
| Installaties van jkit upgraden | `jkit upgrade` (nieuwste build van elke geïnstalleerde versie) |
| jkit-installaties tonen… / Standaard van jkit instellen… / Installatie van jkit verwijderen… | `jkit list`, `jkit use --global`, `jkit remove` |
| Oudere jkit-builds verwijderen… | `jkit prune` |
| jkit-instellingen… / Standaard JDK- of GraalVM-leverancier van jkit instellen… / Wisselen van jkit bij cd aan- of uitzetten | `jkit config` |
| jkit-setup (en netwerk) controleren | `jkit doctor` |
| jkit aan mijn shell toevoegen… | `jkit hook --install` |
| jkit bijwerken | `jkit self-update` |

**Instellingen → Build-tools → jkit** stelt het jkit-programma in (leeg vindt `jkit` in
`PATH`), toont of het is gevonden, en linkt naar **jkit-instellingen…** en
**Setup controleren**. De eigen instellingen van jkit (de standaardleveranciers, wisselen bij `cd`)
staan in `~/.jkit/config.toml` van jkit; een waarde die door een omgevingsvariabele is ingesteld,
wint daar en wordt getoond maar kan niet worden gewijzigd. De sectie Build-tools van
[Doctor](/docs/doctor) heeft een jkit-rij met het eerste probleem dat `jkit doctor` vindt.
Editora heeft jkit 0.4.0 of nieuwer nodig voor zijn instellingen en **jkit bijwerken**; een oudere
jkit meldt dat.

In een [extern project](/docs/remote#allowing-a-host-to-run-commands) starten Maven-,
Gradle-, npm-, Cargo- en Go-builds en testruns op de host, via dezelfde
SSH-verbinding, met uitvoer en Stoppen zoals bij een lokale build (de Uitvoer-console
neemt geen invoer: een build is niet interactief). De wrappers worden gezocht op de
host, en Java is die van de host zelf (of de **JDK-map** die voor die host is ingesteld in
Instellingen → Extern), nooit de lokale Standaard-JDK. Daar kan ook per host een **Maven**-opdracht worden ingesteld,
naast de JDK-map, voor een host waarvan de `PATH` de
verkeerde `mvn` vindt of geen.

Een project waarvan de tools [in een container draaien](/docs/remote#tools-in-a-container)
of, op Windows, [in een WSL-distributie](/docs/remote#tools-in-wsl-windows), voert
zijn builds en testruns daar op dezelfde manier uit, met de wrappers, Java en
omgeving die binnenin worden gevonden. De wrapper die daar draait, is de POSIX-`./mvnw` of
`./gradlew`, ook als Editora zelf op Windows draait.

Detectie parseert het markeringsbestand rechtstreeks, zonder shell-aanroep en zonder nieuwe
dependency, dus het is direct en offline. Zet elke tool aan of uit onder **Instellingen → Build-tools**.

De kaart van elke tool daar heeft een veld **Opdracht overschrijven** met **Bladeren…** en een
regel **Gedetecteerd** voor het programma dat een run gebruikt als het project geen wrapper heeft:
de overschrijving, of anders de eigen opdracht van de tool. Bijvoorbeeld *mvn: gevonden
(/usr/bin/mvn)* of *gradle: niet gevonden*. Een verkeerd gespelde overschrijving wordt toch opgeslagen;
de regel toont dat hij niet is gevonden. Daaronder zegt **Project** of het project van het
actieve bestand de tool gebruikt en, voor Maven en Gradle, welk programma een
build ervan echt uitvoert: *./mvnw (vertrouwd)*, *./mvnw (nog niet vertrouwd)*, *mvn
in PATH*, of de overschrijving. De sectie Build-tools van [Doctor](/docs/doctor)
zegt hetzelfde. De opdrachtrij is grijs zolang die tool is uitgeschakeld.

Dezelfde pagina heeft **Bouwen vóór Uitvoeren en Debuggen** (aan): in een Maven- of Gradle-project
compileren Uitvoeren, **Debuggen: Main-klasse debuggen…** en Debuggen op een uitvoerconfiguratie eerst
met de buildtool (`compile` of `compileJava`, of de testvariant voor
een klasse onder `src/test`), zoals beschreven onder
[De hoofdklasse van een project uitvoeren](/docs/run-debug#running-a-projects-main-class).
Een uitvoerconfiguratie met een eigen stap vóór het starten voert in plaats daarvan die stap uit.
Zet het uit en Uitvoeren start wat er in `target/classes` staat, terwijl Debuggen bouwt
met de Java-taalserver.

Debuggen op een bestand (**Debuggen: Starten / Hervatten** in een Java-bestand, of de Debug-▶ in de
marge) bouwt altijd met de Java-taalserver, en stopt bij compilatiefouten.
In een
Gradle-project schrijft de taalserver zijn klassen naar `bin/` in de projectmap,
dus voeg `bin/` toe aan je `.gitignore`. De Gradle-daemons die hij voor
zijn imports start, stoppen na 10 minuten zonder werk.

## Clojure

Een `deps.edn` krijgt een takenvenster **Clojure CLI**. Een alias met `:main-opts` wordt
getoond als `-M:<alias>`, een met `:exec-fn` als `-X:<alias>`, en een met alleen
`:ns-default` als de tool `-T:<alias>`; een alias die alleen dependencies of
paden toevoegt, voert op zichzelf niets uit en wordt niet getoond. De eigen opdrachten van de CLI volgen:
de dependencies downloaden (`clojure -P`), de dependencyboom en -lijst afdrukken,
en het classpath afdrukken.

Een `project.clj` krijgt een venster **Leiningen** met de gangbare `lein`-taken. Een
`project.clj` is Clojure-code, dus de aliassen ervan en de taken van de plug-ins worden niet
gelezen; voer ze uit met *Aangepast uitvoeren…*.

Een `bb.edn` krijgt een venster **Babashka** met één item per taak in `:tasks`,
in bestandsvolgorde, uitgevoerd als `bb run <task>`. Privétaken (een naam die begint met `-`)
worden weggelaten, zoals `bb tasks` ze weglaat.

De drie tools voeren `clojure`, `lein` en `bb` uit vanuit je `PATH`, of de
opdrachtoverschrijving in hun kaarten in Instellingen. Hun testtaken streamen naar de Uitvoer-console;
het venster Testresultaten leest de uitvoer van Clojure-testrunners niet. Een los
Clojure-bestand uitvoeren en debuggen wordt behandeld in
[Clojure-bestanden](/docs/clojure#running).

## npm en andere pakketbeheerders

De `package.json`-scripts staan in het toolvenster **Pakketscripts**
(`tool.npm`). Elke rij toont de naam van een script; beweeg de muis erover om de opdracht te zien die het
uitvoert. Voer er een uit met dubbelklikken of Enter. Scripts draaien als
`<manager> run <name>`, waarbij de beheerder die is welke het project gebruikt:

1. het veld `packageManager` van `package.json` (bijvoorbeeld `"pnpm@9.12.0"`);
2. anders het lockbestand: `pnpm-lock.yaml` → pnpm, `yarn.lock` → yarn, een `bun`-lockbestand
   → bun;
3. anders npm.

In een **werkruimte** (een monorepo) heeft een lidpakket geen eigen lockbestand, dus
zoekt Editora omhoog naar de werkruimteroot die het veld `packageManager`,
het lockbestand of een `pnpm-workspace.yaml` heeft, en stopt bij de projectroot. Een lid
van een pnpm-werkruimte voert daarom pnpm uit, niet npm, en krijgt nooit
`npm install` aangeboden. `install` vanuit een lid draait in de map van het lid; pnpm, yarn
en npm 7 of nieuwer vinden de werkruimteroot zelf. Uitvoerconfiguraties van
het type npm gebruiken dezelfde beheerder.

De opdrachten zijn **Pakketscripts: Acties tonen** (`npm.showActions`),
**Pakketscripts: Aangepaste taak/taken uitvoeren…** (`npm.runCustom`), **Pakketscripts:
Stoppen** (`npm.stop`), **Pakketscripts: Laatste opnieuw uitvoeren** (`npm.rerunLast`) en
**Pakketscripts: package.json vernieuwen** (`npm.refresh`). **Beeld: Pakketscripts
in-/uitschakelen** (`view.toggleNpmSupport`) zet het venster, de actiepop-up
en het Uitvoer-tabblad ervan aan of uit.

De kaart **Node.js** in **Instellingen → Build-tools**, net
boven de npm-kaart, heeft het veld **Node.js**: de Node.js voor Uitvoeren, npm-scripts,
Debuggen, de taalservers en HTTP-scripts. Leeg gelaten gebruikt Editora `node`
in je `PATH`. De `.nvmrc` of `.node-version` van een project wint van het veld
als nvm die versie heeft (zie
[Welke Node.js draait](/docs/javascript-typescript#running)). De kaart kan worden bewerkt
terwijl JavaScript-debugging is uitgeschakeld.

De npm-kaart op dezelfde pagina noemt de beheerder
die het actieve project gebruikt en waarom, bijvoorbeeld *pnpm (pnpm-lock.yaml)*. De
**Opdracht overschrijven** ervan geldt alleen als die dezelfde beheerder noemt, of een
eigen wrapperscript is; een overschrijving van `npm` laat een pnpm- of yarn-project
geen npm uitvoeren.

Het venster toont altijd de eigen `package.json` van het project: een bestand openen binnen
`node_modules` schakelt het niet over naar de scripts van die dependency.

![package.json open naast het toolvenster Pakketscripts: buildroot npm, een filterveld, de sectie Scripts met start, build, test en lint, en een sectie Veelgebruikt met install en ci](/screenshots/docs/package-scripts.png "Pakketscripts toont de scripts uit de package.json van het project, plus install en ci; dubbelklikken voert er een uit.")

**Als er iets ontbreekt,** zegt de Uitvoer-console hoe je het oplost in plaats van
een fout uit Java te tonen:

- een ontbrekende npm zegt dat je Node.js moet installeren (npm komt ermee mee);
- een ontbrekende pnpm of yarn zegt welk bestand erom vroeg, en dat je
  `corepack enable` moet uitvoeren (corepack komt met Node.js mee) of hem moet installeren;
- een ontbrekende bun zegt dat je hem moet installeren vanaf bun.sh;
- een script dat mislukt terwijl het pakket geen `node_modules` heeft, stelt voor om
  eerst `<manager> install` uit te voeren;
- een `package.json` die niet kan worden gelezen, zegt waar de fout zit.

Runs streamen naar het tabblad **Pakketscripts** van het venster Uitvoer, dat
de kleuren toont die het script afdrukt en de Node.js waaronder het draait, zoals
**Node.js 24.18.1**. Het tabblad, en de Uitvoeren-console van een configuratie voor een npm-script,
beginnen met de opdrachtregel die draait, en de statusbalk noemt
de beheerder die draaide, bijvoorbeeld *pnpm is succesvol voltooid*.

Scripts gebruiken dezelfde Node.js als [Uitvoeren](/docs/javascript-typescript#running): de
map van die Node.js komt eerst in de `PATH` van het script, en de npm ernaast draait.
Dus de `node` die de eigen opdrachten van een script aanroepen, is ook dezelfde Node.js. Stoppen
stuurt eerst Ctrl+C (SIGINT), zodat het script en zijn kindprocessen kunnen
opruimen.

## Meer over builds

- [Maven](/docs/maven): het toolvenster Maven: wat de boom leest, profielen, modules, elk plug-in-goal, het menu Bouwen en de Uitvoer-console, nieuwe Maven-projecten en versies bijwerken.
- [Testrunner](/docs/test-runner): tests uitvoeren en debuggen vanuit de marge of het venster Testresultaten, met live resultaten, mislukte tests opnieuw uitvoeren, en Java-, Python-, JavaScript-, Go-, Rust- en andere frameworks.
