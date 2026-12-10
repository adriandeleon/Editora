---
title: Modalità Vim
description: "La modifica modale di Vim sopra qualsiasi mappatura dei tasti, con i suoi movimenti, operatori, registri, macro e riga di comando."
source: 5ad622c9f7f1
---

La modalità Vim dà a Editora la modifica modale di Vim: le modalità normale, inserimento e visuale,
gli operatori con movimenti e oggetti di testo, i conteggi, i registri, `.`, le macro e la
riga di comando `:`. Funziona sopra la mappatura dei tasti che usi, quindi tutto ciò che Vim non
prende, come la palette dei comandi, Trova nei file e le finestre strumenti, mantiene le
combinazioni della mappatura.

**La modalità Vim è in alfa.** È nuova: è verificata rispetto a Neovim, ma ha
spigoli e lacune (elencati alla fine di questa pagina). Segnala ciò che
non funziona o si comporta diversamente da Vim.

## Attivarla

- Nella scheda di primo avvio della Pagina di benvenuto, scegli **Vim**. Questo attiva la modalità Vim
  sopra la mappatura VS Code.
- Oppure attiva **Impostazioni → Mappature tasti → Vim → Modalità Vim**, sopra la mappatura
  selezionata più in alto.
- Oppure esegui **Mappatura tasti: Attiva/disattiva la modalità Vim (Alfa)** (`vim.toggleVimMode`) dalla palette.

Mentre è attiva, l'estremità sinistra della barra di stato mostra la modalità (`NORMAL`,
`INSERT`, `VISUAL`, …), il comando che stai digitando a metà e
`recording @a` mentre `q` registra. In modalità normale il cursore è un blocco sopra il
carattere su cui si trova. Fai clic sulla modalità per aprire le impostazioni di Vim.

