---
title: "C & C++"
description: "clangd, uruchamianie programów C i C++ oraz testów GoogleTest, Catch2 i doctest, a także debugowanie za pomocą CodeLLDB lub GDB."
source: 0a7768471bfd
---

C i C++ dostają analizę kodu od `clangd`, uruchamiają programy i testy
z CMake, Make lub pojedynczego pliku i są debugowane za pomocą CodeLLDB lub GDB.

## Serwer języka

Serwerem języka C i C++ jest `clangd`. Editora znajduje go w PATH lub
instaluje go za ciebie; zobacz [serwery języka](/docs/lsp#servers-are-auto-detected-never-bundled).

## Uruchamianie

**Uruchom plik** (`file.run`: `C-c r` w mapie klawiszy Emacs, Ctrl+Shift+B (⌘⇧B w macOS) w VS Code) na pliku C lub C++ z
`main` buduje program tak, jak buduje go [Debuguj plik](#debugging) (CMake, Make
lub sam plik), z tym samym pytaniem o zaufanie, a potem uruchamia go w oknie
**Uruchamianie** z argumentami ustawionymi przez **Plik: Uruchom z argumentami…**
(`file.runWithArgs`). Plik testów uruchamia swoje testy (zobacz [Testy](#tests)).

## Testy

Plik C lub C++, który dołącza GoogleTest (`gtest/gtest.h`, `gmock/gmock.h`),
Catch2 (`catch2/catch_…` lub `catch.hpp` z Catch2 2) albo doctest
(`doctest/doctest.h`, `doctest.h`), jest plikiem testów. Każdy test ma ▶ na
marginesie, a pierwszy wiersz ma jeden dla całego pliku:

- **GoogleTest:** `TEST`, `TEST_F`, `TEST_P` (każda wartość, z którą jest
  instancjonowany), `TYPED_TEST` i `TYPED_TEST_P`.
- **Catch2:** `TEST_CASE`, `TEST_CASE_METHOD`, `SCENARIO`, `SCENARIO_METHOD`
  i szablonowe przypadki testowe (każdy typ).
- **doctest:** `TEST_CASE`, `TEST_CASE_FIXTURE`, `SCENARIO` i
  `TEST_CASE_TEMPLATE`.

Test utworzony przez własne makro twojego projektu nie jest widoczny.

Jego program jest budowany tak, jak buduje go [Debuguj plik](#debugging) (CMake, Make lub
sam plik), a potem uruchamiany z własnym filtrem testu: `--gtest_filter` dla
GoogleTest, nazwą testu jako specyfikacją testu Catch2, `--test-case` dla doctest.

- **Uruchom plik** i ▶ pierwszego wiersza uruchamiają każdy test programu.
- **Uruchom test przy kursorze** (`test.runAtCaret`) i ▶ testu uruchamiają ten test; gdy
  kursor jest poza wszystkimi testami, uruchamiane są wszystkie testy.
- **Debuguj test przy kursorze** (`test.debugAtCaret`) i **Debuguj ten test** w menu
  ▶ debugują program na CodeLLDB lub GDB, uruchomiony z filtrem testu.

Wyniki wypełniają [Wyniki testów](/docs/test-runner): każdy test
zaliczony, niezaliczony lub pominięty, nieudane sprawdzenie z wartościami i sekcją oraz
wiersz, który otwiera wiersz, w którym wystąpił błąd. **Uruchom testy ponownie**, **Uruchom ponownie nieudane testy** i
**Uruchom ten test ponownie** najpierw ponownie budują program. Editora nie instaluje
frameworków testowych; znajduje je `find_package` z CMake (lub twój Makefile).
CTest nie jest uruchamiany: program testowy działa bezpośrednio.

## Debugowanie

C i C++ są debugowane tym samym [CodeLLDB](/docs/rust#debugging) co Rust lub
za pomocą GDB, jeśli go wybierzesz. **Debugowanie: Start / Kontynuuj** (`debug.start`:
`C-c C-d d` w mapie klawiszy Emacs, F5 w mapach klawiszy VS Code, CUA i Sublime Text,
Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) lub **Debuguj plik** w menu kontekstowym edytora najpierw buduje program,
w konsoli debugowania, po tym, jak Editora zapisze edytowane pliki C i C++
projektu:

- **W projekcie CMake** (`CMakeLists.txt` w folderze pliku lub wyżej)
  konfiguruje build Debug w `build/editora-debug` i go buduje, a potem
  debuguje program, którego źródła zawierają plik, a w przeciwnym razie jedyny
  program projektu.
- **W projekcie Make** (najbliższy plik makefile nad plikiem) uruchamia `make`
  w tym folderze, a potem debuguje zbudowany program: ten nazwany od
  pliku, w folderze lub w jego `bin/` lub `build/`, w przeciwnym razie jedyny, a w ostateczności
  najnowszy.
- **Plik spoza projektu** jest kompilowany przez `cc` lub `c++` dla C++, z
  `-g -O0`, do folderu pamięci podręcznej Editory. Plik nagłówkowy spoza projektu prosi o
  otwarcie zamiast niego pliku źródłowego.

CMake i Make uruchamiają własny kod projektu, więc pierwszy build prosi o
[zaufanie do folderu](/docs/trusted-folders), tak jak Maven i Cargo.
Pojedynczy plik kompilowany przez `cc` o nic nie pyta. Nieudany build niczego nie uruchamia.
**Uruchom ponownie** buduje ponownie, a argumenty ustawione przez **Plik: Uruchom z
argumentami…** są przekazywane programowi.

- **Wartości:** `std::string` czyta się jako jego tekst, a `std::vector` i
  `std::map` rozwijają się do swoich elementów.
- **Rzucony wyjątek C++** zatrzymuje program tam, gdzie został rzucony:
  [punkt przerwania na wyjątku](/docs/debugging-breakpoints#exception-breakpoints) **C++: on throw** jest domyślnie
  włączony.
- **Punkty przerwania**, **praca krokowa**, **Obserwowane**,
  [widok Wątki](/docs/debugging-threads#threads-view) oraz
  [widoki Deasemblacja i Pamięć](/docs/debugging-threads#disassembly-and-memory) działają.

[Dołącz do procesu](/docs/debugging-sessions#attach-to-process) wyświetla działające programy C i C++ zbudowane
z informacjami debugowania, w Linuksie, i dołącza CodeLLDB do wybranego.
[Otwórz zrzut pamięci](/docs/debugging-sessions#opening-a-core-dump) otwiera zrzut pamięci programu, który uległ awarii, w
CodeLLDB. [Dołącz do zdalnego programu](/docs/debugging-sessions#attach-to-a-remote-program)
debuguje program działający pod `gdbserver` na innym komputerze, w kontenerze lub na
płytce. Z GDB **Nagrywaj wykonanie** pozwala
[cofać się krokami](/docs/debugging-values#stepping-backward) przez to, co program właśnie zrobił.

## Instalowanie debugera

CodeLLDB instaluje się z karty **Rust, C i C++ (CodeLLDB)** w
**Ustawienia → Debugowanie**, jak opisano na
[stronie Rust](/docs/rust#installing-codelldb). Ta sama karta ma przełącznik
**Włącz debugowanie C i C++ (CodeLLDB)**, domyślnie włączony, oraz **Debugger C i
C++**, który wybiera **CodeLLDB** lub **GDB**. GDB debuguje przez własny
tryb Debug Adapter Protocol (`gdb -i dap`), który wymaga GDB 14 lub nowszego. Editora
znajduje `gdb` tak, jak ustawiono w **Ścieżka GDB** na tej samej karcie, a w przeciwnym razie w PATH; bez
niego Debugowanie informuje, że nie znaleziono GDB. Editora nie instaluje GDB.

![Wybór Język w Ustawienia → Debugowanie ustawiony na Rust, C i C++ (CodeLLDB), a pod nim ta karta: Włącz debugowanie Rusta (CodeLLDB) włączone, Włącz debugowanie C i C++ (CodeLLDB) włączone, Debugger C i C++ ustawiony na CodeLLDB ze wskazówką, że GDB debuguje przez własny tryb DAP (GDB 14 lub nowszy), pusta Ścieżka GDB, pusta Ścieżka CodeLLDB (codelldb) z Przeglądaj… oraz Wykryto codelldb: znaleziono](/screenshots/docs/debug-settings-cpp.png "Karta Rust, C i C++: C i C++ mogą przełączyć się z CodeLLDB na GDB.")
