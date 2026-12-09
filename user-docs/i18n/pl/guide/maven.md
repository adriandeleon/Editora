---
title: Maven
description: "Okno narzędzi Maven: co czyta drzewo, profile, moduły, każdy cel wtyczki, menu Budowanie i konsola Wyjście, nowe projekty Maven i aktualizacja wersji."
source: 44eb6b318416
---

Część strony [Narzędzia budowania](/docs/build-tools).

![Okno narzędzi Maven obok otwartego pom.xml: pasek narzędzi, katalog główny budowania oznaczony jako Zaufany, pole wyszukiwania, fazy cyklu życia od clean do deploy oraz profile projektu](/screenshots/docs/maven.png "Okno narzędzi Maven wyświetla fazy cyklu życia i profile zadeklarowane w pom.")

## Co czyta drzewo

Drzewo powstaje z najbliższego `pom.xml` **scalonego z łańcuchem `<parent>`
znalezionym obok niego na dysku**, po którym Editora idzie przez `<relativePath>` (domyślnie w Maven
`../pom.xml`), dopóki plik leży w otwartym projekcie, a jego
współrzędne są tymi, które podaje moduł potomny. W typowym układzie wielomodułowym
profile, wtyczki i `<pluginManagement>` są zadeklarowane raz w rodzicu, więc
drzewo modułu zawiera profile i wtyczki rodzica, wpis
`pluginManagement` dostaje grupę celów zatytułowaną *(zarządzane)*, a wersja
wtyczki zapisana jako `${property}` jest rozwiązywana przez scalone właściwości, więc
lista celów jest czytana z wersji, którą uruchamia build. Nie jest to efektywny
pom: nic nie jest czytane z repozytorium, a rodzic, którego nie ma
na dysku w projekcie, nic nie wnosi.

