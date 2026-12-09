---
title: Modificare il codice con un server
description: "Azioni sul codice, correzioni rapide, rinomina con anteprima, refactoring Java, formattazione, e le aree di compressione e di selezione del server."
source: b0415fdb00d6
---

Ciò che un [language server](/docs/lsp) aggiunge per modificare il codice.

## Modificare il codice

| Funzione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Azioni sul codice / correzioni rapide | `lsp.codeActions` | `C-c l a` | CUA, Sublime Text, VS Code: Ctrl+.; IntelliJ: Alt+Enter, Ctrl+. |
| Genera (Java) | `lsp.generate` | `C-c l g` | IntelliJ: Alt+Insert |
| Refactoring di questo (Java) | `lsp.refactorThis` | `C-c l t` | IntelliJ: Ctrl+Alt+Shift+T |
| Annulla l'ultimo refactoring | `lsp.undoRefactoring` | `C-c l u` | — |
| Rinomina simbolo | `lsp.rename` | `C-c l r` | CUA, Sublime Text, VS Code: F2; IntelliJ: Shift+F6 |
| Formatta documento (o la selezione) | `lsp.formatDocument` | `C-c l f` | CUA, Sublime Text, VS Code: Alt+Shift+F; IntelliJ: Ctrl+Alt+L |
| Organizza import | `lsp.organizeImports` | `C-c l o` | VS Code: Alt+Shift+O; IntelliJ: Ctrl+Alt+O |
| Pulisci file (Java) | `lsp.cleanUp` | (palette) | — |
| Completamento per tipo (Java) | `lsp.smartTypeCompletion` | (palette) | IntelliJ: Ctrl+Shift+Space |
| Copia nome completo | `lsp.copyQualifiedName` | (palette) | IntelliJ: Ctrl+Alt+Shift+C |
| Ricarica configurazione del progetto | `lsp.reloadProject` | (palette) | — |
| Reindenta durante la digitazione | `view.toggleOnTypeFormatting` | (palette) | — |
| Aggiungi gli import per il Java incollato | `view.togglePasteImports` | (palette) | — |
| Posizionamento intelligente del punto e virgola | `view.toggleSmartSemicolon` | (palette) | — |

