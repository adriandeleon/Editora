---
title: Testrunner
description: "Tests uitvoeren en debuggen vanuit de marge of het venster Testresultaten, met live resultaten, mislukte tests opnieuw uitvoeren, en Java-, Python-, JavaScript-, Go-, Rust- en andere frameworks."
source: 4c66ff6da0f9
---

Onderdeel van [Buildtools](/docs/build-tools).

Het uitvoeren van de **test**-taak van een buildtool, vanuit de takenboom, het palet
(`test.run`) of een margepictogram, wordt onderschept en getoond in een eigen toolvenster **Testresultaten**
(`M-g e` in het Emacs-sneltoetsenschema) in plaats van alleen als ruwe consoletekst. Hetzelfde
ene proces draait nog steeds, en de ruwe uitvoer stroomt nog steeds naar de Uitvoer-console.

Het venster toont een statuskop met aantallen geslaagd / mislukt / overgeslagen, een voortgangsbalk
en de verstreken tijd, boven een boom van suites en tests. Een test selecteren toont de
foutmelding, de stacktrace en de vastgelegde uitvoer ervan in het detailvenster, met
**klikbare stackframes**. Dubbelklikken of `Enter` op een test springt naar de
broncode ervan. Rechtsklikken op een testrij biedt **Ga naar test**, **Deze test opnieuw uitvoeren**
en **Deze test debuggen**; op een klasserij **Ga naar testklasse**, **Deze klasse opnieuw
uitvoeren** en **Deze klasse debuggen**. Het item Debuggen verschijnt waar de Java-debugger
beschikbaar is. Dezelfde rijen werken vanaf het toetsenbord op de geselecteerde test:
`test.goToSelected`, `test.rerunSelected` en `test.debugSelected`. De
filterknoppen zijn `test.togglePassed`, `test.toggleFailed` en
`test.toggleSkipped`, `test.toggleFollow` houdt het nieuwste resultaat in beeld, en
`test.findInOutput` doorzoekt de uitvoer van de geselecteerde test. De uitvoer, foutmelding en stacktrace van een test worden
bewaard tot 200.000 tekens; daarboven worden het begin en het einde getoond, met
een regel ertussen die zegt hoeveel er is weggelaten.

Resultaten worden per tool geparseerd: Maven en Gradle lezen de JUnit-XML-rapporten terwijl ze
worden geschreven (een eigen Surefire- of Failsafe-`<reportsDirectory>` van de pom, of
van zijn parent, wordt ook gelezen), Go gebruikt `go test -json`, npm leest TAP als de
reporter dat uitstuurt, en Cargo parseert de uitvoer van libtest. Voor `node --test` leest Testresultaten ook
de eigen standaarduitvoer van node:test, zodat `"test": "node --test"` de boom vult zonder
reportervlag. In TAP-uitvoer is een `describe`-blok een groep, geen mislukte test,
en een mislukking toont de fout en stack ervan.

Een testbestand dat *Bestand uitvoeren* of *Test bij cursor uitvoeren* onder zijn eigen runner uitvoert,
vult ook Testresultaten, terwijl de Uitvoeren-console het gebruikelijke rapport van de runner toont:

| Runner | Hoe Testresultaten het leest |
| --- | --- |
| Jest | `--json --outputFile`, als de run eindigt |
| Vitest | zijn `json`-reporter naast de standaardreporter, als de run eindigt |
| Deno | `deno test --junit-path`, als de run eindigt |
| RSpec | `--format json --out` naast het consoleformaat dat je `.rspec` noemt (anders `progress`), als de run eindigt |
| Minitest, `bin/rails test` | de uitgebreide console (`-v`), test voor test |
| PHPUnit | `--log-junit`, als de run eindigt |
| ExUnit | `mix test --trace`, test voor test |
| `dart test`, `flutter test` | `--file-reporter json:`, als de run eindigt |
| GoogleTest | `--gtest_output=xml:`, als de run eindigt |
| Catch2 | zijn XML-reporter naast de consolereporter (Catch2 2: alleen de XML-reporter), als de run eindigt |
| doctest | zijn XML-reporter, als de run eindigt (de console zegt weinig) |

