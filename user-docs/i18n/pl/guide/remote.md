---
title: Pliki zdalne (SFTP)
description: "Edytuj pliki na hoście SSH i uruchamiaj tam Git, budowanie, serwery języka i debuggery, a także w kontenerze lub w WSL."
source: 7f8a20a4bcd7
---

Editora potrafi edytować pliki na zdalnym hoście przez **SSH/SFTP**. Folder
zdalny otwiera się jako projekt we własnym oknie i odtąd edycja, podświetlanie
składni, wyszukiwanie, zakładki, notatki i podgląd działają przez sieć. Zapis
trafia prosto na serwer, bez okna dialogowego, gdy kopia na serwerze się nie
zmieniła. Jeśli zmieniła się od chwili otwarcia lub ostatniego zapisu pliku,
Editora pyta przed jej nadpisaniem.

Na hoście, któremu pozwolisz uruchamiać polecenia, narzędzia sterowane przez
Editorę działają **na tym hoście**, przez to samo połączenie SSH: Git i `gh`,
ripgrep, budowanie, testy i uruchamianie, [narzędzia zewnętrzne](/docs/external-tools),
serwery języka, debuggery oraz obserwowanie zmian z zewnątrz. Zobacz
[Co działa zdalnie, a co nie](#what-works-remotely-and-what-doesnt).

Projekt na tym komputerze również może uruchamiać swoje narzędzia gdzie indziej,
podczas gdy jego pliki edytujesz tutaj: w kontenerze Docker lub Podman, do
którego zamontowano folder (zobacz
[Narzędzia w kontenerze](#tools-in-a-container)), albo, w systemie Windows, w
dystrybucji WSL, w której leży folder (zobacz
[Narzędzia w WSL (Windows)](#tools-in-wsl-windows)).

Albo projekt zostaje na tym komputerze, a na hoście działają tylko jego
programy: [wdrożenie](/docs/deployments) przed każdym uruchomieniem kopiuje to,
co się zmieniło, do folderu na hoście, a potem uruchamia, buduje i debuguje
program w tej kopii.

## Łączenie

| Działanie | Polecenie |
| --- | --- |
| Połączenie z hostem | `remote.connect` |
| Zarządzanie zapisanymi połączeniami | `remote.manageConnections` |
| Otwarcie zdalnego pliku według URI | `remote.openFile` |
| Rozłączenie | `remote.disconnect` |

![Okno Połącz z SFTP nad edytorem, z polami Host, Port, Użytkownik, Uwierzytelnianie, Plik klucza, Sekret i Ścieżka](/screenshots/docs/remote-connect.png "Łączenie z hostem przez SFTP.")

`remote.connect` (*Zdalne: Połącz z SFTP…*) otwiera formularz na host, port,
użytkownika, metodę logowania i folder do otwarcia (puste oznacza folder
domowy). Formularz nie ma pola hasła: o hasło, frazę dostępu do klucza lub kod
2FA Editora pyta w trakcie logowania, gdy serwer lub klucz ich potrzebuje
(zobacz [Uwierzytelnianie](#authentication)). Po udanym połączeniu folder
zdalny otwiera się jako [projekt we własnym oknie](#remote-folders-as-projects),
a okno narzędzi Projekt pokazuje jego drzewo. Okno, z którego się łączysz,
zostaje bez zmian. Gdy projekty są wyłączone (Ustawienia → Obszar roboczy),
folder jest zamiast tego montowany jako drzewo Projekt bieżącego okna.
Połączenia są zapamiętywane w
`connections.json`.

### Hosty z konfiguracji SSH

Gdy `~/.ssh/config` wymienia hosty, formularz ma przycisk **Z konfiguracji ssh**
z ich listą: każdą pojedynczą nazwę hosta z wiersza `Host`, w kolejności z pliku
(wzorce takie jak `*.example.com` są pomijane). Wybierz jedną albo wpisz nazwę
znaną konfiguracji, a formularz pokaże pod polami, co konfiguracja o niej mówi,
jako
`From ~/.ssh/config: HostName … · ProxyJump … · IdentityFile …`, i wypełni
jej pola **Użytkownik** i **Port**, dopóki sam czegoś w nich nie wpiszesz.

Logowanie stosuje się wtedy do konfiguracji tak jak `ssh`:

- **HostName**, **Port** i **User** decydują, dokąd i jako kto się łączysz.
- **ProxyJump** łączy się najpierw przez host pośredniczący. Klucz hosta
  pośredniczącego też jest sprawdzany w `known_hosts`, a jeśli jest nowy,
  Editora pyta o niego tak samo.
- Klucze **IdentityFile** są oferowane przy logowaniu Automatycznym, przed
  kluczami domyślnymi; **IdentitiesOnly yes** pomija klucze domyślne.
- **IdentityAgent** wybiera [agenta SSH](#ssh-agent).
- Wiersze **Include** są wczytywane, także z wzorcami (`Include conf.d/*`, również w Windows).
  Względna nazwa jest szukana w `~/.ssh`, a pliki pasujące do wzorca są
  czytane w kolejności nazw.

Sekcje `Match` są pomijane, bo Editora nie umie ocenić ich warunków, a reszta
pliku jest czytana; opcje ustawione tylko w sekcji `Match` nie obowiązują.
`ProxyCommand` nie jest obsługiwane. Konfiguracja, której w ogóle nie da się
odczytać, jest ignorowana, a łączenie przebiega tak, jakby jej nie było. Plik i
każdy plik, który dołącza, są czytane ponownie, gdy się zmienią.

![Formularz Połącz z SFTP nad shelf.py: host staging wybrany z menu Z konfiguracji ssh, Port 2222 i Użytkownik ada wypełnione z konfiguracji, logowanie Automatyczne (jak ssh), Ścieżka /srv/shelf, a pod polami wiersz Z ~/.ssh/config: HostName staging.example.com · IdentityFile /home/ada/.ssh/id_ed25519](/screenshots/docs/remote-ssh-config.png "Host z ~/.ssh/config: formularz pokazuje, co mówi o nim konfiguracja.")

### Gdy połączenie się nie powiedzie

Nieudane połączenie podaje powód w oknie dialogowym z radą i komunikatem
źródłowym:

- **Nie można dotrzeć do** hosta: nie ma takiej nazwy, nic nie nasłuchuje na
  porcie albo z tej sieci nie ma do niego trasy.
- Host **nie odpowiedział na czas**.
- **Klucz hosta** **się zmienił**: zobacz
  [Weryfikacja klucza hosta](#host-key-verification).
- Host **nie zaakceptował logowania**: żaden z wypróbowanych sposobów nie został
  przyjęty.

Każdy inny błąd brzmi **Nie można połączyć się z** hostem, z komunikatem
serwera. Anulowanie pytania przy logowaniu albo odrzucenie klucza nowego hosta
wyświetla tylko **Anulowano logowanie do** hosta na pasku stanu.

**Rozłącz** zamyka wszystkie połączenia okna, nie tylko zamontowane, i zamyka
samo połączenie SSH, a nie tylko jego kanał plików. Gdy zdalne karty mają
niezapisane zmiany, wymienia je i najpierw pyta; ich karty pozostają otwarte,
ale nie można ich zapisać do czasu ponownego połączenia.

## Foldery zdalne jako projekty

Folder zdalny jest projektem jak każdy lokalny: widnieje obok innych projektów
w przełączniku projektów (`project.switch`) i ma własne okno, własne zapisane
karty i układ oraz własne [zaufanie](/docs/trusted-folders).
Folder na serwerze i folder lokalny o tej samej ścieżce mają zaufanie nadawane
osobno.

Połączenie z folderem zdalnym z innego okna loguje się raz. Okno projektu
przejmuje
połączenie, którym właśnie się zalogowano, więc o hasło lub frazę dostępu
Editora pyta raz, a serwer wymagający jednorazowego kodu 2FA potrzebuje tylko
jednego. Zamknięcie okna, z którego się łączysz, pozostawia okno projektu
połączone. Tylko gdy okno, z którego się łączysz, ma nadal otwarte karty na tym
hoście, zachowuje ono swoje połączenie, a okno projektu loguje się samodzielnie.

Ponowne otwarcie projektu zdalnego, z przełącznika projektów albo gdy Editora
przywraca swoje okna przy starcie, otwiera jego okno i wyświetla formularz
połączenia wypełniony dla jego hosta, ponieważ hasło ani fraza dostępu nigdy nie
są przechowywane. Dopóki połączenie nie nastąpi, panel Projekt wyświetla
**Brak połączenia z** hostem i przycisk **Połącz ponownie**. Karty, które
miałeś otwarte, wracają wraz z połączeniem, razem z pozycjami kursora.

Ten sam panel pojawia się, gdy połączenie zostanie utracone, i po **Rozłącz**.
Editora co 30 sekund pyta serwer, czy nadal jest dostępny, i rezygnuje po trzech
pytaniach bez odpowiedzi, więc sieć, która po cichu zrywa połączenie, zostaje
zauważona po mniej więcej półtorej minuty, a nie wtedy, gdy zadziała systemowy
limit czasu TCP.

![Okno projektu dla folderu zdalnego shelf: drzewo Projekt wymienia jego pliki Python, test_shelf.py jest otwarty w edytorze z chmurką na karcie, a pasek stanu pokazuje SFTP i No Git](/screenshots/docs/remote-project.png "Folder zdalny otwarty jako projekt we własnym oknie.")

## Zapisane witryny

Zapisane witryny mają trzy miejsca poza selektorem w palecie:

- Okno narzędzi **Witryny zdalne** (`tool.remote`; `M-g r` w mapie klawiszy Emacs) z listą wszystkich
  zapisanych witryn i przyciskami Nowa, Połącz i Usuń.
- Strona **Ustawienia → Zdalne** (`remote.settings`) do dodawania, edytowania i
  usuwania witryn: etykieta, host, port, użytkownik, metoda uwierzytelniania i
  ścieżka klucza, a w sekcji **Ten host** to, czy host może
  [uruchamiać polecenia](#allowing-a-host-to-run-commands) i jakich poleceń
  narzędzi tam używać.
- Lista szybkiego łączenia **Witryny zdalne** na [stronie powitalnej](/docs/workspace).

Wybranie witryny otwiera formularz połączenia z wypełnionymi polami. O hasło lub
frazę dostępu do klucza Editora pyta przy każdym logowaniu, które ich wymaga, i
nigdy ich nie przechowuje.

Na stronie Ustawień każde pole jest zapisywane, gdy je opuścisz lub naciśniesz
Enter; nie ma przycisku Zapisz. Wartość, która nie może działać, zabarwia pole
na czerwono, z powodem w podpowiedzi, a witryna zachowuje ostatnie poprawne
wartości, dopóki tego nie poprawisz: **Port** przyjmuje liczbę od 1 do 65535
(puste oznacza 22), **Host** przyjmuje tylko nazwę lub adres serwera (bez spacji,
bez `user@`,
bez portu i bez `sftp://`), a **Użytkownik** nie przyjmuje spacji,
`@` ani `:`. **Plik klucza** wpisany jako
`~/.ssh/...` jest zapisywany z uzupełnionym folderem domowym, a **Przeglądaj…**
otwiera się w `~/.ssh`. Plik klucza, którego nie da się odczytać, jest oznaczany
ostrzeżeniem, ale zachowywany, bo klucz może leżeć na dysku, który nie jest
jeszcze zamontowany. **Połącz…** zapisuje to, co wpisano, i otwiera formularz
połączenia dla wybranej witryny. **Usuń** najpierw pyta
**Usunąć „*witryna*”?**; domyślnym przyciskiem jest Anuluj.

## Uwierzytelnianie

Wybór **Uwierzytelnianie** w formularzu decyduje, czego logowanie może użyć:

- **Automatyczne (jak ssh)**, wartość domyślna, loguje się tak jak `ssh`:
  najpierw klucze, które przechowuje [agent SSH](#ssh-agent), potem klucze
  `IdentityFile`, które
  `~/.ssh/config` podaje dla hosta, potem istniejące klucze domyślne w `~/.ssh`
  (`id_ed25519`, `id_ecdsa`, `id_rsa`, chyba że konfiguracja mówi
  `IdentitiesOnly yes`), a na końcu hasło lub własne pytania serwera, jeśli
  serwer je oferuje.
- **Plik klucza prywatnego** oferuje tylko ten klucz: bez agenta i bez innych
  plików kluczy. Serwer, który po kluczu prosi o kod 2FA, nadal dostaje
  odpowiedzi na swoje pytania.
- **Hasło** loguje się hasłem i odpowiedziami na własne pytania serwera, nie
  oferując żadnego klucza.

Sekrety nigdy nie są przechowywane, tylko dane połączenia (host, użytkownik,
ostatnia ścieżka i wybrana metoda). Wpisane hasło lub fraza dostępu nigdy nie
trafiają na dysk, a one i klucze są usuwane z sesji SSH, gdy tylko logowanie się
zakończy.

Działają klucze każdego typu, jaki tworzy `ssh-keygen`, w tym ed25519 (jego
domyślny), podobnie jak serwer oferujący tylko klucz hosta ed25519.

### Pytania podczas logowania

O to, czego potrzebuje logowanie, Editora pyta w oknie **Zaloguj się**, w chwili,
gdy serwer lub klucz tego potrzebuje, tak jak `ssh` pyta w terminalu:

- **Hasło dla** *użytkownik@host*, gdy serwer chce hasła.
- **Fraza dostępu do klucza** *plik*, tylko gdy klucz okaże się zaszyfrowany i
  ma zostać użyty.
- Własne pytania serwera, takie jak kod 2FA, kod jednorazowy czy odpowiedź Duo,
  jego słowami, każde w osobnym polu. Odpowiedź jest ukryta podczas pisania,
  chyba że serwer mówi, że może być widoczna.

O nieprzyjętą odpowiedź Editora pyta ponownie, a okno mówi **Nie
zaakceptowano. Spróbuj ponownie.** Za ponowną próbę liczy się tylko to samo
pytanie zadane jeszcze raz: serwer, który pyta etapami (hasło, potem kod),
pokazuje pytanie o kod jako nowe. Hasło i fraza dostępu każdego klucza mają
trzy próby. Anulowanie frazy dostępu pomija ten klucz, a logowanie przechodzi do
następnego sposobu. Anulowanie hasła lub pytania serwera kończy logowanie i
mówi o tym tylko pasek stanu. Pytanie pozostawione bez odpowiedzi przez dwie
minuty liczy się jako anulowane, a jego okno się zamyka; pytanie o klucz hosta
zachowuje się tak samo. Serwer, który prosi o nowe hasło, bo stare wygasło, nie
jest obsługiwany: logowanie się nie udaje.

Czas, który poświęcasz na odpowiedzi, wliczając pytanie o klucz hosta i dotknięcie
klucza bezpieczeństwa, nie wlicza się do limitu czasu logowania, więc
odczytywanie kodu z telefonu nie przerywa połączenia.

### Agent SSH

Logowanie Automatyczne używa kluczy przechowywanych przez agenta SSH, przed
jakimkolwiek plikiem klucza:
`ssh-agent`, 1Password, Secretive, gpg-agent lub agent OpenSSH systemu Windows.
Dzięki temu loguje się klucz na kluczu bezpieczeństwa (FIDO) lub karcie
inteligentnej albo przechowywany w menedżerze haseł, a klucz odblokowany przez
agenta nie wymaga frazy dostępu. Oczekiwanie na dotknięcie klucza
bezpieczeństwa lub zgodę menedżera haseł nie przerywa logowania z powodu limitu
czasu.

Agent jest wyszukiwany tak, jak robi to `ssh`:

1. `IdentityAgent` hosta w `~/.ssh/config`, gdy wskazuje agenta: ścieżka gniazda
   (może zaczynać się od `~` i używać `%d` dla folderu domowego oraz `%u` dla
   nazwy użytkownika), `SSH_AUTH_SOCK` lub zmienna, taka jak `$MY_AGENT_SOCK`.
   `IdentityAgent none` wyłącza agenta dla tego hosta.
2. W przeciwnym razie `$SSH_AUTH_SOCK`.
3. W przeciwnym razie, w Windows, potok agenta OpenSSH
   (`\\.\pipe\openssh-ssh-agent`), który może obsługiwać także 1Password.

Agent, który nie działa, jest po cichu pomijany, a logowanie przechodzi do
plików kluczy. Gdy logowanie Automatyczne przechodzi przez host pośredniczący
`ProxyJump`,
host pośredniczący też jest logowany za pomocą agenta. Logowania Plik klucza
prywatnego i Hasło nigdy nie pytają agenta, a agent nigdy nie jest przekazywany
na serwer.

## Weryfikacja klucza hosta

Editora weryfikuje klucz hosta serwera względem `~/.ssh/known_hosts`,
domyślnego pliku, którego używa `ssh`, więc host zaakceptowany już w terminalu
łączy się bez pytania. Nazwy hostów są dopasowywane tak jak w `ssh`, bez
rozróżniania wielkości liter, łącznie z wpisami zahaszowanymi. To jedyny
czytany plik: `UserKnownHostsFile`
w konfiguracji SSH i systemowy `ssh_known_hosts` nie są czytane, więc o host
znany tylko stamtąd Editora zapyta raz. Host, z którym nigdy się nie łączyłeś,
pokazuje swój odcisk i najpierw pyta (**Nieznany klucz hosta**); **Połącz**
zapisuje klucz w `known_hosts`, więc pytanie się nie powtórzy, a odmowa kończy
łączenie, zostawiając tylko informację na pasku stanu. Przy `ProxyJump` klucz
hosta pośredniczącego jest sprawdzany tak samo.

Host, którego klucz **się zmienił**, jest od razu odrzucany, bez żadnego
przycisku pozwalającego go przepuścić, bo właśnie tak wygląda próba podszycia
się. Komunikat błędu o tym mówi i podaje polecenie usuwające stary wpis
(`ssh-keygen -R host`,
lub `ssh-keygen -R [host]:port` dla portu innego niż
22) na wypadek, gdy serwer został przeinstalowany albo jego klucz celowo
wymieniony.

![Pytanie Nieznany klucz hosta: nie można ustalić autentyczności hosta staging.example.com, odcisk jego klucza ssh-ed25519, rada, by przed połączeniem porównać go z odciskiem serwera, oraz przyciski Anuluj i Połącz](/screenshots/docs/remote-host-key.png "Pierwsze połączenie z hostem pyta o jego klucz.")

## Co działa zdalnie, a co nie

Funkcje plikowe zawsze działają w folderze zdalnym: edycja, podświetlanie,
znajdowanie i zamiana, Znajdź w plikach, zakładki, notatki, podgląd oraz PDF i
drukowanie. Ostatnie pliki zachowują pliki zdalne i otwierają je ponownie, gdy
połączenie jest otwarte.

Wszystko, co uruchamia program, wymaga zgody hosta na uruchamianie poleceń. Gdy
host ją ma, te narzędzia działają **na hoście**, na koncie, na które się
zalogowałeś, każde na własnym kanale tego samego połączenia SSH. Nic nie jest
tam instalowane.

### Zezwalanie hostowi na uruchamianie poleceń

Gdy po raz pierwszy otworzysz folder na hoście, Editora pyta raz: **Uruchamiać
polecenia na** hoście? Pytanie podaje host i konto oraz mówi, że serwer języka
Java przechowuje tam swój indeks w `~/.cache/editora`.

- **Zezwól** jest zapamiętywane dla tego hosta (użytkownik, host i port), razem
  z zapisanymi witrynami.
- **Nie teraz** obowiązuje do ponownego uruchomienia Editory; funkcje plikowe
  nadal działają.

Aby cofnąć zgodę hosta, otwórz **Ustawienia → Zdalne**
(`remote.settings`), wybierz witrynę i odznacz **Zezwalaj na uruchamianie
poleceń na tym hoście** w sekcji **Ten host**. Tam też możesz zezwolić hostowi,
któremu odpowiedziałeś Nie teraz. Zmiany docierają od razu do każdego otwartego
okna: Git, serwery języka i obserwowanie zmian z zewnątrz odpowiednio się
uruchamiają lub zatrzymują.

Usunięcie witryny w Ustawienia → Zdalne proponuje też zapomnienie zgody hosta
(**Zapomnij też, że Editora może uruchamiać polecenia na** hoście, zaznaczone),
gdy host miał zgodę i nie używa go żadna inna zapisana witryna; ponowne
połączenie najpierw wtedy zapyta. Usunięcie witryny z okna narzędzi Witryny
zdalne albo pozostawienie tego pola odznaczonego zachowuje jej odpowiedź i
polecenia narzędzi, więc ponowne dodanie witryny ani nie pyta znowu, ani ich nie
traci.

Przełącznikiem dla wszystkich hostów jest **Uruchamiaj polecenia na zdalnym
hoście** w Ustawienia → Zdalne, pod zapisanymi witrynami, a także **Zdalne:
Przełącz uruchamianie poleceń na hoście**
(`remote.toggleExecution`). Domyślnie jest włączony; po wyłączeniu żaden host
niczego nie uruchamia, niezależnie od udzielonej zgody, a sekcja **Ten host**
każdej witryny jest wyszarzona. Ponowne włączenie przy otwartym folderze
zdalnym pyta o ten host, jeśli nie ma jeszcze zgody. Ten sam przełącznik
obejmuje [kontenery](#tools-in-a-container) i [dystrybucje WSL](#tools-in-wsl-windows):
gdy jest wyłączony, narzędzia projektu działają na tym komputerze.

Zgoda obejmuje narzędzia, którymi Editora już steruje, wymienione poniżej, oraz
[Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl),
który otwiera powłokę na hoście, gdy o nią poprosisz. Editora nie uruchamia na
hoście agenta AI. Zapisuje na hoście tylko
tam, gdzie zapisują te narzędzia, oraz w `~/.cache/editora` (indeks serwera
języka Java, wtyczka java-debug i klasy skompilowane do debugowania).

### Co działa na hoście

| Funkcja | Na hoście, który może uruchamiać polecenia |
| --- | --- |
| [Git](/docs/git) | Status, paski zmian, log, blame, przygotowywanie (także pojedynczych fragmentów), commit, gałęzie, schowki, fetch / pull / push, clone i init, wszystko przez `git` hosta z poświadczeniami hosta. Automatyczne pobieranie działa jak dla repozytorium lokalnego. Blame używa pliku `.git-blame-ignore-revs` repozytorium, a działania Git drzewa Projekt na zagnieżdżonym repozytorium, submodule lub worktree dotyczą tego repozytorium. |
| [GitHub](/docs/github) | Własne `gh` hosta, zalogowane tam. Linki otwierają się w lokalnej przeglądarce. |
| [Znajdź w plikach](/docs/navigation#find-in-files) | Ripgrep hosta przeszukuje folder jednym poleceniem, gdy *Używaj ripgrep, gdy jest dostępny* jest włączone, a host ma `rg`. W przeciwnym razie każdy plik jest czytany przez SFTP. |
| Pliki w [Szukaj wszędzie](/docs/navigation#search-everywhere) | Host wyświetla pliki projektu, pomijając ignorowane, jak dla projektu lokalnego. Dla projektu zdalnego nie ma symboli. |
| [Uruchamianie, budowanie i testy](/docs/run-debug#running-on-a-remote-host) | Uruchamianie pliku (skryptu powłoki interpreterem, który jego shebang wskazuje na hoście, skryptu Python w venv projektu na hoście), klasy głównej, konfiguracji skryptów / make / npm, z wyjściem, wejściem i Zatrzymaj jak lokalnie; oraz budowanie i uruchamianie testów Maven, Gradle, npm, Cargo i Go, z wyjściem i Zatrzymaj (konsola Wyjście nie przyjmuje wejścia). Budowanie Maven klasy głównej działa na hoście i trafia strumieniem do konsoli Uruchamianie. |
| [Serwery języka](/docs/lsp) | Każdy serwer działa na hoście: uzupełnianie, podpowiedzi, diagnostyka, przejście do definicji, zmiana nazwy i reszta. W folderze, któremu nie zaufałeś, serwery wczytujące budowanie projektu czekają, jak lokalnie ([szczegóły](/docs/lsp#servers-that-load-a-projects-build)). |
| [Debugowanie](/docs/debugging) | Python (debugpy), JavaScript (vscode-js-debug) i Java (java-debug w `jdtls` hosta). |
| [Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl) | Prawdziwy terminal na hoście, w folderze projektu, z [integracją powłoki](/docs/terminal#shell-integration). Otwórz terminal tutaj na folderze zdalnym otwiera go tam. Zerwane połączenie zachowuje tekst karty i oferuje Połącz ponownie. |
| Zmiany z zewnątrz | Folder projektu jest obserwowany na hoście, więc `git pull` lub budowanie tam aktualizuje drzewo Projekt, Git, serwery języka i otwarty plik, który się zmienił. Host z `inotifywait` zgłasza zmiany od razu; pozostałe są sprawdzane co kilka sekund. |

Narzędzia to te, które znajduje `PATH` samego hosta. Gdy znajduje niewłaściwe
albo żadne, ustaw polecenie dla tego hosta w **Ustawienia → Zdalne → Ten host**:
**Git**, **GitHub CLI**, **ripgrep**, **Katalog główny JDK**, **Maven**,
**Node.js**, **Python do uruchamiania i testów**, **Python do debugowania**,
**Debugger JavaScriptu (vscode-js-debug)**, **Plik jar wtyczki java-debug** i
**Serwery języka**, po jednym wierszu
`server = command` na serwer (na przykład
`python = basedpyright-langserver --stdio`). Polecenia i ścieżki są takie, jak
zna je host; zmiana obowiązuje od następnego polecenia lub serwera
uruchomionego tam.
**Maven** to `mvn`, które uruchamia budowanie Maven na tym hoście, gdy projekt
nie ma wrappera; używają go też ustalanie classpath przez Uruchamianie i
budowanie przed uruchomieniem, które zapisują ustaloną classpath do pliku w
`/tmp` hosta.
**Python do uruchamiania i testów** jest używany, gdy projekt nie ma venv na
hoście i nie wybrano dla niego interpretera; gdy pole jest puste, pliki Python
zwykle uruchamia `python3` hosta (pełna kolejność jest w
[Uruchamianie na zdalnym hoście](/docs/run-debug#running-on-a-remote-host)).
Ustawienia wskazujące programy na tym komputerze, takie jak lokalne polecenie
Git czy Domyślny JDK, nigdy nie są wysyłane na host.

Polecenia działają w środowisku logowania konta: z `PATH` i ustawieniami
regionalnymi jego powłoki logowania oraz każdą zmienną, którą eksportuje jego
profil logowania (`~/.bash_profile`,
`~/.zprofile` lub `~/.profile`), taką jak `JAVA_HOME`, `MAVEN_OPTS`,
`GOPATH` czy zmienne menedżera wersji. Zmienne należące do samej sesji
logowania (znak zachęty, historia, `SSH_*`, ekran) są pomijane.

### Nadal tylko lokalnie

Te funkcje działają tylko na plikach na tym komputerze, niezależnie od tego, na
co pozwala host:

- [Historia lokalna](/docs/local-history)
- [klient HTTP](/docs/http-client) i
  [Podgląd HTML na żywo](/docs/html-live-preview): zdalny plik HTML nie ma
  globusa, a polecenia Podgląd HTML mówią, że plik jest na zdalnym hoście
- *Pokaż w menedżerze plików* i *Zapis jako administrator*
- śledzenie rosnącego [pliku dziennika](/docs/log-viewer) otwartego z hosta;
  aby śledzić plik na hoście, użyj **Dziennik: Otwórz strumień dziennika…** z
  [Plik przez SSH](/docs/log-viewer#live-logs-from-other-places)
- zatwierdzony w projekcie `.editora/settings.json`
- Przejdź do symbolu w projekcie, które musiałoby czytać każdy plik źródłowy
  przez sieć
- serwer języka Astro oraz debugowanie języków innych niż Python, JavaScript i
  Java

### Obsługiwane hosty

Zdalne polecenia działają z serwerami **OpenSSH**, w Linuksie i macOS (gdzie
jest nim Logowanie zdalne), oraz z **dropbear**. Powłoka logowania konta musi
być powłoką POSIX (`sh`, `bash`, `dash`, `zsh`); hosty Windows oraz powłoki logowania fish i csh
nie są obsługiwane. Zatrzymaj kończy program razem ze wszystkim, co uruchomił
(na dropbear, gdy host ma `setsid`), a utracone połączenie kończy go także na
hoście.

## Zapisywanie

- **Zapisz** zapisuje na serwerze, najpierw pytając, gdy kopia na serwerze
  zmieniła się od chwili otwarcia lub ostatniego zapisu.
- Plik **bez prawa zapisu** na serwerze otwiera się w
  [Trybie podglądu](/docs/editing#read-only-and-view-mode). Nigdy nie jest
  zastępowany po cichu: Zapisz najpierw pyta, a automatyczny zapis go nie
  zapisuje.
- **Zapisz jako** na zdalnej karcie zapisuje **kopię lokalną**, a karta staje
  się tym plikiem lokalnym. Działa to także po utracie połączenia, więc
  niezapisaną zdalną pracę zawsze można zachować.
- Plik zdalny stosuje się do [`.editorconfig`](/docs/editorconfig) nad nim na
  hoście, łącznie z kodowaniem znaków, tak jak plik lokalny. Bez niego plik w
  kodowaniu innym niż UTF-8 wymaga
  [wybrania kodowania](/docs/workspace#file-encodings) przez *Bufor: Otwórz
  ponownie z kodowaniem…* lub *Bufor: Zapisz z kodowaniem…*. Wybór jest
  zapamiętywany dla tego pliku, jak dla lokalnego.
- Zdalny plik Markdown jest sprawdzany według
  [konfiguracji markdownlint](/docs/markdown#project-configuration) nad nim na
  hoście, tak jak plik lokalny. Zawartość folderów hosta jest przechowywana
  przez minutę; konfiguracja zapisana w Editorze obowiązuje od razu.

Notatki osobiste do pliku zdalnego są przechowywane pod ścieżką, przez którą go
otwarto, a nie pod celem dowiązania symbolicznego, więc plik otwarty przez
dowiązanie i przez swoją prawdziwą ścieżkę ma dla każdej z nich osobny zestaw
notatek.

## Za kulisami

Ścieżka zdalna to prawdziwa `java.nio.file.Path` w systemie plików SFTP, więc te
same ścieżki kodu otwierania, zapisu, listowania i wyszukiwania działają bez
zmian. Transportem jest Apache MINA SSHD. Zapis używa atomowej zmiany nazwy po
stronie serwera, gdy host ją obsługuje. Jeśli bezpiecznego zastąpienia nie da
się dokończyć, Editora zachowuje poprzednią kopię zdalną, zamiast ryzykować
częściowy plik.

Każde okno łączy się przez jednego wspólnego klienta SSH, dzięki czemu
zalogowane połączenie może przejść do okna projektu; każde okno nadal samo
sprawdza klucze hostów i zadaje swoje pytania logowania. Editora łączy się z
agentem SSH przez jego gniazdo Unix lub, w Windows, przez jego nazwany potok,
bez biblioteki natywnej, i nie oferuje serwerowi przekazywania agenta.

## Narzędzia w kontenerze

Folder projektu na tym komputerze, zamontowany (bind mount) w działającym
kontenerze **Docker** lub **Podman**, może mieć swoje narzędzia uruchamiane
**wewnątrz kontenera**: Git i `gh`, uruchamianie, budowanie i testy, serwery
języka oraz debuggery, każde z własnym `PATH`, środowiskiem i użytkownikiem
kontenera. Pliki zostają tam, gdzie są, i edytujesz je tutaj jak w każdym
projekcie lokalnym; przenoszą się tylko polecenia.

### Który kontener

- **Kontener deweloperski projektu.** Gdy folder projektu ma konfigurację
  kontenera deweloperskiego (`.devcontainer/devcontainer.json`, `.devcontainer.json`, albo folder
  `.devcontainer`), a Dev Containers CLI lub VS Code uruchomiły dla niego
  kontener, Editora znajduje ten kontener po folderze, dla którego go
  uruchomiono. Projekt bez takiej konfiguracji nigdy nie jest wyszukiwany, więc
  jego otwarcie nie uruchamia żadnego polecenia silnika.
- **Kontener, który wybierzesz.** **Kontenery: Uruchamiaj narzędzia tego
  projektu w kontenerze…** (`container.attach`) wyświetla działające kontenery,
  a wybrany jest zapamiętywany dla folderu projektu.

Tak czy inaczej, jedno z powiązanych montowań kontenera musi obejmować folder
projektu; nazwany wolumin się nie liczy. Jeśli wybierzesz kontener, który go
nie obejmuje, Editora mówi, że kontener nie działa lub nie montuje folderu.
Polecenie działa w oknie
projektu na tym komputerze; gdzie indziej prosi najpierw o otwarcie takiego
projektu.

Editora szuka kontenera, gdy projekt się otwiera, i ponownie, gdy jego okno
wraca na pierwszy plan (najwyżej co 30 sekund), więc kontener deweloperski
uruchomiony lub zatrzymany w międzyczasie zostaje zauważony. Pasek stanu mówi,
kiedy narzędzia projektu zaczynają działać w kontenerze i kiedy znów działają
na tym komputerze. Polecenia działają jako `remoteUser` (lub `containerUser`)
kontenera deweloperskiego, a w przeciwnym razie jako własny użytkownik obrazu.

### Zezwalanie kontenerowi

Gdy narzędzia projektu po raz pierwszy mogłyby działać w kontenerze, Editora
pyta raz (**Uruchamianie narzędzi w kontenerze**), czy je tam uruchamiać.
Pytanie podaje kontener, folder i polecenie silnika oraz mówi, że Editora
przechowuje tam pliki robocze w `~/.cache/editora`.

- **Zezwól** jest zapamiętywane dla tego kontenera, po nazwie, razem z
  odpowiedziami dla hostów w `connections.json`.
- **Nie teraz** pozostawia narzędzia projektu na tym komputerze i nie pyta
  ponownie do ponownego uruchomienia Editory.

Wybranie kontenera przez *Kontenery: Uruchamiaj narzędzia tego projektu w
kontenerze…* samo w sobie jest zgodą, więc o nic nie pyta.

**Kontenery: Uruchamiaj narzędzia tego projektu tutaj** (`container.detach`)
cofa ten wybór: zapomina kontener wybrany dla projektu, wycofuje zgodę, a
narzędzia znów działają na tym komputerze. O kontener deweloperski opuszczony w
ten sposób Editora nie pyta ponownie do ponownego uruchomienia Editory.

Dopóki kontener nie ma zgody i dopóki
[Uruchamiaj polecenia na zdalnym hoście](#allowing-a-host-to-run-commands) jest
wyłączone, narzędzia projektu działają na tym komputerze, jak dla każdego
lokalnego folderu.

### Co działa w kontenerze

| Funkcja | W kontenerze |
| --- | --- |
| [Git](/docs/git) | Wszystko, co robi Git, przez `git` kontenera z konfiguracją i poświadczeniami kontenera. Ustawienia ignore-revs dla blame działają jak na hoście SSH. |
| [GitHub](/docs/github) | Własne `gh` kontenera, zalogowane tam. |
| [Uruchamianie, budowanie i testy](/docs/run-debug#running-in-a-container-or-wsl) | Uruchamianie pliku, klasy głównej, konfiguracji uruchamiania, z wyjściem, wejściem i Zatrzymaj jak lokalnie; oraz budowanie i uruchamianie testów Maven, Gradle, npm, Cargo i Go, z wyjściem i Zatrzymaj (konsola Wyjście nie przyjmuje wejścia). Java jest własną Javą kontenera. |
| [Serwery języka](/docs/lsp#language-servers-in-a-container-or-wsl) | Każdy serwer działa w kontenerze, ten, który znajduje jego `PATH`. jdtls dla Javy przechowuje indeks w kontenerze. W folderze, któremu nie zaufałeś, serwery wczytujące budowanie projektu czekają, jak lokalnie ([szczegóły](/docs/lsp#servers-that-load-a-projects-build)). |
| [Debugowanie](/docs/debugging-adapters#debugging-in-a-container-or-wsl) | Python (debugpy), JavaScript (vscode-js-debug) i Java (java-debug w jdtls kontenera), jak na hoście SSH. |
| [Narzędzia zewnętrzne](/docs/external-tools#running) | Każde narzędzie, ze ścieżkami kontenera w swoich makrach. |

Narzędzia to te, które znajduje `PATH` kontenera; polecenia narzędzi dla hosta w
**Ustawienia → Zdalne → Ten host** należą do zapisanych witryn SSH. Ustawienia
wskazujące programy na tym komputerze, takie jak lokalne polecenie Git czy
Domyślny JDK, nie są używane dla projektu, którego narzędzia działają w
kontenerze.

Wszystko, co czyta pliki, działa na nich tutaj, jak w każdym projekcie
lokalnym: edycja, wyszukiwanie (Znajdź w plikach używa ripgrep tego komputera),
Historia lokalna i obserwowanie zmian z zewnątrz, bo folder zamontowany w
kontenerze należy do tego komputera.

### Porty i debuggery

Do debuggera nasłuchującego na porcie wewnątrz kontenera, takiego jak
vscode-js-debug lub port debugowania Javy otwierany przez jdtls, Editora dociera
stąd niezależnie od sieci kontenera, łącznie z Podmanem bez roota i Docker
Desktop. Dla każdego połączenia Editora uruchamia w kontenerze mały
przekaźnik, który wymaga jednego z
`nc`, `bash` lub `python3`. Większość obrazów ma co najmniej `bash`; w obrazie bez żadnego
z tych trzech do portu nie da się dotrzeć, a sesja debugowania podaje
przyczynę.

### Pliki Editory w kontenerze

Editora przechowuje swoje pliki robocze w `~/.cache/editora` w katalogu domowym
kontenera: indeks serwera języka Java, dostarczaną przez siebie wtyczkę
java-debug, klasy kompilowane do debugowania pliku Java poza projektem oraz
konfigurację ignore-revs dla blame. Dzięki temu indeks przetrwa ponowne
uruchomienie Editory, a Debugowanie działa na luźnym pliku Java i z własną
wtyczką java-debug Editory, jak na hoście SSH. Folder istnieje tak długo jak
kontener: kontener utworzony od nowa zaczyna bez niego, a jdtls buduje swój
indeks ponownie.

### Gdy Editora się zatrzymuje

Przy normalnym zamknięciu Editora zatrzymuje programy, które uruchomiła w
kontenerze. Zakończenie połączenia po stronie Editory ich nie kończy, więc
jeśli Editora zostanie zabita lub ulegnie awarii, następne uruchomienie
zatrzymuje każdy serwer języka, debugger, budowanie lub uruchomiony program,
który zostawiła w kontenerze, po sprawdzeniu, że proces jest nadal tym, który
uruchomiła Editora.

### Docker czy Podman

Silnik to polecenie **Silnik kontenerów** w **Ustawienia → Zdalne**, w sekcji
*Uruchamiaj polecenia na zdalnym hoście*: `docker` (także gdy pole jest puste) lub `podman`,
który przyjmuje te same argumenty. Może to być wiersz polecenia, taki jak
`flatpak-spawn --host docker`. Editora uruchamia go na tym komputerze z `PATH`,
które odtwarza z twojej powłoki logowania, więc silnik znajdowany przez twój
terminal jest znajdowany także wtedy, gdy Editora zostanie uruchomiona z
pulpitu.

## Narzędzia w WSL (Windows)

W Windows projekt wewnątrz dystrybucji WSL, otwarty przez swoją ścieżkę Windows
`\\wsl.localhost\Ubuntu\home\ana\app` (lub starszą `\\wsl$\Ubuntu\…`), może mieć
swoje narzędzia uruchamiane **wewnątrz tej dystrybucji**: Git i `gh`,
uruchamianie, budowanie i testy, serwery języka oraz debuggery, z własnymi
narzędziami Linux dystrybucji i środowiskiem logowania jej konta, zamiast
programów Windows czytających pliki przez udział sieciowy. To, co tam działa,
jest takie samo jak dla
[kontenera](#what-runs-in-the-container).

### Zezwalanie dystrybucji

Gdy taki projekt otwiera się po raz pierwszy, Editora pyta raz (**Uruchamianie
narzędzi w WSL**), czy uruchamiać jego narzędzia w dystrybucji. Pytanie podaje
dystrybucję i folder oraz mówi, że Editora przechowuje tam pliki robocze w
`~/.cache/editora`.

- **Zezwól** jest zapamiętywane dla tej dystrybucji, razem z odpowiedziami dla
  hostów.
- **Nie teraz** pozostawia narzędzia projektu w Windows do ponownego
  uruchomienia Editory.

**Kontenery: Uruchamiaj narzędzia tego projektu tutaj** (`container.detach`)
cofa odpowiedź, a narzędzia znów działają w Windows. Tak jak dla kontenerów,
przełącznik
[Uruchamiaj polecenia na zdalnym hoście](#allowing-a-host-to-run-commands) musi
być włączony.

### Wewnątrz dystrybucji

Plik w dystrybucji jest przekazywany jej narzędziom przez swoją ścieżkę Linux
(`/home/ana/app/…`), a plik na dysku Windows przez swoją ścieżkę `/mnt/c/…`
(domyślne montowanie dysków w WSL).
Pierwsze polecenie może poczekać, aż WSL uruchomi dystrybucję. Pliki robocze
Editory, takie jak indeks serwera języka Java i wtyczka java-debug, są w
`~/.cache/editora` w katalogu domowym dystrybucji. Do portu debuggera wewnątrz
dystrybucji Editora dociera tak jak w kontenerze, przez przekaźnik, który
wymaga tam `nc`,
`bash` lub `python3`. Jeśli Editora zostanie zabita, następne uruchomienie
zatrzymuje to, co zostawiła działające w dystrybucji, z tym samym sprawdzeniem
co dla kontenera.

### Zmiany z zewnątrz w WSL

Windows nie potrafi obserwować folderu w udziale `\\wsl.localhost`, więc Editora
obserwuje zamiast tego folder projektu wewnątrz dystrybucji: `git pull` lub
budowanie uruchomione tam dociera do drzewa Projekt, Git i serwerów języka. Z
`inotifywait` w dystrybucji (pakiet `inotify-tools`) zmiany są zgłaszane od
razu; bez niego folder jest sprawdzany co kilka sekund. Gdy narzędzia projektu
działają w Windows, zmiany wprowadzone poza Editorą
w takim folderze nie są widoczne.
