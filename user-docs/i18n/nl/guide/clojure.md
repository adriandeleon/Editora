---
title: Clojure
description: "clojure-lsp, Clojure-bestanden uitvoeren met de Clojure CLI, Leiningen of Babashka, en Clojure debuggen."
source: bbd802d6db58
---

Clojure krijgt code-intelligentie van `clojure-lsp`, voert bestanden uit met de Clojure CLI, Leiningen of Babashka, en debugt met de Java-debugger.

![src/shelf/core.clj in de editor met een uitvoermarkering op de ns-vorm, en het paneel Structuur met de namespace shelf.core, items, checkout en parse-quantity met hun argumentvectoren](/screenshots/docs/lang-clojure.png "Een Clojure-namespace en het overzicht ervan in het paneel Structuur.")

## Taalserver

De Clojure-server is clojure-lsp. Editora gebruikt de `clojure-lsp` op je `PATH`,
of installeert een eigen kopie via de kaart van de server in Instellingen → LSP, de banner op een
Clojure-bestand, of **Installeren: Taalserver…**. De installatie is de native build
voor je platform (Linux en macOS op x64 en arm64, Windows op x64), vastgezet op
één release en gecontroleerd tegen de SHA-256 ervan.

Hij bedient `.clj`-, `.cljs`-, `.cljc`- en `.edn`-bestanden met de diagnostiek van clj-kondo,
aanvulling, hover, ga naar definitie, verwijzingen, hernoemen, codeacties, het
overzicht en opmaak. Om de dependencies van het project te resolven, vraagt hij de
eigen tool van het project om het classpath (`clojure -Spath`, `lein classpath`,
`bb print-deps` of `npx shadow-cljs classpath`), die hij vindt op hetzelfde
`PATH` dat Editora elke taalserver geeft. Zonder die tool werkt hij nog steeds met
de eigen bestanden van het project. In een map die je niet hebt vertrouwd, laat een `project.clj`,
`build.boot`, `shadow-cljs.edn` of `.lsp/config.edn` de server wachten totdat je hem vertrouwt
(zie [Servers die de build van een project laden](/docs/lsp#servers-that-load-a-projects-build)).

Er draait een server per projectroot: de map met een `deps.edn`, `project.clj`,
`bb.edn`, `shadow-cljs.edn` of `build.boot`, anders de repository. Elk van die
bestanden in de hoofdmap van een project laat [Doctor](/docs/doctor)
ook de Clojure-server verwachten.

## Uitvoeren

<a id="running-clojure-files"></a>Een Clojure-bestand draait met een van drie tools, gekozen op basis van het bestand en zijn
project, de dichtstbijzijnde map erboven met een `deps.edn`, `project.clj` of
`bb.edn`:

| Het bestand | Draait als |
| --- | --- |
| een namespace met `-main` in een `deps.edn`-project | `clojure -M -m my-app.core`, in de projectmap |
| een namespace met `-main` in een `project.clj`-project | `lein run -m my-app.core`, in de projectmap |
| een namespace met `-main` in geen enkel project | `clojure -M -m hello`, met de map van het bestand op het classpath |
| elk ander `.clj`- of `.cljc`-bestand | een script: `clojure -M <file>` (of `lein run -m clojure.main <file>`) |
| een `.bb`-bestand, een `#!/usr/bin/env bb`-script, of elk bestand van een project met alleen een `bb.edn` | `bb <file>` |

Een namespace draait alleen via `-m` als de naam overeenkomt met het pad, zoals
`my-app.core` in `src/my_app/core.clj`, zodat de tool hem op het
classpath kan vinden. Een namespace buiten `src` wordt er voor de uitvoering aan toegevoegd. Een project met
zowel een `deps.edn` als een `project.clj` draait met de Clojure CLI.

Een uitvoering in een projectmap laadt het eigen bestand van het project, dat zelf code kan
uitvoeren: Leiningen evalueert `project.clj` en de plug-ins ervan, een `deps.edn`-alias
kan JVM-opties toevoegen zoals een `-javaagent`, en Babashka leest `bb.edn`. Daarom
vragen Uitvoeren en Debuggen op een bestand van zo'n project je eerst de
[map te vertrouwen](/docs/trusted-folders), zoals het
[takenvenster](/docs/build-tools#clojure) van de tool doet; weigeren voert niets uit, en
Opnieuw uitvoeren vraagt het opnieuw als je het vertrouwen sindsdien hebt ingetrokken. Een bestand in geen enkel project wordt uitgevoerd
zonder te vragen.

De Clojure CLI en Leiningen draaien op de JDK die in Instellingen is gekozen voor builds en
uitvoeren. Sinds Clojure 1.10.1 schrijft de CLI de stacktrace van een niet-opgevangen uitzondering
naar een tijdelijk bestand en toont alleen een samenvatting; Uitvoeren stelt
`clojure.main.report=stderr` in, zodat het hele rapport in de Uitvoeren-console staat en de
stackframes ervan links zijn.

Editora vindt `clojure`, `lein` en `bb` op je `PATH`. Als degene die een bestand
nodig heeft ontbreekt, zegt Uitvoeren dat in plaats van iets te starten. Op Windows kun je de
Clojure CLI het best onder WSL gebruiken; zie
[Uitvoeren in een container of WSL](/docs/run-debug#running-in-a-container-or-wsl).

De opdracht `clojure` van het `clojure`-pakket van Debian en Ubuntu (en
dat van Fedora) is niet de Clojure CLI: die start alleen `clojure.main`, zonder `-M`,
zonder `deps.edn`-bibliotheken en zonder aliassen. Waar dat de `clojure` op je
`PATH` is, starten Uitvoeren en Debuggen het bestand in plaats daarvan op `java` met de Clojure-jar van dat pakket
en `clojure.main` (`java -cp <jar>:src clojure.main -m my-app.core`),
en de statusbalk zegt dat. Een `deps.edn`-project dat bibliotheken vermeldt, kan
niet zo draaien, en Uitvoeren zegt wat je moet installeren. Doctor markeert zo'n `clojure` onder
Build-tools. Om de echte CLI te krijgen, volg je
[Install Clojure](https://clojure.org/guides/install_clojure).

## Tests

Clojure-tests draaien vanuit het [venster van de Clojure CLI, Leiningen of
Babashka](/docs/build-tools#clojure), zoals de alias `-M:test` of `lein test`.
De uitvoer blijft in de console Uitvoer, omdat het venster
[Testresultaten](/docs/test-runner) de uitvoer van Clojure-testrunners
niet leest, en een Clojure-testbestand heeft geen ▶ per test.

## Debuggen

Clojure wordt gedebugd met dezelfde ingebouwde debugger als Groovy, zonder dat er iets
geïnstalleerd hoeft te worden. Debuggen op een Clojure-bestand voert het uit zoals [Uitvoeren dat doet](#running), onder
de Clojure CLI of Leiningen, en Debuggen op een uitvoerconfiguratie Clojure-script
gebruikt het bestand, de argumenten, de map, de omgeving, de JDK en de VM-argumenten
van die configuratie.

- **Breakpoints** werken in de functies van een namespace en in de vormen op het hoogste niveau
  van een script. Clojure compileert `src/my_app/core.clj` tot klassen die
  `core.clj` als bron noemen, en zo vindt een breakpoint ze.
- **Stappen** gaat van regel naar regel van je code en stapt over de runtime van Clojure
  en `clojure.core` heen.
- **Stackframes** heten zoals Clojure de functie noemt, zoals
  `my-app.core/greet` (niet de klasse `my_app.core$greet`).
- **Variabelen** tonen de lokale variabelen van een stackframe, die tijdens een sessie de hele functie
  in leven worden gehouden (`clojure.compiler.disable-locals-clearing`), zodat een lokale variabele nog leesbaar is
  na het laatste gebruik. Een waarde wordt getoond als haar klasse, zoals `PersistentVector`;
  klap haar uit voor haar velden. Er wordt niets in het programma aangeroepen om haar te tonen.
- **Uitzonderingen**: een uitzondering die je code niet-opgevangen verlaat, stopt waar ze werd
  gegooid, standaard aan, net als bij Groovy.

Babashka-scripts kunnen niet worden gedebugd: `bb` is een native programma, zonder JVM waaraan
de debugger kan koppelen. Debuggen zegt dat en voert niets uit; voer het script uit, of
debug dezelfde code onder de Clojure CLI.

De debugger ziet de klassen waartoe je bestanden werden gecompileerd toen het programma
ze laadde. Een functie die je vanuit een REPL opnieuw definieert, wordt opnieuw gecompileerd tot een nieuwe
klasse, dus een breakpoint dat vóór de herdefinitie is gezet, stopt er niet in, en
code die in een REPL is geëvalueerd, heeft geen bestand om in te stoppen. Voorwaarden en logberichten
van breakpoints, expressies evalueren en debuggen op een externe host worden
nog niet ondersteund, net als bij Groovy.
