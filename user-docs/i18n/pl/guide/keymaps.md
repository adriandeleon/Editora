---
title: Mapy klawiszy i skróty klawiszowe
description: "Przełączaj się między pięcioma wbudowanymi mapami klawiszy i przypisuj na nowo dowolne polecenie."
source: 9460edf453f0
---

Editora jest przede wszystkim do obsługi z klawiatury, a każda akcja jest poleceniem, więc warstwę
klawiatury możesz zmienić w całości.

## Pięć map klawiszy

Editora ma pięć kompletnych map klawiszy, do wyboru w **Ustawienia → Mapy klawiszy** albo przez
`keymap.select`:

- **Emacs** (domyślna)
- **CUA**
- **Sublime Text**
- **VS Code**
- **IntelliJ IDEA**

Żadna z nich nie jest modalna: to różne przypisania kombinacji do poleceń
na tych samych identyfikatorach poleceń, więc przełączenie zmienia skróty, nie
odcinając żadnej funkcji. Dla modalnej edycji Vima włącz
[Tryb Vim](/docs/vim) nad dowolną z nich. Przełączanie działa **na żywo, bez ponownego uruchamiania**, a każda
podpowiedź kombinacji aktualizuje się razem z nim: pasek menu, menu kontekstowe i listy rozwijane, podpowiedzi
paska narzędzi i przycisków, paleta poleceń, podpowiedzi okien narzędzi i skróty na stronie
powitalnej. Podpowiedzi są zapisane w notacji
aktywnej mapy klawiszy i platformy: `Ctrl+Shift+P`, `⇧⌘P` albo notacja Emacsa w
mapie klawiszy Emacs.

Cofanie i przełączanie komentarza mają też kombinacje, które da się wpisać na klawiaturach, na których
`/` wymaga Shift: `C-x u`, `C-_` i Ctrl+Shift+7 cofają w mapie klawiszy Emacs,
a Ctrl+Shift+7 lub ukośnik z klawiatury numerycznej przełączają komentarz w pozostałych mapach klawiszy.

W macOS mapy klawiszy inne niż Emacs przeważnie używają ⌘ tam, gdzie
[spis skrótów klawiszowych](/keybindings) pokazuje Ctrl. Kilka kombinacji różni się nie tylko
modyfikatorem, tam gdzie macOS rezerwuje oczywisty wybór: na przykład Zamień to ⌥⌘F zamiast
Ctrl+H w mapach klawiszy CUA, Sublime Text i VS Code. Paleta
poleceń zawsze pokazuje kombinację obowiązującą na Twoim komputerze. Emacs używa klawisza Control
na każdej platformie.

Notacja Emacsa czyta `C-` jako Ctrl, `M-` jako Alt (Option w macOS), a `S-` jako
Shift, a spacja oddziela kroki sekwencji: `C-x C-s` to Ctrl+X, potem
Ctrl+S.

## Klawisze, które mogą nastąpić po prefiksie

Naciśnij pierwszy klawisz sekwencji, na przykład `C-x` w mapie klawiszy Emacs lub
`Ctrl+K` w mapie VS Code, i chwilę poczekaj: karta u dołu
okna wyświetli każdy klawisz, który może nastąpić, wraz z poleceniem, które uruchamia. Klawisz, który
prowadzi dalej, jak `C-x v`, pokazuje, ile poleceń się za nim kryje, a
naciśnięcie go wyświetla z kolei te klawisze. Lista podąża za obowiązującą mapą klawiszy i
Twoimi własnymi przypisaniami, układa się w kolumny, gdy jest długa, i znika, gdy tylko
sekwencja zostanie wykonana lub anulowana.

Karta nigdy nie przejmuje klawiatury: następny klawisz robi to, co zrobiłby
bez niej. Sekwencja wpisana szybko, jak `C-x C-s`, kończy się, zanim
karta się pojawi, więc wtedy w ogóle jej nie widać.

