---
title: Nawigacja i wyszukiwanie
description: "Selektory skoków, wyszukiwarka plików, przełącznik kart, wyszukiwanie w pliku, wyszukiwanie w całym projekcie i AceJump."
source: 5e3acdff0514
---

Ta strona opisuje rozmyte selektory i polecenia wyszukiwania, które zaprowadzą
cię wszędzie bez użycia myszy.

Poruszanie się w szczególności po *kodzie* (symbole, definicje, zakres, w którym
jesteś) opisuje strona [Nawigacja po kodzie](/docs/code-navigation).

## Paleta poleceń

**Paleta poleceń** (`palette.show`) wyświetla wszystkie polecenia po nazwie. Wpisz
kilka liter (dopasowanie jest rozmyte, zobacz [Jak działa dopasowanie](/docs/navigation#how-matching-works)),
naciśnij Enter i polecenie się wykona.

| Mapa klawiszy | Kombinacja |
| --- | --- |
| Emacs | `M-x` |
| CUA, Sublime, VS Code | `Ctrl`/`Cmd`+`Shift`+`P` (VS Code także `F1`) |
| IntelliJ | `Ctrl`/`Cmd`+`Shift`+`A` |

Każdy wiersz pokazuje bieżący skrót klawiszowy polecenia, a opis podświetlonego
wiersza pojawia się pod listą. **Klawisz dokumentacji** otwiera dokumentację tego
polecenia w przeglądarce: `C-h` w mapie klawiszy Emacs, a `F1` lub
`Shift+F1` w mapach klawiszy, które już używają `Ctrl+H` lub `F1` do czegoś innego.
Wiersz podpowiedzi na dole podaje, który klawisz obowiązuje.

Polecenie można też znaleźć po pierwszym słowie jego identyfikatora, gdy tytuł go
nie zawiera, więc „markdown table” znajduje polecenia *Table: …* dla Markdown. Takie
dopasowania są umieszczane niżej niż każde dopasowanie w tytule.

Polecenie, którego nie można teraz uruchomić, pozostaje na liście, przygaszone, z
wyjaśnieniem, co by je włączyło, zamiast znikać.

Czytnik ekranu odczytuje zaznaczony wiersz, gdy przesuwasz go strzałkami: tytuł
polecenia, jego klawisze i powód, gdy polecenia nie można uruchomić. Pozostałe
selektory ogłaszają zaznaczony wiersz w ten sam sposób.

Paleta daje też dostęp do każdego ustawienia. Większość stron Ustawień ma
polecenie, które wyświetla ustawienia strony z ich wartościami i zmienia to, które
wybierzesz, na przykład **Terminal: Zmień ustawienie…** lub **Debugowanie: Zmień
ustawienie…**; zobacz [Okno Ustawienia](/docs/configuration#the-settings-window).

![Paleta poleceń nad plikiem Java po wpisaniu fold: Widok: Zwiń, Zwiń wszystko, Przełącz zwinięcie oraz Zwiń poziom od 1 do 5, każde ze swoją kombinacją, pod spodem opis podświetlonego wiersza i wiersz podpowiedzi z nazwami klawiszy](/screenshots/docs/command-palette.png "Paleta po wpisaniu fold: każde pasujące polecenie, jego klawisz i to, co robi podświetlone.")

## Szukaj wszędzie

**Szukaj wszędzie** (`search.everywhere`) to jeden selektor obejmujący **polecenia,
pliki projektu i symbole**, więc możesz wpisać *nazwę* rzeczy, zamiast najpierw
decydować, w którym z pięciu selektorów Editory, każdy pod własną kombinacją
klawiszy, się ona znajduje.

![Szukaj wszędzie otwarte nad plikiem Java z zapytaniem theme, z listą pasujących plików projektu, a potem pasujących symboli, każdy ze swoją ścieżką](/screenshots/features/search-everywhere.png "Szukaj wszędzie: pliki i symbole z jednego zapytania.")

Gdy działa serwer języka Java, symbole obejmują klasy JDK i twoich zależności
(`List`, `Assertions`), wyświetlane po klasach samego projektu i otwierane jako
źródło biblioteki tylko do odczytu.

Znak na początku ogranicza wyszukiwanie do jednego źródła, gdy już wiesz, czego
szukasz:

| Prefiks | Przeszukuje |
| --- | --- |
| (brak) | polecenia, pliki i symbole razem |
| `>` | tylko polecenia |
| `#` | tylko pliki |
| `@` | tylko symbole |

To znaki z VS Code, wybrane dlatego, że pamięć mięśniowa dla nich już istnieje.

**Przejdź do pliku** (`nav.gotoFile`: Ctrl+P w mapach klawiszy VS Code i Sublime,
Ctrl+Shift+N w IntelliJ, ⌘P i ⌘⇧O w macOS) otwiera go z wpisanym już `#`, więc
nazwa, którą wpiszesz dalej, znajduje plik projektu, gdziekolwiek leży. W oknie
bez projektu otwiera zamiast tego Znajdź plik (`file.find`). Źródła są
pierwsze: wyniki budowania (pliki `.class` i pliki w folderach takich jak `target/`
i `build/`) są wyświetlane po każdym pasującym pliku źródłowym.

Dopóki pierwszy indeks projektu jest jeszcze budowany, selektor pokazuje
**Indeksowanie projektu…** zamiast **Nic nie znaleziono**, a Enter naciśnięty w
tym czasie otwiera pierwszy plik, gdy tylko indeks będzie gotowy.

Wyniki pozostają **pogrupowane według źródła**, a nie przeplatane według surowego
wyniku. Źródła różnią się wielkością o rzędy wielkości (dziesiątki tysięcy
symboli, tysiące plików, kilkaset poleceń), więc płaskie scalenie wypełniłoby
listę największym źródłem i wypchnęło dwa pozostałe. Każde
źródło dostaje gwarantowany udział (8 wierszy, łącznie 24), grupy konkurują swoim
*najlepszym* wynikiem, a nie liczebnością, a łączny limit przycina koniec grupy,
zamiast całkiem pomijać źródło.

**Zapytanie do jednego źródła nie ma limitu.** Gdy znak ogranicza selektor do
jednego źródła albo gdy zapytanie jest puste (co wyświetla polecenia), nie ma
mniejszego źródła, które duże mogłoby wypchnąć, więc dostajesz całą listę:
wyszukiwanie z `>` wyświetla tyle poleceń, ile paleta poleceń.

**Puste zapytanie wyświetla wszystkie polecenia** i nie dotyka żadnego innego
zbioru, więc po otwarciu widzisz listę do przeglądania, a nie puste pole. Sam znak
jest *zakresem*, a nie pustym zapytaniem: określa, co będzie przeszukiwane, i
niczego nie przegląda.

Zaznaczenie w jednym wierszu staje się początkowym zapytaniem, tak samo jak w
pasku wyszukiwania i w Znajdź w plikach.

**Wyniki plików** pochodzą z tej samej listy plików projektu co wyszukiwanie na
[Mapie projektu](/docs/project-map#searching-the-map) i
[filtr drzewa Projekt](/docs/workspace#projects), aktualizowanej podczas pracy,
i są szeregowane tak samo: najpierw nazwa dokładnie tak, jak ją wpisałeś, potem
własne źródła projektu, potem dołączony kod zewnętrzny, potem testy. Dlatego
wszystkie trzy znajdują ten sam plik jako pierwszy. Projekty są przeszukiwane do
200 000 plików i 64 poziomów w głąb, a ścieżka taka jak
`core/v1/types.go` zawęża popularną nazwę.

**Pokaż na Mapie** zaznacza podświetlony plik lub plik symbolu na
[Mapie projektu](/docs/project-map), otwierając okno Mapy w razie potrzeby.
Jego klawisz to `Alt-Enter`, gdy mapa klawiszy go nie zajmuje, w przeciwnym razie
`Shift-Enter` lub `Alt-M`; wiersz podpowiedzi go podaje.

Połowa z symbolami korzysta z własnego
[indeksu symboli projektu](/docs/code-navigation#go-to-symbol-in-project) Editory,
więc działa bez zainstalowanego serwera języka.

W [projekcie zdalnym](/docs/remote), którego host
[może uruchamiać polecenia](/docs/remote#allowing-a-host-to-run-commands), host
wyświetla pliki projektu jednym poleceniem, więc pliki są proponowane bez
przechodzenia folderu przez sieć. Dla projektu zdalnego nie ma symboli: ich
znalezienie wymagałoby odczytania każdego pliku źródłowego przez połączenie.

### Polecenia, których jeszcze nie możesz uruchomić

Polecenie, którego funkcja jest wyłączona, jest **wyświetlane, przygaszone, z
wyjaśnieniem wskazującym ustawienie, które by je włączyło**, tak samo jak w
[palecie poleceń](/docs/navigation#command-palette), więc dowiadujesz się, że
polecenie istnieje. Przygaszone wiersze są sortowane po wszystkim, co możesz
uruchomić, a zarówno kursor, jak i mysz je pomijają.

**Opis** podświetlonego wiersza pojawia się pod listą, a klawisz dokumentacji
(**`C-h`** w mapie klawiszy Emacs) otwiera dokumentację tego polecenia w
przeglądarce. Oba działają jak w palecie. Wiersz podpowiedzi na dole je podaje, obok `C-n`/`C-p`.

### Otwieranie

| Mapa klawiszy | Kombinacja |
| --- | --- |
| Emacs | `M-S-x` |
| CUA, Sublime, VS Code, IntelliJ | `Ctrl`/`Cmd`+`Shift`+`E` |

`M-S-x` wybrano, bo leży obok `M-x`.

Może też **przejąć skrót palety poleceń**: włącz *Skrót palety otwiera Szukaj
wszędzie* w **Ustawienia → Interfejs → Selektory** albo uruchom
`view.togglePaletteSearchEverywhere`. Domyślnie jest wyłączone, bo to, który
selektor otwiera dana kombinacja, to pamięć mięśniowa, a nowa wersja nie powinna
tego zmieniać za ciebie. Przełączenie niczego nie odbiera: puste zapytanie
wyświetla wszystkie polecenia dokładnie tak jak paleta, a pisanie sięga też do
plików projektu i symboli. Szukaj wszędzie zachowuje swoją własną kombinację w
obu przypadkach.

## Jak działa dopasowanie

Każdy selektor ocenia to, co wpisałeś, zamiast tylko sprawdzać, czy pasuje, i
pogrubia znaki, które dały dopasowanie.

- **Ciągłość, granice i wielkość liter.** Znak dostaje premię, gdy trafia na
  granicę słowa (początek, po separatorze, garb camelCase, przejście
  litera→cyfra) lub gdy przedłuża ciąg. Rozproszone dopasowania są karane.
  Dlatego dokładny prefiks wygrywa z akronimem, a akronim z rozrzuconym podciągiem.
- **Najlepsze dopasowanie, nie pierwsze.** Dopasowanie jest obliczane metodą
  programowania dynamicznego, a nie zachłannie od lewej do prawej, więc `mc`
  pasuje do dwóch garbów `MainController`, a nie do tego `c`, które wypada pierwsze.
- **Kilka członów, dowolna kolejność.** Białe znaki dzielą zapytanie na człony,
  które muszą pasować wszystkie, w dowolnej kolejności, więc `toggle git` znajduje
  *Git: Toggle Blame*.
- **Ścieżki znają nazwę pliku.** Filtr drzewa Projekt, pliki w Szukaj wszędzie
  i wyszukiwanie na Mapie projektu dopasowują nazwę pliku, a zapytanie zawierające
  `/` dopasowuje ścieżkę względną, więc `core/v1/types.go` lub
  `cmd/kube-scheduler` może wskazać katalog, a nie tylko plik.

Listy pogrupowane i strukturalne (akcje budowania, gałęzie, drzewo Struktura)
używają tego samego mechanizmu dopasowania, ale zachowują własną kolejność, bo
drzewo, które zmienia kolejność pod filtrem, trudniej czytać.

## Selektory skoków

Każde z poniższych otwiera selektor w oknie z legendą klawiszy w stopce. Pisz,
aby filtrować; Enter otwiera.

| Skok do | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Ostatnie pliki | `recent.jump` | `C-x C-r` | VS Code: Ctrl+R; IntelliJ: Ctrl+E |
| Symbole / struktura pliku | `structure.jump` | `M-g i` | Sublime Text: Ctrl+R; VS Code: Ctrl+Shift+O; IntelliJ: Ctrl+F12 |
| Otwarte karty | `buffer.jump` | `C-x b` | — |
| Okna narzędzi | `tool.jump` | `M-g t` | — |
| Zakładki (między plikami) | `bookmarks.jump` | `M-g b` | — |
| Notatki (między plikami) | `notes.jump` | `M-g n` | — |
| Nagłówki Markdown w całym projekcie ([więcej](/docs/markdown#completion-and-navigation)) | `project.gotoMarkdownHeading` | (paleta) | — |

Kolumna **Klawisz Emacs** to domyślna mapa klawiszy Emacs; **Inne mapy klawiszy**
podaje kombinacje przypisane w mapach klawiszy CUA, Sublime Text, VS Code i
IntelliJ IDEA (— tam, gdzie żadna nie jest przypisana). W macOS używają one
zwykle ⌘ zamiast Ctrl;
[przegląd skrótów klawiszowych](/keybindings) wymienia wszystkie mapy klawiszy.

Selektory mają wspólny wygląd i znaczniki niezapisanych plików, więc niezapisany
bufor pokazuje tę samą kropkę, którą widzisz na jego karcie. Selektor, który nie
ma nic do pokazania, mówi to („Brak zakładek w tym projekcie”), a gdy to, co
wpisałeś, niczego nie dopasowuje, pokazuje „Brak dopasowań”.

## Wyszukiwarka plików

`C-x C-f` otwiera wyszukiwarkę ścieżek w stylu `find-file` z Emacsa, z
uzupełnianiem prefiksów. Pisz i naciskaj Tab, aby uzupełnić, Enter, aby wejść do
folderu albo otworzyć (lub utworzyć) plik. Istnieje też odpowiadająca jej
wyszukiwarka folderów do wybierania katalogu.

**`C-d` otwiera folder jako projekt**, tak samo jak
[*Projekt: Otwórz folder…*](/docs/workspace) (`project.open`), i zamyka wyszukiwarkę.
Otwierany folder to:

- podświetlony folder, gdy go wybrałeś: wpisałeś jego nazwę albo przesunąłeś na
  niego podświetlenie;
- wyświetlany folder, gdy pole kończy się separatorem ścieżki, a ty nie
  przesuwałeś podświetlenia (pierwszy wiersz to tylko pierwszy element folderu,
  a nie wybór);
- na wierszu pliku: folder, w którym ten plik leży.

Legenda klawiszy pokazuje to jako „C-d otwiera jako projekt”. Jest dostępne tylko
wtedy, gdy projekty są włączone (Ustawienia → Obszar roboczy), nie w selektorze
*Projekt: Otwórz folder…* (gdzie Enter już wybiera folder) i nie w mapie
klawiszy IntelliJ dla macOS, gdzie `C-d` rozpoczyna debugowanie.

**Zapisz jako z klawiatury** (`file.saveAs`: `C-x C-w` w mapie klawiszy Emacs,
`Ctrl+Shift+S`, lub `Cmd+Shift+S` w macOS, w pozostałych)
używa tej samej karty. Zaczyna od bieżącej ścieżki pliku z zaznaczoną nazwą, więc
wpisanie nowej nazwy ją zastępuje. Folder, w którym piszesz, jest wyświetlany, a
Tab uzupełnia nazwy folderów i plików. Enter na folderze wchodzi do niego i
zachowuje nazwę pliku, więc drugi Enter zapisuje tam. W przeciwnym razie Enter
zapisuje dokładnie pod tym, co wpisałeś: pierwszy wiersz jest tylko podświetlony,
więc wpisanie `notes` obok `notes.txt` zapisuje `notes`. Przesuń podświetlenie
strzałkami na wiersz, aby wybrać ten plik lub folder. Nazwa względna jest
zapisywana obok bieżącego pliku, a `~` to twój folder domowy.

## Przełącznik kart

`C-x C-b` (`switcher.show`) otwiera przełącznik w stylu IntelliJ nad otwartymi
plikami, wyświetlonymi w kolejności kart, z bieżącą kartą wybraną na starcie.
`C-n` / `C-p` lub strzałki przesuwają po liście, puszczenie Ctrl lub naciśnięcie
Enter przełącza, a `C-g` lub Esc anuluje. To kombinacja z mapy klawiszy Emacs;
pozostałe mapy klawiszy nie przypisują temu poleceniu klawisza, więc uruchom je
z palety albo przypisz mu klawisz w Ustawienia → Mapy klawiszy.

**Bufor: Następny** (`buffer.next`) i **Bufor: Poprzedni** (`buffer.previous`)
przechodzą do karty po lub przed wybraną, zawijając na końcach.
Oba są w menu **Okno** i nie mają klawisza, dopóki go im nie nadasz.

## Wyszukiwanie w bieżącym pliku

`C-s` / `C-r` otwierają pasek Znajdź/Zamień u góry edytora. Szuka on w trakcie
pisania (przyrostowo), podświetla każde dopasowanie i pokazuje licznik „{n} z {total}”.
Ponowne `C-s` / `C-r` przechodzi do następnego lub poprzedniego
dopasowania, podobnie Enter i Shift+Enter w polu wyszukiwania; `C-g` zamyka pasek. Przełączniki wielkości liter, wyrażeń regularnych i całych słów są na pasku, wraz z
**`AB`** (zachowaj wielkość liter) i **`Sel`** (znajdź w zaznaczeniu); przycisk
czyszczenia (`✕`) opróżnia pole jednym kliknięciem.

**Zachowaj wielkość liter** dopasowuje wielkość liter każdego zastąpienia do
tekstu, który zastępuje, więc zamiana `foo` na `bar` zmienia `FOO` w `BAR`, a
`Foo` w `Bar`, zamiast sprowadzać wszystko do małych liter. `snake_case` i
`kebab-case` są traktowane segment po segmencie. **Znajdź w zaznaczeniu** włącza
się automatycznie, gdy otwierasz pasek z zaznaczeniem *wielowierszowym*:
ogranicza do niego zarówno wyszukiwanie, jak i Zamień wszystko, i podąża za
obszarem podczas edycji; zaznaczenie w jednym wierszu staje się natomiast
zapytaniem.

Zamiana obsługuje **grupy przechwytujące wyrażeń regularnych**: szukaj
`(\w+)_(\w+)` i zamień na `$2-$1`. W trybie wyrażeń regularnych `\n` i `\t` w
zastąpieniu wstawiają znak nowego wiersza i tabulację, a `\\` i `\$` ukośnik
wsteczny i znak dolara. Zastąpienie odwołujące się do grupy, której wzorzec nie
ma, zgłasza błąd i zostawia bufor nietknięty. W trybie dosłownym (bez wyrażeń
regularnych) `$` i `\` są wstawiane bez zmian.
**Alt+Enter** stawia kursor na każdym dopasowaniu naraz (zobacz
[Wiele kursorów](/docs/editing#multiple-cursors)).

Otwórz pasek w trybie zamiany przez `Ctrl+H` w mapach klawiszy CUA, Sublime i
VS Code albo `Ctrl+R` w IntelliJ (`Option+Cmd+F` i `Cmd+R` w macOS).
**Mapa klawiszy Emacs** nie ma do tego kombinacji: tam `M-%` uruchamia zamiast
tego [query-replace](/docs/editing#the-emacs-editing-model), pętlę zamiany z
potwierdzaniem, a zamiana z paska wyszukiwania nadal jest na pasku i w palecie.

Przełączniki paska wyszukiwania są też poleceniami, więc możesz je przełączać
własnym klawiszem: **Znajdź: Przełącz uwzględnianie wielkości liter**, **Znajdź:
Przełącz wyrażenie regularne**, **Znajdź: Przełącz całe słowa**, **Znajdź:
Przełącz zachowanie wielkości liter** i **Znajdź: Przełącz w zaznaczeniu**.
**Edycja: Wyczyść pole wyszukiwania** (`edit.clearSearchField`) opróżnia pole
wyszukiwania lub filtra, w którym jest klawiatura, tak jak jego `✕`.

## Wyszukiwanie w konsoli

Konsole Wyjście, Uruchamianie, Narzędzia zewnętrzne i Debugowanie, wyjście
testów w Wyniki testów oraz Dziennik aplikacji mają własny pasek wyszukiwania.
Naciśnij klawisz Znajdź swojej mapy klawiszy, gdy konsola ma klawiaturę
(Dziennik aplikacji ma też przycisk **Znajdź**), albo uruchom z palety własne
polecenie konsoli:

| Konsola | Polecenie |
| --- | --- |
| Wyjście (budowanie) | `buildOutput.find` |
| Uruchamianie | `run.findInOutput` |
| Narzędzia zewnętrzne | `externalTool.findInOutput` |
| Debugowanie | `debug.findInConsole` |
| Wyniki testów | `test.findInOutput` |
| Dziennik aplikacji | `debugLog.find` |

Żadne z nich nie ma domyślnego klawisza; przypisz go w Ustawienia → Mapy
klawiszy. Każde pokazuje swój panel i otwiera pasek. Pasek szuka w trakcie
pisania, zaczynając od miejsca, w którym był kursor przy otwarciu, podświetla
każde dopasowanie i pokazuje licznik. Enter przechodzi do następnego dopasowania,
a Shift+Enter do poprzedniego, z zawijaniem, a ponowne naciśnięcie Znajdź lub
ponowne uruchomienie polecenia też przechodzi do następnego dopasowania. Escape
zamyka pasek i oddaje klawiaturę tekstowi. W terminalu także naciśnięcie Znajdź
przy otwartym pasku przechodzi do następnego dopasowania; zobacz
[Wyszukiwanie w terminalu](/docs/terminal#find-in-the-terminal).

## Occur

**Edycja: Wystąpienia…** (`edit.occur`; `M-s o` w mapie klawiszy Emacs) to
**Znajdź ▸ Wyświetl pasujące wiersze…** na pasku menu. Wyświetla w selektorze
klawiaturowym każdy wiersz bieżącego bufora pasujący do wyrażenia regularnego, a
wybranie wiersza przenosi do niego. To odpowiednik Znajdź w plikach ograniczony
do bufora, a własny filtr selektora zawęża listę dalej w trakcie pisania.

## Znajdź w plikach

`C-S-f` otwiera okno narzędzi **Znajdź w plikach** i umieszcza kursor w polu
zapytania; gdy okno jest już otwarte, przenosi tam kursor, a ponowne naciśnięcie
z wnętrza okna je zamyka. Przeszukuje aktywny projekt (pomijając katalogi
zaczynające się od kropki, pliki binarne i pliki większe niż 2 MB) oraz tekst
otwartych buforów w pamięci, więc niezapisane zmiany są uwzględniane. Wyniki są
pogrupowane według pliku; Enter lub dwukrotne kliknięcie przenosi do
dopasowania. Wielkość liter, wyrażenia regularne i całe słowa działają tu tak
samo. Menu kontekstowe dopasowania (albo klawisz Menu, albo Shift+F10) ma
**Otwórz** i **Kopiuj**, a klawisz Kopiuj twojej mapy klawiszy kopiuje wiersz
wybranego dopasowania lub ścieżkę z nagłówka pliku. Jako polecenia są to
**Znajdź w plikach: Otwórz dopasowanie** (`searchResults.openSelected`) i
**Znajdź w plikach: Kopiuj wiersz** (`searchResults.copySelected`).

![Okno narzędzi Znajdź w plikach obok pliku Java: zapytanie discountFor, przełączniki wielkości liter, wyrażeń regularnych i całych słów, pola zamiany oraz uwzględniania i wykluczania, a potem 4 dopasowania w 4 plikach pogrupowane pod Pricing.java, Shelf.java, ShelfTest.java i README.md](/screenshots/docs/find-in-files.png "Znajdź w plikach: dopasowania pogrupowane według pliku, z plakietką ripgrep, gdy to on wyszukiwał.")

Gdy **Wyklucz z wyszukiwania pliki i foldery z .gitignore** jest włączone
(Ustawienia → Wyszukiwanie, domyślnie włączone), Znajdź w plikach pomija to, co
wyklucza `.gitignore` projektu. Pomija też każdy folder `node_modules`, nawet w
projekcie, który nie ma jeszcze `.gitignore`, bo `node_modules` często zawiera
dziesiątki tysięcy plików. Indeks symboli, Przejdź do pliku, Szukaj wszędzie,
okno TODO i filtr drzewa Projekt pomijają go w ten sam sposób. Aby szukać w
środku, dodaj `!node_modules/` do `.gitignore` albo wskaż go we wzorcu
uwzględniania, takim jak `node_modules/react/**`. Przy wyłączonym ustawieniu
indeks symboli i Przejdź do pliku biorą najpierw pliki samego projektu, a
`node_modules` po nich, więc ich limit plików nie wyczerpuje się, zanim dojdą do
twojego kodu.

Znajdź w plikach zatrzymuje się na 5000 dopasowań i informuje o tym, gdy się tam
zatrzyma. Wbudowane wyszukiwanie i ripgrep pomijają pliki większe niż 2 MB, takie
jak zbudowany `dist/bundle.min.js`, nie licząc ich, więc wyniki mówią
*(obcięte)* tylko wtedy, gdy wyszukiwanie przerwano przed końcem: na limicie
dopasowań lub plików albo na folderze, którego nie dało się odczytać.

**Zamień w plikach** przepisuje dopasowania w całym projekcie po potwierdzeniu:
otwarte bufory są edytowane w pamięci (z możliwością cofnięcia), a zamknięte
pliki są przepisywane na dysku z zachowaniem ich znaków końca wiersza.
Wyszukiwanie jest potem uruchamiane ponownie, aby odświeżyć panel.

Istnieje też lekkie **okienko Znajdź w plikach** (`search.inFilesPopup`), jeśli
wolisz szybkie wyszukiwanie z klawiatury bez otwierania okna narzędzi.

Gdy ripgrep jest zainstalowany, Znajdź w plikach używa go, aby szukać szybciej
(**Używaj ripgrep, gdy jest dostępny** w Ustawienia → Wyszukiwanie, domyślnie
włączone). W [folderze zdalnym](/docs/remote) wyszukiwanie wykonuje jednym
poleceniem ripgrep samego hosta, gdy host [może uruchamiać polecenia](/docs/remote#allowing-a-host-to-run-commands)
i ma `rg`; w przeciwnym razie każdy plik jest odczytywany przez połączenie. To,
czy ten komputer ma ripgrep, nie ma tam znaczenia.

## Zwijanie

Margines ma strzałkę zwijania obok każdego obszaru, który można zwinąć. Poza
klikaniem w nią:

| Działanie | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Zwiń w miejscu kursora | `view.fold` | `C-c C-f` | Sublime Text: Ctrl+Shift+[ |
| Rozwiń w miejscu kursora | `view.unfold` | `C-c C-u` | Sublime Text: Ctrl+Shift+] |
| Przełącz zwinięcie w miejscu kursora | `view.toggleFold` | `C-c C-t` | — |
| Zwiń wszystko | `view.foldAll` | `C-c f` | IntelliJ: Ctrl+Shift+- |
| Rozwiń wszystko | `view.unfoldAll` | `C-c u` | Sublime Text: Ctrl+K Ctrl+0; IntelliJ: Ctrl+Shift+= |
| Zwiń według poziomu zagnieżdżenia (1 do 7) | `view.foldLevel1` … `7` | (paleta) | — |
| Zwiń / rozwiń rekurencyjnie | `view.foldRecursively` / `view.unfoldRecursively` | (paleta) | — |
| Przejdź do nadrzędnego / następnego / poprzedniego zwinięcia | `view.gotoParentFold` … | (paleta) | — |
| Zwiń zaznaczenie | `view.createFoldFromSelection` | (paleta) | — |
| Usuń swoje ręczne zwinięcia | `view.removeManualFolds` | (paleta) | — |
| Zwiń wszystkie komentarze blokowe | `view.foldAllBlockComments` | (paleta) | — |
| Zwiń / rozwiń wszystkie znaczniki `#region` | `view.foldAllMarkerRegions` | (paleta) | — |
| Zwiń / rozwiń wszystko oprócz miejsca kursora | `view.foldAllExcept` / `view.unfoldAllExcept` | (paleta) | — |

![Shelf.java po Zwiń wszystko: każda metoda i komentarze javadoc zwinięte do jednego wiersza, ze strzałką zwijania na marginesie obok każdego obszaru](/screenshots/docs/fold-all.png "Zwiń wszystko zwija każdy obszar; strzałki na marginesie rozwijają je po jednym.")

**Zwiń poziom *n*** zwija wszystko na danej głębokości zagnieżdżenia, jak
`Ctrl+K Ctrl+1..7` w VS Code. **Zwiń rekurencyjnie** zwija obszar w miejscu
kursora *oraz* wszystko, co jest w nim zagnieżdżone, a rozwijanie rekurencyjne
odsłania całe poddrzewo. Trzy polecenia **Przejdź do … zwinięcia** przenoszą
kursor do nagłówka zwinięcia, najpierw go odsłaniając, jeśli jest ukryty. Żadne z
nich nie ma domyślnego klawisza; przypisz je w Ustawienia → Mapy klawiszy.

### Własne zwinięcia

**Zwiń zaznaczenie** tworzy zakres zwinięcia z dowolnych wybranych wierszy, bez
podstawy składniowej. W odróżnieniu od wykrytego obszaru, który jest obliczany od
nowa z tekstu w trakcie pisania, zakres ręczny jest śledzony przez twoje zmiany i
**przetrwa ponowne uruchomienie** razem z resztą sesji. **Usuń ręczne zakresy
zwinięć** czyści je dla pliku, po zapytaniu; sam tekst się nie zmienia.

**Zwiń wszystkie komentarze blokowe** i **Zwiń wszystkie znaczniki `#region`**
zwijają dokładnie te elementy. Rozpoznawane rodziny znaczników to `//#region`,
`//region`, `#region`, `# region`, `#pragma region`, `<!-- #region -->` i
`--region`; Markdown i Markwhen są wyłączone, bo `# region` jest tam poprawnym
nagłówkiem.
**Zwiń wszystko oprócz kursora** zwija wszystko poza blokiem, w którym jesteś.
Zwiń wszystko, Rozwiń wszystko i pozostałe zostawiają kursor tam, gdzie był, albo
umieszczają go na zwinięciu, które go teraz ukrywa.

Wszystkie te zwinięcia **łączą się** ze zwinięciami wykrytymi przez Editorę i z
tymi, które zgłasza serwer języka, zamiast je zastępować.

Gdy działa [serwer języka](/docs/lsp-editing#folding-and-selection), obszary
zwijania pochodzą z serwera, a nie z analizy nawiasów i wcięć, więc bloki
importów i javadoc zwijają się jako pojedyncze obszary. Zwinięte obszary są
zapisywane dla każdego pliku i przywracane z twoją sesją.

## Wstecz i naprzód

Skacz po kodzie i przechodź przez historię nawigacji za pomocą **Przejdź: Wstecz**
(`nav.back`) i **Przejdź: Naprzód** (`nav.forward`), jak przyciskami wstecz/naprzód
w przeglądarce, ale dla kursora.

| Mapa klawiszy | Wstecz | Naprzód |
| --- | --- | --- |
| Emacs | `M-,` | `C-M-,` |
| CUA | `Ctrl+Alt+Left` (`Cmd+[` w macOS) | `Ctrl+Alt+Right` (`Cmd+]` w macOS) |
| Sublime | `Alt+-` (`Ctrl+-` w macOS) | `Alt+Shift+-` (`Ctrl+Shift+-` w macOS) |
| VS Code | `Ctrl+Alt+-` (`Ctrl+-` w macOS) | `Ctrl+Shift+-` |
| IntelliJ | `Ctrl+Alt+Left` (`Option+Cmd+Left` lub `Cmd+[` w macOS) | `Ctrl+Alt+Right` (`Option+Cmd+Right` lub `Cmd+]` w macOS) |

### Ostatnie miejsca

**Przejdź: Ostatnie miejsca…** (`nav.recentLocations`) wyświetla ślad sesji od
najnowszych, a każdy wiersz pokazuje **wiersz, w którym byłeś**. Miejsce takie
jak `Foo.java:214` nic nie mówi o tym, dlaczego tam byłeś, a tekst wiersza
zwykle tak.

Czyta ten sam ślad, po którym chodzi Wstecz, zamiast prowadzić drugi dziennik,
więc selektor i Wstecz nigdy nie różnią się co do tego, gdzie byłeś.

Selektor też pokazuje **podgląd**: podświetlony wiersz jest pokazywany w
edytorze, gdy zaznaczenie się przesuwa, a zamknięcie selektora przywraca
wszystko na miejsce. Bez tego przywracania przeglądanie listy strzałkami i
naciśnięcie Escape zostawiłoby cię tam, gdzie zatrzymał się kursor. Podgląd nawiguje bez przejmowania fokusu i bez zapisywania
historii, więc przeglądanie selektora samo nie staje się czymś, przez co trzeba
wracać, a miejsce, którego plik nie jest otwarty, trafia na
[kartę podglądu](/docs/code-navigation#preview-tabs), więc lista dwudziestu miejsc
kosztuje jedną kartę, a nie dwadzieścia.

## AceJump

`M-g j` oznacza etykietami każde widoczne wystąpienie następnego znaku, który
wpiszesz. Wpisz etykietę, aby przenieść tam kursor. **Esc** lub `C-g` anuluje.
To najszybszy sposób, aby przenieść kursor do czegoś, co widzisz. **Tryb wierszy**
(`nav.aceJumpLine`, `M-g S-l`) oznacza etykietami każdy widoczny wiersz, więc
możesz skoczyć prosto do jednego z nich.

## Między edytorem a oknami narzędzi

**Okno: Inne** (`window.other`) przenosi klawiaturę z edytora do następnego
otwartego okna narzędzi i dalej w kółko z powrotem do edytora. **Okno: Inne,
wstecz** (`window.otherReverse`) idzie w drugą stronę. Każda mapa klawiszy
przypisuje oba, a oba są w menu **Okno**:

| Mapa klawiszy | Inne | Inne, wstecz |
| --- | --- | --- |
| Emacs | `C-x o` | `C-x S-o` |
| CUA, Sublime, VS Code, IntelliJ | `Alt+Page Down` (`Option+Page Down` w macOS) | `Alt+Page Up` (`Option+Page Up` w macOS) |

## Zamykanie okien narzędzi

`M-g` zamyka okno narzędzi, które ma fokus (dowolne), i oddaje fokus
edytorowi. *Widok: Zamknij bieżące okno narzędzi* (`view.closeFocusedToolWindow`,
`C-x 0`) robi to samo jako zwykłe polecenie.
