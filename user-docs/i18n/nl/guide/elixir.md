---
title: Elixir
description: "ElixirLS voor code-intelligentie en debuggen, Mix-projecten, Phoenix-apps en ExUnit-tests uitvoeren."
source: ebb2422c9752
---

Elixir krijgt code-intelligentie en debugging van ElixirLS, server en
debugger in één, en draait met Mix.

![lib/shelf.ex in de editor, een defmodule met zijn moduledoc, en het paneel Structuur met de functies van de module Shelf: main, checkout, parse_quantity en de private parse_or en format](/screenshots/docs/lang-elixir.png "Een Elixir-module en haar overzicht in het paneel Structuur.")

## Taalserver

De taalserver van Elixir is ElixirLS (zie
[taalservers](/docs/lsp#servers-are-auto-detected-never-bundled)); hij wordt
samen met de debugger geïnstalleerd, zoals beschreven onder [ElixirLS
installeren](#installing-elixirls).

De templates van Phoenix, EEx (`.html.eex`, `.leex`) en HEEx (`.heex`), zijn
[HTML-templates](/docs/html) waarvan de Elixir-code als Elixir wordt gekleurd, net als de
Elixir-code in de `~H`- en `~L`-sigils van een Elixir-bestand.

## Uitvoeren

*Bestand uitvoeren* (`file.run`: `C-c r` in het Emacs-sneltoetsenschema, Ctrl+Shift+B (⌘⇧B op macOS) in VS Code) in een Mix-project (de
dichtstbijzijnde map met een `mix.exs`) voert in de map van het project uit:

- een testbestand (`…_test.exs`): `mix test` erop;
- een ander script (`.exs`): `mix run script.exs`, met het project geladen.
  De eigen configuratiebestanden van Mix, zoals `mix.exs` en `config/*.exs`, krijgen geen
  ▶;
- een module (`.ex`): het project, `mix run` (met `--no-halt` wanneer de
  applicatie een supervisieboom start, die draait totdat je hem stopt);
- een module van een **Phoenix**-app (`:phoenix` bij de dependencies in
  `mix.exs`): de webserver ervan, `mix phx.server`, op de poort die de eigen
  configuratie van de app instelt (4000 tenzij die iets anders zegt).

Mix compileert het project en zijn dependencies, waarbij hun code wordt uitgevoerd, dus
Editora vraagt je eerst [de map te vertrouwen](/docs/trusted-folders).
Een bestand buiten een Mix-project draait met `elixir file`.

## Tests

**Test bij cursor uitvoeren** (`test.runAtCaret`) in een testbestand voert alleen de test of
`describe` bij de cursor uit (`mix test file:line`), en de resultaten vullen
[Testresultaten](/docs/test-runner) test voor test. Een test debuggen wordt
beschreven onder [Debuggen](#debugging).

## Debuggen

Elixir wordt gedebugd met ElixirLS (de debugger van de ElixirLS-extensie van VS Code),
die een Mix-taak met de modules van je project uitvoert onder de debugger van Erlang.
**Debuggen: Starten / Hervatten** (`debug.start`: `C-c C-d d` in het
Emacs-sneltoetsenschema, F5 in de sneltoetsenschema's van VS Code, CUA en Sublime Text, Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA) of **Bestand debuggen** in een
Mix-project (een map met een `mix.exs`):

- op een testbestand (`…_test.exs`) voert `mix test` erop uit. **Test bij cursor debuggen**
  (`test.debugAtCaret`) voert alleen de test of `describe` bij de cursor uit
  (`mix test file:line`);
- op een ander script (`.exs`) voert het uit met het project geladen,
  `mix run script.exs`;
- op een module (`.ex`) voert het project uit, `mix run` (met `--no-halt` wanneer de
  applicatie een supervisieboom start, die draait totdat je hem stopt);
- op een module van een **Phoenix**-app start het de webserver ervan, `mix phx.server`: open
  een pagina in de browser, en een breakpoint in een controller, een LiveView of een plug
  stopt terwijl dat verzoek wacht. De server draait totdat je op **Stoppen** drukt.

Breakpoints stoppen in de modules en tests van je project, met hun variabelen.
ElixirLS voert alleen Mix-taken uit, dus een script buiten een Mix-project wordt niet gedebugd:
Editora zegt dat, en *Bestand uitvoeren* voert het uit met `elixir`. Debuggen stelt dezelfde
vertrouwensvraag als Bestand uitvoeren. De eerste debugrun van een project compileert het en
zijn dependencies eerst, wat een minuut of langer kan duren; de uitvoer van de compiler
verschijnt intussen in de Debug-console. Als je op Debuggen drukt terwijl de taalserver van Elixir
nog aan het starten is, wacht het daar eerst op (de statusbalk zegt dat): beide starten
vanuit dezelfde ElixirLS-installatie, en de debugger van ElixirLS mislukt als hij ernaast
start. Op een drukke machine stopt de debugger van ElixirLS soms terwijl hij
start, voordat je programma draait (een race in ElixirLS zelf): Editora start hem
één keer opnieuw, en de Debug-console zegt dat.

## ElixirLS installeren

Editora vindt ElixirLS zoals ingesteld op de kaart **Elixir (ElixirLS)** van **Instellingen →
Debugging** (de `debug_adapter.sh` ervan, of de map van de uitgepakte release), anders in
de eigen installatie, anders in de ElixirLS-extensie van VS Code. **Installeren…** op de kaart
downloadt ElixirLS 0.31.1, dat ook de
[taalserver](/docs/lsp) van Elixir is. ElixirLS heeft Elixir en Erlang op je `PATH` nodig;
de eerste start compileert het, wat een minuut of twee duurt. Debian en Ubuntu
splitsen Erlang op in pakketten: de debugger heeft `erlang-debugger` nodig, en de eerste
start heeft `erlang-dev` nodig (`sudo apt install erlang-dev erlang-debugger`).
