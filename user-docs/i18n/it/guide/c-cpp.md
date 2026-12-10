---
title: C & C++
description: "clangd, esecuzione di programmi C e C++ e di test GoogleTest, Catch2 e doctest, e debug con CodeLLDB o GDB."
source: 0a7768471bfd
---

C e C++ ricevono l'intelligenza del codice da `clangd`, eseguono i loro programmi e test
da CMake, Make o da un file isolato, e fanno il debug con CodeLLDB o GDB.

## Language server

Il language server di C e C++ è `clangd`. Editora lo trova nel PATH o
lo installa per te; vedi [language server](/docs/lsp#servers-are-auto-detected-never-bundled).

## Esecuzione

**Esegui file** (`file.run`: `C-c r` nella mappatura dei tasti Emacs, Ctrl+Shift+B (⌘⇧B su macOS) in VS Code) su un file C o C++ con
un `main` compila il programma come lo compila [Debug del file](#debugging) (CMake, Make,
o il file da solo), con la stessa domanda di attendibilità, poi lo esegue nella finestra
**Esecuzione** con gli argomenti impostati da **File: Esegui con argomenti…**
(`file.runWithArgs`). Un file di test esegue i suoi test (vedi [Test](#tests)).

## Test

Un file C o C++ che include GoogleTest (`gtest/gtest.h`, `gmock/gmock.h`),
Catch2 (`catch2/catch_…`, o il `catch.hpp` di Catch2 2) o doctest
(`doctest/doctest.h`, `doctest.h`) è un file di test. Ogni test ha un ▶ nel
margine, e la prima riga ne ha uno per l'intero file:

- **GoogleTest:** `TEST`, `TEST_F`, `TEST_P` (ogni valore con cui è
  istanziato), `TYPED_TEST` e `TYPED_TEST_P`.
- **Catch2:** `TEST_CASE`, `TEST_CASE_METHOD`, `SCENARIO`, `SCENARIO_METHOD`
  e i test case template (ogni tipo).
- **doctest:** `TEST_CASE`, `TEST_CASE_FIXTURE`, `SCENARIO` e
  `TEST_CASE_TEMPLATE`.

Un test creato da una macro del tuo progetto non viene riconosciuto.

Il suo programma viene compilato come lo compila [Debug del file](#debugging) (CMake, Make, o
il file da solo), poi eseguito con il filtro del test: `--gtest_filter` per
GoogleTest, il nome del test come specifica di test di Catch2, `--test-case` per doctest.

- **Esegui file** e il ▶ della prima riga eseguono tutti i test del programma.
- **Esegui il test al cursore** (`test.runAtCaret`) e il ▶ di un test eseguono quel test; con
  il cursore fuori da ogni test, vengono eseguiti tutti i test.
- **Esegui il debug del test al cursore** (`test.debugAtCaret`), e **Debug di questo test** nel menu
  di un ▶, fanno il debug del programma con CodeLLDB o GDB, eseguito con il filtro del test.

I risultati riempiono [Risultati dei test](/docs/test-runner): ogni test
superato, fallito o saltato, un controllo fallito con i suoi valori e la sua sezione, e
una riga che apre la riga in cui è fallito. **Riesegui i test**, **Riesegui i test falliti** e
**Riesegui questo test** ricompilano prima il programma. Editora non installa i framework di
test; li trova il `find_package` di CMake (o il tuo Makefile).
CTest non viene eseguito: il programma di test gira direttamente.

## Debug

Il debug di C e C++ si fa con lo stesso [CodeLLDB](/docs/rust#debugging) di Rust, o
con GDB se lo scegli. **Debug: Avvia / Continua** (`debug.start`:
`C-c C-d d` nella mappatura dei tasti Emacs, F5 nelle mappature dei tasti VS Code, CUA e Sublime Text,
Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA) o **Debug del file** nel menu contestuale dell'editor compila prima
il programma, nella console di debug, dopo che Editora ha salvato i file C e C++ modificati
del progetto:

- **In un progetto CMake** (un `CMakeLists.txt` nella cartella del file o sopra),
  configura una build Debug in `build/editora-debug` e la compila, poi
  fa il debug del programma i cui sorgenti contengono il file, altrimenti dell'unico
  programma del progetto.
- **In un progetto Make** (il makefile più vicino sopra il file), esegue `make`
  in quella cartella, poi fa il debug del programma che ha compilato: quello che porta il nome del
  file, nella cartella o nella sua `bin/` o `build/`, altrimenti l'unico, altrimenti il
  più recente.
- **Un file fuori da un progetto** viene compilato con `cc`, o `c++` per il C++, con
  `-g -O0`, nella cartella di cache di Editora. Un header fuori da un progetto dice di
  aprire invece il suo file sorgente.

CMake e Make eseguono il codice del progetto stesso, quindi la prima build ti chiede di
[rendere attendibile la cartella](/docs/trusted-folders), come fanno Maven e Cargo. Un
file isolato compilato con `cc` non chiede nulla. Una build che fallisce non avvia nulla.
**Riavvia** ricompila, e gli argomenti impostati da **File: Esegui con
argomenti…** vengono passati al programma.

- **Valori:** `std::string` si legge come il suo testo, e `std::vector` e
  `std::map` si espandono nei loro elementi.
- **Un'eccezione C++ lanciata** ferma il programma dove è stata lanciata: il
  [breakpoint di eccezione](/docs/debugging-breakpoints#exception-breakpoints) **C++: on throw** è attivo per
  impostazione predefinita.
- **Breakpoint**, **esecuzione passo passo**, **Espressioni di controllo**, la
  [vista Thread](/docs/debugging-threads#threads-view) e le
  [viste Disassemblato e Memoria](/docs/debugging-threads#disassembly-and-memory) funzionano.

[Collega a un processo](/docs/debugging-sessions#attach-to-process) elenca i programmi C e C++ in esecuzione compilati
con informazioni di debug, su Linux, e collega CodeLLDB a quello che scegli.
[Apri core dump](/docs/debugging-sessions#opening-a-core-dump) apre in CodeLLDB il core di un
programma andato in crash. [Collega a un programma remoto](/docs/debugging-sessions#attach-to-a-remote-program)
fa il debug di un programma sotto `gdbserver` su un altro computer, in un container o su una
scheda. Con GDB, **Registra l’esecuzione** ti permette di
[tornare indietro passo passo](/docs/debugging-values#stepping-backward) in ciò che il programma ha appena fatto.

## Installare il debugger

CodeLLDB si installa dalla scheda **Rust, C e C++ (CodeLLDB)** di
**Impostazioni → Debug**, come descritto nella
[pagina di Rust](/docs/rust#installing-codelldb). La stessa scheda ha l'interruttore
**Abilita il debug C e C++ (CodeLLDB)**, attivo per impostazione predefinita, e **Debugger C
e C++**, che sceglie **CodeLLDB** o **GDB**. GDB fa il debug tramite la propria
modalità Debug Adapter Protocol (`gdb -i dap`), che richiede GDB 14 o successivo. Editora
trova `gdb` come impostato in **Percorso di GDB** nella stessa scheda, altrimenti nel PATH; senza
di esso, Debug dice che GDB non è stato trovato. Editora non installa GDB.

![Il selettore Linguaggio di Impostazioni → Debug impostato su Rust, C e C++ (CodeLLDB), e sotto quella scheda: Abilita il debug Rust (CodeLLDB) attivo, Abilita il debug C e C++ (CodeLLDB) attivo, Debugger C e C++ impostato su CodeLLDB con il suggerimento che GDB fa il debug tramite la propria modalità DAP (GDB 14 o successivo), un Percorso di GDB vuoto, un percorso di CodeLLDB (codelldb) vuoto con Sfoglia…, e codelldb rilevato: trovato](/screenshots/docs/debug-settings-cpp.png "La scheda Rust, C e C++: C e C++ possono passare da CodeLLDB a GDB.")
