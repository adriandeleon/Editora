---
title: Navigazione e ricerca
description: "I selettori di salto, il cercatore di file, il selettore di schede, la ricerca nel file, la ricerca in tutto il progetto e AceJump."
source: 5e3acdff0514
---

Questa pagina descrive i selettori fuzzy e i comandi di ricerca che ti portano ovunque
senza il mouse.

Per muoverti nel *codice* in particolare (simboli, definizioni, l'ambito in cui ti
trovi), vedi [Navigazione nel codice](/docs/code-navigation).

## Palette dei comandi

La **palette dei comandi** (`palette.show`) elenca ogni comando per nome. Digita qualche
lettera (la corrispondenza è fuzzy, vedi [Come funziona la corrispondenza](/docs/navigation#how-matching-works)),
premi Enter, e il comando viene eseguito.

| Mappatura | Combinazione |
| --- | --- |
| Emacs | `M-x` |
| CUA, Sublime, VS Code | `Ctrl`/`Cmd`+`Shift`+`P` (VS Code anche `F1`) |
| IntelliJ | `Ctrl`/`Cmd`+`Shift`+`A` |

Ogni riga mostra la scorciatoia attuale del comando, e la descrizione della riga
evidenziata compare sotto l'elenco. Il **tasto della documentazione** apre la documentazione di quel comando nel
browser: `C-h` nella mappatura Emacs, e `F1` o
`Shift+F1` nelle mappature che usano già `Ctrl+H` o `F1` per altro.
La riga di suggerimento in basso nomina il tasto valido.

Un comando si trova anche con la prima parola del suo id quando il titolo non la
contiene, quindi «markdown tabella» trova i comandi *Tabella: …* di Markdown. Queste
corrispondenze si classificano sotto ogni corrispondenza su un titolo.

Un comando che al momento non può essere eseguito resta in elenco, attenuato, con una spiegazione
di cosa lo renderebbe disponibile, anziché sparire.

Un lettore di schermo legge la riga selezionata mentre i tasti freccia la spostano, con il
titolo e i tasti del comando, e il motivo quando il comando non può essere eseguito. Gli altri
selettori annunciano la riga selezionata allo stesso modo.

La palette raggiunge anche ogni impostazione. La maggior parte delle pagine di Impostazioni ha un comando che
elenca le impostazioni della pagina con i loro valori e cambia quella che scegli, come
**Terminale: Cambia un'impostazione…** o **Debug: Cambia un'impostazione…**; vedi
[La finestra Impostazioni](/docs/configuration#the-settings-window).

![La palette dei comandi su un file Java con fold digitato: View: Fold, Fold All, Toggle Fold e da Fold Level 1 a 5, ciascuno con la sua combinazione, la descrizione della riga evidenziata sotto e una riga di suggerimento che nomina i tasti](/screenshots/docs/command-palette.png "La palette dopo aver digitato fold: ogni comando corrispondente, il suo tasto e cosa fa quello evidenziato.")

## Cerca ovunque

**Cerca ovunque** (`search.everywhere`) è un unico selettore su **comandi,
file del progetto e simboli**, così puoi digitare il *nome* della cosa anziché
decidere prima in quale dei cinque selettori di Editora, ciascuno dietro la propria combinazione,
si trova.

![Cerca ovunque aperto su un file Java con la query theme, che elenca i file del progetto corrispondenti e poi i simboli corrispondenti, ciascuno con il suo percorso](/screenshots/features/search-everywhere.png "Cerca ovunque: file e simboli da un'unica query.")

Con un language server Java in esecuzione, i simboli includono le classi del JDK e delle tue
dipendenze (`List`, `Assertions`), elencate dopo quelle del progetto e
aperte come sorgente di libreria in sola lettura.

Un simbolo iniziale lo limita a una sola origine quando sai già dove cercare:

| Prefisso | Cerca |
| --- | --- |
| (nessuno) | comandi, file e simboli insieme |
| `>` | solo comandi |
| `#` | solo file |
| `@` | solo simboli |

Sono i prefissi di VS Code, scelti perché la memoria muscolare per essi
esiste già.

**Vai al file** (`nav.gotoFile`: Ctrl+P nelle mappature VS Code e Sublime,
Ctrl+Shift+N in quella di IntelliJ, ⌘P e ⌘⇧O su macOS) lo apre con `#` già
digitato, così il nome che digiti dopo trova un file del progetto ovunque si trovi. In una
finestra senza progetto apre invece Trova file (`file.find`). I sorgenti vengono
prima: l'output di build (file `.class` e file in cartelle come `target/`
e `build/`) è elencato dopo ogni file sorgente corrispondente.

Mentre il primo indice di un progetto è ancora in costruzione, il selettore dice
**Indicizzazione del progetto…** anziché **Nessun risultato**, e un Enter premuto
in quel momento apre il primo file non appena l'indice è pronto.

I risultati restano **raggruppati per origine** anziché mescolati in base al punteggio grezzo. Le
origini differiscono in dimensione di ordini di grandezza (decine di migliaia di simboli,
migliaia di file, qualche centinaio di comandi), quindi un'unione piatta riempirebbe
l'elenco dall'origine più grande e spingerebbe fuori le altre due. Ogni
origine ha una quota garantita (8 righe, 24 in tutto), i gruppi competono sul loro
risultato *migliore* anziché sulla quantità, e il limite complessivo taglia la coda di un gruppo
invece di eliminare del tutto un'origine.

**Una query su una sola origine non ha limite.** Quando un prefisso limita il selettore a
una sola origine, o quando la query è vuota (il che elenca i comandi), non c'è
un'origine più piccola che una grande possa soffocare, quindi ottieni l'elenco intero: una ricerca con `>`
elenca tanti comandi quanti la palette dei comandi.

Una **query vuota elenca ogni comando** e non tocca nessun altro insieme di dati, quindi aprirlo
mostra un elenco da sfogliare anziché una casella vuota. Un prefisso da solo è un *ambito* anziché
una query vuota: nomina ciò che cercherà e non percorre nulla.

Una selezione su una sola riga precompila la query, come fanno la barra di ricerca e Trova
nei file.

I **risultati dei file** provengono dallo stesso elenco di file del progetto usato dalla ricerca della
[Mappa del progetto](/docs/project-map#searching-the-map) e dal
[filtro dell'albero del progetto](/docs/workspace#projects), tenuto aggiornato mentre lavori,
e si classificano allo stesso modo: prima il nome come l'hai digitato, poi i sorgenti
del progetto, poi il codice incluso da terzi (vendored), poi i test. Così tutti e tre trovano per primo lo stesso
file. I progetti vengono cercati fino a 200.000 file e 64 livelli di profondità, e un percorso come
`core/v1/types.go` restringe un nome comune.

**Mostra nella mappa** seleziona il file evidenziato, o il file di un simbolo, nella
[Mappa del progetto](/docs/project-map), aprendo la finestra della mappa se serve.
Il suo tasto è `Alt-Enter` dove la mappatura lo lascia libero, altrimenti `Shift-Enter` o
`Alt-M`; la riga di suggerimento lo nomina.

La metà dei simboli si basa sull'
[indice dei simboli del progetto](/docs/code-navigation#go-to-symbol-in-project) di Editora, quindi
funziona senza alcun language server installato.

In un [progetto remoto](/docs/remote) il cui host
[può eseguire comandi](/docs/remote#allowing-a-host-to-run-commands), l'host elenca
i file del progetto con un solo comando, così i file vengono proposti senza percorrere la
cartella attraverso la rete. Per un progetto remoto non ci sono simboli: trovarli
significherebbe leggere ogni file sorgente attraverso la connessione.

### Comandi che non puoi ancora eseguire

Un comando la cui funzione è disattivata viene **elencato, in grigio, con una spiegazione
che nomina l'impostazione che lo renderebbe disponibile**, come fa la
[palette dei comandi](/docs/navigation#command-palette), così scopri che il
comando esiste. Le righe in grigio vengono ordinate dopo tutto ciò che puoi eseguire, e sia il cursore sia il mouse le saltano.

La **descrizione** della riga evidenziata compare sotto l'elenco, e il tasto della documentazione
(**`C-h`** nella mappatura Emacs) apre la documentazione di quel comando nel
browser. Entrambi funzionano come nella palette. La riga di suggerimento in basso li nomina, insieme a `C-n`/`C-p`.

### Aprirlo

| Mappatura | Combinazione |
| --- | --- |
| Emacs | `M-S-x` |
| CUA, Sublime, VS Code, IntelliJ | `Ctrl`/`Cmd`+`Shift`+`E` |

`M-S-x` è stato scelto perché sta accanto a `M-x`.

Può anche **prendere il posto della scorciatoia della palette dei comandi**: attiva *La scorciatoia
della palette apre Cerca ovunque* in **Impostazioni → Interfaccia → Selettori**, o
esegui `view.togglePaletteSearchEverywhere`. È disattivato per impostazione predefinita, perché quale selettore apre una
combinazione è memoria muscolare e una nuova versione non dovrebbe cambiarlo al posto tuo. Passando non si perde nulla: una query vuota
elenca ogni comando esattamente come la palette, e digitando si raggiungono anche i file
e i simboli del progetto. Cerca ovunque mantiene in ogni caso la propria combinazione.

## Come funziona la corrispondenza

Ogni selettore assegna un punteggio a ciò che hai digitato anziché limitarsi a verificare se
corrisponde, e mette in grassetto i caratteri responsabili della corrispondenza.

- **Contiguità, confini e maiuscole.** Un carattere guadagna un bonus se cade su
  un confine di parola (l'inizio, dopo un separatore, una gobba camelCase, un
  passaggio lettera→cifra) o se prosegue una sequenza. Le corrispondenze sparse sono
  penalizzate. Così un prefisso esatto batte un acronimo, che batte una sottosequenza sparsa.
- **Il migliore allineamento, non il primo.** La corrispondenza è calcolata con la
  programmazione dinamica anziché in modo avido da sinistra a destra, quindi `mc` corrisponde alle due
  gobbe di `MainController` anziché alla prima `c` che capita.
- **Più termini, in qualsiasi ordine.** Gli spazi dividono la query in termini che devono
  corrispondere tutti, in qualsiasi ordine, quindi `toggle git` trova *Git: Toggle Blame* (con l'interfaccia in inglese).
- **I percorsi conoscono il nome del file.** Il filtro dell'albero del progetto, i file di Cerca
  ovunque e la ricerca della Mappa del progetto confrontano il nome di un file, e una
  query con una `/` confronta il percorso relativo, quindi `core/v1/types.go` o
  `cmd/kube-scheduler` possono nominare una cartella oltre che un file.

Gli elenchi raggruppati e strutturali (azioni di build, rami, l'albero Struttura)
usano lo stesso algoritmo ma mantengono il proprio ordine, perché un albero che si riordina
sotto un filtro è più difficile da leggere.

## Selettori di salto

Ognuno di questi apre un selettore nella finestra con una legenda dei suoi tasti in basso. Digita per
filtrare; Enter apre.

| Vai a | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| File recenti | `recent.jump` | `C-x C-r` | VS Code: Ctrl+R; IntelliJ: Ctrl+E |
| Simboli / struttura del file | `structure.jump` | `M-g i` | Sublime Text: Ctrl+R; VS Code: Ctrl+Shift+O; IntelliJ: Ctrl+F12 |
| Schede aperte | `buffer.jump` | `C-x b` | — |
| Finestre strumenti | `tool.jump` | `M-g t` | — |
| Segnalibri (tra file) | `bookmarks.jump` | `M-g b` | — |
| Note (tra file) | `notes.jump` | `M-g n` | — |
| Titoli Markdown, in tutto il progetto ([altro](/docs/markdown#completion-and-navigation)) | `project.gotoMarkdownHeading` | (palette) | — |

La colonna **Tasto Emacs** è la mappatura Emacs predefinita; **Altre mappature** indica
le combinazioni assegnate dalle mappature CUA, Sublime Text, VS Code e IntelliJ IDEA (— dove
nessuna lo fa). Su macOS queste usano per lo più ⌘ al posto di Ctrl; il
[riferimento delle scorciatoie](/keybindings) elenca ogni mappatura.

I selettori condividono lo stile e gli indicatori dei file modificati, quindi un buffer non salvato mostra lo
stesso punto che vedi sulla sua scheda. Un selettore senza nulla da elencare lo dice («Nessun
segnalibro in questo progetto»), e mostra «Nessuna corrispondenza» quando ciò che hai digitato
non corrisponde a nulla.

## Il cercatore di file

`C-x C-f` apre un cercatore di percorsi nello stile di `find-file` di Emacs con completamento
per prefisso. Digita e premi Tab per completare, Enter per entrare in una cartella o
aprire (o creare) un file. C'è un cercatore di cartelle corrispondente per scegliere una
cartella.

**`C-d` apre una cartella come progetto**, come
[*Progetto: Apri cartella…*](/docs/workspace) (`project.open`), e chiude il cercatore.
La cartella che apre è:

- la cartella evidenziata, quando l'hai scelta: ne hai digitato il nome, o vi hai spostato
  sopra l'evidenziazione;
- la cartella elencata, quando il campo termina con un separatore di percorso e non
  hai spostato l'evidenziazione (la prima riga è solo la prima voce della cartella,
  non una scelta);
- su una riga di file, la cartella in cui si trova quel file.

La legenda dei tasti lo mostra come «C-d apri come progetto». Viene offerto solo quando
i progetti sono attivi (Impostazioni → Area di lavoro), non nel selettore *Progetto: Apri cartella…*
(il cui Enter sceglie già una cartella), e non nella mappatura IntelliJ per macOS,
dove `C-d` è Avvia debug.

**Salva con nome dalla tastiera** (`file.saveAs`: `C-x C-w` nella mappatura Emacs,
`Ctrl+Shift+S`, o `Cmd+Shift+S` su macOS, nelle altre)
usa la stessa scheda. Parte dal percorso attuale del file con il nome
selezionato, così digitando un nuovo nome lo sostituisci. La cartella in cui stai digitando è
elencata, e Tab completa i nomi di cartelle e file. Enter su una cartella vi entra
e mantiene il nome del file, così un secondo Enter salva lì. Altrimenti Enter salva
esattamente con ciò che hai digitato: la prima riga è solo evidenziata, quindi digitando
`notes` accanto a `notes.txt` si salva `notes`. Sposta l'evidenziazione su una riga con
i tasti freccia per scegliere quel file o quella cartella. Un nome relativo viene salvato accanto
al file corrente, e `~` è la tua cartella home.

## Il selettore di schede

`C-x C-b` (`switcher.show`) apre un selettore in stile IntelliJ sui file
aperti, elencati nell'ordine delle schede con la scheda corrente preselezionata. `C-n` / `C-p` o
i tasti freccia scorrono l'elenco, rilasciare Ctrl o premere Enter cambia scheda,
e `C-g` o Esc annulla. La combinazione è quella della mappatura Emacs; le altre mappature
lasciano il comando senza tasto, quindi eseguilo dalla palette o assegnagli un tasto in
Impostazioni → Mappature tasti.

**Buffer: Successivo** (`buffer.next`) e **Buffer: Precedente** (`buffer.previous`)
passano alla scheda dopo o prima di quella selezionata, ricominciando dall'altro capo alle estremità.
Entrambi sono nel menu **Finestra** e non hanno un tasto finché non gliene assegni uno.

## Cercare nel file corrente

`C-s` / `C-r` aprono la barra Trova/Sostituisci in cima all'editor. Cerca mentre
digiti (in modo incrementale), evidenzia ogni corrispondenza e mostra un conteggio «{n} di {total}».
Un `C-s` / `C-r` ripetuto passa alla corrispondenza successiva o precedente, e così fanno
Enter e Shift+Enter nel campo di ricerca; `C-g` chiude la barra. Gli interruttori per maiuscole/minuscole, espressione regolare e parola intera sono sulla barra, insieme a
**`AB`** (Mantieni maiuscole) e **`Sel`** (Nella selezione); un pulsante di cancellazione (`✕`)
svuota un campo con un clic.

**Mantieni maiuscole** adatta le maiuscole di ogni sostituzione al testo che sostituisce, quindi
sostituendo `foo` con `bar` si riscrive `FOO` come `BAR` e `Foo` come `Bar` invece di
appiattire tutto in minuscolo. `snake_case` e `kebab-case` vengono adattati
segmento per segmento. **Nella selezione** si attiva automaticamente quando apri la barra
con una selezione *su più righe*, limitando a essa sia la ricerca sia Sostituisci tutto e
seguendo la regione mentre modifichi; una selezione su una sola riga precompila invece la
query.

Sostituisci comprende i **gruppi di cattura delle espressioni regolari**: cerca `(\w+)_(\w+)` e sostituisci
con `$2-$1`. In modalità regex `\n` e `\t` nella sostituzione inseriscono un a capo e
una tabulazione, e `\\` e `\$` una barra rovesciata e il simbolo del dollaro. Una sostituzione che nomina un
gruppo che il modello non ha segnala l'errore e lascia il buffer
intatto. In modalità letterale (non regex) `$` e `\` vengono inseriti così come sono.
**Alt+Enter** mette un cursore su ogni corrispondenza in una volta (vedi
[Cursori multipli](/docs/editing#multiple-cursors)).

Apri la barra in modalità sostituzione con `Ctrl+H` nelle mappature CUA, Sublime e VS Code
o `Ctrl+R` in IntelliJ (`Option+Cmd+F` e `Cmd+R` su macOS). La
**mappatura Emacs** non ha una combinazione per questo: lì `M-%` esegue invece
la [sostituzione interattiva](/docs/editing#the-emacs-editing-model), il
ciclo di sostituzione con conferma, e la sostituzione propria della barra di ricerca è comunque sulla
barra e nella palette.

Anche gli interruttori della barra di ricerca sono comandi, quindi un tasto tuo può invertirli:
**Trova: Attiva o disattiva Maiuscole/minuscole**, **Trova: Attiva o disattiva Espressione regolare**, **Trova: Attiva o disattiva
Parola intera**, **Trova: Attiva o disattiva Mantieni maiuscole** e **Trova: Attiva o disattiva Nella selezione**.
**Modifica: Svuota il campo di ricerca** (`edit.clearSearchField`) svuota il campo di ricerca o
di filtro in cui si trova la tastiera, come fa la sua `✕`.

## Cercare in una console

Le console Output, Esecuzione, Strumenti esterni e Debug, l'output dei test in Risultati
dei test e il Log dell’applicazione hanno ciascuno una barra di ricerca. Premi il tasto Trova della tua mappatura
mentre la console ha la tastiera (il Log dell’applicazione ha anche un pulsante **Trova**),
oppure esegui il comando della console dalla palette:

| Console | Comando |
| --- | --- |
| Output (build) | `buildOutput.find` |
| Esecuzione | `run.findInOutput` |
| Strumenti esterni | `externalTool.findInOutput` |
| Debug | `debug.findInConsole` |
| Risultati dei test | `test.findInOutput` |
| Log dell’applicazione | `debugLog.find` |

Nessuno di essi ha un tasto predefinito; assegnagliene uno in Impostazioni → Mappature tasti. Ognuno
mostra il suo pannello e apre la barra. La barra cerca mentre digiti, partendo da
dove si trovava il cursore quando si è aperta, evidenzia ogni corrispondenza e mostra un conteggio.
Enter va alla corrispondenza successiva e Shift+Enter alla precedente, ricominciando
dall'altro capo, e premere di nuovo Trova, o eseguire di nuovo il comando, va anch'esso alla
corrispondenza successiva. Esc chiude la barra e restituisce la tastiera al testo. Anche nel
terminale, premere Trova mentre la sua barra è aperta va alla corrispondenza successiva; vedi
[Cercare nel terminale](/docs/terminal#find-in-the-terminal).

## Occur

**Modifica: Occorrenze…** (`edit.occur`; `M-s o` nella mappatura Emacs) è **Trova ▸ Elenca
righe corrispondenti…** nella barra dei menu. Elenca in un selettore da tastiera ogni riga del buffer corrente che corrisponde a
un'espressione regolare, e sceglierne una ti porta lì. È la
controparte di Trova nei file limitata al buffer, e il filtro del selettore restringe
ulteriormente l'elenco mentre digiti.

## Trova nei file

`C-S-f` apre la finestra strumenti **Trova nei file** e mette il cursore nel suo
campo di ricerca; quando la finestra è già aperta, vi sposta il cursore, e
premerlo di nuovo dall'interno della finestra la chiude. Cerca nel
progetto attivo (saltando le cartelle che iniziano con un punto, i file binari e i file oltre 2 MB) più il
testo in memoria dei buffer aperti, quindi le modifiche non salvate sono incluse. I risultati sono
raggruppati per file; Enter o il doppio clic portano a una corrispondenza. Maiuscole/minuscole, espressione regolare e
parola intera valgono anche qui. Il menu contestuale di una corrispondenza (o il tasto Menu, o
Shift+F10) ha **Apri** e **Copia**, e il tasto Copia della tua mappatura copia la
riga della corrispondenza selezionata, o il percorso dell'intestazione di un file. Come comandi sono
**Trova nei file: Apri corrispondenza** (`searchResults.openSelected`) e
**Trova nei file: Copia riga** (`searchResults.copySelected`).

![La finestra strumenti Trova nei file accanto a un file Java: la query discountFor, gli interruttori per maiuscole/minuscole, espressione regolare e parola intera, i campi di sostituzione, inclusione ed esclusione, poi 4 corrispondenze in 4 file raggruppate sotto Pricing.java, Shelf.java, ShelfTest.java e README.md](/screenshots/docs/find-in-files.png "Trova nei file: corrispondenze raggruppate per file, con un'etichetta ripgrep quando è stato lui a cercare.")

Mentre **Escludi dalla ricerca i file e le cartelle in .gitignore** è attivo (Impostazioni →
Ricerca, attivo per impostazione predefinita), Trova nei file salta ciò che il `.gitignore` del progetto
esclude. Salta anche ogni cartella `node_modules`, anche in un progetto ancora senza
`.gitignore`, perché un `node_modules` contiene spesso decine di migliaia di
file. L'indice dei simboli, Vai al file, Cerca ovunque, la finestra strumenti TODO e il
filtro dell'albero del progetto lo saltano allo stesso modo. Per cercarci dentro, aggiungi
`!node_modules/` al `.gitignore`, oppure nominalo in un glob di inclusione come
`node_modules/react/**`. Con l'impostazione disattivata, l'indice dei simboli e Vai al file
prendono prima i file del progetto e `node_modules` dopo, così il loro limite di file
non si esaurisce prima di arrivare al tuo codice.

Trova nei file si ferma a 5.000 corrispondenze, e lo dice quando si ferma lì. La
ricerca integrata e ripgrep saltano entrambe i file oltre 2 MB, come un
`dist/bundle.min.js` compilato, senza contarli, quindi i risultati dicono *(troncato)*
solo quando la ricerca si è fermata prima: al limite di corrispondenze o di file, o a una cartella
che non ha potuto leggere.

**Sostituisci nei file** riscrive le corrispondenze in tutto il progetto dopo una conferma:
i buffer aperti vengono modificati in memoria (annullabile) e i file chiusi vengono riscritti su
disco, mantenendo i loro fine riga. La ricerca viene poi rieseguita per aggiornare la
finestra strumenti.

C'è anche un **popup Trova nei file** leggero (`search.inFilesPopup`) se
preferisci una ricerca rapida, guidata dalla tastiera, senza aprire la finestra strumenti.

Quando ripgrep è installato, Trova nei file lo usa per cercare più in fretta (**Usa ripgrep
se disponibile** in Impostazioni → Ricerca, attivo per impostazione predefinita). In una
[cartella remota](/docs/remote), è il ripgrep dell'host a fare la ricerca con un solo
comando quando l'host [può eseguire comandi](/docs/remote#allowing-a-host-to-run-commands)
e ha `rg`; altrimenti ogni file viene letto attraverso la connessione. Lì non conta se questa
macchina ha ripgrep.

## Piegatura

Il margine porta una freccia di piegatura accanto a ogni regione ripiegabile. Oltre a farci
clic:

| Azione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Comprimi al cursore | `view.fold` | `C-c C-f` | Sublime Text: Ctrl+Shift+[ |
| Espandi al cursore | `view.unfold` | `C-c C-u` | Sublime Text: Ctrl+Shift+] |
| Attiva/disattiva la compressione al cursore | `view.toggleFold` | `C-c C-t` | — |
| Comprimi tutto | `view.foldAll` | `C-c f` | IntelliJ: Ctrl+Shift+- |
| Espandi tutto | `view.unfoldAll` | `C-c u` | Sublime Text: Ctrl+K Ctrl+0; IntelliJ: Ctrl+Shift+= |
| Comprimi per livello di annidamento (da 1 a 7) | `view.foldLevel1` … `7` | (palette) | — |
| Comprimi / espandi ricorsivamente | `view.foldRecursively` / `view.unfoldRecursively` | (palette) | — |
| Vai alla piega superiore / successiva / precedente | `view.gotoParentFold` … | (palette) | — |
| Comprimi la selezione | `view.createFoldFromSelection` | (palette) | — |
| Rimuovi le tue piegature manuali | `view.removeManualFolds` | (palette) | — |
| Comprimi tutti i commenti a blocco | `view.foldAllBlockComments` | (palette) | — |
| Comprimi / espandi tutti i marcatori `#region` | `view.foldAllMarkerRegions` | (palette) | — |
| Comprimi / espandi tutto tranne il cursore | `view.foldAllExcept` / `view.unfoldAllExcept` | (palette) | — |

![Shelf.java dopo Comprimi tutto: ogni metodo e i commenti javadoc compressi su una riga ciascuno, con una freccia di piegatura nel margine accanto a ogni regione](/screenshots/docs/fold-all.png "Comprimi tutto chiude ogni regione; le frecce nel margine le riaprono una alla volta.")

**Comprimi livello *n*** chiude tutto a quella profondità di annidamento, come
`Ctrl+K Ctrl+1..7` di VS Code. **Comprimi ricorsivamente** chiude la regione al cursore *e*
tutto ciò che vi è annidato, ed espandere ricorsivamente rivela l'intero sottoalbero.
I tre comandi **Vai alla piega …** spostano il cursore sull'intestazione di una piega, rivelandola
prima se è nascosta. Nessuno di questi ha un tasto predefinito; assegnali da
Impostazioni → Mappature tasti.

### Piegature tue

**Comprimi la selezione** crea un intervallo di piegatura dalle righe che hai scelto, senza
alcuna base sintattica. A differenza di una regione rilevata, che viene ricalcolata dal testo mentre
digiti, un intervallo manuale viene seguito attraverso le tue modifiche, e **persiste tra un
riavvio e l'altro** con il resto della sessione. **Rimuovi gli intervalli di piegatura manuali** li cancella
per il file, dopo aver chiesto conferma; il testo in sé non cambia.

**Comprimi tutti i commenti a blocco** e **Comprimi tutti i marcatori `#region`** comprimono esattamente
quelli. Le famiglie di marcatori riconosciute sono `//#region`, `//region`, `#region`,
`# region`, `#pragma region`, `<!-- #region -->` e `--region`; Markdown e
Markwhen sono esclusi, dato che lì `# region` è un titolo valido.
**Comprimi tutto tranne il cursore** chiude tutto tranne il blocco in cui ti trovi. Comprimi
tutto, Espandi tutto e gli altri lasciano il cursore dov'era, o lo mettono sulla
piega che ora lo nasconde.

Tutti questi si **uniscono** alle piegature che Editora rileva, e a quelle segnalate da un language
server, anziché sostituirle.

Dove è in esecuzione un [language server](/docs/lsp-editing#folding-and-selection), le
regioni di piegatura vengono dal server anziché dall'analisi di parentesi e indentazione, quindi
i blocchi di import e i javadoc si comprimono come regioni singole. Le regioni compresse vengono salvate per
file e ripristinate con la sessione.

## Indietro e avanti

Salta qua e là e ripercorri la cronologia di navigazione con **Vai: Indietro**
(`nav.back`) e **Vai: Avanti** (`nav.forward`), come indietro/avanti di un browser
per il cursore.

| Mappatura | Indietro | Avanti |
| --- | --- | --- |
| Emacs | `M-,` | `C-M-,` |
| CUA | `Ctrl+Alt+Left` (`Cmd+[` su macOS) | `Ctrl+Alt+Right` (`Cmd+]` su macOS) |
| Sublime | `Alt+-` (`Ctrl+-` su macOS) | `Alt+Shift+-` (`Ctrl+Shift+-` su macOS) |
| VS Code | `Ctrl+Alt+-` (`Ctrl+-` su macOS) | `Ctrl+Shift+-` |
| IntelliJ | `Ctrl+Alt+Left` (`Option+Cmd+Left` o `Cmd+[` su macOS) | `Ctrl+Alt+Right` (`Option+Cmd+Right` o `Cmd+]` su macOS) |

### Posizioni recenti

**Vai: Posizioni recenti…** (`nav.recentLocations`) elenca il percorso della sessione
dal più recente, e ogni riga mostra **la riga in cui ti trovavi**. Una posizione come
`Foo.java:214` non dice nulla sul perché eri lì, mentre il testo della riga
di solito sì.

Legge lo stesso percorso che ripercorre Indietro anziché tenere un secondo registro, quindi il
selettore e Indietro non possono mai essere in disaccordo su dove sei stato.

Il selettore offre anche un'**anteprima**: la riga evidenziata viene mostrata nell'editor mentre la
selezione si sposta, e chiudendo il selettore tutto torna com'era.
Senza questo ripristino, scorrere un elenco con le frecce e premere Esc ti lascerebbe
dovunque si sia fermato il cursore. L'anteprima naviga senza prendere il focus e senza registrare
la cronologia, così sfogliare un selettore non può diventare a sua volta qualcosa da ripercorrere
all'indietro, e una posizione il cui file non è aperto finisce nella
[scheda di anteprima](/docs/code-navigation#preview-tabs), quindi un elenco di venti posizioni
costa una scheda anziché venti.

## AceJump

`M-g j` etichetta ogni occorrenza visibile del carattere successivo che digiti. Digita
un'etichetta per portarci il cursore. **Esc** o `C-g` annulla. È il modo più rapido per
spostare il cursore su qualcosa che puoi vedere. La **modalità riga** (`nav.aceJumpLine`,
`M-g S-l`) etichetta ogni riga visibile così puoi saltare direttamente a una.

## Tra l'editor e le finestre strumenti

**Finestra: Altra** (`window.other`) sposta la tastiera dall'editor alla
finestra strumenti aperta successiva, e così via fino a tornare all'editor. **Finestra: Altra,
in ordine inverso** (`window.otherReverse`) va nell'altro senso. Ogni mappatura assegna entrambi,
ed entrambi sono nel menu **Finestra**:

| Mappatura | Altra | Altra, in ordine inverso |
| --- | --- | --- |
| Emacs | `C-x o` | `C-x S-o` |
| CUA, Sublime, VS Code, IntelliJ | `Alt+Page Down` (`Option+Page Down` su macOS) | `Alt+Page Up` (`Option+Page Up` su macOS) |

## Chiudere le finestre strumenti

`M-g` chiude una finestra strumenti con il focus (qualsiasi) e restituisce il focus
all'editor. *Vista: Chiudi finestra strumenti attiva* (`view.closeFocusedToolWindow`,
`C-x 0`) fa lo stesso come comando normale.
