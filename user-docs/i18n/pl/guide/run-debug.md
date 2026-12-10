---
title: Uruchamianie programów
description: "Uruchamianie plików z marginesu, uruchamianie klasy głównej projektu i zapisywanie konfiguracji uruchomienia, lokalnie, na zdalnym hoście lub w kontenerze."
source: 831d3358d5ac
---

Ta strona opisuje uruchamianie programów i zapisywanie konfiguracji uruchomienia. Punkty przerwania,
praca krokowa i okno Debugowanie są na stronie [Debugowanie](/docs/debugging), a to, co
swoiste dla jednego języka, jest na jego stronie w grupie **Języki** na pasku bocznym.

## Uruchamianie plików

Możesz uruchamiać jednoplikowe programy Java, skrypty Python, Node.js, Deno i
powłoki, pliki Groovy, Kotlin, Clojure, Scala, PHP, Ruby, Elixir, PowerShell i Dart
oraz programy C, C++, Go i Rust, nawet przy wyłączonych
[usługach języka](/docs/lsp). Zielony ▶ pojawia się na marginesie
pliku, który da się uruchomić:

- **kompaktowy plik źródłowy Java** (JEP 512, `.java` z `void main`
  najwyższego poziomu) lub plik Java bez rozszerzenia z shebangiem `java --source 25+`,
