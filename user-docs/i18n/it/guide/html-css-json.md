---
title: CSS & JSON
description: "I language server CSS e JSON di vscode-langservers-extracted, installati con il server HTML."
source: 51881141a9f8
---

I file CSS e JSON ricevono l'intelligenza del codice dai language server CSS e
JSON. HTML, il suo language server e la sua anteprima in tempo reale sono nella pagina
[HTML](/docs/html).

## Language server

I file CSS e JSON usano **vscode-css-language-server** e
**vscode-json-language-server**, due dei server estratti da VS Code e
pubblicati insieme, con il server HTML, nel pacchetto npm
**vscode-langservers-extracted**. Sono programmi Node.js, quindi richiedono
**Node.js**. Se i language server sono disattivati, il primo file CSS aperto da una finestra
chiede **Attivare l’intelligenza del codice CSS?**, con **Attiva** e **Non ora**, come
la [proposta per Python](/docs/python#language-server).

Una sola installazione fornisce i server CSS, JSON e HTML. **Installa** nel banner,
**Installa…** nella scheda CSS, JSON o HTML in Impostazioni → LSP, **Installa…** di Doctor
o **Installa: Language server…** mettono vscode-langservers-extracted
**4.10.0** nella cartella di Editora; dove va, quale npm e quale Node.js
usa, e come viene aggiornata una copia più vecchia è spiegato in
[Installarlo](/docs/html-language-server#installing-it) nella pagina HTML. I server CSS e JSON
girano sullo stesso Node.js del server HTML: quello scelto nella scheda
**Node.js** in **Impostazioni → Strumenti di build**, altrimenti `node` nel tuo `PATH`,
mai il `.nvmrc` di un progetto.

Il server CSS disegna un piccolo campione prima di ogni colore. Fai clic sul campione, o
esegui **LSP: Scegli colore…** con il cursore sul colore, per sceglierne un altro; vedi
[Selettore di colore](/docs/html-language-server#colour-picker) nella pagina HTML.

**JSON con commenti.** Questi file ammettono commenti e virgole finali:
`tsconfig.json` e `jsconfig.json` (e le loro varianti `tsconfig.*.json`),
`.eslintrc`, `.eslintrc.json`, `.babelrc`, `.babelrc.json`, `.swcrc`,
`deno.json`, `bun.lock`, qualsiasi file `.json` in una cartella `.vscode`, e i file `*.jsonc`
e `*.code-workspace`. Gli altri file `.json` sono JSON rigoroso.

**package.json e tsconfig.json** vengono controllati e completati in base a schemi
inclusi in Editora, quindi funzionano offline. Il server JSON segnala un'opzione del
compilatore scritta male come `"strictt"`, un valore sbagliato come `"type": "modul"`,
o `"scripts"` che non è un oggetto, e completa e spiega le chiavi e i
valori dentro `compilerOptions`. Lo schema di tsconfig copre `tsconfig.json`,
`tsconfig.*.json`, `tsconfig-*.json`, `jsconfig.json` e `jsconfig.*.json`.
Le chiavi di primo livello sconosciute in `package.json` sono ammesse, perché gli strumenti aggiungono le proprie.

![widget.css nell'editor e la finestra strumenti Struttura che elenca le sue regole con le loro righe: :root, body, .widget, .count, .count.negative e .buttons button](/screenshots/docs/lang-css.png "Le regole di un foglio di stile nella finestra strumenti Struttura.")
