---
title: Modifica
description: "Cursori multipli, indentazione automatica, corrispondenza delle parentesi, commenti e le piccole operazioni sul testo."
source: 50d95a4fcc89
---

L'editor ha i numeri di riga, un margine per la piegatura, una minimappa e l'evidenziazione della riga
corrente. La maggior parte dell'aiuto alla modifica è automatico;
il resto è a un comando di distanza. Vedi l'elenco completo nella pagina [Comandi](/commands).

## Cursori multipli

Modifica molti punti contemporaneamente, alla maniera di VS Code.

![Shelf.java con ogni occorrenza di Item selezionata insieme: ogni occorrenza evidenziata con il proprio cursore, lungo l'elenco di esempio e nei metodi sotto](/screenshots/docs/multiple-cursors.png "Seleziona tutte le occorrenze trasforma ogni Item del file in un cursore.")

- **Aggiungi cursore all'occorrenza successiva** della selezione
  (`edit.addCaretNextOccurrence`: `Ctrl+D` nelle mappature VS Code e Sublime,
  `⌘D` su macOS; `Alt+J` in IntelliJ, `Ctrl+G` su macOS), oppure **sopra** /
  **sotto** la riga corrente (`edit.addCaretAbove` / `Below`: `Ctrl+Alt+Up` /
  `Down` nelle mappature VS Code e Sublime, `⌥⌘↑` / `⌥⌘↓` su macOS). Le
  mappature Emacs e CUA li lasciano alla palette.
- **Seleziona tutte le occorrenze** (`edit.selectAllOccurrences`: `Ctrl+Shift+L` nella
  mappatura VS Code, `Alt+F3` in Sublime, `Ctrl+Cmd+G` in Sublime su macOS) trasforma ogni
  occorrenza della selezione, o della parola sotto il cursore, in un cursore in un colpo
  solo. La corrispondenza è letterale e distingue maiuscole e minuscole.
- **Salta un'occorrenza** (`edit.skipOccurrence`: `Ctrl+K Ctrl+D` nelle mappature VS Code
  e Sublime) sposta la selezione più recente all'occorrenza successiva
  anziché aggiungerne una, così puoi oltrepassare una corrispondenza che non vuoi. Ricomincia
  dall'inizio quando arriva in fondo e salta le occorrenze già occupate da altri cursori.
- **Rimuovi l'ultimo cursore aggiunto** (`edit.undoLastCaret`: `Ctrl+U` nelle mappature VS Code
  e Sublime, `Alt+Shift+J` in IntelliJ) toglie il cursore che hai aggiunto
  più di recente, poi quello prima. Il cursore principale non viene mai rimosso.
- **Dividi la selezione in righe** (`edit.splitSelectionIntoLines`:
  `Ctrl+Shift+L` nella mappatura Sublime, e nel menu Modifica) trasforma una selezione
  in una selezione per ogni riga che copre, ciascuna con la parte selezionata di quella riga.
  Una selezione che termina proprio all'inizio di una riga lascia fuori quella riga.
- **Aggiungi cursori a fine riga** (`edit.addCaretsToLineEnds`: `Shift+Alt+I` nelle
  mappature VS Code e CUA, `Alt+Shift+G` in IntelliJ) mette un cursore semplice alla
  fine di ogni riga selezionata, pronto per aggiungere testo a tutte.
- Dalla barra di ricerca, **Alt+Enter** (`find.selectAllMatches`) fa lo stesso per
  ogni corrispondenza della query attuale e chiude la barra, così sono le opzioni maiuscole/minuscole,
  regex e parola intera della query a decidere cosa riceve un cursore.
- **Trascina con Alt** per fare una selezione a colonna o a riquadro.
- Digita, e la modifica si estende a ogni cursore. Annulla toglie una sequenza di digitazione su
  tutti i cursori in un solo passo, come con un solo cursore. **Esc** riporta
  a uno solo.
  Le selezioni che si toccano mentre le estendi si fondono in una.
- Con più di un cursore, gli aiuti pensati per un cursore solo si fanno da parte: Enter inserisce un
  semplice a capo senza indentare, parentesi e virgolette non si chiudono da sole, e una
  parentesi di chiusura digitata non viene riportata all'indentazione del suo blocco. Torna a un solo
  cursore (**Esc**) per riaverli.

Su macOS le mappature VS Code e Sublime usano `Cmd` dove qui è indicato `Ctrl`
(`Cmd+D`, `Cmd+K Cmd+D`, `Cmd+U`, `Cmd+Shift+L`). La mappatura Emacs lascia tutti
questi comandi alla palette.

Anche le combinazioni di movimento si estendono: `C-f`, `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f` e
`M-b` spostano ogni cursore, come i tasti freccia. I movimenti per documento, paragrafo, frase e
pagina restano sul cursore principale. I cursori multipli si possono disattivare con
**Abilita cursori multipli e selezione a colonna** (Impostazioni → Editor → Modifica),
e sono disattivati nella modalità UI semplice.

## Indentazione automatica

