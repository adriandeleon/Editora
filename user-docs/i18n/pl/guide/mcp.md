---
title: Serwer MCP
description: "Pozwól agentowi LLM obserwować stan edytora i uruchamiać polecenia przez wbudowany serwer Model Context Protocol."
source: e6aa0442acfb
---

Editora może uruchomić w edytorze mały serwer [Model Context Protocol](https://modelcontextprotocol.io),
dzięki któremu agent LLM (na przykład Claude Code) widzi, nad czym
pracujesz, i działa przez własne polecenia Editory. Jest **domyślnie wyłączony**
i chroniony oknem z uwagą dotyczącą bezpieczeństwa; włącz go w **Ustawienia → Serwer MCP**.

Sesje w [ADE](/docs/ade) dostają narzędzia Editory bez tego ustawienia. Gdy jest
wyłączone, serwer nadal dla nich działa, ale tylko one mogą go wywoływać: agent każdej sesji
ma własny klucz, a jego wywołania pozostają w jego własnym folderze. Klienci MCP,
których podłączasz samodzielnie, są odrzucani, dopóki nie włączysz tego ustawienia.
**Ustawienia → Agent AI → Daj agentowi narzędzia Editory** wyłącza narzędzia sesji.

## Co udostępnia

Serwer HTTP/JSON-RPC **dostępny tylko przez loopback**, z **uwierzytelnianiem tokenem typu bearer**, udostępnia
te narzędzia, w czterech grupach:

| Grupa | Narzędzia |
| --- | --- |
| **Odczyt** | `list_open_files`, `list_tabs`, `read_buffer`, `get_selection`, `get_diagnostics`, `document_symbols`, `lsp_definition`, `lsp_references`, `lsp_hover`, `workspace_symbols`, `local_history`, `test_results`, `debug_state`, `spring_beans`, `spring_mappings`, `spring_live`, `git_status`, `todo_scan`, `find_in_files`, `list_commands` |
| **Zapis** | `edit_buffer` (zamiany tekstu w stylu str-replace, które można cofnąć), `propose_edit` (ta sama zmiana, najpierw pokazana tobie do zaakceptowania lub odrzucenia), `save_buffer` |
| **Akcje** | `open_file`, `execute_command`, [`debug_test`, `debug_step`, `evaluate`, `debug_stop`, `breakpoints`](#debugging) |
| **Przegląd** | `list_review_comments`, `add_review_comment`, `reply_to_review_comment`, `resolve_review_comment` |

Czat uruchomiony przez ADE dostaje też `start_session`, `send_to_session` i
`list_sessions`, aby uruchamiać swoje [sesje poboczne](/docs/ade#side-sessions) i się z nimi komunikować,
oraz `terminal_read`, które odczytuje [panel Terminal](/docs/ade#terminal) jego
folderu: nazwy kart i ostatnie wiersze (najwyżej 400) aktywnej karty
lub wskazanej z nazwy, z ukrytymi sekretami. Tylko odczytuje; żadne narzędzie nie pisze w twoim
terminalu. Są powiązane z tym czatem tokenem w środowisku jego przekaźnika MCP,
więc klienci MCP, których podłączasz samodzielnie, nigdy ich nie widzą.

Agent może więc obserwować bieżący stan, wprowadzać **zmiany, które można cofnąć**, i sterować edytorem
przez ten sam rejestr poleceń, którego używa paleta. Serwer działa na wbudowanym
serwerze HTTP z JDK, więc nie ma nowej zależności.

Każde narzędzie mówi, czy tylko odczytuje (`readOnlyHint`), a te, które coś zmieniają,
mówią, czy zmiana może zostać utracona (`destructiveHint`): `save_buffer`
zapisuje plik, a `execute_command` może uruchomić cokolwiek, natomiast `edit_buffer` można
cofnąć i zmiana pozostaje w buforze. Agent może z tego korzystać, aby zdecydować, o co cię
zapytać przed wywołaniem narzędzia.

### Zasoby

Oprócz narzędzi serwer oferuje **zasoby**, które agent może wyświetlać, odczytywać
i obserwować:

| Zasób | Co odczytuje |
| --- | --- |
| `file:///…` | Bieżący tekst każdego pliku otwartego w oknie, łącznie z niezapisanymi zmianami |
| `editora://diagnostics` | Diagnostykę serwera języka dla każdego otwartego pliku, według ścieżki (JSON) |
| `editora://reviews` | Otwarte [wątki przeglądu](/docs/code-review) repozytorium okna (JSON) |
| `editora://git/status` | Stan Git okna: gałąź, upstream, ahead/behind, zmienione pliki (JSON) |

Zasobami są tylko otwarte pliki: pliku, który nie jest otwarty w Editorze, nie można odczytać
w ten sposób. Agent obserwujący zasoby dowiaduje się, gdy otwierasz lub zamykasz plik
oraz gdy zmienia się obserwowany plik, diagnostyka lub stan Git. Editora sprawdza
raz na sekundę i tylko wtedy, gdy agent nasłuchuje.

### Wersje protokołu

Serwer obsługuje bieżącą rewizję MCP, **2026-07-28**, oraz wcześniejsze,
od **2024-11-05** do **2025-11-25**. Agent korzystający ze starszej rewizji zaczyna
od `initialize` i dostaje rewizję, o którą poprosił; agent korzystający z bieżącej
rewizji pyta przez `server/discover`. Claude Code sam znajduje właściwą.

### Edycja i zapisywanie

`edit_buffer` zastępuje `old_text` tekstem `new_text` w otwartym buforze, przez
historię cofania edytora. Nic nie jest zapisywane na dysk aż do `save_buffer`.

- `old_text` musi być dokładnym tekstem do zastąpienia i musi występować w
  buforze raz, chyba że `replace_all` ma wartość `true`.
- Aby zastąpić cały tekst bufora, agent przekazuje
  `replace_whole_buffer: true` i nie podaje `old_text`. Zmiana z brakującym lub pustym
  `old_text` jest odrzucana, nigdy nie jest rozszerzana na cały bufor. Zastąpienie całego bufora
  jest też odrzucane, gdy bufor zmienił się od czasu, gdy agent ostatnio odczytał go
  przez `read_buffer`; agent odczytuje bufor ponownie i ponawia próbę.

### Proponowane zmiany

`propose_edit` przyjmuje argumenty `edit_buffer` i opcjonalne `reason`, a następnie
pokazuje ci zmianę, zanim zostanie wprowadzona: kartę **Propozycja** z diffem
bufora teraz i po zmianie, uzasadnieniem agenta oraz przyciskami **Odrzuć** i **Akceptuj**. Agent
czeka na twoją odpowiedź do 4 minut.

- **Akceptuj** stosuje zmianę jako jeden krok, który można cofnąć. Nic nie jest zapisywane.
- **Edytuj** pokazuje proponowany tekst w edytorze zamiast diffu, więc możesz
  go najpierw zmienić (**Pokaż diff** wraca; diff nadal pokazuje propozycję
  agenta, a notka mówi, że to twój tekst zastosuje Akceptuj). Agent
  dostaje `accepted_with_changes`, z tekstem w takiej postaci, w jakiej go zaakceptowałeś.
- **Odrzuć** wysyła agentowi to, co wpisałeś w polu obok, jeśli
  cokolwiek, aby mógł spróbować czegoś innego. Zamknięcie karty też odrzuca.
- Bez odpowiedzi w ciągu 4 minut karta się zamyka i nic się nie zmienia; agent
  dowiaduje się, że upłynął limit czasu. Propozycja z połączenia IDE Claude Code czeka do
  30 minut, bo Claude Code czeka po swojej stronie tak długo, jak wyświetla swój
  monit; Edytuj też tam działa, a Claude Code zapisuje zaakceptowany przez ciebie tekst.
- Agent, którego klient MCP obsługuje **zadania** (MCP 2025-11-25 lub
  rozszerzenie zadań 2026-07-28), od razu dostaje odpowiedź, zadanie, i później pyta
  o twoją decyzję; taka propozycja czeka do 30 minut, bo w tym czasie żadne
  żądanie nie jest otwarte. Jeśli agent anuluje zadanie, karta
  się zamyka i nic się nie zmienia. Klient bez zadań czeka jak wyżej, a
  anulowanie jego wywołania (`notifications/cancelled`) zamyka kartę w ten sam sposób.
- Gdy już klikniesz Akceptuj, zmiana jest stosowana, a agent się o tym dowiaduje:
  anulowanie, które przyjdzie później, jest odrzucane.
- Zamknięcie okna odrzuca jego otwarte propozycje, a agent dowiaduje się, że
  okno zostało zamknięte.
- Jeśli piszesz w pliku, gdy propozycja jest otwarta, Akceptuj niczego nie stosuje,
  a agent dostaje polecenie ponownego odczytania pliku: to, co wpisałeś, nigdy nie jest
  nadpisywane.

Każda zmiana agenta jest proponowana w ten sposób, chyba że wyłączysz **Ustawienia → Serwer
MCP → Pytaj przed zastosowaniem zmian agenta** (albo uruchomisz **MCP: Pytaj przed
zastosowaniem zmian agenta** z palety): `edit_buffer` także czeka na twoją odpowiedź,
a odrzucenie wraca do agenta jako błąd z twoim powodem. Opcja
jest domyślnie włączona, a aktualizacja, która to wprowadziła, włączyła ją też w istniejących
instalacjach; po wyłączeniu `edit_buffer` stosuje zmianę od razu.

![Karta Propozycja: Shelf.java: Claude Code proponuje tę zmianę w Shelf.java, bo każda suma częściowa powinna być zaokrąglana do centów, pole Dlaczego nie na powód odsyłany z Odrzuć, przyciski Edytuj, Odrzuć i Akceptuj oraz diff obok siebie jednego zmienionego wiersza](/screenshots/docs/mcp-proposed-edit.png "Zmiana zaproponowana przez agenta, czekająca na Akceptuj lub Odrzuć.")

### Polecenia uruchamiane przez agenta

Zanim `execute_command` uruchomi polecenie, Editora pyta: *Uruchomić „Git: Push” dla
Claude Code?*, z identyfikatorem polecenia. Polecenie może uruchamiać programy, zmieniać pliki
i wykonywać push, więc **Nie uruchamiaj** jest przyciskiem domyślnym.

- **Uruchom** uruchamia je ten jeden raz; o następne polecenie agenta Editora zapyta ponownie.
- **Zawsze zezwalaj** uruchamia je i zapamiętuje to polecenie: odtąd agent uruchamia je
  bez pytania. **MCP: Zapomnij zawsze dozwolone polecenia agenta**
  znów pyta o wszystkie.
- **Nie uruchamiaj**, zamknięcie pytania lub brak odpowiedzi w ciągu 4 minut nic nie uruchamia,
  a agent dostaje błąd, który o tym mówi.

Aby uruchamiać polecenia agentów bez pytania, wyłącz **Ustawienia → Serwer MCP → Pytaj
przed uruchomieniem poleceń agenta** (albo uruchom **MCP: Pytaj przed uruchomieniem poleceń
agenta**).

`save_buffer` czeka na zapis. Jego wynik to `saved` tylko wtedy, gdy plik jest
na dysku, a błąd, gdy zapis został odrzucony, nie powiódł się lub wciąż trwa.
`execute_command` zgłasza tylko, że polecenie zostało uruchomione, więc agent, który musi
wiedzieć, że zapis trafił na dysk, używa `save_buffer` zamiast uruchamiać `file.save`.

O `save_buffer` Editora nigdy nie pyta, także przy włączonym **Pytaj przed zastosowaniem zmian
agenta**. To ustawienie chroni zmiany tekstu bufora; zapis nie zmienia
tekstu, tylko zapisuje to, co bufor już zawiera: to, co wpisałeś, i zmiany
już zastosowane. Agent może więc zapisać każdy otwarty bufor, który ma plik,
łącznie z tekstem, który wpisałeś i jeszcze nie zapisałeś. Nie może zapisać bufora bez nazwy
(to wymaga Zapisz jako w edytorze) ani pliku, do którego nie może pisać (zobacz
[Do których plików agent ma dostęp](#which-files-an-agent-can-reach)). To
zwykły zapis edytora, a [Historia lokalna](/docs/local-history),
gdy jest włączona, rejestruje go tak jak twoje zapisy.

### Analiza kodu i historia lokalna

Te narzędzia odczytu odpowiadają tak, jak odpowiedziałby edytor, dla pliku otwartego w oknie:

- `lsp_definition`, `lsp_references` i `lsp_hover` przyjmują liczone od 1 `line` i
  `column` w otwartym pliku (aktywnym, gdy `path` zostanie pominięte) i pytają
  jego serwer języka. Miejsce w bibliotece ma jako ścieżkę URI, taki jak `jdt://`.
- `workspace_symbols` znajduje symbole projektu po fragmencie ich nazwy,
  przez serwer języka aktywnego pliku.
- `spring_beans`, `spring_mappings` i `spring_live` odpowiadają na podstawie serwera języka
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live):
  ziarna projektu i sposób ich powiązania, jego mapowania
  żądań oraz bieżące dane działającej aplikacji.
- `local_history` wyświetla wersje otwartego pliku w Historii lokalnej, od najnowszej
  (czas, powód, etykieta, rozmiar), albo zwraca tekst jednej wersji przy podanym
  `revision` (0 to najnowsza).

Plik, którego nie obsługuje żaden serwer języka, plik, który nie jest otwarty, i zaszyfrowany
plik są odrzucane z podaniem powodu.

Dwa kolejne odczytują to, co pokazuje okno, niczego nie uruchamiając:

- `test_results` podaje ostatnie uruchomienie testów w oknie Wyniki testów: czy
  wciąż trwa, jego kod wyjścia i liczniki oraz każdy test, który nie przeszedł,
  z komunikatem, śladem stosu (do 4000 znaków) oraz plikiem i wierszem.
  `include_passed` wyświetla też testy, które przeszły.
- `debug_state` podaje aktywną sesję debugowania: jej stan (`SUSPENDED` podczas
  wstrzymania), stos wywołań, wybraną ramkę i zmienne w takim zakresie, w jakim
  rozwinąłeś je w oknie Debugowanie. Aby agent zobaczył zawartość
  zmiennej, rozwiń ją tam.

### Debugowanie

Agent może też sam uruchomić test w debugerze, z tymi samymi narzędziami
i odpowiedziami co [Agent Editora](/docs/ai):

- `debug_test` uruchamia test w wierszu `line` pliku `path` (albo całą jego
  klasę, z `whole_class`) z podanymi punktami przerwania `breakpoints` (bezwzględne
  pary `path:line` rozdzielone przecinkami) i odpowiada, gdzie się zatrzymał:
  stosem wywołań i zmiennymi wstrzymanej ramki. Czeka do `timeout`
  sekund (domyślnie 180) na zatrzymanie lub zakończenie.
- `debug_step` przesuwa wstrzymany program dalej (`continue`, `over`, `into`, `out`)
  i odpowiada, gdzie zatrzymał się następnym razem; `evaluate` oblicza wyrażenie we
  wstrzymanej ramce; `debug_stop` kończy sesję.
- `breakpoints` wyświetla (`action: list`), ustawia lub usuwa (`set`, `remove`,
  z `at` jako bezwzględnym `path:line`) wierszowe punkty przerwania. To twoje własne
  punkty przerwania: edytor je pokazuje.

W folderze, który ma otwarte okno IDE, przebieg należy do tego okna: pokazuje się w jego
oknie Debugowanie. W folderze, w którym pracuje tylko sesja [ADE](/docs/ade#the-agent-debugs-a-test),
uruchamia go własny debuger folderu, dla testów Javy (Maven, Gradle),
Pythona i Node. `debug_test`, `debug_step`, `evaluate` i `debug_stop`
są oznaczone jako narzędzia uruchamiające kod, więc agent pyta cię przed ich użyciem, tak
jak przed każdym takim narzędziem.

### Komentarze przeglądu

Agent może brać udział w [przeglądzie kodu](/docs/code-review) dowolnego pliku repozytorium
Git, bez otwierania czegokolwiek przez ciebie (zobacz
[Do których plików agent ma dostęp](#which-files-an-agent-can-reach)):

- `list_review_comments` wyświetla wątki (jednego pliku, z `path`; repozytorium
  pod `root`, zobacz niżej), każdy
  z jego wierszami w obecnym położeniu, stanem i komentarzami.
- `add_review_comment` rozpoczyna wątek na wierszach pliku, z opcjonalną
  `suggestion`, a dla ustalenia z `severity` (`blocker`, `important`,
  `minor`, `nit`) i `category`. Pojawia się za tymi wierszami w edytorze,
  jak każdy komentarz przeglądu, oznaczony jako komentarz agenta.
- `reply_to_review_comment` odpowiada w wątku.
- `resolve_review_comment` rozwiązuje otwarty wątek, z notatką o tym, co
  zostało zrobione; notatka jest zachowywana, z nazwą agenta.

Ustalenie, które odrzuciłeś na jakichś wierszach, nie jest tam dodawane ponownie:
`add_review_comment` je odrzuca i podaje agentowi twój powód.

Te narzędzia nie zmieniają żadnego pliku: zapisują tylko wątki przeglądu. Komentarz trafia
tylko do pliku, który agent może otworzyć (zobacz niżej), a plik jest otwierany w oknie,
zanim komentarz zostanie zapisany, więc go widzisz. Nic nie trafia do GitHuba.

### Prompty

Serwer oferuje też **prompty**, które Claude Code pokazuje jako polecenia z ukośnikiem
(`/mcp__editora__<name>`). Każdy jest tworzony z tego, co okno ma w danej
chwili:

| Prompt | O co prosi agenta |
| --- | --- |
| `review_changes` | Przejrzyj niezatwierdzone zmiany repozytorium (zmienione pliki są wymienione; agent odczytuje diff przez `git`) i zapisz każde ustalenie przez `add_review_comment`. Opcjonalnie `focus`, np. `security`, i `root`: repozytorium do przejrzenia. |
| `fix_open_comments` | Zrób to, o co prosi każdy otwarty komentarz przeglądu, i rozwiąż go z notatką albo odpowiedz, gdy się z nim nie zgadzasz. Opcjonalnie `path`: komentarze jednego pliku; `root`: komentarze repozytorium. |
| `explain_selection` | Wyjaśnij kod zaznaczony w edytorze albo wiersz kursora. |

### Do których plików agent ma dostęp

Narzędzie, które podaje plik, działa w oknie, którego ten plik dotyczy: w oknie, które pokazuje
plik, a w przeciwnym razie w oknie, którego folder projektu go zawiera. Agent ma więc dostęp do
plików każdego okna, niezależnie od tego, które okno uruchomiło serwer lub ma fokus, a
`list_open_files` wyświetla otwarte pliki wszystkich okien. Narzędzie, które nie podaje
pliku, działa w oknie, do którego należy serwer MCP (pierwszym, które go
włączyło): `find_in_files` i `todo_scan` przeszukują projekt tego okna, razem
z niezapisanym tekstem jego otwartych buforów, a `todo_scan` podaje dla każdego znacznika
plik, wiersz i kolumnę. Agent sesji ADE może przekazać `added_by_session` do
`todo_scan`, aby dostać tylko komentarze TODO, FIXME, XXX, HACK i NOTE oraz pominięte
testy dodane przez własne zmiany, tak jak wymienia je krok **Pozostawione** sesji.
Może też wywołać `coverage_of_changes`, aby dostać wiersze dodane przez jego zmianę, których według
raportu pokrycia folderu nie uruchomił żaden test, tak jak wymienia je sekcja
[Nieprzetestowane zmiany](/docs/ade#untested-changes) panelu Uruchom, z wiekiem raportu
i każdym plikiem zmienionym od tego czasu oznaczonym jako nieaktualny; gdy raportu nie ma, podaje, które polecenie
by go zapisało. Wyjątkiem jest `get_selection`: odczytuje okno, w którym
byłeś ostatnio, gdzie zaznaczyłeś tekst.

Agent pracujący w innym checkoucie lub worktree wskazuje go przez **`root`**,
ścieżkę bezwzględną repozytorium (lub folderu w nim): `git_status`,
`find_in_files`, `todo_scan`, `list_review_comments` oraz prompty `review_changes` i
`fix_open_comments` odpowiadają wtedy dla tego repozytorium, z okna,
którego projekt je zawiera, niezależnie od tego, które okno uruchomiło serwer. Gdy żadne okno go nie ma,
jego repozytorium otwiera się jako projekt we własnym oknie, jak przy
`open_file` niżej. `root`, do którego nie da się dotrzeć (na przykład poza repozytorium Git), jest
odrzucany, a nigdy nie dostaje odpowiedzi ze stanem innego repozytorium. Bez `root` te narzędzia
odpowiadają dla okna serwera, jak dotąd; zasoby `git-status` i `reviews`
robią tak zawsze.

Editora nie zgaduje repozytorium na podstawie tego, co agent otworzył ostatnio: jeden
serwer obsługuje każdego połączonego klienta, więc sesja CLI przeglądająca jeden worktree
i sesja desktopowa w innym nawzajem wpływałyby na swoje odpowiedzi. Nic z [zaszyfrowanego pliku](/docs/encrypted-files)
nie trafia do agenta: `read_buffer` go odrzuca, `find_in_files` i `todo_scan`
go pomijają, a `get_selection` nie podaje zaznaczonego w nim tekstu.

`open_file` wybiera plik tam, gdzie jest już otwarty, albo otwiera go w oknie,
którego **folder projektu** go zawiera. Gdy żadne okno go nie ma, plik z **repozytorium
Git** i tak się otwiera, bez żadnego kroku z twojej strony: repozytorium staje się
projektem we własnym oknie, tak jak zrobiłoby to **Otwórz folder**, a okno
wysuwa się na wierzch, abyś zobaczył, co otworzył agent. `add_review_comment` robi to
samo dla pliku, którego nie ma żadne okno, zanim zapisze komentarz. Przegląd gałęzi
pobranej w innym worktree po prostu działa. Przy wyłączonych projektach plik
otwiera się zamiast tego w oknie serwera.

Otwarcie repozytorium w ten sposób niczemu nie ufa: jego serwery języka, budowanie i
konfiguracje uruchamiania czekają na twoje zaufanie jak w przypadku każdego otwieranego folderu. `open_file`
odrzuca plik, który **nie należy do żadnego repozytorium Git ani otwartego projektu** (taki jak plik
w folderze domowym), plik z repozytorium, które zawiera twój folder domowy (repozytorium
dotfiles), metadane kontroli wersji, takie jak `.git/`, oraz
[folder konfiguracji](/docs/configuration) Editory. Link liczy się tam, dokąd prowadzi. Odrzucone
żądanie mówi agentowi, że musisz otworzyć plik samodzielnie.

Pliki, które otwierasz sam, gdziekolwiek są, agent może odczytywać i edytować
jak każdy inny otwarty bufor, z jednym wyjątkiem: `edit_buffer` i
`save_buffer` odrzucają bufor, którego plik znajduje się w
[folderze konfiguracji](/docs/configuration) Editory, w metadanych kontroli wersji, takich jak
`.git/`, albo we własnym folderze `.editora/` projektu. Ustawienia, mapy klawiszy, wtyczki
i hooki Git mogą sprawić, że edytor lub Git uruchomią polecenia, a `.editora/` projektu
zawiera jego polecenia serwerów języka, wspólne konfiguracje uruchamiania i
przeglądy, które Editora uruchamia przy twoim następnym restarcie lub uruchomieniu; dlatego żaden z nich nie jest
zapisywany w imieniu agenta, łącznie z linkami do nich. Agent nadal może je
odczytać, a `propose_edit` też je odrzuca.
[Agent AI](/docs/ai#ai-agent) ma to samo ograniczenie.

### Wtyczki i zaufanie

Włączanie i instalowanie wtyczek to twoje decyzje, nigdy decyzje agenta,
podobnie jak zaufanie folderowi. `execute_command` odrzuca każde polecenie, którego identyfikator
wspomina o zaufaniu (takie jak `workspace.trustFolder` i
`lsp.trustProjectSettings`), i pomija je w `list_commands`.
`execute_command` odrzuca **Widok: Przełącz wtyczki** (`view.togglePlugins`) i
każde polecenie **Wtyczki:**: przeglądanie i instalowanie (`plugins.browse`,
`plugins.installFromDisk`), wymaganie podpisanego rejestru
(`plugins.toggleRequireSignature`) i adres rejestru
(`plugins.setRegistryUrl`). Są one pomijane w `list_commands`, a odrzucone
żądanie mówi agentowi, aby poprosił ciebie o ich uruchomienie. Wtyczkę usuwa się wyłącznie z
Ustawienia → Wtyczki, a `edit_buffer` i `save_buffer` odrzucają pliki w
folderze wtyczek i `plugins.json`, które są w folderze konfiguracji.

`execute_command` odrzuca też polecenia, które decydują, co agent może robić
bez pytania: przełączniki zatwierdzania MCP (`mcp.toggleEditApproval`,
`mcp.toggleCommandApproval`), włączanie i wyłączanie MCP lub połączenia Claude Code,
dawanie Agentowi AI narzędzi Editory oraz zabezpieczenia, na których opiera się
edycja: tryb tylko do odczytu, Historię lokalną, odzyskiwanie po awarii, zapis z uprawnieniami administratora, zdalne
wykonywanie i zdalne obrazy. One też są pomijane w `list_commands`.

Agent nadal może uruchamiać polecenia dodane przez włączoną wtyczkę.

### Sprawdzanie argumentów

Każde narzędzie sprawdza swoje argumenty, zanim cokolwiek zrobi:

- Argument, którego narzędzie nie definiuje, jest odrzucany, a błąd podaje akceptowane
  nazwy, więc źle wpisany argument nie może zostać po cichu zignorowany.
- `path` musi być ścieżką bezwzględną. Pusta lub względna ścieżka jest odrzucana. Narzędzia, które
  przyjmują opcjonalne `path`, używają aktywnego bufora, gdy zostanie ono pominięte.

## Włączanie i łączenie

1. Włącz serwer w **Ustawienia → Serwer MCP** (albo uruchom **Widok: Przełącz serwer MCP**,
   `view.toggleMcp`) i zaakceptuj uwagę dotyczącą bezpieczeństwa.
2. Kliknij **Kopiuj polecenie połączenia** na stronie Ustawień, kliknij wskaźnik **MCP** na
   pasku stanu albo uruchom **MCP: Kopiuj polecenie połączenia** (`mcp.copyEndpoint`).
   Kopiuje to wiersz taki jak ten, z programem uruchamiającym twojej instalacji:

   ```bash
   claude mcp add --scope user editora -- editora mcp
   ```

   Wklej go raz w terminalu. Claude Code uruchamia wtedy
   [`editora mcp`](/docs/cli#connecting-an-agent-over-mcp), który przekazuje komunikaty do
   działającego edytora i odnajduje go ponownie po restarcie lub nowym tokenie, więc
   nie trzeba niczego konfigurować od nowa. Z `--scope user` działa w każdym folderze, w którym
   uruchamiasz Claude Code.
3. Wiersz **Serwer** na stronie pokazuje **Działa pod adresem** z adresem URL punktu końcowego albo **Wyłączony**.
   Punkt końcowy jest też zapisywany w `mcp-endpoint.json` w
   [folderze konfiguracji](/docs/configuration), aby można go było odnaleźć.

Jeśli Claude Code uruchomi się przed Editorą albo serwer jest wyłączony, nadal widzi
narzędzia, a każde wywołanie odpowiada, że trzeba uruchomić Editorę z włączonym
serwerem MCP.

### Wtyczka Claude Code

Zamiast `claude mcp add` możesz zainstalować wtyczkę Claude Code dla Editory. Konfiguruje ona
za ciebie `editora mcp` i dodaje dwie umiejętności: jedną do przeglądania zmiany i zostawiania
ustaleń jako [komentarzy przeglądu](/docs/code-review), drugą do edytowania plików, które
masz otwarte, bez utraty niezapisanych zmian. Z katalogu głównego checkoutu Editory:

```bash
claude plugin marketplace add ./integrations/claude-code
claude plugin install editora@editora
```

Jeśli `editora` nie ma w twojej zmiennej `PATH`, dodaj `--config editora_bin=` i program uruchamiający,
który pokazuje **Kopiuj polecenie połączenia**. Umiejętności z góry zatwierdzają tylko narzędzia Editory
służące do odczytu: Claude Code nadal pyta przed użyciem narzędzia, które coś zmienia.

Wtyczka łączy się z Editorą, która używa zwykłego folderu konfiguracji. Aby połączyć się z Editorą
uruchomioną z `--dev`, uruchom Claude Code z ustawionym `EDITORA_DEV=1`; dla Editory uruchomionej
z innym folderem konfiguracji ustaw `EDITORA_CONFIG_DIR` na ten folder (tak jak być może
już robisz dla Editory). Serwer i hooki wtyczki przekazują je dalej.

Hooki wtyczki informują Editorę, kiedy Claude Code ma zamiar zmienić plik i
kiedy kończy się jego tura, więc **Agent: Przejrzyj zmiany** pokazuje każdą turę. Tura, którą
przerwiesz, kończy się, gdy wyślesz następny prompt; zakończenie pracy przez subagenta nie kończy
tury.

### Łączenie przez HTTP

Dla agenta, który łączy się z adresem URL zamiast uruchamiać program, **Kopiuj polecenie
HTTP** (**MCP: Kopiuj polecenie HTTP**, `mcp.copyHttpEndpoint`) kopiuje
polecenie `claude mcp add --transport http` z adresem URL punktu końcowego i tokenem. To
polecenie jest ważne tylko do zatrzymania serwera lub nadania mu nowego tokenu: skopiuj je ponownie
po restarcie.

![Ustawienia na stronie Serwer MCP: włączony przełącznik Włącz serwer MCP i wiersz Serwer z tekstem Działa pod adresem z punktem końcowym http://127.0.0.1 oraz przyciskami Kopiuj polecenie połączenia i Nowy token](/screenshots/docs/settings-mcp.png "Ustawienia → Serwer MCP, gdy serwer działa, z przyciskiem, który kopiuje polecenie połączenia.")

## Claude Desktop

Claude Desktop może używać tych samych narzędzi przez rozszerzenie **Editora** w
[`integrations/claude-desktop`](https://github.com/adriandeleon/Editora/tree/master/integrations/claude-desktop).
Otwórz jego `editora.mcpb` w Claude Desktop, a gdy zapyta o
**Editora command**, zostaw `editora` albo podaj pełną ścieżkę, którą pokazuje **Kopiuj polecenie
połączenia**. Editora musi działać z włączonym serwerem MCP. Dla
Editory uruchomionej z `--dev` włącz ustawienie rozszerzenia **Development
instance**; dla Editory uruchomionej z innym folderem konfiguracji podaj ten
folder jako jego **Config folder**.

## Połączenie IDE Claude Code (eksperymentalne)

Claude Code może też łączyć się z edytorem tak, jak robią to jego wtyczki dla VS Code i JetBrains.
**Ustawienia → Serwer MCP → Pozwól Claude Code łączyć się jak z IDE**
(albo **Claude Code: Przełącz połączenie IDE (eksperymentalne)**) włącza to dla każdego okna,
razem z przełącznikiem serwera MCP:

- Okno zapisuje plik blokady w `~/.claude/ide` (`$CLAUDE_CONFIG_DIR/ide`,
  gdy ta zmienna jest ustawiona). Plik podaje folder projektu okna i zawiera
  losowy token, a odczytać go możesz tylko ty. Zamknięcie okna lub wyłączenie
  ustawienia usuwa plik.
- W Claude Code uruchom `/ide` i wybierz Editorę. `claude` uruchomiony w jednym z
  terminali Editory sam łączy się z oknem tego terminala.
- Gdy Claude Code prosi cię o zgodę na zmianę, zmiana otwiera się w
  Editorze jako karta diffu **Propozycja**. **Akceptuj** pozwala Claude Code zapisać
  zmianę, a twój otwarty plik ją pokazuje; **Odrzuć** ją odrzuca. Plik, który Claude
  Code tworzy, jest pokazywany jako nowy. Jeśli odpowiesz zamiast tego w Claude Code, karta
  się zamyka. W trybie auto Claude Code nie pyta, więc żaden diff się nie otwiera.
- To, co zaznaczasz, jest wysyłane do Claude Code na bieżąco, więc wie, co
  znaczy „to”. **Claude Code: Wyślij zaznaczenie** wysyła zaznaczone wiersze jako
  wzmiankę @. Claude Code może też poprosić o otwarte pliki, diagnostykę (z
  ich zakresami) i stan niezapisanych zmian, a także otwierać i zapisywać pliki.

Anthropic nie dokumentuje tego połączenia. Editora naśladuje zachowanie wtyczek
w takiej postaci, w jakiej opisali je inni, więc aktualizacja Claude Code może je zepsuć.
Serwer MCP i `editora mcp` pozostają obsługiwaną drogą.

## Bezpieczeństwo

Serwer nasłuchuje tylko na interfejsie loopback (nigdy w sieci), wymaga tokenu typu
bearer, pozostaje wyłączony, dopóki go nie włączysz, i najpierw pokazuje uwagę dotyczącą bezpieczeństwa.
`open_file` otwiera tylko pliki otwartych projektów i repozytoriów Git, nigdy żadnego
z własnych plików folderu domowego, a narzędzia zapisu odrzucają folder konfiguracji
i metadane kontroli wersji (zobacz
[Do których plików agent ma dostęp](#which-files-an-agent-can-reach)). Mimo to
`execute_command` może uruchomić prawie każde polecenie (poza poleceniami wtyczek i zaufania;
zobacz [Wtyczki i zaufanie](#plugins-and-trust)), więc o każde z nich Editora najpierw pyta,
chyba że to wyłączysz (zobacz [Polecenia uruchamiane przez agenta](#commands-an-agent-runs)),
a zmiany agenta są najpierw pokazywane tobie. Łącz tylko agentów, którym ufasz.
Żadne narzędzie MCP nie może odczytać tekstu otwartego
[zaszyfrowanego pliku](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file). Tryb
prostego interfejsu wyłącza serwer.

`mcp-endpoint.json` zawiera adres URL punktu końcowego **oraz token typu bearer**. Tam, gdzie
system plików obsługuje uprawnienia POSIX (czyli nie w Windows), Editora ogranicza
plik do twojego konta użytkownika. Usuwa plik, gdy serwer się zatrzymuje, i pomija
go w eksporcie konfiguracji. Token to jedyne, co powstrzymuje inny
program na twoim komputerze przed sterowaniem edytorem, więc każdy program, który może odczytać
ten plik, może się połączyć. Port i token są nowe przy każdym uruchomieniu serwera.
`editora mcp` odczytuje je z pliku przy każdej wiadomości, więc agent skonfigurowany
poleceniem połączenia działa dalej; agent skonfigurowany poleceniem HTTP potrzebuje
go ponownie. Samo polecenie połączenia nie zawiera tokenu.

**Nowy token** w Ustawienia → Serwer MCP zastępuje token, podczas gdy serwer dalej
działa na tym samym porcie, i zapisuje na nowo `mcp-endpoint.json`. Każdy agent skonfigurowany
poleceniem HTTP jest od tej chwili odrzucany, a jego otwarte strumienie powiadomień
są zamykane; daj mu nowe polecenie. Agenci połączeni przez `editora mcp` sami
przejmują nowy token: stary token działa, dopóki plik nie zawiera
nowego.

`editora mcp` wysyła token tylko na zwykły adres `http://` na interfejsie loopback tego
komputera; ignoruje plik punktu końcowego, który podaje jakikolwiek inny.

Żądanie wysłane przez stronę internetową (taką, której `Origin` nie jest tym komputerem) jest
odrzucane, nawet z tokenem, więc strona otwarta w przeglądarce nie może dotrzeć do
edytora.

Polecenia: `view.toggleMcp`, `mcp.copyEndpoint`, `mcp.copyHttpEndpoint`.
