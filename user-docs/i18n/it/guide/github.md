---
title: GitHub
description: "Rivedi, estrai e crea pull request, invia revisioni, segui i controlli CI e leggi i log delle CI fallite, tutto tramite la tua CLI gh."
source: 334ebb1c0733
---

Editora comunica con GitHub tramite la [CLI `gh`](https://cli.github.com) che hai
già installato e con cui hai già effettuato l'accesso. **Editora non gestisce mai un token.**
Invoca `gh`, nello stesso modo in cui l'[integrazione Git](/docs/git) invoca
`git`, quindi tutto ciò che `gh` può raggiungere lo raggiunge anche Editora, compreso GitHub
Enterprise, senza alcuna configurazione degli host propria.

È **attiva per impostazione predefinita** ma si attiva da sé solo quando serve, quindi resta invisibile finché
tutte queste condizioni non sono vere:

1. L'integrazione GitHub è attivata in **Impostazioni → Controllo versione → GitHub**,
   e il [supporto Git](/docs/git) è attivo.
2. `gh` è nel tuo `PATH` (oppure la sua posizione è impostata in **Comando / percorso di gh** in
   quella pagina delle Impostazioni, o con **GitHub: Imposta il comando gh…**, `github.setCommand`;
   un percorso con spazi funziona). Quando nel percorso che hai impostato non si avvia nulla, la
   riga **Rilevato** della pagina dice **Nessun gh in** quel percorso.
3. `gh` ha effettuato l'accesso (`gh auth status`).
4. Uno dei remoti del repository punta a un host GitHub.
5. Il repository ha una pull request aperta, una issue o un'esecuzione di workflow.

Se una di queste condizioni non è soddisfatta, la finestra strumenti e l'indicatore nella barra di stato non compaiono, e
ogni comando riferisce il motivo.

### Requisiti e host

- **`gh` 2.50 o successivo** è necessario per l'[indicatore dei controlli nella
  barra di stato](#ci-checks-in-the-status-bar) e per **GitHub: Mostra i controlli della pull
  request**. Con un `gh` più vecchio tutto il resto funziona; le Impostazioni, Doctor e il
  comando dei controlli dicono quale versione serve.
- **`gh` 2.81 o successivo** è necessario per il nome dell'account nella
  [riga informativa](#the-info-row) della finestra strumenti.
- **Qualsiasi remoto conta**, non solo `origin`, ed entrambe le forme di URL sono riconosciute,
  compresa la forma scp senza utente (`github.example.com:org/repo`).
- **Alias di host SSH e porta 443**: un remoto come `git@github-work:org/repo.git`,
  il cui host è un alias `Host` in `~/.ssh/config` (due account sullo stesso sito), viene
  riconosciuto dall'host che l'alias rappresenta, come lo riporta `ssh -G` (sulla
  macchina su cui si trova il repository, per una cartella remota). L'indirizzo
  SSH-over-443 di GitHub, `ssh.github.com`, conta come github.com. Dopo che modifichi
  `~/.ssh/config`, o un file che include con `Include`, i nuovi alias vengono
  rilevati da soli; **GitHub:
  Aggiorna** interroga di nuovo `ssh`.
- **GitHub Enterprise**: un host viene trattato come GitHub quando `gh` ha un account su
  di esso, quindi un host Enterprise per cui hai eseguito `gh auth login --hostname` funziona come
  github.com.
- **Cartelle remote**: un repository in una [cartella remota](/docs/remote) usa il
  `gh` dell'host stesso, con l'accesso effettuato lì (un comando **GitHub CLI** per host può essere impostato
  in Impostazioni → Remoto). I link si aprono comunque nel tuo browser locale.
- **Container e WSL**: un progetto i cui strumenti [girano in un container](/docs/remote#tools-in-a-container)
  o in una distribuzione WSL usa il `gh` trovato lì, con l'accesso effettuato lì.

### Quando il supporto Git è disattivato, o GitHub non è raggiungibile

GitHub si appoggia all'integrazione Git. Con il supporto Git disattivato, ogni comando GitHub
dice che le funzioni GitHub richiedono il supporto Git e nomina il comando che lo
attiva (**Vista: Attiva/disattiva supporto Git**, `view.toggleGit`).

Essere offline non disattiva l'integrazione. Se `gh` ha un account ma GitHub
non è raggiungibile per verificare l'accesso, i comandi e la finestra strumenti restano
disponibili, le Impostazioni mostrano che non è stato possibile verificare l'accesso, e un comando
che ancora non riesce a raggiungere GitHub mostra l'errore di rete di `gh` stesso. Un accesso che
GitHub rifiuta viene segnalato come tale, con il consiglio di eseguire `gh auth refresh`.
Con account su più host, un repository sull'host il cui accesso è stato
rifiutato lo dice, con il comando per quell'host (`gh auth refresh -h <host>`),
invece di lasciare semplicemente nascosta la finestra strumenti. Un fork con un remoto su quell'host
e uno su un host con accesso valido continua a funzionare, a meno che il remoto che `gh` userebbe
(prima `upstream`, poi `github`, poi `origin`) non sia quello rifiutato. Un'organizzazione che richiede
il single sign-on (SAML) per il token di `gh` viene segnalata una volta sola, con il consiglio di
autorizzare `gh`; Editora non continua a chiederlo finché non esegui **GitHub: Aggiorna**.

## Accesso

L'autenticazione avviene fuori dall'editor. Esegui:

```bash
gh auth login
```

Editora legge il risultato ma non memorizza, non chiede e non trasmette mai una
credenziale propria. Un `gh` mancante o senza accesso viene ricontrollato la volta successiva
in cui un comando GitHub ne ha bisogno, quindi installare `gh` o effettuare l'accesso ha effetto
senza riavviare. **GitHub: Aggiorna** (`github.refresh`) lo rileva di nuovo su
richiesta.

## Rivedere una pull request

**GitHub: Rivedi diff della pull request…** (`github.viewPrDiff`) elenca le pull
request aperte e apre quella che scegli in una scheda **File modificati**, modellata sulla
vista di revisione di GitHub stesso:

- Ogni file modificato è elencato con la sua lettera di stato e i conteggi `+` / `−`
  per file.
- La descrizione della pull request viene resa come **Markdown** in una scheda sopra l'elenco.
  Le descrizioni lunghe si comprimono dietro un interruttore *Mostra di più*.
- Fare clic su un file apre il **diff in sola lettura** di quel file (base rispetto a head).
- **Apri tutti i N file** apre tutti i file in una volta. Oltre una dozzina di file chiede prima conferma.

La scheda porta anche i link *Apri su GitHub*, *Invia revisione…* e *Aggiorna*
(`github.openReviewedPr`, `github.submitReview`, `github.refreshReviewedPr`),
e **Apri tutti** è **GitHub: Apri tutti i file in revisione**
(`github.openReviewedFiles`) nella palette. Una
pull request con un solo file apre la stessa scheda, così la sua descrizione e quei link
restano raggiungibili. Rieseguire il comando su una pull request che hai già aperta
riseleziona e aggiorna quella scheda invece di aprirne una seconda.

![Una scheda File modificati per una pull request: la descrizione resa come Markdown in una scheda, i link Apri su GitHub, Invia revisione… e Aggiorna, e i file modificati elencati con le loro lettere di stato e i conteggi più e meno](/screenshots/docs/github-pr-review.png "Rivedi diff della pull request: la descrizione, l'elenco dei file e un diff in sola lettura a un clic di distanza.")

In qualsiasi diff in sola lettura, `n` e `p` passano alla modifica successiva e precedente, così
puoi leggere un file da cima a fondo senza toccare il mouse. Ogni blocco è mostrato
ai suoi numeri di riga reali, e un a capo finale mancante viene segnalato.

### File visti e modifiche dall'ultima revisione

Ogni riga di file ha una casella **Visto**, e l'intestazione conta quanti file hai
visto. I segni sono quelli di GitHub stesso, gli stessi del sito web: ti
seguono su altri computer, e GitHub toglie il segno da un file che
cambia dopo che l'hai visto.

Quando la pull request ha nuovi commit dalla tua ultima revisione inviata,
**Modifiche dalla tua ultima revisione** apre una scheda di revisione con solo ciò che è cambiato
tra il commit che hai rivisto e la head. Se nel frattempo il ramo è stato ribasato o
unito, GitHub confronta i due commit così come sono, quindi possono comparire anche modifiche del
ramo di base; la barra di stato lo dice. Se un push forzato ha rimosso il
commit che hai rivisto, GitHub non può confrontarlo ed Editora lo dice.

### Pull request grandi

GitHub si rifiuta di produrre un unico diff per una pull request con più di 300
file o 20.000 righe. Editora allora costruisce la revisione a partire dall'elenco dei file di GitHub,
e un avviso nella scheda di revisione lo dice. I file le cui modifiche sono troppo
grandi per quell'elenco vengono contati nell'avviso e possono essere aperti su GitHub. Se
l'elenco stesso è troncato, la scheda dice quanti file mostra.

I selettori dietro **Rivedi diff della pull request…** e **Effettua checkout della pull request…**
elencano le prime 200 pull request aperte e lo dicono quando ce ne sono di più; la finestra
strumenti può caricare le altre.

### Inviare una revisione

**GitHub: Invia revisione della pull request…** (`github.submitReview`), o il link *Invia
revisione…* nella scheda di revisione, apre un piccolo modulo: scegli **Approva**, **Richiedi
modifiche** o **Commenta**, e aggiungi un testo. Il modulo parte da **Commenta**, quindi
inviarlo senza aver scritto nulla non fa niente; un'approvazione va scelta, e
solo allora il testo può essere vuoto. Il modulo resta aperto mentre `gh` lavora e conserva
ciò che hai scritto se l'invio fallisce.

Una revisione inviata dalla scheda di revisione si applica al commit che la scheda mostrava: se
sono stati inviati nuovi commit mentre leggevi, la tua approvazione vale per il commit che hai
rivisto, non per quelli. Aggiorna la scheda per rivedere il commit più recente. Se
l'aggiornamento non riesce a rileggere i dettagli della pull request, la scheda mantiene i file che
mostrava e lo dice, invece di mostrare nuove modifiche sotto il vecchio commit; aggiorna
di nuovo prima di inviare. Se vengono inviati commit mentre la scheda si sta caricando, i
file possono appartenere a un commit diverso da quello dei dettagli: la scheda lo dice, e finché
non la aggiorni una revisione inviata da lì non è legata a un commit. Nemmeno una revisione di una pull
request su un indirizzo GitHub Enterprise con un numero di porta è legata a un
commit.

### Commenti sulle righe e thread

Il diff di un file aperto dalla scheda di revisione mostra i thread di revisione della pull request
presi da GitHub: un segno nel margine del lato e della riga su cui si trova ciascuno.
Fai clic per leggere il thread, rispondere, **Risolvi** o **Riapri**, o aprirlo su
GitHub. La riga di riepilogo della scheda di revisione conta i thread aperti e risolti.

Per commentare delle righe, metti il cursore su di esse (o seleziona un intervallo) su uno dei due lati
ed esegui **Aggiungi commento di revisione** (`review.addComment`), o fai clic su **Commenta qui**
nella scheda di una riga. Il commento è una **bozza**: resta nella scheda di revisione, non viene
inviato. Un blocco `suggestion` al suo interno diventa una modifica suggerita di GitHub. Le bozze sono
segnate come i thread, e la loro scheda ti permette di modificarle o eliminarle. **Invia
revisione…** le invia tutte con la revisione, come suoi commenti sulle righe, per il commit
che la scheda mostrava. Chiudere la scheda di revisione con delle bozze chiede prima: **Conserva bozze**
la mantiene aperta.

Le bozze vengono anche salvate, quindi un crash non le perde: la volta successiva che apri la
pull request tornano. Se nel frattempo ha un commit head più recente, le loro righe
potrebbero essersi spostate, quindi vengono mostrate nella scheda di revisione per leggerle o eliminarle, e non vengono
mai inviate. Finché ci sono bozze in attesa, **Aggiorna** non sposta la scheda su un commit head
più recente; inviale o eliminale prima. Un commento su un intervallo resta all'interno di un solo blocco
del diff.

Un thread le cui righe non sono più nel diff (GitHub lo chiama obsoleto) non ha
una riga da segnare. La scheda di revisione elenca queste conversazioni sotto il suo riepilogo, dove
puoi leggerle, rispondere e risolverle.

Le risposte e le risoluzioni vanno a GitHub quando fai clic; le bozze partono solo con la
revisione che invii. Una risposta che fallisce resta nella sua scheda, e la barra di stato dice
cosa ha riferito `gh`. Se una risposta o una revisione impiega così tanto da essere interrotta,
potrebbe comunque aver raggiunto GitHub: i thread vengono riletti, quindi controlla prima di
inviarla di nuovo.

## Lavorare con le pull request

- **GitHub: Effettua checkout della pull request…** (`github.checkoutPr`) sceglie una pull
  request aperta ed esegue il checkout del suo ramo. I file aperti non modificati si ricaricano dal
  disco, e le superfici Git si aggiornano, come quando cambi ramo.
  Da un HEAD scollegato, Editora chiede prima se lasciare i commit fatti
  lì che nessun ramo o tag conserva, come fa ogni altro checkout.
- **GitHub: Crea pull request…** (`github.createPr`) ne crea una dal
  ramo corrente. Vedi [Creare una pull request](#creating-a-pull-request).
- **GitHub: Apri file su GitHub** (`github.openOnGitHub`) apre il file attivo
  nel tuo browser alla riga del cursore, sul ramo corrente. Passa per
  `gh browse`, quindi resta corretto su GitHub Enterprise e sui repository il cui
  ramo predefinito è stato rinominato.

### Creare una pull request

**GitHub: Crea pull request…** (anche il pulsante *Crea pull request…* nella
barra degli strumenti della finestra strumenti) prima controlla il ramo, poi apre un modulo già
compilato.

Prima che il modulo si apra:

- Il **ramo predefinito** del repository viene rifiutato, con un messaggio che ti chiede di
  passare al ramo che vuoi far rivedere. Lo stesso vale per un HEAD scollegato.
- Se il ramo **ha già una pull request aperta**, Editora mostra il suo numero
  e il titolo e propone **Apri la pull request** invece di un modulo che `gh` rifiuterebbe.

Il modulo parte da ciò che il ramo contiene:

- **Titolo e descrizione** vengono dai commit del ramo. Un solo commit fornisce il suo
  oggetto e il corpo. Più commit forniscono un titolo ricavato dal nome del ramo e un
  elenco puntato degli oggetti dei commit, dal più vecchio.
- Se il repository ha un **modello di pull request**, la descrizione è invece il
  modello.
- **Dal ramo** mostra il ramo da cui viene la pull request.
- **Branch di base** è un selettore che elenca i rami del remoto, con il
  ramo predefinito del repository selezionato. Puoi anche digitare il nome di un ramo; lasciarlo
  vuoto usa il ramo predefinito.
- **Revisori**, **Assegnatari** ed **Etichette** accettano valori separati da virgole, e
  **Crea come bozza** apre la pull request come bozza.
- Quando il ramo non ha un upstream, o è più avanti di esso, viene proposta una casella **Esegui prima il push del
  branch … su origin**, già spuntata, così la pull request
  include i tuoi commit più recenti.

Il modulo resta aperto mentre `gh` lavora. Se la creazione fallisce, conserva ciò che hai scritto.

## La finestra strumenti

La finestra strumenti **GitHub** (`M-g p`, o `tool.github`) ha quattro sezioni:

- **Pull request** e **Issue**, dove un doppio clic o `Enter` rivede il diff della
  pull request o apre la issue nel tuo browser. Il menu del clic destro di ogni riga
  offre checkout, revisione del diff, apertura su GitHub e copia dell'URL.
- **Esecuzioni**, che elenca le esecuzioni recenti dei workflow di GitHub Actions con un simbolo di stato. Il
  menu della riga offre visualizzazione del log degli errori, riesecuzione, riesecuzione dei job falliti, annullamento, apertura e
  copia dell'URL, ciascuno attivo solo dove ha senso per lo stato di quell'esecuzione. Un'esecuzione
  in attesa di approvazione su GitHub (⏸, per esempio la pull request di un contributore alla prima
  volta) non è un fallimento: non ha log e non c'è nulla da rieseguire qui; aprila
  su GitHub per approvarla.
- **Notifiche**, le tue notifiche GitHub per questo repository; vedi
  [Notifiche](#notifications).

**GitHub: Mostra pull request** (`github.showPrs`), **GitHub: Mostra issue**
(`github.showIssues`), **GitHub: Mostra esecuzioni dei workflow** (`github.showRuns`) e
**GitHub: Mostra notifiche** (`github.showNotifications`) aprono la finestra su una
sezione precisa. I menu delle righe si aprono anche con il tasto Menu,
e i pulsanti delle sezioni si raggiungono con Tab. Un indicatore di attività nella barra degli strumenti compare
mentre `gh` sta lavorando.

![La finestra strumenti GitHub sulla sezione Esecuzioni: i pulsanti Pull request, Issue ed Esecuzioni, una riga informativa con l'URL del repository, il ramo master e l'account adriandeleon, un campo filtro, e le esecuzioni recenti dei workflow, ciascuna con un simbolo di stato, il nome del workflow e l'oggetto del commit](/screenshots/docs/github-tool-window.png "La finestra strumenti GitHub: pull request, issue ed esecuzioni dei workflow, direttamente da gh.")

La finestra è **legata al repository, non al file**, quindi resta ferma mentre cambi
scheda, anche quando passi alla scheda di benvenuto.

### La riga informativa

Una riga sotto la barra degli strumenti mostra cosa sta guardando la finestra:

- L'**URL del repository**, come `gh` lo ha risolto per questa cartella. Fai clic per aprire
  il repository su GitHub; clic destro per copiare l'URL. **GitHub: Apri il
  repository su GitHub** (`github.openRepository`) e **GitHub: Copia l'URL
  del repository** (`github.copyRepositoryUrl`) fanno lo stesso dalla palette.
  Gli elenchi e ogni azione sulle esecuzioni si riferiscono a questo repository.
- Il **ramo** su cui è fatto il checkout.
- L'**account GitHub** con cui `gh` ha effettuato l'accesso su quell'host (richiede `gh` 2.81 o
  successivo).

### Stato, "Miei" e caricare altri elementi

Gli elenchi delle pull request e delle issue vengono scaricati per uno stato alla volta. Il
selettore dello stato nella barra degli strumenti offre **Aperti** (il valore predefinito), **Chiusi**, **Uniti**
(solo pull request) e **Tutti**. **Miei** (`github.toggleMine`) restringe
l'elenco a quelli che hai aperto tu; si applica insieme a pull request e issue.
Le esecuzioni non hanno nessuno dei due controlli, e le notifiche hanno solo il selettore dello stato, con
**Non lette** (il valore predefinito) e **Tutti**. **GitHub: Aggiorna elenco** (`github.refreshList`)
riscarica l'elenco mostrato.

Un elenco mostra le prime 50 pull request, issue o notifiche, o le prime 30 esecuzioni. Quando
ce ne sono di più, l'ultima riga dice *Mostrati i primi N — carica altri*; attivarla
scarica il gruppo successivo.

### Filtri e tasti

Tutte le sezioni condividono **un'unica casella di filtro**. Cerca in tutto ciò che una riga
mostra o riporta nei suggerimenti (numero, titolo, autore, ramo, stato, etichette, e il tipo e il motivo
di una notifica), e un `#` iniziale
è facoltativo, quindi `42` e `#42` trovano entrambi la PR 42. Il filtro si svuota quando cambi
sezione (una ricerca scritta per le pull request non significa nulla per le esecuzioni) e sopravvive
a un aggiornamento.

Il filtro cerca nelle righe già caricate. Quando non ne trova nessuna e
GitHub ne ha altre, una riga propone di **cercare su GitHub** il testo (pull request
e issue), elencando ciò che GitHub trova, descrizioni comprese. Sulle pull
request, un numero come `#1234` propone invece di aprire quella pull request.
Cambiare il filtro torna all'elenco semplice.

La finestra si apre con il focus nel filtro e la prima riga selezionata. `C-n` /
`C-p` spostano la selezione **senza lasciare la casella**, Down entra nell'elenco (dove
anche `n` / `p` da soli spostano la selezione, poiché l'elenco non contiene campi di testo), e Enter apre.

### Agire sulla riga selezionata dalla palette

Questi comandi agiscono sulla riga selezionata nella finestra strumenti, quindi possono essere eseguiti
dalla palette o assegnati a dei tasti:

- **GitHub: Apri su GitHub la riga selezionata** (`github.openSelected`) apre nel browser la
  pull request, la issue o l'esecuzione selezionata.
- **GitHub: Rivedi la pull request selezionata** (`github.reviewSelectedPr`) e
  **GitHub: Effettua il checkout della pull request selezionata** (`github.checkoutSelectedPr`)
  rivedono la pull request selezionata o ne eseguono il checkout.
- **GitHub: Mostra il log degli errori dell'esecuzione selezionata** (`github.viewSelectedRunLog`)
  mostra il log dei job falliti dell'esecuzione selezionata.
- **GitHub: Mostra i job dell’esecuzione selezionata** (`github.showRunJobs`) e **GitHub:
  Scarica gli artefatti dell’esecuzione selezionata** (`github.downloadRunArtifacts`) entrano
  nel dettaglio dell'esecuzione selezionata; vedi [Job e artefatti di un'esecuzione](#a-runs-jobs-and-artifacts).

- **GitHub: Riesegui l'esecuzione selezionata** (`github.rerunRun`) riesegue
  l'esecuzione selezionata. Un'esecuzione ancora in corso deve terminare o essere annullata prima.
- **GitHub: Riesegui i job falliti dell'esecuzione selezionata** (`github.rerunFailedJobs`)
  riesegue solo i job falliti di un'esecuzione fallita.
- **GitHub: Annulla l'esecuzione selezionata** (`github.cancelRun`) annulla un'esecuzione in coda
  o in corso, dopo aver chiesto: un'esecuzione annullata non può essere ripresa, solo rieseguita
  dall'inizio.
- **GitHub: Copia l'URL della riga selezionata** (`github.copyUrl`) copia l'URL GitHub
  della pull request, della issue, dell'esecuzione o della notifica selezionata.
- **GitHub: Segna come letta la notifica selezionata** (`github.markNotificationRead`)
  segna come letta su GitHub la notifica selezionata.

Senza nessuna riga selezionata, ciascuno lo dice e ti chiede di selezionare prima una riga.

## Notifiche

La sezione **Notifiche** elenca le tue notifiche GitHub solo per questo
repository (quelle degli altri repository restano su GitHub), dalla più recente. Ogni riga
mostra un punto quando non è letta, l'argomento della notifica (pull request,
issue, esecuzione di workflow o suite di check, release, discussione, commit), il suo titolo, il motivo per cui
l'hai ricevuta (revisione richiesta, menzione, assegnata, autore, commento, attività CI,
cambio di stato, iscritto, menzione del team, …) e quanto tempo fa è cambiata. Il
selettore dello stato alterna tra **Non lette** e **Tutti**.

Un doppio clic o `Enter` apre la notifica: una pull request apre la sua scheda di revisione,
come fa la sua riga in Pull request, e tutto il resto si apre su GitHub nel tuo
browser (un'esecuzione di workflow o una suite di check apre la pagina Actions del repository).
Aprire una notifica la segna come letta su GitHub. Il menu della riga offre **Segna come
letta**, apertura su GitHub e copia dell'URL.

- **GitHub: Segna come letta la notifica selezionata** (`github.markNotificationRead`)
  segna come letta la riga selezionata senza aprirla.
- **GitHub: Segna tutte le notifiche come lette** (`github.markAllNotificationsRead`)
  segna come lette tutte le notifiche di questo repository, poi le elenca di nuovo.

Le notifiche richiedono un token `gh` con l'ambito `notifications` (o `repo`). Quando
il token non lo ha, la sezione lo dice; esegui `gh auth refresh -s notifications`
e aggiorna l'elenco. Editora non interroga periodicamente le notifiche e non mostra un badge per
esse: l'elenco viene scaricato quando apri la sezione o la aggiorni.

La finestra di GitLab ha al suo posto una sezione **Lista delle attività**; vedi
[GitLab](/docs/gitlab#the-to-do-list).

## Leggere un'esecuzione CI fallita

Un doppio clic su un'esecuzione fallita, o
l'esecuzione di **GitHub: Mostra log degli errori CI…** (`github.viewRunLog`), porta il log degli errori
di quell'esecuzione in una scheda **CI** della console condivisa
[Output](/docs/build-tools), con errori e avvisi colorati.

**I frame dello stack sono cliccabili.** Un log CI stampa i percorsi come
esistevano sul runner, per esempio
`/home/runner/work/your-repo/your-repo/src/main/java/…`, che non esiste sulla
tua macchina. Editora li riconduce al tuo checkout locale confrontando
suffissi relativi al repository via via più corti, così fare clic su un frame in una
build rossa apre il file a quella riga.

I log vengono scaricati una sola volta, perché il log di un'esecuzione terminata non cresce. Un log
molto grande viene ridotto alle sue ultime 3.000 righe, che è dove si trova l'errore, con una
nota che indica che l'output precedente è stato omesso. Il pulsante **Arresta** della console ferma `gh`
mentre un log si sta ancora scaricando, e lo stesso fa chiedere un altro log.

## Job e artefatti di un'esecuzione

Il menu della riga di un'esecuzione ha anche **Mostra job…** e **Scarica artefatti…**, per qualsiasi
esecuzione, qualunque sia il suo stato.

**Mostra job…** (`github.showRunJobs`) elenca i job dell'esecuzione con il loro stato e
quanto è durato ciascuno (oppure *in corso*, *non avviato*). Scegline uno per vedere il suo **log
completo** nella scheda CI, con gli stessi frame dello stack cliccabili e la stessa coda di 3.000
righe di un log degli errori. È il modo per entrare in un job riuscito. GitHub fornisce il log di un
job solo quando l'intera esecuzione è completata (`gh run view --log` rifiuta
prima), quindi per un job ancora in corso, o un job di un'esecuzione ancora in corso, la
barra di stato lo dice invece; su GitLab il log di un job in corso viene mostrato così com'è
fino a quel momento.

**Scarica artefatti…** (`github.downloadRunArtifacts`) elenca ciò che l'esecuzione
ha caricato, con la dimensione di ogni artefatto. Scegline uno e una cartella: Editora
lo scarica e lo estrae lì (`gh run download`) in una cartella con il nome
dell'artefatto, e la barra di stato dice dove. Un artefatto oltre i suoi giorni di
conservazione è elencato come *scaduto* e non viene scaricato, perché GitHub non ha più i suoi
file. In un progetto remoto (SSH, WSL o un container) Scarica artefatti non è ancora
disponibile: `gh` gira sull'host remoto e salverebbe lì i file.

Anche le pipeline di GitLab hanno entrambe le funzioni; vedi [GitLab](/docs/gitlab#a-pipelines-jobs-and-artifacts).

## Controlli CI nella barra di stato

Quando il ramo corrente ha una pull request, la barra di stato mostra un indicatore compatto
dei controlli (una spunta, una croce o un cerchio, più il numero dei fallimenti) che nomina la
pull request per numero. Compare da solo: Editora scarica i controlli una volta
per repository e ramo, senza attendere un comando. Il suo suggerimento riporta i conteggi dei controlli
superati, falliti, in attesa e saltati.

Mentre un controllo è ancora in attesa, l'indicatore si aggiorna da solo. Editora chiede
di nuovo dopo 15 secondi, poi dopo 30 secondi, 1 minuto e 2 minuti, poi ogni 5
minuti, e si ferma dopo circa due ore. Un'interrogazione che arriva a scadenza mentre la finestra
non ha il focus attende finché non lo riottiene. Quando non c'è più nulla in attesa, non c'è
**nessuna interrogazione in background**; **GitHub: Aggiorna** scarica di nuovo i controlli.

L'indicatore richiede `gh` 2.50 o successivo.

### L'elenco dei controlli

Fai clic sull'indicatore, o esegui **GitHub: Mostra i controlli della pull request**
(`github.showChecks`), per aprire un elenco dei controlli della pull request. I controlli falliti
vengono per primi, poi quelli in attesa. Ogni riga mostra lo stato del controllo, il suo nome e
il suo workflow, con:

- **Apri**, che apre quel controllo su GitHub.
- **Mostra log dell'errore**, su un job di GitHub Actions fallito, che carica il log nella
  scheda **CI** come descritto in [Leggere un'esecuzione CI
  fallita](#reading-a-failed-ci-run). Un controllo riportato da un servizio esterno non ha un
  log che `gh` possa scaricare, quindi offre solo il link.

L'elenco ha il suo pulsante **Aggiorna** ed è utilizzabile da tastiera (Tab,
Enter, Escape).

Quando `gh` non riesce a consultare i controlli (offline, un limite di richieste, un accesso rifiutato),
ciò non viene interpretato come se il ramo non avesse una pull request: l'indicatore mantiene ciò che
mostrava, l'elenco dice perché la consultazione è fallita, ed Editora riprova dopo
qualche minuto (al massimo tre volte, poi con **GitHub: Aggiorna**). Un nuovo tentativo che
arriva a scadenza mentre la finestra non ha il focus attende finché non lo riottiene.

### Cosa chiede Editora a GitHub di sua iniziativa

Oltre ai controlli, Editora chiama `gh` senza che tu lo chieda in un solo caso. Per decidere se
mostrare la finestra strumenti, verifica che `gh` abbia effettuato l'accesso e, una volta per
repository, chiede a GitHub se c'è una pull request aperta, una issue aperta o
un'esecuzione di workflow. Queste chiamate in background non fanno girare l'indicatore di attività della finestra strumenti e
non vengono scritte nella trascrizione **GitHub** della console Output.

## Il menu Git

**Git ▸ GitHub** è un sottomenu che contiene i comandi GitHub: la finestra strumenti e
le sue sezioni, creazione, revisione, checkout e invio della revisione, l'elenco dei controlli
e il log degli errori CI, le azioni sulle esecuzioni, **Apri file su GitHub**, **Copia l'URL della
riga selezionata** e **Aggiorna**.

## Comandi

| Comando | Id |
| --- | --- |
| GitHub: Rivedi diff della pull request… | `github.viewPrDiff` |
| GitHub: Invia revisione della pull request… | `github.submitReview` |
| GitHub: Effettua checkout della pull request… | `github.checkoutPr` |
| GitHub: Crea pull request… | `github.createPr` |
| GitHub: Apri file su GitHub | `github.openOnGitHub` |
| GitHub: Mostra pull request | `github.showPrs` |
| GitHub: Mostra issue | `github.showIssues` |
| GitHub: Mostra esecuzioni dei workflow | `github.showRuns` |
| GitHub: Mostra notifiche | `github.showNotifications` |
| GitHub: Segna come letta la notifica selezionata | `github.markNotificationRead` |
| GitHub: Segna tutte le notifiche come lette | `github.markAllNotificationsRead` |
| GitHub: Mostra i controlli della pull request | `github.showChecks` |
| GitHub: Mostra log degli errori CI… | `github.viewRunLog` |
| GitHub: Riesegui l'esecuzione selezionata | `github.rerunRun` |
| GitHub: Riesegui i job falliti dell'esecuzione selezionata | `github.rerunFailedJobs` |
| GitHub: Annulla l'esecuzione selezionata | `github.cancelRun` |
| GitHub: Mostra i job dell’esecuzione selezionata | `github.showRunJobs` |
| GitHub: Scarica gli artefatti dell’esecuzione selezionata | `github.downloadRunArtifacts` |
| GitHub: Copia l'URL della riga selezionata | `github.copyUrl` |
| GitHub: Aggiorna | `github.refresh` |
| Finestra strumenti: GitHub | `tool.github` (`M-g p`) |
| GitHub: Attiva/disattiva | `view.toggleGithub` |

## Limitazioni

L'integrazione può fare solo ciò che può fare `gh`, comprese le sue chiamate `gh api`. I commenti su file che non sono nel
diff della pull request non sono supportati. I diff delle pull request vengono scaricati interi invece che per file
(vedi [Pull request grandi](#large-pull-requests) per l'eccezione), e un file
senza modifiche al testo, come una rinomina, un cambio di modalità o un file binario, non ha
un diff da mostrare.

L'integrazione è anche disattivata nella [modalità UI semplice](/docs/workspace), insieme alle
altre funzioni più pesanti.
