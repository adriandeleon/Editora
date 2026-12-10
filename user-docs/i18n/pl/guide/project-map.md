---
title: Mapa projektu
description: "Przeglądaj projekt jako kolumny na płótnie, oglądaj pliki w kartach podglądu, przeszukuj mapę i odnajduj drogę dzięki przeglądowi."
source: 6da82e76ffcf
---

Mapa projektu pokazuje projekt na przestrzennym płótnie, w **osobnym
oknie**: jedna kolumna na folder, za nią struktura pliku, oraz karty kodu tylko do
odczytu, które obok mapy odpowiadają na pytania edytora o kod.
[Okno narzędzi Projekt](/docs/workspace#projects) nadal pokazuje drzewo.

## Szybki start

1. Naciśnij `Alt+Shift+1` (`⇧⌘1` w macOS, `C-c o m` w Emacs), aby otworzyć okno Mapy.
2. Kliknij folder, aby otworzyć jego kolumnę; kliknij plik, aby otworzyć go w edytorze.
3. Kliknij **oko** pliku albo naciśnij `Shift+Enter`, aby dostać kartę podglądu tylko do odczytu.
4. Pisz w polu **Szukaj na mapie…** (`Ctrl+F`, `C-s` w Emacs), aby znaleźć dowolny plik, `@declaration` lub `%text`.
5. `Alt+Left` / `Alt+Right` cofają i przechodzą dalej; **?** wyświetla każdy gest i klawisz.

## Klawiatura

Po płótnie można w pełni poruszać się klawiaturą.

| Klawisz | Wynik |
| --- | --- |
| `Alt+Shift+1` (`⇧⌘1` w macOS, `C-c o m` w Emacs) | Otwarcie lub zamknięcie okna Mapy, z dowolnego miejsca |
| `Alt+F1` (`C-c o r` w Emacs) | Pokazanie aktywnego pliku na Mapie, z dowolnego miejsca |
| Klawisze strzałek | Ruch wzdłuż przepływu (do folderu, struktury pliku lub deklaracji; z powrotem do rodzica) i między elementami sąsiednimi |
| `Ctrl+N` / `Ctrl+P` | Zaznaczenie następnego lub poprzedniego elementu sąsiedniego |
| `Page Down` / `Page Up` | Przesunięcie o dziesięć wierszy, z zatrzymaniem na końcu kolumny |
| `Home` / `End` | Zaznaczenie pierwszego lub ostatniego wiersza kolumny (`Shift+Home`: pierwszy wiersz pierwszej kolumny) |
| Wpisanie nazwy | Skok do następnego wiersza w kolumnie, którego nazwa zaczyna się od tego, co wpisano |
| `Enter` lub `Space` | Otwarcie zaznaczonego pliku lub karty deklaracji albo rozwinięcie lub zwinięcie zaznaczonego folderu |
| `Shift+Enter` | Otwarcie lub zamknięcie karty podglądu zaznaczonego pliku lub deklaracji |
| `Backspace` | Zaznaczenie rodzica (folderu projektu z pierwszej kolumny) |
| `Alt+Left` / `Alt+Right` | Cofnięcie się lub przejście dalej przez odwiedzone miejsca |
| `Ctrl+F` (`⌘F` w macOS, `C-s` w Emacs) | Przeniesienie fokusu do pola wyszukiwania Mapy |
| `F3` / `Shift+F3` | Przejście do następnego / poprzedniego dopasowania wyszukiwania |
| `/` | Przeniesienie fokusu do filtra bieżącej kolumny; `Enter` w nim wraca na mapę przy pierwszym dopasowaniu |
| `Ctrl+0` (`⌘0` w macOS) | Dopasowanie całej mapy |
| `F2` | Zmiana nazwy zaznaczonego pliku lub folderu |
| `Delete` | Usunięcie zaznaczenia, tak jak w drzewie |
| Klawisz menu lub `Shift+F10` | Otwarcie menu kontekstowego zaznaczonego wiersza, z pozycjami Podgląd, Struktura, Notatki osobiste, Zależności, Zamknij kolumnę i Zamknij inne gałęzie |
| `Alt`+strzałki / `Alt`+`Shift`+strzałki | W karcie z fokusem: przesunięcie jej / zmiana jej rozmiaru |
| `Ctrl+F` (`⌘F` w macOS, `C-s` w Emacs) | W karcie z fokusem: wyszukiwanie w karcie; `Enter` / `Shift+Enter` lub `F3` / `Shift+F3` przechodzą przez dopasowania |
| `Alt+Page Up` / `Alt+Page Down` | W karcie deklaracji: pokazanie poprzedniej / następnej deklaracji pliku. W karcie pliku: przeniesienie kursora do deklaracji przed nim / po nim |
| `Ctrl+Right` / `Ctrl+Left` (`⌘` w macOS) | Podczas odtwarzania szlaku: następny / poprzedni przystanek |
| Klawisz menu lub `Shift+F10` | W karcie z fokusem: otwarcie jej menu przy kursorze (zobacz [Czytanie kodu w karcie](/docs/project-map-code#reading-code-in-a-card)) |
| `Alt+7` (mapy klawiszy Emacs i IntelliJ; `⌘7` w IntelliJ w macOS) | W karcie z fokusem: otwarcie jej kolumny Struktura i przejście do niej albo z powrotem do karty |
| `F12` / `Shift+F12` (mapy klawiszy CUA i VS Code) | W karcie z fokusem lub na wierszu deklaracji: Przejdź do definicji / Znajdź użycia, z odpowiedzią w postaci kart na Mapie |
| `Ctrl+Shift`+strzałki | Przeniesienie klawiatury do najbliższej karty w tym kierunku, z karty lub z zaznaczonego wiersza |
| Klawisz Ostatnie pliki (`Ctrl+E` w IntelliJ, `Ctrl+R` w VS Code) | Przełączenie na inną otwartą kartę po nazwie |
| `F7` / `Shift+F7` | Następna / poprzednia zmiana w karcie Zmiany |
| `Escape` | W karcie: zamknięcie jej paska wyszukiwania, a potem karty. Na mapie: zakończenie odtwarzanego szlaku, zamknięcie otwartych kart (bez przypiętych), potem wyczyszczenie wyszukiwania (twoje miejsce zostaje; `Alt+Left` wraca do stanu sprzed niego), a potem powrót do okna edytora |

Te klawisze docierają do mapy w każdej mapie klawiszy, gdy ma ona fokus, łącznie z
kombinacjami, które mapa klawiszy przypisuje do czegoś innego, takimi jak `Ctrl+N` czy `Ctrl+0`. `Tab`
przechodzi tylko między widocznymi kontrolkami.

**Każdy wiersz i przycisk Mapy jest poleceniem.** Opcje i pozycje menu ⋯,
filtry i **Wyczyść**, pasek powiększenia, strzałki i lista wyników wyszukiwania,
Pokaż ukryte, blokada i zamykanie kolumny, wiersze menu wiersza, deklaracji i
karty, przyciski karty, pasek wyszukiwania i margines oraz paski i menu kart
Zmiany, Historia, Zależności, Metryki kodu i Graf symboli mają każde swoje
polecenie *Mapa projektu:* (`projectMap.toggleFollowDebugger`,
`projectMap.showSymbolGraph`, `projectMap.cardPin`, …).

- Uruchamiaj je z Palety poleceń albo przypisz im klawisze w Ustawienia →
  Mapy klawiszy; wiersz menu pokazuje swój klawisz.
- Każde działa na to, na czym jest klawiatura Mapy: zaznaczony wiersz, kartę,
  miejsce w karcie.
- Zestawy robocze, szlaki, miejsca ścieżki nawigacyjnej i otwarte karty wybiera się
  z listy (`projectMap.showWorkingSet`, `projectMap.playTrail`,
  `projectMap.breadcrumb`, `projectMap.switchCard`).
- Gdy wiersz lub przycisk nic by nie zrobił, wiersz stanu Mapy mówi dlaczego.

## Okno Mapy

Kliknij **Mapa** obok pola wyszukiwania okna narzędzi Projekt, naciśnij
`Alt+Shift+1` (`⇧⌘1` w macOS, `C-c o m` w Emacs) albo uruchom *Projekt:
Otwórz / zamknij okno Mapy projektu* (`project.toggleMapView`), aby je otworzyć; jeśli jest
już otwarte, przechodzi na wierzch. Klawisz i polecenie działają nawet przy zamkniętym
oknie narzędzi Projekt i zamykają okno Mapy, gdy to ono jest używanym
oknem.

![Okno Mapy projektu: kolumny dla folderów debug, java i src, jedna kolumna zatytułowana main / java / com / example / shelf dla łańcucha folderów z jednym elementem, z zaznaczonym Shelf.java, kolumna Struktura pliku i kolumna z rekordem, polem, konstruktorem i metodami klasy Shelf](/screenshots/docs/project-map.png "Mapa projektu podąża za otwartym plikiem: jedna kolumna na folder, foldery z jednym elementem połączone w jedną kolumnę, a za nimi struktura pliku.")

- **Osobne okno.** Oknu Mapy można zmieniać rozmiar, a samo okno może stać obok okna
  edytora lub na innym ekranie. Nie pozostaje nad oknem edytora:
  otwarcie pliku z Mapy przenosi okno edytora na wierzch. Zamyka się razem
  z oknem edytora lub projektem.
- **Zapamiętywane.** To, czy okno było otwarte, gdzie i czy było
  zmaksymalizowane, jest zapamiętywane dla każdego obszaru roboczego, więc obszar roboczy, który ostatnio miał Mapę
  otwartą, otwiera ją ponownie, nawet przy zamkniętym oknie narzędzi Projekt.
- **Bez projektu** Mapa zostaje przy folderze, na którym ją otwarto, gdy
  otwierasz pliki i przełączasz karty; zamknij ją i otwórz ponownie, aby zmapować folder
  bieżącej karty.
- **Własny wiersz stanu.** Wszystko, co Mapa ma ci do powiedzenia, pojawia się w
  wierszu stanu pod mapą, a nie w oknie edytora: folder, którego nie może odczytać,
  limit wierszy, co znalazło wyszukiwanie, oraz wynik przeniesienia, cofnięcia lub
  usunięcia.
- **Pomoc.** Przycisk **?** wyświetla każdy gest myszy i klawisz, łącznie z kartami,
  notatkami, wyszukiwaniem i tym, jak ustalić, gdzie jesteś, w twoim języku.
- **Czytniki ekranu** odczytują widoczne wiersze jako drzewo, a zaznaczony wiersz ma
  fokus czytnika. Ogłaszają jego stany, folder, w którym się znajduje, jego miejsce
  wśród widocznych wierszy oraz, podczas wyszukiwania, które to dopasowanie („dopasowanie 2 z
  14”).

## Kolumny

Mapa pokazuje projekt jako kolumny w stylu Millera: zaznaczenie folderu odsłania
jego elementy w następnej kolumnie, a kilka otwartych gałęzi stoi obok siebie,
nie mieszając się.

Pierwsza kolumna wyświetla własne pliki i foldery projektu pod nazwą
projektu. Kliknij ten tytuł (lub pierwszy element ścieżki nawigacyjnej), aby zaznaczyć folder projektu,
i kliknij go prawym przyciskiem, aby otworzyć menu folderu.

Łańcuch folderów z jednym elementem, taki jak `src/main/java/com/acme` w projekcie
Java, otwiera się jednym kliknięciem i jest pokazywany jako **jedna kolumna** zatytułowana
`src / main / java / com / acme`; każdy folder łańcucha nadal jest w
ścieżce nawigacyjnej.

- **Kliknij plik**, aby otworzyć go w karcie edytora. Jeśli wolisz zaznaczać pliki
  kliknięciem i otwierać je dwukrotnym kliknięciem lub `Enter`, wyłącz **Pojedyncze
  kliknięcie otwiera pliki** w menu ⋯.
- **Kliknij folder**, aby go zaznaczyć i pokazać jego kolumnę; kliknięcie folderu, który
  jest już otwarty, zaznacza go i przewija do jego kolumny. **Szewron** folderu
  rozwija go lub zwija, a **×** kolumny zamyka tę gałąź
  (cały łańcuch folderów naraz).
- ⋯ → **Zwiń wszystko** porządkuje mapę do ścieżki, na której jesteś: zamyka
  każdą kolumnę poza pierwszą i tymi, które prowadzą do zaznaczenia, razem z
  kartami otwartymi z nich. **Zamknij inne gałęzie** w menu wiersza zostawia tylko drogę do
  tego wiersza.
- ⋯ → **Przepływ** ustawia kierunek: od lewej do prawej (domyślnie), od prawej do lewej,
  z góry na dół lub z dołu do góry. Kierunek łączników i nawigacja klawiszami strzałek
  zmieniają się razem, a przepływ jest zapamiętywany dla każdego obszaru roboczego.
- Przeciągnij nagłówek kolumny, aby ją przestawić, i użyj jej blokady, aby zapobiec przypadkowemu
  przesunięciu. Blokada jest widoczna tylko wtedy, gdy używasz tej kolumny (wskaźnik jest nad
  nią albo jest w niej klawiatura) lub gdy jest zablokowana.
- Kolumny dopasowują szerokość do najdłuższej wczytanej nazwy, do pewnego limitu. Dłuższa
  nazwa jest skracana tam, gdzie różni się od sąsiednich, z zachowaniem
  rozszerzenia, więc podobne nazwy pozostają rozróżnialne; podpowiedź ma pełną nazwę.
- Ignorowane, zależności (`node_modules`), dołączone do repozytorium (vendored) i wygenerowane pliki i foldery
  są **przygaszone**, a ich podpowiedź mówi dlaczego. ⋯ → **Ukryj ignorowane i
  wygenerowane** usuwa je z mapy.
- Kliknij **ikonę Struktury** pliku, tuż przed okiem, aby otworzyć kolumnę z
  jego klasami, metodami lub nagłówkami. Zobacz [Struktura pliku](/docs/project-map-code#file-structure).

Ukryte pliki (z kropką) podlegają ustawieniu **Ustawienia → Obszar roboczy → Pokazuj ukryte pliki w
drzewie projektu**, które jest domyślnie włączone: `.github/`, `.editorconfig`,
`.gitignore` i `.env` to pliki projektu. Własny folder `.git` repozytorium nigdy nie jest
wyświetlany, niezależnie od ustawienia. Pole wyboru **Pokaż ukryte** w kolumnie
nadpisuje ustawienie tylko dla tego folderu.

### Przesuwanie i powiększanie

- Przeciągnij w dowolnym miejscu, aby przesunąć widok, także z wiersza, i użyj kółka myszy, aby powiększać
  wokół wskaźnika; `Shift` lub `Alt` z kółkiem przesuwa widok.
- **Dopasuj**, **Wyśrodkuj zaznaczenie** i **Resetuj** ustawiają układ na nowo. Powiększenie wynosi
  od 15% do 225%, więc Dopasuj potrafi pokazać nawet dużą mapę.
- Poniżej 60% kolumny stają się **opisanymi blokami**: każdy wiersz jest paskiem, dopasowania
  mają kolor akcentu, a każda kolumna ma etykietę z tytułem, liczbą
  wyświetlanych elementów i liczbą dopasowań.
- Przegląd w rogu można klikać i przeciągać; pozostaje na mapie i
  jest ukryty w małych oknach. Gdy pasek powiększenia lub przegląd zasłania wiersz
  pod wskaźnikiem, blednie i przepuszcza wskaźnik do tego wiersza.

### Filtry

Filtruj globalnie według stanu: otwarte, niezapisane, zmienione w Git, z zakładką, Notatki osobiste,
**Problemy** lub **TODO**, oraz według typu pliku. Dopasowania i foldery, które je zawierają,
pozostają wyraźne, a wszystko inne blednie (pozostając czytelne) albo znika dzięki
**Ukryj niepasujące**. Znacznik Git obejmuje pliki wewnątrz nowego, nieśledzonego
folderu. **Wyczyść** wyłącza filtry i czyści wyszukiwanie. Każda kolumna poza główną
ma też rozmyty filtr nazw i pole wyboru **Pokaż ukryte**.

**Ukryj niepasujące**, pole wyboru w wierszu filtrów, usuwa z mapy wiersze, których filtr
nie dopasowuje, zamiast je przygaszać, więc zostają tylko dopasowania i
foldery, które do nich prowadzą. Bez aktywnego filtra nic nie robi.

- Ukryte wiersze są zawsze liczone: obok pola wyboru pojawia się bursztynowa plakietka **N wierszy ukrytych**,
  a licznik w nagłówku każdej kolumny pokazuje *wyświetlone/wszystkie* (na
  przykład `1/5`).
- Kursywą pisany wiersz *N ukrytych* stoi pod wierszami kolumny albo w jej pustym wierszu,
  gdy w kolumnie nic nie zostało.
- Wiersze **+N więcej…** i **Pusty folder** zostają, a otwarte kolumny ukrytego folderu
  znikają razem z nim.
- Odznacz pole, aby przywrócić przygaszone wiersze. Wybór jest zapamiętywany dla każdego
  obszaru roboczego.

### Menu opcji

**Menu opcji (⋯)** zawiera, w trzech grupach:

- opcje **Zachowaj bieżące powiększenie**, **Aktywuj nową kolumnę**, **Pojedyncze kliknięcie otwiera
  pliki**, **Zwijaj łańcuchy folderów**, **Zwarte wiersze**, **Ukryj ignorowane i
  wygenerowane**, **Pokaż ostatnie zmiany**, **Pokaż zależności zaznaczenia**,
  **Podążaj za debuggerem**, **Pokazuj wywołujących jako karty**, **Odsuwaj karty**, **Ukryj wszystkie otwarte notatki
  osobiste**, **Zawsze zaznaczaj otwarty plik**, **Przepływ ▸** i **Maksymalna liczba otwartych kart ▸**;
- **Pokaż aktywny plik**, **Przegląd projektu**, **Zależności projektu**,
  **Metryki kodu projektu**, **Przejrzyj zmiany**, **Otwarte karty**, **Uporządkuj karty**,
  **Zbierz karty**, **Zwiń wszystko**, **Zestawy robocze ▸** i **Szlaki ▸**;
- **Drukuj…**, **PDF…** i **Eksportuj ▸**.

Zachowaj bieżące powiększenie, Aktywuj nową kolumnę, Pojedyncze kliknięcie otwiera pliki, Zwijaj łańcuchy
folderów, Podążaj za debuggerem, Pokazuj wywołujących jako karty i Odsuwaj karty są domyślnie włączone; każda opcja włącz/wyłącz poza
Ukryj wszystkie otwarte notatki osobiste jest zapamiętywana dla każdego obszaru roboczego.

Przy włączonych Zachowaj bieżące powiększenie i Aktywuj nową kolumnę otwarcie folderu zachowuje
bieżącą skalę i przewija do jego nowej kolumny, a nowa karta jest wyśrodkowana w
oknie. Wyłączenie zachowywania powiększenia przywraca dopasowanie do zawartości, gdy mapa
się rozrasta.

**Zwarte wiersze** mieszczą więcej wierszy na ekranie; każda kolumna pokazuje wtedy swój filtr,
Pokaż ukryte i blokadę tylko wtedy, gdy wskaźnik jest nad nią, gdy ma zaznaczenie
albo gdy któreś z nich jest ustawione.

### Menu wierszy

Kliknij węzeł prawym przyciskiem, aby zobaczyć **Podgląd**, **Pokaż strukturę**, **Notatki osobiste**,
**Zamknij kolumnę** i **Zamknij inne gałęzie**, a potem te same działania tworzenia, Maven, zmiany nazwy,
usuwania, pokazywania, terminala, Historii lokalnej i Git, które są dostępne w drzewie.

- Menu pliku dodaje **Powiązany test / testowany element**, a menu folderu dodaje **Znajdź w
  folderze…** oraz Git ▸ **Pokaż historię Git** (zobacz
  [Podążanie za kodem](/docs/project-map-code#following-the-code)).
- Plik lub folder ma też **Kopiuj stałe łącze**; folder lub plik źródłowy
  **Zależności**, folder **Metryki kodu**, a zmieniony plik lub folder
  **Pokaż zmiany** (zobacz [Zależności i metryki kodu](/docs/project-map-review#dependencies-and-code-metrics)
  oraz [Przeglądanie zmian](/docs/project-map-review#reviewing-changes)).
- Zmień nazwę, Nowy folder, Usuń, Cofnij przeniesienie i Pokaż zostają w oknie Mapy i
  tam zadają pytania; folder lub plik utworzony z Mapy jest na niej pokazywany i zaznaczany.
  Pozostałe działania przenoszą okno edytora na wierzch.

## Karty podglądu

Kliknij **oko** pliku (albo zaznacz go i naciśnij `Shift+Enter`), aby dostać przesuwalną
kartę podglądu tylko do odczytu, ze zmiennym rozmiarem i podświetlaniem składni, w czcionce edytora;
kliknij oko ponownie albo naciśnij ponownie `Shift+Enter`, aby ją zamknąć.

- Podgląd używa niezapisanego tekstu bufora, gdy jest dostępny, mówi o tym i podąża za
  późniejszymi edycjami. **Otwórz** zamienia go w zwykłą kartę edytora.
- Karta kodu otwiera się za nagłówkiem licencyjnym pliku.
- Plakietka Notatek osobistych pliku otwiera jego kartę podglądu z notatkami przyklejonymi
  obok (zobacz [Notatki na kartach](/docs/project-map-review#notes-on-cards)). Plakietka folderu
  otwiera edytowalną kartę notatki dla tego folderu.

![Karta podglądu tylko do odczytu dla Shelf.java na Mapie projektu, otwarta za kolumną pliku i połączona z jego wierszem łącznikiem, pokazująca Javę z podświetlaniem składni, z ostatnią zmianą pliku i przyciskami karty w nagłówku](/screenshots/docs/project-map-card.png "Karta podglądu otwiera się w kierunku przepływu mapy, za kolumną pliku.")

Karty służą do szybkiego spojrzenia obok mapy; **Otwórz** przenosi plik do edytora
do czytania i edycji. Blokada karty mówi to samo: *Podgląd — tylko do odczytu; Otwórz, aby
edytować*.

### Gdzie otwiera się karta

Karta, z kodem lub notatką, otwiera się tak jak nowa kolumna: za kolumną swojego wiersza,
w kierunku przepływu mapy (na prawo od niej, gdy mapa płynie od lewej do prawej, pod nią,
gdy płynie w dół, i tak dalej), na wysokości swojego wiersza i za każdą kolumną lub kartą
już tam otwartą.

- Druga karta otwarta z wiersza tej samej kolumny ustawia się w linii z pierwszą:
  z tą samą lewą krawędzią i pod nią, gdy mapa płynie w bok, z tą samą
  górną krawędzią i obok niej, gdy płynie w górę lub w dół.
- Mapa przesuwa się wtedy, aby umieścić kartę na środku okna, z jej wierszem
  nadal w zasięgu wzroku. Zależy to od **Aktywuj nową kolumnę** w menu opcji (⋯), tak jak
  w przypadku kolumn.
- Przy wyłączonym Aktywuj nową kolumnę mapa nigdy nie przesuwa się dla karty: karta otwiera się za
  swoją kolumną, gdy w oknie jest miejsce, a w przeciwnym razie obok
  kolumny, na wysokości swojego wiersza, nie zasłaniając folderów prowadzących do
  pliku, miejsca, w którym otworzy się jego następna kolumna, paska powiększenia ani
  przeglądu.
- Karta deklaracji otwarta z kolumny Struktura karty otwiera się na prawo od niej,
  na wysokości swojego wiersza, a otwarta z kolumny Struktura mapy otwiera się za
  tą kolumną.
- **Przenieś na wolne miejsce** w menu karty ustawia ją ponownie.
- **Karty schodzą sobie z drogi.** Gdy otwiera się karta kodu albo ją
  przeciągasz, zmieniasz jej rozmiar lub przesuwasz klawiszami, karty, które zasłania, przesuwają się
  w poprzek przepływu mapy (w dół lub w górę, gdy płynie w poprzek, w prawo lub w lewo, gdy
  płynie w dół lub w górę) i z kolei odpychają karty, które wtedy zasłaniają. Przesunięta
  przez ciebie karta zostaje tam, gdzie ją postawiłeś. Karta, która zostałaby wypchnięta ponad górną krawędź mapy
  (lub poza jej lewą krawędź), idzie w przeciwną stronę, aby jej pasek tytułu pozostał
  w zasięgu. Wyłącz to przez ⋯ → **Odsuwaj karty**;
  karty przywrócone z zestawu roboczego lub z ostatniej sesji nigdy nie odpychają.
- ⋯ → **Uporządkuj karty** przesuwa karty, które się nawzajem zasłaniają, aż żadna tego nie robi.
  Każda przesuwa się w poprzek przepływu mapy (w dół, gdy płynie w poprzek, w prawo, gdy
  płynie w dół lub w górę), za kartę, którą zasłaniała, razem ze swoją kolumną Struktura i
  notatkami; karty, które niczego nie zasłaniają, zostają na miejscu.
- ⋯ → **Zbierz karty** ustawia każdą otwartą kartę w rzędach w oknie, od ostatnio
  używanej, z dala od paska powiększenia i przeglądu: szybki sposób, by wrócić
  do kart pozostawionych w tyle podczas przesuwania. Rzędy, które się nie mieszczą, idą niżej.

### Poruszanie się między kartami

Karty podglądu i notatek leżą na mapie jak kolumny: przesuwanie widoku zabiera je ze sobą,
powiększanie skaluje je razem z otaczającymi kolumnami, a kartę można przeciągnąć
poza krawędź okna i wrócić do niej później.

- Przegląd oznacza każdą otwartą kartę, a ⋯ → **Otwarte karty** wyświetla je, od
  ostatnio używanej; kliknij znacznik lub wybierz kartę, aby przywrócić ją
  do widoku z klawiaturą w niej.
- **Przełącz kartę…**, pierwsza pozycja tego menu, albo klawisz Ostatnie pliki wpisany na Mapie
  (`Ctrl+E` w mapie klawiszy IntelliJ, `Ctrl+R` w mapie VS Code) wyświetla otwarte karty
  po nazwie, zaczynając od tej, w której byłeś wcześniej: pisz, aby filtrować, a `Enter`, aby
  tam przejść.
- `Ctrl+Shift`+klawisze strzałek przenoszą klawiaturę do najbliższej karty w tym
  kierunku, z karty lub z zaznaczonego wiersza mapy; mapa przesuwa się tylko
  wtedy, gdy ta karta jest częściowo poza widokiem.
- Gdy karta ma fokus, `Alt`+klawisze strzałek ją przesuwają, a `Alt`+`Shift`+klawisze strzałek
  zmieniają jej rozmiar. Narożnik zmiany rozmiaru karty pozostaje pod wskaźnikiem przy każdym powiększeniu.
- Karty, pasek powiększenia i przegląd nigdy się nawzajem nie zasłaniają. Każda karta ma też
  żywy łącznik do swojego wiersza źródłowego.

### Co pokazuje karta

- Podglądy obrazów obsługują popularne formaty rastrowe.
- Karta pliku binarnego pokazuje jego rozmiar, typ i datę z przyciskiem **Pokaż w menedżerze
  plików** zamiast jego bajtów.
- Bardzo długi plik jest kolorowany tylko w pierwszych wierszach, a karta podaje, w ilu.
  Karta przycięta na limicie wyświetlania podaje, ile pokazuje (*Wyświetlono wiersze
  1–7515 z 9 135*), i kończy się wierszem *Podgląd kończy się tutaj; Otwórz, aby przeczytać
  resztę*, który po kliknięciu otwiera plik.
- Własne przyciski **−** i **+** karty tekstowej lub obrazowej skalują jej zawartość ponad
  powiększeniem mapy, więc karta może pozostać czytelna, gdy mapa jest pomniejszona.

Domyślnie otwartych jest naraz najwyżej **osiem kart**, podglądów i notatek
łącznie; otwarcie kolejnej zastępuje najdawniej używaną, która nie jest
przypięta. ⋯ → **Maksymalna liczba otwartych kart ▸** wybiera inny limit (6, 8, 12, 16 lub 24),
zapamiętywany dla każdego obszaru roboczego; **Mapa projektu: Więcej otwartych kart** i **Mniej otwartych
kart** przechodzą przez te wartości. Obniżenie limitu zamyka najdawniej używane nieprzypięte
karty ponad nowym limitem. Pytanie, na które odpowiedź przychodzi w postaci kart (Znajdź użycia, wywołujący…),
otwiera o dwie mniej niż limit, domyślnie sześć. Każda otwarta karta kodu to osobny żywy
edytor, około 2,3 MB pamięci, więc wyższy limit kosztuje pamięć, a nie
szybkość. Karty Przegląd, Zmiany, Historia, Zależności, Metryki kodu, Graf symboli
i Dokumentacja występują po jednej i nie wliczają się do limitu.

- **Przypnij** kartę z jej paska tytułu albo przez **Karta** ▸ **Przypnij kartę** w jej menu, aby
  pozostała otwarta, dopóki nie zamkniesz jej własnym **×**: nigdy nie jest zamykana, aby zrobić
  miejsce, a zamknięcie jej folderu, **Zwiń wszystko**, **Zamknij inne gałęzie**,
  `Escape` na mapie czy przejście szlaku dalej zostawiają ją otwartą. Gdy każda karta
  jest przypięta, nowa karta jest odrzucana, a wiersz stanu prosi o odpięcie jednej.
- **Wyszukiwanie w karcie** przez `Ctrl+F` (`⌘F` w macOS, `C-s` w Emacs), gdy
  karta ma klawiaturę, albo przez **Znajdź w karcie…** w jej menu. Pod paskiem tytułu otwiera się
  pasek wyszukiwania z *k z N*, poprzednim i następnym oraz **Aa** do rozróżniania
  wielkości liter. Każde dopasowanie jest podświetlone, bieżące mocniej. `Enter` i
  `Shift+Enter` (lub `F3` i `Shift+F3`) przechodzą przez dopasowania. `Escape`
  zamyka pasek wyszukiwania, pozostawiając dopasowanie zaznaczone; drugi `Escape` zamyka
  kartę.
- **Kto zmienił to ostatni.** W projekcie Git wiersz stanu karty kończy się
  ostatnią zmianą jej pliku albo, w karcie deklaracji, jej wierszy: *Ostatnia zmiana: Ada,
  3 dni temu*. Najedź na nią, aby zobaczyć temat commitu. **Adnotuj**, w podmenu
  **Git** ▸ menu karty obok **Pokaż historię Git**, otwiera plik z
  [adnotacjami blame](/docs/git#blame).

## Wyszukiwanie na mapie

Okno Mapy ma własne pole wyszukiwania, **Szukaj na mapie…**, u góry (pole
okna narzędzi Projekt filtruje tylko drzewo). `Ctrl+F` (`⌘F` w macOS,
`C-s` w Emacs) w oknie Mapy przechodzi do niego. Wyszukiwanie obejmuje **cały
projekt**, do 200 000 plików i 64 poziomów w głąb, i odpowiada w trakcie pisania.

- Wpisz **nazwę**, aby znaleźć pliki i foldery. Dopasowany folder jest zaznaczany i
  otwierany.
- Wpisz część **ścieżki**, na przykład `core/v1/types.go` lub `cmd/kube-scheduler`,
  aby zawęzić popularną nazwę pliku; kilka słów musi pasować do ścieżki jednocześnie. Zakończ
  zapytanie znakiem `/`, aby znaleźć tylko foldery.
- Zacznij od **`#`**, aby znaleźć tylko pliki, albo od **`@`**, aby znaleźć deklaracje
  (`@NewScheduler`), tak jak w [Szukaj wszędzie](/docs/navigation#search-everywhere).
  Deklaracja jest pokazywana w kolumnie Struktura swojego pliku.
- Zacznij od **`%`**, aby znaleźć **tekst w plikach** (`%needle`) zamiast ich
  nazw. Pliki, które go zawierają, wyróżniają się na mapie, a każdy krok przez
  znalezione wiersze otwiera kartę deklaracji zawierającej dany wiersz, z
  zaznaczonym tekstem. Następny krok zastępuje tę kartę, chyba że ją zachowasz przez
  `Ctrl+Enter`, przesuniesz lub przypniesz. Znajdź w plikach (`search.inFiles`) wpisane w
  oknie Mapy uruchamia to samo wyszukiwanie, a **Znajdź w folderze…** na folderze
  Mapy uruchamia je ograniczone do tego folderu; wiersz stanu podaje przeszukiwany
  folder.

Najlepsze dopasowanie jest pierwsze: dokładna nazwa, potem całe słowa, potem dopasowania
częściowe; nazwa z wielkością liter taką, jak wpisana; źródła przed testami, fiksturami, zasobami
i dokumentacją; twój kod przed kodem dołączonym do repozytorium; oraz `README.md` najwyższego poziomu przed
zagnieżdżonymi. Zapytanie z jednego znaku tylko filtruje to, co już jest na mapie;
wpisz co najmniej dwa znaki, aby przeszukać cały projekt. Zapytanie dopasowuje też
deklaracje w otwartych kolumnach Struktura.

Gdy zapytanie wyszukuje, **pasek wyników** pod polem wyszukiwania liczy
dopasowania (*3 z 49*), z przyciskami poprzedni i następny oraz listą rozwijaną każdego
dopasowania i jego folderu; foldery i deklaracje są oznaczone.

| Klawisz (w polu wyszukiwania) | Wynik |
| --- | --- |
| `Enter` / `Shift+Enter` | Przejście do następnego / poprzedniego dopasowania (oba zawijają) |
| `F3` / `Shift+F3` | To samo, także na mapie |
| `Ctrl+Enter` (`⌘Enter` w macOS) | Otwarcie bieżącego dopasowania: pliku w edytorze, deklaracji w jej karcie |

Limity utrzymują szerokie wyszukiwanie w czytelnej formie:

- Wyszukiwanie zachowuje najlepsze 2000 dopasowań i otwiera foldery tylko **najlepszych
  30**, więc szerokie wyszukiwanie nie zamienia mapy w wieżę kolumn;
  przejście do późniejszego dopasowania otwiera jego foldery.
- Podczas wyszukiwania wiersz kolumny **+N więcej** brzmi **+N niepasujących**, więc żadne
  dopasowanie się za nim nie chowa.
- Wiersz stanu mówi, gdy pasowało więcej, niż zachowano, i gdy wyszukiwanie
  nie objęło całego projektu (wyświetla do 200 000 plików, 64 poziomy
  w głąb), a pasek pokazuje wtedy *częściowe*.
- Gdy nic nie pasuje, **Żaden plik nie pasuje** podaje twoje zapytanie. Gdy włączone jest **Wyklucz
  z wyszukiwania pliki i foldery z .gitignore** (Ustawienia → Wyszukiwanie), ignorowane
  pliki nie są przeszukiwane, a Żaden plik nie pasuje to zaznacza.
- W [projekcie SSH](/docs/remote) host wyświetla pliki projektu jednym
  poleceniem.

**Wyczyszczenie wyszukiwania zachowuje twoje miejsce.** Naciśnij `Escape`, **×** w polu lub
**Wyczyść**: wiersz, do którego zaprowadziło cię wyszukiwanie, pozostaje zaznaczony, a foldery, które
do niego prowadzą, i te, które otworzyłeś podczas wyszukiwania, pozostają otwarte. **Wstecz** wraca do
miejsca, w którym byłeś przed wyszukiwaniem.

## Odnajdywanie drogi

**Wstecz** i **Dalej** (`Alt+Left` / `Alt+Right`) przechodzą przez **miejsca**,
które odwiedziłeś: otwarte lub podglądane pliki, miejsca, w których wylądowało wyszukiwanie, pokazania,
skoki ścieżki nawigacyjnej i kliknięte wiersze oraz karty, przez które
[podążałeś za kodem](/docs/project-map-code#following-the-code), w kolejności,
w jakiej je odwiedziłeś.

- Seria naciśnięć klawiszy strzałek to jeden krok, więc Wstecz wraca tam, gdzie seria się zaczęła.
- Ta sama historia obsługuje przyciski, `Alt+Left` / `Alt+Right` na mapie
  oraz Wstecz i Dalej z twojej mapy klawiszy (`nav.back`, `nav.forward`) wpisane w dowolnym miejscu
  okna Mapy, także w karcie; nigdy nie przesuwają edytora.
- Karta wraca z kursorem tam, gdzie go zostawiłeś, a karta, którą od tamtej pory
  zamknąłeś, otwiera się ponownie w tym wierszu.
- Kliknij którykolwiek przycisk prawym przyciskiem albo uruchom *Mapa projektu: Historia…*
  (`projectMap.history`), aby zobaczyć listę miejsc; miejsce karty podaje, w którym
  wierszu była.

*Mapa projektu: Pokaż aktywny plik* (`projectMap.revealActiveFile`; `Alt+F1`,
`C-c o r` w Emacs) otwiera okno Mapy albo przenosi je na wierzch i zaznacza
edytowany plik.

- Przycisk z **celownikiem** za ścieżką nawigacyjną i ⋯ → **Pokaż aktywny plik**
  robią to samo, a **Pokaż na Mapie** w
  [Szukaj wszędzie](/docs/navigation#search-everywhere) robi to dla
  podświetlonego pliku.
- Aby znaleźć dowolny inny plik na Mapie, kliknij prawym przyciskiem jego kartę edytora albo plik w
  drzewie projektu i wybierz **Pokaż na Mapie**.
- Włącz **Zawsze zaznaczaj otwarty plik** w menu ⋯, aby Mapa podążała za
  każdym otwieranym plikiem. Mapa otwarta bez zaznaczenia zaczyna od bieżącego
  pliku.

Pokazany wiersz, tak jak miejsce, w którym wylądowało wyszukiwanie, czy krok Wstecz, jest wyświetlany na jednej trzeciej
wysokości od góry, z folderami, które do niego prowadzą (z pomniejszeniem nie poniżej 70%, gdy
to pokazuje więcej), i krótko mignie (nie, gdy włączone jest systemowe ustawienie
ograniczenia ruchu).

W kolumnie **wpisz pierwsze litery nazwy**, aby do niej przeskoczyć; jednosekundowa
przerwa zaczyna od nowa, a ta sama litera ponownie przechodzi do następnego wiersza z tą
literą na początku. `Home` i `End` przechodzą do pierwszego i ostatniego wiersza kolumny.

### Przegląd projektu

Gdy Mapa pierwszy raz w sesji pokazuje folder (nie ponownie, gdy zamkniesz
okno i otworzysz je później w tej samej sesji), karta **Przegląd projektu** pokazuje
jego README, system budowania i moduły, języki, foldery najwyższego poziomu z liczbą
plików, prawdopodobne punkty wejścia oraz to, gdzie są testy i dokumentacja. Kliknij którykolwiek
z tych elementów, aby zobaczyć go na mapie.

- Otwiera się przed własną kolumną projektu, w kierunku przepływu mapy (na lewo od niej,
  na prawo od niej, nad nią lub pod nią), a mapa odsuwa się na tyle, by zrobić
  miejsce.
- Jej **−** i **+** zmniejszają lub zwiększają tekst, tak jak w karcie pliku, a
  następny przegląd otwiera się w tym samym rozmiarze.
- Otwórz ją ponownie przez ⋯ → **Przegląd projektu**; nie wlicza się do ośmiu
  kart.

Foldery modułów mają małą plakietkę pakietu, a podpowiedź folderu podaje jego
ścieżkę względem projektu oraz to, ile folderów i plików zawiera.

### Co zapamiętuje Mapa

**Mapa zapamiętuje twoją eksplorację** lokalnego projektu między uruchomieniami:
otwarte foldery, zaznaczony wiersz, Wstecz i Dalej, powiększenie i przesunięcie oraz
otwarte karty kodu, z ich miejscem, rozmiarem, kolumną Struktura, kursorem i
pozycją przewinięcia. Odpowiedzi uzyskane z karty (odwołania, wywołujący,
definicja i reszta) wracają z krawędziami i listą **+N więcej**,
bez ponownego pytania serwera języka.

Wszystko to jest zapisywane chwilę po zmianie, więc przetrwa też awarię. Wraca
przy pierwszym ponownym pokazaniu tego folderu przez Mapę; to, co w międzyczasie usunięto,
jest pomijane. Karty notatek nie są zachowywane. Aby zachować widok, do którego chcesz celowo
wrócić, zapisz go jako [zestaw roboczy](/docs/project-map-review#working-sets).

## Więcej o Mapie projektu

- [Mapa projektu: czytanie kodu](/docs/project-map-code): struktura pliku na mapie, czytanie kodu w kartach, podążanie za definicjami, wywołującymi i testami, hierarchie, problemy i debugger.
- [Mapa projektu: notatki, zmiany i szlaki](/docs/project-map-review): notatki na kartach, ostatnie zmiany i właściciele, przeglądanie zmian, zależności i metryki, zestawy robocze, szlaki, duże foldery i eksportowanie mapy.
