---
title: "Mapa projektu: czytanie kodu"
description: "Struktura pliku na mapie, czytanie kodu w kartach, podążanie za definicjami, wywołującymi i testami, hierarchie, problemy i debugger."
source: 0c5e8092f569
---

Część [Mapy projektu](/docs/project-map): co mapa pokazuje wewnątrz pliku oraz karty, które czytają jego kod i za nim podążają.

## Struktura pliku

Plik w języku, który okno narzędzi **Struktura** potrafi przedstawić w konspekcie (Java, Python,
JavaScript i TypeScript, Go, Kotlin, nagłówki Markdown, Typst, żądania
`.http`, Clojure, YAML, pliki Dockerfile, pliki Makefile, pliki pom Mavena i inne), ma
**ikonę Struktury**, trzy schodkowe linie, tuż przed okiem. Kliknij ją, aby otworzyć
**kolumnę struktury** obok pliku: jego deklaracje, w kolejności, w jakiej są
napisane, tak jak wyświetla je okno narzędzi Struktura.

- Deklaracja, która zawiera inne, na przykład składowe klasy lub podsekcje
  nagłówka, ma własny szewron i otwiera kolejną kolumnę, jak folder.
- Plik z jedną klasą najwyższego poziomu od razu otwiera składowe tej klasy.
- Kliknij ikonę ponownie albo **×** kolumny, aby ją zamknąć.

**Kliknij deklarację**, aby otworzyć kartę podglądu **tylko z jej wierszami**: jej blokiem,
z komentarzem dokumentującym i adnotacjami napisanymi nad nim. Jej numery wierszy są
numerami samego pliku, w bursztynowym kolorze, którego edytor używa dla zawężonego pliku, a tytuł
karty podaje nazwę deklaracji z typami parametrów, na przykład
*App.java › add(int, int)*, więc przeciążenia łatwo odróżnić. W karcie:

