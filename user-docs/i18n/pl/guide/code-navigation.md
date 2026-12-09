---
title: Nawigacja po kodzie
description: "Indeks symboli projektu, przypięte przewijanie, podgląd definicji, karty podglądu, powiązane pliki i przeskakiwanie bez gubienia miejsca."
source: edbc2620efc9
---

Ta strona opisuje dwa aspekty poruszania się po kodzie. **Zasięg** to kwestia,
czy daną rzecz w ogóle da się znaleźć, czym zajmuje się indeks symboli działający
bez serwera. **Płynność** to kwestia, czy możesz przeskoczyć, nie gubiąc
miejsca, czym zajmują się polecenia podglądu, kart podglądu i powiązanych plików.

Okna wyboru, wyszukiwanie i wyszukiwanie w całym projekcie opisuje strona
[Nawigacja i wyszukiwanie](/docs/navigation).

## Przejdź do symbolu w projekcie

**Przejdź do symbolu w projekcie** (`index.gotoSymbol`) znajduje klasę, metodę
lub funkcję w dowolnym miejscu projektu **bez zainstalowanego serwera języka**.
Editora ma własny skaner deklaracji, więc polecenie działa już przy pierwszym
uruchomieniu i w każdym języku, który ma gramatykę, ale nie ma serwera. Projekt w
[zdalnym folderze](/docs/remote) nie ma symboli.

![Okno wyboru Przejdź do symbolu w projekcie z listą klas i metod, których nazwy pasują do Keymap, każda z plikiem i wierszem](/screenshots/features/code-navigation.png "Przejdź do symbolu w projekcie bez działającego serwera języka.")

Obejmuje Java, Kotlin, Groovy, Scala, Clojure, C#, Python, JavaScript, JSX,
TypeScript, TSX, Go, Dart, Rust, C, C++, Ruby, Elixir, PHP, shell i Lua.
Zapisuje
te rodzaje symboli, które wzorzec potrafi niezawodnie rozpoznać: typ, interfejs,
wyliczenie, metodę, funkcję, pole, zmienną i moduł. LSP ma dwadzieścia sześć
rodzajów, a większość z nich wymaga prawdziwego rozwiązywania typów, aby je od
siebie odróżnić.

W Clojure zapisuje przestrzeń nazw i definicje napisane w pierwszej kolumnie
(`def`, `defonce`, `defn`, `defn-`, `defmacro`, `defmulti`, `deftest`,
`defprotocol`, `definterface`, `defrecord`, `deftype`), więc forma wewnątrz
bloku `(comment …)` jest pomijana. W Groovy `task foo(…)` i inne wywołania
budowania Gradle nie są brane za metody.

W skryptach powłoki zapisuje funkcje we wszystkich popularnych formach (`name()`,
`function name`, `name ()` z klamrą w następnym wierszu), w tym nazwy takie jak
`mylib::helper`, `lib.fn` i `my-fn`. Zapisuje też zmienne na poziomie skryptu
zadeklarowane na początku wiersza przez `readonly`, `declare`, `typeset` lub
`export NAME=`. Zmienne `local` funkcji i zwykłe przypisania `x=1` są
pomijane. Tekst wewnątrz here-document lub ciągu w cudzysłowie obejmującego kilka
wierszy jest pomijany, więc wygenerowany skrypt lub komunikat o użyciu niczego
nie dodaje. Skrypt bez rozszerzenia, taki jak `bin/release`, jest indeksowany
według wiersza `#!`.

W Pythonie zapisuje klasy, funkcje i metody (także `async def`), stałe
zapisane wielkimi literami na początku wiersza (`MAX_SIZE = 10`) oraz aliasy
typów (`type Vector = list[float]`, `Json: TypeAlias = dict[str, object]`).
Metoda pokazuje klasę, pod którą jest wcięta, łącznie z klasami zagnieżdżonymi,
więc `Point.norm` i `norm` innej klasy są rozróżniane. `def` lub `class` wewnątrz
ciągu znaków lub docstringu jest pomijane.

