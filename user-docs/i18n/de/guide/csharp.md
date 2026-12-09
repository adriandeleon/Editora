---
title: C#
description: "csharp-ls, C#-Tests an der Cursorposition und C# mit netcoredbg debuggen."
source: 766d1287bc0e
---

C# bekommt seine Code-Intelligenz von `csharp-ls`, führt Tests mit `dotnet test` aus und
debuggt mit netcoredbg.

![Program.cs im Editor mit seinen Anweisungen auf oberster Ebene und das Fenster Struktur mit der Klasse Shelf und ihren Membern WriteLine, ParseQuantity und Run](/screenshots/docs/lang-csharp.png "Ein C#-Programm und seine Gliederung im Fenster Struktur.")

## Sprachserver

Der Sprachserver von C# ist `csharp-ls`. Editora findet ihn im PATH oder installiert
ihn für Sie; siehe [Sprachserver](/docs/lsp#servers-are-auto-detected-never-bundled).

## Ausführen

Datei ausführen führt keine C#-Dateien aus. Debuggen Sie ein C#-Programm wie unter
[Debuggen](#debugging) beschrieben, oder führen Sie es mit `dotnet run` im
[Terminal](/docs/terminal) aus.

## Tests

**Test an Cursorposition ausführen** (`test.runAtCaret`) in einem Testprojekt (einem, das
`Microsoft.NET.Test.Sdk`, xUnit, NUnit oder MSTest verwendet, der nächstgelegenen `.csproj` über
der Datei) führt die Testmethode aus, in der der Cursor steht, oder jeden Test ihrer Klasse, wenn
der Cursor in der Klasse, aber in keinem Test steht. Es führt `dotnet test` mit einem
`--filter` auf den vollständigen Namen des Tests aus, im Ordner des Projekts, nach derselben
Vertrauensfrage wie bei einem Debug-Build (siehe unten). Seine Ausgabe geht in das Fenster
**Ausführen**. Das Debuggen eines Tests ist unter [Debuggen](#debugging) beschrieben.

## Debuggen

C# wird mit [netcoredbg](https://github.com/Samsung/netcoredbg) debuggt, dem
quelloffenen .NET-Debugger. **Debuggen: Starten / Fortsetzen** (`debug.start`: `C-c C-d d` in der
Emacs-Tastaturbelegung, F5 in den Tastaturbelegungen VS Code, CUA und Sublime Text, Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) oder
**Datei debuggen** im Kontextmenü des Editors baut das Programm mit
`dotnet build` in der Debug-Konsole, nachdem Editora die bearbeiteten
C#-Dateien des Projekts gespeichert hat, und debuggt es dann:

- **In einem Projekt** wird die nächstgelegene `.csproj` im Ordner der Datei oder darüber (bei
  mehreren die nach dem Ordner benannte) gebaut. MSBuild führt die eigenen
  Build-Schritte des Projekts aus, daher bittet Sie der erste Build,
  [dem Ordner zu vertrauen](/docs/trusted-folders).
- **Eine einzelne `.cs`-Datei** wird als dateibasierte .NET-10-App gebaut und debuggt.
  Der Build des SDK liest dafür die `Directory.Build.props` und
  `Directory.Build.targets` der Ordner darüber, die ebenfalls Code sind, daher
  fragt er zuerst nach demselben Vertrauen.

Lehnen Sie die Vertrauensfrage ab, wird nichts gebaut und nichts ausgeführt. Das Programm läuft auf `dotnet` im Ordner des Projekts, mit den Argumenten, die mit
**Datei: Mit Argumenten ausführen…** gesetzt wurden; seine Ausgabe erreicht die Debug-Konsole. Eine
Ausnahme, die Ihr Code nicht behandelt, hält es an, wie in Visual Studio: Der
[Ausnahme-Haltepunkt](/docs/debugging-breakpoints#exception-breakpoints) **C#:
user-unhandled exceptions** ist standardmäßig
an, und **C#: all exceptions** hält bei jedem Werfen an.

netcoredbg protokolliert [Logpoints](/docs/debugging-breakpoints#logpoints) nicht selbst, daher protokolliert Editora sie:
Das Programm hält bei jedem Treffer kurz an, während die Meldung in die
Debug-Konsole geschrieben wird.

**Test an Cursorposition debuggen** (`test.debugAtCaret`) in einem Testprojekt (einem, das
`Microsoft.NET.Test.Sdk`, xUnit, NUnit oder MSTest verwendet) führt den Test aus, in dem der Cursor
steht, oder jeden Test seiner Klasse, wenn der Cursor in der Klasse, aber in keinem Test steht,
unter `dotnet test` in der Debug-Konsole. Der Test-Host wartet auf einen Debugger,
netcoredbg hängt sich an ihn an, und der Test läuft unter dem Debugger, sodass seine
Haltepunkte mit den Werten des Tests anhalten. Ein Test ist eine Methode, die mit `[Fact]`,
`[Theory]`, `[Test]`, `[TestCase]`, `[TestMethod]` oder `[DataTestMethod]` markiert ist, auch
in einer verschachtelten Testklasse. Das Projekt wird wie oben gebaut, nach derselben
Vertrauensfrage. **Stoppen** beendet den Lauf von `dotnet test`, ebenso das Schließen des
Tabs der Sitzung oder des Fensters oder ein fehlgeschlagenes Anhängen; **Neu starten** führt denselben
Test erneut aus.

Das Anhängen an ein laufendes .NET-Programm wird nicht angeboten; eine `coreclr`-Konfiguration in
[launch.json](/docs/debugging-sessions#launchjson-configurations) kann sich
per Prozess-ID anhängen.

## netcoredbg installieren

netcoredbg wird nicht mitgeliefert. Editora findet es so, wie es auf der Karte **C# (netcoredbg)**
unter **Einstellungen → Debuggen** gesetzt ist, sonst in seiner eigenen Installation, sonst in der freien C#-Erweiterung
für VS-Code-kompatible Editoren (`muhammad-sammy.csharp`), sonst im
PATH. Die eigene C#-Erweiterung von Microsoft liefert einen Debugger, der nur für die
Werkzeuge von Microsoft lizenziert ist, daher verwendet Editora ihn nicht. **Installieren…** auf der Karte lädt
netcoredbg 3.2.0-1092 herunter und prüft seine SHA-256-Prüfsumme; Samsung baut keine Version für
Intel-Macs. Das .NET SDK wird nicht von Editora installiert; es wird im PATH
und in `~/.dotnet` gefunden, wohin das Installationsskript von Microsoft es legt.
