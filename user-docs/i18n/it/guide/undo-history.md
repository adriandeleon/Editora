---
title: Cronologia annullamenti
description: "Torna a un qualsiasi checkpoint recente della sessione di modifica e recupera le modifiche non salvate dopo un arresto anomalo."
source: 23a070508669
---

Editora tiene, durante la sessione, una **sequenza di checkpoint** mentre modifichi, uno per
ogni raffica di digitazione. È più fine della
[Cronologia locale](/docs/local-history), che si basa sui salvataggi, e vale solo per la sessione
(non viene conservata, ed è disattivata nella modalità file di grandi dimensioni e per i documenti oltre un
milione di caratteri).

![Un file Python con la finestra strumenti Cronologia annullamenti a destra, che elenca checkpoint con l'orario, ciascuno con la riga che ha toccato](/screenshots/features/undo-history.png "La finestra strumenti Cronologia annullamenti: un checkpoint per ogni raffica di digitazione.")

Vengono conservati fino a **50** checkpoint, entro un limite di memoria, quale che sia il limite
raggiunto per primo: un file normale li ottiene tutti e 50, uno grande ne conserva meno. Il limite di memoria
è condiviso da **tutti i file aperti insieme** (64 milioni di caratteri), e i checkpoint più vecchi
se ne vanno per primi. Chiudere una scheda libera subito i suoi checkpoint.

L'annullamento normale (**Modifica: Annulla**, `C-/` nella mappatura Emacs, `Ctrl+Z` nelle
altre, `Cmd+Z` su macOS) toglie una parola o una riga alla volta, non un'intera
raffica di digitazione. Un passo di annullamento termina dopo una digitazione che finisce con uno spazio o un'interruzione
di riga, dopo una cancellazione che attraversa uno spazio, e dopo una pausa di 400 millisecondi. Un
incolla, uno snippet o una formattazione sono un passo a sé.

L'annullamento normale ha gli stessi limiti dei checkpoint: un documento conserva fino
a 300 passi di annullamento, e i passi di annullamento di tutti i documenti aperti insieme non contengono
più di 64 milioni di caratteri di testo. Oltre questo limite, il documento modificato meno di recente cede per primi i suoi
passi più vecchi, e ogni documento conserva almeno il suo passo più recente. Chiudere
una scheda libera subito i suoi passi di annullamento.

## Il popup (consigliato)

`undoHistory.jump` (`M-g v` nella mappatura Emacs) apre i checkpoint del buffer attivo come
popup filtrabile, ciascuno con un'anteprima della riga del cursore e l'ora in cui è stato catturato. Digita per
filtrare, poi scegline uno per tornare a quello stato. Il salto è un unico ripristino
annullabile, quindi puoi annullarlo (`edit.undo`).

