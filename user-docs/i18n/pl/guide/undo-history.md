---
title: Historia cofania
description: "Wróć do dowolnego niedawnego punktu kontrolnego edycji z bieżącej sesji i odzyskaj niezapisane zmiany po awarii."
source: 23a070508669
---

Podczas edycji Editora prowadzi w ramach sesji **oś czasu punktów kontrolnych**, po jednym na
każdą serię pisania. Jest dokładniejsza niż oparta na zapisach
[Historia lokalna](/docs/local-history) i działa tylko w bieżącej sesji
(nie jest zachowywana, a w trybie dużego pliku i dla dokumentów powyżej
miliona znaków jest wyłączona).

![Plik Pythona z panelem Historia cofania po prawej, wyświetlającym punkty kontrolne ze znacznikami czasu, każdy z wierszem, którego dotyczył](/screenshots/features/undo-history.png "Panel Historia cofania: jeden punkt kontrolny na serię pisania.")

Przechowywanych jest do **50** punktów kontrolnych, w ramach budżetu pamięci, zależnie od tego, który limit
zostanie osiągnięty pierwszy: zwykły plik dostaje wszystkie 50, duży zachowuje mniej. Budżet
jest wspólny dla **wszystkich otwartych plików razem** (64 miliony znaków), a najstarsze
punkty kontrolne znikają pierwsze. Zamknięcie karty od razu zwalnia jej punkty kontrolne.

Zwykłe cofanie (**Edycja: Cofnij**, `C-/` w mapie klawiszy Emacs, `Ctrl+Z` w
pozostałych, `Cmd+Z` w macOS) wycofuje po jednym słowie lub wierszu, a nie całą
serię pisania. Krok cofania kończy się po wpisaniu tekstu zakończonego spacją lub
znakiem nowego wiersza, po usunięciu tekstu obejmującego spację i po przerwie 400 milisekund.
Wklejenie, fragment kodu lub formatowanie to osobny krok.

Zwykłe cofanie jest ograniczone tak samo jak punkty kontrolne: dokument przechowuje do
300 kroków cofania, a kroki cofania wszystkich otwartych dokumentów razem mieszczą nie
więcej niż 64 miliony znaków tekstu. Powyżej tego dokument edytowany najdawniej oddaje najpierw swoje
najstarsze kroki, a każdy dokument zachowuje co najmniej swój ostatni krok. Zamknięcie
karty od razu zwalnia jej kroki cofania.

## Okienko (zalecane)

`undoHistory.jump` (`M-g v` w mapie klawiszy Emacs) otwiera punkty kontrolne aktywnego bufora jako
filtrowalne okienko, każdy z podglądem wiersza z kursorem i czasem utworzenia. Pisz, aby
filtrować, a potem wybierz jeden, aby wrócić do tamtego stanu. Powrót to jedno
przywrócenie, które można cofnąć, więc możesz je cofnąć (`edit.undo`).

![Okienko Historia cofania nad shelf.py: pole filtru i pięć punktów kontrolnych, od najnowszego, każdy z wierszem, którego dotyczył, i czasem utworzenia](/screenshots/docs/undo-history-popup.png "Okienko Historia cofania: wybierz punkt kontrolny, aby do niego wrócić.")

## Okno narzędzi

Okno narzędzi **Historia cofania** (`M-g u`) pokazuje tę samą oś czasu; kliknij dwukrotnie
punkt kontrolny lub naciśnij na nim Enter, aby do niego wrócić. Menu kontekstowe punktu kontrolnego (albo
klawisz Menu lub Shift+F10) zawiera **Przywróć ten stan**, czyli także polecenie
**Historia cofania: Przywróć ten stan** (`undoHistory.restoreSelected`). Jego przycisk na pasku bocznym jest domyślnie wyłączony
(głównym punktem wejścia jest okienko); włącz go w **Ustawienia → Okna narzędzi**
lub poleceniem `tool.undoHistory`.

## Pliki bez cofania

