---
title: Lua
description: "Intelligenza del codice per Lua con lua-language-server, e debug con Local Lua Debugger."
source: 887508a09ea9
---

Lua riceve l'intelligenza del codice da **lua-language-server** e il debug da
**Local Lua Debugger**, il debugger dell'estensione Local Lua Debugger di VS Code.

![shelf.lua nell'editor e la finestra strumenti Struttura che elenca le sue funzioni locali item, checkout e parse_quantity, con la riga in cui inizia ciascuna](/screenshots/docs/lang-lua.png "Uno script Lua e il suo schema nella finestra strumenti Struttura.")

## Language server

<a id="code-intelligence"></a>`lua-language-server` è il [language server](/docs/lsp) di Lua: diagnostica,
completamento, hover, vai alla definizione, riferimenti, rinomina e simboli del documento.
Editora lo trova nel tuo `PATH`, o al comando impostato nella scheda Lua di
**Impostazioni → LSP**; il pulsante **Installa…** della scheda scarica la sua release
per il tuo sistema nella tua cartella di configurazione
(vedi [Installazione con un clic](/docs/lsp#one-click-install)).

## Esecuzione

Un file Lua non ha né ▶ né Esegui file. Esegui uno script nel debugger con
**Debug: Avvia / Continua** (vedi [Debug](#debugging)), oppure con `lua` nel
[Terminale](/docs/terminal).

## Debug

**Debug: Avvia / Continua** (`debug.start`: `C-c C-d d` nella mappatura dei tasti Emacs,
F5 nelle mappature dei tasti VS Code, CUA e Sublime Text, Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA) su uno script `.lua`
ne fa il debug, nella sua cartella, con gli argomenti impostati da **File: Esegui con argomenti…**:

- **Breakpoint**, con condizioni.
- **Esecuzione passo passo** e lo **stack delle chiamate**.
- **Variabili**: le variabili locali del frame, gli upvalue e le globali. **Imposta valore**
  cambia una variabile.
- Le **espressioni di controllo**, l'hover e la console di debug valutano un'espressione nel
  frame fermo.
- Un errore sollevato **ferma** il programma nel punto in cui è stato sollevato.
- **L'output dello script** compare nella console di debug.

Lo script gira con il `lua` del tuo `PATH`; se non c'è, Editora prende il
primo che trova tra `lua5.4`, `lua5.3`, `luajit`, `lua5.2` e `lua5.1`.

Funziona anche una configurazione di **launch.json** di tipo `lua-local` con `request: launch`,
come in VS Code: il suo `program` indica l'interprete `lua` e
il `file` da eseguire, con i suoi `args` e la sua `cwd`. Local Lua Debugger avvia solo
script, quindi un attach `lua-local` non è supportato.

## Installare Local Lua Debugger

Editora trova il `debugAdapter.js` di Local Lua Debugger:

- nel percorso impostato nella scheda **Lua (local-lua-debugger)** di
  **Impostazioni → Debug** (il file o la sua cartella);
- altrimenti nell'installazione di Editora stesso, che il pulsante **Installa…** della scheda scarica
  (Local Lua Debugger 0.3.3, verificato con il suo SHA-256);
- altrimenti nell'estensione Local Lua Debugger di VS Code
  (`tomblind.local-lua-debugger-vscode`).

Il debugger gira su **Node.js**, che deve essere nel tuo `PATH`. L'interruttore
**Abilita il debug Lua (local-lua-debugger)** della scheda disattiva e riattiva il debug di Lua, e
[Doctor](/docs/doctor) ha una riga per esso.
