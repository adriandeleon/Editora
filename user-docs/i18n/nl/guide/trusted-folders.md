---
title: Vertrouwde mappen
description: "Wat Editora vraagt voordat het de eigen code van een map uitvoert: builds, taalservers die de build van een project laden, en schema’s die het ophaalt."
source: e7f7f8f6cd7e
---

Onderdeel van [Projecten, vensters en bestanden](/docs/workspace).

Een map openen voert geen code uit die met die map is meegekomen. Verschillende
functies zouden dat wel doen, dus elk wacht tot je de map vertrouwt. Vertrouwen
is één lijst, gedeeld door al die functies:

| Een map vertrouwen laat… | Tot dan |
| --- | --- |
| Een [Maven- of Gradle-build](#builds) draaien (met of zonder wrapper), ook de build vóór Uitvoeren en Debuggen | De eerste build vraagt het; weigeren voert geen build uit |
| De [gecommitte instellingen](/docs/workspace#settings-a-project-can-commit) van het project (`.editora/settings.json`) gelden, met opdrachten voor taalservers, build-opdrachten en debuggerpaden | Je eigen instellingen gelden |
| Taalservers [de build van het project laden](/docs/lsp#servers-that-load-a-projects-build) of zijn eigen pakketten (Java, Kotlin, Groovy, Scala, Rust, Ruby, C#, Clojure, Dart, Elixir, Astro, Terraform, PHP) | Java start zonder zijn Maven- of Gradle-build; de andere wachten |
| De [Maven-server voor `pom.xml`](/docs/xml#pomxml-and-the-maven-server) parents, plug-ins en repository's opzoeken | De pom wordt bewerkt met de gewone XML-server |
| De XML-server de schema’s downloaden die een bestand noemt (met *Schema’s downloaden* op *Alleen in vertrouwde mappen*) | Er worden geen schema’s opgehaald |
| [ESLint](/docs/javascript-typescript#eslint) de configuratie en plug-ins van het project laden, en Prettier of Biome opmaken | ESLint zegt één keer dat het niet draait; de opmaker *Auto* gebruikt de TypeScript-server, en een expliciete keuze voor Prettier of Biome zegt dat die vertrouwen nodig heeft |
| De [responsehandlers](/docs/http-client-scripts#response-handlers) van een `.http`-bestand draaien en [geheimen](/docs/http-client#secrets-and-trusted-folders) lezen uit de omgeving of `.env` | Editora vraagt het vóór de eerste uitvoering |
| De [automatische ophaalactie op de achtergrond](/docs/git) van Git draaien (ook nadat je daar zelf ophaalt, pullt of pusht) | Geen ophaalactie op de achtergrond |
| Python de eigen [virtuele omgeving](/docs/python#the-python-interpreter) van de map gebruiken (`.venv`, `venv`, …) voor Pyright, de statusbalk, Doctor en opmaak: haar `python` is wat de map ook meelevert | Je instelling of de Python van `PATH`; de tooltip van het statusitem zegt dat de omgeving van de map op vertrouwen wacht. Een interpreter die je zelf kiest, wordt hoe dan ook gebruikt |

Eén ding valt hier bewust buiten: [Go](/docs/go)-builds en `gopls` draaien
zonder vertrouwen, omdat de eigen tools van Go nooit de code van een module
uitvoeren voor een build. De [filterdrivers](/docs/git#what-runs-automatically) van Git die de
eigen `.git/config` van een repository definieert (`git clone` kopieert er nooit een, maar een
uitgepakt archief kan er een meebrengen), worden in de Git-leesacties van Editora op de
achtergrond leeggemaakt tot je de map vertrouwt; je eigen filters, zoals Git LFS, draaien gewoon.

Een MCP-client kan een map niet voor je vertrouwen: elke vertrouwensopdracht wordt
[geweigerd voor agents](/docs/mcp#plugins-and-trust).

## Builds

Een Maven- of Gradle-build voert code uit die in de repository staat in plaats
van op je computer: een meegeleverde wrapper (`./mvnw`, `./gradlew`), de plug-ins en
extensies van de pom, de bestanden onder `.mvn/`, elk Gradle-buildscript. Een repository
die je alleen maar hebt gekloond en geopend, zou bij de eerste build zijn eigen code
kunnen uitvoeren, met jouw rechten, of hij nu een wrapper meelevert of niet.

Editora vraagt het eerst. De **eerste build van welke soort ook** in een map die het
niet is verteld te vertrouwen, toont wat er zou draaien en wacht: de wrapper, de
plug-incoördinaten van de pom, de bestanden in `.mvn/`, de Gradle-scripts, en een
build-opdracht die `.editora/project.json` overschrijft. Het vertrouwen wordt onthouden voor de
map die de wrapper meelevert, anders voor het project dat je hebt geopend, en **geërfd door
submappen**, zodat een repository met meerdere modules één keer vraagt en een module nooit
stilletjes een script een niveau hoger dekt. De standaard is altijd niet vertrouwd,
ook wanneer het vertrouwensbestand niet kan worden gelezen. Dezelfde vraag staat vóór
*Alle taken laden…* van Gradle, de build vóór Uitvoeren en Debuggen, en de
classpath-terugval van Maven.

![Het dialoogvenster Bouwen in de map java?: een build in deze map voert code uit die de map zelf levert, de plug-ins uit pom.xml die hij zou uitvoeren, op coördinaat vermeld, een waarschuwing dat een build je bestanden kan lezen, wijzigen of verwijderen, het pad van de map, en de knoppen Annuleren en Map vertrouwen en uitvoeren](/screenshots/docs/trust-folder.png "Vóór de eerste build in een map somt Editora op wat er zou draaien en vraagt het.")

Weigeren betekent dat er helemaal **geen build** draait. Editora valt niet terug op de
`mvn` of `gradle` op je `PATH`, omdat dat niet veiliger zou zijn: een kwaadaardige `pom.xml` of
`build.gradle` voert ook via die tools code uit, omdat build-plug-ins en Gradle-scripts
in het proces zelf draaien.

Alleen Maven- en Gradle-builds vragen het. Elke andere build-tool (npm, Cargo, Go) start
je eigen toolchain, en Uitvoeren en Debuggen roepen altijd een interpreter van `PATH` aan, dus
geen van die vraagt iets. De andere afgeschermde functies uit de tabel hierboven vragen
ook niets: elk biedt **Map vertrouwen** aan waar het van toepassing is.

## Taalservers en schema’s

Hetzelfde vertrouwen geldt voor taalservers die de build van een project uitvoeren om
het te laden: in een niet-vertrouwde map start jdtls van Java zonder zijn Maven- of
Gradle-build, en de servers voor Kotlin, Scala, Rust, Ruby, C# en Clojure wachten. Zie
[Servers die de build van een project laden](/docs/lsp#servers-that-load-a-projects-build).

Het geldt ook voor twee XML-functies. De
[Maven-server voor `pom.xml`](/docs/xml#pomxml-and-the-maven-server) zoekt de
parents, plug-ins en repository's op die een pom noemt en kan hun code uitvoeren, dus een
`pom.xml` in een niet-vertrouwde map wordt met de gewone XML-server bewerkt tot je
hem vertrouwt. Met [Schema’s downloaden](/docs/xml#xml-settings) op *Alleen in
vertrouwde mappen* haalt de XML-server de schema’s die een bestand noemt alleen in een
vertrouwde map op. In elk van deze gevallen biedt het bestand **Map vertrouwen** aan, en
**Werkruimte: Deze map vertrouwen** in het palet vertrouwt de map van het actieve bestand:
het geopende project als het bestand daarin staat, anders het eigen Maven-project van een pom. Het
vraagt het eerst, met Annuleren als standaard, en geldt ook voor builds. Het vertrouwen
voor de map intrekken schakelt ze weer uit.

Bekijk of trek het vertrouwen in via **Instellingen → Geavanceerd → Vertrouwde mappen**, met de
knop **Intrekken** in de kop van het venster Maven of Gradle (dat
*Vertrouwd* of *Nog niet vertrouwd* toont), of vanuit het palet met
`workspace.manageTrust` en `workspace.revokeTrust`. Het intrekken voor een map die
nog door een vertrouwde bovenliggende map wordt gedekt, vertelt je dat, in plaats van een intrekking
te melden die de bovenliggende map zou overschrijven. **Alles verwijderen** in de lijst vraagt het eerst en noemt hoeveel
mappen hun vertrouwen verliezen.

Een map op een [externe host](/docs/remote) wordt los vertrouwd: `/srv/app` op een
server vertrouwen vertrouwt geen lokale `/srv/app`, en andersom ook niet.
