---
title: "Go"
description: "gopls, uruchamianie programów i testów Go oraz debugowanie Go za pomocą Delve: gorutyny, testy i zrzuty pamięci."
source: 56b0e4955184
---

Go dostaje analizę kodu od `gopls`, uruchamia i testuje przez polecenie `go`
i jest debugowany za pomocą Delve.

## Serwer języka

Serwerem języka Go jest `gopls`. Editora znajduje go w PATH lub instaluje go
za ciebie; zobacz [serwery języka](/docs/lsp#servers-are-auto-detected-never-bundled).

## Uruchamianie

**Uruchom plik** (`file.run`: `C-c r` w mapie klawiszy Emacs, Ctrl+Shift+B (⌘⇧B w macOS) w VS Code) uruchamia plik Go, który ma
`package main` i `func main()`. Editora zapisuje plik oraz pozostałe
edytowane pliki Go modułu, a potem buduje program przez `go build` do swojego folderu
pamięci podręcznej i uruchamia go w folderze pliku:

- Plik modułu (`go.mod` w jego folderze lub wyżej) buduje swój
  **pakiet**, tak jak `go run .`.
- Plik spoza jakiegokolwiek modułu jest budowany samodzielnie, tak jak `go run file.go`.

Polecenie budowania i wyjście programu płyną do okna **Uruchamianie**.
**Plik: Uruchom z argumentami…** (`file.runWithArgs`) pyta o argumenty
programu; są zapamiętywane dla tego pliku i używane przy każdym kolejnym Uruchom plik.
**Uruchom ponownie ostatnie** buduje i uruchamia go ponownie. Buildy Go nie proszą o
[zaufanie do folderu](/docs/trusted-folders). Plik na
[zdalnym hoście](/docs/remote) się nie uruchamia.

## Testy

W pliku `_test.go` **Uruchom test przy kursorze** (`test.runAtCaret`) buduje
binarkę testową pakietu (`go test -c`) i uruchamia funkcję testową, w której jest
kursor (`-test.run ^Name$ -test.v`), lub każdy test pakietu, gdy kursor
jest poza funkcją testową. Funkcja `Benchmark…` działa samodzielnie jako benchmark
(`-test.run ^$ -test.bench ^Name$`). Jej wyjście trafia do okna Uruchamianie.
**Uruchom ponownie ostatnie** uruchamia ten sam test ponownie. Uruchom plik na pliku `_test.go` uruchamia
testy pakietu.

**Uruchom testy** (`test.run`) w module Go uruchamia `go test -json ./...` i wypełnia
okno [Wyniki testów](/docs/test-runner), w którym nieudane testy
można uruchomić ponownie. Debugowanie testu jest opisane w części [Debugowanie](#debugging).

## Debugowanie

Go jest debugowany za pomocą [Delve](https://github.com/go-delve/delve), debugera,
którego używa rozszerzenie Go dla VS Code. Debuguj plik Go poleceniem **Debugowanie: Start / Kontynuuj**
(`debug.start`: `C-c C-d d` w mapie klawiszy Emacs, F5 w mapach klawiszy VS Code, CUA i
Sublime Text, Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) albo
**Debuguj plik** w menu kontekstowym edytora:

- Plik modułu (`go.mod` w jego folderze lub wyżej) debuguje swój
  **pakiet**, tak jak uruchamia go `go run .`.
- Plik spoza jakiegokolwiek modułu jest debugowany samodzielnie, tak jak uruchamia go `go run file.go`.
- W pliku `_test.go` Debugowanie i **Debuguj test przy kursorze**
  (`test.debugAtCaret`) uruchamiają osobno funkcję testową, w której jest kursor
  (funkcja `Benchmark…` działa samodzielnie jako benchmark), a każdy test
  pakietu, gdy kursor jest poza funkcją testową.

**Uruchom ponownie** uruchamia ten sam program lub test jeszcze raz, niezależnie od tego, gdzie jest
wtedy kursor. Argumenty ustawione przez **Plik: Uruchom z argumentami…** (`file.runWithArgs`)
są przekazywane programowi lub binarce testowej.

Delve sam buduje program, z wyłączonymi optymalizacjami, używając `go`, które uruchamia
[narzędzie budowania Go](/docs/build-tools). Buduje z plików na dysku, więc
Debugowanie i Uruchom ponownie najpierw zapisują edytowane pliki Go pakietu. Jego build trafia do
folderu tymczasowego, więc w Twoim pakiecie nie zostaje plik `__debug_bin`.
Wyjście programu trafia do konsoli debugowania.

- **Punkty przerwania** przyjmują warunki, liczniki trafień i komunikaty dziennika. Wiersz, który
  zawiera tylko komentarz, nie przyjmuje żadnego.
- **Praca krokowa**, **Zmienne**, **Obserwowane**, wartości po najechaniu i wartości w wierszu
  działają. Struktura, wycinek lub mapa rozwija się do swoich pól lub elementów.
- **Gorutyny to wątki.** Lista wątków stosu wywołań i
  [widok Wątki](/docs/debugging-threads#threads-view) nazywają każdą z nich, na przykład
  `[Go 6] main.restock.func1`. Delve wyświetla co najwyżej 1024 gorutyny. Zobacz
  [Gorutyny](#goroutines), aby dowiedzieć się, które są wyświetlane.
- **Panika** zatrzymuje program tam, gdzie wystąpiła. Delve robi to sam,
  więc Go nie ma [punktów przerwania na wyjątkach](/docs/debugging-breakpoints#exception-breakpoints) do wyboru.

![restock.go wstrzymany w wierszu 16, restocked++, wewnątrz gorutyny uruchomionej przez restock, z wartościami w wierszach powyżej, a pod spodem okno Debugowanie: widok Wątki z gorutynami programu, takimi jak [Go 1] sync.runtime_SemacquireWaitGroup, gorutyny runtime.gopark i zawieszona main.restock.func1, Zmienne z w, mu, restocked i wg oraz wyjście programu w konsoli](/screenshots/docs/debug-go-goroutines.png "Program Go zatrzymany w gorutynie: każda gorutyna jest wątkiem w widoku Wątki.")

[Dołącz do procesu](/docs/debugging-sessions#attach-to-process) dołącza Delve do programu Go, który
już działa, w Linuksie i macOS. Zatrzymaj pozostawia ten program uruchomiony.
[Dołącz do zdalnego Delve](/docs/debugging-sessions#attach-to-a-remote-go-program) debuguje program Go
działający pod bezgłowym serwerem Delve (`dlv debug --headless --listen=:2345`) na innym komputerze lub w
kontenerze, podobnie jak konfiguracja `go` w launch.json z `"mode": "remote"`.
[Otwórz zrzut pamięci](/docs/debugging-sessions#opening-a-core-dump) otwiera w Delve zrzut pamięci pozostawiony przez program Go,
który uległ awarii.

### Gorutyny

Widok Wątki wyświetla gorutyny twojego programu. Własne gorutyny środowiska uruchomieniowego, takie jak
procesy robocze odśmiecacza, finalizator i scavenger, są pomijane.
Gorutyna uruchomiona z etykietami pprof (`pprof.Do`) pokazuje je w swojej nazwie:
`[Go 20 job:resize-0] main.worker`.

Kliknij prawym przyciskiem widok Wątki, aby użyć:

- **Ukryj gorutyny środowiska uruchomieniowego** (`debug.toggleRuntimeGoroutines`): odznacz, aby
  znów wyświetlać gorutyny środowiska uruchomieniowego.
- **Filtruj gorutyny…** (`debug.filterGoroutines`): wyświetla tylko gorutyny,
  które zachowuje własny filtr Delve, na przykład `-with label job=*`,
  `-without go runtime.*` lub `-with user`. Pusty wyświetla każdą gorutynę.

Oba działają od razu na uruchomiony program i są zapamiętywane. Filtr może pominąć
gorutynę, na której program się zatrzymał.

**Gorutyny Go** w **Ustawienia → Debugowanie** zawiera te same opcje:
**Ukryj gorutyny środowiska uruchomieniowego** (włączone), **Etykiety pprof w nazwach** (`*` dla każdej
etykiety lub klucze do pokazania, na przykład `job, region`; puste nie pokazuje żadnej, od
następnej sesji) oraz **Filtr gorutyn**.

## Instalowanie Delve

Delve nie jest dołączony. Editora znajduje `dlv` tak, jak ustawiono na karcie **Go (Delve)** w
**Ustawienia → Debugowanie**, w przeciwnym razie w PATH, a dalej tam, gdzie umieszcza go `go install`
(`$GOBIN`, `$GOPATH/bin` lub `~/go/bin`), więc Delve zainstalowany podczas działania Editory
też zostanie znaleziony. Przycisk **Zainstaluj…** na karcie uruchamia
`go install github.com/go-delve/delve/cmd/dlv@latest`, co wymaga Go. Bez
Delve Debugowanie podaje *Nie znaleziono Delve (dlv)* i jak go zdobyć. Przełącznik
karty, **Włącz debugowanie Go (Delve)**, jest domyślnie włączony, a
[Doctor](/docs/doctor) sprawdza obecność Delve.
