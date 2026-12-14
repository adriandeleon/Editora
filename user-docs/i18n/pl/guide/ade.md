---
title: ADE (sesje agentów)
description: "Drugie okno Editory zbudowane wokół sesji agentów — lista czatów ze wszystkich projektów, każdy we własnym worktree Git, z planem, diffem, terminalem, plikami, testami i problemami obok transkrypcji."
source: d716d48ffda0
---

**ADE** (agentic development environment, środowisko programistyczne dla agentów) to drugi
rodzaj okna Editory, stworzony do uruchamiania agentów kodujących. Okno IDE jest zbudowane
wokół twoich plików, a ADE wokół **sesji**: jednej listy czatów z agentami ze wszystkich
twoich projektów, transkrypcji otwartego czatu pośrodku i jednego panelu bocznego z tym, co
ten czat robi — jego planem, zmianami, terminalem w jego folderze, testami i
problemami.

Uruchamia tych samych agentów co panel [Agent AI](/docs/ai#ai-agent), w tej samej
Editorze, na tych samych czatach. Jest w wersji **alfa**: mówi o tym nagłówek, a elementy
wymienione w sekcji [Czego jeszcze nie ma](#not-there-yet) dopiero się pojawią.

## Kiedy go używać

| Używaj panelu Agent AI w oknie IDE, gdy… | Używaj ADE, gdy… |
| --- | --- |
| sam pracujesz nad kodem i prosisz agenta o pomoc na boku | agent wykonuje pracę, a ty obserwujesz, odpowiadasz i przeglądasz |
| wystarczy jeden czat naraz | kilka czatów działa jednocześnie, w jednym projekcie lub w kilku |
| chcesz od razu mieć edycje agenta w otwartych buforach | każdy czat ma pracować na własnej gałęzi, z dala od twoich plików |
| potrzebujesz w czacie debugera, narzędzi Spring lub propozycji edycji | głównie czytasz transkrypcje, odpowiadasz na prośby o zgodę i zachowujesz lub cofasz fragmenty |

Możesz używać obu. Czat rozpoczęty w jednym pojawia się w drugim, a otwarcie pliku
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
2. Zainstaluj agenta ACP i sprawdź jego polecenie w **Ustawienia → Agent AI**.
   Puste okno ADE wyświetla agentów znalezionych na tym komputerze.

Jeśli AI zostanie później wyłączona, otwarcie czatu lub wysłanie do niego promptu pokazuje *AI jest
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
przełącza między dwoma oknami. Pokazuje okno IDE na folderze otwartego
czatu (na jego worktree, jeśli go ma); gdy żaden czat nie jest otwarty — na
projekcie ADE, gdy [Projekty](/docs/workspace) są włączone, w przeciwnym razie ostatnio używane okno IDE,
a w ostateczności nowe. **Okno → Pokaż okno IDE z projektem** otwiera
zamiast worktree projekt czatu.

Worktree otwiera się w IDE jako projekt tymczasowy: nie jest dodawany do twojej
listy projektów i zostaje zapomniany, gdy jego okno IDE się zamknie. Jeśli miałeś
już projekt dla tego folderu, używany jest właśnie on i zostaje.

### Jak powiązane są oba okna

- **Jedna lista czatów.** Pasek boczny ADE i lista [Czaty](/docs/ai#chats) panelu IDE
  to ta sama lista. Czat dodany, przemianowany,
  zarchiwizowany lub usunięty w jednym od razu widać w drugim.
- **Jeden agent na czat.** Czat prowadzony przez okno IDE jest widoczny na żywo w ADE:
  oba pokazują tę samą transkrypcję, a prompt wpisany w którymkolwiek trafia do tego samego
  agenta. Ponowne otwarcie w IDE czatu, który prowadzi ADE, wysuwa ADE na wierzch
  na tym czacie zamiast uruchamiać drugiego agenta.
- **Pliki otwierają się w IDE.** Link do pliku w transkrypcji oraz **Otwórz w IDE**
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
  ADE, pyta tylko wtedy, gdy coś działa. Zamknięcie ADE, gdy czaty
  pracują, wymaga potwierdzenia (**Zamknij i zatrzymaj**), podobnie jak archiwizacja pracującej
  sesji (**Archiwizuj i zatrzymaj**); czaty zostają na liście.

ADE zapamiętuje swój rozmiar, położenie, szerokości kolumn i panel boczny, który zostawiłeś
otwarty.

## Okno

![Okno ADE: pasek boczny Sesje wyświetla pięć czatów w projektach Editora i web, jeden pracuje, jeden czeka na ciebie, a trzy są gotowe; transkrypcja pokazuje turę w toku, z wierszami narzędzi, odpowiedzią agenta i listą zadań przypiętą nad polem wiadomości; panel Plan po prawej pokazuje te same cztery zadania, z czego dwa gotowe](/screenshots/docs/ade-window.png "Pięć czatów w dwóch projektach. Otwarty pracuje we własnym worktree, z planem obok.")

- **Pasek boczny sesji** po lewej wyświetla twoje projekty IDE, każdy z jego
  czatami.
  **Okno → Pokaż lub ukryj listę czatów** (`Ctrl+Shift+.`) ukrywa go lub pokazuje.
- **Transkrypcja** pośrodku pokazuje otwarty czat, z
  [nagłówkiem sesji](#the-session-header) nad nią i polem wiadomości pod nią.
  Gdy otwarty jest [widok dzielony](#two-sessions-side-by-side), pokazuje dwa czaty
  obok siebie, każdy z własnym nagłówkiem.
- **Panel boczny** po prawej pokazuje jeden panel naraz, wybrany z
  paska przycisków przy prawej krawędzi okna.
- **Nagłówek** zawiera menu (Plik, Sesja, Widok, Okno), tytuł,
  plakietkę **Alfa** i **Pokaż okno IDE**. Na Macu menu są na
  systemowym pasku menu. Tytuł podaje otwarty czat i jego projekt
  (*hello — calc* albo *hello — Bez projektu*).
- **Pasek stanu** pokazuje komunikaty po lewej: na bursztynowo, gdy czat na ciebie
  czeka, i na czerwono przy błędzie. **Widok → Dziennik komunikatów** przechowuje je wszystkie.

**Widok → Paleta poleceń** (`Ctrl+Shift+P`, `⇧⌘P` na Macu, `M-x` w Emacs)
wyświetla polecenia ADE. `Alt+PgDn` i `Alt+PgUp` (`C-x o` i `C-x O` w
Emacs) przenoszą fokus między paskiem bocznym, transkrypcją i panelem bocznym.

## Sesje

Sesja to jeden czat z agentem: jego transkrypcja, jego agent i folder, w którym
pracuje.

### Rozpoczynanie sesji

Naciśnij **Nowa sesja** na pasku bocznym albo `Ctrl+Shift+N` (**Agent: Nowa
sesja**; `Ctrl+Alt+J` w mapie klawiszy IntelliJ IDEA, `⇧⌘U` na Macu).
Działa też `Ctrl+Shift+U`, z wyjątkiem pola tekstowego w Linuksie, gdzie metoda
wprowadzania używa go do wpisywania znaku Unicode. Okno dialogowe pyta o:

- **Folder projektu**: twoje projekty IDE według nazwy, w kolejności z paska bocznego, potem
  inne foldery używane przez twoje czaty, a na końcu **Brak** — prywatny, pusty folder,
  którego używa tylko ten czat. **Inny folder…** wybiera inny. Okno dialogowe otwiera się
  na projekcie wiersza, na którym jesteś na pasku bocznym, albo otwartego
  czatu.
- **Własny worktree**: czy czat dostaje własny worktree Git (zobacz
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
- **Pierwsze polecenie** (opcjonalne): wysyłane na starcie sesji.

![Okno dialogowe Nowa sesja: Folder projektu /home/ada/workspace/Editora, włączony Własny worktree z nazwą gałęzi readme-badges odgałęzioną od master, Agent Claude Code, pierwszy prompt oraz przyciski Anuluj i Zacznij](/screenshots/docs/ade-new-session.png "Nowy czat we własnym worktree, na agent/readme-badges.")

Naciśnij **Zacznij**. W folderze, któremu nie [zaufałeś](/docs/trusted-folders),
Editora najpierw prosi o zaufanie, tak jak IDE; jeśli odmówisz, nic się nie
uruchamia. Czat bez tytułu bierze go z pierwszego promptu.

### Pasek boczny

Pasek boczny pokazuje twoje projekty IDE, tę samą listę co przełącznik projektów
IDE, każdy z jego czatami. Od góry:

- **Czeka na ciebie**: każdy czat czekający na twoją odpowiedź, w folderze, któremu
  jeszcze nie zaufałeś, albo nieudany i jeszcze nieobejrzany, z dowolnego projektu, każdy z nazwą
  swojego projektu. Ta sekcja jest zawsze otwarta, więc zwinięty projekt nigdy nie ukrywa czatu, który
  cię potrzebuje. Gdy otworzysz nieudany czat, wraca on pod swój
  projekt ze swoim ⊗. Projekty na zdalnym hoście nie są wyświetlane: ADE uruchamia
  swoje czaty na tym komputerze.
- **Twoje używane projekty**: te z czatami albo z otwartym oknem IDE;
  ostatnio używany jest pierwszy. Nagłówek projektu pokazuje jego nazwę, liczbę czatów
  i **+**, który rozpoczyna w nim nową sesję.
- **Wszystkie projekty (N)**: twoje pozostałe projekty IDE, zwinięte, dopóki ich nie rozwiniesz.
- **Inne foldery**: czaty w folderze, który nie jest projektem IDE. **Dodaj jako
  projekt** w nagłówku folderu dodaje go do projektów IDE; Editora nigdy
  nie robi tego sama. Projekt usunięty w IDE zachowuje swoje czaty; przenoszą się
  tutaj.
- **Bez projektu**: czaty w prywatnym folderze.

Zwiń nagłówek jego strzałką, podwójnym kliknięciem albo klawiszami `Left` i `Right`; Editora
zapamiętuje, co zwijasz. Kliknij nagłówek prawym przyciskiem, aby wybrać **Nowa sesja tutaj**,
**Otwórz w IDE**, **Dodaj jako projekt** i **Zwiń**. Zacznij pisać na liście,
aby ją filtrować: filtr dopasowuje tytuły czatów, foldery, gałęzie i nazwy projektów
i podczas pisania rozwija każdy nagłówek.

**Okno → Otwórz ADE** w oknie IDE otwiera ADE na projekcie tego okna,
z zaznaczonym najnowszym czatem. Lista czatów IDE podaje, ile czatów
projektu ma ADE (**W ADE: 2**); kliknij ją, aby zrobić to samo.

W grupie najpierw są przypięte czaty, potem najnowsze. Każdy wiersz pokazuje tytuł czatu,
drugi wiersz z oznaczeniem **Przypięta**, gałęzią, czasem od ostatniego użycia i agentem,
a na prawym końcu pull request czatu i jego stan. Pogrubiony tytuł oznacza,
że wydarzyło się coś, czego nie widziałeś.

Ikona przed prawą krawędzią to pull request czatu; jej kształt i kolor zależą
od jego stanu. Najedź na nią, aby przeczytać *PR #12 · otwarty · testy zaliczone*; kliknij ją, aby pokazać
panel PR dla tego czatu. Czat bez pull requesta nie pokazuje żadnej ikony.

| Ikona | Pull request |
| --- | --- |
| Strzałka wracająca do bazy (zielona) | Otwarty |
| Kropki tam, gdzie będzie linia (szare) | Szkic |
| Linia zakręcająca do bazy (fioletowa) | Scalony |
| Krzyżyk (czerwony) | Zamknięty |
| Przerywany kontur (szary) | Jeszcze nieodczytany w tym oknie: pokaż czat raz, aby go odczytać |
| Odznaka z ptaszkiem na ikonie | Gotowa do scalenia: zakończona, a jej gałąź worktree ma commity, których nie ma jej gałąź bazowa (gdy nie ma jeszcze pull requesta, odznakę nosi ikona gałęzi) |

ADE odczytuje tylko pull request pokazanego czatu, więc ikona czatu odpowiada temu, co
forge zwrócił, gdy ostatnio oglądałeś ten czat w tym oknie. Czat ma jeden pull
request, więc za ikoną nie ma licznika.

Kropka na prawym końcu mówi, co robi czat:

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
Shift+F10 otwierają to samo menu z klawiatury). Gdy czat zaczyna na
ciebie czekać, pasek stanu pokazuje *„tytuł” czeka na ciebie*.

**Sesja: Przejdź do następnej, która na ciebie czeka** (`Ctrl+Alt+W`) pokazuje następny czat,
który czeka na twoją odpowiedź, po zaznaczonym. Gdy odpowiesz na prośbę czatu,
a on o nic więcej nie pyta, następny czekający na ciebie czat sam
wysuwa się na wierzch; wyłącz to w **Ustawienia → Agent AI → Sesje ADE**. `Ctrl+1` do
`Ctrl+9` pokazują od pierwszego do dziewiątego czatu na liście w kolejności wyświetlania.

### Powiadomienia

ADE wyświetla powiadomienie na pulpicie, gdy prowadzony przez nie czat na ciebie czeka,
kończy turę albo kończy się niepowodzeniem. W **Ustawienia → Agent AI → Sesje ADE** każde z
tych trzech ma własny wybór: **Nigdy**, **Gdy na nią nie patrzę** (domyślnie:
okno ADE nie jest na wierzchu albo pokazuje inny czat; czat po
dowolnej stronie widoku dzielonego liczy się jako pokazany) lub **Zawsze**.
Czat prowadzony przez okno IDE powiadamia z tego okna, tak jak zawsze robił
panel Agent AI.

**Filtruj sesje** na górze dopasowuje tytuły, foldery i gałęzie. Wpisanie
litery na liście przenosi do filtra. **Pokaż zarchiwizowane** przełącza listę na
zarchiwizowane czaty.

### Otwieranie i wznawianie

Zaznaczenie czatu pokazuje jego transkrypcję, ale nigdy nie uruchamia jego agenta. Czat, którego
agent tu nie działa, jest pokazywany tylko do odczytu z dziennika transkrypcji, pod
wierszem z jego tytułem i przyciskiem **Otwórz**. **Otwórz** (albo Enter) go wznawia,
czyli ponownie uruchamia proces agenta; to samo robi wysłanie do niego promptu z
pola wiadomości pod nim, a prompt zostaje wysłany, gdy agent wróci. Wznowiony
czat zaczyna od tego, co pokazywał jego dziennik. Agent, który przy wznawianiu odsyła starą
rozmowę, pokazuje zamiast tego ją.

Każdy czat rozpoczęty w ADE zapisuje to, co pokazuje jego transkrypcja, w dzienniku w twoim
folderze Editory, `sessions/<id>.jsonl`, czytelnym tylko dla ciebie. Klucze API,
zmienne środowiskowe o nazwach wskazujących na sekrety i znane formaty tokenów są ukrywane,
zanim cokolwiek zostanie zapisane. Usunięcie czatu usuwa jego dziennik. Czat sprzed
czasów, gdy Editora prowadziła dzienniki, pokazuje tylko swój tytuł i **Otwórz**.

### Wyszukiwanie w czatach

**Znajdź w transkrypcji** (`Ctrl+F` w transkrypcji, klawisz wyszukiwania twojej mapy klawiszy albo
**Sesja → Plan i tura → Znajdź w transkrypcji…**)
otwiera pasek wyszukiwania nad pokazaną transkrypcją, także zamkniętego czatu: Enter i
Shift+Enter przechodzą przez dopasowania, a wpis, który zawiera dopasowanie, jest
przewijany do widoku i oznaczany.

**Szukaj w sesjach** (**Sesja → Szukaj w sesjach…**) prosi o słowa i znajduje je w
dzienniku każdego czatu, także zarchiwizowanych, bez uruchamiania agenta. Znalezione
miejsca są wyświetlane z ich czatem i otaczającymi słowami; wybranie
jednego pokazuje ten czat z paskiem wyszukiwania otwartym na tych słowach.

**Agent: Następny czat** i **Agent: Poprzedni czat** (`Ctrl+Shift+]` i
`Ctrl+Shift+[`) przechodzą po liście.

Gdy którykolwiek czat pracuje, Editora nie pozwala komputerowi przejść w stan uśpienia, więc
długa tura nie zostaje przerwana.

### Bezczynne sesje

Agent czatu to program działający na twoim komputerze, a kilka takich programów zużywa
dużo pamięci. Dlatego gdy nikt nie używał czatu przez dziesięć minut — nie trwa tura,
nie czeka karta zgody, plan ani podagent i czat nie jest na ekranie — Editora zatrzymuje
jego agenta. Czat zachowuje transkrypcję i miejsce na pasku bocznym, a jego
stan się nie zmienia: bezczynny czat to nie czat nieudany. Transkrypcja informuje,
że agent został zatrzymany.

Otwarcie czatu (**Otwórz** albo Enter na liście) lub wysłanie do niego promptu
go wznawia. Podczas wznawiania nazwa agenta pod polem wiadomości pokazuje
*wznawianie…*, podobnie jak pasek stanu; wysłany prompt zostaje wysłany, gdy
agent wróci.

Editora utrzymuje też co najwyżej sześciu agentów działających jednocześnie w oknie ADE. Gdy
uruchamia się kolejny, swojego agenta jako pierwszy oddaje czat używany najdawniej,
który jest bezczynny i nie jest na ekranie. Czat, który pracuje albo czeka na ciebie, nigdy nie jest
zatrzymywany, więc gdy są zajęte, może działać więcej niż sześć. Agent Editory działa
wewnątrz Editory i nie jest liczony.

### Dwie sesje obok siebie

**Sesja: Przełącz widok dzielony** otwiera drugą stronę w środkowej kolumnie,
obok otwartego czatu. Każda strona ma własną transkrypcję, własne okienko
na końcu i własne pole wiadomości, więc możesz obserwować pracę jednego agenta, odpowiadając
drugiemu.

- Jedna strona jest aktywna: pasek nad nią pokazuje wypełnioną kropkę, napis
  *(aktywna)* i ma grubszą górną krawędź. Pasek drugiej strony pokazuje pustą
  kropkę.
- Kliknięcie w stronę albo przeniesienie do niej klawiatury czyni ją aktywną.
- Zaznaczenie czatu na pasku bocznym pokazuje go po aktywnej stronie, a panel
  boczny podąża za czatem aktywnej strony.
- Czat jest pokazywany tylko po jednej stronie: wybranie czatu, który pokazuje druga strona,
  przenosi tam fokus.
- `Alt+PgDn` i `Alt+PgUp` (`C-x o` i `C-x O` w Emacs) odwiedzają obie strony.
- Ponowne **Sesja: Przełącz widok dzielony** zamyka stronę, która nie jest aktywna.

Każda strona zachowuje miejsce na swoją transkrypcję i całe pole wiadomości, łącznie z przyciskiem Wyślij oraz
chipami modelu i trybu: otwarcie podziału zwęża panel boczny, a
gdy to nie wystarcza (jak przy domyślnym rozmiarze okna), ukrywa go i informuje
o tym. Jego przycisk na pasku pokazuje go ponownie. Zamknięcie podziału oddaje panelowi jego
szerokość.

ADE zapamiętuje podział, czaty po każdej stronie i położenie separatora,
i otwiera się z nimi następnym razem. Gdy podział jest zamknięty, otwiera się z
czatem, który miałeś otwarty.

### Zmiana nazwy, przypinanie, archiwizowanie, usuwanie

Kliknij czat prawym przyciskiem albo użyj menu **Sesja**, które działa na czacie zaznaczonym
na liście:

| Akcja | Polecenie | Na liście |
| --- | --- | --- |
| Zmiana nazwy | **Sesja: Zmień nazwę…** | F2 |
| Przypięcie lub odpięcie | **Sesja: Przypnij lub odepnij** | |
| Oznaczenie jako przeczytany albo nieprzeczytany, aby do niego wrócić | **Sesja: Oznacz jako przeczytaną lub nieprzeczytaną** | |
| Archiwizacja: agent się zatrzymuje, a czat znika z listy | **Sesja: Archiwizuj** | Delete lub Backspace |
| Przywrócenie zarchiwizowanego czatu | **Sesja: Archiwizuj** albo **Przywróć** w jego menu | |
| Usunięcie z listy, po pytaniu | **Sesja: Usuń…** | Delete lub Backspace na zarchiwizowanym czacie |

Archiwizacja oferuje **Cofnij** na pasku stanu. Usunięcia nie można cofnąć; własne
pliki sesji agenta zostają tam, gdzie agent je przechowuje. Jeśli czat ma
worktree, archiwizacja lub usunięcie pyta też o worktree (zobacz
[Usuwanie worktree](#removing-a-worktree)).

## Worktree

W projekcie w repozytorium Git nowa sesja domyślnie pracuje we **własnym worktree
Git**: osobnym checkoucie repozytorium, na nowej gałęzi,
dzięki czemu zmiany agenta trzymają się z dala od twojej kopii roboczej i od innych czatów.

W oknie dialogowym Nowa sesja:

- **Własny worktree** to przełącznik. Pierwsza sesja projektu ma go włączonego; potem
  zaczyna tak, jak zostawiła go ostatnia sesja projektu.
- **Nazwa gałęzi** następuje po stałym prefiksie `agent/`. Zostaw ją pustą, a
  gałąź zostanie nazwana na podstawie pierwszego promptu (`agent/fix-login`, a potem
  `agent/fix-login-2`, jeśli ta jest zajęta). Wpisana nazwa, którą ma już jakaś gałąź,
  jest odrzucana.
- **Gałąź bazowa** (po **z**) to miejsce, od którego gałąź się zaczyna. Puste pole oznacza
  gałąź przełączoną w twoim projekcie; możesz wpisać inną gałąź albo commit.

Folder worktree jest tworzony **obok repozytorium**, z nazwą
`<repository>-agent-<name>`, w tym samym miejscu, którego używają
[czaty w worktree](/docs/ai#chats-in-worktrees-of-their-own) w IDE. Czat jest
wyświetlany pod swoim projektem, a jego wiersz pokazuje gałąź. Worktree jest
zaufany, gdy zaufany jest projekt.

Worktree zaczyna się od ostatniego commita. Jeśli twój projekt ma niezatwierdzone
zmiany, pierwszy wiersz czatu podaje, ilu z nich worktree nie ma i gdzie one
zostają.

Jeśli worktree nie da się utworzyć (baza nie jest gałęzią ani commitem,
repozytorium nie ma jeszcze commita, nazwa jest zajęta albo Git zawodzi), pasek stanu
podaje przyczynę na czerwono i nic się nie uruchamia, dopóki nie wybierzesz **Rozpocznij bez
worktree**, co uruchamia ten sam czat w folderze projektu.

Wyłącz **Własny worktree**, aby agent pracował bezpośrednio w folderze projektu.

### Usuwanie worktree

Gdy archiwizujesz lub usuwasz czat, który ma worktree, Editora sprawdza, co
worktree zawiera, i pyta. **Anuluj** jest zawsze domyślne.

- **Nic do stracenia** (brak niezatwierdzonych zmian, brak commitów tylko na jego gałęzi):
  **Usuń worktree** usuwa folder i jego gałąź.
- **Zawiera pracę**: pytanie podaje folder i gałąź oraz mówi, co by
  zniknęło — niezatwierdzone zmiany, commity, których nie ma żadne zdalne repozytorium, albo jedno i drugie. **Skasuj
  worktree** usuwa folder, a wraz z nim niezatwierdzone zmiany. Gałąź
  z własnymi commitami jest zawsze zachowywana.

W obu przypadkach pytanie podaje też ignorowane pliki worktree (takie jak
`.env`), bo znikają razem z folderem.

Odpowiedz „nie”, a worktree zostanie. Cofnięcie archiwizacji przywraca czat i
zachowuje worktree, jeśli cofniesz przed odpowiedzią; worktree usunięty do tego czasu
pozostaje usunięty. Zanim worktree zniknie, Editora zachowuje jego stan, a ponowne otwarcie
czatu odtwarza z niego worktree. Jeśli jego gałąź w międzyczasie poszła
dalej, worktree wraca tam, gdzie był, na odłączonym HEAD, a
pasek stanu proponuje przełączenie na gałąź.

Gdy folder projektu nie jest jeszcze zaufany, pierwszy czat w worktree pyta
raz, czy zaufać projektowi i jego worktree agentów; worktree tworzone
później o nic nie pytają.

### Nagłówek sesji

Wiersz nad transkrypcją mówi, gdzie czat pracuje:

- **W worktree**: projekt, gałąź bazowa → gałąź worktree oraz
  **+N −M**, wiersze dodane i usunięte względem bazy, łącznie z niezatwierdzonymi zmianami.
  Liczby podążają za edycjami agenta, chwilę po tym, jak się ustabilizują.
- **W folderze projektu**: projekt i jego gałąź.

Kliknij gałąź, aby otworzyć ten folder w oknie IDE. **Przejrzyj** pokazuje
zmiany czatu w [panelu Diff](#diff). Menu **Gałąź** zawiera drogi
powrotu i przekazanie, opisane niżej. Gdy czat ma pull request, jego
[baner](#pr) znajduje się tuż pod tym wierszem.

Po spłaszczeniu (squash) lub cherry-picku liczby obejmują tylko to, co zmieniło się od tego czasu:
spłaszczona praca jest już w bazie. Polecenie, które nie może teraz zadziałać, jest
wyszarzone w menu i palecie, a jego podpowiedź mówi dlaczego. Gdy wiersz
jest wąski, jak w widoku dzielonym, gałąź i menu **Gałąź** zostają; reszta
robi miejsce, a **Przejrzyj** przechodzi do menu.

### Odzyskiwanie pracy

W czacie w worktree menu **Gałąź** (oraz polecenia menu **Sesja** o tych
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
pytanie o tym mówi, a **Wypchnij gałąź…** je wymienia. Żadne z nich nie działa,
gdy trwa tura agenta, a jeśli worktree zmieni się, gdy pytanie jest
wyświetlone, nic nie zostaje zastosowane: obejrzyj go ponownie i uruchom polecenie jeszcze raz.

Nic nigdy nie zostaje scalone w połowie. Jeśli scalenie lub commit spowodowałyby konflikt albo
folder, w którym przełączona jest baza, ma niezatwierdzone zmiany w tych samych
plikach, Editora podaje przyczynę i niczego nie zmienia: najpierw scal bazę z gałęzią
(albo poproś o to agenta) albo zatwierdź tamte zmiany na miejscu.

Po scaleniu nagłówek pokazuje **Scalono z** i bazę, a pasek stanu
proponuje **Zarchiwizuj i usuń worktree…**.

### Przekazywanie

Czat może przechodzić między folderem projektu a worktree, w obie strony, i kontynuować
tam tę samą rozmowę:

- **Przekaż do worktree…**, w czacie w folderze projektu, tworzy
  worktree i zabiera do niego niezatwierdzone zmiany projektu. Folder projektu
  zostaje czysty.
- **Przekaż do folderu projektu…**, w czacie w worktree, przenosi
  commity i zmiany worktree z powrotem do folderu projektu jako niezatwierdzone
  zmiany, do przejrzenia i zatwierdzenia przez ciebie. Folder projektu musi być czysty, a
  zmiany nie mogą być z nim w konflikcie; w przeciwnym razie nic się nie przenosi, a
  pasek stanu podaje przyczynę. Worktree zostaje, dopóki go nie usuniesz.

Czat przenosi się tylko między turami i tylko wtedy, gdy żadne okno IDE nie ma niezapisanych plików
w folderze, który opuszcza. Czat z agentem innym niż Agent Editory może
się przenieść tylko przed pierwszym promptem: takie agenty trzymają swoją sesję w folderze,
w którym zaczęły.

## Pole wiadomości

Pole promptu pod transkrypcją:

| Klawisz | Działanie |
| --- | --- |
| Enter | Wysyła prompt (**Wyślij**); gdy trwa tura, dodaje go do kolejki |
| Shift+Enter | Nowy wiersz |
| Esc | Zatrzymuje trwającą turę (**Zatrzymaj**) |
| `@` | Wzmianka o pliku, symbolu lub zmianach Git |
| `/` | Własne polecenia agenta |
| ↑ / ↓ | Twoje wcześniejsze prompty w tym czacie (w pustym polu) |

`Ctrl+Shift+J` (**Agent: Przejdź do czatu**) przenosi fokus do pola wiadomości z
dowolnego miejsca okna. Gdy czat działa w oknie IDE, pole wiadomości o tym
informuje, a to, co wyślesz, trafia do agenta tego okna.

Gdy wiersz pod polem promptu jest krótki, na przykład przy otwartym panelu bocznym
albo po stronie widoku dzielonego, **📎 Dołącz pliki** pokazuje tylko spinacz. Gdy miejsca
jest jeszcze mniej, nazwa agenta jest ukryta; wiersz czatu na pasku bocznym
nadal podaje jego agenta. Selektory modelu i trybu oraz **Wyślij** pozostają w całości.

### Wzmianki, załączniki i polecenia

Tak jak w panelu agenta IDE:

- Wpisz `@`, aby wspomnieć jeden z plików lub symboli folderu czatu albo jego zmiany
  Git; agent dostaje to, o czym wspominasz, razem z promptem. Pierwsze `@` w
  folderze go odczytuje, więc w dużym folderze chwilę to trwa.
- Kliknij 📎, wklej pliki lub obraz albo upuść pliki na pole, aby je dołączyć.
  Każdy pokazuje się jako chip nad polem; × albo Backspace w pustym polu go
  usuwa. Prompt w transkrypcji mówi, co zostało do niego dołączone.
- Wpisz `/`, aby użyć własnych poleceń agenta (na przykład `/compact` w Claude Code).
- ↑ w pustym polu przywraca twoje wcześniejsze prompty w tym czacie.

### Kolejka

Wyślij, gdy agent pracuje, a prompt czeka w kolejce nad polem; zostaje
wysłany po zakończeniu tury, po jednym, w kolejności. Każdy prompt w kolejce ma
**Wyślij teraz** (zatrzymuje turę i wysyła najpierw ten), **Edytuj** (z powrotem do
pola) i **Usuń**. Jeśli agent się zatrzymał, kolejka czeka na ciebie: **Wyślij
teraz** wkłada prompt z powrotem do pola i ponownie uruchamia agenta, a Enter
go wysyła.

### Kontekst i zużycie

Obok **Wyślij** wskaźnik pokazuje, jaką część okna kontekstu agenta zużywa czat:
na bursztynowo od 80 % i na czerwono od 95 %; jego podpowiedź podaje tokeny i koszt
sesji, jeśli agent go podaje.

### Tryb i model

Obok **Wyślij** dwa chipy pokazują **model** i **tryb** sesji. Tryb
określa, jak daleko agent może się posunąć bez pytania: w Claude Code **Pytaj** pyta
przed każdą zmianą i poleceniem, **Edycja** zmienia pliki bez pytania,
**Plan** tylko patrzy i planuje, a **Auto** sam decyduje o każdej zgodzie.
Inni agenci wyświetlają własne tryby i modele. Kliknij chip albo przejdź do niego klawiszem Tab i
naciśnij Space, aby wybrać inny; chip podąża za agentem, gdy ten sam się przełączy
(na przykład po zatwierdzeniu planu).

- **Wybierz tryb** (`Ctrl+Alt+.`, `⌥⌘.` na Macu) i **Wybierz model** otwierają te
  same opcje w liście wyboru; **Następny tryb** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) przechodzi do
  następnego trybu, tak jak Shift+Tab w Claude Code. Znajdują się w **Sesja → Tryb
  i model**. Samo Shift+Tab nadal przenosi fokus wstecz.
- Tryb, który pomija prośby o zgodę (Auto, bypass), jest bursztynowy z ⚠:
  agent działa bez pytania cię.
- Gdy agent oferuje poziom rozumowania, wybiera go trzeci chip, **wysiłek**.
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
wznawia to.

Kod w transkrypcji ma kolory składni motywu twojego edytora: wiersze pokazywane przez kartę
Write lub Edit (w języku pliku, także usunięte wiersze, każdy nadal
oznaczony `+` lub `-`), blok kodu w odpowiedzi (według tagu języka; bez
tagu tylko wtedy, gdy to wyraźnie JSON, XML lub HTML) oraz wyjście narzędzia, gdy jest to
JSON, XML lub HTML. Wszystko inne pozostaje zwykłym tekstem, podobnie jak bardzo długi blok,
dopóki nie jest kompletny.

Gdy trwa tura, bieżąca lista zadań agenta jest przypięta nad transkrypcją
(*Zadania · 2 z 4*) i zwija się do jednego wiersza po zakończeniu tury.

Gdy agent ma plan do zatwierdzenia, transkrypcja pokazuje go na jednej
**karcie planu**: sam plan (pierwsze 20 wierszy, z **Pokaż cały
plan** dla dłuższego), a potem **Wykonaj**, **Tylko zatwierdź**, **Odrzuć**
i **Otwórz plan**. Agent, który pyta własnymi słowami, jak Claude Code,
ma te odpowiedzi pod **Więcej**. Plan napisany w trybie planu to odpowiedź
tuż nad kartą. Gdy odpowiesz, przyciski znikają, a karta mówi, co
stało się z planem (*agent go realizuje*, *następny prompt rozpocznie
pracę*, *Plan odrzucony*); plan zostaje, by można go przeczytać ponownie. Plan czeka, aż
odpowiesz, nawet gdy oglądasz inny czat, a agent w tym czasie nie jest
zatrzymywany. Wybranie innego trybu w polu wiadomości też liczy się jako odpowiedź. Każda tura, która zmieniła pliki, kończy się podsumowaniem: **Zachowaj
wszystko** oznacza każdy plik jako przejrzany, **Przejrzyj** otwiera panel [Diff](#diff) na
tej turze, **Cofnij** przywraca pliki tury (po pytaniu, z wymienieniem późniejszych
tur, które zmieniły te same pliki: otwarty plik dostaje jedną edycję do cofnięcia, a
zamknięty plik jest zapisywany na dysk, przy czym najpierw zachowywana jest jego kopia w historii lokalnej), a
**Zapisz wszystko** zapisuje pliki otwarte w oknie IDE
z niezapisanymi zmianami.

### Przewijanie do promptu

Wskaż jeden ze swoich promptów w transkrypcji i naciśnij jego przycisk **↶** albo
kliknij go prawym przyciskiem i wybierz **Przewiń do tego miejsca…**, aby cofnąć to, co agent zrobił od
tego promptu. Z klawiatury naciśnij klawisz Menu albo Shift+F10 w
transkrypcji: otwiera to menu dla najnowszego promptu na ekranie albo dla karty,
do której przeszedłeś przez `Alt+↑` i `Alt+↓`. **Sesja ▸ Przewiń do tego miejsca…** robi to samo dla dowolnego
promptu: wyświetla prompty, które nadal możesz przewinąć, od najnowszego, abyś
wybrał jeden.

- Pliki zmienione przez turę tego promptu i każdą późniejszą turę wracają do stanu,
  w jakim były przed tą turą. Pliki, których agent nie zmienił, nie są ruszane.
- Najpierw pytanie wymienia każdy plik, nazwany względem folderu czatu, i to, co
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

Agent nie zapomina tych tur: agenci nie mają sposobu, by je cofnąć.
Twój następny prompt mówi mu, które pliki zostały przywrócone, a ta notatka pokazuje się pod
promptem. Gdy trwa tura, przewijanie czeka: najpierw zatrzymaj turę albo pozwól jej się
skończyć.

### Przyciski podsumowania

Gdy tura się kończy, transkrypcję zamyka karta podsumowania: czy tura
się zakończyła, jej zadania i zmienione przez nią pliki. Gdy tura zmieniła pliki,
karta ma też **Przejrzyj** i **Cofnij**. Następny prompt usuwa kartę.

Każdy przycisk karty planu i karty podsumowania jest też poleceniem w
palecie poleceń i w menu **Sesja**: **Wykonaj plan**, **Tylko zatwierdź
plan**, **Odrzuć plan…**, **Otwórz plan**, **Przejrzyj ostatnią
turę**, **Cofnij ostatnią turę…** i **Ponów nieudaną turę**. Paleta ma też
**Naciśnij pierwszy przycisk podsumowania** i **Naciśnij drugi przycisk podsumowania**. Nie mają własnych
klawiszy; możesz je przypisać w swojej [mapie klawiszy](/docs/keymaps). Gdy
karta nie jest pokazana, jej polecenia są wyszarzone i mówią dlaczego.

Zamiast tego agent może zaproponować pytanie i maksymalnie dwa własne przyciski. Robi
to, kończąc odpowiedź komentarzem, którego transkrypcja nie pokazuje:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Przycisk **reply** wysyła swój tekst jako twój następny prompt. Przycisk **command**
tylko pokazuje jeden z paneli bocznych: Diff (`tool.adeDiff`), PR (`tool.adePr`),
Uruchom (`tool.adeRunTest`), Plan, Zadania, Terminal, Pliki lub Problemy. Okienko
pokazuje każde inne polecenie jako zwykły tekst i nigdy go nie uruchamia. Aby dostać takie
przyciski, poproś o nie agenta w `AGENTS.md` lub `CLAUDE.md` projektu.

## Zgody

Gdy agent chce uruchomić polecenie, zmienić plik lub użyć narzędzia wymagającego
zgody, czat pokazuje **!**, a transkrypcja pokazuje tę samą kartę zgody
co panel IDE. Gdy pyta jeden z podagentów agenta (na przykład narzędzie
`Agent` w Claude Code), karta zaczyna się od jego nazwy: *Podagent „Sprawdź
testy”: Run mvn test*. Wybierz, jak długo ma obowiązywać odpowiedź:

- **Zezwól raz**: tylko ta prośba.
- **Zezwól w tej sesji**: dopóki nie skończy się sesja agenta tego czatu (agent
  zakończy działanie, zarchiwizujesz czat albo zamkniesz okno). Inne czaty nadal pytają.
- **Zawsze zezwalaj w tym projekcie**: dla każdego czatu w tym projekcie, zarówno w ADE,
  jak i w oknach IDE.

W przypadku polecenia zapamiętana odpowiedź obejmuje program i jego podpolecenie
(zezwolenie na `git status` nie zezwala na `git push`); karta mówi, co
obejmuje. Odrzuć albo Esc na karcie odmawia tym jednym razem. **Odrzuć z podaniem
powodu…** otwiera pole: to, co wpiszesz, trafia do agenta jako twój następny
prompt, po odrzuceniu prośby. Karta z odpowiedzią zwija się do jednego wiersza, który
mówi, o co pytano i jak odpowiedziałeś. Zasady karty są takie
same jak w IDE: zobacz stronę [Agent AI](/docs/ai#ai-agent).

**Agent: Zezwól** (`Ctrl+Alt+Y`), **Agent: Zezwól w tej sesji**
(`Ctrl+Alt+Shift+Y`) i **Agent: Odrzuć** (`Ctrl+Alt+X`) odpowiadają na najstarszą
czekającą prośbę otwartego czatu, zarówno w ADE, jak i w oknie IDE. Prośba,
na którą odpowiedziano w jednym oknie, pokazuje się jako odpowiedziana w drugim.

Aby wycofać odpowiedź „Zawsze”, otwórz **Ustawienia → Agent AI → Prośby zawsze
dozwolone** (z okna IDE) i naciśnij przy niej **Usuń**; agent znów zapyta.

## Panele boczne

Pasek przy prawej krawędzi okna ma przycisk dla każdego panelu. Naciśnij jeden, aby pokazać
ten panel i do niego przejść; naciśnij go ponownie, aby ukryć kolumnę i wrócić do
transkrypcji. **Okno → Panele boczne** i paleta poleceń (**Panel boczny:
Diff**, **Panel boczny: Plan**, …) robią to samo. Panele podążają za czatem otwartym w
transkrypcji; panele folderu podążają za folderem, w którym on pracuje (jego worktree,
a jeśli go nie ma, jego projekt).

Ukryty panel nie wykonuje żadnej pracy, więc wiele czatów nie kosztuje nic dodatkowego
w panelach, na które nie patrzysz. Shift+F10 albo klawisz Menu otwiera menu
wiersza w każdym panelu.

### Plan

Bieżący plan otwartego czatu: *2 z 5 gotowe* z paskiem postępu, a potem po jednym wierszu
na zadanie z ☐ do zrobienia, ◐ w toku lub ☑ gotowe oraz priorytetem agenta
(Wysoki, Średni, Niski), jeśli go przesłał. Nowy prompt opróżnia plan, dopóki agent
nie wyśle planu tej tury. **Plan: Kopiuj zadanie** (także twój skrót kopiowania) i **Plan:
Kopiuj plan** kopiują jako listę kontrolną Markdown.

Nad zadaniami pokazuje plan czekający na twoją odpowiedź, a po jego
zatwierdzeniu zatwierdzony plan (*Zatwierdzony plan, tura 3*), dopóki agent
go realizuje. Zaznaczone zadanie pozostaje zaznaczone, gdy agent aktualizuje
plan, a komentarz, który zacząłeś pisać, czeka na ciebie, gdy wrócisz do
tego czatu.

### Zadania

Każda lista zadań, którą agent przesłał w tej sesji, od najnowszej: kiedy
dotarła, jak daleko doszła (◐ **W toku**, ☑ **Ukończona**, ◌ **Przerwana** z pozostałymi
zadaniami), *N z M gotowe* i jej pierwsze zadania. **Zadania: Kopiuj listę zadań** kopiuje
zaznaczoną.

### Diff

To, co zmienił otwarty czat, plik po pliku i fragment po fragmencie. Pole na górze
wybiera, co porównać:

- **gałąź** (pierwsza opcja, dla czatu w worktree): worktree względem
  punktu, w którym jego gałąź odeszła od bazy, zatwierdzone i niezatwierdzone, łącznie z nowymi plikami;
- **Jeszcze niezachowane zmiany agenta**: to, co agent zapisał, a czego nie zachowałeś;
- **tura**: to, co zapisała ta tura. Otwiera to **Przejrzyj** w podsumowaniu tury.

Każdy plik pokazuje swoje liczniki `+N −M` i które tury go zapisały; każdy fragment pokazuje
swoje wiersze w kolorach składni pliku.

![Panel Diff obok zakończonego czatu: agent/shelf-trim względem master, 2 pliki, 3 fragmenty, 1 zachowany; zachowany fragment w wierszu 23 pliku Shelf.java jest zwinięty do nagłówka, a fragmenty w wierszu 64 pliku Shelf.java i w wierszu 43 pliku ShelfTest.java pokazują usunięte i dodane wiersze](/screenshots/docs/ade-diff-pane.png "Gałąź czatu w worktree względem bazy, z jednym zachowanym fragmentem.")

#### Zachowaj i Cofnij

- **Zachowaj** (`K`) na fragmencie agenta oznacza go jako przejrzany: znika z listy, a
  pozostałe fragmenty pliku zostają. Zachowanie nie zmienia żadnego pliku.
- **Zachowaj** na fragmencie gałęzi zwija go jako zachowany, dopóki okno jest otwarte — to
  pomoc w czytaniu, nie zmiana w Git. Ponowne `K` go rozwija.
- **Cofnij** (`U`) przywraca w pliku stare wiersze fragmentu: jedna edycja do cofnięcia
  w otwartym buforze albo zapis z kopią w historii lokalnej dla zamkniętego
  pliku. Pasek stanu oferuje **Cofnij**, aby przywrócić fragment. Jeśli plik
  zmienił się od chwili odczytania go przez panel, nic się nie zmienia, a pasek stanu o tym informuje.

Po Zachowaj lub Cofnij zaznaczany jest następny fragment, więc `K K K` przechodzi przez listę.

**Oznacz jako przejrzany** (`R`) na pliku zwija jego fragmenty w każdym zakresie, dopóki
jego tekst znów się nie zmieni; czat to zapamiętuje. **Wyślij komentarze** (`S`) wysyła
agentowi każdy otwarty komentarz z przeglądu do plików czatu jako jeden prompt,
pogrupowany według pliku i wiersza.

| Klawisz | Działanie |
| --- | --- |
| K | Zachowuje fragment (zachowany fragment gałęzi: cofa zachowanie) |
| U | Cofa fragment |
| Alt+↓ / Alt+↑ | Następny / poprzedni fragment, z zawijaniem na końcach |
| Enter | Otwiera pierwszy zmieniony wiersz fragmentu w IDE (na wierszu pliku: plik) |

Te same akcje to **Diff: Zachowaj fragment**, **Diff: Cofnij fragment**, **Diff: Następny
fragment**, **Diff: Poprzedni fragment**, **Diff: Otwórz w IDE** i **Diff: Odśwież**.

### Terminal

Terminal w folderze czatu: własny terminal IDE, z kartami, **+**
dla kolejnej powłoki, wyszukiwaniem, linkami i ustawieniami. Każdy folder zachowuje swój terminal,
dopóki pracuje w nim czat, więc po przełączeniu czatów i powrocie zastajesz powłokę taką, jaką
ją zostawiłeś; powłoki kończą się, gdy żaden czat już nie pracuje w tym folderze, albo gdy
okno się zamyka. Gdy w jednej z nich wciąż działa program, Editora najpierw pyta,
zanim zamknie okno, zakończy pracę albo zarchiwizuje lub usunie ostatni czat w
tym folderze, tak jak w przypadku terminali IDE (Ustawienia → Terminal → **Pytaj
przed zamknięciem terminala, w którym działa program**). Folder na innej maszynie (SSH, WSL, kontener) dostaje
powłokę właśnie tam. `Alt+PgDn` albo `Shift+Esc` opuszcza terminal. Własne
klawisze ADE działają, gdy terminal ma klawiaturę: panele boczne,
polecenia sesji, odpowiedzi planu i karty zgody oraz **Przełącz
widok dzielony**. Aby zostawić któryś z nich dla powłoki, dodaj go z `-` na początku
do Ustawienia → Terminal → **Polecenia docierające do Editory** (`-ade.toggleSplit`,
albo cała grupa: `-ade.*`). **Otwórz w IDE** pokazuje własny Terminal okna IDE
na tym folderze.

### Pliki

Drzewo folderu tylko do odczytu nad przeglądarką wybranego pliku, też tylko do odczytu.
Pliki zmienione przez agenta w tym czacie są oznaczone ✎, a foldery, które je zawierają, •.
Po **Przewiń do tego miejsca** plik zmieniony tylko przez przewinięte tury traci oznaczenie.
Enter albo podwójne kliknięcie otwiera plik w IDE (w wierszu kursora przeglądarki,
gdy przeglądarka pokazuje ten plik).
**Pliki: Wczytaj ponownie** odczytuje ponownie drzewo i przeglądarkę. `.git` jest pomijany.

### Uruchom

**Uruchomione**, na górze, wyświetla aplikacje działające z folderu czatu: serwer,
który agent uruchomił z własnej powłoki (`./mvnw spring-boot:run &`), program,
który uruchamia tam okno IDE, i wszystko inne, co nasłuchuje na porcie i ma
katalog roboczy w folderze czatu. Każdy wiersz ma krótką nazwę (*Spring
Boot · DemoApplication*, *node server.js*), swoje porty i pochodzenie:
*uruchomione przez agenta*, *z IDE* albo *spoza ADE*. Lista odświeża się
co kilka sekund, gdy panel jest widoczny, i przestaje, gdy go ukryjesz.

- **Otwórz** otwiera `http://localhost:<port>` w przeglądarce.
- **Log** pokazuje wyjście aplikacji: okno Uruchamianie przebiegu IDE albo plik, do którego
  wysłało je polecenie agenta (`> app.log`, `| tee app.log`). Gdy nie ma żadnego z nich,
  nie ma przycisku Log.
- **Zatrzymaj** kończy aplikację. Przebieg IDE zatrzymuje się tak, jak zrobiłby to jego własny przycisk Zatrzymaj.
  Każdy inny proces jest zatrzymywany dopiero po twojej zgodzie; dostaje kilka sekund na
  czyste zamknięcie, a potem jest kończony. Editora nigdy nie zatrzymuje procesu innego
  użytkownika.

Tab przechodzi przez przyciski wiersza, Enter na wierszu go otwiera, a Shift+F10 albo
klawisz Menu otwiera jego menu. Polecenia to **Uruchom: Otwórz aplikację w przeglądarce**,
**Uruchom: Pokaż log aplikacji** i **Uruchom: Zatrzymaj aplikację**.

W Windows Editora nie może odczytać katalogu roboczego innego programu, więc wyświetla
program tylko wtedy, gdy jego wiersz poleceń podaje ten folder (`java -jar C:\work\app\target\app.jar`); program uruchomiony ze ścieżką względną zostaje pominięty.

Pod spodem ostatni przebieg testów w folderze, na żywo: ◐ W toku, ✔ Zaliczone albo ✖ Nieudane z
licznikami, potem jeden wiersz na test, najpierw nieudane, a pod listą błąd
zaznaczonego testu. To przebiegi, które agent uruchamia, gdy żadne okno IDE
nie ma otwartego folderu. Gdy okno IDE ma otwarty folder, przebiegi agenta trafiają do
Wyników testów tego okna, a panel o tym informuje. Enter otwiera
źródło testu w IDE.

### Problemy

To, co serwery języka zgłaszają w plikach zmienionych przez ten czat, najpierw błędy:
*Błędy: 0, ostrzeżenia: 1, inne: 0, w plikach zmienionych przez ten czat (1)*.
Enter albo podwójne kliknięcie otwiera wiersz w IDE. Gdy okno IDE ma otwarty
folder, raport ma jego własne okno Problemy, a panel o tym informuje.

### PR

Pull request czatu, odczytywany przez `gh` (GitHub) lub `glab` (GitLab) tak samo
jak w oknach narzędzi GitHub i GitLab w IDE.

- **Jeszcze bez pull requesta:** gałąź czatu względem jej bazy (*agent/fix →
  main: do przodu 3, do tyłu 1*), czy jest wypchnięta, oraz **Otwórz PR…**.
- **Z pull requestem:** jego tytuł, stan i kontrole, lista kontroli (✓ zaliczona,
  ✗ nieudana, ○ w toku) oraz komentarze z przeglądu, najpierw nierozwiązane. Enter albo
  podwójne kliknięcie komentarza otwiera jego plik w jego wierszu w IDE. Kliknij prawym przyciskiem
  komentarz lub kontrolę, aby go otworzyć lub skopiować. **Otwórz w IDE** otwiera pull request
  w widoku przeglądu IDE.

**Otwórz PR…** (także **Sesja: Otwórz PR…** w palecie poleceń) przygotowuje
tytuł i opis z tytułu czatu i jego ostatniego podsumowania. Możesz edytować
oba. Nic nie jest wypychane, dopóki nie potwierdzisz. Potem wypycha gałąź, otwiera
pull request względem bazy, a czat go zapamiętuje. Gdy czegoś
brakuje (brak zdalnego repozytorium, `gh` niezainstalowany, brak zalogowania, nic do zaproponowania), mówi
czego.

Gdy czat ma pull request, cienki baner nad transkrypcją pokazuje jego
stan i kontrole. **Napraw kontrole** pojawia się, gdy któraś kontrola się nie powiodła. Wstawia do pola
wiadomości tekst wymieniający nieudane kontrole, z końcówką ich logu, abyś go
przeczytał, poprawił i wysłał. Nigdy go nie wysyła. Pull request jest odczytywany ponownie tylko
wtedy, gdy okno ADE ma fokus i czat jest pokazany, coraz rzadziej,
im dłużej nic się nie zmienia.

Gdy pull request zostanie scalony, czat jest archiwizowany, z Cofnij w wierszu
komunikatów. Jego worktree zostaje, dopóki go nie usuniesz.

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
| Poprzedni / następny czat | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Następny / poprzedni obszar | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Paleta poleceń | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Wszystkie klawisze na liście | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Następny czat czekający na ciebie | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Od pierwszego do dziewiątego czatu na liście | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
| Panel Diff, Plan, Terminal, Pliki, Uruchom, Problemy, PR, Podgląd, Historia, Git | `tool.adeDiff` … `tool.adeGit` | `Ctrl+Alt+1` … `9`, `0` | `⌥⌘1` … `9`, `0` | `C-M-1` … `9`, `0` |
| Zezwól raz | `agent.permission.allow` | `Ctrl+Alt+Y` | `⌥⌘Y` | `C-M-y` |
| Zezwól w tej sesji | `agent.permission.allowAlways` | `Ctrl+Alt+Shift+Y` | `⌥⇧⌘Y` | `C-M-S-y` |
| Odrzuć | `agent.permission.reject` | `Ctrl+Alt+X` | `⌥⌘X` | `C-M-x` |
| Oznacz jako przeczytany lub nieprzeczytany | `ade.toggleUnread` | `Ctrl+Alt+U` | `⌥⌘U` | `C-M-u` |
| Przypnij lub odepnij | `ade.togglePin` | `Ctrl+Alt+Shift+P` | `⌥⇧⌘P` | `C-M-S-p` |
| Archiwizuj | `ade.archiveSession` | `Ctrl+Alt+Shift+A` | `⌥⇧⌘A` | `C-M-S-a` |
| Otwórz lub zamknij widok dzielony | `ade.toggleSplit` | `Ctrl+Alt+\` | `⌥⌘\` | `C-M-\` |
| Wybierz tryb | `agent.selectMode` | `Ctrl+Alt+.` | `⌥⌘.` | `C-M-.` |
| Następny tryb | `ade.cycleMode` | `Ctrl+Alt+Shift+M` | `⌥⇧⌘M` | `C-M-S-m` |

W mapie klawiszy Sublime Text w Linuksie i Windows poprzedni i następny czat to
`Ctrl+Alt+Shift+[` i `]`. Paleta w mapie klawiszy IntelliJ IDEA to
`Ctrl+Shift+A`, a w VS Code otwiera się też klawiszem F1. W mapie klawiszy IntelliJ IDEA na
Macu `⌘1` … `⌘9` pozostają jej oknami narzędzi, więc czaty to `⌃1` … `⌃9`.

W ADE klawisz, który w edytorze przełącza komentarz (`Ctrl+/` albo `M-;`
w Emacs), zamiast tego wyświetla wszystkie klawisze okna: paletę poleceń, pokazującą
tylko polecenia, które mają klawisz. Te klawisze nic nie robią w oknie IDE,
gdzie tego polecenia nie ma: klawisz trafia dalej, do tego, co ma fokus.
**Agent: Zatrzymaj** nie ma własnego skrótu; Esc w polu wiadomości zatrzymuje turę.

Klawisze w liście lub polu z fokusem:

| Gdzie | Klawisze |
| --- | --- |
| Lista sesji | Enter otwiera, F2 zmienia nazwę, Delete lub Backspace archiwizuje (usuwa zarchiwizowany czat), ↑ ↓ pomijają nagłówki, pisanie trafia do filtra, Shift+F10 albo klawisz Menu otwiera menu wiersza |
| Pole wiadomości | Enter wysyła (dodaje do kolejki, gdy trwa tura), Shift+Enter dodaje wiersz, Esc zatrzymuje, `@` wzmianki, `/` polecenia, ↑ ↓ wcześniejsze prompty |
| Panel Diff | K zachowuje, U cofa, Alt+↓ / Alt+↑ następny / poprzedni fragment, Enter otwiera w IDE |
| Transkrypcja | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter lub Space otwiera wywołanie narzędzia; Alt+↑ / Alt+↓ przechodzą do poprzedniej / następnej karty, klawisz Menu otwiera jej menu, Esc ją puszcza; Ctrl+F (wyszukiwanie twojej mapy klawiszy) szuka w niej |
| Karta zgody | ↑ ↓ wybierają, Enter odpowiada, Esc odmawia |
| Okno dialogowe Nowa sesja | Space lub Enter przełącza **Własny worktree** |

## Co wymaga okna IDE

ADE służy do uruchamiania i przeglądania agentów. Do tych rzeczy używaj okna IDE
(**Pokaż okno IDE**):

- **Samodzielna edycja plików.** Panele Pliki i Diff tylko czytają oraz
  zachowują lub cofają; każde **Otwórz w IDE** prowadzi do okna IDE.
- **Ustawienia**, łącznie z mapami klawiszy i prośbami zawsze dozwolonymi.
- **Narzędzia agenta dostępne tylko w oknie.** Czat bez okna IDE na swoim folderze
  może czytać, wyszukiwać, edytować, używać Git, serwerów języka, historii lokalnej i komentarzy
  z przeglądu oraz uruchamiać testy, ale nie ma dostępu do debugowania, narzędzi Spring Boot,
  propozycji edycji ani pokazywania pliku. Otwórz folder w oknie IDE, aby dać
  agentowi te narzędzia.
- **Uruchomienia programów i wyniki testów dla folderu, który ma otwarte okno IDE.** Wyniki
  testów w panelu Uruchom i panel Problemy pokazują tylko to, co działa bez
  okna; sekcja Uruchomione panelu Uruchom wyświetla też uruchomienia samego okna.

Własne narzędzia Editory nie potrzebują okna IDE: gdy [serwer MCP](/docs/mcp) jest
włączony, agent czatu je dostaje (diagnostyka, definicje i odwołania, wyniki
testów, historia lokalna), a wyszukiwanie lub pytanie, które nie podaje pliku, dotyczy
folderu czatu.

## Czego jeszcze nie ma

ADE jest w wersji alfa. Pojawią się:

- fragmenty gałęzi zachowywane między sesjami;
- wybór między folderem projektu a nowym worktree w samym polu
  wiadomości oraz lista gałęzi dla bazy;
- ustawienie, które sprawi, że ADE nie będzie utrzymywać komputera w stanie czuwania, gdy czat pracuje;
- zaprojektowany ekran pierwszego uruchomienia, z ostatnimi projektami do wyboru.

## Rozwiązywanie problemów

**Nic się nie dzieje, gdy otwieram czat lub coś do niego wysyłam.** Pasek stanu pokazuje *AI jest
wyłączona, więc żaden agent nie może działać*: naciśnij **Włącz AI** obok albo włącz
**Włącz AI** oraz przełącznik **Agent AI** w [Ustawienia → AI](/docs/ai#turning-it-on)
z okna IDE.

**Agent się nie uruchomił: folder nie jest zaufany.** Odrzuciłeś pytanie
o zaufanie. Otwórz czat ponownie i zaufaj folderowi albo zrób to zgodnie ze stroną
[Zaufane foldery](/docs/trusted-folders).

**IDE mówi, że czat „Już działa gdzie indziej”.** ADE (albo inne
okno IDE) prowadzi ten czat, a Editora wysunęła je na wierzch zamiast uruchamiać
drugiego agenta. Używaj go tam albo najpierw go tam zatrzymaj.

**Wznowiony czat nie pokazuje wcześniejszych tur.** Czat został rozpoczęty, zanim
Editora zaczęła prowadzić dzienniki transkrypcji, a jego agent nie odsyła starej rozmowy
przy wznawianiu czatu. Nowe prompty nadal działają, a agent nadal ma swój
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

**Menu pokazują „Pokaż lub ukryj listę czatów”.** To polecenie paska bocznego, nazwane
od listy Czaty w panelu IDE; pokazuje i ukrywa pasek boczny sesji.
