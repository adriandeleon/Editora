---
title: Serwery języka (LSP)
description: "29 serwerów języka: jak Editora je znajduje i instaluje, katalogi główne obszaru roboczego, serwery na zdalnym hoście lub w kontenerze oraz co robić, gdy serwer pracuje."
source: 0c6455c3e758
---

Editora obsługuje **Language Server Protocol**, więc po zainstalowaniu serwera
dostajesz prawdziwą znajomość języka. LSP jest **domyślnie włączony**: każdy serwer
uruchamia się, gdy tylko zostanie zainstalowany, a plik, którego serwera brakuje,
proponuje jego instalację. W folderze, któremu nie ufasz, serwery, które
uruchamiałyby budowanie projektu, czekają
(zobacz [Serwery, które wczytują budowanie projektu](#servers-that-load-a-projects-build)).
Główny przełącznik to **Włącz LSP (serwery języka)** w **Ustawienia → LSP**.

Ta strona opisuje znajdowanie, instalowanie i uruchamianie serwerów. To, co
oferuje każdy serwer, opisują strony [Poruszanie się po kodzie i czytanie](/docs/lsp-navigation) oraz
[Zmiana kodu przez serwer](/docs/lsp-editing). To, co jest specyficzne dla jednego języka
(ustawienia jego serwera, dodatkowe refaktoryzacje, konfiguracja projektu, uruchamianie i
debugowanie), opisuje strona tego języka: [Java](/docs/java),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[HTML](/docs/html), [CSS & JSON](/docs/html-css-json), [XML & pom.xml](/docs/xml),
[Shell & Bash](/docs/shell), [Kotlin](/docs/kotlin), [Groovy](/docs/groovy),
[Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure), [Go](/docs/go),
[Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[PowerShell](/docs/powershell), [Dart](/docs/dart), [Lua](/docs/lua) i
[Typst](/docs/typst#language-server). Języki, których serwer nie potrzebuje niczego
szczególnego (YAML, TOML, Dockerfile, SQL, Terraform i Astro), są opisane
w sekcji [Serwery bez własnej strony](#servers-without-a-page-of-their-own).

## Gdy serwer pracuje

Serwery, które zgłaszają długotrwałą pracę przez kanał postępu LSP (jdtls
importujący i indeksujący projekt, gopls wczytujący pakiety, pierwsze sprawdzenie
rust-analyzer), sterują paskiem ładowania na pasku stanu i pokazują, co robią, z
tytułem i procentem, w obszarze komunikatów. Każdy komunikat zaczyna się od nazwy
serwera, od którego pochodzi, na przykład `bash-language-server: …`.

Uruchamianie kończy się wierszem mówiącym, że gotowe, takim jak
`jdtls: Loaded and ready`. Pojawia się, gdy serwer jest gotowy i przez chwilę nie ma
żadnej zaległej pracy; w przypadku jdtls jest to po imporcie projektu, a nie przy
jego wcześniejszym „Ready”. Potem praca w tle (diagnostyka po edycji, wyszukiwanie)
jest pokazywana tylko wtedy, gdy nadal trwa po tej chwili, a pokazana praca kończy
się kolejnym wierszem gotowości, więc ostatni wiersz nigdy nie wygląda na
niedokończone zadanie. Praca, którą gotowy serwer rozpoczął, ale nigdy nie zgłosił
jej końca, uznawana jest za zakończoną, gdy serwer milczy przez 30 sekund, więc
wiersz gotowości i koniec paska ładowania zawsze się pojawiają. Wiersz, który
powtarza właśnie pokazany, jest pomijany.

Element **LSP** na pasku stanu podaje serwer pliku na wierzchu i to, co robi:
**LSP: jdtls · uruchamianie**, **· pracuje**, gdy importuje lub indeksuje,
**· nie odpowiada**, gdy jego żądania przekraczają limit czasu, i nic po nazwie,
gdy jest gotowy. Gdy z serwera zrezygnowano (ciągle się zawieszał, zawodził przy
żądaniach lub odmówił uruchomienia), element zostaje, oznaczony jako
**· zatrzymany**. Kliknij go, aby otworzyć menu: ponowne uruchomienie serwera,
pokazanie jego dziennika, otwarcie okna Problemy, Doctor lub jego ustawień. Pasek
ładowania śledzi ten sam serwer: zakończenie pracy przez serwer innego pliku go
nie zatrzymuje.

*LSP: Pokaż dziennik serwera…* (`lsp.showServerLog`) otwiera to, co powiedział
serwer, domyślnie serwer aktywnego pliku, chyba że wybierzesz inny: co zapisał na
stderr, każdy komunikat dziennika, który wysłał (także te typu Info, które Dziennik
aplikacji pomija), oraz jego powiadomienia. Serwer, który się zawiesił lub został
zatrzymany, zachowuje swój ostatni dziennik, dopóki nie zakończy się inny serwer
tego samego rodzaju.

Zewnętrzne zmiany plików są przekazywane do działających serwerów, więc model
projektu serwera pozostaje aktualny po `git checkout`, zmianie gałęzi, budowaniu z
wiersza poleceń lub edycji w zewnętrznym edytorze. W oknie bez projektu, a także
dla serwera, którego folder leży poza projektem, Editora sama obserwuje folder
serwera (z pominięciem ukrytych folderów, `node_modules`, `__pycache__` i środowisk wirtualnych),
więc moduł utworzony przez `git` lub terminal jest rozpoznawany bez restartu.
Serwer, który przestaje działać w trakcie sesji (awaria,
zabicie przez OOM, nieudane uzgadnianie połączenia), jest ogłaszany na pasku stanu,
jego nieaktualna diagnostyka jest czyszczona, a on sam jest uruchamiany ponownie
dla dotkniętych plików, z limitem, aby serwer, który ciągle się zawiesza, nie był
uruchamiany w nieskończoność.

Serwer, który *odpowiada* na żądanie błędem wewnętrznym, nie jest mylony z
serwerem, który nie ma nic do powiedzenia. Błąd trafia do dziennika ze
szczegółami samego serwera, a pierwsze niepowodzenie każdego rodzaju żądania jest
ogłaszane na pasku stanu, na przykład
`lemminx-maven: internal error on hover — see the log`. Najechanie pokazuje wtedy
*Najechanie nie powiodło się: …* z przyczyną zamiast „Brak dokumentacji przy kursorze”.
Trzy błędy wewnętrzne z rzędu bez żadnej dobrej odpowiedzi pomiędzy nimi zatrzymują
serwer tylko dla tego projektu: ten sam serwer w innym projekcie nadal działa.
Pasek stanu o tym mówi, Doctor pokazuje serwer jako ostrzeżenie z przyczyną, a
*LSP: Uruchom ponownie serwer…* (`lsp.restartServer`) próbuje ponownie. Odpowiedź, która mówi tylko, że pozycja żądania jest nieaktualna (co może
spowodować szybka edycja), albo że serwer nie ma danej funkcji, jest ogłaszana, ale
nigdy nie zatrzymuje serwera.

Serwer, który wysyła własny komunikat o błędzie, taki jak *Failed to load
workspace* od rust-analyzer, pokazuje go jako błąd i zachowuje w Dzienniku
komunikatów, a nie jako wiersz stanu, który zastąpi następny.

Sesja debugowania Javy działa wewnątrz serwera języka Java. *Uruchom ponownie
serwery języka* pyta, zanim ją zakończy, a ponowne uruchomienie, które Editora
wykonałaby sama (po zainstalowaniu Lombok, gdy zmieni się pakiet debugera, gdy
zaufasz folderowi lub zmienisz polecenie serwera), czeka do końca sesji debugowania.
Cofnięcie zaufania do folderu natychmiast zatrzymuje serwer.

## Serwery są wykrywane automatycznie, nigdy dołączane

Editora nie dostarcza serwerów języka. Szuka każdego z nich w twoim `PATH` (pole w
Ustawieniach może nadpisać polecenie dla każdego serwera) i używa go, jeśli jest.
Obsługiwanych jest dwadzieścia dziewięć serwerów:

- **Java** (`jdtls`), **TypeScript / JavaScript** (`typescript-language-server`),
  **Python** (`pyright-langserver`), **Go** (`gopls`), **Rust**
  (`rust-analyzer`), **C / C++** (`clangd`), **C#** (`csharp-ls`)
- **Ruby** (`ruby-lsp`), **PHP** (`phpactor`), **Kotlin**
  (Kotlin LSP od JetBrains, `kotlin-lsp`), **Groovy** (`gls`, z gvy), **Clojure** (`clojure-lsp`),
  **Scala** (Metals), **Lua** (`lua-language-server`), **Elixir** (ElixirLS, `elixir-ls`),
  **PowerShell** ([PowerShell Editor Services](/docs/powershell#language-server), na `pwsh`),
  **Dart** ([serwer analizy Darta](/docs/dart#language-server), `dart language-server`)
- **Astro** (`astro-ls`), **HTML** (`vscode-html-language-server`), **CSS**
  (`vscode-css-language-server`), **JSON** (`vscode-json-language-server`),
  **YAML** (`yaml-language-server`), **XML** (`lemminx`), **Bash**
  (`bash-language-server`), **Dockerfile** (`docker-langserver`), **SQL**
  (`sqls`), **Terraform** (`terraform-ls`), **TOML** (`taplo`), **Typst**
  (`tinymist`)

Serwery HTML, CSS i JSON pochodzą z jednego pakietu npm,
**vscode-langservers-extracted** (serwery wyjęte z VS Code), więc jedna
instalacja daje wszystkie trzy; zobacz [CSS & JSON](/docs/html-css-json#language-servers)
oraz [Instalacja](/docs/html-language-server#installing-it) na stronie HTML.

Jest też **serwer `pom.xml` świadomy Mavena** (JVM lemminx z rozszerzeniem
lemminx-maven), pokazywany jako **lemminx-maven** w Ustawieniach, w Doctor i
na pasku stanu, gdzie serwer XML to **lemminx**. Plik `pom.xml` w zaufanym
folderze dostaje od niego uzupełnianie zależności, wtyczek i GAV, a każdy inny plik
XML zostaje przy szybkim natywnym lemminx; zobacz
[pom.xml i serwer Maven](/docs/xml#pomxml-and-the-maven-server).

### Serwery bez własnej strony

Te serwery nie potrzebują niczego ponad to, co opisuje ta strona. Każdy ma kartę w
**Ustawienia → LSP** ze swoim poleceniem i przyciskiem **Zainstaluj…**:

| Język | Serwer | Pliki | Instalowany przez |
| --- | --- | --- | --- |
| YAML | `yaml-language-server` | `.yaml`, `.yml` | npm |
| TOML | `taplo` | `.toml`, na przykład `Cargo.toml` i `pyproject.toml` | npm |
| Dockerfile | `docker-langserver` | `Dockerfile` i `Containerfile`, także z przyrostkiem, takim jak `Dockerfile.dev` | npm |
| SQL | `sqls` | `.sql` | `go install` (wymaga Go) |
| Terraform | `terraform-ls` | `.tf`, `.tfvars`, `.hcl` | pobrane wydanie |
| Astro | `astro-ls` | `.astro` | npm, z TypeScript SDK (zobacz [Instalacja jednym kliknięciem](#one-click-install)) |

Dają to, co oferuje serwer: diagnostykę, uzupełnianie, dokumentację po najechaniu,
konspekt i, tam gdzie serwer formatuje, Formatuj dokument. Gramatyki, które
kolorują te pliki, są wymienione w sekcji [Obsługiwane języki](/docs/languages#supported-languages).

**Ustawienia → LSP** pokazuje serwery jednego języka naraz: wybierz go w polu
**Język**. Wyszukiwanie w Ustawieniach ignoruje ten wybór i pokazuje każdy język
z trafieniem. Każdy serwer ma tam kartę: swój przełącznik włączenia, pole
polecenia z przyciskiem **Przeglądaj…** oraz wiersz **Wykryto**, taki jak *jdtls: znaleziono
(/usr/bin/jdtls)* lub *rust-analyzer: nie znaleziono*, z przyciskiem **Zainstaluj…**,
dopóki serwera brakuje. Puste polecenie oznacza program z twojego `PATH`. Dopóki
**Włącz LSP (serwery języka)** jest wyłączone, karty są wyszarzone, a uwaga mówi,
aby je włączyć. Przełączniki podpowiedzi w tekście, Code Lens i innych funkcji
serwera są na karcie **Funkcje serwera języka** w Ustawienia → Uzupełnianie
kodu; strona LSP zawiera do niej link.
[Doctor](/docs/doctor) zgłasza to samo wykrywanie dla każdego
włączonego serwera w jednym miejscu.

### Własne serwery języka

Język, dla którego Editora nie ma serwera, może mieć twój własny: dowolny program,
który mówi w Language Server Protocol przez standardowe wejście i wyjście. Uruchom
**LSP: Edytuj serwery języka** (`lsp.editCustomServers`); otwiera to
`language-servers.json` w [folderze konfiguracji](/docs/configuration#config-directory),
za pierwszym razem zapisany z przykładem w komentarzach:

```jsonc
{
  "servers": [
    {
      "id": "zls",
      "name": "ZLS",
      "command": ["zls"],
      "languages": ["zig"],
      "rootMarkers": ["build.zig", ".git"],
      "initializationOptions": {},
      "settings": { "zls": { "enable_snippets": true } }
    }
  ]
}
```

- `command` to program i jego argumenty, każdy jako osobny ciąg. Sama nazwa jest
  szukana w twoim `PATH`.
- `languages` to identyfikatory języków edytora: jeden z języków Editory (nazwa na
  pasku stanu) lub jeden z [twoich](/docs/languages#languages-of-your-own). Język,
  który obsługuje jeden z serwerów Editory, zostaje przy nim; aby uruchomić dla niego
  inny program, zmień polecenie tego serwera w Ustawienia → LSP.
- `rootMarkers` to pliki oznaczające katalog główny projektu: najbliższy folder
  nad plikiem, który zawiera jeden z nich, jest obszarem roboczym serwera. Bez nich
  jest nim repozytorium (`.git`).
- `initializationOptions` jest wysyłane przy uruchomieniu serwera. `settings` odpowiada
  na żądania `workspace/configuration` serwera według sekcji (`zls` lub
  `zls.enable_snippets`) i jest wysyłane jako `workspace/didChangeConfiguration`.
- `"enabled": false` zostawia serwer w pliku, ale go nie uruchamia.

Zapisanie pliku w Editorze uruchamia serwery, które dodaje, i zatrzymuje te, które
usuwa. Ustawienia → LSP wymienia twoje serwery na górze strony, z przyciskiem
**Edytuj…** do otwarcia pliku, a [Doctor](/docs/doctor) sprawdza każdy z nich tak,
jak sprawdza serwery Editory: czy jego program został znaleziony i czy ciągle
zawodzi. Jego przycisk **Ustawienia…** otwiera `language-servers.json`. Twój serwer dostaje to, co Editora daje każdemu serwerowi: diagnostykę
w oknie Problemy, uzupełnianie, dokumentację po najechaniu, Przejdź do definicji,
odwołania, zmianę nazwy, akcje kodu, formatowanie i resztę, o ile serwer je oferuje.
Działa też na [zdalnym hoście](#language-servers-on-a-remote-host) lub w kontenerze,
z tym samym poleceniem. Plik należy do folderu konfiguracji; projekt nie może
dodawać serwerów.

[Wtyczka](/docs/plugins#languages-and-language-servers) może dostarczyć serwer w
tej samej formie i działa on tak jak twoje: tylko gdy LSP jest włączony, przez te
same kontrole Doctor, wymieniony w Ustawienia → LSP i w Doctor z nazwą wtyczki.
Twój serwer wygrywa z serwerem wtyczki: serwer z tym samym `id` go zastępuje (więc
`{"id": "<its id>", "command": ["x"], "languages": ["x"], "enabled": false}`
wyłącza go bez wyłączania wtyczki), a język, który obsługuje twój serwer, zostaje
przy twoim. Serwer wtyczki nigdy nie przejmuje języka, który obsługuje jeden z
serwerów Editory.

### Nadpisania dla projektu

Projekt może zatwierdzić w repozytorium plik `.editora/settings.json` określający,
**który serwer uruchomić dla danego języka i czy go uruchamiać**, co nadpisuje twoje
globalne preferencje dla każdego, kto otworzy ten projekt. Może też ustawić
[opcje serwera Bash](/docs/shell#bash-server-options) i
[serwera HTML](/docs/html-language-server#settings--lsp--html). Dotyczy to sytuacji, gdy jedno repozytorium potrzebuje
serwera z JDK 17, a inne z JDK 25, i nikt nie musi pamiętać o przestawieniu
ustawienia przy przełączaniu się między nimi. Ten sam plik może też ustawiać
wcięcia, linijki, polecenia budowania i programy debugera; zobacz
[projekty](/docs/workspace#settings-a-project-can-commit) oraz pełną listę w
[Konfiguracji](/docs/configuration#inside-a-project).

Ponieważ te polecenia to programy uruchamiane na twoim komputerze, obowiązują tylko
w **zaufanym folderze**. W niezaufanym folderze polecenia serwerów projektu
(i każda próba ponownego włączenia serwera, który wyłączyłeś) są ignorowane, dopóki
nie uruchomisz *Projekt: Zaufaj ustawieniom tego projektu* (`lsp.trustProjectSettings`).

Ustawienia → LSP pokazuje twoje własne polecenia. Gdy projekt w oknie
nadpisuje serwer, karta tego serwera o tym mówi: jakie polecenie uruchamia projekt,
jakie prosi o uruchomienie, dopóki mu nie zaufasz, albo że włącza lub wyłącza
serwer.

Plik `.editora/settings.json` zdalnego projektu nie jest czytany; zamiast tego ustaw
polecenie serwera dla hosta w Ustawienia → Zdalne (zobacz
[Serwery języka na zdalnym hoście](#language-servers-on-a-remote-host)).

### Serwery, które wczytują budowanie projektu

Niektóre serwery uruchamiają własny kod projektu tylko po to, aby go wczytać: skrypty
budowania Gradle, rozszerzenia budowania Maven, skrypty budowania i makra
proceduralne Rusta, `Gemfile` i dodatki Ruby LSP, projekty MSBuild, Leiningen,
własne pakiety npm projektu, dostawców Terraform, autoloader Composera. W folderze,
któremu nie [zaufałeś](/docs/trusted-folders), Editora to wstrzymuje:

| Serwer | W niezaufanym folderze |
| --- | --- |
| Java (jdtls) | Uruchamia się bez budowania Maven ani Gradle. Kontrola składni, typy JDK i nawigacja w obrębie pliku nadal działają. |
| Kotlin | Czeka, gdy folder ma `pom.xml`, `build.gradle(.kts)` lub `settings.gradle(.kts)`. |
| Groovy | Czeka, gdy folder lub folder o jeden poziom niżej ma budowanie Gradle lub Maven (albo jego wrapper) lub folder `.bsp`, albo gdy folder nadrzędny ma `settings.gradle(.kts)`: serwer rozwiązuje zależności budowania przy uruchomieniu. |
| Spring Boot | Nieużywany: plik `application.properties` lub `.yml` Spring Boot zostaje przy serwerze swojego zwykłego języka. Serwer buduje model Maven projektu lub jego model Gradle, co uruchamia skrypty budowania. |
| Scala (Metals) | Czeka, gdy folder ma `build.sbt`, `build.sc`, `build.mill`, `build.mill.yaml` lub `project.scala` albo folder `.bsp` lub `.bloop`. |
| Rust (rust-analyzer) | Czeka, gdy folder lub dowolny folder o jeden poziom niżej (łącznie z folderami z kropką i `build/`) ma `Cargo.toml` lub `rust-project.json`, albo gdy ma go folder nadrzędny. |
| Ruby (Ruby LSP) | Zawsze czeka: serwer wczytuje każdy dodatek Ruby LSP (`ruby_lsp/**/addon.rb`) w dowolnym miejscu folderu i uruchamia Bundler na pliku `Gemfile` tutaj lub w folderze nadrzędnym. |
| C# (csharp-ls) | Czeka, gdy folder lub folder do dwóch poziomów niżej ma rozwiązanie, plik projektu lub `Directory.Build.props`/`.targets`, albo gdy folder nadrzędny ma `Directory.Build.props`/`.targets`. |
| Clojure (clojure-lsp) | Czeka, gdy folder ma `project.clj`, `build.boot`, `shadow-cljs.edn` lub `.lsp/config.edn` (który może wskazywać polecenie classpath). Plik `deps.edn` lub `bb.edn` jest czytany jako dane i niczego nie wstrzymuje. |
| Dart (serwer analizy) | Czeka, gdy folder lub folder nadrzędny ma `analysis_options.yaml`, który może wskazywać wtyczki analizatora uruchamiane przez serwer. |
| Elixir (ElixirLS) | Czeka, gdy folder ma `mix.exs`: serwer kompiluje projekt Mix, a `mix.exs` to kod Elixira. |
| Astro (astro-ls) | Czeka, gdy folder lub folder nadrzędny ma `node_modules`: serwer wczytuje z niego pakiety frameworka projektu i Prettier. |
| Terraform (terraform-ls) | Czeka, gdy moduł do trzech poziomów niżej ma folder `.terraform`: serwer uruchamia zainstalowanych tam dostawców, aby pobrać ich schematy. |
| PHP (Phpactor) | Czeka, gdy folder ma `vendor/autoload.php`, `.phpactor.json` lub `.phpactor.yml`: serwer wczytuje autoloader Composera, a jego konfiguracja może włączyć narzędzia z `vendor/bin`. |

Folder zbyt duży, aby dokończyć przeszukiwanie (ponad 400 folderów), jest
traktowany jako mający budowanie, więc serwer czeka, zamiast uruchomić się na
folderze, który nie został w pełni przejrzany.

Plik w jednym z tych języków o tym mówi, z przyciskami **Zaufaj folderowi** i **Nie
teraz**. Przycisk od razu ufa folderowi; **Co oznacza zaufanie?**
obok komunikatu wymienia wszystko, co zaufanie pozwala folderowi uruchamiać, i tam pyta.
**Obszar roboczy: Zaufaj temu folderowi** zadaje to samo pytanie. Do tego czasu pasek
stanu mówi, że serwer działa bez budowania projektu (tylko kontrola składni).
Zaufanie uruchamia serwer ponownie z budowaniem; usunięcie zaufania w Ustawienia → Zaawansowane →
Zaufane foldery znów go zatrzymuje. Luźny plik bez budowania obok uruchamia swój
serwer jak zwykle. Inne serwery, w tym Pyright, nie są wstrzymywane.

## Instalacja jednym kliknięciem

Jeśli serwer nie jest zainstalowany, Editora może go pobrać za ciebie. Każdy serwer
oprócz dwóch jest objęty jednym z kanałów poniżej, wybranym dla danego serwera. Dwa
wyjątki przychodzą z czymś, co instalujesz sam: serwer analizy **Darta**
jest częścią Dart SDK (a więc i Fluttera), a serwer **PowerShell**,
PowerShell Editor Services, pochodzi z rozszerzenia PowerShell dla VS Code lub z jego
archiwum zip wydania (zobacz [Instalowanie PSES](/docs/powershell#installing-pses)).
Kanały:

- Pakiety **npm** (Astro, Bash, YAML, Dockerfile, TOML, Python/Pyright),
  wymagające Node.
- **Przypięte pakiety npm** dla TypeScript / JavaScript, typescript-language-server
  5.3.0 i TypeScript 5.9.3, instalowane przez npm do własnego folderu Editory,
  a nie globalnie (zobacz [TypeScript i JavaScript](/docs/javascript-typescript#language-server)).
  Wymagają Node.
- **Przypięty pakiet npm** dla HTML, CSS i JSON, vscode-langservers-extracted
  4.10.0, instalowany przez npm do własnego folderu Editory, a nie globalnie
  (zobacz [Instalacja](/docs/html-language-server#installing-it)). Wymaga Node.
- Instalacje przez **zestaw narzędzi**, które używają własnego menedżera pakietów
  języka (Go, Ruby, C#, Rust, PHP oraz SQL, którego `sqls` instaluje się przez `go install`)
  i działają tylko wtedy, gdy ten zestaw narzędzi jest już w twoim `PATH`.
- Wydania **binarne** pobierane dla danego systemu i architektury (clangd, terraform-ls,
  Lua oraz tinymist dla Typst), każde sprawdzane z sumą SHA-256 podaną przez wydawcę
  (skrót wydania GitHub lub `SHA256SUMS` HashiCorp) i rozpakowywane
  do twojego folderu konfiguracji. Pobrany plik, który się nie zgadza, nie jest instalowany.
- **ElixirLS**, serwer i debuger Elixira w jednym, z przypiętego archiwum zip wydania
  0.31.1 sprawdzanego z jego sumą SHA-256 (**Zainstaluj…** na karcie Elixir w
  **Ustawienia → Debugowanie**). Przy pierwszym uruchomieniu kompiluje się twoim Elixirem,
  co trwa minutę lub dwie. Kompiluje też twój projekt Mix, więc czeka,
  aż zaufasz folderowi.
- **Przypięty natywny plik binarny** dla lemminx, serwera XML, z jednego wydania
  vscode-xml, przy czym zarówno zip, jak i program są sprawdzane z sumą SHA-256
  wydania (zobacz [Instalowanie lemminx](/docs/xml#installing-lemminx)).
- **Przypięte wydanie** serwera Java, Eclipse JDT LS (wersja jest podana
  w sekcji [Serwer Java i twój projekt](/docs/java#language-server)),
  sprawdzane z jego przypiętą sumą SHA-256 i rozpakowywane do twojego folderu konfiguracji. Serwer zainstalowany wcześniej zachowuje swoją wersję, dopóki
  nie zainstalujesz go ponownie.
- **Przypięta dystrybucja** serwera Kotlin, sprawdzana z opublikowaną sumą
  kontrolną. Do pobrania ma około 370 MB, a po instalacji około 1,2 GB,
  bo zawiera własne środowisko uruchomieniowe Javy, więc Editora pyta, zanim zacznie.
- **Zip JVM z zależnościami** dla serwera `pom.xml` świadomego Mavena, który
  wymaga JDK, oraz trzy pliki jar z Maven Central, których brakuje w zipie, każdy
  sprawdzany z opublikowaną sumą kontrolną. Serwer jest uruchamiany i dostaje jedno
  żądanie, zanim instalacja zostanie zachowana.
- **Pojedynczy plik jar** dla serwera Groovy (`gls`, z gvy), przypięty do jednego wydania i sprawdzany
  z opublikowaną sumą kontrolną. Działa na JDK wybranym do budowania i uruchamiania
  (Java 17 lub nowsza).
- **Przypięty natywny plik binarny** dla clojure-lsp, po jednym na system i architekturę, każdy
  sprawdzany z sumą SHA-256 przed rozpakowaniem. Nie wymaga JVM.
- **Coursier** dla Metals, serwera Scali, który jest publikowany tylko jako artefakty
  Maven: Editora pobiera program uruchamiający coursier (przypięty i sprawdzany z
  opublikowaną sumą kontrolną), który pobiera pliki jar Metals do twojego folderu konfiguracji.
  Działa na JDK wybranym do budowania i uruchamiania (Java 17 lub nowsza).

Są trzy punkty wejścia: przycisk **Zainstaluj…** dla każdego serwera w **Ustawienia → LSP**,
**baner** w edytorze, gdy otworzysz plik, którego serwera brakuje (wyłącz tę
zachętę przez `view.toggleInstallPrompts`; jego **Nie teraz** obowiązuje dla każdego pliku
tego rodzaju w oknie), oraz okno wyboru **Instalacja: Serwer języka…**
(`install.languageServer`). Po instalacji serwer jest wykrywany automatycznie
i włącza się bez restartu. Editora nigdy nie instaluje środowisk uruchomieniowych,
na których serwery się opierają (Node, Python, Go, …); jeśli któregoś brakuje,
mówi ci, co zainstalować najpierw.

Serwer, którego Editora nie potrafi zainstalować (Darta, PowerShell lub jeden z twoich w
`language-servers.json`), też dostaje baner, gdy jest włączony, ale nie został
znaleziony: baner podaje program, którego Editora szukała, a jego przycisk otwiera miejsce, gdzie
to polecenie jest ustawiane (kartę serwera w Ustawienia → LSP lub `language-servers.json`
dla twojego serwera). **Nie teraz** działa tak samo jak przy instalacji.

**LSP: Przełącz serwer…** i **LSP: Ustaw polecenie serwera…** wymieniają każdy serwer
z nazwy, twoje na końcu; wybranie jednego z twoich otwiera `language-servers.json`,
gdzie znajdują się jego przełącznik i polecenie. Polecenie, które tam ustawisz, a które
nie jest ani w twoim `PATH`, ani nie jest plikiem wykonywalnym, i tak zostaje zapisane
(może być przeznaczone dla zdalnego hosta), a pasek stanu ostrzega, że serwer może się
nie uruchomić.

Serwer Bash lintuje za pomocą ShellCheck i formatuje za pomocą shfmt, których sam
nie instaluje. Editora instaluje te dwa narzędzia osobno; zobacz
[ShellCheck i shfmt](/docs/shell#shellcheck-and-shfmt).

Instalację na istniejącej wersji można bezpiecznie powtórzyć. Pobrany serwer jest
rozpakowywany obok zainstalowanego i zastępuje go dopiero wtedy, gdy jest kompletny i
jest oczekiwanym narzędziem, więc nieudana lub przerwana instalacja zostawia
działającą wersję na miejscu.

W przypadku Astro uruchamianie lokalizuje też TypeScript SDK wymagany przez `astro-ls`,
czy to podniesiony (hoisted) w obszarze roboczym, czy własny TypeScript 5.9.3 Editory, tę
samą kopię, której używa [serwer TypeScript / JavaScript](/docs/javascript-typescript#language-server).
TypeScript SDK wewnątrz projektu jest wczytywany tylko z zaufanego
folderu; w przeciwnym razie Editora używa własnego lub tego obok serwera, albo nie
uruchamia serwera, dopóki nie zaufasz folderowi. Monit o zaufanie wymienia SDK, gdy folder ma
`astro.config.*` lub otwarty jest plik `.astro`.

## Katalogi główne obszaru roboczego i czas życia

Serwer działa raz na katalog główny obszaru roboczego. Katalogiem głównym jest aktywny projekt,
w przeciwnym razie najbliższy znacznik budowania (`pom.xml`, `package.json`, `go.mod`, `Cargo.toml` i
tak dalej), w przeciwnym razie katalog pliku. Pliki tego samego języka w jednym projekcie dzielą
jeden serwer. Python najpierw szuka własnych znaczników, a podprojekt Pythona
wewnątrz projektu dostaje własny serwer; zobacz
[Podprojekty Pythona](/docs/python#python-sub-projects).
Strona HTML bez projektu i bez `package.json` ani `.git` nad nią (taki plik w
twoim folderze domowym lub wyżej się nie liczy) ma katalog główny w katalogu głównym witryny, według
tej samej reguły, której używa też Podgląd HTML na żywo: najbliższy folder z
`index.html`, a potem dalej w górę, dopóki folder wyżej też go zawiera, nigdy do twojego
folderu domowego, Pobranych, Pulpitu, Dokumentów ani folderu tymczasowego. Dzięki temu cała
statyczna witryna dzieli jeden serwer, jej linki `/css/…` są rozwiązywane, a Ctrl+kliknięcie i
przeglądarka są zgodne. Strona z `package.json` lub `.git` nad nią ma katalog główny
tam, podczas gdy podgląd nadal serwuje katalog główny witryny, więc oba są zgodne
tylko wtedy, gdy ten folder jest katalogiem głównym witryny (zobacz
[Co jest serwowane](/docs/html-live-preview#what-is-served)). Przejdź do definicji na linku `/…`
i kontrole znaczników używają katalogu głównego serwera dla strony spoza projektu,
nawet gdy żaden serwer nie działa.

Plik leżący bezpośrednio w twoim folderze domowym, w folderze plików tymczasowych lub na szczycie
dysku (`~/.bashrc`, `/tmp/x.sh`) ma cały ten folder jako katalog główny. Editora
mówi serwerowi Bash, aby nie skanował takiego folderu w poszukiwaniu innych skryptów, więc otwarcie
jednego luźnego pliku nie przechodzi przez cały twój folder domowy. Sam plik nadal dostaje
diagnostykę, uzupełnianie i nawigację.

**Jeden proces serwera może obsługiwać kilka katalogów głównych.** Serwer, który przyjmuje
foldery obszaru roboczego w miarę ich pojawiania się i znikania (Pyright, gopls, rust-analyzer, yaml-language-server
i inne, które mówią o tym przy uruchomieniu), dostaje drugi katalog główny z tego samego okna
jako kolejny folder obszaru roboczego zamiast drugiego procesu: podprojekt Pythona
lub plik Go z innego repozytorium. Każdy katalog główny zachowuje własne ustawienia, takie jak
własne `.venv` podprojektu Pythona, a jego diagnostyka i Przejdź do definicji
działają jak wcześniej. Katalog główny opuszcza obszar roboczy serwera trzy minuty po zamknięciu
ostatniego pliku i wraca, gdy otworzysz któryś ponownie. Serwery Java, XML, Maven,
HTML, Bash, TypeScript i Astro, które uruchamiają się z ustawieniami wziętymi z
ich katalogu głównego, nadal działają raz na katalog główny, podobnie jak serwer, który nie przyjmuje
folderów obszaru roboczego (typescript-language-server), i każdy serwer projektu na
zdalnym hoście, w kontenerze lub w WSL. Serwer, który wczytuje budowanie projektu
(na przykład rust-analyzer), dodaje katalog główny tylko wtedy, gdy oba są zaufanymi folderami, a
cofnięcie zaufania do dołączonego katalogu głównego uruchamia go ponownie. Uruchom Editorę z
`-Deditora.lsp.multiRoot=false`, aby znów działał jeden serwer na katalog główny.

Serwery uruchamiają się **dla każdej karty, gdy ją odwiedzasz**, a nie wszystkie naraz
podczas przywracania sesji, i **wyłączają się, gdy zamknie się ich ostatni plik**, po
trzyminutowym okresie karencji, aby ponowne otwarcie pliku zastało serwer rozgrzany.
Pytanie, które agent zadaje serwerowi projektu bez otwartego pliku (o jego problemy,
odwołania, symbole, definicję lub dokumentację po najechaniu), liczy się jako użycie:
serwer zatrzymuje się trzy minuty po zamknięciu ostatniego pliku lub po ostatnim
pytaniu, zależnie od tego, co nastąpiło później.

**Duże serwery działają na zmianę.** jdtls (Java), serwer Kotlin i Metals
(Scala) zajmują po gigabajcie lub dwa, a indeksowanie dużego projektu zajmuje kilka
rdzeni przez minutę. pyright (Python) dołącza do nich przy dużym projekcie (2000
plików Python lub więcej): przeszukanie całego projektu (Przejdź do symbolu w obszarze
roboczym, Znajdź odwołania, wyszukiwanie symboli przez agenta) sprawia, że odczytuje on
każdy plik, a potem zajmuje 1,5–4 GB. Bez względu na to, ile okien i worktree agentów
masz otwartych, Editora uruchamia naraz najwyżej od jednego do sześciu z nich, zależnie od
pamięci komputera (jeden przy 8 GB, dwa przy 16 GB, pięć przy 32 GB, sześć przy 64 GB lub
więcej), a indeksować projekt od zera może naraz najwyżej od jednego do trzech z nich (więcej
przy 32 GB i 8 rdzeniach). Serwer ponad limit czeka, a pasek stanu to mówi
(„jdtls: Java czeka na wolne miejsce”); uruchamia się, gdy inny się zatrzyma.
Serwer, którego wszystkie pliki są zamknięte i którego żaden agent o nic nie pytał
w ciągu ostatnich trzech minut, jest zatrzymywany od razu, aby zrobić miejsce, zamiast
po okresie karencji. Projekt Java otwarty już wcześniej uruchamia się ponownie ze
swojego zapisanego indeksu w kilka sekund i nie czeka na indeksowanie innego projektu.
Serwer TypeScript z pamięcią większą niż domyślna w Node (zobacz
[JavaScript & TypeScript](/docs/javascript-typescript#language-server)) też się liczy
przy dużym projekcie (2000 plików TypeScript i JavaScript lub więcej), z wagą
zależną od jego pamięci. Inne serwery (TypeScript z domyślną pamięcią lub przy mniejszym
projekcie, XML, …) oraz pyright przy mniejszym projekcie nigdy nie czekają.
pyright i TypeScript nigdy nie czekają na indeksowanie innego projektu, tylko na
wolne miejsce.

**Dwa okna z jednym projektem dzielą jego serwery języka.** Drugie okno
dołącza do serwerów działających w pierwszym, więc projekt Java nie jest importowany
dwa razy, a drugie okno nie kosztuje dodatkowej pamięci (jdtls zajmuje około 1,5 GB).
To samo dotyczy każdego serwera działającego na tym komputerze (pyright, gopls,
rust-analyzer, …); serwery projektu zdalnego należą do jego okna. Oba okna
pokazują jego diagnostykę; okno otwarte, gdy jdtls nadal importuje
projekt, czeka na zakończenie, zanim powie, że projekt jest gotowy. Pytanie
zadane przez serwer, na przykład którą klasę zaimportować,
trafia do okna, w którym pracujesz. Zamknięcie jednego okna zostawia serwer
drugiemu, a zatrzymuje się on, gdy zamknie się ostatnie okno. Ponowne uruchomienie go w którymkolwiek
oknie uruchamia go ponownie dla obu, a drugie okno otwiera ponownie swoje pliki na nowym
serwerze. Serwer Spring Boot jest współdzielony między oknami w ten sam sposób.

*LSP: Uruchom ponownie serwer…* (`lsp.restartServer`) uruchamia ponownie jeden serwer, domyślnie serwer aktywnego
pliku, chyba że wybierzesz inny, a każdy inny serwer zostawia działający. *LSP:
Uruchom ponownie serwery języka* (`lsp.restartServers`) uruchamia ponownie każdy serwer w
oknie, we wszystkich projektach. Oba pytają najpierw, gdy wewnątrz serwera Java działa
sesja debugowania Javy, bo jego ponowne uruchomienie kończy tę sesję. Projekty na zdalnym hoście, w kontenerze lub w
WSL nadal mają jeden serwer na okno.

jdtls przechowuje indeks dla każdego otwartego folderu Java, w
`jdtls-workspaces` w twoim folderze konfiguracji: około 40 MB każdy, a często znacznie więcej.
**LSP: Wyczyść pamięci podręczne indeksu Javy** (`lsp.clearJavaIndexCaches`) usuwa każdy
indeks, którego nie używa żaden działający serwer, i podaje zwolnione miejsce; te
w użyciu są zachowywane i liczone. jdtls odbudowuje indeks projektu przy następnym
otwarciu projektu. Działa to także przy wyłączonym LSP.

Indeksy JDK i twoich bibliotek są przechowywane raz dla wszystkich projektów, w
`jdtls-shared-index` obok `jdtls-workspaces`, więc każdy kolejny projekt lub
worktree dodaje tylko własne źródła. Polecenie czyści też ten folder, ale tylko
wtedy, gdy nie działa żaden serwer Java, w tym oknie ani w żadnej innej Editorze;
w przeciwnym razie go zachowuje i liczy razem z tymi w użyciu.

Plik Java bez nazwy `.java` (skrypt shebang `java --source 25` bez rozszerzenia
albo plik ustawiony na Java na pasku stanu) jest pokazywany jdtls jako
tymczasowa kopia `.java`, ponieważ jdtls działa tylko na plikach o nazwie `.java`. Dostaje
uzupełnianie, dokumentację po najechaniu, konspekt i błędy składni, a import dodany przez uzupełnianie
trafia pod wiersz `#!`. Kopia leży poza jakimkolwiek projektem, więc błędy typów
nie są zgłaszane. Skrypt w zdalnym folderze nie dostaje kopii.

## Serwery języka na zdalnym hoście

Plik w [zdalnym folderze](/docs/remote) jest obsługiwany przez serwer języka działający
na jego hoście, gdy tylko ten host
[może uruchamiać polecenia](/docs/remote#allowing-a-host-to-run-commands): uzupełnianie,
dokumentacja po najechaniu, diagnostyka, przejście do definicji, zmiana nazwy i reszta działają jak dla lokalnego
pliku. Serwerem jest ten, który znajduje `PATH` hosta. Aby użyć innego, dodaj
wiersz `server = command` dla tego hosta w sekcji **Serwery języka** w Ustawienia →
Zdalne, na przykład `python = basedpyright-langserver --stdio`. Polecenie ustawione w
Ustawienia → LSP jest używane na hoście tylko wtedy, gdy jest samą nazwą programu, a nie
ścieżką na tym komputerze.

- Wszystkie pliki na hoście projektu dzielą serwer projektu, łącznie z plikiem
  spoza folderu projektu, takim jak źródło biblioteki, do którego doszedłeś przez Przejdź do
  definicji.
- Zmiany nazw i inne edycje obejmujące wiele plików tworzą, przenoszą i usuwają pliki na hoście.
- **`pom.xml`** używa zwykłego serwera XML hosta, chyba że wiersz `maven-pom = command`
  dla hosta lub sama nazwa programu ustawiona w Ustawienia → LSP wskazuje
  serwer Maven na nim. Własna kopia Editory, która działa z folderu na tym
  komputerze, nigdy nie jest wysyłana na host. To samo dotyczy kontenera i WSL.
- **Python**: Pyright na hoście dostaje środowisko wirtualne projektu w takiej postaci,
  w jakiej nazywa je host, znalezione tam tak, jak znajduje je [Uruchamianie](/docs/run-debug), a w przeciwnym razie
  własne narzędzie `python` hosta. Element paska stanu je podaje, na przykład
  `python (.venv)`, bez uruchamiania go na tym komputerze. Jeśli połączenie
  zostanie zerwane, używany jest własny `python3` hosta.
- **Java** też działa: jdtls działa na hoście z JDK hosta i przechowuje swój
  indeks w `~/.cache/editora` tam.
  *LSP: Wyczyść pamięci podręczne indeksu Javy* czyści tylko indeksy na tym komputerze.
- Pliki zmienione na hoście, na przykład przez `git pull` w terminalu, docierają do
  serwera, gdy okno Editory wraca na wierzch, i co minutę, dopóki
  tam pozostaje. Każde sprawdzenie obejmuje do 300 folderów i 5000 plików i pomija
  środowiska wirtualne.
- Utrata połączenia zatrzymuje serwery hosta bez zgłaszania awarii, a
  ponowne połączenie uruchamia je znowu.
- Serwer Astro nie działa jeszcze na hoście.

## Serwery języka w kontenerze lub WSL

Projekt, którego narzędzia [działają w kontenerze](/docs/remote#tools-in-a-container)
lub, w systemie Windows, [w dystrybucji WSL](/docs/remote#tools-in-wsl-windows), ma
tam uruchamiane swoje serwery języka, każdy ten, który znajduje `PATH` kontenera lub dystrybucji,
i informowany o plikach przez nazwy, które mają wewnątrz. Polecenie
ustawione w Ustawienia → LSP jest tam używane tylko wtedy, gdy jest samą nazwą programu.

- Gdy narzędzia projektu przenoszą się do kontenera lub z powrotem, serwer uruchomiony
  po drugiej stronie jest zatrzymywany, a jego pliki otwierają się ponownie na właściwym.
- **Java**: jdtls działa wewnątrz z JDK znalezionymi tam i przechowuje swój indeks w
  `~/.cache/editora` wewnątrz, więc jest zachowywany przez kolejne uruchomienia Editory, dopóki
  istnieje kontener. *LSP: Wyczyść pamięci podręczne indeksu Javy* czyści tylko indeksy
  na tym komputerze.
- **Python**: Pyright wewnątrz dostaje środowisko wirtualne projektu pod
  nazwą, jaką ma wewnątrz, tak jak na zdalnym hoście.
- Pliki zmienione wewnątrz docierają do serwera tak samo jak na zdalnym hoście: gdy
  okno wraca na wierzch i co minutę, dopóki tam pozostaje.
- Serwer Astro nie działa jeszcze w kontenerze ani w dystrybucji.

## Znajdowanie pliku binarnego serwera

Aplikacja uruchomiona z GUI dziedziczy okrojony `PATH`, w którym często brakuje katalogów Homebrew, npm
i menedżerów wersji. Editora odbudowuje `PATH` z twojej powłoki
logowania oraz typowych lokalizacji instalacji przed uruchomieniem serwera, co odzyskuje
na przykład katalog bin `node` danej wersji nvm. Jeśli serwer nadal nie jest znajdowany, ustaw jego
ścieżkę bezwzględną w Ustawieniach. Szczegóły znajdziesz w sekcji [Rozwiązywanie problemów](/docs/troubleshooting#external-tools-arent-found).

## Uwagi i ograniczenia

Plik trafia do swojego serwera, gdy się wczyta, z całym tekstem w jednym
komunikacie otwarcia. Serwer nigdy nie widzi go najpierw pustego, więc plik XML nie pokazuje
przelotnego błędu „Premature end of file” podczas otwierania. Wcięcie, o którym serwer
jest informowany i którego przestrzegają szybkie poprawki i generowane pliki, jest odczytywane z pliku i
aktualizowane w trakcie edycji. Synchronizacja dokumentu jest **przyrostowa** dla serwerów, które
ją akceptują (większości z nich), z okresową pełną resynchronizacją jako zabezpieczeniem przed rozbieżnością, a kolorowanie semantyczne
przesyła tylko to, co się zmieniło, na serwerach obsługujących delty tokenów. Diagnostyka dla
plików, które nie są otwarte, jest domyślnie odrzucana, aby okno Problemy skupiało się
na tym, co edytujesz, a przełącznik całego projektu powyżej znosi to ograniczenie,
gdy tego chcesz. Java może [porządkować importy i formatować przy
zapisie](/docs/java#java-only-assists), JavaScript i TypeScript mają własne
[akcje przy zapisie](/docs/javascript-typescript#actions-on-save), a Python może
[formatować przy zapisie](/docs/python#formatting-python) za pomocą Ruff lub Black; każdy inny
język, którego serwer formatuje, może
[formatować przy zapisie serwerem języka](/docs/lsp-editing#format-on-save).

Biblioteka protokołu to **LSP 3.18 / DAP 1.70**. Dwa pola, które poszerzyła, mają wpływ na
Editorę. Komunikat diagnostyki może być znacznikami (markup), a nie zwykłym tekstem;
używany jest tekst znaczników, więc faliste podkreślenie zawsze niesie swoje wyjaśnienie.
Edycja dokumentu może być edycją **fragmentu kodu** (snippet) z symbolami zastępczymi `${1:name}`.
Editora ją **odrzuca**, zamiast ją zastosować, bo wstawienie jej jako zwykłego
tekstu zapisałoby znaczniki symboli zastępczych w twoim pliku. To ta sama
zasada „wszystko albo nic”, która już obejmuje tworzenie i usuwanie plików, a w
praktyce żaden serwer jej nie wysyła, bo Editora nie ogłasza tej
możliwości.

## Co robią serwery

- [Poruszanie się po kodzie i czytanie](/docs/lsp-navigation): przejście do definicji, odwołania, symbole, hierarchia wywołań i typów, dokumentacja po najechaniu, pomoc dotycząca sygnatury, podpowiedzi w tekście, Code Lens i diagnostyka z serwera języka.
- [Zmiana kodu przez serwer](/docs/lsp-editing): akcje kodu, szybkie poprawki, zmiana nazwy z podglądem, refaktoryzacje Javy, formatowanie oraz zakresy zwijania i zaznaczania od serwera.
