---
title: Wiersz poleceń
description: "Flagi wiersza poleceń do otwierania plików, projektów, folderów konfiguracji i trybów skupienia oraz uruchamianie plików .http z wiersza poleceń."
source: 073a67f7f622
---

Editora przyjmuje kilka argumentów wiersza poleceń. W instalatorach natywnych
przyjmuje je plik wykonywalny programu uruchamiającego; przy uruchamianiu ze
źródeł zbuduj jar i przekaż je do niego:
`java -jar target/Editora-*.jar <flags>`.

## Gdzie jest program uruchamiający?

Przykłady na tej stronie zapisują program uruchamiający jako `editora`. To, czy
takie polecenie istnieje, zależy od sposobu instalacji:

| Pakiet | Program uruchamiający |
| --- | --- |
| **Linux `.deb`** | `editora` w twoim `PATH` (link `/usr/bin/editora` do `/opt/editora/bin/editora`) |
| **Linux `.tar.gz`** | `editora` w twoim `PATH` po `./install.sh` (`~/.local/bin/editora` lub `/usr/local/bin/editora` z `sudo`); albo uruchom `./Editora/bin/Editora` na miejscu |
| **Linux `.rpm`** | `/opt/editora/bin/editora`; polecenie `editora` nie jest dodawane, więc dodaj własne dowiązanie symboliczne, jeśli go chcesz |
| **Linux `.AppImage`** | Sam plik `.AppImage`; nic nie jest dodawane do twojego `PATH` |
| **macOS `.dmg`** | Własny program uruchamiający zainstalowanej aplikacji; polecenie `editora` nie jest dodawane do twojego `PATH` |
| **macOS Homebrew cask** | Tak samo jak `.dmg`: aplikacja trafia do Applications, a polecenie `editora` nie jest dodawane do twojego `PATH` |
| **Windows `.msi`** | `editora` w twoim `PATH`: instalator dodaje do niego folder Editory (i usuwa go przy odinstalowaniu). Do poleceń wypisujących coś w terminalu użyj `editora-cli` (zobacz niżej) |
| **Fat jar** | `java -jar Editora-<version>-<platform>.jar` (wymaga JDK 25) |

W systemie Linux `bin/editora` to mały skrypt, który uruchamia aplikację
(`bin/Editora`) z `MALLOC_ARENA_MAX=2`, co powstrzymuje bibliotekę C przed
rezerwowaniem pamięci dla każdego wątku i zmniejsza zużycie pamięci przez
Editorę; wartość ustawiona przez ciebie jest zachowywana. Pozycje menu z `.deb`
i archiwum tar, polecenie `editora` i AppImage uruchamiają się przez niego;
pozycja menu z `.rpm` uruchamia `bin/Editora` bezpośrednio.

Tam, gdzie nie ma polecenia `editora`, podstaw w przykładach program
uruchamiający.

W systemie Windows `Editora.exe` jest programem okienkowym: otwiera pliki z
dowolnego terminala, ale wszystko, co wypisuje, przepada, a terminal na niego nie
czeka. Obok znajduje się konsolowy program uruchamiający,
**`editora-cli.exe`**, do poleceń, które coś wypisują: `editora-cli --version`,
`editora-cli --help` i `editora-cli http api.http` piszą do terminala i zwracają
swój kod wyjścia.

## Flagi

