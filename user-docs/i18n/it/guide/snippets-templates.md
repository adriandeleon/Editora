---
title: Snippet e modelli
description: "Espandi il codice ripetitivo con snippet a tab stop, e crea nuovi file a partire da modelli."
source: 8aca0b1f1e29
---

Editora ha due modi collegati per smettere di riscrivere codice ripetitivo: gli **snippet** per
le espansioni in linea, e i **modelli di file** per interi file nuovi. I due hanno
sintassi diverse: il corpo di uno snippet usa la sintassi a tab stop di VS Code / TextMate,
e il corpo di un modello è un file con segnaposto `${variable}` con nome.

## Snippet

Digita un trigger e premi **Tab**, oppure scegli dall'elenco **Snippet: Inserisci…**
(`C-c i`). Una volta espanso:

- I segnaposto sono preselezionati, così puoi scriverci sopra.
- **Tab** / **Shift-Tab** passano da un campo all'altro, e i campi speculari si aggiornano dal vivo.
- Un campo a scelta mostra un menu a discesa.
- `$0` è dove arriva il cursore quando hai finito.
- Ogni campo è contornato, i campi speculari sono sottolineati, e la posizione finale del cursore
  è segnata. La barra di stato mostra dove ti trovi, come in **Snippet 2/3**.
- **Esc**, un clic su quel segmento della barra di stato, o **Snippet: Abbandona i tab stop**
  (`snippets.endSession`) lascia i campi e mantiene il testo. Spostare il cursore
  fuori dai campi fa lo stesso, così Tab torna a indentare.

