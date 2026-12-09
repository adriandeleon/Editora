---
title: Adaptery debugowania i zdalne debugowanie
description: "Instalowanie adaptera debugowania każdego języka, dodawanie własnego debugera oraz debugowanie na zdalnym hoście, w kontenerze lub w WSL."
source: d94fc307fdb8
---

Część strony [Debugowanie](/docs/debugging), która opisuje rozpoczynanie sesji, okno Debugowanie i wymienia każde polecenie debugera.

Skąd pochodzi każdy debuger, jak dodać własny oraz jak debugować
program na innym komputerze, w kontenerze lub w WSL.

## Instalowanie adapterów

Adaptery nie są dołączone. Karty większości języków w **Ustawienia → Debugowanie**
mają przycisk **Zainstaluj…**, który pobiera to, czego brakuje, do twojego folderu konfiguracji:
dla Javy i Pythona adapter razem z serwerem języka. Te same
instalacje to trzy polecenia palety:

| Polecenie | Instaluje | Wymaga |
| --- | --- | --- |
| **Instalacja: Obsługa języka Java** (`install.javaSupport`) | jdtls i wtyczkę java-debug Microsoftu | `tar` oraz JDK do uruchomienia `jdtls` |
| **Instalacja: Obsługa języka Python (Pyright, debugpy)** (`install.pythonSupport`) | Pyright i debugpy | Pythona z `pip` dla debugpy; Node.js z `npm` dla Pyright |
| **Instalacja: Obsługa TypeScript / JavaScript (Node.js)** (`install.jsSupport`) | `typescript-language-server` 5.3.0 z TypeScript 5.9.3 oraz vscode-js-debug v1.117.0 | Node.js z `npm` oraz `tar` |

