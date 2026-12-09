---
title: Terminal
description: "Powłoki na tym komputerze, na zdalnym hoście, w kontenerze lub w WSL, z integracją z powłoką, wyszukiwaniem w historii przewijania, klikalnymi odnośnikami oraz programami uruchamianymi lub debugowanymi w karcie."
source: 05085f5a6a11
---

Okno narzędzi **Terminal** uruchamia powłoki wewnątrz Editory, po jednej na
kartę, u dołu okna: na twoim komputerze albo tam, gdzie działają polecenia
projektu, czyli na [zdalnym hoście](#terminals-on-a-host-in-a-container-or-in-wsl),
w kontenerze deweloperskim lub w dystrybucji WSL. Terminal z fokusem przejmuje
klawiaturę, więc Ctrl+C, Escape i własne skróty twojej powłoki działają jak w
każdym terminalu. Jego kolory podążają za motywem edytora, chyba że
[wybierzesz motyw terminala](#colors-and-font), czcionka jest czcionką edytora,
a Ctrl+kliknięcie (⌘-kliknięcie w macOS) nazwy pliku w wyjściu otwiera ten plik
w edytorze.

## Otwieranie terminala

**Okno narzędzi: Terminal** (`tool.terminal`) pokazuje okno narzędzi i uruchamia
powłokę, jeśli żadna nie działa. Gdy Terminal jest otwarty, ale klawiatura jest
gdzie indziej, polecenie przenosi klawiaturę do terminala; uruchomione z wnętrza
terminala ukrywa okno. Powłoki ukrytego Terminala działają dalej, a następne
przełączenie je przywraca. Menu Okno ma **Terminal** i **Nowy terminal**, a menu
Plik ma **Otwórz terminal tutaj**.

![Okno narzędzi Terminal pod edytorem, uruchamiające git status --short i git log --oneline w folderze projektu](/screenshots/docs/terminal.png "Okno narzędzi Terminal uruchomione w folderze projektu.")

| Działanie | Polecenie | Emacs | IntelliJ IDEA | VS Code, CUA, Sublime Text |
| --- | --- | --- | --- | --- |
| Pokazanie, aktywowanie lub ukrycie Terminala | `tool.terminal` | `M-0` | Alt+F12 (⌥F12 w macOS) | Ctrl+\` |
| Otwarcie kolejnego terminala | `terminal.new` | (paleta) | (paleta) | Ctrl+Shift+\` |
| Powrót do edytora z pozostawieniem otwartego Terminala | `terminal.focusEditor` | Shift+Escape | Shift+Escape | Shift+Escape |
| Zamknięcie wybranego terminala | `terminal.close` | (paleta) | (paleta) | (paleta) |
| Wyszukiwanie w wybranym terminalu | `terminal.find` | (paleta) | (paleta) | (paleta) |
| Następna lub poprzednia karta terminala | `terminal.next`, `terminal.previous` | (paleta) | (paleta) | (paleta) |
| Zmiana nazwy wybranej karty | `terminal.rename` | (paleta) | (paleta) | (paleta) |
| Przeniesienie wybranej karty w lewo lub w prawo | `terminal.moveTabLeft`, `terminal.moveTabRight` | (paleta) | (paleta) | (paleta) |

Ctrl+\` to klawisz Control także w macOS, jak w VS Code. Polecenia oznaczone
(paleta) uruchamiasz z palety poleceń, która działa też z wnętrza terminala
(zobacz [Klawisze](#keys)). Wewnątrz terminala wyszukiwanie, przełączanie kart i
przenoszenie kart mają też własne klawisze, takie same w każdej mapie klawiszy:
zobacz [Własne klawisze terminala](#the-terminals-own-keys). **+** na prawym końcu
paska kart również otwiera kolejny terminal.

Terminal pozostawiony otwarty przy zamykaniu Editory jest znów otwarty przy
następnym uruchomieniu, z nową powłoką; otwiera się bez zabierania klawiatury
edytorowi.

## Karty terminala

Każda karta ma etykietę mówiącą, gdzie działa jej powłoka (**Lokalny** albo nazwa
hosta, kontenera lub dystrybucji). Jej tytuł to tytuł, który ustawia powłoka lub
jej program; w przeciwnym razie, gdy powłoka coś uruchamia, nazwa tego programu
(`vim`, `npm`, `ssh`); w przeciwnym razie nazwa jej bieżącego folderu. Wskazanie
karty pokazuje cały folder. Karty o tym samym tytule są numerowane: `project`,
`project (2)`. Nazwa programu jest odczytywana na tym komputerze, więc karta na
hoście, w kontenerze lub w WSL pokazuje zamiast niej swój folder.

Menu kontekstowe karty ma **Zmień nazwę karty…**, **Nowy terminal**, **Zamknij**,
**Zamknij pozostałe karty**, **Zamknij karty po prawej**, **Przenieś kartę w lewo**,
**Przenieś kartę w prawo** i [**Przenieś do edytora**](#a-terminal-in-an-editor-tab).
**Terminal: Zamknij inne terminale** (`terminal.closeOthers`) i **Terminal:
Zamknij terminale po prawej** (`terminal.closeRight`) robią to samo z
palety. Karta, której zmieniono nazwę, zachowuje ją bez względu na to, co ustawia
powłoka; zmiana nazwy na pustą przywraca tytuł powłoki. Przeciągnij kartę za
nagłówek, aby ją przenieść.

Gdy program zadzwoni dzwonkiem w karcie, której nie widzisz, karta zostaje
oznaczona, dopóki na nią nie spojrzysz. [Powiadomienie](#notifications-and-the-clipboard)
od programu też ją oznacza, kolorem akcentu.

Karta zamyka się, gdy klikniesz jej **✕**, uruchomisz **Terminal: Zamknij terminal**
albo powłoka zakończy działanie (`exit` lub Ctrl+D przy pustym znaku zachęty). Gdy
ostatnia powłoka się zakończy lub jej karta się zamknie, okno narzędzi Terminal
się ukrywa, a klawiatura wraca do edytora. Zamknięcie okna kończy jego powłoki.
Zamknięcie karty, okna lub Editory, gdy powłoka uruchamia program,
[najpierw pyta](#closing-a-busy-terminal).

## Terminal w karcie edytora

**Przenieś do edytora**, w menu kontekstowym karty terminala, w menu Okno
lub jako **Terminal: Przenieś do edytora** (`terminal.moveToEditor`), pokazuje
wybrany terminal jako kartę edytora obok twoich plików, tak jak robi to terminal
IntelliJ. Jego powłoka działa dalej i zachowuje to, co wypisała. Gdy żaden
terminal nie jest otwarty, Przenieś do edytora otwiera nowy w edytorze.

Menu kontekstowe karty edytora pozwala zmienić jej nazwę, zamknąć ją albo odłożyć
z powrotem poleceniem **Przenieś do okna narzędzi Terminal** (`terminal.moveToToolWindow`),
które otwiera Terminal z tym terminalem wybranym. Zamknięcie jej pyta najpierw,
gdy powłoka coś uruchamia, tak jak w oknie narzędzi, a zamknięcie okna wymienia
ją razem z pozostałymi.

## Otwórz terminal tutaj

**Otwórz terminal tutaj** otwiera nową kartę terminala w określonym folderze. Jest
w menu kontekstowym karty, w menu kontekstowym drzewa Projekt, w menu ścieżki
nawigacyjnej i w menu Plik, a także jako polecenie **Plik: Otwórz terminal
tutaj** (`file.openTerminal`), które używa folderu aktywnego pliku. Na folderze
w drzewie Projekt używa tego folderu; na pliku folderu tego pliku.
Jeśli okno narzędzi Terminal nie miało jeszcze powłoki, otwiera się tylko z tą
kartą, bez drugiej powłoki w folderze projektu obok.

Aby zamiast tego używać systemowej aplikacji terminala, włącz **Ustawienia →
Terminal → Otwórz terminal tutaj używa terminala systemowego**. Otwórz terminal
tutaj uruchamia wtedy systemową aplikację terminala, a okno narzędzi Terminal
pozostaje nietknięte.

Na pliku lub folderze [projektu zdalnego](/docs/remote) Otwórz terminal tutaj
otwiera terminal na tym hoście, w tym folderze, bez względu na ustawienie
terminala systemowego. W [trybie uproszczonego interfejsu](/docs/workspace-layout#focus-modes)
okrojone menu kontekstowe go pomijają; polecenie nadal działa.

Dla [wdrożenia](/docs/deployments) **Uruchom → Wdrażanie → Otwórz terminal we
wdrożeniu** (`deploy.terminal`) otwiera kartę na hoście, w folderze wdrożenia.

## Gdzie uruchamia się powłoka

Nowa powłoka uruchomiona z okna narzędzi Terminal, a nie przez Otwórz terminal
tutaj, uruchamia się w pierwszym z tych miejsc, które ma zastosowanie:

1. W folderze projektu: na tym komputerze albo na jego hoście w przypadku
   [projektu zdalnego](/docs/remote).
2. W folderze aktywnego pliku, gdy jest to plik na tym komputerze.
3. W twoim folderze domowym.

Na tym komputerze powłoką jest ta, którą wskazuje **Ustawienia → Terminal → Powłoka**,
a w przeciwnym razie twoja własna:

- **macOS i Linux:** twoja powłoka logowania (`$SHELL`), uruchamiana jako powłoka
  logowania, aby wczytała twój profil. Bez `$SHELL` jest to zsh w macOS i bash w
  Linuksie, a w ostateczności `sh`.
- **Windows:** PowerShell 7 (`pwsh`), gdy jest zainstalowany, w przeciwnym razie
  Windows PowerShell, a w ostateczności wiersz polecenia (`%COMSPEC%`, `cmd.exe`).

Ustawienie przyjmuje ścieżkę lub program z twojego `PATH`, a po nim dowolne
argumenty, np. `/bin/bash --norc` lub `pwsh -NoLogo`. Powłoka podana bez
argumentów uruchamia się jako powłoka logowania (w Windows tylko bash i zsh).
Gdy wskazanej powłoki nie można znaleźć ani uruchomić, terminal uruchamia
zamiast niej twoją własną powłokę, a pasek stanu podaje przyczynę.

Powłoka działa z tymi samymi dodatkami do `PATH` co programy uruchamiane przez
Editorę oraz z ustawionymi `TERM=xterm-256color`, `COLORTERM=truecolor`, `TERM_PROGRAM=Editora` i
`TERM_PROGRAM_VERSION`.

## Terminale na hoście, w kontenerze lub w WSL

Folder, którego polecenia działają gdzie indziej, ma tam również swój terminal:
terminal projektu zdalnego to powłoka na jego hoście SSH, a folder, którego
narzędzia działają w [kontenerze deweloperskim](/docs/remote#tools-in-a-container)
lub w [dystrybucji WSL](/docs/remote#tools-in-wsl-windows), dostaje powłokę w ich wnętrzu.
Etykieta karty podaje nazwę hosta, kontenera lub dystrybucji, więc od razu widać,
gdzie zostanie uruchomione polecenie. Jest to część funkcji [Zdalne](/docs/remote),
która jest w wersji Beta.

- **To prawdziwy terminal.** vim, htop, less i zmiana rozmiaru działają, jak w `ssh`.
- **To powłoka logowania konta na tamtej maszynie**: `$SHELL`, w przeciwnym razie
  bash, a w ostateczności sh. Ustawienia → Terminal → Powłoka wskazuje program na
  tym komputerze, więc nigdy nie jest wysyłane na host.
- **Tylko dozwolone miejsca.** Terminal uruchamia tam polecenia, więc otwiera się
  tylko tam, gdzie Editora może uruchamiać polecenia: na hoście, któremu
  [zezwoliłeś](/docs/remote#allowing-a-host-to-run-commands), albo w dozwolonym
  [kontenerze](/docs/remote#allowing-a-container) lub
  [dystrybucji](/docs/remote#allowing-a-distribution). To to samo zezwolenie,
  którego używają Uruchamianie, Git i serwery języka.
- **Otwiera się bez zamrażania okna.** Karta pokazuje *Łączenie z …*,
  dopóki powłoka nie będzie gotowa.
- **Każdy terminal na hoście SSH używa jednego z kanałów połączenia
  przeznaczonych dla długo działających programów**, tak jak uruchomienie lub
  serwer języka. Gdy wszystkie są zajęte, próba otwarcia kolejnego o tym
  informuje; najpierw zamknij terminal lub zatrzymaj program.

**Gdy połączenie zostanie zerwane**, host kończy powłokę i programy działające na
jej pierwszym planie, tak jak przy zerwaniu sesji `ssh`. Programy uruchomione
przez `nohup` albo wewnątrz tmux lub screen przetrwają. Karta zachowuje to, co
wypisała, pod banerem **Utracono połączenie** z przyciskiem **Połącz ponownie**,
który uruchamia nową powłokę w tym samym folderze, gdy połączenie wróci.

W kontenerze lub w WSL nie ma połączenia, które można utracić: gdy kontener się
zatrzyma, powłoka się kończy, a jej karta się zamyka. Zamknięcie terminala kończy
też powłokę wewnątrz kontenera.

## Integracja z powłoką

Z bash lub zsh terminal wie, gdzie jest powłoka oraz gdzie każde polecenie się
zaczyna i kończy. Editora uruchamia powłokę z własnym małym skryptem, który
najpierw wykonuje twoje zwykłe pliki startowe (`~/.bash_profile`, `~/.zshrc` i
pozostałe), więc znak zachęty, aliasy i `PATH` są takie jak zawsze, a żaden z
twoich plików nie jest zmieniany. Działa to tak samo na hoście, w kontenerze i w
WSL, gdzie skrypt jest przechowywany w `~/.cache/editora`.

Co to daje:

- **Karta podąża za folderem powłoki** na każdej maszynie, a ścieżki względne
  w wyjściu otwierają właściwy plik (zobacz
  [Otwieranie plików i odnośników](#open-files-and-links-from-the-output)).
- **Nowy terminal tutaj** w menu kontekstowym terminala otwiera kolejną kartę w
  bieżącym folderze powłoki.
- **Przeskakuj między znakami zachęty** klawiszami **Ctrl+Shift+Up** i **Ctrl+Shift+Down**
  (**⌘↑** i **⌘↓** w macOS), aby przewinąć wstecz do miejsca, w którym zaczęło się
  każde polecenie.
- **Kopiuj wyjście ostatniego polecenia** w menu kontekstowym kopiuje to, co
  wypisało ostatnie polecenie. Ta pozycja jest dostępna tylko wtedy, gdy powłoka
  oznaczyła swoje znaki zachęty.

Jest domyślnie włączona; wyłączysz ją w **Ustawienia → Terminal → Integracja z
powłoką**, co obowiązuje od następnego otwartego terminala. Terminal uruchamia się
bez niej:

- z innymi powłokami, takimi jak fish czy PowerShell;
- z bash lub zsh działającymi bezpośrednio w Windows, takimi jak Git Bash
  (terminal WSL ją ma);
- gdy **Ustawienia → Terminal → Powłoka** podaje powłoce własne argumenty,
  np. `/bin/bash --norc`. Dostaje ją tylko powłoka podana sama lub tylko z `-l`.

## Wyszukiwanie w terminalu

**Ctrl+Shift+F** (**⌘F** w macOS), **Terminal: Znajdź** (`terminal.find`) lub
**Znajdź…** w menu kontekstowym terminala otwiera pasek wyszukiwania nad
terminalem. Każde dopasowanie w historii przewijania i na ekranie jest
wyróżnione, a bieżące zaczyna się od najnowszego dopasowania:

- **Enter** przechodzi do następnego dopasowania w górę, ku starszemu wyjściu, a
  **Shift+Enter** w dół. Oba zawijają.
- **Aa** uwzględnia wielkość liter.
- **Escape** zamyka pasek i oddaje klawiaturę powłoce.

Pasek liczy dopasowania do 1000; powyżej pokazuje *1000+* i zachowuje
najnowsze. Dopasowania pozostają na swoim tekście, gdy wpływa kolejne wyjście.
Tekst zaznaczony w jednym wierszu, jeśli jakiś jest, staje się początkową
zawartością paska.

![Okno narzędzi Terminal po git log --oneline z otwartym nad nim paskiem wyszukiwania: wpisane map, każde dopasowanie wyróżnione w tematach commitów, 4 z 4, przełącznik Aa, strzałki w górę i w dół oraz przycisk zamknięcia](/screenshots/docs/terminal-find.png "Wyszukiwanie w terminalu wyróżnia każde dopasowanie w historii przewijania i je liczy.")

## Klawisze

Gdy terminal ma fokus, klawisze trafiają do powłoki, a nie do Editory:

- **Ctrl+C** przerywa działający program, **Ctrl+W** usuwa słowo, a
  **Ctrl+R** przeszukuje historię powłoki.
- **Escape** dociera do vim, less i innych programów pełnoekranowych. **Shift+Escape**
  (`terminal.focusEditor`) to sposób na powrót do edytora bez zamykania
  Terminala.
- Sekwencje klawiszy należą do powłoki: w mapie klawiszy Emacs `C-x` i
  sekwencje `M-g …` wewnątrz terminala należą do Emacsa lub readline, a nie do
  Editory.

Z terminala do Editory docierają tylko nieliczne polecenia. Domyślnie są to:

- przełączniki okien narzędzi (`tool.*`), więc możesz otworzyć drzewo Projekt lub
  ukryć Terminal bez opuszczania go;
- paleta poleceń (`palette.show`);
- Szukaj wszędzie (`search.everywhere`);
- polecenia terminala (`terminal.*`).

Nawet one docierają do Editory tylko na klawiszu, z którego powłoka nie
korzysta, takim jak kombinacja Ctrl+Shift lub Alt+Shift, Ctrl+\` czy Alt+F12.
Klawisz, którego powłoka używa, trafia do powłoki bez względu na to, co
przypisuje mu mapa klawiszy: zwykłe Ctrl+litera, Ctrl+cyfra, Alt+litera lub
Alt+cyfra oraz każdy klawisz bez Ctrl lub Alt, łącznie z klawiszami F. Dlatego
Ctrl+K z IntelliJ, Ctrl+B i F1 z VS Code, `M-1` … `M-9` z mapy klawiszy Emacs
i okna narzędzi Alt+1 … Alt+9 z IntelliJ trafiają do powłoki. Polecenie
przechodzi tylko wtedy, gdy jego skrót jest pojedynczą kombinacją.

Spośród poleceń z listy dwa rodzaje przechodzą na dowolnym klawiszu:

- własne polecenia Terminala (`tool.terminal` i `terminal.*`), więc zawsze jest
  wyjście: `M-0` w mapie klawiszy Emacs i Shift+Escape w każdej mapie klawiszy
  działają z wnętrza terminala;
- `M-x` z mapy klawiszy Emacs, które otwiera paletę poleceń z terminala.

W macOS do Editory dociera też każdy skrót z ⌘, czy jest na liście, czy nie, bo
powłoka nie korzysta z ⌘. Własne klawisze ⌘ terminala, opisane niżej, zostają
w terminalu.

Listę zmienisz w **Ustawienia → Terminal → Polecenia docierające do Editory**:
wpisy oddzielone przecinkami, gdzie wpis to identyfikator polecenia albo kończy
się na `.*`, aby objąć każde polecenie, które się od niego zaczyna. Wpisem może
też być klawisz, zapisany tak, jak zapisują go mapy klawiszy Editory, np. `M-1`:
ten klawisz dociera wtedy do Editory bez względu na to, do jakiego polecenia jest
przypisany. Każdy inny klawisz zostaje w powłoce. Zmiany dotyczą otwartych
terminali.

### Własne klawisze terminala

Te klawisze należą do samego terminala, w każdej mapie klawiszy, i nie docierają
ani do powłoki, ani do mapy klawiszy Editory:

| Działanie | Linux i Windows | macOS |
| --- | --- | --- |
| Kopiowanie zaznaczenia | Ctrl+Shift+C, Ctrl+Insert | ⌘C |
| Wklejanie | Ctrl+Shift+V, Shift+Insert | ⌘V |
| [Wyszukiwanie](#find-in-the-terminal) | Ctrl+Shift+F | ⌘F |
| [Przeskok do poprzedniego lub następnego znaku zachęty](#shell-integration) | Ctrl+Shift+Up, Ctrl+Shift+Down | ⌘↑, ⌘↓ |
| Następna lub poprzednia karta terminala | Ctrl+PageDown, Ctrl+PageUp | Ctrl+PageDown, Ctrl+PageUp |
| Przeniesienie wybranej karty w prawo lub w lewo | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp |
| Przewinięcie historii o stronę w górę lub w dół | Shift+PageUp, Shift+PageDown | Shift+PageUp, Shift+PageDown |
| Przewinięcie na początek historii lub z powrotem do znaku zachęty | Shift+Home, Shift+End | Shift+Home, Shift+End |

Klawisze historii przewijają historię przewijania terminala. W programie
pełnoekranowym, takim jak vim czy less, który nie ma historii przewijania,
trafiają do programu.

### Programy, które proszą o więcej klawiszy

Terminal zwykle nie potrafi odróżnić niektórych klawiszy: Ctrl+I to Tab, Ctrl+M to
Enter, a Escape jest początkiem każdego klawisza z Alt. Programy znające
**protokół klawiatury kitty**, takie jak Neovim, Helix, fish i nushell, proszą
terminal o jednoznaczne klawisze, a terminal Editory je daje: Escape osobno,
Ctrl+I odróżnione od Tab, Shift+Enter jako osobny klawisz, a gdy program o to
poprosi, także powtórzenia i zwolnienia klawiszy. Nie trzeba niczego włączać.
Program, który o to nie prosi, oraz twoja powłoka przy znaku zachęty dostają
zwykłe klawisze terminala, a prośba programu pełnoekranowego kończy się razem z nim.

### Alt i Option

W Linuksie i Windows Alt jest klawiszem Meta powłoki: Alt+B i Alt+F przesuwają o
słowa w readline, jak `M-b` i `M-f`. W macOS Option wpisuje znaki, które
umieszcza na nim twój układ klawiatury, takie jak @ [ ] { } w wielu układach.
Włącz **Ustawienia → Terminal → Option jako Meta (macOS)**, aby zamiast tego
Option był klawiszem Meta powłoki.

### Kopiowanie i wklejanie

Własne Kopiuj i Wklej terminala to **Ctrl+Shift+C** i **Ctrl+Shift+V**
(**⌘C** i **⌘V** w macOS) oraz **Ctrl+Insert** i **Shift+Insert**, jak w
innych terminalach. Zwykłe Ctrl+C i Ctrl+V należą do powłoki. W programie,
który odczytuje mysz, takim jak htop, vim czy tmux, przytrzymaj **Shift**, aby
zaznaczyć tekst, zamiast klikać w programie.

Zaznaczanie tekstu:

- **Przeciągnij**, aby zaznaczyć. Zaznaczenie kończy się na granicy między znakami
  najbliższej wskaźnika, a to, co jest wyróżnione, jest dokładnie tym, co zostanie skopiowane.
- **Dwukrotne kliknięcie** zaznacza słowo, a **potrójne kliknięcie** wiersz.
- **Przeciągnij poza górną lub dolną krawędź** terminala, aby przewijać historię
  podczas zaznaczania; im dalej jest wskaźnik, tym szybciej przewija.
- **Alt+przeciągnięcie** (**Option+przeciągnięcie** w macOS) zaznacza blok kolumn,
  np. jedną kolumnę `ls -l`; jest kopiowany po jednym wierszu na linię. Tam, gdzie
  twoje środowisko przesuwa okna przez Alt+przeciągnięcie, jak GNOME i KDE,
  użyj **Ctrl+Alt+przeciągnięcia**.
- Pisanie nie usuwa zaznaczenia, więc możesz wpisać polecenie pod zaznaczeniem
  wyjścia nad nim. Zaznaczenie znika, gdy tekst pod nim zostanie przerysowany, i
  zostaje na swoim tekście, gdy zmieniasz rozmiar terminala.
- **Ustawienia → Terminal → Kopiuj po zaznaczeniu** kopiuje zaznaczenie do schowka,
  gdy tylko je utworzysz.

W Linuksie zaznaczenie jest też *zaznaczeniem podstawowym*, które inne aplikacje
linuksowe wklejają środkowym przyciskiem myszy, a **kliknięcie środkowym
przyciskiem** w terminalu wkleja zaznaczenie podstawowe. Używa to `wl-copy` i `wl-paste` w Wayland albo `xclip` lub
`xsel` w X11; bez nich, a także w macOS i Windows, kliknięcie środkowym
przyciskiem wkleja schowek.

Menu kontekstowe terminala ma Kopiuj, Wklej, Zaznacz wszystko, Kopiuj wyjście
ostatniego polecenia, Wyczyść historię przewijania, Nowy terminal tutaj i
Znajdź…, a na odnośniku także Otwórz odnośnik i Kopiuj adres odnośnika (zobacz
[Otwieranie plików i odnośników](#open-files-and-links-from-the-output)). Wyczyść
historię przewijania usuwa historię i zachowuje to, co jest na ekranie.

Wklejenie to tekst, nigdy naciśnięcia klawiszy: znaki sterujące ze schowka są
usuwane, więc wklejenie nie może samo uruchomić polecenia ani przedwcześnie
zakończyć wklejania w trybie bracketed paste basha. Wklejenie kilku wierszy do
programu, który uruchamiałby każdy wiersz w chwili, gdy dotrze, takiego jak `sh`,
REPL czy starsza zdalna powłoka, najpierw pyta, z **Anuluj** jako
domyślnym przyciskiem. bash i zsh oznaczają wklejenie i nigdy nie pytają. **Nie pytaj
ponownie** w tym pytaniu wyłącza **Ustawienia → Terminal → Potwierdzaj wklejenie
kilku wierszy**.

## Otwieranie plików i odnośników z wyjścia

Przytrzymaj **Ctrl** (**⌘** w macOS) i wskaż nazwę pliku, ścieżkę lub URL w
wyjściu terminala: jest podkreślana, gdy można ją otworzyć. Kliknij, aby ją otworzyć:

- **Plik** otwiera się w edytorze. Pozycja po nim, w postaci, w jakiej wypisują ją
  kompilatory, narzędzia do testów i ślady stosu (`src/Main.java:42` lub
  `src/Main.java:42:7`), ustawia kursor w tym wierszu i kolumnie.
- **Folder** jest pokazywany w drzewie Projekt.
- **URL** (`http`, `https`, `ftp`, `ftps` lub `mailto`) otwiera się w przeglądarce
  lub programie pocztowym. URL `file://` jest traktowany jako ścieżka, którą
  wskazuje, także taki, który wskazuje ten komputer, tak jak zapisuje je `ls --hyperlink`.

Ścieżka względna jest odczytywana względem bieżącego folderu powłoki, więc sama
nazwa z `ls` lub ścieżka z `grep -n` działa tak, jak została wypisana. Na hoście
jest to ścieżka na hoście i plik otwiera się stamtąd. Podkreślana jest tylko
istniejąca ścieżka, więc zwykłe słowa nigdy nie zamieniają się w odnośniki. Na
odnośniku menu kontekstowe terminala ma **Otwórz odnośnik**, które robi to samo
co kliknięcie, oraz **Kopiuj adres odnośnika**.

**Hiperłącza wypisywane przez programy** działają tak samo. Narzędzia takie jak
`ls --hyperlink`, gcc i git mogą oznaczyć tekst jako odnośnik do wybranego przez
siebie adresu (hiperłącza OSC 8); Ctrl+kliknięcie otwiera ten adres. Gdy tekst
nie jest samym adresem, wskazanie go z przytrzymanym Ctrl najpierw pokazuje
prawdziwy adres. Otwierają się tylko odnośniki `http`, `https`, `ftp`, `mailto` i `file`.

Zwykłe kliknięcie nigdy nie otwiera odnośnika: zaczyna zaznaczenie albo trafia do
programu odczytującego mysz, takiego jak vim czy tmux.

## Powiadomienia i schowek

**Powiadomienia.** Program może poprosić o powiadomienie na pulpicie, tak jak
robi to długie budowanie lub przebieg testów po zakończeniu; Editora rozumie dwie
popularne formy, OSC 9 i OSC 777. Na przykład:

```sh
make; printf '\e]777;notify;make;finished\a'
```

Karta powiadomienia jest oznaczana, jeśli jej nie widzisz, a powiadomienie
trafia na pulpit, chyba że patrzysz na ten terminal w aktywnym oknie. Jest
pokazywane przez `notify-send` w Linuksie (lub bezpośrednio przez usługę
powiadomień środowiska, gdy to narzędzie nie jest zainstalowane), przez Centrum
powiadomień w macOS i jako dymek w Windows. Terminal wysyła najwyżej jedno
powiadomienie co dwie sekundy; pozostałe tylko oznaczają jego kartę. Część
pulpitową wyłączysz w **Ustawienia → Terminal → Powiadomienia pulpitu**.

**Schowek.** Program może umieścić tekst w twoim schowku (OSC 52), w ten sposób
tmux i edytory terminalowe kopiują przez SSH. Program nigdy nie może odczytać
schowka: takie żądanie pozostaje bez odpowiedzi. Zapisy wyłączysz w **Ustawienia →
Terminal → Pozwalaj programom kopiować do schowka**.

## Pisanie przy wolnym połączeniu

Przy wolnym łączu z hostem to, co wpisujesz, pojawia się od razu, przygaszone,
zanim powłoka odeśle echo, i jest zastępowane prawdziwym echem, gdy ono dotrze.
To jest **podpowiedź wpisywania** (type-ahead). Włącza się dopiero, gdy echo trwa
dłużej niż 100 ms, więc powłoka na tym komputerze nigdy nie jest objęta, i nie
działa w programach pełnoekranowych takich jak vim. Wyłączysz ją w **Ustawienia →
Terminal → Podpowiedź wpisywania**.

## Uruchamianie i debugowanie programów w terminalu

Programy, które rysują na ekranie, czytają pojedyncze klawisze lub pytają o
hasło, potrzebują prawdziwego terminala, a konsole Uruchamianie i Debugowanie nim
nie są. Dla nich:

- Ustawienie **Konsola: Uruchom na karcie Terminala**
  [konfiguracji uruchomienia](/docs/run-debug#run-configurations) uruchamia jej
  program w oknie narzędzi Terminal. Krok przed uruchomieniem nadal działa w
  konsoli Uruchamianie.
- **Uruchom program w karcie Terminala** na karcie **Debugowane programy**
  w **Ustawienia → Debugowanie** robi to samo dla debugowanego programu w Javie,
  Pythonie lub JavaScripcie. Wymaga, aby obok było też włączone **Uruchamiaj
  debugowany program w konsoli debugowania (dane wejściowe programu)** (zobacz
  [Dane wejściowe programu](/docs/debugging#program-input-in-the-debug-console)).
  Pierwszy wiersz konsoli debugowania podaje kartę, w której działa program.

Program działa tam, gdzie działa jego konfiguracja lub plik: na tym komputerze,
na hoście projektu albo w jego kontenerze lub dystrybucji WSL. Jego karta nosi
nazwę konfiguracji lub pliku, a przycisk Zatrzymaj i pasek okna narzędzi
Uruchamianie podążają za nim. Zmienne środowiskowe konfiguracji mają pierwszeństwo
przed tymi, które ustawia profil logowania, a nieistniejący folder roboczy
powoduje niepowodzenie uruchomienia, tak jak w konsoli.

Gdy program się zakończy, karta zostaje, z tym, co wypisał, i jego kodem wyjścia
w rogu. Następne uruchomienie tej samej konfiguracji zajmuje miejsce tej karty
zamiast otwierać kolejną; uruchomienie, które nadal trwa, zachowuje swoją kartę.
Zamknięcie karty, gdy program nadal działa, najpierw pyta.

## Kolory i czcionka

Terminal bierze kolory z aktywnego
[motywu edytora](/docs/themes-fonts): kolor słów kluczowych motywu staje się
czerwonym terminala, kolor liczb niebieskim i tak dalej, z kolorami tła i tekstu
edytora z tyłu i z przodu. Przełączenie motywu od razu zmienia kolory otwartych
terminali.

Aby nadać terminalowi własne kolory, wybierz schemat w **Ustawienia →
Terminal → Motyw**. **Motyw edytora**, domyślny, działa tak, jak opisano wyżej.
Pozostałe opcje to stałe schematy kolorów terminala, wymienione pod nagłówkami
**Jasne** i **Ciemne**:

- **Editora Dark** i **Editora Light**: kolory terminala z flagowych motywów
  edytora, zachowywane bez względu na to, co pokazuje edytor
- **Solarized Dark** i **Solarized Light**
- **Dracula**
- **Nord**
- **Gruvbox Dark** i **Gruvbox Light**
- **One Half Dark** i **One Half Light**
- **Tango Dark** i **Tango Light**
- **Campbell**, domyślny w Windows Terminal

Schemat używa szesnastu kolorów publikowanych przez jego autorów, więc powłoka
wygląda tak jak w innych terminalach z tym schematem. Nie zmienia się, gdy
przełączasz motywy edytora, więc jasny edytor może stać obok ciemnego terminala.
Wybranie schematu od razu zmienia kolory otwartych terminali. Tekst zbyt blady na
tle schematu jest przyciemniany lub rozjaśniany na tyle, by pozostał czytelny.

Czcionka jest zawsze czcionką edytora. **Ustawienia → Terminal → Rozmiar tekstu**
ustawia rozmiar terminala niezależnie; 0 zachowuje rozmiar edytora. W obu
przypadkach terminal podąża za powiększeniem tekstu w edytorze.

Ikony wypisywane przez narzędzia takie jak `eza`, `lsd` i znaki zachęty powerline
są rysowane czcionką [Nerd Font](https://www.nerdfonts.com): wersją Nerd Font
czcionki edytora, gdy jest zainstalowana, a w przeciwnym razie Symbols Nerd Font,
dostarczaną z Editorą, więc ikony wyświetlają się bez instalowania czegokolwiek.
Jej ikony są rysowane nieco szerzej niż znak, tak jak rysują je wersje Nerd Font
czcionek tekstowych; separatory powerline zachowują rozmiar tekstu.

## Zamykanie zajętego terminala

Zamknięcie terminala, którego powłoka uruchamia program, taki jak budowanie czy
serwer, najpierw pyta i podaje nazwę programu. **Anuluj** jest domyślne; **Zamknij**
kończy program razem z powłoką. Na hoście, w kontenerze lub w WSL Editora pyta
tamtą maszynę, jakie programy uruchamia powłoka; gdy maszyna nie odpowie w ciągu
kilku sekund, karta zamyka się bez pytania. Karta z programem uruchomionym z
Uruchamiania lub Debugowania pyta w ten sam sposób, dopóki program działa.

Zamknięcie okna lub wyjście z Editory pyta raz o wszystkie terminale, w których
działają programy, wymieniając każdą kartę i to, co w niej działa. Oba pytania
wyłączysz w **Ustawienia → Terminal → Pytaj przed zamknięciem terminala, w którym
działa program**.

## Ustawienia

**Ustawienia → Terminal** (w grupie Języki i narzędzia) lub **Terminal: Zmień
ustawienie…** (`terminal.changeSetting`), aby wybrać jedno z palety:

| Ustawienie | Domyślnie | Co robi |
| --- | --- | --- |
| Powłoka | (puste) | Powłoka uruchamiana na tym komputerze, z dowolnymi argumentami. Puste oznacza twoją własną powłokę; zobacz [Gdzie uruchamia się powłoka](#where-a-shell-starts). |
| Integracja z powłoką | Włączone | Uruchamia bash i zsh z [integracją z powłoką](#shell-integration) Editory. |
| Podpowiedź wpisywania | Włączone | Pokazuje wpisywany tekst, zanim wolna powłoka odeśle echo; zobacz [Pisanie przy wolnym połączeniu](#typing-over-a-slow-connection). |
| Otwórz terminal tutaj używa terminala systemowego | Wyłączone | Wyłączone: [Otwórz terminal tutaj](#open-terminal-here) otwiera kartę w oknie narzędzi Terminal. Włączone: uruchamia systemową aplikację terminala. |
| Motyw | Motyw edytora | Kolory terminala. Motyw edytora podąża za motywem edytora; każda inna opcja to stały schemat kolorów. Zobacz [Kolory i czcionka](#colors-and-font). |
| Rozmiar tekstu | 0 | Rozmiar tekstu terminala, od 6 do 72. 0 oznacza rozmiar edytora. |
| Kursor | Blok | Blok, Podkreślenie lub Pionowa kreska. |
| Błysk przy znaku dzwonka | Włączone | Błyska terminalem, gdy program zadzwoni dzwonkiem, i oznacza jego kartę, gdy jest niewidoczna. |
| Wiersze historii przewijania | 5000 | Wiersze historii przechowywane nad ekranem, do 50 000. Każdy terminal może zużyć około 1 MB na 1000 wierszy. |
| Polecenia docierające do Editory | `tool.*, palette.show, search.everywhere, terminal.*` | Zobacz [Klawisze](#keys). |
| Option jako Meta (macOS) | Wyłączone | Włączone: Option+klawisz to klawisz Meta powłoki. Wyłączone: Option wpisuje znaki twojego układu. Zobacz [Alt i Option](#alt-and-option). |
| Potwierdzaj wklejenie kilku wierszy | Włączone | Pyta przed wklejeniem kilku wierszy do programu, który uruchamiałby każdy od razu; zobacz [Kopiowanie i wklejanie](#copy-and-paste). |
| Kopiuj po zaznaczeniu | Wyłączone | Kopiuje zaznaczenie do schowka, gdy tylko powstanie; zobacz [Kopiowanie i wklejanie](#copy-and-paste). |
| Pozwalaj programom kopiować do schowka | Włączone | Programy mogą umieszczać tekst w schowku (OSC 52); zobacz [Powiadomienia i schowek](#notifications-and-the-clipboard). |
| Powiadomienia pulpitu | Włączone | Powiadomienie programu trafia na pulpit, a nie tylko oznacza jego kartę; zobacz [Powiadomienia i schowek](#notifications-and-the-clipboard). |
| Pytaj przed zamknięciem terminala, w którym działa program | Włączone | Zobacz [Zamykanie zajętego terminala](#closing-a-busy-terminal). |

Motyw, rozmiar tekstu, kursor, dzwonek, podpowiedź wpisywania, lista poleceń,
klawisz Option, pytanie o wklejanie, kopiowanie po zaznaczeniu, przełączniki
schowka i powiadomień oraz pytanie przy zamykaniu dotyczą otwartych terminali.
Powłoka, integracja z powłoką i historia przewijania obowiązują od następnego
otwartego terminala.

## Znane ograniczenia

- **Znaki zachęty przygotowane dla ciemnych terminali są trudne do odczytania w
  jasnych motywach.** Niektóre motywy znaku zachęty, takie jak *agnoster* z Oh My
  Bash, rysują tekst w kolorze domyślnym na czarnym segmencie, co w jasnym
  motywie edytora daje ciemne na ciemnym. Żadna paleta terminala tego nie
  naprawi; użyj motywu znaku zachęty pasującego do jasnego tła, ciemnego motywu
  edytora lub ciemnego [motywu terminala](#colors-and-font).
- Bez [integracji z powłoką](#shell-integration) (inna powłoka, bash lub zsh w
  Windows, np. Git Bash, ustawienie Powłoka z własnymi argumentami albo
  wyłączone ustawienie) Editora odczytuje bieżący folder powłoki tylko w Linuksie
  i macOS. W Windows tytuły kart nie podążają wtedy za folderem, a odnośnikami w
  wyjściu stają się tylko ścieżki bezwzględne i URL-e, a nie ścieżki względne.
  Terminal na hoście w ogóle potrzebuje integracji z powłoką, by znać folder.
- Własny `/bin/bash` systemu macOS to wersja 3.2, która nie potrafi oznaczyć,
  gdzie zaczyna się wyjście polecenia: Kopiuj wyjście ostatniego polecenia wymaga
  zsh lub basha 4.4 lub nowszego.
- Wyszukiwanie dopasowuje w obrębie jednego wiersza ekranu. Tekst zawinięty do
  następnego wiersza jest dla niego dwoma wierszami.
- Powłoki nie przeżywają Editory: Terminal znów otwarty przy następnym
  uruchomieniu ma nowe powłoki, bez wyjścia starych.
