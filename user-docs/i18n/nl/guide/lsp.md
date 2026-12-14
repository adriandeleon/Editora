---
title: Taalservers (LSP)
description: "29 taalservers: hoe Editora ze vindt en installeert, workspace-roots, servers op een externe host of in een container, en wat je doet terwijl er een bezig is."
source: 0c6455c3e758
---

Editora spreekt het **Language Server Protocol**, dus met een geïnstalleerde server
krijg je echt taalbegrip. LSP staat **standaard aan**: elke server start zodra hij
is geïnstalleerd, en een bestand waarvan de server ontbreekt, biedt aan hem te installeren. In een
map die je niet hebt vertrouwd, wachten servers die de build van het project zouden uitvoeren
(zie [Servers die de build van een project laden](#servers-that-load-a-projects-build)).
De hoofdschakelaar is **LSP inschakelen (taalservers)** in **Instellingen → LSP**.

Deze pagina gaat over het vinden, installeren en draaien van servers. Wat elke server
biedt, staat op [Code navigeren en lezen](/docs/lsp-navigation) en
[Code wijzigen met een server](/docs/lsp-editing). Wat eigen is aan één taal
(de instellingen van de server, extra refactorings, projectopzet, uitvoeren en
debuggen) staat op de pagina van die taal: [Java](/docs/java),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[HTML](/docs/html), [CSS & JSON](/docs/html-css-json), [XML & pom.xml](/docs/xml),
[Shell & Bash](/docs/shell), [Kotlin](/docs/kotlin), [Groovy](/docs/groovy),
[Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure), [Go](/docs/go),
[Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[PowerShell](/docs/powershell), [Dart](/docs/dart), [Lua](/docs/lua) en
[Typst](/docs/typst#language-server). Talen waarvan de server niets
bijzonders nodig heeft (YAML, TOML, Dockerfile, SQL, Terraform en Astro) worden beschreven
onder [Servers zonder eigen pagina](#servers-without-a-page-of-their-own).

## Terwijl de server bezig is

Servers die langlopend werk melden via het voortgangskanaal van LSP (jdtls
die een project importeert en indexeert, gopls die packages laadt, de eerste
controle van rust-analyzer) sturen de laadbalk in de statusbalk aan en tonen wat ze doen, met een
titel en percentage, in het berichtgebied (echo area). Elk bericht begint met de naam van de
server waar het vandaan komt, bijvoorbeeld `bash-language-server: …`.

Het opstarten eindigt met een regel die zegt dat het klaar is, zoals
`jdtls: Loaded and ready`. Die verschijnt zodra de server gereed is en even geen openstaand werk
meer heeft; voor jdtls is dat na de projectimport, niet bij zijn eigen eerdere
"Ready". Daarna wordt achtergrondwerk (diagnostiek na een bewerking, een zoekopdracht) alleen
getoond als het na dat moment nog loopt, en werk dat getoond is,
eindigt met weer een gereedregel, zodat de laatste regel nooit leest als een taak die
onafgemaakt is gebleven. Werk dat een gereede server begon maar nooit als klaar meldde, geldt als
afgelopen zodra de server 30 seconden stil is geweest, dus de gereedregel en het
einde van de laadbalk komen altijd. Een regel die de zojuist getoonde herhaalt, wordt
overgeslagen.

Het item **LSP** in de statusbalk noemt de server van het bestand vooraan en wat hij
doet: **LSP: jdtls · start**, **· bezig** terwijl hij importeert of indexeert,
**· reageert niet** als zijn verzoeken een time-out krijgen, en niets na de naam
zodra hij gereed is. Als de server is opgegeven (hij bleef crashen, zijn
verzoeken mislukten of hij weigerde te starten), blijft het item staan, gemarkeerd als **· gestopt**. Klik
erop voor een menu: die server opnieuw starten, zijn log tonen, Problemen openen, Doctor, of zijn
instellingen. De laadbalk volgt dezelfde server: als de server van een ander bestand
zijn werk afrondt, stopt hij niet.

*LSP: Serverlog tonen…* (`lsp.showServerLog`) opent wat een server zei, die van het
actieve bestand tenzij je een andere kiest: wat hij naar stderr schreef, elk logbericht
dat hij stuurde (ook de Info-berichten, die de Applicatielog weglaat) en
zijn meldingen. Een server die crashte of werd gestopt, houdt zijn laatste log tot
een andere van dezelfde soort eindigt.

Externe bestandswijzigingen worden doorgegeven aan de draaiende servers, zodat het projectmodel
van een server actueel blijft na een `git checkout`, een branchwissel, een CLI-build
of een bewerking in een externe editor. In een venster zonder project, en voor een
server waarvan de map buiten het project ligt, houdt Editora de map van de server
zelf in de gaten (verborgen mappen, `node_modules`, `__pycache__` en virtuele omgevingen
uitgezonderd), zodat een module die door `git` of een terminal is gemaakt, zonder herstart wordt gevonden.
Een server die halverwege de sessie wegvalt (een crash, een
OOM-kill, een mislukte handshake), wordt gemeld in de statusbalk, zijn verouderde
diagnostiek wordt gewist, en hij wordt opnieuw gestart voor de betrokken bestanden, met een limiet zodat een
server die blijft crashen niet eindeloos opnieuw wordt gestart.

Een server die een verzoek *beantwoordt* met een interne fout, wordt niet aangezien voor
een server die niets te zeggen heeft. De fout wordt gelogd met de eigen details van de server, en
de eerste mislukking van elk soort verzoek wordt gemeld in de statusbalk, zoals
`lemminx-maven: internal error on hover — see the log`. Hover zegt dan
*Hover mislukt: …* met de reden in plaats van "Geen documentatie bij de cursor".
Drie interne fouten op rij zonder goed antwoord ertussen stoppen de
server alleen voor dat project: dezelfde server op een ander project blijft
draaien. De statusbalk meldt het, Doctor toont de server als waarschuwing met de
reden, en *LSP: Server opnieuw starten…* (`lsp.restartServer`) probeert het opnieuw. Een antwoord dat alleen zegt dat de positie van het verzoek verouderd is (wat een
snelle bewerking kan veroorzaken) of dat de server de functie niet heeft, wordt gemeld, maar
stopt de server nooit.

Een server die zelf een foutmelding stuurt, zoals *Failed to load workspace*
van rust-analyzer, toont die als fout en houdt hem in de
Berichtenlog, in plaats van als statusregel die door de volgende wordt vervangen.

Een Java-debugsessie draait binnen de Java-taalserver. *Taalservers opnieuw
starten* vraagt het eerst voordat het er een beëindigt, en een herstart die Editora zelf zou doen
(na het installeren van Lombok, als de bundel van de debugger verandert, als je de
map vertrouwt of de opdracht van de server wijzigt), wacht tot de debugsessie eindigt.
Het intrekken van het vertrouwen van een map stopt de server meteen.

## Servers worden automatisch gedetecteerd, nooit meegeleverd

Editora levert geen taalservers mee. Het zoekt elke server op je `PATH` (een
veld in Instellingen kan de opdracht per server overschrijven) en gebruikt hem als hij er is.
Negenentwintig servers worden ondersteund:

- **Java** (`jdtls`), **TypeScript / JavaScript** (`typescript-language-server`),
  **Python** (`pyright-langserver`), **Go** (`gopls`), **Rust**
  (`rust-analyzer`), **C / C++** (`clangd`), **C#** (`csharp-ls`)
- **Ruby** (`ruby-lsp`), **PHP** (`phpactor`), **Kotlin**
  (de Kotlin LSP van JetBrains, `kotlin-lsp`), **Groovy** (`gls`, uit gvy), **Clojure** (`clojure-lsp`),
  **Scala** (Metals), **Lua** (`lua-language-server`), **Elixir** (ElixirLS, `elixir-ls`),
  **PowerShell** ([PowerShell Editor Services](/docs/powershell#language-server), op `pwsh`),
  **Dart** ([de analysis server van Dart](/docs/dart#language-server), `dart language-server`)
- **Astro** (`astro-ls`), **HTML** (`vscode-html-language-server`), **CSS**
  (`vscode-css-language-server`), **JSON** (`vscode-json-language-server`),
  **YAML** (`yaml-language-server`), **XML** (`lemminx`), **Bash**
  (`bash-language-server`), **Dockerfile** (`docker-langserver`), **SQL**
  (`sqls`), **Terraform** (`terraform-ls`), **TOML** (`taplo`), **Typst**
  (`tinymist`)

De servers voor HTML, CSS en JSON komen uit één npm-package,
**vscode-langservers-extracted** (de servers die uit VS Code zijn gehaald), dus één
installatie levert alle drie; zie [CSS & JSON](/docs/html-css-json#language-servers)
en [Installeren](/docs/html-language-server#installing-it) op de HTML-pagina.

Er is ook een **Maven-bewuste `pom.xml`-server** (JVM-lemminx plus de
extensie lemminx-maven), getoond als **lemminx-maven** in Instellingen, Doctor en
de statusbalk, waar de XML-server **lemminx** heet. Een `pom.xml` in een vertrouwde
map krijgt daarvan aanvulling voor dependencies, plug-ins en GAV, terwijl elk ander XML-bestand
de snelle native lemminx houdt; zie
[pom.xml en de Maven-server](/docs/xml#pomxml-and-the-maven-server).

### Servers zonder eigen pagina

Deze servers hebben niets nodig buiten wat deze pagina beschrijft. Elk heeft een kaart in
**Instellingen → LSP** met zijn opdracht en een knop **Installeren…**:

| Taal | Server | Bestanden | Geïnstalleerd met |
| --- | --- | --- | --- |
| YAML | `yaml-language-server` | `.yaml`, `.yml` | npm |
| TOML | `taplo` | `.toml`, zoals `Cargo.toml` en `pyproject.toml` | npm |
| Dockerfile | `docker-langserver` | `Dockerfile` en `Containerfile`, ook met een achtervoegsel zoals `Dockerfile.dev` | npm |
| SQL | `sqls` | `.sql` | `go install` (vereist Go) |
| Terraform | `terraform-ls` | `.tf`, `.tfvars`, `.hcl` | een gedownloade release |
| Astro | `astro-ls` | `.astro` | npm, met een TypeScript-SDK (zie [Installeren met één klik](#one-click-install)) |

Ze geven wat de server biedt: diagnostiek, aanvulling, hover, de outline
en, waar de server opmaakt, Document opmaken. De grammatica's die deze
bestanden kleuren, staan onder [Ondersteunde talen](/docs/languages#supported-languages).

**Instellingen → LSP** toont de servers van één taal tegelijk: kies die bij
**Taal**. Een zoekopdracht in Instellingen negeert die keuze en toont elke taal
met een treffer. Elke server heeft daar een kaart: zijn aan/uit-schakelaar, zijn
opdrachtveld met **Bladeren…**, en een regel **Gedetecteerd** zoals *jdtls: found
(/usr/bin/jdtls)* of *rust-analyzer: not found*, met een knop **Installeren…**
zolang hij ontbreekt. Een lege opdracht gebruikt het programma op je `PATH`. Zolang
**LSP inschakelen (taalservers)** uit staat, zijn de kaarten grijs en zegt een opmerking dat je
het moet aanzetten. De schakelaars voor inlay-hints, codelenzen en de andere serverfuncties
staan in de kaart **Functies van de taalserver** op Instellingen → Code-aanvulling;
de LSP-pagina verwijst daarheen.
[Doctor](/docs/doctor) meldt dezelfde detectie voor elke
ingeschakelde server op één plek.

### Eigen taalservers

Een taal waarvoor Editora geen server heeft, kan er een van jou krijgen: elk programma dat
het Language Server Protocol spreekt over standaardinvoer en -uitvoer. Voer
**LSP: Taalservers bewerken** (`lsp.editCustomServers`) uit; het opent
`language-servers.json` in de [configuratiemap](/docs/configuration#config-directory),
de eerste keer geschreven met een voorbeeld met commentaar:

```jsonc
{
  "servers": [
    {
      "id": "zls",
      "name": "ZLS",
      "command": ["zls"],
      "languages": ["zig"],
      "rootMarkers": ["build.zig", ".git"],
      "initializationOptions": {},
      "settings": { "zls": { "enable_snippets": true } }
    }
  ]
}
```

- `command` is het programma met zijn argumenten, elk als eigen string. Een kale naam wordt
  op je `PATH` gezocht.
- `languages` zijn taal-id's van de editor: een van Editora (de naam in de
  statusbalk) of een van [jou](/docs/languages#languages-of-your-own). Een taal die een
  van de servers van Editora bedient, blijft bij die server; om er een ander programma voor te draaien,
  wijzig je de opdracht van die server in Instellingen → LSP.
- `rootMarkers` zijn de bestanden die de root van een project markeren: de dichtstbijzijnde map
  boven een bestand die er een heeft, is de workspace van de server. Zonder deze is het de
  repository (`.git`).
- `initializationOptions` wordt verstuurd als de server start. `settings` beantwoordt
  de `workspace/configuration`-verzoeken van de server per sectie (`zls`, of
  `zls.enable_snippets`), en wordt verstuurd als `workspace/didChangeConfiguration`.
- `"enabled": false` houdt een server in het bestand zonder hem te starten.

Het bestand opslaan in Editora start de servers die het toevoegt en stopt de servers die het
weghaalt. Instellingen → LSP toont je servers bovenaan de pagina, met
**Bewerken…** om het bestand te openen, en [Doctor](/docs/doctor) controleert elk ervan zoals het
die van Editora zelf controleert: of het programma wordt gevonden en of het blijft
falen. De knop **Instellingen…** daar opent `language-servers.json`. Een server van jou krijgt wat Editora elke server geeft: diagnostiek
in Problemen, aanvulling, hover, Ga naar definitie, verwijzingen, hernoemen, codeacties,
opmaak en de rest, voor zover de server ze biedt. Hij draait ook op een
[externe host](#language-servers-on-a-remote-host) of in een container, met
daar dezelfde opdracht. Het bestand hoort bij de configuratiemap; een project kan
geen servers toevoegen.

Een [plug-in](/docs/plugins#languages-and-language-servers) kan een server meebrengen in
dezelfde vorm, en die draait zoals de jouwe: alleen zolang LSP aan staat, met dezelfde
Doctor-controles, en vermeld in Instellingen → LSP en Doctor met de naam van de plug-in. Een
server van jou wint van die van een plug-in: een met hetzelfde `id` vervangt hem (dus
`{"id": "<its id>", "command": ["x"], "languages": ["x"], "enabled": false}`
schakelt hem uit zonder de plug-in uit te schakelen), en een taal die jouw server
bedient, blijft bij de jouwe. De server van een plug-in neemt nooit een taal over die een van de
servers van Editora bedient.

### Overschrijvingen per project

Een project kan een `.editora/settings.json` committen die vastlegt **welke server er voor
een taal draait en of hij draait**, wat je globale voorkeur overschrijft voor
iedereen die dat project opent. Het kan ook de
[opties van de Bash-server](/docs/shell#bash-server-options) instellen en die van de
[HTML-server](/docs/html-language-server#settings--lsp--html). Zo kan de ene repository een
JDK 17-server nodig hebben en een andere een JDK 25-server, zonder dat iemand eraan hoeft te denken een
instelling om te zetten bij het wisselen. Hetzelfde bestand kan ook inspringing,
linialen, buildopdrachten en debuggerprogramma's instellen; zie
[projecten](/docs/workspace#settings-a-project-can-commit) en de volledige lijst in
[Configuratie](/docs/configuration#inside-a-project).

Omdat die opdrachten programma's zijn die op je machine draaien, gelden ze alleen
in een **vertrouwde map**. In een niet-vertrouwde map worden de serveropdrachten van het project
(en elke poging om een server weer in te schakelen die jij hebt uitgezet) genegeerd tot je
*Project: Instellingen van dit project vertrouwen* (`lsp.trustProjectSettings`) uitvoert.

Instellingen → LSP toont je eigen opdrachten. Als het project in het venster
een server overschrijft, zegt de kaart van die server dat: welke opdracht het project draait,
welke opdracht het vraagt te draaien tot je het vertrouwt, of dat het de server aan- of
uitzet.

De `.editora/settings.json` van een extern project wordt niet gelezen; stel de opdracht van een server
voor een host in plaats daarvan in bij Instellingen → Extern (zie
[Taalservers op een externe host](#language-servers-on-a-remote-host)).

### Servers die de build van een project laden

Sommige servers voeren de eigen code van het project uit alleen al om het te laden: de
scripts van een Gradle-build, Maven-buildextensies, Rust-buildscripts en procedurele macro's, een
`Gemfile` en Ruby LSP-add-ons, MSBuild-projecten, Leiningen, de eigen
npm-packages van een project, Terraform-providers, een Composer-autoloader. In een map die je
niet hebt [vertrouwd](/docs/trusted-folders), houdt Editora dat tegen:

| Server | In een niet-vertrouwde map |
| --- | --- |
| Java (jdtls) | Start zonder de Maven- of Gradle-build. Syntaxcontroles, de typen van de JDK en navigatie binnen het bestand werken nog. |
| Kotlin | Wacht als de map een `pom.xml`, `build.gradle(.kts)` of `settings.gradle(.kts)` heeft. |
| Groovy | Wacht als de map, of een map één niveau lager, een Gradle- of Maven-build (of de wrapper daarvan) of een `.bsp`-map heeft, of als een bovenliggende map een `settings.gradle(.kts)` heeft: de server resolvet de dependencies van de build bij het starten. |
| Spring Boot | Niet gebruikt: een Spring Boot-`application.properties` of `.yml` blijft op de server van zijn gewone taal. De server bouwt het Maven-model van het project, of zijn Gradle-model, wat de buildscripts uitvoert. |
| Scala (Metals) | Wacht als de map een `build.sbt`, `build.sc`, `build.mill`, `build.mill.yaml` of `project.scala` heeft, of een `.bsp`- of `.bloop`-map. |
| Rust (rust-analyzer) | Wacht als de map of een map één niveau lager (puntmappen en `build/` inbegrepen) een `Cargo.toml` of `rust-project.json` heeft, of als een bovenliggende map er een heeft. |
| Ruby (Ruby LSP) | Wacht altijd: de server laadt elke Ruby LSP-add-on (`ruby_lsp/**/addon.rb`) overal in de map, en draait Bundler op een `Gemfile` hier of in een bovenliggende map. |
| C# (csharp-ls) | Wacht als de map, of een map tot twee niveaus lager, een solution, een projectbestand of `Directory.Build.props`/`.targets` heeft, of als een bovenliggende map `Directory.Build.props`/`.targets` heeft. |
| Clojure (clojure-lsp) | Wacht als de map een `project.clj`, `build.boot`, `shadow-cljs.edn` of `.lsp/config.edn` heeft (die de classpath-opdracht kan noemen). Een `deps.edn` of `bb.edn` wordt als data gelezen en houdt hem niet tegen. |
| Dart (analysis server) | Wacht als de map of een bovenliggende map een `analysis_options.yaml` heeft, die analyzer-plug-ins kan noemen die de server uitvoert. |
| Elixir (ElixirLS) | Wacht als de map een `mix.exs` heeft: de server compileert het Mix-project, en `mix.exs` is Elixir-code. |
| Astro (astro-ls) | Wacht als de map of een bovenliggende map een `node_modules` heeft: de server laadt daaruit de frameworkpackages en Prettier van het project. |
| Terraform (terraform-ls) | Wacht als een module tot drie niveaus lager een `.terraform`-map heeft: de server start de daar geïnstalleerde providers voor hun schema's. |
| PHP (Phpactor) | Wacht als de map een `vendor/autoload.php`, `.phpactor.json` of `.phpactor.yml` heeft: de server laadt de Composer-autoloader, en zijn configuratie kan tools uit `vendor/bin` aanzetten. |

Een map die te groot is om helemaal te doorzoeken (meer dan 400 mappen), wordt geacht een
build te hebben, zodat de server wacht in plaats van te starten op een map die niet volledig is bekeken.

Een bestand in een van deze talen zegt dat, met **Map vertrouwen** en **Niet
nu**. De knop vertrouwt de map meteen; **Wat staat vertrouwen toe?**
naast het bericht somt alles op wat vertrouwen de map laat uitvoeren, en vraagt het daar.
**Werkruimte: Deze map vertrouwen** stelt dezelfde vraag. Tot dan zegt de
statusbalk dat de server draait zonder de build van het project (alleen syntaxcontroles).
Vertrouwen start de server opnieuw met de build; het vertrouwen weghalen in Instellingen → Geavanceerd →
Vertrouwde mappen stopt hem weer. Een los bestand zonder build ernaast start zijn
server zoals gewoonlijk. Andere servers, waaronder Pyright, worden niet tegengehouden.

## Installeren met één klik

Als een server niet is geïnstalleerd, kan Editora hem voor je ophalen. Elke server op
twee na wordt gedekt via een van de kanalen hieronder, per server gekozen. De twee
uitzonderingen komen met iets wat je zelf installeert: de analysis server van **Dart**
is onderdeel van de Dart-SDK (en dus van die van Flutter), en de server van **PowerShell**,
PowerShell Editor Services, komt uit de PowerShell-extensie van VS Code of de
release-zip ervan (zie [PSES installeren](/docs/powershell#installing-pses)). De
kanalen:

- **npm**-packages (Astro, Bash, YAML, Dockerfile, TOML, Python/Pyright),
  waarvoor Node nodig is.
- **Vastgepinde npm-packages** voor TypeScript / JavaScript, typescript-language-server
  5.3.0 en TypeScript 5.9.3, met npm geïnstalleerd in de eigen map van Editora
  in plaats van globaal (zie [TypeScript en JavaScript](/docs/javascript-typescript#language-server)).
  Ze hebben Node nodig.
- Een **vastgepind npm-package** voor HTML, CSS en JSON, vscode-langservers-extracted
  4.10.0, met npm geïnstalleerd in de eigen map van Editora in plaats van globaal
  (zie [Installeren](/docs/html-language-server#installing-it)). Het heeft Node nodig.
- **Toolchain**-installaties die de eigen pakketbeheerder van de taal gebruiken (Go, Ruby,
  C#, Rust, PHP, en SQL, waarvan `sqls` installeert met `go install`), die alleen draaien
  als die toolchain al op je `PATH` staat.
- **Binaire** releases die per OS/architectuur worden gedownload (clangd, terraform-ls,
  Lua, en tinymist voor Typst), elk gecontroleerd tegen de SHA-256 die de uitgever
  vermeldt (de release-digest van GitHub, of de `SHA256SUMS` van HashiCorp) en uitgepakt
  in je configuratiemap. Een download die niet overeenkomt, wordt niet geïnstalleerd.
- **ElixirLS**, de Elixir-server en -debugger in één, uit zijn vastgepinde 0.31.1-release-zip,
  gecontroleerd tegen zijn SHA-256 (**Installeren…** op de Elixir-kaart van
  **Instellingen → Debugging**). De eerste start compileert hem met jouw Elixir,
  wat een minuut of twee duurt. Hij compileert ook je Mix-project, dus hij wacht
  tot je de map vertrouwt.
- Een **vastgepinde native binary** voor lemminx, de XML-server, uit één vscode-xml-release,
  waarbij zowel de zip als het programma worden gecontroleerd tegen de
  SHA-256 van de release (zie [lemminx installeren](/docs/xml#installing-lemminx)).
- Een **vastgepinde release** voor de Java-server, Eclipse JDT LS (de versie staat
  onder [De Java-server en je project](/docs/java#language-server)),
  gecontroleerd tegen zijn vastgepinde SHA-256 en uitgepakt in je configuratiemap. Een eerder geïnstalleerde server houdt zijn versie tot
  je hem opnieuw installeert.
- Een **vastgepinde distributie** voor de Kotlin-server, gecontroleerd tegen zijn gepubliceerde
  checksum. Het is ongeveer 370 MB om te downloaden en ongeveer 1,2 GB eenmaal geïnstalleerd,
  omdat hij zijn eigen Java-runtime meebrengt, dus Editora vraagt het eerst voordat het begint.
- Een **JVM-zip met zijn dependencies** voor de Maven-bewuste `pom.xml`-server, die
  een JDK nodig heeft, plus drie jars uit Maven Central die de zip weglaat, elk
  gecontroleerd tegen zijn gepubliceerde checksum. De server wordt gestart en krijgt één
  verzoek voordat de installatie wordt behouden.
- Een **enkele jar** voor de Groovy-server (`gls`, uit gvy), vastgepind op één release en gecontroleerd
  tegen zijn gepubliceerde checksum. Hij draait op de JDK die is gekozen voor builds en uitvoeren
  (Java 17 of later).
- Een **vastgepinde native binary** voor clojure-lsp, één per OS en architectuur, elk
  gecontroleerd tegen zijn SHA-256 voordat hij wordt uitgepakt. Hij heeft geen JVM nodig.
- **Coursier** voor Metals, de Scala-server, die alleen als Maven-artefacten
  wordt gepubliceerd: Editora downloadt de launcher van coursier (vastgepind, en gecontroleerd tegen
  zijn gepubliceerde checksum), die de jars van Metals in je configuratiemap ophaalt.
  Hij draait op de JDK die is gekozen voor builds en uitvoeren (Java 17 of later).

Er zijn drie ingangen: een knop **Installeren…** per server in **Instellingen → LSP**, een
**banner** in de editor als je een bestand opent waarvan de server ontbreekt (zet die aansporing
uit met `view.toggleInstallPrompts`; zijn **Niet nu** geldt voor elk bestand van
die soort in het venster), en de kiezer **Installeren: Taalserver…**
(`install.languageServer`). Na het installeren wordt de server automatisch gedetecteerd
en wordt hij actief zonder herstart. Editora installeert nooit de onderliggende runtimes
(Node, Python, Go, …); als er een ontbreekt, zegt het welke je eerst moet installeren.

Een server die Editora niet kan installeren (die van Dart, die van PowerShell, of een van jou in
`language-servers.json`), krijgt ook een banner als hij is ingeschakeld maar niet
gevonden: die noemt het programma waar Editora naar zocht, en de knop opent waar die
opdracht wordt ingesteld (de kaart van de server in Instellingen → LSP, of `language-servers.json`
voor een van jou). **Niet nu** werkt zoals bij Installeren.

**LSP: Server in-/uitschakelen…** en **LSP: Serveropdracht instellen…** tonen elke server op
naam, de jouwe als laatste; een van de jouwe kiezen opent `language-servers.json`, waar zijn
schakelaar en opdracht staan. Een opdracht die je daar instelt en die niet op je
`PATH` staat en ook geen uitvoerbaar bestand is, wordt toch opgeslagen (ze kan bedoeld zijn voor een externe
host), en de statusbalk waarschuwt dat de server misschien niet start.

De Bash-server lint met ShellCheck en maakt op met shfmt, die hij niet
zelf installeert. Editora installeert die twee apart; zie
[ShellCheck en shfmt](/docs/shell#shellcheck-and-shfmt).

Installeren over een bestaande versie heen kun je veilig opnieuw proberen. Een gedownloade server wordt
naast de geïnstalleerde uitgepakt en vervangt die pas als hij compleet is en
de verwachte tool is, zodat een mislukte of onderbroken installatie de werkende
versie laat staan.

Voor Astro zoekt het opstarten ook de TypeScript-SDK op die `astro-ls` nodig heeft,
of die nu in de workspace is gehoist of de eigen TypeScript 5.9.3 van Editora is, dezelfde
kopie die de [TypeScript / JavaScript-server](/docs/javascript-typescript#language-server)
gebruikt. Een TypeScript-SDK binnen het project wordt alleen geladen uit een vertrouwde
map; anders gebruikt Editora zijn eigen SDK of die naast de server, of start het
de server niet tot je de map vertrouwt. De vertrouwensvraag noemt de SDK als de map een
`astro.config.*` heeft of er een `.astro`-bestand open is.

## Workspace-roots en levensduur

Een server draait één keer per workspace-root. De root is het actieve project, anders de
dichtstbijzijnde buildmarkering (`pom.xml`, `package.json`, `go.mod`, `Cargo.toml`, enzovoort),
anders de map van het bestand. Bestanden van dezelfde taal in één project delen
één server. Python zoekt eerst naar zijn eigen markeringen, en een Python-subproject
binnen een project krijgt een eigen server; zie
[Python-subprojecten](/docs/python#python-sub-projects).
Een HTML-pagina zonder project, en zonder `package.json` of `.git` erboven (een in
je thuismap of daarboven telt niet), heeft haar root in de root van haar site, volgens
dezelfde regel die HTML Live Preview gebruikt: de dichtstbijzijnde map met een
`index.html`, en dan verder omhoog zolang de map erboven er ook een heeft, nooit tot in je
thuismap, Downloads, Bureaublad, Documenten of een tijdelijke map. Zo deelt de hele
statische site één server, worden haar `/css/…`-links gevonden, en zijn Ctrl-klik en
de browser het eens. Een pagina met een `package.json` of `.git` erboven heeft haar root
daar, terwijl de preview nog steeds de root van haar site serveert, dus de twee zijn het
alleen eens als die map de root van de site is (zie
[Wat wordt geserveerd](/docs/html-live-preview#what-is-served)). Ga naar definitie op een `/…`-link
en de markupcontroles gebruiken de root van de server voor een pagina buiten het project,
ook als er geen server draait.

Een bestand direct in je thuismap, de map voor tijdelijke bestanden of bovenaan
een schijf (`~/.bashrc`, `/tmp/x.sh`) heeft die hele map als root. Editora
zegt de Bash-server dat hij zo'n map niet naar andere scripts moet doorzoeken, zodat het openen van
één los bestand niet je hele thuismap doorloopt. Het bestand zelf krijgt nog steeds
diagnostiek, aanvulling en navigatie.

**Eén serverproces kan meerdere roots bedienen.** Een server die workspace-mappen
aanneemt terwijl ze komen en gaan (Pyright, gopls, rust-analyzer, yaml-language-server
en andere die dat bij het starten zeggen), krijgt een tweede root van hetzelfde venster
als nog een workspace-map in plaats van een tweede proces: een Python-subproject,
of een Go-bestand uit een andere repository. Elke root houdt zijn eigen instellingen, zoals
de eigen `.venv` van een Python-subproject, en zijn diagnostiek en Ga naar definitie
werken als voorheen. Een root verlaat de workspace van de server drie minuten nadat zijn
laatste bestand is gesloten, en komt terug als je er weer een opent. De servers voor Java, XML, Maven,
HTML, Bash, TypeScript en Astro, die starten met instellingen uit
hun root, draaien nog steeds één keer per root, net als een server die geen
workspace-mappen aanneemt (typescript-language-server), en elke server van een project op
een externe host, in een container of in WSL. Een server die de build van een project laadt
(rust-analyzer bijvoorbeeld), voegt een root alleen toe als beide vertrouwde mappen zijn, en
het intrekken van het vertrouwen van een toegevoegde root start hem opnieuw. Start Editora met
`-Deditora.lsp.multiRoot=false` om weer één server per root te draaien.

Servers starten **per tabblad, als je het bezoekt**, in plaats van allemaal tegelijk terwijl een
sessie wordt hersteld, en ze **stoppen als hun laatste bestand sluit**, na een
respijtperiode van drie minuten, zodat de server warm blijft als je een bestand opnieuw opent. Een vraag
die een agent aan de server van een project stelt zonder dat er een bestand open is (de problemen, verwijzingen,
symbolen, een definitie of een hover) telt als gebruik: de server stopt drie minuten
nadat zijn laatste bestand sloot en zijn laatste vraag werd gesteld, wat het laatst is.

**De grote servers draaien om beurten.** jdtls (Java), de Kotlin-server en Metals
(Scala) nemen elk een of twee gigabyte, en het indexeren van een groot project houdt meerdere
kernen een minuut lang bezig. pyright (Python) voegt zich bij hen op een groot project (2.000
Python-bestanden of meer): het hele project doorzoeken (Ga naar symbool in werkruimte,
Verwijzingen zoeken, de symboolzoekopdracht van een agent) laat het elk bestand lezen, en het
houdt daarna 1,5–4 GB vast. Hoeveel vensters en agentworktrees je ook open
hebt, Editora draait er hooguit één tot zes tegelijk, naar het geheugen van je computer
(één bij 8 GB, twee bij 16 GB, vijf bij 32 GB, zes bij 64 GB of meer), en
laat er hooguit één tot drie tegelijk een project vanaf nul indexeren (meer met 32 GB
en 8 kernen). Een server boven de grens wacht, en de statusbalk zegt dat
("jdtls: Java wacht op een vrije plek"); hij start wanneer een andere stopt.
Een server waarvan alle bestanden gesloten zijn, en die geen agent in de
laatste drie minuten iets heeft gevraagd, wordt meteen gestopt om plaats te maken, in plaats van na zijn
respijtperiode. Een Java-project dat al eerder geopend was, start opnieuw vanuit zijn
opgeslagen index in een paar seconden en wacht niet op het indexeren van een ander project.
Een TypeScript-server die meer geheugen krijgt dan de standaard van Node (zie
[JavaScript & TypeScript](/docs/javascript-typescript#language-server)), telt
ook mee op een groot project (2.000 TypeScript- en JavaScript-bestanden of meer), gewogen
naar zijn geheugen. Andere servers (TypeScript met zijn standaardgeheugen of op een kleiner
project, XML, …), en pyright op een kleiner project, wachten nooit.
pyright en TypeScript wachten nooit op het indexeren van een ander project, alleen op een
vrije plek.

**Twee vensters op één project delen de taalservers ervan.** Het tweede venster
sluit aan bij de servers die het eerste draait, dus een Java-project wordt niet twee keer geïmporteerd en
het tweede venster kost geen extra geheugen (een jdtls neemt ongeveer 1,5 GB). Hetzelfde
geldt voor elke server die op deze computer draait (pyright, gopls,
rust-analyzer, …); de servers van een extern project horen bij zijn venster. Beide vensters
tonen zijn diagnostiek; een venster dat opent terwijl jdtls het project nog importeert,
wacht tot dat klaar is voordat het zegt dat het project gereed is. Een vraag
die de server stelt, zoals welke klasse geïmporteerd moet worden,
gaat naar het venster waarin je werkt. Als je één venster sluit, blijft de server voor
het andere, en hij stopt als het laatste venster sluit. Hem in een van beide vensters
opnieuw starten, start hem voor allebei opnieuw, en het andere venster opent zijn bestanden opnieuw op de nieuwe
server. De Spring Boot-server wordt op dezelfde manier tussen vensters gedeeld.

*LSP: Server opnieuw starten…* (`lsp.restartServer`) start één server opnieuw, die van het actieve
bestand tenzij je een andere kiest, en laat elke andere server draaien. *LSP:
Taalservers opnieuw starten* (`lsp.restartServers`) start elke server in het
venster opnieuw, op elk project. Beide vragen het eerst als er een Java-debugsessie draait
binnen de Java-server, omdat een herstart die sessie beëindigt. Projecten op een externe host, in een container of in
WSL krijgen nog steeds één server per venster.

jdtls houdt een index bij voor elke Java-map die je hebt geopend, onder
`jdtls-workspaces` in je configuratiemap: ongeveer 40 MB elk, en vaak veel meer.
**LSP: Java-indexcaches wissen** (`lsp.clearJavaIndexCaches`) verwijdert elke
index die geen draaiende server gebruikt en meldt hoeveel ruimte is vrijgekomen; de indexen
die in gebruik zijn, worden behouden en meegeteld. jdtls bouwt de index van een project opnieuw op de volgende keer dat het
project opent. Het werkt ook met LSP uitgeschakeld.

De indexen van de JDK en van je bibliotheken worden één keer voor alle projecten bewaard, in
`jdtls-shared-index` naast `jdtls-workspaces`, zodat elk volgend project of elke volgende
worktree alleen zijn eigen bronnen toevoegt. De opdracht wist die map ook, maar alleen
als er geen Java-server draait, in dit venster of in een andere Editora; anders
behoudt ze hem en telt ze hem mee met de indexen die in gebruik zijn.

Een Java-bestand zonder `.java`-naam (een `java --source 25`-shebangscript
zonder extensie, of een bestand dat in de statusbalk op Java is gezet), wordt aan jdtls getoond als een
tijdelijke `.java`-kopie, omdat jdtls alleen werkt met bestanden die op `.java` eindigen. Het krijgt
aanvulling, hover, de outline en syntaxfouten, en een import die een aanvulling
toevoegt, komt onder de `#!`-regel. De kopie staat buiten elk project, dus typefouten
worden niet gemeld. Een script in een externe map krijgt geen kopie.

## Taalservers op een externe host

Een bestand in een [externe map](/docs/remote) wordt bediend door een taalserver die
op zijn host draait, zodra die host
[opdrachten mag uitvoeren](/docs/remote#allowing-a-host-to-run-commands): aanvulling,
hover, diagnostiek, ga naar definitie, hernoemen en de rest werken zoals voor een lokaal
bestand. De server is degene die de `PATH` van de host vindt. Om een andere te gebruiken, voeg je een
regel `server = command` voor die host toe onder **Taalservers** in Instellingen →
Extern, bijvoorbeeld `python = basedpyright-langserver --stdio`. Een opdracht die is ingesteld in
Instellingen → LSP wordt op de host alleen gebruikt als die een kale programmanaam is in plaats
van een pad op deze machine.

- Alle bestanden op de host van het project delen de server van het project, ook een bestand
  buiten de projectmap, zoals een bibliotheekbron die je via Ga naar
  definitie hebt bereikt.
- Hernoemingen en andere bewerkingen over bestanden heen maken bestanden aan, verplaatsen en verwijderen ze op de host.
- **`pom.xml`** gebruikt de gewone XML-server van de host, tenzij een regel `maven-pom = command`
  voor de host, of een kale programmanaam ingesteld in Instellingen → LSP, daar een
  Maven-server noemt. De eigen kopie van Editora, die vanuit een map op deze
  machine draait, wordt nooit naar de host gestuurd. Hetzelfde geldt in een container of WSL.
- **Python**: Pyright op de host krijgt de virtuele omgeving van het project door zoals de
  host die noemt, daar gevonden zoals [Uitvoeren](/docs/run-debug) die vindt, anders
  de eigen `python`-tool van de host. Het item in de statusbalk noemt hem, bijvoorbeeld
  `python (.venv)`, zonder hem op deze machine uit te voeren. Als de verbinding
  wegvalt, wordt de eigen `python3` van de host gebruikt.
- **Java** werkt ook: jdtls draait op de host met de JDK's van de host en houdt zijn
  index daar in `~/.cache/editora`.
  *LSP: Java-indexcaches wissen* wist alleen de indexen op deze machine.
- Bestanden die op de host zijn gewijzigd, bijvoorbeeld door `git pull` in een terminal, bereiken de
  server als het Editora-venster weer naar voren komt, en elke minuut zolang
  het daar blijft. Elke controle somt tot 300 mappen en 5.000 bestanden op, en slaat
  virtuele omgevingen over.
- Het verliezen van de verbinding stopt de servers van de host zonder een crash te melden, en
  opnieuw verbinden start ze weer.
- De Astro-server draait nog niet op een host.

## Taalservers in een container of WSL

Bij een project waarvan de tools [in een container draaien](/docs/remote#tools-in-a-container)
of, op Windows, [in een WSL-distributie](/docs/remote#tools-in-wsl-windows), draaien
de taalservers daar, elk degene die de
`PATH` van de container of distributie vindt, en krijgen ze de bestanden door onder de namen die ze daarbinnen hebben. Een opdracht
die is ingesteld in Instellingen → LSP wordt daar alleen gebruikt als die een kale programmanaam is.

- Als de tools van het project een container in of weer uit gaan, wordt een server die
  aan de andere kant is gestart gestopt, en openen zijn bestanden opnieuw aan de juiste kant.
- **Java**: jdtls draait binnenin met de JDK's die daar worden gevonden, en houdt zijn index in
  `~/.cache/editora` binnenin, zodat die bewaard blijft over herstarts van Editora heen zolang
  de container bestaat. *LSP: Java-indexcaches wissen* wist alleen de indexen
  op deze machine.
- **Python**: Pyright binnenin krijgt de virtuele omgeving van het project door onder de
  naam die die binnenin heeft, zoals op een externe host.
- Bestanden die binnenin zijn gewijzigd, bereiken de server op dezelfde manier als op een externe host: als
  het venster weer naar voren komt, en elke minuut zolang het daar blijft.
- De Astro-server draait nog niet in een container of distributie.

## Het programma van de server vinden

Een app die vanuit de GUI is gestart, erft een uitgeklede `PATH` die vaak de mappen van Homebrew, npm
en versiebeheerders mist. Editora bouwt de `PATH` opnieuw op uit je
loginshell plus de gebruikelijke installatielocaties voordat het een server start, wat
dingen terugvindt zoals de `node`-bin per versie van nvm. Als een server nog steeds niet wordt gevonden, stel dan zijn
absolute pad in bij Instellingen. Zie [Probleemoplossing](/docs/troubleshooting#external-tools-arent-found)
voor details.

## Opmerkingen en beperkingen

Een bestand bereikt zijn server zodra het is geladen, met zijn hele tekst in het ene
open-bericht. De server ziet het nooit eerst leeg, dus een XML-bestand toont geen
voorbijgaande fout "Premature end of file" terwijl het opent. De inspringing die de server
doorkrijgt, en die snelle oplossingen en gegenereerde bestanden volgen, wordt uit het bestand gelezen en
bijgehouden terwijl je bewerkt. Documentsynchronisatie is **incrementeel** voor servers die
dat accepteren (de meeste), met een periodieke volledige hersynchronisatie als vangnet tegen afwijkingen, en semantische markering
draagt alleen over wat veranderd is op servers die token-delta's ondersteunen. Diagnostiek voor
bestanden die niet open zijn, wordt standaard weggelaten, om het venster Problemen
gericht te houden op wat je bewerkt, en de keuze voor het hele project hierboven heft dat
op als je dat wilt. Java kan [imports organiseren en opmaken bij
opslaan](/docs/java#java-only-assists), JavaScript en TypeScript hebben hun eigen
[acties bij opslaan](/docs/javascript-typescript#actions-on-save), en Python kan
[opmaken bij opslaan](/docs/python#formatting-python) met Ruff of Black; elke andere
taal waarvan de server opmaakt, kan
[opmaken bij opslaan met de taalserver](/docs/lsp-editing#format-on-save).

De protocolbibliotheek is **LSP 3.18 / DAP 1.70**. Twee velden die daarin zijn verruimd, raken
Editora. Het bericht van een diagnose kan markup zijn in plaats van platte tekst;
de tekst van de markup wordt gebruikt, zodat een kronkellijn altijd zijn uitleg meedraagt. Een
documentbewerking kan een **snippet**-bewerking zijn met `${1:name}`-plaatshouders.
Editora **weigert** die in plaats van hem toe te passen, omdat hem als platte
tekst invoegen de plaatshoudermarkup in je bestand zou schrijven. Dat is dezelfde
alles-of-niets-regel die al geldt voor het aanmaken en verwijderen van bestanden, en in
de praktijk stuurt geen enkele server er een, omdat Editora de
mogelijkheid niet aankondigt.

## Wat de servers doen

- [Code navigeren en lezen](/docs/lsp-navigation): ga naar definitie, verwijzingen, symbolen, aanroep- en typehiërarchie, hover, signatuurhulp, inlay-hints, codelenzen en diagnostiek van een taalserver.
- [Code wijzigen met een server](/docs/lsp-editing): codeacties, snelle oplossingen, hernoemen met een voorbeeld, Java-refactorings, opmaak, en de vouw- en selectiebereiken van de server.
