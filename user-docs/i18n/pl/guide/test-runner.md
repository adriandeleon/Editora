---
title: Uruchamianie testów
description: "Uruchamianie i debugowanie testów z marginesu lub okna Wyniki testów, z wynikami na żywo, ponownym uruchamianiem nieudanych oraz frameworkami Javy, Pythona, JavaScriptu, Go, Rusta i innych."
source: 4c66ff6da0f9
---

Część strony [Narzędzia budowania](/docs/build-tools).

Uruchomienie zadania **test** narzędzia budowania, z drzewa zadań, z palety
(`test.run`) lub z ikony na marginesie, jest przechwytywane i pokazywane w osobnym oknie narzędzi **Wyniki
testów** (`M-g e` w mapie klawiszy Emacs), a nie tylko jako surowy tekst w konsoli. Działa ten sam
pojedynczy proces, a jego surowe wyjście nadal płynie do konsoli Wyjście.

Okno pokazuje nagłówek stanu z liczbą testów zaliczonych / niezaliczonych / pominiętych, pasek postępu
i czas trwania nad drzewem zestawów i testów. Zaznaczenie testu pokazuje w panelu szczegółów
komunikat błędu, ślad stosu i przechwycone wyjście, z
**klikalnymi ramkami stosu**. Dwuklik lub `Enter` na teście przenosi do jego
źródła. Kliknięcie prawym przyciskiem wiersza testu oferuje **Przejdź do testu**, **Uruchom ten test ponownie**
i **Debuguj ten test**; na wierszu klasy **Przejdź do klasy testowej**, **Uruchom tę klasę
ponownie** i **Debuguj tę klasę**. Pozycja Debuguj pojawia się tam, gdzie
debuger Javy jest dostępny. Te same akcje działają z klawiatury na zaznaczonym teście:
`test.goToSelected`, `test.rerunSelected` i `test.debugSelected`. Przyciski
filtrów to `test.togglePassed`, `test.toggleFailed` i
`test.toggleSkipped`, `test.toggleFollow` utrzymuje najnowszy wynik w widoku, a
`test.findInOutput` przeszukuje wyjście zaznaczonego testu. Wyjście testu, komunikat błędu i ślad stosu są
przechowywane do 200 000 znaków; powyżej tego pokazywany jest początek i koniec, z
wierszem między nimi, który mówi, ile pominięto.

Wyniki są parsowane osobno dla każdego narzędzia: Maven i Gradle czytają raporty JUnit XML w miarę ich
zapisywania (czytany jest też własny `<reportsDirectory>` Surefire lub Failsafe z pom albo
z jego rodzica), Go używa `go test -json`, npm czyta TAP, gdy
reporter go emituje, a Cargo parsuje wyjście libtest. Dla `node --test` Wyniki testów czytają też
domyślne wyjście samego node:test, więc `"test": "node --test"` wypełnia drzewo bez
flagi reportera. W wyjściu TAP blok `describe` jest grupą, a nie nieudanym testem,
a błąd pokazuje swój komunikat i stos.

Plik testowy, który *Uruchom plik* lub *Uruchom test przy kursorze* uruchamia jego własnym narzędziem,
też wypełnia Wyniki testów, a konsola Uruchamianie pokazuje zwykły raport narzędzia:

| Narzędzie | Jak czytają je Wyniki testów |
| --- | --- |
| Jest | `--json --outputFile`, po zakończeniu uruchomienia |
| Vitest | jego reporter `json` obok domyślnego, po zakończeniu uruchomienia |
| Deno | `deno test --junit-path`, po zakończeniu uruchomienia |
| RSpec | `--format json --out` obok formatu konsoli, który podaje Twój `.rspec` (w przeciwnym razie `progress`), po zakończeniu uruchomienia |
| Minitest, `bin/rails test` | szczegółowa konsola (`-v`), test po teście |
| PHPUnit | `--log-junit`, po zakończeniu uruchomienia |
| ExUnit | `mix test --trace`, test po teście |
| `dart test`, `flutter test` | `--file-reporter json:`, po zakończeniu uruchomienia |
| GoogleTest | `--gtest_output=xml:`, po zakończeniu uruchomienia |
| Catch2 | jego reporter XML obok konsolowego (Catch2 2: tylko reporter XML), po zakończeniu uruchomienia |
| doctest | jego reporter XML, po zakończeniu uruchomienia (konsola mówi niewiele) |

