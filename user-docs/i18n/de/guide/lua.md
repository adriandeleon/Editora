---
title: Lua
description: "Code-Intelligenz für Lua mit lua-language-server und Debuggen mit Local Lua Debugger."
source: 887508a09ea9
---

Lua bekommt Code-Intelligenz von **lua-language-server** und Debuggen von
**Local Lua Debugger**, dem Debugger der Erweiterung Local Lua Debugger von VS Code.

![shelf.lua im Editor und das Fenster Struktur mit seinen lokalen Funktionen item, checkout und parse_quantity, jeweils mit der Zeile, in der sie beginnen](/screenshots/docs/lang-lua.png "Ein Lua-Skript und seine Gliederung im Fenster Struktur.")

## Sprachserver

<a id="code-intelligence"></a>`lua-language-server` ist der [Sprachserver](/docs/lsp) von Lua: Diagnosen,
Vervollständigung, Hover, Gehe zur Definition, Referenzen, Umbenennen und Dokumentsymbole.
Editora findet ihn in Ihrem `PATH` oder unter dem Befehl, der auf der Lua-Karte unter
**Einstellungen → LSP** gesetzt ist; **Installieren…** auf der Karte lädt seine Version
für Ihr System in Ihren Konfigurationsordner herunter
(siehe [Installation mit einem Klick](/docs/lsp#one-click-install)).

## Ausführen

Eine Lua-Datei hat kein ▶ und kein Datei ausführen. Führen Sie ein Skript unter dem Debugger mit
**Debuggen: Starten / Fortsetzen** aus (siehe [Debuggen](#debugging)) oder mit `lua` im
[Terminal](/docs/terminal).

## Debuggen

**Debuggen: Starten / Fortsetzen** (`debug.start`: `C-c C-d d` in der Emacs-Tastaturbelegung,
F5 in den Tastaturbelegungen VS Code, CUA und Sublime Text, Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) auf einem `.lua`-Skript
debuggt es, in seinem Ordner, mit den Argumenten, die mit **Datei: Mit Argumenten ausführen…** gesetzt wurden:

- **Haltepunkte**, mit Bedingungen.
- **Schrittweise Ausführung** und die **Aufrufliste**.
- **Variablen**: die lokalen Variablen, Upvalues und globalen Variablen des Frames. **Wert setzen**
  ändert eine Variable.
- **Überwachungen**, Hovers und die Debug-Konsole werten einen Ausdruck im
  angehaltenen Frame aus.
- Ein ausgelöster Fehler **hält** das Programm dort an, wo er ausgelöst wurde.
- **Die Ausgabe des Skripts** erscheint in der Debug-Konsole.

Das Skript läuft auf dem `lua` in Ihrem `PATH`; gibt es keines, nimmt Editora das
erste von `lua5.4`, `lua5.3`, `luajit`, `lua5.2` und `lua5.1`, das es findet.

Eine **launch.json**-Konfiguration vom Typ `lua-local` mit `request: launch`
funktioniert ebenfalls, so wie in VS Code: Ihr `program` nennt den `lua`-Interpreter und
die auszuführende `file`, mit ihren `args` und `cwd`. Local Lua Debugger startet nur
Skripte, daher wird ein `lua-local`-Anhängen nicht unterstützt.

## Local Lua Debugger installieren

Editora findet die `debugAdapter.js` von Local Lua Debugger:

- unter dem Pfad, der auf der Karte **Lua (local-lua-debugger)** unter
  **Einstellungen → Debuggen** gesetzt ist (die Datei oder ihr Ordner);
- sonst in Editoras eigener Installation, die **Installieren…** auf der Karte herunterlädt
  (Local Lua Debugger 0.3.3, geprüft gegen seine SHA-256);
- sonst in der Erweiterung Local Lua Debugger von VS Code
  (`tomblind.local-lua-debugger-vscode`).

Der Debugger läuft auf **Node.js**, das in Ihrem `PATH` liegen muss. Der Schalter
**Lua-Debuggen (local-lua-debugger) aktivieren** auf der Karte schaltet das Debuggen von Lua aus und ein, und
[Doctor](/docs/doctor) hat eine Zeile dafür.
