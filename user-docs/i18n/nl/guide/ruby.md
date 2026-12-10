---
title: Ruby
description: "Ruby-bestanden, RSpec, Minitest en Rails uitvoeren, en Ruby debuggen."
source: 00a556192a3c
---

Ruby krijgt code-intelligentie van `ruby-lsp`, voert scripts, tests en webapps
uit vanuit de marge, en debugt met rdbg.

## Taalserver

De taalserver van Ruby is `ruby-lsp`. Editora vindt hem op het PATH of installeert
hem voor je; zie [taalservers](/docs/lsp#servers-are-auto-detected-never-bundled).

Hij start alleen in een [vertrouwde map](/docs/trusted-folders): hij laadt
elke Ruby LSP-add-on (`ruby_lsp/**/addon.rb`) in de map en voert Bundler uit op
de `Gemfile` van het project, beide code uit de map. Een Ruby-bestand in een map die je
niet hebt vertrouwd, zegt dat, met **Map vertrouwen**.

## Uitvoeren

<a id="running-ruby-files"></a>*Bestand uitvoeren* (`file.run`: `C-c r` in het Emacs-sneltoetsenschema, Ctrl+Shift+B (⌘⇧B op macOS) in VS Code) op een Ruby-bestand voert het uit naar wat het is, in de map van het project (de dichtstbijzijnde
met een `Gemfile`) en onder `bundle exec` zodra de bundle is geïnstalleerd:

- een **RSpec**-bestand (`…_spec.rb`) voert `rspec` erop uit;
- een **Minitest**-bestand (`…_test.rb`, `test_….rb`) voert `bin/rails test` erop uit
  in een Rails-app, anders `ruby -Itest` erop;
- de `config.ru` of `bin/rails` van een **Rails**-app start de ontwikkelserver
  van de app, `bin/rails server`, op de eerste vrije poort vanaf 3000;
- een andere **Rack**-app (Sinatra, Roda, een kale Rack-app: een `config.ru` in de
  map van het project) start zijn server, `rackup`, op de eerste vrije poort vanaf
  9292, vanuit zijn `config.ru`, een Ruby-bestand bovenaan het project (zoals
  `app.rb` van Sinatra), of een bestand onder `app/` of `config/`;
- elk ander bestand met eigen code draait als `ruby file`. Een bestand met alleen klassen,
  modules en methoden krijgt geen ▶.

Een server luistert op `127.0.0.1`, en de statusbalk noemt zijn adres, zoals
*http://127.0.0.1:3000 wordt geserveerd*.

**Bestand debuggen** doet hetzelfde onder de debugger (zie
[Ruby debuggen](#debugging)). Ingedrukt in een willekeurig bestand onder `app/` of
`config/` van een Rails-app, zoals een controller, of in de `app.rb` van een Rack-app, serveert Debuggen
de app.

![shelf.rb uit het Ruby-voorbeeld in de editor, een uitvoermarkering op regel 1, het paneel Structuur met de methoden checkout en parse_quantity, en het paneel Uitvoeren eronder met de uitvoer van het script en Process finished with exit code 0](/screenshots/docs/lang-ruby.png "Bestand uitvoeren op een Ruby-script: de uitvoer gaat naar het paneel Uitvoeren.")

## Tests

**Test bij cursor uitvoeren** (`test.runAtCaret`) in een RSpec- of Minitest-bestand voert
alleen de test bij de cursor uit: voor RSpec het voorbeeld of de groep op die regel
(`rspec file:line`), in een Rails-app de test op die regel
(`bin/rails test file:line`), en voor gewone Minitest de `def test_…` of
`test "…"` waarin de cursor staat (`-n test_name`). Bestand uitvoeren voert het hele bestand uit. De
resultaten vullen [Testresultaten](/docs/test-runner).

## Debuggen

Ruby wordt gedebugd met rdbg, de debugger van de `debug`-gem van Ruby, die Ruby 3.1
en nieuwer meeleveren. **Debuggen: Starten / Hervatten** (`debug.start`: `C-c C-d d` in
het Emacs-sneltoetsenschema, F5 in de sneltoetsenschema's van VS Code, CUA en Sublime Text, Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA) of **Bestand
debuggen** voert het bestand uit onder rdbg zoals [Bestand uitvoeren](#running) het uitvoert, en stopt bij
je breakpoints:

- een **script** draait met `ruby` en de argumenten die zijn ingesteld met **Bestand: Uitvoeren met
  argumenten…**;
- een **RSpec**- of **Minitest**-bestand voert zijn tests uit. **Test bij cursor debuggen**
  voert alleen de test bij de cursor uit: voor RSpec het voorbeeld of de groep op die regel
  (`rspec file:line`), in een Rails-app de test op die regel
  (`bin/rails test file:line`), en voor gewone Minitest de `def test_…` of
  `test "…"` waarin de cursor staat (`-n test_name`);
- een **Rails**-app: Debuggen op een controller, model of ander bestand onder `app/` of
  `config/` start `bin/rails server`, en elk verzoek dat je ernaar stuurt, stopt bij
  je breakpoints. Stoppen beëindigt de server;
- een **Rack**-app zoals **Sinatra**: Debuggen op de `app.rb` (of `config.ru`) ervan
  start de server onder `rackup`, en een verzoek stopt op dezelfde manier in je routes.

Op Ruby 4.0 en nieuwer heeft een server die onder `bundle exec` draait de `debug`-gem
in zijn `Gemfile` nodig (`gem "debug", group: :development`; Rails-apps vermelden hem
al): de debugserver van rdbg laadt `irb`, dat geen standaardgem meer is.
Zonder die gem toont de Debug-console de eigen melding van rdbg die erom vraagt. De uitvoer van het programma
komt in de Debug-console. De
[exception-breakpoints](/docs/debugging-breakpoints#exception-breakpoints) van Ruby, **Ruby: any raised exception**
en **Ruby: RuntimeError**, staan standaard uit, zoals in VS Code.

## rdbg installeren

Editora vindt `rdbg` zoals ingesteld op de kaart **Ruby (rdbg)** van **Instellingen →
Debugging**, anders op het PATH, anders in je eigen gemmappen (zoals
`~/.local/share/gem/ruby/*/bin`). **Installeren…** op de kaart voert
`gem install --user-install debug` uit, wat het in je gemmap zet, omdat de eigen
gemmap van een systeem-Ruby van root is.

Een `rdbg`-configuratie in [launch.json](/docs/debugging-sessions#launchjson-configurations) kan ook een
script onder `bundle exec` uitvoeren, of koppelen aan een programma dat is gestart met `rdbg --open`.
