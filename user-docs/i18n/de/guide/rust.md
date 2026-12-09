---
title: Rust
description: "rust-analyzer, Rust-Programme und -Tests mit Cargo ausführen und Rust mit CodeLLDB debuggen: Rust-Werte und Panics."
source: d4193b5a4da5
---

Rust bekommt seine Code-Intelligenz von `rust-analyzer`, läuft und testet mit Cargo
und debuggt mit CodeLLDB.

## Sprachserver

Der Sprachserver von Rust ist `rust-analyzer`. Editora findet ihn im PATH oder
installiert ihn für Sie; siehe [Sprachserver](/docs/lsp#servers-are-auto-detected-never-bundled).

In einem Projekt startet der Server einer Rust-Datei in ihrem Cargo-Workspace: dem
äußersten Ordner über der Datei, innerhalb des Projekts, dessen `Cargo.toml` eine
`[workspace]`-Tabelle hat. Gibt es keinen, startet er im eigenen Crate der Datei, der
nächstgelegenen `Cargo.toml` über ihr. So bekommt auch ein Crate, das tief in einem Projekt steckt, etwa
`services/api`, Code-Intelligenz, und alle Dateien eines Crates oder
Workspaces teilen sich einen Server.

## Ausführen

**Datei ausführen** (`file.run`: `C-c r` in der Emacs-Tastaturbelegung, Ctrl+Shift+B (⌘⇧B unter macOS) in VS Code) führt eine Rust-Datei aus, die
ein `fn main` hat, aus ihrem Cargo-Paket, der nächstgelegenen `Cargo.toml` über ihr. Eine
Datei außerhalb eines Pakets wird nicht ausgeführt; die Statuszeile sagt das. Editora speichert die
bearbeiteten Rust-Dateien des Pakets, führt `cargo build` (`cargo build --example name`
für eine Datei in `examples/`) im Ordner des Pakets aus und führt dann das Programm aus, das
aus dieser Datei gebaut wurde: ein Programm in `src/bin/` oder ein Beispiel über seine eigene Datei, sonst
das Hauptprogramm des Pakets. Der Build und die Ausgabe des Programms laufen in
das Fenster **Ausführen**.

Ein Build führt die `build.rs`-Skripte und prozeduralen Makros des Pakets und
seiner Abhängigkeiten aus, daher bittet Sie der erste in einem Ordner,
[dem Ordner zu vertrauen](/docs/trusted-folders); lehnen Sie ab, wird nichts gebaut.
**Datei: Mit Argumenten ausführen…** (`file.runWithArgs`) fragt nach den Argumenten
des Programms; sie werden für diese Datei gespeichert und von jedem späteren Datei ausführen verwendet.

## Tests

**Test an Cursorposition ausführen** (`test.runAtCaret`) in einer `#[test]`-Funktion (oder
`#[tokio::test]` und dergleichen) baut die Test-Binärdatei (`cargo test --no-run`,
mit `--test name` für einen Integrationstest in `tests/`) und führt genau diesen Test
allein aus, über seinen Pfad. Seine Ausgabe geht in das Fenster Ausführen.

**Tests ausführen** (`test.run`) in einem Cargo-Projekt führt `cargo test` aus und füllt das
Fenster [Testergebnisse](/docs/test-runner), in dem fehlgeschlagene Tests
erneut ausgeführt werden können. Das Debuggen eines Tests ist unter [Debuggen](#debugging) beschrieben.

## Debuggen

Rust wird mit [CodeLLDB](https://github.com/vadimcn/codelldb) debuggt, LLDB
mit den Formatierern von Rust, so wie VS Code es mit rust-analyzer debuggt. Eine Rust-Datei wird
aus ihrem Cargo-Paket debuggt, der nächstgelegenen `Cargo.toml` über ihr; außerhalb eines
Pakets sagt Debuggen das. **Debuggen: Starten / Fortsetzen** (`debug.start`:
`C-c C-d d` in der Emacs-Tastaturbelegung, F5 in den Tastaturbelegungen VS Code, CUA und Sublime Text,
Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) oder **Datei debuggen** im Kontextmenü des Editors debuggt, je
nachdem, wo der Cursor steht:

- in einer `#[test]`-Funktion (oder `#[tokio::test]` und dergleichen): diesen Test allein,
  in seiner Test-Binärdatei. **Test an Cursorposition debuggen** (`test.debugAtCaret`) tut
  dasselbe.
- in einer Integrationstest-Datei (`tests/*.rs`), außerhalb eines Tests: alle ihre Tests.
- in einer Datei von `examples/`: dieses Beispiel.
- überall sonst: das Programm des Pakets. In einer Bibliothek ohne Programm die
  Tests der Datei.

Cargo baut zuerst, in der Debug-Konsole, nachdem Editora die bearbeiteten Rust-Dateien des Pakets
gespeichert hat. Ein Build führt die `build.rs`-Skripte und prozeduralen Makros
des Pakets und seiner Abhängigkeiten aus, daher bittet Sie der erste in einem Ordner,
[dem Ordner zu vertrauen](/docs/trusted-folders), wie eine Cargo-Aufgabe;
lehnen Sie ab, wird nichts gebaut. Stoppen beendet den Build, und ein fehlgeschlagener Build startet
nichts. CodeLLDB debuggt dann das Programm oder die Test-Binärdatei, die Cargo gebaut hat, mit den
Argumenten, die mit **Datei: Mit Argumenten ausführen…** gesetzt wurden. **Neu starten** baut und führt
dasselbe Programm oder denselben Test erneut aus.

- **Werte** erscheinen als Rust-Werte: Ein `String` oder ein `&str` liest sich als sein Text, und
  ein `Vec` oder eine `HashMap` klappt zu ihren Elementen auf.
- **Eine Panic** hält das Programm dort an, wo sie auftrat: Der
  [Ausnahme-Haltepunkt](/docs/debugging-breakpoints#exception-breakpoints) **Rust: on panic** ist standardmäßig an.
- **Haltepunkte** nehmen Bedingungen, Trefferzahlen und Protokollmeldungen an, und
  **schrittweise Ausführung**, **Überwachungen** und die [Threads-Ansicht](/docs/debugging-threads#threads-view) funktionieren.
- Mit eingeschalteter [Programmeingabe](/docs/debugging#program-input-in-the-debug-console) startet Editora
  das Programm für CodeLLDB, sodass das Programm Zeilen liest, die in die Debug-Konsole
  getippt werden.
- Die [Ansichten Disassembly und Speicher](/docs/debugging-threads#disassembly-and-memory) zeigen den
  Maschinencode und den Speicher des Programms und gehen Anweisung für Anweisung vor.

![shelf.rs angehalten in Zeile 49, total += subtotal, mit Inline-Werten wie item: {sku:"A-2", name:"Notebook", quantity:3, …} in den Zeilen darüber, und darunter das Debug-Fenster: die Aufrufliste bei shelf::shelf::checkout und Variablen mit lines, einem Vec\<String\> der Größe 2, aufgeklappt zu "A-1  Pencil …" und "A-2  Notebook …", dann total, item und discount = None](/screenshots/docs/debug-rust-values.png "Ein Rust-Programm an einem Haltepunkt: Ein Vec klappt zu seinen Elementen auf, und jeder String liest sich als sein Text.")

[An Prozess anhängen](/docs/debugging-sessions#attach-to-process) hängt CodeLLDB an ein Rust-Programm an,
das bereits läuft, unter Linux, wenn es mit Debug-Informationen gebaut wurde.
Stoppen lässt dieses Programm weiterlaufen.
[An entferntes Programm anhängen](/docs/debugging-sessions#attach-to-a-remote-program) debuggt ein
Rust-Programm unter `gdbserver` auf einem anderen Rechner oder in einem Container.
[Core-Dump öffnen](/docs/debugging-sessions#opening-a-core-dump)
öffnet den Core, den ein abgestürztes Rust-Programm hinterlassen hat, in CodeLLDB.

## CodeLLDB installieren

CodeLLDB wird nicht mitgeliefert. Editora findet es so, wie es auf der Karte **Rust, C und C++
(CodeLLDB)** unter **Einstellungen → Debuggen** gesetzt ist (das Programm `codelldb` oder der
Ordner einer entpackten CodeLLDB-Erweiterung), sonst in seiner eigenen Installation, sonst in der
CodeLLDB-Erweiterung von VS Code (`vadimcn.vscode-lldb`), sonst im PATH. **Installieren…**
auf der Karte lädt CodeLLDB 1.12.3 herunter, die mit Editora getestete Version,
für Linux, macOS oder Windows, prüft seine SHA-256-Prüfsumme und entpackt es in
Ihren Konfigurationsordner. Cargo und Rust kommen von rustup; Editora installiert
sie nicht. Der Schalter der Karte, **Rust-Debuggen (CodeLLDB) aktivieren**, ist standardmäßig
an, und [Doctor](/docs/doctor) prüft auf CodeLLDB.
