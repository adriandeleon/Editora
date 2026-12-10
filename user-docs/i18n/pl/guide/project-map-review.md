---
title: "Mapa projektu: notatki, zmiany i szlaki"
description: "Notatki na kartach, ostatnie zmiany i właściciele, przeglądanie zmian, zależności i metryki, zestawy robocze, szlaki, duże foldery i eksport mapy."
source: d54ae3533471
---

Część [Mapy projektu](/docs/project-map): co mapa nakłada na projekt oraz zestawy, szlaki i obrazy, które z niej zachowujesz.

## Notatki na kartach

Zaznacz tekst w karcie podglądu (pliku lub deklaracji), a nad zaznaczeniem pojawi się mały pasek
z **Dodaj notatkę osobistą**; okno notatki otwiera się nad
oknem Mapy i podaje plik oraz wiersze. Te same skróty, które dodają notatkę
lub przełączają zakładkę w edytorze (`C-c n` i `C-c m` w mapie klawiszy Emacs), działają
wewnątrz karty z fokusem, na pliku tej karty.

Przycisk **Notatki** przed **Otwórz** liczy notatki dotyczące tego, co pokazuje karta, i
przykleja je obok niej jako małe edytowalne karteczki, każda połączona łącznikiem ze swoim
wierszem, który jest oznaczony bursztynowym kolorem notatki.

- Klawisze kursora mapy klawiszy działają w karteczce tak jak w polu Notatki edytora (`C-f`,
  `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f`, `M-b` w mapie klawiszy Emacs), i tak samo
  w karcie notatki.
- **×** karteczki zdejmuje tę jedną notatkę z karty; pozostaje ona zapisana i wraca,
  gdy karta następnym razem pokaże swoje notatki.
- Obok karty mieszczą się do dwóch stosów karteczek; reszta zbiera się w jednej karteczce **Więcej
  notatek: K**, która otwiera kartę notatek pliku.
- Notatki podążają za zmianami wprowadzonymi w pliku poza Editorą; notatka, której tekstu nie
  można już znaleźć, zostaje oznaczona jako osierocona.
- Gdy włączone jest **Ukryj wszystkie otwarte notatki osobiste**, przycisk Notatki o tym mówi.

Plakietka Notatek osobistych pliku na mapie oraz **Notatki osobiste** w menu jego wiersza
otwierają kartę pliku z już wyłożonymi notatkami. Notatki folderu otwierają się we
własnej karcie notatki. W karcie notatki każda notatka ma nagłówek ze swoim wierszem;
kliknij nagłówek, aby otworzyć plik w tym miejscu.

## Ostatnie zmiany i właściciele

⋯ → **Pokaż ostatnie zmiany** ociepla każdy wiersz według tego, jak często zmieniał się w ostatnich
90 dniach, paskiem ciepła wzdłuż dołu wiersza. Najedź na wiersz, aby zobaczyć, ile
commitów go dotknęło i kto zmienił go ostatni. Opcja jest domyślnie wyłączona.

- Scalenia są pomijane, a bardzo długa historia jest odczytywana tylko do pewnego limitu, aby
  Mapa pozostała szybka; plik o zmienionej nazwie lub przeniesiony zachowuje swoją historię.
- Folder nigdy nie jest cieplejszy niż folder, w którym się znajduje.
- Płytki klon liczy tylko historię, którą zawiera, więc klon jednego commita
  nie pokazuje ciepła.
- Gdy nie ma nic do pokazania (płytki klon, brak historii Git, brak commitów w
  tym okresie) albo odczytano tylko najnowsze commity, włączenie opcji mówi
  o tym w wierszu stanu Mapy.

