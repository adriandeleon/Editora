---
title: Build-Werkzeuge
description: "Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, die Clojure CLI, Leiningen und Babashka bekommen je ein Aufgaben-Werkzeugfenster im Stil von IntelliJ, das in eine gemeinsame Ausgabekonsole streamt."
source: 3e07b8f857c6
---

Jedes erkannte Build-Werkzeug bekommt ein eigenes **Aufgaben-Werkzeugfenster** (seine Leistenschaltfläche erscheint,
sobald die Markerdatei des Werkzeugs vorhanden ist, standardmäßig rechts angedockt): einen
durchsuchbaren Baum der Ziele, Skripte oder Targets des Werkzeugs mit einer Mini-Symbolleiste
(Ausführen / Neu laden / Stoppen / Benutzerdefiniert ausführen…).
Doppelklick oder Enter führt eine Aufgabe aus, und die Ausgabe streamt in das gemeinsame Fenster **Ausgabe**.
Es hat **einen Tab pro Werkzeug** (beim ersten Lauf angelegt und
ausgewählt, solange er läuft), sodass zwei gleichzeitig laufende Builds in getrennten Tabs bleiben,
statt sich zu vermischen. Ein durchsuchbares Aktionen-Popup gibt es auch in der
Palette (`<tool>.showActions`, z. B. *Maven: Aktionen anzeigen*). `tool.<tool>` öffnet
das Aufgabenfenster; `tool.buildOutput` öffnet die Ausgabekonsole. Das Ganze ist **standardmäßig
eingeschaltet**, und jedes Werkzeug bleibt untätig, bis seine Markerdatei gefunden wird.

Die Konsole enthält mehr als Build-Ausgabe. Neben einem Tab pro Build-Werkzeug
hat sie einen Tab **CI** für ein [fehlgeschlagenes GitHub-Actions-Log](/docs/github) sowie je einen Tab
**Git** und **GitHub** mit einem Protokoll der `git`- / `gh`-Befehle,
die Editora für Sie ausgeführt hat, jeweils mit Ausgabe, Exit-Code und Dauer.

Während ein Build läuft, dreht sich ein Ladekreisel neben seinem Status und im Titel seines Tabs,
sodass auch ein Build in einem Tab, den Sie gerade nicht ansehen, zeigt, dass er läuft; ein **Git**-Tab
dreht sich, während ein Klon streamt. In **Testergebnisse** deckt der Ladekreisel auch
den Kompilierschritt ab, bevor der erste Test meldet.

| Werkzeug | Marker | Aktionen |
| --- | --- | --- |
| Maven | `pom.xml` | Lifecycle-Phasen, Profile (drei Zustände: aus, `-P`, `-P!id`, mit der Bedingung, die jedes aktiviert), die gebundenen Ziele jedes Plug-ins und seine vollständige Zielliste, ein Schalter *Reactor* in einem Modul, ein Abschnitt *Projekte*, wenn die Build-Dateien unterhalb der Wurzel liegen, und *Benutzerdefiniert ausführen…* |
| npm (das Fenster **Paket-Skripte**) | `package.json` | Ein Eintrag pro Name in `scripts`, dazu `install` / `ci` |
| Cargo | `Cargo.toml` | Standard-Unterbefehle, die Targets `[[bin]]` / `[[example]]` und ein Schalter `--release` |
| Go | `go.mod` / `go.work` | Standard-Unterbefehle über das ganze Modul |
| Gradle | `build.gradle[.kts]` | Gängige Aufgaben, dazu *Alle Aufgaben laden…* |
| sbt | `build.sbt` | Gängige Aufgaben (`compile`, `test`, `run`, `clean`, `package`, …), dazu *Alle Aufgaben laden…*: `compile`, `test` und `run` jedes Unterprojekts |
| Mill | `build.mill` (oder ein `build.sc` von Mill 0.x) | `__.compile`, `__.test`, `clean` und `resolve _`, dazu *Alle Aufgaben laden…*: `compile` und `run` jedes Moduls sowie jedes Testmodul |
| Scala CLI | `project.scala` | `compile`, `run`, `test`, `package`, `fmt` und `clean` über den Projektordner |
| Clojure CLI | `deps.edn` | Die Aliasse, die etwas ausführen (`-M:test`, `-X:build`, `-T:build`), dazu Vorbereiten (`-P`), `deps tree`, `deps list` und der Classpath |
| Leiningen | `project.clj` | `run`, `test`, `check`, `compile`, `jar`, `uberjar`, `install`, `deps`, `clean` |
| Babashka | `bb.edn` | Jede Aufgabe in `:tasks` (`bb run <task>`), dazu `bb tasks` |

