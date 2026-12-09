---
title: Układ, okna i tryby skupienia
description: "Grupy edytora i dwa widoki pliku, układ okien narzędzi, strona powitalna, tryby skupienia Zen i uproszczonego interfejsu oraz obramowanie okna i pasek narzędzi."
source: a4af86f17b1a
---

Część strony [Projekty, okna i pliki](/docs/workspace): jak zbudowane jest okno i ile z niego widzisz.

## Grupy edytora: dwa pliki naraz

Obszar edytora dzieli się na niezależne **grupy edytora**, każdą z własnymi
kartami i własnym zaznaczeniem, więc plik nagłówkowy może stać obok swojej
implementacji, a test obok tego, co testuje.

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Podział grupy w prawo | `view.splitEditorRight` | (paleta) |
| Podział grupy w dół | `view.splitEditorDown` | (paleta) |
| Przeniesienie pliku do następnej grupy | `view.moveToNextGroup` | (paleta) |
| Aktywacja następnej grupy | `view.focusNextGroup` | (paleta) |
| Scalenie wszystkich grup z powrotem w jedną | `view.unsplitEditorGroups` | (paleta) |

Wszystkim pięciu można przypisać klawisze w Ustawienia → Mapy klawiszy, jak
każdemu innemu poleceniu.

- Podziały się **zagnieżdżają**, więc para obok siebie może zawierać parę jedna
  nad drugą i można zbudować układ w kształcie litery L. Dwukrotny podział w
  **tym samym** kierunku poszerza istniejący wiersz zamiast tworzyć łańcuch, co
  daje trzy równe kolumny, a nie jedną kolumnę i kurczącą się resztę.
- **Przeciągnij kartę na inną grupę**, aby ją tam przenieść, albo na **krawędź**
  grupy, aby podzielić tę grupę i upuścić plik po tej stronie; półprzezroczyste
  wyróżnienie pokazuje, gdzie wyląduje.
- Zamknięcie ostatniego pliku w grupie ją **zwija**, więc nigdy nie patrzysz na
  pusty panel.
- Układ jest **zapisywany razem z sesją** i przywracany przy następnym
  uruchomieniu. Plik, który w międzyczasie zniknął, nie zostawia pustego panelu.

![Dwie grupy edytora obok siebie: Shelf.java po lewej i ShelfTest.java po prawej, każda z własnym paskiem kart, kursorem i paskiem przewijania](/screenshots/docs/editor-groups.png "Podziel grupę edytora w prawo: test obok tego, co testuje, każda grupa z własnymi kartami.")

### Dwa widoki jednego pliku

Niezależnie od grup edytora możesz podzielić *bieżący plik* na dwa widoki tego
samego bufora, co przydaje się do czytania jednej części podczas edycji innej.
Oba
mechanizmy można łączyć.

Oba widoki mają **wspólną historię cofania**: edycję wykonaną w jednym panelu
można cofnąć z drugiego, dokładnie raz, a cofnięcie przesuwa kursor panelu, w
którym je wywołano.

| Podział | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Obok siebie | `view.splitVertical` | `C-x 3` | VS Code: Ctrl+\ |
| Jeden nad drugim | `view.splitHorizontal` | `C-x 2` | — |
| Scalenie | `view.unsplit` | `C-x 1` | — |

Te polecenia są wyłączone na kartach, które nie są buforami tekstowymi: na
stronach powitalnej i Doctor oraz w przeglądarkach obrazów, hex, PDF i diff.

## Układ okien narzędzi

Okna narzędzi mieszczą się na trzech paskach (lewym, prawym i dolnym) i możesz
je przestawiać, nie odrywając rąk od klawiatury ani nie sięgając do ustawień.

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Maksymalizacja / przywrócenie okna narzędzi | `view.maximizeToolWindow` | `C-x f` |
| Odłączenie go do własnego okna | `view.floatToolWindow` | (paleta) |
| Otwarcie drugiego okna po jednej stronie | `view.splitToolWindow` | (paleta) |
| Zamknięcie aktywnego okna narzędzi | `view.closeFocusedToolWindow` | `C-x 0` lub `M-g`, gdy okno narzędzi ma fokus |

