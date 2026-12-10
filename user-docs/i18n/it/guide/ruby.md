---
title: Ruby
description: "Esecuzione di file Ruby, RSpec, Minitest e Rails, e debug di Ruby."
source: 00a556192a3c
---

Ruby riceve l'intelligenza del codice da `ruby-lsp`, esegue script, test e app web
dal margine, e fa il debug con rdbg.

## Language server

Il language server di Ruby è `ruby-lsp`. Editora lo trova nel PATH o lo installa
per te; vedi [language server](/docs/lsp#servers-are-auto-detected-never-bundled).

Si avvia solo in una [cartella attendibile](/docs/trusted-folders): carica
ogni add-on di Ruby LSP (`ruby_lsp/**/addon.rb`) nella cartella ed esegue Bundler sul
`Gemfile` del progetto, entrambi codice proveniente dalla cartella. Un file Ruby in una cartella che non
hai reso attendibile lo dice, con **Rendi attendibile**.

## Esecuzione

<a id="running-ruby-files"></a>*Esegui file* (`file.run`: `C-c r` nella mappatura dei tasti Emacs, Ctrl+Shift+B (⌘⇧B su macOS) in VS Code) su un file Ruby esegue ciò che il file è, nella cartella del progetto (la più vicina
con un `Gemfile`) e con `bundle exec` una volta installato il bundle:

- un file **RSpec** (`…_spec.rb`) esegue `rspec` su di esso;
- un file **Minitest** (`…_test.rb`, `test_….rb`) esegue `bin/rails test` su di esso
  in un'app Rails, altrimenti `ruby -Itest` su di esso;
- il `config.ru` o il `bin/rails` di un'app **Rails** avvia il server di sviluppo
  dell'app, `bin/rails server`, sulla prima porta libera a partire da 3000;
- un'altra app **Rack** (Sinatra, Roda, un'app Rack nuda: un `config.ru` nella
  cartella del progetto) avvia il suo server, `rackup`, sulla prima porta libera a partire da
  9292, dal suo `config.ru`, da un file Ruby al livello più alto del progetto (come
  l'`app.rb` di Sinatra), o da un file sotto `app/` o `config/`;
- qualsiasi altro file con codice proprio gira come `ruby file`. Un file che contiene solo classi,
  moduli e metodi non riceve ▶.

Un server resta in ascolto su `127.0.0.1`, e la barra di stato ne indica l'indirizzo, come
*http://127.0.0.1:3000 in servizio*.

**Debug del file** fa lo stesso nel debugger (vedi
[Debug di Ruby](#debugging)). Premuto in qualsiasi file sotto `app/` o `config/`
di un'app Rails, come un controller, o nell'`app.rb` di un'app Rack, Debug
serve l'app.

![shelf.rb dell'esempio Ruby nell'editor, un segno di esecuzione alla riga 1, la finestra strumenti Struttura che elenca i suoi metodi checkout e parse_quantity, e sotto la finestra strumenti Esecuzione con l'output dello script e Process finished with exit code 0](/screenshots/docs/lang-ruby.png "Esegui file su uno script Ruby: l'output va nella finestra strumenti Esecuzione.")

## Test

**Esegui il test al cursore** (`test.runAtCaret`) in un file RSpec o Minitest esegue
solo il test al cursore: per RSpec l'esempio o il gruppo su quella riga
(`rspec file:line`), in un'app Rails il test su quella riga
(`bin/rails test file:line`), e per Minitest semplice il `def test_…` o
`test "…"` in cui si trova il cursore (`-n test_name`). Esegui file esegue l'intero file. I
risultati riempiono [Risultati dei test](/docs/test-runner).

## Debug

Il debug di Ruby si fa con rdbg, il debugger della gem `debug` di Ruby, che Ruby 3.1
e successivi includono. **Debug: Avvia / Continua** (`debug.start`: `C-c C-d d` nella
mappatura dei tasti Emacs, F5 nelle mappature dei tasti VS Code, CUA e Sublime Text, Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA) o **Debug
del file** esegue il file con rdbg come lo esegue [Esegui file](#running), e si ferma ai
tuoi breakpoint:

- uno **script** gira con `ruby` e gli argomenti impostati da **File: Esegui con
  argomenti…**;
- un file **RSpec** o **Minitest** esegue i suoi test. **Esegui il debug del test al cursore**
  esegue solo il test al cursore: per RSpec l'esempio o il gruppo su quella riga
  (`rspec file:line`), in un'app Rails il test su quella riga
  (`bin/rails test file:line`), e per Minitest semplice il `def test_…` o
  `test "…"` in cui si trova il cursore (`-n test_name`);
- un'app **Rails**: Debug su un controller, un modello o un altro file sotto `app/` o
  `config/` avvia `bin/rails server`, e ogni richiesta che gli mandi si ferma ai
  tuoi breakpoint. Interrompi termina il server;
- un'app **Rack** come **Sinatra**: Debug sul suo `app.rb` (o `config.ru`)
  avvia il suo server con `rackup`, e una richiesta si ferma nelle tue route allo stesso
  modo.

Da Ruby 4.0 in poi un server eseguito con `bundle exec` richiede la gem `debug`
nel suo `Gemfile` (`gem "debug", group: :development`; le app Rails la elencano
già): il server di debug di rdbg carica `irb`, che non è più una gem predefinita.
Senza di essa la console di debug mostra il messaggio di rdbg stesso che la richiede. L'output
del programma arriva nella console di debug. I
[breakpoint di eccezione](/docs/debugging-breakpoints#exception-breakpoints) di Ruby, **Ruby: any raised exception**
e **Ruby: RuntimeError**, sono disattivati per impostazione predefinita, come in VS Code.

## Installare rdbg

Editora trova `rdbg` come impostato nella scheda **Ruby (rdbg)** di **Impostazioni →
Debug**, altrimenti nel PATH, altrimenti nelle tue cartelle delle gem (come
`~/.local/share/gem/ruby/*/bin`). Il pulsante **Installa…** della scheda esegue
`gem install --user-install debug`, che lo mette nella tua cartella delle gem, poiché la
cartella delle gem di un Ruby di sistema appartiene a root.

Una configurazione `rdbg` di [launch.json](/docs/debugging-sessions#launchjson-configurations) può anche eseguire uno
script con `bundle exec`, o collegarsi a un programma avviato con `rdbg --open`.
