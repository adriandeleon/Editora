---
title: Segnalibri e note
description: "Segnalibri e note personali associati al codice o alle cartelle del progetto, con navigazione tra i file."
source: 02f6fa88ab9d
---

Due modi per annotare il codice. Entrambi sono separati per progetto e salvati fuori dai tuoi
file.

## Segnalibri

Attiva o disattiva un segnalibro su una riga con `C-c m`, o dal menu del clic destro dell'editor
(**Aggiungi / Rimuovi segnalibro**, che agisce sulla riga su cui hai fatto clic). Mostra un
indicatore nel margine e può contenere una breve nota. L'indicatore in sé serve solo a mostrarlo.
Fare clic sul margine non attiva un segnalibro, perché la striscia dei breakpoint e il ▶ di Esegui
sono bersagli stretti dentro lo stesso margine e un clic un po' fuori aggiungerebbe un
segnalibro indesiderato invece di colpire ciò a cui miravi.

![La finestra strumenti Segnalibri accanto a Shelf.java: segnalibri raggruppati sotto il progetto corrente e poi per file, ciascuno con il testo e il numero della sua riga; il margine dell'editor segna la riga con il segnalibro](/screenshots/docs/bookmarks.png "La finestra strumenti Segnalibri raggruppa i segnalibri per progetto e per file.")

I menu dell'albero del progetto e della Mappa possono aggiungere un segnalibro alla prima riga di un file senza
aprirlo prima, o associare un segnalibro direttamente a una cartella. Entrambe le viste mostrano
un piccolo indicatore di segnalibro dopo il nome del file o della cartella.

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Attiva o disattiva il segnalibro | `bookmarks.toggle` | `C-c m` |
| Successivo / precedente nel file | `bookmarks.next` / `previous` | `C-c ]` / `C-c [` |
| Vai a (tra i file) | `bookmarks.jump` | `M-g b` |
| Assegna un mnemonico | `bookmarks.setMnemonic` | (palette) |

### Mnemonici

Un segnalibro può portare un **singolo carattere**, e quel carattere diventa una
scorciatoia che ci salta da qualsiasi punto del progetto. Assegnane uno con
`bookmarks.setMnemonic` sulla riga con il segnalibro; una risposta vuota lo cancella. In un
buffer [ristretto](/docs/editing#the-emacs-editing-model) il comando ti chiede
di allargarlo prima.

Un mnemonico è **unico all'interno di un progetto**, quindi `3` indica un solo punto nel
progetto e non un punto per file. Così la sua combinazione salta sempre a un'unica
posizione. Assegnarne uno già in uso lo sposta, senza alcun messaggio di errore.

Ognuna delle dieci cifre ha il proprio comando, da `bookmarks.gotoMnemonic0` a
`bookmarks.gotoMnemonic9`, così puoi assegnare a ciascuna una singola combinazione in
**Impostazioni → Mappature tasti** e saltare con un solo tasto e senza domande.
Anche le lettere funzionano come mnemonico e si raggiungono dal selettore dei segnalibri; solo
le cifre hanno un comando proprio da associare a un tasto.

La finestra strumenti mostra il mnemonico **per primo nella riga**, perché è l'unica parte
di un segnalibro che altrimenti resta invisibile.

### La finestra Segnalibri

La finestra strumenti **Segnalibri** (`M-2`) li elenca tra i file in un ordine che
decidi tu: riordina un segnalibro o un intero gruppo di file con Alt+Su/Giù, con
**Sposta su** / **Sposta giù** nel menu del clic destro, o trascinandoli. Li raggruppa per progetto, mostrando sempre il gruppo **Generale**
(senza progetto) più il **progetto corrente**, con un interruttore **Mostra quelli di tutti i progetti**
(`bookmarks.toggleAllProjects`) per rivelare i segnalibri di ogni altro
progetto e saltarci. Anche le azioni sulle righe sono comandi, e agiscono sulla riga
selezionata: `bookmarks.moveSelectedUp` / `bookmarks.moveSelectedDown`,
`bookmarks.editSelectedNote`, `bookmarks.deleteSelected` e
`bookmarks.deleteAllInSelectedFile`. I segnalibri seguono
il loro contenuto durante le modifiche, e vengono riancorati al testo salvato della riga quando
un file cambia fuori dall'editor, così sopravvivono alle modifiche esterne. Sono salvati in
`bookmarks.json`.

## Note personali

Le note personali associano un'annotazione a una **parola, riga, intervallo o cartella
del progetto**, salvata *fuori* dal file. Sono pensate per codice in sola lettura, generato o
condiviso, e per il contesto del progetto che non appartiene a un file sorgente.
Le note sono **attive per impostazione predefinita**; attivale o disattivale in **Impostazioni → Area di lavoro → Funzionalità**
(*Attiva note personali*).

![La finestra strumenti Note personali accanto a Shelf.java, che elenca una nota alla riga 48, Check the discount rounding before the release; la riga annotata è colorata nell'editor e segnata nel margine](/screenshots/docs/notes.png "Una nota personale su una riga: colorata nell'editor ed elencata nella finestra strumenti Note personali.")

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Aggiungi una nota | `notes.add` | `C-c n` |
| Modifica la nota al cursore | `notes.editNote` | `C-c e` |
| Risolvi / riapri la nota | `notes.toggleResolved` | (palette) |
| Successiva / precedente | `notes.next` / `previous` | (palette) |
| Vai a (tra i file) | `notes.jump` | `M-g n` |
| Ricerca nel testo completo | `notes.search` | (palette) |
| Elimina la nota sulla riga | `notes.delete` | (palette) |
| Esporta le note in JSON | `notes.export` | (palette) |

Aggiungine una dal menu del clic destro dell'editor (*Aggiungi nota personale* / *Aggiungi nota alla
selezione*) o con `C-c n`. Un tratto annotato riceve un'evidenziazione tenue e un
indicatore iniziale ambra su cui puoi **fare clic per modificarla**, e passandoci sopra si vede il corpo della nota reso come
Markdown. I corpi delle note si modificano in una finestra di dialogo su più righe (Ctrl/Cmd+Enter salva)
che rispetta i tasti di movimento del cursore della tua mappatura.

Puoi anche aggiungere una nota alla prima riga di un file, o una nota direttamente a una cartella,
dal menu dell'albero del progetto o della Mappa. Un indicatore dopo il nome rende visibili i percorsi
annotati durante la navigazione. Le note delle cartelle compaiono come tooltip nell'albero del progetto;
attivare la voce di una cartella nella finestra Note personali apre l'esplora progetto con
quella cartella selezionata.

Le note seguono il loro ancoraggio durante le modifiche e si ricollocano in base al testo
circostante quando un file cambia dall'esterno, segnandosi come orfane solo se
l'ancoraggio scompare. La finestra strumenti **Note personali** (`M-5`) le raggruppa per file
con un filtro e, come Segnalibri, le raggruppa per progetto, Generale più quello
corrente, con un interruttore **Mostra le note di tutti i progetti** (`notes.toggleAllProjects`). Le sue
azioni sulle righe agiscono sulla nota selezionata anche dalla palette: `notes.editSelected`,
`notes.toggleSelectedResolved`, `notes.deleteSelected` e
`notes.deleteAllInSelectedFile`. Le righe di file e cartelle usano icone
corrispondenti, così i loro obiettivi restano chiari. Sono salvate in `notes.json`. Un secondo
interruttore, **Evidenzia il testo che ha una nota personale** (**Impostazioni → Editor → Visualizzazione**, o
`view.toggleNoteIndicators`), nasconde solo l'evidenziazione e il suo indicatore iniziale
lasciando attive le note. L'evidenziazione copre solo il testo della nota su ogni
riga visiva di una riga a capo, e una nota su una riga compressa compare quando la piegatura viene
aperta.

I riferimenti al sorgente nella finestra Note personali usano lo stesso stile compatto e attenuato per i numeri di riga
di Struttura e Segnalibri, così il testo della nota resta visivamente in primo piano.
