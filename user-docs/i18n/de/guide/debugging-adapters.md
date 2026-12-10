---
title: Debug-Adapter & Remote-Debugging
description: "Den Debug-Adapter jeder Sprache installieren, einen eigenen Debugger hinzufügen und auf einem entfernten Host, in einem Container oder in WSL debuggen."
source: d94fc307fdb8
---

Teil von [Debuggen](/docs/debugging): Dort wird eine Sitzung gestartet, das Debug-Fenster beschrieben und jeder Debugger-Befehl aufgelistet.

Woher jeder Debugger kommt, wie Sie einen eigenen hinzufügen und wie Sie ein
Programm auf einem anderen Rechner, in einem Container oder in WSL debuggen.

## Adapter installieren

Die Adapter sind nicht enthalten. Die Karten der meisten Sprachen unter **Einstellungen → Debuggen**
haben eine Schaltfläche **Installieren…**, die das Fehlende in Ihren Konfigurationsordner herunterlädt:
für Java und Python den Adapter zusammen mit seinem Sprachserver. Dieselben
Installationen gibt es als drei Befehle der Befehlspalette:

| Befehl | Installiert | Benötigt |
| --- | --- | --- |
| **Installieren: Java-Sprachunterstützung** (`install.javaSupport`) | jdtls und das java-debug-Plug-in von Microsoft | `tar` und ein JDK, um `jdtls` auszuführen |
| **Installieren: Python-Sprachunterstützung (Pyright, debugpy)** (`install.pythonSupport`) | Pyright und debugpy | Python mit `pip` für debugpy; Node.js mit `npm` für Pyright |
| **Installieren: TypeScript-/JavaScript-Sprachunterstützung (Node.js)** (`install.jsSupport`) | `typescript-language-server` 5.3.0 mit TypeScript 5.9.3 und vscode-js-debug v1.117.0 | Node.js mit `npm` sowie `tar` |

