---
title: Scala
description: "Metals, Scala-programma's en -scripts uitvoeren, en Scala debuggen."
source: 07d72af1515b
---

Scala krijgt code-intelligentie van Metals, voert programma's en `.sc`-scripts uit vanuit de marge, en debugt via Metals.

![Shelf.test.scala in de editor, een munit-suite waarvan de tests de plank afrekenen, en het paneel Structuur met de ShelfSuite en de aanroepen Shelf, Pricing en Restock in de tests](/screenshots/docs/lang-scala.png "Een munit-suite in Scala en het overzicht ervan in het paneel Structuur.")

## Taalserver

De Scala-server is [Metals](https://scalameta.org/metals/) 1.6.9. Installeer hem
via zijn kaart in Instellingen → LSP, de banner op een `.scala`-bestand, of **Installeren:
Taalserver…**. Hij heeft geen opdracht totdat hij is geïnstalleerd: het installatieprogramma
stelt die in op `java` met de JVM-opties van Metals en de opgehaalde jars, en Editora
voert dat uit met de JDK die is gekozen voor Maven, Gradle en Uitvoeren, niet de eerste `java`
op je `PATH`.

Metals werkt met de build die het vindt in de hoofdmap van de werkruimte: een sbt-build
(`build.sbt`), een Mill-build (`build.mill`, of een `build.sc` van Mill 0.x), een Scala
CLI-project (`project.scala`), een build die al via BSP is geëxporteerd (`.bsp/`), of een
Gradle- of Maven-build. De eerste keer dat het er een ziet, vraagt het of het **de build
moet importeren**; de vraag verschijnt als een dialoogvenster, en de editor blijft bruikbaar zolang
dat open is. Elke vraag van een server met knoppen krijgt hetzelfde dialoogvenster. Een import voert de buildtool uit en compileert het project, wat
de eerste keer een minuut of langer duurt. Metals toont de voortgang in de statusbalk.
In een map die je niet hebt vertrouwd, wacht Metals totdat je hem vertrouwt (zie
[Servers die de build van een project laden](/docs/lsp#servers-that-load-a-projects-build)).

Het meldt compilerfouten, en biedt aanvulling, hover, ga naar definitie,
verwijzingen, hernoemen, het overzicht en opmaak (met een `.scalafmt.conf`). Als
Metals om een eigen waarde of keuze vraagt, opent er een tekstveld of een keuzelijst.

Een `build.sbt`, `build.mill`, `build.sc` of `project.scala` in de hoofdmap van een project
laat [Doctor](/docs/doctor) Metals verwachten.

## Uitvoeren

<a id="running-scala-files"></a>Hoe een Scala-bestand draait, hangt af van de build waartoe het hoort:

- Een bestand van een **sbt**-build (een `build.sbt` erboven) voert zijn hoofdklasse uit
  via sbt, in de sbt-console van het [venster Uitvoer](/docs/build-tools):
  `sbt "runMain demo.hello"` met je argumenten, vanuit de root van de build (de
  hoogste map met een `build.sbt`).
- Een bestand van een **Mill**-build draait op dezelfde manier via Mill:
  `./mill app.runMain demo.hello`, waarbij `app` de module is waarvan de `src`-map
  het bestand bevat. De eigen `./mill`-launcher van het project wordt gebruikt als die er een heeft.
- Een bestand van een **Gradle**- of **Maven**-build wordt uitgevoerd vanuit het toolvenster
  van die build; Uitvoeren zegt dat in plaats van het bestand los uit te voeren.
- Elk ander bestand, en een `.sc`-script, draait met **Scala CLI**:
  `scala-cli run Main.scala -- args`. In een Scala CLI-project (een map met
  `project.scala`) draait de hele map, met de hoofdklasse van het bestand. Scala
  CLI leest de `//> using`-directives voor dependencies en de Scala-versie.

sbt en Mill compileren en draaien de eigen Scala-code van de build (`build.sbt` en
`project/`, `build.mill` of `build.sc`), en Scala CLI met een projectmap
voert de macro's en compiler-plug-ins van elke bron daarin uit. Dus de eerste uitvoering in
een map die je niet hebt vertrouwd, vraagt je de
[map te vertrouwen](/docs/trusted-folders), zoals de
[build-tools](/docs/build-tools) doen, en Debuggen ook; weigeren voert niets uit.
Een bestand dat Scala CLI los uitvoert, wordt uitgevoerd zonder te vragen.

Scala CLI draait op de JDK die in Instellingen is gekozen voor builds en uitvoeren, die Editora
doorgeeft als `JAVA_HOME`. Editora vindt het als `scala-cli` op je `PATH`, dan
`scala` (de opdracht `scala` is Scala CLI sinds Scala 3.5), dan
`scalacli` en `scala` van SDKMAN. Als er geen is, zegt Uitvoeren dat Scala CLI niet is geïnstalleerd
in plaats van iets te starten. De eerste uitvoering van een Scala-versie downloadt de
compiler ervan, dus die duurt langer.

## Tests

Scala-tests draaien met de eigen testtaak van de build vanuit het
[takenvenster](/docs/build-tools): `test` in sbt, `__.test` in Mill, `test` in
Scala CLI. De uitvoer blijft in de console Uitvoer, omdat het venster
[Testresultaten](/docs/test-runner) die nog niet leest, en een
Scala-testbestand heeft geen ▶ per test.

## Debuggen

Een bestand van een sbt-, Mill-, Gradle- of Maven-build wordt gedebugd door
[Metals](#language-server), dat de build heeft geïmporteerd: Debuggen vraagt Metals het
buildtarget van het bestand te compileren en zijn debugadapter te starten, die het
programma op het classpath van de build uitvoert. Metals moet geïnstalleerd zijn, voor het
bestand draaien, en klaar zijn met het importeren van de build; anders zegt Debuggen dat. De eerste sessie
wacht op het compileren.

Een `.sc`-script, een bestand buiten elke build en een Scala CLI-project worden gedebugd
door een debugger die in Editora is ingebouwd, dus er hoeft niets geïnstalleerd te worden: het programma
draait met Scala CLI zoals Uitvoeren het uitvoert, met de agent van de debugger doorgegeven als
`--java-opt`. Breakpoints binden op bestandsnaam, omdat het package van een Scala-bestand
niet hoeft overeen te komen met zijn map. Stappen slaat de standaardbibliotheek over
(`scala.runtime`, de collecties, `Predef`). Het stackframe van een lambda heet
`Main { lambda }`, dat van een definitie op het hoogste niveau `Main.greet`, en de methoden van een object
`Util.twice`. Lokale variabelen, `this` en velden worden getoond zonder code
in het programma uit te voeren. Voorwaardelijke breakpoints en logpoints worden daar
nog niet ondersteund.
