---
title: Debugsessies en koppelen
description: "Meerdere sessies tegelijk, launch.json-configuraties, compounds, koppelen aan een draaiend of extern programma, en een core dump openen."
source: 7a7b54d225fe
---

Onderdeel van [Debugging](/docs/debugging), dat een sessie start, het venster Debuggen beschrijft en elke debuggeropdracht opsomt.

Naast Starten / Hervatten en **Bestand debuggen** op het huidige bestand kan een sessie
starten vanuit een launch.json-configuratie, een compound, een programma dat al
draait, een externe debugserver of een core dump.

## Meerdere sessies

Editora kan meerdere programma's tegelijk debuggen, elk in een eigen sessie: een
server en zijn client, of een programma en een van zijn tests. Begin met het debuggen van
een ander bestand terwijl een sessie loopt, met F5, **Bestand debuggen** of **Test bij
cursor debuggen**, en Editora vraagt wat het moet doen:

- **Beide debuggen** debugt het nieuwe bestand in een eigen sessie, naast de sessie
  die loopt.
- **Stoppen en debuggen** stopt de sessie en debugt in plaats daarvan het nieuwe bestand.
- **Annuleren** laat alles zoals het is.

![De vraag Een ander bestand debuggen?: main.go wordt gedebugd. shelf_test.go ook debuggen, in een eigen sessie, of main.go stoppen en in plaats daarvan shelf_test.go debuggen? met de knoppen Stoppen en debuggen, Annuleren en Beide debuggen](/screenshots/docs/debug-both-question.png "Een ander bestand debuggen terwijl een sessie loopt, vraagt eerst.")

Terwijl een sessie gepauzeerd is, hervat F5 haar in plaats van te vragen, dus start dan een ander
bestand met **Bestand debuggen** of **Test bij cursor debuggen**. **Beide debuggen** wordt
aangeboden naast een sessie die is gestart: terwijl er een nog bezig is met voorbereiden
(haar build, bijvoorbeeld), heeft de vraag alleen **Stoppen en debuggen** en **Annuleren**.
Vragen om een bestand te debuggen dat een sessie al debugt, start niets: die
sessie wordt getoond, en de statusbalk zegt dat.