Die Karten Java und Python auf der Seite **Einstellungen → Debuggen** haben dieselbe
Schaltfläche **Installieren…**; **Installieren…** auf der Karte JavaScript installiert nur
vscode-js-debug. **Installieren…** auf der Karte **Go (Delve)** führt `go install` für
Delve aus, das der Karte **Rust, C und C++ (CodeLLDB)** lädt CodeLLDB herunter, das der Karte **C#
(netcoredbg)** lädt netcoredbg herunter, das der Karte **Ruby (rdbg)** führt
`gem install` für das Gem debug aus, das der Karte **PHP (Xdebug)** lädt PHP
Debug herunter, das der Karte **Bash (bashdb)** lädt Bash Debug mit einem eigenen bashdb herunter, das der Karte
**Lua (local-lua-debugger)** lädt Local Lua Debugger herunter, das der Karte
**Firefox (vscode-firefox-debug)** lädt vscode-firefox-debug herunter, und
das der Karte **Elixir (ElixirLS)** lädt ElixirLS herunter. Der Debugger von Dart kommt mit
dem Dart SDK, und den von PowerShell (PowerShell Editor Services) installieren Sie
selbst, daher haben diese beiden Karten kein Installieren…. Siehe
[Go debuggen](/docs/go#debugging), [Rust debuggen](/docs/rust#debugging),
[C# debuggen](/docs/csharp#debugging), [Ruby debuggen](/docs/ruby#debugging),
[PHP debuggen](/docs/php#debugging), [Bash debuggen](/docs/shell#debugging),
[Lua debuggen](/docs/lua#debugging), [Dart debuggen](/docs/dart#debugging),
[In Firefox debuggen](/docs/javascript-typescript#debugging-in-a-browser),
[Elixir debuggen](/docs/elixir#debugging) und
[PowerShell debuggen](/docs/powershell#debugging). Eine Installation holt nur, was fehlt. Fehlt die
Laufzeit eines Werkzeugs, werden die anderen trotzdem installiert, und die Statusleiste nennt das,
das noch wartet (debugpy wird zum Beispiel ohne Node.js installiert). Hat Python kein
`pip`, sagt die Fehlermeldung das. Wird ein Debugger installiert, während das Debuggen aus ist, sagt die
Statusleiste, wo Sie es einschalten.

Diese Laufzeiten installiert Editora nicht für Sie. Ein heruntergeladener Server oder Adapter
wird gegen eine festgelegte SHA-256-Prüfsumme oder die von seinem Herausgeber genannte geprüft (Open VSX
für das java-debug-Plug-in), und einer, der nicht übereinstimmt, wird nicht installiert. Er
wird neben der installierten Version entpackt und ersetzt sie erst, wenn er
vollständig ist, sodass eine fehlgeschlagene Installation die funktionierende an ihrem Platz lässt.

Um einen Adapter stattdessen von Hand zu installieren, hat das Editora-Repository für jeden ein
Hilfsskript:

- **Java**: das java-debug-Plug-in von Microsoft (auf `jdtls` aufgesetzt),
  `scripts/install-java-debug.sh`. Bringt Ihre `jdtls`-Distribution java-debug bereits
  mit und lädt es selbst (die von Homebrew tut das), erkennt Editora das und braucht
  keine zweite Kopie.
- **Python**: `debugpy`, `scripts/install-debugpy.sh`.
- **JavaScript**: vscode-js-debug, `scripts/install-js-debug.sh`.

**Einstellungen → Debuggen** zeigt jeweils die Karte einer Sprache: Wählen Sie sie unter
**Sprache**, unterhalb von **Debuggen (DAP) aktivieren**. Die Karten, die alle Sprachen
gemeinsam haben, folgen darauf. Eine Suche in den Einstellungen ignoriert diese Wahl und zeigt die
passenden Einstellungen aller Sprachen.

Die Karte jeder Sprache hat eine Zeile **Erkannt**, zum Beispiel
*debugpy: gefunden (/usr/bin/python3)* (der Interpreter, der debugpy hat) oder
*js-debug: nicht gefunden*, auch wenn das Debuggen dieser Sprache ausgeschaltet ist.
Jede Karte außer der von Python hat außerdem das Pfadfeld des Adapters mit **Durchsuchen…** (C
und C++ verwenden den CodeLLDB-Pfad von Rust oder den **Pfad zu GDB**), und jede Karte außer der von
Java einen Schalter, der das Debuggen dieser Sprache
ein- oder ausschaltet. Solange **Debuggen (DAP) aktivieren** aus ist, sind die Karten ausgegraut, und
ein Hinweis sagt, dass Sie es einschalten sollen. Python hat dort kein Pfadfeld: debugpy läuft unter
einem Python-Interpreter, und der **Python-Interpreter (Rückfall für Ausführen, Debuggen und
Code-Intelligenz)** steht auf der Python-Karte von **Einstellungen → LSP**, die auch bei
ausgeschaltetem Debuggen bearbeitbar bleibt. Es ist das Python, das verwendet wird, wenn ein Projekt keinen
eigenen Interpreter hat, und das, das debugpy ausführt, wenn der Interpreter des Projekts
es nicht importieren kann. Ein Link oben auf der Seite Debuggen führt
dorthin.

![Die Sprachauswahl von Einstellungen → Debuggen auf Go (Delve) gestellt und darunter die Karte Go (Delve): Go-Debuggen (Delve) aktivieren eingeschaltet, ein leeres Feld Pfad zu Delve (dlv) mit Durchsuchen… und Erkannt dlv: gefunden (/home/ada/go/bin/dlv), die Schaltfläche Installieren zeigt Installiert](/screenshots/docs/debug-settings-go.png "Die Karte Go: Delve dort gefunden, wo go install es ablegt.")

![Die Sprachauswahl von Einstellungen → Debuggen geöffnet, mit Java, Python, JavaScript (Node.js), Go (Delve), Rust, C und C++ (CodeLLDB), C# (netcoredbg), Ruby (rdbg), PHP (Xdebug), Bash (bashdb), Dart und Flutter, Lua (local-lua-debugger), Firefox, Elixir (ElixirLS) und PowerShell (PowerShell Editor Services), C# ausgewählt; dahinter die Karte C# (netcoredbg) mit ihrem Schalter zum Aktivieren, dem Pfadfeld für netcoredbg und einer Schaltfläche Installieren…](/screenshots/docs/debug-settings-languages.png "Eine Sprache nach der anderen: Die Sprachauswahl listet jede Sprache mit einem Debugger.")

## Eigene Debug-Adapter

Jedes Programm, das das Debug Adapter Protocol spricht, kann in Editora debuggen, etwa
`lldb-dap` oder der eigene Debugger einer Sprache. **Debuggen: Debug-Adapter bearbeiten**
(`debug.editCustomAdapters`, unter **Ausführen ▸ Debugger**) öffnet
`debug-adapters.json` in Ihrem [Konfigurationsordner](/docs/configuration#config-directory),
beim ersten Mal mit einem kommentierten Beispiel angelegt. Jeder Adapter gibt an:

- `type`: den Namen, mit dem eine launch.json-Konfiguration ihn verwendet. Er darf keiner
  der Typen sein, die Editora selbst behandelt, etwa `lldb`, `node`, `chrome` oder
  `bashdb`; bei einem Adapter, der einen davon nennt, sagt das die Statusleiste.
- `command`: das Programm und seine Argumente als Liste.
- `transport`: wie Editora mit ihm spricht: `stdio` (die Voreinstellung), `port` (Editora
  wählt einen freien Port und setzt ihn dort ein, wo der Befehl `{port}` sagt) oder `announce`
  (der Adapter gibt den Port aus, auf dem er lauscht; `announce` ist ein Muster, dessen
  erste Gruppe der Port ist).
- `languages`: die Dateitypen, die F5 mit ihm debuggt, etwa `["zig"]`.
- `name` und `adapterID`, optional.
- `launch`: was F5 ihm sendet, mit ausgefüllten Variablen von VS Code. Ein Adapter
  ohne diesen Eintrag wird nur aus einer launch.json-Konfiguration gestartet.

```json
{
  "adapters": [
    {
      "type": "lldb-dap",
      "name": "LLDB (lldb-dap)",
      "command": ["lldb-dap"],
      "transport": "stdio",
      "languages": ["zig"],
      "launch": { "program": "${fileDirname}/${fileBasenameNoExtension}", "cwd": "${fileDirname}" }
    }
  ]
}
```

Ein [vertrauenswürdiges](/docs/trusted-folders) Projekt kann eigene Adapter in
`.editora/debug-adapters.json` mitbringen; sie ersetzen Ihre vom selben Typ. Ein Eintrag,
der sich nicht lesen lässt, wird in der Statusleiste genannt, und die anderen funktionieren weiterhin.

## Auf einem entfernten Host debuggen

Eine Datei in einem [Remote-Ordner](/docs/remote) wird auf ihrem Host debuggt, wenn dieser
Host [Befehle ausführen darf](/docs/remote#allowing-a-host-to-run-commands), mit
Haltepunkten, schrittweiser Ausführung, Variablen und Aufrufliste wie bei einer lokalen Datei.
Die Haltepunkte einer entfernten Datei bleiben über erneute Verbindungen hinweg erhalten. Remote ist in der Beta.

- **Python** führt debugpy auf dem Host aus, der dafür ein eigenes braucht
  (`pip install debugpy`). Das Programm selbst läuft dort so, wie Ausführen es ausführt:
  unter der virtuellen Umgebung des Projekts auf dem Host, sonst unter **Python für
  Ausführen und Tests** des Hosts, mit dem Projektstamm und `src/` im `PYTHONPATH`. debugpy
  läuft unter **Python zum Debuggen** des Hosts. Die Ausgabe des Programms erreicht
  die Debug-Konsole, aber es kann dort keine getippte Eingabe lesen.
- **JavaScript** führt vscode-js-debug und `node` auf dem Host aus, vom
  Paketordner des Skripts dort, wie Ausführen es tut. Die Ausgabe des Programms erreicht die
  Debug-Konsole, aber es kann dort keine getippte Eingabe lesen.
- **Java** in einem Maven- oder Gradle-Projekt läuft über das `jdtls` des Hosts: Debuggen,
  Hauptklasse debuggen, Anhängen (wobei `localhost` der Host ist), Test debuggen und eine
  gespeicherte Konfiguration. Editora kopiert sein java-debug-Plug-in nach
  `~/.cache/editora` auf dem Host. Eine Java-Datei außerhalb eines Projekts wird für den Debugger
  auf dem Host kompiliert.

Die Orte der Adapter lassen sich pro Host unter Einstellungen → Remote festlegen (**Python zum
Debuggen**, **JavaScript-Debugger (vscode-js-debug)**, **Node.js**,
**java-debug-Plug-in (JAR)**). Andere
Sprachen lassen sich auf einem Host noch nicht debuggen.

Eine Java-Konfiguration, die auf einer [Bereitstellung](/docs/deployments#debugging-on-a-deployment) läuft,
wird ebenfalls auf ihrem Host debuggt: Das Programm startet dort, und der Debugger hängt sich
über einen Tunnel an, mit Haltepunkten in den lokalen Dateien.

## In einem Container oder in WSL debuggen

Ein Projekt, dessen Werkzeuge [in einem Container laufen](/docs/remote#tools-in-a-container)
oder [in einer WSL-Distribution](/docs/remote#tools-in-wsl-windows), wird dort debuggt,
wie auf einem entfernten Host: Python mit dem dort installierten debugpy (das Programm unter
der dortigen virtuellen Umgebung des Projekts, wie Ausführen sie verwendet), JavaScript mit
vscode-js-debug und `node` dort und Java über das dort laufende jdtls, mit
dem java-debug-Plug-in von Editora, das nach `~/.cache/editora` kopiert wird. Eine Java-Datei außerhalb
eines Projekts wird dort für den Debugger kompiliert. Der Port des Debuggers darin wird
von hier aus erreicht, wie auch immer das Netzwerk des Containers aussieht, über ein Relais, das darin
`nc`, `bash` oder `python3` braucht (siehe
[Ports und Debugger](/docs/remote#ports-and-debuggers)). Container und WSL
gehören zu [Remote](/docs/remote), das in der Beta ist.