Maksymalizacja i odłączenie mają też po przycisku w nagłówku okna narzędzi, a
menu kontekstowe nagłówka zawiera wszystkie trzy działania. Każde działa na
aktywne okno narzędzi albo na jedyne otwarte; gdy otwarte są dwa, a fokus jest
gdzie indziej, polecenie to mówi, zamiast zgadywać.

- **Maksymalizuj** rozciąga okno narzędzi na cały jego podział i przełącza z
  powrotem. Działa tylko w bieżącej sesji i nigdy nie jest zapisywane, więc
  zmaksymalizowane okno nie może przy następnym uruchomieniu otworzyć się,
  zasłaniając edytor.
- **Przenieś okno, przeciągając jego przycisk na pasku** na inny pasek.
  Upuszczenie go na istniejący przycisk wstawia je przed nim lub za nim;
  upuszczenie na wolne miejsce paska dodaje je na końcu tej strony. Okno, które
  było otwarte, pozostaje otwarte po nowej stronie.
- **Dwa okna mogą dzielić jedną stronę**, na przykład Projekt nad Strukturą.
  Użyj **Otwórz w podziale** z menu kontekstowego przycisku na pasku albo
  `view.splitToolWindow`,
  które wyświetla tylko okna, które mogą w tej chwili dołączyć do strony. Lewa
  i prawa strona dzielą się pionowo; dolna dzieli się **poziomo**, aby dwie
  konsole obok siebie pozostały czytelne. Trzecie okno wypiera
  towarzyszące, a nie główne. Otwarcie okna narzędzi w jakikolwiek inny sposób
  *zastępuje* okno po jego stronie.
- **Odłączenie** umieszcza okno narzędzi we własnym oknie, należącym do
  edytora. Unosi się ono nad edytorem, minimalizuje się razem z nim i zamyka
  razem z nim. Jego położenie i rozmiar są zapamiętywane
  i używane ponownie tylko wtedy, gdy nadal zachodzą na ekran, więc okno
  zapisane na odłączonym od tamtej pory monitorze jest wyśrodkowywane, zamiast
  otwierać się tam, gdzie nie możesz go dosięgnąć. Zamknięcie odłączonego okna
  zamyka okno narzędzi; ponowne otwarcie go z paska znowu je dokuje.

Każde okno narzędzi pamięta **własny rozmiar**, zamiast dzielić jedną wartość
na stronę, a cały układ jest zapisywany razem z sesją.

Przycisk okna narzędzi na pasku uruchamia polecenie tego okna, więc przycisk,
którego funkcja jest wyłączona, albo okno TODO dla pliku bez dopasowań mówi na
pasku stanu, dlaczego się nie otwiera. Okno widoczne na ekranie chowa się po
kliknięciu jego przycisku, a każde polecenie Okno narzędzi (łącznie z Dziennikiem Git i
oknami narzędzi budowania) chowa swoje okno po ponownym uruchomieniu. Podpowiedź
przycisku podąża za tytułem jego okna.

**Ustawienia → Okna narzędzi** wyświetla okna w grupach **Lewa**, **Prawa** i
**Dół**, w kolejności, w jakiej ich przyciski stoją na każdym pasku. Każdy
wiersz ma przełącznik, który pokazuje lub ukrywa przycisk okna na pasku, stronę,
po której okno jest zadokowane, oraz ▲ ▼ do przesunięcia go o jedno miejsce
wśród przycisków widocznych po tej stronie; lista podąża za każdą zmianą. Stronę
ukrytego okna też można ustawić. Okno, którego funkcja jest wyłączona (Projekt,
Commit, Notatki osobiste, Problemy, Debugowanie), ma wyszarzony wiersz ze
wskazaniem strony Ustawień, która ją włącza. Wiersz **Układ** mówi, że układ
jest zapisywany dla każdego projektu (lub dla każdego okna, gdy żaden projekt
nie jest otwarty), więc inne projekty zachowują swoje, i że **Przywróć domyślne**
go nie zmienia. Jego przycisk **Przywróć układ domyślny** umieszcza każde okno z
powrotem po jego własnej stronie, widoczne lub ukryte jak po świeżej instalacji,
w domyślnej kolejności; najpierw pyta, chyba że układ już jest domyślny.

