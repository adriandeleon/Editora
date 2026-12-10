---
title: GitHub
description: "Przeglądaj, pobieraj i twórz pull requesty, przesyłaj przeglądy, śledź testy CI i czytaj logi nieudanych przebiegów CI, wszystko przez twoje własne gh CLI."
source: 334ebb1c0733
---

Editora komunikuje się z GitHubem przez [`gh` CLI](https://cli.github.com), które
już masz zainstalowane i w którym jesteś zalogowany. **Editora nigdy nie obsługuje tokenu.**
Wywołuje `gh`, tak samo jak [integracja z Git](/docs/git) wywołuje
`git`, więc wszystko, do czego dociera `gh`, jest dostępne dla Editory, także GitHub
Enterprise, bez żadnej własnej konfiguracji hostów.

Integracja jest **domyślnie włączona**, ale sama się aktywuje, więc pozostaje niewidoczna, dopóki
wszystkie te warunki nie są spełnione:

1. Integracja z GitHubem jest włączona w **Ustawienia → Kontrola wersji → GitHub**,
   a [obsługa Git](/docs/git) jest włączona.
2. `gh` jest w twojej zmiennej `PATH` (albo jego położenie jest ustawione w polu **Polecenie / ścieżka gh** na
   tej stronie Ustawień lub poleceniem **GitHub: Ustaw polecenie gh…**, `github.setCommand`;
   ścieżka ze spacjami działa). Gdy pod ustawioną ścieżką nic się nie uruchamia,
   wiersz **Wykryto** na tej stronie pokazuje **Brak gh w** tej ścieżce.
3. `gh` jest zalogowany (`gh auth status`).
4. Jedno ze zdalnych repozytoriów wskazuje na host GitHub.
5. Repozytorium ma otwarty pull request, zgłoszenie lub uruchomienie przepływu pracy.

Jeśli którykolwiek z tych warunków nie jest spełniony, okno narzędzi i wskaźnik na pasku stanu się nie pojawiają, a
każde polecenie podaje powód.

### Wymagania i hosty

- **`gh` 2.50 lub nowszy** jest potrzebny do [wskaźnika testów na
  pasku stanu](#ci-checks-in-the-status-bar) i polecenia **GitHub: Pokaż testy
  pull requesta**. Ze starszym `gh` wszystko inne działa; Ustawienia, Doctor i
  polecenie testów podają, która wersja jest potrzebna.
- **`gh` 2.81 lub nowszy** jest potrzebny do nazwy konta w
  [wierszu informacji](#the-info-row) okna narzędzi.
- **Liczy się każde zdalne repozytorium**, nie tylko `origin`, a obie postaci URL są rozpoznawane,
  także postać scp bez użytkownika (`github.example.com:org/repo`).
- **Aliasy hostów SSH i port 443**: zdalne repozytorium takie jak `git@github-work:org/repo.git`,
  którego host jest aliasem `Host` w `~/.ssh/config` (dwa konta w jednej witrynie), jest
  rozpoznawane po hoście, który alias oznacza, tak jak podaje go `ssh -G` (na
  komputerze, na którym jest repozytorium, w przypadku zdalnego folderu). Adres GitHuba
  SSH przez port 443, `ssh.github.com`, liczy się jako github.com. Po edycji
  `~/.ssh/config` lub pliku, który dołącza przez `Include`, nowe aliasy są
  wykrywane same; **GitHub:
  Odśwież** ponownie pyta `ssh`.
- **GitHub Enterprise**: host jest traktowany jako GitHub, gdy `gh` ma na nim konto,
  więc host Enterprise, dla którego uruchomiłeś `gh auth login --hostname`, działa tak jak
  github.com.
- **Zdalne foldery**: repozytorium w [zdalnym folderze](/docs/remote) używa
  własnego `gh` hosta, zalogowanego tam (polecenie **GitHub CLI** dla każdego hosta można ustawić
  w Ustawienia → Zdalne). Linki nadal otwierają się w twojej lokalnej przeglądarce.
- **Kontenery i WSL**: projekt, którego narzędzia [działają w kontenerze](/docs/remote#tools-in-a-container)
  lub w dystrybucji WSL, używa `gh` znalezionego tam i tam zalogowanego.

### Gdy obsługa Git jest wyłączona lub GitHub jest nieosiągalny

GitHub działa na bazie integracji z Git. Gdy obsługa Git jest wyłączona, każde polecenie GitHub
mówi, że funkcje GitHuba wymagają obsługi Git, i podaje polecenie, które ją
włącza (**Widok: Przełącz obsługę Git**, `view.toggleGit`).

Brak połączenia z siecią nie wyłącza integracji. Jeśli `gh` ma konto, ale nie można połączyć się
z GitHubem, aby sprawdzić logowanie, polecenia i okno narzędzi pozostają
dostępne, Ustawienia pokazują, że nie udało się sprawdzić logowania, a polecenie,
które nadal nie może połączyć się z GitHubem, pokazuje własny błąd sieciowy `gh`. Logowanie, które
GitHub odrzuca, jest zgłaszane jako takie, z radą, aby uruchomić `gh auth refresh`.
Przy kontach na kilku hostach repozytorium na hoście, którego logowanie zostało
odrzucone, mówi o tym i podaje polecenie dla tego hosta (`gh auth refresh -h <host>`),
zamiast tylko ukrywać okno narzędzi. Fork ze zdalnym repozytorium na tym hoście
i drugim na hoście, na którym jesteś zalogowany, nadal działa, chyba że zdalne repozytorium, którego użyłby `gh`
(najpierw `upstream`, potem `github`, potem `origin`), jest tym odrzuconym. Organizacja, która wymaga
pojedynczego logowania (SAML) dla tokenu `gh`, jest zgłaszana raz, z radą, aby
autoryzować `gh`; Editora nie pyta ponownie, dopóki nie uruchomisz **GitHub: Odśwież**.

## Logowanie

Uwierzytelnianie odbywa się poza edytorem. Uruchom:

```bash
gh auth login
```

Editora odczytuje wynik, ale nigdy nie przechowuje, nie wysyła ani nie prosi o
własne poświadczenia. Brakujący lub wylogowany `gh` jest sprawdzany ponownie, gdy
następne polecenie GitHub go potrzebuje, więc instalacja `gh` lub zalogowanie działa
bez ponownego uruchamiania. **GitHub: Odśwież** (`github.refresh`) wykrywa go ponownie na
żądanie.

## Przegląd pull requesta

**GitHub: Przejrzyj diff pull requestu…** (`github.viewPrDiff`) wyświetla otwarte pull
requesty i otwiera wybrany jako kartę **zmienionych plików**, wzorowaną na
widoku przeglądu samego GitHuba:

- Każdy zmieniony plik jest wymieniony z literą stanu i liczbami `+` / `−`
  dla tego pliku.
- Opis pull requesta jest renderowany jako **Markdown** na karcie nad listą.
  Długie opisy zwijają się za przełącznikiem *Pokaż więcej*.
- Kliknięcie pliku otwiera **diff tylko do odczytu** tego pliku (baza względem head).
- **Otwórz wszystkie** otwiera wszystkie pliki naraz. Powyżej tuzina plików najpierw prosi o potwierdzenie.

Karta ma też linki *Otwórz w GitHubie*, *Prześlij recenzję…* i *Odśwież*
(`github.openReviewedPr`, `github.submitReview`, `github.refreshReviewedPr`),
a **Otwórz wszystkie** to w palecie **GitHub: Otwórz wszystkie przeglądane pliki**
(`github.openReviewedFiles`).
Pull request z jednym plikiem otwiera tę samą kartę, więc jego opis i te linki
pozostają dostępne. Ponowne uruchomienie polecenia dla pull requesta, który już jest otwarty,
zaznacza i odświeża tę kartę zamiast otwierać drugą.

![Karta zmienionych plików pull requesta: opis wyrenderowany jako Markdown na karcie, linki Otwórz w GitHubie, Prześlij recenzję… i Odśwież oraz zmienione pliki z literami stanu i liczbami plusów i minusów](/screenshots/docs/github-pr-review.png "Przegląd diffu pull requesta: opis, lista plików i diff tylko do odczytu na jedno kliknięcie.")

W każdym diffie tylko do odczytu `n` i `p` przechodzą do następnej i poprzedniej zmiany, więc
możesz przeczytać plik od początku do końca bez sięgania po mysz. Każdy blok zmian jest pokazany
z prawdziwymi numerami wierszy, a brak końcowego znaku nowego wiersza jest oznaczony.

### Obejrzane pliki i zmiany od ostatniego przeglądu

Każdy wiersz pliku ma pole **Obejrzane**, a nagłówek liczy, ile plików
obejrzałeś. Oznaczenia należą do samego GitHuba, tak jak w witrynie: podążają
za tobą na inne komputery, a GitHub usuwa oznaczenie pliku, który
zmieni się po obejrzeniu.

Gdy pull request ma nowe commity od twojego ostatniego przesłanego przeglądu,
**Zmiany od twojego ostatniego przeglądu** otwiera jedną kartę przeglądu tylko z tym, co się zmieniło
między przejrzanym commitem a head. Jeśli gałąź przeszła od tego czasu rebase lub
merge, GitHub porównuje oba commity takie, jakie są, więc mogą pojawić się też zmiany z
gałęzi bazowej; pasek stanu o tym mówi. Jeśli wymuszony push usunął
przejrzany commit, GitHub nie może go porównać, a Editora o tym mówi.

### Duże pull requesty

GitHub odmawia utworzenia jednego diffu dla pull requesta z ponad 300
plikami lub 20 000 wierszy. Editora buduje wtedy przegląd z listy plików GitHuba,
a informacja na karcie przeglądu o tym mówi. Pliki, których zmiany są zbyt
duże dla tej listy, są zliczane w informacji i można je otworzyć na GitHubie. Jeśli
sama lista jest ucięta, karta podaje, ile plików pokazuje.

Selektory za **Przejrzyj diff pull requestu…** i **Przełącz na pull request…**
wyświetlają pierwsze 200 otwartych pull requestów i mówią o tym, gdy jest ich więcej; okno
narzędzi może wczytać resztę.

### Przesyłanie przeglądu

**GitHub: Prześlij recenzję pull requesta…** (`github.submitReview`) lub link *Prześlij
recenzję…* na karcie przeglądu otwiera mały formularz: wybierz **Zatwierdź**, **Zażądaj
zmian** lub **Komentarz** i dodaj treść. Formularz zaczyna od **Komentarz**, więc
przesłanie go bez wpisanego tekstu nic nie robi; zatwierdzenie trzeba wybrać i
dopiero wtedy treść może być pusta. Formularz pozostaje otwarty, gdy działa `gh`, i zachowuje
to, co wpisałeś, jeśli przesłanie się nie powiedzie.

Przegląd przesłany z karty przeglądu dotyczy commitu, który karta pokazywała: jeśli
podczas czytania wypchnięto nowe commity, twoje zatwierdzenie dotyczy commitu, który
przejrzałeś, a nie ich. Odśwież kartę, aby przejrzeć najnowszy commit. Jeśli
odświeżenie nie może ponownie odczytać szczegółów pull requesta, karta zachowuje pliki, które
pokazywała, i o tym mówi, zamiast pokazywać nowe zmiany pod starym commitem; odśwież
ponownie przed przesłaniem. Jeśli commity zostaną wypchnięte podczas wczytywania karty,
pliki mogą należeć do innego commitu niż szczegóły: karta o tym mówi, a dopóki
jej nie odświeżysz, przegląd z niej nie jest powiązany z commitem. Przegląd pull
requesta pod adresem GitHub Enterprise z numerem portu również nie jest powiązany z
commitem.

### Komentarze do wierszy i wątki

Diff pliku otwarty z karty przeglądu pokazuje wątki przeglądu pull requesta
z GitHuba: znak na marginesie po tej stronie i przy tym wierszu, którego każdy wątek dotyczy.
Kliknij go, aby przeczytać wątek, odpowiedzieć, **Rozwiąż** lub **Otwórz ponownie** go albo otworzyć go na
GitHubie. Wiersz podsumowania karty przeglądu liczy otwarte i rozwiązane wątki.

Aby skomentować wiersze, umieść na nich kursor (lub zaznacz zakres) po dowolnej stronie
i uruchom **Dodaj komentarz przeglądu** (`review.addComment`) albo kliknij **Komentuj tutaj**
na karcie wiersza. Komentarz jest **wersją roboczą**: jest przechowywany na karcie przeglądu, a nie
wysyłany. Blok `suggestion` w nim staje się sugerowaną zmianą GitHuba. Wersje robocze są
oznaczone tak jak wątki, a ich karta pozwala je edytować lub usuwać. **Prześlij
recenzję…** wysyła je wszystkie z przeglądem, jako jego komentarze do wierszy, dla commitu,
który pokazywała karta. Zamknięcie karty przeglądu z wersjami roboczymi najpierw pyta: **Zachowaj wersje robocze**
pozostawia ją otwartą.

Wersje robocze są też zapisywane, więc awaria ich nie gubi: przy następnym otwarciu
pull requesta wracają. Jeśli do tego czasu ma on nowszy commit head, ich wiersze
mogły się przesunąć, więc są pokazywane na karcie przeglądu do przeczytania lub usunięcia i
nigdy nie są wysyłane. Gdy wersje robocze czekają, **Odśwież** nie przenosi karty na nowszy commit
head; najpierw je prześlij lub usuń. Komentarz do zakresu pozostaje w obrębie jednego bloku zmian
diffu.

Wątek, którego wierszy nie ma już w diffie (GitHub nazywa go nieaktualnym), nie ma
wiersza do oznaczenia. Karta przeglądu wymienia te rozmowy pod podsumowaniem, gdzie
możesz je przeczytać, odpowiedzieć na nie i je rozwiązać.

Odpowiedzi i rozwiązania trafiają do GitHuba, gdy je klikniesz; wersje robocze trafiają tylko z
przeglądem, który przesyłasz. Odpowiedź, której wysłanie się nie powiedzie, zostaje na swojej karcie, a pasek stanu podaje,
co zgłosił `gh`. Jeśli odpowiedź lub przegląd trwa tak długo, że zostaje zatrzymany, mógł
mimo to dotrzeć do GitHuba: wątki są odczytywane ponownie, więc sprawdź, zanim
wyślesz go jeszcze raz.

## Praca z pull requestami

- **GitHub: Przełącz na pull request…** (`github.checkoutPr`) wybiera otwarty pull
  request i pobiera jego gałąź. Niezmodyfikowane otwarte pliki są wczytywane ponownie z
  dysku, a widoki Git się odświeżają, tak samo jak przy przełączaniu gałęzi.
  Z odłączonego HEAD Editora najpierw pyta, czy porzucić utworzone tam commity,
  których nie trzyma żadna gałąź ani tag, tak jak przy każdym innym przełączeniu.
- **GitHub: Utwórz pull request…** (`github.createPr`) tworzy go z
  bieżącej gałęzi. Zobacz [Tworzenie pull requesta](#creating-a-pull-request).
- **GitHub: Otwórz plik w GitHub** (`github.openOnGitHub`) otwiera aktywny plik
  w przeglądarce na wierszu z kursorem, w bieżącej gałęzi. Działa to przez
  `gh browse`, więc pozostaje poprawne w GitHub Enterprise i w repozytoriach, których
  gałąź domyślna zmieniła nazwę.

### Tworzenie pull requesta

**GitHub: Utwórz pull request…** (także przycisk *Utwórz pull request…* na
pasku narzędzi okna narzędzi) najpierw sprawdza gałąź, a potem otwiera formularz, który jest już
wypełniony.

Zanim formularz się otworzy:

- **Gałąź domyślna** repozytorium jest odrzucana z komunikatem, który prosi o
  przełączenie na gałąź, którą chcesz poddać przeglądowi. Tak samo odłączony HEAD.
- Jeśli gałąź **ma już otwarty pull request**, Editora pokazuje jego numer
  i tytuł oraz proponuje **Otwórz pull request** zamiast formularza, który `gh` by
  odrzucił.

Formularz zaczyna od tego, co zawiera gałąź:

- **Tytuł i opis** pochodzą z commitów gałęzi. Jeden commit daje swój
  temat i treść. Kilka commitów daje tytuł utworzony z nazwy gałęzi i
  listę punktowaną tematów commitów, od najstarszego.
- Jeśli repozytorium ma **szablon pull requesta**, opisem jest zamiast tego
  szablon.
- **Z gałęzi** pokazuje gałąź, z której pochodzi pull request.
- **Gałąź bazowa** to lista wyboru z gałęziami zdalnego repozytorium, z zaznaczoną
  gałęzią domyślną repozytorium. Możesz też wpisać nazwę gałęzi; pozostawienie
  pustego pola używa gałęzi domyślnej.
- **Recenzenci**, **Przypisani** i **Etykiety** przyjmują wartości oddzielone przecinkami, a
  **Utwórz jako wersję roboczą** otwiera pull request jako wersję roboczą.
- Gdy gałąź nie ma upstreamu lub jest przed nim, proponowane jest pole wyboru **Najpierw
  wypchnij gałąź … do origin**, już zaznaczone, aby pull request
  zawierał twoje najnowsze commity.

Formularz pozostaje otwarty, gdy działa `gh`. Jeśli utworzenie się nie powiedzie, zachowuje to, co wpisałeś.

## Okno narzędzi

Okno narzędzi **GitHub** (`M-g p` lub `tool.github`) ma cztery segmenty:

- **Pull requesty** i **Zgłoszenia**, w których dwukrotne kliknięcie lub `Enter` otwiera przegląd
  diffu pull requesta lub otwiera zgłoszenie w przeglądarce. Menu prawego przycisku
  każdego wiersza oferuje przełączenie, przegląd diffu, otwarcie w GitHubie i kopiowanie adresu URL.
- **Uruchomienia**, z listą ostatnich uruchomień przepływów pracy GitHub Actions ze znakiem stanu.
  Menu wiersza oferuje podgląd logu błędów, ponowne uruchomienie, ponowne uruchomienie nieudanych zadań, anulowanie, otwarcie i
  kopiowanie adresu URL, każde włączone tylko tam, gdzie ma sens dla stanu danego uruchomienia. Uruchomienie
  czekające na zatwierdzenie na GitHubie (⏸, na przykład pull request
  nowego współtwórcy) nie jest błędem: nie ma logu i nie ma tu czego uruchamiać ponownie; otwórz je
  na GitHubie, aby je zatwierdzić.
- **Powiadomienia**, twoje powiadomienia GitHub dla tego repozytorium; zobacz
  [Powiadomienia](#notifications).

**GitHub: Pokaż pull requesty** (`github.showPrs`), **GitHub: Pokaż zgłoszenia**
(`github.showIssues`), **GitHub: Pokaż uruchomienia przepływów** (`github.showRuns`) i
**GitHub: Pokaż powiadomienia** (`github.showNotifications`) otwierają okno na
danym segmencie. Menu wierszy otwierają się też klawiszem Menu,
a do przycisków segmentów można dojść klawiszem Tab. Na pasku narzędzi widać wskaźnik postępu,
gdy `gh` pracuje.

![Okno narzędzi GitHub na segmencie Uruchomienia: przyciski Pull requesty, Zgłoszenia i Uruchomienia, wiersz informacji z adresem URL repozytorium, gałęzią master i kontem adriandeleon, pole filtra oraz ostatnie uruchomienia przepływów, każde ze znakiem stanu, nazwą przepływu i tematem commitu](/screenshots/docs/github-tool-window.png "Okno narzędzi GitHub: pull requesty, zgłoszenia i uruchomienia przepływów, prosto z gh.")

Okno jest **powiązane z repozytorium, a nie z plikiem**, więc nie zmienia się, gdy przełączasz
karty, także na kartę Ekran powitalny.

### Wiersz informacji

Wiersz pod paskiem narzędzi pokazuje, na co patrzy okno:

- **Adres URL repozytorium**, tak jak `gh` ustalił go dla tego folderu. Kliknij go, aby otworzyć
  repozytorium na GitHubie; kliknij prawym przyciskiem, aby skopiować adres URL. **GitHub: Otwórz
  repozytorium na GitHubie** (`github.openRepository`) i **GitHub: Kopiuj
  URL repozytorium** (`github.copyRepositoryUrl`) robią to samo z palety.
  Listy i każda akcja na uruchomieniach dotyczą tego repozytorium.
- Pobrana **gałąź**.
- **Konto GitHub**, na które `gh` jest zalogowany na tym hoście (wymaga `gh` 2.81 lub
  nowszego).

### Stan, „Moje” i wczytywanie kolejnych

Listy pull requestów i zgłoszeń są pobierane dla jednego stanu naraz. Lista wyboru
stanu na pasku narzędzi oferuje **Otwarte** (domyślnie), **Zamknięte**, **Scalone**
(tylko pull requesty) i **Wszystkie**. **Moje** (`github.toggleMine`) zawęża
listę do tych, które otworzyłeś; dotyczy jednocześnie pull requestów i zgłoszeń.
Uruchomienia nie mają żadnej z tych kontrolek, a powiadomienia mają tylko listę wyboru stanu, z
**Nieprzeczytane** (domyślnie) i **Wszystkie**. **GitHub: Odśwież listę** (`github.refreshList`)
pobiera ponownie pokazaną listę.

Lista pokazuje pierwsze 50 pull requestów, zgłoszeń lub powiadomień albo pierwsze 30 uruchomień. Gdy
jest ich więcej, ostatni wiersz brzmi *Wyświetlono pierwsze N — wczytaj więcej*; aktywowanie
go pobiera następną porcję.

### Filtrowanie i klawisze

Wszystkie segmenty dzielą **jedno pole filtra**. Dopasowuje wszystko, co wiersz
pokazuje lub ma w podpowiedzi (numer, tytuł, autora, gałąź, stan, etykiety oraz rodzaj
i powód powiadomienia), a początkowy
`#` jest opcjonalny, więc `42` i `#42` znajdują PR 42. Filtr czyści się, gdy przełączasz
segment (zapytanie wpisane dla pull requestów nic nie znaczy dla uruchomień), i przetrwa
odświeżenie.

Filtr przeszukuje już wczytane wiersze. Gdy nie znajdzie żadnego z nich, a
GitHub ma ich więcej, wiersz proponuje **wyszukanie w GitHubie** tego tekstu (pull requesty
i zgłoszenia), co wyświetla to, co znajdzie GitHub, łącznie z opisami. W pull
requestach numer taki jak `#1234` proponuje zamiast tego otwarcie tego pull requesta.
Zmiana filtra wraca do zwykłej listy.

Okno otwiera się z fokusem w filtrze i zaznaczonym pierwszym wierszem. `C-n` /
`C-p` przesuwają zaznaczenie **bez opuszczania pola**, Down przechodzi do listy (gdzie
same `n` / `p` też przesuwają, bo lista nie ma pola tekstowego), a Enter otwiera.

### Działanie na zaznaczonym wierszu z palety

Te polecenia działają na wierszu zaznaczonym w oknie narzędzi, więc można je uruchamiać
z palety lub przypisać do klawiszy:

- **GitHub: Otwórz zaznaczony wiersz na GitHubie** (`github.openSelected`) otwiera
  zaznaczony pull request, zgłoszenie lub uruchomienie w przeglądarce.
- **GitHub: Przejrzyj zaznaczony pull request** (`github.reviewSelectedPr`) i
  **GitHub: Przełącz na zaznaczony pull request** (`github.checkoutSelectedPr`)
  przeglądają lub pobierają zaznaczony pull request.
- **GitHub: Pokaż dziennik błędów zaznaczonego uruchomienia** (`github.viewSelectedRunLog`)
  pokazuje log nieudanych zadań zaznaczonego uruchomienia.
- **GitHub: Pokaż zadania wybranego przebiegu** (`github.showRunJobs`) i **GitHub:
  Pobierz artefakty wybranego przebiegu** (`github.downloadRunArtifacts`) zagłębiają się
  w zaznaczone uruchomienie; zobacz [Zadania i artefakty uruchomienia](#a-runs-jobs-and-artifacts).

- **GitHub: Uruchom ponownie zaznaczone uruchomienie przepływu** (`github.rerunRun`) uruchamia ponownie
  zaznaczone uruchomienie. Uruchomienie, które nadal trwa, musi się najpierw zakończyć lub zostać anulowane.
- **GitHub: Uruchom ponownie nieudane zadania zaznaczonego uruchomienia** (`github.rerunFailedJobs`)
  uruchamia ponownie tylko nieudane zadania nieudanego uruchomienia.
- **GitHub: Anuluj zaznaczone uruchomienie przepływu** (`github.cancelRun`) anuluje uruchomienie w kolejce
  lub w toku, po zapytaniu: anulowanego uruchomienia nie można wznowić, można je tylko uruchomić ponownie
  od początku.
- **GitHub: Kopiuj adres URL zaznaczonego wiersza** (`github.copyUrl`) kopiuje adres URL GitHuba
  zaznaczonego pull requesta, zgłoszenia, uruchomienia lub powiadomienia.
- **GitHub: Oznacz zaznaczone powiadomienie jako przeczytane** (`github.markNotificationRead`)
  oznacza zaznaczone powiadomienie jako przeczytane na GitHubie.

Gdy żaden wiersz nie jest zaznaczony, każde z nich o tym mówi i prosi o zaznaczenie wiersza.

## Powiadomienia

Segment **Powiadomienia** wyświetla twoje powiadomienia GitHub tylko dla tego
repozytorium (powiadomienia innych repozytoriów zostają na GitHubie), od najnowszych. Każdy wiersz
pokazuje kropkę, gdy jest nieprzeczytany, czego dotyczy powiadomienie (pull request,
zgłoszenie, uruchomienie przepływu lub zestaw testów, wydanie, dyskusja, commit), jego tytuł, dlaczego
je dostałeś (prośba o przegląd, wzmianka, przypisanie, autorstwo, komentarz, aktywność CI,
zmiana stanu, subskrypcja, wzmianka zespołu, …) i jak dawno się zmieniło. Lista
wyboru stanu przełącza między **Nieprzeczytane** a **Wszystkie**.

Dwukrotne kliknięcie lub `Enter` otwiera powiadomienie: pull request otwiera swoją kartę
przeglądu, tak jak jego wiersz w Pull requestach, a wszystko inne otwiera się na GitHubie w
przeglądarce (uruchomienie przepływu lub zestaw testów otwiera stronę Actions repozytorium).
Otwarcie powiadomienia oznacza je na GitHubie jako przeczytane. Menu wiersza oferuje **Oznacz jako
przeczytane**, otwarcie na GitHubie i kopiowanie adresu URL.

- **GitHub: Oznacz zaznaczone powiadomienie jako przeczytane** (`github.markNotificationRead`)
  oznacza zaznaczony wiersz jako przeczytany bez otwierania go.
- **GitHub: Oznacz wszystkie powiadomienia jako przeczytane** (`github.markAllNotificationsRead`)
  oznacza wszystkie powiadomienia tego repozytorium jako przeczytane, a potem wyświetla je ponownie.

Powiadomienia wymagają tokenu `gh` z zakresem `notifications` (lub `repo`). Gdy
token go nie ma, segment o tym mówi; uruchom `gh auth refresh -s notifications`
i odśwież listę. Editora nie odpytuje o powiadomienia ani nie pokazuje dla nich plakietki:
lista jest pobierana, gdy otwierasz segment lub go odświeżasz.

Okno GitLab ma w tym miejscu segment **Lista zadań do zrobienia**; zobacz
[GitLab (alfa)](/docs/gitlab#the-to-do-list).

## Czytanie nieudanego uruchomienia CI

Dwukrotne kliknięcie nieudanego uruchomienia lub
uruchomienie **GitHub: Pokaż log błędów CI…** (`github.viewRunLog`) wczytuje log
błędów tego uruchomienia do karty **CI** wspólnej konsoli
[Wyjście](/docs/build-tools), z kolorowymi błędami i ostrzeżeniami.

**Ramki stosu są klikalne.** Log CI wypisuje ścieżki takie, jakie
istniały na maszynie wykonawczej, na przykład
`/home/runner/work/your-repo/your-repo/src/main/java/…`, której nie ma na
twoim komputerze. Editora mapuje je z powrotem na twoją lokalną kopię, dopasowując
coraz krótsze końcówki ścieżek względem repozytorium, więc kliknięcie ramki w czerwonym
buildzie otwiera plik na tym wierszu.

Logi są pobierane raz, bo log zakończonego uruchomienia już nie rośnie. Bardzo duży
log jest przycinany do ostatnich 3000 wierszy, gdzie jest błąd, z
informacją, że wcześniejsze wyjście pominięto. Przycisk **Zatrzymaj** konsoli zatrzymuje `gh`,
gdy log nadal się pobiera, i to samo robi poproszenie o inny log.

## Zadania i artefakty uruchomienia

Menu wiersza uruchomienia ma też **Pokaż zadania…** i **Pobierz artefakty…**, dla każdego
uruchomienia, niezależnie od jego stanu.

**Pokaż zadania…** (`github.showRunJobs`) wyświetla zadania uruchomienia z ich stanem i
czasem działania każdego (lub *w toku*, *nie rozpoczęto*). Wybierz jedno, aby zobaczyć jego **cały
log** na karcie CI, z tymi samymi klikalnymi ramkami stosu i tym samym ogonem 3000
wierszy co log błędów. To sposób na dotarcie do zadania, które się powiodło. GitHub udostępnia
log zadania dopiero po zakończeniu całego uruchomienia (`gh run view --log` odmawia
wcześniej), więc dla zadania, które nadal działa, lub zadania z uruchomienia, które jeszcze trwa,
pasek stanu mówi o tym zamiast tego; w GitLab log działającego zadania jest pokazywany w takiej postaci, w jakiej jest
do tej pory.

**Pobierz artefakty…** (`github.downloadRunArtifacts`) wyświetla to, co uruchomienie
wysłało, z rozmiarem każdego artefaktu. Wybierz jeden i wskaż folder: Editora
pobiera go i rozpakowuje tam (`gh run download`) do folderu o nazwie
artefaktu, a pasek stanu mówi gdzie. Artefakt po upływie okresu
przechowywania jest wymieniony jako *wygasł* i nie jest pobierany, bo GitHub nie ma już jego
plików. W zdalnym projekcie (SSH, WSL lub kontener) Pobierz artefakty nie jest
jeszcze dostępne: `gh` działa na zdalnym hoście i zapisałby tam pliki.

Potoki GitLab też mają oba; zobacz [GitLab (alfa)](/docs/gitlab#a-pipelines-jobs-and-artifacts).

## Testy CI na pasku stanu

Gdy bieżąca gałąź ma pull request, pasek stanu pokazuje zwarty wskaźnik
testów (ptaszek, krzyżyk lub kółko oraz liczba błędów), który podaje numer
pull requesta. Pojawia się sam: Editora pobiera testy raz
na repozytorium i gałąź, bez czekania na polecenie. Jego podpowiedź podaje liczbę
testów zaliczonych, nieudanych, oczekujących i pominiętych.

Gdy test nadal oczekuje, wskaźnik aktualizuje się sam. Editora pyta
ponownie po 15 sekundach, potem po 30 sekundach, 1 minucie i 2 minutach, potem co 5
minut, i przestaje po około dwóch godzinach. Odpytanie, które przypada, gdy okno
nie ma fokusu, czeka, aż go odzyska. Gdy nic nie oczekuje, nie ma
**żadnego odpytywania w tle**; **GitHub: Odśwież** pobiera testy ponownie.

Wskaźnik wymaga `gh` 2.50 lub nowszego.

### Lista testów

Kliknij wskaźnik lub uruchom **GitHub: Pokaż testy pull requesta**
(`github.showChecks`), aby otworzyć listę testów pull requesta. Nieudane testy
są pierwsze, potem oczekujące. Każdy wiersz pokazuje stan testu, jego nazwę i
jego przepływ pracy, z:

- **Otwórz**, które otwiera ten test na GitHubie.
- **Pokaż log błędów**, dla nieudanego zadania GitHub Actions, które wczytuje log do
  karty **CI**, jak opisano w [Czytanie nieudanego
  uruchomienia CI](#reading-a-failed-ci-run). Test zgłoszony przez zewnętrzną usługę nie ma
  logu, który `gh` może pobrać, więc oferuje tylko link.

Lista ma własny przycisk **Odśwież** i można jej używać z klawiatury (Tab,
Enter, Escape).

Gdy `gh` nie może sprawdzić testów (brak sieci, limit zapytań, odrzucone logowanie),
nie jest to traktowane jako brak pull requesta dla gałęzi: wskaźnik zachowuje to, co
pokazywał, lista mówi, dlaczego sprawdzenie się nie powiodło, a Editora próbuje ponownie po
kilku minutach (najwyżej trzy razy, potem po **GitHub: Odśwież**). Ponowna próba, która
przypada, gdy okno nie ma fokusu, czeka, aż go odzyska.

### O co Editora sama pyta GitHub

Poza testami Editora wywołuje `gh` bez polecenia w jednym przypadku. Aby zdecydować, czy
pokazać okno narzędzi, sprawdza, czy `gh` jest zalogowany, i raz na
repozytorium pyta GitHub, czy jest otwarty pull request, otwarte zgłoszenie lub
uruchomienie przepływu pracy. Te wywołania w tle nie uruchamiają wskaźnika postępu okna narzędzi i
nie są zapisywane w zapisie **GitHub** konsoli Wyjście.

## Menu Git

**Git ▸ GitHub** to podmenu z poleceniami GitHub: okno narzędzi i
jego segmenty, tworzenie, przegląd, przełączenie i przesłanie przeglądu, lista testów
i log błędów CI, akcje na uruchomieniach, **Otwórz plik w GitHub**, **Kopiuj adres URL
zaznaczonego wiersza** i **Odśwież**.

## Polecenia

| Polecenie | Identyfikator |
| --- | --- |
| GitHub: Przejrzyj diff pull requestu… | `github.viewPrDiff` |
| GitHub: Prześlij recenzję pull requesta… | `github.submitReview` |
| GitHub: Przełącz na pull request… | `github.checkoutPr` |
| GitHub: Utwórz pull request… | `github.createPr` |
| GitHub: Otwórz plik w GitHub | `github.openOnGitHub` |
| GitHub: Pokaż pull requesty | `github.showPrs` |
| GitHub: Pokaż zgłoszenia | `github.showIssues` |
| GitHub: Pokaż uruchomienia przepływów | `github.showRuns` |
| GitHub: Pokaż powiadomienia | `github.showNotifications` |
| GitHub: Oznacz zaznaczone powiadomienie jako przeczytane | `github.markNotificationRead` |
| GitHub: Oznacz wszystkie powiadomienia jako przeczytane | `github.markAllNotificationsRead` |
| GitHub: Pokaż testy pull requesta | `github.showChecks` |
| GitHub: Pokaż log błędów CI… | `github.viewRunLog` |
| GitHub: Uruchom ponownie zaznaczone uruchomienie przepływu | `github.rerunRun` |
| GitHub: Uruchom ponownie nieudane zadania zaznaczonego uruchomienia | `github.rerunFailedJobs` |
| GitHub: Anuluj zaznaczone uruchomienie przepływu | `github.cancelRun` |
| GitHub: Pokaż zadania wybranego przebiegu | `github.showRunJobs` |
| GitHub: Pobierz artefakty wybranego przebiegu | `github.downloadRunArtifacts` |
| GitHub: Kopiuj adres URL zaznaczonego wiersza | `github.copyUrl` |
| GitHub: Odśwież | `github.refresh` |
| Okno narzędzi: GitHub | `tool.github` (`M-g p`) |
| GitHub: Przełącz obsługę | `view.toggleGithub` |

## Ograniczenia

Integracja może robić tylko to, co potrafi `gh`, łącznie z jego wywołaniami `gh api`. Komentarze do plików, których nie ma w diffie pull
requesta, nie są obsługiwane. Diffy pull requestów są pobierane w całości, a nie plik po pliku
(wyjątek opisuje [Duże pull requesty](#large-pull-requests)), a plik
bez zmian w tekście, taki jak zmiana nazwy, zmiana trybu lub plik binarny, nie ma
diffu do pokazania.

Integracja jest też wyłączona w [trybie prostego interfejsu](/docs/workspace), razem z
innymi cięższymi funkcjami.
