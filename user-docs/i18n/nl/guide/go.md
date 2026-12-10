---
title: Go
description: "gopls, Go-programma's en -tests uitvoeren, en Go debuggen met Delve: goroutines, tests en core dumps."
source: 56b0e4955184
---

Go krijgt code-intelligentie van `gopls`, draait en test met de opdracht `go`,
en debugt met Delve.

## Taalserver

De taalserver van Go is `gopls`. Editora vindt hem op het PATH of installeert hem
voor je; zie [taalservers](/docs/lsp#servers-are-auto-detected-never-bundled).

## Uitvoeren

**Bestand uitvoeren** (`file.run`: `C-c r` in het Emacs-sneltoetsenschema, Ctrl+Shift+B (⌘⇧B op macOS) in VS Code) voert een Go-bestand uit dat
`package main` en een `func main()` heeft. Editora slaat het bestand en de andere
bewerkte Go-bestanden van de module op, bouwt het programma dan met `go build` naar zijn
cachemap en voert het uit in de map van het bestand:

- Een bestand van een module (een `go.mod` in zijn map of erboven) bouwt zijn
  **package**, zoals `go run .` doet.
- Een bestand buiten elke module wordt alleen gebouwd, zoals `go run file.go` doet.

De buildopdracht en de uitvoer van het programma stromen naar het venster **Uitvoeren**.
**Bestand: Uitvoeren met argumenten…** (`file.runWithArgs`) vraagt om de argumenten van het
programma; ze worden bewaard voor dat bestand en gebruikt door elke volgende Bestand uitvoeren.
**Laatste opnieuw uitvoeren** bouwt en voert het opnieuw uit. Go-builds vragen je niet om
[de map te vertrouwen](/docs/trusted-folders). Een bestand op een
[externe host](/docs/remote) draait niet.

## Tests

In een `_test.go`-bestand bouwt **Test bij cursor uitvoeren** (`test.runAtCaret`) de
testbinary van het package (`go test -c`) en voert de testfunctie uit waarin de cursor
staat (`-test.run ^Name$ -test.v`), of elke test van het package wanneer de cursor
buiten een testfunctie staat. Een `Benchmark…`-functie draait alleen als benchmark
(`-test.run ^$ -test.bench ^Name$`). De uitvoer gaat naar het venster Uitvoeren.
**Laatste opnieuw uitvoeren** voert dezelfde test opnieuw uit. Bestand uitvoeren op een `_test.go`-bestand voert
de tests van het package uit.

**Tests uitvoeren** (`test.run`) in een Go-module voert `go test -json ./...` uit en vult
het venster [Testresultaten](/docs/test-runner), waar mislukte tests
opnieuw kunnen worden uitgevoerd. Een test debuggen wordt beschreven onder [Debuggen](#debugging).

## Debuggen

Go wordt gedebugd met [Delve](https://github.com/go-delve/delve), de debugger die
de Go-extensie van VS Code gebruikt. Debug een Go-bestand met **Debuggen: Starten / Hervatten**
(`debug.start`: `C-c C-d d` in het Emacs-sneltoetsenschema, F5 in de sneltoetsenschema's van VS Code, CUA en
Sublime Text, Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA), of met
**Bestand debuggen** in het rechtermuisknopmenu van de editor:

- Een bestand van een module (een `go.mod` in zijn map of erboven) debugt zijn
  **package**, zoals `go run .` het uitvoert.
- Een bestand buiten elke module wordt alleen gedebugd, zoals `go run file.go` het uitvoert.
- In een `_test.go`-bestand voeren Debuggen en **Test bij cursor debuggen**
  (`test.debugAtCaret`) de testfunctie waarin de cursor staat afzonderlijk uit
  (een `Benchmark…`-functie draait alleen als benchmark), en elke test van het
  package wanneer de cursor buiten een testfunctie staat.

**Herstarten** voert hetzelfde programma of dezelfde test opnieuw uit, waar de cursor dan ook
staat. De argumenten die zijn ingesteld met **Bestand: Uitvoeren met argumenten…** (`file.runWithArgs`)
worden aan het programma doorgegeven, of aan de testbinary.

Delve bouwt het programma zelf, met optimalisaties uit, met de `go` die de
[Go-buildtool](/docs/build-tools) uitvoert. Het bouwt vanuit de bestanden op schijf, dus
Debuggen en Herstarten slaan eerst de bewerkte Go-bestanden van het package op. De build gaat naar
de tijdelijke map, dus er blijft geen `__debug_bin`-bestand achter in je package. De
uitvoer van het programma komt in de Debug-console.

- **Breakpoints** accepteren voorwaarden, aantallen hits en logberichten. Een regel die
  alleen commentaar bevat, accepteert er geen.
- **Stappen**, **Variabelen**, **Watches**, hoverwaarden en inline waarden
  werken. Een struct, slice of map vouwt uit tot zijn velden of items.
- **Goroutines zijn threads.** De threadlijst van de aanroepstack en de
  [Threads-weergave](/docs/debugging-threads#threads-view) noemen elke goroutine, zoals
  `[Go 6] main.restock.func1`. Delve toont maximaal 1024 goroutines. Zie
  [Goroutines](#goroutines) voor welke worden getoond.
- **Een panic** stopt het programma waar hij optrad. Delve doet dat zelf,
  dus Go heeft geen [exception-breakpoints](/docs/debugging-breakpoints#exception-breakpoints) om te kiezen.

![restock.go gepauzeerd op regel 16, restocked++, in een goroutine die restock start, met inline waarden op de regels erboven, en het venster Debuggen eronder: de Threads-weergave met de goroutines van het programma, zoals [Go 1] sync.runtime_SemacquireWaitGroup, runtime.gopark-goroutines en de onderbroken main.restock.func1, Variabelen met w, mu, restocked en wg, en de uitvoer van het programma in de console](/screenshots/docs/debug-go-goroutines.png "Een Go-programma gestopt in een goroutine: elke goroutine is een thread in de Threads-weergave.")

[Aan proces koppelen](/docs/debugging-sessions#attach-to-process) koppelt Delve aan een Go-programma dat
al draait, op Linux en macOS. Stoppen laat dat programma draaien.
[Koppelen aan externe Delve](/docs/debugging-sessions#attach-to-a-remote-go-program) debugt een Go-programma
onder de headless server van Delve (`dlv debug --headless --listen=:2345`) op een andere machine of in een
container, net als een `go`-configuratie in launch.json met `"mode": "remote"`.
[Core dump openen](/docs/debugging-sessions#opening-a-core-dump) opent de core die een gecrasht Go-programma
heeft achtergelaten in Delve.

### Goroutines

De Threads-weergave toont de goroutines van je programma. Die van de runtime zelf, zoals
de workers van de garbage collector, de finalizer en de scavenger, worden weggelaten.
Een goroutine die is gestart onder pprof-labels (`pprof.Do`) toont ze in zijn naam:
`[Go 20 job:resize-0] main.worker`.

Klik met de rechtermuisknop in de Threads-weergave voor:

- **Runtime-goroutines verbergen** (`debug.toggleRuntimeGoroutines`): vink het uit om
  de goroutines van de runtime weer te tonen.
- **Goroutines filteren…** (`debug.filterGoroutines`): toon alleen de goroutines
  die het eigen filter van Delve behoudt, zoals `-with label job=*`,
  `-without go runtime.*` of `-with user`. Leeg toont elke goroutine.

Beide gelden meteen voor het draaiende programma en worden bewaard. Een filter kan
de goroutine weglaten waarop het programma stopte.

**Go-goroutines** in **Instellingen → Debugging** bevat dezelfde keuzes:
**Runtime-goroutines verbergen** (aan), **pprof-labels in namen** (`*` voor elk
label, of de sleutels die je wilt tonen, zoals `job, region`; leeg toont er geen, vanaf de
volgende sessie) en **Goroutinefilter**.

## Delve installeren

Delve wordt niet meegeleverd. Editora vindt `dlv` zoals ingesteld op de kaart **Go (Delve)** van
**Instellingen → Debugging**, anders op het PATH, anders waar `go install` het neerzet
(`$GOBIN`, `$GOPATH/bin` of `~/go/bin`), dus een Delve die wordt geïnstalleerd terwijl Editora draait,
wordt ook gevonden. **Installeren…** op de kaart voert
`go install github.com/go-delve/delve/cmd/dlv@latest` uit, waarvoor Go nodig is. Zonder
Delve zegt Debuggen *Delve (dlv) is niet gevonden* en hoe je het krijgt. De schakelaar van de
kaart, **Go-debugging inschakelen (Delve)**, staat standaard aan, en
[Doctor](/docs/doctor) controleert op Delve.
