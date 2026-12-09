---
title: Diff i scalanie
description: "Przeglądy plików, folderów, łatek i zmian Git; edytowalne wyniki; działania na blokach zmian oraz trójstronne rozwiązywanie konfliktów scalania."
source: 734d5d8b4c11
---

Editora ma wbudowaną przeglądarkę diffów i narzędzie do rozwiązywania konfliktów
scalania. Porównania oparte na Git wymagają włączonego [Git](/docs/git);
porównanie dwóch dowolnych plików go
nie wymaga.

## Przeglądarka diffów

Porównuj pliki w osobnej karcie, **obok siebie** lub w widoku **zunifikowanym**,
z tłem dla każdego wiersza, wyróżnieniem słów wewnątrz wiersza, wstęgami zmian
łączącymi powiązane bloki zmian oraz przeglądem całego dokumentu przy prawej
krawędzi.

![Diff obok siebie pliku Themes.java, HEAD po lewej i drzewo robocze po prawej, z jednym wyróżnionym zmienionym wierszem, wyróżnieniem słów w jego obrębie i zwiniętymi niezmienionymi wierszami](/screenshots/features/diff-merge.png "Przeglądarka diffów, obok siebie, ze zwiniętymi niezmienionymi wierszami.")

| Porównanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Z HEAD | `diff.vsHead` | `C-x v =` |
| Z commitem | `diff.vsCommit` | (paleta) |
| Z gałęzią | `diff.vsBranch` | (paleta) |
| Z tagiem | `diff.vsTag` | (paleta) |
| Z innym plikiem | `diff.compareWith` | (paleta) |
| Schowek lub pusty tekst z aktywnym plikiem | `diff.compareClipboard` / `diff.compareBlank` | (paleta) |
| Dwa foldery rekurencyjnie | `diff.compareDirectories` | (paleta) |
| Wszystkie zmiany w poczekalni | `diff.reviewStaged` | (paleta / okno Commit) |
| Wszystkie zmiany poza poczekalnią i nieśledzone | `diff.reviewUnstaged` | (paleta / okno Commit) |
| Otwarcie pliku `.patch`/`.diff` w przeglądarce | `diff.openPatchFile` | (paleta) |

Pozostałe mapy klawiszy domyślnie nie przypisują żadnego z nich;
[lista skrótów klawiszowych](/keybindings) wymienia każdą mapę klawiszy.

Gdy plik jest otwarty, jako strona robocza używany jest jego bieżący (być może
niezapisany) tekst. Zunifikowany plik `.patch`/`.diff` otwiera się jako jeden
przegląd wielu plików z nawigacją, ze stanem i statystykami każdego pliku, a
każdy blok zmian ma numery wierszy podane w jego nagłówku, więc blok zmian w
wierszu 500 jest numerowany od 500, a przerwa między dwoma blokami jest
widoczna. Przeglądy Git zapewniają tę samą nawigację po każdym pliku w
poczekalni lub w drzewie roboczym. Otwarte diffy **odświeżają się na żywo**, gdy
pliki źródłowe zmienią się na dysku lub po operacji Git, takiej jak commit,
dodanie do poczekalni czy checkout, zachowując wybraną zmianę, pozycje
przewinięcia, aktywną stronę i podział listy plików.

Kontrolki porównania mogą ignorować białe znaki lub wielkość liter, używać
inteligentnego wyrównywania wierszy, zwijać niezmieniony kontekst, zawijać
długie wiersze, przełączać układ, zamieniać strony i eksportować łatkę. Dane
binarne i bardzo duże wejścia są sprowadzane do bezpiecznych metadanych lub
ograniczonych porównań wierszy, zamiast być dekodowane lub wyświetlane jako
zwykły tekst, a takie ograniczone porównania pozostają tylko do odczytu. W
bloku przepisanych wierszy usunięte wiersze są wymienione najpierw, a ich
zamienniki po nich, z inteligentnym wyrównywaniem lub bez niego.

Kontrolki są też poleceniami, działającymi na diff, w którym jest klawiatura:

| Działanie | Polecenie |
| --- | --- |
| Porównywanie białych znaków dokładnie, po przycięciu lub wcale | `diff.cycleWhitespace` |
| Zwinięcie lub pokazanie niezmienionych wierszy | `diff.toggleCollapseContext` |
| Zawijanie długich wierszy | `diff.toggleWrapLines` |
| Oznaczanie zmienionych słów wewnątrz zmienionych wierszy | `diff.toggleWordHighlight` |
| Następny / poprzedni plik przeglądu łatki lub folderu | `diff.nextFile` / `diff.previousFile` |
| Otwarcie pliku przy zmienionym wierszu pod kursorem | `diff.openLineInEditor` |
| Eksport porównania jako łatki | `diff.exportPatch` |

