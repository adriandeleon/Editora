---
title: Diff e merge
description: "Revisioni di file, cartelle, patch e Git; risultati modificabili; azioni sui blocchi; e risoluzione dei merge a tre vie."
source: 734d5d8b4c11
---

Editora ha un visualizzatore di differenze e un risolutore di conflitti di merge integrati. I confronti
basati su Git richiedono [Git](/docs/git) attivo; il confronto di due file qualsiasi
no.

## Visualizzatore di differenze

Confronta i file in una scheda dedicata, **affiancati** o **unificati**, con sfondi per
riga, enfasi sulle parole all'interno della riga, nastri di modifica tra blocchi correlati
e una panoramica dell'intero documento sul bordo destro.

![Un diff affiancato di Themes.java, HEAD a sinistra e l'albero di lavoro a destra, con una riga modificata evidenziata, l'enfasi sulle parole al suo interno e le righe invariate compresse](/screenshots/features/diff-merge.png "Il visualizzatore di differenze, affiancato, con le righe invariate compresse.")

| Confronto | Comando | Tasto Emacs |
| --- | --- | --- |
| Con HEAD | `diff.vsHead` | `C-x v =` |
| Con un commit | `diff.vsCommit` | (palette) |
| Con un ramo | `diff.vsBranch` | (palette) |
| Con un tag | `diff.vsTag` | (palette) |
| Con un altro file | `diff.compareWith` | (palette) |
| Appunti o testo vuoto con il file attivo | `diff.compareClipboard` / `diff.compareBlank` | (palette) |
| Due cartelle in modo ricorsivo | `diff.compareDirectories` | (palette) |
| Tutte le modifiche in stage | `diff.reviewStaged` | (palette / finestra Commit) |
| Tutte le modifiche non in stage e non tracciate | `diff.reviewUnstaged` | (palette / finestra Commit) |
| Aprire un `.patch`/`.diff` nel visualizzatore | `diff.openPatchFile` | (palette) |

Le altre mappature non assegnano nessuno di questi comandi per impostazione predefinita; il
[riferimento delle scorciatoie](/keybindings) elenca ogni mappatura.

Quando un file è aperto, il suo testo attuale (anche non salvato) viene usato come
lato di lavoro. Un file unificato `.patch`/`.diff` si apre come un'unica revisione navigabile di più file,
con stato e statistiche per file, e ogni blocco riporta i numeri di riga che la sua
intestazione dichiara, quindi un blocco alla riga 500 è numerato da 500 e lo spazio tra
due blocchi è visibile. Le revisioni Git offrono la stessa navigazione su ogni
file in stage o dell'albero di lavoro. I diff aperti **si aggiornano in tempo reale** quando i
file sottostanti cambiano sul disco o dopo un'operazione Git come un commit, uno stage
o un checkout, mantenendo la modifica selezionata, le posizioni di scorrimento, il lato
attivo e il divisore dell'elenco dei file.

I controlli del confronto possono ignorare gli spazi o le maiuscole, usare l'allineamento intelligente delle righe,
comprimere il contesto invariato, mandare a capo le righe lunghe, cambiare disposizione, scambiare i lati ed
esportare una patch. Gli input binari e quelli molto grandi si riducono a metadati sicuri o a confronti di righe
limitati invece di essere decodificati o mostrati come testo normale, e
quei confronti ridotti restano in sola lettura. In un blocco di righe riscritte le
righe rimosse sono elencate per prime e le loro sostituzioni dopo, con o
senza allineamento intelligente.

I controlli sono anche comandi, e agiscono sul diff in cui si trova la tastiera:

| Azione | Comando |
| --- | --- |
| Confrontare gli spazi esattamente, rifilati o per niente | `diff.cycleWhitespace` |
| Comprimere o mostrare le righe invariate | `diff.toggleCollapseContext` |
| Mandare a capo le righe lunghe | `diff.toggleWrapLines` |
| Evidenziare le parole cambiate nelle righe cambiate | `diff.toggleWordHighlight` |
| File successivo / precedente di una revisione di patch o di cartelle | `diff.nextFile` / `diff.previousFile` |
| Aprire il file alla riga modificata al cursore | `diff.openLineInEditor` |
| Esportare il confronto come patch | `diff.exportPatch` |