I corpi usano la sintassi standard: `$1`, `${1:default}`, campi speculari (un numero
ripetuto), scelte `${1|a,b|}` e [variabili](#snippet-variables). Gli snippet sono forniti
per 35 linguaggi, più un insieme globale che vale per ogni file. L'insieme
TypeScript vale anche per i file JSX e TSX.

![Il selettore Inserisci snippet su un file Java: ogni trigger (main, psvm, cmain, class, interface, record, enum, sealed, package, import, ctor, method) con la sua descrizione e un'anteprima del suo corpo](/screenshots/docs/snippet-picker.png "Snippet: Inserisci… elenca gli snippet per il linguaggio del file, ciascuno con il suo trigger e un'anteprima.")

### Espandere con Tab

Un trigger può essere una parola (`fori`), un token con punteggiatura (`#include`), o fino a
tre parole (`else if`). Tab non espande un trigger dentro un commento o una
stringa, né in un file CSV/TSV; lì indenta come al solito. Un nome digitato subito
dopo un `.` è un membro, non un trigger, quindi Tab dopo `self.property`,
`re.match` o `os.s` non espande mai uno snippet, in nessun linguaggio.

In Markdown e nel testo semplice, dove trigger come `code`, `link`, `bold` o
`note` sono anche parole comuni, Tab sta attento a non espanderne uno nel mezzo
di una frase:

- Uno snippet che forma un blocco a sé (un titolo, una citazione o un avviso, un elenco,
  una tabella, un blocco delimitato, o qualsiasi cosa su più righe) si espande solo quando il suo
  trigger inizia la riga, dopo l'eventuale indentazione o i segni di citazione `>`.
- Un trigger fatto solo di lettere si espande solo quando è da solo sulla sua riga.
  Uno con cifre o punteggiatura (`h2`, `;sig`), o uno attaccato al
  carattere che lo precede (`(code`), si espande ovunque.

Il popup di completamento offre comunque lo snippet a metà frase, così puoi sceglierlo
lì.

Un trigger digitato per intero passa davanti agli altri completamenti. In Markdown e
nel testo semplice, nessun suggerimento in linea del dizionario o dell'IA viene mostrato sopra di esso, quindi Tab
espande lo snippet. Con un language server, lo snippet del trigger è la prima riga,
evidenziata, dell'elenco di completamento, quindi Tab o Enter lo prendono.

Gli snippet integrati `date` e `time` sono parole comuni, quindi Tab da solo li
lascia stare. Sono offerti nel popup di completamento e nell'elenco **Snippet: Inserisci…**,
e in Markdown e nel testo semplice come suggerimento in linea alla fine di una
riga (`date → Current date (YYYY-MM-DD)`), che Tab accetta.

### Snippet della shell

Gli snippet della shell integrati seguono lo script in cui si espandono. In uno script la cui
riga `#!` nomina una shell POSIX senza il `[[ ]]` di bash (`sh`, `dash`, `ash` o
`posh`), `if`, `elif`, `while` e `until` scrivono il loro test come `[ condition ]`
invece di `[[ condition ]]`. Senza riga `#!` uno script è trattato come bash.

I trigger comprendono `if`, `elif` (anche `elseif`), `else`, `for_in`, `for_i`,
`while`, `until`, `case`, `function`, `arith` (anche `expr`, per `$(( … ))`),
`echo`, `read` e `break`. Lo snippet `case` mette ogni `;;` al livello del
corpo della sua voce, nel modo in cui l'editor ne indenta uno che digiti.

Diversi di questi trigger sono anche parole chiave della shell. Così in uno script della shell,
**Enter** su una riga di completamento che ripete soltanto la parola appena digitata chiude
il popup e inizia una nuova riga: digitare `else`, fare una pausa, poi premere Enter
dà una nuova riga, non lo snippet `else`. **Tab** lo espande comunque, ed Enter
prende comunque una riga più lunga come `elseif`.

**Impostazioni → Snippet → Espandi gli snippet con Tab** (attiva per impostazione predefinita, anche **Vista:
Attiva/disattiva espansione degli snippet con Tab**, `view.toggleSnippetTabExpansion`) disattiva del tutto
l'espansione con Tab. Gli snippet arrivano allora solo dal popup di completamento e da
**Snippet: Inserisci…**.

### Snippet Python

Gli snippet Python integrati coprono le istruzioni comuni: `def` e `defs` (un
metodo con `self`), `deft` e `defst` (con un tipo di ritorno), `class`, `classd`
(con una classe base) e `classi` (con una docstring e un `__init__`), `if`,
`elif`, `else`, `ifelse`, `ifmain` (la guardia `if __name__ == "__main__":`),
`for`, `forr` (su un `range`), `while`, `with`, `try`, `trya`, `tryf` e
`tryef` (con i blocchi `else` e `finally`), `except`, `exceptas`, `match`,
`case`, `casew` (il jolly `case _:`), `lambda`, `property`, `import` e
`fromim`. I corpi di `except` rilanciano con un `raise` semplice, che mantiene il
traceback originale. `#env` scrive una riga `#!/usr/bin/env python3`, e `#cell`
e `#mark` scrivono marcatori di cella `# %%`.

Alcuni scrivono un pezzo di riga: `self` scrive `self.`, `dunder` un
nome in stile `__init__` con il nome selezionato, `doc` una docstring le cui virgolette
di chiusura stanno sulla riga successiva e `##` una su una sola riga, e `#ignore` un commento `# pyright: ignore[]`
con il cursore tra le parentesi quadre. Nessun trigger Python è un singolo carattere, quindi
Tab dopo una `s` o un `#` isolati indenta.

Diversi di questi prendono il nome da una parola chiave (`try`, `if`, `for`). Quando il
popup elenca uno snippet che ripete soltanto la parola che hai digitato, Enter termina la riga
come al solito; premi Tab per espandere lo snippet.

### Snippet Java

Gli snippet Java integrati coprono:

- **Dichiarazioni:** `class`, `interface`, `record` ed `enum` con il nome del
  file, `sealed` (un'interfaccia sealed con due implementazioni record),
  `package` (il pacchetto della cartella sotto `src/main/java` o
  `src/test/java`), `import`, `ctor` (un costruttore per la classe del file),
  `main` (anche `psvm`) e `cmain` (il `void main()` di un file sorgente
  compatto).
- **Metodi e campi:** `method`, `static_method` e `field` (ciascuno con una
  scelta del modificatore di accesso), `private_method`, `public_method`,
  `protected_method`, `private_static_method`, `public_static_method`,
  `private_field`, `protected_field`, `public_field`, `const` (anche `psf`, una
  costante `static final`) e `new`.
- **Output e logging:** `sysout` (anche `sout`), `soutv` (un valore con il suo
  nome), `souf` (anche `printf`), `syserr` (anche `serr`), `ioprintln` (anche
  `iop`) e `ioreadln` per la classe IO di JDK 25, `logger` (un campo `System.Logger`,
  senza dipendenze) e `slf4j` (un campo logger SLF4J con i suoi
  import).
- **Istruzioni:** `if`, `ifelse`, `ifnull` (anche `ifn`), `ifnotnull` (anche
  `inn`), `instanceof` (anche `inst`, con una variabile di pattern), `switch` (con
  case a freccia), `switchexpr` (anche `sw`), `fori`, `forr` (all'indietro),
  `foreach` (anche `iter`), `formap` (sulle voci di una mappa), `while`,
  `dowhile`, `try_catch`, `try_finally`, `try_resources` (anche `twr`), `throw`
  (anche `thr`) e `synchronized`.
- **Espressioni e thread:** `lambda`, `stream` (una pipeline filter, map e
  toList), `textblock` (anche `tb`), `vthread` (avvia un thread virtuale) e
  `vexecutor` (un executor con un thread virtuale per attività, chiuso alla fine).
- **JUnit 5:** `test`, `ptest` (un test parametrizzato), `beforeeach`,
  `aftereach` e `assertthrows`.

**Racchiudi in.** Seleziona righe intere e scegli `if`, `ifelse`, `ifnull`,
`ifnotnull`, `fori`, `forr`, `foreach`, `while`, `dowhile`, `try_catch`,
`try_finally`, `try_resources` o `synchronized`, e le righe diventano il
corpo del blocco, reindentate per adattarsi. **Codice ▸ Racchiudi in…**
(`snippets.surround`; Ctrl+Alt+T, ⌥⌘T su macOS, nella mappatura IntelliJ) elenca
solo gli snippet che racchiudono una selezione; senza selezione racchiude la
riga corrente, e una selezione su più righe racchiude le righe intere che
tocca. Esc ti restituisce il cursore e la selezione che avevi. **Snippet: Inserisci…**
(Ctrl+J, ⌘J su macOS, nella mappatura IntelliJ) offre gli stessi snippet tra tutti
gli altri, e senza selezione si espandono come al solito. Qualsiasi snippet che
usa `$TM_SELECTED_TEXT` racchiude una selezione allo stesso modo: il valore di una variabile
su più righe prende l'indentazione della riga in cui si trova.

Il language server Java offre modelli propri con alcuni degli stessi
nomi (`sysout`, `fori`, `try_catch` e altri). Un modello del server con il nome di
uno dei tuoi snippet, integrato o tuo, viene escluso dall'elenco di completamento,
così il popup mostra una sola riga per il trigger: lo snippet che Tab espande.

### Snippet HTML

Gli snippet HTML coprono gli elementi per nome (`div`, `ul`, `table`, `form`,
`video` e gli altri), più `div.`, `div#` e `div.#` (e lo stesso per `p`,
`ul` e `ol`) per un elemento con una classe, un id o entrambi.

- `!` e `html5` inseriscono una pagina intera. Il primo campo è il valore di `lang`
  (`en`), e il cursore finisce nel `<body>`. `html5` collega anche un foglio di stile.
- `doctype` inserisce `<!DOCTYPE html>`, e `link` un collegamento a un foglio di stile
  (`<link rel="stylesheet" href="">`).
- Gli elementi obsoleti (`big`, `command`, `keygen`, `menuitem`) non sono offerti.

In una pagina HTML, gli snippet offerti seguono il punto in cui stai scrivendo: snippet CSS
dentro uno `<style>`, snippet JavaScript dentro uno `<script>`, e nessuno
dentro un tag, quindi `col` in un foglio di stile offre `color` anziché `<col>`.
Il punto in cui ti trovi viene letto risalendo fino al tag di apertura `<script>` o `<style>`, fino a
100.000 caratteri indietro, così anche uno script in linea lungo conta. I modelli HTML
(Jinja, Twig, ERB…) e i file Handlebars ricevono gli snippet HTML. Dove nessuno
snippet corrisponde, Tab espande un'[abbreviazione Emmet](/docs/html#emmet).

### Snippet XML

I 25 snippet XML coprono:

- **Markup:** `?xml` (la dichiarazione XML), `tag` (un elemento il cui nome è
  rispecchiato nel tag di chiusura), `tagc` (autochiudente), `taga` (con un attributo),
  `tagb` (il suo contenuto su righe proprie indentate), `attr`, `comment`, `cdata` e
  `pi` (un'istruzione di elaborazione).
- **Collegare una grammatica:** `xsi` (un XSD senza namespace di destinazione), `xsins` (un
  XSD con un namespace di destinazione), `xml-model` (uno schema RELAX NG o altro) e
  `doctype` (una DTD esterna).
- **XSD:** `xsschema`, `xselement`, `xscomplex` (un elemento con un tipo complesso
  e una sequenza), `xsattribute` e `xssimple` (un tipo semplice ristretto a
  un'enumerazione).
- **XSLT:** `xslstylesheet`, `xsltemplate`, `xslvalue`, `xslforeach`, `xslif`,
  `xslchoose` e `xslapply`.

`tag`, `taga`, `tagb`, `comment`, `cdata`, `xscomplex`, `xsltemplate`,
`xslforeach`, `xslif` e `xslchoose` racchiudono la selezione, quindi **Racchiudi in**
funziona in XML: seleziona alcune righe e racchiudile in un elemento, un commento, CDATA o
un blocco XSLT.

### Snippet per i pom di Maven

Un `pom.xml` (o qualsiasi file che
[ha l'anteprima come pom](/docs/previews#maven-poms)) riceve snippet propri oltre a
quelli XML: `dep` (una dipendenza con gruppo, artefatto e versione), `depm` (una
dipendenza senza versione, gestita da un parent o da un BOM), `dept` (una
dipendenza con scope di test), `bom` (un import di BOM per `<dependencyManagement>`),
`plugin` (un plugin con un blocco `<configuration>`), `exec` (un `<execution>`
che lega un goal a una fase), `profile` (un profilo attivato da una proprietà),
`prop` (una voce `<properties>` il cui nome è rispecchiato nel tag di chiusura),
`module` e `repo`. Stanno in `maven-pom.json`, quindi i tuoi vanno in
`snippets/maven-pom.json`.

### Variabili degli snippet

Una variabile si scrive `$NAME` o `${NAME}`, e `${NAME:default}` fornisce un
valore per quando è vuota. Un `$name` che Editora non conosce resta nel testo così come è
stato digitato.

| Variabili | Valore |
| --- | --- |
| `TM_FILENAME`, `TM_FILENAME_BASE`, `TM_DIRECTORY`, `TM_FILEPATH` | Il nome del file, il nome senza estensione, la cartella e il percorso completo |
| `RELATIVE_FILEPATH` | Il percorso del file relativo al progetto |
| `WORKSPACE_NAME`, `WORKSPACE_FOLDER` | Il nome e la cartella del progetto aperto nella finestra dello snippet (vuoti senza progetto, e in un buffer senza titolo) |
| `TM_SELECTED_TEXT`, `SELECTION` | La selezione al momento dell'inserimento dello snippet |
| `TM_CURRENT_LINE`, `TM_CURRENT_WORD` | La riga e la parola sotto il cursore |
| `TM_LINE_INDEX`, `TM_LINE_NUMBER` | La riga del cursore, contata da 0 e da 1 |
| `CLIPBOARD` | Il testo degli appunti |
| `CURRENT_YEAR`, `CURRENT_YEAR_SHORT`, `CURRENT_MONTH`, `CURRENT_MONTH_NAME`, `CURRENT_MONTH_NAME_SHORT`, `CURRENT_DATE`, `CURRENT_DAY_NAME`, `CURRENT_DAY_NAME_SHORT` | Parti della data di oggi |
| `CURRENT_HOUR`, `CURRENT_MINUTE`, `CURRENT_SECOND`, `CURRENT_SECONDS_UNIX`, `CURRENT_TIMEZONE_OFFSET` | Parti dell'ora attuale |
| `UUID`, `RANDOM`, `RANDOM_HEX` | Un UUID casuale, sei cifre casuali, sei cifre esadecimali casuali |
| `LINE_COMMENT`, `BLOCK_COMMENT_START`, `BLOCK_COMMENT_END` | I marcatori di commento del linguaggio del file |

### I tuoi snippet

Gli snippet utente stanno nella tua cartella di configurazione sotto `snippets/<language>.json` (o
`global.json`). Gli snippet vengono uniti per nome nell'ordine integrati, plugin, utente,
così un tuo snippet sostituisce uno integrato o di un plugin con lo stesso nome. Quando due
snippet condividono un trigger, entrambi restano nel popup di completamento e nel selettore, e
Tab espande il tuo prima di quello di un plugin o di uno integrato. Tre comandi li
gestiscono:

- **Snippet: Gestisci…** apre **Impostazioni → Snippet**, dove li aggiungi, modifichi e
  rimuovi senza toccare il JSON. L'elenco ha un filtro e una colonna dei
  trigger, e il selettore **Linguaggio** elenca ogni linguaggio che Editora conosce, così
  puoi creare snippet per un linguaggio che non ne ha ancora.
- **Snippet: Modifica snippet utente…** apre il file per il linguaggio corrente. Si
  ricarica quando salvi.
- **Snippet: Ricarica snippet** recepisce le modifiche senza riavviare.

La pagina Snippet non ha un pulsante Salva. Una modifica si applica quando premi Enter,
quando lasci il campo, o un attimo dopo che smetti di scrivere. Un nuovo **Nome**
si applica solo con Enter o quando lasci quel campo, così un nome scritto a metà non
rinomina mai lo snippet. **Rimuovi** chiede prima di eliminare uno dei tuoi snippet. Un
trigger non può contenere uno spazio, perché Tab non potrebbe mai espanderlo: il
campo **Trigger** diventa rosso e dice perché, e nulla viene salvato finché non lo
correggi.

Una modifica nella pagina Snippet riscrive l'intero file del linguaggio come JSON semplice,
quindi gli eventuali commenti al suo interno vanno persi. Quando il file ha commenti, Editora chiede prima
della prima modifica; **No** non scrive nulla e lascia il file com'era. Per conservare
i tuoi commenti, modifica invece il file con **Snippet: Modifica snippet utente…**.

Il formato è il JSON degli snippet di VS Code, e il lettore è tollerante con i file
reali. Uno snippet può avere più trigger: un array `prefix` nel
JSON, o un elenco separato da virgole nel campo **Trigger** nelle Impostazioni. Un campo `scope`
(un elenco separato da virgole di id di linguaggio) limita uno snippet a quei
linguaggi. Un file con un errore viene segnalato con il suo nome, il motivo e la
riga, e viene saltata solo la voce errata.

Un file di snippet scritto da Editora contiene `"schemaVersion": 1`, che indica in quale
formato è. Un file senza viene caricato come prima e riceve il marcatore la volta successiva
che Editora lo salva. Un file di snippet scritto da un Editora più recente in un formato più nuovo
non viene caricato: resta esattamente com'è, se ne conserva una copia accanto
(`java.json.v2.bak`, per esempio), il salvataggio al suo interno viene rifiutato, e la
[Sincronizzazione impostazioni](/docs/settings-sync) non lo unisce.

### Modificare o disattivare uno snippet integrato

Gli snippet integrati compaiono in **Impostazioni → Snippet** accanto ai tuoi. Modificarne uno
salva una tua versione con lo stesso nome, che sostituisce lo snippet integrato
con tutti i suoi trigger; **Rimuovi** riporta quello integrato. **Disattiva**
spegne uno snippet senza eliminare nulla, e **Attiva** lo ripristina. Nel
JSON, uno snippet integrato disattivato è una voce con il nome di quello snippet e
`"disabled": true`.

## Modelli di file

**Nuovo file da modello** (`C-c C-n`, anche un pulsante della barra degli strumenti) crea un file,
o un intero insieme di file, a partire da un modello riutilizzabile. Un selettore sceglie il
modello e mostra da dove viene ciascuno (integrato, tuo o di un plugin), poi
una piccola procedura guidata chiede le variabili che dichiara e che Editora non può compilare
da solo.

![Il selettore Nuovo file da modello: Java Class, Java Compact Source, HTML Page, Markdown Document, Python Script, Node.js Script, Shell Script, Zsh Script, JUnit 5 Test e altri, ciascuno contrassegnato Integrato con una descrizione](/screenshots/docs/template-picker.png "Nuovo file da modello mostra da dove viene ogni modello e cosa crea.")

Editora fornisce 37 modelli:

- **Codice:** una classe Java, un file sorgente compatto Java, un test JUnit 5, uno
  script Java con shebang (un file senza estensione che il launcher `java` esegue direttamente), un
  `pom.xml` di Maven (sul modello di quickstart: Java 21, JUnit 5 tramite il suo BOM,
  Surefire 3), uno script Python, un modulo di test pytest, uno script Node.js, script shell
  e Zsh, una pagina HTML (**HTML Page**), e una pagina HTML con un
  foglio di stile collegato (**HTML Page + CSS**), entrambe con `<!DOCTYPE html>`,
  `UTF-8` e il meta viewport.
- **XML:** un XML Schema (XSD) con un namespace di destinazione e un elemento, un foglio di stile
  XSLT con il template identità, e un documento XML legato a uno schema
  (`xsi:noNamespaceSchemaLocation`), così il
  [server XML](/docs/xml#language-server) lo convalida e lo completa fin dall'inizio.
- **File che Editora mostra in anteprima o esegue:** un documento Markdown, un documento Typst
  (da solo, o con l'impostazione della pagina in un `template.typ` riutilizzabile), un diagramma
  Mermaid, una timeline Markwhen, e richieste HTTP con controlli `@assert` e `@capture`
  più file di ambiente dev e prod.
- **Scrittura:** un README, un changelog nel formato Keep a Changelog, un
  architecture decision record, un articolo di blog con front matter YAML, e note di
  riunione.
- **File di progetto:** la licenza MIT (con l'anno corrente e il tuo nome di autore) e
  la licenza Apache 2.0, file `.gitignore` per Java, Python e Node, un
  `.editorconfig`, modelli di issue e pull request di GitHub, e un Dockerfile
  Java multi-stage, da solo o con un `compose.yaml` e un `.dockerignore`.
- **Progetti:** un progetto Python e un progetto Node.js TypeScript (che installa
  TypeScript 5.9; vedi [perché](/docs/javascript-typescript#language-server)). Il
  `npm start` del progetto TypeScript esegue `tsx src/index.ts`, e il suo `npm test`
  esegue `node --import tsx --test` sui file `src/**/*.test.ts`; `tsx`,
  `typescript` e `@types/node` sono le sue dipendenze di sviluppo, e `npm run build` compila in
  `dist/` con `tsc`.

Ogni campo che la procedura guidata mostra parte già compilato, quindi premere **Crea** senza
cambiare nulla dà un file funzionante.

### Sintassi dei modelli

Il corpo di un modello è un file, non uno snippet. Esattamente tre forme sono speciali, in un
corpo, in un nome di file o in un percorso:

| Forma | Significato |
| --- | --- |
| `${variable}` | Una variabile: una predefinita, o una che la procedura guidata chiede |
| `${variable:default}` | La stessa, con il valore usato quando nulla ne fornisce uno. La procedura guidata lo precompila. |
| `${cursor}` | Dove arriva il cursore quando il file si apre. Viene rimosso dal testo. |

Tutto il resto viene scritto così com'è: `$1`, `$HOME`, `$@`, `${arr[0]}`, `$(date)`
e le barre rovesciate sono letterali, quindi il contenuto shell e awk non ha bisogno di escape. Per
scrivere un `${name}` letterale, raddoppia il dollaro: `$${name}`.

Queste variabili vengono compilate per te anziché chieste: `${author}`,
`${projectName}`, `${packageName}`, `${packageDeclaration}`, `${fileName}`,
`${baseName}`, `${extension}`, `${date}`, `${year}` e `${time}`.
`${packageDeclaration}` è un'intera riga `package x.y;` seguita da una riga vuota,
o niente quando il file è fuori da un pacchetto. Le variabili degli snippet che iniziano
con `TM_` o `CURRENT_` funzionano anche nei modelli.

### La procedura guidata

La procedura guidata chiede ogni variabile che non è predefinita, più quelle predefinite che
non riesce a ricavare. Tra queste c'è il nome principale del modello (il nome della classe, il
nome base del file o il pacchetto) quando il nome del file ne dipende, e il
nome del progetto quando nessun progetto è aperto. I campi hanno etichette leggibili: un modello
può fornire le proprie, altrimenti un nome come `issueTitle` viene mostrato come *Issue
title*.

La procedura guidata ha un campo **Cartella** (con un pulsante Sfoglia…). Per un modello di
un solo file è facoltativo: lascialo vuoto per creare un buffer non salvato, o scegli una
cartella per scrivere il file su disco. Un modello di più file richiede una cartella.
Invocare **Nuovo → Da modello…** dal menu contestuale di una cartella del progetto
precompila quella cartella. I due flussi sono anche i comandi `template.new` e
`template.newInFolder`.

Prima di scrivere qualsiasi cosa, la procedura guidata elenca i file che esistono già nella
cartella. Restano come sono; premere di nuovo **Crea** crea solo quelli
mancanti. Un modello non sovrascrive mai un file. Alla fine, il file che
contiene `${cursor}` si apre con il cursore in quel punto.

I file creati terminano con un a capo e seguono il
[`.editorconfig`](/docs/editorconfig) del progetto: i suoi fine riga, e i suoi
`indent_style` e `indent_size`. I corpi dei modelli sono scritti con livelli di quattro
spazi, e ogni livello diventa una tabulazione o il numero di spazi configurato. Uno
script della shell è l'eccezione per i fine riga: viene sempre scritto con LF,
perché bash non può eseguire uno script con fine riga CRLF.

Il modello **Node.js Script** scrive un file `.js` con uno shebang `#!/usr/bin/env node`
e una `async function main(args)`. Un errore lanciato da `main` viene
stampato e imposta un codice di uscita diverso da zero. Si esegue dal suo ▶ nel margine (vedi
[Script Node.js](/docs/javascript-typescript#running)). **Nuovo ▸ Script ▸
Node.js** nel menu contestuale dell'albero del progetto crea lo stesso tipo di file
senza la procedura guidata.

Un file che inizia con `#!`, come gli script shell, Zsh e Node.js, viene
creato eseguibile su Linux e macOS. Su un file system senza quel permesso
(Windows, FAT, alcune unità di rete) la barra di stato lo dice: esegui lo script con
il suo interprete (`bash tool.sh`), e segnalo come eseguibile in Git con
`git update-index --chmod=+x tool.sh`.

### Pacchetti Java

Un modello Java creato in una cartella riceve il pacchetto di quella cartella. Editora
cerca una cartella `src/main/java` o `src/test/java` sopra il file, o un semplice
`src` direttamente sotto la radice del progetto, e ricava il pacchetto dal percorso sotto
di essa. La ricerca si ferma alla radice del progetto, e cartelle come
`src/main/resources` non sono radici dei sorgenti. Il modello Java Class scrive la
riga `package` corrispondente, o nessuna fuori da un pacchetto.

### I tuoi modelli

Metti i file JSON dei modelli nella tua cartella di configurazione sotto `templates/`. Il nome del file
senza `.json` è l'id del modello, e i modelli si sostituiscono l'un l'altro per id nell'
ordine integrati, plugin, utente. Il nome dell'autore usato da `${author}` viene da
**Impostazioni → Modelli → Autore** (per impostazione predefinita è il tuo utente del sistema operativo).

- **Modello: Gestisci…** apre **Impostazioni → Modelli** per aggiungere, modificare o rimuovere
  modelli di un solo file, compresi quelli forniti dai plugin. Modificare un modello integrato
  o di un plugin salva una copia nella tua cartella `templates/` che lo sostituisce;
  **Rimuovi** chiede prima, elimina la tua copia, e l'originale ritorna. Non c'è
  un pulsante Salva: una modifica si applica con Enter, quando lasci il campo, o un
  attimo dopo che smetti di scrivere. L'**Id** è il nome del file, quindi si applica solo
  con Enter o quando lo lasci, e un Id vuoto mantiene quello vecchio.
- **Modello: Modifica modelli utente…** (`template.editUser`) apre un elenco: scegli
  uno dei tuoi modelli da aprire come JSON, scegli **Nuovo modello…** per un file
  di partenza, o scegli **Personalizza** su un modello integrato o di un plugin per copiarlo nella
  tua cartella. I modelli di più file si modificano in questo modo.
- **Modello: Ricarica modelli** rilegge la cartella. Salvare un file di modello in
  Editora lo applica subito.

Un modello di un solo file ha questo aspetto:

```json
{
  "name": "Java Class",
  "description": "A public Java class with a main method",
  "language": "java",
  "fileName": "${className:Main}.java",
  "labels": { "className": "Class name" },
  "body": ["${packageDeclaration}public class ${className:Main} {", "    ${cursor}", "}"]
}
```

- `name` è obbligatorio. `body` è una stringa o un array di righe.
- `fileName` è il nome del file creato e può contenere variabili.
- `language` imposta la grammatica del file creato quando il suo nome da solo non
  ne seleziona una.
- `labels` associa una variabile all'etichetta mostrata dal suo campo nella procedura guidata.
- Un modello di più file ha `"files": [{ "path": "...", "body": "..." }]`
  al posto di `fileName` e `body`. I percorsi sono relativi alla cartella scelta, possono
  contenere variabili e non possono portare fuori da quella cartella.

Un file che non ha questa forma viene saltato. Il selettore e **Modello: Ricarica
modelli** indicano il file, il motivo e la riga di un errore di sintassi JSON.

Un modello che salvi contiene `"schemaVersion": 1`, che indica in quale formato è;
un modello senza viene caricato come prima. Un modello scritto da un Editora più recente
in un formato più nuovo non viene caricato: resta esattamente com'è, e se ne
conserva una copia accanto (`<id>.json.v2.bak`, per esempio).

### Avviare un progetto

**Nuovo progetto da modello** (`project.newFromTemplate`) usa un modello di più file per
avviare un progetto. Scegli il modello, poi inserisci un **Nome del progetto**
e una **Posizione**; la procedura guidata mostra la cartella che crea. Editora crea
`<location>/<name>`, ci scrive i file del modello, e apre la cartella come
progetto in una finestra propria sul file principale del modello. La posizione predefinita
è la cartella accanto al progetto attivo, o la tua cartella home. Una cartella che
esiste già e non è vuota viene rifiutata. Il nome che inserisci è
`${projectName}` e, in una forma valida per un pacchetto (`my-app` diventa `my_app`),
il valore predefinito di `${packageName}`.

Il modello **Python Project** scrive un layout `src`: `src/<package>/` con
`__init__.py` e `main.py`, un `tests/test_main.py` che si esegue con `unittest` o
pytest, un `pyproject.toml` con un comando da console per `main()` e le impostazioni di pytest
che trovano `src/`, un `.gitignore` e un README. I comandi del README
funzionano sul progetto appena creato: crea un ambiente virtuale con
`python3 -m venv .venv`, installaci il pacchetto con `pip install -e .`,
poi eseguilo con `python -m <package>.main` (o il comando installato) e testalo
con `python -m unittest discover -s tests` o `pytest`.

Il modello **Node.js TypeScript Project** scrive un modulo, un test `node:test`,
`package.json`, `tsconfig.json`, un `.gitignore` e un README. Ogni altro
modello di più file, compresi i tuoi, compare nello stesso selettore.

## Nuovi file per tipo

**File: Nuovo file di tipo…** (`file.newFileOfType`, anche **Nuovo** nel menu contestuale
dell'albero del progetto) crea un file vuoto o minimo di un tipo scelto
(una classe, interfaccia, record o enum Java, un file Markdown, uno script Python,
YAML e così via) nella cartella corrente. Chiede solo un nome.

- L'estensione del tipo viene aggiunta a meno che il nome non termini già con una nota, così
  `release-1.2` come file Markdown diventa `release-1.2.md`.
- Un tipo Java riceve la riga `package` della sua cartella, come descritto in
  [Pacchetti Java](#java-packages).
- Un file Shell inizia con `#!/usr/bin/env bash` e `set -euo pipefail`, e un
  file Zsh con `#!/usr/bin/env zsh`, `emulate -L zsh` e
  `setopt errexit nounset pipefail` (lo stesso preambolo del modello Zsh
  Script). Il cursore attende dopo una riga vuota. Entrambi sono creati eseguibili,
  e come i modelli seguono `.editorconfig`.
- Un file Python inizia come il modello Python Script: una riga
  `#!/usr/bin/env python3`, una docstring, una funzione `main()` e una
  guardia `if __name__ == "__main__":`, con il cursore in `main()`. Anche questo è creato
  eseguibile.
- **HTML** inizia con una pagina HTML5: il doctype, `lang="en"`, i meta charset
  e viewport, e un `<title>` con il nome che hai digitato, con il cursore
  nel `<body>`.
- **XML** inizia con una dichiarazione XML e un elemento `<root>`, con il cursore
  al suo interno. **XML Schema** (`.xsd`) inizia con un `xs:schema` e un
  elemento, **XSLT** (`.xsl`) con un foglio di stile che contiene il template identità,
  e **SVG** con un elemento `<svg>` e il suo `viewBox`.
- Un nome che non può funzionare viene rifiutato con il motivo: un nome riservato da Windows
  (`CON`, `NUL`, `COM1`), uno dei caratteri `< > : " | ? *`, un punto finale
  o uno spazio finale, o un nome che inizia con `~`. Per i tipi Java, viene rifiutato anche una parola chiave o un nome
  con un'altra estensione (`Foo.txt`).

## Sovrapposizione con il completamento automatico

Anche i prefissi degli snippet compaiono nel [completamento automatico](/docs/languages#autocomplete):
accettare uno snippet dal popup di completamento avvia una sessione completa di tab stop
anziché inserire testo semplice.
