---
title: GitLab (alfa)
description: "Merge requesty, zgłoszenia i potoki przez twoje własne glab CLI: przegląd, przełączanie, tworzenie, zatwierdzanie, komentowanie i czytanie nieudanych zadań."
source: 228a9646f752
---

> **Alfa.** Integracja z GitLabem jest nowa i jeszcze nieoszlifowana. Jest **domyślnie
> wyłączona**: włącz ją w **Ustawienia → Kontrola wersji → GitLab** (oznaczonej jako
> *Alfa*) lub poleceniem **GitLab: Przełącz obsługę** (`view.toggleGitlab`).

Editora komunikuje się z GitLabem przez [`glab` CLI](https://gitlab.com/gitlab-org/cli),
które już masz zainstalowane i w którym jesteś zalogowany. **Editora nigdy nie obsługuje tokenu.**
Wywołuje `glab`, tak jak [integracja z GitHubem](/docs/github) wywołuje `gh`, więc
działają zarówno gitlab.com, jak i samodzielnie zarządzane instancje GitLab, bez żadnej własnej
konfiguracji hostów.

Działa tak jak integracja z GitHubem, ale słowami GitLaba: **merge request**
tam, gdzie GitHub ma pull request, **potok** tam, gdzie GitHub ma uruchomienie przepływu pracy,
i **zadania** potoku head tam, gdzie GitHub ma testy. Wszystko, co nie jest
tu opisane, działa tak, jak mówi strona [GitHub](/docs/github).

Po włączeniu pozostaje niewidoczna, dopóki wszystkie te warunki nie są spełnione:

1. [Obsługa Git](/docs/git) jest włączona.
2. `glab` jest w twojej zmiennej `PATH` (albo jego położenie jest ustawione w polu **Polecenie / ścieżka glab** na
   stronie Ustawień lub poleceniem **GitLab: Ustaw polecenie glab…**, `gitlab.setCommand`).
3. `glab` jest zalogowany (`glab auth status`).
4. Jedno ze zdalnych repozytoriów wskazuje na host GitLab: host z `gitlab`
   w nazwie lub dowolny host, na którym `glab` ma konto.
5. Repozytorium ma otwarty merge request, otwarte zgłoszenie lub potok.

Jeśli którykolwiek z tych warunków nie jest spełniony, okno narzędzi GitLab i wskaźnik na pasku stanu się nie
pojawiają, a każde polecenie podaje powód.

## Logowanie

Uwierzytelnianie odbywa się poza edytorem. Uruchom:

```bash
glab auth login
```

Dla samodzielnie zarządzanej instancji dodaj `--hostname gitlab.example.com`. Potem uruchom
**GitLab: Odśwież** (`gitlab.refresh`) albo po prostu użyj dowolnego polecenia GitLab:
polecenie, które stwierdzi brak `glab` lub wylogowanie, sprawdza ponownie.

## Okno narzędzi GitLab

**Okno narzędzi: GitLab** (`tool.gitlab`) otwiera okno podobne do okna GitHub, z
czterema segmentami:

- **Merge requesty**: dwukrotne kliknięcie (lub **Przejrzyj diff**) otwiera merge request na
  karcie przeglądu; **Przełącz** uruchamia `glab mr checkout`.
- **Zgłoszenia**: otwierają się w przeglądarce.
- **Uruchomienia**: **Pokaż log błędów** wypisuje log nieudanych zadań potoku
  (bez tych, którym wolno się nie powieść) na karcie CI konsoli Wyjście; **Uruchom ponownie nieudane
  zadania** ponawia jego nieudane i anulowane zadania; **Uruchom ponownie** uruchamia nowy
  potok na tej samej gałęzi lub tagu; **Anuluj uruchomienie** najpierw pyta. Potok
  czekający na zadanie ręczne jest pokazywany jako oczekujący; uruchamia się go w GitLabie.
- **Lista zadań do zrobienia**: twoje zadania do zrobienia w GitLabie dla tego projektu; zobacz
  [Lista zadań do zrobienia](#the-to-do-list).

Filtr stanu, **Moje** (merge requesty i zgłoszenia, które otworzyłeś), pole
filtra, jego wyszukiwanie w GitLabie i **wczytaj więcej** działają tak jak w GitHubie.

## Lista zadań do zrobienia

Segment **Lista zadań do zrobienia** (**GitLab: Pokaż listę zadań do zrobienia**,
`gitlab.showNotifications`, także w Git ▸ GitLab) to odpowiednik
powiadomień GitHuba w GitLabie. Wyświetla twoje zadania do zrobienia tylko dla tego projektu
(`glab api todos?project_id=:id`), od najnowszych; zadania innych projektów zostają
w GitLabie. Każdy wiersz pokazuje kropkę, dopóki zadanie oczekuje, czego dotyczy
(merge request, zgłoszenie, commit, epik, projekt graficzny, alert, …), jego tytuł, dlaczego
powstało (prośba o przegląd, przypisanie, wzmianka, skierowane do ciebie, nieudany potok,
wymagane zatwierdzenie, nie można scalić, dodane przez ciebie, …) i jak dawno się
zmieniło. Lista wyboru stanu przełącza między **Oczekujące** a **Wszystkie**, która
wyświetla też zadania już zrobione.

Dwukrotne kliknięcie lub `Enter` otwiera zadanie: merge request otwiera swoją kartę przeglądu, tak
jak jego wiersz w Merge requestach, a wszystko inne otwiera się w GitLabie w
przeglądarce. Otwarcie oczekującego zadania oznacza je w GitLabie jako zrobione. Menu wiersza oferuje
**Oznacz jako zrobione**, otwarcie w GitLabie i kopiowanie adresu URL.

- **GitLab: Oznacz zaznaczone zadanie jako zrobione** (`gitlab.markNotificationRead`)
  oznacza zaznaczone zadanie jako zrobione bez otwierania go.
- **GitLab: Oznacz wszystkie zadania tego projektu jako zrobione**
  (`gitlab.markAllNotificationsRead`) oznacza oczekujące zadania tego projektu jako zrobione,
  po jednym naraz, a potem wyświetla je ponownie. Własne „oznacz wszystkie jako zrobione” GitLaba
  oznaczyłoby jako zrobione także zadania każdego innego projektu, więc nie jest używane. Zadanie,
  które pojawi się w trakcie, pozostaje oczekujące.

Lista zadań do zrobienia wymaga tokenu `glab` z zakresem `api`. Gdy GitLab odrzuca
token z powodu jego zakresu, segment o tym mówi; zaloguj się ponownie przez `glab auth login`
z takim tokenem. Każda inna odmowa (projekt, którego nie widzisz, zablokowane
konto) jest pokazywana tak, jak podaje ją GitLab. Editora nie odpytuje o zadania do zrobienia ani nie pokazuje dla nich plakietki.

## Zadania i artefakty potoku

Menu wiersza potoku ma też **Pokaż zadania…** i **Pobierz artefakty…**, dla
każdego potoku, niezależnie od jego stanu. W palecie są jako **GitLab: Pokaż zadania
zaznaczonego potoku** (`gitlab.showRunJobs`) i **GitLab: Pobierz artefakty
zaznaczonego potoku** (`gitlab.downloadRunArtifacts`).

**Pokaż zadania…** wyświetla zadania potoku, każde z etapem, stanem i
czasem działania (lub *w toku*, *nie rozpoczęto*). Wybierz jedno, aby zobaczyć jego **cały log** na
karcie CI, w takiej postaci, jaką ma w tej chwili, z tymi samymi klikalnymi ramkami stosu i
ogonem 3000 wierszy co log błędów. To sposób na dotarcie do zadania, które się powiodło, lub zadania
potoku, który jeszcze trwa. Ponowione zadanie jest pokazywane raz, jako jego najnowsza próba.

**Pobierz artefakty…** wyświetla zadania potoku, które zachowały archiwum artefaktów,
każde nazwane od swojego zadania i pokazane z rozmiarem archiwum. Wybierz jedno i wskaż
folder: Editora pobiera archiwum tego zadania
(`glab api projects/:fullpath/jobs/<id>/artifacts`) i rozpakowuje je tam, do folderu o nazwie
zadania, a pasek stanu mówi gdzie. Archiwum jest pobierane według identyfikatora
zadania, więc zawsze jest to zadanie tego potoku, a nie najnowsze zadanie o tej nazwie w
gałęzi. Archiwum z wpisem, który trafiłby poza ten folder (ścieżka
`../`, ścieżka bezwzględna lub ścieżka przez dowiązanie symboliczne), jest odrzucane
w całości i nic nie jest rozpakowywane. Archiwum po dacie wygaśnięcia jest wymienione jako
*wygasł* i nie jest pobierane, bo GitLab nie ma już jego plików.

## Przegląd merge requesta

Karta przeglądu pokazuje opis merge requesta i zmienione pliki, odczytane
z API GitLaba. **Prześlij recenzję…** oferuje **Komentarz** i **Zatwierdź** (GitLab
nie ma przeglądu „zażądaj zmian”, który klient API mógłby wysłać). Przegląd z karty
jest przypięty do commitu head, który wczytała: komentarze do wierszy przygotowane w diffach jej
plików są wysyłane jako dyskusje w diffie przy tych wierszach, potem komentarz, potem
zatwierdzenie, które GitLab odrzuca, jeśli w międzyczasie wypchnięto nowe commity. Gdy
head przesunął się przed przesłaniem, nic nie jest wysyłane, a wiersz stanu prosi o
odświeżenie.

Dyskusje w diffie, które już są w merge requeście, są oznaczone przy swoich wierszach, z
**Odpowiedz** oraz **Rozwiąż** / **Otwórz ponownie**. Dyskusja umieszczona przy wcześniejszym head jest
wymieniona jako nieaktualna, z pierwotnym wierszem.

GitLab nie przechowuje dla użytkownika oznaczenia „obejrzane”, które `glab` mógłby odczytać, więc karta przeglądu
nie ma pól **Obejrzane** ani linku **Zmiany od twojego ostatniego przeglądu**.

## Stan potoku na pasku stanu

Na gałęzi z otwartym merge requestem pasek stanu pokazuje zadania jego potoku
head, zebrane tak jak w GitHubie (✓, ✗ lub ○ z liczbami), i odpytuje,
dopóki któreś oczekuje. Merge requesty są zapisywane tak, jak zapisuje je GitLab
(`!12`), tutaj i wszędzie indziej w Editorze. Kliknij wskaźnik (lub uruchom **GitLab: Pokaż testy merge requesta**,
`gitlab.showChecks`), aby zobaczyć listę zadań, z linkiem do każdego i logiem
nieudanego.

## Tworzenie merge requesta

**GitLab: Utwórz merge request…** (`gitlab.createPr`) otwiera ten sam formularz co w
GitHubie, wypełniony na podstawie commitów gałęzi i domyślnego szablonu projektu
(`.gitlab/merge_request_templates/Default.md`). Gałąź docelowa, wersja robocza,
recenzenci, przypisani i etykiety trafiają do `glab mr create`; opis trafia na
jego standardowe wejście.

## Otwieranie w GitLabie

**GitLab: Otwórz plik w GitLab** (`gitlab.openOnGitLab`) otwiera aktywny plik na
wierszu z kursorem w bieżącej gałęzi.

## Znane ograniczenia wersji alfa

- Teksty w językach innych niż angielski zostały zaadaptowane z tekstów GitHuba i wymagają przeglądu
  przez rodzimego użytkownika języka.
- Merge request w projekcie, którego instancja jest dostępna pod niestandardowym portem,
  jest przeglądany przez zdalne repozytorium wybrane przez `glab`, a nie przez własny adres
  merge requesta.
- Instancja GitLab zainstalowana pod podścieżką (`example.com/gitlab/…`) nie jest
  jeszcze obsługiwana w przeglądach.
