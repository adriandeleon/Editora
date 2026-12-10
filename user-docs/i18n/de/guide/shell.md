---
title: Shell & Bash
description: "Der Bash-Sprachserver, ShellCheck und shfmt, Shell-Skripte ausführen und Bash debuggen."
source: b5d240838eca
---

Shell-Skripte bekommen ihre Code-Intelligenz von `bash-language-server` mit ShellCheck und shfmt, laufen aus der Randspalte, und Bash-Skripte werden mit bashdb debuggt. Was alle Sprachen gemeinsam haben, steht auf den Seiten [Sprachserver](/docs/lsp), [Ausführen](/docs/run-debug) und [Debuggen](/docs/debugging).

## Sprachserver

Shell-Skripte verwenden **bash-language-server** (`bash-language-server start`).
Er bedient Dateien mit `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command` und `.bats`,
Shell-Dotfiles wie `.bashrc` und `.profile`, Dateien, deren Shebang
eine Shell nennt, und jede Datei mit einer Zeile `# shellcheck shell=bash` (oder `sh`, `dash`,
`ksh`) nahe am Anfang, etwa eine eingebundene `.inc`-Datei. Ein `PKGBUILD` ist ebenfalls
ein Shell-Skript; seine `pkgname`, `pkgver` und anderen makepkg-Variablen werden nicht
als unbenutzt (SC2034) oder nicht gesetzt (SC2154) gemeldet.

