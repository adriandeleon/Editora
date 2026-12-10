---
title: "Ruby"
description: "Uruchamianie plików Ruby, RSpec, Minitest i Rails oraz debugowanie Ruby."
source: 00a556192a3c
---

Ruby dostaje analizę kodu od `ruby-lsp`, uruchamia skrypty, testy i aplikacje webowe
z marginesu i jest debugowany za pomocą rdbg.

## Serwer języka

Serwerem języka Ruby jest `ruby-lsp`. Editora znajduje go w PATH lub instaluje
go za ciebie; zobacz [serwery języka](/docs/lsp#servers-are-auto-detected-never-bundled).

Uruchamia się tylko w [zaufanym folderze](/docs/trusted-folders): wczytuje
każdy dodatek Ruby LSP (`ruby_lsp/**/addon.rb`) w folderze i uruchamia Bundler na
`Gemfile` projektu, a jedno i drugie to kod z folderu. Plik Ruby w folderze, któremu
nie zaufałeś, informuje o tym przyciskiem **Zaufaj folderowi**.

## Uruchamianie

<a id="running-ruby-files"></a>*Uruchom plik* (`file.run`: `C-c r` w mapie klawiszy Emacs, Ctrl+Shift+B (⌘⇧B w macOS) w VS Code) na pliku Ruby uruchamia go zgodnie z tym, czym jest, w folderze projektu (najbliższym
z `Gemfile`) i pod `bundle exec`, gdy bundle jest zainstalowany:

- plik **RSpec** (`…_spec.rb`) uruchamia na nim `rspec`;
- plik **Minitest** (`…_test.rb`, `test_….rb`) uruchamia na nim `bin/rails test`
  w aplikacji Rails, a w przeciwnym razie `ruby -Itest`;
- `config.ru` lub `bin/rails` aplikacji **Rails** startuje serwer deweloperski
  aplikacji, `bin/rails server`, na pierwszym wolnym porcie od 3000;
- inna aplikacja **Rack** (Sinatra, Roda, sama aplikacja Rack: `config.ru` w
  folderze projektu) startuje swój serwer, `rackup`, na pierwszym wolnym porcie od
  9292, ze swojego `config.ru`, pliku Ruby na najwyższym poziomie projektu (takiego jak
  `app.rb` w Sinatrze) lub pliku w `app/` lub `config/`;
- każdy inny plik z własnym kodem działa jako `ruby file`. Plik zawierający tylko klasy,
  moduły i metody nie dostaje ▶.

Serwer nasłuchuje na `127.0.0.1`, a pasek stanu podaje jego adres, na
przykład *Obsługa http://127.0.0.1:3000*.

**Debuguj plik** robi to samo pod debugerem (zobacz
[Debugowanie Ruby](#debugging)). Naciśnięte w dowolnym pliku w `app/` lub `config/`
aplikacji Rails, takim jak kontroler, lub w `app.rb` aplikacji Rack, Debugowanie
serwuje aplikację.

![shelf.rb z przykładu Ruby w edytorze, znacznik uruchamiania w wierszu 1, panel Struktura z metodami checkout i parse_quantity, a pod spodem panel Uruchamianie z wyjściem skryptu i Process finished with exit code 0](/screenshots/docs/lang-ruby.png "Uruchom plik na skrypcie Ruby: wyjście trafia do panelu Uruchamianie.")

## Testy

**Uruchom test przy kursorze** (`test.runAtCaret`) w pliku RSpec lub Minitest uruchamia
tylko test przy kursorze: dla RSpec przykład lub grupę w tym wierszu
(`rspec file:line`), w aplikacji Rails test w tym wierszu
(`bin/rails test file:line`), a dla zwykłego Minitest `def test_…` lub
`test "…"`, w którym jest kursor (`-n test_name`). Uruchom plik uruchamia cały plik.
Wyniki wypełniają [Wyniki testów](/docs/test-runner).

## Debugowanie

Ruby jest debugowany za pomocą rdbg, debugera gemu `debug` Ruby, który Ruby 3.1
i nowsze dostarczają. **Debugowanie: Start / Kontynuuj** (`debug.start`: `C-c C-d d` w
mapie klawiszy Emacs, F5 w mapach klawiszy VS Code, CUA i Sublime Text, Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) lub **Debuguj
plik** uruchamia plik pod rdbg tak, jak uruchamia go [Uruchom plik](#running), i zatrzymuje się na
twoich punktach przerwania:

- **skrypt** działa z `ruby` i argumentami ustawionymi przez **Plik: Uruchom z
  argumentami…**;
- plik **RSpec** lub **Minitest** uruchamia swoje testy. **Debuguj test przy kursorze**
  uruchamia tylko test przy kursorze: dla RSpec przykład lub grupę w tym wierszu
  (`rspec file:line`), w aplikacji Rails test w tym wierszu
  (`bin/rails test file:line`), a dla zwykłego Minitest `def test_…` lub
  `test "…"`, w którym jest kursor (`-n test_name`);
- aplikacja **Rails**: Debugowanie na kontrolerze, modelu lub innym pliku w `app/` lub
  `config/` startuje `bin/rails server`, a każde wysłane do niego żądanie zatrzymuje się na
  twoich punktach przerwania. Zatrzymaj kończy serwer;
- aplikacja **Rack**, taka jak **Sinatra**: Debugowanie na jej `app.rb` (lub `config.ru`)
  startuje jej serwer pod `rackup`, a żądanie zatrzymuje się w twoich trasach w ten sam
  sposób.

W Ruby 4.0 i nowszym serwer uruchamiany pod `bundle exec` potrzebuje gemu `debug`
w swoim `Gemfile` (`gem "debug", group: :development`; aplikacje Rails już go
wymieniają): serwer debugowania rdbg wczytuje `irb`, który nie jest już gemem domyślnym.
Bez niego konsola debugowania pokazuje własny komunikat rdbg z prośbą o niego. Wyjście programu
trafia do konsoli debugowania.
[Punkty przerwania na wyjątkach](/docs/debugging-breakpoints#exception-breakpoints) Ruby, **Ruby: any raised exception**
i **Ruby: RuntimeError**, są domyślnie wyłączone, jak w VS Code.

## Instalowanie rdbg

Editora znajduje `rdbg` tak, jak ustawiono na karcie **Ruby (rdbg)** w **Ustawienia →
Debugowanie**, w przeciwnym razie w PATH, a dalej w twoich własnych folderach gemów (takich jak
`~/.local/share/gem/ruby/*/bin`). Przycisk **Zainstaluj…** na karcie uruchamia
`gem install --user-install debug`, co umieszcza go w twoim folderze gemów, bo
własny folder gemów systemowego Ruby należy do roota.

Konfiguracja `rdbg` w [launch.json](/docs/debugging-sessions#launchjson-configurations) może też uruchomić
skrypt pod `bundle exec` lub dołączyć do programu uruchomionego przez `rdbg --open`.
