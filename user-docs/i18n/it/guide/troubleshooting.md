---
title: Risoluzione dei problemi
description: "Un primo avvio bloccato, trovare gli strumenti esterni, Doctor, i plugin che non funzionano, il log dell'applicazione, il recupero dopo un arresto anomalo, le prestazioni e il ripristino della configurazione."
source: d44e5e5c7c4e
---

## Un launcher viene bloccato al primo avvio

L'installatore Windows non è firmato, quindi Windows lo blocca finché non lo
consenti. Lo fai una sola volta.

- **Windows**: quando esegui il `.msi` scaricato, SmartScreen mostra *Windows ha
  protetto il PC*. Fai clic su **Ulteriori informazioni**, poi su **Esegui
  comunque**. L'installatore installa Editora per tutti gli utenti del computer,
  quindi Windows chiede poi i diritti di amministratore, e la sua richiesta
  indica l'editore come *Sconosciuto*. Una volta installato, Editora si avvia
  senza queste richieste.
- **macOS**: l'app è firmata e autenticata da Apple. La prima volta che la apri,
  macOS chiede una volta se aprire un'app scaricata da Internet; fai clic su
  **Apri**.

Per verificare che un download sia quello generato dal workflow di release, vedi
[Verificare un download](/docs/getting-started#checking-a-download).

## Gli strumenti esterni non vengono trovati

Language server, adattatori di debug, `git`, `mmdc` e l'esecutore di file sono
programmi esterni che Editora avvia. Un'app avviata dall'interfaccia grafica
eredita un `PATH` ridotto che spesso non include le cartelle di Homebrew, di npm
e dei gestori di versioni, quindi uno strumento che funziona nel tuo terminale
può risultare "non trovato" nell'app.

Editora ricostruisce il `PATH` dalla tua shell di login più le posizioni di
installazione abituali prima di avviare qualsiasi cosa, il che recupera la
maggior parte delle configurazioni (compresi i bin per versione di
nvm/fnm/asdf). Un ambiente Python che hai attivato prima di avviare Editora
(`$VIRTUAL_ENV`, `$CONDA_PREFIX`) resta al primo posto in quel `PATH`.
[Doctor](#doctor) mostra il comando che ogni funzione ha trovato, oppure che non
ne ha trovato nessuno. Se uno strumento continua a non essere trovato:

- Imposta il suo percorso assoluto nella pagina delle Impostazioni pertinente
  (LSP, Debug, Mermaid).
- Verifica che si avvii da una semplice shell di login, perché è quello il
  `PATH` che Editora legge.
- Su Windows non esiste la convenzione della shell di login, quindi preferisci
  impostare percorsi assoluti.

## Doctor

**Vista: Doctor** (`view.doctor`, nel menu Strumenti) apre in una scheda intera
un rapporto di salute di ogni comando esterno su cui si basano le funzioni di
Editora: se ogni strumento è installato, quale versione, e se Editora guarda la
copia giusta, con una soluzione **Installa…**, **Attiva** o **Impostazioni…**
sulle righe che ne hanno bisogno. Parti da lì quando qualcosa che dovrebbe
funzionare non funziona, e usa **Copia rapporto** per incollare l'intero rapporto
in una segnalazione di errore. Ogni riga e ogni pulsante sono descritti in
[Doctor](/docs/doctor).

### Installa aggiornamento… per i server più vecchi di quelli di Editora

Un server o uno strumento che Editora installa alla versione con cui è testato
riceve un pulsante **Installa aggiornamento…** in Doctor quando la tua copia è più vecchia.
Vedi
[Installa aggiornamento… per i server più vecchi di quelli di Editora](/docs/doctor#update-for-servers-older-than-editoras).

## Un language server si avvia ma non fa nulla

La barra di stato mostra un segmento **LSP: \<server\>**, con ciò che il server
sta facendo (**· in avvio**, **· al lavoro**, **· indicizza**, **· non
risponde**, **· fermo**), e una barra di caricamento mentre si inizializza.
**· indicizza** è normale dopo una pulizia del workspace Java (Clean Java
Workspace) o alla prima apertura: un grande progetto Java può richiedere diversi
minuti per l'indicizzazione, e ricerche e riferimenti la attendono. *LSP: Mostra
il log del server…* (`lsp.showServerLog`)
mostra cosa ha detto, il che di solito indica il problema. Se non si stabilizza
mai, riavvialo con *LSP: Riavvia il server…* (`lsp.restartServer`), oppure
riavvia tutti i server con *LSP: Riavvia i language server*
(`lsp.restartServers`). Per Java in particolare, un processo `jdtls` rimasto da
un'esecuzione precedente può tenere il blocco del suo workspace; la scomparsa
della barra di caricamento è il segno che l'handshake si è completato. Un server
che si avvia ma poi fallisce le sue richieste viene annunciato nella barra di
stato (`lemminx-maven: internal error on hover — see the
log`), fermato dopo tre errori consecutivi e mostrato come avviso in Doctor, con
**Installa…** per un server che Editora installa;
il server Maven `pom.xml` la cui cartella manca di alcuni jar viene indicato come
*incompleto* in Impostazioni → LSP e in Doctor, e il suo **Installa…** lo ripara.

Un server le cui richieste scadono due volte di seguito viene segnalato una
volta, con il suo nome: *Non risponde: le sue richieste scadono. Esegui «Riavvia
il server…» per avviarlo di nuovo.* Quando torna a rispondere, la barra di stato
dice *Risponde di nuovo*. I timeout non contano mentre il server è occupato:
mentre jdtls sta ancora importando un progetto, o mentre un server segnala un
lavoro in corso. Non contano nemmeno le richieste inviate prima che il server
abbia finito di avviarsi.

**Formatta documento** dice perché non ha cambiato nulla. *Già formattato* significa
che il server ha risposto senza modifiche, o con modifiche che nel complesso non
cambiano nulla (una pagina HTML che finisce già come chiede il suo
`insert_final_newline` di EditorConfig, per esempio); non resta nessun passo di
annullamento. Altrimenti dice *Formattazione non riuscita: il language
server non ha risposto in tempo*, *Formattazione non riuscita: il language
server si è fermato prima di rispondere*, oppure *Formattazione non
riuscita:* seguito dall'errore del server.

## Java mostra errori su ogni import, o un server non si avvia mai

In una cartella che non hai [reso attendibile](/docs/trusted-folders), i
language server che eseguirebbero la build del progetto per caricarlo vengono
trattenuti. jdtls di Java si avvia senza la build Maven o Gradle, quindi le
dipendenze del progetto e gli altri moduli non vengono risolti; i server Kotlin,
Scala, Rust, Ruby, C# e Clojure non si avviano affatto. Il file lo dice, con
**Rendi attendibile**. Rendere attendibile la cartella riavvia il server con la
build. Vedi
[Server che caricano la build di un progetto](/docs/lsp#servers-that-load-a-projects-build).

## Il JavaScript in una pagina HTML non completa nulla

Se il completamento dopo `document.` in uno `<script>` non offre nulla e non c'è
aiuto sui parametri, il server HTML non trova le librerie di TypeScript (il suo
log dice *Unable to load library*). Succede con una copia di
vscode-langservers-extracted installata con npm per conto proprio, come con
`npm install -g`. La prima pagina HTML aperta da una finestra lo dice in un
banner, e così la riga HTML di Doctor: fai clic su **Aggiorna** in uno dei due,
oppure su **Installa…** nella scheda HTML in Impostazioni → LSP, per installare
la copia di Editora, e lascia vuoto il comando HTML perché venga usata. Vedi
[Installarlo](/docs/html-language-server#installing-it).

## I language server usano il Node.js sbagliato

Il Node.js scelto nella scheda **Node.js** in **Impostazioni → Strumenti di
build** esegue ogni language server installato con npm, non solo quello di
TypeScript: i server HTML, CSS, JSON, YAML e Bash, Pyright e gli altri. Se è
vuoto, girano sul `node` nel `PATH`. Il `.nvmrc` o il `.node-version` di un
progetto non li cambia, quindi un vecchio Node.js fissato per il progetto non può
romperli; solo il server TypeScript segue il file di versione del progetto
(tramite nvm), come fa l'[esecuzione](/docs/javascript-typescript#running). La
riga di un server che avviserebbe della mancanza di Node.js non lo fa, quando
quell'impostazione ne indica uno che esiste.

L'installazione usa l'npm accanto a quel Node.js quando c'è, quindi i server
installati con npm si installano anche senza nulla nel `PATH`. Un server
installato con `npm install -g` in quel Node.js (Bash, YAML, Pyright e gli altri
server npm) viene trovato nella sua cartella anche quando quella cartella non è
nel `PATH`: Impostazioni, Doctor e il controllo di installazione del banner
guardano lì dopo il `PATH`. Se npm è configurato per mettere i pacchetti globali
altrove, l'installazione fallisce e dice dove sono finiti: *npm lo ha
installato, ma Editora non trova yaml-language-server: npm lo ha messo in
…/bin. Aggiungi quella cartella al PATH, oppure scegli il Node.js lì in
Impostazioni → Strumenti di build → Node.js, poi riprova*.

Anche la riga **Prerequisiti di installazione** di Doctor conta quel Node.js e
l'npm che gli sta accanto, quindi una macchina senza `node` o `npm` nel `PATH`
non viene segnalata come priva di essi; sono elencati come *npm, node (da
Impostazioni → Strumenti di build → Node.js)*.

## Le funzioni TypeScript sono spente o mostrano falsi errori

JavaScript e TypeScript hanno bisogno di un TypeScript con un `tsserver`, ed
Editora installa il proprio: **Installa…** nella scheda TypeScript / JavaScript
in **Impostazioni → LSP** mette typescript-language-server 5.3.0 e TypeScript
5.9.3 nella cartella di configurazione di Editora, non nella tua cartella npm
globale. Non installare un TypeScript più recente globalmente per sistemare il
server:

- **TypeScript 6** tralascia `@types/node` e gli altri pacchetti `@types`
  installati a meno che un tsconfig li elenchi. Il codice Node.js mostra allora
  falsi errori come *Cannot find name 'process'*, e JavaScript mostra nell'hover
  le API di Node come `any`. La riga TypeScript / JavaScript di Doctor e la riga
  **TypeScript** della scheda avvisano: *TypeScript 6.0.3: ignora i pacchetti
  @types*.
- **TypeScript 7** non ha `tsserver`, quindi il server non può avviarsi. La barra
  di stato dice che le funzioni JavaScript e TypeScript sono spente perché
  *TypeScript 7.0.2 non ha tsserver*, e avvisa anche la riga di Doctor.

In entrambi i casi, fai clic su **Installa aggiornamento…** nella riga di Doctor, oppure su
**Installa…** nella scheda. Il TypeScript di Editora viene allora usato anche da
un server che hai installato tu, tranne in una cartella attendibile che ha il
proprio. Quale TypeScript gira, e in quale ordine, è descritto in
[TypeScript e JavaScript](/docs/javascript-typescript#language-server).

Quando la barra di stato dice che *l'unico TypeScript qui è quello di questa
cartella, e la cartella non è attendibile*, rendi attendibile la cartella con
*Progetto: Rendi attendibili le impostazioni di questo progetto*
(`lsp.trustProjectSettings`) oppure installa il TypeScript di Editora.

## Troppi file aperti in un grande progetto JavaScript

In un grande progetto JavaScript o TypeScript, il server TypeScript può esaurire
i watcher dei file: sorveglia ogni cartella `node_modules` che legge. Su Linux
questo si presenta come *too many open files*, o come limite dei watcher dei file
raggiunto, e le modifiche su disco potrebbero non raggiungere più il server.
Editora non può passare opzioni di sorveglianza a `tsserver`, quindi impostale
nel progetto. Aggiungi questo a `tsconfig.json` (o `jsconfig.json`):

```json
"watchOptions": {
  "excludeDirectories": ["**/node_modules"]
}
```

Oppure alza il limite del sistema, per esempio con
`sudo sysctl fs.inotify.max_user_watches=524288`, e metti
`fs.inotify.max_user_watches=524288` in un file sotto `/etc/sysctl.d/` per
mantenerlo. Poi esegui **LSP: Riavvia i language server**.

## Gli import Python risultano errori

`Import "requests" could not be resolved` su un pacchetto che hai installato
significa che Pyright sta guardando un Python diverso da quello in cui si trova
il pacchetto.

- Guarda la voce dell'interprete nella barra di stato, per esempio
  `Python 3.13.5 (PATH)`. `(PATH)` significa che non è stato trovato nessun
  ambiente di progetto.
- Fai clic su di essa, oppure esegui **Python: Seleziona interprete**
  (`python.selectInterpreter`), e scegli l'ambiente del progetto, oppure
  **Sfoglia…** fino al `python` dell'ambiente. Il server recepisce subito la
  modifica. La barra di stato mostra l'interprete con cui Pyright analizza.
- Un `.venv` creato dopo l'apertura del progetto, e i pacchetti aggiunti con
  `pip install`, raggiungono Pyright entro pochi secondi. Non serve riavviare il
  server.
- Una cartella con il proprio `pyproject.toml`, `setup.py`, `setup.cfg` o
  `pyrightconfig.json` ha il proprio Pyright, che usa il `.venv` di quella
  cartella. Un membro di un workspace uv usa il `.venv` del suo workspace, con o
  senza un progetto aperto.
- Un ambiente con un nome diverso da `.venv`, `venv`, `env` o `.env`, o uno fuori
  dal progetto, non viene trovato da solo: sceglilo una volta, e il progetto lo
  mantiene.
- Un `pyrightconfig.json` o una sezione `[tool.pyright]` che imposta `venv`
  prevale sulla scelta all'interno di Pyright.
- La riga **Interprete Python** di Doctor mostra lo stesso interprete, la sua
  versione e il motivo per cui è stato scelto. Il suo **Impostazioni…** apre la
  scheda Python in **Impostazioni → LSP**, dove si imposta l'interprete di
  ripiego.

Vedi [l'interprete Python](/docs/python#the-python-interpreter).

## Formatta documento su Python non cambia nulla

Formatta documento su un file Python esegue Ruff o Black, prima dall'ambiente del
progetto, poi dal tuo `PATH`. Quando lascia il testo invariato, la barra di
stato dice perché:

- **Nessun formattatore Python trovato**: installa `ruff` o `black` nell'ambiente
  del progetto o nel tuo `PATH`.
- **non ha restituito nulla, quindi il testo resta com'era**: il formattatore ha
  saltato il file, di solito perché corrisponde all'impostazione `force-exclude`
  di Black o di Ruff.
- **il risultato supera i 10 MB**: l'output è stato troncato, quindi non viene
  applicato.
- **Allarga il buffer per formattarlo**: il buffer è ristretto (narrowing).
- **Ruff e Black non possono ancora formattare un file su un altro computer**: il
  file si trova su un host remoto, in WSL o in un container. Un language server
  Python che formatta continua a formattarlo.

Nemmeno un file di sola lettura viene formattato, e la barra di stato lo dice.

## Gli strumenti di un progetto non girano nel suo container

Gli strumenti di un progetto [girano in un container](/docs/remote#tools-in-a-container)
solo quando valgono tutte queste condizioni:

- **Esegui comandi sull’host remoto** è attivo in Impostazioni → Remoto.
- Il container è in esecuzione, e uno dei suoi bind mount copre la cartella del
  progetto. Un dev container viene trovato solo quando la cartella del progetto
  stessa ha una cartella `.devcontainer` o un file `.devcontainer.json`.
- Hai consentito quel container. **Non ora** vale finché non riavvii Editora, e
  lo stesso vale per tornare indietro con *Container: Esegui gli strumenti di
  questo progetto qui*. Scegliere il container con *Container: Esegui gli
  strumenti di questo progetto in un container…* lo consente subito.

Editora cerca un dev container quando il progetto si apre e quando la sua
finestra torna in primo piano, al massimo ogni 30 secondi, quindi uno avviato nel
frattempo viene rilevato appena torni alla finestra. Se il selettore dice che non
ci sono container in esecuzione, verifica che il **Motore dei container** in
Impostazioni → Remoto indichi il motore che usi (`docker` o `podman`) e che
elenchi il tuo container in un terminale.

Una sessione di debug che non riesce a raggiungere la sua porta nel container o
nella distribuzione WSL ha bisogno di `nc`, `bash` o `python3` al suo interno;
vedi [Porte e debugger](/docs/remote#ports-and-debuggers).

## Un progetto WSL non vede le modifiche esterne

Windows non può sorvegliare una cartella sulla condivisione `\\wsl.localhost`.
Editora sorveglia un progetto WSL dall'interno della distribuzione, ma solo
mentre gli [strumenti del progetto girano lì](/docs/remote#tools-in-wsl-windows).
Consenti la distribuzione quando viene chiesto, e installa `inotify-tools` al suo
interno perché le modifiche compaiano subito invece che entro pochi secondi. Vedi
[Modifiche esterne in WSL](/docs/remote#outside-changes-in-wsl).

## Gli script di shell non mostrano problemi o non si formattano

Il language server Bash ha bisogno di due programmi ausiliari: **ShellCheck** per
la diagnostica e **shfmt** per Formatta documento. Senza di essi uno script sembra
pulito e Formatta documento non cambia nulla. Un banner sopra lo script lo dice, con
**Installa**, e la scheda **Bash / Shell** in **Impostazioni → LSP** e Doctor
mostrano se ciascuno viene trovato. Installali con i pulsanti Installa… lì,
oppure con **Installa: ShellCheck e shfmt** (`install.shellTools`) nella palette.
Se hai disattivato **Analizza con ShellCheck** o **Formatta con shfmt** nella
scheda Bash / Shell, riattivalo. Vedi [ShellCheck e shfmt](/docs/shell#shellcheck-and-shfmt).

Se ShellCheck gira ma ignora un `.shellcheckrc`, probabilmente il file si trova
in una sottocartella del progetto; ShellCheck lo legge solo dalla cartella del
progetto o da quelle superiori. Vedi [Dove ShellCheck trova .shellcheckrc](/docs/shell#where-shellcheck-finds-shellcheckrc).

Uno script i cui problemi di ShellCheck sembrano mancare, mentre altri mostrano i
loro, potrebbe essere uno script zsh: ShellCheck non può controllare zsh, e il
contatore dei problemi dice **Non controllato**. Un `PKGBUILD` non mostra SC2034
o SC2154 per scelta.

Gli avvisi del server stesso, come un programma ausiliario che non è riuscito a
trovare, sono nel log dell'applicazione (sotto).

## Il debug Java non si avvia o non applica le modifiche

Quando la riga di stato della finestra Debug dice *Non avviato: l’importazione
non è riuscita*, il language server Java non è riuscito a importare il progetto
Maven o Gradle, quindi non è stato compilato né avviato nulla. La console di
debug elenca gli errori dell'importazione. Correggi il file di build ed esegui di
nuovo il debug. Quando gli errori nominano una versione di Java, scegli un altro
**JDK predefinito** in **Impostazioni → Strumenti di build**.

*Non avviato: la compilazione non è riuscita* significa che il progetto ha
errori di compilazione; la console di debug li elenca, con un link a ogni riga.

Quando un salvataggio durante una sessione dice che le modifiche al codice non
sono state applicate perché *il programma usa Java N, ma il codice è stato
compilato per Java M*, il programma gira su un JDK diverso da quello per cui
compila il language server. Scegli il JDK del programma come **JDK
predefinito**, oppure riavvia la sessione di debug. Vedi
[Strumenti di build](/docs/build-tools) per sapere su quale JDK gira un programma.

## Un plugin non fa nulla o impedisce l'avvio di Editora

La riga di un plugin in **Impostazioni → Plugin** dice perché non si è caricato
o avviato, e [`--disable-plugins`](/docs/cli#flags) avvia Editora senza alcun
plugin. Vedi [Plugin: risoluzione dei problemi](/docs/plugins#troubleshooting).

## Vedere gli errori in una build pacchettizzata

Un'app pacchettizzata non ha una console visibile. Editora cattura il suo logging
e le eccezioni non gestite in un **Log dell’applicazione**. È il log di Editora
stesso, non l'output di un programma di cui fai il debug, che si trova nella
console di debug.

- Aprilo con **Impostazioni → Avanzate → Mostra log dell’applicazione…** oppure
  con **Vista: Log dell’applicazione** (`view.debugLog`).
- Viene anche replicato in `editora-session.log` nella tua cartella di
  configurazione, così sopravvive a un arresto anomalo per una segnalazione di
  errore. La sessione precedente mantiene il suo file come
  `editora-session.prev.log`, quindi riaprire Editora dopo un arresto anomalo non
  cancella il log che lo ha registrato. Nessuno dei due file entra in
  un'esportazione della configurazione.

Il **registro messaggi** (fai clic sul messaggio della barra di stato, oppure
`view.messageLog`) conserva una cronologia della sessione dei messaggi
temporanei della barra di stato. Il menu del clic destro di un messaggio ha
**Copia** (*Registro messaggi: Copia*, `messageLog.copySelected`); anche Ctrl+C
(⌘C), o la scorciatoia di copia della tua mappatura dei tasti (`M-w` in Emacs),
copia. Esc, o la scorciatoia di annullamento della tua mappatura dei tasti (`C-g` in
Emacs), lo chiude. *Registro messaggi: Svuota* lo svuota.

## Segnalare un problema

**Aiuto → Segnala un problema…** (`help.reportProblem`, anche un pulsante nella
finestra del log dell'applicazione) prepara una segnalazione di errore dal log
dell'applicazione di questa sessione e di quella precedente. Elenca anche la
versione di Editora, il Java su cui gira, il tuo sistema operativo e i tuoi
plugin, e chiude quel blocco con una riga *Settings:* che dice come è configurato
Editora: il tema, la lingua, la mappatura dei tasti, lo zoom dell'interfaccia, la
dimensione del carattere, quali barre sono visibili e quali funzioni sono attive
(language server, debug, Git, plugin, IA e così via). Quella riga non contiene
percorsi, indirizzi o chiavi. Prima che tu la veda, Editora sostituisce ciò che
sembra privato: i percorsi nella tua cartella home, il tuo nome utente, gli
indirizzi e-mail, le credenziali negli URL, le intestazioni di autenticazione e i
valori con la forma di token. La finestra dice quanti ne ha sostituiti.

La segnalazione viene mostrata, e puoi modificarla, prima che qualcosa lasci il
tuo computer. Editora non invia nulla da solo:

- **Apri issue su GitHub** copia la segnalazione e apre una nuova issue nel tuo
  browser con la segnalazione già compilata. Una segnalazione troppo lunga per il
  link viene invece lasciata negli appunti, perché tu la incolli nel campo
  *Problem report* della issue. Descrivi cosa è successo, poi invia la issue tu
  stesso.
- **Copia** e **Salva…** ci sono per qualsiasi altro modo di inviarla.

La issue è pubblica, quindi leggi prima la segnalazione ed elimina tutto ciò che
preferiresti non condividere.

Quando Editora non si avvia, esegui invece `editora --report` (vedi
[opzioni della riga di comando](/docs/cli#flags)). Scrive la stessa segnalazione
nella cartella corrente, ne stampa il percorso e il link di una nuova issue, e
apre entrambi. La sua riga *Settings:* proviene dal file delle impostazioni, e lo
dice quando quel file non si può leggere.

## Dopo un arresto anomalo o un salvataggio interrotto

- **Modifiche non salvate.** Se Editora non si è chiuso normalmente (un arresto
  anomalo, un kill, un logout, un calo di corrente), l'avvio successivo apre
  **Recupera modifiche non salvate** con il testo di ogni scheda che aveva
  modifiche non salvate. Vedi
  [recupero dopo un arresto anomalo](/docs/undo-history#crash-recovery). Riapri
  l'elenco in qualsiasi momento con `file.recoverUnsavedEdits`.
- **Un salvataggio che non è terminato.** Alcuni file vengono sovrascritti sul
  posto anziché sostituiti. Mentre succede, il loro contenuto precedente viene
  conservato in `save-backups/` nella cartella di configurazione. Se Editora si
  ferma a metà, l'avvio successivo mostra una finestra **Salvataggio non
  completato** che indica la copia di backup e offre **Ripristina il contenuto
  precedente**, **Tieni il file attuale** o **Decidi più tardi**. Tieni il file
  attuale elimina la copia di backup. Quando il file stesso non c'è più, la copia
  di backup è l'unica rimasta e quel pulsante diventa **Elimina la copia**.
- **Salva come amministratore.** Il file viene copiato accanto a sé stesso
  (`<name>.editora-backup`) prima di essere sovrascritto, e rimesso al suo posto
  se la scrittura fallisce. Se non può essere rimesso nemmeno così, la barra di
  stato indica la copia di backup, e il successivo salvataggio come
  amministratore di quel file viene rifiutato finché non la ripristini o la
  rimuovi.
- **Un refactoring che sposta o elimina file.** Se Editora viene interrotto a
  metà di uno, riaprire il progetto mostra una finestra **Refactoring
  interrotto** che elenca i file che erano stati messi da parte e offre di
  rimetterli al loro posto.
- **Un file di configurazione danneggiato.** Un file di configurazione vuoto o
  illeggibile all'avvio viene copiato in `<name>.corrupt.bak` e segnalato nella
  barra di stato invece di essere reimpostato in silenzio. Vedi
  [Configurazione](/docs/configuration#safety-copies).

## Due editor mostrano impostazioni diverse

Due processi di Editora sulla stessa cartella di configurazione (il secondo
avviato con `--new-instance`) non sovrascrivono i dati l'uno dell'altro, ma
ciascuno legge le modifiche dell'altro solo all'avvio. Riavvia quello che sembra
non aggiornato. Vedi
[Configurazione](/docs/configuration#two-editors-on-one-config-folder).

## La sincronizzazione delle impostazioni mostra "Sinc. ⚠"

Il segmento della barra di stato significa che l'ultima sincronizzazione
automatica è fallita; fai clic su di esso per aprire **Impostazioni →
Sincronizzazione**, dove la riga Stato indica il motivo. Le sincronizzazioni
automatiche non chiedono mai le credenziali, quindi un repository che richiede
una password o una passphrase SSH fallisce finché un credential helper o un
agente SSH non può fornirla. Esegui **Sincronizzazione impostazioni:
Sincronizza ora** (`sync.now`) per riprovare con il tuo credential helper. Vedi
[Sincronizzazione impostazioni](/docs/settings-sync#credentials-and-failures).

## Un file mostra i caratteri sbagliati

Editora legge un file come UTF-8 a meno che un byte-order mark o una regola
`charset` di `.editorconfig` non dica altrimenti. Un file in un'altra codifica si
apre comunque senza perdere alcun byte, ma il suo testo accentato o non latino
può apparire incomprensibile, e la codifica nella barra di stato viene mostrata
nel colore di avviso. Fai clic su di essa e scegli **Riapri con codifica…** con
la codifica reale del file (Shift_JIS, windows-1251, GBK e così via). Editora
ricorda la scelta per quel file. Vedi
[Codifiche dei file](/docs/workspace#file-encodings).

## Prestazioni

Editora punta a restare reattivo sui file grandi. Rinuncia alle funzioni
costose su un file oltre queste dimensioni, e lo dice:

| Un file con | Si apre |
| --- | --- |
| 50.000 righe o più | Con tutto tranne il suo language server, a meno che il linguaggio non lo mantenga più a lungo (vedi [Language server](/docs/lsp)); **Impostazioni → Editor → Prestazioni** imposta quel numero di righe |
| 200.000 righe o più, oppure 16 MB o più | In modalità file di grandi dimensioni e in [Modalità Visualizzazione](/docs/editing#read-only-and-view-mode), senza evidenziazione, ripiegamento, Struttura, controllo ortografico, minimappa, annullamento e language server; la riga di stato elenca cosa è spento, e la finestra Struttura dice perché è vuota |
| Una riga di un milione di caratteri o più, oppure codice minificato | In [Modalità Visualizzazione](/docs/editing#read-only-and-view-mode), con il motivo |
| Circa 50 MB o più | In sola lettura, con un caricamento limitato |
| Più della memoria rimasta (di solito un secondo o terzo file molto grande) | In sola lettura, come una porzione della sua parte iniziale; chiudi le altre schede grandi e riaprilo per modificarlo |

Un file in Modalità Visualizzazione per uno di questi motivi si modifica
con **Attiva modifica**; la barra di stato dice allora **Modificabile, senza
annulla** finché l'annullamento è spento.

All'interno di un file:

| Cosa | Effetto |
| --- | --- |
| Una riga più lunga di 20.000 caratteri | Senza evidenziazione della sintassi; il resto del file sì |
| Una riga di 2.000 caratteri o più con più di 400 token, o una che richiede troppo tempo da colorare | Mostrata come testo semplice |
| Una riga di 10.000 caratteri, o una lunga sequenza senza spazi (codice minificato, un'immagine incorporata) | Il file si apre senza a capo anche dove l'[a capo automatico](/docs/editing#word-wrap) è attivo; *Vista: Attiva/disattiva a capo automatico* lo manda a capo comunque |
| Trova in un file molto grande | Cerca in background e tiene al massimo 100.000 corrispondenze attorno a quella corrente, quindi il conteggio può indicare "N di 100.000+"; Successivo, Precedente, Sostituisci e Sostituisci tutto raggiungono comunque ogni corrispondenza |

Se la modifica o lo scorrimento sembrano pesanti:

- Controlla se un language server è occupato (la barra di caricamento LSP).
- Prova la **Modalità UI semplice** (`view.toggleSimpleMode`), che elimina il
  margine, la minimappa e le funzioni più pesanti.
- Le build native impostano opzioni prudenti per heap e GC e includono una cache
  AOT delle classi per un avvio più rapido; una cache mancante ripiega
  semplicemente su un avvio normale.

### L'intera finestra è lenta (menu, scorrimento, digitazione)

[Attività](/docs/activity) mostra dove va il tempo: il **Ritardo del thread della
UI**, la CPU di Editora stesso, e se l'impegnato è un language server, una build
o un plugin.

Se tutto sembra lento, non un solo file, Editora potrebbe disegnare con la CPU.
Chiede prima la GPU a JavaFX; quando questa non può avviarsi, JavaFX ripiega sul
rendering software. Editora lo dice allora una volta nella barra di stato, la
riga **Rendering grafico** di [Doctor](#doctor) mostra **software (CPU)**, e i
menu si aprono senza ombra, che è costosa da ridisegnare con la CPU.

Su Linux la causa abituale è un driver grafico aggiornato senza riavviare: le
librerie del driver non corrispondono più al modulo del kernel ancora caricato, e
OpenGL non può avviarsi. `nvidia-smi` segnala allora
`Driver/library version mismatch`. Riavvia il computer. Possono causarlo anche un
display X remoto (`ssh -X`), una macchina virtuale senza accelerazione 3D o un
driver mancante. Per vedere il motivo indicato da JavaFX, avvia Editora da un
terminale con `-Dprism.verbose=true` nelle sue opzioni Java.

## Ripristinare o isolare la configurazione

- **Ripristina valori predefiniti** in **Impostazioni → Avanzate** reimposta ogni
  preferenza, compresa la scelta della mappatura dei tasti, che torna a Emacs. Lo
  zoom del testo viene mantenuto, e le tue riassegnazioni dei tasti restano
  memorizzate con la mappatura dei tasti in cui le hai fatte, così si applicano di
  nuovo quando torni a essa.
  Le preferenze precedenti vengono prima salvate come
  `settings.json.before-reset-<date>.bak` nella cartella di configurazione, e la
  barra di stato indica il file; copialo sopra `settings.json` mentre Editora è
  chiuso per annullare il ripristino.
- **Esporta configurazione…** comprime in zip la cartella di configurazione
  attiva per un backup o una segnalazione di errore.
- Avvia con `--dev` o `--config-dir <path>` per usare una configurazione separata
  senza toccare quella di tutti i giorni. Vedi
  [Configurazione](/docs/configuration) e il
  [riferimento della riga di comando](/docs/cli).
