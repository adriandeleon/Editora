---
title: Narzędzia budowania
description: "Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, Clojure CLI, Leiningen i Babashka dostają okno narzędzi z zadaniami w stylu IntelliJ, które przesyła wyjście do wspólnej konsoli Wyjście."
source: 3e07b8f857c6
---

Każde wykryte narzędzie budowania dostaje własne **okno narzędzi z zadaniami** (jego pasek pojawia się,
gdy jest obecny plik znacznikowy narzędzia, domyślnie zadokowane po prawej):
drzewo do przeglądania celów, skryptów lub targetów narzędzia z mini paskiem narzędzi
(Uruchom / Wczytaj ponownie / Zatrzymaj / Uruchom własne…).
Dwuklik lub Enter uruchamia zadanie, a wyjście płynie do wspólnego okna **Wyjście**,
które ma **jedną kartę na narzędzie** (tworzoną przy pierwszym uruchomieniu i
wybieraną podczas działania), więc dwa buildy działające jednocześnie zostają na osobnych kartach,
zamiast się przeplatać. Z palety dostępne jest też przeszukiwalne okienko akcji
(`<tool>.showActions`, np. *Maven: Pokaż akcje*). `tool.<tool>` otwiera
okno zadań; `tool.buildOutput` otwiera konsolę Wyjście. Funkcja jest **domyślnie
włączona**, a każde narzędzie jest nieaktywne, dopóki nie zostanie znaleziony jego plik znacznikowy.

Konsola zawiera więcej niż wyjście budowania. Obok karty dla każdego narzędzia budowania
ma kartę **CI** dla [nieudanego dziennika GitHub Actions](/docs/github) oraz karty
**Git** i **GitHub** z zapisem poleceń `git` / `gh`, które
Editora uruchomiła w Twoim imieniu, każde z wyjściem, kodem wyjścia i czasem trwania.

Podczas budowania obok jego stanu i w tytule jego karty obraca się wskaźnik postępu,
więc build na karcie, na którą nie patrzysz, nadal pokazuje, że działa; karta **Git**
kręci się podczas strumieniowania klonowania. W **Wynikach testów** wskaźnik obejmuje też
krok kompilacji przed zgłoszeniem pierwszego testu.

| Narzędzie | Znacznik | Akcje |
| --- | --- | --- |
| Maven | `pom.xml` | Fazy cyklu życia, profile (trójstanowe: wyłączony, `-P`, `-P!id`, z warunkiem, który aktywuje każdy z nich), cele powiązane z każdą wtyczką i jej pełna lista celów, przełącznik *Reactor* w module, sekcja *Projekty*, gdy pliki budowania leżą poniżej katalogu głównego, oraz *Uruchom własne…* |
| npm (okno **Skrypty pakietu**) | `package.json` | Jeden wpis na każdą nazwę z `scripts`, plus `install` / `ci` |
| Cargo | `Cargo.toml` | Standardowe podpolecenia, targety `[[bin]]` / `[[example]]` i przełącznik `--release` |
| Go | `go.mod` / `go.work` | Standardowe podpolecenia dla całego modułu |
| Gradle | `build.gradle[.kts]` | Typowe zadania plus *Wczytaj wszystkie zadania…* |
| sbt | `build.sbt` | Typowe zadania (`compile`, `test`, `run`, `clean`, `package`, …) plus *Wczytaj wszystkie zadania…*: `compile`, `test` i `run` każdego podprojektu |
| Mill | `build.mill` (lub `build.sc` w Mill 0.x) | `__.compile`, `__.test`, `clean` i `resolve _` plus *Wczytaj wszystkie zadania…*: `compile` i `run` każdego modułu oraz każdy moduł testowy |
| Scala CLI | `project.scala` | `compile`, `run`, `test`, `package`, `fmt` i `clean` dla folderu projektu |
| Clojure CLI | `deps.edn` | Aliasy, które coś uruchamiają (`-M:test`, `-X:build`, `-T:build`), plus przygotowanie (`-P`), `deps tree`, `deps list` i classpath |
| Leiningen | `project.clj` | `run`, `test`, `check`, `compile`, `jar`, `uberjar`, `install`, `deps`, `clean` |
| Babashka | `bb.edn` | Każde zadanie z `:tasks` (`bb run <task>`), plus `bb tasks` |

