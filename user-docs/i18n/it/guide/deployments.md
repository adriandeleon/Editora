---
title: Distribuzioni
description: "Tieni un progetto su questo computer ed eseguilo, compilalo e fanne il debug su un host SSH, con ciò che è cambiato copiato lì prima di ogni esecuzione."
source: 9f595f4f2f43
---

Una **distribuzione** ti permette di lavorare su un progetto su questo computer ed eseguirne i
programmi su un altro: un server con il database, una macchina con GPU, o una macchina
con il sistema operativo o l'architettura giusti. I sorgenti restano qui, insieme
ai tuoi language server, a Git e alla Cronologia locale. Prima di un'esecuzione, Editora copia
ciò che è cambiato nel progetto in una cartella su un **host SSH**, poi esegue la
configurazione **lì, in quella copia**.

È il contrario di una [cartella remota](/docs/remote), dove il progetto stesso
vive sull'host e lo modifichi via SFTP. Usa una cartella remota quando i file
appartengono all'host. Usa una distribuzione quando appartengono a questo computer e solo il programma
deve essere eseguito lì.

Una distribuzione usa la stessa connessione SSH, gli stessi accessi, le chiavi dell'host e il
[permesso di eseguire comandi](/docs/remote#allowing-a-host-to-run-commands) di una
cartella remota. Sull'host non viene installato nulla, e questo computer non ha bisogno di
`ssh` né di `rsync`.

## Configurarne una

Le distribuzioni di un progetto sono elencate nella finestra **Distribuzioni**: **Esegui →
Distribuzione → Modifica distribuzioni…** (`deploy.edit`), o **Distribuzioni…** accanto a
**Esegui su** nella finestra Configurazioni di esecuzione. **Aggiungi** ne crea una e **Rimuovi**
ne elimina una. Ogni campo viene salvato quando lo lasci; non c'è un pulsante Salva.

| Campo | Cosa contiene |
| --- | --- |
| **Nome** | Come le configurazioni di esecuzione e i comandi vi fanno riferimento. Rinominarla la rinomina in ogni configurazione che la usa. |
| **Host**, **Porta** | Il server SSH. **Da un sito salvato** compila host, porta, utente, autenticazione e file chiave da uno dei tuoi [siti salvati](/docs/remote#saved-sites), e la cartella dall'ultimo percorso del sito quando la cartella è ancora vuota. |
| **Utente** | L'account sull'host. |
| **Autenticazione**, **File chiave** | Le tue chiavi `~/.ssh` predefinite, un file chiave specifico o una password, come per una [cartella remota](/docs/remote#authentication). Una password o una passphrase viene chiesta all'apertura della connessione e non viene mai memorizzata. |
| **Cartella sull’host** | Una cartella assoluta che contiene la copia, come `/home/you/apps/project`. Viene creata alla prima distribuzione se manca. Una cartella che non si può usare viene segnalata mentre digiti ([vedi sotto](#what-a-deploy-never-does)). |
| **Escludi** | I pattern dei file da non inviare, uno per riga ([vedi sotto](#what-is-sent)). |
| **Opzioni** | **Invia solo ciò che Git traccia o traccerebbe (.gitignore)**, **Rimuovi i file eliminati dal progetto** e **Invia al salvataggio**. Le prime due sono attive per una nuova distribuzione. |

![La finestra Distribuzioni con una distribuzione, staging: Host staging.example.com, porta 22, Utente ada, autenticazione automatica, Cartella sull'host /srv/apps/shelf, un elenco Escludi vuoto e le caselle delle Opzioni, con i pulsanti Distribuisci ora e Chiudi](/screenshots/docs/deployments.png "Una distribuzione verso un host di staging, compilata.")

Le distribuzioni appartengono a un progetto su questo computer. In un progetto remoto, o nella
finestra Nessun progetto, i comandi di distribuzione dicono di aprire la finestra di un
progetto locale.

## Eseguire su una distribuzione

Nella finestra **Configurazioni di esecuzione** (`run.editConfigs`), **Esegui su** sceglie
dove viene eseguita una configurazione: **Questo computer** (il valore predefinito), o una delle
distribuzioni del progetto. I selettori che elencano le configurazioni, come **Esegui: Configurazione di
esecuzione…**, lo mostrano dopo ciò che la configurazione avvia:
*com.example.App · su app-server*.

Quando **esegui** una configurazione che gira su una distribuzione, Editora:

1. Salva ogni file modificato del progetto.
2. Distribuisce: copia ciò che è cambiato nella cartella della distribuzione. La console di esecuzione
   mostra l'avanzamento, e la sua prima riga è il riepilogo della distribuzione, come
   *Distribuito su app-server: 3 inviati, 1 rimossi, 412 aggiornati*. Interrompi annulla la
   distribuzione dopo il file in corso di invio.
3. Esegue il [passo prima dell'avvio](/docs/run-debug#a-step-before-the-launch) della configurazione,
   poi il programma, sull'host, nella copia.

Un'altra esecuzione mentre uno di questi passi è in corso viene rifiutata, e lascia la
distribuzione e l'avvio come sono: Interrompi li annulla comunque.

Il programma viene eseguito come in un [progetto remoto](/docs/run-debug#running-on-a-remote-host):
con gli interpreti, il JDK, gli strumenti e l'ambiente di login dell'host, e con output,
input e Interrompi sulla stessa connessione. Uno script, una cartella di lavoro o
un altro percorso che indica un file dentro il progetto viene trasformato nello stesso punto
della copia, e uno relativo è relativo alla cartella della distribuzione. Il
**JDK** scelto nella configurazione indica una cartella su questo computer, quindi lì non viene
usato; imposta invece la **Cartella del JDK** per l'host in
[Impostazioni → Remoto → Questo host](/docs/remote#what-runs-on-the-host).

I link ai file nella console di esecuzione, come quelli di uno stack trace, aprono i file locali,
perché sono uguali alla copia. **Riesegui** distribuisce di nuovo prima di eseguire.

### Java su una distribuzione

Una configurazione Java viene **compilata sull'host**, dai sorgenti copiati, con
lo strumento di build dell'host stesso:

- **Maven**: il `mvn` dell'host compila il progetto e fornisce il class path
  (come in un progetto remoto, quello del `PATH` invece di un wrapper `./mvnw`).
- **Gradle**: il `./gradlew` del progetto quando ha un wrapper, altrimenti il
  `gradle` dell'host.

Un progetto Java senza nessuno dei due non può essere eseguito su una distribuzione, ed Esegui lo dice. Per eseguire
un jar costruito in un altro modo, usa una configurazione di script shell che lo esegua.

### Debug su una distribuzione

**Debug** su una configurazione Java distribuisce, compila sull'host e avvia lì il
programma sotto il debugger, in ascolto solo sul loopback dell'host stesso.
Editora fa passare quella porta in un tunnel attraverso la connessione SSH e vi si collega, così
breakpoint, passo passo, variabili e stack delle chiamate funzionano sui file locali, come
in qualsiasi [sessione di debug Java](/docs/java#debugging). Il tunnel si chiude
quando il programma termina.

Debug richiede un file Java del progetto aperto in una scheda, attraverso cui il debugger
lavora. Il debug su una distribuzione è solo per Java.

## Cosa viene inviato

Una distribuzione invia solo i file il cui **contenuto** è cambiato dall'ultima distribuzione
in quella cartella. Editora ricorda, su questo computer, cosa vi ha messo ogni distribuzione,
e chiede all'host le dimensioni e le date dei file della cartella con un solo comando. Così una
distribuzione in cui non è cambiato nulla costa un solo scambio, e un cambio di branch che ha
toccato solo le date dei file non invia nulla. I file viaggiano come un unico flusso compresso verso
il `tar` dell'host (file per file via SFTP quando l'host non ha `tar`), e mantengono
le loro date di modifica locali.

Quali file contano come file del progetto:

- Con **Invia solo ciò che Git traccia o traccerebbe (.gitignore)** attivo, e il
  progetto in un repository Git, i file che Git traccia più quelli nuovi che non
  ignora. Altrimenti ogni file nella cartella del progetto.
- Alcune cartelle e alcuni file vengono sempre esclusi: `.git/`, `.hg/`, `.svn/`,
  `.idea/`, `.DS_Store`, `Thumbs.db`, `target/`, `build/`, `out/`, `.gradle/`,
  `node_modules/`, `.venv/`, `venv/`, `__pycache__/`, `*.pyc`, `*.class`,
  `*.hprof`, `*~` e `*.swp`. L'host costruisce il proprio `target/` o
  `node_modules/`; i tuoi locali non vengono inviati.
- **Escludi** aggiunge pattern tuoi, scritti come righe di `.gitignore`:
  `*.log`, `data/`, `/docs/*.pdf`. Una riga `!pattern` invia comunque uno di quelli sempre esclusi:
  `!build/` invia la cartella `build/`.

I segreti sono file come gli altri: un `.env`, un `http-client.private.env.json`
o un file chiave nel progetto viene inviato a meno che **Escludi** non lo indichi, o Git
non lo ignori mentre **Invia solo ciò che Git traccia o traccerebbe** è attivo.

Con **Rimuovi i file eliminati dal progetto** attivo, un file che una distribuzione ha messo sull'host
e che il progetto non ha più viene rimosso dall'host, insieme a ogni
cartella che rimane vuota.

**Invia al salvataggio** distribuisce ogni volta che salvi un file del progetto, poco
dopo il salvataggio, senza eseguire nulla. Una distribuzione il cui invio fallisce non viene
ritentata a ogni salvataggio; la successiva distribuzione riuscita la riattiva.

## Cosa una distribuzione non fa mai

Una distribuzione è attenta con i file che non ha messo lì:

- **Rimuove solo i file di Editora.** Un file viene rimosso solo quando una distribuzione
  lo ha inviato, il progetto non lo ha più, e la copia sull'host è ancora quella
  inviata. Output di build, log, upload e qualsiasi altra cosa creata dall'host non vengono mai
  rimossi.
- **Chiede prima di sostituire un file cambiato sull'host.** Quando un file che una distribuzione
  ha inviato è stato poi cambiato sull'host, **Modificati sull’host** lo elenca e offre
  **Sovrascrivi** con il file del progetto, **Tieni quelli dell’host**, o Annulla.
  Un file che tieni viene ricordato come dell'host: le distribuzioni successive lo lasciano stare, e
  non lo rimuovono mai, mentre il file del progetto resta com'era. Modificalo nel
  progetto e la distribuzione successiva chiede di nuovo. Se l'host perde il file, viene inviato
  di nuovo.
- **Una prima distribuzione in una cartella che contiene già file chiede prima.** Quando la
  cartella contiene file che il progetto sostituirebbe, **Cartella non vuota** li elenca
  e **Sostituisci** procede. I file già uguali vengono mantenuti come
  sono, senza inviarli di nuovo.
- **Rifiuta una cartella troppo ampia.** La cartella deve essere assoluta, e
  non può essere `/`, una cartella di sistema come `/usr`, `/etc`, `/var` o `/tmp`, la
  cartella home dell'account, o una cartella sopra di essa. Scegli una cartella propria sotto di essa,
  come `~/apps/project`.

## Comandi

Sono tutti in **Esegui → Distribuzione**. Ciascuno agisce sulla distribuzione della
configurazione selezionata nella barra degli strumenti, o sull'unica distribuzione del progetto, e
altrimenti chiede quale.

| Azione | Comando |
| --- | --- |
| Distribuisci ora: aggiorna la copia senza eseguire nulla | `deploy.now` |
| Confronta con la versione distribuita: il file attivo accanto alla sua copia sull'host, nel [visualizzatore di differenze](/docs/diff-merge) | `deploy.compare` |
| Apri terminale nella distribuzione: una scheda [Terminale](/docs/terminal) sull'host, nella cartella della distribuzione | `deploy.terminal` |
| Modifica distribuzioni… | `deploy.edit` |

La finestra Distribuzioni ha un proprio pulsante **Distribuisci ora** per la distribuzione
selezionata lì.

## Condividerle

Le distribuzioni sono conservate con le configurazioni di esecuzione del progetto, su questo computer.
**Esporta le configurazioni nel progetto** (`run.exportConfigs`) le scrive in
`.editora/run-configurations.json` insieme alle configurazioni, e
**Importa** (`run.importConfigs`) le riporta, come descritto in
[Condividerle con il tuo team](/docs/run-debug#sharing-them-with-your-team). Una
distribuzione non contiene password né passphrase, solo l'host, l'utente, il metodo di
autenticazione, il percorso del file chiave e la cartella. Il percorso del file chiave è quello di questo computer, quindi
controlla [cosa contiene il file](/docs/run-debug#what-the-file-holds) prima di
farne il commit.

## Cosa serve all'host

- Un server **OpenSSH** o **dropbear**, su Linux o macOS, con una shell di login
  POSIX, come per i [comandi remoti](/docs/remote#hosts-it-works-with). Gli host
  Windows non sono supportati.
- **`sh`**, **`find`** e **`tar`**, più `gzip` per comprimere il flusso.
  Le versioni GNU, BSD e BusyBox funzionano tutte. Senza `tar`, i file vengono inviati uno
  per uno via SFTP.
- Il permesso di eseguire comandi. La prima distribuzione verso un host che non hai autorizzato
  chiede (**Eseguire comandi su** l'host?), una volta, come fa una cartella remota. **Esegui
  comandi sull’host remoto** in Impostazioni → Remoto deve essere attivo; mentre è
  disattivo, non si può distribuire nulla.
- Per Java, un JDK e Maven o Gradle (basta un wrapper Gradle nel
  progetto).
