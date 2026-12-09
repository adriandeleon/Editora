---
title: Threads, geschiedenis en geheugen
description: "Debuggeschiedenis, de Threads-weergave, threaddumps, Parallelle stacks, disassembly en geheugen, geladen bronnen en code zonder bestand."
source: 575ac7a824dc
---

Onderdeel van [Debugging](/docs/debugging), dat een sessie start, het venster Debuggen beschrijft en elke debuggeropdracht opsomt.

Deze weergaven tonen een sessie van andere kanten: de eerdere stops, elke thread
tegelijk, en de code en het geheugen onder de broncode.

## Debuggeschiedenis

Het venster Debuggen bewaart elke stop van een sessie zoals die werd getoond: de aanroepstack,
de waarden die je in Variabelen hebt bekeken, je watches, de inline waarden en de
vastgezette waarden. Nadat het programma is doorgelopen, kun je teruggaan naar een eerdere
stop en ze opnieuw lezen. Editora bewaart de stops zelf en vraagt de debugger
niets, dus dit werkt met de debugger van elke taal.

- **Terug** en **Vooruit**, de knoppen ‹ en › in de werkbalk van het venster Debuggen
  (of **Debuggen: Terug (geschiedenis)** en **Debuggen: Vooruit (geschiedenis)**), gaan naar de stop vóór of na
  de getoonde.
- **Debuggen: Geschiedenis tonen…** (`debug.showHistory`) somt de stops op, elk met
  zijn nummer, tijd, de reden van de stop en de plek. Kies er een om ernaar terug te gaan.

![De lijst Debuggeschiedenis: Stop 7, breakpoint, main.checkout — shelf.go:46, dan Stops 6 tot 1, elk een breakpoint in main.checkout op shelf.go:42, met de tijd van elke stop](/screenshots/docs/debug-history-list.png "Debuggen: Geschiedenis tonen… somt de stops van de sessie op, de nieuwste eerst.")

