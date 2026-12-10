---
title: Debugowanie
description: "Rozpoczynanie debugowania przez Debug Adapter Protocol: okno Debugowanie, jego klawisze i konsola oraz każde polecenie i menu debugera."
source: 74f8dddb1091
---

Editora debuguje [**Javę**](/docs/java#debugging), [**Pythona**](/docs/python#debugging),
[**JavaScript i TypeScript**](/docs/javascript-typescript#debugging) (Node.js i przeglądarki),
[**Groovy**](/docs/groovy#debugging), [**Kotlin**](/docs/kotlin#debugging),
[**Clojure**](/docs/clojure#debugging), [**Scalę**](/docs/scala#debugging), [**Go**](/docs/go#debugging),
[**Rusta**](/docs/rust#debugging), [**C i C++**](/docs/c-cpp#debugging),
[**C#**](/docs/csharp#debugging), [**Ruby**](/docs/ruby#debugging),
[**PHP**](/docs/php#debugging), [**Basha**](/docs/shell#debugging),
[**Elixira**](/docs/elixir#debugging), [**PowerShell**](/docs/powershell#debugging),
[**Dart i Flutter**](/docs/dart#debugging) oraz [**Lua**](/docs/lua#debugging) przez Debug Adapter Protocol, z oknem narzędzi Debugowanie w stylu IntelliJ (`M-g d` w Emacsie,
Ctrl+Shift+Y w CUA i Sublime Text, Ctrl+Shift+D w VS Code, Alt+5 w
IntelliJ IDEA; na macOS ⌘ zamiast Ctrl, a w IntelliJ IDEA ⌘5). Debugowanie
jest **domyślnie włączone**, a debuger każdego języka startuje, gdy tylko zostanie znaleziony
jego adapter ([Instalowanie adapterów](/docs/debugging-adapters#installing-adapters)); przełącznik to **Włącz
debugowanie (DAP)** w **Ustawienia → Debugowanie**. Konfiguracje
`.vscode/launch.json` projektu startują tak, jak uruchamia je VS Code
([Konfiguracje launch.json](/docs/debugging-sessions#launchjson-configurations)), a każdy inny
debuger, który mówi tym protokołem, można dodać
([Własne adaptery debugowania](/docs/debugging-adapters#debug-adapters-of-your-own)). Kilka programów
można debugować jednocześnie, każdy w osobnej sesji
([Kilka sesji](/docs/debugging-sessions#several-sessions)), a [konfiguracja złożona](/docs/debugging-sessions#compounds) uruchamia
kilka naraz. Skryptów powłok innych niż Bash, takich jak zsh czy fish,
nie da się debugować; [Uruchom ze śledzeniem](/docs/run-debug#run-with-trace) pokazuje każdy wiersz
skryptu w trakcie jego wykonywania.

Ta strona opisuje rozpoczynanie sesji, okno Debugowanie i każde polecenie
debugera; sesje, punkty przerwania, wartości, wątki i adaptery mają własne
strony ([Więcej o debugowaniu](#more-on-debugging)). Konfiguracja właściwa dla każdego języka,
debugowanie testów i osobliwości są na jego stronie w grupie **Języki** na pasku bocznym.

## Rozpoczynanie debugowania

1. **Ustaw punkt przerwania** w wierszu, w którym program ma się zatrzymać: kliknij
   pasek na lewo od numerów wierszy lub użyj **Debugowanie: Przełącz punkt przerwania**
   (`debug.toggleBreakpoint`) w wierszu kursora. Jego klawisz to F9 w mapach klawiszy VS
   Code, CUA i Sublime Text, Ctrl+F8 (⌘F8 na macOS) w mapie klawiszy IntelliJ
   IDEA oraz `C-c C-b` w Emacsie. Wiersz oznacza kropka.
2. **Uruchom program** pod debugerem poleceniem **Debugowanie: Start / Kontynuuj**
   (`debug.start`): F5 w mapach klawiszy VS Code, CUA i Sublime Text, Shift+F9
   (⌃D na macOS) w mapie klawiszy IntelliJ IDEA oraz `C-c C-d d` w Emacsie. Debuguje
   ono bieżący plik, tak jak **Debuguj plik** w menu kontekstowym edytora.
   W projekcie Maven lub Gradle **Debugowanie: Debuguj klasę main…**
   (`debug.mainClass`) wybiera zamiast tego klasę główną.
3. Gdy program dojdzie do punktu przerwania, zatrzymuje się tam: wiersz zostaje oznaczony,
   a [okno Debugowanie](#the-debug-window) otwiera się ze stosem wywołań,
   zmiennymi i konsolą. Przechodź przez kod poleceniami Przejdź nad, Wejdź do
   i Wyjdź z, przejdź do następnego punktu przerwania przez Start / Kontynuuj i zakończ
   sesję przez Zatrzymaj. Klawisze są w sekcji
   [Polecenia i menu](#commands-and-menus).

Co Start / Kontynuuj uruchamia dla danego pliku, na przykład testu, serwera aplikacji webowej czy
skryptu, opisuje strona każdego języka w grupie **Języki**. Aby rozpocząć sesję
inaczej, z konfiguracji launch.json, zapisanej konfiguracji uruchomienia lub
programu, który już działa, zobacz [Rozpoczynanie sesji](/docs/debugging-sessions).

Gdy pliku nie da się debugować, pasek stanu podaje powód i co zrobić: debugowanie Pythona
lub JavaScriptu jest wyłączone, nie znaleziono debugpy dla interpretera Pythona
albo nie znaleziono vscode-js-debug lub Node.js.

## Okno Debugowanie

![Program Java wstrzymany w punkcie przerwania w Shelf.java, a pod nim okno narzędzi Debugowanie: stos wywołań, drzewo zmiennych z rozwiniętą listą items i konsola](/screenshots/features/debugging.png "Wstrzymanie w punkcie przerwania: stos wywołań, zmienne i konsola w oknie Debugowanie.")

Okno Debugowanie ma widok wątków i stosu wywołań, leniwie wczytywane drzewo zmiennych z
**ustawianiem wartości**, **obserwowane wyrażenia**, [pole obliczania](/docs/debugging-values#evaluating-expressions) i
konsolę. Podczas wstrzymania **wartości
w wierszu** pojawiają się za każdym wierszem, a najechanie na zmienną pokazuje jej wartość.
Najechanie na atrybut pokazuje całe wyrażenie: `x` z `p.x` pokazuje
`p.x`, a nie zmienną o nazwie `x`. Podpowiedź zatrzymuje się na wywołaniu lub indeksie, więc
nigdy nie uruchamia kodu.

W zmiennych i obserwowanych wyrażeniach nazwa, wartość i typ każdego wiersza są pokolorowane jak
kod w bieżącym motywie edytora: ciągi znaków, liczby, stałe takie jak `true`,
`null` i `None` oraz nazwy typów, łącznie z każdym elementem wartości listy lub słownika.
Obserwowane wyrażenie, którego nie da się obliczyć, pokazuje zamiast tego komunikat debugera czerwoną
kursywą.

Gdy panel jest dość szeroki, stos wywołań, zmienne i konsola stoją obok
siebie; gdy jest wąski, układają się jedno pod drugim. Głęboki stos wywołań najpierw wyświetla 50 górnych
ramek, a więcej na żądanie ([Stos wywołań](/docs/debugging-values#the-call-stack)).
Konsola zawija długie wiersze.
Jest czyszczona przy każdym uruchomieniu i zachowywana po zakończeniu sesji, a jej
menu kontekstowe ma **Wyczyść konsolę**. Klawisz Znajdź twojej mapy klawiszy w konsoli
lub **Debugowanie: Znajdź w konsoli** (`debug.findInConsole`) z dowolnego miejsca otwiera
nad nią pasek wyszukiwania, który szuka w trakcie pisania: Enter przechodzi do następnego trafienia,
Shift+Enter do poprzedniego, a ponowne uruchomienie polecenia także przechodzi do
następnego trafienia. Konsola zachowuje ostatnie 200 000 znaków;
gdy starsze dane wyjściowe zostały odrzucone, informuje o tym wiersz stanu okna Debugowanie.

Wskaźnik obok stanu okna Debugowanie kręci się, gdy trwa budowanie przed uruchomieniem,
start sesji lub działanie programu, i zatrzymuje się, gdy program jest
wstrzymany (w punkcie przerwania, po kroku lub przez Wstrzymaj). Wstrzymaj działa tylko na działającym
programie, więc jest wyszarzone, gdy program jest wstrzymany, uruchamia się lub jest
budowany. W Javie Wstrzymaj zatrzymuje każdy wątek programu, a Kontynuuj wznawia
je wszystkie (zobacz [Wątki w programie Java](/docs/java#threads-in-a-java-program)).
**Uruchom ponownie** jest wyłączone dla debugera dołączonego do uruchomienia testu lub budowania (jego
podpowiedź wyjaśnia dlaczego); sesję rozpoczętą przez *Debugowanie → Dołącz* nadal można
uruchomić ponownie.

### Na jakim środowisku uruchomieniowym działa sesja

Obok tego stanu okno Debugowanie podaje środowisko uruchomieniowe, w którym działa debugowany
program, tak jak [robi to okno Uruchamianie](/docs/run-debug#which-runtime-a-program-runs-under):
JDK uruchomienia Java, Pythona, w którym debugpy uruchamia skrypt, lub
Node.js uruchomienia JavaScript. Nazwa znika po zakończeniu sesji.
Sesja rozpoczęta przez *Debugowanie → Dołącz* nie pokazuje żadnej, ponieważ program
już działał.

### Klawisze w oknie Debugowanie

Rozpoczęcie sesji ani zatrzymanie w punkcie przerwania nigdy nie przenosi fokusu klawiatury
do okna Debugowanie: fokus zostaje w edytorze, z kursorem w
wierszu zatrzymania. Zatrzymanie ponownie otwiera okno Debugowanie, jeśli je zamknięto.

Gdy klikniesz w okno Debugowanie, sesją sterują pojedyncze klawisze, jak w
gdb:

| Klawisz | Działanie |
| --- | --- |
| `c` | Start lub kontynuacja |
| `p` | Wstrzymanie |
| `n` | Przejście nad |
| `s` | Wejście do |
| `f` | Wyjście z (finish) |
| `u` | Uruchomienie do kursora |
| `b` | [Krok wstecz](/docs/debugging-values#stepping-backward) |
| Shift+C | [Kontynuacja wstecz](/docs/debugging-values#stepping-backward) |
| Shift+K | Zatrzymanie |
| Shift+R | Ponowne uruchomienie |

Zatrzymanie i ponowne uruchomienie wymagają Shift, więc przypadkowe `k` lub `r` wpisane na liście nic
nie robi programowi. Klawisze nie działają, gdy piszesz w polu obliczania lub
w polu wejściowym konsoli.
Praca krokowa zostawia fokus w oknie Debugowanie, więc możesz wykonywać kolejne kroki.
Podpowiedź przycisku paska narzędzi pokazuje zarówno jego klawisz w twojej mapie klawiszy, jak i klawisz w
oknie Debugowanie, na przykład „Przejdź nad (F10 · w tym oknie: N)”.

### Dane wejściowe programu w konsoli debugowania

Debugowany program w **Javie**, **Pythonie**, **JavaScripcie** lub **Ruście** może czytać
standardowe wejście z konsoli debugowania, więc program w Pythonie, który wywołuje `input()`, czeka
na wiersz tam wpisany.
Pole robi jedną z dwóch rzeczy, a jego podpowiedź mówi, którą:

- Gdy program **działa**, Enter wysyła wiersz do programu (pusty
  wiersz też się liczy).
- Gdy jest **wstrzymany**, Enter oblicza wyrażenie.

Pole przyjmuje klawisze edycji twojej mapy klawiszy, tak jak
[pola obliczania](/docs/debugging-values#typing-an-expression).

Zakończ wejście przez `Ctrl+D` w polu, menu kontekstowe konsoli lub
*Debugowanie: Zakończ wejście programu (EOF)* (`debug.endProgramInput`).

W tym trybie Editora sama uruchamia program, zamiast zostawiać to
debugerowi, i zatrzymuje go przy Zatrzymaj, Uruchom ponownie, nowym uruchomieniu, nieudanym uruchomieniu lub
zamknięciu okna. Sesja kończy się, gdy program się zakończy, po jego ostatnich
danych wyjściowych, a konsola podaje kod wyjścia. Dane wyjściowe programu w Pythonie nie są
buforowane, więc zachęta pojawia się, zanim program zacznie czekać. Wiersze zapisane na stdout
i stderr niemal w tej samej chwili mogą pojawić się w dowolnej kolejności.

Ten tryb jest **domyślnie włączony**. Przełącznik **Uruchamiaj debugowany program w konsoli
debugowania (dane wejściowe programu)** jest na karcie **Debugowane programy** w
**Ustawienia → Debugowanie** (albo użyj
*Debugowanie: Przełącz wejście programu w konsoli debugowania*,
`debug.toggleProgramConsole`) i działa od następnego uruchomienia. Dotyczy
uruchamianego programu Java lub Rust oraz programu Python lub JavaScript
uruchamianego na tym komputerze; plik Python lub JavaScript na zdalnym hoście, w WSL lub w
kontenerze nie jest objęty, podobnie jak sesje dołączone.

**Uruchom program w karcie Terminala**, tuż pod nim, uruchamia ten program
w karcie okna narzędzi [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
zamiast w konsoli debugowania. Używaj go dla programu, który rysuje na
ekranie, czyta pojedyncze klawisze lub pyta o hasło. Jego dane wyjściowe i wejściowe są
wtedy w tej karcie, która ma tytuł *Debug: \<file\>* i zostaje po zakończeniu programu.
Pierwszy wiersz konsoli debugowania podaje nazwę karty. Zakończenie programu nadal
kończy sesję, a Zatrzymaj kończy program. Domyślnie jest wyłączone i wymaga
włączonego przełącznika konsoli programu.

Przy wyłączonym przełączniku program Java uruchamia sam debuger. Program, który
dużo wypisuje, dostarcza wtedy dane wyjściowe do konsoli długo po ich zapisaniu;
sesja kończy się, a wiersz zakończenia pojawia się, gdy dotrze ich ostatnia część.
Do tego czasu stan okna Debugowanie brzmi *Program zakończył działanie, dane wyjściowe wciąż napływają*.
Konsola nadal podaje kod wyjścia programu na Linuksie i macOS, gdy
program działa na tym komputerze. Na Windows oraz na zdalnym hoście, w WSL lub w kontenerze
wyświetla zamiast tego „Program zakończył działanie.”. Dane wyjściowe programu JavaScript, łącznie z
`process.stdout.write`, nadal docierają do konsoli, ale program nie może czytać
danych wejściowych.

### Wartości i grupy w konsoli debugowania

Obiekt w konsoli debugowania można rozwinąć w miejscu, jak w drzewie
zmiennych. Wiersz zaczynający się od ▸ ma pola: kliknij go albo przenieś na niego kursor
i naciśnij Enter, aby pokazać je z wcięciem pod nim. Pole z własnymi polami
rozwija się tak samo, a drugie kliknięcie zwija wartość. Działa to dla:

- Wyrażenia obliczonego w konsoli, gdy program jest wstrzymany, z
  dowolnym debugerem. Jeśli debuger nie ma już wartości po tym, jak program
  pójdzie dalej (java-debug je zapomina), rozwinięcie o tym informuje.
- Obiektu zapisanego w logu przez program JavaScript (`console.log("user", user)`), gdy
  debuger JavaScript sam zgłasza to wywołanie: w przeglądarce oraz gdy
  dołączasz do Node.js.

Gdy debuger JavaScript zgłasza `console.log`, pokazuje też:

- **Grupy.** Wiersze `console.group()` są wcięte pod jej etykietą,
  którą można kliknąć, aby zwinąć i rozwinąć grupę, gdy się zakończy.
  Grupa `console.groupCollapsed()` zwija się sama po zakończeniu.
- **Źródło.** Plik i wiersz, który wypisał dany wiersz, za jego tekstem
  (`app.js:12`). Kliknij, aby otworzyć ten wiersz.

Program Node.js uruchomiony przez Editorę pokazuje swoje dane wyjściowe jako tekst, więc
obiekty zapisane w logu też są tam zwykłym tekstem. Aby rozwijać je w miejscu, uruchom
program z `--inspect` i użyj [Dołącz do procesu](/docs/debugging-sessions#attach-to-process).
Wyrażenia obliczone, gdy program jest wstrzymany, rozwijają się w miejscu w obu przypadkach.

## Polecenia i menu

Każde działanie debugera jest poleceniem, więc jest w palecie i można mu przypisać
klawisz w Ustawienia → Mapy klawiszy.

Gdy pliku nie da się debugować, bo jego debuger nie jest zainstalowany, a
Editora potrafi go zainstalować, plik pokazuje baner z przyciskiem **Zainstaluj**.
**Debugowanie: Pokaż dziennik adaptera debugowania** (`debug.showAdapterLog`) otwiera to, co
debuger ostatniej sesji zapisał na swoje wyjście błędów; gdy sesja kończy się,
bo jej debuger zakończył działanie, komunikat podaje nazwę debugera i dodaje jego ostatnie
wiersze.

Menu **Uruchom** wyszarza to, czego okno nie może użyć, i wyjaśnia dlaczego, gdy wskażesz
pozycję:

- Pozycja tylko dla niektórych języków podaje ich nazwy: **Debuguj klasę main (Java)…**,
  **Dołącz do zdalnego Delve (Go)…**, **Nasłuchuj Xdebug (PHP)**, **Debuguj w
  przeglądarce (JavaScript)…**, **Przełącz punkt przerwania metody (Java)**. Jest wyszarzona,
  gdy na wierzchu jest plik innego języka lub sesja innego debugera.
  Bez pliku do debugowania i bez sesji pozycje uruchamiania pozostają aktywne.
- Pozycje punktów przerwania są wyszarzone w pliku, w którym debuger nie może się zatrzymać.
- Gdy sesja działa, pozycje, których jej debuger nie oferuje, są wyszarzone: Inteligentne
  wejdź do, kroki po instrukcjach, Uruchom ramkę ponownie, deasemblacja, pamięć, Załadowane
  źródła, Moduły i punkty logowania, zależnie od debugera.

| Działanie | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Start / kontynuacja | `debug.start` | `C-c C-d d` | CUA, Sublime Text, VS Code: F5; IntelliJ: Shift+F9 |
| Kontynuacja | `debug.continue` | `C-c C-d c` | IntelliJ: F9 |
| Wstrzymanie | `debug.pause` | `C-c C-d p` | CUA, VS Code: F6 |
| Zatrzymanie | `debug.stop` | `C-c C-d k` | CUA, Sublime Text, VS Code: Shift+F5; IntelliJ: Ctrl+F2 |
| Zatrzymanie każdej sesji ([Kilka sesji](/docs/debugging-sessions#several-sessions)) | `debug.stopAll` | (paleta) | — |
| Ponowne uruchomienie | `debug.restart` | `C-c C-d r` | CUA, Sublime Text, VS Code: Ctrl+Shift+F5; IntelliJ: Ctrl+F5 |
| Przejście nad | `debug.stepOver` | `C-c C-d n` | CUA, Sublime Text, VS Code: F10; IntelliJ: F8 |
| Wejście do | `debug.stepInto` | `C-c C-d i` | VS Code: F11; CUA, Sublime Text: F11 podczas wstrzymania (w przeciwnym razie pełny ekran); IntelliJ: F7 |
| Wyjście z | `debug.stepOut` | `C-c C-d o` | CUA, Sublime Text, VS Code: Shift+F11; IntelliJ: Shift+F8 |
| Przejście nad / wejście do jednej instrukcji maszynowej ([Deasemblacja](/docs/debugging-threads#disassembly-and-memory)) | `debug.stepOverInstruction`, `debug.stepIntoInstruction` | (paleta) | — |
| Uruchomienie do kursora | `debug.runToCursor` | `C-c C-d u` | IntelliJ: Alt+F9 |
| Uruchomienie do kursora z pominięciem wszystkich punktów przerwania | `debug.forceRunToCursor` | `C-c C-d S-u` | IntelliJ: Ctrl+Alt+F9 |
| Przeskok do wiersza | `debug.jumpToLine` | `C-c C-d j` | — |
| Wejdź do przechodzi nad kodem ramki ([Nie wchodź do](/docs/debugging-values#dont-step-into)) | `debug.dontStepIntoFrame` | (paleta) | — |
| [Krok wstecz lub kontynuacja wstecz](/docs/debugging-values#stepping-backward) | `debug.stepBack`, `debug.reverseContinue` | (paleta) | — |
| Nagrywanie programu przez GDB ([Nagrywaj wykonanie](/docs/debugging-values#stepping-backward)) | `debug.toggleRecording` | (paleta) | — |
| Przełączenie punktu przerwania | `debug.toggleBreakpoint` | `C-c C-b` | CUA, Sublime Text, VS Code: F9; IntelliJ: Ctrl+F8 |
| Przełączenie tymczasowego punktu przerwania | `debug.toggleTemporaryBreakpoint` | `C-c C-d 1` | IntelliJ: Ctrl+Alt+Shift+F8 |
| Przełączenie [rejestrującego punktu przerwania](/docs/debugging-breakpoints#recording-breakpoints) | `debug.toggleRecordingBreakpoint` | (paleta) | — |
| Przełączenie punktu przerwania metody (Java) | `debug.toggleMethodBreakpoint` | `C-c C-d S-m` | — |
| Przełączenie punktu obserwacji pola (Java) | `debug.toggleFieldWatchpoint` | `C-c C-d S-w` | — |
| Przełączenie [punktu przerwania w lambdzie](/docs/debugging-breakpoints#lambda-breakpoints) (Java, JavaScript, TypeScript) | `debug.toggleLambdaBreakpoint` | `C-c C-d S-l` | CUA, Sublime Text, VS Code: Shift+F9 |
| Przełączenie [punktu przerwania w wierszu](/docs/debugging-breakpoints#inline-breakpoints) (JavaScript, TypeScript, Java) | `debug.toggleInlineBreakpoint` | (paleta) | — |
| Edycja punktu przerwania | `debug.editBreakpoint` | `C-c C-d e` | — |
| Dodanie [punktu logowania](/docs/debugging-breakpoints#logpoints) | `debug.addLogpoint` | `C-c C-d g` | — |
| Dodanie [wyzwalanego punktu przerwania](/docs/debugging-breakpoints#triggered-breakpoints), który czeka na inny | `debug.addTriggeredBreakpoint` | (paleta) | — |
| Umieszczenie punktu przerwania z wiersza kursora w [grupie](/docs/debugging-breakpoints#breakpoint-groups) | `debug.moveBreakpointToGroup` | (paleta) | — |
| Włączenie lub wyłączenie punktów przerwania grupy | `debug.toggleBreakpointGroup` | (paleta) | — |
| [Eksport lub import punktów przerwania](/docs/debugging-breakpoints#exporting-and-importing-breakpoints) | `debug.exportBreakpoints`, `debug.importBreakpoints` | (paleta) | — |
| Wybór punktów przerwania wyjątków | `debug.toggleExceptionBreakpoints` | (paleta) | — |
| Nadanie filtrowi wyjątków [warunku sprawdzanego przez debuger](/docs/debugging-breakpoints#exception-filter-conditions) | `debug.exceptionFilterCondition` | (paleta) | — |
| Zatrzymanie na wyjątku [podanego typu](/docs/debugging-breakpoints#exception-breakpoints-by-type) | `debug.addExceptionBreakpoint` | (paleta) | — |
| Ponowne pokazanie [karty wyjątku](/docs/debugging-breakpoints#exception-card) | `debug.showException` | (paleta) | — |
| Debugowanie samego bieżącego pliku, tak jak robi to **Debuguj plik** | `debug.debugFile` | (paleta) | — |
| Debugowanie klasy głównej projektu | `debug.mainClass` | (paleta) | — |
| Debugowanie klasy głównej, na której stoi kursor | `debug.mainClassAtCaret` | (paleta) | — |
| Debugowanie zapisanej konfiguracji uruchomienia | `debug.config` | (paleta) | — |
| Uruchomienie [konfiguracji launch.json](/docs/debugging-sessions#launchjson-configurations) | `debug.startConfiguration` | (paleta) | — |
| Uruchomienie [konfiguracji złożonej](/docs/debugging-sessions#compounds) | `debug.startCompound` | (paleta) | — |
| Tworzenie lub zmiana konfiguracji złożonych projektu | `debug.editCompounds` | (paleta) | — |
| Otwarcie [`debug-adapters.json`](/docs/debugging-adapters#debug-adapters-of-your-own) | `debug.editCustomAdapters` | (paleta) | — |
| Debugowanie przez narzędzie budowania | `debug.viaBuild` | (paleta) | — |
| Dołączenie do działającej maszyny JVM lub Node.js | `debug.attach` | `C-c C-d a` | — |
| Dołączenie do programu na tym komputerze ([Dołącz do procesu](/docs/debugging-sessions#attach-to-process)) | `debug.attachToProcess` | (paleta) | — |
| Dołączenie do programu pod gdbserver gdzie indziej ([Dołącz do zdalnego programu](/docs/debugging-sessions#attach-to-a-remote-program)) | `debug.attachRemote` | (paleta) | — |
| Dołączenie do programu Go pod bezgłowym Delve ([Dołącz do zdalnego Delve](/docs/debugging-sessions#attach-to-a-remote-go-program)) | `debug.attachRemoteGo` | (paleta) | — |
| Ponowne dołączenie do ostatniego adresu | `debug.reattach` | `C-c C-d S-a` | — |
| Otwarcie [zrzutu pamięci](/docs/debugging-sessions#opening-a-core-dump) | `debug.openCoreDump` | (paleta) | — |
| [Nasłuchiwanie Xdebug](/docs/php#debugging) | `debug.listenXdebug` | (paleta) | — |
| Otwarcie [okna Obliczanie](/docs/debugging-values#the-evaluate-window) | `debug.evaluate` | `C-c C-d x` | IntelliJ: Alt+F8 |
| Przejście do [pola obliczania](/docs/debugging-values#the-evaluate-field-in-variables) w zmiennych | `debug.focusEvaluate` | (paleta) | — |
| Przypięcie wartości do wiersza kursora ([przypięte wartości](/docs/debugging-values#pinned-values)) | `debug.pinValue` | (paleta) | — |
| Odpięcie wartości z wiersza kursora | `debug.unpinLine` | (paleta) | — |
| Pokazywanie liczb szesnastkowo | `debug.toggleHex` | (paleta) | — |
| Pokazanie jednej liczby w innym systemie ([Pokaż wartość jako](/docs/debugging-values#show-value-as)) | `debug.showSelectedAsHex`, `debug.showSelectedAsDecimal`, `debug.showSelectedAsBinary`, `debug.showSelectedAsOctal`, `debug.showSelectedAsCharacter`, `debug.showSelectedAsDefault` | (paleta) | — |
| Pokazywanie wartości bez twoich [rendererów typów](/docs/debugging-values#type-renderers) | `debug.muteRenderers` | (paleta) | — |
| Pokazanie każdego wątku ([widok wątków](/docs/debugging-threads#threads-view)) | `debug.threads` | (paleta) | — |
| Ukrycie lub pokazanie gorutyn środowiska uruchomieniowego Go albo ich filtrowanie ([Gorutyny](/docs/go#goroutines)) | `debug.toggleRuntimeGoroutines`, `debug.filterGoroutines` | (paleta) | — |
| Wykonanie [zrzutu wątków](/docs/debugging-threads#thread-dump) | `debug.threadDump` | (paleta) | — |
| Narysowanie stosów wszystkich wątków jako jednego drzewa ([Stosy równoległe](/docs/debugging-threads#parallel-stacks)) | `debug.parallelStacks` | (paleta) | — |
| Przechodzenie wstecz lub dalej po wcześniejszych zatrzymaniach ([Historia debugowania](/docs/debugging-threads#debug-history)) | `debug.historyBack`, `debug.historyForward` | (paleta) | — |
| Lista zatrzymań sesji | `debug.showHistory` | (paleta) | — |
| Pokazanie [widoku deasemblacji lub pamięci](/docs/debugging-threads#disassembly-and-memory) | `debug.showDisassembly`, `debug.showMemory` | (paleta) | — |
| Lista [załadowanych źródeł lub modułów](/docs/debugging-threads#loaded-sources-and-modules) programu | `debug.loadedSources`, `debug.modules` | (paleta) | — |
| Włączenie lub wyłączenie debugera dowolnego języka, z wyjątkiem Javy i Firefoksa | `debug.toggleAdapter` | (paleta) | — |
| Ustawienie ścieżki adaptera | `debug.setAdapterPath` | (paleta) | — |
| Zmiana ustawienia w **Ustawienia → Debugowanie** | `debug.changeSetting` | (paleta) | — |

Kolumna **Klawisz Emacs** to domyślna mapa klawiszy Emacs; **Inne mapy klawiszy** podaje
skróty, które przypisują mapy klawiszy CUA, Sublime Text, VS Code i IntelliJ IDEA (— gdy
żadna ich nie przypisuje). Na macOS używają one zwykle ⌘ zamiast Ctrl;
[spis skrótów klawiszowych](/keybindings) wymienia każdą mapę klawiszy, a
[Klawisze debugera](/docs/keymaps#debugger-keys) je porównuje.

Polecenia kroków są też
przyciskami w oknie Debugowanie, a większość działań debugera jest w menu **Uruchom**.
Jego najwyższy poziom ma Start / Kontynuuj, Debuguj klasę main, Dołącz, Zatrzymaj, Zatrzymaj wszystkie
i Uruchom ponownie. Reszta jest w czterech podmenu:

- **Uruchom i dołącz**: Uruchom wybraną konfigurację i Debuguj wybraną konfigurację (`run.selectedConfig`, `debug.selectedConfig`), Uruchom
  konfigurację, Uruchom konfigurację złożoną, Edytuj konfiguracje złożone, Dołącz do procesu, Dołącz do
  zdalnego programu, Dołącz do zdalnego Delve, Dołącz ponownie, Otwórz zrzut pamięci, Nasłuchuj
  Xdebug, Debuguj w przeglądarce i Dołącz do przeglądarki.
- **Krokowanie**: Wstrzymaj, kroki po wierszach lub po instrukcjach, Inteligentne wejdź do
  ([Java](/docs/java#stepping-through-java-code)), Uruchom do kursora, Wymuś uruchomienie do
  kursora, Uruchom ramkę ponownie, Nie wchodź do tego oraz Nagrywaj wykonanie, Krok wstecz
  i Kontynuuj wstecz.
- **Punkty przerwania**: Przełącz punkt przerwania i inne rodzaje punktów przerwania (z
  punktami logowania i wyzwalanymi punktami przerwania), Edytuj punkt przerwania, lista punktów przerwania,
  grupy, eksport i import, Wycisz punkty przerwania, punkty przerwania wyjątków i
  Dodaj punkt przerwania wyjątku.
- **Debugger**: Zastosuj zmiany kodu, obliczanie, obserwowane wyrażenia, przypięte wartości,
  wartości szesnastkowe, Wycisz renderery typów, Pokaż wyjątek, Historia debugowania,
  widok wątków, Zrzut wątków, Stosy równoległe, widoki Załadowane źródła, Moduły,
  deasemblacji i pamięci oraz Edytuj adaptery debugowania.

## Więcej o debugowaniu

Pozostałe części debugera mają własne strony:

- [Sesje debugowania i dołączanie](/docs/debugging-sessions): kilka sesji naraz, konfiguracje launch.json, konfiguracje złożone, dołączanie do działającego lub zdalnego programu i otwieranie zrzutu pamięci.
- [Punkty przerwania](/docs/debugging-breakpoints): punkty przerwania w wierszu, warunkowe, punkty logowania, tymczasowe, wyzwalane, w lambdach, w wierszu, metod, pól i wyjątków oraz zarządzanie nimi, grupowanie i udostępnianie.
- [Praca krokowa i podgląd wartości](/docs/debugging-values): praca krokowa, uruchamianie do kursora i krokowanie wstecz; drzewo zmiennych, obserwowane wyrażenia, obliczanie wyrażeń i sposoby oglądania wartości.
- [Wątki, historia i pamięć](/docs/debugging-threads): Historia debugowania, widok wątków, zrzuty wątków, Stosy równoległe, deasemblacja i pamięć, załadowane źródła i kod bez pliku.
- [Adaptery debugowania i zdalne debugowanie](/docs/debugging-adapters): instalowanie adaptera debugowania każdego języka, dodawanie własnego debugera oraz debugowanie na zdalnym hoście, w kontenerze lub w WSL.

## Powiązane strony

Wysyłanie żądań HTTP z plików `.http` opisuje strona
[Klient HTTP](/docs/http-client). Zadania Maven, Gradle, npm, Cargo, Go, sbt,
Mill, Scala CLI, Clojure CLI, Leiningen i Babashka opisuje strona
[Narzędzia budowania](/docs/build-tools). Pierwsze budowanie w folderze, z wrapperem
lub bez, najpierw prosi o [zaufanie folderowi](/docs/trusted-folders),
ponieważ budowanie uruchamia kod dostarczony przez repozytorium; tylko o buildy Go
nie ma pytania, bo `go build` nigdy nie uruchamia kodu modułu.