- **jednoplikowy program Java**: `.java` poza projektem Maven lub Gradle,
  którego pierwsza klasa ma `static void main(String[] args)`. ▶ stoi przy tym
  `main`, a Uruchom plik uruchamia plik launcherem źródeł
  (`java Hello.java`), który najpierw kompiluje go w pamięci. Publiczny (`public`) main działa
  na JDK 11 lub nowszym; taki, który nie jest `public`, wymaga JDK 25. Launcher uruchamia
  pierwszą klasę w pliku, więc `main` w późniejszej klasie nie dostaje ▶. W
  projekcie Maven lub Gradle `main` klasy działa zamiast tego przez build, z
  własnego ▶ (zobacz [Uruchamianie klasy głównej projektu](#running-a-projects-main-class)),
- skrypt **Python** (▶ stoi przy warunku `if __name__ == "__main__"`,
  zapisanym w dowolnej kolejności, z dowolnym cudzysłowem lub w nawiasach; zobacz
  [Skrypty Pythona](/docs/python#running)),
- plik **JavaScript lub TypeScript** (`.js`, `.mjs`, `.cjs`, `.ts`, `.mts`,
  `.cts`) lub skrypt, którego shebang wskazuje `node` (zobacz
  [Skrypty Node.js](/docs/javascript-typescript#running)). W
  projekcie **Deno** (najbliższy folder nad plikiem z `deno.json` lub
  `deno.jsonc`) plik uruchamia się przez `deno run --allow-all` z tego folderu,
  a plik testowy przez `deno test`,
- skrypt **powłoki**: `.sh`, `.bash`, `.zsh`, `.ksh` i inne typy
  powłok lub plik, którego shebang wskazuje powłokę (zobacz
  [Skrypty powłoki](/docs/shell#running)). Pliki startowe, które powłoka czyta, a nie
  uruchamia, takie jak `.bashrc`, `.profile`, `.zshrc`, `.bash_logout`,
  `.xinitrc` i `.envrc`, nie dostają ▶.
- skrypt lub klasa **Groovy** (`.groovy`): ▶ stoi przy jej
  `static void main`, gdy go ma, w przeciwnym razie w pierwszym wierszu. Zobacz
  [Skrypty Groovy](/docs/groovy#running).
- skrypt **Kotlin** (`.kts`, `.main.kts`) z ▶ w pierwszym wierszu lub
  plik `.kt` z `fun main` najwyższego poziomu, z ▶ w tym wierszu. Zobacz
  [Pliki Kotlin](/docs/kotlin#running).
- plik **Clojure** (`.clj`, `.cljc`, `.bb` lub skrypt z shebangiem `clojure` lub
  `bb`): ▶ stoi przy jego `(defn -main`, gdy go ma, w przeciwnym razie w
  pierwszym wierszu. Pliki EDN (`deps.edn` i podobne), `project.clj` i
  ClojureScript (`.cljs`) nie dostają ▶. Zobacz [Pliki Clojure](/docs/clojure#running).
- program **Scala**: ▶ stoi przy `@main def`, `object … extends App`
  lub `def main(args: Array[String])` obiektu oraz w pierwszym wierszu skryptu
  `.sc`. Definicja buildu (`build.sbt`, `build.mill`, `build.sc`) nie dostaje
  żadnego. Zobacz [Pliki Scala](/docs/scala#running).
- skrypt **PHP** z własnym kodem, `index.php` aplikacji webowej, `artisan`
  Laravela (▶ w pierwszym wierszu) lub plik testowy PHPUnit (▶ przy jego
  klasie). Plik zawierający same klasy nie dostaje żadnego. Zobacz [Pliki PHP](/docs/php#running).
- skrypt **Ruby**, plik RSpec lub Minitest albo punkt wejścia aplikacji Rails lub Rack,
  taki jak `config.ru`. Plik zawierający same klasy, moduły i metody nie dostaje żadnego.
  Zobacz [Pliki Ruby](/docs/ruby#running).
- plik testowy **Elixir** (`…_test.exs`, ▶ przy jego `defmodule`) lub skrypt
  (`.exs`, ▶ w pierwszym wierszu): `mix test` lub `mix run` w projekcie Mix,
  `elixir file` poza nim. Moduł (`.ex`) nie dostaje ▶. Zobacz
  [Elixir](/docs/elixir#running).
- skrypt **PowerShell** (`.ps1`), ▶ w pierwszym wierszu, uruchamiany przez `pwsh`.
  Moduł (`.psm1`) ani plik danych (`.psd1`) nie dostaje żadnego. Zobacz
  [PowerShell](/docs/powershell#running).
- program **C, C++, Go lub Rust**: samodzielny plik C lub C++ albo plik projektu CMake lub
  Make, z `main`; plik Go z `package main` (lub plik testowy Go);
  plik Rust pakietu Cargo z `main`. Uruchom plik buduje go tak jak
  [Debuguj plik](/docs/debugging#start-debugging) (`cc -g -O0` dla samodzielnego pliku C,
  w przeciwnym razie własny build projektu) i uruchamia program w konsoli Uruchamianie, z
  jego wyjściem i kodem wyjścia.
- plik **Dart** z `main` najwyższego poziomu, uruchamiany przez `dart run` lub
  przez `flutter run` w aplikacji Flutter. Zobacz [Dart](/docs/dart#running).

Kliknij ▶, użyj *Uruchom plik* z menu kontekstowego lub naciśnij klawisz **Uruchom plik**
(`file.run`: `C-c r` w Emacs, Ctrl+Shift+B w VS Code). Wyjście
płynie do okna narzędzi **Uruchamianie** (`M-9`), które przyjmuje **stdin**, więc
programy konsolowe działają. Dwuklik na **wierszu śladu stosu** przenosi do
pliku i wiersza: ramek JVM z kodu Java, Kotlin, Groovy, Scala i Clojure
(oraz własnego `at my-app.core/f (core.clj:4)` Clojure), ramek Python i Node oraz
błędów powłoki takich jak `deploy.sh: line 12: …`. Ramka Node lub błąd `tsc` otwiera się
też w swojej kolumnie, także dla ścieżki `file://` modułu ES i ścieżki ze spacjami.
Dla Pythona obejmuje to ramki tracebacku z dowolnego pliku (także skryptu bez rozszerzenia
`.py`), lokalizacje `app.py:12:` w ostrzeżeniach oraz w wyjściu pytest, mypy lub Ruff
i wiersze `> app.py(12)` pdb; ramki `<stdin>` i `<frozen …>` nie mają
pliku do otwarcia.

Pierwszy wiersz konsoli, wyszarzony, to polecenie, które uruchomiło skrypt lub
testy: jaki interpreter działał, z jakimi opcjami, na jakim pliku.

![hello.py z zieloną strzałką uruchamiania na marginesie przy warunku __main__, a poniżej okno narzędzi Uruchamianie z plakietką środowiska Python 3.13, komunikatem o zakończeniu procesu z kodem wyjścia 0, wyszarzonym wierszem polecenia i wyjściem skryptu](/screenshots/docs/run-file.png "Skrypt Python po uruchomieniu: ▶ na marginesie, plakietka środowiska i wiersz polecenia nad wyjściem.")

Konsola rozumie kody terminala, które wypisują programy: kolory są rysowane w
kolorach motywu, powrót karetki (`\r`) przepisuje bieżący wiersz, więc
pasek postępu zostaje w jednym wierszu, a `clear` czyści konsolę. Inne kody
kursora są pomijane. Zatrzymaj kończy program i wszystko, co uruchomił, a
konsola pokazuje wtedy **Zatrzymano**. W macOS i Linuksie program Python lub Node.js
(oraz npm, pnpm, yarn lub bun) uruchomiony na tym komputerze najpierw dostaje Ctrl-C
(SIGINT), aby mógł po sobie posprzątać (bloki `finally` i procedury `atexit`
programu Python się wykonują), i jest kończony dopiero, jeśli chwilę później nadal działa.

Konsola zachowuje najnowsze wyjście. Gdy program wypisuje szybciej, niż
konsola może pokazać, niektóre wiersze są pomijane (program nigdy nie jest spowalniany),
ale ostatni ekran jest zawsze kompletny, a konsola informuje, że wyjście
pominięto. Gdy konsola osiąga limit rozmiaru, usuwa najstarsze
wyjście i informuje o tym na górze. **Zakończ wejście** w nagłówku konsoli lub
`Ctrl+D` w pustym polu wejścia zamyka wejście programu, więc pętla, która
czyta wiersze do końca wejścia, może się zakończyć (*Uruchamianie: Zakończ wejście programu*,
`run.endInput`).

Gdy program działa, obok stanu okna Uruchamianie obraca się mały **wskaźnik postępu**,
od uruchomienia (wraz z poleceniem przed startem konfiguracji) aż do
zakończenia programu, jego zatrzymania lub nieudanego startu, więc skrypt, który mało wypisuje,
nie wygląda na zawieszony. Przycisk Uruchamianie na pasku okien narzędzi pokazuje ten sam
wskaźnik na swojej ikonie, co widać, że uruchomienie trwa, gdy okno Uruchamianie jest zamknięte lub
na jego miejscu otwarte jest inne okno.

### Na jakim środowisku działa program

Obok stanu okno Uruchamianie podaje środowisko uruchomieniowe, na którym działa program:
**Java 25.0.4 (Temurin)**, **Python 3.13.5**, **Node.js 24.18.1**,
**Groovy 5.1.3 (Java 25.0.4)**, **Kotlin 2.4.21 (Java 25.0.4)**, **Clojure CLI 1.12.6.1673**,
**Leiningen 2.13.0**, **Babashka 1.13.226**, **Scala CLI 1.18.0 (Scala 3.9.0)**, **Bash 5.2.37** lub **GNU Make 4.4.1**. Środowisko Java pokazuje też swoją
dystrybucję (Temurin, Corretto, Zulu, GraalVM CE i inne), gdy JDK
ją podaje. Najedź na nazwę, aby zobaczyć własny tekst wersji środowiska, a dla Javy
folder JDK.

Nazwa pochodzi od tego samego programu, który uruchamia uruchomienie, zapytanego w folderze
uruchomienia i z jego środowiskiem. Dlatego pokazuje JDK konfiguracji uruchomienia, `python`
środowiska wirtualnego, wersję wybraną przez pyenv i własne środowisko zdalnego hosta lub kontenera,
a nie to, co jest pierwsze w twoim
PATH. Pojawia się chwilę po uruchomieniu (program na nią nie
czeka), zostaje po zakończeniu programu i jest zastępowana przy następnym uruchomieniu. Zwykły
skrypt `sh` i skompilowany program nie pokazują środowiska, podobnie jak
polecenie przed startem konfiguracji.

Kliknięta ramka **Java** w konsoli Uruchamianie, testów lub budowania jest rozwiązywana przez
serwer języka, więc ramka wewnątrz zależności lub JDK otwiera swoje źródło,
zamiast zgłaszać „nie znaleziono”. Ramki z twojego własnego kodu otwierają się jak zwykle, a
dopasowanie po nazwie pliku obsługuje wszystko, czego serwer nie umie umiejscowić, oraz każdy
ślad spoza Javy.

**Argumenty programu** dla pliku przekaż przez `file.runWithArgs` (zapamiętywane między
uruchomieniami i używane też przez debuger), a ostatnie uruchomienie powtórz przez `run.rerun`.
Ponowne uruchomienie najpierw zapisuje plik, który uruchamia, nawet gdy z przodu jest inna karta. *Uruchamianie: Znajdź w
wyjściu* (`run.findInOutput`) otwiera pasek wyszukiwania nad konsolą Uruchamianie, z każdym
dopasowaniem wyróżnionym.

Wyjście dziennika jest kolorowane częściami, tak jak pokazałby je terminal:
znacznik czasu, poziom, identyfikator procesu, wątek, logger, wyjątki wymienione w
komunikacie oraz ramki śladu stosu z ich lokalizacjami `File.java:12`.
Układy Spring Boot, Logback, Log4j, java.util.logging i `logging` Pythona
są czytane bez zmian; wiersz, który program sam pokolorował, zachowuje własne kolory.
Przycisk **Filtruj** (lejek) lub *Uruchamianie: Filtruj wyjście*
(`run.filterOutput`) otwiera nad konsolą pasek filtra [przeglądarki dzienników](/docs/log-viewer):
minimalny poziom, wzorzec wierszy do pokazania i wzorzec wierszy do ukrycia. Wiersz
ERROR zachowuje swój ślad stosu, a wyjście, które nadchodzi przy ustawionym filtrze,
jest filtrowane na bieżąco. Zamknij pasek, aby znowu widzieć wszystko.
Argumenty są dzielone tak, jak dzieli je powłoka: argument zawierający spacje
ujmij w cudzysłów (`"two words"` lub `'two words'`), a przed
spacją, cudzysłowem lub ukośnikiem wstecznym, który ma zostać, postaw ukośnik wsteczny (`O\'Brien`). Wewnątrz podwójnych cudzysłowów `\"`
i `\\` to sekwencje ucieczki; ukośnik wsteczny przed każdym innym znakiem zostaje, więc
ścieżka Windows taka jak `C:\tools\x.exe` zostaje tak, jak ją wpisano. Niezamknięty cudzysłów
zatrzymuje uruchomienie z komunikatem, zamiast łączyć resztę wiersza w jeden
argument. `$NAME` w argumencie jest przekazywane tak, jak je zapisano.
Kompaktowy plik źródłowy Java wymaga JDK 25 lub nowszego; program jednoplikowy wymaga
JDK wymienionego wyżej. Editora sprawdza przed uruchomieniem dokładnie ten launcher,
który wybrała, a shebang w pliku bez rozszerzenia może zażądać nowszego wydania źródeł.

JDK, który uruchamia Javę, to własny JDK projektu, gdy go wskazuje, w przeciwnym razie
**Ustawienia → Narzędzia budowania → Domyślny JDK**, a w przeciwnym razie `java` z twojego `PATH`.
Projekt wskazuje go w `.sdkmanrc`; w `jkit.toml`, `.tool-versions` lub
`.java-version`, gdy zainstalowany jest [jkit](/docs/build-tools#jkit); albo w
`.editora/settings.json` w zaufanym folderze (zobacz
[JDK projektu](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm)).
Tego JDK używają uruchamianie, debugowanie, ustalanie classpath przez Maven, zadania Maven i
kroki przed startem, zarówno w projekcie Maven, jak i dla pliku lub folderu Java bez
Maven ani Gradle, a serwer języka Java buduje dla niego. Zainstalowane
JDK są wykrywane w typowych lokalizacjach platformy i we wspólnych menedżerach
wersji. Pole **JDK** konfiguracji uruchomienia może dziedziczyć ten wybór lub
nadpisać go dla jednej konfiguracji. Zmieniony
Domyślny JDK od razu dociera do działającego serwera języka, bez ponownego uruchamiania.

### Uruchom ze śledzeniem

**Uruchamianie: Uruchom ze śledzeniem** (`run.trace`, także w menu Uruchom i w
menu kontekstowym edytora na skrypcie powłoki) uruchamia aktywny skrypt powłoki z `-x`,
zachowując interpreter z shebanga. W bash każde polecenie jest wypisywane przed
wykonaniem, z plikiem i wierszem:

```
+/home/me/deploy.sh:12: tar czf site.tgz public
```

Dwuklik na wierszu śladu otwiera ten wiersz. Wiersze śladu są wyszarzone, a nie
pokazywane jako błędy. Skrypt uruchamiany przez `sh` lub `dash` też jest śledzony, ale jego wiersze śladu
nie mają pliku i wiersza, bo te powłoki nie potrafią ich wypisać. Skryptów zsh i
skryptów w innych językach nie da się śledzić.

Aby śledzić [konfigurację uruchomienia](#run-configurations), wpisz `-x` w jej
**Opcjach interpretera**; wiersze śladu prowadzą do źródła w ten sam sposób.

### Uruchamianie na zdalnym hoście

Plik w [folderze zdalnym](/docs/remote) uruchamia się na swoim hoście, gdy ten host
[może uruchamiać polecenia](/docs/remote#allowing-a-host-to-run-commands); w przeciwnym razie
uruchomienie informuje o tym przy starcie. Zdalne są w wersji beta. Dotyczy to Uruchom plik, klasy głównej
projektu Java (▶ na marginesie, *Uruchom klasę główną* lub zapisana konfiguracja, ze ścieżką
klas, którą podaje `jdtls` lub Maven hosta) oraz konfiguracji skryptów, make i npm
projektu zdalnego. Skrypt powłoki działa pod interpreterem, który
wskazuje jego shebang, znalezionym na hoście, i Uruchom ze śledzeniem też tam działa;
opisane wyżej pytania `read -p` pokazują się tylko przy uruchomieniu lokalnym. Wyjście, wejście i
Zatrzymaj działają jak przy uruchomieniu lokalnym, przez to samo połączenie SSH, a makefile w katalogu głównym projektu zdalnego
pokazuje pasek narzędzi konfiguracji uruchomienia tak jak lokalnie. Katalog
roboczy konfiguracji to folder na hoście.

Używana jest własna `java` hosta lub **Katalog główny JDK** ustawiony dla tego hosta w
Ustawienia → Zdalne. Twój lokalny Domyślny JDK i nadpisanie JDK w konfiguracji
to ścieżki na tym komputerze, więc nie są wysyłane do hosta.

Skrypt lub konfiguracja Python działa pod **Interpreterem** konfiguracji,
interpreterem wybranym dla projektu lub venv projektu
na hoście (folder `.venv`, `venv`, `env` lub `.env` tam). Bez nich
używa **Python do uruchamiania i testów** hosta z Ustawienia → Zdalne → Ten host
(zobacz [Zdalne](/docs/remote#what-runs-on-the-host)), potem **Interpretera
Pythona** z **Ustawienia → LSP → Python**, gdy jest to zwykła nazwa polecenia,
a nie ścieżka na tym komputerze, a potem `python3` hosta. `PYTHONPATH` dostaje
katalog główny projektu i jego folder `src/`; własny `PYTHONPATH` hosta nie jest
zachowywany, bo Editora go nie zna. Zatrzymaj kończy zdalny program od razu,
bez Ctrl-C, które najpierw dostaje lokalny program Python.

Skrypt Node.js działa tam ze swojego folderu pakietu, najbliższego folderu nad
nim na hoście z `package.json`, tak jak lokalnie. Dotyczy to też
kontenera i WSL. `.nvmrc` lub `.node-version` na hoście wybiera
Node.js z nvm hosta (zobacz [Skrypty Node.js](/docs/javascript-typescript#running)).

Projekt na tym komputerze też może działać na hoście: ustaw **Uruchom
na** konfiguracji na [wdrożenie](/docs/deployments), a Editora przed każdym uruchomieniem kopiuje to, co się zmieniło w
projekcie, do folderu na hoście, a potem tam uruchamia program.

### Uruchamianie w kontenerze lub WSL

Projekt, którego narzędzia [działają w kontenerze](/docs/remote#tools-in-a-container)
lub, w Windows, [w dystrybucji WSL](/docs/remote#tools-in-wsl-windows), uruchamia
tam swoje programy: Uruchom plik, klasę główną i każdy rodzaj konfiguracji
uruchomienia, z `java`, interpreterami i środowiskiem, które ma kontener lub
dystrybucja. Wyjście, wejście i Zatrzymaj działają jak przy uruchomieniu lokalnym, a Zatrzymaj kończy
to, co program uruchomił w środku. Pliki są przekazywane pod nazwami, które
mają w środku, a bezwzględny katalog roboczy konfiguracji jest traktowany jako
folder tam. Kontenery i WSL są częścią funkcji [Zdalne](/docs/remote), która jest w
wersji beta.

Skrypt Python wybiera interpreter tak jak na zdalnym hoście: **Interpreter**
konfiguracji, wybór projektu lub venv projektu (utworzony wewnątrz
kontenera lub dystrybucji, wskazany swoją ścieżką tam), w przeciwnym razie `python3`
znaleziony w środku. Zatrzymaj kończy go od razu, jak na zdalnym hoście.

## Uruchamianie klasy głównej projektu

Poza pojedynczymi plikami **Uruchamianie: Uruchom klasę główną…** (`run.mainClass`) i
**Debugowanie: Debuguj klasę main…** (`debug.mainClass`) wybierają dowolną klasę główną w
**projekcie Maven lub Gradle** aktywnego pliku i uruchamiają ją w konsoli Uruchamianie lub debugują
ją z punktami przerwania. Zielony ▶ pojawia się też na marginesie obok każdego
`public static void main`, a menu kontekstowe edytora oferuje
*Uruchom '….main()'* i *Debuguj '….main()'* (**Debugowanie: Debuguj klasę main przy
kursorze**, `debug.mainClassAtCaret`).

**Uruchamianie: Uruchom kontekst przy kursorze** (`run.context`; Ctrl+Shift+F10 lub ⌃⇧R w
macOS, w mapach klawiszy IntelliJ) uruchamia to, w czym jest kursor: test przy
kursorze (całą klasę testową, gdy kursor jest nad jej deklaracją), w przeciwnym razie
`main` klasy tak jak jego ▶, a w przeciwnym razie plik. Klasa Java bez żadnego z nich o tym informuje.

Są pod tym dwie ścieżki, wybierane automatycznie:

- Gdy **serwer języka Java** jest skonfigurowany, Editora pyta go o klasy główne
  projektu i rozwiązany classpath. To szybka ścieżka dla całego projektu i
  jedyna, która potrafi debugować. W folderze, któremu nie zaufałeś,
  serwer działa bez buildu, więc zna tylko klasy JDK i
  źródła projektu (zobacz
  [Serwery, które wczytują build projektu](/docs/lsp#servers-that-load-a-projects-build)).
- Bez niego zwykłe **Uruchom** wraca do **narzędzia budowania**: Maven rozwiązuje
  classpath (`compile dependency:build-classpath`) i uruchamia
  `main` pliku, a Gradle przekazuje to swojemu zadaniu `run` lub `bootRun` w projekcie
  Spring Boot. W wielomodułowym buildzie Maven ścieżka zapasowa znajduje
  reaktor modułu przez `<modules>` plików pom (liczy się agregator poziom niżej lub
  folder `modules/` bez własnego pom; wyszukiwanie nigdy nie opuszcza
  otwartego projektu) i, gdy katalog główny wymienia moduł, uruchamia z katalogu głównego
  z `-pl <module> -am`, więc moduł podrzędny zależny od niezainstalowanego modułu siostrzanego
  nadal się uruchamia. Moduł, którego reaktor nie zawiera, buduje się sam, a build, który
  kończy się błędem "Could not find the selected project in the reactor", jest ponawiany
  dla samego modułu; konsola Uruchamianie podaje, który tryb zadziałał. Zaznaczone
  profile i flagi okna Maven są dołączane (jego przełącznik *Reactor* nie:
  ścieżka zapasowa decyduje o tym sama). Uruchamiany Maven to ten, który uruchamia
  okno Maven (`./mvnw` po zaufaniu, nadpisanie polecenia, w przeciwnym razie `mvn` z
  twojego `PATH`), w konsoli Uruchamianie: jego wyjście tam płynie, Zatrzymaj go kończy, a
  drugie uruchomienie jest odrzucane, dopóki on działa. Gdy się nie powiedzie, pasek stanu cytuje
  pierwszy wiersz `[ERROR]` Maven. Classpath programu zawiera tylko zakresy compile i
  runtime; klasa w `src/test` dostaje testowy classpath. Program
  działa na `java` Domyślnego JDK; gdy żaden nie jest wybrany, na
  `$JAVA_HOME/bin/java`, tej, którą kompilował Maven, a tylko bez
  `JAVA_HOME` na `java` z twojego `PATH`.

Ścieżka zapasowa kompiluje w ramach rozwiązywania classpath, a w projekcie Maven lub
Gradle na tym komputerze ścieżka serwera języka też **najpierw buduje**:
`compile` Maven (`test-compile` dla klasy w `src/test`) lub
`compileJava` Gradle (`compileTestJava`) działa w konsoli Uruchamianie lub Debugowanie przed
startem, przez wrapper projektu po zaufaniu, nadpisanie polecenia lub
narzędzie z twojego `PATH`. Kompilacja Maven buduje z katalogu głównego reaktora z
`-pl <module> -am`, gdy katalog główny wymienia moduł, w przeciwnym razie sam moduł, i
przekazuje zaznaczone profile i flagi okna Maven, tak jak ścieżka zapasowa.
Nieudany build przerywa start, więc świeży klon nie
kończy się `ClassNotFoundException`, a edytowany plik nigdy nie uruchamia
poprzedniej binarki. Aby pominąć ten build, wyłącz **Buduj przed uruchomieniem i debugowaniem**
w **Ustawienia → Narzędzia budowania** (domyślnie włączone); konfiguracja uruchomienia z własnym
[krokiem przed startem](#a-step-before-the-launch) zachowuje ten krok i nie jest
budowana dwa razy. Uruchomienie, które odbyło się bez budowania, wypisuje podpowiedź, by zbudować, gdy
JVM nie może znaleźć klasy głównej.

## Uruchamianie testów

Plik testowy ma ▶ obok każdego zawartego testu, w językach, których testy
Editora uruchamia. **Uruchom test przy kursorze** (`test.runAtCaret`) uruchamia test, w którym jest
kursor, **Debuguj test przy kursorze** (`test.debugAtCaret`) go debuguje, a
**Uruchom testy** (`test.run`) uruchamia zadanie testowe narzędzia budowania. Wyniki wypełniają
okno [Wyniki testów](/docs/test-runner), z wierszem dla każdego testu,
który można uruchomić ponownie, debugować lub otworzyć. Strona każdego języka w grupie **Języki** podaje, które
frameworki testowe uruchamia.

## Konfiguracje uruchomienia

Konfiguracja uruchomienia zapisuje, jak coś jest uruchamiane: nazwę, co
uruchomić, **argumenty programu**, **argumenty VM**, **zmienne środowiskowe**,
opcjonalne **nadpisanie JDK** i katalog roboczy.

Konfiguracje uruchomienia należą do [projektu](/docs/workspace#projects): każde
okno projektu ma własną listę. Okno Brak projektu nie ma żadnej; tam
skrypt lub kompaktowy plik Java uruchamia się z ▶ na marginesie lub przez **Plik: Uruchom**
(`file.run`), jak opisano w [Uruchamianie plików](#running-files).

**Środowisko** przyjmuje pary `KEY=value`, w cudzysłowach i z ucieczkami jak
[argumenty programu](#running-files). `$NAME` i `${NAME}` w wartości rozwijają się
do tej zmiennej: ustawionej wcześniej w tym samym polu, a w przeciwnym razie ze środowiska,
które program i tak by dostał, więc `PATH=/opt/tools/bin:$PATH` dodaje folder do
prawdziwego `PATH`. Pojedyncze cudzysłowy zachowują `$` bez zmian. W projekcie zdalnym
zmienna, która nie jest ustawiona wcześniej w polu, jest przekazywana do hosta tak, jak ją zapisano.

Wpis `@path`, bez `=`, wczytuje **plik `.env`**, tak jak `envFile` w VS Code:
`@.env` lub `"@config/dev env/.env"` w cudzysłowie, gdy ścieżka ma spacje.
Ścieżka względna jest względna wobec katalogu roboczego konfiguracji. Plik
zawiera jedno `NAME=value` w wierszu, czytane tak, jak czytają je narzędzia dotenv:

- puste wiersze i wiersze zaczynające się od `#` są pomijane, a `export` przed
  nazwą jest usuwane;
- wartość w pojedynczych cudzysłowach jest brana tak, jak ją zapisano;
- wartość w podwójnych cudzysłowach rozwija `$NAME` i `${NAME}` oraz czyta `\n`, `\t`,
  `\"` i `\\` jako sekwencje ucieczki;
- wartość bez cudzysłowów kończy się na komentarzu ` #`, jest przycinana i rozwija `$NAME` i
  `${NAME}`.

Nazwa rozwija się do zmiennej ustawionej wcześniej w pliku lub polu, a w przeciwnym razie ze
środowiska, które program i tak by dostał. Zmienne z pliku są ustawiane w miejscu,
w którym stoi wpis, więc późniejsze `NAME=value` nadpisuje jedną z nich i może jej użyć
jako `$NAME`: `@.env DEBUG=1` zachowuje wartości z pliku, ale włącza `DEBUG`. Gdy
pliku nie da się odczytać, uruchamianie i debugowanie zatrzymują się przed startem, a pasek stanu
podaje konfigurację i plik, na przykład *Konfiguracja uruchomienia "API":
nie można odczytać pliku środowiska /home/me/api/.env*.

Względny **Katalog roboczy** jest względny wobec katalogu głównego projektu, a pusty
oznacza katalog główny projektu, z wyjątkiem skryptu Python: ten działa we
własnym folderze skryptu, tak jak jego ▶ na marginesie. Względna ścieżka skryptu jest względna
wobec katalogu głównego projektu, niezależnie od katalogu roboczego.
Uruchomienie podaje katalog roboczy lub skrypt, który nie istnieje, i otwiera
konfigurację na polu do poprawienia.

**Uruchom na** wybiera, gdzie działa konfiguracja: **Ta maszyna** albo jedno z
[wdrożeń](/docs/deployments) projektu, folder na hoście SSH, do którego
projekt jest kopiowany przed uruchomieniem. **Wdrożenia…** obok otwiera listę.

### Co może uruchomić konfiguracja

Wybierz **Typ** w oknie **Konfiguracje uruchomienia** projektu:

| Typ | Uruchamia |
| --- | --- |
| Klasa main Javy | `main` w projekcie, przez serwer języka lub narzędzie budowania |
| Aplikacja Spring Boot | `main` aplikacji Spring Boot, tak jak działa klasa main Javy, z jej aktywnymi profilami i włączonymi danymi na żywo (zobacz [Spring Boot](/docs/spring-boot#running-a-spring-boot-app)) |
| Skrypt Pythona | plik `.py` z Pythonem projektu (zobacz [Skrypty Pythona](/docs/python#running)) |
| Moduł Python | moduł po nazwie, tak jak robi to `python -m app.main`, z katalogu głównego projektu |
| Skrypt powłoki | skrypt z interpreterem wskazanym przez jego shebang (lub `bash`), chyba że ustawiono **Interpreter** |
| Skrypt Node.js | plik `.js` lub `.ts` pod Node.js |
| Skrypt Groovy | plik `.groovy` z `groovy`, na JDK konfiguracji; jego argumenty VM trafiają do `JAVA_OPTS` |
| Plik Kotlin | skrypt `.kts` z `kotlinc -script` lub program `.kt` skompilowany i uruchomiony przez `java -jar`, na JDK konfiguracji |
| Skrypt Clojure | plik Clojure z narzędziem, które [wybiera Uruchom plik](/docs/clojure#running), na JDK konfiguracji; jego argumenty VM trafiają do JVM programu (argumenty `-J` dla Clojure CLI, `JVM_OPTS` dla Leiningen) |
| Scala (Scala CLI) | plik `.scala` lub `.sc` ze Scala CLI, na JDK konfiguracji; jego argumenty VM są przekazywane jako `--java-opt` |
| Program C / Program C++ | plik C lub C++, budowany tak, jak buduje go debugowanie: jego projekt CMake lub Make albo sam plik przez `cc` lub `c++` |
| Program Go | pakiet pliku Go (lub sam plik poza modułem); plik testowy uruchamia wszystkie swoje testy |
| Program Rust (Cargo) | pakiet Cargo pliku Rust; plik testowy uruchamia wszystkie swoje testy |
| Program Dart (dart lub flutter) | plik Dart przez `dart run` lub przez `flutter run` w aplikacji Flutter, tak jak uruchamia go [Uruchom plik](/docs/dart#running) |
| Cel Make | cel w makefile |
| Skrypt npm | nazwany skrypt `package.json`, uruchamiany menedżerem pakietów projektu |

Konfiguracja C, C++, Go, Rust lub Dart wskazuje plik źródłowy i buduje go tak,
jak robi to debugowanie, a potem uruchomienie startuje program w konsoli Uruchamianie (lub na karcie
Terminala), a debugowanie startuje go pod CodeLLDB (GDB, gdy to on jest debugerem C i C++),
Delve lub debugerem Dart SDK. Oba używają argumentów, zmiennych środowiskowych, katalogu
roboczego i kroku przed startem konfiguracji; pusty katalog roboczy to folder, którego debugowanie
używa dla pliku. Te konfiguracje budują się i działają tylko na tym komputerze,
nie na zdalnym hoście, w kontenerze ani we wdrożeniu, a Uruchom na pliku Go
z pakietu innego niż `main` informuje, że plik nie ma programu do uruchomienia.

Formularz **pokazuje tylko pola, których używa wybrany typ**. Klasa main Javy
nie ma pola Skrypt / cel; konfiguracja Python, Node.js, powłoki, Make lub npm
nie ma pól Klasa główna, Moduł, Argumenty VM ani JDK, a konfiguracja Groovy,
Clojure lub Scala zachowuje z nich tylko Argumenty VM i JDK. Ukryte pole
zachowuje swoją wartość, więc zmiana typu i powrót niczego nie gubią. Plik Python,
Node.js, powłoki, Groovy, Clojure lub Scala można wybrać przyciskiem **Przeglądaj…**
obok Skrypt / cel;
skrypt wewnątrz projektu jest zapisywany względem katalogu głównego projektu. Konfiguracja
Clojure bez katalogu roboczego działa w folderze swojego projektu. Dla konfiguracji
npm **Przeglądaj…** zamiast tego wyświetla skrypty z `package.json`.

Konfiguracja klasy main Javy ma **Przeglądaj…** obok **Klasa główna**: wybierz
plik `.java`, a jego w pełni kwalifikowana nazwa klasy zostanie wpisana, więc
`src/main/java/test/App.java` daje test.App. Nazwa pochodzi z metody `main`
zadeklarowanej w pliku, a w przeciwnym razie z pakietu i nazwy pliku.
Konfiguracja wciąż nazwana „Nowa konfiguracja” albo nazwana po klasie, którą
wcześniej uruchamiała, dostaje nazwę po nowej klasie; nazwa, którą wpisałeś, zostaje.

Konfiguracja **Skrypt Node.js** ma **Skrypt**, **Opcje Node.js** (takie
jak `--max-old-space-size=4096`), **Node.js**, argumenty programu i
środowisko. Gdy pole **Node.js** jest puste, Node.js jest wybierany tak, jak wybiera go uruchomienie (zobacz
[Skrypty Node.js](/docs/javascript-typescript#running)), a pusty katalog roboczy to
folder pakietu, najbliższy z `package.json`. Ścieżka **Node.js**, która
nie istnieje, zatrzymuje uruchomienie z komunikatem, który ją podaje, a
konfiguracja się otwiera, abyś mógł ją poprawić. **Przed startem** może najpierw uruchomić
polecenie, takie jak `npm run build`.

Konfiguracja **Skrypt npm** uruchamia `<manager> run <name>` z argumentami
po `--`. Menedżer to ten, którego używa projekt (npm, pnpm, yarn lub bun), tak jak
w oknie [Skrypty pakietu](/docs/build-tools#npm-and-other-package-managers),
więc członek przestrzeni roboczej pnpm też uruchamia pnpm. Polecenie npm ustawione w
Ustawienia → Narzędzia budowania działa tylko wtedy, gdy wskazuje tego samego menedżera albo jest
skryptem opakowującym. Skrypt pakietu uruchamia też swoje skrypty `pre` i `post`, więc
uruchomienie i debugowanie konfiguracji npm najpierw proszą, abyś
[zaufał folderowi](/docs/trusted-folders), tak jak okno Skrypty
pakietu; odmowa niczego nie uruchamia.

Konfiguracja powłoki ma też **Interpreter** i **Opcje interpretera**.
Gdy są puste, decyduje shebang skryptu (zobacz [Skrypty powłoki](/docs/shell#running));
gdy są ustawione, zastępują go, na przykład `/opt/homebrew/bin/bash` z `-eu`. Same
opcje zachowują interpreter z shebanga i zastępują jego opcje.

Konfiguracja skryptu lub modułu Python też je ma. **Interpreter** wskazuje
Pythona dla tej konfiguracji (działa ścieżka względna wobec katalogu głównego projektu, taka jak
`.venv-311/bin/python`); gdy jest pusty, uruchamia go Python projektu, wybrany
tak, jak opisano w [Skrypty Pythona](/docs/python#running). **Opcje interpretera** trafiają
między interpreter a skrypt, na przykład `-X dev -W error`. Konfiguracja
modułu Python przyjmuje nazwę modułu w polu Skrypt / cel, część po
`python -m` (na przykład app.main).

Konfiguracje skryptów i make **nie potrzebują serwera języka**.
Każdy typ oprócz skryptu powłoki i celu Make można debugować: Javę, skrypt
i moduł Python, skrypt Node.js, skrypt npm, Groovy, Kotlin, Clojure, Scala,
C, C++, Go, Rust i Dart. Konfiguracja Node.js
lub npm jest debugowana tak, jak uruchamia ją uruchomienie, z tym samym Node.js,
menedżerem pakietów, folderem i środowiskiem (zobacz
[Debugowanie JavaScript i TypeScript](/docs/javascript-typescript#debugging)).
Debugowanie konfiguracji Node.js lub npm projektu zdalnego nie jest jeszcze
obsługiwane. Debugowanie każdego innego typu o tym informuje. Dla konfiguracji powłoki mówi, by
otworzyć jej skrypt Bash i [debugować go tam](/docs/shell#debugging), albo użyć
[Uruchom ze śledzeniem](#run-with-trace).

### Selektor na pasku narzędzi

Pasek narzędzi ma listę rozwijaną konfiguracji z przyciskami **Uruchom**, **Debuguj** i **Zatrzymaj**
obok; twój wybór jest zapamiętywany między ponownymi uruchomieniami. Lista kończy się pozycją
**Edytuj konfiguracje…**, która otwiera osobne okno Konfiguracje uruchomienia
z już zaznaczoną konfiguracją, którą wybrałeś. To samo okno jest
dostępne jako **Uruchamianie: Edytuj konfiguracje uruchomienia…** (`run.editConfigs`).

Gdy żadna konfiguracja nie jest wybrana, lista podaje zamiast tego ostatnie uruchomienie, na przykład
*HelloApp (ostatnie uruchomienie)* po ▶ na marginesie, a jej przycisk **Uruchom** uruchamia
je ponownie, tak jak **Uruchamianie: Uruchom ponownie ostatnie** (`run.rerun`). Zapisz je przez **Uruchamianie: Zapisz konfigurację
uruchomienia…**, aby je zachować.

Uruchomienie pliku lub konfiguracji zawsze otwiera okno narzędzi **Uruchamianie** i nadaje mu
fokus. Jeśli ten proces już działa, uruchomienie przywraca jego istniejącą konsolę,
zamiast chować przydatne wyjście za komunikatem o zajętości.

Grupa pojawia się tylko w oknie projektu, w którym można coś uruchomić: plik
budowania Maven, Gradle, npm, Cargo lub Go *wewnątrz* projektu albo makefile
w jego katalogu głównym. Wszystko, co już zapisałeś, i tak utrzymuje grupę widoczną,
bo konfiguracja potrzebuje tylko metody `main`, a zwykły folder Java
może ją zawierać. Polecenia palety działają w każdym projekcie niezależnie od tego.
Okno Brak projektu nigdy nie pokazuje grupy, a jego polecenia konfiguracji uruchomienia mówią,
by otworzyć projekt.

Każda konfiguracja **staje się też prawdziwym poleceniem**, więc pojawia się w palecie
pod swoją nazwą i może dostać własny skrót klawiszowy w Ustawienia → Mapy klawiszy,
tak samo jak zapisane [makra](/docs/macros) i
[narzędzia zewnętrzne](/docs/external-tools).

### Krok przed startem

Konfiguracja może wskazać polecenie do uruchomienia najpierw, takie jak build lub krok
generowania kodu.
**Niezerowy kod wyjścia przerywa start**, więc nieaktualna binarka nigdy nie zostanie uruchomiona przez przypadek.
Krok działa w katalogu roboczym konfiguracji; dla skryptu Python
z pustym katalogiem działa w katalogu głównym projektu. Krok konfiguracji Java
zawsze działa w katalogu głównym jej projektu, niezależnie od katalogu roboczego, bo
zwykle jest to build.

Krok może zamiast programu wskazać narzędzie budowania: `maven:compile` lub
`gradle:compileJava` uruchamia ten cel lub zadanie przez własny Maven lub
Gradle projektu (jego wrapper po zaufaniu, nadpisanie polecenia, w przeciwnym razie narzędzie z twojego
`PATH`), rozwiązywany w czasie uruchomienia, więc zapisana konfiguracja nie zamraża
polecenia, które przestaje działać, gdy twój Maven zmieni miejsce. Projekt wygenerowany przez
[Nowy projekt Maven](/docs/maven#new-maven-project) zapisuje `maven:compile`
i zostawia pusty katalog roboczy, co oznacza katalog główny projektu. Zapisana
konfiguracja Java buduje się i działa w module, do którego należy nazwa jej projektu (`artifactId` z pom)
lub plik źródłowy jej klasy głównej, niezależnie od tego, który plik jest
aktywny, gdy ją uruchamiasz.
Konfiguracja Java z własnym krokiem uruchamia ten krok zamiast
automatycznego budowania przed startem.

### Uruchamianie na karcie Terminala

Opcja **Konsola** konfiguracji, **Uruchom na karcie Terminala**, uruchamia jej
program w oknie narzędzi [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
zamiast w konsoli Uruchamianie. Używaj jej dla programów, które rysują na
ekranie, czytają pojedyncze klawisze lub pytają o hasło, bo potrzebują prawdziwego terminala.
Działa dla każdego typu, na tym komputerze, na hoście projektu i w jego
kontenerze lub dystrybucji WSL.

- **Krok przed startem** nadal działa najpierw w konsoli Uruchamianie.
- **Karta** nosi nazwę konfiguracji. Gdy program się kończy, karta
  zostaje, z kodem wyjścia programu w rogu, a pasek stanu też podaje
  kod wyjścia. Zamknięcie karty, gdy program działa, najpierw pyta.
- **Własne narzędzia konsoli Uruchamianie nie mają zastosowania.** Odnośniki śladu stosu, plakietka
  środowiska, Zakończ wejście i Zatrzymaj należą do konsoli. Ponowne uruchomienie powtarza ostatnie uruchomienie,
  które używało konsoli, więc po uruchomieniu w terminalu jest niedostępne do
  następnego uruchomienia w konsoli.

### Udostępnianie ich zespołowi

| Akcja | Polecenie |
| --- | --- |
| Zapisz je do projektu | `run.exportConfigs` |
| Scal z powrotem te z projektu | `run.importConfigs` |

**Eksportuj konfiguracje do projektu** zapisuje je do
`.editora/run-configurations.json` w projekcie, gdzie można je
zatwierdzić razem z [zatwierdzanymi ustawieniami](/docs/workspace) projektu.
**Importuj** scala je z powrotem **po nazwie**, więc dwukrotny import ich nie duplikuje, a
zmiana kolegi aktualizuje konfigurację, zamiast ją podwajać.

#### Co zawiera plik

Eksport zapisuje każdą konfigurację okna oraz
[wdrożenia](/docs/deployments#sharing-them) projektu, zastępując plik. To zwykły
JSON, jeden obiekt na konfigurację:

```json
{
  "configurations": [
    {
      "name": "App",
      "type": "java",
      "mainClass": "com.example.App",
      "args": "--port 8080",
      "vmArgs": "-Xmx512m",
      "env": "LOG_LEVEL=debug",
      "beforeLaunch": "maven:compile"
    },
    {
      "name": "serve.py",
      "type": "python",
      "target": "scripts/serve.py",
      "workingDir": ""
    }
  ]
}
```

`type` to `java`, `python`, `python-module`, `shell`, `make`, `npm`, `node`,
`groovy`, `kotlin`, `scala`, `clojure`, `c`, `cpp`, `go`, `rust` lub `dart`. Pominięte pole jest puste, a
puste pole oznacza wartość domyślną opisaną wyżej. Ścieżki względne w `target` i
`workingDir` są względne wobec katalogu głównego projektu.

Zanim go zatwierdzisz:

- **Ścieżki maszyny też jadą z plikiem.** JDK (`jdkHome`), ścieżka interpretera lub Node.js
  (`interpreter`) czy plik klucza wdrożenia są zapisywane tak, jak je ustawiłeś,
  więc ścieżka, która istnieje tylko na twoim komputerze, zawiedzie u kolegi. Zostaw
  je puste, aby używać domyślnych ustawień każdej maszyny. Interpreter Pythona może też być
  ścieżką względną wobec katalogu głównego projektu, taką jak `.venv/bin/python`.
- **Wartości środowiska są zapisywane tak, jak je wpisano.** Nie umieszczaj sekretów w
  konfiguracji, którą udostępniasz.
- **Plik, którego nie da się odczytać, liczy się jako pusty.** Ręczna edycja, która psuje
  JSON, sprawia, że Import mówi, że nie ma udostępnionych konfiguracji, zamiast
  podać błąd. Nieznane klucze są ignorowane.

### Tworzenie i edycja

Okno **Konfiguracje uruchomienia** (`run.editConfigs` lub **Edytuj
konfiguracje…** na liście rozwijanej paska narzędzi) to edytor listy typu lista–szczegóły,
a
**Uruchamianie: Zapisz konfigurację uruchomienia…** tworzy konfigurację z palety;
**Uruchamianie: Uruchom konfigurację…** uruchamia jedną, a **Uruchamianie: Usuń konfigurację uruchomienia…**
usuwa jedną.

![Okno Konfiguracje uruchomienia z wpisem hello.py na liście i jego formularzem: Nazwa, Typ (Skrypt Pythona), Skrypt, Interpreter, Opcje interpretera, Argumenty programu, Katalog roboczy, Środowisko, Przed startem, Konsola i Uruchom na](/screenshots/docs/run-configurations.png "Dodaj zaczyna od otwartego pliku: tutaj konfiguracja skryptu Pythona, wstępnie wypełniona z hello.py.")

**Dodaj** (`run.addConfig`) zaczyna od pliku, na który patrzysz, a nie od
pustego wpisu. Dla aktywnego skryptu Python, Node.js lub powłoki dodaje konfigurację
tego typu dla skryptu, nazwaną po pliku; plik C, C++, Go lub Rust też dostaje
konfigurację swojego typu. Gdy z przodu jest makefile, Dodaj tworzy konfigurację **Cel
Make**, a z `package.json` konfigurację **Skrypt npm**, każdą ustawioną
na uruchamianie w folderze tego pliku. Plik Python, powłoki, Node.js, Groovy, Kotlin, Scala lub
Clojure, który nie jest jeszcze zapisany, też dostaje konfigurację swojego typu, a
plik, którego żaden typ nie uruchamia (notatka, plik C#), dostaje konfigurację Java. Pole **Typ** pokazuje
każdy typ z ikoną, którą jego pliki mają na kartach i w drzewie Projekt. Dla pliku Java
wstępnie wypełnia klasę główną z aktywnego pliku Java (lub tej, którą twój build Gradle
deklaruje jako `mainClass`, `mainClass.set(…)` lub starsze `mainClassName`), nazywa
konfigurację po tej klasie i stawia kursor w polu, które wciąż
wymaga twojej uwagi. Dwukrotne dodanie z tego samego pliku daje „App” i „App (2)”, a nie
dwa wpisy o tej samej nazwie.

**Uruchamianie: Zapisz konfigurację uruchomienia…** zapisuje klasę główną aktywnego pliku Java lub
aktywny skrypt Python, Node.js lub powłoki, z argumentami programu pliku. Dla
skryptu Dodaj i Zapisz wpisują do **Katalogu
roboczego** folder, w którym uruchamia go jego ▶ na marginesie, więc konfiguracja działa dokładnie tak jak ▶.
Zostaje pusty, gdy tym folderem jest katalog główny projektu, oraz dla skryptu Node.js, który działa ze swojego
folderu pakietu.

Uruchomienie **niekompletnej** konfiguracji otwiera jej formularz na polu, które trzeba
wypełnić, zamiast podawać problem i zostawiać cię z jego szukaniem. Argumenty VM
i zmienne środowiskowe dotyczą zarówno uruchamiania, jak i debugowania. Zanim konfiguracja
skryptu się uruchomi, Editora zapisuje ten skrypt, jeśli ma niezapisane zmiany na dowolnej
karcie.

Zapisana konfiguracja nie zależy od tego, która karta jest z przodu: wystarczy dowolny otwarty plik
Java w projekcie, a błąd zgłasza tylko wtedy, gdy żadnego nie ma.
