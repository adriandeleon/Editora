---
title: Sessioni di debug e collegamento
description: "Più sessioni contemporaneamente, configurazioni di launch.json, composti, collegamento a un programma in esecuzione o remoto, e apertura di un core dump."
source: 7a7b54d225fe
---

Fa parte di [Debug](/docs/debugging), che avvia una sessione, descrive la finestra Debug ed elenca ogni comando del debugger.

Oltre ad Avvia / Continua e a **Debug del file** sul file corrente, una sessione può
partire da una configurazione di launch.json, da un composto, da un programma già
in esecuzione, da un server di debug remoto o da un core dump.

## Più sessioni

Editora può fare il debug di più programmi contemporaneamente, ciascuno in una sessione propria: un
server e il suo client, oppure un programma e uno dei suoi test. Avvia il debug di
un altro file mentre una sessione è in corso, con F5, **Debug del file** o **Esegui il debug del test al
cursore**, ed Editora chiede che cosa fare:

- **Debug di entrambi** fa il debug del nuovo file in una sessione propria, accanto a quella
  in corso.
- **Ferma ed esegui il debug** ferma la sessione e fa invece il debug del nuovo file.
- **Annulla** lascia le cose come stanno.

![La domanda Fare il debug di un altro file?: main.go è in debug. Fare il debug anche di shelf_test.go in una sessione propria, o fermare main.go e fare il debug di shelf_test.go? con i pulsanti Ferma ed esegui il debug, Annulla e Debug di entrambi](/screenshots/docs/debug-both-question.png "Fare il debug di un altro file mentre una sessione è in corso chiede prima.")

Mentre una sessione è in pausa, F5 la fa continuare invece di chiedere, quindi in quel caso avvia un altro
file con **Debug del file** o **Esegui il debug del test al cursore**. **Debug di entrambi** viene
offerto accanto a una sessione già avviata: mentre una si sta ancora preparando
(la sua build, per esempio), la domanda ha solo **Ferma ed esegui il debug** e **Annulla**.
Chiedere il debug di un file di cui una sessione sta già facendo il debug non avvia nulla: quella
sessione viene mostrata, e la barra di stato lo dice.

