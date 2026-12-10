---
title: Test-Runner
description: "Tests aus der Randspalte oder dem Fenster Testergebnisse ausführen und debuggen, mit Live-Ergebnissen, dem erneuten Ausführen von Fehlschlägen und Frameworks für Java, Python, JavaScript, Go, Rust und mehr."
source: 4c66ff6da0f9
---

Teil von [Build-Werkzeuge](/docs/build-tools).

Wenn Sie die **Test**-Aufgabe eines Build-Werkzeugs ausführen, ob aus dem Aufgabenbaum, der Palette
(`test.run`) oder über ein Symbol in der Randspalte, wird sie abgefangen und in einem eigenen Werkzeugfenster **Testergebnisse**
(`M-g e` in der Emacs-Belegung) gezeigt, statt nur als roher Konsolentext. Es läuft weiterhin
derselbe einzelne Prozess, und seine rohe Ausgabe streamt weiterhin in die Ausgabekonsole.

Das Fenster zeigt eine Statuskopfzeile mit den Zahlen für bestanden / fehlgeschlagen / übersprungen, einen Fortschrittsbalken
und die verstrichene Zeit, über einem Baum aus Suiten und Tests. Wenn Sie einen Test auswählen, zeigt der Detailbereich seine
Fehlermeldung, seinen Stacktrace und die erfasste Ausgabe, mit
**anklickbaren Stack-Frames**. Doppelklick oder `Enter` auf einem Test springt zu seinem
Quelltext. Ein Rechtsklick auf eine Testzeile bietet **Zum Test springen**, **Diesen Test erneut ausführen**
und **Diesen Test debuggen**; auf einer Klassenzeile **Zur Testklasse springen**, **Diese Klasse erneut
ausführen** und **Diese Klasse debuggen**. Der Debug-Eintrag erscheint dort, wo der Java-Debugger
verfügbar ist. Dieselben Zeilen funktionieren über die Tastatur auf dem ausgewählten Test:
`test.goToSelected`, `test.rerunSelected` und `test.debugSelected`. Die
Filterschaltflächen sind `test.togglePassed`, `test.toggleFailed` und
`test.toggleSkipped`, `test.toggleFollow` hält das neueste Ergebnis im Blick, und
`test.findInOutput` durchsucht die Ausgabe des ausgewählten Tests. Ausgabe, Fehlermeldung und Stacktrace eines Tests werden
bis zu 200.000 Zeichen aufbewahrt; darüber hinaus werden Anfang und Ende gezeigt, mit
einer Zeile dazwischen, die sagt, wie viel ausgelassen wurde.

Die Ergebnisse werden pro Werkzeug gelesen: Maven und Gradle lesen die JUnit-XML-Berichte, während sie
geschrieben werden (ein eigenes `<reportsDirectory>` für Surefire oder Failsafe im POM oder
in seinem Parent wird ebenfalls gelesen), Go verwendet `go test -json`, npm liest TAP, wenn der
Reporter es ausgibt, und Cargo liest die Ausgabe von libtest. Für `node --test` liest Testergebnisse auch
die eigene Standardausgabe von node:test, sodass `"test": "node --test"` den Baum ohne
Reporter-Option füllt. In TAP-Ausgabe ist ein `describe`-Block eine Gruppe, kein fehlgeschlagener Test,
und ein Fehlschlag zeigt seinen Fehler und Stack.

Eine Testdatei, die *Datei ausführen* oder *Test an Cursorposition ausführen* unter ihrem eigenen Runner ausführt,
füllt ebenfalls die Testergebnisse, während die Konsole Ausführen den üblichen Bericht des Runners zeigt:

| Runner | Wie Testergebnisse ihn liest |
| --- | --- |
| Jest | `--json --outputFile`, am Ende des Laufs |
| Vitest | sein `json`-Reporter neben dem Standard-Reporter, am Ende des Laufs |
| Deno | `deno test --junit-path`, am Ende des Laufs |
| RSpec | `--format json --out` neben dem Konsolenformat, das Ihre `.rspec` nennt (sonst `progress`), am Ende des Laufs |
| Minitest, `bin/rails test` | die ausführliche Konsolenausgabe (`-v`), Test für Test |
| PHPUnit | `--log-junit`, am Ende des Laufs |
| ExUnit | `mix test --trace`, Test für Test |
| `dart test`, `flutter test` | `--file-reporter json:`, am Ende des Laufs |
| GoogleTest | `--gtest_output=xml:`, am Ende des Laufs |
| Catch2 | sein XML-Reporter neben dem Konsolen-Reporter (Catch2 2: nur der XML-Reporter), am Ende des Laufs |
| doctest | sein XML-Reporter, am Ende des Laufs (die Konsole sagt wenig) |

