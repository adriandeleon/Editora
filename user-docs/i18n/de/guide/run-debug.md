---
title: Programme ausführen
description: "Dateien aus der Randspalte ausführen, die Hauptklasse eines Projekts ausführen und Ausführungskonfigurationen speichern, lokal, auf einem entfernten Host oder in einem Container."
source: 831d3358d5ac
---

Diese Seite behandelt das Ausführen von Programmen und das Speichern von Ausführungskonfigurationen. Haltepunkte,
schrittweise Ausführung und das Debug-Fenster stehen unter [Debuggen](/docs/debugging), und was
nur eine Sprache betrifft, steht auf deren Seite unter **Sprachen** in der Seitenleiste.

## Dateien ausführen

Sie können einzeldateibasierte Java-Programme, Python-, Node.js-, Deno- und Shell-Skripte,
Groovy-, Kotlin-, Clojure-, Scala-, PHP-, Ruby-, Elixir-, PowerShell- und Dart-Dateien
sowie C-, C++-, Go- und Rust-Programme ausführen, auch wenn die
[Sprachdienste](/docs/lsp) aus sind. In der Randspalte einer ausführbaren Datei
erscheint ein grünes ▶:

- eine **kompakte Java-Quelldatei** (JEP 512, eine `.java` mit einem `void main` auf oberster Ebene)
  oder eine Java-Datei ohne Endung mit einem Shebang `java --source 25+`,
