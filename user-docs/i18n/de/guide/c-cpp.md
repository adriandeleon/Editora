---
title: C & C++
description: "clangd, C- und C++-Programme sowie Tests mit GoogleTest, Catch2 und doctest ausführen und mit CodeLLDB oder GDB debuggen."
source: 0a7768471bfd
---

C und C++ bekommen ihre Code-Intelligenz von `clangd`, führen ihre Programme und Tests
über CMake, Make oder eine einzelne Datei aus und debuggen mit CodeLLDB oder GDB.

## Sprachserver

Der Sprachserver für C und C++ ist `clangd`. Editora findet ihn im PATH oder
installiert ihn für Sie; siehe [Sprachserver](/docs/lsp#servers-are-auto-detected-never-bundled).

## Ausführen

**Datei ausführen** (`file.run`: `C-c r` in der Emacs-Tastaturbelegung, Ctrl+Shift+B (⌘⇧B unter macOS) in VS Code) auf einer C- oder C++-Datei mit
einem `main` baut das Programm so, wie [Datei debuggen](#debugging) es baut (CMake, Make
oder die Datei allein), mit derselben Vertrauensfrage, und führt es dann im Fenster **Ausführen**
mit den Argumenten aus, die mit **Datei: Mit Argumenten ausführen…**
(`file.runWithArgs`) gesetzt wurden. Eine Datei mit Tests führt ihre Tests aus (siehe [Tests](#tests)).

## Tests

Eine C- oder C++-Datei, die GoogleTest (`gtest/gtest.h`, `gmock/gmock.h`),
Catch2 (`catch2/catch_…` oder das `catch.hpp` von Catch2 2) oder doctest
(`doctest/doctest.h`, `doctest.h`) einbindet, ist eine Testdatei. Jeder Test hat ein ▶ in der
Randspalte, und die erste Zeile hat eines für die ganze Datei:

- **GoogleTest:** `TEST`, `TEST_F`, `TEST_P` (jeder Wert, mit dem er instanziiert
  wird), `TYPED_TEST` und `TYPED_TEST_P`.
- **Catch2:** `TEST_CASE`, `TEST_CASE_METHOD`, `SCENARIO`, `SCENARIO_METHOD`
  und die Template-Testfälle (jeder Typ).
- **doctest:** `TEST_CASE`, `TEST_CASE_FIXTURE`, `SCENARIO` und
  `TEST_CASE_TEMPLATE`.

Ein Test, der von einem eigenen Makro Ihres Projekts erzeugt wird, wird nicht erkannt.

Sein Programm wird so gebaut, wie [Datei debuggen](#debugging) es baut (CMake, Make oder
die Datei allein), und dann mit dem eigenen Filter des Tests ausgeführt: `--gtest_filter` für
GoogleTest, der Name des Tests als Catch2-Testspezifikation, `--test-case` für doctest.

- **Datei ausführen** und das ▶ der ersten Zeile führen jeden Test des Programms aus.
- **Test an Cursorposition ausführen** (`test.runAtCaret`) und das ▶ eines Tests führen diesen Test aus; steht
  der Cursor außerhalb aller Tests, laufen alle Tests.
- **Test an Cursorposition debuggen** (`test.debugAtCaret`) und **Test debuggen** im Menü eines ▶
  debuggen das Programm auf CodeLLDB oder GDB, ausgeführt mit dem Filter des Tests.

Die Ergebnisse füllen [Testergebnisse](/docs/test-runner): jeder Test
bestanden, fehlgeschlagen oder übersprungen, eine fehlgeschlagene Prüfung mit ihren Werten und ihrem Abschnitt, und
eine Zeile, die die Zeile öffnet, in der er fehlschlug. **Tests erneut ausführen**, **Fehlgeschlagene Tests erneut ausführen** und
**Diesen Test erneut ausführen** bauen das Programm zuerst neu. Die Test-Frameworks werden
nicht von Editora installiert; das `find_package` von CMake (oder Ihr Makefile) findet sie.
CTest wird nicht ausgeführt: Das Testprogramm läuft direkt.

## Debuggen

C und C++ werden mit demselben [CodeLLDB](/docs/rust#debugging) wie Rust debuggt oder
mit GDB, wenn Sie es wählen. **Debuggen: Starten / Fortsetzen** (`debug.start`:
`C-c C-d d` in der Emacs-Tastaturbelegung, F5 in den Tastaturbelegungen VS Code, CUA und Sublime Text,
Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) oder **Datei debuggen** im Kontextmenü des Editors baut das Programm
zuerst, in der Debug-Konsole, nachdem Editora die bearbeiteten C- und C++-Dateien des Projekts
gespeichert hat:

- **In einem CMake-Projekt** (eine `CMakeLists.txt` im Ordner der Datei oder darüber)
  konfiguriert es einen Debug-Build in `build/editora-debug` und baut ihn, dann
  debuggt es das Programm, dessen Quellen die Datei enthalten, sonst das einzige
  Programm des Projekts.
- **In einem Make-Projekt** (das nächstgelegene Makefile über der Datei) führt es `make`
  in diesem Ordner aus und debuggt dann das gebaute Programm: das nach der
  Datei benannte, im Ordner oder in seinem `bin/` oder `build/`, sonst das einzige, sonst das
  neueste.
- **Eine Datei außerhalb eines Projekts** wird mit `cc` kompiliert, oder mit `c++` für C++, mit
  `-g -O0`, in den Cache-Ordner von Editora. Ein Header außerhalb eines Projekts sagt, dass Sie
  stattdessen seine Quelldatei öffnen sollen.

CMake und Make führen den eigenen Code des Projekts aus, daher bittet Sie der erste Build,
[dem Ordner zu vertrauen](/docs/trusted-folders), wie Maven und Cargo. Eine
einzelne Datei, die mit `cc` kompiliert wird, fragt nichts. Ein fehlgeschlagener Build startet nichts.
**Neu starten** baut erneut, und die Argumente, die mit **Datei: Mit Argumenten
ausführen…** gesetzt wurden, werden an das Programm übergeben.

- **Werte:** `std::string` liest sich als sein Text, und `std::vector` und
  `std::map` klappen zu ihren Elementen auf.
- **Eine geworfene C++-Ausnahme** hält das Programm dort an, wo sie geworfen wurde: Der
  [Ausnahme-Haltepunkt](/docs/debugging-breakpoints#exception-breakpoints) **C++: on throw** ist standardmäßig
  an.
- **Haltepunkte**, **schrittweise Ausführung**, **Überwachungen**, die
  [Threads-Ansicht](/docs/debugging-threads#threads-view) und die
  [Ansichten Disassembly und Speicher](/docs/debugging-threads#disassembly-and-memory) funktionieren.

[An Prozess anhängen](/docs/debugging-sessions#attach-to-process) listet laufende C- und C++-Programme, die
mit Debug-Informationen gebaut wurden, unter Linux, und hängt CodeLLDB an das an, das Sie wählen.
[Core-Dump öffnen](/docs/debugging-sessions#opening-a-core-dump) öffnet den Core eines abgestürzten Programms in
CodeLLDB. [An entferntes Programm anhängen](/docs/debugging-sessions#attach-to-a-remote-program)
debuggt ein Programm unter `gdbserver` auf einem anderen Rechner, in einem Container oder auf einem
Board. Mit GDB können Sie mit **Ausführung aufzeichnen**
[rückwärts gehen](/docs/debugging-values#stepping-backward) durch das, was das Programm gerade getan hat.

## Den Debugger installieren

CodeLLDB wird von der Karte **Rust, C und C++ (CodeLLDB)** unter
**Einstellungen → Debuggen** installiert, wie auf der
[Rust-Seite](/docs/rust#installing-codelldb) beschrieben. Dieselbe Karte hat den Schalter
**C- und C++-Debuggen (CodeLLDB) aktivieren**, standardmäßig an, und **C- und C++-Debugger**,
der **CodeLLDB** oder **GDB** wählt. GDB debuggt über seinen eigenen
Modus für das Debug Adapter Protocol (`gdb -i dap`), der GDB 14 oder neuer braucht. Editora
findet `gdb` so, wie es unter **Pfad zu GDB** auf derselben Karte gesetzt ist, sonst im PATH; ohne
es sagt Debuggen, dass GDB nicht gefunden wurde. GDB wird nicht von Editora installiert.

![Die Sprachauswahl unter Einstellungen → Debuggen auf Rust, C und C++ (CodeLLDB) gesetzt, darunter diese Karte: Rust-Debuggen (CodeLLDB) aktivieren an, C- und C++-Debuggen (CodeLLDB) aktivieren an, C- und C++-Debugger auf CodeLLDB gesetzt mit dem Hinweis, dass GDB über seinen eigenen DAP-Modus debuggt (GDB 14 oder neuer), ein leerer Pfad zu GDB, ein leerer Pfad zu CodeLLDB (codelldb) mit Durchsuchen… und Erkannt codelldb: gefunden](/screenshots/docs/debug-settings-cpp.png "Die Karte Rust, C und C++: C und C++ können von CodeLLDB zu GDB wechseln.")
