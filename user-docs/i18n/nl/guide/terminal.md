---
title: Terminal
description: "Shells op deze machine, een externe host, een container of WSL, met shell-integratie, zoeken in de scrollback, klikbare links, en programma's die in een tabblad worden uitgevoerd of gedebugd."
source: 05085f5a6a11
---

Het toolvenster **Terminal** draait shells binnen Editora, één per tabblad, onderin
het venster: op je computer, of waar de opdrachten van een project draaien, op een
[externe host](#terminals-on-a-host-in-a-container-or-in-wsl), in een
dev-container of in een WSL-distributie. Een terminal met focus krijgt het
toetsenbord, dus Ctrl+C, Escape en de eigen sneltoetsen van je shell werken zoals
in elke terminal. De kleuren volgen het editorthema, tenzij je
[een terminalthema kiest](#colors-and-font), het lettertype is dat van de editor,
en een Ctrl+klik (⌘-klik op macOS) op een bestandsnaam in de uitvoer opent dat
bestand in de editor.

## Een terminal openen

**Toolvenster: Terminal** (`tool.terminal`) toont het toolvenster en start een
shell als er nog geen draait. Wanneer de Terminal open is maar het toetsenbord
ergens anders is, zet het het toetsenbord in de terminal; voer het uit vanuit de
terminal om het venster te verbergen. De shells van een verborgen Terminal blijven
draaien, en de volgende keer dat je het weer opent, komen ze terug. Het menu
Venster heeft **Terminal** en **Nieuwe terminal**, en het menu Bestand heeft
**Terminal hier openen**.

![Het toolvenster Terminal onder de editor, met git status --short en git log --oneline in de projectmap](/screenshots/docs/terminal.png "Het toolvenster Terminal, gestart in de projectmap.")

| Actie | Opdracht | Emacs | IntelliJ IDEA | VS Code, CUA, Sublime Text |
| --- | --- | --- | --- | --- |
| De Terminal tonen, focussen of verbergen | `tool.terminal` | `M-0` | Alt+F12 (⌥F12 op macOS) | Ctrl+\` |
| Nog een terminal openen | `terminal.new` | (palet) | (palet) | Ctrl+Shift+\` |
| Terug naar de editor, met de Terminal open | `terminal.focusEditor` | Shift+Escape | Shift+Escape | Shift+Escape |
| De geselecteerde terminal sluiten | `terminal.close` | (palet) | (palet) | (palet) |
| Zoeken in de geselecteerde terminal | `terminal.find` | (palet) | (palet) | (palet) |
| Volgend of vorig terminaltabblad | `terminal.next`, `terminal.previous` | (palet) | (palet) | (palet) |
| Het geselecteerde tabblad hernoemen | `terminal.rename` | (palet) | (palet) | (palet) |
| Het geselecteerde tabblad naar links of rechts verplaatsen | `terminal.moveTabLeft`, `terminal.moveTabRight` | (palet) | (palet) | (palet) |

Ctrl+\` is ook op macOS de Control-toets, zoals in VS Code. Voer de opdrachten
gemarkeerd met (palet) uit vanuit het opdrachtpalet, dat ook vanuit een terminal
werkt (zie [Toetsen](#keys)). Binnen een terminal hebben Zoeken, tabbladen wisselen
en tabbladen verplaatsen ook eigen toetsen, in elk sneltoetsenschema dezelfde: zie
[De eigen toetsen van de terminal](#the-terminals-own-keys). De **+** aan de
rechterkant van de tabbladstrook opent ook nog een terminal.

Een Terminal die open was toen Editora afsloot, is bij de volgende start weer open,
met een nieuwe shell; hij start zonder het toetsenbord van de editor over te nemen.

## Terminaltabbladen

Elk tabblad heeft een chip die zegt waar de shell draait (**Lokaal**, of de naam
van de host, container of distributie). De titel is de titel die de shell of het
programma erin instelt; anders, terwijl de shell iets uitvoert, de naam van dat
programma (`vim`, `npm`, `ssh`); anders de naam van de huidige map. Wijs het
tabblad aan om de hele map te zien. Tabbladen met dezelfde titel worden genummerd:
`project`,
`project (2)`. De naam van het programma wordt op deze computer gelezen, dus een
tabblad op een host, in een container of in WSL toont in plaats daarvan de map.

Het rechtermuisknopmenu van een tabblad heeft **Tabblad hernoemen…**, **Nieuwe terminal**, **Sluiten**,
**Andere tabbladen sluiten**, **Tabbladen rechts sluiten**, **Tabblad naar links verplaatsen**,
**Tabblad naar rechts verplaatsen** en [**Naar editor verplaatsen**](#a-terminal-in-an-editor-tab).
**Terminal: Andere terminals sluiten** (`terminal.closeOthers`) en **Terminal:
Terminals rechts sluiten** (`terminal.closeRight`) doen hetzelfde vanuit het palet.
Een hernoemd tabblad houdt zijn naam, wat de shell ook instelt; het hernoemen naar
een lege naam geeft het de titel van de shell terug. Sleep een tabblad aan de kop
om het te verplaatsen.

Wanneer een programma de bel laat klinken in een tabblad dat je niet ziet, wordt het
tabblad gemarkeerd totdat je ernaar kijkt. Een [melding](#notifications-and-the-clipboard)
van een programma markeert het ook, in de accentkleur.

Een tabblad sluit wanneer je op het **✕** klikt, **Terminal: Terminal sluiten**
uitvoert, of de shell afsluit (`exit`, of Ctrl+D bij een lege prompt). Wanneer de
laatste shell afsluit of het tabblad ervan sluit, wordt het toolvenster Terminal
verborgen en krijgt de editor het toetsenbord terug. Het venster sluiten beëindigt
de shells ervan. Een tabblad, een venster of Editora sluiten terwijl een shell een
programma uitvoert,
[vraagt het eerst](#closing-a-busy-terminal).

## Een terminal in een editortabblad

**Naar editor verplaatsen**, in het rechtermuisknopmenu van een terminaltabblad, in
het menu Venster of als **Terminal: Naar editor verplaatsen** (`terminal.moveToEditor`),
toont de geselecteerde terminal als editortabblad naast je bestanden, zoals de
terminal van IntelliJ dat doet. De shell blijft draaien en houdt wat hij heeft
afgedrukt. Zonder open terminal opent Naar editor verplaatsen een nieuwe in de
editor.

Het rechtermuisknopmenu van het editortabblad hernoemt het, sluit het, of zet het
terug met **Naar Terminal-toolvenster verplaatsen** (`terminal.moveToToolWindow`),
dat de Terminal opent met dit tabblad geselecteerd. Het sluiten ervan vraagt het
eerst als de shell iets uitvoert, net als in het toolvenster, en bij het sluiten van
het venster staat het in de lijst met de andere.

## Terminal hier openen

**Terminal hier openen** opent een nieuw terminaltabblad in een bepaalde map. Het
staat in het rechtermuisknopmenu van een tabblad, in dat van de projectboom, in het
menu van de broodkruimels en in het menu Bestand, en het is de opdracht **Bestand:
Terminal hier openen** (`file.openTerminal`), die de map van het actieve bestand
gebruikt. Op een map in de projectboom gebruikt het die map; op een bestand de map
van het bestand. Als het toolvenster Terminal nog geen shell had, opent het met
alleen dat tabblad, niet met een tweede shell in de projectmap ernaast.

Om in plaats daarvan de terminaltoepassing van je systeem te gebruiken, zet je
**Instellingen → Terminal → Terminal hier openen gebruikt de systeemterminal** aan.
Terminal hier openen start dan de terminaltoepassing van je systeem, en het
toolvenster Terminal blijft ongemoeid.

Op een bestand of map van een [extern project](/docs/remote) opent Terminal hier
openen een terminal op die host, in die map, wat de instelling voor de
systeemterminal ook zegt. In de [Eenvoudige UI-modus](/docs/workspace-layout#focus-modes)
laten de ingekorte rechtermuisknopmenu's het weg; de opdracht werkt nog steeds.

Voor een [deployment](/docs/deployments) opent **Uitvoeren → Deployment → Terminal
openen in deployment** (`deploy.terminal`) een tabblad op de host, in de map van de
deployment.

## Waar een shell start

Een nieuwe shell die vanuit het toolvenster Terminal is gestart, en niet via Terminal
hier openen, start in de eerste van deze die van toepassing is:

1. De map van het project: op deze computer, of op de host bij een
   [extern project](/docs/remote).
2. De map van het actieve bestand, als dat een bestand op deze computer is.
3. Je thuismap.

Op deze computer is de shell degene die **Instellingen → Terminal → Shell** noemt,
of anders je eigen:

- **macOS en Linux:** je loginshell (`$SHELL`), gestart als loginshell zodat hij je
  profiel leest. Zonder `$SHELL` is het zsh op macOS en bash op Linux, anders `sh`.
- **Windows:** PowerShell 7 (`pwsh`) als die is geïnstalleerd, anders Windows
  PowerShell, anders de opdrachtprompt (`%COMSPEC%`, `cmd.exe`).

De instelling neemt een pad of een programma in je `PATH`, gevolgd door eventuele
argumenten, zoals `/bin/bash --norc` of `pwsh -NoLogo`. Een shell die zonder
argumenten wordt genoemd, start als loginshell (op Windows doen alleen bash en zsh
dat). Wanneer de shell die de instelling noemt niet kan worden gevonden of
uitgevoerd, start de terminal in plaats daarvan je eigen shell en meldt de
statusbalk waarom.

De shell draait met dezelfde `PATH`-toevoegingen als programma's die Editora uitvoert,
en met `TERM=xterm-256color`, `COLORTERM=truecolor`, `TERM_PROGRAM=Editora` en
`TERM_PROGRAM_VERSION` ingesteld.

## Terminals op een host, in een container of in WSL

Een map waarvan de opdrachten ergens anders draaien, krijgt daar ook zijn terminal:
de terminal van een extern project is een shell op de SSH-host, en een map waarvan
de tools in een [dev-container](/docs/remote#tools-in-a-container) of een
[WSL-distributie](/docs/remote#tools-in-wsl-windows) draaien, krijgt een shell daarin.
De chip van het tabblad noemt de host, container of distributie, zodat je in één
oogopslag ziet waar een opdracht wordt uitgevoerd. Dit hoort bij [Extern](/docs/remote),
dat in bèta is.

- **Het is een echte terminal.** vim, htop, less en het formaat wijzigen werken,
  zoals in `ssh`.
- **Het is daar de loginshell van het account**: `$SHELL`, anders bash, anders sh.
  Instellingen → Terminal → Shell noemt een programma op deze computer, dus die
  wordt nooit naar een host gestuurd.
- **Alleen toegestane plekken.** Een terminal voert daar opdrachten uit, dus hij
  opent alleen waar Editora opdrachten mag uitvoeren: een host die je hebt
  [toegestaan](/docs/remote#allowing-a-host-to-run-commands), of een toegestane
  [container](/docs/remote#allowing-a-container) of
  [distributie](/docs/remote#allowing-a-distribution). Het is dezelfde toestemming
  die Uitvoeren, Git en taalservers gebruiken.
- **Hij opent zonder het venster te bevriezen.** Het tabblad zegt *Verbinden met …*
  totdat de shell er is.
- **Elke terminal op een SSH-host gebruikt een van de kanalen van de verbinding voor
  langlopende programma's**, net als een run of een taalserver. Wanneer ze allemaal
  in gebruik zijn, meldt het openen van nog een terminal dat; sluit eerst een
  terminal of stop een programma.

**Wanneer de verbinding wegvalt**, beëindigt de host de shell en de programma's op
de voorgrond ervan, zoals bij een `ssh`-sessie die wegvalt. Programma's die met
`nohup` of in tmux of screen zijn gestart, overleven het. Het tabblad houdt wat het
heeft afgedrukt, onder een balk **Verbinding verbroken** met **Opnieuw verbinden**,
dat een nieuwe shell in dezelfde map start zodra de verbinding terug is.

In een container of WSL is er geen verbinding die kan wegvallen: wanneer de
container stopt, eindigt de shell en sluit het tabblad. Een terminal sluiten
beëindigt ook de shell in de container.

## Shell-integratie

Met bash of zsh weet de terminal waar de shell is en waar elke opdracht begint en
eindigt. Editora start de shell met een eigen klein script dat eerst je gewone
opstartbestanden uitvoert (`~/.bash_profile`, `~/.zshrc` en de rest), zodat je
prompt, aliassen en `PATH` zijn zoals altijd, en geen van je bestanden wordt
gewijzigd. Het werkt hetzelfde op een host, in een container en in WSL, waar het
script in `~/.cache/editora` wordt bewaard.

Wat het je geeft:

- **Het tabblad volgt de map van de shell**, op elke machine, en relatieve paden in
  de uitvoer openen het juiste bestand (zie
  [Bestanden en links openen](#open-files-and-links-from-the-output)).
- **Nieuwe terminal hier** in het rechtermuisknopmenu van de terminal opent nog een
  tabblad in de huidige map van de shell.
- **Spring tussen prompts** met **Ctrl+Shift+Up** en **Ctrl+Shift+Down**
  (**⌘↑** en **⌘↓** op macOS), om terug te scrollen naar waar elke opdracht begon.
- **Uitvoer van laatste opdracht kopiëren** in het rechtermuisknopmenu kopieert wat
  de laatste opdracht heeft afgedrukt. Het item is er alleen als de shell zijn
  prompts heeft gemarkeerd.

Het staat standaard aan; zet het uit met **Instellingen → Terminal → Shell-integratie**,
wat geldt vanaf de volgende terminal die je opent. Een terminal start zonder:

- met andere shells, zoals fish of PowerShell;
- met een bash of zsh die op Windows zelf draait, zoals Git Bash (een WSL-terminal
  heeft het wel);
- wanneer **Instellingen → Terminal → Shell** de shell eigen argumenten geeft,
  zoals `/bin/bash --norc`. Alleen een shell die alleen wordt genoemd, of met alleen
  `-l`, krijgt het.

## Zoeken in de terminal

**Ctrl+Shift+F** (**⌘F** op macOS), **Terminal: Zoeken** (`terminal.find`), of
**Zoeken…** in het rechtermuisknopmenu van de terminal opent een zoekbalk boven de
terminal. Elke overeenkomst in de scrollback en op het scherm wordt gemarkeerd, en
de huidige begint bij de meest recente overeenkomst:

- **Enter** gaat naar de volgende overeenkomst omhoog, naar oudere uitvoer, en
  **Shift+Enter** omlaag. Beide gaan rond.
- **Aa** zoekt hoofdlettergevoelig.
- **Escape** sluit de balk en geeft het toetsenbord terug aan de shell.

De balk telt de overeenkomsten, tot 1.000; daarboven zegt hij *1000+* en houdt hij
de nieuwste. Overeenkomsten blijven op hun tekst staan terwijl er meer uitvoer
binnenscrolt. Tekst die op één regel is geselecteerd, als die er is, is waarmee de
balk begint.

![Het toolvenster Terminal na git log --oneline, met de zoekbalk erboven open: map getypt, elke overeenkomst gemarkeerd in de commitonderwerpen, 4 van 4, een schakelaar Aa, pijlen omhoog en omlaag en een sluitknop](/screenshots/docs/terminal-find.png "Zoeken in de terminal markeert elke overeenkomst in de scrollback en telt ze.")

## Toetsen

Zolang een terminal focus heeft, gaan toetsen naar de shell, niet naar Editora:

- **Ctrl+C** onderbreekt het lopende programma, **Ctrl+W** verwijdert een woord, en
  **Ctrl+R** doorzoekt de geschiedenis van de shell.
- **Escape** bereikt vim, less en andere programma's op volledig scherm.
  **Shift+Escape** (`terminal.focusEditor`) is hoe je terugkomt in de editor zonder
  de Terminal te sluiten.
- Toetsreeksen horen bij de shell: in het Emacs-sneltoetsenschema zijn `C-x` en de
  reeksen `M-g …` binnen de terminal van Emacs of readline, niet van Editora.

Maar een paar opdrachten bereiken Editora nog vanuit een terminal. Standaard zijn
dat:

- de schakelaars voor toolvensters (`tool.*`), zodat je de projectboom kunt openen
  of de Terminal kunt verbergen zonder hem te verlaten;
- het opdrachtpalet (`palette.show`);
- Overal zoeken (`search.everywhere`);
- de terminalopdrachten (`terminal.*`).

Zelfs die bereiken Editora alleen via een toets waar een shell niets mee doet, zoals
een Ctrl+Shift- of Alt+Shift-combinatie, Ctrl+\`, of Alt+F12. Een toets die een
shell gebruikt, gaat naar de shell, wat het sneltoetsenschema er ook aan koppelt: een
gewone Ctrl+letter, Ctrl+cijfer, Alt+letter of Alt+cijfer, en elke toets zonder Ctrl
of Alt, F-toetsen inbegrepen. Dus Ctrl+K van IntelliJ, Ctrl+B en F1 van VS Code,
`M-1` … `M-9` van het Emacs-sneltoetsenschema
en de toolvensters op Alt+1 … Alt+9 van IntelliJ gaan naar de shell. Een opdracht
komt alleen door wanneer de sneltoets één enkele toetscombinatie is.

Van de opdrachten op de lijst komen twee soorten door op elke toets:

- de eigen opdrachten van de Terminal (`tool.terminal` en `terminal.*`), zodat er
  altijd een uitweg is: `M-0` in het Emacs-sneltoetsenschema en Shift+Escape in elk
  sneltoetsenschema werken vanuit een terminal;
- `M-x` van het Emacs-sneltoetsenschema, dat het opdrachtpalet opent vanuit een terminal.

Op macOS bereikt elke ⌘-sneltoets Editora ook, in de lijst of niet, omdat een shell
niets met ⌘ doet. De eigen ⌘-toetsen van de terminal, hieronder, blijven bij de
terminal.

Wijzig de lijst in **Instellingen → Terminal → Opdrachten die Editora bereiken**:
items gescheiden door komma's, waarbij een item een opdracht-id is, of eindigt op `.*`
om elke opdracht te dekken die daarmee begint. Een item kan ook een toets zijn,
geschreven zoals de sneltoetsenschema's van Editora die schrijven, zoals `M-1`: die toets
bereikt Editora dan, aan welke opdracht hij ook is gekoppeld. Elke andere toets
blijft bij de shell. Wijzigingen gelden voor open terminals.

### De eigen toetsen van de terminal

Deze horen bij de terminal zelf, in elk sneltoetsenschema, en bereiken noch de shell
noch het sneltoetsenschema van Editora:

| Actie | Linux en Windows | macOS |
| --- | --- | --- |
| De selectie kopiëren | Ctrl+Shift+C, Ctrl+Insert | ⌘C |
| Plakken | Ctrl+Shift+V, Shift+Insert | ⌘V |
| [Zoeken](#find-in-the-terminal) | Ctrl+Shift+F | ⌘F |
| [Naar de vorige of volgende prompt springen](#shell-integration) | Ctrl+Shift+Up, Ctrl+Shift+Down | ⌘↑, ⌘↓ |
| Volgend of vorig terminaltabblad | Ctrl+PageDown, Ctrl+PageUp | Ctrl+PageDown, Ctrl+PageUp |
| Het geselecteerde tabblad naar rechts of links verplaatsen | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp |
| De geschiedenis een pagina omhoog of omlaag scrollen | Shift+PageUp, Shift+PageDown | Shift+PageUp, Shift+PageDown |
| Naar het begin van de geschiedenis scrollen, of terug naar de prompt | Shift+Home, Shift+End | Shift+Home, Shift+End |

De geschiedenistoetsen scrollen door de scrollback van de terminal. In een programma
op volledig scherm, zoals vim of less, dat geen scrollback heeft, gaan ze naar het
programma.

### Programma's die om meer toetsen vragen

Een terminal kan sommige toetsen normaal niet uit elkaar houden: Ctrl+I is Tab,
Ctrl+M is Enter, en Escape is het begin van elke Alt-toets. Programma's die het
**kitty keyboard protocol** kennen, zoals Neovim, Helix, fish en nushell, vragen de
terminal om eenduidige toetsen, en de terminal van Editora geeft ze die: Escape op
zichzelf, Ctrl+I los van Tab, Shift+Enter als eigen toets, en, als het programma
erom vraagt, toetsherhalingen en het loslaten van toetsen. Er hoeft niets te worden
aangezet. Een programma dat er niet om vraagt, en je shell bij de prompt, krijgen de
gewone terminaltoetsen, en het verzoek van een programma op volledig scherm eindigt
samen met dat programma.

### Alt en Option

Op Linux en Windows is Alt de Meta-toets van de shell: Alt+B en Alt+F verplaatsen per
woord in readline, zoals `M-b` en `M-f`. Op macOS typt Option de tekens die je
toetsenbordindeling erop zet, zoals @ [ ] { } op veel indelingen. Zet
**Instellingen → Terminal → Option-toets als Meta (macOS)** aan om Option in plaats
daarvan de Meta-toets van de shell te maken.

### Kopiëren en plakken

Kopiëren en Plakken van de terminal zelf zijn **Ctrl+Shift+C** en **Ctrl+Shift+V**
(**⌘C** en **⌘V** op macOS), en **Ctrl+Insert** en **Shift+Insert** zoals in andere
terminals. Gewone Ctrl+C en Ctrl+V horen bij de shell. In een programma dat de muis
leest, zoals htop, vim of tmux, houd je **Shift** ingedrukt om tekst te selecteren in
plaats van in het programma te klikken.

Tekst selecteren:

- **Sleep** om te selecteren. De selectie eindigt op de grens tussen tekens die het
  dichtst bij de aanwijzer ligt, en wat gemarkeerd is, is precies wat wordt gekopieerd.
- **Dubbelklikken** selecteert een woord en **driemaal klikken** een regel.
- **Sleep voorbij de boven- of onderkant** van de terminal om door de geschiedenis te
  scrollen terwijl je selecteert; hoe verder de aanwijzer erbuiten is, hoe sneller
  het scrolt.
- **Alt+slepen** (**Option+slepen** op macOS) selecteert een blok kolommen, zoals één
  kolom van `ls -l`; het wordt gekopieerd als één rij per regel. Waar je bureaublad
  vensters verplaatst met Alt+slepen, zoals GNOME en KDE doen, gebruik je
  **Ctrl+Alt+slepen**.
- Typen wist de selectie niet, dus je kunt een opdracht typen onder een selectie van
  de uitvoer erboven. De selectie verdwijnt wanneer de tekst eronder opnieuw wordt
  getekend, en blijft op haar tekst staan wanneer je het formaat van de terminal
  wijzigt.
- **Instellingen → Terminal → Kopiëren bij selecteren** kopieert een selectie naar het
  klembord zodra je haar maakt.

Op Linux is een selectie ook de *primaire selectie* die andere Linux-apps plakken met
de middelste muisknop, en een **middelklik** in de terminal plakt de primaire
selectie. Dit gebruikt `wl-copy` en `wl-paste` op Wayland, of `xclip` of
`xsel` op X11; zonder die tools, en op macOS en Windows, plakt een middelklik het
klembord.

Het rechtermuisknopmenu van de terminal heeft Kopiëren, Plakken, Alles selecteren,
Uitvoer van laatste opdracht kopiëren, Scrollback wissen, Nieuwe terminal hier en
Zoeken…, en, op een link, Link openen en Linkadres kopiëren (zie
[Bestanden en links openen](#open-files-and-links-from-the-output)). Scrollback
wissen gooit de geschiedenis weg en houdt wat op het scherm staat.

Plakken is tekst, nooit toetsaanslagen: stuurtekens in het klembord worden
weggelaten, zodat plakken niet zelf een opdracht kan uitvoeren of de bracketed paste
van bash voortijdig kan beëindigen. Meerdere regels plakken in een programma dat elke
regel zou uitvoeren zodra die binnenkomt, zoals `sh`, een REPL of een oudere externe
shell, vraagt het eerst, met **Annuleren** als standaard. bash en zsh markeren een
plakactie en vragen nooit. **Niet meer vragen** in de vraag zet **Instellingen →
Terminal → Het plakken van meerdere regels bevestigen** uit.

## Bestanden en links openen vanuit de uitvoer

Houd **Ctrl** (**⌘** op macOS) ingedrukt en wijs een bestandsnaam, een pad of een URL
aan in de uitvoer van de terminal: die wordt onderstreept als hij kan worden geopend.
Klik om hem te openen:

- **Een bestand** opent in de editor. Een positie erachter, zoals compilers,
  testrunners en stacktraces die afdrukken (`src/Main.java:42` of
  `src/Main.java:42:7`), zet de cursor op die regel en kolom.
- **Een map** wordt getoond in de projectboom.
- **Een URL** (`http`, `https`, `ftp`, `ftps` of `mailto`) opent in je browser of
  mailapp. Een `file://`-URL wordt behandeld als het pad dat hij noemt, ook een die
  deze computer noemt, zoals `ls --hyperlink` ze schrijft.

Een relatief pad wordt gelezen ten opzichte van de huidige map van de shell, dus een
kale naam uit `ls` of een pad uit `grep -n` werkt zoals afgedrukt. Op een host is het
een pad op de host, en het bestand opent van daaruit. Alleen een pad dat bestaat,
wordt onderstreept, dus gewone woorden worden nooit links. Op een link heeft het
rechtermuisknopmenu van de terminal **Link openen**, dat hetzelfde doet als de klik,
en **Linkadres kopiëren**.

**Hyperlinks die programma's afdrukken** werken op dezelfde manier. Tools zoals
`ls --hyperlink`, gcc en git kunnen tekst markeren als link naar een adres naar keuze
(OSC 8-hyperlinks); Ctrl+klik opent dat adres. Wanneer de tekst niet het adres zelf
is, toont het aanwijzen met Ctrl ingedrukt eerst het echte adres. Alleen links met
`http`, `https`, `ftp`, `mailto` en `file` openen.

Een gewone klik opent nooit een link: hij begint een selectie, of gaat naar een
programma dat de muis leest, zoals vim of tmux.

## Meldingen en het klembord

**Meldingen.** Een programma kan om een bureaubladmelding vragen, zoals een lange
build of testrun doet wanneer die klaar is; Editora begrijpt de twee gangbare
vormen, OSC 9 en OSC 777. Bijvoorbeeld:

```sh
make; printf '\e]777;notify;make;finished\a'
```

Het tabblad van de melding wordt gemarkeerd als je het niet kunt zien, en de melding
bereikt je bureaublad, tenzij je in het venster met focus naar die terminal kijkt.
Ze wordt getoond met `notify-send` op Linux (of rechtstreeks via de meldingsdienst
van het bureaublad als die tool niet is geïnstalleerd), met het Berichtencentrum op
macOS, en als toast op Windows. Een terminal plaatst hoogstens één melding per twee
seconden; de rest markeert alleen het tabblad. Zet het bureaubladdeel uit met
**Instellingen → Terminal → Bureaubladmeldingen**.

**Het klembord.** Een programma kan tekst op je klembord zetten (OSC 52), zo kopiëren
tmux en terminaleditors via SSH. Een programma kan het klembord nooit lezen: zo'n
verzoek blijft onbeantwoord. Zet schrijven uit met **Instellingen →
Terminal → Programma's naar het klembord laten kopiëren**.

## Typen over een trage verbinding

Op een trage verbinding met een host verschijnt wat je typt meteen, gedimd, voordat
de shell het terugecho't, en wordt het vervangen door de echte echo wanneer die
binnenkomt. Dit is **vooruit typen**. Het begint pas zodra echo's langer dan 100 ms
duren, dus een shell op deze computer merkt er nooit iets van, en het blijft buiten
programma's op volledig scherm zoals vim. Zet het uit met **Instellingen → Terminal →
Vooruit typen**.

## Programma's uitvoeren en debuggen in een terminal

Programma's die op het scherm tekenen, losse toetsen lezen of om een wachtwoord
vragen, hebben een echte terminal nodig, en dat zijn de consoles Uitvoeren en Debug
niet. Daarvoor:

- **Console: Uitvoeren in een Terminal-tabblad** van een
  [runconfiguratie](/docs/run-debug#run-configurations) voert het programma uit in het
  toolvenster Terminal. Een stap vóór het starten draait nog steeds in de console
  Uitvoeren.
- **Het programma in plaats daarvan in een Terminal-tabblad uitvoeren**, op de kaart
  **Gedebugde programma’s** van **Instellingen → Debugging**, doet hetzelfde voor een
  Java-, Python- of JavaScript-programma dat je debugt. Het vereist dat **Het
  gedebugde programma uitvoeren in de Debug-console (programma-invoer)**, ernaast,
  ook aan staat (zie
  [Programma-invoer](/docs/debugging#program-input-in-the-debug-console)). De eerste
  regel van de Debug-console noemt het tabblad waarin het programma draait.

Het programma draait waar de configuratie of het bestand draait: op deze computer, op
de host van het project, of in de container of WSL-distributie ervan. Het tabblad
wordt genoemd naar de configuratie of het bestand, en de knop Stoppen en de strook
van het toolvenster Uitvoeren volgen het. De omgevingsvariabelen van de configuratie
gaan voor op die welke het loginprofiel instelt, en een werkmap die niet bestaat,
laat de run mislukken, net als in de console.

Wanneer het programma eindigt, blijft het tabblad staan, met wat het heeft afgedrukt
en de exitcode in de hoek. De volgende run van dezelfde configuratie neemt de plaats
van dat tabblad in in plaats van een nieuwe te openen; een run die nog loopt, houdt
zijn tabblad. Het tabblad sluiten terwijl het programma nog draait, vraagt het eerst.

## Kleuren en lettertype

De terminal haalt zijn kleuren uit het actieve
[editorthema](/docs/themes-fonts): de kleur voor sleutelwoorden van het thema wordt
het rood van de terminal, de kleur voor getallen het blauw, enzovoort, met de
achtergrond- en tekstkleuren van de editor erachter en ervoor. Van thema wisselen
kleurt open terminals meteen opnieuw.

Om de terminal eigen kleuren te geven, kies je een schema in **Instellingen →
Terminal → Thema**. **Editorthema**, de standaard, is het gedrag hierboven. De andere
keuzes zijn vaste kleurenschema's voor terminals, gegroepeerd onder de koppen
**Licht** en **Donker**:

- **Editora Dark** en **Editora Light**: de terminalkleuren van de vlaggenschipthema's
  van de editor, behouden wat de editor ook toont
- **Solarized Dark** en **Solarized Light**
- **Dracula**
- **Nord**
- **Gruvbox Dark** en **Gruvbox Light**
- **One Half Dark** en **One Half Light**
- **Tango Dark** en **Tango Light**
- **Campbell**, de standaard van Windows Terminal

Een schema gebruikt de zestien kleuren die de makers publiceren, zodat een shell
eruitziet zoals in andere terminals met dat schema. Het blijft hetzelfde wanneer je
van editorthema wisselt, dus een lichte editor kan naast een donkere terminal staan.
Een schema kiezen kleurt open terminals meteen opnieuw. Tekst die te vaag is tegen
de achtergrond van een schema, wordt net genoeg donkerder of lichter gemaakt om
leesbaar te blijven.

Het lettertype is altijd dat van de editor. **Instellingen → Terminal → Tekstgrootte**
stelt de grootte van de terminal apart in; 0 houdt de grootte van de editor. Hoe dan
ook volgt de terminal de tekstzoom van de editor.

De pictogrammen die tools zoals `eza`, `lsd` en powerline-prompts afdrukken, worden
getekend in een [Nerd Font](https://www.nerdfonts.com): de Nerd Font-versie van het
lettertype van de editor als je die hebt geïnstalleerd, anders Symbols Nerd Font, dat
met Editora meekomt, zodat de pictogrammen verschijnen zonder dat je iets hoeft te
installeren. De pictogrammen worden iets breder getekend dan een teken, zoals
Nerd Font-versies van tekstlettertypen ze tekenen; powerline-scheidingstekens blijven
op tekstgrootte.

## Een bezette terminal sluiten

Een terminal sluiten waarvan de shell een programma uitvoert, zoals een build of een
server, vraagt het eerst en noemt het programma. **Annuleren** is de standaard;
**Sluiten** beëindigt het programma samen met de shell. Op een host, een container
of WSL vraagt Editora die machine welke programma's de shell uitvoert; als de machine
niet binnen een paar seconden antwoordt, sluit het tabblad zonder te vragen. Een
tabblad dat een programma uit Uitvoeren of Debug draait, vraagt het op dezelfde
manier zolang het programma loopt.

Een venster sluiten, of Editora afsluiten, vraagt één keer voor alle terminals die
programma's uitvoeren, met een lijst van elk tabblad en wat het uitvoert. Zet beide
vragen uit met **Instellingen → Terminal → Vragen voor het sluiten van een terminal
waarin een programma draait**.

## Instellingen

**Instellingen → Terminal** (onder Talen & tools), of **Terminal: Een instelling
wijzigen…** (`terminal.changeSetting`) om er een te kiezen vanuit het palet:

| Instelling | Standaard | Wat het doet |
| --- | --- | --- |
| Shell | (leeg) | De shell die op deze computer wordt gestart, met eventuele argumenten. Leeg gebruikt je eigen shell; zie [Waar een shell start](#where-a-shell-starts). |
| Shell-integratie | Aan | Start bash en zsh met de [shell-integratie](#shell-integration) van Editora. |
| Vooruit typen | Aan | Toont wat je typt voordat een trage shell het terugecho't; zie [Typen over een trage verbinding](#typing-over-a-slow-connection). |
| Terminal hier openen gebruikt de systeemterminal | Uit | Uit: [Terminal hier openen](#open-terminal-here) opent een tabblad in het toolvenster Terminal. Aan: het start de terminaltoepassing van je systeem. |
| Thema | Editorthema | De kleuren van de terminal. Editorthema volgt het editorthema; elke andere keuze is een vast kleurenschema. Zie [Kleuren en lettertype](#colors-and-font). |
| Tekstgrootte | 0 | De tekstgrootte van de terminal, 6 tot 72. 0 gebruikt de grootte van de editor. |
| Cursor | Blok | Blok, Onderstreping of Streep. |
| Knipperen bij het belteken | Aan | Laat de terminal knipperen wanneer een programma de bel laat klinken, en markeert het tabblad als het niet zichtbaar is. |
| Scrollbackregels | 5.000 | Regels geschiedenis die boven het scherm worden bewaard, tot 50.000. Elke terminal kan ongeveer 1 MB per 1.000 regels gebruiken. |
| Opdrachten die Editora bereiken | `tool.*, palette.show, search.everywhere, terminal.*` | Zie [Toetsen](#keys). |
| Option-toets als Meta (macOS) | Uit | Aan: Option+toets is de Meta-toets van de shell. Uit: Option typt de tekens van je indeling. Zie [Alt en Option](#alt-and-option). |
| Het plakken van meerdere regels bevestigen | Aan | Vraagt het voordat meerdere regels worden geplakt in een programma dat ze elk meteen zou uitvoeren; zie [Kopiëren en plakken](#copy-and-paste). |
| Kopiëren bij selecteren | Uit | Kopieert een selectie naar het klembord zodra ze is gemaakt; zie [Kopiëren en plakken](#copy-and-paste). |
| Programma's naar het klembord laten kopiëren | Aan | Programma's mogen tekst op het klembord zetten (OSC 52); zie [Meldingen en het klembord](#notifications-and-the-clipboard). |
| Bureaubladmeldingen | Aan | De melding van een programma bereikt het bureaublad en markeert ook het tabblad; zie [Meldingen en het klembord](#notifications-and-the-clipboard). |
| Vragen voor het sluiten van een terminal waarin een programma draait | Aan | Zie [Een bezette terminal sluiten](#closing-a-busy-terminal). |

Thema, tekstgrootte, cursor, bel, vooruit typen, de opdrachtenlijst, de Option-toets,
de plakvraag, kopiëren bij selecteren, de schakelaars voor klembord en meldingen en de
sluitvraag gelden voor open terminals. Shell, shell-integratie
en scrollback gelden vanaf de volgende terminal die je opent.

## Bekende beperkingen

- **Prompts die voor donkere terminals zijn gemaakt, zijn slecht leesbaar bij lichte
  thema's.** Sommige promptthema's, zoals *agnoster* van Oh My Bash, tekenen tekst in
  de standaardkleur op een zwart segment, wat donker op donker is onder een licht
  editorthema. Geen terminalpalet lost dat op; gebruik een promptthema dat bij lichte
  achtergronden past, een donker editorthema, of een donker
  [terminalthema](#colors-and-font).
- Zonder [shell-integratie](#shell-integration) (een andere shell, een bash of zsh op
  Windows zoals Git Bash, een Shell-instelling met eigen argumenten, of de instelling
  uit) leest Editora de huidige map van een shell alleen op Linux en macOS. Op Windows
  volgen tabbladtitels dan de map niet, en worden alleen absolute paden en URL's in de
  uitvoer links, geen relatieve paden. Een terminal op een host heeft shell-integratie
  nodig om de map überhaupt te kennen.
- De eigen `/bin/bash` van macOS is versie 3.2, die niet kan markeren waar de uitvoer
  van een opdracht begint: Uitvoer van laatste opdracht kopiëren vereist zsh of bash
  4.4 of nieuwer.
- Zoeken vindt overeenkomsten binnen één regel van het scherm. Tekst die naar de
  volgende regel is doorgelopen, zijn daarvoor twee regels.
- Shells overleven Editora niet: een Terminal die bij de volgende start weer open is,
  heeft nieuwe shells, zonder de uitvoer van de oude.
