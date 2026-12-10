---
title: Spring Boot
description: "Uzupełnianie, podpowiedzi i kontrole dla application.properties i application.yml projektu Spring Boot oraz jego beanów i mapowań żądań w plikach Java, od własnego serwera języka Springa."
source: f6dbe4fcd349
---

W projekcie Spring Boot pliki `application.properties` i `application.yml`
znają klucze konfiguracji Spring Boot, a pliki Java znają beany i mapowania
żądań projektu. Dostajesz uzupełnianie podczas wpisywania klucza, typ klucza,
wartość domyślną i opis w podpowiedzi po najechaniu oraz raport o błędnych
kluczach i wartościach. Pomoc pochodzi od serwera języka Spring Boot ze Spring
Tools, tego samego serwera, którego używają VS Code i Eclipse. Odczytuje on
metadane konfiguracji każdej biblioteki ze ścieżki klas projektu, więc zna także
klucze tej biblioteki.

Reszta projektu Spring Boot to Java, Maven i Gradle: zobacz [Java](/docs/java)
w sprawie serwera języka, uruchamiania i debugowania (*Debuguj przez narzędzie budowania* uruchamia
`spring-boot:run` lub `bootRun`), a w sprawie buildu [Maven](/docs/maven) i
[Narzędzia budowania](/docs/build-tools).

## Tworzenie projektu Spring Boot