Maven, Gradle und Mill bevorzugen den eigenen Starter des Projekts, `./mvnw` / `./gradlew` /
`./mill`, und greifen sonst auf `mvn` / `gradle` / `mill` in Ihrem `PATH` zurück. sbt
führt `sbt` und Scala CLI `scala-cli` aus Ihrem `PATH` aus; sbt führt jede Aufgabe als einen
Batch-Befehl aus (`sbt compile`), was bei sbt 2 den Server von sbt im
Hintergrund startet und für die nächste Aufgabe behält. *Alle Aufgaben laden…* führt das Werkzeug einmal aus,
um den Build aufzulisten (`sbt projects`, `mill resolve __.compile`), was beim ersten Mal eine
Weile dauert. Ein `package.json`-Projekt verwendet seinen eigenen Paketmanager
(npm, pnpm, yarn oder bun); siehe
[npm und andere Paketmanager](#npm-and-other-package-managers).

Ein Build führt Code aus, den das Repository mitbringt, mit Ihren Rechten, und zwar über die
gewählte Aufgabe hinaus: ein mitgeliefertes `./mvnw`, `./gradlew` oder `./mill`, die Plug-ins des POMs
und die Dateien unter `.mvn/`, jedes Gradle-Build-Skript, sbts `build.sbt` und
`project/` und Mills `build.mill` (Scala, das der Build kompiliert und ausführt),
Leiningens `project.clj` und seine Plug-ins, `:init` und
`:depends` einer Babashka-Aufgabe, die JVM-Optionen, die ein `deps.edn`-Alias hinzufügt (etwa ein `-javaagent`),
Cargos `build.rs`-Skripte und prozedurale Makros, die Makros und Compiler-Plug-ins,
die ein Scala-CLI-Kompiliervorgang ausführt, sowie npms `pre`- und `post`-Skripte, Install-Hooks
und ein yarn, das das Repository über `yarnPath` in `.yarnrc.yml` mitbringt. Deshalb
fragt der **erste Build jeder Art** in einem Ordner, dem Sie nicht vertraut haben, einmal nach,
egal ob er den Starter des Repositorys oder Ihr eigenes `mvn`, `sbt`,
`mill`, `lein`, `cargo` oder `npm` ausführen würde. Die Abfrage **Workspace-Vertrauen** listet auf, was sie
gefunden hat: das Starterskript, die Plug-in-Koordinaten des POMs (die ersten acht, dann
„und *n* weitere“), die `.mvn/`-Dateien, die Gradle-Build-Skripte, die Build-Dateien von sbt und Mill
samt einem `mill-build/`-Meta-Build, die Optionsdateien der Starter
(`.jvmopts`, `.sbtopts`, `.mill-jvm-opts`, `.lein-classpath`), die Einstellungen von Cargo und
den Paketmanagern (`.cargo/config.toml`, `rust-toolchain.toml`,
`.npmrc`, `.yarnrc.yml`, `.pnpmfile.cjs`) sowie eine Projektdatei
`.editora/settings.json`, die den Build-Befehl ersetzt, mit dem Befehl, den sie
setzt. Das Vertrauen wird gespeichert
für den Ordner, der den Wrapper mitbringt, sonst für das geöffnete Projekt, und für die
Ordner darin; ein Modul deckt nie stillschweigend ein Skript eine Ebene höher ab. Die
Kopfzeile des Aufgabenfensters zeigt **Vertraut** oder **Noch nicht vertraut** mit einer
Schaltfläche **Widerrufen**. Dieselbe Frage steht vor *Alle Aufgaben laden…*, den Testergebnissen,
dem Build vor Ausführen und Debuggen, Ausführen und Debuggen auf einer Datei eines Leiningen-,
`deps.edn`-, `bb.edn`- oder Scala-CLI-Projekts oder eines sbt- oder Mill-Builds, einer npm-[Ausführungskonfiguration](/docs/run-debug#what-a-configuration-can-launch)
und Mavens Classpath-Rückfall. Lehnen Sie ab, wird die Ausführung abgebrochen; nichts Unauffälligeres läuft
stattdessen. Prüfen oder widerrufen Sie das Vertrauen unter
[Vertrauenswürdige Ordner](/docs/trusted-folders). Nur bei Go-Builds wird nicht
gefragt: `go build` führt nie Code eines Moduls aus, und `go run` und `go test`
führen ihn aus, weil genau das die gewählte Aufgabe ist.

Wählen Sie das JDK für Maven unter **Einstellungen → Build-Werkzeuge → Standard-JDK**.
Die Auswahl findet installierte JDKs an den üblichen Orten der Plattform sowie über SDKMAN, asdf, mise, Jabba und von JetBrains verwaltete Installationen;
**Systemstandard** verwendet weiterhin `JAVA_HOME` / `PATH`. Die Wahl liefert sowohl
`JAVA_HOME` als auch die passende `java`-Programmdatei an Maven-Aufgaben, Mavens Classpath-Auflösung,
Java-Ausführen und -Debuggen sowie Befehle vor dem Start, und dasselbe JDK
führt sbt, Mill, Scala CLI und das Ausführen und Debuggen von Scala aus, außerdem das Maven des
Assistenten [Neues Maven-Projekt](/docs/maven#new-maven-project) und den
[Maven-Server für `pom.xml`](/docs/xml#pomxml-and-the-maven-server).
Eine Java-Datei ohne Build-Werkzeug (eine lose Datei oder ein Projektordner ohne
`pom.xml` oder Gradle-Build) wird ebenfalls darauf ausgeführt und debuggt, und es ist das Standard-JDK
des [Java-Sprachservers](/docs/java#language-server): das
JDK, für das er diese Dateien baut, aus dem er JDK-Quellen zeigt und auf dem er Gradle-Importe
ausführt. Mit **Systemstandard** verwenden sie das `java` in Ihrem `PATH`. Ein geändertes
Standard-JDK erreicht einen laufenden Sprachserver sofort, ohne Neustart.
Eine gespeicherte Ausführungskonfiguration kann es für ein Projekt oder einen Start überschreiben. Mit
**Systemstandard** und ohne `JAVA_HOME` verwendet das Programm, das ein Maven-Lauf startet, das
`java` in Ihrem `PATH`, was nicht unbedingt die Version ist, mit der Maven kompiliert hat.
Der Befehl vor dem Start einer Java-Ausführungskonfiguration läuft im Projektstamm,
unabhängig vom Arbeitsverzeichnis der Konfiguration, sodass ein Schritt `mvn compile` oder
`gradle classes` die Build-Datei findet.

## JDK, Maven, Gradle, sbt und GraalVM des Projekts

Ein Projekt kann sein eigenes JDK, Maven, Gradle, sbt und GraalVM nennen, sodass jeder, der
es öffnet, mit denselben Versionen baut. Editora liest sie für jedes Werkzeug in dieser
Reihenfolge:

1. **Die Projekteinstellungen von Editora** (`toolchain` in `.editora/settings.json`),
   nur in einem [vertrauenswürdigen Ordner](/docs/trusted-folders) angewendet.
2. **Die Dateien des Projekts**, so wie [jkit](https://jkit-project.dev/) sie
   liest: `jkit.toml` (oder `.jkit.toml`), sonst `.sdkmanrc`, `.tool-versions`
   (asdf, mise) und `.java-version` zusammen. Ist jkit installiert, fragt Editora
   jkit selbst (`jkit status`), sodass Editor, Ihre Shells und CI übereinstimmen;
   ohne jkit liest Editora die `.sdkmanrc`.
3. Ihre eigene Wahl in den Einstellungen (das **Standard-JDK** oben), sonst `PATH`.

Das so gefundene JDK führt Java-Ausführen und -Debuggen, Maven- und Gradle-Builds und den
Java-Sprachserver aus; Maven, Gradle oder sbt führt die Builds dieses Projekts aus, wenn es
keinen Wrapper hat. Die Versionen werden unter dem abgeglichen, was jkit und SDKMAN installiert haben,
und jedem anderen JDK auf dem Rechner. Nennt das Projekt eine Version, die nicht
installiert ist, sagt das die Statuszeile einmal; **Java-Toolchain: Werkzeuge des Projekts
installieren** (`toolchain.installProjectTools`) installiert sie mit `jkit sync`.

**Java-Toolchain: Projekt-JDK festlegen…** (ebenso für Maven, Gradle, sbt und GraalVM) wählt eine
Installation und fragt, wo die Wahl gespeichert werden soll: `jkit.toml` (geschrieben von `jkit pin`,
überall von jkit gelesen), `.sdkmanrc` oder die Projekteinstellungen von Editora. Eine neue
`jkit.toml` übernimmt für jkit die Rolle von `.sdkmanrc`, `.tool-versions` und
`.java-version` im Ordner, deshalb werden deren Festlegungen zuerst in sie kopiert.
Die Wahl **Meine eigene (Einstellungen), nicht die des Projekts** entfernt die Wahl des Projekts aus allen dreien.

### jkit

[jkit](https://jkit-project.dev/) installiert JDKs, Maven, Gradle und
sbt und wechselt zwischen ihnen. Editora steuert es über seine `--json`-Ausgabe: Jeder jkit-Befehl steht in der
Befehlspalette unter **Java-Toolchain** und im Menü **Werkzeuge ▸ Java-Toolchain**.
Sie sind im Fenster ohne Projekt aktiv und in einem Projekt, in dem Maven, Gradle,
sbt, Mill, Scala CLI oder ein Clojure-Build gefunden wurde; in jedem anderen Projekt sind sie
ausgegraut.

| Befehl | jkit |
| --- | --- |
| JDK / GraalVM / Maven / Gradle / sbt mit jkit installieren… | `jkit search`, `jkit install` |
| Projekt mit jkit synchronisieren | `jkit sync` (zuerst ein Probelauf; Builds, die jkit nicht prüfen kann, nur wenn Sie es sagen) |
| jkit-Status anzeigen | `jkit status`: die Festlegung jedes Werkzeugs, was es wählt, und die Hinweise von jkit |
| jkit-Installationen aktualisieren | `jkit upgrade` (neuester Build jeder installierten Version) |
| jkit-Installationen anzeigen… / jkit-Standard festlegen… / jkit-Installation entfernen… | `jkit list`, `jkit use --global`, `jkit remove` |
| Ältere jkit-Builds entfernen… | `jkit prune` |
| jkit-Einstellungen… / Standard-JDK- bzw. Standard-GraalVM-Anbieter von jkit festlegen… / jkit-Wechsel bei cd umschalten | `jkit config` |
| jkit-Einrichtung (und Netzwerk) prüfen | `jkit doctor` |
| jkit zu meiner Shell hinzufügen… | `jkit hook --install` |
| jkit aktualisieren | `jkit self-update` |

**Einstellungen → Build-Werkzeuge → jkit** legt das jkit-Programm fest (leer sucht `jkit` im
`PATH`), zeigt, ob es gefunden wurde, und verlinkt auf **jkit-Einstellungen…** und
**Einrichtung prüfen**. Die eigenen Einstellungen von jkit (die Standardanbieter, der Wechsel bei `cd`)
liegen in jkits `~/.jkit/config.toml`; ein Wert, den eine Umgebungsvariable setzt,
hat dort Vorrang und wird angezeigt, lässt sich aber nicht ändern. Der Abschnitt Build-Werkzeuge von [Doctor](/docs/doctor)
hat eine jkit-Zeile mit dem ersten Problem, das `jkit doctor` findet.
Editora braucht jkit 0.4.0 oder neuer für seine Einstellungen und **jkit aktualisieren**; ein älteres
jkit sagt das.

In einem [Remote-Projekt](/docs/remote#allowing-a-host-to-run-commands) starten Builds und Testläufe von Maven,
Gradle, npm, Cargo und Go auf dem Host, über dieselbe
SSH-Verbindung, mit Ausgabe und Stoppen wie bei einem lokalen Build (die Ausgabekonsole
nimmt keine Eingabe an: Ein Build ist nicht interaktiv). Die Wrapper werden auf dem
Host gesucht, und Java ist das eigene des Hosts (oder das **JDK-Verzeichnis**, das für diesen Host unter
Einstellungen → Remote gesetzt ist), nie das lokale Standard-JDK. Dort lässt sich neben dem JDK-Verzeichnis auch ein **Maven**-Befehl
pro Host setzen, für einen Host, dessen `PATH` das
falsche `mvn` oder gar keines findet.

Ein Projekt, dessen Werkzeuge [in einem Container laufen](/docs/remote#tools-in-a-container)
oder unter Windows [in einer WSL-Distribution](/docs/remote#tools-in-wsl-windows), führt
seine Builds und Testläufe auf dieselbe Weise dort aus, mit den Wrappern, dem Java und der
Umgebung, die sich darin finden. Der dort ausgeführte Wrapper ist das POSIX-`./mvnw` bzw.
`./gradlew`, auch wenn Editora selbst unter Windows läuft.

Die Erkennung parst die Markerdatei direkt, ohne Shell-Aufruf und ohne neue
Abhängigkeit, und ist deshalb sofort da und offline. Schalten Sie jedes Werkzeug unter **Einstellungen → Build-Werkzeuge**
ein oder aus.

Die Karte jedes Werkzeugs dort hat ein Feld **Befehl überschreiben** mit **Durchsuchen…** und eine
Zeile **Erkannt** für das Programm, das ein Lauf verwendet, wenn das Projekt keinen Wrapper hat:
den überschriebenen Befehl, sonst den eigenen Befehl des Werkzeugs. Zum Beispiel *mvn: gefunden
(/usr/bin/mvn)* oder *gradle: nicht gefunden*. Ein falsch geschriebener überschriebener Befehl wird trotzdem gespeichert;
die Zeile zeigt, dass er nicht gefunden wird. Darunter sagt **Projekt**, ob das
Projekt der aktiven Datei das Werkzeug verwendet und, bei Maven und Gradle, welches Programm ein
Build davon wirklich ausführt: *./mvnw (vertraut)*, *./mvnw (noch nicht vertraut)*, *mvn
im PATH* oder den überschriebenen Befehl. Der Abschnitt Build-Werkzeuge von [Doctor](/docs/doctor)
sagt dasselbe. Die Befehlszeile ist ausgegraut, solange das Werkzeug ausgeschaltet ist.

Dieselbe Seite hat **Vor Ausführen und Debuggen bauen** (an): In einem Maven- oder Gradle-Projekt
kompilieren Ausführen, **Debuggen: Hauptklasse debuggen…** und Debuggen auf einer Ausführungskonfiguration zuerst
mit dem Build-Werkzeug (`compile` oder `compileJava`, bzw. die Testvariante für
eine Klasse unter `src/test`), wie unter
[Die Hauptklasse eines Projekts ausführen](/docs/run-debug#running-a-projects-main-class) beschrieben.
Eine Ausführungskonfiguration mit eigenem Schritt vor dem Start führt stattdessen diesen Schritt aus.
Schalten Sie es aus, startet Ausführen, was immer `target/classes` enthält, während Debuggen
mit dem Java-Sprachserver baut.

Debuggen auf einer Datei (**Debuggen: Starten / Fortsetzen** in einer Java-Datei oder das Debug-▶
in der Randspalte) baut immer mit dem Java-Sprachserver und hält bei
Kompilierfehlern an. In einem
Gradle-Projekt schreibt der Sprachserver seine Klassen nach `bin/` im
Projektordner; nehmen Sie `bin/` also in Ihre `.gitignore` auf. Die Gradle-Daemons, die er für
seine Importe startet, beenden sich nach 10 Minuten Leerlauf.

## Clojure

Eine `deps.edn` bekommt ein Aufgabenfenster **Clojure CLI**. Ein Alias mit `:main-opts` wird
als `-M:<alias>` aufgeführt, einer mit `:exec-fn` als `-X:<alias>` und einer mit nur
`:ns-default` als Tool `-T:<alias>`; ein Alias, der nur Abhängigkeiten oder
Pfade hinzufügt, führt allein nichts aus und wird nicht aufgeführt. Danach folgen die eigenen Befehle der CLI:
die Abhängigkeiten herunterladen (`clojure -P`), den Abhängigkeitsbaum und die Liste ausgeben
und den Classpath ausgeben.

Eine `project.clj` bekommt ein Fenster **Leiningen** mit den gängigen `lein`-Aufgaben. Eine
`project.clj` ist Clojure-Code, deshalb werden ihre Aliasse und die Aufgaben ihrer Plug-ins nicht
gelesen; führen Sie sie mit *Benutzerdefiniert ausführen…* aus.

Eine `bb.edn` bekommt ein Fenster **Babashka** mit einem Eintrag pro Aufgabe in ihren `:tasks`,
in der Reihenfolge der Datei, ausgeführt als `bb run <task>`. Private Aufgaben (ein Name, der mit `-` beginnt)
werden weggelassen, so wie `bb tasks` sie weglässt.

Die drei Werkzeuge führen `clojure`, `lein` und `bb` aus Ihrem `PATH` aus oder den überschriebenen
Befehl in ihren Karten in den Einstellungen. Ihre Testaufgaben streamen in die Ausgabekonsole;
das Fenster Testergebnisse liest die Ausgabe von Clojure-Test-Runnern nicht. Das Ausführen und
Debuggen einer einzelnen Clojure-Datei ist unter
[Clojure-Dateien](/docs/clojure#running) beschrieben.

## npm und andere Paketmanager

Die Skripte der `package.json` stehen im Werkzeugfenster **Paket-Skripte**
(`tool.npm`). Jede Zeile zeigt den Namen eines Skripts; fahren Sie darüber, um den Befehl zu sehen, den es
ausführt. Führen Sie eines per Doppelklick oder Enter aus. Skripte laufen als
`<manager> run <name>`, wobei der Manager der ist, den das Projekt verwendet:

1. das Feld `packageManager` der `package.json` (zum Beispiel `"pnpm@9.12.0"`);
2. sonst die Lockdatei: `pnpm-lock.yaml` → pnpm, `yarn.lock` → yarn, eine
   `bun`-Lockdatei → bun;
3. sonst npm.

In einem **Workspace** (einem Monorepo) hat ein Mitgliedspaket keine eigene Lockdatei, daher
sucht Editora aufwärts nach der Workspace-Wurzel, die das Feld `packageManager`,
die Lockdatei oder eine `pnpm-workspace.yaml` hat, und hält am Projektstamm an. Ein Mitglied
eines pnpm-Workspaces führt also pnpm aus, nicht npm, und bekommt nie
`npm install` angeboten. `install` aus einem Mitglied läuft im Ordner des Mitglieds; pnpm, yarn
und npm ab Version 7 finden die Workspace-Wurzel selbst. Ausführungskonfigurationen vom
Typ npm verwenden denselben Manager.

Seine Befehle sind **Paket-Skripte: Aktionen anzeigen** (`npm.showActions`),
**Paket-Skripte: Benutzerdefinierte Aufgabe ausführen…** (`npm.runCustom`), **Paket-Skripte:
Stoppen** (`npm.stop`), **Paket-Skripte: Letzte Ausführung wiederholen** (`npm.rerunLast`) und
**Paket-Skripte: package.json aktualisieren** (`npm.refresh`). **Ansicht: Paket-Skripte
umschalten** (`view.toggleNpmSupport`) schaltet das Fenster, sein Aktionen-Popup
und seinen Ausgabe-Tab ein oder aus.

Die Karte **Node.js** unter **Einstellungen → Build-Werkzeuge**, direkt
über der npm-Karte, hat das Feld **Node.js**: das Node.js für Ausführen, npm-Skripte,
Debuggen, die Sprachserver und HTTP-Skripte. Bleibt es leer, verwendet Editora `node`
in Ihrem `PATH`. Eine `.nvmrc` oder `.node-version` des Projekts hat Vorrang vor dem Feld,
wenn nvm diese Version hat (siehe
[Welches Node.js läuft](/docs/javascript-typescript#running)). Die Karte lässt sich bearbeiten,
während das JavaScript-Debuggen ausgeschaltet ist.

Die npm-Karte auf derselben Seite nennt den Manager,
den das aktive Projekt verwendet, und warum, zum Beispiel *pnpm (pnpm-lock.yaml)*. Ihr
**Befehl überschreiben** gilt nur, wenn er genau diesen Manager nennt oder ein
eigenes Wrapper-Skript ist; ein überschriebener Befehl `npm` lässt ein pnpm- oder yarn-Projekt
nicht npm ausführen.

Das Fenster zeigt immer die eigene `package.json` des Projekts: Wenn Sie eine Datei in
`node_modules` öffnen, wechselt es nicht zu den Skripten dieser Abhängigkeit.

![package.json neben dem Werkzeugfenster Paket-Skripte: Build-Wurzel npm, ein Filterfeld, der Abschnitt Skripte mit start, build, test und lint und ein Abschnitt Allgemein mit install und ci](/screenshots/docs/package-scripts.png "Paket-Skripte listet die Skripte der package.json des Projekts auf, dazu install und ci; ein Doppelklick führt eines aus.")

**Wenn etwas fehlt,** sagt die Ausgabekonsole, wie es sich beheben lässt, statt
einen Fehler aus Java zu zeigen:

- ein fehlendes npm: Node.js installieren (npm gehört dazu);
- ein fehlendes pnpm oder yarn: welche Datei es verlangt hat und dass Sie
  `corepack enable` ausführen (corepack gehört zu Node.js) oder es installieren sollen;
- ein fehlendes bun: es von bun.sh installieren;
- ein Skript, das fehlschlägt, während das Paket kein `node_modules` hat: zuerst
  `<manager> install` ausführen;
- eine `package.json`, die sich nicht lesen lässt: wo der Fehler steckt.

Läufe streamen in den Tab **Paket-Skripte** des Fensters Ausgabe, der
die Farben zeigt, die das Skript ausgibt, sowie das Node.js, unter dem es läuft, etwa
**Node.js 24.18.1**. Der Tab und die Konsole Ausführen einer npm-Skript-Konfiguration
beginnen mit der Befehlszeile, die ausgeführt wird, und die Statusleiste nennt
den Manager, der gelaufen ist, zum Beispiel *pnpm wurde erfolgreich abgeschlossen*.

Skripte verwenden dasselbe Node.js wie [Ausführen](/docs/javascript-typescript#running): Der Ordner dieses
Node.js steht als Erstes im `PATH` des Skripts, und das npm daneben läuft.
Das `node`, das die eigenen Befehle eines Skripts aufrufen, ist also ebenfalls dasselbe Node.js. Stoppen
sendet zuerst Ctrl+C (SIGINT), sodass das Skript und seine Kindprozesse aufräumen
können.

## Mehr zu Builds

- [Maven](/docs/maven): das Maven-Werkzeugfenster: was der Baum liest, Profile, Module, jedes Plug-in-Ziel, das Build-Menü und die Ausgabekonsole, neue Maven-Projekte und das Aktualisieren von Versionen.
- [Test-Runner](/docs/test-runner): Tests aus der Randspalte oder dem Fenster Testergebnisse ausführen und debuggen, mit Live-Ergebnissen, dem erneuten Ausführen von Fehlschlägen und Frameworks für Java, Python, JavaScript, Go, Rust und mehr.
