---
title: Groovy
description: "De Groovy-taalserver, Groovy-scripts uitvoeren, Groovy- en Spock-tests, en Groovy debuggen."
source: 82061bb00516
---

Groovy krijgt code-intelligentie van `gls`, voert scripts en klassen uit vanuit de marge, en debugt met de Java-debugger.

![shelf.groovy in de editor met een uitvoermarkering op regel 1, de lijst met artikelen, en het paneel Structuur met de methoden checkout en parseQuantity en hun returntypes](/screenshots/docs/lang-groovy.png "Een Groovy-script en het overzicht ervan in het paneel Structuur.")

## Taalserver

De Groovy-server is `gls`, van het project gvy. Installeer hem via zijn kaart in Instellingen → LSP, de banner
op een `.groovy`-bestand, of **Installeren: Taalserver…**. Hij heeft geen opdracht totdat
hij is geïnstalleerd. Het installatieprogramma stelt de opdracht in op `java -jar` met de
gedownloade jar, en Editora voert dat uit met de JDK die is gekozen voor Maven, Gradle en
Uitvoeren, niet de eerste `java` op je `PATH`.

Hij meldt compilerfouten van Groovy, en biedt aanvulling, hover, ga naar
definitie, verwijzingen, hernoemen, het overzicht en opmaak. De stijlregels van CodeNarc
staan uit: die markeren bijna elke regel gewone Groovy.

Als de server start, resolvet hij de dependencies van een Gradle- of Maven-build,
wat de build uitvoert. In een map die je niet hebt vertrouwd, laat een build daar hem
wachten totdat je de map vertrouwt (zie
[Servers die de build van een project laden](/docs/lsp#servers-that-load-a-projects-build));
een los script of een `Jenkinsfile` zonder build ernaast start zoals gewoonlijk.

Een `Jenkinsfile` in de hoofdmap van een project laat [Doctor](/docs/doctor)
de Groovy-server verwachten, net als een geopend `.groovy`-bestand. Een `build.gradle` alleen
doet dat niet, omdat de meeste Gradle-projecten met een Groovy-buildscript Java-projecten
zijn.

## Uitvoeren

<a id="running-groovy-scripts"></a>Een Groovy-bestand draait met `groovy` op de JDK die in Instellingen is gekozen voor builds en
uitvoeren (dezelfde die Maven, Gradle en Java gebruiken), die Editora doorgeeft als
`JAVA_HOME`. Editora vindt `groovy` via `GROOVY_HOME`, dan je `PATH`,
dan SDKMAN. Als geen van die het heeft, zegt Uitvoeren dat Groovy niet is geïnstalleerd in plaats
van iets te starten. Een Gradle-buildscript (`build.gradle`) en een
`Jenkinsfile` zijn ook Groovy, maar ze krijgen geen ▶: niemand voert die uit als
programma.

## Tests

In een Maven- of Gradle-project krijgt een Groovy-testbestand een ▶ in de marge bij elke
test en bij de klasse, en **Test bij cursor uitvoeren** (`test.runAtCaret`) voert de
test uit waarin de cursor staat, of de hele klasse als de cursor tussen tests staat:

- **JUnit**-tests: een `void`- of `def`-methode gemarkeerd met `@Test` (of
  `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate`).
- **Spock**-specificaties: een klasse die `Specification` uitbreidt. Elke
  featuremethode, zoals `def "adds a book"()`, is een test, zonder annotatie.

Test bij cursor uitvoeren en Test bij cursor debuggen hebben een Maven- of Gradle-project nodig, net als
de ▶-pictogrammen in de marge. De test draait via de testtaak van de build (Maven's
`-Dtest=`, Gradle's `--tests`), en de resultaten vullen
[Testresultaten](/docs/test-runner). **Test bij cursor debuggen**
(`test.debugAtCaret`) start de test-JVM onderbroken en koppelt de debugger
eraan, zoals bij een [Java-test](/docs/test-runner).

## Debuggen

Groovy wordt gedebugd met een debugger die in Editora is ingebouwd, dus er hoeft niets
geïnstalleerd te worden. Debuggen op een Groovy-bestand voert het uit zoals [Uitvoeren dat doet](#running), en
Debuggen op een uitvoerconfiguratie Groovy-script gebruikt het script, de
argumenten, de map, de omgeving, de JDK en de VM-argumenten van die configuratie.

- **Breakpoints** werken in scripts, klassen en closures.
- **Stappen** gaat van regel naar regel van je code en stapt over de eigen
  runtime van Groovy heen, die tussen bijna elke twee aanroepen van een script zit.
- **Variabelen** tonen de lokale variabelen van het stackframe, `this`, en de velden van elk object of
  de elementen van een array. Het stackframe van een closure heet naar de methode waarin hij
  staat, zoals `Report.run { closure }`.
- **Hover en Watches** lezen een variabele of een veldpad zoals `order.total`.
  Ze roepen nooit een methode aan, dus kijken kan het programma niet veranderen.
- **Uitzonderingen**: een uitzondering die je code niet-opgevangen verlaat, stopt waar ze werd
  gegooid. Dit staat voor Groovy standaard aan; **Onderbreken bij opgevangen uitzonderingen** stopt ook
  bij uitzonderingen die je eigen code opvangt. Uitzonderingen die Groovy binnen zijn runtime gooit en
  opvangt, stoppen nooit.

Nog niet ondersteund: voorwaarden, aantallen hits en logberichten op een breakpoint (zo'n
breakpoint wordt hol getoond en zegt dat), expressies of methodeaanroepen evalueren,
hot code replace, en debuggen op een externe host of in een container.
