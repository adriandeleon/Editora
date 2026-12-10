---
title: Shell & Bash
description: "De Bash-taalserver, ShellCheck en shfmt, shellscripts uitvoeren, en Bash debuggen."
source: b5d240838eca
---

Shellscripts krijgen code-intelligentie van `bash-language-server` met ShellCheck en shfmt, draaien vanuit de marge, en Bash-scripts debuggen met bashdb. Wat alle talen delen, staat op de pagina's over [taalservers](/docs/lsp), [uitvoeren](/docs/run-debug) en [debuggen](/docs/debugging).

## Taalserver

Shellscripts gebruiken **bash-language-server** (`bash-language-server start`).
Hij bedient `.sh`-, `.bash`-, `.zsh`-, `.ksh`-, `.mksh`-, `.command`- en `.bats`-bestanden,
shell-dotfiles zoals `.bashrc` en `.profile`, bestanden waarvan de shebang
een shell noemt, en elk bestand met een regel `# shellcheck shell=bash` (of `sh`, `dash`,
`ksh`) bovenaan, zoals een gesourcet `.inc`-bestand. Een `PKGBUILD` is ook een
shellscript; de `pkgname`, `pkgver` en andere makepkg-variabelen ervan worden niet
gemeld als ongebruikt (SC2034) of niet ingesteld (SC2154).