- ein **einzeldateibasiertes Java-Programm**: eine `.java` außerhalb eines Maven- oder Gradle-Projekts,
  deren erste Klasse ein `static void main(String[] args)` hat. Das ▶ sitzt auf diesem
  `main`, und Datei ausführen führt die Datei mit dem Quelltext-Launcher aus
  (`java Hello.java`), der sie zuerst im Speicher kompiliert. Ein `public` main läuft
  ab JDK 11; eines, das nicht `public` ist, braucht JDK 25. Der Launcher führt
  die erste Klasse der Datei aus, daher bekommt ein `main` in einer späteren Klasse kein ▶. In einem
  Maven- oder Gradle-Projekt läuft das `main` einer Klasse stattdessen über den Build, über
  sein eigenes ▶ (siehe [Die Hauptklasse eines Projekts ausführen](#running-a-projects-main-class)),
- ein **Python**-Skript (das ▶ sitzt auf der Bedingung `if __name__ == "__main__"`,
  in beliebiger Reihenfolge geschrieben, mit beiden Anführungszeichenarten oder in Klammern; siehe
  [Python-Skripte](/docs/python#running)),
- eine **JavaScript- oder TypeScript**-Datei (`.js`, `.mjs`, `.cjs`, `.ts`, `.mts`,
  `.cts`) oder ein Skript, dessen Shebang `node` nennt (siehe
  [Node.js-Skripte](/docs/javascript-typescript#running)). In einem
  **Deno**-Projekt (der nächste Ordner über der Datei mit einer `deno.json` oder
  `deno.jsonc`) läuft die Datei mit `deno run --allow-all` aus diesem Ordner
  und eine Testdatei mit `deno test`,
- ein **Shell**-Skript: `.sh`, `.bash`, `.zsh`, `.ksh` und die anderen Shell-Typen
  oder eine Datei, deren Shebang eine Shell nennt (siehe
  [Shell-Skripte](/docs/shell#running)). Startdateien, die eine Shell einliest,
  statt sie auszuführen, etwa `.bashrc`, `.profile`, `.zshrc`, `.bash_logout`,
  `.xinitrc` und `.envrc`, bekommen kein ▶.
- ein **Groovy**-Skript oder eine Groovy-Klasse (`.groovy`): Das ▶ sitzt auf ihrem
  `static void main`, wenn es eines gibt, sonst auf der ersten Zeile. Siehe
  [Groovy-Skripte](/docs/groovy#running).
- ein **Kotlin**-Skript (`.kts`, `.main.kts`) mit dem ▶ auf seiner ersten Zeile oder eine
  `.kt`-Datei mit einem `fun main` auf oberster Ebene, mit dem ▶ auf dieser Zeile. Siehe
  [Kotlin-Dateien](/docs/kotlin#running).
- eine **Clojure**-Datei (`.clj`, `.cljc`, `.bb` oder ein Skript mit einem Shebang `clojure` oder
  `bb`): Das ▶ sitzt auf ihrem `(defn -main`, wenn es eines gibt, sonst auf der
  ersten Zeile. EDN-Dateien (`deps.edn` und Ähnliche), `project.clj` und
  ClojureScript (`.cljs`) bekommen kein ▶. Siehe [Clojure-Dateien](/docs/clojure#running).
- ein **Scala**-Programm: Das ▶ sitzt auf einem `@main def`, einem `object … extends App`
  oder dem `def main(args: Array[String])` eines Objekts sowie auf der ersten Zeile eines
  `.sc`-Skripts. Eine Build-Definition (`build.sbt`, `build.mill`, `build.sc`) bekommt
  keines. Siehe [Scala-Dateien](/docs/scala#running).
- ein **PHP**-Skript mit eigenem Code, die `index.php` einer Web-App, Laravels
  `artisan` (das ▶ auf der ersten Zeile) oder eine PHPUnit-Testdatei (das ▶ auf ihrer
  Klasse). Eine Datei, die nur Klassen enthält, bekommt keines. Siehe [PHP-Dateien](/docs/php#running).
- ein **Ruby**-Skript, eine RSpec- oder Minitest-Datei oder der Einstiegspunkt einer Rails- oder Rack-App,
  etwa `config.ru`. Eine Datei, die nur Klassen, Module und Methoden enthält, bekommt keines.
  Siehe [Ruby-Dateien](/docs/ruby#running).
- eine **Elixir**-Testdatei (`…_test.exs`, das ▶ auf ihrem `defmodule`) oder ein Elixir-Skript
  (`.exs`, das ▶ auf der ersten Zeile): `mix test` oder `mix run` in einem Mix-Projekt,
  `elixir file` außerhalb davon. Ein Modul (`.ex`) bekommt kein ▶. Siehe
  [Elixir](/docs/elixir#running).
- ein **PowerShell**-Skript (`.ps1`), das ▶ auf der ersten Zeile, ausgeführt mit `pwsh`.
  Ein Modul (`.psm1`) oder eine Datendatei (`.psd1`) bekommt keines. Siehe
  [PowerShell](/docs/powershell#running).
- ein **C-, C++-, Go- oder Rust**-Programm: eine einzelne C- oder C++-Datei oder eine Datei eines CMake- oder
  Make-Projekts mit einem `main`; eine Go-Datei mit `package main` (oder eine Go-Testdatei);
  eine Rust-Datei eines Cargo-Pakets mit einem `main`. Datei ausführen baut es so, wie
  [Datei debuggen](/docs/debugging#start-debugging) es tut (`cc -g -O0` für eine einzelne C-Datei, sonst der
  eigene Build des Projekts), und führt das Programm in der Konsole Ausführen aus, mit
  seiner Ausgabe und seinem Exit-Code.
- eine **Dart**-Datei mit einem `main` auf oberster Ebene, ausgeführt mit `dart run` oder
  in einer Flutter-App mit `flutter run`. Siehe [Dart](/docs/dart#running).

Klicken Sie auf das ▶, verwenden Sie *Datei ausführen* im Kontextmenü oder drücken Sie die Taste von **Datei ausführen**
(`file.run`: `C-c r` in Emacs, Ctrl+Shift+B in VS Code). Die Ausgabe
streamt in das Werkzeugfenster **Ausführen** (`M-9`), das **stdin** annimmt, sodass
konsolenartige Programme funktionieren. Doppelklicken Sie auf eine **Stacktrace-Zeile**, um zur
Datei und Zeile zu springen: JVM-Frames aus Java-, Kotlin-, Groovy-, Scala- und Clojure-Code
(und Clojures eigenes `at my-app.core/f (core.clj:4)`), Python- und Node-Frames sowie
Shell-Fehler wie `deploy.sh: line 12: …`. Ein Node-Frame oder ein `tsc`-Fehler öffnet sich
auch an seiner Spalte, ebenso für den `file://`-Pfad eines ES-Moduls und einen Pfad mit Leerzeichen.
Bei Python umfasst das Traceback-Frames jeder Datei (auch eines Skripts ohne Endung
`.py`), Fundstellen wie `app.py:12:` in Warnungen und in der Ausgabe von pytest, mypy oder Ruff
sowie die Zeilen `> app.py(12)` von pdb; Frames `<stdin>` und `<frozen …>` haben
keine Datei zum Öffnen.

Die erste Zeile der Konsole, gedämpft dargestellt, ist der Befehl, der ein Skript oder
einen Testlauf gestartet hat: welcher Interpreter lief, mit welchen Optionen, auf welcher Datei.

![hello.py mit einem grünen Ausführen-Pfeil in der Randspalte auf seiner __main__-Bedingung und darunter das Werkzeugfenster Ausführen mit dem Laufzeit-Chip Python 3.13, Prozess mit Exit-Code 0 beendet, der gedämpften Befehlszeile und der Ausgabe des Skripts](/screenshots/docs/run-file.png "Ein Python-Skript nach einem Lauf: das ▶ in der Randspalte, der Laufzeit-Chip und die Befehlszeile über der Ausgabe.")

Die Konsole liest die Terminal-Codes, die Programme ausgeben: Farben werden in den
Farben des Designs dargestellt, ein Wagenrücklauf (`\r`) überschreibt die aktuelle Zeile, sodass ein
Fortschrittsbalken auf einer Zeile bleibt, und `clear` leert die Konsole. Andere Cursor-Codes
werden verworfen. Stoppen beendet das Programm und alles, was es gestartet hat, und die
Konsole zeigt dann **Gestoppt**. Unter macOS und Linux bekommt ein Python- oder Node.js-Programm
(und npm, pnpm, yarn oder bun), das auf diesem Computer gestartet wurde, zuerst Ctrl-C
(SIGINT), damit es aufräumen kann (die `finally`-Blöcke und `atexit`-Handler eines Python-Programms
laufen), und wird erst beendet, wenn es einen Moment später noch läuft.

Die Konsole behält die neueste Ausgabe. Wenn ein Programm schneller ausgibt, als die
Konsole anzeigen kann, werden einige Zeilen übersprungen (das Programm wird nie gebremst),
aber die letzte Bildschirmseite ist immer vollständig, und die Konsole sagt, dass Ausgabe
übersprungen wurde. Erreicht die Konsole ihre Größengrenze, verwirft sie die älteste
Ausgabe und sagt das oben. **Eingabe beenden** in der Kopfzeile der Konsole oder
`Ctrl+D` im leeren Eingabefeld schließt die Eingabe des Programms, sodass eine Schleife, die
Zeilen bis zum Ende der Eingabe liest, fertig werden kann (*Ausführen: Programmeingabe beenden*,
`run.endInput`).

Während ein Programm läuft, dreht sich neben dem Status des Fensters Ausführen ein kleiner **Ladekreisel**,
vom Start (einschließlich des Befehls vor dem Start einer Konfiguration) bis das
Programm endet, gestoppt wird oder nicht starten kann, sodass ein Skript, das wenig ausgibt,
nicht hängend wirkt. Die Schaltfläche Ausführen auf der Werkzeugfensterleiste zeigt denselben
Ladekreisel als Badge auf ihrem Symbol, was einen laufenden Prozess anzeigt, auch wenn das Fenster Ausführen geschlossen ist oder
an seiner Stelle ein anderes Fenster offen ist.

### Unter welcher Laufzeitumgebung ein Programm läuft

Neben dem Status nennt das Fenster Ausführen die Laufzeitumgebung, unter der das Programm läuft:
**Java 25.0.4 (Temurin)**, **Python 3.13.5**, **Node.js 24.18.1**,
**Groovy 5.1.3 (Java 25.0.4)**, **Kotlin 2.4.21 (Java 25.0.4)**, **Clojure CLI 1.12.6.1673**,
**Leiningen 2.13.0**, **Babashka 1.13.226**, **Scala CLI 1.18.0 (Scala 3.9.0)**, **Bash 5.2.37** oder **GNU Make 4.4.1**. Eine Java-Laufzeitumgebung zeigt auch ihre
Distribution (Temurin, Corretto, Zulu, GraalVM CE und andere), wenn das JDK
eine nennt. Fahren Sie über den Namen, um den eigenen Versionstext der Laufzeitumgebung und bei Java
den Ordner des JDKs zu sehen.

Der Name stammt von genau dem Programm, das der Lauf startet, abgefragt im Ordner des Laufs
und mit dessen Umgebung. Das JDK einer Ausführungskonfiguration, das `python`
einer virtuellen Umgebung, eine von pyenv gewählte Version und die eigene Laufzeitumgebung eines entfernten Hosts oder
Containers sind deshalb das, was angezeigt wird, und nicht das, was zuerst in Ihrem
PATH steht. Er erscheint einen Moment nach dem Start (das Programm wartet nicht darauf),
bleibt nach dem Ende des Programms stehen und wird durch den nächsten Lauf ersetzt. Ein einfaches
`sh`-Skript und ein kompiliertes Programm zeigen keine Laufzeitumgebung, ebenso wenig der
Befehl vor dem Start einer Konfiguration.

Ein angeklickter **Java**-Frame in der Konsole Ausführen, Test oder Build wird vom
Sprachserver aufgelöst, sodass ein Frame in einer Abhängigkeit oder im JDK seinen Quelltext öffnet,
statt „nicht gefunden“ zu melden. Frames in Ihrem eigenen Code öffnen sich wie gewohnt, und
der Abgleich über Dateinamen übernimmt alles, was der Server nicht zuordnen kann, sowie jeden
Nicht-Java-Trace.

Übergeben Sie **Programmargumente** pro Datei mit `file.runWithArgs` (über Läufe hinweg gemerkt
und vom Debugger wiederverwendet), und wiederholen Sie den letzten Lauf mit `run.rerun`.
Wiederholen speichert zuerst die Datei, die es ausführt, auch wenn ein anderer Tab vorn ist. *Ausführen: In der
Ausgabe suchen* (`run.findInOutput`) öffnet eine Suchleiste über der Konsole Ausführen, in der jeder
Treffer hervorgehoben ist.

Log-Ausgabe wird Teil für Teil eingefärbt, wie ein Terminal sie zeigen würde: der
Zeitstempel, die Ebene, die Prozess-ID, der Thread, der Logger, die Ausnahmen, die eine
Meldung nennt, und die Frames eines Stacktraces mit ihren Fundstellen `File.java:12`.
Die Layouts von Spring Boot, Logback, Log4j, java.util.logging und Pythons `logging`
werden so gelesen, wie sie sind; eine Zeile, die das Programm selbst eingefärbt hat, behält ihre eigenen Farben.
Die Schaltfläche **Filtern** (der Trichter) oder *Ausführen: Ausgabe filtern*
(`run.filterOutput`) öffnet die Filterleiste des [Server-Log-Viewers](/docs/log-viewer) über
der Konsole: eine Mindestebene, ein Muster für die anzuzeigenden Zeilen und eines für die auszublendenden. Eine
ERROR-Zeile behält ihren Stacktrace, und Ausgabe, die ankommt, während ein Filter gesetzt ist,
wird beim Eintreffen gefiltert. Schließen Sie die Leiste, um wieder alles zu sehen.
Argumente werden so aufgeteilt, wie eine Shell sie aufteilt: Setzen Sie ein Argument, das
Leerzeichen enthält, in Anführungszeichen (`"two words"` oder `'two words'`), und stellen Sie einem
Leerzeichen, Anführungszeichen oder Backslash einen Backslash voran, um es zu behalten (`O\'Brien`). In doppelten Anführungszeichen sind `\"`
und `\\` Escapes; ein Backslash vor jedem anderen Zeichen bleibt stehen, sodass ein
Windows-Pfad wie `C:\tools\x.exe` so erhalten bleibt, wie er getippt wurde. Ein nicht geschlossenes Anführungszeichen
stoppt den Lauf mit einer Meldung, statt den Rest der Zeile zu einem
Argument zusammenzufassen. `$NAME` in einem Argument wird so übergeben, wie es geschrieben ist.
Eine kompakte Java-Quelldatei braucht JDK 25 oder neuer; ein einzeldateibasiertes Programm braucht
das oben genannte JDK. Editora prüft vor dem Ausführen genau den Launcher, den es gewählt hat,
und ein Shebang ohne Dateiendung kann ein neueres Quelltext-Release verlangen.

Das JDK, das Java ausführt, ist das eigene des Projekts, wenn es eines nennt, sonst
**Einstellungen → Build-Werkzeuge → Standard-JDK**, sonst das `java` in Ihrem `PATH`. Ein
Projekt nennt es in `.sdkmanrc`; in `jkit.toml`, `.tool-versions` oder
`.java-version`, wenn [jkit](/docs/build-tools#jkit) installiert ist; oder in
`.editora/settings.json` in einem vertrauenswürdigen Ordner (siehe
[JDK des Projekts](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm)).
Dieses JDK verwenden Ausführen, Debuggen, Mavens Classpath-Auflösung, Maven-Aufgaben und
Schritte vor dem Start, in einem Maven-Projekt ebenso wie für eine Java-Datei oder einen Ordner ohne
Maven oder Gradle, und der Java-Sprachserver baut dafür. Installierte
JDKs werden an den üblichen Orten der Plattform und über gängige Versionsmanager
gefunden. Das Feld **JDK** einer Ausführungskonfiguration kann diese Wahl übernehmen oder
sie für eine Konfiguration überschreiben. Ein geändertes
Standard-JDK erreicht einen laufenden Sprachserver sofort, ohne Neustart.

### Mit Ablaufverfolgung ausführen

**Ausführen: Mit Ablaufverfolgung ausführen** (`run.trace`, auch im Menü Ausführen und im
Kontextmenü des Editors auf einem Shell-Skript) führt das aktive Shell-Skript mit `-x` aus
und behält dabei den Interpreter des Shebangs. Unter bash wird jeder Befehl vor
seiner Ausführung mit Datei und Zeile ausgegeben:

```
+/home/me/deploy.sh:12: tar czf site.tgz public
```

Doppelklicken Sie auf eine Trace-Zeile, um diese Zeile zu öffnen. Trace-Zeilen werden gedämpft dargestellt, nicht
als Fehler. Ein Skript, das von `sh` oder `dash` ausgeführt wird, wird ebenfalls verfolgt, aber seine Trace-Zeilen
tragen weder Datei noch Zeile, weil diese Shells sie nicht ausgeben können. zsh-Skripte und
Skripte in anderen Sprachen lassen sich nicht verfolgen.

Um eine [Ausführungskonfiguration](#run-configurations) zu verfolgen, tragen Sie `-x` in ihre
**Interpreter-Optionen** ein; die Trace-Zeilen verlinken auf dieselbe Weise auf ihren Quelltext.

### Auf einem entfernten Host ausführen

Eine Datei in einem [Remote-Ordner](/docs/remote) läuft auf ihrem Host, wenn dieser Host
[Befehle ausführen darf](/docs/remote#allowing-a-host-to-run-commands); andernfalls
sagt Ausführen das beim Start. Remote ist in der Beta. Das umfasst Ausführen auf einer Datei, die Hauptklasse
eines Java-Projekts (das ▶ in der Randspalte, *Hauptklasse ausführen* oder eine gespeicherte Konfiguration, mit dem Classpath,
den `jdtls` oder Maven auf dem Host liefert) sowie Skript-, Make- und npm-Konfigurationen
eines Remote-Projekts. Ein Shell-Skript läuft unter dem Interpreter, den
sein Shebang nennt, gefunden auf dem Host, und Mit Ablaufverfolgung ausführen funktioniert dort ebenfalls; die
oben beschriebenen `read -p`-Abfragen erscheinen nur bei einem lokalen Lauf. Ausgabe, Eingabe und
Stoppen funktionieren wie bei einem lokalen Lauf, über dieselbe SSH-Verbindung, und ein Makefile im Stamm eines Remote-Projekts
zeigt die Symbolleiste der Ausführungskonfigurationen wie lokal. Das
Arbeitsverzeichnis einer Konfiguration ist ein Ordner auf dem Host.

Verwendet wird das eigene `java` des Hosts oder das **JDK-Verzeichnis**, das für diesen Host unter
Einstellungen → Remote gesetzt ist. Ihr lokales Standard-JDK und die JDK-Überschreibung einer Konfiguration
sind Pfade auf diesem Rechner und werden deshalb nicht an den Host geschickt.

Ein Python-Skript oder eine Python-Konfiguration läuft unter dem **Interpreter** der Konfiguration,
dem für das Projekt gewählten Interpreter oder dem venv des Projekts
auf dem Host (einem Ordner `.venv`, `venv`, `env` oder `.env` dort). Gibt es keinen davon,
verwendet es das **Python für Ausführen und Tests** des Hosts aus Einstellungen → Remote → Dieser Host
(siehe [Remote-Dateien (SFTP)](/docs/remote#what-runs-on-the-host)), dann den **Python-Interpreter**
unter **Einstellungen → LSP → Python**, wenn dieser ein einfacher Befehlsname
und kein Pfad auf diesem Rechner ist, dann das `python3` des Hosts. `PYTHONPATH` bekommt
den Projektstamm und seinen Ordner `src/`; der eigene `PYTHONPATH` des Hosts wird nicht
beibehalten, weil Editora ihn nicht kennt. Stoppen beendet ein entferntes Programm sofort,
ohne das Ctrl-C, das ein lokales Python-Programm zuerst bekommt.

Ein Node.js-Skript läuft dort aus seinem Paketordner, dem nächsten Ordner über
ihm auf dem Host mit einer `package.json`, so wie lokal. Das gilt auch in einem
Container und in WSL. Eine `.nvmrc` oder `.node-version` auf dem Host wählt ihr
Node.js aus dem nvm des Hosts (siehe [Node.js-Skripte](/docs/javascript-typescript#running)).

Auch ein Projekt auf diesem Rechner kann auf einem Host laufen: Setzen Sie **Ausführen
auf** einer Konfiguration auf eine [Bereitstellung](/docs/deployments), und Editora kopiert vor jedem Lauf, was sich im
Projekt geändert hat, in einen Ordner auf dem Host und führt das Programm dann dort aus.

### In einem Container oder in WSL ausführen

Ein Projekt, dessen Werkzeuge [in einem Container laufen](/docs/remote#tools-in-a-container)
oder unter Windows [in einer WSL-Distribution](/docs/remote#tools-in-wsl-windows), führt
seine Programme dort aus: Ausführen auf einer Datei, eine Hauptklasse und jede Art von
Ausführungskonfiguration, mit dem `java`, den Interpretern und der Umgebung, die der Container oder die
Distribution hat. Ausgabe, Eingabe und Stoppen funktionieren wie bei einem lokalen Lauf, und Stoppen beendet,
was das Programm darin gestartet hat. Die Dateien werden unter den Namen übergeben, die sie
darin haben, und ein absolutes Arbeitsverzeichnis einer Konfiguration wird als
Ordner dort gelesen. Container und WSL gehören zu [Remote](/docs/remote), das in der
Beta ist.

Ein Python-Skript wählt seinen Interpreter wie auf einem entfernten Host: den
**Interpreter** der Konfiguration, die Wahl des Projekts oder das venv des Projekts (eines, das
im Container oder in der Distribution angelegt wurde, benannt mit seinem Pfad dort), sonst das `python3`,
das sich darin findet. Stoppen beendet es sofort, wie auf einem entfernten Host.

## Die Hauptklasse eines Projekts ausführen

Über einzelne Dateien hinaus wählen **Ausführen: Hauptklasse ausführen…** (`run.mainClass`) und
**Debuggen: Hauptklasse debuggen…** (`debug.mainClass`) eine beliebige Hauptklasse im
**Maven- oder Gradle-Projekt** der aktiven Datei und führen sie in der Konsole Ausführen aus bzw. debuggen
sie mit Haltepunkten. Ein grünes ▶ erscheint außerdem in der Randspalte neben jedem
`public static void main`, und das Kontextmenü des Editors bietet
*'….main()' ausführen* und *'….main()' debuggen* (**Debuggen: Hauptklasse an
Cursorposition debuggen**, `debug.mainClassAtCaret`).

**Ausführen: Kontext am Cursor ausführen** (`run.context`; Ctrl+Shift+F10 oder ⌃⇧R unter
macOS in den IntelliJ-Belegungen) führt aus, worin der Cursor steht: den Test am
Cursor (die ganze Testklasse, wenn der Cursor über ihrer Deklaration steht), sonst das
`main` der Klasse, wie es ihr ▶ tut, sonst die Datei. Eine Java-Klasse ohne beides sagt das.

Darunter gibt es zwei Wege, die automatisch gewählt werden:

- Ist der **Java-Sprachserver** eingerichtet, fragt Editora ihn nach den Hauptklassen
  und dem aufgelösten Classpath des Projekts. Das ist der schnelle, projektweite Weg, und
  nur er kann debuggen. In einem Ordner, dem Sie nicht vertraut haben, läuft der
  Server ohne den Build und kennt daher nur die Klassen des JDKs und die
  Quellen des Projekts (siehe
  [Server, die den Build eines Projekts laden](/docs/lsp#servers-that-load-a-projects-build)).
- Ohne ihn greift das einfache **Ausführen** auf das **Build-Werkzeug** zurück: Maven löst den
  Classpath auf (`compile dependency:build-classpath`) und führt das `main` der Datei aus,
  und Gradle überlässt es seiner Aufgabe `run` oder in einem Spring-Boot-Projekt `bootRun`.
  In einem Maven-Build mit mehreren Modulen findet der Rückfall den Reactor des Moduls
  über die `<modules>` der POMs (ein Aggregator eine Ebene tiefer oder ein
  Ordner `modules/` ohne eigenes POM zählt; die Suche verlässt nie
  das geöffnete Projekt) und läuft, wenn die Wurzel das Modul aufführt, von der Wurzel aus
  mit `-pl <module> -am`, sodass ein Untermodul, das von einem nicht installierten Geschwistermodul abhängt,
  trotzdem läuft. Ein Modul, das der Reactor nicht enthält, baut allein, und ein Build, der
  mit „Could not find the selected project in the reactor“ fehlschlägt, wird für
  das Modul allein wiederholt; die Konsole Ausführen sagt, welcher Modus lief. Die angehakten
  Profile und Optionen des Maven-Fensters werden angehängt (sein Schalter *Reactor* nicht:
  Das entscheidet der Rückfall selbst). Das Maven, das er ausführt, ist dasselbe, das das
  Maven-Fenster ausführt (`./mvnw`, sobald vertraut, der überschriebene Befehl, sonst `mvn` in
  Ihrem `PATH`), in der Konsole Ausführen: Seine Ausgabe streamt dorthin, Stoppen beendet es, und
  ein zweites Ausführen wird abgelehnt, solange es läuft. Schlägt es fehl, zitiert der Status
  die erste `[ERROR]`-Zeile von Maven. Der Classpath des Programms enthält nur die Scopes compile und
  runtime; eine Klasse unter `src/test` bekommt den Test-Classpath. Das
  Programm läuft auf dem `java` des Standard-JDKs; ist keines gewählt, auf
  `$JAVA_HOME/bin/java`, mit dem Maven kompiliert hat, und nur ohne
  `JAVA_HOME` auf dem `java` Ihres `PATH`.

Der Rückfall kompiliert als Teil der Classpath-Auflösung, und in einem Maven- oder
Gradle-Projekt auf diesem Computer **baut** auch der Weg über den Sprachserver **zuerst**:
Mavens `compile` (`test-compile` für eine Klasse unter `src/test`) oder Gradles
`compileJava` (`compileTestJava`) läuft vor dem Start in der Konsole Ausführen bzw. Debuggen,
über den Wrapper des Projekts, sobald vertraut, den überschriebenen Befehl oder
das Werkzeug in Ihrem `PATH`. Das Maven-Kompilieren baut von der Reactor-Wurzel aus mit
`-pl <module> -am`, wenn die Wurzel das Modul aufführt, sonst das Modul allein, und
übernimmt die angehakten Profile und Optionen des Maven-Fensters, wie es der Rückfall tut.
Ein fehlgeschlagener Build bricht den Start ab, sodass ein frischer Klon nicht
mit `ClassNotFoundException` stehen bleibt und eine bearbeitete Datei nie die
vorherige Binärdatei ausführt. Um diesen Build zu überspringen, schalten Sie **Vor Ausführen und Debuggen bauen**
unter **Einstellungen → Build-Werkzeuge** aus (standardmäßig ist es an); eine Ausführungskonfiguration mit eigenem
[Schritt vor dem Start](#a-step-before-the-launch) behält diesen Schritt und wird nicht
doppelt gebaut. Ein Start, der ohne den Build lief, gibt einen Hinweis zum Bauen aus, wenn
die JVM die Hauptklasse nicht findet.

## Tests ausführen

Eine Testdatei hat ein ▶ neben jedem Test, den sie enthält, in den Sprachen, deren Tests
Editora ausführt. **Test an Cursorposition ausführen** (`test.runAtCaret`) führt den Test aus, in dem der Cursor
steht, **Test an Cursorposition debuggen** (`test.debugAtCaret`) debuggt ihn, und
**Tests ausführen** (`test.run`) führt die Testaufgabe des Build-Werkzeugs aus. Die Ergebnisse füllen
das Fenster [Testergebnisse](/docs/test-runner), mit einer Zeile pro Test,
um ihn erneut auszuführen, zu debuggen oder zu öffnen. Die Seite jeder Sprache unter **Sprachen** sagt, welche
Test-Frameworks sie ausführt.

## Ausführungskonfigurationen

Eine Ausführungskonfiguration speichert, wie etwas gestartet wird: einen Namen, was
gestartet wird, **Programmargumente**, **VM-Argumente**, **Umgebungsvariablen**, eine
optionale **JDK-Überschreibung** und ein Arbeitsverzeichnis.

Ausführungskonfigurationen gehören zu einem [Projekt](/docs/workspace#projects): Jedes
Projektfenster führt seine eigene Liste. Das Fenster ohne Projekt hat keine; dort
läuft ein Skript oder eine kompakte Java-Datei über ihr ▶ in der Randspalte oder **Datei: Ausführen**
(`file.run`), wie unter [Dateien ausführen](#running-files) beschrieben.

**Umgebung** nimmt Paare `KEY=value`, in Anführungszeichen gesetzt und mit Escapes versehen wie
[Programmargumente](#running-files). `$NAME` und `${NAME}` in einem Wert werden
zu dieser Variablen ersetzt: zu einer, die früher im selben Feld gesetzt wurde, sonst aus der Umgebung,
die das Programm ohnehin bekäme, sodass `PATH=/opt/tools/bin:$PATH` dem echten
`PATH` einen Ordner hinzufügt. Einfache Anführungszeichen lassen `$` unverändert. In einem Remote-Projekt wird eine
Variable, die nicht früher im Feld gesetzt wird, so an den Host übergeben, wie sie geschrieben ist.

Ein Eintrag `@path` ohne `=` lädt eine **`.env`-Datei**, wie es `envFile` von VS Code
tut: `@.env` oder `"@config/dev env/.env"` in Anführungszeichen, wenn der Pfad Leerzeichen enthält.
Ein relativer Pfad ist relativ zum Arbeitsverzeichnis der Konfiguration. Die Datei
enthält ein `NAME=value` pro Zeile, gelesen so, wie dotenv-Werkzeuge sie lesen:

- Leerzeilen und Zeilen, die mit `#` beginnen, werden übersprungen, und ein `export` vor
  dem Namen wird entfernt;
- ein Wert in einfachen Anführungszeichen wird so übernommen, wie er geschrieben ist;
- ein Wert in doppelten Anführungszeichen ersetzt `$NAME` und `${NAME}` und liest `\n`, `\t`,
  `\"` und `\\` als Escapes;
- ein Wert ohne Anführungszeichen endet an einem Kommentar ` #`, wird beschnitten und ersetzt `$NAME` und
  `${NAME}`.

Ein Name wird zu einer Variablen ersetzt, die früher in der Datei oder im Feld gesetzt wurde, sonst aus der
Umgebung, die das Programm ohnehin bekäme. Die Variablen der Datei werden dort gesetzt, wo
der Eintrag steht, sodass ein späteres `NAME=value` eine davon überschreibt und sie
als `$NAME` verwenden kann: `@.env DEBUG=1` behält die Werte der Datei, schaltet aber `DEBUG` ein. Wenn
die Datei nicht gelesen werden kann, halten Ausführen und Debuggen vor dem Start an, und die Statusleiste
nennt die Konfiguration und die Datei, etwa *Konfiguration "API":
Die Umgebungsdatei /home/me/api/.env kann nicht gelesen werden*.

Ein relatives **Arbeitsverzeichnis** ist relativ zum Projektstamm, und ein leeres
bedeutet den Projektstamm, außer bei einem Python-Skript: Das läuft im
eigenen Ordner des Skripts, wie es sein ▶ in der Randspalte tut. Ein relativer Skriptpfad ist ebenfalls relativ
zum Projektstamm, unabhängig vom Arbeitsverzeichnis.
Ausführen nennt ein Arbeitsverzeichnis oder Skript, das nicht existiert, und öffnet die
Konfiguration an dem Feld, das zu korrigieren ist.

**Ausführen auf** wählt, wo die Konfiguration läuft: **Diesem Rechner** oder eine der
[Bereitstellungen](/docs/deployments) des Projekts, ein Ordner auf einem SSH-Host, in den das
Projekt vor dem Lauf kopiert wird. **Bereitstellungen…** daneben öffnet die Liste.

### Was eine Konfiguration starten kann

Wählen Sie im Fenster **Ausführungskonfigurationen** des Projekts einen **Typ**:

| Typ | Startet |
| --- | --- |
| Java-Hauptklasse | ein `main` im Projekt, über den Sprachserver oder das Build-Werkzeug |
| Spring-Boot-App | das `main` einer Spring-Boot-Anwendung, so wie eine Java-Hauptklasse läuft, mit ihren aktiven Profilen und eingeschalteten Live-Daten (siehe [Spring Boot](/docs/spring-boot#running-a-spring-boot-app)) |
| Python-Skript | eine `.py`-Datei mit dem Python des Projekts (siehe [Python-Skripte](/docs/python#running)) |
| Python-Modul | ein Modul über seinen Namen, wie es `python -m app.main` tut, aus dem Projektstamm |
| Shell-Skript | ein Skript mit dem Interpreter, den sein Shebang nennt (oder `bash`), sofern **Interpreter** nicht gesetzt ist |
| Node.js-Skript | eine `.js`- oder `.ts`-Datei unter Node.js |
| Groovy-Skript | eine `.groovy`-Datei mit `groovy`, auf dem JDK der Konfiguration; ihre VM-Argumente gehen in `JAVA_OPTS` |
| Kotlin-Datei | ein `.kts`-Skript mit `kotlinc -script` oder ein `.kt`-Programm, kompiliert und ausgeführt mit `java -jar`, auf dem JDK der Konfiguration |
| Clojure-Skript | eine Clojure-Datei mit dem Werkzeug, das [Datei ausführen wählt](/docs/clojure#running), auf dem JDK der Konfiguration; ihre VM-Argumente gehen an die JVM des Programms (`-J`-Argumente für die Clojure CLI, `JVM_OPTS` für Leiningen) |
| Scala (Scala CLI) | eine `.scala`- oder `.sc`-Datei mit Scala CLI, auf dem JDK der Konfiguration; ihre VM-Argumente werden als `--java-opt` übergeben |
| C-Programm / C++-Programm | eine C- oder C++-Datei, gebaut so, wie Debuggen sie baut: ihr CMake- oder Make-Projekt oder die Datei allein mit `cc` oder `c++` |
| Go-Programm | das Paket einer Go-Datei (oder die Datei allein außerhalb eines Moduls); eine Testdatei führt alle ihre Tests aus |
| Rust-Programm (Cargo) | das Cargo-Paket einer Rust-Datei; eine Testdatei führt alle ihre Tests aus |
| Dart-Programm (dart oder flutter) | eine Dart-Datei mit `dart run` oder in einer Flutter-App mit `flutter run`, so wie [Datei ausführen](/docs/dart#running) sie ausführt |
| Make-Ziel | ein Ziel in einem Makefile |
| npm-Skript | ein benanntes `package.json`-Skript, ausgeführt mit dem Paketmanager des Projekts |

Eine C-, C++-, Go-, Rust- oder Dart-Konfiguration nennt eine Quelldatei und baut sie so,
wie Debuggen es tut; dann startet Ausführen das Programm in der Konsole Ausführen (oder einem Terminal-Tab),
und Debuggen startet es unter CodeLLDB (GDB, wenn das der Debugger für C und C++ ist),
Delve oder dem Debugger des Dart-SDKs. Beide verwenden die Argumente, Umgebungsvariablen, das Arbeitsverzeichnis
und den Schritt vor dem Start der Konfiguration; ein leeres Arbeitsverzeichnis ist der Ordner, den Debuggen
für die Datei verwendet. Diese Konfigurationen bauen und laufen nur auf diesem Computer,
nicht auf einem entfernten Host, in einem Container oder auf einer Bereitstellung, und Ausführen auf einer Go-Datei
eines anderen Pakets als `main` sagt, dass die Datei kein ausführbares Programm hat.

Das Formular **zeigt nur die Felder, die der gewählte Typ verwendet**. Eine Java-Hauptklasse
hat kein Feld Skript / Ziel; eine Python-, Node.js-, Shell-, Make- oder npm-Konfiguration
hat weder Hauptklasse, Modul, VM-Argumente noch JDK, und eine Groovy-,
Clojure- oder Scala-Konfiguration behält davon nur VM-Argumente und JDK. Ein ausgeblendetes Feld
behält seinen Wert, sodass beim Wechseln des Typs und zurück nichts verloren geht. Eine Python-,
Node.js-, Shell-, Groovy-, Clojure- oder Scala-Datei lässt sich mit **Durchsuchen…**
neben Skript / Ziel wählen;
ein Skript innerhalb des Projekts wird relativ zum Projektstamm gespeichert. Eine Clojure-Konfiguration
ohne Arbeitsverzeichnis läuft im Ordner ihres Projekts. Bei einer
npm-Konfiguration listet **Durchsuchen…** stattdessen die Skripte der `package.json` auf.

Eine Konfiguration vom Typ Java-Hauptklasse hat **Durchsuchen…** neben **Hauptklasse**: Wählen Sie eine
`.java`-Datei, und ihr voll qualifizierter Klassenname wird eingetragen, sodass
`src/main/java/test/App.java` test.App ergibt. Der Name stammt von einer `main`-Methode,
die die Datei deklariert, sonst aus Paket und Namen der Datei. Eine
Konfiguration, die noch „Neue Konfiguration“ heißt oder nach der Klasse benannt ist, die sie
zuvor gestartet hat, wird nach der neuen Klasse umbenannt; ein Name, den Sie getippt haben, bleibt.

Eine Konfiguration vom Typ **Node.js-Skript** hat **Skript**, **Node.js-Optionen** (etwa
`--max-old-space-size=4096`), **Node.js**, Programmargumente und
Umgebung. Bleibt **Node.js** leer, wird es so gewählt, wie Ausführen es wählt (siehe
[Node.js-Skripte](/docs/javascript-typescript#running)), und ein leeres Arbeitsverzeichnis ist der
Paketordner, der nächste mit einer `package.json`. Ein **Node.js**-Pfad, der
nicht existiert, stoppt den Lauf mit einer Meldung, die ihn nennt, und die
Konfiguration öffnet sich, damit Sie ihn korrigieren können. **Vor dem Start** kann zuerst
einen Befehl ausführen, etwa `npm run build`.

Eine Konfiguration vom Typ **npm-Skript** führt `<manager> run <name>` aus, mit ihren Argumenten
nach `--`. Der Manager ist der, den das Projekt verwendet (npm, pnpm, yarn oder bun), wie
im Fenster [Paket-Skripte](/docs/build-tools#npm-and-other-package-managers),
sodass ein Mitglied eines pnpm-Workspaces ebenfalls pnpm ausführt. Der npm-Befehl, der unter
Einstellungen → Build-Werkzeuge gesetzt ist, gilt nur, wenn er genau diesen Manager nennt oder ein
Wrapper-Skript ist. Ein Paket-Skript führt auch seine `pre`- und `post`-Skripte aus, daher
bitten Ausführen und Debuggen bei einer npm-Konfiguration Sie zuerst,
[dem Ordner zu vertrauen](/docs/trusted-folders), wie es das Fenster Paket-Skripte
tut; lehnen Sie ab, läuft nichts.

Eine Shell-Konfiguration hat außerdem **Interpreter** und **Interpreter-Optionen**.
Bleiben sie leer, entscheidet der Shebang des Skripts (siehe [Shell-Skripte](/docs/shell#running));
sind sie gesetzt, ersetzen sie ihn, zum Beispiel `/opt/homebrew/bin/bash` mit `-eu`. Optionen
allein behalten den Interpreter des Shebangs und ersetzen dessen Optionen.

Eine Konfiguration vom Typ Python-Skript oder Python-Modul hat sie ebenfalls. **Interpreter** nennt das
Python für diese Konfiguration (ein Pfad relativ zum Projektstamm, etwa
`.venv-311/bin/python`, funktioniert); bleibt er leer, führt das Python des Projekts sie aus, gewählt
wie unter [Python-Skripte](/docs/python#running) beschrieben. **Interpreter-Optionen** stehen
zwischen dem Interpreter und dem Skript, zum Beispiel `-X dev -W error`. Eine Konfiguration vom Typ Python-Modul
nimmt den Modulnamen in Skript / Ziel, den Teil nach
`python -m` (zum Beispiel app.main).

Skript- und Make-Konfigurationen brauchen **keinen Sprachserver**.
Jeder Typ außer Shell-Skript und Make-Ziel lässt sich debuggen: Java, Python-Skript
und -Modul, Node.js-Skript, npm-Skript, Groovy, Kotlin, Clojure, Scala,
C, C++, Go, Rust und Dart. Eine Node.js-
oder npm-Konfiguration wird so debuggt, wie Ausführen sie startet, mit demselben Node.js,
Paketmanager, Ordner und derselben Umgebung (siehe
[JavaScript und TypeScript debuggen](/docs/javascript-typescript#debugging)).
Das Debuggen einer Node.js- oder npm-Konfiguration eines Remote-Projekts wird noch
nicht unterstützt. Debuggen auf jedem anderen Typ sagt das. Bei einer Shell-Konfiguration sagt es, dass Sie
ihr Bash-Skript öffnen und [es dort debuggen](/docs/shell#debugging) oder
[Mit Ablaufverfolgung ausführen](#run-with-trace) verwenden sollen.

### Die Auswahl in der Symbolleiste

Die Symbolleiste trägt eine Auswahlliste für Konfigurationen mit **Ausführen**, **Debuggen** und **Stoppen**
daneben; Ihre Wahl wird über Neustarts hinweg gemerkt. Die Auswahlliste endet mit
**Konfigurationen bearbeiten…**, das das eigene Fenster Ausführungskonfigurationen öffnet,
mit der Konfiguration, die Sie ausgewählt hatten, bereits markiert. Dasselbe Fenster ist
als **Ausführen: Ausführungskonfigurationen bearbeiten…** (`run.editConfigs`) verfügbar.

Ist keine Konfiguration ausgewählt, nennt die Auswahlliste stattdessen den letzten Lauf, etwa
*HelloApp (letzte Ausführung)* nach einem ▶ in der Randspalte, und ihre Schaltfläche **Ausführen** startet
ihn erneut, wie es **Ausführen: Letzten wiederholen** (`run.rerun`) tut. Speichern Sie ihn mit **Ausführen: Ausführungskonfiguration
speichern…**, um ihn zu behalten.

Das Starten einer Datei oder Konfiguration öffnet immer das Werkzeugfenster **Ausführen** und gibt ihm den Fokus.
Ist dieser Prozess bereits aktiv, holt Ausführen seine vorhandene Konsole zurück,
statt die nützliche Ausgabe hinter einer Belegt-Meldung zu verstecken.

Die Gruppe erscheint nur in einem Projektfenster, in dem Sie etwas starten könnten: eine
Build-Datei von Maven, Gradle, npm, Cargo oder Go *innerhalb* des Projekts oder ein Makefile
in seinem Stamm. Alles, was Sie bereits gespeichert haben, hält die Gruppe
trotzdem sichtbar, denn eine Konfiguration braucht nur eine `main`-Methode, und ein einfacher Java-Ordner
kann eine enthalten. Die Befehle der Palette funktionieren so oder so in jedem Projekt. Das
Fenster ohne Projekt zeigt die Gruppe nie, und seine Befehle für Ausführungskonfigurationen sagen,
dass Sie ein Projekt öffnen sollen.

Jede Konfiguration **wird außerdem zu einem echten Befehl**, erscheint also in der Palette
unter ihrem Namen und kann unter Einstellungen → Tastenbelegungen ein eigenes Tastenkürzel bekommen, genauso
wie gespeicherte [Makros](/docs/macros) und
[externe Werkzeuge](/docs/external-tools).

### Ein Schritt vor dem Start

Eine Konfiguration kann einen Befehl nennen, der zuerst läuft, etwa einen Build oder einen
Codegenerierungsschritt. Ein
**Exit-Code ungleich null bricht den Start ab**, sodass nie versehentlich eine veraltete Binärdatei läuft.
Der Schritt läuft im Arbeitsverzeichnis der Konfiguration; bei einem Python-Skript
mit leerem Arbeitsverzeichnis läuft er im Projektstamm. Der Schritt einer Java-Konfiguration
läuft immer in ihrem Projektstamm, unabhängig vom Arbeitsverzeichnis, weil er
meist ein Build ist.

Der Schritt kann statt eines Programms ein Build-Werkzeug nennen: `maven:compile` oder
`gradle:compileJava` führt dieses Ziel bzw. diese Aufgabe über das eigene Maven oder
Gradle des Projekts aus (seinen Wrapper, sobald vertraut, den überschriebenen Befehl, sonst das Werkzeug in Ihrem
`PATH`), aufgelöst zur Laufzeit, sodass die gespeicherte Konfiguration keinen
Befehl festschreibt, der veraltet, wenn Ihr Maven umzieht. Ein Projekt, das mit
[Neues Maven-Projekt](/docs/maven#new-maven-project) generiert wurde, speichert `maven:compile`
und lässt das Arbeitsverzeichnis leer, was den Projektstamm bedeutet. Eine gespeicherte
Java-Konfiguration baut und läuft in dem Modul, zu dem ihr Projektname (die
`artifactId` des POMs) oder die Quelldatei ihrer Hauptklasse gehört, egal welche Datei
beim Ausführen aktiv ist.
Eine Java-Konfiguration mit eigenem Schritt führt diesen Schritt statt des
automatischen Builds vor einem Start aus.

### In einem Terminal-Tab ausführen

Die Option **Konsole** einer Konfiguration, **In einem Terminal-Tab ausführen**, führt ihr
Programm im Werkzeugfenster [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
statt in der Konsole Ausführen aus. Verwenden Sie das für Programme, die auf den
Bildschirm zeichnen, einzelne Tasten lesen oder nach einem Passwort fragen; sie brauchen ein echtes Terminal.
Es funktioniert für jeden Typ, auf diesem Computer, auf dem Host des Projekts und in seinem
Container oder seiner WSL-Distribution.

- **Der Schritt vor dem Start** läuft weiterhin zuerst in der Konsole Ausführen.
- **Der Tab** ist nach der Konfiguration benannt. Wenn das Programm endet, bleibt er
  stehen, mit dem Exit-Code des Programms in der Ecke, und die Statusleiste nennt
  den Exit-Code ebenfalls. Das Schließen des Tabs, während das Programm läuft, fragt zuerst nach.
- **Die Werkzeuge der Konsole Ausführen gelten nicht.** Stacktrace-Links, der Laufzeit-Chip,
  Eingabe beenden und Stoppen gehören zur Konsole. Wiederholen wiederholt den letzten Lauf,
  der die Konsole verwendet hat, und ist daher nach einem Terminal-Lauf bis zum
  nächsten Konsolenlauf nicht verfügbar.

### Mit dem Team teilen

| Aktion | Befehl |
| --- | --- |
| Ins Projekt schreiben | `run.exportConfigs` |
| Die des Projekts zurückführen | `run.importConfigs` |

**Konfigurationen ins Projekt exportieren** schreibt sie nach
`.editora/run-configurations.json` im Projekt, wo sie zusammen mit den
[eingecheckten Einstellungen](/docs/workspace) des Projekts committet werden können.
Der **Import** führt sie **nach Namen** zusammen, sodass zweimaliges Importieren nichts verdoppelt und
die Änderung eines Kollegen eine Konfiguration aktualisiert, statt sie zu verdoppeln.

#### Was die Datei enthält

Der Export schreibt jede Konfiguration des Fensters und die
[Bereitstellungen](/docs/deployments#sharing-them) des Projekts und ersetzt dabei die Datei. Sie ist einfaches
JSON, ein Objekt pro Konfiguration:

```json
{
  "configurations": [
    {
      "name": "App",
      "type": "java",
      "mainClass": "com.example.App",
      "args": "--port 8080",
      "vmArgs": "-Xmx512m",
      "env": "LOG_LEVEL=debug",
      "beforeLaunch": "maven:compile"
    },
    {
      "name": "serve.py",
      "type": "python",
      "target": "scripts/serve.py",
      "workingDir": ""
    }
  ]
}
```

`type` ist `java`, `python`, `python-module`, `shell`, `make`, `npm`, `node`,
`groovy`, `kotlin`, `scala`, `clojure`, `c`, `cpp`, `go`, `rust` oder `dart`. Ein weggelassenes Feld ist leer, und ein
leeres Feld bedeutet den oben beschriebenen Standard. Relative Pfade in `target` und
`workingDir` sind relativ zum Projektstamm.

Bevor Sie sie committen:

- **Rechnerpfade reisen mit.** Ein JDK (`jdkHome`), ein Interpreter- oder Node.js-Pfad
  (`interpreter`) oder die Schlüsseldatei einer Bereitstellung wird so geschrieben, wie Sie ihn gesetzt haben,
  sodass ein Pfad, der nur auf Ihrem Computer existiert, auf dem eines Kollegen fehlschlägt. Lassen Sie
  diese leer, um den Standard jedes Rechners zu verwenden. Ein Python-Interpreter kann auch
  ein Pfad relativ zum Projektstamm sein, etwa `.venv/bin/python`.
- **Umgebungswerte werden so geschrieben, wie sie getippt wurden.** Halten Sie Geheimnisse aus einer
  Konfiguration heraus, die Sie teilen.
- **Eine Datei, die sich nicht lesen lässt, gilt als leer.** Eine Bearbeitung von Hand, die das
  JSON beschädigt, lässt den Import sagen, es gebe keine geteilten Konfigurationen, statt
  den Fehler zu nennen. Unbekannte Schlüssel werden ignoriert.

### Anlegen und bearbeiten

Das Fenster **Ausführungskonfigurationen** (`run.editConfigs` oder **Konfigurationen
bearbeiten…** in der Auswahlliste der Symbolleiste) ist ein Master-Detail-Editor für die
Liste, und
**Ausführen: Ausführungskonfiguration speichern…** legt eine aus der Palette an;
**Ausführen: Ausführungskonfiguration…** führt eine aus, und **Ausführen: Ausführungskonfiguration löschen…**
entfernt eine.

![Das Fenster Ausführungskonfigurationen mit einem Eintrag hello.py in der Liste und seinem Formular: Name, Typ (Python-Skript), Skript, Interpreter, Interpreter-Optionen, Programmargumente, Arbeitsverzeichnis, Umgebung, Vor dem Start, Konsole und Ausführen auf](/screenshots/docs/run-configurations.png "Hinzufügen beginnt mit der geöffneten Datei: hier eine Konfiguration vom Typ Python-Skript, vorausgefüllt aus hello.py.")

**Hinzufügen** (`run.addConfig`) beginnt mit der Datei, die Sie gerade ansehen, statt mit einem
leeren Eintrag. Für ein aktives Python-, Node.js- oder Shell-Skript fügt es eine Konfiguration
dieses Typs für das Skript hinzu, benannt nach der Datei; eine C-, C++-, Go- oder Rust-Datei bekommt
ebenfalls eine Konfiguration ihres Typs. Mit einem Makefile vorn legt Hinzufügen eine Konfiguration vom Typ **Make-Ziel**
an, mit einer `package.json` eine vom Typ **npm-Skript**, jeweils so eingestellt,
dass sie im Ordner dieser Datei läuft. Eine Python-, Shell-, Node.js-, Groovy-, Kotlin-, Scala- oder
Clojure-Datei, die noch nicht gespeichert ist, bekommt ebenfalls eine Konfiguration ihres Typs, und eine
Datei, die kein Typ startet (eine Notiz, eine C#-Datei), bekommt eine Java-Konfiguration. Das Feld **Typ** zeigt
jeden Typ mit dem Symbol, das seine Dateien in den Tabs und im Projektbaum tragen. Für eine Java-Datei
füllt es die Hauptklasse aus der aktiven Java-Datei vor (oder die, die Ihr Gradle-Build
als `mainClass`, `mainClass.set(…)` oder das ältere `mainClassName` deklariert), benennt
die Konfiguration nach dieser Klasse und setzt den Cursor in das Feld, das noch
Ihre Eingabe braucht. Zweimal Hinzufügen aus derselben Datei ergibt „App“ und „App (2)“ statt
zweier Einträge mit demselben Namen.

**Ausführen: Ausführungskonfiguration speichern…** speichert die Hauptklasse der aktiven Java-Datei oder das
aktive Python-, Node.js- oder Shell-Skript, mit den Programmargumenten der Datei. Bei
einem Skript schreiben Hinzufügen und Speichern den Ordner, in dem sein ▶ in der Randspalte es ausführt, in das **Arbeitsverzeichnis**,
sodass die Konfiguration genau so läuft wie ▶. Es bleibt leer, wenn
dieser Ordner der Projektstamm ist, und bei einem Node.js-Skript, das aus seinem
Paketordner läuft.

Das Ausführen einer **unvollständigen** Konfiguration öffnet ihr Formular an dem Feld, das Sie
ausfüllen müssen, statt das Problem nur zu nennen und Sie suchen zu lassen. VM-Argumente
und Umgebungsvariablen gelten sowohl für Ausführen als auch für Debuggen. Bevor eine Skript-Konfiguration
läuft, speichert Editora dieses Skript, wenn es in irgendeinem
Tab ungespeicherte Änderungen hat.

Eine gespeicherte Konfiguration hängt nicht davon ab, welcher Tab vorn ist: Jede geöffnete Java-Datei
im Projekt genügt, und sie meldet nur dann einen Fehler, wenn es keine gibt.
