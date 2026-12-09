---
title: Poruszanie się po kodzie i czytanie
description: "Przejście do definicji, odwołania, symbole, hierarchia wywołań i typów, dokumentacja po najechaniu, pomoc dotycząca sygnatury, podpowiedzi w tekście, Code Lens i diagnostyka z serwera języka."
source: f992b4dadda2
---

Co [serwer języka](/docs/lsp) dodaje do poruszania się po kodzie i jego czytania.

## Nawigacja

| Funkcja | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Przejdź do definicji | `lsp.gotoDefinition` | `M-.` | CUA, Sublime Text, VS Code: F12; IntelliJ: Ctrl+B |
| Podejrzyj definicję | `lsp.peekDefinition` | (paleta) | VS Code: Alt+F12; IntelliJ: Ctrl+Shift+I |
| Przejdź do definicji w podziale | `lsp.gotoDefinitionInSplit` | (paleta) | — |
| Przejdź do implementacji | `lsp.gotoImplementation` | `C-c l i` | VS Code: Ctrl+F12; IntelliJ: Ctrl+Alt+B |
| Przejdź do definicji typu | `lsp.gotoTypeDefinition` | `C-c l d` | IntelliJ: Ctrl+Shift+B |
| Przejdź do deklaracji | `lsp.gotoDeclaration` | (paleta) | — |
| Znajdź odwołania | `lsp.findReferences` | `M-S-/` | CUA, VS Code: Shift+F12; IntelliJ: Alt+F7 |
| Przejdź do symbolu w obszarze roboczym | `lsp.gotoSymbol` | `M-g s` | Sublime Text: Ctrl+Shift+R; VS Code: Ctrl+T; IntelliJ: Ctrl+N |
| Hierarchia wywołań | `lsp.callHierarchy` | `C-c l c` | IntelliJ: Ctrl+Alt+H |
| Hierarchia typów | `lsp.typeHierarchy` | `C-c l h` | IntelliJ: Ctrl+H |
| Następny / poprzedni problem | `lsp.nextProblem`, `lsp.previousProblem` | `M-g M-n`, `M-g M-p` | CUA, Sublime Text, VS Code: F8; IntelliJ: F2 |
| Pokaż problem przy kursorze | `lsp.problemAtCaret` | `C-c l e` | IntelliJ: Ctrl+F1 |

Kolumna **Klawisz Emacs** to domyślna mapa klawiszy Emacs; **Inne mapy klawiszy** podaje
skróty przypisane w mapach klawiszy CUA, Sublime Text, VS Code i IntelliJ IDEA (— tam, gdzie
żadna ich nie przypisuje). W macOS zwykle używają ⌘ zamiast Ctrl;
[lista skrótów klawiszowych](/keybindings) wymienia każdą mapę klawiszy.

![Shelf.java z kursorem na discountFor i oknem narzędzi Odwołania poniżej: 2 odwołania do discountFor w 2 plikach, jedno w Shelf.java w 48:41 z jego wierszem i jedno w ShelfTest.java](/screenshots/docs/lsp-references.png "Znajdź odwołania w projekcie Java, pogrupowane według pliku.")

W oknach narzędzi Odwołania i Hierarchia menu kontekstowe wiersza (lub klawisz
Menu, Shift+F10) ma Otwórz i Kopiuj, a klawisz kopiowania kopiuje zaznaczony wiersz;
polecenia to Odwołania: Otwórz odwołanie / Kopiuj wiersz
(`references.openSelected`, `references.copySelected`) oraz Hierarchia: Otwórz
deklarację / Kopiuj nazwę (`hierarchy.openSelected`, `hierarchy.copySelected`).

