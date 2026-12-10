---
title: Stappen en waarden inspecteren
description: "Stappen, uitvoeren tot de cursor en achterwaarts stappen; de boom Variabelen, watches, expressies evalueren en de manieren om een waarde te bekijken."
source: 6388f083492c
---

Onderdeel van [Debugging](/docs/debugging), dat een sessie start, het venster Debuggen beschrijft en elke debuggeropdracht opsomt.

## Stappen

Stap over, Stap in en Stap uit verplaatsen het programma regel voor regel, Hervatten
laat het lopen tot het volgende breakpoint, en Pauzeren stopt het waar het is; hun toetsen staan
in [Opdrachten en menu's](/docs/debugging#commands-and-menus).

### Uitvoeren tot cursor forceren

**Uitvoeren tot cursor** (`debug.runToCursor`) laat het programma lopen tot de regel van de cursor
en stopt daar, tenzij een breakpoint onderweg het eerder stopt.
**Uitvoeren tot cursor forceren** (`debug.forceRunToCursor`) loopt tot de regel van de cursor zoals Uitvoeren tot cursor, maar geen
breakpoint of logpoint onderweg stopt het, in geen enkel bestand. Exception-breakpoints
stoppen het programma nog wel. De breakpoints zijn terug bij de volgende stop, waar
die ook is: de regel van de cursor, een exceptie, of Pauzeren. De toetsen zijn `C-c C-d S-u` in
het sneltoetsenschema van Emacs en Ctrl+Alt+F9 (⌥⌘F9 op macOS) in het sneltoetsenschema van IntelliJ IDEA;
het staat ook in **Uitvoeren ▸ Stappen** en, terwijl het programma gepauzeerd is, in het
rechtsklikmenu van de editor.

Terwijl het programma gepauzeerd is, verandert een regelnummer in een pijl als je ernaar wijst,
en de tooltip noemt de regel: klik erop om tot die regel te lopen, zoals Uitvoeren tot cursor
doet, of Shift+klik erop om er langs elk breakpoint onderweg te komen, zoals Uitvoeren
tot cursor forceren doet.

### Naar regel springen

**Naar regel springen** verplaatst het programma naar een andere regel zonder de code
ertussen uit te voeren. Het heeft een debugger nodig die dat kan: debugpy van Python kan het. De debuggers van Java
en JavaScript kunnen het niet, en Naar regel springen zegt dan dat het niet wordt ondersteund.

### Tijd per stap

Na een stap of Hervatten verschijnt de tijd die het programma liep tot het stopte
vaag na de regel waarop het stopte, zoals PerfTips van Visual Studio dat tonen.
**Tonen hoe lang elke stap duurde**, bovenaan **Instellingen → Debugging** (standaard
aan), zet het uit.

### Hier niet in stappen

**Niet instappen**, in **Instellingen → Debugging**, somt code op waar Stap in
overheen gaat: een stap die daar terechtkomt, verlaat die meteen. Een item kan noemen:

- een klasse of package: `com.shop.util.*`
- een module: `requests`
- een functie: `fmt.*`, `std::*`
- een bestand: `**/vendor/**`

`*` staat voor willekeurige tekst. Elk item geldt voor één taal of voor elke taal, en
heeft een eigen aan/uit-schakelaar. **Toevoegen…**, **Bewerken…** en **Verwijderen** wijzigen de lijst.

Om de code toe te voegen waarin je zit, klik je met rechts op een frame in de aanroepstack en kies je
**Hier niet in stappen…** (`debug.dontStepIntoFrame`, ook in
**Uitvoeren ▸ Stappen**). Het biedt de code van het frame aan zoals de taal die noemt: de
klasse in Java, het bestand in Python (of het npm-package in JavaScript), het
package in Go en C#, of de buitenste namespace in C++ en Rust.

Een breakpoint in code op de lijst stopt nog steeds. De debuggers van Java, Python en
JavaScript, en die van de andere JVM-talen, slaan de code zelf over;
met Go, Rust, C en C++ en de rest stapt Editora er weer uit als een stap
daar terechtkomt.

### Achterwaarts stappen

In een sessie die het programma achterwaarts kan laten lopen, heeft het venster Debuggen twee extra
knoppen: **Stap terug** (`debug.stepBack`) gaat terug over de laatste instructie, met de
variabelen zoals ze ervoor waren, en **Achterwaarts hervatten**
(`debug.reverseContinue`) loopt achterwaarts naar het vorige breakpoint, of zo ver
terug als het programma is opgenomen. Beide staan ook in **Uitvoeren ▸ Stappen** en,
in het venster Debuggen, op de toetsen `b` en Shift+C. Anders dan
[Debuggeschiedenis](/docs/debugging-threads#debug-history), die een stop toont zoals die was zonder
het programma aan te raken, verplaatsen deze het programma zelf terug, en kun je van daaruit weer
vooruit stappen.

Voor C en C++ die met **GDB** worden gedebugd (**Debugger voor C en C++** op de
[kaart Rust, C en C++](/docs/c-cpp#debugging) van **Instellingen → Debugging**), zet je
**Uitvoering opnemen** aan (`debug.toggleRecording`, een schakelknop in het venster
Debuggen en in **Uitvoeren ▸ Stappen**) terwijl het programma gepauzeerd is. GDB neemt het programma vanaf daar op, de statusregel
van het venster Debuggen zegt *opnemen*, en Stap terug en Achterwaarts hervatten gaan terug over
wat sindsdien is uitgevoerd. Voer het opnieuw uit om het opnemen te stoppen. Opnemen maakt het programma
veel trager, dus zet het pas aan vlak voor het deel dat je opnieuw wilt afspelen, niet
bij de start. De recorder van GDB heeft niets geïnstalleerd nodig, en neemt standaard tot
200.000 machine-instructies op. In een GDB-sessie zijn Stap terug en
Achterwaarts hervatten er vanaf het begin, maar uitgeschakeld tot Uitvoering opnemen
aan staat.

Een debugger die zegt dat hij zelf achterwaarts kan stappen, wordt gebruikt zoals hij is: de knoppen
verschijnen in zijn sessies, en Uitvoering opnemen is niet nodig. In een sessie die
niet achterwaarts kan lopen, zijn de opdrachten grijs in het opdrachtenpalet en zeggen ze
waarom.

## Waarden inspecteren

De regel waarop het programma is gestopt, is amberkleurig, met een pijl in de marge, en
wordt in beeld gescrold onder een eventuele vaste kop. Inline waarden verschijnen alleen op
de regels tot en met de gestopte regel. Als de taalserver van het bestand kan zeggen
welke waarden bij welke regels horen (LSP-inline-waarden, die de C#-server Roslyn
aanbiedt als je die als C#-server instelt; de meeste servers nog niet),
toont Editora de waarden van de server in plaats van de eigen schatting.
Expressies die de server noemt, worden alleen getoond als het evalueren ervan je
programma niet kan veranderen. De muis boven een naam toont de waarde zodra de
muis stilstaat; namen in commentaar en strings worden overgeslagen. **Debuggen: Waarde bij
cursor tonen** (`C-c C-d v`) doet hetzelfde vanaf het toetsenbord.

Een eenvoudige waarde, zoals een getal, staat op één regel. Een object, array of
collectie verschijnt als een boom die opent met het eerste niveau opengeklapt; klap een
rij open om de velden of elementen te zien. Een Java-`String` toont de hele tekst,
afgebroken, onder een regel die de lengte geeft, met een knop **Waarde kopiëren**. Een
grote array komt een pagina tegelijk: de laatste rij is "Nog N tonen…". Klik met rechts op een
rij voor **Waarde kopiëren**, **Aan watches toevoegen** en **Aan regel vastzetten**, dat
de expressie [vastzet](#pinned-values) aan de regel waarvoor de popup opende; het
menu van een waarde van één regel heeft Waarde kopiëren en Aan regel vastzetten. De popup sluit met Esc of als de muis hem verlaat. Als je hem
opent met Waarde bij cursor tonen, bedient het toetsenbord hem zolang hij open is:

| Toets | Actie |
| --- | --- |
| Up / Down | Tussen rijen bewegen |
| Right | De rij openklappen |
| Left | De rij inklappen, of naar de bovenliggende rij gaan |
| Enter | De rij open- of inklappen, of de volgende pagina laden op "Nog N tonen…" |
| Shift+Enter | De expressie van de rij aan Watches toevoegen |
| Ctrl+C (⌘C op macOS) | De waarde van de rij kopiëren |
| Esc | De popup sluiten |

Elke andere toets sluit de popup en doet het gebruikelijke in de editor. Als de
popup met de muis is geopend, sluit elke toets hem.

Emoji en andere tekens buiten het Basic Multilingual Plane verschijnen zoals
geschreven in Java-stringwaarden: in Variabelen, watches, de hover-popup en
inline waarden. Er blijft één beperking, door een bug in de debugger van de Java-taalserver:
een string die een evaluatie opbouwt, zoals `name + "!"`, en de
tekst binnen een `toString()`-resultaat kunnen zulke tekens nog verminkt tonen.

Na een stap of een andere stop wordt een waarde in Variabelen of Watches die
sinds de vorige stop is gewijzigd **gemarkeerd**: de rij krijgt een tint en de waarde is
vet, met behoud van de kleuren. Elk frame wordt vergeleken met wat datzelfde frame
bij de vorige stop toonde, dus nadat je uit een aanroep stapt, worden de variabelen van de aanroeper
vergeleken met wat ze vóór de aanroep waren. Een variabele die
er eerder niet was, zoals een net gedeclareerde, wordt niet gemarkeerd, en een nieuwe
sessie begint zonder iets om mee te vergelijken. Een ander frame kiezen en terugkomen,
of een waarde instellen, behoudt de markeringen van de huidige stop.

### De boom Variabelen

In de boom Variabelen heeft het rechtsklikmenu **Waarde kopiëren** (een string wordt
gekopieerd zonder aanhalingstekens en escapes), **Naam kopiëren**, **Kopiëren als expressie**,
**Aan watches toevoegen**, dat de hele expressie van de rij toevoegt, zoals
`order.items`, **Waarde instellen…**, **Naar typebron springen**,
[Ga naar index…](#long-lists-and-arrays) op een lange lijst of array, in Java
[Breken wanneer waarde wijzigt](/docs/debugging-breakpoints#method-breakpoints-and-field-watchpoints) op een
veld, [Object markeren…](#marking-objects) op een object,
[Weergeven als](#viewing-a-string-as-json-xml-or-text) op een string, en **Getallen
hexadecimaal tonen**. Ctrl+C (⌘C op macOS) kopieert de geselecteerde waarde, en Delete verwijdert de geselecteerde
[watch](#watches) of het geselecteerde evaluatieresultaat.

**Kopiëren als expressie** kopieert wat de waarde geeft in de gestopte code, zoals de
debugger die zelf noemt: `items.get(0)` in Java of `d['k']` in Python, in plaats
van `items[0]`. Aan watches toevoegen, Waarde instellen en Weergeven als gebruiken dezelfde
expressie. **Naar typebron springen** opent de klasse die de waarde echt heeft, wat
een subklasse van het type van de variabele kan zijn, in je eigen code of in die van de JDK; het
wordt aangeboden waar de taalserver van het bestand een type op naam kan vinden.

Elk van deze rijen is ook een opdracht die op de geselecteerde rij werkt, zodat er
een toets aan kan worden gegeven onder Instellingen → Sneltoetsenschema's: **Debuggen: Geselecteerde waarde kopiëren**
(`debug.copySelectedValue`), **Debuggen: Geselecteerde naam kopiëren**
(`debug.copySelectedName`), **Debuggen: Geselecteerde variabele als expressie kopiëren**
(`debug.copySelectedExpression`), **Debuggen: Geselecteerde aan watch-expressies toevoegen…**
(`debug.watchSelected`) en **Debuggen: Naar bron van type van geselecteerde waarde springen**
(`debug.jumpToSelectedType`); de opdrachten van de andere rijen worden in hun
secties hieronder genoemd.

In Java stelt **Waarde instellen…** een getal, boolean, teken of String rechtstreeks in,
en een `Integer`, een record of een enum-variabele door wat je typt als
expressie toe te wijzen, zoals `Color.RED`.

In Java toont een object waarvan de klasse een eigen `toString()` heeft, zoals een record, een
enum of een datum, die tekst na het type, bijvoorbeeld
`Main$Point@17 "Point[x=3, y=4]"`, en klapt het nog steeds open naar de velden. Een geboxt
getal, zoals een `Integer`, toont alleen de waarde: `42`. Een lambda toont
`lambda@19`. Variabelen, watches, inline waarden en de hover-popup tonen
waarden allemaal zo. Een rij in Variabelen toont hoogstens 200 tekens van een waarde; Waarde
tonen en Waarde kopiëren geven de hele tekst.

Elke `toString()` is de eigen code van je programma, één keer per object uitgevoerd bij elke stop,
dus een stop geeft ze samen 1,5 seconde. Een rij waarvan de `toString()` dan nog niet
heeft geantwoord, toont *(toString() nog niet geladen: klik om te laden)*, en laadt
als je erop klikt, er Enter op drukt of hem openklapt. Na Pauzeren tonen objecten
`Type@id` met *(toString() niet beschikbaar na Pauzeren)*. Zolang een `toString()`
niet is teruggekeerd, neemt de debugger geen ander verzoek aan, en de statusbalk zegt
dat: wacht, of druk op Stoppen. **toString()-waarden tonen** op de Java-kaart van
**Instellingen → Debugging** (standaard aan) zet deze aanroepen uit: objecten tonen dan
`Type@id`, vanaf de volgende debugsessie.

### Autos

Bij elke stop heeft het einde van de weergave Variabelen een lijst **Autos**, zoals Visual
Studio die heeft: open hem om de waarden te zien van de variabelen en velden die worden gebruikt op de
regel waar het programma stopte en op de regel ervoor. Zodra je hem opent, blijft hij
open van stop tot stop. Hij werkt met elke debugger die Editora uitvoert.

### Retourwaarden

Als een stap een functie verlaat, toont Variabelen wat de functie retourneerde,
als eerste in de lokale variabelen van de aanroeper, als `(return) name`. Dit werkt in Python, en in
Kotlin, Groovy en Clojure op de eigen JVM-debugger van Editora, voor de functie waaruit je
stapt. De debugger van JavaScript toont een eigen "Return value".

### De aanroepstack

De threadlijst laat de eigen huishoudthreads van de JVM weg en zet de
gestopte thread eerst, gemarkeerd met "(gepauzeerd)". De [Threads-weergave](/docs/debugging-threads#threads-view)
toont elke thread tegelijk. Nadat het programma is geëindigd, houdt de statusregel
"Afgesloten met code N".

Een diepe stack toont eerst de bovenste 50 frames, dan een rij zoals
*… nog 250 frames (klik om ze te tonen)*: als je die kiest, worden de frames eronder getoond,
tot 1.000 in totaal. Stappen blijft snel in een diepe recursie of frameworkstack.

**Aanroepstack kopiëren**, in het rechtsklikmenu van de aanroepstack, kopieert de hele stack
van de getoonde thread als tekst (de frames die nog niet getoond zijn, worden eerst opgehaald), klaar om in een bugrapport of een chat te plakken.
Ctrl+C (⌘C op macOS) in de aanroepstack doet hetzelfde. Frames die tot één
rij zijn samengevouwen, worden ook gekopieerd. De tekst leest als een Java-stacktrace: de naam van de thread,
dan één regel per frame, het bovenste frame eerst:

```text
Thread "main"
    at Main.total(Main.java:12)
    at Main.main(Main.java:5)
```

Een frame zonder bronbestand wordt alleen met zijn naam gekopieerd.

### Expressies evalueren

Terwijl het programma gepauzeerd is, kan een expressie worden geëvalueerd in het frame
dat in de aanroepstack is geselecteerd, zoals in IntelliJ IDEA: in het veld bovenaan
Variabelen, in een venster Evalueren, of met Alt+klik in de editor. Een
expressie mag een methode aanroepen, zoals `items.add(7)`, en de aanroep draait in
je programma. Na een evaluatie worden Variabelen, watches en inline waarden
opnieuw opgehaald, zodat een toewijzing zoals `count = 5` meteen zichtbaar is. Een
expressie die een exceptie opwerpt, zegt wat die opwierp, zoals *De expressie wierp
NullPointerException op in length()*.

Expressies worden alleen bij een stop geëvalueerd. Terwijl je naar een eerdere stop in
[Debuggeschiedenis](/docs/debugging-threads#debug-history) kijkt, zeggen de velden dat je eerst naar de actuele stop
terug moet gaan. Een stap die je indrukt terwijl een evaluatie loopt, wordt geweigerd, en de statusbalk
zegt waarom.

#### Het evaluatieveld in Variabelen

Variabelen in het venster Debuggen beginnen met een evaluatieveld. Typ een expressie
en druk op Enter: het resultaat is de eerste rij van de boom, en een object, lijst
of map opent eronder, een rij per veld of element. Die rijen werken zoals elke
andere rij in Variabelen, met **Waarde instellen…**, **Waarde kopiëren**, **Naam kopiëren** en
**Aan watches toevoegen** in hun rechtsklikmenu. Het resultaat blijft tot het
programma verdergaat; **Resultaat wissen**, in het menu van de resultaatrij, of Delete erop,
verwijdert het eerder (`debug.clearResult`).

De knop naast het veld voegt de expressie toe aan [Watches](#watches), zodat je
die bij elke stop kunt volgen (`debug.watchEvaluated`). **Debuggen: Evalueerveld focussen**
(`debug.focusEvaluate`) zet het toetsenbord vanaf elke plek in het veld.

#### Het venster Evalueren

**Debuggen: Expressie evalueren** (`debug.evaluate`: Alt+F8 in het sneltoetsenschema van IntelliJ IDEA,
`C-c C-d x` in Emacs, en in het rechtsklikmenu van de editor terwijl het
programma gepauzeerd is) opent een venster **Evalueren**. Het opent met de selectie,
of de expressie bij de cursor, klaar om te evalueren of te overschrijven. Het venster
is niet modaal: houd het naast de editor terwijl je stapt, of open er meerdere
tegelijk, elk met een eigen expressie.

Enter, of de knop **Evalueren**, toont het resultaat eronder als een boom, die
opent zoals die in Variabelen, met Waarde kopiëren, Naam kopiëren en Aan watches toevoegen
op de rijen. Een mislukking toont in plaats daarvan de reden van de debugger. De regel
naast de knoppen, *Evalueert in …*, noemt het frame waarin het venster evalueert,
met de regel en het bestand. Terwijl het programma draait, zegt de regel dat het niet gepauzeerd is en is Evalueren
grijs. **Aan watches toevoegen** voegt de expressie toe aan Watches, en de
knop Geschiedenis naast het veld (`debug.evaluateHistory`) somt je laatste expressies op; kies er een om die
terug in het veld te zetten. Esc of **Sluiten** sluit het venster. Nadat het programma is
verdergegaan, kan het laatste resultaat nog worden gelezen maar niet opengeklapt; evalueer opnieuw voor de
nieuwe stop.

Om in plaats daarvan in het evaluatieveld in Variabelen te typen, gebruik je
[Evalueerveld focussen](#the-evaluate-field-in-variables).

#### Een expressie typen

Het evaluatieveld en het veld van het venster Evalueren zijn kleine code-editors:

- Ze worden **gekleurd** in de taal waarin het programma is gestopt.
- Ze nemen de bewegings- en bewerkingstoetsen van je **sneltoetsenschema** over. In het sneltoetsenschema van Emacs
  zijn dat `C-a` en `C-e`, `M-f` en `M-b`, `C-d`, `C-k`, `M-d`, `M-DEL`,
  `C-w`, `M-w` en `C-y`, en `C-/` om ongedaan te maken.
- **Aanvullen** toont wat de debugger kan aanvullen: druk op Ctrl+Space, of
  typ `.` (zie hieronder).
- Ze delen één **geschiedenis**, die tussen sessies wordt bewaard. Up en Down halen
  de expressies terug die je eerder hebt geëvalueerd; in Emacs doen `C-p` en `C-n` dat ook op de
  eerste en laatste regel, en ook `M-p` en `M-n`.
- **Shift+Enter**, of de uitklapknop naast het veld, maakt er een
  codefragment van meerdere regels van, waarin Enter een nieuwe regel begint en **Ctrl+Enter**
  evalueert.

Java en JavaScript geven de waarde van een fragment: `int x = 2; return x * 3;` in
Java, of `let x = 2; x * 3` in JavaScript, toont 6. Python voert een fragment uit maar
toont geen waarde; evalueer een expressie op zichzelf om er een te zien.

Terwijl het programma gepauzeerd is, werkt **aanvullen** in het
[evaluatieveld](#the-evaluate-field-in-variables) boven Variabelen, het
[venster Evalueren](#the-evaluate-window), het invoerveld van de Debug-console, de
prompts Watch toevoegen en Watch bewerken, en de voorwaarde en het logbericht van een breakpoint.
Druk op Ctrl+Space, of typ `.`, om te tonen wat de debugger in het
gestopte frame kan aanvullen. Typ verder om de lijst te verkleinen, gebruik Up en Down om erin te bewegen,
Enter of Tab om het geselecteerde item in te voegen, en Esc om hem te sluiten. In een veld dat
evalueert, voegt Enter het item in en evalueert het nog niet. In een logbericht wordt alleen het deel `{expression}` bij de cursor aangevuld.
Als het programma niet gepauzeerd is, zegt Ctrl+Space onder het veld dat
aanvullen een pauze nodig heeft. De voorwaarde van een breakpoint wordt aangevuld voor het
frame waarin het programma is gestopt, niet de eigen regel van het breakpoint.

#### Snel evalueren

Terwijl het programma gepauzeerd is, **Alt+klik** je op een expressie in de editor om
die meteen te evalueren. Klikken op een naam evalueert die met de namen ervoor, zoals
de muis erboven doet: `order.total` voor de `total` van `order.total`, en `order`
alleen voor `order`. Klikken op de naam van een methode neemt de aanroep en de
argumenten mee, dus op `get` in `list.get(i + 1)` voert het `list.get(i + 1)` uit, wat
de muis erboven nooit doet. Alt+klik binnen een selectie evalueert in plaats daarvan de selectie.
De waarde verschijnt in dezelfde
popup als bij een [hover](#inspecting-values), als een boom voor een object, en een
expressie die mislukt, toont de reden van de debugger. Anders dan de muis erboven voert Snel
evalueren code uit, dus een aanroep die het evalueert, heeft effect. **Debuggen: Snel
evalueren bij cursor** (`debug.quickEvaluate`) doet hetzelfde vanaf het toetsenbord,
voor de selectie of de expressie bij de cursor.

#### Tijdslimiet

Een expressie die een functie aanroept die nooit terugkeert, in een watch, de
Debug-console of een hover, zou het gepauzeerde programma voorgoed vasthouden. Met GDB en
de debugger van Python wordt de aanroep na een tijdslimiet gestopt: het programma blijft
gepauzeerd op dezelfde regel, en de volgende expressie wordt daar geëvalueerd. Stel die
in met **Tijdslimiet** onder **Expressies evalueren** in
**Instellingen → Debugging**: standaard 10 s, of 5 s, 30 s, 60 s, 300 s, of
**Die van elke debugger zelf**. Het geldt vanaf de volgende sessie.

CodeLLDB stopt zo'n aanroep in een watch of een hover zelf. De debuggers van Java,
JavaScript en Go hebben geen limiet om in te stellen: na 30 seconden stopt Editora
met wachten en zegt dat het programma de expressie nog uitvoert.

### Watches

Een watch is een expressie die bij elke stop wordt geëvalueerd en onder **Watches**
in Variabelen staat. Voeg er een toe met **Aan watches toevoegen** in het menu van een rij in Variabelen, de
knop naast het [evaluatieveld](#the-evaluate-field-in-variables), het
venster Evalueren, het rechtsklikmenu van de editor tijdens een pauze (**Debuggen: Expressie
bij cursor aan watches toevoegen…**, `debug.addWatchAtCaret`), of
*Debuggen: Watch toevoegen* (`C-c C-d w`). Delete, of **Debuggen: Geselecteerde watch-expressie verwijderen**
(`debug.removeSelectedWatch`), verwijdert de geselecteerde watch, en
[Laatste verwijdering ongedaan maken](/docs/undo-history#undo-last-removal) zet hem terug op zijn plek, gepauzeerd
of niet. **Watch bewerken…** (`debug.editSelectedWatch`) wijzigt de expressie.

Het rechtsklikmenu van een watchrij heeft:

- **Watch pauzeren**: de watch blijft in de lijst, gemarkeerd met *(gepauzeerd)*, maar wordt niet
  bij elke stop geëvalueerd. Gebruik dit voor een expressie die traag is of die je
  maar af en toe nodig hebt. **Watch hervatten** evalueert hem weer bij elke stop.
  Een gepauzeerde watch blijft gepauzeerd in latere sessies. Beide zijn
  `debug.pauseSelectedWatch`.
- **Eenmaal evalueren** (`debug.evaluateSelectedWatchOnce`), op een gepauzeerde watch
  terwijl het programma gepauzeerd is: evalueert hem voor de getoonde stop, en hij blijft
  gepauzeerd.
- **Waarde instellen…**, terwijl het programma gepauzeerd is en de watch een waarde heeft: geeft
  de expressie van de watch een nieuwe waarde, zoals een variabele, een veld of een
  element. De prompt begint met de huidige waarde, en elke getoonde watch en waarde
  wordt daarna opnieuw geëvalueerd. Python en JavaScript stellen de expressie
  zelf in; Java, Go en C en C++ stellen de variabele in die de watch noemt, en Java
  evalueert een toewijzing voor een veld zoals `o.n`.
- **Alle watches verwijderen**, ook op de kop Watches: verwijdert elke watch.

### Vastgezette waarden

Een vastgezette waarde is een expressie die bij een regel wordt bewaard en aan het einde van die
regel wordt getoond bij elke stop, zoals de vastgezette DataTips van Visual Studio en de inline
watches van IntelliJ, zodat je die naast de code kunt volgen in plaats van in Watches.

**Debuggen: Waarde aan regel vastzetten** (`debug.pinValue`, in **Uitvoeren ▸ Debugger**) zet de
selectie, of de expressie bij de cursor, vast aan de regel van de cursor. Zonder een van beide
vraagt het om een expressie. Het opnieuw uitvoeren op dezelfde expressie maakt die los.
**Aan regel vastzetten** in het rechtsklikmenu van de [waardepopup](#inspecting-values),
getoond als *`total` aan regel 12 vastzetten*, zet de expressie van de popup vast aan de regel waarvoor die
opende (`debug.pinShownValue`). Een regel bevat hoogstens vier vastgezette waarden. **Debuggen: Waarden op
regel losmaken** (`debug.unpinLine`) verwijdert elke waarde die aan de regel van de cursor is vastgezet. De
statusbalk zegt wat er is vastgezet of losgemaakt, en
[Laatste verwijdering ongedaan maken](/docs/undo-history#undo-last-removal) zet een waarde, of de waarden van een regel,
die je hebt losgemaakt terug.

Bij elke stop, en als je een ander frame kiest, wordt elke vastgezette waarde in de geopende
bestanden geëvalueerd in het geselecteerde frame en getekend na de waarden die de
editor zelf toont, in de infokleur:

```
◆ total = 3  ·  items.size() = 2
```

Een waarde wordt op 60 tekens afgekapt. Een waarde die daar niet kan worden geëvalueerd, zoals een
variabele die niet in scope is, toont *niet beschikbaar:* en het bericht van de debugger. De
waarden worden gewist terwijl het programma draait en als de sessie eindigt.

![Shelf.java gepauzeerd op regel 52 in checkout, met total, subtotal en item.name() vastgezet aan regel 54, de sluitaccolade van de lus, die ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook" toont, en het venster Debuggen eronder met de aanroepstack en Variabelen](/screenshots/docs/debug-pinned-values.png "Drie waarden vastgezet aan één regel, geëvalueerd bij de stop.")

Vastgezette waarden blijven bewaard als er geen sessie loopt, al zijn ze alleen zichtbaar terwijl het programma
gepauzeerd is. Ze volgen hun regel als je erboven bewerkt, worden opgeslagen met de
breakpoints van het project, en komen terug op hun regel als het bestand opnieuw opent.

### Variabelen filteren

Het veld **Filter** naast de kop Variabelen beperkt elke scope tot de
variabelen waarvan de naam bevat wat je typt, ongeacht hoofdletters: `id` houdt `id`,
`userId` en `ID_PREFIX` over. Rijen die later binnenkomen, zoals de volgende pagina van een
scope, worden gefilterd zodra ze komen. Watches worden nooit gefilterd. In het veld wist Esc
het en gaat Down naar de boom Variabelen.

### Lange lijsten en arrays

Een lijst of array opent 100 elementen tegelijk in Variabelen en Watches; de laatste
rij toont *Nog N tonen… (M resterend)*. Zodra een lijst of array met meer dan
100 elementen open is, heeft het rechtsklikmenu **Ga naar index…**
(`debug.goToSelectedIndex`), dat vraagt om
een index van 0 tot de laatste en de elementen vanaf daar toont, nog steeds 100
tegelijk. De index kan worden geschreven als `250`, `[250]`, `1_000` of `1,000`. Ga naar
index 0 gaat terug naar het begin. Terwijl je zo naar een deel van een lijst kijkt,
worden de andere onderliggende items, zoals de velden van een Java-lijst, weggelaten.

### Hexadecimale waarden

**Debuggen: Getallen hexadecimaal tonen** (`debug.toggleHex`), ook in
**Uitvoeren ▸ Debugger** en als vinkje in het rechtsklikmenu van de boom Variabelen,
toont
gehele waarden hexadecimaal in Variabelen, watches, de hover-popup en inline
waarden, zodat `255` als `0xff` verschijnt. Voer het opnieuw uit om terug te gaan naar decimaal. De waarden
worden meteen opnieuw opgehaald, en de schakelaar blijft gelden voor latere sessies tot je
hem uitzet of Editora afsluit. Omschakelen markeert niet elk getal als
[gewijzigd](#inspecting-values).

De debugger maakt de getallen op: de debuggers van Java en Python doen dat,
die van JavaScript niet, dus de getallen van een JavaScript-programma blijven decimaal. CodeLLDB
en Delve negeren het ook; [Waarde tonen als](#show-value-as) werkt met elke
debugger.

### Waarde tonen als

Klik met rechts op een geheel getal in Variabelen of een watch en kies **Waarde tonen als ▸
Decimaal**, **Hexadecimaal**, **Binair**, **Octaal** of **Teken** om die ene
waarde zo te zien, terwijl de andere blijven zoals ze zijn. **Zoals de debugger het
toont** gaat terug.

- Een negatief getal verschijnt als het two's complement voor zijn type: `-42` als
  `int` is `0xffffffd6`. Een `char` toont zijn code.
- Gekozen op een array of een object, geldt het voor de getallen erin, behalve
  een getal met een eigen keuze.
- De keuze blijft gelden bij de volgende stop en in de volgende sessie, tot het venster
  sluit.
- **Waarde kopiëren** kopieert wat er getoond wordt.
- Op een waarde die geen getal is, is het submenu grijs en zegt het waarom.

Het werkt met elke debugger. GDB en Delve geven het type van een waarde niet, dus met
hen houdt een negatief getal zijn teken, zoals `-0x2a`.

### Objecten markeren

**Object markeren…**, in het rechtsklikmenu van een rij in Variabelen, een watch of een
[evaluatieresultaat](#evaluating-expressions) die een object toont, geeft
dat object een eigen label, zoals Mark Object van IntelliJ IDEA doet. De
prompt begint met de naam van de rij; typ een andere, van hoogstens 40 tekens, en
druk op Enter. Het label verschijnt dan tussen haken vóór de waarde van het object
overal waar dat object in de sessie verschijnt: in Variabelen, watches, evaluatieresultaten
, de waardepopup en [Debuggeschiedenis](/docs/debugging-threads#debug-history). Dus als hetzelfde
object opduikt in een andere variabele, een veld of een collectie, zie je dat het
het object is dat je hebt gemarkeerd. Op een gemarkeerde rij heeft het menu **Markering bewerken…** en
**Markering van object opheffen**, en zodra er iets gemarkeerd is, **Markering van alle objecten opheffen**. **Debuggen:
Geselecteerd object markeren…** (`debug.markSelectedObject`) en **Debuggen: Markering van
geselecteerd object opheffen** (`debug.unmarkSelectedObject`) doen het voor de geselecteerde rij.

![Shelf.java gepauzeerd op regel 48 in checkout, en Variabelen van het venster Debuggen eronder: de watch items.get(0) en de lokale variabele item tonen allebei [pencil] Item@11 "Item[sku=A-1, name=Pencil, quantity=12, price=0.4]"](/screenshots/docs/debug-mark-object.png "Het object gemarkeerd als pencil, herkend in een watch en een variabele.")

Een object wordt herkend aan de identiteit die de debugger ervoor toont, dus Object
markeren wordt aangeboden waar de debugger er een toont: Java-objecten (`Item@11`),
Python-objecten met een adres (`<Box object at 0x7f…>`), en pointers in
native code, zoals C en C++. De JavaScript-debugger toont geen identiteit voor
een object, dus objecten in JavaScript en TypeScript kunnen niet worden gemarkeerd, en
een getal of een string evenmin.

Markeringen horen bij de debugsessie. Ze blijven na Stoppen, zodat Debuggeschiedenis
ze nog toont, en worden gewist als het programma opnieuw wordt gedebugd, omdat een
object van de ene uitvoering niet hetzelfde object is in de volgende. Een label toont alleen het
object; het kan niet in een expressie worden gebruikt. *Referring
Objects* van IntelliJ IDEA wordt niet aangeboden: de Java-debugger kan niet vinden welke objecten
naar een ander verwijzen.

### Een string als JSON, XML of tekst bekijken

**Weergeven als ▸ JSON**, **Weergeven als ▸ XML** en **Weergeven als ▸ Tekst**, in het
rechtsklikmenu van een rij in Variabelen, een watch of een evaluatieresultaat die een
string bevat, openen de hele tekst van de string in een alleen-lezen tabblad, zodat je die kunt samenvouwen,
doorzoeken en kopiëren. JSON en XML worden opgemaakt en gekleurd; Tekst opent hem zoals
hij is. Het tabblad wordt naar de rij genoemd, zoals *order (JSON)*. Een string die
geen geldige JSON of XML is, opent als tekst, en de statusregel zegt waarom, zoals
*Geen geldige JSON, daarom als tekst getoond: …*. De drie zijn ook
`debug.viewSelectedAsJson`, `debug.viewSelectedAsXml` en
`debug.viewSelectedAsText`, voor de geselecteerde rij.

![Een alleen-lezen tabblad met de naam order (JSON) dat de string als ingesprongen JSON toont, met lines, sku, qty en total, en het venster Debuggen eronder met Variabelen gefilterd op order, waarvan de rij '{"customer":"Ada","lines":[{"sku":"A-1","qty":12},…' toont](/screenshots/docs/debug-view-as-json.png "Een JavaScript-string geopend met Weergeven als ▸ JSON.")

De tekst is die van de string zelf, zonder de aanhalingstekens en escapes die de debugger toont,
en hij wordt opnieuw in zijn geheel opgehaald terwijl het programma gepauzeerd is, zodat een lange
string die een rij afkapt (JavaScript toont ongeveer 1.000 tekens) volledig
opent. Bij een eerdere stop in Debuggeschiedenis opent het wat die stop heeft bewaard.
XML wordt gelezen zonder de DTD en zonder iets buiten de tekst te laden.

### Een collectie als tabel bekijken

**Weergeven als tabel** (`debug.viewSelectedAsTable`), in het rechtsklikmenu van een
rij in Variabelen, een watch of een evaluatieresultaat die een lijst, array, slice, set
of map bevat, opent de collectie in
een eigen venster, zoals IntelliJ IDEA en Visual Studio doen: een rij voor elk
element en een kolom voor elk van de velden, zodat een lijst met bestellingen leest als een
tabel van hun id's, klanten en totalen. De eerste kolom is de index van het element,
of de sleutel van een map; een element zonder velden, zoals een getal, toont de
waarde. De eigen rijen van de debugger onder een collectie, zoals de *special
variables* van Python of de `length` van een array, worden weggelaten.

- Klik op de kop van een kolom om erop te sorteren. Getallen sorteren op waarde, dus `10` komt
  na `9`.
- Het veld **Rijen filteren** houdt de rijen over die in een willekeurige cel noemen wat je typt.
- **Kopiëren** (Ctrl+C) zet de geselecteerde rijen, of elke getoonde rij, op het
  klembord als tekst gescheiden door tabs, klaar om in een spreadsheet te plakken.
- **Als CSV openen** (`debug.openTableAsCsv`) opent de getoonde rijen in een
  [CSV](/docs/csv)-tabblad.
- **Vernieuwen** (`debug.refreshTable`) evalueert de collectie opnieuw bij de
  huidige stop en toont wat die nu bevat; het programma moet daarvoor gepauzeerd zijn.

De tabel houdt de waarden van de stop waarbij hij is geopend, en de notitie zegt dat,
zoals *12 elementen, zoals bij deze stop*, zodat je verder kunt stappen en vergelijken. Een grote
collectie toont de eerste 1.000 elementen, en de notitie zegt hoeveel het er
zijn. Elke collectie opent een eigen venster. [Typerenderers](#type-renderers)
gelden voor de cellen. Gecontroleerd met Python, Java en Go.

#### DataFrames en numpy-arrays

In een Python-programma heet de rij **Weergeven als DataFrame** op een pandas-DataFrame
 of -Series, en **Weergeven als array** op een numpy-array, zoals de dataviewer
 van PyCharm doet. Het opent de rijen van de gegevens, niet de attributen van het object:

- Kolommen behouden hun naam, en de muis boven de kop van een kolom toont de dtype ervan.
  De kop van het venster zegt de soort en de vorm.
- Een Series, of een array van één dimensie, is één kolom met waarden. De
  velden van een gestructureerde array zijn de kolommen.
- Een array van meer dimensies wordt opgemaakt als rijen van de laatste, elke rij
  genoemd naar de indexen ervoor, zoals `(1, 2)`.
- De eerste 1.000 rijen verschijnen; **Meer laden** haalt de volgende 1.000.

Filteren, sorteren, Kopiëren en Als CSV openen werken zoals bij elke tabel, en Vernieuwen leest
de eerste rijen opnieuw terwijl het programma gepauzeerd is.

### Typerenderers

Een typerenderer kiest hoe de debugger een waarde van één type toont, zoals de typerenderers
van IntelliJ IDEA en natvis van Visual Studio doen: een `Money` als `12.50 EUR`
in plaats van `Money@1f3a`, en, opengeklapt, de velden of expressies die
ertoe doen in plaats van elk veld. De eigen onderliggende items van de debugger blijven onder een laatste
rij, **[Raw View]**.

Klik met rechts op een waarde in Variabelen en kies **Weergave aanpassen…**
(`debug.customizeSelectedRendering`) om er een te maken voor het type van die waarde, of om de bestaande te wijzigen. Het formulier heeft:

- **Type:** de naam van het type, ingevuld vanuit de rij, zoals `com.shop.Money`
  of `Money`.
- **Taal:** de gedebugde taal waarvoor hij geldt, of **Elke taal**.
- **Waarde:** een expressie voor de waarde die op de rij wordt getoond, zoals
  `this.amount + " " + this.currency`. Leeg houdt die van de debugger.
- **Onderliggende items:** één `name = expression` per regel, zoals
  `owner = this.owner.name`. Leeg houdt de eigen onderliggende items van de debugger.
- **Ingeschakeld**, om een renderer te bewaren zonder hem te gebruiken.

Expressies worden geschreven in de taal van het gedebugde programma en geëvalueerd waar
het stopte, met `this` (of `self`) voor de waarde. Een waarde van een subklasse heeft een
eigen type, dus een renderer voor `Item` geldt niet voor een `SpecialItem`. Een waarde
of onderliggend item dat niet kan worden geëvalueerd, houdt de waarde van de debugger, of toont het
bericht ervan.

Renderers staan onder **Instellingen → Debugging → Typerenderers**, waar
**Toevoegen…**, **Bewerken…** en **Verwijderen** ze beheren. Ze gelden in Variabelen,
[watches](#watches), het [venster Evalueren](#the-evaluate-window), de
hover-popup en [Weergeven als tabel](#viewing-a-collection-as-a-table). Een watch of
evaluatie waarvan de expressie een methode aanroept of iets toewijst, wordt niet een tweede
keer geëvalueerd voor de renderer, zodat die nooit twee keer draait. De waarde van een
onderliggend item van een renderer instellen, wijst toe aan de expressie ervan.

**Typerenderers dempen** (`debug.muteRenderers`), in het rechtsklikmenu van de boom Variabelen
en **Uitvoeren ▸ Debugger**, toont elke waarde zoals de debugger die geeft;
voer het opnieuw uit om de renderers weer aan te zetten. Gecontroleerd met Java, Python en
Go.
