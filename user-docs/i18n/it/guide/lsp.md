---
title: Language server (LSP)
description: "29 language server: come Editora li trova e li installa, le radici dell'area di lavoro, i server su un host remoto o in un container, e cosa fare mentre uno lavora."
source: 0c6455c3e758
---

Editora parla il **Language Server Protocol**, quindi con un server installato
ottieni una vera comprensione del linguaggio. LSP è **attivo per impostazione
predefinita**: ogni server si avvia appena è installato, e un file il cui server
manca propone di installarlo. In una cartella che non hai reso attendibile, i
server che eseguirebbero la build del progetto aspettano
(vedi [Server che caricano la build di un progetto](#servers-that-load-a-projects-build)).
L'interruttore generale è **Abilita LSP (language server)** in **Impostazioni → LSP**.

Questa pagina spiega come trovare, installare ed eseguire i server. Ciò che ogni server
offre è in [Navigare e leggere il codice](/docs/lsp-navigation) e
[Modificare il codice con un server](/docs/lsp-editing). Ciò che è specifico di un linguaggio
(le impostazioni del suo server, i refactoring aggiuntivi, la configurazione del progetto, l'esecuzione e il
debug) è nella pagina di quel linguaggio: [Java](/docs/java),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[HTML](/docs/html), [CSS & JSON](/docs/html-css-json), [XML & pom.xml](/docs/xml),
[Shell & Bash](/docs/shell), [Kotlin](/docs/kotlin), [Groovy](/docs/groovy),
[Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure), [Go](/docs/go),
[Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[PowerShell](/docs/powershell), [Dart](/docs/dart), [Lua](/docs/lua) e
[Typst](/docs/typst#language-server). I linguaggi il cui server non richiede nulla
di particolare (YAML, TOML, Dockerfile, SQL, Terraform e Astro) sono descritti
in [Server senza una pagina propria](#servers-without-a-page-of-their-own).

## Mentre il server lavora

I server che segnalano il lavoro di lunga durata tramite il canale di avanzamento di LSP (jdtls
che importa e indicizza un progetto, gopls che carica i pacchetti, il primo
controllo di rust-analyzer) muovono la barra di caricamento della barra di stato e mostrano cosa stanno facendo, con un
titolo e una percentuale, nell'area dei messaggi. Ogni messaggio inizia con il nome del
server da cui proviene, per esempio `bash-language-server: …`.

L'avvio termina con una riga che dice che ha finito, come
`jdtls: Loaded and ready`. Compare quando il server è pronto e non ha avuto lavoro in sospeso per
un momento; per jdtls è dopo l'importazione del progetto, non al suo "Ready"
precedente. Da quel momento il lavoro in background (la diagnostica dopo una modifica, una ricerca) viene
mostrato solo se è ancora in corso dopo quell'istante, e il lavoro che è stato mostrato
termina con un'altra riga di pronto, così l'ultima riga non sembra mai un lavoro lasciato
a metà. Il lavoro che un server pronto ha iniziato ma non ha mai segnalato come concluso si considera
finito quando il server è rimasto in silenzio per 30 secondi, quindi la riga di pronto, e la
fine della barra di caricamento, arrivano sempre. Una riga che ripete quella appena mostrata viene
saltata.

La voce **LSP** della barra di stato indica il server del file in primo piano e cosa sta
facendo: **LSP: jdtls · in avvio**, **· al lavoro** mentre importa o indicizza,
**· non risponde** quando le sue richieste scadono, e niente dopo il nome
quando è pronto. Quando il server è stato abbandonato (continuava a bloccarsi, falliva le
richieste o si rifiutava di avviarsi) la voce resta, contrassegnata, come **· fermo**. Fai
clic su di essa per un menu: riavviare quel server, mostrarne il log, aprire Problemi, Doctor o le sue
impostazioni. La barra di caricamento segue lo stesso server: il server di un altro file che
finisce il suo lavoro non la ferma.

*LSP: Mostra il log del server…* (`lsp.showServerLog`) apre ciò che ha detto un server, quello del
file attivo a meno che tu ne scelga un altro: ciò che ha scritto su stderr, ogni messaggio
di log che ha inviato (anche quelli Info, che il log dell'applicazione tralascia) e
i suoi avvisi. Un server che si è bloccato o è stato fermato conserva il suo ultimo log finché
non termina un altro dello stesso tipo.

Le modifiche esterne ai file vengono inoltrate ai server in esecuzione, così il modello del
progetto di un server resta aggiornato dopo un `git checkout`, un cambio di ramo, una build da riga di comando
o una modifica in un editor esterno. In una finestra senza progetto, e per un
server la cui cartella è fuori dal progetto, Editora sorveglia da sé la cartella del server
(tranne le cartelle nascoste, `node_modules`, `__pycache__` e gli ambienti virtuali),
così un modulo creato da `git` o da un terminale si risolve senza riavvio.
Un server che muore a metà sessione (un crash, un
OOM-kill, un handshake fallito) viene annunciato nella barra di stato, la sua diagnostica
non più valida viene cancellata, e viene riavviato per i file interessati, con un limite perché un
server che continua a bloccarsi non venga riavviato all'infinito.

Un server che *risponde* a una richiesta con un errore interno non viene scambiato per
uno che non ha niente da dire. L'errore viene registrato con il dettaglio del server stesso, e
il primo fallimento di ogni tipo di richiesta viene annunciato nella barra di stato, come
`lemminx-maven: internal error on hover — see the log`. L'hover poi dice
*Hover non riuscito: …* con il motivo invece di «Nessuna documentazione nel punto del cursore».
Tre errori interni di fila senza una risposta valida in mezzo fermano il
server solo per quel progetto: lo stesso server su un altro progetto continua
a funzionare. La barra di stato lo dice, Doctor mostra il server come avviso con il
motivo, e *LSP: Riavvia il server…* (`lsp.restartServer`) lo riprova. Una risposta che dice soltanto che la posizione della richiesta non è più aggiornata (cosa che una
modifica rapida può causare) o che il server non ha la funzione viene annunciata, ma
non ferma mai il server.

Un server che invia un proprio messaggio di errore, come il
*Failed to load workspace* di rust-analyzer, lo mostra come errore e lo conserva nel Registro
messaggi, invece che come riga di stato che la successiva sostituisce.

Una sessione di debug Java gira dentro il language server Java. *Riavvia i language
server* chiede conferma prima di terminarne una, e un riavvio che Editora farebbe da sé
(dopo aver installato Lombok, quando cambia il bundle del debugger, quando rendi attendibile
la cartella o cambi il comando del server) aspetta che la sessione di debug finisca.
Revocare la fiducia a una cartella ferma subito il server.

## I server vengono rilevati automaticamente, mai inclusi

Editora non include language server. Cerca ciascuno nel tuo `PATH` (un
campo nelle Impostazioni può sostituire il comando per ogni server) e lo usa se è presente.
Sono supportati ventinove server:

- **Java** (`jdtls`), **TypeScript / JavaScript** (`typescript-language-server`),
  **Python** (`pyright-langserver`), **Go** (`gopls`), **Rust**
  (`rust-analyzer`), **C / C++** (`clangd`), **C#** (`csharp-ls`)
- **Ruby** (`ruby-lsp`), **PHP** (`phpactor`), **Kotlin**
  (il Kotlin LSP di JetBrains, `kotlin-lsp`), **Groovy** (`gls`, da gvy), **Clojure** (`clojure-lsp`),
  **Scala** (Metals), **Lua** (`lua-language-server`), **Elixir** (ElixirLS, `elixir-ls`),
  **PowerShell** ([PowerShell Editor Services](/docs/powershell#language-server), su `pwsh`),
  **Dart** ([l'analysis server di Dart](/docs/dart#language-server), `dart language-server`)
- **Astro** (`astro-ls`), **HTML** (`vscode-html-language-server`), **CSS**
  (`vscode-css-language-server`), **JSON** (`vscode-json-language-server`),
  **YAML** (`yaml-language-server`), **XML** (`lemminx`), **Bash**
  (`bash-language-server`), **Dockerfile** (`docker-langserver`), **SQL**
  (`sqls`), **Terraform** (`terraform-ls`), **TOML** (`taplo`), **Typst**
  (`tinymist`)

I server HTML, CSS e JSON vengono da un unico pacchetto npm,
**vscode-langservers-extracted** (i server estratti da VS Code), quindi una sola
installazione li fornisce tutti e tre; vedi [CSS & JSON](/docs/html-css-json#language-servers)
e [Installarlo](/docs/html-language-server#installing-it) nella pagina HTML.

C'è anche un **server per `pom.xml` che conosce Maven** (lemminx su JVM più
l'estensione lemminx-maven), indicato come **lemminx-maven** nelle Impostazioni, in Doctor e
nella barra di stato, dove il server XML è **lemminx**. Un `pom.xml` in una cartella
attendibile riceve da esso il completamento di dipendenze, plugin e GAV, mentre ogni altro file
XML mantiene il veloce lemminx nativo; vedi
[pom.xml e il server Maven](/docs/xml#pomxml-and-the-maven-server).

### Server senza una pagina propria

Questi server non richiedono altro oltre a quanto descritto in questa pagina. Ognuno ha una scheda in
**Impostazioni → LSP** con il suo comando e un pulsante **Installa…**:

| Linguaggio | Server | File | Installato con |
| --- | --- | --- | --- |
| YAML | `yaml-language-server` | `.yaml`, `.yml` | npm |
| TOML | `taplo` | `.toml`, come `Cargo.toml` e `pyproject.toml` | npm |
| Dockerfile | `docker-langserver` | `Dockerfile` e `Containerfile`, anche con un suffisso come `Dockerfile.dev` | npm |
| SQL | `sqls` | `.sql` | `go install` (richiede Go) |
| Terraform | `terraform-ls` | `.tf`, `.tfvars`, `.hcl` | una release scaricata |
| Astro | `astro-ls` | `.astro` | npm, con un SDK TypeScript (vedi [Installazione con un clic](#one-click-install)) |

Forniscono ciò che il server offre: diagnostica, completamento, hover, la struttura
e, dove il server formatta, Formatta documento. Le grammatiche che colorano questi
file sono elencate in [Linguaggi supportati](/docs/languages#supported-languages).

**Impostazioni → LSP** mostra i server di un linguaggio alla volta: sceglilo in
**Linguaggio**. Una ricerca nelle Impostazioni ignora la scelta e mostra ogni linguaggio
con una corrispondenza. Ogni server ha lì una scheda: il suo interruttore di attivazione, il suo
campo del comando con **Sfoglia…**, e una riga **Rilevato** come *jdtls: trovato
(/usr/bin/jdtls)* o *rust-analyzer: non trovato*, con un pulsante **Installa…**
finché manca. Un comando lasciato vuoto usa il programma nel tuo `PATH`. Mentre
**Abilita LSP (language server)** è disattivato, le schede sono in grigio e una nota dice di
attivarlo. Gli interruttori per i suggerimenti inline, le code lens e le altre funzioni
del server sono nella scheda **Funzioni del language server** in Impostazioni → Completamento
codice; la pagina LSP vi rimanda.
[Doctor](/docs/doctor) riporta lo stesso rilevamento per ogni
server abilitato in un unico posto.

### Language server tuoi

Un linguaggio per cui Editora non ha un server può averne uno tuo: qualsiasi programma che
parli il Language Server Protocol su standard input e output. Esegui
**LSP: Modifica i language server** (`lsp.editCustomServers`); apre
`language-servers.json` nella [cartella di configurazione](/docs/configuration#config-directory),
scritto con un esempio commentato la prima volta:

```jsonc
{
  "servers": [
    {
      "id": "zls",
      "name": "ZLS",
      "command": ["zls"],
      "languages": ["zig"],
      "rootMarkers": ["build.zig", ".git"],
      "initializationOptions": {},
      "settings": { "zls": { "enable_snippets": true } }
    }
  ]
}
```

- `command` è il programma con i suoi argomenti, una stringa ciascuno. Un nome semplice viene
  cercato nel tuo `PATH`.
- `languages` sono id di linguaggio dell'editor: uno di quelli di Editora (il nome nella barra
  di stato) o uno dei [tuoi](/docs/languages#languages-of-your-own). Un linguaggio servito da uno
  dei server di Editora resta a quel server; per eseguire un altro programma per esso,
  cambia il comando di quel server in Impostazioni → LSP.
- `rootMarkers` sono i file che segnano la radice di un progetto: la cartella più vicina
  sopra un file che ne contiene uno è l'area di lavoro del server. Senza di essi è il
  repository (`.git`).
- `initializationOptions` viene inviato quando il server si avvia. `settings` risponde
  alle richieste `workspace/configuration` del server per sezione (`zls`, o
  `zls.enable_snippets`), e viene inviato come `workspace/didChangeConfiguration`.
- `"enabled": false` tiene un server nel file senza avviarlo.

Salvare il file in Editora avvia i server che aggiunge e ferma quelli che
toglie. Impostazioni → LSP elenca i tuoi server in cima alla pagina, con
**Modifica…** per aprire il file, e [Doctor](/docs/doctor) controlla ciascuno come
controlla quelli di Editora: se il suo programma viene trovato e se continua a
fallire. Il suo **Impostazioni…** apre `language-servers.json`. Un server tuo riceve ciò che Editora dà a ogni server: diagnostica
in Problemi, completamento, hover, Vai alla definizione, riferimenti, rinomina, azioni
sul codice, formattazione e il resto, per quanto il server li offra. Funziona su un
[host remoto](#language-servers-on-a-remote-host) o anche in un container, con
lo stesso comando. Il file è della cartella di configurazione; un progetto non può
aggiungere server.

Un [plugin](/docs/plugins#languages-and-language-servers) può portare un server nella
stessa forma, e funziona come i tuoi: solo mentre LSP è attivo, con gli stessi
controlli di Doctor, elencato in Impostazioni → LSP e in Doctor con il nome del plugin. Un
server tuo prevale su quello di un plugin: uno con lo stesso `id` lo sostituisce (così
`{"id": "<its id>", "command": ["x"], "languages": ["x"], "enabled": false}`
lo disattiva senza disattivare il plugin), e un linguaggio servito dal tuo server
resta al tuo. Il server di un plugin non prende mai un linguaggio servito da uno dei
server di Editora.

### Sostituzioni per progetto

Un progetto può includere nel commit un `.editora/settings.json` che indica **quale server eseguire per
un linguaggio e se eseguirlo**, e questo sostituisce la tua preferenza globale per
chiunque apra quel progetto. Può anche impostare le
[opzioni del server Bash](/docs/shell#bash-server-options) e quelle del
[server HTML](/docs/html-language-server#settings--lsp--html). Copre il caso di un repository che richiede un
server per JDK 17 e un altro uno per JDK 25, dove nessuno deve ricordarsi di cambiare un'impostazione
quando passa dall'uno all'altro. Lo stesso file può impostare anche l'indentazione,
i righelli, i comandi di build e i programmi del debugger; vedi
[progetti](/docs/workspace#settings-a-project-can-commit) e l'elenco completo in
[Configurazione](/docs/configuration#inside-a-project).

Poiché quei comandi sono programmi che girano sulla tua macchina, valgono solo
in una **cartella attendibile**. In una cartella non attendibile i comandi dei server del progetto
(e ogni tentativo di riattivare un server che hai disattivato) vengono ignorati finché non
esegui *Progetto: Rendi attendibili le impostazioni di questo progetto* (`lsp.trustProjectSettings`).

Impostazioni → LSP mostra i tuoi comandi. Quando il progetto nella finestra
sostituisce un server, la scheda di quel server lo dice: quale comando esegue il progetto,
quale chiede di eseguire finché non lo rendi attendibile, o che attiva o disattiva
il server.

Il `.editora/settings.json` di un progetto remoto non viene letto; imposta invece il comando di un server
per un host in Impostazioni → Remoto (vedi
[Language server su un host remoto](#language-servers-on-a-remote-host)).

### Server che caricano la build di un progetto

Alcuni server eseguono il codice del progetto solo per caricarlo: gli script di una
build Gradle, le estensioni di build di Maven, gli script di build e le proc macro di Rust, un
`Gemfile` e gli add-on di Ruby LSP, i progetti MSBuild, Leiningen, i pacchetti
npm del progetto, i provider di Terraform, un autoloader di Composer. In una cartella che non hai
reso [attendibile](/docs/trusted-folders), Editora li trattiene:

| Server | In una cartella non attendibile |
| --- | --- |
| Java (jdtls) | Si avvia senza la build Maven o Gradle. I controlli di sintassi, i tipi del JDK e la navigazione all'interno del file funzionano comunque. |
| Kotlin | Aspetta quando la cartella ha un `pom.xml`, `build.gradle(.kts)` o `settings.gradle(.kts)`. |
| Groovy | Aspetta quando la cartella, o una cartella di un livello più in basso, ha una build Gradle o Maven (o il suo wrapper) o una cartella `.bsp`, oppure una cartella superiore ha un `settings.gradle(.kts)`: il server risolve le dipendenze della build quando si avvia. |
| Spring Boot | Non viene usato: un `application.properties` o `.yml` di Spring Boot resta sul server del suo linguaggio semplice. Il server costruisce il modello Maven del progetto, o il suo modello Gradle, che esegue gli script di build. |
| Scala (Metals) | Aspetta quando la cartella ha un `build.sbt`, `build.sc`, `build.mill`, `build.mill.yaml` o `project.scala`, oppure una cartella `.bsp` o `.bloop`. |
| Rust (rust-analyzer) | Aspetta quando la cartella o una qualsiasi cartella di un livello più in basso (comprese le cartelle con il punto e `build/`) ha un `Cargo.toml` o `rust-project.json`, oppure una cartella superiore ne ha uno. |
| Ruby (Ruby LSP) | Aspetta sempre: il server carica ogni add-on di Ruby LSP (`ruby_lsp/**/addon.rb`) ovunque nella cartella, ed esegue Bundler su un `Gemfile` qui o in una cartella superiore. |
| C# (csharp-ls) | Aspetta quando la cartella, o una cartella fino a due livelli più in basso, ha una soluzione, un file di progetto o `Directory.Build.props`/`.targets`, oppure una cartella superiore ha `Directory.Build.props`/`.targets`. |
| Clojure (clojure-lsp) | Aspetta quando la cartella ha un `project.clj`, `build.boot`, `shadow-cljs.edn` o `.lsp/config.edn` (che può indicare il comando del classpath). Un `deps.edn` o `bb.edn` viene letto come dati e non lo trattiene. |
| Dart (analysis server) | Aspetta quando la cartella o una cartella superiore ha un `analysis_options.yaml`, che può indicare plugin dell'analizzatore che il server esegue. |
| Elixir (ElixirLS) | Aspetta quando la cartella ha un `mix.exs`: il server compila il progetto Mix, e `mix.exs` è codice Elixir. |
| Astro (astro-ls) | Aspetta quando la cartella o una cartella superiore ha un `node_modules`: il server carica da lì i pacchetti del framework del progetto e Prettier. |
| Terraform (terraform-ls) | Aspetta quando un modulo fino a tre livelli più in basso ha una cartella `.terraform`: il server avvia i provider installati lì per ottenerne gli schemi. |
| PHP (Phpactor) | Aspetta quando la cartella ha un `vendor/autoload.php`, `.phpactor.json` o `.phpactor.yml`: il server carica l'autoloader di Composer, e la sua configurazione può attivare strumenti da `vendor/bin`. |

Una cartella troppo grande per finire la ricerca (oltre 400 cartelle) viene considerata con una
build, quindi il server aspetta invece di avviarsi su una cartella non esaminata del tutto.

Un file di uno di questi linguaggi lo dice, con **Rendi attendibile** e **Non
ora**. Il pulsante rende subito attendibile la cartella; **Cosa consente la fiducia?**
accanto al messaggio elenca tutto ciò che la fiducia permette di eseguire alla cartella, e lo chiede lì.
**Area di lavoro: Rendi attendibile questa cartella** pone la stessa domanda. Fino ad allora la barra
di stato dice che il server gira senza la build del progetto (solo controlli di sintassi).
Rendere attendibile la cartella riavvia il server con la build; togliere la fiducia in Impostazioni → Avanzate →
Cartelle attendibili lo ferma di nuovo. Un file isolato senza una build accanto avvia il suo
server come al solito. Gli altri server, tra cui Pyright, non vengono trattenuti.

## Installazione con un clic

Se un server non è installato, Editora può scaricarlo per te. Tutti i server tranne
due sono coperti da uno dei canali qui sotto, scelto per ogni server. Le due
eccezioni arrivano con qualcosa che installi tu: l'analysis server di **Dart**
fa parte del Dart SDK (e quindi di quello di Flutter), e il server di **PowerShell**,
PowerShell Editor Services, viene dall'estensione PowerShell di VS Code o dal suo
zip di release (vedi [Installare PSES](/docs/powershell#installing-pses)). I
canali:

- Pacchetti **npm** (Astro, Bash, YAML, Dockerfile, TOML, Python/Pyright),
  che richiedono Node.
- **Pacchetti npm a versione fissa** per TypeScript / JavaScript, typescript-language-server
  5.3.0 e TypeScript 5.9.3, installati con npm nella cartella di Editora
  invece che globalmente (vedi [TypeScript e JavaScript](/docs/javascript-typescript#language-server)).
  Richiedono Node.
- Un **pacchetto npm a versione fissa** per HTML, CSS e JSON, vscode-langservers-extracted
  4.10.0, installato con npm nella cartella di Editora invece che globalmente
  (vedi [Installarlo](/docs/html-language-server#installing-it)). Richiede Node.
- Installazioni tramite **toolchain** che usano il gestore di pacchetti del linguaggio (Go, Ruby,
  C#, Rust, PHP e SQL, il cui `sqls` si installa con `go install`), che vengono eseguite
  solo quando quella toolchain è già nel tuo `PATH`.
- Release **binarie** scaricate per sistema operativo/architettura (clangd, terraform-ls,
  Lua e tinymist per Typst), ciascuna verificata con lo SHA-256 che il suo editore
  pubblica (il digest della release su GitHub, o il `SHA256SUMS` di HashiCorp) ed estratta
  nella tua cartella di configurazione. Un download che non corrisponde non viene installato.
- **ElixirLS**, server e debugger di Elixir in uno, dal suo zip di release 0.31.1 a versione
  fissa verificato con il suo SHA-256 (**Installa…** nella scheda Elixir di
  **Impostazioni → Debug**). Il primo avvio lo compila con il tuo Elixir,
  il che richiede un minuto o due. Compila anche il tuo progetto Mix, quindi aspetta
  finché non rendi attendibile la cartella.
- Un **binario nativo a versione fissa** per lemminx, il server XML, da una release di
  vscode-xml, con sia lo zip sia il programma verificati con lo SHA-256 della release
  (vedi [Installare lemminx](/docs/xml#installing-lemminx)).
- Una **release a versione fissa** per il server Java, Eclipse JDT LS (la versione è
  in [Il server Java e il tuo progetto](/docs/java#language-server)),
  verificata con il suo SHA-256 fissato ed estratta nella tua cartella di configurazione. Un server installato in precedenza mantiene la sua versione finché
  non lo installi di nuovo.
- Una **distribuzione a versione fissa** per il server Kotlin, verificata con il checksum
  pubblicato. Sono circa 370 MB da scaricare e circa 1,2 GB una volta installata,
  perché porta con sé il proprio runtime Java, quindi Editora chiede prima di iniziare.
- Uno **zip JVM con le sue dipendenze** per il server di `pom.xml` che conosce Maven, che
  richiede un JDK, più tre jar da Maven Central che lo zip tralascia, ciascuno
  verificato con il checksum pubblicato. Il server viene avviato e gli si invia una
  richiesta prima di confermare l'installazione.
- Un **singolo jar** per il server Groovy (`gls`, da gvy), fissato a una release e verificato
  con il checksum pubblicato. Gira sul JDK scelto per build ed esecuzioni
  (Java 17 o successivo).
- Un **binario nativo a versione fissa** per clojure-lsp, uno per sistema operativo e architettura, ciascuno
  verificato con il suo SHA-256 prima di essere estratto. Non richiede una JVM.
- **Coursier** per Metals, il server Scala, che è pubblicato solo come artefatti
  Maven: Editora scarica il launcher di coursier (a versione fissa, e verificato con
  il checksum pubblicato), che scarica i jar di Metals nella tua cartella di configurazione.
  Gira sul JDK scelto per build ed esecuzioni (Java 17 o successivo).

Ci sono tre punti di accesso: un pulsante **Installa…** per ogni server in **Impostazioni → LSP**, un
**banner** nell'editor quando apri un file il cui server manca (disattiva il suggerimento
con `view.toggleInstallPrompts`; il suo **Non ora** vale per ogni file di
quel tipo nella finestra), e il selettore **Installa: Language server…**
(`install.languageServer`). Dopo l'installazione, il server viene rilevato automaticamente
e si attiva senza riavvio. Editora non installa mai i runtime sottostanti
(Node, Python, Go, …); se ne manca uno ti dice quale installare prima.

Anche un server che Editora non può installare (quello di Dart, quello di PowerShell, o uno dei tuoi in
`language-servers.json`) riceve un banner quando è attivato ma non viene
trovato: indica il programma che Editora ha cercato, e il suo pulsante apre il punto in cui quel
comando è impostato (la scheda del server in Impostazioni → LSP, o `language-servers.json`
per uno dei tuoi). **Non ora** funziona come per l'installazione.

**LSP: Attiva/disattiva server…** e **LSP: Imposta comando del server…** elencano ogni server per
nome, i tuoi per ultimi; sceglierne uno dei tuoi apre `language-servers.json`, dove si trovano il suo
interruttore e il suo comando. Un comando che imposti lì e che non è né nel tuo
`PATH` né un file eseguibile viene comunque salvato (potrebbe essere pensato per un host
remoto), e la barra di stato avvisa che il server potrebbe non avviarsi.

Il server Bash esegue il lint con ShellCheck e formatta con shfmt, che non
installa da sé. Editora installa questi due separatamente; vedi
[ShellCheck e shfmt](/docs/shell#shellcheck-and-shfmt).

Installare sopra una versione esistente si può riprovare senza rischi. Un server scaricato viene
estratto accanto a quello installato e lo sostituisce solo quando è completo ed
è lo strumento atteso, quindi un'installazione fallita o interrotta lascia al suo posto la
versione funzionante.

Per Astro, l'avvio individua anche l'SDK TypeScript richiesto da `astro-ls`,
che sia installato nell'area di lavoro o sia il TypeScript 5.9.3 di Editora, la
stessa copia che usa il [server TypeScript / JavaScript](/docs/javascript-typescript#language-server).
Un SDK TypeScript dentro il progetto viene caricato solo da una cartella
attendibile; altrimenti Editora usa il proprio o quello accanto al server, oppure non
avvia il server finché non rendi attendibile la cartella. La richiesta di fiducia elenca l'SDK quando la cartella ha un
`astro.config.*` o un file `.astro` è aperto.

## Radici dell'area di lavoro e ciclo di vita

Un server gira una volta per radice dell'area di lavoro. La radice è il progetto attivo, altrimenti il
marcatore di build più vicino (`pom.xml`, `package.json`, `go.mod`, `Cargo.toml` e
così via), altrimenti la cartella del file. I file dello stesso linguaggio in un progetto condividono un
unico server. Python cerca prima i propri marcatori, e un sottoprogetto Python
dentro un progetto riceve un server tutto suo; vedi
[Sottoprogetti Python](/docs/python#python-sub-projects).
Una pagina HTML senza progetto, e senza un `package.json` o `.git` sopra di essa (uno nella
tua cartella home o sopra di essa non conta), ha come radice la radice del suo sito, secondo
l'unica regola che usa anche l'Anteprima in tempo reale HTML: la cartella più vicina con un
`index.html`, poi su finché anche la cartella superiore ne contiene uno, mai dentro la tua
cartella home, Download, Scrivania, Documenti o una cartella temporanea. Così l'intero
sito statico condivide un server, i suoi link `/css/…` si risolvono, e Ctrl-clic e
il browser concordano. Una pagina con un `package.json` o `.git` sopra di essa ha invece la radice
lì, mentre l'anteprima serve comunque la radice del suo sito, quindi i due concordano
solo quando quella cartella è la radice del sito (vedi
[Cosa viene servito](/docs/html-live-preview#what-is-served)). Vai alla definizione su un link `/…`
e i controlli del markup usano la radice del server per una pagina fuori dal progetto
anche quando nessun server è in esecuzione.

Un file direttamente nella tua cartella home, nella cartella dei file temporanei o in cima a
un'unità (`~/.bashrc`, `/tmp/x.sh`) ha come radice l'intera cartella. Editora
dice al server Bash di non esaminare una cartella del genere in cerca di altri script, così aprire
un file isolato non scorre tutta la tua cartella home. Il file stesso riceve comunque
diagnostica, completamento e navigazione.

**Un solo processo server può servire più radici.** Un server che accetta cartelle
dell'area di lavoro man mano che arrivano e se ne vanno (Pyright, gopls, rust-analyzer, yaml-language-server
e altri che lo dichiarano all'avvio) riceve una seconda radice della stessa finestra
come un'ulteriore cartella dell'area di lavoro invece che come un secondo processo: un sottoprogetto Python,
o un file Go di un altro repository. Ogni radice mantiene le sue impostazioni, come
il `.venv` proprio di un sottoprogetto Python, e la sua diagnostica e Vai alla definizione
funzionano come prima. Una radice lascia l'area di lavoro del server tre minuti dopo la chiusura del suo
ultimo file, e torna quando ne riapri uno. I server Java, XML, Maven,
HTML, Bash, TypeScript e Astro, che si avviano con impostazioni prese dalla
loro radice, girano comunque una volta per radice, come un server che non accetta
cartelle dell'area di lavoro (typescript-language-server), e ogni server di un progetto su
un host remoto, in un container o in WSL. Un server che carica la build di un progetto
(rust-analyzer, per esempio) aggiunge una radice solo quando entrambe sono cartelle attendibili, e
revocare la fiducia a una radice aggiunta lo riavvia. Avvia Editora con
`-Deditora.lsp.multiRoot=false` per tornare a un server per radice.

I server si avviano **per scheda, quando la visiti**, invece che tutti insieme mentre una
sessione viene ripristinata, e **si chiudono quando si chiude il loro ultimo file**, dopo un
periodo di tolleranza di tre minuti, così riaprire un file trova il server ancora caldo. Una
domanda che un agente pone al server di un progetto senza file aperti (i suoi problemi,
riferimenti, simboli, una definizione o un hover) conta come uso: il server si ferma tre
minuti dopo che si è chiuso il suo ultimo file ed è stata posta l'ultima domanda, a seconda
di quale viene dopo.

**I server grandi si danno il turno.** jdtls (Java), il server Kotlin e Metals
(Scala) occupano uno o due gigabyte ciascuno, e indicizzare un progetto grande tiene
occupati diversi core per un minuto. pyright (Python) si aggiunge a loro in un progetto
grande (2.000 file Python o più): cercare in tutto il progetto (*LSP: Vai al simbolo
nell'area di lavoro*, *LSP: Trova riferimenti*, la ricerca di simboli di un agente) gli
fa leggere ogni file, e allora occupa 1,5–4 GB. Per quante finestre e worktree degli
agenti tu abbia aperto, Editora ne esegue al massimo da uno a sei alla volta, in base
alla memoria del tuo computer (uno con 8 GB, due con 16 GB, cinque con 32 GB, sei con
64 GB o più), e lascia che al massimo da uno a tre indicizzino un progetto da zero
contemporaneamente (di più con 32 GB e 8 core). Un server oltre il limite aspetta, e la barra di
stato lo dice ("jdtls: Java attende uno slot libero"); parte quando un altro si ferma.
Un server i cui file sono tutti chiusi, e a cui nessun agente ha chiesto nulla negli
ultimi tre minuti, viene fermato subito per fare spazio, invece che dopo il suo periodo
di tolleranza. Un progetto Java già aperto in precedenza riparte dal suo indice salvato
in pochi secondi e non aspetta l'indicizzazione di un altro progetto. Un server
TypeScript con più memoria di quella predefinita di Node (vedi
[JavaScript & TypeScript](/docs/javascript-typescript#language-server)) conta anche lui
in un progetto grande (2.000 file TypeScript e JavaScript o più), pesato in base alla
sua memoria. Gli altri server (TypeScript con la memoria predefinita o in un progetto
più piccolo, XML, …), e pyright in un progetto più piccolo, non aspettano mai.
pyright e TypeScript non aspettano mai l'indicizzazione di un altro progetto, solo uno
slot.

**Due finestre sullo stesso progetto condividono i suoi language server.** La seconda finestra
si collega ai server che esegue la prima, così un progetto Java non viene importato due volte e la
seconda finestra non costa memoria in più (un jdtls occupa circa 1,5 GB). Lo stesso
vale per ogni server che gira su questo computer (pyright, gopls, rust-analyzer, …); i
server di un progetto remoto appartengono alla sua finestra. Entrambe le finestre
mostrano la sua diagnostica; una finestra che si apre mentre jdtls sta ancora importando il
progetto aspetta che finisca prima di dire che il progetto è pronto. Una domanda
che il server pone, per esempio quale classe importare,
va alla finestra in cui stai lavorando. Chiudere una finestra lascia il server
all'altra, e si ferma quando si chiude l'ultima finestra. Riavviarlo in una delle due
finestre lo riavvia per entrambe, e l'altra finestra riapre i suoi file sul nuovo
server. Il server Spring Boot è condiviso tra le finestre allo stesso modo.

*LSP: Riavvia il server…* (`lsp.restartServer`) riavvia un server, quello del file
attivo a meno che tu ne scelga un altro, e lascia in esecuzione tutti gli altri. *LSP:
Riavvia i language server* (`lsp.restartServers`) riavvia ogni server della
finestra, su ogni progetto. Entrambi chiedono prima conferma quando una sessione di debug Java è in corso
dentro il server Java, perché riavviarlo termina quella sessione. I progetti su un host remoto, in un container o in
WSL ricevono comunque un server per finestra.

jdtls mantiene un indice per ogni cartella Java che hai aperto, in
`jdtls-workspaces` nella tua cartella di configurazione: circa 40 MB ciascuno, e spesso molto di più.
**LSP: Svuota le cache degli indici Java** (`lsp.clearJavaIndexCaches`) elimina ogni
indice che nessun server in esecuzione sta usando e riporta lo spazio liberato; quelli
in uso vengono mantenuti e conteggiati. jdtls ricostruisce l'indice di un progetto la volta successiva in cui il
progetto viene aperto. Funziona anche con LSP disattivato.

Gli indici del JDK e delle tue librerie vengono conservati una sola volta per tutti i
progetti, in `jdtls-shared-index` accanto a `jdtls-workspaces`, così ogni progetto o
worktree in più aggiunge solo i propri sorgenti. Il comando svuota anche quella cartella,
ma solo quando nessun server Java è in esecuzione, in questa finestra o in un altro
Editora; altrimenti la mantiene e la conta insieme a quelle in uso.

Un file Java senza un nome `.java` (uno script shebang `java --source 25`
senza estensione, o un file impostato su Java nella barra di stato) viene mostrato a jdtls come una
copia `.java` temporanea, perché jdtls lavora solo su file con nome `.java`. Riceve
completamento, hover, la struttura e gli errori di sintassi, e un import che un completamento
aggiunge va sotto la riga `#!`. La copia sta fuori da qualsiasi progetto, quindi gli errori
di tipo non vengono segnalati. Uno script in una cartella remota non riceve una copia.

## Language server su un host remoto

Un file in una [cartella remota](/docs/remote) è servito da un language server in esecuzione
sul suo host, quando quell'host
[può eseguire comandi](/docs/remote#allowing-a-host-to-run-commands): completamento,
hover, diagnostica, vai alla definizione, rinomina e il resto funzionano come per un file
locale. Il server è quello che trova il `PATH` dell'host. Per usarne un altro, aggiungi una
riga `server = command` per quell'host in **Language server** in Impostazioni →
Remoto, per esempio `python = basedpyright-langserver --stdio`. Un comando impostato in
Impostazioni → LSP viene usato sull'host solo quando è un semplice nome di programma invece
di un percorso su questa macchina.

- Tutti i file sull'host del progetto condividono il server del progetto, compreso un file
  fuori dalla cartella del progetto, come un sorgente di libreria raggiunto con Vai alla
  definizione.
- Le rinomine e le altre modifiche tra più file creano, spostano ed eliminano file sull'host.
- **`pom.xml`** usa il semplice server XML dell'host, a meno che una riga `maven-pom = command`
  per l'host, o un semplice nome di programma impostato in Impostazioni → LSP, indichi lì un
  server Maven. La copia di Editora, che gira da una cartella su questa
  macchina, non viene mai inviata all'host. Lo stesso vale in un container o in WSL.
- **Python**: a Pyright sull'host viene comunicato l'ambiente virtuale del progetto come
  lo chiama l'host, trovato lì nel modo in cui lo trova [Esegui](/docs/run-debug), altrimenti
  lo strumento `python` dell'host. La voce della barra di stato lo indica, per esempio
  `python (.venv)`, senza eseguirlo su questa macchina. Se la connessione
  cade, viene usato il `python3` dell'host.
- Anche **Java** funziona: jdtls gira sull'host con i JDK dell'host e mantiene il suo
  indice in `~/.cache/editora` lì.
  *LSP: Svuota le cache degli indici Java* svuota solo gli indici su questa macchina.
- I file modificati sull'host, per esempio da `git pull` in un terminale, raggiungono il
  server quando la finestra di Editora torna in primo piano, e ogni minuto mentre
  ci resta. Ogni controllo elenca fino a 300 cartelle e 5.000 file, e salta
  gli ambienti virtuali.
- Perdere la connessione ferma i server dell'host senza segnalare un crash, e
  riconnettersi li avvia di nuovo.
- Il server Astro non gira ancora su un host.

## Language server in un container o in WSL

Un progetto i cui strumenti [girano in un container](/docs/remote#tools-in-a-container)
o, su Windows, [in una distribuzione WSL](/docs/remote#tools-in-wsl-windows) ha
i suoi language server in esecuzione lì, ciascuno quello che trova il `PATH` del container o della
distribuzione, e informati sui file con i nomi che hanno al suo interno. Un comando
impostato in Impostazioni → LSP viene usato lì solo quando è un semplice nome di programma.

- Quando gli strumenti del progetto entrano in un container o ne escono, un server avviato
  dall'altra parte viene fermato e i suoi file si riaprono su quello giusto.
- **Java**: jdtls gira all'interno con i JDK trovati lì, e mantiene il suo indice in
  `~/.cache/editora` all'interno, quindi viene conservato tra i riavvii di Editora finché
  dura il container. *LSP: Svuota le cache degli indici Java* svuota solo gli indici
  su questa macchina.
- **Python**: a Pyright all'interno viene comunicato l'ambiente virtuale del progetto con il
  nome che ha all'interno, come su un host remoto.
- I file modificati all'interno raggiungono il server come su un host remoto: quando
  la finestra torna in primo piano, e ogni minuto mentre ci resta.
- Il server Astro non gira ancora in un container o in una distribuzione.

## Trovare l'eseguibile del server

Un'app avviata dall'interfaccia grafica eredita un `PATH` ridotto che spesso non include Homebrew, npm
e le cartelle dei gestori di versione. Editora ricostruisce il `PATH` dalla tua shell di login
più i percorsi di installazione abituali prima di avviare un server, il che recupera
cose come la cartella bin di `node` per versione di nvm. Se un server non viene ancora trovato, imposta il suo
percorso assoluto nelle Impostazioni. Vedi [Risoluzione dei problemi](/docs/troubleshooting#external-tools-arent-found)
per i dettagli.

## Note e limiti

Un file raggiunge il suo server una volta caricato, con tutto il testo nell'unico
messaggio di apertura. Il server non lo vede mai prima vuoto, quindi un file XML non mostra
un errore passeggero "Premature end of file" mentre si apre. L'indentazione comunicata al
server, che seguono le correzioni rapide e i file generati, viene letta dal file e
tenuta aggiornata mentre modifichi. La sincronizzazione del documento è **incrementale** per i server che
la accettano (la maggior parte), con una risincronizzazione completa periodica come rete di sicurezza contro le divergenze, e l'evidenziazione semantica
trasferisce solo ciò che è cambiato sui server che supportano i delta dei token. La diagnostica per
i file che non sono aperti viene scartata per impostazione predefinita, per tenere la finestra Problemi
concentrata su ciò che stai modificando, e il selettore dell'intero progetto qui sopra toglie questo limite
quando lo vuoi. Java può [organizzare gli import e formattare al
salvataggio](/docs/java#java-only-assists), JavaScript e TypeScript hanno le loro
[azioni al salvataggio](/docs/javascript-typescript#actions-on-save), e Python può
[formattare al salvataggio](/docs/python#formatting-python) con Ruff o Black; ogni altro
linguaggio il cui server formatta può
[formattare al salvataggio con il language server](/docs/lsp-editing#format-on-save).

La libreria del protocollo è **LSP 3.18 / DAP 1.70**. Due campi che ha ampliato riguardano
Editora. Il messaggio di una diagnostica può essere markup invece di testo semplice;
viene usato il testo del markup, quindi una sottolineatura ondulata porta sempre la sua spiegazione. Una
modifica del documento può essere una modifica **snippet** che contiene segnaposto `${1:name}`.
Editora la **rifiuta** invece di applicarla, perché inserirla come testo semplice
scriverebbe nel tuo file il markup dei segnaposto. È la stessa
regola del tutto o niente che copre già la creazione e l'eliminazione di file, e in
pratica nessun server ne invia una, perché Editora non dichiara la
funzionalità.

## Cosa fanno i server

- [Navigare e leggere il codice](/docs/lsp-navigation): vai alla definizione, riferimenti, simboli, gerarchia delle chiamate e dei tipi, hover, aiuto sulla firma, suggerimenti inline, code lens e diagnostica da un language server.
- [Modificare il codice con un server](/docs/lsp-editing): azioni sul codice, correzioni rapide, rinomina con anteprima, refactoring Java, formattazione, e le aree di compressione e di selezione del server.
