---
title: "Rust"
description: "rust-analyzer, uruchamianie programów i testów Rust przez Cargo oraz debugowanie Rust za pomocą CodeLLDB: wartości Rust i paniki."
source: d4193b5a4da5
---

Rust dostaje analizę kodu od `rust-analyzer`, uruchamia i testuje przez Cargo
i jest debugowany za pomocą CodeLLDB.

## Serwer języka

Serwerem języka Rust jest `rust-analyzer`. Editora znajduje go w PATH lub
instaluje go za ciebie; zobacz [serwery języka](/docs/lsp#servers-are-auto-detected-never-bundled).

W projekcie serwer pliku Rust startuje w jego obszarze roboczym Cargo:
najbardziej zewnętrznym folderze nad plikiem, wewnątrz projektu, którego `Cargo.toml` ma
tabelę `[workspace]`. Bez niej startuje we własnym crate pliku,
najbliższym `Cargo.toml` nad nim. Dzięki temu crate zagnieżdżony głęboko w projekcie, taki jak
`services/api`, też dostaje analizę kodu, a wszystkie pliki jednego crate lub
obszaru roboczego dzielą jeden serwer.

## Uruchamianie

**Uruchom plik** (`file.run`: `C-c r` w mapie klawiszy Emacs, Ctrl+Shift+B (⌘⇧B w macOS) w VS Code) uruchamia plik Rust, który
ma `fn main`, z jego pakietu Cargo, najbliższego `Cargo.toml` nad nim.
Plik spoza pakietu się nie uruchamia; pasek stanu o tym informuje. Editora zapisuje
edytowane pliki Rust pakietu, uruchamia `cargo build` (`cargo build --example name`
dla pliku w `examples/`) w folderze pakietu, a potem uruchamia program zbudowany
z tego pliku: program z `src/bin/` lub przykład według własnego pliku, w przeciwnym razie
główny program pakietu. Build i wyjście programu płyną do
okna **Uruchamianie**.

Build uruchamia skrypty `build.rs` i makra proceduralne pakietu i
jego zależności, więc pierwszy build w folderze prosi o
[zaufanie do folderu](/docs/trusted-folders); odmowa niczego nie buduje.
**Plik: Uruchom z argumentami…** (`file.runWithArgs`) pyta o argumenty
programu; są zapamiętywane dla tego pliku i używane przy każdym kolejnym Uruchom plik.

## Testy

**Uruchom test przy kursorze** (`test.runAtCaret`) w funkcji `#[test]` (lub
`#[tokio::test]` i podobnych) buduje binarkę testową (`cargo test --no-run`,
z `--test name` dla testu integracyjnego w `tests/`) i uruchamia tylko ten test,
dokładnie według jego ścieżki. Jego wyjście trafia do okna Uruchamianie.

**Uruchom testy** (`test.run`) w projekcie Cargo uruchamia `cargo test` i wypełnia
okno [Wyniki testów](/docs/test-runner), w którym nieudane testy można
uruchomić ponownie. Debugowanie testu jest opisane w części [Debugowanie](#debugging).

## Debugowanie

Rust jest debugowany za pomocą [CodeLLDB](https://github.com/vadimcn/codelldb), LLDB
z formaterami Rust, tak jak debuguje go VS Code z rust-analyzer. Plik Rust jest
debugowany ze swojego pakietu Cargo, najbliższego `Cargo.toml` nad nim; poza
pakietem Debugowanie o tym informuje. **Debugowanie: Start / Kontynuuj** (`debug.start`:
`C-c C-d d` w mapie klawiszy Emacs, F5 w mapach klawiszy VS Code, CUA i Sublime Text,
Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) lub **Debuguj plik** w menu kontekstowym edytora debuguje, zależnie
od tego, gdzie jest kursor:

- w funkcji `#[test]` (lub `#[tokio::test]` i podobnych): tylko ten test,
  w jego binarce testowej. **Debuguj test przy kursorze** (`test.debugAtCaret`) robi to
  samo.
- w pliku testu integracyjnego (`tests/*.rs`), poza testem: wszystkie jego testy.
- w pliku z `examples/`: ten przykład.
- w każdym innym miejscu: program pakietu. W bibliotece bez programu
  testy pliku.

Cargo najpierw buduje, w konsoli debugowania, po tym, jak Editora zapisze edytowane
pliki Rust pakietu. Build uruchamia skrypty `build.rs` i makra proceduralne
pakietu i jego zależności, więc pierwszy build w folderze prosi o
[zaufanie do folderu](/docs/trusted-folders), tak jak zadanie Cargo;
odmowa niczego nie buduje. Zatrzymaj kończy build, a nieudany build niczego
nie uruchamia. Następnie CodeLLDB debuguje program lub binarkę testową zbudowaną przez Cargo, z
argumentami ustawionymi przez **Plik: Uruchom z argumentami…**. **Uruchom ponownie** buduje i uruchamia
ten sam program lub test jeszcze raz.

- **Wartości** są pokazywane jako wartości Rust: `String` lub `&str` czyta się jako jego tekst, a
  `Vec` lub `HashMap` rozwija się do swoich elementów.
- **Panika** zatrzymuje program tam, gdzie wystąpiła:
  [punkt przerwania na wyjątku](/docs/debugging-breakpoints#exception-breakpoints) **Rust: on panic** jest domyślnie włączony.
- **Punkty przerwania** przyjmują warunki, liczniki trafień i komunikaty dziennika, a
  **praca krokowa**, **Obserwowane** i [widok Wątki](/docs/debugging-threads#threads-view) działają.
- Przy włączonych [danych wejściowych programu](/docs/debugging#program-input-in-the-debug-console) Editora uruchamia
  program dla CodeLLDB, więc program czyta wiersze wpisane w konsoli
  debugowania.
- [Widoki Deasemblacja i Pamięć](/docs/debugging-threads#disassembly-and-memory) pokazują
  kod maszynowy i pamięć programu oraz pozwalają wykonywać krok po instrukcji.

![shelf.rs wstrzymany w wierszu 49, total += subtotal, z wartościami w wierszach powyżej, takimi jak item: {sku:"A-2", name:"Notebook", quantity:3, …}, a pod spodem okno Debugowanie: stos wywołań w shelf::shelf::checkout oraz Zmienne z lines, Vec\<String\> o rozmiarze 2 rozwiniętym do "A-1  Pencil …" i "A-2  Notebook …", potem total, item i discount = None](/screenshots/docs/debug-rust-values.png "Program Rust w punkcie przerwania: Vec rozwija się do swoich elementów, a każdy String czyta się jako jego tekst.")

[Dołącz do procesu](/docs/debugging-sessions#attach-to-process) dołącza CodeLLDB do programu Rust,
który już działa, w Linuksie, jeśli został zbudowany z informacjami debugowania.
Zatrzymaj pozostawia ten program uruchomiony.
[Dołącz do zdalnego programu](/docs/debugging-sessions#attach-to-a-remote-program) debuguje
program Rust działający pod `gdbserver` na innym komputerze lub w kontenerze.
[Otwórz zrzut pamięci](/docs/debugging-sessions#opening-a-core-dump)
otwiera w CodeLLDB zrzut pamięci pozostawiony przez program Rust, który uległ awarii.

## Instalowanie CodeLLDB

CodeLLDB nie jest dołączony. Editora znajduje go tak, jak ustawiono na karcie **Rust, C i C++
(CodeLLDB)** w **Ustawienia → Debugowanie** (program `codelldb` lub
folder rozpakowanego rozszerzenia CodeLLDB), w przeciwnym razie we własnej instalacji, dalej w
rozszerzeniu CodeLLDB dla VS Code (`vadimcn.vscode-lldb`), a w ostateczności w PATH.
Przycisk **Zainstaluj…** na karcie pobiera CodeLLDB 1.12.3, wydanie testowane z Editorą,
dla Linuksa, macOS lub Windows, sprawdza jego sumę kontrolną SHA-256 i rozpakowuje go do
twojego folderu konfiguracji. Cargo i Rust pochodzą z rustup; Editora ich nie
instaluje. Przełącznik karty, **Włącz debugowanie Rusta (CodeLLDB)**, jest domyślnie
włączony, a [Doctor](/docs/doctor) sprawdza obecność CodeLLDB.