- **Otwórz** otwiera plik zawężony do bloku deklaracji.
- **Otwórz zawężone**, w menu kontekstowym karty, robi to samo, tak jak przełącznik
  okna narzędzi Struktura
  [Zawęź do obszaru zwinięcia](/docs/editing#the-emacs-editing-model).

Własne menu kontekstowe wiersza deklaracji ma **Podgląd**, **Otwórz przy
deklaracji** i **Otwórz zawężone**; potem pytania Mapy o nią (Pokaż
odwołania, wywołujących, wywoływane, implementacje, nadtypy lub podtypy jako karty,
Przejdź do definicji typu, Przejdź do metody nadrzędnej, **Pokaż hierarchię wywołań**, **Pokaż
hierarchię typów** i **Graf symboli**, zobacz [Podążanie za kodem](#following-the-code));
**W edytorze** ▸; oraz **Powiązany test / testowany element**, **Historia deklaracji** i
**Pokaż historię Git**.

**Liczba użyć.** Wiersz metody, klasy lub pola, w kolumnach Struktura Mapy
i w kolumnie karty, mówi, ile razy jest używany (*12 użyć*, *brak użyć*), tak jak
robi to code lens edytora. Liczby pochodzą z serwera języka, który już działa
dla pliku (Mapa nigdy go nie uruchamia), i aktualizują się chwilę po tym, jak
przestaniesz pisać. Bez serwera wiersz nie pokazuje liczby.

**Znaczniki nadpisań.** Gdy liczba użyć wiersza jest znana, ten sam serwer jest pytany,
czy metoda lub typ coś nadpisuje lub rozszerza (**↑**) i czy
jest nadpisywany, implementowany lub rozszerzany gdzie indziej (**↓**), tak jak oznacza to
margines IntelliJ; strzałki stoją przed liczbą, a podpowiedź wiersza mówi,
o które chodzi. Przejdź do metody nadrzędnej i Pokaż implementacje jako karty w menu wiersza
prowadzą tam. Pytanie dotyczy tylko metod, funkcji i typów, pierwszych 40 w
pliku.

Przyciski **‹ ›** karty deklaracji albo `Alt+Page Up` / `Alt+Page Down` pokazują
poprzednią lub następną deklarację tego samego pliku w tej samej karcie. **Pokaż w
strukturze**, w podmenu **Karta** ▸ menu karty, zaznacza deklarację w
kolumnie Struktura pliku, otwierając kolumnę, jeśli jest zamknięta.

Kilka deklaracji jednego pliku może być otwartych obok siebie, w granicach
limitu ośmiu kart. Kolumny i karty podążają za twoimi edycjami:

- Karta podąża za swoją deklaracją, gdy wiersze nad nią się przesuwają lub zmienia się jej
  sygnatura. Karta, której deklarację usunięto, zachowuje ostatnie wiersze i mówi
  o tym.
- Plik otwarty w karcie edytora jest odczytywany z niezapisanego tekstu, z użyciem
  symboli serwera języka, gdy okno narzędzi Struktura je ma.
- Gdy dla języka pliku już działa serwer języka, kolumny
  Struktura używają jego konspektu nawet dla plików, których nie otwierałeś. Mapa
  nigdy nie uruchamia w tym celu serwera i używa własnego konspektu, gdy żaden nie
  działa.
- Zamknięty plik jest odczytywany ponownie, gdy zmieni się na dysku.

Kolumny struktury są uwzględniane przy drukowaniu mapy i nie są
zapamiętywane po ponownym uruchomieniu Editory.

Konspekty trzymają się konwencji danego języka, tutaj i w oknie narzędzi
Struktura:

- Pliki **Go** są wyświetlane tak, jak wyświetla je gopls: metody według odbiorcy
  (`(*Kubelet).Run`) pod swoim typem, pola struktur, metody interfejsów i
  stałe, stała z typem pod swoim typem. Listy parametrów są pokazywane jako `(…)`.
- Pola **Java** są wyświetlane, a klasa Java lub Kotlin, której nagłówek zawija się do
  wiersza `extends` lub `implements`, nadal zawiera swoje składowe. Adnotacje Kotlin
  nie są wyświetlane jako typy.
- **Skrypty Gradle Kotlin** (`*.gradle.kts`) wyświetlają swoje bloki `plugins`,
  `dependencies` i bloki zadań.
- Karta klucza **YAML** pokazuje cały jego blok lub listę. **Pliki Dockerfile** są
  przedstawiane według etapów budowania, a cel **Makefile** zdefiniowany w kilku gałęziach
  jest opisany numerem wiersza i obejmuje swoją recepturę. Jednowierszowe składowe, reguły CSS oraz
  żądanie `.http` z nagłówkami i treścią też są wyświetlane.

Kolumna struktury odczytuje pliki do **4 MB**, więc nawet bardzo duży plik źródłowy
wyświetla wszystkie swoje deklaracje, a karta deklaracji pokazuje własne wiersze nawet
poza limitem wyświetlania karty całego pliku. Większy plik informuje, że przedstawiono
tylko jego początek.

### Kolumna Struktura karty

**Karta podglądu też ma kolumnę Struktura.** Gdy plik karty można
przedstawić w konspekcie, jej pasek tytułu ma przycisk **Struktura**, przed **Notatki**. Przykleja on
deklaracje pliku obok karty jako wciętą listę, pokolorowaną tak, jak koloruje je
edytor.

Kolumna należy do karty: działa nawet wtedy, gdy wiersz pliku jest odfiltrowany
lub przewinięty poza mapę, przesuwa się, powiększa i zamyka razem z kartą i nie
wlicza się do ośmiu kart. Zawsze stoi po prawej stronie karty, więc
deklaracje czyta się dalej po kodzie; otwarta na karcie przy prawej krawędzi sprawia, że
karta najpierw przesuwa się w lewo, aby zrobić jej miejsce. Jest tylko tak szeroka, jak potrzebują
widoczne wiersze, od 200 do 360 pikseli, więc długa nazwa wewnątrz zamkniętego wiersza
jej nie poszerza; otwarcie lub zamknięcie wiersza ponownie ją dopasowuje.

- **Kliknij deklarację** albo naciśnij na niej `Enter`, aby otworzyć ją we własnej
  karcie, na prawo od kolumny, na wysokości jej wiersza i połączonej z nim. Gdy
  nie ma tam miejsca, karta pliku przesuwa się w lewo, aby je zrobić.
- **Shift+kliknięcie** lub `Shift+Enter` przewija zamiast tego kartę pliku do deklaracji
  i podświetla jej wiersze.
- Karta deklaracji podąża za kolumną Struktura, z której ostatnio ją otwarto. Jeśli
  kolumna Struktura pliku na mapie też jest otwarta, kliknięcie tam tej samej
  deklaracji przenosi jej kartę obok tamtej kolumny, z łącznikiem od tamtego
  wiersza; kliknięcie jej w kolumnie karty przenosi ją z powrotem. Przypięta karta zostaje
  tam, gdzie jest, i przesuwa się tylko jej łącznik.
- Z klawiatury klawisz okna narzędzi Struktura (`Alt+7` w mapach klawiszy Emacs i
  IntelliJ, `⌘7` w IntelliJ w macOS) albo **Karta** ▸ **Pokaż strukturę tego
  podglądu** w menu karty otwiera kolumnę i przenosi do niej
  klawiaturę; ten sam klawisz wraca do karty. Strzałki oraz `C-n`,
  `C-p`, `C-f` i `C-b` poruszają się po kolumnie, jej menu kontekstowe to menu
  wiersza deklaracji, a `Escape` lub jej **×** ją usuwa.

## Czytanie kodu w karcie

Karta kodu czyta się jak edytor. Pokazuje semantyczne
podświetlanie i podpowiedzi wstawiane (inlay hints) serwera języka oraz przypina nagłówki klasy lub metody, do której
przewinąłeś, tak jak robi to [przypięte przewijanie](/docs/code-navigation#sticky-scroll);
każde z nich podlega swojemu ustawieniu edytora.

- **Margines.** Obok każdego numeru wiersza karta pokazuje punkt przerwania,
  zakładkę i pasek zmian Git danego wiersza oraz **▶** przy teście JUnit lub metodzie Java `main`,
  która go uruchamia, tak jak robi to margines edytora. Każda kolumna pojawia się tylko
  wtedy, gdy plik ma w niej coś do pokazania, a karta deklaracji oznacza
  własne wiersze pliku.
- **Punkty przerwania.** Kliknij w kolumnie punktów przerwania, aby ustawić lub usunąć
  punkt przerwania, niezależnie od tego, czy plik jest otwarty w karcie edytora; działająca sesja debugowania
  dowiaduje się o tym od razu. *Mapa projektu: Przełącz punkt przerwania w karcie*
  (`projectMap.cardToggleBreakpoint`) i *Mapa projektu: Uruchom z marginesu karty*
  (`projectMap.cardRun`) robią to samo w wierszu kursora.
- **Problemy.** Gdy dla pliku działa serwer języka, karta podkreśla
  jego błędy i ostrzeżenia tak jak edytor, a jej wiersz stanu je liczy;
  karta deklaracji pokazuje tylko te ze swojej deklaracji. Zatrzymaj wskaźnik myszy na tekście,
  aby zobaczyć tamtejsze problemy, a na nazwie jej dokumentację.
- **Poruszanie się.** Klawisze twojej mapy klawiszy przesuwają kursor karty, nigdy
  edytora. Przejdź do wiersza (`nav.goToLine`) otwiera mały pasek pod tytułem
  karty, numerowany tak, jak plik numeruje swoje wiersze, więc karta deklaracji zachowuje
  numery wierszy swojego pliku; pasujący nawias oraz Początek / Koniec definicji
  też działają.
- **Zwijanie.** Karta zwija się tak jak edytor, aby zmieścić więcej pliku:
  margines ma szewrony edytora (▾ otwarte, ▸ zwinięte; kliknij jeden, aby przełączyć jego
  blok), a klawisze Przełącz zwinięcie, Zwiń, Rozwiń, Zwiń wszystko i Rozwiń wszystko twojej mapy klawiszy
  działają na kartę (`view.toggleFold`, `view.fold`, `view.unfold`,
  `view.foldAll`, `view.unfoldAll`). **Zwiń ciała** (z menu karty lub przez Zwiń
  wszystko) zwija ciała — metody klasy, funkcje skryptu — i pozostawia
  otwartą otaczającą je deklarację, więc zostaje kształt kodu;
  **Rozwiń wszystko** otwiera je ponownie. Zatrzymanie debuggera wewnątrz zwiniętego ciała otwiera
  to zwinięcie.
- **Skoki.** W karcie pliku `Alt+Page Up` / `Alt+Page Down` przenoszą kursor
  do deklaracji przed nim lub po nim. Następny problem i Poprzedni problem
  (`lsp.nextProblem`, `lsp.previousProblem`) przechodzą przez problemy karty.
  Gdy kursor stoi na nazwie, jej pozostałe użycia w karcie są podświetlone.
- **Kopiowanie.** Klawisze Kopiuj i Zaznacz wszystko twojej mapy klawiszy (`M-w` i `C-x h` w
  Emacs, Ctrl+C i Ctrl+A (⌘C, ⌘A) w pozostałych) działają w karcie. **Kopiuj** w menu karty kopiuje
  zaznaczenie albo cały tekst (**Kopiuj wszystko**), gdy nic nie jest zaznaczone.

**Menu kontekstowe karty** zawiera, w kolejności:

- Kopiuj, Zaznacz wszystko, **Znajdź w karcie…** i **Przejdź do wiersza…**, potem **Zwiń
  ciała** i **Rozwiń wszystko**, gdy tekst karty da się zwinąć (karta deklaracji
  stawia na początku **Otwórz zawężone**);
- pytania o kod: **Przejdź do definicji** i **Pokaż odwołania jako karty**, podmenu
  **Nawigacja** ▸ (Przejdź do deklaracji, Przejdź do definicji typu, Pokaż
  implementacje jako karty, Przejdź do metody nadrzędnej), podmenu **Hierarchia** ▸
  (Pokaż wywołujących, wywoływane, nadtypy i podtypy jako karty, Pokaż hierarchię
  wywołań, Pokaż hierarchię typów i Graf symboli), **Szybka dokumentacja** i
  **W edytorze** ▸;
- **Powiązany test / testowany element**, **Zależności**, podmenu **Git** ▸
  (Historia deklaracji, Pokaż historię Git, Adnotuj, Kopiuj stałe łącze), Dodaj
  zakładkę i Dodaj notatkę osobistą;
- podmenu **Karta** ▸ (kolumna Struktura karty, Poprzednia i Następna
  deklaracja, Pokaż w strukturze, Przypnij kartę, Przenieś na wolne miejsce).

Wiersz, na który język pliku nie potrafi odpowiedzieć, na przykład Pokaż wywołujących w `pom.xml`,
jest wyszarzony, a jego podpowiedź mówi dlaczego.

## Podążanie za kodem

Nawigacja po kodzie edytora działa wewnątrz kart Mapy i odpowiada kartami
obok nich, bez opuszczania Mapy: Przejdź do definicji (i Podejrzyj definicję),
Przejdź do deklaracji, Przejdź do definicji typu, Przejdź do implementacji, Przejdź do metody
nadrzędnej, Znajdź użycia, Hierarchia wywołań i Hierarchia typów.

- **Pytaj**, wpisując klawisze swojej mapy klawiszy w karcie (`lsp.gotoDefinition`,
  `lsp.findReferences` i pozostałe), z menu karty lub wiersza deklaracji
  albo klikając nazwę z `Ctrl` (`⌘`+kliknięcie w macOS). Gdy wiersz
  deklaracji jest zaznaczony, te same klawisze pytają o tę deklarację.
- **Odpowiedzi** są kartami, każda połączona z kartą, z której pochodzi, opisaną
  krawędzią (*definicja*, *implementuje*, *rozszerza*, *wywołuje*…). Klawiatura podąża za
  definicją do jej karty, a [Wstecz i Naprzód](/docs/project-map#finding-your-way) przechodzą
  między kartami, za którymi podążałeś.
- **Szybka dokumentacja** (`lsp.hover`) pokazuje informację po najechaniu z serwera języka nad
  kartą. **Zachowaj jako kartę**, pod dokumentacją, zostawia ją na mapie jako kartę
  Dokumentacja obok kodu, więc pozostaje w zasięgu wzroku, gdy czytasz dalej;
  **Zachowaj dokumentację jako kartę** w menu karty
  (`projectMap.keepDocumentation`) robi to samo w jednym kroku. Naraz otwarta jest
  jedna karta Dokumentacja: zachowanie dokumentacji innej nazwy
  ją wypełnia. Escape lub jej × ją zamyka.
- **Kto odpowiada.** Odpowiada serwer języka, który już działa dla
  języka, nawet dla plików bez karty edytora, a edytor zostaje tam, gdzie
  jest. Bez niego Przejdź do definicji znajduje deklaracje tej nazwy.
- **Jedna karta na łańcuch kroków.** Tak jak
  [karta podglądu](/docs/code-navigation#preview-tabs) edytora, karta otwarta przez Przejdź do
  definicji, deklaracji, definicji typu lub metody nadrzędnej jest podglądem, z
  tytułem pisanym kursywą. Następne Przejdź do z niej otwiera się w miejscu, gdzie stała, i
  ją zastępuje, więc łańcuch kroków utrzymuje w widoku jedną kartę. Przypnij, przeciągnij lub zmień rozmiar
  podglądu, aby go zachować.
- **Do bibliotek.** W projekcie Java definicja, wywołujący lub nadtyp w
  JDK lub zależności otwiera źródło tej klasy jako kartę, tak jak robią to
  karty bibliotek edytora. Jest podświetlona, ma konspekt i można ją przeszukiwać jak każdą inną
  kartę, i informuje, że jest źródłem biblioteki; jej **Otwórz** otwiera kartę biblioteki edytora
  dla tej klasy.
- **W edytorze** ▸, w menu karty i wiersza deklaracji, uruchamia Przejdź do
  definicji, Znajdź użycia, Przejdź do implementacji, Hierarchię typów i Hierarchię
  wywołań zamiast tego w edytorze, w tym miejscu, przenosząc okno edytora
  na wierzch.
- **Przejdź do pliku i Przejdź do symbolu.** Wpisane w oknie Mapy wyszukiwarka plików
  (`file.find` lub `nav.gotoFile`; `Ctrl+P` w VS Code, `Ctrl+Shift+N` w IntelliJ, `C-x C-f` w
  Emacs) oraz Przejdź do symbolu w obszarze roboczym (`lsp.gotoSymbol`) otwierają się nad Mapą, a
  to, co wybierzesz, otwiera się tam jako karta, z zaznaczoną nazwą. Wyszukiwarka zaczyna w
  folderze karty, w której jesteś, Przejdź do symbolu pyta serwer języka tej karty,
  a Wstecz wraca do karty, z której przyszedłeś. Bez serwera
  języka Przejdź do symbolu uruchamia zamiast tego wyszukiwanie `@name` na Mapie.

### Wywołujący, odwołania i wywoływane jako karty

Aby zobaczyć, gdzie deklaracja jest używana, kliknij ją prawym przyciskiem, albo nazwę w karcie, i
wybierz **Pokaż wywołujących jako karty**, **Pokaż odwołania jako karty**, **Pokaż
implementacje jako karty** lub **Pokaż podtypy jako karty**. **Pokaż wywoływane jako
karty** (`projectMap.showCallees`, któremu możesz przypisać klawisz) otwiera kartę dla
każdej deklaracji, którą funkcja wywołuje, z hierarchii wywołań
serwera języka, z liczbą miejsc wywołania na krawędzi.

- Znalezione miejsca otwierają się jako karty wokół niej, każda połączona z nią krawędzią, która
  mówi jak: *wywołuje*, *odwołuje się* lub *po nazwie*. Każda otwiera się przy wywołaniu lub użyciu,
  z zaznaczoną nazwą.
- Otwiera się do sześciu (o dwie mniej niż ⋯ → **Maksymalna liczba otwartych kart**), najpierw kod najbliższy deklaracji, testy na końcu, a
  plakietka **+N więcej** na karcie przechowuje resztę. Gdy przypięte karty nie zostawiają miejsca,
  pozostałe miejsca też trafiają pod plakietkę, a wiersz stanu o tym mówi.
- Zamknięcie karty, z której pytano, zamyka karty, które otworzyła, poza przypiętymi,
  a przejście nią do innej deklaracji kończy jej pytanie.
- Gdy żaden serwer nie działa albo zawiedzie lub nie odpowie na czas, Editora
  dopasowuje zamiast tego nazwę w plikach projektu: te krawędzie są przerywane i
  mówią *po nazwie*, a wiersz stanu mówi dlaczego.

Plakietka **+N więcej** otwiera obok karty listę z **każdym miejscem**,
pogrupowanym według pliku, każde z tekstem swojego wiersza; miejsca, które mają kartę, są
oznaczone. Pisz, aby filtrować według pliku lub tekstu, i odznacz **Testy**, aby pominąć pliki
i foldery testowe. `Enter` lub dwukrotne kliknięcie otwiera miejsce jako kartę dokładnie w tym
wierszu. *Mapa projektu: Pokaż wszystkie miejsca* (`projectMap.allPlaces`) otwiera
listę z klawiatury.

### Testy, historia i foldery

- **Powiązany test / testowany element**, w menu wiersza pliku i karty, znajduje
  test pliku albo klasę, którą test testuje, i pokazuje ją na Mapie; gdy jest
  kilka, wybierasz jeden.
- **Pokaż historię Git** w podmenu **Git** ▸ karty pokazuje dziennik pliku. Menu
  folderu ma Git ▸ **Pokaż historię Git**,
  [dziennik Git](/docs/git#git-log) tego folderu.
- **Znajdź w folderze…**, w menu folderu, przeszukuje tekst folderu na
  Mapie (zobacz [Wyszukiwanie na mapie](/docs/project-map#searching-the-map)); w drzewie Projekt
  otwiera [Znajdź w plikach](/docs/navigation#find-in-files) dla tego folderu.

## Hierarchie i Graf symboli

**Pokaż hierarchię wywołań** i **Pokaż hierarchię typów**, w menu karty lub
wiersza deklaracji, albo Hierarchia wywołań i Hierarchia typów wpisane tam
(`lsp.callHierarchy`, `lsp.typeHierarchy`), otwierają **drzewo** obok karty.
Zaczyna się od wywołujących (lub, dla typu, jego podtypów); otwórz wiersz, aby zobaczyć jego
własnych wywołujących, poziom po poziomie, tak głęboko, jak chcesz.

- Działa z serwerem języka, a dla wywołujących także bez niego, dopasowując
  nazwy.
- Funkcja, która wywołuje samą siebie przez inne, jest oznaczona *(rekurencyjna)*, zamiast
  powtarzać się w nieskończoność.
- Przycisk **⇄** (`projectMap.hierarchyFlip`) odwraca drzewo:
  wywołujący ⇄ wywoływane, podtypy ⇄ nadtypy.
- `Enter` lub dwukrotne kliknięcie otwiera deklarację tego wiersza jako kartę, a Wstecz
  wraca tam, gdzie byłeś; `Escape` zamyka drzewo.

**Graf symboli** (`projectMap.showSymbolGraph`), w menu karty lub wiersza
deklaracji, otwiera kartę z metodą lub klasą pośrodku: to, co ją wywołuje,
po lewej, to, co ona wywołuje, po prawej, typy, które rozszerza lub implementuje,
powyżej, a te, które ją rozszerzają lub implementują, poniżej. `Enter` na dowolnym z nich
przenosi tam graf (**Pokaż jego graf**), więc możesz wędrować po kodzie;
`Backspace` wraca. Naciśnij środek albo wybierz **Otwórz jako kartę**, aby otworzyć jego
kartę. Naraz otwarta jest jedna karta Grafu symboli.

## Problemy na mapie

Pliki z błędami lub ostrzeżeniami oraz foldery, które je zawierają, są oznaczone na
mapie czerwoną lub bursztynową kropką i kolorowymi nazwami, tak jak wyświetla je okno Problemy;
ich podpowiedź mówi, ile ich jest. Plakietka **Problemy** w wierszu filtrów
(`projectMap.filterProblems`) je wyróżnia. Następny problem i Poprzedni problem
(`lsp.nextProblem`, `lsp.previousProblem`) wpisane na mapie przechodzą przez problemy
całego projektu, otwierając kartę każdego z nich; wpisane w karcie przechodzą
najpierw przez problemy tej karty.

## Wyjaśnij przez AI

Przy skonfigurowanym [dostawcy AI](/docs/ai) **Wyjaśnij przez AI** w menu karty kodu
(`projectMap.explainWithAi`) wysyła kod, który pokazuje karta — cały plik
albo wiersze jednej deklaracji — a wyjaśnienie spływa do
karty Dokumentacja obok niej, zatytułowanej *Wyjaśnienie*, z dostawcą i modelem
na końcu. **Wyjaśnij folder przez AI** w menu wiersza folderu
(`projectMap.explainFolderWithAi`) wysyła listę zawartości folderu i pierwsze
16 KB jego tekstowego README (`README.pdf` lub obraz są pomijane) i wyjaśnia,
do czego służy folder. Sekrety w wysyłanej treści są najpierw ukrywane, tak jak robią to
[Działania AI](/docs/ai#what-leaves-your-machine). Bez dostawcy oba wiersze są wyszarzone
i mówią dlaczego. Zaszyfrowany plik nigdy nie jest wysyłany.

## Pokrycie testami na mapie

Gdy [pokrycie kodu](/docs/test-runner#code-coverage) jest włączone i znaleziono
raport, każdy plik i folder mapy, o którym mówi raport, ma cienki
pasek wzdłuż górnej krawędzi: zielony dla części jego wierszy, które uruchomiły testy, czerwony
dla reszty. Folder sumuje pliki pod sobą. Podpowiedź podaje
procent i liczby wierszy, tak jak pasek stanu dla aktywnego pliku. Margines
karty ma pasek pokrycia edytora obok numerów wierszy, wyblakły
tak, jak edytor go wygasza, gdy plik zmienił się po raporcie. W zaznaczonym
wierszu część „uruchomione” paska i kropka TODO są rysowane w kolorze tekstu wiersza,
więc nadal są widoczne na akcencie. Mapa
znajduje pliki raportu w samym projekcie (raport JaCoCo nazywa je według
pakietu), pomijając to, co pomija `.gitignore`, i podąża za nowym raportem.

## TODO na mapie

Pliki z komentarzami TODO oraz foldery, które je zawierają, mają małą kropkę w kolorze akcentu
w górnym rogu ikony; ich podpowiedź mówi, ile ich jest. To znaleziska
[okna TODO](/docs/todo): Mapa skanuje cały projekt, gdy jest
pokazywana, a chwilę po zapisaniu, utworzeniu lub usunięciu pliku pod nią odczytuje
ponownie tylko pliki folderów, które się zmieniły. Okno TODO, gdy jest otwarte,
pokazuje tę samą odpowiedź, a jego Odśwież ponownie skanuje cały projekt. Plakietka **TODO** w
wierszu filtrów (`projectMap.filterTodos`) je wyróżnia. Następne TODO i Poprzednie
TODO (`todo.next`, `todo.previous`) wpisane na mapie przechodzą przez TODO całego
projektu, otwierając kartę każdego z nich, a wiersz stanu pokazuje wiersz
TODO. Przy wyłączonym wyróżnianiu TODO Mapa niczego nie oznacza.

## Beany Springa na mapie

W projekcie [Spring Boot](/docs/spring-boot) pliki deklarujące beany Springa
mają małą zieloną kropkę w lewym dolnym rogu ikony. Podpowiedź pliku wymienia
jego beany według stereotypu, na przykład `@Controller OrderController (GET /orders)`.
Podpowiedź folderu mówi, ile beanów zawiera. Plakietka **Spring** w
wierszu filtrów (`projectMap.filterSpring`) je wyróżnia. Pojawia się dopiero wtedy, gdy
projekt ma beany.

Przy włączonym **Pokaż zależności zaznaczenia** pliki, do których bean jest wstrzykiwany,
liczą się jako używane, a pliki, których beany go wstrzykują, jako używające. Spring wiąże
według typu, więc implementacja wstrzykniętego interfejsu i klasa w tym samym
pakiecie też się liczą, bez importu.

Beany pochodzą z indeksu serwera Spring Boot. Mapa pyta o nie, gdy
jest pokazywana, chwilę po zapisaniu, utworzeniu lub usunięciu pliku pod nią
oraz zawsze, gdy serwer mówi, że jego indeks projektu się zmienił: gdy odczyta
projekt i po każdym zapisanym przez ciebie pliku Java. Pyta tylko serwer, który już
działa dla projektu, więc gdy nie jest jeszcze otwarty żaden plik Java projektu, nic
nie jest oznaczone; beany pojawiają się, gdy któryś zostanie otwarty, a serwer odczyta
projekt.

## Podążanie za debuggerem

Gdy sesja debugowania zatrzymuje się, a okno Mapy jest otwarte, Mapa otwiera kartę
metody, w której się zatrzymała, oznacza wiersz bursztynowym wierszem wykonania
i strzałką edytora (czerwonymi przy wyjątku) i pokazuje obok **Stos wywołań**.

- Kliknij tam ramkę albo naciśnij `Enter`, aby pokazać ją w debuggerze; karta
  podąża za nią.
- Przy wyłączonym **Pokazuj wywołujących jako karty** każdy krok zastępuje kartę zatrzymania tam, gdzie
  stała, chyba że ją przypiąłeś, przesunąłeś lub zmieniłeś jej rozmiar.
- Mapa przesuwa widok do karty, ale zostawia klawiaturę tam, gdzie jest.
- Metody, które ją wywołały, też dostają karty, do czterech ramek twojego projektu:
  każda otwiera się obok karty metody, którą wywołała, z wywołaniem oznaczonym na szaro,
  ze strzałką do tej karty (przerywaną, gdy pomiędzy leży kod biblioteki).
- Karta każdej ramki pokazuje wartości jej zmiennych lokalnych na końcach
  wierszy, tak jak edytor podczas wstrzymania.
- Karta, którą krok zostawia za sobą, pozostaje jako *wcześniejsze zatrzymanie*: przygaszona, z
  przerywaną ramką, z szarym wierszem i wartościami takimi, jakie były wtedy. Zostają trzy
  najnowsze; starsza zamyka się, chyba że ją przypiąłeś, przesunąłeś lub zmieniłeś jej rozmiar.
- Wznowienie usuwa żywe oznaczenia i wartości; wcześniejsze zatrzymania zostają. Gdy
  sesja się kończy (Zatrzymaj albo zakończenie programu), jej wcześniejsze zatrzymania i karty wywołujących
  też znikają.
- Wyłącz karty wywołujących przez ⋯ → **Pokazuj wywołujących jako karty**
  (`projectMap.toggleCallerCards`).
- Wyłącz to wszystko przez ⋯ → **Podążaj za debuggerem**
  (`projectMap.toggleFollowDebugger`). Oba wybory są zapamiętywane dla każdego
  obszaru roboczego.

Punkty przerwania ustawiane z marginesu karty opisano w sekcji
[Czytanie kodu w karcie](#reading-code-in-a-card).
