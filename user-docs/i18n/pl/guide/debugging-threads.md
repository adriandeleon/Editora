---
title: Wątki, historia i pamięć
description: "Historia debugowania, widok wątków, zrzuty wątków, Stosy równoległe, deasemblacja i pamięć, załadowane źródła i kod bez pliku."
source: 575ac7a824dc
---

Część strony [Debugowanie](/docs/debugging), która opisuje rozpoczynanie sesji, okno Debugowanie i wymienia każde polecenie debugera.

Te widoki pokazują sesję z innych stron: jej wcześniejsze zatrzymania, wszystkie wątki
naraz oraz kod maszynowy i pamięć pod kodem źródłowym.

## Historia debugowania

Okno Debugowanie zachowuje każde zatrzymanie sesji tak, jak zostało pokazane: stos wywołań,
wartości, które oglądałeś w Zmiennych, obserwowane wyrażenia, wartości w wierszu i
przypięte wartości. Gdy program pójdzie dalej, możesz wrócić do wcześniejszego
zatrzymania i znów je odczytać. Editora sama przechowuje zatrzymania i o nic nie pyta
debugera, więc działa to z debugerem każdego języka.

- **Wstecz** i **Dalej**, przyciski ‹ i › na pasku narzędzi okna Debugowanie
  (lub **Debugowanie: Wstecz (historia)** i **Debugowanie: Dalej (historia)**), przechodzą do zatrzymania przed
  lub po pokazanym.
- **Debugowanie: Pokaż historię…** (`debug.showHistory`) wyświetla zatrzymania, każde z
  numerem, godziną, przyczyną zatrzymania i miejscem. Wybierz jedno, aby do niego wrócić.

![Lista Historia debugowania: Zatrzymanie 7, punkt przerwania, main.checkout — shelf.go:46, potem Zatrzymania od 6 do 1, każde w punkcie przerwania w main.checkout w shelf.go:42, z godziną każdego zatrzymania](/screenshots/docs/debug-history-list.png "Debugowanie: Pokaż historię… wyświetla zatrzymania sesji, od najnowszego.")

