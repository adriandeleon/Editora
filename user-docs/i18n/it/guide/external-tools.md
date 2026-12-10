---
title: Strumenti esterni
description: "Definisci i tuoi comandi da riga di comando ed eseguili sul file o sul buffer corrente, con macro, input tramite stdin e output flessibile."
source: 9aa8961caeef
---

Definisci i tuoi strumenti a riga di comando in **Impostazioni → Strumenti esterni** ed eseguili
sul file o sul buffer corrente, come in IntelliJ. La funzione è disponibile per impostazione predefinita (l'elenco
è vuoto finché non ne aggiungi uno) ed è disattivata nella modalità UI semplice.

La pagina elenca i tuoi strumenti a sinistra e i campi dello strumento selezionato a
destra: **Nome**, **Comando** (con **Sfoglia…**), **Argomenti**, **Cartella di
lavoro** (con **Sfoglia…**; vuota significa la cartella del file), **Input
standard**, **Output** e un interruttore **Abilitato**. Le modifiche si applicano mentre le fai:
un campo quando premi Enter, lo lasci o chiudi le Impostazioni, e gli elenchi e
l'interruttore subito. Non c'è un pulsante Salva. **Rimuovi** chiede prima conferma (Eliminare
«nome»?), con Annulla come scelta predefinita, e toglie l'assegnazione di tasti dello strumento. Rinominare uno
strumento ne mantiene l'assegnazione di tasti. Un nome che darebbe lo stesso comando di quello di un altro
strumento viene rifiutato.

![Le Impostazioni sulla pagina Strumenti esterni con uno strumento, Prettier: Comando npx, Argomenti prettier --write $FilePath$, una cartella di lavoro vuota, Input standard Nessuno, Output Mostra nella console e Abilitato attivo, con l'elenco delle macro sotto](/screenshots/docs/settings-external-tools.png "Uno strumento che esegue Prettier sul file corrente.")

## Macro

Il comando e gli argomenti di uno strumento espandono le macro `$Name$` a partire dal file attivo:

| Macro | Valore |
| --- | --- |
| `$FilePath$` | Percorso completo del file |
| `$FileDir$` | La cartella del file |
| `$FileName$` | Il nome del file |
| `$FileNameWithoutExtension$` | Il nome del file senza estensione |
| `$SelectedText$` | La selezione corrente |
| `$LineNumber$` / `$ColumnNumber$` | Posizione del cursore |
| `$ProjectFileDir$` | La radice del progetto |

## Input e output

Uno strumento può inviare la **selezione** o l'**intero buffer** allo stdin
del comando. Poi sceglie cosa fare con l'output:

- mostrarlo in una finestra strumenti **console** di sola lettura,
- **sostituire la selezione**,
- **sostituire l'intero buffer** (annullabile), oppure
- **inserirlo al cursore**.

Questo copre sia "eseguire un comando e leggerne l'output" sia le trasformazioni di testo con
filtri come `jq`, `sort` o `sed`.

**Sostituisci selezione** sostituisce il testo che era selezionato quando lo strumento
è partito, ovunque si siano spostati il cursore o la selezione nel frattempo.
In un [file grande senza annullamento](/docs/undo-history#files-without-undo), il
testo del file viene salvato nella cronologia locale prima che l'output di uno strumento ne sostituisca una
parte.

## Esecuzione

Ogni strumento che definisci diventa un proprio comando della palette (assegnabile a un tasto in
[Impostazioni → Mappature tasti](/docs/keymaps)). C'è anche **Strumenti esterni: Esegui…**
(`externalTool.run`, un selettore) e **Riesegui ultimo** (`externalTool.rerunLast`).
Gli strumenti vengono eseguiti fuori dal thread dell'interfaccia, uno strumento ancora in esecuzione dopo 2 minuti viene interrotto,
e l'output della console compare nella
finestra strumenti Strumenti esterni (`tool.externalTools`). Uno strumento che scrive nella
console la apre all'avvio, con un indicatore che gira finché lo strumento non termina; uno
strumento che scrive nell'editor fa girare invece l'intestazione di Strumenti esterni.
Su un file in una [cartella remota](/docs/remote), uno strumento viene eseguito sull'host di quel file,
tramite la stessa connessione SSH: `$FilePath$`, `$FileDir$` e `$ProjectFileDir$`
sono i percorsi dell'host, e una **Cartella di lavoro** che imposti è una cartella
sull'host. Serve che *Esegui comandi sull’host remoto* sia attivo; se è disattivato, la riga
di stato lo indica e non viene eseguito nulla.
Lo stesso vale per un progetto locale i cui strumenti vengono eseguiti
[in un container](/docs/remote#tools-in-a-container) o
[in WSL](/docs/remote#tools-in-wsl-windows): uno strumento viene eseguito lì, con i percorsi di quel
container o di quella distribuzione, quindi uno strumento che apre un programma su questo
computer (`open`, `code`, `explorer.exe`) lì non viene trovato. Finché non consenti
quel container o quella distribuzione, o con l'interruttore disattivato, gli strumenti vengono eseguiti qui.