La modalità Vim funziona nel testo dell'editor attivo, in entrambe le metà di una divisione,
nei campi di testo di Editora (vedi [Campi di testo](#text-fields)) e negli elenchi e negli alberi delle
finestre strumenti (vedi [Finestre strumenti](#tool-windows)). Il terminale e le
schede della Mappa del progetto mantengono i propri tasti. In un documento di sola
lettura ci si può spostare ma non lo si può modificare.

## Cosa fa

Il motore è verificato rispetto a Neovim: ogni caso della sua suite di test è stato eseguito
con Neovim 0.10, ed Editora deve arrivare allo stesso testo, cursore e modalità.

- **Modalità:** normale, inserimento, sostituzione (`R`), visuale per carattere (`v`), per riga
  (`V`) e a blocchi (`Ctrl+V`), e la riga di comando. `Ctrl+O` in modalità inserimento
  esegue un comando della modalità normale.
- **Conteggi e registri:** `3dw`, `d3w`, `2"ayy`, il registro senza nome, `a`–`z`
  (`A`–`Z` aggiungono), `0`–`9`, `-`, `_` (scarta) e `+` / `*` per gli appunti
  di sistema. `:set clipboard=unnamedplus` rende gli appunti il registro predefinito.
- **Operatori:** `d`, `c`, `y`, `>`, `<`, `g~`, `gu`, `gU`, `gc` (commento,
  tramite Attiva/disattiva commento di Editora), `gq` (riempimento, tramite Riempi regione), `=`
  (reindentazione, tramite Reindenta righe) e le forme raddoppiate (`dd`, `yy`, `cc`,
  `>>`, `gcc`, `gUU`, `==`).
- **Movimenti:** `h j k l`, `w b e ge` e le loro forme WORD, `0 ^ $ g_ |`,
  `f F t T ; ,`, `gg G`, `{ }`, `( )`, `%` (e `50%`), `H M L`, `+ - _`,
  i segni con `` ` `` e `'`, e le ricerche con `/`, `?`, `n`, `N`, `*`, `#`.
- **Oggetti di testo:** `iw aw iW aW`, le frasi `is as`, i paragrafi `ip ap`,
  le parentesi `i( a( i[ a[ i{ a{ i< a<` (e `ib`, `iB`), le virgolette
  `` i" a" i' a' i` a` `` e i tag `it at`.
- **Modifiche:** `x X s S C D Y`, `p P gp gP`, `J gJ`, `r`, `~`, `o O`,
  `i a I A gi gI`, `Ctrl+A` / `Ctrl+X` sui numeri, `u` e `Ctrl+R`, e `.`.
- **Modalità visuale:** ogni operatore, `o` per cambiare estremità, `gv` per riselezionare,
  `p` per sostituire la selezione, `r`, `J`, `u` / `U` / `~`, `Ctrl+A` e
  `g Ctrl+A` e, su un blocco, `I`, `A` (con `$`) e `c` che scrivono su ogni riga.
- **Macro:** `qa` … `q`, `@a`, `@@`, un conteggio, `@:` per l'ultima riga di comando.
- **Scorrimento e piegature:** `Ctrl+D Ctrl+U Ctrl+F Ctrl+B Ctrl+E Ctrl+Y`,
  `zz zt zb` e `zo zc za zR zM` sulle piegature di Editora.
- **Verso Editora:** `gd` va alla definizione, `gr` elenca i riferimenti, `K`
  mostra le informazioni al passaggio del mouse, `gR` rinomina, `[d` e `]d` si spostano tra i problemi, `gf` apre
  il file nominato sotto il cursore, `gt` / `gT` cambiano scheda, e `Ctrl+O` /
  `Ctrl+I` vanno indietro e avanti tra i punti da cui sei saltato.

L'annullamento è quello dell'editor: una sessione di inserimento, o una modifica in modalità normale, è
un passo di annullamento, e il documento torna pulito quando annulli fino al punto in cui
hai salvato. In modalità inserimento l'editor scrive come sempre, con indentazione automatica,
chiusura delle parentesi, snippet e completamento. Escape chiude prima un elenco di completamento
aperto, ed esce dalla modalità inserimento la seconda volta.

## La riga di comando

`:` la apre nella barra di stato. `Up` e `Down` (o `Ctrl+P` e `Ctrl+N`) scorrono
la sua cronologia, `Tab` completa il nome di un comando, e `Ctrl+R` seguito da
un registro inserisce quel registro. `Left`, `Right`, `Home` ed `End` (o
`Ctrl+B` e `Ctrl+E`) spostano il cursore, che appare come una barra sottile quando non è
alla fine; la digitazione, `Backspace`, `Delete`, `Ctrl+W` e `Ctrl+U` agiscono lì. Un intervallo viene prima, come in Vim: `%`, `.`, `$`, numeri di riga, `'a`,
`'<,'>` per la selezione visuale, `/pattern/` e scostamenti come `.,+3`.

| Comando | Effetto |
| --- | --- |
| `:w`, `:wa`, `:q`, `:wq`, `:x`, `:qa`, `ZZ`, `ZQ` | Salva, salva tutto, chiudi la scheda, esci (per i file non salvati viene chiesto, come in Editora) |
| `:e file`, `:e!`, `:enew`, `:sp`, `:vs` | Apri un file, ripristina, un nuovo file, dividi l'editor |
| `:s/pat/rep/flags`, `:&`, `:&&`, `&` | Sostituisci, con i flag `g`, `c`, `i`, `I`, `n`, `e` e `&` |
| `:g/pat/cmd`, `:v/pat/cmd` | Esegui un comando su ogni riga che corrisponde (o che non corrisponde) |
| `:d`, `:y`, `:m`, `:t` / `:co`, `:j`, `:>`, `:<`, `:pu` | Comandi sulle righe |
| `:sort`, `:sort n`, `:sort u`, `:sort!` | Ordina le righe |
| `:norm keys` | Esegui tasti della modalità normale su ogni riga dell'intervallo |
| `:noh`, `:set` | Cancella l'evidenziazione della ricerca; imposta un'opzione |
| `:cmd edit.toggleComment` | Esegui qualsiasi comando di Editora tramite il suo id |

I pattern usano la sintassi di Vim, tradotta per Java: gruppi `\(…\)`, `\|`, `\+`,
`\=`, `\{n,m}`, `\<` e `\>`, `\v` per "very magic", `\c` e `\C`. In una
sostituzione, `&` è la corrispondenza, `\1` un gruppo e `\r` un a capo. Una ricerca
può avere uno scostamento (`/foo/e`, `/foo/+1`).

Con il flag `c`, `:s` chiede conferma per ogni corrispondenza a turno. La corrispondenza viene selezionata,
e la barra di stato chiede `replace with … (y/n/a/q/l/^E/^Y)?`: `y` la sostituisce,
`n` la lascia, `a` sostituisce questa e tutte le restanti, `l` la sostituisce e si ferma, e
`q` o `Esc` si fermano. `Ctrl+E` e `Ctrl+Y` scorrono. Ogni sostituzione è un proprio
passo di annullamento, come in Vim. Non può essere eseguito dentro `:g`.

`:set` conosce `ignorecase`, `smartcase`, `hlsearch`, `incsearch`, `wrapscan`,
`clipboard`, `timeoutlen`, `surround`, `number` e `wrap` (gli ultimi due sono
i numeri di riga e l'a capo automatico di Editora).

`:registers` elenca i registri che contengono qualcosa; scegline uno per inserirlo dopo
il cursore. `:marks` elenca i segni; scegline uno per saltarci. I segni mantengono la loro
riga e colonna come in Vim: le righe aggiunte o eliminate sopra un segno lo spostano, e un
segno segue la sua riga quando la riga viene eliminata.

![Shelf.java in modalità Vim con tre righe selezionate in modalità Visual Line e la riga di comando nella barra di stato che riporta :'<,'>s/total/sum/g](/screenshots/docs/vim-mode.png "Una sostituzione su una selezione Visual Line, digitata nella riga di comando.")

## Il tuo vimrc

La modalità Vim legge `vimrc` nella cartella di configurazione di Editora (`~/.editora/vimrc`).
**Mappatura tasti: Modifica il vimrc della modalità Vim** (`vim.editVimrc`) lo apre, e la prima volta ne scrive uno
iniziale con degli esempi. Viene letto quando la modalità Vim si avvia e
di nuovo quando cambi scheda dopo averlo salvato; **Mappatura tasti: Rileggi il vimrc della
modalità Vim** lo legge subito, e così fa `:source $MYVIMRC`.

```vim
let mapleader = "\<Space>"
nnoremap <leader>w :w<CR>
nnoremap <leader>p <Action>(palette.show)
nnoremap <leader>f <Cmd>nav.gotoFile<CR>
inoremap jk <Esc>
cnoremap <C-a> <Home>
set ignorecase smartcase
source ~/.vimrc
```

- **Mappature:** `map`, `noremap` e le loro forme `n`, `v`, `x`, `o`, `i` e `c`
  (riga di comando), `map!` e `noremap!` (modalità inserimento e riga di
  comando), `unmap` e `mapclear` nelle stesse forme, `<leader>`, `<Nop>`, e
  `<silent>`, `<buffer>` e `<nowait>`, che sono accettati e non fanno nient'altro.
  Un tasto che inizia una mappatura più lunga aspetta il resto, fino a `timeoutlen`
  (un secondo), e il suggerimento in fondo alla finestra elenca ciò che può seguire:
  premi `<Space>` e aspetta per vedere le tue mappature con leader.
- **I comandi di Editora:** `<Action>(id)`, come in IdeaVim, oppure `<Cmd>id<CR>`. La
  pagina [Comandi](/commands) elenca ogni comando con il suo id.
- **Mappature `<expr>` e `let`:** il lato destro di una mappatura `<expr>`
  è un'espressione, e il suo valore sono i tasti. Per esempio,
  `nnoremap <expr> j v:count ? 'j' : 'gj'` e `nnoremap <expr> n 'Nn'[v:searchforward]`.
  Le espressioni hanno numeri e stringhe (con `"\<Esc>"` per un tasto), `?:`,
  `&&`, `||`, confronti incluso `=~`, aritmetica, `.` e `..`, indicizzazione
  e slicing, `v:count`, `v:count1`, `v:searchforward`, `v:register`, opzioni
  (`&ignorecase`) e variabili impostate con `let g:name = …`. Le funzioni sono
  `mode()`, `col()`, `line()`, `getline()`, `getcmdtype()`, `getcmdline()`,
  `getcmdpos()`, `expand('%')` (e `%:p`, `%:t`, `%:h`, `<cword>`), `has()`,
  `exists()`, `len()`, `empty()`, `toupper()`, `tolower()`, `repeat()` e
  qualche altra. Le funzioni Vimscript tue (`function!`) non vengono lette.
- **Un solo file per ogni editor:** le righe che la modalità Vim non può usare vengono saltate e
  contate una volta, nel registro messaggi; le righe di plugin e di visualizzazione (`Plug`,
  `syntax`, `colorscheme`, `autocmd`, …) vengono ignorate in silenzio. Le righe dentro
  `if has('editora')` (o `has('ide')` di IdeaVim) vengono lette e gli altri blocchi `if`
  no, così le sezioni `if has('nvim')` restano di Neovim.

## Surround e finestre

I comandi di vim-surround sono incorporati (`:set nosurround` li disattiva):

| Tasti | Effetto |
| --- | --- |
| `ysiw)` | Racchiude una parola tra `(` `)`; `ys` accetta qualsiasi movimento o oggetto di testo |
| `yss]` | Racchiude il testo della riga |
| `cs"'` | Cambia le `"` circostanti in `'` |
| `cst<em>` | Cambia il tag circostante in `<em>` |
| `ds(` | Elimina le parentesi circostanti e gli spazi al loro interno |
| `S"` in modalità visuale | Racchiude la selezione (su righe proprie in `V`) |

`(`, `[` e `{` racchiudono con uno spazio all'interno, `)`, `]`, `}` (o `b`, `r`,
`B`) senza; `<` o `t` chiedono un tag.

`Ctrl+W` seguito da `s` o `v` divide l'editor, `w`, `p` o `h j k l`
passano all'altra metà, `q` o `c` chiudono la divisione, e `o` tiene solo questa
metà. In modalità normale `Ctrl+W` appartiene a Editora finché non lo assegni a Vim in
**Impostazioni → Mappature tasti → Vim**.

## Più cursori

Con più cursori (aggiunti con `Alt`+clic, **Aggiungi cursore sopra/sotto** o
**Seleziona tutte le occorrenze**), un comando della modalità normale viene eseguito su ogni cursore:

- `x`, `dw`, `ciw`, `yss)`, un conteggio, un registro o `.` agiscono su ogni cursore, e
  `u` li annulla tutti insieme.
- Un comando che avvia la modalità inserimento (`A`, `o`, `cw`) scrive su ogni cursore, e
  `Esc` riporta ogni cursore indietro di un carattere, come fa Vim. Un secondo `Esc`
  lascia un solo cursore.
- La modalità visuale, la riga di comando `:`, la ricerca con `/` e `?`, l'annullamento e
  la registrazione di una macro riguardano la finestra, non un cursore. Vengono eseguiti una volta, sul
  cursore principale, e gli altri cursori spariscono.
- Una copia (yank) su più cursori tiene nel registro il testo dell'ultimo.

## Campi di testo

Una casella di testo per scrivere, come il messaggio di commit, il corpo di una pull request o di una
nota, o il prompt dell'agente, ha anch'essa le modalità di Vim. Parte in modalità
inserimento, così puoi scrivere subito. `Esc` passa alla modalità normale, in cui il testo
assume una leggera tinta, e la barra di stato mostra la modalità mentre la casella ha la
tastiera. Se non c'è nulla digitato a metà, un secondo `Esc` fa ciò che fa senza
Vim (chiude la finestra di dialogo), e `Tab` passa comunque al controllo successivo. `u` è
l'annullamento proprio della casella. Registri, opzioni e mappature del tuo vimrc sono quelli dell'editor.
I comandi che agiscono sui file, come `:w`, lì non fanno nulla.

Un campo di una sola riga, come Trova, la palette dei comandi o un prompt, non ha
modalità. Riceve i tasti di modifica della riga di comando di Vim: `Ctrl+W` elimina la
parola prima del cursore, `Ctrl+U` tutto ciò che sta prima, `Ctrl+H` un carattere,
e `Ctrl+R` seguito dal nome di un registro inserisce quel registro. Ognuno funziona
solo mentre la tabella della modalità inserimento qui sotto assegna quel tasto a Vim. Ogni altro tasto
scrive, come al solito.

## Finestre strumenti

In un elenco, un albero o una tabella di una finestra strumenti, come l'albero Progetto, Struttura,
Segnalibri, Problemi o il log di Git, i movimenti di Vim spostano la selezione:

| Tasti | Effetto |
|------|------|
| `j` / `k` | Giù / su di una riga, con un conteggio (`5j`) |
| `h` / `l` | In un albero: comprimi o vai al genitore / espandi o entra |
| `gg` / `G` | La prima / l'ultima riga; `5G` la riga 5 |
| `Ctrl+D` / `Ctrl+U` | Una pagina giù / su |
| `o` | Apri la riga, come fa `Enter` |
| `/` | Vai al campo filtro della finestra strumenti, quando ne ha uno |

Ogni tasto fa ciò che fa in quella finestra strumenti il tasto freccia corrispondente o `Enter`,
quindi la sua gestione resta valida. Ogni altro tasto appartiene alla finestra strumenti, come
senza Vim, ed `Esc` scarta un conteggio digitato a metà.

## Sneak ed easymotion

vim-sneak e vim-easymotion sono incorporati, e disattivati finché non li attivi, come
in IdeaVim. Usa `:set sneak` e `:set easymotion`, oppure tieni nel tuo vimrc le righe
`Plug 'justinmk/vim-sneak'` e `Plug 'easymotion/vim-easymotion'`,
che li attivano.

- **Sneak:** `s` e due caratteri saltano al punto in cui compaiono dopo, e `S` al punto
  in cui sono comparsi prima. Funziona attraverso le righe, un conteggio sceglie una corrispondenza successiva, e
  la ricerca distingue maiuscole e minuscole, come per impostazione predefinita in vim-sneak. `;` e `,` ripetono
  l'ultimo sneak (fino a un `f` o `t`), e `s` seguito da `Enter` lo rifà. Dopo un
  operatore è `z` / `Z` (`dzab` elimina fino ad `ab`), e in modalità visuale
  `s` / `Z`. Mentre è attivo, `s` e `S` non sono più i comandi di sostituzione
  di Vim; usa `cl` e `cc`.
- **easymotion:** `<leader><leader>` seguito da `w`, `b`, `e`, `ge`, `W`, `B`,
  `E` o `gE` etichetta ogni parola visibile (**Vai: AceJump parola**). `j` o `k`
  etichetta ogni riga visibile, e `f`, `F`, `t`, `T` o `s` chiedono prima un
  carattere. Digita un'etichetta per saltare. Le etichette coprono tutto il testo
  visibile, non una sola direzione, e non seguono un operatore.

## Tasti Control

Alcuni tasti Control significano una cosa per Vim e un'altra per la tua mappatura: `Ctrl+D`
scorre in Vim e aggiunge la corrispondenza successiva in VS Code, `Ctrl+P` sale in Vim e
apre i file nella maggior parte degli editor. **Impostazioni → Mappature tasti → Vim** elenca ogni tasto Control
che la modalità Vim conosce, per la modalità normale e per la modalità inserimento, e ti permette di assegnare ciascuno
a Vim o a Editora; **Mappatura tasti: Assegna tasto Ctrl di Vim…** (`vim.setControlKey`)
fa lo stesso dalla palette. Un tasto assegnato a Editora fa ciò a cui lo associa la mappatura
selezionata sopra.

I valori predefiniti danno a Vim i tasti che i suoi utenti usano senza pensarci:
scorrimento, ripeti, l'elenco dei salti, incremento e decremento, selezione a blocchi e,
in modalità inserimento, l'eliminazione della parola o della riga prima del cursore. Lasciano a
Editora la copia (`Ctrl+C`), la palette dei comandi e i file (`Ctrl+P`), `Ctrl+G`,
`Ctrl+N`, `Ctrl+H` e il `Ctrl+W` della modalità normale. Le combinazioni con Alt e ⌘ restano sempre
di Editora.

## Cosa manca ancora

- La modalità a etichette di Sneak, easymotion dopo un operatore e le funzioni Vimscript
  tue (`function!`), le liste e i dizionari.
- `=` in Python e nel testo semplice.
- Nei campi di testo: le selezioni a blocchi (un campo ha una sola selezione), l'evidenziazione
  della ricerca e i comandi `:` che agiscono sui file.
- I plugin Lua di Neovim, che sono fuori dall'ambito.