![Ustawienia na stronie Okna narzędzi: wiersz Układ z Przywróć układ domyślny, a pod nim okna wymienione w grupach Lewa i Prawa, każdy wiersz z przełącznikiem, menu strony i strzałkami w górę i w dół](/screenshots/docs/settings-tool-windows.png "Ustawienia → Okna narzędzi: pokaż lub ukryj przycisk każdego okna, wybierz jego stronę i ustal kolejność na paskach.")

## Strona powitalna

Gdy nie ma sesji do przywrócenia, Editora otwiera **stronę powitalną**
(prawdziwą kartę). Otworzysz ją ponownie z **Pomoc → Ekran powitalny**
(`view.welcome`). Od góry do dołu zawiera:

![Karta powitalna z logo Editory, listą Start (Nowy plik, Otwórz plik, Otwórz folder jako projekt, Klonuj repozytorium Git, Paleta poleceń) ze skrótami oraz listami Ostatnie projekty i Ostatnie pliki](/screenshots/docs/welcome.png "Strona powitalna z otwartym obok oknem narzędzi Projekt.")

- **Start**: Nowy plik, Otwórz plik, Otwórz folder (jako projekt), Klonuj
  repozytorium Git i Paleta poleceń, każde ze swoim skrótem, gdy mapa klawiszy
  go przypisuje.
- **Ostatnie projekty**, od najnowszych. Wybranie projektu otwiera jego okno lub
  przenosi do niego fokus. Projekt, którego folder już nie istnieje, jest
  pomijany.
- **Ostatnie pliki**. Każdy wiersz pokazuje nazwę pliku, projekt, do którego
  należy (lub host pliku zdalnego), oraz jego folder: względem projektu albo
  zaczynający się od `~`. Długi folder jest skracany od początku. Kliknij wiersz
  prawym przyciskiem, aby skopiować jego ścieżkę lub usunąć go z listy.
- **Witryny zdalne**: zapisane witryny SFTP; wybranie jednej otwiera
  wypełniony formularz połączenia.
- **Dostosuj**: bieżąca mapa klawiszy i motyw; kliknij jedno z nich, aby je
  zmienić. Przy mapie klawiszy Emacs objaśnia też notację (`C-` to Ctrl, `M-` to Alt).
  Przy pierwszym uruchomieniu, zanim pojawią się jakiekolwiek ostatnie
  elementy, ten blok stoi tuż pod Start.
- **Pomoc**: Dokumentacja, Co nowego (informacje o wydaniu wersji, której
  używasz) i Doctor.

Pierwszych dziewięć projektów i plików jest ponumerowanych: naciśnij
**1**–**9**, aby otworzyć jeden z nich. Gdy strona się otwiera, fokus ma
pierwszy wpis, więc Enter go otwiera. Długie listy pokazują pięć wpisów i link
„Pokaż jeszcze N”.

Zamknięcie ostatniej karty nie przywraca strony powitalnej. Obszar edytora
pokazuje zamiast tego krótką listę (Otwórz plik, Otwórz folder, Paleta poleceń,
Ekran powitalny) z ich skrótami.

## Tryby skupienia

- **Tryb Zen** ukrywa elementy interfejsu, aby nic nie rozpraszało podczas
  pisania, z małym unoszącym się przyciskiem „Z” do wyjścia. Przełączysz go z
  palety (`view.toggleZen`), klawiszem `C-c z`,
  albo uruchamiając Editorę z flagą `--zen`.
- **Tryb eksperta** to lżejszy tryb skupienia niż Zen: usuwa tylko obramowanie
  okna (pasek menu, pasek narzędzi, pasek kart, ścieżkę nawigacyjną, paski
  okien narzędzi, prowadnice białych znaków), ale **zachowuje pełny widok
  edytora**, numery wierszy, pasek stanu, minimapę, linijki, prowadnice wcięć i
  wyróżnienie bieżącego wiersza, więc nie tracisz orientacji. Przełączysz go z
  palety (`view.toggleExpert`), klawiszem `C-c C-e`, w Ustawienia → Interfejs → Tryby,
  unoszącym się przyciskiem „E” albo flagą `--expert`. Tryby eksperta i Zen
  wykluczają się wzajemnie i, tak jak Zen, tryb eksperta działa dla
  pojedynczego okna i nigdy nie zmienia zapisanych ustawień.
  Gdy pasek menu jest scalony z paskiem tytułu, znikają tylko menu; tytuł okna
  i przyciski zostają. Polecenia pozostają pod swoimi klawiszami i w palecie.