Wcześniejsze zatrzymanie jest pokazywane tylko do odczytu. Baner nad oknem Debugowanie podaje,
które to zatrzymanie, kiedy i gdzie nastąpiło oraz że wartości są takie, jakie były
wtedy; jego przycisk **Wróć do bieżącego zatrzymania** wraca do programu w obecnym stanie.
Stos wywołań i wartości zatrzymania wypełniają okno Debugowanie, wartości, które zmieniły się
od poprzedniego zatrzymania, są jak zwykle [wyróżnione](/docs/debugging-values#inspecting-values), a
edytor oznacza wiersz zatrzymania na szaro, z jego wartościami w wierszu i przypiętymi. Najechanie
na nazwę niczego tam nie oblicza. Dalej od ostatniego zatrzymania, krok, Kontynuuj lub
nowe zatrzymanie również wracają do bieżącego zatrzymania.

![shelf.go podczas sesji debugowania Go, pokazany w zatrzymaniu 4 z 7: wiersz 42, total += subtotal, jest oznaczony na szaro z wartościami w wierszu, total: 19.919 i subtotal: 4.8; okno Debugowanie poniżej ma baner Zatrzymanie 4 o 22:33:59, punkt przerwania: main.checkout (shelf.go:42). Wartości takie, jakie były wtedy; program poszedł dalej, z odnośnikiem Wróć do bieżącego zatrzymania, stos wywołań w main.checkout, Zmienne z wyróżnionymi wartościami, które zmieniły się od zatrzymania 3, i konsolę z wpisami od Zarejestrowano zatrzymanie 1 do Zarejestrowano zatrzymanie 6](/screenshots/docs/debug-history.png "Wcześniejsze zatrzymanie odczytane z Historii debugowania: rejestrujący punkt przerwania zachował sześć zatrzymań, gdy program działał dalej.")

Zachowywane są tylko wartości pobrane, gdy zatrzymanie było bieżące. Wiersz, którego nikt
nie rozwinął przy tym zatrzymaniu, ma treść *(nie otwarto przy tym zatrzymaniu)*, bo o jego elementy podrzędne
nigdy nie zapytano, a program poszedł dalej.

**Pokaż historię wartości**, w menu kontekstowym wiersza Zmiennych lub Obserwowanych
(`debug.selectedValueHistory`), wyświetla wartość tego wiersza w każdym zachowanym zatrzymaniu tej samej ramki i oznacza te,
które się zmieniły. Wybierz jedną, aby wrócić do tego zatrzymania. We wcześniejszym zatrzymaniu menu
ma też Kopiuj wartość i Kopiuj nazwę, bo niczego tam nie można zmienić.

Zatrzymania są przechowywane tylko w pamięci, nigdy na dysku. Sesja domyślnie zachowuje 200
i zapomina najstarsze ponad tę liczbę; **Zachowane zatrzymania** w **Ustawienia →
Debugowanie → Historia** ustawia Wyłączone, 50, 200, 1000 lub 5000. Nowa sesja
zaczyna z pustą historią, ale po zakończeniu programu nadal możesz czytać
zatrzymania ostatniej sesji, dopóki nie zaczniesz następnej.
[Rejestrujące punkty przerwania](/docs/debugging-breakpoints#recording-breakpoints) dodają zatrzymania do historii
bez zatrzymywania programu.

## Widok wątków

Stos wywołań pokazuje jeden wątek naraz, wybrany na liście rozwijanej wątków
nad nim (**Debugowanie: Wybierz wątek…**, `debug.chooseThread`, otwiera ją
z klawiatury). Przełącznik **Wątki** obok tej listy
(`debug.toggleThreadsView`) zastępuje ramki i listę wszystkimi
wątkami programu. **Debugowanie: Wątki**
(`debug.threads`, także w **Uruchom ▸ Debugger**) otwiera na nim okno Debugowanie.
Wyłącz przełącznik, aby znów zobaczyć ramki.

Każdy wiersz podaje wątek i jego stan: **Uruchomiony** albo wstrzymany i dlaczego:

- **Wstrzymany w punkcie przerwania**
- **Wstrzymany po kroku**
- **Wstrzymany na wyjątku**
- **Wstrzymany ręcznie**
- **Wstrzymany na początku**
- **Wstrzymany przy wejściu do metody**
- **Wstrzymany przy dostępie do pola**

Wątek na ekranie, którego ramki i zmienne pokazuje okno Debugowanie, jest
pogrubiony i oznaczony ▶. Wewnętrzne wątki porządkowe JVM są pomijane, chyba że
któryś z nich jest wstrzymany.

Kliknij wątek prawym przyciskiem, aby działać tylko na nim:

- **Wstrzymaj wątek** (`debug.pauseSelectedThread`), na działającym wątku, wstrzymuje tylko ten wątek; pozostałe
  działają dalej. Jego zatrzymanie jest pokazywane jak każde inne.
- **Wznów wątek** (`debug.resumeSelectedThread`), na wstrzymanym wątku, wznawia tylko ten wątek;
  pozostałe zostają wstrzymane. Jeśli był to wątek na ekranie, pokazywany jest następny wstrzymany
  wątek.
- **Pokaż ramki** (`debug.showSelectedThreadFrames`), na wstrzymanym wątku, wyłącza przełącznik i pokazuje
  stos wywołań i zmienne tego wątku. Enter lub dwukrotne kliknięcie wiersza robi to
  samo.
- **Zakończ wątek** (`debug.terminateSelectedThread`) kończy tylko ten wątek, po pytaniu, które go wymienia,
  bo nie da się tego cofnąć; program działa dalej bez niego. Jest dostępne tylko z debugerem, który potrafi zakończyć jeden
  wątek, takim jak CodeLLDB, netcoredbg lub debuger JavaScript dla workera. GDB tego nie potrafi.

Lista nadąża za każdym zatrzymaniem i Kontynuuj, a wątki, które startują lub kończą się, gdy
program działa, ją aktualizują.

W Pythonie (debugpy) Wstrzymaj wątek i Wznów wątek wstrzymują lub wznawiają cały
program, a nie jeden wątek.

## Zrzut wątków

**Debugowanie: Zrzut wątków** (`debug.threadDump`, także w **Uruchom ▸ Debugger** i
menu kontekstowych [widoku wątków](#threads-view) i stosu wywołań)
pokazuje każdy wątek programu z jego stosem wywołań, w osobnym oknie,
tak jak Get Thread Dump w IntelliJ IDEA. Wątki są wymienione po lewej
z ich stanem, wątek na ekranie pierwszy; stos wywołań zaznaczonego jest
po prawej.

Działa także na uruchomionym programie: Editora wstrzymuje go na chwilę, wykonuje
zrzut i pozwala mu działać dalej, bez przenoszenia edytora tam, gdzie program był. W ten
sposób zobaczysz, co robi program, który się zawiesił. Na wstrzymanym programie zrzut
dotyczy zatrzymania.

- **Scalaj identyczne stosy**, domyślnie włączone, umieszcza wątki o takich samych
  stosach w jednym wierszu, na przykład *worker-0 i 19 innych*, więc dwadzieścia workerów puli
  czekających w jednym miejscu czyta się jak jeden.
- Pole **Filtruj wątki i ramki** znajduje wątek po nazwie lub po tekście
  ramki.
- Enter lub dwukrotne kliknięcie ramki otwiera jej kod w jej wierszu, nawet gdy
  program poszedł dalej: zrzut jest migawką.
- **Kopiuj** (`debug.copyDump`) umieszcza zrzut w schowku jako tekst, ułożony
  tak, jak drukuje go `jstack`; **Otwórz jako tekst** (`debug.openDumpAsText`) otwiera
  go w karcie tylko do odczytu; **Pobierz ponownie** wykonuje nowy.

Wątek, który działał w chwili wykonania zrzutu, nie ma stosu wywołań, a
okno o tym informuje i proponuje Wstrzymaj, a potem Pobierz ponownie. Zdarza się to w Javie, gdy
punkt przerwania zatrzymuje tylko własny wątek (zobacz
[Wątki w programie Java](/docs/java#threads-in-a-java-program)). Zrzut wątków działa
z Javą, Pythonem, Go i każdym innym debugerem, który wyświetla wątki; gorutyny Go
są wyświetlane jako wątki.

## Stosy równoległe

**Debugowanie: Stosy równoległe** (`debug.parallelStacks`, obok Zrzutu wątków w
**Uruchom ▸ Debugger** oraz w menu widoku wątków i stosu wywołań) rysuje stos
wywołań każdego wątku jako jedno drzewo, tak jak okno Parallel Stacks w Visual Studio.
Najbardziej zewnętrzne wywołania są na dole. Wątki, które przeszły przez te same
wywołania, dzielą prostokąt, który podaje, ile wątków zawiera, a drzewo rozgałęzia się
tam, gdzie poszły różnymi drogami, więc dwadzieścia workerów czekających w jednym miejscu to jeden
prostokąt dwudziestu wątków. Ramka, której wątki są w różnych wierszach tej samej
funkcji, ma dopisek *kilka wierszy*.

Wątek na ekranie jest wyróżniony na całej drodze w górę, przez każdy prostokąt, przez który przechodzi,
aż po własną górną ramkę. Kliknięcie ramki lub Enter na niej otwiera jej wiersz.
**Kopiuj** (także `debug.copyDump`) umieszcza drzewo w schowku jako tekst z wcięciami,
a **Pobierz ponownie** rysuje je od nowa. Jak przy Zrzucie wątków, uruchomiony program jest na chwilę wstrzymywany
i działa dalej, a wątki, które działały w chwili zatrzymania i nie mają stosu do narysowania,
są zliczane w notatce. Sprawdzone z Pythonem, Javą i Go.

## Deasemblacja i pamięć

Dla C, C++, Rusta i Go trzeci obszar okna Debugowanie pokazuje kod maszynowy
i pamięć programu oraz jego konsolę, tak jak VS Code, Visual
Studio i IntelliJ. Trzy przełączniki w nagłówku obszaru przełączają między
**Konsola** (`debug.showConsoleArea`), **Deasemblacja** i **Pamięć**. **Debugowanie: Pokaż deasemblację**
(`debug.showDisassembly`) i **Debugowanie: Pokaż pamięć** (`debug.showMemory`), także
w **Uruchom ▸ Debugger**, otwierają na nich okno Debugowanie. Oba widoki wymagają
debugera, który je oferuje: robią to CodeLLDB, który debuguje Rusta, C i C++, GDB, który
debuguje C i C++, oraz Delve, który debuguje Go. Z innym debugerem widok informuje, że nie może.

**Deasemblacja** pokazuje instrukcje maszynowe wokół zaznaczonej ramki,
około 120, z ich adresami. Instrukcja, w której jest ramka, jest
oznaczona i zaznaczona, a każdy ciąg instrukcji ma etykietę z wierszem źródła,
z którego pochodzi. Kliknij dwukrotnie instrukcję, aby otworzyć jej wiersz źródła. Lista
jest wypełniana ponownie przy każdym zatrzymaniu i gdy wybierzesz inną ramkę w stosie
wywołań.

![shelf.go wstrzymany w wierszu 39 w programie Go, z widokiem Deasemblacja okna Debugowanie otwartym obok Zmiennych: instrukcje maszynowe, takie jak CALL main.discountFor(SB) i MOVSD_XMM X0, 0x58(SP), z ich adresami, ciągi z etykietami shelf.go:37, shelf.go:38 i shelf.go:39 oraz wyróżniona instrukcja, w której jest ramka](/screenshots/docs/debug-disassembly.png "Widok Deasemblacja: instrukcje wokół wiersza zatrzymania, każdy ciąg z etykietą wiersza źródła.")

Gdy lista Deasemblacja ma fokus klawiatury, **Przejdź nad** i **Wejdź do**
przechodzą po jednej instrukcji zamiast po jednym wierszu, jak w widoku Disassembly
w VS Code. **Debugowanie: Przejdź nad instrukcją**
(`debug.stepOverInstruction`) i **Debugowanie: Wejdź do instrukcji**
(`debug.stepIntoInstruction`), w **Uruchom ▸ Krokowanie**, robią to z dowolnego miejsca; Wejdź
do instrukcji podąża za wywołaniem do wywoływanej funkcji. Z debugerem, który
przechodzi tylko po wierszach, informują o tym na pasku stanu.

**Pamięć** pokazuje pamięć programu jako wiersze po 16 bajtów: adres,
bajty szesnastkowo i te same bajty jako tekst. Odczytuje 256 bajtów naraz;
przyciski ◀ i ▶ (`debug.memoryPreviousPage`, `debug.memoryNextPage`) pokazują
256 bajtów przed lub po. Wpisz adres
(`0x…`) lub wyrażenie, na przykład nazwę zmiennej, w jego polu i naciśnij
Enter: wyrażenie pokazuje pamięć, w której jest jego wartość. **Pokaż pamięć**
(`debug.viewSelectedMemory`), w menu kontekstowym zmiennej w Zmiennych,
otwiera widok przy tej zmiennej.
Pamięć, której nie da się odczytać, lub wyrażenie bez adresu widok zgłasza
sam.

Aby zmienić pamięć, gdy program jest wstrzymany, kliknij dwukrotnie wiersz widoku
Pamięć, naciśnij F2 lub wybierz **Edytuj bajty pamięci** w jego menu kontekstowym i
wpisz nowe bajty, szesnastkowo lub jako "tekst w cudzysłowie". Zapisywane są tylko bajty, które
zmieniłeś, a widok Pamięć i Zmienne pokazują nowe wartości.
Działa to w CodeLLDB, GDB i Delve.

Gdy debuger zgłosi, że pamięć się zmieniła, na przykład po ustawieniu
wartości zmiennej, widok Pamięć ponownie odczytuje swoją stronę, jeśli zmiana na nią
przypada.

### Punkty przerwania danych pod adresem

**Debugowanie: Dodaj punkt przerwania danych pod adresem…** (`debug.addDataBreakpointAtAddress`),
także w menu kontekstowym wiersza widoku Pamięć, zatrzymuje program, gdy bajty pod
adresem zostaną zapisane, jak New Data Breakpoint w Visual Studio. Pyta o
adres (z pierwszego bajtu zaznaczonego wiersza lub wpisany jako `0x…`) i o liczbę
obserwowanych bajtów, na początek 4. Lista Punkty przerwania pokazuje każdy z nich: Enter otwiera
widok Pamięć przy nim, a Alt+D go usuwa. Adres należy do jednego uruchomienia
programu i zmienia się między uruchomieniami, więc te punkty trwają przez sesję debugowania i nie są
zapisywane. Wymagają debugera, który obserwuje pamięć pod adresem (w DAP
`supportsDataBreakpointBytes`), takiego jak CodeLLDB; adapter debugowania GDB nie
oferuje punktów przerwania danych, więc tam polecenie o tym informuje.

### Punkty przerwania instrukcji

W widoku Deasemblacja kliknij margines przed adresem instrukcji,
naciśnij F9 lub użyj menu kontekstowego wiersza, aby ustawić punkt przerwania na tej jednej
instrukcji maszynowej. Program zatrzymuje się tam, a widok Deasemblacja otwiera się
przy niej. **Edytuj punkt przerwania…** na wierszu nadaje mu warunek i licznik trafień,
tak jak punktowi przerwania w wierszu. Lista Punkty przerwania pokazuje też
punkty przerwania instrukcji sesji: Enter otwiera przy jednym z nich widok Deasemblacja, a
Alt+D go usuwa. Adres należy do jednego uruchomienia programu, więc punkty przerwania
instrukcji trwają przez sesję debugowania. Działają w CodeLLDB, GDB i Delve.

## Załadowane źródła i moduły

Podczas trwania sesji dwie listy pokazują, co program załadował. Obie są w
**Uruchom ▸ Debugger** i w palecie, gdzie są wyszarzone, gdy żadna sesja nie
działa.

**Debugowanie: Załadowane źródła…** (`debug.loadedSources`), jak Loaded Scripts
w VS Code, wyświetla skrypty i pliki źródłowe załadowane przez program: najpierw pliki
twojego projektu, potem inne pliki, potem kod, który debuger ma tylko w
pamięci, taki jak własne moduły Node.js (`<node_internals>/…`) i kod uruchomiony
przez `eval`. Pisz, aby filtrować. Enter na pliku otwiera go w jego karcie, gdzie
punkty przerwania działają jak wszędzie. Enter na kodzie w pamięci otwiera go tylko do odczytu, z
tekstem podanym przez debuger, jak opisuje [Kod bez pliku](#code-without-a-file).

![Lista Debugowanie: Załadowane źródła… nad wstrzymaną sesją JavaScript: najpierw shelf.js oznaczony jako folder projektu, potem \<node_internals\>/_http_agent, _http_client, async_hooks, buffer i inne, każdy oznaczony tylko do odczytu, z debugera · pominięty przez skipFiles](/screenshots/docs/debug-loaded-sources.png "Załadowane źródła w sesji Node.js: najpierw plik projektu, potem własne moduły Node.js.")

**Debugowanie: Moduły…** (`debug.modules`), jak okno Modules w Visual Studio,
wyświetla biblioteki, zestawy (assemblies) lub moduły załadowane przez program, najpierw twój kod.
Każdy wiersz pokazuje, co debuger o nim mówi: czy jego symbole są
załadowane, jego wersję, czy to twój kod lub kod zoptymalizowany, jego zakres adresów
i ścieżkę. Enter lub Alt+C kopiuje ścieżkę modułu.

![Lista Debugowanie: Moduły… nad sesją C# wstrzymaną w Checkout.cs: najpierw Shelf.dll z Symbols loaded. i jego ścieżką w folderze bin/Debug/net10.0 projektu, potem System.Collections.dll, System.Console.dll, System.Linq.dll, System.Private.CoreLib.dll, System.Runtime.dll i System.Runtime.InteropServices.dll, każdy z Symbols not found. i ścieżką we współdzielonym środowisku uruchomieniowym .NET](/screenshots/docs/debug-modules.png "Moduły w sesji C#: najpierw własny zestaw programu z załadowanymi symbolami, potem używane przez niego zestawy .NET.")

Którą listę wypełnia debuger:

| Debuger | Załadowane źródła | Moduły |
| --- | --- | --- |
| JavaScript i TypeScript (vscode-js-debug) | tak | nie |
| Rust, C i C++ (CodeLLDB) | nie | tak, ze stanem symboli |
| C# (netcoredbg) | nie | tak |
| Python (debugpy) | nie | moduły, których kod działał pod debugerem, takie jak twój skrypt jako `__main__`; nie każdy import |
| Java, Go | nie | nie |

Gdy debuger nie wypełnia listy, tak jak debugery Javy i Go nie wypełniają żadnej,
polecenie informuje o tym na pasku stanu. Listy nadążają za programem, gdy
działa: źródło lub moduł, które program wyładuje, znikają z listy.

## Kod bez pliku

Gdy program JavaScript lub TypeScript zatrzyma się w kodzie albo wejdzie do kodu, który
debuger ma tylko w pamięci, takim jak kod uruchomiony przez `eval`, ten kod otwiera się w karcie tylko do odczytu, nazwanej tak, jak nazywa go debuger
(na przykład `<eval>/VM46947589`), z oznaczonym bieżącym wierszem, tak jak pokazuje go
VS Code. Karta otwiera się raz na
sesję; późniejsze zatrzymanie w tym samym kodzie wysuwa ją na wierzch. Stos wywołań
pokazuje takie ramki jak każde inne, a kliknięcie jednej otwiera jej kod.

![Karta tylko do odczytu o nazwie \<eval\>/VM46947589 z pięcioma wierszami funkcji report, wiersz 3 debugger; oznaczony jako bieżący, i okno Debugowanie ze stosem wywołań global.report:3, VM46947589 nad \<anonymous\>:26, shelf.js](/screenshots/docs/debug-eval-source.png "Kod uruchomiony przez eval, pokazany tylko do odczytu tam, gdzie się zatrzymał.")

W tej karcie można ustawiać punkty przerwania. Trwają tylko przez tę sesję debugowania:
nie są zapisywane i znikają po zakończeniu sesji, bo kod istnieje
tylko w tym uruchomieniu programu.

Wstrzymanie, gdy program czeka wewnątrz własnego kodu Node.js, na przykład w timerze,
nadal pokazuje twój wiersz, a nie wnętrze Node.js. Debuger Pythona
domyślnie pomija w stosie wywołań kod uruchomiony przez `exec`, więc w praktyce
dotyczy to JavaScriptu i TypeScriptu. Wcześniejsze zatrzymanie w takim kodzie, oglądane w
[Historii debugowania](#debug-history), nadal informuje, że nie ma źródła.
