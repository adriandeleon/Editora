---
title: Markdown, Mermaid i podgląd
description: "Podgląd Markdown na żywo, polecenia formatowania, linki wiki, lintowanie, wzory LaTeX, Mermaid oraz eksport do PDF, HTML, Worda lub OpenDocument."
source: f4bb37411445
---

Editora renderuje Markdown natywnie (bez wbudowanej przeglądarki) i dodatkowo daje plikom Markdown
pełny zestaw pomocy przy edycji. Pliki z rozszerzeniem `.md`, `.markdown`, `.mdown`,
`.mkd`, `.mkdn`, `.mdwn`, `.mdx`, `.Rmd` i `.qmd` otwierają się jako Markdown.

Ta strona opisuje [podgląd](#live-preview), [edytowanie](#editing),
[tabele](#tables), [formatowanie](#formatting),
[uzupełnianie i nawigację](#completion-and-navigation),
[linki, linki wiki i linki zwrotne](#links-wiki-links-and-backlinks),
[lintowanie](#linting-math-and-editing-aids), [Mermaid](#mermaid-diagrams),
[eksport](#export-and-print) i [ustawienia](#settings).

## Podgląd na żywo

Pliki Markdown mają widok w 3 trybach w stylu IntelliJ, przełączany pływającą kontrolką w
prawym górnym rogu edytora:

- **Edytor**: tylko źródło.
- **Podział**: źródło po lewej, podgląd po prawej.
- **Podgląd**: tylko wyrenderowana strona.

![Plik Markdown w trybie Podział: źródło po lewej, a po prawej wyrenderowany podgląd z nagłówkiem, listą zadań, tabelą i blokiem kodu, oraz kontrolka Edytor / Podział / Podgląd w prawym górnym rogu](/screenshots/docs/markdown-preview.png "Tryb Podział: źródło po lewej, podgląd na żywo po prawej.")

Plik otwiera się w widoku, w którym był ostatnio wyświetlany. Plik bez zapamiętanego widoku
oraz nowy, niezatytułowany bufor Markdown otwierają się w widoku domyślnym ustawionym w
**Ustawienia → Markdown** (*Otwieraj pliki Markdown w widoku*, domyślnie Edytor).

W trybie Podział oba panele pozostają przy tym samym bloku, gdy przewijasz którykolwiek z nich (wyłączysz
to przez *Widok: Przełącz synchronizację przewijania podglądu Markdown*), a blok, w którym
jest kursor, jest oznaczony w podglądzie. Przełączenie na Podgląd otwiera stronę w
miejscu, które edytowałeś. Powiększenie i położenie przegródki podziału są
zapamiętywane dla każdego pliku.

Podgląd jest budowany z CommonMark + GFM i ma wyglądać jak na GitHubie: prawdziwe
pola wyboru list zadań, kod w wierszu w zaokrąglonych ramkach, podkreślone nagłówki, tabele i obrazy
(lokalne i zdalne, w tym plakietki SVG; zobacz [Zdalne obrazy](#remote-images)).
Aktualizuje się na żywo podczas pisania, podąża
za aktywnym motywem lub własnym przełącznikiem jasny/ciemny i zapamiętuje swój tryb dla każdego pliku.
Edycja przebudowuje tylko blok, którego dotyczy, a długi dokument jest budowany
po kawałku.

Poza GFM renderuje też:

- **Front matter YAML** jako tabelę na górze. *Ukryj front matter w
  podglądzie* pomija go, także na wydrukach.
- **Alerty GitHub**: `> [!NOTE]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]` i
  `[!CAUTION]` jako kolorowe ramki z tytułami.
- **Przypisy**, numerowane i połączone w obie strony, w tym przypisy w wierszu
  (`^[…]`).
- **Kody emoji** (`:rocket:`) oraz tekst `==highlight==`, `^superscript^`,
  `~subscript~` i `++inserted++`. Pojedyncza para tyld przylegająca do słowa
  przed nią to indeks dolny (`H~2~O`); osobno stojące `~struck~` to
  przekreślenie, podobnie jak `~~struck~~`.
- **Listy definicji** i **kotwice nagłówków**.
- **Wzory LaTeX** (zobacz [Wzory LaTeX](#latex-math)) i diagramy **Mermaid** (zobacz
  [Diagramy Mermaid](#mermaid-diagrams)).
- **Bezpieczny podzbiór HTML**: `<br>`, `<kbd>`, `<sub>` / `<sup>`, `<b>`, `<i>`,
  `<em>`, `<strong>`, `<code>`, `<a>`, `<img>`, `<details>` / `<summary>` oraz
  `align="center"`.

Bloki kodu pokazują swój język i przewijają się w bok zamiast zawijać, podobnie jak
szerokie tabele. Wskaż blok kodu w ogrodzeniu lub z wcięciem, a w jego prawym górnym rogu
pojawi się przycisk kopiowania, obok języka: jedno kliknięcie kopiuje kod bloku,
a znacznik wyboru potwierdza, że się udało. Blok ` ```console ` lub ` ```shell-session ` jest pokazywany jako sesja
terminala: znak zachęty (`$ `, `# `, `user@host:~$ `, `(venv) $ `) jest przygaszony,
polecenie po nim jest podświetlane jako powłoka, a wypisane wiersze pozostają zwykłym tekstem. Brakujący obraz pokazuje swój tekst alternatywny, a lokalny obraz, który zmieni się
na dysku, jest wczytywany ponownie. Pusty dokument mówi *Nie ma jeszcze nic do podglądu*. Okno
narzędzi Struktura pokazuje konspekt nagłówków dokumentu `#`…`######` do szybkiej
nawigacji.

Plik Markdown dłuższy niż 2 miliony znaków, który został też otwarty w
[trybie dużych plików](/docs/troubleshooting#performance), jest zbyt duży, by podgląd nadążał za każdą
edycją: informuje o tym pasek, a jego przycisk **Odśwież** (`preview.refresh`) renderuje
go ponownie. Do 2 milionów znaków podgląd pozostaje na żywo, nawet w trybie dużych
plików (wklejony obraz `data:` może sprawić, że jeden wiersz będzie na tyle długi).

Podgląd ogranicza komórki tabel oraz zagnieżdżanie bloków i elementów w wierszu. Tekst zagnieżdżony powyżej
limitu jest wyświetlany jako zwykły tekst. Tabela powyżej **limitu tabeli** (osiąga go tabela 2,3 MB)
jest zgłaszana w podglądzie, zamiast pozostawiać go pustym.

### Praca w podglądzie

Powiększaj kontrolką `−` / `+` albo przez Ctrl+kółko. W trybie Podgląd **Space** /
**PageDown** i **Backspace** / **PageUp** przewijają stronę. Przycisk
jasny/ciemny podglądu przechodzi od podążania za motywem aplikacji do drugiego motywu, potem do
przypiętego motywu aplikacji, a potem z powrotem do podążania za nim.

**Link w podglądzie jest klikalny** i pokazuje kursor w kształcie dłoni. Linki `http`, `https`
i `mailto` otwierają się w przeglądarce systemowej lub kliencie poczty; link względny lub
`file:` otwiera się w Editorze, gdy wskazuje plik w projekcie lub w folderze
dokumentu; linki `#heading`, `other.md#heading`, referencyjne i wiki przenoszą
do swojego celu (zobacz [Podążanie za linkami](#following-links)). Każdy inny link jest
odrzucany z komunikatem na pasku stanu. Kliknięcie linku prawym przyciskiem nigdy go nie otwiera.

- **Pola wyboru zadań** można kliknąć, aby zaznaczyć lub odznaczyć element w źródle.
- **Obraz lub diagram** otwiera się powiększony po kliknięciu, przez **Powiększ widok** w
  menu kontekstowym albo klawiszem Enter lub Space, gdy ma fokus klawiatury. Esc
  go zamyka.
- **Tab** przechodzi przez linki i obrazy na stronie.
- **Znajdź** przeszukuje wyrenderowany tekst, gdy wyświetlany jest tylko podgląd, z
  tymi samymi opcjami wielkości liter, całych słów i wyrażeń regularnych co w edytorze.
- **Przejście do źródła**: kliknij dwukrotnie obok tekstu bloku (albo
  Ctrl/Cmd+dwukrotne kliknięcie w dowolnym miejscu bloku) lub wybierz **Przejdź do wiersza źródła** z
  menu kontekstowego, a kursor edytora trafi do wiersza, z którego pochodzi blok.

Gdy wyświetlany jest tylko podgląd, polecenia edycji są odrzucane z komunikatem na pasku
stanu, zamiast zmieniać ukryte źródło; przełącz na Edytor lub Podział, aby edytować.

### Zaznaczanie i kopiowanie

Tekst w podglądzie zaznacza się jak tekst w dokumencie: przeciąganie, dwukrotne kliknięcie słowa,
trzykrotne kliknięcie bloku, Shift+kliknięcie, Shift+strzałki i Zaznacz wszystko działają na
akapitach, nagłówkach, listach, tabelach, blokach kodu i alertach. Kopiowanie umieszcza w schowku zarówno
zwykły tekst, jak i sformatowany HTML, więc wklejenie do edytora tekstu lub
wiadomości e-mail zachowuje formatowanie.

Menu kontekstowe oferuje **Kopiuj** (gdy jest zaznaczenie), **Kopiuj wszystko**,
**Zaznacz wszystko**, **Przejdź do wiersza źródła**, **Powiększ widok** (na obrazie), **Kopiuj
adres linku** (na linku), **Kopiuj blok kodu** (na bloku kodu) i **Kopiuj jako
HTML**, a potem eksporty i **Drukuj…**.

| Działanie | Polecenie |
| --- | --- |
| Kopiowanie zaznaczenia lub całej wyrenderowanej strony jako tekstu sformatowanego | `preview.copy` |
| Kopiowanie wyrenderowanej strony jako znaczników HTML | `preview.copyHtml` |
| Kopiowanie całego wyrenderowanego tekstu | `preview.copyAll` |
| Kopiowanie bloku kodu lub linku, w którym zaczyna się zaznaczenie | `preview.copyCode` / `preview.copyLink` |
| Pokazanie w pełnym rozmiarze obrazu lub diagramu, w którym jest zaznaczenie | `preview.enlarge` |
| Przeniesienie kursora edytora do źródła zaznaczenia | `preview.goToSource` |

### Podgląd obok lub w karcie

Podgląd może też znajdować się we własnej karcie:

| Działanie | Polecenie |
| --- | --- |
| Otwarcie karty podglądu w następnej grupie edytorów | `view.markdownPreviewToSide` |
| Otwarcie karty podglądu w tej grupie edytorów | `view.markdownPreviewTab` |
| Zablokowanie karty podglądu na jej pliku albo ponowne podążanie | `view.toggleMarkdownPreviewLock` |

Karta podglądu podąża za aktywnym plikiem Markdown (jej nagłówek pokazuje *Śledzi*),
dopóki nie zablokujesz jej na wyświetlanym pliku (*Zablokowany*). *Markdown: Otwórz podgląd
obok* jest też w menu **Widok**.

### Zdalne obrazy

**Wczytuj zdalne obrazy w podglądzie** w Ustawienia → Markdown określa, co
dzieje się z obrazami z sieci:

- **Zawsze** je wczytuje.
- **Pytaj dla każdego dokumentu** (domyślnie) nie pobiera niczego przy otwarciu
  dokumentu; pasek na górze podglądu mówi, że dokument ma zdalne obrazy,
  i oferuje **Wczytaj**. README z repozytorium, które właśnie sklonowałeś, nie może pobrać
  obrazu śledzącego w chwili, gdy otworzysz jego podgląd.
- **Nigdy** pokazuje ich tekst alternatywny i niczego nie pobiera.

*Markdown: Ustaw wczytywanie zdalnych obrazów…* wybiera jedną z trzech opcji, a *Widok: Przełącz
zdalne obrazy w podglądzie Markdown* przełącza między Zawsze a Nigdy.

## Pasek formatowania

Zaznacz tekst w pliku Markdown, a nad zaznaczeniem pojawi się mały pasek formatowania
z pogrubieniem, kursywą, przekreśleniem, kodem w wierszu, linkiem, listami punktowaną,
numerowaną i zadań, cytatem blokowym, wstawianiem tabeli i selektorem poziomu nagłówka.
Pasek pokazuje bieżący poziom nagłówka i aktywne style, a jego
podpowiedzi podają skrót klawiszowy każdego polecenia, gdy mapa klawiszy go ma. Te same
akcje są poleceniami z kombinacjami Emacs `markdown-mode`:

![Plik Markdown z trzema zaznaczonymi słowami i paskiem formatowania nad nimi: pogrubienie, kursywa, przekreślenie, kod, link, listy punktowana, numerowana i zadań, cytat blokowy, tabela oraz selektor poziomu nagłówka pokazujący Normalny](/screenshots/docs/markdown-format-bar.png "Zaznacz tekst, a nad nim pojawi się pasek formatowania.")

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Pogrubienie / kursywa / przekreślenie / kod | `markdown.bold` … | `C-c C-s b` / `i` / `s` / `c` |
| Lista punktowana | `markdown.bulletList` | `C-c C-s u` |
| Wstawienie linku | `markdown.link` | `C-c C-a l` |
| Podwyższenie / obniżenie nagłówka | `markdown.headingPromote` / `Demote` | `C-c C-h p` / `d` |
| Otwarcie linku pod kursorem | `markdown.openLink` | `C-c C-o` |
| Ponowne sformatowanie tabeli | `markdown.reflowTable` | `C-c C-s t` |

Bez zaznaczenia pogrubienie i kursywa przełączają słowo pod kursorem. Kontynuacja list i
cytatów odbywa się automatycznie po Enter. Ctrl/Cmd+kliknięcie otwiera link.
Pasek formatowania można wyłączyć w **Ustawienia → Markdown → Edycja** (albo przez
`markdown.toggleFormatBar`).

Możesz też wstawić **spis treści** (`markdown.toc`) i **listę zadań**
(`markdown.taskList`, `C-c C-s k`).

## Edytowanie

### Polecenia edycji

Są w palecie i w podmenu **Markdown** menu kontekstowego edytora.
Polecenia Markdown zostawiają kursor tam, gdzie był, zamiast
zaznaczać to, co zmieniły, a przy kilku kursorach redukują je do jednego i
informują o tym.

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Przełączenie listy numerowanej | `markdown.orderedList` | (paleta) |
| Przełączenie cytatu blokowego | `markdown.blockquote` | (paleta) |
| Ujęcie wierszy w blok kodu w ogrodzeniu albo zdjęcie ogrodzenia | `markdown.codeFence` | (paleta) |
| Zaznaczenie lub odznaczenie elementów zadań | `markdown.toggleTaskDone` | (paleta) |
| Ponowne kolejne numerowanie listy numerowanej | `markdown.renumberList` | (paleta) |
| Wstawienie odwołania do przypisu i jego definicji | `markdown.insertFootnote` | (paleta) |
| Wstawienie dzisiejszej daty (RRRR-MM-DD) | `markdown.insertDate` | (paleta) |
| Wstawienie linii poziomej | `markdown.insertHorizontalRule` | (paleta) |
| Wybranie obrazu, skopiowanie go do folderu zasobów i wstawienie linku | `markdown.insertImage` | (paleta) |
| Wklejenie HTML lub komórek arkusza jako Markdown | `markdown.pasteAsMarkdown` | (paleta) |

Polecenie nagłówka w wierszu listy lub cytatu umieszcza nagłówek za znacznikiem,
a podwyższenie H1 pozostawia go jako H1.

### Listy, cytaty i pisanie

- **Tab** / **Shift-Tab** zwiększają i zmniejszają wcięcie elementu listy razem z jego
  elementami podrzędnymi.
- **Enter** kontynuuje listę lub cytat; na pustym zagnieżdżonym elemencie wychodzi o jeden
  poziom, a na pustym ostatnim wierszu tabeli opuszcza tabelę.
- Lista numerowana jest numerowana od nowa po Enter, przeniesieniu wiersza albo usunięciu lub
  wycięciu i wklejeniu całych elementów.
- `*` i `_` są wpisywane parami jak odwrotne apostrofy, a wpisanie `*`, `_` lub `~` przy
  zaznaczeniu otacza je.
- Przy włączonej **Inteligentnej typografii** (Ustawienia → Markdown, domyślnie wyłączona) proste
  cudzysłowy, podwójne łączniki i trzy kropki stają się podczas pisania prozy cudzysłowami drukarskimi, myślnikami i
  wielokropkiem.
- Listy i cytaty blokowe zwijają się jak inne bloki.

Samo źródło jest stylizowane: nagłówki setext, zaznaczone i otwarte pola zadań,
przekreślenia, cytaty, znaczniki list, kreski pionowe tabel, gołe adresy URL, front matter i
HTML w wierszu mają własne kolory, a kod w ogrodzeniu jest podświetlany według
języka. Ogrodzenia powłoki można oznaczyć `sh`, `bash`, `zsh`, `shell` lub
`shellscript`.

### Obrazy i wklejanie

Wklej obraz ze schowka albo upuść pliki obrazów na zapisany bufor Markdown,
a plik zostanie zapisany w folderze zasobów dokumentu z wstawionym linkiem
`![](…)`. Folder (domyślnie `assets`, względem
dokumentu) i nazwę pliku (`pasted-image`) ustawia się w **Ustawienia → Markdown →
Edycja**, gdzie można też włączyć pytanie o tekst alternatywny przy każdym wklejeniu. Bez tego
tekstem alternatywnym jest nazwa pliku. Obraz upuszczony z wnętrza folderu dokumentu
jest linkowany tam, gdzie jest, zamiast być kopiowany.

Gdy dokument jest zapisywany, obraz wklejony lub upuszczony w tej sesji, o którym
dokument już nie wspomina, jest przenoszony do kosza (*Przenoś nieużywane wklejone obrazy do kosza
przy zapisie*, domyślnie włączone).

Zwykłe wklejenie zamienia skopiowany HTML zawierający tabelę, link, listę lub nagłówek
na Markdown; *Markdown: Wklej jako Markdown* robi to samo dla dowolnego HTML i dla
komórek arkusza, w tym scalonych komórek, zagnieżdżonych tabel i list definicji.
Gdy schowek zawiera zarówno obraz, jak i tekst, wklejenie wstawia tekst.
Przeciągnięcie linku internetowego na dokument wstawia link.

### Liczba słów i tryb maszyny do pisania

Dla plików Markdown i zwykłego tekstu pasek stanu pokazuje **liczbę słów** i
szacowany **czas czytania** (przy 200 słowach na minutę) albo te wartości dla zaznaczenia, gdy
ono istnieje. Wyłączysz to opcją *Pokaż liczbę słów na pasku stanu* w
**Ustawienia → Edytor → Wyświetlanie** (albo przez `view.toggleStatusBarWordCount`).

**Tryb maszyny do pisania** (`view.toggleTypewriterMode`, ta sama strona ustawień, domyślnie
wyłączony) utrzymuje wpisywany wiersz na środku okna.

## Tabele

Akcje edycji Markdown znajdują się w jednym podmenu **Markdown** w
menu kontekstowym edytora, z zagnieżdżonym w nim podmenu Tabela.

Poza ponownym formatowaniem z paska formatowania podmenu **Tabela** w menu kontekstowym (i
paleta) edytuje tabelę pod kursorem: **wstawia** tabelę
(`markdown.insertTable`), **dodaje / usuwa** wiersze i kolumny
(`markdown.tableAddRow` / `tableAddColumn` / `tableDeleteRow` /
`tableDeleteColumn`), a Tab przechodzi między komórkami, przy czym Enter dodaje wiersz.
Selektor rozmiaru *Tabela: Wstaw…* otwiera się przy kursorze i działa z klawiatury.
Elementy wymagające tabeli są wyłączone, gdy kursor nie jest w tabeli, a polecenie
tabeli, którego nie da się zastosować, mówi dlaczego.

![Okno Wstaw tabelę nad plikiem Markdown z pytaniem o rozmiar w formacie wiersze x kolumny, z wpisanym 3x3 oraz przyciskami Anuluj i OK](/screenshots/docs/markdown-insert-table.png "Tabela: Wstaw… pyta o rozmiar i buduje tabelę przy kursorze.")

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Wstawienie wiersza powyżej | `markdown.tableAddRowAbove` | (paleta) |
| Wstawienie kolumny po lewej | `markdown.tableAddColumnLeft` | (paleta) |
| Przeniesienie wiersza w górę / w dół | `markdown.tableMoveRowUp` / `tableMoveRowDown` | (paleta) |
| Przeniesienie kolumny w lewo / w prawo | `markdown.tableMoveColumnLeft` / `tableMoveColumnRight` | (paleta) |
| Sortowanie wierszy według kolumny kursora | `markdown.tableSortAscending` / `tableSortDescending` | (paleta) |
| Wyrównanie kolumny | `markdown.tableAlignLeft` / `tableAlignCenter` / `tableAlignRight` | (paleta) |
| Usunięcie całej tabeli | `markdown.tableDelete` | (paleta) |

Sortowanie porównuje liczby według wartości. Klawisze tabel nie ruszają bloków kodu, działają w
tabelach wewnątrz cytatu blokowego i wyrównują kolumny tekstu CJK.

Tabele współpracują z CSV i arkuszami kalkulacyjnymi:

- Konwersja **do i z CSV** (`markdown.tableToCsv` / `markdown.tableFromCsv`,
  separator wykrywany automatycznie, cudzysłowy zgodne z RFC-4180).
- Eksport tabeli do pliku **CSV**, **Excel (`.xlsx`)** lub **ODF (`.ods`)**
  (`markdown.tableExportCsv` / `tableExportExcel` / `tableExportOds`).

Zobacz [CSV & TSV](/docs/csv), aby edytować pliki danych bezpośrednio.

## Formatowanie

*Markdown: Formatuj dokument* (`markdown.formatDocument`) nadaje dokumentowi jedną
spójną postać bez zmiany jego treści: znaczniki i numeracja list,
styl wyróżnienia i pogrubienia, nagłówki ATX, styl linii poziomych, puste wiersze wokół bloków,
wyrównane tabele i brak końcowych białych znaków. Kod, front matter i HTML pozostają
dokładnie takie, jak zostały napisane, a formatowanie sformatowanego dokumentu niczego nie zmienia.
*Markdown: Formatuj zaznaczenie* (`markdown.formatSelection`) robi to samo dla
zaznaczonych wierszy albo wiersza z kursorem.

*Markdown: Dodaj/Aktualizuj numery nagłówków* (`markdown.numberHeadings`) wpisuje
numery sekcji (1., 1.1., …) do nagłówków albo numeruje je od nowa; pojedynczy nagłówek
najwyższego poziomu jest tytułem i pozostaje bez numeru. *Markdown: Usuń numery nagłówków*
(`markdown.removeHeadingNumbers`) znów je usuwa.

*Markdown: Wstaw/Aktualizuj spis treści* (`markdown.toc`) wstawia spis
treści przy kursorze albo generuje ponownie istniejący blok `<!-- toc -->`. Jego
linki działają jak każde inne. Ustawienia → Markdown → Edycja określa,
które poziomy nagłówków obejmuje, czy pomija tytuł dokumentu, czy jest
numerowany i czy jest aktualizowany przy każdym zapisie.

## Uzupełnianie i nawigacja

Uzupełnianie w Markdown oferuje, oprócz słów ze słownika:

- **Ścieżki względne** po `](`.
- **Kotwice nagłówków** po `#`, dla tego dokumentu lub dla innego pliku
  (`guide.md#`).
- **Etykiety referencji** po `[text][`.
- **Notatki wiki** po `[[`, a ich nagłówki po `[[note#`.
- **Emoji** po `:`.
- **Języki** po otwierającym ogrodzeniu kodu, a **słowa kluczowe Mermaid** wewnątrz
  ogrodzenia Mermaid.

Linki w okienku dokumentacji uzupełniania działają.

Ścieżka nawigacyjna pliku pokazuje ścieżkę nagłówków przy kursorze, a *Projekt: Przejdź do
nagłówka Markdown…* (`project.gotoMarkdownHeading`) przeszukuje nagłówki wszystkich
plików Markdown w projekcie i przenosi do wybranego.

## Linki, linki wiki i linki zwrotne

### Podążanie za linkami

*Markdown: Otwórz link* (`markdown.openLink`, `C-c C-o`), Ctrl/Cmd+kliknięcie w
źródle i kliknięcie w podglądzie prowadzą do:

- Linków internetowych i pocztowych, w przeglądarce lub kliencie poczty.
- Względnych linków do plików, wewnątrz Editory.
- Linków `#heading` w obrębie dokumentu, linków `other.md#heading` do innego
  pliku i linków referencyjnych (`[text][label]`).
- Linków wiki (poniżej).

Skok jest zapisywany, więc *Przejdź: Wstecz* wraca do linku. Cele linków z
nawiasami lub zapisane w postaci `<…>` są odczytywane poprawnie.

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Edycja tekstu i adresu linku albo zamiana zaznaczenia na link | `markdown.editLink` | (paleta) |
| Zastąpienie linku jego tekstem | `markdown.removeLink` | (paleta) |
| Zamiana linku w wierszu na link referencyjny | `markdown.linkToReference` | (paleta) |
| Zamiana linku referencyjnego na link w wierszu | `markdown.linkToInline` | (paleta) |
| Zamiana linku wiki na link Markdown i z powrotem | `markdown.convertWikiLink` | (paleta) |

### Linki wiki

`[[note]]`, `[[note|label]]`, `[[note#heading]]` i `![[image.png]]` są linkami
w podglądzie i w każdym eksporcie. Nazwa wskazuje:

1. Gdy zawiera folder (`[[guides/setup]]`), tę ścieżkę, względem
   folderu dokumentu, a w przeciwnym razie katalogu głównego projektu.
2. W przeciwnym razie plik o tej nazwie obok dokumentu, a jeśli go nie ma, jedyny plik o
   tej nazwie w projekcie. Dwóch kandydatów czyni link niejednoznacznym i nie
   prowadzi on nigdzie.

Nazwy nie rozróżniają wielkości liter, a rozszerzenie pliku Markdown jest opcjonalne. Za linkami wiki
można podążać ze źródła i z podglądu, uzupełniają się po `[[`, są przepisywane
przy zmianie nazwy notatki i są sprawdzane przez linter (`LINK003`). Wyłączysz je opcją
**Linki wiki** w Ustawienia → Markdown (albo *Widok: Przełącz linki wiki w Markdown*).

### Linki zwrotne

Okno narzędzi **Linki zwrotne** (`markdown.showBacklinks` albo *Okno narzędzi:
Linki zwrotne*) wyświetla każdy link w plikach Markdown projektu, który wskazuje
aktywny plik, pogrupowany według plików.

![ideas.md otwarty z oknem narzędzi Linki zwrotne pod spodem: 6 linków do tego pliku, pogrupowanych pod archive/old-plan.md i index.md, każdy z numerem wiersza i tekstem linku](/screenshots/docs/markdown-backlinks.png "Okno Linki zwrotne wyświetla każdą notatkę, która linkuje do otwartej.")

### Gdy plik zostanie przemianowany lub przeniesiony

Zmiana nazwy lub przeniesienie pliku w projekcie proponuje aktualizację linków Markdown, które
do niego prowadzą, oraz własnych linków względnych przeniesionego dokumentu. Linki w wierszu i referencyjne,
ścieżki HTML `src` / `href` oraz linki wiki są przepisywane. *Aktualizuj linki
przy zmianie nazwy lub przeniesieniu pliku* w Ustawienia → Markdown pozwala wybrać **Pytaj za każdym razem**
(domyślnie), **Zawsze** lub **Nigdy**.

Editora utrzymuje indeks linków projektu, dopóki jest on otwarty, więc aktualizacja
nie odczytuje ponownie każdego pliku. Plik, który nie jest otwarty, dostaje wpis w Historii lokalnej
(*Przed aktualizacją linków*) przed zmianą, a plik otwarty w innym oknie jest zmieniany przez to
okno, jako jeden krok cofania.

## Lintowanie, wzory i pomoce edycyjne

- **Lintowanie**: szeroki wycinek zestawu reguł markdownlint oraz trzy własne reguły
  Editory, pokazywane jako faliste podkreślenia w tekście z komunikatami po najechaniu, **paski na pasku przewijania i
  minimapie**, liczba problemów na pasku stanu i okno narzędzi **Markdown Lint**.
  **Automatyczna naprawa** (`markdownLint.fix`) poprawia problemy dające się bezpiecznie naprawić mechanicznie
  w jednej edycji, którą można cofnąć, i informuje, ile naprawiła, a ile wymaga
  ręcznej zmiany. Pojedyncze reguły wyłączysz w *Ustawienia → Markdown →
  Lintowanie* albo przez
  `markdownLint.toggleRule`, użyjesz komentarzy w tekście `<!-- markdownlint-disable -->`
  albo konfiguracji markdownlint projektu. Domyślnie włączone; przełączysz przez *Widok: Przełącz
  Markdown Lint*.
- **Wzory LaTeX**: zobacz [Wzory LaTeX](#latex-math) poniżej.
- **Wklejanie i przeciąganie obrazów**: zobacz [Obrazy i wklejanie](#images-and-pasting).
- **Inteligentne wklejanie linków**: wklej URL na zaznaczenie, aby otoczyć je jako
  `[selection](url)`.
- **Edycja tabel**: **Tab** / **Shift-Tab** przechodzą między komórkami tabeli z kreskami, a
  **Enter** w ostatnim wierszu dodaje wiersz, formatując tabelę na bieżąco.

![lint.md z falistymi podkreśleniami pod celowymi błędami i oknem narzędzi Markdown Lint pod spodem: lint.md 18 problemów, potem wiersze takie jak Ln 1:1 MD041 First line in a file should be a top-level heading i Ln 6:1 MD001 Heading levels should increment by one level at a time; pasek stanu liczy 18 problemów lintera](/screenshots/docs/markdown-lint.png "Problemy lintera jako faliste podkreślenia, liczba na pasku stanu i okno Markdown Lint z regułą stojącą za każdym z nich.")

### Reguły lintera

| Reguła | Sprawdza | Reguła | Sprawdza |
| --- | --- | --- | --- |
| MD001 | Poziomy nagłówków rosną o jeden | MD031 | Kod w ogrodzeniu otoczony pustymi wierszami |
| MD003 | Styl nagłówków | MD032 | Listy otoczone pustymi wierszami ✎ |
| MD004 | Styl znaczników list nieuporządkowanych ✎ | MD033 | Brak HTML w tekście (wyłączona) |
| MD005 | Spójne wcięcie elementów list | MD034 | Brak gołych adresów URL i e-mail |
| MD007 | Wcięcie zagnieżdżonych list nieuporządkowanych | MD035 | Styl linii poziomych ✎ |
| MD009 | Końcowe białe znaki ✎ | MD036 | Brak wyróżnienia użytego jako nagłówek |
| MD010 | Twarde tabulatory ✎ | MD037 | Brak spacji wewnątrz znaczników wyróżnienia ✎ |
| MD011 | Brak odwróconej składni linku ✎ | MD038 | Brak spacji wewnątrz fragmentów kodu ✎ |
| MD012 | Wiele kolejnych pustych wierszy ✎ | MD039 | Brak spacji wewnątrz tekstu linku ✎ |
| MD013 | Długość wiersza (wyłączona) | MD040 | Kod w ogrodzeniu powinien określać język |
| MD018 | Brak spacji po znaczniku nagłówka ✎ | MD041 | Pierwszy wiersz powinien być nagłówkiem najwyższego poziomu |
| MD019 | Wiele spacji po znaczniku nagłówka ✎ | MD042 | Brak pustych linków |
| MD022 | Nagłówki otoczone pustymi wierszami | MD045 | Obrazy mają tekst alternatywny |
| MD023 | Nagłówki zaczynają się na początku wiersza ✎ | MD046 | Styl bloków kodu |
| MD024 | Brak powtórzonych nagłówków (wśród rodzeństwa) | MD047 | Plik powinien kończyć się jednym znakiem nowego wiersza ✎ |
| MD025 | Jeden nagłówek najwyższego poziomu | MD048 | Styl ogrodzeń kodu |
| MD026 | Brak końcowej interpunkcji w nagłówku ✎ | MD049 | Styl wyróżnienia ✎ |
| MD029 | Numeracja list uporządkowanych | MD050 | Styl pogrubienia ✎ |
| MD030 | Spacje po znacznikach list | MD051 | Fragmenty linków odpowiadają nagłówkowi |
| LINK001 | Plik linku względnego lub obrazu istnieje | MD052 | Linki referencyjne mają definicję |
| LINK002 | Nagłówek linku istnieje w drugim pliku | MD053 | Definicje referencji są używane ✎ |
| LINK003 | Link wiki prowadzi do notatki | MD055 | Styl kresek pionowych tabeli |
| | | MD056 | Liczba kolumn tabeli |
| | | MD058 | Tabele otoczone pustymi wierszami ✎ |

✎ oznacza reguły, które może poprawić automatyczna naprawa. MD013 i MD033 są wyłączone, dopóki ich nie
włączysz. Reguły `LINK` są własnymi regułami Editory. `title:` we front matter liczy się jako
nagłówek najwyższego poziomu dokumentu, tak jak w markdownlint. Linter i każda poprawka pozostawiają
kod (w ogrodzeniu, z wcięciem lub zagnieżdżony w listach i cytatach), bloki i komentarze HTML
oraz front matter YAML lub TOML dokładnie takie, jak zostały napisane.

Każda reguła ma **ważność** (domyślnie Ostrzeżenie, albo Błąd lub Wskazówka), ustawianą obok
niej w Ustawienia → Markdown → Lintowanie albo przez **Markdown Lint: Ustaw ważność
reguły…** (`markdownLint.setRuleSeverity`). **Naprawiaj problemy lintera przy zapisie** stosuje bezpieczne
poprawki przy każdym zapisie pliku Markdown.

### Działania na problemie

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Przejście do następnego / poprzedniego problemu | `markdownLint.next` / `markdownLint.previous` | (paleta) |
| Naprawa problemu przy kursorze | `markdownLint.fixAtCaret` | (paleta) |
| Naprawa problemów w zaznaczonych wierszach | `markdownLint.fixSelection` | (paleta) |
| Wyłączenie reguły dla tego wiersza (komentarz `disable-next-line`) | `markdownLint.disableLine` | (paleta) |
| Wyłączenie reguły dla tego pliku (komentarz `disable-file`) | `markdownLint.disableFile` | (paleta) |
| Wyłączenie reguły w konfiguracji markdownlint projektu | `markdownLint.disableProject` | (paleta) |
| Wyłączenie reguły w Ustawieniach | `markdownLint.disableRule` | (paleta) |
| Otwarcie dokumentacji markdownlint dla reguły | `markdownLint.ruleHelp` | (paleta) |
| Sprawdzenie każdego pliku Markdown w projekcie | `markdownLint.lintProject` | (paleta) |
| Ponowne sprawdzenie aktywnego pliku | `markdownLint.refresh` | (paleta) |

Te same akcje są w menu kontekstowym edytora na problemie oraz w oknie narzędzi
**Markdown Lint** (`tool.markdownLint`), które podąża za aktywną kartą,
pokazuje nazwę pliku, ma przycisk **Napraw** i oferuje **Kopiuj** w menu każdego
wiersza. **Najpoważniejsze najpierw** (`markdownLint.toggleBySeverity`) wyświetla błędy
przed ostrzeżeniami i wskazówkami. Polecenia `Markdown Lint: … Selected Issue`
(Napraw, Kopiuj, Wyłącz dla jego wiersza, pliku lub projektu, Otwórz dokumentację reguły) działają
na zaznaczonym tam wierszu. *Sprawdź projekt* wyświetla wyniki pogrupowane według plików. *Wyłącz dla tego
projektu* proponuje utworzenie konfiguracji, gdy projekt jej nie ma, i edytuje konfiguracje JSON,
YAML i `.markdownlint-cli2` w ten sam sposób. Gdy widoczna jest minimapa,
pasek na pasku przewijania ustępuje miejsca, bo minimapa ma te same oznaczenia.

### Konfiguracja projektu

Najbliższy plik `.markdownlint.jsonc`, `.markdownlint.json`, `.markdownlint.yaml`,
`.markdownlint.yml`, `.markdownlint-cli2.jsonc` lub `.markdownlint-cli2.yaml`,
szukany w górę aż do katalogu głównego projektu lub repozytorium Git, jest odczytywany tak, jak odczytuje go markdownlint:
komentarze, YAML, aliasy i tagi reguł, `extends` oraz opcje reguł,
które Editora implementuje. Reguła włączona przez projekt wygrywa z globalnym „wyłączona”,
a karta Lintowanie w Ustawieniach informuje, gdy konfiguracja projektu zmienia listę
reguł. Otwarte pliki są ponownie sprawdzane, gdy zmieni się plik konfiguracji; poza projektem
zmiana jest zauważana, gdy okno odzyska fokus.

Komentarze w tekście `markdownlint-disable`, `enable`, `disable-line`,
`disable-next-line`, `disable-file`, `enable-file`, `capture`, `restore` i
`configure-file` są respektowane, a regułę wskazuje się kodem lub aliasem.

### Wzory LaTeX

Wzory w wierszu `$…$` i wyświetlane `$$…$$` renderują się w podglądzie (i w każdym eksporcie)
przez JLaTeXMath, z zasadami ograniczników w stylu GitHub, więc kwoty w dolarach w prozie i
zmienne powłoki, takie jak `$HOME/bin:$PATH`, pozostają nietknięte. Ogrodzenia ```` ```math ````
i ograniczniki `\(…\)` / `\[…\]` też działają, wyświetlany blok może zajmować
kilka wierszy, a wzory wewnątrz kodu nigdy nie są brane za formułę. Wzory są
rysowane dla własnego jasnego lub ciemnego motywu podglądu. **Domyślnie włączone**; przełączysz je w
**Ustawienia → Markdown → Podgląd i PDF** (*Renderuj wzory LaTeX*) albo przez *Widok:
Przełącz renderowanie wzorów* (`view.toggleMath`).

## Diagramy Mermaid

Mermaid renderuje się w tekście. Blok w ogrodzeniu ` ```mermaid ` w Markdown staje się
diagramem w podglądzie, a samodzielne pliki `.mmd` mają ten sam podgląd w 3 trybach.
Wewnątrz ogrodzenia Mermaid uzupełnianie oferuje słowa kluczowe Mermaid, a diagramy są
rysowane dla własnego jasnego lub ciemnego motywu podglądu.

![Plik schematu blokowego Mermaid w trybie Podział: źródło po lewej i wyrenderowany schemat po prawej, z węzłem decyzyjnym rozgałęziającym się na yes i no](/screenshots/features/mermaid.png "Schemat blokowy Mermaid wyrenderowany w podglądzie.")

Mermaid jest **domyślnie włączony** i sam się aktywuje po wykryciu, więc pozostaje nieaktywny, dopóki
nie zostanie znalezione polecenie `mmdc` (mermaid-cli). Zainstaluj je przez
`npm i -g @mermaid-js/mermaid-cli` (wymaga Node.js) albo przyciskiem
**Zainstaluj…** w aplikacji, w **Ustawienia → Mermaid** (`install.mermaidSupport`). Ta
sama strona zawiera przełącznik i dwie ścieżki narzędzi: pusta ścieżka `mmdc` wyszukuje
`mmdc` w twoim `PATH`, a pusta ścieżka `maid` (opcjonalny linter) uruchamia go
jako `npx -y @probelabs/maid`. Zainstaluj maid przez `npm i -g @probelabs/maid`.
Przy tym ustawieniu domyślnym Editora znajduje maid po jego plikach i nigdy nie uruchamia `npx`, by zapytać,
ponieważ `npx` pobrałby brakujący pakiet. Szuka instalacji globalnej
(obok Node.js ustawionego w Ustawieniach, `node` w twoim `PATH` lub w twoim prefiksie
npm), polecenia `maid` w twoim `PATH`, które jest tym pakietem, oraz pamięci podręcznej samego `npx`.
Własna ścieżka `maid` jest uruchamiana, aby ją sprawdzić. Pod każdą ścieżką wiersz **Wykryto**
mówi, czy narzędzie jest dostępne, na przykład
*mmdc: znaleziono (/usr/local/bin/mmdc)* lub
*maid: znaleziono (0.0.29 · /usr/local/lib/node_modules/@probelabs/maid)*. Bez
maid pliki Mermaid nie są lintowane; diagramy nadal się renderują. Editora zachowuje tę
odpowiedź, dopóki nie zmieni się ścieżka, więc po zainstalowaniu narzędzia w terminalu naciśnij
**Sprawdź ponownie**.

`mmdc` steruje bezgłowym Chrome. Jeśli renderowanie kończy się błędem *"Could not find
Chrome"*, zainstaluj go raz przez
`npx puppeteer browsers install chrome-headless-shell`; instalator w aplikacji
robi to za ciebie.

Renderowanie używa `mmdc` i jest buforowane dla każdego diagramu; pliki `.mmd` mają lintowanie na żywo,
które podkreśla błędy z dokładnymi komunikatami o wierszu i kolumnie. Eksportuj diagram
do SVG, PNG lub PDF przez `mermaid.export`.

## Podgląd HTML na żywo

Podgląd na żywo plików HTML, który otwiera stronę w przeglądarce i odświeża
ją podczas edycji, jest opisany na stronie [HTML](/docs/html-live-preview).

## Eksport i drukowanie

Eksportuj kod do PDF z podświetlaniem składni albo podgląd Markdown / Mermaid do
bogato sformatowanego PDF z nagłówkami, listami, tabelami, blokami kodu i obrazami jako
natywnym tekstem wektorowym. W palecie są to *Plik: Eksportuj do PDF…* dla
tekstu źródłowego i *Plik: Eksportuj podgląd do PDF…* dla sformatowanego dokumentu, a obok nich
*Plik: Drukuj…* i *Plik: Drukuj wyrenderowany podgląd…*. Możesz też
wyeksportować podgląd pliku Markdown do **samodzielnego pliku `.html`** przez *Plik:
Eksportuj podgląd do HTML…*, które otwiera wynik w nowej karcie, albo do **MS Word
(`.docx`)** i **OpenDocument Text (`.odt`)** przez *Plik: Eksportuj podgląd do
Worda (.docx)…* i *Plik: Eksportuj podgląd do OpenDocument (.odt)…*. Wszystkie
są w menu **Plik ▸ Eksportuj**. Nagłówki, style, listy, tabele, kod, wzory,
diagramy Mermaid i obrazy są przenoszone. Możesz też wydrukować jedno lub drugie, najpierw z
podglądem strona po stronie (drukuje się to, co widzisz w podglądzie). PDF-y i wydruki
są zawsze w jasnym motywie, a całe wyjście jest generowane poza wątkiem interfejsu.

Tytułem dokumentu, na stronie HTML oraz w plikach Word i OpenDocument, jest
`title:` z front matter, a w jego braku pierwszy nagłówek, a w ostateczności nazwa pliku. Alerty
są kolorowe i mają tytuły, a listy definicji są wcięte zarówno w PDF, jak i w Word oraz
OpenDocument, a link wiki jest zapisywany jako link.

**Wyeksportowana strona HTML** jest samowystarczalna: zawiera swój arkusz stylów, osadza
lokalne obrazy dokumentu (*Osadzaj lokalne obrazy w wyeksportowanym HTML*; obrazy z
sieci pozostają linkami), koloruje bloki kodu (*Koloruj kod w wyeksportowanym HTML*),
rysuje wzory jako obrazy i diagramy Mermaid, gdy dostępne jest Mermaid CLI, oraz
nadaje każdemu nagłówkowi kotwicę. Podąża za preferencją jasnego lub ciemnego motywu czytelnika,
łącznie z kolorowaniem kodu, i zabrania skryptów. Oba ustawienia są w
**Ustawienia → Markdown → Eksport HTML** i są domyślnie włączone.

**Dokumenty Word** dostają prawdziwe style nagłówków, listy numerowane i punktowane, wyrównanie
tabel, obrazy w tekście, działające linki `#heading` i tytuł dokumentu.
Pliki **OpenDocument** również dostają wyrównanie tabel. W obu miękki podział wiersza jest
zapisywany jako spacja, więc akapity same się przeformatowują.

PDF lub wydruk Markdown zawiera:

- **Tabele** z pogrubieniem, kodem i linkami zachowanymi w komórkach, ich wyrównaniem
  kolumn, kolumnami dopasowanymi do zawartości i wierszem nagłówka powtarzanym na
  każdej stronie.
- **Listy zadań** z polami wyboru oraz przekreślone `~~strikethrough~~`.
- **Wyróżnienie**, **indeks górny** i **indeks dolny** oraz **emoji**, rysowane
  dołączoną monochromatyczną czcionką emoji (Noto Emoji).
- **Kod w ogrodzeniu** czcionką o stałej szerokości, pokolorowany według języka, z
  każdym wierszem wydrukowanym niezależnie od długości bloku.
- **Obrazy**, w tym plakietki w wierszu tekstu, a także wzory i diagramy Mermaid
  w rozmiarze otaczającego tekstu, zamiast powiększonych do całej strony.
  Obraz, którego nie da się wczytać, drukuje swój tekst alternatywny.
- W PDF **klikalne linki** (internetowe, pocztowe i linki `#heading` w obrębie
  dokumentu), **zakładki** zbudowane z nagłówków oraz tytuł, twórca i
  data. Na papierze link pokazuje swój adres.

Polecenia: `editor.exportPdf`, `preview.exportPdf`, `preview.exportHtml`,
`preview.exportDocx`, `preview.exportOdt`, `editor.print`, `preview.print`. Numery
wierszy, podświetlanie składni, stopka strony oraz rozmiar strony PDF,
orientacja i marginesy znajdują się w **Ustawienia → Edytor → Eksport i drukowanie**. Podgląd
wydruku, okno zapisu i to, do czego odnosi się każde ustawienie, są opisane w
[Drukowanie i eksport do PDF](/docs/print-pdf).

### Długie dokumenty

Wydrukowany Markdown wypełnia każdą stronę. Długa lista, cytat, blok kodu, tabela lub
akapit zaczyna się na bieżącej stronie i przechodzi na następną, zamiast
przeskakiwać na nową stronę, a nagłówek pozostaje razem z tekstem, który po nim następuje.
Długi kod w wierszu jest zawijany, zamiast wychodzić poza stronę. Tabela dzieli się między
wierszami i powtarza swój nagłówek.

Tekst pozostaje wektorowy, zamiast być pocięty jako obraz, więc jest wyraźny na
papierze. Długie ciągi są dzielone na białych znakach i żadne słowo nie jest łamane.

Dokument, który jest głównie jedną bardzo długą listą, drukuje się więc na tylu stronach,
ilu potrzebuje jego tekst, w pełnym rozmiarze. Nic nie jest zmniejszane, by się zmieścić, z wyjątkiem pojedynczego bloku,
takiego jak zbyt duży obraz, którego nie da się podzielić.

## Ustawienia

**Ustawienia → Markdown** ma cztery karty. Każde ustawienie jest też poleceniem w palecie.

| Ustawienie | Domyślnie | Polecenie |
| --- | --- | --- |
| **Edycja** | | |
| Pokazuj pasek formatowania przy zaznaczeniu tekstu | Włączone | `markdown.toggleFormatBar` |
| Folder wklejanych obrazów | assets | `markdown.setAssetsFolder` |
| Nazwa pliku wklejanych obrazów | pasted-image | `markdown.setImageName` |
| Pytaj o tekst alternatywny przy wklejaniu obrazu | Wyłączone | `view.toggleMarkdownImageAltPrompt` |
| Przenoś nieużywane wklejone obrazy do kosza przy zapisie | Włączone | `view.toggleMarkdownTrashUnusedImages` |
| Poziomy spisu treści | 1–6 | *Markdown: Ustaw najwyższy poziom spisu treści…* / *Ustaw najgłębszy poziom spisu treści…* |
| Pomijaj tytuł dokumentu w spisie treści | Wyłączone | `view.toggleMarkdownTocSkipTitle` |
| Numeruj spis treści | Wyłączone | `view.toggleMarkdownTocOrdered` |
| Aktualizuj spis treści przy zapisie | Wyłączone | `view.toggleMarkdownTocOnSave` |
| Inteligentna typografia | Wyłączone | `view.toggleMarkdownSmartTypography` |
| Linki wiki | Włączone | `view.toggleMarkdownWikiLinks` |
| Aktualizuj linki przy zmianie nazwy lub przeniesieniu pliku | Pytaj za każdym razem | `markdown.setUpdateLinksOnRename` |
| **Podgląd i PDF** | | |
| Otwieraj pliki Markdown w widoku | Edytor | `markdown.setDefaultViewMode` |
| Rozmiar czcionki podglądu (w pikselach; 0 to rozmiar wbudowany) | 0 | `markdown.setPreviewFontSize` |
| Szerokość tekstu podglądu (w pikselach; 0 to szerokość wbudowana) | 0 | `markdown.setPreviewWidth` |
| Przewijaj edytor i podgląd razem | Włączone | `view.toggleMarkdownScrollSync` |
| Ukryj front matter w podglądzie | Wyłączone | `view.toggleMarkdownFrontMatter` |
| Motyw podglądu (Podąża za motywem aplikacji / Jasny / Ciemny) | Podąża za motywem aplikacji | `view.toggleMarkdownPreviewTheme` |
| Wczytuj zdalne obrazy w podglądzie | Pytaj dla każdego dokumentu | `markdown.setRemoteImagePolicy` |
| Renderuj wzory LaTeX ($…$, $$…$$) | Włączone | `view.toggleMath` |
| **Eksport HTML** | | |
| Osadzaj lokalne obrazy w wyeksportowanym HTML | Włączone | `view.toggleHtmlExportEmbedImages` |
| Koloruj kod w wyeksportowanym HTML | Włączone | `view.toggleHtmlExportHighlightCode` |
| **Lintowanie** | | |
| Lintuj pliki Markdown | Włączone | `view.toggleMarkdownLint` |
| Naprawiaj problemy lintera przy zapisie | Wyłączone | `view.toggleMarkdownLintFixOnSave` |
| Każda reguła: włączona lub wyłączona oraz jej ważność | Zobacz [Reguły lintera](#lint-rules) | `markdownLint.toggleRule` |

Nazwę pliku wklejanego obrazu podaje się bez rozszerzenia i może ona zawierać `{name}`
(nazwę dokumentu), `{date}` i `{time}`; gdy nazwa jest zajęta, dodawany jest numer.
**Ustawienia → Edytor → Wyświetlanie** zawiera *Pokaż liczbę słów na pasku
stanu* (włączone) i *Tryb maszyny do pisania* (wyłączony), które dotyczą także Markdown.
