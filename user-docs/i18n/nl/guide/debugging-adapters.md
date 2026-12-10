---
title: Debugadapters en debuggen op afstand
description: "De debugadapter van elke taal installeren, een eigen debugger toevoegen, en debuggen op een externe host, in een container of in WSL."
source: d94fc307fdb8
---

Onderdeel van [Debugging](/docs/debugging), dat een sessie start, het venster Debuggen beschrijft en elke debuggeropdracht opsomt.

Waar elke debugger vandaan komt, hoe je een eigen debugger toevoegt, en hoe je een
programma debugt op een andere machine, in een container of in WSL.

## Adapters installeren

Adapters worden niet meegeleverd. De kaarten van de meeste talen op **Instellingen → Debugging**
hebben een knop **Installeren…** die wat ontbreekt downloadt naar je configuratiemap:
voor Java en Python de adapter samen met de taalserver ervan. Dezelfde
installaties zijn drie opdrachten in het palet:

| Opdracht | Installeert | Heeft nodig |
| --- | --- | --- |
| **Installeren: Java-taalondersteuning** (`install.javaSupport`) | jdtls en de java-debug-plug-in van Microsoft | `tar`, en een JDK om `jdtls` te draaien |
| **Installeren: Python-taalondersteuning (Pyright, debugpy)** (`install.pythonSupport`) | Pyright en debugpy | Python met `pip` voor debugpy; Node.js met `npm` voor Pyright |
| **Installeren: TypeScript-/JavaScript-taalondersteuning (Node.js)** (`install.jsSupport`) | `typescript-language-server` 5.3.0 met TypeScript 5.9.3, en vscode-js-debug v1.117.0 | Node.js met `npm`, en `tar` |

