---
title: "Lua"
description: "Analiza kodu Lua za pomocą lua-language-server i debugowanie za pomocą Local Lua Debugger."
source: 887508a09ea9
---

Lua dostaje analizę kodu od **lua-language-server**, a debugowanie od
**Local Lua Debugger**, debugera rozszerzenia Local Lua Debugger dla VS Code.

![shelf.lua w edytorze i panel Struktura z jego funkcjami lokalnymi item, checkout i parse_quantity oraz wierszem, w którym każda się zaczyna](/screenshots/docs/lang-lua.png "Skrypt Lua i jego konspekt w panelu Struktura.")

## Serwer języka

<a id="code-intelligence"></a>`lua-language-server` to [serwer języka](/docs/lsp) Lua: diagnostyka,
uzupełnianie, podpowiedzi po najechaniu, przejście do definicji, odwołania, zmiana nazwy i symbole dokumentu.
Editora znajduje go w Twoim `PATH` lub pod poleceniem ustawionym na karcie Lua w
**Ustawienia → LSP**; przycisk **Zainstaluj…** na karcie pobiera jego wydanie
dla twojego systemu do twojego folderu konfiguracji
(zobacz [Instalacja jednym kliknięciem](/docs/lsp#one-click-install)).

## Uruchamianie

Plik Lua nie ma ▶ ani Uruchom plik. Uruchom skrypt pod debugerem poleceniem
**Debugowanie: Start / Kontynuuj** (zobacz [Debugowanie](#debugging)) lub przez `lua` w
[Terminalu](/docs/terminal).

## Debugowanie

**Debugowanie: Start / Kontynuuj** (`debug.start`: `C-c C-d d` w mapie klawiszy Emacs,
F5 w mapach klawiszy VS Code, CUA i Sublime Text, Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) na skrypcie `.lua`
debuguje go, w jego folderze, z argumentami ustawionymi przez **Plik: Uruchom z argumentami…**:

- **Punkty przerwania**, z warunkami.
- **Praca krokowa** i **stos wywołań**.
- **Zmienne**: zmienne lokalne ramki, upvalues i zmienne globalne. **Ustaw wartość**
  zmienia zmienną.
- **Obserwowane**, podpowiedzi po najechaniu i konsola debugowania obliczają wyrażenie w
  zatrzymanej ramce.
- Zgłoszony błąd **zatrzymuje** program tam, gdzie został zgłoszony.
- **Wyjście skryptu** pojawia się w konsoli debugowania.

Skrypt działa na `lua` z twojego `PATH`; gdy go nie ma, Editora bierze
pierwszy znaleziony z `lua5.4`, `lua5.3`, `luajit`, `lua5.2` i `lua5.1`.

Konfiguracja **launch.json** typu `lua-local` z `request: launch`
też działa, tak jak w VS Code: jej `program` wskazuje interpreter `lua`, a
`file` plik do uruchomienia, z `args` i `cwd`. Local Lua Debugger tylko uruchamia
skrypty, więc dołączanie `lua-local` nie jest obsługiwane.

## Instalowanie Local Lua Debugger

Editora znajduje `debugAdapter.js` z Local Lua Debugger:

- w ścieżce ustawionej na karcie **Lua (local-lua-debugger)** w
  **Ustawienia → Debugowanie** (plik lub jego folder);
- w przeciwnym razie we własnej instalacji Editory, którą pobiera przycisk **Zainstaluj…** na karcie
  (Local Lua Debugger 0.3.3, sprawdzany względem SHA-256);
- w przeciwnym razie w rozszerzeniu Local Lua Debugger dla VS Code
  (`tomblind.local-lua-debugger-vscode`).

Debuger działa na **Node.js**, który musi być w Twoim `PATH`. Przełącznik
**Włącz debugowanie Lua (local-lua-debugger)** na karcie wyłącza i włącza debugowanie Lua, a
[Doctor](/docs/doctor) ma dla niego wiersz.
