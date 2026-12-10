---
title: Synchronizacja ustawień
description: "Te same fragmenty kodu, skróty tekstowe, szablony, słownik osobisty i skróty klawiszowe na każdym komputerze, przez prywatne repozytorium Git, które należy do ciebie."
source: 10f8ed2b8623
---

Synchronizacja ustawień utrzymuje pięć rodzajów danych osobistych w tej samej
postaci na każdym komputerze, na którym używasz Editory. Dane przechodzą przez
**repozytorium Git, które należy do ciebie**; nie ma konta Editora ani serwera
Editora. Domyślnie jest **wyłączona**.

## Co jest synchronizowane

| Dane | Plik w [folderze konfiguracji](/docs/configuration) |
| --- | --- |
| Fragmenty kodu | `snippets/<language>.json` |
| Skróty tekstowe | `abbreviations.json` |
| Szablony | `templates/<id>.json` |
| Słownik osobisty | `dictionary.txt` |
| Skróty klawiszowe | część `settings.json`; w repozytorium `keybindings.json` |

Każdy z pięciu rodzajów ma własny przełącznik w sekcji **Co synchronizować**, więc
możesz któryś pominąć.

Nic innego nie jest synchronizowane. Pozostałe preferencje w `settings.json`
(w tym to, której mapy klawiszy używasz), makra, motywy, wtyczki i stan sesji
zostają na komputerze, na którym powstały. Karta **Co synchronizować** też to
mówi.

### Skróty klawiszowe