| Flaga | Działanie |
| --- | --- |
| `--version`, `-V`, `-v` | Wypisuje wersję i kończy działanie (bez GUI) |
| `--help`, `-h` | Wypisuje sposób użycia i kończy działanie (bez GUI) |
| `--config-dir <path>`, `--config-dir=<path>` | Używa tego folderu konfiguracji (lub ustaw `EDITORA_CONFIG_DIR`) |
| `--dev` | Używa odizolowanej konfiguracji `~/.editora-dev/` |
| `--project <dir>`, `--project=<dir>` | Otwiera ten folder jako projekt (jeśli projekty są włączone). Folder podany samodzielnie, jak w `editora .`, działa tak samo |
| `--new-file[=name]` | Otwiera nowy bufor bez nazwy (opcjonalnie z nazwą) |
| `--zen` | Uruchamia w trybie Zen (tylko na tę sesję) |
| `--expert` | Uruchamia w trybie eksperta, lżejszym trybie skupienia (tylko na tę sesję) |
| `--simple` | Uruchamia w trybie prostego interfejsu (tylko na tę sesję) |
| `--agent` | Otwiera Agenta AI w [układzie agenta](/docs/ai#agent-layout): czat zajmuje okno, a pliki, które pokazuje, otwierają się obok. Z folderem, jak w `editora --agent .`, jest to okno tego projektu |
| `--prompt <text>`, `--prompt=<text>` | Wysyła `<text>` do Agenta AI po otwarciu okna, jak w `editora --agent . --prompt "Fix the failing tests"` (implikuje `--agent`) |
| `--resume` | Ponownie otwiera ostatni czat Agenta AI w projekcie (implikuje `--agent`); z `--prompt` monit trafia do tego czatu |
| `--ade` | Otwiera ADE, okno sesji agentów (alfa), zamiast IDE; z `--project <dir>` w tym folderze. Pliki podane razem z nim nadal otwierają się w IDE. Ustawienia → Obszar roboczy → **Uruchamiaj z** wybiera okno, które otwiera zwykłe uruchomienie |
| `--minimized` | Uruchamia ADE za jego [ikoną w zasobniku](/docs/ade#the-tray-icon) albo zminimalizowane, gdy ikona jest wyłączona lub żadna się nie pojawia (oznacza też `--ade`). To właśnie wykonuje [uruchamianie przy logowaniu](/docs/ade#starting-at-login) |
| `--disable-plugins` | Uruchamia bez załadowanych wtyczek (tylko na tę sesję) |
| `--single-window[=project]` | Otwiera tylko jedno okno zamiast całego zapisanego zestawu (tylko na tę sesję) |
| `--no-session` | Otwiera tylko podane tu pliki; nie przywraca zapisanej sesji |
| `--new-instance` | Uruchamia osobny proces edytora zamiast przekazywać uruchomienie temu, który już działa na tym samym folderze konfiguracji |
| `--diff-ui LEFT RIGHT` | Otwiera pliki lub foldery w odizolowanym obszarze roboczym porównania |
| `--wait`, `-w` | Kończy się dopiero, gdy podane pliki zostaną zamknięte (zobacz [Editora jako edytor Gita](#editora-as-gits-editor)) |
| `-` | Wczytuje standardowe wejście do nowej karty (zobacz [Przekazywanie wyjścia polecenia do Editory](#piping-into-editora)) |
| `--report` | Zapisuje zanonimizowany raport o problemie (szczegóły systemu i dwa ostatnie dzienniki sesji) w bieżącym folderze i otwiera dla niego zgłoszenie GitHub, bez uruchamiania edytora (zobacz [Zgłaszanie problemu](/docs/troubleshooting#reporting-a-problem)) |
| `--` | Każdy argument po nim jest plikiem (zobacz [Otwieranie plików](#opening-files)) |

Opcja, której Editora nie definiuje, zatrzymuje uruchamianie:
`editora --config-dri /tmp/x` wypisuje `Editora: unknown option: --config-dri`
oraz informację, jak uzyskać pomoc, i kończy działanie z kodem 2, zanim otworzy
się jakiekolwiek okno, zamiast uruchomić się na twoich prawdziwych ustawieniach.
Dotyczy to także opcji z jednym myślnikiem. Opcje JVM, które program
uruchamiający może pozostawić wśród argumentów (`--add-exports`, `--add-opens`,
`-p`), są pomijane wraz z ich wartościami.

`--single-window` otwiera dokładnie jedno okno zamiast przywracać wszystkie
okna otwarte przy ostatnim zamknięciu: bez wartości otwiera okno bez projektu; z
nazwą (`--single-window=MyProject`) okno tego projektu (a jeśli żaden projekt
nie pasuje, okno bez projektu). Działa tylko na tę sesję, więc zapisany układ
wielu okien pozostaje nietknięty, a następne zwykłe uruchomienie przywraca
wszystko.

`--no-session` całkowicie pomija pliki zapisanej sesji i otwiera tylko to, co
podano w wierszu poleceń. Służy do uruchamiania z menedżera plików lub skryptu,
gdzie przywracanie ostatniej sesji tylko kosztuje czas: każdy przywrócony plik to
bufor do załadowania, a po wyświetleniu plik do podświetlenia i serwer języka do
uruchomienia — dla plików, których nie chciałeś oglądać. Działa także tylko na
tę sesję, więc zapisane karty pozostają takie, jakie były, i nie są zastępowane
otwartymi plikami.

`--disable-plugins` nie ładuje na tę sesję żadnej wtyczki, niezależnie od tego,
co mówi Ustawienia → Wtyczki, i niczego nie zapisuje: to wyjście awaryjne, gdy
wtyczka zawiesza lub psuje Editorę przy uruchamianiu. Ustawienia → Wtyczki i
Doctor informują, gdy jest włączone. Wyłącz tam wtyczkę lub ją usuń;
**Uruchom ponownie teraz** uruchamia Editorę ponownie bez tej flagi. Zobacz
[Wtyczki](/docs/plugins#if-a-plugin-breaks-startup).

## Editora jako edytor Gita

Z `--wait` (lub `-w`) polecenie kończy się dopiero wtedy, gdy otwarte przez nie pliki
zostaną zamknięte, a tego Git i inne narzędzia oczekują od edytora:

```bash
git config --global core.editor "editora --wait"
export EDITOR="editora --wait"
```

`git commit` otwiera wtedy komunikat w Editorze: napisz go, zapisz i zamknij kartę, aby
przejść dalej. Pliki otwierają się tam, gdzie przy każdym uruchomieniu, w działającym
edytorze. Jeśli żaden nie działa, zostaje uruchomiony i potem pozostaje otwarty. Przy
kilku plikach polecenie czeka na wszystkie. Zakończenie Editory także kończy czekanie.

Z `--diff-ui` czeka, aż okno porównania zostanie zamknięte, na potrzeby `git difftool`:

```bash
git config --global diff.tool editora
git config --global difftool.editora.cmd 'editora --wait --diff-ui "$LOCAL" "$REMOTE"'
```

Kod wyjścia to 0, gdy wszystko jest zamknięte, 1, gdy edytor nie mógł się uruchomić lub
zakończył działanie bez zamknięcia plików (na przykład po awarii), i 2 przy błędzie
użycia, takim jak `--wait` bez niczego, na co można czekać. Ctrl+C kończy czekanie i
pozostawia kartę otwartą. `--wait` nie można łączyć z `--new-instance` ani z
`--disable-plugins`. W systemie Windows użyj `editora-cli` zamiast `editora`.

## Przekazywanie wyjścia polecenia do Editory

`-` czyta standardowe wejście:

```bash
git diff | editora -
kubectl logs -f deploy/api | editora -
```

- Gdy polecenie zakończy się w ciągu sekundy, jego wyjście otwiera się w nowej karcie o
  nazwie *stdin*, którą edytujesz i zapisujesz jak każdy niezapisany tekst.
- Gdy nadal działa albo wypisze ponad 16 MB, karta jest tylko do odczytu i śledzi je jak
  [dziennik](/docs/log-viewer): poziomy są pokolorowane, a filtr i „Śledź” działają. Jak przy
  każdym strumieniu dziennika, z bardzo długiego zostaje tylko koniec. Zamknięcie karty
  kończy polecenie.

Wejście jest czytane jako UTF-8. Dodaj `--wait`, aby polecenie zakończyło się dopiero po
zamknięciu karty. Plik, który naprawdę nazywa się `-`, otworzysz przez `editora ./-`.

## Uruchamianie plików .http

`editora http` wykonuje żądania z jednego lub kilku plików `.http` bez otwierania
okna, na potrzeby CI i skryptów, na wzór `ijhttp` od JetBrains:

```bash
editora http api.http
```

Każdy plik jest wykonywany tak, jak wykonuje go **Uruchom wszystkie** w
edytorze: jego żądania po kolei, jeden słoik ciasteczek, późniejsze żądania
czytające wcześniejsze odpowiedzi, a po odpowiedzi każdego żądania jego
kontrole `# @assert` i procedury obsługi JavaScript (zobacz
[klient HTTP](/docs/http-client-scripts)). Wypisuje każdą odpowiedź i każdy
wynik testu. Pliki środowisk są znajdowane tak samo jak w edytorze.

| Opcja | Działanie |
| --- | --- |
| `-e`, `--env <name>` | Używa środowiska `<name>` z plików środowisk |
| `--env-file <file>` | Publiczny plik środowisk (domyślnie: `http-client.env.json`, znajdowany tak jak w edytorze) |
| `--private-env-file <file>` | Prywatny plik środowisk (domyślnie: `http-client.private.env.json`) |
| `-V`, `--env-variables <name=value>` | Ustawia zmienną ponad plikami środowisk; powtórz, aby ustawić więcej |
| `-P`, `--private-env-variables <name=value>` | To samo, z wartością zamaskowaną w wypisywanym tekście |
| `-L`, `--log-level <level>` | `BASIC` (domyślnie), `HEADERS` lub `VERBOSE` (także treści) |
| `-r`, `--report[=<dir>]` | Zapisuje raport JUnit XML do `<dir>/report.xml` (domyślnie `reports`) |
| `--no-scripts` | Nie uruchamia procedur obsługi JavaScript ani skryptów przed żądaniem, które wymagają Node.js |
| `--node <path>` | Node.js, który je uruchamia (domyślnie: `node`) |
| `-h`, `--help` | Wypisuje opcje i kończy działanie |

Sekrety (`$processEnv`, `$env`, `$dotenv`) są odczytywane, a skrypty
uruchamiane bez pytania: uruchomienie polecenia jest zgodą, o którą zapytałby
edytor. Kod wyjścia to 0, gdy każde żądanie otrzymało odpowiedź i każdy test
przeszedł; 1, gdy żądanie się nie powiodło lub nie zostało wysłane, test się nie
powiódł albo procedura obsługi zatrzymała się z błędem; oraz 2 w przypadku błędu
użycia, takiego jak nieznana opcja, plik, którego nie da się odczytać, lub
środowisko niezdefiniowane w żadnym pliku środowisk. Sam status taki jak 404 nie
jest niepowodzeniem; `# @assert` określa, czego się oczekuje. W systemie Windows
uruchamiaj je jako `editora-cli http …`.

## Łączenie agenta przez MCP

`editora mcp` udostępnia [narzędzia MCP](/docs/mcp) Editory przez standardowe
wejście i wyjście, dla agenta, który uruchamia swoje serwery MCP jako programy.
Sam znajduje działający edytor, więc konfiguruje się go raz:

```bash
claude mcp add --scope user editora -- editora mcp
```

**Kopiuj polecenie połączenia** w Ustawienia → Serwer MCP kopiuje ten wiersz z
programem uruchamiającym twojej instalacji w miejscu `editora`. Polecenie nie
otwiera okna; aby narzędzia działały, Editora musi być uruchomiona z włączonym
serwerem MCP. Przekaż `--config-dir <path>` lub `--dev`, aby dotrzeć do Editory
uruchomionej z tymi flagami; bez nich `EDITORA_DEV=1` działa jak `--dev`, a
`EDITORA_CONFIG_DIR` wskazuje folder konfiguracji, tak jak w przypadku Editory.
`--root <folder>` (ścieżka bezwzględna) sprawia, że wywołania narzędzi, które nie
wskazują pliku, takie jak wyszukiwanie czy stan Git, dotyczą tego folderu zamiast
folderu okna z fokusem; przekazują go własni agenci Editory.
W systemie Windows użyj `editora-cli mcp`.

## Otwieranie plików

Przekaż jeden lub więcej plików docelowych, każdy opcjonalnie z wierszem i
kolumną:

```
editora path/to/file.txt
editora src/Main.java:42
editora notes.md:10:5
```

Każdy plik docelowy otwiera się na własnej, aktywnej karcie i przechodzi do
podanej pozycji. Pliki docelowe, `--project` i `--new-file` można łączyć, więc
jednym poleceniem otworzysz projekt i przejdziesz do pliku.

Każdy argument po `--` jest plikiem, więc `editora -- -notes.txt` otwiera plik,
którego nazwa zaczyna się od myślnika. Tam samotny `-` także jest nazwą pliku.

## Jeden edytor, nie dwa

Jeśli Editora już działa na tym samym folderze konfiguracji, drugie uruchomienie
**przekazuje się do działającego edytora i kończy działanie**. Działający proces
jest ponownie używany, wraz z jego serwerami języka i pamięcią, i nie jest
uruchamiany drugi edytor. To, co zrobi działający edytor, zależy od tego, o co
prosiło uruchomienie:

| Uruchomienie | Wynik |
| --- | --- |
| Pliki (`editora notes.md`) | Pliki otwierają się w nowym oknie albo w oknie otwartego projektu, do którego należą |
| `--project <dir>` | Otwiera się okno tego projektu albo wysuwa się na wierzch, jeśli jest już otwarte; pliki podane razem z nim otwierają się jako karty w tym oknie |
| `--new-file` | Nowy bufor otwiera się w nowym oknie |
| `--diff-ui LEFT RIGHT` | Porównanie otwiera się we własnym oknie |
| `--ade` | Otwiera się okno ADE albo wysuwa się na wierzch, jeśli jest już otwarte (także zza swojej ikony w zasobniku) |
| `--minimized` | Okno ADE otwiera się za swoją ikoną w zasobniku; już otwarte pozostaje tam, gdzie jest |
| Nic do otwarcia (`editora` lub ikona aplikacji) | Bieżące okno edytora jest wysuwane na wierzch |

Pliki otwierają się w **nowym oknie**, wysuniętym na wierzch, z zastosowanym
trybem skupienia, o który prosiłeś (na przykład `--expert`), więc pozycja
pulpitu taka jak „Editora Expert Mode” nadal otwiera się w trybie eksperta.
Okno, w którym pracowałeś, pozostaje nietknięte: pliki nie trafiają do niego jako
karty, a jego wygląd nie jest zmieniany.

Wyjątkiem jest plik, który jest **już otwarty**. Okno, w którym się znajduje,
jest wysuwane na wierzch zamiast otwierać plik po raz drugi, ponieważ dwa
niezależne bufory tego samego pliku gubią zmiany: zapisanie jednego pozostawia
drugi nieaktualnym.

Pliki w folderze projektu, który jest **otwarty w oknie**, trafiają do tego okna,
tak jak przy `code FILE` lub `idea FILE`: uruchomienie
`editora src/App.java` z terminala w projekcie otwiera go obok innych plików projektu, z
jego budowaniem, konfiguracjami uruchamiania i zaufaniem, a nie w oknie bez
projektu.

Te okna są pomijane w zapisanym układzie, więc plik otwarty z menedżera plików
nie wraca jako puste okno przy następnym uruchomieniu.

Przekazywanie istnieje, ponieważ w systemach Linux i Windows menedżer plików
przekazuje ścieżkę jako argument wiersza poleceń, co uruchamia nowy proces. Bez
przekazywania kliknięcie pliku kosztuje pełny zimny start i pozostawia w pamięci
drugi edytor. macOS nie ma tego problemu, ponieważ Finder dostarcza zdarzenie do
działającej aplikacji, a przekazywanie trafia do tej samej ścieżki kodu.

Dwa rodzaje uruchomień zawsze tworzą własny proces:

- wszystko, co przekazuje **`--new-instance`**
- `--disable-plugins`, ponieważ działający edytor ma załadowane wtyczki

Instancja jest powiązana ze swoim **katalogiem konfiguracji**. `--dev` i
`--config-dir` nie wyłączają przekazywania; wybierają folder, a więc i działający
edytor, do którego należy uruchomienie. Uruchomienie z `--dev` trafia do edytora
już działającego na `~/.editora-dev/`, nigdy do tego codziennego, a dwie sesje z
`--config-dir` pozostają niezależne. Jeśli przekazanie z jakiegokolwiek powodu
się nie powiedzie, uruchomienie startuje własny edytor.

`--new-instance` daje dwa procesy na jednym folderze konfiguracji. Żaden nie
nadpisuje ustawień ani danych drugiego, ale każdy widzi zmiany drugiego dopiero
po ponownym uruchomieniu; zobacz
[Konfiguracja](/docs/configuration#two-editors-on-one-config-folder).

## Otwieranie plików z menedżera plików

Editora rejestruje się w środowisku pulpitu jako edytor tekstu, więc pojawia się
tam, gdzie menedżer plików oferuje wybór aplikacji. To, co instalator może
zgłosić, zależy od platformy:

| Pakiet | Rejestracja |
| --- | --- |
| **Windows `.msi`** | Editora pojawia się w *Otwórz za pomocą* Eksploratora dla typów tekstowych i źródłowych, które edytuje |
| **Linux `.deb`** | Pozycja *Otwórz za pomocą* i polecenie `editora` w twoim `PATH`; ustawia też *Editora Expert Mode* jako systemowy domyślny edytor tekstu, co twój własny wybór dla użytkownika nadal zastępuje |
| **macOS `.dmg`** | *Otwórz za pomocą* w Finderze, przez typy dokumentów zadeklarowane w pakiecie aplikacji |
| **Linux `.rpm`** | Brak powiązania — uruchom `/opt/editora/bin/Editora` lub otwieraj pliki z wnętrza Editory |
| **Linux `.tar.gz`** | `install.sh` dodaje pozycję menu aplikacji i polecenie `editora` |
| **Linux `.AppImage`** | Nic nie jest rejestrowane — plik działa na miejscu |

Windows przekazuje plik wybrany w menedżerze plików aplikacji jako argument
wiersza poleceń i nic nie przypisuje rozszerzenia do Editory, chyba że zrobi to
instalator. MSI rejestruje Editorę dla tych typów i właśnie to pozwala
menedżerowi plików przekazać jej plik.

**Nie przejmuje twoich istniejących ustawień domyślnych.** W Windows 8+ wybór
użytkownika w powłoce ma pierwszeństwo przed wszystkim, co zapisze instalator,
więc typ, który już otwierasz czymś innym, nadal się tym otwiera, a Editora jest
oferowana obok. Rozszerzenie, którego nie przejmuje nic innego, otwiera się w
Editorze, co jest zamierzonym wynikiem dla typów takich jak `.tfvars`.

Lista obejmuje każde rozszerzenie, które Editora przypisuje do języka, z
wyjątkiem `.html`, `.htm`, `.xhtml` i `.svg`, pozostawionych przeglądarce i
przeglądarce obrazów. Pakiet dla Linuksa dokonuje tego samego wyboru, więc oba
instalatory zgłaszają te same typy.

## Przykłady

```bash
# A throwaway instance that won't touch your real config
editora --dev

# Open a folder as a project and jump to a line
editora --project ~/code/app src/main/java/App.java:88

# Start a quick scratch buffer in Zen mode
editora --new-file=scratch.md --zen

# Open a file in a second editor rather than the running one
editora --new-instance notes.md

# Bring the running editor to the front
editora

# What a desktop "Open With" entry passes: just these files, no saved session
editora --expert --single-window --no-session README.md
```

`--zen`, `--expert` i `--simple` wpływają tylko na bieżącą sesję; nie zmieniają
zapisanych preferencji. Flagi folderu konfiguracji opisuje strona
[Konfiguracja](/docs/configuration).
