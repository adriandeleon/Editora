---
title: Projekty, okna i pliki
description: "Projekty i wiele okien, drzewo Projekt, karty, zapisywanie i przywracanie, kodowania plików oraz wykrywanie zmian z zewnątrz."
source: d74d636e5b0a
---

**Na tej stronie:** [Projekty](#projects) · [Mapa projektu](#project-map) ·
[Zakładanie projektu z szablonu](#starting-a-project-from-a-template) ·
[Ustawienia, które projekt może zatwierdzić](#settings-a-project-can-commit) ·
[Wiele okien](#multiple-windows) · [Karty](#tabs) ·
[Zapisywanie i przywracanie](#saving-and-reverting) ·
[Kodowania plików](#file-encodings) ·
[Wykrywanie zmian z zewnątrz](#external-change-detection). Grupy edytorów, okna
narzędzi i tryby skupienia są opisane na stronie [Układ, okna i tryby skupienia](/docs/workspace-layout);
[Historia lokalna](/docs/local-history) i [Zaufane foldery](/docs/trusted-folders)
mają własne strony.

## Projekty

Projekt to obszar roboczy z jednym folderem w stylu VS Code: folder główny oraz jego
**własna zapisana sesja** (otwarte pliki z kursorami i przypięciami, aktywna karta, zwinięcia,
układ grup edytorów i układ okien narzędzi). Projekty są **domyślnie włączone**;
Ustawienia → Obszar roboczy je wyłącza.

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Otwarcie folderu jako projektu | `project.open` | `C-x C-p` |
| Przełączenie projektu | `project.switch` | `C-x p` |
| Nowy projekt z szablonu | `project.newFromTemplate` | (paleta) |
| Edycja ustawień tego projektu | `project.editSettings` | (paleta) |

W [wyszukiwarce plików](/docs/navigation#the-file-finder) (`C-x C-f`) `C-d`
także otwiera podświetlony folder jako projekt.

Okno narzędzi **Projekt** pokazuje drzewo folderów z nawigacją klawiaturą,
filtrem, który przeszukuje cały projekt według nazwy pliku, ikonami dla typów plików oraz
działaniami w menu kontekstowym: nowy plik, **nowy folder**, nowy z szablonu, zmiana nazwy, pokazanie,
**Pokaż na Mapie**, otwarcie terminala, Pokaż Historię lokalną oraz dodanie do poczekalni / przywrócenie w Git. Menu
folderu ma też **Znajdź w folderze…** oraz Git ▸ **Pokaż historię Git**.
Pisanie w filtrze podświetla pierwsze dopasowanie, więc Enter je otwiera, a strzałka w dół
przechodzi od niego dalej. **Folder główny projektu ma własne menu** (bez
zmiany nazwy, aby nie dało się przenieść całego projektu).

Filtr przeszukuje każdy plik projektu, niezależnie od głębokości, i nigdy nie wyświetla
`.git`. Ścieżka taka jak `core/v1/types.go` zawęża popularną nazwę. Szukaj
wszędzie, wyszukiwanie Mapy projektu i filtr drzewa współdzielą jedną listę
plików projektu, aktualizowaną w trakcie pracy, i szeregują dopasowania tak samo:
najpierw nazwa tak, jak ją wpisano, potem własne źródła projektu, potem kod dołączony do repozytorium,
potem testy. Dzięki temu każde z nich jako pierwszy znajduje ten sam plik.
Z klawiatury **F2** zmienia nazwę, a **Delete** usuwa zaznaczony plik, a
**klawisz Menu** lub **Shift+F10** otwiera menu kontekstowe zaznaczonego wiersza (także w
oknach narzędzi Zakładki, Notatki osobiste, TODO, Dziennik Git i Struktura). Zmiana nazwy lub
przeniesienie pliku albo folderu zachowuje jego zakładki, notatki osobiste, punkty przerwania, stan
zwinięć i inne ustawienia dla pliku.
Zakładki i notatki należą do projektu. Zamknięcie projektu przywraca
globalną sesję bez projektu.

Folder na innym komputerze też może być projektem: połączenie z nim przez SFTP
otwiera go jako projekt we własnym oknie. Zobacz
[Foldery zdalne jako projekty](/docs/remote#remote-folders-as-projects).

**Usuń** przenosi pliki do kosza systemowego w systemach Linux i macOS, a
potwierdzenie mówi, co się stanie. Windows usuwa trwale, podobnie jak każdy
plik, którego kosz nie przyjmie; trwałe usunięcie pyta z **Anuluj** jako
przyciskiem domyślnym.

Zaznacz kilka plików i folderów w drzewie kliknięciem z Ctrl/Cmd i Shift, i
przeciągnij je na folder, aby je przenieść; otwarte karty podążają za nową ścieżką. Konflikt
nazw jest pomijany zamiast nadpisywany, a folderu nie można przenieść do
jego własnego poddrzewa. Przeciągnięcie pojedynczego pliku przenosi go od razu; przeciągnięcie **folderu** lub
**kilku elementów** najpierw pyta. **Cofnij przeniesienie** w menu kontekstowym drzewa przywraca
ostatnie przeniesienie przeciąganiem. **Usuń** działa na całe zaznaczenie naraz: niezapisane pliki
dostają jedną decyzję Zapisz/Odrzuć/Anuluj przed rozpoczęciem, a Editora zapisuje
w Historii lokalnej kopię każdego pliku tekstowego (do 5 MB), zanim cokolwiek usunie.

Pliki otwarte w dowolnej karcie edytora mają w drzewie znacznik w kolorze akcentu; aktywny plik
ma mocniejszy znacznik. Menu pliku lub folderu może też bezpośrednio dodać zakładkę w pierwszym wierszu
lub notatkę osobistą, a zwarte wskaźniki pokazują obie adnotacje.

Gdy żaden projekt nie jest otwarty, okno narzędzi Projekt staje się przeglądarką
**Bieżący folder** zakorzenioną w folderze nadrzędnym aktywnego pliku i
podąża za kartą z fokusem, gdy przełączasz pliki. Okno [Mapy projektu](/docs/project-map)
za nim nie podąża: zostaje przy folderze, na którym je otwarto.

### Mapa projektu

**Mapa projektu** pokazuje projekt na przestrzennym płótnie we własnym
oknie: kolumny folderów w stylu Millera, strukturę pliku oraz karty kodu tylko do odczytu,
które obok mapy odpowiadają na Przejdź do definicji, Znajdź użycia i inne pytania o kod.
Otwórz ją przyciskiem **Mapa** obok pola wyszukiwania okna narzędzi Projekt,
klawiszami `Alt+Shift+1` (`⇧⌘1` w macOS, `C-c o m` w Emacs) albo poleceniem
`project.toggleMapView`. Cały przewodnik znajdziesz na stronie [Mapa projektu](/docs/project-map).

### Zakładanie projektu z szablonu

**Nowy projekt z szablonu** (`project.newFromTemplate`) tworzy nowy folder
z szablonu wieloplikowego i otwiera go jako projekt we własnym oknie; zobacz
[Zakładanie projektu](/docs/snippets-templates#starting-a-project).

### Ustawienia, które projekt może zatwierdzić

Projekt może zawierać plik `.editora/settings.json` z wartościami, które nadpisują
twoje własne dla każdego, kto otworzy ten projekt, więc podróżują razem z repozytorium:

- sposób edycji jego plików: styl wcięć, rozmiar tabulacji, linijki (także według języka),
  zawijanie dla kodu i dla prozy, przycinanie końcowych białych znaków i kończenie
  plików znakiem nowego wiersza przy zapisie oraz język sprawdzania pisowni;
- polecenie, które uruchamia każde narzędzie budowania, oraz program debuggerów Java, Python i
  JavaScript;
- **który serwer języka uruchamiać dla danego języka i czy w ogóle go uruchamiać**, oraz
  opcje serwera Bash, takie jak argumenty ShellCheck i styl shfmt
  (zobacz [Opcje serwera Bash](/docs/shell#bash-server-options)).

Jedno repozytorium może wtedy używać wcięć dwiema spacjami i serwera języka z JDK 17,
a inne tabulatorów i JDK 25, i nikt nie musi przełączać
globalnej preferencji przy przechodzeniu między nimi.

Wartości obowiązują dopiero wtedy, gdy folder jest zaufany: uruchom *Projekt: Zaufaj
ustawieniom tego projektu* (`lsp.trustProjectSettings`) albo użyj **Zaufaj folderowi…** w
Ustawieniach. Reguły `.editorconfig` pliku nadal mają pierwszeństwo przed
wartościami projektu.

W oknie projektu Ustawienia mają u góry przełącznik **Edytuj ustawienia dla Wszystkie projekty | Ten projekt: nazwa**.
Wybierz **Ten projekt** (tytuł okna podaje wtedy także nazwę
projektu), aby zmieniać wartości projektu w tych samych wierszach, których używasz dla
swoich; zmiana jest zapisywana do `.editora/settings.json`. W **Wszystkie projekty** wiersz,
który ustawia projekt, mówi „Nadpisane przez ten projekt”, a w **Ten projekt** mówi
„Ustawione dla tego projektu” i oferuje **Użyj mojego ustawienia**.

**Projekt: Edytuj ustawienia projektu…** (`project.editSettings`) tworzy plik
z przykładem i go otwiera. Wygląd, mapa klawiszy i czcionki pozostają osobiste,
ponieważ pobranie repozytorium nie powinno przestawiać czyjegoś edytora.
Pełna lista, klucze pliku i zasady zaufania są w
[Konfiguracji](/docs/configuration#inside-a-project). Konfiguracje uruchamiania mają
własny współdzielony plik, opisany w [Uruchamianiu i debugowaniu](/docs/run-debug).

## Wiele okien

Gdy projekty są włączone, **każdy projekt otwiera się we własnym oknie**, z własnymi
kartami, oknami narzędzi i sesją. Selektor projektu w oknie działa jak przełącznik
okien: wybranie projektu przenosi fokus do jego okna lub je otwiera. Zestaw otwartych
okien jest zapamiętywany i przywracany przy następnym uruchomieniu. Przy wyłączonych projektach
Editora pozostaje jednym oknem.

Wszystko w oknie działa na projekt tego okna, niezależnie od tego, którego okna używałeś
ostatnio: Git, *Projekt: Edytuj ustawienia projektu…*, eksport i import konfiguracji
uruchamiania, miejsce, w którym proponowany jest nowy plik, i miejsce, od którego zaczyna wyszukiwarka plików,
`${projectName}` szablonu, zmienne fragmentów kodu takie jak `$WORKSPACE_FOLDER`, folder
roboczy agenta AI oraz znajdowanie plików ze śladu stosu. Ostatni
plik należący do innego otwartego projektu otwiera się w oknie tego projektu.

Ponowne uruchomienie Editory, gdy już działa, przekazuje uruchomienie działającemu
edytorowi zamiast startować drugi proces. Uruchom z `--new-instance`, gdy
chcesz osobny; zobacz [Wiersz poleceń](/docs/cli).

## Karty

Karty można przeciągać, aby zmienić ich kolejność, i można je **przypinać**. Pasek kart,
przełącznik i selektor Otwarte pliki pokazują ten sam znacznik niezapisanego pliku. Zamknij
ostatnią kartę, a edytor zostanie pusty (nie tworzy ponownie bufora bez
tytułu). Dwa otwarte pliki o tej samej nazwie pokazują w karcie swój folder
(`pom.xml · core`, `pom.xml · web`); przyrostek pojawia się, gdy otwiera się drugi,
i znika, gdy się zamyka.

Karty obrazów, PDF i hex są kartami jak każde inne: ich menu kontekstowe ma
Zamknij, Zamknij pozostałe karty, Zamknij wszystkie karty, Zamknij niezmodyfikowane karty, Zamknij karty
po lewej i po prawej, Pokaż na Mapie, Pokaż w menedżerze plików, Otwórz terminal tutaj,
Kopiuj ścieżkę i Przypnij kartę, a przypięcie jest zachowywane po ponownym uruchomieniu. Diff, przegląd pull
requesta, podgląd Markdown, terminal przeniesiony do edytora, ekran powitalny i Doctor
też mają wiersze Zamknij, po swoich własnych. Podpowiedź karty to pełna ścieżka pliku,
a pod nią jego stan Git („Git: zmodyfikowany”, „Git: nieśledzony”), a karty obrazów, PDF
i hex są zabarwione według tego stanu tak jak karty edytora.

Plik, na który tylko *zerkasz*, na przykład przechodząc strzałkami przez selektor
albo podążając za definicją, trafia do jednej wielokrotnego użytku **karty podglądu**, pokazanej kursywą, więc
przeglądanie kosztuje jedną kartę, a nie jedną na każde spojrzenie. Edytowanie go albo otwarcie
go wprost czyni go stałym. Zobacz
[karty podglądu](/docs/code-navigation#preview-tabs).

Zamknąłeś kartę przez pomyłkę? **Bufor: Otwórz ponownie zamkniętą kartę** (`buffer.reopenClosed`)
przywraca plik, którego kartę zamknąłeś ostatnio, z kursorem tam, gdzie był.
Uruchom je ponownie, aby przywrócić poprzednią, do ostatnich 20 kart zamkniętych w oknie
podczas tej sesji. Plik usunięty w międzyczasie jest pomijany, a plik, który jest znowu
otwarty, po prostu dostaje fokus. Liczą się karty, które zamykasz sam (polecenie
zamknięcia, *Zamknij pozostałe* i inne zamknięcia z menu karty albo **×** karty), a nie
te, które znikają, gdy zamyka się okno lub przełączasz projekty, i przywraca ono
tylko pliki, nie karty diff ani podglądu; karta obrazu, PDF lub hex wraca w
przeglądarce, w której była. To `Ctrl+Shift+T` (`⇧⌘T` w macOS) w
mapach klawiszy VS Code, Sublime Text i CUA, i jest w menu **Plik**
pod Otwórz projekt. W IntelliJ IDEA `Ctrl+Shift+T` pozostaje Przejdź do testu, więc tam,
tak jak w mapie klawiszy Emacs, jest to polecenie palety.

## Zapisywanie i przywracanie

| Działanie | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Zapisanie każdego zmodyfikowanego pliku w oknie | `file.saveAll` | `C-x s` | VS Code: Ctrl+K S |
| Odrzucenie niezapisanych zmian i ponowne odczytanie pliku | `file.revert` | (paleta) | — |

Kolumna **Klawisz Emacs** to domyślna mapa klawiszy Emacs; **Inne mapy klawiszy** podaje
kombinacje, które przypisują mapy klawiszy CUA, Sublime Text, VS Code i IntelliJ IDEA (— gdy
żadna). W macOS używają one zwykle ⌘ zamiast Ctrl;
[spis skrótów klawiszowych](/keybindings) wymienia każdą mapę klawiszy.

**Plik: Zapisz wszystko** zapisuje każdy zmodyfikowany plik otwarty w oknie, we wszystkich jego
grupach edytorów, dokładnie tak, jak zrobiłoby to *Plik: Zapisz* dla każdego z nich, więc plik, który wymaga
uprawnień administratora, poprawki Markdown przy zapisie i sprawdzenie pliku zmienionego
na dysku mają zastosowanie. Bufory bez tytułu są pomijane. Po zakończeniu jeden wiersz na
pasku stanu podaje liczby: ile zapisano, ilu nie udało się zapisać i
ile buforów bez tytułu pominięto. W mapie klawiszy VS Code to `Ctrl+K S` (`⌥⌘S`
w macOS), a w menu **Plik** znajduje się pod Zapisz jako.

**Plik: Przywróć plik** ponownie odczytuje plik z dysku. Pyta najpierw tylko wtedy, gdy
odrzuciłoby to niezapisane zmiany, a [Historia lokalna](/docs/local-history)
zachowuje ich kopię. Kursor, pozycja przewinięcia i zwinięcia zostają tam, gdzie były,
a plik jest odczytywany w [kodowaniu dla niego wybranym](#file-encodings), jeśli takie jest. Bufor
bez tytułu lub plik, który już nie istnieje na dysku, nie ma do czego wrócić,
a pasek stanu o tym mówi. Jest w menu **Plik** pod Zapisz jako
administrator.

## Kodowania plików

Editora odczytuje plik jako UTF-8, chyba że znacznik kolejności bajtów lub reguła `charset` w
[`.editorconfig`](/docs/editorconfig) mówi inaczej. Plik, który nie jest poprawny w
tym kodowaniu, nadal się otwiera bez utraty bajtu: jest pokazywany przez
jednobajtowe kodowanie zastępcze (Windows-1252 lub ISO-8859-1), a pasek stanu rysuje jego
kodowanie **kolorem ostrzeżenia**, z podpowiedzią mówiącą, że prawdziwe kodowanie jest
nieznane. Dopóki nie otworzysz go ponownie w prawdziwym kodowaniu, plik odmawia zapisu, który
by go przekodował. Jeśli wpiszesz znak, którego kodowanie zastępcze nie może przechować,
pasek stanu podaje ten znak i jego wiersz, a plik można znowu zapisać
po jego usunięciu.

Kliknij kodowanie na pasku stanu (*Bufor: Zmień kodowanie…*,
`buffer.chooseEncoding`), aby je poprawić, albo użyj dwóch poleceń, które oferuje, z
palety:

| Działanie | Polecenie |
| --- | --- |
| Ponowne odczytanie pliku w innym kodowaniu | `buffer.reopenWithEncoding` |
| Wybór kodowania, w którym plik jest zapisywany | `buffer.saveWithEncoding` |

Lista stawia na początku około 45 popularnych kodowań, pogrupowanych według pisma (Unicode,
zachodnie, środkowoeuropejskie, cyrylica, greckie, tureckie, hebrajskie, arabskie, bałtyckie,
wietnamskie, tajskie, japońskie, chińskie, koreańskie i DOS), z Shift_JIS, EUC-JP,
ISO-2022-JP, GB18030, GBK, Big5, EUC-KR, windows-1251 i KOI8-R wśród nich,
a po nich każde inne dostępne kodowanie. Lista jest taka sama w każdym
systemie operacyjnym.

- **Otwórz ponownie z kodowaniem…** ponownie odczytuje plik z dysku w kodowaniu, które
  wybierzesz. Jeśli bajty nie są w nim poprawne, nic się nie zmienia, a pasek stanu
  podaje pierwszy wiersz i kolumnę, których nie dało się odczytać. Przy niezapisanych zmianach
  najpierw pyta, a Historia lokalna zachowuje ich kopię.
- **Zapisz z kodowaniem…** ustawia kodowanie, w którym plik jest zapisywany od następnego
  zapisu, bez względu na to, co mówi `.editorconfig`. Karta jest pokazywana jako zmodyfikowana, dopóki
  nie zapiszesz; wybranie kodowania, które plik już ma na dysku, czyni go znowu czystym.
  Jeśli tekst zawiera znak, którego kodowanie nie może przechować, polecenie odmawia
  i podaje ten znak i jego wiersz, a zapis, który później natrafi na taki znak,
  też odmawia, zamiast po cichu zapisać UTF-8. Plik, którego
  kodowania Editora nie potrafiła wykryć, najpierw otwórz ponownie we właściwym kodowaniu.

Wybrane kodowanie jest **zapamiętywane dla tego pliku**: jest używane przy następnym
otwarciu, po ponownym uruchomieniu i przy przywracaniu sesji, podąża za plikiem,
gdy zmieniasz jego nazwę, i działa też dla [plików zdalnych](/docs/remote). Jeśli
plik później przestanie być poprawny w tym kodowaniu, Editora zapomina ten wybór i
mówi o tym na pasku stanu. Kopia do odzyskiwania po awarii zachowuje wybór, który nie był
jeszcze zapisany.

Okno narzędzi **Informacje o pliku** (`tool.fileInformation`) pokazuje kodowanie
pliku.

Żadne z tych trzech nie ma domyślnego klawisza ani miejsca w menu **Plik**; sięgaj po nie
z paska stanu lub z palety i przypisz im klawisze w Ustawienia → Mapy klawiszy, jeśli
używasz ich często.

## Wykrywanie zmian z zewnątrz

Gdy plik zmieni się na dysku bez twojej wiedzy, Editora zauważa to przy uzyskaniu fokusu przez okno i przełączeniu
karty i proponuje ponowne wczytanie albo zachowanie twojej wersji. Gdy bufor ma niezapisane
edycje, komunikat o tym mówi, a **Zachowaj moją** jest domyślne, więc naciśnięcie Enter
zachowuje twoją wersję; bez niezapisanych edycji domyślne jest **Wczytaj ponownie**. Drzewo Projekt także
skanuje ponownie przy uzyskaniu fokusu, aby pokazać pliki dodane lub usunięte poza edytorem, zachowując
rozwinięte foldery i zaznaczenie, a zawartość folderu jest odczytywana na nowo za każdym razem, gdy go
otwierasz.

Plik **usunięty** poza Editorą zachowuje swoją kartę i tekst: karta jest oznaczona jako
niezapisana, pasek stanu mówi, że plik już nie istnieje na dysku, a autozapis
go nie odtwarza. Zapisz go sam, aby odtworzyć plik.

Folder [projektu zdalnego](/docs/remote) jest obserwowany na jego hoście, gdy ten host
[może uruchamiać polecenia](/docs/remote#allowing-a-host-to-run-commands), więc
`git pull` lub budowanie tam aktualizuje drzewo Projekt, Git, serwery języka i
otwarty plik, który się zmienił, tak jak dla folderu lokalnego. Host z `inotifywait`
zgłasza zmiany od razu; pozostałe są sprawdzane co kilka sekund.

Projekt, którego narzędzia działają w kontenerze, jest obserwowany tutaj, ponieważ folder
zamontowany przez bind mount należy do tego komputera. Projekt wewnątrz dystrybucji WSL jest obserwowany
z wnętrza dystrybucji, gdy jego narzędzia [tam działają](/docs/remote#outside-changes-in-wsl),
ponieważ Windows nie potrafi obserwować udziału `\\wsl.localhost`.

## Więcej o obszarze roboczym

- [Układ, okna i tryby skupienia](/docs/workspace-layout): grupy edytorów i dwa widoki pliku, układ okien narzędzi, ekran powitalny, tryby skupienia: Zen i tryb prostego interfejsu, oraz obramowanie okna i pasek narzędzi.
- [Historia lokalna](/docs/local-history): każdy zapis przechowywany na twoim komputerze, z etykietami, porównaniami z bieżącym tekstem, przywracaniem wersji lub usuniętego pliku oraz jej limitami.
- [Zaufane foldery](/docs/trusted-folders): o co Editora pyta, zanim uruchomi własny kod folderu: budowania, serwery języka, które wczytują budowanie projektu, i pobierane schematy.
