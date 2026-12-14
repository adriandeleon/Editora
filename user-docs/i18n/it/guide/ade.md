---
title: ADE (sessioni degli agenti)
description: "Una seconda finestra di Editora costruita intorno alle sessioni degli agenti: un elenco di chat di tutti i progetti, ognuna in un proprio worktree Git, con il suo piano, il diff, il terminale, i file, i test e i problemi accanto alla trascrizione."
source: d716d48ffda0
---

L'**ADE** (ambiente di sviluppo agentico, *agentic development environment*) è un secondo tipo di
finestra di Editora, pensato per eseguire agenti di programmazione. Mentre la finestra IDE è costruita
intorno ai tuoi file, l'ADE è costruito intorno alle **sessioni**: un unico elenco di chat con gli agenti
di tutti i tuoi progetti, la trascrizione della chat aperta al centro, e un pannello laterale con ciò
che quella chat sta facendo: il suo piano, le sue modifiche, un terminale nella sua cartella, i suoi
test e i suoi problemi.

Esegue gli stessi agenti del pannello [Agente IA](/docs/ai#ai-agent), nello stesso Editora, sulle
stesse chat. È in **alfa**: l'intestazione lo dice, e le parti elencate in
[Non ancora disponibile](#not-there-yet) devono ancora arrivare.

## Quando usarlo

| Usa il pannello Agente IA in una finestra IDE quando… | Usa l'ADE quando… |
| --- | --- |
| lavori tu sul codice e chiedi all'agente un aiuto a margine | l'agente fa il lavoro e tu guardi, rispondi e rivedi |
| una chat alla volta basta | più chat lavorano insieme, in un progetto o in più progetti |
| vuoi subito le modifiche dell'agente nei tuoi buffer aperti | ogni chat deve lavorare su un ramo proprio, lontano dai tuoi file |
| ti servono nella chat il debugger, gli strumenti Spring o le proposte di modifica | per lo più leggi trascrizioni, rispondi alle approvazioni e tieni o annulli blocchi |

Puoi usarli entrambi. Una chat avviata in uno compare nell'altro, e aprire un file dall'ADE ti porta
in una finestra IDE.

## Prima di iniziare

L'ADE esegue l'agente che hai configurato per il pannello Agente IA:

1. Attiva l'IA e l'Agente IA. In un Editora nuovo sono entrambi spenti. Finché sono spenti, la
   finestra vuota dell'ADE e la finestra di dialogo **Nuova sessione** mostrano **L’IA è disattivata
   in Editora** con un pulsante **Attiva IA**, che li accende entrambi, come fanno
   **Abilita IA** e **Abilita agente IA** in **Impostazioni → IA** (vedi
   [Attivazione](/docs/ai#turning-it-on)). L'agente è un programma sul tuo computer: invia i tuoi
   prompt, e i file che legge, al suo provider (Anthropic, per Claude Code). **Inizia** resta
   disattivato finché l'IA non è attiva.
2. Installa un agente ACP e controlla il suo comando in **Impostazioni → Agente IA**. La finestra
   vuota dell'ADE elenca gli agenti che ha trovato su questo computer.

Se in seguito l'IA viene spenta, aprire una chat o inviarle qualcosa dice *L’IA è disattivata,
quindi nessun agente può essere eseguito*, con **Attiva IA** accanto.

Quando l'ADE è la prima finestra che Editora apre in assoluto, la sua finestra vuota chiede anche
quali tasti conoscono le tue dita, come fa la Pagina di benvenuto dell'IDE: scegli una mappatura
tasti, o tieni quella che c'è.

## Aprire l'ADE

C'è una sola finestra ADE per Editora. Aprila in uno di questi modi:

- Da una finestra IDE: **Finestra → Apri ADE** (`window.openAde`),
  `Ctrl+Alt+A` (`⌥⌘A` su Mac, `C-x 5 a` nella mappatura tasti Emacs). Si apre sul progetto di
  quella finestra, o passa in primo piano se è già aperta.
- Dalla riga di comando: `editora --ade` apre solo l'ADE, e
  `editora --ade --project DIR` lo apre su un progetto. I file che nomini sulla stessa riga di
  comando si aprono in una finestra IDE accanto. Un secondo `editora --ade` mentre Editora è in
  esecuzione porta in primo piano l'ADE aperto.
- A ogni avvio: **Impostazioni → Area di lavoro → Avvio → Avvia con** sceglie cosa apre un semplice
  avvio di `editora`: **IDE** (il predefinito), **ADE (alfa)** o **Entrambe**.
  **Finestra: Avvia con…** (`window.setStartWith`) lo imposta dalla palette dei comandi.
  `editora --ade` apre l'ADE qualunque cosa dica questa impostazione.

### Tornare all'IDE

L'intestazione dell'ADE ha un pulsante **Mostra finestra IDE**, e **Finestra → Mostra finestra
IDE** fa lo stesso. Lo fa anche la combinazione che ha aperto l'ADE: `Ctrl+Alt+A` passa da una
finestra all'altra. Mostra la finestra IDE sulla cartella della chat che hai aperto (il suo
worktree, quando ne ha uno); senza chat aperta, sul progetto dell'ADE quando i
[Progetti](/docs/workspace) sono attivi, altrimenti l'ultima finestra IDE che hai usato, altrimenti
una nuova. **Finestra → Mostra la finestra dell’IDE sul progetto** apre invece il progetto della
chat anziché il suo worktree.

Un worktree si apre nell'IDE come progetto temporaneo: non viene aggiunto al tuo elenco dei
Progetti, e viene dimenticato quando la sua finestra IDE si chiude. Se avevi già un progetto per
quella cartella, viene usato quello, e resta.

### Come si collegano le due finestre

- **Un solo elenco di chat.** La barra laterale dell'ADE e l'elenco [Chat](/docs/ai#chats) del
  pannello dell'IDE sono lo stesso elenco. Una chat aggiunta, rinominata, archiviata o eliminata in
  uno compare subito nell'altro.
- **Un agente per chat.** Una chat eseguita da una finestra IDE si vede in diretta nell'ADE:
  entrambi mostrano la stessa trascrizione, e un prompt scritto in uno dei due va allo stesso
  agente. Riaprire, nell'IDE, una chat che l'ADE sta eseguendo porta in primo piano l'ADE su quella
  chat invece di avviare un secondo agente.
- **I file si aprono nell'IDE.** Un link a un file nella trascrizione, e **Apri nell’IDE** nei
  pannelli laterali, aprono il file nella finestra IDE della sua cartella, aprendone una se serve.
- **Le modifiche raggiungono i tuoi buffer.** Quando l'agente cambia un file che hai aperto in una
  finestra IDE, la modifica va nel buffer di quella finestra, annullabile. Un file non aperto viene
  scritto su disco, dopo averne salvato una copia nella [Cronologia locale](/docs/local-history).
- **Uscire.** Editora esce quando si chiude l'ultima finestra di uno dei due tipi: chiudere l'ultima
  finestra IDE lascia l'ADE in esecuzione, e chiudere l'ADE senza finestre IDE aperte fa uscire.
  **File → Esci** chiede «Uscire da Editora?» e dice quanti agenti stanno lavorando e quali terminali
  eseguono un programma, perché si fermano con Editora, poi chiede dei file non salvati nelle
  finestre IDE come al solito; con solo l'ADE aperto chiede soltanto quando qualcosa è in
  esecuzione. Chiudere l'ADE mentre delle chat lavorano chiede prima (**Chiudi e ferma**), e così
  archiviare una sessione al lavoro (**Archivia e ferma**); le chat restano nell'elenco.

L'ADE ricorda dimensione, posizione, larghezza delle colonne e il pannello laterale che hai lasciato
aperto.

## La finestra

![La finestra dell'ADE: la barra laterale Sessioni elenca cinque chat sotto Editora e web, una al lavoro, una che ti aspetta e tre finite; la trascrizione mostra un turno in corso, con le righe degli strumenti, la risposta dell'agente e l'elenco delle attività fissato sopra il campo del messaggio; il pannello Piano a destra mostra le stesse quattro attività, due completate](/screenshots/docs/ade-window.png "Cinque chat in due progetti. Quella aperta lavora nel suo worktree, con il suo piano accanto.")

- **La barra laterale delle sessioni** a sinistra elenca i tuoi progetti dell'IDE, ognuno con le sue
  chat.
  **Finestra → Mostra o nascondi l’elenco delle chat** (`Ctrl+Shift+.`) la nasconde o la mostra.
- **La trascrizione** al centro mostra la chat aperta, con
  l'[intestazione della sessione](#the-session-header) sopra e il campo del messaggio sotto.
  Con la [vista divisa](#two-sessions-side-by-side) aperta, mostra due chat affiancate, ognuna con
  la propria intestazione.
- **Il pannello laterale** a destra mostra un pannello alla volta, scelto dalla striscia di pulsanti
  sul bordo destro della finestra.
- **L'intestazione** contiene i menu (File, Sessione, Vista, Finestra), il titolo, l'etichetta
  **Alfa** e **Mostra finestra IDE**. Su Mac i menu sono nella barra dei menu di sistema. Il titolo
  nomina la chat che hai aperto e il suo progetto (*hello — calc*, o *hello — Nessun progetto*).
- **La barra di stato** mostra i messaggi sulla sinistra, in ambra quando una chat ti aspetta e in
  rosso per un errore. **Vista → Registro messaggi** li conserva tutti.

**Vista → Palette dei comandi** (`Ctrl+Shift+P`, `⇧⌘P` su Mac, `M-x` in Emacs) elenca i comandi
dell'ADE. `Alt+PgDn` e `Alt+PgUp` (`C-x o` e `C-x O` in Emacs) spostano il focus tra la barra
laterale, la trascrizione e il pannello laterale.

## Sessioni

Una sessione è una chat con un agente: la sua trascrizione, il suo agente e la cartella in cui
lavora.

### Avviarne una

Premi **Nuova sessione** nella barra laterale, o `Ctrl+Shift+N` (**Agente: Nuova sessione**;
`Ctrl+Alt+J` nella mappatura tasti IntelliJ IDEA, `⇧⌘U` su Mac). Funziona anche `Ctrl+Shift+U`,
tranne in un campo di testo su Linux, dove il metodo di input lo usa per digitare un carattere
Unicode. La finestra di dialogo chiede:

- **Cartella del progetto**: i tuoi progetti dell'IDE per nome, nell'ordine della barra laterale,
  poi le altre cartelle usate dalle tue chat, poi **Nessuna** per una cartella privata e vuota che
  usa solo questa chat. **Altra cartella…** ne sceglie un'altra. La finestra di dialogo si apre sul
  progetto della riga su cui sei nella barra laterale, o della chat che hai aperto.
- **Worktree proprio**: se la chat riceve un worktree Git tutto suo (vedi
  [Worktree](#worktrees)). Compare solo per una cartella in un repository Git.
- **Agente**: uno degli agenti configurati in **Impostazioni → Agente IA**.
- **Modello** e **Modalità**: con cosa parte l'agente. **Predefinito dell’agente** lascia la scelta
  all'agente; le altre opzioni sono quelle che quell'agente ha offerto l'ultima volta che è stato
  eseguito nell'ADE (Chiedi, Modifica, Piano e Auto per la CLI di Claude Code anche prima). Ognuno
  è impostato come nella tua ultima nuova sessione con quell'agente. L'agente viene messo in quella
  modalità e quel modello prima che gli arrivi il primo prompt, quindi una sessione avviata in Auto
  non si ferma a chiedere al primo turno. Se l'agente non offre più quella scelta, la sessione parte
  con il predefinito dell'agente e la barra di stato lo dice. Prima che un agente sia stato eseguito
  nell'ADE, una riga sotto le due righe dice che i suoi modelli e le sue modalità compaiono lì una
  volta che ha avviato una sessione.
- **Primo messaggio** (facoltativo): inviato all'avvio della sessione.

![La finestra di dialogo Nuova sessione: Cartella del progetto /home/ada/workspace/Editora, Worktree proprio attivo con il nome del ramo readme-badges ricavato da master, Agente Claude Code, un primo messaggio, e i pulsanti Annulla e Inizia](/screenshots/docs/ade-new-session.png "Una nuova chat nel suo worktree, su agent/readme-badges.")

Premi **Inizia**. In una cartella che non hai [reso attendibile](/docs/trusted-folders),
Editora ti chiede prima di renderla attendibile, come fa l'IDE; se rifiuti non parte nulla. Una chat
senza titolo lo prende dal suo primo prompt.

### La barra laterale

La barra laterale mostra i tuoi progetti dell'IDE, lo stesso elenco del selettore di progetti
dell'IDE, ognuno con le sue chat. Dall'alto:

- **Ti aspetta**: ogni chat che attende una tua risposta, su una cartella che non hai ancora reso
  attendibile, o non riuscita e non ancora guardata, di qualsiasi progetto, ognuna con il nome del
  suo progetto. È sempre aperta, così un progetto compresso non nasconde mai una chat che ha bisogno
  di te. Una volta aperta una chat non riuscita, torna sotto il suo progetto con il suo ⊗. I
  progetti su un host remoto non sono elencati: l'ADE esegue le sue chat su questo computer.
- **I tuoi progetti in uso**: quelli con chat, o con una finestra IDE aperta; quello usato per
  ultimo viene per primo. L'intestazione di un progetto mostra il suo nome, quante chat ha, e un
  **+** che avvia una nuova sessione al suo interno.
- **Tutti i progetti (N)**: gli altri tuoi progetti dell'IDE, compressi finché non lo apri.
- **Altre cartelle**: chat in una cartella che non è un progetto dell'IDE. **Aggiungi come
  progetto** sull'intestazione di una cartella la aggiunge ai progetti dell'IDE; Editora non lo fa
  mai da solo. Un progetto che rimuovi nell'IDE conserva le sue chat; si spostano qui.
- **Nessun progetto**: chat in una cartella privata.

Comprimi un'intestazione con la sua freccia, un doppio clic, o `Left` e `Right`; Editora ricorda
cosa comprimi. Fai clic destro su un'intestazione per **Nuova sessione qui**, **Apri nell’IDE**,
**Aggiungi come progetto** e **Comprimi**. Inizia a scrivere nell'elenco per filtrarlo: il filtro
cerca nei titoli delle chat, nelle cartelle, nei rami e nei nomi dei progetti, e apre ogni
intestazione mentre scrivi.

**Finestra → Apri ADE** in una finestra IDE apre l'ADE sul progetto di quella finestra, con la sua
chat più recente selezionata. L'elenco delle chat dell'IDE dice quante chat del progetto ha l'ADE
(**2 nell’ADE**); fai clic per fare lo stesso.

In un gruppo, le chat fissate vengono per prime, poi le più recenti. Ogni riga mostra il titolo
della chat, una seconda riga con **Fissata**, il ramo, quanto tempo fa è stata usata e l'agente,
e, all'estremità destra, la pull request della chat e il suo stato. Un titolo in grassetto significa
che è successo qualcosa che non hai visto.

L'icona prima del bordo destro è la pull request della chat, con forma e colore secondo il suo
stato. Passaci sopra per leggere *PR #12 · aperta · controlli superati*; fai clic per mostrare il
pannello PR di quella chat. Una chat senza pull request non ne mostra.

| Icona | Pull request |
| --- | --- |
| Freccia che rientra nella base (verde) | Aperta |
| Puntini dove sarà la linea (grigio) | Bozza |
| Linea che curva nella base (viola) | Unita |
| Croce (rosso) | Chiusa |
| Contorno tratteggiato (grigio) | Non ancora letta in questa finestra: mostra la chat una volta per leggerla |
| Badge di spunta sull'icona | Pronta per il merge: finita, e il ramo del suo worktree ha commit che il suo ramo di base non ha (quando non c'è ancora una pull request il badge è su un'icona di ramo) |

L'ADE legge solo la pull request della chat mostrata, quindi l'icona di una chat è ciò che la forge
diceva l'ultima volta che l'hai guardata in questa finestra. Una chat ha una sola pull request,
quindi nessun numero segue l'icona.

Il punto all'estremità destra dice cosa sta facendo la chat:

| Punto | Stato |
| --- | --- |
| Punto blu pieno | Non letta: è finito un turno che non hai ancora visto |
| Anello grigio | In corso: un turno è in esecuzione |
| ! in un punto ambra | Ti aspetta: l'agente ha chiesto un permesso |
| × in un punto rosso | Non riuscita: l'ultimo turno è finito con un errore |
| (nessuno) | Inattiva, fermata, o finita e vista |

Ogni stato ha la sua forma, così non hai mai bisogno del colore per distinguerli, e il suo tooltip e
il testo letto della riga lo nominano. Quando il puntatore è su una riga, **…** prende il posto del
punto: fai clic per il menu della riga (il tasto Menu o Shift+F10 aprono lo stesso menu dalla
tastiera). Quando una chat inizia ad aspettarti, la barra di stato dice *«titolo» ti sta
aspettando*.

**Sessione: Vai alla prossima che ti aspetta** (`Ctrl+Alt+W`) mostra la chat successiva che attende
una tua risposta, dopo quella selezionata. Quando rispondi alla richiesta di una chat e questa non
chiede altro, la chat successiva che ti aspetta viene avanti da sola; puoi disattivarlo in
**Impostazioni → Agente IA → Sessioni dell’ADE**. Da `Ctrl+1` a
`Ctrl+9` mostrano dalla prima alla nona chat dell'elenco così com'è visualizzato.

### Notifiche

L'ADE invia una notifica sul desktop quando una chat che esegue ti aspetta, finisce il suo turno o
non riesce. In **Impostazioni → Agente IA → Sessioni dell’ADE** ognuno dei tre casi ha la sua
scelta: **Mai**, **Quando non la sto guardando** (il predefinito: la finestra dell'ADE non è in
primo piano, o mostra un'altra chat; una chat su uno dei due lati della vista divisa conta come
mostrata) o **Sempre**.
Una chat eseguita da una finestra IDE notifica da quella finestra, come ha sempre fatto il pannello
Agente IA.

**Filtra sessioni** in cima cerca nei titoli, nelle cartelle e nei rami. Digitare una lettera
nell'elenco la manda al filtro. **Mostra archiviate** fa passare l'elenco alle tue chat archiviate.

### Aprire e riprendere

Selezionare una chat ne mostra la trascrizione ma non ne avvia mai l'agente. Una chat il cui agente
non è in esecuzione qui viene mostrata in sola lettura dal log della sua trascrizione, sotto una
riga con il suo titolo e un pulsante **Apri**. **Apri** (o Enter) la riprende, cosa che riavvia il
processo dell'agente; lo stesso fa inviarle un prompt dal campo del messaggio sotto di essa, e il
prompt viene inviato appena l'agente è tornato. La chat ripresa parte da ciò che mostrava il suo
log. Un agente che, mentre riprende, rimanda la vecchia conversazione mostra invece quella.

Ogni chat avviata nell'ADE scrive ciò che mostra la sua trascrizione in un log nella tua cartella di
Editora, `sessions/<id>.jsonl`, leggibile solo da te. Chiavi API, variabili d'ambiente con nomi da
segreto e formati noti di token vengono nascosti prima che venga scritto qualsiasi cosa. Eliminare
la chat ne elimina il log. Una chat di prima che Editora tenesse i log mostra solo il titolo e
**Apri**.

### Cercare nelle chat

**Trova nella trascrizione** (`Ctrl+F` nella trascrizione, il tasto di ricerca della tua mappatura,
o **Sessione → Piano e turno → Trova nella trascrizione…**)
apre la barra di ricerca sopra la trascrizione mostrata, anche quella di una chat chiusa: Enter e
Shift+Enter scorrono le corrispondenze, e la voce che ne contiene una viene portata in vista ed
evidenziata.

**Cerca nelle sessioni** (**Sessione → Cerca nelle sessioni…**) chiede delle parole e le trova nel
log di ogni chat, comprese quelle archiviate, senza avviare un agente. I punti trovati sono elencati
con la loro chat e le parole intorno; sceglierne uno mostra quella chat con la barra di ricerca
aperta su quelle parole.

**Agente: Chat successiva** e **Agente: Chat precedente** (`Ctrl+Shift+]` e
`Ctrl+Shift+[`) si spostano nell'elenco.

Finché una chat lavora, Editora impedisce al computer di andare in sospensione, così un turno lungo
non viene interrotto.

### Sessioni inattive

L'agente di una chat è un programma in esecuzione sul tuo computer, e diversi agenti insieme usano
molta memoria. Così, quando nessuno ha usato una chat per dieci minuti — nessun turno in corso,
nessuna scheda di permesso, piano o subagente in attesa, e la chat non è sullo schermo — Editora ne
ferma l'agente. La chat conserva la sua trascrizione e il suo posto nella barra laterale, e il suo
stato non cambia: una chat inattiva non è una chat non riuscita. La trascrizione dice che l'agente
è stato fermato.

Aprire la chat (**Apri**, o Enter nell'elenco) o inviarle un prompt la riprende. Mentre riprende, il
nome dell'agente sotto il campo del messaggio dice *ripresa…*, e così la barra di stato; un prompt
che hai inviato parte appena l'agente è tornato.

Editora tiene inoltre al massimo sei agenti in esecuzione contemporaneamente in una finestra ADE.
Quando ne parte un altro, la chat usata meno di recente che è inattiva e non è sullo schermo cede
per prima il suo agente. Una chat che lavora o che ti aspetta non viene mai fermata, quindi possono
esserne in esecuzione più di sei mentre sono occupate. L'Agente di Editora gira dentro Editora e non
conta.

### Due sessioni affiancate

**Sessione: Attiva/disattiva vista divisa** apre un secondo lato nella colonna centrale, accanto
alla chat che hai aperto. Ogni lato ha la sua trascrizione, il suo riquadro finale e il suo campo del
messaggio, così puoi guardare un agente lavorare mentre rispondi all'altro.

- Un lato ha il focus: una striscia sopra di esso mostra un punto pieno, dice *(attivo)* e ha il
  bordo superiore più spesso. La striscia dell'altro lato mostra un punto vuoto.
- Fare clic in un lato, o spostarci la tastiera, gli dà il focus.
- Selezionare una chat nella barra laterale la mostra sul lato attivo, e il pannello laterale segue
  la chat del lato attivo.
- Una chat compare su un solo lato: scegliere la chat mostrata dall'altro lato sposta invece lì il
  focus.
- `Alt+PgDn` e `Alt+PgUp` (`C-x o` e `C-x O` in Emacs) visitano entrambi i lati.
- **Sessione: Attiva/disattiva vista divisa** di nuovo chiude il lato che non ha il focus.

Ogni lato tiene spazio per la sua trascrizione e per il suo intero campo del messaggio, compresi
Invia e i chip del modello e della modalità: aprire la divisione restringe il pannello laterale e,
quando non basta (come alla dimensione predefinita della finestra), lo nasconde e lo dice. Il suo
pulsante nella striscia lo mostra di nuovo. Chiudere la divisione restituisce al pannello la sua
larghezza.

L'ADE ricorda la divisione, le chat su ogni lato e dove si trova il divisore, e si riapre con essi
la volta successiva. Con la divisione chiusa, si apre con la chat che avevi aperto.

### Rinominare, fissare, archiviare, eliminare

Fai clic destro su una chat, o usa il menu **Sessione**, che agisce sulla chat selezionata
nell'elenco:

| Azione | Comando | Nell'elenco |
| --- | --- | --- |
| Rinominare | **Sessione: Rinomina…** | F2 |
| Fissare o sbloccare | **Sessione: Fissa o sblocca** | |
| Segnare come letta, o come non letta per tornarci | **Sessione: Segna come letta o non letta** | |
| Archiviare: l'agente si ferma e la chat lascia l'elenco | **Sessione: Archivia** | Delete o Backspace |
| Riportare una chat archiviata | **Sessione: Archivia**, o **Ripristina** nel suo menu | |
| Eliminare dall'elenco, dopo aver chiesto | **Sessione: Elimina…** | Delete o Backspace su una chat archiviata |

L'archiviazione offre **Annulla** nella barra di stato. L'eliminazione non si può annullare; i file
di sessione dell'agente restano dove l'agente li tiene. Se la chat ha un worktree, archiviarla o
eliminarla chiede anche del worktree (vedi
[Rimuovere un worktree](#removing-a-worktree)).

## Worktree

Su un progetto in un repository Git, una nuova sessione lavora per impostazione predefinita in un
**worktree Git tutto suo**: un checkout separato del repository, su un nuovo ramo, così le modifiche
dell'agente restano lontane dalla tua copia di lavoro e dalle altre chat.

Nella finestra di dialogo Nuova sessione:

- **Worktree proprio** è l'interruttore. La prima sessione di un progetto lo ha attivo; dopo, parte
  come l'ha lasciato l'ultima sessione del progetto.
- **Nome del ramo** segue un prefisso fisso `agent/`. Lascialo vuoto e il ramo prende il nome dal
  primo prompt (`agent/fix-login`, poi `agent/fix-login-2` se quello è preso). Un nome che scrivi e
  che un ramo ha già viene rifiutato.
- **Ramo di base** (dopo **da**) è il punto da cui parte il ramo. Vuoto significa il ramo su cui è
  il tuo progetto; puoi scrivere un altro ramo o un commit.

La cartella del worktree viene creata **accanto al repository**, con il nome
`<repository>-agent-<name>`, lo stesso posto usato dalle
[chat in worktree](/docs/ai#chats-in-worktrees-of-their-own) dell'IDE. La chat è elencata sotto il
suo progetto, e la sua riga mostra il ramo. Il worktree è attendibile quando lo è il progetto.

Il worktree parte dall'ultimo commit. Se il tuo progetto ha modifiche non registrate, la prima riga
della chat dice quante il worktree non ne ha e dove restano.

Se il worktree non può essere creato (la base non è un ramo o un commit, il repository non ha ancora
commit, il nome è preso, o Git non riesce), la barra di stato dice perché, in rosso, e non parte
nulla finché non scegli **Avvia senza worktree**, che avvia la stessa chat nella cartella del
progetto.

Disattiva **Worktree proprio** perché l'agente lavori direttamente nella cartella del progetto.

### Rimuovere un worktree

Quando archivi o elimini una chat che ha un worktree, Editora controlla cosa contiene il worktree e
chiede. **Annulla** è sempre la scelta predefinita.

- **Niente da perdere** (nessuna modifica non registrata, nessun commit solo sul suo ramo):
  **Rimuovi worktree** rimuove la cartella e il suo ramo.
- **Contiene lavoro**: la domanda nomina la cartella e il ramo e dice cosa andrebbe perso: modifiche
  non registrate, commit che nessun remote ha, o entrambi. **Elimina worktree** rimuove la cartella
  e, con essa, le modifiche non registrate. Un ramo con commit propri viene sempre conservato.

In ogni caso, la domanda nomina anche i file ignorati del worktree (come
`.env`), perché se ne vanno con la cartella.

Rispondi di no e il worktree resta. L'annullamento di un'archiviazione riporta la chat, e conserva
il worktree se annulli prima di rispondere; un worktree già rimosso a quel punto resta rimosso.
Prima che se ne vada, Editora conserva lo stato del worktree, e riaprire la chat ricrea il worktree
da esso. Se nel frattempo il suo ramo è andato avanti, il worktree torna dov'era, su un HEAD
staccato, e la barra di stato offre di estrarre il ramo.

Quando la cartella del progetto non è ancora attendibile, la prima chat in un worktree chiede una
volta se rendere attendibili il progetto e i worktree dei suoi agenti; i worktree creati dopo non
chiedono nulla.

### L'intestazione della sessione

Una riga sopra la trascrizione dice dove lavora la chat:

- **In un worktree**: il progetto, il ramo di base → il ramo del worktree, e **+N −M**, le righe
  aggiunte e rimosse rispetto alla base, comprese le modifiche non registrate. I numeri seguono le
  modifiche dell'agente, un attimo dopo che si sono assestate.
- **Nella cartella del progetto**: il progetto e il suo ramo.

Fai clic sul ramo per aprire quella cartella in una finestra IDE. **Rivedi** mostra le modifiche
della chat nel [pannello Diff](#diff). Il menu **Ramo** contiene i modi per riportare indietro il
lavoro e il passaggio, descritti sotto. Quando la chat ha una pull request, il suo
[banner](#pr) sta subito sotto questa riga.

Dopo uno squash o un cherry-pick, i numeri contano solo ciò che è cambiato da allora: il lavoro
compresso è già nella base. Un comando che non può agire in quel momento è in grigio nei menu e
nella palette, e il suo tooltip dice perché. Quando la riga è stretta, come nella vista divisa, il
ramo e il menu **Ramo** restano; il resto fa spazio, e **Rivedi** passa nel menu.

### Riportare indietro il lavoro

Su una chat in un worktree, il menu **Ramo** (e i comandi **Sessione** con gli stessi nomi) riporta
il lavoro sul ramo di base:

- **Merge nella base…** aggiunge un commit di merge, o un unico commit **compresso**. La domanda
  offre entrambi e propone quello che hai scelto l'ultima volta per il progetto.
- **Cherry-pick sulla base…** copia i commit del ramo sulla base uno per uno, mantenendone gli
  autori.
- **Push del ramo…** fa il push del ramo sul suo remote, impostandone l'upstream la prima volta,
  come fa il push dell'IDE.

Ognuno chiede prima, e la domanda elenca i commit, i file che cambiano, e dove è estratto il ramo di
base: da nessuna parte, in una cartella pulita, o in una cartella con modifiche non registrate ad
altri file, che restano come sono. Le modifiche non registrate nel worktree vengono prima registrate
con un commit sul suo ramo; la domanda lo dice, e **Push del ramo…** le nomina. Nessuno di questi
viene eseguito mentre è in corso il turno dell'agente, e se il worktree cambia mentre la domanda è
aperta, non arriva nulla: guarda di nuovo ed eseguilo di nuovo.

Niente resta mai a metà merge. Se il merge o un commit andrebbero in conflitto, o la cartella in cui
è estratta la base ha modifiche non registrate agli stessi file, Editora dice perché e non cambia
nulla: fai prima il merge della base nel ramo (o chiedilo all'agente), o registra lì quelle
modifiche con un commit.

Dopo un merge, l'intestazione dice **Merge eseguito in** seguito dalla base, e la barra di stato
offre **Archivia e rimuovi worktree…**.

### Il passaggio

Una chat può spostarsi tra la cartella del progetto e un worktree, in entrambe le direzioni, e
continuare lì con la stessa conversazione:

- **Passa a un worktree…**, su una chat nella cartella del progetto, crea un worktree e ci porta le
  modifiche non registrate del progetto. La cartella del progetto resta pulita.
- **Passa alla cartella del progetto…**, su una chat in un worktree, riporta i commit e le
  modifiche del worktree nella cartella del progetto come modifiche non registrate, perché tu le
  riveda e ne faccia il commit. La cartella del progetto deve essere pulita, e le modifiche non
  devono entrare in conflitto con essa; altrimenti non si sposta nulla e la barra di stato dice
  perché. Il worktree resta finché non lo rimuovi.

Una chat si sposta solo tra un turno e l'altro, e solo quando nessuna finestra IDE ha file non
salvati nella cartella che lascia. Una chat con un agente diverso dall'Agente di Editora può
spostarsi solo prima del suo primo prompt: questi agenti tengono la loro sessione nella cartella in
cui sono partiti.

## Il campo del messaggio

Il riquadro del prompt sotto la trascrizione:

| Tasto | Cosa fa |
| --- | --- |
| Enter | Invia il prompt (**Invia**); mentre un turno è in corso, lo mette in coda |
| Shift+Enter | Una nuova riga |
| Esc | Ferma il turno in corso (**Ferma**) |
| `@` | Menziona un file, un simbolo o le modifiche Git |
| `/` | I comandi propri dell'agente |
| ↑ / ↓ | I tuoi prompt precedenti in questa chat (in un campo vuoto) |

`Ctrl+Shift+J` (**Agente: Vai alla chat**) porta il focus nel campo del messaggio da qualsiasi punto
della finestra. Quando la chat è eseguita in una finestra IDE, il campo del messaggio lo dice, e ciò
che invii va all'agente di quella finestra.

Quando la riga sotto il riquadro del prompt è corta, per esempio con un pannello laterale aperto o
in un lato della vista divisa, **📎 Allega file** mostra solo la sua graffetta. Quando c'è ancora
meno spazio, il nome dell'agente viene nascosto; la riga della chat nella barra laterale nomina
comunque il suo agente. I selettori di modello e modalità e **Invia** restano interi.

### Menzioni, allegati e comandi

Come nel pannello dell'agente dell'IDE:

- Scrivi `@` per menzionare uno dei file o dei simboli della cartella della chat, o le sue modifiche
  Git; l'agente riceve ciò che menzioni insieme al prompt. Il primo `@` in una cartella la legge,
  quindi una cartella grande richiede un momento.
- Fai clic su 📎, incolla file o un'immagine, o trascina file sul campo per allegarli.
  Ognuno compare come chip sopra il campo; × o Backspace in un campo vuoto lo toglie. Il prompt
  nella trascrizione dice cosa è stato inviato con esso.
- Scrivi `/` per i comandi propri dell'agente (il `/compact` di Claude Code, per esempio).
- ↑ in un campo vuoto riporta i tuoi prompt precedenti in questa chat.

### La coda

Invia mentre l'agente lavora e il prompt aspetta in una coda sopra il campo; parte quando il turno
finisce, uno alla volta, in ordine. Ogni prompt in coda ha **Invia ora** (ferma il turno e invia
prima questo), **Modifica** (torna nel campo) e **Rimuovi**. Se l'agente si è fermato, la coda
aspetta te: **Invia ora** rimette il prompt nel campo e riavvia l'agente, e Enter lo invia.

### Contesto e utilizzo

Accanto a **Invia**, un indicatore mostra quanta parte della finestra di contesto dell'agente usa la
chat, in ambra dall'80 % e in rosso dal 95 %; il suo tooltip riporta i token e quanto è costata la
sessione, quando l'agente lo dice.

### Modalità e modello

Accanto a **Invia**, due chip mostrano il **modello** e la **modalità** della sessione. La modalità
dice fin dove l'agente può spingersi senza chiedere: per Claude Code, **Chiedi** chiede prima di
ogni modifica e comando, **Modifica** cambia i file senza chiedere, **Piano** si limita a guardare e
pianificare, e **Auto** decide da sé ogni permesso. Altri agenti elencano le proprie modalità e i
propri modelli. Fai clic su un chip, o raggiungilo con Tab e premi Space, per sceglierne un altro; il
chip si aggiorna quando l'agente cambia da solo (dopo che approvi un piano, per esempio).

- **Scegli modalità** (`Ctrl+Alt+.`, `⌥⌘.` su Mac) e **Scegli modello** aprono le stesse scelte in
  un selettore; **Modalità successiva** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) passa alla modalità
  successiva, come fa Shift+Tab in Claude Code. Sono in **Sessione → Modalità e modello**.
  Shift+Tab di per sé continua a spostare il focus indietro.
- Una modalità che salta le richieste di approvazione (Auto, bypass) è in ambra con ⚠: l'agente
  agisce senza chiederti nulla.
- Quando l'agente offre un livello di ragionamento, un terzo chip, **impegno**, lo sceglie.
- Una modalità o un modello che l'agente usa ma non elenca viene mostrato come proprio dell'agente.
- Ogni sessione conserva la propria modalità e il proprio modello, su entrambi i lati della vista
  divisa, e anche dopo che esci e riavvii Editora.
- Una sessione il cui agente è a riposo ([inattiva](#idle-sessions)) offre ancora ciò che il suo
  agente ha offerto l'ultima volta; la tua scelta si applica quando l'agente torna, prima che gli
  arrivi il tuo prossimo prompt.
- Quando non c'è niente da scegliere (l'agente non offre modalità, o non è ancora stato eseguito ed
  Editora non ne sa nulla), il chip è in grigio e il suo tooltip dice perché.

Nella trascrizione, Page Up e Page Down scorrono, e `Ctrl+Home` e
`Ctrl+End` (`⌘` su Mac) vanno all'inizio e alla fine. Scorrere verso l'alto impedisce alla
trascrizione di seguire il nuovo testo; tornare alla fine, o inviare un prompt, la fa ripartire.

Il codice nella trascrizione usa i colori di sintassi del tema del tuo editor: le righe che mostra
una scheda Write o Edit (nel linguaggio del file, anche le righe rimosse, ognuna ancora segnata
`+` o `-`), un blocco di codice in una risposta (secondo il suo tag di linguaggio; uno senza tag solo
quando è chiaramente JSON, XML o HTML), e l'output di uno strumento quando è JSON, XML o HTML. Tutto
il resto resta semplice, e così un blocco molto lungo finché non è completo.

Mentre un turno è in corso, l'elenco attuale delle attività dell'agente è fissato sopra la
trascrizione (*Attività · 2 di 4*), e si comprime in una riga quando il turno finisce.

Quando l'agente ha un piano da farti approvare, la trascrizione lo mostra in un'unica
**scheda del piano**: il piano stesso (le prime 20 righe, con **Mostra tutto il piano** per uno più
lungo), poi **Implementa**, **Approva soltanto**, **Rifiuta** e **Apri il piano**. Un agente che
chiede con parole sue, come fa Claude Code, ha quelle risposte sotto **Altro**. Un piano scritto in
modalità piano è la risposta appena sopra la scheda. Una volta che rispondi, i pulsanti spariscono e
la scheda dice che cosa è stato del piano (*l’agente lo realizza*, *il tuo prossimo prompt avvia il
lavoro*, *Piano rifiutato*); il piano resta lì da rileggere. Il piano aspetta finché non rispondi,
anche mentre guardi un'altra chat, e l'agente nel frattempo non viene fermato. Anche scegliere
un'altra modalità nel campo del messaggio conta come risposta. Ogni turno che ha cambiato file
finisce con un riepilogo: **Tieni tutto** segna ogni file come rivisto, **Rivedi** apre il pannello
[Diff](#diff) su quel turno, **Annulla** rimette a posto i file del turno (dopo aver chiesto, e
nominando i turni successivi che hanno cambiato gli stessi file: un file aperto riceve una modifica
annullabile, un file chiuso viene scritto su disco dopo averne conservato una copia nella Cronologia
locale), e **Salva tutto** salva i file che una finestra IDE ha aperti con modifiche non salvate.

### Riavvolgere fino a un prompt

Punta uno dei tuoi prompt nella trascrizione e premi il suo pulsante **↶**, o fai clic destro e
scegli **Riavvolgi fin qui…**, per annullare ciò che l'agente ha fatto da quel prompt in poi. Dalla
tastiera, premi il tasto Menu o Shift+F10 nella trascrizione: apre quel menu per il prompt più
recente sullo schermo, o per la scheda su cui ti sei spostato con `Alt+↑` e `Alt+↓`.
**Sessione ▸ Riavvolgi fin qui…** fa lo stesso per qualsiasi prompt: elenca i prompt che puoi
ancora riavvolgere, dal più recente, perché tu ne scelga uno.

- I file che il turno di quel prompt e ogni turno successivo hanno cambiato tornano com'erano prima
  di quel turno. I file che l'agente non ha cambiato non vengono toccati.
- Prima una domanda elenca ogni file, nominato a partire dalla cartella della chat, e cosa gli
  succede. Non cambia nulla finché non scegli **Riavvolgi e modifica**.
- Un file che hai modificato dopo che l'agente lo ha lasciato torna alla sua copia della Cronologia
  locale di prima di quel turno, e la domanda dice che le tue modifiche successive vengono
  sostituite. Un file creato dall'agente resta lì, da eliminare a cura tua.
- Un file aperto viene ripristinato con una sola modifica che puoi annullare. Un file chiuso riceve
  prima una copia nella Cronologia locale.
- I prompt riavvolti vengono segnati **↶ Riavvolto**, e il primo torna nel campo del messaggio, così
  puoi modificarlo e inviarlo di nuovo.
- Se alcuni file non possono essere ripristinati (uno in cui hai scritto nel frattempo), la
  trascrizione dice quali, e i prompt non vengono segnati: esegui di nuovo **Riavvolgi fin qui…**
  per il resto.

L'agente non dimentica quei turni: gli agenti non hanno modo di ritirarli. Il tuo prossimo prompt
gli dice quali file sono stati ripristinati, e quella nota compare sotto il prompt. Mentre un turno
è in corso, il riavvolgimento aspetta: ferma prima il turno, o lascialo finire.

### I pulsanti del riepilogo

Quando un turno finisce, una scheda di riepilogo chiude la trascrizione: se il turno è finito, le
sue attività e i file che ha cambiato. Quando il turno ha cambiato file, ha anche **Rivedi** e
**Annulla**. Il prompt successivo toglie la scheda.

Ogni pulsante della scheda del piano e della scheda di riepilogo è anche un comando nella palette
dei comandi e nel menu **Sessione**: **Implementa il piano**, **Approva soltanto il piano**,
**Rifiuta il piano…**, **Apri il piano**, **Rivedi l’ultimo turno**, **Annulla l’ultimo turno…** e
**Riprova il turno non riuscito**. La palette ha anche **Premi il primo pulsante del riepilogo** e
**Premi il secondo pulsante del riepilogo**. Non hanno tasti propri; puoi assegnarne alcuni nella
tua [mappatura tasti](/docs/keymaps). Finché una scheda non è mostrata, i suoi comandi sono in
grigio e dicono perché.

Un agente può invece offrire una domanda e fino a due pulsanti propri. Lo fa terminando la risposta
con un commento che la trascrizione non mostra:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Un pulsante **reply** invia il suo testo come tuo prossimo prompt. Un pulsante **command** mostra
soltanto uno dei pannelli laterali: Diff (`tool.adeDiff`), PR (`tool.adePr`),
Esegui (`tool.adeRunTest`), Piano, Attività, Terminale, File o Problemi. Il riquadro mostra
qualsiasi altro comando come testo semplice e non lo esegue mai. Per avere questi pulsanti,
chiedili al tuo agente nel file `AGENTS.md` o `CLAUDE.md` del progetto.

## Approvazioni

Quando l'agente vuole eseguire un comando, cambiare un file o usare uno strumento che richiede un
permesso, la chat mostra **!** e la trascrizione mostra la stessa scheda di permesso del pannello
dell'IDE. Quando chiede uno dei subagenti dell'agente (lo strumento
`Agent` di Claude Code, per esempio), la scheda inizia con il suo nome: *Subagente «Controlla i
test»: Esegui mvn test*. Scegli quanto dura la risposta:

- **Consenti una volta**: solo questa richiesta.
- **Consenti per questa sessione**: finché non termina la sessione dell'agente di questa chat (il
  suo agente esce, archivi la chat o chiudi la finestra). Le altre chat chiedono comunque.
- **Consenti sempre in questo progetto**: per ogni chat di questo progetto, nell'ADE come nelle
  finestre IDE.

Per un comando, una risposta ricordata copre il programma e il suo sottocomando
(consentire `git status` non consente `git push`); la scheda dice cosa copre. Rifiuta, o Esc sulla
scheda, nega questa volta. **Rifiuta con un motivo…** apre un campo: ciò che scrivi va all'agente
come tuo prossimo prompt, dopo che la richiesta è stata negata. Una scheda a cui hai risposto si
comprime in una riga che dice cosa è stato chiesto e come hai risposto. Le regole della scheda sono
le stesse dell'IDE: vedi la pagina [Agente IA](/docs/ai#ai-agent).

**Agente: Consenti** (`Ctrl+Alt+Y`), **Agente: Consenti per questa sessione**
(`Ctrl+Alt+Shift+Y`) e **Agente: Rifiuta** (`Ctrl+Alt+X`) rispondono alla richiesta in attesa più
vecchia della chat aperta, nell'ADE come in una finestra IDE. Una richiesta a cui si risponde in una
finestra compare come risposta nell'altra.

Per ritirare una risposta «Sempre», apri **Impostazioni → Agente IA → Richieste sempre consentite**
(da una finestra IDE) e fai **Rimuovi**; l'agente chiede di nuovo.

## Pannelli laterali

La striscia sul bordo destro della finestra ha un pulsante per pannello. Premine uno per mostrare
quel pannello e spostarti dentro; premilo di nuovo per nascondere la colonna e tornare alla
trascrizione. **Finestra → Pannelli laterali** e la palette dei comandi (**Pannello laterale:
Diff**, **Pannello laterale: Piano**, …) fanno lo stesso. I pannelli seguono la chat aperta nella
trascrizione; i pannelli delle cartelle seguono la cartella in cui lavora (il suo worktree,
altrimenti il suo progetto).

Un pannello nascosto non lavora, quindi avere molte chat non costa nulla in più nei pannelli che non
stai guardando. Shift+F10 o il tasto Menu aprono il menu di una riga in ogni pannello.

### Piano

Il piano attuale della chat aperta: *2 di 5 completate* con una barra di avanzamento, poi una riga
per attività con ☐ da fare, ◐ in corso o ☑ completata, e la priorità dell'agente (Alta, Media, Bassa)
quando l'ha inviata. Un nuovo prompt lo svuota finché l'agente non invia il piano di quel turno.
**Piano: Copia attività** (anche con la tua combinazione per Copia) e **Piano: Copia piano** copiano
come elenco di controllo Markdown.

Sopra le attività mostra il piano che attende la tua risposta e, dopo che lo approvi, il piano
approvato (*Piano approvato, turno 3*) mentre l'agente lo realizza. Un'attività che hai selezionato
resta selezionata mentre l'agente aggiorna il piano, e un commento che hai iniziato a scrivere ti
aspetta quando torni a quella chat.

### Attività

Ogni elenco di attività che l'agente ha inviato in questa sessione, dal più recente: quando è
arrivato, fin dove è arrivato (◐ **In corso**, ☑ **Finita**, ◌ **Interrotta** con attività rimaste),
*N di M completate*, e le sue prime attività. **Attività: Copia elenco di attività** copia quello
selezionato.

### Diff

Ciò che la chat aperta ha cambiato, file per file e blocco per blocco. Il riquadro in alto sceglie
cosa confrontare:

- **il ramo** (per primo, per una chat in un worktree): il worktree rispetto al punto in cui il suo
  ramo ha lasciato la base, con le modifiche registrate e non registrate, compresi i file nuovi;
- **Modifiche dell’agente non ancora tenute**: ciò che l'agente ha scritto e che non hai tenuto;
- **un turno**: ciò che quel turno ha scritto. **Rivedi** nel riepilogo di un turno apre questo.

Ogni file mostra i suoi conteggi `+N −M` e quali turni lo hanno scritto; ogni blocco mostra le sue
righe, nei colori di sintassi del file.

![Il pannello Diff accanto a una chat finita: agent/shelf-trim rispetto a master, 2 file, 3 blocchi, 1 tenuto; il blocco tenuto alla riga 23 di Shelf.java è compresso sulla sua intestazione, e i blocchi alla riga 64 di Shelf.java e alla riga 43 di ShelfTest.java mostrano le righe rimosse e aggiunte](/screenshots/docs/ade-diff-pane.png "Il ramo di una chat in un worktree rispetto alla sua base, con un blocco tenuto.")

#### Tieni e Annulla

- **Tieni** (`K`) su un blocco dell'agente lo segna come rivisto: lascia l'elenco, e gli altri
  blocchi del file restano. Tieni non cambia nessun file.
- **Tieni** su un blocco del ramo lo comprime come tenuto, finché la finestra è aperta: un aiuto
  alla lettura, non una modifica Git. `K` di nuovo lo riapre.
- **Annulla** (`U`) rimette nel file le vecchie righe del blocco: una modifica annullabile in un
  buffer aperto, o una scrittura con prima una copia nella Cronologia locale per un file chiuso. La
  barra di stato offre **Annulla** per riportare il blocco. Se il file è cambiato da quando il
  pannello lo ha letto, non cambia nulla e la barra di stato lo dice.

Dopo Tieni o Annulla viene selezionato il blocco successivo, così `K K K` percorre l'elenco.

**Segna come rivisto** (`R`) su un file ne comprime i blocchi in ogni ambito finché il suo testo non
cambia di nuovo; la chat se lo ricorda. **Invia commenti** (`S`) invia all'agente, in un unico
prompt, ogni commento di revisione aperto sui file della chat, raggruppati per file e riga.

| Tasto | Cosa fa |
| --- | --- |
| K | Tiene il blocco (su un blocco del ramo tenuto: smette di tenerlo) |
| U | Annulla il blocco |
| Alt+↓ / Alt+↑ | Blocco successivo / precedente, ricominciando dall'altro capo agli estremi |
| Enter | Apre nell'IDE la prima riga modificata del blocco (su una riga di file: il file) |

Le stesse azioni sono **Diff: Tieni blocco**, **Diff: Annulla blocco**, **Diff: Blocco
successivo**, **Diff: Blocco precedente**, **Diff: Apri nell’IDE** e **Diff: Aggiorna**.

### Terminale

Un terminale nella cartella della chat: il terminale stesso dell'IDE, con le sue schede, **+**
per un'altra shell, la ricerca, i link e le impostazioni. Ogni cartella conserva il suo terminale
finché una chat ci lavora, così passando a un'altra chat e tornando trovi la tua shell come l'avevi
lasciata; le shell terminano quando nessuna chat lavora più in quella cartella, o quando la finestra
si chiude. Quando un programma è ancora in esecuzione in una di esse, Editora chiede prima di
chiudere la finestra, uscire, o archiviare o eliminare l'ultima chat in quella cartella, come fa per
i terminali dell'IDE (Impostazioni → Terminale → **Chiedi prima di chiudere un terminale che sta
eseguendo un programma**). Una cartella su un'altra macchina (SSH, WSL, un container) ottiene lì la
sua shell. `Alt+PgDn` o `Shift+Esc` escono dal terminale. I tasti propri dell'ADE funzionano anche
mentre il terminale ha la tastiera: i pannelli laterali, i comandi della sessione, le risposte del
piano e della scheda di permesso, e **Attiva/disattiva vista divisa**. Per riservarne uno alla
shell, aggiungilo con un `-` davanti in Impostazioni → Terminale → **Comandi che raggiungono
Editora** (`-ade.toggleSplit`, o un gruppo intero: `-ade.*`). **Apri nell’IDE** mostra il
Terminale della finestra IDE su quella cartella.

### File

Un albero in sola lettura della cartella sopra un visualizzatore in sola lettura del file
selezionato. I file che l'agente ha cambiato in questa chat sono segnati con ✎, e le cartelle che ne
contengono uno con •. Dopo **Riavvolgi fin qui**, un file cambiato solo dai turni riavvolti perde il
segno. Enter o un doppio clic apre un file nell'IDE (alla riga del cursore del visualizzatore quando
questo mostra quel file).
**File: Rileggi** rilegge l'albero e il visualizzatore. `.git` è escluso.

### Esegui

**In esecuzione**, in cima, elenca le app in esecuzione dalla cartella della chat: un server che
l'agente ha avviato dalla sua shell (`./mvnw spring-boot:run &`), un programma che una finestra IDE
esegue lì, e qualsiasi altra cosa in ascolto su una porta con la cartella di lavoro nella cartella
della chat. Ogni riga ha un nome breve (*Spring Boot · DemoApplication*, *node server.js*), le sue
porte, e da dove viene: *avviata dall’agente*, *dall’IDE* o *fuori dall’ADE*. L'elenco si aggiorna
ogni pochi secondi mentre il pannello è visibile, e si ferma quando lo nascondi.

- **Apri** apre `http://localhost:<port>` nel tuo browser.
- **Log** mostra l'output dell'app: la finestra Esecuzione di un'esecuzione dell'IDE, o il file a
  cui il comando dell'agente l'ha mandato (`> app.log`, `| tee app.log`). Senza nessuno dei due, non
  c'è un pulsante Log.
- **Arresta** termina l'app. Un'esecuzione dell'IDE si ferma come farebbe il suo pulsante Arresta.
  Qualsiasi altro processo viene fermato solo dopo che dici di sì; ha qualche secondo per chiudersi
  in modo pulito, poi viene terminato. Editora non ferma mai il processo di un altro utente.

Tab si sposta tra i pulsanti di una riga, Enter su una riga la apre, e Shift+F10 o il tasto Menu ne
aprono il menu. I comandi sono **Esegui: Apri l’app nel browser**, **Esegui: Mostra il log
dell’app** e **Esegui: Arresta l’app**.

Su Windows, Editora non può leggere la cartella di lavoro di un altro programma, quindi elenca un
programma solo quando la sua riga di comando nomina la cartella
(`java -jar C:\work\app\target\app.jar`); uno avviato con un percorso relativo sfugge.

Sotto, l'ultima esecuzione di test nella cartella, in diretta: ◐ In corso, ✔ Superati o ✖ Falliti
con i conteggi, poi una riga per test, prima i falliti, e l'errore del test selezionato sotto
l'elenco. Sono le esecuzioni che l'agente avvia senza una finestra IDE sulla cartella. Quando una
finestra IDE ha la cartella aperta, le esecuzioni dell'agente vanno invece nei Risultati dei test di
quella finestra, e il pannello lo dice. Enter apre il sorgente di un test nell'IDE.

### Problemi

Ciò che i language server segnalano sui file che questa chat ha cambiato, prima gli errori:
*Errori 0, avvisi 1, altri 0, nei file modificati da questa chat (1)*. Enter o un doppio clic apre la
riga nell'IDE. Quando una finestra IDE ha la cartella aperta, la sua finestra Problemi ha il
resoconto, e il pannello lo dice.

### PR

La pull request della chat, letta tramite `gh` (GitHub) o `glab` (GitLab) come fanno le finestre
strumenti GitHub e GitLab dell'IDE.

- **Ancora nessuna pull request:** il ramo della chat rispetto alla sua base (*agent/fix → main:
  avanti 3, indietro 1*), se è stato inviato con push, e **Apri PR…**.
- **Una pull request:** il suo titolo, lo stato e i check, l'elenco dei check (✓ superato,
  ✗ fallito, ○ in attesa) e i commenti di revisione, prima quelli non risolti. Enter o un doppio
  clic su un commento apre il suo file alla sua riga nell'IDE. Fai clic destro su un commento o un
  check per aprirlo o copiarlo. **Apri nell’IDE** apre la pull request nella vista di revisione
  dell'IDE.

**Apri PR…** (anche **Sessione: Apri PR…** nella palette dei comandi) prepara il titolo e la
descrizione dal titolo della chat e dal suo ultimo riepilogo. Puoi modificarli entrambi. Non viene
fatto alcun push finché non confermi. Poi fa il push del ramo, apre la pull request verso la base, e
la chat la ricorda. Quando manca qualcosa (nessun remote, `gh` non installato, accesso non
effettuato, niente da proporre), dice cosa.

Quando una chat ha una pull request, un banner sottile sopra la trascrizione ne mostra lo stato e i
check. **Correggi i check** compare quando un check è fallito. Mette nel campo del messaggio un testo
che nomina i check falliti, con la fine del loro log, perché tu lo legga, lo modifichi e lo invii.
Non lo invia mai. La pull request viene riletta solo mentre la finestra dell'ADE ha il focus e la
chat è mostrata, sempre meno spesso quanto più a lungo non cambia nulla.

Quando la pull request viene unita, la chat viene archiviata, con Annulla nella riga dei messaggi.
Il suo worktree resta finché non lo rimuovi.

### Git

Il repository in cui lavora la sessione (il suo worktree, altrimenti il suo
progetto), in sola lettura. In alto: il branch (*Sul branch feature/login* o *HEAD
scollegato su 1a2b3c4*), quanto dista dal branch che segue (*2 commit da inviare a
origin/feature/login*, *Allineato con origin/main*, *Non segue nessun branch remoto:
non ancora inviato*), un merge, rebase, cherry-pick, revert o bisect in corso, e
cosa non è committato (*In stage: 2 · Modificati: 3 · Non tracciati: 1*, prima i
conflitti). Quando la cartella della sessione è più in profondità in un repository,
il pannello ne nomina anche la cartella principale.

Sotto, una sezione per ogni parte del repository, ciascuna chiusa o aperta come la
lasci:

- **Non committato**: ogni file con il suo stato come lettera (M, A, D, R, ? se non
  tracciato, U per un conflitto, prima i conflitti) e a parole.
- **Commit recenti**: gli ultimi 20, ciascuno con hash breve, autore e data.
- **Branch**: i branch locali, quello corrente per primo e segnato con ●, ciascuno
  con quanto dista dal suo branch remoto (↑ da inviare, ↓ da ricevere), oppure *non
  esiste più*.
- **Remoti**, **Stash**, **Alberi di lavoro** (quando il repository ne ha più di
  uno; quello della sessione è segnato con ●) e i **Tag** più recenti.

Una sezione vuota non viene mostrata. Invio o un doppio clic apre un file nell’IDE,
e la pagina di un remoto (GitHub, GitLab, …) nel browser; su un commit o un branch
mostra il Git Log dell’IDE. **Mostra nell’IDE** fa lo stesso. Copia (il menu della
riga o la tua scorciatoia per copiare) copia il percorso di un file, l’hash completo
di un commit, il nome di un branch o l’URL di un remoto.

Il pannello rilegge il repository quando finisce il turno dell’agente, quando
finisce un comando o una modifica dell’agente, quando torni alla finestra dopo aver
usato Git altrove, e con il suo pulsante ↻ (**Pannello Git: Rileggi**). Per fare
commit, inviare o aprire una pull request, usa l’intestazione della sessione o il
pannello PR.

## Riferimento della tastiera

L'ADE usa la tua [mappatura tasti](/docs/keymaps). Le combinazioni qui sotto sono quelle della
mappatura CUA (Ctrl diventa ⌘ su Mac) e della mappatura Emacs; le mappature IntelliJ IDEA, VS Code e
Sublime Text coincidono con CUA salvo dove indicato.

| Azione | Comando | CUA | Mac | Emacs |
| --- | --- | --- | --- | --- |
| Aprire l'ADE / Mostrare la finestra IDE | `window.openAde` | `Ctrl+Alt+A` | `⌥⌘A` | `C-x 5 a` |
| Nuova sessione | `agent.newSession` | `Ctrl+Shift+N` o `Ctrl+Shift+U` (IntelliJ IDEA: `Ctrl+Alt+J`) | `⇧⌘U` | `C-S-n` o `C-S-u` |
| Portare il focus sul campo del messaggio | `agent.focusChat` | `Ctrl+Shift+J` | `⇧⌘J` | `C-S-j` |
| Mostrare o nascondere la barra laterale | `agent.toggleChats` | `Ctrl+Shift+.` | `⇧⌘.` | `C-S-.` |
| Chat precedente / successiva | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Regione successiva / precedente | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Palette dei comandi | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Tutti i tasti, in un elenco | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Prossima chat che ti aspetta | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Dalla prima alla nona chat dell'elenco | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
| Pannello Diff, Piano, Terminale, File, Esegui, Problemi, PR, Anteprima, Cronologia, Git | `tool.adeDiff` … `tool.adeGit` | `Ctrl+Alt+1` … `9`, `0` | `⌥⌘1` … `9`, `0` | `C-M-1` … `9`, `0` |
| Consentire una volta | `agent.permission.allow` | `Ctrl+Alt+Y` | `⌥⌘Y` | `C-M-y` |
| Consentire per questa sessione | `agent.permission.allowAlways` | `Ctrl+Alt+Shift+Y` | `⌥⇧⌘Y` | `C-M-S-y` |
| Rifiutare | `agent.permission.reject` | `Ctrl+Alt+X` | `⌥⌘X` | `C-M-x` |
| Segnare come letta o non letta | `ade.toggleUnread` | `Ctrl+Alt+U` | `⌥⌘U` | `C-M-u` |
| Fissare o sbloccare | `ade.togglePin` | `Ctrl+Alt+Shift+P` | `⌥⇧⌘P` | `C-M-S-p` |
| Archiviare | `ade.archiveSession` | `Ctrl+Alt+Shift+A` | `⌥⇧⌘A` | `C-M-S-a` |
| Aprire o chiudere la vista divisa | `ade.toggleSplit` | `Ctrl+Alt+\` | `⌥⌘\` | `C-M-\` |
| Scegliere la modalità | `agent.selectMode` | `Ctrl+Alt+.` | `⌥⌘.` | `C-M-.` |
| Modalità successiva | `ade.cycleMode` | `Ctrl+Alt+Shift+M` | `⌥⇧⌘M` | `C-M-S-m` |

Nella mappatura Sublime Text su Linux e Windows, chat precedente e successiva sono
`Ctrl+Alt+Shift+[` e `]`. La palette della mappatura IntelliJ IDEA è
`Ctrl+Shift+A`, e quella di VS Code si apre anche con F1. Nella mappatura IntelliJ IDEA su
Mac, da `⌘1` a `⌘9` restano le sue finestre strumenti, quindi le chat sono da `⌃1` a `⌃9`.

Nell'ADE, il tasto che attiva o disattiva un commento nell'editor (`Ctrl+/`, o `M-;`
in Emacs) elenca invece ogni tasto della finestra: la palette dei comandi, che mostra solo i comandi
che hanno un tasto. Questi tasti non fanno nulla in una finestra IDE, dove il comando non c'è: il
tasto passa a ciò che ha il focus.
**Agente: Ferma** non ha una combinazione propria; Esc nel campo del messaggio ferma il turno.

Tasti dentro un elenco o un campo con il focus:

| Dove | Tasti |
| --- | --- |
| Elenco delle sessioni | Enter apre, F2 rinomina, Delete o Backspace archivia (elimina una chat archiviata), ↑ ↓ saltano le intestazioni, scrivere va al filtro, Shift+F10 o il tasto Menu apre il menu della riga |
| Campo del messaggio | Enter invia (mette in coda mentre un turno è in corso), Shift+Enter aggiunge una riga, Esc ferma, `@` menzioni, `/` comandi, ↑ ↓ prompt precedenti |
| Pannello Diff | K tiene, U annulla, Alt+↓ / Alt+↑ blocco successivo / precedente, Enter apre nell'IDE |
| Trascrizione | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter o Space apre una chiamata a uno strumento; Alt+↑ / Alt+↓ passano alla scheda precedente / successiva, il tasto Menu apre il suo menu, Esc la lascia; Ctrl+F (la ricerca della tua mappatura) cerca al suo interno |
| Scheda di permesso | ↑ ↓ scelgono, Enter risponde, Esc nega |
| Finestra di dialogo Nuova sessione | Space o Enter commuta l'interruttore **Worktree proprio** |

## Cosa richiede una finestra IDE

L'ADE serve a eseguire e rivedere agenti. Per queste cose, usa una finestra IDE
(**Mostra finestra IDE**):

- **Modificare i file di persona.** Il pannello File e il pannello Diff si limitano a leggere e a
  tenere o annullare; ogni **Apri nell’IDE** porta a una finestra IDE.
- **Impostazioni**, comprese le mappature tasti e le richieste sempre consentite.
- **Gli strumenti dell'agente che richiedono una finestra.** Una chat senza una finestra IDE sulla
  sua cartella può leggere, cercare, modificare, usare Git, i language server, la Cronologia locale,
  i commenti di revisione ed eseguire test, ma non le vengono offerti il debug, gli strumenti Spring
  Boot, le proposte di modifica o la visualizzazione di un file. Apri la cartella in una finestra IDE
  per darli all'agente.
- **Esecuzioni di programmi e risultati dei test per una cartella che una finestra IDE ha aperta.**
  I risultati dei test del pannello Esegui e il pannello Problemi mostrano solo ciò che viene
  eseguito senza una finestra; la sezione In esecuzione del pannello Esegui elenca anche le
  esecuzioni della finestra stessa.

Gli strumenti propri di Editora non richiedono una finestra IDE: finché il [server MCP](/docs/mcp) è
attivo, l'agente di una chat li riceve (diagnostica, definizioni e riferimenti, risultati dei test,
cronologia locale), e una ricerca o una domanda che non nomina alcun file riguarda la cartella della
chat.

## Non ancora disponibile

L'ADE è in alfa. Queste cose stanno arrivando:

- blocchi del ramo tenuti tra una sessione e l'altra;
- la scelta tra la cartella del progetto e un nuovo worktree direttamente nel campo del messaggio, e
  un elenco di rami per la base;
- un'impostazione per impedire all'ADE di tenere sveglio il computer mentre una chat lavora;
- la schermata del primo avvio prevista dal design, con i tuoi progetti recenti da cui scegliere.

## Risoluzione dei problemi

**Non succede nulla quando apro una chat o le invio qualcosa.** La barra di stato dice *L’IA è
disattivata, quindi nessun agente può essere eseguito*: premi **Attiva IA** accanto, o attiva
**Abilita IA** e l'**Agente IA** in [Impostazioni → IA](/docs/ai#turning-it-on)
da una finestra IDE.

**L'agente non è partito: la cartella non è attendibile.** Hai rifiutato la domanda
sull'attendibilità. Apri di nuovo la chat e rendi attendibile la cartella, o rendila attendibile in
[Cartelle attendibili](/docs/trusted-folders).

**L'IDE dice che la chat è «Già in esecuzione altrove».** L'ADE (o un'altra finestra IDE) esegue
quella chat, ed Editora l'ha portata in primo piano invece di avviare un secondo agente. Usala lì, o
prima fermala lì.

**Una chat ripresa non mostra i turni precedenti.** La chat è stata avviata prima che Editora
tenesse i log delle trascrizioni, e il suo agente non rimanda la vecchia conversazione quando una
chat riprende. I nuovi prompt funzionano comunque, e l'agente ha ancora il suo contesto.

**Il worktree non è stato creato.** Leggi il messaggio rosso nella barra di stato o in
**Vista → Registro messaggi**: una base che non nomina alcun ramo, un repository senza ancora
commit, o un nome di ramo già in uso. Correggi il campo e ricomincia, o scegli
**Avvia senza worktree**.

**Annulla nel pannello Diff non ha fatto nulla.** Il file è cambiato da quando il pannello lo ha
letto. La barra di stato lo dice; guarda di nuovo il blocco, o usa **Diff: Aggiorna**.

**I tasti mostrati sono tasti Emacs.** Editora parte con la mappatura tasti Emacs finché non ne
scegli un'altra nella Pagina di benvenuto dell'IDE o in **Impostazioni → Mappature tasti**. Se
l'ADE è l'unica finestra, apri una finestra IDE (`C-x 5 a`) per sceglierne una.

**La finestra resta vuota finché non faccio clic (Windows).** Visto una volta quando un'altra
finestra copriva l'ADE all'avvio. Fai clic sulla finestra; se succede di nuovo,
[segnalalo](/docs/troubleshooting).

**I menu mostrano «Mostra o nascondi l’elenco delle chat».** È il comando della barra laterale, che
prende il nome dall'elenco Chat del pannello dell'IDE; mostra e nasconde la barra laterale delle
sessioni.
