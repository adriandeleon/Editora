---
title: Kotlin
description: "De Kotlin-taalserver van JetBrains, Kotlin-bestanden en -scripts uitvoeren, Kotlin-tests, en Kotlin debuggen."
source: 7e017d9531c0
---

Kotlin krijgt code-intelligentie van de Kotlin LSP van JetBrains, voert `.kt`-bestanden en `.kts`-scripts uit vanuit de marge, en debugt met de Java-debugger.

![ShelfTest.kt in de editor met uitvoermarkeringen in de marge naast de testklasse en elke testmethode, en het paneel Structuur dat de tests toont met hun namen tussen backticks](/screenshots/docs/lang-kotlin.png "Een JUnit 5-testklasse in Kotlin: elke test heeft een eigen uitvoermarkering.")

## Taalserver

De Kotlin-server is de Kotlin LSP van JetBrains. Installeer hem via zijn kaart in Instellingen → LSP,
de banner op een `.kt`-bestand, of **Installeren: Taalserver…**; Editora zegt
hoe groot de download is en wacht op je antwoord. Het installatieprogramma stelt de opdracht van de
server in op de gedownloade launcher. Leeg gelaten is de opdracht
`kotlin-lsp --stdio`, de naam die de `kotlin-lsp` van Homebrew hem geeft. Een opdracht die je
zelf instelt, blijft bewaard, dus de `kotlin-language-server` van fwcd werkt daar nog steeds.