Ten sam indeks obsługuje część plikową i symbolową
[Szukaj wszędzie](/docs/navigation#search-everywhere),
[Przejdź do powiązanego pliku](#go-to-related-file) oraz
[Przejdź do definicji bez serwera języka](#go-to-definition-without-a-language-server).

### Jest budowany leniwie

Indeks **nie** jest budowany przy otwieraniu projektu, ponieważ przechodzenie
przez wszystkie pliki to zmarnowana praca, jeśli nigdy nie poprosisz o symbol.
Przejście wykonuje pierwsze zapytanie. W projekcie z 650 plikami trwa to mniej
niż sekundę i jest ogłaszane na pasku stanu, aby nie wyglądało na zawieszenie.
Potem indeks jest przyrostowy: zapisanie pliku skanuje ponownie tylko ten plik,
z tekstu, który jest już w pamięci.

Nie ma drugiego obserwatora systemu plików; [drzewo projektu](/docs/workspace)
już go ma, a plik, który zgłasza jako zmieniony poza edytorem, jest skanowany
ponownie samodzielnie. Gdy drzewo nie potrafi wyjaśnić zmiany (na przykład wielu
plików naraz), indeks jest oznaczany jako nieaktualny, a następne zapytanie
ponownie przechodzi przez projekt. **Odbuduj indeks symboli** (`index.rebuild`)
wymusza to przejście.

Uwzględnia Twój `.gitignore` w ten sam sposób co Znajdź w plikach i drzewo
projektu, pomija `node_modules` nawet bez `.gitignore` (zobacz
[Znajdowanie w plikach](/docs/navigation#find-in-files)),
pomija pliki większe niż 2 MB i jest ograniczony do 20 000 plików i 400 000
symboli, aby nie mógł rosnąć bez końca w tle. Gdy **Wyklucz z wyszukiwania pliki
i foldery z .gitignore** jest wyłączone, przechodzony jest też `node_modules`,
ale dopiero po własnych plikach projektu, więc duży `node_modules` nie może
zapełnić indeksu i wypchnąć z niego Twojego kodu.

### Celowo zgłasza za mało

Gdy skaner nie jest pewien, niczego nie zapisuje. Brakująca deklaracja kosztuje
Cię jedno przejście awaryjne do wyszukiwania, a wymyślona wysyła Cię w miejsce,
które nie istnieje.

Indeks jest **rozwiązaniem awaryjnym** na wypadek, gdy żaden serwer języka nie
działa. Tam, gdzie działa [serwer języka](/docs/lsp), robi to lepiej pod każdym
względem, więc tam używaj **LSP: Przejdź do symbolu w obszarze roboczym**
(`lsp.gotoSymbol`).

Wyłącz go w **Ustawienia → Edytor → Edycja** („Indeks symboli projektu (serwer
języka niepotrzebny)”) lub za pomocą `view.toggleSymbolIndex`. Wyłączenie zwalnia
symbole projektu.

## Przejdź do definicji bez serwera języka

**LSP: Przejdź do definicji** (`lsp.gotoDefinition`) najpierw pyta
[serwer języka](/docs/lsp). Gdy LSP jest wyłączone, żaden serwer nie obsługuje
pliku albo serwer niczego nie znajduje, Editora sama wyszukuje nazwę pod
kursorem: najpierw we własnych deklaracjach pliku, a potem w indeksie symboli
projektu. Jedno dopasowanie przenosi tam od razu; kilka otwiera okno wyboru
symboli. Pasek stanu informuje, kiedy odpowiedział indeks albo że nie znaleziono
deklaracji.

Działa to w językach, które czyta indeks (zobacz listę powyżej). W JavaScript i
TypeScript wyszukiwanie we własnym pliku uwzględnia zakres: parametr, zmienna
lokalna lub powiązanie `catch` prowadzi do swojej deklaracji w otaczającej
funkcji lub bloku, a importowana nazwa do swojego wiersza `import`, a nie do
nazwy najwyższego poziomu, która przypadkiem pasuje (zobacz
[Podświetlanie, uzupełnianie i pisownia](/docs/languages#javascript-and-typescript)).
W innych językach polecenie nadal wymaga serwera. Ctrl+kliknięcie nazwy także
wymaga działającego serwera.

Na stronie HTML Przejdź do definicji i Ctrl/Cmd-kliknięcie `href` lub `src`
otwierają plik wskazany przez link, przy elemencie wskazanym przez jego
`#fragment`, z serwerem lub bez; zobacz [Podążanie za linkami](/docs/html#following-links).

Przytrzymaj Ctrl (Cmd w macOS) nad kodem, aby zobaczyć, dokąd zaprowadzi
Ctrl/Cmd-kliknięcie: symbol pod myszą jest podkreślony, a wskaźnik zmienia się w
dłoń, gdy Przejdź do definicji może Cię stamtąd gdzieś zabrać, czyli dla
symbolu, który rozwiązuje serwer języka, albo dla `href` lub `src` strony HTML.
Kliknij, aby tam przejść; puść klawisz, a podkreślenie zniknie. Nic nie jest
podkreślane tam, gdzie kliknięcie niczego by nie znalazło, ani w pliku Markdown
(jego linki są już wystylizowane jak linki), ani w pliku otwartym w trybie dużego
pliku.

## Przypięte przewijanie

**Przypięte przewijanie** przypina nagłówki otaczających zakresów nad widokiem,
więc nawet głęboko w długiej metodzie nadal widzisz klasę, metodę i blok, do
których należy kod. Kliknięcie przypiętego wiersza przenosi do tego nagłówka.
Nagłówki to bloki, które można zwinąć, więc w Pythonie wynikają z wcięć i nie
wymagają serwera języka.

Dwie reguły sprawiają, że nie przeszkadza:

- **Nagłówek, który jest już na ekranie, nie jest przypinany.** Przypięcie
  zakryłoby prawdziwy wiersz jego własną kopią.
- **Gdy łańcuch jest głębszy niż limit (5 wierszy), zachowywane są wpisy
  *najbardziej zewnętrzne*.** Najbardziej wewnętrzny zakres można wywnioskować z
  kodu przed oczami; typ na poziomie pliku najdłużej jest poza ekranem.

Wiersze są odbudowywane z podświetlenia, które edytor już zastosował, więc
odpowiadają temu, co widać na ekranie, i nie kosztują dodatkowej tokenizacji.
Przypięty nagłówek zaczyna się w tej samej kolumnie co kod, za marginesem, więc
wyrównuje się z wierszami pod nim. Jest domyślnie włączone, a wyłączone w
[trybie dużego pliku](/docs/troubleshooting#performance) razem z innymi pracami
wykonywanymi dla widoku. Przełączysz je w **Ustawienia → Edytor → Wyświetlanie**
lub za pomocą `view.toggleStickyScroll`.

## Podejrzyj definicję

**LSP: Podejrzyj definicję** (`lsp.peekDefinition`) pokazuje definicję *nad*
edytorem i zostawia Twoje miejsce, pozycję przewinięcia i liczbę kart bez zmian.

Często z definicji potrzebujesz tylko sygnatury i kilku wierszy treści, a to nie
jest warte opuszczania miejsca, w którym jesteś. Podgląd pokazuje parę wierszy
kontekstu i kilkanaście wierszy definicji, z podświetleniem składni. **Enter**
wykonuje prawdziwy skok, a **Esc** zamyka podgląd.

Cel w bibliotece, bez pliku do odczytania, przechodzi w pełne przejście do
definicji zamiast zgłaszać niepowodzenie.

Wymaga [serwera języka](/docs/lsp) dla pliku.

![Okno podglądu nad Main.java pokazujące metodę checkout z Shelf.java w wierszu 39, z wyróżnionym wierszem definicji wśród otaczających wierszy i napisem „Enter, aby otworzyć · Esc, aby zamknąć” na dole](/screenshots/docs/peek-definition.png "Podejrzyj definicję na wywołaniu checkout: treść metody, przeczytana bez opuszczania Main.java.")

## Przejdź do definicji w podziale

**LSP: Przejdź do definicji w podziale** (`lsp.gotoDefinitionInSplit`) umieszcza
definicję w nowej [grupie edytorów](/docs/workspace-layout#editor-groups-two-files-at-once)
i zostawia miejsce wyjścia tam, gdzie było, więc wywołanie i to, co wywoływane,
są jednocześnie na ekranie.

Definicja w *tym samym pliku* przenosi bez podziału: jest tylko jedna karta, więc
podział by ją przeniósł i zostawił pustą grupę, z której pochodziła.

## Karty podglądu

Przeglądanie używa jednej karty niezależnie od tego, na ile plików zerkniesz.
Przechodzenie strzałkami po oknie wyboru albo podążanie za definicją, aby
zobaczyć, czym coś jest, ponownie używa jednego miejsca, którego tytuł jest
zapisany **kursywą**, aby pokazać, że nie jest jeszcze stałe — ten sam pomysł co
znacznik niezapisanych zmian.

Staje się stałą kartą, gdy się na nią zdecydujesz:

- **edycja pliku** ją utrwala, a
- **jawne otwarcie go** (z wyszukiwarki plików, drzewa projektu, skądkolwiek, co
  nie jest zerknięciem) także ją utrwala.

Już otwarty plik **nigdy nie jest degradowany** do tego miejsca. Otworzono go
celowo, a w tym miejscu zostałby zastąpiony przy następnym zerknięciu na coś
innego. Plik z niezapisanymi zmianami także nigdy nie jest ponownie używany.

## Przejdź do powiązanego pliku

**Przejdź: Powiązany plik** (`nav.relatedFile`) łączy plik z jego odpowiednikiem:
test z testowaną klasą, nagłówek z implementacją, komponent z jego arkuszem
stylów. Działa w obu kierunkach, a z testu najpierw oferowana jest testowana
klasa. Jest w menu **Nawigacja**, pod `C-c S-t` w mapie klawiszy Emacs i pod
Ctrl+Shift+T w mapie klawiszy IntelliJ.

| Z | Oferuje |
| --- | --- |
| `Foo.java` | `FooTest.java`, `FooTests.java`, `FooSpec.java`, `FooIT.java` |
| `FooTest.java` | `Foo.java` |
| `test_foo.py` | `foo.py` |
| `foo.c` | `foo.h` |
| `foo.cpp` | `foo.hpp`, `foo.hxx`, `foo.h` |
| `util.ts` | `util.d.ts`, `util.js` |
| `util.d.ts` | `util.ts`, `util.js` |
| `util.mts`, `util.cts` | `util.d.mts` i `util.mjs`, `util.d.cts` i `util.cjs` |
| `Button.tsx` | `Button.jsx`, `Button.css`, `Button.scss` |
| `Button.jsx` | `Button.tsx`, `Button.css`, `Button.scss` |
| `app.js` | `app.ts`, `app.d.ts`, `app.css`, `app.scss`, `app.html` |
| `index.html` | arkusze stylów i skrypty, które ładuje (`<link href>`, `<script src>`) |
| `site.css`, `main.js`, `main.mjs` | najpierw strony projektu, które go ładują |
| `x_test.go`, `x.test.ts`, `x.spec.ts` | `x.go`, `x.ts` |

Dwa wiersze dotyczące stron internetowych wynikają z linków na stronach, a nie z
nazw. Z arkusza stylów lub skryptu Editora czyta do 500 zaindeksowanych stron
projektu, aby znaleźć te, które go ładują, więc ten kierunek wymaga
[indeksu symboli](#go-to-symbol-in-project).

To są konwencje, więc Editora proponuje kandydujące nazwy w kolejności
preferencji i oferuje tylko te, które **istnieją**. Konwencja, która nie
obowiązuje w Twoim projekcie, nic nie kosztuje, dlatego lista może być hojna.
Odpowiednik rzadko leży obok swojego partnera (test jest w `src/test`, nagłówek
w `include`), więc katalog sąsiedni to tylko pierwsze sprawdzane miejsce;
[indeks symboli](#go-to-symbol-in-project) zna każdy plik w projekcie i znajduje
resztę.

Jedno dopasowanie się otwiera. Kilka oferuje okno wyboru, ponieważ `Foo.css` i
`Foo.scss` mogą istnieć oba, a tylko Ty wiesz, o który chodziło.

Klasie Java w `src/main/java` bez testu oferowany jest test: Editora proponuje
utworzenie testu JUnit 5 w tym samym pakiecie w `src/test/java`, folderze, w
którym szukają Maven i Gradle, i go otwiera.

## Zachowywanie miejsca

Skok (Przejdź do definicji, kliknięcie w Strukturze, wynik wyszukiwania)
przewija w bok do kolumny celu, a także do jego wiersza, więc wiersz nigdy nie
jest pokazywany z uciętym początkiem, a cel daleko w długim wierszu jest na
ekranie.

Współpracują tu trzy rzeczy, a każda jest opisana tam, gdzie jej miejsce:

- [**Wstecz i dalej**](/docs/navigation#back-and-forward) przechodzi przez listę
  skoków.
- [**Ostatnie miejsca**](/docs/navigation#recent-locations) wyświetlają ślad
  sesji z wierszem, w którym byłeś, i pokazują podgląd podczas przechodzenia
  strzałkami.
- [**Zakładki**](/docs/bookmarks-notes) oznaczają miejsca, do których chcesz
  celowo wrócić, a **mnemonik** zamienia jedną z nich w pojedynczy skrót.

Każda mapa klawiszy przypisuje Wstecz i Dalej; zakładki mają domyślne skróty
tylko w mapie klawiszy Emacs. Podejrzyj definicję jest przypisane w
[mapie klawiszy IntelliJ](/docs/keymaps#java-chords) (`Ctrl+Shift+I`) i mapie
klawiszy VS Code (`Alt+F12`), a Powiązany plik w IntelliJ (`Ctrl+Shift+T`) i
Emacs (`C-c S-t`). Przejdź do symbolu w projekcie, Ostatnie miejsca i Przejdź do
definicji w podziale nie mają domyślnego skrótu. Przypisz te, których używasz, w
**Ustawienia → Mapy klawiszy**.
