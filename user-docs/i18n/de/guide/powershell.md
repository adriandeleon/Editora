---
title: PowerShell
description: "Code-Intelligenz und Debuggen für PowerShell mit PowerShell Editor Services."
source: b8df88f76b2a
---

PowerShell bekommt Code-Intelligenz und Debuggen von PowerShell Editor Services
(PSES), dem Kern der PowerShell-Erweiterung von VS Code, die auf `pwsh`
(PowerShell 7) läuft. Editora installiert keines von beiden; siehe
[PSES installieren](#installing-pses).

![shelf.ps1 im Editor, mit seinem param-Block und der Liste der Einträge, und das Fenster Struktur mit den Funktionen Invoke-Checkout, ConvertTo-Quantity und Invoke-Restock](/screenshots/docs/lang-powershell.png "Ein PowerShell-Skript und seine Gliederung im Fenster Struktur.")

## Sprachserver

<a id="code-intelligence"></a>PSES ist der [Sprachserver](/docs/lsp) von PowerShell: Diagnosen von
PSScriptAnalyzer (ein Alias in einem Skript, eine unbenutzte Variable), Vervollständigung,
Hover, Gehe zur Definition, Referenzen, Umbenennen, Formatierung, Dokumentsymbole und
Faltung. Ein leerer **Befehl des PowerShell-Servers** unter **Einstellungen → LSP** startet
PSES von dort, wo der Debugger es findet, auf `pwsh`; setzen Sie einen eigenen Befehl, um
es anders zu starten.

## Ausführen

Ein `.ps1`-Skript hat ein ▶ in seiner ersten Zeile. **Datei ausführen** (`file.run`: `C-c r`
in der Emacs-Tastaturbelegung, Ctrl+Shift+B (⌘⇧B unter macOS) in VS Code) führt es mit
`pwsh -NoLogo -NoProfile -File` aus, in seinem Ordner, mit den Argumenten, die mit
**Datei: Mit Argumenten ausführen…** gesetzt wurden. Unter Windows ohne `pwsh` führt es das
`powershell` von Windows PowerShell aus. Ein Modul (`.psm1`) oder eine Datendatei (`.psd1`) hat kein ▶.

## Debuggen

**Debuggen: Starten / Fortsetzen** (`debug.start`: `C-c C-d d` in der Emacs-Tastaturbelegung,
F5 in den Tastaturbelegungen VS Code, CUA und Sublime Text, Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) auf einer `.ps1` debuggt sie auf PSES,
in ihrem Ordner, mit ihren Argumenten:

- **Haltepunkte**, mit Bedingungen, Trefferzahlen und Protokollmeldungen, und
  **Funktionshaltepunkte** nach dem Namen eines Befehls.
- **Schrittweise Ausführung**, die **Aufrufliste** und **Variablen** in den Bereichen von PowerShell:
  Auto, Local, Script und Global. **Wert setzen** ändert eine Variable.
- Die **Debug-Konsole** wertet einen Ausdruck im angehaltenen Frame aus.
- **Die Ausgabe des Skripts** kommt während des Laufs in die Debug-Konsole: seine Ausgabe,
  `Write-Host`, Warnungen (`WARNING:`), ausführliche und Debug-Meldungen sowie Fehler,
  so formatiert, wie die eigene Konsole von PowerShell sie formatiert.

Eine **launch.json**-Konfiguration vom Typ `PowerShell` mit `request: launch`
führt ihr `script`, eine Datei oder einen Befehl, mit ihren `args` und `cwd` auf dieselbe
Weise aus. Das Anhängen an ein laufendes PowerShell wird nicht unterstützt.

PSES hat in einer Debug-Sitzung keine eigene Konsole (seine Konsole braucht ein echtes
Terminal), daher läuft das Skript eingehüllt: Seine Datenströme werden zusammengeführt und in die
Standardfehlerausgabe von PSES geschrieben, die die Debug-Konsole zeigt. Ein Skript, das Eingaben
mit `Read-Host` liest, bekommt keine.

## PSES installieren

Installieren Sie [PowerShell](https://learn.microsoft.com/powershell/scripting/install/installing-powershell)
und entweder die PowerShell-Erweiterung von VS Code oder das Release-ZIP von PSES von
[github.com/PowerShell/PowerShellEditorServices](https://github.com/PowerShell/PowerShellEditorServices/releases).
Editora findet die `Start-EditorServices.ps1` von PSES:

- unter dem Pfad, der unter **Einstellungen → Debuggen → PowerShell** gesetzt ist: das Skript oder
  der Ordner, in den Sie das Release entpackt haben;
- sonst in Editoras eigenem Ordner, `plugins/dap/powershell` unter seinem Einstellungsordner
  (`~/.editora`): Entpacken Sie das Release dorthin, dann muss nichts eingestellt werden;
- sonst in der PowerShell-Erweiterung von VS Code (`ms-vscode.powershell`), der neuesten.

Die Karte **PowerShell** unter **Einstellungen → Debuggen** sagt, ob es gefunden wurde,
und **Doctor** hat eine Zeile dafür.