**Esporta patch…** salva il confronto corrente come file `.patch` unificato. La
patch mantiene i fine riga di ciascun lato, quindi una patch creata da un file con fine riga di Windows
(CRLF) si applica a quel file, e conserva l'assenza della nuova riga finale su
uno qualsiasi dei lati modificati. Un file in una codifica a byte singolo come Latin-1 o
Windows-1252 riceve la patch in quella codifica; altrimenti la patch è in UTF-8. La
patch viene calcolata in background, e due testi che non hanno quasi nulla in
comune vengono scritti come un unico blocco. L'esportazione non è disponibile quando un lato è binario o
troppo grande per essere caricato.

Un `.patch`/`.diff` aperto per la revisione può essere applicato dal visualizzatore:
**Diff: Applica la patch esaminata all’albero di lavoro** (`diff.applyPatchToWorkingTree`)
o **Diff: Applica la patch esaminata all’indice** (`diff.applyPatchToIndex`).

Per creare una patch dalle modifiche in stage, da quelle non in stage o da un commit, o per applicarne
una all'albero di lavoro o all'indice, vedi [Patch di Git](/docs/git#patches).

### Intelligenza del codice in un diff

Quando un lato di un diff è il tuo file (una modifica dell'albero di lavoro, o un file
confrontato con HEAD, un ramo o una revisione), questi comandi funzionano da quel
lato, nella vista affiancata:

- **Mostra documentazione (hover)** risponde sul diff, al cursore.
- **Vai alla definizione** e **Trova riferimenti** aprono il file alla riga e alla colonna
  del cursore e partono da lì.
- **Mostra nella mappa** (`projectMap.revealActiveFile`) mostra quel file nella
  Mappa del progetto.

Usano le tue scorciatoie abituali e funzionano ovunque il cursore si trovi su una riga del
tuo file: sul suo lato, sulle righe invariate dell'altro lato (sono le stesse
righe) e, nella vista unificata, sulle righe invariate e aggiunte.

Su una riga che il tuo file non ha, come una riga modificata della revisione o una
riga rimossa nella vista unificata, **Mostra documentazione (hover)** e **Vai alla definizione** interrogano
la revisione stessa. Editora passa il testo della revisione al language server del tuo file
come documento temporaneo, accanto al file ma mai scritto sul
disco, pone l'unica domanda e lo chiude di nuovo. Una definizione all'interno della
revisione sposta lì il cursore del diff; una definizione altrove si apre come al solito.
Il language server del file deve essere in esecuzione (apri il file una volta se non lo
è), e una revisione troppo grande per il server non viene inviata. La maggior parte dei server risponde per
un documento del genere. Il server Java risponde solo in una cartella attendibile, dove
carica la tua build; altrove vede ogni file da solo. gopls lo legge come parte del pacchetto del file, quindi per un momento
segnala le dichiarazioni della revisione come dichiarate due volte. rust-analyzer non dà
risposta, perché il documento non fa parte del crate. **Trova riferimenti** e **Mostra nella mappa** dicono che la riga
non è nel tuo file. In un diff tra due revisioni non c'è alcun file, e i
comandi funzionano come ovunque.

## Confronti di cartelle

