---
title: EditorConfig
description: "Editora respektuje plik .editorconfig projektu w zakresie wcięć, końców wierszy, kodowania znaków i poprawek przy zapisie."
source: ec6f2e534037
---

Editora odczytuje plik [`.editorconfig`](https://editorconfig.org) projektu, dzięki czemu
twoje pliki stosują się do konwencji projektu bez ustawiania każdego pliku z osobna. Obsługa jest **domyślnie
włączona**; przełączysz ją w **Ustawienia → Edytor → Wcięcia** lub poleceniem *Widok:
Przełącz obsługę EditorConfig*.

## Jak wyszukiwana jest konfiguracja

Gdy otwierasz plik, Editora znajduje najbliższy `.editorconfig`, idąc w górę
drzewa katalogów, aż trafi na plik z `root = true`. Bliższe katalogi mają
pierwszeństwo, więc zagnieżdżona konfiguracja zastępuje nadrzędną.

Plik na [zdalnym hoście](/docs/remote) stosuje się do plików `.editorconfig` nad
nim na tym hoście. Każdy folder kosztuje jedno lub dwa żądania w obie strony, więc to, co tam
odczytano, jest przechowywane przez minutę: konfiguracja zmieniona na hoście przez coś innego dociera do
otwartych plików w ciągu minuty, a ta, którą zapiszesz w Editorze, dociera do nich od razu.

## Obsługiwane klucze

| Klucz | Działanie |
| --- | --- |
| `indent_style`, `indent_size`, `tab_width` | Wcięcia przy Tab i Enter oraz wcięcia [nowych plików z szablonów](/docs/snippets-templates#file-templates) |
| `end_of_line` | LF / CRLF / CR, zachowywane przy zapisie |
| `charset` | utf-8, utf-8-bom, latin1, utf-16le/be, zachowywane przy odczycie i zapisie |
| `max_line_length` | Ustawia pierwszą linijkę; `off` ukrywa wszystkie |
| `trim_trailing_whitespace` | Usuwanie końcowych białych znaków przy zapisie |
| `insert_final_newline` | Zapewnienie końcowego znaku nowego wiersza przy zapisie |

Poprawki przy zapisie (usuwanie białych znaków, końcowy znak nowego wiersza) i zachowanie kodowania
są stosowane, gdy plik jest zapisywany, więc to, co jest na dysku, zgadza się z konfiguracją.

Gdy reguła `charset` sprawia, że zapis zapisuje plik w innym kodowaniu, albo
dodaje lub usuwa jego znacznik kolejności bajtów (BOM), komunikat o zapisie na pasku stanu mówi
o tym: podaje stare kodowanie, nowe oraz regułę `charset`, która spowodowała
zmianę. Mówi też, kiedy `insert_final_newline = false` pominęło końcowe znaki
nowego wiersza.

Kodowanie, które wybierzesz sam poleceniem *Bufor: Otwórz ponownie z kodowaniem…* lub *Bufor:
Zapisz z kodowaniem…*, ma pierwszeństwo przed `charset`: Editora odczytuje i zapisuje ten plik w
wybranym przez ciebie kodowaniu i pamięta je dla tego pliku. Zobacz
[Kodowania plików](/docs/workspace#file-encodings).

### Linijki i max_line_length

`max_line_length` zastępuje tylko **pierwszą**
[linijkę](/docs/editing#whitespace-and-the-column-ruler), więc pozostałe zostają tam, gdzie
je ustawiłeś (gdy nie ustawiono żadnych linijek, dodaje jedną), a `max_line_length = off`
ukrywa wszystkie w plikach objętych regułą.

![Plik notes.txt w folderze, którego .editorconfig ustawia max_line_length = 40 i end_of_line = crlf dla plików tekstowych: linijka stoi w kolumnie 40, a pasek stanu pokazuje EditorConfig i CRLF](/screenshots/docs/editorconfig.png "max_line_length równe 40 przesuwa pierwszą linijkę do kolumny 40; pasek stanu pokazuje, że plik stosuje się do .editorconfig i ma końce wierszy CRLF.")

## Pliki z mieszanymi końcami wierszy

Plik, który używa więcej niż jednego rodzaju końca wiersza (na przykład plik CRLF z kilkoma samymi
LF), jest pokazywany na pasku stanu jako **Mieszane**, z dominującym
końcem wiersza w nawiasie: „Mieszane (LF)”. Dotyczy to zarówno plików z
`.editorconfig`, jak i bez niego.

- **Zapisanie go bez edycji zapisuje plik z powrotem bajt w bajt.** Nic
  nie jest normalizowane.
- **Zapisanie edycji** zapisuje dominujący koniec wiersza w każdym wierszu. Pasek stanu
  mówi o tym, a bajty, które plik miał wcześniej, są najpierw kopiowane do
  `line-ending-originals/` w [folderze konfiguracji](/docs/configuration), który
  przechowuje ostatnie 30.
- Jeśli plik zawiera też **dane binarne**, przepisanie jego znaków końca wiersza zmieniłoby
  te dane, więc zapis najpierw pyta (**Przepisz i zapisz**).

## Skrypty powłoki

Bash nie potrafi uruchomić skryptu z końcami wierszy Windows (CRLF), a znacznik
kolejności bajtów (BOM) UTF-8 na początku skryptu ukrywa jego wiersz `#!` i staje się
częścią pierwszego polecenia. Dlatego skrypty powłoki mają dwie specjalne reguły:

- **Skrypt powłoki zachowuje LF i nie ma BOM.** W buforze skryptu powłoki reguła
  `end_of_line = crlf` (lub `cr`) i reguła `charset = utf-8-bom` nie są
  stosowane, ani przy otwieraniu, ani przy zapisie. Każda inna reguła nadal obowiązuje. Nowe pliki powłoki
  z [szablonów i polecenia Plik: Nowy plik wybranego typu…](/docs/snippets-templates) są
  zapisywane także z LF.
- **Komunikat proponuje naprawę skryptu, który je ma.** Gdy skrypt powłoki otwiera się
  z końcami wierszy CRLF lub z BOM, pasek nad edytorem mówi o tym i oferuje
  **Zamień na LF** (lub **Usuń BOM**) oraz **Zostaw bez zmian**. Akcja konwertuje
  bufor na LF bez BOM, a następny zapis go zapisuje. O komunikacie
  decyduje się na nowo przy każdym wczytaniu pliku, więc znika, gdy plik zostanie
  naprawiony.

Nie dotyczy to innych plików z końcami wierszy CRLF. Aby ręcznie przekonwertować dowolny plik,
użyj polecenia **Bufor: Konwertuj końce wierszy (LF/CRLF)…**
(`buffer.convertLineEndings`).

## Bez pliku .editorconfig

Jednostka wcięcia jest zwykle wykrywana dla każdego pliku osobno. Możesz ją wymusić globalną
preferencją **Styl wcięć** (Wykryj z pliku / Spacje / Tabulatory) w **Ustawienia → Edytor →
Wcięcia** lub
poleceniem *Edytor: Ustaw styl wcięć…*. Gdy istnieje `.editorconfig`, jego
`indent_style` ma pierwszeństwo przed preferencją globalną.

Polecenie *EditorConfig: Otwórz aktywny plik* (`editorConfig.openActive`, również
segment EditorConfig na pasku stanu) otwiera `.editorconfig` obowiązujący dla bieżącego
pliku.
