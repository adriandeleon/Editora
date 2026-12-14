---
title: Sprachserver (LSP)
description: "29 Sprachserver: wie Editora sie findet und installiert, Arbeitsbereichswurzeln, Server auf einem entfernten Host oder in einem Container und was zu tun ist, während einer arbeitet."
source: 0c6455c3e758
---

Editora spricht das **Language Server Protocol**. Mit einem installierten Server
bekommen Sie also echtes Sprachverständnis. LSP ist **standardmäßig eingeschaltet**: Jeder
Server startet, sobald er installiert ist, und eine Datei, deren Server fehlt, bietet
seine Installation an. In einem Ordner, dem Sie nicht vertraut haben, warten Server, die
den Build des Projekts ausführen würden
(siehe [Server, die den Build eines Projekts laden](#servers-that-load-a-projects-build)).
Der Hauptschalter ist **LSP aktivieren (Sprachserver)** unter **Einstellungen → LSP**.

Diese Seite behandelt das Finden, Installieren und Ausführen von Servern. Was jeder Server
bietet, steht unter [Code navigieren & lesen](/docs/lsp-navigation) und
[Code mit einem Server ändern](/docs/lsp-editing). Was nur eine Sprache betrifft
(die Einstellungen ihres Servers, zusätzliche Refactorings, Projekteinrichtung, Ausführen und
Debuggen), steht auf der Seite dieser Sprache: [Java](/docs/java),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[HTML](/docs/html), [CSS & JSON](/docs/html-css-json), [XML & pom.xml](/docs/xml),
[Shell & Bash](/docs/shell), [Kotlin](/docs/kotlin), [Groovy](/docs/groovy),
[Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure), [Go](/docs/go),
[Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[PowerShell](/docs/powershell), [Dart](/docs/dart), [Lua](/docs/lua) und
[Typst](/docs/typst#language-server). Sprachen, deren Server nichts Besonderes
braucht (YAML, TOML, Dockerfile, SQL, Terraform und Astro), sind unter
[Server ohne eigene Seite](#servers-without-a-page-of-their-own) beschrieben.

## Während der Server arbeitet

Server, die länger laufende Arbeit über den Fortschrittskanal von LSP melden (jdtls
importiert und indiziert ein Projekt, gopls lädt Pakete, rust-analyzer prüft zum
ersten Mal), steuern den Ladebalken in der Statusleiste und zeigen im Echo-Bereich, was sie
gerade tun, mit Titel und Prozentangabe. Jede Meldung beginnt mit dem Namen des
Servers, von dem sie stammt, zum Beispiel `bash-language-server: …`.

Der Start endet mit einer Zeile, die sagt, dass er fertig ist, etwa
`jdtls: Loaded and ready` (in der deutschen Oberfläche „jdtls: geladen und bereit“). Sie erscheint, sobald der Server bereit ist und einen
Moment lang keine Arbeit mehr offen hatte; bei jdtls ist das nach dem Projektimport, nicht bei seinem eigenen,
früheren „Ready“. Danach wird Hintergrundarbeit (Diagnosen nach einer Änderung, eine Suche)
nur angezeigt, wenn sie nach diesem Moment noch läuft, und angezeigte Arbeit
endet mit einer weiteren Bereit-Zeile, sodass die letzte Zeile nie wie eine
unerledigte Aufgabe aussieht. Arbeit, die ein bereiter Server begonnen, aber nie als erledigt gemeldet hat, gilt als
beendet, sobald der Server 30 Sekunden still war; die Bereit-Zeile und das
Ende des Ladebalkens kommen also immer. Eine Zeile, die die gerade angezeigte wiederholt, wird
übersprungen.

Das Element **LSP** in der Statusleiste nennt den Server der Datei im Vordergrund und was er
gerade tut: **LSP: jdtls · startet**, **· arbeitet**, während er importiert oder indiziert,
**· antwortet nicht**, wenn seine Anfragen in eine Zeitüberschreitung laufen, und nichts nach dem Namen,
sobald er bereit ist. Wurde der Server aufgegeben (er stürzte immer wieder ab, seine
Anfragen schlugen fehl oder er wollte nicht starten), bleibt das Element markiert als **· angehalten**
stehen. Ein Klick darauf öffnet ein Menü: diesen Server neu starten, sein Protokoll anzeigen, Probleme, Doctor oder seine
Einstellungen öffnen. Der Ladebalken folgt demselben Server: Wenn der Server einer anderen Datei
seine Arbeit beendet, hält das den Balken nicht an.

*LSP: Serverprotokoll anzeigen…* (`lsp.showServerLog`) öffnet, was ein Server gesagt hat, den der
aktiven Datei, sofern Sie keinen anderen wählen: was er nach stderr geschrieben hat, jede
Protokollmeldung, die er gesendet hat (auch die Info-Meldungen, die das Anwendungsprotokoll weglässt), und
seine Hinweise. Ein Server, der abgestürzt ist oder angehalten wurde, behält sein letztes Protokoll, bis
ein anderer derselben Art endet.

Externe Dateiänderungen werden an die laufenden Server weitergegeben, sodass das Projektmodell eines Servers
nach einem `git checkout`, einem Branch-Wechsel, einem Build auf der Kommandozeile
oder einer Änderung in einem externen Editor aktuell bleibt. In einem Fenster ohne Projekt und für einen
Server, dessen Ordner außerhalb des Projekts liegt, überwacht Editora den Ordner des Servers
selbst (ausgenommen versteckte Ordner, `node_modules`, `__pycache__` und virtuelle Umgebungen),
sodass ein Modul, das `git` oder ein Terminal angelegt hat, ohne Neustart aufgelöst wird.
Ein Server, der mitten in der Sitzung stirbt (ein Absturz, ein
OOM-Kill, ein fehlgeschlagener Handshake), wird in der Statusleiste gemeldet, seine veralteten
Diagnosen werden gelöscht, und er wird für die betroffenen Dateien neu gestartet, mit einer Obergrenze, damit ein
Server, der immer wieder abstürzt, nicht endlos neu gestartet wird.

Ein Server, der eine Anfrage mit einem internen Fehler *beantwortet*, wird nicht mit
einem verwechselt, der nichts zu sagen hat. Der Fehler wird mit den eigenen Details des Servers protokolliert, und
der erste Fehlschlag jeder Anfrageart wird in der Statusleiste gemeldet, etwa
`lemminx-maven: internal error on hover — see the log` (auf Deutsch „interner Fehler bei hover — siehe Protokoll“). Hover meldet dann
*Hover fehlgeschlagen: …* mit dem Grund statt „Keine Dokumentation an der Eingabemarke“.
Drei interne Fehler in Folge ohne eine gute Antwort dazwischen halten den
Server nur für dieses Projekt an: Derselbe Server in einem anderen Projekt läuft
weiter. Die Statusleiste sagt das, Doctor zeigt den Server mit dem Grund als Warnung,
und *LSP: Server neu starten…* (`lsp.restartServer`) versucht es erneut. Eine Antwort, die nur sagt, dass die Position der Anfrage veraltet ist (was
eine schnelle Änderung verursachen kann) oder dass dem Server die Funktion fehlt, wird gemeldet,
hält den Server aber nie an.

Ein Server, der eine eigene Fehlermeldung sendet, etwa *Failed to load workspace* von
rust-analyzer, zeigt sie als Fehler an und behält sie im
Nachrichtenprotokoll, statt als Statuszeile, die die nächste ersetzt.

Eine Java-Debug-Sitzung läuft im Java-Sprachserver. *Sprachserver neu
starten* fragt, bevor es eine solche beendet, und ein Neustart, den Editora von sich aus vornehmen würde
(nach der Installation von Lombok, wenn sich das Bundle des Debuggers ändert, wenn Sie dem
Ordner vertrauen oder den Befehl des Servers ändern), wartet, bis die Debug-Sitzung endet.
Wird einem Ordner das Vertrauen entzogen, hält das den Server sofort an.

## Server werden automatisch erkannt, nie mitgeliefert

Editora liefert keine Sprachserver mit. Es sucht jeden in Ihrem `PATH` (ein
Feld in den Einstellungen kann den Befehl pro Server überschreiben) und verwendet ihn, wenn er vorhanden ist.
Neunundzwanzig Server werden unterstützt:

- **Java** (`jdtls`), **TypeScript / JavaScript** (`typescript-language-server`),
  **Python** (`pyright-langserver`), **Go** (`gopls`), **Rust**
  (`rust-analyzer`), **C / C++** (`clangd`), **C#** (`csharp-ls`)
- **Ruby** (`ruby-lsp`), **PHP** (`phpactor`), **Kotlin**
  (der Kotlin LSP von JetBrains, `kotlin-lsp`), **Groovy** (`gls`, aus gvy), **Clojure** (`clojure-lsp`),
  **Scala** (Metals), **Lua** (`lua-language-server`), **Elixir** (ElixirLS, `elixir-ls`),
  **PowerShell** ([PowerShell Editor Services](/docs/powershell#language-server), über `pwsh`),
  **Dart** ([der Analyseserver von Dart](/docs/dart#language-server), `dart language-server`)
- **Astro** (`astro-ls`), **HTML** (`vscode-html-language-server`), **CSS**
  (`vscode-css-language-server`), **JSON** (`vscode-json-language-server`),
  **YAML** (`yaml-language-server`), **XML** (`lemminx`), **Bash**
  (`bash-language-server`), **Dockerfile** (`docker-langserver`), **SQL**
  (`sqls`), **Terraform** (`terraform-ls`), **TOML** (`taplo`), **Typst**
  (`tinymist`)

Die Server für HTML, CSS und JSON stammen aus einem npm-Paket,
**vscode-langservers-extracted** (die aus VS Code herausgelösten Server), sodass eine
Installation alle drei liefert; siehe [CSS & JSON](/docs/html-css-json#language-servers)
und [Installation](/docs/html-language-server#installing-it) auf der HTML-Seite.

Außerdem gibt es einen **Maven-fähigen Server für `pom.xml`** (JVM-lemminx plus die
Erweiterung lemminx-maven), der in den Einstellungen, in Doctor und in
der Statusleiste als **lemminx-maven** erscheint, wo der XML-Server **lemminx** heißt. Eine `pom.xml` in einem vertrauenswürdigen
Ordner bekommt von ihm Vervollständigung für Abhängigkeiten, Plug-ins und GAV, während jede andere XML-Datei
beim schnellen nativen lemminx bleibt; siehe
[pom.xml und der Maven-Server](/docs/xml#pomxml-and-the-maven-server).

### Server ohne eigene Seite

Diese Server brauchen nichts über das hinaus, was diese Seite beschreibt. Jeder hat eine Karte unter
**Einstellungen → LSP** mit seinem Befehl und einer Schaltfläche **Installieren…**:

| Sprache | Server | Dateien | Installiert mit |
| --- | --- | --- | --- |
| YAML | `yaml-language-server` | `.yaml`, `.yml` | npm |
| TOML | `taplo` | `.toml`, etwa `Cargo.toml` und `pyproject.toml` | npm |
| Dockerfile | `docker-langserver` | `Dockerfile` und `Containerfile`, auch mit einem Suffix wie `Dockerfile.dev` | npm |
| SQL | `sqls` | `.sql` | `go install` (braucht Go) |
| Terraform | `terraform-ls` | `.tf`, `.tfvars`, `.hcl` | ein heruntergeladenes Release |
| Astro | `astro-ls` | `.astro` | npm, mit einem TypeScript-SDK (siehe [Installation mit einem Klick](#one-click-install)) |

Sie liefern, was der Server bietet: Diagnosen, Vervollständigung, Hover, die Gliederung
und, wo der Server formatiert, Dokument formatieren. Die Grammatiken, die diese
Dateien einfärben, sind unter [Unterstützte Sprachen](/docs/languages#supported-languages) aufgeführt.

**Einstellungen → LSP** zeigt jeweils die Server einer Sprache: Wählen Sie sie unter
**Sprache**. Eine Suche in den Einstellungen ignoriert diese Wahl und zeigt jede Sprache
mit einem Treffer. Jeder Server hat dort eine Karte: seinen Schalter zum Aktivieren, sein
Befehlsfeld mit **Durchsuchen…** und eine Zeile **Erkannt** wie *jdtls: gefunden
(/usr/bin/jdtls)* oder *rust-analyzer: nicht gefunden*, mit einer Schaltfläche **Installieren…**,
solange er fehlt. Ein leer gelassener Befehl verwendet das Programm in Ihrem `PATH`. Solange
**LSP aktivieren (Sprachserver)** ausgeschaltet ist, sind die Karten ausgegraut, und ein Hinweis sagt, dass Sie
es einschalten sollen. Die Schalter für Inlay-Hinweise, Code-Lenses und die anderen Server-Funktionen
stehen in der Karte **Sprachserver-Funktionen** unter Einstellungen → Code-Vervollständigung;
die Seite LSP verweist dorthin.
[Doctor](/docs/doctor) meldet dieselbe Erkennung für jeden
aktivierten Server an einer Stelle.

### Eigene Sprachserver

Eine Sprache, für die Editora keinen Server hat, kann einen eigenen bekommen: jedes Programm, das
das Language Server Protocol über Standardein- und -ausgabe spricht. Führen Sie
**LSP: Sprachserver bearbeiten** (`lsp.editCustomServers`) aus; es öffnet
`language-servers.json` im [Konfigurationsordner](/docs/configuration#config-directory),
beim ersten Mal mit einem kommentierten Beispiel angelegt:

```jsonc
{
  "servers": [
    {
      "id": "zls",
      "name": "ZLS",
      "command": ["zls"],
      "languages": ["zig"],
      "rootMarkers": ["build.zig", ".git"],
      "initializationOptions": {},
      "settings": { "zls": { "enable_snippets": true } }
    }
  ]
}
```

- `command` ist das Programm mit seinen Argumenten, jeweils ein String. Ein bloßer Name wird
  in Ihrem `PATH` gesucht.
- `languages` sind Sprach-IDs des Editors: eine von Editora (der Name in der
  Statusleiste) oder eine [eigene](/docs/languages#languages-of-your-own). Eine Sprache, die einer
  der Server von Editora bedient, bleibt bei ihm; um ein anderes Programm dafür auszuführen,
  ändern Sie den Befehl dieses Servers unter Einstellungen → LSP.
- `rootMarkers` sind die Dateien, die die Wurzel eines Projekts markieren: Der nächstgelegene Ordner
  oberhalb einer Datei, der eine davon enthält, ist der Arbeitsbereich des Servers. Ohne sie ist es das
  Repository (`.git`).
- `initializationOptions` wird beim Start des Servers gesendet. `settings` beantwortet
  die `workspace/configuration`-Anfragen des Servers nach Abschnitt (`zls` oder
  `zls.enable_snippets`) und wird als `workspace/didChangeConfiguration` gesendet.
- `"enabled": false` behält einen Server in der Datei, ohne ihn zu starten.

Speichern Sie die Datei in Editora, startet das die Server, die sie hinzufügt, und hält die an, die sie
entfernt. Einstellungen → LSP listet Ihre Server oben auf der Seite, mit
**Bearbeiten…** zum Öffnen der Datei, und [Doctor](/docs/doctor) prüft jeden so, wie er
die von Editora prüft: ob sein Programm gefunden wird und ob er immer wieder
fehlschlägt. Dessen **Einstellungen…** öffnet `language-servers.json`. Ein eigener Server bekommt, was Editora jedem Server gibt: Diagnosen
in Probleme, Vervollständigung, Hover, Gehe zur Definition, Referenzen, Umbenennen, Code-Aktionen,
Formatierung und den Rest, soweit der Server sie anbietet. Er läuft auch auf einem
[entfernten Host](#language-servers-on-a-remote-host) oder in einem Container, mit
demselben Befehl dort. Die Datei gehört dem Konfigurationsordner; ein Projekt kann keine
Server hinzufügen.

Ein [Plug-in](/docs/plugins#languages-and-language-servers) kann einen Server in
derselben Form mitbringen, und er läuft wie Ihre: nur solange LSP eingeschaltet ist, mit denselben
Doctor-Prüfungen, aufgeführt unter Einstellungen → LSP und in Doctor mit dem Namen des Plug-ins. Ein
eigener Server hat Vorrang vor dem eines Plug-ins: Einer mit derselben `id` ersetzt ihn (sodass
`{"id": "<its id>", "command": ["x"], "languages": ["x"], "enabled": false}`
ihn ausschaltet, ohne das Plug-in auszuschalten), und eine Sprache, die Ihr Server
bedient, bleibt bei Ihrem. Der Server eines Plug-ins übernimmt nie eine Sprache, die einer der
Server von Editora bedient.

### Überschreibungen pro Projekt

Ein Projekt kann eine `.editora/settings.json` committen, die festlegt, **welcher Server für
eine Sprache läuft und ob er läuft**; das überschreibt Ihre globale Einstellung für
jeden, der dieses Projekt öffnet. Sie kann auch die
[Optionen des Bash-Servers](/docs/shell#bash-server-options) und die
[des HTML-Servers](/docs/html-language-server#settings--lsp--html) setzen. Das deckt den Fall ab, dass ein Repository einen
Server mit JDK 17 braucht und ein anderes einen mit JDK 25, ohne dass jemand beim Wechsel daran denken muss, eine
Einstellung umzuschalten. Dieselbe Datei kann auch Einrückung,
Lineale, Build-Befehle und Debugger-Programme festlegen; siehe
[Projekte](/docs/workspace#settings-a-project-can-commit) und die vollständige Liste unter
[Konfiguration](/docs/configuration#inside-a-project).

Da diese Befehle Programme sind, die auf Ihrem Rechner laufen, gelten sie nur
für einen **vertrauenswürdigen Ordner**. In einem nicht vertrauenswürdigen Ordner werden die Server-Befehle des Projekts
(und jeder Versuch, einen von Ihnen ausgeschalteten Server wieder einzuschalten) ignoriert, bis Sie
*Projekt: Einstellungen dieses Projekts vertrauen* (`lsp.trustProjectSettings`) ausführen.

Einstellungen → LSP zeigt Ihre eigenen Befehle. Wenn das Projekt im Fenster
einen Server überschreibt, sagt die Karte dieses Servers das: welchen Befehl das Projekt ausführt,
welchen es auszuführen verlangt, bis Sie ihm vertrauen, oder dass es den Server ein- oder
ausschaltet.

Die `.editora/settings.json` eines entfernten Projekts wird nicht gelesen; legen Sie den Befehl eines Servers
für einen Host stattdessen unter Einstellungen → Remote fest (siehe
[Sprachserver auf einem entfernten Host](#language-servers-on-a-remote-host)).

### Server, die den Build eines Projekts laden

Manche Server führen den eigenen Code des Projekts aus, nur um es zu laden: die Skripte eines Gradle-Builds,
Maven-Build-Erweiterungen, Rust-Build-Skripte und Proc-Macros, ein
`Gemfile` und Ruby-LSP-Add-ons, MSBuild-Projekte, Leiningen, die eigenen
npm-Pakete eines Projekts, Terraform-Provider, einen Composer-Autoloader. In einem Ordner, dem Sie
nicht [vertraut](/docs/trusted-folders) haben, hält Editora das zurück:

| Server | In einem nicht vertrauenswürdigen Ordner |
| --- | --- |
| Java (jdtls) | Startet ohne den Maven- oder Gradle-Build. Syntaxprüfungen, die Typen des JDK und die Navigation innerhalb der Datei funktionieren weiterhin. |
| Kotlin | Wartet, wenn der Ordner eine `pom.xml`, `build.gradle(.kts)` oder `settings.gradle(.kts)` hat. |
| Groovy | Wartet, wenn der Ordner oder ein Ordner eine Ebene tiefer einen Gradle- oder Maven-Build (oder dessen Wrapper) oder einen `.bsp`-Ordner hat oder ein übergeordneter Ordner eine `settings.gradle(.kts)` hat: Der Server löst beim Start die Abhängigkeiten des Builds auf. |
| Spring Boot | Wird nicht verwendet: Eine Spring-Boot-`application.properties` oder -`.yml` bleibt beim Server ihrer einfachen Sprache. Der Server baut das Maven-Modell des Projekts oder sein Gradle-Modell auf, das die Build-Skripte ausführt. |
| Scala (Metals) | Wartet, wenn der Ordner eine `build.sbt`, `build.sc`, `build.mill`, `build.mill.yaml` oder `project.scala` oder einen `.bsp`- oder `.bloop`-Ordner hat. |
| Rust (rust-analyzer) | Wartet, wenn der Ordner oder irgendein Ordner eine Ebene tiefer (Punktordner und `build/` eingeschlossen) eine `Cargo.toml` oder `rust-project.json` hat oder ein übergeordneter Ordner eine hat. |
| Ruby (Ruby LSP) | Wartet immer: Der Server lädt jedes Ruby-LSP-Add-on (`ruby_lsp/**/addon.rb`) irgendwo im Ordner und führt Bundler für ein `Gemfile` hier oder in einem übergeordneten Ordner aus. |
| C# (csharp-ls) | Wartet, wenn der Ordner oder ein Ordner bis zu zwei Ebenen tiefer eine Solution, eine Projektdatei oder `Directory.Build.props`/`.targets` hat oder ein übergeordneter Ordner `Directory.Build.props`/`.targets` hat. |
| Clojure (clojure-lsp) | Wartet, wenn der Ordner eine `project.clj`, `build.boot`, `shadow-cljs.edn` oder `.lsp/config.edn` hat (die den Classpath-Befehl nennen kann). Eine `deps.edn` oder `bb.edn` wird als Daten gelesen und hält ihn nicht zurück. |
| Dart (Analyseserver) | Wartet, wenn der Ordner oder ein übergeordneter Ordner eine `analysis_options.yaml` hat, die Analyzer-Plug-ins nennen kann, die der Server ausführt. |
| Elixir (ElixirLS) | Wartet, wenn der Ordner eine `mix.exs` hat: Der Server kompiliert das Mix-Projekt, und `mix.exs` ist Elixir-Code. |
| Astro (astro-ls) | Wartet, wenn der Ordner oder ein übergeordneter Ordner ein `node_modules` hat: Der Server lädt daraus die Framework-Pakete des Projekts und Prettier. |
| Terraform (terraform-ls) | Wartet, wenn ein Modul bis zu drei Ebenen tiefer einen `.terraform`-Ordner hat: Der Server startet die dort installierten Provider für ihre Schemas. |
| PHP (Phpactor) | Wartet, wenn der Ordner eine `vendor/autoload.php`, `.phpactor.json` oder `.phpactor.yml` hat: Der Server lädt den Composer-Autoloader, und seine Konfiguration kann Werkzeuge aus `vendor/bin` einschalten. |

Bei einem Ordner, der zu groß ist, um ihn ganz zu durchsuchen (über 400 Ordner), wird angenommen, dass er einen
Build hat; der Server wartet also, statt in einem nicht vollständig durchsuchten Ordner zu starten.

Eine Datei in einer dieser Sprachen sagt das, mit **Ordner vertrauen** und **Nicht
jetzt**. Die Schaltfläche vertraut dem Ordner sofort; **Was erlaubt das Vertrauen?**
neben der Meldung listet alles auf, was das Vertrauen dem Ordner zu tun erlaubt, und fragt dort.
**Arbeitsbereich: Diesem Ordner vertrauen** stellt dieselbe Frage. Bis dahin sagt die Statusleiste,
dass der Server ohne den Build des Projekts läuft (nur Syntaxprüfung).
Vertrauen startet den Server mit dem Build neu; das Vertrauen unter Einstellungen → Erweitert →
Vertrauenswürdige Ordner zu entfernen, hält ihn wieder an. Eine einzelne Datei ohne Build daneben startet ihren
Server wie gewohnt. Andere Server, darunter Pyright, werden nicht zurückgehalten.

## Installation mit einem Klick

Ist ein Server nicht installiert, kann Editora ihn für Sie holen. Jeder Server außer
zweien wird über einen der unten genannten Kanäle abgedeckt, der pro Server gewählt wird. Die beiden
Ausnahmen kommen mit etwas, das Sie selbst installieren: Der Analyseserver von **Dart**
ist Teil des Dart-SDK (und damit des Flutter-SDK), und der Server von **PowerShell**,
PowerShell Editor Services, stammt aus der PowerShell-Erweiterung von VS Code oder ihrem
Release-Zip (siehe [PSES installieren](/docs/powershell#installing-pses)). Die
Kanäle:

- **npm**-Pakete (Astro, Bash, YAML, Dockerfile, TOML, Python/Pyright),
  die Node brauchen.
- **Fest versionierte npm-Pakete** für TypeScript / JavaScript, typescript-language-server
  5.3.0 und TypeScript 5.9.3, mit npm in einen eigenen Ordner von Editora installiert
  statt global (siehe [TypeScript und JavaScript](/docs/javascript-typescript#language-server)).
  Sie brauchen Node.
- Ein **fest versioniertes npm-Paket** für HTML, CSS und JSON, vscode-langservers-extracted
  4.10.0, mit npm in einen eigenen Ordner von Editora installiert statt global
  (siehe [Installation](/docs/html-language-server#installing-it)). Es braucht Node.
- **Toolchain**-Installationen, die den Paketmanager der Sprache verwenden (Go, Ruby,
  C#, Rust, PHP und SQL, dessen `sqls` sich mit `go install` installiert); sie laufen
  nur, wenn diese Toolchain bereits in Ihrem `PATH` ist.
- **Binär**-Releases, heruntergeladen pro Betriebssystem und Architektur (clangd, terraform-ls,
  Lua und tinymist für Typst), jeweils gegen den SHA-256 geprüft, den der Herausgeber
  angibt (den Release-Digest von GitHub oder `SHA256SUMS` von HashiCorp), und
  in Ihren Konfigurationsordner entpackt. Ein Download, der nicht übereinstimmt, wird nicht installiert.
- **ElixirLS**, Server und Debugger für Elixir in einem, aus seinem fest versionierten Release-Zip 0.31.1,
  gegen seinen SHA-256 geprüft (**Installieren…** auf der Elixir-Karte unter
  **Einstellungen → Debuggen**). Beim ersten Start wird er mit Ihrem Elixir kompiliert,
  was ein, zwei Minuten dauert. Er kompiliert auch Ihr Mix-Projekt und wartet deshalb,
  bis Sie dem Ordner vertrauen.
- Ein **fest versioniertes natives Binary** für lemminx, den XML-Server, aus einem vscode-xml-Release,
  wobei sowohl das Zip als auch das Programm gegen den SHA-256 des Releases geprüft werden
  (siehe [lemminx installieren](/docs/xml#installing-lemminx)).
- Ein **fest versioniertes Release** für den Java-Server, Eclipse JDT LS (die Version steht
  unter [Der Java-Server und Ihr Projekt](/docs/java#language-server)),
  gegen seinen festgelegten SHA-256 geprüft und in Ihren Konfigurationsordner entpackt. Ein früher installierter Server behält seine Version, bis
  Sie ihn erneut installieren.
- Eine **fest versionierte Distribution** für den Kotlin-Server, gegen ihre veröffentlichte
  Prüfsumme geprüft. Der Download ist etwa 370 MB groß, installiert belegt sie etwa 1,2 GB,
  weil sie ihre eigene Java-Laufzeit mitbringt; deshalb fragt Editora vor dem Start.
- Ein **JVM-Zip mit seinen Abhängigkeiten** für den Maven-fähigen Server für `pom.xml`, der
  ein JDK braucht, plus drei Jars von Maven Central, die das Zip weglässt, jedes
  gegen seine veröffentlichte Prüfsumme geprüft. Der Server wird gestartet und mit einer
  Anfrage getestet, bevor die Installation behalten wird.
- Ein **einzelnes Jar** für den Groovy-Server (`gls`, aus gvy), auf ein Release festgelegt und gegen
  seine veröffentlichte Prüfsumme geprüft. Es läuft auf dem JDK, das für Builds und Ausführung gewählt ist
  (Java 17 oder neuer).
- Ein **fest versioniertes natives Binary** für clojure-lsp, eines pro Betriebssystem und Architektur, jedes
  vor dem Entpacken gegen seinen SHA-256 geprüft. Es braucht keine JVM.
- **Coursier** für Metals, den Scala-Server, der nur als Maven-Artefakte
  veröffentlicht wird: Editora lädt den Launcher von coursier herunter (fest versioniert und gegen
  seine veröffentlichte Prüfsumme geprüft), der die Jars von Metals in Ihren Konfigurationsordner holt.
  Er läuft auf dem JDK, das für Builds und Ausführung gewählt ist (Java 17 oder neuer).

Es gibt drei Einstiegspunkte: eine Schaltfläche **Installieren…** pro Server unter **Einstellungen → LSP**, ein
**Banner** im Editor, wenn Sie eine Datei öffnen, deren Server fehlt (den Hinweis schalten Sie
mit `view.toggleInstallPrompts` aus; sein **Jetzt nicht** gilt für jede Datei dieser
Art im Fenster), und die Auswahlliste **Installieren: Sprachserver…**
(`install.languageServer`). Nach der Installation wird der Server automatisch erkannt
und ohne Neustart aktiv. Editora installiert nie die zugrunde liegenden Laufzeitumgebungen
(Node, Python, Go, …); fehlt eine, sagt es Ihnen, welche Sie zuerst installieren müssen.

Ein Server, den Editora nicht installieren kann (der von Dart, der von PowerShell oder ein eigener in
`language-servers.json`), bekommt ebenfalls ein Banner, wenn er eingeschaltet, aber nicht
gefunden ist: Es nennt das Programm, nach dem Editora gesucht hat, und seine Schaltfläche öffnet die Stelle, an der dieser
Befehl festgelegt wird (die Karte des Servers unter Einstellungen → LSP oder `language-servers.json`
für einen eigenen). **Jetzt nicht** funktioniert wie bei der Installation.

**LSP: Server umschalten…** und **LSP: Server-Befehl festlegen…** listen jeden Server nach
Namen auf, Ihre zuletzt; wählen Sie einen Ihrer eigenen, öffnet sich `language-servers.json`, wo sein
Schalter und sein Befehl stehen. Ein dort festgelegter Befehl, der weder in Ihrem
`PATH` noch eine ausführbare Datei ist, wird trotzdem gespeichert (er kann für einen entfernten
Host gedacht sein), und die Statusleiste warnt, dass der Server möglicherweise nicht startet.

Der Bash-Server prüft mit ShellCheck und formatiert mit shfmt, die er nicht
selbst installiert. Editora installiert diese beiden getrennt; siehe
[ShellCheck und shfmt](/docs/shell#shellcheck-and-shfmt).

Eine Installation über eine vorhandene Version lässt sich gefahrlos wiederholen. Ein heruntergeladener Server wird
neben dem installierten entpackt und ersetzt ihn erst, wenn er vollständig ist und
das erwartete Werkzeug ist; eine fehlgeschlagene oder unterbrochene Installation lässt also die funktionierende
Version an ihrem Platz.

Für Astro sucht der Start außerdem das TypeScript-SDK, das `astro-ls` braucht,
ob es im Arbeitsbereich hochgezogen (hoisted) ist oder das eigene TypeScript 5.9.3 von Editora ist, dieselbe
Kopie, die der [TypeScript-/JavaScript-Server](/docs/javascript-typescript#language-server)
verwendet. Ein TypeScript-SDK innerhalb des Projekts wird nur aus einem vertrauenswürdigen
Ordner geladen; sonst verwendet Editora sein eigenes oder das neben dem Server, oder es
startet den Server nicht, bis Sie dem Ordner vertrauen. Die Vertrauensabfrage nennt das SDK, wenn der Ordner eine
`astro.config.*` hat oder eine `.astro`-Datei geöffnet ist.

## Arbeitsbereichswurzeln und Lebensdauer

Ein Server läuft einmal pro Arbeitsbereichswurzel. Die Wurzel ist das aktive Projekt, sonst der
nächstgelegene Build-Marker (`pom.xml`, `package.json`, `go.mod`, `Cargo.toml` und
so weiter), sonst das Verzeichnis der Datei. Dateien derselben Sprache in einem Projekt teilen sich einen
einzigen Server. Python sucht zuerst nach eigenen Markern, und ein Python-Unterprojekt
innerhalb eines Projekts bekommt einen eigenen Server; siehe
[Python-Unterprojekte](/docs/python#python-sub-projects).
Eine HTML-Seite ohne Projekt und ohne `package.json` oder `.git` darüber (eines in
Ihrem Home-Ordner oder darüber zählt nicht) hat ihre Wurzel in der Wurzel ihrer Website, nach
derselben Regel, die auch die HTML-Live-Vorschau verwendet: der nächstgelegene Ordner mit einer
`index.html`, dann weiter nach oben, solange der Ordner darüber auch eine enthält, nie in Ihren
Home-Ordner, Downloads, Desktop, Dokumente oder einen temporären Ordner. So teilt sich die ganze
statische Website einen Server, ihre `/css/…`-Links werden aufgelöst, und Ctrl-Klick und
der Browser stimmen überein. Eine Seite mit einer `package.json` oder `.git` darüber hat ihre Wurzel
stattdessen dort, während die Vorschau weiter die Wurzel ihrer Website ausliefert; die beiden stimmen also
nur überein, wenn dieser Ordner die Wurzel der Website ist (siehe
[Was ausgeliefert wird](/docs/html-live-preview#what-is-served)). Gehe zur Definition auf einem `/…`-Link
und die Markup-Prüfungen verwenden für eine Seite außerhalb des Projekts die Wurzel des Servers,
auch wenn kein Server läuft.

Eine Datei direkt in Ihrem Home-Ordner, im Ordner für temporäre Dateien oder ganz oben auf
einem Laufwerk (`~/.bashrc`, `/tmp/x.sh`) hat diesen ganzen Ordner als Wurzel. Editora
weist den Bash-Server an, einen solchen Ordner nicht nach anderen Skripten zu durchsuchen; das Öffnen
einer einzelnen Datei durchläuft also nicht Ihren ganzen Home-Ordner. Die Datei selbst bekommt weiterhin
Diagnosen, Vervollständigung und Navigation.

**Ein Serverprozess kann mehrere Wurzeln bedienen.** Ein Server, der Arbeitsbereichsordner
annimmt, wie sie kommen und gehen (Pyright, gopls, rust-analyzer, yaml-language-server
und andere, die das beim Start angeben), bekommt eine zweite Wurzel desselben Fensters
als weiteren Arbeitsbereichsordner statt eines zweiten Prozesses: ein Python-Unterprojekt
oder eine Go-Datei aus einem anderen Repository. Jede Wurzel behält ihre eigenen Einstellungen, etwa
die eigene `.venv` eines Python-Unterprojekts, und ihre Diagnosen und Gehe zur Definition
funktionieren wie bisher. Eine Wurzel verlässt den Arbeitsbereich des Servers drei Minuten nachdem ihre
letzte Datei geschlossen wurde, und kehrt zurück, wenn Sie wieder eine öffnen. Die Server für Java, XML, Maven,
HTML, Bash, TypeScript und Astro, die mit Einstellungen aus ihrer
Wurzel starten, laufen weiterhin einmal pro Wurzel, ebenso ein Server, der keine
Arbeitsbereichsordner annimmt (typescript-language-server), und jeder Server eines Projekts auf
einem entfernten Host, in einem Container oder in WSL. Ein Server, der den Build eines Projekts lädt
(rust-analyzer zum Beispiel), nimmt eine Wurzel nur auf, wenn beide vertrauenswürdige Ordner sind, und
das Entziehen des Vertrauens für eine hinzugekommene Wurzel startet ihn neu. Starten Sie Editora mit
`-Deditora.lsp.multiRoot=false`, um wieder einen Server pro Wurzel auszuführen.

Server starten **pro Tab, wenn Sie ihn aufsuchen**, statt alle auf einmal beim Wiederherstellen einer
Sitzung, und sie **beenden sich, wenn ihre letzte Datei geschlossen wird**, nach einer
Schonfrist von drei Minuten, damit der Server beim erneuten Öffnen einer Datei warm bleibt. Eine
Frage, die ein Agent dem Server eines Projekts stellt, ohne dass eine Datei geöffnet ist (seine
Probleme, Verweise, Symbole, eine Definition oder ein Hover), zählt als Nutzung: Der Server stoppt
drei Minuten, nachdem seine letzte Datei geschlossen und seine letzte Frage gestellt wurde, je
nachdem, was später ist.

**Die großen Server wechseln sich ab.** jdtls (Java), der Kotlin-Server und Metals (Scala)
belegen je ein oder zwei Gigabyte, und das Indizieren eines großen Projekts hält eine Minute lang
mehrere Kerne beschäftigt. pyright (Python) kommt bei einem großen Projekt (2.000 Python-Dateien
oder mehr) hinzu: Eine Suche im ganzen Projekt (Zu Symbol im Arbeitsbereich springen, Referenzen
suchen, die Symbolsuche eines Agenten) lässt ihn jede Datei lesen, und danach hält er 1,5–4 GB.
Wie viele Fenster und Agent-Worktrees Sie auch geöffnet haben, Editora führt höchstens einen bis
sechs davon gleichzeitig aus, je nach Speicher Ihres Rechners (einen bei 8 GB, zwei bei 16 GB,
fünf bei 32 GB, sechs bei 64 GB oder mehr), und lässt höchstens einen bis drei gleichzeitig ein
Projekt von Grund auf indizieren (mehr mit 32 GB und 8 Kernen). Ein Server über der Grenze
wartet, und die Statusleiste sagt das („jdtls: Java wartet auf einen freien Platz“); er startet,
wenn ein anderer stoppt. Ein Server, dessen Dateien alle geschlossen sind und den kein Agent in
den letzten drei Minuten etwas gefragt hat, wird sofort gestoppt, um Platz zu machen, statt nach
seiner Schonfrist. Ein schon einmal geöffnetes Java-Projekt startet aus seinem gespeicherten
Index in wenigen Sekunden wieder und wartet nicht auf das Indizieren eines anderen Projekts.
Ein TypeScript-Server mit mehr Speicher als der Vorgabe von Node (siehe
[JavaScript & TypeScript](/docs/javascript-typescript#language-server)) zählt bei einem großen
Projekt (2.000 TypeScript- und JavaScript-Dateien oder mehr) ebenfalls mit, gewichtet nach
seinem Speicher. Andere Server (TypeScript mit Standardspeicher oder bei einem kleineren
Projekt, XML, …) und pyright bei einem kleineren Projekt warten nie.
pyright und TypeScript warten nie auf das Indizieren eines anderen Projekts, nur auf einen
freien Platz.

**Zwei Fenster mit einem Projekt teilen sich dessen Sprachserver.** Das zweite Fenster
schließt sich den Servern an, die das erste ausführt; ein Java-Projekt wird also nicht zweimal
importiert, und das zweite Fenster kostet keinen zusätzlichen Speicher (ein jdtls belegt etwa
1,5 GB). Dasselbe gilt für jeden Server, der auf diesem Rechner läuft (pyright, gopls,
rust-analyzer, …); die Server eines entfernten Projekts gehören zu seinem Fenster. Beide Fenster
zeigen seine Diagnosen; ein Fenster, das sich öffnet, während jdtls das Projekt noch importiert,
wartet, bis er fertig ist, bevor es meldet, dass das Projekt bereit ist. Eine Frage,
die der Server stellt, etwa welche Klasse importiert werden soll,
geht an das Fenster, in dem Sie arbeiten. Schließen Sie ein Fenster, bleibt der Server dem
anderen, und er hält an, wenn das letzte Fenster geschlossen wird. Ein Neustart in einem der beiden
Fenster startet ihn für beide neu, und das andere Fenster öffnet seine Dateien erneut auf dem neuen
Server. Der Spring-Boot-Server wird auf dieselbe Weise zwischen Fenstern geteilt.

*LSP: Server neu starten…* (`lsp.restartServer`) startet einen Server neu, den der aktiven
Datei, sofern Sie keinen anderen wählen, und lässt jeden anderen Server weiterlaufen. *LSP:
Sprachserver neu starten* (`lsp.restartServers`) startet jeden Server im
Fenster neu, für jedes Projekt. Beide fragen zuerst, wenn im Java-Server eine Java-Debug-Sitzung
läuft, da ein Neustart diese Sitzung beendet. Projekte auf einem entfernten Host, in einem Container oder in
WSL bekommen weiterhin einen Server pro Fenster.

jdtls behält für jeden Java-Ordner, den Sie geöffnet haben, einen Index, unter
`jdtls-workspaces` in Ihrem Konfigurationsordner: jeweils etwa 40 MB, oft weit mehr.
**LSP: Java-Index-Caches leeren** (`lsp.clearJavaIndexCaches`) löscht jeden
Index, den kein laufender Server verwendet, und meldet den freigegebenen Platz; die
verwendeten werden behalten und mitgezählt. jdtls baut den Index eines Projekts neu auf, wenn das
Projekt das nächste Mal geöffnet wird. Das funktioniert auch bei ausgeschaltetem LSP.

Die Indizes des JDK und Ihrer Bibliotheken werden einmal für alle Projekte aufbewahrt, in
`jdtls-shared-index` neben `jdtls-workspaces`, sodass jedes weitere Projekt oder jeder weitere
Worktree nur seine eigenen Quellen hinzufügt. Der Befehl leert auch diesen Ordner, aber nur, wenn
kein Java-Server läuft, weder in diesem Fenster noch in einem anderen Editora; andernfalls behält er
ihn und zählt ihn zu den verwendeten.

Eine Java-Datei ohne `.java`-Namen (ein Shebang-Skript `java --source 25`
ohne Endung oder eine in der Statusleiste auf Java gesetzte Datei) wird jdtls als
temporäre `.java`-Kopie gezeigt, da jdtls nur mit Dateien arbeitet, die auf `.java` enden. Sie bekommt
Vervollständigung, Hover, die Gliederung und Syntaxfehler, und ein Import, den eine Vervollständigung
hinzufügt, kommt unter die `#!`-Zeile. Die Kopie liegt außerhalb jedes Projekts, daher werden Typfehler
nicht gemeldet. Ein Skript in einem entfernten Ordner bekommt keine Kopie.

## Sprachserver auf einem entfernten Host

Eine Datei in einem [entfernten Ordner](/docs/remote) wird von einem Sprachserver bedient, der
auf ihrem Host läuft, sobald dieser Host
[Befehle ausführen darf](/docs/remote#allowing-a-host-to-run-commands): Vervollständigung,
Hover, Diagnosen, Gehe zur Definition, Umbenennen und der Rest funktionieren wie bei einer lokalen
Datei. Der Server ist der, den der `PATH` des Hosts findet. Um einen anderen zu verwenden, fügen Sie
für diesen Host unter **Sprachserver** in Einstellungen → Remote eine Zeile `server = command` hinzu,
zum Beispiel `python = basedpyright-langserver --stdio`. Ein unter
Einstellungen → LSP festgelegter Befehl wird auf dem Host nur verwendet, wenn er ein bloßer Programmname ist
und kein Pfad auf diesem Rechner.

- Alle Dateien auf dem Host des Projekts teilen sich den Server des Projekts, auch eine Datei
  außerhalb des Projektordners, etwa ein Bibliotheksquelltext, den Gehe zur
  Definition erreicht hat.
- Umbenennungen und andere dateiübergreifende Änderungen legen Dateien auf dem Host an, verschieben und löschen sie dort.
- **`pom.xml`** verwendet den einfachen XML-Server des Hosts, es sei denn, eine Zeile `maven-pom = command`
  für den Host oder ein bloßer Programmname unter Einstellungen → LSP nennt dort einen
  Maven-Server. Die eigene Kopie von Editora, die aus einem Ordner auf diesem
  Rechner läuft, wird nie an den Host geschickt. Dasselbe gilt in einem Container oder in WSL.
- **Python**: Pyright auf dem Host erfährt die virtuelle Umgebung des Projekts so, wie der Host
  sie nennt, dort so gefunden, wie [Ausführen](/docs/run-debug) sie findet, sonst
  das eigene `python`-Werkzeug des Hosts. Das Statusleisten-Element nennt sie, zum Beispiel
  `python (.venv)`, ohne sie auf diesem Rechner auszuführen. Bricht die Verbindung
  ab, wird das eigene `python3` des Hosts verwendet.
- **Java** funktioniert auch: jdtls läuft auf dem Host mit den JDKs des Hosts und legt seinen
  Index dort in `~/.cache/editora` ab.
  *LSP: Java-Index-Caches leeren* leert nur die Indizes auf diesem Rechner.
- Dateien, die auf dem Host geändert wurden, zum Beispiel durch `git pull` in einem Terminal, erreichen den
  Server, wenn das Editora-Fenster wieder in den Vordergrund kommt, und jede Minute, solange
  es dort bleibt. Jede Prüfung listet bis zu 300 Ordner und 5.000 Dateien auf und überspringt
  virtuelle Umgebungen.
- Ein Verbindungsverlust hält die Server des Hosts an, ohne einen Absturz zu melden, und
  ein erneutes Verbinden startet sie wieder.
- Der Astro-Server läuft noch nicht auf einem Host.

## Sprachserver in einem Container oder in WSL

Bei einem Projekt, dessen Werkzeuge [in einem Container laufen](/docs/remote#tools-in-a-container)
oder unter Windows [in einer WSL-Distribution](/docs/remote#tools-in-wsl-windows), laufen
auch die Sprachserver dort, jeweils der, den der
`PATH` des Containers oder der Distribution findet, und sie erfahren die Dateien unter den Namen, die sie dort drinnen haben. Ein unter
Einstellungen → LSP festgelegter Befehl wird dort nur verwendet, wenn er ein bloßer Programmname ist.

- Wenn die Werkzeuge des Projekts in einen Container wechseln oder wieder heraus, wird ein Server, der
  auf der anderen Seite gestartet wurde, angehalten, und seine Dateien öffnen sich erneut auf der richtigen.
- **Java**: jdtls läuft drinnen mit den dort gefundenen JDKs und legt seinen Index in
  `~/.cache/editora` drinnen ab; er bleibt also über Neustarts von Editora hinweg erhalten, solange
  der Container besteht. *LSP: Java-Index-Caches leeren* leert nur die Indizes
  auf diesem Rechner.
- **Python**: Pyright drinnen erfährt die virtuelle Umgebung des Projekts unter dem
  Namen, den sie drinnen hat, wie auf einem entfernten Host.
- Dateien, die drinnen geändert wurden, erreichen den Server auf dieselbe Weise wie auf einem entfernten Host: wenn
  das Fenster wieder in den Vordergrund kommt, und jede Minute, solange es dort bleibt.
- Der Astro-Server läuft noch nicht in einem Container oder einer Distribution.

## Das Programm des Servers finden

Eine über die grafische Oberfläche gestartete App erbt einen gekürzten `PATH`, dem oft die Verzeichnisse von Homebrew, npm
und Versionsmanagern fehlen. Editora baut den `PATH` aus Ihrer Login-Shell
plus den üblichen Installationsorten neu auf, bevor es einen Server startet; so findet es
etwa auch das versionsabhängige `node`-bin von nvm wieder. Wird ein Server trotzdem nicht gefunden, tragen Sie seinen
absoluten Pfad in den Einstellungen ein. Einzelheiten unter [Fehlerbehebung](/docs/troubleshooting#external-tools-arent-found).

## Hinweise und Grenzen

Eine Datei erreicht ihren Server, sobald sie geladen ist, mit ihrem ganzen Text in der einen
Öffnen-Nachricht. Der Server sieht sie nie zuerst leer; eine XML-Datei zeigt also beim Öffnen keinen
vorübergehenden Fehler „Premature end of file“. Die Einrückung, die dem Server
mitgeteilt wird und der Schnellkorrekturen und erzeugte Dateien folgen, wird aus der Datei gelesen und
beim Bearbeiten aktuell gehalten. Die Dokumentsynchronisation ist **inkrementell** für Server, die
das akzeptieren (die meisten), mit einer regelmäßigen vollständigen Neusynchronisation als Sicherheitsnetz gegen Abweichungen, und die semantische Hervorhebung
überträgt nur das Geänderte bei Servern, die Token-Deltas unterstützen. Diagnosen für
Dateien, die nicht geöffnet sind, werden standardmäßig verworfen, damit das Fenster Probleme
auf das konzentriert bleibt, was Sie bearbeiten; der Schalter für das ganze Projekt hebt das auf,
wenn Sie es wollen. Java kann [beim Speichern Importe organisieren und
formatieren](/docs/java#java-only-assists), JavaScript und TypeScript haben eigene
[Aktionen beim Speichern](/docs/javascript-typescript#actions-on-save), und Python kann
[beim Speichern formatieren](/docs/python#formatting-python), mit Ruff oder Black; jede andere
Sprache, deren Server formatiert, kann
[beim Speichern mit dem Sprachserver formatieren](/docs/lsp-editing#format-on-save).

Die Protokollbibliothek ist **LSP 3.18 / DAP 1.70**. Zwei Felder, die sie erweitert hat, betreffen
Editora. Die Meldung einer Diagnose kann Markup statt reinem Text sein;
dann wird der Text des Markups verwendet, sodass eine Wellenlinie immer ihre Erklärung trägt. Eine
Dokumentänderung kann eine **Snippet**-Änderung mit `${1:name}`-Platzhaltern sein.
Editora **lehnt** eine solche **ab**, statt sie anzuwenden, da sie als reiner
Text eingefügt das Platzhalter-Markup in Ihre Datei schreiben würde. Das ist dieselbe
Alles-oder-nichts-Regel, die schon für das Anlegen und Löschen von Dateien gilt, und in
der Praxis sendet kein Server eine solche, weil Editora die
Fähigkeit nicht ankündigt.

## Was die Server leisten

- [Code navigieren & lesen](/docs/lsp-navigation): Gehe zur Definition, Referenzen, Symbole, Aufruf- und Typhierarchie, Hover, Signaturhilfe, Inlay-Hinweise, Code-Lenses und Diagnosen von einem Sprachserver.
- [Code mit einem Server ändern](/docs/lsp-editing): Code-Aktionen, Schnellkorrekturen, Umbenennen mit Vorschau, Java-Refactorings, Formatierung sowie die Faltbereiche und Auswahlbereiche des Servers.
