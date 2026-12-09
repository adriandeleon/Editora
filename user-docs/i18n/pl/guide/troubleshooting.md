---
title: Rozwiązywanie problemów
description: "Zablokowane pierwsze uruchomienie, znajdowanie narzędzi zewnętrznych, Doctor, wtyczki, które zawodzą, dziennik aplikacji, odzyskiwanie po awarii, wydajność i resetowanie konfiguracji."
source: d44e5e5c7c4e
---

## Program uruchamiający jest blokowany przy pierwszym uruchomieniu

Instalator Windows nie jest podpisany, więc Windows go zatrzymuje, dopóki na to
nie zezwolisz. Robisz to tylko raz.

- **Windows**: gdy uruchomisz pobrany plik `.msi`, SmartScreen pokaże *System
  Windows ochronił Twój komputer* (Windows protected your PC). Kliknij **Więcej
  informacji** (More info), a potem **Uruchom mimo to** (Run anyway). Instalator
  instaluje Editorę dla wszystkich użytkowników komputera, więc Windows prosi
  następnie o uprawnienia administratora, a jego monit podaje wydawcę jako
  *Nieznany*. Po instalacji Editora uruchamia się bez tych monitów.
- **macOS**: aplikacja jest podpisana i poświadczona notarialnie przez Apple.
  Przy pierwszym otwarciu macOS pyta raz, czy otworzyć aplikację pobraną z
  Internetu; kliknij **Otwórz**.

