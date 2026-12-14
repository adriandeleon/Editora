---
title: ADE (agentsessies)
description: "Een tweede Editora-venster rond agentsessies: een lijst met chats over projecten heen, elk in een eigen Git-worktree, met het plan, de diff, de terminal, de bestanden, de tests en de problemen naast het transcript."
source: d716d48ffda0
---

De **ADE** (agentic development environment, een agentische ontwikkelomgeving) is een tweede soort
Editora-venster, gemaakt om codeeragents te laten draaien. Waar het IDE-venster rond je bestanden
is gebouwd, is de ADE gebouwd rond **sessies**: één lijst met agentchats over al je projecten heen,
het transcript van de geopende chat in het midden, en één zijpaneel met wat die chat doet: zijn
plan, zijn wijzigingen, een terminal in zijn map, zijn tests en zijn problemen.

De ADE draait dezelfde agents als het paneel [AI-agent](/docs/ai#ai-agent), in dezelfde
Editora, met dezelfde chats. Hij is **alfa**: de koptekst zegt het, en wat onder
[Nog niet beschikbaar](#not-there-yet) staat, komt nog.

## Wanneer gebruik je hem

| Gebruik het paneel AI-agent in een IDE-venster als… | Gebruik de ADE als… |
| --- | --- |
| je zelf aan de code werkt en de agent ernaast om hulp vraagt | de agent het werk doet en jij kijkt, antwoordt en nakijkt |
| één chat tegelijk genoeg is | meerdere chats tegelijk lopen, in één project of in meerdere |
| je de bewerkingen van de agent meteen in je geopende buffers wilt | elke chat op een eigen branch moet werken, weg van je bestanden |
| je de debugger, de Spring-tools of bewerkingsvoorstellen in de chat nodig hebt | je vooral transcripts leest, goedkeuringen beantwoordt en blokken behoudt of ongedaan maakt |

Je kunt beide gebruiken. Een chat die in het ene is gestart, verschijnt in het andere, en een
bestand openen vanuit de ADE brengt je naar een IDE-venster.

## Voordat je begint

De ADE draait de agent die je voor het paneel AI-agent hebt ingesteld:

1. Zet AI en de AI-agent aan. Beide staan uit in een nieuwe Editora. Zolang ze uit staan,
   tonen het lege venster van de ADE en de dialoog **Nieuwe sessie** **AI staat uit in
   Editora** met een knop **AI inschakelen**, die beide aanzet, zoals
   **AI inschakelen** en **AI-agent inschakelen** in **Instellingen → AI** dat doen (zie
   [Aanzetten](/docs/ai#turning-it-on)). De agent is een programma op je
   computer: hij stuurt je prompts, en de bestanden die hij leest, naar zijn provider
   (Anthropic, voor Claude Code). **Starten** blijft uitgeschakeld tot AI aan staat.
2. Installeer een ACP-agent en controleer de opdracht ervan onder **Instellingen → AI-agent**.
   Het lege venster van de ADE toont de agents die hij op deze computer heeft gevonden.

Als AI later wordt uitgezet, zegt het openen van of versturen naar een chat *AI staat uit, dus er kan geen
agent draaien*, met **AI inschakelen** ernaast.

Als de ADE het eerste venster is dat Editora ooit opent, vraagt zijn lege venster ook
welke toetsen je vingers kennen, zoals de Welkomstpagina van de IDE doet: kies een sneltoetsenschema, of
houd het schema dat er al is.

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
chat die je open hebt (zijn worktree, als hij er een heeft); zonder geopende chat op het
project van de ADE als [Projecten](/docs/workspace) aan staan, anders het IDE-venster dat je
het laatst gebruikte, anders een nieuw. **Venster → IDE-venster op het project tonen** opent
in plaats daarvan het project van de chat, niet zijn worktree.

Een worktree opent in de IDE als tijdelijk project: hij wordt niet aan je lijst
Projecten toegevoegd, en wordt vergeten als zijn IDE-venster sluit. Een project dat je
al voor die map had, is het project dat wordt gebruikt, en het blijft.

### Hoe de twee vensters samenhangen

- **Eén lijst met chats.** De zijbalk van de ADE en de lijst
  [Chats](/docs/ai#chats) van het IDE-paneel zijn dezelfde lijst. Een chat die in de een wordt toegevoegd, hernoemd,
  gearchiveerd of verwijderd, verschijnt meteen zo in de ander.
- **Eén agent per chat.** Een chat die een IDE-venster draait, verschijnt live in de ADE:
  beide tonen hetzelfde transcript, en een prompt die in een van beide wordt getypt, gaat naar dezelfde
  agent. Als je in de IDE een chat heropent die de ADE draait, komt de ADE naar voren
  op die chat in plaats van dat er een tweede agent start.
- **Bestanden openen in de IDE.** Een bestandslink in het transcript, en **Openen in IDE**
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
  ADE open vraagt het alleen iets als er iets draait. De ADE sluiten terwijl chats
  bezig zijn, vraagt eerst (**Sluiten en stoppen**), en een werkende sessie archiveren
  ook (**Archiveren en stoppen**); de chats blijven in de lijst.

De ADE onthoudt zijn grootte, plaats, kolombreedtes en het zijpaneel dat je open
liet.

## Het venster

![Het ADE-venster: de zijbalk Sessies toont vijf chats onder Editora en web, één bezig, één die op je wacht en drie klaar; het transcript toont een beurt aan het werk, met toolrijen, het antwoord van de agent en de takenlijst vastgezet boven het invoerveld; het paneel Plan rechts toont dezelfde vier taken, twee klaar](/screenshots/docs/ade-window.png "Vijf chats in twee projecten. De geopende werkt in een eigen worktree, met zijn plan ernaast.")

- **De sessiezijbalk** links toont je IDE-projecten, elk met zijn
  chats.
  **Venster → Chatlijst tonen/verbergen** (`Ctrl+Shift+.`) verbergt of toont hem.
- **Het transcript** in het midden toont de geopende chat, met de
  [sessiekop](#the-session-header) erboven en het invoerveld eronder.
  Met de [gesplitste weergave](#two-sessions-side-by-side) open toont het twee chats
  naast elkaar, elk met een eigen kop.
- **Het zijpaneel** rechts toont één paneel tegelijk, gekozen uit de
  strook knoppen aan de rechterrand van het venster.
- **De koptekst** draagt de menu's (Bestand, Sessie, Beeld, Venster), de titel,
  het label **Alfa** en **IDE-venster tonen**. Op een Mac staan de menu's in de
  menubalk van het systeem. De titel noemt de chat die je open hebt en zijn project
  (*hello — calc*, of *hello — Geen project*).
- **De statusbalk** toont links berichten, in oranje als een chat op je
  wacht en in rood bij een fout. **Beeld → Berichtenlog** bewaart ze allemaal.

**Beeld → Opdrachtpalet** (`Ctrl+Shift+P`, `⇧⌘P` op een Mac, `M-x` in Emacs)
toont de opdrachten van de ADE. `Alt+PgDn` en `Alt+PgUp` (`C-x o` en `C-x O` in
Emacs) verplaatsen de focus tussen de zijbalk, het transcript en het zijpaneel.

## Sessies

Een sessie is één agentchat: zijn transcript, zijn agent en de map waarin hij
werkt.

### Er een starten

Druk op **Nieuwe sessie** in de zijbalk, of op `Ctrl+Shift+N` (**Agent: Nieuwe
sessie**; `Ctrl+Alt+J` in het IntelliJ IDEA-sneltoetsenschema, `⇧⌘U` op een Mac).
`Ctrl+Shift+U` werkt ook, behalve in een tekstveld op Linux, waar de invoermethode
het gebruikt om een Unicode-teken te typen. De dialoog vraagt om:

- **Projectmap**: je IDE-projecten bij naam, in de volgorde van de zijbalk, daarna
  de andere mappen die je chats gebruiken, daarna **Geen** voor een privé, lege map
  die alleen deze chat gebruikt. **Andere map…** kiest een andere. De dialoog opent
  op het project van de rij waarop je in de zijbalk staat, of van de chat die je open
  hebt.
- **Eigen worktree**: of de chat een eigen Git-worktree krijgt (zie
  [Worktrees](#worktrees)). Alleen zichtbaar voor een map in een Git-repository.
- **Agent**: een van de agents die zijn ingesteld in **Instellingen → AI-agent**.
- **Model** en **Modus**: waarmee de agent begint. **Standaard van de agent** laat
  het aan de agent over; de andere keuzes zijn wat die agent aanbood de laatste keer dat
  hij in de ADE draaide (Vragen, Bewerken, Plan en Auto voor de Claude Code CLI, ook al
  daarvoor). Elk staat zoals je laatste nieuwe sessie met die agent het had. De
  agent wordt erin gezet voordat de eerste prompt hem bereikt, zodat een sessie
  die in Auto begint, bij zijn eerste beurt niet stopt om iets te vragen. Als de agent de
  keuze niet meer aanbiedt, begint de sessie in de standaard van de agent en zegt de
  statusbalk dat. Voordat een agent in de ADE heeft gedraaid, zegt een regel onder de twee
  rijen dat zijn modellen en modi daar verschijnen zodra hij een sessie heeft gestart.
- **Eerste prompt** (optioneel): verstuurd zodra de sessie begint.

![De dialoog Nieuwe sessie: Projectmap /home/ada/workspace/Editora, Eigen worktree aangezet met de branchnaam readme-badges afgetakt van master, Agent Claude Code, een eerste prompt, en de knoppen Annuleren en Starten](/screenshots/docs/ade-new-session.png "Een nieuwe chat in een eigen worktree, op agent/readme-badges.")

Druk op **Starten**. In een map die je niet hebt [vertrouwd](/docs/trusted-folders),
vraagt Editora je die eerst te vertrouwen, zoals de IDE doet; er start niets als je
weigert. Een chat zonder titel neemt er een uit zijn eerste prompt.

### De zijbalk

De zijbalk toont je IDE-projecten, dezelfde lijst als de projectwisselaar van de IDE,
elk met zijn chats. Van boven naar beneden:

- **Wacht op je**: elke chat die op je antwoord wacht, op een map die je nog niet hebt
  vertrouwd, of die mislukt is en nog niet bekeken, uit elk project, elk met de naam van
  zijn project. Deze groep is altijd open, zodat een ingeklapt project nooit een chat verbergt die
  op je wacht. Zodra je een mislukte chat hebt geopend, gaat hij terug onder zijn
  project met zijn ⊗. Projecten op een externe host worden niet getoond: de ADE draait
  zijn chats op deze computer.
- **Je projecten in gebruik**: die met chats, of met een geopend IDE-venster; het
  laatst gebruikte eerst. De kop van een project toont zijn naam, hoeveel chats
  het heeft, en een **+** die er een nieuwe sessie in start.
- **Alle projecten (N)**: je andere IDE-projecten, ingeklapt tot je de groep opent.
- **Andere mappen**: chats in een map die geen IDE-project is. **Toevoegen als
  project** op de kop van een map voegt hem toe aan de projecten van de IDE; Editora doet
  dat nooit uit zichzelf. Een project dat je in de IDE verwijdert, houdt zijn chats; ze
  verhuizen hierheen.
- **Geen project**: chats in een privémap.

Klap een kop in met zijn pijl, een dubbelklik, of `Left` en `Right`; Editora
onthoudt wat je inklapt. Klik met rechts op een kop voor **Nieuwe sessie hier**,
**Openen in IDE**, **Toevoegen als project** en **Inklappen**. Begin te typen in de lijst
om hem te filteren: het filter zoekt in chattitels, mappen, branches en
projectnamen, en opent elke kop terwijl je typt.

**Venster → ADE openen** in een IDE-venster opent de ADE op het project van dat venster,
met zijn nieuwste chat geselecteerd. De chatlijst van de IDE zegt hoeveel van de
chats van het project de ADE heeft (**2 in ADE**); klik erop om hetzelfde te doen.

In een groep komen vastgezette chats eerst, daarna de nieuwste. Elke rij toont de titel van de chat,
een tweede regel met **Vastgezet**, de branch, hoe lang geleden hij is gebruikt en de agent,
en aan het rechtereinde de pull request van de chat en zijn staat. Een vette titel betekent
dat er iets is gebeurd dat je nog niet hebt gezien.

Het pictogram vóór de rechterrand is de pull request van de chat, gevormd en gekleurd
naar zijn staat. Wijs het aan om *PR #12 · open · checks geslaagd* te lezen; klik erop om
het paneel PR voor die chat te tonen. Een chat zonder pull request toont er geen.

| Pictogram | Pull request |
| --- | --- |
| Pijl terug de basis in (groen) | Open |
| Puntjes waar de lijn komt (grijs) | Concept |
| Lijn die de basis in buigt (paars) | Gemerged |
| Kruis (rood) | Gesloten |
| Gestippelde omtrek (grijs) | Nog niet gelezen in dit venster: toon de chat één keer om hem te lezen |
| Vinkje-badge op het pictogram | Klaar om te mergen: klaar, en zijn worktreebranch heeft commits die zijn basisbranch niet heeft (een branchpictogram draagt de badge als er nog geen pull request is) |

De ADE leest alleen de pull request van de getoonde chat, dus het pictogram van een chat is wat de
forge zei toen je hem het laatst in dit venster bekeek. Een chat heeft één pull
request, dus er volgt geen aantal op het pictogram.

De stip aan het rechtereinde zegt wat de chat doet:

| Stip | Staat |
| --- | --- |
| Gevulde blauwe stip | Ongelezen: er is een beurt klaar die je nog niet hebt bekeken |
| Grijze ring | Bezig: er loopt een beurt |
| ! in een oranje stip | Wacht op jou: de agent vroeg om toestemming |
| × in een rode stip | Mislukt: de laatste beurt eindigde in een fout |
| (geen) | Inactief, gestopt, of klaar en gezien |

Elke staat heeft een eigen vorm, zodat je nooit de kleur nodig hebt om ze uit elkaar te houden,
en zijn tooltip en de uitgesproken tekst van de rij noemen hem. Als de aanwijzer boven een
rij staat, neemt **…** de plaats van de stip in: klik erop voor het menu van de rij (de Menu-toets of
Shift+F10 openen hetzelfde menu vanaf het toetsenbord). Als een chat op je begint te
wachten, zegt de statusbalk *„titel” wacht op je*.

**Sessie: Naar de volgende die op je wacht** (`Ctrl+Alt+W`) toont de volgende chat
die op je antwoord wacht, na de geselecteerde. Als je het verzoek van een chat beantwoordt
en hij niets meer vraagt, komt de volgende chat die op je wacht vanzelf naar voren;
zet dat uit in **Instellingen → AI-agent → ADE-sessies**. `Ctrl+1` tot
`Ctrl+9` tonen de eerste tot negende chat in de lijst zoals die wordt getoond.

### Meldingen

De ADE plaatst een bureaubladmelding als een chat die hij draait op je wacht,
zijn beurt afrondt, of mislukt. In **Instellingen → AI-agent → ADE-sessies** heeft elk van
de drie een eigen keuze: **Nooit**, **Als ik er niet naar kijk** (de
standaard: het ADE-venster staat niet vooraan, of toont een andere chat; een chat aan
een van beide kanten van de gesplitste weergave telt als getoond) of **Altijd**.
Een chat die een IDE-venster draait, meldt vanuit dat venster, zoals het paneel AI-agent
altijd al deed.

**Sessies filteren** bovenaan zoekt in titels, mappen en branches. Een
letter typen in de lijst gaat naar het filter. **Gearchiveerde tonen** schakelt de lijst om naar
je gearchiveerde chats.

### Openen en hervatten

Een chat selecteren toont zijn transcript maar start nooit zijn agent. Een chat waarvan de
agent hier niet draait, wordt alleen-lezen getoond uit zijn transcriptlog, onder een
regel met zijn titel en een knop **Openen**. **Openen** (of Enter) hervat hem,
wat het proces van de agent opnieuw start; hem een prompt sturen vanuit het
invoerveld eronder doet dat ook, en de prompt wordt verstuurd zodra de agent terug is. De hervatte
chat begint met wat zijn log toonde. Een agent die bij het hervatten het oude gesprek
terugstuurt, toont in plaats daarvan dat.

Elke chat die in de ADE is gestart, schrijft wat zijn transcript toont naar een log in je
Editora-map, `sessions/<id>.jsonl`, alleen door jou leesbaar. API-sleutels,
omgevingsvariabelen met een geheime naam en bekende tokenformaten worden verborgen
voordat er iets wordt geschreven. De chat verwijderen verwijdert zijn log. Een chat van
voordat Editora logs bijhield, toont alleen zijn titel en **Openen**.

### Zoeken in chats

**Zoeken in transcript** (`Ctrl+F` in het transcript, de zoektoets van je sneltoetsenschema, of
**Sessie → Plan en beurt → Zoeken in transcript…**)
opent de zoekbalk boven het getoonde transcript, ook dat van een gesloten chat: Enter en
Shift+Enter lopen door de treffers, en het item dat er een bevat, wordt
in beeld gescrold en gemarkeerd.

**Sessies doorzoeken** (**Sessie → Sessies doorzoeken…**) vraagt om woorden en zoekt ze in
het log van elke chat, gearchiveerde inbegrepen, zonder een agent te starten. De
gevonden plaatsen worden getoond met hun chat en de woorden eromheen; een ervan kiezen
toont die chat met de zoekbalk open op de woorden.

**Agent: Volgende chat** en **Agent: Vorige chat** (`Ctrl+Shift+]` en
`Ctrl+Shift+[`) lopen door de lijst.

Zolang er een chat bezig is, houdt Editora de computer uit de slaapstand, zodat een
lange beurt niet wordt afgebroken.

### Inactieve sessies

De agent van een chat is een programma dat op je computer draait, en een aantal ervan gebruikt
veel geheugen. Dus als niemand een chat tien minuten heeft gebruikt — geen beurt
die loopt, geen toestemmingskaart, plan of subagent die wacht, en hij staat niet op het scherm — stopt Editora
zijn agent. De chat houdt zijn transcript en zijn plaats in de zijbalk, en zijn
staat verandert niet: een inactieve chat is geen mislukte. Het transcript zegt
dat de agent is gestopt.

De chat openen (**Openen**, of Enter in de lijst) of hem een prompt sturen
hervat hem. Tijdens het hervatten staat bij de naam van de agent onder het invoerveld
*wordt hervat…*, en de statusbalk zegt hetzelfde; een prompt die je stuurde, wordt verstuurd zodra de
agent terug is.

Editora houdt ook hoogstens zes agents tegelijk aan de gang in een ADE-venster. Als
er nog een start, geeft de chat die het langst geleden is gebruikt en die inactief is en niet op het scherm staat,
als eerste zijn agent op. Een chat die bezig is of op je wacht, wordt nooit
gestopt, dus er kunnen er meer dan zes draaien zolang ze bezig zijn. De Editora-agent draait
binnen Editora en telt niet mee.

### Twee sessies naast elkaar

**Sessie: Gesplitste weergave in-/uitschakelen** opent een tweede kant in de middelste kolom,
naast de chat die je open hebt. Elke kant heeft een eigen transcript, een eigen eindvak
en een eigen invoerveld, zodat je de ene agent kunt zien werken terwijl je de
andere antwoordt.

- Eén kant heeft de focus: een strook erboven toont een gevulde stip, zegt
  *(actief)* en heeft een zwaardere bovenrand. De strook van de andere kant toont een holle
  stip.
- Klikken in een kant, of het toetsenbord erin bewegen, geeft hem de focus.
- Een chat selecteren in de zijbalk toont hem aan de kant met de focus, en het zijpaneel
  volgt de chat van die kant.
- Een chat staat maar aan één kant: de chat kiezen die de andere kant toont, verplaatst
  in plaats daarvan de focus daarheen.
- `Alt+PgDn` en `Alt+PgUp` (`C-x o` en `C-x O` in Emacs) bezoeken beide kanten.
- **Sessie: Gesplitste weergave in-/uitschakelen** opnieuw sluit de kant zonder focus.

Elke kant houdt ruimte voor zijn transcript en zijn hele invoerveld, Versturen en de
chips voor model en modus inbegrepen: de splitsing openen maakt het zijpaneel smaller, en
als dat niet genoeg is (zoals bij de standaardgrootte van het venster), verbergt hij het en zegt hij
dat. De knop in de strook toont het weer. De splitsing sluiten geeft het paneel zijn
breedte terug.

De ADE onthoudt de splitsing, de chats aan elke kant en waar de scheidingslijn staat,
en opent er de volgende keer mee. Met de splitsing gesloten opent hij met de
chat die je open had.

### Hernoemen, vastzetten, archiveren, verwijderen

Klik met rechts op een chat, of gebruik het menu **Sessie**, dat werkt op de chat die
in de lijst is geselecteerd:

| Actie | Opdracht | In de lijst |
| --- | --- | --- |
| Hernoemen | **Sessie: Hernoemen…** | F2 |
| Vastzetten of losmaken | **Sessie: Vastzetten of losmaken** | |
| Markeren als gelezen, of als ongelezen om erop terug te komen | **Sessie: Markeren als gelezen of ongelezen** | |
| Archiveren: de agent stopt en de chat verlaat de lijst | **Sessie: Archiveren** | Delete of Backspace |
| Een gearchiveerde chat terughalen | **Sessie: Archiveren**, of **Terughalen** in zijn menu | |
| Uit de lijst verwijderen, na een vraag | **Sessie: Verwijderen…** | Delete of Backspace op een gearchiveerde chat |

Archiveren biedt **Ongedaan maken** in de statusbalk. Verwijderen kan niet ongedaan worden gemaakt; de
eigen sessiebestanden van de agent blijven waar de agent ze bewaart. Als de chat een
worktree heeft, vraagt archiveren of verwijderen ook naar de worktree (zie
[Een worktree verwijderen](#removing-a-worktree)).

## Worktrees

Op een project in een Git-repository werkt een nieuwe sessie standaard in een **eigen
Git-worktree**: een aparte checkout van de repository, op een nieuwe branch,
zodat de wijzigingen van de agent wegblijven van je werkkopie en van andere chats.

In de dialoog Nieuwe sessie:

- **Eigen worktree** is de schakelaar. De eerste sessie van een project heeft hem aan; daarna
  begint hij zoals de laatste sessie van het project hem achterliet.
- **Naam van de branch** volgt op een vast voorvoegsel `agent/`. Laat hem leeg en de
  branch krijgt een naam uit de eerste prompt (`agent/fix-login`, daarna
  `agent/fix-login-2` als die bezet is). Een naam die je typt en die een branch al
  heeft, wordt geweigerd.
- **Basisbranch** (na **vanaf**) is waar de branch begint. Leeg betekent de
  branch die je project heeft uitgecheckt; je kunt een andere branch of een commit typen.

De map van de worktree wordt **naast de repository** gemaakt, met de naam
`<repository>-agent-<name>`, op dezelfde plek die de
[worktree-chats](/docs/ai#chats-in-worktrees-of-their-own) van de IDE gebruiken. De chat staat
onder zijn project, en zijn rij toont de branch. De worktree is
vertrouwd als het project dat is.

De worktree begint bij de laatste commit. Als je project niet-gecommitte
wijzigingen heeft, zegt de eerste regel van de chat hoeveel hij er niet heeft en waar ze
blijven.

Als de worktree niet kan worden gemaakt (de basis is geen branch of commit, de
repository heeft nog geen commit, de naam is bezet, of Git mislukt), zegt de statusbalk
waarom, in rood, en start er niets tot je **Starten zonder
worktree** kiest, wat dezelfde chat in de projectmap start.

Zet **Eigen worktree** uit om de agent in de projectmap zelf te laten werken.

### Een worktree verwijderen

Als je een chat met een worktree archiveert of verwijdert, controleert Editora wat de
worktree bevat en vraagt het. **Annuleren** is altijd de standaard.

- **Niets te verliezen** (geen niet-gecommitte wijzigingen, geen commits die alleen op zijn branch staan):
  **Worktree verwijderen** verwijdert de map en zijn branch.
- **Hij bevat werk**: de vraag noemt de map en de branch en zegt wat er
  zou verdwijnen — niet-gecommitte wijzigingen, commits die geen remote heeft, of beide. **Worktree
  wissen** verwijdert de map en, daarmee, de niet-gecommitte wijzigingen. Een
  branch met eigen commits blijft altijd bewaard.

Hoe dan ook noemt de vraag ook de genegeerde bestanden van de worktree (zoals
`.env`), omdat die met de map meegaan.

Antwoord nee en de worktree blijft. Ongedaan maken van een archivering haalt de chat terug, en
houdt de worktree als je ongedaan maakt voordat je antwoordt; een worktree die dan al is verwijderd,
blijft verwijderd. Voordat hij verdwijnt, bewaart Editora de staat van de worktree, en de
chat opnieuw openen maakt de worktree daaruit opnieuw. Als zijn branch intussen verder was gegaan,
komt de worktree terug waar hij was, op een losgekoppelde HEAD (detached HEAD), en
biedt de statusbalk aan de branch uit te checken.

Als de projectmap nog niet is vertrouwd, vraagt de eerste chat in een worktree
één keer of het project en zijn agentworktrees moeten worden vertrouwd; de worktrees die
later worden gemaakt, vragen niets.

### De sessiekop

Een regel boven het transcript zegt waar de chat werkt:

- **In een worktree**: het project, de basisbranch → de branch van de worktree, en
  **+N −M**, de regels toegevoegd en verwijderd tegenover de basis, niet-gecommitte wijzigingen
  inbegrepen. De getallen volgen de bewerkingen van de agent, een moment nadat die tot rust komen.
- **In de projectmap**: het project en zijn branch.

Klik op de branch om die map in een IDE-venster te openen. **Reviewen** toont de
wijzigingen van de chat in het [paneel Diff](#diff). Het menu **Branch** bevat de wegen
terug en Overdragen, hieronder. Als de chat een pull request heeft, staat zijn
[banner](#pr) net onder deze regel.

Na een squash of cherry-pick tellen de getallen alleen wat sindsdien veranderde: het
gesquashte werk zit al in de basis. Een opdracht die nu niet kan werken, is
grijs in de menu's en het palet, en zijn tooltip zegt waarom. Als de regel
smal is, zoals in de gesplitste weergave, blijven de branch en het menu **Branch**; de
rest maakt plaats, en **Reviewen** verhuist naar het menu.

### Het werk terughalen

Op een chat in een worktree brengt het menu **Branch** (en de opdrachten **Sessie** met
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
de vraag zegt dat, en **Branch pushen…** noemt ze. Geen van deze draait
terwijl de beurt van de agent loopt, en als de worktree verandert terwijl de vraag
openstaat, landt er niets: kijk opnieuw en voer het opnieuw uit.

Er blijft nooit iets half gemerged achter. Als de merge of een commit een conflict zou geven, of
de map waar de basis is uitgecheckt niet-gecommitte wijzigingen in dezelfde
bestanden heeft, zegt Editora waarom en verandert het niets: merge eerst de basis in de branch
(of vraag de agent dat te doen), of commit die wijzigingen daar.

Na een merge zegt de kop **Gemerged in** de basis, en biedt de statusbalk
**Archiveren en worktree verwijderen…** aan.

### Overdragen

Een chat kan verhuizen tussen de projectmap en een worktree, in beide richtingen, en daar
verdergaan met hetzelfde gesprek:

- **Overdragen aan worktree…**, op een chat in de projectmap, maakt een
  worktree en neemt de niet-gecommitte wijzigingen van het project mee. De projectmap
  blijft schoon achter.
- **Overdragen aan projectmap…**, op een chat in een worktree, brengt de
  commits en wijzigingen van de worktree terug naar de projectmap als niet-gecommitte
  wijzigingen, zodat jij ze kunt nakijken en committen. De projectmap moet schoon zijn, en
  de wijzigingen mogen er niet mee conflicteren; anders verhuist er niets en zegt de
  statusbalk waarom. De worktree blijft tot je hem verwijdert.

Een chat verhuist alleen tussen beurten, en alleen als geen IDE-venster niet-opgeslagen bestanden heeft
in de map die hij verlaat. Een chat met een andere agent dan de Editora-agent kan
alleen verhuizen vóór zijn eerste prompt: zulke agents houden hun sessie in de map
waarin ze begonnen.

## Het invoerveld

Het promptvak onder het transcript:

| Toets | Doet |
| --- | --- |
| Enter | De prompt versturen (**Versturen**); terwijl een beurt loopt, in de wachtrij zetten |
| Shift+Enter | Een nieuwe regel |
| Esc | De lopende beurt stoppen (**Stoppen**) |
| `@` | Een bestand, een symbool of de Git-wijzigingen noemen |
| `/` | De eigen opdrachten van de agent |
| ↑ / ↓ | Je eerdere prompts in deze chat (in een leeg veld) |

`Ctrl+Shift+J` (**Agent: Naar de chat**) zet de focus in het invoerveld vanaf
elke plek in het venster. Als de chat in een IDE-venster draait, zegt het invoerveld
dat, en wat je verstuurt, gaat naar de agent van dat venster.

Als de rij onder het promptvak kort is, bijvoorbeeld met een zijpaneel open
of in een kant van de gesplitste weergave, toont **📎 Bestanden bijvoegen** alleen zijn paperclip. Als er
nog minder ruimte is, wordt de naam van de agent verborgen; de rij van de chat in de zijbalk
noemt zijn agent nog steeds. De kiezers voor model en modus en **Versturen** blijven heel.

### Vermeldingen, bijlagen en opdrachten

Zoals in het agentpaneel van de IDE:

- Typ `@` om een van de bestanden of symbolen van de chatmap te noemen, of zijn
  Git-wijzigingen; de agent krijgt wat je noemt bij de prompt. De eerste `@` in een
  map leest die in, dus een grote map duurt even.
- Klik op 📎, plak bestanden of een afbeelding, of sleep bestanden op het veld om ze bij te voegen.
  Elk verschijnt als chip boven het veld; × of Backspace in een leeg veld haalt hem
  weg. De prompt in het transcript zegt wat erbij zat.
- Typ `/` voor de eigen opdrachten van de agent (bijvoorbeeld `/compact` van Claude Code).
- ↑ in een leeg veld haalt je eerdere prompts in deze chat terug.

### De wachtrij

Verstuur terwijl de agent werkt en de prompt wacht in een wachtrij boven het veld; hij
gaat als de beurt eindigt, één tegelijk, op volgorde. Elke prompt in de wachtrij heeft
**Nu verzenden** (de beurt stoppen en deze eerst versturen), **Bewerken** (terug in het
veld) en **Verwijderen**. Als de agent gestopt is, wacht de wachtrij op jou: **Nu
verzenden** zet de prompt terug in het veld en start de agent opnieuw, en Enter
verstuurt hem.

### Context en gebruik

Naast **Versturen** toont een meter hoeveel van het contextvenster van de agent de chat
gebruikt, oranje vanaf 80 % en rood vanaf 95 %; zijn tooltip heeft de tokens en wat
de sessie kostte, als de agent dat zegt.

### Modus en model

Naast **Versturen** tonen twee chips het **model** en de **modus** van de sessie. De modus
zegt hoe ver de agent mag gaan zonder te vragen: voor Claude Code vraagt **Vragen** het
voor elke wijziging en opdracht, wijzigt **Bewerken** bestanden zonder te vragen,
kijkt en plant **Plan** alleen, en beslist **Auto** zelf over elke toestemming.
Andere agents tonen hun eigen modi en modellen. Klik op een chip, of ga er met Tab naartoe en
druk op Space, om een andere te kiezen; de chip volgt als de agent uit zichzelf
wisselt (bijvoorbeeld nadat je een plan hebt goedgekeurd).

- **Modus kiezen** (`Ctrl+Alt+.`, `⌥⌘.` op een Mac) en **Model kiezen** openen dezelfde
  keuzes in een kiezer; **Volgende modus** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) gaat naar
  de volgende modus, zoals Shift+Tab in Claude Code doet. Ze staan in **Sessie → Modus
  en model**. Shift+Tab zelf zet de focus nog steeds terug.
- Een modus die goedkeuringsvragen overslaat (Auto, bypass) is oranje met ⚠: de
  agent handelt zonder het je te vragen.
- Als de agent een redeneerniveau aanbiedt, kiest een derde chip, **inspanning**, het.
- Een modus of model dat de agent gebruikt maar niet toont, verschijnt als dat van de agent zelf.
- Elke sessie houdt een eigen modus en model, aan beide kanten van de gesplitste weergave,
  en nadat je Editora afsluit en opnieuw start.
- Een sessie waarvan de agent rust ([inactief](#idle-sessions)), biedt nog steeds aan wat
  zijn agent het laatst aanbood; je keuze geldt als de agent terugkomt, voordat
  je volgende prompt hem bereikt.
- Als er niets te kiezen is (de agent biedt geen modi aan, of hij heeft nog niet gedraaid
  en Editora weet niets van hem), is de chip grijs en zegt zijn tooltip
  waarom.

In het transcript scrollen Page Up en Page Down, en gaan `Ctrl+Home` en
`Ctrl+End` (`⌘` op een Mac) naar het begin en het einde. Naar boven scrollen zorgt dat het
transcript nieuwe tekst niet meer volgt; teruggaan naar het einde, of een prompt versturen,
zet het volgen weer aan.

Code in het transcript staat in de syntaxkleuren van je editorthema: de regels die een
Write- of Edit-kaart toont (in de taal van het bestand, verwijderde regels ook, elk nog
gemarkeerd met `+` of `-`), een codeblok in een antwoord (op zijn taallabel; een blok zonder
label alleen als het duidelijk JSON, XML of HTML is), en de uitvoer van een tool als die
JSON, XML of HTML is. Al het andere blijft zonder kleur, en een heel lang blok ook
tot het compleet is.

Terwijl een beurt loopt, staat de huidige takenlijst van de agent vastgezet boven het transcript
(*Taken · 2 van 4*), en hij vouwt samen tot één regel als de beurt eindigt.

Als de agent een plan heeft dat je moet goedkeuren, toont het transcript het op één
**plankaart**: het plan zelf (de eerste 20 regels, met **Het hele
plan tonen** voor een langer plan), daarna **Uitvoeren**, **Alleen goedkeuren**, **Afwijzen**
en **Plan openen**. Een agent die in zijn eigen woorden vraagt, zoals Claude Code doet,
heeft die antwoorden onder **Meer**. Een plan dat in de planmodus is geschreven, is het antwoord
net boven de kaart. Zodra je antwoordt, verdwijnen de knoppen en zegt de kaart wat er
van het plan is geworden (*de agent voert het uit*, *je volgende prompt start het
werk*, *Plan afgewezen*); het plan blijft daar om opnieuw te lezen. Het plan wacht tot je
het beantwoordt, ook terwijl je naar een andere chat kijkt, en de agent wordt
intussen niet gestopt. Een andere modus kiezen in het invoerveld telt ook als antwoord. Elke beurt die bestanden wijzigde, eindigt met een samenvatting: **Alles
houden** markeert elk bestand als nagekeken, **Bekijken** opent het paneel [Diff](#diff) op
die beurt, **Ongedaan maken** zet de bestanden van de beurt terug (na een vraag, die latere
beurten noemt die dezelfde bestanden wijzigden: een geopend bestand krijgt één bewerking die je ongedaan kunt maken, een
gesloten bestand wordt naar schijf geschreven nadat eerst een kopie in de lokale geschiedenis is bewaard), en
**Alles opslaan** slaat de bestanden op die een IDE-venster
open heeft met niet-opgeslagen wijzigingen.

### Terugspoelen naar een prompt

Wijs een van je prompts in het transcript aan en druk op de knop **↶** ervan, of
klik er met rechts op en kies **Terugspoelen tot hier…**, om ongedaan te maken wat de agent vanaf
die prompt deed. Druk vanaf het toetsenbord op de Menu-toets of Shift+F10 in het
transcript: dat opent dat menu voor de nieuwste prompt op het scherm, of voor de kaart
waar je met `Alt+↑` en `Alt+↓` naartoe ging. **Sessie ▸ Terugspoelen tot hier…** doet hetzelfde voor elke
prompt: het toont de prompts die je nog kunt terugspoelen, nieuwste eerst, zodat je
er een kiest.

- De bestanden die de beurt van die prompt en elke latere beurt wijzigden, gaan terug naar hoe
  ze waren voor die beurt. Bestanden die de agent niet wijzigde, worden niet aangeraakt.
- Eerst toont een vraag elk bestand, genoemd vanuit de map van de chat, en wat
  ermee gebeurt. Er verandert niets tot je **Terugspoelen en bewerken** kiest.
- Een bestand dat je bewerkte nadat de agent het achterliet, gaat terug naar zijn kopie in de lokale geschiedenis
  van voor die beurt, en de vraag zegt dat je bewerkingen sindsdien worden
  vervangen. Een bestand dat de agent maakte, blijft staan zodat jij het kunt verwijderen.
- Een geopend bestand wordt teruggezet als één bewerking die je ongedaan kunt maken. Een gesloten bestand krijgt
  eerst een kopie in de lokale geschiedenis.
- De teruggespoelde prompts worden gemarkeerd met **↶ Teruggespoeld**, en de eerste gaat terug
  in het invoerveld, zodat je hem kunt bewerken en opnieuw versturen.
- Als sommige bestanden niet konden worden teruggezet (een waarin je intussen typte), zegt het
  transcript welke, en worden de prompts niet gemarkeerd: voer **Terugspoelen tot
  hier…** opnieuw uit voor de rest.

De agent vergeet die beurten niet: agents kunnen ze op geen enkele manier terugnemen.
Je volgende prompt vertelt hem welke bestanden zijn teruggezet, en die notitie verschijnt onder
de prompt. Terwijl een beurt loopt, wacht Terugspoelen: stop eerst de beurt, of laat hem
eindigen.

### De knoppen van de terugblik

Als een beurt eindigt, sluit een terugblikkaart het transcript af: of de beurt
klaar is, zijn taken, en de bestanden die hij wijzigde. Als de beurt bestanden wijzigde,
heeft de kaart ook **Bekijken** en **Ongedaan maken**. De volgende prompt haalt de kaart weg.

Elke knop op de plankaart en de terugblikkaart is ook een opdracht in het
opdrachtpalet en het menu **Sessie**: **Plan uitvoeren**, **Plan alleen
goedkeuren**, **Plan afwijzen…**, **Plan openen**, **Laatste beurt
bekijken**, **Laatste beurt ongedaan maken…** en **Mislukte beurt opnieuw proberen**. Het palet
heeft ook **Eerste knop van de terugblik** en **Tweede knop van de terugblik**. Ze hebben geen eigen
toetsen; je kunt ze er een paar geven in je [sneltoetsenschema](/docs/keymaps). Zolang een
kaart niet wordt getoond, zijn zijn opdrachten grijs en zeggen ze waarom.

Een agent kan in plaats daarvan een vraag en tot twee eigen knoppen aanbieden. Dat
doet hij door zijn antwoord te eindigen met een opmerking die het transcript niet toont:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Een knop **reply** verstuurt zijn tekst als je volgende prompt. Een knop **command**
toont alleen een van de zijpanelen: Diff (`tool.adeDiff`), PR (`tool.adePr`),
Uitvoeren (`tool.adeRunTest`), Plan, Taken, Terminal, Bestanden of Problemen. Het
vak toont elke andere opdracht als gewone tekst en voert hem nooit uit. Om deze
knoppen te krijgen, vraag je je agent erom in de `AGENTS.md` of `CLAUDE.md` van het project.

## Goedkeuringen

Als de agent een opdracht wil uitvoeren, een bestand wil wijzigen of een tool wil gebruiken die
toestemming nodig heeft, toont de chat **!** en toont het transcript dezelfde toestemmingskaart
als het IDE-paneel. Als een van de subagents van de agent het vraagt (de tool
`Agent` van Claude Code, bijvoorbeeld), begint de kaart met zijn naam: *Subagent ‘Tests
controleren’: mvn test uitvoeren*. Kies hoe lang het antwoord geldt:

- **Eén keer toestaan**: alleen dit verzoek.
- **Toestaan voor deze sessie**: tot de agentsessie van deze chat eindigt (zijn agent
  sluit af, je archiveert de chat, of je sluit het venster). Andere chats vragen het nog steeds.
- **Altijd toestaan in dit project**: voor elke chat in dit project, in de ADE
  en in IDE-vensters.

Voor een opdracht geldt een onthouden antwoord voor het programma en zijn subopdracht
(`git status` toestaan staat `git push` niet toe); de kaart zegt waarvoor het
geldt. Afwijzen, of Esc op de kaart, weigert dit één keer. **Afwijzen met een
reden…** opent een veld: wat je schrijft, gaat naar de agent als je volgende
prompt, nadat het verzoek is geweigerd. Een beantwoorde kaart vouwt samen tot één regel die
zegt wat er werd gevraagd en hoe je antwoordde. De regels van de kaart zijn
dezelfde als in de IDE: zie de pagina [AI-agent](/docs/ai#ai-agent).

**Agent: Toestaan** (`Ctrl+Alt+Y`), **Agent: Toestaan voor deze sessie**
(`Ctrl+Alt+Shift+Y`) en **Agent: Weigeren** (`Ctrl+Alt+X`) beantwoorden het oudste
wachtende verzoek van de geopende chat, in de ADE en in een IDE-venster. Een verzoek
dat in het ene venster is beantwoord, verschijnt als beantwoord in het andere.

Om een antwoord „Altijd” terug te nemen, open je **Instellingen → AI-agent → Altijd toegestane
verzoeken** (vanuit een IDE-venster) en kies je **Verwijderen**; de agent vraagt het dan opnieuw.

## Zijpanelen

De strook aan de rechterrand van het venster heeft een knop per paneel. Druk op een knop om
dat paneel te tonen en erin te gaan; druk er opnieuw op om de kolom te verbergen en terug te gaan naar
het transcript. **Venster → Zijpanelen** en het opdrachtpalet (**Zijpaneel:
Diff**, **Zijpaneel: Plan**, …) doen hetzelfde. De panelen volgen de chat die open is in
het transcript; de mappanelen volgen de map waarin hij werkt (zijn worktree,
anders zijn project).

Een verborgen paneel doet geen werk, dus veel chats kosten niets extra
in de panelen waar je niet naar kijkt. Shift+F10 of de Menu-toets opent het
menu van een rij in elk paneel.

### Plan

Het huidige plan van de geopende chat: *2 van 5 klaar* met een voortgangsbalk, dan één rij
per taak met ☐ te doen, ◐ bezig of ☑ klaar, en de prioriteit van de agent
(Hoog, Gemiddeld, Laag) als hij die stuurde. Een nieuwe prompt maakt het leeg tot de agent
het plan van die beurt stuurt. **Plan: Taak kopiëren** (ook je kopieersneltoets) en **Plan:
Plan kopiëren** kopiëren als een Markdown-checklist.

Boven de taken toont het paneel het plan dat op je antwoord wacht, en nadat je het
goedkeurt, het goedgekeurde plan (*Goedgekeurd plan, beurt 3*) terwijl de agent
het uitvoert. Een taak die je selecteerde, blijft geselecteerd terwijl de agent het
plan bijwerkt, en een opmerking die je begon te schrijven, wacht op je als je terugkomt bij
die chat.

### Taken

Elke takenlijst die de agent in deze sessie heeft gestuurd, nieuwste eerst: wanneer hij
binnenkwam, hoe ver hij kwam (◐ **Bezig**, ☑ **Klaar**, ◌ **Gestopt** met resterende
taken), *N van M klaar*, en zijn eerste taken. **Taken: Takenlijst kopiëren** kopieert de
geselecteerde.

### Diff

Wat de geopende chat wijzigde, bestand voor bestand en blok voor blok. Het vak bovenaan
kiest wat er wordt vergeleken:

- **de branch** (eerst, voor een chat in een worktree): de worktree tegenover het
  punt waar zijn branch de basis verliet, gecommit en niet-gecommit, nieuwe bestanden
  inbegrepen;
- **Agentwijzigingen die nog niet behouden zijn**: wat de agent schreef dat je nog niet hebt behouden;
- **een beurt**: wat die beurt schreef. **Bekijken** in een beurtsamenvatting opent dit.

Elk bestand toont zijn aantallen `+N −M` en welke beurten het schreven; elk blok toont
zijn regels, in de syntaxkleuren van het bestand.

![Het paneel Diff naast een afgeronde chat: agent/shelf-trim tegen master, 2 bestanden, 3 blokken, 1 behouden; het behouden blok op regel 23 van Shelf.java is ingeklapt tot zijn kop, en de blokken op regel 64 van Shelf.java en regel 43 van ShelfTest.java tonen hun verwijderde en toegevoegde regels](/screenshots/docs/ade-diff-pane.png "De branch van een worktree-chat tegenover zijn basis, met één blok behouden.")

#### Behouden en Ongedaan maken

- **Behouden** (`K`) op een agentblok markeert het als nagekeken: het verlaat de lijst, en
  de andere blokken van het bestand blijven. Behouden wijzigt geen bestand.
- **Behouden** op een branchblok klapt het in als behouden, zolang het venster open is — een
  leeshulp, geen Git-wijziging. Nogmaals `K` klapt het weer uit.
- **Ongedaan maken** (`U`) zet de oude regels van het blok terug in het bestand: één bewerking die je ongedaan kunt maken
  in een geopende buffer, of een schrijfactie met eerst een kopie in de lokale geschiedenis voor een gesloten
  bestand. De statusbalk biedt **Ongedaan maken** aan om het blok terug te halen. Als het bestand
  is veranderd sinds het paneel het las, verandert er niets en zegt de statusbalk dat.

Na Behouden of Ongedaan maken wordt het volgende blok geselecteerd, dus `K K K` loopt de lijst af.

**Markeren als nagekeken** (`R`) op een bestand klapt zijn blokken weg in elke weergave tot
zijn tekst weer verandert; de chat onthoudt het. **Opmerkingen sturen** (`S`) stuurt
elke open reviewopmerking op de bestanden van de chat naar zijn agent als één prompt,
gegroepeerd per bestand en regel.

| Toets | Doet |
| --- | --- |
| K | Het blok behouden (een behouden branchblok: niet meer behouden) |
| U | Het blok ongedaan maken |
| Alt+↓ / Alt+↑ | Volgend / vorig blok, met doorlopen aan de uiteinden |
| Enter | De eerste gewijzigde regel van het blok openen in de IDE (op een bestandsrij: het bestand) |

Dezelfde acties zijn **Diff: Blok behouden**, **Diff: Blok ongedaan maken**, **Diff: Volgend
blok**, **Diff: Vorig blok**, **Diff: In de IDE openen** en **Diff: Vernieuwen**.

### Terminal

Een terminal in de map van de chat: de eigen terminal van de IDE, met zijn tabbladen, **+**
voor nog een shell, zoeken, links en instellingen. Elke map houdt zijn terminal
zolang er een chat werkt, dus als je van chat wisselt en terugkomt, vind je je shell zoals je hem
achterliet; de shells eindigen als er geen chat meer in die map werkt, of als
het venster sluit. Als er in een ervan nog een programma draait, vraagt Editora het eerst,
voordat het het venster sluit, afsluit, of de laatste chat in
die map archiveert of verwijdert, zoals het doet voor de terminals van de IDE (Instellingen → Terminal → **Vragen
voor het sluiten van een terminal waarin een programma draait**). Een map op een andere machine (SSH, WSL, een container) krijgt zijn
shell daar. `Alt+PgDn` of `Shift+Esc` verlaat de terminal. De eigen
toetsen van de ADE werken nog terwijl de terminal het toetsenbord heeft: de zijpanelen, de
sessieopdrachten, de antwoorden van het plan en de toestemmingskaart, en **Gesplitste
weergave in-/uitschakelen**. Om er een voor de shell te houden, voeg je hem met een `-` ervoor
toe aan Instellingen → Terminal → **Opdrachten die Editora bereiken** (`-ade.toggleSplit`,
of een hele groep: `-ade.*`). **Openen in IDE** toont de eigen
Terminal van het IDE-venster op die map.

### Bestanden

Een alleen-lezen boom van de map boven een alleen-lezen viewer van het geselecteerde bestand.
Bestanden die de agent in deze chat wijzigde, zijn gemarkeerd met ✎, en mappen die er een bevatten met •.
Na **Terugspoelen tot hier…** verliest een bestand dat alleen door de teruggespoelde beurten is gewijzigd zijn markering.
Enter of een dubbelklik opent een bestand in de IDE (op de cursorregel van de viewer
als de viewer dat bestand toont).
**Bestanden: Opnieuw lezen** leest de boom en de viewer opnieuw. `.git` wordt weggelaten.

### Uitvoeren

**Draait**, bovenaan, toont de apps die vanuit de map van de chat draaien: een
server die de agent vanuit zijn eigen shell startte (`./mvnw spring-boot:run &`), een
programma dat een IDE-venster daar draait, en al het andere dat op een poort luistert met
zijn werkmap in de map van de chat. Elke rij heeft een korte naam (*Spring
Boot · DemoApplication*, *node server.js*), zijn poorten, en waar hij vandaan kwam:
*gestart door de agent*, *vanuit de IDE* of *buiten de ADE*. De lijst wordt
om de paar seconden bijgewerkt zolang het paneel zichtbaar is, en stopt als je het verbergt.

- **Openen** opent `http://localhost:<port>` in je browser.
- **Log** toont de uitvoer van de app: het venster Uitvoeren van een IDE-run, of het bestand waar de
  opdracht van de agent hem naartoe stuurde (`> app.log`, `| tee app.log`). Zonder een van beide is
  er geen knop Log.
- **Stoppen** beëindigt de app. Een IDE-run stopt zoals zijn eigen knop Stoppen zou doen. Elk
  ander proces wordt pas gestopt nadat je ja hebt gezegd; het krijgt een paar seconden om
  netjes af te sluiten, daarna wordt het beëindigd. Editora stopt nooit het proces van een
  andere gebruiker.

Tab gaat door de knoppen van een rij, Enter op een rij opent hem, en Shift+F10 of
de Menu-toets opent zijn menu. De opdrachten zijn **Uitvoeren: App openen in browser**,
**Uitvoeren: App-log tonen** en **Uitvoeren: App stoppen**.

Op Windows kan Editora de werkmap van een ander programma niet lezen, dus toont het
een programma alleen als zijn opdrachtregel de map noemt (`java -jar C:\work\app\target\app.jar`); een programma dat met een relatief pad is gestart, wordt gemist.

Daaronder de laatste testrun in de map, live: ◐ Bezig, ✔ Geslaagd of ✖ Mislukt met
de aantallen, dan één rij per test, mislukte eerst, en de fout van de geselecteerde
test onder de lijst. Dit zijn de runs die de agent start zonder IDE-venster
op de map. Als een IDE-venster de map open heeft, gaan de runs van de agent in plaats daarvan naar
de Testresultaten van dat venster, en zegt het paneel dat. Enter opent de broncode van een test
in de IDE.

### Problemen

Wat de taalservers melden over de bestanden die deze chat wijzigde, fouten
eerst: *Fouten 0, waarschuwingen 1, overige 0, in de bestanden die deze chat wijzigde (1)*.
Enter of een dubbelklik opent de regel in de IDE. Als een IDE-venster de
map open heeft, heeft zijn eigen venster Problemen het rapport, en zegt het paneel dat.

### PR

De pull request van de chat, gelezen via `gh` (GitHub) of `glab` (GitLab) op dezelfde
manier als de toolvensters GitHub en GitLab van de IDE.

- **Nog geen pull request:** de branch van de chat tegenover zijn basis (*agent/fix →
  main: voor 3, achter 1*), of hij gepusht is, en **PR openen…**.
- **Een pull request:** zijn titel, staat en checks, de lijst met checks (✓ geslaagd,
  ✗ mislukt, ○ bezig) en de reviewopmerkingen, onopgeloste eerst. Enter of een
  dubbelklik op een opmerking opent zijn bestand op zijn regel in de IDE. Klik met rechts op een
  opmerking of een check om hem te openen of te kopiëren. **Openen in IDE** opent de pull request
  in de reviewweergave van de IDE.

**PR openen…** (ook **Sessie: PR openen…** in het opdrachtpalet) stelt
de titel en beschrijving op uit de titel van de chat en zijn laatste terugblik. Je kunt
beide bewerken. Er wordt niets gepusht tot je bevestigt. Dan pusht het de branch, opent het de
pull request tegen de basis, en onthoudt de chat hem. Als er iets
ontbreekt (geen remote, `gh` niet geïnstalleerd, niet aangemeld, niets aan te bieden), zegt het
wat.

Als een chat een pull request heeft, toont een dunne banner boven het transcript zijn
staat en checks. **Checks herstellen** verschijnt als een check mislukte. Het zet een bericht
in het invoerveld dat de mislukte checks noemt, met het einde van hun log, zodat jij het kunt
lezen, bewerken en versturen. Het verstuurt het nooit. De pull request wordt alleen opnieuw gelezen
zolang het ADE-venster de focus heeft en de chat wordt getoond, steeds minder vaak
naarmate er langer niets verandert.

Als de pull request gemerged is, wordt de chat gearchiveerd, met Ongedaan maken in de berichtregel.
Zijn worktree blijft tot je hem verwijdert.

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
| Vorige / volgende chat | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Volgend / vorig gebied | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Opdrachtpalet | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Alle toetsen, in een lijst | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Volgende chat die op je wacht | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Eerste tot negende chat in de lijst | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
| Paneel Diff, Plan, Terminal, Bestanden, Uitvoeren, Problemen, PR, Voorbeeld, Geschiedenis, Git | `tool.adeDiff` … `tool.adeGit` | `Ctrl+Alt+1` … `9`, `0` | `⌥⌘1` … `9`, `0` | `C-M-1` … `9`, `0` |
| Eén keer toestaan | `agent.permission.allow` | `Ctrl+Alt+Y` | `⌥⌘Y` | `C-M-y` |
| Toestaan voor deze sessie | `agent.permission.allowAlways` | `Ctrl+Alt+Shift+Y` | `⌥⇧⌘Y` | `C-M-S-y` |
| Weigeren | `agent.permission.reject` | `Ctrl+Alt+X` | `⌥⌘X` | `C-M-x` |
| Markeren als gelezen of ongelezen | `ade.toggleUnread` | `Ctrl+Alt+U` | `⌥⌘U` | `C-M-u` |
| Vastzetten of losmaken | `ade.togglePin` | `Ctrl+Alt+Shift+P` | `⌥⇧⌘P` | `C-M-S-p` |
| Archiveren | `ade.archiveSession` | `Ctrl+Alt+Shift+A` | `⌥⇧⌘A` | `C-M-S-a` |
| De gesplitste weergave openen of sluiten | `ade.toggleSplit` | `Ctrl+Alt+\` | `⌥⌘\` | `C-M-\` |
| De modus kiezen | `agent.selectMode` | `Ctrl+Alt+.` | `⌥⌘.` | `C-M-.` |
| Volgende modus | `ade.cycleMode` | `Ctrl+Alt+Shift+M` | `⌥⇧⌘M` | `C-M-S-m` |

In het Sublime Text-schema op Linux en Windows zijn vorige en volgende chat
`Ctrl+Alt+Shift+[` en `]`. Het palet van het IntelliJ IDEA-schema is
`Ctrl+Shift+A`, en dat van VS Code opent ook met F1. In het IntelliJ IDEA-schema op
een Mac blijven `⌘1` … `⌘9` zijn toolvensters, dus de chats zijn `⌃1` … `⌃9`.

In de ADE toont de toets die in de editor commentaar aan- of uitzet (`Ctrl+/`, of `M-;`
in Emacs) in plaats daarvan elke toets van het venster: het opdrachtpalet, met
alleen de opdrachten die een toets hebben. Deze toetsen doen niets in een IDE-venster,
waar de opdracht er niet is: de toets gaat door naar wat de focus heeft.
**Agent: Stoppen** heeft geen eigen sneltoets; Esc in het invoerveld stopt de beurt.

Toetsen in een lijst of veld met de focus:

| Waar | Toetsen |
| --- | --- |
| Sessielijst | Enter opent, F2 hernoemt, Delete of Backspace archiveert (verwijdert een gearchiveerde chat), ↑ ↓ slaan de koppen over, typen gaat naar het filter, Shift+F10 of de Menu-toets opent het rijmenu |
| Invoerveld | Enter verstuurt (zet in de wachtrij terwijl een beurt loopt), Shift+Enter voegt een regel toe, Esc stopt, `@` vermeldingen, `/` opdrachten, ↑ ↓ eerdere prompts |
| Paneel Diff | K behoudt, U maakt ongedaan, Alt+↓ / Alt+↑ volgend / vorig blok, Enter opent in de IDE |
| Transcript | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter of Space opent een toolaanroep; Alt+↑ / Alt+↓ gaan naar de vorige / volgende kaart, de Menu-toets opent zijn menu, Esc laat los; Ctrl+F (de zoektoets van je schema) zoekt erin |
| Toestemmingskaart | ↑ ↓ kiezen, Enter antwoordt, Esc weigert |
| Dialoog Nieuwe sessie | Space of Enter zet de schakelaar **Eigen worktree** om |

## Wat een IDE-venster nodig heeft

De ADE is voor het draaien en nakijken van agents. Gebruik hiervoor een IDE-venster
(**IDE-venster tonen**):

- **Zelf bestanden bewerken.** Het paneel Bestanden en het paneel Diff lezen alleen en
  behouden of maken ongedaan; elke **Openen in IDE** gaat naar een IDE-venster.
- **Instellingen**, inclusief sneltoetsenschema's en de altijd toegestane verzoeken.
- **De tools van de agent die alleen met een venster bestaan.** Een chat zonder IDE-venster op zijn map
  kan lezen, zoeken, bewerken, Git, de taalservers, de lokale geschiedenis en reviewopmerkingen
  gebruiken en tests uitvoeren, maar krijgt geen debuggen, de Spring Boot-tools,
  bewerkingsvoorstellen of het tonen van een bestand aangeboden. Open de map in een IDE-venster om
  de agent die te geven.
- **Programmaruns en testresultaten voor een map die een IDE-venster open heeft.** De
  testresultaten van het paneel Uitvoeren en het paneel Problemen tonen alleen wat zonder
  venster draait; het onderdeel Draait van het paneel Uitvoeren toont ook de eigen runs van het venster.

De eigen tools van Editora hebben geen IDE-venster nodig: zolang de [MCP-server](/docs/mcp)
aan staat, krijgt de agent van een chat ze (diagnostiek, definities en verwijzingen, testresultaten,
lokale geschiedenis), en een zoekopdracht of vraag die geen bestand noemt, gaat over
de map van de chat.

## Nog niet beschikbaar

De ADE is alfa. Dit komt nog:

- branchblokken die tussen sessies behouden blijven;
- in het invoerveld zelf kiezen tussen de projectmap en een nieuwe worktree,
  en een lijst met branches voor de basis;
- een instelling om de ADE de computer niet wakker te laten houden terwijl een chat werkt;
- het eerste-startscherm uit het ontwerp, met je recente projecten om uit te kiezen.

## Probleemoplossing

**Er gebeurt niets als ik een chat open of er iets naar stuur.** De statusbalk zegt *AI
staat uit, dus er kan geen agent draaien*: druk op **AI inschakelen** ernaast, of zet
**AI inschakelen** en de **AI-agent** aan in [Instellingen → AI](/docs/ai#turning-it-on)
vanuit een IDE-venster.

**De agent startte niet: de map is niet vertrouwd.** Je weigerde de vertrouwensvraag.
Open de chat opnieuw en vertrouw de map, of vertrouw hem in
[Vertrouwde mappen](/docs/trusted-folders).

**De IDE zegt dat de chat „Loopt al ergens anders”.** De ADE (of een ander
IDE-venster) draait die chat, en Editora haalde hem naar voren in plaats van
een tweede agent te starten. Gebruik hem daar, of stop hem daar eerst.

**Een hervatte chat toont geen eerdere beurten.** De chat is gestart voordat
Editora transcriptlogs bijhield, en zijn agent stuurt het oude gesprek niet
terug als een chat wordt hervat. Nieuwe prompts werken nog, en de agent heeft zijn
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

**De menu's tonen „Chatlijst tonen/verbergen”.** Dat is de opdracht van de zijbalk, genoemd
naar de lijst Chats van het IDE-paneel; hij toont en verbergt de sessiezijbalk.
