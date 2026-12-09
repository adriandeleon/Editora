---
title: Historia lokalna
description: "Każdy zapis przechowywany na twoim komputerze, z etykietami, porównaniami z bieżącym tekstem, przywracaniem wersji lub usuniętego pliku oraz jej ograniczeniami."
source: 2168ead55f41
---

Część strony [Projekty, okna i pliki](/docs/workspace).

**Historia lokalna** z czasem zapisuje migawki twoich lokalnych plików, niezależnie od jakiejkolwiek
kontroli wersji, więc masz zabezpieczenie nawet poza Git. Rewizja jest
rejestrowana przy zapisie i przy autozapisie. Pierwszy zapis w sesji zachowuje też
tekst, który plik zawierał wcześniej, wyświetlany jako *Przed pierwszym zapisem*, więc wersja, od której
zaczynasz, także jest w historii; późniejszy zapis, który zastanie plik zmieniony
przez coś innego, zachowuje tamtą wersję jako *Zmiana zewnętrzna*. Zapis, który niczego
nie zmienia, nie dodaje rewizji, a autozapisy w odstępie krótszym niż pięć minut łączą się
w jeden, więc ich seria nie wypycha wcześniejszych rewizji.
[Zaszyfrowane pliki](/docs/encrypted-files) nie dostają rewizji: ich tekst pozostaje poza
historią.

Editora zachowuje też tekst pliku, zanim cokolwiek innego go zastąpi lub usunie,
a każdy wiersz mówi dlaczego:

