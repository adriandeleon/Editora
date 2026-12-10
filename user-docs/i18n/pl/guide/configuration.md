---
title: Konfiguracja
description: "Folder konfiguracji, settings.json, stan sesji oraz sposób ich eksportu i przywracania ustawień domyślnych."
source: 865b15f87257
---

Editora przechowuje preferencje i stan sesji w folderze konfiguracji. Większość
ustawień ma interfejs w oknie Ustawienia; wszystko pod spodem to zwykły tekst,
który możesz edytować ręcznie.

## Okno Ustawienia

Otwórz je poleceniem **Widok: Ustawienia** (`view.settings`: `Ctrl+,` w mapach
klawiszy CUA, Sublime i VS Code, `Ctrl+Alt+S` w IntelliJ, `⌘,` we wszystkich
czterech w macOS). Pasek boczny grupuje strony, każdą z ikoną przed nazwą (strony, które mają ikonę gdzie indziej w Editorze, takie jak Git czy Terminal,
używają tej samej); strona, której funkcja jest jeszcze w wersji beta (AI, Agent AI, Akcje AI, Zdalne, Synchronizacja, Serwer
MCP, Wtyczki), ma plakietkę **Beta** na pasku bocznym i obok tytułu, a GitLab, który jest na jeszcze
wcześniejszym etapie, plakietkę **Alfa**. Każdy
tytuł strony ma odnośnik **?**, który otwiera dokumentację tej strony dla
uruchomionej wersji Editory. Okno mieści się w swojej minimalnej szerokości 900 px
w każdym języku.

![Okno Ustawienia na stronie Wygląd: przyciski zakresu Użytkownik i Projekt, pole wyszukiwania, pasek boczny stron z ikonami oraz ustawienia języka, czcionki, motywu i motywu edytora nad podglądem na żywo](/screenshots/docs/settings.png "Okno Ustawienia: strony na pasku bocznym, każda ze swoją ikoną.")

