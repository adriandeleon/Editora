---
title: Git
description: "L'integrazione Git integrata: rami, barre delle modifiche, commit, conflitti, pull e push, log, blame, stash, tag e patch."
source: 5ba83cc7ed4c
---

Il supporto Git di Editora invoca il `git` installato sul sistema, senza alcuna
libreria inclusa. È **attivo per impostazione predefinita**; disattivalo in **Impostazioni → Controllo versione →
Git** o con `view.toggleGit`. Se `git` non è installato, l'integrazione resta
inattiva.

## Integrazione Git

- La **barra di stato** mostra il ramo corrente con i conteggi dei commit in avanti e indietro. Fai clic
  per aprire un menu a discesa con cui cambiare o creare rami, fare pull, fetch e push. Fuori da un
  repository indica "Senza Git" e propone di clonarne uno o di inizializzarne uno nuovo. Mentre è in corso un merge,
  un rebase, un cherry-pick o un revert, lo nomina (`main · MERGING`).
  Un repository in cui Git si rifiuta di lavorare (per esempio per "dubious ownership") viene
  segnalato con il motivo dato da Git nella barra di stato e nella finestra Commit.
- Le **barre delle modifiche nel margine** segnano le righe aggiunte e modificate rispetto a HEAD; le righe
  eliminate appaiono come una bandierina d'angolo in cima alla riga che le segue. Passa il mouse su una
  barra per vedere il diff di quel blocco, o fai clic per una scheda con le azioni (vedi
  [Modifiche nell'editor](#changes-in-the-editor)). Le schede dell'editor sono colorate in base
  allo stato Git del loro file, e la minimappa segna le righe modificate.
- L'**albero del progetto segna i file in base allo stato Git**, come in IntelliJ: un prefisso di una
  lettera (M / A / D / R / U) e un colore, aggiunto (verde), modificato (blu), eliminato
  (grigio), rinominato (viola), non tracciato (oliva), con le cartelle modificate colorate. Le
  righe della finestra Commit usano le stesse lettere e gli stessi colori, così le due si leggono
  allo stesso modo. Si aggiorna mentre modifichi, metti in stage, fai commit o cambi ramo.
- La finestra strumenti **Commit** (`M-4` in Emacs, Alt+0 o Ctrl+K in IntelliJ
  IDEA) raggruppa i file in stage, modificati e non tracciati,
  con le azioni per mettere in stage, togliere dallo stage, scartare, e una casella di commit (Ctrl/Cmd+Enter per il commit).
  Vedi [La finestra Commit](#the-commit-window).
- Una finestra strumenti **Cronologia Git** (`C-x v S-l`), la cronologia Git del file attivo
  (**Mostra cronologia Git del file**, `git.fileHistory`, `C-x v l`), le **annotazioni blame** in
  una colonna del margine (si attivano con `git.toggleBlame`) e gli **stash**
  (`git.stashes`).

Nella cronologia Git di un file, fai doppio clic su un commit o premi Enter per aprire ciò che quel
commit ha cambiato nel file. **Confronta con la copia di lavoro** nel menu della riga
apre invece il confronto modificabile: il visualizzatore diff completo, con i controlli per riga,
blocco e file intero, Risultato, Annulla e Salva. Vedi
[Cronologia Git di un file](#git-history-of-one-file). Le revisioni che Editora registra
da sé a ogni salvataggio sono una funzione separata, la
[Cronologia locale](/docs/local-history).

| Azione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Commit (apre la finestra Commit) | `git.commit` | `C-x v v` | VS Code: Ctrl+Shift+G |
| Cambia ramo (menu a discesa) | `git.switchBranch` | `C-x v b s` | IntelliJ: Ctrl+Shift+\` |
| Nuovo ramo | `git.newBranch` | `C-x v b c` | — |
| Pull | `git.pull` | `C-x v S-=` | IntelliJ: Ctrl+T |
| Push | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Fetch | `git.fetch` | (palette) | — |
| Modifica successiva / precedente nel file | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Cronologia Git | `tool.gitLog` | `C-x v S-l` | IntelliJ: Alt+9 |
| Mostra cronologia Git del file (i commit del file attivo) | `git.fileHistory` | `C-x v l` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+H |
| Attiva/disattiva le annotazioni blame | `git.toggleBlame` | `C-x v g` | — |
| Clona un repository | `git.clone` | (palette) | — |
| Crea un repository in una cartella | `git.init` | (palette) | — |
| Aggiorna | `git.refresh` | (palette) | — |

La colonna **Tasto Emacs** è la mappatura Emacs predefinita; **Altre mappature** riporta
le combinazioni assegnate dalle mappature CUA, Sublime Text, VS Code e IntelliJ IDEA (— dove
nessuna lo fa). Su macOS queste usano per lo più ⌘ al posto di Ctrl; il
[riferimento delle scorciatoie](/keybindings) elenca ogni mappatura.

Il menu **Git** tiene le azioni quotidiane al primo livello (Commit, Conferma e
invia, Push, Pull, Fetch, Cambia ramo, Cronologia Git e Continua / Salta / Annulla)
e raggruppa il resto in sottomenu: Modifiche, Rami, Remoti e alberi di lavoro, Tag,
Stash, Patch, Cronologia e blame, Cronologia locale, Confronta e GitHub.

La clonazione chiede un URL e una destinazione, poi apre un file del clone (il suo
README, se c'è) così Git si attiva senza creare un progetto. Il modulo di clonazione
accetta anche un ramo (vuoto significa quello predefinito del remoto), una profondità shallow (vuoto significa tutta
la cronologia) e un'opzione per clonare i sottomoduli. La destinazione può iniziare con
`~` o essere relativa; le cartelle superiori mancanti vengono create, e una cartella vuota
esistente è accettata.

**Git: inizializza repository…** (`git.init`) crea un repository in una cartella che
scegli. Una cartella che si trova già dentro un repository Git viene rifiutata, e la
barra di stato nomina il repository a cui appartiene, così non si crea mai per errore
un repository dentro un altro.

Il cambio di ramo, il pull e il push ricaricano i buffer aperti non modificati i cui file sono cambiati
su disco. Il cambio di ramo, lo scarto delle modifiche e lo stash non sostituiscono mai in silenzio una copia aperta
con modifiche non salvate; i buffer eliminati e modificati restano disponibili per il recupero. Ripristinare o
scartare le modifiche di un file conserva prima il suo testo attuale nella
[Cronologia locale](/docs/local-history), e viene rifiutato se quella
copia non può essere fatta. I percorsi Git sono
passati alla lettera, compresi i nomi che sembrano opzioni o contengono caratteri
insoliti, e le voci in conflitto restano visibili finché un merge non è risolto.
Le modifiche alla cronologia e gli aggiornamenti riconvalidano anche il file attivo e lo stato
della copia di lavoro prima di applicare il loro risultato.

Editora usa il `git` del tuo `PATH`; **Git: imposta il comando git**
(`git.setCommand`) o il campo **Comando git** nella pagina Impostazioni → Controllo versione →
Git lo indirizza altrove, e un valore vuoto torna a quello del `PATH`. La
riga **Rilevato** di quella pagina mostra la versione trovata o, quando nel percorso
che hai impostato non si avvia nulla, **Nessun git in** quel percorso. **Attiva Git** resta utilizzabile in
ogni caso. Mentre Git è disattivato, le righe di blame, **Modalità di pull** e **Fetch
automatico** della pagina sono in grigio; il percorso del comando resta modificabile.

### Credenziali

Editora non chiede mai da sé una password, una passphrase di una chiave o la conferma di una
chiave host, e i comandi Git non avviano mai un editor esterno né restano in attesa di un
terminale: un comando che richiederebbe una risposta digitata lì fallisce invece con il motivo
dato da Git. Configura prima l'autenticazione fuori da Editora: un credential helper per i remoti
HTTPS, un agente SSH che contenga la tua chiave e una connessione da un terminale così che la
chiave dell'host sia nota. Un programma askpass grafico (`SSH_ASKPASS`) chiede comunque nella sua
finestra quando cloni, fai fetch, pull o push. Quando un remoto rifiuta l'accesso,
l'errore dice cosa configurare.

I commit e i tag firmati (`commit.gpgSign`, `tag.gpgSign`) richiedono un pinentry
grafico, come pinentry-gnome3, pinentry-qt o pinentry-mac. Un pinentry solo da terminale
(pinentry-curses o pinentry-tty) può chiedere nel terminale da cui gpg-agent è
stato avviato, dove nessuno sta guardando, e il commit allora resta in attesa fino allo
scadere del tempo.

## La finestra Commit

La finestra Commit (`tool.commit`; `M-4` in Emacs, Alt+0 o Ctrl+K in IntelliJ
IDEA, ⌘K su macOS) elenca i file **In stage**, **Modifiche** e
**Non tracciati**, ogni riga con il numero di righe aggiunte e rimosse. La sua intestazione
mostra quanti commit attendono di essere inviati con push o ricevuti con pull, o che il ramo
non è ancora stato pubblicato. Quando non c'è niente da confermare ma il ramo ha
commit che mancano al suo upstream, l'elenco lo dice sotto *Niente da confermare — albero di lavoro
pulito* (*2 commit da inviare a origin/main*) con un pulsante **Push**; un
ramo senza upstream mantiene solo il `↑ publish` dell'intestazione.

![La finestra strumenti Commit accanto all'editor: Shelf.java sotto Modifiche con i conteggi +3 −2, due voci non tracciate, le caselle Amend e Sign-off e un messaggio di commit in fase di scrittura; il margine dell'editor segna le righe modificate](/screenshots/docs/git-commit.png "La finestra Commit elenca le modifiche e i file non tracciati con il numero di righe; il margine dell'editor mostra le stesse modifiche.")

- **Spazio** mette in stage o toglie dallo stage le righe selezionate; sull'intestazione di un gruppo agisce
  sull'intero gruppo. I menu dei gruppi offrono **Metti in stage tutto il gruppo**, **Togli tutto dallo stage**
  (`git.unstageAll`) e **Ignora tutte le modifiche…** (`git.discardAll`), che
  riporta i file tracciati all'ultimo commit ed elimina i file non tracciati dopo una
  conferma. Entrambi conservano prima una copia di ogni file nella [Cronologia locale](/docs/local-history),
  e non viene scartato nulla se una copia non può essere fatta.
- **Amend** (`git.commitAmend`) fa sì che il commit successivo sostituisca l'ultimo.
  Non serve mettere nulla in stage per cambiare solo il suo messaggio. Se il commit è
  già sul remoto, la finestra avvisa che modificarlo richiederà un push
  forzato.
- **Conferma e invia** (`git.commitAndPush`) esegue il commit e poi il push del ramo.
  Un commit fallito non fa il push.
- **Sign-off** (`git.toggleSignOff`) aggiunge una riga `Signed-off-by`
  (`git commit -s`). La scelta viene ricordata per il repository finché Editora
  non si chiude.
- **Esegui il commit ora** (`git.commitNow`) esegue il commit delle modifiche in stage con il
  messaggio della casella, come fa il pulsante Conferma, ovunque si trovi la tastiera.
- Una **guida della lunghezza** sotto il messaggio mostra la lunghezza dell'oggetto e conta le righe
  lunghe del corpo, secondo la convenzione 50/72. È solo un consiglio e non blocca mai
  un commit.
- **Messaggi di commit recenti…** (`git.commitMessageHistory`) rimette nella casella un messaggio
  di cui hai fatto il commit in precedenza in questa sessione. Quando il repository ha un
  `commit.template`, la casella parte da quello e le sue righe di commento restano fuori
  dal commit.
- **Annulla l'ultimo commit…** (`git.undoLastCommit`) toglie l'ultimo commit dal
  ramo, mantiene in stage le sue modifiche e rimette il suo messaggio nella casella di commit
  (`git reset --soft HEAD~1`). Chiede prima, e avvisa quando il commit è
  già sul remoto. Un commit di merge o il primo commit di un ramo non vengono
  annullati in questo modo.

Ctrl/Cmd+Enter non fa nulla quando non c'è niente in stage o mentre un commit è
in corso. L'elenco mantiene la selezione, i gruppi compressi e la posizione di scorrimento mentre
lo stato si aggiorna.

## Operazioni in corso e conflitti

Un merge, un rebase, un cherry-pick o un revert che si ferma a metà viene mostrato nella
barra di stato e come banner in cima alla finestra Commit, con **Continua**,
**Salta** e **Annulla**.

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Continua una volta risolti i conflitti | `git.continueOperation` | (palette) |
| Salta il commit su cui si è fermato un rebase, un cherry-pick o un revert | `git.skipOperation` | (palette) |
| Annulla e torna allo stato precedente | `git.abortOperation` | (palette) |
| Apri lo strumento di risoluzione per il file attivo | `merge.resolve` | (palette) |

Qualsiasi comando Git che si ferma sui conflitti (pull, merge, rebase, revert,
cherry-pick, stash pop o una patch a 3 vie) apre la finestra Commit con i
file in conflitto nel loro gruppo **Conflitti**. Ognuno ha:

- **Risolvi conflitti…**, che apre lo
  [strumento di risoluzione a tre vie](/docs/diff-merge#merge-conflicts). Applicare una risoluzione
  completa salva il file e lo mette in stage, togliendolo dal gruppo.
- Azioni che mantengono intero uno dei due lati. Prendono il nome da ciò che i lati significano
  nell'operazione corrente: **Accetta la nostra** / **Accetta la loro** in un merge,
  **Mantieni la versione dell'upstream** / **Mantieni la versione del mio commit** in un rebase, e
  **Accetta la versione del commit** in un cherry-pick o un revert.
- **Segna come risolto**, per un file che hai sistemato a mano.

Con più file in conflitto selezionati, **Git: accetta la nostra versione per i conflitti selezionati…**
(`git.acceptOursSelected`) e **Git: accetta la loro versione per i conflitti selezionati…**
(`git.acceptTheirsSelected`) li risolvono tutti con un solo lato, dopo aver chiesto.

Il commit è bloccato finché ci sono conflitti non risolti. Quando un merge è pronto per
concludersi, la casella di commit è precompilata con il messaggio preparato da Git.

## Pull e push

La **Modalità di pull** (Impostazioni → Controllo versione → Git, o `git.setPullMode`) decide
come `git.pull` porta i commit remoti:

- **Solo fast-forward** (il valore predefinito) non riscrive né unisce mai nulla. Quando
  il ramo e il suo upstream sono divergenti, il pull propone **Rebase** o
  **Merge** solo per quel pull.
- **Rebase** riapplica i tuoi commit locali sopra quelli remoti.
- **Merge** unisce le due cronologie con un commit di merge.

`git.pullRebase` e `git.pullMerge` eseguono il pull in un modo preciso a prescindere dall'impostazione.
I pull con rebase e con merge portano con sé le modifiche non confermate con `--autostash` e
riferiscono cosa è successo loro; se riapplicarle genera conflitti, restano nello
stash e i conflitti compaiono nella finestra Commit.

| Azione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Push del ramo corrente | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Push verso un altro remoto o con un altro nome di ramo | `git.pushTo` | (palette) | — |
| Push di ogni tag locale che manca al remoto | `git.pushTags` | (palette) | — |

Il primo push di un ramo lo pubblica sul remoto di push configurato in Git
(il `pushRemote` del ramo, poi il `pushDefault` del repository) o sull'unico
remoto del repository. Un ramo il cui upstream ha un altro nome (`feat`
che segue `origin/main`) viene inviato a un ramo con il proprio nome su quel remoto,
che diventa poi il suo upstream; non viene mai inviato sull'altro ramo. Un push
rifiutato perché il remoto ha commit che tu non hai propone **Pull, poi push**,
**Forza (con lease)** o Annulla; non esiste un comando separato di push forzato. Il
push forzato usa sempre `--force-with-lease` (e `--force-if-includes` con Git
2.30 o successivo) e nomina l'unico ramo che sostituisce: viene rifiutato se il ramo
remoto si è spostato dall'ultimo fetch, o se un fetch in background ha portato commit
che non hai mai avuto in locale.

Clone, fetch, pull e push non attendono mai una risposta in un terminale, e su
Linux Git gira senza terminale di controllo. Quando è impostato un programma askpass
grafico (`SSH_ASKPASS`, con un display su Linux), ssh chiede la passphrase di una chiave o
conferma una nuova chiave host nella sua finestra. Altrimenti ssh gira in modalità batch a meno che tu non imposti un
tuo comando ssh (`core.sshCommand` o `GIT_SSH_COMMAND`): una chiave host che
non è ancora nota, o una chiave la cui passphrase non è nel tuo agente ssh, fallisce
subito con il messaggio di ssh ("Host key verification failed.") — connettiti una volta da un
terminale, o aggiungi la chiave al tuo agente, poi riprova. Su Windows, la modalità batch
usa l'ssh fornito con Git for Windows. Un remoto i cui refspec di push
(`remote.<name>.push`) inviano tutti `HEAD`, come `HEAD:refs/for/main` di Gerrit,
li mantiene, push forzati compresi. Gli altri refspec di push (note, un ramo fisso,
`refs/heads/*`) non decidono dove va il ramo corrente: Editora nomina il
ramo, così un push non invia mai solo le note né forza il push di ogni ramo.

### Fetch automatico

Il **Fetch automatico** (Impostazioni → Controllo versione → Git, o
`git.toggleAutoFetch`) esegue il fetch del repository attivo in background, così
i commit in arrivo compaiono senza chiedere. È disattivato per impostazione predefinita; l'intervallo è di 10
minuti a meno che tu non lo cambi (`git.setAutoFetchInterval`). Il fetch in background
non chiede mai nulla, e si esegue solo in una cartella attendibile o in un repository in cui hai
fatto fetch, pull o push durante la sessione. Un repository su un
[host remoto](#repositories-on-a-remote-host) riceve il fetch su quell'host, dal suo
`git`, con la stessa regola.

## Rami

Il menu a discesa dei rami ha un campo di ricerca sopra tre sezioni: **Azioni** (Nuovo
ramo, Pull, Fetch, Push e simili), poi i rami **Locale** con quello
corrente per primo, poi i rami **Remoto**, raggruppati per remoto quando ce ne sono
diversi. Si apre con il ramo corrente selezionato (con un HEAD scollegato, o con
**Locale** compresso, non è selezionato nulla che Enter eseguirebbe). Fare clic su una riga
esegue il checkout del ramo. Scegliere un ramo remoto passa a un ramo locale
che lo segue, comunque si chiami (prima quello con lo stesso nome).
Un ramo su cui è fatto il checkout in un altro [albero di lavoro](#remotes-and-worktrees) viene
saltato, perché Git non esegue il checkout dello stesso ramo due volte. Quando nessun ramo locale libero
lo segue, viene creato un nuovo ramo di tracciamento con il nome del ramo remoto;
se esiste già un ramo locale con quel nome (segue qualcos'altro,
non segue nulla o ha il checkout in un altro albero di lavoro), chiede invece un
nome per il nuovo ramo di tracciamento. Il pulsante `⋯` di una riga, un
clic destro o il tasto Menu aprono le sue azioni; le stesse azioni sono nella
palette e sotto **Git ▸ Rami**.

Ogni sezione si comprime nella sua intestazione: fai clic sull'intestazione, oppure selezionala e premi
Enter, ← o →. Un'intestazione compressa mostra quante righe nasconde, e la scelta viene
ricordata con l'area di lavoro. Digitare nel campo di ricerca cerca in ogni
sezione, compressa o no.

![Il popup Rami sopra un file Java: un campo di ricerca, una sezione Azioni con Nuovo ramo, Aggiorna progetto (Pull), Fetch, Push, Riponi modifiche, Ripristina stash e Commit con le loro combinazioni, poi Locale con master spuntato e il suo upstream origin/master, e Remoto con origin/master](/screenshots/docs/git-branches.png "Il popup dei rami: prima le azioni, poi i rami locali e remoti, ogni sezione comprimibile.")

| Azione | Comando |
| --- | --- |
| Nuovo ramo da qualsiasi ramo o tag, passandoci o no | `git.newBranchFrom` |
| Checkout di un tag, ramo o commit per nome | `git.checkoutRevision` |
| Rinomina un ramo locale | `git.renameBranch` |
| Unisci un ramo in quello corrente | `git.mergeBranch` |
| Rebase del ramo corrente su un altro | `git.rebaseOnto` |
| Riscrivi i commit recenti del ramo ([rebase interattivo](#interactive-rebase)) | `git.interactiveRebase` |
| Esamina i file che differiscono dal ramo corrente | `git.compareBranch` |
| Imposta o rimuovi l'upstream | `git.setUpstream` / `git.unsetUpstream` |
| Elimina un ramo locale | `git.deleteBranch` |
| Elimina un ramo sul suo remoto | `git.deleteRemoteBranch` |

Eliminare un ramo locale chiede sempre prima; quando ha commit non
uniti nel ramo corrente, la domanda dice quanti. Un ramo con il checkout
in un altro albero di lavoro non viene proposto per l'eliminazione, e la sua riga Elimina dice
dove ha il checkout. Eliminare sul remoto chiede sempre. Un ramo locale
il cui upstream è stato eliminato è segnato con "(persa)".

Un nuovo ramo creato da un altro (**Git: Nuovo ramo da…**) non segue mai il punto da cui è
partito, nemmeno da un ramo remoto come `origin/main`; imposta il suo upstream quando
ne fai il push. Merge e rebase portano con sé le modifiche non confermate con
`--autostash`, come fanno i pull; se riapplicarle genera conflitti, restano nello
stash e i conflitti compaiono nella finestra Commit. Il checkout di un tag o di un
commit segnala l'HEAD scollegato. Lasciare un HEAD scollegato che ha commit che nessun
ramo o tag conserva — cambiando ramo, facendo il checkout di una revisione, di un tag o di un
ramo remoto, creando un nuovo ramo e passandoci, o trasformando uno stash in
un ramo — chiede prima, poiché
dopo solo il reflog porta a quei commit.

### Rebase interattivo

**Git: Rebase interattivo…** (`git.interactiveRebase`) chiede il commit più vecchio
da riscrivere, dagli ultimi cento del ramo fino al suo merge più recente
(un merge, e i commit che lo precedono, non si possono riscrivere qui); nella Cronologia Git,
**Rebase interattivo da qui** nel menu di un commit
(`git.log.interactiveRebase`) parte da quel commit. Il modulo elenca quel commit e
tutti quelli successivi, dal più vecchio. Ogni riga è una di queste:

| Azione | Tasto | Cosa fa |
| --- | --- | --- |
| Tieni | `p` | Mantiene il commit così com'è |
| Riformula | `r` | Lo mantiene con il messaggio che scrivi nella casella sotto |
| Unisci | `s` | Lo fonde nel commit sopra, mantenendo entrambi i messaggi |
| Incorpora | `f` | Lo fonde nel commit sopra, scartandone il messaggio |
| Scarta | `d`, `Delete` | Lo lascia fuori |

`Alt+Up` e `Alt+Down`, o i pulsanti freccia, spostano il commit selezionato.
**Avvia rebase** (`Ctrl+Enter`) esegue il piano; resta in grigio finché il
piano non può essere eseguito, come un'unione (squash) senza un commit mantenuto sopra, e dice perché.
Quando alcuni dei commit sono già sull'upstream del ramo, il modulo dice
quanti sopra l'elenco: riscriverli cambia una cronologia che altri potrebbero già
avere, e il ramo richiederà un push forzato. Un piano troppo lungo per una riga
di comando (molti commit con messaggi lunghi; Windows ne ammette molto meno di Linux o
macOS) viene rifiutato prima che git parta.
Le modifiche non confermate vengono portate con sé, come fa un pull; se riapplicarle
genera conflitti, restano nello stash, la finestra Commit si apre sui
conflitti e la barra di stato lo dice.

Lungo la strada non si apre nessun editor: i messaggi che hai scritto sono quelli che ricevono
i commit, qualunque cosa nomini `GIT_EDITOR` o `GIT_SEQUENCE_EDITOR`. Un conflitto ferma il
rebase come si ferma qualsiasi rebase, e la finestra Commit ti guida attraverso di esso
([operazioni in corso](#operations-in-progress-and-conflicts)). Se salti
un commit riformulato o unito che si è fermato su un conflitto, il suo nuovo messaggio se ne va
con esso: nessun altro commit viene modificato. Un intervallo
che contiene un commit di merge viene rifiutato: il rebase interattivo qui non riscrive
i merge.

## Remoti e alberi di lavoro

**Git: Gestisci remoti…** (`git.remotes`) elenca i remoti del repository con i loro
URL di fetch e di push e può aggiungerli, rinominarli, reindirizzarli (Imposta URL), farne il fetch, potarli e
rimuoverli; ogni azione è anche un comando (`git.addRemote`,
`git.renameRemote`, `git.setRemoteUrl`, `git.pruneRemote`, `git.removeRemote`)
che agisce sul remoto selezionato nel gestore mentre è aperto, o su uno che
scegli. **Git ▸ Remoti e alberi di lavoro** contiene le varianti del pull, Push verso, Invia i tag,
Fetch di un remoto, il fetch automatico e i due gestori. **Git: Fetch di un remoto…**
(`git.fetchRemote`) esegue il fetch di un remoto e pota i suoi rami eliminati; un fetch
o una potatura avviati dal gestore riferiscono nella barra di stato e lasciano il
gestore chiuso.

**Git: Gestisci alberi di lavoro…** (`git.worktrees`) elenca gli alberi di lavoro del repository e può
aggiungerne uno (per un ramo esistente o uno nuovo; una cartella relativa viene creata
accanto al repository), aprirne uno in una nuova finestra, rimuoverne uno e potare le voci
la cui cartella manca (`git.addWorktree`, `git.openWorktree`,
`git.removeWorktree`, `git.pruneWorktrees`). Aggiungerne uno richiede un ramo: il nome del
nuovo ramo, oppure il ramo o il commit esistente di cui fare il checkout. Rimuovere un albero di lavoro
elimina la sua cartella e conserva il suo ramo e i suoi commit; uno che contiene file modificati o
non tracciati chiede di nuovo prima di eliminarli. Un albero di lavoro aperto in una nuova
finestra diventa un progetto; quando Editora rimuove o pota quell'albero di lavoro nella
stessa sessione, se ne va anche il progetto che ha creato (un progetto che avevi già viene mantenuto).
In un repository su un [host remoto](#repositories-on-a-remote-host), gli alberi di lavoro
vengono aggiunti e rimossi su quell'host, e Apri in una nuova finestra dice che apre solo alberi di lavoro
locali.

## Tag

| Azione | Comando |
| --- | --- |
| Nuovo tag sul commit selezionato nella Cronologia Git, o su HEAD | `git.tag.create` |
| Checkout di un tag | `git.tag.checkout` |
| Push di un tag | `git.tag.push` |
| Elimina un tag | `git.tag.delete` |

Le stesse azioni sono nel menu contestuale di una riga di commit nella Cronologia Git. Un nuovo tag
con un messaggio è annotato; lasciare il messaggio vuoto crea un tag leggero.
Eliminare un tag lo rimuove solo in locale.

## Modifiche nell'editor

I segni nel margine sono anche il modo per lavorare su una modifica alla volta, rispetto
a HEAD.

| Azione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Vai alla modifica successiva / precedente | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Anteprima della modifica al cursore | `git.peekChange` | (palette) | — |
| Ripristina la modifica al cursore | `git.revertHunk` | (palette) | — |
| Metti in stage la modifica al cursore | `git.stageHunk` | (palette) | — |
| Metti in stage / togli dallo stage l'intero file | `git.stageFile` / `git.unstageFile` | (palette) | — |
| Scarta le modifiche del file | `git.discardFile` | (palette) | — |

Successiva e precedente ricominciano dall'altro capo alla fine del file e riferiscono la posizione
("Modifica 2 di 5"). Fare clic su una barra delle modifiche, o **Anteprima della modifica al cursore**, apre una
scheda che mostra le righe vecchie e nuove con **Ripristina blocco**, **Prepara blocco**, **Copia
testo precedente**, **Apri diff** e Precedente / Successiva. Mentre la scheda è aperta, **Vedi
la modifica successiva** e **Vedi la modifica precedente** (`git.peekNextChange`,
`git.peekPreviousChange`) la spostano, e `git.copyPeekedOldLines` copia le sue righe
vecchie.

![Shelf.java con due righe modificate segnate nel margine e la scheda di anteprima per quella al cursore: Aggiunto, modifica 2 di 2, la riga della copia di lavoro in verde e i pulsanti Precedente, Successiva, Ripristina blocco, Prepara blocco, Copia testo precedente e Apri diff](/screenshots/docs/git-peek-change.png "Anteprima della modifica al cursore mostra un blocco rispetto a HEAD con i pulsanti per ripristinarlo o metterlo in stage.")

**Ripristina blocco** rimette le righe di HEAD nel buffer come una normale modifica
annullabile; non viene scritto nulla su disco. **Prepara blocco** salva prima il file
e poi mette in stage solo quella modifica. Le barre delle modifiche e le annotazioni blame seguono
gli inserimenti e le eliminazioni non salvati mentre digiti.

## Cronologia Git

La Cronologia Git (`tool.gitLog`, `C-x v S-l`) elenca i commit del ramo corrente e
ne carica altri mentre scorri, una pagina alla volta, così raggiunge l'intera cronologia
(`git.log.loadMore` fa lo stesso da tastiera).

![La Cronologia Git ingrandita: un grafo dei commit accanto all'hash di ogni riga, etichette di ramo e di tag, oggetto, autore e data, e sotto i dettagli e i file modificati del commit di merge selezionato](/screenshots/docs/git-log.png "La Cronologia Git con il suo grafo dei commit; i dettagli e i file del commit selezionato sono sotto.")

- **Tutti i rami** (`git.log.toggleAllBranches`) elenca i commit di ogni
  ramo, remoto e tag.
- Un **grafo dei commit** viene disegnato accanto alle righe quando l'elenco è un semplice percorso
  della cronologia. È nascosto per la cronologia di un file, un risultato di ricerca e un
  elenco filtrato.
- L'**area dei dettagli** mostra il messaggio completo, l'autore, la data,
  l'hash, i genitori e i riferimenti del commit selezionato, sopra i file che ha modificato.
- **Enter** su un commit (`git.log.reviewCommit`) apre tutto ciò che ha cambiato come
  un'unica revisione multi-file. Con due commit selezionati, **Confronta i commit selezionati**
  (`git.log.compareSelected`) esamina la differenza tra di essi.
- Il menu contestuale di un commit ha Copia hash, Checkout, Nuovo branch da qui…, Nuovo
  tag…, Annulla commit, Cherry-pick, Reimposta il branch corrente qui e Crea
  patch…. Annullare o fare il cherry-pick di un commit di merge chiede prima quale genitore è
  la linea principale. I corrispondenti comandi della palette `Git Log: …` agiscono sul commit selezionato
  nel log visibile; quando il log è nascosto lo aprono e chiedono un commit.
- La **cronologia di un file** segue il file attraverso le rinomine.

### Cronologia Git di un file

**Mostra cronologia Git del file** (`git.fileHistory`; `C-x v l`, o Ctrl+Alt+Shift+H nelle
altre mappature, ⌃⇧⌘H su macOS) elenca i commit che hanno modificato il file attivo, nella finestra strumenti
Cronologia Git sotto un'etichetta **Cronologia Git: nome**. È anche nel menu di una scheda, nell'albero
del progetto e in **Git ▸ Cronologia e blame**.

- **Enter** o un doppio clic su un commit apre ciò che ha cambiato in quel file.
  Il menu della riga inizia con **Mostra differenze** e **Confronta con la copia di lavoro**,
  e ha ancora **Esamina commit** per l'intero commit.
- La **✕** dell'etichetta, o Escape nell'elenco dei commit, torna al log del ramo.
- **Carica altri** prosegue lungo l'intera cronologia del file, una pagina di 200
  commit alla volta.
- Una ricerca trova anche i commit precedenti a una rinomina. Copre i 5.000 commit più
  recenti della cronologia del file, e l'elenco lo dice quando quelli più vecchi non sono stati
  cercati. Un termine `path:` viene ignorato nella cronologia di un file, e la barra di stato lo
  dice.
- Un file non tracciato o non ancora confermato dice che non ha commit, e un
  clone shallow dice sotto la sua ultima riga che la cronologia più vecchia non è disponibile
  in locale.
- Nell'elenco dei file sotto il commit, Enter confronta quella revisione con il
  file di lavoro. Quando il file non esiste più nella copia di lavoro, mostra
  invece la modifica del commit.

Digitare nella casella del filtro restringe i commit già caricati. Premere **Enter**
lì (o **Git: Cerca in tutta la cronologia**, `git.log.searchHistory`) cerca nell'intera
cronologia ciò che dice la casella; `git.log.search` chiede prima i
termini:

| Termine | Significato |
| --- | --- |
| qualsiasi altra parola | testo del messaggio; ogni parola deve corrispondere |
| `author:name` | il nome o l'e-mail dell'autore contiene `name` |
| `content:text` | i commit che aggiungono o rimuovono `text` |
| `since:date`, `until:date` | qualsiasi cosa Git legga come data |
| `path:glob` | i commit che toccano un percorso corrispondente, dalla radice del repository |

I termini sono separati da spazi, le virgolette doppie mantengono gli spazi dentro un termine, e
la corrispondenza ignora maiuscole e minuscole. Una ricerca in corso viene annullata quando la sostituisci o la
cancelli.

**Reset** (Soft, Mixed o Hard) dice quanti commit lasciano il ramo e
quanti di essi non sono sull'upstream, e chiede prima di abbandonarne qualcuno.
Annullare un commit di merge chiede quale genitore è la linea principale.

## Blame

`git.toggleBlame` (`C-x v g`) mostra l'ultimo commit, l'autore e la data di ogni riga,
in una colonna del margine; **Annota il file corrente** (`git.annotate`) lo attiva. `git.blameShowCommit` apre il diff del commit che ha
modificato per ultimo la riga del cursore.

![Un file Java con il margine blame attivo: ogni riga mostra il suo autore e la data, e le tre righe modificate mostrano Tu · Modifiche non confermate](/screenshots/docs/git-blame.png "Annotazioni blame nel margine; le righe di cui non hai ancora fatto il commit lo dicono.")

- **Annota la revisione precedente** (`git.blamePreviousRevision`) apre il file com'era
  prima del commit a cui è attribuita la riga del cursore, a sua volta annotato, così
  puoi seguire una riga a ritroso nella cronologia.
- **Ignora le modifiche agli spazi** (`git.blame.ignoreWhitespace`) guarda oltre i
  commit che hanno cambiato solo gli spazi (`git blame -w`).
- **Rileva righe spostate e copiate** (`git.blame.detectMoves`) segue le righe
  spostate o copiate all'interno di un file e tra file diversi (`git blame -M -C`).
- Un file `.git-blame-ignore-revs` nella radice del repository viene usato automaticamente
  quando l'impostazione `blame.ignoreRevsFile` di Git non nomina alcun file. Un `blame.ignoreRevsFile`
  nella tua configurazione Git globale che nomina un file assente in questo repository viene
  ignorato, così non blocca il blame qui. Lo stesso vale su un
  [host remoto](#repositories-on-a-remote-host), dove si legge la configurazione Git
  dell'host.

Le due opzioni si applicano alla finestra in cui vengono impostate.

## Permalink

**Copia permalink** (`git.copyPermalink`, in **Git ▸ Cronologia e blame**) copia
l'indirizzo web del file corrente al commit HEAD, con le righe selezionate
(o la riga del cursore) evidenziate, pronto da incollare in una chat o in una issue. Nella
[Mappa del progetto](/docs/project-map) è nel menu di una scheda di codice e nel menu di un
file o di una cartella (`projectMap.copyPermalink`).

- Funziona con i remoti GitHub, GitLab, Bitbucket (Cloud e Server / Data Center),
  Gitea, Forgejo, Codeberg, sourcehut e Azure DevOps, sul remoto seguito dal
  ramo (altrimenti `origin`, altrimenti il primo). Un remoto SSH il cui host è un alias di
  `~/.ssh/config` (`git@github-work:org/repo.git`) punta all'host che
  l'alias rappresenta, e `ssh.github.com` a github.com.
- Su GitHub, un link con righe verso un file che GitHub mostra renderizzato (Markdown, un
  notebook, SVG, CSV) apre la sua vista sorgente, dove le righe sono evidenziate.
- Le righe restano corrette quando il file ha modifiche non salvate o non confermate sopra
  di esse. Quando le righe selezionate sono tutte non confermate, il link punta all'intero
  file.
- La barra di stato mostra il link che ha copiato, dice quando HEAD non è ancora stato inviato con push
  (il link funziona una volta che lo è) e dice perché non ce n'è uno: nessun repository, nessun
  commit, nessun remoto su un host web o un file non ancora confermato.

## Stash

**Git: Riponi modifiche (stash)…** (`git.stash`) accetta un messaggio facoltativo e tre opzioni:
includere i file non tracciati, mettere nello stash solo le modifiche in stage (Git 2.35 o successivo) e
mantenere le modifiche in stage nell'indice.

**Git: Stash…** (`git.stashes`) elenca ogni stash con i file che contiene. Enter
mostra le modifiche di uno stash come revisione, e ogni stash può essere applicato, ripristinato e rimosso,
eliminato, trasformato in un ramo, o se ne può copiare il nome. `git.stashPop` applica
e rimuove l'ultimo stash, `git.unstash` applica quello che scegli, e
`git.stashDrop` ne elimina uno. Le altre azioni scelgono prima uno stash: **Git: ripristina
e rimuovi uno stash…** (`git.stashPopChosen`), **Git: mostra le modifiche di uno stash…** (`git.stashShow`),
**Git: crea un ramo da uno stash…** (`git.stashBranch`) e **Git: copia il nome di uno stash…**
(`git.stashCopyName`).

Uno stash che si applica con conflitti viene conservato, e i file in conflitto compaiono nella
finestra Commit. Uno stash che sovrascriverebbe modifiche locali non viene applicato.

## Patch

**Git: Crea patch…** (`git.createPatch`) scrive le modifiche in stage, le modifiche
non in stage o un commit che scegli come patch, in un file o in un nuovo buffer senza titolo.
**Crea patch…** su una riga della Cronologia Git (`git.log.createPatch`) fa lo stesso per
quel commit.

**Git: Applica patch…** (`git.applyPatch`) applica un file `.patch`/`.diff`, o il
buffer attivo se è una patch, alla copia di lavoro o all'indice. La patch
viene prima verificata: una che non combacia non cambia nulla, mostra il messaggio di Git
e propone **Prova il merge a 3 vie**, che applica ciò che combacia e lascia i
marcatori di conflitto dove non combacia. Quei conflitti compaiono nella finestra Commit come
tutti gli altri.

Per leggere una patch prima di applicarla, vedi
[Diff e merge](/docs/diff-merge#diff-viewer).

## Repository su un host remoto

Un repository in una [cartella remota](/docs/remote) funziona come uno locale, una volta che
il suo host [può eseguire comandi](/docs/remote#allowing-a-host-to-run-commands):
ramo e conteggi in avanti/indietro, file modificati, barre delle modifiche, log e blame,
stage di file interi o di singoli blocchi, commit, rami, stash, e fetch,
pull e push. Ogni comando è il `git` dell'host stesso, eseguito sulla stessa connessione
SSH con le credenziali dell'host (le sue chiavi SSH e i suoi credential helper);
non viene chiesto nulla, quindi un remoto HTTPS che richiede una password fallisce invece di
chiederla. Per usare un `git` diverso da quello nel `PATH` dell'host, imposta
**Git** per quell'host in Impostazioni → Remoto; *Git: imposta il comando git* vale solo per questa
macchina.

Un progetto remoto può contenere altri repository: un repository annidato, un sottomodulo
o un altro albero di lavoro. Le azioni Git dell'albero del progetto e del menu della scheda sui loro
file agiscono sul repository a cui il file appartiene, come in locale. Editora chiede
all'host dove si trovano i repository del progetto quando il progetto si apre, dopo un
Clone o un Init, e quando l'albero del progetto viene aggiornato. Finché l'host non ha
risposto, un file dentro la cartella del repository corrente conta come parte di esso.

Nella finestra di un progetto remoto, **Clona** clona su quell'host in una cartella che
digiti come la nomina l'host (`~` è la home dell'account lì); il modulo propone
la cartella superiore del progetto, e il pulsante Sfoglia…, che sceglie una cartella locale,
è nascosto. **Crea un repository** (`git.init`) lo crea
anch'esso sull'host. La finestra strumenti e i comandi di [GitHub](/docs/github) usano il
`gh` dell'host stesso, con l'accesso effettuato lì.

Un repository in un progetto i cui strumenti [girano in un container](/docs/remote#tools-in-a-container)
o [in una distribuzione WSL](/docs/remote#tools-in-wsl-windows) funziona allo stesso modo,
con il `git` trovato lì e la sua configurazione e le sue credenziali. Le impostazioni
ignore-revs del blame funzionano lì come su un host.

## Cosa viene eseguito automaticamente

Alcuni comandi Git vengono eseguiti senza che tu lo chieda: lo stato, il diff del margine, il log, il blame
e le letture del contenuto dei file avvengono mentre apri file e cambi scheda. Editora esegue
queste letture in background in modo che la configurazione propria di un repository non possa avviare un
programma attraverso di esse. `core.fsmonitor` e gli hook vengono sovrascritti, i driver esterni di diff
e textconv vengono disattivati, e Git non attende mai una richiesta nel terminale.
A un clone parziale viene anche detto di non scaricare su richiesta gli oggetti mancanti; ciò richiede
Git 2.45 o successivo (o una release di manutenzione 2.39.4–2.44.1), e le versioni più vecchie
lo ignorano.

I driver di filtro, selezionati tramite `.gitattributes`, vengono eseguiti quando Git deve ricalcolare l'hash
di un file modificato. In una cartella che non hai reso [attendibile](/docs/trusted-folders),
le letture in background svuotano quelli definiti dal `.git/config` del repository stesso,
così un repository estratto da un archivio non può nominare un programma da eseguire in quel modo;
quelli della tua configurazione Git (Git LFS, per esempio) vengono eseguiti normalmente. In una
cartella attendibile vengono eseguiti tutti i filtri.

I comandi che avvii tu (commit, checkout, pull, push e gli altri) non
sono limitati, così i tuoi hook vengono eseguiti come in un terminale. Il nome di una revisione
che inizia con `-` viene rifiutato invece di essere passato a Git, dove verrebbe
letto come un'opzione.

Nessuna delle letture automatiche contatta un remoto. L'unico comando di rete che Editora
avvia da sé è il [fetch automatico](#automatic-fetch) facoltativo, che è
disattivato per impostazione predefinita.

## Vedere cosa ha eseguito

La console **Output** (`tool.buildOutput`) ha una scheda **Git** che contiene una
trascrizione di ciò che Editora ha eseguito per te: la riga di comando, il suo output e
il suo codice di uscita e la durata.

Registra i comandi che *hai chiesto*: commit, push, pull, fetch, checkout,
stash e clone. Lascia fuori le letture `status` e `diff` che ripete a ogni
cambio di scheda, cambio di focus e salvataggio, che altrimenti li seppellirebbero.

Clone, fetch, pull e push aprono la scheda Git appena iniziano e mostrano il
comando in esecuzione: la riga di comando `git`, poi l'avanzamento di Git stesso (conteggio,
ricezione, risoluzione, scrittura) aggiornato sul posto, poi la riga di uscita. Mentre uno è
in esecuzione, il pulsante **Arresta** della scheda o `git.cancel` lo annulla. Anche un comando che fallisce
porta la scheda in primo piano. Un comando locale che riesce no, così un'azione della Cronologia
Git lascia il log in vista e la trascrizione è lì quando apri la
finestra.

Un push, un pull, un commit o un altro comando Git ancora in esecuzione quando chiudi la sua
finestra termina da solo. Se poi fallisce, non si apre nessuna finestra di dialogo, perché nessuno potrebbe vederla. Un'altra finestra
di Editora aperta lo segnala invece, nella sua barra di stato e nel registro dei messaggi come un errore
non letto che nomina il progetto, con l'output di Git su una riga: *Push non riuscito (nella
finestra di site, ora chiusa): remote: rejected by policy · …*. Senza nessun'altra
finestra aperta, l'errore va nel
[Log dell’applicazione](/docs/troubleshooting#seeing-errors-in-a-packaged-build).

Dopo un pull, la trascrizione elenca i file che ha cambiato. Fare clic sul grafico delle
modifiche di un file (`4 ++--`) apre un diff di quel file tra il commit su cui eri
e quello portato dal pull; fare clic sul nome del file apre il file.

Per confrontare file e risolvere conflitti di merge, vedi
[Diff e merge](/docs/diff-merge). Per pull request, revisioni ed esecuzioni CI, vedi
[GitHub](/docs/github).
