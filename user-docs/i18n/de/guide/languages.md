---
title: Hervorhebung, Vervollständigung & Rechtschreibung
description: "TextMate-Grammatiken, die unterstützten Sprachen, Autovervollständigung und Rechtschreibprüfung."
source: 87eaca980508
---

## Syntaxhervorhebung

Die Hervorhebung verwendet **TextMate-Grammatiken** über tm4e. Wenn Sie eine Datei öffnen,
ordnet Editora ihre Endung (oder bei einem `Dockerfile` ihren Namen) einer mitgelieferten
Grammatik zu und zerlegt das Dokument Zeile für Zeile in Tokens. Die Tokenisierung ist **zustandsbehaftet**,
sodass Blockkommentare und Heredocs über Zeilen hinweg richtig hervorgehoben werden, und
**inkrementell**, sodass eine Änderung erst ab der geänderten Zeile neu tokenisiert wird, abseits des UI-Threads.
Die Token-Farben stammen aus dem aktiven Editor-Design.

Dateien ohne mitgelieferte Grammatik bleiben ungestaltet, statt dass geraten wird.

Lange Zeilen werden nur eingefärbt, solange das günstig bleibt. Eine Zeile mit 2.000 Zeichen
oder mehr, die in mehr als 400 Tokens zerfällt oder nicht innerhalb
der halben Sekunde fertig wird, die ein Hervorhebungsdurchlauf langen Zeilen gibt, wird als reiner Text angezeigt,
mit uneingefärbten Klammern. Ein langer Kommentar, String oder Markdown-Absatz hat
wenige Tokens und behält daher seine Farben. Die semantischen Farben eines Sprachservers werden
auf Zeilen mit 2.000 Zeichen oder mehr nicht gezeichnet, und eine Zeile mit über 20.000
Zeichen wird nie hervorgehoben. Dateien, die überwiegend aus langen Zeilen bestehen, öffnen sich im
[Ansichtsmodus](/docs/editing#read-only-and-view-mode).

### Unterstützte Sprachen

Editora liefert für jede dieser Sprachen eine Grammatik mit:

| Gruppe | Sprachen und Dateitypen |
| --- | --- |
| JVM | Java, Kotlin, Groovy (und Gradle-Build-Dateien), Scala (und sbt- und Mill-Builds), Clojure (und EDN) |
| Systeme | C, C++, C#, Go, Rust |
| Skripte | Python, Ruby, Elixir, PHP, Lua, Dart, JavaScript, TypeScript, JSX und TSX |
| Shells und Builds | Bash und andere Shell-Skripte, PowerShell, DOS-Batch, Makefile, `justfile` |
| Web und Dokumente | HTML (und HTML-Vorlagen), CSS, Astro, XML und seine Dialekte, Markdown, Typst |
| Daten und Konfiguration | JSON, JSON Lines, YAML, TOML, INI, Java-`.properties`, CSV und TSV, `.env`, SQL, GraphQL, Protocol Buffers, Terraform und HCL, Dockerfile, pip-`requirements.txt` |
| Diagramme und Anfragen | Mermaid, Markwhen, Graphviz DOT, PlantUML, `.http`-Anfragedateien |
| Systemdateien | systemd-Units, Desktop-Einträge, crontab, Caddyfile, `/etc/hosts`, `fstab`, SSH-Konfiguration, Git-Konfiguration, `.gitattributes`, `.gitignore` und die anderen Ignore-Dateien, Debian-Steuerdateien und -Changelogs, APT-Quellen, Netzwerk-`interfaces`, Logdateien, Diffs und Patches |

Zwei ihrer Grammatiken funktionieren nur innerhalb anderer: eine für Javadoc-Kommentare und eine
für das HTML in einer Markdown-Datei. JavaScript verwendet die TSX-Grammatik, sodass JSX in einer `.js`-Datei hervorgehoben wird.

XML deckt auch seine Dialekte ab: DTDs (`.dtd`, `.ent`, `.mod`), RELAX NG,
XSL-FO, Schematron, MSBuild- und NuGet-Projektdateien, `.resx`, XAML, XLIFF,
Property Lists, KML, GPX, DITA und andere öffnen sich als XML (die vollständige Liste steht unter
[XML](/docs/xml#language-server)). DTD-Deklarationen (`<!ELEMENT>`, `<!ATTLIST>`,
`<!NOTATION>`, wie `<!ENTITY>`) werden in einem DOCTYPE und in einer DTD-Datei
hervorgehoben. Eine `go.mod` bleibt reiner Text, und `.xhtml` ist HTML. Eine `.mod`-, `.sch`-,
`.props`-, `.targets`- oder `.fo`-Datei ist nur dann XML, wenn ihr Text mit `<` beginnt,
sodass sich ein Modula-2-Modul oder ein KiCad-Schaltplan als reiner Text öffnet.

**JSON Lines**-Dateien (`.jsonl`, `.ndjson`, `.jsonlines`) enthalten einen JSON-Wert pro
Zeile. Jede Zeile wird als JSON eingefärbt, und eine Zeile, die nicht genau ein JSON-Wert
ist (ein abschließendes Komma, zwei Datensätze in einer Zeile, ein Datensatz über zwei
Zeilen verteilt), wird unterstrichen, mit dem, was falsch ist. JSON Lines steht unter **Datei ▸ Neue Datei**, und ein
`jsonl`-Fence in Markdown wird ebenfalls eingefärbt. Die Vorschau steht unter
[Intelligente Dateivorschauen](/docs/previews#structured-data-and-api-docs).

Die Statusleiste und das Fenster Probleme schreiben den Namen jeder Sprache so, wie er
üblicherweise geschrieben wird: XML, JSON, YAML, HTML, CSS, SQL, TOML, C++, C#, GraphQL,
PowerShell und Nur Text für eine Datei ohne Sprache.

HTML-Vorlagen verwenden die HTML-Grammatik: Jinja-, Nunjucks-, Twig-, Liquid-, Mustache-,
ERB- und EJS-Dateien öffnen sich als **HTML Template** und `.hbs`- / `.handlebars`-Dateien
als **Handlebars**, mit der HTML-Tag-Bearbeitung, dem Falten und der Struktur von Editora. Eine
Vorlage, die nach der Datei benannt ist, die sie erzeugt (`nginx.conf.j2`, `config.yml.erb`),
öffnet sich in der Sprache dieser Datei. Siehe [HTML](/docs/html#opening-html-files).

Viele dieser Sprachen haben eine eigene Seite, mit ihrem Sprachserver,
Ausführen, Tests und Debuggen: [Java](/docs/java), [Kotlin](/docs/kotlin),
[Groovy](/docs/groovy), [Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[Go](/docs/go), [Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[Dart](/docs/dart), [Lua](/docs/lua), [Shell & Bash](/docs/shell),
[PowerShell](/docs/powershell), [HTML](/docs/html), [CSS & JSON](/docs/html-css-json),
[XML & pom.xml](/docs/xml), [Markdown](/docs/markdown) und
[Typst](/docs/typst). YAML, TOML, Dockerfile, SQL, Terraform und Astro haben ebenfalls einen
Sprachserver, beschrieben unter
[Server ohne eigene Seite](/docs/lsp#servers-without-a-page-of-their-own).

Astro-Dateien verwenden die offizielle Astro-TextMate-Grammatik, einschließlich gemischter
Frontmatter-, HTML- und CSS-Bereiche. Dieselbe Sprachintegration liefert
Struktur-Symbole und kann sich für Code-Intelligenz mit `astro-ls` verbinden.

Falten, Kommentarsyntax und Regeln für automatisches Einrücken sind pro Sprache zusammen mit
der Grammatik eingerichtet. Viele Dotfiles ohne Endung und benannte Konfigurationsdateien (z. B.
`.editorconfig`, `.gitignore` und andere `.*ignore`-Dateien) werden am Namen erkannt, sodass
auch sie hervorgehoben werden (und den passenden Sprachserver bekommen, wenn er aktiviert ist).

### Eigene Sprachen

Eine Sprache, die Editora nicht mitliefert, lässt sich mit einer TextMate-Grammatik hinzufügen, den
`.tmLanguage.json`-Dateien, die VS Code, Sublime Text und shiki verwenden. Legen Sie die Grammatik in
den Ordner `grammars` des [Konfigurationsordners](/docs/configuration#config-directory).
Eine Grammatik, die ihre Endungen in ihren eigenen `fileTypes` aufführt, ist schon so eine Sprache:
Ihre Dateien öffnen sich darin, und sie steht in der Sprachauswahl der Statusleiste.

Für mehr führen Sie **Sprachen: Eigene Sprachen bearbeiten**
(`languages.editUserLanguages`) aus. Es öffnet `languages.json`, beim ersten Mal mit einem
kommentierten Beispiel angelegt:

```jsonc
{
  "languages": [
    {
      "id": "zig",
      "name": "Zig",
      "grammar": "grammars/zig.tmLanguage.json",
      "extensions": ["zig", "zon"],
      "fileNames": [],
      "lineComment": "//",
      "blockComment": ["/*", "*/"],
      "indentation": "braces"
    },
    { "id": "groovy", "fileNames": ["Jenkinsfile"] }
  ]
}
```

- `id` ist kleingeschrieben. Es ist die Sprache, die ein
  [eigener Sprachserver](/docs/lsp#language-servers-of-your-own) nennt,
  und sie darf keine von Editora sein.
- `extensions` und `fileNames` sind die Dateien, die sich in der Sprache öffnen. Ihre haben Vorrang
  vor denen von Editora, sodass `"extensions": ["conf"]` bei einer nginx-Grammatik `.conf`-Dateien
  von INI zu ihr verschiebt.
- `lineComment` und `blockComment` sind das, was **Kommentar umschalten** schreibt.
- `indentation` ist `braces` (die Voreinstellung: Enter rückt nach `{` ein, und Blöcke
  lassen sich an ihren Klammern einklappen), `indent` (Enter behält die Einrückung der Zeile, und eine
  Zeile klappt die darunter eingerückten Zeilen ein) oder `none`.
- Ein Eintrag ohne `grammar` fügt nur Namen zu einer Sprache hinzu, die eine hat, einer von Editora
  oder einer eigenen: Der zweite Eintrag oben öffnet eine `Jenkinsfile` als Groovy.

Einstellungen → LSP listet Ihre Sprachen auf, mit **Bearbeiten…** zum Öffnen von `languages.json`.
Wenn Sie `languages.json` oder eine Grammatik im Ordner `grammars` in Editora speichern, werden
sie neu gelesen, und geöffnete Dateien übernehmen ihre neue Sprache; eine Datei, deren Sprache Sie
in der Statusleiste gewählt haben oder die ein Shebang oder eine Modeline genannt hat, behält sie.
**Sprachen: Eigene Sprachen
neu laden** (`languages.reloadUserLanguages`) tut dasselbe nach einer Änderung, die
anderswo gemacht wurde. Ein Eintrag, den Editora nicht verwenden kann, wird in der Statusleiste mit dem
Grund genannt. Eine Grammatik kann die eigenen Grammatiken von Editora über ihren Scope einbetten (`source.js`,
`text.html.basic`), aber keine ersetzen: Eine Grammatik, deren `scopeName`
einer von Editora ist, wird abgelehnt.

Ein [Plug-in](/docs/plugins#languages-and-language-servers) kann ebenfalls eine Sprache
mitbringen, in derselben Form. Ihre haben Vorrang: Eine eigene Sprache mit der ID eines Plug-ins
ersetzt die des Plug-ins, und eine Endung oder ein Dateiname, den Sie zuordnen, gehört Ihnen, während ein
eigener Eintrag ohne `grammar` Namen zur Sprache eines Plug-ins hinzufügen kann. Einstellungen
→ LSP listet die Sprachen eines Plug-ins zusammen mit Ihren auf, jeweils mit dem Namen des Plug-ins.

### Wenn der Dateiname nichts sagt

Eine Datei, deren Name keine Sprache angibt (ein Skript ohne Endung oder eine `.txt`-Datei),
entnimmt sie ihren eigenen ersten Zeilen:

- **Ein Shebang** in der ersten Zeile: `#!/bin/sh`, `#!/usr/bin/env bash`,
  `#!/usr/bin/env -S bash -e`, `#!/usr/bin/env -u NAME bash`, `#!/bin/busybox sh`,
  und dasselbe für zsh, dash, ksh, mksh, ash und Bats, ebenso Interpreter für Python (und
  PyPy), Node, Deno, Bun, Ruby, PHP, Lua, Groovy und PowerShell
  sowie `kotlin`, `scala`, `scala-cli` (`#!/usr/bin/env -S scala-cli shebang`),
  `clojure`, `clj` und `bb` von Babashka. Ein Versions- oder Build-Suffix wird ignoriert
  (`python3.12`, das Free-Threaded-`python3.14t` und `python3-dbg` sind Python),
  und `ipython`, `graalpy`, `micropython` und `pythonw` sind ebenfalls Python.
  Auch ein Python-Runner zählt: `#!/usr/bin/env -S uv run --script` (ein Skript
  mit Inline-Abhängigkeiten), `pipx run` sowie `poetry`, `pdm`, `hatch`, `rye` oder
  `pipenv`, die `python` ausführen. Ein `java`-Shebang zählt, wenn ein `--source N` darauf
  folgt (`#!/usr/bin/env -S java --source 25`).
- **Eine Modeline**, wenn es kein Shebang gibt, das Editora kennt: eine Vim-Modeline in den
  ersten oder letzten fünf Zeilen (`# vim: ft=sh`, `# vim: set filetype=bash :`) oder eine
  Emacs-Zeile in der ersten Zeile oder in der zweiten nach einem Shebang
  (`# -*- mode: sh -*-`, `# -*- sh -*-`).
- **Eine XML-Deklaration**, wenn keines davon eine Sprache nennt: Eine Datei, die
  mit `<?xml` beginnt (etwa ein `AndroidManifest`), ist XML. Eine `.txt`- oder `.text`-Datei
  wird auf diese Weise nie als XML gelesen.
- **Ein HTML-Anfang**, wenn keines davon eine Sprache nennt: Eine Datei, die
  mit `<!doctype html` oder einem `<html>`-Tag beginnt, in beliebiger Groß- und Kleinschreibung, nach eventuellen Leerzeilen
  und `<!-- -->`-Kommentaren, ist HTML (eine gespeicherte Seite, CGI-Ausgabe). Eine `.txt`-
  oder `.text`-Datei bleibt reiner Text.

Ein Shebang, das in eine neue Datei oder eine Datei ohne Endung getippt wird, wechselt die Sprache, sobald Sie
aufhören zu tippen. Eine Endung oder ein Name, der eine Sprache angibt, hat immer Vorrang vor beidem.

Um die Sprache selbst festzulegen, klicken Sie auf die Sprache in der Statusleiste oder führen Sie
**Puffer: Sprache festlegen…** (`buffer.setLanguage`) aus. Die Wahl gilt sofort für
alles, was von der Sprache abhängt: Hervorhebung, Kommentarsyntax, die
Statusleiste, das Dateityp-Symbol des Tabs, den [Sprachserver](/docs/lsp) und das
Ausführen ▶ für Skripte. Sie gilt, solange die Datei geöffnet bleibt.

### Java-Skripte

Die Seite [Java](/docs/java) behandelt den Java-Sprachserver, Projekte und
das Debuggen.

Eine Java-Datei ohne `.java`-Namen, etwa ein Shebang-Skript
`java --source 25` ohne Endung oder eine in der Statusleiste auf Java gesetzte Datei, wird
vom [Java-Sprachserver](/docs/lsp) bedient, wenn er eingerichtet ist, wie eine `.java`-Datei:
Vervollständigung, Hover, die Gliederung und Syntaxfehler.
Eine Vervollständigung, die einen Import hinzufügt, setzt ihn unter die `#!`-Zeile, sodass das Skript
weiterhin läuft. Der Server sieht das Skript für sich allein, außerhalb jedes Projekts, und
meldet daher Syntaxfehler, aber keine Typfehler, wie bei jeder `.java`-Datei außerhalb eines
Projekts. Das funktioniert für Skripte auf diesem Rechner, nicht für eines in einem
[entfernten Ordner](/docs/remote). Siehe [Ausführen & Debuggen](/docs/run-debug) zum Ausführen
und Debuggen eines solchen Skripts.

### Scala und Clojure

Die Seiten [Scala](/docs/scala) und [Clojure](/docs/clojure) behandeln ihre
Sprachserver, das Ausführen und das Debuggen.

**Scala**-Dateien sind `.scala`, Scala-CLI- und Ammonite-Skripte (`.sc`), sbt-Builds
(`.sbt`) und Mill-Builds (`.mill`). Die optionalen Klammern von Scala 3 werden verstanden:
Enter rückt nach einer Zeile ein, die einen Block öffnet (`class Shelf:`, `def f =`,
`case x =>`, `if … then`, `for … do`, `match`, `else`), und ein solcher Block wird
von seiner ersten Zeile bis zum Ende seiner Einrückung eingeklappt, durch seinen `end`-Marker hindurch, wenn
er einen hat. Scala-2-Code im Klammerstil wird an seinen Klammern eingeklappt, und ein `'symbol`-Literal
wird nicht als Beginn eines Strings gelesen.

**Clojure**-Dateien sind `.clj`, ClojureScript-`.cljs`, gemeinsame `.cljc` (und die
ältere `.cljx`), EDN-Daten (`.edn`, einschließlich `deps.edn` und `bb.edn`), Babashka-Skripte
(`.bb`) und die project.clj von Leiningen.

- Das Umschalten von Kommentaren verwendet `;;`.
- Enter und Tab rücken so ein, wie Clojure geschrieben wird: Die Argumente eines Aufrufs stehen
  unter seinem ersten Argument, der Rumpf einer Definitions- oder Bindungsform (`defn`,
  `let`, `when`, `ns`, `with-…` und Ähnliches) sitzt zwei Leerzeichen eingerückt, und die
  Elemente eines Vektors oder einer Map stehen nach der Klammer bündig. Tab setzt eine Zeile genau auf diese
  Einrückung und zieht eine zu tief eingerückte Zeile zurück.
- Jede Form, die sich über mehrere Zeilen erstreckt, lässt sich einklappen. Klammern in Strings, Kommentaren,
  Zeichenliteralen (`\(`) und regulären Ausdrücken (`#"…"`) werden übersprungen.
- Das Tippen von `'` oder einem Backtick fügt nur dieses Zeichen ein: Sie sind das Quote von
  Clojure, keine String-Begrenzer.
- Das Strukturfenster listet den Namespace und die `def`-, `defn`-,
  `defmacro`-, `defmulti`-, `deftest`-, `defprotocol`- und `defrecord`-Formen der obersten Ebene auf, mit dem
  Parametervektor einer Funktion neben ihrem Namen.

Beide Sprachen haben Snippets, Dateisymbole, [Zu Symbol springen](/docs/code-navigation)
ohne Sprachserver und Einträge im Menü **Neu ▸** des Projektbaums:
**Scala** und **Clojure** unter Sprachen, **Scala CLI** und **Babashka** unter
Skripte.

### Shell-Skripte

Die Seite [Shell & Bash](/docs/shell) behandelt den Bash-Server, ShellCheck sowie
das Ausführen und Debuggen von Skripten.

Diese Dateien öffnen sich als Shell-Skripte (bash, zsh, ksh und POSIX-sh teilen sich eine Grammatik):

- **Endungen:** `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command`, `.bats`,
  `.ebuild`, `.eclass` und Namen, die auf `.bashrc`, `.zshrc` oder `.profile` enden.
- **Startdateien** wie `.bashrc`, `.bash_profile`, `.bash_login`,
  `.bash_logout`, `.bash_aliases`, `.profile`, `.zshrc`, `.zshenv`, `.zprofile`,
  `.zlogin`, `.zlogout`, `.kshrc`, `.mkshrc`, `.xinitrc`, `.xprofile`,
  `.xsession`, `.bashrc.local` und `.zshrc.local`, dazu `.envrc` von direnv.
- **Systemkopien:** `/etc/profile`, `/etc/bashrc`, `/etc/bash.bashrc`,
  `/etc/zshrc` und die Dateien in `/etc/zsh/`.
- **Andere Namen:** die Build-Wrapper `mvnw` und `gradlew`, die Paketrezepte `PKGBUILD` und
  `APKBUILD` sowie bash-completion-Skripte (alles in einem
  `bash-completion/completions`- oder `bash_completion.d`-Ordner).
- Jede Datei mit einem Shell-Shebang oder einer Modeline, wie oben, oder einer
  `# shellcheck shell=bash`-Zeile (oder `sh`, `dash`, `ksh`, `zsh`) in ihren ersten
  20 Zeilen, etwa eine eingebundene `.inc`-Datei.

Die Shell-Grammatik ist die, die VS Code verwendet, mit eigenen Korrekturen von Editora. Befehle,
Schlüsselwörter, Variablen, Strings in Anführungszeichen, Here-Doc-Text und Kommentare werden eingefärbt; die
bloßen Argumente und Optionen eines Befehls sind reiner Text. Here-Docs enden an ihrem
Begrenzer in jeder Form (`<<EOF`, `<<-EOF`, `<<'EOF'`, `<<"EOF"`, `<<\EOF`),
`$(( … ))` wird als Arithmetik eingefärbt, die rechte Seite von `[[ … =~ … ]]` als
regulärer Ausdruck, und die `)`, die ein `case`-Muster beendet, wird von der
Einfärbung von Klammerpaaren nicht mitgezählt. zsh-Dateien verwenden dieselbe Grammatik, sodass reine zsh-Syntax
wie `${(k)map}` ungefärbt bleibt.

zsh-Startdateien (`.zshrc`, `.zprofile`, `/etc/zsh/zshenv` und Ähnliches) werden
nicht auf dem Bash-Sprachserver geöffnet: Nichts in ihnen sagt, dass sie zsh sind, also
würde er sie als bash prüfen und gültiges zsh als Fehler melden. `.zsh`-Skripte bleiben auf
dem Server. Siehe [Sprachserver](/docs/lsp) für den Bash-Server und
[Ausführen & Debuggen](/docs/run-debug) zum Ausführen von Skripten.

### Python

Die Seite [Python](/docs/python) behandelt Pyright, den Interpreter, das Ausführen und
das Debuggen.

`.py`-, `.pyw`- und `.pyi`-Dateien öffnen sich als Python, ebenso jede Datei mit einem
Python-Shebang oder einer Modeline (siehe oben). Die Grammatik deckt aktuelles Python ab:
f-Strings mit verschachtelten Anführungszeichen und Formatangaben (`f"{when:%Y-%m-%d}"`), t-Strings
(`t"Hi {name}"`), `match`- und `case`-Anweisungen (ein `match`, das als einfacher Name
oder Aufruf verwendet wird, bleibt ein Name), Typparameter (`def first[T](items: list[T])`,
`class Box[T]:`) und die `type`-Alias-Anweisung. Ein Name nach `def` oder `class`
wird als Deklaration eingefärbt, einschließlich `__init__` und einer Methode, die wie ein
Builtin heißt (`def open`), und Dekoratoren werden als Dekoratoren gelesen, von `@property` bis
zu jedem Ausdruck nach dem `@` (`@buttons[0].clicked.connect`).
Zahlenpräfixe und -suffixe (`0x`, `0b`, `3j`) gehören zur Zahl.

Manche Dateien öffnen sich als Python unter einem anderen Namen. Sie bekommen die Python-Grammatik,
`#`-Kommentare, Einrückung und Falten, aber kein Pyright und kein Ausführen:

- **Starlark** (Build-Dateien von Bazel, Buck und Tilt): `.bzl`- und `.star`-Dateien,
  `BUILD.bazel`, `WORKSPACE.bazel`, `MODULE.bazel`, `Tiltfile` sowie `BUILD`
  und `WORKSPACE` in Großbuchstaben geschrieben (ein kleingeschriebenes `build` bleibt der
  Shell überlassen).
- **Cython:** `.pyx`-, `.pxd`- und `.pxi`-Dateien.

SCons-Build-Skripte (`SConstruct`, `SConscript`) und eine Python-Startdatei
(`.pythonrc`, `.pythonstartup`) öffnen sich als Python selbst.

Ohne [Sprachserver](/docs/lsp) lassen sich Python-Dateien trotzdem nach Einrückung einklappen
und bekommen fixiertes Scrollen (siehe [Bearbeiten](/docs/editing#python)), das Werkzeugfenster
Struktur listet Klassen, Funktionen und Methoden nach Einrückung verschachtelt auf, und
[Zu Symbol im Projekt springen](/docs/code-navigation#go-to-symbol-in-project) findet
sie im ganzen Projekt. Struktur listet auch die Namen auf, die ein Modul oder ein Klassenrumpf
zuweist: einen Namen in Großbuchstaben als Konstante, andere Modulnamen als Variablen und
Namen im Klassenrumpf als Felder. Namen, die innerhalb einer Funktion oder eines Blocks zugewiesen werden, werden
ausgelassen. Die Zeile eines def trägt eine kleine Markierung für die Art des def, mit oder
ohne Server: `async`, `property`, `classmethod`, `staticmethod`,
`abstract`, `setter`, `deleter` oder `overload`, gelesen aus dem Schlüsselwort `async` und
den Dekoratoren darüber.

Die anderen Dateien eines Python-Projekts öffnen sich ebenfalls mit einem Format:

- **pip-Requirements:** `requirements.txt` und seine Varianten
  (`requirements-dev.txt`, `dev-requirements.txt`, `requirements.in`,
  `constraints.txt`, Dateien, die auf `.pip` enden, und jede `.txt`- oder `.in`-Datei in einem
  `requirements`-Ordner). Paketnamen, Extras, Versionsangaben,
  Umgebungsmarker, die Optionen `-r`, `-c` und `-e` und URLs werden eingefärbt,
  Kommentar umschalten verwendet `#`, und nur Kommentare werden auf Rechtschreibung geprüft.
- **TOML:** `Pipfile`, `poetry.lock`, `uv.lock` und `pdm.lock`.
- **JSON:** `Pipfile.lock` und Jupyter-Notebooks (`.ipynb`). Ein Notebook öffnet sich als
  sein JSON-Text, und seine Vorschau zeigt seine Zellen und Ausgaben; siehe
  [Jupyter-Notebooks](/docs/previews#jupyter-notebooks).

### JavaScript und TypeScript

Die Seite [JavaScript & TypeScript](/docs/javascript-typescript) behandelt den
TypeScript-Server, das Ausführen, Tests und das Debuggen.

`.js`-, `.mjs`- und `.cjs`-Dateien öffnen sich als JavaScript, `.jsx` als JSX, `.ts`,
`.mts` und `.cts` als TypeScript und `.tsx` als TSX. JavaScript, JSX und TSX
teilen sich eine Grammatik, sodass JSX-Markup auch in einer einfachen `.js`-Datei eingefärbt wird. VS-Code-Arbeitsbereichsdateien
(`.code-workspace`) und die Text-Lockdatei von Bun (`bun.lock`) öffnen sich
als JSON.

Ohne [Sprachserver](/docs/lsp):

- **Falten.** Geschweifte Klammern lassen sich in jeder JavaScript- und TypeScript-Datei einklappen. In
  JavaScript-, JSX- und TSX-Dateien lassen sich auch runde Klammern einklappen, die sich über Zeilen erstrecken (ein
  `return (` … `);`-Block oder ein umbrochener Aufruf), ebenso jedes JSX-Element,
  das über mehrere Zeilen geschrieben ist, vom öffnenden Tag bis zum schließenden Tag auf
  derselben Einrückung.
- **Struktur.** Das Strukturfenster listet Funktionen, Klassen und Methoden auf sowie
  Konstanten der obersten Ebene, deren Wert sich über Zeilen erstreckt, etwa `const routes = { … }`.
  Eine Zuweisung wie `module.exports.formatBytes = …` wird unter ihrem Namen aufgeführt.
- **Gehe zur Definition** löst einen Namen nach Gültigkeitsbereich auf. Ein
  Parameter, ein lokales `const`, `let` oder `var` (auch destrukturierte) oder eine
  `catch`-Bindung springt zu seiner Deklaration im umschließenden Bereich, und ein
  importierter Name springt zu seiner `import`-Zeile. Nur ein Name, den kein umschließender Bereich
  deklariert, fällt auf die Deklarationen der obersten Ebene der Datei und den
  [Symbolindex](/docs/code-navigation#go-to-definition-without-a-language-server) zurück.
- **Zugehörige Datei** verbindet eine TypeScript-Quelle mit dem daraus kompilierten JavaScript
  und ihrer Deklarationsdatei: `util.ts`, `util.js` und `util.d.ts` (sowie die
  Familien `.mts` / `.mjs` / `.d.mts` und `.cts` / `.cjs` / `.d.cts`). Eine `.tsx`-Datei
  bildet ein Paar mit der gleichnamigen `.jsx`. Siehe
  [Zugehörige Datei](/docs/code-navigation#go-to-related-file).
- **Bearbeiten.** Kommentar umschalten schreibt `{/* … */}` in JSX-Markup, und Enter nach
  einem öffnenden Tag rückt eine Ebene ein (siehe
  [Bearbeiten](/docs/editing#auto-indent)). Eine neue Datei rückt mit 2 Leerzeichen ein.
- **Rechtschreibprüfung** liest den Text zwischen JSX-Tags sowie Kommentare und
  Strings.

## Autovervollständigung

Die Vervollständigung erscheint beim Tippen, entprellt und abseits des kritischen Pfads. Die Java-Member-Vervollständigung
greift sofort nach `.`, während die Vervollständigung von Bezeichnern
nach einer kurzen Pause beginnt. Andere Wortvervollständigung greift nicht unterhalb eines Präfixes
von zwei Zeichen.

- **Code-Puffer** bekommen ein Popup, das Quellen zusammenführt und sortiert: Ergebnisse des Sprachservers
  (wenn [LSP](/docs/lsp) eingeschaltet ist), dann Snippets.
  Drücken Sie **Enter** oder **Tab** zum Übernehmen. Jeder Eintrag, den der Server sendet, wird aufgeführt
  (`os.` in Python listet alle Mitglieder des Moduls). Solange ein langsamer Server
  noch antwortet, zeigt das Popup nach einem Moment eine Zeile, die ihn nennt, etwa **Warte auf
  Pyright …**. Vollständige Ergebnislisten filtern lokal, und
  veraltete Serveranfragen werden abgebrochen, während Sie weitertippen. Das Übernehmen eines Snippets
  startet eine Tabstopp-Sitzung; das Übernehmen eines Java-LSP-Eintrags kann seinen Import
  nach weiterem Tippen gefahrlos hinzufügen, zusammen mit der Vervollständigung als eine Rückgängig-/Wiederholen-Aktion.
- **Prosa-Puffer** (reiner Text und Markdown) bekommen inline **Geistertext**, ein gedämpftes
  Suffix, das Sie mit **Tab** übernehmen.

Manuell auslösen mit `C-M-i` oder `M-/`. Die Vervollständigung greift auch bei den angekündigten
Auslösezeichen eines Sprachservers, sodass `<` in HTML oder `:` in CSS das
Popup öffnet. Im Popup bewegen **Up** / **Down** und `C-n` / `C-p` die Auswahl, und
**Esc** oder `C-g` schließt es.

Das Code-Popup ist im IntelliJ-Stil gehalten: Symbole pro Art (Klasse, Methode, Schlüsselwort,
Snippet und so weiter), die getroffenen Zeichen hervorgehoben, veraltete Einträge durchgestrichen
und ein **Dokumentations-Popup** neben der Liste. Das Dokumentations-Popup erscheint
automatisch und lässt sich mit `C-q` umschalten (*Bearbeiten: Vervollständigungsdokumentation umschalten*).
Es wird breiter, um eine lange Signatur aufzunehmen, und schmaler neben der Liste, wo der Bildschirm
knapp ist.

Die Schalter stehen unter **Einstellungen → Code-Vervollständigung**: ein Hauptschalter plus Schalter pro Quelle
für Wörter (Prosa), Snippets und Mermaid-Schlüsselwörter. Die Entsprechungen in der Palette sind
`view.toggleAutocomplete` und die Varianten pro Quelle.

## Rechtschreibprüfung

Falsch geschriebene Wörter bekommen eine rote Wellenlinie. Ein Rechtsklick bietet **Vorschläge** (einen
wählen, um zu ersetzen), **Zum Wörterbuch hinzufügen** oder **Für diese Sitzung ignorieren**. **Für diese Sitzung ignorieren** markiert
das Wort in keiner geöffneten Datei mehr, bis Editora geschlossen wird; **Zum Wörterbuch hinzufügen** behält
es dauerhaft.

![Eine Java-Datei, deren Kommentare und String falsch geschriebene, rot unterstrichene Wörter enthalten, während Bezeichner und Schlüsselwörter unberührt bleiben](/screenshots/docs/spell-check.png "Im Code prüft die Rechtschreibprüfung Kommentare und Strings, keine Bezeichner.")

Was geprüft wird, hängt vom Dateityp ab:

- **Reiner Text und Markdown** werden vollständig geprüft, abgesehen von Inline-Code und
  Link-Adressen; in Markdown werden außerdem umzäunte Codeblöcke, Front Matter, Link-Definitionen,
  HTML-Tags und Lint-Direktiven übersprungen, während Linktext
  und Alternativtext von Bildern geprüft werden.
- **HTML** (und HTML-Vorlagen): Geprüft werden der Text, den Besucher lesen, außerdem
  Kommentare und die Werte von `alt`, `title`, `placeholder`, `aria-label` und
  `aria-description`. Tags, andere Attribute und der Inhalt von
  `<script>`, `<style>`, `<pre>`, `<code>`, `<kbd>`, `<samp>` und `<var>` bleiben
  unberührt; der Rest einer Zeile, die ein Inline-`<script>` enthält, wird trotzdem
  geprüft. Template-Ausdrücke und -Tags (`{{ }}`, `{% %}`, `<% %>`) bleiben ebenfalls
  unberührt, auch in `title`- und `alt`-Werten, ebenso Tag-Namen,
  die in Kommentaren erwähnt werden. Siehe [HTML](/docs/html#spell-checking).
- **Typst**: Geprüft werden der Text des Dokuments und die Kommentare. Typst-Mathematik und
  Zeilen, die mit einer `#`-Anweisung beginnen, bleiben unberührt.
- **Quellcode**: Nur Kommentare und String-Literale werden geprüft, sodass Bezeichner
  nicht markiert werden. In Shell-Skripten werden die bloßen Argumente und Optionen eines Befehls
  (`pipefail`, Paketnamen, `-xzf`) nicht geprüft; Strings in Anführungszeichen, Here-Doc-Text
  und Kommentare schon. In Python wird das erste Wort eines String mit Präfix
  (`f"…"`, `rb'…'`) wie der Rest geprüft, ohne sein Präfix, und in einer pip-Requirements-Datei
  werden nur die Kommentare geprüft. In JavaScript, JSX und TSX
  wird auch der Text zwischen JSX-Tags geprüft.
- **Daten- und Konfigurationsformate** sind standardmäßig ausgeschaltet: JSON, JSON Lines, YAML, TOML, XML,
  CSV, INI, Properties, `.env`, Git- und SSH-Konfiguration, Systemkonfigurationsdateien,
  Logs und Diffs.

**Einstellungen → Rechtschreibung → Dateitypen** hat ein Kontrollkästchen pro Dateityp, und **Rechtschreibung:
Für diesen Dateityp umschalten** (`spell.toggleForLanguage`) schaltet den Typ der aktiven
Datei um. `view.toggleSpellCheck` schaltet die Prüfung überall ein oder aus.

### Befehle der Rechtschreibprüfung

Alles im Kontextmenü ist auch ein Befehl, sodass Sie eine
Datei mit der Tastatur durchgehen können.

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Nächster Rechtschreibfehler | `spell.nextMisspelling` | (Palette) |
| Vorheriger Rechtschreibfehler | `spell.previousMisspelling` | (Palette) |
| Das Wort am Cursor korrigieren | `spell.correctWord` | `M-S-4` (`M-$`) |
| Das Wort am Cursor zum Wörterbuch hinzufügen | `spell.addWord` | (Palette) |
| Das Wort am Cursor ignorieren | `spell.ignoreWord` | (Palette) |
| Das Wörterbuch der Datei festlegen | `spell.setLanguage` | (Palette) |
| Das persönliche Wörterbuch neu laden | `spell.reloadDictionary` | (Palette) |

**Wort am Cursor korrigieren** öffnet eine Liste von Vorschlägen zum Filtern und Auswählen.
Die anderen Tastenbelegungen belegen die Navigationstasten: In **CUA** gehen `F7` und `Shift+F7` zum
nächsten und vorherigen Rechtschreibfehler; in **Sublime Text** schaltet `F6` die Rechtschreibprüfung um,
und `Ctrl+F6` / `Ctrl+Shift+F6` gehen zum nächsten und vorherigen Rechtschreibfehler.

### Wörterbücher

Die Rechtschreibprüfung verwendet die reine Java-Engine **Hunspell** von Apache Lucene, ohne native
Abhängigkeit. Englisch (USA und UK), Spanisch (Spanien und Mexiko) und Französisch werden mit
der App geliefert. Das Standardwörterbuch wird unter **Einstellungen → Rechtschreibung** festgelegt. Die Statusleiste
zeigt das Wörterbuch, mit dem die aktive Datei geprüft wird; klicken Sie darauf oder führen Sie
**Rechtschreibung: Sprache festlegen…** aus, um der Datei ein anderes zu geben. Die Auswahl listet
die Sprachen nach Namen auf, markiert die aktuelle und hat einen Eintrag, der die
Datei auf die Voreinstellung zurücksetzt.

Wörter, die Sie hinzufügen, stehen in `dictionary.txt` in Ihrem Konfigurationsordner. **Einstellungen → Rechtschreibung**
hat einen Editor für die Liste (`spell.manageDictionary`) und einen Schalter, der
das persönliche Wörterbuch ausschaltet. Nachdem Sie `dictionary.txt` außerhalb der
Einstellungen bearbeitet haben, führen Sie **Rechtschreibung: Persönliches Wörterbuch neu laden** aus.

Ein mitgeliefertes **technisches Wörterbuch** (`config`, `async`, `middleware`,
`kubernetes` und Ähnliches, dazu gängige Python-Wörter wie `kwargs`,
`asyncio`, `argparse` und `noqa`) verhindert, dass codenahe Wörter
in irgendeiner Sprache markiert werden; schalten Sie es in den Einstellungen oder mit `view.toggleTechnicalDictionary` um.
Seine über 2.000 Begriffe decken Git ab (`worktree`, `unstaged`, `rebasing`), Editor- und
UI-Wörter (`submenu`, `breakpoint`, `monospace`), Shell-Werkzeuge (`ripgrep`, `fzf`),
Unix und C (`inode`, `glibc`, `malloc`), Kryptografie, Schriften und Grafik
(`harfbuzz`, `grayscale`), die Java-Toolchain (`jlink`, `jpackage`), Sprachserver,
Web-, DevOps- und KI-Namen, die Formen auf -ed und -ing der aufgeführten Wörter
(`deserialized`, `symlinking`) und britische Schreibweisen (`tokenised`). Es lässt
kurze Wörter weg, die ein Tippfehler ergeben könnte, etwa „nat“ für „not“ oder „elt“ für „let“.

Der englische Possessiv eines Worts wird akzeptiert, wenn das Wort selbst akzeptiert wird: „someone else's“ und
„another's“ gehen durch, weil das Wörterbuch „else“ und „another“ kennt. Ein Wort in
Ihrem persönlichen Wörterbuch oder im technischen Wörterbuch akzeptiert auch seinen Plural
(`configs`, `regexes`); tragen Sie also nur die Grundform ein.
