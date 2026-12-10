---
title: Adattatori di debug e debug remoto
description: "Installare l'adattatore di debug di ogni linguaggio, aggiungere un debugger tuo, e fare il debug su un host remoto, in un container o in WSL."
source: d94fc307fdb8
---

Fa parte di [Debug](/docs/debugging), che avvia una sessione, descrive la finestra Debug ed elenca ogni comando del debugger.

Da dove viene ogni debugger, come aggiungerne uno tuo, e come fare il debug di un
programma su un'altra macchina, in un container o in WSL.

## Installare gli adattatori

Gli adattatori non sono inclusi. Le schede della maggior parte dei linguaggi in **Impostazioni → Debug**
hanno un pulsante **Installa…** che scarica ciò che manca nella tua cartella di configurazione:
per Java e Python, l'adattatore insieme al suo language server. Le stesse
installazioni sono tre comandi della palette:

| Comando | Installa | Richiede |
| --- | --- | --- |
| **Installa: Supporto al linguaggio Java** (`install.javaSupport`) | jdtls e il plugin java-debug di Microsoft | `tar`, e un JDK per eseguire `jdtls` |
| **Installa: Supporto al linguaggio Python (Pyright, debugpy)** (`install.pythonSupport`) | Pyright e debugpy | Python con `pip` per debugpy; Node.js con `npm` per Pyright |
| **Installa: Supporto per TypeScript / JavaScript (Node.js)** (`install.jsSupport`) | `typescript-language-server` 5.3.0 con TypeScript 5.9.3, e vscode-js-debug v1.117.0 | Node.js con `npm`, e `tar` |