| Wiersz | Kiedy |
| --- | --- |
| *Zmiana zewnętrzna* | Przed ponownym wczytaniem karty, bo plik zmienił się na dysku, oraz zanim **Odszyfruj do pliku…** zastąpi istniejący plik |
| *Przed cofnięciem* | Zanim **Plik: Przywróć plik** lub **Otwórz ponownie z kodowaniem…** odrzuci niezapisane zmiany |
| *Przed zamianą w plikach* | Zanim Zamień w plikach albo **Aktualizuj wersje** Mavena przepisze plik, który nie jest otwarty |
| *Przed aktualizacją linków* | Zanim [aktualizacja linków Markdown](/docs/markdown) przepisze plik, który nie jest otwarty |
| *Przed zapisem agenta* | Zanim [agent AI](/docs/ai) zapisze plik, który nie jest otwarty |
| *Przed odpowiedzią HTTP* | Zanim wiersz `>>!` [klienta HTTP](/docs/http-client) zastąpi plik |
| *Przed przywróceniem* | Zanim przywrócenie z widoku folderu nadpisze plik |
| *Usunięto* | Zanim Editora usunie plik: z drzewa projektu, przez edycję serwera języka albo przez odrzucenie nieśledzonych plików w Git |
| *Przed ‹operacja› (bez cofania)* | Przed zbiorczą edycją w [pliku bez cofania](/docs/undo-history#files-without-undo) |

**Wycofanie** (Rollback) i **Odrzuć** w Git dla plików śledzonych także najpierw zachowują bieżący
tekst i są odrzucane, jeśli nie da się wykonać tej kopii. **Zapisz jako administrator**
zachowuje wersję, którą zastępuje, tak jak zwykły zapis.

Edycja serwera języka, która usuwa foldery, kopiuje najwyżej 200 ich plików.
Gdy usunęłaby więcej, Editora mówi, ile z nich zniknie bez kopii, i pyta
przed kontynuowaniem.

Wersje zastępowane przez zapis są przechowywane bez względu na rozmiar. Kopie wykonywane przed
usunięciem lub przywróceniem z widoku folderu obejmują pliki tekstowe do 5 MB: plik binarny
lub większy jest usuwany lub zastępowany bez kopii. Krok, który obiecuje
kopię (usunięcie, zapis agenta, odrzucenie w Git), wykonuje się bez niej, gdy
Historia lokalna jest wyłączona.

Okno narzędzi **Historia lokalna** wyświetla rewizje aktywnego pliku, od najnowszych,
pod nagłówkami dni. Każdy wiersz pokazuje swoją etykietę, jeśli ją ma, godzinę
i powód zarejestrowania; rozmiar i pełna data są w podpowiedzi. Najnowszy
wiersz jest oznaczony jako *Bieżąca*, gdy jest równy tekstowi w edytorze, a jako *Najnowsza*,
gdy edytor poszedł dalej (niezapisane zmiany, cofnięcie lub przywrócenie starszego
wiersza). Gdy przełączysz się na kartę bez pliku, taką jak porównanie lub terminal,
okno usuwa się z drogi i wraca przy następnej karcie, która ma plik lokalny.

| Działanie | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Pokaż lub ukryj Historię lokalną | `tool.fileHistory` | `M-g l` | CUA, Sublime Text, VS Code, IntelliJ: Alt+Shift+H (⌃⌘H w macOS) |
| Pokaż historię bieżącego pliku (pozostawia okno otwarte) | `history.showActiveFile` | (paleta) | — |
| Nadaj etykietę | `history.putLabel` | (paleta) | — |
| Ostatnie zmiany | `history.recentChanges` | (paleta) | — |
| Włącz lub wyłącz Historię lokalną | `view.toggleLocalHistory` | (paleta) | — |

![Okno narzędzi Historia lokalna obok pliku Java: rewizje pliku od najnowszych pod nagłówkami dni, każda z godziną i powodem, zaznaczona pokazana jako porównanie obok siebie z bieżącym tekstem, z przyciskiem Przywróć](/screenshots/features/local-file-history.png "Historia lokalna: każdy zapis i autozapis pliku, każdy o jedno porównanie stąd.")

**Git ▸ Historia lokalna** zawiera okno narzędzi, **Nadaj etykietę…** i **Ostatnie
zmiany…**, a *Pokaż Historię lokalną* jest w menu kontekstowym karty i w
drzewie projektu. Historię lokalną włącza się
w **Ustawienia → Obszar roboczy → Historia lokalna** (*Włącz historię lokalną*). Dziennik Git
dla pojedynczego pliku to osobne polecenie, [Pokaż historię Git](/docs/git#git-log).

Zaznacz rewizję, aby zobaczyć porównanie obok siebie z bieżącym plikiem; porównanie
podąża za zmianami, które wprowadzasz w edytorze. **Ignoruj białe znaki**
(`history.toggleIgnoreWhitespace`) porównuje wiersze bez ich odstępów, a
**Wyróżnij słowa** (`history.toggleHighlightWords`) zaznacza zmienione słowa
wewnątrz zmienionych wierszy. **Przywróć** zastępuje tekst pliku tą rewizją,
albo użyj **strzałek zastosowania, aby skopiować pojedyncze fragmenty** z powrotem. Tak czy inaczej
zmiana trafia do otwartej karty jako edycja, którą można cofnąć, a nic nie jest zapisywane na
dysku, dopóki nie zapiszesz; cofnięcie przywraca to, co zastąpiło przywrócenie. Przywróć pyta
najpierw tylko wtedy, gdy karta ma niezapisane zmiany.

| Klawisz | Wynik |
| --- | --- |
| `Enter` | Przejście do porównania zaznaczonej rewizji |
| `F2` | Ustawienie lub edycja etykiety rewizji |
| `F5` | Ponowne wczytanie listy (`history.refresh`) |
| Klawisz menu lub `Shift+F10` | Otwarcie menu wiersza (*Przywróć tę wersję*, *Ustaw etykietę…*) |
| `Tab` | Opuszczenie porównania na rzecz filtra i listy |
| `Escape` | Wyczyszczenie wpisanego filtra, a potem powrót do edytora |

Pozycje menu wiersza są też poleceniami, dla zaznaczonego wiersza:
`history.restoreSelected` i `history.labelSelected`.

Odzwierciedla więcej z Historii lokalnej IntelliJ:

- **Nazwane migawki** przez *Nadaj etykietę* (`history.putLabel`), pokazywane pogrubione na
  liście, nawet gdy zawartość się nie zmieniła.
- **Filtr** listy rewizji, który dopasowuje słowa pokazywane w wierszach
  (etykietę, powód, godzinę i dzień), oraz selektor **Ostatnie zmiany**
  (`history.recentChanges`) z najnowszymi rewizjami projektu okna
  (w oknie bez projektu: każdego pliku). Wybranie jednej ją otwiera; dla
  usuniętego pliku otwiera widok folderu z zaznaczoną tą rewizją.
- **Widok folderu**: kliknij folder w drzewie projektu prawym przyciskiem i wybierz *Pokaż
  Historię lokalną*, aby wyświetlić każdy plik pod nim, który ma historię, z **usuniętymi
  plikami przekreślonymi i oznaczonymi plakietką**, oraz filtrem, który dopasowuje nazwę pliku albo
  etykietę, powód lub godzinę rewizji. F2 (lub menu wiersza) ustawia etykietę
  rewizji, a Delete na wierszu pliku usuwa historię tego pliku po zapytaniu.
  Zaznaczenie rewizji pokazuje jej porównanie, a Enter lub **Przywróć** przywraca ją,
  odtwarzając usunięty plik; plik, który nadal istnieje, pyta, zanim zostanie
  nadpisany, a plik otwarty w dowolnym oknie jest przywracany do swojej karty w tym oknie.
  Widok pozostaje otwarty i zachowuje twoje miejsce, gdy przywracasz kilka plików, a
  menu wiersza pliku ma *Usuń historię…* dla tego jednego pliku
  (`localHistory.purgeSelectedFile`). *Historia lokalna: Wróć do bieżącego pliku*
  (`history.backToFile`) go opuszcza. Usunięcie pliku tekstowego do 5 MB w
  Editorze najpierw zapisuje jego migawkę, niezależnie od tego, czy go otwierałeś, więc
  przypadkowe usunięcie da się odwrócić.
- Historia **podąża za plikiem**. Zmiana nazwy lub przeniesienie pliku z drzewa projektu
  zachowuje jego rewizje, a plik utworzony przez **Zapisz jako** zaczyna z kopią
  historii oryginału, ze wszystkich okien, gdy tylko zostanie zarejestrowany jego pierwszy zapis
  (oryginał zachowuje własną). Kopia współdzieli przechowywaną zawartość, więc nic
  nie dodaje do rozmiaru projektu.
- **Trwałe usuwanie historii**: *Historia lokalna: Usuń historię bieżącego
  pliku…* (`localHistory.purgeFile`) i *Historia lokalna: Usuń historię
  projektu…* (`localHistory.purgeProject`) trwale usuwają migawki, z
  zapisów wszystkich okien, po potwierdzeniu, które podaje, ile migawek
  zniknie. Gdy kopia z Zapisz jako współdzieli część migawek pliku, pytanie
  proponuje usunięcie także współdzielonych migawek tych kopii. Jeśli zawartość nie może
  od razu zniknąć z dysku, pasek stanu mówi dlaczego: inna uruchomiona Editora
  współdzieli konfigurację, kopia zapasowa indeksu nadal ją wymienia albo indeksowi
  historii nie można jeszcze ufać.

Przywróć sprawdza poprawność przechowywanej rewizji i weryfikuje, że plik nie
zmienił się w trakcie jej wczytywania. Jeśli któraś kontrola się nie powiedzie, bieżący plik i zawartość
edytora pozostają nietknięte, a pasek stanu mówi, która kontrola zawiodła.
Przywrócenie z widoku folderu, które nadpisuje plik na dysku, najpierw zapisuje kopię
tego, co zastępuje (*Przed przywróceniem*).

Historia lokalna pliku jest taka sama w każdym oknie, niezależnie od tego, okno którego projektu
ją zarejestrowało, a otwarty panel podąża za zapisami, etykietami i usunięciami wykonanymi w
innym oknie.

Migawki są deduplikowane według zawartości i przechowywane w kompresji gzip w folderze
konfiguracji, a przycinane według konfigurowalnych limitów (**Ustawienia → Obszar roboczy → Historia lokalna**
albo trzy polecenia):

| Limit | Polecenie | Domyślnie |
| --- | --- | --- |
| Maks. rewizji na plik | `history.setMaxPerFile` | 50 |
| Maks. wiek w dniach; 0 oznacza brak limitu wieku | `history.setMaxAgeDays` | 30 |
| Maks. rozmiar na projekt, w MB nieskompresowanego tekstu | `history.setMaxTotalMb` | 50 |

Limit rozmiaru dotyczy każdego projektu i liczy raz zawartość współdzieloną przez kilka
rewizji. Gdy projekt go przekracza, plik powyżej swojego sprawiedliwego udziału najpierw traci
własne starsze rewizje, więc jeden duży plik nie wypycha historii pozostałych plików,
nawet gdy same duże pliki przekraczają limit. Limit jest
miękki: najnowsza rewizja pliku, rewizje z etykietą i kopie wykonane przed
usunięciem nigdy nie są usuwane z powodu rozmiaru. Rewizje z etykietą i kopie wykonane przed
usunięciem nie liczą się też do limitu rewizji na plik i, razem z najnowszą rewizją
pliku, przetrwają limit wieku: są przechowywane sześć razy dłużej (co
najmniej 180 dni). Obniżenie limitu najpierw pyta, gdy usunęłoby istniejącą
historię, podając, ile migawek z ilu plików zniknie. Historia lokalna jest domyślnie włączona,
tylko lokalna i wyłączona w trybie uproszczonego interfejsu.
