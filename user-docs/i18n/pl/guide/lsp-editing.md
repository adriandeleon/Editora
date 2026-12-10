---
title: Zmiana kodu przez serwer
description: "Akcje kodu, szybkie poprawki, zmiana nazwy z podglądem, refaktoryzacje Javy, formatowanie oraz zakresy zwijania i zaznaczania od serwera."
source: b0415fdb00d6
---

Co [serwer języka](/docs/lsp) dodaje do zmieniania kodu.

## Zmienianie kodu

| Funkcja | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Akcje kodu / szybkie poprawki | `lsp.codeActions` | `C-c l a` | CUA, Sublime Text, VS Code: Ctrl+.; IntelliJ: Alt+Enter, Ctrl+. |
| Generowanie (Java) | `lsp.generate` | `C-c l g` | IntelliJ: Alt+Insert |
| Refaktoryzuj to (Java) | `lsp.refactorThis` | `C-c l t` | IntelliJ: Ctrl+Alt+Shift+T |
| Cofnij ostatnią refaktoryzację | `lsp.undoRefactoring` | `C-c l u` | — |
| Zmiana nazwy symbolu | `lsp.rename` | `C-c l r` | CUA, Sublime Text, VS Code: F2; IntelliJ: Shift+F6 |
| Formatuj dokument (lub zaznaczenie) | `lsp.formatDocument` | `C-c l f` | CUA, Sublime Text, VS Code: Alt+Shift+F; IntelliJ: Ctrl+Alt+L |
| Uporządkuj importy | `lsp.organizeImports` | `C-c l o` | VS Code: Alt+Shift+O; IntelliJ: Ctrl+Alt+O |
| Wyczyść plik (Java) | `lsp.cleanUp` | (paleta) | — |
| Inteligentne uzupełnianie typów (Java) | `lsp.smartTypeCompletion` | (paleta) | IntelliJ: Ctrl+Shift+Space |
| Kopiuj w pełni kwalifikowaną nazwę | `lsp.copyQualifiedName` | (paleta) | IntelliJ: Ctrl+Alt+Shift+C |
| Wczytaj ponownie konfigurację projektu | `lsp.reloadProject` | (paleta) | — |
| Ponowne wcinanie podczas pisania | `view.toggleOnTypeFormatting` | (paleta) | — |
| Dodawanie importów dla wklejonego kodu Java | `view.togglePasteImports` | (paleta) | — |
| Inteligentne umieszczanie średnika | `view.toggleSmartSemicolon` | (paleta) | — |