Plik mający 200 000 wierszy lub więcej (albo 16 MB lub więcej) lub mający wiersz z milionem lub więcej znaków otwiera się w
[trybie podglądu](/docs/editing#read-only-and-view-mode), a po włączeniu edycji w
[trybie dużego pliku](/docs/troubleshooting#performance), który nie przechowuje żadnych kroków cofania.
Pisania w nim nie można cofnąć. **Edycja zbiorcza** jest traktowana inaczej,
bo zmienia tekst, na który nie patrzysz: Zamień w plikach, przekształcenie
wierszy, wynik narzędzia zewnętrznego, przepisanie przez AI, edycja agenta AI,
serwera MCP lub wtyczki, edycja serwera języka oraz zastosowanie zmiany z
diffu.

Przed taką edycją Editora zapisuje bieżący tekst pliku, łącznie z niezapisanymi zmianami,
w [Historii lokalnej](/docs/local-history) jako
wersję oznaczoną „Przed ‹operacja› (bez cofania)”, a pasek stanu mówi, gdzie jest
kopia. Edycja czeka chwilę, aż kopia trafi na dysk. Jeśli
kopii nie da się utworzyć (Historia lokalna jest wyłączona, plik nie ma nazwy, jest zdalny lub
zaszyfrowany albo zapis się nie udaje lub nie kończy się na czas), edycja **nie jest
stosowana**, a pasek stanu mówi dlaczego.

## Odzyskiwanie po awarii

Kroki cofania i punkty kontrolne są przechowywane w pamięci. Aby chronić niezapisany tekst przed
awarią, Editora przechowuje też na dysku **kopię odzyskiwania** każdej karty, która ma
niezapisane zmiany, łącznie z buforami bez nazwy, w każdym oknie. Kopie znajdują się w
folderze `recovery/` w [folderze konfiguracji](/docs/configuration).

Kopia jest zapisywana w ciągu sekundy lub dwóch od przerwy w pisaniu i co najmniej
co dziesięć sekund, gdy piszesz dalej; bardzo duże dokumenty są kopiowane rzadziej.
Jest usuwana, gdy zapiszesz plik, przywrócisz go, cofniesz edycje do
zapisanego tekstu lub zamkniesz kartę. Normalne zamknięcie programu nie zostawia żadnej.
[Zaszyfrowane pliki](/docs/encrypted-files) nie dostają kopii odzyskiwania, więc ich tekst
nigdy nie trafia na dysk w postaci niezaszyfrowanej.

### Po nieprawidłowym zamknięciu

Jeśli Editora nie zamknęła się normalnie (awaria, zabicie procesu, wylogowanie, zanik zasilania),
przy następnym uruchomieniu otwiera się okno **Odzyskaj niezapisane zmiany**. Wyświetla ono każdy zachowany bufor z jego
nazwą, położeniem i czasem wykonania kopii oraz oznacza te, które wymagają
uwagi:

- plik **zmienił się na dysku** od czasu wprowadzenia zmian,
- plik **już nie istnieje** lub
- plik jest **zdalny**.

| Przycisk | Działanie |
| --- | --- |
| **Przywróć wszystko** (Enter), **Przywróć zaznaczone** | Otwiera zachowany tekst w niezapisanych kartach |
| **Odrzuć zaznaczone…**, **Odrzuć wszystko…** | Usuwa kopie po potwierdzeniu |
| **Zdecyduj później** (Escape) | Niczego nie zmienia; lista zostanie zaproponowana ponownie przy następnym uruchomieniu |

**Przywracanie nigdy nie zapisuje do twoich plików.** Tekst otwiera się w karcie oznaczonej jako
niezapisana, z kodowaniem i końcami wierszy pliku, i nic nie trafia na
dysk, dopóki nie zapiszesz. Przywrócony plik, który w międzyczasie zmienił się na dysku, jest
traktowany jak każdy inny plik zmieniony pod niezapisanymi zmianami: Editora informuje cię o tym
i pyta, zanim zapis go nadpisze. Jeśli plik jest już otwarty z własnymi niezapisanymi
zmianami albo jest plikiem zdalnym, którego połączenie nie jest otwarte,
odzyskany tekst otwiera się zamiast tego w osobnym buforze bez nazwy.

`file.recoverUnsavedEdits` (**Plik: Odzyskaj niezapisane zmiany…**) ponownie otwiera listę
w dowolnej chwili.

### Ograniczenia i ustawienie

- Bufor powyżej **16 milionów znaków** nie dostaje kopii odzyskiwania. Pasek stanu
  mówi o tym raz; zapisz plik, aby zachować zmiany.
- Karty, które nie są edytorami tekstu (widoki obrazów, hex, PDF, diff i scalania), śledzony
  dziennik i plik wczytany tylko częściowo nie są objęte ochroną.
- Kopia odzyskiwania to zwykły tekst w twoim folderze konfiguracji, czytelny tylko dla twojego
  konta użytkownika tam, gdzie platforma to obsługuje.

Ustawienie to **Przechowuj kopię odzyskiwania niezapisanych zmian** w **Ustawienia →
Obszar roboczy**, domyślnie włączone; przełącza je także `view.toggleCrashRecovery` (**Widok: Przełącz
odzyskiwanie po awarii**). Wyłączenie go usuwa bieżące kopie. Kopie
pozostawione przez wcześniejsze uruchomienie są nadal proponowane.

Inne rzeczy, które Editora proponuje przywrócić po przerwaniu pracy (zapis, który się nie
zakończył, przerwana refaktoryzacja), są opisane w
[Rozwiązywaniu problemów](/docs/troubleshooting#after-a-crash-or-an-interrupted-save).

## Cofnij ostatnie usunięcie

Editora wszędzie pyta w ten sam sposób, zanim coś zostanie utracone. Pytanie
wymienia, co zniknie, przycisk potwierdzenia nosi nazwę samej akcji (Usuń, Odrzuć,
Zamień, Nadpisz, Przywróć) w kolorze czerwonym, a **Anuluj** jest przyciskiem domyślnym: Enter
zachowuje to, co masz, i tylko kliknięcie czerwonego przycisku to usuwa. Gdy
pytanie oferuje obok czerwonej akcji bezpieczną, na przykład Zapisz obok Odrzuć,
domyślna jest zamiast tego bezpieczna akcja. Każde okno dialogowe rysuje Anuluj po lewej stronie
swoich akcji, tak samo w Windows, macOS i Linuksie.

Niektóre rzeczy są usuwane jednym klawiszem i bez pytania, bo pytanie za każdym
razem byłoby męczące: obserwowane wyrażenie; punkt przerwania z warunkiem, komunikatem logu lub
liczbą trafień; grupa lub filtr punktów przerwania; punkt przerwania metody lub punkt obserwacji
pola z warunkiem; punkt przerwania na wyjątku; wartość przypięta do wiersza;
zakładka z mnemonikiem; skrót klawiszowy, który usunąłeś lub zresetowałeś; słowo z twojego
osobistego słownika; ustawienie przywrócone do wartości domyślnej; oraz wartość projektu
zdjęta z ustawienia. Pasek stanu mówi, kiedy jedna z tych rzeczy znika, a
**Edycja: Cofnij ostatnie usunięcie** (`edit.undoRemoval`, w menu **Edycja**) przywraca
ostatnią taką, jaka była: na jej miejscu na liście, z jej warunkiem, jej
stanem wstrzymania lub jej mnemonikiem. Nie ma klawisza, dopóki mu go nie przypiszesz.

- Pamięta dwadzieścia najnowszych usunięć w oknie, dopóki okno się nie zamknie.
- Gdy czegoś nie da się już przywrócić tam, gdzie było (jego plik został zamknięty,
  wiersz brzmi inaczej, klawisz uruchamia teraz inne polecenie, w wierszu jest nowy punkt
  przerwania), mówi o tym i niczego nie zmienia.
- Zwykły punkt przerwania lub zakładka nie są zapamiętywane: klawisz, który je usunął, ustawia
  je ponownie.
- Usunięcie wykonane w Ustawieniach jest zgłaszane na pasku stanu okna edytora i
  cofane z okna edytora.

## Powiązane

To uzupełnia **cofanie na poziomie słów i wierszy**, w którym jedno cofnięcie usuwa słowo lub wiersz,
a nie całą ciągłą serię pisania. Do odzyskiwania w dłuższym okresie, między sesjami,
służy [Historia lokalna](/docs/local-history), która zapisuje
zapisy; [odzyskiwanie po awarii](#crash-recovery) jest jedynym z tych trzech mechanizmów, który
obejmuje tekst, którego nie zapisałeś.