**Eksportuj łatkę…** zapisuje bieżące porównanie jako zunifikowany plik
`.patch`. Łatka zachowuje własne końce wierszy każdej strony, więc łatka
utworzona z pliku z końcami wierszy Windows
(CRLF) stosuje się do tego pliku, i zachowuje brak końcowego znaku nowego
wiersza po każdej zmienionej stronie. Plik w kodowaniu jednobajtowym, takim jak
Latin-1 lub Windows-1252, dostaje łatkę w tym kodowaniu; w przeciwnym razie
łatka jest w UTF-8. Łatka jest obliczana w tle, a dwa teksty, które nie mają
prawie nic wspólnego, są zapisywane jako jeden blok zmian. Eksport jest
niedostępny, gdy któraś strona jest binarna lub zbyt duża, by ją wczytać.

Plik `.patch`/`.diff` otwarty do przeglądu można zastosować z przeglądarki:
**Diff: Zastosuj przejrzaną łatkę do drzewa roboczego** (`diff.applyPatchToWorkingTree`)
lub **Diff: Zastosuj przejrzaną łatkę do indeksu** (`diff.applyPatchToIndex`).

Jak utworzyć łatkę ze zmian w poczekalni, zmian poza poczekalnią lub z commitu
albo zastosować ją do drzewa roboczego lub indeksu, opisuje
[Łatki Git](/docs/git#patches).

### Analiza kodu w diffie

Gdy jedną stroną diffu jest twój plik (zmiana w drzewie roboczym albo plik
porównany z HEAD, gałęzią lub rewizją), te polecenia działają z tej strony, w
widoku obok siebie:

- **Pokaż dokumentację (po najechaniu)** odpowiada nad diffem, przy kursorze.
- **Przejdź do definicji** i **Znajdź odwołania** otwierają plik w wierszu i
  kolumnie kursora i działają stamtąd.
- **Pokaż na Mapie** (`projectMap.revealActiveFile`) pokazuje ten plik na
  Mapie projektu.

Używają twoich zwykłych skrótów i działają wszędzie, gdzie kursor stoi w
wierszu twojego pliku: po jego stronie, w niezmienionych wierszach drugiej
strony (to te same wiersze) oraz w widoku zunifikowanym w wierszach
niezmienionych i dodanych.

W wierszu, którego twój plik nie ma, takim jak zmieniony wiersz rewizji lub
usunięty wiersz w widoku zunifikowanym, **Pokaż dokumentację (po najechaniu)** i
**Przejdź do definicji** pytają o samą rewizję. Editora przekazuje tekst rewizji
serwerowi języka twojego pliku jako tymczasowy dokument, obok pliku, ale nigdy
nie zapisany na dysku, zadaje jedno pytanie i znów go zamyka. Definicja
wewnątrz rewizji przenosi tam kursor diffu; definicja gdzie indziej otwiera się
jak zwykle. Serwer języka pliku musi działać (otwórz plik raz, jeśli nie
działa), a rewizja zbyt duża dla niego nie jest wysyłana. Większość serwerów
odpowiada dla takiego dokumentu. Serwer Java odpowiada tylko w folderze,
któremu ufasz, gdzie wczytuje twoje budowanie; gdzie indziej widzi każdy plik
osobno. gopls czyta go jako część pakietu pliku, więc przez chwilę
zgłasza deklaracje rewizji jako zadeklarowane dwukrotnie. rust-analyzer nie
daje odpowiedzi, bo dokument nie jest częścią crate'a. **Znajdź odwołania** i
**Pokaż na Mapie** mówią, że wiersza
nie ma w twoim pliku. W diffie dwóch rewizji nie ma pliku, a polecenia działają
tak jak wszędzie indziej.

## Porównywanie folderów

Kliknij folder w drzewie Projekt prawym przyciskiem, aby rekurencyjnie
porównać go z HEAD, gałęzią, tagiem lub wybraną rewizją. `git.compareBranch`
przegląda każdy plik, który różni się między gałęzią a bieżącą, a Dziennik Git
przegląda commit lub różnicę między dwoma zaznaczonymi commitami (zobacz
[Dziennik Git](/docs/git#git-log)). Możesz też porównać dowolne dwa katalogi
przez
`editora --diff-ui DIR DIR`. Skanowanie działa w tle, respektuje reguły
ignorowania Git po obu stronach, pomija `.git` i wyświetla tylko pliki
zmienione, tylko po lewej lub tylko po prawej, w leniwie wczytywanym przeglądzie.

`editora --diff-ui LEFT RIGHT` uruchamia odizolowany obszar roboczy porównania
bez przywracania zwykłej sesji Editory. Użyj przycisku ze znakiem Editory na
jego pasku narzędzi
(lub **Diff: Opuść okno samego diffa**, `diff.exitDiffMode`), aby przywrócić
pełny interfejs bez zamykania ani ponownego wczytywania porównania. Gdy Editora
już działa, porównanie otwiera się we własnym oknie tego edytora
(zobacz [Jeden edytor, nie dwa](/docs/cli#one-editor-not-two)).

## Stosowanie zmian

Po edytowalnej stronie strzałki na marginesie pozwalają **stosować zmiany blok
po bloku**: pojedynczy szewron w każdym zmienionym wierszu i podwójny szewron
na początku całego bloku zmian. **Zastosuj wszystkie zmiany do pliku
lokalnego** na pasku narzędzi zastępuje edytowalny plik w całości drugą stroną
(po potwierdzeniu). Porównania Git udostępniają też działania Dodaj do
poczekalni, Usuń z poczekalni i Cofnij dla wybranego bloku zmian lub wiersza,
a także Kopiuj blok zmian i Otwórz zmieniony wiersz w edytorze.

Zastosowania przechodzą przez bufor z możliwością cofania, więc **Cofnij** i
**Zapisz** na pasku narzędzi działają na nich, a nic nie trafia na dysk, dopóki
nie zapiszesz. To, która strona jest edytowalna, zależy od porównania (plik
roboczy przy porównaniu z HEAD i z commitem, twój plik lokalny przy porównaniu
z innym plikiem). Końce wierszy i stan końcowego znaku nowego wiersza są
zachowywane, a nieaktualna zawartość lokalna jest odrzucana, a nie nadpisywana.

Przy porównaniu lokalnym **Edytuj wynik** otwiera pod diffem szkic wyniku z
podświetlaniem składni. Edycja szkicu ponownie porównuje po krótkiej przerwie;
zastosowanie go zmienia prawdziwy edytor jako jedną chronioną operację z
możliwością cofnięcia. Nigdy nie jest zapisywany
niejawnie. Szkice wyniku uczestniczą w ochronie przed zamknięciem karty i okna,
więc edytowany wynik nie może zniknąć bez tego samego wyboru Zapisz / Odrzuć /
Anuluj co zwykły bufor. Nieaktualne bloki zmian Git/indeksu są odrzucane, a nie
stosowane do nowszego drzewa roboczego.

Te same działania są dostępne z klawiatury:

| Działanie | Polecenie |
| --- | --- |
| Zastosowanie zmiany pod kursorem lub tylko jej wiersza do pliku lokalnego | `diff.applyChange` / `diff.applyLine` |
| Skopiowanie końcowego znaku nowego wiersza drugiej strony lub jego braku | `diff.applyFinalNewline` |
| Wycofanie ostatniej zastosowanej zmiany | `diff.undoApplied` |
| Zapisanie pliku, do którego zastosowano zmiany | `diff.saveResult` |
| Dodanie do poczekalni, usunięcie z poczekalni lub cofnięcie tylko wiersza pod kursorem | `diff.stageLine` / `diff.unstageLine` / `diff.revertLine` |
| Zastosowanie lub zresetowanie edytowanego wyniku | `diff.applyResult` / `diff.resetResult` |

## Konflikty scalania

Gdy Git ma niescalone etapy indeksu, `merge.resolve` otwiera trójstronne
narzędzie do rozwiązywania konfliktów, używające wspólnego przodka, wersji
naszej i ich. Niezależne i identyczne edycje łączą się automatycznie; rozbieżne
obszary oferują wybór Baza, Nasze i Ich nad edytowalnym Wynikiem. Zastosowanie
można cofnąć i jest ono chronione przed buforem, który zmienił się, gdy
narzędzie było otwarte. Gdy edytujesz Wynik
ręcznie, wybranie innego rozwiązania nie może po cichu wymazać tych edycji.

Narzędzie grupuje zmiany tak jak Git: edycje w sąsiednich wierszach tworzą
jeden konflikt, więc każdy obszar zgłoszony przez Git jako konflikt jest
pokazany i żaden nie jest łączony niepostrzeżenie. Każdy konflikt może przyjąć
**Przyjmij nasze**, **Przyjmij ich**,
**Przyjmij oba** lub **Przyjmij bazę**, a nagłówek liczy, ile jest
rozwiązanych. Konflikt pozostawiony bez rozwiązania jest zapisywany z powrotem
dokładnie tak, jak był.

Jeśli plik różni się od scalenia trzech wersji wykonanego przez Git, na
przykład dlatego, że część konfliktów już rozwiązałeś ręcznie, narzędzie
pracuje na znacznikach konfliktu, które plik nadal ma, a to, co rozwiązałeś,
pozostaje rozwiązane.
Gdy nie potrafi stwierdzić, czego chcesz, najczęściej dlatego, że plik nie ma
już znaczników i wygląda na rozwiązany, pyta: **Zacznij od wersji z Git**
pokazuje znów każdy konflikt, a zastosowanie tego wyniku zastępuje zawartość
pliku;
**Użyj znaczników z pliku** jest oferowane, gdy plik nadal ma znaczniki; Anuluj
zostawia plik bez zmian.

Gdy plik jest jednym z plików repozytorium w konflikcie, a wynik nie ma już
konfliktów, jego zastosowanie także zapisuje plik i dodaje go do poczekalni, co
usuwa go z grupy Konflikty okna Commit. Częściowe rozwiązanie jest tylko
zapisywane
w buforze. Okno Commit to miejsce, gdzie wymienione są pliki w konflikcie, z
działaniami zachowania jednej strony i Oznacz jako rozwiązane oraz kontrolkami
Kontynuuj / Pomiń / Przerwij
dla trwającej operacji; zobacz
[Operacje w toku i konflikty](/docs/git#operations-in-progress-and-conflicts).
