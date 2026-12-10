---
title: Clojure
description: "clojure-lsp, Clojure-Dateien mit der Clojure CLI, Leiningen oder Babashka ausführen und Clojure debuggen."
source: bbd802d6db58
---

Clojure bekommt seine Code-Intelligenz von `clojure-lsp`, führt Dateien mit der Clojure CLI, Leiningen oder Babashka aus und debuggt mit dem Java-Debugger.

![src/shelf/core.clj im Editor mit einer Ausführungsmarkierung an der ns-Form und das Strukturfenster, das den Namespace shelf.core, items, checkout und parse-quantity mit ihren Argumentvektoren auflistet](/screenshots/docs/lang-clojure.png "Ein Clojure-Namespace und seine Gliederung im Strukturfenster.")

## Sprachserver

Der Clojure-Server ist clojure-lsp. Editora verwendet das `clojure-lsp` in Ihrem `PATH`
oder installiert eine eigene Kopie über die Karte des Servers unter Einstellungen → LSP, das Banner in einer
Clojure-Datei oder mit **Installieren: Sprachserver…**. Installiert wird der native Build
für Ihre Plattform (Linux und macOS auf x64 und arm64, Windows auf x64), festgelegt auf
ein Release und mit dessen SHA-256 geprüft.

Er bedient `.clj`-, `.cljs`-, `.cljc`- und `.edn`-Dateien mit den Diagnosen von clj-kondo,
Vervollständigung, Hover, Gehe zur Definition, Referenzen, Umbenennen, Code-Aktionen, der
Gliederung und Formatierung. Um die Abhängigkeiten des Projekts aufzulösen, fragt er das
eigene Werkzeug des Projekts nach dem Klassenpfad (`clojure -Spath`, `lein classpath`,
`bb print-deps` oder `npx shadow-cljs classpath`), das er im selben
`PATH` findet, den Editora jedem Sprachserver gibt. Ohne dieses Werkzeug arbeitet er weiterhin mit
den eigenen Dateien des Projekts. In einem Ordner, dem Sie nicht vertraut haben, lässt eine `project.clj`,
`build.boot`, `shadow-cljs.edn` oder `.lsp/config.edn` den Server warten, bis Sie ihm vertrauen
(siehe [Server, die den Build eines Projekts laden](/docs/lsp#servers-that-load-a-projects-build)).

Ein Server läuft pro Projektstamm: dem Ordner mit einer `deps.edn`, `project.clj`,
`bb.edn`, `shadow-cljs.edn` oder `build.boot`, sonst dem Repository. Jede dieser
Dateien im Stamm eines Projekts lässt [Doctor](/docs/doctor) außerdem
den Clojure-Server erwarten.

## Ausführen

<a id="running-clojure-files"></a>Eine Clojure-Datei läuft mit einem von drei Werkzeugen, gewählt anhand der Datei und ihres
Projekts, des nächstgelegenen Ordners über ihr mit einer `deps.edn`, `project.clj` oder
`bb.edn`:

| Die Datei | Läuft als |
| --- | --- |
| ein Namespace mit `-main` in einem `deps.edn`-Projekt | `clojure -M -m my-app.core`, im Projektordner |
| ein Namespace mit `-main` in einem `project.clj`-Projekt | `lein run -m my-app.core`, im Projektordner |
| ein Namespace mit `-main` ohne Projekt | `clojure -M -m hello`, mit dem Ordner der Datei im Klassenpfad |
| jede andere `.clj`- oder `.cljc`-Datei | ein Skript: `clojure -M <file>` (oder `lein run -m clojure.main <file>`) |
| eine `.bb`-Datei, ein `#!/usr/bin/env bb`-Skript oder jede Datei eines Projekts, das nur eine `bb.edn` hat | `bb <file>` |

Ein Namespace läuft nur dann über `-m`, wenn sein Name zu seinem Pfad passt, etwa
`my-app.core` in `src/my_app/core.clj`, damit das Werkzeug ihn im
Klassenpfad finden kann. Ein Namespace außerhalb von `src` wird für den Lauf hinzugefügt. Ein Projekt mit
sowohl einer `deps.edn` als auch einer `project.clj` läuft mit der Clojure CLI.

Ein Lauf in einem Projektordner lädt die eigene Datei des Projekts, die eigenen Code
ausführen kann: Leiningen wertet `project.clj` und seine Plug-ins aus, ein Alias in `deps.edn`
kann JVM-Optionen wie ein `-javaagent` hinzufügen, und Babashka liest `bb.edn`. Daher
fragen Ausführen und Debuggen auf einer Datei eines solchen Projekts zuerst, ob Sie
[dem Ordner vertrauen](/docs/trusted-folders), wie es das
[Aufgabenfenster](/docs/build-tools#clojure) des Werkzeugs tut; Ablehnen führt nichts aus, und
Wiederholen fragt erneut, wenn Sie das Vertrauen inzwischen entzogen haben. Eine Datei ohne Projekt läuft
ohne Nachfrage.

Die Clojure CLI und Leiningen laufen auf dem JDK, das in den Einstellungen für Builds und
Ausführungen gewählt ist. Seit Clojure 1.10.1 schreibt die CLI den Stack-Trace einer unbehandelten Ausnahme
in eine temporäre Datei und gibt nur eine Zusammenfassung aus; Ausführen setzt
`clojure.main.report=stderr`, sodass der ganze Bericht in der Ausführen-Konsole steht und seine
Frames Links sind.

Editora findet `clojure`, `lein` und `bb` in Ihrem `PATH`. Fehlt das, das eine Datei
braucht, meldet Ausführen das, statt etwas zu starten. Unter Windows wird die
Clojure CLI am besten unter WSL verwendet; siehe
[In einem Container oder unter WSL ausführen](/docs/run-debug#running-in-a-container-or-wsl).

Der Befehl `clojure` aus dem Paket `clojure` von Debian und Ubuntu (und
von Fedora) ist nicht die Clojure CLI: Er startet nur `clojure.main`, ohne `-M`,
ohne Bibliotheken aus `deps.edn` und ohne Aliase. Wo das das `clojure` in Ihrem
`PATH` ist, starten Ausführen und Debuggen die Datei stattdessen auf `java` mit dem Clojure-JAR dieses Pakets
und `clojure.main` (`java -cp <jar>:src clojure.main -m my-app.core`),
und die Statusleiste sagt das. Ein `deps.edn`-Projekt, das Bibliotheken auflistet, kann
so nicht laufen, und Ausführen sagt, was zu installieren ist. Doctor markiert ein solches `clojure` unter
Build-Werkzeuge. Um die echte CLI zu bekommen, folgen Sie
[Install Clojure](https://clojure.org/guides/install_clojure).

## Tests

Clojure-Tests laufen aus dem [Fenster für Clojure CLI, Leiningen oder
Babashka](/docs/build-tools#clojure), etwa mit dem Alias `-M:test` oder mit `lein test`.
Ihre Ausgabe bleibt in der Ausgabe-Konsole, da das Fenster
[Testergebnisse](/docs/test-runner) die Ausgabe von Clojure-Test-Runnern
nicht liest, und eine Clojure-Testdatei hat kein ▶ pro Test.

## Debuggen

Clojure wird vom selben eingebauten Debugger debuggt wie Groovy, ohne dass etwas zu
installieren ist. Debuggen auf einer Clojure-Datei führt sie aus, [wie Ausführen es tut](#running), unter
der Clojure CLI oder Leiningen, und Debuggen auf einer Ausführungskonfiguration für ein Clojure-Skript
verwendet deren Datei, Argumente, Ordner, Umgebung, JDK und VM-Argumente.

- **Haltepunkte** funktionieren in den Funktionen eines Namespace und in den Formen auf oberster Ebene
  eines Skripts. Clojure kompiliert `src/my_app/core.clj` zu Klassen, die
  `core.clj` als ihre Quelle nennen, und so findet ein Haltepunkt sie.
- **Schrittweise Ausführung** geht von Zeile zu Zeile Ihres Codes und überspringt die Laufzeitumgebung
  von Clojure und `clojure.core`.
- **Frames** werden so benannt, wie Clojure die Funktion benennt, etwa
  `my-app.core/greet` (nicht die Klasse `my_app.core$greet`).
- **Variablen** zeigen die lokalen Variablen eines Frames, die während einer Sitzung für die ganze Funktion
  am Leben bleiben (`clojure.compiler.disable-locals-clearing`), sodass sich eine lokale Variable auch
  nach ihrer letzten Verwendung noch lesen lässt. Ein Wert erscheint als seine Klasse, etwa `PersistentVector`;
  klappen Sie ihn auf, um seine Felder zu sehen. Um ihn anzuzeigen, wird nichts im Programm aufgerufen.
- **Ausnahmen**: Eine Ausnahme, die Ihren Code unbehandelt verlässt, hält dort an, wo sie
  geworfen wurde, standardmäßig an wie bei Groovy.

Babashka-Skripte lassen sich nicht debuggen: `bb` ist ein natives Programm ohne JVM, an die sich
der Debugger anhängen könnte. Debuggen sagt das und führt nichts aus; führen Sie das Skript aus oder
debuggen Sie denselben Code unter der Clojure CLI.

Der Debugger sieht die Klassen, zu denen Ihre Dateien kompiliert wurden, als das Programm
sie geladen hat. Eine Funktion, die Sie aus einer REPL neu definieren, wird erneut zu einer neuen
Klasse kompiliert, daher hält ein Haltepunkt, der vor der Neudefinition gesetzt wurde, darin nicht an, und
in einer REPL ausgewerteter Code hat keine Datei, in der angehalten werden könnte. Bedingungen und
Protokollmeldungen an Haltepunkten, das Auswerten von Ausdrücken und das Debuggen auf einem Remote-Host werden
wie bei Groovy noch nicht unterstützt.