Maven, Gradle i Mill wolą własny launcher projektu `./mvnw` / `./gradlew` /
`./mill`, a w razie braku używają `mvn` / `gradle` / `mill` z Twojego `PATH`. sbt
uruchamia `sbt`, a Scala CLI `scala-cli` z Twojego `PATH`; sbt uruchamia każde zadanie jako jedno
polecenie wsadowe (`sbt compile`), które w sbt 2 uruchamia serwer sbt w
tle i zachowuje go dla następnego zadania. *Wczytaj wszystkie zadania…* uruchamia narzędzie raz,
aby wylistować build (`sbt projects`, `mill resolve __.compile`), co za pierwszym razem
trwa chwilę. Projekt z `package.json` używa własnego menedżera pakietów
(npm, pnpm, yarn lub bun); zobacz
[npm i inne menedżery pakietów](#npm-and-other-package-managers).

Build uruchamia kod dostarczony przez repozytorium, z Twoimi uprawnieniami, poza
wybranym zadaniem: dołączony `./mvnw`, `./gradlew` lub `./mill`, wtyczki pom
i pliki w `.mvn/`, każdy skrypt budowania Gradle, `build.sbt` i
`project/` sbt oraz `build.mill` Milla (Scala, którą build kompiluje i uruchamia),
`project.clj` Leiningena i jego wtyczki, `:init` i
`:depends` zadania Babashka, opcje JVM dodawane przez alias `deps.edn` (takie jak `-javaagent`),
skrypty `build.rs` i makra proceduralne Cargo, makra i wtyczki
kompilatora uruchamiane przez kompilację Scala CLI oraz skrypty `pre` i `post` npm, haki
instalacji i yarn, który repozytorium dostarcza przez `yarnPath` w `.yarnrc.yml`. Dlatego
**pierwszy build dowolnego rodzaju** w folderze, któremu nie zaufałeś, pyta raz,
niezależnie od tego, czy uruchomiłby launcher repozytorium, czy Twój własny `mvn`, `sbt`,
`mill`, `lein`, `cargo` lub `npm`. Pytanie **Zaufanie do obszaru roboczego** wymienia, co
znalazło: skrypt launchera, współrzędne wtyczek pom (pierwsze osiem, potem
„i *n* więcej”), pliki `.mvn/`, skrypty budowania Gradle, pliki budowania sbt i Mill
z metabuildem `mill-build/`, pliki opcji launchera
(`.jvmopts`, `.sbtopts`, `.mill-jvm-opts`, `.lein-classpath`), ustawienia Cargo i
menedżera pakietów (`.cargo/config.toml`, `rust-toolchain.toml`,
`.npmrc`, `.yarnrc.yml`, `.pnpmfile.cjs`) oraz projektowy
`.editora/settings.json`, który zastępuje polecenie budowania, wraz z poleceniem, które
ustawia. Zaufanie jest zapamiętywane
dla folderu, który dostarcza wrapper, w przeciwnym razie dla otwartego projektu, oraz dla
folderów w nim; moduł nigdy po cichu nie obejmuje skryptu poziom wyżej.
Nagłówek okna zadań pokazuje **Zaufany** lub **Jeszcze niezaufany** z
przyciskiem **Cofnij**. To samo pytanie poprzedza *Wczytaj wszystkie zadania…*, Wyniki testów,
budowanie przed uruchomieniem i debugowaniem, uruchamianie i debugowanie pliku projektu Leiningen,
`deps.edn`, `bb.edn` lub Scala CLI albo buildu sbt lub Mill,
[konfigurację uruchomienia](/docs/run-debug#what-a-configuration-can-launch) npm oraz
zapasowe ustalanie classpath przez Maven. Odmowa anuluje uruchomienie; zamiast tego nie uruchamia się nic
cichszego. Zaufanie przejrzysz lub cofniesz w
[Zaufanych folderach](/docs/trusted-folders). Tylko o buildy Go nie
ma pytania: `go build` nigdy nie uruchamia kodu modułu, a `go run` i `go test`
uruchamiają go, bo to jest wybrane przez Ciebie zadanie.

JDK używany przez Maven wybierasz w **Ustawienia → Narzędzia budowania → Domyślny JDK**.
Selektor znajduje zainstalowane JDK w standardowych lokalizacjach platformy oraz przez SDKMAN, asdf, mise, Jabba i instalacje zarządzane przez JetBrains;
**Domyślny systemowy** nadal używa `JAVA_HOME` / `PATH`. Wybór dostarcza zarówno
`JAVA_HOME`, jak i pasujący plik wykonywalny `java` do zadań Maven, ustalania classpath
przez Maven, uruchamiania i debugowania Javy oraz poleceń przed startem, a ten sam JDK
uruchamia sbt, Mill, Scala CLI oraz uruchamianie i debugowanie Scali, Maven kreatora
[Nowy projekt Maven](/docs/maven#new-maven-project) i
[serwer `pom.xml` Maven](/docs/xml#pomxml-and-the-maven-server).
Plik Java bez narzędzia budowania (luźny plik lub folder projektu bez
`pom.xml` ani buildu Gradle) też na nim działa i jest debugowany, a jest to domyślny JDK
[serwera języka Java](/docs/java#language-server): JDK,
dla którego buduje te pliki, z którego pokazuje źródła JDK i na którym uruchamia importy
Gradle. Przy **Domyślny systemowy** używają one `java` z Twojego `PATH`. Zmieniony
Domyślny JDK od razu dociera do działającego serwera języka, bez ponownego uruchamiania.
Zapisana konfiguracja uruchomienia może go nadpisać dla jednego projektu lub uruchomienia. Przy
**Domyślny systemowy** i bez `JAVA_HOME` program uruchamiany przez Maven przy uruchomieniu używa
`java` z Twojego `PATH`, która może nie być wersją, którą kompilował Maven.
Polecenie przed startem konfiguracji uruchomienia Javy działa w katalogu głównym projektu,
niezależnie od katalogu roboczego konfiguracji, więc krok `mvn compile` lub
`gradle classes` znajduje plik budowania.

## JDK, Maven, Gradle, sbt i GraalVM projektu

Projekt może wskazać własne JDK, Maven, Gradle, sbt i GraalVM, aby każdy, kto
go otworzy, budował z tymi samymi wersjami. Editora je odczytuje, w tej kolejności dla
każdego narzędzia:

1. **Ustawienia projektu Editory** (`toolchain` w `.editora/settings.json`),
   stosowane tylko w [zaufanym folderze](/docs/trusted-folders).
2. **Pliki projektu**, tak jak czyta je [jkit](https://jkit-project.dev/):
   `jkit.toml` (lub `.jkit.toml`), a w przeciwnym razie `.sdkmanrc`, `.tool-versions`
   (asdf, mise) i `.java-version` razem. Gdy jkit jest zainstalowany, Editora
   pyta sam jkit (`jkit status`), więc edytor, Twoje powłoki i CI są zgodne;
   bez jkit Editora czyta `.sdkmanrc`.
3. Twój własny wybór w Ustawieniach (**Domyślny JDK** powyżej), w przeciwnym razie `PATH`.

Znaleziony w ten sposób JDK uruchamia i debuguje Javę, buildy Maven i Gradle oraz
serwer języka Java; Maven, Gradle lub sbt uruchamia buildy tego projektu, gdy
nie ma on wrappera. Wersje są dopasowywane spośród tego, co zainstalowały jkit i SDKMAN,
oraz każdego innego JDK na komputerze. Gdy projekt wskazuje wersję, która nie jest
zainstalowana, wiersz stanu informuje o tym raz; **Toolchain Javy: Zainstaluj narzędzia
projektu** (`toolchain.installProjectTools`) instaluje ją przez `jkit sync`.

**Toolchain Javy: Ustaw JDK projektu…** (oraz Maven, Gradle, sbt, GraalVM) wybiera
instalację i pyta, gdzie zapisać wybór: `jkit.toml` (zapisywany przez `jkit pin`,
czytany przez jkit wszędzie), `.sdkmanrc` lub ustawienia projektu Editory. Nowy
`jkit.toml` przejmuje dla jkit rolę `.sdkmanrc`, `.tool-versions` i
`.java-version` folderu, więc ich przypięcia są najpierw do niego kopiowane.
Wybranie **Moje własne (Ustawienia)** usuwa wybór projektu ze wszystkich trzech.

### jkit

[jkit](https://jkit-project.dev/) instaluje i przełącza JDK, Maven, Gradle i
sbt. Editora steruje nim przez jego wyjście `--json`: każde polecenie jkit jest w
palecie poleceń w grupie **Toolchain Javy** oraz w **Narzędzia ▸ Toolchain Javy**.
Są aktywne w oknie Brak projektu i w projekcie, w którym znaleziono Maven, Gradle,
sbt, Mill, Scala CLI lub build Clojure; w każdym innym projekcie są
wyszarzone.

| Polecenie | jkit |
| --- | --- |
| Zainstaluj JDK / GraalVM / Maven / Gradle / sbt przez jkit… | `jkit search`, `jkit install` |
| Synchronizuj projekt przez jkit | `jkit sync` (najpierw próba na sucho; kompilacje, których jkit nie może zweryfikować, tylko za Twoją zgodą) |
| Pokaż stan jkit | `jkit status`: przypięcie każdego narzędzia, co wybiera, i podpowiedzi jkit |
| Uaktualnij instalacje jkit | `jkit upgrade` (najnowsza kompilacja każdej zainstalowanej wersji) |
| Pokaż instalacje jkit… / Ustaw domyślne jkit… / Usuń instalację jkit… | `jkit list`, `jkit use --global`, `jkit remove` |
| Usuń starsze kompilacje jkit… | `jkit prune` |
| Ustawienia jkit… / Ustaw domyślnego dostawcę JDK lub GraalVM jkit… / Przełącz przełączanie jkit przy cd | `jkit config` |
| Sprawdź konfigurację jkit (i sieć) | `jkit doctor` |
| Dodaj jkit do mojej powłoki… | `jkit hook --install` |
| Zaktualizuj jkit | `jkit self-update` |

**Ustawienia → Narzędzia budowania → jkit** ustawia program jkit (puste szuka `jkit` w
`PATH`), pokazuje, czy go znaleziono, i prowadzi do **Ustawienia jkit…** oraz
**Sprawdź konfigurację**. Własne ustawienia jkit (domyślni dostawcy, przełączanie przy `cd`)
są w `~/.jkit/config.toml` jkit; wartość ustawiona przez zmienną środowiskową
ma tam pierwszeństwo i jest pokazywana, ale nie można jej zmienić. Sekcja Narzędzia budowania
[Doctor](/docs/doctor) ma wiersz jkit z pierwszym problemem, który znajduje `jkit doctor`.
Editora potrzebuje jkit 0.4.0 lub nowszego do swoich ustawień i **Zaktualizuj jkit**; starszy
jkit o tym informuje.

W [projekcie zdalnym](/docs/remote#allowing-a-host-to-run-commands) buildy Maven,
Gradle, npm, Cargo i Go oraz uruchomienia testów startują na hoście, przez to samo
połączenie SSH, z wyjściem i Zatrzymaj jak przy lokalnym budowaniu (konsola Wyjście
nie przyjmuje wejścia: build nie jest interaktywny). Wrapperów szuka się na
hoście, a Java jest własną Javą hosta (lub **Katalogiem głównym JDK** ustawionym dla tego hosta w
Ustawienia → Zdalne), nigdy lokalnym Domyślnym JDK. Polecenie **Maven** można tam też ustawić
dla każdego hosta, obok katalogu głównego JDK, dla hosta, którego `PATH` znajduje
niewłaściwy `mvn` albo żadnego.

Projekt, którego narzędzia [działają w kontenerze](/docs/remote#tools-in-a-container)
lub, w Windows, [w dystrybucji WSL](/docs/remote#tools-in-wsl-windows), uruchamia
tam swoje buildy i testy w ten sam sposób, z wrapperami, Javą i
środowiskiem znalezionymi w środku. Uruchamiany tam wrapper to POSIX-owy `./mvnw` lub
`./gradlew`, także gdy sama Editora działa w Windows.

Wykrywanie parsuje plik znacznikowy bezpośrednio, bez wywoływania powłoki i bez nowej
zależności, więc jest natychmiastowe i działa offline. Każde narzędzie przełączysz w **Ustawienia → Narzędzia
budowania**.

Karta każdego narzędzia ma tam pole **Nadpisanie polecenia** z **Przeglądaj…** i
wiersz **Wykryto** z programem, którego używa uruchomienie, gdy projekt nie ma wrappera:
nadpisanie, a w przeciwnym razie własne polecenie narzędzia. Na przykład *mvn: znaleziono
(/usr/bin/mvn)* lub *gradle: nie znaleziono*. Nadpisanie z literówką i tak zostaje zapisane;
wiersz pokazuje, że go nie znaleziono. Pod nim **Projekt** podaje, czy projekt
aktywnego pliku używa tego narzędzia oraz, dla Maven i Gradle, jaki program naprawdę uruchamia
jego build: *./mvnw (zaufany)*, *./mvnw (jeszcze niezaufany)*, *mvn
w PATH* lub nadpisanie. Sekcja Narzędzia budowania [Doctor](/docs/doctor)
mówi to samo. Wiersz polecenia jest wyszarzony, gdy to narzędzie jest wyłączone.

Ta sama strona ma **Buduj przed uruchomieniem i debugowaniem** (włączone): w projekcie Maven lub Gradle
uruchomienie, **Debugowanie: Debuguj klasę main…** i debugowanie konfiguracji uruchomienia najpierw
kompilują narzędziem budowania (`compile` lub `compileJava` albo wariant testowy dla
klasy w `src/test`), jak opisano w
[Uruchamianie klasy głównej projektu](/docs/run-debug#running-a-projects-main-class).
Konfiguracja uruchomienia z własnym krokiem przed startem uruchamia zamiast tego ten krok.
Wyłącz ją, a uruchomienie startuje to, co zawiera `target/classes`, podczas gdy debugowanie buduje
serwerem języka Java.

Debugowanie pliku (**Debugowanie: Start / Kontynuuj** w pliku Java lub ▶ Debuguj
na marginesie) zawsze buduje serwerem języka Java i zatrzymuje się na błędach
kompilacji. W
projekcie Gradle serwer języka zapisuje swoje klasy do `bin/` w folderze
projektu, więc dodaj `bin/` do swojego `.gitignore`. Demony Gradle, które uruchamia na
potrzeby importów, zatrzymują się po 10 minutach bezczynności.

## Clojure

`deps.edn` dostaje okno zadań **Clojure CLI**. Alias z `:main-opts` jest
wyświetlany jako `-M:<alias>`, alias z `:exec-fn` jako `-X:<alias>`, a alias z samym
`:ns-default` jako narzędzie `-T:<alias>`; alias, który tylko dodaje zależności lub
ścieżki, sam niczego nie uruchamia i nie jest wyświetlany. Dalej są własne polecenia CLI:
pobranie zależności (`clojure -P`), wypisanie drzewa i listy zależności
oraz wypisanie classpath.

`project.clj` dostaje okno **Leiningen** z typowymi zadaniami `lein`.
`project.clj` to kod Clojure, więc jego aliasy i zadania jego wtyczek nie są
odczytywane; uruchom je przez *Uruchom własne…*.

`bb.edn` dostaje okno **Babashka** z jednym wpisem na każde zadanie z `:tasks`,
w kolejności z pliku, uruchamianym jako `bb run <task>`. Zadania prywatne (nazwa zaczynająca się od `-`)
są pomijane, tak jak pomija je `bb tasks`.

Te trzy narzędzia uruchamiają `clojure`, `lein` i `bb` z Twojego `PATH` albo nadpisanie
polecenia z ich kart w Ustawieniach. Ich zadania testowe przesyłają wyjście do konsoli Wyjście;
okno Wyniki testów nie czyta wyjścia narzędzi testowych Clojure. Uruchamianie i
debugowanie pojedynczego pliku Clojure opisuje strona
[Pliki Clojure](/docs/clojure#running).

## npm i inne menedżery pakietów

Skrypty z `package.json` są w oknie narzędzi **Skrypty pakietu**
(`tool.npm`). Każdy wiersz pokazuje nazwę skryptu; najedź na niego, aby zobaczyć polecenie, które
uruchamia. Uruchom go dwuklikiem lub klawiszem Enter. Skrypty uruchamiają się jako
`<manager> run <name>`, gdzie menedżer to ten, którego używa projekt:

1. pole `packageManager` w `package.json` (na przykład `"pnpm@9.12.0"`);
2. w przeciwnym razie plik blokady: `pnpm-lock.yaml` → pnpm, `yarn.lock` → yarn, plik blokady
   `bun` → bun;
3. w przeciwnym razie npm.

W **przestrzeni roboczej** (monorepo) pakiet członkowski nie ma własnego pliku blokady, więc
Editora szuka w górę katalogu głównego przestrzeni roboczej, który ma pole `packageManager`,
plik blokady lub `pnpm-workspace.yaml`, i zatrzymuje się na katalogu głównym projektu. Członek
przestrzeni roboczej pnpm uruchamia więc pnpm, a nie npm, i nigdy nie dostaje propozycji
`npm install`. `install` z członka działa w folderze członka; pnpm, yarn
i npm 7 lub nowszy same znajdują katalog główny przestrzeni roboczej. Konfiguracje uruchomienia
typu npm używają tego samego menedżera.

Jego polecenia to **Skrypty pakietu: Pokaż akcje** (`npm.showActions`),
**Skrypty pakietu: Uruchom własne zadania…** (`npm.runCustom`), **Skrypty pakietu:
Zatrzymaj** (`npm.stop`), **Skrypty pakietu: Uruchom ponownie ostatnie** (`npm.rerunLast`) i
**Skrypty pakietu: Odśwież package.json** (`npm.refresh`). **Widok: Przełącz
Skrypty pakietu** (`view.toggleNpmSupport`) włącza lub wyłącza okno, jego okienko akcji
i jego kartę Wyjście.

Karta **Node.js** w **Ustawienia → Narzędzia budowania**, tuż
nad kartą npm, ma pole **Node.js**: Node.js dla uruchamiania, skryptów npm,
debugowania, serwerów języka i skryptów HTTP. Gdy jest puste, Editora używa `node`
z Twojego `PATH`. `.nvmrc` lub `.node-version` projektu ma pierwszeństwo przed polem,
gdy nvm ma tę wersję (zobacz
[Który Node.js działa](/docs/javascript-typescript#running)). Kartę można edytować,
gdy debugowanie JavaScript jest wyłączone.

Karta npm na tej samej stronie podaje menedżera, którego używa
aktywny projekt, i dlaczego, na przykład *pnpm (pnpm-lock.yaml)*. Jej
**Nadpisanie polecenia** działa tylko wtedy, gdy wskazuje tego samego menedżera albo jest
Twoim własnym skryptem opakowującym; nadpisanie `npm` nie sprawia, że projekt pnpm lub yarn
uruchamia npm.

Okno zawsze pokazuje własny `package.json` projektu: otwarcie pliku wewnątrz
`node_modules` nie przełącza go na skrypty tej zależności.

![package.json otwarty obok okna narzędzi Skrypty pakietu: Build root npm, pole filtra, sekcja Scripts ze start, build, test i lint oraz sekcja Common z install i ci](/screenshots/docs/package-scripts.png "Skrypty pakietu wyświetlają skrypty z package.json projektu plus install i ci; dwuklik uruchamia skrypt.")

**Gdy czegoś brakuje,** konsola Wyjście mówi, jak to naprawić, zamiast
pokazywać błąd z Javy:

- brak npm: mówi, by zainstalować Node.js (npm jest w zestawie);
- brak pnpm lub yarn: mówi, który plik go wymagał, i by uruchomić
  `corepack enable` (corepack jest w zestawie z Node.js) lub go zainstalować;
- brak bun: mówi, by zainstalować go z bun.sh;
- skrypt, który nie działa, gdy pakiet nie ma `node_modules`, sugeruje najpierw uruchomienie
  `<manager> install`;
- `package.json`, którego nie da się odczytać, mówi, gdzie jest błąd.

Uruchomienia przesyłają wyjście do karty **Skrypty pakietu** okna Wyjście, która pokazuje
kolory wypisywane przez skrypt i Node.js, na którym działa, na przykład
**Node.js 24.18.1**. Karta, a także konsola Uruchamianie konfiguracji skryptu
npm, zaczynają się od uruchamianego wiersza polecenia, a pasek stanu podaje
menedżera, który działał, na przykład *pnpm zakończył się pomyślnie*.

Skrypty używają tego samego Node.js co [Uruchamianie](/docs/javascript-typescript#running): folder
tego Node.js jest pierwszy w `PATH` skryptu i uruchamia się npm leżący obok niego.
Dlatego `node`, który wywołują własne polecenia skryptu, to też ten sam Node.js. Zatrzymaj
najpierw wysyła Ctrl+C (SIGINT), aby skrypt i jego procesy potomne mogły po sobie
posprzątać.

## Więcej o budowaniu

- [Maven](/docs/maven): okno narzędzi Maven: co czyta drzewo, profile, moduły, każdy cel wtyczki, menu Budowanie i konsola Wyjście, nowe projekty Maven i aktualizacja wersji.
- [Uruchamianie testów](/docs/test-runner): uruchamianie i debugowanie testów z marginesu lub okna Wyniki testów, z wynikami na żywo, ponownym uruchamianiem nieudanych oraz frameworkami Javy, Pythona, JavaScriptu, Go, Rusta i innych.
