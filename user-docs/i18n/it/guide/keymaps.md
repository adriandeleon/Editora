---
title: Mappe dei tasti e scorciatoie
description: "Passa da una all'altra delle cinque mappature dei tasti incluse e riassegna qualsiasi comando."
source: 9460edf453f0
---

Editora è pensato per la tastiera, e ogni azione è un comando, quindi il livello della tastiera
è completamente tuo da modificare.

## Le cinque mappature dei tasti

Editora include cinque mappature dei tasti complete, selezionabili in **Impostazioni → Mappature tasti** o con
`keymap.select`:

- **Emacs** (predefinita)
- **CUA**
- **Sublime Text**
- **VS Code**
- **IntelliJ IDEA**

Nessuna di esse è modale: sono diverse associazioni tra combinazioni e comandi
sugli stessi id di comando, quindi cambiare mappatura cambia i tasti di scelta rapida senza
lasciare indietro alcuna funzione. Per la modifica modale di Vim, attiva la
[Modalità Vim](/docs/vim) sopra una qualsiasi di esse. Il cambio è **immediato, senza riavvio**, e ogni suggerimento
di combinazione si aggiorna con esso: la barra dei menu, i menu contestuali e gli elenchi a discesa, i tooltip della barra
degli strumenti e dei pulsanti, la palette dei comandi, i tooltip delle finestre strumenti e le scorciatoie
della Pagina di benvenuto. I suggerimenti sono scritti nella notazione della
mappatura e della piattaforma attive: `Ctrl+Shift+P`, `⇧⌘P`, o la notazione Emacs nella
mappatura Emacs.

Annulla e commenta/decommenta hanno anche combinazioni che si possono digitare sulle tastiere in cui
`/` richiede Shift: `C-x u`, `C-_` e Ctrl+Shift+7 annullano nella mappatura Emacs,
e Ctrl+Shift+7 o la barra del tastierino numerico attivano/disattivano un commento nelle altre mappature.

Su macOS le mappature diverse da Emacs usano per lo più ⌘ dove il
[riferimento delle scorciatoie](/keybindings) mostra Ctrl. Alcune combinazioni differiscono oltre al
modificatore, dove macOS riserva quella ovvia: Sostituisci è ⌥⌘F anziché
Ctrl+H nelle mappature CUA, Sublime Text e VS Code, per esempio. La palette
dei comandi mostra sempre la combinazione valida sul tuo computer. Emacs usa Control
su ogni piattaforma.

La notazione Emacs legge `C-` come Ctrl, `M-` come Alt (Option su macOS) e `S-` come
Shift, e uno spazio separa i passi di una sequenza: `C-x C-s` è Ctrl+X, poi
Ctrl+S.

## Tasti che possono seguire un prefisso

Premi il primo tasto di una sequenza, come `C-x` nella mappatura Emacs o
`Ctrl+K` in quella di VS Code, e aspetta un attimo: una scheda in fondo alla
finestra elenca ogni tasto che può venire dopo, con il comando che esegue. Un tasto che
porta più avanti, come `C-x v`, mostra quanti comandi ci sono dietro, e
premendolo vengono elencati a loro volta quei tasti. L'elenco segue la mappatura in vigore e
le tue assegnazioni, si dispone su più colonne quando è lungo e scompare non appena
la sequenza viene eseguita o annullata.

La scheda non prende mai la tastiera: il tasto successivo fa ciò che avrebbe fatto
senza di essa. Una sequenza digitata velocemente, come `C-x C-s`, finisce prima che
la scheda compaia, quindi la scheda non si vede.

![Shelf.java dopo C-x nella mappatura Emacs: una scheda in fondo alla finestra elenca, su quattro colonne, ogni tasto che può seguire con il suo comando, come C-s Save, C-f Find File…, o Other (Editor / Tool Window) e v +11 commands per un tasto che porta più avanti](/screenshots/docs/keymap-prefix-card.png "La scheda dopo C-x: ogni tasto successivo e il comando che esegue.")

## Menu e pulsanti dalla tastiera

**Vista: Attiva la barra dei menu** (`view.focusMenuBar`) apre il primo menu, e da lì
i tasti freccia percorrono la barra dei menu. È su F10 nelle mappature Emacs e IntelliJ
IDEA e su Ctrl+Shift+F10 nelle mappature CUA, VS Code e Sublime Text,
dove F10 fa avanzare il debugger. Su macOS la barra dei menu è quella del sistema, quindi il
comando dice di usare invece la scorciatoia del sistema.