Een eerdere stop wordt alleen-lezen getoond. Een banner boven het venster Debuggen zegt welke
stop het is, wanneer en waar die stopte, en dat de waarden zijn zoals ze toen
waren; de knop **Terug naar de actuele stop** keert terug naar het programma zoals het nu is.
De aanroepstack en de waarden van de stop vullen het venster Debuggen, waarden die sinds
de vorige stop zijn gewijzigd worden zoals gewoonlijk [gemarkeerd](/docs/debugging-values#inspecting-values), en de
editor markeert de regel van de stop grijs, met de inline en vastgezette waarden. De muis
boven een naam evalueert daar niets. Vooruit vanaf de laatste stop, een stap, Hervatten of
een nieuwe stop keren ook terug naar de actuele stop.

![shelf.go tijdens een Go-debugsessie, getoond bij stop 4 van 7: regel 42, total += subtotal, is grijs gemarkeerd met de inline waarden total: 19.919 en subtotal: 4.8; het venster Debuggen eronder heeft de banner Stop 4 om 22:33:59, breakpoint: main.checkout (shelf.go:42). Waarden zoals ze toen waren; het programma is doorgelopen, met een link Terug naar de actuele stop, de aanroepstack bij main.checkout, Variabelen met de waarden die sinds stop 3 zijn gewijzigd gemarkeerd, en de console met Recorded stop 1 tot Recorded stop 6](/screenshots/docs/debug-history.png "Een eerdere stop, teruggelezen uit Debuggeschiedenis: een opnamebreakpoint bewaarde zes stops terwijl het programma doorliep.")

Alleen waarden die zijn opgehaald terwijl de stop actueel was, worden bewaard. Een rij die niemand
bij die stop heeft opengeklapt, toont *(niet geopend bij die stop)*, omdat er nooit om de onderliggende items
is gevraagd en het programma verder is gegaan.

**Waardegeschiedenis tonen**, in het rechtsklikmenu van een rij in Variabelen of Watches
(`debug.selectedValueHistory`), somt de waarde van die rij op bij elke bewaarde stop van hetzelfde frame en markeert
de stops waarop die veranderde. Kies er een om naar die stop terug te gaan. Bij een eerdere stop heeft het menu
ook Waarde kopiëren en Naam kopiëren, omdat daar niets kan worden gewijzigd.

De stops worden alleen in het geheugen bewaard, nooit op schijf. Een sessie bewaart er standaard 200
en vergeet de oudste daarboven; **Bewaarde stops** onder **Instellingen →
Debugging → Geschiedenis** zet dat op Uit, 50, 200, 1.000 of 5.000. Een nieuwe sessie
begint met een lege geschiedenis, maar nadat het programma is geëindigd, kun je de stops
van de laatste sessie nog lezen tot je de volgende start.
[Opnamebreakpoints](/docs/debugging-breakpoints#recording-breakpoints) voegen stops aan de geschiedenis toe
zonder het programma te stoppen.

## Threads-weergave

De aanroepstack toont één thread tegelijk, de thread die is gekozen in de threadkeuzelijst
erboven (**Debuggen: Thread kiezen…**, `debug.chooseThread`, opent die
vanaf het toetsenbord). De schakelaar **Threads** naast die keuzelijst
(`debug.toggleThreadsView`) vervangt de frames en de keuzelijst door elke
thread van het programma. **Debuggen: Threads**
(`debug.threads`, ook in **Uitvoeren ▸ Debugger**) opent het venster Debuggen daarop.
Zet de schakelaar uit om de frames weer te zien.

Elke rij noemt een thread en de status ervan: **Draait**, of onderbroken en waarom:

- **Onderbroken bij een breakpoint**
- **Onderbroken na een stap**
- **Onderbroken bij een exceptie**
- **Gepauzeerd**
- **Onderbroken bij de start**
- **Onderbroken bij het betreden van een methode**
- **Onderbroken bij een veldtoegang**

De thread op het scherm, waarvan het venster Debuggen de frames en variabelen toont, is
vet en gemarkeerd met ▶. De eigen huishoudthreads van de JVM worden weggelaten, tenzij er een
onderbroken is.

Klik met rechts op een thread om alleen op die thread te werken:

- **Thread pauzeren** (`debug.pauseSelectedThread`), op een draaiende thread, onderbreekt alleen die thread; de andere
  blijven draaien. De stop wordt getoond, zoals elke stop.
- **Thread hervatten** (`debug.resumeSelectedThread`), op een onderbroken thread, hervat alleen die thread; de
  andere blijven onderbroken. Als het de thread op het scherm was, wordt de volgende onderbroken
  thread getoond.
- **Frames tonen** (`debug.showSelectedThreadFrames`), op een onderbroken thread, zet de schakelaar uit en toont de
  aanroepstack en variabelen van die thread. Enter of dubbelklikken op de rij doet
  hetzelfde.
- **Thread beëindigen** (`debug.terminateSelectedThread`) beëindigt alleen die thread, na een vraag die hem noemt,
  omdat dit niet ongedaan kan worden gemaakt; het programma gaat zonder hem verder. Het is er alleen bij een debugger die één
  thread kan beëindigen, zoals CodeLLDB, netcoredbg of de JavaScript-debugger voor een worker. GDB kan dat niet.

De lijst volgt elke stop en elk Hervatten, en threads die starten of eindigen terwijl
het programma draait, werken hem bij.

Met Python (debugpy) pauzeren of hervatten Thread pauzeren en Thread hervatten het hele
programma, niet één thread.

## Threaddump

**Debuggen: Threaddump** (`debug.threadDump`, ook in **Uitvoeren ▸ Debugger** en de
rechtsklikmenu's van de [Threads-weergave](#threads-view) en de aanroepstack)
toont elke thread van het programma met zijn aanroepstack, in een eigen venster,
zoals Get Thread Dump van IntelliJ IDEA doet. De threads staan links
met hun status, de thread op het scherm eerst; de aanroepstack van de geselecteerde staat
rechts.

Het werkt ook op een draaiend programma: Editora pauzeert het even, neemt de
dump en laat het verdergaan, zonder de editor te verplaatsen naar waar het was. Zo
zie je wat een programma dat vastloopt aan het doen is. Bij een gepauzeerd programma is de dump
van de stop.

- **Identieke stacks samenvoegen**, standaard aan, zet threads waarvan de stacks
  gelijk zijn in één rij, zoals *worker-0 en 19 andere*, zodat twintig poolworkers
  die op één plek wachten als één lezen.
- Het veld **Threads en frames filteren** vindt een thread op zijn naam of op de
  tekst van een frame.
- Enter of dubbelklikken op een frame opent de code ervan op de regel, ook nadat het
  programma verder is gegaan: de dump is een momentopname.
- **Kopiëren** (`debug.copyDump`) zet de dump als tekst op het klembord, opgemaakt
  zoals `jstack` er een afdrukt; **Als tekst openen** (`debug.openDumpAsText`) opent
  hem in een alleen-lezen tabblad; **Opnieuw vastleggen** neemt een nieuwe.

Een thread die draaide toen de dump werd genomen, heeft geen aanroepstack, en het
venster zegt dat en stelt Pauzeren en daarna Opnieuw vastleggen voor. Dat gebeurt in Java als
een breakpoint alleen de eigen thread stopt (zie
[Threads in een Java-programma](/docs/java#threads-in-a-java-program)). Threaddump werkt
met Java, Python, Go en elke andere debugger die threads opsomt; de
goroutines van Go worden als threads opgesomd.

## Parallelle stacks

**Debuggen: Parallelle stacks** (`debug.parallelStacks`, naast Threaddump in
**Uitvoeren ▸ Debugger** en de menu's van de Threads-weergave en de aanroepstack) tekent de
aanroepstack van elke thread als één boom, zoals het venster Parallel Stacks van Visual Studio
doet. De buitenste aanroepen staan onderaan. Threads die door dezelfde
aanroepen gingen, delen een vak, dat noemt hoeveel threads het bevat, en de boom vertakt
waar ze verschillende kanten op gingen, zodat twintig workers die op één plek wachten één
vak van twintig threads zijn. Een frame waarvan de threads op verschillende regels van dezelfde
functie staan, zegt *meerdere regels*.

De thread op het scherm is helemaal naar boven gemarkeerd, door elk vak waar hij doorheen gaat
en zijn eigen bovenste frame. Een klik op een frame, of Enter erop, opent de regel ervan.
**Kopiëren** (ook `debug.copyDump`) zet de boom als ingesprongen
tekst op het klembord, en **Opnieuw vastleggen** tekent hem opnieuw. Net als bij Threaddump wordt een draaiend programma even gepauzeerd
en gaat het daarna verder, en threads die bij een stop draaiden, zonder stack om te tekenen,
worden in een notitie geteld. Gecontroleerd met Python, Java en Go.

## Disassembly en geheugen

Voor C, C++, Rust en Go toont het derde gebied van het venster Debuggen de machinecode
en het geheugen van het programma naast de console, zoals VS Code, Visual
Studio en IntelliJ doen. Drie schakelaars in de kop van het gebied wisselen tussen
**Console** (`debug.showConsoleArea`), **Disassembly** en **Geheugen**. **Debuggen: Disassembly tonen**
(`debug.showDisassembly`) en **Debuggen: Geheugen tonen** (`debug.showMemory`), ook
in **Uitvoeren ▸ Debugger**, openen het venster Debuggen daarop. Beide weergaven hebben een
debugger nodig die ze aanbiedt: CodeLLDB, die Rust, C en C++ debugt, GDB, die
C en C++ debugt, en Delve, die Go debugt, doen dat. Met een andere debugger zegt de weergave dat het niet kan.

**Disassembly** toont de machine-instructies rond het geselecteerde frame,
ongeveer 120, met hun adressen. De instructie waar het frame staat, is
gemarkeerd en geselecteerd, en elke reeks instructies is gelabeld met de bronregel
waar die vandaan komt. Dubbelklik op een instructie om de bronregel ervan te openen. De
lijst wordt bij elke stop opnieuw gevuld en als je een ander frame in de aanroepstack
kiest.

![shelf.go gepauzeerd op regel 39 in een Go-programma, met de weergave Disassembly van het venster Debuggen open naast Variabelen: machine-instructies zoals CALL main.discountFor(SB) en MOVSD_XMM X0, 0x58(SP) met hun adressen, reeksen gelabeld shelf.go:37, shelf.go:38 en shelf.go:39, en de instructie waar het frame staat gemarkeerd](/screenshots/docs/debug-disassembly.png "De weergave Disassembly: de instructies rond de gestopte regel, elke reeks gelabeld met de bronregel.")

Terwijl de lijst Disassembly de toetsenbordfocus heeft, stappen **Stap over** en **Stap in**
één instructie tegelijk in plaats van één regel, zoals in de weergave
Disassembly van VS Code. **Debuggen: Instructie overstappen**
(`debug.stepOverInstruction`) en **Debuggen: Instructie instappen**
(`debug.stepIntoInstruction`), in **Uitvoeren ▸ Stappen**, doen het vanaf elke plek; Instructie
instappen volgt een aanroep naar de aangeroepen functie. Met een debugger die
alleen per regel stapt, zeggen ze dat in de statusbalk.

**Geheugen** toont het geheugen van het programma als rijen van 16 bytes: het adres, de
bytes in hexadecimaal, en dezelfde bytes als tekst. Het leest 256 bytes tegelijk;
de knoppen ◀ en ▶ (`debug.memoryPreviousPage`, `debug.memoryNextPage`) tonen
de 256 bytes ervoor of erna. Typ een adres
(`0x…`) of een expressie, zoals de naam van een variabele, in het veld en druk op
Enter: een expressie toont het geheugen waar de waarde ervan staat. **Geheugen bekijken**
(`debug.viewSelectedMemory`), in het rechtsklikmenu van een variabele in Variabelen,
opent de weergave bij die variabele.
Geheugen dat niet kan worden gelezen, of een expressie zonder adres, wordt in de
weergave gemeld.

Om geheugen te wijzigen terwijl het programma gepauzeerd is, dubbelklik je op een rij van de
weergave Geheugen, druk je op F2, of kies je **Bytes bewerken…** in het rechtsklikmenu, en
typ je de nieuwe bytes, in hexadecimaal of als "tekst tussen aanhalingstekens". Alleen de bytes die je
hebt gewijzigd, worden geschreven, en de weergave Geheugen en Variabelen tonen de nieuwe waarden.
Dit werkt met CodeLLDB, GDB en Delve.

Als de debugger meldt dat het geheugen is gewijzigd, bijvoorbeeld nadat je de
waarde van een variabele hebt ingesteld, leest de weergave Geheugen de pagina opnieuw als de wijziging
erop valt.

### Data-breakpoints op een adres

**Debuggen: Data-breakpoint op adres toevoegen…** (`debug.addDataBreakpointAtAddress`),
ook in het rechtsklikmenu van een rij in de weergave Geheugen, stopt het programma als er bytes op
een adres worden geschreven, zoals New Data Breakpoint van Visual Studio. Het vraagt
het adres (vanaf de eerste byte van de geselecteerde rij, of ingetypt als `0x…`) en hoeveel
bytes er bewaakt moeten worden, eerst 4. De lijst Breakpoints toont elk ervan: Enter opent de
weergave Geheugen erbij, en Alt+D verwijdert het. Een adres hoort bij één uitvoering van het
programma en verschuift van uitvoering tot uitvoering, dus deze gelden voor de debugsessie en worden
niet opgeslagen. Ze hebben een debugger nodig die geheugen op adres bewaakt (DAP's
`supportsDataBreakpointBytes`), zoals CodeLLDB; de debugadapter van GDB biedt
geen data-breakpoints, dus de opdracht zegt dat daar.

### Instructiebreakpoints

Klik in de weergave Disassembly op de marge vóór het adres van een instructie,
druk op F9, of gebruik het rechtsklikmenu van de rij om een breakpoint op die ene
machine-instructie te zetten. Het programma stopt daar, en de weergave Disassembly opent
erbij. **Breakpoint bewerken…** op de rij geeft het een voorwaarde en een aantal hits,
zoals een regelbreakpoint heeft. De lijst Breakpoints toont ook de
instructiebreakpoints van de sessie: Enter opent de weergave Disassembly bij een ervan, en
Alt+D verwijdert het. Een adres hoort bij één uitvoering van het programma, dus
instructiebreakpoints gelden voor de debugsessie. Ze werken met CodeLLDB, GDB en Delve.

## Geladen bronnen en modules

Terwijl een sessie loopt, tonen twee lijsten wat het programma heeft geladen. Beide staan in
**Uitvoeren ▸ Debugger** en het palet, waar ze grijs zijn als er geen sessie
loopt.

**Debuggen: Geladen bronnen…** (`debug.loadedSources`), zoals Loaded
Scripts van VS Code, somt de scripts en bronbestanden op die het programma heeft geladen: de
bestanden van je project eerst, dan andere bestanden, dan code die de debugger alleen in het
geheugen heeft, zoals de eigen modules van Node.js (`<node_internals>/…`) en code die
via `eval` is uitgevoerd. Typ om te filteren. Enter op een bestand opent het in zijn tabblad, waar
breakpoints werken zoals overal. Enter op code in het geheugen opent die alleen-lezen, met
de tekst die de debugger geeft, zoals [Code zonder bestand](#code-without-a-file)
beschrijft.

![De lijst Debuggen: Geladen bronnen… boven een gepauzeerde JavaScript-sessie: shelf.js eerst, gemarkeerd als projectmap, dan \<node_internals\>/_http_agent, _http_client, async_hooks, buffer en andere, elk gemarkeerd als alleen-lezen, van de debugger · Overgeslagen door skipFiles](/screenshots/docs/debug-loaded-sources.png "Geladen bronnen in een Node.js-sessie: het bestand van het project eerst, dan de eigen modules van Node.js.")

**Debuggen: Modules…** (`debug.modules`), zoals het venster Modules van Visual Studio,
somt de bibliotheken, assembly's of modules op die het programma heeft geladen, je eigen code
eerst. Elke rij toont wat de debugger erover zegt: of de symbolen
geladen zijn, de versie, of het je eigen code is of geoptimaliseerd, het adresbereik,
en het pad. Enter of Alt+C kopieert het pad van de module.

![De lijst Debuggen: Modules… boven een C#-sessie gepauzeerd in Checkout.cs: Shelf.dll eerst met Symbols loaded. en het pad in de map bin/Debug/net10.0 van het project, dan System.Collections.dll, System.Console.dll, System.Linq.dll, System.Private.CoreLib.dll, System.Runtime.dll en System.Runtime.InteropServices.dll, elk met Symbols not found. en het pad in de gedeelde .NET-runtime](/screenshots/docs/debug-modules.png "Modules in een C#-sessie: de eigen assembly van het programma eerst, met de symbolen geladen, dan de .NET-assembly's die het gebruikt.")

Welke lijst een debugger vult:

| Debugger | Geladen bronnen | Modules |
| --- | --- | --- |
| JavaScript en TypeScript (vscode-js-debug) | ja | nee |
| Rust, C en C++ (CodeLLDB) | nee | ja, met symboolstatus |
| C# (netcoredbg) | nee | ja |
| Python (debugpy) | nee | de modules waarvan de code onder de debugger heeft gedraaid, zoals je script als `__main__`; niet elke import |
| Java, Go | nee | nee |

Als de debugger een lijst niet vult, zoals die van Java en Go er geen van beide vullen, zegt de
opdracht dat in de statusbalk. De lijsten volgen het programma terwijl
het draait: een bron of module die het ontlaadt, valt weg.

## Code zonder bestand

Als een JavaScript- of TypeScript-programma stopt in, of instapt in, code die de
debugger alleen in het geheugen heeft, zoals code die via `eval` is uitgevoerd, opent die code in een alleen-lezen tabblad, genoemd zoals de debugger het noemt
(zoals `<eval>/VM46947589`), met de huidige regel gemarkeerd, zoals VS Code het
toont. Het tabblad opent één keer per
sessie; een latere stop in dezelfde code brengt het naar voren. De aanroepstack
toont zulke frames zoals elk ander, en klikken op een ervan opent de code.

![Een alleen-lezen tabblad met de naam \<eval\>/VM46947589 met de vijf regels van een functie report, regel 3 debugger; gemarkeerd als de huidige regel, en het venster Debuggen met de aanroepstack global.report:3, VM46947589 boven \<anonymous\>:26, shelf.js](/screenshots/docs/debug-eval-source.png "Code die via eval is uitgevoerd, alleen-lezen getoond waar die stopte.")

In dat tabblad kunnen breakpoints worden gezet. Ze gelden alleen voor die debugsessie:
ze worden niet opgeslagen en verdwijnen als de sessie eindigt, omdat de code alleen
in die uitvoering van het programma bestaat.

Een pauze terwijl het programma wacht in de eigen code van Node.js, bijvoorbeeld in een timer,
toont nog steeds je eigen regel, niet de internals van Node.js. De debugger van Python
laat code die via `exec` is uitgevoerd standaard uit de aanroepstack weg, dus in de praktijk
is dit voor JavaScript en TypeScript. Een eerdere stop in zulke code, bekeken in
[Debuggeschiedenis](#debug-history), zegt nog steeds dat er geen bron is.
