---
title: Sesje debugowania i dołączanie
description: "Kilka sesji naraz, konfiguracje launch.json, konfiguracje złożone, dołączanie do działającego lub zdalnego programu i otwieranie zrzutu pamięci."
source: 7a7b54d225fe
---

Część strony [Debugowanie](/docs/debugging), która opisuje rozpoczynanie sesji, okno Debugowanie i wymienia każde polecenie debugera.

Poza Start / Kontynuuj i **Debuguj plik** na bieżącym pliku sesja może
zacząć się od konfiguracji launch.json, konfiguracji złożonej, programu, który już
działa, zdalnego serwera debugowania lub zrzutu pamięci.

## Kilka sesji

Editora może debugować kilka programów naraz, każdy w osobnej sesji:
serwer i jego klienta albo program i jeden z jego testów. Zacznij debugować
inny plik, gdy sesja działa, przez F5, **Debuguj plik** lub **Debuguj test przy
kursorze**, a Editora zapyta, co zrobić:

- **Debuguj oba** debuguje nowy plik w osobnej sesji, obok tej,
  która działa.
- **Zatrzymaj i debuguj** zatrzymuje sesję i zamiast niej debuguje nowy plik.
- **Anuluj** zostawia wszystko bez zmian.

![Pytanie Debugować inny plik?: main.go jest debugowany. Debugować także shelf_test.go, w osobnej sesji, czy zatrzymać main.go i zamiast niego debugować shelf_test.go? z przyciskami Zatrzymaj i debuguj, Anuluj i Debuguj oba](/screenshots/docs/debug-both-question.png "Debugowanie innego pliku, gdy sesja działa, najpierw wymaga odpowiedzi na pytanie.")

Gdy sesja jest wstrzymana, F5 ją wznawia zamiast pytać, więc wtedy uruchom inny
plik przez **Debuguj plik** lub **Debuguj test przy kursorze**. **Debuguj oba** jest
oferowane obok sesji, która już wystartowała: gdy jedna wciąż się przygotowuje
(na przykład trwa jej budowanie), pytanie ma tylko **Zatrzymaj i debuguj** oraz **Anuluj**.
Prośba o debugowanie pliku, który sesja już debuguje, niczego nie uruchamia:
ta sesja zostaje pokazana, a pasek stanu o tym informuje.

