---
title: C#
description: "csharp-ls, i test C# al cursore e il debug di C# con netcoredbg."
source: 766d1287bc0e
---

C# riceve l'intelligenza del codice da `csharp-ls`, esegue i test con `dotnet test` e
fa il debug con netcoredbg.

![Program.cs nell'editor con le sue istruzioni di primo livello, e la finestra strumenti Struttura che elenca la classe Shelf con i suoi membri WriteLine, ParseQuantity e Run](/screenshots/docs/lang-csharp.png "Un programma C# e il suo schema nella finestra strumenti Struttura.")

## Language server

Il language server di C# è `csharp-ls`. Editora lo trova nel PATH o lo installa
per te; vedi [language server](/docs/lsp#servers-are-auto-detected-never-bundled).

## Esecuzione

Esegui file non esegue i file C#. Fai il debug di un programma C# come descritto in
[Debug](#debugging), oppure eseguilo con `dotnet run` nel
[terminale](/docs/terminal).

## Test

**Esegui il test al cursore** (`test.runAtCaret`) in un progetto di test (uno che usa
`Microsoft.NET.Test.Sdk`, xUnit, NUnit o MSTest, il `.csproj` più vicino sopra
il file) esegue il metodo di test in cui si trova il cursore, o tutti i test della sua classe quando
il cursore è nella classe ma in nessun test. Esegue `dotnet test` con un
`--filter` sul nome completo del test, nella cartella del progetto, dopo la stessa
domanda di attendibilità di una build di debug (vedi sotto). Il suo output va nella finestra
**Esecuzione**. Il debug di un test è descritto in [Debug](#debugging).

## Debug

Il debug di C# si fa con [netcoredbg](https://github.com/Samsung/netcoredbg), il
debugger .NET open source. **Debug: Avvia / Continua** (`debug.start`: `C-c C-d d` nella mappatura dei tasti
Emacs, F5 nelle mappature dei tasti VS Code, CUA e Sublime Text, Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA) o
**Debug del file** nel menu contestuale dell'editor compila il programma con
`dotnet build` nella console di debug, dopo che Editora ha salvato i file C# modificati
del progetto, poi ne fa il debug:

- **In un progetto**, viene compilato il `.csproj` più vicino nella cartella del file o sopra (tra
  più d'uno, quello che porta il nome della cartella). MSBuild esegue i passi di build
  del progetto stesso, quindi la prima build ti chiede di
  [rendere attendibile la cartella](/docs/trusted-folders).
- **Un file `.cs` isolato** viene compilato e sottoposto a debug come app .NET 10 basata su file.
  La build che l'SDK ne fa legge i `Directory.Build.props` e
  `Directory.Build.targets` delle cartelle superiori, che sono anch'essi codice, quindi
  chiede prima la stessa attendibilità.

Rifiutare la domanda di attendibilità non compila né esegue nulla. Il programma gira su `dotnet` nella cartella del progetto, con gli argomenti impostati da
**File: Esegui con argomenti…**; il suo output arriva nella console di debug. Un'eccezione
che il tuo codice non gestisce lo ferma, come in Visual Studio: il
[breakpoint di eccezione](/docs/debugging-breakpoints#exception-breakpoints) **C#:
user-unhandled exceptions** è attivo
per impostazione predefinita, e **C#: all exceptions** si ferma a ogni lancio.

netcoredbg non registra da sé i [logpoint](/docs/debugging-breakpoints#logpoints), quindi lo fa Editora:
il programma si ferma brevemente a ogni passaggio mentre il messaggio viene scritto nella
console di debug.

**Esegui il debug del test al cursore** (`test.debugAtCaret`) in un progetto di test (uno che usa
`Microsoft.NET.Test.Sdk`, xUnit, NUnit o MSTest) esegue il test in cui si trova il cursore,
o tutti i test della sua classe quando il cursore è nella classe ma in nessun test,
con `dotnet test` nella console di debug. L'host dei test attende un debugger,
netcoredbg vi si collega e il test gira nel debugger, quindi i suoi
breakpoint si fermano con i valori del test. Un test è un metodo marcato `[Fact]`,
`[Theory]`, `[Test]`, `[TestCase]`, `[TestMethod]` o `[DataTestMethod]`, anche
in una classe di test annidata. Il progetto viene compilato come sopra, dopo la stessa domanda
di attendibilità. **Interrompi** termina l'esecuzione di `dotnet test`, e così pure chiudere la
scheda della sessione o la finestra, o un collegamento che fallisce; **Riavvia** esegue di nuovo lo
stesso test.

Il collegamento a un programma .NET in esecuzione non è offerto; una
configurazione `coreclr` di [launch.json](/docs/debugging-sessions#launchjson-configurations) può collegarsi
tramite l'id del processo.

## Installare netcoredbg

netcoredbg non è incluso. Editora lo trova come impostato nella scheda **C# (netcoredbg)**
di **Impostazioni → Debug**, altrimenti nella propria installazione, altrimenti nell'estensione
C# gratuita per gli editor compatibili con VS Code (`muhammad-sammy.csharp`), altrimenti nel
PATH. L'estensione C# di Microsoft include un debugger concesso in licenza solo per gli
strumenti Microsoft, quindi Editora non lo usa. Il pulsante **Installa…** della scheda scarica
netcoredbg 3.2.0-1092 e ne verifica il checksum SHA-256; Samsung non ne compila per
i Mac Intel. Editora non installa il .NET SDK; viene trovato nel PATH
e in `~/.dotnet`, dove lo mette lo script di installazione di Microsoft.
