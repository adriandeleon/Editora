---
title: Elixir
description: "ElixirLS per l'intelligenza del codice e il debug, l'esecuzione di progetti Mix, app Phoenix e test ExUnit."
source: ebb2422c9752
---

Elixir riceve l'intelligenza del codice e il debug da ElixirLS, server e
debugger in uno, e gira con Mix.

![lib/shelf.ex nell'editor, un defmodule con la sua moduledoc, e la finestra strumenti Struttura che elenca le funzioni del modulo Shelf: main, checkout, parse_quantity e le private parse_or e format](/screenshots/docs/lang-elixir.png "Un modulo Elixir e il suo schema nella finestra strumenti Struttura.")

## Language server

Il language server di Elixir è ElixirLS (vedi
[language server](/docs/lsp#servers-are-auto-detected-never-bundled)); viene
installato con il debugger, come descritto in [Installare
ElixirLS](#installing-elixirls).

I template di Phoenix, EEx (`.html.eex`, `.leex`) e HEEx (`.heex`), sono
[template HTML](/docs/html) il cui Elixir è colorato come Elixir, e così pure
l'Elixir dentro i sigil `~H` e `~L` di un file Elixir.

## Esecuzione

*Esegui file* (`file.run`: `C-c r` nella mappatura dei tasti Emacs, Ctrl+Shift+B (⌘⇧B su macOS) in VS Code) in un progetto Mix (la
cartella più vicina con un `mix.exs`) esegue, nella cartella del progetto:

- un file di test (`…_test.exs`): `mix test` su di esso;
- un altro script (`.exs`): `mix run script.exs`, con il progetto caricato.
  I file di configurazione di Mix stesso, come `mix.exs` e `config/*.exs`, non ricevono
  ▶;
- un modulo (`.ex`): il progetto, `mix run` (con `--no-halt` quando la sua
  applicazione avvia un albero di supervisione, che gira finché non lo fermi);
- un modulo di un'app **Phoenix** (`:phoenix` tra le dipendenze in
  `mix.exs`): il suo server web, `mix phx.server`, sulla porta impostata dalla
  configurazione dell'app (4000 se non dice altrimenti).

Mix compila il progetto e le sue dipendenze, il che ne esegue il codice, quindi
Editora ti chiede prima di [rendere attendibile la cartella](/docs/trusted-folders).
Un file fuori da un progetto Mix gira con `elixir file`.

## Test

**Esegui il test al cursore** (`test.runAtCaret`) in un file di test esegue solo il test o
`describe` al cursore (`mix test file:line`), e i suoi risultati riempiono
[Risultati dei test](/docs/test-runner) test per test. Il debug di un test è
descritto in [Debug](#debugging).

## Debug

Il debug di Elixir si fa con ElixirLS (il debugger dell'estensione ElixirLS di
VS Code), che esegue un task Mix con i moduli del tuo progetto nel debugger
di Erlang. **Debug: Avvia / Continua** (`debug.start`: `C-c C-d d` nella mappatura dei tasti
Emacs, F5 nelle mappature dei tasti VS Code, CUA e Sublime Text, Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA) o **Debug del file** in un
progetto Mix (una cartella con un `mix.exs`):

- su un file di test (`…_test.exs`) esegue `mix test` su di esso. **Esegui il debug del test al cursore**
  (`test.debugAtCaret`) esegue solo il test o `describe` al cursore
  (`mix test file:line`);
- su un altro script (`.exs`) lo esegue con il progetto caricato,
  `mix run script.exs`;
- su un modulo (`.ex`) esegue il progetto, `mix run` (con `--no-halt` quando la sua
  applicazione avvia un albero di supervisione, che gira finché non lo fermi);
- su un modulo di un'app **Phoenix** esegue il suo server web, `mix phx.server`: apri
  una pagina nel browser, e un breakpoint in un controller, una LiveView o un plug
  si ferma mentre quella richiesta attende. Il server gira finché non premi **Interrompi**.

I breakpoint si fermano nei moduli e nei test del tuo progetto, con le loro variabili.
ElixirLS esegue solo task Mix, quindi uno script fuori da un progetto Mix non viene sottoposto a debug:
Editora lo dice, e *Esegui file* lo esegue con `elixir`. Debug pone la stessa
domanda di attendibilità di Esegui file. La prima esecuzione di debug di un progetto compila prima il progetto e
le sue dipendenze, il che può richiedere un minuto o più; nel frattempo l'output del compilatore
compare nella console di debug. Premuto mentre il language server di Elixir si sta
ancora avviando, Debug lo aspetta prima (la barra di stato lo dice): entrambi partono
dalla stessa installazione di ElixirLS, e il debugger di ElixirLS fallisce se parte
accanto a esso. Su un computer carico il debugger di ElixirLS a volte si ferma mentre
si avvia, prima che il tuo programma giri (una race condition in ElixirLS stesso): Editora lo avvia
di nuovo una volta, e la console di debug lo dice.

## Installare ElixirLS

Editora trova ElixirLS come impostato nella scheda **Elixir (ElixirLS)** di **Impostazioni →
Debug** (il suo `debug_adapter.sh`, o la cartella della release estratta), altrimenti nella
propria installazione, altrimenti nell'estensione ElixirLS di VS Code. Il pulsante **Installa…** della scheda
scarica ElixirLS 0.31.1, che è anche il
[language server](/docs/lsp) di Elixir. ElixirLS richiede Elixir ed Erlang nel tuo `PATH`;
il suo primo avvio lo compila, il che richiede un minuto o due. Debian e Ubuntu
dividono Erlang in pacchetti: il debugger richiede `erlang-debugger`, e il primo
avvio richiede `erlang-dev` (`sudo apt install erlang-dev erlang-debugger`).