Il **tasto Menu** o **Shift+F10** (anche su macOS) apre il menu contestuale della riga selezionata
in ogni elenco, albero e tabella, in corrispondenza di quella riga. Una riga di un
menu contestuale o di un elenco a discesa mostra il tasto del comando che esegue, come fa la
barra dei menu, e una riga che elimina, scarta, ripristina o reimposta qualcosa è
disegnata in rosso.

Ogni riga di un menu contestuale e ogni pulsante di un pannello è anche un comando,
quindi la palette lo raggiunge e puoi assegnargli un tasto come descritto in
[Riassegnare i comandi](#rebinding-commands). Un comando del genere agisce su ciò in cui si trova la
tastiera: la riga selezionata, la scheda di codice o la scheda attiva. Se lì non c'è nulla, o su una riga il cui menu
non lo offrirebbe, la barra di stato lo dice e non succede nulla. Il tooltip di un pulsante mostra il tasto del suo comando. Per gli elenchi
delle pagine delle Impostazioni e delle altre finestre, i comandi **Elenco** fanno ciò che fa il menu di una
riga: *Elenco: Apri*, *Elenco: Copia*, *Elenco: Rinomina…*, *Elenco: Attiva o
disattiva*, *Elenco: Rimuovi*, *Elenco: Sposta su* ed *Elenco: Sposta giù*.

Tab si sposta nel contenuto di una finestra e salta la barra degli strumenti, le strisce
delle finestre strumenti, i pulsanti nell'intestazione di una finestra strumenti e i pulsanti dei pannelli che
anche un comando esegue; raggiungili con i loro comandi, con la palette o con i menu.

## Tasti nei campi di testo

I tasti di modifica della tua mappatura funzionano anche nei campi di testo di Editora: la ricerca file
e ogni selettore e prompt, le barre di ricerca dell'editor, le console, il
terminale e le schede della Mappa del progetto, e i campi delle finestre di dialogo. Nella mappatura
Emacs sono `C-a` e `C-e`, `C-k` e `C-y`, e `M-DEL`, che elimina la
parola prima del cursore (una cartella alla volta in un percorso); nelle altre mappature,
Ctrl+V, Ctrl+X, Ctrl+C e Ctrl+Z (⌘ su macOS). Un campo mantiene comunque il proprio
Enter, Tab ed Esc.

## Tasti del debugger

Ogni mappatura assegna i comandi del debugger. Quelli della mappatura Emacs sono elencati in
[Debug](/docs/debugging); oltre a quelli, `C-c C-d` seguito da
`r` riavvia, `v` mostra il valore al cursore, `x` valuta, `w` aggiunge
un'espressione di controllo, `l` elenca i breakpoint, `m` li silenzia, `t` attiva o disattiva il
breakpoint della riga del cursore, `1` attiva/disattiva un breakpoint temporaneo, `s` entra in modo
mirato, `f` riavvia il frame e `h` applica le modifiche al codice. Con Shift,
`C-c C-d S-u` esegue fino al cursore oltrepassando ogni breakpoint, `C-c C-d S-a`
si collega di nuovo all'ultimo indirizzo, e in Java `C-c C-d S-m` attiva/disattiva un breakpoint
di metodo, `C-c C-d S-w` un watchpoint di campo e `C-c C-d S-l` un
[breakpoint nella lambda](/docs/debugging-breakpoints#lambda-breakpoints). Le altre mappature non hanno
tasti per i breakpoint di metodo e i watchpoint di campo.

Le mappature CUA e Sublime Text usano i tasti funzione di VS Code:

| Tasto | Azione |
| --- | --- |
| F5 | Avvia o continua |
| Shift+F5 | Interrompi |
| Ctrl+Shift+F5 | Riavvia |
| F6 | Pausa (solo CUA: in Sublime Text, F6 è il controllo ortografico) |
| F9 | Attiva/disattiva breakpoint |
| Shift+F9 | Attiva/disattiva breakpoint nella lambda (Java) |
| F10 | Scavalca |
| F11 | Entra mentre il programma è in pausa, altrimenti Schermo intero |
| Shift+F11 | Esci |
| Ctrl+Shift+Y | Apre la finestra Debug (⌘⇧Y su macOS) |

Poiché F11 entra solo mentre un programma è in pausa, Schermo intero ha anche
Ctrl+Alt+F in queste due mappature (Ctrl+⌘F su macOS). La mappatura VS Code ha gli
stessi tasti del debugger, con F11 sempre Entra e Ctrl+Shift+D (⌘⇧D) per la
finestra Debug. Non ha un tasto per Schermo intero; usa **Finestra ▸ Attiva/disattiva schermo intero** o la
palette.

La mappatura IntelliJ IDEA aggiunge Ctrl+F5 Riavvia, Alt+F8 Valuta, Ctrl+Alt+F8
Mostra valore al cursore, Ctrl+Shift+F8 Breakpoint, Ctrl+Alt+Shift+F8 Attiva/disattiva
breakpoint temporaneo (⌥⇧⌘F8 su macOS), Ctrl+Alt+F9 Forza esecuzione fino al cursore (⌥⌘F9
su macOS), Shift+F7 Entra in modo mirato e Ctrl+F9 Applica le modifiche al codice ai suoi consueti
tasti del debugger.

Alcuni tasti del debugger sono gli stessi in ogni mappatura. Mentre il programma è in pausa,
Ctrl+Space completa un'espressione nel campo di valutazione, nella finestra Valuta,
nel prompt di un'espressione di controllo e nella condizione e nel messaggio di log di un breakpoint, e digitare `.`
apre lo stesso elenco. Nei campi di valutazione, Shift+Enter inizia un frammento di
più righe, che Ctrl+Enter valuta; anche lì funzionano i tasti di modifica della tua mappatura.
Alt+clic su un'espressione nell'editor la valuta
([Valutazione rapida](/docs/debugging-values#quick-evaluate)).
Nel popup dei valori di Mostra valore al cursore, i tasti freccia si spostano ed espandono,
Enter espande una riga o carica la pagina successiva, Shift+Enter aggiunge la riga alle
Espressioni di controllo, Ctrl+C (⌘C su macOS) ne copia il valore ed Esc chiude il popup. Vedi
[Ispezionare i valori](/docs/debugging-values#inspecting-values).

## Combinazioni per Java

La mappatura **IntelliJ IDEA** usa le combinazioni di IntelliJ per gli strumenti Java:

| Combinazione | Comando |
| --- | --- |
| Alt+Enter | Correzioni rapide |
| Shift+F6 | Rinomina |
| F2 / Shift+F2 | Problema successivo / precedente |
| Ctrl+F1 | Mostra il problema al cursore |
| Alt+Insert | Genera (Nuovo nell'albero Progetto) |
| Ctrl+O / Ctrl+I | Ridefinisci / Implementa metodi |
| Ctrl+Alt+L / Ctrl+Alt+O | Formatta / organizza import |
| Ctrl+N, Ctrl+Alt+Shift+N | Vai al simbolo nell'area di lavoro |
| Ctrl+Alt+B / Ctrl+Shift+B | Vai all'implementazione / alla definizione del tipo |
| Ctrl+H / Ctrl+Alt+H | Gerarchia dei tipi / delle chiamate |
| Ctrl+P | Informazioni sui parametri |
| Ctrl+Shift+I | Anteprima definizione |
| Ctrl+Shift+T | File correlato (test ⇄ classe) |
| Ctrl+Alt+V / C / F / M / P / N | Estrai variabile / costante / campo / metodo, introduci parametro, incorpora |
| F6 / Ctrl+F6 | Sposta / cambia firma |
| Ctrl+Alt+Shift+T | Refactoring di questo |
| Ctrl+Alt+T | Racchiudi in |
| Ctrl+J | Inserisci snippet |
| Ctrl+Shift+Enter | Completa istruzione |
| Ctrl+Shift+Space | Completamento per tipo |
| Ctrl+Alt+Left / Right | Indietro / avanti |
| Ctrl+Shift+F10 | Esegui il contesto al cursore: il test al cursore (la classe sopra la sua dichiarazione), altrimenti il `main` della classe, altrimenti il file |
| Ctrl+U | Vai al metodo padre |
| Ctrl+Alt+Shift+C | Copia il nome completo (Copy Reference di IntelliJ) |
| Ctrl+Alt+F7 | Trova utilizzi |
| Ctrl+Shift+= / Ctrl+Shift+- (anche sul tastierino numerico) | Espandi tutto / comprimi tutto |

Quindi in quella mappatura F2 non è Rinomina (lo è Shift+F6), e Alt+Insert è Nuovo solo
nell'albero Progetto; altrove Nuovo file è Ctrl+Alt+Insert. Su macOS la mappatura segue
quella di IntelliJ: ⌘N è Genera nell'editor e Nuovo nell'albero Progetto, Nuovo file
è ⌃⌘N, ⌃I è Ridefinisci/Implementa metodi, ⌘J è Inserisci snippet, ⌃⇧R esegue il
contesto al cursore, ⌘U va al metodo padre, ⌘⇧= / ⌘⇧- espandono e comprimono tutto, e ⌘[ / ⌘] vanno indietro
e avanti. Lo zoom del testo mantiene Ctrl+= / Ctrl+- (⌘= / ⌘-). La palette dei comandi
trova i comandi anche con i nomi che usano IntelliJ e VS Code: **Optimize Imports**,
**Show Context Actions**, **Reformat Code**, **Find Usages**, **Go to Test**,
**Copy Reference**, **Show Call Hierarchy**, **Find Action**, **Super Method** e altri; digitato
per intero, un nome del genere compare per primo. In questa mappatura i menu mostrano Alt+Enter per Azioni codice. La
mappatura **VS Code** assegna Ctrl+F12 Vai all'implementazione, Alt+F12 Anteprima definizione,
Ctrl+T Vai al simbolo nell'area di lavoro, Shift+Alt+F Formatta documento, Shift+Alt+O
Organizza import e Ctrl+Shift+Space Aiuto firma (⌘F12, ⌥F12, ⌘T, ⇧⌥F, ⇧⌥O
e ⇧⌘Space su macOS). La mappatura **CUA** ha gli stessi tasti per i language server
di VS Code: F2 Rinomina, F12 Vai alla definizione, Shift+F12 Trova riferimenti, Ctrl+.
Azioni codice (⌘. su macOS) e Shift+Alt+F Formatta documento. Ctrl+Space apre
l'elenco di completamento in ogni mappatura tranne Emacs, dove imposta il segno e
`C-M-i` o `M-/` completa. **Sublime Text**
aggiunge Ctrl+Shift+R Vai al simbolo nell'area di lavoro (⌘⇧R) e Shift+Alt+F Formatta
documento. La mappatura predefinita **Emacs** raccoglie i comandi dei language server
sotto il prefisso `C-c l` (`C-c l a` azioni codice, `C-c l g` genera,
`C-c l t` refactoring di questo, `C-c l r` rinomina, `C-c l f` formatta, `C-c l o` organizza
import, `C-c l e` problema al cursore, `C-c l u` annulla l'ultimo refactoring, e
altri), `M-g s` per Vai al simbolo nell'area di lavoro, con `M-g M-n` / `M-g M-p` per il problema successivo e precedente e `M-,` /
`C-M-,` per indietro e avanti. Ogni mappatura assegna Indietro e Avanti. La pagina
[Scorciatoie](/keybindings) li elenca tutti.

## Riassegnare i comandi

La pagina **Impostazioni → Mappature tasti** elenca ogni comando con la sua combinazione attuale.
**Aiuto → Scorciatoie da tastiera** (`help.keyboardShortcuts`, *Scorciatoie da tastiera*
nella palette) la apre da qualsiasi punto. Fai clic su una riga, oppure raggiungila con i
tasti freccia e premi Enter, per mostrarne i pulsanti:

- **Registra** cattura una nuova combinazione. Le sequenze di più tasti come `C-x C-s` funzionano.
  Il campo mostra la combinazione nella notazione della mappatura attiva (`Ctrl+Shift+K`,
  `⇧⌘K`, o `C-S-k` nella mappatura Emacs), e così pure la domanda su una
  combinazione in conflitto e il messaggio nella barra di stato. Enter la salva ed Esc annulla.
- **Ripristina** ripristina la combinazione predefinita di quel comando. Se un altro comando ha preso
  quella combinazione, Editora chiede prima, perché l'altro comando la perde.
- **Rimuovi** toglie l'assegnazione al comando. Canc o Backspace su una riga fanno lo stesso.
  Un'assegnazione che hai rimosso o ripristinato torna con
  [Modifica: Annulla l'ultima rimozione](/docs/undo-history#undo-last-removal).
- **Ripristina tutte le scorciatoie** cancella ogni personalizzazione della mappatura in uso. Le personalizzazioni
  fatte con un'altra mappatura restano a quella mappatura.

Una combinazione non può iniziare con un tasto che digita un carattere, come una lettera, una
cifra, un segno di punteggiatura o lo Spazio senza un modificatore diverso da Shift. Se fosse assegnato, quel tasto
eseguirebbe il comando ovunque scrivi, quindi Editora lo rifiuta e ti chiede di
aggiungere Ctrl, Alt o un altro modificatore. Quando una nuova combinazione entra in conflitto con
assegnazioni esistenti, Editora le elenca e chiede conferma prima di assegnarla.

![Le Impostazioni sulla pagina Mappature tasti: il menu della mappatura impostato su Emacs, e sotto un elenco filtrabile di ogni comando con la sua combinazione o Non assegnata](/screenshots/docs/settings-keymaps.png "Impostazioni → Mappature tasti: scegli una mappatura, poi riassegna qualsiasi comando nell'elenco sotto.")

Il campo **Filtra comandi…** trova ogni parola che digiti, in qualsiasi ordine, quindi
`save file` trova **File: Salva**. Puoi anche digitare una combinazione in qualsiasi notazione:
`Ctrl+S`, `C-s`, `⇧⌘S` o una sequenza come `Ctrl+K Ctrl+W` elenca i comandi su
quella combinazione, scritta nel modo in cui la scrive la mappatura attiva.

Le modifiche si applicano subito in tutte le finestre. Le tue personalizzazioni sono salvate in
`settings.json` (il nome `keymap` più le voci per comando) e si sovrappongono alla
mappatura attiva, quindi salvi solo ciò che cambi. Le personalizzazioni sono tenute **per
mappatura**: cambiare mappatura non toglie l'assegnazione a tasti non correlati, e tornare indietro
ripristina le riassegnazioni che avevi fatto lì. Le scorciatoie dei comandi che nessuna mappatura assegna
per impostazione predefinita (macro salvate, strumenti esterni e configurazioni di esecuzione) ti seguono invece
nella nuova mappatura. Quando la nuova mappatura usa già quella combinazione, o la
combinazione entrerebbe in conflitto con una delle sue, la scorciatoia resta alla mappatura in cui
è stata creata e torna quando ci ritorni.

Le tue personalizzazioni sono **un unico insieme per tutti i sistemi operativi**. In una mappatura con una
forma per macOS (CUA, VS Code, IntelliJ IDEA e Sublime Text), una combinazione che registri
con Ctrl viene usata con ⌘ su un Mac, e una combinazione registrata con ⌘ su un Mac viene usata
con Ctrl su Windows e Linux. Le combinazioni della mappatura Emacs sono le stesse
ovunque. Una combinazione che solo un Mac può digitare (il tasto Control in una mappatura che mette
⌘ dove le altre hanno Ctrl, o ⌘ nella mappatura Emacs) resta propria del Mac,
e Windows e Linux mantengono la combinazione che avevano per quel comando.
La [Sincronizzazione impostazioni](/docs/settings-sync#shortcuts) può portare le tue personalizzazioni, per
ogni mappatura, sugli altri tuoi computer; la mappatura che usa ciascuno resta
la sua.

## Le pagine di riferimento

- La pagina [Comandi](/commands) elenca ogni comando raggruppato per area, con la sua
  descrizione e la combinazione predefinita per ogni mappatura.
- La pagina [Scorciatoie](/keybindings) mostra le assegnazioni di ogni mappatura raggruppate per
  area, con una scheda per mappatura.

## Modalità Vim

La [Modalità Vim](/docs/vim) (alfa) non è una sesta mappatura ma un livello sopra quella che
scegli: Vim prende i tasti che gli servono, e le combinazioni della mappatura fanno tutto il resto.
**Impostazioni → Mappature tasti → Vim** la attiva e indica quali tasti Control vanno a Vim
e quali alla mappatura.