Een rij opent haar test waar die mislukte, anders waar die is gedeclareerd. **Mislukte tests opnieuw
uitvoeren** en **Deze test opnieuw uitvoeren** beperken de run van het bestand met het eigen
filter van de runner: `-t` voor Jest en Vitest, `--filter` voor Deno en PHPUnit, `--example`
voor RSpec, `-n` voor Minitest, `--only test:` voor ExUnit, `--name` voor Dart,
`--gtest_filter` voor GoogleTest, een testspecificatie voor Catch2 en `--test-case` voor
doctest. Een C- of C++-testprogramma wordt daarvoor opnieuw gebouwd
([C & C++](/docs/c-cpp#tests)).
*Bestand uitvoeren* op een Dart-testbestand voert `dart test` uit (`flutter test` in een
Flutter-pakket). Tests van sbt, Mill en Scala CLI worden nog niet
gelezen: hun uitvoer blijft in de Uitvoer-console. Waar geen gestructureerd formaat beschikbaar is, zegt het
venster dat en verwijst het naar de Uitvoer-console.

Voor een ongefilterde JVM-run scant Editora vooraf de testbronnen van het project en
**vult het de hele verwachte lijst vooraf grijs in**, waarbij elk item groen of
rood wordt zodra de resultaten binnenkomen, zodat een lange run leest als een voortgangsbalk in plaats van klassen
die al klaar verschijnen. Geparametriseerde en dynamische tests worden weggelaten uit de
voorinvulling, omdat hun case-id's tijdens het uitvoeren worden gegenereerd.

![Het toolvenster Testresultaten na een Maven-run: 9 van 9 tests geslaagd met een volle groene balk en 2,0 s, een filterveld, de boom met de methoden van ShelfTest, elk afgevinkt met de tijd, en rechts de samenvatting van de run: 9 geslaagd, 0 mislukt, 0 overgeslagen](/screenshots/docs/test-results.png "Testresultaten na een Maven-testrun: aantallen in de kop, elke test in de boom.")

Een test die Surefire opnieuw heeft uitgevoerd (`rerunFailingTestsCount`), toont zijn herhalingen: een
test die slaagde bij een herhaling, is gemarkeerd als **flaky ×n**, een die bij elke poging mislukte als
**opnieuw geprobeerd ×n**, en het detailvenster bevat de trace van elke poging. Een filter dat
nergens mee overeenkomt, zoals een met de hand getypte `-Dtest=` in *Aangepast uitvoeren…*, toont
*Geen test kwam overeen met het filter — er is niets uitgevoerd* in plaats van een mislukte build.

JUnit-testklassen en -methoden krijgen ook een **uitvoerpictogram in de marge** (met een
tooltip die zegt wat het uitvoert), en het rechtsklikmenu van een testbestand biedt **Tests
uitvoeren** voor de hele klasse. `test.runAtCaret` en `test.runClassAtCaret` doen hetzelfde
vanaf het toetsenbord (`test.debugClassAtCaret` debugt de klasse), en `test.rerun`, `test.rerunFailed` en `test.stop`
sturen de run. Deze JUnit-margepictogrammen hebben een gedetecteerd Maven- of Gradle-project
nodig. Kotlin- en Groovy-testbestanden krijgen ze ook: een JUnit-test in Kotlin kan
een naam tussen backticks hebben (``fun `adds a book`()``), de featuremethoden van een Spock-specificatie
(`def "adds a book"()`) zijn tests, en een Kotest-spec (`StringSpec`,
`FunSpec`, `DescribeSpec` en de andere spec-stijlen) draait als hele klasse (zie
[Kotlin-tests](/docs/kotlin#tests) en [Groovy-tests](/docs/groovy#tests)).
Python-testbestanden krijgen hun eigen pictogrammen, één per test (zie
[Python-tests](#python-tests)). Een JavaScript- of TypeScript-testbestand heeft één ▶ voor
het hele bestand, die het uitvoert onder Jest, Vitest, Deno of `node --test` (zie
[JavaScript- en TypeScript-tests](/docs/javascript-typescript#tests)); de
resultaten kunnen test voor test of alleen de mislukte opnieuw worden uitgevoerd.

**Test bij cursor uitvoeren** (`test.runAtCaret`) voert ook één test uit in de andere testbestanden
die Editora bij de cursor debugt, zonder de debugger: het voert het bestand uit zoals
*Bestand uitvoeren* dat doet, beperkt tot de test waarin de cursor staat (het hele bestand als de
cursor in geen enkele staat). Dat is een Go-test (`-test.run`), een Rust-`#[test]` (het pad ervan,
exact), een Dart-`test` of -`group` (`dart test --plain-name`), een `node:test`-test
(`--test-name-pattern`, naar Testresultaten), een Deno-test, een Jest- of Vitest-test,
een RSpec-voorbeeld (`rspec file:line`), een Minitest-test
(`bin/rails test file:line` in een Rails-app, anders `-n`), een PHPUnit-test (`--filter`), een ExUnit-test
(`mix test file:line`) en een C#-test (`dotnet test --filter`). De uitvoer ervan
gaat waar die van *Bestand uitvoeren* heen gaat: de Uitvoeren-console, en Testresultaten voor elk
van deze runners behalve Go, Rust en C#.

Tests in **geneste klassen** hebben hun eigen pictogrammen: een methode in een JUnit-`@Nested`-klasse,
of in een statische geneste testklasse, krijgt een ▶, net als
de geneste klasse zelf. Uitvoeren en Debuggen spreken de geneste klasse aan als
`Outer$Inner`, zodat alleen de tests van die klasse draaien. Een klasse waarvan alle tests in
geneste klassen staan, wordt op dezelfde manier gemarkeerd.

**Test bij cursor debuggen** (`test.debugAtCaret`) en het contextmenu van de testresultaten
starten de geselecteerde JUnit-methode of -klasse via Maven of Gradle met de JVM
gepauzeerd, en koppelen daarna automatisch de Java-debugger van Editora. Daarvoor is
dezelfde Java-debugadapter nodig als voor gewoon Java-debuggen. Bij Maven kiest Editora vóór het starten een
vrije loopbackpoort, geeft die door in `-Dmaven.surefire.debug`,
en koppelt zodra de geforkte JVM erop luistert, omdat Surefire 3 de
JDWP-banner "Listening for transport" pas afdrukt nadat de test is uitgevoerd. Tijdens het
wachten toont de kop van Testresultaten *Debuggen: wachten tot de test-JVM poort N
opent…*, en **Debuggen: Stoppen** (`debug.stop`) beëindigt de Maven-run voordat er een sessie bestaat. Na
60 s zonder luisteraar meldt de status dat en verwijst naar het venster Uitvoer. Een
volgende fork van dezelfde run (meerdere forks, herhalingen) wordt gekoppeld nadat de
eerste klaar is; forks worden een voor een gedebugd. De test-JVM drukt één
regel "Debugger failed to attach: handshake failed" af in de Uitvoer-console: dat
is de poortcontrole van Editora, geen fout. Gradle houdt zijn eigen banner. In een JavaScript- of TypeScript-testbestand
debugt Test bij cursor debuggen de test bij de cursor onder zijn runner (zie
[JavaScript en TypeScript debuggen](/docs/javascript-typescript#debugging)). In een Go-testbestand debugt het de
testfunctie bij de cursor onder Delve, en in een Rust-`#[test]`-functie alleen die
test onder CodeLLDB (zie [Go debuggen](/docs/go#debugging) en
[Rust debuggen](/docs/rust#debugging)).

## Testcontainers

JUnit-tests die [Testcontainers](https://testcontainers.com) gebruiken, hebben niets
van Editora nodig buiten wat elke Maven- of Gradle-test nodig heeft: de buildtool voert
ze uit, Testcontainers start hun containers, en Testresultaten, de ▶ in de marge en
Test bij cursor uitvoeren en debuggen werken zoals bij elke andere test. Wat ze nodig hebben,
is een container-engine die Testcontainers kan bereiken: Docker, of Podman met de API-socket
aan (`systemctl --user enable --now podman.socket` op Linux).

De test-JVM krijgt de omgeving van Editora, met de `PATH` van je login-shell toegevoegd,
maar niet de andere variabelen die de opstartbestanden van je shell instellen. Gestart vanuit een
terminal geeft Editora `DOCKER_HOST` en de andere `TESTCONTAINERS_`-variabelen
door. Gestart vanaf het bureaublad heeft het ze niet, dus een Podman-socket die alleen
in `DOCKER_HOST` is ingesteld, wordt niet gevonden. Zet de socket in plaats daarvan in `~/.testcontainers.properties`,
dat Testcontainers leest, hoe de JVM ook is gestart:

```properties
docker.host=unix:///run/user/1000/podman/podman.sock
```

Gebruik je eigen gebruikers-id in plaats van `1000` (`id -u`). Docker Desktop, en de eigen
socket van Docker op Linux, hebben geen instelling nodig.

De eerste run haalt elke image op, wat even kan duren. Testcontainers logt het
ophalen en het starten van de container via SLF4J, dus een `slf4j-simple` met testscope
toont ze in de Uitvoer-console, terwijl Testresultaten wacht op het eerste
resultaat. Markeer de klasse met `@Testcontainers(disabledWithoutDocker = true)` om haar te laten
overslaan in plaats van mislukken op een machine zonder draaiende engine.

![Testresultaten na een Maven-run van ShelfTest, waarvan de tests PostgreSQL in een container gebruiken: 1 van 7 tests mislukt, 5 geslaagd, 1 mislukt en 1 overgeslagen. De mislukte test is geselecteerd, en het detailvenster toont de assertie, verwacht 0.00 maar was 0. De editor erboven heeft de @Testcontainers-klasse en het PostgreSQLContainer-veld ervan.](/screenshots/docs/test-results-testcontainers.png "Een Testcontainers-testklasse in Testresultaten: de container start één keer, daarna vult het resultaat van elke test zich in.")

`samples/tests/testcontainers/` in de broncode is een Maven-project waarvan de tests
op deze manier tegen PostgreSQL draaien.

## Python-tests

Python-tests hebben geen buildtool nodig. Een testbestand (`test_*.py` of `*_test.py`) krijgt
een ▶ bij elke test die pytest zou verzamelen: elke `test`-functie, elke klasse met de naam
`Test…` of die is afgeleid van `unittest.TestCase`, en elk van de `test`-methoden ervan.
De eerste regel krijgt nog een ▶, **De tests in dit bestand uitvoeren**. Bestand uitvoeren
(`file.run`) op een testbestand voert de tests ervan uit in plaats van het bestand. Het rechtsklikmenu
biedt **Deze test uitvoeren** of **Tests uitvoeren**, en **Test bij cursor uitvoeren**
(`test.runAtCaret`) en **Testklasse bij cursor uitvoeren** (`test.runClassAtCaret`)
werken vanaf het toetsenbord. **Tests uitvoeren** (`test.run`) voert elke test van het
project uit als er een Python-bestand vooraan staat, of als er geen buildtool wordt gevonden en de
projectroot een `pyproject.toml`, `setup.py`, `setup.cfg`, `pytest.ini`,
`tox.ini` of `conftest.py` heeft.

De tests draaien met dezelfde Python als Uitvoeren (zie
[Python-scripts](/docs/python#running)), met de projectroot en de
map `src/` ervan in `PYTHONPATH`:

- **Met pytest** geïnstalleerd voor die Python voert Editora `python -m pytest` uit
  vanuit de projectroot (de map van het bestand als er geen project is) en leest het
  JUnit-XML-rapport ervan in Testresultaten. Foutlocaties zoals
  `tests/test_cart.py:14` zijn klikbaar.
- **Zonder pytest** draaien tests die met `unittest.TestCase` zijn geschreven met de eigen
  `python -m unittest` van Python, vanuit de map van het testbestand (een run voor het hele project
  vanuit de map `tests` van het project, anders de root), en de statusregel meldt
  dat. Hun resultaten vullen Testresultaten terwijl ze worden afgedrukt.
- **Anders** noemt de statusregel de Python en hoe je pytest daar
  installeert, bijvoorbeeld `.venv/bin/python -m pip install pytest`.

De uitvoer van de opdracht stroomt naar de console **Uitvoeren**, die begint met de
opdrachtregel; Stoppen daar of in Testresultaten stopt de tests. **Mislukte tests opnieuw
uitvoeren** (`test.rerunFailed`) voert alleen de tests uit die mislukten, en
**Deze test opnieuw uitvoeren**, **Ga naar test** en **Tests opnieuw uitvoeren** (`test.rerun`) werken zoals
voor JUnit; **Laatste opnieuw uitvoeren** in het venster Uitvoeren herhaalt de testrun ook.
**Deze test debuggen** en Test bij cursor debuggen worden beschreven onder
[Debugging](/docs/debugging). Met de testrunner uitgeschakeld draaien Python-tests
nog steeds, alleen in de Uitvoeren-console.

Zet de hele functie aan of uit onder **Instellingen → Buildtools**
(`view.toggleTestRunner`). Ze staat uit in de [Eenvoudige UI-modus](/docs/workspace).

## Codedekking

Editora toont de dekking die je eigen tools meten: het leest de rapporten die ze
schrijven, en **Tests uitvoeren met dekking** kan ze er een laten schrijven. Elk bestand dat een rapport dekt,
krijgt een dunne streep in de marge, vóór de Git-wijzigingsbalken:

- **groen**: de tests hebben de regel uitgevoerd;
- **amber**: de regel is uitgevoerd, maar sommige takken ervan nooit;
- **rood**: de tests hebben de regel nooit uitgevoerd.

Beweeg de muis over een streep om te zien wat die betekent. De statusbalk toont het aandeel
gedekte regels van het bestand, zoals **Dekking 82%**. De tooltip geeft de aantallen, en
erop klikken gaat naar de volgende rode of amberkleurige regel
(**Dekking: Naar volgende niet-gedekte regel**, `coverage.nextUncoveredLine`,
die bovenaan verdergaat na het einde).

Editora zoekt rapporten in de map van het project, en in elke map direct
daaronder (een Maven-module, een Gradle-subproject, een pakket van een monorepo), waar
de gangbare tools ze standaard schrijven:

| Formaat | Geschreven door | Gezocht op |
|---|---|---|
| LCOV | Jest, Vitest, c8, nyc, Karma, Dart en Flutter, `cargo llvm-cov --lcov` | `coverage/lcov.info`, `lcov.info`, `coverage/lcov/lcov.info` |
| Cobertura XML | coverage.py (`coverage xml`, `pytest --cov-report=xml`), de cobertura-reporter van Jest | `coverage.xml`, `coverage/cobertura-coverage.xml`, `cobertura.xml`, `target/site/cobertura/coverage.xml` |
| JaCoCo XML | Maven en Gradle met JaCoCo, Kover | `target/site/jacoco/jacoco.xml`, `target/site/jacoco-aggregate/jacoco.xml`, `build/reports/jacoco/test/jacocoTestReport.xml`, `build/reports/kover/report.xml` |
| Go-coverprofiel | `go test -coverprofile=…` | `coverage.out`, `cover.out`, `coverage.txt`, `c.out` |

Meerdere rapporten worden samengevoegd: een regel telt als uitgevoerd als een rapport zegt dat hij
is uitgevoerd. De relatieve paden van een rapport horen bij de map waarvoor het is geschreven (de
module of het pakket waarvan de `coverage/` of `target/` het bevat): een LCOV-pad is het bestand van die
map, en een JaCoCo-, Cobertura- of Go-pad komt alleen overeen met bestanden onder die
map. Zo houden de `src/index.ts` van twee pakketten elk hun eigen dekking. Een Go-profiel
noemt bestanden op importpad, en Editora koppelt die paden aan bestanden met behulp van de
module in `go.mod`.

Er wordt opnieuw naar de rapporten gezocht als een testrun eindigt, als het venster weer
vooraan komt, als je van tabblad wisselt (hoogstens om de paar seconden), en bij
**Dekking: Opnieuw laden** (`coverage.reload`), dat ook zegt wat het heeft gevonden. Een
rapport dat niet is gewijzigd, wordt niet opnieuw gelezen. In een project op een andere computer (via
SSH) wordt één keer gezocht als je het opent; daarna alleen als een testrun eindigt en
bij **Dekking: Opnieuw laden**, omdat elke zoekactie daar een retour per plek kost. Eén zoekactie
leest hoogstens 256 MB aan rapporten, elk tot 128 MB. De strepen bewegen mee met regels die je
invoegt of verwijdert, en blijven op die regels als je opslaat. Een regel die je na
het rapport hebt getypt, heeft geen streep. Zodra je een bestand opslaat waarvan het rapport ouder is, vervagen
de strepen ervan totdat de tests opnieuw draaien.

### Tests uitvoeren met dekking

**Tests uitvoeren met dekking** (`test.runWithCoverage`, in **Uitvoeren → Bouwen**) voert de
tests van het project uit via de buildtool met gemeten dekking, zonder dat het
project hoeft te worden gewijzigd. De resultaten vullen Testresultaten zoals gewoonlijk, en de marge
toont de dekking als de run eindigt, ook als Testresultaten uit staat of bezig is met
een andere run.

| Buildtool | Hoe | Rapport |
|---|---|---|
| Maven | JaCoCo volledig benoemd rond `test` (`-Dmaven.test.failure.ignore=true org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent test …:report`) | `target/site/jacoco/jacoco.xml` |
| Gradle (7 of nieuwer) | JaCoCo toegepast door een init-script dat Editora naar zijn configuratiemap schrijft, voor elk project met de Java-plug-in | `build/reports/jacoco/test/jacocoTestReport.xml` |
| Go | `go test ./... -coverprofile=coverage.out` | `coverage.out` |
| npm | `npm run test -- --coverage`, wat Jest accepteert | `coverage/lcov.info` |

- **Maven met mislukte tests** schrijft toch het rapport: de run gaat door naar
  `jacoco:report` na een mislukte test. Testresultaten toont de mislukkingen, gelezen
  uit de rapporten van Surefire, ook al eindigt Maven zelf met BUILD SUCCESS.
- **Vitest** schrijft alleen LCOV als de configuratie erom vraagt:
  `coverage: { reporter: ['text', 'lcov'] }`.
- **Andere tools** kunnen het niet zonder het project te wijzigen, en de opdracht meldt dat.
  Voor Cargo schrijft `cargo llvm-cov --lcov --output-path lcov.info` een rapport dat
  Editora leest.
- **Python:** voer pytest uit met pytest-cov (`pytest --cov --cov-report=xml`).
- **Gradle op een externe host** wordt niet aangeboden, omdat het init-script op deze
  machine staat.
- **Dekking uitgeschakeld:** de opdracht vraagt je die eerst aan te zetten.

Zet dekking uit onder **Instellingen → Buildtools → Codedekking tonen**, of met
**Dekking: Dekking in-/uitschakelen** (`coverage.toggle`). Dekking heeft een open
project nodig, en een rapport dat ergens anders is opgeslagen, wordt niet gevonden.
