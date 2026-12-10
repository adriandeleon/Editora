---
title: Scala
description: "Metals, Scala-Programme und -Skripte ausführen und Scala debuggen."
source: 07d72af1515b
---

Scala bekommt seine Code-Intelligenz von Metals, führt Programme und `.sc`-Skripte aus der Randspalte aus und debuggt über Metals.

![Shelf.test.scala im Editor, eine munit-Suite, deren Tests den Kassiervorgang des Regals prüfen, und das Strukturfenster, das die ShelfSuite und die Aufrufe von Shelf, Pricing und Restock in ihren Tests auflistet](/screenshots/docs/lang-scala.png "Eine munit-Suite in Scala und ihre Gliederung im Strukturfenster.")

## Sprachserver

Der Scala-Server ist [Metals](https://scalameta.org/metals/) 1.6.9. Installieren Sie ihn
über seine Karte unter Einstellungen → LSP, das Banner in einer `.scala`-Datei oder mit **Installieren:
Sprachserver…**. Bis er installiert ist, hat er keinen Befehl: Das Installationsprogramm
setzt ihn auf `java` mit den JVM-Optionen von Metals und den geladenen JARs, und Editora
führt das mit dem JDK aus, das für Maven, Gradle und Ausführen gewählt ist, nicht mit dem ersten `java`
in Ihrem `PATH`.

Metals arbeitet mit dem Build, den es im Stamm des Arbeitsbereichs findet: einem sbt-Build
(`build.sbt`), einem Mill-Build (`build.mill` oder ein `build.sc` von Mill 0.x), einem Scala-CLI-Projekt
(`project.scala`), einem bereits über BSP exportierten Build (`.bsp/`) oder einem
Gradle- oder Maven-Build. Sieht es einen zum ersten Mal, fragt es, ob es **den Build
importieren** soll; die Frage erscheint als Dialog, und der Editor bleibt benutzbar, solange
er offen ist. Jede Frage eines Servers mit Schaltflächen bekommt denselben Dialog. Ein Import führt das Build-Werkzeug aus und kompiliert das Projekt, was beim ersten Mal
eine Minute oder länger dauert. Metals zeigt seinen Fortschritt in der Statusleiste.
In einem Ordner, dem Sie nicht vertraut haben, wartet Metals, bis Sie ihm vertrauen (siehe
[Server, die den Build eines Projekts laden](/docs/lsp#servers-that-load-a-projects-build)).

Es meldet Compilerfehler und bietet Vervollständigung, Hover, Gehe zur Definition,
Referenzen, Umbenennen, die Gliederung und Formatierung (mit einer `.scalafmt.conf`). Wenn
Metals selbst nach einem Wert oder einer Auswahl fragt, öffnet sich ein Textfeld oder eine Auswahlliste.

Eine `build.sbt`, `build.mill`, `build.sc` oder `project.scala` im Stamm eines Projekts
lässt [Doctor](/docs/doctor) Metals erwarten.

## Ausführen

<a id="running-scala-files"></a>Wie eine Scala-Datei läuft, hängt von dem Build ab, zu dem sie gehört:

- Eine Datei eines **sbt**-Builds (mit einer `build.sbt` darüber) führt ihre Hauptklasse
  über sbt aus, in der sbt-Konsole des [Fensters Ausgabe](/docs/build-tools):
  `sbt "runMain demo.hello"` mit Ihren Argumenten, vom Stamm des Builds aus (dem
  höchsten Ordner mit einer `build.sbt`).
- Eine Datei eines **Mill**-Builds läuft auf dieselbe Weise über Mill:
  `./mill app.runMain demo.hello`, wobei `app` das Modul ist, dessen `src`-Ordner
  die Datei enthält. Der eigene `./mill`-Starter des Projekts wird verwendet, wenn es einen hat.
- Eine Datei eines **Gradle**- oder **Maven**-Builds wird aus dem Werkzeugfenster dieses Builds
  ausgeführt; Ausführen sagt das, statt die Datei für sich allein auszuführen.
- Jede andere Datei und ein `.sc`-Skript laufen mit **Scala CLI**:
  `scala-cli run Main.scala -- args`. In einem Scala-CLI-Projekt (einem Ordner mit
  `project.scala`) läuft der ganze Ordner, mit der Hauptklasse der Datei. Scala
  CLI liest die `//> using`-Direktiven für Abhängigkeiten und die Scala-Version.

sbt und Mill kompilieren und führen den eigenen Scala-Code des Builds aus (`build.sbt` und
`project/`, `build.mill` oder `build.sc`), und Scala CLI führt bei einem Projektordner
die Makros und Compiler-Plug-ins jeder Quelle dort aus. Daher fragt der erste Lauf in
einem Ordner, dem Sie nicht vertraut haben, ob Sie
[dem Ordner vertrauen](/docs/trusted-folders), wie die
[Build-Werkzeuge](/docs/build-tools) es tun, und Debuggen ebenso; Ablehnen führt nichts aus.
Eine Datei, die Scala CLI für sich allein ausführt, läuft ohne Nachfrage.

Scala CLI läuft auf dem JDK, das in den Einstellungen für Builds und Ausführungen gewählt ist und das Editora
als `JAVA_HOME` übergibt. Editora findet es als `scala-cli` in Ihrem `PATH`, dann
`scala` (der Befehl `scala` ist seit Scala 3.5 Scala CLI), dann SDKMANs
`scalacli` und `scala`. Gibt es keines, meldet Ausführen, dass Scala CLI nicht installiert ist,
statt etwas zu starten. Der erste Lauf einer Scala-Version lädt deren
Compiler herunter und dauert daher länger.

## Tests

Scala-Tests laufen mit der eigenen Testaufgabe des Builds aus seinem
[Aufgabenfenster](/docs/build-tools): `test` in sbt, `__.test` in Mill, `test` in
Scala CLI. Ihre Ausgabe bleibt in der Ausgabe-Konsole, da das Fenster
[Testergebnisse](/docs/test-runner) sie noch nicht liest, und eine
Scala-Testdatei hat kein ▶ pro Test.

## Debuggen

Eine Datei eines sbt-, Mill-, Gradle- oder Maven-Builds wird von
[Metals](#language-server) debuggt, das den Build importiert hat: Debuggen bittet Metals,
das Build-Ziel der Datei zu kompilieren und seinen Debug-Adapter zu starten, der das
Programm mit dem Klassenpfad des Builds ausführt. Metals muss installiert sein, für die
Datei laufen und mit dem Import des Builds fertig sein; andernfalls sagt Debuggen das. Die erste Sitzung
wartet auf das Kompilieren.

Ein `.sc`-Skript, eine Datei außerhalb jedes Builds und ein Scala-CLI-Projekt werden
von einem in Editora eingebauten Debugger debuggt, daher müssen Sie nichts installieren: Das Programm
läuft mit Scala CLI, wie Ausführen es ausführt, wobei der Agent des Debuggers als
`--java-opt` übergeben wird. Haltepunkte greifen nach Dateiname, da das Paket einer Scala-Datei
nicht zu ihrem Ordner passen muss. Die schrittweise Ausführung überspringt die Standardbibliothek
(`scala.runtime`, die Collections, `Predef`). Der Frame eines Lambdas lautet
`Main { lambda }`, der einer Definition auf oberster Ebene `Main.greet` und die Methoden
eines Objekts `Util.twice`. Lokale Variablen, `this` und Felder werden angezeigt, ohne
Code im Programm auszuführen. Bedingte Haltepunkte und Logpoints werden
dort noch nicht unterstützt.
