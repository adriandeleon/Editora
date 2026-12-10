---
title: Kotlin
description: "Serwer języka Kotlin od JetBrains, uruchamianie plików i skryptów Kotlin, testy Kotlin i debugowanie Kotlina."
source: 7e017d9531c0
---

Kotlin dostaje analizę kodu od Kotlin LSP firmy JetBrains, uruchamia pliki `.kt` i skrypty `.kts` z marginesu i jest debugowany debugerem Javy.

![ShelfTest.kt w edytorze ze znacznikami uruchamiania na marginesie obok klasy testowej i każdej metody testowej oraz panel Struktura z listą testów według ich nazw w odwrotnych apostrofach](/screenshots/docs/lang-kotlin.png "Klasa testowa JUnit 5 w Kotlinie: każdy test ma własny znacznik uruchamiania.")

## Serwer języka

Serwerem Kotlina jest Kotlin LSP firmy JetBrains. Zainstaluj go z jego karty w
Ustawienia → LSP, z banera w pliku `.kt` lub poleceniem **Instalacja: Serwer
języka…**; Editora podaje rozmiar pobierania i czeka na twoją odpowiedź.
Instalator ustawia polecenie serwera na pobrany program uruchamiający. Gdy pole
jest puste, polecenie to `kotlin-lsp --stdio`, czyli nazwa, jaką nadaje mu
`kotlin-lsp` z Homebrew. Polecenie ustawione przez ciebie zostaje zachowane,
więc `kotlin-language-server` od fwcd nadal tam działa.

