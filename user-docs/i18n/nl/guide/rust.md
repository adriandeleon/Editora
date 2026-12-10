---
title: Rust
description: "rust-analyzer, Rust-programma's en -tests uitvoeren met Cargo, en Rust debuggen met CodeLLDB: Rust-waarden en panics."
source: d4193b5a4da5
---

Rust krijgt code-intelligentie van `rust-analyzer`, draait en test met Cargo,
en debugt met CodeLLDB.

## Taalserver

De taalserver van Rust is `rust-analyzer`. Editora vindt hem op het PATH of
installeert hem voor je; zie [taalservers](/docs/lsp#servers-are-auto-detected-never-bundled).

In een project start de server van een Rust-bestand in zijn Cargo-workspace: de
buitenste map boven het bestand, binnen het project, waarvan de `Cargo.toml` een
`[workspace]`-tabel heeft. Zonder zo'n map start hij in de eigen crate van het bestand, de
dichtstbijzijnde `Cargo.toml` erboven. Zo krijgt ook een crate die diep in een project zit, zoals
`services/api`, code-intelligentie, en delen alle bestanden van één crate of
workspace één server.

## Uitvoeren

**Bestand uitvoeren** (`file.run`: `C-c r` in het Emacs-sneltoetsenschema, Ctrl+Shift+B (⌘⇧B op macOS) in VS Code) voert een Rust-bestand uit dat
een `fn main` heeft, vanuit zijn Cargo-package, de dichtstbijzijnde `Cargo.toml` erboven. Een
bestand buiten een package draait niet; de statusregel zegt dat. Editora slaat de
bewerkte Rust-bestanden van het package op, voert `cargo build` uit (`cargo build --example name`
voor een bestand in `examples/`) in de map van het package, en voert dan het programma uit dat
van dat bestand is gebouwd: een `src/bin/`-programma of een voorbeeld via zijn eigen bestand, anders
het hoofdprogramma van het package. De build en de uitvoer van het programma stromen naar
het venster **Uitvoeren**.

Een build voert de `build.rs`-scripts en procedurele macro's van het package en
zijn dependencies uit, dus de eerste build in een map vraagt je
[de map te vertrouwen](/docs/trusted-folders); weigeren bouwt niets.
**Bestand: Uitvoeren met argumenten…** (`file.runWithArgs`) vraagt om de argumenten van het
programma; ze worden bewaard voor dat bestand en gebruikt door elke volgende Bestand uitvoeren.

## Tests

**Test bij cursor uitvoeren** (`test.runAtCaret`) in een `#[test]`-functie (of
`#[tokio::test]` en dergelijke) bouwt de testbinary (`cargo test --no-run`,
met `--test name` voor een integratietest in `tests/`) en voert die test
alleen uit, via zijn pad, exact. De uitvoer gaat naar het venster Uitvoeren.

**Tests uitvoeren** (`test.run`) in een Cargo-project voert `cargo test` uit en vult het
venster [Testresultaten](/docs/test-runner), waar mislukte tests opnieuw kunnen
worden uitgevoerd. Een test debuggen wordt beschreven onder [Debuggen](#debugging).

## Debuggen

Rust wordt gedebugd met [CodeLLDB](https://github.com/vadimcn/codelldb), LLDB
met de formatters van Rust, zoals VS Code het debugt met rust-analyzer. Een Rust-bestand wordt
gedebugd vanuit zijn Cargo-package, de dichtstbijzijnde `Cargo.toml` erboven; buiten een
package zegt Debuggen dat. **Debuggen: Starten / Hervatten** (`debug.start`:
`C-c C-d d` in het Emacs-sneltoetsenschema, F5 in de sneltoetsenschema's van VS Code, CUA en Sublime Text,
Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA), of **Bestand debuggen** in het rechtermuisknopmenu van de editor, debugt, afhankelijk
van waar de cursor staat:

- in een `#[test]`-functie (of `#[tokio::test]` en dergelijke): die test alleen,
  in zijn testbinary. **Test bij cursor debuggen** (`test.debugAtCaret`) doet
  hetzelfde.
- in een integratietestbestand (`tests/*.rs`), buiten een test: al zijn tests.
- in een bestand van `examples/`: dat voorbeeld.
- overal elders: het programma van het package. In een bibliotheek zonder programma, de
  tests van het bestand.

Cargo bouwt eerst, in de Debug-console, nadat Editora de bewerkte
Rust-bestanden van het package heeft opgeslagen. Een build voert de `build.rs`-scripts en procedurele macro's van
het package en zijn dependencies uit, dus de eerste build in een map vraagt je
[de map te vertrouwen](/docs/trusted-folders), zoals een Cargo-taak doet;
weigeren bouwt niets. Stoppen beëindigt de build, en een build die mislukt, start
niets. CodeLLDB debugt dan het programma of de testbinary die Cargo heeft gebouwd, met de
argumenten die zijn ingesteld met **Bestand: Uitvoeren met argumenten…**. **Herstarten** bouwt en voert
hetzelfde programma of dezelfde test opnieuw uit.

- **Waarden** worden getoond als Rust-waarden: een `String` of een `&str` toont zijn tekst, en
  een `Vec` of een `HashMap` vouwt uit tot zijn items.
- **Een panic** stopt het programma waar hij optrad: het
  [exception-breakpoint](/docs/debugging-breakpoints#exception-breakpoints) **Rust: on panic** staat standaard aan.
- **Breakpoints** accepteren voorwaarden, aantallen hits en logberichten, en
  **stappen**, **Watches** en de [Threads-weergave](/docs/debugging-threads#threads-view) werken.
- Met [programma-invoer](/docs/debugging#program-input-in-the-debug-console) aan start Editora
  het programma voor CodeLLDB, zodat het programma regels leest die in de Debug-console
  worden getypt.
- De [weergaven Disassembly en Geheugen](/docs/debugging-threads#disassembly-and-memory) tonen de
  machinecode en het geheugen van het programma, en stappen per instructie.

![shelf.rs gepauzeerd op regel 49, total += subtotal, met inline waarden zoals item: {sku:"A-2", name:"Notebook", quantity:3, …} op de regels erboven, en het venster Debuggen eronder: de aanroepstack bij shelf::shelf::checkout, en Variabelen met lines, een Vec\<String\> van grootte 2, uitgevouwen tot "A-1  Pencil …" en "A-2  Notebook …", dan total, item en discount = None](/screenshots/docs/debug-rust-values.png "Een Rust-programma bij een breakpoint: een Vec vouwt uit tot zijn items, en elke String toont zijn tekst.")

[Aan proces koppelen](/docs/debugging-sessions#attach-to-process) koppelt CodeLLDB aan een Rust-programma
dat al draait, op Linux, wanneer het met debuginformatie is gebouwd.
Stoppen laat dat programma draaien.
[Koppelen aan extern programma](/docs/debugging-sessions#attach-to-a-remote-program) debugt een
Rust-programma onder `gdbserver` op een andere machine of in een container.
[Core dump openen](/docs/debugging-sessions#opening-a-core-dump)
opent de core die een gecrasht Rust-programma heeft achtergelaten in CodeLLDB.

## CodeLLDB installeren

CodeLLDB wordt niet meegeleverd. Editora vindt het zoals ingesteld op de kaart **Rust, C en C++
(CodeLLDB)** van **Instellingen → Debugging** (het programma `codelldb`, of de
map van een uitgepakte CodeLLDB-extensie), anders in de eigen installatie, anders in
de CodeLLDB-extensie van VS Code (`vadimcn.vscode-lldb`), anders op het PATH. **Installeren…**
op de kaart downloadt CodeLLDB 1.12.3, de release die met Editora is getest,
voor Linux, macOS of Windows, controleert de SHA-256-checksum, en pakt het uit in
je configuratiemap. Cargo en Rust komen van rustup; Editora installeert
ze niet. De schakelaar van de kaart, **Rust-debugging inschakelen (CodeLLDB)**, staat standaard
aan, en [Doctor](/docs/doctor) controleert op CodeLLDB.