Le **azioni sul codice** chiedono al server cosa può fare al cursore o sulla selezione: correzioni
rapide per la diagnostica lì presente, assistenze, e refactoring di estrazione e di inline.
L'elenco **si apre al cursore**, dove stai guardando, con prima le correzioni,
poi assistenze, refactoring e azioni sul sorgente, ogni riga etichettata **Correzione**,
**Assistenza**, **Refactoring** o **Genera** a parole, e un titolo che il server offre due volte elencato
una volta sola. Le correzioni per il problema di una riga vengono offerte da qualsiasi punto della riga, non
solo sulla sottolineatura ondulata. Digitare restringe l'elenco ai titoli che contengono ciò che scrivi
(Backspace lo allarga di nuovo) invece di modificare il codice dietro; i tasti freccia o
`C-n` / `C-p` spostano, Enter applica, Escape o `C-g` chiude. Ogni forma di azione è supportata, compreso un comando lato server le cui
modifiche
tornano tramite `workspace/applyEdit`. Una modifica al file aperto è un solo passo
di annullamento; una che cambia altri file viene applicata e salvata come un unico
[refactoring](/docs/java#java-refactorings-that-ask-a-question), annullato tutto insieme. `Ctrl-.` / `Cmd-.` è assegnato nelle mappature VS Code, CUA, Sublime e IntelliJ,
e `C-c l a` nella mappatura Emacs; il comando è nella palette e
nel menu contestuale in ogni mappatura.

**Organizza import** funziona come lo fa il server del file: la richiesta propria di
jdtls, il comando organize-imports di Pyright, o l'azione sul codice organize-imports
del server. Se il server non ha nessuna di queste, la barra di stato lo dice. Su un
file Python **Formatta documento** usa Ruff o Black; vedi
[Formattare Python](/docs/python#formatting-python). Pyright non offre correzioni rapide
proprie, quindi su un file Python Editora aggiunge **Importa**, **Rimuovi l’import inutilizzato** e
**Ignora su questa riga**; vedi [Correzioni rapide Python](/docs/python#python-quick-fixes).

Una modifica su più file viene applicata **completamente o per niente**. Un'azione che
eliminerebbe una cartella o sostituirebbe un file esistente chiede prima e indica i percorsi, e
tutto ciò che una modifica elimina o sostituisce viene copiato nella
[cronologia locale](/docs/local-history) prima (file di testo
fino a 5 MB, mentre la Cronologia locale è attiva). Se Editora
viene interrotto a metà di una modifica che sposta o elimina file, la volta successiva
che il progetto viene aperto una finestra **Refactoring interrotto** propone di rimettere
a posto i file.

![Shelf.java con il cursore su una riga il cui tipo è sbagliato e l'elenco delle azioni sul codice aperto al cursore: due righe Correzione, Change type of label to double e Change type of total to String, poi una riga Assistenza, Add final modifier for label, ciascuna etichettata a parole](/screenshots/docs/lsp-code-actions.png "Le azioni sul codice si aprono al cursore: prima le correzioni, poi assistenze e refactoring.")

La **generazione di codice Java** ha un suo elenco, **Genera…** (`lsp.generate`,
Alt+Insert nella mappatura IntelliJ): **Generate toString()**, **Generate
hashCode() and equals()**, **Generate Constructors**, **Generate Getters and
Setters**, **Generate Delegate Methods** e **Override/Implement Methods**
(`lsp.overrideMethods`, Ctrl+O nella mappatura IntelliJ). Per Java non vengono
ripetuti nell'elenco delle correzioni rapide. Ognuno apre un elenco con caselle di controllo per scegliere quali
campi o metodi includere, con Space per selezionare e Enter per generare;
hashCode() and equals() parte con tutti i campi selezionati, e Enter senza nulla
selezionato lo segnala. Delegate Methods chiede prima il campo a cui delegare, poi
elenca i metodi di quel campo. Il server li offre solo quando l'editor
dichiara di poter gestire il selettore, e Editora lo fa.

![L'elenco Genera… sopra Shelf.java: Generate Getters, Generate Constructors…, Generate hashCode() and equals()…, Generate toString()…, Override/Implement Methods… e Generate Delegate Methods…, ciascuno etichettato Genera](/screenshots/docs/lsp-generate.png "Genera… su una classe Java.")

**I refactoring hanno comandi propri**, nel sottomenu **Codice ▸ Refactoring**
e nella palette: **Refactoring di questo…** (`lsp.refactorThis`) elenca quelli al
cursore, e **Estrai variabile**, **Estrai costante**, **Estrai campo**,
**Estrai metodo**, **Introduci parametro**, **Inline**, **Sposta…** e **Cambia
firma…** (`lsp.extractVariable`, `lsp.extractConstant`, `lsp.extractField`,
`lsp.extractMethod`, `lsp.introduceParameter`, `lsp.inline`, `lsp.move`,
`lsp.changeSignature`) eseguono ciascuno quello che jdtls offre lì.

I refactoring di estrazione funzionano **con il solo cursore**: senza nulla selezionato Editora
chiede al server quali espressioni ci sono e ti lascia sceglierne una quando ce ne sono
diverse. Extract to Field e Convert Local to Field chiedono dove inizializzare il
campo quando c'è una scelta. Dopo un'estrazione, **la rinomina si apre sul nome che il
server ha scelto** (`d`, `getTotal`), così puoi dargli subito un nome.

Java ha altri tre refactoring che prima pongono una domanda (Move, Extract
Interface e Change Signature): vedi
[Refactoring Java che pongono una domanda](/docs/java#java-refactorings-that-ask-a-question).

**Un refactoring è un'unica modifica su più file.** Ogni file che un refactoring rinomina,
sposta o crea viene salvato, così il progetto compila subito, e un file che ha
aperto solo per modificarlo viene salvato e la sua scheda chiusa. Rinominare un file `.java` nell'albero
del Progetto, o trascinarlo (o una cartella di pacchetto) in un altro pacchetto, è anch'esso un
refactoring: la classe viene rinominata o la sua riga package cambiata di conseguenza, e
i file che la usano vengono aggiornati; **Annulla spostamento** lo riporta indietro allo stesso modo.
Trascinare più file è un solo refactoring: **Annulla spostamento** e **Annulla l’ultimo
refactoring** li riportano indietro tutti, e ciascuno dei due chiude l'altro. Trascinare
solo file per cui jdtls non ha niente da cambiare, come un file di testo, non è un
refactoring, quindi quello precedente resta annullabile. Si esegue un trascinamento alla volta: un rilascio
mentre uno è in corso dice di rilasciare di nuovo quando è finito, e Annulla spostamento dice di
annullarlo quando è finito. Mentre jdtls sta ancora caricando, o
non risponde, Editora chiede una volta prima di spostare file Java senza aggiornare
le loro righe package. **Annulla** in uno di quei file
propone di annullare il refactoring in tutti, e **Annulla l’ultimo
refactoring** (`lsp.undoRefactoring`) lo fa da qualsiasi punto, riportando indietro i file
rinominati ed eliminando quelli creati. Una rinomina verso un nome già occupato
viene segnalata dopo che è stata applicata, con il modo per tornare indietro.

Tre comandi stanno fuori dal menu: **Organizza import** ordina e sfoltisce direttamente
gli import di un file (in Java, JavaScript e TypeScript), **Copia nome completo** mette negli appunti il nome completo del
simbolo al cursore, e **Ricarica configurazione del progetto** fa
rileggere al server `pom.xml` o `build.gradle`, anche dalla scheda stessa di `pom.xml`.
Un file di build che salvi viene recepito da solo, quindi Ricarica serve
raramente. In Java, Organizza import chiede quale classe intendi per un nome ambiguo come
`Date` o `List`, e lo fa anche la correzione rapida **Add all missing imports**.
La domanda ti aspetta: non scade mentre è aperta, e
sparisce quando il server si ferma (un riavvio). Un secondo Organizza import mentre è
aperta dice di rispondere prima, e un salvataggio non organizza il file sottostante.
Se il file cambia mentre la domanda è aperta, la risposta non vale più e
lo stato dice di eseguire di nuovo Organizza import.
Dopo un'importazione Gradle fallita, salvare il file di build corretto importa di nuovo il progetto,
come fa **Ricarica configurazione del progetto** da una qualsiasi delle sue schede.

**Rinomina simbolo** rinomina in tutta l'area di lavoro. La richiesta arriva precompilata
con il nome attuale, e il server convalida prima la posizione, così ti viene detto
subito quando qualcosa non può essere rinominato. Rinominare una classe Java pubblica
**sposta anche il suo file `.java`**, e la scheda, lo stato della sessione e il language server
seguono tutti il nuovo percorso. Rinominare un file `.java` o una cartella di pacchetto nell'albero
**Progetto** rinomina anche la classe o il pacchetto, quindi riferimenti, righe `package`
e import seguono. `F2` è assegnato nelle mappature VS Code, CUA e Sublime,
`Shift+F6` nella mappatura IntelliJ, e `C-c l r` nella mappatura Emacs.

![La richiesta Rinomina simbolo sopra Shelf.java: un campo Nuovo nome precompilato con discountFor, il simbolo sotto il cursore, con i pulsanti Annulla e OK](/screenshots/docs/lsp-rename.png "Rinomina simbolo: la richiesta arriva precompilata, e il server ha già controllato la posizione.")

<a id="rename-preview"></a>Una rinomina che arriva **oltre il file che stai guardando** ti mostra prima cosa
farà: ogni file interessato, il suo numero di modifiche e dove viene spostato, con
una spunta accanto a ciascuno così puoi escludere un file. L'anteprima elenca anche ogni
file o cartella che la rinomina **eliminerebbe** e ogni file esistente che **sostituirebbe**,
ciascuno contrassegnato come tale. Una rinomina limitata al file corrente si applica
subito, perché il risultato è sullo schermo e a un annullamento di distanza.

**Formatta documento** riformatta l'intero file tramite il server quando questo dichiara
la formattazione (annullabile, dalla palette o dal menu contestuale), compresi `.json`, `.css` e
`.html` (per HTML, vedi [Formattazione](/docs/html#formatting) nella pagina HTML:
`<pre>`, `<code>` e `<textarea>` restano come sono scritti, e senza il server Editora
lo formatta da sé). Con una selezione formatta solo le righe selezionate. Comunica al server l'indentazione del file stesso: `indent_style` e
`indent_size` da [EditorConfig](/docs/editorconfig) quando ci sono, altrimenti
quella che il file usa già, non la dimensione di tabulazione globale. Uno script a due spazi resta
a due spazi. Passa anche `trim_trailing_whitespace` e
`insert_final_newline` del file (o le regole di salvataggio del progetto), così il file formattato
ha già l'aspetto che il salvataggio gli darà; il server XML aggiunge il ritorno a capo finale
solo quando gli viene chiesto. In un linguaggio il cui server supporta la formattazione di un intervallo, anche **Tab** allinea
l'indentazione della riga corrente alla convenzione del server.

<a id="format-on-save"></a>**Formatta al salvataggio con il server di linguaggio** (Impostazioni → LSP, disattivato per impostazione predefinita) esegue
**Formatta documento** dopo ogni salvataggio che fai, per ogni file il cui server formatta: Go tramite gopls, Rust,
C e C++, script di shell tramite shfmt, TOML, YAML, XML, HTML, CSS, JSON, Lua, Dart, C#, Terraform e gli
altri. La formattazione e il tuo salvataggio sono un solo passo di Annulla, e il file viene salvato di nuovo con la formattazione. Il salvataggio
automatico non formatta mai, e digitare mentre il server risponde scarta la formattazione invece di salvare ciò che hai digitato.
**LSP: Attiva/disattiva formattazione al salvataggio per questo linguaggio** (`lsp.toggleFormatOnSaveForLanguage`) esclude il
linguaggio del file attivo, o lo include di nuovo; i linguaggi esclusi sono l'impostazione *Linguaggi non formattati al
salvataggio* (`lspFormatOnSaveOff` in `settings.json`), che anche la palette modifica. Java,
JavaScript e TypeScript, e Python hanno una propria formattazione al salvataggio, nelle loro schede, che questa impostazione
lascia stare: [Java](/docs/java#java-only-assists),
[JavaScript e TypeScript](/docs/javascript-typescript#actions-on-save) e
[Python](/docs/python#formatting-python).

## Compressione e selezione

Dove un server è in esecuzione, **la compressione del codice viene dalla comprensione che il server
ha del file** invece che dall'analisi di graffe e indentazione: un blocco di import
si comprime come una sola regione, javadoc e commenti a blocco si comprimono, e le espressioni su più righe
si annidano correttamente. [Espandi e riduci la
selezione](/docs/editing#expand-and-shrink-selection) usa la stessa fonte, quindi
rispetta stringhe e commenti invece di indovinare dalle parentesi.

Entrambe tornano al comportamento integrato ogni volta che LSP è disattivato, il file è su un
[host remoto](/docs/remote) che non può eseguire comandi, o il server non offre né l'una né l'altra, quindi un file non è mai meno comprimibile con un server
che senza.