Jeśli projekt ma plik `CODEOWNERS` (w `.github/`, w katalogu głównym, w `docs/` lub w
`.gitlab/`, z sekcjami GitLab i ich domyślnymi właścicielami) albo pliki w stylu Kubernetes
`OWNERS`, podpowiedź każdego wiersza mówi, kto jest jego właścicielem, i kto go recenzuje, gdy plik
`OWNERS` wymienia recenzentów. Folder, którego plik `OWNERS` wymienia tylko recenzentów,
pokazuje ich jako recenzentów, a jego właściciele pochodzą z najbliższego folderu powyżej, który
wymienia zatwierdzających. Zespoły i aliasy są pokazywane tak, jak zapisuje je plik: wszystko jest
odczytywane z własnych plików projektu, bez sieci, a edytowany plik właścicieli jest
odczytywany ponownie.

Karta [Przegląd projektu](/docs/project-map#project-overview) dodaje oba: **Najczęściej zmieniane (90
dni)** wymienia foldery, w których dzieje się najwięcej pracy, licząc commity do
własnych plików każdego folderu i pomijając foldery wygenerowane, dołączone do repozytorium i ignorowane,
a **Właściciele** wymienia, kto jest właścicielem projektu i jego folderów najwyższego poziomu. Wiersz
stanu karty kończy się ostatnią zmianą jej pliku lub deklaracji; w płytkim
klonie zmiana starsza niż historia klonu brzmi *sprzed historii tego płytkiego
klonu*.

**Historia deklaracji**, w podmenu **Git** ▸ karty deklaracji lub w menu wiersza
Struktura (`projectMap.declarationHistory`), otwiera obok niej kartę,
która wymienia każdy commit, który zmienił tę metodę, klasę lub pole, od najnowszego,
z liczbą commitów i autorów oraz tym, kto ją dodał.

- Pod listą **Zmiany** pokazuje, co wybrany commit w niej zmienił, a
  **Blame** pokazuje, kto ostatnio zmienił każdy z jej wierszy.
- `Enter` lub dwukrotne kliknięcie (albo **Otwórz commit**) otwiera w edytorze diff pliku
  z tego commita.
- Wiersze jeszcze niezatwierdzone nie mają historii, a karta o tym mówi.

## Przeglądanie zmian

⋯ → **Przejrzyj zmiany** (`projectMap.reviewChanges`) albo **Pokaż zmiany**
(`projectMap.changes`) na zmienionym pliku lub folderze otwiera kartę **Zmiany**:
każdy plik zmieniony względem HEAD poniżej folderu Mapy, także nieśledzone, z
wierszami, które każdy dodaje i usuwa, a pod nimi diff wybranego pliku, z
wierszami numerowanymi jak w starym i nowym pliku oraz oznaczonymi słowami, które zmienia
zmieniony wiersz.

- `F7` / `Shift+F7`, strzałki albo klawisze Następna / Poprzednia zmiana twojej mapy klawiszy
  (`git.nextChange`, `git.previousChange`) wpisane na Mapie przechodzą przez
  fragmenty zmian każdego pliku.