![Shelf.java po C-x w mapie klawiszy Emacs: karta u dołu okna wymienia w czterech kolumnach każdy klawisz, który może nastąpić, z jego poleceniem, na przykład C-s Zapisz, C-f Znajdź plik…, o Inne (edytor / okno narzędzi) oraz v +11 poleceń dla klawisza, który prowadzi dalej](/screenshots/docs/keymap-prefix-card.png "Karta po C-x: każdy następny klawisz i polecenie, które uruchamia.")

## Menu i przyciski z klawiatury

**Widok: Przenieś fokus na pasek menu** (`view.focusMenuBar`) otwiera pierwsze menu, a stamtąd
klawisze strzałek przechodzą po pasku menu. Jest pod F10 w mapach klawiszy Emacs i IntelliJ
IDEA oraz pod Ctrl+Shift+F10 w mapach CUA, VS Code i Sublime Text,
gdzie F10 wykonuje krok debugera. W macOS pasek menu jest systemowy, więc
polecenie każe zamiast tego użyć systemowego skrótu.

Klawisz **Menu** lub **Shift+F10** (także w macOS) otwiera menu kontekstowe zaznaczonego wiersza
w każdej liście, drzewie i tabeli, przy tym wierszu. Wiersz menu
kontekstowego lub listy rozwijanej pokazuje klawisz polecenia, które uruchamia, tak jak
pasek menu, a wiersz, który usuwa, odrzuca, wycofuje lub resetuje coś, jest
narysowany na czerwono.

