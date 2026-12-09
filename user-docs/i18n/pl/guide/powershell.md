---
title: "PowerShell"
description: "Analiza kodu i debugowanie PowerShell za pomocą PowerShell Editor Services."
source: b8df88f76b2a
---

PowerShell dostaje analizę kodu i debugowanie od PowerShell Editor Services
(PSES), silnika rozszerzenia PowerShell dla VS Code, który działa na `pwsh`
(PowerShell 7). Editora nie instaluje żadnego z nich; zobacz
[Instalowanie PSES](#installing-pses).

![shelf.ps1 w edytorze, z blokiem param i listą elementów, oraz panel Struktura z funkcjami Invoke-Checkout, ConvertTo-Quantity i Invoke-Restock](/screenshots/docs/lang-powershell.png "Skrypt PowerShell i jego konspekt w panelu Struktura.")

## Serwer języka

<a id="code-intelligence"></a>PSES to [serwer języka](/docs/lsp) PowerShell: diagnostyka z
PSScriptAnalyzer (alias w skrypcie, nieużywana zmienna), uzupełnianie,
podpowiedzi po najechaniu, przejście do definicji, odwołania, zmiana nazwy, formatowanie, symbole dokumentu i
zwijanie. Puste **Polecenie serwera PowerShell** w **Ustawienia → LSP** uruchamia
PSES z miejsca, w którym znajduje go debuger, na `pwsh`; ustaw własne polecenie, aby
uruchamiać go inaczej.

## Uruchamianie

Skrypt `.ps1` ma ▶ w pierwszym wierszu. **Uruchom plik** (`file.run`: `C-c r`
w mapie klawiszy Emacs, Ctrl+Shift+B (⌘⇧B w macOS) w VS Code) uruchamia go przez
`pwsh -NoLogo -NoProfile -File`, w jego folderze, z argumentami ustawionymi przez
**Plik: Uruchom z argumentami…**. W Windows bez `pwsh` uruchamia go
`powershell` z Windows PowerShell. Moduł (`.psm1`) ani plik danych (`.psd1`) nie mają ▶.

## Debugowanie

**Debugowanie: Start / Kontynuuj** (`debug.start`: `C-c C-d d` w mapie klawiszy Emacs,
F5 w mapach klawiszy VS Code, CUA i Sublime Text, Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) na pliku `.ps1` debuguje go na PSES,
w jego folderze, z jego argumentami:

- **Punkty przerwania**, z warunkami, licznikami trafień i komunikatami dziennika, oraz
  **punkty przerwania funkcji** według nazwy polecenia.
- **Praca krokowa**, **stos wywołań** i **Zmienne** w zakresach PowerShell:
  Auto, Local, Script i Global. **Ustaw wartość** zmienia zmienną.
- **Konsola debugowania** oblicza wyrażenie w zatrzymanej ramce.
- **Wyjście skryptu** trafia do konsoli debugowania w trakcie działania: jego wyjście,
  `Write-Host`, ostrzeżenia (`WARNING:`), komunikaty szczegółowe i debugowania oraz błędy,
  sformatowane tak, jak formatuje je własna konsola PowerShell.

Konfiguracja **launch.json** typu `PowerShell` z `request: launch`
uruchamia swój `script`, plik lub polecenie, z `args` i `cwd`, w ten sam
sposób. Dołączanie do działającego PowerShell nie jest obsługiwane.

PSES nie ma w sesji debugowania własnej konsoli (jego konsola wymaga prawdziwego
terminala), więc skrypt działa opakowany: jego strumienie są łączone i zapisywane na
standardowe wyjście błędów PSES, które pokazuje konsola debugowania. Skrypt, który czyta
wejście przez `Read-Host`, nie dostaje żadnego.

## Instalowanie PSES

Zainstaluj [PowerShell](https://learn.microsoft.com/powershell/scripting/install/installing-powershell)
oraz rozszerzenie PowerShell dla VS Code albo archiwum zip wydania PSES z
[github.com/PowerShell/PowerShellEditorServices](https://github.com/PowerShell/PowerShellEditorServices/releases).
Editora znajduje `Start-EditorServices.ps1` z PSES:

- w ścieżce ustawionej w **Ustawienia → Debugowanie → PowerShell**: skrypt lub
  folder, do którego rozpakowałeś wydanie;
- w przeciwnym razie we własnym folderze Editory, `plugins/dap/powershell` w jej folderze
  ustawień (`~/.editora`): rozpakuj tam wydanie, a nic nie trzeba ustawiać;
- w przeciwnym razie w rozszerzeniu PowerShell dla VS Code (`ms-vscode.powershell`), najnowszym.

Karta **PowerShell** w **Ustawienia → Debugowanie** podaje, czy go znaleziono,
a **Doctor** ma dla niego wiersz.
