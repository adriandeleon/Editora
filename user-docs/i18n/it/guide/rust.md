---
title: Rust
description: "rust-analyzer, esecuzione di programmi e test Rust con Cargo, e debug di Rust con CodeLLDB: valori Rust e panic."
source: d4193b5a4da5
---

Rust riceve l'intelligenza del codice da `rust-analyzer`, esegue e testa con Cargo,
e fa il debug con CodeLLDB.

## Language server

Il language server di Rust è `rust-analyzer`. Editora lo trova nel PATH o
lo installa per te; vedi [language server](/docs/lsp#servers-are-auto-detected-never-bundled).

In un progetto, il server di un file Rust si avvia nel suo workspace Cargo: la
cartella più esterna sopra il file, all'interno del progetto, il cui `Cargo.toml` ha una
tabella `[workspace]`. Se non c'è, si avvia nel crate del file stesso, il
`Cargo.toml` più vicino sopra di esso. Così anche un crate annidato in profondità in un progetto, come
`services/api`, riceve l'intelligenza del codice, e tutti i file di un crate o
workspace condividono un solo server.

## Esecuzione

**Esegui file** (`file.run`: `C-c r` nella mappatura dei tasti Emacs, Ctrl+Shift+B (⌘⇧B su macOS) in VS Code) esegue un file Rust che
ha una `fn main`, dal suo pacchetto Cargo, il `Cargo.toml` più vicino sopra di esso. Un
file fuori da un pacchetto non viene eseguito; la barra di stato lo dice. Editora salva i
file Rust modificati del pacchetto, esegue `cargo build` (`cargo build --example name`
per un file in `examples/`) nella cartella del pacchetto, poi esegue il programma compilato
da quel file: un programma di `src/bin/` o un esempio dal proprio file, altrimenti
il programma principale del pacchetto. La build e l'output del programma scorrono nella
finestra **Esecuzione**.

Una build esegue gli script `build.rs` e le macro procedurali del pacchetto e
delle sue dipendenze, quindi la prima in una cartella ti chiede di
[rendere attendibile la cartella](/docs/trusted-folders); rifiutare non compila nulla.
**File: Esegui con argomenti…** (`file.runWithArgs`) chiede gli argomenti
del programma; vengono conservati per quel file e usati da ogni Esegui file successivo.

## Test

**Esegui il test al cursore** (`test.runAtCaret`) in una funzione `#[test]` (o
`#[tokio::test]` e simili) compila il binario di test (`cargo test --no-run`,
con `--test name` per un test di integrazione in `tests/`) ed esegue quel test
da solo, per il suo percorso, esattamente. Il suo output va nella finestra Esecuzione.

**Esegui i test** (`test.run`) in un progetto Cargo esegue `cargo test` e riempie la
finestra [Risultati dei test](/docs/test-runner), dove i test falliti si possono
eseguire di nuovo. Il debug di un test è descritto in [Debug](#debugging).

## Debug

Il debug di Rust si fa con [CodeLLDB](https://github.com/vadimcn/codelldb), LLDB
con i formattatori di Rust, come lo fa VS Code con rust-analyzer. Il debug di un file Rust
parte dal suo pacchetto Cargo, il `Cargo.toml` più vicino sopra di esso; fuori da un
pacchetto, Debug lo dice. **Debug: Avvia / Continua** (`debug.start`:
`C-c C-d d` nella mappatura dei tasti Emacs, F5 nelle mappature dei tasti VS Code, CUA e Sublime Text,
Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA), o **Debug del file** nel menu contestuale dell'editor, fa il debug, a seconda
di dove si trova il cursore:

- in una funzione `#[test]` (o `#[tokio::test]` e simili): di quel test da solo,
  nel suo binario di test. **Esegui il debug del test al cursore** (`test.debugAtCaret`) fa lo
  stesso.
- in un file di test di integrazione (`tests/*.rs`), fuori da un test: di tutti i suoi test.
- in un file di `examples/`: di quell'esempio.
- altrove: del programma del pacchetto. In una libreria senza programma, dei
  test del file.

Cargo compila prima, nella console di debug, dopo che Editora ha salvato i file Rust
modificati del pacchetto. Una build esegue gli script `build.rs` e le macro procedurali del
pacchetto e delle sue dipendenze, quindi la prima in una cartella ti chiede di
[rendere attendibile la cartella](/docs/trusted-folders), come fa un task Cargo;
rifiutare non compila nulla. Interrompi termina la build, e una build che fallisce non avvia
nulla. CodeLLDB poi fa il debug del programma o del binario di test compilato da Cargo, con gli
argomenti impostati da **File: Esegui con argomenti…**. **Riavvia** compila ed esegue
di nuovo lo stesso programma o test.

- I **valori** si mostrano come valori Rust: una `String` o un `&str` si legge come il suo testo, e
  un `Vec` o una `HashMap` si espande nei suoi elementi.
- **Un panic** ferma il programma dove è avvenuto: il
  [breakpoint di eccezione](/docs/debugging-breakpoints#exception-breakpoints) **Rust: on panic** è attivo per impostazione predefinita.
- I **breakpoint** accettano condizioni, numero di passaggi e messaggi di log, e
  l'**esecuzione passo passo**, le **Espressioni di controllo** e la [vista Thread](/docs/debugging-threads#threads-view) funzionano.
- Con l'[input del programma](/docs/debugging#program-input-in-the-debug-console) attivo, Editora avvia
  il programma per CodeLLDB, così il programma legge le righe digitate nella console
  di debug.
- Le [viste Disassemblato e Memoria](/docs/debugging-threads#disassembly-and-memory) mostrano il
  codice macchina e la memoria del programma, e procedono per istruzione.

![shelf.rs in pausa alla riga 49, total += subtotal, con valori in linea come item: {sku:"A-2", name:"Notebook", quantity:3, …} sulle righe sopra, e sotto la finestra Debug: lo stack delle chiamate in shelf::shelf::checkout, e Variabili con lines, un Vec\<String\> di dimensione 2, espanso in "A-1  Pencil …" e "A-2  Notebook …", poi total, item e discount = None](/screenshots/docs/debug-rust-values.png "Un programma Rust a un breakpoint: un Vec si espande nei suoi elementi, e ogni String si legge come il suo testo.")

[Collega a un processo](/docs/debugging-sessions#attach-to-process) collega CodeLLDB a un programma Rust
già in esecuzione, su Linux, se è stato compilato con le informazioni di debug.
Interrompi lascia quel programma in esecuzione.
[Collega a un programma remoto](/docs/debugging-sessions#attach-to-a-remote-program) fa il debug di un
programma Rust sotto `gdbserver` su un altro computer o in un container.
[Apri core dump](/docs/debugging-sessions#opening-a-core-dump)
apre in CodeLLDB il core lasciato da un programma Rust andato in crash.

## Installare CodeLLDB

CodeLLDB non è incluso. Editora lo trova come impostato nella scheda **Rust, C e C++
(CodeLLDB)** di **Impostazioni → Debug** (il programma `codelldb`, o la
cartella di un'estensione CodeLLDB estratta), altrimenti nella propria installazione, altrimenti
nell'estensione CodeLLDB di VS Code (`vadimcn.vscode-lldb`), altrimenti nel PATH. Il
pulsante **Installa…** della scheda scarica CodeLLDB 1.12.3, la release testata con Editora,
per Linux, macOS o Windows, ne verifica il checksum SHA-256 e la estrae nella
tua cartella di configurazione. Cargo e Rust vengono da rustup; Editora non li
installa. L'interruttore della scheda, **Abilita il debug Rust (CodeLLDB)**, è attivo per
impostazione predefinita, e [Doctor](/docs/doctor) controlla la presenza di CodeLLDB.
