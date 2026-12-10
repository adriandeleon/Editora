---
title: Debugging
description: "Debuggen starten via het Debug Adapter Protocol: het venster Debuggen, zijn toetsen en console, en elke debuggeropdracht en elk menu."
source: 74f8dddb1091
---

Editora debugt [**Java**](/docs/java#debugging), [**Python**](/docs/python#debugging),
[**JavaScript en TypeScript**](/docs/javascript-typescript#debugging) (Node.js en browsers),
[**Groovy**](/docs/groovy#debugging), [**Kotlin**](/docs/kotlin#debugging),
[**Clojure**](/docs/clojure#debugging), [**Scala**](/docs/scala#debugging), [**Go**](/docs/go#debugging),
[**Rust**](/docs/rust#debugging), [**C en C++**](/docs/c-cpp#debugging),
[**C#**](/docs/csharp#debugging), [**Ruby**](/docs/ruby#debugging),
[**PHP**](/docs/php#debugging), [**Bash**](/docs/shell#debugging),
[**Elixir**](/docs/elixir#debugging), [**PowerShell**](/docs/powershell#debugging),
[**Dart en Flutter**](/docs/dart#debugging) en [**Lua**](/docs/lua#debugging) via het Debug Adapter Protocol, met een toolvenster Debuggen in de stijl van IntelliJ (`M-g d` in Emacs,
Ctrl+Shift+Y in CUA en Sublime Text, Ctrl+Shift+D in VS Code, Alt+5 in
IntelliJ IDEA; ⌘ voor Ctrl, en ⌘5 in IntelliJ IDEA, op macOS). Debuggen
staat **standaard aan**, en de debugger van elke taal start zodra de adapter
ervan gevonden is ([Adapters installeren](/docs/debugging-adapters#installing-adapters)); de schakelaar is **Debuggen
inschakelen (DAP)** in **Instellingen → Debugging**. De configuraties in
`.vscode/launch.json` van een project starten zoals VS Code ze start
([launch.json-configuraties](/docs/debugging-sessions#launchjson-configurations)), en elke andere
debugger die het protocol spreekt, kan worden toegevoegd
([Eigen debugadapters](/docs/debugging-adapters#debug-adapters-of-your-own)). Je kunt meerdere programma's
tegelijk debuggen, elk in een eigen sessie
([Meerdere sessies](/docs/debugging-sessions#several-sessions)), en een [compound](/docs/debugging-sessions#compounds) start
er meerdere samen. Scripts van andere shells dan Bash, zoals zsh of fish,
kunnen niet worden gedebugd; [Uitvoeren met trace](/docs/run-debug#run-with-trace) toont elke regel van een
script terwijl het draait.

Deze pagina start een sessie en behandelt het venster Debuggen en elke
debuggeropdracht; sessies, breakpoints, waarden, threads en adapters hebben elk een
eigen pagina ([Meer over debuggen](#more-on-debugging)). De eigen instellingen,
het debuggen van tests en de eigenaardigheden van elke taal staan op de pagina daarvan onder **Talen** in de zijbalk.

## Debuggen starten

1. **Zet een breakpoint** op de regel waar het programma moet stoppen: klik op de
   strook links van de regelnummers, of gebruik **Debuggen: Breakpoint in-/uitschakelen**
   (`debug.toggleBreakpoint`) op de regel van de cursor. De toets is F9 in de
   sneltoetsenschema's van VS Code, CUA en Sublime Text, Ctrl+F8 (⌘F8 op macOS) in het
   sneltoetsenschema van IntelliJ IDEA, en `C-c C-b` in Emacs. Een stip markeert de regel.
2. **Start het programma** onder de debugger met **Debuggen: Starten / Hervatten**
   (`debug.start`): F5 in de sneltoetsenschema's van VS Code, CUA en Sublime Text, Shift+F9
   (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA, en `C-c C-d d` in Emacs. Het
   debugt het huidige bestand, zoals **Bestand debuggen** in het rechtsklikmenu van de editor
   doet. In een Maven- of Gradle-project kiest **Debuggen: Main-klasse debuggen…**
   (`debug.mainClass`) in plaats daarvan een hoofdklasse.
3. Als het programma het breakpoint bereikt, stopt het daar: de regel wordt gemarkeerd,
   en het [venster Debuggen](#the-debug-window) opent met de aanroepstack, de
   variabelen en de console. Loop door de code met Stap over, Stap in
   en Stap uit, ga door tot het volgende breakpoint met Starten / Hervatten, en beëindig
   de sessie met Stoppen. De toetsen staan in
   [Opdrachten en menu's](#commands-and-menus).

Wat Starten / Hervatten voor een bestand uitvoert, zoals een test, de server van een webapp of een
script, staat op de pagina van elke taal onder **Talen**. Om een sessie op een
andere manier te starten, vanuit een launch.json-configuratie, een opgeslagen uitvoerconfiguratie of een
programma dat al draait, zie [Een sessie starten](/docs/debugging-sessions).

Als een bestand niet kan worden gedebugd, zegt de statusbalk waarom en wat je moet doen: Python-
of JavaScript-debugging staat uit, debugpy is niet gevonden voor de Python-interpreter,
of vscode-js-debug of Node.js is niet gevonden.

## Het venster Debuggen

![Een Java-programma gepauzeerd bij een breakpoint in Shelf.java met het toolvenster Debuggen eronder: de aanroepstack, een variabelenboom met de lijst items opengeklapt, en de console](/screenshots/features/debugging.png "Gepauzeerd bij een breakpoint: aanroepstack, variabelen en console in het venster Debuggen.")

Het venster Debuggen heeft een weergave van threads en aanroepstack, een luie variabelenboom met
**waarde instellen**, **watches**, een [evaluatieveld](/docs/debugging-values#evaluating-expressions) en een
console. Terwijl het programma onderbroken is, verschijnen **inline
waarden** na elke regel en toont de muis boven een variabele de waarde ervan.
Boven een attribuut toont de muis de hele expressie: de `x` van `p.x` toont
`p.x`, niet een variabele met de naam `x`. Bij een aanroep of een index stopt dat, zodat het
nooit code uitvoert.

In Variabelen en watches krijgen de naam, de waarde en het type van elke rij de kleuren van
code in het huidige editorthema: strings, getallen, constanten zoals `true`,
`null` en `None`, en typenamen, ook elk element van een lijst- of dict-waarde.
Een watch die niet kan worden geëvalueerd, toont in plaats daarvan het bericht van de debugger in rode
cursieve letters.

Als het paneel breed genoeg is, staan de aanroepstack, de variabelen en de console naast
elkaar; als het smal is, staan ze onder elkaar. Een diepe aanroepstack toont eerst de bovenste 50
frames, en meer als je erom vraagt ([De aanroepstack](/docs/debugging-values#the-call-stack)). De
console laat lange regels doorlopen.
Hij wordt bij elke start gewist en blijft bewaard nadat de sessie eindigt, en zijn
rechtsklikmenu heeft **Console wissen**. De Zoeken-toets van je sneltoetsenschema in de console,
of **Debuggen: Zoeken in console** (`debug.findInConsole`) vanaf elke plek, opent
een zoekbalk erboven die zoekt terwijl je typt: Enter gaat naar de volgende overeenkomst,
Shift+Enter naar de vorige, en de opdracht opnieuw uitvoeren gaat ook naar de
volgende overeenkomst. Hij bewaart de laatste 200.000 tekens;
als oudere uitvoer is weggevallen, zegt de statusregel van het venster Debuggen dat.

Een draaiend icoontje naast de status van het venster Debuggen draait terwijl de build vóór het starten,
het starten van de sessie of het programma loopt, en staat stil terwijl het programma
gepauzeerd is (bij een breakpoint, een stap of Pauzeren). Pauzeren werkt alleen op een draaiend
programma, dus het is grijs terwijl het programma gepauzeerd is, start of wordt
gebouwd. In Java stopt Pauzeren elke thread van het programma, en Hervatten hervat
ze allemaal (zie [Threads in een Java-programma](/docs/java#threads-in-a-java-program)).
**Herstarten** is uitgeschakeld voor een debugger die aan een test- of builduitvoering is gekoppeld (de
tooltip zegt waarom); een sessie die met *Debuggen → Koppelen* is gestart, kan nog wel
worden herstart.

### Onder welke runtime een sessie draait

Naast die status noemt het venster Debuggen de runtime waaronder het gedebugde programma
draait, zoals het [venster Uitvoeren dat doet](/docs/run-debug#which-runtime-a-program-runs-under): de
JDK van een Java-start, de Python waarmee debugpy het script draait, of de
Node.js van een JavaScript-start. De naam verdwijnt als de sessie eindigt. Een
sessie die met *Debuggen → Koppelen* is gestart, toont er geen, omdat het programma al
draaide.

### Toetsen in het venster Debuggen

Een sessie starten of stoppen bij een breakpoint verplaatst de toetsenbordfocus nooit
naar het venster Debuggen: de focus blijft in de editor, met de cursor op de
gestopte regel. Een stop opent het venster Debuggen opnieuw als je het had gesloten.

Als je in het venster Debuggen klikt, besturen losse toetsen de sessie, zoals in
gdb:

| Toets | Actie |
| --- | --- |
| `c` | Starten of hervatten |
| `p` | Pauzeren |
| `n` | Stap over |
| `s` | Stap in |
| `f` | Stap uit (afmaken) |
| `u` | Uitvoeren tot cursor |
| `b` | [Stap terug](/docs/debugging-values#stepping-backward) |
| Shift+C | [Achterwaarts hervatten](/docs/debugging-values#stepping-backward) |
| Shift+K | Stoppen |
| Shift+R | Herstarten |

Stoppen en Herstarten hebben Shift nodig, zodat een verdwaalde `k` of `r` die je in een lijst typt
niets met het programma doet. De toetsen gelden niet terwijl je typt in het evaluatieveld of
het invoerveld van de console.
Stappen houdt de focus in het venster Debuggen, zodat je steeds opnieuw kunt stappen.
De tooltip van een werkbalkknop toont zowel de toets in je sneltoetsenschema als de toets in het
venster Debuggen, bijvoorbeeld "Stap over (F10 · in dit venster: N)".

### Programma-invoer in de Debug-console

Een gedebugd **Java**-, **Python**-, **JavaScript**- of **Rust**-programma kan zijn
standaardinvoer uit de Debug-console lezen, zodat een Python-programma dat `input()` aanroept, wacht
op een regel die je daar typt.
Het veld doet een van twee dingen, en de prompt zegt welk:

- Terwijl het programma **draait**, stuurt Enter de regel naar het programma (een lege
  regel telt ook).
- Terwijl het **gepauzeerd** is, evalueert Enter een expressie.

Het veld neemt de bewerkingstoetsen van je sneltoetsenschema over, zoals de
[evaluatievelden](/docs/debugging-values#typing-an-expression) dat doen.

Beëindig de invoer met `Ctrl+D` in het veld, het rechtsklikmenu van de console, of
*Debuggen: Programma-invoer beëindigen (EOF)* (`debug.endProgramInput`).

In deze modus start Editora het programma zelf in plaats van dat aan
de debugger over te laten, en stopt het bij Stoppen, Herstarten, een nieuwe start, een mislukte start of
het sluiten van het venster. De sessie eindigt als het programma afsluit, na zijn laatste
uitvoer, en de console meldt de afsluitcode. De uitvoer van een Python-programma is
niet gebufferd, dus een prompt verschijnt voordat het programma wacht. Regels die vrijwel tegelijk
naar stdout en stderr worden geschreven, kunnen in beide volgordes verschijnen.

Het staat **standaard aan**. De schakelaar, **Het gedebugde programma uitvoeren in de
Debug-console (programma-invoer)**, staat op de kaart **Gedebugde programma’s** van
**Instellingen → Debugging** (of gebruik
*Debuggen: Programma-invoer in de debugconsole in-/uitschakelen*,
`debug.toggleProgramConsole`) en werkt vanaf de volgende start. Hij geldt
voor een gestart Java- of Rust-programma, en voor een Python- of JavaScript-programma
dat op deze computer is gestart; een Python- of JavaScript-bestand op een externe host, in WSL of in een
container valt er niet onder, en gekoppelde sessies evenmin.

**Het programma in plaats daarvan in een Terminal-tabblad uitvoeren**, er net onder, voert dat programma
uit in een tabblad van het toolvenster [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
in plaats van in de Debug-console. Gebruik het voor een programma dat op het
scherm tekent, losse toetsen leest of om een wachtwoord vraagt. De uitvoer en invoer staan
dan in dat tabblad, dat *Debuggen: \<file\>* heet en blijft staan als het programma
eindigt. De eerste regel van de Debug-console noemt het tabblad. Het afsluiten van het programma beëindigt nog steeds
de sessie, en Stoppen beëindigt het programma. Het staat standaard uit en heeft de
schakelaar voor de programmaconsole nodig.

Met de schakelaar uit start de debugger een Java-programma zelf. Een programma dat
veel afdrukt, krijgt zijn uitvoer dan pas ruim nadat het die schrijft in de console; de
sessie eindigt, en de afsluitregel verschijnt, zodra het laatste ervan is aangekomen. Tot
dan toont de status van het venster Debuggen *Programma afgelopen, uitvoer komt nog binnen*. De
console meldt de afsluitcode van het programma nog steeds op Linux en macOS als het
programma op deze machine draait. Op Windows, en op een externe host, in WSL of in een container,
staat er in plaats daarvan "Het programma is afgelopen.". De uitvoer van een JavaScript-programma, ook
`process.stdout.write`, komt nog steeds in de console aan, maar het programma kan geen
invoer lezen.

### Waarden en groepen in de Debug-console

Een object in de Debug-console kan ter plekke worden opengeklapt, zoals in de boom
Variabelen. Een regel die met ▸ begint, heeft velden: klik erop, of zet de cursor erop
en druk op Enter, om ze ingesprongen eronder te tonen. Een veld met eigen velden
klapt op dezelfde manier open, en een tweede klik klapt de waarde weer dicht. Dit werkt voor:

- Een expressie die je in de console evalueert terwijl het programma gepauzeerd is, met
  elke debugger. Als de debugger de waarde niet meer heeft nadat het programma
  verder is gegaan (java-debug vergeet ze), zegt het openklappen dat.
- Een object dat een JavaScript-programma logt (`console.log("user", user)`), als de
  JavaScript-debugger de aanroep zelf meldt: in een browser, en als je
  aan Node.js koppelt.

Als de JavaScript-debugger een `console.log` meldt, toont hij ook:

- **Groepen.** De regels van `console.group()` springen in onder het label ervan,
  waarop je kunt klikken om de groep in en uit te klappen zodra hij is afgesloten.
  Een groep van `console.groupCollapsed()` klapt vanzelf in als hij eindigt.
- **Bron.** Het bestand en de regel die de regel afdrukte, na de tekst ervan
  (`app.js:12`). Klik erop om die regel te openen.

Een Node.js-programma dat Editora start, toont zijn eigen uitvoer als tekst, dus
gelogde objecten verschijnen daar ook als platte tekst. Om ze ter plekke open te klappen, start je het
programma met `--inspect` en gebruik je [Aan proces koppelen](/docs/debugging-sessions#attach-to-process).
Expressies die je evalueert terwijl het programma gepauzeerd is, klappen hoe dan ook ter plekke open.

## Opdrachten en menu's

Elke debuggeractie is een opdracht, dus staat ze in het palet en kun je haar een
toets geven onder Instellingen → Sneltoetsenschema's.

Als een bestand niet kan worden gedebugd omdat de debugger ervan niet is geïnstalleerd, en
Editora hem kan installeren, toont het bestand een banner met een knop **Installeren**.
**Debuggen: Log van debugadapter tonen** (`debug.showAdapterLog`) opent wat de
debugger van de laatste sessie naar zijn foutuitvoer schreef; als een sessie eindigt
omdat de debugger afsloot, noemt het bericht de debugger en voegt het de laatste
regels ervan toe.

Het menu **Uitvoeren** maakt grijs wat het venster niet kan gebruiken, en zegt waarom als je
de muis op de rij zet:

- Een rij die maar voor sommige talen is, noemt ze: **Main-klasse debuggen (Java)…**,
  **Aan externe Delve koppelen (Go)…**, **Luisteren naar Xdebug (PHP)**, **Debuggen in
  browser (JavaScript)…**, **Methode-breakpoint in-/uitschakelen (Java)**. Ze is grijs
  terwijl een bestand van een andere taal, of een sessie van een andere debugger, vooraan
  staat. Zonder debugbaar bestand en zonder sessie blijven de startrijen actief.
- De breakpointrijen zijn grijs in een bestand waarin de debugger niet kan stoppen.
- Terwijl een sessie loopt, zijn de rijen grijs die de debugger ervan niet aanbiedt: Slim
  instappen, de instructiestappen, Stackframe herstarten, Disassembly, Geheugen, Geladen
  bronnen, Modules en logpoints, afhankelijk van de debugger.

| Actie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Starten / hervatten | `debug.start` | `C-c C-d d` | CUA, Sublime Text, VS Code: F5; IntelliJ: Shift+F9 |
| Hervatten | `debug.continue` | `C-c C-d c` | IntelliJ: F9 |
| Pauzeren | `debug.pause` | `C-c C-d p` | CUA, VS Code: F6 |
| Stoppen | `debug.stop` | `C-c C-d k` | CUA, Sublime Text, VS Code: Shift+F5; IntelliJ: Ctrl+F2 |
| Elke sessie stoppen ([Meerdere sessies](/docs/debugging-sessions#several-sessions)) | `debug.stopAll` | (palet) | — |
| Herstarten | `debug.restart` | `C-c C-d r` | CUA, Sublime Text, VS Code: Ctrl+Shift+F5; IntelliJ: Ctrl+F5 |
| Stap over | `debug.stepOver` | `C-c C-d n` | CUA, Sublime Text, VS Code: F10; IntelliJ: F8 |
| Stap in | `debug.stepInto` | `C-c C-d i` | VS Code: F11; CUA, Sublime Text: F11 als het programma gepauzeerd is (anders volledig scherm); IntelliJ: F7 |
| Stap uit | `debug.stepOut` | `C-c C-d o` | CUA, Sublime Text, VS Code: Shift+F11; IntelliJ: Shift+F8 |
| Eén machine-instructie overstappen / instappen ([Disassembly](/docs/debugging-threads#disassembly-and-memory)) | `debug.stepOverInstruction`, `debug.stepIntoInstruction` | (palet) | — |
| Uitvoeren tot cursor | `debug.runToCursor` | `C-c C-d u` | IntelliJ: Alt+F9 |
| Uitvoeren tot cursor, langs elk breakpoint | `debug.forceRunToCursor` | `C-c C-d S-u` | IntelliJ: Ctrl+Alt+F9 |
| Naar regel springen | `debug.jumpToLine` | `C-c C-d j` | — |
| Stap in de code van een frame laten overslaan ([Hier niet in stappen](/docs/debugging-values#dont-step-into)) | `debug.dontStepIntoFrame` | (palet) | — |
| [Stap terug of achterwaarts hervatten](/docs/debugging-values#stepping-backward) | `debug.stepBack`, `debug.reverseContinue` | (palet) | — |
| GDB het programma laten opnemen ([Uitvoering opnemen](/docs/debugging-values#stepping-backward)) | `debug.toggleRecording` | (palet) | — |
| Breakpoint in-/uitschakelen | `debug.toggleBreakpoint` | `C-c C-b` | CUA, Sublime Text, VS Code: F9; IntelliJ: Ctrl+F8 |
| Tijdelijk breakpoint in-/uitschakelen | `debug.toggleTemporaryBreakpoint` | `C-c C-d 1` | IntelliJ: Ctrl+Alt+Shift+F8 |
| [Opnamebreakpoint](/docs/debugging-breakpoints#recording-breakpoints) in-/uitschakelen | `debug.toggleRecordingBreakpoint` | (palet) | — |
| Methode-breakpoint in-/uitschakelen (Java) | `debug.toggleMethodBreakpoint` | `C-c C-d S-m` | — |
| Veld-watchpoint in-/uitschakelen (Java) | `debug.toggleFieldWatchpoint` | `C-c C-d S-w` | — |
| [Lambdabreakpoint](/docs/debugging-breakpoints#lambda-breakpoints) in-/uitschakelen (Java, JavaScript, TypeScript) | `debug.toggleLambdaBreakpoint` | `C-c C-d S-l` | CUA, Sublime Text, VS Code: Shift+F9 |
| [Inline breakpoint](/docs/debugging-breakpoints#inline-breakpoints) in-/uitschakelen (JavaScript, TypeScript, Java) | `debug.toggleInlineBreakpoint` | (palet) | — |
| Breakpoint bewerken | `debug.editBreakpoint` | `C-c C-d e` | — |
| Een [logpoint](/docs/debugging-breakpoints#logpoints) toevoegen | `debug.addLogpoint` | `C-c C-d g` | — |
| Een [getriggerd breakpoint](/docs/debugging-breakpoints#triggered-breakpoints) toevoegen dat op een ander wacht | `debug.addTriggeredBreakpoint` | (palet) | — |
| Het breakpoint van de cursorregel in een [groep](/docs/debugging-breakpoints#breakpoint-groups) zetten | `debug.moveBreakpointToGroup` | (palet) | — |
| De breakpoints van een groep in- of uitschakelen | `debug.toggleBreakpointGroup` | (palet) | — |
| [Breakpoints exporteren of importeren](/docs/debugging-breakpoints#exporting-and-importing-breakpoints) | `debug.exportBreakpoints`, `debug.importBreakpoints` | (palet) | — |
| Exception-breakpoints kiezen | `debug.toggleExceptionBreakpoints` | (palet) | — |
| Een uitzonderingsfilter een [voorwaarde geven die de debugger controleert](/docs/debugging-breakpoints#exception-filter-conditions) | `debug.exceptionFilterCondition` | (palet) | — |
| Stoppen bij een uitzondering [van een type dat je opgeeft](/docs/debugging-breakpoints#exception-breakpoints-by-type) | `debug.addExceptionBreakpoint` | (palet) | — |
| De [exceptiekaart](/docs/debugging-breakpoints#exception-card) opnieuw tonen | `debug.showException` | (palet) | — |
| Het huidige bestand op zichzelf debuggen, zoals **Bestand debuggen** doet | `debug.debugFile` | (palet) | — |
| Een hoofdklasse van het project debuggen | `debug.mainClass` | (palet) | — |
| De hoofdklasse debuggen waarop de cursor staat | `debug.mainClassAtCaret` | (palet) | — |
| Een opgeslagen uitvoerconfiguratie debuggen | `debug.config` | (palet) | — |
| Een [launch.json-configuratie](/docs/debugging-sessions#launchjson-configurations) starten | `debug.startConfiguration` | (palet) | — |
| Een [compound](/docs/debugging-sessions#compounds) starten | `debug.startCompound` | (palet) | — |
| De compounds van het project maken of wijzigen | `debug.editCompounds` | (palet) | — |
| [`debug-adapters.json`](/docs/debugging-adapters#debug-adapters-of-your-own) openen | `debug.editCustomAdapters` | (palet) | — |
| Debuggen via de buildtool | `debug.viaBuild` | (palet) | — |
| Koppelen aan een draaiende JVM of Node.js | `debug.attach` | `C-c C-d a` | — |
| Koppelen aan een programma op deze machine ([Aan proces koppelen](/docs/debugging-sessions#attach-to-process)) | `debug.attachToProcess` | (palet) | — |
| Koppelen aan een programma onder gdbserver elders ([Aan extern programma koppelen](/docs/debugging-sessions#attach-to-a-remote-program)) | `debug.attachRemote` | (palet) | — |
| Koppelen aan een Go-programma onder een headless Delve ([Aan externe Delve koppelen](/docs/debugging-sessions#attach-to-a-remote-go-program)) | `debug.attachRemoteGo` | (palet) | — |
| Opnieuw koppelen aan het laatste adres | `debug.reattach` | `C-c C-d S-a` | — |
| Een [core dump](/docs/debugging-sessions#opening-a-core-dump) openen | `debug.openCoreDump` | (palet) | — |
| [Luisteren naar Xdebug](/docs/php#debugging) | `debug.listenXdebug` | (palet) | — |
| Het [venster Evalueren](/docs/debugging-values#the-evaluate-window) openen | `debug.evaluate` | `C-c C-d x` | IntelliJ: Alt+F8 |
| Naar het [evaluatieveld](/docs/debugging-values#the-evaluate-field-in-variables) in Variabelen gaan | `debug.focusEvaluate` | (palet) | — |
| Een waarde aan de regel van de cursor vastzetten ([vastgezette waarden](/docs/debugging-values#pinned-values)) | `debug.pinValue` | (palet) | — |
| De waarden op de regel van de cursor losmaken | `debug.unpinLine` | (palet) | — |
| Getallen hexadecimaal tonen | `debug.toggleHex` | (palet) | — |
| Eén getal in een ander talstelsel tonen ([Waarde tonen als](/docs/debugging-values#show-value-as)) | `debug.showSelectedAsHex`, `debug.showSelectedAsDecimal`, `debug.showSelectedAsBinary`, `debug.showSelectedAsOctal`, `debug.showSelectedAsCharacter`, `debug.showSelectedAsDefault` | (palet) | — |
| Waarden tonen zonder je [typerenderers](/docs/debugging-values#type-renderers) | `debug.muteRenderers` | (palet) | — |
| Elke thread tonen ([Threads-weergave](/docs/debugging-threads#threads-view)) | `debug.threads` | (palet) | — |
| De goroutines van de Go-runtime verbergen of tonen, of ze filteren ([Goroutines](/docs/go#goroutines)) | `debug.toggleRuntimeGoroutines`, `debug.filterGoroutines` | (palet) | — |
| Een [threaddump](/docs/debugging-threads#thread-dump) maken | `debug.threadDump` | (palet) | — |
| De stack van elke thread als één boom tekenen ([Parallelle stacks](/docs/debugging-threads#parallel-stacks)) | `debug.parallelStacks` | (palet) | — |
| Terug- of vooruitgaan door eerdere stops ([Debuggeschiedenis](/docs/debugging-threads#debug-history)) | `debug.historyBack`, `debug.historyForward` | (palet) | — |
| De stops van de sessie tonen | `debug.showHistory` | (palet) | — |
| De [weergave Disassembly of Geheugen](/docs/debugging-threads#disassembly-and-memory) tonen | `debug.showDisassembly`, `debug.showMemory` | (palet) | — |
| De [geladen bronnen of modules](/docs/debugging-threads#loaded-sources-and-modules) van het programma tonen | `debug.loadedSources`, `debug.modules` | (palet) | — |
| De debugger van elke taal in- of uitschakelen, behalve die van Java en Firefox | `debug.toggleAdapter` | (palet) | — |
| Het pad van een adapter instellen | `debug.setAdapterPath` | (palet) | — |
| Een instelling van **Instellingen → Debugging** wijzigen | `debug.changeSetting` | (palet) | — |

De kolom **Emacs-toets** is het standaardsneltoetsenschema van Emacs; **Andere sneltoetsenschema's** geeft
de toetscombinaties die de sneltoetsenschema's van CUA, Sublime Text, VS Code en IntelliJ IDEA koppelen (— waar
geen enkele dat doet). Op macOS gebruiken die meestal ⌘ voor Ctrl; het
[sneltoetsenoverzicht](/keybindings) toont elk sneltoetsenschema, en
[Debuggertoetsen](/docs/keymaps#debugger-keys) vergelijkt ze.

De stapopdrachten zijn ook
knoppen in het venster Debuggen, en de meeste debuggeracties staan in het menu **Uitvoeren**.
Het hoogste niveau daarvan heeft Starten / Hervatten, Main-klasse debuggen, Koppelen, Stoppen, Alles stoppen
en Herstarten. De rest staat in vier submenu's:

- **Starten en koppelen**: Geselecteerde configuratie uitvoeren en debuggen (`run.selectedConfig`, `debug.selectedConfig`), Configuratie
  starten, Compound starten, Compounds bewerken, Aan proces koppelen, Aan extern
  programma koppelen, Aan externe Delve koppelen, Opnieuw koppelen, Core dump openen, Luisteren naar
  Xdebug, Debuggen in browser en Aan browser koppelen.
- **Stappen**: Pauzeren, stappen per regel of per instructie, Slim instappen
  ([Java](/docs/java#stepping-through-java-code)), Uitvoeren tot cursor, Uitvoeren tot
  cursor forceren, Stackframe herstarten, Hier niet in stappen, en Uitvoering opnemen, Stap terug
  en Achterwaarts hervatten.
- **Breakpoints**: Breakpoint in-/uitschakelen en de andere soorten breakpoints (met
  logpoints en getriggerde breakpoints), Breakpoint bewerken, de lijst met breakpoints,
  groepen, exporteren en importeren, Breakpoints dempen, de exception-breakpoints en
  Exception-breakpoint toevoegen.
- **Debugger**: Codewijzigingen toepassen, evalueren, watches, vastgezette waarden,
  hexadecimale waarden, Typerenderers dempen, Exceptie tonen, Debuggeschiedenis, de
  Threads-weergave, Threaddump, Parallelle stacks, de weergaven Geladen bronnen, Modules,
  Disassembly en Geheugen, en Debugadapters bewerken.

## Meer over debuggen

De rest van de debugger heeft eigen pagina's:

- [Debugsessies en koppelen](/docs/debugging-sessions): meerdere sessies tegelijk, launch.json-configuraties, compounds, koppelen aan een draaiend of extern programma, en een core dump openen.
- [Breakpoints](/docs/debugging-breakpoints): regel-, voorwaardelijke, logpoint-, tijdelijke, getriggerde, lambda-, inline, methode-, veld- en exception-breakpoints, en ze beheren, groeperen en delen.
- [Stappen en waarden inspecteren](/docs/debugging-values): stappen, uitvoeren tot de cursor en achterwaarts stappen; de boom Variabelen, watches, expressies evalueren en de manieren om een waarde te bekijken.
- [Threads, geschiedenis en geheugen](/docs/debugging-threads): Debuggeschiedenis, de Threads-weergave, threaddumps, Parallelle stacks, disassembly en geheugen, geladen bronnen en code zonder bestand.
- [Debugadapters en debuggen op afstand](/docs/debugging-adapters): de debugadapter van elke taal installeren, een eigen debugger toevoegen, en debuggen op een externe host, in een container of in WSL.

## Gerelateerde pagina's

Voor het versturen van HTTP-verzoeken vanuit `.http`-bestanden, zie de
[HTTP-client](/docs/http-client). Voor taken van Maven, Gradle, npm, Cargo, Go, sbt,
Mill, Scala CLI, Clojure CLI, Leiningen en Babashka, zie
[Buildtools](/docs/build-tools). De eerste build in een map, met of zonder wrapper,
vraagt je eerst [de map te vertrouwen](/docs/trusted-folders),
omdat de build code uitvoert die de repository levert; alleen voor Go-builds wordt dat niet
gevraagd, omdat `go build` nooit de code van een module uitvoert.