**Plik → Nowy projekt → Nowy projekt Spring Boot…** (albo **Spring Boot: Nowy
projekt…** w palecie poleceń, albo **Nowy → Projekt Spring Boot…** na folderze
w drzewie projektu) tworzy nowy projekt za pomocą
[Spring Initializr](https://start.spring.io), usługi stojącej za własnym
generatorem projektów Springa. Formularz pyta o:

- nazwę projektu, folder, w którym ma się znaleźć, jego grupę i pakiet
  (wypełniany na podstawie grupy i nazwy, dopóki go nie zmienisz). Folder
  początkowo leży obok projektu okna, a nie w nim; folder wewnątrz projektu
  jest dozwolony, a formularz o tym informuje;
- build (Maven albo Gradle z DSL Groovy lub Kotlin), język, wersję Spring Boot,
  wersję Javy, sposób pakowania (jar lub war) i format konfiguracji
  (`.properties` lub YAML), każde początkowo ustawione na to, co proponuje
  start.spring.io;
- startery pogrupowane według kategorii, każdy z opisem: pisz, aby
  wyszukiwać je po nazwie, identyfikatorze, grupie lub opisie. <kbd>Enter</kbd> w
  polu wyszukiwania wybiera pierwsze dopasowanie (jest wyróżnione), a <kbd>Down</kbd> przenosi
  do listy, gdzie <kbd>Space</kbd> lub <kbd>Enter</kbd> wybiera wiersz.
  Wybrane pozycje widać jako żetony nad listą: kliknij × na żetonie lub naciśnij
  na nim <kbd>Enter</kbd>, aby go usunąć. Starter, który nie działa z
  wybraną wersją Spring Boot, nie jest wyświetlany, a wybrany starter jest usuwany, gdy
  zmienisz wersję na taką, której nie obsługuje: formularz podaje, co
  usunął.

**Utwórz** (lub <kbd>Ctrl</kbd>+<kbd>Enter</kbd>, <kbd>Cmd</kbd>+<kbd>Enter</kbd>
w macOS) pobiera projekt ze start.spring.io, rozpakowuje go do
folderu i otwiera w osobnym oknie. Formularz pozostaje otwarty podczas pobierania;
jeśli się ono nie powiedzie, przyczyna pojawia się w formularzu, a wszystkie Twoje wybory nadal
tam są, by spróbować ponownie. Projekt Java otwiera się na swojej klasie
aplikacji, z konfiguracją uruchomienia **Spring Boot**, która najpierw buduje projekt
jego własnym wrapperem Maven lub Gradle. Projekt Kotlin lub Groovy otwiera się na swoim
pliku budowania, bez konfiguracji uruchomienia, a pasek stanu podaje, jak go uruchomić:
przez **Debuguj przez narzędzie budowania** (`spring-boot:run` lub `bootRun`). **Utwórz** pozostaje wyłączone, dopóki folder
coś zawiera, i nigdy nie zastępuje pliku ani folderu, który pojawi się w nim w
międzyczasie.

Twoje wybory są wysyłane do start.spring.io, który tworzy projekt; formularz
o tym informuje. Bez połączenia ze start.spring.io polecenie informuje, że nie może
się z nim połączyć, i niczego nie otwiera. Aby zamiast tego utworzyć projekt z archetypu Maven, użyj
**Plik → Nowy projekt → Nowy projekt Maven…** (zobacz [Maven](/docs/maven)).

### Dodawanie starterów do projektu

**Spring Boot: Dodaj startery…** w palecie poleceń (lub **Dodaj startery…** w
oknie narzędzi Spring Boot) dodaje startery do projektu, w którym jesteś, podobnie jak
*Edit Starters* w IntelliJ IDEA:

1. Znajduje plik `pom.xml`, `build.gradle` lub `build.gradle.kts` projektu (najbliższy
   powyżej aktywnego pliku, w projekcie używającym Spring Boot) i
   otwiera go.
2. Prosi Spring Initializr o startery dla wersji Spring Boot projektu,
   odczytanej z buildu: wersji `spring-boot-starter-parent` lub
   `spring-boot-dependencies` w pomie albo wersji wtyczki
   `org.springframework.boot` w buildzie Gradle. Gdy plik
   budowania jej nie podaje, wersja pochodzi z tego, co build
   dziedziczy: z nadrzędnych pomów modułu (i ich właściwości) albo z buildu głównego
   podprojektu Gradle, z `pluginManagement` w `settings.gradle`,
   z katalogu wersji (`gradle/libs.versions.toml`) lub z `gradle.properties`.
   Formularz podaje plik, z którego ją odczytano. Gdy nic jej nie podaje (firmowy
   nadrzędny pom z repozytorium), Editora pyta Cię o wersję, zamiast
   użyć najnowszej z Initializr, której startery mogą nie istnieć w wersji Spring Boot
   Twojego buildu.
3. Okno wyboru jest takie samo jak w Nowy projekt Spring Boot: startery pogrupowane według kategorii z
   opisami, wyszukiwanie, w którym **Enter** wybiera wyróżnione dopasowanie, a
   **Down** przechodzi do listy, oraz Twoje wybory wyświetlane jako żetony. Startery, które
   build już ma, łącznie z tymi, które build Gradle podaje przez swój katalog
   wersji (`libs.spring.boot.starter.web`), są zaznaczone i oznaczone *w
   buildzie*. Wybierz te do dodania i kliknij **Przejrzyj zmiany**.
4. Zmiana otwiera się jako diff: każdy starter zapisany tak, jak zapisuje go Initializr
   (zakres, `optional` dla procesora adnotacji takiego jak Lombok,
   wersja, gdy Spring Boot nią nie zarządza), z potrzebnym BOM (import
   `dependencyManagement` w pomie, `mavenBom` w Gradle albo zależność
   `platform`, gdy build nie stosuje wtyczki
   dependency-management Springa) i repozytorium, w którym jest opublikowany. Procesor
   adnotacji trafia też do `annotationProcessorPaths` poma,
   ponieważ JDK 23 nie uruchamia procesora, który jest tylko na ścieżce klas: jest dodawany do
   ścieżek, które pom już ma, a w pomie bez nich do `maven-compiler-plugin`
   tak, jak zapisuje go Initializr, razem z procesorami znanymi Initializr, które
   build już ma (przy ustawionych ścieżkach Maven uruchamia tylko wymienione
   tam procesory; diff o tym informuje). Reszta buildu pozostaje taka, jak ją napisałeś.
5. Zaakceptuj ją, a zmiana trafi do karty pliku budowania jako jedna edycja, którą
   można cofnąć; zapisz plik, aby ją zachować. Jeśli plik zmienił się w czasie, gdy go przeglądałeś,
   nic nie zostaje dodane.

Initializr zna tylko wersje Spring Boot, które oferuje nowym projektom (4.0
i nowsze w start.spring.io w chwili pisania). W przypadku starszego projektu,
na przykład na Spring Boot 3, karta podaje, które wersje obsługuje ten Initializr
i co możesz zrobić: dodać startery ręcznie, przenieść build na
wersję, którą obsługuje, lub użyć Initializr, który nadal obsługuje Twoją (**Spring
Boot: Ustaw adres URL Initializr…**).

### Własny Initializr Twojej firmy

Jeśli Twoja firma prowadzi własny Spring Initializr z własnymi starterami i
ustawieniami domyślnymi, ustaw jego adres w **Ustawienia → Narzędzia budowania → Maven → Adres URL
Spring Initializr** (lub uruchom **Spring Boot: Ustaw adres URL Initializr…** w palecie
poleceń), na przykład `https://start.example.com`. Następne Nowy projekt Spring
Boot odczytuje wtedy ten Initializr, tworzy z nim projekt i podaje go
w formularzu i na pasku stanu. Wyczyść pole, aby wrócić do
start.spring.io.

Adres musi używać `https` albo `http` do tego komputera (`http://localhost:8080`,
dla Initializr, który uruchamiasz sam), ponieważ wysyłany przez niego projekt jest otwierany, a
jego wrapper buildu uruchamiany. Inny adres nie jest używany: pole w Ustawieniach robi się czerwone
i podaje przyczynę, a polecenie informuje o tym na pasku stanu. To, co oferuje Initializr,
jest odczytywane ponownie po godzinie, więc wersja, którą on wycofa, przestaje być oferowana
bez ponownego uruchamiania. Z tego samego powodu import ustawień zostawia
Twój obecny adres, a agent AI połączony przez MCP nie może go zmienić.

## Które pliki

Plik trafia do serwera Spring Boot, gdy spełnione są oba warunki:

- Ma nazwę ze Spring Boot: `application.properties`, `application.yml` lub
  `application.yaml`, plik profilu `application-<profile>.properties` lub
  `.yml` albo plik `bootstrap` w tych samych formach.
- Należy do projektu Spring Boot: plik `pom.xml`, `build.gradle` lub
  `build.gradle.kts` w jego folderze lub folderze powyżej (aż do
  katalogu głównego repozytorium) używa Spring Boot jako rodzica, BOM, startera lub swojej
  wtyczki Gradle. Liczy się moduł, którego rodzic Spring Boot jest zadeklarowany w buildzie
  powyżej, i tak samo build Gradle, który bierze Spring Boot z
  katalogu wersji (`alias(libs.plugins.spring.boot)` lub
  `libs.spring.boot.starter.web` z `gradle/libs.versions.toml`).

Plik o tej samej nazwie w projekcie Quarkus, Micronaut lub zwykłym projekcie Java zostaje
tam, gdzie był: `.properties` tylko z podświetlaniem, `.yml` na serwerze YAML.
Tak samo plik Spring Boot, gdy serwer Spring Boot nie jest zainstalowany lub jest
wyłączony.

Plik zachowuje własne podświetlanie, zwijanie i Strukturę. Zmienia się tylko jego serwer
języka: plik `.yml` Spring Boot jest obsługiwany przez serwer Spring Boot
zamiast serwera YAML, tak jak w VS Code.

## Instalowanie serwera

Serwer to pojedynczy program Java o rozmiarze około 98 MB, pobierany ze Springowego
`cdn.spring.io` i sprawdzany względem skrótu, którego oczekuje Editora. Zainstaluj go z
banera w pierwszym otwartym pliku konfiguracji Spring Boot, z jego
karty w Ustawienia → LSP (**Spring Boot**) lub poleceniem **Instalacja: Serwer języka…**.
Do czasu instalacji nie ma polecenia. Instalator ustawia je na
`java … -jar` z pobranym plikiem jar. Editora uruchamia go na JDK wybranym dla
Maven, Gradle i Uruchom, który musi być w wersji Java 21 lub nowszej.

Serwer uruchamia się, gdy otworzysz pierwszy plik konfiguracji Spring Boot lub plik Java
projektu, nie wcześniej. Trwa to kilka sekund, a podczas działania zajmuje około pół gigabajta
pamięci. Projekt, który nie jest projektem Spring Boot, nigdy go nie uruchamia.
[Doctor](/docs/doctor) oczekuje serwera, gdy otwarty jest plik konfiguracji
Spring Boot.

## Co robi

- **Uzupełnianie** kluczy (wpisz `server.`, aby zobaczyć każdy klucz pod nim), a w YAML
  także następnego poziomu klucza.
- **Podpowiedź po najechaniu** na klucz: jego typ, wartość domyślna i opis.
- **Kontrole** zgłaszane podczas pisania:
  - klucz, którego nie definiuje żadna biblioteka ze ścieżki klas, z najbliższym istniejącym kluczem,
    jeśli taki jest (*Did you mean `server.port`?*);
  - wartość niewłaściwego typu (`server.port=eighty`);
  - ten sam klucz ustawiony dwukrotnie w jednym pliku;
  - YAML, który nie ma kształtu, jaki powinna mieć wartość klucza.

Zależności projektu muszą być pobrane, aby serwer znał ich
klucze: zbuduj projekt raz lub pozwól serwerowi rozwiązać je przy starcie.
Klucz pochodzący z Twojej własnej klasy `@ConfigurationProperties` jest znany, gdy
projekt zostanie skompilowany z procesorem konfiguracji Spring Boot.

## W plikach Java

Pliki `.java` projektu Spring Boot zachowują jdtls jako serwer języka (zobacz
[Java](/docs/java)), a serwer Spring Boot obsługuje je także, obok niego:

- **Uzupełnianie kluczy konfiguracji** wewnątrz `@Value("${…}")`: wpisz
  `@Value("${server.`, aby zobaczyć każdy klucz pod `server.`.
- **Beany i mapowania żądań w Przejdź do symbolu w obszarze roboczym**: wyszukaj `@/`,
  aby wyświetlić każde mapowanie żądania (`@/orders -- GET`), i `@+`, aby wyświetlić każdy
  bean, każdy z jego stereotypem (`@RestController`, `@Service`, …). Wybranie
  jednego otwiera jego deklarację.
- **Własne kontrole Spring Boot** kodu Java, gdy jakieś zgłasza, pojawiają się obok
  kontroli jdtls w edytorze i w Problemach.
- **Podpowiedź po najechaniu**: to, co serwer Spring Boot mówi o symbolu, następuje po tym, co mówi
  jdtls, pod linią.
- **Znaczniki na marginesie**: zielony listek obok deklaracji każdego beana (klasy
  `@Service`, `@Component`, `@Configuration`… lub metody `@Bean`) oraz
  niebieski globus obok każdego mapowania żądania. Najedź na znacznik, aby zobaczyć, czym jest. Kliknij
  listek, aby wybrać, gdzie bean jest wstrzykiwany lub co wstrzykuje, i tam przejść;
  kliknij globus, aby dodać żądanie dla mapowania do
  [Klienta HTTP](/docs/http-client). Znaczniki pochodzą z indeksu serwera Spring Boot,
  więc pojawiają się, gdy serwer działa dla projektu, i nadążają za
  nim, gdy zapisujesz. Znacznik wtyczki w tym samym wierszu jest wyświetlany zamiast nich.
- **Bez „0 references” w punktach wejścia Springa**: Spring sam wywołuje metody
  `main`, metody mapowania żądań, `@Bean`, `@EventListener` i
  `@Scheduled` aplikacji oraz jej klasy stereotypów, więc
  „0 references” od jdtls nad nimi jest ukryte. Licznik powyżej zera nadal jest wyświetlany.

Wszystko inne (przejście do definicji, odwołania, zmiana nazwy, szybkie poprawki, formatowanie,
konspekt Struktury) pozostaje wyłącznie po stronie jdtls. Na odpowiedź serwera Spring Boot na
uzupełnianie czeka się najwyżej chwilę: wolna odpowiedź nigdy nie wstrzymuje
pozycji jdtls.

## Aktualizacja do najnowszej poprawki

Gdy w pliku `pom.xml` projektu Maven ukaże się nowsze wydanie poprawkowe wersji
Spring Boot projektu (na przykład 3.5.3 → 3.5.16), serwer Spring Boot informuje
o tym w wierszu `<version>` rodzica: **Zaktualizuj Spring Boot do 3.5.16…**.

Kliknij to, a serwer wyliczy zmianę: każda wersja
`org.springframework.boot` w pomie, ta rodzica i wszystkie, które wpisałeś
sam, zostaje przeniesiona na to wydanie (serwer używa OpenRewrite, tak jak Spring Tools w
VS Code i Eclipse). Zmiana otwiera się w karcie jako diff poma, z
linkiem do informacji o wydaniu:

- **Akceptuj** stosuje ją do otwartego `pom.xml` jako jeden krok, który można cofnąć. Zapisz
  pom, aby build jej użył.
- **Edytuj** pozwala najpierw zmienić proponowany tekst; **Akceptuj** stosuje wtedy
  Twój.
- **Odrzuć** lub zamknięcie karty niczego nie zmienia.

Propozycja pochodzi od serwera Spring Boot. Gdy zainstalowany jest serwer języka XML
(lemminx), serwer Spring Boot działa na pomie obok niego; bez niego serwer Spring Boot
obsługuje pom sam, więc propozycja nadal się pojawia.

Nic nie jest stosowane bez tego przeglądu. Propozycja podąża za tekstem poma: gdy
podaje on już najnowszą poprawkę, wiersz niczego nie pokazuje. Oferowane są tylko wydania
poprawkowe (nowa wersja minor lub major wymaga więcej niż zmiany wersji), i
tylko dla projektów Maven; w przypadku innych wersji **Maven: Zaktualizuj wersje zależności
i wtyczek…** wyświetla, co jest nowsze.

## Uruchamianie aplikacji Spring Boot

Konfiguracja uruchomienia **Aplikacja Spring Boot** uruchamia metodę `main` aplikacji Spring Boot
tak samo jak konfiguracja klasy głównej Java: Uruchom, Debuguj, selektor na
pasku narzędzi, kroki przed uruchomieniem i wdrożenia działają tak samo. Dane
na żywo (poniżej) są dostępne przy Uruchom i Uruchom ponownie; aplikacja uruchomiona przez Debuguj działa z tymi samymi
opcjami, ale nie jest połączona. Konfiguracja dodaje pod polem **Klasa główna**:

- **Profile**: profile do aktywowania, na przykład `dev, local`. Są przekazywane
  jako `--spring.profiles.active=dev,local`, przed argumentami programu. Własne
  `--spring.profiles.active=…` w argumentach programu dodaje swoje
  profile do tych: Spring Boot łączy oba. Puste pole uruchamia profil
  domyślny. **Przeglądaj…** wyświetla profile, dla których projekt ma pliki
  (`application-<profile>.properties`, `.yml` lub `.yaml`): wybierz jeden, aby go dodać,
  albo wybierz go ponownie, aby go usunąć.
- **Dane na żywo** (włączone, dopóki tego nie wyczyścisz): aplikacja startuje z włączonym JMX, a
  jej punkty końcowe actuatora można odczytywać przez JMX (nie przez HTTP), pod nazwą jej
  projektu. To pozwala serwerowi Spring Boot odczytywać beany, mapowania i
  środowisko działającej aplikacji. Każda z tych opcji, którą ustawisz sam w polu **Argumenty
  VM**, zostaje zachowana tak, jak ją ustawiłeś. Po wyczyszczeniu aplikacja działa bez żadnej z nich
  i nie jest połączona.

Gdy projekt Spring Boot otwiera się bez żadnych konfiguracji uruchomienia, Editora
tworzy jedną dla jego klasy `@SpringBootApplication` (w projekcie lub w
module o jeden lub dwa foldery niżej) i informuje o tym na pasku stanu. Robi to
raz na projekt: usuń ją, a nie zostanie utworzona ponownie. Projekt, który udostępnia
swoje konfiguracje w `.editora/run-configurations.json`, nie dostaje żadnej.

**Uruchamianie: Zapisz konfigurację uruchomienia…** (`run.saveConfig`) na klasie z adnotacją
`@SpringBootApplication` tworzy konfigurację aplikacji Spring Boot. W oknie
Konfiguracje uruchomienia projektu Spring Boot **Dodaj** także ją tworzy.

Dane na żywo wymagają actuatora (`spring-boot-starter-actuator`) w buildzie
projektu. Bez niego aplikacja działa normalnie, a karta Działająca aplikacja informuje o tym
od razu, z przyciskiem **Dodaj actuator**: dodaje on starter do pliku `pom.xml` projektu
(lub do bloku `dependencies` najwyższego poziomu jego buildu Gradle) w edytorze,
jako zmianę, którą można cofnąć. Zapisz plik i uruchom aplikację ponownie. Build Gradle
bez takiego bloku dostaje zamiast tego wiersz do dodania.

### Dane na żywo działającej aplikacji

Gdy działa aplikacja z konfiguracji uruchomienia aplikacji Spring Boot, karta
**Działająca aplikacja** okna narzędzi Spring Boot pokazuje, co aplikacja mówi o sobie:

- **Mapowania żądań**: każde mapowanie z metodami jako plakietkami, tak jak na
  karcie Struktura, oraz metoda, która je obsługuje, najpierw własne mapowania aplikacji, potem Springa (takie jak `/error`), a potem
  actuatora. **Enter** lub dwukrotne kliknięcie otwiera źródło metody obsługującej (przez
  wiersz tego samego mapowania na karcie Struktura). Menu wiersza mapowania ma
  **Otwórz** i **Nowe żądanie HTTP**, tak jak na karcie Struktura.
- **Beany**: każdy bean utworzony przez aplikację, najpierw jej własne.
- **Środowisko**: każda właściwość i jej pochodzenie. Spring Boot maskuje
  wartości (`******`), chyba że aplikacja je pokazuje. Aby widzieć je podczas pracy,
  ustaw `management.endpoint.env.show-values=always` w profilu, który uruchamiasz, nigdy
  w produkcji.

Gdy aplikacja działa, jej pliki Java pokazują **notatki na żywo** po swoich wierszach, tak jak
soczewki kodu, nawet przy wyłączonych soczewkach kodu:

- Przy beanie: z czym jest powiązany: `→ OrderController` (ten bean jest tam wstrzykiwany)
  lub `← OrderService` (ten jest wstrzykiwany tutaj). Kliknij notatkę, aby zobaczyć
  podpowiedź działającej aplikacji ze szczegółami.
- Przy mapowaniu żądania: jego URL w działającej aplikacji, na przykład
  `http://127.0.0.1:8080/orders`. Kliknij go, aby otworzyć go w przeglądarce.

Notatki znikają, gdy aplikacja się zatrzyma.

Gdy nie działa żadna aplikacja uruchomiona przez Editorę, karta oferuje **Uruchom aplikację Spring Boot**:
uruchamia ona konfigurację aplikacji Spring Boot projektu lub najpierw ją tworzy, gdy
projekt jej nie ma.

Karta łączy się, gdy aplikacja startuje, i odłącza się, gdy ta się kończy. Trwa to
kilka sekund po starcie, gdy aplikacja się uruchamia: karta o tym informuje. Aby znaleźć
aplikację, serwer Spring Boot przegląda procesy Java Twojego użytkownika
(przez attach API JDK) i łączy się tylko z tym, który uruchomiła Editora.
Odczytuje dane na żywo z aplikacji uruchomionej z konsoli Uruchamianie. Aplikacja uruchomiona w
karcie Terminala lub we wdrożeniu nie jest połączona.

## Okno narzędzi Spring Boot

**Okno narzędzi: Spring Boot** (`tool.springBoot`, także w menu **Okno**)
pokazuje projekt tak, jak widzi go serwer
Spring Boot. Jego przycisk jest na prawym pasku okien narzędzi, gdy projekt okna
jest projektem Spring Boot (jego własny `pom.xml` lub build Gradle używa Spring
Boot albo, w buildzie wielomodułowym, robi to jeden z jego modułów), i nigdzie
indziej.

- **Projekt**, jego **pakiety**, a w każdym z nich grupy znalezione przez serwer:
  **Request Mappings**, **Configuration classes**, **Controllers**,
  **Services**, **Repositories** i pozostałe stereotypy Springa, każda z listą
  swoich klas i metod, z ikoną dla każdego rodzaju. Request Mappings otwiera się
  rozwinięte, każde mapowanie z plakietką metody HTTP.
- **Filtr** (nad drzewem) zawęża wiersze do tych, których tekst zawiera
  wpisany tekst, wraz z wierszami, które je zawierają. Wyczyść go, aby odzyskać drzewo
  zwinięte tak jak wcześniej.
- **Kliknij dwukrotnie** wiersz lub naciśnij na nim **Enter**, aby otworzyć jego źródło w tym
  wierszu.
- Na mapowaniu żądania (wierszu takim jak `@/orders -- GET`) **Nowe żądanie HTTP**
  (przycisk żądania na pasku narzędzi lub menu kontekstowe wiersza) dodaje dla niego żądanie do
  [Klienta HTTP](/docs/http-client): do otwartego pliku `.http`, a w przeciwnym razie do
  nowej karty `requests.http`. Żądanie trafia na `http://localhost:<port>`. Gdy
  działa aplikacja uruchomiona z konfiguracji uruchomienia Spring Boot, port to
  ten, który według jej serwera WWW zajęła, podany w konsoli Uruchamianie (*Tomcat started on port
  8081*), więc plik profilu, argument `--server.port` i losowy port
  (`server.port=0`) są poprawnie uwzględniane. W przeciwnym razie jest to port, który aplikacja dostałaby
  z konfiguracji uruchomienia Spring Boot okna (wybranej, a jeśli żadnej nie wybrano,
  pierwszej): argument `--server.port`, opcja `-Dserver.port` lub
  zmienna `SERVER_PORT` (własna konfiguracji lub przekazywana dalej ze środowiska Editory), a w przeciwnym razie `server.port` projektu dla
  profili, które aktywuje (jej pole Profile, argument `--spring.profiles.active`,
  opcja `-D` lub `SPRING_PROFILES_ACTIVE`; bez nich
  `spring.profiles.active` z `application.properties` lub `.yml`; a gdy nie ma żadnego,
  `default`). Profile dołączane (`spring.profiles.include` lub ten sam
  argument, opcja czy zmienna) są przed aktywnymi, a każdy profil
  wnosi członków swojej grupy (`spring.profiles.group.<name>`) tuż po sobie.
  Tak jak w Spring Boot plik `application-<profile>` profilu wygrywa z `application`, ostatni
  profil wygrywa z pierwszym, plik w `config/` wygrywa z leżącym obok,
  `.properties` wygrywa z YAML, a dokument pliku wielodokumentowego liczy się tylko
  dla profili, które podaje jego `spring.config.activate.on-profile`.
  Symbol zastępczy, taki jak `${PORT:8081}`, jest rozwiązywany tak jak w Spring Boot: z
  argumentów, opcji `-D` i zmiennych konfiguracji (lub ze środowiska
  dziedziczonego przez aplikację tam, gdzie działa), potem z własnych właściwości plików
  konfiguracji, a na końcu z wartości domyślnej. Miejsce działania decyduje o tym
  środowisku: ten komputer dla projektu lokalnego; host projektu
  zdalnego; a dla konfiguracji działającej we wdrożeniu host tego
  wdrożenia, odczytywany tylko wtedy, gdy połączenie z nim jest otwarte (Editora nigdy
  nie loguje się tylko w tym celu i nie używa zamiast tego zmiennych tego komputera). 8080, gdy nic
  nie ustawia portu. `POST`, `PUT` lub `PATCH`
  dostaje treść JSON do wypełnienia, a zmienna ścieżki, taka jak `{id}`, zostaje
  do zastąpienia przez Ciebie.
- **Odśwież** (strzałka na pasku narzędzi) lub **Spring Boot: odśwież strukturę**
  (`springBoot.refresh`) ponownie pyta serwer o bieżącą kartę. Rzadko jest to potrzebne: gdy zapisujesz plik Java,
  okno samo pyta ponownie, zachowując drzewo takie, jakie je zostawiłeś (zwinięcie,
  zaznaczenie, przewinięcie), dopóki nie nadejdzie nowa struktura.

Okno pokazuje projekt otwartego pliku (moduł w
buildzie wielomodułowym), a w przeciwnym razie projekt okna. Uruchamia serwer Spring Boot
dla projektu, jeśli jeszcze nie działa. W buildzie wielomodułowym jeden
serwer, w katalogu głównym buildu, obsługuje każdy moduł: okno narzędzi, pliki
konfiguracji modułów i ich pliki Java komunikują się z nim. Drugie okno tego
samego projektu dołącza do tego serwera, tak jak dołącza do jdtls, zamiast uruchamiać kolejny;
notatki na żywo działającej aplikacji pojawiają się w każdym oknie, w którym plik jest otwarty. Gdy nie może, podaje
przyczynę: projekt nie jest projektem Spring Boot, serwer jest wyłączony lub nie jest
zainstalowany (z przyciskiem **Instaluj**) albo folder nie jest zaufany.

## Na Mapie projektu

W projekcie Spring Boot [Mapa projektu](/docs/project-map-code#spring-beans-on-the-map)
oznacza pliki deklarujące beany Springa małą zieloną kropką, a jej
żeton **Spring** je wyróżnia. Przy włączonym **Pokaż zależności zaznaczenia**
zaznaczenie pliku zabarwia też pliki, z którymi powiązane są jego beany, oraz pliki,
których beany go wstrzykują. Spring wiąże beany według typu, więc kontroler wstrzykujący
interfejs `OrderService` jest pokazywany jako używający jego `OrderServiceImpl`, bez
importu między nimi.

Mapa odczytuje to z indeksu źródeł serwera Spring Boot, więc
aplikacja nie musi działać. Pyta tylko serwer, który już działa dla
projektu, tak jak po otwarciu pliku Java projektu, i pyta ponownie za każdym
razem, gdy zmieni się indeks projektu na serwerze, co dzieje się po zapisaniu
pliku Java. Otwarte okno narzędzi Spring Boot również pokazuje wtedy nową strukturę.
Gdy serwer działa, ale jeszcze nie zaindeksował projektu, żeton **Spring**
jest przygaszony i informuje, że czeka na indeks.

## Dla agentów: spring_beans, spring_mappings, spring_live

Trzy narzędzia tylko do odczytu pozwalają agentowi odpowiadać na pytania o Springa bez czytania
każdego pliku. Są zarówno [narzędziami MCP](/docs/mcp), jak i narzędziami
[Agenta Editora](/docs/ai):

- **spring_beans** wyświetla beany projektu z indeksu serwera: dla każdego
  beana jego stereotyp, typ i plik, co wstrzykuje i z którym beanem powiązane jest każde
  wstrzyknięcie, beany, które go wstrzykują, oraz jego mapowania żądań.
  Wstrzyknięcie niepowiązane z żadnym beanem projektu to `@Value`, bean, który Spring
  Boot konfiguruje sam, albo brakujący bean, co odpowiada na pytanie „dlaczego ten bean
  nie jest wstrzykiwany?”.
- **spring_mappings** wyświetla mapowania żądań: metodę, ścieżkę, metodę obsługującą i
  jej położenie. Odpowiada na pytanie „który punkt końcowy obsługuje `/orders`?”.
- **spring_live** odczytuje mapowania żądań, nazwy beanów lub
  środowisko działającej aplikacji, tak jak [karta Działająca aplikacja](#the-running-apps-live-data). Jego
  wartości właściwości są maskowane tak, jak maskuje je actuator.

Pierwsze dwa działają na projekcie aktywnego pliku, a w przeciwnym razie na projekcie
okna, i uruchamiają serwer Spring Boot, jeśli nie działa. Pierwsza
odpowiedź może zająć minutę, gdy serwer indeksuje projekt.

## Konwersja między .properties a YAML

Przy otwartym `application.properties` **Narzędzia → Spring Boot → zamień
.properties na YAML** lub **Spring Boot: zamień .properties na
YAML** (`springBoot.propertiesToYaml`) zamienia go na `application.yml` z
tymi samymi ustawieniami: tekst pliku staje się YAML, a nazwa pliku zostaje zmieniona. **Spring
Boot: zamień YAML na .properties** (`springBoot.yamlToProperties`) działa
odwrotnie. Każde z nich jest oferowane tylko wtedy, gdy aktywny jest plik rodzaju, z którego
konwertuje. Konwersję wykonuje serwer Spring Boot, tak jak w VS Code i Eclipse,
i jest ona jedną edycją: **Cofnij** ją wycofuje.

- Komentarze nie przetrwają konwersji. Nowy plik zaczyna się komentarzem, który
  o tym informuje, i wymienia wszystko inne, co konwersja musiała zmienić. Przykład:
  klucz ustawiony dwukrotnie staje się listą obu wartości.
- Plik profilu zachowuje swoją nazwę: `application-dev.properties` staje się
  `application-dev.yml`.
- Konwersja zatrzymuje się i informuje o tym, gdy plik o nowej nazwie już istnieje.

## Zaufanie

Aby poznać ścieżkę klas, serwer buduje model Maven projektu albo jego
model Gradle, co uruchamia skrypty budowania Gradle. W folderze, któremu nie
[zaufałeś](/docs/trusted-folders), plik konfiguracji Spring Boot pozostaje na
serwerze swojego zwykłego języka, a plik Java tylko na jdtls, dopóki nie zaufasz
folderowi (zobacz
[Serwery, które wczytują build projektu](/docs/lsp#servers-that-load-a-projects-build)).

## Ustawienia

**Ustawienia → LSP → Spring Boot** włącza lub wyłącza serwer i przechowuje jego
polecenie. Wyłączenie go odsyła pliki konfiguracji Spring Boot z powrotem do serwera
ich zwykłego języka, a pliki Java zostawia samemu jdtls.
