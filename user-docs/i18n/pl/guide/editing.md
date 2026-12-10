---
title: Edycja
description: "Wiele kursorów, automatyczne wcięcia, dopasowywanie nawiasów, komentarze i drobne operacje na tekście."
source: 50d95a4fcc89
---

Edytor ma numery wierszy, margines zwijania, minimapę i podświetlenie bieżącego
wiersza. Większość pomocy przy edycji działa automatycznie;
reszta jest na wyciągnięcie ręki jako polecenie. Pełną listę znajdziesz na stronie [Polecenia](/commands).

## Wiele kursorów

Edytuj wiele miejsc naraz, w stylu VS Code.

![Shelf.java ze wszystkimi wystąpieniami Item zaznaczonymi naraz: każde wystąpienie podświetlone z własnym kursorem, w dół listy przykładów i w metodach poniżej](/screenshots/docs/multiple-cursors.png "Zaznacz wszystkie wystąpienia zamienia każde Item w pliku w kursor.")

- **Dodaj kursor przy następnym wystąpieniu** zaznaczenia
  (`edit.addCaretNextOccurrence`: `Ctrl+D` w mapach klawiszy VS Code i Sublime,
  `⌘D` w macOS; `Alt+J` w IntelliJ, `Ctrl+G` w macOS) albo **powyżej** /
  **poniżej** bieżącego wiersza (`edit.addCaretAbove` / `Below`: `Ctrl+Alt+Up` /
  `Down` w mapach klawiszy VS Code i Sublime, `⌥⌘↑` / `⌥⌘↓` w macOS). Mapy
  klawiszy Emacs i CUA zostawiają te polecenia palecie.
- **Zaznacz wszystkie wystąpienia** (`edit.selectAllOccurrences`: `Ctrl+Shift+L` w
  mapie klawiszy VS Code, `Alt+F3` w Sublime, `Ctrl+Cmd+G` w Sublime w macOS) zamienia każde
  wystąpienie zaznaczenia lub słowa pod kursorem w kursor
  naraz. Dopasowanie jest dosłowne i rozróżnia wielkość liter.
- **Pomiń wystąpienie** (`edit.skipOccurrence`: `Ctrl+K Ctrl+D` w mapach klawiszy VS Code
  i Sublime) przesuwa najnowsze zaznaczenie do następnego wystąpienia
  zamiast dodawać nowe, więc możesz przeskoczyć dopasowanie, którego nie chcesz. Po dojściu do końca
  wraca na początek i omija wystąpienia, które zajmują już inne kursory.
- **Usuń ostatnio dodany kursor** (`edit.undoLastCaret`: `Ctrl+U` w mapach klawiszy VS Code
  i Sublime, `Alt+Shift+J` w IntelliJ) wycofuje kursor dodany
  jako ostatni, potem ten przed nim. Główny kursor nigdy nie jest usuwany.
- **Podziel zaznaczenie na wiersze** (`edit.splitSelectionIntoLines`:
  `Ctrl+Shift+L` w mapie klawiszy Sublime, także w menu Edycja) zamienia zaznaczenie
  w osobne zaznaczenie dla każdego objętego wiersza, każde z zaznaczoną częścią tego wiersza.
  Zaznaczenie, które kończy się na samym początku wiersza, pomija ten wiersz.
- **Dodaj kursory na końcach wierszy** (`edit.addCaretsToLineEnds`: `Shift+Alt+I` w
  mapach klawiszy VS Code i CUA, `Alt+Shift+G` w IntelliJ) stawia pusty kursor na
  końcu każdego zaznaczonego wiersza, gotowy do dopisania czegoś do wszystkich.
- Z paska wyszukiwania **Alt+Enter** (`find.selectAllMatches`) robi to samo dla
  każdego dopasowania bieżącego zapytania i zamyka pasek, więc przełączniki wielkości liter,
  wyrażeń regularnych i całych słów zapytania decydują, co dostanie kursor.
- **Przeciągnij z Alt**, aby utworzyć zaznaczenie kolumnowe (prostokątne).
- Pisz, a edycja rozchodzi się do każdego kursora. Cofnij wycofuje serię pisania przy
  wszystkich kursorach w jednym kroku, tak jak przy jednym kursorze. **Esc** zwija je z powrotem
  do jednego.
  Zaznaczenia, które przy rozszerzaniu na siebie nachodzą, łączą się w jedno.
- Przy więcej niż jednym kursorze pomocniki dla jednego kursora ustępują: Enter wstawia
  zwykły podział wiersza bez wcięcia, nawiasy i cudzysłowy nie domykają się automatycznie, a
  wpisany nawias zamykający nie jest cofany do wcięcia swojego bloku. Zwiń do jednego
  kursora (**Esc**), aby znów z nich korzystać.

W macOS mapy klawiszy VS Code i Sublime używają `Cmd` tam, gdzie tu podano `Ctrl`
(`Cmd+D`, `Cmd+K Cmd+D`, `Cmd+U`, `Cmd+Shift+L`). Mapa klawiszy Emacs zostawia wszystkie
te polecenia palecie.

Kombinacje ruchu także działają przy wszystkich kursorach: `C-f`, `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f` i
`M-b` przesuwają każdy kursor, tak jak klawisze strzałek. Ruchy po dokumencie, akapicie, zdaniu i
stronie dotyczą tylko głównego kursora. Wiele kursorów można wyłączyć opcją
**Włącz wiele kursorów i zaznaczanie kolumnowe** (Ustawienia → Edytor → Edycja);
są też wyłączone w trybie prostego interfejsu.

## Automatyczne wcięcia

