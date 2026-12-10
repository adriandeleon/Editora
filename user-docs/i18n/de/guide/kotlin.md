---
title: Kotlin
description: "Der Kotlin-Sprachserver von JetBrains, Kotlin-Dateien und -Skripte ausführen, Kotlin-Tests und Kotlin debuggen."
source: 7e017d9531c0
---

Kotlin bekommt seine Code-Intelligenz vom Kotlin LSP von JetBrains, führt `.kt`-Dateien und `.kts`-Skripte aus der Randspalte aus und debuggt mit dem Java-Debugger.

![ShelfTest.kt im Editor mit Ausführungsmarkierungen in der Randspalte neben der Testklasse und jeder Testmethode, und das Strukturfenster, das die Tests mit ihren Namen in Backticks auflistet](/screenshots/docs/lang-kotlin.png "Eine JUnit-5-Testklasse in Kotlin: Jeder Test hat seine eigene Ausführungsmarkierung.")

## Sprachserver

Der Kotlin-Server ist das Kotlin LSP von JetBrains. Installieren Sie ihn über seine Karte unter Einstellungen → LSP,
das Banner in einer `.kt`-Datei oder mit **Installieren: Sprachserver…**; Editora nennt die
Größe des Downloads und wartet auf Ihre Antwort. Das Installationsprogramm setzt den
Befehl des Servers auf den heruntergeladenen Starter. Bleibt er leer, lautet der Befehl
`kotlin-lsp --stdio`, der Name, den das `kotlin-lsp` von Homebrew ihm gibt. Einen Befehl, den Sie
selbst setzen, behält Editora, sodass dort auch `kotlin-language-server` von fwcd weiter funktioniert.

