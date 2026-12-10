---
title: Praca krokowa i podgląd wartości
description: "Praca krokowa, uruchamianie do kursora i kroki wstecz; drzewo Zmienne, obserwowane wyrażenia, obliczanie wyrażeń i sposoby oglądania wartości."
source: 6388f083492c
---

Część strony [Debugowanie](/docs/debugging), która opisuje rozpoczynanie sesji, okno Debugowanie i wymienia każde polecenie debugera.

## Praca krokowa

Przejdź nad, Wejdź do i Wyjdź z przesuwają program o jeden wiersz, Kontynuuj
uruchamia go do następnego punktu przerwania, a Wstrzymaj zatrzymuje go tam, gdzie jest; ich klawisze są
w sekcji [Polecenia i menu](/docs/debugging#commands-and-menus).

### Wymuś uruchomienie do kursora

**Uruchom do kursora** (`debug.runToCursor`) uruchamia program do wiersza kursora
i zatrzymuje się tam, chyba że wcześniej zatrzyma go punkt przerwania po drodze.
**Wymuś uruchomienie do kursora** (`debug.forceRunToCursor`) uruchamia do wiersza kursora tak jak Uruchom do kursora, ale żaden
punkt przerwania ani logpoint po drodze go nie zatrzymuje, w żadnym pliku. Punkty przerwania wyjątków
nadal zatrzymują program. Punkty przerwania wracają przy następnym zatrzymaniu, gdziekolwiek
ono nastąpi: w wierszu kursora, na wyjątku lub po Wstrzymaj. Jego klawisze to `C-c C-d S-u` w
mapie klawiszy Emacs i Ctrl+Alt+F9 (⌥⌘F9 na macOS) w mapie klawiszy IntelliJ IDEA;
jest też w **Uruchom ▸ Krokowanie** oraz, gdy program jest wstrzymany, w
menu kontekstowym edytora.

Gdy program jest wstrzymany, wskazanie numeru wiersza zamienia go w strzałkę,
a jego podpowiedź podaje wiersz: kliknij, aby uruchomić program do tego wiersza, jak robi to Uruchom do kursora,
lub kliknij z Shift, aby dojść tam z pominięciem każdego punktu przerwania po drodze, jak robi to Wymuś
uruchomienie do kursora.

### Przeskocz do wiersza

**Przeskocz do wiersza** przenosi program do innego wiersza bez uruchamiania kodu
pomiędzy. Wymaga debugera, który to potrafi: potrafi to debugpy Pythona. Debugery Javy
i JavaScriptu nie potrafią i wtedy Przeskocz do wiersza informuje, że nie jest obsługiwane.

### Czas kroku

Po kroku lub Kontynuuj czas, przez jaki program działał do zatrzymania, pojawia się
blado za wierszem, w którym się zatrzymał, tak jak pokazują go PerfTips w Visual Studio.
**Pokaż, ile trwał każdy krok**, na górze strony **Ustawienia → Debugowanie** (domyślnie
włączone), wyłącza to.

### Nie wchodź do

**Nie wchodź do**, w **Ustawienia → Debugowanie**, wymienia kod, który Wejdź do
przechodzi bez wchodzenia: krok, który tam trafi, od razu z niego wychodzi. Wpis może wskazywać:

- klasę lub pakiet: `com.shop.util.*`
- moduł: `requests`
- funkcję: `fmt.*`, `std::*`
- plik: `**/vendor/**`

`*` oznacza dowolny tekst. Każdy wpis dotyczy jednego języka lub wszystkich języków i
ma własny przełącznik włącz/wyłącz. **Dodaj…**, **Edytuj…** i **Usuń** zmieniają listę.

Aby dodać kod, w którym jesteś, kliknij prawym przyciskiem ramkę w stosie wywołań i wybierz
**Nie wchodź do tego…** (`debug.dontStepIntoFrame`, także w
**Uruchom ▸ Krokowanie**). Proponuje kod ramki tak, jak nazywa go jej język:
klasę w Javie, plik w Pythonie (lub pakiet npm w JavaScripcie),
pakiet w Go i C# albo zewnętrzną przestrzeń nazw w C++ i Ruście.

Punkt przerwania wewnątrz kodu z listy nadal zatrzymuje. Debugery Javy, Pythona i
JavaScriptu oraz innych języków JVM same pomijają ten kod;
w Go, Ruście, C, C++ i pozostałych Editora wychodzi z powrotem, gdy krok
tam trafi.

### Kroki wstecz

W sesji, która potrafi uruchamiać program wstecz, okno Debugowanie ma dwa dodatkowe
przyciski: **Krok wstecz** (`debug.stepBack`) cofa się nad ostatnią instrukcją, ze
zmiennymi takimi, jakie były przed nią, a **Kontynuuj wstecz**
(`debug.reverseContinue`) działa wstecz do poprzedniego punktu przerwania lub tak daleko
wstecz, jak program został nagrany. Oba są też w **Uruchom ▸ Krokowanie** oraz,
w oknie Debugowanie, pod klawiszami `b` i Shift+C. W przeciwieństwie do
[Historii debugowania](/docs/debugging-threads#debug-history), która pokazuje zatrzymanie takie, jakie było, nie ruszając
programu, te polecenia cofają sam program, a stamtąd możesz znów iść
krokami do przodu.

Dla C i C++ debugowanych przez **GDB** (**Debugger C i C++** na
[karcie Rust, C i C++](/docs/c-cpp#debugging) strony **Ustawienia → Debugowanie**) włącz
**Nagrywaj wykonanie** (`debug.toggleRecording`, przycisk przełączający w oknie Debugowanie
i w **Uruchom ▸ Krokowanie**), gdy program jest wstrzymany. GDB nagrywa program od tego miejsca, wiersz
stanu okna Debugowanie pokazuje *nagrywanie*, a Krok wstecz i Kontynuuj wstecz cofają się nad
tym, co od tej pory się wykonało. Uruchom polecenie ponownie, aby przestać nagrywać. Nagrywanie bardzo spowalnia
program, więc włącz je tuż przed fragmentem, który chcesz odtworzyć, a nie
na starcie. Rejestrator GDB nie wymaga niczego instalować i domyślnie nagrywa do
200 000 instrukcji maszynowych. W sesji GDB Krok wstecz i
Kontynuuj wstecz są dostępne od początku, ale wyłączone, dopóki Nagrywaj wykonanie
nie jest włączone.

Debuger, który sam deklaruje, że potrafi cofać się krokami, jest używany tak, jak jest: przyciski
pojawiają się w jego sesjach, a Nagrywaj wykonanie nie jest potrzebne. W sesji, która
nie potrafi działać wstecz, polecenia są wyszarzone w palecie poleceń i podają
powód.

## Podgląd wartości

Wiersz, w którym program jest zatrzymany, jest bursztynowy, ze strzałką na marginesie, i
jest przewijany do widoku poniżej przyklejonego nagłówka. Wartości w wierszu pojawiają się tylko w
wierszach do wiersza zatrzymania włącznie. Gdy serwer języka pliku potrafi powiedzieć,
które wartości należą do których wierszy (wartości w wierszu LSP, które oferuje serwer C#
Roslyn, gdy ustawisz go jako serwer C#; większość serwerów jeszcze tego nie robi),
Editora pokazuje wartości serwera zamiast własnego przypuszczenia.
Wyrażenia, które serwer wskazuje, są pokazywane tylko wtedy, gdy ich obliczenie nie może zmienić twojego
programu. Najechanie na nazwę pokazuje jej wartość, gdy
mysz się zatrzyma; nazwy w komentarzach i ciągach znaków są pomijane. **Debugowanie: Pokaż wartość
przy kursorze** (`C-c C-d v`) robi to samo z klawiatury.

Prosta wartość, na przykład liczba, jest pokazywana w jednym wierszu. Obiekt, tablica lub
kolekcja jest pokazywana jako drzewo, które otwiera się z rozwiniętym pierwszym poziomem; rozwiń
wiersz, aby zobaczyć jego pola lub elementy. `String` w Javie pokazuje cały tekst,
zawinięty, pod wierszem podającym jego długość, z przyciskiem **Kopiuj wartość**.
Duża tablica przychodzi stronami: jej ostatni wiersz to „Pokaż jeszcze N…”. Kliknij prawym przyciskiem
wiersz, aby uzyskać **Kopiuj wartość**, **Dodaj do obserwowanych** i **Przypnij do wiersza**, które
[przypina](#pinned-values) jego wyrażenie do wiersza, dla którego otwarto okienko;
menu wartości jednowierszowej ma Kopiuj wartość i Przypnij do wiersza. Okienko zamyka się klawiszem Esc lub gdy mysz je opuści. Gdy otworzysz
je przez Pokaż wartość przy kursorze, obsługuje je klawiatura, dopóki jest otwarte:

| Klawisz | Działanie |
| --- | --- |
| Up / Down | Przejście między wierszami |
| Right | Rozwinięcie wiersza |
| Left | Zwinięcie wiersza lub przejście do jego rodzica |
| Enter | Rozwinięcie lub zwinięcie wiersza albo wczytanie następnej strony na „Pokaż jeszcze N…” |
| Shift+Enter | Dodanie wyrażenia wiersza do obserwowanych |
| Ctrl+C (⌘C na macOS) | Skopiowanie wartości wiersza |
| Esc | Zamknięcie okienka |

Każdy inny klawisz zamyka okienko i robi w edytorze to, co zwykle. Gdy
okienko otwarto myszą, każdy klawisz je zamyka.

Emoji i inne znaki spoza podstawowej płaszczyzny wielojęzycznej (BMP) są pokazywane tak, jak
zapisano je w wartościach ciągów Javy: w Zmiennych, obserwowanych wyrażeniach, okienku podpowiedzi i
wartościach w wierszu. Pozostaje jedno ograniczenie, wynikające z błędu w debugerze serwera języka
Java: ciąg budowany przez obliczenie, na przykład `name + "!"`, oraz
tekst wewnątrz wyniku `toString()` nadal mogą pokazywać takie znaki zniekształcone.

Po kroku lub każdym innym zatrzymaniu wartość w Zmiennych lub Obserwowanych, która zmieniła się
od poprzedniego zatrzymania, jest **wyróżniona**: jej wiersz jest podbarwiony, a wartość
pogrubiona, z zachowaniem kolorów. Każda ramka jest porównywana z tym, co ta sama ramka
pokazała przy poprzednim zatrzymaniu, więc po wyjściu z wywołania zmienne
wywołującego są porównywane z tym, czym były przed wywołaniem. Zmienna, której
wcześniej nie było, na przykład dopiero zadeklarowana, nie jest wyróżniana, a nowa
sesja zaczyna bez niczego do porównania. Wybranie innej ramki i powrót
lub ustawienie wartości zachowuje wyróżnienia bieżącego zatrzymania.

### Drzewo Zmienne

W drzewie Zmienne menu kontekstowe ma **Kopiuj wartość** (ciąg jest
kopiowany bez cudzysłowów i sekwencji ucieczki), **Kopiuj nazwę**, **Kopiuj jako wyrażenie**,
**Dodaj do obserwowanych**, które dodaje całe wyrażenie wiersza, na przykład
`order.items`, **Ustaw wartość…**, **Przejdź do źródła typu**,
[Przejdź do indeksu…](#long-lists-and-arrays) na długiej liście lub tablicy, w Javie
[Przerwij przy zmianie wartości](/docs/debugging-breakpoints#method-breakpoints-and-field-watchpoints) na
polu, [Oznacz obiekt…](#marking-objects) na obiekcie,
[Wyświetl jako](#viewing-a-string-as-json-xml-or-text) na ciągu oraz **Pokaż
liczby szesnastkowo**. Ctrl+C (⌘C na macOS) kopiuje zaznaczoną wartość, a Delete usuwa zaznaczone
[obserwowane wyrażenie](#watches) lub wynik obliczenia.

**Kopiuj jako wyrażenie** kopiuje to, co daje wartość w zatrzymanym kodzie, tak jak
nazywa to sam debuger: `items.get(0)` w Javie lub `d['k']` w Pythonie, a nie
`items[0]`. Dodaj do obserwowanych, Ustaw wartość i Wyświetl jako używają tego samego
wyrażenia. **Przejdź do źródła typu** otwiera klasę, którą wartość naprawdę ma, a która
może być podklasą typu zmiennej, w twoim kodzie lub w JDK; jest
dostępne tam, gdzie serwer języka pliku potrafi znaleźć typ po nazwie.

Każdy z tych wierszy jest też poleceniem działającym na zaznaczonym wierszu, więc można
mu przypisać klawisz w Ustawienia → Mapy klawiszy: **Debugowanie: Kopiuj zaznaczoną wartość**
(`debug.copySelectedValue`), **Debugowanie: Kopiuj zaznaczoną nazwę**
(`debug.copySelectedName`), **Debugowanie: Kopiuj zaznaczoną zmienną jako wyrażenie**
(`debug.copySelectedExpression`), **Debugowanie: Dodaj zaznaczone do obserwowanych…**
(`debug.watchSelected`) i **Debugowanie: Przejdź do źródła typu zaznaczonej wartości**
(`debug.jumpToSelectedType`); polecenia pozostałych wierszy są wymienione w ich
sekcjach poniżej.

W Javie **Ustaw wartość…** ustawia liczbę, wartość logiczną, znak lub String bezpośrednio,
a zmienną `Integer`, rekord lub enum przez przypisanie tego, co wpiszesz, jako
wyrażenia, na przykład `Color.RED`.

W Javie obiekt, którego klasa ma własne `toString()`, taki jak rekord,
enum lub data, pokazuje ten tekst po swoim typie, na przykład
`Main$Point@17 "Point[x=3, y=4]"`, i nadal rozwija się do swoich pól. Opakowana
liczba, na przykład `Integer`, pokazuje samą wartość: `42`. Lambda ma postać
`lambda@19`. Zmienne, obserwowane wyrażenia, wartości w wierszu i okienko podpowiedzi pokazują
wartości w ten sam sposób. Wiersz Zmiennych pokazuje najwyżej 200 znaków wartości; Pokaż
wartość i Kopiuj wartość dają cały tekst.

Każde `toString()` to własny kod twojego programu, uruchamiany raz na obiekt przy każdym zatrzymaniu,
więc zatrzymanie daje im łącznie 1,5 sekundy. Wiersz, którego `toString()` do tego czasu
nie odpowiedziało, ma treść *(toString() jeszcze nie załadowano: kliknij, aby załadować)* i ładuje się,
gdy go klikniesz, naciśniesz na nim Enter lub go rozwiniesz. Po Wstrzymaj obiekty mają postać
`Type@id` z dopiskiem *(toString() niedostępne po wstrzymaniu)*. Dopóki `toString()`
nie zwróci wyniku, debuger nie przyjmuje innych żądań, a pasek stanu o tym
informuje: poczekaj lub naciśnij Zatrzymaj. **Pokaż wartości toString()** na karcie Java strony
**Ustawienia → Debugowanie** (domyślnie włączone) wyłącza te wywołania: obiekty mają wtedy postać
`Type@id`, od następnej sesji debugowania.

### Automatyczne

Przy każdym zatrzymaniu na końcu widoku Zmienne jest lista **Automatyczne**, jak w Visual
Studio: otwórz ją, aby zobaczyć wartości zmiennych i pól użytych w
wierszu, w którym program się zatrzymał, i w wierszu przed nim. Gdy ją otworzysz, pozostaje
otwarta od zatrzymania do zatrzymania. Działa z każdym debugerem, który uruchamia Editora.

### Zwracane wartości

Gdy krok opuszcza funkcję, Zmienne pokazują, co funkcja zwróciła,
na początku zmiennych lokalnych wywołującego, jako `(return) name`. Działa to w Pythonie oraz w
Kotlinie, Groovym i Clojure na własnym debugerze JVM Editory, dla funkcji, z której
wychodzisz. Debuger JavaScriptu pokazuje własną „Return value”.

### Stos wywołań

Lista wątków pomija wewnętrzne wątki porządkowe JVM i umieszcza
zatrzymany wątek na początku, oznaczony „(wstrzymany)”. [Widok wątków](/docs/debugging-threads#threads-view)
pokazuje wszystkie wątki naraz. Po zakończeniu programu wiersz stanu
zachowuje „Zakończono z kodem N”.

Głęboki stos najpierw wyświetla 50 górnych ramek, a potem wiersz taki jak
*… więcej ramek: 250 (kliknij, aby je wyświetlić)*: wybranie go wyświetla ramki poniżej,
łącznie do 1000. Praca krokowa pozostaje szybka w głębokiej rekurencji lub stosie frameworka.

**Kopiuj stos wywołań**, w menu kontekstowym stosu wywołań, kopiuje cały stos pokazanego
wątku jako tekst (ramki jeszcze niewyświetlone są najpierw pobierane), gotowy do wklejenia do zgłoszenia błędu lub czatu.
Ctrl+C (⌘C na macOS) w stosie wywołań robi to samo. Ramki zwinięte w jeden
wiersz również są kopiowane. Tekst wygląda jak ślad stosu Javy: nazwa wątku,
a potem po jednym wierszu na ramkę, od górnej ramki:

```text
Thread "main"
    at Main.total(Main.java:12)
    at Main.main(Main.java:5)
```

Ramka bez pliku źródłowego jest kopiowana tylko z nazwą.

### Obliczanie wyrażeń

Gdy program jest wstrzymany, wyrażenie można obliczyć w ramce
zaznaczonej w stosie wywołań, jak w IntelliJ IDEA: w polu na górze
Zmiennych, w oknie Obliczanie lub przez Alt+kliknięcie w edytorze.
Wyrażenie może wywołać metodę, na przykład `items.add(7)`, a wywołanie działa w
twoim programie. Po obliczeniu Zmienne, obserwowane wyrażenia i wartości w wierszu są
pobierane ponownie, więc przypisanie takie jak `count = 5` widać od razu.
Wyrażenie, które zgłasza wyjątek, informuje, co zgłosiło, na przykład *Wyrażenie zgłosiło
NullPointerException w length()*.

Wyrażenia są obliczane tylko przy zatrzymaniu. Gdy oglądasz wcześniejsze zatrzymanie w
[Historii debugowania](/docs/debugging-threads#debug-history), pola proszą, by najpierw wrócić do bieżącego
zatrzymania. Krok naciśnięty podczas obliczania jest odrzucany, a pasek stanu
podaje powód.

#### Pole obliczania w Zmiennych

Zmienne w oknie Debugowanie zaczynają się od pola obliczania. Wpisz wyrażenie
i naciśnij Enter: jego wynik jest pierwszym wierszem drzewa, a obiekt, lista
lub mapa otwiera się pod nim, po wierszu na pole lub element. Te wiersze działają jak każdy
inny wiersz Zmiennych, z **Ustaw wartość…**, **Kopiuj wartość**, **Kopiuj nazwę** i
**Dodaj do obserwowanych** w menu kontekstowym. Wynik zostaje, dopóki
program nie pójdzie dalej; **Wyczyść wynik**, w menu wiersza wyniku, lub Delete na nim
usuwa go wcześniej (`debug.clearResult`).

Przycisk obok pola dodaje wyrażenie do [obserwowanych](#watches), więc możesz
śledzić je przy każdym zatrzymaniu (`debug.watchEvaluated`). **Debugowanie: Aktywuj pole obliczania**
(`debug.focusEvaluate`) przenosi fokus klawiatury do pola z dowolnego miejsca.

#### Okno Obliczanie

**Debugowanie: Oblicz wyrażenie** (`debug.evaluate`: Alt+F8 w mapie klawiszy IntelliJ IDEA,
`C-c C-d x` w Emacsie i w menu kontekstowym edytora, gdy
program jest wstrzymany) otwiera okno **Obliczanie**. Otwiera się z zaznaczeniem
lub wyrażeniem przy kursorze, gotowym do obliczenia lub nadpisania. Okno
nie jest modalne: trzymaj je obok edytora podczas pracy krokowej lub otwórz kilka
naraz, każde z własnym wyrażeniem.

Enter lub przycisk **Oblicz** pokazuje poniżej wynik jako drzewo, które
otwiera się jak to w Zmiennych, z Kopiuj wartość, Kopiuj nazwę i Dodaj do obserwowanych
w jego wierszach. Niepowodzenie pokazuje w tym miejscu powód podany przez debuger. Wiersz
obok przycisków, *Obliczane w …*, podaje ramkę, w której okno oblicza,
z jej wierszem i plikiem. Gdy program działa, wiersz informuje, że nie jest wstrzymany, a Oblicz jest
wyszarzone. **Dodaj do obserwowanych** dodaje wyrażenie do obserwowanych, a
przycisk Historia obok pola (`debug.evaluateHistory`) wyświetla ostatnie wyrażenia; wybierz jedno, aby wstawić je
z powrotem do pola. Esc lub **Zamknij** zamyka okno. Gdy program pójdzie
dalej, ostatni wynik nadal można odczytać, ale nie rozwinąć; oblicz ponownie dla
nowego zatrzymania.

Aby zamiast tego pisać w polu obliczania w Zmiennych, użyj
[Aktywuj pole obliczania](#the-evaluate-field-in-variables).

#### Wpisywanie wyrażenia

Pole obliczania i pole okna Obliczanie to małe edytory kodu:

- Są **podświetlane** w języku, w którym program jest zatrzymany.
- Przyjmują klawisze ruchu i edycji z **twojej mapy klawiszy**. W mapie klawiszy Emacs
  są to `C-a` i `C-e`, `M-f` i `M-b`, `C-d`, `C-k`, `M-d`, `M-DEL`,
  `C-w`, `M-w` i `C-y` oraz `C-/` do cofania.
- **Uzupełnianie** wyświetla to, co debuger potrafi uzupełnić: naciśnij Ctrl+Space lub
  wpisz `.` (zobacz niżej).
- Dzielą jedną **historię**, zachowywaną między sesjami. Up i Down przywracają
  wcześniej obliczone wyrażenia; w Emacsie robią to też `C-p` i `C-n` w
  pierwszym i ostatnim wierszu, a także `M-p` i `M-n`.
- **Shift+Enter** lub przycisk rozwijania obok pola zamienia je we fragment kodu
  z wieloma wierszami, w którym Enter zaczyna nowy wiersz, a **Ctrl+Enter**
  oblicza.

Java i JavaScript podają wartość fragmentu: `int x = 2; return x * 3;` w
Javie lub `let x = 2; x * 3` w JavaScripcie pokazuje 6. Python uruchamia fragment, ale
nie pokazuje wartości; oblicz osobno samo wyrażenie, aby ją zobaczyć.

Gdy program jest wstrzymany, **uzupełnianie** działa w
[polu obliczania](#the-evaluate-field-in-variables) nad Zmiennymi, w
[oknie Obliczanie](#the-evaluate-window), w polu wprowadzania konsoli debugowania, w
monitach Dodaj obserwowane i Edytuj obserwowane oraz w warunku i komunikacie logu punktu przerwania.
Naciśnij Ctrl+Space lub wpisz `.`, aby wyświetlić to, co debuger potrafi uzupełnić w
zatrzymanej ramce. Pisz dalej, aby zawęzić listę, używaj Up i Down do poruszania się po niej,
Enter lub Tab, aby wstawić zaznaczony element, i Esc, aby ją zamknąć. W polu, które
oblicza, Enter wstawia element i jeszcze nie oblicza. W komunikacie logu uzupełniana jest tylko część `{expression}` przy kursorze.
Gdy program nie jest wstrzymany, Ctrl+Space informuje pod polem, że
uzupełnianie wymaga wstrzymania. Warunek punktu przerwania jest uzupełniany względem
ramki, w której program jest zatrzymany, a nie własnego wiersza punktu przerwania.

#### Szybkie obliczenie

Gdy program jest wstrzymany, **Alt+kliknij** wyrażenie w edytorze, aby
od razu je obliczyć. Kliknięcie nazwy oblicza ją z nazwami przed nią, tak jak
robi to najechanie: `order.total` dla `total` z `order.total`, a `order`
samo dla `order`. Kliknięcie nazwy metody obejmuje wywołanie i jego
argumenty, więc na `get` w `list.get(i + 1)` uruchamia `list.get(i + 1)`, czego
najechanie nigdy nie robi. Alt+kliknięcie wewnątrz zaznaczenia oblicza zamiast tego
zaznaczenie. Wartość pojawia się w tym samym
okienku co przy [najechaniu](#inspecting-values), jako drzewo dla obiektu, a
wyrażenie, którego obliczenie się nie powiedzie, pokazuje powód podany przez debuger. W przeciwieństwie do najechania Szybkie
obliczenie uruchamia kod, więc obliczane przez nie wywołanie ma swoje skutki. **Debugowanie: Szybkie
obliczenie przy kursorze** (`debug.quickEvaluate`) robi to samo z klawiatury,
dla zaznaczenia lub wyrażenia przy kursorze.

#### Limit czasu

Wyrażenie wywołujące funkcję, która nigdy nie wraca, w obserwowanym wyrażeniu,
konsoli debugowania lub podpowiedzi, trzymałoby wstrzymany program na zawsze. Z GDB i
debugerem Pythona wywołanie jest zatrzymywane po upływie limitu czasu: program pozostaje
wstrzymany w tym samym wierszu, a następne wyrażenie jest obliczane tam. Ustaw go
opcją **Limit czasu** w sekcji **Obliczanie wyrażeń** w
**Ustawienia → Debugowanie**: domyślnie 10 s albo 5 s, 30 s, 60 s, 300 s lub
**Własny każdego debuggera**. Obowiązuje od następnej sesji.

CodeLLDB sam zatrzymuje takie wywołanie w obserwowanym wyrażeniu lub podpowiedzi. Debugery Javy,
JavaScriptu i Go nie mają limitu do ustawienia: po 30 sekundach Editora
przestaje czekać i informuje, że program nadal oblicza wyrażenie.

### Obserwowane wyrażenia

Obserwowane wyrażenie jest obliczane przy każdym zatrzymaniu i wymienione w sekcji **Obserwowane**
w Zmiennych. Dodaj je przez **Dodaj do obserwowanych** w menu wiersza Zmiennych,
przycisk obok [pola obliczania](#the-evaluate-field-in-variables),
okno Obliczanie, menu kontekstowe edytora podczas wstrzymania (**Debugowanie: Dodaj
wyrażenie przy kursorze do obserwowanych…**, `debug.addWatchAtCaret`) lub
*Debugowanie: Dodaj obserwowane wyrażenie* (`C-c C-d w`). Delete lub **Debugowanie: Usuń zaznaczone obserwowane wyrażenie**
(`debug.removeSelectedWatch`) usuwa zaznaczone obserwowane wyrażenie, a
[Cofnij ostatnie usunięcie](/docs/undo-history#undo-last-removal) przywraca je na miejsce, przy wstrzymaniu
lub bez. **Edytuj obserwowane…** (`debug.editSelectedWatch`) zmienia jego wyrażenie.

Menu kontekstowe wiersza obserwowanego wyrażenia ma:

- **Wstrzymaj obserwację**: wyrażenie pozostaje na liście, oznaczone *(wstrzymano)*, ale nie jest
  obliczane przy każdym zatrzymaniu. Użyj tego dla wyrażenia, które jest wolne lub którego
  potrzebujesz tylko od czasu do czasu. **Wznów obserwację** znów oblicza je przy każdym zatrzymaniu.
  Wstrzymane wyrażenie pozostaje wstrzymane w późniejszych sesjach. Oba to
  `debug.pauseSelectedWatch`.
- **Oblicz raz** (`debug.evaluateSelectedWatchOnce`), na wstrzymanym wyrażeniu,
  gdy program jest wstrzymany: oblicza je dla pokazanego zatrzymania, a ono pozostaje
  wstrzymane.
- **Ustaw wartość…**, gdy program jest wstrzymany, a wyrażenie ma wartość: nadaje
  wyrażeniu nową wartość, na przykład zmiennej, polu lub
  elementowi. Monit zaczyna się od bieżącej wartości, a każde obserwowane wyrażenie i każda pokazana
  wartość są potem obliczane ponownie. Python i JavaScript ustawiają samo
  wyrażenie; Java, Go oraz C i C++ ustawiają zmienną wskazaną przez wyrażenie, a Java
  oblicza przypisanie dla pola takiego jak `o.n`.
- **Usuń wszystkie obserwowane wyrażenia**, także na nagłówku Obserwowane: usuwa wszystkie obserwowane wyrażenia.

### Przypięte wartości

Przypięta wartość to wyrażenie trzymane przy wierszu i pokazywane na końcu tego
wiersza przy każdym zatrzymaniu, jak przypięte DataTips w Visual Studio i obserwowane wyrażenia
w wierszu w IntelliJ, więc możesz śledzić je obok kodu zamiast w Obserwowanych.

**Debugowanie: Przypnij wartość do wiersza** (`debug.pinValue`, w **Uruchom ▸ Debugger**) przypina
zaznaczenie lub wyrażenie przy kursorze do wiersza kursora. Bez żadnego z nich
pyta o wyrażenie. Ponowne uruchomienie na tym samym wyrażeniu je odpina.
**Przypnij do wiersza** w menu kontekstowym [okienka wartości](#inspecting-values),
pokazane jako *Przypnij `total` do wiersza 12*, przypina wyrażenie okienka do wiersza, dla którego
je otwarto (`debug.pinShownValue`). Wiersz mieści najwyżej cztery przypięte wartości. **Debugowanie: Odepnij wartości z
wiersza** (`debug.unpinLine`) usuwa każdą wartość przypiętą do wiersza kursora.
Pasek stanu informuje, co przypięto lub odpięto, a
[Cofnij ostatnie usunięcie](/docs/undo-history#undo-last-removal) przywraca wartość lub wartości
wiersza, które odpiąłeś.

Przy każdym zatrzymaniu i gdy wybierzesz inną ramkę, każda przypięta wartość w otwartych
plikach jest obliczana w zaznaczonej ramce i rysowana za wartościami, które
edytor pokazuje sam, w kolorze informacji:

```
◆ total = 3  ·  items.size() = 2
```

Wartość jest przycinana do 60 znaków. Taka, której nie da się tam obliczyć, na przykład
zmienna poza zasięgiem, pokazuje *niedostępne:* i komunikat debugera.
Wartości są czyszczone, gdy program działa i gdy sesja się kończy.

![Shelf.java wstrzymany w wierszu 52 w checkout, z total, subtotal i item.name() przypiętymi do wiersza 54, zamykającego nawiasu pętli, który pokazuje ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook", a pod spodem okno Debugowanie ze stosem wywołań i Zmiennymi](/screenshots/docs/debug-pinned-values.png "Trzy wartości przypięte do jednego wiersza, obliczone przy zatrzymaniu.")

Przypięcia są zachowywane, gdy żadna sesja nie działa, choć pokazują się tylko wtedy, gdy program jest
wstrzymany. Podążają za swoim wierszem, gdy edytujesz nad nim, są zapisywane razem z
punktami przerwania projektu i wracają do swojego wiersza, gdy plik zostanie ponownie otwarty.

### Filtrowanie Zmiennych

Pole **Filtr** obok nagłówka Zmienne zawęża każdy zakres do
zmiennych, których nazwa zawiera wpisany tekst, bez względu na wielkość liter: `id` zostawia `id`,
`userId` i `ID_PREFIX`. Wiersze, które przychodzą później, na przykład następna strona
zakresu, są filtrowane w miarę napływania. Obserwowane wyrażenia nigdy nie są filtrowane. W polu Esc
czyści je, a Down przechodzi do drzewa Zmienne.

### Długie listy i tablice

Lista lub tablica otwiera się po 100 elementów naraz w Zmiennych i Obserwowanych; ostatni
wiersz ma treść *Pokaż jeszcze N… (pozostało M)*. Gdy otwarta jest lista lub tablica z ponad
100 elementami, jej menu kontekstowe ma **Przejdź do indeksu…**
(`debug.goToSelectedIndex`), które pyta o
indeks od 0 do ostatniego i pokazuje elementy od tego miejsca, nadal po 100
naraz. Indeks można zapisać jako `250`, `[250]`, `1_000` lub `1,000`. Przejście do
indeksu 0 wraca na początek. Gdy oglądasz w ten sposób część listy,
jej pozostałe elementy podrzędne, takie jak pola listy w Javie, są pomijane.

### Wartości szesnastkowe

**Debugowanie: Pokaż liczby szesnastkowo** (`debug.toggleHex`), także w
**Uruchom ▸ Debugger** i jako pozycja z zaznaczeniem w menu kontekstowym drzewa
Zmienne, pokazuje
wartości całkowite szesnastkowo w Zmiennych, obserwowanych wyrażeniach, okienku podpowiedzi i wartościach
w wierszu, więc `255` ma postać `0xff`. Uruchom ponownie, aby wrócić do dziesiętnych. Wartości
są od razu pobierane ponownie, a przełącznik obowiązuje w późniejszych sesjach, dopóki go
nie wyłączysz lub nie zamkniesz Editory. Przełączenie nie oznacza każdej liczby jako
[zmienionej](#inspecting-values).

Liczby formatuje debuger: debugery Javy i Pythona to robią,
debuger JavaScriptu nie, więc liczby programu JavaScript pozostają dziesiętne. CodeLLDB
i Delve również to ignorują; [Pokaż wartość jako](#show-value-as) działa z każdym
debugerem.

### Pokaż wartość jako

Kliknij prawym przyciskiem liczbę całkowitą w Zmiennych lub obserwowanym wyrażeniu i wybierz **Pokaż wartość jako ▸
Dziesiętnie**, **Szesnastkowo**, **Binarnie**, **Ósemkowo** lub **Jako znak**, aby zobaczyć tak
tę jedną wartość, podczas gdy pozostałe zostają bez zmian. **Tak, jak pokazuje
debuger** przywraca poprzedni widok.

- Liczba ujemna jest pokazywana w kodzie uzupełnień do dwóch dla swojego typu: `-42` jako
  `int` to `0xffffffd6`. `char` pokazuje swój kod.
- Wybrane na tablicy lub obiekcie dotyczy liczb wewnątrz, z wyjątkiem
  tych, które mają własny wybór.
- Wybór obowiązuje przy następnym zatrzymaniu i w następnej sesji, dopóki okno
  nie zostanie zamknięte.
- **Kopiuj wartość** kopiuje to, co jest pokazane.
- Na wartości, która nie jest liczbą, podmenu jest wyszarzone i podaje powód.

Działa z każdym debugerem. GDB i Delve nie podają typu wartości, więc z
nimi liczba ujemna zachowuje znak, na przykład `-0x2a`.

### Oznaczanie obiektów

**Oznacz obiekt…**, w menu kontekstowym wiersza Zmiennych, obserwowanego wyrażenia lub
[wyniku obliczenia](#evaluating-expressions), który pokazuje obiekt, nadaje
temu obiektowi własną etykietę, jak Mark Object w IntelliJ IDEA.
Monit zaczyna się od nazwy wiersza; wpisz inną, do 40 znaków, i
naciśnij Enter. Etykieta pojawia się wtedy w nawiasach kwadratowych przed wartością obiektu
wszędzie tam, gdzie ten obiekt występuje w sesji: w Zmiennych, obserwowanych wyrażeniach, wynikach
obliczeń, okienku wartości i [Historii debugowania](/docs/debugging-threads#debug-history). Gdy więc ten sam
obiekt pojawi się w innej zmiennej, polu lub kolekcji, rozpoznasz, że
to ten, który oznaczyłeś. Na oznaczonym wierszu menu ma **Edytuj oznaczenie…** i
**Usuń oznaczenie obiektu**, a gdy cokolwiek jest oznaczone, **Usuń oznaczenia wszystkich obiektów**. **Debugowanie:
Oznacz zaznaczony obiekt…** (`debug.markSelectedObject`) i **Debugowanie: Usuń oznaczenie
zaznaczonego obiektu** (`debug.unmarkSelectedObject`) robią to dla zaznaczonego wiersza.

![Shelf.java wstrzymany w wierszu 48 w checkout, a pod spodem Zmienne okna Debugowanie: obserwowane wyrażenie items.get(0) i zmienna lokalna item mają postać [pencil] Item@11 "Item[sku=A-1, name=Pencil, quantity=12, price=0.4]"](/screenshots/docs/debug-mark-object.png "Obiekt oznaczony jako pencil, rozpoznany w obserwowanym wyrażeniu i w zmiennej.")

Obiekt jest rozpoznawany po tożsamości, którą pokazuje dla niego debuger, więc Oznacz
obiekt jest dostępne tam, gdzie debuger ją pokazuje: obiekty Javy (`Item@11`),
obiekty Pythona z adresem (`<Box object at 0x7f…>`) i wskaźniki w
kodzie natywnym, takim jak C i C++. Debuger JavaScriptu nie pokazuje tożsamości
obiektu, więc obiektów JavaScriptu i TypeScriptu nie można oznaczać, podobnie jak
liczby ani ciągu.

Oznaczenia należą do sesji debugowania. Zostają po Zatrzymaj, więc Historia debugowania
nadal je pokazuje, i są czyszczone przy ponownym debugowaniu programu, bo
obiekt z jednego uruchomienia nie jest tym samym obiektem w następnym. Etykieta tylko pokazuje
obiekt; nie można jej użyć w wyrażeniu. *Referring
Objects* z IntelliJ IDEA nie jest dostępne: debuger Javy nie ma sposobu, by znaleźć, które obiekty
odwołują się do innego.

### Wyświetlanie ciągu jako JSON, XML lub tekstu

**Wyświetl jako ▸ JSON**, **Wyświetl jako ▸ XML** i **Wyświetl jako ▸ Tekst**, w
menu kontekstowym wiersza Zmiennych, obserwowanego wyrażenia lub wyniku obliczenia, który zawiera
ciąg, otwierają cały tekst ciągu w karcie tylko do odczytu, więc możesz go zwijać,
przeszukiwać i kopiować. JSON i XML są sformatowane i podświetlone; Tekst otwiera go tak,
jak jest. Karta jest nazwana od wiersza, na przykład *order (JSON)*. Ciąg, który
nie jest poprawnym JSON-em ani XML-em, otwiera się jako tekst, a wiersz stanu podaje powód, na przykład
*Nieprawidłowy JSON, więc pokazano jako tekst: …*. Te trzy to także
`debug.viewSelectedAsJson`, `debug.viewSelectedAsXml` i
`debug.viewSelectedAsText`, dla zaznaczonego wiersza.

![Karta tylko do odczytu o nazwie order (JSON) pokazująca ciąg sformatowany jako JSON z wcięciami, z lines, sku, qty i total, a pod spodem okno Debugowanie ze Zmiennymi przefiltrowanymi do order, którego wiersz ma postać '{"customer":"Ada","lines":[{"sku":"A-1","qty":12},…'](/screenshots/docs/debug-view-as-json.png "Ciąg JavaScript otwarty przez Wyświetl jako ▸ JSON.")

Tekst jest własnym tekstem ciągu, bez cudzysłowów i sekwencji ucieczki, które pokazuje debuger,
i jest pobierany ponownie w całości, gdy program jest wstrzymany, więc długi
ciąg, który wiersz przycina (JavaScript pokazuje około 1000 znaków), otwiera się
w całości. We wcześniejszym zatrzymaniu w Historii debugowania otwiera to, co to zatrzymanie zachowało.
XML jest wczytywany bez swojego DTD i bez ładowania czegokolwiek spoza tekstu.

### Wyświetlanie kolekcji jako tabeli

**Wyświetl jako tabelę** (`debug.viewSelectedAsTable`), w menu kontekstowym
wiersza Zmiennych, obserwowanego wyrażenia lub wyniku obliczenia, który zawiera listę, tablicę, wycinek (slice), zbiór
lub mapę, otwiera kolekcję w
osobnym oknie, jak IntelliJ IDEA i Visual Studio: wiersz dla każdego
elementu i kolumna dla każdego z jego pól, więc lista zamówień wygląda jak
tabela ich identyfikatorów, klientów i sum. Pierwsza kolumna to indeks
elementu lub klucz mapy; element bez pól, na przykład liczba, pokazuje swoją
wartość. Własne wiersze debugera pod kolekcją, takie jak *special
variables* Pythona lub `length` tablicy, są pomijane.

- Kliknij nagłówek kolumny, aby po niej sortować. Liczby są sortowane według wartości, więc `10` jest
  po `9`.
- Pole **Filtruj wiersze** zostawia wiersze, które w dowolnej komórce zawierają wpisany
  tekst.
- **Kopiuj** (Ctrl+C) umieszcza zaznaczone wiersze lub wszystkie pokazane wiersze w
  schowku jako tekst rozdzielany tabulatorami, gotowy do wklejenia do arkusza kalkulacyjnego.
- **Otwórz jako CSV** (`debug.openTableAsCsv`) otwiera pokazane wiersze w
  karcie [CSV](/docs/csv).
- **Odśwież** (`debug.refreshTable`) ponownie oblicza kolekcję przy
  bieżącym zatrzymaniu i pokazuje, co teraz zawiera; wymaga wstrzymanego programu.

Tabela zachowuje wartości z zatrzymania, przy którym ją otwarto, a jej notatka o tym informuje,
na przykład *12 elementów, jak przy tym zatrzymaniu*, więc możesz iść dalej krokami i porównywać. Duża
kolekcja pokazuje pierwsze 1000 elementów, a notatka podaje, ile ich
jest. Każda kolekcja otwiera własne okno. [Renderery typów](#type-renderers)
dotyczą komórek. Sprawdzone z Pythonem, Javą i Go.

#### DataFrame i tablice numpy

W programie Python wiersz menu nazywa się **Wyświetl jako DataFrame** na DataFrame lub Series z pandas,
a **Wyświetl jako tablicę** na tablicy numpy, jak przeglądarka danych w PyCharm.
Otwiera wiersze danych, a nie atrybuty obiektu:

- Kolumny zachowują nazwy, a najechanie na nagłówek kolumny pokazuje jej dtype.
  Nagłówek okna podaje rodzaj i kształt.
- Series lub tablica jednowymiarowa to jedna kolumna wartości. Pola
  tablicy strukturalnej są jej kolumnami.
- Tablica o większej liczbie wymiarów jest układana jako wiersze ostatniego wymiaru, każdy wiersz
  nazwany indeksami przed nim, na przykład `(1, 2)`.
- Pokazywanych jest pierwsze 1000 wierszy; **Wczytaj więcej** przynosi następne 1000.

Filtrowanie, sortowanie, Kopiuj i Otwórz jako CSV działają jak w każdej tabeli, a Odśwież ponownie wczytuje
pierwsze wiersze, gdy program jest wstrzymany.

### Renderery typów

Renderer typu wybiera, jak debuger pokazuje wartość jednego typu, jak renderery typów
w IntelliJ IDEA i natvis w Visual Studio: `Money` jako `12.50 EUR`
zamiast `Money@1f3a`, a po rozwinięciu pola lub wyrażenia, które
mają znaczenie, zamiast wszystkich pól. Własne elementy podrzędne debugera zostają pod ostatnim
wierszem, **[Raw View]**.

Kliknij prawym przyciskiem wartość w Zmiennych i wybierz **Dostosuj renderowanie…**
(`debug.customizeSelectedRendering`), aby utworzyć renderer dla typu tej wartości lub zmienić ten, który już ma. Formularz zawiera:

- **Typ:** nazwę typu, wypełnioną z wiersza, na przykład `com.shop.Money`
  lub `Money`.
- **Język:** debugowany język, którego dotyczy, lub **Dowolny język**.
- **Wartość:** wyrażenie dla wartości pokazywanej w wierszu, na przykład
  `this.amount + " " + this.currency`. Puste zostawia wartość debugera.
- **Elementy podrzędne:** po jednym `name = expression` w wierszu, na przykład
  `owner = this.owner.name`. Puste zostawia własne elementy podrzędne debugera.
- **Włączony**, aby zachować renderer bez używania go.

Wyrażenia pisze się w języku debugowanego programu i oblicza tam, gdzie
program się zatrzymał, z `this` (lub `self`) jako wartością. Wartość podklasy ma
własny typ, więc renderer dla `Item` nie dotyczy `SpecialItem`. Wartość
lub element podrzędny, których nie da się obliczyć, zachowują wartość debugera lub pokazują jego
komunikat.

Renderery są wymienione w **Ustawienia → Debugowanie → Renderery typów**, gdzie
**Dodaj…**, **Edytuj…** i **Usuń** nimi zarządzają. Działają w Zmiennych,
[obserwowanych wyrażeniach](#watches), [oknie Obliczanie](#the-evaluate-window), okienku
podpowiedzi i [Wyświetl jako tabelę](#viewing-a-collection-as-a-table). Obserwowane wyrażenie lub
obliczenie, którego wyrażenie wywołuje metodę lub przypisuje, nie jest obliczane drugi
raz dla swojego renderera, więc nigdy nie działa dwukrotnie. Ustawienie wartości
elementu podrzędnego renderera przypisuje do jego wyrażenia.

**Wycisz renderery typów** (`debug.muteRenderers`), w menu kontekstowym drzewa Zmienne
i w **Uruchom ▸ Debugger**, pokazuje każdą wartość tak, jak podaje ją debuger;
uruchom ponownie, aby znów włączyć renderery. Sprawdzone z Javą, Pythonem i
Go.