**Enter** postępuje właściwie dla każdego języka: zachowuje wcięcie bieżącego wiersza,
dodaje poziom po otwarciu bloku (nawiasy klamrowe, końcowy `:` w Pythonie lub YAML,
`do` / `then` w powłoce, otwierający znacznik w XML lub HTML) i rozdziela pasującą parę
na wcięty blok z zamknięciem przeniesionym niżej. Wpisanie zamknięcia, takiego jak
`)`, `]`, `}`, lub słowa kluczowego, takiego jak `end` / `fi` / `done`, wyrównuje wiersz do jego
otwarcia. W `<script>` lub `<style>` strony HTML Enter stosuje
reguły nawiasów klamrowych tamtejszego kodu: wcina po `{`, a wpisany `}` wyrównuje się do swojego
otwarcia. Enter między `<style>` a `</style>` umieszcza znacznik zamykający w osobnym wierszu,
a Tab wewnątrz `<pre>` lub `<textarea>` zostawia wiersz tak, jak został napisany (zobacz
[HTML](/docs/html#comments-and-indentation)).

W językach z nawiasami klamrowymi (JavaScript, TypeScript, Java, C, Go i inne) Enter
uwzględnia także te kształty:

- **Treść `case`.** Po etykiecie `case …:` lub `default:` treść jest
  wcięta. Nowa etykieta wpisana na poziomie treści cofa się do poziomu
  etykiety nad nią.
- **Nagłówki bez nawiasów klamrowych.** Jedna instrukcja pod `if (…)`,
  `for (…)`, `while (…)` lub `else` bez nawiasów klamrowych jest wcięta, a wiersz po niej wraca
  do poziomu nagłówka.
- **Otwarte listy argumentów.** Po `foo(a,` następny argument jest wcięty, a
  po wierszu, który zamyka wywołanie (`b);`), następny wiersz wraca do poziomu
  instrukcji.
- **Łańcuchy wywołań.** Wiersz zaczynający się od `.` kontynuuje instrukcję powyżej,
  na przykład `.then(…)` pod `return fetch(url)`, a wiersz po końcu łańcucha
  wraca do pierwszego wiersza łańcucha.
- **Komentarze dokumentacyjne.** Enter wewnątrz komentarza `/** … */` (JSDoc, Javadoc) zaczyna
  nowy wiersz od ` * `. Enter zaraz po nowym `/**` dodaje też zamykające
  ` */` poniżej.
- **Znaczniki JSX.** W plikach JavaScript, JSX i TSX Enter po znaczniku otwierającym,
  takim jak `<div className="x">`, wcina następny wiersz o jeden poziom. Enter między
  `<div>` a `</div>` stawia kursor we wciętym wierszu, ze znacznikiem zamykającym
  poniżej na wcięciu znacznika otwierającego. Fragmenty (`<>` i `</>`) działają tak
  samo.

**Inteligentny Backspace** czyści wcięcie wiersza jednym naciśnięciem. W pustym,
automatycznie wciętym wierszu pojedynczy Backspace wraca na koniec poprzedniego
wiersza. W Pythonie i YAML, gdzie wcięcie jest częścią składni, Backspace we
wcięciu usuwa zamiast tego jeden poziom wcięcia i nigdy nie łączy z wierszem powyżej.
Jednostka wcięcia (tabulatory lub spacje) jest wykrywana z pliku, łącznie z jej
szerokością: plik z wcięciem 2 spacji dostaje Tab, Enter i Shift-Tab o 2 spacje, niezależnie od
ustawienia rozmiaru tabulatora. Plik, w którym nic jeszcze nie jest wcięte, na przykład nowy, przyjmuje
jednostkę swojego języka: 2 spacje w JavaScript, TypeScript, JSON i YAML, a
rozmiar tabulatora gdzie indziej. Reguła wcięć z `.editorconfig` albo **Styl wcięć** ustawiony na
spacje lub tabulatory nadal ma pierwszeństwo. Znak tabulatora jest rysowany z ustawionym
rozmiarem tabulatora (z ustawienia lub `.editorconfig`), domyślnie 4 kolumny.

### Skrypty powłoki

W skrypcie powłoki (które pliki się do nich zaliczają, opisuje strona
[Języki](/docs/languages#shell-scripts)) wcięcie wynika ze struktury skryptu,
a nie z kształtu jednego wiersza. Editora odczytuje cudzysłowy i `$( … )` obejmujące kilka wierszy, komentarze,
dokumenty here-document i bloki słów kluczowych (`if … fi`, `for` / `while` / `until` /
`select … done`, `case … esac`, `{ … }` i `( … )`). Słowo kluczowe liczy się tylko tam, gdzie
powłoka traktuje je jako słowo kluczowe, na początku polecenia, więc `echo what to do`
niczego nie otwiera.

- Treść jest wcięta o jeden poziom dalej niż wiersz, w którym zaczyna się jej instrukcja: po
  `then`, `do`, `else`, `case … in`, `{` lub `(` oraz po wzorcu case, takim jak
  `start|run)`.
- W elemencie `case` `;;` (lub `;&`, `;;&`) zostaje na poziomie treści elementu,
  zgodnie z układem stosowanym przez shfmt i przewodnik stylu powłoki Google. Następny wiersz wraca
  do poziomu wzorca.
- `fi`, `else`, `elif`, `done` i `esac` wyrównują się do wiersza, który otworzył
  ich blok. Otwarcie jest znajdowane przez dopasowanie, więc zawinięty warunek lub
  `$( … )` pomiędzy nie zbija go z tropu. `done=false` to przypisanie, a nie
  zamknięcie.
- Wewnątrz here-document nic nie jest ponownie wcinane, bo treść to dane. Gdy
  **Enter** kończy wiersz ogranicznika (`EOF`), jego wcięcie jest usuwane, ponieważ
  bash kończy `<<EOF` tylko na niewciętym ograniczniku (`<<-EOF` zachowuje tabulatory). Następny
  wiersz wraca do poziomu wiersza `cat <<EOF`.
- **Tab** w początkowych białych znakach wiersza stosuje te same reguły.
- **Tab** lub **Zwiększ wcięcie wierszy** na zaznaczeniu przesuwa jego wiersze, ale zostawia
  shebang, tekst here-document i jego ogranicznik na miejscu (here-document
  `<<-` przesuwa się tylko o tabulatory), bo ich przesunięcie zmieniłoby działanie
  skryptu.

Gdy serwer języka jest wyłączony, uzupełnianie w skrypcie powłoki proponuje po fragmentach kodu
nazwy funkcji i zmiennych samego skryptu, a po `$` lub `${` tylko zmienne. Gdy
[serwer Bash](/docs/shell#language-server) jest włączony, uzupełnianie
pochodzi z serwera, a fragmenty kodu powłoki Editory pozostają na liście.

Bloki powłoki również się [zwijają](/docs/navigation#folding): funkcje (od wiersza
z ich nazwą), grupy `{ }`, `if … fi`, pętle, `case … esac` i każdy element
case, wielowierszowe `( )` i `$( )` oraz here-documenty. Przyklejone przewijanie przypina
te same bloki. Podwójne kliknięcie zaznacza całe słowo powłoki z łącznikami, takie jak
`--long-flag`, `my-func` lub `a-b` w `a-b.sh`.

Skrypt z końcami wierszy Windows (CRLF) lub znacznikiem kolejności bajtów dostaje komunikat
nad edytorem, który go konwertuje. Zobacz
[EditorConfig](/docs/editorconfig#shell-scripts).

### Python

W pliku Pythona Enter podąża za strukturą samego Pythona, więc blok wpisywany wiersz
po wierszu wychodzi zagnieżdżony tak, jak czyta go Python:

- Po wierszu kończącym się `:` następny wiersz wchodzi o jeden poziom, licząc od
  wiersza, w którym zaczyna się instrukcja. Treść zawiniętego
  `if (this_is_one_thing and` / `that_is_another_thing):` jest o jeden poziom dalej niż
  `if`, a nie niż wiersz kontynuacji.
- Po `return`, `pass`, `raise`, `break` lub `continue` na końcu wiersza
  Enter wychodzi o jeden poziom, bo w tym bloku nic więcej się nie wykona.
- Wpisanie `:` w `else`, `elif …`, `except …`, `finally` lub `case …` przenosi
  wiersz do instrukcji, do której należy: do `if`, `for`, `while` lub `try` dla
  `else`, do `try` dla `except` lub `finally`, do poprzedniego `case`. Klauzula
  `finally` po `if`/`else` wewnątrz treści `try` nadal trafia do `try`.
- Klauzula, nad którą nie ma niczego, do czego mogłaby się wyrównać, zostaje tam, gdzie ją wpisano.
  Pierwszy `case` pod `match` zostaje o jeden poziom wewnątrz `match`, a Enter na
  końcu wiersza `case`, który jest już poprawnie wcięty, zostawia go na miejscu.
- Wewnątrz otwartego nawiasu kończącego wiersz następny wiersz jest wysunięty o jeden poziom.
  Gdy po nawiasie następuje argument (`result = some_function(arg_one,`),
  następny wiersz wyrównuje się do tego argumentu, jak pokazuje PEP 8. Po nawiasie
  zamykającym następny wiersz wraca do wcięcia instrukcji.
- Końcowy `\` kontynuuje instrukcję o jeden poziom głębiej.
- Wewnątrz docstringu lub innego ciągu w potrójnych cudzysłowach Enter zachowuje własne
  wcięcie wiersza. Enter między otwierającym `"""` a zamykającym `"""` stawia
  kursor we własnym wciętym wierszu, z zamykającymi cudzysłowami poniżej.
- Cudzysłowy wewnątrz `{ }` f-stringu są czytane jako kod, więc f-string, który
  używa ponownie własnego cudzysłowu (`f"{d["key"]}"`), nie psuje wcięcia.
- **Tab** w początkowych białych znakach wiersza wcina go tam, gdzie umieściłby go
  Enter.
- Backspace we wcięciu usuwa jeden poziom.

Rozmiar wcięcia jest odgadywany z wierszy, które zaczynają instrukcję, więc wysunięte
wcięcia zawiniętych wywołań i sygnatur nie sprawiają, że plik z wcięciem 4 spacji wygląda na
plik z wcięciem 8 spacji.

Plik, który miesza tabulatory i spacje w sposób odrzucany przez Pythona z błędem `TabError`,
pokazuje to na pasku stanu: segment wcięcia brzmi `Tab 4 · mixed indent` w
kolorze ostrzeżenia, a jego podpowiedź podaje wiersz do poprawienia.

**Zawęź do funkcji** (`C-x n d`) w pliku Pythona zawęża do najbardziej wewnętrznego `def`
lub `class` wokół kursora, razem z jego dekoratorami, tak jak python-mode w Emacsie.
**Przejdź: Początek definicji** i **Przejdź: Koniec definicji** (`C-M-a`, `C-M-e`) stosują
tę samą regułę.

Bloki Pythona [zwijają się](/docs/navigation#folding) według wcięcia, z serwerem języka
lub bez niego. Instrukcja kończąca się `:` zwija się nad swoją treścią, a
instrukcja obejmująca kilka wierszy (zawinięte wywołanie, wielowierszowa lista lub słownik,
docstring) zwija się nad własnymi wierszami. Komentarz na poziomie samego bloku nie
kończy go. Przyklejone przewijanie przypina te same bloki.

## Nawiasy i cudzysłowy

Wpisanie `(`, `[`, `{`, `"`, `'` lub `` ` `` wstawia pasujące zamknięcie i zostawia
kursor między nimi. Gdy wpiszesz zamknięcie, które już jest obok kursora,
Editora je nadpisze. Wpisz otwarcie przy zaznaczeniu, a obejmie ono
zaznaczenie. Backspace wewnątrz pustej pary usuwa obie połowy. Nawias tworzy parę
tylko tam, gdzie może stanąć jego zamknięcie: przed białym znakiem, nawiasem zamykającym,
separatorem (`;`, `:`, `.`, `,`, `=`, `>`), cudzysłowem lub na końcu wiersza.
Wpisanie `(` tuż przed `foo` daje `(foo`, więc możesz wpisać zamknięcie tam, gdzie
powinno być. Dotyczy to każdego języka. Cudzysłowy nie są automatycznie parowane obok znaku
słowa, więc apostrof w `don't` zostaje nietknięty. Gdy kursor stoi
obok nawiasu, ten nawias i jego para są podświetlone.

W Pythonie cudzysłów po prefiksie ciągu też tworzy parę (`f`, `r`, `b`, `u`, `t` oraz
pary takie jak `rb` czy `fr`), więc `f'` daje `f''`. Trzeci cudzysłów w `"""` lub
`'''` dodaje zamykający potrójny cudzysłów, z kursorem pomiędzy. Grawis
nie jest składnią Pythona, więc tam nie jest parowany.

W znaczniku otwierającym HTML wpisanie `=` po nazwie atrybutu wstawia cudzysłowy
wybrane w **Cudzysłowy po wpisanym lub uzupełnionym =** (Ustawienia → Edytor →
Edycja); zobacz [cudzysłowy atrybutów](/docs/html#editing-tags).

**Przejdź: Pasujący nawias** (`nav.matchingBracket`, `Ctrl+Shift+\` w mapie klawiszy
VS Code) przenosi kursor do nawiasu sparowanego z tym obok niego; naciśnij
ponownie, aby wrócić. **Edycja: Zaznacz do nawiasu** zaznacza wszystko między
parą, łącznie z oboma nawiasami. Dopasowanie jest tekstowe, tak jak podświetlenie, więc
nawias wewnątrz ciągu lub komentarza może sparować się z niewłaściwym.

### Kolorowanie par nawiasów

Niezależnie od tego podświetlenia każdy `()`, `[]` i `{}` jest **zabarwiony według
głębokości zagnieżdżenia**, więc widzisz, jak głęboko jesteś, bez liczenia.
Podświetlenie pokazuje, gdzie *ten* nawias się zamyka, a kolor pokazuje, jak jest głęboko,
i oba łączą się na tym samym znaku.

Nawiasy wewnątrz ciągów i komentarzy są pomijane, bo zabłąkany `{` w
ciągu przesunąłby kolor każdego nawiasu poniżej. Sześć kolorów głębokości
powtarza się cyklicznie, a niesparowane zamknięcie jest czerwone.

Domyślnie włączone. Wyłączysz je opcją **Kolorowanie par nawiasów** (Ustawienia → Edytor
→ Wyświetlanie) lub poleceniem `view.toggleBracketColors`.

## Rozszerzanie i zawężanie zaznaczenia

**Edycja: Rozszerz zaznaczenie** powiększa zaznaczenie na zewnątrz przez kolejne poziomy składni:
słowo, potem otaczające nawiasy lub ciąg, wiersz, otaczającą definicję,
akapit, cały dokument. **Edycja: Zawęź zaznaczenie** przechodzi te
same kroki z powrotem. `Shift+Alt+Right` / `Left` w mapach klawiszy VS Code, CUA i Sublime
(`Ctrl+Cmd+Shift+Right` / `Left` w macOS); `Ctrl+W` / `Ctrl+Shift+W` w
mapie klawiszy IntelliJ (`Option+Up` / `Down` w macOS); wszędzie dostępne z palety,
a w mapie klawiszy Emacs nieprzypisane.

Gdy działa [serwer języka](/docs/lsp-editing#folding-and-selection), drabina
pochodzi z własnej analizy składni serwera, więc uwzględnia ciągi i komentarze. Bez
niego polecenie wraca do tekstowego dopasowywania nawiasów i ciągów, które jest
zawsze dostępną podstawą.

## Komentarze

`M-;` (comment-dwim z Emacsa) komentuje lub odkomentowuje przy użyciu składni
danego języka. Pojedynczy wiersz przełącza komentarz wierszowy; wielowierszowe zaznaczenie przełącza
komentarz blokowy lub komentarz obszaru. Obsługuje `//` i `/* */`, `#`, `<!-- -->`, `--` i
pozostałe, zachowuje wcięcie i przełącza z powrotem, gdy tekst jest już
zakomentowany. Gdy komentowanych jest kilka wierszy, każdy znacznik trafia do jednej kolumny,
na wcięciu najmniej wciętego wiersza, więc znaczniki są wyrównane.

**Edycja: Przełącz komentarz** (`edit.toggleComment`, także w menu Edycja i jako
**Komentuj / odkomentuj** w menu kontekstowym edytora) to ta sama akcja.
Dwa rodzaje wierszy w skrypcie są pomijane, a pasek stanu mówi dlaczego:

- Wiersz shebang `#!` na początku pliku nie jest komentarzem, więc nigdy nie jest
  przełączany, w żadnym języku: usunięcie jego `#` psuje skrypt powłoki lub Pythona,
  a `// #!/usr/bin/env node` psuje skrypt Node.js. Zaznaczenie, które
  go obejmuje, przełącza tylko wiersze po nim. (`#![…]` w Ruście to kod i
  przełącza się jak zwykle).
- Treść i ogranicznik here-document to dane. Zaznaczenie, które sięga
  w głąb takiego dokumentu bez jego wiersza `cat <<EOF`, niczego nie przełącza, bo `#` tam
  trafiłby do wyjścia skryptu. Zaznaczenie całej instrukcji komentuje ją
  jako jeden blok, a odkomentowanie ją przywraca.

W pliku INI, takim jak `setup.cfg`, `tox.ini` lub `.flake8`, znakiem komentarza
jest ten, którego plik już używa: `#`, gdy większość jego komentarzy zaczyna się
od `#`, w przeciwnym razie `;`.

Plik pip `requirements.txt` komentuje się znakiem `#`. Typ pliku bez składni
komentarzy, taki jak zwykły tekst, zostaje bez zmian.

W stronach HTML, szablonach i plikach PHP składnia zależy od tego, gdzie jest zaznaczenie
(znaczniki, `<style>`, `<script>`, kod szablonu lub blok PHP); zobacz
[komentarze HTML](/docs/html#comments-and-indentation).

W plikach JavaScript, JSX i TSX wiersz znaczników JSX (między znacznikiem otwierającym a
zamykającym, gdzie `//` byłby tekstem strony) dostaje `{/* … */}`, a ponowne przełączenie
go usuwa. Wielowierszowe zaznaczenie znaczników jest obejmowane jednym
`{/* … */}`. Wiersze kodu w tym samym pliku zachowują `//`.

## Drobne operacje

| Operacja | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Zamiana miejscami znaków | `edit.transposeChars` | `C-t` | — |
| Zamiana miejscami słów | `edit.transposeWords` | `M-t` | — |
| Zamiana miejscami wierszy | `edit.transposeLines` | `C-x C-t` | — |
| Powielenie wiersza | `edit.duplicateLine` | (paleta) | CUA, Sublime Text: Ctrl+Shift+D; VS Code: Alt+Shift+Down; IntelliJ: Ctrl+D |
| Przeniesienie wiersza w górę / w dół | `edit.moveLineUp` / `Down` | (paleta) | CUA, Sublime Text, VS Code: Alt+Up / Alt+Down; IntelliJ: Alt+Shift+Up / Alt+Shift+Down |
| Wstawienie wiersza poniżej / powyżej | `edit.insertLineBelow` / `Above` | (paleta) | CUA, Sublime Text, VS Code: Ctrl+Enter / Ctrl+Shift+Enter; IntelliJ: Shift+Enter / Ctrl+Alt+Enter |
| Dokończenie instrukcji | `edit.completeStatement` | (paleta) | IntelliJ: Ctrl+Shift+Enter |
| Usunięcie wiersza | `edit.deleteLine` | (paleta) | CUA, Sublime Text, VS Code: Ctrl+Shift+K; IntelliJ: Ctrl+Y |
| Zaznaczenie wiersza | `edit.selectLine` | (paleta) | Sublime Text, VS Code: Ctrl+L |
| Zwiększenie / zmniejszenie wcięcia wierszy | `edit.indentLines` / `edit.outdentLines` | (paleta) | Sublime Text, VS Code: Ctrl+] / Ctrl+[ |
| Ponowne wcięcie wierszy | `edit.reindentLines` | (paleta) | Tryb Vim: `=` |
| Zaznaczenie wszystkiego | `edit.selectAll` | `C-x h` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+A |
| Wypełnienie akapitu | `edit.fillParagraph` | `M-q` | — |
| Ustawienie kolumny wypełnienia | `edit.setFillColumn` | (paleta) | — |
| Podsłowo do przodu / do tyłu | `nav.subwordForward` / `Backward` | (paleta) | — |
| Usunięcie podsłowa do przodu / do tyłu | `edit.deleteSubword…` | (paleta) | — |
| Zamiana wcięć na spacje / tabulatory | `edit.indentationTo…` | (paleta) | — |
| Zamiana spacji na tabulatory / tabulatorów na spacje w obszarze | `edit.tabify` / `edit.untabify` | (paleta) | — |
| Wyrównanie według wyrażenia regularnego | `edit.alignRegexp` | (paleta) | — |
| Kopiowanie z kolorowaniem składni | `edit.copyWithHighlighting` | (paleta) | — |

Kolumna **Klawisz Emacs** to domyślna mapa klawiszy Emacs; **Inne mapy klawiszy** podaje
kombinacje przypisane w mapach klawiszy CUA, Sublime Text, VS Code i IntelliJ IDEA (— tam, gdzie
żadna ich nie przypisuje). W macOS przeważnie używają one ⌘ zamiast Ctrl;
[spis skrótów klawiszowych](/keybindings) wymienia każdą mapę klawiszy.

Wypełnianie ponownie zawija akapit do kolumny wypełnienia (domyślnie 70), powtarzając
prefiks komentarza lub cytatu w każdym zawiniętym wierszu. **Autowypełnianie**
(`view.toggleAutoFill`, domyślnie wyłączone) robi to podczas pisania, łamiąc wiersz,
gdy przekroczy kolumnę wypełnienia. Działa tylko na prozie, więc nigdy nie zawija kodu, a
każdy zawinięty wiersz zachowuje wcięcie akapitu. W językach programowania Wypełnij
akapit i Wypełnij obszar wypełniają **tylko komentarze** (komentarze wierszowe i komentarze
blokowe zaczynające wiersz); nigdy nie łączą instrukcji kodu.

Przenieś wiersz w górę/w dół i Powiel wiersz działają na **każdym wierszu zaznaczenia**, a nie
tylko na wierszu z kursorem.

**Polecenia wierszowe** działają niezależnie od tego, gdzie w wierszu jest kursor, i wykonują się przy każdym
kursorze jako jeden krok cofania. Rozwijają zwinięty fragment przed jego zmianą, przenumerowują
zmienianą listę numerowaną Markdown i działają także przy wyłączonych
wielu kursorach.

- **Wstaw wiersz poniżej** otwiera nowy wiersz pod bieżącym, wcięty tak, jak
  zrobiłby to Enter na końcu wiersza (o poziom głębiej po `{`). Nie
  kontynuuje listy Markdown ani Typst. **Wstaw wiersz powyżej** otwiera wiersz powyżej, z
  wcięciem bieżącego wiersza.
- **Dokończ instrukcję** (Kod → Dokończ instrukcję) to odpowiednik Complete Current Statement
  z IntelliJ. Kończy instrukcję w wierszu z kursorem, niezależnie od tego, gdzie jest
  kursor: zamyka otwarty ciąg i nawiasy, które instrukcja zostawiła otwarte,
  także te otwarte w wierszach powyżej, i dodaje to, czego instrukcja potrzebuje.
  - Wywołanie lub przypisanie dostaje swój `;`: `println("done` staje się
    `println("done");`.
  - Nagłówek sterujący, typ lub metoda dostaje blok `{ }` z kursorem w
    jego pustym wierszu: `if (ready` staje się `if (ready) {`, wierszem treści i `}`.
    Tak samo jest z `else`, `try`, `catch (…)`, `class Foo` i `void run(`.
  - Metoda `abstract` albo metoda w interfejsie dostaje zamiast tego `;`.
  - Wiersz kończący się `{` lub `{}` otwiera swoją treść.
  - Instrukcja, która jest już zakończona, adnotacja lub etykieta `case`
    dostaje nowy wiersz poniżej.

  Działa w językach Java, C, C++, C#, JavaScript, TypeScript, PHP i Kotlin (gdzie
  nie dodaje `;`). W innych językach działa jak Wstaw wiersz poniżej.
- **Usuń wiersz** usuwa wiersz albo każdy wiersz, którego dotyka zaznaczenie, a
  kursor zachowuje swoją kolumnę w wierszu, który przesuwa się w górę. Nie dotyka
  schowka ani kill ring; *Wytnij cały wiersz* z Emacsa (`C-S-backspace`) nadal
  wycina. Usuń wiersz jest też w menu Edycja.
- **Zaznacz wiersz** zaznacza cały wiersz razem z jego znakiem nowego wiersza; uruchom je ponownie, aby
  dodać następny wiersz.
- **Zwiększ wcięcie wierszy** / **Zmniejsz wcięcie wierszy** przesuwają wiersz albo każdy wiersz
  zaznaczenia o własną jednostkę wcięcia pliku, a kursor zostaje przy swoim tekście.
- **Przeformatuj wcięcia wierszy** wcina wiersz albo każdy wiersz zaznaczenia tak,
  jak zrobiłoby to wpisywanie: tak, jak Enter wcina po wierszu powyżej, z zamykającym
  `}`, `end`, `fi` lub `</tag>` wyrównanym do swojego otwarcia. Puste wiersze są opróżniane.
  To jeden krok cofania i właśnie to uruchamia `=` w trybie Vim. Nie działa w
  Pythonie ani w zwykłym tekście, gdzie wiersze powyżej nie mówią, jakie powinno być
  wcięcie.

| Polecenie wierszowe | VS Code, Sublime | CUA | IntelliJ |
| --- | --- | --- | --- |
| Wstaw wiersz poniżej | `Ctrl+Enter` | `Ctrl+Enter` | `Shift+Enter` |
| Wstaw wiersz powyżej | `Ctrl+Shift+Enter` | `Ctrl+Shift+Enter` | `Ctrl+Alt+Enter` |
| Dokończ instrukcję | (paleta) | (paleta) | `Ctrl+Shift+Enter` |
| Usuń wiersz | `Ctrl+Shift+K` | `Ctrl+Shift+K` | `Ctrl+Y` |
| Zaznacz wiersz | `Ctrl+L` | (paleta) | (paleta) |
| Zwiększ / zmniejsz wcięcie wierszy | `Ctrl+]` / `Ctrl+[` | (paleta) | (paleta) |

W macOS `Cmd` zastępuje `Ctrl` w mapach klawiszy VS Code, Sublime i CUA,
z wyjątkiem Usuń wiersz w Sublime, które pozostaje `Ctrl+Shift+K`. Mapa klawiszy
IntelliJ w macOS używa `Shift+Enter`, `Option+Cmd+Enter`, `Cmd+Shift+Enter` i
`Cmd+Backspace`. CUA
zostawia Zaznacz wiersz nieprzypisane, bo `Cmd+L` to w macOS Przejdź do wiersza. Mapa
klawiszy Emacs zostawia polecenia wierszowe palecie.

**Kliknięcie prawym przyciskiem poza zaznaczeniem** przenosi kursor w miejsce kliknięcia i usuwa
dodatkowe kursory, więc Wklej, Uruchom/Debuguj, pozycje serwera języka, podpowiedzi
pisowni i Dodaj zakładkę działają w klikniętym miejscu. Kliknięcie prawym przyciskiem wewnątrz
zaznaczenia go nie zmienia.

**Nawigacja po podsłowach** przesuwa i usuwa według części camelCase i snake_case:
przechodzenie przez `getUserName` zatrzymuje się na `get`, `User`, `Name`, a akronimy dzielą się
poprawnie (`HTMLParser` daje `HTML` i `Parser`). Te polecenia nie mają domyślnego klawisza, więc
przypisz je w Ustawienia → Mapy klawiszy, jeśli chcesz mieć `Ctrl+Alt+←/→` z VS Code.

**Zamiana wcięć** przepisuje *początkowe* białe znaki całego pliku między
tabulatorami a spacjami. Wyrównanie wewnątrz wiersza i zawartość ciągów zostają nietknięte, a
każdy kierunek odwraca drugi. **Zamiana spacji na tabulatory i tabulatorów na spacje w obszarze** działa
odwrotnie, konwertując ciągi białych znaków w dowolnym miejscu zaznaczenia (lub bufora) przy użyciu
szerokości tabulatora. **Wyrównanie według wyrażenia regularnego** dopełnia wiersze zaznaczenia spacjami tak, aby wyrażenie
regularne ustawiło się w kolumnie; w ten sposób wyrównasz blok przypisań `=`.
Dodaje tylko spacje, więc ponowne uruchomienie niczego nie zmienia.

**Kopiowanie z kolorowaniem składni** umieszcza w schowku kolorową wersję HTML
obok zwykłego tekstu, więc kod wklejony do Slacka, e-maila lub dokumentu zachowuje
podświetlenie. Dla zwykłego kopiowania jest domyślnie włączone (Ustawienia → Edytor →
Schowek lub `view.toggleCopyWithHighlighting`) i używa jasnej palety w stylu GitHub, bo
wklejony kod zwykle trafia na jasne tło. Jawne polecenie ignoruje
zarówno ustawienie, jak i limit rozmiaru. Zwykły tekst też zawsze jest w schowku, więc
wklejanie do pola zwykłego tekstu działa bez zmian.

## Skróty tekstowe

Słownik zamiany tekstu: zdefiniuj krótki skrót tekstowy, który rozwija się w dłuższy
tekst. Rozwiń słowo przed kursorem na żądanie przez `C-x a e` albo włącz
**tryb skrótów tekstowych** (`view.toggleAbbrevMode`), aby skróty tekstowe rozwijały się automatycznie, gdy wpiszesz
spację lub znak interpunkcyjny. Nowy skrót tekstowy zdefiniujesz przez `C-x a g`, a całym
słownikiem zarządzasz w **Ustawienia → Skróty tekstowe** (`abbrev.manage`).

Na tej stronie rozwinięcie może obejmować kilka wierszy. Zmiany są stosowane od razu,
bez przycisku Zapisz: rozwinięcie, gdy przestaniesz pisać,
a sam skrót, gdy naciśniesz Enter lub opuścisz jego pole. **Usuń** pyta,
zanim usunie skrót tekstowy. Skrót tekstowy, który powtarza inny, bez względu na wielkość liter,
jest odrzucany z komunikatem i przywracany jest stary, bo
jeden zasłaniałby drugi.

Skrót tekstowy może zawierać znaki interpunkcyjne, a także litery i cyfry: `;sig`,
`e.g`, `adl-fn`. Gdy przy kursorze kończy się więcej niż jeden skrót, wygrywa
najdłuższy, więc `adl-fn` rozwija się jako on sam, nawet gdy zdefiniowano też `fn`.

Wielkość wpisanych liter jest przenoszona na rozwinięcie, więc `btw` daje *by the way*, `Btw`
daje *By the way*, a `BTW` daje *BY THE WAY*; skrót pisany małymi literami zachowuje
wszelkie wielkie litery w swoim rozwinięciu.

Przy włączonym trybie skrótów tekstowych skrót wpisany w całości na końcu wiersza
pokazuje, czym się stanie, jako przygaszony tekst za kursorem (`btw → by the way`),
tak jak robi to wyzwalacz fragmentu kodu. **Tab** od razu go rozwija, **Esc** ukrywa
podpowiedź, a wpisanie spacji lub znaku interpunkcyjnego rozwija go jak zwykle. Podpowiedź jest częścią
autouzupełniania, więc nie pojawia się, gdy autouzupełnianie jest wyłączone, a
wyzwalacz fragmentu kodu wpisany w tym samym miejscu zachowuje Tab dla siebie.

## Model edycji Emacsa

Poza samą mapą klawiszy Editora implementuje pojęcia, po które sięga użytkownik Emacsa.
Pełny przegląd znajdziesz na stronie [Dziedzictwo Emacsa](/features/emacs-heritage).

| Funkcja | Klawisze |
| --- | --- |
| Kill ring, yank, yank-pop | `C-k` / `M-d` / `M-DEL` …, `C-y`, `M-y` |
| Pierścień znaczników, pop mark | `C-SPC`, `C-x C-SPC` |
| Zawężanie / poszerzanie | `C-x n n` / `d` / `f`, `C-x n w` |
| Prostokąty | `C-x r k` / `M-w` / `y` / `d` / `c` / `o` / `t` / `N` |
| Rejestry | `C-x r s` / `i` / `SPC` / `j` |
| Zamiana z zapytaniem, wyrażenia regularne | `M-%`, `C-M-%` |
| Occur | `M-s o` |
| Argument uniwersalny | `C-u` |

**Kill ring** przechowuje ostatnie 120 wycięć, a kolejne wycięcia łączą się w
jeden wpis, więc `C-k C-k C-k`, a potem `C-y` przywraca wszystkie trzy wiersze. Wycięcia są nadal
zapisywane w schowku systemowym, a tekst skopiowany w innej aplikacji wygrywa z
nieaktualnym wpisem pierścienia. *Edycja: Wklej z kill ring…*
wybiera starszy wpis bezpośrednio. Pierścień jest osobny dla każdego okna i istnieje przez czas trwania sesji.

**Pierścień znaczników** jest osobny dla każdego bufora. `C-SPC` zapamiętuje miejsce, `C-x C-SPC` cofa się
przez starsze znaczniki i z powrotem do miejsca, z którego zacząłeś, a znaczniki podążają za swoim tekstem,
gdy edytujesz powyżej nich.

**Zawężanie** ogranicza sam bufor i jest czymś więcej niż filtrem wyświetlania:
wyszukiwanie, zamiana, makra i Zaznacz wszystko widzą tylko ten obszar. Edytor mówi o tym
tam, gdzie patrzysz: bursztynowy pasek nad tekstem podaje dostępne
wiersze (*Zawężono do wierszy 32–36 z 81*) i ma przycisk **Poszerz**, a
margines zachowuje numery wierszy pliku podczas zawężenia, więc pierwszy wiersz obszaru
nadal ma numer 32, a nie 1. **Ln** na pasku stanu i numery wierszy w oknie Struktura
liczą tak samo. Bursztynowy znacznik **Zawężono · Rozszerz** na pasku
stanu też pokazuje ten stan i poszerza po kliknięciu. Zapis zawsze zapisuje cały plik.
Obsługa serwera języka jest wstrzymana podczas zawężenia, zakładki, notatki i
punkty przerwania przestają być zapisywane, dopóki nie poszerzysz, a historia cofania jest odrzucana na
granicy zawężenia (edycje wykonane podczas zawężenia cofają się normalnie).

Okno narzędzi **Struktura** (`tool.structure`) zawęża według symbolu jednym
przełącznikiem na końcu wiersza sortowania: **Zawęź do obszaru zwinięcia**. Kliknięcie zawęża
edytor do bloku wybranego symbolu — w przypadku wciętej metody do samej
metody — i włącza ten tryb; gdy żaden wiersz nie jest wybrany, używany jest blok wokół
wiersza z kursorem. Drugie kliknięcie znowu pokazuje cały plik i kończy
tryb. Gdy jest włączony, kliknięcie innego symbolu lub naciśnięcie na nim Enter zawęża do
niego, zamiast tylko tam przewinąć, więc możesz przechodzić przez plik po jednej funkcji
naraz. Zawęża tylko aktywacja: klawisze strzałek, pole filtru i
kliknięcie prawym przyciskiem zaznaczają wiersz i przesuwają kursor w obrębie obszaru, nic więcej.
Konspekt podczas zawężenia nadal obejmuje cały plik, z numerami wierszy pliku;
wiersze spoza obszaru są przygaszone, a przy wyłączonym trybie Enter na jednym z nich
poszerza i przechodzi tam. W Markdown przełącznik zawęża nagłówek do jego
sekcji. Jest wyłączony dla pliku, którego nie można zawęzić, i ukryty w trybie prostego
interfejsu. Z klawiatury `f` przełącza go, gdy konspekt ma fokus, a
polecenie `structure.narrowFold` można przypisać w dowolnej mapie klawiszy. Przełącznik odzwierciedla
bufor: świeci na bursztynowo, gdy zawęziło go okno, a bez podświetlenia, z bursztynową ramką,
gdy zrobiła to kombinacja taka jak `C-x n n` (kliknięcie zawęża wtedy zamiast tego do
bloku). Poszerzenie w dowolny sposób — znacznikiem, paskiem, `C-x n w` — kończy
tryb. `C-x n d` i `C-x n f` szukają swojej definicji i bloku w całym
dokumencie, tak jak Emacs, więc zawężony bufor można zawęzić do
otaczającej go definicji.

**Prostokąty** działają na kolumnach między punktem a znacznikiem, a każde polecenie to jeden
krok cofania. To kolumny znakowe, więc tabulator liczy się jako jedna, a prostokąt
jest zapamiętywany oddzielnie od kill ring, jak w Emacsie.

**Rejestry** przechowują fragment tekstu lub miejsce, do którego można wrócić, każdy pod
jednoklawiszową nazwą:

| Polecenie rejestru | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Skopiuj zaznaczenie do rejestru (`C-u` je wycina) | `edit.copyToRegister` | `C-x r s` |
| Wstaw tekst rejestru, z kursorem przed nim | `edit.insertRegister` | `C-x r i` |
| Zapisz plik i pozycję kursora | `edit.pointToRegister` | `C-x r space` |
| Przejdź do zapisanej pozycji | `edit.jumpToRegister` | `C-x r j` |
| Wyświetl rejestry | `edit.viewRegisters` | (paleta) |

Każde polecenie odczytuje nazwę rejestru z następnego wpisanego klawisza, z monitem
w wierszu stanu; Escape, przesunięcie kursora lub opuszczenie edytora anuluje.
Przejście otwiera plik pozycji, jeśli jest zamknięty, a zapisana pozycja podąża za
edycjami w swoim pliku, dopóki ten plik jest otwarty. Niezapisany bufor nie ma pozycji do
zapisania. *Edycja: Lista rejestrów* pokazuje je wszystkie w selektorze, a wybranie jednego wstawia
jego tekst lub przechodzi do jego pozycji. Rejestry istnieją przez czas trwania sesji, jeden zestaw na
okno. Przypisuje je tylko mapa klawiszy Emacs, ale każde polecenie rejestru jest w
palecie.

**Zamiana z zapytaniem** zatrzymuje się na każdym dopasowaniu i czeka: `y` lub spacja zamienia, `n` lub
Backspace pomija, `!` zamienia wszystkie pozostałe, `.` zamienia to i kończy, a
`q`, Enter lub Escape przerywa. Tryb wyrażeń regularnych rozwija odwołania do grup `$1`. W
mapie klawiszy Emacs `M-%` uruchamia zamianę z zapytaniem zamiast otwierać tryb zamiany
paska wyszukiwania; pozostałe mapy klawiszy się nie zmieniają.

**Argument prefiksowy `C-u`** daje następnemu poleceniu licznik: `C-u 5 C-n` przesuwa
w dół o pięć wierszy, `C-u 3 C-k` wycina trzy, `C-u 40 -` wstawia czterdzieści myślników. Samo
`C-u` to 4, a każde powtórzenie mnoży przez cztery, cyfry po nim tworzą tę liczbę,
a `C-g` anuluje częściowo wpisany argument. `C-u C-SPC` jest szczególnym przypadkiem i działa jako
pop-mark. Tylko mapa klawiszy Emacs przypisuje `C-u`.

Część Emacsa została pominięta:

- Licznik `C-u` powtarza następne polecenie. Nie jest prawdziwym argumentem liczbowym, więc
  ujemny licznik nie odwraca ruchu.
- Rejestry przechowują tylko tekst i pozycje: nie ma rejestrów liczb, prostokątów ani
  konfiguracji okien.
- Pierścień znaczników jest osobny dla każdego bufora; nie ma globalnego pierścienia znaczników obejmującego bufory.
- Nie ma dabbrev. `M-/` otwiera zamiast tego uzupełnianie, tak jak `C-M-i`.

## Operacje na tekście

Zmieniaj **styl nazwy** zaznaczenia lub identyfikatora przy kursorze
(camelCase, PascalCase, snake_case, SCREAMING_SNAKE_CASE, kebab-case, dot.case),
poleceniem *Przełączaj styl nazwy*, które przy kolejnych naciśnięciach przeprowadza nazwę przez kolejne style
(`edit.case.cycle`), oraz poleceniem *Odwróć wielkość liter* (`edit.case.swap`). Przekształcenia
całych wierszy działają na zaznaczeniu lub całym pliku: sortowanie rosnąco/malejąco
(z uwzględnieniem liczb, bez rozróżniania wielkości liter), sortowanie według długości, odwrócenie kolejności, losowe przemieszanie, usunięcie
zduplikowanych lub pustych wierszy oraz usunięcie końcowych białych znaków. Każde jest poleceniem
palety; możesz też sięgnąć po wszystkie z jednego filtrowalnego selektora, *Edycja: Operacje
na tekście…* (`C-c x`).

Obok nich są dwa inne sortowania: *Sortuj wiersze (z rozróżnianiem wielkości liter)*
(`edit.sortLinesCaseSensitive`) używa zwykłej kolejności znaków, więc wielkie litery są
przed małymi, a cyfry porównywane są po jednej, oraz *Sortuj wiersze, unikatowe*
(`edit.sortLinesUnique`) sortuje w kolejności naturalnej i zachowuje po jednym egzemplarzu każdego wiersza.

*Zachowaj pasujące wiersze…* (`edit.keepLines`) i *Usuń pasujące wiersze…*
(`edit.removeLines`) pytają o wyrażenie regularne i zachowują lub usuwają wiersze,
które do niego pasują, w wierszach zaznaczenia lub w całym pliku, jak keep-lines
i flush-lines w Emacsie.

*Zwiększ liczbę* (`edit.incrementNumber`, `C-c =`) i *Zmniejsz liczbę*
(`edit.decrementNumber`, `C-c -`) zmieniają liczbę przy każdym kursorze albo następną
liczbę w jego wierszu; przy zaznaczeniu pierwszą liczbę w nim. Rozumieją
liczby ujemne (`x = -1`, podczas gdy `a-1` to odejmowanie), zachowują zera wiodące (`007`
staje się `008`), zachowują wielkość liter i szerokość liczby szesnastkowej (`0x0f` staje się
`0x10`) i obsługują liczby dowolnej wielkości. `C-u 10 C-c =` zmienia o dziesięć. Mapy
klawiszy graficzne zostawiają je palecie.

Polecenia **kodowania i dekodowania** przepisują zaznaczony tekst, we wszystkich zaznaczeniach
naraz, jako jeden krok cofania. Wymagają zaznaczenia. Jeśli dekodowanie nie potrafi odczytać
któregokolwiek z zaznaczeń, nic się nigdzie nie zmienia, a wiersz stanu o tym informuje.

| Kodowanie / dekodowanie | Polecenia | Działanie |
| --- | --- | --- |
| Base64 | `edit.encode.base64` / `edit.decode.base64` | Bajty UTF-8 tekstu jako Base64; dekodowanie przyjmuje alfabet standardowy i bezpieczny dla URL oraz ignoruje białe znaki |
| URL | `edit.encode.url` / `edit.decode.url` | Kodowanie procentowe, ze spacjami jako `%20`; dekodowanie odczytuje też `+` jako spację |
| Ciąg JSON | `edit.escape.json` / `edit.unescape.json` | Znaki ucieczki do użycia w ciągu JSON, bez dodawania cudzysłowów |
| HTML | `edit.escape.html` / `edit.unescape.html` | Zamienia `&`, `<`, `>`, `"` i `'` na encje; odwrotna operacja zna popularne encje nazwane i wszystkie liczbowe, a nieznane zostawia bez zmian |
| Unicode | `edit.escape.unicode` / `edit.unescape.unicode` | Każdy znak spoza ASCII jako sekwencja `\uXXXX` i z powrotem |

## Przeglądarka hex

Otwarcie pliku **binarnego** (pliku wykonywalnego, archiwum, `.class` itp.) pokazuje
zrzut tylko do odczytu `offset | hex | ASCII` zamiast bezsensownego tekstu. Wyjątkiem są pliki PDF i obrazy:
otwierają się we własnych przeglądarkach stron i obrazów. Pliki binarne
są wykrywane po zawartości, a duże pliki pokazują swój pierwszy fragment z
informacją o obcięciu. *Widok: Otwórz jako hex* (`view.openAsHex`) wymusza otwarcie bajtów dowolnego pliku
jako hex, a *Widok: Otwórz jako tekst* przełącza z powrotem.

Menu kontekstowe zrzutu zawiera **Kopiuj** i **Zaznacz wszystko**, a Edycja → Kopiuj i
Zaznacz wszystko, ze swoimi klawiszami, działają na nim, gdy ma fokus klawiatury. Jego karta to
karta jak każda inna: ma pełne menu karty, można ją przypiąć, a **Otwórz ponownie zamkniętą
kartę** przywraca ją jako hex.

![sample.bin otwarty tylko do odczytu w przeglądarce hex: kolumna przesunięć, szesnaście bajtów w wierszu zapisanych szesnastkowo i znaki drukowalne po prawej](/screenshots/docs/hex-viewer.png "Plik binarny otwiera się jako zrzut z przesunięciem, hex i ASCII.")

## Tylko do odczytu i tryb podglądu

Przełącz bufor w tryb tylko do odczytu przez `C-x C-q`, aby nie dało się go przypadkiem edytować.
Pisanie i polecenia edycji są zablokowane, a podświetlanie, zwijanie, wyszukiwanie i
kopiowanie nadal działają. Plik, którego nie można zapisać na dysku, otwiera się automatycznie tylko do odczytu
i nigdy nie jest po cichu zastępowany: Zapisz najpierw pyta (raz na plik),
a automatyczny zapis informuje, że nie może zapisać. Nad edytorem dokuje się, jak w programie Word, **pasek trybu podglądu** z
przyciskiem *Włącz edycję*, gdy plik jest zapisywalny, a w trybie tylko do odczytu
**spacja** przewija o stronę w dół, a **Backspace** o stronę w górę, jak w przeglądarce tekstu.

Niektóre pliki są wolne lub ryzykowne do pisania, więc gdy karta wczytuje taki plik po raz pierwszy,
otwiera go w trybie podglądu, a pasek mówi dlaczego:

- **Plik mający 200 000 wierszy lub więcej** albo 16 MB lub więcej. Otwiera się w
  [trybie dużego pliku](/docs/troubleshooting#performance), który nie przechowuje cofania.
- **Plik z wierszem o długości miliona znaków lub więcej** (1 048 576). Taki
  wiersz jest zbyt szeroki, aby go szybko rozmieścić, więc plik także otwiera się bez cofania.
- **Kod zminifikowany lub wygenerowany**: plik mający co najmniej 100 000 znaków, którego
  wiersze mają średnio 500 znaków lub więcej, na przykład `dist/bundle.min.js`. Zachowuje
  cofanie. Markdown, Typst, zwykły tekst, dzienniki, CSV i TSV, Markwhen i diffy nigdy
  nie są uznawane za zminifikowane, bo ich długie wiersze to akapity lub rekordy.

**Włącz edycję** sprawia, że plik staje się edytowalny, a ponowne wczytanie nie przywraca
go do trybu podglądu. Gdy edytowalny plik nie ma cofania, pasek stanu pokazuje
**Edytowalny, bez cofania**; podpowiedź mówi dlaczego, a kliknięcie znowu ustawia plik
tylko do odczytu. W sekcji [Pliki bez cofania](/docs/undo-history#files-without-undo)
opisano, jak chronione są tam edycje zbiorcze.

![Plik tekstowy tylko do odczytu na dysku, otwarty z paskiem trybu podglądu nad nim: Ten plik jest otwarty do przeglądania, spacja przewija o stronę w dół, Backspace o stronę w górę, a po prawej Tylko do odczytu na dysku (brak uprawnień do zapisu); pasek stanu pokazuje Tylko do odczytu](/screenshots/docs/view-mode.png "Plik bez uprawnień do zapisu otwiera się w trybie podglądu, a pasek mówi dlaczego.")

W przypadku istniejących plików lokalnych Zapisz zapisuje przygotowaną kopię zastępczą i podmienia ją
dopiero wtedy, gdy cała nowa zawartość jest gotowa. Jeśli Editora nie może utworzyć
bezpiecznego pliku tymczasowego, zapis kończy się niepowodzeniem bez naruszania istniejących bajtów.
Plik z dowiązaniem twardym albo należący do innego użytkownika jest zamiast tego zapisywany w miejscu, więc
każda nazwa pliku dostaje nową zawartość, a jego właściciel się nie zmienia.

Plik, którego kodowania Editora nie potrafi wykryć, na przykład plik Shift_JIS lub GBK,
otwiera się bez utraty żadnego bajtu, z kodowaniem pokazanym w kolorze ostrzeżenia; zobacz
[Kodowania plików](/docs/workspace#file-encodings).

## Białe znaki i linijka kolumn

Karta **Wyświetlanie** w Ustawienia → Edytor przełącza znaczniki białych znaków,
linijki, prowadnice wcięć, minimapę i numery wierszy. Są one rysowane jako
lekkie nakładki tylko dla widocznych wierszy, więc pozostają tanie w
dużych plikach. Pozostałe karty strony to **Edycja** (wiele kursorów, automatyczna
zmiana nazwy i domykanie znaczników, [sprawdzanie znaczników HTML](/docs/html#markup-checks),
autowypełnianie, indeks symboli projektu),
**Schowek**, **Wcięcia**, **Zapisywanie** (automatyczny zapis, zapis jako administrator),
**Wydajność**, **Dzienniki**, **CSV**, **Podglądy plików** i **Eksport i drukowanie**.
Gdy tryb prostego interfejsu jest włączony, karta Wyświetlanie informuje, że numery wierszy,
minimapa i prowadnice wcięć pozostają ukryte, niezależnie od ich przełączników.

**Linijki** to pionowe linie w wybranych kolumnach, domyślnie 80. W Ustawienia →
Edytor pole **Linijki** przyjmuje listę (`80, 120`; puste oznacza brak), a **Linijki według
języka** przyjmuje listy, które zastępują ją dla danego typu pliku
(`java: 100; python: 79, 88`; typ pliku, po którego dwukropku nic nie ma, nie ma linijek). Nazwy to
typy plików z listy **Typy plików** na stronie Sprawdzanie pisowni (`java`, `python`,
`shell`…), pisane dowolną wielkością liter; są zapisywane małymi literami. Tekst, którego nie da się
odczytać, na przykład kolumna powyżej 1000 lub nazwa, której nie ma żaden typ pliku, zabarwia pole
na czerwono, a podpowiedź podaje przyczynę; nic nie jest zapisywane, dopóki tego nie poprawisz. Oba
wiersze są wyszarzone, gdy **Pokaż linijki** jest wyłączone. Z palety
*Edytor: Ustaw linijki…* (`editor.setRulers`) ustawia listę globalną, a *Edytor: Ustaw
linijki dla tego języka…* (`editor.setLanguageRulers`) ustawia listę dla języka bieżącego pliku,
przy czym pusta odpowiedź przywraca linijki globalne. Plik
`.editorconfig` może przesunąć pierwszą linijkę lub ukryć wszystkie; zobacz
[Linijki i max_line_length](/docs/editorconfig#rulers-and-max_line_length).
*Widok: Przełącz linijki* (`view.toggleColumnRuler`) pokazuje je lub ukrywa.

**Prowadnice wcięć** to delikatne pionowe linie na każdym poziomie wcięcia, przeciągane
przez puste wiersze i pomijane w zwiniętych wierszach, w kolorze zależnym od
motywu. Każda prowadnica stoi w kolumnie, w której zaczyna się tekst jej poziomu, mierzonej
na podstawie rozmieszczonego tekstu: podąża za tekstem, gdy numery wierszy stają się
szersze lub zostają wyłączone i gdy zmienia się czcionka, i wypada na pozycjach tabulacji
pliku wciętego tabulatorami oraz na spacjach czcionki proporcjonalnej. Gdy przewijasz
w bok, prowadnica, której kolumna znalazła się pod numerami wierszy, jest ukrywana. Są
domyślnie włączone; wyłączysz je w Ustawienia → Edytor lub poleceniem *Widok: Przełącz
prowadnice wcięć* (`view.toggleIndentGuides`). Są ukryte w trybie Zen, trybie prostego
interfejsu i trybie dużego pliku.

### Zawijanie wierszy

Zawijanie wierszy ustawia się dla rodzaju pliku. Markdown i zwykły tekst domyślnie zawijają długie wiersze do
szerokości edytora, bo ich wiersze to akapity; kod nie jest zawijany
i zamiast tego przewija się w bok. Każdy rodzaj ma własny wiersz w **Ustawienia → Edytor →
Wyświetlanie**:

| Wiersz ustawień | Dotyczy | Domyślnie |
| --- | --- | --- |
| Zawijaj długie wiersze w kodzie | Każdego języka oprócz Markdown i zwykłego tekstu | Wyłączone |
| Zawijaj długie wiersze w Markdown i zwykłym tekście | Markdown i zwykłego tekstu | Włączone |

*Widok: Przełącz zawijanie wierszy* (`view.toggleWordWrap`, bez domyślnego klawisza) przełącza wiersz,
który dotyczy pliku na wierzchu, a pasek stanu mówi, który z nich zmienił.

Bufor, który otrzyma wiersz o długości 10 000 znaków lub więcej albo ciąg 2000
znaków bez spacji (plik zminifikowany, wklejony URI `data:`), pozostaje
niezawinięty, bo zawijanie takiego tekstu jest bardzo wolne. *Widok: Przełącz zawijanie wierszy*
mimo to zawija ten bufor.
