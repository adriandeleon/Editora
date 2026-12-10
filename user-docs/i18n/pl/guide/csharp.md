---
title: "C#"
description: "csharp-ls, testy C# przy kursorze i debugowanie C# za pomocą netcoredbg."
source: 766d1287bc0e
---

C# dostaje analizę kodu od `csharp-ls`, uruchamia testy przez `dotnet test` i
jest debugowany za pomocą netcoredbg.

![Program.cs w edytorze z instrukcjami najwyższego poziomu oraz panel Struktura z klasą Shelf i jej składowymi WriteLine, ParseQuantity i Run](/screenshots/docs/lang-csharp.png "Program C# i jego konspekt w panelu Struktura.")

## Serwer języka

Serwerem języka C# jest `csharp-ls`. Editora znajduje go w PATH lub instaluje
go za ciebie; zobacz [serwery języka](/docs/lsp#servers-are-auto-detected-never-bundled).

## Uruchamianie

Uruchom plik nie uruchamia plików C#. Debuguj program C# tak, jak opisano w części
[Debugowanie](#debugging), lub uruchom go przez `dotnet run` w
[terminalu](/docs/terminal).

## Testy

**Uruchom test przy kursorze** (`test.runAtCaret`) w projekcie testów (takim, który używa
`Microsoft.NET.Test.Sdk`, xUnit, NUnit lub MSTest; najbliższy `.csproj` nad
plikiem) uruchamia metodę testową, w której jest kursor, lub każdy test jej klasy, gdy
kursor jest w klasie, ale poza testem. Uruchamia `dotnet test` z
`--filter` na pełnej nazwie testu, w folderze projektu, po tym samym
pytaniu o zaufanie co przy buildzie debugowania (zobacz niżej). Jego wyjście trafia do okna
**Uruchamianie**. Debugowanie testu jest opisane w części [Debugowanie](#debugging).

## Debugowanie

C# jest debugowany za pomocą [netcoredbg](https://github.com/Samsung/netcoredbg),
debugera .NET o otwartym kodzie źródłowym. **Debugowanie: Start / Kontynuuj** (`debug.start`: `C-c C-d d` w mapie klawiszy
Emacs, F5 w mapach klawiszy VS Code, CUA i Sublime Text, Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) lub
**Debuguj plik** w menu kontekstowym edytora buduje program przez
`dotnet build` w konsoli debugowania, po tym, jak Editora zapisze edytowane
pliki C# projektu, a potem go debuguje:

- **W projekcie** budowany jest najbliższy `.csproj` w folderze pliku lub nad nim (z
  kilku ten nazwany od folderu). MSBuild uruchamia własne kroki budowania
  projektu, więc pierwszy build prosi o
  [zaufanie do folderu](/docs/trusted-folders).
- **Pojedynczy plik `.cs`** jest budowany i debugowany jako aplikacja plikowa .NET 10.
  Build SDK czyta `Directory.Build.props` i
  `Directory.Build.targets` z folderów nad nim, które też są kodem, więc
  najpierw prosi o to samo zaufanie.

Odrzucenie pytania o zaufanie niczego nie buduje ani nie uruchamia. Program działa na `dotnet` w folderze projektu, z argumentami ustawionymi przez
**Plik: Uruchom z argumentami…**; jego wyjście trafia do konsoli debugowania.
Wyjątek, którego twój kod nie obsługuje, zatrzymuje go, jak w Visual Studio:
[punkt przerwania na wyjątku](/docs/debugging-breakpoints#exception-breakpoints) **C#:
user-unhandled exceptions** jest domyślnie włączony, a **C#: all exceptions** zatrzymuje się przy każdym rzuceniu.

netcoredbg sam nie zapisuje [punktów logowania](/docs/debugging-breakpoints#logpoints), więc robi to Editora:
program na krótko się wstrzymuje przy każdym trafieniu, podczas gdy komunikat jest zapisywany w
konsoli debugowania.

**Debuguj test przy kursorze** (`test.debugAtCaret`) w projekcie testów (takim, który używa
`Microsoft.NET.Test.Sdk`, xUnit, NUnit lub MSTest) uruchamia test, w którym jest
kursor, lub każdy test jego klasy, gdy kursor jest w klasie, ale poza testem,
pod `dotnet test` w konsoli debugowania. Host testów czeka na debuger,
netcoredbg się do niego dołącza, a test działa pod debugerem, więc jego
punkty przerwania zatrzymują się z wartościami testu. Test to metoda oznaczona `[Fact]`,
`[Theory]`, `[Test]`, `[TestCase]`, `[TestMethod]` lub `[DataTestMethod]`, także
w zagnieżdżonej klasie testowej. Projekt jest budowany jak wyżej, po tym samym pytaniu
o zaufanie. **Zatrzymaj** kończy uruchomienie `dotnet test`, podobnie jak zamknięcie
karty sesji lub okna albo nieudane dołączenie; **Uruchom ponownie** uruchamia ten sam
test jeszcze raz.

Dołączanie do działającego programu .NET nie jest dostępne; konfiguracja `coreclr` w
[launch.json](/docs/debugging-sessions#launchjson-configurations) może dołączyć
według identyfikatora procesu.

## Instalowanie netcoredbg

netcoredbg nie jest dołączony. Editora znajduje go tak, jak ustawiono na karcie **C# (netcoredbg)**
w **Ustawienia → Debugowanie**, w przeciwnym razie we własnej instalacji, dalej w darmowym rozszerzeniu C#
dla edytorów zgodnych z VS Code (`muhammad-sammy.csharp`), a w ostateczności w
PATH. Własne rozszerzenie C# Microsoftu dostarcza debuger licencjonowany tylko dla
narzędzi Microsoftu, więc Editora go nie używa. Przycisk **Zainstaluj…** na karcie pobiera
netcoredbg 3.2.0-1092 i sprawdza jego sumę kontrolną SHA-256; Samsung nie buduje go dla
komputerów Mac z procesorem Intel. Editora nie instaluje .NET SDK; jest on wyszukiwany w PATH
i w `~/.dotnet`, gdzie umieszcza go skrypt instalacyjny Microsoftu.
