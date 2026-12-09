---
title: "Shell & Bash"
description: "Serwer języka Bash, ShellCheck i shfmt, uruchamianie skryptów powłoki oraz debugowanie Bash."
source: b5d240838eca
---

Skrypty powłoki dostają analizę kodu od `bash-language-server` z ShellCheck i shfmt, uruchamiają się z marginesu, a skrypty Bash są debugowane za pomocą bashdb. To, co wspólne dla wszystkich języków, opisują strony [serwerów języka](/docs/lsp), [uruchamiania](/docs/run-debug) i [debugowania](/docs/debugging).

## Serwer języka

Skrypty powłoki używają **bash-language-server** (`bash-language-server start`).
Obsługuje pliki `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command` i `.bats`,
pliki konfiguracyjne powłoki, takie jak `.bashrc` i `.profile`, pliki, których shebang
wskazuje powłokę, oraz każdy plik z wierszem `# shellcheck shell=bash` (lub `sh`, `dash`,
`ksh`) blisko początku, na przykład wczytywany przez source plik `.inc`. `PKGBUILD` też jest
skryptem powłoki; jego `pkgname`, `pkgver` i inne zmienne makepkg nie są
zgłaszane jako nieużywane (SC2034) ani nieustawione (SC2154).

Gdy serwery języka są wyłączone (Ustawienia → LSP), pierwszy skrypt powłoki otwarty w oknie
pyta **Włączyć inteligencję kodu skryptów powłoki?** z przyciskami **Włącz** i
**Nie teraz**, raz na okno, tak jak [propozycja dla Pythona](/docs/python#language-server).

Pliki startowe zsh (`.zshrc`, `.zshenv`, `.zprofile`, `.zlogin`, `.zlogout`)
nie są otwierane na serwerze Bash. ShellCheck nie ma trybu zsh i zgłaszałby
błędy w poprawnym zsh, więc te pliki dostają podświetlanie i zwijanie, ale bez
serwera języka. Skrypt zsh (plik `.zsh`, shebang zsh lub wiersz
`# shellcheck shell=zsh`) zostaje na serwerze dla uzupełniania, podpowiedzi i
symboli, ale nic go nie sprawdza: błąd ShellCheck „only supports sh/bash” jest
ukryty, a licznik problemów pokazuje **Nie sprawdzono: ShellCheck nie ma trybu
zsh**.

Skrypty spoza jakiegokolwiek repozytorium Git (w `~/bin`, `/etc` lub luźnym folderze)
dzielą jeden serwer Bash na okno, który nie czyta w tle innych
skryptów.

### Instalowanie serwera Bash

**Zainstaluj** na banerze, w Ustawienia → LSP lub w Doctor instaluje
bash-language-server **5.8.1** za pomocą npm, wersję, z którą testowana jest Editora,
razem z ShellCheck i shfmt, gdy ich brakuje. Wymaga **Node.js
20 lub nowszego**; przy starszym Node.js instalacja się zatrzymuje i podaje, którą wersję
znalazła. Wiersz **Bash / Shell** w Doctor pokazuje zainstalowaną wersję i ostrzega,
z przyciskiem **Aktualizuj**, gdy jest starsza niż 5.7. Polecenie Bash ustawione w Ustawieniach,
którego nie znaleziono, dostaje baner, który otwiera Ustawienia zamiast instalować.

bash-language-server to program Node.js. Gdy Editora startuje tam, gdzie `node`
nie ma w `PATH` (z programu uruchamiającego pulpitu, bez konfiguracji nvm), serwer
nie może się uruchomić: Doctor podaje, że serwer potrzebuje Node.js, a jego przycisk **Uruchom ponownie serwery
języka** próbuje ponownie, gdy to zostanie naprawione.

### ShellCheck i shfmt

Serwer Bash znajduje problemy za pomocą **ShellCheck** i formatuje za pomocą **shfmt**.
Bez ShellCheck skrypt nie dostaje diagnostyki; bez shfmt **Formatuj
dokument** niczego nie zmienia. Editora pokazuje, czy każdy z nich jest dostępny:

- Karta **Bash / Shell** w **Ustawienia → LSP** ma dla każdego pole polecenia i
  wiersz Wykryto, na przykład *ShellCheck: znaleziono (/usr/bin/shellcheck)*
  lub *shfmt: nie znaleziono*.
- [Doctor](/docs/doctor) ma wiersze **ShellCheck** i **shfmt**
  pod serwerem Bash / Shell.
- Otwarcie skryptu, gdy serwer jest zainstalowany, ale ShellCheck lub shfmt nie,
  pokazuje baner, który mówi, co jest tracone (*ShellCheck i shfmt nie są
  zainstalowane — skrypty powłoki nie mają problemów ani formatowania*), z przyciskami **Zainstaluj**
  i **Nie teraz**. Nie teraz obowiązuje dla okna. Formatuj dokument bez shfmt
  informuje, że nie znaleziono shfmt.

Aby je zainstalować, użyj przycisku **Zainstaluj…** obok dowolnego z wierszy w Ustawieniach,
przycisku Zainstaluj… w Doctor lub **Instalacja: ShellCheck i shfmt**
(`install.shellTools`) w palecie, które instaluje to, czego brakuje.
Editora pobiera oficjalne wydanie dla Twojego systemu (ShellCheck 0.11.0 i
shfmt 3.14.1, dla Linuksa x64 i arm64, macOS Intel i Apple silicon oraz
Windows x64). Sprawdza każdy pobrany plik względem skrótu SHA-256 wbudowanego w
Editorę i odrzuca taki, który się nie zgadza, więc nic nie jest instalowane ze
zmienionego lub uszkodzonego pliku. Programy trafiają do `plugins/tools` w Twoim folderze
konfiguracji.

Pola **Polecenie ShellCheck** i **Polecenie shfmt** na karcie Bash wybierają,
którą kopię uruchamia serwer. Puste używają kopii zainstalowanej przez Editorę,
a w przeciwnym razie programu o tej nazwie z Twojego `PATH`. Wpisana przez Ciebie ścieżka zawsze wygrywa.
Na [zdalnym hoście](/docs/lsp#language-servers-on-a-remote-host), w kontenerze i w
WSL ShellCheck i shfmt to te, które znajduje `PATH` tamtej strony.

![shelf.sh z podkreślonymi wynikami ShellCheck i okno Problemy z trzema z nich wraz z kodami: item appears unused (SC2034), missing_variable is referenced but not assigned (SC2154) i Double quote to prevent globbing and word splitting (SC2086)](/screenshots/docs/shell-shellcheck.png "Wyniki ShellCheck z serwera Bash, podkreślone w skrypcie i wyświetlone w Problemach.")

### Opcje serwera Bash

Karta Bash / Shell zawiera też własne ustawienia serwera:

| Ustawienie | Co robi |
| --- | --- |
| Sprawdzaj za pomocą ShellCheck | Domyślnie włączone. Wyłączone: skrypty nie dostają problemów ShellCheck, a Editora przestaje mówić, że brakuje ShellCheck; uzupełnianie, podpowiedzi i nawigacja nadal działają |
| Formatuj za pomocą shfmt | Domyślnie włączone. Wyłączone: Formatuj dokument zostawia skrypty bez zmian, a Editora przestaje mówić, że brakuje shfmt |
| Argumenty ShellCheck | Dodawane do każdego uruchomienia ShellCheck, na przykład `--severity=warning`, aby ukryć uwagi i wskazówki stylu, lub `--exclude=SC2034`. Argument zawierający spacje ujmij w cudzysłów. Pliki wczytywane przez source są już uwzględniane, więc `-x` nie jest potrzebne |
| Wyjaśniaj wiersze source, za którymi serwer nie może podążyć | Domyślnie włączone. Wiersz `source`, którego ścieżka jest obliczana, na przykład `source "$(dirname "$0")/lib.sh"` lub `source "${BASH_SOURCE%/*}/lib.sh"`, dostaje wskazówkę. Dodaj nad nim `# shellcheck source=lib.sh`, a Przejdź do definicji, podpowiedzi i uzupełnianie dotrą do tego pliku |
| Dialekt shfmt | Składnia powłoki, którą czyta Formatuj dokument: Automatycznie (z shebang), Bash, POSIX sh, mksh lub Bats |
| Wcinaj gałęzie case, Umieszczaj && i \|\| na początku wiersza, Umieszczaj klamrę otwierającą funkcji w osobnym wierszu, Spacja po przekierowaniach, Upraszczaj kod podczas formatowania, Zachowaj wyrównanie kolumn | Przełączniki stylu shfmt, wszystkie domyślnie wyłączone |
| Ignoruj opcje shfmt z .editorconfig | Jeśli `.editorconfig` ustawia **jakąkolwiek** właściwość shfmt (taką jak `switch_case_indent`), wszystkie powyższe opcje, łącznie z dialektem, są ignorowane dla tego pliku, chyba że to jest włączone |
| Skrypty czytane w tle | Ile skryptów obszaru roboczego serwer czyta na potrzeby Przejdź do symbolu i uzupełniania między plikami (domyślnie 500; 0 to wyłącza) |
| Symbole ze wszystkich skryptów obszaru roboczego | Uzupełnia, znajduje i zmienia nazwy funkcji i zmiennych ze wszystkich skryptów, nie tylko z wczytywanych przez source |
| Serwer explainshell | Adres serwera [explainshell](https://github.com/idank/explainshell) dla pomocy w podpowiedzi o opcjach polecenia. Podpowiedź wysyła mu **cały wiersz poleceń** pod kursorem, łącznie z ewentualnym hasłem lub tokenem. Użyj `https://`; zwykły `http://` jest akceptowany tylko dla tego komputera (`localhost`). Podpowiedź, która czeka dłużej niż 5 sekund, poddaje się z komunikatem *explainshell nie odpowiedział*. Puste (domyślnie) to wyłącza |

Projekt może ustawić te same opcje dla każdego, kto go otworzy, obiektem `bashIde`
w swoim `.editora/settings.json` (zobacz
[Nadpisania dla projektu](/docs/lsp#per-project-overrides)). Używa on własnych nazw kluczy
serwera, tych samych, których używa rozszerzenie Bash IDE dla VS Code:

```json
{
  "bashIde": {
    "shellcheckArguments": ["--severity=warning"],
    "backgroundAnalysisMaxFiles": 2000,
    "globPattern": "**/*@(.sh|.bash|.inc)",
    "shfmt": { "caseIndent": true, "languageDialect": "bash" }
  }
}
```

Klucze to `shellcheckPath`, `shellcheckArguments` (łańcuch znaków lub lista),
`explainshellEndpoint`, `backgroundAnalysisMaxFiles`,
`includeAllWorkspaceSymbols`, `enableSourceErrorDiagnostics`, `globPattern`,
`logLevel`, `shellcheckExternalSources`, `backgroundAnalysisIgnore` oraz obiekt
`shfmt` z `path`, `languageDialect`, `simplifyCode`,
`binaryNextLine`, `caseIndent`, `funcNextLine`, `spaceRedirects`,
`keepPadding`, `ignoreEditorconfig` i `additionalArguments`.
`shellcheckExternalSources` i `backgroundAnalysisIgnore` wymagają
bash-language-server 5.7 lub nowszego. Klucz pominięty przez projekt zachowuje Twoje własne
ustawienie, a wartość złego typu jest ignorowana. `"shellcheckPath": ""` lub
`"shfmt": {"path": ""}` wyłącza to narzędzie dla projektu.

`bashIde` projektu dotyczy tylko skryptów w tym projekcie. Skrypt
z innego folderu otwarty w tym samym oknie zachowuje Twoje własne ustawienia. Ścieżka
ShellCheck, ścieżka shfmt, serwer explainshell i każdy klucz, którego Editora
nie zna, wskazują program do uruchomienia lub miejsce, do którego trafia Twój kod, więc
działają tylko w zaufanym folderze, podobnie jak polecenia serwerów projektu; pozostałe
klucze działają zawsze. Gdy projekt nadpisuje opcje, karta Bash / Shell
podaje które.

### Formatowanie, zmiana nazw i wyszukiwanie odwołań w skryptach

- **Formatuj dokument** podaje, dlaczego shfmt nie mógł sformatować skryptu, wraz z wierszem:
  *Nie można sformatować: wiersz 5: `for` statement must end with `done`*.
  Skrypt `#!/bin/sh`, który używa tablic lub `[[ ]]`, jest czytany jako POSIX sh, a
  komunikat sugeruje zmianę shebangu na bash lub ustawienie dialektu shfmt.
  Serwer nie potrafi formatować zaznaczenia, więc Formatuj zaznaczenie formatuje cały
  plik i o tym informuje.
- **Zmiana nazwy** działa na Twoich funkcjach i zmiennych, w plikach, które
  wczytują się nawzajem przez source. Na poleceniu takim jak `echo`, `cd` lub `ls` jest odrzucana:
  *echo jest poleceniem, a nie funkcją ani zmienną zdefiniowaną w twoich skryptach*.
  Nowa nazwa musi być poprawną nazwą powłoki; nazwa funkcji może też zawierać `-`,
  `.` i `:`.
- **Znajdź odwołania** na wywołaniu wyświetla każde wywołanie, łącznie z tym, na którym jesteś,
  i pomija definicję.
- **Szybkie poprawki** mówią, co robią: *Fix SC2006: Use $(...) notation instead of
  legacy backticks*. *Disable SC2086 for this command* dodaje
  wiersz `# shellcheck disable=SC2086` nad poleceniem (bash-language-server 5.8
  proponuje to też dla całego pliku); te wyłączenia są w grupie
  **Wyłącz**, po poprawkach.
- **Uzupełnianie** wyświetla najpierw słowa kluczowe i fragmenty kodu, potem funkcje i zmienne
  Twojego skryptu, a potem polecenia wbudowane i polecenia, każde z etykietą. Po `$`
  lub `${` proponuje tylko zmienne.
- Biblioteka wczytywana przez `source`, która zmienia się na dysku (`git pull`, inny edytor), jest
  czytana ponownie, więc Przejdź do definicji i uzupełnianie podążają za nią bez ponownego uruchamiania.

Pozycje w wierszu z emoji lub innymi znakami spoza podstawowej płaszczyzny
wielojęzycznej (Basic Multilingual Plane) są poprawne: Editora przelicza kolumny ShellCheck.

bash-language-server nie potrafi podążyć za `source` do folderu, którego ścieżka zawiera
spację lub inny znak wymagający zakodowania w URL (`My Scripts`,
`Proyectos 2026`). Przejdź do definicji między plikami, podpowiedzi i uzupełnianie nie
działają dla skryptów w takim miejscu; diagnostyka i wszystko w obrębie jednego pliku działa.

### Gdzie ShellCheck znajduje .shellcheckrc

ShellCheck szuka pliku `.shellcheckrc` w folderze głównym obszaru roboczego serwera (folderze
projektu lub repozytorium) i w folderach nad nim. Skrypty spoza jakiegokolwiek
repozytorium dzielą jeden serwer, którego korzeń jest w folderze konfiguracji Editory, więc
`.shellcheckrc` obok takiego skryptu nie jest czytany; użyj dyrektyw `# shellcheck`
w skrypcie lub `~/.shellcheckrc`. `.shellcheckrc` w podfolderze projektu nie jest
czytany, bo serwer przekazuje ShellCheck tekst skryptu, a nie jego
ścieżkę. Wspólne ustawienia umieść w głównym
`.shellcheckrc`, a dla wszystkiego, co dotyczy jednego folderu lub pliku, użyj `# shellcheck disable=SC2086` (lub innych
dyrektyw `# shellcheck`) w samym skrypcie.

## Uruchamianie

<a id="running-scripts"></a>Skrypt powłoki działa pod interpreterem wskazanym w jego **shebangu**, tak jak `./script`
w terminalu, z opcjami z shebangu:

| Pierwszy wiersz | Uruchamia |
| --- | --- |
| `#!/bin/bash -eu` | `/bin/bash -eu script` |
| `#!/usr/bin/env -S bash -e` | `bash -e script` |
| `#!/bin/sh` | `/bin/sh script` |
| `#!/usr/bin/env zsh` | `zsh script` |
| `#!/usr/bin/env python3` | `python3 script` |
| brak | `bash script` lub `zsh` dla pliku `.zsh` |

Formy z `env` są czytane tak, jak czyta je `env`: `env -u NAME` uruchamia skrypt
bez ustawionego `NAME`, a `env -C DIR` uruchamia go w tym folderze (Uruchom zgłasza
folder, który nie istnieje). `#!/bin/busybox sh` uruchamia powłokę busybox. Gdy
ścieżka interpretera w shebangu nie istnieje na tym komputerze, Uruchom używa zamiast niej
polecenia o tej nazwie z Twojego `PATH`.
[Konfiguracja uruchomienia](/docs/run-debug#run-configurations) może ustawić własny interpreter.

Uruchomienie powłoki dostaje `TERM=xterm-256color`, więc skrypty, które pytają `tput` o kolory,
dostają je. Gdy skrypt bash zadaje pytanie przez `read -p "Name: "`,
zachęta pojawia się w konsoli, choć bash wypisuje takie zachęty tylko w
terminalu; wpisz odpowiedź w polu wejściowym.

Jeśli skrypt ma końce wierszy Windows (CRLF) lub zaczyna się znacznikiem kolejności bajtów,
Uruchom najpierw ostrzega, bo bash zawodzi wtedy z błędami, które nigdy nie wspominają
przyczyny. **Przekonwertuj i uruchom** zapisuje plik z końcami wierszy LF (i w UTF-8
bez znacznika kolejności bajtów) i go uruchamia; **Uruchom mimo to** uruchamia go bez zmian. Gdy
`.editorconfig` wymaga CRLF dla pliku, proponowane jest tylko Uruchom mimo to.

W **Windows** `bash` i `sh` pochodzą z **Git Bash**: tego obok
`git.exe` w Twoim `PATH`, potem ze standardowej instalacji Git for Windows, a potem z dowolnego innego
`bash` w Twoim `PATH` (MSYS2, Cygwin). Program uruchamiający WSL w `System32` nigdy nie jest
używany, bo nie potrafi otworzyć ścieżki Windows. Wiersze wpisane w konsoli
docierają do skryptu z uniksowymi końcami wierszy.

Skrypt Bash też można debugować: zobacz [Debugowanie Bash](#debugging).
Skryptu innej powłoki, takiej jak zsh lub fish, nie można; użyj
[Uruchom ze śledzeniem](/docs/run-debug#run-with-trace), aby zobaczyć każdy wiersz w trakcie wykonywania.

## Debugowanie

Skrypt Bash jest debugowany za pomocą bashdb, przez Bash Debug (vscode-bash-debug),
adapter rozszerzenia Bash Debug dla VS Code. **Debugowanie: Start / Kontynuuj**
(`debug.start`: `C-c C-d d` w mapie klawiszy Emacs, F5 w mapach klawiszy VS Code, CUA i
Sublime Text, Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) lub **Debuguj plik** uruchamia skrypt pod bashdb, który
dostarcza Bash Debug, w folderze skryptu, z argumentami ustawionymi przez **Plik: Uruchom
z argumentami…**, i działa do Twojego pierwszego punktu przerwania. Przejdź nad, Wejdź do i
Wyjdź z idą wiersz po wierszu, a wyjście skryptu trafia do konsoli debugowania.

Skrypt jest debugowany, gdy jego shebang wskazuje `bash` lub `sh` albo gdy nie ma
shebangu. Skryptu innej powłoki, takiego jak plik `.zsh` lub `.fish` albo
skrypt `#!/usr/bin/env zsh`, nie można debugować: Debugowanie o tym informuje i wskazuje
[Uruchom ze śledzeniem](/docs/run-debug#run-with-trace).
[Konfiguracji uruchomienia](/docs/run-debug#run-configurations) powłoki też nie można debugować; otwórz jej
skrypt i debuguj go.

Zmienne wyświetlają tylko to, co daje bashdb, na przykład `$PWD` i `$?`. Odczytaj
zmienną w [wyrażeniu obserwowanym](/docs/debugging-values#watches), w konsoli debugowania lub najeżdżając na nią: `total`,
`$total` i `${total}` dają jej wartość. Bash nie ma wyjątków, więc nie ma
punktów przerwania na wyjątkach. Konfiguracja `bashdb` w [launch.json](/docs/debugging-sessions#launchjson-configurations)
uruchamia skrypt tak jak VS Code; Bash Debug nie potrafi
dołączyć do skryptu, który już działa.

Bash Debug działa na Node.js i używa `bash`, `cat`, `mkfifo` i `pkill`
z Twojego `PATH`. Editora znajduje Bash Debug
tak, jak ustawiono na karcie **Bash (bashdb)** w **Ustawienia → Debugowanie** (jego
`bashDebug.js`), w przeciwnym razie we własnej instalacji, a dalej w rozszerzeniu Bash Debug dla VS Code
(`rogalmic.bash-debug`). Przycisk **Zainstaluj…** na karcie pobiera Bash Debug
0.3.9 z Open VSX, z własnym bashdb; samego Basha Editora nie
instaluje.