Przy dwóch lub więcej sesjach rząd kart u góry okna Debugowanie ma jedną
kartę na sesję, z jej plikiem (lub testem) i stanem, na przykład *main.go ·
wstrzymane*. Kliknij kartę, aby pokazać tę sesję. Każda sesja ma własną konsolę,
stos wywołań, zmienne i [Historię debugowania](/docs/debugging-threads#debug-history). Pasek narzędzi,
klawisze debugera, wiersz wykonania, wartości w wierszu i podpowiedzi dotyczą pokazanej
sesji. Sesja, która się zatrzyma, zostaje pokazana sama, więc widzisz, gdzie się zatrzymała;
zatrzymanie na [rejestrującym punkcie przerwania](/docs/debugging-breakpoints#recording-breakpoints) nie przełącza.
Punkty przerwania, wyciszenie, punkty przerwania wyjątków i wartości szesnastkowe dotyczą każdej
sesji.

![Okno Debugowanie z dwiema sesjami Go: karty main.go · wstrzymane i TestCheckoutTotals · wstrzymane nad paskiem narzędzi, Zatrzymaj wszystkie po prawej i pokazana sesja testu, wstrzymana w wierszu 8 pliku shelf_test.go, z lines i total w zmiennych](/screenshots/docs/debug-sessions.png "Program i jeden z jego testów, każdy w osobnej sesji.")

**Zatrzymaj** zatrzymuje pokazaną sesję. **Zatrzymaj wszystkie**, po prawej stronie kart, gdy
działają dwie lub więcej sesji, kończy je wszystkie; jest też w menu **Uruchom** i w
palecie jako **Debugowanie: Zatrzymaj wszystkie sesje** (`debug.stopAll`). Sesja, która
się kończy, zachowuje kartę i dane wyjściowe, oznaczone jako *zakończona*, dopóki nie zamkniesz karty
jej ×, lub przez **Debugowanie: Zamknij zakończoną sesję** (`debug.closeEndedSession`), gdy
jest pokazana. **Debugowanie: Przełącz sesję debugowania…** (`debug.switchSession`) wybiera
sesję do pokazania z klawiatury. Okno przechowuje do ośmiu sesji: powyżej
tej liczby nowa zajmuje miejsce najstarszej zakończonej.

[Konfiguracja launch.json](#launchjson-configurations) uruchomiona, gdy
sesja działa, jest debugowana obok niej, jak w VS Code, bez pytania.
[Konfiguracja złożona](#compounds) uruchamia kilka programów naraz, a
[podprocesy](/docs/python#debugging) programu Python dostają własne sesje.

## Konfiguracje launch.json

**Debugowanie: Uruchom konfigurację…** (`debug.startConfiguration`, w **Uruchom ▸ Uruchom
i dołącz**) wyświetla konfiguracje z `.vscode/launch.json` projektu lub
z najbliższego nad aktywnym plikiem oraz jego [konfiguracje złożone](#compounds) i
uruchamia wybraną tak, jak zrobiłby to VS Code. Konfiguracja uruchomiona, gdy
sesja działa, jest debugowana obok niej, w osobnej sesji
([Kilka sesji](#several-sessions)). Pisz, aby filtrować listę; ostatnio uruchomiona konfiguracja jest
na pierwszym miejscu. Bez `launch.json` pasek stanu o tym informuje.

| `type` | Debuger |
| --- | --- |
| `lldb`, `codelldb` | CodeLLDB, dla Rusta, C lub C++. Jego pole `cargo` najpierw uruchamia Cargo i debuguje program zbudowany przez Cargo |
| `gdb` | Własny tryb adaptera debugowania GDB (GDB 14 lub nowszy); dołącza po `pid` |
| `cppdbg` | GDB lub CodeLLDB, gdy `MIMode` to `lldb`; dołącza po `processId` |
| `go` | Delve, z `exec` dla programu zbudowanego samodzielnie; `"mode": "remote"` z `port` dołącza do bezgłowego Delve ([Dołączanie do zdalnego programu Go](#attach-to-a-remote-go-program)) |
| `debugpy`, `python` | debugpy; dołączenie łączy się z jego adresem `connect` |
| `node`, `pwa-node` | vscode-js-debug; dołączenie łączy się z jego `address` i `port` |
| `java` | debuger Javy: `mainClass`, `projectName`, `args`, `vmArgs`, `cwd` i `env`; nie może dołączać (użyj [Debugowanie: Dołącz](/docs/debugging#commands-and-menus)) |
| `coreclr` | netcoredbg, gdzie `program` to zbudowany zestaw (assembly); dołącza po `processId` |
| `rdbg` | rdbg, z `useBundler` dla `bundle exec`; dołączenie łączy się z lokalnym `debugPort` |
| `php` | PHP Debug; bez `program` nasłuchuje Xdebug |
| `bashdb` | Bash Debug, który uruchamia skrypt pod bashdb; nie może dołączać |
| `lua-local` | [Local Lua Debugger](/docs/lua#debugging), który uruchamia swój `program` (`lua` i `file`) z jego `args`; nie może dołączać |
| `PowerShell` | [PowerShell Editor Services](/docs/powershell#debugging), który uruchamia `script` (plik lub polecenie) z jego `args`; nie może dołączać |
| `chrome`, `msedge`, `pwa-chrome`, `pwa-msedge` | vscode-js-debug sterujący [przeglądarką](/docs/javascript-typescript#debugging-in-a-browser): uruchomienie wymaga `url` lub `file`; dołączenie łączy się z jego `port` |
| `firefox` | vscode-firefox-debug sterujący [Firefoksem](/docs/javascript-typescript#debugging-in-a-browser), uruchamianym lub z dołączeniem |
| `mix_task` | [ElixirLS](/docs/elixir#debugging), który uruchamia `task` Mix z jego `taskArgs`; nie może dołączać |

[Własny adapter debugowania](/docs/debugging-adapters#debug-adapters-of-your-own) też jest używany według swojego
`type`. Każdy inny typ, taki jak `dotnet` z C# Dev Kit czy `dart` z rozszerzenia
Dart, zostaje odrzucony z komunikatem; Dart i Flutter startują zamiast tego przez
[Start / Kontynuuj](/docs/dart#debugging).

Plik jest czytany tak, jak czyta go VS Code: komentarze i końcowe przecinki są dozwolone,
a części `linux`, `osx` i `windows` konfiguracji obowiązują w danym systemie,
scalone z resztą (`env` w obu ma zmienne z obu). Plik
`envFile` (składnia `.env`) jest czytany przy starcie sesji, po
`preLaunchTask`, a jego zmienne są dodawane do `env`, które wygrywa, gdy oba
podają tę samą, niezależnie od tego, który debuger uruchamia konfigurację. Konfiguracja
`attach` dla Pythona lub Node.js jest wysyłana tak, jak jest zapisana, więc jej
`pathMappings`, `localRoot`/`remoteRoot`, `justMyCode` lub `skipFiles` obowiązują.

- **Zmienne:** `${workspaceFolder}`, `${file}` i reszta rodziny `${file…}`,
  `${relativeFile}`, `${lineNumber}`, `${selectedText}`, `${env:NAME}`,
  `${userHome}` i `${pathSeparator}` są wypełniane. `${input:id}` pyta o
  swoją wartość raz na start, jako lista do wyboru (`pickString`) lub pole tekstowe
  (`promptString`), zanim cokolwiek się uruchomi. `${command:…}` i `${config:…}` wskazują
  własne polecenia i ustawienia VS Code, więc są odrzucane z komunikatem.
- **`preLaunchTask`:** zadanie z `.vscode/tasks.json`, które jest poleceniem `shell` lub
  `process`, uruchamia się najpierw, w konsoli debugowania, po tym, jak Editora zapisze
  edytowane pliki folderu. Polecenie jest własnym kodem folderu, więc w folderze,
  któremu nie zaufano, najpierw prosi o
  [zaufanie folderowi](/docs/trusted-folders), podając polecenie;
  odmowa niczego nie uruchamia. **Uruchom ponownie** uruchamia zadanie jeszcze raz. Działa ono w
  folderze wskazanym przez `options.cwd`, z `options.env`, a o używane w nim `${input:…}`
  też jest pytanie. Żaden inny rodzaj zadania ani zadanie z `dependsOn`
  nie jest uruchamiane: pasek stanu prosi, by najpierw uruchomić je samodzielnie. Nie jest też uruchamiane
  zadanie w tle (`isBackground`, obserwator lub serwer), które nigdy się nie kończy:
  uruchom je samodzielnie, a potem rozpocznij sesję.
- **`postDebugTask`:** zadanie z `tasks.json`, tych samych rodzajów, które uruchamia się
  po zakończeniu sesji, w konsoli debugowania po danych wyjściowych programu.
  **Uruchom ponownie** uruchamia je przed `preLaunchTask` i nowym uruchomieniem, tak jak VS Code,
  i uruchamia ponownie, nawet gdy zadanie się nie powiedzie.
- **`serverReadyAction`:** Editora obserwuje dane wyjściowe programu w poszukiwaniu
  adresu serwera, a gdy zobaczy go po raz pierwszy, otwiera adres lub
  go debuguje:

  ```json
  {
    "name": "Server", "type": "node", "request": "launch",
    "program": "${workspaceFolder}/server.js",
    "serverReadyAction": { "action": "debugWithChrome", "killOnServerStop": true }
  }
  ```

  - `pattern`: wyrażenie regularne wyszukiwane w każdym wierszu danych wyjściowych, bez
    rozróżniania wielkości liter, z usuniętymi kodami kolorów. Gdy je pominiesz, to `listening on.* (https?://\S+|[0-9]+)`,
    które pasuje do „listening on port 3000” i
    „Now listening on: https://localhost:5001”.
  - `uriFormat`: adres zbudowany z tego, co złapała pierwsza grupa wzorca,
    gdzie `%s` ją zastępuje. Numer portu daje `http://localhost:%s`, a
    adres daje sam siebie. Wzorzec bez grupy używa `uriFormat` bez zmian.
  - `action`: `openExternally` (domyślne) otwiera adres w twojej
    przeglądarce. `debugWithChrome` i `debugWithEdge` otwierają go w Chrome lub Edge
    pod debugerem, w sesji obok sesji serwera, z `webRoot`
    (folderem obszaru roboczego, chyba że go ustawisz) dla skryptów strony.
    `startDebugging` uruchamia inną konfigurację: tę o nazwie `name` lub
    tę podaną jako `config`.
  - `killOnServerStop`: gdy sesja serwera się kończy, sesja, którą
    uruchomił adres, też się zatrzymuje.

  Konsola debugowania podaje, co zrobiono z adresem. Dane wyjściowe programu
  są obserwowane tylko w konsoli debugowania: program uruchomiony w karcie Terminala
  ([dane wejściowe programu](/docs/debugging#program-input-in-the-debug-console)) nie jest obserwowany.

## Konfiguracje złożone

Konfiguracja złożona uruchamia kilka konfiguracji naraz, każdą w osobnej
sesji ([Kilka sesji](#several-sessions)), w kolejności, w jakiej je wymienia: na przykład
serwer i jego klienta. Pochodzi z `.vscode/launch.json` projektu
albo z własnych zapisanych konfiguracji uruchomienia projektu.

**Konfiguracja złożona launch.json** to wpis `compounds`, czytany tak, jak czyta go VS Code.
**Debugowanie: Uruchom konfigurację…** wyświetla ją obok konfiguracji, jako
*złożona · konfiguracji: 2*:

```json
{
  "version": "0.2.0",
  "configurations": [
    { "name": "Server", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/server.py" },
    { "name": "Client", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/client.py" }
  ],
  "compounds": [
    { "name": "Server and client", "configurations": ["Server", "Client"], "stopAll": true }
  ]
}
```

- `configurations`: konfiguracje, które uruchamia, według nazwy.
- `preLaunchTask`: zadanie uruchamiane raz, przed którąkolwiek z nich. Własne
  `preLaunchTask` każdej konfiguracji nadal działa przed tą konfiguracją.
- `stopAll`: zatrzymanie jednej sesji konfiguracji złożonej zatrzymuje wszystkie.

O `${input:…}`, którego używa kilka jej konfiguracji, jest tylko jedno pytanie. Gdy
konfiguracja złożona wymienia konfigurację, której nie ma w pliku, nic się nie uruchamia, a
pasek stanu podaje brakującą.

**Konfiguracja złożona z konfiguracji uruchomienia** debuguje razem zapisane
[konfiguracje uruchomienia](/docs/run-debug#run-configurations) projektu. **Debugowanie: Edytuj
konfiguracje złożone…** (`debug.editCompounds`, w **Uruchom ▸ Uruchom i dołącz**) otwiera
okno **Konfiguracje złożone**: po lewej konfiguracje złożone projektu, a dla
zaznaczonej jej **Nazwa**, **Konfiguracje uruchomienia do wspólnego debugowania** do zaznaczenia
i **Zatrzymanie jednej zatrzymuje wszystkie**. **Dodaj** (`debug.addCompound`) tworzy konfigurację złożoną, **Usuń**
ją usuwa, a **Debuguj** ją uruchamia. Każda zmiana jest zapisywana od razu, razem
z projektem. Zaznaczone konfiguracje startują w kolejności, w jakiej
wyświetlane są konfiguracje uruchomienia, a każda jest debugowana tak, jak debuguje ją **Debugowanie zapisanej
konfiguracji uruchomienia**, więc każda musi być rodzaju, który da się debugować (zobacz
[Co może uruchomić konfiguracja](/docs/run-debug#what-a-configuration-can-launch)).

![Okno Konfiguracje złożone: po lewej konfiguracja złożona o nazwie Server and worker; po prawej jej Nazwa, lista Konfiguracje uruchomienia do wspólnego debugowania z zaznaczonymi API server i Restock worker oraz niezaznaczonymi Web client i Price check, zaznaczone Zatrzymanie jednej zatrzymuje wszystkie oraz przyciski Dodaj, Usuń, Debuguj i Zamknij](/screenshots/docs/debug-compounds.png "Konfiguracja złożona z dwóch zapisanych konfiguracji uruchomienia, utworzona w Debugowanie: Edytuj konfiguracje złożone….")

**Debugowanie: Uruchom konfigurację złożoną…** (`debug.startCompound`, w **Uruchom ▸ Uruchom i dołącz**) wyświetla
oba rodzaje, najpierw te z projektu. Pisz, aby filtrować; **Nowa konfiguracja złożona…**, ostatnia na
liście, otwiera okno Konfiguracje złożone na nowej.

Sesje konfiguracji złożonej budują się jednocześnie. Gdy konfiguracja złożona zatrzymuje
je wszystkie, **Zatrzymaj** w dowolnej z jej sesji zatrzymuje każdą, która jeszcze działa.
**Zatrzymaj wszystkie** zatrzymuje każdą sesję, złożoną lub nie, a program, który kończy się
sam, kończy tylko własną sesję.

## Dołącz do procesu

**Debugowanie: Dołącz do procesu…** (`debug.attachToProcess`, w **Uruchom ▸ Uruchom
i dołącz**) wyświetla programy Java, Node.js, Python, Go, Rust, C i C++
działające na tym komputerze pod twoim użytkownikiem, więc możesz dołączyć do jednego bez wpisywania jego adresu.
Jest to też ostatnia pozycja, *Program na tym komputerze…*, na
[liście Dołącz](/docs/java#starting-a-java-session), którą plik Java pokazuje, gdy projekt
już wcześniej dołączał. Pisz, aby filtrować listę. Programy nasłuchujące
debugera są na początku:

- **JVM** uruchomiona z agentem JDWP jako serwer na stałym porcie, na przykład
  `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005` (lub
  `-Xrunjdwp:…`). Do JVM uruchomionej z `server=n` lub `address=0` nie da się
  dołączyć;
- **Node.js** uruchomiony z `--inspect`, `--inspect-brk` lub `--inspect-wait`
  (port 9229, chyba że podano inny);
- program **Python** uruchomiony pod debugpy przez
  `python -m debugpy --listen 5678 app.py`;
- dowolny program **Go**, na Linuksie i macOS. Delve dołącza do niego po identyfikatorze
  procesu, więc nie potrzebuje żadnej flagi; Editora rozpoznaje program Go, czytając jego
  plik wykonywalny;
- program **Rust**, **C** lub **C++** zbudowany z informacjami debugowania, na
  Linuksie. CodeLLDB dołącza do niego po identyfikatorze procesu. Editora odróżnia program
  Rust od programu C lub C++, wyświetlanego jako *Natywny (C, C++)*, czytając jego
  plik wykonywalny. Program zbudowany bez informacji debugowania nie jest wyświetlany.

Każdy wiersz podaje klasę główną, plik jar, skrypt lub program i identyfikator procesu, a
pod nimi rodzaj programu i miejsce, w którym nasłuchuje, na przykład *Java · nasłuchuje
na localhost:5005*, *Go · Delve dołącza po identyfikatorze procesu* lub *Natywny (C, C++) ·
CodeLLDB dołącza po identyfikatorze procesu*. Program tych rodzajów uruchomiony bez debugowania też jest
wyświetlany, razem z tym, z czym go uruchomić: *nie uruchomiono do debugowania
(uruchom go z --inspect)*. Wybranie takiego wiersza mówi to samo na pasku stanu
i niczego nie dołącza. Gdy żaden z tych programów nie działa, lista o tym informuje.

![Lista Dołącz do procesu nad Main.java: com.example.inventory.InventoryServer (pid 11), Java · nasłuchuje na localhost:5005; server.js (pid 13), Node.js · nasłuchuje na localhost:9229; worker.py (pid 15), Python · nasłuchuje na localhost:5678; potem com.example.inventory.ReportJob (pid 12) i watch.js (pid 14), nieuruchomione do debugowania, każdy z informacją, z czym go uruchomić](/screenshots/docs/debug-attach-to-process.png "Dołącz do procesu: najpierw programy nasłuchujące debugera, potem te uruchomione bez debugowania.")

Wybranie nasłuchującego programu dołącza do niego właściwy debuger i otwiera
okno Debugowanie. **Zatrzymaj** odłącza: program działa dalej i możesz dołączyć
ponownie.

- **Java** dołącza tak, jak robi to [Dołącz do uruchomionego programu](/docs/java#starting-a-java-session),
  przez plik Java z projektu programu: aktywną kartę, jeśli nim jest,
  w przeciwnym razie pierwszą otwartą kartę Java. Gdy żaden plik Java nie jest otwarty, pasek stanu
  prosi o otwarcie jednego, bo debuger znajduje przez niego klasy programu.
  Adres zostaje dodany do listy Dołącz projektu, więc
  **Debugowanie: Dołącz ponownie** do niego wraca.
- **Node.js** dołącza przez vscode-js-debug, tak jak
  [Dołączanie do działającego programu](/docs/javascript-typescript#debugging).
- **Python** łączy się z debugpy wewnątrz programu, więc Editora nie potrzebuje
  własnego debugpy. Do programu nasłuchującego tylko pod innym adresem sieciowym
  tego komputera, a nie pod `localhost`, nie da się jeszcze dołączyć.
- **Go** dołącza [Delve](/docs/go#debugging) do procesu, z punktami przerwania
  z plików Go projektu. Na Linuksie debuger może dołączyć do programu, którego
  nie uruchomił, tylko gdy `kernel.yama.ptrace_scope` wynosi 0, czego wiele
  dystrybucji nie ustawia domyślnie; `sudo sysctl kernel.yama.ptrace_scope=0`
  ustawia to do następnego restartu. Nie na Windows.
- **Rust, C i C++** dołączają [CodeLLDB](/docs/rust#debugging) do procesu po
  jego identyfikatorze. Obowiązuje to samo ustawienie `ptrace_scope`. Program na macOS trzyma informacje debugowania
  poza plikiem wykonywalnym, więc nie jest tam wyświetlany.

## Dołączanie do zdalnego programu

**Debugowanie: Dołącz do zdalnego programu…** (`debug.attachRemote`, także w **Uruchom ▸
Uruchom i dołącz**) debuguje program C, C++ lub Rust działający na innym
komputerze, w kontenerze lub na płytce pod serwerem debugowania: uruchom go tam
przez `gdbserver :2345 ./app` (lub `lldb-server gdbserver :2345 ./app`). Editora
pyta o adres serwera, na przykład `board:2345` (sam port oznacza ten
komputer), a potem o program tutaj: ten sam build, z symbolami debugowania,
aby debuger znał jego funkcje i wiersze źródła. Na koniec, gdy program
zbudowano tam w innym folderze, na przykład `/build/app` w kontenerze,
podaj ten folder, a zostaw puste, gdy ścieżki są takie same: debuger
mapuje go wtedy na twój projekt (lub folder programu), aby twoje punkty przerwania
się powiązały, a każde zatrzymanie otwierało plik tutaj. Odpowiedzi są proponowane ponownie
następnym razem.

C i C++ dołączają debugerem wybranym dla nich w **Ustawienia →
Debugowanie** (CodeLLDB lub GDB); Rust przez CodeLLDB. Serwer wstrzymuje
program przed jego pierwszą instrukcją: Editora pozwala mu działać dalej do twoich
punktów przerwania, zamiast pokazywać to zatrzymanie. **Zatrzymaj** kończy program, a
razem z nim serwer.

Konfiguracja `cppdbg` w [launch.json](#launchjson-configurations) z
`miDebuggerServerAddress` lub dołączenie `gdb` z `target` dołącza w ten
sam sposób, jak w VS Code. Jej `sourceFileMap` mapuje foldery, zarówno w GDB, jak i w
CodeLLDB (konfiguracja `lldb` ma własne `sourceMap` CodeLLDB):

```json
"sourceFileMap": { "/build/app": "${workspaceFolder}" }
```

## Dołączanie do zdalnego programu Go

**Debugowanie: Dołącz do zdalnego Delve…** (`debug.attachRemoteGo`, także w **Uruchom ▸
Uruchom i dołącz**) debuguje program Go działający pod bezgłowym serwerem Delve
na innym komputerze, w kontenerze lub na tym komputerze. Uruchom go tam przez:

```sh
dlv debug --headless --listen=:2345 --accept-multiclient ./cmd/app
```

`dlv exec --headless … ./app` uruchamia plik binarny zbudowany przez ciebie (z
`-gcflags="all=-N -l"` dla najlepszej pracy krokowej), a
`dlv attach --headless … <pid>` przejmuje program, który już działa. Editora pyta o adres
serwera, na przykład `box:2345` (sam port oznacza ten komputer). Gdy
program zbudowano tam z innego folderu, na przykład `/app` w
kontenerze, podaj następnie ten folder, a zostaw puste, gdy ścieżki są takie
same: Delve mapuje wtedy pliki twojego projektu na ten folder i z powrotem, aby twoje
punkty przerwania się powiązały, a każde zatrzymanie otwierało plik tutaj. Obie odpowiedzi są proponowane
ponownie następnym razem. Editora nie potrzebuje do tego własnego Delve: rozmawia
z serwerem.

Delve trzyma program w oczekiwaniu, aż się dołączysz; potem program działa dalej do twoich
punktów przerwania. **Zatrzymaj** usuwa twoje punkty przerwania, pozwala programowi działać dalej i
odłącza się. Z `--accept-multiclient` serwer zostaje, więc możesz dołączyć
ponownie później; bez tej flagi serwer kończy działanie po zatrzymaniu i kończy program, który
uruchomił (`dlv debug`, `dlv exec`), razem z sobą.

Konfiguracja `go` w [launch.json](#launchjson-configurations) z
`"mode": "remote"`, `port` oraz, jeśli to nie ten komputer, `host`
dołącza w ten sam sposób, jak w VS Code; jej `substitutePath` mapuje foldery:

```json
{
  "name": "Container",
  "type": "go",
  "request": "attach",
  "mode": "remote",
  "host": "127.0.0.1",
  "port": 2345,
  "substitutePath": [{ "from": "${workspaceFolder}", "to": "/app" }]
}
```

## Otwieranie zrzutu pamięci

**Debugowanie: Otwórz zrzut pamięci…** (`debug.openCoreDump`, także w **Uruchom ▸ Uruchom
i dołącz**) otwiera plik core pozostawiony przez program **Go**, **C**, **C++** lub **Rust**,
który uległ awarii, albo utworzony przez `gcore`, tak jak GoLand i CLion. Wybierz
plik core; na Linuksie program, którego pamięcią jest zrzut, jest zapisany w
pliku core, więc Editora go znajduje. W przeciwnym razie lub gdy program został od tego czasu przeniesiony,
Editora pyta także o program. Zrzut Go otwiera się w [Delve](/docs/go#debugging),
pozostałe w [CodeLLDB](/docs/rust#debugging).

Sesja otwiera się zatrzymana w miejscu awarii programu, z sygnałem w
wierszu stanu okna Debugowanie, na przykład *Zrzut pamięci: SIGSEGV…*. Zatrzymanie pokazuje
pierwszą ramkę we własnym kodzie programu, a nie ramkę środowiska uruchomieniowego lub biblioteki C,
która zgłosiła sygnał, więc wiersz oznaczony jako miejsce awarii to twój wiersz. Każdy
wątek jest dostępny ze swoim stosem wywołań i zmiennymi, a
[obliczanie](/docs/debugging-values#evaluating-expressions), [obserwowane wyrażenia](/docs/debugging-values#watches),
[widok wątków](/docs/debugging-threads#threads-view) i [Zrzut wątków](/docs/debugging-threads#thread-dump) działają jak przy każdym
zatrzymaniu.

Zrzut to pamięć programu, który się zakończył, więc nie może on działać: Kontynuuj,
kroki, Uruchom do kursora, Przeskocz do wiersza, Uruchom ramkę ponownie i Wznów wątek są
wyłączone, a ich podpowiedzi i paleta poleceń wyjaśniają dlaczego.
[Konfiguracja launch.json](#launchjson-configurations), która otwiera zrzut, na
przykład `"mode": "core"` w Delve, jest traktowana tak samo.