Każdy wiersz menu kontekstowego i każdy przycisk panelu jest też poleceniem,
więc paleta do niego sięga i możesz przypisać mu klawisz zgodnie z częścią
[Przypisywanie poleceń](#rebinding-commands). Takie polecenie działa na tym, na czym
jest klawiatura: na zaznaczonym wierszu, karcie lub aktywnej karcie edytora. Gdy nic tam nie ma
albo na wierszu, którego menu by go nie zaproponowało, pasek stanu o tym informuje i
nic się nie dzieje. Podpowiedź przycisku pokazuje klawisz jego polecenia. Dla list
stron Ustawień i pozostałych okien polecenia **Lista** robią to, co
menu wiersza: *Lista: Otwórz*, *Lista: Kopiuj*, *Lista: Zmień nazwę…*, *Lista: Włącz lub
wyłącz*, *Lista: Usuń*, *Lista: Przesuń w górę* i *Lista: Przesuń w dół*.

Tab przechodzi przez zawartość okna i pomija pasek narzędzi, paski
okien narzędzi, przyciski w nagłówku okna narzędzi i przyciski panelu, które
uruchamia też polecenie; do nich dotrzesz przez ich polecenia, paletę lub menu.

## Klawisze w polach tekstowych

Klawisze edycji Twojej mapy klawiszy działają też w polach tekstowych Editory: w wyszukiwarce plików
i w każdym selektorze i monicie, w paskach wyszukiwania edytora, w konsolach,
terminalu i kartach Mapy projektu oraz w polach okien dialogowych. W mapie klawiszy
Emacs to `C-a` i `C-e`, `C-k` i `C-y` oraz `M-DEL`, który usuwa
słowo przed kursorem (w ścieżce po jednym folderze); w pozostałych mapach klawiszy
Ctrl+V, Ctrl+X, Ctrl+C i Ctrl+Z (⌘ w macOS). Pole nadal samo obsługuje
Enter, Tab i Esc.

## Klawisze debugera

Każda mapa klawiszy przypisuje polecenia debugera. Te z mapy klawiszy Emacs są wymienione w części
[Debugowanie](/docs/debugging); poza nimi `C-c C-d`, a po nim
`r` uruchamia ponownie, `v` pokazuje wartość przy kursorze, `x` oblicza wyrażenie, `w` dodaje
obserwowane wyrażenie, `l` wyświetla punkty przerwania, `m` je wycisza, `t` włącza lub wyłącza
punkt przerwania w wierszu kursora, `1` przełącza tymczasowy punkt przerwania, `s` wykonuje inteligentne
wejście, `f` uruchamia ponownie ramkę, a `h` stosuje zmiany kodu. Z Shift
`C-c C-d S-u` uruchamia do kursora z pominięciem wszystkich punktów przerwania, `C-c C-d S-a`
dołącza ponownie do ostatniego adresu, a w Javie `C-c C-d S-m` przełącza punkt przerwania
w metodzie, `C-c C-d S-w` punkt obserwacji pola, a `C-c C-d S-l`
[punkt przerwania w lambdzie](/docs/debugging-breakpoints#lambda-breakpoints). Pozostałe mapy klawiszy nie mają
klawiszy dla punktów przerwania w metodach i punktów obserwacji pól.

Mapy klawiszy CUA i Sublime Text używają klawiszy funkcyjnych VS Code:

| Klawisz | Akcja |
| --- | --- |
| F5 | Start lub kontynuacja |
| Shift+F5 | Zatrzymaj |
| Ctrl+Shift+F5 | Uruchom ponownie |
| F6 | Wstrzymaj (tylko CUA: w Sublime Text F6 to sprawdzanie pisowni) |
| F9 | Przełącz punkt przerwania |
| Shift+F9 | Przełącz punkt przerwania w lambdzie (Java) |
| F10 | Przejdź nad |
| F11 | Wejdź do, gdy program jest wstrzymany, w przeciwnym razie pełny ekran |
| Shift+F11 | Wyjdź z |
| Ctrl+Shift+Y | Otwórz okno Debugowanie (⌘⇧Y w macOS) |

Ponieważ F11 wchodzi do funkcji tylko, gdy program jest wstrzymany, pełny ekran ma też
Ctrl+Alt+F w tych dwóch mapach klawiszy (Ctrl+⌘F w macOS). Mapa klawiszy VS Code ma
te same klawisze debugera, przy czym F11 to zawsze Wejdź do, a Ctrl+Shift+D (⌘⇧D) otwiera
okno Debugowanie. Nie ma klawisza pełnego ekranu; użyj **Okno ▸ Przełącz pełny ekran** albo
palety.

Mapa klawiszy IntelliJ IDEA dodaje do swoich zwykłych klawiszy debugera Ctrl+F5 Uruchom ponownie, Alt+F8 Oblicz, Ctrl+Alt+F8
Pokaż wartość przy kursorze, Ctrl+Shift+F8 Punkty przerwania, Ctrl+Alt+Shift+F8 Przełącz
tymczasowy punkt przerwania (⌥⇧⌘F8 w macOS), Ctrl+Alt+F9 Wymuś uruchomienie do kursora (⌥⌘F9
w macOS), Shift+F7 Inteligentne wejdź do i Ctrl+F9 Zastosuj zmiany
kodu.

Niektóre klawisze debugera są takie same w każdej mapie klawiszy. Gdy program jest wstrzymany,
Ctrl+Space uzupełnia wyrażenie w polu obliczania, w oknie Oblicz,
w monicie obserwowanego wyrażenia oraz w warunku i komunikacie dziennika punktu przerwania, a wpisanie `.`
otwiera tę samą listę. W polach obliczania Shift+Enter zaczyna fragment
kilku wierszy, który oblicza Ctrl+Enter; działają tam też klawisze edycji Twojej
mapy klawiszy. Alt+kliknięcie wyrażenia w edytorze je oblicza
([Szybkie obliczenie](/docs/debugging-values#quick-evaluate)).
W okienku wartości polecenia Pokaż wartość przy kursorze klawisze strzałek przesuwają i rozwijają,
Enter rozwija wiersz lub wczytuje następną stronę, Shift+Enter dodaje wiersz do
Obserwowanych, Ctrl+C (⌘C w macOS) kopiuje jego wartość, a Esc zamyka okienko. Zobacz
[Podgląd wartości](/docs/debugging-values#inspecting-values).

## Kombinacje dla Javy

Mapa klawiszy **IntelliJ IDEA** używa kombinacji IntelliJ dla narzędzi Javy:

| Kombinacja | Polecenie |
| --- | --- |
| Alt+Enter | Szybkie poprawki |
| Shift+F6 | Zmień nazwę |
| F2 / Shift+F2 | Następny / poprzedni problem |
| Ctrl+F1 | Pokaż problem przy kursorze |
| Alt+Insert | Generuj (Nowy w drzewie Projekt) |
| Ctrl+O / Ctrl+I | Przesłoń / implementuj metody |
| Ctrl+Alt+L / Ctrl+Alt+O | Formatuj / uporządkuj importy |
| Ctrl+N, Ctrl+Alt+Shift+N | Przejdź do symbolu w obszarze roboczym |
| Ctrl+Alt+B / Ctrl+Shift+B | Przejdź do implementacji / definicji typu |
| Ctrl+H / Ctrl+Alt+H | Hierarchia typów / wywołań |
| Ctrl+P | Informacje o parametrach |
| Ctrl+Shift+I | Podejrzyj definicję |
| Ctrl+Shift+T | Powiązany plik (test ⇄ klasa) |
| Ctrl+Alt+V / C / F / M / P / N | Wyodrębnij zmienną / stałą / pole / metodę, wprowadź parametr, wstaw w miejscu użycia |
| F6 / Ctrl+F6 | Przenieś / zmień sygnaturę |
| Ctrl+Alt+Shift+T | Refaktoryzuj to |
| Ctrl+Alt+T | Otocz fragmentem |
| Ctrl+J | Wstaw fragment kodu |
| Ctrl+Shift+Enter | Dokończ instrukcję |
| Ctrl+Shift+Space | Inteligentne uzupełnianie typów |
| Ctrl+Alt+Left / Right | Wstecz / dalej |
| Ctrl+Shift+F10 | Uruchom kontekst przy kursorze: test przy kursorze (klasę, gdy kursor jest nad jej deklaracją), w przeciwnym razie `main` klasy, a w ostateczności plik |
| Ctrl+U | Przejdź do metody nadrzędnej |
| Ctrl+Alt+Shift+C | Kopiuj w pełni kwalifikowaną nazwę (Copy Reference w IntelliJ) |
| Ctrl+Alt+F7 | Znajdź użycia |
| Ctrl+Shift+= / Ctrl+Shift+- (także na klawiaturze numerycznej) | Rozwiń wszystkie / zwiń wszystkie zwinięcia |

Zatem w tej mapie klawiszy F2 nie oznacza Zmień nazwę (robi to Shift+F6), a Alt+Insert to Nowy tylko w
drzewie Projekt; Nowy plik gdzie indziej to Ctrl+Alt+Insert. W macOS mapa klawiszy idzie
za IntelliJ: ⌘N to Generuj w edytorze i Nowy w drzewie Projekt, Nowy plik
to ⌃⌘N, ⌃I to Przesłoń/implementuj metody, ⌘J to Wstaw fragment kodu, ⌃⇧R uruchamia
kontekst przy kursorze, ⌘U przechodzi do metody nadrzędnej, ⌘⇧= / ⌘⇧- rozwijają i zwijają wszystkie zwinięcia, a ⌘[ / ⌘] przechodzą wstecz
i dalej. Powiększenie tekstu zachowuje Ctrl+= / Ctrl+- (⌘= / ⌘-). Paleta poleceń
znajduje też polecenia po nazwach, jakich używają dla nich IntelliJ i VS Code: **Optimize Imports**,
**Show Context Actions**, **Reformat Code**, **Find Usages**, **Go to Test**,
**Copy Reference**, **Show Call Hierarchy**, **Find Action**, **Super Method** i inne; wpisana
w całości, taka nazwa pojawia się na pierwszym miejscu. Menu w tej mapie klawiszy pokazują Alt+Enter dla Akcji kodu. Mapa
klawiszy **VS Code** przypisuje Ctrl+F12 Przejdź do implementacji, Alt+F12 Podejrzyj definicję,
Ctrl+T Przejdź do symbolu w obszarze roboczym, Shift+Alt+F Formatuj dokument, Shift+Alt+O
Uporządkuj importy i Ctrl+Shift+Space Pomoc dotycząca sygnatury (⌘F12, ⌥F12, ⌘T, ⇧⌥F, ⇧⌥O
i ⇧⌘Space w macOS). Mapa klawiszy **CUA** ma te same klawisze serwera języka
co VS Code: F2 Zmień nazwę, F12 Przejdź do definicji, Shift+F12 Znajdź odwołania, Ctrl+.
Akcje kodu (⌘. w macOS) i Shift+Alt+F Formatuj dokument. Ctrl+Space otwiera
listę uzupełniania w każdej mapie klawiszy oprócz Emacs, gdzie ustawia znacznik, a
`C-M-i` lub `M-/` uzupełnia. **Sublime Text**
dodaje Ctrl+Shift+R Przejdź do symbolu w obszarze roboczym (⌘⇧R) i Shift+Alt+F Formatuj
dokument. Domyślna mapa klawiszy **Emacs** zbiera polecenia serwera
języka pod prefiksem `C-c l` (`C-c l a` akcje kodu, `C-c l g` generowanie,
`C-c l t` refaktoryzuj to, `C-c l r` zmiana nazwy, `C-c l f` formatowanie, `C-c l o` porządkowanie
importów, `C-c l e` problem przy kursorze, `C-c l u` cofnięcie ostatniej refaktoryzacji i
inne), `M-g s` dla Przejdź do symbolu w obszarze roboczym, z `M-g M-n` / `M-g M-p` dla następnego i poprzedniego problemu oraz `M-,` /
`C-M-,` dla wstecz i dalej. Każda mapa klawiszy przypisuje Wstecz i Dalej. Strona
[Skróty klawiszowe](/keybindings) wymienia je wszystkie.

## Przypisywanie poleceń

Strona **Ustawienia → Mapy klawiszy** wyświetla każde polecenie z jego bieżącą kombinacją.
**Pomoc → Skróty klawiszowe** (`help.keyboardShortcuts`, *Skróty klawiszowe*
w palecie) otwiera ją z dowolnego miejsca. Kliknij wiersz albo przejdź do niego
klawiszami strzałek i naciśnij Enter, aby pokazać jego przyciski:

- **Nagraj** przechwytuje nową kombinację. Sekwencje wielu klawiszy, takie jak `C-x C-s`, działają.
  Pole pokazuje kombinację w notacji aktywnej mapy klawiszy (`Ctrl+Shift+K`,
  `⇧⌘K` lub `C-S-k` w mapie klawiszy Emacs), podobnie jak pytanie o
  kolidującą kombinację i komunikat na pasku stanu. Enter ją zapisuje, a Esc anuluje.
- **Przywróć** przywraca domyślną kombinację polecenia. Jeśli inne polecenie zajęło
  tę kombinację, Editora najpierw pyta, bo tamto polecenie ją straci.
- **Usuń** usuwa przypisanie polecenia. Delete lub Backspace na wierszu robi to samo.
  Usunięte lub przywrócone przypisanie wraca dzięki poleceniu
  [Edycja: Cofnij ostatnie usunięcie](/docs/undo-history#undo-last-removal).
- **Przywróć wszystkie skróty** czyści wszystkie nadpisania używanej mapy klawiszy. Nadpisania
  zrobione w innej mapie klawiszy zostają przy tamtej mapie.

Kombinacja nie może zaczynać się od klawisza, który wpisuje znak, na przykład litery,
cyfry, znaku interpunkcyjnego lub spacji bez modyfikatora innego niż Shift. Po przypisaniu taki klawisz
uruchamiałby polecenie wszędzie, gdzie piszesz, więc Editora go odrzuca i prosi o
dodanie Ctrl, Alt lub innego modyfikatora. Gdy nowa kombinacja koliduje z istniejącymi
przypisaniami, Editora je wymienia i pyta przed przypisaniem.

![Ustawienia na stronie Mapy klawiszy: menu mapy klawiszy ustawione na Emacs, a pod nim filtrowana lista wszystkich poleceń z kombinacją lub oznaczeniem Nieprzypisany](/screenshots/docs/settings-keymaps.png "Ustawienia → Mapy klawiszy: wybierz mapę klawiszy, a potem przypisz dowolne polecenie na liście poniżej.")

Pole **Filtruj polecenia…** dopasowuje każde wpisane słowo, w dowolnej kolejności, więc
`save file` znajduje **Plik: Zapisz**. Możesz też wpisać kombinację w dowolnej notacji:
`Ctrl+S`, `C-s`, `⇧⌘S` lub sekwencja jak `Ctrl+K Ctrl+W` wyświetla polecenia przypisane do
tej kombinacji, zapisanej tak, jak zapisuje ją aktywna mapa klawiszy.

Zmiany obowiązują na żywo we wszystkich oknach. Twoje nadpisania są zapisywane w
`settings.json` (nazwa `keymap` plus wpisy dla poszczególnych poleceń) i nakładają się na
aktywną mapę klawiszy, więc przechowujesz tylko to, co zmieniasz. Nadpisania są przechowywane **osobno dla każdej
mapy klawiszy**: przełączenie mapy klawiszy nie usuwa przypisań niezwiązanych klawiszy, a powrót
przywraca przypisania, które tam zrobiłeś. Skróty poleceń, których żadna mapa klawiszy
domyślnie nie przypisuje (zapisanych makr, narzędzi zewnętrznych i konfiguracji uruchamiania), idą natomiast
za Tobą do nowej mapy klawiszy. Gdy nowa mapa klawiszy używa już tej kombinacji albo
kombinacja kolidowałaby z którąś z jej kombinacji, skrót zostaje przy mapie klawiszy, w której
został utworzony, i wraca, gdy przełączysz się z powrotem.

Twoje nadpisania to **jeden zestaw dla wszystkich systemów operacyjnych**. W mapie klawiszy z
wariantem dla macOS (CUA, VS Code, IntelliJ IDEA i Sublime Text) kombinacja nagrana
z Ctrl jest używana z ⌘ na Macu, a kombinacja nagrana z ⌘ na Macu jest używana
z Ctrl w Windows i Linuksie. Kombinacje mapy klawiszy Emacs są wszędzie
takie same. Kombinacja, którą da się wpisać tylko na Macu (klawisz Control w mapie klawiszy, która stawia
⌘ tam, gdzie pozostałe mają Ctrl, albo ⌘ w mapie klawiszy Emacs), zostaje tylko na Macu,
a Windows i Linux zachowują kombinację, którą miały dla tego polecenia.
[Synchronizacja ustawień](/docs/settings-sync#shortcuts) może przenieść Twoje nadpisania, dla
każdej mapy klawiszy, na inne komputery; to, której mapy klawiszy używa każdy z nich, pozostaje jego
sprawą.

## Strony referencyjne

- Strona [Polecenia](/commands) wymienia każde polecenie pogrupowane według obszaru, z
  opisem i domyślną kombinacją w każdej mapie klawiszy.
- Strona [Skróty klawiszowe](/keybindings) pokazuje przypisania każdej mapy klawiszy pogrupowane według
  obszaru, z kartą dla każdej mapy klawiszy.

## Tryb Vim

[Tryb Vim](/docs/vim) (alfa) nie jest szóstą mapą klawiszy, lecz warstwą nad tą, którą
wybierzesz: Vim zabiera klawisze, których potrzebuje, a kombinacje mapy klawiszy robią całą resztę.
**Ustawienia → Mapy klawiszy → Vim** go włącza i określa, które klawisze Control trafiają do Vima,
a które do mapy klawiszy.
