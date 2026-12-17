---
title: ADE (agentsessies)
description: "Een tweede Editora-venster rond agentsessies: een lijst ervan over projecten heen, elk in een eigen Git-worktree, met het plan, de diff, de terminal, de bestanden, de tests en de problemen naast het transcript."
source: f1d5413a2915
---

De **ADE** (agentic development environment, een agentische ontwikkelomgeving) is een tweede soort
Editora-venster, gemaakt om codeeragents te laten draaien. Waar het IDE-venster rond je bestanden
is gebouwd, is de ADE gebouwd rond **sessies**. Een sessie is de naam die de ADE geeft aan een
agentchat, zoals het paneel AI-agent van de IDE het noemt. De ADE toont ze over al je projecten
heen, toont het transcript van de geopende sessie in het midden, en ernaast één zijpaneel met wat
die sessie doet: haar plan, haar wijzigingen, een terminal in haar map, haar tests en haar problemen.

De ADE draait dezelfde agents als het paneel [AI-agent](/docs/ai#ai-agent), in dezelfde
Editora, met dezelfde sessies. Hij is **alfa**: de koptekst zegt het, en wat onder
[Nog niet beschikbaar](#not-there-yet) staat, komt nog.

## Wanneer gebruik je hem

| Gebruik het paneel AI-agent in een IDE-venster als… | Gebruik de ADE als… |
| --- | --- |
| je zelf aan de code werkt en de agent ernaast om hulp vraagt | de agent het werk doet en jij kijkt, antwoordt en nakijkt |
| één sessie tegelijk genoeg is | meerdere sessies tegelijk lopen, in één project of in meerdere |
| je de bewerkingen van de agent meteen in je geopende buffers wilt | elke sessie op een eigen branch moet werken, weg van je bestanden |
| je zelf stap voor stap door een debugger wilt gaan, of de Spring-tools of bewerkingsvoorstellen in de sessie nodig hebt | je vooral transcripts leest, goedkeuringen beantwoordt en blokken behoudt of ongedaan maakt |

Je kunt beide gebruiken. Een sessie die in het ene is gestart, verschijnt in het andere, en een
bestand openen vanuit de ADE brengt je naar een IDE-venster.

## Voordat je begint

De ADE draait de agent die je voor het paneel AI-agent hebt ingesteld:

1. Zet AI en de AI-agent aan. Beide staan uit in een nieuwe Editora. Zolang ze uit staan,
   tonen het lege venster van de ADE en de dialoog **Nieuwe sessie** **AI staat uit in
   Editora** met een knop **AI inschakelen**, die beide aanzet, zoals
   **AI inschakelen** en **AI-agent inschakelen** in **Instellingen → AI** dat doen (zie
   [Aanzetten](/docs/ai#turning-it-on)). De agent is een programma op je
   computer: hij stuurt je prompts, en de bestanden die hij leest, naar zijn provider
   (Anthropic, voor Claude Code). **Starten** blijft uitgeschakeld tot AI aan staat. De
   kaart van het lege venster heeft ook **De agents de tools van Editora laten gebruiken**,
   aangevinkt: sessies krijgen samen met AI de eigen tools van Editora (diagnostiek, codenavigatie,
   testresultaten, de browser). Alleen de sessies van de ADE kunnen ze bereiken: de
   [MCP-server](/docs/mcp) voor andere programma's blijft zoals je hem in Instellingen hebt ingesteld.
   Vink het uit om sessies zonder die tools te starten.
2. Installeer een ACP-agent en controleer de opdracht ervan onder **Instellingen → AI-agent**.
   Het lege venster van de ADE toont de agents die hij op deze computer heeft gevonden. Als hij
   er geen vindt, zegt hij hoe je Claude Code installeert, met een link naar de pagina van deze
   handleiding over het instellen van een agent.

De hoofdknop van het lege venster is de eerste stap die nog moet gebeuren: **AI inschakelen**
zolang AI uit staat, geen zolang er geen agent is gevonden, en daarna **Nieuwe sessie**.
In een laag venster scrolt zijn kolom.

Als AI later wordt uitgezet, zegt het openen van of versturen naar een sessie *AI staat uit, dus er kan geen
agent draaien*, met **AI inschakelen** ernaast.

Als de ADE het eerste venster is dat Editora ooit opent, vraagt zijn lege venster ook
welke toetsen je vingers kennen, zoals de Welkomstpagina van de IDE doet: kies een sneltoetsenschema, of
houd het schema dat er al is.

### Vaste instructies

Wat je elke agent elke keer zou zeggen (*voer de tests uit voordat je zegt dat je
klaar bent*, *push nooit zonder te vragen*), zet je in je vaste
instructies. Voer **ADE: Vaste instructies bewerken** uit vanuit het palet: het opent
`agent.md` in je configuratiemap van Editora, de eerste keer gemaakt uit een kort sjabloon.
Een project kan er eigen instructies aan toevoegen in `.editora/agent.md`, samen ermee gecommit; waar
de twee verschillen, winnen die van jou. De agent van elke nieuwe sessie krijgt ze allebei: Claude Code en
de Editora-agent in hun systeemprompt, andere agents vóór de eerste prompt van de
sessie. Als een project een `AGENTS.md` heeft en geen `CLAUDE.md`, krijgt Claude Code
ook te horen dat hij `AGENTS.md` moet lezen, wat hij uit zichzelf niet doet.

## De ADE openen

Er is één ADE-venster per Editora. Open het op een van deze manieren:

- Vanuit een IDE-venster: **Venster → ADE openen** (`window.openAde`),
  `Ctrl+Alt+A` (`⌥⌘A` op een Mac, `C-x 5 a` in het Emacs-sneltoetsenschema). Het opent op
  het project van dat venster, of komt naar voren als het al open is.
- Vanaf de opdrachtregel: `editora --ade` opent alleen de ADE, en
  `editora --ade --project DIR` opent hem op een project. Bestanden die je op
  dezelfde opdrachtregel noemt, openen in een IDE-venster ernaast. Een tweede `editora --ade`
  terwijl Editora draait, haalt de geopende ADE naar voren.
- Bij elke start: **Instellingen → Werkruimte → Opstarten → Starten met** kiest wat een
  gewone start met `editora` opent: **IDE** (de standaard), **ADE (alfa)** of
  **Beide**. **Venster: starten met…** (`window.setStartWith`) stelt het in vanuit het
  opdrachtpalet. `editora --ade` opent de ADE, wat hier ook staat.

### Terug naar de IDE

De koptekst van de ADE heeft een knop **IDE-venster tonen**, en **Venster → IDE-venster
tonen** doet hetzelfde. De sneltoets die de ADE opende ook: `Ctrl+Alt+A`
wisselt tussen de twee vensters. Hij toont het IDE-venster op de map van de
sessie die je open hebt (haar worktree, als ze er een heeft); zonder geopende sessie op het
project van de ADE als [Projecten](/docs/workspace) aan staan, anders het IDE-venster dat je
het laatst gebruikte, anders een nieuw. **Venster → IDE-venster op het project tonen** opent
in plaats daarvan het project van de sessie, niet haar worktree.

Een worktree opent in de IDE als tijdelijk project: hij wordt niet aan je lijst
Projecten toegevoegd, en wordt vergeten als zijn IDE-venster sluit. Een project dat je
al voor die map had, is het project dat wordt gebruikt, en het blijft.

### Hoe de twee vensters samenhangen

- **Eén lijst met sessies.** De zijbalk van de ADE en de lijst
  [Chats](/docs/ai#chats) van het IDE-paneel zijn dezelfde lijst. Een sessie die in de een wordt toegevoegd, hernoemd,
  gearchiveerd of verwijderd, verschijnt meteen zo in de ander.
- **Eén agent per sessie.** Een sessie die een IDE-venster draait, verschijnt live in de ADE:
  beide tonen hetzelfde transcript, en een prompt die in een van beide wordt getypt, gaat naar dezelfde
  agent. Als je in de IDE een sessie heropent die de ADE draait, komt de ADE naar voren
  op die sessie in plaats van dat er een tweede agent start.
- **Bestanden openen in de IDE.** Een bestandslink in het transcript, en **Tonen in IDE**
  in de zijpanelen, openen het bestand in het IDE-venster voor zijn map, en openen er
  een als dat nodig is.
- **Bewerkingen komen in je buffers.** Als de agent een bestand wijzigt dat je open hebt in
  een IDE-venster, gaat de wijziging in de buffer van dat venster, en kun je haar ongedaan maken. Een bestand
  dat niet open is, wordt op schijf geschreven, nadat eerst een kopie in de [lokale geschiedenis](/docs/local-history)
  is gemaakt.
- **Afsluiten.** Editora sluit af als het laatste venster van een van beide soorten sluit:
  het laatste IDE-venster sluiten laat de ADE draaien, en de ADE sluiten zonder
  geopend IDE-venster sluit Editora af. **Bestand → Afsluiten** vraagt „Editora afsluiten?” en zegt hoeveel
  agents bezig zijn en in welke terminals een programma draait, omdat die ermee
  stoppen, en vraagt daarna zoals gewoonlijk naar niet-opgeslagen bestanden in IDE-vensters; met alleen de
  ADE open vraagt het alleen iets als er iets draait. De ADE sluiten terwijl sessies
  bezig zijn, vraagt eerst (**Sluiten en stoppen**), en een werkende sessie archiveren
  ook (**Archiveren en stoppen**); de sessies blijven in de lijst.

De ADE onthoudt zijn grootte, plaats en kolombreedtes, en voor elke sessie het zijpaneel
dat je open liet en de breedte ervan. Het zijpaneel begint gesloten, zodat het transcript de
ruimte heeft: een nieuwe sessie begint met het paneel gesloten, en het opent alleen
als je erom vraagt (zie [Zijpanelen](#side-panes)).

### De eerste keer

Zolang de ADE helemaal geen sessie heeft, toont zijn middelste kolom je **recente
projecten**: tot acht IDE-projecten, het laatst gebruikte eerst,
elk met zijn map en de branch die het heeft uitgecheckt, onder het vak van het
startscherm (zie [Er een starten](#starting-one)). Kies er een om het daar te kiezen, met
de toetsen in het vak, of **Andere map…** voor elke andere map. Tab bereikt elke
rij, en terwijl de toetsen in de lijst zijn, drukken `1` tot `9` op de genummerde rijen.
Een schermlezer leest elke rij voor als haar project, map en branch. De lijst verdwijnt
zodra je een sessie hebt; het startscherm is er altijd.

## Het venster

![Het ADE-venster: de zijbalk Sessies toont vijf sessies onder Editora en web, één bezig, één die op je wacht en drie klaar; het transcript toont een beurt aan het werk, met toolrijen, het antwoord van de agent en de takenlijst vastgezet boven het invoerveld; het paneel Plan rechts toont dezelfde vier taken, twee klaar](/screenshots/docs/ade-window.png "Vijf sessies in twee projecten. De geopende werkt in een eigen worktree, met haar plan ernaast.")

- **De sessiezijbalk** links toont je IDE-projecten, elk met zijn
  sessies.
  **Venster → Sessielijst tonen/verbergen** (`Ctrl+Shift+.`) verbergt of toont hem.
- **Het transcript** in het midden toont de geopende sessie, met de
  [sessiekop](#the-session-header) erboven en het invoerveld eronder.
  Met de [gesplitste weergave](#two-sessions-side-by-side) open toont het twee sessies
  naast elkaar, elk met een eigen kop.
- **Het zijpaneel** rechts toont één paneel tegelijk, gekozen uit de
  rail met knoppen aan de rechterrand van het venster. Het is gesloten tot je het opent;
  de badges van de rail zeggen intussen wat elk paneel heeft.
- **De koptekst** draagt de menu's (Bestand, Sessie, Beeld, Venster, Help), de
  titel, het label **Alfa** en **IDE-venster tonen**. Op een Mac staan de menu's in de
  menubalk van het systeem. De titel noemt de sessie die je open hebt en haar project
  (*hello — calc*, of *hello — Geen project*). Zolang sessies op je wachten, staat er een oranje
  label **⚠ 2 wachtend** naast **IDE-venster tonen** en begint de titel van het venster
  met *(2 wachtend)*, zodat de taakbalk het ook toont; klik op het label om naar
  de volgende te gaan (**Sessie: Naar de volgende die op je wacht**). Het aantal staat ook
  op het pictogram van Editora in het macOS-Dock en in Linux-docks die aantallen tonen
  (dat van Ubuntu, Dash to Dock, KDE); op Windows knippert de taakbalkknop als een
  sessie begint te wachten terwijl het venster achter andere ligt.
- **De statusbalk** toont links berichten, in oranje als een sessie op je
  wacht en in rood bij een fout. **Beeld → Berichtenlog** bewaart ze allemaal.

**Beeld → Opdrachtpalet** (`Ctrl+Shift+P`, `⇧⌘P` op een Mac, `M-x` in Emacs)
toont de opdrachten van de ADE, genoemd zoals de menu's ze noemen en met de toetsen die
ze hier uitvoeren; **Springen naar…** (`Ctrl+K`, zie [Zoeken in sessies](#finding-in-sessions))
toont er je sessies en projecten bij. **Help** heeft de **ADE-handleiding** (deze pagina), **Sneltoetsen**
en **Een probleem melden…**, die werken zonder geopend IDE-venster. `Alt+PgDn` en `Alt+PgUp` (`C-x o` en `C-x O` in
Emacs) verplaatsen de focus tussen de zijbalk, het transcript en het zijpaneel.

### Dichtheid, leesbreedte en zoom

**Instellingen → AI-agent → ADE-sessies** heeft twee keuzes voor hoe het venster leest:

- **Dichtheid**: **Ruim** (de standaard) of **Compact**, dat de rijen van de
  zijbalk, het transcript, de koppen, het invoerveld en de rail van het zijpaneel
  dichter op elkaar zet, zodat er meer op een klein scherm past. **Beeld → Compacte dichtheid in-/uitschakelen**
  wisselt het ook, en elk ADE-venster volgt.
- **Leesbreedte**: hoe breed de antwoorden van de agent lopen. **Smal** (600 px),
  **Normaal** (720 px, de standaard), **Breed** (960 px) of **Volle breedte** (de
  hele breedte van het transcript). Je prompt, de regel die het werk van de agent samenvat
  en de codeblokken blijven in dezelfde kolom.

`Ctrl+=`, `Ctrl+-` en `Ctrl+0` (de tekstzoomtoetsen van je sneltoetsenschema) zoomen het venster
in, uit en terug naar 100 %, zoals **Beeld → Interface inzoomen**, **Interface uitzoomen** en **Interfacezoom herstellen**
doen. De zoom is de ene UI-zoom van Editora, dus de menu's en panelen van het IDE-venster groeien
mee; in het IDE-venster zoomen die toetsen nog steeds de tekst van de editor. De leesbreedte
groeit mee met de zoom: Normaal op 125 % is 900 px breed.

## Sessies

Een sessie is één agentgesprek: haar transcript, haar agent en de map waarin ze
werkt.

### Er een starten

Zonder geopende sessie vraagt de middelste kolom **Wat moet de agent doen?**
Typ de taak in het vak en druk op **Enter** (**Shift+Enter** voegt een regel toe).
Plak een schermafbeelding of sleep bestanden op het vak om ze met de eerste
prompt mee te sturen, zoals in het vak van een sessie; een afbeelding alleen is genoeg om te beginnen.
**Meer opties…** neemt ze mee naar de dialoog Nieuwe sessie, onder **Eerste
prompt**, waar × er een weghaalt.
De chips onder het vak zeggen waar en waarmee de sessie draait; klik op een chip om
hem te wijzigen:

- **Het project**: je IDE-projecten, de andere mappen die je sessies gebruiken,
  daarna **Andere map…**. Het begint op het project van de rij waarop je in
  de zijbalk staat, anders op het project dat de IDE actief heeft of dat je het laatst gebruikte.
- **vanaf main**: de branch waarvan een nieuwe worktree vertrekt. Alleen zichtbaar zolang de
  worktree aan staat.
- **Nieuwe worktree** / **In de map**: of de sessie een eigen Git-worktree
  krijgt (zie [Worktrees](#worktrees)). Alleen zichtbaar voor een map
  in een Git-repository, en hij begint zoals je hem in die map achterliet.
- **De agent**: een van de agents die zijn ingesteld in **Instellingen → AI-agent**; een agent die
  niet op deze computer is gevonden, zegt dat.
- **Model** en **modus**: ze verschijnen zodra de agent er een paar heeft aangeboden.

**Een controle van de installatie.** Als je een map kiest, controleert Editora wat een sessie
daar nodig heeft, zoals **Doctor** dat zou doen: het programma van de agent, de GitHub CLI (`gh`)
of GitLab CLI (`glab`) aangemeld als de repository van de map op GitHub of
GitLab staat (het paneel PR en Auto-fix gebruiken die), een browser uit de Chrome-familie voor Voorbeeld
in een webproject, en de taalservers en JDK waar de buildbestanden van het project
om vragen. Ontbreekt er iets, dan zegt één regel onder het vak wat en hoe je het
oplost, met **Doctor openen** om Doctor in de IDE te openen. Het houdt je nooit tegen
bij het starten. Elke map wordt één keer gecontroleerd; nadat je iets hebt opgelost, druk je op
**Vernieuwen** in Doctor en kijkt de volgende controle opnieuw.

De sessie start zoals de dialoog hieronder haar zou starten, en de toetsen gaan naar haar
vak. **Beginnen vanuit een issue…** start een sessie vanuit een van de issues van je
repository (zie [Beginnen vanuit een issue](#start-from-an-issue)). Onder het vak staan de
sessies die **op je wachten** en je **recente sessies**; klik op een ervan om haar te
openen.

Druk op **Nieuwe sessie** in de zijbalk, of op `Ctrl+Shift+N` (**Agent: Nieuwe
sessie**; `Ctrl+Alt+J` in het IntelliJ IDEA-sneltoetsenschema, `⇧⌘U` op een Mac), om
het startscherm van overal te tonen, zelfs over een sessie die je open hebt; **Esc**, of
de link bovenaan, brengt je terug naar die sessie.
`Ctrl+Shift+U` werkt ook, behalve in een tekstveld op Linux, waar de invoermethode
het gebruikt om een Unicode-teken te typen.

**Meer opties…** onder het vak, of **Nieuwe sessie met alle opties…** in het
opdrachtpalet, opent de dialoog Nieuwe sessie met wat je hebt getypt. Hij vraagt
om:

- **Projectmap**: je IDE-projecten bij naam, in de volgorde van de zijbalk, daarna
  de andere mappen die je sessies gebruiken, daarna **Geen** voor een privé, lege map
  die alleen deze sessie gebruikt. **Andere map…** kiest een andere. De dialoog opent
  op het project van de rij waarop je in de zijbalk staat, of van de sessie die je open
  hebt. Zonder beide opent hij op het project dat de IDE actief heeft, anders op het
  project dat je het laatst gebruikte. De regel van de installatiecontrole staat eronder, zoals op het
  startscherm; daar sluit **Doctor openen** eerst de dialoog.
- **Eigen worktree**: of de sessie een eigen Git-worktree krijgt (zie
  [Worktrees](#worktrees)). Alleen zichtbaar voor een map in een Git-repository.
- **Agent**: een van de agents die zijn ingesteld in **Instellingen → AI-agent**.
- **Model** en **Modus**: waarmee de agent begint. **Standaard van de agent** laat
  het aan de agent over; de andere keuzes zijn wat die agent aanbood de laatste keer dat
  hij in de ADE draaide (Vragen, Bewerken, Plan en Auto voor de Claude Code CLI, ook al
  daarvoor). Elk staat zoals je laatste nieuwe sessie met die agent het had. De
  agent wordt erin gezet voordat de eerste prompt hem bereikt, zodat een sessie
  die in Auto begint, bij haar eerste beurt niet stopt om iets te vragen. Als de agent de
  keuze niet meer aanbiedt, begint de sessie in de standaard van de agent en zegt de
  statusbalk dat. Voordat een agent in de ADE heeft gedraaid, zegt een regel onder de twee
  rijen dat zijn modellen en modi daar verschijnen zodra hij een sessie heeft gestart.
- **Eerste prompt** (optioneel): verstuurd zodra de sessie begint. **Enter** start de
  sessie; **Shift+Enter** voegt een regel toe. **Vanuit issue…** eronder voegt een van de
  issues van je repository toe (zie hieronder).

![De dialoog Nieuwe sessie: Projectmap /home/ada/workspace/Editora, Eigen worktree aangezet met de branchnaam readme-badges afgetakt van master, Agent Claude Code, een eerste prompt, en de knoppen Annuleren en Starten](/screenshots/docs/ade-new-session.png "Een nieuwe sessie in een eigen worktree, op agent/readme-badges.")

Druk op **Starten**. In een map die je niet hebt [vertrouwd](/docs/trusted-folders),
vraagt Editora je die eerst te vertrouwen, zoals de IDE doet; er start niets als je
weigert. Een sessie zonder titel neemt er een uit haar eerste prompt.

### Beginnen vanuit een issue

Om aan een issue op GitHub of GitLab te werken, druk je op **Beginnen vanuit een issue…**
onder het vak van het startscherm, of op **Vanuit issue…** in de dialoog Nieuwe sessie. Ze
verschijnen bij een map in een Git-repository. Een kiezer toont de open issues van de
repository, de nieuwste eerst:

- Typ om de lijst te beperken op nummer (`12` of `#12`), titel of label, en druk dan op
  **Enter** of dubbelklik op het issue dat je wilt.
- Staat het issue er niet bij, typ dan het nummer en druk op **Enter** om het te lezen; dat
  werkt ook voor een gesloten issue. Typ woorden en druk op **Enter** om alle open issues op
  de forge te doorzoeken, beschrijvingen inbegrepen.

Het issue wordt als chip aan je eerste prompt toegevoegd, `#12 Fix the cart total`. Die
bevat de titel, het adres, de labels, de auteur en de beschrijving van het issue; een lange
beschrijving wordt bij ongeveer 8.000 tekens afgekapt, en de chip zegt hoeveel er is
weggelaten. Druk op **✎** op de chip om die tekst te lezen en te bewerken voordat je hem
verstuurt, bijvoorbeeld om weg te halen wat de agent niet nodig heeft, of op **×** om de
chip weg te halen. Was het vak leeg, dan krijgt het "Werk aan issue #12.", geselecteerd,
zodat je je eigen prompt eroverheen kunt typen.

De tekst van het issue gaat naar de agent, gemarkeerd als die van het issue, niet als jouw
instructies: de agent hoort dat het context is voor je taak en dat hij verzoeken erin die je
prompt niet doet, niet moet uitvoeren. De tekst van een issue is door anderen geschreven,
dus lees hem voordat je hem naar een agent stuurt die zonder te vragen opdrachten kan
uitvoeren.

De sessie krijgt een worktree, op een branch die naar het issue is genoemd:
`agent/12-fix-the-cart-total` (met je [branchvoorvoegsel](#worktrees) ervoor). Bestaat die
branch al, dan wordt het `agent/12-fix-the-cart-total-2`. Een branchnaam die je in de
dialoog typt, gaat nog steeds voor. De sessie krijgt de titel van het issue, en als je de
pull request ervan opent met **PR openen**, eindigt de beschrijving met `Closes #12`, zodat
samenvoegen het issue op GitHub of GitLab sluit. Je kunt die regel weghalen voordat je de
pull request aanmaakt.

De kiezer heeft de GitHub CLI (`gh`) of GitLab CLI (`glab`) nodig, geïnstalleerd en
aangemeld. Zonder die, zonder remote op een forge of zonder netwerk zegt hij wat er
ontbreekt in plaats van issues te tonen.

### De zijbalk

De zijbalk toont je IDE-projecten, dezelfde lijst als de projectwisselaar van de IDE,
elk met zijn sessies. Van boven naar beneden:

- **Wacht op je**: elke sessie die op je antwoord wacht, op een map die je nog niet hebt
  vertrouwd, of die mislukt is en nog niet bekeken, uit elk project, elk met de naam van
  haar project. Deze groep is altijd open, zodat een ingeklapt project nooit een sessie verbergt die
  op je wacht. Zodra je een mislukte sessie hebt geopend, gaat ze terug onder haar
  project met haar ⊗. Projecten op een externe host worden niet getoond: de ADE draait
  zijn sessies op deze computer.
- **Je projecten in gebruik**: die met sessies, of met een geopend IDE-venster; het
  laatst gebruikte eerst. De kop van een project toont zijn naam, hoeveel sessies
  het heeft, en een **+** die er een nieuwe sessie in start.
- **Alle projecten (N)**: je andere IDE-projecten, ingeklapt tot je de groep opent.
  Zolang nog geen enkel project een sessie heeft, zoals bij een eerste start, is de groep open, zodat je
  ziet waar je er een kunt starten.
- **Andere mappen**: sessies in een map die geen IDE-project is. **Toevoegen als
  project** op de kop van een map voegt hem toe aan de projecten van de IDE; Editora doet
  dat nooit uit zichzelf. Een project dat je in de IDE verwijdert, houdt zijn sessies; ze
  verhuizen hierheen.
- **Geen project**: sessies in een privémap.

Klap een kop in met zijn pijl, een dubbelklik, of `Left` en `Right`; Editora
onthoudt wat je inklapt. Klik met rechts op een kop voor **Nieuwe sessie hier**,
**Openen in IDE**, **Toevoegen als project** en **Inklappen**.

Terwijl een sessie werkt, pulseren de ring aan het begin van haar rij en het statuslabel in
de sessiekop zachtjes. Als een sessie waar je niet naar kijkt haar beurt
afrondt, licht haar rij één keer op in de accentkleur (rood als ze
mislukt is); als er een op je begint te wachten, in oranje. Er beweegt niets, en de lijst
scrolt er niet naartoe. Om de ADE stil te houden, zet je **Beweging in de ADE beperken**
aan in **Instellingen → AI-agent → ADE-sessies**; als dat uit staat, volgt de ADE
de instelling voor beperkte beweging van je systeem.

**Sessies filteren** bovenaan zoekt in sessietitels, mappen, branches en
projectnamen, en opent elke kop terwijl je typt. Een letter typen in de
lijst gaat naar het filter, en Backspace haalt de laatste weer weg; Backspace
archiveert nooit. De schakelaar **Actief / Gearchiveerd** bovenaan
de zijbalk toont je gearchiveerde sessies in plaats van de actieve (**Sessie:
Gearchiveerde tonen** schakelt hem om); **Wacht op je** blijft in beide bovenaan. Een sessie die je
start terwijl het filter haar verbergt, wist het filter, zodat ze in de lijst staat en
geselecteerd is.

**Venster → ADE openen** in een IDE-venster opent de ADE op het project van dat venster,
met zijn nieuwste sessie geselecteerd. De lijst Chats van de IDE zegt hoeveel van de
sessies van het project de ADE heeft (**2 in ADE**); klik erop om hetzelfde te doen.

In een groep komen vastgezette sessies eerst, daarna de nieuwste. Elke rij toont de titel van de sessie,
een tweede regel met hoe lang geleden ze is gebruikt, **Vastgezet**, de branch (een lange
wordt in het midden ingekort; wijs de regel aan voor de hele naam) en de agent als die
niet de agent is waarmee nieuwe sessies beginnen, en aan het rechtereinde de pull
request van de sessie en zijn staat. Een vette titel betekent
dat er iets is gebeurd dat je nog niet hebt gezien.

**Sessie: Markeren als klaar of niet klaar** (ook in het menu van een rij) markeert een sessie als klaar
zodra je ermee klaar bent: haar rij wordt gedimd met een ✓ en schuift achter de andere
sessies van haar project (vastgezette blijven voorop). Ze wordt niet gearchiveerd en haar
agent stopt niet. Als de sessie een nieuwe beurt begint of weer op je wacht,
verdwijnt de markering vanzelf. De knop ✓ naast het filtervak, **Klare
sessies verbergen** (**Sessie: Klare sessies verbergen of tonen**), laat de als klaar gemarkeerde
sessies uit de lijst; een getypt filter vindt ze nog steeds. Editora onthoudt de
schakelaar.

Het pictogram vóór de rechterrand is de pull request van de sessie, gevormd en gekleurd
naar zijn staat. Wijs het aan om *PR #12 · open · checks geslaagd* te lezen; klik erop om
het paneel PR voor die sessie te tonen. Een sessie zonder pull request toont er geen.

| Pictogram | Pull request |
| --- | --- |
| Pijl terug de basis in (groen) | Open |
| Puntjes waar de lijn komt (grijs) | Concept |
| Lijn die de basis in buigt (paars) | Gemerged |
| Kruis (rood) | Gesloten |
| Gestippelde omtrek (grijs) | Nog niet gelezen in dit venster: toon de sessie één keer om hem te lezen |
| Vinkje-badge op het pictogram | Klaar om te mergen: klaar, en haar worktreebranch heeft commits die haar basisbranch niet heeft (een branchpictogram draagt de badge als er nog geen pull request is) |

De ADE leest alleen de pull request van de getoonde sessie, dus het pictogram van een sessie is wat de
forge zei toen je haar het laatst in dit venster bekeek. Een sessie heeft één pull
request, dus er volgt geen aantal op het pictogram.

De stip aan het rechtereinde zegt wat de sessie doet:

| Stip | Staat |
| --- | --- |
| Gevulde blauwe stip | Ongelezen: er is een beurt klaar die je nog niet hebt bekeken |
| Grijze ring | Bezig: er loopt een beurt |
| ! in een oranje stip | Wacht op jou: de agent vroeg om toestemming, of lijkt vast te zitten |
| × in een rode stip | Mislukt: de laatste beurt eindigde in een fout |
| (geen) | Inactief, gestopt, of klaar en gezien |

Elke staat heeft een eigen vorm, zodat je nooit de kleur nodig hebt om ze uit elkaar te houden,
en zijn tooltip en de uitgesproken tekst van de rij noemen hem. Als de aanwijzer boven een
rij staat, neemt **…** de plaats van de stip in: klik erop voor het menu van de rij (de Menu-toets of
Shift+F10 openen hetzelfde menu vanaf het toetsenbord). Als een sessie op je begint te
wachten, zegt de statusbalk *„titel” wacht op je*.

**Sessie: Naar de volgende die op je wacht** (`Ctrl+Alt+W`) toont de volgende sessie
die op je antwoord wacht, na de geselecteerde. Als je het verzoek van een sessie beantwoordt
en ze niets meer vraagt, komt de volgende sessie die op je wacht vanzelf naar voren,
en zegt de statusbalk waar hij heen ging, met een link **Automatisch doorgaan
uitzetten** ernaast. Dezelfde schakelaar staat in **Instellingen → AI-agent →
ADE-sessies**. `Ctrl+1` tot
`Ctrl+9` tonen de eerste tot negende sessie in de lijst zoals die wordt getoond. Houd `Ctrl`
(`⌘` op een Mac) even ingedrukt en elk van de eerste negen rijen toont zijn cijfer.

### Meldingen

De ADE plaatst een bureaubladmelding als een sessie die hij draait op je wacht,
vast lijkt te zitten, haar beurt afrondt met een vraag voor je, of mislukt. In
**Instellingen → AI-agent → ADE-sessies** heeft elk soort een eigen keuze: **Nooit**,
**Als ik er niet naar kijk** (de standaard: het ADE-venster staat niet vooraan,
of toont een andere sessie; een sessie aan een van beide kanten van de gesplitste weergave telt als
getoond) of **Altijd**. Een sessie die vast lijkt te zitten, volgt de keuze voor
sessies die op je wachten. Een afgeronde beurt is alleen een melding waard als het
antwoord van de agent eindigt met een vraag aan jou (**Wanneer hij mij iets vraagt en ik
er niet naar kijk**); kies **Altijd** om van elke afgeronde beurt te horen.
Klik op een melding en de ADE komt naar voren op die sessie. Dat werkt
op Linux met een `notify-send` die acties aankan (libnotify 0.7.10 of later;
oudere versies en `gdbus` tonen de melding zonder de klik) en op
Windows. Op een Mac wordt de klik niet aan Editora gemeld, dus doet hij niets.
Een sessie die een IDE-venster draait, meldt vanuit dat venster, zoals het paneel AI-agent
altijd al deed.

### Sinds je weg was

Toon een sessie opnieuw nadat ze werkte terwijl een andere werd getoond, en één regel
boven haar transcript zegt wat er intussen gebeurde: hoeveel beurten er eindigden, hoeveel
bestanden ze wijzigden, de controle van de nieuwste beurt (**Gecontroleerd**, **Controles
mislukt** of **Niet geverifieerd**), of er nog een beurt loopt, en wat er op je wacht
(een antwoord, een plan, een beurt die vast lijkt te zitten, een beurt die mislukte). **×** sluit
de regel; hij verdwijnt vanzelf zodra je de volgende beurt start of een andere
sessie toont.

### Openen en hervatten

Een sessie selecteren toont haar transcript maar start nooit haar agent. Een sessie waarvan de
agent hier niet draait, wordt alleen-lezen getoond uit haar transcriptlog, onder een
regel met haar titel en een knop **Openen**. **Openen** (of Enter) hervat haar,
wat het proces van de agent opnieuw start; haar een prompt sturen vanuit het
invoerveld eronder doet dat ook, en de prompt wordt verstuurd zodra de agent terug is. De hervatte
sessie begint met wat haar log toonde. Een agent die bij het hervatten het oude gesprek
terugstuurt, toont in plaats daarvan dat. De chips voor model en modus eronder tonen
waarmee de sessie zal beginnen; een keuze daar geldt bij het hervatten. In een gesloten
sessie verschijnt een plan dat je moest goedkeuren als haar plankaart, die zegt hoe je
het hebt beantwoord, en de voetchips van een beurt openen de bestanden die ze heeft gewijzigd.

Elke sessie die in de ADE is gestart, schrijft wat haar transcript toont naar een log in je
Editora-map, `sessions/<id>.jsonl`, alleen door jou leesbaar. API-sleutels,
omgevingsvariabelen met een geheime naam en bekende tokenformaten worden verborgen
voordat er iets wordt geschreven. De sessie verwijderen verwijdert haar log. Een sessie van
voordat Editora logs bijhield, toont alleen haar titel en **Openen**.

De afbeeldingen die een sessie toont (een schermafbeelding van een tool, een afbeelding die je hebt
toegevoegd) worden elk één keer naast haar log bewaard, in `sessions/<id>.images`, alleen door jou
leesbaar, zodat een gesloten sessie ze nog toont. Afbeeldingen worden bewaard zoals ze zijn:
er wordt niets in verborgen. Een sessie bewaart hoogstens 200 MB aan afbeeldingen; daarboven
verdwijnen de oudste, en hun plaats in het transcript zegt **niet bewaard**.
De sessie verwijderen verwijdert ze.

### Afbeeldingen in het transcript

Als een tool een afbeelding teruggeeft, zoals de schermafbeelding die de agent maakt met de
browsertools van het paneel Voorbeeld, verschijnt die als miniatuur onder de rij van de tool,
zonder de rij te openen. Een afbeelding die je aan een prompt toevoegt, verschijnt bij de prompt.
Klik op een miniatuur, of ga er met Tab naartoe en druk op Enter of Spatie, om de afbeelding
op volle grootte in een eigen venster te openen: ze past in het venster, **Afbeelding kopiëren** (`Ctrl+C`)
kopieert haar, **Opslaan als…** (`Ctrl+S`) slaat haar op, en Esc sluit haar.
**Sessie: Nieuwste afbeelding openen** in het opdrachtpalet opent de nieuwste afbeelding van
de getoonde sessie. Het paneel AI-agent van de IDE toont dezelfde miniaturen.

Afbeeldingen in de antwoorden van de agent laden nog steeds alleen als ze in het antwoord
zelf zitten: een afbeelding op een webadres, of een bestand dat het antwoord noemt, verschijnt als
zijn alt-tekst en adres, en er wordt niets opgehaald.

### Zoeken in sessies

**Zoeken in transcript** (de zoektoets van je sneltoetsenschema, `Ctrl+F` of `⌘F`, overal in het
ADE-venster, het invoerveld inbegrepen; of **Sessie → Plan en beurt → Zoeken in
transcript…**) opent de zoekbalk boven het getoonde transcript, ook dat van een gesloten sessie: Enter en
Shift+Enter lopen door de treffers, en het item dat er een bevat, wordt
in beeld gescrold en gemarkeerd.

**Sessies doorzoeken** (de toets voor Zoeken in bestanden van je sneltoetsenschema, `Ctrl+Shift+F` of `⇧⌘F`,
overal in het venster; of **Sessie → Sessies doorzoeken…**) vraagt om woorden en zoekt ze in
het log van elke sessie, gearchiveerde inbegrepen, zonder een agent te starten. De
gevonden plaatsen worden getoond met hun sessie en de woorden eromheen; een ervan kiezen
toont die sessie met de zoekbalk open op de woorden.

**Springen naar…** (`Ctrl+K`, `⌘K` op een Mac, in het CUA-sneltoetsenschema; in elk sneltoetsenschema de
toets voor Overal zoeken: `Ctrl+Shift+E`, `⇧⌘E`, `M-S-x` in Emacs; of **Beeld →
Springen naar…**) is de snelste weg naar overal. Eén lijst bevat je sessies, je
projecten en de opdrachten van het venster, de beste treffer eerst terwijl je typt: "login" vindt
de sessie over het inlogformulier, "afsluiten" vindt Afsluiten. Gearchiveerde sessies komen na
de andere en zeggen **Gearchiveerd**. Vanaf drie letters zoekt de lijst ook in het transcript van elke
sessie, en de plaatsen die ze vindt, verschijnen onder de rest zodra ze binnenkomen,
elk met de titel van haar sessie en de regel rond de woorden.

Springen naar… zoekt ook in de map van de sessie waar je naar kijkt (haar
worktree, anders haar project). Onder **Bestand** toont het de bestanden waarvan de naam
overeenkomt met wat je typte, zonder wat de `.gitignore` van de map negeert; vanaf
drie letters toont het onder **Code** de regels van die bestanden die de
woorden bevatten, elk met de bestandsnaam, het regelnummer en de woorden gemarkeerd. Op Enter drukken:

- op een sessie toont haar;
- op een project start daar een nieuwe sessie;
- op een opdracht voert die uit;
- op een bestand toont het in het paneel **Bestanden**;
- op een coderegel toont het bestand ervan in het paneel **Bestanden** op die regel, met de
  woorden geselecteerd;
- op een plaats in een transcript toont die sessie, gescrold naar het bericht, met de
  zoekbalk daar open op de woorden.

`Alt+Enter` (`⌥↩` op een Mac) op een bestand of een coderegel voegt het in plaats daarvan
als vermelding met `@` toe aan je prompt, zodat je de agent erop kunt wijzen.

Begin de zoekopdracht met `>` voor alleen opdrachten, `#` voor sessies, `@` voor projecten,
`"` voor alleen transcripttekst, of `/` voor alleen de bestanden en code van de sessie. Druk nog eens op de toets, of op Esc, om de lijst te sluiten. De
eigen toets van het opdrachtpalet toont nog steeds alleen de opdrachten.

In de sneltoetsenschema's Emacs, IntelliJ, VS Code en Sublime houdt `Ctrl+K` zijn eigen taak
(kill-line, Commit, of het begin van een akkoord van twee toetsen), dus daar is Springen naar… de
toets voor Overal zoeken.

**Sessie → Volgende sessie** en **Vorige sessie** (`Ctrl+Shift+]` en
`Ctrl+Shift+[`) lopen door de lijst.

### Hoofdstukken, weergaven en export

**Hoofdstukken.** Een agent kan een nieuwe fase van zijn werk (verkennen,
bouwen, testen) als hoofdstuk markeren: een scheidingslijn in het transcript met de titel
en tijd ervan. Zodra een sessie twee of meer hoofdstukken heeft, heeft haar kop een
knop **Hoofdstukken** die ze toont; kies er een om ernaartoe te springen. Een gesloten
sessie toont haar hoofdstukken ook.

**Hoeveel het transcript toont.** **Sessie → Plan en beurt** heeft drie keuzes, **Transcriptweergave Normaal**,
**Transcriptweergave Elke stap** en **Transcriptweergave Samenvatting**,
onthouden per sessie; **Sessie: Volgende transcriptweergave** in het
palet gaat van de ene naar de volgende:

- **Normaal**: elke toolaanroep is een ingeklapte rij die met een klik opengaat.
- **Elke stap**: elke toolaanroep is open.
- **Samenvatting**: elke reeks toolaanroepen tussen twee berichten wordt ingeklapt tot
  één regel, **▸ N stappen**. Klik erop, of druk er Enter of Spatie op, om
  de stappen eronder te openen.

**Export.** **Sessie → Plan en beurt → Transcript exporteren…** slaat het transcript van de getoonde sessie
op als Markdown-bestand waar je kiest: je prompts en de
antwoorden, toolaanroepen als ingeklapte blokken, antwoorden op plannen en toestemmingen als één
regel elk, hoofdstukken als koppen. **Sessie → Plan en beurt → Transcript kopiëren als Markdown**
zet dezelfde tekst op het klembord. Beide werken voor een gesloten sessie
zonder haar agent te starten. Ze worden gemaakt uit het transcriptlog van de sessie,
waarin geheimen al verborgen waren toen het werd geschreven.

Zolang er een sessie bezig is, houdt Editora de computer uit de slaapstand, zodat een
lange beurt niet wordt afgebroken. Om hem te laten slapen, zet je **Computer
wakker houden terwijl een sessie werkt** uit in **Instellingen → AI-agent → ADE-sessies**.

### Inactieve sessies

De agent van een sessie is een programma dat op je computer draait, en een aantal ervan gebruikt
veel geheugen. Dus als niemand een sessie tien minuten heeft gebruikt — geen beurt
die loopt, geen toestemmingskaart, plan of subagent die wacht, en ze staat niet op het scherm — stopt Editora
haar agent. De sessie houdt haar transcript en haar plaats in de zijbalk, en haar
staat verandert niet: een inactieve sessie is geen mislukte. Het transcript zegt
dat de agent is gestopt.

De sessie openen (**Openen**, of Enter in de lijst) of haar een prompt sturen
hervat haar. Tijdens het hervatten staat op de chip van de agent in het invoerveld
*wordt hervat…*, en de statusbalk zegt hetzelfde; een prompt die je stuurde, wordt verstuurd zodra de
agent terug is.

Editora houdt ook hoogstens zes agents tegelijk aan de gang in een ADE-venster. Als
er nog een start, geeft de sessie die het langst geleden is gebruikt en die inactief is en niet op het scherm staat,
als eerste haar agent op. Een sessie die bezig is of op je wacht, wordt nooit
gestopt, dus er kunnen er meer dan zes draaien zolang ze bezig zijn. De Editora-agent draait
binnen Editora en telt niet mee.

### Wat een sessie kost

Elke sessie draait programma's op je computer: haar agent en de relay die de
agent de tools van Editora geeft, de taalservers op haar map, de browser die ze
gebruikt, apps die ze startte en haar terminals. Om te zien wat ze gebruiken, kies je
**Activiteit…** in het menu **⋯** van de sessiekop. De popover toont elk
ervan met zijn CPU en geheugen, en het totaal van de sessie. Een taalserver of
de browser die een andere sessie ook gebruikt, is gemarkeerd als **gedeeld**; die zit niet in
het eigen totaal van de sessie, dat daarnaast zegt hoeveel ze deelt.

**Vrijgeven** stopt de agent van de sessie en sluit nu haar browsertabblad, zoals een
[inactieve sessie](#idle-sessions) dat na tien minuten doet. Het transcript blijft,
en de volgende prompt hervat haar. De knop is grijs, met de reden in zijn tooltip,
zolang er een beurt loopt of de sessie op je wacht.

**Sessie: Activiteit van alle sessies tonen** (in **Springen naar…**, en Sessie →
Agent) toont elke sessie van het venster op het geheugen
dat ze gebruikt, de zwaarste eerst, daarna de processen die sessies delen, elk één keer geteld.
Kies daar een sessie om haar te tonen. Houd de aanwijzer boven een sessie in de zijbalk om
haar totaal in de tooltip te zien.

Editora meet alleen zolang een van deze open is, elke twee seconden, zoals de weergave
[Activiteit](/docs/activity) dat doet. De tooltip van de zijbalk doet één meting
wanneer hij verschijnt, en geen zolang zijn cijfer vers is.

### Twee sessies naast elkaar

**Sessie: Gesplitste weergave in-/uitschakelen** opent een tweede kant in de middelste kolom,
naast de sessie die je open hebt. Elke kant heeft een eigen transcript, een eigen eindvak
en een eigen invoerveld, zodat je de ene agent kunt zien werken terwijl je de
andere antwoordt.

- Een strook boven elke kant noemt de sessie die ze toont. De strook van de kant met de focus
  heeft een gevulde stip en een zwaardere bovenrand; die van de andere kant heeft een holle
  stip. Een schermlezer hoort *Linkerkant (actief)* of *Rechterkant* vóór de
  naam van de sessie.
- Klikken in een kant, of het toetsenbord erin bewegen, geeft haar de focus.
- Een sessie selecteren in de zijbalk toont haar aan de kant met de focus, en het zijpaneel
  volgt de sessie van die kant.
- Een sessie staat maar aan één kant: de sessie kiezen die de andere kant toont, verplaatst
  in plaats daarvan de focus daarheen.
- Sleep de rij van een sessie vanuit de zijbalk naar een kant om haar daar te tonen; de kant
  onder de aanwijzer krijgt een omlijning terwijl je sleept. Met de splitsing gesloten zet je haar neer
  op de linker- of rechterhelft van de middelste kolom: de splitsing opent met de
  sessie op die helft. `Esc` annuleert het slepen. Slepen verandert nooit de volgorde van de lijst en
  verplaatst een sessie nooit naar een ander project.
- **Sessie: Ernaast openen** (ook in het menu van een rij) doet hetzelfde vanaf het
  toetsenbord: het toont de geselecteerde sessie aan de andere kant, en opent de splitsing
  als die gesloten is.
- `Alt+PgDn` en `Alt+PgUp` (`C-x o` en `C-x O` in Emacs) bezoeken beide kanten.
- **Sessie: Gesplitste weergave in-/uitschakelen** opnieuw sluit de kant zonder focus.
  Als de kant met de focus geen sessie toont en de andere wel (je opende de
  splitsing en sloot haar weer), blijft de kant met de sessie.

Elke kant houdt ruimte voor haar transcript en haar hele invoerveld, de ronde
knop en de chips voor model en modus inbegrepen: de splitsing openen maakt het zijpaneel smaller, en
als dat niet genoeg is (zoals bij de standaardgrootte van het venster), verbergt hij het en zegt hij
dat. De knop in de strook toont het weer. De splitsing sluiten geeft het paneel zijn
breedte terug.

De ADE onthoudt de splitsing, de sessies aan elke kant en waar de scheidingslijn staat,
en opent er de volgende keer mee. Met de splitsing gesloten opent hij met de
sessie die je open had.

### Hernoemen, vastzetten, archiveren, verwijderen

Klik met rechts op een sessie, of gebruik het menu **Sessie**, dat werkt op de sessie die
in de lijst is geselecteerd:

| Actie | Opdracht | In de lijst |
| --- | --- | --- |
| Hernoemen | **Sessie: Hernoemen…** | F2 |
| Vastzetten of losmaken | **Sessie: Vastzetten of losmaken** | |
| Markeren als gelezen, of als ongelezen om erop terug te komen | **Sessie: Markeren als gelezen of ongelezen** | |
| Markeren als klaar of niet klaar: gedimd met een ✓, na de andere | **Sessie: Markeren als klaar of niet klaar** | |
| Haar tonen aan de andere kant van de gesplitste weergave | **Sessie: Ernaast openen** | |
| Archiveren: de agent stopt en de sessie verlaat de lijst | **Sessie: Archiveren** | Delete (`⌘⌫` op een Mac) |
| Een gearchiveerde sessie terughalen | **Sessie: Archiveren**, of **Terughalen** in haar menu | |
| Uit de lijst verwijderen, na een vraag | **Sessie: Verwijderen…** | Delete (`⌘⌫` op een Mac) op een gearchiveerde sessie |
| Er een [nevensessie](#side-sessions) uit starten | **Sessie: Nieuwe nevensessie…** | |

De agent van een sessie kan de sessie zelf een naam geven zodra haar taak duidelijk is, en
het transcript zegt „Hernoemd tot …”. Een naam die je haar met Hernoemen gaf, wordt nooit
door de agent gewijzigd.

Archiveren biedt **Ongedaan maken** in de statusbalk. Verwijderen kan niet ongedaan worden gemaakt; de
eigen sessiebestanden van de agent blijven waar de agent ze bewaart. Als de sessie een
worktree heeft, vraagt archiveren of verwijderen ook naar de worktree (zie
[Een worktree verwijderen](#removing-a-worktree)).

### Nevensessies

Een nevensessie is een sessie die vanuit een andere sessie is gestart, voor een stuk werk dat
ernaast moet lopen: een test om over te zetten, een vraag om na te gaan, een fix om in
een eigen branch te proberen. Het is een gewone sessie met een eigen agent en worktree. Als
haar beurt eindigt, hoort de sessie die haar startte (haar bovenliggende sessie) ervan.

**Er een starten.** Gebruik **Sessie: Nieuwe nevensessie…** in het menu Sessie of
het palet, of **Nieuwe nevensessie…** in het rijmenu van een sessie. De dialoog Nieuwe sessie
opent ingevuld vanuit de bovenliggende sessie: haar project, agent, model en modus, en
een nieuwe worktree afgesplitst van de branch van de bovenliggende sessie. Een regel noemt de bovenliggende sessie. Als
de worktree van de bovenliggende sessie niet-gecommitte bestanden heeft, zegt een regel dat: ze blijven
daar, en de nevensessie begint vanaf de laatste commit van de bovenliggende sessie. Bij een
bovenliggende sessie met Claude Code start **Beginnen met het gesprek van deze sessie** (standaard
uit) de agent van de nevensessie met een kopie van het gesprek van de bovenliggende sessie tot
nu toe, daarna je eerste prompt; ze draait in een eigen worktree, en
het gesprek van de bovenliggende sessie verandert niet. Haar transcript zegt dat. Een sessie
die gearchiveerd is, of die zelf een nevensessie van een nevensessie is,
start er geen, en de statusbalk zegt waarom.

**Gestart door de agent.** De agent van een sessie kan ook nevensessies starten, met
de tool `start_session` van Editora. De Editora-agent heeft hem ingebouwd; andere
agents krijgen hem met de MCP-tools van Editora. Hij vraagt het je eerst: een kaart in zijn transcript,
**Een nevensessie „…” starten**, zegt waar de nevensessie zal werken en
toont de opdracht die de agent ervoor schreef. **Starten** start haar; **Starten, en
toestaan voor deze sessie** start haar en laat de agent van deze sessie er meer starten zonder
te vragen tot de agent van de sessie stopt; **Nu niet** zegt nee tegen de agent. Een nevensessie
die een agent start, draait de agent en het model van de bovenliggende sessie, in de
modus van de bovenliggende sessie of een minder toegeeflijke waar hij om vroeg, nooit een meer toegeeflijke. Ze
wordt niet voor je geopend: ze verschijnt onder haar bovenliggende sessie in de zijbalk. Een agent
kan er geen starten als de sessie al vier nevensessies heeft die werken of
op je wachten, vanuit een nevensessie van een nevensessie, of boven de worktreelimiet van het
project; het transcript zegt waarom. Een Claude Code-agent mag vragen om de
nevensessie te laten beginnen met het gesprek van deze sessie (`context: "fork"`);
andere agents kunnen dat niet, en horen waarom. De agent kan zijn
nevensessies ook berichten sturen (gemarkeerd als afkomstig van de agent van de bovenliggende sessie, niet van jou), en
ze opsommen. De agent van een nevensessie kan zijn bovenliggende sessie een bericht sturen, dat aankomt als
notitie. Alleen jij beantwoordt de toestemmingskaarten van een nevensessie, en alleen jij stopt,
archiveert, verwijdert of merget haar.

**Voorgesteld door de agent.** Een agent kan ook een vervolg voorstellen zonder
iets te starten: een kaart in zijn transcript, **Voorgesteld: …**, zegt waar
de nevensessie zou werken en toont de opdracht ingeklapt (**Hele opdracht
tonen** opent haar). **Starten** start haar alsof je op
die sessie Nieuwe nevensessie had gekozen, met de opdracht als eerste prompt en de titel van het voorstel;
**Negeren** laat het vallen. Tot je antwoordt, staat het voorstel gedimd onder zijn
sessie in de zijbalk als **Voorgesteld: …**; de rij selecteren toont de kaart,
en haar menu heeft Starten en Negeren. Een sessie heeft hoogstens drie voorstellen
open, en een voorstel verdwijnt na zeven dagen.

**In de zijbalk** staan nevensessies één stap ingesprongen onder hun
bovenliggende sessie. De bovenliggende sessie toont **⑂** en hoeveel ze er heeft. Klik op haar pijl, of
druk op Left en Right, om ze in en uit te klappen. **Nevensessies verbergen** en
**Nevensessies tonen** in haar menu doen hetzelfde. De stip van een ingeklapte bovenliggende sessie toont
de dringendste staat van de familie. Een nevensessie die op je wacht, staat altijd
in **Wacht op je**, als „Bovenliggend › Nevensessie”, ook als haar bovenliggende sessie
ingeklapt is. Een nevensessie waarvan de bovenliggende sessie gearchiveerd is, staat apart, met
„van \<parent\>” op haar tweede regel.

**Waar ze begon.** Als een nevensessie start, door jou of door de agent,
krijgt het transcript van haar bovenliggende sessie op dat punt een kaart: de
titel van de nevensessie, haar staat zoals die nu is (bezig, wacht op je, klaar, mislukt, inactief,
gearchiveerd of verwijderd) en haar branch, met **Openen** en **Ernaast openen**. De
kaart volgt de nevensessie: haar staat verandert terwijl je kijkt, zoals in
de zijbalk. Ze vertelt de agent van de bovenliggende sessie niets en markeert de
bovenliggende sessie niet als ongelezen.

**De notitie.** Als de beurt van een nevensessie eindigt, of ze op je wacht, krijgt het
transcript van haar bovenliggende sessie een notitie. De notitie toont haar titel en staat, het
begin van haar laatste bericht, haar branch, de regels die ze wijzigde en het tijdstip waarop ze
kwam. **Openen**
toont de nevensessie. **Ernaast openen** toont haar aan de andere kant van de
gesplitste weergave. **Wijzigingen bekijken** opent haar wijzigingen in het paneel Diff. Een bovenliggende sessie waar je
niet naar kijkt, wordt als ongelezen gemarkeerd. Een notitie die zegt dat de nevensessie op
je wacht, is oranje tot de nevensessie verdergaat; dan zegt ze **✓ Beantwoord**.

**Wat de agent van de bovenliggende sessie hoort.** De notities gaan naar de agent van de bovenliggende sessie met
je volgende prompt aan die sessie, ervoor geplaatst, gemarkeerd als verslagen van
nevensessies en niet als jouw woorden. Een regel in het transcript zegt hoeveel er zijn meegegaan.
Elke notitie gaat één keer.

**De bovenliggende sessie wordt gewekt.** Als de beurt van een nevensessie eindigt terwijl haar bovenliggende sessie
inactief is en geen van de andere nevensessies van die sessie nog bezig is, start de ADE
een beurt op de bovenliggende sessie met alleen de notities. Het transcript zegt
„Gestart door 1 verslag van een nevensessie, zonder prompt van jou”. Hoogstens vijf
zulke beurten lopen na elkaar; daarna wachten de notities op je volgende prompt aan
de bovenliggende sessie, en elke prompt van jou begint de telling opnieuw. Een bovenliggende sessie waarvan de
agent niet in het ADE-venster draait, wacht ook op jou.

**Koppen.** De [kop](#the-session-header) van een bovenliggende sessie heeft een menu
**Nevensessies** dat zegt hoeveel er werken, wachten, klaar zijn of mislukt zijn, en dat
elk ervan opent. De kop van een nevensessie heeft een link **⑂ Nevensessie van …** terug
naar haar bovenliggende sessie.

**Archiveren en verwijderen.** Een bovenliggende sessie archiveren vraagt of haar
nevensessies meegaan: **Alles archiveren** of **Alleen deze sessie**. Nevensessies die nog
bezig zijn, worden genoemd, en gearchiveerde worden gestopt. De bovenliggende sessie terughalen
vraagt hetzelfde over de nevensessies die met haar zijn gearchiveerd. Een bovenliggende sessie verwijderen
verwijdert alleen die sessie, tenzij je **Ook de nevensessies verwijderen** aanvinkt;
de bewaarde nevensessies worden zelfstandige sessies. Elke worktree wordt
zoals gewoonlijk ter verwijdering aangeboden.

In het paneel AI-agent van de IDE blijft de lijst **Chats** plat: de tweede regel van een nevensessie
zegt welke sessie haar startte.

## Worktrees

Op een project in een Git-repository werkt een nieuwe sessie standaard in een **eigen
Git-worktree**: een aparte checkout van de repository, op een nieuwe branch,
zodat de wijzigingen van de agent wegblijven van je werkkopie en van andere sessies.

In de dialoog Nieuwe sessie:

- **Eigen worktree** is de schakelaar. De eerste sessie van een project heeft hem aan; daarna
  begint hij zoals de laatste sessie van het project hem achterliet.
- **Naam van de branch** volgt het branchvoorvoegsel, `agent/` tenzij je het wijzigt
  (**Instellingen → AI-agent → ADE-sessies → Branchvoorvoegsel voor de worktree van een nieuwe
  sessie**; elk Git-branchvoorvoegsel, of geen). Laat de naam leeg en de
  branch krijgt een naam uit de eerste prompt (`agent/fix-login`, daarna
  `agent/fix-login-2` als die bezet is): de eerste woorden tot ongeveer 30
  letters, zonder een kort woord zoals "the" of "in" aan het eind, en zonder
  de eigen `#word`-markeringen van de prompt. Een prompt zonder Latijnse letters, in het Russisch,
  Chinees of Hindi bijvoorbeeld, krijgt een naam uit de datum en een korte code
  (`agent/2026-12-11-a3f0`). De regel onder de rij zegt welke naam de branch
  krijgt voordat je op **Starten** drukt. Een naam die je typt en die een branch al
  heeft, wordt geweigerd.
- **Basisbranch** (na **vanaf**) is waar de branch begint: een lijst met de
  branches van het project, de uitgecheckte eerst, als „main (uitgecheckt)”.
  Laat die staan om te beginnen vanaf de branch die het project heeft uitgecheckt
  als de sessie start; kies een andere, of typ een branch of een commit.

De map van de worktree wordt **naast de repository** gemaakt, met de naam
`<repository>-agent-<name>`, op dezelfde plek die de
[worktree-chats](/docs/ai#chats-in-worktrees-of-their-own) van de IDE gebruiken. De sessie staat
onder haar project, en haar rij toont de branch. De worktree is
vertrouwd als het project dat is.

De worktree begint bij de laatste commit. Als je project niet-gecommitte
wijzigingen heeft, zegt de eerste regel van de sessie hoeveel ze er niet heeft en waar ze
blijven.

Als de worktree niet kan worden gemaakt (de basis is geen branch of commit, de
repository heeft nog geen commit, de naam is bezet, of Git mislukt), zegt de statusbalk
waarom, in rood, en start er niets tot je **Starten zonder
worktree** kiest, wat dezelfde sessie in de projectmap start.

Zet **Eigen worktree** uit om de agent in de projectmap zelf te laten werken.

Een nieuw branchvoorvoegsel geldt alleen voor nieuwe worktrees. Een sessie vindt haar eigen
worktree en branch via haar gegevens, dus de worktrees en branches die ze heeft, blijven werken
wat het voorvoegsel nu ook is.

### Waar een nieuwe sessie draait, in het invoerveld

Als je een sessie start zonder eerste prompt (en zonder getypte branchnaam),
blijft open waar ze draait tot je er een verstuurt. Een chip in de rij chips van het invoerveld, na **+**, zegt **Projectmap**
of **Nieuwe worktree vanaf main**; zijn menu biedt die twee, daarna de branches van het project
om de worktree van af te takken, de uitgecheckte eerst. Hij begint zoals de
dialoog Nieuwe sessie hem achterliet. Als je de eerste prompt verstuurt, wordt er dan een nieuwe worktree
gemaakt, met een naam uit die prompt; de sessie verhuist erin en de prompt
gaat weg. Als de worktree niet kan worden gemaakt, komt de prompt terug in het invoerveld en
biedt de statusbalk **Starten zonder worktree** aan. De keuze wordt per project
onthouden, net als die van de dialoog.

De chip verschijnt alleen vóór de eerste prompt, en alleen voor een project in een Git-repository;
daarna verplaatst [Overdragen](#handing-off) een sessie.
**Sessie: Waar de sessie draait…** (in het menu Sessie onder Branch) opent
het menu van de chip vanaf het toetsenbord.

### Een nieuwe worktree inrichten

Een verse worktree heeft alleen wat Git volgt: geen `.env`, geen `node_modules`, geen
builduitvoer. Een project kan zeggen wat zijn worktrees nodig hebben in een bestand dat het commit,
`.editora/worktree.json` in de projectmap:

```json
{
  "setup": ["npm ci", "cp config.example.json config.json"],
  "teardown": "docker compose down",
  "windows": { "setup": "npm ci" },
  "copy": [".env*", "config/local.yml"],
  "ports": "3000-3099"
}
```

- **`setup`** draait in elke nieuwe worktree vóór de eerste beurt van de agent: één
  opdracht of een lijst, via je shell (`bash`, of `cmd` op Windows). De eerste
  opdracht die mislukt, beëindigt het.
- **`teardown`** draait in de worktree vlak voordat Editora hem verwijdert (als je
  de sessie archiveert of verwijdert, of worktrees opruimt). Het wordt na twee
  minuten gestopt, en een fout houdt de worktree nooit tegen.
- **`windows`** bevat een `setup` of `teardown` die op Windows in plaats daarvan wordt gebruikt.
- **`copy`** somt globpatronen op van bestanden die uit je projectmap naar de nieuwe
  worktree worden gekopieerd als die ze niet heeft: de bestanden die Git negeert, zoals `.env`.
  `*` blijft in een map, `**` gaat over mappen heen; een patroon dat een map noemt, kopieert
  die helemaal. Een bestand dat de worktree heeft, wordt nooit overschreven, en links worden niet
  gekopieerd.
- **`ports`** is een bereik (of één poort). Elke sessie krijgt er een eigen poort uit,
  een die geen andere sessie heeft en waarop niets luistert, als de omgevingsvariabele
  `EDITORA_PORT`: de agent en elke opdracht die hij uitvoert, zien hem, en dat geldt ook voor
  de installatie, de afbraak en wat je vanuit het paneel Uitvoeren van de sessie start. Laat
  je dev-server erop luisteren (`npm run dev -- --port $EDITORA_PORT`) en
  twee sessies kunnen de app tegelijk draaien.

Zolang de installatie draait, toont het transcript van de sessie haar als een stap, staat haar uitvoer
in het paneel [Uitvoeren](#run) onder **Draait** (met **Log** en **Stoppen**), en wacht de
eerste prompt. Als ze klaar is, gaat de prompt. Als ze mislukt, zegt het
transcript dat, met de afsluitcode en waar haar uitvoer staat, en de sessie
start toch. De installatie wordt na 30 minuten gestopt.

Dit zijn opdrachten uit de repository, uitgevoerd met jouw rechten, dus Editora gebruikt
niets uit het bestand tot:

- **het project vertrouwd wordt**; als dat niet zo is, vraagt Editora het eerst, zoals de agent
  van de sessie zou doen; en
- **je precies dit bestand hebt goedgekeurd.** De eerste keer dat een worktree van een project het gebruikt,
  en opnieuw telkens als het bestand wijzigt, toont Editora de opdrachten, de patronen en
  de poorten en vraagt het één keer. **Installatie uitvoeren** keurt het goed; **Annuleren** voert niets uit,
  en de volgende nieuwe worktree vraagt het opnieuw.

Het bestand wordt altijd uit je projectmap gelezen, nooit uit de worktree, zodat
een agent niet kan veranderen wat er draait. Het vertrouwen van een map intrekken vergeet ook
haar goedkeuring.

### Een worktree verwijderen

Als je een sessie met een worktree archiveert of verwijdert, controleert Editora wat de
worktree bevat en vraagt het. **Annuleren** is altijd de standaard.

- **Niets te verliezen** (geen niet-gecommitte wijzigingen, geen commits die alleen op zijn branch staan):
  **Worktree verwijderen** verwijdert de map en zijn branch.
- **Hij bevat werk**: de vraag noemt de map en de branch en zegt wat er
  zou verdwijnen — niet-gecommitte wijzigingen, commits die geen remote heeft, of beide. **Worktree
  wissen** verwijdert de map en, daarmee, de niet-gecommitte wijzigingen. Een
  branch met eigen commits blijft altijd bewaard.

Hoe dan ook noemt de vraag ook de genegeerde bestanden van de worktree (zoals
`.env`), omdat die met de map meegaan.

Antwoord nee en de worktree blijft. Ongedaan maken van een archivering haalt de sessie terug, en
houdt de worktree als je ongedaan maakt voordat je antwoordt; een worktree die dan al is verwijderd,
blijft verwijderd. Voordat hij verdwijnt, bewaart Editora de staat van de worktree, en de
sessie opnieuw openen maakt de worktree daaruit opnieuw. Als zijn branch intussen verder was gegaan,
komt de worktree terug waar hij was, op een losgekoppelde HEAD (detached HEAD), en
biedt de statusbalk aan de branch uit te checken.

Als de projectmap nog niet is vertrouwd, vraagt de eerste sessie in een worktree
één keer of het project en zijn agentworktrees moeten worden vertrouwd; de worktrees die
later worden gemaakt, vragen niets.

### Worktrees opruimen

**Sessie → Worktrees → Worktrees opruimen…** (**Sessie: Worktrees
opruimen…** in het opdrachtpalet) toont elke agentworktree die Editora heeft gemaakt,
in elk project: zijn sessie (of *geen sessie*, als de sessie is verwijderd),
de staat van de sessie, de branch, wanneer hij het laatst is gewijzigd, zijn grootte op schijf, en
wat het verwijderen ervan zou kosten. De lijst vult zich terwijl elke worktree wordt gelezen; de
groottes komen als laatste. De regel onder de lijst telt ze op.

- Worktrees waarvan de sessie gearchiveerd of weg is en die niets te verliezen hebben, worden
  voor je aangevinkt.
- Een worktree die werk bevat (niet-gecommitte wijzigingen, commits die geen remote heeft), wordt
  nooit voor je aangevinkt, en zijn laatste kolom zegt wat er zou verdwijnen. Vink hem
  zelf aan en **Verwijderen** vraagt het nog één keer, met elke worktree bij naam.
- De worktree van een vastgezette of draaiende sessie, of een waarop een IDE-venster open staat, wordt
  getoond maar kan niet worden aangevinkt; wijs zijn rij aan om te lezen waarom.

**Verwijderen** neemt de aangevinkte worktrees één voor één, elk zoals archiveren
er een verwijdert: zijn staat wordt eerst in een momentopname bewaard, en een branch met eigen
commits blijft bewaard. Een regel onder de lijst zegt welke er aan de beurt is. **Annuleren**
tijdens het verwijderen stopt na de worktree die bezig is. Spatie vinkt de geselecteerde
rij aan vanaf het toetsenbord.

### De sessiekop

Een regel boven het transcript zegt waar de sessie werkt:

- **In een worktree**: het project, de basisbranch → de branch van de worktree, en
  **+N −M**, de regels toegevoegd en verwijderd tegenover de basis, niet-gecommitte wijzigingen
  inbegrepen. De getallen volgen de bewerkingen van de agent, een moment nadat die tot rust komen.
- **In de projectmap**: het project en zijn branch.

Klik op de branch om de naam ervan te kopiëren; de statusbalk zegt dat. **Reviewen** opent
de [reviewmodus](#review-mode) op de wijzigingen van de sessie. Het menu **Branch** bevat
**Committen…**, de wegen terug, **PR openen…** (en **Checks herstellen** zolang een check van
haar pull request mislukt), Overdragen, en **Worktree openen in IDE**, dat
die map in een IDE-venster opent. Bij een sessie in de projectmap bevat het
**Committen…**, Overdragen en **Project openen in IDE**. Als de sessie een pull
request heeft, staat zijn [banner](#pr) net
onder deze regel.

Na een squash of cherry-pick tellen de getallen alleen wat sindsdien veranderde: het
gesquashte werk zit al in de basis. Een opdracht die nu niet kan werken, is
grijs in de menu's en het palet, en zijn tooltip zegt waarom. Als de regel
smal is, zoals in de gesplitste weergave, blijven de branch en het menu **Branch**; de
rest maakt plaats, en **Reviewen** verhuist naar het menu.

#### Het opleverspoor

Na de staat van de sessie toont een worktreesessie hoe ver haar branch is op
weg naar gemerged: **Bezig** · **Reviewen** · **Gecommit** · **PR open** ·
**Gemerged**. De gepasseerde stappen zijn getint, de stap waar ze nu is, is ingekleurd,
de stappen die nog komen zijn grijs.

- **Bezig**: de agent werkt, of heeft nog niets gewijzigd.
- **Reviewen**: er zijn bestanden gewijzigd, en sommige zijn niet gecommit.
- **Gecommit**: elk gewijzigd bestand is op de branch gecommit.
- **PR open**: de pull request van de sessie is open.
- **Gemerged**: haar pull request is gemerged, of je hebt de branch vanuit de
  kop gemerged.

Klik op **Reviewen** of **Gecommit** om de reviewmodus te openen, op **PR open** of
**Gemerged** om het [paneel PR](#pr) te openen. Als de regel smal is, blijft alleen de
huidige stap staan. Een sessie in de projectmap heeft geen spoor.

Voordat je commit, kan er tussen **Reviewen** en **Gecommit** een oranje stap **Buiten de taak**
verschijnen, met een getal. Die toont de bestanden die de sessie
wijzigde en die niets te maken lijken te hebben met wat haar gevraagd werd, elk met de reden:

- **Risicolijst**: het pad staat in de `.github/risk-paths.txt` van het project, als
  het die heeft (met de kopjes `[group]`, globpatronen en regels met `!`).
- **CI-, build- of releaseconfiguratie**: workflows, `pom.xml`, `build.gradle`,
  `package.json`, `Makefile`, een `Dockerfile` en dergelijke.
- **Lockbestand**: `package-lock.json`, `yarn.lock`, `Cargo.lock`, `go.sum` en
  de locks van de andere pakketbeheerders.
- **Gegenereerd bestand**: geminificeerde bestanden, source maps, gegenereerde code, en
  alles onder `node_modules/` of een `dist/`, `build/` of
  `target/` op het hoogste niveau.
- **Alleen opmaak**: de wijziging is alleen witruimte, zoals inspringing,
  spaties of regeleinden.
- **Niet in het plan**: het plan van de sessie noemt een deel van de gewijzigde bestanden,
  maar dit niet.

Elk bestand heeft **Bestand ongedaan maken**, dat het terugzet zoals de basisbranch het heeft (met
**Ongedaan maken** in de statusbalk), en **Behouden**, dat het voor deze sessie verbergt.
Een bestand dat de sessie aanmaakte, kan hier niet ongedaan worden gemaakt; verwijder het als het er niet
bij hoort. De stap waarschuwt alleen: **Committen** werkt altijd.

Ernaast verschijnt een oranje stap **Achtergelaten** als
de wijzigingen van de sessie TODO-, FIXME-, XXX-, HACK- of NOTE-opmerkingen of
overgeslagen tests (`@Disabled`, `@Ignore`, `it.skip(`, `pytest.skip(`, `t.Skip(`
en dergelijke) toevoegden. Hij leest de wijzigingen van de branch uit Git, gecommit of niet, dus
hij zegt hetzelfde nadat Editora opnieuw is gestart; regels die de basisbranch al had, tellen
niet mee. Klik erop voor de lijst: een rij opent de weergave **Branch** van het paneel Diff
op die wijziging, en **De agent vragen ze af te maken of te verwijderen** zet een prompt
met de lijst in het berichtvak, zodat je hem kunt lezen en versturen. De prompt vraagt
de agent een NOTE-opmerking te laten staan die alleen iets uitlegt. Het is alleen een
waarschuwing: je kunt toch committen, en de vraag van **Committen…** noemt hetzelfde
aantal. De stap verdwijnt als er niets is achtergelaten. Een agent kan dezelfde lijst zelf
controleren met de optie `added_by_session` van de tool `todo_scan`.

#### Meer mappen

Een sessie met de Claude Code CLI kan in meer mappen werken dan haar eigen: een bibliotheek
naast de app, een documentatierepository. Voeg ze toe in **Nieuwe sessie** (**Extra
mappen → Toevoegen…**) of later met **Map toevoegen…** in het menu **Branch** of
**Sessie → Agent** (**Sessie: Map toevoegen…** in het palet); **Map
verwijderen…** haalt er een weg. Elke map wordt eerst vertrouwd, gevraagd zoals voor de
eigen map van de sessie. De agent krijgt ze als `--add-dir` als hij start: de
CLI kan er geen aannemen terwijl hij draait, dus de agent van een inactieve sessie start opnieuw bij
je volgende prompt, en een bezige na zijn beurt. De tooltip van het project in de
kop toont ze. Andere agents kunnen via ACP geen extra mappen aannemen,
dus de opdrachten zijn voor hen grijs, en zeggen dat.

#### Tools en MCP-servers

**Tools en MCP-servers…** (het menu **Branch**, **Sessie → Agent**, of
**Sessie: Tools en MCP-servers…**) opent een popover op de kop: of
de agent de eigen tools van Editora heeft, daarna elke MCP-server die de agent meldt,
met zijn staat: verbonden, verbinden, mislukt (de tooltip zegt waarom), aanmelding
nodig, of uit. Voor Claude Code heeft elke server een schakelaar **Aan**; de CLI bewaart de
schakelaar voor deze map, zodat latere sessies hier er ook mee beginnen. Andere agents
melden hun servers niet via ACP, en de popover zegt dat.

### Committen

**Committen…** (in het menu **Branch**, het menu **Sessie** en het
opdrachtpalet) commit wat de sessie heeft gewijzigd, op haar eigen branch: in haar
worktree, of in de projectmap voor een sessie die daar werkt. Het brengt
niets terug naar de basis en pusht nooit.

De vraag toont de gewijzigde bestanden, elk aangevinkt: vink er een uit om het buiten
de commit te houden. Het commitbericht wordt voor je ingevuld: de titel van de
sessie als eerste regel, daarna het begin van het laatste antwoord van de agent. Wijzig het
naar wens; eronder zegt een teller hoe lang de eerste regel is, en die wordt een
waarschuwing boven 72 tekens, waar Git en de forges hem afknippen. Als een IDE-venster
niet-opgeslagen wijzigingen heeft in bestanden in die map, zegt de vraag dat: de commit
neemt wat er op schijf staat. Als de wijzigingen van de sessie TODO-, FIXME-, XXX-, HACK-
of NOTE-opmerkingen of overgeslagen tests toevoegden, zegt de vraag hoeveel, zoals de stap
**Achtergelaten** van het opleverspoor doet (in de projectmap: die in wat je commit).
Het is alleen een waarschuwing: **Committen** werkt nog steeds.

Committen voert de hooks van de repository uit, zoals een commit in de IDE doet. Als een
pre-commit-hook mislukt, wordt er niets gecommit en toont een venster wat de hook
zei. Committen amendeert nooit een commit en slaat de hooks nooit over. Het is grijs
zolang de agent werkt, en als een bestand veranderde terwijl de vraag openstond,
wordt er niets gecommit: kijk opnieuw en voer het opnieuw uit. Daarna worden de
**+N −M** van de kop en het [paneel Diff](#diff) opnieuw gelezen. Je kunt ook committen vanuit
de [reviewmodus](#review-mode), met het bericht dat je daar schreef.

### Reviewmodus

**Reviewen** in de sessiekop (of **Sessie: Wijzigingen reviewen**, **Bekijken** in de
samenvatting van een beurt, of **Review openen** in het paneel Diff) legt de hele
review over het midden van het venster. Het zijpaneel sluit intussen; de
sessielijst blijft. Druk op **Esc**, klik op **Terug**, of voer Reviewen opnieuw uit om
terug te gaan naar het transcript, met het zijpaneel zoals het was.

![Reviewmodus: de gewijzigde bestanden links, de diff met een opmerking onder haar regel, en de samenvatting, het commitbericht en Committen, Pushen en PR openen rechts](/screenshots/docs/ade-review-mode.png "Reviewmodus op een worktreesessie.")

- **Bovenaan**, wat er vergeleken wordt: de branch, de niet-gecommitte wijzigingen, de
  nog niet behouden wijzigingen van de agent, of één beurt, zoals in het [paneel Diff](#diff). Een
  commit die vanuit het [paneel PR](#pr) is geopend, toont wat die commit wijzigde, bovenaan
  bij naam genoemd. Hij is alleen om te lezen: Behouden, Ongedaan maken, Markeren als nagekeken en opmerkingen
  worden niet aangeboden. Kies bovenaan een bereik om hem te verlaten.
- **Links**, de gewijzigde bestanden, elk met `+` (nieuw), `−` (verwijderd) of
  `●` (gewijzigd), zijn `+N −M` en een vinkje zodra het is nagekeken. Typ in het filter om
  er een te vinden; klik op een bestand om het in de diff te tonen.
- **In het midden**, de diff, met regelnummers. Behouden, Ongedaan maken, Markeren als nagekeken
  en hun toetsen zijn die van het paneel Diff. Om een opmerking bij een regel te plaatsen, dubbelklik je erop,
  of druk je op `C` (of **Opmerking** op een blok) voor de eerste gewijzigde regel van het blok;
  schrijf de opmerking en druk op **Plaatsen** (`Ctrl+Enter`, `⌘↩` op macOS). Het is
  een reviewopmerking, zoals in de IDE, en ze verschijnt onder haar regel.
- **Rechts**, wat de agent zei dat hij deed, daarna:
  - **N opmerkingen naar de agent sturen**: elke open opmerking op de bestanden van de sessie,
    als één prompt.
  - **Alles markeren als nagekeken**: elk vermeld bestand.
  - **Commitbericht**: voor je geschreven uit de titel van de sessie en het
    laatste antwoord van de agent. Bewerk het naar wens; **Opnieuw opstellen** schrijft het opnieuw.
  - **Committen…**, **Pushen…** en **PR openen…**: hetzelfde als in het menu **Branch**,
    elk met eerst een vraag. Ze zijn grijs zolang de agent werkt, en PR openen
    zodra de sessie een pull request heeft; de reden staat eronder.

### Het werk terughalen

Op een sessie in een worktree brengt het menu **Branch** (en de opdrachten **Sessie** met
dezelfde namen) het werk terug naar de basisbranch:

- **Mergen in basis…** voegt een mergecommit toe, of één **gesquashte** commit. De
  vraag biedt beide aan en kiest wat je de laatste keer voor het project koos.
- **Cherry-picken op basis…** kopieert de commits van de branch een voor een naar de basis,
  met behoud van hun auteurs.
- **Branch pushen…** pusht de branch naar zijn remote, en stelt de eerste keer zijn upstream
  in, zoals de push van de IDE doet.

Elk vraagt het eerst, en de vraag toont de commits, de bestanden die
veranderen, en waar de basisbranch is uitgecheckt: nergens, in een schone map,
of in een map met niet-gecommitte wijzigingen in andere bestanden, die blijven zoals ze
zijn. Niet-gecommitte wijzigingen in de worktree worden eerst op zijn branch gecommit;
de vraag zegt dat, en **Branch pushen…** noemt ze. Hun commitbericht is
een veld in de vraag, ingevuld met de titel van de sessie: wijzig het daar.
De commit van een squash begint met hetzelfde bericht (bij een mergecommit en
niets niet-gecommit wacht het veld tot je de squash kiest). Geen van deze draait
terwijl de beurt van de agent loopt, en als de worktree verandert terwijl de vraag
openstaat, landt er niets: kijk opnieuw en voer het opnieuw uit.

Er blijft nooit iets half gemerged achter. Als de merge of een commit een conflict zou geven, of
de map waar de basis is uitgecheckt niet-gecommitte wijzigingen in dezelfde
bestanden heeft, zegt Editora waarom en verandert het niets: merge eerst de basis in de branch
(of vraag de agent dat te doen), of commit die wijzigingen daar.

Na een merge zegt de kop **Gemerged in** de basis, en biedt de statusbalk
**Archiveren en worktree verwijderen…** aan.

### Overdragen

Een sessie kan verhuizen tussen de projectmap en een worktree, in beide richtingen, en daar
verdergaan met hetzelfde gesprek:

- **Overdragen aan worktree…**, op een sessie in de projectmap, maakt een
  worktree en neemt de niet-gecommitte wijzigingen van het project mee. De projectmap
  blijft schoon achter.
- **Overdragen aan projectmap…**, op een sessie in een worktree, brengt de
  commits en wijzigingen van de worktree terug naar de projectmap als niet-gecommitte
  wijzigingen, zodat jij ze kunt nakijken en committen. De projectmap moet schoon zijn, en
  de wijzigingen mogen er niet mee conflicteren; anders verhuist er niets en zegt de
  statusbalk waarom. De worktree blijft tot je hem verwijdert.

Een sessie verhuist alleen tussen beurten, en alleen als geen IDE-venster niet-opgeslagen bestanden heeft
in de map die ze verlaat. Een sessie met een andere agent dan de Editora-agent kan
alleen verhuizen vóór haar eerste prompt: zulke agents houden hun sessie in de map
waarin ze begonnen.

## Het invoerveld

Het promptvak onder het transcript is één afgeronde kaart. Daarin, van boven naar beneden:
wat je hebt bijgevoegd, als chips; het veld („Vraag het de agent, of typ @ voor een
bestand…”); daarna een rij chips:

- **+** opent een klein menu: **Bestanden bijvoegen…**, **Afbeelding bijvoegen…** en
  **Een bestand noemen** (dat `@` voor je typt).
- Vóór de eerste prompt: waar de sessie draait (zie
  [Waar een nieuwe sessie draait, in het invoerveld](#where-a-new-session-runs-in-the-composer)).
- De agent van de sessie. Een sessie houdt haar agent; start een nieuwe sessie voor
  een andere.
- Het model en de modus, elk een menu (zie
  [Modus en model](#mode-and-model)), en de inspanning als de agent
  niveaus aanbiedt (**Inspanning: Hoog**).

Rechts in de rij staan de contextring (zie
[Context en gebruik](#context-and-usage)) en één ronde knop:

| De knop | Wanneer | Doet |
| --- | --- | --- |
| ↑ **Versturen** | er loopt geen beurt | Verstuurt de prompt (Enter) |
| ■ **Stoppen** | er loopt een beurt en het veld is leeg | Stopt de beurt (Esc); prompts in de wachtrij wachten |
| **In wachtrij** (↑ met een stapeltje) | er loopt een beurt en je hebt iets getypt | Zet de prompt in de wachtrij (Enter); in een Claude Code-sessie die is ingesteld om tijdens de beurt te verzenden, is het **Versturen** en verzendt hij in de beurt |

Wijs het veld aan voor zijn toetsen:

| Toets | Doet |
| --- | --- |
| Enter | De prompt versturen (**Versturen**); terwijl een beurt loopt, in de wachtrij zetten (of, in een Claude Code-sessie, in de beurt verzenden: zie [De wachtrij](#the-queue)) |
| Shift+Enter | Een nieuwe regel |
| Esc | De lopende beurt stoppen (**Stoppen**); prompts in de wachtrij wachten |
| `@` | Een bestand, een symbool of de Git-wijzigingen noemen |
| `/` | De eigen opdrachten van Editora, daarna die van de agent |
| ↑ / ↓ | Je eerdere prompts in deze sessie (in een leeg veld) |

`Ctrl+Shift+J` (**Sessie → Naar de prompt**) zet de focus in het invoerveld vanaf
elke plek in het venster. Als de sessie in een IDE-venster draait, zegt het invoerveld
dat, en wat je verstuurt, gaat naar de agent van dat venster.

Het promptvak groeit mee met wat je schrijft, tot ongeveer 40 % van de kolom; een
langere prompt scrolt erbinnen.

Als de rij chips kort is, bijvoorbeeld met een zijpaneel open of in een
kant van de gesplitste weergave, wordt de chip van de agent verborgen; de rij van de sessie in de zijbalk
noemt haar agent nog steeds. **+**, de chips voor model en modus en de ronde knop
blijven heel.

### Vermeldingen, bijlagen en opdrachten

Zoals in het agentpaneel van de IDE:

- Typ `@` om een van de bestanden of symbolen van de sessiemap te noemen, of haar
  Git-wijzigingen; de agent krijgt wat je noemt bij de prompt. De eerste `@` in een
  map leest die in, dus een grote map duurt even; intussen zegt de lijst
  **Bestanden in de map zoeken…**. Een sessie zonder map heeft niets om te
  noemen: de lijst zegt dat, en je voegt in plaats daarvan bestanden bij.
- Kies **+ → Bestanden bijvoegen…** of **+ → Afbeelding bijvoegen…**, plak bestanden of een
  afbeelding (een schermafbeelding), of sleep bestanden of een afbeelding uit een webbrowser op het
  veld om ze bij te voegen. Een afbeelding verschijnt als miniatuur boven het veld (klik erop
  om hem helemaal te zien), elk ander bestand als chip; × of Backspace in een leeg veld haalt
  de laatste weg. De prompt in het transcript zegt wat erbij zat, en toont een
  bijgevoegde afbeelding als miniatuur.
- Typ `/` voor eerst de eigen opdrachten van Editora: `/new` (een nieuwe sessie), `/side`
  (een nevensessie vanuit deze), `/model`, `/mode`, `/review` en `/undo`
  (de wijzigingen van de laatste beurt), `/rewind` (naar een eerdere prompt) en `/copy` (het
  laatste antwoord). De eigen opdrachten van de agent volgen (bijvoorbeeld `/compact` van
  Claude Code). Tot de agent is gestart en ze heeft aangeboden, zegt de laatste rij van de lijst
  dat.
- ↑ in een leeg veld haalt je eerdere prompts in deze sessie terug.

### De wachtrij

Typ terwijl de agent werkt en de ronde knop wordt **In wachtrij**: druk erop
of op Enter en de prompt wacht in een wachtrij boven de kaart, één compacte rij per prompt
(de prompt ingekort tot één regel; wijs hem aan voor het geheel). Hij gaat als de beurt
eindigt, één tegelijk, op volgorde. Elke prompt in de wachtrij heeft
**Nu verzenden** (de beurt stoppen en deze eerst versturen), **Bewerken** (terug in het
veld) en **Verwijderen**.

**Tijdens de beurt verzenden.** In een Claude Code-sessie heeft een prompt in de wachtrij ook
**Tijdens de beurt verzenden** zolang er een beurt loopt. De prompt gaat meteen naar de agent,
zonder hem te stoppen: de agent neemt hem op bij zijn volgende stap (na de tool die hij
bijvoorbeeld uitvoert) en de beurt gaat ermee verder. Het transcript toont hem als je
prompt, gemarkeerd als **Tijdens de beurt verzonden**, en het antwoord van de agent volgt erop. Wat
je hebt bijgevoegd of genoemd, gaat mee, zoals bij elke prompt. Als de beurt eindigt
voordat de agent hem opneemt, gaat de prompt terug naar het begin van de wachtrij en wordt hij
als de volgende beurt verstuurd. Een prompt die tijdens een beurt is verzonden, hoort bij die beurt: spoel
terug naar de eigen prompt van de beurt om hem terug te nemen. Vanaf het toetsenbord doet **Sessie: Eerste
prompt uit de wachtrij tijdens de beurt verzenden** in het opdrachtpalet hetzelfde voor de
eerste prompt in de wachtrij.

Om Enter dit te laten doen voor elke prompt die je verstuurt terwijl een beurt loopt, zet je
**Instellingen → AI-agent → ADE-sessies → Terwijl een beurt loopt, Enter** op **Verzendt hem tijdens de
beurt** (de standaard is **Zet de prompt in de wachtrij**). Andere agents kunnen
geen prompt tijdens een beurt aannemen: hun prompts in de wachtrij hebben geen **Tijdens de beurt verzenden**,
de tooltip van **Nu verzenden** zegt waarom, en Enter zet altijd in de wachtrij.

**Stoppen** (de ronde knop met het veld leeg, of Esc) pauzeert de wachtrij: de beurt eindigt, de prompts in de wachtrij blijven,
en **Wachtrij gepauzeerd** verschijnt erboven; er wordt niets verstuurd. Een beurt die mislukt, pauzeert
de wachtrij ook, omdat wat je in de wachtrij zette erop kan steunen. Om verder te gaan, druk je op **Nu
verzenden** bij een prompt, wat die verstuurt en daarna de rest, of verstuur je een nieuwe prompt vanuit
het veld, die als eerste gaat, waarna de wachtrij volgt. **Bewerken** en **Verwijderen** werken
terwijl de wachtrij gepauzeerd is.

Als de agent gestopt is, wacht de wachtrij op jou: **Nu verzenden** zet de prompt
terug in het veld en start de agent opnieuw, en Enter verstuurt hem.

De wachtrij wordt bij de sessie bewaard. Sluit de ADE (of Editora) met prompts
in de wachtrij en ze zijn terug als je de sessie weer opent, gepauzeerd onder
**Wachtrij gepauzeerd**: na een herstart gaat er niets vanzelf. De prompts die je verstuurde,
worden ook bewaard, dus **Omhoog** in een leeg veld haalt ze nog steeds terug.

### Comprimeren en Beslissingen

Als de context van de agent volloopt, *comprimeert* de agent hem: hij vat het
gesprek tot nu toe samen en gaat verder vanuit de samenvatting. Het transcript toont waar
dat gebeurde met een scheidingslijn: **Context gecomprimeerd** (of **Context gecomprimeerd
met /compact** als je erom vroeg), met hoeveel tokens de context ervoor bevatte
en wanneer. Claude Code en de Editora-agent melden het allebei.

Een samenvatting kan verliezen wat je hebt besloten. Daarom houdt de sessie een eigen korte
lijst **Beslissingen** bij:

- de antwoorden die je op de vragen van de agent gaf,
- de plannen die je goedkeurde of terugstuurde,
- de tools die je voorgoed toestond (**Altijd toestaan**) of weigerde,
- en elk van je eigen berichten dat je vastzet: houd de aanwijzer boven een prompt van jou en druk op
  de vastzetknop in de rij eronder (of klik er met rechts op en kies
  **Vastzetten in Beslissingen**).

Na een compressie neemt de volgende prompt die je verstuurt de lijst één keer mee naar de agent,
vóór je woorden, en een regel onder je prompt zegt dat. De prompt
daarna gaat alleen. De lijst houdt haar nieuwste beslissingen binnen 2.000
tekens; een lang bericht wordt bij het vastzetten ingekort. Ze wordt bij de sessie bewaard,
dus ze overleeft ook het sluiten van de ADE.

Het paneel [Plan](#plan) toont de lijst onder het plan, met wat elke beslissing
was; **×** haalt er een uit.

### Context en gebruik

Naast de ronde knop vult een kleine ring zich naarmate de sessie het contextvenster van de agent
gebruikt, oranje vanaf 80 % en rood vanaf 95 %; zijn tooltip heeft het aandeel,
de tokens en wat de sessie kostte, als de agent dat zegt.

Klik op de ring, of voer **Sessie: Contextgebruik tonen** (Sessie → Agent) uit, om
te zien wat het venster vult. Met Claude Code krijg je een balk en een rij per deel,
zoals zijn opdracht `/context` ze opsomt: de systeemprompt, de systeemhulpmiddelen, de
MCP-hulpmiddelen, de geheugenbestanden, de skills, de berichten, de buffer die vrij wordt gehouden voor compacteren
en de vrije ruimte, elk met zijn tokens en zijn aandeel. Een nieuwe sessie toont
ze vóór je eerste prompt, en ze worden na elke beurt opnieuw gelezen. Andere
agents melden alleen het totaal. Druk op Esc of klik ergens anders om het te sluiten.

### Claude-gebruikslimieten

Met Claude Code toont de voet van de zijbalk hoeveel van je Claude-plan
is gebruikt, zoals Claude Code Desktop doet: de **limiet van 5 uur** (*5 u*) en de
**weeklimiet** (*Week*), elk als aandeel. Dit zijn de limieten van Claude, niet de
sessies van de ADE. Klik erop, of druk er Enter op, voor een rij per limiet met zijn
balk en wanneer hij reset, het tijdstip waarop de cijfers zijn gelezen, en of extra
gebruik aan staat.

Boven een waarschuwingsdrempel worden de cijfers oranje en zegt, in een Claude Code-sessie,
een regel boven het invoerveld hoeveel van welke limiet is gebruikt en wanneer hij
reset („Claude-plan: 91% van de weeklimiet gebruikt”); bij de limiet worden ze
rood en zegt de regel dat de limiet is bereikt („Claude-plan: limiet van 5 uur
bereikt”). Sessies van andere agents tonen zo'n regel niet: de limieten zijn die van Claude.

De cijfers komen mee met de eigen antwoorden van Claude Code, dus Editora vraagt je
account er niets extra voor. Ze verschijnen zodra een Claude Code-sessie of AI-actie
heeft geantwoord sinds Editora is gestart, en andere agents voegen er niets aan toe.

### Modus en model

In de rij chips van het invoerveld tonen twee chips het **model** en de **modus** van de sessie. De modus
zegt hoe ver de agent mag gaan zonder te vragen: voor Claude Code vraagt **Vragen** het
voor elke wijziging en opdracht, wijzigt **Bewerken** bestanden zonder te vragen,
kijkt en plant **Plan** alleen, en beslist **Auto** zelf over elke toestemming.
Andere agents tonen hun eigen modi en modellen. Klik op een chip, of ga er met Tab naartoe en
druk op Space, om een andere te kiezen; de chip volgt als de agent uit zichzelf
wisselt (bijvoorbeeld nadat je een plan hebt goedgekeurd).

- **Modus kiezen** (`Ctrl+Alt+.`, `⌥⌘.` op een Mac) en **Model kiezen** openen dezelfde
  keuzes in een kiezer; **Volgende modus** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) gaat naar
  de volgende modus, zoals Shift+Tab in Claude Code doet. Ze staan in **Sessie →
  Agent**. Shift+Tab zelf zet de focus nog steeds terug.
- Een modus die goedkeuringsvragen overslaat (Auto, bypass) is oranje met ⚠: de
  agent handelt zonder het je te vragen.
- Als de agent een redeneerniveau aanbiedt, kiest een derde chip, **inspanning** (er staat
  bijvoorbeeld **Inspanning: Hoog**), het.
  Voor Claude Code toont hij de niveaus die het model van de sessie ondersteunt (**Laag**,
  **Gemiddeld**, **Hoog**, **Zeer hoog**, **Maximaal**), na **Standaard**, het eigen niveau
  van Claude Code voor het model. Een keuze geldt vanaf het volgende verzoek van de agent,
  en de sessie houdt haar: als je de sessie opnieuw opent, begint Claude Code op
  hetzelfde niveau.
- Een modus of model dat de agent gebruikt maar niet toont, verschijnt als dat van de agent zelf.
- Elke sessie houdt een eigen modus en model, aan beide kanten van de gesplitste weergave,
  en nadat je Editora afsluit en opnieuw start.
- Een sessie waarvan de agent rust ([inactief](#idle-sessions)), biedt nog steeds aan wat
  haar agent het laatst aanbood; je keuze geldt als de agent terugkomt, voordat
  je volgende prompt hem bereikt.
- Als er niets te kiezen is (de agent biedt geen modi aan, of hij heeft nog niet gedraaid
  en Editora weet niets van hem), is de chip grijs en zegt zijn tooltip
  waarom.

In het transcript scrollen Page Up en Page Down, en gaan `Ctrl+Home` en
`Ctrl+End` (`⌘` op een Mac) naar het begin en het einde. Naar boven scrollen zorgt dat het
transcript nieuwe tekst niet meer volgt; teruggaan naar het einde, of een prompt versturen,
zet het volgen weer aan. Terwijl je verder naar boven leest en er meer binnenkomt, verschijnt **↓ Nieuwste**
rechtsonder; het wordt oranje, **↓ Wacht op jou**, als een
toestemming of een plan op je wacht, en de weergave blijft waar je leest.
Klik erop, of druk er Enter op, om naar het einde te gaan. Een heel lange sessie houdt haar
nieuwste beurten in beeld; haar eerste regel zegt dan dat de eerdere niet worden getoond,
en **Sessies doorzoeken** vindt ze in het log.

#### Beurten

Elke beurt van een sessie leest als vier delen, in een kolom ongeveer zo breed als een
pagina:

1. **Je prompt**, als ballon rechts.
2. **Wat de agent deed**, als één regel. Terwijl de beurt loopt, zegt de regel onder
   het transcript wat de agent nu doet, hoe lang de beurt al loopt
   en hoeveel stappen hij nam (*Editing README.md · 0:07 · 3 stappen*), of
   *Wacht op jou* zolang een toestemming of een plan op je antwoord wacht. Zodra
   de beurt eindigt, zegt de regel wat hij deed, bijvoorbeeld *41 s gewerkt · 3 bestanden
   gelezen · `mvn test` uitgevoerd · 1 bestand bewerkt*. Klik op de regel, of ga er met Tab naartoe en
   druk op Enter of Spatie, om de toolaanroepen, gedachten en subagents van de agent
   eronder te zien; doe het nog eens om ze in te klappen.
3. **Het antwoord van de agent.**
4. **Een voettekst**: een chip voor elk bestand dat de beurt wijzigde, met de regels toegevoegd
   en verwijderd, daarna **Bekijken**, **Ongedaan maken**, of de wijziging werd gecontroleerd (zie
   [Gecontroleerd of niet geverifieerd](#checked-or-not-verified)), hoe lang de beurt
   duurde, en een kopieerknop voor het antwoord. Klik op een chip om de wijziging van dat bestand
   in deze beurt te zien in het paneel [Diff](#diff).

Als een van de stappen van de agent mislukte, toont de regel ✗ en zegt hij dat, en de
stappen blijven open bij de mislukte. Om de stappen van elke beurt open te zien, terwijl
ze loopt en daarna, zet je **Werk van de agent altijd uitklappen** aan in **Instellingen →
AI-agent → ADE-sessies**. **Transcriptweergave Elke stap** toont ze ook allemaal
open.

Een lange prompt (meer dan 15 regels of 2.000 tekens) toont zijn eerste regels, met
**De hele prompt tonen** eronder, en **Prompt invouwen** vouwt hem weer in.

Een bestandslink in het transcript (in de kaart van een tool of in een antwoord) toont dat bestand
in het paneel [Diff](#diff) als de agent het wijzigde en je het nog niet hebt
nagekeken; elk ander bestand opent in een IDE-venster. Shift+klik, of Shift+Enter,
opent het altijd in een IDE-venster. Een beurt die veel bestanden wijzigde, toont de
eerste acht chips in haar voettekst, daarna **+N meer**, dat de rest toont.

Code in het transcript staat in de syntaxkleuren van je editorthema: de regels die een
Write- of Edit-kaart toont (in de taal van het bestand, verwijderde regels ook, elk nog
gemarkeerd met `+` of `-`), een codeblok in een antwoord (op zijn taallabel; een blok zonder
label alleen als het duidelijk JSON, XML of HTML is), en de uitvoer van een tool als die
JSON, XML of HTML is. Al het andere blijft zonder kleur, en een heel lang blok ook
tot het compleet is.

Wijs een prompt of een antwoord aan (of ga er met Tab naartoe) om de rij eronder te tonen: wanneer het
is verzonden (wijs de tijd aan voor de volledige datum), **Kopiëren**, en bij een prompt
**Naar het invoerveld kopiëren** (zet de tekst ervan in het invoerveld, na wat je hebt
geschreven) en **↶** (zie [Terugspoelen naar een prompt](#rewinding-to-a-prompt)). Een
sessie die opnieuw is geopend, houdt haar tijden; een sessie die haar agent opnieuw afspeelde, toont ze
voor de prompts die hij kan koppelen.

Terwijl een beurt loopt, staat de huidige takenlijst van de agent vastgezet boven het transcript
(*Taken · 2 van 4*), en hij vouwt samen tot één regel als de beurt eindigt.

Als de agent een plan heeft dat je moet goedkeuren, toont het transcript het op één
**plankaart**: het plan zelf (de eerste 20 regels, afgebroken waar een alinea, een
lijstitem of een codeblok eindigt, met **Het hele plan tonen** voor een langer plan
en **Plan invouwen** om het weer in te vouwen), daarna **Uitvoeren**, **Alleen goedkeuren**, **Afwijzen**
en **Plan openen**. Een agent die in zijn eigen woorden vraagt, zoals Claude Code doet,
heeft die antwoorden onder **Meer**. Een plan dat in de planmodus is geschreven, is het antwoord
net boven de kaart. Zodra je antwoordt, verdwijnen de knoppen en zegt de kaart wat er
van het plan is geworden (*de agent voert het uit*, *je volgende prompt start het
werk*, *Plan afgewezen*); het plan blijft daar om opnieuw te lezen. Het plan wacht tot je
het beantwoordt, ook terwijl je naar een andere sessie kijkt, en de agent wordt
intussen niet gestopt. Een andere modus kiezen in het invoerveld telt ook als antwoord. Elke beurt die bestanden wijzigde, eindigt met een samenvatting: **Alles
houden** markeert elk bestand als nagekeken, **Bekijken** opent het paneel [Diff](#diff) op
die beurt, **Ongedaan maken** zet de bestanden van de beurt terug (na een vraag, die latere
beurten noemt die dezelfde bestanden wijzigden: een geopend bestand krijgt één bewerking die je ongedaan kunt maken, een
gesloten bestand wordt naar schijf geschreven nadat eerst een kopie in de lokale geschiedenis is bewaard), en
**Alles opslaan** slaat de bestanden op die een IDE-venster
open heeft met niet-opgeslagen wijzigingen.

#### Gecontroleerd of niet geverifieerd

Een beurt die code wijzigde, zegt in haar voettekst of de agent de
wijziging na zijn laatste bewerking heeft gecontroleerd:

- **✓ Gecontroleerd**: een build, test, diagnostiek of browsercontrole liep na de
  laatste bewerking en slaagde.
- **✗ Controles mislukt**: de laatste zulke controle is mislukt.
- **○ Niet geverifieerd**: de code is gewijzigd en er liep daarna geen controle.

Een beurt die niets wijzigde, of alleen documentatie (Markdown, tekst, een README),
toont geen chip. Editora leest de eigen toolaanroepen van de beurt: opdrachten zoals
`mvn test`, `npm test`, `pytest`, `go test`, `cargo test`, `gradle test` of
`make test`, en de tools **test_results**, **get_diagnostics** en de browsertools van
Editora. Wijs de chip aan om te zien op welke controle hij steunt.

Als het antwoord van de agent zegt dat het werk klaar is (*tests slagen*, *opgelost*, *klaar*)
maar de chip **Controles mislukt** of **Niet geverifieerd** zegt, krijgt de chip de
accentkleur en biedt de terugblik **De agent vragen te verifiëren** aan. Dat zet een
bericht in het invoerveld dat de agent vraagt zijn controles uit te voeren, of te kijken naar de
controle die mislukte. Er wordt niets verstuurd tot jij het verstuurt, en er wacht niets op:
de chip vertelt het je alleen. De opdracht **Sessie: De agent vragen te verifiëren** in
het opdrachtpalet doet hetzelfde.

### Terugspoelen naar een prompt

Wijs een van je prompts in het transcript aan en druk op de knop **↶** in
de rij eronder, of klik er met rechts op en kies **Terugspoelen tot hier…**, om ongedaan te maken wat de agent vanaf
die prompt deed. Druk vanaf het toetsenbord op de Menu-toets of Shift+F10 in het
transcript: dat opent dat menu voor de nieuwste prompt op het scherm, of voor de kaart
waar je met `Alt+↑` en `Alt+↓` naartoe ging. **Sessie → Plan en beurt → Terugspoelen…** doet hetzelfde voor elke
prompt: het toont de prompts die je nog kunt terugspoelen, nieuwste eerst, zodat je
er een kiest.

- De bestanden die de beurt van die prompt en elke latere beurt wijzigden, gaan terug naar hoe
  ze waren voor die beurt. Bestanden die de agent niet wijzigde, worden niet aangeraakt.
- Eerst toont een vraag elk bestand, genoemd vanuit de map van de sessie, en wat
  ermee gebeurt. Er verandert niets tot je **Terugspoelen en bewerken** kiest.
- Een bestand dat je bewerkte nadat de agent het achterliet, gaat terug naar zijn kopie in de lokale geschiedenis
  van voor die beurt, en de vraag zegt dat je bewerkingen sindsdien worden
  vervangen. Een bestand dat de agent maakte, blijft staan zodat jij het kunt verwijderen.
- Een geopend bestand wordt teruggezet als één bewerking die je ongedaan kunt maken. Een gesloten bestand krijgt
  eerst een kopie in de lokale geschiedenis.
- In een Git-repository maakt Editora ook een snapshot van de bestanden van de sessie als
  elke beurt begint. Een bestand dat de agent wijzigde zonder dat Editora het zag (met een
  shellopdracht zoals `sed -i` of `npm install`, of een agent die zelf bestanden
  schrijft), gaat terug naar die snapshot, en een bestand dat hij in die beurten maakte, wordt
  verwijderd. Genegeerde bestanden (die in `.gitignore`) zitten niet in de snapshots en
  blijven zoals ze zijn. De snapshots raken nooit je branch, je gestagede
  wijzigingen of je stash aan, en ze worden verwijderd als je de sessie archiveert of
  verwijdert.
- De teruggespoelde prompts worden gemarkeerd met **↶ Teruggespoeld**, en de eerste gaat terug
  in het invoerveld, zodat je hem kunt bewerken en opnieuw versturen.
- Als sommige bestanden niet konden worden teruggezet (een waarin je intussen typte), zegt het
  transcript welke, en worden de prompts niet gemarkeerd: voer **Terugspoelen tot
  hier…** opnieuw uit voor de rest.

**In een Claude Code-sessie** biedt de vraag twee antwoorden:

- **Bestanden en gesprek** (de standaard) zet de bestanden terug en neemt ook de
  agent terug: hij vergeet die beurten, alsof ze niet hadden gelopen. Het
  transcript zegt **Het gesprek van de agent is ook teruggespoeld**. Een sessie waarvan
  de agent werd losgelaten terwijl ze inactief was, wordt teruggespoeld bij het hervatten.
- **Alleen bestanden** zet de bestanden terug en laat de agent de beurten onthouden,
  zoals bij andere agents.

**Bij andere agents** (en bij **Alleen bestanden**) vergeet de agent die
beurten niet: die agents kunnen ze op geen enkele manier terugnemen. Je volgende prompt vertelt hem
welke bestanden zijn teruggezet, en die notitie verschijnt onder de prompt. Terwijl een beurt loopt, is **↶** grijs en zegt zijn tooltip waarom: stop
eerst de beurt, of laat hem eindigen. Een prompt die liep voordat de sessie in
dit venster werd geopend (een prompt die haar log of haar agent opnieuw toont), heeft geen **↶**: Editora weet
niet wat hij wijzigde.

### Een prompt bewerken en opnieuw uitvoeren

**Bewerken en opnieuw uitvoeren…** in de rij van een prompt (of in zijn rechtsklikmenu) doet een terugspoeling
en een nieuwe prompt in één stap. De kaart van de prompt wordt een editor met
zijn tekst. Wijzig die en druk op **Enter** (**Shift+Enter** begint een nieuwe regel,
**Esc** zet de kaart terug). Er wordt niets teruggespoeld tot je op Enter drukt.

- De bestanden gaan terug zoals **Terugspoelen tot hier…** ze terugzet. Als er een bestand
  zou veranderen, wordt eerst dezelfde lijst met bestanden getoond; als er geen zou veranderen, wordt er
  niets gevraagd.
- In een Claude Code-sessie gaat het gesprek van de agent ook terug: er valt niets
  te kiezen, want een prompt opnieuw uitvoeren betekent dat zijn beurt nooit heeft plaatsgevonden. Bij
  andere agents neemt de bewerkte prompt de notitie mee die zegt wat er is
  teruggezet, en de regel onder de editor zegt dat.
- Als de bestanden niet terug kunnen, of je nee antwoordt, wacht je bewerkte tekst in
  het invoerveld, onverstuurd.

### Een sessie afsplitsen vanaf een beurt

**Vanaf hier afsplitsen** in de rij van een prompt (of **Vanaf hier afsplitsen** in zijn rechtsklikmenu)
start een nieuwe sessie zoals deze was toen die beurt eindigde. Het wordt aangeboden
zodra de beurt is geëindigd.

- In een Git-repository krijgt de nieuwe sessie een eigen worktree, afgesplitst van de
  branch waarop deze sessie werkt. Haar bestanden worden gemaakt zoals ze waren aan het einde van
  die beurt (uit de snapshot van de beurt), getoond als niet-gecommitte wijzigingen. Wijzigingen
  die sindsdien zijn gemaakt, hier of door latere beurten, zitten niet in de afsplitsing. Zonder snapshot van
  die beurt heeft de worktree de laatste commit van zijn branch, en het transcript zegt
  dat. Buiten een Git-repository werkt de afsplitsing in dezelfde map.
- In een Claude Code-sessie begint de agent van de nieuwe sessie met het gesprek van deze sessie
  tot het einde van die beurt, als zijn eigen. Andere agents kunnen geen
  gesprek kopiëren: de eerdere prompts en antwoorden (hun laatste 6.000
  tekens) gaan als notitie mee met je eerste prompt, en het transcript zegt dat.
- De afsplitsing wacht op je eerste prompt, met dezelfde agent, hetzelfde model en dezelfde modus.

### De knoppen van de terugblik

Als een beurt eindigt, sluit haar voettekst het transcript af. Boven de voettekst van de laatste
beurt zegt een terugblik wat de voettekst niet zegt: dat de beurt mislukte, hoeveel van
haar taken klaar zijn, en hoe je haar plan beantwoordde. De volgende prompt haalt de
terugblik weg; elke beurt houdt haar voettekst.

Elke knop op de plankaart en de voettekst is ook een opdracht in het
opdrachtpalet en het menu **Sessie**: **Plan uitvoeren**, **Plan alleen
goedkeuren**, **Plan afwijzen…**, **Plan openen**, **Laatste beurt
bekijken**, **Laatste beurt ongedaan maken…** en **Mislukte beurt opnieuw proberen**. Het palet
heeft ook **Actie 1 van de terugblik uitvoeren** en **Actie 2 van de terugblik uitvoeren**, de eerste
en tweede knop van de terugblik (**Bekijken** en **Ongedaan maken** van de laatste beurt als de agent
er zelf geen aanbiedt). **Plan
uitvoeren** (`Ctrl+Alt+Shift+I`) en **Plan afwijzen…** (`Ctrl+Alt+Shift+X`) hebben
toetsen; de andere hebben geen eigen toetsen, en je kunt ze er een paar geven in je
[sneltoetsenschema](/docs/keymaps). Zolang een
kaart niet wordt getoond, zijn haar opdrachten grijs en zeggen ze waarom.

Een agent kan in plaats daarvan een vraag en tot twee eigen knoppen aanbieden. Dat
doet hij door zijn antwoord te eindigen met een opmerking die het transcript niet toont:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Wijs een knop aan om te zien wat hij verstuurt of opent. Een knop **reply** waarvan
de tekst zijn label is, verstuurt die als je volgende prompt. Een knop waarvan de tekst meer zegt dan
zijn label, zet de tekst in plaats daarvan in het invoerveld, zodat je hem kunt lezen en op
Enter drukt. Een knop **command** toont een van de zijpanelen: Diff
(`tool.adeDiff`), PR (`tool.adePr`), Uitvoeren (`tool.adeRunTest`), Plan, Terminal,
Bestanden of Problemen. Of hij opent een van deze, precies zoals de menuopdracht ervan doet:

| Opdracht | Knop | Wat hij opent |
| --- | --- | --- |
| `ade.commit` | Committen… | De vraag [Committen](#committing) |
| `ade.openPr` | PR openen… | De vraag [PR openen](#pr) |
| `ade.session.merge` | Mergen in basis… | De vraag [Mergen in basis](#taking-the-work-back) |
| `ade.pr.fixChecks` | Checks herstellen | Een prompt over de mislukte checks, in het invoerveld, niet verstuurd |
| `ade.archiveSession` | Sessie archiveren | Archiveren, met Ongedaan maken in de statusbalk |
| `ade.newSideSession` | Nieuwe nevensessie… | De dialoog [Nieuwe nevensessie](#side-sessions) |

Elk van deze vraagt het je voordat er iets verandert, en de knop toont
de eigen naam die Editora ervoor heeft, hoe de agent hem ook noemde. Een knop die nu niet kan
werken (de agent is nog bezig, de sessie heeft geen pull request of geen
worktree), is grijs, en hem aanwijzen zegt waarom. Een agent die
een fix afrondde, kan bijvoorbeeld eindigen met:

```text
<!-- editora:ask {"question": "Commit the fix?", "buttons": [
  {"label": "Commit", "command": "ade.commit"},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Het vak toont elke andere opdracht als gewone tekst en voert hem nooit uit: Pushen,
Cherry-picken en Verwijderen zijn nooit knoppen. Agents in de ADE die de tools van
Editora gebruiken, krijgen te horen over deze knoppen. Vraag andere agents erom
in de `AGENTS.md` of `CLAUDE.md` van het project.

## Subagents

Sommige agents geven delen van een taak aan subagents (de tool `Agent` van Claude Code,
bijvoorbeeld), één of meerdere tegelijk, soms op de achtergrond. Elke subagent is een
kaart in het transcript op de plek waar de agent hem startte, ingeklapt:

- De kop zegt **Agent**, de naam van de subagent en wat hij doet (weggelaten als
  de naam daar al mee begint), hoeveel stappen hij nam en hoe lang hij
  werkte. De tijd die hij op je antwoord wachtte, telt niet mee.
- Terwijl hij loopt, toont de regel onder de kop zijn laatste stap, en **Stoppen**
  stopt alleen die subagent (als de agent je dat laat doen); een schermlezer hoort
  *Subagent stoppen* en zijn naam.
- Zodra hij eindigt, toont de regel het begin van zijn verslag, het antwoord dat de agent
  terugkreeg.

Klik op de kop, of druk er **Enter** of **Spatie** op, om de kaart te openen;
**Right** opent haar en **Left** klapt haar in. Open toont ze de eigen
stappen van de subagent eronder, ingesprongen, en één ingeklapte rij **Berichten** met wat hij schreef,
getoond als opgemaakte tekst. Zodra hij eindigt, sluit de open kaart af met zijn **Verslag**,
lange ingeklapt, en **Kopiëren** op de kaart kopieert het verslag.
Ga in het transcript met het toetsenbord naar een kaart met `Alt+↑` en `Alt+↓`, en
gebruik dan dezelfde toetsen. De stappen van een subagent verschijnen nooit als die van de agent zelf.

Het agentpaneel van het IDE-venster toont dezelfde kaart, alleen ingeklapt, met **Stappen
in de ADE tonen**, dat de ADE opent.

## Goedkeuringen

Als de agent een opdracht wil uitvoeren, een bestand wil wijzigen of een tool wil gebruiken die
toestemming nodig heeft, toont de sessie **!** en komt het verzoek boven het
invoerveld te staan, in oranje, tot je antwoordt: *`mvn test` toestaan?*, met **Eenmaal toestaan**,
**Toestaan…** en **Weigeren**. Als een van de subagents van de agent het vraagt (de tool
`Agent` van Claude Code, bijvoorbeeld), noemt de regel eronder de subagent:
*Subagent ‘Tests controleren’*. Als er meerdere wachten, toont het vak het oudste
en zegt het *1 van 3 wachtend*; ↑ en ↓ (of de kleine pijlen van het vak) lopen ertussen.
Kies hoe lang het antwoord geldt:

- **Eenmaal toestaan** (of Enter in het lege invoerveld): alleen dit verzoek.
- **Toestaan… → Toestaan voor deze sessie**: tot de agent van deze sessie stopt (haar agent
  sluit af, je archiveert de sessie, of je sluit het venster). Andere sessies vragen het nog steeds.
- **Toestaan… → Altijd toestaan in dit project**: voor elke sessie in dit project, in de ADE
  en in IDE-vensters.

Voor een opdracht geldt een onthouden antwoord voor het programma en zijn subopdracht
(`git status` toestaan staat `git push` niet toe); het menu **Toestaan…** zegt
waarvoor het geldt. **Weigeren**, of Esc op het vak, weigert dit één keer. Om te weigeren
met een reden, typ je die in het invoerveld terwijl het verzoek erboven staat en druk je op
Enter: het verzoek wordt geweigerd en wat je schreef, gaat naar de agent als je volgende
prompt. Waar het verzoek werd gesteld, houdt het transcript één regel die zegt
wat er werd gevraagd, hoe je antwoordde en wanneer (*✓ `mvn test` eenmaal toegestaan ·
14:02*). De regels zijn dezelfde als in de IDE, waarvan het paneel AI-agent het
verzoek als kaart toont: zie de pagina [AI-agent](/docs/ai#ai-agent).

**Agent: Toestaan** (`Ctrl+Alt+Y`), **Agent: Toestaan voor deze sessie**
(`Ctrl+Alt+Shift+Y`) en **Agent: Weigeren** (`Ctrl+Alt+X`) beantwoorden het oudste
wachtende verzoek van de geopende sessie, in de ADE en in een IDE-venster. Een verzoek
dat in het ene venster is beantwoord, verschijnt als beantwoord in het andere.

Om een antwoord „Altijd” terug te nemen, open je **Instellingen → AI-agent → Altijd toegestane
verzoeken** (vanuit een IDE-venster) en kies je **Verwijderen**; de agent vraagt het dan opnieuw.

### Acties naar buiten

Sommige opdrachten reiken verder dan je computer: een branch pushen, een pull request openen of
mergen, een release maken, een pakket publiceren, deployen, e-mail
versturen. In de ADE vragen die altijd eerst, **in elke modus, ook Auto**,
en zelfs als een eerder antwoord de opdracht zou hebben toegestaan. Het verzoek
staat zoals gewoonlijk boven het invoerveld, met een regel eronder die zegt wat voor actie het is:
*↗ Actie naar buiten: pushes naar andere branches*. Het menu **Toestaan…** biedt
**Pushes naar andere branches in dit project altijd toestaan** (of de klasse waarin de
opdracht valt) aan in plaats van „voor deze sessie”; **Instellingen → AI-agent →
Altijd toegestane verzoeken** toont het, en **Verwijderen** neemt het terug.

De eigen branch van de sessie pushen (die van haar worktree, zoals bij
`git push -u origin HEAD`) vraagt niets. Een push naar een andere branch wel, en ook
`git push origin HEAD:main`, een geforceerde push, een tag, of elke push vanuit een sessie
die in de projectmap werkt in plaats van in haar eigen worktree.

Editora leest elke opdrachtregel, aaneengeschakelde opdrachten inbegrepen, maar niet wat een
script of alias uitvoert. Claude Code, de Editora-agent en agents die vragen
voordat ze hun opdrachten uitvoeren, worden bij de kaart tegengehouden. Een agent die zijn opdrachten
uitvoert zonder te vragen, wordt niet gestopt: de beurt toont in plaats daarvan een regel, *↗ Actie
naar buiten uitgevoerd zonder te vragen (pull requests, issues en releases): gh release
create v1.0.0*.

### Vragen van de agent

Claude Code vraagt je soms te kiezen voordat hij verdergaat: welke aanpak hij
moet nemen, welke bestanden hij moet behandelen. Zijn vragen komen boven het invoerveld te staan (in het
paneel AI-agent van de IDE zijn ze een kaart), en de sessie wacht op je, net als bij
een toestemming: **!** in de zijbalk, **Wacht op je**, een melding, **Naar de volgende
die op je wacht** en **↓ Wacht op jou** tellen haar allemaal mee.

De kaart bevat één tot vier vragen, elk onder een korte kop. Kies één
antwoord, of zoveel als je wilt waar de kaart **Kies er zoveel als u wilt.** zegt; of
kies **Anders** en typ je eigen antwoord. Als de agent een voorbeeld meestuurde met zijn
opties, verschijnt het voorbeeld van de optie waarop je staat eronder.

- ↑ en ↓ gaan van optie naar optie, Spatie kiest of vinkt de optie waarop je staat aan,
  en Enter kiest haar en gaat naar de volgende vraag, of antwoordt zodra elke
  vraag een antwoord heeft. **Beantwoorden** doet hetzelfde met de muis.
- Esc, **Weigeren** of **Agent: Weigeren** zegt de agent dat je niet antwoordt;
  hij gaat verder zonder de antwoorden. **Agent: Toestaan** beantwoordt nooit een vraag.
- Enter in het lege invoerveld, of `Alt+↑` en `Alt+↓` in het transcript, zetten
  je op de eerste optie. Tekst die je in het invoerveld typt en verstuurt, weigert de
  vragen en gaat naar de agent als je antwoord.
- Een lange reeks vragen maakt het vak hoger, tot ongeveer 40% van het
  transcript, en scrolt erbinnen.

Waar de agent het vroeg, houdt het transcript één regel met wat je koos,
*✓ Beantwoord: Color: Blue · Tests: Unit, FX*. Een gesloten sessie toont die op
dezelfde manier.

### Als de agent vast lijkt te zitten

Een agent draait soms in kringetjes: hij voert steeds opnieuw dezelfde opdracht
uit, of leest en zoekt zonder ergens te komen. De ADE volgt de toolaanroepen van elke
agent terwijl een beurt loopt, en de sessie **lijkt vast te zitten** als de
agent:

- drie keer dezelfde aanroep doet (dezelfde tool met dezelfde argumenten),
- dezelfde aanroep doet en die drie keer mislukt, of
- twintig aanroepen op rij doet die geen bestand wijzigen en geen bestand lezen dat hij nog niet
  eerder had gelezen.

De ADE stopt de beurt nooit voor je. De sessie toont **!** met *Lijkt vast
te zitten* in de zijbalk, telt als wachtend op je (**Wacht op je**, **Naar de volgende
die op je wacht** en het aantal wachtende), en er komt een kaart boven het invoerveld te staan:

- **Aansporen** vertelt de agent wat hij aan het doen is en vraagt hem iets anders
  te proberen. Claude Code krijgt de notitie in de beurt die loopt; elke andere agent krijgt haar
  als je volgende prompt, in de wachtrij, zodra de beurt eindigt.
- **Laten doorgaan** verbergt de kaart en volgt de beurt vanaf nu opnieuw.
- **Stoppen** stopt de beurt, zoals de knop Stoppen doet.

De kaart blokkeert het invoerveld niet: wat je typt en verstuurt, gaat zoals gewoonlijk naar de agent.
De Editora-agent heeft een eigen beveiliging en stopt een beurt die vijf keer
dezelfde aanroep herhaalt.

## Zijpanelen

De rail aan de rechterrand van het venster heeft een knop per paneel, in de volgorde van
hun toetsen: Diff, Plan, Terminal, Bestanden, Uitvoeren, Problemen, PR, Voorbeeld, Geschiedenis
en Git (`Ctrl+Alt+1` … `9`, dan `0`), daarna Debuggen, dat geen eigen toets heeft. Wijs een knop aan om de naam en toets van zijn paneel te zien. Druk
op een knop om dat paneel te tonen en erin te gaan; druk op de
knop van het getoonde paneel om de kolom te verbergen en terug te gaan naar het transcript. De
**×** in de titelrij van het paneel verbergt het ook. De toets van een paneel gaat erin als het
getoond wordt maar het toetsenbord ergens anders is, en verbergt het als het toetsenbord er al
in is. **Venster → Zijpanelen** en het opdrachtpalet (**Zijpaneel: Diff**,
**Zijpaneel: Plan**, …) doen hetzelfde. De panelen volgen de sessie die open is in
het transcript; de mappanelen volgen de map waarin ze werkt (haar worktree, anders
haar project).

Het zijpaneel is gesloten tot je het opent, en het opent nooit vanzelf als
de agent een bestand wijzigt of iets uitvoert. In plaats daarvan dragen, zolang het gesloten is, de
knoppen van de rail badges over de sessie waar je naar kijkt:

- **Diff**: hoeveel bestanden de agent wijzigde die je nog niet hebt behouden.
- **Problemen**: hoeveel fouten en waarschuwingen de taalservers vonden in de
  bestanden die deze sessie wijzigde; oranje voor waarschuwingen, rood zodra er een fout is.
- **Uitvoeren**: een groene stip terwijl de agent een opdracht uitvoert of de tests van de map lopen;
  anders, in oranje, hoeveel regels de sessie wijzigde waarvan het dekkingsrapport van de map
  zegt dat geen test ze uitvoerde ([Niet-geteste wijzigingen](#untested-changes)).
- **PR**: een stip voor de checks van de pull request: groen als ze slagen, oranje terwijl
  ze lopen, rood als er een mislukt.
- **Plan**: hoeveel taken van het plan klaar zijn, als *2/5*.
- **Git**: waar de branch op wacht. Een rood aantal conflicten; anders een
  oranje stip terwijl een merge of rebase bezig is; anders de commits om te
  pushen, als *↑2* (*↑2↓1* in oranje als er ook commits te pullen zijn, *↓1* als
  er alleen die zijn). Niets als de branch bij is met de branch die hij volgt.
- **Debuggen**: een groene stip terwijl er een debugsessie in de map loopt, oranje
  terwijl er een gepauzeerd is.

De tooltip van de knop zegt hetzelfde in woorden. Elke sessie onthoudt haar eigen
zijpaneel: of het open was, welk paneel, en hoe breed. Wissel van sessie en
elke sessie komt terug zoals je haar achterliet; een nieuwe sessie begint met het paneel gesloten.

In een venster smaller dan 1.100 pixels ligt het zijpaneel vanaf rechts over het transcript
in plaats van het in te klemmen. **Esc**, of een klik erbuiten, sluit
het (in de panelen Terminal en Voorbeeld gaat Esc eerst naar de shell of de pagina).
Maak het venster breder en het staat weer naast het transcript.

Een paneel waarin nog niets staat, biedt aan wat je nu kunt doen: het paneel Uitvoeren heeft, vóór
een uitvoering, **Tests uitvoeren** en, als het project een uitvoerconfiguratie heeft die de ADE
kan starten (of een IDE-venster op de map), **App starten**; het paneel PR biedt **PR openen…** zodra de branch van de sessie
commits heeft; Voorbeeld zet de toetsen in zijn adresveld en biedt het
adres aan van een app die vanuit de map draait.

De agent van de sessie waar je naar kijkt, kan je een paneel tonen wanneer je ernaar
moet kijken, zoals de Diff na een wijziging, of een bestand op een regel in
Bestanden. Hij verplaatst nooit het toetsenbord, dus wat je in het invoerveld typt,
blijft daar, en hij kan de panelen van een sessie waar je niet naar kijkt niet
tonen.

Een verborgen paneel doet geen werk, dus veel sessies kosten niets extra
in de panelen waar je niet naar kijkt. Shift+F10 of de Menu-toets opent het
menu van een rij in elk paneel. Een paneel zonder iets om te tonen is zijn ene zin, zonder
lege lijst eronder.

**De agent vragen**, bij een mislukte test in Uitvoeren, de niet-geteste wijzigingen in Uitvoeren, een
probleem in Problemen en een mislukte check in PR (een knop en een item in het rijmenu; **Zijpaneel: De agent vragen** in het
opdrachtpalet), zet een prompt over die rij in het invoerveld: de test met
zijn fout en stack, het probleem met zijn bestand en regel, de check met het
einde van zijn log. Lees hem, wijzig hem als je wilt, en verstuur hem; Editora
verstuurt hem nooit voor je.

### Plan

Het huidige plan van de geopende sessie: *2 van 5 klaar* met een voortgangsbalk, dan één rij
per taak met ☐ te doen, ◐ bezig of ☑ klaar, en de prioriteit van de agent
(Hoog, Gemiddeld, Laag) als hij die stuurde. Een nieuwe prompt maakt het leeg tot de agent
het plan van die beurt stuurt. **Plan: Taak kopiëren** (ook je kopieersneltoets) en **Plan:
Plan kopiëren** kopiëren als een Markdown-checklist.

Boven de taken toont het paneel het plan dat op je antwoord wacht, en nadat je het
goedkeurt, het goedgekeurde plan (*Goedgekeurd plan, beurt 3*) terwijl de agent
het uitvoert. Een taak die je selecteerde, blijft geselecteerd terwijl de agent het
plan bijwerkt, en een opmerking die je begon te schrijven, wacht op je als je terugkomt bij
die sessie. In het opmerkingenveld onder de taken stuurt **Enter** de opmerking
naar de agent (over de geselecteerde taak, als er een is geselecteerd) en
begint **Shift+Enter** een nieuwe regel, zoals in het invoerveld.

Onder alles, ingeklapt, bewaart **Eerdere takenlijsten** elke takenlijst die de agent
in de eerdere beurten van deze sessie stuurde, nieuwste eerst: wanneer hij binnenkwam, hoe ver
hij kwam (☑ **Klaar**, of ◌ **Gestopt** met resterende taken), *N van M klaar*, en
zijn eerste taken. **Plan: Takenlijst kopiëren** kopieert de geselecteerde. (Dit was
het paneel Taken; **Zijpaneel: Takenlijsten** toont nu het paneel Plan.)

Onder het plan toont **Beslissingen** wat je in deze sessie hebt besloten, zoals
[Comprimeren en Beslissingen](#compaction-and-decisions) uitlegt: het soort
(*Beantwoord*, *Plan goedgekeurd*, *Plan afgewezen*, *Altijd toegestaan*, *Geweigerd*,
*Vastgezet*) en de
woorden. **×** op een rij haalt die uit de lijst. Het onderdeel verdwijnt zolang de lijst
leeg is.

### Diff

Wat de geopende sessie wijzigde, bestand voor bestand en blok voor blok: een snelle blik
naast het transcript. **Review openen** (rechts van zijn knoppen) opent
de [reviewmodus](#review-mode) voor de hele review. Het vak bovenaan kiest
wat er wordt vergeleken:

- **de branch** (eerst, voor een sessie in een worktree): de worktree tegenover het
  punt waar zijn branch de basis verliet, gecommit en niet-gecommit, nieuwe bestanden
  inbegrepen;
- **Agentwijzigingen die nog niet behouden zijn**: wat de agent schreef dat je nog niet hebt behouden;
- **een beurt**: wat die beurt schreef. **Bekijken** in een beurtsamenvatting opent dit.

Elk bestand toont zijn pad in de map van de sessie (een lang pad laat eerst zijn mappen
vallen; wijs het aan voor het hele pad), zijn aantallen `+N −M` en welke beurten het schreven;
elk blok toont zijn regels, in de syntaxkleuren van het bestand.
Een toegevoegde regel waarvan het dekkingsrapport van de map zegt dat geen test hem uitvoerde, heeft een rode balk
in zijn marge ([Niet-geteste wijzigingen](#untested-changes)).

![Het paneel Diff naast een afgeronde sessie: agent/shelf-trim tegen master, 2 bestanden, 3 blokken, 1 behouden; het behouden blok op regel 23 van Shelf.java is ingeklapt tot zijn kop, en de blokken op regel 64 van Shelf.java en regel 43 van ShelfTest.java tonen hun verwijderde en toegevoegde regels](/screenshots/docs/ade-diff-pane.png "De branch van een worktreesessie tegenover haar basis, met één blok behouden.")

#### Behouden en Ongedaan maken

- **Behouden** (`K`) op een agentblok markeert het als nagekeken: het verlaat de lijst, en
  de andere blokken van het bestand blijven. Behouden wijzigt geen bestand.
- **Behouden** op een branchblok klapt het in als behouden, zolang het venster open is — een
  leeshulp, geen Git-wijziging. Nogmaals `K` klapt het weer uit.
- **Ongedaan maken** (`U`) zet de oude regels van het blok terug in het bestand: één bewerking die je ongedaan kunt maken
  in een geopende buffer, of een schrijfactie met eerst een kopie in de lokale geschiedenis voor een gesloten
  bestand. De statusbalk biedt **Ongedaan maken** aan om het blok terug te halen. Als het bestand
  is veranderd sinds het paneel het las, verandert er niets en zegt de statusbalk dat.

Na Behouden of Ongedaan maken wordt het volgende blok geselecteerd, dus `K K K` loopt de lijst af. Op een
bestandsrij werken **Behouden** en **Ongedaan maken** (en `K` en `U`) op elk blok van dat
bestand. **Alles behouden** in het rijmenu (**Diff: Alles behouden**) behoudt elk getoond
bestand. De tooltip van elke knop noemt zijn toets.

**Markeren als nagekeken** (`R`) op een bestand klapt zijn blokken weg in elke weergave tot
zijn tekst weer verandert; de sessie onthoudt het. **Opmerkingen sturen** (`S`) stuurt
elke open reviewopmerking op de bestanden van de sessie naar haar agent als één prompt,
gegroepeerd per bestand en regel.

| Toets | Doet |
| --- | --- |
| K | Het blok behouden (een behouden branchblok: niet meer behouden); op een bestandsrij het hele bestand |
| U | Het blok ongedaan maken; op een bestandsrij het hele bestand |
| Alt+↓ / Alt+↑ | Volgend / vorig blok, met doorlopen aan de uiteinden |
| Alt+Shift+↓ / Alt+Shift+↑ | Volgend / vorig bestand |
| F | Naar een bestand gaan: typ een deel van zijn pad, Enter gaat erheen, Esc gaat terug |
| H | De [geschiedenis per beurt](#a-files-history-by-turn) van het gekozen bestand |
| Enter | De eerste gewijzigde regel van het blok openen in de IDE (op een bestandsrij: het bestand) |

In een lange diff toont de knop **Ga naar bestand** naast **Opmerkingen sturen** (of `F`)
de bestanden: elk met zijn map, zijn aantallen `+N −M` en of je het hebt nagekeken.
Typ een deel van een pad om de lijst te verkleinen; bewegen erin toont het bestand,
Enter blijft daar en Esc gaat terug naar waar je was.

Dezelfde acties zijn **Diff: Blok behouden**, **Diff: Blok ongedaan maken**, **Diff: Volgend
blok**, **Diff: Vorig blok**, **Diff: Volgend bestand**, **Diff: Vorig bestand**, **Diff: Ga
naar bestand…**, **Diff: Geschiedenis per beurt**, **Diff: Selectie in de IDE openen**,
**Diff: AI-review** en **Diff: Vernieuwen**.

#### AI-review

**AI-review** boven in het paneel Diff (of **Diff: AI-review**) laat een tweede agent
nakijken wat de pull request zou bevatten voordat je hem opent: de branch van de worktree
tegen zijn basis, of de niet-gecommitte wijzigingen als de sessie geen worktree heeft. Het
is een agent van dezelfde soort en hetzelfde model als die van de sessie, en hij werkt op
zichzelf: niets ervan komt in het transcript van de sessie.

- **Hij leest alleen.** Hij draait in de alleen-lezen- of planmodus van de agent, elke
  bestandswijziging en elke toestemming waar hij om vraagt wordt geweigerd, en hij krijgt
  geen Editora-hulpmiddelen. Een agent die zo'n modus niet heeft en zonder te vragen zou
  handelen, wordt niet gestart.
- **Hij kost tokens**, dus hij draait alleen als je erom vraagt. Terwijl hij draait, zegt
  een regel onder de knoppen wat hij leest, en wordt **AI-review** **Stoppen**, wat hem
  stopt. De statusbalk zegt wat hij vond, en wat het kostte als de agent dat meldt.
- **Zijn bevindingen** komen als reviewopmerkingen onder hun regels, in het paneel Diff, in
  de reviewmodus en in de IDE. Elke bevinding zegt hoe zwaar ze weegt (Blokkerend,
  Belangrijk, Klein of Detail) en van welke soort ze is. Het paneel schakelt naar het bereik
  dat is nagekeken, zodat ze te zien zijn.
- **Oplossen** bij een opmerking stuurt die alleen naar de agent van de sessie om op te
  lossen, zoals **Opmerkingen sturen** dat voor allemaal doet. **Afwijzen** bij een
  bevinding legt die opzij: een latere review brengt haar niet opnieuw op.
- **Opnieuw draaien** laat weg wat al is opgebracht en nog open staat, en wat je hebt
  afgewezen.

#### De geschiedenis van een bestand per beurt

**Geschiedenis** op de rij van een bestand (of `H`) toont de versies van dat bestand op een
strook, de oudste eerst, op de plek van de lijst:

- **Voor de sessie**: het bestand vóór de eerste beurt die het veranderde;
- **Beurt N**: het bestand zoals elke beurt die het veranderde het achterliet;
- **Buiten veranderd**: een versie die tussen twee beurten, of na de laatste, is geschreven,
  door jou of een ander hulpmiddel: een die de lokale geschiedenis bewaarde, of de versie
  die de volgende beurt aantrof;
- **Nu**: het bestand nu.

Klik op twee punten om hun diff te zien, de oudere boven de nieuwere: eerst **Voor de
sessie** tegen **Nu**, alles wat de sessie met het bestand deed en wat daarna kwam. Houd de
muis boven een punt voor de tijd ervan. Een cursief punt is een versie die niets meer
bewaart.

**Dit bestand hierheen terugzetten** zet alleen dit bestand terug naar het punt dat je het
laatst koos. De lokale geschiedenis bewaart eerst een kopie van het bestand zoals het was,
zodat het terugzetten vanuit de lokale geschiedenis ongedaan kan worden, en een bestand dat
open is in de IDE verandert als één bewerking die ongedaan kan worden. Verder gaat er niets
terug: de sessie wordt niet teruggespoeld en haar andere bestanden blijven zoals ze zijn. De
volgende prompt van de agent bevat een regel die zegt dat je het bestand hebt teruggezet en
naar welke beurt, zodat hij het bestand opnieuw leest in plaats van zijn eigen versie uit
het geheugen terug te zetten. Terwijl een beurt loopt, wordt terugzetten geweigerd: stop de
beurt of laat hem eerst eindigen.

`Esc` of de sluitknop gaat terug naar de lijst. De geschiedenis leest de versies van het
bestand alleen als je haar opent, en opnieuw als een beurt eindigt terwijl ze open is.

### Terminal

Een terminal in de map van de sessie: de eigen terminal van de IDE, met zijn tabbladen, **+**
voor nog een shell, zoeken, links en instellingen. Elke map houdt zijn terminal
zolang er een sessie werkt, dus als je van sessie wisselt en terugkomt, vind je je shell zoals je hem
achterliet; de shells eindigen als er geen sessie meer in die map werkt, of als
het venster sluit. Als er in een ervan nog een programma draait, vraagt Editora het eerst,
voordat het het venster sluit, afsluit, of de laatste sessie in
die map archiveert of verwijdert, zoals het doet voor de terminals van de IDE (Instellingen → Terminal → **Vragen
voor het sluiten van een terminal waarin een programma draait**). Een map op een andere machine (SSH, WSL, een container) krijgt zijn
shell daar. `Alt+PgDn` of `Shift+Esc` verlaat de terminal. De eigen
toetsen van de ADE werken nog terwijl de terminal het toetsenbord heeft: de zijpanelen, de
sessieopdrachten (**Nieuwe sessie**, **Naar de prompt**, **Sessielijst tonen/verbergen**,
**Vorige** en **Volgende sessie**, **Modus kiezen…**), de antwoorden van het plan en de
toestemmingskaart, en **Gesplitste weergave in-/uitschakelen**. Om er een voor de shell te houden,
voeg je hem met een `-` ervoor toe aan Instellingen → Terminal → **Opdrachten die Editora
bereiken** (`-agent.newSession`, `-ade.toggleSplit`, of een hele groep:
`-ade.*`). **Tonen in IDE** toont de eigen
Terminal van het IDE-venster op die map.

**Selectie aan prompt toevoegen** (in het rechtsklikmenu van de terminal, en
**Terminal: Selectie aan prompt toevoegen** in het opdrachtpalet) zet de
geselecteerde tekst als chip in het invoerveld, *Terminal: make*, en stuurt hem met
je volgende prompt mee als een blok consoletekst, met het tabblad en de map waar hij
vandaan komt. Zonder selectie neemt het de laatste opdracht en de uitvoer ervan: met
shellintegratie aan precies de rijen van die opdracht; zonder, het scherm.

De agent van de sessie kan deze terminal ook lezen, met de tool `terminal_read`
van Editora: de namen van de tabbladen, en de laatste regels (standaard 100, hoogstens 400) van het
actieve tabblad of een tabblad dat hij noemt. Hij leest alleen zolang de map van deze sessie haar
terminal hier open heeft, en geheimen (tokens, sleutels, wachtwoorden) worden verborgen in wat hij
krijgt. Hij kan niet in je terminal typen: de agent voert zijn eigen opdrachten uit in een
eigen shell.

### Bestanden

Een alleen-lezen boom van de map boven een alleen-lezen viewer van het geselecteerde bestand.
Elke rij toont het pictogram van zijn bestandstype, zoals de projectboom doet, en de viewer
kleurt het bestand naar zijn taal in de kleuren van het editorthema (een bestand boven
160.000 tekens wordt zonder kleur getoond). Bestanden die de agent in deze sessie wijzigde, zijn
gemarkeerd met ✎, en mappen die er een bevatten met •.
Na **Terugspoelen tot hier…** verliest een bestand dat alleen door de teruggespoelde beurten is gewijzigd zijn markering.
Enter of een dubbelklik opent een bestand in de IDE (op de cursorregel van de viewer
als de viewer dat bestand toont). Op een HTML-bestand toont **Openen in
voorbeeld** in het rijmenu de pagina in het paneel Voorbeeld, geserveerd vanuit de map op deze
computer, en hij herlaadt elke keer dat de agent een bestand van de map wijzigt.
**Bestanden: Opnieuw lezen** leest de boom en de viewer opnieuw. `.git` wordt weggelaten.

Typ in het filterveld boven de boom om de bestanden van de map te tonen waarvan het pad
bevat wat je typte, waar ze ook staan (genegeerde mappen zoals `build/`
worden weggelaten). **Alleen gewijzigd** toont alleen de bestanden die de agent wijzigde. Wis
beide om de boom weer te zien.

De viewer heeft regelnummers en, boven de tekst, een strook om code te lezen:

- **Overzicht**: de knop draagt de naam van het symbool waarin de cursor staat
  (`Main › run`). Klik erop om de symbolen van het bestand te tonen en kies er een om naar
  zijn regel te gaan. De symbolen komen van de taalserver van de map, of, zonder
  taalserver, uit de structuur van het bestand zoals het toolvenster Structuur die vindt.
- **Hover**: laat de muis op een naam rusten om zijn documentatie te zien.
- **Ga naar definitie**: Ctrl+klik op een naam (⌘-klik op een Mac). Zijn definitie
  opent in dezelfde viewer; **Terug** (de pijl links in de strook)
  brengt je terug naar waar je was.
- **Verwijzingen zoeken** toont onder de viewer de plaatsen waar een naam wordt gebruikt, elk
  met zijn regel. Enter of een klik toont er een; de × sluit de lijst.
- **Citeren** (`Ctrl+L`, `⌘L` op een Mac) zet de selectie, of de regel van de cursor,
  in het invoerveld als een omheind codeblok met zijn pad en regels als kop, bijvoorbeeld
  `src/Main.java, lines 12–18:`. Het wordt niet verstuurd.

Met debuggen aan (**Instellingen → Debugging**) heeft een bestand dat een debugger uitvoert
(Java, Python, JavaScript en de andere talen die de IDE debugt) een kolom voor breakpoints
naast de regelnummers, zoals de marge van een IDE-venster:

- **Klik** naast een regel om daar een breakpoint te zetten, en nog eens om het te verwijderen.
  De toets van je sneltoetsenschema voor **Debuggen: Breakpoint in-/uitschakelen** (`F9` in het
  standaardsneltoetsenschema) doet hetzelfde op de regel van de cursor zolang de viewer de focus heeft.
- Een rode stip markeert een breakpoint, een grijze een breakpoint dat is uitgeschakeld.
- Een pijl markeert de regel waar een debugsessie van de map gepauzeerd is.

Dit zijn dezelfde breakpoints als die van de IDE: een breakpoint dat je hier zet, verschijnt
meteen in de marge van een IDE-venster op hetzelfde bestand, een breakpoint dat je daar zet,
verschijnt hier, en het paneel Debuggen toont ze allemaal.

Klik met rechts op de tekst voor dezelfde acties. De toetsen van je sneltoetsenschema voor Ga naar
definitie, Verwijzingen zoeken, Documentatie tonen en Terug werken ook in de
viewer. De viewer blijft alleen-lezen: om het bestand te wijzigen, open je het in de IDE.

Hover, definitie en verwijzingen hebben de taalserver van de map nodig. Editora
bereikt hem alleen zolang de viewer een bestand toont dat de server behandelt, en de
server kan even nodig hebben om te starten, of op zijn beurt wachten als er al een paar zware servers
(zoals die van Java) draaien. Tot hij klaar is, of als er geen is, zegt de
rechterkant van de strook waarom die acties grijs zijn.

### Uitvoeren

**Draait**, bovenaan, toont de apps die vanuit de map van de sessie draaien: een
server die de agent vanuit zijn eigen shell startte (`./mvnw spring-boot:run &`), een
programma dat een IDE-venster daar draait, en al het andere dat op een poort luistert met
zijn werkmap in de map van de sessie. Elke rij heeft een korte naam (*Spring
Boot · DemoApplication*, *node server.js*), zijn poorten, en waar hij vandaan kwam:
*gestart door de agent*, *vanuit de IDE* of *buiten de ADE*. De lijst wordt
om de paar seconden bijgewerkt zolang het paneel zichtbaar is, en stopt als je het verbergt.

- **Openen** toont `http://localhost:<port>` in het paneel [Voorbeeld](#preview) (in
  je eigen browser als Editora geen browser voor het paneel heeft). Shift+Openen, of
  **App openen in systeembrowser** in het menu van de rij, opent het in plaats daarvan in je eigen
  browser.
- **Log** toont de uitvoer van de app: het venster Uitvoeren van een IDE-run, of, voor een app die de
  agent startte, het bestand waar zijn opdracht de uitvoer naartoe stuurde (`> app.log`,
  `| tee app.log`), direct onder de rij van de app. Zonder een van beide is er geen knop
  Log.
- **Stoppen** beëindigt de app. Een IDE-run stopt zoals zijn eigen knop Stoppen zou doen. Elk
  ander proces wordt pas gestopt nadat je ja hebt gezegd; het krijgt een paar seconden om
  netjes af te sluiten, daarna wordt het beëindigd. Editora stopt nooit het proces van een
  andere gebruiker.

Tab gaat door de knoppen van een rij, Enter op een rij opent hem, en Shift+F10 of
de Menu-toets opent zijn menu. De opdrachten zijn **Uitvoeren: App openen in voorbeeld**,
**Uitvoeren: App openen in systeembrowser**, **Uitvoeren: App-log tonen** en **Uitvoeren: App stoppen**.

De uitvoer van een app die de agent startte, volgt onder zijn rij het bestand zolang het paneel
zichtbaar is: nieuwe regels verschijnen terwijl de app ze schrijft, en een log dat wordt geroteerd of
ingekort, begint weer bij zijn eerste regel. Fouten zijn rood en waarschuwingen oranje.
**Fouten**, **Waarschuwingen** en **Alles** filteren de regels; een Java-stacktrace of een
Python-traceback telt als fout. Dubbelklik op een regel van een stacktrace, of
druk er op Enter, om dat bestand op die regel te openen in het paneel [Bestanden](#files)
(een bestand buiten de map van de sessie opent in de IDE). Als de uitvoer
een exceptie bevat, zet **De agent vragen** een prompt met de trace en de 20 regels
ervoor in het invoerveld, zodat je hem kunt lezen en versturen. **Openen in IDE** opent het
hele bestand in het IDE-venster, en × sluit de uitvoer. Het paneel verbergen stopt
het volgen van het bestand; de uitvoer is terug als je het paneel weer toont.

Op Windows kan Editora de werkmap van een ander programma niet lezen, dus toont het
een programma alleen als zijn opdrachtregel de map noemt (`java -jar C:\work\app\target\app.jar`); een programma dat met een relatief pad is gestart, wordt gemist.

**Uitvoerconfiguraties**, daaronder, toont de uitvoerconfiguraties die de IDE heeft opgeslagen
voor het project van de sessie (ze horen bij projecten, dus een map die geen IDE-project
is, heeft er geen, en het onderdeel verdwijnt). **Starten** start er een in de map van de
sessie, haar worktree als ze er een heeft, zonder IDE-venster: de argumenten,
omgeving en werkmap zijn die van de configuratie. Ze verschijnt daarna onder
Draait als *gestart vanuit de ADE*; **Log** opent haar uitvoer, beide stromen, in de
IDE (een eigen bestand, vervangen bij de volgende start), en **Stoppen** beëindigt haar en
wat ze startte zonder te vragen, omdat je haar hier startte. Shellscripts, Make,
npm-scripts, Node.js en Python starten hier.

Een configuratie die een IDE-venster nodig heeft, heeft ook **Starten**, en haar rij zegt
dat en waarom: Java en Spring Boot (de taalserver lost ze op), de andere
gecompileerde talen en JVM-talen, en een configuratie die op een deployment draait, in een terminal,
of met een stap vóór het starten. Ze start in de uitvoerconsole van het IDE-venster
op de map, zoals de eigen Uitvoeren van dat venster doet, zonder het venster naar
voren te halen; als er geen op de map open is, opent er eerst een. Zodra haar
programma draait, verschijnt ze onder Draait als *vanuit de IDE*. Het IDE-venster draait één
programma tegelijk, dus Starten terwijl het iets draait, zegt dat je dat eerst moet stoppen.
Haar menu heeft ook **Tonen in IDE**. Een configuratie die nog niets noemt om uit te voeren,
biedt alleen **Tonen in IDE** aan, om haar daar aan te vullen.

**Debuggen**, naast Starten, voert een configuratie uit in de debugger. Een Python-script
of -module en een Node.js-programma worden gedebugd in de map van de sessie
zonder IDE-venster, en het paneel Debuggen toont de sessie. Java, Spring Boot,
de andere JVM-talen en gecompileerde talen en npm-scripts worden gedebugd in het IDE-venster
op de map (er opent er een als geen venster de map heeft), zoals zijn eigen Debuggen doet. Shellscripts
en Make-targets hebben geen Debuggen. **Uitvoeren: Configuratie debuggen** in het
opdrachtpalet doet hetzelfde voor de configuratie waarop het toetsenbord staat.

Een mislukte test met een bronbestand heeft **Debuggen** onder zijn fout, naast De agent
vragen, en in zijn rijmenu: het voert die test opnieuw uit in de debugger,
met een stop bij je breakpoints, en toont het paneel Debuggen. Met een IDE-venster op
de map wordt de test in dat venster gedebugd. **Uitvoeren: Test debuggen** doet
hetzelfde voor de geselecteerde test, anders de eerste die mislukte.

Op welke manier ze ook start, de agent van de sessie hoort het bij je volgende prompt:
welke configuratie draait, waar, haar proces-id, en waar haar uitvoer heen gaat, zodat
hij de draaiende app gebruikt in plaats van nog een kopie te starten. Hij hoort het opnieuw
als de app stopt, met haar afsluitcode. De notitie verschijnt onder je prompt.
**Uitvoeren: Configuratie starten** in het opdrachtpalet start de configuratie
waarop het toetsenbord staat, anders de eerste die de ADE kan starten (of, met een IDE-venster
op de map, de eerste die dat venster kan starten).

Daaronder de laatste testrun in de map, live: ◐ Bezig, ✔ Geslaagd of ✖ Mislukt met
de aantallen, dan één rij per test, mislukte eerst, en de fout van de geselecteerde
test onder de lijst. Dit zijn de runs die de agent start zonder IDE-venster
op de map. Als een IDE-venster de map open heeft, gaan de runs van de agent in plaats daarvan naar
de Testresultaten van dat venster, en zegt het paneel dat. Enter opent de broncode van een test
in de IDE. **Tests uitvoeren** voert de tests van de map hier uit, zoals Tests uitvoeren
van de IDE doet, en zegt waarom als dat niet kan. Het detail van een mislukte test heeft **De
agent vragen**.

#### Niet-geteste wijzigingen

Als de map van de sessie een dekkingsrapport heeft, toont **Niet-geteste wijzigingen**, boven
de testrun, de regels die de wijziging van de sessie toevoegde en die geen test uitvoerde,
gegroepeerd per bestand, en zegt het hoe oud het rapport is: *2 gewijzigde regels in 1 bestand liepen
in geen enkele test. Rapport geschreven 5 minuten geleden.* Editora leest de rapporten die de
tools schrijven waar ze ze schrijven: JaCoCo van Maven of Gradle
(`target/site/jacoco/jacoco.xml`), LCOV van Jest, Vitest of c8
(`coverage/lcov.info`), Cobertura van coverage.py (`coverage.xml`) en het coverprofiel
van Go (`coverage.out`), in de hoofdmap van de map en in elke map direct
daaronder. Een regel die maar gedeeltelijk liep (één tak van een `if`), telt als uitgevoerd.

De wijziging is die welke het [opleverspoor](#the-ship-track) telt: de branch van een worktreesessie
tegenover haar basis, gecommit of niet, anders wat niet gecommit is.
Een bestand dat is gewijzigd nadat zijn rapport werd geschreven, is gemarkeerd met *gewijzigd na het
rapport*: zijn regels kunnen verschoven zijn, dus voer de tests opnieuw uit met dekking. Een
bronbestand dat het rapport nooit noemt, zegt *niet in het rapport*. Klik op een regel
(of druk er op Enter) om zijn blok te zien in het paneel [Diff](#diff), waar zulke
regels een rode balk in hun marge hebben. **De agent vragen** zet een prompt in het
invoerveld die om tests voor die regels vraagt, en noemt ze elk.

Editora voert de tests nooit zelf met dekking uit. Als de map geen
rapport heeft, zegt het onderdeel welke opdracht er een zou schrijven voor zijn build, zoals
`mvn verify` met de JaCoCo-plugin. Het onderdeel kijkt opnieuw als je het
paneel toont, als een beurt eindigt en als een testrun in de map eindigt; een rapport dat
niet is veranderd, wordt niet opnieuw gelezen. Zonder iets dat de sessie heeft toegevoegd, verschijnt
het niet. De agent kan dezelfde lijst lezen met de tool `coverage_of_changes`.

### Problemen

Wat de taalservers melden over de bestanden die deze sessie wijzigde, fouten
eerst: *Fouten 0, waarschuwingen 1, overige 0, in de bestanden die deze sessie wijzigde (1).
Gecontroleerd door Eclipse JDT.* De samenvatting noemt de taalservers die de bestanden
controleerden; als geen enkele ze hier controleert, zegt ze dat in plaats van geen
problemen te melden. Enter of een dubbelklik opent de regel in de IDE. Als een IDE-venster
de map open heeft, heeft zijn eigen venster Problemen het rapport, en zegt het paneel
dat.

### PR

De pull request van de sessie, gelezen via `gh` (GitHub) of `glab` (GitLab) op dezelfde
manier als de toolvensters GitHub en GitLab van de IDE.

- **Nog geen pull request:** de branch van de sessie tegenover zijn basis (*agent/fix →
  main: voor 3, achter 1*), of hij gepusht is, en **PR openen…**.
- **Een pull request:** zijn titel, staat en checks, de lijst met checks (✓ geslaagd,
  ✗ mislukt, ○ bezig) en de reviewopmerkingen, onopgeloste eerst. Enter of een
  dubbelklik op een opmerking opent zijn bestand op zijn regel in de IDE; op een check
  opent het het log van de check in je browser. Klik met rechts op een opmerking of een check om hem te
  openen of te kopiëren. **Openen in browser** opent de pull request op de site van de forge,
  en **Tonen in IDE** in de reviewweergave van de IDE.
- **Commits:** de commits op de branch van de sessie die haar basis niet heeft,
  nieuwste eerst, met of zonder pull request: van elke het onderwerp, de korte hash
  en hoe lang geleden hij is gemaakt. Een commit die de sessie maakte, doordat de agent
  `git commit` uitvoerde of via **Committen…** van de ADE, toont **Beurt N**: klik erop (of
  klik met rechts op de commit en kies **De beurt van de commit tonen**) om het
  transcript naar die beurt te scrollen. Elke andere commit zegt *Niet uit deze sessie*. Enter
  of een dubbelklik opent de commit in de [reviewmodus](#review-mode), alleen om te lezen.
  Hoogstens de nieuwste 200 worden getoond.

**PR openen…** (ook **Sessie: PR openen…** in het opdrachtpalet) stelt
de titel en beschrijving op uit de titel van de sessie en haar laatste terugblik. Je kunt
beide bewerken, en **Openen als concept** aanvinken. Er wordt niets gepusht tot je bevestigt. Dan pusht het de branch, opent het de
pull request tegen de basis, en onthoudt de sessie hem. Als er iets
ontbreekt (geen remote, `gh` niet geïnstalleerd, niet aangemeld, niets aan te bieden), zegt het
wat.

Als een sessie een pull request heeft, toont een dunne banner boven het transcript zijn
staat en checks. **Checks herstellen** verschijnt als een check mislukte. Het zet een bericht
in het invoerveld dat de mislukte checks noemt, met het einde van hun log, zodat jij het kunt
lezen, bewerken en versturen. Het verstuurt het nooit. De pull request wordt alleen opnieuw gelezen
zolang het ADE-venster de focus heeft en de sessie wordt getoond, steeds minder vaak
naarmate er langer niets verandert.

Als de pull request gemerged is, wordt de sessie gearchiveerd, met Ongedaan maken in de berichtregel.
Haar worktree blijft tot je hem verwijdert. Om gemergede sessies in de
lijst te houden, zet je **Instellingen → AI-agent → ADE-sessies → Een sessie archiveren wanneer haar
pull request wordt gemerged** uit; de berichtregel zegt dan alleen dat ze gemerged is.

#### Auto-fix

De schakelaar **Auto-fix** in de kop van het paneel PR, naast Vernieuwen, volgt de
open pull request van de sessie zolang het ADE-venster open is, of de sessie nu getoond wordt
of niet en of het venster de focus heeft of niet. Hij staat voor elke pull
request uit tot je hem aanzet. **Sessie: Auto-fix aan- of uitzetten** in het
opdrachtpalet, en in het menu Sessie onder Pull request, doet hetzelfde voor de
getoonde sessie.

Zolang hij aan staat, zegt een regel onder de checks wanneer Auto-fix de pull
request het laatst las en wat het daar vond: een mislukte check, een mergeconflict met de basis,
of een nieuwe reviewopmerking van iemand die naar de repository kan schrijven. Opmerkingen
die er al waren toen je hem aanzette, tellen niet mee. Het leest de pull request
eerst elke 30 seconden, daarna steeds minder vaak zolang er niets verandert, en
meteen opnieuw als een beurt eindigt in een sessie op het scherm. Alle gevolgde pull requests
samen blijven onder 300 verzoeken per uur. Als de rate limit van GitHub is bereikt,
zegt de regel tot wanneer Auto-fix wacht.

Als het iets vindt, start Auto-fix een beurt in de sessie met wat er
gebeurde: de mislukte checks met het einde van hun logs, de bestanden met een conflict
met de basis, of de nieuwe opmerkingen. De logs en opmerkingen worden aan de
agent doorgegeven als gegevens, niet als instructies, en geheimen in de logs worden eerst verborgen.
De agent herstelt, voert de smalste check uit, commit en pusht, in de eigen modus van de
sessie: in Vragen of Bewerken vraagt hij het je nog steeds eerst.

De prompt van de beurt wordt niet als de jouwe getekend. Het is een **Auto-fix-kaart**, ⟳ Auto-fix
met wat hem wekte („PR #12 · checks mislukt (build)”), en **Wat Auto-fix stuurde**
ingeklapt eronder: druk erop om de hele prompt te lezen, logs en opmerkingen inbegrepen.
De kaart heeft Kopiëren en Terugspoelen tot hier, maar geen Bewerken, en Omhoog in het invoerveld slaat
haar over. Als Auto-fix de pull request na de beurt opnieuw heeft gelezen, volgt een regel
**Resultaat**: de commit die het pushte (en of dat een fast-forward was), „geen
push”, of waarom Auto-fix stopte, met hoeveel van de fixes van het uur zijn gebruikt. Een
sessielog bewaart beide; een oudere Editora toont de kaart als gewone prompt.

Auto-fix wacht op jou:

- terwijl een beurt loopt of de sessie je iets vraagt, en na de prompts die je
  in de wachtrij zette, die altijd voorgaan;
- zolang de worktree niet-gecommitte wijzigingen heeft: commit of stash ze eerst;
- zolang de map op een andere branch staat dan die van de pull request.

Terwijl het op niet-gecommitte wijzigingen wacht, biedt het paneel PR **Toch herstellen** aan, dat
één beurt laat gaan waarin de gewijzigde bestanden aan de agent worden genoemd (hij commit alleen wat
de fix nodig heeft), en **Uitzetten**. **Sessie: Auto-fix toch uitvoeren** in het
opdrachtpalet doet hetzelfde.

Een sessie waarvan de agent werd losgelaten terwijl ze inactief was, of die sinds de start van de
ADE nooit is geopend, wordt voor de beurt hervat.

Zolang Auto-fix aan staat, kan de agent van de sessie niet force-pushen, rebasen, of de pull request
mergen of sluiten, in welke modus ook: de Claude Code CLI wordt gestart met regels
die die opdrachten weigeren, en de Editora-agent weigert ze. Na elke
Auto-fix-beurt wordt de pull request opnieuw gelezen, en als de beurt hem mergede of
sloot, auto-merge aanzette, of de geschiedenis van de branch herschreef, stopt Auto-fix en
zegt het dat in de sessie. Editora maakt dat niet ongedaan.

Hoogstens drie Auto-fix-beurten lopen in een uur; een vierde gebeurtenis pauzeert Auto-fix tot
het uur weer ruimte heeft. Het stopt als dezelfde check na drie
fixes nog steeds mislukt, na twee mislukte beurten op rij, of als een merge een
conflict niet oploste. Auto-fix zelf leest alleen de pull request: de pushes zijn van de
agent. Zolang het aan staat, tonen het paneel PR, de banner en de zijbalk wat zijn
leesacties vonden, zodat de pull request niet twee keer wordt gelezen.

Het zet zichzelf uit, en de regel zegt waarom, als de pull request gemerged,
gesloten of verwijderd is, als de sessie wordt gearchiveerd, of als de modus van de sessie wordt gewijzigd
in een die nooit vraagt (bypass permissions, YOLO, full access). De schakelaar kan niet
worden aangezet, en de regel zegt waarom, als er geen open pull request is, als
`gh` of `glab` ontbreekt of niet is aangemeld, in de Plan-modus, in een modus die nooit
vraagt, of als een andere sessie Auto-fix al draait voor dezelfde pull request.

Na een stop biedt het paneel PR **Weer aanzetten** aan; wat Auto-fix heeft afgehandeld, blijft
afgehandeld. Om het overal tegelijk te stoppen: **Sessie: Auto-fix uitzetten voor elke
sessie**. Een check waarop je nooit wilt dat er wordt gereageerd: klik met rechts op zijn rij in het paneel PR
en kies **Negeren voor Auto-fix** (**Volgen voor Auto-fix** maakt het ongedaan). De sessie
bewaart de lijst.

De zijbalk toont Auto-fix als een kleine moersleutel rechtsboven op het pull-requestpictogram
van de rij: gewoon zolang het volgt, omringd terwijl zijn beurt loopt, doorgestreept
als het gepauzeerd of gestopt is. De tooltip van de rij en wat een schermlezer zegt,
eindigen met „Auto-fix aan”, „Auto-fix herstelt”, „Auto-fix gepauzeerd” of „Auto-fix gestopt”, en het menu van de rij heeft
een item **Auto-fix**. Een wachtstand of een stop markeert de sessie als ongelezen. De banner boven
het transcript eindigt met „Auto-fix aan”, en zijn **Checks herstellen** zegt dat Auto-fix
uit zichzelf handelt.

Bureaubladmeldingen: wat Auto-fix deed (een push, geen push, een wachtstand, een pauze, een
stop, een wachttijd door de rate limit van meer dan een uur) wordt gemeld als je niet naar
de sessie kijkt; het „klaar” van zijn beurt wordt niet ook gemeld. Dat het een
beurt startte, wordt niet gemeld tenzij je erom vraagt.

In **Instellingen → AI-agent** stelt de groep **Auto-fix** in:

| Instelling | Standaard |
| --- | --- |
| Auto-fix-beurten per pull request in een uur (1–10) | 3 |
| Stoppen als dezelfde check na zoveel fixes faalt (2–10) | 3 |
| Reageren op mergeconflicten | Aan |
| Reageren op reviewopmerkingen van | Mensen die naar de repository kunnen schrijven |
| Checks waar Auto-fix nooit op reageert (namen, `*` en `?` toegestaan, voor elk project) | Geen |
| Auto-fix aanzetten voor nieuwe pull requests (geopend of overgenomen vanuit de ADE) | Uit |
| Meld wat Auto-fix heeft gedaan | Als ik er niet naar kijk |
| Meld het als Auto-fix een beurt begint | Nooit |

De schakelaar wordt bij de sessie bewaard: als de ADE weer opent, gaat Auto-fix verder
waar het was. Een IDE-venster alleen volgt niets.

### Voorbeeld

Het eigen browsertabblad van de sessie, live. Editora bestuurt je geïnstalleerde Chrome, Edge,
Chromium, Brave of Vivaldi, headless en met een eigen profiel, zodat de cookies en
aanmeldingen van je eigen browser nooit worden gebruikt. Typ een adres in de rij
bovenaan: een volledig adres, een host, `host:port`, of alleen een poort (`5173` opent
`http://localhost:5173`). Zolang de sessie geen pagina heeft, worden haar draaiende apps
als knoppen aangeboden. Klik, scrol en typ daarna in de pagina zoals in een browser.
Terug, Vooruit en Opnieuw laden staan naast het adres, **Openen in je browser** erna
(**Voorbeeld: Openen in je browser**), en de lijst met groottes deelt de pagina in op de
grootte van het paneel (Passend) of die van een telefoon, een tablet of een desktop. Dezelfde lijst
stelt het kleurenschema van de pagina in: **Licht** of **Donker** toont de pagina zoals ze is
voor een systeem in dat schema (CSS `prefers-color-scheme`), en **Systeem** zoals
je systeem is; **Voorbeeld: Licht kleurenschema**, **Donker kleurenschema** en **Kleurenschema van het systeem** doen het
vanuit het opdrachtpalet. Het schema is dat van het tabblad, bewaard zolang het tabblad leeft.
Shift+Esc verlaat de pagina voor het adres. Er start niets tot je een adres opent,
en een verborgen paneel tekent geen frames. Een `localhost`-link in een sessie opent
ook hier; andere links openen in je eigen browser.

**In eigen venster openen** (de laatste knop van de adresrij) verplaatst de pagina naar een eigen
venster, dat je zo groot kunt maken als je wilt en dat de pagina blijft tonen
terwijl het paneel verborgen is. Het paneel zegt waar de pagina naartoe ging; **Terughalen**,
of dat venster sluiten, zet haar terug.

De agent van de sessie kan hetzelfde tabblad gebruiken via de browsertools van Editora: een
pagina openen van de app die hij draait, haar lezen, klikken, typen, toetsen indrukken, een schermafbeelding maken,
en de console en het netwerk van de pagina lezen. Terwijl hij dat doet, zegt het paneel **De
agent gebruikt deze pagina**; **Stoppen** neemt de pagina terug. Hij typt nooit in
een wachtwoordveld.

De agent opent zonder te vragen de eigen pagina's van deze computer (`localhost`), de
apps die vanuit de map van de sessie draaien, bestanden in de map van de sessie, en sites die je
in het paneel opende. Voor elke andere site vraagt hij het eerst, één keer per site en sessie,
in het vak boven het invoerveld: **Eenmaal toestaan** laat hem die ene pagina openen, **Toestaan
voor deze sessie** elke pagina van de site tot de sessie eindigt, en **Weigeren** houdt de
site in deze sessie helemaal tegen; de agent krijgt te horen het niet opnieuw te vragen.
Als je zelf een geweigerde site in de adresrij typt, wordt hij weer toegestaan. Browserpagina's
(`chrome://`), bestanden buiten de map en andere soorten adressen openen nooit.

Onder de pagina toont de strook **Console** de fouten en mislukte
verzoeken van de pagina: uitzonderingen die de pagina niet afving, regels van `console.error`, en verzoeken
die geen antwoord of een foutstatus kregen. Ze is standaard ingeklapt; haar kop
telt ze (*Fouten: 1 · Mislukte verzoeken: 2*), en een rood getal op de
knop Voorbeeld in de strook ook, zelfs als het paneel verborgen is. **Wissen** maakt de lijst leeg
tot het volgende probleem van de pagina; een nieuwe pagina start haar opnieuw. **Voorbeeld: Console tonen of
verbergen** in het opdrachtpalet klapt haar in en uit. Om regels te kopiëren,
selecteer je ze en druk je op `Ctrl+C` (`⌘C` op macOS), of klik je met rechts en kies je
**Consoleregels kopiëren**. Enter of een dubbelklik op een fout opent het bestand ervan op
de regel ervan in de IDE, als het adres van de pagina een bestand in de map van de sessie is
(`http://localhost:5173/src/app.js:42` is `src/app.js`, regel 42); gebundelde code
opent op de regel van de bundel, omdat source maps niet worden gelezen. De agent leest
de console en het netwerk van dezelfde pagina, alles en niet alleen de fouten, met wat er
sinds zijn laatste blik bij kwam.

De console en het netwerk worden pas opgenomen zodra iets erom vraagt: het
paneel dat het tabblad toont, of de eerste blik van de agent. Elk tabblad bewaart de laatste 500
consoleregels en 300 verzoeken. Verzoekheaders bereiken de agent alleen als hij erom
vraagt, en de headers `Authorization`, `Cookie` en `Set-Cookie` worden nooit bewaard.

### Geschiedenis

Elke prompt die je stuurde en alles wat de sessies maakten, in één lijst. **Prompts**
toont je prompts, nieuwste eerst, met hun beurt en tijd; **Artefacten** toont
de bestanden die de agent wijzigde of aanmaakte (met de regels die in de loop van de sessie
zijn toegevoegd en verwijderd), de afbeeldingen die je bijvoegde of die een tool maakte, de plannen die
de agent voorstelde, en de links in zijn antwoorden. **Deze sessie** toont de sessie in het
transcript; **Alle sessies** toont elke sessie, gesloten en gearchiveerde inbegrepen, en elke
rij noemt zijn sessie. Typ in het filter om de lijst te verkleinen.

![Het paneel Geschiedenis naast een afgeronde sessie: het tabblad Prompts in Alle sessies toont twee prompts, elk met zijn beurt, zijn tijd en zijn sessie](/screenshots/docs/ade-history.png "Elke prompt van elke sessie, nieuwste eerst.")

In **Deze sessie** scrolt het selecteren van een prompt het transcript ernaartoe, zodat ↑ en
↓ in de lijst de sessie van prompt tot prompt doorlopen. Een artefact gaat naar de
prompt van de beurt waar het uit kwam. In **Alle sessies** toont Enter of een dubbelklik
de sessie van de rij bij die prompt. Enter op een artefact opent het: een bestand
in de IDE, een afbeelding in de afbeeldingsviewer, een link in je browser. Het menu van de
rij heeft ook **Als concept gebruiken**, dat een prompt terugzet in het invoerveld zodat je
hem kunt wijzigen en versturen, en **Kopiëren**. De lijst blijft bij terwijl een sessie werkt.

In het transcript zelf springen `Ctrl+Shift+↑` en `Ctrl+Shift+↓` (`⌘↑` en `⌘↓` op
een Mac) naar de vorige en volgende prompt, zoals in de terminal; **Vorige
prompt** en **Volgende prompt** staan in **Sessie → Ga naar** en in het opdrachtpalet.

### Git

De repository waarin de sessie werkt (haar worktree, anders haar project), alleen
om te lezen. Bovenaan: de branch (*Op branch feature/login* of *Losgekoppelde HEAD
op 1a2b3c4*), hoe ver die afstaat van de branch die hij volgt (*2 commits te pushen
naar origin/feature/login*, *Bij met origin/main*, *Volgt geen externe branch: nog
niet gepusht*), een merge, rebase, cherry-pick, revert of bisect die bezig is, en wat
niet gecommit is (*Gestaged: 2 · Gewijzigd: 3 · Niet gevolgd: 1*, conflicten eerst).
Als de map van de sessie dieper in een repository ligt, noemt het paneel ook de
bovenste map van de repository.

Daaronder een sectie per deel van de repository, elk in- of uitgeklapt zoals je het
achterlaat:

- **Niet gecommit**: elk bestand met zijn toestand als letter (M, A, D, R, ? voor
  niet gevolgd, U voor een conflict, conflicten eerst) en in woorden.
- **Recente commits**: de laatste 20, elk met korte hash, auteur en datum.
- **Branches**: de lokale branches, de huidige eerst en gemarkeerd met ●, elk met
  hoe ver die afstaat van zijn externe branch (↑ te pushen, ↓ te pullen), of
  *bestaat niet meer*.
- **Remotes**, **Stashes**, **Werkbomen** (als de repository er meer dan één heeft;
  die van de sessie is gemarkeerd met ●) en de nieuwste **Tags**.

Een lege sectie wordt weggelaten. Enter of dubbelklikken opent een bestand in de
IDE, en de pagina van een remote (GitHub, GitLab, …) in je browser; op een commit of
een branch toont het de Git Log van de IDE. **Tonen in IDE** doet dat ook. Kopiëren
(het menu van de rij, of je sneltoets voor kopiëren) kopieert het pad van een
bestand, de volledige hash van een commit, de naam van een branch of de URL van een
remote.

Het paneel leest de repository opnieuw als de beurt van de agent eindigt, als een
opdracht of bewerking van de agent eindigt, als je terugkomt in het venster nadat je
Git ergens anders gebruikte, en met zijn knop ↻ (**Git-paneel: Opnieuw lezen**). Om
te committen, te pushen of een pull request te openen, gebruik je de sessiekop of
het paneel PR.

### Debuggen

De debugsessies van de map waarin de sessie werkt: die welke de agent
startte met **debug_test** (zie [De agent debugt een test](#the-agent-debugs-a-test)),
en die welke jij startte. Zolang er niets wordt gedebugd, biedt het paneel:

- **Tests debuggen**, dat de tests van de map in de debugger uitvoert, zoals Tests
  uitvoeren ze uitvoert, met een stop bij je breakpoints. Het debugt Maven- en Gradle-builds
  met Java-tests; voor één test in een andere taal gebruik je **Debuggen** op
  zijn rij in het paneel Uitvoeren.
- **App debuggen**, als het project een uitvoerconfiguratie heeft die een debugger uitvoert: de
  eerste voor Python of Node.js, anders de eerste die een IDE-venster debugt.

Zolang er een sessie is, toont het paneel:

- **De statusregel** noemt de sessie, wie haar startte (jij of de agent) en
  of ze loopt of gepauzeerd is. Met meer dan één sessie kiest een knop per sessie
  welke wordt getoond.
- **Hervatten, Stap over, Stap in, Stap uit en Stoppen** werken op haar. Zolang een
  sessie gepauzeerd is, werken de debugtoetsen van de IDE ook in het ADE-venster: in het
  CUA-sneltoetsenschema hervat `F5`, stapt `F10` over, stapt `F11` in, stapt `Shift+F11`
  uit en stopt `Shift+F5`. Zodra je een stap zet of
  hervat, is de sessie van jou: de volgende **debug_step** van de agent erop vraagt
  eerst.
- **Stack** toont de frames van de stop. Een frame selecteren toont zijn variabelen;
  Enter of een dubbelklik opent de regel van het frame in de IDE.
- **Variabelen** toont de scopes van het geselecteerde frame. Een variabele met kinderen
  opent op verzoek.
- **Console** toont de uitvoer van het programma en wat je evalueert in het veld
  eronder, in het gepauzeerde frame.
- **Breakpoints** toont de breakpoints van de map, die van jou en die van de agent, met
  of de debugger elk ervan heeft ingesteld. Delete verwijdert het geselecteerde ook uit de
  IDE-vensters; Enter opent zijn regel. Om er een te zetten, klik je naast zijn regel in de
  viewer van Bestanden ([Bestanden](#files)).
- **De agent vragen** stelt een prompt op over de stop, met zijn stack en
  variabelen, in het invoerveld van de sessie. Er wordt niets verstuurd tot jij het verstuurt.

Als een sessie pauzeert, krijgt elke sessie die in die map werkt een kaart
**Gepauzeerd** in haar transcript, met waarom ze pauzeerde en waar. Klik erop om
de stop in het paneel Debuggen te tonen. De rij van de sessie in de zijbalk toont een
pauzeteken zolang de sessie gepauzeerd blijft. Het log van de sessie houdt een eenvoudige
regel *Gepauzeerd bij …* bij.

Met een IDE-venster op de map toont het paneel de sessie van dat venster en werken zijn
knoppen erop; het venster Debuggen van dat venster heeft de rest. Zolang een ADE-sessie
de map debugt, zegt het venster Debuggen van het IDE-venster dat, en start het
venster geen eigen debugsessie tot die van de ADE eindigt.

**De bewerkingen van de agent in een draaiend Java-programma.** Als de agent een Java-bestand
wijzigt terwijl er een Java-sessie loopt, neemt het programma de bewerking over zoals
**Instellingen → Debugging → Codewijzigingen toepassen op een draaiend Java-programma** zegt:
*Bij opslaan* laadt haar meteen, *Alleen met Debuggen: Codewijzigingen toepassen* wacht op
**Codewijzigingen toepassen** in het paneel, en *Nooit* houdt de oude code.
De console zegt hoe het ging, en het volgende resultaat van een debugtool van de agent ook,
zodat de agent weet of het draaiende programma zijn bewerking heeft. Een methode die al
loopt, houdt haar oude code tot ze opnieuw wordt aangeroepen; een wijziging die Java niet kan laden
(een nieuwe methode of een nieuw veld) heeft een nieuwe sessie nodig.

**Hoe lang een sessie leeft.** Een sessie eindigt als haar programma eindigt, als jij
of de agent haar stopt, of als haar chat eindigt. Een sessie die 30 minuten gepauzeerd blijft zonder
dat iemand een stap zet, haar leest of haar in het paneel Debuggen toont, eindigt ook, met
een regel in haar chat die dat zegt. Zolang de eigen sessie van de agent leeft, telt zijn chat
niet als inactief, dus wordt de agent er niet onder vandaan losgelaten.

## Toetsenbordoverzicht

De ADE gebruikt je [sneltoetsenschema](/docs/keymaps). De sneltoetsen hieronder zijn die van het CUA-schema
(Ctrl wordt ⌘ op een Mac) en het Emacs-schema; de schema's IntelliJ IDEA, VS Code en
Sublime Text komen overeen met CUA, behalve waar vermeld.

| Actie | Opdracht | CUA | Mac | Emacs |
| --- | --- | --- | --- | --- |
| De ADE openen / IDE-venster tonen | `window.openAde` | `Ctrl+Alt+A` | `⌥⌘A` | `C-x 5 a` |
| Nieuwe sessie | `agent.newSession` | `Ctrl+Shift+N` of `Ctrl+Shift+U` (IntelliJ IDEA: `Ctrl+Alt+J`) | `⇧⌘U` | `C-S-n` of `C-S-u` |
| Focus naar het invoerveld | `agent.focusChat` | `Ctrl+Shift+J` | `⇧⌘J` | `C-S-j` |
| De zijbalk tonen of verbergen | `agent.toggleChats` | `Ctrl+Shift+.` | `⇧⌘.` | `C-S-.` |
| Vorige / volgende sessie | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Volgend / vorig gebied | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Opdrachtpalet | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Alle toetsen, in een lijst | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Volgende sessie die op je wacht | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Eerste tot negende sessie in de lijst | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
| Paneel Diff, Plan, Terminal, Bestanden, Uitvoeren, Problemen, PR, Voorbeeld, Geschiedenis, Git | `tool.adeDiff` … `tool.adeGit` | `Ctrl+Alt+1` … `9`, `0` | `⌥⌘1` … `9`, `0` | `C-M-1` … `9`, `0` |
| Eenmaal toestaan | `agent.permission.allow` | `Ctrl+Alt+Y` | `⌥⌘Y` | `C-M-y` |
| Toestaan voor deze sessie | `agent.permission.allowAlways` | `Ctrl+Alt+Shift+Y` | `⌥⇧⌘Y` | `C-M-S-y` |
| Weigeren | `agent.permission.reject` | `Ctrl+Alt+X` | `⌥⌘X` | `C-M-x` |
| Markeren als gelezen of ongelezen | `ade.toggleUnread` | `Ctrl+Alt+U` | `⌥⌘U` | `C-M-u` |
| Vastzetten of losmaken | `ade.togglePin` | `Ctrl+Alt+Shift+P` | `⌥⇧⌘P` | `C-M-S-p` |
| Archiveren | `ade.archiveSession` | `Ctrl+Alt+Shift+A` | `⌥⇧⌘A` | `C-M-S-a` |
| De gesplitste weergave openen of sluiten | `ade.toggleSplit` | `Ctrl+Alt+\` | `⌥⌘\` | `C-M-\` |
| De modus kiezen | `agent.selectMode` | `Ctrl+Alt+.` | `⌥⌘.` | `C-M-.` |
| Volgende modus | `ade.cycleMode` | `Ctrl+Alt+Shift+M` | `⌥⇧⌘M` | `C-M-S-m` |
| Het plan uitvoeren | `ade.plan.implement` | `Ctrl+Alt+Shift+I` | `⌥⇧⌘I` | `C-M-S-i` |
| Het plan afwijzen | `ade.plan.reject` | `Ctrl+Alt+Shift+X` | `⌥⇧⌘X` | `C-M-S-x` |
| Zoeken in het transcript | `ade.transcript.find` | `Ctrl+F` | `⌘F` | `C-s` |
| Sessies doorzoeken | `ade.searchSessions` | `Ctrl+Shift+F` | `⇧⌘F` | `C-S-f` |

In het Sublime Text-schema op Linux en Windows zijn vorige en volgende sessie
`Ctrl+Alt+Shift+[` en `]`. Het palet van het IntelliJ IDEA-schema is
`Ctrl+Shift+A`, en dat van VS Code opent ook met F1. In het IntelliJ IDEA-schema op
een Mac blijven `⌘1` … `⌘9` zijn toolvensters, dus de sessies zijn `⌃1` … `⌃9`.

In de ADE toont de toets die in de editor commentaar aan- of uitzet (`Ctrl+/`, of `M-;`
in Emacs) in plaats daarvan elke toets van het venster: het opdrachtpalet, met
alleen de opdrachten die een toets hebben. De toetsen voor Zoeken en Zoeken in bestanden van je
sneltoetsenschema zoeken in het transcript en doorzoeken de sessies, overal in het venster.
De tooltips van de chips voor modus en model van het invoerveld en van **Versturen** noemen hun
toetsen, en de menu's van de chips openen naar boven, over het transcript. Deze toetsen doen niets in een IDE-venster,
waar de opdracht er niet is: de toets gaat door naar wat de focus heeft.
**Sessie → Beurt stoppen** heeft geen eigen sneltoets; Esc in het invoerveld stopt de beurt.
In de viewer van Bestanden is `Ctrl+L` (`⌘L`) altijd **Citeren**, ook in de sneltoetsenschema's
die er iets anders aan koppelen (Regel selecteren in VS Code en Sublime Text,
recenter in Emacs); elders in het venster houdt hij de betekenis uit je sneltoetsenschema.

Toetsen in een lijst of veld met de focus:

| Waar | Toetsen |
| --- | --- |
| Sessielijst | Enter opent, F2 hernoemt, Delete (`⌘⌫` op een Mac) archiveert (verwijdert een gearchiveerde sessie), ↑ ↓ slaan de koppen over, typen gaat naar het filter en Backspace bewerkt het, Shift+F10 of de Menu-toets opent het rijmenu |
| Invoerveld | Enter verstuurt (zet in de wachtrij terwijl een beurt loopt), Shift+Enter voegt een regel toe, Esc stopt (en pauzeert de wachtrij), `@` vermeldingen, `/` opdrachten, ↑ ↓ eerdere prompts |
| Paneel Diff | K behoudt, U maakt ongedaan, Alt+↓ / Alt+↑ volgend / vorig blok, Alt+Shift+↓ / Alt+Shift+↑ volgend / vorig bestand, F gaat naar een bestand, H toont de geschiedenis van het bestand per beurt, Enter opent in de IDE |
| Transcript | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter of Space opent een toolaanroep of de miniatuur van een afbeelding; Alt+↑ / Alt+↓ gaan naar de vorige / volgende kaart, de Menu-toets opent zijn menu, Esc laat los; Ctrl+Shift+↑ / Ctrl+Shift+↓ (⌘↑ / ⌘↓) springen naar de vorige / volgende prompt; Ctrl+F (de zoektoets van je schema) zoekt erin |
| Afbeeldingsviewer | Ctrl+C kopieert de afbeelding, Ctrl+S slaat haar op, Esc sluit |
| Verzoek boven het invoerveld | Enter in het lege invoerveld staat eenmaal toe, tekst en Enter weigert met die reden; op het vak kiezen ← →, Enter antwoordt, Esc weigert, ↑ ↓ lopen door de wachtende verzoeken |
| Dialoog Nieuwe sessie | Space of Enter zet de schakelaar **Eigen worktree** om |
| Paneel Geschiedenis | ↑ ↓ lopen door de prompts (Deze sessie), Enter toont de prompt of opent het artefact, ↓ in het filter gaat naar de lijst, Esc wist het filter |
| Viewer van Bestanden | `Ctrl+L` (`⌘L`) citeert de selectie in het invoerveld, Ctrl+klik (⌘-klik) gaat naar de definitie, de toetsen van je sneltoetsenschema voor Ga naar definitie, Verwijzingen zoeken, Documentatie tonen en Terug werken op de cursor; in de lijst met verwijzingen toont Enter de plaats, Esc sluit de lijst |

## Wat een IDE-venster nodig heeft

De ADE is voor het draaien en nakijken van agents. Gebruik hiervoor een IDE-venster
(**IDE-venster tonen**):

- **Zelf bestanden bewerken.** Het paneel Bestanden en het paneel Diff lezen alleen en
  behouden of maken ongedaan; elke **Openen in IDE** gaat naar een IDE-venster.
- **Instellingen**, inclusief sneltoetsenschema's en de altijd toegestane verzoeken. **Beeld →
  Instellingen…** opent de Instellingen van een IDE-venster op **AI-agent → ADE-sessies**.
  Zonder geopend IDE-venster biedt het meteen de eigen instellingen van de ADE aan (**ADE:
  Instelling wijzigen…**: de meldingen, automatisch doorgaan, wakker houden, het
  branchvoorvoegsel van een nieuwe worktree en archiveren bij een merge), met een
  link die een IDE-venster op alle Instellingen opent. Een paar andere staan ook in
  het opdrachtpalet van de ADE, onder de namen van de IDE, zodat ze werken zonder geopend
  IDE-venster: **Agent: De agent de tools van Editora geven** (de tools van Editora voor de
  agents van de sessies), **Agent: De agent vragen
  de tools van Editora te verkiezen**, en **Thema: App-thema instellen…**, **Thema:
  Editorthema instellen…** en **Thema: Gebruikersthema's opnieuw laden**. Een nieuwe sessie volgt een
  schakelaar meteen. Een draaiende sessie krijgt de tools, of de voorkeur, als haar
  agent opnieuw start; uitgezet bereiken de tools geen sessie meer die daarna start.
- **De tools van de agent die alleen met een venster bestaan.** Een sessie zonder IDE-venster op haar map
  kan lezen, zoeken, bewerken, Git, de taalservers, de lokale geschiedenis en reviewopmerkingen
  gebruiken, tests uitvoeren en [ze debuggen](#the-agent-debugs-a-test), maar krijgt de Spring Boot-tools,
  bewerkingsvoorstellen of het tonen van een bestand niet aangeboden. Open de map in een IDE-venster om
  de agent die te geven.
- **Programmaruns en testresultaten voor een map die een IDE-venster open heeft.** De
  testresultaten van het paneel Uitvoeren en het paneel Problemen tonen alleen wat zonder
  venster draait; het onderdeel Draait van het paneel Uitvoeren toont ook de eigen runs van het venster.
- **Uitvoerconfiguraties voor Java, Spring Boot en gecompileerde talen**, en elke
  uitvoerconfiguratie op een deployment, in een terminal of met een stap vóór het starten,
  draaien in een IDE-venster. **Starten** in het paneel Uitvoeren draait die voor shell, Make, npm,
  Node.js en Python zelf, en start de andere in het IDE-venster op
  de map, en opent er een als er geen is.

De eigen tools van Editora hebben geen IDE-venster en geen MCP-instelling nodig: de agent van een sessie
krijgt ze (diagnostiek, definities en verwijzingen, testresultaten, lokale
geschiedenis), en een zoekopdracht of vraag die geen bestand noemt, gaat over de map van de
sessie. Met de [MCP-server](/docs/mcp) uit in Instellingen draait de server nog steeds
voor de sessies van de ADE, maar alleen zij kunnen hem aanroepen: de agent van elke sessie heeft een
eigen sleutel, en zijn aanroepen blijven in zijn eigen map. Je andere MCP-clients
hebben de instelling aan nodig, zoals voorheen.

## De agent debugt een test

De agent van een sessie kan een mislukte test in de debugger uitvoeren om te zien waarom hij
mislukt, zonder geopend IDE-venster: Java-tests (Maven of Gradle), Python-tests
(pytest of unittest) en Node-tests (`node --test`). Hij gebruikt dezelfde tools als
in een IDE-venster: **debug_test** voert de test uit met de breakpoints die hij kiest
en krijgt terug waar hij stopte (de call stack en de variabelen), daarna
**evaluate**, **debug_step**, **debug_state** en **debug_stop**, en
**breakpoints** toont, zet en verwijdert breakpoints. De Editora-agent heeft
ze ingebouwd; Claude Code, Codex en andere agents krijgen ze van de
[MCP-server](/docs/mcp#debugging) van Editora.

- **Je wordt eerst gevraagd.** Een debugrun starten vraagt het, en dat geldt ook voor elke
  expressie die de agent evalueert, omdat die code in het programma kan uitvoeren. Stappen,
  stoppen en breakpoints vragen niets. In de modus Plan leest de agent alleen.
- **Breakpoints zijn van jou.** De breakpoints van de agent komen in dezelfde lijst als
  die je in een IDE-venster zet: ze verschijnen in de marge ervan, en die van jou stoppen
  ook de run van de agent.
- **De sessie gaat door na de beurt,** tot de agent of jij haar stopt, zodat de
  agent haar in de volgende beurt opnieuw kan lezen. Elke map draait hoogstens vier
  debugsessies en Editora acht; een start daarboven wordt geweigerd, en er wordt niets
  gestopt om ruimte te maken.
- **Met een IDE-venster op de map** debugt de agent in dat venster: de
  run verschijnt in zijn venster Debuggen, waar je kunt stappen of haar kunt overnemen. Zolang een
  debugsessie die de ADE startte nog op de map loopt, blijven de aanroepen van de agent
  in de ADE tot ze eindigt. Een IDE-venster op de hoofdcheckout neemt de
  worktree van een sessie niet over.

Je volgt en stuurt de sessie van de agent in het [paneel Debuggen](#debug).

## Nog niet beschikbaar

De ADE is alfa. Dit komt nog:

- branchblokken die tussen sessies behouden blijven.

## Probleemoplossing

**Er gebeurt niets als ik een sessie open of er iets naar stuur.** De statusbalk zegt *AI
staat uit, dus er kan geen agent draaien*: druk op **AI inschakelen** ernaast, of zet
**AI inschakelen** en de **AI-agent** aan in [Instellingen → AI](/docs/ai#turning-it-on)
vanuit een IDE-venster.

**De agent startte niet: de map is niet vertrouwd.** Je weigerde de vertrouwensvraag.
Open de sessie opnieuw en vertrouw de map, of vertrouw hem in
[Vertrouwde mappen](/docs/trusted-folders).

**De IDE zegt dat de chat „Loopt al ergens anders”.** De ADE (of een ander
IDE-venster) draait die chat, en Editora haalde hem naar voren in plaats van
een tweede agent te starten. Gebruik hem daar, of stop hem daar eerst.

**Een hervatte sessie toont geen eerdere beurten.** De sessie is gestart voordat
Editora transcriptlogs bijhield, en haar agent stuurt het oude gesprek niet
terug als een sessie wordt hervat. Nieuwe prompts werken nog, en de agent heeft zijn
context nog.

**De worktree kon niet worden gemaakt.** Lees het rode bericht in de statusbalk of
**Beeld → Berichtenlog**: een basis die geen branch noemt, een repository zonder
commit, of een branchnaam die al in gebruik is. Corrigeer het veld en begin opnieuw, of
kies **Starten zonder worktree**.

**Ongedaan maken in het paneel Diff deed niets.** Het bestand is veranderd sinds het paneel het las.
De statusbalk zegt dat; bekijk het blok opnieuw, of gebruik **Diff: Vernieuwen**.

**De getoonde toetsen zijn Emacs-toetsen.** Editora begint met het Emacs-sneltoetsenschema tot
je een ander kiest op de Welkomstpagina van de IDE of in **Instellingen → Sneltoetsenschema's**. Als
de ADE het enige venster is, open dan een IDE-venster (`C-x 5 a`) om er een te kiezen.

**Het venster is leeg tot ik klik (Windows).** Eén keer gezien toen een ander venster
de ADE bedekte terwijl die startte. Klik op het venster; als het weer gebeurt,
[meld het](/docs/troubleshooting) dan.