Als taalservers uit staan (Instellingen → LSP), vraagt het eerste shellscript dat een venster
opent **Code-intelligentie voor shellscripts inschakelen?** met **Inschakelen** en
**Niet nu**, één keer per venster, zoals het [aanbod voor Python](/docs/python#language-server).

Opstartbestanden van zsh (`.zshrc`, `.zshenv`, `.zprofile`, `.zlogin`, `.zlogout`)
worden niet op de Bash-server geopend. ShellCheck heeft geen zsh-modus en zou
fouten melden in geldige zsh, dus deze bestanden krijgen kleuring en vouwen maar geen
taalserver. Een zsh-script (een `.zsh`-bestand, een zsh-shebang of een regel
`# shellcheck shell=zsh`) blijft op de server voor aanvulling, hover en
symbolen, maar niets lint het: de fout "only supports sh/bash" van ShellCheck wordt
verborgen, en de probleemteller zegt **Niet gecontroleerd: ShellCheck heeft geen zsh-modus**.

Scripts buiten elke Git-repository (in `~/bin`, `/etc` of een losse map)
delen één Bash-server per venster, die op de achtergrond geen andere scripts
leest.

### De Bash-server installeren

**Installeren** op de banner, in Instellingen → LSP of in Doctor installeert
bash-language-server **5.8.1** met npm, de versie waarmee Editora is getest,
samen met ShellCheck en shfmt als die ontbreken. Er is **Node.js
20 of nieuwer** voor nodig; met een oudere Node.js stopt de installatie en zegt welke versie
ze heeft gevonden. De rij **Bash / Shell** van Doctor toont de geïnstalleerde versie en waarschuwt,
met **Bijwerken**, als die ouder is dan 5.7. Een Bash-opdracht die je in Instellingen hebt ingesteld
en die niet wordt gevonden, krijgt een banner die Instellingen opent in plaats van een installatie.

bash-language-server is een Node.js-programma. Wanneer Editora start op een plek waar `node`
niet in het `PATH` staat (vanuit een desktopstarter, zonder de setup van nvm), kan de server
niet starten: Doctor zegt dat de server Node.js nodig heeft, en zijn knop **Taalservers
opnieuw starten** probeert het opnieuw zodra dat is opgelost.

### ShellCheck en shfmt

De Bash-server vindt problemen met **ShellCheck** en maakt op met **shfmt**.
Zonder ShellCheck krijgt een script geen diagnostiek; zonder shfmt verandert **Document
opmaken** niets. Editora toont of elk ervan aanwezig is:

- De kaart **Bash / Shell** in **Instellingen → LSP** heeft voor elk een opdrachtveld en een
  regel Gedetecteerd, bijvoorbeeld *ShellCheck: gevonden (/usr/bin/shellcheck)*
  of *shfmt: niet gevonden*.
- [Doctor](/docs/doctor) heeft een rij **ShellCheck** en een rij **shfmt**
  onder de Bash / Shell-server.
- Een script openen wanneer de server is geïnstalleerd maar ShellCheck of shfmt niet,
  toont een banner die zegt wat je mist (*ShellCheck en shfmt zijn niet
  geïnstalleerd — shellscripts krijgen geen problemen of opmaak*) met **Installeren**
  en **Niet nu**. Niet nu geldt voor het venster. Document opmaken zonder shfmt
  zegt dat shfmt niet is gevonden.

Gebruik om ze te installeren de knop **Installeren…** naast een van beide regels in Instellingen,
de knop Installeren… in Doctor, of **Installeren: ShellCheck en shfmt**
(`install.shellTools`) in het palet, dat installeert wat er ontbreekt.
Editora downloadt de officiële release voor je systeem (ShellCheck 0.11.0 en
shfmt 3.14.1, voor Linux x64 en arm64, macOS Intel en Apple silicon, en
Windows x64). Het controleert elke download tegen een SHA-256-hash die in
Editora is ingebouwd en weigert een download die niet overeenkomt, zodat er niets wordt geïnstalleerd uit een
gewijzigd of beschadigd bestand. De programma's komen in `plugins/tools` in je
configuratiemap.

De velden **ShellCheck-opdracht** en **shfmt-opdracht** op de Bash-kaart kiezen
welke kopie de server uitvoert. Leeg gebruiken ze de kopie die Editora heeft geïnstalleerd,
anders het programma met die naam in je `PATH`. Een pad dat je invult, wint altijd.
Op een [externe host](/docs/lsp#language-servers-on-a-remote-host), in een container en in
WSL zijn ShellCheck en shfmt de exemplaren die het `PATH` van die kant vindt.

![shelf.sh met ShellCheck-bevindingen onderstreept en het venster Problemen met drie ervan en hun codes: item appears unused (SC2034), missing_variable is referenced but not assigned (SC2154), en Double quote to prevent globbing and word splitting (SC2086)](/screenshots/docs/shell-shellcheck.png "ShellCheck-bevindingen van de Bash-server, onderstreept in het script en getoond in Problemen.")

### Opties van de Bash-server

De kaart Bash / Shell bevat ook de eigen instellingen van de server:

| Instelling | Wat het doet |
| --- | --- |
| Linten met ShellCheck | Standaard aan. Uit: scripts krijgen geen ShellCheck-problemen en Editora meldt niet meer dat ShellCheck ontbreekt; aanvulling, hover en navigatie blijven werken |
| Opmaken met shfmt | Standaard aan. Uit: Document opmaken laat scripts zoals ze zijn en Editora meldt niet meer dat shfmt ontbreekt |
| ShellCheck-argumenten | Toegevoegd aan elke ShellCheck-run, bijvoorbeeld `--severity=warning` om notities en stijlhints te verbergen of `--exclude=SC2034`. Zet een argument met spaties tussen aanhalingstekens. Gesourcete bestanden worden al gevolgd, dus `-x` is niet nodig |
| Source-regels uitleggen die de server niet kan volgen | Standaard aan. Een `source`-regel waarvan het pad wordt berekend, zoals `source "$(dirname "$0")/lib.sh"` of `source "${BASH_SOURCE%/*}/lib.sh"`, krijgt een hint. Voeg `# shellcheck source=lib.sh` erboven toe, en Ga naar definitie, hover en aanvulling bereiken dat bestand |
| shfmt-dialect | De shellsyntaxis die Document opmaken leest: Automatisch (uit de shebang), Bash, POSIX sh, mksh of Bats |
| Case-takken laten inspringen, && en \|\| aan het begin van een regel zetten, De accolade openen van een functie op een eigen regel zetten, Spatie na omleidingen, Code vereenvoudigen bij het opmaken, Kolomuitlijning behouden | De stijlschakelaars van shfmt, standaard allemaal uit |
| shfmt-opties van .editorconfig negeren | Als een `.editorconfig` **een willekeurige** shfmt-eigenschap instelt (zoals `switch_case_indent`), worden alle bovenstaande opties, het dialect inbegrepen, voor dat bestand genegeerd, tenzij dit aan staat |
| Scripts die op de achtergrond worden gelezen | Hoeveel werkruimtescripts de server leest voor Ga naar symbool en aanvulling over bestanden heen (standaard 500; 0 schakelt het uit) |
| Symbolen uit elk werkruimtescript | Functies en variabelen uit alle scripts aanvullen, zoeken en hernoemen, niet alleen uit gesourcete |
| explainshell-server | Het adres van een [explainshell](https://github.com/idank/explainshell)-server, voor hoverhulp bij de opties van een opdracht. Hover stuurt hem de **hele opdrachtregel** onder de cursor, inclusief een eventueel wachtwoord of token erin. Gebruik `https://`; gewone `http://` wordt alleen geaccepteerd voor deze machine (`localhost`). Een hover die langer dan 5 seconden wacht, geeft op met *explainshell antwoordde niet*. Leeg (de standaard) schakelt het uit |

Een project kan dezelfde opties instellen voor iedereen die het opent, met een
`bashIde`-object in zijn `.editora/settings.json` (zie
[Overschrijvingen per project](/docs/lsp#per-project-overrides)). Het gebruikt de eigen sleutelnamen
van de server, dezelfde die de Bash IDE-extensie van VS Code gebruikt:

```json
{
  "bashIde": {
    "shellcheckArguments": ["--severity=warning"],
    "backgroundAnalysisMaxFiles": 2000,
    "globPattern": "**/*@(.sh|.bash|.inc)",
    "shfmt": { "caseIndent": true, "languageDialect": "bash" }
  }
}
```

De sleutels zijn `shellcheckPath`, `shellcheckArguments` (een string of een lijst),
`explainshellEndpoint`, `backgroundAnalysisMaxFiles`,
`includeAllWorkspaceSymbols`, `enableSourceErrorDiagnostics`, `globPattern`,
`logLevel`, `shellcheckExternalSources`, `backgroundAnalysisIgnore`, en een
`shfmt`-object met `path`, `languageDialect`, `simplifyCode`,
`binaryNextLine`, `caseIndent`, `funcNextLine`, `spaceRedirects`,
`keepPadding`, `ignoreEditorconfig` en `additionalArguments`.
`shellcheckExternalSources` en `backgroundAnalysisIgnore` vereisen
bash-language-server 5.7 of nieuwer. Een sleutel die het project weglaat, behoudt je eigen
instelling, en een waarde van het verkeerde type wordt genegeerd. `"shellcheckPath": ""` of
`"shfmt": {"path": ""}` schakelt dat hulpmiddel uit voor het project.

De `bashIde` van een project geldt alleen voor de scripts in dat project. Een script
uit een andere map dat in hetzelfde venster wordt geopend, behoudt je eigen instellingen. Het
ShellCheck-pad, het shfmt-pad, de explainshell-server en elke sleutel die Editora
niet kent, noemen een programma om uit te voeren of een plek om je code naartoe te sturen, dus ze
gelden alleen in een vertrouwde map, net als de serveropdrachten van een project; de andere
sleutels gelden altijd. Wanneer een project opties overschrijft, zegt de kaart Bash / Shell
welke.

### Opmaken, hernoemen en verwijzingen zoeken in scripts

- **Document opmaken** zegt waarom shfmt een script niet kon opmaken, met de regel:
  *Kon niet opmaken: regel 5: `for` statement must end with `done`*. Een
  `#!/bin/sh`-script dat arrays of `[[ ]]` gebruikt, wordt gelezen als POSIX sh, en de
  melding stelt voor de shebang naar bash te wijzigen of het shfmt-dialect in te stellen.
  De server kan geen selectie opmaken, dus Selectie opmaken maakt het hele
  bestand op en zegt dat.
- **Hernoemen** werkt op je functies en variabelen, over de bestanden heen die
  elkaar sourcen. Op een commando zoals `echo`, `cd` of `ls` wordt het geweigerd:
  *echo is een commando, geen functie of variabele die in je scripts is gedefinieerd*. De
  nieuwe naam moet een geldige shellnaam zijn; een functienaam mag ook `-`,
  `.` en `:` bevatten.
- **Verwijzingen zoeken** op een aanroep toont elke aanroep, die waarop je staat inbegrepen,
  en laat de definitie weg.
- **Snelle oplossingen** zeggen wat ze doen: *Fix SC2006: Use $(...) notation instead of
  legacy backticks*. *Disable SC2086 for this command* voegt een regel
  `# shellcheck disable=SC2086` toe boven de opdracht (bash-language-server 5.8
  biedt het ook aan voor het hele bestand); deze onderdrukkingen staan onder
  **Onderdrukken**, na de oplossingen.
- **Aanvulling** toont eerst sleutelwoorden en fragmenten, dan de functies en variabelen
  van je script, dan builtins en opdrachten, elk met een label. Na `$`
  of `${` biedt ze alleen variabelen aan.
- Een bibliotheek die je `source` en die op schijf verandert (een `git pull`, een andere editor), wordt
  opnieuw gelezen, zodat Ga naar definitie en aanvulling haar volgen zonder herstart.

Posities op een regel met emoji of andere tekens buiten het Basic
Multilingual Plane kloppen: Editora zet de kolommen van ShellCheck om.

bash-language-server kan `source` niet volgen naar een map waarvan het pad
een spatie bevat of een ander teken dat in een URL moet worden ge-escapet (`My Scripts`,
`Proyectos 2026`). Ga naar definitie, hover en aanvulling over bestanden heen werken niet
voor scripts daar; diagnostiek en alles binnen één bestand wel.

### Waar ShellCheck .shellcheckrc vindt

ShellCheck zoekt een `.shellcheckrc`-bestand in de workspace-root van de server (de
project- of repositorymap) en de mappen erboven. Scripts buiten elke
repository delen één server waarvan de root in de configuratiemap van Editora ligt, dus een
`.shellcheckrc` naast zo'n script wordt niet gelezen; gebruik `# shellcheck`-directives
in het script, of een `~/.shellcheckrc`. Een `.shellcheckrc` in een submap van het project wordt niet
gelezen, omdat de server ShellCheck de tekst van het script geeft in plaats van het
pad. Zet gedeelde instellingen in de
`.shellcheckrc` van de root, en gebruik `# shellcheck disable=SC2086` (of andere
`# shellcheck`-directives) in het script zelf voor alles wat voor
één map of bestand geldt.

## Uitvoeren

<a id="running-scripts"></a>Een shellscript draait onder de interpreter die zijn **shebang** noemt, zoals `./script`
in een terminal zou doen, met de opties van de shebang:

| Eerste regel | Voert uit |
| --- | --- |
| `#!/bin/bash -eu` | `/bin/bash -eu script` |
| `#!/usr/bin/env -S bash -e` | `bash -e script` |
| `#!/bin/sh` | `/bin/sh script` |
| `#!/usr/bin/env zsh` | `zsh script` |
| `#!/usr/bin/env python3` | `python3 script` |
| geen | `bash script`, of `zsh` voor een `.zsh`-bestand |

De `env`-vormen worden gelezen zoals `env` ze leest: `env -u NAME` voert het script uit
zonder dat `NAME` is ingesteld, en `env -C DIR` voert het uit in die map (Uitvoeren meldt een
map die niet bestaat). `#!/bin/busybox sh` voert de shell van busybox uit. Wanneer een
interpreterpad in de shebang niet bestaat op deze machine, gebruikt Uitvoeren in plaats daarvan de
opdracht met die naam in je `PATH`. Een
[uitvoerconfiguratie](/docs/run-debug#run-configurations) kan een eigen interpreter instellen.

Een shellrun krijgt `TERM=xterm-256color`, zodat scripts die `tput` om kleuren vragen,
ze krijgen. Wanneer een bash-script een vraag stelt met `read -p "Name: "`, verschijnt de
prompt in de console, hoewel bash zulke prompts alleen naar een
terminal afdrukt; typ het antwoord in het invoerveld.

Als het script Windows-regeleinden (CRLF) heeft of begint met een byte-ordermarkering,
waarschuwt Uitvoeren eerst, omdat bash dan faalt met fouten die de oorzaak nooit noemen.
**Converteren en uitvoeren** slaat het bestand op met LF-regeleinden (en UTF-8
zonder byte-ordermarkering) en voert het uit; **Toch uitvoeren** voert het uit zoals het is. Wanneer
`.editorconfig` CRLF vereist voor het bestand, wordt alleen Toch uitvoeren aangeboden.

Op **Windows** komen `bash` en `sh` van **Git Bash**: die naast de
`git.exe` in je `PATH`, dan een standaardinstallatie van Git for Windows, dan elke andere
`bash` in je `PATH` (MSYS2, Cygwin). De WSL-starter in `System32` wordt nooit
gebruikt, omdat die geen Windows-pad kan openen. Regels die in de console worden getypt,
bereiken het script met Unix-regeleinden.

Een Bash-script kan ook worden gedebugd: zie [Bash debuggen](#debugging). Een
script van een andere shell, zoals zsh of fish, kan dat niet; gebruik
[Uitvoeren met trace](/docs/run-debug#run-with-trace) om elke regel te zien terwijl hij draait.

## Debuggen

Een Bash-script wordt gedebugd met bashdb, via Bash Debug (vscode-bash-debug),
de adapter van de Bash Debug-extensie van VS Code. **Debuggen: Starten / Hervatten**
(`debug.start`: `C-c C-d d` in het Emacs-sneltoetsenschema, F5 in de sneltoetsenschema's van VS Code, CUA en
Sublime Text, Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA) of **Bestand debuggen** voert het script uit onder de bashdb die
Bash Debug meelevert, in de map van het script, met de argumenten die zijn ingesteld met **Bestand: Uitvoeren
met argumenten…**, en draait tot je eerste breakpoint. Stap over, Stap in en
Stap uit gaan regel voor regel, en de uitvoer van het script komt in de Debug-console.

Een script wordt gedebugd wanneer zijn shebang `bash` of `sh` noemt, of wanneer het geen
shebang heeft. Een script van een andere shell, zoals een `.zsh`- of `.fish`-bestand of een
`#!/usr/bin/env zsh`-script, kan dat niet: Debuggen zegt dat en verwijst naar
[Uitvoeren met trace](/docs/run-debug#run-with-trace). Een [uitvoerconfiguratie](/docs/run-debug#run-configurations) voor een shell kan ook niet worden gedebugd; open het
script ervan en debug dat.

Variabelen toont alleen wat bashdb geeft, zoals `$PWD` en `$?`. Lees een
variabele in een [watch](/docs/debugging-values#watches), de Debug-console of door erover te bewegen: `total`,
`$total` en `${total}` geven allemaal de waarde ervan. Bash heeft geen exceptions, dus er
zijn geen exception-breakpoints. Een `bashdb`-configuratie in [launch.json](/docs/debugging-sessions#launchjson-configurations)
start een script zoals VS Code dat doet; Bash Debug kan niet
koppelen aan een script dat al draait.

Bash Debug draait op Node.js en gebruikt de `bash`, `cat`, `mkfifo` en `pkill`
in je `PATH`. Editora vindt Bash Debug
zoals ingesteld op de kaart **Bash (bashdb)** van **Instellingen → Debugging** (de
`bashDebug.js` ervan), anders in de eigen installatie, anders in de Bash Debug-extensie
van VS Code (`rogalmic.bash-debug`). **Installeren…** op de kaart downloadt Bash Debug
0.3.9 van Open VSX, met een eigen bashdb; Bash zelf wordt niet door
Editora geïnstalleerd.