Con due o più sessioni, una fila di schede in cima alla finestra Debug ha una
scheda per sessione, con il suo file (o il suo test) e il suo stato, come *main.go ·
sospeso*. Fai clic su una scheda per mostrare quella sessione. Ogni sessione ha la propria console,
stack delle chiamate, variabili e [Cronologia di debug](/docs/debugging-threads#debug-history). La barra degli strumenti, i
tasti del debugger, la riga di esecuzione, i valori inline e gli hover seguono la sessione
mostrata. Una sessione che si ferma viene mostrata da sola, così vedi dove si è fermata;
una fermata su un [breakpoint di registrazione](/docs/debugging-breakpoints#recording-breakpoints) non cambia sessione.
I breakpoint, Silenzia, i breakpoint sulle eccezioni e i valori esadecimali valgono per ogni
sessione.

![La finestra Debug con due sessioni Go: le schede main.go · sospeso e TestCheckoutTotals · sospeso sopra la barra degli strumenti, Interrompi tutte a destra, e la sessione del test mostrata, in pausa alla riga 8 di shelf_test.go con lines e total in Variabili](/screenshots/docs/debug-sessions.png "Un programma e uno dei suoi test, ciascuno in una sessione propria.")

**Interrompi** ferma la sessione mostrata. **Interrompi tutte**, a destra delle schede mentre
sono in corso due o più sessioni, le termina tutte; si trova anche nel menu **Esegui** e nella
palette come **Debug: Interrompi tutte le sessioni** (`debug.stopAll`). Una sessione che
termina conserva la sua scheda e il suo output, contrassegnati *terminata*, finché non chiudi la scheda con
la sua ×, o con **Debug: Chiudi la sessione terminata** (`debug.closeEndedSession`) mentre
è mostrata. **Debug: Cambia sessione di debug…** (`debug.switchSession`) sceglie dalla tastiera
la sessione da mostrare. Una finestra conserva fino a otto sessioni: oltre
questo numero, una nuova prende il posto della più vecchia tra quelle terminate.

Una [configurazione di launch.json](#launchjson-configurations) avviata mentre una
sessione è in corso viene sottoposta a debug accanto a essa, come in VS Code, senza chiedere. Un
[composto](#compounds) avvia più programmi insieme, e i
[sottoprocessi](/docs/python#debugging) di un programma Python ricevono sessioni proprie.

## Configurazioni di launch.json

**Debug: Avvia configurazione…** (`debug.startConfiguration`, in **Esegui ▸ Avvia
e collega**) elenca le configurazioni del file `.vscode/launch.json` del progetto, o
di quello più vicino sopra il file attivo, e i suoi [composti](#compounds), e
avvia quella che scegli come farebbe VS Code. Una configurazione avviata mentre una
sessione è in corso viene sottoposta a debug accanto a essa, in una sessione propria
([Più sessioni](#several-sessions)). Digita per filtrare l'elenco; la configurazione avviata per ultima è
elencata per prima. Senza `launch.json`, la barra di stato lo dice.

| `type` | Debugger |
| --- | --- |
| `lldb`, `codelldb` | CodeLLDB, per Rust, C o C++. Il suo campo `cargo` esegue prima Cargo e fa il debug del programma compilato da Cargo |
| `gdb` | la modalità adattatore di debug propria di GDB (GDB 14 o successivo); si collega tramite `pid` |
| `cppdbg` | GDB, o CodeLLDB quando `MIMode` è `lldb`; si collega tramite `processId` |
| `go` | Delve, con `exec` per un programma che hai compilato tu; `"mode": "remote"` con una `port` si collega a un Delve headless ([Collegarsi a un programma Go remoto](#attach-to-a-remote-go-program)) |
| `debugpy`, `python` | debugpy; un attach si connette al suo indirizzo `connect` |
| `node`, `pwa-node` | vscode-js-debug; un attach si connette ai suoi `address` e `port` |
| `java` | il debugger Java: `mainClass`, `projectName`, `args`, `vmArgs`, `cwd` ed `env`; non può collegarsi (usa [Debug: Collega](/docs/debugging#commands-and-menus)) |
| `coreclr` | netcoredbg, dove `program` è l'assembly compilato; si collega tramite `processId` |
| `rdbg` | rdbg, con `useBundler` per `bundle exec`; un attach si connette a una `debugPort` locale |
| `php` | PHP Debug; senza un `program`, resta in ascolto di Xdebug |
| `bashdb` | Bash Debug, che avvia uno script sotto bashdb; non può collegarsi |
| `lua-local` | [Local Lua Debugger](/docs/lua#debugging), che avvia il suo `program` (`lua` e `file`) con i suoi `args`; non può collegarsi |
| `PowerShell` | [PowerShell Editor Services](/docs/powershell#debugging), che avvia uno `script` (un file o un comando) con i suoi `args`; non può collegarsi |
| `chrome`, `msedge`, `pwa-chrome`, `pwa-msedge` | vscode-js-debug che pilota un [browser](/docs/javascript-typescript#debugging-in-a-browser): un launch richiede un `url` o un `file`; un attach si connette alla sua `port` |
| `firefox` | vscode-firefox-debug che pilota [Firefox](/docs/javascript-typescript#debugging-in-a-browser), avviato o a cui ci si collega |
| `mix_task` | [ElixirLS](/docs/elixir#debugging), che esegue un `task` di Mix con i suoi `taskArgs`; non può collegarsi |

Anche un [adattatore di debug tuo](/docs/debugging-adapters#debug-adapters-of-your-own) viene usato in base al suo
`type`. Qualsiasi altro tipo, come `dotnet` di C# Dev Kit o `dart` dell'estensione
Dart, viene rifiutato con un messaggio; Dart e Flutter partono invece da
[Avvia / Continua](/docs/dart#debugging).

Il file viene letto come lo legge VS Code: commenti e virgole finali sono ammessi,
e le parti `linux`, `osx` e `windows` di una configurazione valgono su quel sistema,
unite al resto (un `env` presente in entrambe ha le variabili di entrambe). Un
`envFile` (sintassi `.env`) viene letto all'avvio della sessione, dopo il
`preLaunchTask`, e le sue variabili vengono aggiunte a `env`, che prevale quando entrambi
ne indicano una, qualunque sia il debugger che esegue la configurazione. Una configurazione
`attach` per Python o Node.js viene inviata così com'è scritta, quindi i suoi
`pathMappings`, `localRoot`/`remoteRoot`, `justMyCode` o `skipFiles` hanno effetto.

- **Variabili:** `${workspaceFolder}`, `${file}` e il resto della famiglia `${file…}`,
  `${relativeFile}`, `${lineNumber}`, `${selectedText}`, `${env:NAME}`,
  `${userHome}` e `${pathSeparator}` vengono compilate. `${input:id}` chiede
  il suo valore una volta per avvio, come elenco da cui scegliere (`pickString`) o come prompt
  (`promptString`), prima che venga eseguito qualcosa. `${command:…}` e `${config:…}` indicano
  comandi e impostazioni propri di VS Code, quindi vengono rifiutate con un messaggio.
- **`preLaunchTask`:** un task di `.vscode/tasks.json` che è un comando `shell` o
  `process` viene eseguito prima, nella console di debug, dopo che Editora ha salvato i
  file modificati della cartella. Il comando è codice della cartella stessa, quindi in una cartella
  che non hai reso attendibile chiede prima di
  [rendere attendibile la cartella](/docs/trusted-folders), indicando il comando;
  se rifiuti non viene eseguito nulla. **Riavvia** esegue di nuovo il task. Gira nella
  cartella indicata dal suo `options.cwd`, con il suo `options.env`, e anche un `${input:…}`
  che usa viene chiesto. Qualsiasi altro tipo di task, o uno con `dependsOn`,
  non viene eseguito: la barra di stato dice di eseguirlo prima tu. Nemmeno un
  task in background (`isBackground`, un watcher o un server), che non termina mai:
  avvialo tu, poi avvia la sessione.
- **`postDebugTask`:** un task di `tasks.json`, degli stessi tipi, che viene eseguito
  quando la sessione termina, nella console di debug dopo l'output del programma.
  **Riavvia** lo esegue prima del `preLaunchTask` e del nuovo avvio, come fa VS Code,
  e avvia di nuovo anche quando il task non riesce.
- **`serverReadyAction`:** Editora osserva l'output del programma in cerca
  dell'indirizzo del server, e la prima volta che lo vede, apre l'indirizzo o
  ne fa il debug:

  ```json
  {
    "name": "Server", "type": "node", "request": "launch",
    "program": "${workspaceFolder}/server.js",
    "serverReadyAction": { "action": "debugWithChrome", "killOnServerStop": true }
  }
  ```

  - `pattern`: un'espressione regolare cercata in ogni riga dell'output, senza
    distinzione tra maiuscole e minuscole, con i codici colore rimossi. È `listening on.* (https?://\S+|[0-9]+)`
    quando la ometti, che corrisponde a «listening on port 3000» e a
    «Now listening on: https://localhost:5001».
  - `uriFormat`: l'indirizzo costruito con ciò che ha catturato il primo gruppo del pattern,
    con `%s` al suo posto. Un numero di porta dà `http://localhost:%s` e
    un indirizzo dà sé stesso. Un pattern senza gruppi usa `uriFormat` così com'è.
  - `action`: `openExternally` (il predefinito) apre l'indirizzo nel tuo
    browser. `debugWithChrome` e `debugWithEdge` lo aprono in Chrome o Edge
    nel debugger, in una sessione accanto a quella del server, con `webRoot`
    (la cartella dell'area di lavoro, se non la imposti) per gli script della pagina.
    `startDebugging` avvia un'altra configurazione: quella chiamata `name`, oppure
    quella data come `config`.
  - `killOnServerStop`: quando la sessione del server termina, si ferma anche la sessione
    avviata dall'indirizzo.

  La console di debug dice che cosa è stato fatto con l'indirizzo. L'output del programma
  viene osservato solo nella console di debug: un programma che esegui in una scheda Terminale
  ([input del programma](/docs/debugging#program-input-in-the-debug-console)) non viene osservato.

## Composti

Un composto avvia più configurazioni insieme, ciascuna in una sessione
propria ([Più sessioni](#several-sessions)), nell'ordine in cui le elenca: un
server e il suo client, per esempio. Proviene dal file `.vscode/launch.json` del progetto,
oppure dalle configurazioni di esecuzione salvate del progetto stesso.

Un **composto di launch.json** è una voce `compounds`, letta come la legge VS Code.
**Debug: Avvia configurazione…** lo elenca accanto alle configurazioni, come
*composto · 2 configurazioni*:

```json
{
  "version": "0.2.0",
  "configurations": [
    { "name": "Server", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/server.py" },
    { "name": "Client", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/client.py" }
  ],
  "compounds": [
    { "name": "Server and client", "configurations": ["Server", "Client"], "stopAll": true }
  ]
}
```

- `configurations`: le configurazioni che avvia, per nome.
- `preLaunchTask`: un task che viene eseguito una volta, prima di tutte. Il
  `preLaunchTask` proprio di ogni configurazione viene comunque eseguito prima di quella configurazione.
- `stopAll`: fermare una sessione del composto le ferma tutte.

Un `${input:…}` usato da più delle sue configurazioni viene chiesto una volta sola. Quando un
composto indica una configurazione che non è nel file, non parte nulla, e la
barra di stato indica quella mancante.

Un **composto di configurazioni di esecuzione** fa il debug insieme delle
[configurazioni di esecuzione](/docs/run-debug#run-configurations) salvate del progetto. **Debug: Modifica
composti…** (`debug.editCompounds`, in **Esegui ▸ Avvia e collega**) apre la
finestra **Composti**: i composti del progetto a sinistra e, per quello
selezionato, il suo **Nome**, le **Configurazioni di esecuzione da eseguire in debug insieme** da spuntare,
e **Fermarne una le ferma tutte**. **Aggiungi** (`debug.addCompound`) crea un composto, **Rimuovi**
lo elimina, e **Debug** lo avvia. Ogni modifica viene salvata mentre la fai, con
il progetto. Le configurazioni spuntate partono nell'ordine in cui sono elencate le configurazioni
di esecuzione, ciascuna sottoposta a debug come fa **Debug: Configurazione di
esecuzione…**, quindi ognuna deve essere di un tipo che si può sottoporre a debug (vedi
[Che cosa può avviare una configurazione](/docs/run-debug#what-a-configuration-can-launch)).

![La finestra Composti: un composto chiamato Server and worker a sinistra; a destra il suo Nome, l'elenco Configurazioni di esecuzione da eseguire in debug insieme con API server e Restock worker spuntate e Web client e Price check no, Fermarne una le ferma tutte spuntato, e i pulsanti Aggiungi, Rimuovi, Debug e Chiudi](/screenshots/docs/debug-compounds.png "Un composto di due configurazioni di esecuzione salvate, creato in Debug: Modifica composti….")

**Debug: Avvia composto…** (`debug.startCompound`, in **Esegui ▸ Avvia e collega**) elenca
entrambi i tipi, prima quelli del progetto. Digita per filtrare; **Nuovo composto…**, ultimo
nell'elenco, apre la finestra Composti su uno nuovo.

Le sessioni di un composto compilano contemporaneamente. Quando il composto le ferma
tutte, **Interrompi** in una qualsiasi delle sue sessioni ferma ognuna di quelle ancora in esecuzione.
**Interrompi tutte** ferma ogni sessione, di un composto o no, e un programma che termina
da solo termina solo la propria sessione.

## Collega a un processo

**Debug: Collega a un processo…** (`debug.attachToProcess`, in **Esegui ▸ Avvia e
collega**) elenca i programmi Java, Node.js, Python, Go, Rust, C e C++
in esecuzione su questa macchina con il tuo utente, così puoi collegarti a uno senza digitarne l'indirizzo.
È anche l'ultima riga, *Un programma di questa macchina…*,
dell'[elenco Collega](/docs/java#starting-a-java-session) che un file Java mostra una volta che il progetto
si è già collegato in precedenza. Digita per filtrare l'elenco. I programmi in ascolto di un
debugger vengono per primi:

- una **JVM** avviata con l'agente JDWP come server su una porta fissa, come
  `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005` (o
  `-Xrunjdwp:…`). A una JVM avviata con `server=n` o `address=0` non ci si può
  collegare;
- un **Node.js** avviato con `--inspect`, `--inspect-brk` o `--inspect-wait`
  (porta 9229, a meno che non ne indichi un'altra);
- un programma **Python** avviato sotto debugpy con
  `python -m debugpy --listen 5678 app.py`;
- qualsiasi programma **Go**, su Linux e macOS. Delve si collega tramite il suo id
  di processo, quindi non serve alcun flag; Editora riconosce un programma Go leggendone
  l'eseguibile;
- un programma **Rust**, **C** o **C++** compilato con le informazioni di debug, su
  Linux. CodeLLDB si collega tramite il suo id di processo. Editora distingue un programma Rust
  da uno C o C++, elencato come *Nativo (C, C++)*, leggendone
  l'eseguibile. Un programma compilato senza informazioni di debug non viene elencato.

Ogni riga indica la classe principale, il jar, lo script o il programma e l'id del processo, e
sotto il tipo di programma e dove è in ascolto, come *Java · in ascolto
su localhost:5005*, *Go · Delve si collega tramite l'id del processo* o *Nativo (C, C++) ·
CodeLLDB si collega tramite l'id del processo*. Anche un programma di questi tipi avviato senza debug viene
elencato, con ciò con cui avviarlo invece: *non avviato per il debug
(avvialo con --inspect)*. Scegliere una riga del genere dice la stessa cosa nella barra di stato
e non collega nulla. Se nessuno di questi programmi è in esecuzione, l'elenco lo dice.

![L'elenco Collega a un processo sopra Main.java: com.example.inventory.InventoryServer (pid 11), Java · in ascolto su localhost:5005; server.js (pid 13), Node.js · in ascolto su localhost:9229; worker.py (pid 15), Python · in ascolto su localhost:5678; poi com.example.inventory.ReportJob (pid 12) e watch.js (pid 14), non avviati per il debug, ciascuno con ciò con cui avviarlo](/screenshots/docs/debug-attach-to-process.png "Collega a un processo: prima i programmi in ascolto di un debugger, poi quelli avviati senza debug.")

Scegliere un programma in ascolto vi collega il debugger giusto e apre la
finestra Debug. **Interrompi** scollega: il programma continua a girare, e puoi collegarti
di nuovo.

- **Java** si collega come fa [Collega a un programma in esecuzione](/docs/java#starting-a-java-session),
  tramite un file Java del progetto del programma: la scheda attiva se lo è,
  altrimenti la prima scheda Java aperta. Senza file Java aperti, la barra di stato
  ti chiede di aprirne uno, perché il debugger trova le classi del programma tramite
  quel file. L'indirizzo viene aggiunto all'elenco Collega del progetto, così
  **Debug: Ricollega** vi ritorna.
- **Node.js** si collega tramite vscode-js-debug, come fa
  [Collegarsi a un programma in esecuzione](/docs/javascript-typescript#debugging).
- **Python** si connette al debugpy dentro il programma, quindi Editora non ha bisogno
  di un debugpy proprio. A un programma in ascolto solo su un altro indirizzo di rete di
  questa macchina, non su `localhost`, non ci si può ancora collegare.
- **Go** collega [Delve](/docs/go#debugging) al processo, con i breakpoint
  dei file Go del progetto. Su Linux, un debugger può collegarsi a un programma che
  non ha avviato solo quando `kernel.yama.ptrace_scope` è 0, cosa che molte
  distribuzioni non impostano come predefinita; `sudo sysctl kernel.yama.ptrace_scope=0`
  lo imposta fino al riavvio successivo. Non su Windows.
- **Rust, C e C++** collegano [CodeLLDB](/docs/rust#debugging) al processo tramite
  il suo id di processo. Vale la stessa impostazione `ptrace_scope`. Un programma macOS tiene le sue informazioni di debug
  fuori dall'eseguibile, quindi lì non viene elencato.

## Collegarsi a un programma remoto

**Debug: Collega a un programma remoto…** (`debug.attachRemote`, anche in **Esegui ▸
Avvia e collega**) fa il debug di un programma C, C++ o Rust che gira su un'altra
macchina, in un container o su una scheda sotto un server di debug: avvialo lì
con `gdbserver :2345 ./app` (o `lldb-server gdbserver :2345 ./app`). Editora
chiede l'indirizzo del server, come `board:2345` (una porta da sola indica questa
macchina), poi il programma qui: la stessa build, con i suoi simboli di debug,
così il debugger ne conosce le funzioni e le righe di sorgente. Infine, quando il programma
è stato compilato in un'altra cartella laggiù, come `/build/app` in un container,
indica quella cartella, e lasciala vuota quando i percorsi sono gli stessi: il debugger
la fa allora corrispondere al tuo progetto (o alla cartella del programma) così i tuoi breakpoint
vengono associati e ogni fermata apre il file qui. Le risposte vengono riproposte la
volta successiva.

C e C++ si collegano con il debugger scelto per loro in **Impostazioni →
Debug** (CodeLLDB o GDB); Rust con CodeLLDB. Il server trattiene il
programma prima della sua prima istruzione: Editora lo lascia proseguire fino ai tuoi
breakpoint invece di mostrare quella fermata. **Interrompi** termina il programma, e con esso
il server.

Una configurazione `cppdbg` di [launch.json](#launchjson-configurations) con
`miDebuggerServerAddress`, o un attach `gdb` con un `target`, si collega allo
stesso modo, come in VS Code. Il suo `sourceFileMap` fa corrispondere le cartelle, sia con GDB sia con
CodeLLDB (una configurazione `lldb` ha il `sourceMap` proprio di CodeLLDB):

```json
"sourceFileMap": { "/build/app": "${workspaceFolder}" }
```

## Collegarsi a un programma Go remoto

**Debug: Collega a Delve remoto…** (`debug.attachRemoteGo`, anche in **Esegui ▸
Avvia e collega**) fa il debug di un programma Go che gira sotto il server headless di Delve
su un'altra macchina, in un container o su questa. Avvialo lì con:

```sh
dlv debug --headless --listen=:2345 --accept-multiclient ./cmd/app
```

`dlv exec --headless … ./app` esegue un binario che hai compilato (con
`-gcflags="all=-N -l"` per il miglior passo passo), e
`dlv attach --headless … <pid>` prende un programma già in esecuzione. Editora chiede l'indirizzo
del server, come `box:2345` (una porta da sola indica questa macchina). Quando il
programma è stato compilato da un'altra cartella laggiù, come `/app` in un
container, indica poi quella cartella, e lasciala vuota quando i percorsi sono gli
stessi: Delve fa allora corrispondere i file del tuo progetto a quella cartella e viceversa, così i tuoi
breakpoint vengono associati e ogni fermata apre il file qui. Entrambe le risposte vengono riproposte
la volta successiva. Per questo Editora non ha bisogno di un Delve proprio: parla con
il server.

Delve tiene il programma in attesa finché non ti colleghi; poi prosegue fino ai tuoi
breakpoint. **Interrompi** toglie i tuoi breakpoint, lascia proseguire il programma e
si scollega. Con `--accept-multiclient` il server resta, così puoi collegarti di
nuovo più tardi; senza, il server termina quando interrompi, e termina con sé un programma che ha
avviato (`dlv debug`, `dlv exec`).

Una configurazione `go` di [launch.json](#launchjson-configurations) con
`"mode": "remote"`, una `port` e, se non è questa macchina, un `host`,
si collega allo stesso modo, come in VS Code; il suo `substitutePath` fa corrispondere le cartelle:

```json
{
  "name": "Container",
  "type": "go",
  "request": "attach",
  "mode": "remote",
  "host": "127.0.0.1",
  "port": 2345,
  "substitutePath": [{ "from": "${workspaceFolder}", "to": "/app" }]
}
```

## Aprire un core dump

**Debug: Apri core dump…** (`debug.openCoreDump`, anche in **Esegui ▸ Avvia e
collega**) apre il file core lasciato da un programma **Go**, **C**, **C++** o **Rust**
andato in crash, o uno creato con `gcore`, come fanno GoLand e CLion. Scegli
il file core; su Linux il programma di cui è la memoria è indicato dentro il
core, quindi Editora lo trova. Altrimenti, o quando il programma è stato spostato nel frattempo,
Editora chiede anche il programma. Un core Go si apre in [Delve](/docs/go#debugging),
gli altri in [CodeLLDB](/docs/rust#debugging).

La sessione si apre ferma nel punto in cui il programma è andato in crash, con il segnale nella
riga di stato della finestra Debug, come *Core dump: SIGSEGV…*. La fermata mostra il
primo frame nel codice del programma stesso, non il frame del runtime o della libreria C
che ha sollevato il segnale, quindi la riga disegnata come crash è la tua. Ogni
thread è presente con il suo stack delle chiamate e le sue variabili, e
la [valutazione](/docs/debugging-values#evaluating-expressions), le [espressioni di controllo](/docs/debugging-values#watches), la
[vista Thread](/docs/debugging-threads#threads-view) e il [dump dei thread](/docs/debugging-threads#thread-dump) funzionano come a qualsiasi
fermata.

Un core è la memoria di un programma terminato, quindi non può essere eseguito: Continua,
i passi, Esegui fino al cursore, Salta alla riga, Riavvia il frame e Riprendi il thread sono
disattivati, e i loro tooltip e la palette dei comandi dicono perché. Una
[configurazione di launch.json](#launchjson-configurations) che apre un core, come
`"mode": "core"` di Delve, viene trattata allo stesso modo.