**Enter** fa la cosa giusta per ogni linguaggio: mantiene l'indentazione della riga corrente,
aggiunge un livello dopo l'apertura di un blocco (parentesi graffe, un `:` finale in Python o YAML,
`do` / `then` nella shell, un tag aperto in XML o HTML), e divide una coppia corrispondente
in un blocco indentato con la chiusura spostata sotto. Digitare una chiusura come
`)`, `]`, `}`, o una parola chiave come `end` / `fi` / `done` riallinea la riga alla sua
apertura. Dentro `<script>` o `<style>` di una pagina HTML, Enter segue le regole
delle graffe del codice che contengono: indenta dopo `{`, e una `}` digitata si allinea alla sua
apertura. Enter tra `<style>` e `</style>` mette il tag di chiusura su una riga propria,
e Tab dentro `<pre>` o `<textarea>` lascia la riga com'è scritta (vedi
[HTML](/docs/html#comments-and-indentation)).

Nei linguaggi con le graffe (JavaScript, TypeScript, Java, C, Go e gli altri), Enter
segue anche queste forme:

- **Corpi dei `case`.** Dopo un'etichetta `case …:` o `default:`, il corpo è
  indentato. Una nuova etichetta digitata al livello del corpo torna al livello
  dell'etichetta sopra.
- **Intestazioni senza graffe.** L'unica istruzione sotto un `if (…)`,
  `for (…)`, `while (…)` o `else` senza graffe è indentata, e la riga dopo torna
  al livello dell'intestazione.
- **Elenchi di argomenti aperti.** Dopo `foo(a,` l'argomento successivo è indentato, e
  dopo la riga che chiude la chiamata (`b);`) la riga successiva torna al livello
  dell'istruzione.
- **Catene di chiamate.** Una riga che inizia con `.` continua l'istruzione sopra,
  come `.then(…)` sotto `return fetch(url)`, e la riga dopo la fine della catena
  torna alla prima riga della catena.
- **Commenti di documentazione.** Enter dentro un commento `/** … */` (JSDoc, Javadoc) inizia
  la nuova riga con ` * `. Enter subito dopo un nuovo `/**` aggiunge anche la chiusura
  ` */` sotto.
- **Tag JSX.** Nei file JavaScript, JSX e TSX, Enter dopo un tag di apertura
  come `<div className="x">` indenta la riga successiva di un livello. Enter tra
  `<div>` e `</div>` mette il cursore su una riga indentata, con il tag di chiusura
  sotto all'indentazione del tag di apertura. I frammenti (`<>` e `</>`) funzionano allo stesso
  modo.

Il **backspace intelligente** cancella l'indentazione di una riga con una sola pressione. Su una riga vuota
indentata automaticamente, un solo Backspace torna alla fine della riga
precedente. In Python e YAML, dove l'indentazione è sintassi, Backspace nell'indentazione
rimuove invece un livello di indentazione e non unisce mai la riga con quella sopra.
L'unità di indentazione (tabulazioni o spazi) è dedotta dal file, compresa la sua
larghezza: un file con 2 spazi ha Tab, Enter e Shift-Tab da 2 spazi qualunque cosa dica l'impostazione
della dimensione della tabulazione. Un file che non ha ancora nulla di indentato, come uno nuovo, prende
l'unità del suo linguaggio: 2 spazi in JavaScript, TypeScript, JSON e YAML, la
dimensione della tabulazione altrove. Una regola di indentazione di `.editorconfig`, o uno **Stile di indentazione** con
spazi o tabulazioni, viene comunque prima. Un carattere di tabulazione è disegnato con la dimensione
configurata (l'impostazione o `.editorconfig`), 4 colonne per impostazione predefinita.

### Script di shell

In uno script di shell (quali file contano come tali è indicato in
[Linguaggi](/docs/languages#shell-scripts)) l'indentazione viene dalla struttura dello
script, non dalla forma di una singola riga. Editora legge le virgolette e i `$( … )` che attraversano più righe, i commenti,
gli here-document e i blocchi di parole chiave (`if … fi`, `for` / `while` / `until` /
`select … done`, `case … esac`, `{ … }` e `( … )`). Una parola chiave conta solo dove
la shell la tratta come tale, all'inizio di un comando, quindi `echo what to do`
non apre nulla.

- Un corpo si indenta di un livello oltre la riga in cui inizia la sua istruzione: dopo
  `then`, `do`, `else`, `case … in`, una `{` o `(`, e un pattern di case come
  `start|run)`.
- In una voce di `case`, `;;` (o `;&`, `;;&`) resta al livello del corpo della voce,
  la disposizione usata da shfmt e dalla guida di stile della shell di Google. La riga successiva torna
  al livello del pattern.
- `fi`, `else`, `elif`, `done` e `esac` si allineano alla riga che ha aperto
  il loro blocco. L'apertura viene trovata per corrispondenza, quindi una condizione su più righe o un
  `$( … )` in mezzo non la confondono. `done=false` è un'assegnazione, non
  una chiusura.
- Dentro un here-document nulla viene reindentato, perché il corpo è dato. Quando
  **Enter** termina la riga del delimitatore (`EOF`), la sua indentazione viene rimossa, perché
  bash termina `<<EOF` solo a un delimitatore non indentato (`<<-EOF` mantiene le tabulazioni). La
  riga successiva torna al livello della riga `cat <<EOF`.
- **Tab** negli spazi iniziali di una riga segue le stesse regole.
- **Tab** o **Aumenta rientro righe** su una selezione sposta le sue righe ma lascia
  lo shebang, il testo di un here-document e il suo delimitatore dove sono (un
  here-document `<<-` si sposta solo di tabulazioni), perché spostarli cambierebbe ciò che
  fa lo script.

Con il language server spento, il completamento in uno script di shell offre i nomi di funzioni e variabili
dello script dopo gli snippet, e solo variabili dopo
`$` o `${`. Con il [server Bash](/docs/shell#language-server) attivo, il completamento
viene dal server, e gli snippet di shell di Editora restano nell'elenco.

Anche i blocchi della shell [si piegano](/docs/navigation#folding): le funzioni (dalla riga
con il loro nome), i gruppi `{ }`, `if … fi`, i cicli, `case … esac` e ogni voce
di case, `( )` e `$( )` su più righe, e gli here-document. Lo scorrimento fisso fissa gli
stessi blocchi. Un doppio clic prende intera una parola di shell con trattini, come
`--long-flag`, `my-func` o `a-b` in `a-b.sh`.

Uno script con fine riga Windows (CRLF) o un byte-order mark riceve un avviso
sopra l'editor che lo converte. Vedi
[EditorConfig](/docs/editorconfig#shell-scripts).

### Python

In un file Python, Enter segue la struttura propria di Python, quindi un blocco digitato riga
per riga viene annidato nel modo in cui Python lo legge:

- Dopo una riga che termina con `:` la riga successiva rientra di un livello, misurato dalla
  riga in cui inizia l'istruzione. Il corpo di un
  `if (this_is_one_thing and` / `that_is_another_thing):` su più righe rientra di un livello rispetto
  all'`if`, non rispetto alla riga di continuazione.
- Dopo `return`, `pass`, `raise`, `break` o `continue` alla fine di una riga,
  Enter esce di un livello, perché in quel blocco non viene eseguito nient'altro.
- Digitare il `:` di `else`, `elif …`, `except …`, `finally` o `case …` sposta
  la riga all'istruzione a cui appartiene: l'`if`, il `for`, il `while` o il `try` di
  un `else`, il `try` di un `except` o di un `finally`, il `case` precedente. Un
  `finally` dopo un `if`/`else` dentro il corpo del `try` va comunque al `try`.
- Una clausola senza nulla sopra con cui allinearsi resta dove l'hai digitata. Il
  primo `case` sotto un `match` resta un livello dentro il `match`, ed Enter alla
  fine di una riga `case` che è già al posto giusto la lascia lì.
- Dentro una parentesi aperta che chiude la riga, la riga successiva pende di un livello.
  Quando un argomento segue la parentesi (`result = some_function(arg_one,`), la
  riga successiva si allinea a quell'argomento, come mostra PEP 8. Dopo la parentesi
  di chiusura la riga successiva torna all'indentazione dell'istruzione.
- Un `\` finale continua l'istruzione di un livello più dentro.
- Dentro una docstring o un'altra stringa tra virgolette triple, Enter mantiene l'indentazione
  della riga. Enter tra un `"""` di apertura e il suo `"""` di chiusura mette il
  cursore su una riga indentata propria, con le virgolette di chiusura sotto.
- Le virgolette dentro le `{ }` di una f-string sono lette come codice, quindi una f-string che
  riusa le proprie virgolette (`f"{d["key"]}"`) non confonde l'indentazione.
- **Tab** negli spazi iniziali di una riga la indenta dove l'avrebbe
  messa Enter.
- Backspace nell'indentazione rimuove un livello.

La dimensione dell'indentazione è dedotta dalle righe che iniziano un'istruzione, così le indentazioni
pendenti delle chiamate e delle firme su più righe non fanno sembrare un file a 4 spazi un file
a 8 spazi.

Un file che mescola tabulazioni e spazi in un modo che Python rifiuta con un `TabError`
lo mostra nella barra di stato: il segmento dell'indentazione mostra `Tab 4 · mixed indent` nel
colore di avviso, e il suo suggerimento indica la riga da correggere.

**Restringi alla funzione** (`C-x n d`) in un file Python restringe al `def`
o alla `class` più interna attorno al cursore, con i suoi decoratori, come fa la python-mode di Emacs.
**Vai: Inizio della definizione** e **Vai: Fine della definizione** (`C-M-a`, `C-M-e`) usano la
stessa regola.

I blocchi Python [si piegano](/docs/navigation#folding) in base all'indentazione, con o senza
un language server. Un'istruzione che termina con `:` si piega sul suo corpo, e
un'istruzione che occupa più righe (una chiamata spezzata, un elenco o un dizionario su più righe, una
docstring) si piega sulle proprie righe. Un commento al livello del blocco stesso non
lo chiude. Lo scorrimento fisso fissa gli stessi blocchi.

## Parentesi e virgolette

Digitare `(`, `[`, `{`, `"`, `'`, o `` ` `` inserisce la chiusura corrispondente e tiene
il cursore in mezzo. Digita la chiusura quando è già accanto al cursore ed
Editora la sovrascrive. Digita un'apertura con una selezione e questa racchiude la
selezione. Backspace dentro una coppia vuota cancella entrambe le metà. Una parentesi si accoppia
solo dove la sua chiusura può stare: prima di uno spazio, una parentesi di chiusura, un
separatore (`;`, `:`, `.`, `,`, `=`, `>`), una virgoletta, o alla fine della riga.
Digitare `(` subito prima di `foo` dà `(foo`, così puoi digitare la chiusura dove
serve. Questo vale in ogni linguaggio. Le virgolette non vengono accoppiate accanto a un carattere
di parola, quindi l'apostrofo in `don't` resta com'è. Ogni volta che il cursore si trova
accanto a una parentesi, questa e la sua corrispondente vengono evidenziate.

In Python si accoppia anche una virgoletta dopo un prefisso di stringa (`f`, `r`, `b`, `u`, `t`, e
coppie come `rb` o `fr`), quindi `f'` dà `f''`. La terza virgoletta di `"""` o
`'''` aggiunge le virgolette triple di chiusura, con il cursore in mezzo. Il backtick
non fa parte della sintassi di Python, quindi lì non viene accoppiato.

In un tag di apertura HTML, digitare `=` dopo il nome di un attributo inserisce le virgolette
scelte in **Virgolette dopo un = digitato o completato** (Impostazioni → Editor →
Modifica); vedi [virgolette degli attributi](/docs/html#editing-tags).

**Vai: Parentesi corrispondente** (`nav.matchingBracket`, `Ctrl+Shift+\` nella mappatura
VS Code) porta il cursore alla parentesi accoppiata con quella accanto, e premendolo
di nuovo torna indietro. **Modifica: Seleziona fino alla parentesi** seleziona tutto ciò che sta tra una
coppia, entrambe le parentesi incluse. La corrispondenza è basata sul testo, come l'evidenziazione, quindi una
parentesi dentro una stringa o un commento può accoppiarsi con quella sbagliata.

### Colorazione delle coppie di parentesi

Indipendentemente da quell'evidenziazione, ogni `()`, `[]` e `{}` è **colorata in base alla
profondità di annidamento**, così vedi quanto sei in profondità senza contare.
L'evidenziazione mostra dove si chiude *questa* parentesi e il colore mostra quanto è profonda,
e le due cose si combinano sullo stesso carattere.

Le parentesi dentro stringhe e commenti vengono saltate, perché una `{` vagante in una
stringa sposterebbe altrimenti il colore di ogni parentesi sotto di essa. Sei colori
di profondità si alternano a ciclo, e una chiusura senza corrispondenza è rossa.

Attiva per impostazione predefinita. Disattivala con **Colorazione delle coppie di parentesi** (Impostazioni → Editor
→ Visualizzazione) o con `view.toggleBracketColors`.

## Espandere e ridurre la selezione

**Modifica: Espandi selezione** allarga la selezione verso l'esterno attraverso i livelli sintattici:
la parola, poi le parentesi o la stringa che la racchiudono, la riga, la definizione che la contiene,
il paragrafo, l'intero documento. **Modifica: Riduci selezione** ripercorre gli
stessi passi all'indietro. `Shift+Alt+Right` / `Left` nelle mappature VS Code, CUA e Sublime
(`Ctrl+Cmd+Shift+Right` / `Left` su macOS); `Ctrl+W` / `Ctrl+Shift+W` nella
mappatura IntelliJ (`Option+Up` / `Down` su macOS); reperibili dalla palette
ovunque, e senza combinazione nella mappatura Emacs.

Dove è in esecuzione un [language server](/docs/lsp-editing#folding-and-selection), la scala
viene dall'analisi del server stesso, quindi rispetta stringhe e commenti. Senza
server ricade sulla corrispondenza di parentesi e stringhe basata sul testo, che è la
base sempre disponibile.

## Commenti

`M-;` (comment-dwim di Emacs) commenta o decommenta usando la sintassi propria
del linguaggio. Una singola riga attiva o disattiva un commento di riga; una selezione su più righe attiva o disattiva un
commento a blocco o di regione. Copre `//` e `/* */`, `#`, `<!-- -->`, `--`, e
gli altri, preservando l'indentazione, e torna indietro quando il testo è già
commentato. Quando si commentano più righe, ogni marcatore va nella stessa colonna,
all'indentazione della riga meno indentata, così i marcatori si allineano.

**Modifica: Attiva/disattiva commento** (`edit.toggleComment`, anche nel menu Modifica e come
**Commenta / Decommenta** nel menu del clic destro dell'editor) è la stessa azione.
Due tipi di riga in uno script vengono lasciati stare, e la barra di stato dice perché:

- Una riga shebang `#!` all'inizio di un file non è un commento, quindi non viene mai
  commentata o decommentata, in nessun linguaggio: togliere il suo `#` rompe uno script di shell o Python,
  e `// #!/usr/bin/env node` rompe uno script Node.js. Una selezione che
  la include agisce solo sulle righe che seguono. (Il `#![…]` di Rust è codice, e
  si commenta come al solito.)
- Il corpo e il delimitatore di un here-document sono dati. Una selezione che vi entra
  senza la sua riga `cat <<EOF` non fa nulla, perché un `#` lì
  finirebbe nell'output dello script. Selezionando l'intera istruzione la si commenta
  come un unico blocco, e decommentandola la si ripristina.

In un file INI come `setup.cfg`, `tox.ini` o `.flake8`, il carattere di commento
è quello che il file usa già: `#` quando la maggior parte dei suoi commenti inizia
con `#`, altrimenti `;`.

Un file pip `requirements.txt` si commenta con `#`. Un tipo di file senza sintassi
di commento, come il testo semplice, viene lasciato com'è.

Nelle pagine HTML, nei template e nei file PHP la sintassi segue la posizione della selezione
(markup, `<style>`, `<script>`, codice del template o un blocco PHP); vedi
[commenti HTML](/docs/html#comments-and-indentation).

Nei file JavaScript, JSX e TSX, una riga di markup JSX (tra un tag di apertura e
uno di chiusura, dove `//` sarebbe testo della pagina) riceve `{/* … */}`, e attivando
di nuovo il comando lo si rimuove. Una selezione su più righe di markup viene racchiusa in un unico
`{/* … */}`. Le righe di codice nello stesso file mantengono `//`.

## Piccole operazioni

| Operazione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Trasporre caratteri | `edit.transposeChars` | `C-t` | — |
| Trasporre parole | `edit.transposeWords` | `M-t` | — |
| Trasporre righe | `edit.transposeLines` | `C-x C-t` | — |
| Duplicare la riga | `edit.duplicateLine` | (palette) | CUA, Sublime Text: Ctrl+Shift+D; VS Code: Alt+Shift+Down; IntelliJ: Ctrl+D |
| Spostare la riga su / giù | `edit.moveLineUp` / `Down` | (palette) | CUA, Sublime Text, VS Code: Alt+Up / Alt+Down; IntelliJ: Alt+Shift+Up / Alt+Shift+Down |
| Inserire una riga sotto / sopra | `edit.insertLineBelow` / `Above` | (palette) | CUA, Sublime Text, VS Code: Ctrl+Enter / Ctrl+Shift+Enter; IntelliJ: Shift+Enter / Ctrl+Alt+Enter |
| Completare l'istruzione | `edit.completeStatement` | (palette) | IntelliJ: Ctrl+Shift+Enter |
| Eliminare la riga | `edit.deleteLine` | (palette) | CUA, Sublime Text, VS Code: Ctrl+Shift+K; IntelliJ: Ctrl+Y |
| Selezionare la riga | `edit.selectLine` | (palette) | Sublime Text, VS Code: Ctrl+L |
| Aumentare / ridurre il rientro delle righe | `edit.indentLines` / `edit.outdentLines` | (palette) | Sublime Text, VS Code: Ctrl+] / Ctrl+[ |
| Reindentare le righe | `edit.reindentLines` | (palette) | Modalità Vim: `=` |
| Selezionare tutto | `edit.selectAll` | `C-x h` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+A |
| Riempire il paragrafo | `edit.fillParagraph` | `M-q` | — |
| Impostare la colonna di riempimento | `edit.setFillColumn` | (palette) | — |
| Sottoparola successiva / precedente | `nav.subwordForward` / `Backward` | (palette) | — |
| Eliminare la sottoparola successiva / precedente | `edit.deleteSubword…` | (palette) | — |
| Convertire il rientro in spazi / tabulazioni | `edit.indentationTo…` | (palette) | — |
| Convertire una regione in tabulazioni / spazi | `edit.tabify` / `edit.untabify` | (palette) | — |
| Allineare con regex | `edit.alignRegexp` | (palette) | — |
| Copiare con evidenziazione della sintassi | `edit.copyWithHighlighting` | (palette) | — |

La colonna **Tasto Emacs** è la mappatura Emacs predefinita; **Altre mappature** indica
le combinazioni assegnate dalle mappature CUA, Sublime Text, VS Code e IntelliJ IDEA (— dove
nessuna lo fa). Su macOS queste usano per lo più ⌘ al posto di Ctrl; il
[riferimento delle scorciatoie](/keybindings) elenca ogni mappatura.

Riempi riallinea un paragrafo alla colonna di riempimento (70 per impostazione predefinita), ripetendo ogni
prefisso di commento o di citazione su ogni riga mandata a capo. La **modalità di riempimento automatico**
(`view.toggleAutoFill`, disattivata per impostazione predefinita) lo fa mentre digiti, spezzando la riga
quando supera la colonna di riempimento. È solo per la prosa, quindi non manda mai a capo il codice, e
ogni riga mandata a capo mantiene l'indentazione del paragrafo. Nei linguaggi di programmazione, Riempi
paragrafo e Riempi regione riempiono **solo i commenti** (commenti di riga, e commenti a blocco
che iniziano una riga); non uniscono mai istruzioni di codice.

Sposta riga su/giù e Duplica riga agiscono su **ogni riga di una selezione**, non
solo sulla riga del cursore.

I **comandi di riga** funzionano ovunque si trovi il cursore sulla riga, e vengono eseguiti su ogni
cursore come un solo passo di annullamento. Aprono una piegatura chiusa prima di modificarla, rinumerano
un elenco numerato Markdown che modificano, e funzionano anche con i cursori multipli
disattivati.

- **Inserisci riga sotto** apre una nuova riga sotto quella corrente, indentata come
  la indenterebbe Enter alla fine della riga (un livello più dentro dopo `{`). Non
  continua un elenco Markdown o Typst. **Inserisci riga sopra** ne apre una sopra, con
  l'indentazione della riga corrente.
- **Completa istruzione** (Codice → Completa istruzione) è il Complete Current Statement
  di IntelliJ. Termina l'istruzione sulla riga del cursore ovunque si trovi il
  cursore: chiude una stringa aperta e le parentesi che l'istruzione ha lasciato aperte,
  comprese quelle aperte nelle righe sopra, e aggiunge ciò di cui l'istruzione ha bisogno.
  - Una chiamata o un'assegnazione riceve il suo `;`: `println("done` diventa
    `println("done");`.
  - Un'intestazione di controllo, un tipo o un metodo riceve un blocco `{ }` con il cursore sulla
    sua riga vuota: `if (ready` diventa `if (ready) {`, una riga di corpo e `}`.
    Lo stesso vale per `else`, `try`, `catch (…)`, `class Foo` e `void run(`.
  - Un metodo `abstract`, o uno in un'interfaccia, riceve invece `;`.
  - Una riga che termina con `{` o `{}` apre il suo corpo.
  - Un'istruzione già completa, un'annotazione o un'etichetta `case`
    riceve una nuova riga sotto.

  Funziona in Java, C, C++, C#, JavaScript, TypeScript, PHP e Kotlin (dove non
  aggiunge `;`). Gli altri linguaggi ottengono Inserisci riga sotto.
- **Elimina riga** elimina la riga, o ogni riga toccata da una selezione, e il
  cursore mantiene la sua colonna sulla riga che sale. Non tocca gli
  appunti né il kill ring; *Elimina intera riga* di Emacs (`C-S-backspace`) continua a
  eseguire un kill. Elimina riga è anche nel menu Modifica.
- **Seleziona riga** seleziona l'intera riga con il suo a capo; eseguilo di nuovo per
  aggiungere la riga successiva.
- **Aumenta rientro righe** / **Riduci rientro righe** spostano la riga, o ogni riga di una
  selezione, dell'unità di indentazione propria del file, e il cursore resta con il suo testo.
- **Reindenta righe** indenta la riga, o ogni riga di una selezione, come l'avrebbe
  indentata la digitazione: come Enter indenta dopo la riga sopra, con una chiusura
  `}`, `end`, `fi` o `</tag>` allineata alla sua apertura. Le righe vuote vengono svuotate.
  È un solo passo di annullamento, ed è ciò che esegue `=` della modalità Vim. Non funziona in
  Python o nel testo semplice, dove le righe sopra non possono dire quale debba essere
  l'indentazione.

| Comando di riga | VS Code, Sublime | CUA | IntelliJ |
| --- | --- | --- | --- |
| Inserisci riga sotto | `Ctrl+Enter` | `Ctrl+Enter` | `Shift+Enter` |
| Inserisci riga sopra | `Ctrl+Shift+Enter` | `Ctrl+Shift+Enter` | `Ctrl+Alt+Enter` |
| Completa istruzione | (palette) | (palette) | `Ctrl+Shift+Enter` |
| Elimina riga | `Ctrl+Shift+K` | `Ctrl+Shift+K` | `Ctrl+Y` |
| Seleziona riga | `Ctrl+L` | (palette) | (palette) |
| Aumenta / Riduci rientro righe | `Ctrl+]` / `Ctrl+[` | (palette) | (palette) |

Su macOS, `Cmd` prende il posto di `Ctrl` nelle mappature VS Code, Sublime e CUA,
tranne Elimina riga di Sublime, che resta `Ctrl+Shift+K`. La mappatura IntelliJ
per macOS usa `Shift+Enter`, `Option+Cmd+Enter`, `Cmd+Shift+Enter` e
`Cmd+Backspace`. CUA
lascia Seleziona riga senza combinazione perché `Cmd+L` è Vai alla riga su macOS. La mappatura
Emacs lascia i comandi di riga alla palette.

Un **clic destro fuori dalla selezione** sposta il cursore nel punto del clic e toglie i
cursori in più, così Incolla, Esegui/Debug, le voci del language server, i suggerimenti
ortografici e Aggiungi segnalibro agiscono sul punto in cui hai fatto clic. Un clic destro dentro
una selezione la lascia com'è.

La **navigazione per sottoparole** si sposta e cancella per parti camelCase e snake_case:
attraversando `getUserName` si passa per `get`, `User`, `Name`, e gli acronimi si dividono
correttamente (`HTMLParser` dà `HTML` e `Parser`). Non hanno un tasto predefinito, quindi
assegnali da Impostazioni → Mappature tasti se vuoi il `Ctrl+Alt+←/→` di VS Code.

**Converti rientro** riscrive gli spazi *iniziali* dell'intero file tra
tabulazioni e spazi. L'allineamento all'interno di una riga e il contenuto delle stringhe restano com'erano, e
ciascuna direzione è l'inverso dell'altra. **Converti in tabulazioni / Converti in spazi** funzionano al
contrario, convertendo le sequenze di spazi ovunque nella selezione (o nel buffer) usando
la larghezza della tabulazione. **Allinea con regex** riempie di spazi le righe di una selezione in modo che un'espressione
regolare si allinei in colonna, ed è così che si allinea un blocco di assegnazioni
`=`; aggiunge solo spazi, quindi rieseguirlo non cambia nulla.

**Copia con evidenziazione sintassi** mette negli appunti una versione HTML colorata
accanto al testo semplice, così il codice incollato in Slack, in un'email o in un documento mantiene
la sua evidenziazione. È attiva per impostazione predefinita per le copie normali (Impostazioni → Editor →
Appunti, o `view.toggleCopyWithHighlighting`) e usa una tavolozza chiara in stile GitHub, perché
il codice incollato di solito finisce su uno sfondo chiaro. Il comando esplicito ignora
sia l'impostazione sia il limite di dimensione. Il testo semplice è sempre negli appunti, quindi
incollare in un campo di solo testo non cambia.

## Abbreviazioni

Un dizionario di sostituzioni di testo: definisci un'abbreviazione breve che si espande in un testo
più lungo. Espandi su richiesta la parola prima del cursore con `C-x a e`, o attiva la
**modalità abbreviazioni** (`view.toggleAbbrevMode`) per espandere automaticamente quando digiti uno
spazio o un segno di punteggiatura. Definiscine una nuova con `C-x a g`, e gestisci l'intero
dizionario in **Impostazioni → Abbreviazioni** (`abbrev.manage`).

In quella pagina un'espansione può occupare più righe. Le modifiche si applicano mentre le
fai, senza pulsante Salva: l'espansione quando smetti di digitare, l'abbreviazione
stessa quando premi Enter o lasci il suo campo. **Rimuovi** chiede conferma
prima di eliminare un'abbreviazione. Un'abbreviazione che ne ripete un'altra,
senza distinguere maiuscole e minuscole, viene rifiutata con un messaggio e quella vecchia viene rimessa, perché
l'una nasconderebbe l'altra.

Un'abbreviazione può contenere punteggiatura oltre a lettere e cifre: `;sig`,
`e.g`, `adl-fn`. Quando più di un'abbreviazione termina al cursore, vince la più lunga,
quindi `adl-fn` si espande come se stessa anche quando è definita anche `fn`.

Le maiuscole che digiti vengono riportate sull'espansione, quindi `btw` dà *by the way*, `Btw`
dà *By the way*, e `BTW` dà *BY THE WAY*; un'abbreviazione in minuscolo mantiene
le maiuscole presenti nella sua espansione.

Con la modalità abbreviazioni attiva, un'abbreviazione digitata per intero alla fine di una riga
mostra cosa diventerà come testo attenuato dopo il cursore (`btw → by the way`),
come fa l'attivatore di uno snippet. **Tab** la espande subito, **Esc** nasconde il
suggerimento, e digitare uno spazio o un segno di punteggiatura la espande come al solito. Il suggerimento fa parte
del completamento automatico, quindi non compare mentre il completamento automatico è disattivato, e
l'attivatore di uno snippet digitato nello stesso punto tiene Tab per sé.

## Il modello di modifica di Emacs

Oltre alla mappatura, Editora implementa i concetti a cui ricorre un utente di Emacs.
Vedi [L'eredità di Emacs](/features/emacs-heritage) per il giro completo.

| Funzione | Tasti |
| --- | --- |
| Kill ring, yank, yank-pop | `C-k` / `M-d` / `M-DEL` …, `C-y`, `M-y` |
| Mark ring, pop mark | `C-SPC`, `C-x C-SPC` |
| Restringimento / allargamento | `C-x n n` / `d` / `f`, `C-x n w` |
| Rettangoli | `C-x r k` / `M-w` / `y` / `d` / `c` / `o` / `t` / `N` |
| Registri | `C-x r s` / `i` / `SPC` / `j` |
| Query-replace, regexp | `M-%`, `C-M-%` |
| Occur | `M-s o` |
| Argomento universale | `C-u` |

Il **kill ring** conserva gli ultimi 120 kill, e i kill consecutivi si accumulano in
una sola voce, quindi `C-k C-k C-k` seguito da `C-y` ripristina tutte e tre le righe. I kill vengono comunque
scritti negli appunti di sistema, e il testo copiato in un'altra applicazione prevale su
una voce del ring non aggiornata. *Modifica: Incolla dal kill ring…*
sceglie direttamente una voce più vecchia. Il ring è per finestra e dura per la sessione.

Il **mark ring** è per buffer. `C-SPC` registra il punto, `C-x C-SPC` torna indietro
attraverso i mark più vecchi e di nuovo al punto di partenza, e i mark seguono il loro testo
quando modifichi sopra di essi.

Il **restringimento** limita il buffer stesso ed è più di un filtro di visualizzazione:
ricerca, sostituzione, macro e Seleziona tutto vedono solo la regione. L'editor lo dice
dove stai guardando: una fascia ambra sopra il testo indica le righe
accessibili (*Ristretto alle righe 32–36 di 81*) e ha un pulsante **Allarga**, e il
margine mantiene i numeri di riga del file mentre è ristretto, così la prima riga della regione
mostra ancora 32, non 1. **Ln** nella barra di stato e i numeri di riga della finestra strumenti Struttura
contano allo stesso modo. Il badge ambra **Ristretto · Allarga** nella barra
di stato mostra anch'esso lo stato e allarga con un clic. Il salvataggio scrive sempre l'intero file.
Il supporto del language server è sospeso mentre il buffer è ristretto, segnalibri, note e
breakpoint smettono di essere conservati finché non allarghi, e la cronologia di annullamento viene scartata al
confine del restringimento (le modifiche fatte mentre è ristretto si annullano normalmente).

La finestra strumenti **Struttura** (`tool.structure`) restringe per simbolo con un solo
interruttore alla fine della sua riga di ordinamento: **Restringi al blocco**. Un clic restringe
l'editor al blocco proprio del simbolo scelto — su un metodo indentato, il metodo
stesso — e attiva la modalità; se nessuna riga è scelta, si usa il blocco attorno alla
riga del cursore. Un secondo clic mostra di nuovo l'intero file e termina la
modalità. Mentre è attiva, un clic su un altro simbolo, o Enter su di esso, restringe a
quello invece di limitarsi a scorrere fin lì, così puoi percorrere un file una funzione
alla volta. Solo un'attivazione restringe: i tasti freccia, il campo filtro e un
clic destro selezionano una riga e spostano il cursore all'interno della regione, nient'altro.
Lo schema resta quello dell'intero file mentre è ristretto, con i numeri di riga del
file; le righe fuori dalla regione sono attenuate, e con la modalità disattivata, Enter su una di esse
allarga e ci va. In Markdown, l'interruttore restringe un titolo alla sua
sezione. È disattivato per un file che non può essere ristretto e nascosto nella modalità UI
semplice. Da tastiera, `f` lo inverte mentre lo schema ha il focus, e il
comando `structure.narrowFold` può essere assegnato in qualsiasi mappatura. L'interruttore rispecchia
il buffer: acceso in ambra mentre è stata la finestra strumenti a restringerlo, spento con un bordo ambra
mentre è stata una combinazione come `C-x n n` (un clic restringe allora al blocco
invece). Allargare in qualsiasi modo — il badge, la fascia, `C-x n w` — termina la
modalità. `C-x n d` e `C-x n f` cercano la loro definizione e il loro blocco nell'intero
documento, come fa Emacs, quindi un buffer ristretto può essere ristretto alla
definizione che lo circonda.

I **rettangoli** agiscono sulle colonne tra il punto e il mark, e ogni comando è un solo
passo di annullamento. Sono colonne di caratteri, quindi una tabulazione conta come una, e il rettangolo
viene ricordato separatamente dal kill ring, come in Emacs.

I **registri** conservano un pezzo di testo o un posto a cui tornare, ciascuno sotto un
nome di un tasto:

| Comando di registro | Comando | Tasto Emacs |
| --- | --- | --- |
| Copiare la selezione in un registro (`C-u` la taglia) | `edit.copyToRegister` | `C-x r s` |
| Inserire il testo di un registro, cursore prima del testo | `edit.insertRegister` | `C-x r i` |
| Salvare il file e la posizione del cursore | `edit.pointToRegister` | `C-x r space` |
| Saltare a una posizione salvata | `edit.jumpToRegister` | `C-x r j` |
| Elencare i registri | `edit.viewRegisters` | (palette) |

Ogni comando legge il nome del registro dal tasto successivo che digiti, con un invito
nella riga di stato; Escape, spostare il cursore o lasciare l'editor annulla.
Il salto apre il file della posizione se è chiuso, e una posizione salvata segue le
modifiche al suo file finché quel file è aperto. Un buffer non salvato non ha una posizione da
salvare. *Modifica: Elenca registri* li mostra tutti in un selettore, e sceglierne uno inserisce
il suo testo o salta alla sua posizione. I registri durano per la sessione, un insieme per
finestra. Solo la mappatura Emacs li assegna, ma ogni comando di registro è nella
palette.

Il **query-replace** si ferma su ogni corrispondenza e attende: `y` o Spazio sostituisce, `n` o
Backspace salta, `!` sostituisce tutte le rimanenti, `.` sostituisce questa e si ferma, e
`q`, Enter o Escape esce. La modalità regexp espande i riferimenti ai gruppi `$1`. Nella
mappatura Emacs `M-%` esegue il query-replace invece di aprire la modalità di sostituzione della barra
di ricerca; le altre mappature non cambiano.

L'**argomento prefisso `C-u`** dà un conteggio al comando successivo: `C-u 5 C-n` scende
di cinque righe, `C-u 3 C-k` ne elimina tre, `C-u 40 -` inserisce quaranta trattini. Un
`C-u` da solo vale 4 e ripeterlo moltiplica per quattro, le cifre dopo di esso sono quel numero,
e `C-g` annulla un argomento digitato a metà. `C-u C-SPC` è un caso speciale che corrisponde a
pop-mark. Solo la mappatura Emacs assegna `C-u`.

Alcune parti di Emacs sono rimaste fuori dalla trasposizione:

- Un conteggio `C-u` ripete il comando successivo. Non è un vero argomento numerico, quindi
  un conteggio negativo non inverte un movimento.
- I registri contengono solo testo e posizioni: non ci sono registri di numeri, di rettangoli o
  di configurazioni di finestre.
- Il mark ring è per buffer; non c'è un mark ring globale tra i buffer.
- Non c'è dabbrev. `M-/` apre invece il completamento, come `C-M-i`.

## Manipolazione delle stringhe

Converti lo **stile del nome** della selezione o dell'identificatore al cursore
(camelCase, PascalCase, snake_case, SCREAMING_SNAKE_CASE, kebab-case, dot.case),
con un *Cicla lo stile del nome* che fa passare un token attraverso gli stili a ogni pressione
(`edit.case.cycle`) e un *Inverti maiuscole/minuscole* (`edit.case.swap`). Le trasformazioni
di righe intere agiscono sulla selezione o sull'intero file: ordinamento crescente/decrescente
(attento ai numeri, senza distinguere maiuscole e minuscole), ordinamento per lunghezza, inversione, mescolamento, rimozione
delle righe duplicate o vuote, e rimozione degli spazi finali. Ciascuna è un comando della
palette, oppure raggiungile tutte da un unico selettore filtrabile, *Modifica: Manipolazione
stringhe…* (`C-c x`).

Accanto a questi ci sono altri due ordinamenti: *Ordina righe (maiuscole/minuscole)*
(`edit.sortLinesCaseSensitive`) usa il semplice ordine dei caratteri, quindi le maiuscole vengono
prima delle minuscole e le cifre si confrontano una per una, e *Ordina righe, uniche*
(`edit.sortLinesUnique`) ordina in ordine naturale e conserva una sola copia di ogni riga.

*Mantieni righe corrispondenti…* (`edit.keepLines`) e *Rimuovi righe corrispondenti…*
(`edit.removeLines`) chiedono un'espressione regolare e mantengono, o rimuovono, le righe
che vi corrispondono, nelle righe della selezione o nell'intero file, come keep-lines e
flush-lines di Emacs.

*Incrementa numero* (`edit.incrementNumber`, `C-c =`) e *Decrementa numero*
(`edit.decrementNumber`, `C-c -`) cambiano il numero a ogni cursore, o il successivo
sulla sua riga; con una selezione, il primo numero al suo interno. Riconoscono i
negativi (`x = -1`, mentre `a-1` è una sottrazione), mantengono gli zeri iniziali (`007`
diventa `008`), mantengono maiuscole e larghezza di un numero esadecimale (`0x0f` diventa
`0x10`), e gestiscono numeri di qualsiasi dimensione. `C-u 10 C-c =` procede di dieci in dieci. Le mappature
grafiche li lasciano alla palette.

I comandi di **codifica e decodifica** riscrivono il testo selezionato, in ogni selezione
insieme, come un solo passo di annullamento. Richiedono una selezione. Se una decodifica non riesce a leggere anche solo
una delle selezioni, non cambia nulla da nessuna parte e la riga di stato lo dice.

| Codifica / decodifica | Comandi | Cosa fa |
| --- | --- | --- |
| Base64 | `edit.encode.base64` / `edit.decode.base64` | I byte UTF-8 del testo in Base64; la decodifica accetta l'alfabeto standard e quello sicuro per gli URL e ignora gli spazi |
| URL | `edit.encode.url` / `edit.decode.url` | Codifica percentuale, con gli spazi come `%20`; la decodifica legge anche `+` come spazio |
| Stringa JSON | `edit.escape.json` / `edit.unescape.json` | Escape per l'uso dentro una stringa JSON, senza aggiungere le virgolette |
| HTML | `edit.escape.html` / `edit.unescape.html` | Esegue l'escape di `&`, `<`, `>`, `"` e `'`; la rimozione dell'escape conosce le entità con nome comuni e ogni entità numerica, e lascia stare quelle sconosciute |
| Unicode | `edit.escape.unicode` / `edit.unescape.unicode` | Ogni carattere non ASCII come escape `\uXXXX`, e viceversa |

## Visualizzatore esadecimale

Aprire un file **binario** (un eseguibile, un archivio, un `.class` e così via) mostra un
dump `offset | hex | ASCII` in sola lettura invece di testo incomprensibile. PDF e immagini
sono l'eccezione: si aprono nei loro visualizzatori di pagine e di immagini. I binari
vengono rilevati in base al contenuto, e i file grandi mostrano la loro prima porzione con una
nota di troncamento. *Vista: Apri come esadecimale* (`view.openAsHex`) forza l'apertura dei byte di qualsiasi file
in esadecimale, e *Vista: Apri come testo* torna indietro.

Il menu del clic destro del dump ha **Copia** e **Seleziona tutto**, e Modifica → Copia e
Seleziona tutto, con i loro tasti, agiscono su di esso mentre ha la tastiera. La sua scheda è una
scheda come le altre: ha il menu completo delle schede, può essere fissata, e **Riapri scheda
chiusa** la riporta in esadecimale.

![sample.bin aperto in sola lettura nel visualizzatore esadecimale: una colonna di offset, sedici byte per riga in esadecimale e i caratteri stampabili a destra](/screenshots/docs/hex-viewer.png "Un file binario si apre come dump di offset, esadecimale e ASCII.")

## Sola lettura e Modalità Visualizzazione

Rendi un buffer di sola lettura con `C-x C-q` così non può essere modificato per sbaglio.
La digitazione e i comandi di modifica sono bloccati, mentre evidenziazione, piegatura, ricerca e
copia continuano a funzionare. Un file non scrivibile sul disco si apre automaticamente in sola lettura,
e non viene mai sostituito in silenzio: Salva chiede prima conferma (una volta per file),
e il salvataggio automatico segnala che non può scrivere. Una **fascia della Modalità Visualizzazione** in stile Word si aggancia sopra l'editor con
un pulsante *Attiva modifica* quando il file è scrivibile, e in sola lettura,
**Spazio** scorre di una pagina in basso e **Backspace** di una pagina in alto come in un pager.

Alcuni file sono lenti o rischiosi da modificare, quindi la prima volta che una scheda ne carica uno
si apre in Modalità Visualizzazione, e la fascia dice perché:

- **Un file di 200.000 righe o più**, o di 16 MB o più. Si apre in
  [modalità file di grandi dimensioni](/docs/troubleshooting#performance), che non conserva l'annullamento.
- **Un file con una riga di un milione di caratteri o più** (1.048.576). Una riga così
  è troppo larga per essere disposta rapidamente, quindi anche questo file si apre senza annullamento.
- **Codice minificato o generato**: un file di almeno 100.000 caratteri le cui
  righe hanno in media 500 caratteri o più, come `dist/bundle.min.js`. Mantiene
  l'annullamento. Markdown, Typst, testo semplice, log, CSV e TSV, Markwhen e diff non
  contano mai come minificati, perché le loro righe lunghe sono paragrafi o record.

**Attiva modifica** rende il file modificabile, e ricaricarlo non lo riporta
in Modalità Visualizzazione. Finché un file modificabile non ha annullamento, la barra di stato mostra
**Modificabile, senza annulla**; il suo suggerimento dice perché, e un clic rende il file
di nuovo di sola lettura. Vedi [File senza annullamento](/docs/undo-history#files-without-undo)
per come lì le modifiche in blocco restano al sicuro.

![Un file di testo in sola lettura sul disco, aperto con la fascia della Modalità Visualizzazione sopra: Questo file è aperto in sola visualizzazione, Spazio scorre in basso, Backspace scorre in alto, e Sola lettura su disco (nessun permesso di scrittura) a destra; la barra di stato mostra Sola lettura](/screenshots/docs/view-mode.png "Un file senza permesso di scrittura si apre in Modalità Visualizzazione, e la fascia dice perché.")

Per i file locali esistenti, Salva scrive una sostituzione preparata a parte e la mette
al suo posto solo quando il nuovo contenuto completo è pronto. Se Editora non riesce a creare un
file di preparazione sicuro, Salva non riesce senza toccare i byte esistenti. Un file
con hard link, o uno di proprietà di un altro utente, viene invece scritto sul posto, così
ogni nome del file riceve il nuovo contenuto e la sua proprietà viene conservata.

Un file di cui Editora non riesce a rilevare la codifica, come un file Shift_JIS o GBK,
si apre senza perdere un byte, con la sua codifica nel colore di avviso; vedi
[Codifiche dei file](/docs/workspace#file-encodings).

## Spazi e righello delle colonne

La sezione **Visualizzazione** di Impostazioni → Editor attiva o disattiva i marcatori degli spazi, i
righelli, le guide di rientro, la minimappa e i numeri di riga. Questi vengono disegnati come
sovrapposizioni leggere solo per le righe visibili, quindi restano economici sui
file grandi. Le altre sezioni della pagina sono **Modifica** (cursori multipli, rinomina e
chiusura automatica dei tag, [controlli del markup HTML](/docs/html#markup-checks),
riempimento automatico, l'indice dei simboli del progetto),
**Appunti**, **Indentazione**, **Salvataggio** (salvataggio automatico, salvataggio come amministratore),
**Prestazioni**, **Log**, **CSV**, **Anteprime dei file** ed **Esportazione e stampa**.
Mentre la modalità UI semplice è attiva, la sezione Visualizzazione dice che i numeri di riga, la
minimappa e le guide di rientro restano nascosti qualunque cosa dicano i loro interruttori.

I **righelli** sono linee verticali a colonne scelte, 80 per impostazione predefinita. In Impostazioni →
Editor, **Righelli** accetta un elenco (`80, 120`; vuoto per nessuno) e **Righelli per
linguaggio** accetta elenchi che lo sostituiscono per un tipo di file
(`java: 100; python: 79, 88`; un tipo di file senza nulla dopo i due punti non ha righelli). I nomi sono i
tipi di file dell'elenco **Tipi di file** della pagina Ortografia (`java`, `python`,
`shell`…), con maiuscole o minuscole qualsiasi; vengono salvati in minuscolo. Un testo che non può
essere letto, come una colonna oltre 1000 o un nome che nessun tipo di file ha, rende il campo
rosso con il motivo nel suo suggerimento, e nulla viene salvato finché non lo correggi. Entrambe
le righe sono in grigio mentre **Mostra righelli** è disattivato. Dalla palette,
*Editor: Imposta righelli…* (`editor.setRulers`) imposta l'elenco globale e *Editor: Imposta
righelli per questo linguaggio…* (`editor.setLanguageRulers`) imposta il linguaggio del file
corrente, dove una risposta vuota torna ai righelli globali. Un
`.editorconfig` può spostare il primo righello o nasconderli tutti; vedi
[Righelli e max_line_length](/docs/editorconfig#rulers-and-max_line_length).
*Vista: Attiva/disattiva righelli* (`view.toggleColumnRuler`) li mostra o li nasconde.

Le **guide di rientro** sono linee verticali tenui a ogni livello di indentazione, proseguite
attraverso le righe vuote e saltate sulle righe piegate, in un colore che segue il
tema. Ogni guida sta sulla colonna in cui inizia il testo del suo livello, misurata
dal testo così com'è disposto: segue il testo quando i numeri di riga diventano
più larghi o vengono disattivati e quando cambia il carattere, e cade sulle tabulazioni
di un file indentato con tabulazioni e sugli spazi di un carattere proporzionale. Quando scorri
lateralmente, una guida la cui colonna è passata sotto i numeri di riga viene nascosta. Sono
attive per impostazione predefinita; disattivale in Impostazioni → Editor o con *Vista: Attiva/disattiva
guide di rientro* (`view.toggleIndentGuides`). Sono nascoste in modalità Zen, in UI
semplice e in modalità file di grandi dimensioni.

### A capo automatico

L'a capo automatico si imposta per tipo di file. Markdown e testo semplice mandano a capo le righe lunghe alla
larghezza dell'editor per impostazione predefinita, perché le loro righe sono paragrafi; il codice no,
e scorre invece lateralmente. Ciascuno ha la propria riga in **Impostazioni → Editor →
Visualizzazione**:

| Riga delle impostazioni | Si applica a | Predefinito |
| --- | --- | --- |
| A capo automatico nel codice | Ogni linguaggio tranne Markdown e testo semplice | Disattivato |
| A capo automatico in Markdown e testo semplice | Markdown e testo semplice | Attivato |

*Vista: Attiva/disattiva a capo automatico* (`view.toggleWordWrap`, nessun tasto predefinito) inverte la riga
che governa il file in primo piano, e la barra di stato dice quale ha cambiato.

Un buffer che riceve una riga di 10.000 caratteri o più, o una sequenza di 2.000
caratteri senza spazi (un file minificato, un URI `data:` incollato), resta
senza a capo, perché mandare a capo un testo del genere è molto lento. *Vista: Attiva/disattiva a capo automatico*
manda comunque a capo quel buffer.