Met twee of meer sessies heeft een rij tabbladen boven in het venster Debuggen één
tabblad per sessie, met het bestand (of de test) en de toestand ervan, zoals *main.go ·
onderbroken*. Klik op een tabblad om die sessie te tonen. Elke sessie heeft een eigen console,
aanroepstack, variabelen en [Debuggeschiedenis](/docs/debugging-threads#debug-history). De werkbalk, de
debuggertoetsen, de uitvoeringsregel, inline waarden en tooltips volgen de getoonde
sessie. Een sessie die stopt, wordt vanzelf getoond, zodat je ziet waar ze stopte;
een stop op een [opnamebreakpoint](/docs/debugging-breakpoints#recording-breakpoints) wisselt niet.
Breakpoints, Dempen, exception-breakpoints en hexadecimale waarden gelden voor elke
sessie.

![Het venster Debuggen met twee Go-sessies: tabbladen main.go · onderbroken en TestCheckoutTotals · onderbroken boven de werkbalk, Alles stoppen rechts, en de sessie van de test getoond, gepauzeerd op regel 8 van shelf_test.go met lines en total in Variabelen](/screenshots/docs/debug-sessions.png "Een programma en een van zijn tests, elk in een eigen sessie.")

**Stoppen** stopt de getoonde sessie. **Alles stoppen**, rechts van de tabbladen terwijl
twee of meer sessies lopen, beëindigt ze allemaal; het staat ook in het menu **Uitvoeren** en in
het palet als **Debuggen: Alle sessies stoppen** (`debug.stopAll`). Een sessie die
eindigt, houdt haar tabblad en haar uitvoer, gemarkeerd als *beëindigd*, tot je het tabblad sluit met
het ×, of met **Debuggen: Beëindigde sessie sluiten** (`debug.closeEndedSession`) terwijl
ze getoond wordt. **Debuggen: Debugsessie wisselen…** (`debug.switchSession`) kiest met het
toetsenbord de sessie die getoond wordt. Een venster houdt tot acht sessies bij: daarboven
neemt een nieuwe de plaats in van de oudste beëindigde.

Een [launch.json-configuratie](#launchjson-configurations) die wordt gestart terwijl een
sessie loopt, wordt ernaast gedebugd, zoals in VS Code, zonder te vragen. Een
[compound](#compounds) start meerdere programma's samen, en de
[subprocessen](/docs/python#debugging) van een Python-programma krijgen eigen sessies.

## launch.json-configuraties

**Debuggen: Configuratie starten…** (`debug.startConfiguration`, in **Uitvoeren ▸ Starten
en koppelen**) toont de configuraties van de `.vscode/launch.json` van het project, of
van de dichtstbijzijnde boven het actieve bestand, en de [compounds](#compounds) ervan, en
start degene die je kiest zoals VS Code dat zou doen. Een configuratie die wordt gestart terwijl een
sessie loopt, wordt ernaast gedebugd, in een eigen sessie
([Meerdere sessies](#several-sessions)). Typ om de lijst te filteren; de configuratie die je het laatst startte, staat
bovenaan. Zonder `launch.json` zegt de statusbalk dat.

| `type` | Debugger |
| --- | --- |
| `lldb`, `codelldb` | CodeLLDB, voor Rust, C of C++. Het veld `cargo` ervan voert eerst Cargo uit en debugt het programma dat Cargo bouwde |
| `gdb` | De eigen debugadaptermodus van GDB (GDB 14 of nieuwer); koppelt via `pid` |
| `cppdbg` | GDB, of CodeLLDB als `MIMode` gelijk is aan `lldb`; koppelt via `processId` |
| `go` | Delve, met `exec` voor een programma dat je zelf hebt gebouwd; `"mode": "remote"` met een `port` koppelt aan een headless Delve ([Koppelen aan een extern Go-programma](#attach-to-a-remote-go-program)) |
| `debugpy`, `python` | debugpy; een attach maakt verbinding met het `connect`-adres ervan |
| `node`, `pwa-node` | vscode-js-debug; een attach maakt verbinding met het `address` en de `port` ervan |
| `java` | de Java-debugger: `mainClass`, `projectName`, `args`, `vmArgs`, `cwd` en `env`; hij kan niet koppelen (gebruik [Debuggen: Koppelen](/docs/debugging#commands-and-menus)) |
| `coreclr` | netcoredbg, waarbij `program` de gebouwde assembly is; koppelt via `processId` |
| `rdbg` | rdbg, met `useBundler` voor `bundle exec`; een attach maakt verbinding met een lokale `debugPort` |
| `php` | PHP Debug; zonder `program` luistert het naar Xdebug |
| `bashdb` | Bash Debug, dat een script onder bashdb start; het kan niet koppelen |
| `lua-local` | [Local Lua Debugger](/docs/lua#debugging), dat zijn `program` (`lua` en `file`) start met zijn `args`; het kan niet koppelen |
| `PowerShell` | [PowerShell Editor Services](/docs/powershell#debugging), dat een `script` (een bestand of een opdracht) start met zijn `args`; het kan niet koppelen |
| `chrome`, `msedge`, `pwa-chrome`, `pwa-msedge` | vscode-js-debug dat een [browser](/docs/javascript-typescript#debugging-in-a-browser) aanstuurt: een launch heeft een `url` of een `file` nodig; een attach maakt verbinding met de `port` ervan |
| `firefox` | vscode-firefox-debug dat [Firefox](/docs/javascript-typescript#debugging-in-a-browser) aanstuurt, gestart of gekoppeld |
| `mix_task` | [ElixirLS](/docs/elixir#debugging), dat een Mix-`task` uitvoert met zijn `taskArgs`; het kan niet koppelen |

Een [eigen debugadapter](/docs/debugging-adapters#debug-adapters-of-your-own) wordt ook via zijn
`type` gebruikt. Elk ander type, zoals `dotnet` van C# Dev Kit of `dart` van de
Dart-extensie, wordt met een bericht geweigerd; Dart en Flutter starten in plaats daarvan vanuit
[Starten / Hervatten](/docs/dart#debugging).

Het bestand wordt gelezen zoals VS Code het leest: commentaar en komma's aan het eind zijn toegestaan,
en de delen `linux`, `osx` en `windows` van een configuratie gelden op dat systeem,
samengevoegd met de rest (een `env` in beide heeft de variabelen van beide). Een
`envFile` (`.env`-syntaxis) wordt gelezen als de sessie start, na de
`preLaunchTask`, en de variabelen ervan worden aan `env` toegevoegd, die wint waar beide
dezelfde noemen, welke debugger de configuratie ook draait. Een `attach`-configuratie
voor Python of Node.js wordt verstuurd zoals ze geschreven is, dus de
`pathMappings`, `localRoot`/`remoteRoot`, `justMyCode` of `skipFiles` ervan gelden.

- **Variabelen:** `${workspaceFolder}`, `${file}` en de rest van de `${file…}`-familie,
  `${relativeFile}`, `${lineNumber}`, `${selectedText}`, `${env:NAME}`,
  `${userHome}` en `${pathSeparator}` worden ingevuld. `${input:id}` vraagt
  eenmaal per start om zijn waarde, als lijst om uit te kiezen (`pickString`) of als prompt
  (`promptString`), voordat er iets draait. `${command:…}` en `${config:…}` noemen
  de eigen opdrachten en instellingen van VS Code, dus die worden met een bericht geweigerd.
- **`preLaunchTask`:** een taak uit `.vscode/tasks.json` die een `shell`- of
  `process`-opdracht is, draait eerst, in de Debug-console, nadat Editora de
  bewerkte bestanden van de map heeft opgeslagen. De opdracht is de eigen code van de map, dus in een map
  die je niet hebt vertrouwd, vraagt hij je eerst
  [de map te vertrouwen](/docs/trusted-folders), met de naam van de opdracht;
  weigeren voert niets uit. **Herstarten** voert de taak opnieuw uit. Ze draait in de
  map die haar `options.cwd` noemt, met haar `options.env`, en ook om een `${input:…}`
  die ze gebruikt, wordt gevraagd. Elk ander soort taak, of een met `dependsOn`,
  wordt niet uitgevoerd: de statusbalk zegt dat je hem eerst zelf moet uitvoeren. Een
  achtergrondtaak (`isBackground`, een watcher of een server) evenmin, want die eindigt nooit:
  start hem zelf en start dan de sessie.
- **`postDebugTask`:** een taak uit `tasks.json`, van dezelfde soorten, die draait
  als de sessie eindigt, in de Debug-console na de uitvoer van het programma.
  **Herstarten** voert hem uit vóór de `preLaunchTask` en de nieuwe start, zoals VS Code
  doet, en start opnieuw, ook als de taak mislukt.
- **`serverReadyAction`:** Editora houdt de uitvoer van het programma in de gaten voor het
  adres van de server, en de eerste keer dat het dat ziet, opent het het adres of
  debugt het:

  ```json
  {
    "name": "Server", "type": "node", "request": "launch",
    "program": "${workspaceFolder}/server.js",
    "serverReadyAction": { "action": "debugWithChrome", "killOnServerStop": true }
  }
  ```

  - `pattern`: een reguliere expressie waarnaar in elke regel uitvoer wordt gezocht, zonder
    op hoofdletters te letten, met de kleurcodes eruit gehaald. Het is `listening on.* (https?://\S+|[0-9]+)`
    als je het weglaat, wat overeenkomt met "listening on port 3000" en
    "Now listening on: https://localhost:5001".
  - `uriFormat`: het adres dat gemaakt wordt van wat de eerste groep van het patroon ving,
    met `%s` op de plaats daarvan. Een poortnummer geeft `http://localhost:%s` en
    een adres geeft zichzelf. Een patroon zonder groep gebruikt `uriFormat` zoals het is.
  - `action`: `openExternally` (de standaard) opent het adres in je
    browser. `debugWithChrome` en `debugWithEdge` openen het in Chrome of Edge
    onder de debugger, in een sessie naast die van de server, met `webRoot`
    (de werkruimtemap, tenzij je die instelt) voor de scripts van de pagina.
    `startDebugging` start een andere configuratie: die met de naam `name`, of
    die als `config` is opgegeven.
  - `killOnServerStop`: als de sessie van de server eindigt, stopt de sessie die het
    adres startte ook.

  De Debug-console zegt wat er met het adres is gedaan. De uitvoer van het programma
  wordt alleen in de Debug-console in de gaten gehouden: een programma dat je in een Terminal-tabblad uitvoert
  ([programma-invoer](/docs/debugging#program-input-in-the-debug-console)), wordt niet gevolgd.

## Compounds

Een compound start meerdere configuraties samen, elk in een eigen
sessie ([Meerdere sessies](#several-sessions)), in de volgorde waarin hij ze noemt: een
server en zijn client, bijvoorbeeld. Hij komt uit de `.vscode/launch.json` van het project,
of uit de eigen opgeslagen uitvoerconfiguraties van het project.

Een **launch.json-compound** is een `compounds`-item, gelezen zoals VS Code het leest.
**Debuggen: Configuratie starten…** toont hem naast de configuraties, als
*compound · 2 configuraties*:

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

- `configurations`: de configuraties die hij start, op naam.
- `preLaunchTask`: een taak die één keer draait, vóór alle configuraties. De eigen
  `preLaunchTask` van elke configuratie draait nog steeds vóór die configuratie.
- `stopAll`: één sessie van de compound stoppen, stopt ze allemaal.

Om een `${input:…}` die meerdere van zijn configuraties gebruiken, wordt één keer gevraagd. Als een
compound een configuratie noemt die niet in het bestand staat, start er niets, en de
statusbalk noemt de ontbrekende.

Een **compound van uitvoerconfiguraties** debugt de opgeslagen
[uitvoerconfiguraties](/docs/run-debug#run-configurations) van het project samen. **Debuggen: Compounds
bewerken…** (`debug.editCompounds`, in **Uitvoeren ▸ Starten en koppelen**) opent het
venster **Compounds**: de compounds van het project links en, voor de
geselecteerde, de **Naam**, de **Uitvoerconfiguraties om samen te debuggen** om aan te vinken,
en **Eén stoppen stopt ze allemaal**. **Toevoegen** (`debug.addCompound`) maakt een compound, **Verwijderen**
verwijdert hem, en **Debuggen** start hem. Elke wijziging wordt meteen opgeslagen,
met het project. De aangevinkte configuraties starten in de volgorde waarin de
uitvoerconfiguraties staan, elk gedebugd zoals **Debuggen: Uitvoerconfiguratie…**
haar debugt, dus elk moet van een soort zijn die kan worden gedebugd (zie
[Wat een configuratie kan starten](/docs/run-debug#what-a-configuration-can-launch)).

![Het venster Compounds: een compound met de naam Server and worker links; rechts de Naam, de lijst Uitvoerconfiguraties om samen te debuggen met API server en Restock worker aangevinkt en Web client en Price check niet, Eén stoppen stopt ze allemaal aangevinkt, en de knoppen Toevoegen, Verwijderen, Debuggen en Sluiten](/screenshots/docs/debug-compounds.png "Een compound van twee opgeslagen uitvoerconfiguraties, gemaakt in Debuggen: Compounds bewerken….")

**Debuggen: Compound starten…** (`debug.startCompound`, in **Uitvoeren ▸ Starten en koppelen**) toont
beide soorten, die van het project eerst. Typ om te filteren; **Nieuwe compound…**, als laatste in
de lijst, opent het venster Compounds op een nieuwe.

De sessies van een compound bouwen tegelijk. Als de compound ze
allemaal stopt, stopt **Stoppen** in een van zijn sessies elke sessie die nog loopt.
**Alles stoppen** stopt elke sessie, compound of niet, en een programma dat vanzelf
eindigt, beëindigt alleen zijn eigen sessie.

## Aan proces koppelen

**Debuggen: Aan proces koppelen…** (`debug.attachToProcess`, in **Uitvoeren ▸ Starten en
koppelen**) toont de Java-, Node.js-, Python-, Go-, Rust-, C- en C++-programma's
die op deze machine onder jouw gebruiker draaien, zodat je aan een ervan kunt koppelen zonder het adres te typen.
Het is ook de laatste rij, *Een programma op deze machine…*, van de
[koppellijst](/docs/java#starting-a-java-session) die een Java-bestand toont zodra het project
al eens gekoppeld heeft. Typ om de lijst te filteren. Programma's die op een
debugger wachten, staan bovenaan:

- een **JVM** die is gestart met de JDWP-agent als server op een vaste poort, zoals
  `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005` (of
  `-Xrunjdwp:…`). Aan een JVM die is gestart met `server=n` of `address=0`, kan niet
  worden gekoppeld;
- een **Node.js** die is gestart met `--inspect`, `--inspect-brk` of `--inspect-wait`
  (poort 9229, tenzij een andere wordt genoemd);
- een **Python**-programma dat onder debugpy is gestart met
  `python -m debugpy --listen 5678 app.py`;
- elk **Go**-programma, op Linux en macOS. Delve koppelt eraan via het proces-id,
  dus er is geen vlag nodig; Editora herkent een Go-programma door het
  uitvoerbare bestand te lezen;
- een **Rust**-, **C**- of **C++**-programma dat met debuginformatie is gebouwd, op
  Linux. CodeLLDB koppelt eraan via het proces-id. Editora onderscheidt een Rust-programma
  van een C- of C++-programma, dat als *Native (C, C++)* wordt getoond, door het
  uitvoerbare bestand te lezen. Een programma dat zonder debuginformatie is gebouwd, staat er niet in.

Elke rij noemt de hoofdklasse, jar, het script of het programma en het proces-id, en
daaronder het soort programma en waar het luistert, zoals *Java · luistert
op localhost:5005*, *Go · Delve koppelt via proces-id* of *Native (C, C++) ·
CodeLLDB koppelt via proces-id*. Een programma van deze soorten dat zonder debuggen is gestart, staat
er ook in, met waarmee je het in plaats daarvan moet starten: *niet gestart voor debuggen
(start het met --inspect)*. Zo'n rij kiezen zegt hetzelfde in de statusbalk
en koppelt niets. Als geen van deze programma's draait, zegt de lijst dat.

![De lijst Aan proces koppelen boven Main.java: com.example.inventory.InventoryServer (pid 11), Java · luistert op localhost:5005; server.js (pid 13), Node.js · luistert op localhost:9229; worker.py (pid 15), Python · luistert op localhost:5678; daarna com.example.inventory.ReportJob (pid 12) en watch.js (pid 14), niet gestart voor debuggen, elk met waarmee je het moet starten](/screenshots/docs/debug-attach-to-process.png "Aan proces koppelen: programma's die op een debugger wachten, staan bovenaan, daarna de programma's die zonder debuggen zijn gestart.")

Een luisterend programma kiezen koppelt de juiste debugger eraan en opent het
venster Debuggen. **Stoppen** ontkoppelt: het programma blijft draaien, en je kunt
opnieuw koppelen.

- **Java** koppelt zoals [Koppelen aan draaiend programma](/docs/java#starting-a-java-session)
  doet, via een Java-bestand van het project van het programma: het actieve tabblad als dat
  er een is, anders het eerste open Java-tabblad. Zonder open Java-bestand vraagt de statusbalk
  je er een te openen, omdat de debugger de klassen van het programma
  daarmee vindt. Het adres wordt aan de koppellijst van het project toegevoegd, zodat
  **Debuggen: Opnieuw koppelen** ernaar teruggaat.
- **Node.js** koppelt via vscode-js-debug, zoals
  [Koppelen aan een draaiend programma](/docs/javascript-typescript#debugging) doet.
- **Python** maakt verbinding met debugpy binnen het programma, dus Editora heeft geen
  eigen debugpy nodig. Aan een programma dat alleen op een ander netwerkadres van
  deze machine luistert, niet op `localhost`, kan nog niet worden gekoppeld.
- **Go** koppelt [Delve](/docs/go#debugging) aan het proces, met de breakpoints
  van de Go-bestanden van het project. Op Linux mag een debugger alleen aan een programma koppelen dat hij
  niet zelf startte als `kernel.yama.ptrace_scope` 0 is, wat veel
  distributies niet als standaard hebben; `sudo sysctl kernel.yama.ptrace_scope=0`
  stelt het in tot de volgende herstart. Niet op Windows.
- **Rust, C en C++** koppelen [CodeLLDB](/docs/rust#debugging) aan het proces via
  het proces-id. Dezelfde instelling `ptrace_scope` geldt. Een macOS-programma bewaart zijn debuginformatie
  buiten het uitvoerbare bestand, dus het staat daar niet in de lijst.

## Koppelen aan een extern programma

**Debuggen: Aan extern programma koppelen…** (`debug.attachRemote`, ook in **Uitvoeren ▸
Starten en koppelen**) debugt een C-, C++- of Rust-programma dat op een andere
machine, in een container of op een board onder een debugserver draait: start het daar
met `gdbserver :2345 ./app` (of `lldb-server gdbserver :2345 ./app`). Editora
vraagt om het adres van de server, zoals `board:2345` (alleen een poort betekent deze
machine), en dan om het programma hier: dezelfde build, met zijn debugsymbolen,
zodat de debugger de functies en bronregels ervan kent. Ten slotte, als het programma
daar in een andere map werd gebouwd, zoals `/build/app` in een container,
geef je die map op, en laat je het leeg als de paden hetzelfde zijn: de debugger
koppelt die map dan aan je project (of de map van het programma) zodat je breakpoints
binden en elke stop het bestand hier opent. De antwoorden worden de volgende keer
opnieuw aangeboden.

C en C++ koppelen met de debugger die daarvoor is gekozen op **Instellingen →
Debugging** (CodeLLDB of GDB); Rust met CodeLLDB. De server houdt het
programma vast vóór zijn eerste instructie: Editora laat het doorlopen tot je
breakpoints in plaats van die stop te tonen. **Stoppen** beëindigt het programma, en de
server ermee.

Een [launch.json](#launchjson-configurations)-configuratie `cppdbg` met
`miDebuggerServerAddress`, of een `gdb`-attach met een `target`, koppelt op dezelfde
manier, zoals in VS Code. De `sourceFileMap` ervan koppelt de mappen, met GDB en met
CodeLLDB (een `lldb`-configuratie heeft de eigen `sourceMap` van CodeLLDB):

```json
"sourceFileMap": { "/build/app": "${workspaceFolder}" }
```

## Koppelen aan een extern Go-programma

**Debuggen: Aan externe Delve koppelen…** (`debug.attachRemoteGo`, ook in **Uitvoeren ▸
Starten en koppelen**) debugt een Go-programma dat onder de headless
server van Delve draait op een andere machine, in een container of op deze. Start het daar met:

```sh
dlv debug --headless --listen=:2345 --accept-multiclient ./cmd/app
```

`dlv exec --headless … ./app` draait een binary die je hebt gebouwd (met
`-gcflags="all=-N -l"` voor het beste stappen), en
`dlv attach --headless … <pid>` neemt een programma dat al draait. Editora vraagt om het
adres van de server, zoals `box:2345` (alleen een poort betekent deze machine). Als het
programma daar vanuit een andere map werd gebouwd, zoals `/app` in een
container, geef je die map daarna op, en laat je het leeg als de paden hetzelfde
zijn: Delve koppelt dan de bestanden van je project aan die map en terug, zodat je
breakpoints binden en elke stop het bestand hier opent. Beide antwoorden worden de volgende keer
opnieuw aangeboden. Editora heeft hiervoor geen eigen Delve nodig: het praat met
de server.

Delve laat het programma wachten tot je koppelt; daarna loopt het door tot je
breakpoints. **Stoppen** haalt je breakpoints weg, laat het programma doorlopen en
ontkoppelt. Met `--accept-multiclient` blijft de server bestaan, zodat je later opnieuw
kunt koppelen; zonder die optie eindigt de server als je stopt, en beëindigt hij een programma dat hij
startte (`dlv debug`, `dlv exec`) mee.

Een [launch.json](#launchjson-configurations)-configuratie `go` met
`"mode": "remote"`, een `port` en, als het niet deze machine is, een `host`,
koppelt op dezelfde manier, zoals in VS Code; de `substitutePath` ervan koppelt de mappen:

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

## Een core dump openen

**Debuggen: Core dump openen…** (`debug.openCoreDump`, ook in **Uitvoeren ▸ Starten en
koppelen**) opent het corebestand dat een gecrasht **Go**-, **C**-, **C++**- of **Rust**-programma
achterliet, of een dat met `gcore` is gemaakt, zoals GoLand en CLion doen. Kies
het corebestand; op Linux staat het programma waarvan het het geheugen is in de
core vermeld, dus Editora vindt het. Anders, of als het programma sindsdien is verplaatst,
vraagt Editora ook om het programma. Een Go-core opent in [Delve](/docs/go#debugging),
de andere in [CodeLLDB](/docs/rust#debugging).

De sessie opent gestopt waar het programma crashte, met het signaal op de
statusregel van het venster Debuggen, zoals *Coredump: SIGSEGV…*. De stop toont het
eerste frame in de eigen code van het programma, niet het frame van de runtime of de C-bibliotheek
dat het signaal gaf, dus de regel die als crash wordt getekend, is jouw regel. Elke
thread is er, met zijn aanroepstack en variabelen, en
[evalueren](/docs/debugging-values#evaluating-expressions), [watches](/docs/debugging-values#watches), de
[Threads-weergave](/docs/debugging-threads#threads-view) en [Threaddump](/docs/debugging-threads#thread-dump) werken zoals bij elke
stop.

Een core is het geheugen van een programma dat is beëindigd, dus het kan niet draaien: Hervatten,
de stappen, Uitvoeren tot cursor, Naar regel springen, Stackframe herstarten en Thread hervatten zijn
uitgeschakeld, en hun tooltips en het opdrachtpalet zeggen waarom. Een
[launch.json-configuratie](#launchjson-configurations) die een core opent, zoals
`"mode": "core"` van Delve, wordt op dezelfde manier behandeld.
