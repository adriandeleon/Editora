---
title: Ruby
description: "Ruby-Dateien, RSpec, Minitest und Rails ausführen und Ruby debuggen."
source: 00a556192a3c
---

Ruby bekommt seine Code-Intelligenz von `ruby-lsp`, führt Skripte, Tests und Web-Apps
aus der Randspalte aus und debuggt mit rdbg.

## Sprachserver

Der Sprachserver von Ruby ist `ruby-lsp`. Editora findet ihn im PATH oder installiert
ihn für Sie; siehe [Sprachserver](/docs/lsp#servers-are-auto-detected-never-bundled).

Er startet nur in einem [vertrauenswürdigen Ordner](/docs/trusted-folders): Er lädt
jedes Ruby-LSP-Add-on (`ruby_lsp/**/addon.rb`) im Ordner und führt Bundler auf
der `Gemfile` des Projekts aus, beides Code aus dem Ordner. Eine Ruby-Datei in einem Ordner, dem Sie
nicht vertraut haben, sagt das, mit **Ordner vertrauen**.

## Ausführen

<a id="running-ruby-files"></a>*Datei ausführen* (`file.run`: `C-c r` in der Emacs-Tastaturbelegung, Ctrl+Shift+B (⌘⇧B unter macOS) in VS Code) auf einer Ruby-Datei führt aus, was sie ist, im Ordner des Projekts (dem nächstgelegenen
mit einer `Gemfile`) und unter `bundle exec`, sobald das Bundle installiert ist:

- eine **RSpec**-Datei (`…_spec.rb`) führt `rspec` darauf aus;
- eine **Minitest**-Datei (`…_test.rb`, `test_….rb`) führt in einer Rails-App `bin/rails test` darauf aus,
  sonst `ruby -Itest` darauf;
- `config.ru` oder `bin/rails` einer **Rails**-App startet den Entwicklungsserver
  der App, `bin/rails server`, auf dem ersten freien Port ab 3000;
- eine andere **Rack**-App (Sinatra, Roda, eine reine Rack-App: eine `config.ru` im
  Ordner des Projekts) startet ihren Server, `rackup`, auf dem ersten freien Port ab
  9292, von ihrer `config.ru`, einer Ruby-Datei auf oberster Ebene des Projekts (etwa
  dem `app.rb` von Sinatra) oder einer Datei unter `app/` oder `config/` aus;
- jede andere Datei mit eigenem Code läuft als `ruby file`. Eine Datei, die nur Klassen,
  Module und Methoden enthält, bekommt kein ▶.

Ein Server lauscht auf `127.0.0.1`, und die Statusleiste nennt seine Adresse, etwa
*http://127.0.0.1:3000 wird bereitgestellt.*

**Datei debuggen** tut dasselbe unter dem Debugger (siehe
[Ruby debuggen](#debugging)). In einer beliebigen Datei unter `app/` oder `config/`
einer Rails-App gedrückt, etwa einem Controller, oder im `app.rb` einer Rack-App, stellt Debuggen
die App bereit.

![shelf.rb aus dem Ruby-Beispiel im Editor, eine Ausführungsmarkierung in Zeile 1, das Fenster Struktur mit seinen Methoden checkout und parse_quantity und darunter das Fenster Ausführen mit der Ausgabe des Skripts und Process finished with exit code 0](/screenshots/docs/lang-ruby.png "Datei ausführen auf einem Ruby-Skript: Die Ausgabe geht in das Fenster Ausführen.")

## Tests

**Test an Cursorposition ausführen** (`test.runAtCaret`) in einer RSpec- oder Minitest-Datei führt
nur den Test an der Cursorposition aus: bei RSpec das Beispiel oder die Gruppe in dieser Zeile
(`rspec file:line`), in einer Rails-App den Test in dieser Zeile
(`bin/rails test file:line`) und bei reinem Minitest das `def test_…` oder
`test "…"`, in dem der Cursor steht (`-n test_name`). Datei ausführen führt die ganze Datei aus. Die
Ergebnisse füllen [Testergebnisse](/docs/test-runner).

## Debuggen

Ruby wird mit rdbg debuggt, dem Debugger des `debug`-Gems von Ruby, das Ruby 3.1
und neuer mitliefern. **Debuggen: Starten / Fortsetzen** (`debug.start`: `C-c C-d d` in
der Emacs-Tastaturbelegung, F5 in den Tastaturbelegungen VS Code, CUA und Sublime Text, Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) oder **Datei
debuggen** führt die Datei unter rdbg so aus, wie [Datei ausführen](#running) sie ausführt, und hält an
Ihren Haltepunkten an:

- ein **Skript** läuft mit `ruby` und den Argumenten, die mit **Datei: Mit Argumenten
  ausführen…** gesetzt wurden;
- eine **RSpec**- oder **Minitest**-Datei führt ihre Tests aus. **Test an Cursorposition debuggen**
  führt nur den Test an der Cursorposition aus: bei RSpec das Beispiel oder die Gruppe in dieser Zeile
  (`rspec file:line`), in einer Rails-App den Test in dieser Zeile
  (`bin/rails test file:line`) und bei reinem Minitest das `def test_…` oder
  `test "…"`, in dem der Cursor steht (`-n test_name`);
- eine **Rails**-App: Debuggen auf einem Controller, Model oder einer anderen Datei unter `app/` oder
  `config/` startet `bin/rails server`, und jede Anfrage, die Sie ihm senden, hält an
  Ihren Haltepunkten an. Stoppen beendet den Server;
- eine **Rack**-App wie **Sinatra**: Debuggen auf ihrer `app.rb` (oder `config.ru`)
  startet ihren Server unter `rackup`, und eine Anfrage hält auf dieselbe Weise in Ihren Routen
  an.

Unter Ruby 4.0 und neuer braucht ein Server, der unter `bundle exec` läuft, das `debug`-Gem
in seiner `Gemfile` (`gem "debug", group: :development`; Rails-Apps führen es
bereits auf): Der Debug-Server von rdbg lädt `irb`, das kein Standard-Gem mehr ist.
Ohne es zeigt die Debug-Konsole die eigene Meldung von rdbg, die danach fragt. Die Ausgabe des Programms
erreicht die Debug-Konsole. Die
[Ausnahme-Haltepunkte](/docs/debugging-breakpoints#exception-breakpoints) von Ruby, **Ruby: any raised exception**
und **Ruby: RuntimeError**, sind standardmäßig aus, wie in VS Code.

## rdbg installieren

Editora findet `rdbg` so, wie es auf der Karte **Ruby (rdbg)** unter **Einstellungen →
Debuggen** gesetzt ist, sonst im PATH, sonst in Ihren eigenen Gem-Ordnern (etwa
`~/.local/share/gem/ruby/*/bin`). **Installieren…** auf der Karte führt
`gem install --user-install debug` aus, was es in Ihren Gem-Ordner legt, da der eigene
Gem-Ordner eines System-Ruby root gehört.

Eine `rdbg`-Konfiguration in [launch.json](/docs/debugging-sessions#launchjson-configurations) kann ein
Skript auch unter `bundle exec` ausführen oder sich an ein Programm anhängen, das mit `rdbg --open` gestartet wurde.