Powiązane wykonanie z własnym id uruchamia się jako `prefix:goal@id`, więc wtyczka
powiązana dwa razy uruchamia wybrane wykonanie, a nie oba. Pom, którego nie da się sparsować,
zachowuje sekcję **Cykl życia**, więc `clean` czy `compile` nadal działają, i pokazuje
błąd parsowania pod drzewem z odnośnikiem **Otwórz pom.xml**. **Uruchom** na
mini pasku narzędzi jest wyszarzone, dopóki nie zaznaczysz wiersza zadania, i podczas budowania.
W [trybie uproszczonego interfejsu](/docs/workspace-layout#focus-modes) narzędzia budowania są wyłączone, a
polecenie budowania o tym informuje.

## Profile

Każdy `<profile>` to przełącznik **trójstanowy**. Pierwsze kliknięcie go włącza
(`-Pid`); drugie go wyłącza, nawet jeśli Maven aktywowałby go sam
(`-P!id`); trzecie zostawia go tak, jak mówi pom. Wiersz profilu podaje, dlaczego Maven
aktywowałby go bez `-P`: *aktywny, chyba że aktywny jest inny profil*
(`activeByDefault`) albo warunek z jego `<activation>` (`jdk [17,)`, `os linux`,
`property env.CI`, `file exists src/main/native`). Profil, który Twój
`~/.m2/settings.xml` wymienia w `<activeProfiles>`, jest pokazany jako zaznaczony i
zablokowany: jest włączony niezależnie od wiersza poleceń. Drzewo i
okienko *Pokaż akcje* dzielą jeden zestaw zaznaczonych profili na katalog główny budowania, a
każde zadanie tego katalogu je przekazuje.

## Projekty poniżej katalogu głównego

Projekt, którego pliki budowania leżą jeden lub dwa foldery poniżej katalogu głównego (podfolder
`java/`, repozytorium z kilkoma małymi buildami), wyświetla je w sekcji
**Projekty** na górze drzewa. Wybranie jednego czyni go katalogiem głównym
budowania, dopóki nie przełączysz się na plik innego; bieżący jest oznaczony
*(bieżący)*. Wykrywanie nigdy nie wychodzi ponad otwarty folder, więc projekt
otwarty wewnątrz modułu nigdy nie buduje pom nad nim.

## Każdy cel, jaki oferuje wtyczka

Dosłowne odczytanie `pom.xml` może pokazać tylko cel zapisany wewnątrz jawnego
`<execution>`. Wtyczka zadeklarowana do **bezpośredniego wywołania**, taka jak
javafx-maven-plugin, spring-boot-maven-plugin czy exec-maven-plugin, ma tylko
`<configuration>` i żadnych wykonań, więc takie odczytanie nie daje jej wiersza, a
`javafx:run` byłby dostępny tylko przez wpisanie go w *Uruchom własne…*.

Dlatego każda wtyczka dostaje **zwiniętą sekcję z każdym celem, jaki oferuje**,
odczytanym z własnego deskryptora wtyczki, z opisem każdego celu (bez
znaczników Javadoc) jako podpowiedzią. Ponieważ cele pochodzą z
deskryptora, a nie z wbudowanej tabeli znanych celów, sekcja
obejmuje dowolne wtyczki z Twojego pom. Podpowiedź grupy podaje odczytaną
wersję; gdy pom nie przypina wersji, którą Editora potrafi odczytać, podaje, że cele
pochodzą z najnowszej zainstalowanej wersji, a build może uruchomić inną.

Płaska sekcja *Wtyczki* i te grupy na wtyczkę celowo się pokrywają i
odpowiadają na różne pytania: płaska mówi, *co uruchamia ten build* (z
fazą i id wykonania w podpowiedzi), a grupa, *co ta wtyczka może uruchomić*.

Czyta ona **tylko Twoje repozytorium lokalne, nigdy sieci**, więc otwarcie projektu
nigdy niczego nie pobiera, a wtyczka, której nie pobrałeś, nic
nie wnosi. Wyniki są buforowane, bo wykrywanie działa od nowa przy każdym zapisie i przełączeniu
karty. Cel wtyczki zadeklarowanej tylko wewnątrz profilu nie jest
wyświetlany, nawet gdy ten profil jest zaznaczony.

## Budowanie modułu z katalogu głównego reaktora

W projekcie wielomodułowym okno narzędzi Maven modułu zaczyna się od sekcji
**Reactor** z jednym przełącznikiem, *Buduj z \<root\> (-pl \<module\> -am)*.
Gdy jest włączony, każde zadanie uruchamia się z katalogu głównego reaktora jako
`mvn -f <root>/pom.xml -pl <module> -am <task>`, więc `compile` lub `test` w
module zależnym od modułu siostrzanego buduje też ten moduł, zamiast kończyć się błędem
"Could not find artifact", dopóki moduł siostrzany nie zostanie zainstalowany. Przełącznik jest dostępny tylko wtedy, gdy główny pom
wymienia moduł, a katalog główny leży w otwartym projekcie; projekt najwyższego poziomu
nie ma sekcji Reactor.

## Uruchom własne… i Uruchom ostatnie ponownie

**Uruchom własne…** (`maven.runCustom`) przyjmuje dowolny ciąg celów. Pytanie
zaczyna się od ostatniego uruchomionego ciągu, cudzysłowy grupują argument (`"a b"` to
jeden), i podaje, których zaznaczonych przełączników (profile, przełącznik reaktora)
*nie* doda, więc wpisujesz je, gdy ich chcesz. Każdy projekt prowadzi
**historię** uruchomionych ciągów, pokazaną jako wiersze **Ostatnie** na górze
okienka *Pokaż akcje*. **Uruchom ostatnie ponownie** (`maven.rerunLast`) powtarza ostatnie
wywołanie z tym samym katalogiem głównym, zadaniem i przełącznikami, a wiersz stanu podaje
folder, w którym działa, gdy nie jest to folder aktywnego pliku.

## Menu Budowanie i klawisze

Podmenu **Uruchom ▸ Budowanie** zawiera *Pokaż akcje*, *Uruchom własne cele…*,
*Uruchom ostatnie ponownie*, *Zatrzymaj* i *Odśwież pom.xml*, a potem okna narzędzi Maven i Wyjście,
więc są dostępne z menu, a także z paska okien narzędzi i
palety.
**Uruchom ostatnie ponownie** nie ma domyślnego klawisza w żadnej mapie klawiszy. Mapa klawiszy IntelliJ wiąże
okno Wyjście z `Alt+Shift+B` (`⌥⇧B`), tak jak IntelliJ IDEA; pozostałe
mapy klawiszy domyślnie nic nie wiążą, a każde polecenie `maven.*` można powiązać
w [Mapach klawiszy](/docs/keymaps).

## Konsola Wyjście

Karta Maven konsoli Wyjście koloruje wiersze `[ERROR]`, `[WARNING]`,
`BUILD SUCCESS` i `BUILD FAILURE` w każdym motywie edytora (a na każdej karcie
znacznik czasu, poziom, wątek, logger, wyjątki i ramki stosu wiersza dziennika), a
lokalizacja kompilatora taka jak `App.java:[5,18]` jest odnośnikiem, który otwiera plik w tym wierszu
i kolumnie, tak jak wcześniej wiersze śladu stosu. Jej nagłówek ma cztery kontrolki
obok Zatrzymaj i Wyczyść:

- **Znajdź** (lupa lub skrót Znajdź edytora, gdy konsola ma
  fokus) otwiera pasek wyszukiwania nad wyjściem. Każde dopasowanie jest wyróżnione, dopóki
  pasek jest otwarty, bieżące mocniej, a wyjście, które w tym czasie nadchodzi,
  też jest wyróżniane i liczone.
- **Filtruj** (lejek lub *Wyjście: Filtruj*, `buildOutput.filter`) pokazuje tylko
  wiersze danego poziomu i wyższych albo pasujące do wzorca, tak jak
  [przeglądarka dzienników](/docs/log-viewer) filtruje dziennik. Ślad stosu zostaje ze swoim
  wierszem ERROR, a nowe wyjście jest filtrowane, gdy nadchodzi.
- **Poprzednie uruchomienie** przechowuje uruchomienie sprzed obecnego pod przełącznikiem, więc błąd
  można porównać z poprzednim buildem bez ponownego uruchamiania; Wyczyść je usuwa.
  Przyciski nagłówka są też poleceniami: *Wyjście: Wyczyść wyjście*
  (`buildOutput.clear`), *Wyjście: Pokaż poprzednie uruchomienie* (`buildOutput.previousRun`)
  i *Wyjście: Zatrzymaj zadanie wyjścia* (`buildOutput.stop`).
- **Zapisz wyjście…** zapisuje konsolę do pliku (proponowany jest
  `maven-output.txt`).
- **Zatrzymaj** kończy budowanie, a nagłówek konsoli, pasek stanu i Wyniki
  testów pokazują wtedy **Zatrzymano**, a nie kod wyjścia czy „Uruchomienie nie powiodło się”.

Uruchomienie zadania, gdy działa inne, pyta **Zatrzymaj i uruchom**: nowe zadanie startuje,
gdy zatrzymany build się zakończy. Konsola przechowuje najnowsze 200 000
znaków i informuje na górze, gdy usunęła starsze wyjście.

## Podmenu Maven

Podmenu **Maven** pojawia się wszędzie tam, gdzie masz pod ręką pom: na `pom.xml` w
menu kontekstowym edytora oraz na folderze lub wierszu `pom.xml` w drzewie
Projekt. Zawiera **Zaktualizuj wersje zależności i wtyczek…**, **Pokaż akcje** i **Uruchom własne cele…**, a
każda pozycja działa na pom, na którym je otwarto: kliknij prawym przyciskiem `moduleB/pom.xml` (lub jego
folder), a odczytają, wyświetlą i uruchomią ten moduł, a nie ten, w którym jest aktywna karta
edytora. Gdy ten folder nie jest folderem aktywnej karty, wiersz stanu go podaje.
*Uruchom ostatnie ponownie* i *Zatrzymaj* dotyczą całego okna, więc nie ma ich w podmenu;
paleta i okno narzędzi je zachowują. W podmenu pozycje tracą
prefiks „Maven:”, bo podmenu już to mówi.

Jeden konstruktor obsługuje wszystkie trzy miejsca, więc zawsze oferują te same akcje.
Nie oferuje niczego, gdy Maven jest wyłączony, gdy nad folderem nie ma pom, ani
na pliku, który sam nie jest `pom.xml`.

## Nowy projekt Maven

**Maven: Nowy projekt Maven…** (`maven.newProject`) tworzy projekt z
archetypu i otwiera go w osobnym oknie. Jest w menu Plik (**Nowy projekt ▸
Nowy projekt Maven…**), w podmenu **Nowy ▸** drzewa Projekt na folderze i w palecie, gdzie
**Maven: Nowy projekt Maven w folderze…** (`maven.newProjectHere`) najpierw pyta o folder
nadrzędny. Uruchamia Twój własny Maven (nadpisanie polecenia, w przeciwnym razie `mvn` z Twojego
`PATH`), nigdy wrapper znaleziony w folderze docelowym, i informuje o tym przed
otwarciem kreatora, gdy go brak. Ten Maven działa na **Domyślnym JDK** wybranym
w Narzędziach budowania, a podczas generowania okno Wyjście otwiera się na karcie **Nowy
projekt**, a na pasku stanu widać zadanie w tle.

Wybór archetypu zaczyna się od **wyselekcjonowanej listy ośmiu**, które generują się i
budują na aktualnym JDK: `maven-archetype-quickstart`, `-webapp`,
`-simple`, `-site` i `-plugin` (1.5) od Apache, `javafx-archetype-simple` i
`javafx-archetype-fxml` od OpenJFX oraz `camel-archetype-java` od Apache Camel. Pod nimi
**Własny archetyp…** przyjmuje `groupId:artifactId:version`, a **Wczytaj pełny
katalog…** pobiera katalog Maven Central. Ten plik ma około 18 MB i wymienia
każdą opublikowaną wersję każdego archetypu; Editora przetwarza go strumieniowo na jeden wiersz na
archetyp w jego najnowszej wersji (około 3800 wierszy) i buforuje wynik w
`~/.editora/cache/archetype-catalog.json` na jeden dzień, po którym następne wczytanie
pyta Central, czy plik się zmienił, zanim pobierze go ponownie. Nieudane pobranie
wraca do zbuforowanych wierszy albo do wyselekcjonowanej listy, z pokazanym
błędem. Każdy wiersz ma postać `groupId:artifactId:version — description`, wpisywanie
filtruje po obu częściach, a gdy katalog wymienia wyselekcjonowany archetyp, wygrywa
przypięta wersja z listy. Wyselekcjonowany archetyp uruchamia się od razu; ten, który wpisałeś lub wczytałeś, to
kod zewnętrzny, więc kreator pyta, zanim Maven go pobierze i uruchomi.
Pytanie podaje repozytorium archetypu; **Generuj** zezwala raz,
**Zaufaj i generuj** pomija też pytanie dla tego archetypu do zamknięcia
Editory, a **Anuluj** wraca do formularza z zachowanymi polami.
**Maven: Ustaw adres URL katalogu archetypów…** (`maven.setArchetypeCatalogUrl`) kieruje
*Wczytaj pełny katalog…* gdzie indziej (tylko `https`).

Formularz przyjmuje następnie nazwę, lokalizację i współrzędne. Pakiet jest
wyprowadzany z id grupy i artefaktu małymi literami, tak jak robi to IntelliJ
(`my-app` staje się `my_app`). Wiersz stanu pod formularzem podaje, które pole
wciąż blokuje **Utwórz**, a gdy formularz jest kompletny, mówi *Zostanie utworzony
\<folder\>*, z lokalizacją względną lub `~` rozwiązaną do folderu, który oznacza.
Folder może istnieć, jeśli jest pusty; folder z plikami jest odrzucany.
Zwinięta sekcja **Zaawansowane** przyjmuje `<url>` projektu, wydanie Javy
(dla archetypu quickstart jest przekazywane jako własne
`javaCompilerVersion` archetypu) i opcję **Zaktualizuj zależności i wtyczki do najnowszych
wersji** opisaną niżej. Gdy archetyp jest już w Twoim repozytorium
lokalnym, sekcja **Właściwości archetypu** wyświetla właściwości, które
archetyp deklaruje (na przykład wersję JavaFX lub JUnit), z ich wartościami domyślnymi;
wartość pozostawiona pusta zachowuje to, co zapisuje archetyp.

Wygenerowany `pom.xml` otwiera się w oknie nowego projektu, a projekt
dostaje konfigurację uruchomienia dla swojej klasy głównej, której
[krok przed startem](/docs/run-debug#a-step-before-the-launch) to
`maven:compile`, a katalog roboczy jest pusty (katalog główny projektu), więc
pierwsze uruchomienie buduje przed startem. Archetyp JavaFX nie dostaje konfiguracji
uruchomienia, bo jego klasy głównej nie da się uruchomić jako zwykłego programu
z classpath; wiersz stanu mówi, by uruchomić go przez `javafx:run`. Projekt wygenerowany
wewnątrz otwartego agregatora jest dodawany do `<modules>` tego agregatora i pozostaje
jego modułem, zamiast otwierać się jako drugi projekt.

## Aktualizacja wersji w istniejącym projekcie

**`maven.updateVersions`** sprawdza zależności i wtyczki najbliższego `pom.xml`
w Maven Central i **pokazuje, co by się zmieniło, zanim cokolwiek
zapisze**. Zapytania działają równolegle jako zadanie w tle; zatrzymują się przy
pierwszym błędzie połączenia (*Nie można połączyć się z Maven Central*), a
ponowne uruchomienie polecenia w trakcie sprawdzania anuluje pierwsze. Okno
dialogowe wyświetla **pole wyboru dla każdego wiersza**, bieżąca → najnowsza, pogrupowane w
**Zależności**, **Importy BOM**, **Wtyczki**, **Nadrzędny** i **Właściwości**;
skok pierwszej liczby (JUnit 5 → 6) ma znacznik **główna**, a import
BOM ma własną grupę, bo jego podbicie zmienia wersje wszystkiego, czym zarządza.
Odznacz wiersze, których nie chcesz, albo odrzuć całe okno. Nic nie jest
zapisywane, dopóki nie zaakceptujesz.

Aktualizacja jest stosowana **przez otwarty bufor jako jedna edycja**, więc jedno
`C-z` cofa całość, a bufor pozostaje zmieniony, abyś go zapisał.
Tylko pom, który nie jest otwarty, jest zapisywany na dysk.

Ma trzy ograniczenia:

- Znacznik `<release>` Maven Central **nie jest zaufany**. Oznacza „najnowszą
  opublikowaną wersję niebędącą snapshotem”, co dla `maven-surefire-plugin` przez lata było wersją
  milestone; zamiast tego filtrowana jest pod kątem stabilności pełna lista wersji.
- Wersja **nigdy nie jest cofana**, co zrobiłoby z celowo przypiętym pom
  niezabezpieczone ustawianie najnowszej. Wersje są porządkowane według własnych
  reguł Maven (port jego `ComparableVersion`), nie jako semver, więc liczba wygrywa z
  kwalifikatorem, a `guava 33.0.0-jre` nigdy nie jest „aktualizowana” do `r09`; kandydat, którego
  pierwsza liczba jest mniejsza niż bieżąca, też nigdy nie jest proponowany.
- **Wersja sterowana właściwością** (`${junit.version}`) nigdy nie jest przepisywana w
  miejscu, podobnie jak zakres (`[2.0,3.0)`) czy `LATEST` / `RELEASE`. Gdy
  właściwość jest zadeklarowana w tym pom i używana **tylko w elementach
  `<version>`**, okno proponuje samą właściwość w grupie **Właściwości**, więc
  nowoczesny sposób przypinania jest obsłużony. Właściwość używana też gdzie indziej (w
  konfiguracji wtyczki, w filtrze zasobów) zostaje nietknięta, podobnie jak nazwa, której
  własne `<properties>` pom nie deklarują, taka jak `${project.version}`.

Stopka okna liczy, czego nie sprawdzono i dlaczego: *Nie sprawdzono 3 wersji:
2 zależne od właściwości, 1 dziedziczona*. Zależność lub wtyczka bez
własnej `<version>` jest *dziedziczona*: jej wersja pochodzi z rodzica lub
BOM, a zapisanie jej zmieniłoby sposób jej rozwiązywania. W module okno
proponuje **wersję rodzica** jako wiersz oraz przycisk **Sprawdź nadrzędny pom.xml**,
który uruchamia to samo sprawdzenie na rodzicu znalezionym przez `<relativePath>`.
Pom, który niczego sam nie przypina, informuje o tym tymi samymi dwiema liczbami. Każdy
artefakt jest rozwiązywany niezależnie, więc jedna współrzędna, której brak w Central,
zostawia tę wersję w spokoju, zamiast psuć resztę.

Ta sama opcja jest dostępna od razu przy
[generowaniu nowego projektu](#new-maven-project): opcja kreatora **Zaktualizuj
zależności i wtyczki do najnowszych wersji** rozwiązuje jedne i drugie tą
samą ścieżką Maven Central i tym samym filtrem stabilności, więc zupełnie nowy projekt nigdy nie
startuje na wersji milestone czy beta, a pasek stanu podaje obie liczby (*Zaktualizowano
wersje: 3 zależności, 2 wtyczki*).
