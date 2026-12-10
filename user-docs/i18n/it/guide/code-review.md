---
title: Revisione del codice
description: "Commenta le righe dei file del tuo repository, suggerisci modifiche, e rispondi, risolvi o scarta i thread di revisione, nell'editor e nei diff."
source: 53ce029cbda3
---

Editora ti permette di rivedere il codice dove lo leggi. Un **thread di revisione** è un
commento su una o più righe di un file in un repository Git, con le risposte
che ha ricevuto. I thread seguono le loro righe mentre il file cambia, e segnalano quando il codice
a cui si riferivano non c'è più. Sono tuoi e restano su questo computer a meno che tu non
scelga di [tenerli nel progetto](#keeping-threads-in-the-project).

## Commentare le righe

Seleziona le righe (o metti il cursore su una) ed esegui **Aggiungi commento di revisione**
(`review.addComment`), dalla palette dei comandi o dal menu contestuale dell'editor.
Scrivi il commento nel riquadro che si apre; è in Markdown. **Commenta**
lo salva.

**Suggerisci modifica** (`review.suggestChange`) inizia il commento con le
righe selezionate in un blocco di suggerimento, come su GitHub:

````markdown
Use a clearer name.

```suggestion
    int retryCount = 3;
```
````

Modifica le righe all'interno del blocco in come dovrebbero essere. Qualsiasi commento può
contenere un suggerimento in questo modo, anche una risposta.

## Leggere e rispondere a un thread

Un thread compare come un indicatore dopo la sua ultima riga, come il code lens di un
language server: `💬 2 · Use a clearer name.` indica il numero di commenti e l'inizio
del primo. Fai clic su di esso, o esegui **Mostra thread di revisione** (`review.showThread`) con
il cursore sulle sue righe, per aprire la sua scheda sotto le righe. La scheda mostra ogni
commento con il suo autore e l'ora, e ciò che un suggerimento propone. Da lì
puoi:

| Pulsante | Cosa fa |
| --- | --- |
| **Rispondi** | Aggiunge ciò che hai scritto nel riquadro. Rispondere a un thread risolto o scartato lo riapre. |
| **Risolvi** / **Riapri** | Segna il thread come concluso, o di nuovo come non concluso. |
| **Scarta…** | Chiude il thread senza intervenire, con il motivo che indichi. Il motivo viene conservato. |
| **Applica suggerimento** | Sostituisce le righe del thread con l'ultimo suggerimento, come un'unica modifica che Annulla ripristina, e risolve il thread. Nulla viene salvato finché non salvi. |
| **Modifica** | Cambia il tuo ultimo commento nel thread. |
| **Elimina** | Elimina il thread e tutti i suoi commenti, dopo averlo chiesto. |

**Commento di revisione successivo** (`review.next`) e **Commento di revisione precedente**
(`review.previous`) spostano il cursore da un thread all'altro nel file, e
ricominciano dall'altra estremità quando arrivano in fondo.

![Un thread di revisione aperto sulla riga 50 di Shelf.java: il percorso e la riga, il commento Round the subtotal to cents before it goes into total con il suo autore e l'ora, un campo di risposta e i pulsanti Rispondi, Risolvi, Scarta, Applica suggerimento, Correggi con l’agente, Modifica ed Elimina](/screenshots/docs/review-comment.png "Il thread di un commento, aperto alla sua riga.")

## Quando il codice cambia

Un thread è ancorato al testo delle sue righe e a una piccola parte di ciò che le
circonda, come lo è una [nota personale](/docs/bookmarks-notes). Le modifiche spostano il suo indicatore
insieme alle righe; quando salvi, il thread viene conservato dove si trovano ora le sue righe.
Quando le sue righe vengono modificate o eliminate, il thread è **obsoleto**: la sua scheda
lo dice, e **Applica suggerimento** viene rifiutato, perché le righe che sostituirebbe
non ci sono. Se le righe ritornano, con un annullamento o un ripristino, ritorna anche il
thread.

Un file che rinomini o sposti nella finestra strumenti Progetto porta con sé i suoi thread,
e lo stesso vale per una cartella. **Salva con nome** crea una copia senza thread propri:
l'originale li conserva.

## In un diff

In un diff affiancato in cui un lato è il tuo file così com'è sul disco (un file
confrontato con HEAD, un ramo o una revisione, o una modifica dell'albero di lavoro), il
margine di quel lato segna le righe che hanno un thread. Un clic sul segno apre il
file al thread con la sua scheda. **Aggiungi commento di revisione** e **Suggerisci
modifica** funzionano anche lì, con il cursore o la selezione sul lato del tuo file.

## Rivedere più file

Una revisione di più file (**Rivedi modifiche di lavoro**, **Rivedi modifiche
in stage**, uno stash, due revisioni o un file patch) li elenca per tipo: prima il sorgente,
poi i test, la configurazione, la documentazione e i file generati come i file di lock
e l'output minificato o compilato. All'interno del sorgente e dei test, un file che
un altro file della revisione usa viene prima di quel file, così leggi ciò che è
usato prima di ciò che lo usa: un file conta come usato quando un altro lo nomina (il suo nome
di file senza l'estensione, come parola intera). I file di testo semplice e i file i cui
nomi sono più corti di tre caratteri sono esclusi da questo ordinamento, e i file che
si usano a vicenda, o che non usano nulla, mantengono il loro ordine.

I file generati all'inizio sono nascosti: **Mostra N file generati** sotto l'elenco
li fa ricomparire, attenuati, e **Nascondi i file generati** li nasconde di nuovo. Una revisione
composta solo da file generati li mostra tutti. Quando la revisione contiene più di un
tipo, una piccola intestazione segna dove inizia ciascun tipo.

**Diff: Chiedi all’agente una guida alla revisione** invia i diff della revisione, in quell'ordine,
all'[Agente IA](/docs/ai) e chiede cosa fa la modifica, dove è più
probabile che sia sbagliata e in che ordine leggerla. All'agente viene chiesto di non
modificare alcun file. Quando l'Agente IA è spento ma le Azioni IA sono attive, la stessa
guida viene scritta invece dalle Azioni IA; con entrambi spenti, la barra di stato
dice cosa attivare. Vengono inviati fino a 80.000 caratteri di diff; il prompt dice
quanti file sono stati esclusi.

**Diff: Guida alla revisione con le azioni IA** usa sempre le Azioni IA (il
provider e il modello in Impostazioni → Azioni IA): la guida viene scritta man mano in una nuova
scheda `walkthrough.md` mostrata come anteprima Markdown, come **IA: Spiega
selezione**, e termina con il provider e il modello che l'hanno scritta.

## File visti

Una revisione di più file (**Rivedi modifiche di lavoro**, **Rivedi modifiche
in stage**, uno stash o due revisioni) ha una casella accanto a ogni file per segnarlo come visto,
e conta i file visti finora. Segnare il file che stai leggendo passa
al successivo che non hai ancora visto. **Diff: Segna il file della revisione come visto**
fa lo stesso dalla tastiera.

I segni sono conservati per repository nella cartella di configurazione di Editora, mai nel
progetto, quindi una revisione che riapri li ricorda. Un file il cui diff è cambiato
da quando lo hai segnato torna a comparire come non visto. Per le pull request, vedi
[GitHub](/docs/github): i loro segni sono quelli di GitHub.

## La finestra Commenti di revisione

**Finestra strumenti: Commenti di revisione** (`tool.reviews`) elenca i thread del
repository del file attivo, per file. Digita per filtrare per percorso, testo o autore.
**Risolti e scartati** mostra anche quelli. **Enter** o un doppio clic apre
un thread alle sue righe con la sua scheda, **Delete** lo elimina, e il menu di ogni
riga ha **Apri**, **Risolvi** o **Riapri**, ed **Elimina**.

![Shelf.java con un indicatore di commento e le sue prime parole alla fine della riga 50, e la finestra Commenti di revisione a destra che elenca quel thread aperto sotto il suo file, con un campo di filtro e un interruttore Risolti](/screenshots/docs/review-comments-window.png "La finestra Commenti di revisione elenca i thread del progetto per file.")

## Agenti

Un agente connesso tramite [MCP](/docs/mcp#review-comments), come Claude Code,
può leggere i thread, aggiungerne di propri sulle righe che ha rivisto, rispondere e risolvere un
thread una volta fatto ciò che il thread chiede, con una nota che lo dice. I suoi
commenti portano il suo nome; un rilievo che contrassegna con una gravità la mostra per prima,
`◆ IMPORTANT · Off by one`, e la sua scheda indica la categoria. Tu rispondi, risolvi
o scarti questi thread come qualsiasi altro.

In Claude Code, `/mcp__editora__review_changes` gli chiede di rivedere le tue
modifiche non registrate e di lasciare qui i suoi rilievi, e
`/mcp__editora__fix_open_comments` gli chiede di occuparsi dei thread aperti
(vedi [Prompt MCP](/docs/mcp#prompts)).

## Rilievi

Un rilievo è un thread che un agente ha contrassegnato con una gravità: blocker, important,
minor o nit. **Rilievi** nella finestra Commenti di revisione
(`review.toggleFindings`) elenca solo quelli, di tutti i file insieme, i più
gravi per primi. Il menu di ogni riga, come la scheda, ha:

| Riga | Cosa fa |
| --- | --- |
| **Correggi con l’agente** | Invia alla finestra strumenti [Agente IA](/docs/ai#ai-agent) cosa correggere: il file e le sue righe come sono ora, ogni commento e il suggerimento, se c'è. Risolvi il thread una volta fatto. |
| **Copia prompt di correzione** | Copia lo stesso testo, da incollare in un agente in un terminale, come Claude Code. Include l'id del thread, così un agente con gli strumenti MCP di Editora può risolvere il thread da solo. |
| **Scarta…** | Chiude il rilievo con il tuo motivo. |

**Correggi il thread di revisione con l’agente** (`review.fixWithAgent`) e **Copia prompt
di correzione** (`review.copyFixPrompt`) fanno lo stesso per il thread al cursore.
Funzionano su qualsiasi thread, anche su un tuo commento.

Un rilievo scartato resta scartato: un agente che prova ad aggiungere di nuovo un rilievo sulle
stesse righe viene rifiutato e riceve il tuo motivo.

### Inviare tutti i tuoi commenti insieme

**Invia i commenti di revisione all’agente** (`review.sendWaitingToAgent`, in IA →
Rivedi con l’agente, e **Invia all’agente** in cima alla finestra Commenti di revisione) invia all'Agente
IA ogni thread aperto del repository che stai rivedendo in cui l'ultima parola è
tua, in un solo messaggio, file per file e riga per riga. Commenta le righe di un
diff mentre lo leggi, poi inviale tutte: le correzioni dell'agente arrivano come il suo
turno successivo, che rivedi come qualsiasi altro. Il pulsante conta i thread
in attesa. Ogni thread viene inviato una volta; rispondigli (dopo che l'agente ha risposto, per esempio)
e torna in attesa. Un rilievo dell'agente stesso non gli viene rimandato finché non
rispondi. Risolvi ogni thread una volta fatto.

## Tenere i thread nel progetto

I thread sono conservati in `reviews.json` nella
[cartella di configurazione](/docs/configuration) di Editora, per repository: privati per te e per questo
computer. Attiva **Impostazioni → Git → Tieni i commenti di revisione nel progetto** per
tenere invece i thread di ogni repository nel suo `.editora/reviews.json`,
che puoi includere in un commit e condividere. I thread già scritti restano dove sono stati
scritti.

Tutte le finestre condividono un'unica copia dei thread di un repository. Quando il file cambia
sul disco (un pull, un cambio di ramo, il commit di un collega), le tue modifiche vengono unite
a esso thread per thread e commento per commento, così non si perdono quelle di nessuna delle due parti. Se
il file non può essere letto, per esempio perché un merge ci ha lasciato dei marcatori di conflitto,
o perché l'ha scritto un Editora più recente, Editora non lo sovrascrive mai: la barra di stato
dice perché, i tuoi nuovi commenti vengono tenuti in memoria e vengono aggiunti al file
quando può essere letto di nuovo (la prossima volta che apri uno dei file del
repository).