Karty Java i Python na stronie **Ustawienia → Debugowanie** mają ten sam
przycisk **Zainstaluj…**; **Zainstaluj…** na karcie JavaScript instaluje tylko
vscode-js-debug. **Zainstaluj…** na karcie **Go (Delve)** uruchamia `go install` dla
Delve, na karcie **Rust, C i C++ (CodeLLDB)** pobiera CodeLLDB, na karcie **C#
(netcoredbg)** pobiera netcoredbg, na karcie **Ruby (rdbg)** uruchamia
`gem install` dla gemu debug, na karcie **PHP (Xdebug)** pobiera PHP
Debug, na karcie **Bash (bashdb)** pobiera Bash Debug z własnym bashdb, na karcie
**Lua (local-lua-debugger)** pobiera Local Lua Debugger, na karcie
**Firefox (vscode-firefox-debug)** pobiera vscode-firefox-debug, a
na karcie **Elixir (ElixirLS)** pobiera ElixirLS. Debuger Darta przychodzi z
Dart SDK, a debuger PowerShell (PowerShell Editor Services) instalujesz
samodzielnie, więc te dwie karty nie mają Zainstaluj…. Zobacz
[Debugowanie Go](/docs/go#debugging), [Debugowanie Rusta](/docs/rust#debugging),
[Debugowanie C#](/docs/csharp#debugging), [Debugowanie Ruby](/docs/ruby#debugging),
[Debugowanie PHP](/docs/php#debugging), [Debugowanie Basha](/docs/shell#debugging),
[Debugowanie Lua](/docs/lua#debugging), [Debugowanie Darta](/docs/dart#debugging),
[Debugowanie w Firefoksie](/docs/javascript-typescript#debugging-in-a-browser),
[Debugowanie Elixira](/docs/elixir#debugging) i
[Debugowanie PowerShell](/docs/powershell#debugging). Instalacja pobiera tylko to, czego brakuje. Gdy brakuje
środowiska uruchomieniowego jednego narzędzia, pozostałe i tak się instalują, a pasek stanu podaje to,
które czeka (na przykład debugpy instaluje się bez Node.js). Gdy Python nie ma
`pip`, komunikat błędu o tym mówi. Gdy debuger zainstaluje się przy wyłączonym debugowaniu,
pasek stanu podaje, gdzie je włączyć.

Editora nie instaluje za ciebie tych środowisk uruchomieniowych. Pobrany serwer lub adapter
jest sprawdzany względem przypiętej sumy SHA-256 lub tej, którą podaje jego wydawca (Open VSX
dla wtyczki java-debug), a niepasujący nie zostaje zainstalowany. Jest
rozpakowywany obok zainstalowanej wersji i zastępuje ją dopiero, gdy jest
kompletny, więc nieudana instalacja zostawia działającą wersję na miejscu.

Aby zamiast tego zainstalować adapter ręcznie, repozytorium Editory ma skrypt
pomocniczy dla każdego z nich:

- **Java**: wtyczka java-debug Microsoftu (nakładana na `jdtls`),
  `scripts/install-java-debug.sh`. Jeśli twoja dystrybucja `jdtls` już zawiera
  i ładuje java-debug (tak robi ta z Homebrew), Editora to wykrywa i nie potrzebuje
  drugiej kopii.
- **Python**: `debugpy`, `scripts/install-debugpy.sh`.
- **JavaScript**: vscode-js-debug, `scripts/install-js-debug.sh`.

**Ustawienia → Debugowanie** pokazuje kartę jednego języka naraz: wybierz go w polu
**Język**, pod **Włącz debugowanie (DAP)**. Karty wspólne dla wszystkich języków
są pod nią. Wyszukiwanie w Ustawieniach pomija ten wybór i pokazuje
pasujące ustawienia każdego języka.

Karta każdego języka ma wiersz **Wykryto**, na przykład
*debugpy: znaleziono (/usr/bin/python3)* (interpreter, który ma debugpy) lub
*js-debug: nie znaleziono*, także gdy debugowanie tego języka jest wyłączone.
Każda karta poza kartą Python ma też pole ścieżki adaptera z **Przeglądaj…** (C
i C++ używają ścieżki CodeLLDB Rusta lub pola **Ścieżka GDB**), a każda karta poza
kartą Java przełącznik, który włącza lub wyłącza debugowanie
tego języka. Gdy **Włącz debugowanie (DAP)** jest wyłączone, karty są wyszarzone, a
uwaga mówi, by je włączyć. Python nie ma tam pola ścieżki: debugpy działa pod
interpreterem Pythona, a **Interpreter Pythona (zapasowy dla uruchamiania, debugowania i
inteligencji kodu)** jest na karcie Python w **Ustawienia → LSP**, gdzie można go
edytować także przy wyłączonym debugowaniu. To Python używany, gdy projekt nie ma
własnego interpretera, i ten, który uruchamia debugpy, gdy interpreter projektu
nie może go zaimportować. Prowadzi tam link na górze strony Debugowanie.

![Selektor Język w Ustawienia → Debugowanie ustawiony na Go (Delve), a pod nim karta Go (Delve): włączone Włącz debugowanie Go (Delve), puste pole Ścieżka Delve (dlv) z Przeglądaj… oraz Wykryto dlv: znaleziono (/home/ada/go/bin/dlv) z przyciskiem instalacji z napisem Zainstalowano](/screenshots/docs/debug-settings-go.png "Karta Go: Delve znaleziony tam, gdzie umieszcza go go install.")

![Otwarty selektor Język w Ustawienia → Debugowanie z listą Java, Python, JavaScript (Node.js), Go (Delve), Rust, C i C++ (CodeLLDB), C# (netcoredbg), Ruby (rdbg), PHP (Xdebug), Bash (bashdb), Dart i Flutter, Lua (local-lua-debugger), Firefox, Elixir (ElixirLS) i PowerShell (PowerShell Editor Services), z wybranym C#; za nim karta C# (netcoredbg) z przełącznikiem włączania, polem Ścieżka netcoredbg i przyciskiem Zainstaluj…](/screenshots/docs/debug-settings-languages.png "Jeden język naraz: selektor Język wymienia każdy język, który ma debuger.")

## Własne adaptery debugowania

Każdy program, który mówi Debug Adapter Protocol, może debugować w Editorze, na
przykład `lldb-dap` lub własny debuger danego języka. **Debugowanie: Edytuj adaptery debugowania**
(`debug.editCustomAdapters`, w **Uruchom ▸ Debugger**) otwiera
`debug-adapters.json` w twoim [folderze konfiguracji](/docs/configuration#config-directory),
za pierwszym razem zapisany z przykładem w komentarzach. Każdy adapter podaje:

- `type`: nazwę, której używa dla niego konfiguracja launch.json. Nie może to być żaden z
  typów, które Editora obsługuje sama, takich jak `lldb`, `node`, `chrome` czy
  `bashdb`; dla adaptera, który podaje taki typ, pasek stanu o tym informuje.
- `command`: program i jego argumenty, jako listę.
- `transport`: jak Editora z nim rozmawia: `stdio` (domyślnie), `port` (Editora
  wybiera wolny port i wstawia go tam, gdzie polecenie ma `{port}`) lub `announce`
  (adapter wypisuje port, na którym nasłuchuje; `announce` to wzorzec, którego
  pierwsza grupa jest portem).
- `languages`: typy plików, które F5 nim debuguje, na przykład `["zig"]`.
- `name` i `adapterID`, opcjonalne.
- `launch`: to, co wysyła mu F5, z wypełnionymi zmiennymi VS Code. Adapter
  bez tego pola jest uruchamiany tylko z konfiguracji launch.json.

```json
{
  "adapters": [
    {
      "type": "lldb-dap",
      "name": "LLDB (lldb-dap)",
      "command": ["lldb-dap"],
      "transport": "stdio",
      "languages": ["zig"],
      "launch": { "program": "${fileDirname}/${fileBasenameNoExtension}", "cwd": "${fileDirname}" }
    }
  ]
}
```

[Zaufany](/docs/trusted-folders) projekt może przynieść własne w
`.editora/debug-adapters.json`; zastępują one twoje o tym samym typie. Wpis,
którego nie da się odczytać, jest podawany na pasku stanu, a pozostałe nadal działają.

## Debugowanie na zdalnym hoście

Plik w [zdalnym folderze](/docs/remote) jest debugowany na swoim hoście, gdy ten
host [może uruchamiać polecenia](/docs/remote#allowing-a-host-to-run-commands), z
punktami przerwania, pracą krokową, zmiennymi i stosem wywołań jak dla pliku lokalnego.
Punkty przerwania zdalnego pliku są zachowywane po ponownym połączeniu. Funkcja Zdalne jest w wersji beta.

- **Python** uruchamia debugpy na hoście, który potrzebuje własnego
  (`pip install debugpy`). Sam program działa tak, jak uruchamia go tam Uruchom:
  w środowisku wirtualnym projektu na hoście, w przeciwnym razie w **Python do
  uruchamiania i testów** hosta, z katalogiem głównym projektu i `src/` w `PYTHONPATH`. debugpy
  działa pod **Python do debugowania** hosta. Dane wyjściowe programu docierają do
  konsoli debugowania, ale program nie może tam czytać wpisanych danych.
- **JavaScript** uruchamia vscode-js-debug i `node` na hoście, z folderu
  pakietu skryptu tam, tak jak Uruchom. Dane wyjściowe programu docierają do
  konsoli debugowania, ale program nie może tam czytać wpisanych danych.
- **Java** w projekcie Maven lub Gradle działa przez `jdtls` hosta: Debuguj,
  Debuguj klasę main, Dołącz (gdzie `localhost` to host), Debuguj test i zapisana
  konfiguracja. Editora kopiuje swoją wtyczkę java-debug do
  `~/.cache/editora` na hoście. Plik Java poza projektem jest kompilowany na
  hoście dla debugera.

Lokalizacje adapterów można ustawić dla każdego hosta w Ustawienia → Zdalne (**Python do
debugowania**, **Debugger JavaScriptu (vscode-js-debug)**, **Node.js**,
**Plik jar wtyczki java-debug**). Innych
języków nie da się jeszcze debugować na hoście.

Konfiguracja Java działająca na [wdrożeniu](/docs/deployments#debugging-on-a-deployment)
też jest debugowana na swoim hoście: program startuje tam, a debuger dołącza
przez tunel, z punktami przerwania w plikach lokalnych.

## Debugowanie w kontenerze lub WSL

Projekt, którego narzędzia [działają w kontenerze](/docs/remote#tools-in-a-container)
lub [w dystrybucji WSL](/docs/remote#tools-in-wsl-windows), jest tam debugowany,
tak jak na zdalnym hoście: Python z zainstalowanym tam debugpy (program w
środowisku wirtualnym projektu tam, tak jak używa go Uruchom), JavaScript z
vscode-js-debug i `node` tam, a Java przez działający tam jdtls, z
wtyczką java-debug Editory skopiowaną do `~/.cache/editora`. Plik Java poza
projektem jest tam kompilowany dla debugera. Port debugera wewnątrz jest
osiągalny stąd niezależnie od sieci kontenera, przez przekaźnik, który wymaga
`nc`, `bash` lub `python3` wewnątrz (zobacz
[Porty i debugery](/docs/remote#ports-and-debuggers)). Kontenery i WSL
są częścią funkcji [Zdalne](/docs/remote), która jest w wersji beta.