Le schede Java e Python della pagina **Impostazioni → Debug** hanno lo stesso
pulsante **Installa…**; il pulsante **Installa…** della scheda JavaScript installa solo
vscode-js-debug. Il pulsante **Installa…** della scheda **Go (Delve)** esegue `go install` per
Delve, quello della scheda **Rust, C e C++ (CodeLLDB)** scarica CodeLLDB, quello della scheda **C#
(netcoredbg)** scarica netcoredbg, quello della scheda **Ruby (rdbg)** esegue
`gem install` per la gem debug, quello della scheda **PHP (Xdebug)** scarica PHP
Debug, e quello della scheda **Bash (bashdb)** scarica Bash Debug con il suo bashdb, quello della scheda
**Lua (local-lua-debugger)** scarica Local Lua Debugger, quello della scheda
**Firefox (vscode-firefox-debug)** scarica vscode-firefox-debug, e quello della scheda
**Elixir (ElixirLS)** scarica ElixirLS. Il debugger di Dart arriva con
l'SDK di Dart, e quello di PowerShell (PowerShell Editor Services) lo installi
tu, quindi queste due schede non hanno Installa…. Vedi
[Debug di Go](/docs/go#debugging), [Debug di Rust](/docs/rust#debugging),
[Debug di C#](/docs/csharp#debugging), [Debug di Ruby](/docs/ruby#debugging),
[Debug di PHP](/docs/php#debugging), [Debug di Bash](/docs/shell#debugging),
[Debug di Lua](/docs/lua#debugging), [Debug di Dart](/docs/dart#debugging),
[Debug in Firefox](/docs/javascript-typescript#debugging-in-a-browser),
[Debug di Elixir](/docs/elixir#debugging) e
[Debug di PowerShell](/docs/powershell#debugging). Un'installazione scarica solo ciò che manca. Quando manca il
runtime di uno strumento, gli altri vengono comunque installati e la barra di stato indica quello
in attesa (debugpy si installa senza Node.js, per esempio). Quando Python non ha
`pip`, l'errore lo dice. Dopo che un debugger è stato installato mentre il debug è disattivato, la
barra di stato dice dove attivarlo.

Editora non installa questi runtime al posto tuo. Un server o un adattatore scaricato
viene verificato rispetto a uno SHA-256 fissato o a quello indicato dal suo editore (Open VSX
per il plugin java-debug), e uno che non corrisponde non viene installato. Viene
estratto accanto alla versione installata e la sostituisce solo quando è
completo, così un'installazione non riuscita lascia al suo posto quella funzionante.

Per installare invece un adattatore a mano, il repository di Editora ha uno script
di supporto per ciascuno:

- **Java**: il plugin java-debug di Microsoft (aggiunto sopra `jdtls`),
  `scripts/install-java-debug.sh`. Se la tua distribuzione di `jdtls` include già
  e carica java-debug da sé (quella di Homebrew lo fa), Editora lo rileva e non ha bisogno
  di una seconda copia.
- **Python**: `debugpy`, `scripts/install-debugpy.sh`.
- **JavaScript**: vscode-js-debug, `scripts/install-js-debug.sh`.

**Impostazioni → Debug** mostra la scheda di un solo linguaggio alla volta: sceglilo in
**Linguaggio**, sotto **Abilita il debug (DAP)**. Le schede comuni a tutti i linguaggi
lo seguono. Una ricerca nelle Impostazioni ignora la scelta e mostra le
impostazioni corrispondenti di ogni linguaggio.

La scheda di ogni linguaggio ha una riga **Rilevato**, per esempio
*debugpy: trovato (/usr/bin/python3)* (l'interprete che ha debugpy) o
*js-debug: non trovato*, anche mentre il debug di quel linguaggio è disattivato.
Ogni scheda tranne quella di Python ha anche il campo del percorso dell'adattatore con **Sfoglia…** (C
e C++ usano il percorso di CodeLLDB di Rust, oppure il **Percorso di GDB**), e ogni scheda tranne quella di
Java un interruttore che attiva o disattiva il debug di quel
linguaggio. Mentre **Abilita il debug (DAP)** è disattivato, le schede sono disattivate e
una nota dice di attivarlo. Python non ha lì un campo per il percorso: debugpy gira sotto
un interprete Python, e l'**Interprete Python (predefinito per Esegui, Debug e
intelligenza del codice)** si trova nella scheda Python di **Impostazioni → LSP**, che resta
modificabile con il debug disattivato. È il Python usato quando un progetto non ha un
interprete proprio, e quello che esegue debugpy quando l'interprete del progetto
non riesce a importarlo. Un collegamento in cima alla pagina Debug porta
lì.

![Il selettore Linguaggio di Impostazioni → Debug impostato su Go (Delve), e sotto la scheda Go (Delve): Abilita il debug Go (Delve) attivo, un campo Percorso di Delve (dlv) vuoto con Sfoglia…, e Rilevato dlv: trovato (/home/ada/go/bin/dlv) con il pulsante Installa che indica Installato](/screenshots/docs/debug-settings-go.png "La scheda Go: Delve trovato dove lo mette go install.")

![Il selettore Linguaggio di Impostazioni → Debug aperto, che elenca Java, Python, JavaScript (Node.js), Go (Delve), Rust, C e C++ (CodeLLDB), C# (netcoredbg), Ruby (rdbg), PHP (Xdebug), Bash (bashdb), Dart e Flutter, Lua (local-lua-debugger), Firefox, Elixir (ElixirLS) e PowerShell (PowerShell Editor Services), con C# scelto; dietro, la scheda C# (netcoredbg) con il suo interruttore Abilita, il campo Percorso di netcoredbg e un pulsante Installa…](/screenshots/docs/debug-settings-languages.png "Un linguaggio alla volta: il selettore Linguaggio elenca ogni linguaggio con un debugger.")

## Adattatori di debug tuoi

Qualsiasi programma che parli il Debug Adapter Protocol può fare il debug in Editora, come
`lldb-dap` o il debugger proprio di un linguaggio. **Debug: Modifica gli adattatori di debug**
(`debug.editCustomAdapters`, in **Esegui ▸ Debugger**) apre
`debug-adapters.json` nella tua [cartella di configurazione](/docs/configuration#config-directory),
scritto con un esempio commentato la prima volta. Ogni adattatore indica:

- `type`: il nome con cui lo usa una configurazione di launch.json. Non può essere uno dei
  tipi che Editora gestisce da sé, come `lldb`, `node`, `chrome` o
  `bashdb`; per un adattatore che ne indica uno, la barra di stato lo dice.
- `command`: il programma e i suoi argomenti, come elenco.
- `transport`: come Editora comunica con esso: `stdio` (il predefinito), `port` (Editora
  sceglie una porta libera e la mette dove il comando dice `{port}`), oppure `announce`
  (l'adattatore stampa la porta su cui è in ascolto; `announce` è un pattern il cui
  primo gruppo è la porta).
- `languages`: i tipi di file di cui F5 fa il debug con esso, come `["zig"]`.
- `name` e `adapterID`, facoltativi.
- `launch`: ciò che F5 gli invia, con le variabili di VS Code compilate. Un adattatore
  senza di esso viene avviato solo da una configurazione di launch.json.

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

Un progetto [attendibile](/docs/trusted-folders) può portare i propri in
`.editora/debug-adapters.json`; sostituiscono i tuoi dello stesso tipo. Una voce
che non si può leggere viene indicata nella barra di stato, e le altre funzionano comunque.

## Debug su un host remoto

Un file in una [cartella remota](/docs/remote) viene sottoposto a debug sul suo host, quando quell'host
[può eseguire comandi](/docs/remote#allowing-a-host-to-run-commands), con
breakpoint, esecuzione passo passo, variabili e stack delle chiamate come per un file locale.
I breakpoint di un file remoto vengono conservati tra una riconnessione e l'altra. Il remoto è in Beta.

- **Python** esegue debugpy sull'host, che ha bisogno del proprio
  (`pip install debugpy`). Il programma stesso gira lì come lo esegue Esegui: nell'ambiente
  virtuale del progetto sull'host, altrimenti con il **Python per Esegui e i test** dell'host,
  con la radice del progetto e `src/` in `PYTHONPATH`. debugpy
  gira con il **Python per il debug** dell'host. L'output del programma raggiunge
  la console di debug, ma il programma non può leggere lì l'input digitato.
- **JavaScript** esegue vscode-js-debug e `node` sull'host, dalla
  cartella del pacchetto dello script lì, come fa Esegui. L'output del programma raggiunge la
  console di debug, ma il programma non può leggere lì l'input digitato.
- **Java** in un progetto Maven o Gradle passa per il `jdtls` dell'host: Debug,
  Esegui il debug della classe principale, Collega (dove `localhost` è l'host), Debug dei test, e una
  configurazione salvata. Editora copia il suo plugin java-debug in
  `~/.cache/editora` sull'host. Un file Java fuori da un progetto viene compilato sull'host
  per il debugger.

Le posizioni degli adattatori si possono impostare per host in Impostazioni → Remoto (**Python per
il debug**, **Debugger JavaScript (vscode-js-debug)**, **Node.js**,
**JAR del plugin java-debug**). Gli altri
linguaggi non si possono ancora sottoporre a debug su un host.

Anche una configurazione Java che gira su una [distribuzione](/docs/deployments#debugging-on-a-deployment)
viene sottoposta a debug sul suo host: il programma parte lì e il debugger si collega
tramite un tunnel, con i breakpoint nei file locali.

## Debug in un container o in WSL

Un progetto i cui strumenti [girano in un container](/docs/remote#tools-in-a-container)
o [in una distribuzione WSL](/docs/remote#tools-in-wsl-windows) viene sottoposto a debug lì,
come su un host remoto: Python con il debugpy installato lì (il programma nell'ambiente
virtuale del progetto lì, come lo usa Esegui), JavaScript con
vscode-js-debug e `node` lì, e Java tramite il jdtls che gira lì, con
il plugin java-debug di Editora copiato in `~/.cache/editora`. Un file Java fuori
da un progetto viene compilato lì per il debugger. La porta del debugger all'interno viene
raggiunta da qui qualunque sia la rete del container, tramite un relay che richiede
`nc`, `bash` o `python3` all'interno (vedi
[Porte e debugger](/docs/remote#ports-and-debuggers)). Container e WSL
fanno parte del [remoto](/docs/remote), che è in Beta.
