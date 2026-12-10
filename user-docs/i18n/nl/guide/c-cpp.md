---
title: C & C++
description: "clangd, C- en C++-programma's en GoogleTest-, Catch2- en doctest-tests uitvoeren, en debuggen met CodeLLDB of GDB."
source: 0a7768471bfd
---

C en C++ krijgen code-intelligentie van `clangd`, voeren hun programma's en tests uit
vanuit CMake, Make of een los bestand, en debuggen met CodeLLDB of GDB.

## Taalserver

De taalserver van C en C++ is `clangd`. Editora vindt hem op het PATH of
installeert hem voor je; zie [taalservers](/docs/lsp#servers-are-auto-detected-never-bundled).

## Uitvoeren

**Bestand uitvoeren** (`file.run`: `C-c r` in het Emacs-sneltoetsenschema, Ctrl+Shift+B (⌘⇧B op macOS) in VS Code) op een C- of C++-bestand met
een `main` bouwt het programma zoals [Bestand debuggen](#debugging) het bouwt (CMake, Make,
of het bestand alleen), met dezelfde vertrouwensvraag, en voert het dan uit in het venster **Uitvoeren**
met de argumenten die zijn ingesteld met **Bestand: Uitvoeren met argumenten…**
(`file.runWithArgs`). Een bestand met tests voert zijn tests uit (zie [Tests](#tests)).

## Tests

Een C- of C++-bestand dat GoogleTest (`gtest/gtest.h`, `gmock/gmock.h`),
Catch2 (`catch2/catch_…`, of `catch.hpp` van Catch2 2) of doctest
(`doctest/doctest.h`, `doctest.h`) include, is een testbestand. Elke test heeft een ▶ in de
marge, en de eerste regel heeft er een voor het hele bestand:

- **GoogleTest:** `TEST`, `TEST_F`, `TEST_P` (elke waarde waarmee hij wordt
  geïnstantieerd), `TYPED_TEST` en `TYPED_TEST_P`.
- **Catch2:** `TEST_CASE`, `TEST_CASE_METHOD`, `SCENARIO`, `SCENARIO_METHOD`
  en de template-testcases (elk type).
- **doctest:** `TEST_CASE`, `TEST_CASE_FIXTURE`, `SCENARIO` en
  `TEST_CASE_TEMPLATE`.

Een test die door een eigen macro van je project wordt gemaakt, wordt niet gezien.

Het programma ervan wordt gebouwd zoals [Bestand debuggen](#debugging) het bouwt (CMake, Make, of
het bestand alleen), en dan uitgevoerd met het eigen filter van de test: `--gtest_filter` voor
GoogleTest, de naam van de test als Catch2-testspec, `--test-case` voor doctest.

- **Bestand uitvoeren** en de ▶ van de eerste regel voeren elke test van het programma uit.
- **Test bij cursor uitvoeren** (`test.runAtCaret`) en de ▶ van een test voeren die test uit; met
  de cursor buiten elke test draaien alle tests.
- **Test bij cursor debuggen** (`test.debugAtCaret`), en **Deze test debuggen** in het menu van een ▶,
  debuggen het programma op CodeLLDB of GDB, uitgevoerd met het filter van de test.

De resultaten vullen [Testresultaten](/docs/test-runner): elke test
geslaagd, mislukt of overgeslagen, een mislukte controle met zijn waarden en zijn sectie, en
een rij die de regel opent waar hij mislukte. **Tests opnieuw uitvoeren**, **Mislukte tests opnieuw uitvoeren** en
**Deze test opnieuw uitvoeren** bouwen het programma eerst opnieuw. De testframeworks worden
niet door Editora geïnstalleerd; `find_package` van CMake (of je Makefile) vindt ze.
CTest wordt niet uitgevoerd: het testprogramma draait rechtstreeks.

## Debuggen

C en C++ worden gedebugd met dezelfde [CodeLLDB](/docs/rust#debugging) als Rust, of
met GDB als je daarvoor kiest. **Debuggen: Starten / Hervatten** (`debug.start`:
`C-c C-d d` in het Emacs-sneltoetsenschema, F5 in de sneltoetsenschema's van VS Code, CUA en Sublime Text,
Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA) of **Bestand debuggen** in het rechtermuisknopmenu van de editor bouwt het programma
eerst, in de Debug-console, nadat Editora de bewerkte C- en C++-bestanden van het project
heeft opgeslagen:

- **In een CMake-project** (een `CMakeLists.txt` in de map van het bestand of erboven)
  configureert het een Debug-build in `build/editora-debug` en bouwt die, en
  debugt dan het programma waarvan de bronnen het bestand bevatten, anders het enige
  programma van het project.
- **In een Make-project** (de dichtstbijzijnde makefile boven het bestand) voert het `make`
  uit in die map, en debugt dan het programma dat het heeft gebouwd: het programma dat naar het
  bestand is genoemd, in de map of in de `bin/` of `build/` ervan, anders het enige, anders het
  nieuwste.
- **Een bestand buiten een project** wordt gecompileerd met `cc`, of `c++` voor C++, met
  `-g -O0`, naar de cachemap van Editora. Een header buiten een project zegt dat je
  in plaats daarvan het bronbestand moet openen.

CMake en Make voeren de eigen code van het project uit, dus de eerste build vraagt je
[de map te vertrouwen](/docs/trusted-folders), zoals Maven en Cargo doen. Een
los bestand dat met `cc` wordt gecompileerd, vraagt niets. Een build die mislukt, start niets.
**Herstarten** bouwt opnieuw, en de argumenten die zijn ingesteld met **Bestand: Uitvoeren met
argumenten…** worden aan het programma doorgegeven.

- **Waarden:** `std::string` toont zijn tekst, en `std::vector` en
  `std::map` vouwen uit tot hun items.
- **Een gegooide C++-exception** stopt het programma waar ze werd gegooid: het
  [exception-breakpoint](/docs/debugging-breakpoints#exception-breakpoints) **C++: on throw** staat
  standaard aan.
- **Breakpoints**, **stappen**, **Watches**, de
  [Threads-weergave](/docs/debugging-threads#threads-view) en de
  [weergaven Disassembly en Geheugen](/docs/debugging-threads#disassembly-and-memory) werken.

[Aan proces koppelen](/docs/debugging-sessions#attach-to-process) toont draaiende C- en C++-programma's die
met debuginformatie zijn gebouwd, op Linux, en koppelt CodeLLDB aan het programma dat je kiest.
[Core dump openen](/docs/debugging-sessions#opening-a-core-dump) opent de core van een gecrasht programma in
CodeLLDB. [Koppelen aan extern programma](/docs/debugging-sessions#attach-to-a-remote-program)
debugt een programma onder `gdbserver` op een andere machine, in een container of op een
board. Met GDB kun je met **Uitvoering opnemen**
[achterwaarts stappen](/docs/debugging-values#stepping-backward) door wat het programma net deed.

## De debugger installeren

CodeLLDB wordt geïnstalleerd vanaf de kaart **Rust, C en C++ (CodeLLDB)** van
**Instellingen → Debugging**, zoals beschreven op de
[Rust-pagina](/docs/rust#installing-codelldb). Dezelfde kaart heeft de schakelaar
**C- en C++-debugging inschakelen (CodeLLDB)**, standaard aan, en **Debugger voor C en
C++**, die **CodeLLDB** of **GDB** kiest. GDB debugt via zijn eigen
Debug Adapter Protocol-modus (`gdb -i dap`), waarvoor GDB 14 of nieuwer nodig is. Editora
vindt `gdb` zoals ingesteld in **GDB-pad** op dezelfde kaart, anders op het PATH; zonder
die zegt Debuggen dat GDB niet is gevonden. GDB wordt niet door Editora geïnstalleerd.

![De taalkeuze van Instellingen → Debugging ingesteld op Rust, C en C++ (CodeLLDB), en daaronder die kaart: Rust-debugging inschakelen (CodeLLDB) aan, C- en C++-debugging inschakelen (CodeLLDB) aan, Debugger voor C en C++ ingesteld op CodeLLDB met de hint dat GDB via zijn eigen DAP-modus debugt (GDB 14 of nieuwer), een leeg GDB-pad, een leeg pad voor CodeLLDB (codelldb) met Bladeren…, en Gedetecteerd codelldb: gevonden](/screenshots/docs/debug-settings-cpp.png "De kaart Rust, C en C++: C en C++ kunnen van CodeLLDB naar GDB overschakelen.")
