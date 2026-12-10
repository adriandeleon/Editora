---
title: Breakpoints
description: "Regel-, voorwaardelijke, logpoint-, tijdelijke, getriggerde, lambda-, inline, methode-, veld- en exception-breakpoints, en ze beheren, groeperen en delen."
source: c3e0b7b9a38c
---

Onderdeel van [Debugging](/docs/debugging), dat een sessie start, het venster Debuggen beschrijft en elke debuggeropdracht opsomt.

Breakpoints staan in een strook helemaal links in de marge en worden per project opgeslagen. Klik
op de strook om er een te zetten of te verwijderen; elk soort hieronder heeft een eigen opdracht en symbool.

## Breakpoint bewerken

**Breakpoint bewerken** (`debug.editBreakpoint`, `C-c C-d e` in het sneltoetsenschema van Emacs,
ook in het rechtsklikmenu van een breakpoint) is een formulier met een **voorwaarde**, een **aantal hits**, een **logbericht**
(dat er een [logpoint](#logpoints) van maakt dat logt en nooit onderbreekt), een
schakelaar **Ingeschakeld**, **Verwijderen na hit**, dat er een
[tijdelijk breakpoint](#temporary-breakpoints) van maakt, **Opnemen en doorgaan**,
dat er een [opnamebreakpoint](#recording-breakpoints) van maakt, **Wachten op**,
dat er een [getriggerd breakpoint](#triggered-breakpoints) van maakt,
**Groep**, dat het in een [groep](#breakpoint-groups) zet, en drie
[filters](#breakpoint-filters) die het beperken tot sommige threads, aanroepers of één
object. De titel noemt het bestand en de regel, zoals *Breakpoint
bewerken — Main.java:27*, en de code van de regel staat boven de velden, omdat
het formulier die regel kan bedekken. Het aantal hits laat het alleen bij die hit stoppen: `5`
stopt bij de vijfde. Python accepteert ook vormen als `>= 3` of `% 2`; de andere
debuggers accepteren alleen een getal, en de hint van het veld zegt welke. Een breakpoint
met een voorwaarde of een aantal hits wordt als voorwaardelijk getekend. Breakpoints in gesloten
bestanden worden ook gerespecteerd.

![Het formulier Breakpoint bewerken voor regel 50 van Shelf.java boven de editor: de code van de regel boven de velden, een veld Voorwaarde met item.price() > 1.0 ingetypt, een leeg Logbericht, een veld Aantal hits met de hint Elke hit — of een getal: 5 stopt bij de vijfde hit, Ingeschakeld aangevinkt, Verwijderen na hit, en de knoppen Annuleren en OK](/screenshots/docs/edit-breakpoint.png "Breakpoint bewerken: een voorwaarde, een aantal hits, of een logbericht dat er een logpoint van maakt.")

## Verplaatste en niet-geverifieerde breakpoints

De debugger kan een breakpoint op een andere regel zetten dan de regel die je koos: in
Python gaat een breakpoint op een lege regel of een commentaarregel naar een nabije regel met code.
Het breakpoint verhuist dan naar die regel, en de statusbalk zegt dat. Als die regel
al een breakpoint heeft, wordt het verplaatste verwijderd en blijft het breakpoint dat er al stond,
met zijn voorwaarde, behouden.

Terwijl een sessie loopt, wordt een breakpoint dat de debugger **niet heeft geverifieerd** (de code ervan
is nog niet geladen, of de regel heeft geen code) als holle ring getekend, met de
uitleg van de debugger als je de muis erop zet. Elk breakpoint is hol vanaf het begin van
de sessie tot de debugger antwoordt, en de markeringen worden weer normaal als
de sessie eindigt.

## Breakpoints beheren

Het symbool van een breakpoint toont het soort zowel met een vorm als met een kleur: een stip voor een
gewoon breakpoint, een ruit voor een logpoint, twee "="-streepjes voor een breakpoint met
een voorwaarde of een aantal hits, een "1" voor een
[tijdelijk breakpoint](#temporary-breakpoints), een λ voor een
[lambdabreakpoint](#lambda-breakpoints), paars met een ring voor een
[opnamebreakpoint](#recording-breakpoints), een zandloper voor een
[getriggerd breakpoint](#triggered-breakpoints), en grijs voor een uitgeschakeld breakpoint. Java-[methode-breakpoints
en veld-watchpoints](#method-breakpoints-and-field-watchpoints)
hebben eigen markeringen op de regel van hun member.
De tooltip noemt de voorwaarde, het logbericht, het aantal hits en de groep, en zegt wanneer het
uitgeschakeld is, na een hit wordt verwijderd, in Debuggeschiedenis wordt opgenomen, of op een ander
breakpoint wacht. Een aantal
hits stopt ook in Java bij die hit: `3` stopt de derde keer dat de regel wordt uitgevoerd.

Klik met rechts op een symbool voor **Breakpoint bewerken…**, **Breakpoint inschakelen** of
**Breakpoint uitschakelen**, **Breakpoint verwijderen**, **Getriggerd breakpoint toevoegen…**,
**Breakpoint naar groep verplaatsen…** en **Breakpoints…**; op een regel waar een
lambda begint of, in JavaScript en TypeScript, een functie, heeft het menu ook
**Op de regel stoppen** en **Stoppen in lambda n** (zie
[Lambdabreakpoints](#lambda-breakpoints)). Het rechtsklikmenu van de editor heeft een
submenu **Breakpoints** met elke breakpointactie voor de regel: Breakpoint
in-/uitschakelen, Tijdelijk breakpoint in-/uitschakelen, Opnamebreakpoint in-/uitschakelen,
Lambdabreakpoint in-/uitschakelen op een regel waar een lambda begint, Logpoint toevoegen, Getriggerd
breakpoint toevoegen, Breakpoint bewerken, Breakpoint naar groep verplaatsen, Breakpoint
in-/uitschakelen, en daarna Breakpoints… en Breakpoints dempen. Terwijl het programma
gepauzeerd is, heeft het menu van de editor ook Uitvoeren tot cursor,
[Uitvoeren tot cursor forceren](/docs/debugging-values#force-run-to-cursor), Waarde bij cursor tonen,
[Expressie evalueren](/docs/debugging-values#the-evaluate-window) en Aan watches toevoegen.

Klik op de strook in de marge om een breakpoint aan of uit te zetten; Shift+klik erop om een
[logpoint](#logpoints) toe te voegen. Een breakpoint kan niet worden gezet op een lege regel of op een regel met alleen
commentaar; de statusbalk zegt dat. Verwijderen kan altijd. Een regel met
alleen een sluitende `}` krijgt wel een breakpoint.

Een breakpoint verwijderen dat je hebt ingericht, vraagt niets: een met een voorwaarde, een logbericht,
een aantal hits, een groep of een filter, een methode-breakpoint of veld-watchpoint
met een voorwaarde, of een
[exception-breakpoint per type](#exception-breakpoints-by-type). De statusbalk
zegt dat het is verwijderd, en
[**Bewerken: Laatste verwijdering ongedaan maken**](/docs/undo-history#undo-last-removal)
(`edit.undoRemoval`, in het menu Bewerken; geen toets tot je er een toekent) zet het
laatste terug zoals het was, met zijn voorwaarde, groep en filters. Het doet
hetzelfde voor een [watch](/docs/debugging-values#watches) en een [vastgezette waarde](/docs/debugging-values#pinned-values). Als het breakpoint
niet terug kan waar het was (het bestand is gesloten, de regel luidt anders,
of er staat een nieuw breakpoint op), zegt het dat en verandert het niets. Een gewoon
breakpoint wordt niet bijgehouden: een klik zet het weer.

**Debuggen: Breakpoints…** (`C-c C-d l`; Ctrl+Shift+F8 in het sneltoetsenschema van IntelliJ,
⇧⌘F8 op macOS) toont elk breakpoint. Elke rij heeft het margesymbool voor het soort, het bestand,
de regel en de code, en daaronder wat het doet (de voorwaarde of het logbericht) en
de map, relatief aan het project (geen voor een bestand in de projectmap), of met
je thuismap ingekort tot `~`. Zonder breakpoints zegt de lijst hoe je er een
zet. Een breakpoint dat op een ander wacht, zegt op welk, zoals *Wacht tot
shelf.js:12 wordt geraakt*, en een breakpoint in een [groep](#breakpoint-groups) noemt die, zoals
*Groep: checkout*. Typ om te filteren, op bestand, code of groepsnaam; Enter springt
naar het geselecteerde breakpoint, Alt+E schakelt het in of uit, Alt+D verwijdert het,
Alt+G zet de hele groep ervan aan of uit, en Alt+M dempt ze allemaal. Deze toetsen zijn
eigen aan de lijst in elk sneltoetsenschema: in Emacs start Alt+G hier niet de `M-g`-toetsen
om ergens naartoe te gaan. Java-[methode-breakpoints
en veld-watchpoints](#method-breakpoints-and-field-watchpoints)
staan na de regelbreakpoints.

**Debuggen: Breakpoints dempen** (`C-c C-d m`) zet elk breakpoint uit zonder
het te verwijderen, tot je de opdracht opnieuw uitvoert. Het zorgt er ook voor dat exception-breakpoints
het programma niet stoppen; je keuzes voor opgevangen en niet-opgevangen uitzonderingen komen terug als je het
uitzet. Terwijl breakpoints gedempt zijn, is elk symbool vervaagd, zegt de tooltip van een symbool
dat geen enkel ervan het programma stopt, is Breakpoints dempen aangevinkt in
Uitvoeren ▸ Breakpoints, en zegt de statusregel van het venster Debuggen "breakpoints gedempt".
Editora onthoudt de keuze per project, dus een gedempt project is nog steeds gedempt
als je het opnieuw opent. **Debuggen: Breakpoint in-/uitschakelen** (`C-c C-d t`)
schakelt het breakpoint op de cursorregel om. Deze opdrachten staan in
**Uitvoeren ▸ Breakpoints**.

## Logpoints

Een logpoint logt een bericht elke keer dat zijn regel wordt uitgevoerd, en het programma gaat door
zonder te stoppen, als een `print` die je niet aan de code hoeft toe te voegen en weer
hoeft te verwijderen. IntelliJ IDEA noemt dit niet-onderbrekende breakpoints met een logbericht,
en VS Code noemt ze logpoints.

Om er in één stap een toe te voegen, **Shift+klik** je op de breakpointmarge van de regel,
zoals in IntelliJ, of voer je **Debuggen: Logpoint toevoegen…** (`debug.addLogpoint`;
`C-c C-d g` in het sneltoetsenschema van Emacs) uit op de cursorregel. Het staat ook in het
submenu **Breakpoints** van het rechtsklikmenu van de editor en in **Uitvoeren ▸ Breakpoints**. Een klein formulier,
*Logpoint toevoegen* met het bestand en de regel in de titel, vraagt alleen om het
**Logbericht**. Zet een expressie tussen accolades om de waarde ervan op te nemen:
`{item.name}: total = {total}`. Terwijl het programma gepauzeerd is, vult het veld
de `{expression}` bij de cursor aan, zoals het volledige formulier
[Breakpoint bewerken](#edit-breakpoint) doet.

![Het formulier Logpoint toevoegen — shelf.js:13 boven de editor: de code van de regel total += subtotal; boven een veld Logbericht met {item.name}: total = {total}, een hint dat het telkens wordt gelogd als de regel wordt uitgevoerd en het programma niet onderbreekt, en de knoppen Annuleren en OK](/screenshots/docs/debug-add-logpoint.png "Logpoint toevoegen vraagt alleen om het bericht; accolades nemen een waarde op.")

OK maakt van de regel een logpoint, getekend als blauwe ruit, en de statusbalk zegt
dat het logt en nooit onderbreekt. OK is grijs zolang het bericht leeg is, zodat het
formulier nooit een breakpoint achterlaat dat het programma stopt; Annuleren voegt niets toe.
Op een regel die al een breakpoint heeft, opent het formulier met het huidige
bericht, en OK wijzigt alleen het bericht: de voorwaarde en het aantal hits blijven.
Een regel zonder code wordt geweigerd, net als voor een breakpoint. Een gewone klik in de
marge zet nog steeds een gewoon breakpoint aan of uit.

Elke keer dat de regel wordt uitgevoerd, verschijnt het bericht, met de waarden ingevuld, in
de console van het venster Debuggen. Een voorwaarde of een aantal hits, ingesteld in
**Breakpoint bewerken**, bepaalt bij welke uitvoeringen van de regel er wordt gelogd.

Een bericht kan ook zeggen waar het werd uitgevoerd, met de tracepoint-tokens van Visual Studio:
`$FUNCTION` voor de functie of methode, `$CALLER` voor degene die haar aanriep,
`$CALLSTACK` voor de hele aanroepstack (één frame per regel, onder het bericht),
en `$TID` en `$TNAME` voor het id en de naam van de thread, zoals in
`total = {total} in $FUNCTION, called from $CALLER`. Geen enkele debugger kent deze
tokens, dus een logpoint dat er een gebruikt, pauzeert het programma kort bij elke hit
terwijl Editora het bericht schrijft, en laat het dan doorgaan.

![Een JavaScript-sessie gepauzeerd op regel 20 van shelf.js, de blauwe ruit van het logpoint op regel 13, en de console van het venster Debuggen met vier gelogde regels: 'Pencil': total = 0, 'Notebook': total = 4.800000000000001, 'Stapler': total = 13.05 en 'Marker': total = 21.950000000000003](/screenshots/docs/debug-logpoint-console.png "Elke doorgang door de lus logt een regel in de console; het programma stopte daar nooit.")

De eigen JVM-debugger van Editora, die [Groovy](/docs/groovy#debugging),
[Kotlin](/docs/kotlin#debugging), [Clojure](/docs/clojure#debugging) en
[Scala-scripts](/docs/scala#debugging) debugt, ondersteunt nog geen logpoints: een
logpoint wordt daar niet gezet, en de tooltip zegt waarom. netcoredbg, de C#-debugger, logt ze niet zelf, dus
doet Editora het: bij elke hit pauzeert het programma kort, wordt elke `{expression}`
geëvalueerd waar het stopte, wordt het bericht in de Debug-console geschreven, en
gaat het programma door. De editor gaat niet naar de regel, en de stop wordt niet
bewaard in [Debuggeschiedenis](/docs/debugging-threads#debug-history).

## Tijdelijke breakpoints

Een tijdelijk breakpoint wordt verwijderd zodra het programma erop stopt, dus het stopt
het programma maar één keer. **Debuggen: Tijdelijk breakpoint in-/uitschakelen**
(`C-c C-d 1`; Ctrl+Alt+Shift+F8 in het sneltoetsenschema van IntelliJ, ⌥⇧⌘F8 op macOS) werkt
op de cursorregel:

- op een regel zonder breakpoint voegt het een tijdelijk breakpoint toe;
- op een regel met een gewoon breakpoint maakt het dat breakpoint tijdelijk,
  met behoud van de voorwaarde en het aantal hits;
- op een regel met een tijdelijk breakpoint verwijdert het dat.

De opdracht staat ook in **Uitvoeren ▸ Breakpoints** en in het submenu **Breakpoints** van het
rechtsklikmenu van de editor. In **Breakpoint bewerken** maakt **Verwijderen na hit** van elk breakpoint een
tijdelijk breakpoint, of weer niet.

De stip van een tijdelijk breakpoint draagt een "1" (een met een voorwaarde of een aantal hits
toont in plaats daarvan de "="-streepjes), en de tooltip en de rij ervan in **Debuggen: Breakpoints…**
zeggen *Verwijderd na hit*. Als het programma erop stopt, verwijdert Editora het, ook
uit de lopende sessie, en zegt de statusbalk *Tijdelijk breakpoint op regel
N geraakt en verwijderd.* Een tijdelijk breakpoint met een voorwaarde of een aantal hits wordt
pas verwijderd als het het programma echt stopt. Een logpoint stopt het
programma nooit, dus het wordt nooit verwijderd.

## Opnamebreakpoints

Een opnamebreakpoint bewaart een stop in plaats van gestopt te blijven. Elke keer dat het
wordt geraakt, bewaart [Debuggeschiedenis](/docs/debugging-threads#debug-history) die stop, met de aanroepstack,
de lokale waarden van het gestopte frame, je watches en de inline waarden van de regel,
en het programma gaat meteen door. De editor springt niet naar de regel, en de
Debug-console noteert elke stop als *Stop n vastgelegd:* gevolgd door waar die was.
Daarna lezen Terug, Vooruit en Waardegeschiedenis tonen de opgenomen stops zoals
elke andere, zodat je kunt volgen hoe een waarde veranderde over veel doorgangen van een lus
zonder door elke doorgang te stappen. Dit is wat de tracepoints van Visual Studio en
de niet-onderbrekende breakpoints van IntelliJ doen, met de waarden bewaard in plaats van
gelogd.

**Debuggen: Opnamebreakpoint in-/uitschakelen** (`debug.toggleRecordingBreakpoint`, in
**Uitvoeren ▸ Breakpoints** en het submenu **Breakpoints** van het rechtsklikmenu van de editor) werkt
op de cursorregel:

- op een regel zonder breakpoint voegt het een opnamebreakpoint toe;
- op een regel met een gewoon breakpoint laat het dat breakpoint opnemen,
  met behoud van de voorwaarde en het aantal hits;
- op een regel met een opnamebreakpoint verwijdert het dat.

In **Breakpoint bewerken** maakt **Opnemen en doorgaan** van elk breakpoint een
opnamebreakpoint, of weer niet. Een opnamebreakpoint wordt paars met een ring getekend,
en de tooltip zegt *Opgenomen in Debuggeschiedenis; het programma gaat door*. Een
voorwaarde of een aantal hits bepaalt nog steeds wanneer het opneemt. Een logpoint stopt
het programma nooit, dus het neemt niets op.

Een sessie neemt hoogstens 500 stops op. Daarna stopt een opnamebreakpoint
het programma zoals een gewoon breakpoint dat doet, en zegt de statusbalk waarom. Het
stopt ook zoals gewoonlijk als Debuggeschiedenis is uitgezet in **Instellingen → Debugging →
Geschiedenis**, omdat er dan geen plek is om de stop te bewaren.

## Getriggerde breakpoints

Een getriggerd breakpoint wacht tot een ander breakpoint wordt geraakt. Tot dan
stopt het het programma niet; vanaf dat moment stopt het zoals elk ander breakpoint,
voor de rest van die debugsessie. De volgende sessie wacht het opnieuw. Gebruik er een
als een regel vaak wordt uitgevoerd maar pas van belang is nadat er iets anders is gebeurd: een
breakpoint in een lus dat pas moet stoppen zodra een bepaald verzoek is
binnengekomen, bijvoorbeeld. Dit is het triggered breakpoint van VS Code,
*Disable until hitting the following breakpoint* van IntelliJ IDEA en *Only
enable when the following breakpoint is hit* van Visual Studio.

**Debuggen: Getriggerd breakpoint toevoegen…** (`debug.addTriggeredBreakpoint`) werkt op
de cursorregel. Het toont de andere regelbreakpoints, met hun bestand, regel en
code; kies het breakpoint waarop gewacht moet worden. De regel krijgt een breakpoint als hij er geen heeft,
en een gewoon breakpoint behoudt zijn voorwaarde en aantal hits. Het breakpoint waarop het al
wacht, is aangevinkt, en dat opnieuw kiezen laat het breakpoint weer gewoon
stoppen. De lijst laat elk breakpoint weg dat, direct of via
andere, op dit breakpoint wacht, zodat twee breakpoints nooit op elkaar wachten. Zonder
ander breakpoint om op te wachten zegt de statusbalk dat je dat eerst moet zetten. De
opdracht staat in het palet, in **Uitvoeren ▸ Breakpoints**, in het submenu **Breakpoints** van het
rechtsklikmenu van de editor en in het margemenu van een breakpoint. In **Breakpoint
bewerken** doet het veld **Wachten op** hetzelfde; kies *Geen ander
breakpoint* om niet meer te wachten.

![shelf.js met breakpoints op regel 12 en 13 en, op regel 21, een breakpoint met een zandloper; boven de editor de lijst Debuggen: Getriggerd breakpoint toevoegen… voor regel 21 met shelf.js:12 const subtotal = item.price * item.qty; aangevinkt en shelf.js:13 total += subtotal; eronder](/screenshots/docs/debug-triggered-breakpoint.png "Een getriggerd breakpoint op regel 21 wacht op het breakpoint op regel 12.")

Een getriggerd breakpoint draagt een zandloper op zijn stip, en de tooltip zegt
*Wacht tot shelf.js:12 wordt geraakt*. Terwijl een sessie loopt en de trigger nog niet
is geraakt, wordt het hol getekend en zegt de tooltip *Wachten: shelf.js:12 is in deze sessie niet
geraakt*. Als de trigger het programma stopt, zeggen de statusbalk
en de Debug-console dat, zoals *shelf.js:12 is geraakt: het breakpoint dat
erop wacht stopt nu*. Een [opnamebreakpoint](#recording-breakpoints) kan
ook een trigger zijn: het neemt de stop op en laat de wachtende breakpoints stoppen.

Het wachten gebeurt door Editora, niet door de debugger, dus getriggerde breakpoints
werken met elke debugger die Editora draait, en in bestanden die niet open zijn. Ze worden
opgeslagen met de breakpoints van het project, en de koppeling blijft bestaan als je het bestand bewerkt
en de regels verschuiven. Als je het breakpoint verwijdert waarop het wacht, wordt een getriggerd
breakpoint een gewoon breakpoint en stopt het meteen. Alleen regelbreakpoints kunnen
triggers zijn; een [methode-breakpoint of veld-watchpoint](#method-breakpoints-and-field-watchpoints)
niet.

## Breakpointfilters

Een breakpoint op een regel waar veel threads of aanroepers langskomen, kan worden ingesteld om
alleen te stoppen voor degene die je interesseren, zoals de breakpointfilters van IntelliJ IDEA doen.
[Breakpoint bewerken](#edit-breakpoint) heeft daar drie velden voor:

- **Alleen in threads:** stopt alleen in threads waarvan de naam overeenkomt, zoals
  `worker-*`.
- **Alleen bij aanroep vanuit:** stopt alleen als de functie die deze aanriep
  overeenkomt, zoals `OrderService.save`.
- **Alleen op het gemarkeerde object:** stopt alleen als `this` (`self` in Python, Ruby
  en Rust, `$this` in PHP) het object is dat je dat label gaf met
  [Object markeren](/docs/debugging-values#marking-objects).

Patronen worden door komma's gescheiden, `*` en `?` zijn jokertekens, `!` vóór een
patroon sluit het uit, en hoofdletters tellen niet: `worker-*, !worker-0` is elke
worker behalve de eerste. Een breakpoint met filters wordt als voorwaardelijk getekend, en
de tooltip en de lijst met breakpoints noemen ze, zoals *Alleen in threads:
`worker-*`*.

De filters worden door Editora gecontroleerd, niet door de debugger, dus ze werken met
elke taal. Bij elke hit kijkt Editora naar de thread, de aanroeper en het
object, en als er een niet overeenkomt, laat het het programma doorgaan zonder de
stop te tonen. Het [aantal hits](#edit-breakpoint) en het
[logbericht](#logpoints) van een gefilterd breakpoint tellen alleen de hits die door de filters komen.

Om op één object te stoppen, markeer je het bij de eerste stop van het breakpoint: zolang geen object
het label draagt, laat het instantiefilter elke hit door, en zodra er een
het draagt, zijn de volgende stops die van dat object.

## Breakpointgroepen

Breakpoints kunnen in groepen met een naam worden gezet, zoals in IntelliJ IDEA, en een hele groep
kan in één keer worden in- of uitgeschakeld: de breakpoints voor één bug, of voor één deel van het
programma, kunnen blijven staan terwijl je aan iets anders werkt.

**Debuggen: Breakpoint naar groep verplaatsen…** (`debug.moveBreakpointToGroup`) vraagt om
de groep van het breakpoint op de cursorregel: kies een van de bestaande groepen,
typ een nieuwe naam, of laat het leeg voor geen groep. Het staat in **Uitvoeren ▸ Breakpoints**, in het
submenu **Breakpoints** van het rechtsklikmenu van de editor en in het margemenu van een breakpoint. Op
een regel zonder breakpoint zegt de statusbalk dat. In **Breakpoint bewerken**
doet het veld **Groep** hetzelfde.

**Debuggen: Breakpointgroep in-/uitschakelen…** (`debug.toggleBreakpointGroup`)
toont de groepen, elk met het aantal breakpoints, aangevinkt (✓) als ze
allemaal aan staan en gemarkeerd met – als alleen sommige aan staan. Een groep kiezen zet al zijn
breakpoints aan, of allemaal uit als ze al allemaal aan staan. Een lopende sessie
hoort het meteen. Breakpoints in bestanden die niet open zijn, volgen ook, en net zo
methode-breakpoints en veld-watchpoints die in een groep kwamen via
[een geïmporteerd bestand](#exporting-and-importing-breakpoints).

In **Debuggen: Breakpoints…** noemt elke rij zijn groep, toont het typen van de naam van een groep
de breakpoints ervan, en zet Alt+G de groep van de geselecteerde rij aan of uit.

![De lijst Breakpoints boven shelf.js: shelf.js:12 en shelf.js:13, hol, gemarkeerd Uitgeschakeld · Groep: checkout, en shelf.js:21 gemarkeerd Wacht tot shelf.js:12 wordt geraakt · Groep: report; de toetsenregel eindigt met Alt+G groep aan/uit en Alt+M alles dempen](/screenshots/docs/debug-breakpoint-groups.png "De lijst Breakpoints met de groep checkout uitgeschakeld.")

## Breakpoints exporteren en importeren

**Debuggen: Breakpoints exporteren…** (`debug.exportBreakpoints`) schrijft je
breakpoints naar een bestand dat je kunt bewaren of met een teamgenoot delen, zoals
Export Breakpoints van Visual Studio doet. Als sommige breakpoints in groepen zitten, vraagt het eerst
of het ze allemaal moet schrijven of die van één groep. Het bestand bewaart van elk
breakpoint de voorwaarde, het logbericht, het aantal hits, de lambda's, of het opneemt of
na een hit wordt verwijderd, de groep, en het breakpoint waarop het wacht, samen met
methode-breakpoints en veld-watchpoints. Bestanden binnen het project worden
relatief aan het project geschreven, zodat het bestand werkt in een andere kopie van het project. De code van een
regel in een [versleuteld bestand](/docs/encrypted-files) wordt eruit weggelaten.

**Debuggen: Breakpoints importeren…** (`debug.importBreakpoints`) zet de breakpoints
van zo'n bestand opnieuw. Elk breakpoint komt op de regel waar zijn code nu staat, zodat bewerkingen
sinds de export het niet op de verkeerde regel zetten. Een regel die al een
breakpoint heeft, houdt het zijne, en breakpoints in bestanden die er niet zijn, worden
overgeslagen. De statusbalk telt ze, zoals *5 breakpoints geïmporteerd; 1 al
ingesteld, 0 in bestanden die niet gevonden zijn.* Een lopende sessie krijgt de geïmporteerde breakpoints
meteen, in open en gesloten bestanden. Een bestand dat geen breakpointbestand van Editora
is, of een dat door een nieuwere Editora is geschreven, wordt geweigerd, en er wordt niets geïmporteerd.

Beide opdrachten staan in **Uitvoeren ▸ Breakpoints** en in het palet.

## Lambdabreakpoints

In Java stopt een regelbreakpoint één keer, als zijn regel wordt uitgevoerd, en nooit binnen een
lambda op die regel. Op `items.forEach(x -> System.out.println(x));`
stopt het voordat `forEach` wordt aangeroepen, niet elke keer dat de body van de lambda draait, omdat de body
later draait, als eigen code. Een lambdabreakpoint stopt daar wel. In JavaScript
en TypeScript geldt hetzelfde voor arrow functions en functie-expressies:
op `items.filter((item) => item.price < 1)` stopt een lambdabreakpoint in
`item.price < 1`, één keer voor elk item.

**Debuggen: Lambdabreakpoint in-/uitschakelen** (`debug.toggleLambdaBreakpoint`) zet een
breakpoint dat stopt binnen de lambda waarin de cursor staat, of de eerste op
de regel van de cursor, elke keer dat de body ervan draait, met de parameters van de lambda in
Variabelen. De toetsen zijn Shift+F9 (⇧F9 op macOS) in de sneltoetsenschema's van VS Code, CUA en Sublime
Text en `C-c C-d S-l` in het sneltoetsenschema van Emacs. Het staat in
**Uitvoeren ▸ Breakpoints**, en in het submenu **Breakpoints** van het rechtsklikmenu van de editor op
een regel waar een lambda begint.

- Op een regel zonder breakpoint voegt het er een toe dat alleen in die lambda stopt.
- Op een regel met een breakpoint voegt het die lambda toe aan de plaatsen waar het stopt.
- Op een lambda waarin het breakpoint al stopt, haalt het de lambda weg, en
  verwijdert het het breakpoint als het nergens anders meer stopt.

De statusbalk zegt welke van de drie, zoals *Breakpoint in lambda 1 op regel 12.* Op een
regel waar geen lambda begint, zegt hij dat, en in andere talen zegt hij dat lambdabreakpoints
voor Java-, JavaScript- en TypeScript-bestanden zijn.

Klik met rechts op de stip van een breakpoint op een regel met lambda's om te kiezen waar het
stopt, in elke combinatie: **Op de regel stoppen** (**Debuggen: Stoppen op de
regel in-/uitschakelen**, `debug.toggleStopOnLine`, op de regel van de cursor), en **Stoppen in lambda 1**,
**Stoppen in lambda 2**… voor elke lambda die op de regel begint, van links geteld,
elk gevolgd door het begin van de lambda.
Er blijft er minstens één aan: als geen enkele lambda is aangevinkt, stopt het breakpoint weer op de
regel.

![Shelf.java met een breakpoint op regel 56, .filter(item -> item.price() < 1.0), met een λ op de stip, en het rechtsklikmenu van de stip: Breakpoint bewerken…, Breakpoint uitschakelen, Breakpoint verwijderen, Op de regel stoppen niet aangevinkt, Stoppen in lambda 1: item -> item.price() < 1.0) aangevinkt, en Breakpoints…](/screenshots/docs/debug-lambda-breakpoint.png "Een lambdabreakpoint: de λ op de stip, en het menu dat kiest waar het stopt.")

Zo'n breakpoint draagt een λ op zijn stip, en de tooltip zegt *Stopt ook in
lambda 1* of *Stopt alleen in lambda 1*. Het behoudt zijn voorwaarde, aantal hits en
logbericht voor elke plaats waar het stopt, en wordt opgeslagen met de
breakpoints van het project. Lambda's worden onthouden via hun nummer op de regel, dus wie eerder
in de regel iets bewerkt, raakt ze niet kwijt; als de regel die lambda niet meer heeft, stopt het
breakpoint in plaats daarvan op de regel.

In JavaScript en TypeScript zijn de lambda's van een regel de arrow functions ervan
(ook `async`-functies en functies met een TypeScript-returntype, zoals
`async (id): Promise<Item> => …`) en de `function`-expressies
die niet aan het begin van de regel staan, zoals een callback die wordt doorgegeven als
`function (item) { … }`. Een functiedeclaratie aan het begin van haar regel heeft geen
lambdabreakpoint nodig: een regelbreakpoint daar stopt er al in. Arrows binnen
strings, template literals en commentaar tellen niet. Het breakpoint stopt waar
de body van de functie begint: de expressie na `=>`, of de eerste instructie
binnen de accolades.

Java, JavaScript en TypeScript hebben lambdabreakpoints. De andere JVM-talen
en de andere debuggers gebruiken regelbreakpoints.

## Inline breakpoints

Een regelbreakpoint stopt waar zijn regel begint. Op `load(); render(items);`
stopt het voordat `load()` draait. Een inline breakpoint stopt in plaats daarvan op een positie verderop in
de regel: vóór `render(items)`, zodra `load()` heeft gedraaid.

**Debuggen: Inline breakpoint in-/uitschakelen** (`debug.toggleInlineBreakpoint`) zet er een
bij de cursor. Het staat in het submenu **Breakpoints** van het rechtsklikmenu van de editor in
Java-, JavaScript- en TypeScript-bestanden, en in het opdrachtpalet; het heeft geen
eigen toets. Waar het komt, hangt af van de debugger:

- **Tijdens het debuggen met de JavaScript-debugger, of met de Java-debugger op een
  regel die al een breakpoint heeft,** vraagt Editora de debugger waar de
  regel kan stoppen. Het breakpoint komt op de laatste van die posities bij of
  vóór de cursor.
- **In JavaScript en TypeScript zonder draaiende debugger** komt het aan het
  begin van het woord bij de cursor. De debugger verplaatst het naar de dichtstbijzijnde plaats waar
  hij kan stoppen als de sessie start.
- **In Java, met de cursor in een lambda,** is het een
  [lambdabreakpoint](#lambda-breakpoints) in die lambda.
- **Andere talen** hebben een draaiende debugger nodig die zegt waar zijn regels kunnen
  stoppen. De debuggers van Python en Rust/C/C++ (CodeLLDB, GDB) geven geen
  kolommen door, dus dit is voorlopig voor JavaScript, TypeScript en Java.

Op een regel zonder breakpoint voegt het er een toe dat alleen daar stopt. Op een regel
met een breakpoint voegt het die positie toe aan waar het stopt. Nogmaals op dezelfde
positie haalt het de positie weg, en verwijdert het het breakpoint als het
nergens anders meer stopt. De statusbalk zegt welke van de twee, zoals
*Inline breakpoint op regel 12, kolom 9.*

Elke positie toont een kleine rode stip in de code, grijs terwijl het breakpoint
uit staat. De stip van het breakpoint in de marge draagt de λ die lambdabreakpoints
hebben, en de tooltip zegt *Stopt ook bij kolom 9* of *Stopt alleen bij kolom 9*.
De posities worden opgeslagen met de breakpoints van het project. Ze volgen het typen op
hun regel; een positie na een regeleinde dat je daar typt of verwijdert, vervalt.

## Methode-breakpoints en veld-watchpoints

In Java kan een breakpoint op een methode of een veld staan in plaats van op een regel.

**Debuggen: Methode-breakpoint in-/uitschakelen** (`debug.toggleMethodBreakpoint`,
`C-c C-d S-m`) stopt het programma als de methode waarin de cursor staat wordt betreden,
voordat de body ervan draait. Het geldt voor elke overload met die naam in die klasse, maar
niet voor de methode in een subklasse. **Debuggen: Veld-watchpoint in-/uitschakelen**
(`debug.toggleFieldWatchpoint`, `C-c C-d S-w`) stopt het programma als het
veld dat op de cursorregel is gedeclareerd een waarde krijgt, in elke instantie van de klasse.
Voer een van beide opnieuw uit op dezelfde methode of hetzelfde veld om het te verwijderen; de statusbalk zegt
wat er is toegevoegd of verwijderd. Beide staan in **Uitvoeren ▸ Breakpoints**. Het sneltoetsenschema van IntelliJ IDEA
heeft er geen toetsen voor.

Buiten een methode of veld vragen ze er een op naam: de klasse, `#`, en de
member, zoals `com.example.Order#total` of `com.example.Order#count`. De
prompt begint met de klasse van de cursor al ingevuld. Een geneste klasse schrijf je met
`$`, zoals in `com.example.Order$Line#price`. `com.example.Order::total` en
`com.example.Order.total()` worden op dezelfde manier gelezen.

Terwijl het programma gepauzeerd is, zet **Breken wanneer waarde wijzigt** in het rechtsklikmenu van de boom
Variabelen (`debug.watchSelectedField`) een veld-watchpoint op het veld dat een rij toont, zoals
een veld van `this` of van een object dat je hebt opengeklapt. Een lokale variabele kan niet worden
bewaakt, en de statusbalk zegt dat.

Methode-breakpoints en veld-watchpoints worden per project opgeslagen met de regelbreakpoints,
en elke Java-sessie krijgt ze. **Debuggen: Breakpoints…** toont
ze na de regelbreakpoints, als *Methode-breakpoint* of *Veld-watchpoint,
stopt bij toewijzing*. Daar schakelt Alt+E er een in of uit, verwijdert Alt+D het,
en opent Enter de methode of het veld, gevonden via de Java-taalserver.
**Breakpoints dempen** dempt ze samen met de andere, en
[Uitvoeren tot cursor forceren](/docs/debugging-values#force-run-to-cursor) loopt eraan voorbij. Als er een het programma stopt,
zegt de statusregel van het venster Debuggen *Onderbroken bij het betreden van een methode* of
*Onderbroken bij een veldtoegang*.

Elk ervan wordt in de marge gemarkeerd op de declaratieregel van zijn member, in een open
Java-bestand: een stip met een pijl erin voor een methode-breakpoint, op de regel van
elke overload waarin het stopt, en een stip met een oog voor een veld-watchpoint. Een
markering is goud als het breakpoint een voorwaarde of een aantal hits heeft, grijs als het
uitgeschakeld is, en vervaagd terwijl breakpoints gedempt zijn. Zet de muis erop om te zien wat het is,
zoals de naam van de methode en *Methode-breakpoint*; klik erop om het te verwijderen.
Klik er met rechts op voor **Breakpoint uitschakelen** of **Breakpoint inschakelen**,
**Methodebreakpoint verwijderen** of **Veldwatchpoint verwijderen**, en
**Breakpoints…**. Vanaf het toetsenbord werken **Debuggen: Methode-breakpoints op regel in- of
uitschakelen** (`debug.toggleMarkedMembersEnabled`) en **Debuggen: Methode-breakpoints
op regel verwijderen** (`debug.removeMarkedMembers`) op de markeringen van
de regel van de cursor. De markering volgt haar member terwijl je bewerkt. Als een regel ook een
regelbreakpoint heeft, toont de marge het regelbreakpoint, en een klik op een
ongemarkeerde regel zet nog steeds een regelbreakpoint.

![Shelf.java met de markering van een veld-watchpoint, een stip met een oog, naast regel 13, private final List\<Item\> items;, en de markering van een methode-breakpoint, een stip met een pijl erin, naast regel 39, Receipt checkout(int limit) {](/screenshots/docs/debug-member-marks.png "Een veld-watchpoint gemarkeerd op zijn veld en een methode-breakpoint op zijn methode.")

De markeringen worden geplaatst op basis van de outline van het bestand die de Java-taalserver levert, dus
zonder de server zijn er geen; de breakpoints stoppen het programma nog steeds. Alleen de
Java-debugger heeft methode-breakpoints en veld-watchpoints.

## Exception-breakpoints

**Debuggen: Exception-breakpoints…** (`debug.toggleExceptionBreakpoints`) toont
de uitzonderingsfilters van de debugger voor de taal van de huidige sessie (of
die van het actieve bestand, als er geen sessie loopt). Een vinkje markeert de filters die
aan staan; er een kiezen zet het aan of uit, ook tijdens een sessie.

| Taal | Filters | Aan bij de start |
| --- | --- | --- |
| Python | Opgeworpen uitzonderingen, Niet-opgevangen uitzonderingen, Door gebruiker niet-opgevangen uitzonderingen | Niet-opgevangen uitzonderingen |
| Java | Opgevangen uitzonderingen, Niet-opgevangen uitzonderingen | geen |
| JavaScript | Opgevangen uitzonderingen, Niet-opgevangen uitzonderingen | geen |
| Groovy, Kotlin, Clojure, Scala | Opgevangen uitzonderingen, Niet-opgevangen uitzonderingen | Niet-opgevangen uitzonderingen |
| Rust | Rust: on panic | Rust: on panic |
| C en C++ (CodeLLDB) | C++: on throw, C++: on catch | C++: on throw |
| C# | C#: user-unhandled exceptions, C#: all exceptions | C#: user-unhandled exceptions |
| Ruby | Ruby: any raised exception, Ruby: RuntimeError | geen |
| PHP | PHP: exceptions, errors, warnings, notices, deprecations, everything | geen |
| Dart en Flutter | Alle uitzonderingen, Niet-opgevangen uitzonderingen | Niet-opgevangen uitzonderingen |
| JavaScript in Firefox | Alle uitzonderingen, Niet-opgevangen uitzonderingen, Debugger Statements | Debugger Statements |

Go heeft er geen om te kiezen: Delve stopt vanzelf bij een panic. De debugger van Lua stopt
ook vanzelf bij een niet-opgevangen fout. Elixir en PowerShell hebben er geen, en Bash
heeft geen uitzonderingen.

### Voorwaarden voor uitzonderingsfilters

Sommige debuggers accepteren een voorwaarde op hun eigen uitzonderingsfilters: Opgevangen en
Niet-opgevangen uitzonderingen van de JavaScript-debugger, bijvoorbeeld.
**Debuggen: Voorwaarde van excepties-filter…** (`debug.exceptionFilterCondition`)
biedt de filters van de debugger van de lopende sessie aan die er een accepteren, en vraagt
om de voorwaarde, die de debugger controleert als er een uitzondering wordt gegooid: hij
stopt alleen als de voorwaarde waar is. Wat een voorwaarde mag noemen, bepaalt de
debugger zelf; de JavaScript-debugger noemt de uitzondering `error`, zoals in
`error.name === "TypeError"` of `error.message.includes("timeout")`. De prompt
zegt wat de debugger Editora erover vertelde. Een filter dat uit staat een voorwaarde geven,
zet het filter aan; een lege voorwaarde wist haar. De lijst
Exception-breakpoints toont de voorwaarde van elk filter na de naam ervan, en de
voorwaarden worden met het project bewaard.

Dit is niet de voorwaarde van een
[exception-breakpoint per type](#exception-breakpoints-by-type), die Editora
evalueert in het frame dat de uitzondering gooide, voor elke debugger. Een filtervoorwaarde is
van de debugger, dus alleen debuggers die er een aanbieden, hebben ze, en pas zodra een
sessie is gestart, kan Editora zien welke van zijn filters er een accepteren.

**Debuggen: Onderbreken bij opgevangen uitzonderingen** stopt overal waar een uitzondering wordt gegooid,
zelfs een die het programma opvangt. **Debuggen: Onderbreken bij niet-opgevangen uitzonderingen** stopt bij
een uitzondering die niets opvangt. Beide staan in Uitvoeren ▸ Breakpoints, aangevinkt als ze aan staan,
en in het menu van de knop ⚠ in de werkbalk van het venster Debuggen. Terwijl een van beide
aan staat, wordt de ⚠ in de accentkleur getekend, en zegt de tooltip welke aan staan.
Ze werken op de taal van de lopende sessie, of anders op die van het actieve bestand, en
Editora onthoudt je keuze per project. Om alleen bij sommige Java-uitzonderingsklassen
te stoppen, zet je ze, door komma's gescheiden, in **Uitzonderingsbreakpoints: alleen deze
klassen** op de kaart Java van **Instellingen → Debugging** (bijvoorbeeld
java.lang.IllegalStateException). Leeg gelaten stoppen beide bij elke uitzondering.

Bij een stop op een uitzondering wordt de regel die haar gooide rood getekend, opent de
[exceptiekaart](#exception-card) eronder, en zijn het type en het
bericht van de uitzondering de bovenste rij van Variabelen.

Een sessie start met de filters die haar debugger standaard aanzet, dus een
Python-programma stopt waar een niet-opgevangen uitzondering wordt opgeworpen, met het
type en het bericht van de uitzondering in het venster Debuggen en de statusbalk. In
Python telt `sys.exit()` met een code die niet nul is ook als niet-opgevangen uitzondering;
Hervatten beëindigt dan het programma. Editora onthoudt je keuze per taal en
per project.

## Exception-breakpoints per type

Om alleen bij sommige uitzonderingen te stoppen, noem je hun type, zoals de exception-breakpoints
van IntelliJ IDEA doen. **Debuggen: Exception-breakpoint toevoegen…**
(`debug.addExceptionBreakpoint`, ook in **Uitvoeren ▸ Breakpoints**) opent een formulier
met:

- **Uitzonderingstype**: een type, of patronen gescheiden door komma's. `*` en `?` zijn
  jokertekens en `!` vóór een patroon laat het weg, dus `java.io.*`, `*Error`
  en `!InterruptedException` werken allemaal. Een patroon komt overeen met het volledige type of het
  laatste deel ervan, dus `KeyError` komt overeen met `KeyError` van Python. Leeg is elk type.
- **Taal**: de taal waarvoor de uitzonderingen bedoeld zijn.
- **Voorwaarde** (optioneel): een expressie die wordt geëvalueerd waar de uitzondering werd
  gegooid. `KeyError` met `order.id == 42` stopt bij de fout van die ene bestelling en
  laat de rest voorbijgaan.
- **Ingeschakeld**.

Als het programma op een uitzondering is gestopt, biedt het formulier het type van die uitzondering
aan. Subklassen komen niet vanzelf overeen: noem ze, of gebruik een patroon
zoals `*IOException`.

Het programma stopt dan alleen bij een uitzondering die overeenkomt; de andere gaan voorbij.
Een uitzondering die niets opvangt, stopt altijd, en terwijl **Debuggen: Onderbreken bij opgevangen
uitzonderingen** aan staat, stopt elke uitzondering zoals voorheen. Als de voorwaarde niet kan worden
geëvalueerd, stopt het programma en zegt de statusbalk waarom.

Exception-breakpoints staan in **Debuggen: Exception-breakpoints…**, na
de eigen filters van de debugger. Kies er een om het te bewerken, uit te zetten of te verwijderen.
Ze worden per project bewaard, met de andere breakpoints, en werken met elke
taal waarvan de debugger bij uitzonderingen stopt.

## Exceptiekaart

Als het programma op een uitzondering stopt, opent er een kaart onder de regel die haar
gooide, één keer per stop. De titel zegt wat voor stop het is:

- **Onafgehandelde exceptie**, in rood, voor een uitzondering die niets opvangt;
- **Exceptie (afgehandeld)** voor een uitzondering die het programma opvangt;
- **Exceptie** als de debugger niet zegt welke van de twee. De Java-debugger zegt
  het wel.

Onder de titel staan het type en het bericht van de uitzondering. Als de debugger
ze stuurt, toont de kaart ook de uitzonderingen die haar veroorzaakten, elk op een
regel **Veroorzaakt door**, en de stacktrace. De debuggers van Python en JavaScript
sturen ze; de Java-debugger stuurt alleen het type en het bericht.

- **Kopiëren** kopieert het type, het bericht, de oorzaken en de stacktrace; dat
  doet **Debuggen: Exception kopiëren** (`debug.copyException`) ook.
- **Niet stoppen bij afgehandelde excepties** verschijnt bij een opgevangen uitzondering terwijl
  **Debuggen: Onderbreken bij opgevangen uitzonderingen** aan staat, en zet dat uit, zodat het programma niet
  meer stopt bij uitzonderingen die het opvangt.

De kaart neemt nooit de focus, dus typen blijft in de editor. Esc in de editor,
het ✕ van de kaart of een klik ergens anders sluit haar, en dat doen ook Hervatten, een stap,
een ander frame kiezen in de aanroepstack, of het einde van de sessie. Ze volgt haar
regel als je scrolt, en sluit als de regel uit beeld verdwijnt.

**Debuggen: Exceptie tonen** (`debug.showException`, in **Uitvoeren ▸ Debugger** terwijl
het programma gepauzeerd is) opent de kaart opnieuw. Als er een ander frame wordt getoond, gaat het eerst
terug naar het frame dat de uitzondering gooide. Als het programma niet op een
uitzondering stopte, zegt de statusbalk dat.
