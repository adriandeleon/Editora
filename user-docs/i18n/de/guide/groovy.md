---
title: Groovy
description: "Der Groovy-Sprachserver, Groovy-Skripte ausführen, Groovy- und Spock-Tests und Groovy debuggen."
source: 82061bb00516
---

Groovy bekommt seine Code-Intelligenz von `gls`, führt Skripte und Klassen aus der Randspalte aus und debuggt mit dem Java-Debugger.

![shelf.groovy im Editor mit einer Ausführungsmarkierung in Zeile 1, die Liste der Artikel und das Strukturfenster, das die Methoden checkout und parseQuantity mit ihren Rückgabetypen auflistet](/screenshots/docs/lang-groovy.png "Ein Groovy-Skript und seine Gliederung im Strukturfenster.")

## Sprachserver

Der Groovy-Server ist `gls` aus dem Projekt gvy. Installieren Sie ihn über seine Karte unter Einstellungen → LSP, das Banner
in einer `.groovy`-Datei oder mit **Installieren: Sprachserver…**. Bis er installiert ist,
hat er keinen Befehl. Das Installationsprogramm setzt seinen Befehl auf `java -jar` mit dem
heruntergeladenen JAR, und Editora führt das mit dem JDK aus, das für Maven, Gradle und
Ausführen gewählt ist, nicht mit dem ersten `java` in Ihrem `PATH`.

Er meldet Fehler des Groovy-Compilers und bietet Vervollständigung, Hover, Gehe zur
Definition, Referenzen, Umbenennen, die Gliederung und Formatierung. Die Stilregeln von CodeNarc
sind aus: Sie bemängeln fast jede Zeile gewöhnlichen Groovy-Codes.

Beim Start löst der Server die Abhängigkeiten eines Gradle- oder Maven-Builds auf,
was den Build ausführt. In einem Ordner, dem Sie nicht vertraut haben, lässt ein Build dort ihn
warten, bis Sie dem Ordner vertrauen (siehe
[Server, die den Build eines Projekts laden](/docs/lsp#servers-that-load-a-projects-build));
ein einzelnes Skript oder ein `Jenkinsfile` ohne Build daneben startet wie gewohnt.

Ein `Jenkinsfile` im Stamm eines Projekts lässt [Doctor](/docs/doctor)
den Groovy-Server erwarten, wie es eine geöffnete `.groovy`-Datei tut. Ein `build.gradle` allein
tut das nicht, denn die meisten Gradle-Projekte mit einem Groovy-Build-Skript sind
Java-Projekte.

## Ausführen

<a id="running-groovy-scripts"></a>Eine Groovy-Datei läuft mit `groovy` auf dem JDK, das in den Einstellungen für Builds und
Ausführungen gewählt ist (dem, das Maven, Gradle und Java verwenden), und das Editora als
`JAVA_HOME` übergibt. Editora findet `groovy` über `GROOVY_HOME`, dann Ihren `PATH`,
dann SDKMAN. Hat keiner davon es, meldet Ausführen, dass Groovy nicht installiert ist, statt
etwas zu starten. Ein Gradle-Build-Skript (`build.gradle`) und ein
`Jenkinsfile` sind ebenfalls Groovy, bekommen aber kein ▶: Niemand führt diese als
Programm aus.

## Tests

In einem Maven- oder Gradle-Projekt bekommt eine Groovy-Testdatei ein ▶ in der Randspalte an jedem
Test und an ihrer Klasse, und **Test an Cursorposition ausführen** (`test.runAtCaret`) führt den
Test aus, in dem der Cursor steht, oder die ganze Klasse, wenn der Cursor zwischen Tests steht:

- **JUnit**-Tests: eine mit `@Test` markierte `void`- oder `def`-Methode (oder
  `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate`).
- **Spock**-Spezifikationen: eine Klasse, die `Specification` erweitert. Jede Feature-Methode,
  etwa `def "adds a book"()`, ist ein Test, ohne Annotation.

Test an Cursorposition ausführen und Test an Cursorposition debuggen brauchen ein Maven- oder Gradle-Projekt, wie
die ▶-Symbole in der Randspalte. Der Test läuft über die Testaufgabe des Builds (bei Maven
`-Dtest=`, bei Gradle `--tests`), und seine Ergebnisse füllen
[Testergebnisse](/docs/test-runner). **Test an Cursorposition debuggen**
(`test.debugAtCaret`) startet die Test-JVM angehalten und hängt den Debugger
an sie an, wie bei einem [Java-Test](/docs/test-runner).

## Debuggen

Groovy wird von einem in Editora eingebauten Debugger debuggt, daher müssen Sie nichts
installieren. Debuggen auf einer Groovy-Datei führt sie aus, [wie Ausführen es tut](#running), und
Debuggen auf einer Ausführungskonfiguration für ein Groovy-Skript verwendet deren Skript,
Argumente, Ordner, Umgebung, JDK und VM-Argumente.

- **Haltepunkte** funktionieren in Skripten, Klassen und Closures.
- **Schrittweise Ausführung** geht von Zeile zu Zeile Ihres Codes und überspringt die eigene
  Laufzeitumgebung von Groovy, die zwischen fast je zwei Aufrufen eines Skripts sitzt.
- **Variablen** zeigen die lokalen Variablen des Frames, `this` und die Felder jedes Objekts oder
  die Elemente eines Arrays. Der Frame einer Closure ist nach der Methode benannt, in der sie
  steht, etwa `Report.run { closure }`.
- **Hover und Überwachung** lesen eine Variable oder einen Feldpfad wie `order.total`.
  Sie rufen nie eine Methode auf, daher kann das Hinsehen das Programm nicht verändern.
- **Ausnahmen**: Eine Ausnahme, die Ihren Code unbehandelt verlässt, hält dort an, wo sie
  geworfen wurde. Das ist für Groovy standardmäßig an; **Bei abgefangenen Ausnahmen anhalten** hält auch
  bei Ausnahmen an, die Ihr eigener Code abfängt. Ausnahmen, die Groovy innerhalb seiner
  Laufzeitumgebung wirft und abfängt, halten nie an.

Noch nicht unterstützt: Bedingungen, Trefferzahlen und Protokollmeldungen an einem Haltepunkt (ein solcher
Haltepunkt erscheint hohl und sagt das), das Auswerten von Ausdrücken oder Methodenaufrufen,
Hot Code Replace und das Debuggen auf einem Remote-Host oder in einem Container.
