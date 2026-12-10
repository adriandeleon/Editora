---
title: C#
description: "csharp-ls, C#-tests bij de cursor, en C# debuggen met netcoredbg."
source: 766d1287bc0e
---

C# krijgt code-intelligentie van `csharp-ls`, voert tests uit met `dotnet test`, en
debugt met netcoredbg.

![Program.cs in de editor met zijn top-level statements, en het paneel Structuur met de klasse Shelf en haar leden WriteLine, ParseQuantity en Run](/screenshots/docs/lang-csharp.png "Een C#-programma en zijn overzicht in het paneel Structuur.")

## Taalserver

De taalserver van C# is `csharp-ls`. Editora vindt hem op het PATH of installeert
hem voor je; zie [taalservers](/docs/lsp#servers-are-auto-detected-never-bundled).

## Uitvoeren

Bestand uitvoeren voert geen C#-bestanden uit. Debug een C#-programma zoals beschreven onder
[Debuggen](#debugging), of voer het uit met `dotnet run` in de
[terminal](/docs/terminal).

## Tests

**Test bij cursor uitvoeren** (`test.runAtCaret`) in een testproject (een project dat
`Microsoft.NET.Test.Sdk`, xUnit, NUnit of MSTest gebruikt, de dichtstbijzijnde `.csproj` boven
het bestand) voert de testmethode uit waarin de cursor staat, of elke test van de klasse wanneer
de cursor in de klasse staat maar in geen enkele test. Het voert `dotnet test` uit met een
`--filter` op de volledige naam van de test, in de map van het project, na dezelfde
vertrouwensvraag als een debugbuild (zie hieronder). De uitvoer gaat naar het venster
**Uitvoeren**. Een test debuggen wordt beschreven onder [Debuggen](#debugging).

## Debuggen

C# wordt gedebugd met [netcoredbg](https://github.com/Samsung/netcoredbg), de
opensource .NET-debugger. **Debuggen: Starten / Hervatten** (`debug.start`: `C-c C-d d` in het
Emacs-sneltoetsenschema, F5 in de sneltoetsenschema's van VS Code, CUA en Sublime Text, Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA) of
**Bestand debuggen** in het rechtermuisknopmenu van de editor bouwt het programma met
`dotnet build` in de Debug-console, nadat Editora de bewerkte
C#-bestanden van het project heeft opgeslagen, en debugt het dan:

- **In een project** wordt de dichtstbijzijnde `.csproj` in de map van het bestand of erboven (van
  meerdere, degene die naar de map is genoemd) gebouwd. MSBuild voert de eigen
  buildstappen van het project uit, dus de eerste build vraagt je
  [de map te vertrouwen](/docs/trusted-folders).
- **Een los `.cs`-bestand** wordt gebouwd en gedebugd als bestandsgebaseerde .NET 10-app.
  De build ervan door de SDK leest de `Directory.Build.props` en
  `Directory.Build.targets` van de mappen erboven, die ook code zijn, dus ook die
  vraagt eerst om hetzelfde vertrouwen.

Als je de vertrouwensvraag weigert, wordt er niets gebouwd of uitgevoerd. Het programma draait op `dotnet` in de map van het project, met de argumenten die zijn ingesteld met
**Bestand: Uitvoeren met argumenten…**; de uitvoer komt in de Debug-console. Een
exception die je code niet afhandelt, stopt het, zoals in Visual Studio: het [exception-breakpoint](/docs/debugging-breakpoints#exception-breakpoints) **C#:
user-unhandled exceptions** staat
standaard aan, en **C#: all exceptions** stopt bij elke throw.

netcoredbg logt [logpoints](/docs/debugging-breakpoints#logpoints) niet zelf, dus Editora logt ze:
het programma pauzeert kort bij elke hit terwijl het bericht in de
Debug-console wordt geschreven.

**Test bij cursor debuggen** (`test.debugAtCaret`) in een testproject (een project dat
`Microsoft.NET.Test.Sdk`, xUnit, NUnit of MSTest gebruikt) voert de test uit waarin de cursor
staat, of elke test van de klasse wanneer de cursor in de klasse staat maar in geen enkele test,
onder `dotnet test` in de Debug-console. De testhost wacht op een debugger,
netcoredbg koppelt eraan, en de test draait onder de debugger, zodat de
breakpoints ervan stoppen met de waarden van de test. Een test is een methode gemarkeerd met `[Fact]`,
`[Theory]`, `[Test]`, `[TestCase]`, `[TestMethod]` of `[DataTestMethod]`, ook
in een geneste testklasse. Het project wordt gebouwd zoals hierboven, na dezelfde vertrouwensvraag.
**Stoppen** beëindigt de `dotnet test`-run, net als het sluiten van het
tabblad van de sessie of het venster, of een koppeling die mislukt; **Herstarten** voert dezelfde
test opnieuw uit.

Koppelen aan een draaiend .NET-programma wordt niet aangeboden; een
`coreclr`-configuratie in [launch.json](/docs/debugging-sessions#launchjson-configurations) kan
op proces-id koppelen.

## netcoredbg installeren

netcoredbg wordt niet meegeleverd. Editora vindt het zoals ingesteld op de kaart **C# (netcoredbg)**
van **Instellingen → Debugging**, anders in de eigen installatie, anders in de gratis C#-extensie
voor met VS Code compatibele editors (`muhammad-sammy.csharp`), anders op het
PATH. De eigen C#-extensie van Microsoft levert een debugger die alleen voor de tools van
Microsoft in licentie is gegeven, dus Editora gebruikt die niet. **Installeren…** op de kaart downloadt
netcoredbg 3.2.0-1092 en controleert de SHA-256-checksum; Samsung bouwt er geen voor
Intel-Macs. De .NET SDK wordt niet door Editora geïnstalleerd; die wordt gevonden op het PATH
en in `~/.dotnet`, waar het installatiescript van Microsoft hem neerzet.
