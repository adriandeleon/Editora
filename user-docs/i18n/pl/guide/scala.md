---
title: Scala
description: "Metals, uruchamianie programów i skryptów Scala oraz debugowanie Scali."
source: 07d72af1515b
---

Scala dostaje analizę kodu od Metals, uruchamia programy i skrypty `.sc` z marginesu i jest debugowana przez Metals.

![Shelf.test.scala w edytorze, zestaw testów munit, którego testy sprawdzają półkę, oraz panel Struktura z listą ShelfSuite i wywołań Shelf, Pricing i Restock wewnątrz jego testów](/screenshots/docs/lang-scala.png "Zestaw testów munit w Scali i jego konspekt w panelu Struktura.")

## Serwer języka

Serwerem Scali jest [Metals](https://scalameta.org/metals/) 1.6.9. Zainstaluj go
z jego karty w Ustawienia → LSP, z banera w pliku `.scala` lub poleceniem
**Instalacja: Serwer języka…**. Do czasu instalacji nie ma polecenia: instalator
ustawia je na `java` z opcjami JVM serwera Metals i pobranymi plikami jar, a
Editora uruchamia je na JDK wybranym dla Maven, Gradle i Uruchom, a nie na
pierwszym `java` w Twoim `PATH`.

Metals pracuje na buildzie, który znajdzie w katalogu głównym obszaru roboczego:
buildzie sbt (`build.sbt`), buildzie Mill (`build.mill` lub `build.sc` z Mill 0.x),
projekcie Scala CLI (`project.scala`), buildzie już wyeksportowanym przez BSP
(`.bsp/`) albo buildzie Gradle lub Maven. Gdy zobaczy go po raz pierwszy, pyta,
czy **zaimportować build**; pytanie pojawia się jako okno dialogowe, a edytor
pozostaje używalny, gdy jest ono otwarte. Każde pytanie serwera z przyciskami dostaje takie samo okno dialogowe. Import uruchamia narzędzie budowania i kompiluje projekt, co
za pierwszym razem trwa minutę lub dłużej. Metals pokazuje postęp na pasku
stanu. W folderze, któremu nie zaufałeś, Metals czeka, aż mu zaufasz (zobacz
[Serwery, które wczytują build projektu](/docs/lsp#servers-that-load-a-projects-build)).

Zgłasza błędy kompilatora oraz oferuje uzupełnianie, podpowiedzi po najechaniu,
przejście do definicji, odwołania, zmianę nazwy, konspekt i formatowanie (z
plikiem `.scalafmt.conf`). Gdy Metals prosi o wartość lub o własny wybór,
otwiera się pole tekstowe lub okno wyboru.

Plik `build.sbt`, `build.mill`, `build.sc` lub `project.scala` w katalogu
głównym projektu sprawia, że [Doctor](/docs/doctor) oczekuje serwera Metals.

## Uruchamianie

<a id="running-scala-files"></a>Sposób uruchomienia pliku Scala zależy od buildu, do którego należy:

- Plik buildu **sbt** (z `build.sbt` powyżej) uruchamia swoją klasę główną
  przez sbt, w konsoli sbt [okna Wyjście](/docs/build-tools):
  `sbt "runMain demo.hello"` z Twoimi argumentami, z katalogu głównego buildu
  (najwyższego folderu z `build.sbt`).
- Plik buildu **Mill** uruchamia się przez Mill w ten sam sposób:
  `./mill app.runMain demo.hello`, gdzie `app` to moduł, którego folder `src`
  zawiera plik. Jeśli projekt ma własny program uruchamiający `./mill`, jest on używany.
- Plik buildu **Gradle** lub **Maven** uruchamia się z okna narzędzi tego
  buildu; Uruchom informuje o tym, zamiast uruchamiać sam plik.
- Każdy inny plik oraz skrypt `.sc` uruchamia się przez **Scala CLI**:
  `scala-cli run Main.scala -- args`. W projekcie Scala CLI (folderze z
  `project.scala`) uruchamiany jest cały folder z klasą główną pliku. Scala
  CLI odczytuje dyrektywy `//> using` dotyczące zależności i wersji Scali.

sbt i Mill kompilują i uruchamiają własny kod Scala buildu (`build.sbt` i
`project/`, `build.mill` lub `build.sc`), a Scala CLI z folderem projektu
uruchamia makra i wtyczki kompilatora każdego znajdującego się tam źródła.
Dlatego pierwsze uruchomienie w folderze, któremu nie zaufałeś, prosi Cię o
[zaufanie folderowi](/docs/trusted-folders), tak jak
[narzędzia budowania](/docs/build-tools), i tak samo robi Debugowanie; odmowa
niczego nie uruchamia. Plik, który Scala CLI uruchamia samodzielnie, jest
uruchamiany bez pytania.

Scala CLI działa na JDK wybranym w Ustawieniach do budowania i uruchamiania,
który Editora przekazuje jako `JAVA_HOME`. Editora szuka go jako `scala-cli` w
Twoim `PATH`, potem jako `scala` (polecenie `scala` to Scala CLI od Scali 3.5),
a potem jako `scalacli` i `scala` z SDKMAN. Gdy żadnego nie ma, Uruchom
informuje, że Scala CLI nie jest zainstalowane, zamiast cokolwiek uruchamiać.
Pierwsze uruchomienie danej wersji Scali pobiera jej kompilator, więc trwa
dłużej.

## Testy

Testy Scali uruchamiają się własnym zadaniem testowym buildu z jego
[okna zadań](/docs/build-tools): `test` w sbt, `__.test` w Mill, `test` w
Scala CLI. Ich wyjście zostaje w konsoli Wyjście, ponieważ okno
[Wyniki testów](/docs/test-runner) jeszcze go nie odczytuje, a plik
testów Scali nie ma ▶ przy poszczególnych testach.

## Debugowanie

Plik buildu sbt, Mill, Gradle lub Maven jest debugowany przez
[Metals](#language-server), który zaimportował build: Debugowanie prosi Metals o
skompilowanie celu buildu, do którego należy plik, i uruchomienie jego adaptera
debugowania, który uruchamia program na ścieżce klas buildu. Metals musi być
zainstalowany, uruchomiony dla tego pliku i musi zakończyć import buildu; w
przeciwnym razie Debugowanie o tym informuje. Pierwsza sesja czeka na kompilację.

Skrypt `.sc`, plik poza jakimkolwiek buildem i projekt Scala CLI są debugowane
debugerem wbudowanym w Editorę, więc nie trzeba niczego instalować: program
uruchamia się przez Scala CLI tak jak przy Uruchom, a agent debugera jest
przekazywany jako `--java-opt`. Punkty przerwania są wiązane według nazwy pliku,
ponieważ pakiet pliku Scala nie musi odpowiadać jego folderowi. Praca krokowa
pomija bibliotekę standardową (`scala.runtime`, kolekcje, `Predef`). Ramka
lambdy ma nazwę `Main { lambda }`, definicja najwyższego poziomu `Main.greet`, a
metody obiektu `Util.twice`. Zmienne lokalne, `this` i pola są wyświetlane bez
uruchamiania jakiegokolwiek kodu w programie. Warunkowe punkty przerwania i
punkty logowania nie są tam jeszcze obsługiwane.
