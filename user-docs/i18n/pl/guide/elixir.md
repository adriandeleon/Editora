---
title: "Elixir"
description: "ElixirLS do analizy kodu i debugowania, uruchamianie projektów Mix, aplikacji Phoenix i testów ExUnit."
source: ebb2422c9752
---

Elixir dostaje analizę kodu i debugowanie od ElixirLS, serwera i
debugera w jednym, i uruchamia się za pomocą Mix.

![lib/shelf.ex w edytorze, defmodule z moduledoc, oraz panel Struktura z funkcjami modułu Shelf: main, checkout, parse_quantity oraz prywatnymi parse_or i format](/screenshots/docs/lang-elixir.png "Moduł Elixir i jego konspekt w panelu Struktura.")

## Serwer języka

Serwerem języka Elixir jest ElixirLS (zobacz
[serwery języka](/docs/lsp#servers-are-auto-detected-never-bundled)); jest
instalowany razem z debugerem, jak opisano w części [Instalowanie
ElixirLS](#installing-elixirls).

Szablony Phoenix, EEx (`.html.eex`, `.leex`) i HEEx (`.heex`), to
[szablony HTML](/docs/html), których kod Elixira jest kolorowany jako Elixir; tak samo
kod Elixira wewnątrz sigili `~H` i `~L` w pliku Elixir.

## Uruchamianie

*Uruchom plik* (`file.run`: `C-c r` w mapie klawiszy Emacs, Ctrl+Shift+B (⌘⇧B w macOS) w VS Code) w projekcie Mix
(najbliższym folderze z `mix.exs`) uruchamia, w folderze projektu:

- dla pliku testów (`…_test.exs`): `mix test` na nim;
- dla innego skryptu (`.exs`): `mix run script.exs`, z wczytanym projektem.
  Własne pliki konfiguracyjne Mix, takie jak `mix.exs` i `config/*.exs`, nie dostają
  ▶;
- dla modułu (`.ex`): projekt, `mix run` (z `--no-halt`, gdy jego
  aplikacja uruchamia drzewo nadzoru, które działa, dopóki go nie zatrzymasz);
- dla modułu aplikacji **Phoenix** (`:phoenix` wśród zależności w
  `mix.exs`): jej serwer WWW, `mix phx.server`, na porcie ustawionym we własnej
  konfiguracji aplikacji (4000, chyba że jest tam inaczej).

Mix kompiluje projekt i jego zależności, co uruchamia ich kod, więc
Editora najpierw prosi o [zaufanie do folderu](/docs/trusted-folders).
Plik spoza projektu Mix uruchamia się przez `elixir file`.

## Testy

**Uruchom test przy kursorze** (`test.runAtCaret`) w pliku testów uruchamia tylko test lub
`describe` przy kursorze (`mix test file:line`), a jego wyniki wypełniają
[Wyniki testów](/docs/test-runner) test po teście. Debugowanie testu jest
opisane w części [Debugowanie](#debugging).

## Debugowanie

Elixir jest debugowany za pomocą ElixirLS (debugera rozszerzenia ElixirLS dla
VS Code), który uruchamia zadanie Mix z modułami twojego projektu pod debugerem
Erlanga. **Debugowanie: Start / Kontynuuj** (`debug.start`: `C-c C-d d` w mapie klawiszy
Emacs, F5 w mapach klawiszy VS Code, CUA i Sublime Text, Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) lub **Debuguj plik** w
projekcie Mix (folderze z `mix.exs`):

- na pliku testów (`…_test.exs`) uruchamia na nim `mix test`. **Debuguj test przy kursorze**
  (`test.debugAtCaret`) uruchamia tylko test lub `describe` przy kursorze
  (`mix test file:line`);
- na innym skrypcie (`.exs`) uruchamia go z wczytanym projektem,
  `mix run script.exs`;
- na module (`.ex`) uruchamia projekt, `mix run` (z `--no-halt`, gdy jego
  aplikacja uruchamia drzewo nadzoru, które działa, dopóki go nie zatrzymasz);
- na module aplikacji **Phoenix** uruchamia jej serwer WWW, `mix phx.server`: otwórz
  stronę w przeglądarce, a punkt przerwania w kontrolerze, LiveView lub plugu
  zatrzymuje się, podczas gdy to żądanie czeka. Serwer działa, dopóki nie naciśniesz **Zatrzymaj**.

Punkty przerwania zatrzymują się w modułach i testach twojego projektu, z ich zmiennymi.
ElixirLS uruchamia tylko zadania Mix, więc skrypt spoza projektu Mix nie jest debugowany:
Editora o tym informuje, a *Uruchom plik* uruchamia go przez `elixir`. Debugowanie zadaje to samo
pytanie o zaufanie co Uruchom plik. Pierwsze uruchomienie debugowania projektu najpierw kompiluje go
wraz z zależnościami, co może potrwać minutę lub dłużej; wyjście kompilatora
jest w tym czasie widoczne w konsoli debugowania. Naciśnięte, gdy serwer języka Elixir
jeszcze się uruchamia, Debugowanie najpierw na niego czeka (pasek stanu o tym informuje): oba startują
z tej samej instalacji ElixirLS, a debuger ElixirLS zawodzi, gdy startuje
obok niego. Na obciążonym komputerze debuger ElixirLS czasem zatrzymuje się podczas
startu, zanim twój program się uruchomi (wyścig w samym ElixirLS): Editora uruchamia go
ponownie jeden raz, a konsola debugowania o tym informuje.

## Instalowanie ElixirLS

Editora znajduje ElixirLS tak, jak ustawiono na karcie **Elixir (ElixirLS)** w **Ustawienia →
Debugowanie** (jego `debug_adapter.sh` lub folder rozpakowanego wydania), w przeciwnym razie we
własnej instalacji, a dalej w rozszerzeniu ElixirLS dla VS Code. Przycisk **Zainstaluj…** na karcie
pobiera ElixirLS 0.31.1, który jest też
[serwerem języka](/docs/lsp) Elixir. ElixirLS potrzebuje Elixira i Erlanga w twoim `PATH`;
jego pierwszy start go kompiluje, co trwa minutę lub dwie. Debian i Ubuntu
dzielą Erlanga na pakiety: debuger potrzebuje `erlang-debugger`, a pierwszy
start potrzebuje `erlang-dev` (`sudo apt install erlang-dev erlang-debugger`).