**Akcje kodu** pytają serwer, co może zrobić przy kursorze lub zaznaczeniu: szybkie
poprawki dla diagnostyki w tym miejscu, pomoce oraz refaktoryzacje wyodrębniania i wstawiania w miejscu użycia.
Lista **otwiera się przy kursorze**, tam gdzie patrzysz, z poprawkami na początku,
potem pomocami, refaktoryzacjami i akcjami źródłowymi, a każdy wiersz jest opisany słowem **Napraw**,
**Pomoc**, **Refaktoryzuj** lub **Generuj**; tytuł, który serwer oferuje dwukrotnie, jest wymieniony
raz. Poprawki problemu w wierszu są oferowane z dowolnego miejsca tego wiersza, nie
tylko na falistym podkreśleniu. Pisanie zawęża listę do tytułów zawierających to, co wpisujesz
(Backspace znów ją poszerza), zamiast edytować kod pod nią; klawisze strzałek lub
`C-n` / `C-p` przesuwają zaznaczenie, Enter stosuje, Escape lub `C-g` zamyka listę. Obsługiwany jest każdy kształt akcji, łącznie z poleceniem po stronie serwera, którego
edycje
wracają przez `workspace/applyEdit`. Edycja otwartego pliku to jeden krok
cofania; edycja zmieniająca inne pliki jest stosowana i zapisywana jako jedna
[refaktoryzacja](/docs/java#java-refactorings-that-ask-a-question), cofana w całości. `Ctrl-.` / `Cmd-.` jest przypisane w mapach klawiszy VS Code, CUA, Sublime i
IntelliJ, a `C-c l a` w mapie klawiszy Emacs; polecenie jest w palecie i
w menu kontekstowym w każdej mapie klawiszy.

**Uporządkuj importy** działa tak, jak robi to serwer pliku: własne żądanie jdtls,
polecenie organize-imports Pyright lub akcja kodu organize-imports serwera.
Jeśli serwer nie ma żadnej z nich, pasek stanu o tym mówi. W pliku
Python **Formatuj dokument** używa Ruff lub Black; zobacz
[Formatowanie Pythona](/docs/python#formatting-python). Pyright nie oferuje własnych
szybkich poprawek, więc w pliku Python Editora dodaje **Importuj**, **Usuń nieużywany import** i
**Ignoruj w tym wierszu**; zobacz [Szybkie poprawki Pythona](/docs/python#python-quick-fixes).

Edycja obejmująca wiele plików jest stosowana **w całości albo wcale**. Akcja, która
usunęłaby folder lub zastąpiła istniejący plik, najpierw pyta i podaje ścieżki, a
wszystko, co edycja usuwa lub zastępuje, jest wcześniej kopiowane do
[lokalnej historii pliku](/docs/local-history) (pliki
tekstowe do 5 MB, gdy Historia lokalna jest włączona). Jeśli Editora
zostanie przerwana w trakcie edycji, która przenosi lub usuwa pliki, przy następnym
otwarciu projektu okno dialogowe **Przerwana refaktoryzacja** zaproponuje przywrócenie
plików.

![Shelf.java z kursorem w wierszu z błędnym typem i listą akcji kodu otwartą przy kursorze: dwa wiersze Napraw, Change type of label to double i Change type of total to String, potem wiersz Pomoc, Add final modifier for label, każdy opisany słowem](/screenshots/docs/lsp-code-actions.png "Akcje kodu otwierają się przy kursorze: najpierw poprawki, potem pomoce i refaktoryzacje.")

**Generowanie kodu Java** ma własną listę, **Generuj…** (`lsp.generate`,
Alt+Insert w mapie klawiszy IntelliJ): **Generate toString()**, **Generate
hashCode() and equals()**, **Generate Constructors**, **Generate Getters and
Setters**, **Generate Delegate Methods** i **Przesłoń/implementuj metody**
(`lsp.overrideMethods`, Ctrl+O w mapie klawiszy IntelliJ). W Javie nie są one
powtarzane na liście szybkich poprawek. Każda z nich otwiera listę pól wyboru, w której wybierasz, które
pola lub metody uwzględnić; Space przełącza, a Enter generuje;
hashCode() i equals() zaczyna z zaznaczonym każdym polem, a Enter bez niczego
zaznaczonego o tym mówi. Delegate Methods najpierw pyta o pole, do którego delegować, a potem
wymienia metody tego pola. Serwer oferuje je tylko wtedy, gdy edytor
deklaruje, że potrafi obsłużyć okno wyboru, a Editora to robi.

![Lista Generuj… nad Shelf.java: Generate Getters, Generate Constructors…, Generate hashCode() and equals()…, Generate toString()…, Override/Implement Methods… i Generate Delegate Methods…, każda opisana jako Generuj](/screenshots/docs/lsp-generate.png "Generuj… na klasie Java.")

**Refaktoryzacje mają własne polecenia**, w podmenu **Kod ▸ Refaktoryzacja**
i w palecie: **Refaktoryzuj to…** (`lsp.refactorThis`) wymienia te dostępne przy
kursorze, a **Wyodrębnij zmienną**, **Wyodrębnij stałą**, **Wyodrębnij pole**,
**Wyodrębnij metodę**, **Wprowadź parametr**, **Wstaw w miejscu użycia**, **Przenieś…** i **Zmień
sygnaturę…** (`lsp.extractVariable`, `lsp.extractConstant`, `lsp.extractField`,
`lsp.extractMethod`, `lsp.introduceParameter`, `lsp.inline`, `lsp.move`,
`lsp.changeSignature`) uruchamiają każda tę jedną, którą jdtls tam oferuje.

Refaktoryzacje wyodrębniania działają **przy samym kursorze**: gdy nic nie jest zaznaczone, Editora
pyta serwer, jakie wyrażenia tam są, i pozwala wybrać jedno, gdy jest ich
kilka. Extract to Field i Convert Local to Field pytają, gdzie zainicjować
pole, gdy jest wybór. Po wyodrębnieniu **zmiana nazwy otwiera się na nazwie, którą
wybrał serwer** (`d`, `getTotal`), więc możesz od razu nadać jej nazwę.

Java ma jeszcze trzy refaktoryzacje, które najpierw zadają pytanie (Move, Extract
Interface i Change Signature): zobacz
[Refaktoryzacje Javy, które zadają pytanie](/docs/java#java-refactorings-that-ask-a-question).

**Refaktoryzacja to jedna zmiana obejmująca wiele plików.** Każdy plik, któremu refaktoryzacja zmienia nazwę,
który przenosi lub tworzy, jest zapisywany, więc projekt od razu się kompiluje, a plik, który
otworzyła tylko po to, by go edytować, jest zapisywany, a jego karta zamykana. Zmiana nazwy pliku `.java` w
drzewie Projekt albo przeciągnięcie go (lub folderu pakietu) do innego pakietu to również
refaktoryzacja: klasa zmienia nazwę lub jej wiersz pakietu zmienia się razem z nią, a
pliki, które jej używają, są aktualizowane; **Cofnij przeniesienie** przenosi ją z powrotem w ten sam sposób.
Przeciągnięcie kilku plików to jedna refaktoryzacja: **Cofnij przeniesienie** i **Cofnij ostatnią
refaktoryzację** każde cofają je wszystkie, a jedno kończy drugie. Przeciągnięcie
samych plików, dla których jdtls nie ma nic do zmiany, takich jak plik tekstowy, nie jest
refaktoryzacją, więc poprzednia nadal da się cofnąć. Naraz działa jedno przeciągnięcie: upuszczenie
w trakcie innego mówi, aby upuścić ponownie, gdy tamto się skończy, a Cofnij przeniesienie mówi, aby
cofnąć je, gdy się skończy. Gdy jdtls nadal się wczytuje lub
nie odpowiada, Editora pyta raz, zanim przeniesie pliki Java bez aktualizacji
ich wierszy pakietu. **Cofnij** w jednym z tych plików
proponuje cofnięcie refaktoryzacji we wszystkich, a **Cofnij ostatnią
refaktoryzację** (`lsp.undoRefactoring`) robi to z dowolnego miejsca, przenosząc pliki o zmienionych nazwach
z powrotem i usuwając utworzone. Zmiana nazwy na nazwę, która jest już zajęta,
jest zgłaszana po jej wykonaniu, wraz z drogą powrotu.

Trzy polecenia są poza menu: **Uporządkuj importy** sortuje i przycina
importy pliku bezpośrednio (w Javie, JavaScripcie i TypeScripcie), **Kopiuj w pełni kwalifikowaną nazwę** umieszcza pełną nazwę
symbolu przy kursorze w schowku, a **Wczytaj ponownie konfigurację projektu** sprawia, że
serwer ponownie czyta `pom.xml` lub `build.gradle`, także z karty `pom.xml`.
Zapisany plik budowania jest wykrywany sam, więc ponowne wczytanie jest rzadko
potrzebne. W Javie Uporządkuj importy pyta, którą klasę oznacza niejednoznaczna nazwa, taka jak
`Date` lub `List`, i tak samo robi szybka poprawka **Add all missing imports**.
Pytanie czeka na ciebie: nie wygasa, dopóki jest otwarte, i znika,
gdy serwer się zatrzyma (przy restarcie). Drugie Uporządkuj importy, gdy pytanie jest
otwarte, mówi, aby najpierw na nie odpowiedzieć, a zapis nie porządkuje pliku pod nim.
Jeśli plik zmieni się, gdy pytanie jest otwarte, odpowiedź przestaje obowiązywać, a
stan mówi, aby ponownie uruchomić Uporządkuj importy.
Po nieudanym imporcie Gradle zapisanie poprawionego pliku budowania ponownie importuje projekt,
tak jak robi to **Wczytaj ponownie konfigurację projektu** z dowolnej z jego kart.

**Zmiana nazwy symbolu** zmienia nazwę w całym obszarze roboczym. Monit jest wstępnie wypełniony
bieżącą nazwą, a serwer najpierw sprawdza miejsce, więc od razu dowiadujesz się,
gdy czegoś nie da się przemianować. Zmiana nazwy publicznej klasy Java
**przenosi też jej plik `.java`**, a karta, stan sesji i serwer języka
podążają za nową ścieżką. Zmiana nazwy pliku `.java` lub folderu pakietu w drzewie
**Projekt** zmienia też nazwę klasy lub pakietu, więc odwołania, wiersze `package`
i importy podążają za nią. `F2` jest przypisane w mapach klawiszy VS Code, CUA i Sublime,
`Shift+F6` w mapie klawiszy IntelliJ, a `C-c l r` w mapie klawiszy Emacs.

![Monit Zmień nazwę symbolu nad Shelf.java: pole Nowa nazwa wstępnie wypełnione nazwą discountFor, symbolem pod kursorem, z przyciskami Anuluj i OK](/screenshots/docs/lsp-rename.png "Zmiana nazwy symbolu: monit jest wstępnie wypełniony, a serwer już sprawdził miejsce.")

<a id="rename-preview"></a>Zmiana nazwy, która sięga **poza plik, na który patrzysz**, najpierw pokazuje, co
zrobi: każdy dotknięty plik, liczbę jego zmian i miejsce, do którego się przenosi, z
polem wyboru przy każdym, aby można było pominąć plik. Podgląd wymienia też każdy
plik lub folder, który zmiana nazwy **usunęłaby**, i każdy istniejący plik, który **by
zastąpiła**, każdy odpowiednio oznaczony. Zmiana nazwy ograniczona do bieżącego pliku jest stosowana
od razu, bo wynik jest na ekranie, a cofnięcie to jeden krok.

**Formatuj dokument** formatuje cały plik przez serwer, gdy ten ogłasza
formatowanie (z możliwością cofnięcia, z palety lub menu kontekstowego), łącznie z `.json`, `.css` i
`.html` (dla HTML zobacz [Formatowanie](/docs/html#formatting) na stronie HTML:
`<pre>`, `<code>` i `<textarea>` są zachowywane tak, jak są zapisane, a bez serwera Editora
formatuje plik sama). Przy zaznaczeniu formatuje tylko zaznaczone wiersze. Przekazuje serwerowi własne wcięcie pliku: `indent_style` i
`indent_size` z [EditorConfig](/docs/editorconfig), jeśli są, a w przeciwnym razie
to, czego plik już używa, a nie globalny rozmiar tabulacji. Skrypt z wcięciem dwóch spacji pozostaje
z wcięciem dwóch spacji. Przekazuje też `trim_trailing_whitespace` i
`insert_final_newline` pliku (lub reguły zapisu projektu), więc sformatowany plik
już wygląda tak, jak zapisze go zapis; serwer XML dodaje końcowy znak nowego wiersza
tylko na prośbę. W języku, którego serwer obsługuje formatowanie zakresu, **Tab** także dopasowuje
wcięcie bieżącego wiersza do konwencji serwera.

<a id="format-on-save"></a>**Formatuj przy zapisie serwerem języka** (Ustawienia → LSP, domyślnie wyłączone) uruchamia
**Formatuj dokument** po każdym twoim zapisie, dla każdego pliku, którego serwer formatuje: Go przez gopls, Rust,
C i C++, skrypty powłoki przez shfmt, TOML, YAML, XML, HTML, CSS, JSON, Lua, Dart, C#, Terraform i
inne. Formatowanie i twój zapis to jeden krok Cofnij, a plik jest zapisywany ponownie wraz z formatowaniem. Automatyczny zapis
nigdy nie formatuje, a pisanie w czasie, gdy serwer odpowiada, porzuca formatowanie, zamiast zapisywać to, co wpisałeś.
**LSP: Przełącz formatowanie przy zapisie dla tego języka** (`lsp.toggleFormatOnSaveForLanguage`) wyłącza z niego język aktywnego
pliku albo go przywraca; pominięte języki tworzą ustawienie *Języki nieformatowane przy
zapisie* (`lspFormatOnSaveOff` w `settings.json`), które paleta też edytuje. Java,
JavaScript i TypeScript oraz Python mają własne formatowanie przy zapisie, na swoich kartach, których to ustawienie
nie dotyka: [Java](/docs/java#java-only-assists),
[JavaScript i TypeScript](/docs/javascript-typescript#actions-on-save) oraz
[Python](/docs/python#formatting-python).

## Zwijanie i zaznaczanie

Tam gdzie działa serwer, **zwijanie kodu wynika z tego, jak serwer sam
rozumie plik**, zamiast ze skanowania nawiasów klamrowych i wcięć: blok importów
zwija się jako jeden obszar, javadoc i komentarze blokowe się zwijają, a wielowierszowe wyrażenia
zagnieżdżają się poprawnie. [Rozszerzanie i zawężanie
zaznaczenia](/docs/editing#expand-and-shrink-selection) korzysta z tego samego źródła, więc
uwzględnia ciągi znaków i komentarze, zamiast zgadywać na podstawie nawiasów.

Oba wracają do wbudowanego zachowania, gdy LSP jest wyłączony, plik jest na
[zdalnym hoście](/docs/remote), który nie może uruchamiać poleceń, albo serwer nie oferuje żadnego z nich, więc plik nigdy nie daje się zwijać gorzej z serwerem
niż bez niego.