- **Tryb uproszczonego interfejsu** ogranicza edytor do tego, co niezbędne:
  ukrywa dodatkowe grupy paska narzędzi, pasek okien narzędzi, ścieżkę
  nawigacyjną, margines i minimapę oraz wyłącza cięższe funkcje (LSP,
  debugowanie, Git, wiele kursorów), dając spokojną powierzchnię. Przełączysz go
  w Ustawienia → Interfejs → Tryby, przyciskiem paska narzędzi na prawym końcu
  obok Ustawień (nigdy nie przechodzi do menu przepełnienia), z palety
  (`view.toggleSimpleMode`) albo flagą `--simple` (tylko na bieżącą sesję).
  Wyłączenie
  przywraca wszystko.

  **Zachowuje pasek menu**, ograniczony do menu Plik, Edycja, Znajdź, Widok i
  Pomoc: menu funkcji wyłączanych przez ten tryb (analiza kodu, uruchamianie i
  debugowanie, kontrola wersji, okna narzędzi) są usuwane. Ograniczone menu
  Widok zachowuje przełącznik trybu uproszczonego interfejsu, więc możesz
  opuścić ten tryb tą samą drogą, którą do niego wszedłeś.

  Menu kontekstowe są przycinane w ten sam sposób:

  - **Karta:** Zapisz, Zapisz jako, Zaszyfruj… (Zablokuj plik na zaszyfrowanym
    pliku), Drukuj, Eksportuj do PDF, Zamknij, Zamknij pozostałe karty, Zamknij
    wszystkie karty, Pokaż na Mapie (gdy projekty są włączone), Pokaż w
    menedżerze plików, Kopiuj ścieżkę i Zmień nazwę. Odepnij kartę zostaje na
    karcie, która była wcześniej przypięta.
  - **Edytor:** Komentuj / odkomentuj, sugestie pisowni, Wytnij, Kopiuj,
    Wklej, Cofnij, Ponów, Zaznacz wszystko, Drukuj i Eksportuj do PDF.
  - **Drzewo projektu:** Nowy (plik lub folder), Zmień nazwę, Cofnij
    przeniesienie, Usuń, Pokaż na Mapie i Pokaż w menedżerze plików.
  - **Podgląd** (Markdown, Typst, Markwhen, diagramy): działania kopiowania,
    Przejdź do wiersza źródła, Powiększ, Eksportuj do PDF i Drukuj. Kopiuj jako
    HTML i pozostałe formaty eksportu są ukryte.

  Git, Historia lokalna, działania porównywania, Otwórz terminal, Przypnij,
  zakładki i notatki, Narzędzia zewnętrzne i elementy wtyczek oraz podmenu
  Uruchamianie, Debugowanie, serwera języka, budowania, AI, Markdown i Typst są
  pomijane. Wyłączenie trybu uproszczonego przywraca każdy wpis.

## Obramowanie okna

Każdy rząd obramowania można ukryć osobno w **Ustawienia → Interfejs →
Obramowanie okna**: pasek menu, pasek narzędzi, pasek stanu, pasek kart, ścieżkę
nawigacyjną i pasek okien narzędzi. (Ukrycie paska okien narzędzi ukrywa
przycisk każdego okna narzędzi, niezależnie od tego, co mówi strona Okna
narzędzi; okna nadal otwierają się ze swoich skrótów klawiszowych i z palety).

**Scal pasek menu z paskiem tytułu** idzie o krok dalej: okno jest rysowane bez
systemowego paska tytułu, a menu, tytuł okna i przyciski systemowe dzielą ten
jeden rząd, co oddaje edytorowi cały pasek miejsca w pionie. Minimalizacja,
maksymalizacja, zamykanie, przeciąganie okna, maksymalizacja dwukrotnym
kliknięciem, zmiana rozmiaru za krawędź i przyciąganie pozostają własnymi
mechanizmami platformy; zmienia się tylko położenie menu. Okno można przeciągać
za
tytuł pośrodku paska, a także za jego puste części.