![Il popup Cronologia annullamenti sopra shelf.py: un campo filtro e cinque checkpoint, dal più recente, ciascuno con la riga che ha toccato e l'ora in cui è stato preso](/screenshots/docs/undo-history-popup.png "Il popup Cronologia annullamenti: scegli un checkpoint per tornarci.")

## La finestra strumenti

La finestra strumenti **Cronologia annullamenti** (`M-g u`) mostra la stessa sequenza; fai doppio clic
o premi Enter su un checkpoint per tornarci. Il menu del clic destro di un checkpoint (o il
tasto Menu, o Shift+F10) contiene **Ripristina questo stato**, che è anche il comando
**Cronologia annullamenti: Ripristina questo stato** (`undoHistory.restoreSelected`). Il suo pulsante sulla barra laterale è disattivato per impostazione predefinita
(il popup è il punto di accesso principale); attivalo in **Impostazioni → Finestre strumenti**
o con `tool.undoHistory`.

## File senza annullamento

Un file di 200.000 righe o più (o di 16 MB o più), o uno con una riga di un milione di caratteri o più, si apre in
[Modalità Visualizzazione](/docs/editing#read-only-and-view-mode) e, una volta attivata la modifica, in
[modalità file di grandi dimensioni](/docs/troubleshooting#performance), che non conserva alcun passo
di annullamento. Lì la digitazione non è annullabile. Una **modifica in blocco** è trattata diversamente,
perché cambia testo che non stai guardando: Sostituisci nei file, una trasformazione
di righe, l'output di uno strumento esterno, una riscrittura dell'IA, una modifica dell'agente IA,
del server MCP o di un plugin, una modifica di un language server, e l'applicazione di una modifica da
un diff.

Prima di una modifica del genere Editora salva il testo corrente del file, comprese le modifiche non salvate,
nella [Cronologia locale](/docs/local-history) come
revisione etichettata "Prima di ‹operazione› (senza annullamento)", e la barra di stato dice dove si trova
la copia. La modifica attende un momento che la copia raggiunga il disco. Se la
copia non può essere fatta (la Cronologia locale è disattivata, il file è senza titolo, remoto o
cifrato, o la scrittura non riesce o non finisce in tempo), la modifica **non viene
applicata** e la barra di stato dice perché.

## Recupero dopo un arresto anomalo

I passi di annullamento e i checkpoint vivono in memoria. Per proteggere il testo non salvato da un
arresto anomalo, Editora tiene anche su disco una **copia di recupero** di ogni scheda che ha
modifiche non salvate, compresi i buffer senza titolo, in ogni finestra. Le copie si trovano nella
cartella `recovery/` della [cartella di configurazione](/docs/configuration).

Una copia viene scritta entro un secondo o due da una pausa nella digitazione, e almeno
ogni dieci secondi mentre continui a digitare; i documenti molto grandi vengono copiati meno
spesso. Viene rimossa quando salvi il file, lo ripristini, lo modifichi fino a riportarlo al testo
salvato, o chiudi la scheda. Una chiusura normale non ne lascia nessuna.
I [file cifrati](/docs/encrypted-files) non hanno copia di recupero, così il loro testo
non raggiunge mai il disco in chiaro.

### Dopo un'uscita anomala

Se Editora non si è chiuso normalmente (un arresto anomalo, un kill, una disconnessione, un'interruzione di corrente), al
successivo avvio si apre **Recupera modifiche non salvate**. Elenca ogni buffer conservato con il suo
nome, la posizione e l'ora in cui è stata fatta la copia, e segnala quelli che richiedono
attenzione:

- il file è **cambiato sul disco** da quando sono state fatte le modifiche,
- il file **non esiste più**, oppure
- il file è **remoto**.

| Pulsante | Effetto |
| --- | --- |
| **Ripristina tutto** (Enter), **Ripristina selezionati** | Apre il testo conservato in schede non salvate |
| **Scarta selezionati…**, **Scarta tutto…** | Elimina le copie, dopo una conferma |
| **Decidi più tardi** (Escape) | Non cambia nulla; l'elenco viene riproposto al prossimo avvio |

**Il ripristino non scrive mai nei tuoi file.** Il testo si apre in una scheda segnata come
non salvata, con la codifica e i fine riga del file, e nulla raggiunge il
disco finché non salvi. Un file ripristinato che nel frattempo è cambiato sul disco viene
gestito come qualsiasi altro file cambiato sotto modifiche non salvate: Editora te lo dice
e chiede conferma prima che un salvataggio lo sovrascriva. Se il file è già aperto con modifiche
non salvate proprie, o è un file remoto la cui connessione non è aperta, il
testo recuperato si apre invece in un buffer separato senza titolo.

`file.recoverUnsavedEdits` (**File: Recupera modifiche non salvate…**) riapre l'elenco
in qualsiasi momento.

### Limiti e impostazione

- Un buffer oltre **16 milioni di caratteri** non ha copia di recupero. La barra di stato
  lo dice una volta; salva il file per conservare le modifiche.
- Le schede che non sono editor di testo (viste di immagini, esadecimali, PDF, diff e merge), un
  log seguito e un file caricato solo in parte non sono coperti.
- Una copia di recupero è testo semplice nella tua cartella di configurazione, leggibile solo dal tuo
  account utente dove la piattaforma lo permette.

L'impostazione è **Conserva una copia di recupero delle modifiche non salvate** in **Impostazioni →
Area di lavoro**, attiva per impostazione predefinita; anche `view.toggleCrashRecovery` (**Vista: Attiva/disattiva recupero dopo arresto
anomalo**) la cambia. Disattivarla rimuove le copie attuali. Le copie
lasciate da un'esecuzione precedente vengono comunque proposte.

Le altre cose che Editora propone di rimettere a posto dopo un'interruzione (un salvataggio che non
è finito, un refactoring interrotto) sono elencate in
[Risoluzione dei problemi](/docs/troubleshooting#after-a-crash-or-an-interrupted-save).

## Annulla l'ultima rimozione

Editora chiede allo stesso modo ovunque prima che qualcosa vada perso. La domanda
nomina ciò che se ne va, il suo pulsante di conferma porta il nome stesso dell'azione (Elimina, Ignora,
Sostituisci, Sovrascrivi, Ripristina) in rosso, e **Annulla** è il pulsante predefinito: Enter
conserva ciò che hai, e solo un clic sul pulsante rosso lo rimuove. Dove la
domanda offre un'azione sicura accanto a quella rossa, come Salva accanto a Ignora,
è invece l'azione sicura a essere predefinita. Ogni finestra di dialogo disegna Annulla a sinistra delle
sue azioni, allo stesso modo su Windows, macOS e Linux.

Alcune cose si rimuovono con un solo tasto e senza domanda, perché una domanda ogni
volta sarebbe noiosa: un'espressione di controllo; un breakpoint con una condizione, un messaggio di log o
un conteggio di passaggi; un gruppo o un filtro di breakpoint; un breakpoint di metodo o un watchpoint
di campo con una condizione; un breakpoint di eccezione; un valore fissato a una riga;
un segnalibro con un mnemonico; una scorciatoia che hai rimosso o ripristinato; una parola del tuo
dizionario personale; un'impostazione riportata al suo valore predefinito; e il valore di un progetto
tolto da un'impostazione. La barra di stato dice quando una di queste se ne va, e
**Modifica: Annulla l'ultima rimozione** (`edit.undoRemoval`, nel menu **Modifica**) rimette
l'ultima com'era: al suo posto nel suo elenco, con la sua condizione, il suo
stato di pausa o il suo mnemonico. Non ha un tasto finché non gliene assegni uno.

- Conserva le venti rimozioni più recenti di una finestra, finché la finestra non si chiude.
- Quando qualcosa non può più tornare dov'era (il suo file è stato chiuso, la
  riga dice qualcos'altro, il tasto ora esegue un altro comando, sulla riga c'è un nuovo
  breakpoint), lo dice e non cambia nulla.
- Un breakpoint o un segnalibro semplice non viene registrato: il tasto che l'ha rimosso
  lo rimette.
- Una rimozione fatta nelle Impostazioni viene segnalata nella barra di stato della finestra dell'editor e
  annullata dalla finestra dell'editor.

## Argomenti correlati

Questo completa l'**annullamento per parola/riga**, dove un annullamento rimuove una parola o una riga
anziché un'intera raffica contigua. Per un recupero a più lungo termine tra le sessioni,
vedi [Cronologia locale](/docs/local-history), che registra
i salvataggi; il [recupero dopo un arresto anomalo](#crash-recovery) è l'unico dei tre che
copre il testo che non hai salvato.
