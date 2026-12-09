---
title: PHP
description: "Uruchamianie skryptów PHP, aplikacji webowych i testów PHPUnit oraz debugowanie PHP z Xdebug."
source: 2d13f55a6449
---

PHP dostaje analizę kodu od `phpactor`, uruchamia skrypty, aplikacje webowe i
testy PHPUnit z marginesu i jest debugowany przez Xdebug.

## Serwer języka

Serwerem języka PHP jest `phpactor`. Editora znajduje go w PATH albo instaluje
go za ciebie; zobacz [serwery języka](/docs/lsp#servers-are-auto-detected-never-bundled).

## Uruchamianie

<a id="running-php-files"></a>*Uruchom plik* (`file.run`: `C-c r` w mapie klawiszy Emacs, Ctrl+Shift+B (⌘⇧B w macOS) w VS Code) uruchamia plik PHP
zgodnie z tym, czym on jest:

- **skrypt** uruchamia się jako `php file` w swoim folderze;
- **`index.php`** aplikacji webowej jest serwowany przez wbudowany serwer WWW PHP
  w jego folderze: `php -S 127.0.0.1:8000 -t public`. Używany jest pierwszy wolny
  port od 8000, a adres pojawia się w konsoli Uruchamianie, gotowy do kliknięcia;
- `artisan` lub `public/index.php` aplikacji **Laravel** jest serwowany tak, jak
  serwuje go `php artisan serve`: wbudowanym serwerem w `public/`, z routerem
  Laravela. Najpierw uruchom `composer install`: router jest w `vendor/`;
- **plik testów PHPUnit** (`…Test.php` z klasą `TestCase`) uruchamia swoje testy
  przez PHPUnit projektu (`vendor/bin/phpunit`, a w przeciwnym razie `phpunit` z twojego
  PATH), w folderze swojego `phpunit.xml` lub `composer.json`.

**Debuguj plik** robi to samo z Xdebug (zobacz
[Debugowanie PHP](#debugging)). Użyte w pliku klasy aplikacji webowej, Debuguj
serwuje aplikację, do której należy ten plik.

![shelf.php w edytorze, panel Struktura z listą klasy Item oraz funkcji checkout i parseQuantity z ich typami zwracanymi oraz panel Uruchamianie z wyjściem skryptu i komunikatem Process finished with exit code 0](/screenshots/docs/lang-php.png "Skrypt PHP uruchomiony poleceniem Uruchom plik.")

## Testy

**Uruchom test przy kursorze** (`test.runAtCaret`) w pliku testów PHPUnit uruchamia
tylko test, w którym stoi kursor (`--filter`): metodę o nazwie `test…` albo oznaczoną `#[Test]`
lub `@test`. W innym miejscu pliku uruchamiają się wszystkie jego testy. Wyniki trafiają do
[Wyników testów](/docs/test-runner).

## Debugowanie

PHP jest debugowany przez [Xdebug](https://xdebug.org), za pośrednictwem PHP Debug
(vscode-php-debug), adaptera używanego przez VS Code. **Debugowanie: Start / Kontynuuj**
(`debug.start`: `C-c C-d d` w mapie klawiszy Emacs, F5 w mapach klawiszy VS Code, CUA i
Sublime Text, Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) lub **Debuguj plik** uruchamia plik tak, jak
uruchamia go [Uruchom plik](#running), z Xdebug włączonym na to uruchomienie, i zatrzymuje się na twoich punktach przerwania:

- **skrypt** uruchamia się z argumentami ustawionymi przez **Plik: Uruchom z argumentami…**;
- **aplikacja webowa**: Debuguj na jej `index.php`, na `artisan` Laravela lub na dowolnym pliku klasy
  aplikacji uruchamia wbudowany serwer WWW PHP, tak jak robi to *Launch Built-in
  web server* w VS Code. Każde wysłane do niego żądanie zatrzymuje się na twoich punktach przerwania i jest
  wątkiem sesji. Zatrzymaj kończy serwer;
- **plik testów PHPUnit** uruchamia swoje testy. **Debuguj test przy kursorze** uruchamia tylko
  test, w którym stoi kursor: metodę o nazwie `test…` albo oznaczoną `#[Test]` lub
  `@test`. W innym miejscu pliku uruchamiają się wszystkie jego testy.

Wyjście programu trafia do konsoli debugowania. [Punkty przerwania na wyjątkach](/docs/debugging-breakpoints#exception-breakpoints) PHP
(wyjątki, błędy, ostrzeżenia, powiadomienia, przestarzałe elementy lub wszystko) są domyślnie
wyłączone.

PHP nie ma Dołącz do procesu: to Xdebug łączy się z debugerem, który na niego nasłuchuje.
**Debugowanie: Nasłuchuj Xdebug** (`debug.listenXdebug`, także w **Uruchom ▸ Uruchom i
dołącz**) uruchamia PHP Debug nasłuchujący na porcie Xdebug, 9003, bez pliku
launch.json. PHP uruchomiony przez ciebie zatrzymuje się wtedy na twoich punktach przerwania: żądanie
do twojego własnego serwera WWW albo skrypt uruchomiony z ustawionym `XDEBUG_SESSION`, gdy Xdebug
ma ustawione łączenie (`xdebug.mode=debug`, z `xdebug.start_with_request=yes`
lub wyzwalaczem). Sesja nasłuchuje, dopóki jej nie zatrzymasz.
Konfiguracja `php` w [launch.json](/docs/debugging-sessions#launchjson-configurations) bez
`program`, czyli *Listen for Xdebug* z VS Code, robi to samo z własnym portem i
mapowaniem ścieżek.

## Instalacja Xdebug i PHP Debug

PHP wymaga zainstalowanego rozszerzenia Xdebug (w Debianie i Ubuntu pakietu
`php-xdebug`), a adapter działa na Node.js 20.18 lub nowszym. Editora
znajduje PHP Debug tak, jak ustawiono na karcie **PHP (Xdebug)** w **Ustawienia → Debugowanie**
(jego `phpDebug.js` lub folder rozpakowanego rozszerzenia), a w przeciwnym razie we własnej
instalacji, a w przeciwnym razie w rozszerzeniu PHP Debug z VS Code (`xdebug.php-debug`). Przycisk
**Zainstaluj…** na karcie pobiera PHP Debug 1.40.2. Editora nie instaluje PHP ani Xdebug.
