---
title: Przegląd kodu
description: "Komentuj wiersze plików repozytorium, proponuj zmiany oraz odpowiadaj na wątki przeglądu, rozwiązuj je lub odrzucaj, w edytorze i w diffach."
source: 53ce029cbda3
---

Editora pozwala przeglądać kod tam, gdzie go czytasz. **Wątek przeglądu** to
komentarz do jednego lub kilku wierszy pliku w repozytorium Git, wraz z
odpowiedziami na niego. Wątki podążają za swoimi wierszami, gdy plik się
zmienia, i informują, gdy kod, którego dotyczyły, zniknie. Należą do ciebie i
zostają na tym komputerze, chyba że zdecydujesz się
[trzymać je w projekcie](#keeping-threads-in-the-project).

## Komentowanie wierszy

Zaznacz wiersze (lub ustaw kursor w jednym z nich) i uruchom **Dodaj komentarz
przeglądu** (`review.addComment`) z palety poleceń lub z menu kontekstowego
edytora. Napisz komentarz w polu, które się otworzy; obsługuje on Markdown.
**Komentuj**
go zapisuje.

**Zaproponuj zmianę** (`review.suggestChange`) rozpoczyna komentarz od
zaznaczonych wierszy w bloku sugestii, jak w GitHub:

````markdown
Use a clearer name.

```suggestion
    int retryCount = 3;
```
````

Przeredaguj wiersze w bloku tak, jak powinny wyglądać. Każdy komentarz może w
ten sposób zawierać sugestię, także odpowiedź.

## Czytanie wątku i odpowiadanie na niego

Wątek jest widoczny jako znacznik za swoim ostatnim wierszem, jak code lens
serwera języka: `💬 2 · Use a clearer name.` podaje liczbę komentarzy i początek
pierwszego. Kliknij go albo uruchom **Pokaż wątek przeglądu** (`review.showThread`)
z kursorem w jego wierszach, aby otworzyć jego kartę pod wierszami. Karta
pokazuje każdy komentarz z autorem i czasem oraz to, co proponuje sugestia. Z
niej możesz:

| Przycisk | Co robi |
| --- | --- |
| **Odpowiedz** | Dodaje to, co napisałeś w polu. Odpowiedź na rozwiązany lub odrzucony wątek otwiera go ponownie. |
| **Rozwiąż** / **Otwórz ponownie** | Oznacza wątek jako załatwiony albo z powrotem jako niezałatwiony. |
| **Odrzuć…** | Zamyka wątek bez podejmowania działań, z podanym przez ciebie powodem. Powód jest zachowywany. |
| **Zastosuj sugestię** | Zastępuje wiersze wątku najnowszą sugestią, jako jedną edycję, którą Cofnij wycofuje, i rozwiązuje wątek. Nic nie jest zapisywane, dopóki nie zapiszesz. |
| **Edytuj** | Zmienia twój najnowszy komentarz w wątku. |
| **Usuń** | Usuwa wątek i wszystkie jego komentarze, po zapytaniu. |

**Następny komentarz przeglądu** (`review.next`) i **Poprzedni komentarz
przeglądu**
(`review.previous`) przenoszą kursor od wątku do wątku w pliku i na końcach
zawijają.

![Wątek przeglądu otwarty nad wierszem 50 pliku Shelf.java: ścieżka i wiersz, komentarz o zaokrągleniu sumy częściowej do centów, zanim trafi do sumy, z autorem i czasem, pole odpowiedzi oraz przyciski Odpowiedz, Rozwiąż, Odrzuć, Zastosuj sugestię, Napraw agentem, Edytuj i Usuń](/screenshots/docs/review-comment.png "Wątek komentarza otwarty przy jego wierszu.")

## Gdy kod się zmienia

Wątek jest zakotwiczony w tekście swoich wierszy i odrobinie tego, co je
otacza, tak jak [notatka osobista](/docs/bookmarks-notes). Edycje przesuwają
jego znacznik razem z wierszami; gdy zapisujesz, wątek zostaje tam, gdzie są
teraz jego wiersze. Gdy jego wiersze zostaną zmienione lub usunięte, wątek staje
się **nieaktualny**: jego karta to mówi, a **Zastosuj sugestię** jest
odrzucane, bo wierszy, które miałoby zastąpić, już nie ma. Jeśli wiersze
wrócą, przez cofnięcie lub przywrócenie, wraca też wątek.

Plik, którego nazwę zmienisz lub który przeniesiesz w oknie narzędzi Projekt,
zabiera ze sobą swoje wątki, podobnie folder. **Zapisz jako** tworzy kopię bez
własnych wątków: oryginał je zachowuje.

## W diffie

W diffie obok siebie, którego jedną stroną jest twój plik w postaci z dysku
(plik porównany z HEAD, gałęzią lub rewizją albo zmiana w drzewie roboczym),
margines tej strony oznacza wiersze z wątkiem. Kliknięcie znacznika otwiera
plik przy wątku z jego kartą. **Dodaj komentarz przeglądu** i **Zaproponuj
zmianę** działają tam również, z kursorem lub zaznaczeniem po stronie twojego
pliku.

## Przegląd kilku plików

Przegląd kilku plików (**Przejrzyj zmiany robocze**, **Przejrzyj zmiany w
poczekalni**, schowek, dwie rewizje lub plik łatki) wyświetla je według
rodzaju: najpierw kod źródłowy, potem testy, konfiguracja, dokumentacja i pliki
generowane, takie jak pliki blokad oraz wynik minifikacji lub budowania. W
obrębie kodu źródłowego i w obrębie testów plik, którego używa inny plik
przeglądu, stoi przed tym plikiem, więc czytasz to, co jest używane, przed
tym, co go używa: plik liczy się jako używany, gdy inny go wymienia (jego
nazwę bez rozszerzenia, jako całe słowo). Zwykłe pliki tekstowe i pliki, których
nazwy są krótsze niż trzy znaki, są z tego wyłączone, a pliki, które używają
siebie nawzajem lub niczego, zachowują swoją kolejność.

Pliki generowane są na początku ukryte: **Pokaż N wygenerowanych plików** pod
listą przywraca je, przygaszone, a **Ukryj wygenerowane pliki** ukrywa je
ponownie. Przegląd złożony wyłącznie z plików generowanych pokazuje je
wszystkie. Gdy przegląd ma więcej niż jeden rodzaj plików, mały nagłówek
oznacza, gdzie zaczyna się każdy rodzaj.

**Diff: Poproś Agenta o omówienie przeglądu** wysyła diffy przeglądu, w tej
kolejności, do [Agenta AI](/docs/ai) i pyta, co robi zmiana, gdzie najpewniej
jest błędna i w jakiej kolejności ją czytać. Agent jest proszony, by nie
zmieniał żadnego pliku. Gdy Agent AI jest wyłączony, a Akcje AI włączone, to
samo omówienie piszą zamiast niego Akcje AI; gdy oba są wyłączone, pasek stanu
mówi, co włączyć. Wysyłanych jest do 80 000 znaków diffu; prompt podaje, ile
plików pominięto.

**Diff: Omówienie przeglądu za pomocą Akcji AI** zawsze używa Akcji AI
(dostawcy i modelu z Ustawienia → Akcje AI): omówienie trafia strumieniem do
nowej karty
`walkthrough.md` wyświetlanej jako podgląd Markdown, tak jak **AI: Wyjaśnij
zaznaczenie**, i kończy się nazwą dostawcy i modelu, które je napisały.

## Obejrzane pliki

Przegląd kilku plików (**Przejrzyj zmiany robocze**, **Przejrzyj zmiany w
poczekalni**, schowek lub dwie rewizje) ma przy każdym pliku pole do
oznaczenia go jako obejrzanego i liczy pliki obejrzane do tej pory. Oznaczenie
pliku, który czytasz, przechodzi do następnego, którego jeszcze nie obejrzałeś.
**Diff: Oznacz plik w przeglądzie jako obejrzany**
robi to samo z klawiatury.

Oznaczenia są przechowywane dla każdego repozytorium w folderze konfiguracji
Editory, nigdy w projekcie, więc przegląd otwarty ponownie je pamięta. Plik,
którego diff zmienił się od chwili oznaczenia, znów jest pokazywany jako
nieobejrzany. Pull requesty opisuje strona
[GitHub](/docs/github): ich oznaczenia należą do GitHub.

## Okno Komentarze przeglądu

**Okno narzędzi: Komentarze przeglądu** (`tool.reviews`) wyświetla wątki
repozytorium aktywnego pliku, pogrupowane według plików. Pisz, aby filtrować
według ścieżki, tekstu lub autora. **Rozwiązane i odrzucone** pokazuje także
te wątki. **Enter** lub dwukrotne kliknięcie otwiera wątek przy jego wierszach
z jego kartą, **Delete** go usuwa, a menu każdego wiersza ma **Otwarte**,
**Rozwiąż** lub **Otwórz ponownie** oraz **Usuń**.

![Shelf.java ze znacznikiem komentarza i jego pierwszymi słowami na końcu wiersza 50 oraz okno Komentarze przeglądu po prawej, wyświetlające ten otwarty wątek pod jego plikiem, z polem filtru i przełącznikiem Rozwiązane](/screenshots/docs/review-comments-window.png "Okno Komentarze przeglądu wyświetla wątki projektu według plików.")

## Agenci

Agent połączony przez [MCP](/docs/mcp#review-comments), taki jak Claude Code,
może czytać wątki, dodawać własne w przejrzanych przez siebie wierszach,
odpowiadać i rozwiązywać wątek, gdy zrobi to, o co wątek prosi, z notatką, która
to stwierdza. Jego komentarze noszą jego nazwę; ustalenie, które oznaczy
poziomem ważności, pokazuje go na początku,
`◆ IMPORTANT · Off by one`, a jego karta podaje kategorię. Odpowiadasz na nie,
rozwiązujesz je lub odrzucasz jak każdy inny wątek.

W Claude Code `/mcp__editora__review_changes` prosi go o przejrzenie twoich
niezatwierdzonych zmian i zostawienie tu swoich ustaleń, a
`/mcp__editora__fix_open_comments` prosi go o przepracowanie otwartych wątków
(zobacz [Prompty MCP](/docs/mcp#prompts)).

## Ustalenia

Ustalenie to wątek, który agent oznaczył poziomem ważności: blocker, important,
minor lub nit. **Ustalenia** w oknie Komentarze przeglądu
(`review.toggleFindings`) wyświetlają tylko je, ze wszystkich plików razem, od
najpoważniejszych. Menu każdego wiersza, tak jak karta, ma:

| Wiersz | Co robi |
| --- | --- |
| **Napraw agentem** | Wysyła do panelu [Agent AI](/docs/ai#ai-agent), co naprawić: plik i jego wiersze w obecnej postaci, każdy komentarz i sugestię, jeśli jest. Rozwiąż wątek, gdy to zostanie zrobione. |
| **Kopiuj prompt naprawy** | Kopiuje ten sam tekst, do wklejenia w agencie w terminalu, takim jak Claude Code. Zawiera identyfikator wątku, więc agent z narzędziami MCP Editory może sam rozwiązać wątek. |
| **Odrzuć…** | Zamyka ustalenie z twoim powodem. |

**Napraw wątek przeglądu agentem** (`review.fixWithAgent`) i **Kopiuj prompt
naprawy** (`review.copyFixPrompt`) robią to samo dla wątku przy kursorze.
Działają na każdym wątku, także na twoim komentarzu.

Odrzucone ustalenie pozostaje odrzucone: agent, który próbuje ponownie dodać
ustalenie w tych samych wierszach, zostaje odrzucony i poznaje twój powód.

### Wysyłanie wszystkich komentarzy naraz

**Wyślij komentarze przeglądu do agenta** (`review.sendWaitingToAgent`, w menu AI →
Przejrzyj z agentem, oraz **Wyślij do agenta** u góry okna Komentarze przeglądu)
wysyła do Agenta AI każdy otwarty wątek przeglądanego repozytorium, w którym
ostatnie słowo należy do ciebie, w jednej wiadomości, plik po pliku i wiersz po
wierszu. Komentuj wiersze diffu w miarę czytania, a potem wyślij je wszystkie:
poprawki agenta wracają jako jego następna tura, którą przeglądasz jak każdą
inną. Przycisk liczy oczekujące wątki. Każdy wątek jest wysyłany raz; odpowiedz
na niego (na przykład po odpowiedzi agenta), a znów będzie czekać. Własne
ustalenie agenta nie jest do niego odsyłane, dopóki nie odpowiesz. Rozwiąż
każdy wątek, gdy zostanie załatwiony.

## Trzymanie wątków w projekcie

Wątki są przechowywane w `reviews.json` w
[folderze konfiguracji](/docs/configuration) Editory, dla każdego repozytorium
osobno: prywatnie, dla ciebie i tego komputera. Włącz **Ustawienia → Git →
Trzymaj komentarze przeglądu w projekcie**, aby zamiast tego trzymać wątki
każdego repozytorium w jego własnym `.editora/reviews.json`,
który możesz zatwierdzić i udostępnić. Wątki już zapisane zostają tam, gdzie je
zapisano.

Wszystkie okna dzielą jedną kopię wątków repozytorium. Gdy plik zmieni się na
dysku (pull, przełączenie gałęzi, commit współpracownika), twoje zmiany są do
niego scalane wątek po wątku i komentarz po komentarzu, więc niczyje zmiany
nie giną. Jeśli pliku nie da się odczytać, na przykład dlatego, że scalanie
zostawiło w nim znaczniki konfliktu albo zapisała go nowsza Editora, Editora
nigdy go nie nadpisuje: pasek stanu mówi dlaczego, twoje nowe komentarze są
przechowywane w pamięci i zostają dodane do pliku, gdy znów da się go odczytać
(przy następnym otwarciu jednego z plików repozytorium).
