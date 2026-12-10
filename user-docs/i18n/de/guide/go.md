---
title: Go
description: "gopls, Go-Programme und -Tests ausführen und Go mit Delve debuggen: Goroutinen, Tests und Core-Dumps."
source: 56b0e4955184
---

Go bekommt seine Code-Intelligenz von `gopls`, läuft und testet mit dem Befehl `go`
und debuggt mit Delve.

## Sprachserver

Der Sprachserver von Go ist `gopls`. Editora findet ihn im PATH oder installiert ihn
für Sie; siehe [Sprachserver](/docs/lsp#servers-are-auto-detected-never-bundled).

## Ausführen

**Datei ausführen** (`file.run`: `C-c r` in der Emacs-Tastaturbelegung, Ctrl+Shift+B (⌘⇧B unter macOS) in VS Code) führt eine Go-Datei aus, die
`package main` und ein `func main()` hat. Editora speichert die Datei und die anderen
bearbeiteten Go-Dateien des Moduls, baut dann das Programm mit `go build` in seinen Cache-Ordner
und führt es im Ordner der Datei aus:

- Eine Datei eines Moduls (eine `go.mod` in ihrem Ordner oder darüber) baut ihr
  **Paket**, wie `go run .` es tut.
- Eine Datei außerhalb jedes Moduls wird allein gebaut, wie `go run file.go` es tut.

Der Build-Befehl und die Ausgabe des Programms laufen in das Fenster **Ausführen**.
**Datei: Mit Argumenten ausführen…** (`file.runWithArgs`) fragt nach den Argumenten des Programms;
sie werden für diese Datei gespeichert und von jedem späteren Datei ausführen verwendet.
**Letzten wiederholen** baut und führt es erneut aus. Go-Builds fragen nicht, ob Sie
[dem Ordner vertrauen](/docs/trusted-folders). Eine Datei auf einem
[Remote-Host](/docs/remote) wird nicht ausgeführt.

## Tests

In einer `_test.go`-Datei baut **Test an Cursorposition ausführen** (`test.runAtCaret`) die
Test-Binärdatei des Pakets (`go test -c`) und führt die Testfunktion aus, in der der Cursor
steht (`-test.run ^Name$ -test.v`), oder jeden Test des Pakets, wenn der Cursor
außerhalb einer Testfunktion steht. Eine `Benchmark…`-Funktion läuft allein als Benchmark
(`-test.run ^$ -test.bench ^Name$`). Ihre Ausgabe geht in das Fenster Ausführen.
**Letzten wiederholen** führt denselben Test erneut aus. Datei ausführen auf einer `_test.go`-Datei führt
die Tests des Pakets aus.

**Tests ausführen** (`test.run`) in einem Go-Modul führt `go test -json ./...` aus und füllt
das Fenster [Testergebnisse](/docs/test-runner), in dem fehlgeschlagene Tests
erneut ausgeführt werden können. Das Debuggen eines Tests ist unter [Debuggen](#debugging) beschrieben.

## Debuggen

Go wird mit [Delve](https://github.com/go-delve/delve) debuggt, dem Debugger,
den die Go-Erweiterung von VS Code verwendet. Debuggen Sie eine Go-Datei mit **Debuggen: Starten / Fortsetzen**
(`debug.start`: `C-c C-d d` in der Emacs-Tastaturbelegung, F5 in den Tastaturbelegungen VS Code, CUA und
Sublime Text, Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) oder mit
**Datei debuggen** im Kontextmenü des Editors:

- Eine Datei eines Moduls (eine `go.mod` in ihrem Ordner oder darüber) debuggt ihr
  **Paket**, so wie `go run .` es ausführt.
- Eine Datei außerhalb jedes Moduls wird allein debuggt, so wie `go run file.go` sie ausführt.
- In einer `_test.go`-Datei führen Debuggen und **Test an Cursorposition debuggen**
  (`test.debugAtCaret`) die Testfunktion, in der der Cursor steht, für sich aus
  (eine `Benchmark…`-Funktion läuft allein als Benchmark), und jeden Test des
  Pakets, wenn der Cursor außerhalb einer Testfunktion steht.

**Neu starten** führt dasselbe Programm oder denselben Test erneut aus, wo auch immer der Cursor
dann steht. Die mit **Datei: Mit Argumenten ausführen…** (`file.runWithArgs`) gesetzten Argumente
werden an das Programm oder an die Test-Binärdatei übergeben.

Delve baut das Programm selbst, mit ausgeschalteten Optimierungen, und verwendet dabei das `go`, das das
[Build-Werkzeug Go](/docs/build-tools) ausführt. Es baut aus den Dateien auf der Festplatte, daher
speichern Debuggen und Neu starten zuerst die bearbeiteten Go-Dateien des Pakets. Sein Build landet im
temporären Ordner, sodass keine Datei `__debug_bin` in Ihrem Paket zurückbleibt. Die
Ausgabe des Programms erreicht die Debug-Konsole.

- **Haltepunkte** nehmen Bedingungen, Trefferzahlen und Protokollmeldungen an. Eine Zeile, die
  nur einen Kommentar enthält, nimmt keinen an.
- **Schrittweise Ausführung**, **Variablen**, **Überwachungen**, Hover-Werte und Inline-Werte
  funktionieren. Ein Struct, ein Slice oder eine Map klappt zu seinen Feldern oder Elementen auf.
- **Goroutinen sind Threads.** Die Thread-Liste der Aufrufliste und die
  [Threads-Ansicht](/docs/debugging-threads#threads-view) benennen jede, etwa
  `[Go 6] main.restock.func1`. Delve listet höchstens 1024 Goroutinen. Unter
  [Goroutinen](#goroutines) steht, welche aufgeführt werden.
- **Eine Panic** hält das Programm dort an, wo sie auftrat. Delve tut das von sich aus,
  daher hat Go keine [Ausnahme-Haltepunkte](/docs/debugging-breakpoints#exception-breakpoints) zur Auswahl.

![restock.go angehalten in Zeile 16, restocked++, in einer Goroutine, die restock startet, mit Inline-Werten in den Zeilen darüber, und darunter das Debug-Fenster: die Threads-Ansicht mit den Goroutinen des Programms, etwa [Go 1] sync.runtime_SemacquireWaitGroup, solche mit runtime.gopark und die angehaltene main.restock.func1, Variablen mit w, mu, restocked und wg, und die Ausgabe des Programms in der Konsole](/screenshots/docs/debug-go-goroutines.png "Ein Go-Programm, angehalten in einer Goroutine: Jede Goroutine ist ein Thread in der Threads-Ansicht.")

[An Prozess anhängen](/docs/debugging-sessions#attach-to-process) hängt Delve an ein Go-Programm an, das
bereits läuft, unter Linux und macOS. Stoppen lässt dieses Programm weiterlaufen.
[An entferntes Delve anhängen](/docs/debugging-sessions#attach-to-a-remote-go-program) debuggt ein Go-Programm
unter dem Headless-Server von Delve (`dlv debug --headless --listen=:2345`) auf einem anderen Rechner oder in einem
Container, ebenso eine `go`-Konfiguration in launch.json mit `"mode": "remote"`.
[Core-Dump öffnen](/docs/debugging-sessions#opening-a-core-dump) öffnet den Core, den ein abgestürztes Go-Programm
hinterlassen hat, in Delve.

### Goroutinen

Die Threads-Ansicht listet die Goroutinen Ihres Programms. Die eigenen der Laufzeit, etwa
die Worker des Garbage Collectors, der Finalizer und der Scavenger, werden weggelassen.
Eine Goroutine, die unter pprof-Labels (`pprof.Do`) gestartet wurde, zeigt sie in ihrem Namen:
`[Go 20 job:resize-0] main.worker`.

Ein Rechtsklick in die Threads-Ansicht bietet:

- **Laufzeit-Goroutinen ausblenden** (`debug.toggleRuntimeGoroutines`): Entfernen Sie das Häkchen, um
  die Goroutinen der Laufzeit wieder aufzulisten.
- **Goroutinen filtern…** (`debug.filterGoroutines`): Listet nur die Goroutinen,
  die der eigene Filter von Delve behält, etwa `-with label job=*`,
  `-without go runtime.*` oder `-with user`. Leer listet jede Goroutine.

Beides gilt sofort für das laufende Programm und wird gespeichert. Ein Filter kann
die Goroutine weglassen, an der das Programm angehalten hat.

**Go-Goroutinen** unter **Einstellungen → Debuggen** enthält dieselben Optionen:
**Laufzeit-Goroutinen ausblenden** (an), **pprof-Labels in Namen** (`*` für jedes
Label oder die anzuzeigenden Schlüssel, etwa `job, region`; leer zeigt keine, ab der
nächsten Sitzung) und **Goroutinen-Filter**.

## Delve installieren

Delve wird nicht mitgeliefert. Editora findet `dlv` so, wie es auf der Karte **Go (Delve)** unter
**Einstellungen → Debuggen** gesetzt ist, sonst im PATH, sonst dort, wo `go install` es ablegt
(`$GOBIN`, `$GOPATH/bin` oder `~/go/bin`), sodass auch ein Delve gefunden wird, das installiert wird,
während Editora läuft. **Installieren…** auf der Karte führt
`go install github.com/go-delve/delve/cmd/dlv@latest` aus, was Go braucht. Ohne
Delve sagt Debuggen *Delve (dlv) wurde nicht gefunden* und wie man es bekommt. Der Schalter
der Karte, **Go-Debuggen (Delve) aktivieren**, ist standardmäßig an, und
[Doctor](/docs/doctor) prüft auf Delve.
