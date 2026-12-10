---
title: PowerShell
description: "Intelligenza del codice e debug di PowerShell con PowerShell Editor Services."
source: b8df88f76b2a
---

PowerShell riceve l'intelligenza del codice e il debug da PowerShell Editor Services
(PSES), il motore dell'estensione PowerShell di VS Code, che gira su `pwsh`
(PowerShell 7). Editora non installa né l'uno né l'altro; vedi
[Installare PSES](#installing-pses).

![shelf.ps1 nell'editor, con il suo blocco param e l'elenco degli articoli, e la finestra strumenti Struttura che elenca le funzioni Invoke-Checkout, ConvertTo-Quantity e Invoke-Restock](/screenshots/docs/lang-powershell.png "Uno script PowerShell e il suo schema nella finestra strumenti Struttura.")

## Language server

<a id="code-intelligence"></a>PSES è il [language server](/docs/lsp) di PowerShell: diagnostica da
PSScriptAnalyzer (un alias in uno script, una variabile inutilizzata), completamento,
hover, vai alla definizione, riferimenti, rinomina, formattazione, simboli del documento e
piegatura. Un **Comando del server PowerShell** vuoto in **Impostazioni → LSP** avvia
PSES da dove lo trova il debugger, su `pwsh`; imposta un tuo comando per
avviarlo in un altro modo.

## Esecuzione

Uno script `.ps1` ha un ▶ sulla prima riga. **Esegui file** (`file.run`: `C-c r`
nella mappatura dei tasti Emacs, Ctrl+Shift+B (⌘⇧B su macOS) in VS Code) lo esegue con
`pwsh -NoLogo -NoProfile -File`, nella sua cartella, con gli argomenti impostati da
**File: Esegui con argomenti…**. Su Windows senza `pwsh`, lo esegue il
`powershell` di Windows PowerShell. Un modulo (`.psm1`) o un file di dati (`.psd1`) non ha ▶.

## Debug

**Debug: Avvia / Continua** (`debug.start`: `C-c C-d d` nella mappatura dei tasti Emacs,
F5 nelle mappature dei tasti VS Code, CUA e Sublime Text, Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA) su un `.ps1` ne fa il debug su PSES,
nella sua cartella, con i suoi argomenti:

- **Breakpoint**, con condizioni, numero di passaggi e messaggi di log, e
  **breakpoint di funzione** per nome di un comando.
- **Esecuzione passo passo**, lo **stack delle chiamate** e le **Variabili** negli ambiti di PowerShell:
  Auto, Local, Script e Global. **Imposta valore** cambia una variabile.
- La **console di debug** valuta un'espressione nel frame fermo.
- **L'output dello script** arriva nella console di debug mentre gira: il suo output,
  `Write-Host`, gli avvisi (`WARNING:`), i messaggi verbose e di debug, e gli errori,
  formattati come li formatta la console di PowerShell stessa.

Una configurazione di **launch.json** di tipo `PowerShell` con `request: launch`
esegue il suo `script`, un file o un comando, con i suoi `args` e la sua `cwd`, allo stesso
modo. Collegarsi a un PowerShell in esecuzione non è supportato.

PSES non ha una console propria in una sessione di debug (la sua console richiede un vero
terminale), quindi lo script gira incapsulato: i suoi flussi vengono uniti e scritti
sullo standard error di PSES, che la console di debug mostra. Uno script che legge
l'input con `Read-Host` non ne riceve.

## Installare PSES

Installa [PowerShell](https://learn.microsoft.com/powershell/scripting/install/installing-powershell),
e l'estensione PowerShell di VS Code oppure lo zip della release di PSES da
[github.com/PowerShell/PowerShellEditorServices](https://github.com/PowerShell/PowerShellEditorServices/releases).
Editora trova lo `Start-EditorServices.ps1` di PSES:

- nel percorso impostato in **Impostazioni → Debug → PowerShell**: lo script, o
  la cartella in cui hai estratto la release;
- altrimenti nella cartella di Editora stesso, `plugins/dap/powershell` sotto la sua cartella
  delle impostazioni (`~/.editora`): estrai lì la release e non c'è nulla da impostare;
- altrimenti nell'estensione PowerShell di VS Code (`ms-vscode.powershell`), la più recente.

La scheda **PowerShell** di **Impostazioni → Debug** dice se è stato trovato,
e **Doctor** ha una riga per esso.