- `Enter` na wierszu otwiera w nim kartę tego pliku, `Ctrl+Enter` (**Otwórz w
  edytorze**) edytor, a **Porównaj z HEAD** widok obok siebie w
  [przeglądarce diff](/docs/diff-merge#diff-viewer).
- Karta podąża za stanem Git, gdy zapisujesz i zatwierdzasz; **Odśwież** ponownie pyta
  Git.

**Przegląd gałęzi.** Menu **Względem** karty wybiera, z czym porównywane jest drzewo
robocze: *Niezatwierdzone zmiany (względem HEAD)*, *Ta gałąź, od odejścia od*
domyślnej gałęzi albo *Od odejścia od innej gałęzi*. Dwie ostatnie pokazują
wszystko, co zmienia twoja gałąź, zatwierdzone lub nie, tak jak pull request. Zmienione
pliki gałęzi dostają pasek na mapie, a foldery, które je zawierają,
przytłumiony, z podpowiedzią, która o tym mówi. **Porównaj z bazą** otwiera w edytorze
diff pliku względem commita, w którym gałąź się odłączyła.

## Zależności i metryki kodu

**Zależności**, w menu folderu lub pliku źródłowego na Mapie albo w menu karty
kodu, oraz ⋯ → **Zależności projektu** otwierają kartę, która pokazuje, czego
plik lub folder używa z projektu i co go używa.

- **Wokół** rysuje go pośrodku, to, co go używa, po lewej, a to, czego on używa,
  po prawej: **Pliki** jedno pole na plik albo **Foldery** jedno pole na folder,
  z oznaczeniem **⇄** dla tego, co jest po obu stronach.
- Dla folderu **Wewnątrz** pokazuje, jak jego części używają się nawzajem, jako macierz
  uporządkowaną tak, by cykle się wyróżniały.
- Naciśnij cokolwiek (pole lub komórkę), aby wypisać stojące za tym wiersze importu, i
  naciśnij wiersz, aby go otworzyć; `Enter` przenosi kartę na plik lub folder, a
  `Backspace` wraca.

Karta odczytuje importy plików w Java, Kotlin, Groovy, Scala, C#, PHP,
Python, JavaScript, TypeScript, Go, Rust, C, C++, Ruby i Dart, bez
budowania i bez serwera języka.

⋯ → **Pokaż zależności zaznaczenia**
(`projectMap.toggleDependencyOverlay`) barwi wiersze, których używa zaznaczony plik lub
folder (fioletowo), wiersze, które go używają (oliwkowo), oraz wiersze po obu stronach
(bursztynowo), łącznie z folderami, więc zwinięty folder nadal pokazuje, że coś w
nim jest zaangażowane. Podpowiedź mówi, po której stronie jest wiersz, a wiersz stanu,
ile plików jest w każdą stronę. Odczytuje te same importy co karta Zależności i
jest zapamiętywana dla każdego obszaru roboczego.

**Metryki kodu**, w menu folderu na Mapie, albo ⋯ → **Metryki kodu
projektu** otwierają kartę z listą plików folderu (**Pliki**) lub jego
podfolderów zsumowanych (**Części**), z ich wierszami **Kod** i
**Komentarze**, ich **Złożonością** (punkty decyzyjne: `if`, pętle, `case`,
`catch`, `&&` i `||`, `?:`) oraz ich **Zmianami**, czyli commitami z ostatnich 90
dni.

- **Hotspot** ocenia kod, który jest jednocześnie złożony i często zmieniany, 100 dla
  najgorętszego, a najgorętsze są pierwsze; bez historii Git pierwsze są
  najbardziej złożone.
- Każdą kolumnę można sortować. Podsumowanie podaje sumy folderu i jego kod według
  języka.
- `Enter` otwiera kartę pliku lub zagląda do podfolderu, a `Backspace`
  wraca.

## Zestawy robocze

Zestaw roboczy to widok Mapy, do którego możesz wrócić.

- **Zapisz go.** Wybierz ⋯ → **Zestawy robocze** ▸ **Zapisz bieżący jako…** i nadaj mu
  nazwę. Zachowuje otwarte foldery, zaznaczony wiersz, powiększenie i przesunięcie oraz
  otwarte karty z ich kolumnami Struktura, przypięciami, kursorem i pozycją przewinięcia,
  a także odpowiedzi na pytania z nich zadane (odwołania, wywołujący i pozostałe, z ich
  krawędziami i listą **+N więcej**), które wracają bez ponownego pytania serwera
  języka. Zapisanie pod nazwą już użytą zastępuje ten zestaw.
- **Pokaż go ponownie.** Wybierz zestaw z tego samego menu. Wraca tak, jak po
  ponownym uruchomieniu: wyszukiwanie jest czyszczone, odtwarzany szlak się kończy, karty, które
  masz teraz otwarte, zamykają się, a foldery i karty zestawu wracają przy powiększeniu
  i przesunięciu, które zapisałeś. Wszystko, co od tego czasu usunięto, jest pomijane.
- **Usuń** ▸ usuwa jeden.

### Kilka zestawów roboczych naraz

- **Dodaj do mapy** ▸ *zestaw* (lub **Mapa projektu: Dodaj zestaw roboczy do mapy**) otwiera
  karty zestawu obok kart, które masz otwarte, niczego nie zamykając, jako
  **grupę**: jej karty leżą wewnątrz delikatnego obrysu w kolorze grupy, z
  plakietką z jej nazwą w lewym górnym rogu. Dodaj kolejny zestaw, a przyjdzie jako
  osobna grupa. Otwiera się tylko tyle kart, ile pozwala **Maksymalna liczba otwartych kart**; żadna z twoich
  nie zamyka się dla nich, a wiersz stanu mówi, ile pominięto.
- **Przesuń grupę**, przeciągając jej plakietkę, albo `Alt` i klawiszami strzałek,
  gdy plakietka ma klawiaturę.
- **Menu plakietki** (kliknij ją albo otwórz jej menu kontekstowe): **Zapisz grupę** zapisuje
  karty grupy jako zestaw roboczy o jej nazwie (gdy zestaw roboczy o tej
  nazwie, bez względu na wielkość liter, już pokazuje coś innego, pyta przed jego
  zastąpieniem), **Uporządkuj grupę** rozsuwa jej karty
  tak, by się nie zasłaniały, **Zamknij grupę** je zamyka (przypięte karty zostają), **Rozgrupuj**
  zachowuje karty i usuwa obrys, a **Kolor** ▸ wybiera jeden z sześciu
  kolorów.
- **Karty dołączają do swojej grupy.** Karta otwarta z karty w grupie — Przejdź do
  definicji, wywołujący, odwołania — dołącza do grupy tej karty. Menu
  **Karta** ▸ karty ma **Przenieś do grupy…** (do grupy na mapie albo do nowej, którą
  nazwiesz) oraz **Usuń z grupy**.
- **Zbierz karty** utrzymuje każdą grupę razem, w osobnym rzędzie.
- Grupy, ich kolory i ich karty wracają po ponownym uruchomieniu.

Zestawy robocze są przechowywane dla każdego obszaru roboczego, a menu wymienia tylko zestawy
folderu, który pokazuje Mapa. Wymagają lokalnego folderu.

## Szlaki

Szlak to oprowadzanie po kodzie. Jest przechowywany w folderze projektu
`.editora/map-trails/`, więc zespół może go zatwierdzić i każdy dostaje to samo
oprowadzanie.

- **Utwórz szlak.** Wybierz ⋯ → **Szlaki** ▸ **Nowy szlak…** i nadaj mu nazwę.
  Potem otwórz kartę z kodem, który chcesz pokazać, i wybierz **Dodaj tę kartę jako
  przystanek**, z menu karty lub z ⋯ → **Szlaki**. Napisz notatkę do przystanku
  albo zostaw ją pustą. Przystanek zachowuje plik karty i jej wiersze: deklarację karty
  deklaracji, w przeciwnym razie zaznaczone wiersze, a w przeciwnym razie wiersze w widoku.
- **Odtwórz go.** Wybierz ⋯ → **Szlaki** ▸ **Odtwórz** i nazwę szlaku. Pasek u
  góry mapy pokazuje *Przystanek 3 z 9* i tytuł przystanku, z **‹ ›** do
  przechodzenia, albo `Ctrl+Right` / `Ctrl+Left` (`⌘` w macOS) z mapy, paska
  lub notatki. Polecenia palety *Mapa projektu: Następny przystanek szlaku*
  (`projectMap.trailNext`), *Poprzedni przystanek szlaku* (`projectMap.trailPrevious`)
  i *Zamknij szlak* (`projectMap.trailClose`) robią to samo i można im przypisać
  klawisze.
- **Każdy przystanek** otwiera swoją kartę w wierszach przystanku, z twoją notatką przyklejoną obok
  niej; karta, którą przypniesz podczas przystanku, pozostaje otwarta, gdy oprowadzanie idzie dalej. Jeśli
  zamkniesz kartę przystanku, tytuł paska mówi *(karta zamknięta)*, a kliknięcie go
  pokazuje przystanek ponownie.
- **Zakończ go** przyciskiem **×** paska albo `Escape` na mapie lub w pasku. Oprowadzanie
  kończy się, zanim zamknie się jakakolwiek karta, i zostawia otwartą ostatnią kartę.
- **Edytuj go.** **Edytuj** w pasku lub w ⋯ → **Szlaki** otwiera przystanki szlaku
  w karcie nad mapą. **Przesuń w górę** i **Przesuń w dół** (`Alt+Up` /
  `Alt+Down`), **Usuń** (`Delete`), **Zmień nazwę…** i **Notatka…** zmieniają przystanek;
  **Odtwórz stąd** (`Enter` lub dwukrotne kliknięcie) zaczyna od niego oprowadzanie, a
  **Zmień nazwę szlaku…** zmienia nazwę szlaku. Każda zmiana jest zapisywana od razu, chyba że
  plik w międzyczasie zmienił się na dysku (na przykład po pull): wtedy edytor pokazuje
  szlak w obecnej postaci i niczego nie zapisuje.

### Pliki szlaków

- Nowy przystanek trafia do szlaku, który ostatnio utworzyłeś, odtworzyłeś lub edytowałeś; gdy takiego jeszcze nie ma,
  Editora najpierw pyta o nazwę nowego szlaku.
- Plik szlaku można nazwać lub przemianować ręcznie.
- Przystanek, którego plik zniknął albo którego wiersze wykraczają poza koniec pliku, mówi
  o tym w wierszu stanu.
- Plik szlaku, którego nie da się odczytać, jest wymieniany z podaniem przyczyny i pozostawiany bez zmian,
  a plik zapisany przez nowszą Editorę albo mający więcej niż 200 przystanków lub pola,
  których Editora nie zna, można odtworzyć, ale nie można go edytować.
- Szlaki wymagają lokalnego folderu.

## Duże foldery

- **Projekt lokalny.** Kolumna wyświetla **cały swój folder**, do 50 000
  elementów, więc folder z tysiącami plików możesz przewinąć od góry do dołu.
  Całe foldery wyświetlają łącznie najwyżej 60 000 wierszy; powyżej tego folder kończy się
  wierszem **+N więcej…**.
- **[Projekt SSH](/docs/remote).** Kolumna pokazuje do **300 wierszy**
  folderu i kończy się wierszem **+N więcej…**, który wczytuje kolejne 300; po
  wczytaniu zaznaczenie przechodzi do pierwszego nowego wiersza.
- Nagłówek kolumny pokazuje *wyświetlone/wszystkie*, gdy filtr lub limit ukrywa
  wiersze, a jej własny filtr przeszukuje cały folder, nie tylko już
  wczytane wiersze.

Mapa jako całość pokazuje najwyżej **1200 wierszy**; długi folder liczy się jako jeden
ekran z nich, więc nie wypiera pozostałych kolumn. Kolumna, którą
czytasz, zachowuje swoje wiersze, gdy otwierają się inne kolumny.

- Po osiągnięciu limitu wiersz stanu o tym mówi, a folder, który się
  nie mieści, pozostaje otwarty z wierszem **Nie wczytano** do czasu, aż zamkniesz kolumnę; gdy
  nie ma innej kolumny do zamknięcia, pisz w filtrze długiego folderu, aby znaleźć
  resztę.
- Pusty lub nieczytelny folder otwiera kolumnę, która o tym mówi (nieczytelny
  także w wierszu stanu).
- Folder na wolnym lub zawieszonym punkcie montowania pokazuje **Brak odpowiedzi** zamiast
  wstrzymywać mapę; Mapa więcej na niego nie czeka.

Mapa ponownie wyświetla zawartość folderu tylko wtedy, gdy się zmienił. Otwarcie pliku z
Mapy lub przechodzenie między oknami Editory nie odczytuje ponownie twoich folderów, a
powrót z innego programu tylko sprawdza, które się zmieniły. W projekcie SSH
lista zawartości folderu jest używana ponownie przez 30 sekund.

Pliki są sortowane w porządku naturalnym (`note-2` przed `note-10`) tutaj i w drzewie
Projekt. Folder, którego wszystkie nazwy są skrótami (korpus fuzzingu, pamięć podręczna, magazyn
obiektów), jest sortowany w zwykłym porządku znaków, więc możesz szukać po przedrostku skrótu.

## Zarządzanie plikami

Mapa działa na **jednym wierszu naraz**: jej menu kontekstowe, `F2` i `Delete` działają na
zaznaczony plik lub folder, z działaniami drzewa Nowy, Zmień nazwę, Usuń i przenoszenia.
Zmiana nazwy na zajętą nazwę o tym mówi, a zmiana nazwy, która zmienia tylko wielkość liter,
działa na dyskach bez rozróżniania wielkości liter. Zaznaczanie wielu elementów i przenoszenie przeciąganiem są w
[drzewie Projekt](/docs/workspace#projects), nie na Mapie. Karty podglądu i notatek podążają za
plikiem, którego nazwę zmienisz lub który przeniesiesz wewnątrz Editory.

## Drukowanie i eksportowanie mapy

**Drukuj…** i **PDF…** w menu opcji albo *Mapa projektu: Drukuj…*
(`projectMap.print`) i *Mapa projektu: Eksportuj do PDF…*
(`projectMap.exportPdf`) wyprowadzają **całą mapę**, nie tylko część na ekranie,
z bieżącym przepływem, filtrami, otwartymi gałęziami i położeniem kolumn. Kolumny
są jasne bez względu na motyw.

- Otwarte karty podglądu, notatek i Przeglądu, to, co jest do nich przyklejone, i ich
  łączniki są drukowane tam, gdzie stoją na mapie, tak jak wyglądają na ekranie;
  strony powiększają się, aby objąć kartę poza kolumnami.
- Mapa szersza niż wyższa trafia na stronę poziomą.
- Mapa nieco za duża na jedną stronę jest lekko zmniejszana, z etykietami nie
  mniejszymi niż 6 pt; większa jest dzielona na kilka stron, a
  pasek stanu mówi, na ile. Jeden wydruk lub PDF ma najwyżej 40 stron: większa
  mapa jest zmniejszana, aby się w nich zmieścić, a pasek stanu o tym mówi.
- Długi folder jest wyprowadzany jako jego pierwsze 300 wierszy i wiersz **+N więcej**, a nie
  każdy plik.
- PDF można przeszukiwać: każda nazwa w nim jest tekstem, więc wyszukiwanie,
  zaznaczanie i kopiowanie w przeglądarce PDF do niej sięgają.

Podgląd wydruku i okno zapisu otwierają się nad oknem Mapy. Zobacz
[Drukowanie i eksport do PDF](/docs/print-pdf), aby poznać podgląd i okno zapisu.

⋯ → **Eksportuj** ▸ zapisuje mapę jako obraz:

- **PNG…** zapisuje całą mapę, łącznie z częściami przewiniętymi poza widok, tak jak wygląda przy
  bieżącym powiększeniu i w dwukrotnym rozmiarze, z kartami i ich łącznikami, ale bez paska powiększenia i
  przeglądu. Bardzo duża mapa jest zapisywana mniejsza, do 8192 pikseli na bok.
- **SVG…** zapisuje całą mapę, rozłożoną tak, jak rozkładają ją Drukuj i PDF, z każdą
  nazwą jako tekstem, który można przeszukiwać i kopiować. Pomija otwarte karty.

Okno zapisu otwiera się nad oknem Mapy w folderze projektu, a wiersz
stanu mówi, dokąd trafił plik.
