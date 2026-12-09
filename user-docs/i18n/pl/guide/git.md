---
title: Git
description: "Wbudowana integracja z Git: gałęzie, paski zmian, commity, konflikty, pull i push, dziennik, blame, stashe, tagi i łatki."
source: 5ba83cc7ed4c
---

Obsługa Git w Editorze wywołuje zainstalowany u ciebie `git`, bez dołączonej
biblioteki. Jest **domyślnie włączona**; wyłączysz ją w **Ustawienia → Kontrola wersji →
Git** lub poleceniem `view.toggleGit`. Jeśli `git` nie jest zainstalowany, integracja
pozostaje nieaktywna.

## Integracja z Git

- **Pasek stanu** pokazuje bieżącą gałąź z liczbą commitów do przodu i do tyłu. Kliknij go,
  a rozwinie się lista, w której przełączysz lub utworzysz gałąź, wykonasz pull, fetch i push. Poza
  repozytorium wyświetla „Brak Gita” i proponuje sklonowanie repozytorium lub zainicjowanie nowego. Gdy trwa merge,
  rebase, cherry-pick lub revert, pasek go nazywa (`main · MERGING`).
  Repozytorium, w którym Git odmawia pracy (na przykład „dubious ownership”), jest
  zgłaszane z powodem podanym przez Git na pasku stanu i w oknie Commit.