De kaarten Java en Python op de pagina **Instellingen → Debugging** hebben dezelfde
knop **Installeren…**; **Installeren…** op de kaart JavaScript installeert alleen
vscode-js-debug. **Installeren…** op de kaart **Go (Delve)** voert `go install` uit voor
Delve, die op de kaart **Rust, C en C++ (CodeLLDB)** downloadt CodeLLDB, die op de kaart **C#
(netcoredbg)** downloadt netcoredbg, die op de kaart **Ruby (rdbg)** voert
`gem install` uit voor de debug-gem, die op de kaart **PHP (Xdebug)** downloadt PHP
Debug, die op de kaart **Bash (bashdb)** downloadt Bash Debug met een eigen bashdb, die op de kaart
**Lua (local-lua-debugger)** downloadt Local Lua Debugger, die op de kaart
**Firefox (vscode-firefox-debug)** downloadt vscode-firefox-debug, en
die op de kaart **Elixir (ElixirLS)** downloadt ElixirLS. De debugger van Dart wordt meegeleverd met
de Dart-SDK, en die van PowerShell (PowerShell Editor Services) installeer je
zelf, dus die twee kaarten hebben geen Installeren…. Zie
[Go debuggen](/docs/go#debugging), [Rust debuggen](/docs/rust#debugging),
[C# debuggen](/docs/csharp#debugging), [Ruby debuggen](/docs/ruby#debugging),
[PHP debuggen](/docs/php#debugging), [Bash debuggen](/docs/shell#debugging),
[Lua debuggen](/docs/lua#debugging), [Dart debuggen](/docs/dart#debugging),
[Debuggen in Firefox](/docs/javascript-typescript#debugging-in-a-browser),
[Elixir debuggen](/docs/elixir#debugging) en
[PowerShell debuggen](/docs/powershell#debugging). Een installatie haalt alleen op wat ontbreekt. Als de
runtime van één tool ontbreekt, worden de andere toch geïnstalleerd en noemt de statusbalk de tool
die wacht (debugpy installeert bijvoorbeeld zonder Node.js). Als Python geen
`pip` heeft, zegt de foutmelding dat. Nadat een debugger is geïnstalleerd terwijl debuggen uit staat, zegt de
statusbalk waar je het aanzet.

Editora installeert die runtimes niet voor je. Een gedownloade server of adapter
wordt gecontroleerd tegen een vastgelegde SHA-256 of de hash die de uitgever ervan opgeeft (Open VSX
voor de java-debug-plug-in), en een die niet overeenkomt, wordt niet geïnstalleerd. Hij
wordt uitgepakt naast de geïnstalleerde versie en vervangt die pas als hij
compleet is, dus een mislukte installatie laat de werkende versie staan.

Om een adapter in plaats daarvan met de hand te installeren, heeft de repository van Editora een hulpscript
voor elk:

- **Java**: de java-debug-plug-in van Microsoft (bovenop `jdtls`),
  `scripts/install-java-debug.sh`. Als je `jdtls`-distributie java-debug al
  meelevert en zelf laadt (die van Homebrew doet dat), merkt Editora dat op en heeft het
  geen tweede kopie nodig.
- **Python**: `debugpy`, `scripts/install-debugpy.sh`.
- **JavaScript**: vscode-js-debug, `scripts/install-js-debug.sh`.

**Instellingen → Debugging** toont de kaart van één taal tegelijk: kies die bij
**Taal**, onder **Debuggen inschakelen (DAP)**. De kaarten die alle talen
delen, volgen daarna. Een zoekopdracht in Instellingen negeert die keuze en toont de
overeenkomende instellingen van elke taal.

De kaart van elke taal heeft een regel **Gedetecteerd**, bijvoorbeeld
*debugpy: gevonden (/usr/bin/python3)* (de interpreter die debugpy heeft) of
*js-debug: niet gevonden*, ook als het debuggen van die taal uitgeschakeld is.
Elke kaart behalve die van Python heeft ook het padveld van de adapter met **Bladeren…** (C
en C++ gebruiken het CodeLLDB-pad van Rust, of het **GDB-pad**), en elke kaart behalve die van
Java een schakelaar die het debuggen van die taal
in- of uitschakelt. Terwijl **Debuggen inschakelen (DAP)** uit staat, zijn de kaarten grijs en
zegt een opmerking dat je het moet aanzetten. Python heeft daar geen padveld: debugpy draait onder
een Python-interpreter, en de **Python-interpreter (terugval voor Uitvoeren, Debuggen en
codeanalyse)** staat op de kaart Python van **Instellingen → LSP**, die
bewerkbaar blijft als debuggen uit staat. Het is de Python die wordt gebruikt als een project geen
eigen interpreter heeft, en degene die debugpy draait als de
interpreter van het project het niet kan importeren. Een link boven aan de pagina Debugging leidt
daarheen.

![De taalkiezer van Instellingen → Debugging ingesteld op Go (Delve), en daaronder de kaart Go (Delve): Go-debugging inschakelen (Delve) aan, een leeg padveld Pad van Delve (dlv) met Bladeren…, en Gedetecteerd dlv: gevonden (/home/ada/go/bin/dlv) met de knop Installeren die Geïnstalleerd toont](/screenshots/docs/debug-settings-go.png "De kaart Go: Delve gevonden waar go install het neerzet.")

![De taalkiezer van Instellingen → Debugging open, met Java, Python, JavaScript (Node.js), Go (Delve), Rust, C en C++ (CodeLLDB), C# (netcoredbg), Ruby (rdbg), PHP (Xdebug), Bash (bashdb), Dart en Flutter, Lua (local-lua-debugger), Firefox, Elixir (ElixirLS) en PowerShell (PowerShell Editor Services), met C# gekozen; erachter de kaart C# (netcoredbg) met de schakelaar om in te schakelen, het padveld van netcoredbg en een knop Installeren…](/screenshots/docs/debug-settings-languages.png "Eén taal tegelijk: de taalkiezer toont elke taal met een debugger.")

## Eigen debugadapters

Elk programma dat het Debug Adapter Protocol spreekt, kan in Editora debuggen, zoals
`lldb-dap` of de eigen debugger van een taal. **Debuggen: Debugadapters bewerken**
(`debug.editCustomAdapters`, in **Uitvoeren ▸ Debugger**) opent
`debug-adapters.json` in je [configuratiemap](/docs/configuration#config-directory),
de eerste keer geschreven met een voorbeeld met commentaar. Elke adapter geeft op:

- `type`: de naam die een launch.json-configuratie ervoor gebruikt. Dat kan niet een van
  de typen zijn die Editora zelf afhandelt, zoals `lldb`, `node`, `chrome` of
  `bashdb`; voor een adapter die er een noemt, zegt de statusbalk dat.
- `command`: het programma en zijn argumenten, als lijst.
- `transport`: hoe Editora ermee praat: `stdio` (de standaard), `port` (Editora
  kiest een vrije poort en zet die waar de opdracht `{port}` zegt), of `announce`
  (de adapter drukt de poort af waarop hij luistert; `announce` is een patroon waarvan
  de eerste groep de poort is).
- `languages`: de bestandstypen die F5 ermee debugt, zoals `["zig"]`.
- `name` en `adapterID`, optioneel.
- `launch`: wat F5 ernaar stuurt, met de variabelen van VS Code ingevuld. Een adapter
  zonder deze sleutel wordt alleen vanuit een launch.json-configuratie gestart.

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

Een [vertrouwd](/docs/trusted-folders) project kan eigen adapters meebrengen in
`.editora/debug-adapters.json`; die vervangen de jouwe van hetzelfde type. Een item
dat niet kan worden gelezen, wordt in de statusbalk genoemd, en de andere werken nog steeds.

## Debuggen op een externe host

Een bestand in een [externe map](/docs/remote) wordt op zijn host gedebugd, als die
host [opdrachten mag uitvoeren](/docs/remote#allowing-a-host-to-run-commands), met
breakpoints, stappen, variabelen en de aanroepstack zoals voor een lokaal bestand.
Breakpoints van een extern bestand blijven bewaard bij opnieuw verbinden. Extern is in bèta.

- **Python** draait debugpy op de host, die daar een eigen exemplaar van nodig heeft
  (`pip install debugpy`). Het programma zelf draait daar zoals Uitvoeren het draait: onder
  de virtuele omgeving van het project op de host, anders onder **Python voor
  uitvoeren en tests** van de host, met de projectmap en `src/` in `PYTHONPATH`. debugpy
  draait onder **Python voor debuggen** van de host. De uitvoer van het programma komt in de
  Debug-console aan, maar het kan daar geen getypte invoer lezen.
- **JavaScript** draait vscode-js-debug en `node` op de host, vanuit de
  pakketmap van het script daar, zoals Uitvoeren doet. De uitvoer van het programma komt in de
  Debug-console aan, maar het kan daar geen getypte invoer lezen.
- **Java** in een Maven- of Gradle-project gaat via de `jdtls` van de host: Debuggen,
  Main-klasse debuggen, Koppelen (waarbij `localhost` de host is), Test debuggen, en een
  opgeslagen configuratie. Editora kopieert zijn java-debug-plug-in naar
  `~/.cache/editora` op de host. Een Java-bestand buiten een project wordt op
  de host gecompileerd voor de debugger.

De locaties van de adapters kunnen per host worden ingesteld in Instellingen → Extern (**Python voor
debuggen**, **JavaScript-debugger (vscode-js-debug)**, **Node.js**,
**jar van de java-debug-plug-in**). Andere
talen kunnen nog niet op een host worden gedebugd.

Een Java-configuratie die op een [deployment](/docs/deployments#debugging-on-a-deployment) draait,
wordt ook op de host ervan gedebugd: het programma start daar en de debugger koppelt
via een tunnel, met breakpoints in de lokale bestanden.

## Debuggen in een container of WSL

Een project waarvan de tools [in een container draaien](/docs/remote#tools-in-a-container)
of [in een WSL-distributie](/docs/remote#tools-in-wsl-windows), wordt daar gedebugd,
zoals op een externe host: Python met de debugpy die daar is geïnstalleerd (het programma onder
de virtuele omgeving van het project daar, zoals Uitvoeren die gebruikt), JavaScript met
vscode-js-debug en `node` daar, en Java via de jdtls die daar draait, met
de java-debug-plug-in van Editora gekopieerd naar `~/.cache/editora`. Een Java-bestand buiten
een project wordt daar gecompileerd voor de debugger. De poort van de debugger binnenin wordt
van hieruit bereikt, wat het netwerk van de container ook is, via een relay die
`nc`, `bash` of `python3` binnenin nodig heeft (zie
[Poorten en debuggers](/docs/remote#ports-and-debuggers)). Containers en WSL
maken deel uit van [Extern](/docs/remote), dat in bèta is.
