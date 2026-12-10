---
title: Clojure
description: "clojure-lsp, uruchamianie plików Clojure przez Clojure CLI, Leiningen lub Babashka oraz debugowanie Clojure."
source: bbd802d6db58
---

Clojure dostaje analizę kodu od `clojure-lsp`, uruchamia pliki przez Clojure CLI, Leiningen lub Babashka i jest debugowany debugerem Javy.

![src/shelf/core.clj w edytorze ze znacznikiem uruchamiania przy formie ns oraz panel Struktura z listą przestrzeni nazw shelf.core oraz items, checkout i parse-quantity z ich wektorami argumentów](/screenshots/docs/lang-clojure.png "Przestrzeń nazw Clojure i jej konspekt w panelu Struktura.")

## Serwer języka

Serwerem Clojure jest clojure-lsp. Editora używa `clojure-lsp` z twojego `PATH`
albo instaluje własną kopię z karty serwera w Ustawienia → LSP, z banera w
pliku Clojure lub poleceniem **Instalacja: Serwer języka…**. Instalowana jest
natywna wersja dla twojej platformy (Linux i macOS na x64 i arm64, Windows na
x64), przypięta do jednego wydania i sprawdzana względem jej sumy SHA-256.

Obsługuje pliki `.clj`, `.cljs`, `.cljc` i `.edn`, oferując diagnostykę clj-kondo,
uzupełnianie, podpowiedzi po najechaniu, przejście do definicji, odwołania,
zmianę nazwy, akcje kodu, konspekt i formatowanie. Aby rozwiązać zależności
projektu, prosi własne narzędzie projektu o ścieżkę klas (`clojure -Spath`, `lein classpath`,
`bb print-deps` lub `npx shadow-cljs classpath`), które znajduje w tym samym
`PATH`, jaki Editora daje każdemu serwerowi języka. Bez tego narzędzia nadal
działa na własnych plikach projektu. W folderze, któremu nie zaufałeś, plik
`project.clj`,
`build.boot`, `shadow-cljs.edn` lub `.lsp/config.edn` sprawia, że serwer czeka, aż mu zaufasz
(zobacz [Serwery, które wczytują build projektu](/docs/lsp#servers-that-load-a-projects-build)).

Serwer działa osobno dla każdego katalogu głównego projektu: folderu z
`deps.edn`, `project.clj`,
`bb.edn`, `shadow-cljs.edn` lub `build.boot`, a w przeciwnym razie repozytorium.
Każdy z tych plików w katalogu głównym projektu sprawia też, że [Doctor](/docs/doctor)
oczekuje serwera Clojure.

## Uruchamianie

<a id="running-clojure-files"></a>Plik Clojure uruchamia się jednym z trzech narzędzi, wybranym na podstawie pliku i
jego projektu, czyli najbliższego folderu powyżej z `deps.edn`, `project.clj` lub
`bb.edn`:

| Plik | Uruchamia się jako |
| --- | --- |
| przestrzeń nazw z `-main` w projekcie `deps.edn` | `clojure -M -m my-app.core`, w folderze projektu |
| przestrzeń nazw z `-main` w projekcie `project.clj` | `lein run -m my-app.core`, w folderze projektu |
| przestrzeń nazw z `-main` poza projektem | `clojure -M -m hello`, z folderem pliku w ścieżce klas |
| każdy inny plik `.clj` lub `.cljc` | skrypt: `clojure -M <file>` (lub `lein run -m clojure.main <file>`) |
| plik `.bb`, skrypt `#!/usr/bin/env bb` lub dowolny plik projektu mającego tylko `bb.edn` | `bb <file>` |

Przestrzeń nazw uruchamia się przez `-m` tylko wtedy, gdy jej nazwa odpowiada
ścieżce, tak jak
`my-app.core` w `src/my_app/core.clj`, aby narzędzie mogło ją znaleźć w ścieżce
klas. Przestrzeń nazw spoza `src` jest do niej dodawana na czas uruchomienia.
Projekt mający zarówno `deps.edn`, jak i `project.clj` uruchamia się przez
Clojure CLI.

Uruchomienie w folderze projektu wczytuje własny plik projektu, który może
uruchamiać własny kod: Leiningen wykonuje `project.clj` i jego wtyczki, alias
`deps.edn`
może dodać opcje JVM, takie jak `-javaagent`, a Babashka odczytuje `bb.edn`.
Dlatego Uruchom i Debuguj na pliku takiego projektu najpierw proszą cię o
[zaufanie folderowi](/docs/trusted-folders), tak jak
[okno zadań](/docs/build-tools#clojure) narzędzia; odmowa niczego nie
uruchamia, a Uruchom ponownie pyta znowu, jeśli w międzyczasie cofnąłeś
zaufanie. Plik poza projektem jest uruchamiany bez pytania.

Clojure CLI i Leiningen działają na JDK wybranym w Ustawieniach do budowania i
uruchamiania. Od Clojure 1.10.1 CLI zapisuje ślad stosu nieprzechwyconego
wyjątku do pliku tymczasowego i wypisuje tylko podsumowanie; Uruchom ustawia
`clojure.main.report=stderr`, więc cały raport trafia do konsoli Uruchamianie, a
jego ramki są linkami.

Editora szuka `clojure`, `lein` i `bb` w twoim `PATH`. Gdy brakuje tego, którego
potrzebuje plik, Uruchom informuje o tym, zamiast cokolwiek uruchamiać. W
Windows Clojure CLI najlepiej używać w WSL; zobacz
[Uruchamianie w kontenerze lub WSL](/docs/run-debug#running-in-a-container-or-wsl).

Polecenie `clojure` z pakietu `clojure` w Debianie i Ubuntu (oraz w Fedorze)
nie jest Clojure CLI: uruchamia tylko `clojure.main`, bez `-M`,
bez bibliotek z `deps.edn` i bez aliasów. Gdy to ono jest poleceniem `clojure` w twoim
`PATH`, Uruchom i Debuguj uruchamiają plik na `java` z plikiem jar Clojure z tego pakietu
i `clojure.main` (`java -cp <jar>:src clojure.main -m my-app.core`),
a pasek stanu o tym informuje. Projekt `deps.edn` z listą bibliotek nie może
uruchomić się w ten sposób, a Uruchom podaje, co zainstalować. Doctor oznacza
takie polecenie `clojure` w sekcji Narzędzia budowania. Aby zdobyć prawdziwe CLI,
postępuj według
[Install Clojure](https://clojure.org/guides/install_clojure).

## Testy

Testy Clojure uruchamia się z [okna Clojure CLI, Leiningen lub
Babashka](/docs/build-tools#clojure), na przykład aliasem `-M:test` lub przez `lein test`.
Ich wyjście zostaje w konsoli Wyjście, ponieważ okno
[Wyniki testów](/docs/test-runner) nie odczytuje wyjścia programów
uruchamiających testy Clojure, a plik testów Clojure nie ma ▶ przy
poszczególnych testach.

## Debugowanie

Clojure jest debugowany tym samym wbudowanym debugerem co Groovy, bez
instalowania czegokolwiek. Debugowanie pliku Clojure uruchamia go tak jak
[Uruchom](#running), przez Clojure CLI lub Leiningen, a debugowanie
konfiguracji uruchomienia skryptu Clojure używa pliku, argumentów, folderu,
środowiska, JDK i argumentów VM tej konfiguracji.

- **Punkty przerwania** działają w funkcjach przestrzeni nazw i w formach
  najwyższego poziomu skryptu. Clojure kompiluje `src/my_app/core.clj` do klas, które podają
  `core.clj` jako swoje źródło, i po tym punkt przerwania je znajduje.
- **Praca krokowa** przechodzi od wiersza do wiersza twojego kodu i przeskakuje
  środowisko uruchomieniowe Clojure oraz `clojure.core`.
- **Ramki** mają nazwy takie, jakie Clojure nadaje funkcji, na przykład
  `my-app.core/greet` (a nie nazwę klasy `my_app.core$greet`).
- **Zmienne** pokazują zmienne lokalne ramki, utrzymywane przy życiu przez całą
  funkcję w trakcie sesji (`clojure.compiler.disable-locals-clearing`), więc
  zmienną lokalną można odczytać także po jej ostatnim użyciu. Wartość jest
  wyświetlana jako jej klasa, na przykład `PersistentVector`; rozwiń ją, aby
  zobaczyć jej pola. Aby ją wyświetlić, nic w programie nie jest wywoływane.
- **Wyjątki**: wyjątek, który opuszcza twój kod nieprzechwycony, zatrzymuje
  program tam, gdzie został zgłoszony; domyślnie włączone, tak jak w Groovy.

Skryptów Babashka nie da się debugować: `bb` to program natywny, bez maszyny
JVM, do której debuger mógłby się dołączyć. Debugowanie informuje o tym i
niczego nie uruchamia; uruchom skrypt albo debuguj ten sam kod przez Clojure
CLI.

Debuger widzi klasy, do których skompilowano twoje pliki w chwili, gdy program
je wczytał. Funkcja przedefiniowana z REPL jest kompilowana ponownie do nowej
klasy, więc punkt przerwania ustawiony przed przedefiniowaniem w niej się nie
zatrzymuje, a kod obliczony w REPL nie ma pliku, w którym mógłby się zatrzymać.
Warunki punktów przerwania i komunikaty dziennika, obliczanie wyrażeń oraz
debugowanie na zdalnym hoście nie są jeszcze obsługiwane, tak jak w Groovy.