Aby sprawdzić, czy pobrany plik jest tym, który zbudował przepływ pracy wydania,
zobacz [Sprawdzanie pobranego pliku](/docs/getting-started#checking-a-download).

## Narzędzia zewnętrzne nie są znajdowane

Serwery języka, adaptery debugowania, `git`, `mmdc` i program uruchamiający
pliki to zewnętrzne programy, które uruchamia Editora. Aplikacja uruchomiona z
GUI dziedziczy okrojony `PATH`, w którym często brakuje katalogów Homebrew, npm
i menedżerów wersji, więc narzędzie, które działa w terminalu, w aplikacji może
wyglądać na „nie znalezione”.

Przed uruchomieniem czegokolwiek Editora odbudowuje `PATH` z powłoki logowania
oraz typowych lokalizacji instalacji, co ratuje większość konfiguracji (łącznie
z katalogami bin poszczególnych wersji nvm/fnm/asdf). Środowisko Python
aktywowane przed uruchomieniem Editory (`$VIRTUAL_ENV`, `$CONDA_PREFIX`)
pozostaje na początku tego `PATH`. [Doctor](#doctor) pokazuje polecenie, które
znalazła każda funkcja, albo to, że nie znalazła żadnego. Jeśli narzędzie nadal
nie jest znajdowane:

- Ustaw jego ścieżkę bezwzględną na odpowiedniej stronie Ustawień (LSP,
  Debugowanie, Mermaid).
- Sprawdź, czy działa w zwykłej powłoce logowania, ponieważ to ten `PATH` czyta
  Editora.
- W systemie Windows nie ma konwencji powłoki logowania, więc lepiej ustawiać
  ścieżki bezwzględne.

## Doctor

**Widok: Doctor** (`view.doctor`, w menu Narzędzia) otwiera na całej karcie
raport kondycji każdego zewnętrznego polecenia, na którym opierają się funkcje
Editory: czy każde narzędzie jest zainstalowane, w jakiej wersji i czy Editora
patrzy na właściwą kopię, z naprawą **Zainstaluj…**, **Włącz** lub
**Ustawienia…** w wierszach, które jej wymagają. Zacznij tam, gdy coś, co
powinno działać, nie działa, i użyj **Kopiuj raport**, aby wkleić cały raport do
zgłoszenia błędu. Każdy wiersz i przycisk opisuje strona [Doctor](/docs/doctor).

### Aktualizuj… dla serwerów starszych niż te w Editorze

Serwer lub narzędzie, które Editora instaluje w wydaniu, z którym jest
testowana, dostaje w Doctor przycisk **Aktualizuj…**, gdy Twoja kopia jest
starsza. Zobacz
[Aktualizuj… dla serwerów starszych niż te w Editorze](/docs/doctor#update-for-servers-older-than-editoras).

## Serwer języka uruchamia się, ale nic nie robi

Pasek stanu pokazuje segment **LSP: \<serwer\>** z tym, co robi serwer
(**· uruchamianie**, **· pracuje**, **· indeksuje**, **· nie odpowiada**,
**· zatrzymany**), oraz pasek ładowania podczas inicjalizacji. **· indeksuje**
jest normalne po wyczyszczeniu obszaru roboczego Javy lub przy pierwszym
otwarciu: indeksowanie dużego projektu Java może potrwać kilka minut, a
wyszukiwania i odwołania na nie czekają. *LSP: Pokaż dziennik serwera…*
(`lsp.showServerLog`) pokazuje, co serwer wypisał, co zwykle wskazuje problem.
Jeśli nigdy się nie uspokaja, uruchom go ponownie przez *LSP: Uruchom ponownie
serwer…* (`lsp.restartServer`) albo wszystkie serwery przez *LSP: Uruchom
ponownie serwery języka* (`lsp.restartServers`). W przypadku Javy pozostały
proces `jdtls` z poprzedniego uruchomienia może trzymać blokadę obszaru
roboczego; zniknięcie paska ładowania oznacza, że uzgadnianie się zakończyło.
Serwer, który się uruchamia, ale potem jego żądania kończą się niepowodzeniem,
jest ogłaszany na pasku stanu (`lemminx-maven: internal error on hover — see the
log`), zatrzymywany po trzech kolejnych niepowodzeniach i pokazywany jako
ostrzeżenie w Doctor, z przyciskiem **Zainstaluj…** dla serwera instalowanego
przez Editorę; serwer Maven `pom.xml`, którego folderowi brakuje plików jar,
jest zgłaszany jako *niekompletny* w Ustawienia → LSP i w Doctor, a jego
**Zainstaluj…** go naprawia.

Serwer, którego żądania dwa razy z rzędu przekraczają limit czasu, jest zgłaszany
raz, z nazwą: *Brak odpowiedzi: jego żądania przekraczają limit czasu. Uruchom
„Uruchom ponownie serwer…”, aby wystartował znowu.* Gdy znów odpowiada, pasek
stanu mówi *Odpowiada ponownie*. Przekroczenia limitu czasu nie liczą się, gdy
serwer jest zajęty: gdy jdtls nadal importuje projekt albo gdy serwer zgłasza
trwającą pracę. Nie liczą się też żądania wysłane, zanim serwer zakończył
uruchamianie.

**Formatuj dokument** mówi, dlaczego niczego nie zmienił. *Już sformatowano*
oznacza, że serwer odpowiedział bez zmian albo ze zmianami, które razem niczego
nie zmieniają (na przykład strona HTML, która już kończy się tak, jak wymaga jej
`insert_final_newline` z EditorConfig); nie zostaje żaden krok cofania. W
przeciwnym razie mówi *Formatowanie nie powiodło się: serwer języka nie
odpowiedział na czas*, *Formatowanie nie powiodło się: serwer języka zatrzymał
się przed odpowiedzią* lub *Formatowanie nie powiodło się:* z własnym błędem
serwera.

## Java pokazuje błędy przy każdym imporcie albo serwer nigdy się nie uruchamia

W folderze, któremu nie [zaufałeś](/docs/trusted-folders), serwery języka, które
do załadowania projektu uruchamiałyby jego budowanie, są wstrzymywane. jdtls dla
Javy uruchamia się bez budowania Maven lub Gradle, więc zależności projektu i
inne moduły nie są rozwiązywane; serwery Kotlin, Scala, Rust, Ruby, C# i Clojure
w ogóle się nie uruchamiają. Plik o tym informuje, z przyciskiem **Zaufaj
folderowi**. Zaufanie folderowi uruchamia serwer ponownie z budowaniem. Zobacz
[Serwery, które ładują budowanie projektu](/docs/lsp#servers-that-load-a-projects-build).

## JavaScript na stronie HTML niczego nie uzupełnia

Jeśli uzupełnianie po `document.` w `<script>` niczego nie oferuje i nie ma
pomocy do parametrów, serwer HTML nie może znaleźć bibliotek TypeScriptu (jego
dziennik mówi *Unable to load library*). Dzieje się tak z kopią
vscode-langservers-extracted zainstalowaną samodzielnie przez npm, na przykład
przez `npm install -g`. Pierwsza strona HTML otwarta w oknie mówi o tym na
banerze, podobnie jak wiersz HTML w Doctor: kliknij **Aktualizuj** w jednym z
nich albo **Zainstaluj…** na karcie HTML w Ustawienia → LSP, aby zainstalować
własną kopię Editory, i zostaw polecenie HTML puste, aby była używana. Zobacz
[Instalacja](/docs/html-language-server#installing-it).

## Serwery języka uruchamiają niewłaściwy Node.js

Node.js wybrany na karcie **Node.js** w **Ustawienia → Narzędzia budowania**
uruchamia każdy serwer języka zainstalowany przez npm, nie tylko serwer
TypeScript: serwery HTML, CSS, JSON, YAML i Bash, Pyright i pozostałe. Gdy
ustawienie jest puste, działają na `node` z `PATH`. Plik `.nvmrc` lub
`.node-version` projektu ich nie zmienia, więc stary Node.js przypięty dla
projektu nie może ich zepsuć; tylko serwer TypeScript podąża za plikiem wersji
projektu (z nvm), tak jak [Uruchamianie](/docs/javascript-typescript#running).
Wiersz serwera, który ostrzegałby o braku Node.js, nie ostrzega, gdy to
ustawienie wskazuje istniejący.

Instalacja używa npm znajdującego się obok tego Node.js, jeśli istnieje, więc
serwery instalowane przez npm instalują się nawet wtedy, gdy w `PATH` nic nie ma.
Serwer zainstalowany przez `npm install -g` do tego Node.js (Bash, YAML, Pyright
i inne serwery npm) jest znajdowany w swoim folderze, nawet gdy ten folder nie
jest w `PATH`: Ustawienia, Doctor i sprawdzanie instalacji na banerze szukają tam
po `PATH`. Jeśli npm jest skonfigurowany tak, by umieszczać pakiety globalne
gdzie indziej, instalacja kończy się niepowodzeniem i mówi, dokąd trafiły:
*npm go zainstalował, ale Editora nie znajduje yaml-language-server — npm
umieścił go w …/bin. Dodaj ten folder do PATH lub wybierz tamtejszy Node.js w
Ustawienia → Narzędzia budowania → Node.js, a potem spróbuj ponownie*.

Wiersz **Wymagania instalatora** w Doctor także uwzględnia ten Node.js i npm
obok niego, więc komputer bez `node` ani `npm` w `PATH` nie jest zgłaszany jako
pozbawiony ich; są one wymienione jako *npm, node (z Ustawienia → Narzędzia
budowania → Node.js)*.

## Funkcje TypeScript są wyłączone lub pokazują fałszywe błędy

JavaScript i TypeScript wymagają TypeScriptu z `tsserver`, a Editora instaluje
własny: **Zainstaluj…** na karcie TypeScript / JavaScript w **Ustawienia → LSP**
umieszcza typescript-language-server 5.3.0 i TypeScript 5.9.3 w folderze
konfiguracji Editory, a nie w Twoim globalnym folderze npm. Nie instaluj
globalnie nowszego TypeScriptu, aby naprawić serwer:

- **TypeScript 6** pomija `@types/node` i inne zainstalowane pakiety `@types`,
  chyba że wymienia je tsconfig. Kod Node.js pokazuje wtedy fałszywe błędy, takie
  jak *Cannot find name 'process'*, a JavaScript w podpowiedziach pokazuje API
  Node jako `any`. Wiersz TypeScript / JavaScript w Doctor i wiersz
  **TypeScript** na karcie ostrzegają: *TypeScript 6.0.3: pomija pakiety
  @types*.
- **TypeScript 7** nie ma `tsserver`, więc serwer nie może się uruchomić. Pasek
  stanu mówi *Funkcje JavaScript i TypeScript są wyłączone: TypeScript 7.0.2 nie
  ma tsserver*, a wiersz w Doctor także ostrzega.

W obu przypadkach kliknij **Aktualizuj…** w wierszu Doctor lub **Zainstaluj…**
na karcie. Własny TypeScript Editory jest wtedy używany nawet przez serwer
zainstalowany przez Ciebie, z wyjątkiem zaufanego folderu, który ma własny. To,
który TypeScript działa i w jakiej kolejności jest wybierany, opisuje sekcja
[TypeScript i JavaScript](/docs/javascript-typescript#language-server).

Gdy pasek stanu mówi, że *jedyny TypeScript tutaj należy do tego folderu, a
folder nie jest zaufany*, zaufaj folderowi przez *Projekt: Zaufaj ustawieniom
tego projektu* (`lsp.trustProjectSettings`) albo zainstaluj własny TypeScript
Editory.

## Zbyt wiele otwartych plików w dużym projekcie JavaScript

W dużym projekcie JavaScript lub TypeScript serwer TypeScript może wyczerpać
obserwatory plików: obserwuje każdy folder `node_modules`, który czyta. W
systemie Linux objawia się to jako *too many open files* albo osiągnięcie limitu
obserwatorów plików, a zmiany na dysku mogą przestać docierać do serwera.
Editora nie może przekazać opcji obserwowania do `tsserver`, więc ustaw je w
projekcie. Dodaj to do `tsconfig.json` (lub `jsconfig.json`):

```json
"watchOptions": {
  "excludeDirectories": ["**/node_modules"]
}
```

Albo podnieś limit systemowy, na przykład przez
`sudo sysctl fs.inotify.max_user_watches=524288`, i umieść
`fs.inotify.max_user_watches=524288` w pliku w `/etc/sysctl.d/`, aby go
zachować. Następnie uruchom **LSP: Uruchom ponownie serwery języka**.

## Importy Pythona są pokazywane jako błędy

`Import "requests" could not be resolved` dla zainstalowanego pakietu oznacza,
że Pyright patrzy na innego Pythona niż ten, w którym jest pakiet.

- Spójrz na element interpretera na pasku stanu, na przykład
  `Python 3.13.5 (PATH)`. `(PATH)` oznacza, że nie znaleziono środowiska
  projektu.
- Kliknij go albo uruchom **Python: Wybierz interpreter**
  (`python.selectInterpreter`) i wybierz środowisko projektu lub przez
  **Przeglądaj…** wskaż `python` środowiska. Serwer od razu uwzględnia zmianę.
  Pasek stanu pokazuje interpreter, z którym analizuje Pyright.
- `.venv` utworzony po otwarciu projektu i pakiety dodane przez `pip install`
  docierają do Pyright w ciągu kilku sekund. Nie trzeba uruchamiać serwera
  ponownie.
- Folder z własnym `pyproject.toml`, `setup.py`, `setup.cfg` lub
  `pyrightconfig.json` dostaje własny Pyright, który używa `.venv` tego folderu.
  Członek obszaru roboczego uv używa `.venv` swojego obszaru roboczego, z
  otwartym projektem lub bez niego.
- Środowisko nazwane inaczej niż `.venv`, `venv`, `env` lub `.env` albo
  znajdujące się poza projektem nie jest znajdowane samo: wybierz je raz, a
  projekt je zapamięta.
- Sekcja `pyrightconfig.json` lub `[tool.pyright]`, która ustawia `venv`, ma
  wewnątrz Pyright pierwszeństwo przed wyborem.
- Wiersz **Interpreter Python** w Doctor pokazuje ten sam interpreter, jego
  wersję i powód wyboru. Jego **Ustawienia…** otwiera kartę Python w
  **Ustawienia → LSP**, gdzie ustawia się interpreter zapasowy.

Zobacz [interpreter Python](/docs/python#the-python-interpreter).

## Formatuj dokument w Pythonie niczego nie zmienia

Formatuj dokument w pliku Python uruchamia Ruff lub Black, najpierw ze
środowiska projektu, a potem z Twojego `PATH`. Gdy pozostawia tekst bez zmian,
pasek stanu mówi dlaczego:

- **Nie znaleziono formatera Python**: zainstaluj `ruff` lub `black` w
  środowisku projektu albo w `PATH`.
- **nic nie wypisał, więc tekst pozostawiono bez zmian**: formater pominął plik,
  zwykle dlatego, że pasuje on do ustawienia `force-exclude` Black lub Ruff.
- **wynik jest większy niż 10 MB**: wynik został ucięty, więc nie jest
  stosowany.
- **Poszerz bufor, aby go sformatować**: bufor jest zawężony.
- **Ruff i Black nie potrafią jeszcze formatować pliku na innym komputerze**:
  plik jest na zdalnym hoście, w WSL lub w kontenerze. Serwer języka Python,
  który formatuje, nadal go sformatuje.

Plik tylko do odczytu także nie jest formatowany, a pasek stanu o tym informuje.

## Narzędzia projektu nie działają w jego kontenerze

Narzędzia projektu [działają w kontenerze](/docs/remote#tools-in-a-container)
tylko wtedy, gdy spełnione są wszystkie te warunki:

- **Uruchamiaj polecenia na zdalnym hoście** jest włączone w Ustawienia →
  Zdalne.
- Kontener działa, a jedno z jego montowań bind obejmuje folder projektu.
  Kontener deweloperski jest znajdowany tylko wtedy, gdy sam folder projektu ma
  folder `.devcontainer` lub plik `.devcontainer.json`.
- Zezwoliłeś na ten kontener. **Nie teraz** obowiązuje do ponownego
  uruchomienia Editory, podobnie jak powrót przez *Kontenery: Uruchamiaj
  narzędzia tego projektu tutaj*. Wybranie kontenera przez *Kontenery:
  Uruchamiaj narzędzia tego projektu w kontenerze…* od razu na niego zezwala.

Editora szuka kontenera deweloperskiego przy otwieraniu projektu oraz gdy jego
okno wraca na wierzch, najwyżej co 30 sekund, więc kontener uruchomiony w
międzyczasie zostanie wykryty po powrocie do okna. Jeśli okno wyboru mówi, że
żadne kontenery nie działają, sprawdź, czy **Silnik kontenerów** w Ustawienia →
Zdalne wskazuje silnik, którego używasz (`docker` lub `podman`), i czy wyświetla
on Twój kontener w terminalu.

Sesja debugowania, która nie może dotrzeć do swojego portu w kontenerze lub
dystrybucji WSL, wymaga w nich `nc`, `bash` lub `python3`; zobacz
[Porty i debugery](/docs/remote#ports-and-debuggers).

## Projekt WSL nie widzi zmian z zewnątrz

Windows nie może obserwować folderu w udziale `\\wsl.localhost`. Editora
obserwuje projekt WSL z wnętrza dystrybucji, ale tylko wtedy, gdy
[narzędzia projektu tam działają](/docs/remote#tools-in-wsl-windows). Zezwól na
dystrybucję, gdy zostaniesz zapytany, i zainstaluj w niej `inotify-tools`, aby
zmiany pojawiały się od razu, a nie w ciągu kilku sekund. Zobacz
[Zmiany z zewnątrz w WSL](/docs/remote#outside-changes-in-wsl).

## Skrypty powłoki nie pokazują problemów lub nie są formatowane

Serwer języka Bash potrzebuje dwóch programów pomocniczych: **ShellCheck** do
diagnostyki i **shfmt** do Formatuj dokument. Bez nich skrypt wygląda na czysty,
a Formatuj dokument niczego nie zmienia. Mówi o tym baner nad skryptem, z
przyciskiem **Zainstaluj**, a karta **Bash / Shell** w **Ustawienia → LSP** i
Doctor pokazują, czy każdy z nich został znaleziony. Zainstaluj je przyciskami
Zainstaluj… w tych miejscach albo przez **Instalacja: ShellCheck i shfmt**
(`install.shellTools`) w palecie. Jeśli na karcie Bash / Shell wyłączyłeś
**Sprawdzaj za pomocą ShellCheck** lub **Formatuj za pomocą shfmt**, włącz je z
powrotem. Zobacz [ShellCheck i shfmt](/docs/shell#shellcheck-and-shfmt).

Jeśli ShellCheck działa, ale ignoruje `.shellcheckrc`, plik jest
prawdopodobnie w podfolderze projektu; ShellCheck czyta go tylko z folderu
projektu lub wyżej. Zobacz
[Gdzie ShellCheck znajduje .shellcheckrc](/docs/shell#where-shellcheck-finds-shellcheckrc).

Skrypt, któremu zdają się brakować problemów ShellCheck, podczas gdy inne je
pokazują, może być skryptem zsh: ShellCheck nie potrafi sprawdzać zsh, a licznik
problemów mówi **Nie sprawdzono**. `PKGBUILD` celowo nie pokazuje SC2034 ani
SC2154.

Własne ostrzeżenia serwera, takie jak nieznaleziony program pomocniczy, są w
Dzienniku aplikacji (niżej).

## Debugowanie Javy nie uruchamia się lub nie stosuje zmian

Gdy wiersz stanu okna Debugowanie brzmi *Nie uruchomiono: import nie powiódł
się*, serwer języka Java nie mógł zaimportować projektu Maven lub Gradle, więc
nic nie zostało zbudowane ani uruchomione. Konsola debugowania wyświetla błędy
importu. Popraw plik budowania i debuguj ponownie. Gdy błędy wskazują wersję
Javy, wybierz inny **Domyślny JDK** w **Ustawienia → Narzędzia budowania**.

*Nie uruchomiono: budowanie nie powiodło się* oznacza, że projekt ma błędy
kompilacji; konsola debugowania je wyświetla, z linkiem do każdego wiersza.

Gdy zapis podczas sesji mówi *Nie zastosowano zmian kodu: program działa na
Javie N, ale kod zbudowano dla Javy M*, program działa na innym JDK niż ten, dla
którego buduje serwer języka. Wybierz JDK programu jako **Domyślny JDK** albo
uruchom sesję debugowania ponownie. Na stronie
[Narzędzia budowania](/docs/build-tools) opisano, na którym JDK działa program.

## Wtyczka nic nie robi lub uniemożliwia uruchomienie Editory

Wiersz wtyczki w **Ustawienia → Wtyczki** mówi, dlaczego nie załadowała się lub
nie uruchomiła, a [`--disable-plugins`](/docs/cli#flags) uruchamia Editorę bez
żadnej wtyczki. Zobacz
[Wtyczki: Rozwiązywanie problemów](/docs/plugins#troubleshooting).

## Wyświetlanie błędów w spakowanej kompilacji

Spakowana aplikacja nie ma widocznej konsoli. Editora przechwytuje swoje
logowanie i nieobsłużone wyjątki do **Dziennika aplikacji**. To własny dziennik
Editory, a nie wyjście debugowanego programu, które jest w konsoli debugowania.

- Otwórz go przez **Ustawienia → Zaawansowane → Pokaż dziennik aplikacji…** lub
  **Widok: Dziennik aplikacji** (`view.debugLog`).
- Jest też kopiowany do `editora-session.log` w folderze konfiguracji, więc
  przetrwa awarię na potrzeby zgłoszenia błędu. Poprzednia sesja zachowuje swój
  plik jako `editora-session.prev.log`, więc ponowne otwarcie Editory po awarii
  nie usuwa dziennika, który ją zarejestrował. Żaden z tych plików nie trafia do
  eksportu konfiguracji.

**Dziennik komunikatów** (kliknij komunikat na pasku stanu lub użyj
`view.messageLog`) przechowuje historię sesji przejściowych komunikatów paska
stanu. Menu kontekstowe komunikatu ma **Kopiuj** (*Dziennik komunikatów:
Kopiuj*, `messageLog.copySelected`); kopiuje także Ctrl+C (⌘C) albo skrót
kopiowania Twojej mapy klawiszy (`M-w` w Emacs). Esc albo skrót anulowania
Twojej mapy klawiszy (`C-g` w Emacs) go zamyka. *Dziennik komunikatów:
Wyczyść* go opróżnia.

## Zgłaszanie problemu

**Pomoc → Zgłoś problem…** (`help.reportProblem`, także przycisk w oknie
Dziennika aplikacji) przygotowuje zgłoszenie błędu z Dziennika aplikacji tej i
poprzedniej sesji. Wymienia też wersję Editory, Javę, na której działa, Twój
system operacyjny i Twoje wtyczki, a kończy ten blok jednym wierszem
*Settings:*, który opisuje konfigurację Editory: motyw, język, mapę klawiszy,
powiększenie interfejsu, rozmiar czcionki, widoczne paski i włączone funkcje
(serwery języka, debugowanie, Git, wtyczki, AI i tak dalej). Ten wiersz nie
zawiera żadnej ścieżki, adresu ani klucza. Zanim to zobaczysz, Editora zastępuje
to, co wygląda na prywatne: ścieżki w Twoim folderze domowym, Twoją nazwę
użytkownika, adresy e-mail, dane logowania w adresach URL, nagłówki
uwierzytelniania i wartości wyglądające jak tokeny. Okno podaje, ile elementów
zastąpiono.

Raport jest pokazywany i możesz go edytować, zanim cokolwiek opuści Twój
komputer. Editora sama niczego nie wysyła:

- **Otwórz zgłoszenie na GitHubie** kopiuje raport i otwiera w przeglądarce nowe
  zgłoszenie z jego treścią. Raport zbyt długi na link zostaje zamiast tego w
  schowku, abyś wkleił go w pole *Problem report* zgłoszenia. Opisz, co się
  stało, a potem sam wyślij zgłoszenie.
- **Kopiuj** i **Zapisz…** służą do każdego innego sposobu wysłania.

Zgłoszenie jest publiczne, więc najpierw przeczytaj raport i usuń wszystko,
czym wolisz się nie dzielić.

Gdy Editora się nie uruchamia, użyj zamiast tego `editora --report` (zobacz
[flagi wiersza poleceń](/docs/cli#flags)). Zapisuje ten sam raport w bieżącym
folderze, wypisuje jego ścieżkę i link do nowego zgłoszenia oraz otwiera oba.
Jego wiersz *Settings:* pochodzi z pliku ustawień i informuje, gdy tego pliku
nie da się odczytać.

## Po awarii lub przerwanym zapisie

- **Niezapisane zmiany.** Jeśli Editora nie zamknęła się normalnie (awaria,
  zabicie procesu, wylogowanie, zanik zasilania), następne uruchomienie otwiera
  **Odzyskaj niezapisane zmiany** z tekstem każdej karty, która miała
  niezapisane zmiany. Zobacz
  [odzyskiwanie po awarii](/docs/undo-history#crash-recovery). Listę możesz
  otworzyć ponownie w dowolnej chwili przez `file.recoverUnsavedEdits`.
- **Zapis, który się nie zakończył.** Niektóre pliki są nadpisywane w miejscu,
  a nie zastępowane. W tym czasie ich poprzednia zawartość jest przechowywana w
  `save-backups/` w folderze konfiguracji. Jeśli Editora zatrzyma się w połowie,
  następne uruchomienie pokaże okno **Niedokończony zapis**, które wskazuje kopię
  zapasową i oferuje **Przywróć poprzednią zawartość**, **Zachowaj bieżący
  plik** lub **Zdecyduj później**. Zachowaj bieżący plik usuwa kopię zapasową.
  Gdy samego pliku już nie ma, kopia zapasowa jest jedyną pozostałą kopią, a ten
  przycisk brzmi **Usuń kopię zapasową**.
- **Zapis jako administrator.** Przed nadpisaniem plik jest kopiowany obok
  siebie (`<name>.editora-backup`) i przywracany, jeśli zapis się nie powiedzie.
  Jeśli nie da się go też przywrócić, pasek stanu wskazuje kopię zapasową, a
  następny zapis tego pliku jako administrator jest odrzucany, dopóki jej nie
  przywrócisz lub nie usuniesz.
- **Refaktoryzacja, która przenosi lub usuwa pliki.** Jeśli Editora zostanie
  przerwana w jej trakcie, ponowne otwarcie projektu pokaże okno **Przerwana
  refaktoryzacja**, które wymienia odsunięte pliki i proponuje ich przywrócenie.
- **Uszkodzony plik konfiguracji.** Plik konfiguracji, który przy uruchamianiu
  jest pusty lub nieczytelny, jest kopiowany do `<name>.corrupt.bak` i zgłaszany
  na pasku stanu, zamiast być po cichu resetowany. Zobacz
  [Konfiguracja](/docs/configuration#safety-copies).

## Dwa edytory pokazują różne ustawienia

Dwa procesy Editory na tym samym folderze konfiguracji (drugi uruchomiony z
`--new-instance`) nie nadpisują nawzajem swoich danych, ale każdy odczytuje
zmiany drugiego dopiero przy uruchomieniu. Uruchom ponownie ten, który wygląda
na nieaktualny. Zobacz
[Konfiguracja](/docs/configuration#two-editors-on-one-config-folder).

## Synchronizacja ustawień pokazuje „Synchronizacja ⚠”

Ten segment paska stanu oznacza, że ostatnia automatyczna synchronizacja się nie
powiodła; kliknij go, aby otworzyć **Ustawienia → Synchronizacja**, gdzie wiersz
Stan podaje przyczynę. Automatyczne synchronizacje nigdy nie pytają o dane
logowania, więc repozytorium wymagające hasła lub hasła SSH zawodzi, dopóki nie
dostarczy go menedżer poświadczeń lub agent SSH. Uruchom **Synchronizacja
ustawień: Synchronizuj teraz** (`sync.now`), aby spróbować z menedżerem
poświadczeń. Zobacz
[Synchronizacja ustawień](/docs/settings-sync#credentials-and-failures).

## Plik pokazuje niewłaściwe znaki

Editora czyta plik jako UTF-8, chyba że znacznik kolejności bajtów lub reguła
`charset` w `.editorconfig` mówi inaczej. Plik w innym kodowaniu nadal otwiera
się bez utraty bajtów, ale jego tekst z akcentami lub w alfabecie innym niż
łaciński może wyglądać na zniekształcony, a kodowanie na pasku stanu jest
rysowane kolorem ostrzeżenia. Kliknij je i wybierz **Otwórz ponownie z
kodowaniem…** z prawdziwym kodowaniem pliku (Shift_JIS, windows-1251, GBK i tak
dalej). Editora zapamiętuje ten wybór dla tego pliku. Zobacz
[Kodowanie plików](/docs/workspace#file-encodings).

## Wydajność

Editora stara się pozostać responsywna przy dużych plikach. Rezygnuje z
kosztownych funkcji w pliku powyżej tych rozmiarów i o tym informuje:

| Plik z | Otwiera się |
| --- | --- |
| 50 000 wierszy lub więcej | Ze wszystkim oprócz serwera języka, chyba że dany język zachowuje go dłużej (zobacz [Serwery języka](/docs/lsp)); **Ustawienia → Edytor → Wydajność** ustawia tę liczbę wierszy |
| 200 000 wierszy lub więcej albo 16 MB lub więcej | W trybie dużego pliku i [trybie podglądu](/docs/editing#read-only-and-view-mode), bez podświetlania, zwijania, Struktury, sprawdzania pisowni, minimapy, cofania i serwera języka; wiersz stanu wymienia, co jest wyłączone, a okno Struktura mówi, dlaczego jest puste |
| Wiersz z milionem lub więcej znaków albo zminifikowany kod | W [trybie podglądu](/docs/editing#read-only-and-view-mode), z podaniem przyczyny |
| Około 50 MB lub więcej | Tylko do odczytu, z ograniczonym wczytywaniem |
| Więcej niż pozostała pamięć (zwykle drugi lub trzeci bardzo duży plik) | Tylko do odczytu, jako wycinek jego pierwszej części; zamknij inne duże karty i otwórz go ponownie, aby go edytować |

Plik w trybie podglądu z jednego z tych powodów edytuje się po kliknięciu **Włącz
edycję**; pasek stanu mówi wtedy **Edytowalny, bez cofania**, dopóki cofanie
jest wyłączone.

Wewnątrz pliku:

| Co | Skutek |
| --- | --- |
| Wiersz dłuższy niż 20 000 znaków | Bez podświetlania składni; reszta pliku jest podświetlana |
| Wiersz z 2000 lub więcej znaków i ponad 400 tokenami albo taki, którego kolorowanie trwa zbyt długo | Pokazywany bez kolorów |
| Wiersz z 10 000 znaków albo długi ciąg bez spacji (zminifikowany kod, osadzony obraz) | Plik otwiera się bez zawijania, nawet gdy [zawijanie wierszy](/docs/editing#word-wrap) jest włączone; *Widok: Przełącz zawijanie wierszy* i tak go zawija |
| Znajdź w bardzo dużym pliku | Szuka w tle i przechowuje najwyżej 100 000 dopasowań wokół bieżącego, więc licznik może pokazywać „N z 100 000+”; Dalej, Wstecz, Zamień i Zamień wszystko nadal docierają do każdego dopasowania |

Jeśli edycja lub przewijanie są ociężałe:

- Sprawdź, czy serwer języka jest zajęty (pasek ładowania LSP).
- Spróbuj **Trybu uproszczonego interfejsu** (`view.toggleSimpleMode`), który
  usuwa margines, minimapę i cięższe funkcje.
- Natywne kompilacje ustawiają zachowawcze opcje sterty i GC oraz zawierają
  pamięć podręczną klas AOT dla szybszego uruchamiania; brak tej pamięci
  podręcznej oznacza po prostu zwykłe uruchomienie.

### Całe okno działa z opóźnieniem (menu, przewijanie, pisanie)

[Aktywność](/docs/activity) pokazuje, na co idzie czas: **Opóźnienie wątku
interfejsu**, własne CPU Editory oraz to, czy zajęty jest serwer języka,
budowanie czy wtyczka.

Jeśli wszystko wydaje się wolne, a nie jeden plik, Editora może rysować na CPU.
Najpierw prosi JavaFX o GPU; gdy to się nie udaje, JavaFX przechodzi na
renderowanie programowe. Editora mówi wtedy o tym raz na pasku stanu, wiersz
**Renderowanie grafiki** w [Doctor](#doctor) pokazuje **programowe (CPU)**, a
menu otwierają się bez cienia, którego przerysowywanie na CPU jest kosztowne.

W systemie Linux typową przyczyną jest sterownik graficzny zaktualizowany bez
ponownego uruchomienia: biblioteki sterownika nie pasują już do nadal
załadowanego modułu jądra i OpenGL nie może wystartować. `nvidia-smi` zgłasza
wtedy `Driver/library version mismatch`. Uruchom komputer ponownie. Przyczyną
może być też zdalny ekran X (`ssh -X`), maszyna wirtualna bez akceleracji 3D lub
brak sterownika. Aby zobaczyć powód podawany przez sam JavaFX, uruchom Editorę z
terminala z `-Dprism.verbose=true` w opcjach Javy.

## Resetowanie lub izolowanie konfiguracji

- **Przywróć domyślne** w **Ustawienia → Zaawansowane** resetuje każdą
  preferencję, łącznie z wyborem mapy klawiszy, która wraca do Emacs.
  Powiększenie tekstu jest zachowywane, a zmienione przypisania klawiszy
  pozostają zapisane w mapie klawiszy, w której je wprowadzono, więc znów
  obowiązują po powrocie do niej.
  Poprzednie preferencje są najpierw zapisywane jako
  `settings.json.before-reset-<date>.bak` w folderze konfiguracji, a pasek stanu
  podaje nazwę pliku; skopiuj go z powrotem na `settings.json`, gdy Editora jest
  zamknięta, aby cofnąć reset.
- **Eksportuj konfigurację…** pakuje aktywny folder konfiguracji do archiwum zip
  jako kopię zapasową lub do zgłoszenia błędu.
- Uruchom z `--dev` lub `--config-dir <path>`, aby użyć osobnej konfiguracji bez
  naruszania codziennej. Zobacz [Konfiguracja](/docs/configuration) oraz
  [opis wiersza poleceń](/docs/cli).
