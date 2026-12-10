---
title: File remoti (SFTP)
description: "Modifica i file su un host SSH ed esegui lì Git, build, language server e debugger, in un container o in WSL."
source: 7f8a20a4bcd7
---

Editora può modificare i file su un host remoto tramite **SSH/SFTP**. Una cartella remota
si apre come progetto in una finestra propria, e da lì modifica, evidenziazione della
sintassi, ricerca, segnalibri, note e anteprima funzionano tutti attraverso la rete. Il salvataggio
scrive direttamente sul server, senza alcuna finestra di dialogo quando la copia sul server è invariata. Se è
cambiata da quando hai aperto o salvato l'ultima volta il file, Editora chiede prima di
sovrascriverla.

Su un host a cui permetti di eseguire comandi, gli strumenti che Editora gestisce vengono eseguiti **su quell'host**,
attraverso la stessa connessione SSH: Git e `gh`, ripgrep, build, test ed
Esegui, gli [strumenti esterni](/docs/external-tools), i language server, i debugger e
il controllo delle modifiche esterne. Vedi
[Cosa funziona da remoto e cosa no](#what-works-remotely-and-what-doesnt).

Anche un progetto su questo computer può far eseguire i propri strumenti altrove, mentre ne modifichi
i file qui: in un container Docker o Podman in cui la cartella è montata (vedi
[Strumenti in un container](#tools-in-a-container)) oppure, su Windows, nella
distribuzione WSL in cui si trova la cartella (vedi
[Strumenti in WSL (Windows)](#tools-in-wsl-windows)).

Oppure il progetto resta su questo computer e solo i suoi programmi vengono eseguiti su un host: una
[distribuzione](/docs/deployments) copia ciò che è cambiato in una cartella lì prima
di ogni esecuzione, poi esegue, compila e fa il debug del programma in quella copia.

## Connessione

| Azione | Comando |
| --- | --- |
| Connettersi a un host | `remote.connect` |
| Gestire le connessioni salvate | `remote.manageConnections` |
| Aprire un file remoto tramite URI | `remote.openFile` |
| Disconnettersi | `remote.disconnect` |

![La finestra di dialogo Connetti a SFTP sopra l'editor, con i campi Host, Porta, Utente, Autenticazione, File chiave, Segreto e Percorso](/screenshots/docs/remote-connect.png "Connessione a un host tramite SFTP.")

`remote.connect` (*Remoto: Connetti a SFTP…*) apre un modulo per host, porta,
utente, metodo di accesso e cartella da aprire (vuoto è la cartella home). Il
modulo non ha un campo password: una password, la passphrase di una chiave o un codice 2FA
viene chiesto durante l'accesso, quando il server o la chiave ne ha bisogno (vedi
[Autenticazione](#authentication)). Se riesce, la cartella remota si apre come
[progetto in una finestra propria](#remote-folders-as-projects), con la finestra strumenti
Progetto che ne mostra l'albero. La finestra da cui ti sei connesso resta com'era. Con
i progetti disattivati (Impostazioni → Area di lavoro), la cartella viene invece montata come
albero del Progetto della finestra corrente. Le connessioni vengono ricordate in
`connections.json`.

### Host dalla tua configurazione SSH

Quando `~/.ssh/config` nomina degli host, il modulo ha un pulsante **Da ssh config**
che li elenca: ogni singolo nome di host di una riga `Host`, nell'ordine del file (i pattern
come `*.example.com` sono esclusi). Scegline uno, o digita un nome che la configurazione
conosce, e il modulo mostra sotto i campi cosa dice la configurazione su di esso, come
`From ~/.ssh/config: HostName … · ProxyJump … · IdentityFile …`, e ne compila
**Utente** e **Porta** finché non scrivi tu stesso in quei campi.

L'accesso segue poi la configurazione come fa `ssh`:

- **HostName**, **Port** e **User** decidono dove va e con quale utente.
- **ProxyJump** si connette prima attraverso l'host di salto. Anche la chiave dell'host di salto viene
  verificata con `known_hosts`, e viene chiesta conferma allo stesso modo se è
  nuova.
- Le chiavi **IdentityFile** vengono offerte da un accesso Automatico, prima delle chiavi
  predefinite; **IdentitiesOnly yes** esclude le chiavi predefinite.
- **IdentityAgent** sceglie l'[agente SSH](#ssh-agent).
- Le righe **Include** vengono seguite, anche con i glob (`Include conf.d/*`, anche su
  Windows). Un nome relativo si trova sotto `~/.ssh`, e i file di un glob vengono letti in
  ordine di nome.

Le sezioni `Match` vengono saltate, perché Editora non può valutarne le condizioni,
e il resto del file viene letto; le opzioni impostate solo in una sezione `Match` non
si applicano. `ProxyCommand` non è supportato. Una configurazione che non si può leggere affatto viene
ignorata, e la connessione prosegue come se non ce ne fosse nessuna. Il file, e ogni
file che include, viene riletto quando cambia.

![Il modulo Connetti a SFTP sopra shelf.py: l'host staging scelto dal menu Da ssh config, Porta 2222 e Utente ada compilati dalla configurazione, accesso Automatico (come ssh), Percorso /srv/shelf e, sotto i campi, la riga From ~/.ssh/config: HostName staging.example.com · IdentityFile /home/ada/.ssh/id_ed25519](/screenshots/docs/remote-ssh-config.png "Un host da ~/.ssh/config: il modulo mostra cosa dice la configurazione su di esso.")

### Quando una connessione non riesce

Una connessione che non riesce spiega il perché, in una finestra di dialogo con consigli e il
messaggio di origine:

- **Impossibile raggiungere** l'host: nome inesistente, nulla in ascolto sulla porta,
  o nessun instradamento da questa rete.
- L'host **non ha risposto in tempo**.
- **La chiave host di** quell'host **è cambiata**: vedi
  [Verifica della chiave host](#host-key-verification).
- L'host **non ha accettato l'accesso**: nessuno dei metodi provati è stato accettato.

Qualsiasi altro caso riporta **Impossibile connettersi a** l'host, con il messaggio del
server. Annullare una domanda di accesso, o rifiutare la chiave di un nuovo host, mostra solo
**Accesso a** l'host **annullato** nella barra di stato.

**Disconnetti** chiude ogni connessione della finestra, non solo quella montata,
e chiude la connessione SSH stessa anziché solo il suo canale dei file. Quando
delle schede remote hanno modifiche non salvate le nomina e chiede prima; le loro schede restano
aperte ma non possono essere salvate finché non ti riconnetti.

## Cartelle remote come progetti

Una cartella remota è un progetto come uno locale: è elencata con gli altri tuoi
progetti nel selettore di progetto (`project.switch`), e ha la propria finestra,
le proprie schede e la propria disposizione salvate, e la propria [attendibilità](/docs/trusted-folders).
Una cartella su un server e una cartella locale con lo stesso percorso sono rese attendibili
separatamente.

Connettersi a una cartella remota da un'altra finestra richiede un solo accesso. La finestra
del progetto prende in carico
la connessione con cui hai appena effettuato l'accesso, quindi una password o una passphrase viene chiesta
una volta sola, e un server che vuole un codice 2FA monouso ne richiede uno solo. Chiudere
la finestra da cui ti sei connesso lascia connessa la finestra del progetto. Solo quando
la finestra da cui ti sei connesso ha ancora schede aperte su quell'host mantiene la sua
connessione, e la finestra del progetto allora effettua l'accesso per conto proprio.

Riaprire un progetto remoto, dal selettore di progetto o quando Editora ripristina
le sue finestre all'avvio, apre la sua finestra e mostra il modulo di connessione compilato
per il suo host, perché la tua password o passphrase non viene mai memorizzata. Finché non si
connette, la finestra strumenti Progetto riporta **Non connesso a** l'host, con un
pulsante **Riconnetti**. Le schede che avevi aperto ritornano quando ritorna la connessione,
con i loro cursori.

Lo stesso pannello compare quando la connessione si perde e dopo **Disconnetti**.
Editora chiede al server se è ancora lì ogni 30 secondi e rinuncia
dopo tre richieste senza risposta, quindi una rete che interrompe la connessione in silenzio viene
rilevata in circa un minuto e mezzo anziché quando scatta il timeout TCP del
sistema.

![Una finestra di progetto per la cartella remota shelf: l'albero del Progetto elenca i suoi file Python, test_shelf.py è aperto nell'editor con una nuvola sulla sua scheda, e la barra di stato mostra SFTP e No Git](/screenshots/docs/remote-project.png "Una cartella remota aperta come progetto in una finestra propria.")

## Siti salvati

I siti salvati hanno tre punti di accesso oltre al selettore della palette:

- Una finestra strumenti **Siti remoti** (`tool.remote`; `M-g r` nella mappatura Emacs) che elenca ogni sito
  salvato, con Nuovo, Connetti e Rimuovi.
- Una pagina **Impostazioni → Remoto** (`remote.settings`) per aggiungere, modificare e rimuovere
  siti: etichetta, host, porta, utente, metodo di autenticazione e percorso della chiave e, sotto **Questo
  host**, se l'host può [eseguire comandi](#allowing-a-host-to-run-commands)
  e quali comandi degli strumenti usare lì.
- Un elenco di connessione rapida **Siti remoti** nella [pagina di benvenuto](/docs/workspace).

Scegliere un sito apre il modulo di connessione già compilato. Una password o la passphrase di una
chiave viene chiesta durante ogni accesso che ne ha bisogno, e non viene mai memorizzata.

Nella pagina delle Impostazioni, ogni campo viene salvato quando lo lasci o premi Enter;
non c'è un pulsante Salva. Un valore che non può funzionare colora di rosso il suo campo, con il
motivo nel tooltip, e il sito mantiene gli ultimi valori validi finché non lo correggi:
**Porta** accetta un numero da 1 a 65535 (vuoto significa 22), **Host** accetta solo
il nome o l'indirizzo del server (niente spazi, niente `user@`, niente porta e niente `sftp://`),
e **Utente** non accetta spazi, `@` o `:`. Un **File chiave** scritto come
`~/.ssh/...` viene salvato con la tua cartella home inserita, e **Sfoglia…** si apre
in `~/.ssh`. Un file di chiave che non si può leggere viene segnalato con un avviso ma conservato,
perché la chiave potrebbe trovarsi su un'unità non ancora montata. **Connetti…** salva
ciò che è stato digitato e apre il modulo di connessione per il sito selezionato. **Rimuovi** chiede
prima conferma (**Eliminare «*sito*»?**); Annulla è il pulsante predefinito.

## Autenticazione

La scelta **Autenticazione** del modulo decide cosa può usare l'accesso:

- **Automatico (come ssh)**, il predefinito, accede come fa `ssh`: prima le
  chiavi che il tuo [agente SSH](#ssh-agent) contiene, poi le chiavi `IdentityFile`
  che `~/.ssh/config` nomina per l'host, poi le chiavi predefinite in `~/.ssh` che
  esistono (`id_ed25519`, `id_ecdsa`, `id_rsa`, a meno che la configurazione non dica
  `IdentitiesOnly yes`), e infine una password o le domande del server stesso, se
  il server le offre.
- **File chiave privata** offre solo quella chiave: niente agente e nessun altro file di chiave. Un
  server che chiede un codice 2FA dopo la chiave riceve comunque le sue risposte.
- **Password** accede con una password e le domande del server stesso, e
  non offre alcuna chiave.

I segreti non vengono mai memorizzati, solo i dati della connessione (host, utente, ultimo percorso
e metodo da usare). Una password o una passphrase che digiti non viene mai scritta
sul disco, ed essa e le chiavi vengono rimosse dalla sessione SSH non appena
l'accesso termina.

Funzionano le chiavi di ogni tipo che `ssh-keygen` crea, compresa ed25519 (la sua predefinita), e
funziona anche un server che offre solo una chiave host ed25519.

### Domande durante un accesso

Ciò di cui un accesso ha bisogno viene chiesto in una finestra di dialogo **Accesso**, nel momento in cui il
server o la chiave ne ha bisogno, come fa `ssh` nel terminale:

- **Password per** *utente@host*, quando il server vuole una password.
- **Passphrase della chiave** *file*, solo quando una chiave risulta cifrata
  e sta per essere usata.
- Le domande del server stesso, come un codice 2FA o monouso o una risposta Duo,
  con le sue parole, ciascuna nel proprio campo. Una risposta è nascosta mentre la digiti
  a meno che il server non dica che può essere mostrata.

Una risposta che non viene accettata viene richiesta di nuovo, e la finestra di dialogo dice **Non è
stata accettata. Riprova.** Solo la stessa domanda posta di nuovo conta come nuovo
tentativo: un server che chiede a turni (una password, poi un codice) mostra la domanda del codice
come nuova. Una password e la passphrase di ogni chiave hanno tre
tentativi. Annullare una passphrase salta quella chiave e l'accesso prosegue con il metodo
successivo. Annullare una password o una domanda del server termina l'accesso, e solo la
barra di stato lo dice. Una domanda lasciata senza risposta per due minuti conta come
annullata, e la sua finestra di dialogo si chiude; la domanda sulla chiave host fa lo stesso. Un server che chiede una nuova password perché la vecchia è scaduta
non è supportato: l'accesso non riesce.

Il tempo che passi a rispondere, compresi la domanda sulla chiave host e il tocco di una chiave di
sicurezza, non conta per il limite di tempo dell'accesso, quindi un codice letto da un
telefono non fa scadere la connessione.

### Agente SSH

Un accesso Automatico usa le chiavi che il tuo agente SSH contiene, prima di qualsiasi file di chiave:
`ssh-agent`, 1Password, Secretive, gpg-agent o l'agente OpenSSH di Windows. Quindi una
chiave su una chiave di sicurezza (FIDO) o su una smartcard, o una conservata in un gestore di
password, effettua l'accesso, e una chiave che l'agente ha sbloccato non ha bisogno di passphrase.
L'attesa del tocco di una chiave di sicurezza o dell'approvazione di un gestore di password non
fa scadere l'accesso.

L'agente viene trovato come lo trova `ssh`:

1. L'`IdentityAgent` dell'host in `~/.ssh/config`, quando ne nomina uno: un percorso di
   socket (può iniziare con `~` e usare `%d` per la tua cartella home e `%u` per
   il tuo nome utente), `SSH_AUTH_SOCK`, o una variabile come `$MY_AGENT_SOCK`.
   `IdentityAgent none` disattiva l'agente per quell'host.
2. Altrimenti `$SSH_AUTH_SOCK`.
3. Altrimenti, su Windows, la pipe dell'agente OpenSSH
   (`\\.\pipe\openssh-ssh-agent`), che anche 1Password può servire.

Un agente che non è in esecuzione viene ignorato senza avvisi, e l'accesso prosegue con
i file di chiave. Quando un accesso Automatico passa per un host di salto `ProxyJump`,
anche l'accesso all'host di salto avviene con l'agente. Gli accessi File chiave privata e Password
non interpellano mai l'agente, e l'agente non viene mai inoltrato al server.

## Verifica della chiave host

Editora verifica la chiave host del server con `~/.ssh/known_hosts`, il
file predefinito che usa `ssh`, quindi un host che hai già accettato nel terminale
si connette senza domande. I nomi degli host vengono confrontati come fa `ssh`, ignorando
maiuscole e minuscole, voci con hash comprese. È l'unico file letto: un `UserKnownHostsFile`
nella tua configurazione SSH e il file di sistema `ssh_known_hosts` non lo sono, quindi un host
noto solo lì chiede una volta. Un host a cui non ti sei mai connesso mostra la sua impronta e ti chiede
prima conferma (**Chiave host sconosciuta**); **Connetti** salva la chiave in `known_hosts`, così
non ti viene più chiesto, e rifiutare termina la connessione con solo una nota nella
barra di stato. Attraverso un `ProxyJump`, la chiave dell'host di salto viene verificata allo stesso modo.

Un host la cui chiave è **cambiata** viene rifiutato senza appello, senza alcun pulsante per
lasciarlo passare, perché una chiave cambiata è proprio l'aspetto di un tentativo di impersonificazione.
L'errore lo dice, e fornisce il comando che rimuove la vecchia voce
(`ssh-keygen -R host`, o `ssh-keygen -R [host]:port` per una porta diversa da
22) per quando il server è stato reinstallato o la sua chiave sostituita di proposito.

![La domanda Chiave host sconosciuta: Impossibile verificare l'autenticità dell'host staging.example.com, l'impronta della sua chiave ssh-ed25519, il consiglio di confrontarla con quella del server prima di connettersi, e i pulsanti Annulla e Connetti](/screenshots/docs/remote-host-key.png "La prima connessione a un host chiede conferma della sua chiave.")

## Cosa funziona da remoto e cosa no

Le funzioni sui file funzionano sempre su una cartella remota: modifica, evidenziazione, trova
e sostituisci, Trova nei file, segnalibri, note, anteprima, e PDF o stampa. I file
recenti mantengono i file remoti e li riaprono una volta aperta la connessione.

Tutto ciò che esegue un programma ha bisogno del permesso dell'host di eseguire comandi.
Una volta che un host lo ha, quegli strumenti vengono eseguiti **sull'host**, con l'account con cui hai effettuato
l'accesso, ciascuno sul proprio canale della stessa connessione SSH. Lì non viene
installato nulla.

### Consentire a un host di eseguire comandi

La prima volta che apri una cartella su un host, Editora chiede una volta: **Eseguire comandi
su** l'host? La domanda nomina l'host e l'account, e dice che il
language server Java tiene il suo indice in `~/.cache/editora` lì.

- **Consenti** viene ricordato per quell'host (utente, host e porta), insieme ai
  siti salvati.
- **Non ora** viene rispettato finché non riavvii Editora; le funzioni sui file continuano a
  funzionare.

Per revocare il permesso di un host, apri **Impostazioni → Remoto**
(`remote.settings`), scegli il sito e togli la spunta a **Consenti di eseguire comandi su questo
host** sotto **Questo host**. È anche lì che puoi consentirlo a un host a cui hai risposto
Non ora. Le modifiche raggiungono subito ogni finestra aperta: Git, i language server e
il controllo delle modifiche esterne si avviano o si fermano di conseguenza.

Rimuovere un sito in Impostazioni → Remoto propone di dimenticare anche il permesso dell'host
(**Dimentica anche che Editora può eseguire comandi su** l'host, spuntato), quando
l'host era consentito e nessun altro sito salvato lo usa; connettersi di nuovo poi chiede
prima. Rimuovere un sito dalla finestra strumenti Siti remoti, o lasciare quella casella
non spuntata, mantiene la sua risposta e i comandi degli strumenti, quindi aggiungerlo di nuovo non richiede
una nuova domanda né li perde.

L'interruttore per tutti gli host è **Esegui comandi sull’host remoto** in
Impostazioni → Remoto, sotto i siti salvati, e anche **Remoto: Attiva/disattiva l’esecuzione
di comandi sull’host**
(`remote.toggleExecution`). È attivo per impostazione predefinita; disattivato, nessun host esegue
nulla, qualunque cosa gli fosse consentita, e la sezione **Questo host** di ogni sito
è in grigio. Riattivarlo con una cartella remota aperta
chiede conferma per quell'host se non è ancora stato consentito. Lo stesso interruttore vale per
i [container](#tools-in-a-container) e le [distribuzioni WSL](#tools-in-wsl-windows):
mentre è disattivato, gli strumenti di un progetto vengono eseguiti su questo computer.

Ciò che il permesso copre sono gli strumenti che Editora già gestisce, elencati sotto,
e il [Terminale](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl),
che apre una shell sull'host quando ne chiedi una. Editora non avvia un
agente IA sull'host. Scrive sull'host solo
dove scrivono quegli strumenti, più `~/.cache/editora` (l'indice del language server Java,
il plugin java-debug e le classi compilate per il debug).

### Cosa viene eseguito sull'host

| Funzione | Su un host che può eseguire comandi |
| --- | --- |
| [Git](/docs/git) | Stato, barre delle modifiche, log, blame, stage (anche di singoli blocchi), commit, rami, stash, fetch / pull / push, clone e init, tutto con il `git` dell'host e le credenziali dell'host. Il fetch automatico funziona come per un repository locale. Blame usa il `.git-blame-ignore-revs` del repository, e le azioni Git dell'albero del Progetto su un repository annidato, un submodule o un worktree agiscono su quel repository. |
| [GitHub](/docs/github) | Il `gh` dell'host stesso, con l'accesso effettuato lì. I collegamenti si aprono nel tuo browser locale. |
| [Trova nei file](/docs/navigation#find-in-files) | Il ripgrep dell'host cerca nella cartella con un solo comando, quando *Usa ripgrep se disponibile* è attivo e l'host ha `rg`. Altrimenti ogni file viene letto tramite SFTP. |
| File di [Cerca ovunque](/docs/navigation#search-everywhere) | L'host elenca i file del progetto, saltando quelli ignorati come per un progetto locale. Non ci sono simboli per un progetto remoto. |
| [Esecuzione, build e test](/docs/run-debug#running-on-a-remote-host) | Esegui su un file (uno script di shell con l'interprete che il suo shebang nomina sull'host, uno script Python con il venv del progetto sull'host), una classe main, configurazioni script / make / npm, con output, input e Arresta come in locale; e build ed esecuzioni di test Maven, Gradle, npm, Cargo e Go, con output e Arresta (la console Output non accetta input). La build Maven di una classe main viene eseguita sull'host e scrive nella console Esecuzione. |
| [Language server](/docs/lsp) | Ogni server viene eseguito sull'host: completamento, hover, diagnostica, vai alla definizione, rinomina e il resto. In una cartella che non hai reso attendibile, i server che caricano la build del progetto attendono, come in locale ([dettagli](/docs/lsp#servers-that-load-a-projects-build)). |
| [Debug](/docs/debugging) | Python (debugpy), JavaScript (vscode-js-debug) e Java (java-debug nel `jdtls` dell'host). |
| [Terminale](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl) | Un vero terminale sull'host, nella cartella del progetto, con l'[integrazione della shell](/docs/terminal#shell-integration). Apri terminale qui su una cartella remota si apre lì. Una connessione caduta mantiene il testo della scheda e offre Riconnetti. |
| Modifiche esterne | La cartella del progetto viene controllata sull'host, quindi un `git pull` o una build lì aggiorna l'albero del Progetto, Git, i language server e un file aperto che è cambiato. Un host con `inotifywait` lo segnala subito; gli altri vengono controllati ogni pochi secondi. |

Gli strumenti sono quelli che trova il `PATH` dell'host stesso. Quando trova quello sbagliato,
o nessuno, imposta il comando per quell'host in **Impostazioni → Remoto → Questo host**:
**Git**, **GitHub CLI**, **ripgrep**, **Cartella del JDK**, **Maven**, **Node.js**,
**Python per Esegui e i test**, **Python per il debug**, **Debugger JavaScript
(vscode-js-debug)**, **JAR del plugin java-debug** e **Language server**, una riga
`server = command` ciascuno (per esempio
`python = basedpyright-langserver --stdio`). Comandi e percorsi sono come li conosce
l'host; una modifica si applica al prossimo comando o server avviato lì.
**Maven** è il `mvn` che esegue una build Maven su quell'host quando il progetto non ha
un wrapper; anche la risoluzione del classpath di Esegui e la build prima di un avvio lo usano,
e scrivono il classpath che risolvono in un file nella `/tmp` dell'host.
**Python per Esegui e i test** viene usato quando il progetto non ha un venv sull'host
e non è stato scelto alcun interprete per esso; se lasciato vuoto, di solito è il `python3` dell'host
a eseguire i file Python (l'ordine completo è in
[Esecuzione su un host remoto](/docs/run-debug#running-on-a-remote-host)).
Le impostazioni che nominano programmi su questo computer, come il tuo comando Git locale o il
JDK predefinito, non vengono mai inviate a un host.

I comandi vengono eseguiti con l'ambiente di login dell'account: il `PATH` e la lingua della sua
shell di login, e ogni variabile che il suo profilo di login (`~/.bash_profile`,
`~/.zprofile` o `~/.profile`) esporta, come `JAVA_HOME`, `MAVEN_OPTS`,
`GOPATH` o quelle di un gestore di versioni. Le variabili che appartengono alla sessione di login
stessa (il prompt, la cronologia, `SSH_*`, il display) vengono escluse.

### Ancora solo in locale

Queste funzioni funzionano solo sui file di questo computer, qualunque cosa un host consenta:

- [Cronologia locale](/docs/local-history)
- il [client HTTP](/docs/http-client) e
  l'[anteprima in tempo reale HTML](/docs/html-live-preview): un file HTML remoto non ha il globo,
  e i comandi Anteprima HTML dicono che si trova su un host remoto
- *Mostra nel file manager* e *Salva come amministratore*
- seguire un [file di log](/docs/log-viewer) in crescita aperto dall'host; per
  seguirne uno su un host, usa **Log: Apri flusso di log…** con
  [File via SSH](/docs/log-viewer#live-logs-from-other-places)
- il `.editora/settings.json` incluso nei commit di un progetto
- Vai al simbolo nel progetto, che dovrebbe leggere ogni file sorgente attraverso la
  rete
- il language server Astro, e il debug di linguaggi diversi da Python,
  JavaScript e Java

### Host compatibili

I comandi remoti funzionano con i server **OpenSSH**, su Linux e su macOS (dove
Remote Login è uno di questi), e con **dropbear**. La shell di login dell'account deve essere
una shell POSIX (`sh`, `bash`, `dash`, `zsh`); gli host Windows e le shell di login fish o csh
non sono supportati. Arresta termina un programma insieme a tutto ciò che ha
avviato (su dropbear, quando l'host ha `setsid`), e una connessione persa lo termina
anche sull'host.

## Salvataggio

- **Salva** scrive sul server, chiedendo prima quando la copia sul server è cambiata
  da quando l'hai aperta o salvata l'ultima volta.
- Un file **senza permesso di scrittura** sul server si apre in
  [modalità Visualizzazione](/docs/editing#read-only-and-view-mode). Non viene mai sostituito
  in silenzio: Salva chiede prima, e il salvataggio automatico non lo scrive.
- **Salva con nome** su una scheda remota scrive una **copia locale**, e la scheda diventa quel
  file locale. Funziona anche dopo che la connessione è caduta, quindi il lavoro remoto non salvato
  si può sempre conservare.
- Un file remoto segue il [`.editorconfig`](/docs/editorconfig) che sta sopra di esso
  sull'host, charset compreso, come fa un file locale. Senza di esso, un file in
  una codifica diversa da UTF-8 ha bisogno che ne venga
  [scelta la codifica](/docs/workspace#file-encodings) con *Buffer: Riapri con
  codifica…* o *Salva con codifica…*. La scelta viene ricordata per quel file,
  come per uno locale.
- Un file Markdown remoto viene controllato dalla
  [configurazione di markdownlint](/docs/markdown#project-configuration) che sta sopra di esso
  sull'host, come un file locale. Il contenuto delle cartelle di un host viene tenuto in memoria per un minuto; una
  configurazione salvata in Editora si applica subito.

Le note personali su un file remoto vengono salvate con il percorso con cui l'hai aperto, non
con la destinazione di un collegamento simbolico, quindi un file aperto tramite un collegamento simbolico e tramite il suo
percorso reale ha un insieme di note separato per ciascuno.

## Dietro le quinte

Un percorso remoto è un vero `java.nio.file.Path` su un filesystem SFTP, quindi gli stessi
percorsi di codice per apertura, salvataggio, elenco e ricerca funzionano senza modifiche. Il trasporto è Apache
MINA SSHD. I salvataggi usano una rinomina atomica lato server quando l'host la supporta. Se una
sostituzione sicura non può essere completata, Editora conserva la copia remota precedente
anziché rischiare un file parziale.

Ogni finestra si connette attraverso un unico client SSH condiviso, che è ciò che permette a una
connessione autenticata di passare alla finestra del progetto; ogni finestra verifica comunque
da sola le chiavi host e pone da sola le domande di accesso. Editora raggiunge l'agente SSH
tramite il suo socket Unix o, su Windows, la sua named pipe senza alcuna libreria nativa,
e non offre al server l'inoltro dell'agente.

## Strumenti in un container

Una cartella di progetto su questo computer montata con bind in un container **Docker**
o **Podman** in esecuzione può far eseguire i suoi strumenti **dentro il container**: Git
e `gh`, Esegui, build e test, language server e debugger, ciascuno con il
`PATH`, l'ambiente e l'utente del container stesso. I file restano dove sono e
li modifichi qui come in qualsiasi progetto locale; si spostano solo i comandi.

### Quale container

- **Il dev container del progetto.** Quando la cartella del progetto ha una configurazione di dev container
  (`.devcontainer/devcontainer.json`, `.devcontainer.json` o una cartella
  `.devcontainer`) e la CLI di Dev Containers o VS Code ha avviato un
  container per essa, Editora trova quel container dalla cartella per cui è stato
  avviato. Un progetto senza una tale configurazione non viene mai cercato, quindi aprirlo
  non esegue alcun comando del motore.
- **Un container scelto da te.** **Container: Esegui gli strumenti di questo progetto in un
  container…** (`container.attach`) elenca i container in esecuzione, e quello
  che scegli viene ricordato per la cartella del progetto.

In entrambi i casi, uno dei mount di tipo bind del container deve coprire la cartella del progetto;
un volume con nome non conta. Se ne scegli uno che non la copre, Editora dice che il
container non è in esecuzione o non monta la cartella. Il comando funziona nella finestra di un
progetto su questo computer; altrove ti chiede di aprirne prima uno.

Editora cerca il container quando il progetto si apre, e di nuovo quando la sua
finestra torna in primo piano (al massimo ogni 30 secondi), quindi un dev container
avviato o fermato nel frattempo viene rilevato. La barra di stato dice quando gli strumenti del progetto
iniziano a essere eseguiti in un container, e quando tornano a essere eseguiti su questo computer.
I comandi vengono eseguiti come il `remoteUser` (o `containerUser`) del dev container, altrimenti come
l'utente dell'immagine stessa.

### Consentire un container

La prima volta che gli strumenti di un progetto potrebbero essere eseguiti in un container, Editora chiede una volta
(**Esegui gli strumenti in un container**) se eseguirli lì. La domanda nomina il
container, la cartella e il comando del motore, e dice che Editora tiene
i file di lavoro in `~/.cache/editora` lì.

- **Consenti** viene ricordato per quel container, per nome, insieme alle risposte degli host
  in `connections.json`.
- **Non ora** mantiene gli strumenti del progetto su questo computer, e non viene richiesto di nuovo
  finché non riavvii Editora.

Scegliere un container con *Esegui gli strumenti di questo progetto in un container…* è
già il consenso, quindi non chiede nulla.

**Container: Esegui gli strumenti di questo progetto qui** (`container.detach`) torna indietro:
dimentica il container scelto per il progetto, revoca il consenso, e gli
strumenti tornano a essere eseguiti su questo computer. Per un dev container che lasci in questo modo non viene richiesto
di nuovo finché non riavvii Editora.

Finché un container non è consentito, e mentre
[Esegui comandi sull’host remoto](#allowing-a-host-to-run-commands) è disattivato, gli
strumenti del progetto vengono eseguiti su questo computer, come per qualsiasi cartella locale.

### Cosa viene eseguito nel container

| Funzione | In un container |
| --- | --- |
| [Git](/docs/git) | Tutto ciò che fa Git, con il `git` del container e la configurazione e le credenziali del container. Le impostazioni ignore-revs di blame funzionano come su un host SSH. |
| [GitHub](/docs/github) | Il `gh` del container stesso, con l'accesso effettuato lì. |
| [Esecuzione, build e test](/docs/run-debug#running-in-a-container-or-wsl) | Esegui su un file, una classe main, configurazioni di esecuzione, con output, input e Arresta come in locale; e build ed esecuzioni di test Maven, Gradle, npm, Cargo e Go, con output e Arresta (la console Output non accetta input). Java è quello del container stesso. |
| [Language server](/docs/lsp#language-servers-in-a-container-or-wsl) | Ogni server viene eseguito nel container, quello che trova il suo `PATH`. Il jdtls di Java tiene il suo indice nel container. In una cartella che non hai reso attendibile, i server che caricano la build del progetto attendono, come in locale ([dettagli](/docs/lsp#servers-that-load-a-projects-build)). |
| [Debug](/docs/debugging-adapters#debugging-in-a-container-or-wsl) | Python (debugpy), JavaScript (vscode-js-debug) e Java (java-debug nel jdtls del container), come su un host SSH. |
| [Strumenti esterni](/docs/external-tools#running) | Ogni strumento, con i percorsi del container nelle sue macro. |

Gli strumenti sono quelli che trova il `PATH` del container; i comandi degli strumenti per host
sotto **Impostazioni → Remoto → Questo host** appartengono ai siti SSH salvati. Le impostazioni che
nominano programmi su questo computer, come il tuo comando Git locale o il JDK predefinito,
non vengono usate per un progetto i cui strumenti vengono eseguiti in un container.

Tutto ciò che legge i file lavora su di essi qui, come in qualsiasi progetto locale:
modifica, ricerca (Trova nei file usa il ripgrep di questo computer), Cronologia locale e
il controllo delle modifiche esterne, perché una cartella montata con bind appartiene a questo
computer.

### Porte e debugger

Un debugger che ascolta su una porta dentro il container, come vscode-js-debug
o la porta di debug Java che jdtls apre, viene raggiunto da qui qualunque sia la
rete del container, compresi Podman rootless e Docker Desktop. Per ogni
connessione Editora esegue un piccolo relay nel container, che ha bisogno di uno tra
`nc`, `bash` o `python3`. La maggior parte delle immagini ha almeno `bash`; in una che non ha nessuno
dei tre, la porta non può essere raggiunta e la sessione di debug spiega il perché.

### I file di Editora nel container

Editora tiene i suoi file di lavoro in `~/.cache/editora` nella home del container:
l'indice del language server Java, il plugin java-debug che fornisce, le classi che
compila per fare il debug di un file Java fuori da un progetto, e la configurazione ignore-revs
di blame. Così l'indice sopravvive a un riavvio di Editora, e Debug funziona su un
file Java isolato e con il plugin java-debug di Editora stesso, come su un host SSH. La
cartella dura quanto il container: un container creato da zero parte
senza di essa, e jdtls ricostruisce il suo indice.

### Quando Editora si ferma

In una normale chiusura, Editora ferma i programmi che ha avviato nel container. Terminare
il lato della connessione di Editora non li termina, quindi se Editora viene terminato forzatamente o
va in crash, l'avvio successivo ferma qualsiasi language server, debugger, build o esecuzione
rimasti nel container, dopo aver verificato che il processo sia ancora quello che Editora
aveva avviato.

### Docker o Podman

Il motore è il comando **Motore dei container** in **Impostazioni → Remoto**, sotto
*Esegui comandi sull’host remoto*: `docker` (anche quando è vuoto) o `podman`,
che accetta gli stessi argomenti. Può essere una riga di comando, come
`flatpak-spawn --host docker`. Editora lo esegue su questo computer con il `PATH`
che ricostruisce dalla tua shell di login, quindi un motore che il tuo terminale trova viene trovato
anche quando Editora viene avviato dal desktop.

## Strumenti in WSL (Windows)

Su Windows, un progetto dentro una distribuzione WSL, aperto tramite il suo percorso Windows
`\\wsl.localhost\Ubuntu\home\ana\app` (o il più vecchio `\\wsl$\Ubuntu\…`), può far eseguire
i suoi strumenti **dentro quella distribuzione**: Git e `gh`, Esegui, build e test,
language server e debugger, con gli strumenti Linux della distribuzione stessa e
l'ambiente di login del suo account, invece di programmi Windows che leggono i file
attraverso la condivisione. Ciò che viene eseguito lì è lo stesso che per un
[container](#what-runs-in-the-container).

### Consentire una distribuzione

La prima volta che un progetto del genere si apre, Editora chiede una volta (**Esegui gli strumenti in WSL**)
se eseguire i suoi strumenti nella distribuzione. La domanda nomina la
distribuzione e la cartella, e dice che Editora tiene i file di lavoro in
`~/.cache/editora` lì.

- **Consenti** viene ricordato per quella distribuzione, insieme alle risposte degli host.
- **Non ora** mantiene gli strumenti del progetto su Windows finché non riavvii Editora.

**Container: Esegui gli strumenti di questo progetto qui** (`container.detach`) ritira la
risposta, e gli strumenti tornano a essere eseguiti su Windows. Come per i container, l'interruttore
[Esegui comandi sull’host remoto](#allowing-a-host-to-run-commands) deve essere attivo.

### Dentro la distribuzione

Un file nella distribuzione viene passato ai suoi strumenti tramite il suo percorso Linux
(`/home/ana/app/…`), e un file su un'unità Windows tramite il suo percorso `/mnt/c/…`
(il mount predefinito delle unità in WSL). Il
primo comando può dover attendere mentre WSL avvia la distribuzione. I file di lavoro di Editora,
come l'indice del language server Java e il plugin java-debug, si trovano
in `~/.cache/editora` nella home della distribuzione. La porta di un debugger dentro la
distribuzione viene raggiunta come in un container, attraverso un relay che ha bisogno di `nc`,
`bash` o `python3` lì. Se Editora viene terminato forzatamente, l'avvio successivo ferma ciò che aveva
lasciato in esecuzione nella distribuzione, con la stessa verifica che per un container.

### Modifiche esterne in WSL

Windows non può controllare una cartella sulla condivisione `\\wsl.localhost`, quindi Editora controlla
la cartella del progetto dentro la distribuzione: un `git pull` o una build eseguita
lì raggiunge l'albero del Progetto, Git e i language server. Con
`inotifywait` nella distribuzione (il pacchetto `inotify-tools`) le modifiche vengono
segnalate subito; senza, la cartella viene controllata ogni pochi secondi. Mentre gli strumenti del progetto vengono eseguiti su Windows, le modifiche fatte fuori da Editora
in una cartella del genere non vengono rilevate.