Wiersz otwiera swój test w miejscu błędu, w przeciwnym razie tam, gdzie jest zadeklarowany. **Uruchom ponownie
nieudane testy** i **Uruchom ten test ponownie** zawężają uruchomienie pliku własnym
filtrem narzędzia: `-t` dla Jest i Vitest, `--filter` dla Deno i PHPUnit, `--example`
dla RSpec, `-n` dla Minitest, `--only test:` dla ExUnit, `--name` dla Dart,
`--gtest_filter` dla GoogleTest, specyfikacja testu dla Catch2 i `--test-case` dla
doctest. Program testowy C lub C++ jest przed nimi budowany od nowa
([C & C++](/docs/c-cpp#tests)).
*Uruchom plik* na pliku testowym Dart uruchamia `dart test` (`flutter test` w
pakiecie Flutter). Testy sbt, Mill i Scala CLI nie są
jeszcze czytane: ich wyjście zostaje w konsoli Wyjście. Gdzie format strukturalny nie jest dostępny,
okno o tym informuje i wskazuje konsolę Wyjście.

Dla niefiltrowanego uruchomienia JVM Editora z góry skanuje źródła testów projektu i
**wstępnie wypełnia całą oczekiwaną listę na szaro**, zmieniając każdy wpis na zielony lub
czerwony, gdy nadchodzą wyniki, więc długie uruchomienie wygląda jak pasek postępu, a nie jak klasy
pojawiające się już ukończone. Testy sparametryzowane i dynamiczne są pomijane we
wstępnej liście, bo ich identyfikatory przypadków powstają w czasie działania.

![Okno narzędzi Wyniki testów po uruchomieniu Maven: zaliczono 9 z 9 testów, z pełnym zielonym paskiem i 2,0 s, pole filtra, drzewo metod ShelfTest, każda odhaczona ze swoim czasem, oraz podsumowanie uruchomienia po prawej: 9 zaliczonych, 0 niezaliczonych, 0 pominiętych](/screenshots/docs/test-results.png "Wyniki testów po uruchomieniu testów Maven: liczby w nagłówku, każdy test w drzewie.")

Test, który Surefire uruchomił ponownie (`rerunFailingTestsCount`), pokazuje swoje powtórzenia:
test, który przeszedł przy powtórzeniu, jest oznaczony **niestabilny ×n**, a ten, który nie przeszedł żadnej próby,
**ponowiono ×n**, a panel szczegółów zawiera ślad każdej próby. Filtr, który
nic nie dopasowuje, taki jak ręcznie wpisane `-Dtest=` w *Uruchom własne…*, pokazuje
*Żaden test nie pasuje do filtra — nic nie uruchomiono*, a nie nieudany build.

Klasy i metody testowe JUnit dostają też **ikonę uruchamiania na marginesie** (z
podpowiedzią, co uruchamia), a menu kontekstowe pliku testowego oferuje **Uruchom
testy** dla całej klasy. `test.runAtCaret` i `test.runClassAtCaret` robią to
samo z klawiatury (`test.debugClassAtCaret` debuguje klasę), a `test.rerun`, `test.rerunFailed` i `test.stop`
sterują uruchomieniem. Te ikony JUnit na marginesie wymagają wykrytego projektu Maven lub Gradle.
Pliki testowe Kotlin i Groovy też je dostają: test JUnit w Kotlinie może
mieć nazwę w odwrotnych apostrofach (``fun `adds a book`()``), metody funkcji specyfikacji Spock
(`def "adds a book"()`) są testami, a specyfikacja Kotest (`StringSpec`,
`FunSpec`, `DescribeSpec` i inne style specyfikacji) uruchamia się jako cała klasa (zobacz
[Testy Kotlin](/docs/kotlin#tests) i [Testy Groovy](/docs/groovy#tests)).
Pliki testowe Pythona dostają własne, po jednej na test (zobacz
[Testy Pythona](#python-tests)). Plik testowy JavaScript lub TypeScript ma jeden ▶ dla
całego pliku, który uruchamia go pod Jest, Vitest, Deno lub `node --test` (zobacz
[Testy JavaScript i TypeScript](/docs/javascript-typescript#tests)); jego
wyniki można uruchamiać ponownie pojedynczo lub tylko nieudane.

**Uruchom test przy kursorze** (`test.runAtCaret`) uruchamia też jeden test w innych plikach
testowych, które Editora debuguje przy kursorze, bez debugera: uruchamia plik tak jak
*Uruchom plik*, zawężony do testu, w którym jest kursor (cały plik, gdy
kursor nie jest w żadnym). Chodzi o test Go (`-test.run`), `#[test]` Rusta (dokładnie jego
ścieżka), `test` lub `group` Dart (`dart test --plain-name`), test `node:test`
(`--test-name-pattern`, do Wyników testów), test Deno, test Jest lub Vitest,
przykład RSpec (`rspec file:line`), test Minitest
(`bin/rails test file:line` w aplikacji Rails, w przeciwnym razie `-n`), test PHPUnit (`--filter`), test
ExUnit (`mix test file:line`) i test C# (`dotnet test --filter`). Jego wyjście
trafia tam, gdzie wyjście *Uruchom plik*: do konsoli Uruchamianie oraz do Wyników testów dla każdego
z tych narzędzi z wyjątkiem Go, Rust i C#.

Testy w **klasach zagnieżdżonych** mają własne ikony: metoda w klasie JUnit
`@Nested` lub w statycznej zagnieżdżonej klasie testowej dostaje ▶, podobnie jak
sama klasa zagnieżdżona. Uruchamianie i debugowanie adresują klasę zagnieżdżoną jako
`Outer$Inner`, więc uruchamiają się tylko testy tej klasy. Klasa, której wszystkie testy są w
klasach zagnieżdżonych, jest oznaczona tak samo.

**Debuguj test przy kursorze** (`test.debugAtCaret`) i menu kontekstowe wyników testów
uruchamiają zaznaczoną metodę lub klasę JUnit przez Maven lub Gradle z JVM
wstrzymaną, a potem automatycznie dołączają debuger Javy Editory. Wymaga to
tego samego adaptera debugowania Javy co zwykłe debugowanie Javy. W Maven Editora wybiera
wolny port pętli zwrotnej przed startem, przekazuje go w `-Dmaven.surefire.debug`
i dołącza się, gdy tylko rozwidlona JVM na nim nasłuchuje, bo Surefire 3 wypisuje
baner JDWP „Listening for transport” dopiero po wykonaniu testu. Podczas
oczekiwania nagłówek Wyników testów pokazuje *Debugowanie: oczekiwanie, aż JVM testu otworzy
port N…*, a **Debugowanie: Zatrzymaj** (`debug.stop`) kończy uruchomienie Maven, zanim powstanie sesja. Po
60 s bez nasłuchującego pasek stanu o tym informuje i wskazuje okno Wyjście.
Kolejny fork tego samego uruchomienia (kilka forków, ponowne uruchomienia) jest dołączany po
zakończeniu pierwszego; forki są debugowane po jednym. JVM testu wypisuje jeden
wiersz „Debugger failed to attach: handshake failed” w konsoli Wyjście: to
sprawdzenie portu przez Editorę, a nie błąd. Gradle zachowuje własny baner. W pliku testowym JavaScript lub TypeScript
Debuguj test przy kursorze debuguje test przy kursorze pod jego narzędziem (zobacz
[Debugowanie JavaScript i TypeScript](/docs/javascript-typescript#debugging)). W pliku testowym Go debuguje
funkcję testową przy kursorze pod Delve, a w funkcji `#[test]` Rusta sam ten
test pod CodeLLDB (zobacz [Debugowanie Go](/docs/go#debugging) i
[Debugowanie Rust](/docs/rust#debugging)).

## Testcontainers

Testy JUnit, które używają [Testcontainers](https://testcontainers.com), nie potrzebują od
Editory niczego ponad to, czego potrzebuje każdy test Maven lub Gradle: narzędzie budowania je
uruchamia, Testcontainers uruchamia ich kontenery, a Wyniki testów, ▶ na marginesie oraz
Uruchom i Debuguj test przy kursorze działają tak jak dla każdego innego testu. Potrzebują
silnika kontenerów, do którego Testcontainers może dotrzeć: Dockera albo Podmana z włączonym gniazdem
API (`systemctl --user enable --now podman.socket` w Linuksie).

JVM testu dostaje środowisko Editory z dodanym `PATH` Twojej powłoki logowania,
ale bez innych zmiennych ustawianych przez pliki startowe Twojej powłoki. Uruchomiona z
terminala, Editora przekazuje dalej `DOCKER_HOST` i inne zmienne `TESTCONTAINERS_`.
Uruchomiona z pulpitu, nie ma ich, więc gniazdo Podmana ustawione tylko
w `DOCKER_HOST` nie zostanie znalezione. Wpisz gniazdo do `~/.testcontainers.properties`,
które Testcontainers czyta niezależnie od tego, jak uruchomiono JVM:

```properties
docker.host=unix:///run/user/1000/podman/podman.sock
```

Zamiast `1000` użyj własnego identyfikatora użytkownika (`id -u`). Docker Desktop i własne
gniazdo Dockera w Linuksie nie wymagają żadnego ustawienia.

Pierwsze uruchomienie pobiera każdy obraz, co może chwilę potrwać. Testcontainers zapisuje w dzienniku
pobieranie i start kontenera przez SLF4J, więc `slf4j-simple` w zakresie testów
pokazuje je w konsoli Wyjście, podczas gdy Wyniki testów czekają na pierwszy
wynik. Oznacz klasę `@Testcontainers(disabledWithoutDocker = true)`, aby była
pomijana, a nie kończyła się błędem, na komputerze bez działającego silnika.

![Wyniki testów po uruchomieniu Maven klasy ShelfTest, której testy używają PostgreSQL w kontenerze: nie zaliczono 1 z 7 testów, 5 zaliczonych, 1 niezaliczony i 1 pominięty. Nieudany test jest zaznaczony, a panel szczegółów pokazuje jego asercję, oczekiwano 0.00, a było 0. Edytor powyżej zawiera klasę @Testcontainers i jej pole PostgreSQLContainer.](/screenshots/docs/test-results-testcontainers.png "Klasa testowa Testcontainers w Wynikach testów: kontener startuje raz, potem wypełnia się wynik każdego testu.")

`samples/tests/testcontainers/` w drzewie źródeł to projekt Maven, którego testy
działają w ten sposób na PostgreSQL.

## Testy Pythona

Testy Pythona nie potrzebują narzędzia budowania. Plik testowy (`test_*.py` lub `*_test.py`) dostaje
▶ na każdym teście, który zebrałby pytest: każdej funkcji `test`, każdej klasie nazwanej
`Test…` lub dziedziczącej z `unittest.TestCase` i każdej z jej metod `test`.
Pierwszy wiersz dostaje jeszcze jeden ▶, **Uruchom testy w tym pliku**. Uruchom plik
(`file.run`) na pliku testowym uruchamia jego testy zamiast pliku. Menu
kontekstowe oferuje **Uruchom ten test** lub **Uruchom testy**, a **Uruchom test przy kursorze**
(`test.runAtCaret`) i **Uruchom klasę testową przy kursorze** (`test.runClassAtCaret`)
działają z klawiatury. **Uruchom testy** (`test.run`) uruchamia wszystkie testy
projektu, gdy z przodu jest plik Pythona albo gdy nie znaleziono narzędzia budowania, a
katalog główny projektu ma `pyproject.toml`, `setup.py`, `setup.cfg`, `pytest.ini`,
`tox.ini` lub `conftest.py`.

Testy działają na tym samym Pythonie co Uruchamianie (zobacz
[Skrypty Pythona](/docs/python#running)), z katalogiem głównym projektu i jego
folderem `src/` w `PYTHONPATH`:

- **Z pytest** zainstalowanym dla tego Pythona Editora uruchamia `python -m pytest`
  z katalogu głównego projektu (z folderu pliku, gdy nie ma projektu) i wczytuje
  jego raport JUnit XML do Wyników testów. Lokalizacje błędów takie jak
  `tests/test_cart.py:14` są klikalne.
- **Bez pytest** testy napisane z `unittest.TestCase` uruchamiają się własnym
  `python -m unittest` Pythona z folderu pliku testowego (uruchomienie całego projektu
  z folderu `tests` projektu, w przeciwnym razie z jego katalogu głównego), a wiersz stanu
  o tym informuje. Ich wyniki wypełniają Wyniki testów w miarę wypisywania.
- **W przeciwnym razie** wiersz stanu podaje Pythona i sposób instalacji pytest
  w nim, na przykład `.venv/bin/python -m pip install pytest`.

Wyjście polecenia płynie do konsoli **Uruchamianie**, która zaczyna się od
wiersza polecenia; Zatrzymaj tam lub w Wynikach testów zatrzymuje testy. **Uruchom ponownie nieudane
testy** (`test.rerunFailed`) uruchamia tylko testy, które się nie powiodły, a
**Uruchom ten test ponownie**, **Przejdź do testu** i **Uruchom testy ponownie** (`test.rerun`) działają jak
dla JUnit; **Uruchom ponownie ostatnie** w oknie Uruchamianie też powtarza uruchomienie testów.
**Debuguj ten test** i Debuguj test przy kursorze są opisane na stronie
[Debugowanie](/docs/debugging). Przy wyłączonym uruchamianiu testów testy Pythona
nadal działają, tylko w konsoli Uruchamianie.

Całą funkcję przełączysz w **Ustawienia → Narzędzia budowania**
(`view.toggleTestRunner`). Jest wyłączona w [trybie uproszczonego interfejsu](/docs/workspace).

## Pokrycie kodu

Editora pokazuje pokrycie mierzone przez Twoje własne narzędzia: czyta raporty, które
one zapisują, a **Uruchom testy z pokryciem** może sprawić, że jakiś zapiszą. Każdy plik objęty raportem
dostaje cienki pasek na marginesie, przed paskami zmian Git:

- **zielony**: testy wykonały wiersz;
- **bursztynowy**: wiersz został wykonany, ale niektóre jego gałęzie nigdy;
- **czerwony**: testy nigdy nie wykonały wiersza.

Najedź na pasek, aby zobaczyć, co oznacza. Pasek stanu pokazuje odsetek
pokrytych wierszy pliku, na przykład **Pokrycie 82%**. Jego podpowiedź podaje liczby, a
kliknięcie przenosi do następnego czerwonego lub bursztynowego wiersza
(**Pokrycie: Przejdź do następnego niepokrytego wiersza**, `coverage.nextUncoveredLine`,
z zawinięciem na początek).

Editora szuka raportów w folderze projektu i w każdym folderze tuż
pod nim (moduł Maven, podprojekt Gradle, pakiet monorepo), gdzie
typowe narzędzia domyślnie je zapisują:

| Format | Zapisywany przez | Szukany w |
|---|---|---|
| LCOV | Jest, Vitest, c8, nyc, Karma, Dart i Flutter, `cargo llvm-cov --lcov` | `coverage/lcov.info`, `lcov.info`, `coverage/lcov/lcov.info` |
| Cobertura XML | coverage.py (`coverage xml`, `pytest --cov-report=xml`), reporter cobertura Jest | `coverage.xml`, `coverage/cobertura-coverage.xml`, `cobertura.xml`, `target/site/cobertura/coverage.xml` |
| JaCoCo XML | Maven i Gradle z JaCoCo, Kover | `target/site/jacoco/jacoco.xml`, `target/site/jacoco-aggregate/jacoco.xml`, `build/reports/jacoco/test/jacocoTestReport.xml`, `build/reports/kover/report.xml` |
| Profil pokrycia Go | `go test -coverprofile=…` | `coverage.out`, `cover.out`, `coverage.txt`, `c.out` |

Kilka raportów jest łączonych: wiersz liczy się jako wykonany, jeśli którykolwiek raport mówi, że
został wykonany. Ścieżki względne raportu należą do folderu, dla którego go zapisano (modułu
lub pakietu, którego `coverage/` lub `target/` go zawiera): ścieżka LCOV to plik tego
folderu, a ścieżka JaCoCo, Cobertura lub Go pasuje tylko do plików w tym
folderze. Dzięki temu `src/index.ts` dwóch pakietów zachowują własne pokrycie. Profil Go
nazywa pliki ścieżką importu, a Editora mapuje te ścieżki na pliki na podstawie
modułu w `go.mod`.

Raportów szuka się ponownie, gdy kończy się uruchomienie testów, gdy okno wraca
na pierwszy plan, gdy przełączasz karty (najwyżej co kilka sekund) oraz po
**Pokrycie: Wczytaj ponownie** (`coverage.reload`), które też podaje, co znalazło.
Raport, który się nie zmienił, nie jest czytany ponownie. W projekcie na innym komputerze (przez
SSH) szuka się raz, gdy go otworzysz; potem tylko gdy kończy się uruchomienie testów i
po **Pokrycie: Wczytaj ponownie**, bo każde szukanie tam to jedna podróż w obie strony na miejsce. Jedno szukanie
czyta najwyżej 256 MB raportów, każdy do 128 MB. Paski przesuwają się z wierszami, które
wstawiasz lub usuwasz, i zostają na tych wierszach po zapisie. Wiersz wpisany
po raporcie nie ma paska. Gdy zapiszesz plik nowszy niż raport, jego
paski blakną, dopóki testy nie uruchomią się ponownie.

### Uruchom testy z pokryciem

**Uruchom testy z pokryciem** (`test.runWithCoverage`, w **Uruchom → Budowanie**) uruchamia
testy projektu przez jego narzędzie budowania z pomiarem pokrycia, bez
żadnych zmian w projekcie. Ich wyniki wypełniają Wyniki testów jak zwykle, a margines
pokazuje pokrycie po zakończeniu uruchomienia, także gdy Wyniki testów są wyłączone lub zajęte
innym uruchomieniem.

| Narzędzie budowania | Jak | Raport |
|---|---|---|
| Maven | JaCoCo podany w pełni wokół `test` (`-Dmaven.test.failure.ignore=true org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent test …:report`) | `target/site/jacoco/jacoco.xml` |
| Gradle (7 lub nowszy) | JaCoCo stosowany przez skrypt init, który Editora zapisuje w swoim folderze konfiguracji, dla każdego projektu z wtyczką Java | `build/reports/jacoco/test/jacocoTestReport.xml` |
| Go | `go test ./... -coverprofile=coverage.out` | `coverage.out` |
| npm | `npm run test -- --coverage`, co przyjmuje Jest | `coverage/lcov.info` |

- **Maven z nieudanymi testami** i tak zapisuje raport: uruchomienie przechodzi do
  `jacoco:report` po nieudanym teście. Wyniki testów pokazują błędy odczytane
  z raportów Surefire, choć sam Maven kończy się BUILD SUCCESS.
- **Vitest** zapisuje LCOV tylko wtedy, gdy prosi o to jego konfiguracja:
  `coverage: { reporter: ['text', 'lcov'] }`.
- **Inne narzędzia** nie potrafią tego bez zmian w projekcie, a polecenie o tym informuje.
  Dla Cargo `cargo llvm-cov --lcov --output-path lcov.info` zapisuje raport,
  który Editora czyta.
- **Python:** uruchom pytest z pytest-cov (`pytest --cov --cov-report=xml`).
- **Gradle na zdalnym hoście** nie jest oferowany, bo skrypt init jest na tym
  komputerze.
- **Pokrycie wyłączone:** polecenie prosi, by najpierw je włączyć.

Wyłącz pokrycie w **Ustawienia → Narzędzia budowania → Pokazuj pokrycie kodu** albo
poleceniem **Pokrycie: Włącz/wyłącz pokrycie** (`coverage.toggle`). Pokrycie wymaga otwartego
projektu, a raport zapisany gdzie indziej nie zostanie znaleziony.