Sind die Sprachserver aus (Einstellungen → LSP), fragt das erste Shell-Skript, das ein Fenster
öffnet, **Code-Intelligenz für Shell-Skripte einschalten?** mit **Einschalten** und
**Jetzt nicht**, einmal pro Fenster, wie das [Angebot für Python](/docs/python#language-server).

zsh-Startdateien (`.zshrc`, `.zshenv`, `.zprofile`, `.zlogin`, `.zlogout`)
werden nicht auf dem Bash-Server geöffnet. ShellCheck hat keinen zsh-Modus und würde
Fehler in gültigem zsh melden, daher bekommen diese Dateien Hervorhebung und Faltung, aber keinen
Sprachserver. Ein zsh-Skript (eine `.zsh`-Datei, ein zsh-Shebang oder eine
Zeile `# shellcheck shell=zsh`) bleibt für Vervollständigung, Hover und
Symbole auf dem Server, aber nichts prüft es: Der Fehler „only supports sh/bash“ von ShellCheck wird
ausgeblendet, und der Problemzähler sagt **Nicht geprüft: ShellCheck hat keinen zsh-Modus**.

Skripte außerhalb jedes Git-Repositorys (in `~/bin`, `/etc` oder einem losen Ordner)
teilen sich einen Bash-Server pro Fenster, der keine anderen Skripte im
Hintergrund liest.

### Den Bash-Server installieren

**Installieren** im Banner, unter Einstellungen → LSP oder in Doctor installiert
bash-language-server **5.8.1** mit npm, die Version, mit der Editora getestet ist,
zusammen mit ShellCheck und shfmt, wenn sie fehlen. Er braucht **Node.js
20 oder neuer**; mit einem älteren Node.js bricht die Installation ab und sagt, welche Version
sie gefunden hat. Die Zeile **Bash / Shell** in Doctor zeigt die installierte Version und warnt
mit **Aktualisieren…**, wenn sie älter als 5.7 ist. Ein Bash-Befehl, den Sie in den Einstellungen gesetzt haben
und der nicht gefunden wird, bekommt ein Banner, das die Einstellungen öffnet, statt zu installieren.

bash-language-server ist ein Node.js-Programm. Startet Editora dort, wo `node`
nicht im `PATH` liegt (von einem Desktop-Starter aus, ohne die Einrichtung von nvm), kann der Server
nicht starten: Doctor sagt, dass der Server Node.js braucht, und seine Schaltfläche **Sprachserver
neu starten** versucht es erneut, sobald das behoben ist.

### ShellCheck und shfmt

Der Bash-Server findet Probleme mit **ShellCheck** und formatiert mit **shfmt**.
Ohne ShellCheck bekommt ein Skript keine Diagnosen; ohne shfmt ändert **Dokument
formatieren** nichts. Editora zeigt, ob beide vorhanden sind:

- Die Karte **Bash / Shell** unter **Einstellungen → LSP** hat für jedes ein Befehlsfeld und eine
  Zeile „Erkannt“, zum Beispiel *ShellCheck: gefunden (/usr/bin/shellcheck)*
  oder *shfmt: nicht gefunden*.
- [Doctor](/docs/doctor) hat eine Zeile **ShellCheck** und eine Zeile **shfmt**
  unter dem Server Bash / Shell.
- Wird ein Skript geöffnet, während der Server installiert ist, ShellCheck oder shfmt aber nicht,
  erscheint ein Banner, das sagt, was fehlt (*ShellCheck und shfmt sind nicht
  installiert — Shell-Skripte erhalten weder Probleme noch Formatierung.*), mit **Installieren**
  und **Jetzt nicht**. Jetzt nicht gilt für das Fenster. Dokument formatieren ohne shfmt
  sagt, dass shfmt nicht gefunden wurde.

Um sie zu installieren, verwenden Sie die Schaltfläche **Installieren…** neben einer der beiden Zeilen in den Einstellungen,
die Schaltfläche Installieren… in Doctor oder **Installieren: ShellCheck und shfmt**
(`install.shellTools`) in der Palette, was installiert, was jeweils fehlt.
Editora lädt die offizielle Version für Ihr System herunter (ShellCheck 0.11.0 und
shfmt 3.14.1, für Linux x64 und arm64, macOS Intel und Apple Silicon sowie
Windows x64). Es prüft jeden Download gegen einen in Editora eingebauten SHA-256-Hash
und lehnt einen ab, der nicht passt, sodass nichts aus einer
veränderten oder beschädigten Datei installiert wird. Die Programme kommen nach `plugins/tools` in Ihrem
Konfigurationsordner.

Die Felder **ShellCheck-Befehl** und **shfmt-Befehl** auf der Bash-Karte wählen,
welche Kopie der Server ausführt. Leer verwenden sie die Kopie, die Editora installiert hat,
sonst das Programm dieses Namens in Ihrem `PATH`. Ein Pfad, den Sie eingeben, hat immer Vorrang.
Auf einem [Remote-Host](/docs/lsp#language-servers-on-a-remote-host), in einem Container und in
WSL sind ShellCheck und shfmt die, die der `PATH` auf jener Seite findet.

![shelf.sh mit unterstrichenen ShellCheck-Befunden und das Fenster Probleme mit drei davon samt ihren Codes: item appears unused (SC2034), missing_variable is referenced but not assigned (SC2154) und Double quote to prevent globbing and word splitting (SC2086)](/screenshots/docs/shell-shellcheck.png "ShellCheck-Befunde vom Bash-Server, im Skript unterstrichen und in Probleme aufgeführt.")

### Optionen des Bash-Servers

Die Karte Bash / Shell enthält auch die eigenen Einstellungen des Servers:

| Einstellung | Was sie tut |
| --- | --- |
| Mit ShellCheck prüfen | Standardmäßig an. Aus: Skripte bekommen keine ShellCheck-Probleme, und Editora meldet nicht mehr, dass ShellCheck fehlt; Vervollständigung, Hover und Navigation funktionieren weiter |
| Mit shfmt formatieren | Standardmäßig an. Aus: Dokument formatieren lässt Skripte, wie sie sind, und Editora meldet nicht mehr, dass shfmt fehlt |
| ShellCheck-Argumente | Wird jedem ShellCheck-Lauf angehängt, zum Beispiel `--severity=warning`, um Notizen und Stilhinweise auszublenden, oder `--exclude=SC2034`. Setzen Sie ein Argument mit Leerzeichen in Anführungszeichen. Eingebundenen Dateien wird bereits gefolgt, daher ist `-x` nicht nötig |
| source-Zeilen erklären, denen der Server nicht folgen kann | Standardmäßig an. Eine `source`-Zeile mit berechnetem Pfad, etwa `source "$(dirname "$0")/lib.sh"` oder `source "${BASH_SOURCE%/*}/lib.sh"`, bekommt einen Hinweis. Fügen Sie `# shellcheck source=lib.sh` darüber ein, dann erreichen Gehe zur Definition, Hover und Vervollständigung diese Datei |
| shfmt-Dialekt | Die Shell-Syntax, mit der Dokument formatieren liest: Automatisch (aus der Shebang-Zeile), Bash, POSIX sh, mksh oder Bats |
| case-Zweige einrücken, && und \|\| an den Zeilenanfang setzen, Öffnende Klammer einer Funktion in eine eigene Zeile, Leerzeichen nach Umleitungen, Code beim Formatieren vereinfachen, Spaltenausrichtung beibehalten | Die Stilschalter von shfmt, alle standardmäßig aus |
| shfmt-Optionen aus .editorconfig ignorieren | Setzt eine `.editorconfig` **irgendeine** shfmt-Eigenschaft (etwa `switch_case_indent`), werden alle Optionen oben, der Dialekt eingeschlossen, für diese Datei ignoriert, es sei denn, dies ist an |
| Im Hintergrund gelesene Skripte | Wie viele Skripte des Arbeitsbereichs der Server für Zu Symbol springen und dateiübergreifende Vervollständigung liest (standardmäßig 500; 0 schaltet es ab) |
| Symbole aus allen Skripten des Arbeitsbereichs | Funktionen und Variablen aus allen Skripten vervollständigen, finden und umbenennen, nicht nur aus eingebundenen |
| explainshell-Server | Die Adresse eines [explainshell](https://github.com/idank/explainshell)-Servers für Hover-Hilfe zu den Optionen eines Befehls. Hover sendet ihm die **ganze Befehlszeile** unter dem Cursor, samt eventuell darin enthaltener Passwörter oder Tokens. Verwenden Sie `https://`; unverschlüsseltes `http://` wird nur für diesen Rechner akzeptiert (`localhost`). Ein Hover, der länger als 5 Sekunden wartet, gibt auf mit *explainshell hat nicht geantwortet*. Leer (der Standard) schaltet es ab |

Ein Projekt kann dieselben Optionen für alle setzen, die es öffnen, mit einem `bashIde`-Objekt
in seiner `.editora/settings.json` (siehe
[Überschreibungen pro Projekt](/docs/lsp#per-project-overrides)). Es verwendet die eigenen
Schlüsselnamen des Servers, dieselben, die die Erweiterung Bash IDE von VS Code verwendet:

```json
{
  "bashIde": {
    "shellcheckArguments": ["--severity=warning"],
    "backgroundAnalysisMaxFiles": 2000,
    "globPattern": "**/*@(.sh|.bash|.inc)",
    "shfmt": { "caseIndent": true, "languageDialect": "bash" }
  }
}
```

Die Schlüssel sind `shellcheckPath`, `shellcheckArguments` (eine Zeichenkette oder eine Liste),
`explainshellEndpoint`, `backgroundAnalysisMaxFiles`,
`includeAllWorkspaceSymbols`, `enableSourceErrorDiagnostics`, `globPattern`,
`logLevel`, `shellcheckExternalSources`, `backgroundAnalysisIgnore` und ein
`shfmt`-Objekt mit `path`, `languageDialect`, `simplifyCode`,
`binaryNextLine`, `caseIndent`, `funcNextLine`, `spaceRedirects`,
`keepPadding`, `ignoreEditorconfig` und `additionalArguments`.
`shellcheckExternalSources` und `backgroundAnalysisIgnore` brauchen
bash-language-server 5.7 oder neuer. Ein Schlüssel, den das Projekt weglässt, behält Ihre eigene
Einstellung, und ein Wert vom falschen Typ wird ignoriert. `"shellcheckPath": ""` oder
`"shfmt": {"path": ""}` schaltet dieses Werkzeug für das Projekt ab.

Das `bashIde` eines Projekts gilt nur für die Skripte in diesem Projekt. Ein Skript
aus einem anderen Ordner, das im selben Fenster geöffnet ist, behält Ihre eigenen Einstellungen. Der
ShellCheck-Pfad, der shfmt-Pfad, der explainshell-Server und jeder Schlüssel, den Editora
nicht kennt, nennen ein Programm, das ausgeführt wird, oder einen Ort, an den Ihr Code gesendet wird, daher
gelten sie nur in einem vertrauenswürdigen Ordner, wie die Server-Befehle eines Projekts; die anderen
Schlüssel gelten immer. Überschreibt ein Projekt Optionen, sagt die Karte Bash / Shell,
welche.

### Formatieren, Umbenennen und Referenzen suchen in Skripten

- **Dokument formatieren** sagt, warum shfmt ein Skript nicht formatieren konnte, mit der Zeile:
  *Formatieren nicht möglich: Zeile 5: `for` statement must end with `done`*. Ein
  `#!/bin/sh`-Skript, das Arrays oder `[[ ]]` verwendet, wird als POSIX sh gelesen, und die
  Meldung schlägt vor, den Shebang auf bash zu ändern oder den shfmt-Dialekt zu setzen.
  Der Server kann keine Auswahl formatieren, daher formatiert Auswahl formatieren die ganze
  Datei und sagt das.
- **Umbenennen** funktioniert bei Ihren Funktionen und Variablen, über die Dateien hinweg, die
  einander einbinden. Bei einem Befehl wie `echo`, `cd` oder `ls` wird es abgelehnt:
  *echo ist ein Befehl, keine Funktion oder Variable aus Ihren Skripten*. Der
  neue Name muss ein gültiger Shell-Name sein; ein Funktionsname darf auch `-`,
  `.` und `:` enthalten.
- **Referenzen suchen** auf einem Aufruf listet jeden Aufruf, den, auf dem Sie stehen, eingeschlossen,
  und lässt die Definition weg.
- **Schnellkorrekturen** sagen, was sie tun: *Fix SC2006: Use $(...) notation instead of
  legacy backticks*. *Disable SC2086 for this command* fügt eine Zeile
  `# shellcheck disable=SC2086` über dem Befehl ein (bash-language-server 5.8
  bietet es auch für die ganze Datei an); diese Unterdrückungen stehen unter
  **Unterdrücken**, nach den Korrekturen.
- **Vervollständigung** listet zuerst Schlüsselwörter und Snippets, dann die Funktionen
  und Variablen Ihres Skripts, dann Builtins und Befehle, jeweils beschriftet. Nach `$`
  oder `${` bietet sie nur Variablen an.
- Eine Bibliothek, die Sie mit `source` einbinden und die sich auf der Festplatte ändert (ein `git pull`, ein anderer Editor), wird
  erneut gelesen, sodass Gehe zur Definition und Vervollständigung ihr ohne Neustart folgen.

Positionen in einer Zeile mit Emoji oder anderen Zeichen außerhalb der Basic
Multilingual Plane stimmen: Editora rechnet die Spalten von ShellCheck um.

bash-language-server kann `source` nicht in einen Ordner folgen, dessen Pfad
ein Leerzeichen oder ein anderes Zeichen enthält, das in einer URL maskiert werden muss (`My Scripts`,
`Proyectos 2026`). Dateiübergreifendes Gehe zur Definition, Hover und Vervollständigung funktionieren
für Skripte dort nicht; Diagnosen und alles innerhalb einer Datei schon.

### Wo ShellCheck .shellcheckrc findet

ShellCheck sucht eine Datei `.shellcheckrc` im Arbeitsbereichsstamm des Servers (dem
Projekt- oder Repository-Ordner) und in den Ordnern darüber. Skripte außerhalb jedes
Repositorys teilen sich einen Server, dessen Stamm im Konfigurationsordner von Editora liegt, daher wird eine
`.shellcheckrc` neben einem solchen Skript nicht gelesen; verwenden Sie `# shellcheck`-Direktiven
im Skript oder eine `~/.shellcheckrc`. Eine `.shellcheckrc` in einem Unterordner des Projekts wird nicht
gelesen, weil der Server ShellCheck den Text des Skripts übergibt statt seines
Pfads. Legen Sie gemeinsame Einstellungen in die
`.shellcheckrc` im Stamm, und verwenden Sie `# shellcheck disable=SC2086` (oder andere
`# shellcheck`-Direktiven) im Skript selbst für alles, was für einen
Ordner oder eine Datei gilt.

## Ausführen

<a id="running-scripts"></a>Ein Shell-Skript läuft unter dem Interpreter, den sein **Shebang** nennt, so wie `./script`
in einem Terminal, mit den Optionen des Shebangs:

| Erste Zeile | Führt aus |
| --- | --- |
| `#!/bin/bash -eu` | `/bin/bash -eu script` |
| `#!/usr/bin/env -S bash -e` | `bash -e script` |
| `#!/bin/sh` | `/bin/sh script` |
| `#!/usr/bin/env zsh` | `zsh script` |
| `#!/usr/bin/env python3` | `python3 script` |
| keine | `bash script`, oder `zsh` für eine `.zsh`-Datei |

Die `env`-Formen werden so gelesen, wie `env` sie liest: `env -u NAME` führt das Skript
aus, ohne dass `NAME` gesetzt ist, und `env -C DIR` führt es in diesem Ordner aus (Ausführen meldet einen
Ordner, der nicht existiert). `#!/bin/busybox sh` startet die Shell von busybox. Existiert ein
Interpreterpfad aus dem Shebang auf diesem Rechner nicht, verwendet Ausführen stattdessen den
gleichnamigen Befehl in Ihrem `PATH`. Eine
[Ausführungskonfiguration](/docs/run-debug#run-configurations) kann ihren eigenen Interpreter setzen.

Ein Shell-Lauf bekommt `TERM=xterm-256color`, sodass Skripte, die `tput` nach Farben fragen,
sie bekommen. Stellt ein bash-Skript eine Frage mit `read -p "Name: "`, erscheint die
Eingabeaufforderung in der Konsole, obwohl bash solche Aufforderungen nur in einem
Terminal ausgibt; tippen Sie die Antwort in das Eingabefeld.

Hat das Skript Windows-Zeilenenden (CRLF) oder beginnt es mit einer Byte-Order-Mark,
warnt Ausführen zuerst, weil bash dann mit Fehlern scheitert, die die Ursache nie
nennen. **Umwandeln und ausführen** speichert die Datei mit LF-Zeilenenden (und UTF-8
ohne Byte-Order-Mark) und führt sie aus; **Trotzdem ausführen** führt sie aus, wie sie ist. Verlangt
`.editorconfig` CRLF für die Datei, wird nur Trotzdem ausführen angeboten.

Unter **Windows** kommen `bash` und `sh` aus **Git Bash**: dem neben der
`git.exe` in Ihrem `PATH`, dann einer Standardinstallation von Git for Windows, dann jedem anderen
`bash` in Ihrem `PATH` (MSYS2, Cygwin). Der WSL-Starter in `System32` wird nie
verwendet, weil er keinen Windows-Pfad öffnen kann. Zeilen, die in die Konsole getippt werden,
erreichen das Skript mit Unix-Zeilenenden.

Ein Bash-Skript lässt sich auch debuggen: siehe [Bash debuggen](#debugging). Ein
Skript einer anderen Shell, etwa zsh oder fish, nicht; verwenden Sie
[Mit Ablaufverfolgung ausführen](/docs/run-debug#run-with-trace), um jede Zeile zu sehen, während sie läuft.

## Debuggen

Ein Bash-Skript wird mit bashdb debuggt, über Bash Debug (vscode-bash-debug),
den Adapter der Erweiterung Bash Debug von VS Code. **Debuggen: Starten / Fortsetzen**
(`debug.start`: `C-c C-d d` in der Emacs-Tastaturbelegung, F5 in den Tastaturbelegungen VS Code, CUA und
Sublime Text, Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) oder **Datei debuggen** führt das Skript unter dem bashdb aus, das
Bash Debug mitliefert, im Ordner des Skripts, mit den Argumenten, die mit **Datei: Mit Argumenten
ausführen…** gesetzt wurden, und läuft bis zu Ihrem ersten Haltepunkt. Überspringen, Hineinspringen und
Heraustreten gehen Zeile für Zeile, und die Ausgabe des Skripts erreicht die Debug-Konsole.

Ein Skript wird debuggt, wenn sein Shebang `bash` oder `sh` nennt oder wenn es keinen
Shebang hat. Ein Skript einer anderen Shell, etwa eine `.zsh`- oder `.fish`-Datei oder ein
`#!/usr/bin/env zsh`-Skript, nicht: Debuggen sagt das und verweist auf
[Mit Ablaufverfolgung ausführen](/docs/run-debug#run-with-trace). Eine Shell-[Ausführungskonfiguration](/docs/run-debug#run-configurations)
lässt sich ebenfalls nicht debuggen; öffnen Sie ihr
Skript und debuggen Sie das.

Variablen listet nur, was bashdb liefert, etwa `$PWD` und `$?`. Lesen Sie eine
Variable in einer [Überwachung](/docs/debugging-values#watches), in der Debug-Konsole oder per Hover: `total`,
`$total` und `${total}` liefern alle ihren Wert. Bash hat keine Ausnahmen, daher gibt es
keine Ausnahme-Haltepunkte. Eine `bashdb`-Konfiguration in [launch.json](/docs/debugging-sessions#launchjson-configurations)
startet ein Skript so wie VS Code; Bash Debug kann sich nicht
an ein Skript anhängen, das bereits läuft.

Bash Debug läuft auf Node.js und verwendet `bash`, `cat`, `mkfifo` und `pkill`
aus Ihrem `PATH`. Editora findet Bash Debug
so, wie es auf der Karte **Bash (bashdb)** unter **Einstellungen → Debuggen** gesetzt ist (seine
`bashDebug.js`), sonst in seiner eigenen Installation, sonst in der Erweiterung Bash Debug von VS Code
(`rogalmic.bash-debug`). **Installieren…** auf der Karte lädt Bash Debug
0.3.9 von Open VSX herunter, mit eigenem bashdb; Bash selbst wird von
Editora nicht installiert.
