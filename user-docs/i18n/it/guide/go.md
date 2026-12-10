---
title: Go
description: "gopls, esecuzione di programmi e test Go, e debug di Go con Delve: goroutine, test e core dump."
source: 56b0e4955184
---

Go riceve l'intelligenza del codice da `gopls`, esegue e testa con il comando `go`,
e fa il debug con Delve.

## Language server

Il language server di Go è `gopls`. Editora lo trova nel PATH o lo installa
per te; vedi [language server](/docs/lsp#servers-are-auto-detected-never-bundled).

## Esecuzione

**Esegui file** (`file.run`: `C-c r` nella mappatura dei tasti Emacs, Ctrl+Shift+B (⌘⇧B su macOS) in VS Code) esegue un file Go che ha
`package main` e una `func main()`. Editora salva il file, e gli altri file Go modificati
del modulo, poi compila il programma con `go build` nella sua cartella di cache
e lo esegue nella cartella del file:

- Un file di un modulo (un `go.mod` nella sua cartella o sopra) compila il suo
  **pacchetto**, come fa `go run .`.
- Un file fuori da qualsiasi modulo viene compilato da solo, come fa `go run file.go`.

Il comando di build e l'output del programma scorrono nella finestra **Esecuzione**.
**File: Esegui con argomenti…** (`file.runWithArgs`) chiede gli argomenti
del programma; vengono conservati per quel file e usati da ogni Esegui file successivo.
**Esegui: Ripeti ultima** lo compila ed esegue di nuovo. Le build Go non ti chiedono di
[rendere attendibile la cartella](/docs/trusted-folders). Un file su un
[host remoto](/docs/remote) non viene eseguito.

## Test

In un file `_test.go`, **Esegui il test al cursore** (`test.runAtCaret`) compila il
binario di test del pacchetto (`go test -c`) ed esegue la funzione di test in cui si trova il cursore
(`-test.run ^Name$ -test.v`), o tutti i test del pacchetto quando il cursore
è fuori da una funzione di test. Una funzione `Benchmark…` gira da sola come benchmark
(`-test.run ^$ -test.bench ^Name$`). Il suo output va nella finestra Esecuzione.
**Esegui: Ripeti ultima** esegue di nuovo lo stesso test. Esegui file su un file `_test.go` esegue
i test del pacchetto.

**Esegui i test** (`test.run`) in un modulo Go esegue `go test -json ./...` e riempie
la finestra [Risultati dei test](/docs/test-runner), dove i test falliti
si possono eseguire di nuovo. Il debug di un test è descritto in [Debug](#debugging).

## Debug

Il debug di Go si fa con [Delve](https://github.com/go-delve/delve), il debugger
che usa l'estensione Go di VS Code. Fai il debug di un file Go con **Debug: Avvia / Continua**
(`debug.start`: `C-c C-d d` nella mappatura dei tasti Emacs, F5 nelle mappature dei tasti VS Code, CUA e
Sublime Text, Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA), oppure con
**Debug del file** nel menu contestuale dell'editor:

- Un file di un modulo (un `go.mod` nella sua cartella o sopra) fa il debug del suo
  **pacchetto**, come lo esegue `go run .`.
- Un file fuori da qualsiasi modulo viene sottoposto a debug da solo, come lo esegue `go run file.go`.
- In un file `_test.go`, Debug ed **Esegui il debug del test al cursore**
  (`test.debugAtCaret`) eseguono da sola la funzione di test in cui si trova il cursore
  (una funzione `Benchmark…` gira da sola come benchmark), e tutti i test del
  pacchetto quando il cursore è fuori da una funzione di test.

**Riavvia** esegue di nuovo lo stesso programma o test, ovunque si trovi il cursore a quel
punto. Gli argomenti impostati da **File: Esegui con argomenti…** (`file.runWithArgs`)
vengono passati al programma, o al binario di test.

Delve compila il programma da sé, con le ottimizzazioni disattivate, usando il `go` che
lo [strumento di build Go](/docs/build-tools) esegue. Compila dai file su disco, quindi
Debug e Riavvia salvano prima i file Go modificati del pacchetto. La sua build va nella
cartella temporanea, quindi nel tuo pacchetto non resta alcun file `__debug_bin`. L'output
del programma arriva nella console di debug.

- I **breakpoint** accettano condizioni, numero di passaggi e messaggi di log. Una riga che
  contiene solo un commento non ne accetta.
- **Esecuzione passo passo**, **Variabili**, **Espressioni di controllo**, valori al passaggio del mouse e valori in linea
  funzionano. Una struct, una slice o una map si espande nei suoi campi o elementi.
- **Le goroutine sono thread.** L'elenco dei thread dello stack delle chiamate e la
  [vista Thread](/docs/debugging-threads#threads-view) nominano ciascuna, ad esempio
  `[Go 6] main.restock.func1`. Delve elenca al massimo 1024 goroutine. Vedi
  [Goroutine](#goroutines) per sapere quali vengono elencate.
- **Un panic** ferma il programma dove è avvenuto. Delve lo fa da sé,
  quindi Go non ha [breakpoint di eccezione](/docs/debugging-breakpoints#exception-breakpoints) da scegliere.

![restock.go in pausa alla riga 16, restocked++, dentro una goroutine avviata da restock, con valori in linea sulle righe sopra, e sotto la finestra Debug: la vista Thread che elenca le goroutine del programma, come [Go 1] sync.runtime_SemacquireWaitGroup, alcune runtime.gopark e la main.restock.func1 sospesa, Variabili con w, mu, restocked e wg, e l'output del programma nella console](/screenshots/docs/debug-go-goroutines.png "Un programma Go fermo in una goroutine: ogni goroutine è un thread nella vista Thread.")

[Collega a un processo](/docs/debugging-sessions#attach-to-process) collega Delve a un programma Go che è
già in esecuzione, su Linux e macOS. Interrompi lascia quel programma in esecuzione.
[Collega a Delve remoto](/docs/debugging-sessions#attach-to-a-remote-go-program) fa il debug di un programma Go
sotto il server headless di Delve (`dlv debug --headless --listen=:2345`) su un altro computer o in un
container, come fa una configurazione `go` di launch.json con `"mode": "remote"`.
[Apri core dump](/docs/debugging-sessions#opening-a-core-dump) apre in Delve il core lasciato
da un programma Go andato in crash.

### Goroutine

La vista Thread elenca le goroutine del tuo programma. Quelle del runtime stesso, come
i worker del garbage collector, il finalizer e lo scavenger, vengono escluse.
Una goroutine avviata con etichette pprof (`pprof.Do`) le mostra nel suo nome:
`[Go 20 job:resize-0] main.worker`.

Fai clic destro sulla vista Thread per:

- **Nascondi goroutine del runtime** (`debug.toggleRuntimeGoroutines`): togli la spunta per
  elencare di nuovo le goroutine del runtime.
- **Filtra goroutine…** (`debug.filterGoroutines`): elenca solo le goroutine
  che il filtro di Delve stesso mantiene, come `-with label job=*`,
  `-without go runtime.*` o `-with user`. Vuoto elenca tutte le goroutine.

Entrambi si applicano subito al programma in esecuzione e vengono conservati. Un filtro può escludere
la goroutine su cui il programma si è fermato.

**Goroutine di Go** in **Impostazioni → Debug** contiene le stesse scelte:
**Nascondi le goroutine del runtime** (attivo), **Etichette pprof nei nomi** (`*` per ogni
etichetta, o le chiavi da mostrare, come `job, region`; vuoto non ne mostra nessuna, dalla
sessione successiva) e **Filtro delle goroutine**.

## Installare Delve

Delve non è incluso. Editora trova `dlv` come impostato nella scheda **Go (Delve)** di
**Impostazioni → Debug**, altrimenti nel PATH, altrimenti dove lo mette `go install`
(`$GOBIN`, `$GOPATH/bin` o `~/go/bin`), quindi viene trovato anche un Delve installato mentre Editora è in
esecuzione. Il pulsante **Installa…** della scheda esegue
`go install github.com/go-delve/delve/cmd/dlv@latest`, che richiede Go. Senza
Delve, Debug dice *Delve (dlv) non è stato trovato* e come ottenerlo. L'interruttore
della scheda, **Abilita il debug Go (Delve)**, è attivo per impostazione predefinita, e
[Doctor](/docs/doctor) controlla la presenza di Delve.
