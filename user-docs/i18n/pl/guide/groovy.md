---
title: Groovy
description: "Serwer języka Groovy, uruchamianie skryptów Groovy, testy Groovy i Spock oraz debugowanie Groovy."
source: 82061bb00516
---

Groovy dostaje analizę kodu od `gls`, uruchamia skrypty i klasy z marginesu i jest debugowany debugerem Javy.

![shelf.groovy w edytorze ze znacznikiem uruchamiania w wierszu 1, listą pozycji i panelem Struktura z listą metod checkout i parseQuantity wraz z ich typami zwracanymi](/screenshots/docs/lang-groovy.png "Skrypt Groovy i jego konspekt w panelu Struktura.")

## Serwer języka

Serwerem Groovy jest `gls` z projektu gvy. Zainstaluj go z jego karty w Ustawienia → LSP, z banera
w pliku `.groovy` lub poleceniem **Instalacja: Serwer języka…**. Do czasu
instalacji nie ma polecenia. Instalator ustawia je na `java -jar` z pobranym
plikiem jar, a Editora uruchamia je na JDK wybranym dla Maven, Gradle i
Uruchom, a nie na pierwszym `java` w Twoim `PATH`.

Zgłasza błędy kompilatora Groovy oraz oferuje uzupełnianie, podpowiedzi po
najechaniu, przejście do definicji, odwołania, zmianę nazwy, konspekt i
formatowanie. Reguły stylu CodeNarc są wyłączone: oznaczają niemal każdy wiersz
zwykłego kodu Groovy.

Przy starcie serwer rozwiązuje zależności buildu Gradle lub Maven, co uruchamia
build. W folderze, któremu nie zaufałeś, obecny tam build sprawia, że serwer
czeka, aż zaufasz folderowi (zobacz
[Serwery, które wczytują build projektu](/docs/lsp#servers-that-load-a-projects-build));
luźny skrypt lub `Jenkinsfile` bez buildu obok uruchamia się normalnie.

Plik `Jenkinsfile` w katalogu głównym projektu sprawia, że [Doctor](/docs/doctor)
oczekuje serwera Groovy, tak jak otwarty plik `.groovy`. Sam `build.gradle`
tego nie robi, ponieważ większość projektów Gradle ze skryptem budowania w
Groovy to projekty Java.

## Uruchamianie

<a id="running-groovy-scripts"></a>Plik Groovy uruchamia się przez `groovy` na JDK wybranym w Ustawieniach do budowania i
uruchamiania (tym samym, którego używają Maven, Gradle i Java), który Editora
przekazuje jako `JAVA_HOME`. Editora szuka `groovy` przez `GROOVY_HOME`, potem w
Twoim `PATH`, a potem w SDKMAN. Gdy żadne z nich go nie ma, Uruchom informuje,
że Groovy nie jest zainstalowany, zamiast cokolwiek uruchamiać. Skrypt budowania
Gradle (`build.gradle`) i
`Jenkinsfile` to także Groovy, ale nie dostają ▶: nikt nie uruchamia ich jako
programu.

## Testy

W projekcie Maven lub Gradle plik testów Groovy dostaje ▶ na marginesie przy
każdym teście i przy swojej klasie, a **Uruchom test przy kursorze**
(`test.runAtCaret`) uruchamia test, w którym stoi kursor, lub całą klasę, gdy
kursor jest między testami:

- Testy **JUnit**: metoda `void` lub `def` oznaczona `@Test` (lub
  `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate`).
- Specyfikacje **Spock**: klasa rozszerzająca `Specification`. Każda metoda
  funkcji, taka jak `def "adds a book"()`, jest testem, bez adnotacji.

Uruchom test przy kursorze i Debuguj test przy kursorze wymagają projektu Maven
lub Gradle, tak jak ikony ▶ na marginesie. Test uruchamia się przez zadanie
testowe buildu (w Maven `-Dtest=`, w Gradle `--tests`), a jego wyniki trafiają
do [Wyników testów](/docs/test-runner). **Debuguj test przy kursorze**
(`test.debugAtCaret`) uruchamia wstrzymaną maszynę JVM testu i dołącza do niej
debuger, tak jak w przypadku [testu Java](/docs/test-runner).

## Debugowanie

Groovy jest debugowany debugerem wbudowanym w Editorę, więc nie trzeba niczego
instalować. Debugowanie pliku Groovy uruchamia go tak jak [Uruchom](#running), a
debugowanie konfiguracji uruchomienia skryptu Groovy używa skryptu, argumentów,
folderu, środowiska, JDK i argumentów VM tej konfiguracji.

- **Punkty przerwania** działają w skryptach, klasach i domknięciach.
- **Praca krokowa** przechodzi od wiersza do wiersza Twojego kodu i przeskakuje
  własne środowisko uruchomieniowe Groovy, które leży między niemal każdymi
  dwoma wywołaniami skryptu.
- **Zmienne** pokazują zmienne lokalne ramki, `this` oraz pola dowolnego
  obiektu lub elementy tablicy. Ramka domknięcia ma nazwę metody, w której się
  znajduje, na przykład `Report.run { closure }`.
- **Podpowiedź po najechaniu i Obserwowane** odczytują zmienną lub ścieżkę pól,
  taką jak `order.total`. Nigdy nie wywołują metody, więc podglądanie nie może
  zmienić programu.
- **Wyjątki**: wyjątek, który opuszcza Twój kod nieprzechwycony, zatrzymuje
  program tam, gdzie został zgłoszony. W Groovy jest to domyślnie włączone;
  **Przerwij na przechwyconych wyjątkach** zatrzymuje też na wyjątkach, które
  przechwytuje Twój własny kod. Wyjątki, które Groovy zgłasza i przechwytuje
  wewnątrz swojego środowiska uruchomieniowego, nigdy nie zatrzymują programu.

Jeszcze nieobsługiwane: warunki, liczniki trafień i komunikaty dziennika w
punkcie przerwania (taki punkt przerwania jest wyświetlany jako pusty i to
sygnalizuje), obliczanie wyrażeń lub wywołań metod, podmiana kodu na gorąco
(hot code replace) oraz debugowanie na zdalnym hoście lub w kontenerze.