Serwer importuje build projektu w Gradle lub Maven, więc jego katalogiem głównym
jest folder z `settings.gradle.kts` (lub `settings.gradle`), a w przeciwnym
razie najbliższy `build.gradle.kts`, `build.gradle` lub `pom.xml`: wszystkie
moduły buildu wielomodułowego dzielą jeden serwer. W folderze, któremu nie
zaufałeś, serwer czeka, aż mu zaufasz, ponieważ import uruchamia build (zobacz
[Serwery, które wczytują build projektu](/docs/lsp#servers-that-load-a-projects-build)).
Gdy import się zakończy (kilka sekund przy małym projekcie, dłużej za
pierwszym razem, gdy Gradle pobiera swoje wtyczki), serwer zgłasza błędy i
ostrzeżenia kompilatora oraz oferuje uzupełnianie, podpowiedzi po najechaniu,
przejście do definicji, odwołania, zmianę nazwy, konspekt, formatowanie i akcje
kodu.

Serwer jest w wersji alfa. Sprawdza pliki `.kt` w folderach źródłowych buildu;
skrypt `.kts`, `build.gradle.kts` i plik `.kt` poza buildem nie dostają od niego
diagnostyki ani podpowiedzi. Folder bez pliku budowania w ogóle nie jest
importowany.

## Uruchamianie

<a id="running-kotlin-files"></a>Kotlin jest uruchamiany kompilatorem Kotlina, `kotlinc`, na JDK wybranym w Ustawieniach
do budowania i uruchamiania (tym samym, którego używają Maven, Gradle i Java).
Editora szuka `kotlinc` przez `KOTLIN_HOME`, potem w Twoim `PATH`, a potem w SDKMAN (`sdk install kotlin`). Gdy żadne z nich go nie ma, Uruchom informuje, że
Kotlin nie jest zainstalowany, zamiast cokolwiek uruchamiać. Używany jest
wyłącznie `kotlinc`: nowsze polecenie zestawu narzędzi Kotlin od JetBrains też
nazywa się `kotlin` i nie jest kompilatorem.

- **Skrypt** (`.kts`, `.main.kts`) jest uruchamiany przez `kotlinc -script`, od góry.
- **Program** (plik `.kt` z funkcją `fun main` na najwyższym poziomie) jest
  najpierw kompilowany razem z biblioteką standardową Kotlina do pliku jar,
  który Editora przechowuje w swoim folderze konfiguracji, a następnie
  uruchamiany przez `java -jar`. Kompilacja jest widoczna w oknie Uruchamianie,
  a Zatrzymaj ją kończy. Ponowne uruchomienie niezmienionego pliku pomija
  kompilację; po edycji plik jest kompilowany od nowa, a stary jar usuwany. Plik
  jest kompilowany samodzielnie, więc plik `.kt` korzystający z innych plików
  projektu Gradle uruchamiaj przez narzędzie budowania.

Skrypt budowania Gradle (`build.gradle.kts`, `settings.gradle.kts`) nie dostaje
▶. Program w Kotlinie w [zdalnym folderze](/docs/remote) nie jest stąd
kompilowany; skrypt Kotlin w takim folderze uruchamia się na swoim hoście.

## Testy

W projekcie Maven lub Gradle plik testów w Kotlinie dostaje ▶ na marginesie
przy każdym teście i przy swojej klasie, a **Uruchom test przy kursorze**
(`test.runAtCaret`) uruchamia test, w którym stoi kursor, lub całą klasę, gdy
kursor jest między testami:

- Testy **JUnit**: funkcja oznaczona `@Test` (lub `@ParameterizedTest`,
  `@RepeatedTest`, `@TestFactory`, `@TestTemplate`), także z nazwą w odwrotnych
  apostrofach, taką jak ``fun `adds a book`()``.
- Specyfikacje **Kotest**: klasa rozszerzająca `StringSpec`, `FunSpec`,
  `DescribeSpec`, `ShouldSpec`, `BehaviorSpec`, `WordSpec`, `FreeSpec`,
  `FeatureSpec`, `ExpectSpec` lub `AnnotationSpec`. Specyfikacja Kotest
  uruchamia się w całości: jej testy to ciągi znaków, a nie funkcje, więc
  pojedynczego testu nie da się uruchomić osobno (funkcje `@Test` klasy
  `AnnotationSpec` się da).

Uruchom test przy kursorze i Debuguj test przy kursorze wymagają projektu Maven
lub Gradle, tak jak ikony ▶ na marginesie. Test uruchamia się przez zadanie
testowe buildu (w Maven `-Dtest=`, w Gradle `--tests`), a jego wyniki trafiają
do [Wyników testów](/docs/test-runner). **Debuguj test przy kursorze**
(`test.debugAtCaret`) uruchamia wstrzymaną maszynę JVM testu i dołącza do niej
debuger, tak jak w przypadku [testu Java](/docs/test-runner).

## Debugowanie

Kotlin jest debugowany debugerem wbudowanym w Editorę, więc poza kompilatorem
Kotlina nie trzeba niczego instalować. Debugowanie pliku Kotlin uruchamia go tak
jak [Uruchom](#running), najpierw kompilując program, a debugowanie konfiguracji
uruchomienia Kotlin używa pliku, argumentów, folderu, środowiska, JDK i
argumentów VM tej konfiguracji.

- **Punkty przerwania** działają w programach, skryptach i lambdach, niezależnie
  od tego, czy plik leży w folderze nazwanym tak jak jego pakiet.
- **Ramki** mają nazwy takie, jakie nadaje im Kotlin: `Hello.main` dla funkcji
  najwyższego poziomu w `Hello.kt` i `Hello.main { lambda }` dla lambdy wewnątrz niej.
- **Praca krokowa** przechodzi od wiersza do wiersza twojego kodu i przeskakuje
  bibliotekę standardową Kotlina oraz mechanizmy korutyn.
- **Zmienne** pokazują zmienne lokalne ramki, `this` oraz pola dowolnego
  obiektu lub elementy tablicy. **Podpowiedź po najechaniu i Obserwowane**
  odczytują zmienną lub ścieżkę pól; nigdy nie wywołują metody.
- **Wyjątki**: wyjątek, który opuszcza twój kod nieprzechwycony, zatrzymuje
  program tam, gdzie został zgłoszony (domyślnie włączone); **Przerwij na
  przechwyconych wyjątkach** zatrzymuje też na wyjątkach, które twój kod
  przechwytuje.

W projekcie Gradle otwórz plik Kotlin i użyj
[Debuguj przez narzędzie budowania](/docs/java#debug-via-the-build-tool): Gradle uruchamia aplikację
we wstrzymanej maszynie JVM, a debuger Kotlina w Editorze dołącza do niej, więc
punkty przerwania w plikach `.kt` zostają powiązane. **Debugowanie: Dołącz do uruchomionego programu…** (`debug.attach`) z pliku Kotlin dołącza
w ten sam sposób do dowolnej maszyny JVM nasłuchującej debugera.

Jeszcze nieobsługiwane: warunki, liczniki trafień i komunikaty dziennika w
punkcie przerwania (taki punkt przerwania jest wyświetlany jako pusty i to
sygnalizuje), obliczanie wyrażeń lub wywołań metod, podmiana kodu na gorąco
(hot code replace) oraz debugowanie na zdalnym hoście lub w kontenerze.