Ta opcja jest **domyślnie włączona** i **zaczyna obowiązywać po ponownym
uruchomieniu**, bo styl okna jest ustalany, gdy tylko okno zostanie pokazane.
Wyłącz ją, aby mieć systemowy pasek tytułu z paskiem menu pod nim. **Tylko
Linux i Windows:** w
macOS menu znajdują się w systemowym pasku menu, więc pole wyboru jest
wyłączone, z uwagą wyjaśniającą dlaczego. Dostępna też w palecie jako `view.toggleExtendedWindow`.

**Ścieżka nawigacyjna** znajduje się bezpośrednio pod obszarem edytora i jest
tak szeroka jak edytor. Folder domowy zapisuje jako pojedynczy element `~`,
który nadal tam prowadzi. W pliku Markdown jest przedłużana o ścieżkę
nagłówków przy
kursorze.

Na **pasku stanu** wcięcie, końce wierszy i kodowanie tworzą jeden segment
(`Tab 4 · LF · UTF-8`). Każda część jest osobnym celem kliknięcia, z własną
podpowiedzią i poleceniem, a segment pojawia się tylko wtedy, gdy otwarty jest
plik. W
pliku Python, który miesza tabulacje i spacje w sposób odrzucany przez Python,
część wcięcia brzmi
`Tab 4 · mixed indent` w kolorze ostrzeżenia (zobacz
[Edycja](/docs/editing#python)). Kodowanie
jest rysowane w kolorze ostrzeżenia, gdy Editora musiała je zgadnąć; zobacz
[Kodowanie plików](/docs/workspace#file-encodings). Plik, którego
wiersze nie kończą się wszystkie tak samo, pokazuje **Mieszane** z dominującym
zakończeniem, na przykład `Mixed (LF)`; zobacz
[Pliki z mieszanymi końcami wierszy](/docs/editorconfig#files-with-mixed-line-endings).

### Pasek narzędzi

**Ustawienia → Pasek narzędzi** dodaje, usuwa i zmienia kolejność ikon; kliknij
pasek narzędzi prawym przyciskiem i wybierz *Dostosuj pasek narzędzi…*, aby
przeciągać je bezpośrednio na pasku (przeciągnij ikonę poza pasek, aby ją
usunąć). *Przywróć układ domyślny* przywraca pasek do pierwotnego stanu.

Pasek to dwa kontenery w jednym rzędzie. **Grupa ikon** to część, którą
dostosowujesz, i to ona zwija się do szewronu przepełnienia, gdy okno robi się
wąskie. **Końcówka** jest przypięta do prawego końca i nigdy się nie przepełnia,
więc wąskie okno nie może ukryć kontrolki, która rozpoczyna uruchomienie.
Zawiera selektor konfiguracji uruchamiania z przyciskami Uruchom, Debuguj i
Zatrzymaj, przełącznik projektów, Otwórz folder, plakietki budowania i
Ustawienia. Selektor i jego przyciski Uruchom, Debuguj i Zatrzymaj nie są
elementami, które można przeciągać w Ustawienia → Pasek narzędzi.

Przycisk, którego polecenie nie może zadziałać (Zapisz jako bez pliku na
pierwszym planie, Commit poza repozytorium), jest wyszarzony, tak jak jego
wiersz w menu. Każdy przycisk nosi nazwę swojego polecenia, z klawiszem w
podpowiedzi, a Tab przechodzi przez przyciski paska.

**Ostatnie pliki są w grupie ikon**, między Zapisz jako a Cofnij, i można je
przeciągnąć gdzie indziej lub usunąć jak każdą inną ikonę.

Jego lista rozwijana jest tak szeroka jak najdłuższa nazwa pliku, do pewnego
limitu, a etykieta projektu każdego pliku jest wyrównana w jednej kolumnie.
Najedź na wiersz, aby zobaczyć pełną ścieżkę pliku. Ikona kosza w wierszu pyta
przed usunięciem tego pliku z listy, a pytanie pokazuje pełną ścieżkę, więc
łatwo odróżnić dwa pliki o tej samej nazwie.

Wycinanie, kopiowanie i wklejanie nie są w układzie domyślnym. To elementy
katalogu, które możesz przeciągnąć na pasek.
