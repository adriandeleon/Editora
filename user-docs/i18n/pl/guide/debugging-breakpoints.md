---
title: Punkty przerwania
description: "Punkty przerwania w wierszu, warunkowe, punkty logowania, tymczasowe, wyzwalane, w lambdach, w wierszu, metod, pól i wyjątków oraz zarządzanie nimi, grupowanie i udostępnianie."
source: c3e0b7b9a38c
---

Część strony [Debugowanie](/docs/debugging), która opisuje rozpoczynanie sesji, okno Debugowanie i wymienia każde polecenie debugera.

Punkty przerwania znajdują się na skrajnie lewym pasku marginesu i są zapisywane dla każdego projektu. Kliknij
pasek, aby ustawić lub usunąć punkt; każdy rodzaj opisany niżej ma własne polecenie i symbol.

## Edytuj punkt przerwania

**Edytuj punkt przerwania** (`debug.editBreakpoint`, `C-c C-d e` w mapie klawiszy Emacs,
także w menu kontekstowym punktu przerwania) to formularz z polami **Warunek**, **Liczba trafień**, **Komunikat
logu** (który zmienia punkt w [punkt logowania](#logpoints), zapisujący do logu i nigdy niewstrzymujący programu),
przełącznikiem **Włączony**, polem **Usuń po trafieniu**, które czyni go
[tymczasowym punktem przerwania](#temporary-breakpoints), **Zapisz i kontynuuj**,
które czyni go [rejestrującym punktem przerwania](#recording-breakpoints), **Czekaj na**,
które czyni go [wyzwalanym punktem przerwania](#triggered-breakpoints),
**Grupa**, które umieszcza go w [grupie](#breakpoint-groups), oraz trzema
[filtrami](#breakpoint-filters), które ograniczają go do niektórych wątków, wywołujących lub jednego
obiektu. Jego tytuł podaje plik i wiersz, na przykład *Edytuj
punkt przerwania — Main.java:27*, a kod wiersza jest pokazany nad polami, ponieważ
formularz może zasłonić ten wiersz. Liczba trafień sprawia, że punkt zatrzymuje tylko przy tym trafieniu: `5`
zatrzymuje przy piątym. Python przyjmuje też formy takie jak `>= 3` lub `% 2`; pozostałe
debugery przyjmują tylko liczbę, a podpowiedź w polu mówi, które. Punkt przerwania
z warunkiem lub liczbą trafień jest rysowany jako warunkowy. Punkty przerwania w zamkniętych
plikach też są uwzględniane.

![Formularz Edytuj punkt przerwania dla wiersza 50 pliku Shelf.java nad edytorem: kod wiersza nad polami, pole Warunek z wpisanym item.price() > 1.0, pusty Komunikat logu, pole Liczba trafień z podpowiedzią Każde trafienie — lub liczba: 5 zatrzymuje na piątym trafieniu, zaznaczone Włączony, Usuń po trafieniu oraz przyciski Anuluj i OK](/screenshots/docs/edit-breakpoint.png "Edytuj punkt przerwania: warunek, liczba trafień lub komunikat logu, który zmienia go w punkt logowania.")

## Przesunięte i niezweryfikowane punkty przerwania

Debuger może ustawić punkt przerwania w innym wierszu niż wybrany: w
Pythonie punkt przerwania w pustym wierszu lub wierszu komentarza trafia do pobliskiego wiersza z kodem.
Punkt przerwania przesuwa się wtedy do tego wiersza, a pasek stanu o tym informuje. Jeśli ten wiersz
ma już punkt przerwania, przesunięty zostaje usunięty, a ten, który już tam był,
razem ze swoim warunkiem, zostaje zachowany.

Gdy sesja działa, punkt przerwania, którego debuger **nie zweryfikował** (jego kod
nie został jeszcze załadowany lub wiersz nie ma kodu), jest rysowany jako pusty pierścień, z
wyjaśnieniem debugera w podpowiedzi. Każdy punkt przerwania jest pusty od początku
sesji, dopóki debuger nie odpowie, a znaczniki wracają do normalnego wyglądu po zakończeniu
sesji.

## Zarządzanie punktami przerwania

Symbol punktu przerwania pokazuje jego rodzaj kształtem, a także kolorem: kropka dla
zwykłego punktu przerwania, romb dla punktu logowania, dwie kreski „=” dla punktu przerwania z
warunkiem lub liczbą trafień, „1” dla
[tymczasowego punktu przerwania](#temporary-breakpoints), λ dla
[punktu przerwania w lambdzie](#lambda-breakpoints), fiolet z pierścieniem dla
[rejestrującego punktu przerwania](#recording-breakpoints), klepsydra dla
[wyzwalanego punktu przerwania](#triggered-breakpoints) i szarość dla wyłączonego. Javowe
[punkty przerwania metod i punkty obserwacji pól](#method-breakpoints-and-field-watchpoints)
mają własne znaczniki w wierszu swojej składowej.
Podpowiedź podaje warunek, komunikat logu, liczbę trafień i grupę oraz informuje, gdy punkt jest
wyłączony, usuwany po trafieniu, zapisywany w Historii debugowania lub czeka na inny
punkt przerwania. Liczba
trafień zatrzymuje przy tym trafieniu także w Javie: `3` zatrzymuje przy trzecim wykonaniu wiersza.

Kliknij symbol prawym przyciskiem, aby uzyskać **Edytuj punkt przerwania…**, **Włącz punkt przerwania** lub
**Wyłącz punkt przerwania**, **Usuń punkt przerwania**, **Dodaj wyzwalany punkt przerwania…**,
**Przenieś punkt przerwania do grupy…** i **Punkty przerwania…**; w wierszu, który zaczyna
lambdę lub, w JavaScripcie i TypeScripcie, funkcję, menu ma też
**Zatrzymaj na wierszu** i **Zatrzymaj w lambdzie n** (zobacz
[Punkty przerwania w lambdach](#lambda-breakpoints)). Menu kontekstowe edytora ma
podmenu **Punkty przerwania** z każdym działaniem punktu przerwania dla wiersza: Przełącz
punkt przerwania, Przełącz tymczasowy punkt przerwania, Przełącz rejestrujący punkt przerwania, Przełącz
punkt przerwania w lambdzie w wierszu, który zaczyna lambdę, Dodaj punkt logowania, Dodaj wyzwalany
punkt przerwania, Edytuj punkt przerwania, Przenieś punkt przerwania do grupy, Włącz / wyłącz
punkt przerwania, a potem Punkty przerwania… i Wycisz punkty przerwania. Gdy program jest
wstrzymany, menu edytora ma też Uruchom do kursora,
[Wymuś uruchomienie do kursora](/docs/debugging-values#force-run-to-cursor), Pokaż wartość przy kursorze,
[Oblicz wyrażenie](/docs/debugging-values#the-evaluate-window) i Dodaj do obserwowanych.

Kliknij pasek marginesu, aby przełączyć punkt przerwania; Shift+kliknięcie dodaje
[punkt logowania](#logpoints). Punktu przerwania nie da się ustawić w pustym wierszu ani w wierszu zawierającym tylko
komentarz; pasek stanu o tym informuje. Usunięcie jest zawsze możliwe. Wiersz z
samym zamykającym `}` przyjmuje punkt przerwania.

Usunięcie skonfigurowanego punktu przerwania o nic nie pyta: z warunkiem, komunikatem
logu, liczbą trafień, grupą lub filtrem, punktu przerwania metody lub punktu obserwacji
pola z warunkiem albo
[punktu przerwania wyjątku według typu](#exception-breakpoints-by-type). Pasek stanu
informuje o usunięciu, a
[**Edycja: Cofnij ostatnie usunięcie**](/docs/undo-history#undo-last-removal)
(`edit.undoRemoval`, w menu Edycja; bez klawisza, dopóki go nie przypiszesz) przywraca
ostatni usunięty w dawnej postaci, z warunkiem, grupą i filtrami. Robi to
samo dla [obserwowanego wyrażenia](/docs/debugging-values#watches) i [przypiętej wartości](/docs/debugging-values#pinned-values). Gdy punktu przerwania
nie da się przywrócić na miejsce (plik został zamknięty, wiersz brzmi inaczej
lub jest na nim nowy punkt przerwania), polecenie o tym informuje i niczego nie zmienia. Zwykły
punkt przerwania nie jest zapamiętywany: kliknięcie ustawia go ponownie.

**Debugowanie: Punkty przerwania…** (`C-c C-d l`; Ctrl+Shift+F8 w mapie klawiszy IntelliJ,
⇧⌘F8 na macOS) wyświetla każdy punkt przerwania. Każdy wiersz ma symbol rodzaju z marginesu, plik,
wiersz i kod, a pod nimi to, co punkt robi (jego warunek lub komunikat logu), oraz
jego folder, względem projektu (żaden dla pliku w katalogu głównym projektu) lub z
folderem domowym skróconym do `~`. Gdy nie ma punktów przerwania, lista podpowiada, jak
ustawić pierwszy. Punkt przerwania, który czeka na inny, podaje na który, na przykład *Czeka na trafienie
shelf.js:12*, a punkt w [grupie](#breakpoint-groups) podaje jej nazwę, na przykład
*Grupa: checkout*. Pisz, aby filtrować listę według pliku, kodu lub nazwy grupy; Enter przechodzi
do zaznaczonego punktu przerwania, Alt+E go włącza lub wyłącza, Alt+D go usuwa,
Alt+G włącza lub wyłącza całą jego grupę, a Alt+M wycisza wszystkie. To
własne klawisze listy w każdej mapie klawiszy: w Emacsie Alt+G nie uruchamia tu klawiszy przejścia
`M-g`. Javowe
[punkty przerwania metod i punkty obserwacji pól](#method-breakpoints-and-field-watchpoints)
są wyświetlane po punktach przerwania w wierszach.

**Debugowanie: Wycisz punkty przerwania** (`C-c C-d m`) wyłącza każdy punkt przerwania bez
usuwania go, dopóki nie uruchomisz polecenia ponownie. Powstrzymuje też punkty przerwania wyjątków przed
zatrzymywaniem programu; twoje wybory dla przechwyconych i nieprzechwyconych wracają, gdy
je wyłączysz. Gdy punkty przerwania są wyciszone, każdy symbol jest przygaszony, podpowiedź symbolu mówi,
że żaden z nich nie zatrzymuje programu, Wycisz punkty przerwania jest zaznaczone w
Uruchom ▸ Punkty przerwania, a wiersz stanu okna Debugowanie mówi „punkty przerwania wyciszone”.
Editora zapamiętuje ten wybór dla każdego projektu, więc wyciszony projekt jest nadal wyciszony
po ponownym otwarciu. **Debugowanie: Włącz / wyłącz punkt przerwania** (`C-c C-d t`)
przełącza punkt przerwania w wierszu kursora. Te polecenia są w
**Uruchom ▸ Punkty przerwania**.

## Punkty logowania

Punkt logowania zapisuje komunikat do logu przy każdym wykonaniu swojego wiersza, a program działa dalej
bez zatrzymywania się, jak `print`, którego nie musisz dodawać do kodu i potem
usuwać. IntelliJ IDEA nazywa je niewstrzymującymi punktami przerwania z komunikatem logu,
a VS Code nazywa je logpoints.

Aby dodać taki punkt w jednym kroku, kliknij z **Shift** margines punktów przerwania w wierszu,
jak w IntelliJ, lub uruchom **Debugowanie: Dodaj punkt logowania…** (`debug.addLogpoint`;
`C-c C-d g` w mapie klawiszy Emacs) w wierszu kursora. Jest też w podmenu
**Punkty przerwania** menu kontekstowego edytora i w **Uruchom ▸ Punkty przerwania**. Mały formularz,
*Dodaj punkt logowania* z plikiem i wierszem w tytule, pyta tylko o
**Komunikat logu**. Umieść wyrażenie w nawiasach klamrowych, aby dołączyć jego wartość:
`{item.name}: total = {total}`. Gdy program jest wstrzymany, pole uzupełnia
`{expression}` przy kursorze, tak jak pełny formularz
[Edytuj punkt przerwania](#edit-breakpoint).

![Formularz Dodaj punkt logowania — shelf.js:13 nad edytorem: kod wiersza total += subtotal; nad polem Komunikat logu zawierającym {item.name}: total = {total}, podpowiedź, że wpis trafia do logu przy każdym wykonaniu wiersza, a program się nie wstrzymuje, oraz przyciski Anuluj i OK](/screenshots/docs/debug-add-logpoint.png "Dodaj punkt logowania pyta tylko o komunikat; nawiasy klamrowe dołączają wartość.")

OK zmienia wiersz w punkt logowania, rysowany jako niebieski romb, a pasek stanu informuje,
że zapisuje do logu i nigdy nie wstrzymuje programu. OK jest wyszarzone, gdy komunikat jest pusty, więc
formularz nigdy nie zostawia punktu przerwania, który zatrzymuje program; Anuluj niczego nie dodaje.
W wierszu, który ma już punkt przerwania, formularz otwiera się z jego bieżącym
komunikatem, a OK zmienia tylko komunikat: warunek i liczba trafień zostają.
Wiersz bez kodu jest odrzucany, tak jak dla punktu przerwania. Zwykłe kliknięcie
marginesu nadal przełącza zwykły punkt przerwania.

Przy każdym wykonaniu wiersza komunikat, z wypełnionymi wartościami, pojawia się w
konsoli okna Debugowanie. Warunek lub liczba trafień, ustawione w
**Edytuj punkt przerwania**, decydują, które wykonania wiersza trafiają do logu.

Komunikat może też podać, gdzie został zapisany, za pomocą tokenów tracepointów Visual Studio:
`$FUNCTION` dla funkcji lub metody, `$CALLER` dla tej, która ją wywołała,
`$CALLSTACK` dla całego stosu wywołań (jedna ramka na wiersz, pod komunikatem)
oraz `$TID` i `$TNAME` dla identyfikatora i nazwy wątku, jak w
`total = {total} in $FUNCTION, called from $CALLER`. Żaden debuger nie zna tych
tokenów, więc punkt logowania, który używa jednego z nich, przy każdym trafieniu krótko wstrzymuje program,
gdy Editora zapisuje komunikat, a potem pozwala mu działać dalej.

![Sesja JavaScript wstrzymana w wierszu 20 pliku shelf.js, niebieski romb punktu logowania w wierszu 13 i konsola okna Debugowanie z czterema zapisanymi wierszami: 'Pencil': total = 0, 'Notebook': total = 4.800000000000001, 'Stapler': total = 13.05 i 'Marker': total = 21.950000000000003](/screenshots/docs/debug-logpoint-console.png "Każde przejście pętli zapisuje wiersz w konsoli; program nigdy się tam nie zatrzymał.")

Własny debuger JVM Editory, który debuguje [Groovy](/docs/groovy#debugging),
[Kotlin](/docs/kotlin#debugging), [Clojure](/docs/clojure#debugging) i
[skrypty Scala](/docs/scala#debugging), nie obsługuje jeszcze punktów logowania:
punkt logowania nie jest tam ustawiany, a jego podpowiedź wyjaśnia dlaczego. netcoredbg, debuger C#, sam ich nie zapisuje, więc
robi to Editora: przy każdym trafieniu program krótko się wstrzymuje, każde `{expression}` jest
obliczane w miejscu zatrzymania, komunikat trafia do konsoli debugowania, a
program działa dalej. Edytor nie przechodzi do wiersza, a zatrzymanie nie jest
zachowywane w [Historii debugowania](/docs/debugging-threads#debug-history).

## Tymczasowe punkty przerwania

Tymczasowy punkt przerwania jest usuwany, gdy program się na nim zatrzyma, więc zatrzymuje
program tylko raz. **Debugowanie: Przełącz tymczasowy punkt przerwania**
(`C-c C-d 1`; Ctrl+Alt+Shift+F8 w mapie klawiszy IntelliJ, ⌥⇧⌘F8 na macOS) działa
w wierszu kursora:

- w wierszu bez punktu przerwania dodaje tymczasowy;
- w wierszu ze zwykłym punktem przerwania czyni ten punkt tymczasowym,
  zachowując jego warunek i liczbę trafień;
- w wierszu z tymczasowym punktem przerwania usuwa go.

Polecenie jest też w **Uruchom ▸ Punkty przerwania** i w podmenu
**Punkty przerwania** menu kontekstowego edytora. W **Edytuj punkt przerwania** pole **Usuń po trafieniu** zmienia dowolny punkt przerwania w
tymczasowy lub z powrotem.

Kropka tymczasowego punktu przerwania nosi „1” (punkt z warunkiem lub liczbą trafień
pokazuje zamiast tego kreski „=”), a jego podpowiedź i wiersz w **Debugowanie: Punkty przerwania…**
mówią *Usuwany po trafieniu*. Gdy program się na nim zatrzyma, Editora go usuwa, także
z działającej sesji, a pasek stanu mówi *Tymczasowy punkt przerwania w wierszu
N trafiony i usunięty.* Tymczasowy punkt przerwania z warunkiem lub liczbą trafień jest
usuwany dopiero wtedy, gdy rzeczywiście zatrzyma program. Punkt logowania nigdy nie zatrzymuje
programu, więc nigdy nie jest usuwany.

## Rejestrujące punkty przerwania

Rejestrujący punkt przerwania zachowuje zatrzymanie, zamiast pozostać zatrzymanym. Przy każdym
trafieniu [Historia debugowania](/docs/debugging-threads#debug-history) zachowuje to zatrzymanie, ze stosem wywołań,
lokalnymi wartościami zatrzymanej ramki, twoimi obserwowanymi wyrażeniami i wartościami w wierszu,
a program od razu działa dalej. Edytor nie przechodzi do wiersza, a
konsola debugowania odnotowuje każde zatrzymanie jako *Zapisane zatrzymanie n:*, a za tym miejsce, w którym nastąpiło.
Potem Wstecz, Dalej i Pokaż historię wartości czytają zapisane zatrzymania jak
każde inne, więc możesz prześledzić, jak zmieniała się wartość w wielu przebiegach pętli,
bez przechodzenia krokowo przez każdy z nich. Tak działają tracepointy Visual Studio i
niewstrzymujące punkty przerwania IntelliJ, z tą różnicą, że wartości są zachowywane, a nie
zapisywane do logu.

**Debugowanie: Przełącz rejestrujący punkt przerwania** (`debug.toggleRecordingBreakpoint`, w
**Uruchom ▸ Punkty przerwania** i podmenu **Punkty przerwania** menu kontekstowego edytora) działa
w wierszu kursora:

- w wierszu bez punktu przerwania dodaje rejestrujący;
- w wierszu ze zwykłym punktem przerwania sprawia, że ten punkt rejestruje,
  zachowując jego warunek i liczbę trafień;
- w wierszu z rejestrującym punktem przerwania usuwa go.

W **Edytuj punkt przerwania** pole **Zapisz i kontynuuj** zmienia dowolny punkt przerwania w
rejestrujący lub z powrotem. Rejestrujący punkt przerwania jest rysowany na fioletowo z pierścieniem,
a jego podpowiedź mówi *Zapisywany w Historii debugowania; program działa dalej*.
Warunek lub liczba trafień nadal decydują, kiedy zapisuje. Punkt logowania nigdy nie zatrzymuje
programu, więc niczego nie zapisuje.

Sesja zapisuje najwyżej 500 zatrzymań. Potem rejestrujący punkt przerwania zatrzymuje
program jak zwykły, a pasek stanu wyjaśnia dlaczego. Zatrzymuje też
jak zwykle, gdy Historia debugowania jest wyłączona w **Ustawienia → Debugowanie →
Historia**, bo nie ma gdzie zachować zatrzymania.

## Wyzwalane punkty przerwania

Wyzwalany punkt przerwania czeka, aż zostanie trafiony inny punkt przerwania. Do tego czasu
nie zatrzymuje programu; od tej chwili zatrzymuje jak każdy inny punkt przerwania,
do końca tej sesji debugowania. W następnej sesji znów czeka. Używaj go,
gdy wiersz wykonuje się często, ale ma znaczenie dopiero po czymś innym: na przykład
punkt przerwania w pętli, który powinien zatrzymać dopiero po nadejściu konkretnego
żądania. To odpowiednik triggered breakpoint z VS Code, opcji IntelliJ IDEA
*Disable until hitting the following breakpoint* i opcji Visual Studio *Only
enable when the following breakpoint is hit*.

**Debugowanie: Dodaj wyzwalany punkt przerwania…** (`debug.addTriggeredBreakpoint`) działa w
wierszu kursora. Wyświetla pozostałe punkty przerwania w wierszach, z ich plikiem, wierszem i
kodem; wybierz ten, na który ma czekać. Wiersz dostaje punkt przerwania, jeśli go nie ma,
a zwykły zachowuje swój warunek i liczbę trafień. Punkt przerwania, na który już
czeka, jest zaznaczony, a ponowne jego wybranie sprawia, że punkt zatrzymuje jak
zwykle. Lista pomija każdy punkt przerwania, który czeka, bezpośrednio lub przez
inne, na ten, więc dwa punkty przerwania nigdy nie czekają na siebie nawzajem. Gdy nie ma
innego punktu przerwania, na który można czekać, pasek stanu prosi, by najpierw go ustawić.
Polecenie jest w palecie, w **Uruchom ▸ Punkty przerwania**, w podmenu
**Punkty przerwania** menu kontekstowego edytora i w menu punktu przerwania na marginesie. W **Edytuj
punkt przerwania** pole **Czekaj na** robi to samo; wybierz *Żaden inny punkt
przerwania*, aby przestać czekać.

![shelf.js z punktami przerwania w wierszach 12 i 13 oraz, w wierszu 21, punktem przerwania z klepsydrą; nad edytorem lista Debugowanie: Dodaj wyzwalany punkt przerwania… dla wiersza 21 z zaznaczonym shelf.js:12 const subtotal = item.price * item.qty; i pod nim shelf.js:13 total += subtotal;](/screenshots/docs/debug-triggered-breakpoint.png "Wyzwalany punkt przerwania w wierszu 21 czeka na ten w wierszu 12.")

Wyzwalany punkt przerwania ma na kropce klepsydrę, a jego podpowiedź mówi
*Czeka na trafienie shelf.js:12*. Gdy sesja działa, a jego wyzwalacz nie został
trafiony, jest rysowany jako pusty, a jego podpowiedź mówi *Oczekiwanie: shelf.js:12 nie został
trafiony w tej sesji*. Gdy wyzwalacz zatrzyma program, pasek stanu
i konsola debugowania o tym informują, na przykład *shelf.js:12 został trafiony: punkt przerwania, który
na niego czeka, teraz zatrzymuje*. [Rejestrujący punkt przerwania](#recording-breakpoints) też może
być wyzwalaczem: zapisuje zatrzymanie i pozwala czekającym punktom przerwania zatrzymywać.

Czekanie obsługuje Editora, a nie debuger, więc wyzwalane punkty przerwania
działają z każdym debugerem, który uruchamia Editora, i w plikach, które nie są otwarte. Są
zapisywane razem z punktami przerwania projektu, a powiązanie przetrwa edycję pliku
i przesunięcie wierszy. Jeśli usuniesz punkt przerwania, na który czeka, wyzwalany
punkt przerwania staje się zwykłym i od razu zatrzymuje. Wyzwalaczami mogą być tylko punkty przerwania w wierszach;
[punkt przerwania metody ani punkt
obserwacji pola](#method-breakpoints-and-field-watchpoints) nie może.

## Filtry punktów przerwania

Punktowi przerwania w wierszu, przez który przechodzi wiele wątków lub wywołujących, można kazać zatrzymywać
tylko dla tych, które cię interesują, tak jak robią to filtry punktów przerwania w IntelliJ IDEA.
[Edytuj punkt przerwania](#edit-breakpoint) ma do tego trzy pola:

- **Tylko w wątkach:** zatrzymuje tylko w wątkach, których nazwa pasuje, na przykład
  `worker-*`.
- **Tylko przy wywołaniu z:** zatrzymuje tylko wtedy, gdy funkcja, która wywołała tę,
  pasuje, na przykład `OrderService.save`.
- **Tylko na oznaczonym obiekcie:** zatrzymuje tylko wtedy, gdy `this` (`self` w Pythonie, Ruby
  i Ruście, `$this` w PHP) jest obiektem, któremu nadano tę etykietę przez
  [Oznacz obiekt](/docs/debugging-values#marking-objects).

Wzorce rozdziela się przecinkami, `*` i `?` są symbolami wieloznacznymi, `!` przed
wzorcem go wyklucza, a wielkość liter jest pomijana: `worker-*, !worker-0` to każdy
worker poza pierwszym. Punkt przerwania z filtrami jest rysowany jako warunkowy, a
jego podpowiedź i lista punktów przerwania je podają, na przykład *Tylko w wątkach:
`worker-*`*.

Filtry sprawdza Editora, a nie debuger, więc działają z
każdym językiem. Przy każdym trafieniu Editora sprawdza wątek, wywołującego i
obiekt, a gdy któryś nie pasuje, pozwala programowi działać dalej bez pokazywania
zatrzymania. [Liczba trafień](#edit-breakpoint) i
[komunikat logu](#logpoints) filtrowanego punktu przerwania uwzględniają tylko trafienia, które przejdą przez filtry.

Aby zatrzymywać na jednym obiekcie, oznacz go przy pierwszym zatrzymaniu na punkcie przerwania: dopóki żaden obiekt
nie ma etykiety, filtr instancji przepuszcza każde trafienie, a gdy jakiś
ją ma, następne zatrzymania dotyczą tego obiektu.

## Grupy punktów przerwania

Punkty przerwania można umieszczać w nazwanych grupach, jak w IntelliJ IDEA, i włączać lub
wyłączać całą grupę naraz: punkty przerwania dla jednego błędu lub dla jednej części
programu mogą pozostać ustawione, gdy pracujesz nad czymś innym.

**Debugowanie: Przenieś punkt przerwania do grupy…** (`debug.moveBreakpointToGroup`) pyta o
grupę punktu przerwania z wiersza kursora: wybierz jedną z istniejących grup,
wpisz nową nazwę lub zostaw puste, aby nie przypisywać grupy. Jest w **Uruchom ▸ Punkty przerwania**, w
podmenu **Punkty przerwania** menu kontekstowego edytora i w menu punktu przerwania na marginesie. W
wierszu bez punktu przerwania pasek stanu o tym informuje. W **Edytuj punkt przerwania**
pole **Grupa** robi to samo.

**Debugowanie: Włącz / wyłącz grupę punktów przerwania…** (`debug.toggleBreakpointGroup`)
wyświetla grupy, każdą z liczbą jej punktów przerwania, zaznaczoną (✓), gdy wszystkie
są włączone, i oznaczoną –, gdy tylko niektóre. Wybranie grupy włącza wszystkie jej
punkty przerwania albo wyłącza wszystkie, gdy wszystkie już są włączone. Działająca sesja
dostaje informację od razu. Punkty przerwania w nieotwartych plikach też się dostosowują, podobnie jak
punkty przerwania metod i punkty obserwacji pól, które trafiły do grupy z
[zaimportowanego pliku](#exporting-and-importing-breakpoints).

W **Debugowanie: Punkty przerwania…** każdy wiersz podaje swoją grupę, wpisanie nazwy grupy
wyświetla jej punkty przerwania, a Alt+G włącza lub wyłącza grupę zaznaczonego wiersza.

![Lista Punkty przerwania nad shelf.js: shelf.js:12 i shelf.js:13, puste, oznaczone Wyłączony · Grupa: checkout, oraz shelf.js:21 oznaczony Czeka na trafienie shelf.js:12 · Grupa: report; wiersz klawiszy kończy się na Alt+G włącza/wyłącza grupę i Alt+M wycisza wszystkie](/screenshots/docs/debug-breakpoint-groups.png "Lista Punkty przerwania z wyłączoną grupą checkout.")

## Eksportowanie i importowanie punktów przerwania

**Debugowanie: Eksportuj punkty przerwania…** (`debug.exportBreakpoints`) zapisuje twoje
punkty przerwania do pliku, który możesz zachować lub udostępnić koledze z zespołu, tak jak
Export Breakpoints w Visual Studio. Gdy niektóre punkty przerwania są w grupach, najpierw
pyta, czy zapisać wszystkie, czy tylko jedną grupę. Plik zachowuje dla każdego
punktu przerwania warunek, komunikat logu, liczbę trafień, lambdy, informację, czy zapisuje, czy
jest usuwany po trafieniu, grupę i punkt przerwania, na który czeka, razem z
punktami przerwania metod i punktami obserwacji pól. Pliki wewnątrz projektu są zapisywane
względem niego, więc plik działa w innej kopii projektu. Kod
wiersza w [zaszyfrowanym pliku](/docs/encrypted-files) jest w nim pomijany.

**Debugowanie: Importuj punkty przerwania…** (`debug.importBreakpoints`) ponownie ustawia punkty przerwania
z takiego pliku. Każdy trafia do wiersza, w którym jest teraz jego kod, więc edycje
od eksportu nie umieszczają go w złym wierszu. Wiersz, który ma już
punkt przerwania, zachowuje własny, a punkty przerwania w plikach, których nie ma, są
pomijane. Pasek stanu je zlicza, na przykład *Zaimportowano 5 punktów przerwania; 1 już
ustawionych, 0 w nieznalezionych plikach.* Działająca sesja dostaje zaimportowane punkty przerwania od
razu, w plikach otwartych i zamkniętych. Plik, który nie jest plikiem punktów przerwania Editory,
lub plik zapisany przez nowszą Editorę jest odrzucany i nic nie zostaje zaimportowane.

Oba polecenia są w **Uruchom ▸ Punkty przerwania** i w palecie.

## Punkty przerwania w lambdach

W Javie punkt przerwania w wierszu zatrzymuje raz, gdy wykonuje się jego wiersz, i nigdy wewnątrz
lambdy w tym wierszu. Na `items.forEach(x -> System.out.println(x));`
zatrzymuje przed wywołaniem `forEach`, a nie przy każdym wykonaniu ciała lambdy, ponieważ ciało
wykonuje się później, jako osobny kod. Punkt przerwania w lambdzie zatrzymuje właśnie tam. W JavaScripcie
i TypeScripcie to samo dotyczy funkcji strzałkowych i wyrażeń funkcyjnych:
na `items.filter((item) => item.price < 1)` punkt przerwania w lambdzie zatrzymuje w
`item.price < 1` raz dla każdego elementu.

**Debugowanie: Przełącz punkt przerwania w lambdzie** (`debug.toggleLambdaBreakpoint`) ustawia
punkt przerwania, który zatrzymuje wewnątrz lambdy, w której jest kursor, lub w pierwszej w
wierszu kursora, przy każdym wykonaniu jej ciała, z parametrami lambdy w
zmiennych. Jego klawisze to Shift+F9 (⇧F9 na macOS) w mapach klawiszy VS Code, CUA i Sublime
Text oraz `C-c C-d S-l` w mapie klawiszy Emacs. Jest w
**Uruchom ▸ Punkty przerwania** oraz w podmenu **Punkty przerwania** menu kontekstowego edytora w
wierszu, który zaczyna lambdę.

- W wierszu bez punktu przerwania dodaje taki, który zatrzymuje tylko w tej lambdzie.
- W wierszu z punktem przerwania dodaje tę lambdę do miejsc, w których zatrzymuje.
- Na lambdzie, w której punkt przerwania już zatrzymuje, usuwa tę lambdę, a
  punkt przerwania usuwa, gdy nie zatrzymuje nigdzie indziej.

Pasek stanu mówi, co zrobiono, na przykład *Punkt przerwania w lambdzie 1 w wierszu 12.* W
wierszu, który nie zaczyna żadnej lambdy, o tym informuje, a w innych językach mówi, że punkty
przerwania w lambdach są dla plików Java, JavaScript i TypeScript.

Kliknij prawym przyciskiem kropkę punktu przerwania w wierszu z lambdami, aby wybrać, gdzie
zatrzymuje, w dowolnym połączeniu: **Zatrzymaj na wierszu** (**Debugowanie: Przełącz zatrzymanie na
wierszu**, `debug.toggleStopOnLine`, w wierszu kursora) oraz **Zatrzymaj w lambdzie 1**,
**Zatrzymaj w lambdzie 2**… dla każdej lambdy, którą zaczyna wiersz, numerowanych od lewej,
każda z początkiem swojej lambdy.
Co najmniej jedna pozycja zostaje włączona: gdy żadna lambda nie jest zaznaczona, punkt przerwania znów zatrzymuje na
wierszu.

![Shelf.java z punktem przerwania w wierszu 56, .filter(item -> item.price() < 1.0), z λ na kropce, oraz menu kontekstowe kropki: Edytuj punkt przerwania…, Wyłącz punkt przerwania, Usuń punkt przerwania, niezaznaczone Zatrzymaj na wierszu, zaznaczone Zatrzymaj w lambdzie 1: item -> item.price() < 1.0) i Punkty przerwania…](/screenshots/docs/debug-lambda-breakpoint.png "Punkt przerwania w lambdzie: λ na kropce i menu, które wybiera, gdzie zatrzymuje.")

Taki punkt przerwania ma na kropce λ, a jego podpowiedź mówi *Zatrzymuje się także w
lambdzie 1* lub *Zatrzymuje się tylko w lambdzie 1*. Zachowuje warunek, liczbę trafień i
komunikat logu dla każdego miejsca, w którym zatrzymuje, i jest zapisywany razem z punktami przerwania
projektu. Lambdy są zapamiętywane według numeru w wierszu, więc edycja wcześniej
w wierszu ich nie gubi; gdy wiersz nie ma już danej lambdy,
punkt przerwania zatrzymuje zamiast tego na wierszu.

W JavaScripcie i TypeScripcie lambdy wiersza to jego funkcje strzałkowe
(łącznie z funkcjami `async` i tymi z typem zwracanym TypeScript, takimi jak
`async (id): Promise<Item> => …`) oraz wyrażenia `function`,
które nie zaczynają wiersza, na przykład wywołanie zwrotne przekazane jako
`function (item) { … }`. Deklaracja funkcji, która zaczyna swój wiersz, nie potrzebuje
punktu przerwania w lambdzie: punkt przerwania w wierszu już w niej zatrzymuje. Strzałki wewnątrz
ciągów znaków, literałów szablonowych i komentarzy się nie liczą. Punkt przerwania zatrzymuje tam,
gdzie zaczyna się ciało funkcji: na wyrażeniu po `=>` lub na pierwszej instrukcji
w jej nawiasach klamrowych.

Java, JavaScript i TypeScript mają punkty przerwania w lambdach. Pozostałe języki JVM
i pozostałe debugery używają punktów przerwania w wierszach.

## Punkty przerwania w wierszu

Punkt przerwania w wierszu zatrzymuje tam, gdzie wiersz się zaczyna. Na `load(); render(items);`
zatrzymuje przed wykonaniem `load()`. Punkt przerwania w wierszu (inline) zatrzymuje zamiast tego w dalszej pozycji
wiersza: przed `render(items)`, gdy `load()` już się wykonało.

**Debugowanie: Przełącz punkt przerwania w wierszu** (`debug.toggleInlineBreakpoint`) umieszcza go
przy kursorze. Jest w podmenu **Punkty przerwania** menu kontekstowego edytora w plikach
Java, JavaScript i TypeScript oraz w palecie poleceń; nie ma
własnego klawisza. To, gdzie trafia, zależy od debugera:

- **Podczas debugowania debugerem JavaScript lub debugerem Javy w
  wierszu, który ma już punkt przerwania,** Editora pyta debuger, gdzie
  wiersz może się zatrzymać. Punkt przerwania trafia na ostatnią z tych pozycji w miejscu kursora lub
  przed nim.
- **W JavaScripcie i TypeScripcie bez działającego debugera** trafia na
  początek słowa przy kursorze. Debuger przesuwa go do najbliższego miejsca,
  w którym może się zatrzymać, gdy sesja startuje.
- **W Javie, z kursorem w lambdzie,** jest to
  [punkt przerwania w lambdzie](#lambda-breakpoints) w tej lambdzie.
- **Inne języki** wymagają działającego debugera, który podaje, gdzie jego wiersze mogą
  się zatrzymać. Debuger Pythona i debugery Rust/C/C++ (CodeLLDB, GDB) nie podają
  kolumn, więc na razie dotyczy to JavaScriptu, TypeScriptu i Javy.

W wierszu bez punktu przerwania dodaje taki, który zatrzymuje tylko tam. W wierszu
z punktem przerwania dodaje tę pozycję do miejsc, w których zatrzymuje. Ponownie w tej samej
pozycji usuwa ją, a punkt przerwania usuwa, gdy nie
zatrzymuje nigdzie indziej. Pasek stanu mówi, co zrobiono, na przykład
*Punkt przerwania w wierszu 12, kolumna 9.*

Każda pozycja pokazuje w kodzie małą czerwoną kropkę, szarą, gdy punkt przerwania jest
wyłączony. Kropka punktu przerwania na marginesie ma λ, które mają punkty przerwania w lambdach,
a jego podpowiedź mówi *Zatrzymuje się także w kolumnie 9* lub *Zatrzymuje się tylko w kolumnie 9*.
Pozycje są zapisywane razem z punktami przerwania projektu. Podążają za pisaniem w
swoim wierszu; pozycja za podziałem wiersza, który tam wpiszesz lub usuniesz, zostaje
odrzucona.

## Punkty przerwania metod i punkty obserwacji pól

W Javie punkt przerwania może dotyczyć metody lub pola zamiast wiersza.

**Debugowanie: Przełącz punkt przerwania metody** (`debug.toggleMethodBreakpoint`,
`C-c C-d S-m`) zatrzymuje program przy wejściu do metody, w której jest kursor,
zanim wykona się jej ciało. Obejmuje każde przeciążenie o tej nazwie w tej klasie, ale
nie metodę w podklasie. **Debugowanie: Przełącz punkt obserwacji pola**
(`debug.toggleFieldWatchpoint`, `C-c C-d S-w`) zatrzymuje program, gdy
pole zadeklarowane w wierszu kursora zostaje przypisane, w dowolnej instancji klasy.
Uruchom dowolne z nich ponownie na tej samej metodzie lub polu, aby je usunąć; pasek stanu mówi,
co dodano lub usunięto. Oba są w **Uruchom ▸ Punkty przerwania**. Mapa klawiszy
IntelliJ IDEA nie ma dla nich klawiszy.

Poza metodą lub polem pytają o nie po nazwie: klasa, `#` i
składowa, na przykład `com.example.Order#total` lub `com.example.Order#count`. Pole
zaczyna się od wypełnionej klasy kursora. Klasę zagnieżdżoną zapisuje się przez
`$`, jak w `com.example.Order$Line#price`. `com.example.Order::total` i
`com.example.Order.total()` są odczytywane tak samo.

Gdy program jest wstrzymany, **Przerwij przy zmianie wartości** w menu kontekstowym drzewa
zmiennych (`debug.watchSelectedField`) ustawia punkt obserwacji pola na polu, które pokazuje wiersz, na
przykład polu `this` lub rozwiniętego obiektu. Zmiennej lokalnej nie da się
obserwować, a pasek stanu o tym informuje.

Punkty przerwania metod i punkty obserwacji pól są zapisywane dla projektu razem z punktami
przerwania w wierszach i dostaje je każda sesja Java. **Debugowanie: Punkty przerwania…** wyświetla
je po punktach przerwania w wierszach, jako *Punkt przerwania metody* lub *Punkt obserwacji pola,
zatrzymuje przy: przypisaniu*. Tam Alt+E włącza lub wyłącza wybrany, Alt+D go usuwa,
a Enter otwiera metodę lub pole, znalezione przez serwer języka Java.
**Wycisz punkty przerwania** wycisza je razem z pozostałymi, a
[Wymuś uruchomienie do kursora](/docs/debugging-values#force-run-to-cursor) je pomija. Gdy któryś zatrzyma program,
wiersz stanu okna Debugowanie mówi *Wstrzymano przy wejściu do metody* lub
*Wstrzymano przy dostępie do pola*.

Każdy z nich jest oznaczony na marginesie w wierszu deklaracji swojej składowej, w otwartym
pliku Java: kropka ze strzałką wchodzącą w nią dla punktu przerwania metody, w wierszu
każdego przeciążenia, w którym zatrzymuje, oraz kropka z okiem dla punktu obserwacji pola.
Znacznik jest złoty, gdy punkt przerwania ma warunek lub liczbę trafień, szary, gdy
jest wyłączony, i przygaszony, gdy punkty przerwania są wyciszone. Najedź na niego, aby zobaczyć, czym jest,
na przykład nazwę metody i *Punkt przerwania metody*; kliknij go, aby go usunąć.
Kliknij go prawym przyciskiem, aby uzyskać **Wyłącz punkt przerwania** lub **Włącz punkt przerwania**,
**Usuń punkt przerwania metody** lub **Usuń punkt obserwacji pola** oraz
**Punkty przerwania…**. Z klawiatury **Debugowanie: Włącz lub wyłącz punkty przerwania
metod w wierszu** (`debug.toggleMarkedMembersEnabled`) i **Debugowanie: Usuń
punkty przerwania metod w wierszu** (`debug.removeMarkedMembers`) działają na znacznikach
wiersza kursora. Znacznik podąża za swoją składową podczas edycji. Gdy wiersz ma też
punkt przerwania w wierszu, margines pokazuje punkt przerwania w wierszu, a kliknięcie w
nieoznaczonym wierszu nadal ustawia punkt przerwania w wierszu.

![Shelf.java ze znacznikiem punktu obserwacji pola, kropką z okiem, obok wiersza 13, private final List\<Item\> items;, oraz znacznikiem punktu przerwania metody, kropką ze strzałką wchodzącą w nią, obok wiersza 39, Receipt checkout(int limit) {](/screenshots/docs/debug-member-marks.png "Punkt obserwacji pola oznaczony przy swoim polu i punkt przerwania metody przy swojej metodzie.")

Znaczniki są umieszczane na podstawie konspektu pliku z serwera języka Java, więc
bez niego ich nie ma; punkty przerwania nadal zatrzymują program. Tylko
debuger Javy ma punkty przerwania metod i punkty obserwacji pól.

## Punkty przerwania wyjątków

**Debugowanie: Punkty przerwania wyjątków…** (`debug.toggleExceptionBreakpoints`) wyświetla
filtry wyjątków debugera dla języka bieżącej sesji (lub
aktywnego pliku, gdy żadna sesja nie działa). Znacznik wyboru oznacza te, które są
włączone; wybranie jednego włącza go lub wyłącza, także w trakcie sesji.

| Język | Filtry | Włączone na starcie |
| --- | --- | --- |
| Python | Wyjątki zgłoszone, Wyjątki nieprzechwycone, Wyjątki nieprzechwycone w kodzie użytkownika | Wyjątki nieprzechwycone |
| Java | Wyjątki przechwycone, Wyjątki nieprzechwycone | brak |
| JavaScript | Wyjątki przechwycone, Wyjątki nieprzechwycone | brak |
| Groovy, Kotlin, Clojure, Scala | Wyjątki przechwycone, Wyjątki nieprzechwycone | Wyjątki nieprzechwycone |
| Rust | Rust: on panic | Rust: on panic |
| C i C++ (CodeLLDB) | C++: on throw, C++: on catch | C++: on throw |
| C# | C#: user-unhandled exceptions, C#: all exceptions | C#: user-unhandled exceptions |
| Ruby | Ruby: any raised exception, Ruby: RuntimeError | brak |
| PHP | PHP: exceptions, errors, warnings, notices, deprecations, everything | brak |
| Dart i Flutter | Wszystkie wyjątki, Wyjątki nieprzechwycone | Wyjątki nieprzechwycone |
| JavaScript w Firefoksie | Wszystkie wyjątki, Wyjątki nieprzechwycone, Debugger Statements | Debugger Statements |

Go nie ma żadnych do wyboru: Delve sam zatrzymuje się na panice. Debuger Lua
też sam zatrzymuje się na nieprzechwyconym błędzie. Elixir i PowerShell nie mają żadnych, a Bash
nie ma wyjątków.

### Warunki filtrów wyjątków

Niektóre debugery przyjmują warunek dla własnych filtrów wyjątków: na przykład
Wyjątki przechwycone i Wyjątki nieprzechwycone debugera JavaScript.
**Debugowanie: Warunek filtra wyjątków…** (`debug.exceptionFilterCondition`)
proponuje te filtry debugera działającej sesji, które go przyjmują, i pyta
o warunek, który debuger sprawdza przy zgłoszeniu wyjątku: zatrzymuje
tylko wtedy, gdy warunek jest spełniony. To, do czego może się odwoływać warunek, zależy od
debugera; debuger JavaScript nazywa wyjątek `error`, jak w
`error.name === "TypeError"` lub `error.message.includes("timeout")`. Pole
podaje, co debuger przekazał o tym Editorze. Nadanie warunku filtrowi,
który jest wyłączony, włącza ten filtr; pusty warunek go czyści. Lista Punkty przerwania
wyjątków pokazuje warunek każdego filtra za jego nazwą, a
warunki są zapisywane z projektem.

To nie jest warunek
[punktu przerwania wyjątku według typu](#exception-breakpoints-by-type), który Editora
oblicza w ramce, która zgłosiła wyjątek, dla każdego debugera. Warunek filtra należy do
debugera, więc mają go tylko debugery, które go oferują, a Editora może ustalić,
które z filtrów go przyjmują, dopiero po rozpoczęciu sesji.

**Debugowanie: Przerwij na przechwyconych wyjątkach** zatrzymuje wszędzie tam, gdzie zgłaszany jest wyjątek,
nawet taki, który program przechwytuje. **Debugowanie: Przerwij na nieprzechwyconych wyjątkach** zatrzymuje na
wyjątku, którego nic nie przechwytuje. Oba są w Uruchom ▸ Punkty przerwania, zaznaczone, gdy są włączone,
oraz w menu przycisku ⚠ na pasku narzędzi okna Debugowanie. Gdy któryś
jest włączony, ⚠ jest rysowany kolorem akcentu, a jego podpowiedź mówi, które są włączone.
Działają na język działającej sesji, a w przeciwnym razie na język aktywnego pliku, a
Editora zapamiętuje twój wybór dla każdego projektu. Aby zatrzymywać tylko na niektórych klasach wyjątków Java,
wymień je, rozdzielone przecinkami, w **Punkty przerwania na wyjątkach: tylko te
klasy** na karcie Java w **Ustawienia → Debugowanie** (na przykład
java.lang.IllegalStateException). Gdy pole jest puste, oba zatrzymują na każdym wyjątku.

Przy zatrzymaniu na wyjątku wiersz, który go zgłosił, jest rysowany na czerwono,
[karta wyjątku](#exception-card) otwiera się pod nim, a typ i
komunikat wyjątku są w górnym wierszu zmiennych.

Sesja startuje z filtrami, które jej debuger włącza domyślnie, więc
program Python zatrzymuje się tam, gdzie zgłaszany jest nieprzechwycony wyjątek, z
typem i komunikatem wyjątku w oknie Debugowanie i na pasku stanu. W
Pythonie `sys.exit()` z niezerowym kodem też liczy się jako nieprzechwycony wyjątek;
Kontynuuj kończy wtedy program. Editora zapamiętuje twój wybór dla każdego języka i
każdego projektu.

## Punkty przerwania wyjątków według typu

Aby zatrzymywać tylko na niektórych wyjątkach, podaj ich typ, tak jak w punktach przerwania wyjątków
IntelliJ IDEA. **Debugowanie: Dodaj punkt przerwania wyjątku…**
(`debug.addExceptionBreakpoint`, także w **Uruchom ▸ Punkty przerwania**) otwiera formularz
z polami:

- **Typ wyjątku**: typ lub wzorce rozdzielone przecinkami. `*` i `?` są
  symbolami wieloznacznymi, a `!` przed wzorcem go pomija, więc działają `java.io.*`, `*Error`
  i `!InterruptedException`. Wzorzec pasuje do pełnego typu lub jego
  ostatniej części, więc `KeyError` pasuje do `KeyError` w Pythonie. Puste oznacza dowolny typ.
- **Język**: język, którego wyjątków dotyczy.
- **Warunek** (opcjonalny): wyrażenie obliczane tam, gdzie wyjątek został
  zgłoszony. `KeyError` z `order.id == 42` zatrzymuje na błędzie tego jednego zamówienia i
  przepuszcza pozostałe.
- **Włączony**.

Gdy program jest zatrzymany na wyjątku, formularz proponuje typ tego wyjątku.
Podklasy nie są dopasowywane automatycznie: podaj je lub użyj wzorca
takiego jak `*IOException`.

Program zatrzymuje się wtedy tylko na pasującym wyjątku; pozostałe są przepuszczane.
Wyjątek, którego nic nie przechwytuje, zawsze zatrzymuje, a gdy **Przerwij na przechwyconych
wyjątkach** jest włączone, każdy wyjątek zatrzymuje jak dotąd. Jeśli warunku nie da się
obliczyć, program się zatrzymuje, a pasek stanu wyjaśnia dlaczego.

Punkty przerwania wyjątków są wyświetlane w **Debugowanie: Punkty przerwania wyjątków…**, po
własnych filtrach debugera. Wybierz jeden, aby go edytować, wyłączyć lub usunąć.
Są zapisywane dla projektu, razem z pozostałymi punktami przerwania, i działają z każdym
językiem, którego debuger zatrzymuje się na wyjątkach.

## Karta wyjątku

Gdy program zatrzyma się na wyjątku, pod wierszem, który go zgłosił, otwiera się karta,
raz na zatrzymanie. Jej tytuł mówi, jakiego rodzaju jest to zatrzymanie:

- **Nieprzechwycony wyjątek**, na czerwono, dla wyjątku, którego nic nie przechwytuje;
- **Wyjątek (przechwycony)** dla wyjątku, który program przechwytuje;
- **Wyjątek**, gdy debuger tego nie podaje. Debuger Javy to
  podaje.

Pod tytułem są typ wyjątku i jego komunikat. Gdy debuger
je przesyła, karta wyświetla też wyjątki, które go spowodowały, każdy w wierszu
**Spowodowany przez**, oraz ślad stosu. Debugery Pythona i JavaScript
je przesyłają; debuger Javy przesyła tylko typ i komunikat.

- **Kopiuj** kopiuje typ, komunikat, przyczyny i ślad stosu; to samo
  robi **Debugowanie: Kopiuj wyjątek** (`debug.copyException`).
- **Nie zatrzymuj na przechwyconych wyjątkach** pojawia się przy przechwyconym wyjątku, gdy
  **Przerwij na przechwyconych wyjątkach** jest włączone, i wyłącza to, więc program już
  nie zatrzymuje się na wyjątkach, które przechwytuje.

Karta nigdy nie przejmuje fokusu, więc pisanie zostaje w edytorze. Esc w edytorze,
✕ karty lub kliknięcie w dowolnym innym miejscu ją zamyka, podobnie jak Kontynuuj, krok,
wybranie innej ramki w stosie wywołań lub zakończenie sesji. Podąża za swoim
wierszem podczas przewijania i zamyka się, gdy wiersz zniknie z ekranu.

**Debugowanie: Pokaż wyjątek** (`debug.showException`, w **Uruchom ▸ Debugger**, gdy
program jest wstrzymany) otwiera kartę ponownie. Jeśli pokazana jest inna ramka, najpierw wraca
do ramki, która zgłosiła wyjątek. Gdy program nie zatrzymał się na
wyjątku, pasek stanu o tym informuje.