Fai clic con il tasto destro su una cartella nell'albero del progetto per confrontarla ricorsivamente con HEAD, un
ramo, un tag o una revisione scelta. `git.compareBranch` rivede ogni file che
differisce tra un ramo e quello corrente, e il Git Log rivede un commit
o la differenza tra due commit selezionati (vedi
[Git Log](/docs/git#git-log)). Puoi anche confrontare due cartelle qualsiasi con
`editora --diff-ui DIR DIR`. La scansione avviene in background, rispetta le regole di esclusione di Git
su entrambi i lati, esclude `.git` ed elenca solo i file modificati, presenti solo a sinistra
o solo a destra in una revisione caricata su richiesta.

`editora --diff-ui LEFT RIGHT` avvia un'area di lavoro di confronto isolata senza
ripristinare una normale sessione di Editora. Usa il pulsante con il simbolo di Editora nella sua barra degli strumenti
(o **Diff: Esci dalla finestra solo diff**, `diff.exitDiffMode`) per ripristinare l'interfaccia
completa senza chiudere o ricaricare il confronto. Quando Editora è già
in esecuzione, il confronto si apre in una finestra propria di quell'editor
(vedi [Un solo editor, non due](/docs/cli#one-editor-not-two)).

## Applicare le modifiche

Sul lato modificabile, le frecce nel margine ti permettono di **applicare le modifiche blocco per blocco**: una
freccia singola su ogni riga modificata e una freccia doppia all'inizio di un intero
blocco. **Applica tutte le modifiche** nella barra degli strumenti sostituisce in blocco il file modificabile con l'altro lato
(dopo una conferma). I confronti Git offrono anche le azioni per aggiungere allo stage, rimuovere dallo stage
e ripristinare il blocco o la riga selezionati, oltre a Copia blocco e Apri riga
modificata nell’editor.

Le applicazioni passano per un buffer annullabile, quindi **Annulla** e **Salva** nella barra degli strumenti
agiscono su di esse e nulla viene scritto sul disco finché non salvi. Quale lato sia
modificabile dipende dal confronto (il file di lavoro per il confronto con HEAD e con un commit,
il tuo file locale per Confronta con). I fine riga e lo stato della nuova riga finale vengono
mantenuti, e un contenuto locale non aggiornato viene rifiutato invece di essere sovrascritto.

Per un confronto locale, **Modifica risultato locale** apre sotto il diff una bozza del risultato
con evidenziazione della sintassi. Modificare la bozza ricalcola il diff dopo una breve pausa; applicarla
cambia l'editor reale con un'unica operazione protetta e annullabile. Non viene mai salvata
implicitamente. Le bozze del risultato partecipano alla protezione alla chiusura di schede e finestre, quindi un
risultato modificato non può sparire senza la stessa scelta Salva / Scarta / Annulla
di un buffer normale. I blocchi Git o dell'indice non aggiornati vengono rifiutati invece di essere applicati
a un albero di lavoro più recente.

Le stesse azioni funzionano dalla tastiera:

| Azione | Comando |
| --- | --- |
| Applicare al file locale la modifica al cursore, o solo la sua riga | `diff.applyChange` / `diff.applyLine` |
| Copiare la nuova riga finale dell'altro lato, o la sua assenza | `diff.applyFinalNewline` |
| Annullare l'ultima modifica applicata | `diff.undoApplied` |
| Salvare il file a cui sono state applicate le modifiche | `diff.saveResult` |
| Aggiungere allo stage, rimuovere dallo stage o ripristinare solo la riga al cursore | `diff.stageLine` / `diff.unstageLine` / `diff.revertLine` |
| Applicare o reimpostare il risultato modificato | `diff.applyResult` / `diff.resetResult` |

## Conflitti di merge

Quando Git ha stadi dell'indice non uniti, `merge.resolve` apre un risolutore
a tre vie che usa l'antenato comune, il nostro lato e il loro. Le modifiche indipendenti e identiche
si combinano automaticamente; le regioni divergenti offrono le scelte Base, Nostro e Loro
sopra un risultato modificabile. L'applicazione è annullabile e protetta contro un
buffer cambiato mentre il risolutore era aperto. Una volta che modifichi il risultato a
mano, scegliere un'altra risoluzione non può cancellare quelle modifiche senza avvisarti.

Il risolutore raggruppa le modifiche come fa Git: le modifiche su righe vicine sono
un unico conflitto, quindi ogni regione che Git ha segnalato come conflitto viene mostrata e nessuna viene
combinata senza che tu la veda. Ogni conflitto può ricevere **Accetta il nostro**, **Accetta il loro**,
**Accetta entrambi** o **Accetta la base**, e l'intestazione conta quanti sono
risolti. Un conflitto che lasci irrisolto viene riscritto esattamente com'era.

Se il file differisce dal merge delle tre versioni fatto da Git, per esempio
perché hai già risolto alcuni conflitti a mano, il risolutore lavora a partire dai
marcatori di conflitto che il file ha ancora, e ciò che hai risolto resta risolto.
Quando non può capire cosa vuoi, il più delle volte perché il file non ha più marcatori
e sembra già risolto, lo chiede: **Parti dalle versioni di Git** mostra
di nuovo ogni conflitto, e applicare quel risultato sostituisce il contenuto del file;
**Usa i marcatori del file** è offerto quando il file ha ancora marcatori; Annulla
lascia il file com'è.

Quando il file è uno dei file in conflitto del repository e il risultato non ha più
conflitti, applicarlo salva anche il file e lo aggiunge allo stage, il che lo rimuove
dal gruppo Conflitti della finestra Commit. Una risoluzione parziale viene solo scritta
nel buffer. La finestra Commit è dove sono elencati i file in conflitto, con
le azioni per mantenere un lato e Segna come risolto e i controlli Continua / Salta / Interrompi
per l'operazione; vedi
[Operazioni in corso e conflitti](/docs/git#operations-in-progress-and-conflicts).
