---
title: Macro da tastiera
description: "Registra una sequenza di modifiche e riproducila, dai un nome alle macro e salvale, e assegnale ai tasti."
source: 93c381730e3f
---

Editora registra e riproduce **macro da tastiera**, alla maniera di Emacs. La registrazione cattura
fedelmente il flusso intercalato dei comandi invocati e del testo digitato letteralmente, e
la riproduzione ripete esattamente la stessa sequenza, quindi la digitazione riprodotta passa per gli stessi
aiuti di chiusura e indentazione automatica della digitazione dal vivo.

## Registrare e riprodurre

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Avviare la registrazione | `macro.startRecording` | `F3` |
| Interrompere la registrazione | `macro.stopRecording` | `F4` |
| Avviare o interrompere la registrazione | `macro.toggleRecording` | (palette) |
| Annullare la registrazione | `macro.cancelRecording` | (palette) |
| Riprodurre l'ultima macro | `macro.replayLast` | `C-x e` |
| Riprodurre N volte | `macro.replayLastN` | (palette) |

Le altre mappature assegnano per impostazione predefinita un insieme più ridotto: **Ctrl+Shift+R** avvia o
interrompe una registrazione nella mappatura CUA, e **Ctrl+Shift+Q** riproduce l'ultima macro
nella mappatura Sublime Text. **Avvia registrazione**, **Interrompi registrazione** e
**Riproduci ultima** sono nel menu **Strumenti** stesso; **Annulla registrazione**, **Riproduci
ultima N volte** e i comandi delle macro salvate sono nel suo sottomenu **Macro**. Ogni
comando delle macro è nella palette dei comandi e gli si può assegnare un tasto in
[Impostazioni → Mappature tasti](/docs/keymaps).

Mentre registri, la barra di stato mostra **● REC**; fai clic per fermare. **Esc** (o
`C-g` nella mappatura Emacs) con il focus nel documento annulla la registrazione
e conserva la macro precedente. Anche una registrazione vuota lascia
al suo posto la macro precedente.

### Cosa viene registrato

- I comandi che invochi, da tastiera, menu o palette.
- Il testo che digiti, compresa la digitazione su più cursori e il testo da un metodo
  di input.
- I tasti che agiscono anziché scrivere: Enter, Tab, Shift+Tab, Backspace, le frecce,
  Escape. Vengono riprodotti per lo stesso percorso del tasto, quindi un Tab riprodotto
  espande uno snippet o indenta esattamente come dal vivo.
- **I riquadri di input.** Il testo e i tasti digitati nella barra di ricerca, in un riquadro sovrapposto o in un
  selettore vengono registrati e riprodotti in quel riquadro. Registrare `C-s`, `foo`,
  Enter, Esc si riproduce come una ricerca di *foo*. Esc dentro un riquadro chiude il
  riquadro e viene registrato; non annulla la registrazione.
- Un prefisso numerico: `C-u 5` seguito da un tasto viene registrato così come è digitato.

I clic del mouse non vengono registrati, quindi sposta il cursore con la tastiera. Un comando
che apre una finestra di dialogo bloccante non può essere automatizzato: ciò che fai nella finestra
non viene registrato, e una riproduzione si ferma a quel passo ad aspettarti. In entrambi i casi compare un suggerimento nella
barra di stato mentre registri.

![Shelf.java durante la registrazione di una macro: un commento appena digitato alla fine di una riga, Registrazione macro in corso… a sinistra nella barra di stato e un'etichetta rossa REC a destra](/screenshots/docs/macro-recording.png "Mentre registri, la barra di stato mostra REC; fai clic per fermare.")

### Riproduzione

Una riproduzione è **un solo passo di annullamento**, e lo è anche una riproduzione con un conteggio: un solo Annulla
toglie tutto ciò che ha fatto. Indica un conteggio con **Macro: Riproduci ultima N volte**
o con un argomento prefisso (`C-u 50 C-x e`); il conteggio è limitato a 10.000.

Una riproduzione lunga viene eseguita a blocchi, così la finestra resta reattiva. La barra di stato
mostra l'avanzamento (*Riproduzione della macro… 120 di 500*), e **Esc** la ferma. Quando
alcuni passi non possono essere eseguiti, la barra di stato dice perché: la digitazione viene saltata in un buffer
di sola lettura, e un passo il cui comando non esiste viene saltato e nominato.

## Salvare e riutilizzare

| Azione | Comando |
| --- | --- |
| Dare un nome all'ultima macro e salvarla | `macro.nameAndSave` |
| Eseguire una macro salvata | `macro.runSaved` |
| Eliminare una macro salvata | `macro.deleteSaved` |

![Il riquadro Macro: Assegna nome e salva ultima sopra l'editor con il nome mark-reviewed digitato, i pulsanti Annulla e Salva, e Macro registrata (2 passi) nella barra di stato](/screenshots/docs/macro-save.png "Assegna nome e salva ultima conserva la registrazione con un nome che puoi eseguire in seguito.")

Le macro salvate persistono tra le sessioni (in `macros.json` nella tua
[cartella di configurazione](/docs/configuration)). Ogni macro salvata diventa un comando della palette
a sé, elencato come **Macro: ‹nome›**, quindi puoi **assegnarle una scorciatoia** in
[Impostazioni → Mappature tasti](/docs/keymaps) come per qualsiasi altro comando. Salvare con un nome
già in uso chiede conferma prima di sostituirla, ed eliminare una macro salvata chiede
prima conferma e rimuove la sua scorciatoia.

**Impostazioni → Macro** elenca le tue macro salvate: lì puoi rinominarne una, modificarne
i passi, eliminarla o assegnarle una scorciatoia. I passi si modificano per tipo: un
passo di comando con un selettore di comandi, un passo di testo come testo su più righe, e un passo di tasto
premendo il tasto. Qualsiasi tasto può essere un passo di tasto, compresi Tab, Enter ed Esc:
in quel campo Esc viene registrato e non chiude le Impostazioni. Un passo può
essere segnato come digitato in un riquadro di input anziché nel documento. **Sposta su** e
**Sposta giù** riordinano il passo selezionato, e **Rimuovi passaggio** lo elimina.

Le tue modifiche si applicano quando fai clic su **Salva**, passi a un'altra macro o chiudi
le Impostazioni; **Ripristina** le scarta. Due macro non possono avere lo stesso nome: la pagina lo
dice mentre digiti, e la macro mantiene il nome precedente. **Elimina macro** chiede prima conferma,
con Annulla come risposta predefinita. Nella riga **Scorciatoia**, **Registra** imposta la
scorciatoia della macro e **Rimuovi** la toglie.

Una macro può eseguire un'altra macro salvata come uno dei suoi passi. Una macro che eseguirebbe
se stessa, direttamente o attraverso un'altra, si ferma con un messaggio.

`macros.json` è un file con versione (versione 2). Ogni macro è salvata con un id
a cui fa riferimento la sua scorciatoia, quindi rinominare una macro ne conserva la scorciatoia. Un file
scritto da una versione precedente di Editora viene migrato la prima volta che viene letto, e le
scorciatoie esistenti vengono conservate.

## Note

Gli agganci di registrazione sono inerti quando non stai registrando, quindi non c'è alcun costo
a riposo. Le macro non sono incluse in [Sincronizzazione impostazioni](/docs/settings-sync). Le loro
scorciatoie vengono sincronizzate con le altre tue scorciatoie, ma su un computer che non
ha la macro la scorciatoia non fa nulla.