Polecenia przechodzenia, odwołań i dokumentacji po najechaniu są też w menu kontekstowym edytora,
gdy serwer jest aktywny, w jednym podmenu **LSP**, a symbol możesz
**kliknąć z Ctrl/Cmd**, aby przeskoczyć do jego definicji. **Przejdź do implementacji**
i **Przejdź do definicji typu** pojawiają się w tym menu tylko wtedy, gdy serwer
je obsługuje, więc nigdy nie oferuje martwej pozycji. **Przejdź do metody nadrzędnej** (menu
Nawigacja, a dla Javy także to podmenu) przeskakuje z dowolnego miejsca w metodzie, łącznie z jej `@Override`
i Javadoc, do metody, którą przesłania lub implementuje. Obejmuje to metodę
klasy anonimowej, gdziekolwiek klasa jest zapisana: w metodzie, polu,
inicjalizatorze lub stałej wyliczenia. Hierarchia typów uzupełnia to, czego serwer
nie znajduje, więc metoda domyślna interfejsu i metoda zadeklarowana w dwóch interfejsach
mają dokąd prowadzić; z dwóch, z których jedna przesłania drugą, oferowana jest
bliższa. Metoda statyczna lub prywatna albo inne przeciążenie nie ma metody nadrzędnej. W
lambdzie przechodzi do metody interfejsu funkcyjnego, w konstruktorze do
konstruktora nadrzędnego, który wywołuje (także przez `this(...)`), a z klasy do jej
nadtypów, najpierw do nadklasy, a każdy wymieniony z nazwy swojego typu (nigdy
`java.lang.Object`, tak jak w IntelliJ). Na samej klasie anonimowej (jej nagłówku,
od nazwy typu do jej `{`, lub polu w niej) otwiera typ, którego instancję klasa
tworzy, także dla typu zagnieżdżonego zapisanego z `<>`, na przykład
`new Outer.Mid.Sink<>() {…}` lub zaimportowanego `Map.Entry`. Komentarz tuż nad
metodą, Javadoc lub `//`, liczy się jako część metody. Kilka celów otwiera okno wyboru,
a wszystko działa tak samo na karcie ze źródłem biblioteki.

Podmenu nie zmienia tego, jakie akcje dostarcza serwer. W pełni
funkcjonalny serwer oferuje ich do ośmiu. Zgrupowanie ich trzyma wycinanie, kopiowanie, wklejanie
i podpowiedzi pisowni blisko góry menu i oznacza pozycje takie
jak „Przejdź do definicji” jako pochodzące od serwera języka.

Gdy implementacja znajduje się w JDK lub w zależności, Przejdź do implementacji
wymienia każdą implementację w oknie wyboru, każdą z jej pakietem, a klasę zagnieżdżoną
pod jej własną nazwą (`AbstractList.SubList`), i otwiera wybraną jako
źródło tylko do odczytu.

**Znajdź odwołania** i Przejdź do implementacji wymieniają wiele wyników w przeglądalnym
oknie narzędzi **Odwołania** (`tool.references`), pogrupowanych według pliku, z wierszem i
podglądem; pojedynczy wynik przeskakuje prosto do celu. Gdy plik ma otwartą kartę,
podglądem jest wiersz odwołania z kolorowaniem składni edytora, w
aktywnym motywie kolorów edytora; dla pliku bez karty wiersz jest odczytywany z dysku
w tle i uzupełniany chwilę później. Nagłówek każdego pliku podaje jego
folder, więc dwa pliki `Main.java` w różnych pakietach da się rozróżnić, podsumowanie
podaje, czego szukano („5 odwołań do area w 4 plikach”), a odwołanie,
które zapisuje symbol (przypisanie, `+=`, `++`), jest oznaczone **(zapis)**.
Sama deklaracja nie jest wymieniana, więc Znajdź odwołania na nieużywanym symbolu mówi,
że ich nie ma. Żądanie, które się nie powiedzie lub przekroczy limit czasu, mówi o tym zamiast „Brak
odwołań”.

