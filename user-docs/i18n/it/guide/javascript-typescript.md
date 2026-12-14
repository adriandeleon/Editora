---
title: JavaScript & TypeScript
description: "Il server TypeScript, ESLint e la formattazione, l'esecuzione di script Node.js e Deno, i test Jest, Vitest, Deno e node:test, e il debug di codice Node.js, Deno e del browser."
source: 4a2036cf0015
---

JavaScript e TypeScript ricevono l'intelligenza del codice da `typescript-language-server`, vengono eseguiti con Node.js (o Deno) dal margine, eseguono i test con Jest, Vitest, Deno o `node --test`, e fanno il debug con js-debug di VS Code, in Node.js o in un browser. Ciò che hanno in comune tutti i linguaggi si trova nelle pagine [language server](/docs/lsp), [esecuzione](/docs/run-debug) e [debug](/docs/debugging); questa pagina tratta ciò che è specifico di JavaScript e TypeScript.

## Language server

I file JavaScript e TypeScript usano **typescript-language-server**, che esegue
il `tsserver` di TypeScript stesso. **Installa…** nella sua scheda (o *Installa: Supporto per TypeScript
/ JavaScript (Node.js)*, `install.jsSupport`) installa
typescript-language-server **5.3.0** e TypeScript **5.9.3** con npm in
`plugins/lsp/typescript` dentro la cartella di configurazione di Editora. Nulla viene installato
globalmente, quindi il tuo `tsc` resta com'è. Con il comando del server lasciato
vuoto, Editora esegue quella copia. Il server gira sullo stesso Node.js di
[Esegui](#running).

**Perché TypeScript 5.9.** TypeScript 6 ignora i pacchetti `@types` installati,
come `@types/node`, a meno che un tsconfig li elenchi. Il codice Node.js
mostra allora errori falsi come *Cannot find name 'process'*, e il semplice
JavaScript non riceve i tipi delle API di Node. TypeScript 7 è un nuovo compilatore
scritto in Go e non ha `tsserver`, quindi typescript-language-server non può girare
su di esso. TypeScript 5.9 non ha nessuno dei due problemi.

**Quale TypeScript viene eseguito**, in quest'ordine:

1. Il `node_modules/typescript` della cartella stessa, in una
   [cartella attendibile](/docs/trusted-folders).
2. Il TypeScript 5.9.3 di Editora, quando è installato, anche per un server
   che hai installato tu o per un comando che hai impostato.
3. Il TypeScript installato accanto al server.

La riga **TypeScript** della scheda mostra quello in uso, per esempio *quello di Editora,
…*. Mentre un file JavaScript o TypeScript è attivo, anche la voce LSP della barra
di stato lo nomina, per esempio **LSP: TypeScript 5.9.3**.

Quando l'unico TypeScript trovato è il 6 o successivo, la riga TypeScript della scheda e
[Doctor](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors)
lo segnalano: *TypeScript 6.0.3: ignora i pacchetti @types*, o *TypeScript
7.0.2 non ha tsserver*. Senza un TypeScript che abbia un `tsserver` (solo un
TypeScript 7, o nessuno), Editora non avvia il server. La barra di
stato lo dice, con prima la soluzione: *Installa TypeScript 5.9 (Impostazioni → LSP): TypeScript
7.0.2 non ha tsserver*. Il banner di installazione del file offre **Installa**, che aggiunge
il TypeScript 5.9.3 e il typescript-language-server 5.3.0 di Editora nella sua
cartella con npm; il tuo TypeScript non cambia. **Non ora** del banner
e l'interruttore delle richieste di installazione funzionano come per un server mancante. Editora
non riprova ogni volta che apri un'altra scheda.

**Il TypeScript di una cartella viene eseguito solo dopo che hai reso attendibile la cartella.** Molti progetti
hanno un proprio `node_modules/typescript`. È codice della cartella, quindi
Editora lo usa solo in una cartella attendibile, e la richiesta di attendibilità ne chiede conferma
(vedi [la richiesta](#a-folders-own-typescript-and-the-trust-prompt)). Fino ad allora
viene usato il TypeScript di Editora, altrimenti quello accanto al server. Quando il
TypeScript della cartella ha una versione principale diversa da quello in esecuzione, la
barra di stato lo dice una volta, quando il server è pronto: *Questa cartella ha TypeScript
5.4.5, ma Editora qui esegue 5.9.3 finché la cartella non è attendibile*, perché i risultati
possono differire dal `tsc` della cartella. Quando la copia della cartella è l'unica,
il server aspetta finché non esegui *Progetto: Rendi attendibili le impostazioni di questo progetto*
(`lsp.trustProjectSettings`). Senza un progetto, la barra di stato dice che solo
un progetto può essere attendibile, e rimanda a **Installa…**. Su un host remoto, il
server sceglie comunque da sé il suo TypeScript.

**Le definizioni dei tipi non vengono scaricate.** Lasciato a sé stesso, il server scarica
dal registro npm i pacchetti `@types` per le librerie usate dal tuo JavaScript.
Editora lo disattiva. Per attivarlo, usa **Scarica automaticamente le definizioni
dei tipi** nella scheda TypeScript / JavaScript in **Impostazioni → LSP**. Quando
una cartella non ha i tipi di Node.js, la barra di stato suggerisce
`npm install --save-dev @types/node`, così hover e completamento conoscono le API di Node.
Il suggerimento sostituisce la riga di pronto del server e resta nella barra di stato.

**Cosa aggiunge:**

- **LSP: Organizza import** (`lsp.organizeImports`) ordina gli import e rimuove
  quelli inutilizzati. Su una riga con un problema, il menu delle azioni sul codice offre anche
  **Fix all**, **Add all missing imports** e **Remove unused**, e le correzioni
  rapide seguono il rientro del file stesso.
- **Gli import seguono i file spostati.** Spostare o rinominare un file `.ts` o `.js` nell'albero
  del progetto aggiorna gli import che lo nominano, nei file aperti e chiusi,
  e li salva. Una cartella rinominata fa lo stesso, a meno che non sia servita da un server
  Java.
- **Dettagli del completamento**: il riquadro della documentazione accanto a un completamento mostra
  la firma, come i parametri del metodo o la provenienza di un import automatico.
- **Suggerimenti inline** per i nomi dei parametri, i tipi di ritorno e i valori delle enum, quando
  i [suggerimenti inline](/docs/lsp-navigation#reading-the-code) sono attivi.
- **Code lens**: un conteggio dei riferimenti su ogni funzione, quando le code lens sono
  attive.
- **Tag JSX accoppiati**: nei file JSX e TSX, rinominare `<div>` rinomina il suo
  `</div>` mentre scrivi, e viceversa; scrivere dentro `<>` dà un nome anche al
  `</>` del frammento. Il server dice quali tag formano una coppia, un momento dopo che il
  cursore si ferma in un nome di tag. **Rinomina automatica del tag accoppiato HTML/XML**
  (Impostazioni → Editor → Modifica) lo disattiva, come fa per
  [HTML](/docs/html).

Un `tsserver` che muore riavvia il server, entro il
[limite di arresti](/docs/lsp#while-the-server-works), e la barra di stato dice che si è fermato
in modo imprevisto. I file JavaScript e TypeScript mantengono il loro server fino a
**50.000 righe**, anche quando il limite **Disattiva il language server oltre** è impostato più in basso.

**Un progetto troppo grande per la memoria del server.** `tsserver` gira in Node.js, che
per impostazione predefinita gli dà uno heap di 4 GB; un programma molto grande (il repository
di VS Code stesso, 12.000 file in un solo `tsconfig.json`) ne richiede di più. Quando la
memoria finisce, il server non viene riavviato contro lo stesso muro: la barra di stato dice
"TypeScript ha esaurito la memoria su *progetto* con un heap di 4 GB", le schede del progetto perdono la
loro diagnostica, ed Editora propone di raddoppiare la memoria e riavviare il server, fino
a metà della memoria del tuo computer. **Impostazioni → LSP → TypeScript → Memoria del
server TypeScript (MB)** la imposta a mano, per ogni progetto (0 mantiene il valore
predefinito di Node). In un progetto grande (2.000 file TypeScript e JavaScript o più, senza
contare `node_modules`, `dist` e `out`) un server con più memoria di quella predefinita
conta come uno dei
[server grandi che si danno il turno](/docs/lsp#workspace-roots-and-lifetime), in
proporzione alla sua dimensione: a 8 GB può aspettare che prima si fermi un server Java. Un
progetto più piccolo non riempie mai quella memoria, quindi il suo server parte subito.

**Radici dell'area di lavoro.** Senza un progetto aperto, la radice del server di un file è la
cartella più vicina con un `tsconfig.json` o un `jsconfig.json`, poi una con un
`package.json`, poi il repository Git. Un monorepo riceve comunque **un solo server**:
la radice si allarga alla cartella più esterna sopra che sia la radice di un workspace, una
con un `package.json` che elenca `"workspaces"`, un `pnpm-workspace.yaml`, o un
`tsconfig.json` con `"references"`. Non si allarga mai alla tua cartella home o
sopra, e mai fuori da un progetto aperto. Gli script che non hanno nessuno di questi sopra di sé
condividono un unico server, ovunque si trovino, invece di avviarne uno ciascuno.

![main.ts con il cursore su checkout e la scheda di hover del server TypeScript: (alias) checkout(shelf: readonly Item[], limit: number): Receipt, importato da ./shelf.ts; la barra di stato mostra LSP: TypeScript 6.0.3](/screenshots/docs/ts-hover.png "L'hover del server TypeScript su una funzione importata.")

### Il TypeScript di una cartella e la richiesta di attendibilità

Quando una cartella non porta nulla da rendere attendibile se non il proprio TypeScript, la richiesta di attendibilità
chiede solo di quello: **Eseguire il TypeScript della cartella *name*?** Dice che,
una volta resa attendibile la cartella, le funzioni JavaScript e TypeScript eseguono quella copia invece di
quella di Editora, e che il suo codice gira con i tuoi privilegi. Ogni copia è elencata su
una riga, per esempio *TypeScript 5.9.3 in node_modules/typescript, eseguito dal
server TypeScript / JavaScript*. Quando la cartella ha anche un
`.editora/settings.json` con impostazioni da rendere attendibili, la richiesta è la solita
**Usare le impostazioni della cartella *name*?**, con le righe di TypeScript nel suo
elenco.

Anche il server Astro carica un TypeScript. La sua riga (*… caricato dal server
Astro*) compare solo quando la cartella ha un `astro.config.*` o è aperto un file `.astro`.
L'attendibilità viene ricordata per la cartella e per le cartelle al suo interno;
revocala in Impostazioni → Avanzate, sotto Cartelle attendibili.

### ESLint

L'**ESLint** di un progetto controlla i file JavaScript e TypeScript (`.js`,
`.jsx`, `.mjs`, `.cjs`, `.ts`, `.tsx`, `.mts` e `.cts`) quando il progetto ha una configurazione
ESLint (`eslint.config.*`, un file `.eslintrc*`, o una chiave `eslintConfig`
in `package.json`) ed ESLint installato in `node_modules`. Controlla un
file quando la sua scheda viene mostrata, 2 s dopo che smetti di scrivere, e al salvataggio. I suoi
problemi si uniscono a quelli del server TypeScript nelle sottolineature ondulate, nel contatore dei problemi e
nella finestra Problemi, con **eslint** come origine. ESLint viene eseguito dalla cartella della sua
configurazione, sul Node.js del progetto, e solo dal `node_modules` del progetto:
una copia globale o nel `PATH` non viene mai usata.

- **Azioni codice** elenca le correzioni e i suggerimenti di ogni problema, come *Fix
  this no-var problem*, e *Correggi tutti i problemi ESLint correggibili automaticamente*. Compaiono
  mentre il server TypeScript è in esecuzione; la lampadina non si accende per una riga
  con soli problemi ESLint.
- **ESLint: Correggi tutti i problemi** (`eslint.fixAll`) applica ogni correzione automatica
  al file attivo. La barra di stato dice quanti problemi restano. Una correzione
  da un controllo precedente alla tua ultima modifica viene rifiutata con *Il file è cambiato
  da quando ESLint lo ha controllato*; riprova un momento dopo.

ESLint carica la configurazione e i plugin del progetto, che sono codice, quindi
gira solo in una [cartella attendibile](/docs/trusted-folders). In una
non attendibile, il primo file JavaScript o TypeScript del progetto lo segnala
una volta per finestra, con **Rendi attendibile** e **Non ora**. Un progetto con una
configurazione ma senza ESLint installato resta in silenzio; la riga **ESLint** di Doctor
dice *Configurazione ESLint trovata, ma ESLint non è installato*.

I problemi di ESLint vengono mostrati solo mentre **Abilita LSP (language server)** è attivo.
**ESLint: Correggi tutti i problemi**, le correzioni al salvataggio e Prettier o Biome funzionano anche con
LSP disattivato. Per fermare ESLint, disattiva **Controlla con ESLint** (vedi
[le impostazioni](#eslint-and-formatting-settings)).

### Formattare JavaScript e TypeScript

**Formatta documento** (`lsp.formatDocument`) su un file JavaScript o TypeScript
usa l'impostazione **Formattatore**:

- **Automatico** (il predefinito): il **Prettier** del progetto quando il progetto lo
  usa (un file di configurazione di Prettier, una chiave `prettier` in `package.json`, o
  Prettier tra le sue dipendenze) e lo ha installato; altrimenti il suo **Biome**
  quando ha un `biome.json` o un `biome.jsonc` e Biome installato; altrimenti il
  server TypeScript.
- **Prettier** o **Biome**: quello strumento, quando è installato nel progetto,
  qualunque cosa dica la configurazione.
- **Server TypeScript**: sempre il server.

Prettier e Biome vengono eseguiti dal `node_modules` del progetto sul Node.js
del progetto, e solo in una cartella attendibile. Con **Automatico**, una cartella non attendibile
o uno strumento mancante lascia il file al server. Con **Prettier** o
**Biome**, uno strumento che non può essere eseguito mostra il motivo nella barra di stato e lascia il
testo com'è. Il risultato è una sola modifica annullabile, e la barra di stato nomina lo
strumento, per esempio *Formattato con Prettier*. Quando lo strumento fallisce, la barra
di stato mostra la sua prima riga di errore e il testo resta com'era.

Con una selezione, Formatta documento passa a Prettier l'intervallo della selezione. Biome,
o nessuno strumento, lascia l'intervallo al server.

### Azioni al salvataggio

Tre interruttori riordinano un file JavaScript o TypeScript dopo che lo salvi, in
quest'ordine: **Organizza le importazioni al salvataggio**, **Applica le correzioni ESLint al salvataggio** e
**Formatta al salvataggio**. Vengono eseguiti dopo un salvataggio esplicito, mai dopo il salvataggio automatico.
Quando cambiano il file, Editora lo salva di nuovo, e un solo annullamento annulla tutte
le loro modifiche. Un passo viene saltato quando scrivi nel file mentre è in esecuzione.
Organizzare le importazioni richiede il server TypeScript. Tutti e tre sono disattivati per impostazione predefinita.

### Impostazioni di ESLint e formattazione

Il gruppo **ESLint e formattazione** nella scheda TypeScript / JavaScript in
**Impostazioni → LSP** contiene:

| Impostazione | Valori | Predefinito |
|---|---|---|
| **Controlla con ESLint** | Attivo · Disattivo | Attivo |
| **Formattatore** | Automatico · Prettier · Biome · Server TypeScript | Automatico |
| **Organizza le importazioni al salvataggio** | Attivo · Disattivo | Disattivo |
| **Applica le correzioni ESLint al salvataggio** | Attivo · Disattivo | Disattivo |
| **Formatta al salvataggio** | Attivo · Disattivo | Disattivo |

Si applicano a tutte le finestre contemporaneamente.

## Esecuzione

<a id="running-nodejs-scripts"></a>Un file `.js`, `.mjs`, `.cjs`, `.ts`, `.mts` o `.cts` viene eseguito con Node.js, e
così uno script il cui shebang nomina `node`. Un file di dichiarazione dei tipi (`.d.ts`)
non ha codice, quindi non riceve il ▶. I file JSX e TSX richiedono un bundler, quindi Esegui non
li avvia.

**Quale Node.js viene eseguito.** Esegui, le configurazioni di esecuzione, Debug, gli script npm e il
language server TypeScript usano tutti lo stesso Node.js. Vince il primo di questi:

1. il campo **Node.js** di una configurazione di esecuzione;
2. la versione indicata da un file `.nvmrc` o `.node-version`, quando nvm ha quella
   versione installata. Il file viene cercato dalla cartella dello script fino alla
   radice del progetto, così il `.nvmrc` alla radice di un monorepo vale per ciascuno dei suoi pacchetti
   (senza un progetto aperto, la ricerca si ferma alla cartella del pacchetto). Le
   versioni di nvm vengono cercate in `$NVM_DIR` (o `$XDG_CONFIG_HOME/nvm`), poi in
   `~/.nvm`. Una versione come
   `20` o `20.11` sceglie l'installazione corrispondente più recente; un alias come `lts/*`
   non viene seguito;
3. il campo **Node.js** nella scheda **Node.js** in **Impostazioni → Strumenti
   di build**;
4. `node` nel tuo `PATH` (il `PATH` della shell di login, quindi conta il predefinito di nvm, fnm
   o Volta).

Quando un `.nvmrc` chiede una versione che nvm non ha, l'esecuzione prosegue con
il Node.js successivo nell'elenco, e la console Esecuzione lo dice per prima cosa, per esempio
*.nvmrc chiede Node.js 18, che nvm non ha: si usa invece l'impostazione
Node.js*.

Su un host remoto, in WSL o in un container, Esegui, il ▶ di un file di test e Debug
scelgono nello stesso ordine, con le risposte di quell'host. Il `.nvmrc` o il
`.node-version` viene letto sull'host, dalla cartella dello script fino al progetto
(o alla cartella del pacchetto, senza progetto). La versione viene dal nvm dell'host
(`$NVM_DIR`, altrimenti `$XDG_CONFIG_HOME/nvm`, poi `~/.nvm` lì). Il passo 3 è
il **Node.js** impostato per quell'host in Impostazioni → Remoto → Questo host, e il passo 4
il `node` dell'host. Una versione che il nvm dell'host non ha, o un alias come
`lts/*`, ripiega su questi due, e la console Esecuzione lo dice.

Gli altri language server npm di Editora (HTML, CSS, JSON, YAML, Bash, Pyright…)
saltano il passo 2: girano sull'impostazione **Node.js**, altrimenti su `node` nel tuo `PATH`, così
un Node.js vecchio fissato da un progetto non può romperli.

Il tooltip del chip del runtime nella finestra Esecuzione termina con l'origine della scelta di quel Node.js,
per esempio *Scelto da: .nvmrc, tramite nvm*, anche su un host.
[Doctor](/docs/doctor) ha una riga **Node.js** che nomina il
Node.js in uso e perché è stato scelto, per esempio *impostazione Node.js* o
*.nvmrc, tramite nvm*.

**Dove viene eseguito.** Uno script viene eseguito nella cartella del suo pacchetto: la cartella più vicina sopra
di esso con un `package.json`, mai una dentro `node_modules` e mai la tua cartella
home. Senza un `package.json`, viene eseguito nella cartella dello script stesso.

**Come viene eseguito.** Editora aggiunge `--enable-source-maps`, così uno stack trace del
codice compilato nomina il sorgente originale, e imposta `FORCE_COLOR=1`, così la console
Esecuzione mostra i colori del programma (a meno che tu imposti `NO_COLOR`). Uno shebang `node`
mantiene i suoi flag, come `#!/usr/bin/env -S node --no-warnings`, ma
viene eseguito con il Node.js scelto sopra. Uno shebang che nomina `deno`, `bun`, `tsx`
o `ts-node` viene eseguito con quel programma, così com'è scritto.

**TypeScript** viene eseguito nel primo modo che funziona per il file:

1. **Il tsx del progetto.** Quando `node_modules/tsx` si trova nella cartella del file o in una
   cartella superiore (fino alla radice del progetto), Node.js esegue il file con
   `--import tsx`. È sempre il Node.js scelto sopra, con i suoi flag.
2. **Il file compilato.** Quando il `tsconfig.json` più vicino ha un `outDir` e
   il file in cui compila esiste (`src/index.ts` → `dist/index.js`), viene eseguito quel file,
   con le source map. La prima riga della console lo dice: *Esecuzione del file compilato
   dist/index.js (generato da src/index.ts)*. Quando il file compilato è
   più vecchio del suo sorgente, la riga dice di ricompilare per eseguire le ultime
   modifiche.
3. **Node.js semplice** 22.18 o successivo, che rimuove i tipi da sé. Su un
   Node.js più vecchio, Esegui dice che il file richiede 22.18 o successivo (oppure tsx) invece
   di mostrare un errore di sintassi. Node.js semplice non può associare un import di `./greet.js`
   a `greet.ts`, che è il modo in cui un progetto `"module": "NodeNext"` scrive i suoi
   import; quando quell'import fallisce, dopo l'errore segue un suggerimento: aggiungi tsx al
   progetto (`npm install -D tsx`), o compilalo così Esegui usa il file compilato.

Il ▶ di un file di test TypeScript segue la stessa strada.

**File di test.** Il ▶ di un file di test esegue i suoi test, con Jest, Vitest, Deno
o `node --test`; vedi [Test](#tests).

**Progetti Deno.** Un file il cui file di progetto più vicino sopra di esso è un `deno.json`
o un `deno.jsonc` (prima di qualsiasi `package.json`) viene eseguito con Deno, come
`deno run --allow-all`, dalla cartella di quel `deno.json`. Ogni permesso
è concesso perché la console Esecuzione non può rispondere alle richieste di permesso di Deno. Uno
shebang che nomina un programma, o un Node.js impostato in una configurazione di esecuzione, ha comunque
la precedenza. Editora trova `deno` nel tuo `PATH`, altrimenti in `$DENO_INSTALL/bin`, altrimenti in
`~/.deno/bin`; senza di esso, Esegui dice che il file è in un progetto Deno e di
installare Deno da deno.com.

Mentre il programma è in esecuzione, la finestra Esecuzione nomina il suo runtime, per esempio
**Node.js 24.18.1** (vedi
[Con quale runtime viene eseguito un programma](/docs/run-debug#which-runtime-a-program-runs-under)).

## Test

Un file di test è un file `*.test.*` o `*.spec.*`, o qualsiasi script sotto una cartella `test/`,
`tests/` o `__tests__/`. Il suo ▶ ed Esegui file eseguono i suoi test con il
runner del pacchetto, ed **Esegui il test al cursore** (`test.runAtCaret`) esegue solo
il test o il blocco `describe` in cui si trova il cursore. Il test al cursore viene trovato
dalle chiamate `describe`, `context`, `suite`, `it` e `test` che lo circondano (con
`.only`, `.skip`, `.each` e simili); quando un nome lungo il percorso non è una semplice
stringa, come un template con `${…}`, viene eseguito l'intero file. I risultati riempiono
[Risultati dei test](/docs/test-runner), e **Riesegui i test falliti** e
**Riesegui questo test** li eseguono di nuovo con il filtro del runner.

**Jest e Vitest.** Un pacchetto usa Vitest quando ha un file `vitest.config.*`
o elenca `vitest` tra le sue dipendenze, altrimenti Jest quando ha un
file `jest.config.*`, una dipendenza `jest` o `jest-cli`, o una chiave `"jest"` nel
suo `package.json`. Il runner deve essere installato in `node_modules` (nel
pacchetto o in una cartella superiore, come in un workspace); prima di `npm install`, il
file viene eseguito con `node --test`. Editora esegue lo script del runner con il
Node.js scelto [come per Esegui](#running), dalla cartella del pacchetto:
Jest con `--runInBand`, Vitest con `vitest run`, che esegue una volta invece di
restare in osservazione. Un test al cursore viene passato per nome (`-t`).

**Deno.** Un file di test in un [progetto Deno](#running) (`test.ts`,
`*_test.ts`, `*.test.ts` e simili) viene eseguito con `deno test --allow-all`; un
test al cursore viene eseguito da solo con `--filter`. Una chiamata `Deno.test(…)` di primo livello o una chiamata
`describe`, `it` o `test` è il test al cursore, perché il filtro di Deno
corrisponde solo ai test di primo livello.

**node:test.** Senza nessuno dei due runner, un file di test viene eseguito con `node --test`.
La console Esecuzione mostra il rapporto leggibile di node, mentre Risultati dei test legge un
rapporto TAP della stessa esecuzione. Un file di test che non riesce a caricarsi, per esempio per un
modulo mancante, è una riga fallita con il nome del file, con l'errore e il suo
stack. Un test saltato o todo compare come saltato con il proprio nome, con o
senza un motivo. Riesegui i test falliti su un file che non è riuscito a caricarsi esegue di nuovo l'intero
file.

## Debug

**Debug** su un file JavaScript o TypeScript (`.js`, `.mjs`, `.cjs`, `.ts`,
`.mts`, `.cts`, o uno script con shebang `node`) lo esegue con vscode-js-debug,
avviato esattamente come lo avvia Esegui: lo stesso Node.js, gli stessi flag, ambiente e
cartella, e per TypeScript il tsx del progetto o il file compilato (vedi
[Script Node.js](#running)). Quel Node.js viene scelto come descritto in
[Quale Node.js viene eseguito](#running): quello di una configurazione, poi il
`.nvmrc` o `.node-version` di un progetto, poi la scheda **Node.js** in **Impostazioni → Strumenti
di build**, poi `node` nel tuo `PATH`. La prima riga della console Debug è il comando eseguito. Quando questo
è un file compilato più vecchio del suo sorgente, una riga rossa lo dice: compila prima il progetto
per fare il debug delle ultime modifiche. La scheda **JavaScript (Node.js)** in **Impostazioni →
Debug** ha un link alla scheda Node.js, e la sua riga **Rilevato** nomina la
versione di vscode-js-debug e il Node.js su cui gira, per esempio *trovato (1.117.0 ·
Node.js v24.18.1)*.

- I file **TypeScript** senza tsx né un file compilato vengono sottoposti a debug su Node.js
  semplice 22.18 o successivo. Con un Node.js più vecchio, Debug lo dice. In un progetto
  che compila il suo TypeScript, un breakpoint in un sorgente `.ts` si ferma lì quando
  viene eseguito il JavaScript compilato, tramite le sue source map.
- I file **JSX e TSX** non possono essere eseguiti da Node.js. Fai invece il debug del JavaScript
  compilato; un breakpoint nel file `.jsx` o `.tsx` si ferma comunque lì tramite
  la sua source map.
- **Output e input.** Tutto l'output arriva nella console Debug nell'ordine in cui il
  programma lo ha scritto, con i suoi colori, compresi `process.stdout.write` e i prompt di
  `readline`. L'output su stderr non viene mostrato in rosso, perché condivide
  il flusso di stdout per mantenere quell'ordine. Il programma può leggere le righe che scrivi lì
  (vedi
  [Input del programma nella console Debug](/docs/debugging#program-input-in-the-debug-console)).
- I moduli di Node.js stesso vengono saltati, così Entra non ci entra. Nello
  stack delle chiamate, i frame di Node.js si ripiegano in una riga, come *… 7 frame
  di codice runtime o di libreria (fai clic per mostrarli)*; fai clic per vederli.
- Il codice eseguito tramite `eval` si apre in sola lettura dove si ferma, e accetta
  breakpoint per la sessione (vedi [Codice senza un file](/docs/debugging-threads#code-without-a-file)).
  **Debug: Sorgenti caricati…** elenca gli script del programma
  ([Sorgenti e moduli caricati](/docs/debugging-threads#loaded-sources-and-modules)).
- I [breakpoint lambda](/docs/debugging-breakpoints#lambda-breakpoints) si fermano dentro le arrow function e
  le function expression ogni volta che vengono eseguite.
- Ogni breakpoint viene impostato prima che il programma inizi l'esecuzione, così uno sulle
  prime righe del programma, o in una funzione che chiama subito, si ferma anche alla
  prima esecuzione.
- Una condizione di breakpoint che non è JavaScript valido segna il breakpoint come
  rifiutato, e la console dice perché, una volta.
- I processi figli e i worker thread mostrano tutti i loro thread. La riga di stato
  nomina il file in cui si è fermato un thread, per esempio *Sospeso in worker.js —
  parent.js*.
- **Esegui il debug del test al cursore** (`test.debugAtCaret`) esegue il test al cursore
  con il runner del pacchetto (vedi [Test](#tests)) e si ferma ai suoi
  breakpoint: Jest in un solo processo (`--runInBand`), Vitest con i suoi worker
  collegati man mano che si avviano, o `node --test` con un pattern sul nome.
- **Deno.** Debug su un file di un [progetto Deno](#running) lo esegue con
  `deno run` (`deno test` per un test, o Esegui il debug del test al cursore) con
  `--inspect-wait`, e vscode-js-debug si collega a esso.
- Le [configurazioni di esecuzione](/docs/run-debug#run-configurations) **Script Node.js** e **Script npm**
  possono essere sottoposte a debug, avviate come le avvia Esegui.

**App Electron.** In un pacchetto le cui dipendenze nominano `electron`, con
Electron installato in `node_modules`, Debug sul file principale dell'app (il
`main` del pacchetto) o su qualsiasi file che carica `electron` (un modulo di finestra, uno
script di preload) fa il debug dell'intera app, come fanno insieme le configurazioni *Electron: Main* e
*Electron: Renderer* di VS Code: il processo principale sotto il
debugger, e le finestre dell'app collegate, in una seconda sessione. I breakpoint
si fermano sia nei file del processo principale sia negli script delle pagine, e **Interrompi**
termina entrambe le sessioni e l'app. Gli argomenti impostati da **File: Esegui con
argomenti…** vanno a Electron. *Esegui file* sugli stessi file avvia l'app, come
fa `npm start` (`electron .`). Electron scarica il suo programma la prima volta
che si avvia, non con `npm install`; fino ad allora Editora lo dice, e
`npx install-electron` nella cartella dell'app (o un `npm start`) lo scarica.

**Collegarsi a un programma in esecuzione.** Avvia Node.js con `--inspect` (per esempio
`node --inspect server.js`), poi esegui **Debug: Collega a un programma in esecuzione…**
(`debug.attach`) su un file JavaScript o TypeScript. Chiede l'`host:port`
dell'inspector, come `localhost:9229`. Una volta collegato, la console
nomina l'indirizzo, per esempio *Collegato a 127.0.0.1:9229.* Un programma avviato con `--inspect-brk` aspetta
prima della sua prima riga; collegarsi non lo avvia, quindi premi Continua. L'elenco
degli indirizzi precedenti è solo per una JVM: su un file JavaScript o TypeScript,
Collega e **Debug: Ricollega** chiedono entrambi l'indirizzo dell'inspector.
[Collega a un processo](/docs/debugging-sessions#attach-to-process) elenca invece i programmi Node.js avviati con
`--inspect`, così non ti serve l'indirizzo.

vscode-js-debug stesso richiede Node.js 18 o successivo per girare. Un Node.js più vecchio
scelto per un progetto esegue comunque il programma, mentre vscode-js-debug gira sul
Node.js 18 o successivo più recente che nvm ha, altrimenti su `node` nel tuo `PATH`. Quando
vscode-js-debug non riesce ad avviarsi, o non viene trovato un Node.js abbastanza recente, Debug lo dice
invece di fermarsi senza una parola. **Installa…** nella scheda JavaScript
installa solo vscode-js-debug v1.117.0, una versione testata con Editora.

## Debug in un browser

**Debug: Esegui il debug nel browser…** (`debug.browser`, in **Esegui ▸ Avvia e collega**)
apre una pagina web in Chrome, Edge o un altro browser Chromium (Chromium, Brave,
Vivaldi) con vscode-js-debug, o in Firefox con vscode-firefox-debug, come fa
VS Code. I breakpoint negli
script della pagina la fermano, con le sue variabili, lo stack delle chiamate, l'output della console, il passo passo e
la valutazione come per un programma Node.js, e tramite le source map si ferma anche un breakpoint nel
tuo sorgente TypeScript o del framework. L'elenco offre il file HTML
nell'editor (*Questa pagina: …*), le pagine di cui hai fatto il debug in precedenza, e **Un'altra
pagina…**, che chiede un URL, come il `localhost:5173` del tuo server di sviluppo.

**Debug: Avvia / Continua** (`debug.start`) su un file HTML serve la sua cartella come fa
l'[anteprima in tempo reale](/docs/html-live-preview) e apre la pagina nel
browser. Un file HTML accetta breakpoint nei suoi script inline.

**Debug: Collega al browser…** (`debug.attachBrowser`, anche in **Esegui ▸ Avvia
e collega**), o **Debug: Collega a un programma in esecuzione…** su un file HTML,
si collega a un Chrome o Edge avviato con `--remote-debugging-port=9222`; chiede
la porta. Con Firefox scelto, si collega a un Firefox avviato con
`-start-debugger-server 6000`, il cui `about:config` consente il debug remoto
(`devtools.debugger.remote-enabled` e `devtools.chrome.enabled` attivi,
`devtools.debugger.prompt-connection` disattivato). Una configurazione
`chrome`, `msedge` o `firefox` di [launch.json](/docs/debugging-sessions#launchjson-configurations)
avvia o si collega come fa in VS Code.

Il browser gira con un profilo di Editora, mantenuto tra le sessioni, così
una pagina in cui hai effettuato l'accesso resta connessa e il tuo profilo di tutti i giorni non viene toccato.
Interrompi chiude il browser. **Esegui il debug delle pagine web in**, nella scheda JavaScript di
**Impostazioni → Debug**, sceglie il browser; **Automatico** prende il browser dell'anteprima
HTML quando è un browser Chromium, altrimenti il primo tra Chrome, Edge,
Chromium, Brave e Vivaldi che è installato, e Firefox quando è l'unico.
Quando il browser scelto non viene trovato, ne viene usato un altro e la barra di stato
lo dice. Safari non può essere sottoposto a debug in questo modo.

**Firefox** richiede il suo debugger, vscode-firefox-debug (l'adattatore di
*Debugger for Firefox* di VS Code), che gira su Node.js: la scheda **Firefox (vscode-firefox-debug)** di
**Impostazioni → Debug** lo trova come impostato lì, altrimenti nell'installazione di Editora,
altrimenti nell'estensione di VS Code, e il suo **Installa…** scarica la versione 2.15.0.
Anche Firefox gira con un profilo di Editora, mantenuto tra le sessioni. Un'istruzione
`debugger;` si ferma in Firefox come in Chrome; i suoi breakpoint di
eccezione sono *Tutte le eccezioni*, *Eccezioni non intercettate* e *Debugger
Statements*, l'ultimo attivo per impostazione predefinita.

Il browser ha 30 secondi per avviarsi; il `timeout` di una configurazione launch.json
imposta un altro limite. Quando il debugger rinuncia al browser, o il
browser esce durante l'avvio, la barra di stato lo dice e la console Debug
mostra l'errore del debugger stesso.