- Zmiany są stosowane na bieżąco. Nie ma przycisku OK ani Zapisz, i stopka to
  mówi. Każde ustawienie jest też poleceniem w palecie; zobacz
  [Ustawienia z palety](#settings-from-the-palette).
- Za pierwszym razem okno otwiera się na środku okna edytora. Potem zostaje
  tam, gdzie je ustawisz, do końca sesji.
- Pole tekstowe jest stosowane, gdy naciśniesz Enter, gdy je opuścisz i gdy
  zamkniesz okno.
- Pole liczbowe przyjmuje liczbę całkowitą ze swojego zakresu. Liczba spoza
  zakresu albo dowolny inny tekst zostaje w polu, oznaczony na czerwono, z
  podpowiedzią podającą zakres; ustawienie zachowuje swoją wartość, dopóki nie
  poprawisz tekstu albo nie użyjesz strzałek.
- Inne dane, których nie da się użyć, takie jak lista linijek, wzorzec TODO,
  host lub port w Zdalne, adres URL rejestru wtyczek czy gałąź synchronizacji,
  też zabarwiają swoje pole na czerwono z podaniem powodu i zachowują to, co
  wpisałeś.
- Wiersze, które mają znaczenie tylko przy włączonym przełączniku, są
  przygaszone, gdy jest wyłączony, z notką „Włącz „…”, aby zmienić te
  ustawienia.” Dotyczy to każdej strony. Wyłączony przełącznik jest rysowany
  tak, by był widoczny w każdym motywie, a nieaktywny jest szary.
- Edytory list (Fragmenty kodu, Szablony, Skróty tekstowe, Narzędzia zewnętrzne i
  witryny w Zdalne) też zapisują każdą zmianę na bieżąco; tylko Makra mają
  Zapisz i Przywróć. Usunięcie wpisu z listy najpierw pyta (Usunąć „…”?), z
  Anuluj jako przyciskiem domyślnym.
- Każda lista na stronie (Skróty tekstowe, Narzędzia zewnętrzne, Makra i ich kroki,
  Szablony, Fragmenty kodu, słownik osobisty, Zaufane foldery, listy paska
  narzędzi, witryny w Zdalne, renderery typów i pozostałe) ma menu kontekstowe z
  tym, co jej przyciski robią z wierszem: Edytuj…, Zmień nazwę…, Przesuń w górę i
  w dół, Usuń, Wyłącz lub Włącz oraz Kopiuj, gdy wiersz zawiera tekst. Klawisz
  Menu lub Shift+F10 otwiera je przy zaznaczonym wierszu. Polecenia **Lista**
  (*Lista: Otwórz*, *Lista: Kopiuj*, *Lista: Zmień nazwę…*, *Lista: Włącz lub
  wyłącz*, *Lista: Usuń*, *Lista: Przesuń w górę*, *Lista: Przesuń w dół*) robią
  to samo z palety lub z własnego klawisza, najpierw wysuwając okno Ustawienia na
  wierzch.
- Przyciski i odnośniki okna, które wykonują działania, też są poleceniami, na
  przykład **Ustawienia: Przywróć wszystkie domyślne…**, **Ustawienia: Przywróć
  kopię zapasową ustawień…**, **Ustawienia: Otwórz pomoc dla pokazanej strony** i
  **Ustawienia: Przełącz tylko zmodyfikowane**.
- Strona Edytor jest podzielona na Wyświetlanie, Edycja, Schowek, Wcięcia i
  Zapisywanie, a po nich Wydajność, Dzienniki, CSV, Podglądy plików oraz Eksport i
  drukowanie. Aktualizacje, Zaufane foldery i
  [Pokaż dziennik aplikacji…](/docs/troubleshooting#seeing-errors-in-a-packaged-build)
  są na stronie Zaawansowane.
- **Język** na stronie Wygląd ustawia język interfejsu:
  **Automatycznie (system)**, który podąża za językiem systemu, a w razie potrzeby
  wraca do angielskiego, albo angielski, hiszpański, francuski, niemiecki, włoski,
  portugalski, niderlandzki, polski, rosyjski, chiński uproszczony lub hindi. Każde
  menu, okno dialogowe i komunikat jest przetłumaczone na każdy z nich. Hindi
  używa czcionki dołączonej do Editory; chiński jest rysowany systemową czcionką
  chińską.
- Kilka ustawień działa dopiero przy uruchomieniu Editory: **Język** na
  stronie Wygląd, scalanie paska menu z paskiem tytułu oraz włączanie i
  wyłączanie wtyczek. Gdy zmienisz któreś z nich, jego wiersz informuje, że
  zadziała po ponownym uruchomieniu, a stopka mówi „Uruchom Editorę ponownie, aby
  zastosować N zmian.” z przyciskiem **Uruchom ponownie teraz**. Uruchom ponownie
  teraz albo **Aplikacja:
  Uruchom ponownie** (`app.restart`) w palecie zamyka program w zwykły sposób,
  pytając o niezapisane pliki, i uruchamia Editorę ponownie; anulowanie
  zamykania anuluje ponowne uruchomienie.

### Ustawienia z palety

Każde ustawienie można zmienić bez otwierania okna. Większość stron ma
polecenie, które wyświetla ustawienia strony po nazwie z ich wartościami: wybierz
jedno, aby je przełączyć, wybrać jedną z jego opcji albo wpisać wartość.

| Polecenie | Obejmuje |
| --- | --- |
| **Terminal: Zmień ustawienie…** | Powłokę, motyw, rozmiar tekstu, kursor, powiadomienia na pulpicie i resztę strony Terminal |
| **Debugowanie: Zmień ustawienie…** | Stronę Debugowanie |
| **LSP: Zmień ustawienie języka…** | ShellCheck i shfmt, formatowanie XML i HTML, ESLint i formatery, działania przy zapisie |
| **Budowanie: Zmień ustawienie…** | Polecenie każdego narzędzia budowania, domyślny JDK Mavena, Node.js, budowanie przed uruchomieniem |
| **Szyfrowanie: Zmień ustawienie…** | Stronę Szyfrowanie |
| **Synchronizacja ustawień: Zmień ustawienie…** | Stronę Synchronizacja |
| **Web: Zmień ustawienie…** | Skrypty klienta HTTP i przeglądarkę, którą otwiera |
| **Edytor: Zmień ustawienie PDF…** | Orientację, marginesy i rozmiar czcionki kodu w eksportowanych i drukowanych plikach PDF |

Ustawienia, które stoją osobno, mają własne polecenie, między innymi **Widok:
Przełącz podgląd pliku…**, **Widok: Przełącz zawijanie wierszy w prozie**,
**Widok: Przełącz żarówkę szybkich poprawek**, **Widok: Przełącz licznik
problemów**, **GitHub: Ustaw polecenie gh…**, **Zdalne: Ustaw silnik
kontenerów…**, **Sprawdzanie pisowni: Ustaw język domyślny…**, **AI: Ustaw klucz
API…** (wpisywany w pole z kropkami), **Agent AI: Ustaw polecenie klienta…** i
**Markdown Lint: Ustaw ważność reguły…**.

Każde z nich zapisuje to, co zapisałby jego wiersz w Ustawieniach, a otwarte okno
Ustawienia od razu pokazuje zmianę. Pytanie przed wklejeniem kilku wierszy do
terminala nie ma polecenia: chroni cię, więc wyłącza je tylko jego wiersz.

### Zmienione ustawienia

Wiersz, którego wartość różni się od domyślnej, ma znacznik przy krawędzi
początkowej, a czytnik ekranu odczytuje go jako „Zmienione”. Pasek boczny
pokazuje obok każdej strony, ile jej ustawień różni się od domyślnych.

Zmieniony wiersz ma odnośnik **Przywróć domyślną** pod swoim tekstem i taką samą
pozycję w menu kontekstowym. Przywraca on wartości domyślne ustawień tego
wiersza i nie rusza pozostałych wierszy. Klucze API i limity Historii lokalnej
nigdy nie są oznaczane ani przywracane wiersz po wierszu. Wiersz przywrócony
przez pomyłkę wraca dzięki
[Edycja: Cofnij ostatnie usunięcie](/docs/undo-history#undo-last-removal),
uruchomionemu z okna edytora.

Przełącznik **Zmienione** obok pola wyszukiwania pokazuje tylko ustawienia, które
różnią się od domyślnych; wpisanie `@modified` w wyszukiwaniu działa tak samo.
Wiersz, któremu przywrócisz wartość domyślną, znika z listy.

W oknie projektu przełącznik **Edytuj ustawienia dla Wszystkie projekty | Ten
projekt: nazwa** u góry okna wybiera, czyje ustawienia edytują strony; zobacz
[Wewnątrz projektu](#inside-a-project).

![Okno Ustawienia z włączonym Zmienione: strona Edytor pokazuje tylko swoje cztery zmienione ustawienia, wyłączone Pokaż minimapę i Przypięte przewijanie, włączone Zawijaj długie wiersze w kodzie i Rozmiar tabulacji 2, każde z Przywróć domyślną, a kategorie bez zmian są przygaszone na pasku bocznym](/screenshots/docs/settings-changed.png "Ustawienia przefiltrowane do zmienionych przez ciebie wartości.")

### Wyszukiwanie

Pole wyszukiwania u góry paska bocznego znajduje ustawienie po tytule, opisie,
nazwie karty i strony, opcjach listy i dodatkowych słowach kluczowych. Każde
wpisane słowo musi wystąpić, w dowolnej kolejności. Strony bez dopasowania są
przygaszone na pasku bocznym, a wiersze, których tytuł lub opis pasuje, są
zabarwione.

Otwiera się strona z najlepszym dopasowaniem. Dopasowanie w tytule wiersza liczy
się bardziej niż w opisie lub słowach kluczowych, a całe słowo bardziej niż jego
część; słowa, które nazywają stronę (*keymaps*, *build tools*), otwierają tę
stronę. Niektóre ustawienia można znaleźć także pod innymi nazwami: *zoom*
znajduje Rozmiar czcionki, *line endings* i *crlf* wiersz EditorConfig (end of
line), *encoding* jego charset, *hotkey* i *keybinding* skróty klawiszowe,
*colour scheme* motywy, *soft wrap* wiersze zawijania, a *gutter* numery
wierszy. Nazwa polecenia znajduje stronę Mapy klawiszy i wpisuje twoje słowa do
jej filtra skrótów.

- `Ctrl+F` (`Cmd+F` w macOS) przenosi do pola wyszukiwania z dowolnego miejsca w
  oknie. Wpisanie litery lub cyfry, gdy pasek boczny ma fokus, rozpoczyna
  wyszukiwanie, a strzałka w dół w polu wyszukiwania wraca do paska bocznego.
- Escape czyści wyszukiwanie; drugi Escape zamyka okno.
- `@modified` w polu wyszukiwania pokazuje tylko zmienione przez ciebie
  ustawienia; zobacz [Zmienione ustawienia](#settings-you-changed).
- Polecenie, które otwiera Ustawienia na konkretnej stronie, takie jak
  **Fragment kodu: Zarządzaj…** lub **Synchronizacja ustawień: Skonfiguruj…**,
  najpierw czyści wyszukiwanie. Ponowne otwarcie okna zachowuje ostatnie
  wyszukiwanie, zaznaczone, więc pisanie je zastępuje.

## Katalog konfiguracji

Folder jest wybierany według tej kolejności:

| Źródło | Położenie |
| --- | --- |
| `--config-dir <path>` (CLI) | ta ścieżka |
| flaga `--dev` | `~/.editora-dev/` |
| `EDITORA_CONFIG_DIR` (zmienna środowiskowa) | ta ścieżka |
| domyślnie | `~/.editora/` |

`--dev` ma pierwszeństwo przed zmienną, więc uruchomienie deweloperskie nigdy nie
używa twojego codziennego folderu; aby uruchomić instancję deweloperską na innym
folderze, wskaż go przez `--config-dir`.

`~` to twój katalog domowy; w Windows to `%USERPROFILE%`, więc domyślny
folder to `%USERPROFILE%\.editora`.

Użyj `--dev`, aby uruchomić instancję deweloperską, która nigdy nie dotyka twoich
codziennych ustawień ani sesji. Bieżąca ścieżka jest pokazana w **O programie
Editora**. Wszystkie flagi opisuje
[przegląd wiersza poleceń](/docs/cli).

### Dwa edytory na jednym folderze konfiguracji

Drugie uruchomienie zwykle trafia do edytora, który już działa na tym samym
folderze konfiguracji, więc jeden folder ma jeden proces. Uruchomienie kolejnego z
[`--new-instance`](/docs/cli#one-editor-not-two) daje dwa procesy, które
współdzielą folder. To bezpieczne: każdy zapisuje tylko to, co zmienił, więc
ustawienia, sesje, projekty, notatki, zakładki, punkty przerwania, makra, słownik
i Historia lokalna z obu są zachowywane.

Drugi proces pokazuje jednorazową informację na pasku stanu. Zmiana wprowadzona
w jednym procesie pojawia się w drugim dopiero po jego ponownym uruchomieniu, a
gdy oba zmieniają to samo ustawienie lub wpis, wygrywa ten zapisany jako ostatni.
[Synchronizacja ustawień](/docs/settings-sync) działa tylko w pierwszym procesie.

## Pliki

| Plik | Zawiera |
| --- | --- |
| `settings.json` | Preferencje: czcionkę, motyw, mapę klawiszy, rozmiar tabulacji, opcje widoku, autozapis, nadpisane skróty klawiszowe. Nigdy kluczy API dla AI |
| `workspace-state.json` | Sesję okna bez projektu: otwarte pliki, zwinięcia, układ okien narzędzi, położenie i rozmiar okna oraz [interpreter Pythona](/docs/python#the-python-interpreter) wybrany dla luźnych plików |
| `windows/<id>.json` | Sesję każdego dodatkowego okna bez projektu |
| `recent-files.json` | Listę ostatnich plików |
| `search-history.json` | Twoje ostatnie zapytania w [Znajdź w plikach](/docs/navigation#find-in-files) |
| `agent-sessions.json` | Twoje ostatnie czaty z [Agentem AI](/docs/ai#ai-agent), aby można było je wznowić. Tytuł każdego pochodzi z jego pierwszego polecenia |
| `projects.json` + `projects/<id>.json` | Indeks projektów i sesję każdego projektu, w tym [interpreter Pythona](/docs/python#the-python-interpreter) wybrany dla niego |
| `bookmarks.json` | Zakładki (dla każdego projektu) |
| `notes.json` | Notatki osobiste (dla każdego projektu) |
| `reviews.json` | Wątki [przeglądu kodu](/docs/code-review) (dla każdego repozytorium) |
| `breakpoints.json` | Punkty przerwania debugera (dla każdego projektu) |
| `debug-adapters.json` | Twoje własne [adaptery debugowania](/docs/debugging-adapters#debug-adapters-of-your-own), otwierane przez **Debugowanie: Edytuj adaptery debugowania** |
| `languages.json`, `grammars/*.json` | Twoje własne [języki](/docs/languages#languages-of-your-own) i ich gramatyki TextMate, otwierane przez **Języki: Edytuj własne języki** |
| `language-servers.json` | Twoje własne [serwery języka](/docs/lsp#language-servers-of-your-own), otwierane przez **LSP: Edytuj serwery języka** |
| `connections.json` | Zapisane połączenia SFTP (bez sekretów), z informacją, czy każdy host może [uruchamiać polecenia](/docs/remote), jego polecenia narzędzi oraz które kontenery i dystrybucje WSL mogą uruchamiać narzędzia projektu |
| `plugins.json` + `plugins/<id>/` | Włączone wtyczki i ich foldery |
| `dictionary.txt` | Dodane przez ciebie słowa do sprawdzania pisowni |
| `macros.json` | Zapisane makra klawiaturowe (format w wersji 2; starszy plik jest konwertowany przy odczycie, a jego skróty klawiszowe są zachowywane) |
| `abbreviations.json` | Twoje skróty tekstowe |
| `trusted-folders.json` | Foldery, którym zaufałeś: mogą uruchamiać swoje budowania, ustawienia projektu, narzędzia JavaScript i skrypty HTTP, a serwery języka mogą wczytywać ich budowania ([na co pozwala zaufanie](/docs/trusted-folders)) |
| `snippets/<lang>.json`, `templates/*.json` | Twoje fragmenty kodu i szablony plików |
| `themes/*.css`, `editor-themes/*.css` | Twoje [własne motywy](/docs/themes-fonts) |
| `history/` | [Historia lokalna](/docs/local-history) |
| `http-history/` | Ostatnie odpowiedzi [klienta HTTP](/docs/http-client) i wybrane środowisko dla każdego pliku `.http` |
| `keys/secrets.enc` + `keys/secrets.key` | Klucze API dla AI, zaszyfrowane AES-256-GCM, tylko tam, gdzie nie odpowiada żaden systemowy pęk kluczy (zobacz [gdzie przechowywane są klucze API](/docs/ai#where-api-keys-are-kept)). Eksport ustawień pomija ten folder |
| `cache/` | Dane, które Editora pobiera lub buduje i może odbudować: schematy XML, katalog archetypów Mavena, skompilowane skrypty Kotlin, mechanizm uruchamiania skryptów klienta HTTP. Eksport ustawień go pomija |

Preferencje, sesje i pliki list są w formacie **JSON**. Jeśli brakuje
`settings.json`, Editora automatycznie konwertuje istniejący `settings.toml`. Gdy
zastępczy plik JSON zostanie bezpiecznie zapisany, stary plik otrzymuje nazwę
`settings.toml.migrated` i jest zachowywany, bo plik JSON nie przenosi jego
komentarzy.

### Kopie bezpieczeństwa

Te foldery i pliki zawierają kopie, które Editora tworzy, zanim coś zastąpi.
Powstają tylko w razie potrzeby.

| Ścieżka | Zawiera |
| --- | --- |
| `recovery/` | Tekst kart z niezapisanymi zmianami, na potrzeby [odzyskiwania po awarii](/docs/undo-history#crash-recovery). Usuwany, gdy zapisujesz lub zamykasz |
| `save-backups/` | Poprzednią zawartość pliku nadpisywanego w miejscu, do zakończenia zapisu. Kopia pozostawiona przez przerwany zapis jest proponowana przy następnym uruchomieniu |
| `line-ending-originals/` | Oryginalne bajty ostatnich 30 plików, których [mieszane znaki końca wiersza](/docs/editorconfig#files-with-mixed-line-endings) zostały przepisane przy zapisie |
| `sync/` | Kopię roboczą [synchronizacji ustawień](/docs/settings-sync) (`sync/repo/`) i kopie plików zastąpionych przez synchronizację (`sync/backups/`) |
| `settings.json.before-reset-<date>.bak` | Preferencje sprzed **Przywróć domyślne** lub **Przywróć z kopii zapasowej…** |
| `backups/config.before-import-<date>.zip` | Całą konfigurację sprzed **Importuj konfigurację…**, łącznie z historią HTTP (nigdy kluczy API dla AI), czytelną tylko dla ciebie |
| `<name>.v<n>.bak` | Plik zapisany przez nowszą Editorę, odłożony na bok przez starszą (zobacz [Wersjonowanie schematu](#schema-versioning)) |
| `<name>.corrupt.bak` | Plik konfiguracji, który przy odczycie był pusty, uszkodzony lub nie był poprawnym UTF-8 |

Plik konfiguracji, którego nie da się odczytać, nigdy nie jest po cichu
zastępowany wartościami domyślnymi: oryginał jest kopiowany do
`<name>.corrupt.bak`, a problem zgłaszany na pasku stanu przy uruchomieniu.

### Wewnątrz projektu

Te pliki leżą w samym projekcie, a nie w twoim katalogu konfiguracji, więc
można je zatwierdzić w repozytorium i udostępnić:

| Plik | Zawiera |
| --- | --- |
| `.editora/settings.json` | Własne wartości tego projektu dotyczące edycji jego plików, jego polecenia budowania, programy debugerów i serwery języka (lista poniżej) |
| `.editora/run-configurations.json` | [Konfiguracje uruchomienia](/docs/run-debug) wyeksportowane dla zespołu |
| `.editora/debug-adapters.json` | Własne [adaptery debugowania](/docs/debugging-adapters#debug-adapters-of-your-own) projektu, używane, gdy folder jest zaufany |

Plik `.editora/settings.json` projektu może ustawić tylko te pozycje:

| Ustawienie | W pliku |
| --- | --- |
| Styl wcięć (wykrywanie, spacje lub tabulatory) i rozmiar tabulacji (od 1 do 16) | `editor` → `indentStyle`, `tabSize` |
| Linijki i linijki według języka (kolumny od 1 do 1000) | `editor` → `rulers`, `languageRulers` |
| Zawijanie długich wierszy w kodzie oraz w Markdown i zwykłym tekście | `editor` → `wordWrap`, `wordWrapProse` |
| Usuwanie końcowych białych znaków przy zapisie i kończenie plików znakiem nowego wiersza przy zapisie | `editor` → `trimTrailingWhitespace`, `insertFinalNewline` |
| Język sprawdzania pisowni (`en_US`, `en_GB`, `es`, `es_MX` lub `fr`) | `editor` → `spellLanguage` |
| Polecenie uruchamiane przez każde narzędzie budowania (Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, Clojure, Leiningen, Babashka) | `buildCommands`, według narzędzia |
| Program debugerów Java, Python, JavaScript, Go, Rust, C#, Ruby i PHP oraz GDB | `debugTools`, według debugera |
| Który serwer języka uruchamiać dla języka i czy go uruchamiać | `lspCommands`, `lspEnabled`, według serwera |
| [Opcje serwera Bash](/docs/shell#bash-server-options) | `bashIde` |
| [Opcje serwera HTML](/docs/html-language-server#settings--lsp--html) (nazwy `html.*` z VS Code) | `html` albo kropkowane klucze `html.…` z VS Code na najwyższym poziomie |

```json
{
  "version": 2,
  "editor": { "tabSize": 2, "rulers": [100], "trimTrailingWhitespace": true },
  "buildCommands": { "maven": "./mvnw" },
  "lspEnabled": { "rust": false }
}
```

Wygląd, mapa klawiszy i czcionki pozostają osobiste, bo pobranie repozytorium
nie powinno przestawiać komuś edytora. Usuwanie końcowych białych znaków i
końcowy znak nowego wiersza istnieją tylko na poziomie projektu: dla ciebie
samego są pozostawione `.editorconfig`. Wartość spoza zakresu jest ignorowana,
a nie dopasowywana.

- **Zaufanie.** Wartości projektu są stosowane dopiero, gdy zaufasz folderowi
  (*Projekt: Zaufaj ustawieniom tego projektu*, `lsp.trustProjectSettings`, albo
  **Zaufaj folderowi…** w Ustawieniach). Bez zaufania projekt nadal może
  wyłączyć serwer języka, bo to tylko ogranicza to, co się uruchamia, ustawić
  opcje serwera Bash poza ścieżkami jego programów i serwerem explainshell oraz
  ustawić opcje serwera HTML, a żadne z nich nie uruchamia programu.
- **`.editorconfig` wygrywa** tam, gdzie coś określa: wartości projektu zastępują
  twoje, a reguły `.editorconfig` dla pliku nadal mają pierwszeństwo.
- **W Ustawieniach.** W oknie projektu górna część Ustawień brzmi **Edytuj
  ustawienia dla Wszystkie projekty | Ten projekt: nazwa**. *Ten projekt* podaje
  nazwę projektu (tę, którą pokazuje tytuł okna, z folderem w podpowiedzi);
  podpowiedź *Wszystkie projekty* mówi, że ustawienie obowiązuje w każdym oknie,
  chyba że projekt ustawia własne. Gdy wybrany jest **Ten projekt**, pasek jest
  zabarwiony, okno ma tytuł *Ustawienia — Projekt: nazwa*, a notka pod paskiem
  podaje nazwę projektu i plik `.editora/settings.json`, do którego trafiają
  zmiany. W **Wszystkie projekty** każdy wiersz edytuje twoje własne ustawienia,
  a wiersz, który ustawia projekt, mówi „Nadpisane przez ten projekt”. W **Ten
  projekt** można zmieniać tylko wiersze wymienione powyżej; każdy pokazuje
  wartość projektu albo twoją jako punkt wyjścia, a zmiana jest zapisywana do
  pliku projektu z zachowaniem reszty jego zawartości. Wiersz, który ustawia
  projekt, mówi „Ustawione dla tego projektu” i ma **Użyj mojego ustawienia**, które
  usuwa wartość projektu. Dopóki folder nie jest zaufany, pasek to mówi i ma
  **Zaufaj folderowi…**, a wiersze mówią, że wartość nie jest stosowana, dopóki
  folder nie zostanie zaufany.
- Pliku zapisanego przez nowszą Editorę nie zmienia się z Ustawień; edytuj go
  jako plik. Plik projektu zdalnego nie jest odczytywany.

**Projekt: Edytuj ustawienia projektu…** (`project.editSettings`) tworzy plik z
przykładem. Istniejący plik TOML projektu nadal jest czytelny i zostaje
przekonwertowany, gdy otworzysz **Edytuj ustawienia projektu**. Zobacz
[projekty](/docs/workspace#settings-a-project-can-commit).

## Preferencje (settings.json)

Edytuj w oknie Ustawienia albo bezpośrednio:

```json
{
  "fontFamily": "JetBrains Mono",
  "fontSize": 14,
  "theme": "Editora Dark",
  "tabSize": 4,
  "autoSave": "afterDelay"
}
```

`autoSave` przyjmuje `off`, `afterDelay` lub `onFocusChange`. Powiększenie tekstu
jest przechowywane osobno jako `fontZoom` (zmieniane przez `C-=` / `C--` / `C-0`
lub Ctrl+kółko myszy). Gdy nie wynosi 100%, strona Wygląd to mówi i pokazuje
odnośnik **Przywróć powiększenie**.

### Ręczna edycja settings.json

Odnośnik **Ścieżka:** na stronie Zaawansowane otwiera `settings.json` w karcie
edytora. Zapisanie go tam od razu stosuje go we wszystkich oknach, łącznie z
oknami Ustawienia, a pasek stanu mówi „Zastosowano zapisany plik settings.json.”
Plik, który nie jest poprawnym JSON, niczego nie stosuje; popraw go i zapisz
ponownie. Zmiany wprowadzone innym programem są stosowane przy następnym
uruchomieniu Editory.

Pod ścieżką strona Zaawansowane wymienia wartości, które nie są używane tak, jak
je zapisano:

- klucz, który nie jest ustawieniem: jest ignorowany i usuwany przy następnym zapisie;
- wartość złego typu: używana jest wartość domyślna;
- wartość, którą dopasowano do zakresu, na przykład rozmiar czcionki -5, użyty jako 6.

### Kontenery

`containerEngine` to polecenie, które Editora uruchamia dla projektu, którego
[narzędzia działają w kontenerze](/docs/remote#tools-in-a-container): puste
(domyślnie) oznacza `docker`; `podman` też działa, podobnie jak wiersz polecenia
taki jak `flatpak-spawn --host docker`. To pole **Silnik kontenerów** w
Ustawienia → Zdalne. `containerBindings` pamięta kontener wybrany dla każdego
folderu projektu poleceniem *Kontenery: Uruchamiaj narzędzia tego projektu w
kontenerze…*, od ścieżki folderu do nazwy kontenera; *Kontenery: Uruchamiaj
narzędzia tego projektu tutaj* usuwa wpis folderu. To, czy kontener lub
dystrybucja WSL może uruchamiać narzędzia projektu, jest przechowywane w
`connections.json`, razem z odpowiedziami hostów.

### Narzędzia JavaScript i TypeScript

`nodePath` to Node.js, którego używają uruchamianie, konfiguracje uruchomienia,
debugowanie, skrypty pakietów, serwery języka i skrypty HTTP. To pole
**Node.js** na osobnej karcie w **Ustawienia → Narzędzia budowania**, obok npm.
Puste (domyślnie) oznacza wybór automatyczny: wersja z `.nvmrc` lub
`.node-version` projektu, gdy nvm ją ma, a w przeciwnym razie `node` z PATH.

ESLint i formatowanie to wiersze **ESLint i formatowanie** na karcie TypeScript
w **Ustawienia → LSP**. ESLint, Prettier i Biome działają tylko w zaufanym
folderze:

| Klucz | Wiersz w Ustawieniach | Domyślnie |
| --- | --- | --- |
| `eslintEnabled` | Sprawdzaj za pomocą ESLint | `true` |
| `jsFormatter` | Formater: `auto` (Automatycznie), `prettier`, `biome` lub `server` (Serwer TypeScript) | `auto` |
| `jsOrganizeImportsOnSave` | Porządkuj importy przy zapisie | `false` |
| `eslintFixOnSave` | Stosuj poprawki ESLint przy zapisie | `false` |
| `jsFormatOnSave` | Formatuj przy zapisie | `false` |

**Automatycznie** formatuje własnym Prettierem lub Biome projektu, gdy go ma, a w
przeciwnym razie serwerem TypeScript. Trzy działania przy zapisie są wykonywane
w tej kolejności po zapisie wykonanym przez ciebie, nigdy po autozapisie. Gdy
zmienią plik, jest on zapisywany ponownie, a ich zmiany cofają się jako jeden
krok. Zobacz [Serwery języka (LSP)](/docs/lsp).

### Python

Ustawienia Pythona są na karcie **Python** w **Ustawienia → LSP**. Karta
pozostaje edytowalna przy wyłączonych serwerach języka i debugowaniu, bo
uruchamianie i testy też używają interpretera:

| Klucz | Wiersz w Ustawieniach | Domyślnie |
| --- | --- | --- |
| `pythonDebugCommand` | Interpreter Pythona (zapasowy dla uruchamiania, debugowania i inteligencji kodu) | puste (pierwszy Python w `PATH`) |
| `pythonFormatOnSave` | Formatuj przy zapisie (Ruff/Black) | `false` |

Ten interpreter jest zapasowy: używa się go, gdy projekt nie ma środowiska
wirtualnego (`.venv` lub `venv`) i nie wybrano dla niego żadnego. Działa ścieżka
albo sama nazwa, taka jak `python3.12`; sama nazwa jest wyszukiwana w `PATH`, tak
samo dla uruchamiania i debugowania, jak i dla Pyright. Przycisk **Wybierz…** na
karcie uruchamia **Python: Wybierz interpreter** (`python.selectInterpreter`),
który wybiera interpreter dla projektu okna; ten wybór jest przechowywany z sesją
projektu, a nie w `settings.json`. Zobacz
[Interpreter Pythona](/docs/python#the-python-interpreter).

**Formatuj przy zapisie (Ruff/Black)** formatuje plik Pythona za pomocą Ruff lub
Black (najpierw własnych narzędzi projektu) po zapisie wykonanym przez ciebie i
zapisuje go ponownie, gdy to go zmieniło. Autozapis nie formatuje.

### Debugowanie Javy

Ustawienia debugera Javy są na karcie **Java** w **Ustawienia →
Debugowanie**:

| Klucz | Wiersz w Ustawieniach | Domyślnie |
| --- | --- | --- |
| `debugHotCodeReplace` | Stosuj zmiany kodu w uruchomionym programie Java: `auto` (Przy zapisie), `manual` (Tylko przez Debugowanie: Zastosuj zmiany kodu) lub `off` (Nigdy) | `auto` |
| `debugStepFilters` | Wejdź do pomija klasy JDK i metody syntetyczne | `true` |
| `debugShowStatics` | Pokaż pola statyczne w zmiennych | `true` |
| `debugShowToString` | Pokaż wartości toString() | `true` |
| `debugSuspendAllThreads` | Wstrzymuj wszystkie wątki, gdy jeden się zatrzyma | `false` |
| `debugExceptionTypes` | Punkty przerwania na wyjątkach: tylko te klasy (oddzielone przecinkami) | puste (każdy wyjątek) |

**Pokaż wartości toString()** pokazuje, co zwraca `toString()` każdego obiektu,
co przy każdym zatrzymaniu uruchamia kod twojego programu; po wyłączeniu obiekty
wyglądają jak `Type@id`. Działa od następnej sesji debugowania. Zobacz
[Podgląd wartości](/docs/debugging-values#inspecting-values).

**Wstrzymuj wszystkie wątki, gdy jeden się zatrzyma** sprawia, że punkt
przerwania, wyjątek lub krok zatrzymuje każdy wątek programu, a Kontynuuj wznawia
je wszystkie; po wyłączeniu zatrzymuje się tylko wątek, który go napotkał. Działa
od następnej sesji debugowania. Zobacz
[Wątki w programie Java](/docs/java#threads-in-a-java-program).

### Debugowanie Pythona

Karta **Python** w **Ustawienia → Debugowanie** zawiera:

| Klucz | Wiersz w Ustawieniach | Domyślnie |
| --- | --- | --- |
| `debugPythonSubprocesses` | Debuguj podprocesy Pythona | `true` |
| `debugPythonTemplates` | Punkty przerwania w szablonach: `auto` (Automatycznie), `on` (Django i Jinja) lub `off` (Wyłączone) | `auto` |

Po włączeniu proces uruchomiony przez debugowany program w Pythonie
(`multiprocessing`, podproces Pythona) też jest debugowany, we własnej sesji; po
wyłączeniu działa bez debugera. **Punkty przerwania w szablonach** sprawiają, że
punkt przerwania w szablonie Django lub Jinja zatrzymuje się na swoim wierszu;
Automatycznie włącza je dla projektu, który używa Django lub Jinja. Zobacz
[Debugowanie Pythona](/docs/python#debugging).

### Debugowanie Go

Wiersze **Gorutyny Go** w **Ustawienia → Debugowanie** określają, które
gorutyny wyświetla widok Wątki:

| Klucz | Wiersz w Ustawieniach | Domyślnie |
| --- | --- | --- |
| `debugGoHideRuntimeGoroutines` | Ukryj gorutyny środowiska uruchomieniowego | `true` |
| `debugGoPprofLabels` | Etykiety pprof w nazwach (`*` dla każdej etykiety albo klucze takie jak `job, region`) | `*` |
| `debugGoGoroutineFilter` | Filtr gorutyn, w składni Delve (`-with label job=*`) | puste (każda gorutyna) |

Zobacz [Gorutyny](/docs/go#goroutines).

### Obliczanie wyrażeń

**Obliczanie wyrażeń** w **Ustawienia → Debugowanie** zawiera:

| Klucz | Wiersz w Ustawieniach | Domyślnie |
| --- | --- | --- |
| `debugEvaluationTimeLimit` | Limit czasu w sekundach (`0` oznacza limit własny każdego debugera) | `10` |

GDB i debuger Pythona przerywają wywołanie w wyrażeniu po tym czasie, a program
pozostaje wstrzymany tam, gdzie był. Zobacz
[Limit czasu](/docs/debugging-values#time-limit).

### Linijki i prowadnice wcięć

To wiersze w **Ustawienia → Edytor → Wyświetlanie**:

| Klucz | Wiersz w Ustawieniach | Domyślnie |
| --- | --- | --- |
| `showColumnRuler` | Pokaż linijki | `true` |
| `rulers` | Linijki, na przykład `80, 120` (puste oznacza brak) | `[80]` |
| `languageRulers` | Linijki według języka, na przykład `java: 100; python: 79, 88` | brak |
| `showIndentGuides` | Pokaż prowadnice wcięć | `true` |

`languageRulers` przypisuje językowi własne kolumny, używane zamiast `rulers`
dla plików w tym języku; pusta lista oznacza, że ten język nie ma linijek.
Kolumny mają wartości od 1 do 1000. `max_line_length` z `.editorconfig` zastępuje
pierwszą linijkę (zobacz [EditorConfig](/docs/editorconfig#rulers-and-max_line_length)).
W trybie dużych plików prowadnice wcięć są wyłączone, niezależnie od ustawienia.

Polecenia palety, które je ustawiają, oraz to, jak rysowane są linijki i
prowadnice wcięć, opisuje sekcja
[Białe znaki i linijka kolumn](/docs/editing#whitespace-and-the-column-ruler).

```json
{
  "rulers": [80, 120],
  "languageRulers": { "java": [100], "python": [79, 88], "markdown": [] },
  "showIndentGuides": true
}
```

### Zawijanie wierszy

Dwa wiersze w **Ustawienia → Edytor → Wyświetlanie**, jeden dla kodu i jeden dla
prozy (zobacz [Zawijanie wierszy](/docs/editing#word-wrap)):

| Klucz | Wiersz w Ustawieniach | Domyślnie |
| --- | --- | --- |
| `wordWrap` | Zawijaj długie wiersze w kodzie | `false` |
| `wordWrapProse` | Zawijaj długie wiersze w Markdown i zwykłym tekście | `true` |

*Widok: Przełącz zawijanie wierszy* (`view.toggleWordWrap`) przełącza to z dwóch
ustawień, które dotyczy pliku na wierzchu.

## Wersjonowanie schematu

Każdy ustrukturyzowany plik konfiguracji zawiera `schemaVersion`. Editora automatycznie
przenosi starsze pliki na nowszą wersję przy odczycie. Plik zapisany przez
**nowszą** Editorę niż ta, którą uruchamiasz, jest kopiowany do `<name>.v<n>.bak`
i wczytywane są wartości domyślne, więc starsza wersja nigdy nie nadpisze nowszej
konfiguracji. Gdy wrócisz do nowszej wersji, przywraca ona tę kopię, o ile plik
pozostawiony na jej miejscu nadal zawiera same wartości domyślne.

## Eksport i przywracanie

- **Eksportuj konfigurację…** (Ustawienia → Zaawansowane albo `config.export`)
  pakuje aktywny folder konfiguracji do archiwum ZIP z sygnaturą czasową w twoim
  katalogu domowym. Kopie zapasowe `.bak` i zainstalowane wtyczki są
  uwzględniane. Historia lokalna jest pomijana, bo zawiera tekst twoich plików, a
  nie konfigurację. Okno dialogowe pyta przed eksportem, gdy jest coś poufnego do
  pominięcia:
  - Klucze API dla AI nigdy nie są eksportowane: ani systemowy pęk kluczy, ani
    zaszyfrowany folder `keys/`, który przechowuje je tam, gdzie nie ma pęku
    kluczy (zobacz
    [Gdzie przechowywane są klucze API](/docs/ai#where-api-keys-are-kept)).
  - Historia odpowiedzi klienta HTTP jest pomijana, chyba że zaznaczysz
    **Dołącz historię odpowiedzi HTTP**: zapisane odpowiedzi zawierają treść
    odpowiedzi i pełne adresy URL żądań, które mogą zawierać tokeny lub klucze.

  Hasło lub token w adresie URL repozytorium
  [synchronizacji ustawień](/docs/settings-sync) jest zawsze usuwane z eksportu.
  Pliki wykonawcze nigdy nie są uwzględniane: pobrane serwery języka i adaptery
  debugowania, zainstalowane ShellCheck i shfmt, Typst CLI, obszary robocze
  `jdtls`, folder `sync/`, pliki blokad, plik punktu końcowego MCP z aktywnym
  tokenem oraz dziennik sesji.
- **Przywróć domyślne** (stopka okna albo Ustawienia → Zaawansowane) najpierw
  pyta, a **Anuluj** jest przyciskiem domyślnym. Okno dialogowe wymienia, co jest
  przywracane, a co zachowywane, i podaje nazwę kopii zapasowej, którą zaraz
  zapisze.
  - Przywracane: wygląd, ustawienia edytora i języka, wybór mapy klawiszy (z
    powrotem na Emacs), polecenia narzędzi i serwerów, opcje AI i serwerów
    języka, narzędzia zewnętrzne, wzorce TODO, układ paska narzędzi i wtyczki
    (wyłączane).
  - Zachowywane: klucze API dla AI, połączenie synchronizacji, zapisane witryny w
    Zdalne, powiększenie tekstu, twoje własne skróty klawiszowe (przechowywane z
    mapą klawiszy, w której je utworzyłeś; skróty makr, narzędzi zewnętrznych i
    konfiguracji uruchomienia przechodzą do domyślnej mapy klawiszy), fragmenty
    kodu, szablony, skróty tekstowe, makra i słownik osobisty. Limit Historii
    lokalnej wyższy niż domyślny też jest zachowywany, więc przywrócenie
    ustawień domyślnych nigdy nie usuwa wersji.

  Zanim cokolwiek zostanie przywrócone, bieżące preferencje są zapisywane obok
  `settings.json` jako `settings.json.before-reset-<date>.bak`, a pasek stanu
  podaje nazwę tego pliku. Jeśli kopii nie da się zapisać, nic nie zostaje
  przywrócone.
- **Importuj konfigurację…** (Ustawienia → Zaawansowane albo *Konfiguracja:
  Importuj z archiwum ZIP*, `config.import`) odczytuje archiwum ZIP utworzone przez
  Eksportuj konfigurację. Jego okno dialogowe wymienia części: preferencje, mapę
  klawiszy i skróty klawiszowe, narzędzia zewnętrzne, fragmenty kodu, szablony
  plików, skróty tekstowe, słownik osobisty, makra, twoje własne motywy, witryny
  zdalne, zakładki, notatki i punkty przerwania oraz wtyczki. Przy każdej części
  podaje, czy archiwum ją zawiera i co by tu zastąpiła, dodała i usunęła.
  Odznacz część, aby zachować swoją. Zakładki, notatki i punkty przerwania (wskazują
  pliki ścieżkami z innego komputera) oraz wtyczki (uruchamiają kod) są na
  początku odznaczone.
  - Importowana część zastępuje twoją w całości. Pusty klucz API dla AI w
    archiwum zachowuje twój klucz, a wtyczka, której kopia w archiwum nie ma
    `data/`, zachowuje tutaj swoje dane.
  - Ustawienia bezpieczeństwa nigdy nie są importowane: obsługa wtyczek, adres
    URL rejestru wtyczek i sprawdzanie jego podpisu, obsługa MCP, jej
    zatwierdzanie edycji i poleceń oraz dozwolone przez ciebie polecenia, a także
    połączenie z IDE Claude Code pozostają takie, jak tutaj, niezależnie od
    zawartości archiwum. Okno dialogowe mówi to pod preferencjami.
  - Importowane wtyczki, które były włączone w archiwum, są włączone także tutaj,
    ale żadna z nich nie działa, dopóki ponownie nie zgodzisz się na to, co robi:
    Ustawienia → Wtyczki pokazują każdą jako *Zmieniona od jej włączenia*, a jej
    zaznaczenie pokazuje, co może robić. Aktualizacje lub usunięcia, które na
    drugim komputerze czekały na ponowne uruchomienie, nigdy nie są importowane.
  - Układy okien, ostatnie pliki, projekty, zaufane foldery i Historia lokalna
    należą do drugiego komputera i nigdy nie są importowane; okno dialogowe
    podaje, ile plików pomija.
  - Zanim cokolwiek zostanie zastąpione, twoja bieżąca konfiguracja jest
    kopiowana do `backups/` w folderze konfiguracji.
  - Preferencje, skróty klawiszowe, narzędzia zewnętrzne, fragmenty kodu,
    szablony, skróty tekstowe i słownik są stosowane od razu we wszystkich
    otwartych oknach. Makra, motywy, witryny zdalne, zakładki i wtyczki działają
    po ponownym uruchomieniu, które proponuje ostatnie okno dialogowe przyciskiem
    **Uruchom ponownie teraz**.
  - Plik, który nie jest archiwum ZIP, archiwum bez `settings.json` na
    najwyższym poziomie, wpis poza folderem konfiguracji, archiwum większe, niż
    mógłby być eksport, albo eksport z nowszej Editory jest odrzucany i nic nie
    zostaje zaimportowane.
- **Przywróć z kopii zapasowej…** (Ustawienia → Zaawansowane, obok **Przywróć
  domyślne**) wyświetla te kopie zapasowe, od najnowszej, w selektorze (pisz, aby
  filtrować, Enter, aby wybrać, Esc, aby anulować) i przywraca tę, którą wybierzesz.
  Obowiązujące ustawienia są najpierw zapisywane jako nowa kopia zapasowa, więc
  przywrócenie można cofnąć w ten sam sposób.

## Więcej

- Mapy klawiszy i zmiana przypisań: [Mapy klawiszy i skróty klawiszowe](/docs/keymaps).
- Motywy, czcionki i powiększenie: [Motywy i czcionki](/docs/themes-fonts).
- Fragmenty kodu i szablony: [Fragmenty kodu i szablony](/docs/snippets-templates).
- Te same fragmenty kodu, skróty tekstowe, szablony, słownik i skróty klawiszowe na
  każdym komputerze: [Synchronizacja ustawień](/docs/settings-sync).

Pełny opis wewnętrznego działania znajduje się w
[README](https://github.com/adriandeleon/Editora/blob/master/README.md).