**Skróty klawiszowe** synchronizują zmienione przez ciebie przypisania klawiszy na
[stronie Mapy klawiszy](/docs/keymaps#rebinding-commands): każde nowe
przypisanie, każdy usunięty skrót i każde przywrócenie. Obejmuje to zmiany
wprowadzone w **każdej mapie klawiszy**: Editora przechowuje jeden zestaw na mapę
klawiszy dla wszystkich systemów, więc kombinacja zmieniona na Macu zmienia się
też w Linuksie i Windows (Ctrl w jednym to Cmd w drugim w mapach klawiszy, które
mają wersję dla macOS). Plik `keybindings.json` z tej wersji nie jest odczytywany
przez starszą Editorę.

To, której mapy klawiszy używa dany komputer, jest jego własnym wyborem i nie jest
synchronizowane. Komputer, który używa innej mapy klawiszy, przechowuje na
przykład twoje zmiany w mapie Emacs i używa ich, gdy przełączysz go na Emacs.

Skrót do makra, narzędzia zewnętrznego lub konfiguracji uruchomienia jest
synchronizowany jak każdy inny, ale samo makro, narzędzie lub konfiguracja
uruchomienia już nie. Na komputerze, który go nie ma, skrót nic nie robi.

## Włączanie synchronizacji

Potrzebujesz zainstalowanego `git` i repozytorium Git, które jest puste albo
jest już używane do synchronizacji przez inny twój komputer. Użyj repozytorium
**prywatnego**: fragmenty kodu i szablony mogą zawierać prywatny tekst.

1. Otwórz **Ustawienia → Synchronizacja** albo uruchom **Synchronizacja ustawień: Skonfiguruj…** (`sync.setup`).
2. Wklej adres URL repozytorium w pole **Repozytorium**, na przykład
   `git@github.com:you/editora-sync.git`, i sprawdź pole **Gałąź**.
   Gdy [GitHub CLI](/docs/github) jest zainstalowane i zalogowane, **Utwórz w
   GitHubie…** pyta o nazwę, tworzy prywatne repozytorium i wpisuje jego adres
   URL.
3. Kliknij **Połącz**.

![Strona Synchronizacja w oknie Ustawienia: pole adresu URL Repozytorium, pole Gałąź z przyciskiem Połącz, wiersz Stan z napisem Brak połączenia i przyciskami Synchronizuj teraz oraz Otwórz folder synchronizacji, a także pierwsze przełączniki Co synchronizować dla fragmentów kodu, skrótów tekstowych, szablonów i słownika osobistego](/screenshots/docs/settings-sync.png "Ustawienia → Synchronizacja przed połączeniem.")

Pole **Repozytorium** nie przyjmuje adresu URL z hasłem lub tokenem
(`https://me:TOKEN@host/…` albo token użyty jako nazwa użytkownika): pole robi się
czerwone, podaje powód i nic nie zostaje zapisane. Taki adres URL leżałby zwykłym
tekstem w twoich ustawieniach. Zamiast tego zaloguj się przez pomocnika
poświadczeń Git (dla GitHuba `gh auth setup-git`) albo użyj adresu URL SSH.
Nazwa w polu **Gałąź**, której Git by odmówił, na przykład `a..b`, tak samo
zabarwia to pole na czerwono i nie zostaje zapisana.

Połącz najpierw sprawdza repozytorium, zanim cokolwiek się zmieni. Jeśli
repozytorium zawiera już dane, okno dialogowe podaje, ile wpisów trafiłoby na ten
komputer, ile ten komputer by wysłał i ile różni się po obu stronach. Połączenie
niczego nie usuwa po żadnej ze stron. Podczas sprawdzania **Anuluj** przerywa
czekanie; po żadnej stronie nic się nie zmienia.

Jeśli Połącz nie może kontynuować (brakuje repozytorium lub gałęzi, repozytorium
jest nieosiągalne albo GitHub zgłasza błąd), wiersz **Stan** podaje powód. Powód
pozostaje tam, dopóki nie zmienisz repozytorium, nie spróbujesz ponownie albo się
nie rozłączysz.

Powtórz te same kroki na każdym kolejnym komputerze, z tym samym adresem URL.
**Rozłącz** zatrzymuje synchronizację na tym komputerze i zostawia repozytorium
oraz twoje lokalne pliki bez zmian.

## Kiedy następuje synchronizacja

Gdy **Synchronizuj automatycznie** jest włączone, Editora synchronizuje:

- kilka sekund po uruchomieniu,
- mniej więcej pół minuty po zmianie fragmentu kodu, skrótu tekstowego, szablonu,
  słownika lub skrótu klawiszowego (nowego przypisania, przywrócenia albo zmiany
  mapy klawiszy), oraz
- co ustawiony na stronie odstęp czasu (domyślnie 15 minut), gdy okno Editory
  ma fokus.

**Synchronizacja ustawień: Synchronizuj teraz** (`sync.now`) i przycisk
**Synchronizuj teraz** uruchamiają synchronizację na żądanie. Plik, który
edytujesz ręcznie w folderze konfiguracji, zostaje uwzględniony przy następnej
synchronizacji okresowej.

Podczas synchronizacji **Anuluj** na stronie Synchronizacja ją zatrzymuje, aż do
chwili, gdy zacznie zapisywać scalone pliki na tym komputerze. Anulowana
synchronizacja niczego tu nie zmienia, a następna zaczyna od nowa. Gdy pliki są
już zapisywane, jest za późno: strona to mówi, a synchronizacja się kończy.

Wiersz **Stan** zaczyna się od plakietki:

- zielona **Połączono**, z informacją, kiedy ostatnio zsynchronizowano
  (*zsynchronizowano 5 min temu* albo *jeszcze nie zsynchronizowano*);
- bursztynowa **Brak połączenia**: synchronizacja nie jest skonfigurowana lub jest
  wyłączona, synchronizuje inna Editora na tym samym folderze konfiguracji albo
  repozytorium było nieosiągalne i następna synchronizacja sama spróbuje ponownie;
- czerwona **Błąd synchronizacji**: potrzebna jest twoja reakcja, na przykład
  dlatego, że logowanie zostało odrzucone, repozytorium nie istnieje, brakuje
  `git` albo duże usunięcie czeka na **Synchronizuj mimo to**.

Podczas synchronizacji plakietka dodaje *synchronizowanie…*. Wiersz pod nią podaje
powód niepowodzenia synchronizacji albo to, co zrobiła ostatnia, na przykład
„odebrano: 3, wysłano: 1”. Odebrane zmiany są stosowane we wszystkich otwartych
oknach bez ponownego uruchamiania.

## Jak scalane są zmiany

Zmiany są scalane **wpis po wpisie**, a nie plik po pliku: jeden fragment kodu,
jeden skrót tekstowy, jedno słowo w słowniku, jeden skrót klawiszowy. Dwa
komputery, które dodały po fragmencie kodu do tego samego języka, kończą z oboma,
a dwa komputery, które przypisały klawisze do różnych poleceń, zachowują oba
przypisania. Szablon jest scalany jako cały plik.

Gdy **ten sam wpis** został zmieniony na dwóch komputerach, komputer, który
synchronizuje, zachowuje swoją wersję. Druga wersja nie ginie: zostaje w
historii Git repozytorium. Wiersz stanu wymienia wpisy, których to dotyczy.

Plik, którego nie da się odczytać po którejś ze stron albo który zapisała
nowsza Editora, zostaje nietknięty po obu stronach i wymieniony w wierszu stanu.

Synchronizacja, która usunęłaby ponad połowę kategorii liczącej dziesięć lub
więcej wpisów, zatrzymuje się i najpierw pyta: strona Synchronizacja pokazuje
**Synchronizuj mimo to**. Dzięki temu uszkodzony plik na jednym komputerze nie
opróżni pozostałych.

## Kopie zapasowe

Zanim synchronizacja zastąpi lub usunie plik w twoim folderze konfiguracji,
kopiuje go do `sync/backups/<timestamp>/` w folderze konfiguracji. Zastępowane
skróty klawiszowe są tam zapisywane jako `keybindings.json`. Przechowywanych jest
dziesięć ostatnich zestawów. **Otwórz folder synchronizacji** na stronie
Synchronizacja otwiera ten folder.

## Poświadczenia i błędy

Editora loguje się do repozytorium **twoimi własnymi poświadczeniami Git lub
kluczem SSH**, tymi samymi, których `git` używa w terminalu, i nie przechowuje
żadnych własnych.

Gdy zapisany adres URL repozytorium zawiera hasło lub token, na przykład wpisany
ręcznie do `settings.json`, strona Synchronizacja pokazuje nad repozytorium
ostrzeżenie z dwoma przyciskami. **Usuń z adresu URL** zapisuje adres URL bez
sekretu; następna synchronizacja loguje się przez pomocnika poświadczeń lub klucz
SSH, więc najpierw go skonfiguruj. **Na razie zostaw** ukrywa ostrzeżenie do
następnego uruchomienia Editory. **Eksportuj konfigurację…** zawsze pomija taki
sekret w archiwum.

Gdy w [GitHub CLI](/docs/github) masz więcej niż jedno konto (osobiste i
służbowe, przełączane przez `gh auth switch`), synchronizacja nie zależy od tego,
które jest aktywne. Sprawdza, które z twoich kont `gh` może czytać repozytorium,
zapamiętuje nazwę tego konta na tym komputerze i od tej pory loguje się jako ono;
wiersz **Stan** w Ustawienia → Synchronizacja podaje nazwę konta. Dotyczy to
repozytorium `https://` na hoście, do którego `gh` jest zalogowane. Adres URL SSH
albo inny pomocnik poświadczeń loguje się tak, jak robi to twój `git`. W obu
przypadkach Git prosi `gh` o token, a Editora nigdy go nie widzi ani nie
przechowuje.

Konfiguracja Git, która przepisuje adres URL repozytorium (reguła insteadOf, na
przykład taka, która zamienia adresy HTTPS GitHuba na SSH), nie wpływa na
synchronizację: repozytorium jest rozpoznawane po adresie URL, który wpisałeś.

Automatyczna synchronizacja nigdy nie pyta o hasło ani frazę hasła i nigdy nie
otwiera okna dialogowego. Jeśli się nie powiedzie, powód pojawia się raz na pasku
stanu, a segment **Synchronizacja ⚠** zostaje tam, dopóki synchronizacja się nie
powiedzie; kliknięcie go otwiera Ustawienia → Synchronizacja. Synchronizacja
uruchomiona przez ciebie przyciskiem Synchronizuj teraz może użyć pomocnika
poświadczeń Git.

Jeśli synchronizacja nie może dotrzeć do repozytorium, lokalnie nic się nie
zmienia, a następna synchronizacja próbuje ponownie. Synchronizacja przerwana w
połowie jest w całości powtarzana przez następną.

Gdy dwa procesy Editory współdzielą jeden folder konfiguracji (zobacz
[`--new-instance`](/docs/cli#one-editor-not-two)), synchronizuje tylko pierwszy.

## Polecenia

| Działanie | Polecenie | Domyślny klawisz |
| --- | --- | --- |
| Otwórz Ustawienia na stronie Synchronizacja | `sync.setup` | (paleta) |
| Zsynchronizuj raz | `sync.now` | (paleta) |
| Włącz lub wyłącz automatyczną synchronizację | `sync.toggleAuto` | (paleta) |

## Powiązane

- [Fragmenty kodu i szablony](/docs/snippets-templates) oraz
  [Konfiguracja](/docs/configuration) opisują synchronizowane pliki.
- [Mapy klawiszy i skróty klawiszowe](/docs/keymaps) opisuje zmianę przypisania
  klawisza do polecenia.
- **Eksportuj konfigurację…** tworzy jednorazowe archiwum całego folderu
  konfiguracji; zobacz [Eksport i przywracanie](/docs/configuration#export-and-reset).