Der Server importiert den Gradle- oder Maven-Build des Projekts, daher ist sein Stamm der
Ordner mit `settings.gradle.kts` (oder `settings.gradle`), sonst die nächstgelegene
`build.gradle.kts`, `build.gradle` oder `pom.xml`: Alle Module eines Builds mit mehreren Modulen
teilen sich einen Server. In einem Ordner, dem Sie nicht vertraut haben, wartet der Server,
bis Sie ihm vertrauen, da der Import den Build ausführt (siehe
[Server, die den Build eines Projekts laden](/docs/lsp#servers-that-load-a-projects-build)).
Sobald der Import fertig ist (einige Sekunden bei einem kleinen
Projekt, länger, wenn Gradle zum ersten Mal seine Plug-ins lädt), meldet er
Compilerfehler und -warnungen und bietet Vervollständigung, Hover, Gehe zur Definition,
Referenzen, Umbenennen, die Gliederung, Formatierung und Code-Aktionen.

Der Server ist eine Alphaversion. Er prüft die `.kt`-Dateien in den Quellordnern
des Builds; ein `.kts`-Skript, `build.gradle.kts` und eine `.kt`-Datei außerhalb eines Builds
bekommen von ihm keine Diagnosen und keinen Hover. Ein Ordner ohne Build-Datei wird gar nicht
importiert.

## Ausführen

<a id="running-kotlin-files"></a>Kotlin läuft mit dem Kotlin-Compiler `kotlinc` auf dem JDK, das in den Einstellungen
für Builds und Ausführungen gewählt ist (dem, das Maven, Gradle und Java verwenden). Editora findet
`kotlinc` über `KOTLIN_HOME`, dann Ihren `PATH`, dann SDKMAN (`sdk install kotlin`). Hat keiner davon es, meldet Ausführen, dass Kotlin nicht installiert ist, statt
etwas zu starten. Verwendet wird nur `kotlinc`: Der neuere Toolchain-Befehl von JetBrains für Kotlin
heißt ebenfalls `kotlin` und ist nicht der Compiler.

- Ein **Skript** (`.kts`, `.main.kts`) läuft mit `kotlinc -script`, von oben nach unten.
- Ein **Programm** (eine `.kt`-Datei mit einem `fun main` auf oberster Ebene) wird zuerst
  zusammen mit der Kotlin-Standardbibliothek zu einem JAR kompiliert, das Editora
  in seinem Konfigurationsordner aufbewahrt, und läuft dann mit `java -jar`. Das Kompilieren erscheint im
  Fenster Ausführen, und Stoppen beendet es. Führen Sie die Datei unverändert erneut aus, wird das
  Kompilieren übersprungen; nach einer Bearbeitung wird die Datei erneut kompiliert und das alte JAR
  gelöscht. Die Datei wird für sich allein kompiliert, daher läuft eine `.kt`-Datei, die andere
  Dateien eines Gradle-Projekts verwendet, stattdessen über das Build-Werkzeug.

Ein Gradle-Build-Skript (`build.gradle.kts`, `settings.gradle.kts`) bekommt kein ▶. Ein
Kotlin-Programm in einem [Remote-Ordner](/docs/remote) wird nicht von hier aus kompiliert;
ein Kotlin-Skript dort läuft auf seinem Host.

## Tests

In einem Maven- oder Gradle-Projekt bekommt eine Kotlin-Testdatei ein ▶ in der Randspalte an jedem
Test und an ihrer Klasse, und **Test an Cursorposition ausführen** (`test.runAtCaret`) führt den
Test aus, in dem der Cursor steht, oder die ganze Klasse, wenn der Cursor zwischen Tests steht:

- **JUnit**-Tests: eine mit `@Test` markierte Funktion (oder `@ParameterizedTest`,
  `@RepeatedTest`, `@TestFactory`, `@TestTemplate`), auch mit einem Namen in Backticks
  wie ``fun `adds a book`()``.
- **Kotest**-Specs: eine Klasse, die `StringSpec`, `FunSpec`,
  `DescribeSpec`, `ShouldSpec`, `BehaviorSpec`, `WordSpec`, `FreeSpec`,
  `FeatureSpec`, `ExpectSpec` oder `AnnotationSpec` erweitert. Eine Kotest-Spec läuft als
  Ganzes: Ihre Tests sind Zeichenketten, keine Funktionen, daher wird ein einzelner nicht für sich
  ausgeführt (die `@Test`-Funktionen einer `AnnotationSpec` schon).

Test an Cursorposition ausführen und Test an Cursorposition debuggen brauchen ein Maven- oder Gradle-Projekt, wie
die ▶-Symbole in der Randspalte. Der Test läuft über die Testaufgabe des Builds (bei Maven
`-Dtest=`, bei Gradle `--tests`), und seine Ergebnisse füllen
[Testergebnisse](/docs/test-runner). **Test an Cursorposition debuggen**
(`test.debugAtCaret`) startet die Test-JVM angehalten und hängt den Debugger
an sie an, wie bei einem [Java-Test](/docs/test-runner).

## Debuggen

Kotlin wird von einem in Editora eingebauten Debugger debuggt, daher müssen Sie außer dem
Kotlin-Compiler nichts installieren. Debuggen auf einer Kotlin-Datei führt sie aus, [wie Ausführen es
tut](#running), und kompiliert dabei ein Programm zuerst, und Debuggen auf einer Kotlin-Ausführungskonfiguration
verwendet deren Datei, Argumente, Ordner, Umgebung,
JDK und VM-Argumente.

- **Haltepunkte** funktionieren in Programmen, Skripten und Lambdas, unabhängig davon, ob die
  Datei in einem nach ihrem Paket benannten Ordner liegt.
- **Frames** werden so benannt, wie Kotlin sie benennt: `Hello.main` für eine Funktion auf oberster Ebene
  in `Hello.kt` und `Hello.main { lambda }` für ein Lambda darin.
- **Schrittweise Ausführung** geht von Zeile zu Zeile Ihres Codes und überspringt die
  Kotlin-Standardbibliothek und die Coroutinen-Mechanik.
- **Variablen** zeigen die lokalen Variablen des Frames, `this` und die Felder jedes Objekts oder
  die Elemente eines Arrays. **Hover und Überwachung** lesen eine Variable oder einen Feldpfad;
  sie rufen nie eine Methode auf.
- **Ausnahmen**: Eine Ausnahme, die Ihren Code unbehandelt verlässt, hält dort an, wo sie
  geworfen wird, standardmäßig an; **Bei abgefangenen Ausnahmen anhalten** hält auch bei
  Ausnahmen an, die Ihr Code abfängt.

Bei einem Gradle-Projekt öffnen Sie eine Kotlin-Datei und verwenden
[Über Build-Tool debuggen](/docs/java#debug-via-the-build-tool): Gradle startet die Anwendung in
einer angehaltenen JVM, und der Kotlin-Debugger von Editora hängt sich an sie an, sodass Haltepunkte in
`.kt`-Dateien greifen. **Debuggen: An laufendes Programm anhängen…** (`debug.attach`) aus einer Kotlin-Datei hängt sich auf dieselbe
Weise an jede JVM an, die auf einen Debugger wartet.

Noch nicht unterstützt: Bedingungen, Trefferzahlen und Protokollmeldungen an einem Haltepunkt (ein solcher
Haltepunkt erscheint hohl und sagt das), das Auswerten von Ausdrücken oder Methodenaufrufen,
Hot Code Replace und das Debuggen auf einem Remote-Host oder in einem Container.