**Przejdź do symbolu w obszarze roboczym** otwiera wyszukiwanie na żywo wśród wszystkich symboli
projektu, łącznie z metodami, z typami JDK i bibliotek po typach samego projektu,
oznaczonymi ich modułem lub plikiem jar. Tam gdzie serwer wysyła trafienia w miarę ich
znajdowania (robi to Pyright), lista wypełnia się, gdy wyszukiwanie wciąż trwa, a
wiersz, na który przeszedłeś, pozostaje zaznaczony. Gdy działa serwer Java,
[Szukaj wszędzie](/docs/navigation#search-everywhere) wymienia też te klasy
bibliotek, w tej samej kolejności. Gdy żaden serwer nie działa, na to samo pytanie
odpowiada własny [indeks symboli projektu](/docs/code-navigation#go-to-symbol-in-project) Editory.

**Podejrzyj definicję** pokazuje definicję nad edytorem, zamiast cię do niej
przenosić, zostawiając twoje miejsce, pozycję przewinięcia i liczbę kart bez zmian; Enter
wykonuje prawdziwy skok. **Przejdź do definicji w podziale** umieszcza definicję w
nowej grupie edytorów obok kodu, który się do niej odwołał. Oba są opisane w
[Nawigacji po kodzie](/docs/code-navigation).

**Definicje w bibliotekach też działają.** Definicja Java, która znajduje się w
JDK lub zależności, jest pobierana z serwera i otwierana na karcie tylko do odczytu, z
kolorowaniem, na deklaracji, a nie na początku jej Javadoc. Na tej
karcie serwer języka nadal działa: Przejdź do definicji, dokumentacja po najechaniu, Znajdź odwołania
(które znajduje wywołania w twoim projekcie), Przejdź do implementacji, definicji typu i
deklaracji, Podejrzyj definicję i obie hierarchie, dalej do innej klasy biblioteki
lub z powrotem do twojego kodu. Podejrzyj definicję na składowej biblioteki pokazuje jej
źródło w oknie podglądu zamiast otwierać kartę.

**Hierarchia wywołań i typów** otwierają się w oknie narzędzi **Hierarchia**. Hierarchia wywołań
pokazuje, kto wywołuje metodę pod kursorem albo co ona wywołuje (przełączasz to
przełącznikiem Wywołujący / Wywoływani); składowa wywoływana więcej niż raz to jeden wiersz z
liczbą, jak w `append(String) ×2`. Hierarchia typów pokazuje nadtypy i
podtypy typu, a na interfejsie otwiera się na podtypach, czyli jego implementacjach.
Każdy poziom jest pobierany z serwera, gdy go rozwijasz, a Enter lub
dwukrotne kliknięcie przeskakuje do dowolnej pozycji, także z JDK lub biblioteki.

**Następny problem** i **Poprzedni problem** przenoszą kursor do następnego lub
poprzedniego błędu w pliku, zawijając na końcu (do ostrzeżeń, gdy nie ma błędów), i mówią,
czym on jest; **Pokaż problem przy kursorze** podaje problem pod kursorem albo
najpoważniejszy w jego wierszu. W pliku dziennika przechodzą zamiast tego przez jego ostrzeżenia i błędy
(zobacz [przeglądarkę dzienników](/docs/log-viewer)). Mapy klawiszy CUA i Sublime
przypisują je do F8 i Shift+F8, jak VS Code.

## Czytanie kodu

| Funkcja | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Dokumentacja po najechaniu | `lsp.hover` | `C-c h` | VS Code: Ctrl+K Ctrl+I; IntelliJ: Ctrl+Q |
| Pomoc dotycząca sygnatury | `lsp.signatureHelp` | `C-c l s` (także automatycznie) | VS Code: Ctrl+Shift+Space; IntelliJ: Ctrl+P |
| Przełącz podpowiedzi w tekście | `view.toggleInlayHints` | (paleta) | — |
| Przełącz Code Lens | `view.toggleCodeLens` | (paleta) | — |

**Dokumentacja po najechaniu** otwiera się w okienku przy kursorze. Długa dokumentacja, taka jak
strona man, którą bash-language-server pokazuje dla polecenia takiego jak `ls`, przewija się wewnątrz
okienka nie wyższego niż część okna. **Page Down** i **Page Up** przewijają je
z klawiatury (a w mapie klawiszy Emacs także `C-v` / `M-v`); Escape je zamyka.
Strona man dostaje pełne 80 kolumn.

![Okienko dokumentacji nad discountFor w Shelf.java z sygnaturą Discount com.example.shelf.Pricing.discountFor(Item item), jej Javadoc i parametrem](/screenshots/docs/lsp-hover.png "Dokumentacja po najechaniu: sygnatura i Javadoc przy kursorze.")

**Pomoc dotycząca sygnatury** pokazuje listę przeciążeń z serwera, gdy wpiszesz `(` lub `,` w
wywołaniu: aktywną sygnaturę z wyróżnionym bieżącym parametrem, licznik przeciążeń *n/m*
i dokumentację sygnatury (w Javie Javadoc metody,
zaczynający się od tekstu `@param` bieżącego parametru). Śledzi twoje pisanie w miarę
wpisywania argumentów, pozostaje otwarta w wywołaniach wielowierszowych i pozwala przechodzić
między przeciążeniami za pomocą `lsp.nextSignature` i `lsp.previousSignature`. Zamyka
się, gdy kursor opuści wywołanie, po naciśnięciu Escape lub po przewinięciu. Zakończone
wywołania bez argumentów i odwołania do metod nie otwierają zbędnego okienka
sygnatury.

**Podpowiedzi w tekście** (inlay hints) to adnotacje serwera z nazwami parametrów i wywnioskowanymi typami,
rysowane szarą kursywą w tekście, w miejscu, które opisują. Są **domyślnie
wyłączone**; włącz je na karcie **Funkcje serwera języka** w Ustawienia →
Uzupełnianie kodu lub przez `Toggle Inlay Hints`. Podpowiedź zachowuje odstęp, o który prosi
serwer, więc typ lambdy wygląda jak `String s ->`. Najechanie na podpowiedź pokazuje, co
serwer o niej mówi (rust-analyzer i serwer TypeScript objaśniają tam
typ), a Ctrl+kliknięcie (Cmd+kliknięcie w macOS) na podpowiedzi, której typ serwer
lokalizuje, przechodzi do definicji tego typu. Podpowiedź, którą serwer może wpisać do
kodu (`: i32` od rust-analyzer po `let`, adnotacje typów od basedpyright),
mówi o tym po najechaniu: kliknij ją dwukrotnie, a stanie się tekstem, jako jeden krok cofania.
Domyślnie podpowiedź z nazwą parametru
pojawia się tylko tam, gdzie argument jest literałem; **LSP: Ustaw filtr podpowiedzi inlay**
(`lsp.setInlayHintMode`) przełącza między tym a podpowiedziami przy wszystkich argumentach. Podpowiedzi typów nigdy nie są filtrowane; w Javie
pokazują wywnioskowany typ `var` i parametrów lambdy. Argumenty
nazwane tylko numerem (`List.of(e1: 1, e2: 2)`) nie dostają podpowiedzi. Nic nie kosztują,
gdy są wyłączone. Nie każdy serwer je daje; Pyright na przykład nie. Włączenie podpowiedzi
w tekście w takim pliku jest sygnalizowane na pasku stanu (*Podpowiedzi inlay są włączone, ale
Pyright nie dostarcza ich dla tego pliku.*), a **Ustaw filtr podpowiedzi inlay** mówi, że
nie ma czego filtrować, zamiast otwierać swoją listę. Włączenie **Widok: Przełącz
kolorowanie semantyczne** (`view.toggleSemanticHighlight`) daje ten sam komunikat,
gdy serwer pliku nie wysyła tokenów semantycznych, a plik zachowuje kolory
gramatyki.

**Code Lens** (soczewki kodu) to liczniki odwołań i implementacji z serwera, rysowane
po deklaracji (`3 references`, `2 implementations`). Soczewka podświetla się
pod wskaźnikiem, a kliknięcie otwiera to, co liczy. Soczewka odwołań zawsze
otwiera okno narzędzi **Odwołania** z zaznaczonym pierwszym wierszem, także dla
pojedynczego odwołania i dla `0 references`, co pokazuje pustą listę. Soczewka
implementacji uruchamia Przejdź do implementacji. Gdy deklaracja ma więcej
niż jedną soczewkę, krótka lista pyta, której użyć. Są **domyślnie wyłączone**,
bo każdy licznik to wyszukiwanie na serwerze; włącz je w Ustawienia → Uzupełnianie
kodu („Code Lens”) lub przez `view.toggleCodeLens` (**Widok: Przełącz Code
Lens**). Włączenie ich w pliku, którego serwer ich nie daje, takim jak plik Python
pod Pyright, jest sygnalizowane na pasku stanu.

**Wyróżnianie wystąpień** nie wymaga polecenia: zatrzymaj kursor na symbolu, a
każde wystąpienie w pliku dostanie subtelne tło, przy czym zapisy (przypisania) są cieniowane
cieplej niż odczyty. Jest semantyczne, a nie tekstowe, więc lokalne `x` nie
podświetla niepowiązanego pola `x`, i znika w chwili, gdy kursor się przesunie.

**Diagnostyka** pojawia się jako faliste podkreślenia w tekście, w oknie narzędzi **Problemy**
(`M-8`) i jako znaczniki na minimapie i pasku przewijania. Wskazówka (na przykład poziom
„style” ShellCheck) jest rysowana jako blada kropkowana linia zamiast pełnego
falistego podkreślenia, kod, który serwer oznacza jako nieużywany, na przykład zmienna, której nic nie czyta,
jest rysowany wyblakły, a wywołanie, które serwer oznacza jako przestarzałe, jest przekreślone.
Te oznaczenia nieużywanego i przestarzałego kodu nie są wymieniane w oknie Problemy ani
liczone przez licznik problemów.

![Shelf.java z czerwonym falistym podkreśleniem pod błędem typu w wierszu 44, czerwonym znacznikiem w marginesie, licznikiem problemów w prawym górnym rogu edytora pokazującym 1 i oknem narzędzi Problemy poniżej: 1 problem w 1 pliku, pogrupowany pod Java i Shelf.java](/screenshots/docs/lsp-problems.png "Diagnostyka: faliste podkreślenie w edytorze, licznik w prawym górnym rogu i okno Problemy z listą.")

**Licznik problemów** w prawym górnym rogu edytora pokazuje błędy
i ostrzeżenia pliku oraz wyciszoną liczbę uwag (informacji i wskazówek, takich jak
rady ShellCheck dotyczące cudzysłowów). Zielony ptaszek oznacza, że serwer nie znalazł żadnych
problemów. Dopóki serwer nie
sprawdzi pliku, licznik pokazuje **Analizowanie…** (w Javie do czasu wczytania projektu
i ponownie po restarcie), a **Nie sprawdzono**, gdy projekt pliku nie
został zaimportowany. Jego strzałki przechodzą do poprzedniego i następnego problemu w tym
pliku, łącznie z uwagami, a kliknięcie liczb pokazuje lub ukrywa okno Problemy. Gdy
okno Problemy jest otwarte, jego strzałki oraz **Następny problem** / **Poprzedni
problem** zaznaczają też tam problem, do którego dochodzą, a fokus pozostaje w
edytorze. Licznik ukrywa się, gdy panel
kodu jest węższy niż 520 pikseli. Gdy kursor zatrzyma się w wierszu, w którym
serwer może **naprawić błąd**, w marginesie pojawia się czerwona **żarówka** z `!`;
bursztynowa oznacza inne szybkie akcje, łącznie z poprawkami ostrzeżenia.
Kliknij ją, aby zobaczyć listę, którą pokazuje **Akcje kodu** (`C-c l a` w Emacs, `Ctrl+.` w
pozostałych mapach klawiszy, także `Alt+Enter` w IntelliJ), dla jej własnego wiersza.
Refaktoryzacje, akcje źródłowe i Add Javadoc, które serwer oferuje niemal
wszędzie, nie zapalają żarówki, a żarówka znika, gdy tylko edytujesz jej wiersz. W
podziale pokazuje się tylko w widoku, w którym piszesz; karta, do której wracasz, ją
zachowuje; a jej kolory pochodzą z motywu edytora (w Summer Dark, Navy Dark, Fall
Dark i Blacky, których akcentem jest żółty kolor zakładki, żarówka szybkich akcji przyjmuje
kolor tekstu). Obie
można wyłączyć w Ustawienia → Uzupełnianie kodu → Funkcje serwera języka.
**Uzupełnianie** jest scalane z
okienkiem [autouzupełniania](/docs/languages#autocomplete), które zachowuje każdy wiersz
wysłany przez serwer (`os.` w Pythonie wymienia wszystkie składowe modułu). Gdy
serwer nie odpowie po 300 ms, co może się zdarzyć Pyright w bardzo dużym pliku,
okienko pokazuje wiersze, które Editora ma bez niego, z **Oczekiwanie na Pyright…**
(lub nazwą serwera pliku) pod nimi, a odpowiedź serwera je zastępuje,
gdy nadejdzie. Okno narzędzi **Struktura**
buduje konspekt z symboli dokumentu z serwera, z prawdziwymi
rodzajami, ikonami dla każdego rodzaju i sygnaturami metod. Serwer, który wymienia swoje symbole
płasko, jak robi to bash-language-server, ma je zagnieżdżone pod funkcją, która
je zawiera, a zmienna przypisana kilka razy w jednym zakresie jest wymieniona
raz. W pliku `pom.xml` konspekt nazywa to, co serwer XML wymienia tylko według
elementu: `dependency`, `plugin`, `exclusion` lub `extension` według jego
`groupId:artifactId`, a `profile`, `execution`, `repository` lub
`pluginRepository` według jego `id`, więc pięć wierszy „dependency” staje się listą, z której
można wybierać.

Każdy wiersz w oknie Problemy kończy się kodem reguły, gdy serwer go podaje,
na przykład `[SC2086]` (ale nie liczbowymi identyfikatorami problemów jdtls, które nigdzie
nie prowadzą). Kliknij wiersz prawym przyciskiem, aby wybrać **Otwórz dokumentację reguły**,
co otwiera stronę reguły (ShellCheck łączy każdy kod ze swoją wiki), lub
**Kopiuj kod**, co umieszcza kod w schowku.

Uzupełnianie Javy reaguje od razu po dostępie do składowej, a uzupełnianie
identyfikatorów zaczyna po krótkiej przerwie. Jego okienko dokumentacji pokazuje Javadoc elementu;
typy wykluczone na karcie Funkcje serwera języka (**Wykluczone z importu i uzupełniania (Java)**: lista z vscode-java,
`sun.*`, `com.sun.*`, `jdk.*` i podobne, a domyślnie także `java.awt.*`) nie są
oferowane, importowane ani wymieniane przez Przejdź do symbolu i Szukaj wszędzie; statyczne metody JUnit i Mockito,
takie jak `assertEquals` i `mock`, są oferowane bez importu, który
jest potem dodawany; a w argumencie lub przypisaniu oferuje też łańcuch wywołań, który
daje oczekiwany typ, taki jak `Collectors.toList()` wewnątrz `collect(`.
Lista dopasowuje to, co wpisujesz, do nazwy, a nie do listy parametrów. Enter i Tab przyjmują zaznaczony element bez
wstawiania dodatkowo nowego wiersza lub wcięcia; kompletne listy wyników są filtrowane lokalnie,
a nieaktualne żądania są anulowane, gdy piszesz dalej. Przeciążenia pozostają
odrębne, znaki zatwierdzające i zakresy serwera są respektowane, a uzupełnianie
metod wykorzystuje nawiasy już obecne w pliku, zanim poprosi o pomoc dotyczącą
sygnatury. Automatyczne importy mogą bezpiecznie podążać za dalszym pisaniem i pozostają zgrupowane z
uzupełnieniem przy cofaniu i ponawianiu; odpowiedź, której nie da się już przenieść na nowy tekst, jest
porzucana, zamiast zmieniać nowszy tekst.

**Inteligentne uzupełnianie typów** (Edycja → Inteligentne uzupełnianie typów; Ctrl+Shift+Space w
mapach klawiszy IntelliJ) otwiera listę tylko z tym, co pasuje do typu, którego kod oczekuje
przy kursorze, a pasek stanu podaje ten typ. Editora odczytuje typ z:

- deklaracji (`String s = `);
- przypisania, używając typu, z jakim zadeklarowano nazwę;
- `return`, używając typu zwracanego metody;
- warunku (`if (`, `while (`, po `&&`, `||` lub `!`), który oczekuje
  `boolean`;
- argumentu wywołania, używając parametru, który pokazuje pomoc dotycząca sygnatury, w każdym
  przeciążeniu, którym może być wywołanie: `System.out.println(` oferuje `int` oraz
  `char[]`, a pasek stanu podaje pozostałe typy.

Zmienna typu metody generycznej przyjmuje typ zadeklarowany w wierszu, dopasowany
do typu zwracanego metody: `List<String> l = List.of(` oczekuje `String`,
a `String[] a = names.toArray(` oczekuje `String[]`. Wewnątrz argumentu innego wywołania
(`names.contains(requireNonNull(`) pozostaje otwarta.

Lista zachowuje pola, zmienne i metody pasującego typu, `null` dla
obiektu oraz `true` i `false` dla wartości logicznej. Po `new` zachowuje
klasy, które implementują typ (`ArrayList` dla `List`). Twoja własna klasa,
która implementuje lub rozszerza oczekiwany typ, też zostaje, bo jdtls klasyfikuje ją
jako dopasowanie. Tam gdzie kod nie oczekuje żadnego konkretnego typu, otwiera się pełna lista, a
pasek stanu o tym mówi.

**Podpowiedzi w wierszu** (tekst-widmo) pochodzą z serwera, który je oferuje, takiego jak
serwer języka Copilot (LSP 3.18 `textDocument/inlineCompletion`). Po
krótkiej przerwie w pisaniu podpowiedź serwera pojawia się wyciszonym tekstem przy
kursorze; podpowiedź obejmująca kilka wierszy pokazuje pozostałe wiersze pod wierszem kursora,
nad znajdującymi się tam wierszami, dopóki nie zostanie przyjęta lub odrzucona. Nic z niej nie trafia do
pliku, dopóki jej nie przyjmiesz: zapis, cofanie i problemy pozostają nietknięte.

| Akcja | Polecenie | Klawisz |
| --- | --- | --- |
| Przyjmij podpowiedź | — | Tab |
| Odrzuć ją | — | Escape |
| Przyjmij jej następne słowo | `edit.inlineCompletion.acceptWord` | Ctrl+Right (macOS: Option+Right) |
| Następna / poprzednia podpowiedź | `edit.inlineCompletion.next` / `.previous` | Alt+] / Alt+[ |
| Poproś teraz | `edit.inlineCompletion` | mapy klawiszy VS Code: Alt+\ |
| Włącz lub wyłącz je | `view.toggleInlineCompletion` | (paleta) |

Tab przyjmuje podpowiedź tylko wtedy, gdy jest widoczna; w przeciwnym razie wcina, rozwija
fragment kodu lub przyjmuje wiersz listy uzupełnień, jak dotąd. Gdy lista uzupełnień jest
otwarta, jej wiersz jest wysyłany razem z żądaniem, a lista zachowuje Tab i Enter. Tekst, który wpisujesz, a który
pasuje do podpowiedzi, zostawia resztę widoczną; cokolwiek innego ją porzuca, a każde
naciśnięcie klawisza anuluje żądanie w drodze. Przyjęta podpowiedź zastępuje tekst,
który według serwera przepisuje (automatycznie zamknięty `)`, zakryty, gdy widmo
jest widoczne), rozwija się jako fragment kodu, gdy nim jest, a potem uruchamia
polecenie uzupełniające serwera. W trybie Vim pokazuje się tylko w trybie wstawiania. Wyłącz ją przez
**Podpowiedzi w wierszu (tekst-widmo) od serwera języka** w Ustawienia → Uzupełnianie
kodu; gdy serwer pliku je oferuje, zastępują tam
[uzupełnianie AI w wierszu](/docs/ai).

Okno Problemy ma przełącznik **Otwarte pliki / Cały projekt**
(`lsp.toggleProjectProblems`), a także polecenie **Zbuduj projekt**
(`lsp.buildWorkspace`), które ponownie kompiluje projekt Java i wypełnia okno; mówi,
gdy budowanie znalazło błędy. Gdy wybrane są **Otwarte pliki**, problemy pochodzą tylko
z plików, które masz otwarte, więc błąd kompilacji w pliku, którego nie dotykałeś,
nie jest wymieniany. Otwarte pliki to ustawienie domyślne, więc okno wymienia więcej tylko wtedy, gdy o to
poprosisz. Gdy wybrany jest **Cały projekt**, zapisanie pliku Java uruchamia ciche
budowanie przyrostowe, więc błąd w zamkniętym pliku znika, gdy tylko jego przyczyna zostanie usunięta.
Przy Otwartych plikach to samo budowanie uruchamia się, gdy otwarty jest inny plik projektu, w
tym oknie lub w innym z tym samym projektem, więc
plik wywołujący metodę, której nazwę właśnie zmieniłeś gdzie indziej, od razu pokazuje błąd.

W Pythonie **Cały projekt** sprawia, że Pyright sprawdza każdy plik Python
projektu, otwarty czy nie, co w dużym projekcie może chwilę potrwać; **Otwarte pliki**
sprawia, że sprawdza tylko otwarte. **Zbuduj projekt** na pliku Python przełącza
okno Problemy na Cały projekt i mówi o tym na pasku stanu.

Serwer języka, który na żądanie zgłasza cały swój projekt (diagnostyka obszaru roboczego
LSP, oferowana przez serwery takie jak basedpyright, vtsls i Roslyn), wypełnia
**Cały projekt** w ten sam sposób: pliki są wymieniane w miarę ich sprawdzania przez serwer,
zapis ponownie pyta o to, co zmienił, a **Zbuduj projekt** na jednym z jego plików
pyta od nowa. Otwarty plik zachowuje problemy, które serwer podaje dla jego bieżącego
tekstu. Na serwer wymienianych jest najwyżej 5000 plików z problemami.

Problemy dotyczące projektu, a nie pliku, takie jak wersja JDK, której oczekuje
budowanie, a której komputer nie ma, są zgłaszane po zaimportowaniu projektu Maven lub Gradle:
podawane w wierszu stanu i wymieniane w oknie Problemy w obu
zakresach.