- **Paski zmian na marginesie** oznaczają dodane i zmienione wiersze względem HEAD; usunięte
  wiersze są pokazane jako flaga w rogu na górze wiersza, który po nich następuje. Najedź na
  pasek, aby zobaczyć diff tego bloku zmian, lub kliknij go, aby otworzyć kartę z akcjami (zobacz
  [Zmiany w edytorze](#changes-in-the-editor)). Karty edytora są zabarwione według
  stanu Git ich pliku, a minimapa oznacza zmienione wiersze.
- **Drzewo projektu oznacza pliki według stanu Git**, jak w IntelliJ: jednoliterowy
  prefiks (M / A / D / R / U) i kolor, dodany (zielony), zmieniony (niebieski), usunięty
  (szary), o zmienionej nazwie (fioletowy), nieśledzony (oliwkowy), a zmienione foldery są zabarwione. Wiersze
  okna Commit używają tych samych liter i kolorów, więc oba widoki czyta się
  tak samo. Oznaczenia aktualizują się, gdy edytujesz, dodajesz do poczekalni, robisz commit lub przełączasz gałęzie.
- Okno narzędzi **Commit** (`M-4` w Emacs, Alt+0 lub Ctrl+K w IntelliJ
  IDEA) grupuje pliki w poczekalni, zmienione i nieśledzone,
  z dodawaniem do poczekalni, usuwaniem z niej, odrzucaniem zmian i polem commitu (Ctrl/Cmd+Enter zatwierdza).
  Zobacz [Okno Commit](#the-commit-window).
- Okno narzędzi **Dziennik Git** (`C-x v S-l`), historia Git aktywnego pliku
  (**Pokaż historię Git**, `git.fileHistory`, `C-x v l`), **adnotacje blame** w
  kolumnie marginesu (przełączane przez `git.toggleBlame`) oraz **stashe**
  (`git.stashes`).

W historii Git pliku kliknij dwukrotnie commit lub naciśnij Enter, aby otworzyć to, co ten
commit zmienił w pliku. **Porównaj z drzewem roboczym** w menu wiersza
otwiera zamiast tego porównanie z możliwością edycji: pełną przeglądarkę różnic, z kontrolkami
wierszy, bloków zmian, całego pliku, Wyniku, Cofnij i Zapisz. Zobacz
[Historia Git jednego pliku](#git-history-of-one-file). Rewizje, które Editora sama zapisuje
przy każdym zapisie pliku, to osobna funkcja,
[Historia lokalna](/docs/local-history).

| Akcja | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Commit (otwiera okno Commit) | `git.commit` | `C-x v v` | VS Code: Ctrl+Shift+G |
| Przełącz gałąź (lista rozwijana) | `git.switchBranch` | `C-x v b s` | IntelliJ: Ctrl+Shift+\` |
| Nowa gałąź | `git.newBranch` | `C-x v b c` | — |
| Pull | `git.pull` | `C-x v S-=` | IntelliJ: Ctrl+T |
| Push | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Fetch | `git.fetch` | (paleta) | — |
| Następna / poprzednia zmiana w pliku | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Dziennik Git | `tool.gitLog` | `C-x v S-l` | IntelliJ: Alt+9 |
| Pokaż historię Git (commity aktywnego pliku) | `git.fileHistory` | `C-x v l` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+H |
| Przełącz adnotacje blame | `git.toggleBlame` | `C-x v g` | — |
| Sklonuj repozytorium | `git.clone` | (paleta) | — |
| Utwórz repozytorium w folderze | `git.init` | (paleta) | — |
| Odśwież | `git.refresh` | (paleta) | — |

Kolumna **Klawisz Emacs** to domyślna mapa klawiszy Emacs; **Inne mapy klawiszy** podaje
kombinacje przypisane w mapach klawiszy CUA, Sublime Text, VS Code i IntelliJ IDEA (— gdy
żadna ich nie przypisuje). W macOS zwykle używają one ⌘ zamiast Ctrl;
[spis skrótów klawiszowych](/keybindings) wymienia wszystkie mapy klawiszy.

Menu **Git** trzyma codzienne akcje na najwyższym poziomie (Commit, Commit i Push,
Push, Pull, Fetch, Przełącz gałąź, Dziennik Git oraz Kontynuuj / Pomiń / Przerwij),
a resztę grupuje w podmenu: Zmiany, Gałęzie, Zdalne i worktree, Tagi,
Stash, Łatki, Historia i blame, Historia lokalna, Porównaj i GitHub.

Klonowanie pyta o URL i miejsce docelowe, a potem otwiera plik z klonu (jego
README, jeśli istnieje), więc Git włącza się bez tworzenia projektu. Formularz klonowania
przyjmuje też gałąź (puste pole oznacza domyślną gałąź zdalnego repozytorium), głębokość płytkiego klonu (puste pole to
cała historia) i opcję klonowania podmodułów. Miejsce docelowe może zaczynać się od
`~` lub być ścieżką względną; brakujące foldery nadrzędne są tworzone, a istniejący pusty
folder jest akceptowany.

**Git: Zainicjuj repozytorium…** (`git.init`) tworzy repozytorium w wybranym
folderze. Folder, który już leży wewnątrz repozytorium Git, jest odrzucany, a
pasek stanu podaje repozytorium, do którego należy, więc repozytorium nigdy nie powstanie
przypadkiem wewnątrz innego.

Przełączenie gałęzi, pull i push wczytują ponownie niezmodyfikowane otwarte bufory, których pliki zmieniły się
na dysku. Przełączanie gałęzi, odrzucanie zmian i stash nigdy po cichu nie zastępują zmodyfikowanej otwartej
kopii; usunięte i edytowane bufory pozostają dostępne do odzyskania. Wycofanie lub
odrzucenie zmian w pliku najpierw zachowuje jego bieżący tekst w
[Historii lokalnej](/docs/local-history) i zostaje odrzucone, jeśli tej
kopii nie da się utworzyć. Ścieżki Git są
przekazywane dosłownie, także nazwy, które wyglądają jak opcje lub zawierają nietypowe
znaki, a wpisy z konfliktami pozostają widoczne, dopóki merge nie jest rozwiązany.
Zmiany historii i odświeżenia także ponownie sprawdzają aktywny plik i stan drzewa roboczego,
zanim zastosują swój wynik.

Editora używa `git` z twojej zmiennej `PATH`; **Git: Ustaw polecenie Git**
(`git.setCommand`) lub pole **Polecenie Git** na stronie Ustawienia → Kontrola wersji →
Git wskazuje inne miejsce, a pusta wartość przywraca ten z `PATH`. Wiersz
**Wykryto** na tej stronie pokazuje znalezioną wersję albo, gdy pod ustawioną
ścieżką nic się nie uruchamia, komunikat **Brak git w** tej ścieżce. **Włącz Git** pozostaje dostępne w obu
przypadkach. Gdy Git jest wyłączony, wiersze blame, **Tryb pull** i **Pobieraj
automatycznie** na tej stronie są wyszarzone; ścieżkę polecenia nadal można edytować.

### Dane uwierzytelniające

Editora nigdy sama nie pyta o hasło, hasło do klucza ani o potwierdzenie
klucza hosta, a polecenia Git nigdy nie uruchamiają zewnętrznego edytora ani nie czekają na
terminal: polecenie, które wymagałoby wpisania tam odpowiedzi, kończy się błędem z powodem podanym przez Git.
Najpierw skonfiguruj uwierzytelnianie poza Editorą: pomocnika poświadczeń (credential helper) dla zdalnych repozytoriów
HTTPS, agenta SSH przechowującego twój klucz i jedno połączenie z terminala, aby
klucz hosta był znany. Graficzny program askpass (`SSH_ASKPASS`) nadal pyta we
własnym oknie, gdy klonujesz albo wykonujesz fetch, pull lub push. Gdy zdalne repozytorium odmawia
zalogowania, komunikat błędu mówi, co trzeba skonfigurować.

Podpisane commity i tagi (`commit.gpgSign`, `tag.gpgSign`) wymagają graficznego
pinentry, takiego jak pinentry-gnome3, pinentry-qt lub pinentry-mac. Pinentry działające tylko w terminalu
(pinentry-curses lub pinentry-tty) może pytać w terminalu, z którego uruchomiono gpg-agent,
gdzie nikt nie patrzy, a commit czeka wtedy, aż upłynie limit
czasu.

## Okno Commit

Okno Commit (`tool.commit`; `M-4` w Emacs, Alt+0 lub Ctrl+K w IntelliJ
IDEA, ⌘K w macOS) wyświetla pliki **W poczekalni**, **Zmiany** i
**Nieśledzone**, każdy wiersz z liczbą dodanych i usuniętych wierszy. Jego nagłówek
pokazuje, ile commitów czeka na push lub pull, albo że gałąź
nie została jeszcze opublikowana. Gdy nie ma nic do zatwierdzenia, ale gałąź ma
commity, których brakuje jej upstreamowi, lista mówi to pod *Nic do zatwierdzenia — drzewo robocze
czyste* (*Commity do wypchnięcia do origin/main: 2*) z przyciskiem **Push**;
gałąź bez upstreamu ma tylko `↑ publish` w nagłówku.

![Okno narzędzi Commit obok edytora: Shelf.java w grupie Zmiany z liczbami wierszy +3 −2, dwa nieśledzone wpisy, pola wyboru Zmień i Sign off oraz wpisywany komunikat commitu; margines edytora oznacza zmienione wiersze](/screenshots/docs/git-commit.png "Okno Commit wyświetla zmiany i nieśledzone pliki z liczbami wierszy; margines edytora pokazuje te same zmiany.")

- **Space** dodaje zaznaczone wiersze do poczekalni lub je z niej usuwa; na nagłówku grupy działa na
  całą grupę. Menu grup oferują **Dodaj całą grupę do poczekalni**, **Usuń wszystko z poczekalni**
  (`git.unstageAll`) oraz **Odrzuć wszystkie zmiany…** (`git.discardAll`), które
  przywraca śledzone pliki do ostatniego commitu i usuwa nieśledzone pliki po
  potwierdzeniu. Obie akcje najpierw zachowują kopię każdego pliku w [Historii lokalnej](/docs/local-history),
  a nic nie zostaje odrzucone, jeśli kopii nie da się utworzyć.
- **Zmień** (`git.commitAmend`) sprawia, że następny commit zastępuje ostatni.
  Aby zmienić tylko jego komunikat, nie trzeba niczego dodawać do poczekalni. Jeśli commit jest
  już w zdalnym repozytorium, okno mówi, że jego poprawienie będzie wymagało wymuszonego
  pusha.
- **Commit i Push** (`git.commitAndPush`) robi commit, a potem wypycha gałąź.
  Nieudany commit nie wykonuje pusha.
- **Sign off** (`git.toggleSignOff`) dodaje wiersz `Signed-off-by`
  (`git commit -s`). Wybór jest zapamiętywany dla repozytorium do zamknięcia
  Editory.
- **Zatwierdź teraz** (`git.commitNow`) zatwierdza zmiany z poczekalni z komunikatem
  z pola, tak jak przycisk Commit, niezależnie od tego, gdzie jest fokus klawiatury.
- **Wskaźnik długości** pod komunikatem pokazuje długość tematu i liczy długie
  wiersze treści zgodnie z konwencją 50/72. To tylko porada i nigdy nie blokuje
  commitu.
- **Ostatnie komunikaty commitów…** (`git.commitMessageHistory`) wstawia z powrotem do pola komunikat
  użyty wcześniej w tej sesji. Gdy repozytorium ma
  `commit.template`, pole zaczyna od niego, a jego wiersze komentarzy są pomijane
  w commicie.
- **Cofnij ostatni commit…** (`git.undoLastCommit`) zdejmuje ostatni commit z
  gałęzi, zostawia jego zmiany w poczekalni i wstawia jego komunikat z powrotem do pola commitu
  (`git reset --soft HEAD~1`). Najpierw pyta i ostrzega, gdy commit jest
  już w zdalnym repozytorium. Commitu scalającego ani pierwszego commitu gałęzi nie
  da się cofnąć w ten sposób.

Ctrl/Cmd+Enter nic nie robi, gdy poczekalnia jest pusta lub gdy commit
trwa. Lista zachowuje zaznaczenie, zwinięte grupy i pozycję przewinięcia, gdy
stan się aktualizuje.

## Operacje w toku i konflikty

Merge, rebase, cherry-pick lub revert, który zatrzyma się w połowie, jest pokazany na
pasku stanu oraz jako baner na górze okna Commit, z przyciskami **Kontynuuj**,
**Pomiń** i **Przerwij**.

| Akcja | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Kontynuuj po rozwiązaniu konfliktów | `git.continueOperation` | (paleta) |
| Pomiń commit, na którym zatrzymał się rebase, cherry-pick lub revert | `git.skipOperation` | (paleta) |
| Przerwij i wróć do stanu sprzed operacji | `git.abortOperation` | (paleta) |
| Otwórz narzędzie rozwiązywania konfliktów dla aktywnego pliku | `merge.resolve` | (paleta) |

Każde polecenie Git, które zatrzymuje się na konfliktach (pull, merge, rebase, revert,
cherry-pick, stash pop lub łatka trójstronna), otwiera okno Commit z
plikami w konflikcie we własnej grupie **Konflikty**. Każdy z nich ma:

- **Rozwiąż konflikty…**, które otwiera
  [trójstronne narzędzie rozwiązywania konfliktów](/docs/diff-merge#merge-conflicts). Zastosowanie pełnego
  rozwiązania zapisuje plik i dodaje go do poczekalni, co usuwa go z grupy.
- Akcje, które zachowują w całości jedną stronę. Ich nazwy mówią, co strony znaczą w
  bieżącej operacji: **Przyjmij nasze** / **Przyjmij ich** w merge,
  **Zachowaj wersję upstreamu** / **Zachowaj wersję mojego commitu** w rebase oraz
  **Przyjmij wersję commitu** w cherry-pick lub revert.
- **Oznacz jako rozwiązane** dla pliku poprawionego ręcznie.

Gdy zaznaczonych jest kilka plików w konflikcie, **Przyjmij naszą wersję dla zaznaczonych konfliktów…**
(`git.acceptOursSelected`) i **Przyjmij ich wersję dla zaznaczonych konfliktów…**
(`git.acceptTheirsSelected`) rozwiązują je wszystkie jedną stroną, po zapytaniu.

Commit jest zablokowany, dopóki konflikty nie są rozwiązane. Gdy merge jest gotowy do
zakończenia, pole commitu jest wypełnione komunikatem przygotowanym przez Git.

## Pull i push

**Tryb pull** (Ustawienia → Kontrola wersji → Git lub `git.setPullMode`) decyduje,
jak `git.pull` wprowadza zdalne commity:

- **Tylko fast-forward** (domyślnie) nigdy niczego nie przepisuje ani nie scala. Gdy
  gałąź i jej upstream się rozeszły, pull proponuje **Rebase** lub
  **Merge** dla tego jednego pulla.
- **Rebase** odtwarza twoje lokalne commity na zdalnych.
- **Merge** łączy obie historie commitem scalającym.

`git.pullRebase` i `git.pullMerge` wykonują pull w jeden sposób niezależnie od ustawienia.
Pull z rebase i merge przenosi niezatwierdzone zmiany za pomocą `--autostash` i
zgłasza, co się z nimi stało; jeśli ich ponowne zastosowanie powoduje konflikt, zostają w
stashu, a konflikty pojawiają się w oknie Commit.

| Akcja | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Push bieżącej gałęzi | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Push do innego zdalnego repozytorium lub pod inną nazwą gałęzi | `git.pushTo` | (paleta) | — |
| Push każdego lokalnego tagu, którego brakuje w zdalnym repozytorium | `git.pushTags` | (paleta) | — |

Pierwszy push gałęzi publikuje ją w zdalnym repozytorium push skonfigurowanym w Git
(`pushRemote` gałęzi, a potem `pushDefault` repozytorium) lub w
jedynym zdalnym repozytorium. Gałąź, której upstream ma inną nazwę (`feat`
śledząca `origin/main`), jest wypychana do gałęzi o własnej nazwie w tym zdalnym repozytorium,
która staje się jej upstreamem; nigdy nie jest wypychana na tę drugą gałąź. Push
odrzucony, bo zdalne repozytorium ma commity, których ty nie masz, proponuje **Pull, potem Push**,
**Wymuś z lease** lub Anuluj; nie ma osobnego polecenia wymuszonego pusha.
Wymuszony push zawsze używa `--force-with-lease` (oraz `--force-if-includes` z Git
2.30 lub nowszym) i nazywa jedną gałąź, którą zastępuje: zostaje odrzucony, jeśli zdalna
gałąź przesunęła się od twojego ostatniego fetch lub jeśli fetch w tle przyniósł commity,
których nigdy nie miałeś lokalnie.

Klonowanie, fetch, pull i push nigdy nie czekają na odpowiedź w terminalu, a w
Linuksie Git działa bez terminala sterującego. Gdy ustawiony jest graficzny program askpass
(`SSH_ASKPASS`, w Linuksie z dostępnym ekranem), ssh pyta o hasło do klucza lub
nowy klucz hosta w jego oknie. W przeciwnym razie ssh działa w trybie wsadowym, chyba że ustawisz
własne polecenie ssh (`core.sshCommand` lub `GIT_SSH_COMMAND`): nieznany jeszcze klucz hosta
lub klucz, którego hasła nie ma w twoim agencie ssh, od razu kończy się błędem
z komunikatem ssh („Host key verification failed.”) — połącz się raz z
terminala lub dodaj klucz do agenta, a potem spróbuj ponownie. W Windows tryb wsadowy
używa ssh dołączonego do Git for Windows. Zdalne repozytorium, którego refspecy push
(`remote.<name>.push`) wszystkie wypychają `HEAD`, jak `HEAD:refs/for/main` w Gerricie,
zachowuje je, także przy wymuszonym pushu. Inne refspecy push (notatki, jedna stała gałąź,
`refs/heads/*`) nie decydują, dokąd trafia bieżąca gałąź: Editora nazywa
gałąź, więc push nigdy nie wysyła samych notatek ani nie wymusza pusha każdej gałęzi.

### Automatyczny fetch

**Pobieraj automatycznie** (Ustawienia → Kontrola wersji → Git lub
`git.toggleAutoFetch`) wykonuje fetch aktywnego repozytorium w tle, aby
przychodzące commity były widoczne bez pytania. Domyślnie jest wyłączone; odstęp wynosi 10
minut, chyba że go zmienisz (`git.setAutoFetchInterval`). Fetch w tle
nigdy o nic nie pyta i działa tylko w zaufanym folderze lub w repozytorium, w którym
w tej sesji wykonałeś fetch, pull lub push. Repozytorium na
[zdalnym hoście](#repositories-on-a-remote-host) jest pobierane na tym hoście, przez jego
`git`, według tej samej zasady.

## Gałęzie

Lista rozwijana gałęzi ma pole wyszukiwania nad trzema sekcjami: **Akcje** (Nowa
gałąź, Pull, Fetch, Push i podobne), potem **Lokalne** gałęzie z bieżącą
na początku, a potem **Zdalne** gałęzie, pogrupowane według zdalnych repozytoriów, gdy jest ich
kilka. Otwiera się z zaznaczoną bieżącą gałęzią (przy odłączonym HEAD lub
zwiniętej sekcji **Lokalne** nie jest zaznaczone nic, co Enter by uruchomił). Kliknięcie wiersza
przełącza na gałąź. Wybranie zdalnej gałęzi przełącza na lokalną gałąź,
która ją śledzi, niezależnie od jej nazwy (najpierw tę o tej samej nazwie).
Gałąź pobrana w innym [worktree](#remotes-and-worktrees) jest
pomijana, bo Git nie pobierze tej samej gałęzi dwa razy. Gdy żadna wolna lokalna
gałąź jej nie śledzi, tworzona jest nowa gałąź śledząca o nazwie zdalnej
gałęzi; jeśli lokalna gałąź o tej nazwie już istnieje (śledzi coś
innego, nie śledzi niczego lub jest pobrana w innym worktree), lista pyta o
nazwę nowej gałęzi śledzącej. Przycisk `⋯` wiersza,
kliknięcie prawym przyciskiem lub klawisz Menu otwiera jego akcje; te same akcje są w
palecie i w **Git ▸ Gałęzie**.

Każdą sekcję można zwinąć do nagłówka: kliknij nagłówek albo zaznacz go i naciśnij
Enter, ← lub →. Zwinięty nagłówek pokazuje, ile wierszy ukrywa, a wybór jest
zapamiętywany z obszarem roboczym. Wpisywanie w polu wyszukiwania przeszukuje każdą
sekcję, zwiniętą lub nie.

![Wyskakujące okno Gałęzie nad plikiem Java: pole wyszukiwania, sekcja Akcje z poleceniami New Branch, Update Project (Pull), Fetch, Push, Stash Changes, Unstash i Commit z ich kombinacjami, potem Lokalne z zaznaczonym master i jego upstreamem origin/master oraz Zdalne z origin/master](/screenshots/docs/git-branches.png "Wyskakujące okno gałęzi: najpierw akcje, potem lokalne i zdalne gałęzie, każda sekcja do zwinięcia.")

| Akcja | Polecenie |
| --- | --- |
| Nowa gałąź z dowolnej gałęzi lub tagu, z przełączeniem na nią lub bez | `git.newBranchFrom` |
| Przełącz na tag, gałąź lub commit po nazwie | `git.checkoutRevision` |
| Zmień nazwę lokalnej gałęzi | `git.renameBranch` |
| Scal gałąź z bieżącą | `git.mergeBranch` |
| Zmień bazę bieżącej gałęzi na inną | `git.rebaseOnto` |
| Przepisz ostatnie commity gałęzi ([interaktywny rebase](#interactive-rebase)) | `git.interactiveRebase` |
| Przejrzyj pliki, które różnią się od bieżącej gałęzi | `git.compareBranch` |
| Ustaw lub usuń upstream | `git.setUpstream` / `git.unsetUpstream` |
| Usuń lokalną gałąź | `git.deleteBranch` |
| Usuń gałąź w jej zdalnym repozytorium | `git.deleteRemoteBranch` |

Usunięcie lokalnej gałęzi zawsze najpierw pyta; gdy ma ona commity, które nie są
scalone z bieżącą gałęzią, pytanie podaje ich liczbę. Gałąź pobrana
w innym worktree nie jest proponowana do usunięcia, a jej wiersz Usuń mówi,
gdzie jest pobrana. Usunięcie w zdalnym repozytorium zawsze pyta. Lokalna gałąź,
której upstream został usunięty, jest oznaczona „(usunięta)”.

Nowa gałąź utworzona z innej (**Nowa gałąź z**) nigdy nie śledzi miejsca, z którego
wyszła, nawet gdy jest to zdalna gałąź taka jak `origin/main`; ustaw jej upstream, gdy
wykonasz dla niej push. Merge i rebase przenoszą niezatwierdzone zmiany za pomocą
`--autostash`, tak jak pull; jeśli ich ponowne zastosowanie powoduje konflikt, zostają w
stashu, a konflikty pojawiają się w oknie Commit. Przełączenie na tag lub
commit zgłasza odłączony HEAD. Opuszczenie odłączonego HEAD, który ma commity, których nie trzyma żadna
gałąź ani tag — przez przełączenie gałęzi, przełączenie na rewizję, tag lub
zdalną gałąź, utworzenie nowej gałęzi z przełączeniem na nią albo zamianę stasha
w gałąź — najpierw pyta, bo
potem prowadzi do nich już tylko reflog.

### Interaktywny rebase

**Git: Interaktywny rebase…** (`git.interactiveRebase`) pyta o najstarszy
commit do przepisania, spośród ostatnich stu commitów gałęzi, wstecz do jej najnowszego merge
(merge i commity za nim nie mogą być tutaj przepisane); w Dzienniku Git
**Interaktywny rebase od tego miejsca** w menu commitu
(`git.log.interactiveRebase`) zaczyna od tego commitu. Formularz wyświetla go i
każdy commit po nim, od najstarszego. Każdy wiersz to jedno z:

| Akcja | Klawisz | Co robi |
| --- | --- | --- |
| Zachowaj | `p` | Zachowuje commit bez zmian |
| Zmień opis | `r` | Zachowuje go z komunikatem, który wpiszesz w polu poniżej |
| Scal | `s` | Włącza go do commitu powyżej, zachowując oba komunikaty |
| Wchłoń | `f` | Włącza go do commitu powyżej, odrzucając jego komunikat |
| Odrzuć | `d`, `Delete` | Pomija go |

`Alt+Up` i `Alt+Down` albo przyciski strzałek przesuwają zaznaczony commit.
**Rozpocznij rebase** (`Ctrl+Enter`) wykonuje plan; pozostaje wyszarzony, dopóki
planu nie można wykonać, na przykład gdy scalanie nie ma powyżej zachowanego commitu, i mówi dlaczego.
Gdy część commitów jest już w upstreamie gałęzi, formularz podaje
nad listą, ile ich jest: przepisanie ich zmienia historię, którą inni mogą już
mieć, a gałąź będzie wymagała wymuszonego pusha. Plan zbyt długi na jeden wiersz
poleceń (wiele commitów z długimi komunikatami; Windows dopuszcza dużo mniej niż Linux czy
macOS) jest odrzucany, zanim git wystartuje.
Niezatwierdzone zmiany są przenoszone, tak jak przy pullu; jeśli ich ponowne zastosowanie
powoduje konflikt, zostają w stashu, okno Commit otwiera się na
konfliktach, a pasek stanu to zgłasza.

Po drodze nie otwiera się żaden edytor: commity dostają komunikaty, które
napisałeś, niezależnie od tego, co wskazuje `GIT_EDITOR` lub `GIT_SEQUENCE_EDITOR`. Konflikt zatrzymuje
rebase tak jak każdy rebase, a okno Commit prowadzi cię przez niego
([operacje w toku](#operations-in-progress-and-conflicts)). Jeśli pominiesz
commit ze zmienionym opisem lub scalony, który zatrzymał się na konflikcie, jego nowy komunikat znika
razem z nim: żaden inny commit nie jest poprawiany. Zakres
zawierający commit scalający jest odrzucany: interaktywny rebase tutaj nie przepisuje
merge'y.

## Zdalne repozytoria i worktree

**Zarządzaj zdalnymi…** (`git.remotes`) wyświetla zdalne repozytoria z ich
adresami URL fetch i push i pozwala je dodawać, zmieniać im nazwy, przestawiać (Ustaw URL), pobierać, przycinać i
usuwać; każda akcja jest też poleceniem (`git.addRemote`,
`git.renameRemote`, `git.setRemoteUrl`, `git.pruneRemote`, `git.removeRemote`),
które działa na zdalnym repozytorium zaznaczonym w menedżerze, gdy jest otwarty, lub na tym, które
wybierzesz. **Git ▸ Zdalne i worktree** zawiera warianty pull, Push do, Push tagów,
Fetch zdalnego, automatyczny fetch i oba menedżery. **Fetch zdalnego…**
(`git.fetchRemote`) wykonuje fetch jednego zdalnego repozytorium i przycina jego usunięte gałęzie; fetch
lub przycinanie uruchomione z menedżera zgłasza wynik na pasku stanu i pozostawia
menedżer zamknięty.

**Zarządzaj drzewami roboczymi…** (`git.worktrees`) wyświetla worktree repozytorium i pozwala
dodać nowe (dla istniejącej gałęzi lub nowej; folder względny jest tworzony
obok repozytorium), otworzyć je w nowym oknie, usunąć oraz przyciąć wpisy,
których folder nie istnieje (`git.addWorktree`, `git.openWorktree`,
`git.removeWorktree`, `git.pruneWorktrees`). Dodanie wymaga gałęzi: nazwy nowej
gałęzi albo istniejącej gałęzi lub commitu do pobrania. Usunięcie worktree
kasuje jego folder i zachowuje gałąź oraz commity; worktree zawierające zmodyfikowane lub
nieśledzone pliki pyta ponownie przed ich usunięciem. Worktree otwarte w nowym
oknie staje się projektem; gdy Editora usunie lub przytnie to worktree w tej
samej sesji, utworzony przez nie projekt także znika (projekt, który już miałeś, zostaje).
W repozytorium na [zdalnym hoście](#repositories-on-a-remote-host) worktree
są dodawane i usuwane na tym hoście, a Otwórz w nowym oknie mówi, że otwiera tylko lokalne
worktree.

## Tagi

| Akcja | Polecenie |
| --- | --- |
| Nowy tag na commicie zaznaczonym w Dzienniku Git lub na HEAD | `git.tag.create` |
| Przełącz na tag | `git.tag.checkout` |
| Wypchnij jeden tag | `git.tag.push` |
| Usuń tag | `git.tag.delete` |

Te same akcje są w menu kontekstowym wiersza commitu w Dzienniku Git. Nowy tag
z komunikatem jest tagiem z adnotacją; pozostawienie pustego komunikatu tworzy tag lekki.
Usunięcie tagu usuwa go tylko lokalnie.

## Zmiany w edytorze

Oznaczenia na marginesie to także sposób na pracę z jedną zmianą naraz, w porównaniu
z HEAD.

| Akcja | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Przejdź do następnej / poprzedniej zmiany | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Podejrzyj zmianę przy kursorze | `git.peekChange` | (paleta) | — |
| Cofnij zmianę przy kursorze | `git.revertHunk` | (paleta) | — |
| Dodaj zmianę przy kursorze do poczekalni | `git.stageHunk` | (paleta) | — |
| Dodaj cały plik do poczekalni / usuń go z niej | `git.stageFile` / `git.unstageFile` | (paleta) | — |
| Odrzuć zmiany w pliku | `git.discardFile` | (paleta) | — |

Następna i poprzednia zmiana zawijają na końcach pliku i podają pozycję
(„Zmiana 2 z 5”). Kliknięcie paska zmiany lub **Podejrzyj zmianę przy kursorze** otwiera
kartę pokazującą stare i nowe wiersze z przyciskami **Cofnij blok zmian**, **Dodaj blok zmian do poczekalni**, **Kopiuj
stary tekst**, **Otwórz diff** oraz Poprzednia / Następna. Gdy karta jest otwarta, **Podejrzyj
następną zmianę** i **Podejrzyj poprzednią zmianę** (`git.peekNextChange`,
`git.peekPreviousChange`) ją przesuwają, a `git.copyPeekedOldLines` kopiuje jej stare
wiersze.

![Shelf.java z dwoma zmienionymi wierszami oznaczonymi na marginesie i kartą podglądu dla tego przy kursorze: Dodano, zmiana 2 z 2, wiersz z drzewa roboczego na zielono oraz przyciski Poprzednia, Następna, Cofnij blok zmian, Dodaj blok zmian do poczekalni, Kopiuj stary tekst i Otwórz diff](/screenshots/docs/git-peek-change.png "Podejrzyj zmianę przy kursorze pokazuje jeden blok zmian względem HEAD z przyciskami do jego cofnięcia lub dodania do poczekalni.")

**Cofnij blok zmian** wstawia wiersze z HEAD z powrotem do bufora jako zwykłą
edycję, którą można cofnąć; nic nie jest zapisywane na dysk. **Dodaj blok zmian do poczekalni** najpierw zapisuje plik,
a potem dodaje do poczekalni tylko tę zmianę. Paski zmian i adnotacje blame podążają za
niezapisanymi wstawieniami i usunięciami w trakcie pisania.

## Dziennik Git

Dziennik Git (`tool.gitLog`, `C-x v S-l`) wyświetla commity bieżącej gałęzi i
wczytuje kolejne podczas przewijania, po jednej stronie naraz, więc sięga całej historii
(`git.log.loadMore` robi to samo z klawiatury).

![Zmaksymalizowany Dziennik Git: graf commitów obok skrótu każdego wiersza, etykiety gałęzi i tagów, temat, autor i data, a pod spodem szczegóły zaznaczonego commitu scalającego i zmienione pliki](/screenshots/docs/git-log.png "Dziennik Git z grafem commitów; szczegóły i pliki zaznaczonego commitu są pod spodem.")

- **Wszystkie gałęzie** (`git.log.toggleAllBranches`) wyświetla commity każdej
  gałęzi, zdalnego repozytorium i tagu.
- **Graf commitów** jest rysowany obok wierszy, gdy lista jest zwykłym przejściem
  historii. Jest ukryty dla historii pliku, wyniku wyszukiwania i przefiltrowanej
  listy.
- **Obszar szczegółów** pokazuje pełny komunikat zaznaczonego commitu, autora, datę,
  skrót, rodziców i referencje, nad plikami, które zmienił.
- **Enter** na commicie (`git.log.reviewCommit`) otwiera wszystko, co zmienił, jako
  jeden przegląd wieloplikowy. Gdy zaznaczone są dwa commity, **Porównaj zaznaczone commity**
  (`git.log.compareSelected`) przegląda różnicę między nimi.
- Menu kontekstowe commitu ma Kopiuj hash, Checkout, Nowa gałąź stąd…, Nowy
  tag…, Cofnij commit, Cherry-pick, Zresetuj bieżącą gałąź do tego miejsca i Utwórz
  łatkę…. Cofnięcie lub cherry-pick commitu scalającego najpierw pyta, który rodzic jest
  główną linią. Odpowiadające im polecenia palety `Git Log: …` działają na commicie zaznaczonym
  w widocznym dzienniku; gdy dziennik jest ukryty, otwierają go i pytają o commit.
- **Historia pliku** podąża za plikiem przez zmiany nazwy.

### Historia Git jednego pliku

**Pokaż historię Git** (`git.fileHistory`; `C-x v l` lub Ctrl+Alt+Shift+H w
innych mapach klawiszy, ⌃⇧⌘H w macOS) wyświetla commity, które zmieniły aktywny plik, w oknie narzędzi
Dziennik Git pod etykietą **Historia Git: nazwa**. Jest też w menu karty,
drzewie projektu i w **Git ▸ Historia i blame**.

- **Enter** lub dwukrotne kliknięcie commitu otwiera to, co zmienił w tym pliku.
  Menu wiersza zaczyna się od **Pokaż diff** i **Porównaj z drzewem roboczym**,
  a nadal ma **Przejrzyj commit** dla całego commitu.
- **✕** na etykiecie lub Escape na liście commitów wraca do dziennika gałęzi.
- **Wczytaj więcej** kontynuuje przez całą historię pliku, po 200
  commitów na stronę.
- Wyszukiwanie znajduje także commity sprzed zmiany nazwy. Obejmuje najnowsze 5000
  commitów z historii pliku, a lista mówi o tym, gdy starszych nie
  przeszukano. Termin `path:` jest ignorowany w historii pliku, a pasek stanu to
  zgłasza.
- Plik nieśledzony lub jeszcze niezatwierdzony informuje, że nie ma commitów, a
  płytki klon informuje pod ostatnim wierszem, że starsza historia nie jest dostępna
  lokalnie.
- Na liście plików pod commitem Enter porównuje tę rewizję z
  plikiem roboczym. Gdy plik już nie istnieje w drzewie roboczym, pokazuje
  zamiast tego zmianę z commitu.

Wpisywanie w polu filtra zawęża już wczytane commity. Naciśnięcie tam **Enter**
(lub **Git: Przeszukaj całą historię**, `git.log.searchHistory`) przeszukuje
całą historię według zawartości pola; `git.log.search` najpierw pyta o
terminy:

| Termin | Znaczenie |
| --- | --- |
| każde inne słowo | tekst komunikatu; każde słowo musi pasować |
| `author:name` | nazwa lub e-mail autora zawiera `name` |
| `content:text` | commity, które dodają lub usuwają `text` |
| `since:date`, `until:date` | wszystko, co Git odczyta jako datę |
| `path:glob` | commity dotykające pasującej ścieżki, liczonej od katalogu głównego repozytorium |

Terminy oddziela się odstępami, cudzysłowy zachowują odstępy wewnątrz jednego terminu, a
dopasowanie ignoruje wielkość liter. Trwające wyszukiwanie jest anulowane, gdy je zastąpisz lub
wyczyścisz.

**Reset** (Soft, Mixed lub Hard) podaje, ile commitów opuści gałąź i
ilu z nich nie ma w upstreamie, i pyta, zanim jakikolwiek porzuci.
Cofnięcie commitu scalającego pyta, który rodzic jest główną linią.

## Blame

`git.toggleBlame` (`C-x v g`) pokazuje ostatni commit, autora i datę każdego wiersza
w kolumnie marginesu; **Adnotuj bieżący plik** (`git.annotate`) je włącza. `git.blameShowCommit` otwiera diff commitu, który jako ostatni
zmienił wiersz z kursorem.

![Plik Java z włączonym marginesem blame: każdy wiersz pokazuje autora i datę, a trzy zmienione wiersze pokazują You · Uncommitted changes](/screenshots/docs/git-blame.png "Adnotacje blame na marginesie; wiersze, których jeszcze nie zatwierdziłeś, mówią o tym.")

- **Adnotuj poprzednią rewizję** (`git.blamePreviousRevision`) otwiera plik w
  postaci sprzed commitu, któremu przypisano wiersz z kursorem, również z adnotacjami, więc
  możesz prześledzić wiersz wstecz przez historię.
- **Ignoruj zmiany białych znaków** (`git.blame.ignoreWhitespace`) pomija
  commity, które zmieniły tylko białe znaki (`git blame -w`).
- **Wykrywaj przeniesione i skopiowane wiersze** (`git.blame.detectMoves`) podąża za wierszami
  przeniesionymi lub skopiowanymi w obrębie plików i między nimi (`git blame -M -C`).
- Plik `.git-blame-ignore-revs` w katalogu głównym repozytorium jest używany automatycznie,
  gdy ustawienie Git `blame.ignoreRevsFile` nie wskazuje żadnego pliku. `blame.ignoreRevsFile`
  w twojej globalnej konfiguracji Git, które wskazuje plik nieistniejący w tym repozytorium, jest
  pomijane, więc nie blokuje tu blame. To samo dotyczy
  [zdalnego hosta](#repositories-on-a-remote-host), gdzie czytana jest konfiguracja Git
  tego hosta.

Oba przełączniki dotyczą okna, w którym je ustawiono.

## Permalinki

**Kopiuj permalink** (`git.copyPermalink`, w **Git ▸ Historia i blame**) kopiuje
adres internetowy bieżącego pliku w commicie HEAD z oznaczonymi zaznaczonymi wierszami
(lub wierszem z kursorem), gotowy do wklejenia na czacie lub w zgłoszeniu. Na
[Mapie projektu](/docs/project-map) jest w menu karty kodu oraz w
menu pliku lub folderu (`projectMap.copyPermalink`).

- Działa ze zdalnymi repozytoriami GitHub, GitLab, Bitbucket (Cloud oraz Server / Data Center),
  Gitea, Forgejo, Codeberg, sourcehut i Azure DevOps, na zdalnym repozytorium, które
  gałąź śledzi (w przeciwnym razie `origin`, a w przeciwnym razie pierwszym). Zdalne repozytorium SSH, którego host jest
  aliasem z `~/.ssh/config` (`git@github-work:org/repo.git`), prowadzi do hosta, który
  alias oznacza, a `ssh.github.com` do github.com.
- W GitHub link z wierszami do pliku, który GitHub wyświetla w postaci renderowanej (Markdown,
  notatnik, SVG, CSV), otwiera jego widok źródła, w którym wiersze są oznaczone.
- Wiersze pozostają poprawne, gdy plik ma niezapisane lub niezatwierdzone zmiany powyżej
  nich. Gdy wszystkie zaznaczone wiersze są niezatwierdzone, link prowadzi do całego
  pliku.
- Pasek stanu pokazuje skopiowany link, mówi, gdy HEAD nie ma jeszcze pusha
  (link zadziała, gdy będzie miał), i mówi, dlaczego linku nie ma: brak repozytorium, brak
  commitu, brak zdalnego repozytorium na hoście webowym lub plik jeszcze niezatwierdzony.

## Schowki (stash)

**Odłóż zmiany do schowka…** (`git.stash`) przyjmuje opcjonalny komunikat i trzy opcje:
uwzględnienie nieśledzonych plików, odłożenie tylko zmian z poczekalni (Git 2.35 lub nowszy) oraz
zachowanie zmian z poczekalni w indeksie.

**Schowki…** (`git.stashes`) wyświetla każdy stash z plikami, które zawiera. Enter
pokazuje zmiany stasha jako przegląd, a każdy stash można zastosować, zastosować i usunąć (pop),
usunąć, zamienić w gałąź lub skopiować jego nazwę. `git.stashPop` stosuje
i usuwa najnowszy stash, `git.unstash` stosuje wybrany, a
`git.stashDrop` usuwa jeden. Każda z pozostałych akcji najpierw prosi o wybór stasha: **Zastosuj
i usuń stash (pop)…** (`git.stashPopChosen`), **Pokaż zmiany ze stasha…** (`git.stashShow`),
**Utwórz gałąź ze stasha…** (`git.stashBranch`) i **Kopiuj nazwę stasha…**
(`git.stashCopyName`).

Stash, który zastosuje się z konfliktami, jest zachowywany, a pliki w konflikcie pojawiają się w
oknie Commit. Stash, który nadpisałby lokalne zmiany, nie jest stosowany.

## Łatki

**Utwórz łatkę…** (`git.createPatch`) zapisuje zmiany z poczekalni, zmiany spoza
poczekalni lub wybrany commit jako łatkę, do pliku lub do nowego bufora bez nazwy.
**Utwórz łatkę…** na wierszu Dziennika Git (`git.log.createPatch`) robi to samo dla
tego commitu.

**Zastosuj łatkę…** (`git.applyPatch`) stosuje plik `.patch`/`.diff` lub
aktywny bufor, jeśli jest łatką, do drzewa roboczego lub do indeksu. Łatka
jest najpierw sprawdzana: taka, która nie pasuje, niczego nie zmienia, pokazuje komunikat Git
i proponuje **Spróbuj scalania trójstronnego**, które stosuje to, co pasuje, i zostawia znaczniki
konfliktów tam, gdzie nie pasuje. Te konflikty pojawiają się w oknie Commit jak wszystkie
inne.

Aby przeczytać łatkę przed jej zastosowaniem, zobacz
[Diff i scalanie](/docs/diff-merge#diff-viewer).

## Repozytoria na zdalnym hoście

Repozytorium w [zdalnym folderze](/docs/remote) działa tak jak lokalne, gdy
jego host [może uruchamiać polecenia](/docs/remote#allowing-a-host-to-run-commands):
gałąź i liczba commitów do przodu i do tyłu, zmienione pliki, paski zmian, dziennik i blame,
dodawanie do poczekalni całych plików lub pojedynczych bloków zmian, commity, gałęzie, stashe oraz fetch,
pull i push. Każde polecenie to własny `git` hosta, uruchamiany przez to samo połączenie SSH
z danymi uwierzytelniającymi hosta (jego kluczami SSH i pomocnikami poświadczeń);
nic nie pyta, więc zdalne repozytorium HTTPS, które wymaga hasła, kończy się błędem zamiast
o nie pytać. Aby użyć innego `git` niż ten z `PATH` hosta, ustaw
**Git** dla tego hosta w Ustawienia → Zdalne; *Git: Ustaw polecenie Git* dotyczy tylko tego
komputera.

Zdalny projekt może zawierać inne repozytoria: zagnieżdżone repozytorium, podmoduł
lub inne worktree. Akcje Git w drzewie projektu i w menu karty działające na ich
plikach działają na repozytorium, do którego plik należy, tak jak lokalnie. Editora pyta
hosta, gdzie są repozytoria projektu, gdy projekt się otwiera, po
klonowaniu lub inicjalizacji oraz gdy drzewo projektu jest odświeżane. Dopóki host nie
odpowie, plik wewnątrz folderu bieżącego repozytorium jest traktowany jako jego część.

W oknie zdalnego projektu **Klonuj** klonuje na tym hoście do folderu, który
wpisujesz tak, jak nazywa go host (`~` to tam katalog domowy konta); formularz proponuje
folder nadrzędny projektu, a przycisk Przeglądaj, który wybiera folder lokalny,
jest ukryty. **Utwórz repozytorium** (`git.init`) także tworzy je
na hoście. Okno narzędzi i polecenia [GitHub](/docs/github) używają
własnego `gh` hosta, zalogowanego tam.

Repozytorium w projekcie, którego narzędzia [działają w kontenerze](/docs/remote#tools-in-a-container)
lub [w dystrybucji WSL](/docs/remote#tools-in-wsl-windows), działa tak samo,
z `git` znalezionym tam oraz jego konfiguracją i danymi uwierzytelniającymi. Ustawienia
ignore-revs dla blame działają tam tak jak na hoście.

## Co uruchamia się automatycznie

Niektóre polecenia Git uruchamiają się bez twojej prośby: stan, diff na marginesie, dziennik, blame
i odczyty zawartości plików odbywają się, gdy otwierasz pliki i przełączasz karty. Editora uruchamia
te odczyty w tle tak, aby własna konfiguracja repozytorium nie mogła przez nie uruchomić
programu. `core.fsmonitor` i hooki są nadpisywane, zewnętrzne sterowniki diff
i textconv są wyłączone, a Git nigdy nie czeka na pytanie w terminalu.
Częściowy klon dostaje też polecenie, by nie pobierał brakujących obiektów na żądanie; wymaga to
Git 2.45 lub nowszego (albo wydania serwisowego 2.39.4–2.44.1), a starsze wersje
to ignorują.

Sterowniki filtrów, wybierane przez `.gitattributes`, uruchamiają się, gdy Git musi ponownie obliczyć hash
zmodyfikowanego pliku. W folderze, któremu nie [zaufałeś](/docs/trusted-folders),
odczyty w tle opróżniają te, które definiuje własny plik `.git/config` repozytorium,
więc repozytorium rozpakowane z archiwum nie może w ten sposób wskazać programu do uruchomienia;
te z twojej własnej konfiguracji Git (na przykład Git LFS) działają normalnie. W
zaufanym folderze działają wszystkie filtry.

Polecenia, które uruchamiasz sam (commit, checkout, pull, push i pozostałe), nie są
ograniczane, więc twoje hooki działają tak jak w terminalu. Nazwa rewizji
zaczynająca się od `-` jest odrzucana, zamiast trafić do Git, gdzie zostałaby
odczytana jako opcja.

Żaden z automatycznych odczytów nie łączy się ze zdalnym repozytorium. Jedyne polecenie sieciowe, które Editora
uruchamia sama, to opcjonalny [automatyczny fetch](#automatic-fetch), który jest
domyślnie wyłączony.

## Podgląd tego, co zostało uruchomione

Konsola **Wyjście** (`tool.buildOutput`) ma kartę **Git** z
zapisem tego, co Editora uruchomiła w twoim imieniu: wierszem polecenia, jego wyjściem oraz
kodem wyjścia i czasem trwania.

Rejestruje polecenia, *o które prosiłeś*: commit, push, pull, fetch, checkout,
stash i clone. Pomija odczyty `status` i `diff`, które powtarza przy każdym
przełączeniu karty, zmianie fokusu i zapisie, bo by je zagrzebały.

Klonowanie, fetch, pull i push otwierają kartę Git zaraz po starcie i pokazują
działające polecenie: wiersz polecenia `git`, potem postęp samego Git (counting,
receiving, resolving, writing) aktualizowany w miejscu, a potem wiersz zakończenia. Gdy polecenie
działa, przycisk **Zatrzymaj** na karcie lub `git.cancel` je anuluje. Polecenie, które się nie powiedzie,
także wysuwa kartę na wierzch. Lokalne polecenie, które się powiedzie, tego nie robi, więc akcja w Dzienniku
Git zostawia dziennik na widoku, a zapis jest dostępny, gdy otworzysz
okno.

Push, pull, commit lub inne polecenie Git, które nadal działa, gdy zamkniesz jego
okno, kończy się samo. Jeśli potem się nie powiedzie, nie otwiera się żadne okno dialogowe, bo nikt by go nie zobaczył. Inne otwarte
okno Editory zgłasza to zamiast tego na pasku stanu i w dzienniku komunikatów jako nieprzeczytany
błąd z nazwą projektu i wyjściem Git w jednym wierszu: *Push failed (in the
window of site, now closed): remote: rejected by policy · …*. Gdy nie jest otwarte żadne inne
okno, błąd trafia do
[Dziennika aplikacji](/docs/troubleshooting#seeing-errors-in-a-packaged-build).

Po pullu zapis wymienia zmienione pliki. Kliknięcie
wykresu zmian pliku (`4 ++--`) otwiera diff tego pliku między commitem, na którym byłeś,
a tym, który przyniósł pull; kliknięcie nazwy pliku otwiera plik.

Porównywanie plików i rozwiązywanie konfliktów scalania opisuje strona
[Diff i scalanie](/docs/diff-merge). Pull requesty, przeglądy i przebiegi CI opisuje strona
[GitHub](/docs/github).