De server importeert de Gradle- of Maven-build van het project, dus zijn root is de
map met `settings.gradle.kts` (of `settings.gradle`), anders de dichtstbijzijnde
`build.gradle.kts`, `build.gradle` of `pom.xml`: elke module van een build met meerdere modules
deelt één server. In een map die je niet hebt vertrouwd, wacht de server
totdat je hem vertrouwt, omdat de import de build uitvoert (zie
[Servers die de build van een project laden](/docs/lsp#servers-that-load-a-projects-build)).
Zodra de import klaar is (een paar seconden voor een klein
project, langer de eerste keer dat Gradle zijn plug-ins ophaalt), meldt hij
compilerfouten en -waarschuwingen en biedt hij aanvulling, hover, ga naar definitie,
verwijzingen, hernoemen, het overzicht, opmaak en codeacties.

De server is een alfaversie. Hij controleert de `.kt`-bestanden in de bronmappen van de build;
een `.kts`-script, `build.gradle.kts` en een `.kt`-bestand buiten een build
krijgen er geen diagnostiek of hover van. Een map zonder buildbestand wordt helemaal niet
geïmporteerd.

## Uitvoeren

<a id="running-kotlin-files"></a>Kotlin draait met de Kotlin-compiler, `kotlinc`, op de JDK die in Instellingen is gekozen
voor builds en uitvoeren (dezelfde die Maven, Gradle en Java gebruiken). Editora vindt
`kotlinc` via `KOTLIN_HOME`, dan je `PATH`, dan SDKMAN (`sdk install kotlin`). Als geen van die het heeft, zegt Uitvoeren dat Kotlin niet is geïnstalleerd in plaats van
iets te starten. Alleen `kotlinc` wordt gebruikt: de nieuwere Kotlin-toolchain-opdracht
van JetBrains heet ook `kotlin` en is niet de compiler.

- Een **script** (`.kts`, `.main.kts`) draait met `kotlinc -script`, van boven naar beneden.
- Een **programma** (een `.kt`-bestand met een `fun main` op het hoogste niveau) wordt eerst gecompileerd,
  samen met de standaardbibliotheek van Kotlin, tot een jar die Editora bewaart
  in zijn configuratiemap, en draait dan met `java -jar`. Het compileren verschijnt in het
  venster Uitvoeren, en Stoppen beëindigt het. Als je het bestand opnieuw uitvoert zonder het te wijzigen,
  wordt het compileren overgeslagen; na een bewerking wordt het bestand opnieuw gecompileerd en wordt de oude jar
  verwijderd. Het bestand wordt los gecompileerd, dus een `.kt`-bestand dat andere
  bestanden van een Gradle-project gebruikt, draait in plaats daarvan via de buildtool.

Een Gradle-buildscript (`build.gradle.kts`, `settings.gradle.kts`) krijgt geen ▶. Een
Kotlin-programma in een [externe map](/docs/remote) wordt niet vanaf hier gecompileerd;
een Kotlin-script daar draait op zijn host.

## Tests

In een Maven- of Gradle-project krijgt een Kotlin-testbestand een ▶ in de marge bij elke
test en bij de klasse, en **Test bij cursor uitvoeren** (`test.runAtCaret`) voert de
test uit waarin de cursor staat, of de hele klasse als de cursor tussen tests staat:

- **JUnit**-tests: een functie gemarkeerd met `@Test` (of `@ParameterizedTest`,
  `@RepeatedTest`, `@TestFactory`, `@TestTemplate`), ook met een naam tussen backticks
  zoals ``fun `adds a book`()``.
- **Kotest**-specs: een klasse die `StringSpec`, `FunSpec`,
  `DescribeSpec`, `ShouldSpec`, `BehaviorSpec`, `WordSpec`, `FreeSpec`,
  `FeatureSpec`, `ExpectSpec` of `AnnotationSpec` uitbreidt. Een Kotest-spec draait als
  geheel: de tests ervan zijn strings, geen functies, dus een enkele test wordt niet
  los uitgevoerd (de `@Test`-functies van een `AnnotationSpec` wel).

Test bij cursor uitvoeren en Test bij cursor debuggen hebben een Maven- of Gradle-project nodig, net als
de ▶-pictogrammen in de marge. De test draait via de testtaak van de build (Maven's
`-Dtest=`, Gradle's `--tests`), en de resultaten vullen
[Testresultaten](/docs/test-runner). **Test bij cursor debuggen**
(`test.debugAtCaret`) start de test-JVM onderbroken en koppelt de debugger
eraan, zoals bij een [Java-test](/docs/test-runner).

## Debuggen

Kotlin wordt gedebugd met een debugger die in Editora is ingebouwd, dus er hoeft niets
geïnstalleerd te worden naast de Kotlin-compiler. Debuggen op een Kotlin-bestand voert het uit zoals
[Uitvoeren dat doet](#running), waarbij een programma eerst wordt gecompileerd, en Debuggen op een Kotlin-uitvoerconfiguratie
gebruikt het bestand, de argumenten, de map, de omgeving, de
JDK en de VM-argumenten van die configuratie.

- **Breakpoints** werken in programma's, scripts en lambda's, ongeacht of het
  bestand in een map staat die naar zijn package is genoemd.
- **Stackframes** heten zoals Kotlin ze noemt: `Hello.main` voor een functie op het hoogste niveau
  in `Hello.kt`, en `Hello.main { lambda }` voor een lambda daarbinnen.
- **Stappen** gaat van regel naar regel van je code en stapt over de
  standaardbibliotheek van Kotlin en het coroutine-mechanisme heen.
- **Variabelen** tonen de lokale variabelen van het stackframe, `this`, en de velden van elk object of
  de elementen van een array. **Hover en Watches** lezen een variabele of een
  veldpad; ze roepen nooit een methode aan.
- **Uitzonderingen**: een uitzondering die je code niet-opgevangen verlaat, stopt waar ze wordt
  gegooid, standaard aan; **Onderbreken bij opgevangen uitzonderingen** stopt ook bij
  uitzonderingen die je code opvangt.

Open voor een Gradle-project een Kotlin-bestand en gebruik
[Debuggen via buildtool](/docs/java#debug-via-the-build-tool): Gradle start de app in
een onderbroken JVM en de Kotlin-debugger van Editora koppelt eraan, zodat breakpoints in
`.kt`-bestanden binden. **Debuggen: Koppelen aan draaiend programma…** (`debug.attach`) vanuit een Kotlin-bestand koppelt op dezelfde
manier aan elke JVM die op een debugger wacht.

Nog niet ondersteund: voorwaarden, aantallen hits en logberichten op een breakpoint (zo'n
breakpoint wordt hol getoond en zegt dat), expressies of methodeaanroepen evalueren,
hot code replace, en debuggen op een externe host of in een container.
