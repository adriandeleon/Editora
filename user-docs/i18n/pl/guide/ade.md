---
title: ADE (sesje agentów)
description: "Drugie okno Editory zbudowane wokół sesji agentów — ich lista ze wszystkich projektów, każda we własnym worktree Git, z planem, diffem, terminalem, plikami, testami i problemami obok transkrypcji."
source: 338398fe1070
---

**ADE** (agentic development environment, środowisko programistyczne dla agentów) to drugi
rodzaj okna Editory, stworzony do uruchamiania agentów kodujących. Okno IDE jest zbudowane
wokół twoich plików, a ADE wokół **sesji**. Sesja to nazwa, jaką ADE nadaje czatowi z agentem,
jak nazywa go panel Agent AI w IDE. ADE wyświetla sesje ze wszystkich twoich projektów,
pokazuje transkrypcję otwartej sesji pośrodku, a obok niej jeden panel boczny z tym, co
ta sesja robi — jej planem, zmianami, terminalem w jej folderze, testami i
problemami.

Uruchamia tych samych agentów co panel [Agent AI](/docs/ai#ai-agent), w tej samej
Editorze, na tych samych sesjach. Jest w wersji **alfa**: mówi o tym nagłówek, a elementy
wymienione w sekcji [Czego jeszcze nie ma](#not-there-yet) dopiero się pojawią.

## Kiedy go używać

| Używaj panelu Agent AI w oknie IDE, gdy… | Używaj ADE, gdy… |
| --- | --- |
| sam pracujesz nad kodem i prosisz agenta o pomoc na boku | agent wykonuje pracę, a ty obserwujesz, odpowiadasz i przeglądasz |
| wystarczy jedna sesja naraz | kilka sesji działa jednocześnie, w jednym projekcie lub w kilku |
| chcesz od razu mieć edycje agenta w otwartych buforach | każda sesja ma pracować na własnej gałęzi, z dala od twoich plików |
| potrzebujesz w sesji debugera, narzędzi Spring lub propozycji edycji | głównie czytasz transkrypcje, odpowiadasz na prośby o zgodę i zachowujesz lub cofasz fragmenty |

Możesz używać obu. Sesja rozpoczęta w jednym pojawia się w drugim, a otwarcie pliku
z ADE przenosi cię do okna IDE.

## Zanim zaczniesz

ADE uruchamia agenta skonfigurowanego dla panelu Agent AI:

1. Włącz AI i Agenta AI. W nowej Editorze oba są wyłączone. Dopóki są
   wyłączone, puste okno ADE i okno dialogowe **Nowa sesja** pokazują komunikat **AI jest
   wyłączona w Editora** z przyciskiem **Włącz AI**, który włącza oba, tak jak
   **Włącz AI** i **Włącz Agenta AI** w **Ustawienia → AI** (zobacz
   [Włączanie](/docs/ai#turning-it-on)). Agent to program na twoim
   komputerze: wysyła twoje prompty i czytane pliki do swojego dostawcy
   (Anthropic w przypadku Claude Code). Przycisk **Zacznij** pozostaje nieaktywny, dopóki AI nie jest włączona.
   Karta pustego okna oferuje też pole **Pozwól też agentom używać narzędzi Editora
   (serwera MCP)**, domyślnie niezaznaczone. Zaznacz je, a **Włącz AI** zada to samo
   pytanie o bezpieczeństwo co przełącznik MCP w IDE, a potem włączy serwer razem z AI;
   **Anuluj** w tym pytaniu zostawia AI włączoną, a narzędzia wyłączone.
2. Zainstaluj agenta ACP i sprawdź jego polecenie w **Ustawienia → Agent AI**.
   Puste okno ADE wyświetla agentów znalezionych na tym komputerze. Gdy nie
   znajdzie żadnego, mówi, jak zainstalować Claude Code, z linkiem do strony tego podręcznika
   o konfigurowaniu agenta.

Główny przycisk pustego okna to pierwszy krok, który jeszcze trzeba zrobić: **Włącz AI**,
gdy AI jest wyłączona, brak przycisku, gdy nie znaleziono agenta, a potem **Nowa sesja**.
W niskim oknie jego kolumnę można przewijać.

Jeśli AI zostanie później wyłączona, otwarcie sesji lub wysłanie do niej promptu pokazuje *AI jest
wyłączona, więc żaden agent nie może działać*, z przyciskiem **Włącz AI** obok.

Gdy ADE jest pierwszym oknem, jakie Editora kiedykolwiek otwiera, jego puste okno pyta też,
które skróty znają twoje palce, tak jak ekran powitalny IDE: wybierz mapę klawiszy albo
zostaw obecną.

## Otwieranie ADE

Na jedną Editorę przypada jedno okno ADE. Otwórz je w dowolny z tych sposobów:

- Z okna IDE: **Okno → Otwórz ADE** (`window.openAde`),
  `Ctrl+Alt+A` (`⌥⌘A` na Macu, `C-x 5 a` w mapie klawiszy Emacs). Otwiera się na
  projekcie tego okna albo wysuwa się na wierzch, jeśli jest już otwarte.
- Z wiersza poleceń: `editora --ade` otwiera samo ADE, a
  `editora --ade --project DIR` otwiera je na projekcie. Pliki podane w tym samym
  poleceniu otwierają się obok w oknie IDE. Drugie `editora --ade`,
  gdy Editora działa, wysuwa otwarte ADE na wierzch.
- Przy każdym uruchomieniu: **Ustawienia → Obszar roboczy → Uruchamianie → Uruchamiaj z** wybiera, co otwiera
  zwykłe uruchomienie `editora`: **IDE** (domyślnie), **ADE (alfa)** albo
  **Oba**. **Okno: Uruchamiaj z…** (`window.setStartWith`) ustawia to z
  palety poleceń. `editora --ade` otwiera ADE niezależnie od tego ustawienia.

### Powrót do IDE

Nagłówek ADE ma przycisk **Pokaż okno IDE**, a **Okno → Pokaż okno IDE**
robi to samo. Tak samo działa skrót, który otworzył ADE: `Ctrl+Alt+A`
przełącza między dwoma oknami. Pokazuje okno IDE na folderze otwartej
sesji (na jej worktree, jeśli go ma); gdy żadna sesja nie jest otwarta — na
projekcie ADE, gdy [Projekty](/docs/workspace) są włączone, w przeciwnym razie ostatnio używane okno IDE,
a w ostateczności nowe. **Okno → Pokaż okno IDE z projektem** otwiera
zamiast worktree projekt sesji.

Worktree otwiera się w IDE jako projekt tymczasowy: nie jest dodawany do twojej
listy projektów i zostaje zapomniany, gdy jego okno IDE się zamknie. Jeśli miałeś
już projekt dla tego folderu, używany jest właśnie on i zostaje.

### Jak powiązane są oba okna

- **Jedna lista sesji.** Pasek boczny ADE i lista [Czaty](/docs/ai#chats) panelu IDE
  to ta sama lista. Sesję dodaną, przemianowaną,
  zarchiwizowaną lub usuniętą w jednym od razu widać w drugim.
- **Jeden agent na sesję.** Sesja prowadzona przez okno IDE jest widoczna na żywo w ADE:
  oba pokazują tę samą transkrypcję, a prompt wpisany w którymkolwiek trafia do tego samego
  agenta. Ponowne otwarcie w IDE sesji, którą prowadzi ADE, wysuwa ADE na wierzch
  na tej sesji zamiast uruchamiać drugiego agenta.
- **Pliki otwierają się w IDE.** Link do pliku w transkrypcji oraz **Pokaż w IDE**
  w panelach bocznych otwierają plik w oknie IDE jego folderu, w razie potrzeby
  otwierając takie okno.
- **Edycje trafiają do twoich buforów.** Gdy agent zmienia plik otwarty w
  oknie IDE, zmiana trafia do bufora tego okna i można ją cofnąć. Plik,
  który nie jest otwarty, jest zapisywany na dysku, a najpierw powstaje jego kopia w [historii lokalnej](/docs/local-history).
- **Zamykanie.** Editora kończy pracę, gdy zamknie się ostatnie okno dowolnego rodzaju:
  zamknięcie ostatniego okna IDE zostawia działające ADE, a zamknięcie ADE bez
  otwartego okna IDE kończy pracę. **Plik → Zakończ** pyta „Zakończyć Editorę?” i podaje, ilu
  agentów pracuje i w których terminalach działa program, bo zatrzymają się
  razem z nią, a potem jak zwykle pyta o niezapisane pliki w oknach IDE; gdy otwarte jest tylko
  ADE, pyta tylko wtedy, gdy coś działa. Zamknięcie ADE, gdy sesje
  pracują, wymaga potwierdzenia (**Zamknij i zatrzymaj**), podobnie jak archiwizacja pracującej
  sesji (**Archiwizuj i zatrzymaj**); sesje zostają na liście.

ADE zapamiętuje swój rozmiar, położenie i szerokości kolumn, a dla każdej sesji panel
boczny, który zostawiłeś otwarty, i jego szerokość. Panel boczny startuje zamknięty, żeby
transkrypcja miała miejsce: nowa sesja zaczyna z zamkniętym panelem, a otwiera się on tylko
wtedy, gdy o to poprosisz (zobacz [Panele boczne](#side-panes)).

### Pierwsze uruchomienie

Dopóki ADE nie ma żadnej sesji, jego środkowa kolumna wyświetla twoje **ostatnie
projekty**: do ośmiu projektów IDE, od ostatnio używanego, każdy z
folderem i przełączoną w nim gałęzią, pod polem ekranu
startowego (zobacz [Rozpoczynanie sesji](#starting-one)). Wybierz jeden, aby wskazać go tam
(klawiatura trafia do pola), albo **Inny folder…**, aby wskazać dowolny inny folder. Tab dochodzi do każdego
wiersza, a gdy klawiatura jest na liście, `1` do `9` naciskają ponumerowane wiersze.
Czytnik ekranu odczytuje każdy wiersz jako jego projekt, folder i gałąź. Lista znika,
gdy masz już sesję; ekran startowy jest zawsze dostępny.

## Okno

![Okno ADE: pasek boczny Sesje wyświetla pięć sesji w projektach Editora i web, jedna pracuje, jedna czeka na ciebie, a trzy są gotowe; transkrypcja pokazuje turę w toku, z wierszami narzędzi, odpowiedzią agenta i listą zadań przypiętą nad polem wiadomości; panel Plan po prawej pokazuje te same cztery zadania, z czego dwa gotowe](/screenshots/docs/ade-window.png "Pięć sesji w dwóch projektach. Otwarta pracuje we własnym worktree, z planem obok.")

- **Pasek boczny sesji** po lewej wyświetla twoje projekty IDE, każdy z jego
  sesjami.
  **Okno → Pokaż lub ukryj listę sesji** (`Ctrl+Shift+.`) ukrywa go lub pokazuje.
- **Transkrypcja** pośrodku pokazuje otwartą sesję, z
  [nagłówkiem sesji](#the-session-header) nad nią i polem wiadomości pod nią.
  Gdy otwarty jest [widok dzielony](#two-sessions-side-by-side), pokazuje dwie sesje
  obok siebie, każdą z własnym nagłówkiem.
- **Panel boczny** po prawej pokazuje jeden panel naraz, wybrany z
  paska przycisków przy prawej krawędzi okna. Jest zamknięty, dopóki go nie otworzysz;
  plakietki na pasku mówią, co w międzyczasie ma każdy panel.
- **Nagłówek** zawiera menu (Plik, Sesja, Widok, Okno, Pomoc), tytuł,
  plakietkę **Alfa** i **Pokaż okno IDE**. Na Macu menu są na
  systemowym pasku menu. Tytuł podaje otwartą sesję i jej projekt
  (*hello — calc* albo *hello — Bez projektu*). Gdy sesje na ciebie czekają, obok
  **Pokaż okno IDE** pojawia się bursztynowa plakietka **⚠ czeka: 2**, a tytuł okna
  zaczyna się od *(czeka: 2)*, więc widać to też na pasku zadań; kliknij plakietkę, aby przejść
  do następnej (**Sesja: Przejdź do następnej, która na ciebie czeka**). Liczba pokazuje się
  też na ikonie Editory w Docku macOS i w dokach Linuksa, które rysują liczniki
  (Ubuntu, Dash to Dock, KDE); w Windows przycisk na pasku zadań miga, gdy
  sesja zaczyna czekać, a okno jest za innymi.
- **Pasek stanu** pokazuje komunikaty po lewej: na bursztynowo, gdy sesja na ciebie
  czeka, i na czerwono przy błędzie. **Widok → Dziennik komunikatów** przechowuje je wszystkie.

**Widok → Paleta poleceń** (`Ctrl+Shift+P`, `⇧⌘P` na Macu, `M-x` w Emacs)
wyświetla polecenia ADE, nazwane tak jak w menu i z klawiszami, które
je tu uruchamiają; **Przejdź do…** (`Ctrl+K`, zobacz [Wyszukiwanie w sesjach](#finding-in-sessions))
wyświetla razem z nimi twoje sesje i projekty. Menu **Pomoc** zawiera **Podręcznik ADE** (tę stronę), **Skróty
klawiszowe** i **Zgłoś problem…**, które działają bez otwartego okna IDE. `Alt+PgDn` i `Alt+PgUp` (`C-x o` i `C-x O` w
Emacs) przenoszą fokus między paskiem bocznym, transkrypcją i panelem bocznym.

### Gęstość, szerokość czytania i powiększenie

**Ustawienia → Agent AI → Sesje ADE** ma dwie opcje określające, jak czyta się okno:

- **Gęstość**: **Wygodna** (domyślnie) albo **Kompaktowa**, która zagęszcza
  wiersze paska bocznego, transkrypcję, nagłówki, pole wiadomości i pasek
  panelu bocznego, aby więcej zmieściło się na małym ekranie. **Widok → Przełącz kompaktową gęstość** też ją
  przełącza, a każde okno ADE się dostosowuje.
- **Szerokość czytania**: jak szeroko biegną odpowiedzi agenta. **Wąska (600 px)**,
  **Normalna (720 px)** (domyślnie), **Szeroka (960 px)** albo **Pełna szerokość** (cała
  szerokość transkrypcji). Twój prompt, wiersz podsumowujący pracę agenta
  i bloki kodu pozostają w tej samej kolumnie.

`Ctrl+=`, `Ctrl+-` i `Ctrl+0` (klawisze powiększenia tekstu w twojej mapie klawiszy) powiększają okno,
pomniejszają je i przywracają do 100 %, tak jak **Widok → Powiększ interfejs**, **Pomniejsz interfejs** i **Przywróć rozmiar interfejsu**.
Powiększenie to jedno powiększenie interfejsu Editory, więc menu i panele okna IDE rosną
razem z nim; w oknie IDE te klawisze nadal powiększają tekst edytora. Szerokość
czytania rośnie z powiększeniem: Normalna przy 125 % ma 900 px szerokości.

## Sesje

Sesja to jedna rozmowa z agentem: jej transkrypcja, jej agent i folder, w którym
pracuje.

### Rozpoczynanie sesji

Gdy żadna sesja nie jest otwarta, środkowa kolumna pyta **Co ma zrobić agent?**
Wpisz zadanie w jej polu i naciśnij **Enter** (**Shift+Enter** dodaje wiersz).
Wklej zrzut ekranu albo upuść pliki na pole, aby wysłać je z pierwszym
promptem, jak w polu sesji; sam obraz wystarczy, żeby zacząć.
**Więcej opcji…** przenosi je do okna dialogowego Nowa sesja, w sekcji **Pierwsze
polecenie**, gdzie × usuwa jeden z nich.
Chipy pod polem mówią, gdzie i z czym sesja działa; kliknij jeden, aby go
zmienić:

- **Projekt**: twoje projekty IDE, inne foldery używane przez twoje sesje,
  a potem **Inny folder…**. Zaczyna od projektu wiersza, na którym jesteś na
  pasku bocznym, a w przeciwnym razie od projektu aktywnego w IDE albo ostatnio używanego.
- **od main**: gałąź, od której zaczyna się nowy worktree. Pokazuje się, gdy
  worktree jest włączony.
- **Nowy worktree** / **W folderze**: czy sesja dostaje własny worktree
  Git (zobacz [Worktree](#worktrees)). Pokazuje się tylko dla folderu
  w repozytorium Git i zaczyna tak, jak go zostawiłeś w tym folderze.
- **Agent**: jeden z agentów skonfigurowanych w **Ustawienia → Agent AI**; agent
  nieznaleziony na tym komputerze o tym informuje.
- **Model** i **tryb**: pokazują się, gdy agent już jakieś zaoferował.

Sesja startuje tak, jak uruchomiłoby ją opisane niżej okno dialogowe, a klawiatura trafia do jej
pola. **Zacznij od zgłoszenia…** wyświetla otwarte zgłoszenia twojego repozytorium w GitHub lub
GitLab; wybierz jedno, a jego tytuł i link trafią do pola, a gałąź sesji
dostanie nazwę od niego. Pod polem są sesje, które **czekają na ciebie**, i
twoje **ostatnie sesje**; kliknij jedną, aby ją otworzyć.

Naciśnij **Nowa sesja** na pasku bocznym albo `Ctrl+Shift+N` (**Agent: Nowa
sesja**; `Ctrl+Alt+J` w mapie klawiszy IntelliJ IDEA, `⇧⌘U` na Macu), aby pokazać
ekran startowy z dowolnego miejsca, nawet nad otwartą sesją; **Esc** albo
link na jego górze przenosi cię z powrotem do tej sesji.
Działa też `Ctrl+Shift+U`, z wyjątkiem pola tekstowego w Linuksie, gdzie metoda
wprowadzania używa go do wpisywania znaku Unicode.

**Więcej opcji…** pod polem albo **Nowa sesja ze wszystkimi opcjami…** w
palecie poleceń otwiera okno dialogowe Nowa sesja z tym, co wpisałeś. Pyta
ono o:

- **Folder projektu**: twoje projekty IDE według nazwy, w kolejności z paska bocznego, potem
  inne foldery używane przez twoje sesje, a na końcu **Brak** — prywatny, pusty folder,
  którego używa tylko ta sesja. **Inny folder…** wybiera inny. Okno dialogowe otwiera się
  na projekcie wiersza, na którym jesteś na pasku bocznym, albo otwartej
  sesji. Gdy nie ma żadnego z nich, otwiera się na projekcie aktywnym w IDE, a w przeciwnym razie na
  ostatnio używanym.
- **Własny worktree**: czy sesja dostaje własny worktree Git (zobacz
  [Worktree](#worktrees)). Pokazuje się tylko dla folderu w repozytorium Git.
- **Agent**: jeden z agentów skonfigurowanych w **Ustawienia → Agent AI**.
- **Model** i **Tryb**: z czym agent startuje. **Domyślny agenta** zostawia
  wybór agentowi; pozostałe opcje to te, które agent zaoferował, gdy ostatnio
  działał w ADE (Pytaj, Edycja, Plan i Auto dla Claude Code CLI, nawet
  wcześniej). Każde jest ustawione tak jak w twojej ostatniej nowej sesji z tym agentem. Agent
  jest w nie przełączany, zanim dotrze do niego pierwszy prompt, więc sesja
  rozpoczęta w trybie Auto nie zatrzymuje się, by zapytać, w pierwszej turze. Jeśli agent nie
  oferuje już danej opcji, sesja startuje z ustawieniem domyślnym agenta, a
  pasek stanu o tym informuje. Zanim agent zadziała w ADE, wiersz pod tymi dwoma
  polami mówi, że jego modele i tryby pojawią się tam, gdy uruchomi on sesję.
- **Pierwsze polecenie** (opcjonalne): wysyłane na starcie sesji. **Enter** rozpoczyna
  sesję; **Shift+Enter** dodaje wiersz.

![Okno dialogowe Nowa sesja: Folder projektu /home/ada/workspace/Editora, włączony Własny worktree z nazwą gałęzi readme-badges odgałęzioną od master, Agent Claude Code, pierwszy prompt oraz przyciski Anuluj i Zacznij](/screenshots/docs/ade-new-session.png "Nowa sesja we własnym worktree, na agent/readme-badges.")

Naciśnij **Zacznij**. W folderze, któremu nie [zaufałeś](/docs/trusted-folders),
Editora najpierw prosi o zaufanie, tak jak IDE; jeśli odmówisz, nic się nie
uruchamia. Sesja bez tytułu bierze go z pierwszego promptu.

### Pasek boczny

Pasek boczny pokazuje twoje projekty IDE, tę samą listę co przełącznik projektów
IDE, każdy z jego sesjami. Od góry:

- **Czeka na ciebie**: każda sesja czekająca na twoją odpowiedź, w folderze, któremu
  jeszcze nie zaufałeś, albo nieudana i jeszcze nieobejrzana, z dowolnego projektu, każda z nazwą
  swojego projektu. Ta sekcja jest zawsze otwarta, więc zwinięty projekt nigdy nie ukrywa sesji, która
  cię potrzebuje. Gdy otworzysz nieudaną sesję, wraca ona pod swój
  projekt ze swoim ⊗. Projekty na zdalnym hoście nie są wyświetlane: ADE uruchamia
  swoje sesje na tym komputerze.
- **Twoje używane projekty**: te z sesjami albo z otwartym oknem IDE;
  ostatnio używany jest pierwszy. Nagłówek projektu pokazuje jego nazwę, liczbę sesji
  i **+**, który rozpoczyna w nim nową sesję.
- **Wszystkie projekty (N)**: twoje pozostałe projekty IDE, zwinięte, dopóki ich nie rozwiniesz.
  Dopóki żaden projekt nie ma sesji, jak przy pierwszym uruchomieniu, ta sekcja jest otwarta, więc
  widzisz, gdzie ją rozpocząć.
- **Inne foldery**: sesje w folderze, który nie jest projektem IDE. **Dodaj jako
  projekt** w nagłówku folderu dodaje go do projektów IDE; Editora nigdy
  nie robi tego sama. Projekt usunięty w IDE zachowuje swoje sesje; przenoszą się
  tutaj.
- **Bez projektu**: sesje w prywatnym folderze.

Zwiń nagłówek jego strzałką, podwójnym kliknięciem albo klawiszami `Left` i `Right`; Editora
zapamiętuje, co zwijasz. Kliknij nagłówek prawym przyciskiem, aby wybrać **Nowa sesja tutaj**,
**Otwórz w IDE**, **Dodaj jako projekt** i **Zwiń**.

Gdy sesja pracuje, pierścień na początku jej wiersza i plakietka stanu w
nagłówku sesji delikatnie pulsują. Gdy sesja, na którą nie patrzysz,
kończy turę, jej wiersz raz rozbłyskuje w kolorze akcentu (na czerwono, jeśli
się nie powiodła); gdy któraś zaczyna na ciebie czekać — na bursztynowo. Nic się nie przesuwa, a lista
nie przewija się do niej. Aby ADE pozostało nieruchome, włącz **Ogranicz ruch w
ADE** w **Ustawienia → Agent AI → Sesje ADE**; gdy jest wyłączone, ADE stosuje
systemowe ustawienie ograniczenia ruchu.

**Filtruj sesje** na górze dopasowuje tytuły sesji, foldery, gałęzie i
nazwy projektów i podczas pisania rozwija każdy nagłówek. Wpisanie litery na
liście przenosi do filtra, a Backspace usuwa ostatnią; Backspace
nigdy nie archiwizuje. Przełącznik **Aktywne / Zarchiwizowane** na górze
paska bocznego wyświetla zamiast aktywnych sesji zarchiwizowane (**Sesja:
Pokaż zarchiwizowane** go przełącza); **Czeka na ciebie** zostaje na górze w obu widokach. Sesja, którą
rozpoczniesz, gdy filtr ją ukrywa, czyści filtr, więc jest wyświetlona i
zaznaczona.

**Okno → Otwórz ADE** w oknie IDE otwiera ADE na projekcie tego okna,
z zaznaczoną najnowszą sesją. Lista Czaty w IDE podaje, ile sesji
projektu ma ADE (**W ADE: 2**); kliknij ją, aby zrobić to samo.

W grupie najpierw są przypięte sesje, potem najnowsze. Każdy wiersz pokazuje tytuł sesji,
drugi wiersz z czasem od ostatniego użycia, oznaczeniem **Przypięta**, gałęzią (długa
jest skracana w środku; najedź na wiersz, aby zobaczyć całą nazwę) i agentem, gdy
nie jest tym, z którym startują nowe sesje, a na prawym końcu pull request sesji
i jego stan. Pogrubiony tytuł oznacza,
że wydarzyło się coś, czego nie widziałeś.

**Sesja: Oznacz jako zakończoną lub niezakończoną** (także w menu wiersza) oznacza sesję jako zakończoną,
gdy już z nią skończysz: jej wiersz jest przygaszony, ma ✓ i przenosi się za
pozostałe sesje projektu (przypięte nadal są pierwsze). Nie jest archiwizowana, a jej
agent się nie zatrzymuje. Gdy sesja rozpocznie nową turę albo znów zacznie na ciebie czekać,
oznaczenie samo znika. Przycisk ✓ obok pola filtra, **Ukryj zakończone
sesje** (**Sesja: Ukryj lub pokaż zakończone sesje**), pomija na liście sesje oznaczone
jako zakończone; wpisany filtr nadal je znajduje. Editora zapamiętuje
ten przełącznik.

Ikona przed prawą krawędzią to pull request sesji; jej kształt i kolor zależą
od jego stanu. Najedź na nią, aby przeczytać *PR #12 · otwarty · testy zaliczone*; kliknij ją, aby pokazać
panel PR dla tej sesji. Sesja bez pull requesta nie pokazuje żadnej ikony.

| Ikona | Pull request |
| --- | --- |
| Strzałka wracająca do bazy (zielona) | Otwarty |
| Kropki tam, gdzie będzie linia (szare) | Szkic |
| Linia zakręcająca do bazy (fioletowa) | Scalony |
| Krzyżyk (czerwony) | Zamknięty |
| Przerywany kontur (szary) | Jeszcze nieodczytany w tym oknie: pokaż sesję raz, aby go odczytać |
| Odznaka z ptaszkiem na ikonie | Gotowa do scalenia: zakończona, a jej gałąź worktree ma commity, których nie ma jej gałąź bazowa (gdy nie ma jeszcze pull requesta, odznakę nosi ikona gałęzi) |

ADE odczytuje tylko pull request pokazanej sesji, więc ikona sesji odpowiada temu, co
forge zwrócił, gdy ostatnio oglądałeś tę sesję w tym oknie. Sesja ma jeden pull
request, więc za ikoną nie ma licznika.

Kropka na prawym końcu mówi, co robi sesja:

| Kropka | Stan |
| --- | --- |
| Wypełniona niebieska kropka | Nieprzeczytana: skończyła się tura, której jeszcze nie widziałeś |
| Szary pierścień | W toku: trwa tura |
| ! w bursztynowej kropce | Czeka na ciebie: agent poprosił o zgodę |
| × w czerwonej kropce | Niepowodzenie: ostatnia tura zakończyła się błędem |
| (brak) | Bezczynna, zatrzymana albo zakończona i obejrzana |

Każdy stan ma własny kształt, więc nigdy nie potrzebujesz koloru, by je odróżnić,
a jego podpowiedź i tekst odczytywany dla wiersza go nazywają. Gdy wskaźnik jest nad
wierszem, w miejscu kropki pojawia się **…**: kliknij, aby otworzyć menu wiersza (klawisz Menu albo
Shift+F10 otwierają to samo menu z klawiatury). Gdy sesja zaczyna na
ciebie czekać, pasek stanu pokazuje *„tytuł” czeka na ciebie*.

**Sesja: Przejdź do następnej, która na ciebie czeka** (`Ctrl+Alt+W`) pokazuje następną sesję,
która czeka na twoją odpowiedź, po zaznaczonej. Gdy odpowiesz na prośbę sesji,
a ona o nic więcej nie pyta, następna czekająca na ciebie sesja sama
wysuwa się na wierzch, a pasek stanu mówi, dokąd przeszedł, z linkiem **Wyłącz
automatyczne przechodzenie** obok. Ten sam przełącznik jest w **Ustawienia → Agent AI →
Sesje ADE**. `Ctrl+1` do
`Ctrl+9` pokazują od pierwszej do dziewiątej sesji na liście w kolejności wyświetlania. Przytrzymaj `Ctrl`
(`⌘` na Macu) przez chwilę, a każdy z pierwszych dziewięciu wierszy pokaże swoją cyfrę.

### Powiadomienia

ADE wyświetla powiadomienie na pulpicie, gdy prowadzona przez nie sesja na ciebie czeka,
kończy turę albo kończy się niepowodzeniem. W **Ustawienia → Agent AI → Sesje ADE** każde z
tych trzech ma własny wybór: **Nigdy**, **Gdy na nią nie patrzę** (domyślnie:
okno ADE nie jest na wierzchu albo pokazuje inną sesję; sesja po
dowolnej stronie widoku dzielonego liczy się jako pokazana) lub **Zawsze**.
Kliknij powiadomienie, a ADE wysunie się na wierzch na tej sesji. Działa to
w Linuksie z `notify-send` obsługującym akcje (libnotify 0.7.10 lub nowszy;
starsze wersje i `gdbus` pokazują powiadomienie bez obsługi kliknięcia) oraz w
Windows. Na Macu kliknięcie nie jest zgłaszane Editorze, więc nic nie robi.
Sesja prowadzona przez okno IDE powiadamia z tego okna, tak jak zawsze robił
panel Agent AI.

### Otwieranie i wznawianie

Zaznaczenie sesji pokazuje jej transkrypcję, ale nigdy nie uruchamia jej agenta. Sesja, której
agent tu nie działa, jest pokazywana tylko do odczytu z dziennika transkrypcji, pod
wierszem z jej tytułem i przyciskiem **Otwórz**. **Otwórz** (albo Enter) ją wznawia,
czyli ponownie uruchamia proces agenta; to samo robi wysłanie do niej promptu z
pola wiadomości pod nią, a prompt zostaje wysłany, gdy agent wróci. Wznowiona
sesja zaczyna od tego, co pokazywał jej dziennik. Agent, który przy wznawianiu odsyła starą
rozmowę, pokazuje zamiast tego ją. Chipy modelu i trybu pod spodem pokazują,
z czym sesja wystartuje; wybór dokonany tam obowiązuje od wznowienia. W zamkniętej
sesji plan, który miałeś zatwierdzić, pokazuje się jako jej karta planu z informacją, jak
odpowiedziałeś, a chipy w stopce tury otwierają zmienione przez nią pliki.

Każda sesja rozpoczęta w ADE zapisuje to, co pokazuje jej transkrypcja, w dzienniku w twoim
folderze Editory, `sessions/<id>.jsonl`, czytelnym tylko dla ciebie. Klucze API,
zmienne środowiskowe o nazwach wskazujących na sekrety i znane formaty tokenów są ukrywane,
zanim cokolwiek zostanie zapisane. Usunięcie sesji usuwa jej dziennik. Sesja sprzed
czasów, gdy Editora prowadziła dzienniki, pokazuje tylko swój tytuł i **Otwórz**.

Obrazy pokazywane przez sesję (zrzut ekranu z narzędzia, dołączony przez ciebie obraz) są
przechowywane, każdy raz, obok jej dziennika, w `sessions/<id>.images`, czytelnym tylko dla
ciebie, więc zamknięta sesja nadal je pokazuje. Obrazy są przechowywane w niezmienionej postaci:
nic nie jest w nich ukrywane. Sesja przechowuje najwyżej 200 MB obrazów; powyżej
tej wielkości najstarsze są usuwane, a ich miejsce w transkrypcji mówi **nie zachowano**.
Usunięcie sesji je usuwa.

### Obrazy w transkrypcji

Gdy narzędzie zwraca obraz, na przykład zrzut ekranu, który agent robi
narzędziami przeglądarki panelu Podgląd, pokazuje się on jako miniatura pod wierszem narzędzia,
bez otwierania tego wiersza. Obraz dołączony do promptu pokazuje się przy prompcie.
Kliknij miniaturę albo przejdź do niej klawiszem Tab i naciśnij Enter lub Space, aby otworzyć obraz
w pełnym rozmiarze w osobnym oknie: dopasowuje się do okna, **Kopiuj obraz** (`Ctrl+C`)
go kopiuje, **Zapisz jako…** (`Ctrl+S`) go zapisuje, a Esc zamyka okno.
**Sesja: Otwórz najnowszy obraz** w palecie poleceń otwiera najnowszy obraz
pokazanej sesji. Panel Agent AI w IDE pokazuje te same miniatury.

Obrazy w odpowiedziach agenta nadal wczytują się tylko wtedy, gdy znajdują się w samej
odpowiedzi: obraz pod adresem internetowym albo plik wskazany w odpowiedzi pokazuje się jako jego
tekst alternatywny i adres, a nic nie jest pobierane.

### Wyszukiwanie w sesjach

**Znajdź w transkrypcji** (klawisz wyszukiwania twojej mapy klawiszy, `Ctrl+F` albo `⌘F`, w dowolnym miejscu
okna ADE, także w polu wiadomości; albo **Sesja → Plan i tura → Znajdź w
transkrypcji…**) otwiera pasek wyszukiwania nad pokazaną transkrypcją, także zamkniętej sesji: Enter i
Shift+Enter przechodzą przez dopasowania, a wpis, który zawiera dopasowanie, jest
przewijany do widoku i oznaczany.

**Szukaj w sesjach** (klawisz Znajdź w plikach twojej mapy klawiszy, `Ctrl+Shift+F` albo `⇧⌘F`,
w dowolnym miejscu okna; albo **Sesja → Szukaj w sesjach…**) prosi o słowa i znajduje je w
dzienniku każdej sesji, także zarchiwizowanych, bez uruchamiania agenta. Znalezione
miejsca są wyświetlane z ich sesją i otaczającymi słowami; wybranie
jednego pokazuje tę sesję z paskiem wyszukiwania otwartym na tych słowach.

**Przejdź do…** (`Ctrl+K`, `⌘K` na Macu, w mapie klawiszy CUA; w każdej mapie klawiszy jej
klawisz Szukaj wszędzie: `Ctrl+Shift+E`, `⇧⌘E`, `M-S-x` w Emacs; albo **Widok →
Przejdź do…**) to najszybsza droga w dowolne miejsce. Jedna lista zawiera twoje sesje, twoje
projekty i polecenia okna, od najlepszego dopasowania podczas pisania: „login” znajduje
sesję o formularzu logowania, „zakończ” znajduje Zakończ. Zarchiwizowane sesje są za
pozostałymi i mają oznaczenie **Zarchiwizowane**. Od trzech liter przeszukuje też transkrypcję
każdej sesji, a znalezione miejsca pojawiają się pod resztą w miarę napływania,
każde z tytułem swojej sesji i wierszem wokół słów. Naciśnięcie Enter:

- na sesji ją pokazuje;
- na projekcie rozpoczyna w nim nową sesję;
- na poleceniu je uruchamia;
- na miejscu w transkrypcji pokazuje tę sesję, przewiniętą do wiadomości, z
  paskiem wyszukiwania otwartym na tych słowach.

Zacznij zapytanie od `>`, aby szukać tylko poleceń, od `#` — sesji, od `@` — projektów, a od
`"` — tylko tekstu transkrypcji. Naciśnij klawisz ponownie albo Esc, aby zamknąć listę. Własny
klawisz palety poleceń nadal wyświetla same polecenia.

W mapach klawiszy Emacs, IntelliJ, VS Code i Sublime `Ctrl+K` zachowuje swoje zadanie
(kill-line, Zatwierdź albo początek skrótu dwuklawiszowego), więc tam Przejdź do… jest pod
klawiszem Szukaj wszędzie.

**Sesja → Następna sesja** i **Poprzednia sesja** (`Ctrl+Shift+]` i
`Ctrl+Shift+[`) przechodzą po liście.

### Rozdziały, widoki i eksport

**Rozdziały.** Agent może oznaczyć nowy etap swojej pracy (badanie,
budowanie, testowanie) jako rozdział: separator w transkrypcji z jego tytułem
i godziną. Gdy sesja ma co najmniej dwa rozdziały, jej nagłówek ma
przycisk **Rozdziały**, który je wyświetla; wybierz jeden, aby do niego przejść. Zamknięta
sesja też pokazuje swoje rozdziały.

**Ile pokazuje transkrypcja.** **Sesja → Plan i tura** ma trzy opcje, **Widok transkrypcji Normalny**,
**Widok transkrypcji Każdy krok** i **Widok transkrypcji Podsumowanie**,
zapamiętywane dla każdej sesji; **Sesja: Następny widok transkrypcji** w
palecie przechodzi od jednego do następnego:

- **Normalny**: każde wywołanie narzędzia to zwinięty wiersz, który otwiera się po kliknięciu.
- **Każdy krok**: każde wywołanie narzędzia jest otwarte.
- **Podsumowanie**: każda seria wywołań narzędzi między dwiema wiadomościami jest zwinięta do
  jednego wiersza, **▸ N kroków**. Kliknij go albo naciśnij na nim Enter lub Space, aby otworzyć
  kroki pod nim.

**Eksport.** **Sesja → Plan i tura → Eksportuj transkrypcję…** zapisuje transkrypcję pokazanej
sesji jako plik Markdown w wybranym miejscu: twoje prompty i
odpowiedzi, wywołania narzędzi jako zwinięte bloki, odpowiedzi na plany i prośby o zgodę jako po jednym
wierszu, rozdziały jako nagłówki. **Sesja → Plan i tura → Kopiuj transkrypcję jako Markdown**
umieszcza ten sam tekst w schowku. Oba działają dla zamkniętej sesji
bez uruchamiania jej agenta. Powstają z dziennika transkrypcji sesji,
w którym sekrety zostały ukryte już przy zapisie.

Gdy którakolwiek sesja pracuje, Editora nie pozwala komputerowi przejść w stan uśpienia, więc
długa tura nie zostaje przerwana. Aby pozwolić mu zasnąć, wyłącz **Nie usypiaj komputera,
gdy sesja pracuje** w **Ustawienia → Agent AI → Sesje ADE**.

### Bezczynne sesje

Agent sesji to program działający na twoim komputerze, a kilka takich programów zużywa
dużo pamięci. Dlatego gdy nikt nie używał sesji przez dziesięć minut — nie trwa tura,
nie czeka karta zgody, plan ani podagent i sesja nie jest na ekranie — Editora zatrzymuje
jej agenta. Sesja zachowuje transkrypcję i miejsce na pasku bocznym, a jej
stan się nie zmienia: bezczynna sesja to nie sesja nieudana. Transkrypcja informuje,
że agent został zatrzymany.

Otwarcie sesji (**Otwórz** albo Enter na liście) lub wysłanie do niej promptu
ją wznawia. Podczas wznawiania chip agenta w polu wiadomości pokazuje
*wznawianie…*, podobnie jak pasek stanu; wysłany prompt zostaje wysłany, gdy
agent wróci.

Editora utrzymuje też co najwyżej sześciu agentów działających jednocześnie w oknie ADE. Gdy
uruchamia się kolejny, swojego agenta jako pierwsza oddaje sesja używana najdawniej,
która jest bezczynna i nie jest na ekranie. Sesja, która pracuje albo czeka na ciebie, nigdy nie jest
zatrzymywana, więc gdy są zajęte, może działać więcej niż sześć. Agent Editory działa
wewnątrz Editory i nie jest liczony.

### Dwie sesje obok siebie

**Sesja: Przełącz widok dzielony** otwiera drugą stronę w środkowej kolumnie,
obok otwartej sesji. Każda strona ma własną transkrypcję, własne okienko
na końcu i własne pole wiadomości, więc możesz obserwować pracę jednego agenta, odpowiadając
drugiemu.

- Pasek nad każdą stroną podaje nazwę sesji, którą ona pokazuje. Pasek aktywnej strony
  ma wypełnioną kropkę i grubszą górną krawędź; pasek drugiej strony ma pustą
  kropkę. Czytnik ekranu odczytuje *Lewa strona (aktywna)* albo *Prawa strona* przed
  nazwą sesji.
- Kliknięcie w stronę albo przeniesienie do niej klawiatury czyni ją aktywną.
- Zaznaczenie sesji na pasku bocznym pokazuje ją po aktywnej stronie, a panel
  boczny podąża za sesją aktywnej strony.
- Sesja jest pokazywana tylko po jednej stronie: wybranie sesji, którą pokazuje druga strona,
  przenosi tam fokus.
- Przeciągnij wiersz sesji z paska bocznego na stronę, aby ją tam pokazać; strona
  pod wskaźnikiem jest obrysowana podczas przeciągania. Gdy podział jest zamknięty, upuść ją
  na lewej lub prawej połowie środkowej kolumny: podział otworzy się z
  sesją po tej połowie. `Esc` anuluje przeciąganie. Przeciąganie nigdy nie zmienia kolejności listy ani
  nie przenosi sesji do innego projektu.
- **Sesja: Otwórz obok** (także w menu wiersza) robi to samo z
  klawiatury: pokazuje zaznaczoną sesję po drugiej stronie, otwierając podział,
  gdy jest zamknięty.
- `Alt+PgDn` i `Alt+PgUp` (`C-x o` i `C-x O` w Emacs) odwiedzają obie strony.
- Ponowne **Sesja: Przełącz widok dzielony** zamyka stronę, która nie jest aktywna.
  Gdy aktywna strona nie pokazuje żadnej sesji, a druga pokazuje (otworzyłeś
  podział i zamknąłeś go z powrotem), zostaje strona z sesją.

Każda strona zachowuje miejsce na swoją transkrypcję i całe pole wiadomości, łącznie z okrągłym
przyciskiem oraz chipami modelu i trybu: otwarcie podziału zwęża panel boczny, a
gdy to nie wystarcza (jak przy domyślnym rozmiarze okna), ukrywa go i informuje
o tym. Jego przycisk na pasku pokazuje go ponownie. Zamknięcie podziału oddaje panelowi jego
szerokość.

ADE zapamiętuje podział, sesje po każdej stronie i położenie separatora,
i otwiera się z nimi następnym razem. Gdy podział jest zamknięty, otwiera się z
sesją, którą miałeś otwartą.

### Zmiana nazwy, przypinanie, archiwizowanie, usuwanie

Kliknij sesję prawym przyciskiem albo użyj menu **Sesja**, które działa na sesji zaznaczonej
na liście:

| Akcja | Polecenie | Na liście |
| --- | --- | --- |
| Zmiana nazwy | **Sesja: Zmień nazwę…** | F2 |
| Przypięcie lub odpięcie | **Sesja: Przypnij lub odepnij** | |
| Oznaczenie jako przeczytana albo nieprzeczytana, aby do niej wrócić | **Sesja: Oznacz jako przeczytaną lub nieprzeczytaną** | |
| Oznaczenie jako zakończona lub niezakończona: przygaszona, z ✓, za pozostałymi | **Sesja: Oznacz jako zakończoną lub niezakończoną** | |
| Pokazanie jej po drugiej stronie widoku dzielonego | **Sesja: Otwórz obok** | |
| Archiwizacja: agent się zatrzymuje, a sesja znika z listy | **Sesja: Archiwizuj** | Delete (`⌘⌫` na Macu) |
| Przywrócenie zarchiwizowanej sesji | **Sesja: Archiwizuj** albo **Przywróć** w jej menu | |
| Usunięcie z listy, po pytaniu | **Sesja: Usuń…** | Delete (`⌘⌫` na Macu) na zarchiwizowanej sesji |
| Rozpoczęcie od niej [sesji pobocznej](#side-sessions) | **Sesja: Nowa sesja poboczna…** | |

Agent sesji może sam nadać jej nazwę, gdy jego zadanie stanie się jasne, a
transkrypcja mówi wtedy „Zmieniono nazwę na …”. Nazwy nadanej przez ciebie poleceniem Zmień nazwę
agent nigdy nie zmienia.

Archiwizacja oferuje **Cofnij** na pasku stanu. Usunięcia nie można cofnąć; własne
pliki sesji agenta zostają tam, gdzie agent je przechowuje. Jeśli sesja ma
worktree, archiwizacja lub usunięcie pyta też o worktree (zobacz
[Usuwanie worktree](#removing-a-worktree)).

### Sesje poboczne

Sesja poboczna to sesja rozpoczęta z innej sesji, dla fragmentu pracy, który
powinien działać obok niej: testu do przeniesienia, pytania do sprawdzenia, poprawki do wypróbowania na
własnej gałęzi. To zwykła sesja z własnym agentem i worktree. Gdy
jej tura się kończy, sesja, która ją rozpoczęła (jej rodzic), dowiaduje się o tym.

**Rozpoczynanie.** Użyj **Sesja: Nowa sesja poboczna…** w menu Sesja lub w
palecie albo **Nowa sesja poboczna…** w menu wiersza sesji. Okno dialogowe Nowa sesja
otwiera się wypełnione danymi rodzica: jego projektem, agentem, modelem i trybem oraz
nowym worktree odgałęzionym od gałęzi rodzica. Jeden wiersz podaje rodzica. Gdy
worktree rodzica ma niezatwierdzone pliki, wiersz o tym mówi: zostają one
tam, a sesja poboczna zaczyna od ostatniego commita rodzica. Dla rodzica
z Claude Code opcja **Zacznij od rozmowy tej sesji** (domyślnie wyłączona)
uruchamia agenta sesji pobocznej z kopią dotychczasowej rozmowy rodzica,
a potem z twoim pierwszym promptem; działa on we własnym worktree, a
rozmowa rodzica się nie zmienia. Jej transkrypcja o tym mówi. Sesja,
która jest zarchiwizowana albo sama jest sesją poboczną sesji pobocznej,
nie rozpoczyna żadnej, a pasek stanu mówi dlaczego.

**Rozpoczęte przez agenta.** Agent sesji też może rozpoczynać sesje poboczne,
narzędziem Editory `start_session`. Agent Editory ma je wbudowane; inni
agenci dostają je z narzędziami MCP Editory. Najpierw pyta: karta w jego transkrypcji,
**Uruchom sesję poboczną „…”**, mówi, gdzie sesja poboczna będzie pracować, i
pokazuje zlecenie, które agent dla niej napisał. **Uruchom** ją rozpoczyna; **Uruchom i
zezwalaj w tej sesji** ją rozpoczyna i pozwala agentowi tej sesji rozpoczynać kolejne bez
pytania, dopóki agent sesji się nie zatrzyma; **Nie teraz** odmawia agentowi. Sesja
poboczna rozpoczęta przez agenta używa agenta i modelu rodzica, w trybie rodzica
albo w mniej liberalnym, o który poprosił, nigdy w bardziej liberalnym. Nie
jest dla ciebie otwierana: pojawia się pod swoim rodzicem na pasku bocznym. Agent
nie może jej rozpocząć, gdy sesja ma już cztery sesje poboczne, które pracują lub
czekają na ciebie, z sesji pobocznej sesji pobocznej ani po przekroczeniu limitu
worktree projektu; transkrypcja mówi dlaczego. Agent Claude Code może poprosić, aby
sesja poboczna zaczęła od rozmowy tej sesji (`context: "fork"`);
inni agenci nie mogą i dostają wyjaśnienie dlaczego. Agent może też wysyłać swoim sesjom
pobocznym wiadomości (oznaczone jako pochodzące od agenta rodzica, nie od ciebie) i wyświetlać
ich listę. Agent sesji pobocznej może wysłać rodzicowi wiadomość, która dociera jako
notatka. Tylko ty odpowiadasz na karty zgody sesji pobocznej, zatrzymujesz ją, archiwizujesz,
usuwasz lub scalasz.

**Zaproponowane przez agenta.** Agent może też zaproponować dalszą pracę bez
uruchamiania czegokolwiek: karta w jego transkrypcji, **Proponowana: …**, mówi, gdzie
sesja poboczna by pracowała, i pokazuje zwinięte zlecenie (**Pokaż całe
zlecenie** je rozwija). **Uruchom** rozpoczyna ją tak, jakbyś wybrał Nowa sesja poboczna w
tej sesji, ze zleceniem jako pierwszym promptem i tytułem propozycji;
**Odrzuć** ją usuwa. Dopóki nie odpowiesz, propozycja jest wyświetlana przygaszona pod swoją
sesją na pasku bocznym jako **Proponowana: …**; zaznaczenie wiersza pokazuje kartę,
a jego menu ma Uruchom i Odrzuć. Sesja ma najwyżej trzy otwarte
propozycje, a propozycja znika po siedmiu dniach.

**Na pasku bocznym** sesje poboczne są wyświetlane z wcięciem pod swoim
rodzicem. Rodzic pokazuje **⑂** i ich liczbę. Kliknij jego strzałkę albo
naciśnij Left i Right, aby je zwinąć i rozwinąć. **Ukryj sesje poboczne** i
**Pokaż sesje poboczne** w jego menu robią to samo. Kropka zwiniętego rodzica pokazuje
najpilniejszy stan rodziny. Sesja poboczna, która czeka na ciebie, zawsze
pokazuje się w **Czeka na ciebie** jako „Rodzic › Sesja poboczna”, nawet gdy jej rodzic jest
zwinięty. Sesja poboczna, której rodzic jest zarchiwizowany, jest wyświetlana osobno, z
„z \<rodzic\>” w drugim wierszu.

**Gdzie się zaczęła.** Gdy sesja poboczna się rozpoczyna, przez ciebie albo przez agenta,
transkrypcja jej rodzica dostaje w tym miejscu kartę: tytuł sesji pobocznej,
jej obecny stan (pracuje, czeka na ciebie, zakończona, nieudana, bezczynna,
zarchiwizowana albo usunięta) i jej gałąź, z **Otwórz** i **Otwórz obok**. Karta
podąża za sesją poboczną: jej stan zmienia się na twoich oczach, tak jak na
pasku bocznym. Nie mówi niczego agentowi rodzica i nie oznacza
rodzica jako nieprzeczytanego.

**Notatka.** Gdy tura sesji pobocznej się kończy albo sesja czeka na ciebie, transkrypcja jej
rodzica dostaje notatkę. Notatka pokazuje jej tytuł i stan, początek
jej ostatniej wiadomości, jej gałąź, zmienione przez nią wiersze i godzinę
nadejścia. **Otwórz**
pokazuje sesję poboczną. **Otwórz obok** pokazuje ją po drugiej stronie widoku
dzielonego. **Przejrzyj zmiany** otwiera jej zmiany w panelu Diff. Rodzic, na którego nie
patrzysz, zostaje oznaczony jako nieprzeczytany. Notatka mówiąca, że sesja poboczna czeka na
ciebie, jest bursztynowa, dopóki sesja poboczna nie pójdzie dalej; potem mówi **✓ Odpowiedziano**.

**Co słyszy agent rodzica.** Notatki trafiają do agenta rodzica razem z
twoim następnym promptem do rodzica, przed nim, oznaczone jako relacje sesji
pobocznych, a nie twoje słowa. Wiersz w transkrypcji mówi, ile ich wysłano.
Każda notatka jest wysyłana raz.

**Rodzic jest budzony.** Gdy tura sesji pobocznej kończy się, gdy jej rodzic jest
bezczynny i żadna z pozostałych sesji pobocznych rodzica już nie pracuje, ADE
rozpoczyna turę rodzica z samymi notatkami. Transkrypcja mówi
„Uruchomione przez 1 relację sesji pobocznej, bez promptu od ciebie”. Najwyżej pięć
takich tur odbywa się z rzędu; potem notatki czekają na twój następny prompt do
rodzica, a każdy twój prompt zaczyna liczenie od nowa. Rodzic, którego
agent nie działa w oknie ADE, też czeka na ciebie.

**Nagłówki.** [Nagłówek](#the-session-header) rodzica ma menu **Sesje
poboczne**, które mówi, ile z nich pracuje, czeka, jest zakończonych lub nieudanych, i otwiera
dowolną z nich. Nagłówek sesji pobocznej ma link **⑂ Sesja poboczna z …** z powrotem
do rodzica.

**Archiwizowanie i usuwanie.** Archiwizacja rodzica pyta, czy jego sesje
poboczne też mają odejść: **Archiwizuj wszystkie** albo **Tylko ta sesja**. Sesje poboczne, które nadal
pracują, są wymieniane, a zarchiwizowane zostają zatrzymane. Przywrócenie rodzica
pyta o to samo w odniesieniu do sesji pobocznych zarchiwizowanych razem z nim. Usunięcie rodzica
usuwa tylko rodzica, chyba że zaznaczysz **Usuń też jej sesje poboczne**;
zachowane sesje poboczne stają się samodzielnymi sesjami. Każdy worktree jest proponowany
do usunięcia jak zwykle.

W panelu Agent AI w IDE lista **Czaty** pozostaje płaska: drugi wiersz sesji pobocznej
mówi, która sesja ją rozpoczęła.

## Worktree

W projekcie w repozytorium Git nowa sesja domyślnie pracuje we **własnym worktree
Git**: osobnym checkoucie repozytorium, na nowej gałęzi,
dzięki czemu zmiany agenta trzymają się z dala od twojej kopii roboczej i od innych sesji.

W oknie dialogowym Nowa sesja:

- **Własny worktree** to przełącznik. Pierwsza sesja projektu ma go włączonego; potem
  zaczyna tak, jak zostawiła go ostatnia sesja projektu.
- **Nazwa gałęzi** następuje po prefiksie gałęzi, `agent/`, chyba że go zmienisz
  (**Ustawienia → Agent AI → Sesje ADE → Prefiks gałęzi worktree nowej
  sesji**; dowolny prefiks gałęzi Git albo żaden). Zostaw ją pustą, a
  gałąź zostanie nazwana na podstawie pierwszego promptu (`agent/fix-login`, a potem
  `agent/fix-login-2`, jeśli ta jest zajęta): jego pierwszymi słowami, do około 30
  liter, bez krótkiego słowa, takiego jak „the” czy „in”, na końcu i bez
  własnych znaczników `#word` promptu. Prompt bez liter łacińskich, na przykład po rosyjsku,
  chińsku albo w hindi, dostaje nazwę z datą i krótkim kodem
  (`agent/2026-12-11-a3f0`). Wiersz pod polem podaje nazwę, jaką gałąź
  dostanie, zanim naciśniesz **Zacznij**. Wpisana nazwa, którą ma już jakaś gałąź,
  jest odrzucana.
- **Gałąź bazowa** (po **z**) to miejsce, od którego gałąź się zaczyna: lista
  gałęzi projektu, z przełączoną na początku, jako „main (wybrana)”.
  Zostaw tę, aby zacząć od gałęzi, która będzie przełączona w projekcie
  w chwili startu sesji; wybierz inną albo wpisz gałąź lub commit.

Folder worktree jest tworzony **obok repozytorium**, z nazwą
`<repository>-agent-<name>`, w tym samym miejscu, którego używają
[czaty w worktree](/docs/ai#chats-in-worktrees-of-their-own) w IDE. Sesja jest
wyświetlana pod swoim projektem, a jej wiersz pokazuje gałąź. Worktree jest
zaufany, gdy zaufany jest projekt.

Worktree zaczyna się od ostatniego commita. Jeśli twój projekt ma niezatwierdzone
zmiany, pierwszy wiersz sesji podaje, ilu z nich worktree nie ma i gdzie one
zostają.

Jeśli worktree nie da się utworzyć (baza nie jest gałęzią ani commitem,
repozytorium nie ma jeszcze commita, nazwa jest zajęta albo Git zawodzi), pasek stanu
podaje przyczynę na czerwono i nic się nie uruchamia, dopóki nie wybierzesz **Rozpocznij bez
worktree**, co uruchamia tę samą sesję w folderze projektu.

Wyłącz **Własny worktree**, aby agent pracował bezpośrednio w folderze projektu.

Nowy prefiks gałęzi dotyczy tylko nowych worktree. Sesja znajduje swój
worktree i gałąź przez swój zapis, więc te, które już ma, działają dalej
niezależnie od obecnego prefiksu.

### Gdzie działa nowa sesja — w polu wiadomości

Gdy rozpoczynasz sesję bez pierwszego promptu (i bez wpisanej nazwy gałęzi),
miejsce jej działania pozostaje otwarte, dopóki go nie wyślesz. Chip w rzędzie chipów pola wiadomości, za **+**, pokazuje **Folder projektu**
albo **Nowy worktree z main**; jego menu oferuje te dwie opcje, a potem gałęzie
projektu, od których można utworzyć worktree, z przełączoną na początku. Zaczyna tak, jak
zostawiło go okno dialogowe Nowa sesja. Gdy wyślesz pierwszy prompt, dopiero wtedy powstaje nowy worktree,
nazwany od tego promptu; sesja przenosi się do niego, a prompt
zostaje wysłany. Jeśli worktree nie da się utworzyć, prompt wraca do pola wiadomości, a
pasek stanu proponuje **Rozpocznij bez worktree**. Wybór jest zapamiętywany
dla każdego projektu, tak jak w oknie dialogowym.

Chip pokazuje się tylko przed pierwszym promptem i tylko dla projektu w repozytorium
Git; potem sesję przenosi [przekazanie](#handing-off).
**Sesja: Gdzie działa sesja…** (w menu Sesja, pod Gałąź) otwiera
menu chipa z klawiatury.

### Usuwanie worktree

Gdy archiwizujesz lub usuwasz sesję, która ma worktree, Editora sprawdza, co
worktree zawiera, i pyta. **Anuluj** jest zawsze domyślne.

- **Nic do stracenia** (brak niezatwierdzonych zmian, brak commitów tylko na jego gałęzi):
  **Usuń worktree** usuwa folder i jego gałąź.
- **Zawiera pracę**: pytanie podaje folder i gałąź oraz mówi, co by
  zniknęło — niezatwierdzone zmiany, commity, których nie ma żadne zdalne repozytorium, albo jedno i drugie. **Skasuj
  worktree** usuwa folder, a wraz z nim niezatwierdzone zmiany. Gałąź
  z własnymi commitami jest zawsze zachowywana.

W obu przypadkach pytanie podaje też ignorowane pliki worktree (takie jak
`.env`), bo znikają razem z folderem.

Odpowiedz „nie”, a worktree zostanie. Cofnięcie archiwizacji przywraca sesję i
zachowuje worktree, jeśli cofniesz przed odpowiedzią; worktree usunięty do tego czasu
pozostaje usunięty. Zanim worktree zniknie, Editora zachowuje jego stan, a ponowne otwarcie
sesji odtwarza z niego worktree. Jeśli jego gałąź w międzyczasie poszła
dalej, worktree wraca tam, gdzie był, na odłączonym HEAD, a
pasek stanu proponuje przełączenie na gałąź.

Gdy folder projektu nie jest jeszcze zaufany, pierwsza sesja w worktree pyta
raz, czy zaufać projektowi i jego worktree agentów; worktree tworzone
później o nic nie pytają.

### Porządkowanie worktree

**Sesja → Worktree → Uporządkuj worktree…** (**Sesja: Uporządkuj
worktree…** w palecie poleceń) wyświetla każdy worktree agenta utworzony przez Editorę,
w każdym projekcie: jego sesję (albo *brak sesji*, gdy sesja została usunięta),
stan sesji, gałąź, czas ostatniej zmiany, rozmiar na dysku i
to, co straciłoby się przez jego usunięcie. Lista zapełnia się w miarę odczytywania kolejnych worktree;
rozmiary pojawiają się na końcu. Wiersz pod listą je sumuje.

- Worktree, których sesja jest zarchiwizowana lub jej nie ma i które nie zawierają nic do stracenia, są
  zaznaczane za ciebie.
- Worktree, który zawiera pracę (niezatwierdzone zmiany, commity, których nie ma żadne zdalne repozytorium), nigdy
  nie jest zaznaczany za ciebie, a jego ostatnia kolumna mówi, co by zniknęło. Zaznacz go
  sam, a **Usuń** zapyta jeszcze raz, wymieniając każdy.
- Worktree przypiętej lub działającej sesji albo taki, na którym jest otwarte okno IDE, jest
  wyświetlany, ale nie można go zaznaczyć; najedź na jego wiersz, aby przeczytać dlaczego.

**Usuń** usuwa zaznaczone worktree jeden po drugim, każdy tak, jak usuwa go
archiwizacja: najpierw jego stan jest zachowywany w migawce, a gałąź z własnymi
commitami zostaje. Wiersz pod listą mówi, który jest właśnie usuwany. **Anuluj**
w trakcie usuwania zatrzymuje się po bieżącym worktree. Space zaznacza wybrany
wiersz z klawiatury.

### Nagłówek sesji

Wiersz nad transkrypcją mówi, gdzie sesja pracuje:

- **W worktree**: projekt, gałąź bazowa → gałąź worktree oraz
  **+N −M**, wiersze dodane i usunięte względem bazy, łącznie z niezatwierdzonymi zmianami.
  Liczby podążają za edycjami agenta, chwilę po tym, jak się ustabilizują.
- **W folderze projektu**: projekt i jego gałąź.

Kliknij gałąź, aby skopiować jej nazwę; pasek stanu o tym informuje. **Przejrzyj** otwiera
[tryb przeglądu](#review-mode) na zmianach sesji. Menu **Gałąź** zawiera
**Zatwierdź…**, drogi powrotu, **Otwórz PR…** (oraz **Napraw kontrole**, gdy kontrola
pull requesta się nie powiodła), przekazanie oraz **Otwórz worktree w IDE**, które otwiera
ten folder w oknie IDE. W sesji w folderze projektu zawiera
**Zatwierdź…**, przekazanie i **Otwórz projekt w IDE**. Gdy sesja ma pull
request, jego [baner](#pr) znajduje się tuż
pod tym wierszem.

Po spłaszczeniu (squash) lub cherry-picku liczby obejmują tylko to, co zmieniło się od tego czasu:
spłaszczona praca jest już w bazie. Polecenie, które nie może teraz zadziałać, jest
wyszarzone w menu i palecie, a jego podpowiedź mówi dlaczego. Gdy wiersz
jest wąski, jak w widoku dzielonym, gałąź i menu **Gałąź** zostają; reszta
robi miejsce, a **Przejrzyj** przechodzi do menu.

#### Ścieżka wydania

Za stanem sesji sesja w worktree pokazuje, jak daleko jej gałąź jest na
drodze do scalenia: **Pracuje** · **Przegląd** · **Zatwierdzone** · **PR otwarty** ·
**Scalone**. Przebyte kroki są zabarwione, bieżący krok jest wypełniony,
a te, które dopiero nastąpią, są szare.

- **Pracuje**: agent pracuje albo jeszcze niczego nie zmienił.
- **Przegląd**: pliki są zmienione, a niektóre nie są zatwierdzone.
- **Zatwierdzone**: każdy zmieniony plik jest zatwierdzony na gałęzi.
- **PR otwarty**: pull request sesji jest otwarty.
- **Scalone**: jej pull request został scalony albo scaliłeś gałąź z
  nagłówka.

Kliknij **Przegląd** lub **Zatwierdzone**, aby otworzyć tryb przeglądu, a **PR otwarty** lub
**Scalone**, aby otworzyć [panel PR](#pr). Gdy wiersz jest wąski, zostaje tylko
bieżący krok. Sesja w folderze projektu nie ma ścieżki.

#### Więcej folderów

Sesja Claude Code CLI może pracować w większej liczbie folderów niż własny: w bibliotece
obok aplikacji, w repozytorium dokumentacji. Dodaj je w **Nowa sesja** (**Dodatkowe
foldery → Dodaj…**) albo później przez **Dodaj folder…** w menu **Gałąź** lub
**Sesja → Agent** (**Sesja: Dodaj folder…** w palecie); **Usuń
folder…** usuwa jeden z nich. Każdy folder najpierw dostaje zaufanie, z pytaniem jak dla
własnego folderu sesji. Agent dostaje je jako `--add-dir` przy starcie:
CLI nie może przyjąć folderu w trakcie działania, więc agent bezczynnej sesji uruchamia się ponownie przy
twoim następnym prompcie, a zajęty — po swojej turze. Podpowiedź projektu w
nagłówku je wymienia. Inni agenci nie mają sposobu, by przyjąć dodatkowe foldery przez ACP,
więc polecenia są dla nich wyszarzone i to wyjaśniają.

#### Narzędzia i serwery MCP

**Narzędzia i serwery MCP…** (menu **Gałąź**, **Sesja → Agent** albo
**Sesja: Narzędzia i serwery MCP…**) otwiera okienko w nagłówku: czy
agent ma własne narzędzia Editory, a potem każdy serwer MCP zgłoszony przez agenta
z jego stanem: połączony, łączenie, błąd (podpowiedź mówi dlaczego), wymaga
logowania albo wyłączony. Dla Claude Code każdy ma przełącznik **Włączony**; CLI zapamiętuje
przełącznik dla tego folderu, więc późniejsze sesje tutaj też z nim startują. Inni agenci
nie zgłaszają swoich serwerów przez ACP, a okienko o tym informuje.

### Zatwierdzanie

**Zatwierdź…** (w menu **Gałąź**, menu **Sesja** i palecie
poleceń) zatwierdza to, co zmieniła sesja, na jej własnej gałęzi: w jej
worktree albo w folderze projektu w przypadku sesji, która tam pracuje. Nie przenosi
niczego z powrotem do bazy i nigdy nie wypycha.

Pytanie wymienia zmienione pliki, każdy zaznaczony: odznacz plik, aby pominąć go
w commicie. Opis commita jest wypełniany za ciebie: tytuł sesji
jako pierwszy wiersz, a potem początek ostatniej odpowiedzi agenta. Zmień go
według uznania; pod nim licznik podaje długość pierwszego wiersza i zmienia się w
ostrzeżenie powyżej 72 znaków, gdzie Git i forge go ucinają. Jeśli okno IDE
ma niezapisane zmiany w plikach w tym folderze, pytanie o tym mówi: commit
bierze to, co jest na dysku.

Zatwierdzanie uruchamia hooki repozytorium, tak jak commit w IDE. Jeśli
hook pre-commit się nie powiedzie, nic nie zostaje zatwierdzone, a okno pokazuje, co hook
zwrócił. Zatwierdzanie nigdy nie poprawia (amend) commita i nigdy nie pomija hooków. Jest wyszarzone,
gdy agent pracuje, a jeśli plik zmienił się, gdy pytanie było wyświetlone,
nic nie zostaje zatwierdzone: obejrzyj go ponownie i uruchom polecenie jeszcze raz. Potem
**+N −M** w nagłówku i [panel Diff](#diff) są odczytywane ponownie. Możesz też zatwierdzać z
[trybu przeglądu](#review-mode), z opisem, który tam napisałeś.

### Tryb przeglądu

**Przejrzyj** w nagłówku sesji (albo **Sesja: Przejrzyj zmiany**, **Przejrzyj** w
podsumowaniu tury lub **Otwórz przegląd** w panelu Diff) rozkłada cały
przegląd na środku okna. Panel boczny zamyka się na ten czas; lista
sesji zostaje. Naciśnij **Esc**, kliknij **Wstecz** albo ponownie uruchom Przejrzyj, aby wrócić
do transkrypcji, z panelem bocznym takim, jaki był.

![Tryb przeglądu: zmienione pliki po lewej, diff z komentarzem pod jego wierszem, a po prawej podsumowanie, opis commita oraz Zatwierdź, Wypchnij i Otwórz PR](/screenshots/docs/ade-review-mode.png "Tryb przeglądu w sesji w worktree.")

- **Na górze** — co porównać: gałąź, niezatwierdzone zmiany,
  jeszcze niezachowane zmiany agenta albo jedną turę, tak jak w [panelu Diff](#diff).
- **Po lewej** — zmienione pliki, każdy z `+` (nowy), `−` (usunięty) albo
  `●` (zmieniony), jego `+N −M` i ptaszkiem po przejrzeniu. Pisz w filtrze, aby
  znaleźć plik; kliknij plik, aby pokazać go w diffie.
- **Pośrodku** — diff z numerami wierszy. Zachowaj, Cofnij, Oznacz jako przejrzany
  i ich klawisze są takie jak w panelu Diff. Aby skomentować wiersz, kliknij go dwukrotnie
  albo naciśnij `C` (lub **Skomentuj** na fragmencie) dla pierwszego zmienionego wiersza fragmentu;
  napisz komentarz i naciśnij **Skomentuj** (`Ctrl+Enter`, `⌘↩` w macOS). To
  komentarz z przeglądu, tak jak w IDE, i pokazuje się pod swoim wierszem.
- **Po prawej** — co według agenta zrobił, a potem:
  - **Wyślij agentowi N komentarzy**: każdy otwarty komentarz do plików
    sesji, jako jeden prompt.
  - **Oznacz wszystko jako przejrzane**: każdy wymieniony plik.
  - **Opis zatwierdzenia**: napisany za ciebie na podstawie tytułu sesji i
    ostatniej odpowiedzi agenta. Edytuj go według uznania; **Napisz od nowa** pisze go ponownie.
  - **Zatwierdź…**, **Wypchnij…** i **Otwórz PR…**: to samo co w menu **Gałąź**,
    każde najpierw pyta. Są wyszarzone, gdy agent pracuje, a Otwórz
    PR — gdy sesja ma już pull request; przyczyna pokazuje się pod nimi.

### Odzyskiwanie pracy

W sesji w worktree menu **Gałąź** (oraz polecenia menu **Sesja** o tych
samych nazwach) przenosi pracę z powrotem do gałęzi bazowej:

- **Scal z bazą…** dodaje commit scalający albo jeden **spłaszczony** commit. Pytanie
  oferuje oba i wybiera ten, który ostatnio wybrałeś dla projektu.
- **Cherry-pick na bazę…** kopiuje commity gałęzi na bazę jeden po
  drugim, zachowując ich autorów.
- **Wypchnij gałąź…** wypycha gałąź do jej zdalnego repozytorium, za pierwszym razem ustawiając jej upstream,
  tak jak wypychanie w IDE.

Każde z nich najpierw pyta, a pytanie wymienia commity, zmieniające się pliki
i miejsce, w którym gałąź bazowa jest przełączona: nigdzie, w czystym folderze
albo w folderze z niezatwierdzonymi zmianami w innych plikach, które zostają bez
zmian. Niezatwierdzone zmiany w worktree są najpierw zatwierdzane na jego gałęzi;
pytanie o tym mówi, a **Wypchnij gałąź…** je wymienia. Ich opis commita to
pole w pytaniu, wypełnione tytułem sesji: zmień go tam.
Commit spłaszczenia zaczyna się od tego samego opisu (przy commicie scalającym i
braku niezatwierdzonych zmian pole czeka, aż wybierzesz spłaszczenie). Żadne z nich nie działa,
gdy trwa tura agenta, a jeśli worktree zmieni się, gdy pytanie jest
wyświetlone, nic nie zostaje zastosowane: obejrzyj go ponownie i uruchom polecenie jeszcze raz.

Nic nigdy nie zostaje scalone w połowie. Jeśli scalenie lub commit spowodowałyby konflikt albo
folder, w którym przełączona jest baza, ma niezatwierdzone zmiany w tych samych
plikach, Editora podaje przyczynę i niczego nie zmienia: najpierw scal bazę z gałęzią
(albo poproś o to agenta) albo zatwierdź tamte zmiany na miejscu.

Po scaleniu nagłówek pokazuje **Scalono z** i bazę, a pasek stanu
proponuje **Zarchiwizuj i usuń worktree…**.

### Przekazywanie

Sesja może przechodzić między folderem projektu a worktree, w obie strony, i kontynuować
tam tę samą rozmowę:

- **Przekaż do worktree…**, w sesji w folderze projektu, tworzy
  worktree i zabiera do niego niezatwierdzone zmiany projektu. Folder projektu
  zostaje czysty.
- **Przekaż do folderu projektu…**, w sesji w worktree, przenosi
  commity i zmiany worktree z powrotem do folderu projektu jako niezatwierdzone
  zmiany, do przejrzenia i zatwierdzenia przez ciebie. Folder projektu musi być czysty, a
  zmiany nie mogą być z nim w konflikcie; w przeciwnym razie nic się nie przenosi, a
  pasek stanu podaje przyczynę. Worktree zostaje, dopóki go nie usuniesz.

Sesja przenosi się tylko między turami i tylko wtedy, gdy żadne okno IDE nie ma niezapisanych plików
w folderze, który opuszcza. Sesja z agentem innym niż Agent Editory może
się przenieść tylko przed pierwszym promptem: takie agenty trzymają swoją sesję w folderze,
w którym zaczęły.

## Pole wiadomości

Pole promptu pod transkrypcją to jedna zaokrąglona karta. Zawiera, od góry:
dołączone elementy jako chipy; pole tekstowe („Zapytaj agenta lub wpisz @, by dodać
plik…”); a potem rząd chipów:

- **+** otwiera małe menu: **Dołącz pliki…**, **Dołącz obraz…** i
  **Wspomnij plik** (który wpisuje za ciebie `@`).
- Przed pierwszym promptem — miejsce działania sesji (zobacz
  [Gdzie działa nowa sesja — w polu wiadomości](#where-a-new-session-runs-in-the-composer)).
- Agent sesji. Sesja zachowuje swojego agenta; dla innego rozpocznij nową
  sesję.
- Model i tryb, każdy jako menu (zobacz
  [Tryb i model](#mode-and-model)), oraz wysiłek, gdy agent oferuje
  poziomy (**Wysiłek: Wysoki**).

Po prawej stronie rzędu są pierścień kontekstu (zobacz
[Kontekst i zużycie](#context-and-usage)) i jeden okrągły przycisk:

| Przycisk | Kiedy | Działanie |
| --- | --- | --- |
| ↑ **Wyślij** | nie trwa żadna tura | Wysyła prompt (Enter) |
| ■ **Zatrzymaj** | trwa tura, a pole jest puste | Zatrzymuje turę (Esc); prompty w kolejce czekają |
| **Do kolejki** (↑ z małym stosem) | trwa tura, a ty coś wpisałeś | Dodaje prompt do kolejki (Enter); w sesji Claude Code ustawionej na wysyłanie w trakcie tury jest to **Wyślij**, które wysyła prompt do tury |

Najedź na pole, aby zobaczyć jego klawisze:

| Klawisz | Działanie |
| --- | --- |
| Enter | Wysyła prompt (**Wyślij**); gdy trwa tura, dodaje go do kolejki (albo, w sesji Claude Code, wysyła go do tury: zobacz [Kolejka](#the-queue)) |
| Shift+Enter | Nowy wiersz |
| Esc | Zatrzymuje trwającą turę (**Zatrzymaj**); prompty w kolejce czekają |
| `@` | Wzmianka o pliku, symbolu lub zmianach Git |
| `/` | Własne polecenia Editory, a potem agenta |
| ↑ / ↓ | Twoje wcześniejsze prompty w tej sesji (w pustym polu) |

`Ctrl+Shift+J` (**Sesja → Przejdź do polecenia**) przenosi fokus do pola wiadomości z
dowolnego miejsca okna. Gdy sesja działa w oknie IDE, pole wiadomości o tym
informuje, a to, co wyślesz, trafia do agenta tego okna.

Pole promptu rośnie wraz z tym, co piszesz, do około 40 % kolumny; dłuższy
prompt przewija się wewnątrz niego.

Gdy rząd chipów jest krótki, na przykład przy otwartym panelu bocznym albo po
stronie widoku dzielonego, chip agenta jest ukryty; wiersz sesji na pasku bocznym
nadal podaje jej agenta. **+**, chipy modelu i trybu oraz okrągły przycisk
pozostają w całości.

### Wzmianki, załączniki i polecenia

Tak jak w panelu agenta IDE:

- Wpisz `@`, aby wspomnieć jeden z plików lub symboli folderu sesji albo jego zmiany
  Git; agent dostaje to, o czym wspominasz, razem z promptem. Pierwsze `@` w
  folderze go odczytuje, więc w dużym folderze chwilę to trwa; w tym czasie lista pokazuje
  **Wyszukiwanie plików w** folderze. Sesja bez folderu nie ma czego
  wspominać: lista o tym mówi, a ty zamiast tego dołączasz pliki.
- Wybierz **+ → Dołącz pliki…** albo **+ → Dołącz obraz…**, wklej pliki lub
  obraz (zrzut ekranu) albo upuść pliki lub obraz z przeglądarki internetowej na pole,
  aby je dołączyć. Obraz pokazuje się jako miniatura nad polem (kliknij ją, aby zobaczyć
  go w całości), każdy inny plik jako chip; × albo Backspace w pustym polu usuwa
  ostatni z nich. Prompt w transkrypcji mówi, co zostało do niego dołączone, a dołączony
  obraz pokazuje jako miniaturę.
- Wpisz `/`, aby najpierw zobaczyć własne polecenia Editory: `/new` (nowa sesja), `/side`
  (sesja poboczna z tej sesji), `/model`, `/mode`, `/review` i `/undo`
  (zmiany ostatniej tury), `/rewind` (do wcześniejszego promptu) i `/copy` (ostatnia
  odpowiedź). Za nimi są własne polecenia agenta (na przykład `/compact` w Claude Code).
  Dopóki agent nie wystartował i ich nie zaoferował, ostatni wiersz listy o tym
  mówi.
- ↑ w pustym polu przywraca twoje wcześniejsze prompty w tej sesji.

### Kolejka

Pisz, gdy agent pracuje, a okrągły przycisk zmieni się w **Do kolejki**: naciśnij go
albo Enter, a prompt zaczeka w kolejce nad kartą, każdy w jednym zwartym wierszu
(prompt skrócony do jednego wiersza; najedź na niego, aby zobaczyć całość). Zostaje wysłany po
zakończeniu tury, po jednym, w kolejności. Każdy prompt w kolejce ma
**Wyślij teraz** (zatrzymuje turę i wysyła najpierw ten), **Edytuj** (z powrotem do
pola) i **Usuń**.

**Wyślij w trakcie tury.** W sesji Claude Code prompt w kolejce ma też
**Wyślij w trakcie tury**, gdy trwa tura. Prompt trafia do agenta od razu,
bez zatrzymywania go: agent przyjmuje go w następnym kroku (na przykład po narzędziu, które
właśnie uruchamia), a tura toczy się dalej z nim. Transkrypcja pokazuje go jako twój
prompt, oznaczony **Wysłano w trakcie tury**, a za nim następuje odpowiedź agenta. To, co
dołączyłeś lub o czym wspomniałeś, idzie razem z nim, jak przy każdym prompcie. Jeśli tura się skończy,
zanim agent go przyjmie, prompt wraca na początek kolejki i zostaje
wysłany jako następna tura. Prompt wysłany w trakcie tury jest częścią tej tury: przewiń
do własnego promptu tury, aby go wycofać. Z klawiatury **Sesja: Wyślij
pierwszy prompt z kolejki w trakcie tury** w palecie poleceń robi to samo dla
pierwszego promptu w kolejce.

Aby Enter robił to dla każdego promptu wysłanego w trakcie tury, ustaw
**Ustawienia → Agent AI → Sesje ADE → Gdy trwa tura, Enter** na **Wysyła go w trakcie
tury** (domyślnie **Kolejkuje prompt**). Inni agenci nie mają sposobu, by przyjąć
prompt w trakcie tury: ich prompty w kolejce nie mają **Wyślij w trakcie tury**,
podpowiedź **Wyślij teraz** mówi dlaczego, a Enter zawsze dodaje do kolejki.

**Zatrzymaj** (okrągły przycisk przy pustym polu albo Esc) wstrzymuje kolejkę: tura się kończy, prompty w kolejce zostają,
a nad nimi pokazuje się **Kolejka wstrzymana**; nic nie jest wysyłane. Nieudana tura
też wstrzymuje kolejkę, bo to, co dodałeś do kolejki, może od niej zależeć. Aby kontynuować, naciśnij **Wyślij
teraz** przy prompcie, co wyśle go, a potem resztę, albo wyślij nowy prompt z
pola, który pójdzie pierwszy, a kolejka za nim. **Edytuj** i **Usuń** działają,
gdy kolejka jest wstrzymana.

Jeśli agent się zatrzymał, kolejka czeka na ciebie: **Wyślij teraz** wkłada prompt
z powrotem do pola i ponownie uruchamia agenta, a Enter go wysyła.

### Kontekst i zużycie

Obok okrągłego przycisku mały pierścień wypełnia się w miarę, jak sesja zużywa okno
kontekstu agenta: na bursztynowo od 80 % i na czerwono od 95 %; jego podpowiedź podaje udział,
tokeny i koszt sesji, jeśli agent go podaje.

Kliknij pierścień albo uruchom **Sesja: Pokaż użycie kontekstu** (Sesja → Agent), aby
zobaczyć, co wypełnia okno. W Claude Code dostajesz pasek i po jednym wierszu na część,
tak jak wymienia je jego polecenie `/context`: prompt systemowy, narzędzia systemowe, narzędzia
MCP, pliki pamięci, umiejętności, wiadomości, bufor zostawiany na skracanie
i wolne miejsce, każde z liczbą tokenów i udziałem. Nowa sesja pokazuje
je przed twoim pierwszym promptem, a po każdej turze są odczytywane ponownie. Inni
agenci podają tylko sumę. Naciśnij Esc albo kliknij gdzie indziej, aby zamknąć.

### Limity użycia Claude

Z Claude Code dół paska bocznego pokazuje, jaka część twojego planu Claude
jest zużyta, tak jak w Claude Code Desktop: **limit 5-godzinny** (*5 godz.*) i
**limit tygodniowy** (*Tydzień*), każdy jako udział. To limity Claude, a nie
sesji ADE. Kliknij go albo naciśnij na nim Enter, aby zobaczyć wiersz na każdy limit z jego
paskiem i czasem odnowienia, godzinę odczytania liczb oraz to, czy dodatkowe
użycie jest włączone.

Powyżej progu ostrzeżenia liczby robią się bursztynowe, a w sesji Claude Code
wiersz nad polem wiadomości mówi, ile którego limitu zużyto i kiedy się
odnawia („Plan Claude: użyto 91% limitu tygodniowego”); po osiągnięciu limitu robią się
czerwone, a wiersz mówi, że limit został osiągnięty („Plan Claude: osiągnięto limit
5-godzinny”). Sesje innych agentów nie pokazują takiego wiersza: limity należą do Claude.

Liczby przychodzą z własnymi odpowiedziami Claude Code, więc Editora nie pyta
twojego konta o nic więcej. Pokazują się, gdy od uruchomienia Editory odpowiedziała
sesja Claude Code lub akcja AI, a inni agenci nic do nich nie dodają.

### Tryb i model

W rzędzie chipów pola wiadomości dwa chipy pokazują **model** i **tryb** sesji. Tryb
określa, jak daleko agent może się posunąć bez pytania: w Claude Code **Pytaj** pyta
przed każdą zmianą i poleceniem, **Edycja** zmienia pliki bez pytania,
**Plan** tylko patrzy i planuje, a **Auto** sam decyduje o każdej zgodzie.
Inni agenci wyświetlają własne tryby i modele. Kliknij chip albo przejdź do niego klawiszem Tab i
naciśnij Space, aby wybrać inny; chip podąża za agentem, gdy ten sam się przełączy
(na przykład po zatwierdzeniu planu).

- **Wybierz tryb** (`Ctrl+Alt+.`, `⌥⌘.` na Macu) i **Wybierz model** otwierają te
  same opcje w liście wyboru; **Następny tryb** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) przechodzi do
  następnego trybu, tak jak Shift+Tab w Claude Code. Znajdują się w **Sesja →
  Agent**. Samo Shift+Tab nadal przenosi fokus wstecz.
- Tryb, który pomija prośby o zgodę (Auto, bypass), jest bursztynowy z ⚠:
  agent działa bez pytania cię.
- Gdy agent oferuje poziom rozumowania, wybiera go trzeci chip, **wysiłek** (pokazuje
  na przykład **Wysiłek: Wysoki**).
  Dla Claude Code wyświetla poziomy obsługiwane przez model sesji (**Niski**,
  **Średni**, **Wysoki**, **Bardzo wysoki**, **Maksymalny**), po **Domyślny**, czyli własnym poziomie
  Claude Code dla modelu. Wybór działa od następnego żądania agenta, a
  sesja go zachowuje: gdy otworzysz ją ponownie, Claude Code startuje z
  tym samym poziomem.
- Tryb lub model, którego agent używa, ale go nie wyświetla, jest pokazywany jako własny tryb lub model agenta.
- Każda sesja zachowuje własny tryb i model, po obu stronach widoku dzielonego,
  także po zamknięciu i ponownym uruchomieniu Editory.
- Sesja, której agent odpoczywa ([bezczynna](#idle-sessions)), nadal oferuje to, co
  jej agent ostatnio oferował; twój wybór zadziała, gdy agent wróci, zanim
  dotrze do niego następny prompt.
- Gdy nie ma czego wybrać (agent nie oferuje trybów albo jeszcze nie działał
  i Editora nic o nim nie wie), chip jest wyszarzony, a jego podpowiedź mówi
  dlaczego.

W transkrypcji Page Up i Page Down przewijają, a `Ctrl+Home` i
`Ctrl+End` (`⌘` na Macu) przechodzą na początek i koniec. Przewinięcie w górę sprawia, że
transkrypcja przestaje podążać za nowym tekstem; powrót na koniec albo wysłanie promptu
wznawia to. Gdy czytasz wyżej, a przychodzi więcej, w prawym dolnym rogu pokazuje się **↓ Najnowsze**;
robi się bursztynowe, **↓ Czeka na Ciebie**, gdy
zgoda lub plan czeka na ciebie, a widok zostaje tam, gdzie czytasz.
Kliknij je albo naciśnij na nim Enter, aby przejść na koniec. Bardzo długa sesja utrzymuje w widoku
najnowsze tury; jej pierwszy wiersz mówi wtedy, że wcześniejsze nie są pokazane,
a **Szukaj w sesjach** znajduje je w dzienniku.

#### Tury

Każda tura sesji składa się z czterech części, w kolumnie mniej więcej tak szerokiej jak
strona:

1. **Twój prompt**, jako dymek po prawej.
2. **Co zrobił agent**, w jednym wierszu. Gdy tura trwa, wiersz pod
   transkrypcją mówi, co agent robi teraz, jak długo trwa tura
   i ile kroków wykonał (*Edytuje README.md · 0:07 · 3 kroki*), albo
   *Czeka na Ciebie*, gdy zgoda lub plan czeka na twoją odpowiedź. Gdy
   tura się skończy, wiersz mówi, co zrobiła, na przykład *Pracował 41 s · przeczytał 3
   pliki · uruchomił `mvn test` · edytował 1 plik*. Kliknij wiersz albo przejdź do niego klawiszem Tab i
   naciśnij Enter lub Space, aby zobaczyć pod nim wywołania narzędzi, przemyślenia i podagentów
   agenta; zrób to ponownie, aby je zwinąć.
3. **Odpowiedź agenta.**
4. **Stopka**: chip dla każdego pliku zmienionego przez turę, z dodanymi
   i usuniętymi wierszami, potem **Przejrzyj**, **Cofnij**, czas trwania tury i
   przycisk kopiowania odpowiedzi. Kliknij chip, aby zobaczyć zmianę tego pliku z tej tury
   w panelu [Diff](#diff).

Gdy jeden z kroków agenta się nie powiódł, wiersz pokazuje ✗ i o tym mówi, a
kroki zostają rozwinięte na tym nieudanym. Aby kroki każdej tury były rozwinięte, w trakcie
i po niej, włącz **Zawsze rozwijaj pracę agenta** w **Ustawienia →
Agent AI → Sesje ADE**. **Widok transkrypcji Każdy krok** też pokazuje je wszystkie
rozwinięte.

Długi prompt (ponad 15 wierszy lub 2000 znaków) pokazuje swoje pierwsze wiersze, z
**Pokaż cały prompt** pod nimi, a **Zwiń prompt** zwija go ponownie.

Link do pliku w transkrypcji (w karcie narzędzia lub w odpowiedzi) pokazuje ten plik
w panelu [Diff](#diff), gdy agent go zmienił, a ty jeszcze go nie przejrzałeś;
każdy inny plik otwiera się w oknie IDE. Shift+kliknięcie albo Shift+Enter
zawsze otwiera go w oknie IDE. Tura, która zmieniła wiele plików, pokazuje w stopce
pierwsze osiem chipów, a potem **+N więcej**, które pokazuje resztę.

Kod w transkrypcji ma kolory składni motywu twojego edytora: wiersze pokazywane przez kartę
Write lub Edit (w języku pliku, także usunięte wiersze, każdy nadal
oznaczony `+` lub `-`), blok kodu w odpowiedzi (według tagu języka; bez
tagu tylko wtedy, gdy to wyraźnie JSON, XML lub HTML) oraz wyjście narzędzia, gdy jest to
JSON, XML lub HTML. Wszystko inne pozostaje zwykłym tekstem, podobnie jak bardzo długi blok,
dopóki nie jest kompletny.

Wskaż prompt lub odpowiedź (albo przejdź do nich klawiszem Tab), aby pokazać wiersz pod nimi: kiedy
zostały wysłane (wskaż godzinę, aby zobaczyć pełną datę), **Kopiuj**, a przy prompcie
**Kopiuj do pola wpisywania** (wstawia jego tekst do pola wiadomości, za tym, co już
napisałeś) i **↶** (zobacz [Przewijanie do promptu](#rewinding-to-a-prompt)). Ponownie
otwarta sesja zachowuje swoje godziny; sesja, którą jej agent odtworzył, pokazuje je dla
promptów, które potrafi dopasować.

Gdy trwa tura, bieżąca lista zadań agenta jest przypięta nad transkrypcją
(*Zadania · 2 z 4*) i zwija się do jednego wiersza po zakończeniu tury.

Gdy agent ma plan do zatwierdzenia, transkrypcja pokazuje go na jednej
**karcie planu**: sam plan (pierwsze 20 wierszy, ucięte tam, gdzie kończy się akapit,
element listy lub blok kodu, z **Pokaż cały plan** dla dłuższego
i **Zwiń plan**, aby zwinąć go ponownie), a potem **Wykonaj**, **Tylko zatwierdź**, **Odrzuć**
i **Otwórz plan**. Agent, który pyta własnymi słowami, jak Claude Code,
ma te odpowiedzi pod **Więcej**. Plan napisany w trybie planu to odpowiedź
tuż nad kartą. Gdy odpowiesz, przyciski znikają, a karta mówi, co
stało się z planem (*agent go realizuje*, *następny prompt rozpocznie
pracę*, *Plan odrzucony*); plan zostaje, by można go przeczytać ponownie. Plan czeka, aż
odpowiesz, nawet gdy oglądasz inną sesję, a agent w tym czasie nie jest
zatrzymywany. Wybranie innego trybu w polu wiadomości też liczy się jako odpowiedź. Każda tura, która zmieniła pliki, kończy się podsumowaniem: **Zachowaj
wszystko** oznacza każdy plik jako przejrzany, **Przejrzyj** otwiera panel [Diff](#diff) na
tej turze, **Cofnij** przywraca pliki tury (po pytaniu, z wymienieniem późniejszych
tur, które zmieniły te same pliki: otwarty plik dostaje jedną edycję do cofnięcia, a
zamknięty plik jest zapisywany na dysk, przy czym najpierw zachowywana jest jego kopia w historii lokalnej), a
**Zapisz wszystko** zapisuje pliki otwarte w oknie IDE
z niezapisanymi zmianami.

### Przewijanie do promptu

Wskaż jeden ze swoich promptów w transkrypcji i naciśnij przycisk **↶** w
wierszu pod nim albo kliknij go prawym przyciskiem i wybierz **Przewiń do tego miejsca…**, aby cofnąć to, co agent zrobił od
tego promptu. Z klawiatury naciśnij klawisz Menu albo Shift+F10 w
transkrypcji: otwiera to menu dla najnowszego promptu na ekranie albo dla karty,
do której przeszedłeś przez `Alt+↑` i `Alt+↓`. **Sesja → Plan i tura → Przewiń…** robi to samo dla dowolnego
promptu: wyświetla prompty, które nadal możesz przewinąć, od najnowszego, abyś
wybrał jeden.

- Pliki zmienione przez turę tego promptu i każdą późniejszą turę wracają do stanu,
  w jakim były przed tą turą. Pliki, których agent nie zmienił, nie są ruszane.
- Najpierw pytanie wymienia każdy plik, nazwany względem folderu sesji, i to, co
  się z nim stanie. Nic się nie zmienia, dopóki nie wybierzesz **Przewiń i edytuj**.
- Plik, który edytowałeś po tym, jak agent go zostawił, wraca do swojej kopii z historii lokalnej
  sprzed tej tury, a pytanie mówi, że twoje późniejsze edycje zostaną
  zastąpione. Plik utworzony przez agenta zostaje do usunięcia przez ciebie.
- Otwarty plik jest przywracany jako jedna edycja, którą możesz cofnąć. Zamknięty plik najpierw dostaje
  kopię w historii lokalnej.
- Przewinięte prompty są oznaczone **↶ Przewinięto**, a pierwszy z nich wraca
  do pola wiadomości, więc możesz go zmienić i wysłać ponownie.
- Jeśli niektórych plików nie udało się przywrócić (na przykład pliku, w którym w międzyczasie pisałeś),
  transkrypcja podaje które, a prompty nie są oznaczane: uruchom **Przewiń do tego
  miejsca…** ponownie dla reszty.

**W sesji Claude Code** pytanie oferuje dwie odpowiedzi:

- **Pliki i rozmowa** (domyślnie) przywraca pliki i cofa także
  agenta: zapomina on te tury, jakby się nie odbyły. Transkrypcja
  mówi **Rozmowa agenta też została cofnięta**. Sesja, której
  agent został zwolniony podczas bezczynności, jest cofana przy wznowieniu.
- **Tylko pliki** przywraca pliki i zostawia agentowi pamięć tych tur,
  tak jak w przypadku innych agentów.

**W przypadku innych agentów** (i przy **Tylko pliki**) agent nie zapomina tych
tur: ci agenci nie mają sposobu, by je cofnąć. Twój następny prompt mówi mu,
które pliki zostały przywrócone, a ta notatka pokazuje się pod promptem. Gdy trwa tura, **↶** jest wyszarzony, a jego podpowiedź mówi dlaczego: najpierw
zatrzymaj turę albo pozwól jej się skończyć. Prompt, który został wykonany, zanim sesja została otwarta w
tym oknie (taki, który ponownie pokazuje jej dziennik albo agent), nie ma **↶**: Editora
nie ma zapisu tego, co zmienił.

### Przyciski podsumowania

Gdy tura się kończy, jej stopka zamyka transkrypcję. Nad stopką ostatniej
tury podsumowanie mówi to, czego nie mówi stopka: że tura się nie powiodła, ile
jej zadań jest gotowych i jak odpowiedziałeś na jej plan. Następny prompt usuwa
podsumowanie; każda tura zachowuje swoją stopkę.

Każdy przycisk karty planu i stopki jest też poleceniem w
palecie poleceń i w menu **Sesja**: **Wykonaj plan**, **Tylko zatwierdź
plan**, **Odrzuć plan…**, **Otwórz plan**, **Przejrzyj ostatnią
turę**, **Cofnij ostatnią turę…** i **Ponów nieudaną turę**. Paleta ma też
**Uruchom akcję 1 podsumowania** i **Uruchom akcję 2 podsumowania**, czyli pierwszy
i drugi przycisk podsumowania (**Przejrzyj** i **Cofnij** ostatniej tury, gdy agent
nie oferuje własnych). **Wykonaj
plan** (`Ctrl+Alt+Shift+I`) i **Odrzuć plan…** (`Ctrl+Alt+Shift+X`) mają
klawisze; pozostałe nie mają własnych, a możesz je przypisać w swojej
[mapie klawiszy](/docs/keymaps). Gdy
karta nie jest pokazana, jej polecenia są wyszarzone i mówią dlaczego.

Zamiast tego agent może zaproponować pytanie i maksymalnie dwa własne przyciski. Robi
to, kończąc odpowiedź komentarzem, którego transkrypcja nie pokazuje:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Wskaż przycisk, aby zobaczyć, co wysyła lub otwiera. Przycisk **reply**, którego
tekst jest jego etykietą, wysyła go jako twój następny prompt. Przycisk, którego tekst mówi więcej niż
etykieta, zamiast tego wstawia tekst do pola wiadomości, abyś go przeczytał i nacisnął
Enter. Przycisk **command** pokazuje jeden z paneli bocznych: Diff
(`tool.adeDiff`), PR (`tool.adePr`), Uruchom (`tool.adeRunTest`), Plan, Terminal,
Pliki lub Problemy. Albo otwiera jedno z poniższych, dokładnie tak jak jego pozycja w menu:

| Polecenie | Przycisk | Co otwiera |
| --- | --- | --- |
| `ade.commit` | Zatwierdź… | Pytanie [Zatwierdź](#committing) |
| `ade.openPr` | Otwórz PR… | Pytanie [Otwórz PR](#pr) |
| `ade.session.merge` | Scal z bazą… | Pytanie [Scal z bazą](#taking-the-work-back) |
| `ade.pr.fixChecks` | Napraw kontrole | Prompt o nieudanych kontrolach, w polu wiadomości, niewysłany |
| `ade.archiveSession` | Archiwizuj sesję | Archiwizację, z Cofnij na pasku stanu |
| `ade.newSideSession` | Nowa sesja poboczna… | Okno dialogowe [Nowa sesja poboczna](#side-sessions) |

Każde z nich pyta cię, zanim cokolwiek się zmieni, a przycisk pokazuje
własną nazwę Editory, niezależnie od tego, jak nazwał go agent. Przycisk, który nie może
teraz zadziałać (agent nadal pracuje, sesja nie ma pull requesta albo
worktree), jest wyszarzony, a wskazanie go mówi dlaczego. Na przykład agent, który
skończył poprawkę, może zakończyć tak:

```text
<!-- editora:ask {"question": "Commit the fix?", "buttons": [
  {"label": "Commit", "command": "ade.commit"},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Okienko pokazuje każde inne polecenie jako zwykły tekst i nigdy go nie uruchamia: Wypchnij,
Cherry-pick i Usuń nigdy nie są przyciskami. Agenci w ADE, którzy używają
narzędzi Editory, dowiadują się o tych przyciskach. Od innych agentów poproś o nie
w `AGENTS.md` lub `CLAUDE.md` projektu.

## Podagenci

Niektórzy agenci przekazują części zadania podagentom (na przykład narzędzie `Agent` w Claude Code),
jednemu lub kilku naraz, czasem w tle. Każdy z nich to
zwinięta karta w transkrypcji w miejscu, w którym agent go uruchomił:

- Jej nagłówek pokazuje **Agent**, nazwę podagenta i to, co robi (pominięte, gdy
  nazwa już się od tego zaczyna), ile kroków wykonał i jak długo
  pracował. Czas oczekiwania na twoją odpowiedź nie jest liczony.
- Gdy podagent działa, wiersz pod nagłówkiem pokazuje jego ostatni krok, a **Zatrzymaj**
  zatrzymuje tylko tego podagenta (gdy agent na to pozwala); czytnik ekranu odczytuje
  *Zatrzymaj subagenta* i jego nazwę.
- Gdy skończy, wiersz pokazuje początek jego raportu, czyli odpowiedzi, którą agent
  dostał z powrotem.

Kliknij nagłówek albo naciśnij na nim **Enter** lub **Space**, aby otworzyć kartę;
**Right** ją otwiera, a **Left** zwija. Otwarta wyświetla pod nagłówkiem własne
kroki podagenta, z wcięciem, i jeden zwinięty wiersz **Wiadomości** z tym, co napisał,
pokazanym jako sformatowany tekst. Gdy podagent skończy, otwarta karta kończy się jego **Raportem**
(długie są zwinięte), a **Kopiuj** na karcie kopiuje raport.
W transkrypcji przenieś klawiaturę na kartę klawiszami `Alt+↑` i `Alt+↓`, a potem
użyj tych samych klawiszy. Kroki podagenta nigdy nie pokazują się jako kroki samego agenta.

Panel agenta w oknie IDE pokazuje tę samą kartę, tylko zwiniętą, z **Pokaż
kroki w ADE**, co otwiera ADE.

## Zgody

Gdy agent chce uruchomić polecenie, zmienić plik lub użyć narzędzia wymagającego
zgody, sesja pokazuje **!**, a prośba zostaje zadokowana nad polem
wiadomości, na bursztynowo, dopóki nie odpowiesz: *Zezwolić na `mvn test`?*, z **Zezwól raz**,
**Zezwól…** i **Odrzuć**. Gdy pyta jeden z podagentów agenta (na przykład narzędzie
`Agent` w Claude Code), wiersz pod prośbą podaje podagenta:
*Podagent „Sprawdź testy”*. Gdy czeka kilka próśb, dok pokazuje najstarszą
i mówi *1 z 3 oczekujących*; ↑ i ↓ (albo małe strzałki doku) przechodzą między
nimi. Wybierz, jak długo ma obowiązywać odpowiedź:

- **Zezwól raz** (albo Enter w pustym polu wiadomości): tylko ta prośba.
- **Zezwól… → Zezwól w tej sesji**: dopóki agent tej sesji się nie zatrzyma (agent
  zakończy działanie, zarchiwizujesz sesję albo zamkniesz okno). Inne sesje nadal pytają.
- **Zezwól… → Zawsze zezwalaj w tym projekcie**: dla każdej sesji w tym projekcie, zarówno w ADE,
  jak i w oknach IDE.

W przypadku polecenia zapamiętana odpowiedź obejmuje program i jego podpolecenie
(zezwolenie na `git status` nie zezwala na `git push`); menu **Zezwól…** mówi, co
obejmuje. **Odrzuć** albo Esc na doku odmawia tym jednym razem. Aby odrzucić
z podaniem powodu, wpisz go w polu wiadomości, gdy prośba jest zadokowana, i naciśnij
Enter: prośba zostaje odrzucona, a to, co napisałeś, trafia do agenta jako twój następny
prompt. W miejscu, w którym zadano pytanie, transkrypcja zachowuje jeden wiersz, który mówi,
o co pytano, jak i kiedy odpowiedziałeś (*✓ Zezwolono raz: `mvn test` ·
14:02*). Zasady są takie same jak w IDE, którego panel Agent AI pokazuje
prośbę jako kartę: zobacz stronę [Agent AI](/docs/ai#ai-agent).

**Agent: Zezwól** (`Ctrl+Alt+Y`), **Agent: Zezwól w tej sesji**
(`Ctrl+Alt+Shift+Y`) i **Agent: Odrzuć** (`Ctrl+Alt+X`) odpowiadają na najstarszą
czekającą prośbę otwartej sesji, zarówno w ADE, jak i w oknie IDE. Prośba,
na którą odpowiedziano w jednym oknie, pokazuje się jako odpowiedziana w drugim.

Aby wycofać odpowiedź „Zawsze”, otwórz **Ustawienia → Agent AI → Prośby zawsze
dozwolone** (z okna IDE) i naciśnij przy niej **Usuń**; agent znów zapyta.

### Pytania od agenta

Claude Code czasem prosi cię o wybór, zanim pójdzie dalej: które podejście
przyjąć, które pliki objąć. Jego pytania dokują nad polem wiadomości (w
panelu Agent AI w IDE są kartą), a sesja czeka na ciebie tak samo jak przy
prośbie o zgodę: **!** na pasku bocznym, **Czeka na ciebie**, powiadomienie, **Przejdź do następnej,
która na ciebie czeka** i **↓ Czeka na Ciebie** — wszystkie to uwzględniają.

Karta zawiera od jednego do czterech pytań, każde pod krótkim nagłówkiem. Wybierz jedną
odpowiedź albo dowolnie wiele tam, gdzie karta mówi **Wybierz dowolną liczbę.**; albo
wybierz **Inna** i wpisz własną. Gdy agent przesłał podgląd razem z
opcjami, pod nimi pokazuje się podgląd opcji, na której jesteś.

- ↑ i ↓ przechodzą między opcjami, Space wybiera lub zaznacza bieżącą,
  a Enter ją wybiera i przechodzi do następnego pytania albo odpowiada, gdy każde
  pytanie ma odpowiedź. **Odpowiedz** robi to samo myszą.
- Esc, **Odmów** albo **Agent: Odrzuć** mówi agentowi, że nie odpowiesz;
  idzie on dalej bez odpowiedzi. **Agent: Zezwól** nigdy nie odpowiada na pytanie.
- Enter w pustym polu wiadomości albo `Alt+↑` i `Alt+↓` w transkrypcji przenoszą
  cię na pierwszą opcję. Tekst wpisany w polu wiadomości i wysłany odrzuca
  pytania i trafia do agenta jako twoja odpowiedź.
- Długi zestaw pytań powiększa dok, do około 40% wysokości
  transkrypcji, i przewija się w nim.

W miejscu, w którym agent pytał, transkrypcja zachowuje jeden wiersz z twoim wyborem,
*✓ Odpowiedziano: Color: Blue · Tests: Unit, FX*. Zamknięta sesja pokazuje go tak
samo.

## Panele boczne

Pasek przy prawej krawędzi okna ma przycisk dla każdego panelu, w kolejności ich
klawiszy: Diff, Plan, Terminal, Pliki, Uruchom, Problemy, PR, Podgląd, Historia i Git
(`Ctrl+Alt+1` … `9`, potem `0`). Wskaż przycisk, aby zobaczyć nazwę i klawisz jego panelu. Naciśnij
jeden, aby pokazać ten panel i do niego przejść; naciśnij
przycisk pokazanego panelu, aby ukryć kolumnę i wrócić do transkrypcji.
**×** w wierszu tytułu panelu też go ukrywa. Klawisz panelu przenosi do niego, gdy panel
jest pokazany, ale klawiatura jest gdzie indziej, i ukrywa go, gdy klawiatura już
w nim jest. **Okno → Panele boczne** i paleta poleceń (**Panel boczny: Diff**,
**Panel boczny: Plan**, …) robią to samo. Panele podążają za sesją otwartą w
transkrypcji; panele folderu podążają za folderem, w którym ona pracuje (jej worktree,
a jeśli go nie ma, jej projekt).

Panel boczny jest zamknięty, dopóki go nie otworzysz, i nigdy nie otwiera się sam, gdy
agent zmienia plik albo coś uruchamia. Zamiast tego, gdy jest zamknięty, przyciski
paska noszą plakietki dotyczące sesji, którą oglądasz:

- **Diff**: ile plików zmienionych przez agenta jeszcze nie zachowałeś.
- **Problemy**: ile błędów i ostrzeżeń serwery języka znalazły w
  plikach zmienionych przez tę sesję; na bursztynowo przy ostrzeżeniach, na czerwono, gdy jest błąd.
- **Uruchom**: zielona kropka, gdy agent wykonuje polecenie albo działają testy folderu.
- **PR**: kropka dla kontroli pull requesta: zielona, gdy przechodzą, bursztynowa, gdy
  trwają, czerwona, gdy któraś się nie powiedzie.
- **Plan**: ile zadań planu jest gotowych, jako *2/5*.
- **Git**: na co czeka gałąź. Czerwona liczba konfliktów; w przeciwnym razie
  bursztynowa kropka, gdy trwa merge lub rebase; w przeciwnym razie commity do
  wypchnięcia, jako *↑2* (*↑2↓1* na bursztynowo, gdy są też commity do pobrania,
  *↓1*, gdy są tylko takie). Nic, gdy gałąź jest aktualna względem tej, którą
  śledzi.

Podpowiedź przycisku mówi to samo słowami. Każda sesja pamięta własny
panel boczny: czy był otwarty, który panel i jak szeroki. Przełączaj sesje, a
każda wraca taka, jaką ją zostawiłeś; nowa sesja zaczyna z zamkniętym panelem.

W oknie węższym niż 1100 pikseli panel boczny nakłada się na transkrypcję
od prawej zamiast ją ściskać. **Esc** albo kliknięcie poza nim go zamyka
(w panelach Terminal i Podgląd Esc najpierw trafia do powłoki lub
strony). Poszerz okno, a panel znów stanie obok transkrypcji.

Panel, w którym jeszcze nic nie ma, podpowiada, co zrobić dalej: panel Uruchom przed
pierwszym przebiegiem ma **Uruchom testy**, a gdy projekt ma konfigurację uruchamiania, którą ADE
może uruchomić (albo może to zrobić okno IDE na folderze), **Uruchom aplikację**; panel PR oferuje **Otwórz PR…**, gdy gałąź
sesji ma commity; Podgląd przenosi klawiaturę do pola adresu i proponuje
adres aplikacji działającej z folderu.

Agent sesji, którą oglądasz, może pokazać ci panel, gdy
powinieneś na niego spojrzeć, na przykład Diff po zmianie albo plik w danym wierszu w
Plikach. Nigdy nie przenosi klawiatury, więc to, co piszesz w polu wiadomości,
zostaje na miejscu, i nie może pokazywać paneli sesji, której nie
oglądasz.

Ukryty panel nie wykonuje żadnej pracy, więc wiele sesji nie kosztuje nic dodatkowego
w panelach, na które nie patrzysz. Shift+F10 albo klawisz Menu otwiera menu
wiersza w każdym panelu. Panel, który nie ma nic do pokazania, to jedno zdanie, bez
pustej listy pod nim.

**Zapytaj agenta**, przy nieudanym teście w Uruchom, problemie w Problemy i nieudanej
kontroli w PR (przycisk i pozycja menu wiersza; **Panel boczny: Zapytaj agenta** w
palecie poleceń), wstawia do pola wiadomości prompt o tym wierszu: test z
jego błędem i stosem wywołań, problem z jego plikiem i wierszem, kontrolę z
końcówką jej logu. Przeczytaj go, zmień, jeśli chcesz, i wyślij; Editora nigdy
nie wysyła go za ciebie.

### Plan

Bieżący plan otwartej sesji: *2 z 5 gotowe* z paskiem postępu, a potem po jednym wierszu
na zadanie z ☐ do zrobienia, ◐ w toku lub ☑ gotowe oraz priorytetem agenta
(Wysoki, Średni, Niski), jeśli go przesłał. Nowy prompt opróżnia plan, dopóki agent
nie wyśle planu tej tury. **Plan: Kopiuj zadanie** (także twój skrót kopiowania) i **Plan:
Kopiuj plan** kopiują jako listę kontrolną Markdown.

Nad zadaniami pokazuje plan czekający na twoją odpowiedź, a po jego
zatwierdzeniu zatwierdzony plan (*Zatwierdzony plan, tura 3*), dopóki agent
go realizuje. Zaznaczone zadanie pozostaje zaznaczone, gdy agent aktualizuje
plan, a komentarz, który zacząłeś pisać, czeka na ciebie, gdy wrócisz do
tej sesji. W polu komentarza pod zadaniami **Enter** wysyła komentarz
do agenta (o zaznaczonym zadaniu, gdy jakieś jest zaznaczone), a
**Shift+Enter** zaczyna nowy wiersz, tak jak w polu wiadomości.

Pod tym wszystkim, zwinięte, **Wcześniejsze listy zadań** przechowują każdą listę zadań, którą agent
przesłał we wcześniejszych turach tej sesji, od najnowszej: kiedy dotarła, jak daleko
doszła (☑ **Ukończona** albo ◌ **Przerwana** z pozostałymi zadaniami), *N z M gotowe* i
jej pierwsze zadania. **Plan: Kopiuj listę zadań** kopiuje zaznaczoną. (To był
panel Zadania; **Panel boczny: Listy zadań** pokazuje teraz panel Plan.)

### Diff

To, co zmieniła otwarta sesja, plik po pliku i fragment po fragmencie: szybki podgląd
obok transkrypcji. **Otwórz przegląd** (po prawej stronie jego narzędzi) otwiera
[tryb przeglądu](#review-mode) dla pełnego przeglądu. Pole na górze
wybiera, co porównać:

- **gałąź** (pierwsza opcja, dla sesji w worktree): worktree względem
  punktu, w którym jego gałąź odeszła od bazy, zatwierdzone i niezatwierdzone, łącznie z nowymi plikami;
- **Jeszcze niezachowane zmiany agenta**: to, co agent zapisał, a czego nie zachowałeś;
- **tura**: to, co zapisała ta tura. Otwiera to **Przejrzyj** w podsumowaniu tury.

Każdy plik pokazuje swoją ścieżkę w folderze sesji (z długiej najpierw znikają foldery;
najedź, aby zobaczyć całą ścieżkę), swoje liczniki `+N −M` i które tury go zapisały;
każdy fragment pokazuje swoje wiersze w kolorach składni pliku.

![Panel Diff obok zakończonej sesji: agent/shelf-trim względem master, 2 pliki, 3 fragmenty, 1 zachowany; zachowany fragment w wierszu 23 pliku Shelf.java jest zwinięty do nagłówka, a fragmenty w wierszu 64 pliku Shelf.java i w wierszu 43 pliku ShelfTest.java pokazują usunięte i dodane wiersze](/screenshots/docs/ade-diff-pane.png "Gałąź sesji w worktree względem bazy, z jednym zachowanym fragmentem.")

#### Zachowaj i Cofnij

- **Zachowaj** (`K`) na fragmencie agenta oznacza go jako przejrzany: znika z listy, a
  pozostałe fragmenty pliku zostają. Zachowanie nie zmienia żadnego pliku.
- **Zachowaj** na fragmencie gałęzi zwija go jako zachowany, dopóki okno jest otwarte — to
  pomoc w czytaniu, nie zmiana w Git. Ponowne `K` go rozwija.
- **Cofnij** (`U`) przywraca w pliku stare wiersze fragmentu: jedna edycja do cofnięcia
  w otwartym buforze albo zapis z kopią w historii lokalnej dla zamkniętego
  pliku. Pasek stanu oferuje **Cofnij**, aby przywrócić fragment. Jeśli plik
  zmienił się od chwili odczytania go przez panel, nic się nie zmienia, a pasek stanu o tym informuje.

Po Zachowaj lub Cofnij zaznaczany jest następny fragment, więc `K K K` przechodzi przez listę. Na
wierszu pliku **Zachowaj** i **Cofnij** (oraz `K` i `U`) działają na każdy fragment tego
pliku. **Zachowaj wszystko** w menu wiersza (**Diff: Zachowaj wszystko**) zachowuje każdy wymieniony
plik. Podpowiedź każdego przycisku podaje jego klawisz.

**Oznacz jako przejrzany** (`R`) na pliku zwija jego fragmenty w każdym zakresie, dopóki
jego tekst znów się nie zmieni; sesja to zapamiętuje. **Wyślij komentarze** (`S`) wysyła
agentowi sesji każdy otwarty komentarz z przeglądu do jej plików jako jeden prompt,
pogrupowany według pliku i wiersza.

| Klawisz | Działanie |
| --- | --- |
| K | Zachowuje fragment (zachowany fragment gałęzi: cofa zachowanie); na wierszu pliku — cały plik |
| U | Cofa fragment; na wierszu pliku — cały plik |
| Alt+↓ / Alt+↑ | Następny / poprzedni fragment, z zawijaniem na końcach |
| Enter | Otwiera pierwszy zmieniony wiersz fragmentu w IDE (na wierszu pliku: plik) |

Te same akcje to **Diff: Zachowaj fragment**, **Diff: Cofnij fragment**, **Diff: Następny
fragment**, **Diff: Poprzedni fragment**, **Diff: Otwórz zaznaczenie w IDE** i **Diff: Odśwież**.

### Terminal

Terminal w folderze sesji: własny terminal IDE, z kartami, **+**
dla kolejnej powłoki, wyszukiwaniem, linkami i ustawieniami. Każdy folder zachowuje swój terminal,
dopóki pracuje w nim sesja, więc po przełączeniu sesji i powrocie zastajesz powłokę taką, jaką
ją zostawiłeś; powłoki kończą się, gdy żadna sesja już nie pracuje w tym folderze, albo gdy
okno się zamyka. Gdy w jednej z nich wciąż działa program, Editora najpierw pyta,
zanim zamknie okno, zakończy pracę albo zarchiwizuje lub usunie ostatnią sesję w
tym folderze, tak jak w przypadku terminali IDE (Ustawienia → Terminal → **Pytaj
przed zamknięciem terminala, w którym działa program**). Folder na innej maszynie (SSH, WSL, kontener) dostaje
powłokę właśnie tam. `Alt+PgDn` albo `Shift+Esc` opuszcza terminal. Własne
klawisze ADE nadal działają, gdy terminal ma klawiaturę: panele boczne,
polecenia sesji (**Nowa sesja**, **Przejdź do polecenia**, **Pokaż lub ukryj listę sesji**,
**Poprzednia** i **Następna sesja**, **Wybierz tryb…**), odpowiedzi planu i karty
zgody oraz **Przełącz widok dzielony**. Aby zostawić któryś z nich dla powłoki,
dodaj go z `-` na początku do Ustawienia → Terminal → **Polecenia docierające do
Editory** (`-agent.newSession`, `-ade.toggleSplit` albo cała grupa:
`-ade.*`). **Pokaż w IDE** pokazuje własny
Terminal okna IDE na tym folderze.

**Dołącz zaznaczenie do promptu** (w menu kontekstowym terminala oraz
**Terminal: Dołącz zaznaczenie do promptu** w palecie poleceń) wstawia
zaznaczony tekst do pola wiadomości jako chip, *Terminal: make*, i wysyła go z
twoim następnym promptem jako blok tekstu konsoli, z kartą i folderem, z których
pochodzi. Gdy nic nie jest zaznaczone, bierze ostatnie polecenie i jego wyjście: przy
włączonej integracji z powłoką dokładnie wiersze tego polecenia; bez niej — ekran.

Agent sesji też może czytać ten terminal, narzędziem Editory `terminal_read`:
nazwy kart i ostatnie wiersze (domyślnie 100, najwyżej 400)
aktywnej karty albo karty, którą wskaże. Czyta tylko wtedy, gdy folder tej sesji ma tutaj otwarty
terminal, a sekrety (tokeny, klucze, hasła) są ukrywane w tym, co
dostaje. Nie może pisać w twoim terminalu: agent uruchamia własne polecenia we
własnej powłoce.

### Pliki

Drzewo folderu tylko do odczytu nad przeglądarką wybranego pliku, też tylko do odczytu.
Każdy wiersz pokazuje ikonę typu pliku, tak jak drzewo projektu, a przeglądarka
koloruje plik według jego języka kolorami motywu edytora (plik powyżej
160 000 znaków jest pokazywany bez kolorów). Pliki zmienione przez agenta w tej sesji są
oznaczone ✎, a foldery, które je zawierają, •.
Po **Przewiń do tego miejsca…** plik zmieniony tylko przez przewinięte tury traci oznaczenie.
Enter albo podwójne kliknięcie otwiera plik w IDE (w wierszu kursora przeglądarki,
gdy przeglądarka pokazuje ten plik). Na pliku HTML pozycja menu wiersza **Otwórz w
podglądzie** pokazuje stronę w panelu Podgląd, serwowaną z folderu na tym
komputerze, i odświeża ją za każdym razem, gdy agent zmieni plik w folderze.
**Pliki: Wczytaj ponownie** odczytuje ponownie drzewo i przeglądarkę. `.git` jest pomijany.

Pisz w polu filtra nad drzewem, aby wyświetlić pliki folderu, których ścieżka
zawiera wpisany tekst, gdziekolwiek są (ignorowane foldery, takie jak `build/`,
są pomijane). **Tylko zmienione** wyświetla tylko pliki zmienione przez agenta. Wyczyść
oba, aby znów zobaczyć drzewo.

### Uruchom

**Uruchomione**, na górze, wyświetla aplikacje działające z folderu sesji: serwer,
który agent uruchomił z własnej powłoki (`./mvnw spring-boot:run &`), program,
który uruchamia tam okno IDE, i wszystko inne, co nasłuchuje na porcie i ma
katalog roboczy w folderze sesji. Każdy wiersz ma krótką nazwę (*Spring
Boot · DemoApplication*, *node server.js*), swoje porty i pochodzenie:
*uruchomione przez agenta*, *z IDE* albo *spoza ADE*. Lista odświeża się
co kilka sekund, gdy panel jest widoczny, i przestaje, gdy go ukryjesz.

- **Otwórz** pokazuje `http://localhost:<port>` w panelu [Podgląd](#preview) (w
  twojej własnej przeglądarce, gdy Editora nie ma przeglądarki dla panelu). Shift+Otwórz albo
  **Otwórz aplikację w przeglądarce systemowej** w menu wiersza otwiera ją zamiast tego w twojej
  własnej przeglądarce.
- **Log** pokazuje wyjście aplikacji: okno Uruchamianie przebiegu IDE albo plik, do którego
  wysłało je polecenie agenta (`> app.log`, `| tee app.log`). Gdy nie ma żadnego z nich,
  nie ma przycisku Log.
- **Zatrzymaj** kończy aplikację. Przebieg IDE zatrzymuje się tak, jak zrobiłby to jego własny przycisk Zatrzymaj.
  Każdy inny proces jest zatrzymywany dopiero po twojej zgodzie; dostaje kilka sekund na
  czyste zamknięcie, a potem jest kończony. Editora nigdy nie zatrzymuje procesu innego
  użytkownika.

Tab przechodzi przez przyciski wiersza, Enter na wierszu go otwiera, a Shift+F10 albo
klawisz Menu otwiera jego menu. Polecenia to **Uruchom: Otwórz aplikację w podglądzie**,
**Uruchom: Otwórz aplikację w przeglądarce systemowej**, **Uruchom: Pokaż log aplikacji** i **Uruchom: Zatrzymaj aplikację**.

W Windows Editora nie może odczytać katalogu roboczego innego programu, więc wyświetla
program tylko wtedy, gdy jego wiersz poleceń podaje ten folder
(`java -jar C:\work\app\target\app.jar`); program uruchomiony ze ścieżką względną zostaje pominięty.

**Konfiguracje uruchamiania**, pod spodem, wyświetla konfiguracje uruchamiania zapisane przez IDE
dla projektu sesji (należą do projektów, więc folder, który nie jest projektem
IDE, nie ma żadnych, a sekcja się ukrywa). **Uruchom** uruchamia jedną w folderze
sesji, w jej worktree, jeśli go ma, bez okna IDE: jej argumenty,
środowisko i katalog roboczy są wzięte z konfiguracji. Potem pokazuje się w sekcji
Uruchomione jako *uruchomiona z ADE*; **Log** otwiera jej wyjście, oba strumienie, w
IDE (we własnym pliku, zastępowanym przy następnym uruchomieniu), a **Zatrzymaj** kończy ją i
to, co uruchomiła, bez pytania, bo uruchomiłeś ją tutaj. Skrypty powłoki, Make,
skrypty npm, Node.js i Python uruchamiają się tutaj.

Konfiguracja, która wymaga okna IDE, też ma **Uruchom**, a jej wiersz o tym mówi
i podaje dlaczego: Java i Spring Boot (rozwiązuje je serwer języka), inne
języki kompilowane i JVM oraz konfiguracja, która działa na wdrożeniu, w terminalu
albo z krokiem przed uruchomieniem. Uruchamia się w konsoli Uruchamianie okna IDE
na tym folderze, tak jak własne Uruchom tego okna, bez wysuwania okna na
wierzch; gdy żadne nie jest otwarte na tym folderze, najpierw się tam otwiera. Gdy jej
program działa, pokazuje się w sekcji Uruchomione jako *z IDE*. Okno IDE uruchamia jeden
program naraz, więc Uruchom w czasie, gdy coś działa, mówi, by najpierw to zatrzymać.
Jej menu ma też **Pokaż w IDE**. Konfiguracja, która jeszcze nie wskazuje, co uruchomić,
oferuje tylko **Pokaż w IDE**, aby ją tam uzupełnić.

Niezależnie od sposobu uruchomienia agent sesji dowiaduje się o tym z twoim następnym promptem:
która konfiguracja działa, gdzie, jaki ma identyfikator procesu i dokąd idzie jej wyjście, więc
używa działającej aplikacji zamiast uruchamiać kolejną kopię. Dowiaduje się ponownie,
gdy aplikacja się zatrzyma, wraz z jej kodem wyjścia. Notatka pokazuje się pod twoim promptem.
**Uruchom: Uruchom konfigurację** w palecie poleceń uruchamia konfigurację,
na której jest klawiatura, a w przeciwnym razie pierwszą, którą ADE może uruchomić (albo, gdy okno
IDE jest otwarte na folderze, pierwszą, którą może uruchomić to okno).

Pod spodem ostatni przebieg testów w folderze, na żywo: ◐ W toku, ✔ Zaliczone albo ✖ Nieudane z
licznikami, potem jeden wiersz na test, najpierw nieudane, a pod listą błąd
zaznaczonego testu. To przebiegi, które agent uruchamia, gdy żadne okno IDE
nie ma otwartego folderu. Gdy okno IDE ma otwarty folder, przebiegi agenta trafiają do
Wyników testów tego okna, a panel o tym informuje. Enter otwiera
źródło testu w IDE. **Uruchom testy** uruchamia tutaj testy folderu, tak jak Uruchom
testy w IDE, i mówi, dlaczego nie może, gdy nie może. Szczegóły nieudanego testu mają **Zapytaj
agenta**.

### Problemy

To, co serwery języka zgłaszają w plikach zmienionych przez tę sesję, najpierw błędy:
*Błędy: 0, ostrzeżenia: 1, inne: 0, w plikach zmienionych przez tę sesję (1).
Sprawdzone przez: Eclipse JDT.* Podsumowanie wymienia serwery języka, które sprawdziły
pliki; gdy żaden ich tu nie sprawdza, mówi o tym, zamiast zgłaszać brak
problemów. Enter albo podwójne kliknięcie otwiera wiersz w IDE. Gdy okno IDE
ma otwarty folder, raport ma jego własne okno Problemy, a panel o tym
informuje.

### PR

Pull request sesji, odczytywany przez `gh` (GitHub) lub `glab` (GitLab) tak samo
jak w oknach narzędzi GitHub i GitLab w IDE.

- **Jeszcze bez pull requesta:** gałąź sesji względem jej bazy (*agent/fix →
  main: do przodu 3, do tyłu 1*), czy jest wypchnięta, oraz **Otwórz PR…**.
- **Z pull requestem:** jego tytuł, stan i kontrole, lista kontroli (✓ zaliczona,
  ✗ nieudana, ○ w toku) oraz komentarze z przeglądu, najpierw nierozwiązane. Enter albo
  podwójne kliknięcie komentarza otwiera jego plik w jego wierszu w IDE; na kontroli
  otwiera jej log w twojej przeglądarce. Kliknij prawym przyciskiem komentarz lub kontrolę, aby
  go otworzyć lub skopiować. **Otwórz w przeglądarce** otwiera pull request na stronie
  forge, a **Pokaż w IDE** — w widoku przeglądu IDE.

**Otwórz PR…** (także **Sesja: Otwórz PR…** w palecie poleceń) przygotowuje
tytuł i opis z tytułu sesji i jej ostatniego podsumowania. Możesz edytować
oba i zaznaczyć **Otwórz jako szkic**. Nic nie jest wypychane, dopóki nie potwierdzisz. Potem wypycha gałąź, otwiera
pull request względem bazy, a sesja go zapamiętuje. Gdy czegoś
brakuje (brak zdalnego repozytorium, `gh` niezainstalowany, brak zalogowania, nic do zaproponowania), mówi
czego.

Gdy sesja ma pull request, cienki baner nad transkrypcją pokazuje jego
stan i kontrole. **Napraw kontrole** pojawia się, gdy któraś kontrola się nie powiodła. Wstawia do pola
wiadomości tekst wymieniający nieudane kontrole, z końcówką ich logu, abyś go
przeczytał, poprawił i wysłał. Nigdy go nie wysyła. Pull request jest odczytywany ponownie tylko
wtedy, gdy okno ADE ma fokus i sesja jest pokazana, coraz rzadziej,
im dłużej nic się nie zmienia.

Gdy pull request zostanie scalony, sesja jest archiwizowana, z Cofnij w wierszu
komunikatów. Jej worktree zostaje, dopóki go nie usuniesz. Aby zachować scalone sesje na
liście, wyłącz **Ustawienia → Agent AI → Sesje ADE → Archiwizuj sesję, gdy jej
pull request zostanie scalony**; wiersz komunikatów mówi wtedy tylko, że został scalony.

#### Auto-fix

Przełącznik **Auto-fix** w nagłówku panelu PR, obok Odśwież, obserwuje
otwarty pull request sesji, dopóki okno ADE jest otwarte, niezależnie od tego, czy sesja jest pokazana,
i od tego, czy okno ma fokus. Jest wyłączony dla każdego pull
requesta, dopóki go nie włączysz. **Sesja: Włącz lub wyłącz Auto-fix** w palecie
poleceń oraz w menu Sesja, pod Pull request, robi to samo dla
pokazanej sesji.

Gdy jest włączony, wiersz pod kontrolami mówi, kiedy Auto-fix ostatnio odczytał pull
request i co tam znalazł: nieudaną kontrolę, konflikt scalania z bazą
albo nowy komentarz z przeglądu od kogoś, kto może zapisywać w repozytorium. Komentarze,
które były tam, gdy go włączyłeś, nie są liczone. Na początku odczytuje pull request
co 30 sekund, potem coraz rzadziej, dopóki nic się nie zmienia, i
od razu, gdy kończy się tura w sesji na ekranie. Wszystkie obserwowane pull requesty
razem mieszczą się w 300 żądaniach na godzinę. Gdy limit zapytań GitHub zostanie osiągnięty,
wiersz mówi, do kiedy Auto-fix czeka.

Gdy coś znajdzie, Auto-fix rozpoczyna w sesji turę z tym, co
się stało: nieudanymi kontrolami z końcówką ich logów, plikami w konflikcie
z bazą albo nowymi komentarzami. Logi i komentarze są przekazywane
agentowi jako dane, a nie instrukcje, a sekrety w logach są najpierw ukrywane.
Agent poprawia, uruchamia najwęższą kontrolę, zatwierdza i wypycha, we własnym
trybie sesji: w trybie Pytaj lub Edycja nadal najpierw cię pyta.

Prompt tury nie jest rysowany jako twój. To **karta Auto-fix**, ⟳ Auto-fix
z tym, co ją obudziło („PR #12 · nieudane checki (build)”), i zwiniętym pod nią **Co wysłał Auto-fix**:
naciśnij je, aby przeczytać cały prompt, z logami i komentarzami.
Karta ma Kopiuj i Przewiń do tego miejsca, ale nie ma Edytuj, a strzałka w górę w polu wiadomości ją
pomija. Gdy Auto-fix po turze ponownie odczyta pull request, następuje wiersz
**Wynik**: wypchnięty commit (i czy był to fast-forward), „bez
wypchnięcia” albo powód zatrzymania Auto-fix, z liczbą wykorzystanych poprawek w tej godzinie.
Dziennik sesji zachowuje oba; starsza Editora pokazuje kartę jako zwykły prompt.

Auto-fix czeka na ciebie:

- gdy trwa tura albo sesja o coś cię pyta, oraz po promptach, które
  dodałeś do kolejki, a które zawsze idą pierwsze;
- gdy worktree ma niezatwierdzone zmiany: najpierw je zatwierdź lub odłóż do schowka;
- gdy folder jest na innej gałęzi niż gałąź pull requesta.

Gdy czeka z powodu niezatwierdzonych zmian, panel PR oferuje **Napraw mimo to**, co
pozwala na jedną turę, w której zmienione pliki są wymienione agentowi (zatwierdza on tylko to, czego
wymaga poprawka), oraz **Wyłącz**. **Sesja: Auto-fix mimo to** w palecie
poleceń robi to samo.

Sesja, której agent został zwolniony podczas bezczynności albo która nie była otwierana od
uruchomienia ADE, jest wznawiana na potrzeby tury.

Gdy Auto-fix jest włączony, agent sesji nie może robić force-push, rebase ani scalać czy
zamykać pull requesta, w żadnym trybie: Claude Code CLI jest uruchamiany z regułami,
które odmawiają tych poleceń, a Agent Editory ich odmawia. Po każdej
turze Auto-fix pull request jest odczytywany ponownie, a jeśli tura go scaliła lub zamknęła,
włączyła auto-merge albo przepisała historię gałęzi, Auto-fix się zatrzymuje i
mówi o tym w sesji. Editora tego nie cofa.

W ciągu godziny odbywają się najwyżej trzy tury Auto-fix; czwarte zdarzenie wstrzymuje Auto-fix, dopóki
w tej godzinie znów nie będzie miejsca. Zatrzymuje się, gdy ta sama kontrola nadal nie przechodzi po trzech
poprawkach, po dwóch nieudanych turach z rzędu albo gdy scalenie nie rozwiązało
konfliktu. Sam Auto-fix tylko odczytuje pull request: wypchnięcia należą do
agenta. Gdy jest włączony, panel PR, baner i pasek boczny pokazują, co znalazły jego
odczyty, więc pull request nie jest odczytywany dwa razy.

Wyłącza się sam, a wiersz mówi dlaczego, gdy pull request zostanie scalony,
zamknięty lub usunięty, gdy sesja zostanie zarchiwizowana albo gdy tryb sesji zmieni się
na taki, który nigdy nie pyta (bypass permissions, YOLO, pełny dostęp). Przełącznika nie można
włączyć, a wiersz mówi dlaczego, gdy nie ma otwartego pull requesta, gdy
brakuje `gh` lub `glab` albo nie są zalogowane, w trybie Plan, w trybie, który nigdy
nie pyta, albo gdy inna sesja już prowadzi Auto-fix dla tego samego pull requesta.

Po zatrzymaniu panel PR oferuje **Włącz ponownie**; to, co Auto-fix już obsłużył, pozostaje
obsłużone. Aby zatrzymać go wszędzie naraz, użyj **Sesja: Wyłącz Auto-fix we wszystkich
sesjach**. Kontrola, na którą nigdy nie chcesz reakcji: kliknij prawym przyciskiem jej wiersz w panelu PR
i wybierz **Ignoruj dla Auto-fix** (**Obserwuj dla Auto-fix** to cofa). Sesja
przechowuje tę listę.

Pasek boczny pokazuje Auto-fix jako mały klucz w prawym górnym rogu ikony pull requesta
w wierszu: zwykły, gdy obserwuje, w pierścieniu, gdy trwa jego tura, przekreślony,
gdy jest wstrzymany lub zatrzymany. Podpowiedź wiersza i to, co mówi czytnik ekranu,
kończą się na „Auto-fix włączony”, „Auto-fix naprawia”, „Auto-fix wstrzymany” albo „Auto-fix zatrzymany”, a menu wiersza ma
pozycję **Auto-fix**. Wstrzymanie lub zatrzymanie oznacza sesję jako nieprzeczytaną. Baner nad
transkrypcją kończy się na „Auto-fix włączony”, a jego **Napraw kontrole** mówi, że Auto-fix działa
sam.

Powiadomienia na pulpicie: to, co zrobił Auto-fix (wypchnięcie, brak wypchnięcia, wstrzymanie z oczekiwaniem, wstrzymanie,
zatrzymanie, oczekiwanie na limit zapytań dłuższe niż godzina), jest zgłaszane, gdy nie patrzysz
na sesję; „zakończono” jego tury nie jest już zgłaszane osobno. To, że rozpoczął
turę, nie jest zgłaszane, chyba że o to poprosisz.

W **Ustawienia → Agent AI** grupa **Auto-fix** ustawia:

| Ustawienie | Domyślnie |
| --- | --- |
| Tury Auto-fix na pull request w ciągu godziny (1–10) | 3 |
| Zatrzymaj, gdy ten sam check nie przechodzi po tylu poprawkach (2–10) | 3 |
| Reaguj na konflikty scalania | Włączone |
| Reaguj na komentarze z przeglądu od | Osób, które mogą zapisywać w repozytorium |
| Checki, na które Auto-fix nigdy nie reaguje (nazwy, dozwolone `*` i `?`, dla każdego projektu) | Brak |
| Włącz Auto-fix dla nowych pull requestów (otwartych lub przejętych z ADE) | Wyłączone |
| Powiadom mnie o tym, co zrobił Auto-fix | Gdy na nią nie patrzę |
| Powiadom mnie, gdy Auto-fix zacznie turę | Nigdy |

Przełącznik jest przechowywany z sesją: gdy ADE otworzy się ponownie, Auto-fix wznawia działanie
tam, gdzie był. Samo okno IDE niczego nie obserwuje.

### Podgląd

Własna karta przeglądarki sesji, na żywo. Editora steruje zainstalowanym Chrome, Edge,
Chromium, Brave lub Vivaldi, bez interfejsu i na własnym profilu, więc ciasteczka i loginy twojej
przeglądarki nigdy nie są używane. Wpisz adres w wierszu na
górze: pełny adres, host, `host:port` albo sam port (`5173` otwiera
`http://localhost:5173`). Dopóki sesja nie ma strony, jej działające aplikacje są
proponowane jako przyciski. Potem klikaj, przewijaj i pisz na stronie jak w przeglądarce.
Wstecz, Dalej i Odśwież są obok adresu, **Otwórz w swojej przeglądarce** za
nim (**Podgląd: Otwórz w swojej przeglądarce**), a lista rozmiarów układa stronę w
rozmiarze panelu (Dopasuj) albo telefonu, tabletu lub komputera. Ta sama lista
ustawia schemat kolorów strony: **Jasny** lub **Ciemny** pokazuje stronę tak, jak wygląda
w systemie z tym schematem (CSS `prefers-color-scheme`), a **Systemowy** — tak jak
twój system; **Podgląd: Jasny schemat kolorów**, **Ciemny** i **Systemowy** robią to
z palety poleceń. Schemat należy do karty i jest zachowywany, dopóki karta istnieje.
Shift+Esc przenosi ze strony do adresu. Nic się nie uruchamia, dopóki nie otworzysz
adresu, a ukryty panel nie rysuje klatek. Link `localhost` w sesji otwiera się
też tutaj; inne linki otwierają się w twojej własnej przeglądarce.

**Otwórz w osobnym oknie** (ostatni przycisk wiersza adresu) przenosi stronę do
osobnego okna, które możesz powiększyć dowolnie i które nadal pokazuje
stronę, gdy panel jest ukryty. Panel mówi, dokąd przeszła strona; **Przywróć**
albo zamknięcie tamtego okna przenosi ją z powrotem.

Agent sesji może używać tej samej karty przez narzędzia przeglądarki Editory: otworzyć
stronę uruchomionej przez siebie aplikacji, przeczytać ją, klikać, pisać, naciskać klawisze, zrobić zrzut ekranu
oraz czytać konsolę i ruch sieciowy strony. Gdy to robi, panel mówi **Agent
używa tej strony**; **Zatrzymaj** odbiera mu stronę. Agent nigdy nie pisze w
polu hasła.

Agent otwiera bez pytania własne strony tego komputera (`localhost`),
aplikacje działające z folderu sesji, pliki w folderze sesji i strony, które
otworzyłeś w panelu. O każdą inną stronę najpierw pyta, raz na stronę i sesję,
w doku nad polem wiadomości: **Zezwól raz** pozwala otworzyć tę jedną stronę, **Zezwól
w tej sesji** — dowolną stronę witryny do końca sesji, a **Odmów** w ogóle nie pozwala
wczytać witryny w tej sesji; agent dostaje polecenie, by nie pytać ponownie.
Wpisanie odrzuconej witryny samodzielnie w wierszu adresu znów na nią pozwala. Strony przeglądarki
(`chrome://`), pliki spoza folderu i inne rodzaje adresów nigdy się nie otwierają.

Pod stroną pasek **Konsola** wyświetla błędy i nieudane
żądania strony: wyjątki, których strona nie przechwyciła, wiersze `console.error` oraz żądania,
które nie dostały odpowiedzi albo dostały stan błędu. Domyślnie jest zwinięty; jego nagłówek
je liczy (*Błędy: 1 · Nieudane żądania: 2*), podobnie jak czerwona liczba na
przycisku Podgląd na pasku, nawet gdy panel jest ukryty. **Wyczyść** opróżnia listę
do następnego problemu strony; nowa strona zaczyna ją od nowa. **Podgląd: Pokaż lub
ukryj konsolę** w palecie poleceń zwija ją i rozwija. Aby skopiować wiersze,
zaznacz je i naciśnij `Ctrl+C` (`⌘C` w macOS) albo kliknij prawym przyciskiem i wybierz
**Kopiuj wiersze konsoli**. Enter albo podwójne kliknięcie błędu otwiera jego plik w
jego wierszu w IDE, gdy adres strony jest plikiem z folderu sesji
(`http://localhost:5173/src/app.js:42` to `src/app.js`, wiersz 42); kod w paczce
otwiera się w wierszu paczki, bo mapy źródeł nie są odczytywane. Agent czyta
konsolę i ruch sieciowy tej samej strony, całe, nie tylko błędy, z tym, co
przyszło od jego ostatniego spojrzenia.

Konsola i ruch sieciowy są rejestrowane dopiero, gdy coś o nie poprosi:
panel pokazujący kartę albo pierwsze spojrzenie agenta. Każda karta przechowuje ostatnie 500
wierszy konsoli i 300 żądań. Nagłówki żądań docierają do agenta tylko wtedy, gdy o nie
poprosi, a nagłówki `Authorization`, `Cookie` i `Set-Cookie` nigdy nie są przechowywane.

### Historia

Każdy wysłany przez ciebie prompt i wszystko, co zrobiły sesje, na jednej liście. **Prompty**
wymienia twoje prompty, od najnowszego, z ich turą i czasem; **Artefakty** wymienia
pliki, które agent zmienił lub utworzył (z wierszami dodanymi i usuniętymi w trakcie
sesji), obrazy, które dołączyłeś albo które zrobiło narzędzie, plany zaproponowane przez
agenta i linki w jego odpowiedziach. **Ta sesja** pokazuje sesję z transkrypcji;
**Wszystkie sesje** pokazuje każdą sesję, łącznie z zamkniętymi i zarchiwizowanymi, a każdy
wiersz podaje swoją sesję. Pisz w filtrze, aby zawęzić listę.

![Panel Historia obok zakończonej sesji: karta Prompty w widoku Wszystkie sesje wymienia dwa prompty, każdy z turą, czasem i sesją](/screenshots/docs/ade-history.png "Każdy prompt każdej sesji, od najnowszego.")

W widoku **Ta sesja** wybranie promptu przewija do niego transkrypcję, więc ↑ i
↓ na liście prowadzą przez sesję od promptu do promptu. Artefakt prowadzi do
promptu tury, z której pochodzi. W widoku **Wszystkie sesje** Enter albo dwukrotne kliknięcie
pokazuje sesję wiersza przy tym prompcie. Enter na artefakcie go otwiera: plik
w IDE, obraz w przeglądarce obrazów, link w twojej przeglądarce. Menu
wiersza ma też **Użyj jako szkicu**, które wstawia prompt z powrotem do pola wiadomości,
żebyś mógł go zmienić i wysłać, oraz **Kopiuj**. Lista nadąża, gdy sesja pracuje.

W samej transkrypcji `Ctrl+Shift+↑` i `Ctrl+Shift+↓` (`⌘↑` i `⌘↓` na
Macu) przeskakują do poprzedniego i następnego promptu, jak w terminalu; **Poprzedni
prompt** i **Następny prompt** są w **Sesja → Przejdź do** i w palecie poleceń.

### Git

Repozytorium, w którym pracuje sesja (jej worktree, a w przeciwnym razie jej
projekt), tylko do odczytu. Na górze: gałąź (*Na gałęzi feature/login* albo
*Odłączony HEAD na 1a2b3c4*), jak daleko jest od gałęzi, którą śledzi (*Do
wypchnięcia do origin/feature/login: 2 commity*, *Aktualna względem origin/main*,
*Nie śledzi gałęzi zdalnej: jeszcze nie wypchnięta*), trwający merge, rebase,
cherry-pick, revert lub bisect oraz to, co nie jest zatwierdzone (*W indeksie: 2 ·
Zmienione: 3 · Nieśledzone: 1*, najpierw konflikty). Gdy folder sesji leży głębiej
w repozytorium, panel podaje też główny folder repozytorium.

Pod spodem sekcja dla każdej części repozytorium, każda zwinięta lub rozwinięta tak,
jak ją zostawisz:

- **Niezatwierdzone**: każdy plik z jego stanem jako literą (M, A, D, R, ? dla
  nieśledzonego, U dla konfliktu, najpierw konflikty) i słowami.
- **Ostatnie commity**: ostatnie 20, każdy z krótkim hashem, autorem i datą.
- **Gałęzie**: gałęzie lokalne, bieżąca pierwsza i oznaczona ●, każda z tym, jak
  daleko jest od swojej gałęzi zdalnej (↑ do wypchnięcia, ↓ do pobrania), albo *już
  nie istnieje*.
- **Repozytoria zdalne**, **Schowki**, **Drzewa robocze** (gdy repozytorium ma ich
  więcej niż jedno; to sesji jest oznaczone ●) i najnowsze **Tagi**.

Pusta sekcja jest pomijana. Enter lub dwukrotne kliknięcie otwiera plik w IDE,
a stronę repozytorium zdalnego (GitHub, GitLab, …) w przeglądarce; na commicie lub
gałęzi pokazuje Git Log w IDE. **Pokaż w IDE** robi to samo. Kopiuj (menu wiersza
albo Twój skrót kopiowania) kopiuje ścieżkę pliku, pełny hash commita, nazwę gałęzi
lub URL repozytorium zdalnego.

Panel czyta repozytorium ponownie, gdy kończy się tura agenta, gdy kończy się
polecenie lub edycja agenta, gdy wracasz do okna po użyciu Gita gdzie indziej, oraz
przyciskiem ↻ (**Panel Git: Wczytaj ponownie**). Aby zatwierdzić, wypchnąć lub
otworzyć pull request, użyj nagłówka sesji albo panelu PR.

## Lista skrótów klawiszowych

ADE używa twojej [mapy klawiszy](/docs/keymaps). Poniższe skróty pochodzą z mapy klawiszy CUA
(Ctrl staje się ⌘ na Macu) i z mapy klawiszy Emacs; mapy klawiszy IntelliJ IDEA, VS Code i
Sublime Text są zgodne z CUA, chyba że zaznaczono inaczej.

| Akcja | Polecenie | CUA | Mac | Emacs |
| --- | --- | --- | --- | --- |
| Otwórz ADE / Pokaż okno IDE | `window.openAde` | `Ctrl+Alt+A` | `⌥⌘A` | `C-x 5 a` |
| Nowa sesja | `agent.newSession` | `Ctrl+Shift+N` lub `Ctrl+Shift+U` (IntelliJ IDEA: `Ctrl+Alt+J`) | `⇧⌘U` | `C-S-n` lub `C-S-u` |
| Fokus na polu wiadomości | `agent.focusChat` | `Ctrl+Shift+J` | `⇧⌘J` | `C-S-j` |
| Pokaż lub ukryj pasek boczny | `agent.toggleChats` | `Ctrl+Shift+.` | `⇧⌘.` | `C-S-.` |
| Poprzednia / następna sesja | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Następny / poprzedni obszar | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Paleta poleceń | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Wszystkie klawisze na liście | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Następna sesja czekająca na ciebie | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Od pierwszej do dziewiątej sesji na liście | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
| Panel Diff, Plan, Terminal, Pliki, Uruchom, Problemy, PR, Podgląd, Historia, Git | `tool.adeDiff` … `tool.adeGit` | `Ctrl+Alt+1` … `9`, `0` | `⌥⌘1` … `9`, `0` | `C-M-1` … `9`, `0` |
| Zezwól raz | `agent.permission.allow` | `Ctrl+Alt+Y` | `⌥⌘Y` | `C-M-y` |
| Zezwól w tej sesji | `agent.permission.allowAlways` | `Ctrl+Alt+Shift+Y` | `⌥⇧⌘Y` | `C-M-S-y` |
| Odrzuć | `agent.permission.reject` | `Ctrl+Alt+X` | `⌥⌘X` | `C-M-x` |
| Oznacz jako przeczytaną lub nieprzeczytaną | `ade.toggleUnread` | `Ctrl+Alt+U` | `⌥⌘U` | `C-M-u` |
| Przypnij lub odepnij | `ade.togglePin` | `Ctrl+Alt+Shift+P` | `⌥⇧⌘P` | `C-M-S-p` |
| Archiwizuj | `ade.archiveSession` | `Ctrl+Alt+Shift+A` | `⌥⇧⌘A` | `C-M-S-a` |
| Otwórz lub zamknij widok dzielony | `ade.toggleSplit` | `Ctrl+Alt+\` | `⌥⌘\` | `C-M-\` |
| Wybierz tryb | `agent.selectMode` | `Ctrl+Alt+.` | `⌥⌘.` | `C-M-.` |
| Następny tryb | `ade.cycleMode` | `Ctrl+Alt+Shift+M` | `⌥⇧⌘M` | `C-M-S-m` |
| Wykonaj plan | `ade.plan.implement` | `Ctrl+Alt+Shift+I` | `⌥⇧⌘I` | `C-M-S-i` |
| Odrzuć plan | `ade.plan.reject` | `Ctrl+Alt+Shift+X` | `⌥⇧⌘X` | `C-M-S-x` |
| Znajdź w transkrypcji | `ade.transcript.find` | `Ctrl+F` | `⌘F` | `C-s` |
| Szukaj w sesjach | `ade.searchSessions` | `Ctrl+Shift+F` | `⇧⌘F` | `C-S-f` |

W mapie klawiszy Sublime Text w Linuksie i Windows poprzednia i następna sesja to
`Ctrl+Alt+Shift+[` i `]`. Paleta w mapie klawiszy IntelliJ IDEA to
`Ctrl+Shift+A`, a w VS Code otwiera się też klawiszem F1. W mapie klawiszy IntelliJ IDEA na
Macu `⌘1` … `⌘9` pozostają jej oknami narzędzi, więc sesje to `⌃1` … `⌃9`.

W ADE klawisz, który w edytorze przełącza komentarz (`Ctrl+/` albo `M-;`
w Emacs), zamiast tego wyświetla wszystkie klawisze okna: paletę poleceń, pokazującą
tylko polecenia, które mają klawisz. Klawisze Znajdź i Znajdź w plikach twojej mapy klawiszy
szukają w transkrypcji i w sesjach, z dowolnego miejsca okna.
Podpowiedzi chipów trybu i modelu w polu wiadomości oraz przycisku **Wyślij** podają ich
klawisze, a menu chipów otwierają się w górę, nad transkrypcją. Te klawisze nic nie robią w oknie IDE,
gdzie tego polecenia nie ma: klawisz trafia dalej, do tego, co ma fokus.
**Sesja → Zatrzymaj turę** nie ma własnego skrótu; Esc w polu wiadomości zatrzymuje turę.

Klawisze w liście lub polu z fokusem:

| Gdzie | Klawisze |
| --- | --- |
| Lista sesji | Enter otwiera, F2 zmienia nazwę, Delete (`⌘⌫` na Macu) archiwizuje (usuwa zarchiwizowaną sesję), ↑ ↓ pomijają nagłówki, pisanie trafia do filtra, a Backspace go edytuje, Shift+F10 albo klawisz Menu otwiera menu wiersza |
| Pole wiadomości | Enter wysyła (dodaje do kolejki, gdy trwa tura), Shift+Enter dodaje wiersz, Esc zatrzymuje (i wstrzymuje kolejkę), `@` wzmianki, `/` polecenia, ↑ ↓ wcześniejsze prompty |
| Panel Diff | K zachowuje, U cofa, Alt+↓ / Alt+↑ następny / poprzedni fragment, Enter otwiera w IDE |
| Transkrypcja | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter lub Space otwiera wywołanie narzędzia albo miniaturę obrazu; Alt+↑ / Alt+↓ przechodzą do poprzedniej / następnej karty, klawisz Menu otwiera jej menu, Esc ją puszcza; Ctrl+Shift+↑ / Ctrl+Shift+↓ (⌘↑ / ⌘↓) przeskakują do poprzedniego / następnego promptu; Ctrl+F (wyszukiwanie twojej mapy klawiszy) szuka w niej |
| Przeglądarka obrazów | Ctrl+C kopiuje obraz, Ctrl+S go zapisuje, Esc zamyka |
| Prośba zadokowana nad polem wiadomości | Enter w pustym polu wiadomości zezwala raz, tekst i Enter odrzuca z tym powodem; na doku ← → wybierają, Enter odpowiada, Esc odrzuca, ↑ ↓ przechodzą między oczekującymi prośbami |
| Okno dialogowe Nowa sesja | Space lub Enter przełącza **Własny worktree** |
| Panel Historia | ↑ ↓ przechodzą przez prompty (Ta sesja), Enter pokazuje prompt albo otwiera artefakt, ↓ w filtrze przechodzi do listy, Esc czyści filtr |

## Co wymaga okna IDE

ADE służy do uruchamiania i przeglądania agentów. Do tych rzeczy używaj okna IDE
(**Pokaż okno IDE**):

- **Samodzielna edycja plików.** Panele Pliki i Diff tylko czytają oraz
  zachowują lub cofają; każde **Otwórz w IDE** prowadzi do okna IDE.
- **Ustawienia**, łącznie z mapami klawiszy i prośbami zawsze dozwolonymi. **Widok →
  Ustawienia…** otwiera Ustawienia okna IDE na **Agent AI → Sesje ADE**.
  Gdy żadne okno IDE nie jest otwarte, od razu oferuje własne ustawienia ADE (**ADE:
  Zmień ustawienie…**: powiadomienia, automatyczne przechodzenie, niedopuszczanie do uśpienia, prefiks
  gałęzi nowego worktree i archiwizację po scaleniu), z
  linkiem, który otwiera okno IDE na pełnych Ustawieniach. Kilka innych jest też w
  palecie poleceń ADE, pod nazwami z IDE, więc działają bez otwartego okna
  IDE: **Widok: Przełącz serwer MCP** (narzędzia Editory dla
  agentów sesji; włączenie go najpierw zadaje pytanie o bezpieczeństwo), **Agent: Poproś
  agenta, by wolał narzędzia Editory** oraz **Motyw: Ustaw motyw aplikacji…**, **Motyw:
  Ustaw motyw edytora…** i **Motyw: Przeładuj motywy użytkownika**. Nowa sesja od razu stosuje
  przełącznik. Działająca sesja dostaje narzędzia albo preferencję, gdy jej
  agent uruchomi się ponownie; wyłączenie narzędzi odbiera je także działającym sesjom.
- **Narzędzia agenta dostępne tylko w oknie.** Sesja bez okna IDE na swoim folderze
  może czytać, wyszukiwać, edytować, używać Git, serwerów języka, historii lokalnej i komentarzy
  z przeglądu oraz uruchamiać testy, ale nie ma dostępu do debugowania, narzędzi Spring Boot,
  propozycji edycji ani pokazywania pliku. Otwórz folder w oknie IDE, aby dać
  agentowi te narzędzia.
- **Uruchomienia programów i wyniki testów dla folderu, który ma otwarte okno IDE.** Wyniki
  testów w panelu Uruchom i panel Problemy pokazują tylko to, co działa bez
  okna; sekcja Uruchomione panelu Uruchom wyświetla też uruchomienia samego okna.
- **Konfiguracje uruchamiania Javy, Spring Boot i języków kompilowanych** oraz każda
  konfiguracja na wdrożeniu, w terminalu albo z krokiem przed uruchomieniem
  działają w oknie IDE. **Uruchom** w panelu Uruchom sam uruchamia konfiguracje powłoki, Make, npm,
  Node.js i Pythona, a pozostałe uruchamia w oknie IDE na
  folderze, otwierając je, gdy żadnego nie ma.

Własne narzędzia Editory nie potrzebują okna IDE: gdy [serwer MCP](/docs/mcp) jest
włączony, agent sesji je dostaje (diagnostyka, definicje i odwołania, wyniki
testów, historia lokalna), a wyszukiwanie lub pytanie, które nie podaje pliku, dotyczy
folderu sesji.

## Czego jeszcze nie ma

ADE jest w wersji alfa. Pojawią się:

- fragmenty gałęzi zachowywane między sesjami.

## Rozwiązywanie problemów

**Nic się nie dzieje, gdy otwieram sesję lub coś do niej wysyłam.** Pasek stanu pokazuje *AI jest
wyłączona, więc żaden agent nie może działać*: naciśnij **Włącz AI** obok albo włącz
**Włącz AI** oraz przełącznik **Agent AI** w [Ustawienia → AI](/docs/ai#turning-it-on)
z okna IDE.

**Agent się nie uruchomił: folder nie jest zaufany.** Odrzuciłeś pytanie
o zaufanie. Otwórz sesję ponownie i zaufaj folderowi albo zrób to zgodnie ze stroną
[Zaufane foldery](/docs/trusted-folders).

**IDE mówi, że czat „Już działa gdzie indziej”.** ADE (albo inne
okno IDE) prowadzi ten czat, a Editora wysunęła je na wierzch zamiast uruchamiać
drugiego agenta. Używaj go tam albo najpierw go tam zatrzymaj.

**Wznowiona sesja nie pokazuje wcześniejszych tur.** Sesja została rozpoczęta, zanim
Editora zaczęła prowadzić dzienniki transkrypcji, a jej agent nie odsyła starej rozmowy
przy wznawianiu sesji. Nowe prompty nadal działają, a agent nadal ma swój
kontekst.

**Nie udało się utworzyć worktree.** Przeczytaj czerwony komunikat na pasku stanu lub w
**Widok → Dziennik komunikatów**: baza, która nie wskazuje żadnej gałęzi, repozytorium bez
commita albo nazwa gałęzi, która jest już używana. Popraw pole i zacznij ponownie albo
wybierz **Rozpocznij bez worktree**.

**Cofnij w panelu Diff nic nie zrobiło.** Plik zmienił się od chwili odczytania go przez panel.
Pasek stanu o tym informuje; obejrzyj fragment ponownie albo użyj **Diff: Odśwież**.

**Pokazane klawisze to klawisze Emacs.** Editora startuje z mapą klawiszy Emacs, dopóki
nie wybierzesz innej na ekranie powitalnym IDE lub w **Ustawienia → Mapy klawiszy**. Jeśli
ADE jest jedynym oknem, otwórz okno IDE (`C-x 5 a`), aby ją wybrać.

**Okno jest puste, dopóki nie kliknę (Windows).** Zaobserwowano to raz, gdy inne okno
zasłaniało ADE podczas jego uruchamiania. Kliknij okno; jeśli zdarzy się to ponownie,
[zgłoś to](/docs/troubleshooting).