Eine Zeile öffnet ihren Test dort, wo er fehlschlug, sonst dort, wo er deklariert ist. **Fehlgeschlagene Tests
erneut ausführen** und **Diesen Test erneut ausführen** schränken den Lauf der Datei mit dem eigenen Filter des Runners
ein: `-t` für Jest und Vitest, `--filter` für Deno und PHPUnit, `--example`
für RSpec, `-n` für Minitest, `--only test:` für ExUnit, `--name` für Dart,
`--gtest_filter` für GoogleTest, eine Testspezifikation für Catch2 und `--test-case` für
doctest. Ein C- oder C++-Testprogramm wird davor neu gebaut
([C & C++](/docs/c-cpp#tests)).
*Datei ausführen* auf einer Dart-Testdatei führt `dart test` aus (`flutter test` in einem
Flutter-Paket). Tests von sbt, Mill und Scala CLI werden noch nicht
gelesen: Ihre Ausgabe bleibt in der Ausgabekonsole. Wo kein strukturiertes Format verfügbar ist, sagt das
Fenster das und verweist auf die Ausgabekonsole.

Bei einem ungefilterten JVM-Lauf durchsucht Editora vorab die Testquellen des Projekts und
**füllt die ganze erwartete Liste ausgegraut vor**. Jeder Eintrag wird grün oder
rot, sobald Ergebnisse eintreffen, sodass sich ein langer Lauf wie ein Fortschrittsbalken liest, statt dass Klassen
erst erscheinen, wenn sie schon fertig sind. Parametrisierte und dynamische Tests bleiben aus der
Vorbefüllung heraus, da ihre Fall-IDs erst zur Laufzeit erzeugt werden.

![Das Werkzeugfenster Testergebnisse nach einem Maven-Lauf: 9 von 9 Tests bestanden, mit vollem grünem Balken und 2,0 s, ein Filterfeld, der Baum der Methoden von ShelfTest, jede mit Haken und ihrer Zeit, und rechts die Zusammenfassung des Laufs: 9 bestanden, 0 fehlgeschlagen, 0 übersprungen](/screenshots/docs/test-results.png "Testergebnisse nach einem Maven-Testlauf: Zahlen in der Kopfzeile, jeder Test im Baum.")

Ein Test, den Surefire erneut ausgeführt hat (`rerunFailingTestsCount`), zeigt seine Wiederholungen: Ein
Test, der bei einer Wiederholung bestand, ist als **instabil ×n** markiert, einer, der bei jedem Versuch fehlschlug, als
**wiederholt ×n**, und der Detailbereich enthält den Trace jedes Versuchs. Ein Filter, der
auf nichts passt, etwa ein von Hand eingetipptes `-Dtest=` in *Benutzerdefiniert ausführen…*, meldet
*Kein Test entsprach dem Filter — es wurde nichts ausgeführt* statt eines fehlgeschlagenen Builds.

JUnit-Testklassen und -methoden bekommen außerdem ein **Ausführen-Symbol in der Randspalte** (mit einem
Tooltip, der nennt, was es ausführt), und das Kontextmenü einer Testdatei bietet **Tests
ausführen** für die ganze Klasse. `test.runAtCaret` und `test.runClassAtCaret` tun
dasselbe über die Tastatur (`test.debugClassAtCaret` debuggt die Klasse), und `test.rerun`, `test.rerunFailed` und `test.stop`
steuern den Lauf. Diese JUnit-Symbole in der Randspalte brauchen ein erkanntes Maven- oder Gradle-Projekt.
Kotlin- und Groovy-Testdateien bekommen sie auch: Ein JUnit-Test in Kotlin kann
einen Namen in Backticks haben (``fun `adds a book`()``), die Feature-Methoden einer Spock-Spezifikation
(`def "adds a book"()`) sind Tests, und eine Kotest-Spec (`StringSpec`,
`FunSpec`, `DescribeSpec` und die anderen Spec-Stile) läuft als ganze Klasse (siehe
[Kotlin-Tests](/docs/kotlin#tests) und [Groovy-Tests](/docs/groovy#tests)).
Python-Testdateien bekommen ihre eigenen, eines pro Test (siehe
[Python-Tests](#python-tests)). Eine JavaScript- oder TypeScript-Testdatei hat ein ▶ für
die ganze Datei, das sie unter Jest, Vitest, Deno oder `node --test` ausführt (siehe
[JavaScript- und TypeScript-Tests](/docs/javascript-typescript#tests)); ihre
Ergebnisse lassen sich einzeln oder nur die fehlgeschlagenen erneut ausführen.

**Test an Cursorposition ausführen** (`test.runAtCaret`) führt auch in den anderen Testdateien,
die Editora am Cursor debuggt, einen einzelnen Test aus, ohne den Debugger: Es führt die Datei aus wie
*Datei ausführen*, eingeschränkt auf den Test, in dem der Cursor steht (die ganze Datei, wenn der
Cursor in keinem steht). Das ist ein Go-Test (`-test.run`), ein Rust-`#[test]` (genau sein Pfad),
ein Dart-`test` oder eine `group` (`dart test --plain-name`), ein `node:test`-Test
(`--test-name-pattern`, in die Testergebnisse), ein Deno-Test, ein Jest- oder Vitest-Test,
ein RSpec-Beispiel (`rspec file:line`), ein Minitest-Test
(`bin/rails test file:line` in einer Rails-App, sonst `-n`), ein PHPUnit-Test (`--filter`), ein ExUnit-Test
(`mix test file:line`) und ein C#-Test (`dotnet test --filter`). Seine Ausgabe
geht dorthin, wohin die von *Datei ausführen* geht: in die Konsole Ausführen, und für jeden dieser Runner außer Go, Rust und C#
in die Testergebnisse.

Tests in **verschachtelten Klassen** haben eigene Symbole: Eine Methode in einer JUnit-Klasse mit
`@Nested` oder in einer statischen verschachtelten Testklasse bekommt ein ▶, ebenso
die verschachtelte Klasse selbst. Ausführen und Debuggen sprechen die verschachtelte Klasse als
`Outer$Inner` an, sodass nur die Tests dieser Klasse laufen. Eine Klasse, deren Tests alle in
verschachtelten Klassen liegen, ist genauso markiert.

**Test an Cursorposition debuggen** (`test.debugAtCaret`) und das Kontextmenü der Testergebnisse
starten die ausgewählte JUnit-Methode oder -Klasse über Maven oder Gradle mit angehaltener JVM
und hängen dann automatisch den Java-Debugger von Editora an. Dafür ist derselbe
Java-Debug-Adapter nötig wie für gewöhnliches Java-Debuggen. Unter Maven wählt Editora vor dem Start einen
freien Loopback-Port, übergibt ihn in `-Dmaven.surefire.debug`
und hängt sich an, sobald die geforkte JVM darauf lauscht, denn Surefire 3 gibt
das JDWP-Banner „Listening for transport“ erst aus, nachdem der Test gelaufen ist. Während es
wartet, zeigt die Kopfzeile der Testergebnisse *Debug: warte, bis die Test-JVM Port N öffnet…*,
und **Debuggen: Stoppen** (`debug.stop`) beendet den Maven-Lauf, bevor eine Sitzung besteht. Nach
60 s ohne lauschende JVM sagt das der Status und verweist auf das Ausgabefenster. Ein
weiterer Fork desselben Laufs (mehrere Forks, Wiederholungen) wird angehängt, nachdem der
erste fertig ist; Forks werden einer nach dem anderen debuggt. Die Test-JVM gibt in der Ausgabekonsole eine Zeile
„Debugger failed to attach: handshake failed“ aus: Das ist
Editoras Portprüfung, kein Fehler. Gradle behält sein eigenes Banner. In einer JavaScript- oder TypeScript-Testdatei
debuggt Test an Cursorposition debuggen den Test am Cursor unter seinem Runner (siehe
[JavaScript und TypeScript debuggen](/docs/javascript-typescript#debugging)). In einer Go-Testdatei debuggt es die
Testfunktion am Cursor unter Delve und in einer Rust-Funktion mit `#[test]` diesen
Test allein unter CodeLLDB (siehe [Go debuggen](/docs/go#debugging) und
[Rust debuggen](/docs/rust#debugging)).

## Testcontainers

JUnit-Tests, die [Testcontainers](https://testcontainers.com) verwenden, brauchen von Editora
nichts über das hinaus, was jeder Maven- oder Gradle-Test braucht: Das Build-Werkzeug führt
sie aus, Testcontainers startet ihre Container, und Testergebnisse, das ▶ in der Randspalte sowie
Test an Cursorposition ausführen und debuggen funktionieren wie bei jedem anderen Test. Was sie brauchen,
ist eine Container-Engine, die Testcontainers erreicht: Docker oder Podman mit eingeschaltetem API-Socket
(`systemctl --user enable --now podman.socket` unter Linux).

Die Test-JVM bekommt die Umgebung von Editora, ergänzt um den `PATH` Ihrer Login-Shell,
aber nicht die anderen Variablen, die die Startdateien Ihrer Shell setzen. Aus einem
Terminal gestartet, reicht Editora `DOCKER_HOST` und die anderen `TESTCONTAINERS_`-Variablen
weiter. Vom Desktop gestartet, hat es sie nicht, sodass ein Podman-Socket, der nur
in `DOCKER_HOST` gesetzt ist, nicht gefunden wird. Tragen Sie den Socket stattdessen in `~/.testcontainers.properties`
ein; diese Datei liest Testcontainers, egal wie die JVM gestartet wurde:

```properties
docker.host=unix:///run/user/1000/podman/podman.sock
```

Setzen Sie statt `1000` Ihre eigene Benutzer-ID ein (`id -u`). Docker Desktop und Dockers
eigener Socket unter Linux brauchen keine Einstellung.

Der erste Lauf lädt jedes Image herunter, was eine Weile dauern kann. Testcontainers protokolliert
das Herunterladen und den Containerstart über SLF4J, sodass ein `slf4j-simple` im Test-Scope
sie in der Ausgabekonsole zeigt, während die Testergebnisse auf das erste
Ergebnis warten. Markieren Sie die Klasse mit `@Testcontainers(disabledWithoutDocker = true)`, damit sie
auf einem Rechner ohne laufende Engine übersprungen wird, statt fehlzuschlagen.

![Testergebnisse nach einem Maven-Lauf von ShelfTest, dessen Tests PostgreSQL in einem Container verwenden: 1 von 7 Tests fehlgeschlagen, 5 bestanden, 1 fehlgeschlagen und 1 übersprungen. Der fehlschlagende Test ist ausgewählt, und der Detailbereich zeigt seine Assertion, erwartet 0.00, aber war 0. Der Editor darüber zeigt die @Testcontainers-Klasse und ihr PostgreSQLContainer-Feld.](/screenshots/docs/test-results-testcontainers.png "Eine Testcontainers-Testklasse in den Testergebnissen: Der Container startet einmal, dann füllt sich das Ergebnis jedes Tests.")

`samples/tests/testcontainers/` im Quellbaum ist ein Maven-Projekt, dessen Tests
auf diese Weise gegen PostgreSQL laufen.

## Python-Tests

Python-Tests brauchen kein Build-Werkzeug. Eine Testdatei (`test_*.py` oder `*_test.py`) bekommt
ein ▶ an jedem Test, den pytest sammeln würde: an jeder `test`-Funktion, jeder Klasse namens
`Test…` oder abgeleitet von `unittest.TestCase` und an jeder ihrer `test`-Methoden.
Die erste Zeile bekommt ein weiteres ▶, **Tests in dieser Datei ausführen**. Datei ausführen
(`file.run`) auf einer Testdatei führt ihre Tests aus statt der Datei. Das Kontextmenü
bietet **Diesen Test ausführen** oder **Tests ausführen**, und **Test an Cursorposition ausführen**
(`test.runAtCaret`) sowie **Testklasse an Cursorposition ausführen** (`test.runClassAtCaret`)
funktionieren über die Tastatur. **Tests ausführen** (`test.run`) führt jeden Test des
Projekts aus, wenn eine Python-Datei vorn ist oder wenn kein Build-Werkzeug gefunden wird und der
Projektstamm eine `pyproject.toml`, `setup.py`, `setup.cfg`, `pytest.ini`,
`tox.ini` oder `conftest.py` hat.

Die Tests laufen mit demselben Python wie Ausführen (siehe
[Python-Skripte](/docs/python#running)), mit dem Projektstamm und seinem
Ordner `src/` im `PYTHONPATH`:

- **Mit pytest**, wenn es für dieses Python installiert ist, führt Editora `python -m pytest`
  im Projektstamm aus (im Ordner der Datei, wenn es kein Projekt gibt) und liest
  dessen JUnit-XML-Bericht in die Testergebnisse ein. Fehlerstellen wie
  `tests/test_cart.py:14` sind anklickbar.
- **Ohne pytest** laufen Tests, die mit `unittest.TestCase` geschrieben sind, mit Pythons
  eigenem `python -m unittest`, aus dem Ordner der Testdatei (ein Lauf über das ganze Projekt
  aus dem Ordner `tests` des Projekts, sonst aus seinem Stamm), und die Statuszeile sagt
  das. Ihre Ergebnisse füllen die Testergebnisse, während sie ausgegeben werden.
- **Andernfalls** nennt die Statuszeile das Python und wie pytest dort zu installieren ist,
  zum Beispiel `.venv/bin/python -m pip install pytest`.

Die Ausgabe des Befehls streamt in die Konsole **Ausführen**, die mit der
Befehlszeile beginnt; Stoppen dort oder in den Testergebnissen stoppt die Tests. **Fehlgeschlagene Tests
erneut ausführen** (`test.rerunFailed`) führt nur die fehlgeschlagenen Tests aus, und
**Diesen Test erneut ausführen**, **Zum Test springen** und **Tests erneut ausführen** (`test.rerun`) funktionieren wie
bei JUnit; **Letzten wiederholen** im Fenster Ausführen wiederholt ebenfalls den Testlauf.
**Diesen Test debuggen** und Test an Cursorposition debuggen sind unter
[Debuggen](/docs/debugging) beschrieben. Ist der Test-Runner ausgeschaltet, laufen Python-Tests
trotzdem, dann nur in der Konsole Ausführen.

Schalten Sie die ganze Funktion unter **Einstellungen → Build-Werkzeuge** um
(`view.toggleTestRunner`). Im [einfachen UI-Modus](/docs/workspace) ist sie aus.

## Codeabdeckung

Editora zeigt die Abdeckung, die Ihre eigenen Werkzeuge messen: Es liest die Berichte, die sie
schreiben, und **Tests mit Abdeckung ausführen** kann sie einen schreiben lassen. Jede Datei, die ein Bericht abdeckt,
bekommt einen schmalen Streifen in der Randspalte, vor den Git-Änderungsbalken:

- **grün**: Die Tests haben die Zeile ausgeführt;
- **bernsteinfarben**: Die Zeile lief, aber einige ihrer Zweige nie;
- **rot**: Die Tests haben die Zeile nie ausgeführt.

Fahren Sie über einen Streifen, um zu sehen, was er bedeutet. Die Statusleiste zeigt den Anteil
abgedeckter Zeilen der Datei, etwa **Abdeckung 82 %**. Ihr Tooltip nennt die Zahlen, und
ein Klick darauf springt zur nächsten roten oder bernsteinfarbenen Zeile
(**Abdeckung: Zur nächsten nicht abgedeckten Zeile**, `coverage.nextUncoveredLine`,
am Ende geht es oben weiter).

Editora sucht Berichte im Ordner des Projekts und in jedem Ordner direkt
darunter (ein Maven-Modul, ein Gradle-Unterprojekt, ein Paket eines Monorepos), wo
die gängigen Werkzeuge sie standardmäßig ablegen:

| Format | Geschrieben von | Gesucht unter |
|---|---|---|
| LCOV | Jest, Vitest, c8, nyc, Karma, Dart und Flutter, `cargo llvm-cov --lcov` | `coverage/lcov.info`, `lcov.info`, `coverage/lcov/lcov.info` |
| Cobertura XML | coverage.py (`coverage xml`, `pytest --cov-report=xml`), dem Cobertura-Reporter von Jest | `coverage.xml`, `coverage/cobertura-coverage.xml`, `cobertura.xml`, `target/site/cobertura/coverage.xml` |
| JaCoCo XML | Maven und Gradle mit JaCoCo, Kover | `target/site/jacoco/jacoco.xml`, `target/site/jacoco-aggregate/jacoco.xml`, `build/reports/jacoco/test/jacocoTestReport.xml`, `build/reports/kover/report.xml` |
| Go-Cover-Profil | `go test -coverprofile=…` | `coverage.out`, `cover.out`, `coverage.txt`, `c.out` |

Mehrere Berichte werden zusammengeführt: Eine Zeile gilt als ausgeführt, wenn irgendein Bericht sagt, dass sie
lief. Die relativen Pfade eines Berichts gehören zu dem Ordner, für den er geschrieben wurde (dem
Modul oder Paket, dessen `coverage/` oder `target/` ihn enthält): Ein LCOV-Pfad ist eine Datei dieses
Ordners, und ein JaCoCo-, Cobertura- oder Go-Pfad passt nur auf Dateien unter diesem
Ordner. So behalten die `src/index.ts` zweier Pakete jeweils ihre eigene Abdeckung. Ein Go-Profil
nennt Dateien nach Importpfad, und Editora ordnet diese Pfade über das
Modul in `go.mod` Dateien zu.

Die Berichte werden erneut gesucht, wenn ein Testlauf endet, wenn das Fenster wieder
in den Vordergrund kommt, wenn Sie den Tab wechseln (höchstens alle paar Sekunden) und bei
**Abdeckung: Neu laden** (`coverage.reload`), das auch sagt, was es gefunden hat. Ein
Bericht, der sich nicht geändert hat, wird nicht erneut gelesen. In einem Projekt auf einem anderen Computer (über
SSH) wird einmal beim Öffnen gesucht, danach nur, wenn ein Testlauf endet, und
bei **Abdeckung: Neu laden**, da dort jede Suche einen Umlauf pro Ort kostet. Eine Suche
liest höchstens 256 MB an Berichten, jeden bis zu 128 MB. Die Streifen wandern mit Zeilen, die Sie
einfügen oder löschen, und bleiben beim Speichern auf diesen Zeilen. Eine Zeile, die Sie nach
dem Bericht getippt haben, hat keinen Streifen. Sobald Sie eine Datei speichern, die neuer als der Bericht ist,
verblassen ihre Streifen, bis die Tests wieder laufen.

### Tests mit Abdeckung ausführen

**Tests mit Abdeckung ausführen** (`test.runWithCoverage`, unter **Ausführen → Build**) führt die
Tests des Projekts über sein Build-Werkzeug mit Abdeckungsmessung aus, ohne dass
das Projekt geändert werden muss. Ihre Ergebnisse füllen wie gewohnt die Testergebnisse, und die Randspalte
zeigt die Abdeckung, wenn der Lauf endet, auch wenn Testergebnisse aus oder mit
einem anderen Lauf beschäftigt ist.

| Build-Werkzeug | Wie | Bericht |
|---|---|---|
| Maven | JaCoCo, voll ausgeschrieben um `test` herum (`-Dmaven.test.failure.ignore=true org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent test …:report`) | `target/site/jacoco/jacoco.xml` |
| Gradle (7 oder neuer) | JaCoCo, angewendet durch ein Init-Skript, das Editora in seinen Konfigurationsordner schreibt, für jedes Projekt mit dem Java-Plug-in | `build/reports/jacoco/test/jacocoTestReport.xml` |
| Go | `go test ./... -coverprofile=coverage.out` | `coverage.out` |
| npm | `npm run test -- --coverage`, was Jest versteht | `coverage/lcov.info` |

- **Maven mit fehlschlagenden Tests** schreibt den Bericht trotzdem: Der Lauf geht nach einem fehlschlagenden Test
  weiter zu `jacoco:report`. Testergebnisse zeigt die Fehlschläge, gelesen
  aus den Berichten von Surefire, auch wenn Maven selbst mit BUILD SUCCESS endet.
- **Vitest** schreibt LCOV nur, wenn seine Konfiguration es verlangt:
  `coverage: { reporter: ['text', 'lcov'] }`.
- **Andere Werkzeuge** schaffen es nicht ohne Änderungen am Projekt, und der Befehl sagt das.
  Für Cargo schreibt `cargo llvm-cov --lcov --output-path lcov.info` einen Bericht,
  den Editora liest.
- **Python:** Führen Sie pytest mit pytest-cov aus (`pytest --cov --cov-report=xml`).
- **Gradle auf einem entfernten Host** wird nicht angeboten, da das Init-Skript auf diesem
  Rechner liegt.
- **Abdeckung ausgeschaltet:** Der Befehl bittet Sie, sie zuerst einzuschalten.

Schalten Sie die Abdeckung unter **Einstellungen → Build-Werkzeuge → Codeabdeckung anzeigen** aus oder mit
**Abdeckung: Abdeckung ein/aus** (`coverage.toggle`). Die Abdeckung braucht ein geöffnetes
Projekt, und ein Bericht, der woanders gespeichert ist, wird nicht gefunden.
