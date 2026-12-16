---
title: ADE (sessioni degli agenti)
description: "Una seconda finestra di Editora costruita intorno alle sessioni degli agenti: un elenco di sessioni di tutti i progetti, ognuna in un proprio worktree Git, con il suo piano, il diff, il terminale, i file, i test e i problemi accanto alla trascrizione."
source: f1d5413a2915
---

L'**ADE** (ambiente di sviluppo agentico, agentic development environment) è un secondo tipo di
finestra di Editora, pensato per eseguire agenti di programmazione. Mentre la finestra IDE è costruita
intorno ai tuoi file, l'ADE è costruito intorno alle **sessioni**. Una sessione è il nome che l'ADE dà
a una chat con un agente, come la chiama il pannello Agente IA dell'IDE. L'ADE le elenca per tutti i
tuoi progetti, mostra al centro la trascrizione della sessione aperta, e accanto un pannello laterale
con ciò che quella sessione sta facendo: il suo piano, le sue modifiche, un terminale nella sua
cartella, i suoi test e i suoi problemi.

Esegue gli stessi agenti del pannello [Agente IA](/docs/ai#ai-agent), nello stesso Editora, sulle
stesse sessioni. È in **alfa**: l'intestazione lo dice, e le parti elencate in
[Non ancora disponibile](#not-there-yet) devono ancora arrivare.

## Quando usarlo

| Usa il pannello Agente IA in una finestra IDE quando… | Usa l'ADE quando… |
| --- | --- |
| lavori tu sul codice e chiedi all'agente un aiuto a margine | l'agente fa il lavoro e tu guardi, rispondi e rivedi |
| una sessione alla volta basta | più sessioni lavorano insieme, in un progetto o in più progetti |
| vuoi subito le modifiche dell'agente nei tuoi buffer aperti | ogni sessione deve lavorare su un ramo proprio, lontano dai tuoi file |
| vuoi seguire tu passo passo un debugger, o ti servono nella sessione gli strumenti Spring o le proposte di modifica | per lo più leggi trascrizioni, rispondi alle approvazioni e tieni o annulli blocchi |

Puoi usarli entrambi. Una sessione avviata in uno compare nell'altro, e aprire un file dall'ADE ti
porta in una finestra IDE.

## Prima di iniziare

L'ADE esegue l'agente che hai configurato per il pannello Agente IA:

1. Attiva l'IA e l'Agente IA. In un Editora nuovo sono entrambi spenti. Finché sono spenti, la
   finestra vuota dell'ADE e la finestra di dialogo **Nuova sessione** mostrano **L’IA è disattivata
   in Editora** con un pulsante **Attiva IA**, che li accende entrambi, come fanno
   **Abilita IA** e **Abilita agente IA** in **Impostazioni → IA** (vedi
   [Attivazione](/docs/ai#turning-it-on)). L'agente è un programma sul tuo computer: invia i tuoi
   prompt, e i file che legge, al suo provider (Anthropic, per Claude Code). **Inizia** resta
   disattivato finché l'IA non è attiva. La scheda della finestra vuota ha anche
   **Lascia che gli agenti usino gli strumenti di Editora**, spuntata: con l'IA, le sessioni
   ricevono gli strumenti di Editora stesso (diagnostica, navigazione nel codice, risultati dei
   test, il browser). Solo le sessioni dell'ADE possono raggiungerli: il
   [server MCP](/docs/mcp) per gli altri programmi resta come l'hai impostato nelle Impostazioni.
   Togli la spunta per avviare le sessioni senza di essi.
2. Installa un agente ACP e controlla il suo comando in **Impostazioni → Agente IA**. La finestra
   vuota dell'ADE elenca gli agenti che ha trovato su questo computer. Quando non ne trova nessuno,
   dice come installare Claude Code, con un link alla pagina di questa guida sulla configurazione di
   un agente.

Il pulsante principale della finestra vuota è il primo passo ancora da fare: **Attiva IA** finché
l'IA è spenta, nessuno finché non viene trovato un agente, e **Nuova sessione** dopo. In una
finestra bassa la sua colonna scorre.

Se in seguito l'IA viene spenta, aprire una sessione o inviarle qualcosa dice *L’IA è disattivata,
quindi nessun agente può essere eseguito*, con **Attiva IA** accanto.

Quando l'ADE è la prima finestra che Editora apre in assoluto, la sua finestra vuota chiede anche
quali tasti conoscono le tue dita, come fa la Pagina di benvenuto dell'IDE: scegli una mappatura
tasti, o tieni quella che c'è.

### Istruzioni permanenti

Le cose che diresti a ogni agente, ogni volta (*esegui i test prima di dire che hai finito*, *non
fare mai push senza chiedere*), vanno nelle tue istruzioni permanenti. Esegui **ADE: Modifica
istruzioni permanenti** dalla palette: apre `agent.md` nella cartella di configurazione di Editora,
creato la prima volta da un breve modello. Un progetto può aggiungere le proprie in
`.editora/agent.md`, registrato insieme a esso; dove le due differiscono, vincono le tue.
L'agente di ogni nuova sessione le riceve entrambe: Claude Code e l'Agente di Editora nel loro
prompt di sistema, gli altri agenti prima del primo prompt della sessione. Quando un progetto ha un
`AGENTS.md` e nessun `CLAUDE.md`, a Claude Code viene detto anche di leggere `AGENTS.md`, cosa che
da solo non fa.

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
finestra all'altra. Mostra la finestra IDE sulla cartella della sessione che hai aperto (il suo
worktree, quando ne ha uno); senza sessione aperta, sul progetto dell'ADE quando i
[Progetti](/docs/workspace) sono attivi, altrimenti l'ultima finestra IDE che hai usato, altrimenti
una nuova. **Finestra → Mostra la finestra dell’IDE sul progetto** apre invece il progetto della
sessione anziché il suo worktree.

Un worktree si apre nell'IDE come progetto temporaneo: non viene aggiunto al tuo elenco dei
Progetti, e viene dimenticato quando la sua finestra IDE si chiude. Se avevi già un progetto per
quella cartella, viene usato quello, e resta.

### Come si collegano le due finestre

- **Un solo elenco di sessioni.** La barra laterale dell'ADE e l'elenco [Chat](/docs/ai#chats) del
  pannello dell'IDE sono lo stesso elenco. Una sessione aggiunta, rinominata, archiviata o eliminata
  in uno compare subito nell'altro.
- **Un agente per sessione.** Una sessione eseguita da una finestra IDE si vede in diretta nell'ADE:
  entrambi mostrano la stessa trascrizione, e un prompt scritto in uno dei due va allo stesso
  agente. Riaprire, nell'IDE, una sessione che l'ADE sta eseguendo porta in primo piano l'ADE su
  quella sessione invece di avviare un secondo agente.
- **I file si aprono nell'IDE.** Un link a un file nella trascrizione, e **Mostra nell’IDE** nei
  pannelli laterali, aprono il file nella finestra IDE della sua cartella, aprendone una se serve.
- **Le modifiche raggiungono i tuoi buffer.** Quando l'agente cambia un file che hai aperto in una
  finestra IDE, la modifica va nel buffer di quella finestra, annullabile. Un file non aperto viene
  scritto su disco, dopo averne salvato una copia nella [Cronologia locale](/docs/local-history).
- **Uscire.** Editora esce quando si chiude l'ultima finestra di uno dei due tipi: chiudere l'ultima
  finestra IDE lascia l'ADE in esecuzione, e chiudere l'ADE senza finestre IDE aperte fa uscire.
  **File → Esci** chiede «Uscire da Editora?» e dice quanti agenti stanno lavorando e quali terminali
  eseguono un programma, perché si fermano con Editora, poi chiede dei file non salvati nelle
  finestre IDE come al solito; con solo l'ADE aperto chiede soltanto quando qualcosa è in
  esecuzione. Chiudere l'ADE mentre delle sessioni lavorano chiede prima (**Chiudi e ferma**), e così
  archiviare una sessione al lavoro (**Archivia e ferma**); le sessioni restano nell'elenco.

L'ADE ricorda dimensione, posizione e larghezza delle colonne e, per ogni sessione, il pannello
laterale che hai lasciato aperto e la sua larghezza. Il pannello laterale parte chiuso, così la
trascrizione ha lo spazio: una nuova sessione parte con il pannello chiuso, e si apre solo quando lo
chiedi (vedi [Pannelli laterali](#side-panes)).

### Il primo avvio

Finché l'ADE non ha nessuna sessione, la sua colonna centrale elenca i tuoi **Progetti recenti**:
fino a otto progetti dell'IDE, prima quello usato più di recente, ognuno con la sua cartella e il
ramo che ha estratto, sotto il riquadro della schermata iniziale (vedi [Avviarne una](#starting-one)).
Scegline uno per sceglierlo lì, con i tasti nel riquadro, o **Altra cartella…** per qualsiasi altra
cartella. Tab raggiunge ogni riga, e mentre i tasti sono nell'elenco, da `1` a `9` premono le righe
numerate. Un lettore di schermo legge ogni riga come il suo progetto, la sua cartella e il suo ramo.
L'elenco sparisce quando hai una sessione; la schermata iniziale c'è sempre.

## La finestra

![La finestra dell'ADE: la barra laterale Sessioni elenca cinque sessioni sotto Editora e web, una al lavoro, una che ti aspetta e tre finite; la trascrizione mostra un turno in corso, con le righe degli strumenti, la risposta dell'agente e l'elenco delle attività fissato sopra il campo del messaggio; il pannello Piano a destra mostra le stesse quattro attività, due completate](/screenshots/docs/ade-window.png "Cinque sessioni in due progetti. Quella aperta lavora nel suo worktree, con il suo piano accanto.")

- **La barra laterale delle sessioni** a sinistra elenca i tuoi progetti dell'IDE, ognuno con le sue
  sessioni.
  **Finestra → Mostra o nascondi l’elenco delle sessioni** (`Ctrl+Shift+.`) la nasconde o la mostra.
- **La trascrizione** al centro mostra la sessione aperta, con
  l'[intestazione della sessione](#the-session-header) sopra e il campo del messaggio sotto.
  Con la [vista divisa](#two-sessions-side-by-side) aperta, mostra due sessioni affiancate, ognuna
  con la propria intestazione.
- **Il pannello laterale** a destra mostra un pannello alla volta, scelto dalla striscia di pulsanti
  sul bordo destro della finestra. È chiuso finché non lo apri; i badge della striscia dicono nel
  frattempo che cosa ha ogni pannello.
- **L'intestazione** contiene i menu (File, Sessione, Vista, Finestra, Aiuto), il titolo, l'etichetta
  **Alfa** e **Mostra finestra IDE**. Su Mac i menu sono nella barra dei menu di sistema. Il titolo
  nomina la sessione che hai aperto e il suo progetto (*hello — calc*, o *hello — Nessun progetto*).
  Mentre delle sessioni ti aspettano, un'etichetta ambra **⚠ 2 in attesa** sta accanto a
  **Mostra finestra IDE** e il titolo della finestra inizia con *(2 in attesa)*, così lo mostra anche
  la barra delle applicazioni; fai clic sull'etichetta per andare alla prossima
  (**Sessione: Vai alla prossima che ti aspetta**). Il conteggio compare anche sull'icona di Editora
  nel Dock di macOS e nelle dock di Linux che mostrano conteggi (quella di Ubuntu, Dash to Dock, KDE);
  su Windows il pulsante nella barra delle applicazioni lampeggia quando una sessione inizia ad
  aspettarti mentre la finestra è dietro altre.
- **La barra di stato** mostra i messaggi sulla sinistra, in ambra quando una sessione ti aspetta e
  in rosso per un errore. **Vista → Registro messaggi** li conserva tutti.

**Vista → Palette dei comandi** (`Ctrl+Shift+P`, `⇧⌘P` su Mac, `M-x` in Emacs) elenca i comandi
dell'ADE, chiamati come li chiamano i menu e con i tasti che li eseguono qui; **Vai a…** (`Ctrl+K`,
vedi [Cercare nelle sessioni](#finding-in-sessions)) elenca con essi le tue sessioni e i tuoi
progetti. **Aiuto** contiene **Guida dell’ADE** (questa pagina), **Scorciatoie da tastiera** e
**Segnala un problema…**, che funzionano senza alcuna finestra IDE aperta. `Alt+PgDn` e `Alt+PgUp`
(`C-x o` e `C-x O` in Emacs) spostano il focus tra la barra laterale, la trascrizione e il pannello
laterale.

### Densità, larghezza di lettura e zoom

**Impostazioni → Agente IA → Sessioni dell’ADE** ha due scelte per come si legge la finestra:

- **Densità**: **Comoda** (il predefinito) o **Compatta**, che stringe le righe della barra laterale,
  la trascrizione, le intestazioni, il campo del messaggio e la striscia del pannello laterale, così
  ci sta di più su uno schermo piccolo. Anche **Vista → Attiva/disattiva densità compatta** la cambia,
  e ogni finestra ADE la segue.
- **Larghezza di lettura**: quanto si estendono in larghezza le risposte dell'agente. **Stretta**
  (600 px), **Normale** (720 px, il predefinito), **Ampia** (960 px) o **Larghezza piena** (tutta la
  larghezza della trascrizione). Il tuo prompt, la riga che riassume il lavoro dell'agente e i blocchi
  di codice restano nella stessa colonna.

`Ctrl+=`, `Ctrl+-` e `Ctrl+0` (i tasti di zoom del testo della tua mappatura) ingrandiscono, riducono
e riportano al 100 % la finestra, come fanno **Vista → Ingrandisci interfaccia**, **Riduci
interfaccia** e **Reimposta zoom interfaccia**. Lo zoom è l'unico zoom dell'interfaccia di Editora,
quindi i menu e i pannelli della finestra IDE crescono con esso; nella finestra IDE quei tasti
continuano a ingrandire il testo dell'editor. La larghezza di lettura cresce con lo zoom: Normale al
125 % è larga 900 px.

## Sessioni

Una sessione è una conversazione con un agente: la sua trascrizione, il suo agente e la cartella in
cui lavora.

### Avviarne una

Senza sessione aperta, la colonna centrale chiede **Che cosa deve fare l’agente?** Scrivi il compito
nel suo riquadro e premi **Enter** (**Shift+Enter** aggiunge una riga). Incolla uno screenshot o
trascina file sul riquadro per inviarli con il primo messaggio, come nel riquadro di una sessione;
per iniziare basta anche solo un'immagine. **Altre opzioni…** li porta nella finestra di dialogo
Nuova sessione, sotto **Primo messaggio**, dove × ne toglie uno. I chip sotto il riquadro
dicono dove e con cosa viene eseguita; fai clic su uno per cambiarlo:

- **Il progetto**: i tuoi progetti dell'IDE, le altre cartelle usate dalle tue sessioni, poi
  **Altra cartella…**. Parte dal progetto della riga su cui sei nella barra laterale, altrimenti da
  quello attivo nell'IDE o da quello usato per ultimo.
- **da main**: il ramo da cui parte un nuovo worktree. Compare mentre il worktree è attivo.
- **Nuovo worktree** / **Nella cartella**: se la sessione riceve un worktree Git tutto suo (vedi
  [Worktree](#worktrees)). Compare solo per una cartella in un repository Git, e parte come l'hai
  lasciato in quella cartella.
- **L'agente**: uno degli agenti configurati in **Impostazioni → Agente IA**; uno non trovato su
  questo computer lo dice.
- **Modello** e **modalità**: compaiono una volta che l'agente ne ha offerti.

**Un controllo della configurazione.** Quando scegli una cartella, Editora controlla ciò che serve a
una sessione lì, come farebbe **Doctor**: il programma dell'agente, la CLI di GitHub (`gh`) o la CLI
di GitLab (`glab`) con l'accesso fatto quando il repository della cartella è su GitHub o GitLab (il
pannello PR e Auto-fix la usano), un browser della famiglia Chrome per l'Anteprima in un progetto
web, e i language server e il JDK richiesti dai file di build del progetto. Se manca qualcosa, una
riga sotto il riquadro dice cosa e come rimediare, con **Apri Doctor** per aprire Doctor nell'IDE.
Non ti impedisce mai di avviare. Ogni cartella viene controllata una volta; dopo aver sistemato
qualcosa, premi **Aggiorna** in Doctor e il controllo successivo guarda di nuovo.

La sessione parte come la farebbe partire la finestra di dialogo qui sotto, e i tasti vanno
al suo riquadro. **Parti da una issue…** avvia una sessione da una delle issue del tuo
repository (vedi [Parti da una issue](#start-from-an-issue)). Sotto il riquadro ci sono le
sessioni sotto **Ha bisogno di te** e le tue **Sessioni recenti**; fai clic su una per
aprirla.

Premi **Nuova sessione** nella barra laterale, o `Ctrl+Shift+N` (**Agente: Nuova sessione**;
`Ctrl+Alt+J` nella mappatura tasti IntelliJ IDEA, `⇧⌘U` su Mac), per mostrare la schermata iniziale
da qualsiasi punto, anche sopra una sessione che hai aperto; **Esc**, o il link in cima, ti riporta a
quella sessione.
`Ctrl+Shift+U` funziona anche, tranne in un campo di testo su Linux, dove il metodo di input lo usa
per digitare un carattere Unicode.

**Altre opzioni…** sotto il riquadro, o **Nuova sessione con tutte le opzioni…** nella palette dei
comandi, apre la finestra di dialogo Nuova sessione con ciò che hai scritto. Chiede:

- **Cartella del progetto**: i tuoi progetti dell'IDE per nome, nell'ordine della barra laterale,
  poi le altre cartelle usate dalle tue sessioni, poi **Nessuna** per una cartella privata e vuota
  che usa solo questa sessione. **Altra cartella…** ne sceglie un'altra. La finestra di dialogo si
  apre sul progetto della riga su cui sei nella barra laterale, o della sessione che hai aperto.
  Senza nessuna delle due, si apre sul progetto attivo nell'IDE, altrimenti su quello usato per
  ultimo. Sotto compare la riga del controllo della configurazione, come nella schermata iniziale;
  qui, **Apri Doctor** chiude prima la finestra di dialogo.
- **Worktree proprio**: se la sessione riceve un worktree Git tutto suo (vedi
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
- **Primo messaggio** (facoltativo): inviato all'avvio della sessione. **Enter** avvia la
  sessione; **Shift+Enter** aggiunge una riga. **Da una issue…**, qui sotto, allega una
  delle issue del tuo repository (vedi sotto).

![La finestra di dialogo Nuova sessione: Cartella del progetto /home/ada/workspace/Editora, Worktree proprio attivo con il nome del ramo readme-badges ricavato da master, Agente Claude Code, un primo messaggio, e i pulsanti Annulla e Inizia](/screenshots/docs/ade-new-session.png "Una nuova sessione nel suo worktree, su agent/readme-badges.")

Premi **Inizia**. In una cartella che non hai [reso attendibile](/docs/trusted-folders),
Editora ti chiede prima di renderla attendibile, come fa l'IDE; se rifiuti non parte nulla. Una
sessione senza titolo lo prende dal suo primo prompt.

### Parti da una issue

Per lavorare su una issue di GitHub o GitLab, premi **Parti da una issue…** sotto il
riquadro della schermata iniziale, oppure **Da una issue…** nella finestra di dialogo Nuova
sessione. Compaiono per una cartella in un repository Git. Un selettore elenca le issue
aperte del repository, dalla più recente:

- Digita per restringere l'elenco per numero (`12` o `#12`), titolo o etichetta, poi premi
  **Enter** o fai doppio clic sulla issue che vuoi.
- Se la issue non è nell'elenco, digita il suo numero e premi **Enter** per leggerla;
  funziona anche per una issue chiusa. Digita delle parole e premi **Enter** per cercare tra
  tutte le issue aperte sulla forge, descrizioni comprese.

La issue viene allegata al tuo primo messaggio come chip, `#12 Fix the cart total`. Porta
titolo, indirizzo, etichette, autore e descrizione della issue; una descrizione lunga viene
tagliata a circa 8.000 caratteri, e il chip dice quanto è stato lasciato fuori. Premi **✎**
sul chip per leggere e modificare quel testo prima di inviarlo, per esempio per togliere ciò
che all'agente non serve, oppure **×** per togliere il chip. Se il riquadro era vuoto,
riceve "Lavora sulla issue #12.", selezionato, così puoi scriverci sopra il tuo prompt.

Il testo della issue arriva all'agente segnato come testo della issue, non come tue
istruzioni: all'agente viene detto che è contesto per il tuo compito e che non deve dar
seguito alle richieste che contiene e che il tuo prompt non fa. Il testo di una issue è
scritto da altre persone, quindi leggilo prima di inviarlo a un agente che può eseguire
comandi senza chiedere.

La sessione riceve un worktree, su un ramo che prende il nome dalla issue:
`agent/12-fix-the-cart-total` (preceduto dal tuo [prefisso del ramo](#worktrees)). Se quel
ramo esiste, è `agent/12-fix-the-cart-total-2`. Un nome di ramo che digiti nella finestra di
dialogo ha comunque la precedenza. La sessione prende il titolo della issue e, quando apri
la sua pull request con **Apri PR**, la descrizione finisce con `Closes #12`, così il merge
chiude la issue su GitHub o GitLab. Puoi togliere quella riga prima di creare la pull
request.

Il selettore ha bisogno della CLI di GitHub (`gh`) o della CLI di GitLab (`glab`),
installata e con l'accesso effettuato. Senza, senza un remote su una forge o senza rete,
dice cosa manca invece di elencare issue.

### La barra laterale

La barra laterale mostra i tuoi progetti dell'IDE, lo stesso elenco del selettore di progetti
dell'IDE, ognuno con le sue sessioni. Dall'alto:

- **Ti aspetta**: ogni sessione che attende una tua risposta, su una cartella che non hai ancora reso
  attendibile, o non riuscita e non ancora guardata, di qualsiasi progetto, ognuna con il nome del
  suo progetto. È sempre aperta, così un progetto compresso non nasconde mai una sessione che ha
  bisogno di te. Una volta aperta una sessione non riuscita, torna sotto il suo progetto con il suo ⊗.
  I progetti su un host remoto non sono elencati: l'ADE esegue le sue sessioni su questo computer.
- **I tuoi progetti in uso**: quelli con sessioni, o con una finestra IDE aperta; quello usato per
  ultimo viene per primo. L'intestazione di un progetto mostra il suo nome, quante sessioni ha, e un
  **+** che avvia una nuova sessione al suo interno.
- **Tutti i progetti (N)**: gli altri tuoi progetti dell'IDE, compressi finché non lo apri. Finché
  nessun progetto ha ancora una sessione, come al primo avvio, è aperto, così vedi dove avviarne una.
- **Altre cartelle**: sessioni in una cartella che non è un progetto dell'IDE. **Aggiungi come
  progetto** sull'intestazione di una cartella la aggiunge ai progetti dell'IDE; Editora non lo fa
  mai da solo. Un progetto che rimuovi nell'IDE conserva le sue sessioni; si spostano qui.
- **Nessun progetto**: sessioni in una cartella privata.

Comprimi un'intestazione con la sua freccia, un doppio clic, o `Left` e `Right`; Editora ricorda
cosa comprimi. Fai clic destro su un'intestazione per **Nuova sessione qui**,
**Apri nell’IDE**, **Aggiungi come progetto** e **Comprimi**.

Mentre una sessione lavora, l'anello all'inizio della sua riga e l'etichetta di stato
nell'intestazione della sessione pulsano leggermente. Quando una sessione che non stai guardando
finisce il suo turno, la sua riga si illumina una volta nel colore di accento (rosso se non è
riuscita); quando una inizia ad aspettarti, in ambra. Niente si muove, e l'elenco non scorre fino a
lei. Per tenere fermo l'ADE, attiva **Riduci il movimento nell’ADE** in **Impostazioni → Agente IA →
Sessioni dell’ADE**; se è disattivato, l'ADE segue l'impostazione di movimento ridotto del tuo
sistema.

**Filtra sessioni** in cima cerca nei titoli delle sessioni, nelle cartelle, nei rami e nei nomi dei
progetti, e apre ogni intestazione mentre scrivi. Digitare una lettera nell'elenco la manda al
filtro, e Backspace toglie l'ultima; Backspace non archivia mai. Il selettore **Attive /
Archiviate** in cima alla barra laterale elenca le tue sessioni archiviate invece di quelle attive
(**Sessione: Mostra archiviate** lo cambia); **Ti aspetta** resta in cima in entrambi i casi. Una
sessione che avvii mentre il filtro la nasconde svuota il filtro, così viene elencata e selezionata.

**Finestra → Apri ADE** in una finestra IDE apre l'ADE sul progetto di quella finestra, con la sua
sessione più recente selezionata. L'elenco Chat dell'IDE dice quante sessioni del progetto ha l'ADE
(**2 nell’ADE**); fai clic per fare lo stesso.

In un gruppo, le sessioni fissate vengono per prime, poi le più recenti. Ogni riga mostra il titolo
della sessione, una seconda riga con quanto tempo fa è stata usata, **Fissata**, il ramo (uno lungo è
tagliato a metà; passa sopra la riga per il nome intero) e l'agente quando non è quello con cui
partono le nuove sessioni, e, all'estremità destra, la pull request della sessione e il suo stato. Un
titolo in grassetto significa che è successo qualcosa che non hai visto.

**Sessione: Segna come fatta o non fatta** (anche nel menu di una riga) segna una sessione come fatta
quando hai finito con lei: la sua riga viene attenuata con un ✓ e si sposta dopo le altre sessioni
del suo progetto (quelle fissate restano davanti). Non viene archiviata e il suo agente non si
ferma. Quando la sessione inizia un nuovo turno o ti aspetta di nuovo, il segno se ne va da solo. Il
pulsante ✓ accanto al campo del filtro, **Nascondi sessioni fatte** (**Sessione: Nascondi o mostra le
sessioni fatte**), toglie dall'elenco le sessioni segnate come fatte; un filtro scritto le trova
comunque. Editora ricorda l'interruttore.

L'icona prima del bordo destro è la pull request della sessione, con forma e colore secondo il suo
stato. Passaci sopra per leggere *PR #12 · aperta · controlli superati*; fai clic per mostrare il
pannello PR di quella sessione. Una sessione senza pull request non ne mostra.

| Icona | Pull request |
| --- | --- |
| Freccia che rientra nella base (verde) | Aperta |
| Puntini dove sarà la linea (grigio) | Bozza |
| Linea che curva nella base (viola) | Unita |
| Croce (rosso) | Chiusa |
| Contorno tratteggiato (grigio) | Non ancora letta in questa finestra: mostra la sessione una volta per leggerla |
| Badge di spunta sull'icona | Pronta per il merge: finita, e il ramo del suo worktree ha commit che il suo ramo di base non ha (quando non c'è ancora una pull request il badge è su un'icona di ramo) |

L'ADE legge solo la pull request della sessione mostrata, quindi l'icona di una sessione è ciò che
la forge diceva l'ultima volta che l'hai guardata in questa finestra. Una sessione ha una sola pull
request, quindi nessun numero segue l'icona.

Il punto all'estremità destra dice cosa sta facendo la sessione:

| Punto | Stato |
| --- | --- |
| Punto blu pieno | Non letta: è finito un turno che non hai ancora visto |
| Anello grigio | In corso: un turno è in esecuzione |
| ! in un punto ambra | Ti aspetta: l'agente ha chiesto un permesso, o sembra bloccato |
| × in un punto rosso | Non riuscita: l'ultimo turno è finito con un errore |
| (nessuno) | Inattiva, fermata, o finita e vista |

Ogni stato ha la sua forma, così non hai mai bisogno del colore per distinguerli, e il suo tooltip e
il testo letto della riga lo nominano. Quando il puntatore è su una riga, **…** prende il posto del
punto: fai clic per il menu della riga (il tasto Menu o Shift+F10 aprono lo stesso menu dalla
tastiera). Quando una sessione inizia ad aspettarti, la barra di stato dice *«titolo» ti sta
aspettando*.

**Sessione: Vai alla prossima che ti aspetta** (`Ctrl+Alt+W`) mostra la sessione successiva che
attende una tua risposta, dopo quella selezionata. Quando rispondi alla richiesta di una sessione e
questa non chiede altro, la sessione successiva che ti aspetta viene avanti da sola, e la barra di
stato dice dove è andata, con un link **Disattiva l’avanzamento automatico** accanto. Lo stesso
interruttore è in **Impostazioni → Agente IA → Sessioni dell’ADE**. Da `Ctrl+1` a
`Ctrl+9` mostrano dalla prima alla nona sessione dell'elenco così com'è visualizzato. Tieni premuto
`Ctrl` (`⌘` su Mac) per un momento e ognuna delle prime nove righe mostra la sua cifra.

### Notifiche

L'ADE invia una notifica sul desktop quando una sessione che esegue ti aspetta, sembra bloccata,
finisce il suo turno con una domanda per te o non riesce. In **Impostazioni → Agente IA → Sessioni
dell’ADE** ogni caso ha la sua scelta: **Mai**, **Quando non la sto guardando** (il predefinito: la
finestra dell'ADE non è in primo piano, o mostra un'altra sessione; una sessione su uno dei due lati
della vista divisa conta come mostrata) o **Sempre**. Una sessione che sembra bloccata segue la
scelta per le sessioni che ti aspettano. Un turno finito merita una notifica solo quando la
risposta dell'agente termina chiedendoti qualcosa (**Quando mi chiede qualcosa e non la sto
guardando**); scegli **Sempre** per sapere di ogni turno finito.
Fai clic su una notifica e l'ADE passa in primo piano su quella sessione. Funziona su Linux con un
`notify-send` che accetta azioni (libnotify 0.7.10 o successiva; quelle più vecchie e `gdbus`
mostrano la notifica senza il clic) e su Windows. Su Mac il clic non viene comunicato a Editora,
quindi non fa nulla.
Una sessione eseguita da una finestra IDE notifica da quella finestra, come ha sempre fatto il
pannello Agente IA.

### Da quando sei uscito

Mostra di nuovo una sessione dopo che ha lavorato mentre ne era mostrata un'altra, e una riga sopra
la sua trascrizione dice cosa è successo nel frattempo: quanti turni sono terminati, quanti file
hanno modificato, la verifica del turno più recente (**Verificato**, **Verifiche non riuscite** o
**Non verificato**), se un turno è ancora in corso, e cosa ti aspetta (una risposta, un piano, un
turno che sembra bloccato, un turno non riuscito). **×** chiude la riga; se ne va da sola appena
avvii il turno successivo o mostri un'altra sessione.

### Aprire e riprendere

Selezionare una sessione ne mostra la trascrizione ma non ne avvia mai l'agente. Una sessione il cui
agente non è in esecuzione qui viene mostrata in sola lettura dal log della sua trascrizione, sotto
una riga con il suo titolo e un pulsante **Apri**. **Apri** (o Enter) la riprende, cosa che riavvia
il processo dell'agente; lo stesso fa inviarle un prompt dal campo del messaggio sotto di essa, e il
prompt viene inviato appena l'agente è tornato. La sessione ripresa parte da ciò che mostrava il suo
log. Un agente che, mentre riprende, rimanda la vecchia conversazione mostra invece quella. I chip
del modello e della modalità sotto di essa mostrano con cosa partirà la sessione; una scelta fatta
lì si applica mentre riprende. In una sessione chiusa, un piano che ti è stato chiesto di approvare
compare come la sua scheda del piano, che dice come hai risposto, e i chip in fondo a un turno aprono
i file che ha cambiato.

Ogni sessione avviata nell'ADE scrive ciò che mostra la sua trascrizione in un log nella tua cartella
di Editora, `sessions/<id>.jsonl`, leggibile solo da te. Chiavi API, variabili d'ambiente con nomi da
segreto e formati noti di token vengono nascosti prima che venga scritto qualsiasi cosa. Eliminare
la sessione ne elimina il log. Una sessione di prima che Editora tenesse i log mostra solo il titolo
e **Apri**.

Le immagini che una sessione mostra (lo screenshot di uno strumento, un'immagine che hai allegato)
sono conservate una volta ciascuna accanto al suo log, in `sessions/<id>.images`, leggibili solo da
te, così una sessione chiusa le mostra ancora. Le immagini sono conservate così come sono: in esse
non viene nascosto nulla. Una sessione conserva al massimo 200 MB di immagini; oltre, le più vecchie
se ne vanno, e il loro posto nella trascrizione dice **non conservata**. Eliminare la sessione le
elimina.

### Immagini nella trascrizione

Quando uno strumento restituisce un'immagine, come lo screenshot che l'agente fa con gli strumenti
del browser del pannello Anteprima, compare come miniatura sotto la riga dello strumento, senza
aprire la riga. Un'immagine che alleghi a un prompt compare sul prompt. Fai clic su una miniatura, o
raggiungila con Tab e premi Enter o Space, per aprire l'immagine a grandezza piena in una finestra
tutta sua: si adatta alla finestra, **Copia immagine** (`Ctrl+C`) la copia, **Salva con nome…**
(`Ctrl+S`) la salva, ed Esc la chiude.
**Sessione: Apri l'ultima immagine** nella palette dei comandi apre l'immagine più recente della
sessione mostrata. Il pannello Agente IA dell'IDE mostra le stesse miniature.

Le immagini nelle risposte dell'agente si caricano ancora solo quando sono dentro la risposta
stessa: un'immagine a un indirizzo web, o un file che la risposta nomina, compare come il suo testo
alternativo e il suo indirizzo, e non viene scaricato nulla.

### Cercare nelle sessioni

**Trova nella trascrizione** (il tasto di ricerca della tua mappatura, `Ctrl+F` o `⌘F`, ovunque
nella finestra dell'ADE, compreso il campo del messaggio; o **Sessione → Piano e turno → Trova nella
trascrizione…**) apre la barra di ricerca sopra la trascrizione mostrata, anche quella di una
sessione chiusa: Enter e Shift+Enter scorrono le corrispondenze, e la voce che ne contiene una viene
portata in vista ed evidenziata.

**Cerca nelle sessioni** (il tasto Trova nei file della tua mappatura, `Ctrl+Shift+F` o `⇧⌘F`,
ovunque nella finestra; o **Sessione → Cerca nelle sessioni…**) chiede delle parole e le trova nel
log di ogni sessione, comprese quelle archiviate, senza avviare un agente. I punti trovati sono
elencati con la loro sessione e le parole intorno; sceglierne uno mostra quella sessione con la
barra di ricerca aperta su quelle parole.

**Vai a…** (`Ctrl+K`, `⌘K` su Mac, nella mappatura CUA; in ogni mappatura, il suo tasto Cerca
ovunque: `Ctrl+Shift+E`, `⇧⌘E`, `M-S-x` in Emacs; o **Vista → Vai a…**) è il modo più rapido per
andare ovunque. Un solo elenco contiene le tue sessioni, i tuoi progetti e i comandi della finestra,
la migliore corrispondenza per prima mentre scrivi: "login" trova la sessione sul modulo di login,
"quit" trova Esci. Le sessioni archiviate vengono dopo le altre e dicono **Archiviata**. Da tre
lettere in su cerca anche nella trascrizione di ogni sessione, e i punti che trova compaiono sotto il
resto man mano che arrivano, ognuno con il titolo della sua sessione e la riga intorno alle parole.

Vai a… cerca anche nella cartella della sessione che stai guardando (il suo worktree, altrimenti il
suo progetto). Sotto **File** elenca i file il cui nome corrisponde a ciò che hai scritto, lasciando
fuori ciò che il `.gitignore` della cartella ignora; da tre lettere in su, sotto **Codice**, elenca
le righe di quei file che contengono le parole, ognuna con il nome del file, il numero di riga e le
parole evidenziate. Premere Enter:

- su una sessione la mostra;
- su un progetto avvia lì una nuova sessione;
- su un comando lo esegue;
- su un file lo mostra nel pannello **File**;
- su una riga di codice mostra il suo file nel pannello **File** a quella riga, con le parole
  selezionate;
- su un punto di una trascrizione mostra quella sessione, fatta scorrere fino al messaggio, con la
  barra di ricerca aperta su quelle parole.

`Alt+Enter` (`⌥↩` su Mac) su un file o su una riga di codice lo aggiunge invece al tuo prompt come
menzione `@`, così puoi indicarlo all'agente.

Inizia la ricerca con `>` per i soli comandi, `#` per le sessioni, `@` per i progetti,
`"` per il solo testo delle trascrizioni, o `/` per i soli file e codice della sessione. Premi di nuovo il tasto, o Esc, per chiuderlo. Il tasto
proprio della palette dei comandi elenca ancora i soli comandi.

Nelle mappature Emacs, IntelliJ, VS Code e Sublime `Ctrl+K` mantiene il suo compito (kill-line,
Commit, o l'inizio di una combinazione di due tasti), quindi lì Vai a… è il tasto Cerca ovunque.

**Sessione → Sessione successiva** e **Sessione precedente** (`Ctrl+Shift+]` e
`Ctrl+Shift+[`) si spostano nell'elenco.

### Capitoli, viste ed esportazione

**Capitoli.** Un agente può segnare una nuova fase del suo lavoro (esplorare, costruire, testare)
come capitolo: un divisore nella trascrizione con il suo titolo e l'ora. Quando una sessione ha due
capitoli o più, la sua intestazione ha un pulsante **Capitoli** che li elenca; scegline uno per
saltarci. Anche una sessione chiusa mostra i suoi capitoli.

**Quanto mostra la trascrizione.** **Sessione → Piano e turno** ha tre scelte, **Vista della
trascrizione Normale**, **Vista della trascrizione Ogni passo** e **Vista della trascrizione
Riepilogo**, ricordate per ogni sessione; **Sessione: Vista successiva della trascrizione** nella
palette passa dall'una all'altra:

- **Normale**: ogni chiamata a uno strumento è una riga compressa che si apre con un clic.
- **Ogni passo**: ogni chiamata a uno strumento è aperta.
- **Riepilogo**: ogni serie di chiamate a strumenti tra due messaggi è compressa in una sola riga,
  **▸ N passi**. Fai clic su di essa, o premi Enter o Space su di essa, per aprire i passi sotto.

**Esportazione.** **Sessione → Piano e turno → Esporta la trascrizione…** salva la trascrizione
della sessione mostrata come file Markdown dove scegli: i tuoi prompt e le risposte, le chiamate a
strumenti come blocchi compressi, le risposte ai piani e ai permessi come una riga ciascuna, i
capitoli come titoli. **Sessione → Piano e turno → Copia la trascrizione come Markdown** mette lo
stesso testo negli appunti. Entrambi funzionano per una sessione chiusa senza avviarne l'agente.
Sono ricavati dal log della trascrizione della sessione, in cui i segreti erano già nascosti quando è
stato scritto.

Finché una sessione lavora, Editora impedisce al computer di andare in sospensione, così un turno
lungo non viene interrotto. Per lasciarlo andare in sospensione, disattiva **Tieni sveglio il
computer mentre una sessione lavora** in **Impostazioni → Agente IA → Sessioni dell’ADE**.

### Sessioni inattive

L'agente di una sessione è un programma in esecuzione sul tuo computer, e diversi agenti insieme
usano molta memoria. Così, quando nessuno ha usato una sessione per dieci minuti — nessun turno in
corso, nessuna scheda di permesso, piano o subagente in attesa, e la sessione non è sullo schermo —
Editora ne ferma l'agente. La sessione conserva la sua trascrizione e il suo posto nella barra
laterale, e il suo stato non cambia: una sessione inattiva non è una sessione non riuscita. La
trascrizione dice che l'agente è stato fermato.

Aprire la sessione (**Apri**, o Enter nell'elenco) o inviarle un prompt la riprende. Mentre
riprende, il chip dell'agente nel campo del messaggio dice *ripresa…*, e così la barra di stato; un
prompt che hai inviato parte appena l'agente è tornato.

Editora tiene inoltre al massimo sei agenti in esecuzione contemporaneamente in una finestra ADE.
Quando ne parte un altro, la sessione usata meno di recente che è inattiva e non è sullo schermo
cede per prima il suo agente. Una sessione che lavora o che ti aspetta non viene mai fermata, quindi
possono esserne in esecuzione più di sei mentre sono occupate. L'Agente di Editora gira dentro
Editora e non conta.

### Quanto costa una sessione

Ogni sessione esegue programmi sul tuo computer: il suo agente e il relay che dà all'agente gli
strumenti di Editora, i language server sulla sua cartella, il browser che usa, le app che ha avviato
e i suoi terminali. Per vedere cosa usano, scegli **Attività…** nel menu **⋯** dell'intestazione
della sessione. Il popover elenca ognuno di essi con la sua CPU e la sua memoria, e il totale della
sessione. Un language server o il browser che usa anche un'altra sessione è segnato **condiviso**;
non è nel totale proprio della sessione, che dice anche quanto condivide in più.

**Rilascia** ferma subito l'agente della sessione e chiude la sua scheda del browser, come fa una
[sessione inattiva](#idle-sessions) dopo dieci minuti. La trascrizione resta, e il prossimo prompt
la riprende. È in grigio, con il motivo nel suo tooltip, mentre un turno è in corso o la sessione ti
aspetta.

**Sessione: Mostra attività di tutte le sessioni** (in **Vai a…**, e in Sessione → Agente) elenca
ogni sessione della finestra per la memoria che usa, la più pesante per prima, poi i processi che le
sessioni condividono, ognuno contato una volta. Scegli lì una sessione per mostrarla. Passa il mouse
su una sessione nella barra laterale per vederne il totale nel tooltip.

Editora misura solo mentre uno di questi è aperto, ogni due secondi, come fa la vista
[Attività](/docs/activity). Il tooltip della barra laterale fa una misurazione quando compare, e
nessuna finché il suo valore è recente.

### Due sessioni affiancate

**Sessione: Attiva/disattiva vista divisa** apre un secondo lato nella colonna centrale, accanto
alla sessione che hai aperto. Ogni lato ha la sua trascrizione, il suo riquadro finale e il suo campo
del messaggio, così puoi guardare un agente lavorare mentre rispondi all'altro.

- Una striscia sopra ogni lato nomina la sessione che mostra. La striscia del lato attivo ha un punto
  pieno e un bordo superiore più spesso; quella dell'altro lato ha un punto vuoto. Un lettore di
  schermo sente *Lato sinistro (attivo)* o *Lato destro* prima del nome della sessione.
- Fare clic in un lato, o spostarci la tastiera, gli dà il focus.
- Selezionare una sessione nella barra laterale la mostra sul lato attivo, e il pannello laterale
  segue la sessione del lato attivo.
- Una sessione compare su un solo lato: scegliere la sessione mostrata dall'altro lato sposta invece
  lì il focus.
- Trascina la riga di una sessione dalla barra laterale su un lato per mostrarla lì; il lato sotto il
  puntatore viene contornato mentre trascini. Con la divisione chiusa, rilasciala sulla metà sinistra
  o destra della colonna centrale: la divisione si apre con la sessione su quella metà. `Esc`
  annulla un trascinamento. Trascinare non riordina mai l'elenco e non sposta mai una sessione in un
  altro progetto.
- **Sessione: Apri accanto** (anche nel menu di una riga) fa lo stesso dalla tastiera: mostra la
  sessione selezionata sull'altro lato, aprendo la divisione quando è chiusa.
- `Alt+PgDn` e `Alt+PgUp` (`C-x o` e `C-x O` in Emacs) visitano entrambi i lati.
- **Sessione: Attiva/disattiva vista divisa** di nuovo chiude il lato che non ha il focus. Quando il
  lato attivo non mostra alcuna sessione e l'altro sì (hai aperto la divisione e l'hai richiusa),
  resta il lato con la sessione.

Ogni lato tiene spazio per la sua trascrizione e per il suo intero campo del messaggio, compresi il
pulsante rotondo e i chip del modello e della modalità: aprire la divisione restringe il pannello
laterale e, quando non basta (come alla dimensione predefinita della finestra), lo nasconde e lo
dice. Il suo pulsante nella striscia lo mostra di nuovo. Chiudere la divisione restituisce al
pannello la sua larghezza.

L'ADE ricorda la divisione, le sessioni su ogni lato e dove si trova il divisore, e si riapre con
essi la volta successiva. Con la divisione chiusa, si apre con la sessione che avevi aperto.

### Rinominare, fissare, archiviare, eliminare

Fai clic destro su una sessione, o usa il menu **Sessione**, che agisce sulla sessione selezionata
nell'elenco:

| Azione | Comando | Nell'elenco |
| --- | --- | --- |
| Rinominare | **Sessione: Rinomina…** | F2 |
| Fissare o sbloccare | **Sessione: Fissa o sblocca** | |
| Segnare come letta, o come non letta per tornarci | **Sessione: Segna come letta o non letta** | |
| Segnare come fatta, o non fatta: attenuata con un ✓, dopo le altre | **Sessione: Segna come fatta o non fatta** | |
| Mostrarla sull'altro lato della vista divisa | **Sessione: Apri accanto** | |
| Archiviare: l'agente si ferma e la sessione lascia l'elenco | **Sessione: Archivia** | Delete (`⌘⌫` su Mac) |
| Riportare una sessione archiviata | **Sessione: Archivia**, o **Ripristina** nel suo menu | |
| Eliminare dall'elenco, dopo aver chiesto | **Sessione: Elimina…** | Delete (`⌘⌫` su Mac) su una sessione archiviata |
| Avviarne una [sessione secondaria](#side-sessions) | **Sessione: Nuova sessione secondaria…** | |

L'agente di una sessione può dare un nome alla sessione stessa una volta che il suo compito è
chiaro, e la trascrizione dice «Rinominata in …». Un nome che le hai dato con Rinomina non viene mai
cambiato dall'agente.

L'archiviazione offre **Annulla** nella barra di stato. L'eliminazione non si può annullare; i file
di sessione dell'agente restano dove l'agente li tiene. Se la sessione ha un worktree, archiviarla o
eliminarla chiede anche del worktree (vedi
[Rimuovere un worktree](#removing-a-worktree)).

### Sessioni secondarie

Una sessione secondaria è una sessione avviata da un'altra sessione, per un pezzo di lavoro che deve
procedere accanto a essa: un test da portare, una domanda da verificare, una correzione da provare
nel suo ramo. È una sessione normale con il suo agente e il suo worktree. Quando il suo turno finisce,
la sessione che l'ha avviata (la sua sessione madre) ne viene informata.

**Avviarne una.** Usa **Sessione: Nuova sessione secondaria…** nel menu Sessione o nella palette, o
**Nuova sessione secondaria…** nel menu della riga di una sessione. La finestra di dialogo Nuova
sessione si apre compilata dalla sessione madre: il suo progetto, l'agente, il modello e la modalità,
e un nuovo worktree ricavato dal ramo della sessione madre. Una riga nomina la sessione madre. Quando
il worktree della sessione madre ha file senza commit, una riga lo dice: restano lì, e la sessione
secondaria parte dall'ultimo commit della sessione madre. Per una sessione madre Claude Code,
**Inizia con la conversazione di questa sessione** (disattivato per impostazione predefinita) avvia
l'agente della sessione secondaria con una copia della conversazione della sessione madre fin lì,
poi il tuo primo messaggio; lavora nel suo worktree, e la conversazione della sessione madre non
cambia. La sua trascrizione lo dice. Una sessione archiviata, o che è essa stessa una sessione
secondaria di una sessione secondaria, non ne avvia nessuna, e la barra di stato dice perché.

**Avviata dall'agente.** Anche l'agente di una sessione può avviare sessioni secondarie, con lo
strumento `start_session` di Editora. L'Agente di Editora lo ha incorporato; gli altri agenti lo
ricevono con gli strumenti MCP di Editora. Prima ti chiede: una scheda nella sua trascrizione,
**Avvia una sessione secondaria «…»**, dice dove lavorerà la sessione secondaria e mostra l'incarico
che l'agente ha scritto per lei. **Avvia** la avvia; **Avvia e consenti per questa sessione** la
avvia e lascia che l'agente di questa sessione ne avvii altre senza chiedere finché l'agente della
sessione non si ferma; **Non ora** dice di no all'agente. Una sessione secondaria avviata da un
agente esegue l'agente e il modello della sessione madre, nella modalità della sessione madre o in
una meno permissiva che ha chiesto, mai in una più permissiva. Non viene aperta per te: compare sotto
la sua sessione madre nella barra laterale. Un agente non può avviarne una quando la sessione ha già
quattro sessioni secondarie che lavorano o ti aspettano, da una sessione secondaria di una sessione
secondaria, o oltre il limite di worktree del progetto; la trascrizione dice perché. Un agente
Claude Code può chiedere che la sessione secondaria parta con la conversazione di questa sessione
(`context: "fork"`); gli altri agenti non possono, e viene detto loro perché. L'agente può anche
inviare messaggi alle sue sessioni secondarie (segnati come provenienti dall'agente della sessione
madre, non da te), ed elencarle. L'agente di una sessione secondaria può inviare un messaggio alla
sua sessione madre, che arriva come nota. Solo tu rispondi alle schede di permesso di una sessione
secondaria, la fermi, la archivi, la elimini o ne fai il merge.

**Proposta dall'agente.** Un agente può anche proporre un seguito senza avviare nulla: una scheda
nella sua trascrizione, **Proposta: …**, dice dove lavorerebbe la sessione secondaria e mostra
l'incarico compresso (**Mostra tutto l’incarico** lo apre). **Avvia** la avvia come se avessi scelto
Nuova sessione secondaria su quella sessione, con l'incarico come primo messaggio e il titolo della
proposta; **Scarta** la lascia cadere. Finché non rispondi, la proposta è elencata attenuata sotto la
sua sessione nella barra laterale come **Proposta: …**; selezionare la riga mostra la scheda, e il
suo menu ha Avvia e Scarta. Una sessione ha al massimo tre proposte aperte, e una proposta se ne va
dopo sette giorni.

**Nella barra laterale**, le sessioni secondarie sono elencate un passo più in dentro sotto la loro
sessione madre. La sessione madre mostra **⑂** e quante ne ha. Fai clic sulla sua freccia, o premi
Left e Right, per comprimerle ed espanderle. **Nascondi sessioni secondarie** e
**Mostra sessioni secondarie** nel suo menu fanno lo stesso. Il punto di una sessione madre compressa
mostra lo stato più urgente della famiglia. Una sessione secondaria che ti aspetta compare sempre in
**Ti aspetta**, come «Sessione madre › Sessione secondaria», anche quando la sua sessione madre è
compressa. Una sessione secondaria la cui sessione madre è archiviata è elencata a sé, con
«da \<madre\>» sulla seconda riga.

**Dove è partita.** Quando una sessione secondaria parte, avviata da te o dall'agente, la
trascrizione della sua sessione madre riceve una scheda in quel punto: il titolo della sessione
secondaria, il suo stato attuale (al lavoro, ti aspetta, finita, non riuscita, inattiva, archiviata
o eliminata) e il suo ramo, con **Apri** e **Apri accanto**. La scheda segue la sessione secondaria:
il suo stato cambia mentre guardi, come nella barra laterale. Non dice nulla all'agente della
sessione madre e non segna la sessione madre come non letta.

**La nota.** Quando il turno di una sessione secondaria finisce, o quando ti aspetta, la trascrizione
della sua sessione madre riceve una nota. La nota mostra il suo titolo e il suo stato, l'inizio del
suo ultimo messaggio, il suo ramo, le righe che ha cambiato e l'ora in cui è arrivata. **Apri**
mostra la sessione secondaria. **Apri accanto** la mostra sull'altro lato della vista divisa.
**Rivedi modifiche** apre le sue modifiche nel pannello Diff. Una sessione madre che non stai
guardando viene segnata come non letta. Una nota che dice che la sessione secondaria ti aspetta è
ambra finché la sessione secondaria non va avanti; poi dice **✓ Risposto**.

**Cosa sente l'agente della sessione madre.** Le note vanno all'agente della sessione madre con il
tuo prossimo prompt alla sessione madre, davanti a esso, segnate come resoconti delle sessioni
secondarie e non come parole tue. Una riga nella trascrizione dice quante ne sono andate. Ogni nota
va una volta sola.

**La sessione madre viene risvegliata.** Quando il turno di una sessione secondaria finisce mentre
la sua sessione madre è inattiva e nessun'altra sessione secondaria della sessione madre sta ancora
lavorando, l'ADE avvia un turno sulla sessione madre con le sole note. La trascrizione dice «Avviato
da 1 resoconto di sessione secondaria, senza un tuo prompt». Al massimo cinque turni del genere si
susseguono; dopo, le note aspettano il tuo prossimo prompt alla sessione madre, e qualsiasi tuo
prompt fa ripartire il conteggio. Anche una sessione madre il cui agente non è in esecuzione nella
finestra dell'ADE aspetta te.

**Intestazioni.** L'[intestazione](#the-session-header) di una sessione madre ha un menu
**Sessioni secondarie** che dice quante lavorano, aspettano, sono finite o non sono riuscite, e apre
una qualsiasi di esse. L'intestazione di una sessione secondaria ha un link
**⑂ Sessione secondaria di …** che riporta alla sua sessione madre.

**Archiviare ed eliminare.** Archiviare una sessione madre chiede se se ne vanno anche le sue
sessioni secondarie: **Archivia tutto** o **Solo questa sessione**. Le sessioni secondarie ancora al
lavoro vengono nominate, e quelle archiviate vengono fermate. Riportare indietro la sessione madre
chiede lo stesso per le sessioni secondarie archiviate con essa. Eliminare una sessione madre elimina
solo la sessione madre a meno che tu non spunti **Elimina anche la sua sessione secondaria**; le
sessioni secondarie conservate diventano sessioni a sé. Ogni worktree viene proposto per la rimozione
come al solito.

Nel pannello Agente IA dell'IDE, l'elenco **Chat** resta piatto: la seconda riga di una sessione
secondaria dice quale sessione l'ha avviata.

## Worktree

Su un progetto in un repository Git, una nuova sessione lavora per impostazione predefinita in un
**worktree Git tutto suo**: un checkout separato del repository, su un nuovo ramo, così le modifiche
dell'agente restano lontane dalla tua copia di lavoro e dalle altre sessioni.

Nella finestra di dialogo Nuova sessione:

- **Worktree proprio** è l'interruttore. La prima sessione di un progetto lo ha attivo; dopo, parte
  come l'ha lasciato l'ultima sessione del progetto.
- **Nome del ramo** segue il prefisso del ramo, `agent/` a meno che tu non lo cambi
  (**Impostazioni → Agente IA → Sessioni dell’ADE → Prefisso del branch del worktree di una nuova
  sessione**; qualsiasi prefisso di ramo Git, o nessuno). Lascialo vuoto e il ramo prende il nome dal
  primo prompt (`agent/fix-login`, poi `agent/fix-login-2` se quello è preso): le sue prime parole
  fino a circa 30 lettere, senza una parola breve come "the" o "in" alla fine, e senza i marcatori
  `#word` del prompt stesso. Un prompt senza lettere latine, per esempio in russo, cinese o hindi,
  prende il nome dalla data e da un breve codice (`agent/2026-12-11-a3f0`). La riga sotto la riga
  del campo dice il nome che il ramo riceverà prima che tu prema **Inizia**. Un nome che scrivi e che
  un ramo ha già viene rifiutato.
- **Ramo di base** (dopo **da**) è il punto da cui parte il ramo: un elenco dei rami del progetto,
  per primo quello che ha estratto, come «main (attivo)». Lascia quello per partire da qualunque
  ramo il progetto abbia estratto quando la sessione parte; scegline un altro, o scrivi un ramo o un
  commit.

La cartella del worktree viene creata **accanto al repository**, con il nome
`<repository>-agent-<name>`, lo stesso posto usato dalle
[chat in worktree](/docs/ai#chats-in-worktrees-of-their-own) dell'IDE. La sessione è elencata sotto
il suo progetto, e la sua riga mostra il ramo. Il worktree è attendibile quando lo è il progetto.

Il worktree parte dall'ultimo commit. Se il tuo progetto ha modifiche non registrate, la prima riga
della sessione dice quante il worktree non ne ha e dove restano.

Se il worktree non può essere creato (la base non è un ramo o un commit, il repository non ha ancora
commit, il nome è preso, o Git non riesce), la barra di stato dice perché, in rosso, e non parte
nulla finché non scegli **Avvia senza worktree**, che avvia la stessa sessione nella cartella del
progetto.

Disattiva **Worktree proprio** perché l'agente lavori direttamente nella cartella del progetto.

Un nuovo prefisso del ramo vale solo per i nuovi worktree. Una sessione trova il proprio worktree e
il proprio ramo tramite il suo record, quindi quelli che ha continuano a funzionare qualunque sia ora
il prefisso.

### Dove viene eseguita una nuova sessione, nel campo del messaggio

Quando avvii una sessione senza primo messaggio (e senza un nome di ramo scritto), dove viene
eseguita resta aperto finché non ne invii uno. Un chip nella riga dei chip del campo del messaggio,
dopo **+**, dice **Cartella del progetto** o **Nuovo worktree da main**; il suo menu offre le due
opzioni, poi i rami del progetto da cui ricavare il worktree, per primo quello estratto. Parte come
l'ha lasciato la finestra di dialogo Nuova sessione. Quando invii il primo prompt, viene creato
allora un nuovo worktree con il nome ricavato da quel prompt; la sessione ci si sposta e il prompt
parte. Se il worktree non può essere creato, il prompt torna nel campo del messaggio e la barra di
stato offre **Avvia senza worktree**. La scelta viene ricordata per progetto, come quella della
finestra di dialogo.

Il chip compare solo prima del primo prompt, e solo per un progetto in un repository Git; dopo,
[il passaggio](#handing-off) sposta una sessione.
**Sessione: Dove gira la sessione…** (nel menu Sessione sotto Ramo) apre il menu del chip dalla
tastiera.

### Preparare un nuovo worktree

Un worktree appena creato ha solo ciò che Git traccia: niente `.env`, niente `node_modules`, niente
output della build. Un progetto può dire di cosa hanno bisogno i suoi worktree in un file che
registra, `.editora/worktree.json` nella cartella del progetto:

```json
{
  "setup": ["npm ci", "cp config.example.json config.json"],
  "teardown": "docker compose down",
  "windows": { "setup": "npm ci" },
  "copy": [".env*", "config/local.yml"],
  "ports": "3000-3099"
}
```

- **`setup`** viene eseguito in ogni nuovo worktree prima del primo turno dell'agente: un comando o
  un elenco, tramite la tua shell (`bash`, o `cmd` su Windows). Il primo comando che fallisce lo
  termina.
- **`teardown`** viene eseguito nel worktree appena prima che Editora lo rimuova (quando archivi o
  elimini la sessione, o ripulisci i worktree). Viene fermato dopo due minuti, e un errore non
  conserva mai il worktree.
- **`windows`** contiene un `setup` o un `teardown` da usare invece su Windows.
- **`copy`** elenca pattern glob di file da copiare dalla cartella del progetto nel nuovo worktree
  quando non li ha: i file che Git ignora, come `.env`. `*` resta in una cartella, `**` attraversa le
  cartelle; un glob che nomina una cartella la copia tutta. Un file che il worktree ha già non viene
  mai sovrascritto, e i link non vengono copiati.
- **`ports`** è un intervallo (o una sola porta). Ogni sessione riceve da esso una porta propria,
  che nessun'altra sessione tiene e su cui nulla è in ascolto, come variabile d'ambiente
  `EDITORA_PORT`: la vedono l'agente e ogni comando che esegue, e così la preparazione, lo smontaggio
  e ciò che avvii dal pannello Esegui della sessione. Di' al tuo server di sviluppo di ascoltare su
  di essa (`npm run dev -- --port $EDITORA_PORT`) e due sessioni possono eseguire l'app
  contemporaneamente.

Mentre la preparazione è in corso, la trascrizione della sessione la mostra come un passo, il suo
output è nel [pannello Esegui](#run) sotto **In esecuzione** (con **Log** e **Arresta**), e il primo
prompt aspetta. Quando ha finito, il prompt parte. Se fallisce, la trascrizione lo dice con il codice
di uscita e dove si trova il suo output, e la sessione parte comunque. La preparazione viene fermata
dopo 30 minuti.

Sono comandi dal repository, eseguiti con i tuoi permessi, quindi Editora non usa nulla del file
finché non valgono entrambe:

- **il progetto è attendibile**; se non lo è, Editora chiede prima, come farebbe l'agente della
  sessione; e
- **hai approvato proprio questo file.** La prima volta che un worktree del progetto lo usa, e di
  nuovo ogni volta che il file cambia, Editora mostra i comandi, i glob e le porte e chiede una
  volta. **Esegui preparazione** lo approva; **Annulla** non esegue nulla, e il prossimo nuovo
  worktree chiede di nuovo.

Il file viene sempre letto dalla cartella del progetto, mai dal worktree, così un agente non può
cambiare ciò che viene eseguito. Revocare l'attendibilità di una cartella ne dimentica anche
l'approvazione.

### Rimuovere un worktree

Quando archivi o elimini una sessione che ha un worktree, Editora controlla cosa contiene il worktree
e chiede. **Annulla** è sempre la scelta predefinita.

- **Niente da perdere** (nessuna modifica non registrata, nessun commit solo sul suo ramo):
  **Rimuovi worktree** rimuove la cartella e il suo ramo.
- **Contiene lavoro**: la domanda nomina la cartella e il ramo e dice cosa andrebbe perso: modifiche
  non registrate, commit che nessun remote ha, o entrambi. **Elimina worktree** rimuove la cartella
  e, con essa, le modifiche non registrate. Un ramo con commit propri viene sempre conservato.

In ogni caso, la domanda nomina anche i file ignorati del worktree (come
`.env`), perché se ne vanno con la cartella.

Rispondi di no e il worktree resta. L'annullamento di un'archiviazione riporta la sessione, e
conserva il worktree se annulli prima di rispondere; un worktree già rimosso a quel punto resta
rimosso. Prima che se ne vada, Editora conserva lo stato del worktree, e riaprire la sessione ricrea
il worktree da esso. Se nel frattempo il suo ramo è andato avanti, il worktree torna dov'era, su un
HEAD staccato, e la barra di stato offre di estrarre il ramo.

Quando la cartella del progetto non è ancora attendibile, la prima sessione in un worktree chiede
una volta se rendere attendibili il progetto e i worktree dei suoi agenti; i worktree creati dopo
non chiedono nulla.

### Ripulire i worktree

**Sessione → Worktree → Ripulisci i worktree…** (**Sessione: Ripulisci i worktree…** nella palette
dei comandi) elenca ogni worktree dell'agente creato da Editora, in ogni progetto: la sua sessione (o
*nessuna sessione*, quando la sessione è stata eliminata), lo stato della sessione, il ramo, quando
è cambiato l'ultima volta, la sua dimensione su disco, e cosa perderebbe la sua rimozione. L'elenco
si riempie man mano che ogni worktree viene letto; le dimensioni arrivano per ultime. La riga sotto
l'elenco le somma.

- I worktree la cui sessione è archiviata o non c'è più e che non contengono niente da perdere
  vengono spuntati per te.
- Un worktree che contiene lavoro (modifiche non registrate, commit che nessun remote ha) non viene
  mai spuntato per te, e la sua ultima colonna dice cosa andrebbe perso. Spuntalo tu e **Rimuovi**
  chiede ancora una volta, nominandoli uno per uno.
- Il worktree di una sessione fissata o in esecuzione, o uno su cui è aperta una finestra IDE, è
  elencato ma non si può spuntare; passa sopra la sua riga per leggere perché.

**Rimuovi** prende i worktree spuntati uno alla volta, ognuno nel modo in cui l'archiviazione ne
rimuove uno: prima il suo stato viene conservato in un'istantanea, e un ramo con commit propri viene
conservato. Una riga sotto l'elenco dice quale se ne sta andando. **Annulla** durante una rimozione
si ferma dopo il worktree in corso. Space spunta la riga selezionata dalla tastiera.

### L'intestazione della sessione

Una riga sopra la trascrizione dice dove lavora la sessione:

- **In un worktree**: il progetto, il ramo di base → il ramo del worktree, e **+N −M**, le righe
  aggiunte e rimosse rispetto alla base, comprese le modifiche non registrate. I numeri seguono le
  modifiche dell'agente, un attimo dopo che si sono assestate.
- **Nella cartella del progetto**: il progetto e il suo ramo.

Fai clic sul ramo per copiarne il nome; la barra di stato lo dice. **Rivedi** apre la
[modalità revisione](#review-mode) sulle modifiche della sessione. Il menu **Ramo** contiene
**Commit…**, i modi per riportare indietro il lavoro, **Apri PR…** (e **Correggi i check** mentre un
check della sua pull request fallisce), il passaggio, e **Apri worktree nell’IDE**, che apre quella
cartella in una finestra IDE. Su una sessione nella cartella del progetto contiene **Commit…**, il
passaggio e **Apri progetto nell’IDE**. Quando la sessione ha una pull request, il suo
[banner](#pr) sta subito
sotto questa riga.

Dopo uno squash o un cherry-pick, i numeri contano solo ciò che è cambiato da allora: il lavoro
compresso è già nella base. Un comando che non può agire in quel momento è in grigio nei menu e
nella palette, e il suo tooltip dice perché. Quando la riga è stretta, come nella vista divisa, il
ramo e il menu **Ramo** restano; il resto fa spazio, e **Rivedi** passa nel menu.

#### Il percorso verso il merge

Dopo lo stato della sessione, una sessione in un worktree mostra a che punto è il suo ramo sulla
strada verso il merge: **Al lavoro** · **Revisione** · **Commit fatto** · **PR aperta** ·
**Unita**. I passi superati sono colorati, il passo a cui si trova ora è pieno, quelli ancora da
venire sono grigi.

- **Al lavoro**: l'agente sta lavorando, o non ha ancora cambiato nulla.
- **Revisione**: dei file sono cambiati, e alcuni non hanno un commit.
- **Commit fatto**: ogni file cambiato ha un commit sul ramo.
- **PR aperta**: la pull request della sessione è aperta.
- **Unita**: la sua pull request è stata unita, o hai fatto il merge del ramo dall'intestazione.

Fai clic su **Revisione** o **Commit fatto** per aprire la modalità revisione, su **PR aperta** o
**Unita** per aprire il [pannello PR](#pr). Quando la riga è stretta, resta solo il passo attuale.
Una sessione nella cartella del progetto non ha un percorso.

Prima del commit, tra **Revisione** e **Commit fatto** può comparire un passo ambra **Fuori dal
compito**, con un numero. Elenca i file modificati dalla sessione che sembrano estranei a ciò che le
è stato chiesto, ognuno con il motivo:

- **Elenco dei rischi**: il percorso è nel `.github/risk-paths.txt` del progetto, se ne ha uno (le
  sue intestazioni `[group]`, i glob e le righe `!`).
- **Configurazione di CI, build o rilascio**: workflow, `pom.xml`, `build.gradle`,
  `package.json`, `Makefile`, un `Dockerfile` e simili.
- **File di lock**: `package-lock.json`, `yarn.lock`, `Cargo.lock`, `go.sum` e i lock degli altri
  gestori di pacchetti.
- **File generato**: file minificati, source map, codice generato, e qualsiasi cosa sotto
  `node_modules/` o in una `dist/`, `build/` o `target/` di primo livello.
- **Solo formattazione**: la modifica riguarda solo gli spazi bianchi, come rientri, spaziature o
  a capo.
- **Non nel piano**: il piano della sessione nomina alcuni dei file modificati, ma non questo.

Ogni file ha **Annulla file**, che lo riporta com'è nel ramo base (con **Annulla** nella barra di
stato), e **Mantieni**, che lo nasconde per questa sessione. Un file creato dalla sessione non si
può annullare qui; eliminalo se non c'entra. Il passo avvisa soltanto: **Commit** funziona sempre.

Accanto, un passo ambra **Lasciati indietro** compare quando le modifiche della sessione hanno
aggiunto commenti TODO, FIXME, XXX, HACK o NOTE o test saltati (`@Disabled`, `@Ignore`,
`it.skip(`, `pytest.skip(`, `t.Skip(` e simili). Legge le modifiche del ramo da Git, con commit o
no, quindi dice lo stesso dopo un riavvio di Editora; le righe che il ramo base aveva già non
contano. Fai clic per l'elenco: una riga apre il pannello Diff, nella vista del **ramo**, su
quella modifica, e **Chiedi all’agente di completarli o rimuoverli** mette nel campo del messaggio un
prompt con l'elenco, da leggere e inviare. Il prompt chiede all'agente di conservare un commento
NOTE che spiega soltanto qualcosa. È solo un avviso: puoi comunque fare il commit, e la domanda di
**Commit…** riporta lo stesso numero. Il passo si nasconde quando non è rimasto indietro nulla. Un
agente può controllare da sé lo stesso elenco con l'opzione `added_by_session` dello strumento
`todo_scan`.

#### Altre cartelle

Una sessione della CLI di Claude Code può lavorare in più cartelle oltre la sua: una libreria accanto
all'app, un repository di documentazione. Aggiungile in **Nuova sessione** (**Cartelle aggiuntive →
Aggiungi…**) o più tardi con **Aggiungi cartella…** nel menu **Ramo** o in **Sessione → Agente**
(**Sessione: Aggiungi cartella…** nella palette); **Rimuovi cartella…** ne toglie una.
Ogni cartella viene prima resa attendibile, con la stessa domanda della cartella della sessione
stessa. L'agente le riceve come `--add-dir` quando parte: la CLI non può riceverne una mentre è in
esecuzione, quindi l'agente di una sessione inattiva riparte al tuo prossimo prompt, e quello di una
sessione occupata dopo il suo turno. Il tooltip del progetto nell'intestazione le elenca. Gli altri
agenti non hanno modo di ricevere cartelle aggiuntive tramite ACP, quindi per loro i comandi sono in
grigio, e lo dicono.

#### Strumenti e server MCP

**Strumenti e server MCP…** (il menu **Ramo**, **Sessione → Agente**, o
**Sessione: Strumenti e server MCP…**) apre un riquadro a comparsa sull'intestazione: se l'agente ha
gli strumenti propri di Editora, poi ogni server MCP che l'agente comunica con il suo stato:
connesso, in connessione, non riuscito (il tooltip dice perché), accesso richiesto, o spento. Per
Claude Code ognuno ha un interruttore **Attivo**; la CLI conserva l'interruttore per questa cartella,
così anche le sessioni successive qui partono con esso. Gli altri agenti non comunicano i loro server
tramite ACP, e il riquadro lo dice.

### Commit

**Commit…** (nel menu **Ramo**, nel menu **Sessione** e nella palette dei comandi) fa il commit di ciò
che la sessione ha cambiato, sul suo ramo: nel suo worktree, o nella cartella del progetto per una
sessione che lavora lì. Non riporta nulla nella base e non fa mai il push.

La domanda elenca i file cambiati, ognuno spuntato: togli la spunta a uno per lasciarlo fuori dal
commit. Il messaggio di commit è compilato per te: il titolo della sessione come prima riga, poi
l'inizio dell'ultima risposta dell'agente. Cambialo come vuoi; sotto, un contatore dice quanto è
lunga la prima riga e diventa un avviso oltre i 72 caratteri, dove Git e le forge la tagliano. Se una
finestra IDE ha modifiche non salvate a file di quella cartella, la domanda lo dice: il commit prende
ciò che è su disco. Se le modifiche della sessione hanno aggiunto commenti TODO, FIXME, XXX, HACK o
NOTE o test saltati, la domanda dice quanti, come fa il passo **Lasciati indietro** del percorso
verso il merge (nella cartella del progetto: quelli in ciò di cui stai facendo il commit). È solo un
avviso: **Commit** funziona comunque.

Il commit esegue gli hook del repository, come un commit nell'IDE. Se un hook pre-commit fallisce,
non viene fatto alcun commit e una finestra mostra cosa ha detto l'hook. Il commit non modifica mai
un commit esistente (amend) e non salta mai gli hook. È in grigio mentre l'agente lavora, e se un
file è cambiato mentre la domanda era aperta, non viene fatto alcun commit: guarda di nuovo ed
eseguilo di nuovo. Dopo, il **+N −M** dell'intestazione e il [pannello Diff](#diff) vengono riletti.
Puoi anche fare il commit dalla [modalità revisione](#review-mode), con il messaggio che hai scritto
lì.

### Modalità revisione

**Rivedi** nell'intestazione della sessione (o **Sessione: Rivedi le modifiche**, **Rivedi** nel
riepilogo di un turno, o **Apri revisione** nel pannello Diff) stende l'intera revisione sopra il
centro della finestra. Il pannello laterale nel frattempo si chiude; l'elenco delle sessioni resta.
Premi **Esc**, fai clic su **Indietro**, o esegui di nuovo Rivedi per tornare alla trascrizione, con
il pannello laterale com'era.

![La modalità revisione: i file cambiati a sinistra, il diff con un commento sotto la sua riga, e a destra il riepilogo, il messaggio di commit e Commit, Push e Apri PR](/screenshots/docs/ade-review-mode.png "La modalità revisione su una sessione in un worktree.")

- **In alto**, cosa confrontare: il ramo, le modifiche non registrate, le modifiche dell'agente non
  ancora tenute, o un turno, come nel [pannello Diff](#diff). Un commit aperto dal
  [pannello PR](#pr) mostra ciò che quel commit ha cambiato, con il suo nome in alto. Serve solo a
  leggere: Mantieni, Annulla, Segna come revisionato e i commenti non sono offerti. Scegli un
  ambito in alto per uscirne.
- **A sinistra**, i file cambiati, ognuno con `+` (nuovo), `−` (eliminato) o
  `●` (cambiato), il suo `+N −M` e una spunta una volta rivisto. Scrivi nel filtro per trovarne uno;
  fai clic su uno per mostrarlo nel diff.
- **Al centro**, il diff, con i numeri di riga. Tieni, Annulla, Segna come rivisto e i loro tasti
  sono quelli del pannello Diff. Per commentare una riga, fai doppio clic su di essa, o premi `C` (o
  **Commenta** su un blocco) per la prima riga modificata del blocco; scrivi il commento e premi
  **Commenta** (`Ctrl+Enter`, `⌘↩` su macOS). È un commento di revisione, come nell'IDE, e compare
  sotto la sua riga.
- **A destra**, ciò che l'agente ha detto di aver fatto, poi:
  - **Invia N commenti all’agente**: ogni commento aperto sui file della sessione, come un unico
    prompt.
  - **Segna tutto come rivisto**: ogni file elencato.
  - **Messaggio di commit**: scritto per te dal titolo della sessione e dall'ultima risposta
    dell'agente. Modificalo come vuoi; **Riscrivi bozza** lo scrive di nuovo.
  - **Commit…**, **Push…** e **Apri PR…**: gli stessi del menu **Ramo**, ognuno chiedendo prima. Sono
    in grigio mentre l'agente lavora, e Apri PR una volta che la sessione ha una pull request; il
    motivo compare sotto di essi.

### Riportare indietro il lavoro

Su una sessione in un worktree, il menu **Ramo** (e i comandi **Sessione** con gli stessi nomi)
riporta il lavoro sul ramo di base:

- **Merge nella base…** aggiunge un commit di merge, o un unico commit **compresso**. La domanda
  offre entrambi e propone quello che hai scelto l'ultima volta per il progetto.
- **Cherry-pick sulla base…** copia i commit del ramo sulla base uno per uno, mantenendone gli
  autori.
- **Push del ramo…** fa il push del ramo sul suo remote, impostandone l'upstream la prima volta,
  come fa il push dell'IDE.

Ognuno chiede prima, e la domanda elenca i commit, i file che cambiano, e dove è estratto il ramo di
base: da nessuna parte, in una cartella pulita, o in una cartella con modifiche non registrate ad
altri file, che restano come sono. Le modifiche non registrate nel worktree vengono prima registrate
con un commit sul suo ramo; la domanda lo dice, e **Push del ramo…** le nomina. Il loro messaggio di
commit è un campo nella domanda, compilato con il titolo della sessione: cambialo lì. Il commit di
uno squash parte con lo stesso messaggio (con un commit di merge e niente di non registrato, il campo
aspetta finché non scegli lo squash). Nessuno di questi viene eseguito mentre è in corso il turno
dell'agente, e se il worktree cambia mentre la domanda è aperta, non arriva nulla: guarda di nuovo ed
eseguilo di nuovo.

Niente resta mai a metà merge. Se il merge o un commit andrebbero in conflitto, o la cartella in cui
è estratta la base ha modifiche non registrate agli stessi file, Editora dice perché e non cambia
nulla: fai prima il merge della base nel ramo (o chiedilo all'agente), o registra lì quelle
modifiche con un commit.

Dopo un merge, l'intestazione dice **Merge eseguito in** seguito dalla base, e la barra di stato
offre **Archivia e rimuovi worktree…**.

### Il passaggio

Una sessione può spostarsi tra la cartella del progetto e un worktree, in entrambe le direzioni, e
continuare lì con la stessa conversazione:

- **Passa a un worktree…**, su una sessione nella cartella del progetto, crea un worktree e ci porta
  le modifiche non registrate del progetto. La cartella del progetto resta pulita.
- **Passa alla cartella del progetto…**, su una sessione in un worktree, riporta i commit e le
  modifiche del worktree nella cartella del progetto come modifiche non registrate, perché tu le
  riveda e ne faccia il commit. La cartella del progetto deve essere pulita, e le modifiche non
  devono entrare in conflitto con essa; altrimenti non si sposta nulla e la barra di stato dice
  perché. Il worktree resta finché non lo rimuovi.

Una sessione si sposta solo tra un turno e l'altro, e solo quando nessuna finestra IDE ha file non
salvati nella cartella che lascia. Una sessione con un agente diverso dall'Agente di Editora può
spostarsi solo prima del suo primo prompt: questi agenti tengono la loro sessione nella cartella in
cui sono partiti.

## Il campo del messaggio

Il riquadro del prompt sotto la trascrizione è un'unica scheda arrotondata. Al suo interno,
dall'alto: ciò che hai allegato, come chip; il campo («Chiedi all’agente, o digita @ per un file…»);
poi una riga di chip:

- **+** apre un piccolo menu: **Allega file…**, **Allega immagine…** e
  **Menziona un file** (che scrive `@` per te).
- Prima del primo prompt, dove viene eseguita la sessione (vedi
  [Dove viene eseguita una nuova sessione, nel campo del messaggio](#where-a-new-session-runs-in-the-composer)).
- L'agente della sessione. Una sessione conserva il suo agente; avvia una nuova sessione per un
  altro.
- Il modello e la modalità, ognuno un menu (vedi
  [Modalità e modello](#mode-and-model)), e l'impegno quando l'agente offre dei livelli
  (**Impegno: Alto**).

A destra della riga ci sono l'anello del contesto (vedi
[Contesto e utilizzo](#context-and-usage)) e un pulsante rotondo:

| Il pulsante | Quando | Cosa fa |
| --- | --- | --- |
| ↑ **Invia** | nessun turno è in corso | Invia il prompt (Enter) |
| ■ **Ferma** | un turno è in corso e il campo è vuoto | Ferma il turno (Esc); i prompt in coda aspettano |
| **In coda** (↑ con una piccola pila) | un turno è in corso e hai scritto qualcosa | Mette in coda il prompt (Enter); in una sessione Claude Code impostata per inviare durante il turno, è **Invia** e invia nel turno |

Passa sopra il campo per vedere i suoi tasti:

| Tasto | Cosa fa |
| --- | --- |
| Enter | Invia il prompt (**Invia**); mentre un turno è in corso, lo mette in coda (o, in una sessione Claude Code, lo invia nel turno: vedi [La coda](#the-queue)) |
| Shift+Enter | Una nuova riga |
| Esc | Ferma il turno in corso (**Ferma**); i prompt in coda aspettano |
| `@` | Menziona un file, un simbolo o le modifiche Git |
| `/` | I comandi propri di Editora, poi quelli dell'agente |
| ↑ / ↓ | I tuoi prompt precedenti in questa sessione (in un campo vuoto) |

`Ctrl+Shift+J` (**Sessione → Vai al messaggio**) porta il focus nel campo del messaggio da qualsiasi
punto della finestra. Quando la sessione è eseguita in una finestra IDE, il campo del messaggio lo
dice, e ciò che invii va all'agente di quella finestra.

Il riquadro del prompt cresce con ciò che scrivi, fino a circa il 40 % della colonna; un prompt più
lungo scorre al suo interno.

Quando la riga dei chip è corta, per esempio con un pannello laterale aperto o in un lato della vista
divisa, il chip dell'agente viene nascosto; la riga della sessione nella barra laterale nomina
comunque il suo agente. **+**, i chip del modello e della modalità e il pulsante rotondo restano
interi.

### Menzioni, allegati e comandi

Come nel pannello dell'agente dell'IDE:

- Scrivi `@` per menzionare uno dei file o dei simboli della cartella della sessione, o le sue
  modifiche Git; l'agente riceve ciò che menzioni insieme al prompt. Il primo `@` in una cartella la
  legge, quindi una cartella grande richiede un momento; nel frattempo l'elenco dice
  **Ricerca dei file in** seguito dalla cartella. Una sessione senza cartella non ha niente da
  menzionare: l'elenco lo dice, e allora alleghi dei file.
- Scegli **+ → Allega file…** o **+ → Allega immagine…**, incolla file o un'immagine (uno
  screenshot), o trascina sul campo file o un'immagine da un browser web per allegarli.
  Un'immagine compare come miniatura sopra il campo (fai clic su di essa per vederla intera),
  ogni altro file come chip; × o Backspace in un campo vuoto toglie l'ultimo.
  Il prompt nella trascrizione dice cosa è stato inviato con esso, e mostra un'immagine allegata come
  miniatura.
- Scrivi `/` prima per i comandi propri di Editora: `/new` (una nuova sessione), `/side`
  (una sessione secondaria da questa), `/model`, `/mode`, `/review` e `/undo`
  (le modifiche dell'ultimo turno), `/rewind` (a un prompt precedente) e `/copy` (l'ultima risposta).
  Seguono i comandi propri dell'agente (il `/compact` di Claude Code, per esempio). Finché l'agente
  non è partito e non li ha offerti, l'ultima riga dell'elenco lo dice.
- ↑ in un campo vuoto riporta i tuoi prompt precedenti in questa sessione.

### La coda

Scrivi mentre l'agente lavora e il pulsante rotondo diventa **In coda**: premilo o premi Enter e il
prompt aspetta in una coda sopra la scheda, una riga compatta ciascuno (il prompt tagliato a una
riga; passaci sopra per leggerlo tutto). Parte quando il turno finisce, uno alla volta, in ordine.
Ogni prompt in coda ha **Invia ora** (ferma il turno e invia prima questo), **Modifica** (torna nel
campo) e **Rimuovi**.

**Invia durante il turno.** In una sessione Claude Code, mentre un turno è in corso, un prompt in
coda ha anche **Invia durante il turno**. Il prompt va subito all'agente, senza fermarlo: l'agente lo
riceve al suo passo successivo (dopo lo strumento che sta eseguendo, per esempio) e il turno prosegue
con esso. La trascrizione lo mostra come tuo prompt, segnato **Inviato durante il turno**, e la
risposta dell'agente lo segue. Ciò che hai allegato o menzionato va con esso, come con qualsiasi
prompt. Se il turno finisce prima che l'agente lo riceva, il prompt torna in testa alla coda e viene
inviato come turno successivo. Un prompt inviato durante un turno fa parte di quel turno: riavvolgi
fino al prompt proprio del turno per ritirarlo. Dalla tastiera, **Sessione: Invia il primo prompt in
coda durante il turno** nella palette dei comandi fa lo stesso per il primo prompt in coda.

Perché Enter lo faccia per ogni prompt che invii mentre un turno è in corso, imposta
**Impostazioni → Agente IA → Sessioni dell’ADE → Mentre un turno è in corso, Invio** su **Lo invia durante il turno** (il
predefinito è **Mette il prompt in coda**). Gli altri agenti non hanno modo di ricevere un prompt
durante un turno: i loro prompt in coda non hanno **Invia durante il turno**, il tooltip di
**Invia ora** dice perché, ed Enter mette sempre in coda.

**Ferma** (il pulsante rotondo con il campo vuoto, o Esc) mette in pausa la coda: il turno finisce,
i prompt in coda restano, e sopra di essi compare **Coda in pausa**; non viene inviato nulla. Anche un
turno che non riesce mette in pausa la coda, perché ciò che hai messo in coda potrebbe dipendere da
esso. Per proseguire, premi **Invia ora** su un prompt, che lo invia e poi invia il resto, o invia un
nuovo prompt dal campo, che parte per primo e la coda lo segue. **Modifica** e **Rimuovi**
funzionano mentre è in pausa.

Se l'agente si è fermato, la coda aspetta te: **Invia ora** rimette il prompt nel campo e riavvia
l'agente, e Enter lo invia.

La coda viene conservata con la sessione. Chiudi l'ADE (o Editora) con dei prompt in coda e li
ritrovi quando riapri la sessione, in pausa sotto **Coda in pausa**: dopo un riavvio non parte nulla
da solo. Vengono conservati anche i prompt che hai inviato, quindi **Up** in un campo vuoto li
richiama ancora.

### Compattazione e Decisioni

Quando il contesto dell'agente si riempie, l'agente lo *compatta*: riassume la conversazione fin lì
e prosegue dal riassunto. La trascrizione mostra dove è successo con un divisore: **Contesto
compattato** (o **Contesto compattato con /compact** quando l'hai chiesto tu), con quanti token
conteneva il contesto prima e quando. Lo segnalano sia Claude Code sia l'Agente di Editora.

Un riassunto può perdere ciò che hai deciso. Così la sessione tiene un suo breve elenco
**Decisioni**:

- le risposte che hai dato alle domande dell'agente,
- i piani che hai approvato o rimandato indietro,
- gli strumenti che hai consentito per sempre (**Consenti sempre**) o rifiutato,
- e qualsiasi tuo messaggio che fissi: passa il mouse su un tuo prompt e premi il pulsante di
  fissaggio nella riga sotto di esso (o fai clic destro su di esso e scegli **Fissa nelle
  Decisioni**).

Dopo una compattazione, il prossimo prompt che invii porta l'elenco all'agente una volta, prima
delle tue parole, e una riga sotto il tuo prompt lo dice. Il prompt successivo parte senza.
L'elenco tiene le sue decisioni più recenti entro 2.000 caratteri; un messaggio lungo viene tagliato
quando lo fissi. È conservato con la sessione, quindi sopravvive anche alla chiusura dell'ADE.

Il pannello [Piano](#plan) mostra l'elenco sotto il piano, con cosa è stata ogni decisione; **×** ne
toglie una.

### Contesto e utilizzo

Accanto al pulsante rotondo, un piccolo anello si riempie man mano che la sessione usa la finestra di
contesto dell'agente, in ambra dall'80 % e in rosso dal 95 %; il suo tooltip riporta la quota, i
token e quanto è costata la sessione, quando l'agente lo dice.

Fai clic sull'anello, o esegui **Sessione: Mostra uso del contesto** (Sessione → Agente), per vedere
cosa riempie la finestra. Con Claude Code ottieni una barra e una riga per parte, come le elenca il
suo comando `/context`: il prompt di sistema, gli strumenti di sistema, gli strumenti MCP, i file di
memoria, le skill, i messaggi, il buffer tenuto libero per la compattazione e lo spazio libero,
ognuno con i suoi token e la sua quota. Una nuova sessione li mostra prima del tuo primo prompt, e
vengono riletti dopo ogni turno. Gli altri agenti comunicano solo il totale. Premi Esc o fai clic
altrove per chiuderlo.

### Limiti di utilizzo di Claude

Con Claude Code, il fondo della barra laterale mostra quanto del tuo piano Claude è usato, come fa
Claude Code Desktop: il **Limite di 5 ore** (*5 h*) e il **limite settimanale** (*Settimana*),
ognuno come quota. Sono i limiti di Claude, non le sessioni dell'ADE. Fai clic, o premi Enter su di
esso, per una riga per limite con la sua barra e quando si azzera, l'ora in cui i valori sono stati
letti, e se l'utilizzo extra è attivo.

Oltre una soglia di avviso i valori diventano ambra e, in una sessione Claude Code, una riga sopra il
campo del messaggio dice quanto di quale limite è usato e quando si azzera («Piano Claude: 91% del
limite settimanale usato»); al limite diventano rossi e la riga dice che il limite è raggiunto
(«Piano Claude: limite di 5 ore raggiunto»). Le sessioni di altri agenti non mostrano una riga del
genere: i limiti sono di Claude.

I valori arrivano con le risposte stesse di Claude Code, quindi Editora non chiede nient'altro al tuo
account per averli. Compaiono una volta che una sessione Claude Code o un'azione IA ha risposto da
quando Editora è partito, e gli altri agenti non vi aggiungono nulla.

### Modalità e modello

Nella riga dei chip del campo del messaggio, due chip mostrano il **modello** e la **modalità** della
sessione. La modalità dice fin dove l'agente può spingersi senza chiedere: per Claude Code, **Chiedi**
chiede prima di ogni modifica e comando, **Modifica** cambia i file senza chiedere, **Piano** si
limita a guardare e pianificare, e **Auto** decide da sé ogni permesso. Altri agenti elencano le
proprie modalità e i propri modelli. Fai clic su un chip, o raggiungilo con Tab e premi Space, per
sceglierne un altro; il chip si aggiorna quando l'agente cambia da solo (dopo che approvi un piano,
per esempio).

- **Scegli modalità…** (`Ctrl+Alt+.`, `⌥⌘.` su Mac) e **Scegli modello…** aprono le stesse scelte in
  un selettore; **Modalità successiva** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) passa alla modalità
  successiva, come fa Shift+Tab in Claude Code. Sono in **Sessione → Agente**.
  Shift+Tab di per sé continua a spostare il focus indietro.
- Una modalità che salta le richieste di approvazione (Auto, bypass) è in ambra con ⚠: l'agente
  agisce senza chiederti nulla.
- Quando l'agente offre un livello di ragionamento, un terzo chip, **impegno** (dice
  **Impegno: Alto**, per esempio), lo sceglie.
  Per Claude Code elenca i livelli che il modello della sessione supporta (**Basso**,
  **Medio**, **Alto**, **Molto alto**, **Massimo**), dopo **Predefinito**, il livello proprio di
  Claude Code per il modello. Una scelta ha effetto dalla richiesta successiva dell'agente, e la
  sessione la conserva: quando la riapri, Claude Code parte con lo stesso livello.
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
Mentre leggi più in alto e arriva altro, in basso a destra compare **↓ Ultimi**; diventa ambra,
**↓ Ti sta aspettando**, quando un permesso o un piano ti aspetta, e la vista resta dove stai
leggendo. Fai clic, o premi Enter su di esso, per andare alla fine. Una sessione molto lunga tiene in
vista i suoi turni più recenti; la sua prima riga dice allora che quelli precedenti non sono
mostrati, e **Cerca nelle sessioni** li trova nel log.

#### Turni

Ogni turno di una sessione si legge in quattro parti, in una colonna larga più o meno come una
pagina:

1. **Il tuo prompt**, come un fumetto sulla destra.
2. **Cosa ha fatto l'agente**, in una riga. Mentre il turno è in corso, la riga sotto la trascrizione
   dice cosa sta facendo l'agente in quel momento, da quanto è in corso il turno e quanti passi ha
   fatto (*Modifica README.md · 0:07 · 3 passi*), o *Ti sta aspettando* mentre un permesso o un piano
   aspetta la tua risposta. Quando il turno finisce, la riga dice cosa ha fatto, per esempio
   *Ha lavorato 41 s · ha letto 3 file · ha eseguito `mvn test` · ha modificato 1 file*. Fai clic
   sulla riga, o raggiungila con Tab e premi Enter o Space, per vedere sotto di essa le chiamate agli
   strumenti, i ragionamenti e i subagenti dell'agente; fallo di nuovo per comprimerli.
3. **La risposta dell'agente.**
4. **Un piè di pagina**: un chip per ogni file che il turno ha cambiato, con le righe aggiunte e
   rimosse, poi **Rivedi**, **Annulla**, se la modifica è stata verificata (vedi
   [Verificato o non verificato](#checked-or-not-verified)), quanto è durato il turno, e un pulsante
   per copiare la risposta. Fai clic su un chip per vedere la modifica di quel file in questo turno
   nel pannello [Diff](#diff).

Quando uno dei passi dell'agente non è riuscito, la riga mostra ✗ e lo dice, e i passi restano
aperti su quello non riuscito. Per vedere aperti i passi di ogni turno, mentre è in corso e dopo,
attiva **Espandi sempre il lavoro dell’agente** in **Impostazioni → Agente IA → Sessioni dell’ADE**.
Anche **Vista della trascrizione Ogni passo** li mostra tutti aperti.

Un prompt lungo (oltre 15 righe o 2.000 caratteri) mostra le sue prime righe, con
**Mostra tutto il prompt** sotto, e **Comprimi il prompt** lo comprime di nuovo.

Il link a un file nella trascrizione (nella scheda di uno strumento o in una risposta) mostra quel
file nel pannello [Diff](#diff) quando l'agente lo ha cambiato e non lo hai ancora rivisto;
qualsiasi altro file si apre in una finestra IDE. Shift+clic, o Shift+Enter, lo apre sempre in una
finestra IDE. Un turno che ha cambiato molti file mostra i primi otto chip nel suo piè di pagina, poi
**+N altri**, che mostra il resto.

Il codice nella trascrizione usa i colori di sintassi del tema del tuo editor: le righe che mostra
una scheda Write o Edit (nel linguaggio del file, anche le righe rimosse, ognuna ancora segnata
`+` o `-`), un blocco di codice in una risposta (secondo il suo tag di linguaggio; uno senza tag solo
quando è chiaramente JSON, XML o HTML), e l'output di uno strumento quando è JSON, XML o HTML. Tutto
il resto resta semplice, e così un blocco molto lungo finché non è completo.

Punta un prompt o una risposta (o raggiungilo con Tab) per mostrare la riga sotto di esso: quando è
stato inviato (punta l'ora per la data completa), **Copia**, e su un prompt
**Copia nel compositore** (mette il suo testo nel campo del messaggio, dopo ciò che hai scritto) e
**↶** (vedi [Riavvolgere fino a un prompt](#rewinding-to-a-prompt)). Una sessione riaperta conserva
le sue ore; una che il suo agente ha riprodotto le mostra per i prompt che riesce ad abbinare.

Mentre un turno è in corso, l'elenco attuale delle attività dell'agente è fissato sopra la
trascrizione (*Attività · 2 di 4*), e si comprime in una riga quando il turno finisce.

Quando l'agente ha un piano da farti approvare, la trascrizione lo mostra in un'unica
**scheda del piano**: il piano stesso (le prime 20 righe, tagliate dove finisce un paragrafo, una voce
di elenco o un blocco di codice, con **Mostra tutto il piano** per uno più lungo e
**Comprimi il piano** per comprimerlo di nuovo), poi **Implementa**, **Approva soltanto**,
**Rifiuta** e **Apri il piano**. Un agente che chiede con parole sue, come fa Claude Code, ha quelle
risposte sotto **Altro**. Un piano scritto in modalità piano è la risposta appena sopra la scheda.
Una volta che rispondi, i pulsanti spariscono e la scheda dice che cosa è stato del piano
(*l’agente lo realizza*, *il tuo prossimo prompt avvia il lavoro*, *Piano rifiutato*); il piano resta
lì da rileggere. Il piano aspetta finché non rispondi, anche mentre guardi un'altra sessione, e
l'agente nel frattempo non viene fermato. Anche scegliere un'altra modalità nel campo del messaggio
conta come risposta. Ogni turno che ha cambiato file finisce con un riepilogo: **Tieni tutto** segna
ogni file come rivisto, **Rivedi** apre il pannello [Diff](#diff) su quel turno, **Annulla** rimette
a posto i file del turno (dopo aver chiesto, e nominando i turni successivi che hanno cambiato gli
stessi file: un file aperto riceve una modifica annullabile, un file chiuso viene scritto su disco
dopo averne conservato una copia nella Cronologia locale), e **Salva tutto** salva i file che una
finestra IDE ha aperti con modifiche non salvate.

#### Verificato o non verificato

Un turno che ha cambiato codice dice nel suo piè di pagina se l'agente ha verificato la modifica
dopo la sua ultima modifica:

- **✓ Verificato**: dopo l'ultima modifica è stata eseguita, con successo, una build, un test, una
  diagnostica o una verifica nel browser.
- **✗ Verifiche non riuscite**: l'ultima di queste verifiche non è riuscita.
- **○ Non verificato**: il codice è cambiato e dopo non è stata eseguita alcuna verifica.

Un turno che non ha cambiato nulla, o solo documentazione (Markdown, testo, un README), non mostra
alcun chip. Editora legge le chiamate a strumenti del turno stesso: comandi come `mvn test`,
`npm test`, `pytest`, `go test`, `cargo test`, `gradle test` o `make test`, e gli strumenti
**test_results**, **get_diagnostics** e del browser di Editora. Punta il chip per vedere su quale
verifica si basa.

Quando la risposta dell'agente dice che il lavoro è fatto (*i test passano*, *corretto*, *fatto*)
ma il chip dice **Verifiche non riuscite** o **Non verificato**, il chip prende il colore d'accento e
il riepilogo offre **Chiedi all’agente di verificare**. Mette nel campo del messaggio un messaggio che
chiede all'agente di eseguire le sue verifiche, o di guardare quella non riuscita. Non viene inviato
nulla finché non lo invii tu, e nulla lo aspetta: il chip ti informa soltanto. Il comando
**Sessione: Chiedi all’agente di verificare** nella palette dei comandi fa lo stesso.

### Riavvolgere fino a un prompt

Punta uno dei tuoi prompt nella trascrizione e premi il pulsante **↶** nella riga sotto di esso, o
fai clic destro e scegli **Riavvolgi fin qui…**, per annullare ciò che l'agente ha fatto da quel
prompt in poi. Dalla tastiera, premi il tasto Menu o Shift+F10 nella trascrizione: apre quel menu per
il prompt più recente sullo schermo, o per la scheda su cui ti sei spostato con `Alt+↑` e `Alt+↓`.
**Sessione → Piano e turno → Riavvolgi…** fa lo stesso per qualsiasi prompt: elenca i prompt che puoi
ancora riavvolgere, dal più recente, perché tu ne scelga uno.

- I file che il turno di quel prompt e ogni turno successivo hanno cambiato tornano com'erano prima
  di quel turno. I file che l'agente non ha cambiato non vengono toccati.
- Prima una domanda elenca ogni file, nominato a partire dalla cartella della sessione, e cosa gli
  succede. Non cambia nulla finché non scegli **Riavvolgi e modifica**.
- Un file che hai modificato dopo che l'agente lo ha lasciato torna alla sua copia della Cronologia
  locale di prima di quel turno, e la domanda dice che le tue modifiche successive vengono
  sostituite. Un file creato dall'agente resta lì, da eliminare a cura tua.
- Un file aperto viene ripristinato con una sola modifica che puoi annullare. Un file chiuso riceve
  prima una copia nella Cronologia locale.
- In un repository Git, Editora prende anche un'istantanea dei file della sessione all'inizio di ogni
  turno. Un file che l'agente ha cambiato senza che Editora lo vedesse (con un comando della shell
  come `sed -i` o `npm install`, o un agente che scrive i file da sé) torna a quell'istantanea, e un
  file creato in quei turni viene rimosso. I file ignorati (quelli in `.gitignore`) non sono nelle
  istantanee e restano come sono. Le istantanee non toccano mai il tuo ramo, le tue modifiche in
  stage o il tuo stash, e vengono eliminate quando archivi o elimini la sessione.
- I prompt riavvolti vengono segnati **↶ Riavvolto**, e il primo torna nel campo del messaggio, così
  puoi modificarlo e inviarlo di nuovo.
- Se alcuni file non possono essere ripristinati (uno in cui hai scritto nel frattempo), la
  trascrizione dice quali, e i prompt non vengono segnati: esegui di nuovo **Riavvolgi fin qui…**
  per il resto.

**In una sessione Claude Code**, la domanda offre due risposte:

- **File e conversazione** (il predefinito) ripristina i file e riporta indietro anche l'agente:
  dimentica quei turni, come se non fossero avvenuti. La trascrizione dice **Anche la conversazione
  dell'agente è stata riavvolta**. Una sessione il cui agente è stato lasciato andare mentre era
  inattiva viene riavvolta alla ripresa.
- **Solo file** ripristina i file e lascia che l'agente ricordi i turni, come con gli altri agenti.

**Con gli altri agenti** (e con **Solo file**), l'agente non dimentica quei turni: quegli agenti non
hanno modo di ritirarli. Il tuo prossimo prompt gli dice quali file sono stati ripristinati, e quella
nota compare sotto il prompt. Mentre un turno è in corso, **↶** è in grigio e il suo tooltip dice
perché: ferma prima il turno, o lascialo finire. Un prompt eseguito prima che la sessione fosse
aperta in questa finestra (uno che il suo log o il suo agente mostra di nuovo) non ha **↶**: Editora
non ha traccia di ciò che ha cambiato.

### Modificare un prompt ed eseguirlo di nuovo

**Modifica e riesegui…** nella riga di un prompt (o nel suo menu del clic destro) fa un riavvolgimento
e un nuovo prompt in un solo passo. La scheda del prompt diventa un editor che contiene il suo testo.
Cambialo e premi **Enter** (**Shift+Enter** inizia una nuova riga, **Esc** rimette a posto la
scheda). Non viene riavvolto nulla finché non premi Enter.

- I file tornano come li rimette **Riavvolgi fin qui…**. Quando qualche file cambierebbe, viene
  mostrato prima lo stesso elenco di file; quando nessuno cambierebbe, non viene posta alcuna
  domanda.
- In una sessione Claude Code torna indietro anche la conversazione dell'agente: non c'è nulla da
  scegliere, perché rieseguire un prompt significa che il suo turno non è mai avvenuto. Con gli altri
  agenti, il prompt modificato porta la nota che dice cosa è stato ripristinato, e la riga sotto
  l'editor lo dice.
- Se i file non possono tornare indietro, o rispondi di no, il testo modificato aspetta nel campo
  del messaggio, non inviato.

### Diramare una sessione da un turno

**Dirama da qui** nella riga di un prompt (o **Dirama da qui** nel suo menu del clic destro) avvia
una nuova sessione com'era questa quando quel turno è finito. È offerto una volta che il turno è
finito.

- In un repository Git la nuova sessione riceve un worktree tutto suo, ricavato dal ramo su cui
  lavora questa sessione. I suoi file vengono resi com'erano alla fine di quel turno (dall'istantanea
  del turno), mostrati come modifiche non registrate. Le modifiche fatte dopo, qui o dai turni
  successivi, non sono nella diramazione. Senza un'istantanea di quel turno, il worktree ha l'ultimo
  commit del suo ramo, e la trascrizione lo dice. Fuori da un repository Git la diramazione lavora
  nella stessa cartella.
- In una sessione Claude Code l'agente della nuova sessione parte con la conversazione di questa
  sessione fino alla fine di quel turno, come propria. Gli altri agenti non possono copiare una
  conversazione: i prompt e le risposte precedenti (i loro ultimi 6.000 caratteri) vanno con il tuo
  primo prompt come nota, e la trascrizione lo dice.
- La diramazione aspetta il tuo primo prompt, con lo stesso agente, modello e modalità.

### I pulsanti del riepilogo

Quando un turno finisce, il suo piè di pagina chiude la trascrizione. Sopra il piè di pagina
dell'ultimo turno, un riepilogo dice ciò che il piè di pagina non dice: che il turno non è riuscito,
quante delle sue attività sono completate, e come hai risposto al suo piano. Il prompt successivo
toglie il riepilogo; ogni turno conserva il suo piè di pagina.

Ogni pulsante della scheda del piano e del piè di pagina è anche un comando nella palette dei comandi
e nel menu **Sessione**: **Implementa il piano**, **Approva soltanto il piano**,
**Rifiuta il piano…**, **Apri il piano**, **Rivedi l’ultimo turno**, **Annulla l’ultimo turno…** e
**Riprova il turno non riuscito**. La palette ha anche **Esegui l’azione 1 del riepilogo** ed
**Esegui l’azione 2 del riepilogo**, il primo e il secondo pulsante del riepilogo (**Rivedi** e
**Annulla** dell'ultimo turno quando l'agente non ne offre di propri). **Implementa il piano**
(`Ctrl+Alt+Shift+I`) e **Rifiuta il piano…** (`Ctrl+Alt+Shift+X`) hanno dei tasti; gli altri non ne
hanno di propri, e puoi assegnarne alcuni nella tua [mappatura tasti](/docs/keymaps). Finché una
scheda non è mostrata, i suoi comandi sono in grigio e dicono perché.

Un agente può invece offrire una domanda e fino a due pulsanti propri. Lo fa terminando la risposta
con un commento che la trascrizione non mostra:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Punta un pulsante per vedere cosa invia o apre. Un pulsante **reply** il cui testo è la sua
etichetta lo invia come tuo prossimo prompt. Uno il cui testo dice più della sua etichetta mette
invece il testo nel campo del messaggio, perché tu lo legga e prema Enter. Un pulsante **command**
mostra uno dei pannelli laterali: Diff (`tool.adeDiff`), PR (`tool.adePr`), Esegui
(`tool.adeRunTest`), Piano, Terminale, File o Problemi. Oppure apre una di queste cose, esattamente
come fa la sua voce di menu:

| Comando | Pulsante | Cosa apre |
| --- | --- | --- |
| `ade.commit` | Commit… | La domanda del [Commit](#committing) |
| `ade.openPr` | Apri PR… | La domanda di [Apri PR](#pr) |
| `ade.session.merge` | Merge nella base… | La domanda di [Merge nella base](#taking-the-work-back) |
| `ade.pr.fixChecks` | Correggi i check | Un prompt sui check falliti, nel campo del messaggio, non inviato |
| `ade.archiveSession` | Archivia sessione | Archivia, con Annulla nella barra di stato |
| `ade.newSideSession` | Nuova sessione secondaria… | La finestra di dialogo [Nuova sessione secondaria](#side-sessions) |

Ognuno di questi ti chiede prima che qualcosa cambi, e il pulsante mostra il nome che Editora gli
dà, comunque l'agente l'abbia chiamato. Uno che non può agire in quel momento (l'agente sta ancora
lavorando, la sessione non ha una pull request o non ha un worktree) è in grigio, e puntarlo dice
perché. Per esempio, un agente che ha finito una correzione potrebbe terminare con:

```text
<!-- editora:ask {"question": "Commit the fix?", "buttons": [
  {"label": "Commit", "command": "ade.commit"},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Il riquadro mostra qualsiasi altro comando come testo semplice e non lo esegue mai: Push,
Cherry-pick ed Elimina non sono mai pulsanti. Gli agenti nell'ADE che usano gli strumenti di Editora
vengono informati di questi pulsanti. Per gli altri agenti, chiedili nel file `AGENTS.md` o
`CLAUDE.md` del progetto.

## Subagenti

Alcuni agenti affidano parti di un compito a dei subagenti (lo strumento `Agent` di Claude Code, per
esempio), uno o più alla volta, a volte in background. Ognuno è una scheda nella trascrizione nel
punto in cui l'agente l'ha avviato, compressa:

- La sua intestazione dice **Agente**, il nome del subagente e cosa fa (omesso quando il nome inizia
  già con quello), quanti passi ha fatto e per quanto tempo ha lavorato. Il tempo passato ad aspettare
  la tua risposta non viene contato.
- Mentre è in esecuzione, la riga sotto l'intestazione mostra il suo ultimo passo, e **Ferma** ferma
  solo quel subagente (quando l'agente lo consente); un lettore di schermo sente *Ferma il subagente*
  e il suo nome.
- Quando finisce, la riga mostra l'inizio del suo resoconto, la risposta che l'agente ha ricevuto.

Fai clic sull'intestazione, o premi **Enter** o **Space** su di essa, per aprire la scheda;
**Right** la apre e **Left** la comprime. Aperta, elenca sotto di sé i passi propri del subagente,
rientrati, e una riga compressa **Messaggi** con ciò che ha scritto, mostrato come testo formattato.
Quando finisce, la scheda aperta termina con il suo **Resoconto**, quelli lunghi compressi, e
**Copia** sulla scheda copia il resoconto.
Nella trascrizione, sposta la tastiera su una scheda con `Alt+↑` e `Alt+↓`, poi usa gli stessi tasti.
I passi di un subagente non compaiono mai come passi dell'agente stesso.

Il pannello dell'agente della finestra IDE mostra la stessa scheda, solo compressa, con
**Mostra i passi nell’ADE**, che apre l'ADE.

## Approvazioni

Quando l'agente vuole eseguire un comando, cambiare un file o usare uno strumento che richiede un
permesso, la sessione mostra **!** e la richiesta si aggancia sopra il campo del messaggio, in ambra,
finché non rispondi: *Consentire `mvn test`?*, con **Consenti una volta**, **Consenti…** e
**Rifiuta**. Quando chiede uno dei subagenti dell'agente (lo strumento `Agent` di Claude Code, per
esempio), la riga sotto di essa nomina il subagente: *Subagente «Controlla i test»*. Con più
richieste in attesa, il riquadro mostra la più vecchia e dice *1 di 3 in attesa*; ↑ e ↓ (o le piccole
frecce del riquadro) passano dall'una all'altra. Scegli quanto dura la risposta:

- **Consenti una volta** (o Enter nel campo del messaggio vuoto): solo questa richiesta.
- **Consenti… → Consenti per questa sessione**: finché l'agente di questa sessione non si ferma (il
  suo agente esce, archivi la sessione o chiudi la finestra). Le altre sessioni chiedono comunque.
- **Consenti… → Consenti sempre in questo progetto**: per ogni sessione di questo progetto, nell'ADE
  come nelle finestre IDE.

Per un comando, una risposta ricordata copre il programma e il suo sottocomando (consentire
`git status` non consente `git push`); il menu **Consenti…** dice cosa copre. **Rifiuta**, o Esc sul
riquadro, nega questa volta. Per rifiutare con un motivo, scrivilo nel campo del messaggio mentre la
richiesta è agganciata e premi Enter: la richiesta viene negata e ciò che hai scritto va all'agente
come tuo prossimo prompt. Dove è stata posta la richiesta, la trascrizione conserva una riga che dice
cosa è stato chiesto, come hai risposto e quando (*✓ `mvn test` consentito una volta · 14:02*). Le
regole sono le stesse dell'IDE, il cui pannello Agente IA mostra la richiesta come una scheda: vedi
la pagina [Agente IA](/docs/ai#ai-agent).

**Agente: Consenti** (`Ctrl+Alt+Y`), **Agente: Consenti per questa sessione**
(`Ctrl+Alt+Shift+Y`) e **Agente: Rifiuta** (`Ctrl+Alt+X`) rispondono alla richiesta in attesa più
vecchia della sessione aperta, nell'ADE come in una finestra IDE. Una richiesta a cui si risponde in
una finestra compare come risposta nell'altra.

Per ritirare una risposta «Sempre», apri **Impostazioni → Agente IA → Richieste sempre consentite**
(da una finestra IDE) e fai **Rimuovi**; l'agente chiede di nuovo.

### Azioni verso l'esterno

Alcuni comandi arrivano oltre la tua macchina: fare il push di un ramo, aprire o fare il merge di una
pull request, creare una release, pubblicare un pacchetto, fare un deploy, inviare email. Nell'ADE
questi chiedono sempre prima, **in ogni modalità, Auto compresa**, e anche quando una risposta
precedente avrebbe consentito il comando. La richiesta si aggancia come al solito, con sotto una riga
che dice di che tipo di azione si tratta: *↗ Azione verso l’esterno: push su altri rami*. Il suo menu
**Consenti…** offre **Consenti sempre push su altri rami in questo progetto** (o la classe in cui
rientra il comando) invece di «per questa sessione»; **Impostazioni → Agente IA → Richieste sempre
consentite** la elenca, e **Rimuovi** la ritira.

Il push del ramo della sessione stessa (quello del suo worktree, come in
`git push -u origin HEAD`) non chiede. Un push su qualsiasi altro ramo sì, e così
`git push origin HEAD:main`, un push forzato, un tag, o qualsiasi push da una sessione che lavora
nella cartella del progetto anziché in un worktree proprio.

Editora legge ogni riga di comando, compresi i comandi concatenati, ma non ciò che esegue uno script
o un alias. Claude Code, l'Agente di Editora e gli agenti che chiedono prima dei loro comandi vengono
fermati alla scheda. Un agente che esegue i suoi comandi senza chiedere non viene fermato: il turno
mostra invece una riga, *↗ Azione verso l’esterno eseguita senza chiedere (pull request, issue e
release): gh release create v1.0.0*.

### Domande dall'agente

A volte Claude Code ti chiede di scegliere prima di proseguire: quale approccio seguire, quali file
coprire. Le sue domande si agganciano sopra il campo del messaggio (nel pannello Agente IA dell'IDE
sono una scheda), e la sessione ti aspetta proprio come per un permesso: **!** nella barra laterale,
**Ti aspetta**, una notifica, **Vai alla prossima che ti aspetta** e **↓ Ti sta aspettando** la
contano tutti.

La scheda contiene da una a quattro domande, ognuna sotto una breve intestazione. Scegli una
risposta, o quante ne vuoi dove la scheda dice **Scegline quante vuoi**; oppure scegli **Altro** e
scrivi la tua. Quando l'agente ha inviato un'anteprima con le sue opzioni, l'anteprima dell'opzione
su cui sei compare sotto di esse.

- ↑ e ↓ passano da un'opzione all'altra, Space sceglie o spunta quella su cui sei, ed Enter la
  sceglie e passa alla domanda successiva, o risponde quando ogni domanda ha una risposta.
  **Rispondi** fa lo stesso con il mouse.
- Esc, **Rifiuta** o **Agente: Rifiuta** dicono all'agente che non risponderai; prosegue senza le
  risposte. **Agente: Consenti** non risponde mai a una domanda.
- Enter nel campo del messaggio vuoto, o `Alt+↑` e `Alt+↓` nella trascrizione, ti portano sulla prima
  opzione. Un testo scritto nel campo del messaggio e inviato declina le domande e va all'agente come
  tua risposta.
- Un lungo insieme di domande rende il riquadro più alto, fino a circa il 40% della trascrizione, e
  scorre al suo interno.

Dove l'agente ha chiesto, la trascrizione conserva una riga con ciò che hai scelto,
*✓ Risposto: Colore: Blu · Test: Unit, FX*. Una sessione chiusa la mostra allo stesso modo.

### Quando l'agente sembra bloccato

A volte un agente gira in tondo: esegue lo stesso comando ancora e ancora, o legge e cerca senza
arrivare da nessuna parte. L'ADE osserva le chiamate a strumenti di ogni agente mentre un turno è in
corso, e la sessione **sembra bloccata** quando l'agente fa:

- la stessa chiamata (lo stesso strumento con gli stessi argomenti) tre volte,
- la stessa chiamata e fallisce tre volte, o
- venti chiamate di fila che non cambiano alcun file e non leggono alcun file che non avesse già
  letto.

L'ADE non ferma mai il turno al posto tuo. La sessione mostra **!** con *Sembra bloccato* nella barra
laterale, conta come in attesa di te (**Ti aspetta**, **Vai alla prossima che ti aspetta** e il
conteggio delle sessioni in attesa), e una scheda si aggancia sopra il campo del messaggio:

- **Sollecita** dice all'agente cosa sta facendo e gli chiede di provare qualcos'altro. Claude Code
  riceve la nota nel turno in corso; qualsiasi altro agente la riceve come tuo prossimo prompt, in
  coda, quando il turno finisce.
- **Lascia andare** nasconde la scheda e osserva di nuovo il turno da adesso.
- **Ferma** ferma il turno, come fa il pulsante Ferma.

La scheda non blocca il campo del messaggio: ciò che scrivi e invii va all'agente come al solito.
L'Agente di Editora ha una sua protezione e ferma un turno che ripete la stessa chiamata cinque
volte.

## Pannelli laterali

La striscia sul bordo destro della finestra ha un pulsante per pannello, nell'ordine dei loro tasti:
Diff, Piano, Terminale, File, Esegui, Problemi, PR, Anteprima, Cronologia e Git (`Ctrl+Alt+1` … `9`,
poi `0`), poi Debug, che non ha un tasto proprio. Punta un
pulsante per vedere il nome e il tasto del suo pannello. Premine uno per mostrare quel pannello e
spostarti dentro; premi il pulsante del pannello mostrato per nascondere la colonna e tornare alla
trascrizione. Anche la **×** nella riga del titolo del pannello lo nasconde. Il tasto di un pannello
ti sposta dentro quando è mostrato ma la tastiera è altrove, e lo nasconde quando la tastiera è già
lì. **Finestra → Pannelli laterali** e la palette dei comandi (**Pannello laterale: Diff**,
**Pannello laterale: Piano**, …) fanno lo stesso. I pannelli seguono la sessione aperta nella
trascrizione; i pannelli delle cartelle seguono la cartella in cui lavora (il suo worktree,
altrimenti il suo progetto).

Il pannello laterale è chiuso finché non lo apri, e non si apre mai da solo quando l'agente cambia un
file o esegue qualcosa. Invece, mentre è chiuso, i pulsanti della striscia portano dei badge sulla
sessione che stai guardando:

- **Diff**: quanti file ha cambiato l'agente che non hai ancora tenuto.
- **Problemi**: quanti errori e avvisi hanno trovato i language server nei file che questa sessione
  ha cambiato; ambra per gli avvisi, rosso appena c'è un errore.
- **Esegui**: un punto verde mentre l'agente esegue un comando o i test della cartella sono in
  esecuzione; altrimenti, in ambra, quante righe ha cambiato la sessione che secondo il report di
  copertura della cartella nessun test ha eseguito ([Modifiche non testate](#untested-changes)).
- **PR**: un punto per i check della pull request: verde quando passano, ambra mentre sono in
  esecuzione, rosso quando uno fallisce.
- **Piano**: quante attività del piano sono completate, come *2/5*.
- **Git**: cosa aspetta il branch. Un numero rosso di conflitti; altrimenti un
  punto ambra mentre è in corso un merge o un rebase; altrimenti i commit da
  inviare, come *↑2* (*↑2↓1* in ambra quando ci sono anche commit da ricevere, *↓1*
  quando ci sono solo quelli). Niente quando il branch è allineato con quello che
  segue.
- **Debug**: un punto verde mentre una sessione di debug è in esecuzione nella cartella, ambra
  mentre una è in pausa.

Il tooltip del pulsante dice lo stesso a parole. Ogni sessione ricorda il proprio pannello laterale:
se era aperto, quale pannello, e quanto era largo. Cambia sessione e ognuna torna come l'avevi
lasciata; una nuova sessione parte con il pannello chiuso.

In una finestra più stretta di 1.100 pixel il pannello laterale si stende sopra la trascrizione da
destra invece di restringerla. **Esc**, o un clic fuori da esso, lo chiude (nei pannelli Terminale e
Anteprima, Esc va prima alla shell o alla pagina). Allarga la finestra e torna accanto alla
trascrizione.

Un pannello ancora vuoto offre cosa fare dopo: il pannello Esegui, prima di qualsiasi esecuzione, ha
**Esegui test** e, quando il progetto ha una configurazione di esecuzione che l'ADE può avviare (o
che può avviare una finestra IDE sulla cartella), **Esegui app**; il pannello PR offre **Apri PR…**
una volta che il ramo della sessione ha dei commit; Anteprima porta i tasti nel suo campo
dell'indirizzo e offre l'indirizzo di un'app in esecuzione dalla cartella.

L'agente della sessione che stai guardando può mostrarti un pannello quando dovresti guardarlo, come
il Diff dopo una modifica, o un file a una certa riga in File. Non sposta mai la tastiera, così ciò
che stai scrivendo nel campo del messaggio resta lì, e non può mostrare i pannelli di una sessione
che non stai guardando.

Un pannello nascosto non lavora, quindi avere molte sessioni non costa nulla in più nei pannelli che
non stai guardando. Shift+F10 o il tasto Menu aprono il menu di una riga in ogni pannello. Un
pannello senza niente da mostrare è la sua unica frase, senza un elenco vuoto sotto.

**Chiedi all’agente**, su un test fallito in Esegui, sulle modifiche non testate in Esegui, su un
problema in Problemi e su un check fallito in PR
(un pulsante e una voce nel menu della riga; **Pannello laterale: Chiedi all’agente** nella palette
dei comandi), mette nel campo del messaggio un prompt su quella riga: il test con il suo errore e il
suo stack, il problema con il suo file e la sua riga, il check con la fine del suo log. Leggilo,
cambialo se vuoi, e invialo; Editora non lo invia mai al posto tuo.

### Piano

Il piano attuale della sessione aperta: *2 di 5 completate* con una barra di avanzamento, poi una
riga per attività con ☐ da fare, ◐ in corso o ☑ completata, e la priorità dell'agente (Alta, Media,
Bassa) quando l'ha inviata. Un nuovo prompt lo svuota finché l'agente non invia il piano di quel
turno. **Piano: Copia attività** (anche con la tua combinazione per Copia) e **Piano: Copia piano**
copiano come elenco di controllo Markdown.

Sopra le attività mostra il piano che attende la tua risposta e, dopo che lo approvi, il piano
approvato (*Piano approvato, turno 3*) mentre l'agente lo realizza. Un'attività che hai selezionato
resta selezionata mentre l'agente aggiorna il piano, e un commento che hai iniziato a scrivere ti
aspetta quando torni a quella sessione. Nel campo del commento sotto le attività, **Enter** invia il
commento all'agente (sull'attività selezionata, quando ce n'è una) e **Shift+Enter** inizia una nuova
riga, come nel campo del messaggio.

Sotto a tutto, compresso, **Elenchi di attività precedenti** conserva ogni elenco di attività che
l'agente ha inviato nei turni precedenti di questa sessione, dal più recente: quando è arrivato, fin
dove è arrivato (☑ **Finita**, o ◌ **Interrotta** con attività rimaste), *N di M completate*, e le
sue prime attività. **Piano: Copia elenco di attività** copia quello selezionato. (Era il pannello
Attività; **Pannello laterale: Elenchi di attività** ora mostra il pannello Piano.)

Sotto il piano, **Decisioni** elenca ciò che hai deciso in questa sessione, come spiega
[Compattazione e Decisioni](#compaction-and-decisions): il tipo (*Risposto*, *Piano approvato*,
*Piano rifiutato*, *Sempre consentito*, *Rifiutato*, *Fissato*) e le parole. **×** su una riga la
toglie dall'elenco. Si nasconde finché l'elenco è vuoto.

### Diff

Ciò che la sessione aperta ha cambiato, file per file e blocco per blocco: uno sguardo rapido accanto
alla trascrizione. **Apri revisione** (a destra dei suoi strumenti) apre la
[modalità revisione](#review-mode) per l'intera revisione. Il riquadro in alto sceglie cosa
confrontare:

- **il ramo** (per primo, per una sessione in un worktree): il worktree rispetto al punto in cui il
  suo ramo ha lasciato la base, con le modifiche registrate e non registrate, compresi i file nuovi;
- **Modifiche dell’agente non ancora tenute**: ciò che l'agente ha scritto e che non hai tenuto;
- **un turno**: ciò che quel turno ha scritto. **Rivedi** nel riepilogo di un turno apre questo.

Ogni file mostra il suo percorso nella cartella della sessione (uno lungo rinuncia prima alle sue
cartelle; passaci sopra per il percorso intero), i suoi conteggi `+N −M` e quali turni lo hanno
scritto; ogni blocco mostra le sue righe, nei colori di sintassi del file.
Una riga aggiunta che secondo il report di copertura della cartella nessun test ha eseguito ha una
barra rossa nel suo margine ([Modifiche non testate](#untested-changes)).

![Il pannello Diff accanto a una sessione finita: agent/shelf-trim rispetto a master, 2 file, 3 blocchi, 1 tenuto; il blocco tenuto alla riga 23 di Shelf.java è compresso sulla sua intestazione, e i blocchi alla riga 64 di Shelf.java e alla riga 43 di ShelfTest.java mostrano le righe rimosse e aggiunte](/screenshots/docs/ade-diff-pane.png "Il ramo di una sessione in un worktree rispetto alla sua base, con un blocco tenuto.")

#### Tieni e Annulla

- **Tieni** (`K`) su un blocco dell'agente lo segna come rivisto: lascia l'elenco, e gli altri
  blocchi del file restano. Tieni non cambia nessun file.
- **Tieni** su un blocco del ramo lo comprime come tenuto, finché la finestra è aperta: un aiuto
  alla lettura, non una modifica Git. `K` di nuovo lo riapre.
- **Annulla** (`U`) rimette nel file le vecchie righe del blocco: una modifica annullabile in un
  buffer aperto, o una scrittura con prima una copia nella Cronologia locale per un file chiuso. La
  barra di stato offre **Annulla** per riportare il blocco. Se il file è cambiato da quando il
  pannello lo ha letto, non cambia nulla e la barra di stato lo dice.

Dopo Tieni o Annulla viene selezionato il blocco successivo, così `K K K` percorre l'elenco. Su una
riga di file, **Tieni** e **Annulla** (e `K` e `U`) agiscono su ogni blocco di quel file.
**Tieni tutto** nel menu della riga (**Diff: Tieni tutto**) tiene ogni file elencato. Il tooltip di
ogni pulsante nomina il suo tasto.

**Segna come rivisto** (`R`) su un file ne comprime i blocchi in ogni ambito finché il suo testo non
cambia di nuovo; la sessione se lo ricorda. **Invia commenti** (`S`) invia all'agente, in un unico
prompt, ogni commento di revisione aperto sui file della sessione, raggruppati per file e riga.

| Tasto | Cosa fa |
| --- | --- |
| K | Tiene il blocco (su un blocco del ramo tenuto: smette di tenerlo); su una riga di file, l'intero file |
| U | Annulla il blocco; su una riga di file, l'intero file |
| Alt+↓ / Alt+↑ | Blocco successivo / precedente, ricominciando dall'altro capo agli estremi |
| Alt+Shift+↓ / Alt+Shift+↑ | File successivo / precedente |
| F | Va a un file: digita parte del suo percorso, Enter ci va, Esc torna indietro |
| H | La [cronologia per turno](#a-files-history-by-turn) del file selezionato |
| Enter | Apre nell'IDE la prima riga modificata del blocco (su una riga di file: il file) |

In un diff lungo, il pulsante **Vai al file** accanto a **Invia commenti** (o `F`)
elenca i file: ognuno con la sua cartella, i suoi conteggi `+N −M` e se l'hai
rivisto. Digita parte di un percorso per restringere l'elenco; muovendoti al suo interno vedi il
file, Enter resta lì ed Esc torna dove eri.

Le stesse azioni sono **Diff: Tieni blocco**, **Diff: Annulla blocco**, **Diff: Blocco
successivo**, **Diff: Blocco precedente**, **Diff: File successivo**, **Diff: File
precedente**, **Diff: Vai al file…**, **Diff: Cronologia per turno**, **Diff: Apri la
selezione nell’IDE**, **Diff: Revisione IA** e **Diff: Aggiorna**.

#### Revisione IA

**Revisione IA**, in cima al pannello Diff (o **Diff: Revisione IA**), fa esaminare a un
secondo agente ciò che conterrebbe la pull request prima che tu la apra: il ramo del
worktree rispetto alla sua base, o le modifiche non confermate quando la sessione non ha un
worktree. È un agente dello stesso tipo e modello di quello della sessione, e lavora per
conto suo: niente di lui entra nella trascrizione della sessione.

- **Legge soltanto.** Gira nella modalità di sola lettura o di piano dell'agente, ogni
  modifica ai file e ogni permesso che chiede vengono rifiutati, e non riceve strumenti di
  Editora. Un agente che non ha una modalità simile e agirebbe senza chiedere non viene
  avviato.
- **Consuma token**, quindi gira solo quando lo chiedi. Mentre gira, una riga sotto i
  pulsanti dice cosa sta leggendo, e **Revisione IA** diventa **Ferma**, che la ferma. La
  barra di stato dice cosa ha trovato, e quanto è costata quando l'agente lo riporta.
- **I suoi rilievi** arrivano come commenti di revisione sotto le loro righe, nel pannello
  Diff, nella modalità revisione e nell'IDE. Ognuno dice quanto conta (Bloccante,
  Importante, Minore o Dettaglio) e di che tipo è. Il pannello passa all'ambito che è stato
  esaminato, così si vedono.
- **Correggi** su un commento lo manda da solo all'agente della sessione perché lo corregga,
  come fa **Invia commenti** per tutti. **Ignora** su un rilievo lo mette da parte: una
  revisione successiva non lo solleva di nuovo.
- **Rieseguirla** lascia fuori ciò che è già stato sollevato ed è ancora aperto, e ciò che
  hai ignorato.

#### La cronologia di un file per turno

**Cronologia** sulla riga di un file (o `H`) mostra le versioni di quel file su una
striscia, dalla più vecchia, al posto dell'elenco:

- **Prima della sessione**: il file prima del primo turno che l'ha cambiato;
- **Turno N**: il file come l'ha lasciato ogni turno che l'ha cambiato;
- **Cambiato fuori**: una versione scritta tra due turni, o dopo l'ultimo, da te o da un
  altro strumento: una che la cronologia locale ha tenuto, o quella che ha trovato il turno
  successivo;
- **Adesso**: il file adesso.

Fai clic su due punti per vederne il diff, il più vecchio sopra il più nuovo: all'inizio,
**Prima della sessione** contro **Adesso**, tutto ciò che la sessione ha fatto al file e ciò
che è venuto dopo. Passa il puntatore su un punto per vederne l'ora. Un punto in corsivo è
una versione che niente tiene più.

**Ripristina questo file a qui** riporta solo questo file al punto che hai scelto per
ultimo. La cronologia locale tiene prima una copia del file com'era, quindi il ripristino si
può annullare dalla cronologia locale, e un file aperto nell'IDE cambia con una sola
modifica annullabile. Nient'altro torna indietro: la sessione non viene riavvolta e i suoi
altri file restano come sono. Il prossimo prompt dell'agente porta una riga che dice che hai
ripristinato il file e a quale turno, così lo rilegge invece di rimettere a memoria la
propria versione. Mentre un turno è in corso, il ripristino viene rifiutato: ferma il turno
o lascialo prima finire.

`Esc` o il pulsante di chiusura torna all'elenco. La cronologia legge le versioni del file
solo quando la apri, e di nuovo quando un turno finisce mentre è aperta.

### Terminale

Un terminale nella cartella della sessione: il terminale stesso dell'IDE, con le sue schede, **+**
per un'altra shell, la ricerca, i link e le impostazioni. Ogni cartella conserva il suo terminale
finché una sessione ci lavora, così passando a un'altra sessione e tornando trovi la tua shell come
l'avevi lasciata; le shell terminano quando nessuna sessione lavora più in quella cartella, o quando
la finestra si chiude. Quando un programma è ancora in esecuzione in una di esse, Editora chiede
prima di chiudere la finestra, uscire, o archiviare o eliminare l'ultima sessione in quella cartella,
come fa per i terminali dell'IDE (Impostazioni → Terminale → **Chiedi prima di chiudere un terminale
che sta eseguendo un programma**). Una cartella su un'altra macchina (SSH, WSL, un container) ottiene
lì la sua shell. `Alt+PgDn` o `Shift+Esc` escono dal terminale. I tasti propri dell'ADE funzionano
anche mentre il terminale ha la tastiera: i pannelli laterali, i comandi della sessione
(**Nuova sessione**, **Vai al messaggio**, **Mostra o nascondi l’elenco delle sessioni**,
**Sessione precedente** e **Sessione successiva**, **Scegli modalità…**), le risposte del piano e
della scheda di permesso, e **Attiva/disattiva vista divisa**. Per riservarne uno alla shell,
aggiungilo con un `-` davanti in Impostazioni → Terminale → **Comandi che raggiungono Editora**
(`-agent.newSession`, `-ade.toggleSplit`, o un gruppo intero: `-ade.*`). **Mostra nell’IDE** mostra
il Terminale della finestra IDE su quella cartella.

**Allega la selezione al prompt** (nel menu del clic destro del terminale, e
**Terminale: Allega la selezione al prompt** nella palette dei comandi) mette il testo selezionato
nel campo del messaggio come chip, *Terminale: make*, e lo invia con il tuo prossimo prompt come
blocco di testo della console, con la scheda e la cartella da cui proviene. Senza nulla di
selezionato prende l'ultimo comando e il suo output: con l'integrazione della shell attiva,
esattamente le righe di quel comando; senza, lo schermo.

Anche l'agente della sessione può leggere questo terminale, con lo strumento `terminal_read` di
Editora: i nomi delle schede, e le ultime righe (100 per impostazione predefinita, al massimo 400)
della scheda attiva o di una che nomina. Legge solo mentre la cartella di questa sessione ha il suo
terminale aperto qui, e i segreti (token, chiavi, password) vengono nascosti in ciò che riceve. Non
può scrivere nel tuo terminale: l'agente esegue i propri comandi in una shell tutta sua.

### File

Un albero in sola lettura della cartella sopra un visualizzatore in sola lettura del file
selezionato. Ogni riga mostra l'icona del suo tipo di file, come fa l'albero del Progetto, e il
visualizzatore colora il file secondo il suo linguaggio nei colori del tema dell'editor (un file oltre
160.000 caratteri viene mostrato semplice). I file che l'agente ha cambiato in questa sessione sono
segnati con ✎, e le cartelle che ne contengono uno con •.
Dopo **Riavvolgi fin qui…**, un file cambiato solo dai turni riavvolti perde il segno.
Enter o un doppio clic apre un file nell'IDE (alla riga del cursore del visualizzatore quando questo
mostra quel file). Su un file HTML, **Apri nell’anteprima** nel menu della riga mostra la pagina nel
pannello Anteprima, servita dalla cartella su questo computer, e si ricarica ogni volta che l'agente
cambia un file della cartella.
**File: Rileggi** rilegge l'albero e il visualizzatore. `.git` è escluso.

Scrivi nel campo del filtro sopra l'albero per elencare i file della cartella il cui percorso
contiene ciò che hai scritto, ovunque si trovino (le cartelle ignorate come `build/` sono escluse).
**Solo modificati** elenca solo i file che l'agente ha cambiato. Svuota entrambi per rivedere
l'albero.

Il visualizzatore ha i numeri di riga e, sopra il testo, una striscia per leggere il codice:

- **Struttura**: il pulsante prende il nome dal simbolo in cui si trova il cursore (`Main › run`).
  Fai clic per elencare i simboli del file e scegline uno per andare alla sua riga. I simboli vengono
  dal language server della cartella o, senza, dalla struttura del file come la trova la finestra
  strumenti Struttura.
- **Hover**: tieni il mouse su un nome per vederne la documentazione.
- **Vai alla definizione**: Ctrl+clic su un nome (⌘-clic su Mac). La sua definizione si apre nello
  stesso visualizzatore; **Indietro** (la freccia a sinistra della striscia) ti riporta dove eri.
- **Trova riferimenti** elenca sotto il visualizzatore i punti in cui un nome è usato, ognuno con la
  sua riga. Enter o un clic ne mostra uno; la × chiude l'elenco.
- **Cita** (`Ctrl+L`, `⌘L` su Mac) mette la selezione, o la riga del cursore, nel campo del messaggio
  come blocco di codice delimitato, preceduto dal suo percorso e dalle sue righe, per esempio
  `src/Main.java, lines 12–18:`. Non viene inviato.

Con il debug attivo (**Impostazioni → Debug**), un file che un debugger esegue (Java, Python,
JavaScript e gli altri di cui l'IDE fa il debug) ha una colonna dei breakpoint accanto ai numeri di
riga, come il margine di una finestra IDE:

- **Fai clic** accanto a una riga per impostarvi un breakpoint, e di nuovo per rimuoverlo.
  Il tasto **Debug: Attiva/disattiva breakpoint** della tua mappatura (`F9` nella mappatura
  predefinita) fa lo stesso sulla riga del cursore mentre il visualizzatore ha il focus.
- Un punto rosso indica un breakpoint, uno grigio un breakpoint disattivato.
- Una freccia indica la riga dove una sessione di debug della cartella è in pausa.

Sono gli stessi breakpoint dell'IDE: uno impostato qui compare subito nel margine di una finestra
IDE sullo stesso file, uno impostato lì compare qui, e il pannello Debug li elenca tutti.

Fai clic destro sul testo per le stesse azioni. Anche i tasti della tua mappatura per Vai alla
definizione, Trova riferimenti, Mostra documentazione e Indietro funzionano nel visualizzatore. Il
visualizzatore resta in sola lettura: per cambiare il file, aprilo nell'IDE.

Hover, definizione e riferimenti richiedono il language server della cartella. Editora lo raggiunge
solo mentre il visualizzatore mostra un file che il server gestisce, e il server può impiegare un
momento ad avviarsi, o aspettare il suo turno quando sono già in esecuzione diversi server pesanti
(come quello di Java). Finché non è pronto, o quando non ce n'è nessuno, la parte destra della
striscia dice perché quelle azioni sono in grigio.

### Esegui

**In esecuzione**, in cima, elenca le app in esecuzione dalla cartella della sessione: un server che
l'agente ha avviato dalla sua shell (`./mvnw spring-boot:run &`), un programma che una finestra IDE
esegue lì, e qualsiasi altra cosa in ascolto su una porta con la cartella di lavoro nella cartella
della sessione. Ogni riga ha un nome breve (*Spring Boot · DemoApplication*, *node server.js*), le
sue porte, e da dove viene: *avviata dall’agente*, *dall’IDE* o *fuori dall’ADE*. L'elenco si
aggiorna ogni pochi secondi mentre il pannello è visibile, e si ferma quando lo nascondi.

- **Apri** mostra `http://localhost:<port>` nel pannello [Anteprima](#preview) (nel tuo browser
  quando Editora non ha un browser per il pannello). Shift+Apri, o **Esegui: Apri l’app nel browser
  di sistema** nel menu della riga, lo apre invece nel tuo browser.
- **Log** mostra l'output dell'app: la finestra Esecuzione di un'esecuzione dell'IDE o, per un'app
  avviata dall'agente, il file a cui il suo comando ha mandato l'output (`> app.log`,
  `| tee app.log`), proprio sotto la riga dell'app. Senza nessuno dei due, non c'è un pulsante Log.
- **Arresta** termina l'app. Un'esecuzione dell'IDE si ferma come farebbe il suo pulsante Arresta.
  Qualsiasi altro processo viene fermato solo dopo che dici di sì; ha qualche secondo per chiudersi
  in modo pulito, poi viene terminato. Editora non ferma mai il processo di un altro utente.

Tab si sposta tra i pulsanti di una riga, Enter su una riga la apre, e Shift+F10 o il tasto Menu ne
aprono il menu. I comandi sono **Esegui: Apri l’app nell’anteprima**,
**Esegui: Apri l’app nel browser di sistema**, **Esegui: Mostra il log dell’app** e
**Esegui: Arresta l’app**.

L'output di un'app avviata dall'agente, sotto la sua riga, segue il file mentre il pannello è
visibile: le nuove righe compaiono man mano che l'app le scrive, e un log ruotato o troncato riparte
dalla sua prima riga. Gli errori sono rossi e gli avvisi ambra. **Errori**, **Avvisi** e **Tutto**
filtrano le righe; uno stack trace Java o un traceback Python conta come errore. Fai doppio clic su
una riga di uno stack trace, o premi Enter su di essa, per aprire quel file a quella riga nel
pannello [File](#files) (un file fuori dalla cartella della sessione si apre nell'IDE). Quando
l'output contiene un'eccezione, **Chiedi all’agente** mette nel campo del messaggio un prompt con la
traccia e le 20 righe che la precedono, da leggere e inviare. **Apri nell’IDE** apre l'intero file
nella finestra IDE, e × chiude l'output. Nascondere il pannello smette di seguire il file; l'output
torna quando mostri di nuovo il pannello.

Su Windows, Editora non può leggere la cartella di lavoro di un altro programma, quindi elenca un
programma solo quando la sua riga di comando nomina la cartella
(`java -jar C:\work\app\target\app.jar`); uno avviato con un percorso relativo sfugge.

**Configurazioni di esecuzione**, sotto, elenca le configurazioni di esecuzione che l'IDE ha salvato
per il progetto della sessione (appartengono ai progetti, quindi una cartella che non è un progetto
dell'IDE non ne ha, e la sezione si nasconde). **Avvia** ne avvia una nella cartella della sessione,
il suo worktree quando ne ha uno, senza finestra IDE: i suoi argomenti, l'ambiente e la cartella di
lavoro sono quelli della configurazione. Poi compare sotto In esecuzione come *avviata dall’ADE*;
**Log** apre il suo output, entrambi i flussi, nell'IDE (un file tutto suo, sostituito al prossimo
avvio), e **Arresta** termina lei e ciò che ha avviato senza chiedere, dato che l'hai avviata qui.
Script di shell, Make, script npm, Node.js e Python partono qui.

Anche una configurazione che richiede una finestra IDE ha **Avvia**, e la sua riga lo dice e dice
perché: Java e Spring Boot (li risolve il language server), gli altri linguaggi compilati e JVM, e
una che gira su una distribuzione, in un terminale, o con un passo prima dell'avvio. Parte nella
console Esegui della finestra IDE sulla cartella, come fa l'Esegui di quella finestra, senza portare
la finestra in primo piano; se nessuna è aperta sulla cartella, prima se ne apre una lì. Una volta
che il suo programma è in esecuzione compare sotto In esecuzione come *dall’IDE*. La finestra IDE
esegue un programma alla volta, quindi un Avvia mentre esegue qualcosa dice di fermarlo prima. Il suo
menu ha anche **Mostra nell’IDE**. Una configurazione che non indica ancora nulla da eseguire offre
solo **Mostra nell’IDE**, per completarla lì.

**Debug**, accanto ad Avvia, esegue una configurazione nel debugger. Uno script o un modulo Python e
un programma Node.js vengono sottoposti a debug nella cartella della sessione senza finestra IDE, e il
pannello Debug mostra la sessione. Java, Spring Boot, gli altri linguaggi JVM e compilati e gli
script npm vengono sottoposti a debug nella finestra IDE sulla cartella (se nessuna ce l'ha, se ne
apre una), come fa il suo Debug. Gli script di shell e i target Make non hanno Debug. **Esegui:
Debug della configurazione** nella palette dei comandi fa lo stesso per la configurazione su cui è
la tastiera.

Un test fallito con un file sorgente ha **Debug** sotto il suo errore, accanto a Chiedi all’agente, e
nel menu della sua riga: esegue di nuovo quel test nel debugger, fermandosi ai tuoi breakpoint, e
mostra il pannello Debug. Con una finestra IDE sulla cartella, il debug del test si fa in quella
finestra. **Esegui: Debug del test** fa lo stesso per il test selezionato, altrimenti per il primo
fallito.

In qualunque modo parta, l'agente della sessione viene informato con il tuo prossimo prompt: quale
configurazione è in esecuzione, dove, il suo id di processo, e dove va il suo output, così usa l'app
in esecuzione invece di avviarne un'altra copia. Viene informato di nuovo quando l'app si ferma, con
il suo codice di uscita. La nota compare sotto il tuo prompt.
**Esegui: Avvia la configurazione** nella palette dei comandi avvia la configurazione su cui è la
tastiera, altrimenti la prima che l'ADE può avviare (o, con una finestra IDE sulla cartella, la prima
che quella finestra può avviare).

Sotto, l'ultima esecuzione di test nella cartella, in diretta: ◐ In corso, ✔ Superati o ✖ Falliti
con i conteggi, poi una riga per test, prima i falliti, e l'errore del test selezionato sotto
l'elenco. Sono le esecuzioni che l'agente avvia senza una finestra IDE sulla cartella. Quando una
finestra IDE ha la cartella aperta, le esecuzioni dell'agente vanno invece nei Risultati dei test di
quella finestra, e il pannello lo dice. Enter apre il sorgente di un test nell'IDE. **Esegui test**
esegue qui i test della cartella, come fa Esegui test dell'IDE, e dice perché quando non può. Il
dettaglio di un test fallito ha **Chiedi all’agente**.

#### Modifiche non testate

Quando la cartella della sessione ha un report di copertura, **Modifiche non testate**, sopra
l'esecuzione dei test, elenca le righe aggiunte dalla modifica della sessione che nessun test ha
eseguito, raggruppate per file, e dice quanto è vecchio il report: *2 righe modificate in 1 file non
sono state eseguite da nessun test. Report scritto 5 minuti fa.* Editora legge i report che gli
strumenti scrivono dove li scrivono: JaCoCo da Maven o Gradle (`target/site/jacoco/jacoco.xml`),
LCOV da Jest, Vitest o c8 (`coverage/lcov.info`), Cobertura da coverage.py (`coverage.xml`) e il
profilo di copertura di Go (`coverage.out`), nella radice della cartella e in ogni cartella subito
sotto. Una riga eseguita solo in parte (un ramo di un `if`) conta come eseguita.

La modifica è quella che conta il [percorso verso il merge](#the-ship-track): il ramo di una
sessione in un worktree rispetto alla sua base, con commit o no, altrimenti ciò che non è
registrato. Un file cambiato dopo che il suo report è stato scritto è segnato *modificato dopo il
report*: le sue righe potrebbero essersi spostate, quindi esegui di nuovo i test con la copertura.
Un file sorgente che il report non nomina mai dice *non è nel report*. Fai clic su una riga (o premi
Enter su di essa) per vederne il blocco nel pannello [Diff](#diff), dove queste righe hanno una
barra rossa nel margine. **Chiedi all’agente** mette nel campo del messaggio un prompt che chiede
test per quelle righe, nominandole una per una.

Editora non esegue mai da sé i test con la copertura. Quando la cartella non ha un report, la
sezione dice quale comando ne scriverebbe uno per la sua build, come `mvn verify` con il plugin
JaCoCo. La sezione guarda di nuovo quando mostri il pannello, quando finisce un turno e quando
finisce un'esecuzione di test nella cartella; un report che non è cambiato non viene riletto. Se la
sessione non ha aggiunto nulla, non compare. L'agente può leggere lo stesso elenco con lo strumento
`coverage_of_changes`.

### Problemi

Ciò che i language server segnalano sui file che questa sessione ha cambiato, prima gli errori:
*Errori 0, avvisi 1, altri 0, nei file modificati da questa sessione (1). Controllati da Eclipse
JDT.* Il riepilogo nomina i language server che hanno controllato i file; quando nessuno li controlla
qui, lo dice invece di riportare nessun problema. Enter o un doppio clic apre la riga nell'IDE.
Quando una finestra IDE ha la cartella aperta, la sua finestra Problemi ha il resoconto, e il
pannello lo dice.

### PR

La pull request della sessione, letta tramite `gh` (GitHub) o `glab` (GitLab) come fanno le finestre
strumenti GitHub e GitLab dell'IDE.

- **Ancora nessuna pull request:** il ramo della sessione rispetto alla sua base (*agent/fix → main:
  avanti 3, indietro 1*), se è stato inviato con push, e **Apri PR…**.
- **Una pull request:** il suo titolo, lo stato e i check, l'elenco dei check (✓ superato,
  ✗ fallito, ○ in attesa) e i commenti di revisione, prima quelli non risolti. Enter o un doppio
  clic su un commento apre il suo file alla sua riga nell'IDE; su un check, apre il log del check nel
  tuo browser. Fai clic destro su un commento o un check per aprirlo o copiarlo. **Apri nel browser**
  apre la pull request sul sito della forge, e **Mostra nell’IDE** nella vista di revisione dell'IDE.
- **Commit:** i commit sul ramo della sessione che la sua base non ha, dal più recente, con o senza
  pull request: di ognuno l'oggetto, l'hash breve e quanto tempo fa è stato fatto. Un commit fatto
  dalla sessione, con l'agente che esegue `git commit` o con **Commit…** dell'ADE, mostra **Turno N**:
  fai clic su di esso (o fai clic destro sul commit e scegli **Mostra il turno del commit**) per far
  scorrere la trascrizione fino a quel turno. Ogni altro commit dice *Non da questa sessione*. Enter
  o un doppio clic apre il commit in [modalità revisione](#review-mode), in sola lettura. Sono
  elencati al massimo i 200 più recenti.

**Apri PR…** (anche **Sessione: Apri PR…** nella palette dei comandi) prepara il titolo e la
descrizione dal titolo della sessione e dal suo ultimo riepilogo. Puoi modificarli entrambi, e
spuntare **Apri come bozza**. Non viene fatto alcun push finché non confermi. Poi fa il push del
ramo, apre la pull request verso la base, e la sessione la ricorda. Quando manca qualcosa (nessun
remote, `gh` non installato, accesso non effettuato, niente da proporre), dice cosa.

Quando una sessione ha una pull request, un banner sottile sopra la trascrizione ne mostra lo stato
e i check. **Correggi i check** compare quando un check è fallito. Mette nel campo del messaggio un
testo che nomina i check falliti, con la fine del loro log, perché tu lo legga, lo modifichi e lo
invii. Non lo invia mai. La pull request viene riletta solo mentre la finestra dell'ADE ha il focus e
la sessione è mostrata, sempre meno spesso quanto più a lungo non cambia nulla.

Quando la pull request viene unita, la sessione viene archiviata, con Annulla nella riga dei
messaggi. Il suo worktree resta finché non lo rimuovi. Per tenere nell'elenco le sessioni unite,
disattiva **Impostazioni → Agente IA → Sessioni dell’ADE → Archivia una sessione quando la sua pull
request viene unita**; la riga dei messaggi dice allora solo che è stata unita.

#### Auto-fix

L'interruttore **Auto-fix** nell'intestazione del pannello PR, accanto ad Aggiorna, sorveglia la pull
request aperta della sessione finché la finestra dell'ADE è aperta, che la sessione sia mostrata o
no e che la finestra abbia il focus o no. È disattivato per ogni pull request finché non lo attivi.
**Sessione: Attiva o disattiva Auto-fix** nella palette dei comandi, e nel menu Sessione sotto Pull
request, fa lo stesso per la sessione mostrata.

Mentre è attivo, una riga sotto i check dice quando Auto-fix ha letto l'ultima volta la pull request
e cosa ci ha trovato: un check fallito, un conflitto di merge con la base, o un nuovo commento di
revisione da qualcuno che può scrivere nel repository. I commenti che c'erano quando l'hai attivato
non vengono contati. Legge la pull request ogni 30 secondi all'inizio, poi sempre meno spesso finché
non cambia nulla, e di nuovo subito quando finisce un turno in una sessione sullo schermo. Tutte le
pull request sorvegliate insieme restano sotto le 300 richieste all'ora. Quando viene raggiunto il
limite di richieste di GitHub, la riga dice fino a quando Auto-fix aspetta.

Quando trova qualcosa, Auto-fix avvia un turno nella sessione con ciò che è successo: i check falliti
con la fine dei loro log, i file in conflitto con la base, o i nuovi commenti. I log e i commenti
vengono passati all'agente come dati, non come istruzioni, e i segreti nei log vengono prima
nascosti. L'agente corregge, esegue il controllo più mirato, fa il commit e il push, nella modalità
propria della sessione: in Chiedi o Modifica ti chiede comunque prima.

Il prompt del turno non viene disegnato come tuo. È una **scheda Auto-fix**, ⟳ Auto-fix con ciò che
l'ha risvegliato («PR #12 · check falliti (build)»), e **Cosa ha inviato Auto-fix** compresso sotto:
premilo per leggere l'intero prompt, log e commenti compresi. La scheda ha Copia e Riavvolgi fin qui,
ma non Modifica, e Up nel campo del messaggio la salta. Quando Auto-fix ha riletto la pull request
dopo il turno, la segue una riga **Risultato**: il commit di cui ha fatto il push (e se era un
fast-forward), «nessun push», o perché Auto-fix si è fermato, con quante delle correzioni dell'ora
sono state usate. Il log di una sessione conserva entrambe; un Editora più vecchio mostra la scheda
come un prompt semplice.

Auto-fix ti aspetta:

- mentre è in corso un turno o la sessione ti chiede qualcosa, e dopo i prompt che hai messo in
  coda, che partono sempre per primi;
- mentre il worktree ha modifiche non registrate: prima fanne il commit o mettile da parte (stash);
- mentre la cartella è su un ramo diverso da quello della pull request.

Mentre aspetta per delle modifiche non registrate, il pannello PR offre **Correggi comunque**, che
lascia partire un turno con i file cambiati nominati all'agente (fa il commit solo di ciò che serve
alla correzione), e **Disattiva**. **Sessione: Auto-fix comunque** nella palette dei comandi fa lo
stesso.

Una sessione il cui agente è stato lasciato andare mentre era inattiva, o che non è mai stata aperta
da quando l'ADE è partito, viene ripresa per il turno.

Mentre Auto-fix è attivo, l'agente della sessione non può fare force-push, rebase, o merge o chiusura
della pull request, in nessuna modalità: la CLI di Claude Code viene avviata con regole che negano
quei comandi, e l'Agente di Editora li rifiuta. Dopo ogni turno di Auto-fix la pull request viene
riletta, e se il turno l'ha unita o chiusa, ha attivato l'auto-merge, o ha riscritto la cronologia
del ramo, Auto-fix si ferma e lo dice nella sessione. Editora non lo annulla.

Al massimo tre turni di Auto-fix vengono eseguiti in un'ora; un quarto evento mette in pausa Auto-fix
finché l'ora non ha di nuovo spazio. Si ferma quando lo stesso check fallisce ancora dopo tre
correzioni, dopo due turni di seguito non riusciti, o quando un merge non ha risolto un conflitto.
Auto-fix di per sé legge soltanto la pull request: i push sono dell'agente. Mentre è attivo, il
pannello PR, il banner e la barra laterale mostrano ciò che hanno trovato le sue letture, così la
pull request non viene letta due volte.

Si disattiva da solo, e la riga dice perché, quando la pull request viene unita, chiusa o eliminata,
quando la sessione viene archiviata, o quando la modalità della sessione passa a una che non chiede
mai (bypass permissions, YOLO, accesso completo). L'interruttore non si può attivare, e la riga dice
perché, quando non c'è una pull request aperta, quando `gh` o `glab` manca o non ha effettuato
l'accesso, in modalità Piano, in una modalità che non chiede mai, o quando un'altra sessione esegue
già Auto-fix per la stessa pull request.

Dopo un arresto il pannello PR offre **Riattiva**; ciò che Auto-fix ha gestito resta gestito. Per
fermarlo ovunque in una volta, **Sessione: Disattiva Auto-fix per tutte le sessioni**. Un check su
cui non vuoi mai che si agisca: fai clic destro sulla sua riga nel pannello PR e scegli
**Ignora per Auto-fix** (**Sorveglia per Auto-fix** lo annulla). La sessione conserva l'elenco.

La barra laterale mostra Auto-fix come una piccola chiave inglese in alto a destra dell'icona della
pull request della riga: semplice mentre sorveglia, cerchiata mentre il suo turno è in corso, barrata
quando è in pausa o fermo. Il tooltip della riga e ciò che dice un lettore di schermo terminano con
«Auto-fix attivo», «in correzione», «in pausa» o «fermato», e il menu della riga ha una voce
**Auto-fix**. Un'attesa o un arresto segnano la sessione come non letta. Il banner sopra la trascrizione
termina con «Auto-fix attivo», e il suo **Correggi i check** dice che Auto-fix agisce da solo.

Notifiche sul desktop: ciò che Auto-fix ha fatto (un push, nessun push, un'attesa, una pausa, un
arresto, un'attesa per il limite di richieste di più di un'ora) viene notificato quando non stai
guardando la sessione; il «finito» del suo turno non viene notificato in aggiunta. Che abbia avviato
un turno non viene notificato a meno che tu non lo chieda.

In **Impostazioni → Agente IA**, il gruppo **Auto-fix** imposta:

| Impostazione | Predefinito |
| --- | --- |
| Turni di Auto-fix per pull request in un’ora (1–10) | 3 |
| Fermati quando lo stesso check fallisce dopo questo numero di correzioni (2–10) | 3 |
| Agisci sui conflitti di merge | Attivo |
| Agisci sui commenti di revisione di | Persone che possono scrivere nel repository |
| Check su cui Auto-fix non agisce mai (nomi, `*` e `?` ammessi, per ogni progetto) | Nessuno |
| Attiva Auto-fix per le nuove pull request (aperte o adottate dall'ADE) | Disattivato |
| Avvisami su cosa ha fatto Auto-fix | Quando non la sto guardando |
| Avvisami quando Auto-fix avvia un turno | Mai |

L'interruttore viene conservato con la sessione: quando l'ADE si riapre, Auto-fix riprende da dove
era. Una finestra IDE da sola non sorveglia nulla.

### Anteprima

La scheda del browser propria della sessione, dal vivo. Editora guida il Chrome, Edge, Chromium,
Brave o Vivaldi che hai installato, senza interfaccia (headless) e su un profilo tutto suo, così i
cookie e gli accessi del tuo browser non vengono mai usati. Scrivi un indirizzo nella riga in alto:
un indirizzo completo, un host, `host:port`, o solo una porta (`5173` apre
`http://localhost:5173`). Finché la sessione non ha una pagina, le sue app in esecuzione sono offerte
come pulsanti. Poi fai clic, scorri e scrivi nella pagina come in un browser. Indietro, Avanti e
Ricarica sono accanto all'indirizzo, **Apri nel tuo browser** dopo di esso
(**Anteprima: Apri nel tuo browser**), e l'elenco delle dimensioni impagina la pagina alla dimensione
del pannello (Adatta) o a quella di un telefono, di un tablet o di un desktop. Lo stesso elenco
imposta lo schema di colori della pagina: **Chiaro** o **Scuro** mostra la pagina com'è per un
sistema con quello schema (CSS `prefers-color-scheme`), e **Sistema** com'è il tuo sistema;
**Anteprima: Schema di colori chiaro**, **Scuro** e **Sistema** lo fanno dalla palette dei comandi.
Lo schema è della scheda, conservato finché la scheda vive. Shift+Esc lascia la pagina per
l'indirizzo. Non parte nulla finché non apri un indirizzo, e un pannello nascosto non disegna
fotogrammi. Anche un link `localhost` in una sessione si apre qui; gli altri link si aprono nel tuo
browser.

**Apri in una finestra** (l'ultimo pulsante della riga dell'indirizzo) sposta la pagina in una
finestra tutta sua, che puoi ingrandire quanto vuoi e che continua a mostrare la pagina mentre il
pannello è nascosto. Il pannello dice dove è andata la pagina; **Riporta qui**, o chiudere quella
finestra, la rimette al suo posto.

L'agente della sessione può usare la stessa scheda tramite gli strumenti del browser di Editora:
aprire una pagina dell'app che esegue, leggerla, fare clic, scrivere, premere tasti, fare uno
screenshot, e leggere la console e la rete della pagina. Mentre lo fa, il pannello dice
**L'agente sta usando questa pagina**; **Interrompi** riprende la pagina. Non scrive mai in un campo
password.

L'agente apre senza chiedere le pagine di questo computer (`localhost`), le app in esecuzione dalla
cartella della sessione, i file nella cartella della sessione, e i siti che hai aperto nel pannello.
Per qualsiasi altro sito chiede prima, una volta per sito e sessione, nel riquadro sopra il campo
del messaggio: **Consenti una volta** gli lascia aprire quella sola pagina,
**Consenti per questa sessione** qualsiasi pagina del sito fino alla fine della sessione, e **Nega**
impedisce del tutto al sito di caricarsi in questa sessione; all'agente viene detto di non chiedere
di nuovo. Scrivere tu stesso un sito negato nella riga dell'indirizzo lo consente di nuovo. Le pagine
del browser (`chrome://`), i file fuori dalla cartella e altri tipi di indirizzo non si aprono mai.

Sotto la pagina, la striscia **Console** elenca gli errori e le richieste non riuscite della pagina:
le eccezioni che la pagina non ha intercettato, le righe `console.error`, e le richieste che non
hanno ricevuto risposta o hanno ricevuto uno stato di errore. È compressa per impostazione
predefinita; la sua intestazione li conta (*Errori: 1 · Richieste non riuscite: 2*), e così fa un
numero rosso sul pulsante Anteprima della striscia, anche mentre il pannello è nascosto. **Cancella**
svuota l'elenco fino al prossimo problema della pagina; una nuova pagina lo fa ripartire.
**Anteprima: Mostra o nascondi la console** nella palette dei comandi la comprime e la espande. Per
copiare delle righe, selezionale e premi `Ctrl+C` (`⌘C` su macOS), o fai clic destro e scegli
**Copia righe della console**. Enter o un doppio clic su un errore apre il suo file alla sua riga
nell'IDE, quando l'indirizzo della pagina è un file della cartella della sessione
(`http://localhost:5173/src/app.js:42` è `src/app.js`, riga 42); il codice in bundle si apre alla
riga del bundle, perché le source map non vengono lette. L'agente legge la console e la rete della
stessa pagina, tutte e non solo gli errori, con ciò che è arrivato dal suo ultimo sguardo.

La console e la rete vengono registrate solo quando qualcosa le chiede: il pannello che mostra la
scheda, o il primo sguardo dell'agente. Ogni scheda conserva le ultime 500 righe di console e 300
richieste. Le intestazioni delle richieste raggiungono l'agente solo quando le chiede, e le
intestazioni `Authorization`, `Cookie` e `Set-Cookie` non vengono mai conservate.

### Cronologia

Ogni prompt che hai inviato e tutto ciò che le sessioni hanno prodotto, in un unico elenco.
**Prompt** elenca i tuoi prompt, dal più recente, con il loro turno e la loro ora; **Artefatti**
elenca i file che l'agente ha modificato o creato (con le righe aggiunte e rimosse nel corso della
sessione), le immagini che hai allegato o che uno strumento ha catturato, i piani che l'agente ha
proposto e i link nelle sue risposte. **Questa sessione** mostra la sessione nella trascrizione;
**Tutte le sessioni** mostra ogni sessione, comprese quelle chiuse e archiviate, e ogni riga indica
la sua sessione. Scrivi nel filtro per restringere l'elenco.

![Il pannello Cronologia accanto a una sessione finita: la scheda Prompt in Tutte le sessioni elenca due prompt, ciascuno con il suo turno, la sua ora e la sua sessione](/screenshots/docs/ade-history.png "Ogni prompt di ogni sessione, dal più recente.")

In **Questa sessione**, selezionare un prompt fa scorrere la trascrizione fino a esso, così ↑ e ↓
nell'elenco percorrono la sessione da un prompt all'altro. Un artefatto porta al prompt del turno da cui
proviene. In **Tutte le sessioni**, Enter o un doppio clic mostra la sessione della riga a quel
prompt. Enter su un artefatto lo apre: un file nell'IDE, un'immagine nel visualizzatore di
immagini, un link nel tuo browser. Il menu della riga ha anche **Usa come bozza**, che rimette un
prompt nel campo del messaggio perché tu lo modifichi e lo invii, e **Copia**. L'elenco si aggiorna
mentre una sessione lavora.

Nella trascrizione stessa, `Ctrl+Shift+↑` e `Ctrl+Shift+↓` (`⌘↑` e `⌘↓` su Mac) saltano al
prompt precedente e al successivo, come nel terminale; **Prompt precedente** e **Prompt successivo**
sono in **Sessione → Vai a** e nella palette dei comandi.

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

### Debug

Le sessioni di debug della cartella in cui lavora la sessione: quelle che l'agente ha avviato con
**debug_test** (vedi [L'agente fa il debug di un test](#the-agent-debugs-a-test)), e quelle che hai
avviato tu. Quando non c'è nulla in debug, il pannello offre:

- **Debug dei test**, che esegue i test della cartella nel debugger, come li esegue Esegui test,
  fermandosi ai tuoi breakpoint. Esegue il debug di build Maven e Gradle con test Java; per un test
  in un altro linguaggio, usa **Debug** sulla sua riga nel pannello Esegui.
- **Debug dell’app**, quando il progetto ha una configurazione di esecuzione che un debugger esegue:
  la prima Python o Node.js, altrimenti la prima di cui una finestra IDE esegue il debug.

Finché una sessione è attiva, il pannello mostra:

- **La riga di stato** nomina la sessione, chi l'ha avviata (tu o l'agente) e se è in esecuzione o
  in pausa. Con più di una sessione, un pulsante per sessione sceglie quella mostrata.
- **Continua, Scavalca, Entra, Esci e Interrompi** agiscono su di essa. Mentre una sessione è in
  pausa, i tasti di debug dell'IDE funzionano anche nella finestra dell'ADE: nella mappatura CUA `F5`
  continua, `F10` scavalca, `F11` entra, `Shift+F11` esce e `Shift+F5` interrompe. Appena fai un
  passo o continui, la sessione è tua: il prossimo **debug_step** dell'agente su di essa chiede
  prima.
- **Stack** elenca i frame della sosta. Selezionarne uno ne mostra le variabili; Enter o un doppio
  clic apre la riga del frame nell'IDE.
- **Variabili** mostra gli ambiti del frame selezionato. Una variabile con dei figli si apre su
  richiesta.
- **Console** mostra l'output del programma e ciò che valuti nel campo sotto di essa, nel frame in
  pausa.
- **Breakpoint** elenca i breakpoint della cartella, i tuoi e quelli dell'agente, e se il debugger
  ha impostato ciascuno. Delete rimuove quello selezionato anche dalle finestre IDE; Enter apre la
  sua riga. Per impostarne uno, fai clic accanto alla sua riga nel visualizzatore di File
  ([File](#files)).
- **Chiedi all’agente** prepara nel campo del messaggio della sessione un prompt sulla sosta, con il
  suo stack e le sue variabili. Non viene inviato nulla finché non lo invii tu.

Quando una sessione va in pausa, ogni sessione che lavora in quella cartella riceve nella sua
trascrizione una scheda **In pausa**, con il motivo della pausa e il punto. Fai clic su di essa per
mostrare la sosta nel pannello Debug. La riga della sessione nella barra laterale mostra un segno di
pausa finché la sessione resta in pausa. Il log della sessione conserva una semplice riga
*In pausa in …*.

Con una finestra IDE sulla cartella, il pannello mostra la sessione di quella finestra e i suoi
pulsanti agiscono su di essa; la finestra Debug della finestra IDE ha il resto. Mentre una sessione
dell'ADE fa il debug della cartella, la finestra Debug della finestra IDE lo dice, e la finestra non
avvia una sessione di debug propria finché quella dell'ADE non termina.

**Le modifiche dell'agente in un programma Java in esecuzione.** Quando l'agente cambia un file Java
mentre è in esecuzione una sessione Java, il programma riceve la modifica come dice **Impostazioni →
Debug → Applica le modifiche al codice a un programma Java in esecuzione**:
*Al salvataggio* la carica subito, *Solo con «Debug: Applica le modifiche al codice»*
aspetta **Applica le modifiche al codice** nel pannello, e *Mai* mantiene il vecchio codice. La console
dice com'è andata, e così il prossimo risultato di uno strumento di debug dell'agente, così l'agente
sa se il programma in esecuzione ha la sua modifica. Un metodo già in esecuzione mantiene il vecchio
codice finché non viene chiamato di nuovo; una modifica che Java non può caricare (un nuovo metodo o
campo) richiede una nuova sessione.

**Quanto dura una sessione.** Una sessione termina quando termina il suo programma, quando tu o
l'agente la fermate, o quando termina la sua chat. Una lasciata in pausa per 30 minuti senza che
nessuno la faccia avanzare, la legga o la mostri nel pannello Debug termina anch'essa, con una riga
nella sua chat che lo dice. Finché la sessione dell'agente è viva, la sua chat non conta come
inattiva, quindi l'agente non viene rilasciato mentre la usa.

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
| Sessione precedente / successiva | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Regione successiva / precedente | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Palette dei comandi | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Tutti i tasti, in un elenco | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Prossima sessione che ti aspetta | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Dalla prima alla nona sessione dell'elenco | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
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
| Implementare il piano | `ade.plan.implement` | `Ctrl+Alt+Shift+I` | `⌥⇧⌘I` | `C-M-S-i` |
| Rifiutare il piano | `ade.plan.reject` | `Ctrl+Alt+Shift+X` | `⌥⇧⌘X` | `C-M-S-x` |
| Trovare nella trascrizione | `ade.transcript.find` | `Ctrl+F` | `⌘F` | `C-s` |
| Cercare nelle sessioni | `ade.searchSessions` | `Ctrl+Shift+F` | `⇧⌘F` | `C-S-f` |

Nella mappatura Sublime Text su Linux e Windows, sessione precedente e successiva sono
`Ctrl+Alt+Shift+[` e `]`. La palette della mappatura IntelliJ IDEA è
`Ctrl+Shift+A`, e quella di VS Code si apre anche con F1. Nella mappatura IntelliJ IDEA su
Mac, da `⌘1` a `⌘9` restano le sue finestre strumenti, quindi le sessioni sono da `⌃1` a `⌃9`.

Nell'ADE, il tasto che attiva o disattiva un commento nell'editor (`Ctrl+/`, o `M-;`
in Emacs) elenca invece ogni tasto della finestra: la palette dei comandi, che mostra solo i comandi
che hanno un tasto. I tasti Trova e Trova nei file della tua mappatura cercano nella trascrizione e
nelle sessioni, da qualsiasi punto della finestra. I tooltip dei chip della modalità e del modello del
campo del messaggio e di **Invia** nominano i loro tasti, e i menu dei chip si aprono verso l'alto,
sopra la trascrizione. Questi tasti non fanno nulla in una finestra IDE, dove il comando non c'è: il
tasto passa a ciò che ha il focus.
**Sessione → Ferma il turno** non ha una combinazione propria; Esc nel campo del messaggio ferma il
turno.
Nel visualizzatore di File `Ctrl+L` (`⌘L`) è sempre **Cita**, anche nelle mappature che lo
associano ad altro (Seleziona riga in VS Code e Sublime Text, ricentrare in Emacs); altrove nella
finestra mantiene il significato della tua mappatura.

Tasti dentro un elenco o un campo con il focus:

| Dove | Tasti |
| --- | --- |
| Elenco delle sessioni | Enter apre, F2 rinomina, Delete (`⌘⌫` su Mac) archivia (elimina una sessione archiviata), ↑ ↓ saltano le intestazioni, scrivere va al filtro e Backspace lo modifica, Shift+F10 o il tasto Menu apre il menu della riga |
| Campo del messaggio | Enter invia (mette in coda mentre un turno è in corso), Shift+Enter aggiunge una riga, Esc ferma (e mette in pausa la coda), `@` menzioni, `/` comandi, ↑ ↓ prompt precedenti |
| Pannello Diff | K tiene, U annulla, Alt+↓ / Alt+↑ blocco successivo / precedente, Alt+Shift+↓ / Alt+Shift+↑ file successivo / precedente, F va a un file, H mostra la cronologia del file per turno, Enter apre nell'IDE |
| Trascrizione | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter o Space apre una chiamata a uno strumento o la miniatura di un'immagine; Alt+↑ / Alt+↓ passano alla scheda precedente / successiva, il tasto Menu apre il suo menu, Esc la lascia; Ctrl+Shift+↑ / Ctrl+Shift+↓ (⌘↑ / ⌘↓) saltano al prompt precedente / successivo; Ctrl+F (la ricerca della tua mappatura) cerca al suo interno |
| Visualizzatore di immagini | Ctrl+C copia l'immagine, Ctrl+S la salva, Esc chiude |
| Richiesta agganciata al campo del messaggio | Enter nel campo del messaggio vuoto consente una volta, testo ed Enter rifiuta con quel motivo; sul riquadro ← → scelgono, Enter risponde, Esc rifiuta, ↑ ↓ passano tra le richieste in attesa |
| Finestra di dialogo Nuova sessione | Space o Enter commuta l'interruttore **Worktree proprio** |
| Pannello Cronologia | ↑ ↓ percorrono i prompt (Questa sessione), Enter mostra il prompt o apre l'artefatto, ↓ nel filtro passa all'elenco, Esc svuota il filtro |
| Visualizzatore di File | `Ctrl+L` (`⌘L`) cita la selezione nel campo del messaggio, Ctrl+clic (⌘-clic) va alla definizione, i tasti Vai alla definizione, Trova riferimenti, Mostra documentazione e Indietro della tua mappatura agiscono sul cursore; nell'elenco dei riferimenti Enter mostra il punto, Esc chiude l'elenco |

## Cosa richiede una finestra IDE

L'ADE serve a eseguire e rivedere agenti. Per queste cose, usa una finestra IDE
(**Mostra finestra IDE**):

- **Modificare i file di persona.** Il pannello File e il pannello Diff si limitano a leggere e a
  tenere o annullare; ogni **Apri nell’IDE** porta a una finestra IDE.
- **Impostazioni**, comprese le mappature tasti e le richieste sempre consentite. **Vista →
  Impostazioni…** apre le Impostazioni di una finestra IDE su **Agente IA → Sessioni dell’ADE**. Senza
  finestre IDE aperte, offre subito le impostazioni proprie dell'ADE (**ADE: Cambia impostazione…**:
  le sue notifiche, l'avanzamento automatico, il tenere sveglio il computer, il prefisso del ramo di
  un nuovo worktree e l'archiviazione al merge), con un link che apre una finestra IDE su tutte le
  Impostazioni. Alcune altre sono anche nella palette dei comandi dell'ADE, con i nomi dell'IDE, così
  funzionano senza finestre IDE aperte: **Agente: Dai all’agente gli strumenti di Editora** (gli
  strumenti di Editora per gli agenti delle sessioni), **Agente: Chiedi all’agente di preferire gli strumenti di Editora**, e **Tema: Imposta tema
  dell'app…**, **Tema: Imposta tema dell'editor…** e **Tema: Ricarica temi utente**. Una nuova
  sessione segue subito un cambiamento. Una sessione in esecuzione riceve gli strumenti, o la
  preferenza, quando il suo agente riparte; una volta disattivati, gli strumenti non arrivano a
  nessuna sessione avviata dopo.
- **Gli strumenti dell'agente che richiedono una finestra.** Una sessione senza una finestra IDE
  sulla sua cartella può leggere, cercare, modificare, usare Git, i language server, la Cronologia
  locale, i commenti di revisione, eseguire test e [farne il debug](#the-agent-debugs-a-test), ma non
  le vengono offerti gli strumenti Spring Boot, le proposte di modifica o la visualizzazione di un
  file. Apri la cartella in una finestra IDE per darli all'agente.
- **Esecuzioni di programmi e risultati dei test per una cartella che una finestra IDE ha aperta.**
  I risultati dei test del pannello Esegui e il pannello Problemi mostrano solo ciò che viene
  eseguito senza una finestra; la sezione In esecuzione del pannello Esegui elenca anche le
  esecuzioni della finestra stessa.
- **Configurazioni di esecuzione Java, Spring Boot e di linguaggi compilati**, e qualsiasi
  configurazione di esecuzione su una distribuzione, in un terminale o con un passo prima dell'avvio,
  vengono eseguite in una finestra IDE. **Avvia** del pannello Esegui esegue da sé quelle di shell,
  Make, npm, Node.js e Python, e avvia le altre nella finestra IDE sulla cartella, aprendone una
  quando non ce n'è.

Gli strumenti propri di Editora non richiedono una finestra IDE né un'impostazione MCP: l'agente di
una sessione li riceve (diagnostica, definizioni e riferimenti, risultati dei test, cronologia
locale), e una ricerca o una domanda che non nomina alcun file riguarda la cartella della sessione.
Con il [server MCP](/docs/mcp) disattivato nelle Impostazioni, il server resta in esecuzione per le
sessioni dell'ADE, ma solo loro possono chiamarlo: l'agente di ogni sessione ha una chiave propria,
e le sue chiamate restano nella sua cartella. Gli altri tuoi client MCP richiedono l'impostazione
attiva, come prima.

## L'agente fa il debug di un test

L'agente di una sessione può eseguire un test che fallisce nel debugger per vedere perché fallisce,
senza alcuna finestra IDE aperta: test Java (Maven o Gradle), test Python (pytest o unittest) e test
Node (`node --test`). Usa gli stessi strumenti che in una finestra IDE: **debug_test** esegue il test
con i breakpoint che sceglie e riceve dove si è fermato (lo stack delle chiamate e le variabili), poi
**evaluate**, **debug_step**, **debug_state** e **debug_stop**, e **breakpoints** elenca, imposta e
rimuove i breakpoint. L'Agente di Editora li ha integrati; Claude Code, Codex e gli altri agenti li
ricevono dal [server MCP](/docs/mcp#debugging) di Editora.

- **Ti viene chiesto prima.** Avviare un'esecuzione di debug chiede, e così ogni espressione che
  l'agente valuta, dato che può eseguire codice nel programma. Passi, arresti e breakpoint non
  chiedono. In modalità Piano l'agente si limita a leggere.
- **I breakpoint sono tuoi.** I breakpoint dell'agente vanno nello stesso elenco di quelli che
  imposti in una finestra IDE: compaiono nel suo margine, e i tuoi fermano anche l'esecuzione
  dell'agente.
- **La sessione continua dopo il turno,** finché l'agente o tu non la fermate, così l'agente può
  rileggerla nel turno successivo. Ogni cartella esegue al massimo quattro sessioni di debug ed
  Editora otto; un avvio oltre questo limite viene rifiutato, e non viene fermato nulla per fare
  spazio.
- **Con una finestra IDE sulla cartella,** l'agente fa il debug in quella finestra: l'esecuzione
  compare nella sua finestra Debug, dove puoi fare passi o prenderne il controllo. Finché una
  sessione di debug avviata dall'ADE è ancora sulla cartella, le chiamate dell'agente restano
  nell'ADE finché non termina. Una finestra IDE sul checkout principale non prende il controllo del
  worktree di una sessione.

Segui e guidi la sessione dell'agente nel [pannello Debug](#debug).

## Non ancora disponibile

L'ADE è in alfa. Queste cose stanno arrivando:

- blocchi del ramo tenuti tra una sessione e l'altra.

## Risoluzione dei problemi

**Non succede nulla quando apro una sessione o le invio qualcosa.** La barra di stato dice *L’IA è
disattivata, quindi nessun agente può essere eseguito*: premi **Attiva IA** accanto, o attiva
**Abilita IA** e l'**Agente IA** in [Impostazioni → IA](/docs/ai#turning-it-on)
da una finestra IDE.

**L'agente non è partito: la cartella non è attendibile.** Hai rifiutato la domanda
sull'attendibilità. Apri di nuovo la sessione e rendi attendibile la cartella, o rendila attendibile
in [Cartelle attendibili](/docs/trusted-folders).

**L'IDE dice che la chat è «Già in esecuzione altrove».** L'ADE (o un'altra finestra IDE) esegue
quella chat, ed Editora l'ha portata in primo piano invece di avviare un secondo agente. Usala lì, o
prima fermala lì.

**Una sessione ripresa non mostra i turni precedenti.** La sessione è stata avviata prima che
Editora tenesse i log delle trascrizioni, e il suo agente non rimanda la vecchia conversazione quando
una sessione riprende. I nuovi prompt funzionano comunque, e l'agente ha ancora il suo contesto.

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
