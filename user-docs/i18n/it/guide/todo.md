---
title: Evidenziazione dei TODO
description: "Evidenzia TODO, FIXME e i tuoi pattern regex nell'editor e raccoglili in una finestra strumenti."
source: 1b34f6e98c1a
---

Editora evidenzia i **pattern in stile TODO / FIXME** ovunque compaiano,
come IntelliJ, e li raccoglie in una finestra strumenti **TODO**. È attivo per impostazione predefinita.

![Un file Java con commenti TODO evidenziati nell'editor e, sotto, la finestra strumenti TODO raggruppata per file](/screenshots/features/todo-highlighting.png "Commenti TODO evidenziati nell'editor e raccolti nella finestra strumenti TODO.")

## Nell'editor e nella finestra strumenti

- Le corrispondenze sono evidenziate nel testo ed elencate nella finestra strumenti **TODO**
  (`tool.todo`, `M-g o`), raggruppate per file. Fai doppio clic su un risultato per saltarci.
- In una finestra di progetto, la finestra strumenti scansiona l'albero del progetto, più gli eventuali
  file aperti al di fuori di esso. Salta ciò che `.gitignore` esclude, e ogni cartella
  `node_modules`, finché **Escludi dalla ricerca i file e le cartelle in
  .gitignore** è attivo (Impostazioni → Ricerca).
- Nella finestra **Nessun progetto**, la finestra strumenti elenca solo la scheda corrente e
  si aggiorna mentre la modifichi. È nascosta, pulsante della barra laterale compreso, finché la scheda
  non ha TODO; un nuovo file non salvato conta come se non ne avesse. Se era aperta quando
  è stata nascosta, ricompare alla prossima scheda o modifica che ha dei TODO.
- Le corrispondenze compaiono anche come **strisce di panoramica** sulla barra di scorrimento e sul
  bordo della minimappa, ciascuna nel colore del suo pattern. Fai clic su una striscia per saltare, passaci sopra
  per vedere la riga.

## Pattern

Configura i pattern in **Impostazioni → TODO → Evidenziazione TODO**. Ogni riga ha
una casella di attivazione, un nome, una regex, un selettore di colore, **Aa** (maiuscole/minuscole) e un
pulsante di rimozione. Sei sono inclusi per impostazione predefinita, ciascuno nel proprio colore: **TODO**,
**FIXME**, **HACK**, **NOTE**, **XXX** e **DONE**. Aggiungine uno al volo dalla
palette con **TODO: Aggiungi pattern…** (`todo.addPattern`).

- **Aggiungi pattern** aggiunge una riga vuota con il cursore nel suo nome. Digita un nome
  come `BUG` e la regex si compila come `\bBUG\b`, il nome come parola intera.
  Finché la regex è ancora quella derivata dal nome, rinominare il pattern cambia anche lei;
  una regex che hai scritto tu viene lasciata com'è.
- Una riga richiede un nome e una regex. Un nome vuoto, una regex vuota o una regex
  non valida colorano il campo di rosso, con il motivo nel suo tooltip, e non vengono
  salvati finché non li correggi.
- Il pulsante di rimozione chiede conferma prima di eliminare un pattern; **Annulla** è la
  scelta predefinita.

## TODO strutturati

Una corrispondenza può portare un tag e una priorità dopo la sua parola chiave:

```
// TODO [auth] (high) fix token refresh
```

La forma è `KEYWORD [tag] (priority) description`. Solo la parola chiave è
obbligatoria; il tag e la priorità sono facoltativi e vengono in quest'ordine. I due punti
subito dopo la parola chiave vanno bene (`TODO: fix it`). La priorità è una tra
`critical`, `high`, `medium` o `low`, in maiuscolo o minuscolo. Ogni parte ha il
proprio colore, impostato in **Impostazioni → TODO → Colori delle parti TODO** o con
`todo.setPartColor`.

Il selettore **Raggruppa per** della finestra strumenti raggruppa le corrispondenze per **File**,
**Priorità**, **Tag** o **Parola chiave**. Fai clic con il destro su una corrispondenza per modificarla nel
sorgente: **Segna come completato** riscrive la sua parola chiave in `DONE` (**Riapri** la annulla),
**Priorità** imposta o cancella la priorità, e **Modifica descrizione…** cambia il
testo. Le stesse azioni agiscono sulla corrispondenza selezionata dalla palette:
`todo.markSelectedDone`, `todo.reopenSelected`, `todo.setSelectedPriority` e
`todo.editSelectedDescription`.

## Comandi

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Mostra o nascondi la finestra strumenti TODO | `tool.todo` | `M-g o` |
| Ripeti la scansione | `todo.refresh` | (palette) |
| Aggiungi un pattern | `todo.addPattern` | (palette) |
| TODO successivo / precedente | `todo.next` / `todo.previous` | `M-g ]` / `M-g [` |
| Imposta il colore di una parte | `todo.setPartColor` | (palette) |

L'evidenziazione gira fuori dal thread dell'interfaccia ed è ritardata (debounce), e la scansione del progetto è
pigra (solo quando la finestra strumenti è aperta o viene aggiornata), quindi resta leggera.
Senza un progetto, `tool.todo` e `todo.refresh` su una scheda senza TODO lo segnalano
nella barra di stato invece di aprire una finestra vuota. Usa
*Vista: Attiva/disattiva evidenziazione TODO* per disattivarla.
