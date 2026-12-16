---
title: AI-ondersteuning
description: "Eenmalige AI-acties en een ingebouwde codeeragent, met de Anthropic API, een lokaal OpenAI-compatibel model, de provider van de Editora-agent, Codex of de Claude Code CLI. Standaard uit."
source: 084558b7a2a6
---

Editora heeft optionele AI, **standaard uit** en door jou in te stellen. Ze
bestaat uit twee delen: snelle eenmalige acties, en een volwaardige ingebouwde agent.
Om meerdere agentchats naast elkaar te draaien, elk in een eigen worktree, is er
ook de [ADE](/docs/ade), een venster dat rond agentsessies is gebouwd (alfa).

## Aanzetten

1. Zet **AI inschakelen** aan in **Instellingen → AI** (of `view.toggleAiEnabled`). Deze
   hoofdschakelaar bewaakt alles op deze pagina: zolang hij uit staat, is elke
   AI-functie uitgeschakeld, wat haar eigen instelling ook zegt.
2. Zet het deel aan dat je wilt: **AI-acties** (`view.toggleAi`), de **AI-agent**
   (`view.toggleAgent`), of allebei.
3. Kies voor AI-acties een [provider](#providers), geef hem een sleutel of een
   endpoint, en druk op **Verbinding testen** op de pagina AI-acties (of voer
   **AI: Verbinding testen** uit, `ai.testConnection`). Installeer voor de agent een ACP-agent
   en controleer de opdracht ervan onder Instellingen → AI-agent.
4. Inline aanvullen heeft een eigen schakelaar onder AI-acties
   (`view.toggleAiCompletion`) en blijft uit tot je hem aanzet.

### Het menu AI

Zolang de hoofdschakelaar aan staat, heeft de menubalk een menu **AI**, tussen Tools
en Venster; zet je AI uit, dan verdwijnt het menu. Het verzamelt wat anders
verspreid is over het palet en de rechtsklikmenu's. De rijen die je dagelijks gebruikt,
staan op het bovenste niveau; de rest staat een niveau lager:

- de **AI-agent**: openen, een sessie starten, naar de chat gaan, de
  selectie aan de prompt toevoegen, hem het probleem bij de cursor laten oplossen, hem stoppen;
  **Chats** bevat een sessie hervatten, de lijst met chats, de volgende en vorige
  chat, chats in een worktree, het laatste antwoord kopiëren, elke stap tonen en
  de agent-indeling;
- de **AI-acties** op de code bij de cursor (Uitleggen, Reviewen, Repareren, Fout
  uitleggen, Naam voorstellen), met **Bewerken met AI** voor de acties die haar wijzigen
  (Herschrijven, Vereenvoudigen, Omzetten, Types toevoegen, Documentatie toevoegen, Tests genereren) en
  **Genereren met AI** voor de acties die ergens anders iets schrijven: een commitbericht,
  een beschrijving van een pull request, een regex, een shellopdracht;
- **Beoordelen met agent** (Wijzigingen beoordelen, Sinds laatste beoordeling, Niet vastgelegd,
  Branch, en Reviewopmerkingen naar de agent sturen), **Agentwijzigingen in bestand**, en
  **Beurt terugdraaien**, voor wat een agent heeft gewijzigd;
- de hoofdschakelaar van AI, en drie submenu's met instellingen, elk met de
  schakelaar van zijn deel bovenaan: die van de agent, de provider van de AI-acties (met inline
  aanvullen), en de **MCP-server** en de verbinding met Claude Code die externe
  agents gebruiken.

Een rij waarvan het deel uit staat, is grijs, en de tooltip noemt de schakelaar die
hem aanzet.

![Instellingen op de pagina AI: de hoofdschakelaar AI inschakelen aan, met zijn beschrijving, en de pagina's AI-agent en AI-acties onder AI in de zijbalk](/screenshots/docs/settings-ai.png "Instellingen → AI: de hoofdschakelaar voor elke AI-functie.")

## AI-acties

Deze roepen het model rechtstreeks aan (gestreamd), en worden ingeschakeld onder **Instellingen → AI-acties**:

| Actie | Opdracht |
| --- | --- |
| Een commitbericht genereren uit de gestagede diff | `ai.generateCommitMessage` |
| De selectie uitleggen (in een nieuwe Markdown-buffer) | `ai.explainSelection` |
| De selectie herschrijven volgens een instructie (kan ongedaan worden gemaakt) | `ai.rewriteSelection` |
| De selectie, of het probleem onder de cursor, repareren op basis van de diagnostiek van de taalserver (kan ongedaan worden gemaakt) | `ai.fixSelection` |
| De selectie vereenvoudigen zonder te veranderen wat ze doet (kan ongedaan worden gemaakt) | `ai.simplifySelection` |
| Type-annotaties, type hints of null-annotaties toevoegen (kan ongedaan worden gemaakt) | `ai.addTypes` |
| De selectie omzetten: functionele stijl, gewone lussen, async/await, JSON, YAML, of een doel dat je typt (kan ongedaan worden gemaakt) | `ai.convertSelection` |
| Het doc-commentaar van de selectie schrijven en invoegen (kan ongedaan worden gemaakt) | `ai.addDocs` |
| Unittests voor de selectie schrijven in een nieuw tabblad | `ai.generateTests` |
| De selectie reviewen op bugs (in een nieuwe Markdown-buffer) | `ai.reviewSelection` |
| Het probleem onder de cursor uitleggen, of een geselecteerde fout of stacktrace | `ai.explainError` |
| Namen voorstellen voor het symbool onder de cursor, en het dan hernoemen | `ai.suggestName` |
| Een reguliere expressie schrijven op basis van een beschrijving, in de zoekbalk | `ai.regexFromDescription` |
| Een shellopdracht schrijven op basis van een beschrijving, bij de prompt van de terminal | `ai.shellCommandFromDescription` |
| De beschrijving van een pull request schrijven op basis van de diff van de branch | `ai.generatePrDescription` |
| De lopende generatie stoppen | `ai.cancel` |
| De verbinding met de provider testen | `ai.testConnection` |

**Selectie herschrijven** en **Commitbericht genereren** zetten de tekst van het model in
je werk, dus ze passen een antwoord alleen toe als het **volledig** is. Een antwoord dat
werd afgekapt bij de uitvoerlimiet van het model, eindigde omdat de verbinding sloot, leeg
terugkwam of werd geweigerd, wordt verworpen, en de statusbalk zegt welke van deze het was. Een
herschrijving wordt ook verworpen als de geselecteerde tekst veranderde terwijl het antwoord
werd gegenereerd. Uitleggen
schrijft naar een eigen buffer, dus een gedeeltelijke uitleg blijft staan en wordt gemarkeerd als
onvolledig.

Herschrijven weigert een selectie van meer dan 120.000 tekens in plaats van er een
deel van te sturen, omdat het antwoord de hele selectie vervangt. Repareren, Vereenvoudigen, Types
toevoegen en Omzetten zijn Herschrijven met een ingebouwde instructie, dus dezelfde regels
gelden voor hen.

De zwevende balk boven een selectie heeft **Uitleggen** en **Herschrijven**, en een
menu **Meer** met de rest. Het submenu **AI-acties** in het rechtsklikmenu van de editor
somt ze allemaal op. Acties die de tekst wijzigen, worden weggelaten in een alleen-lezen
buffer.

- **Repareren** zonder selectie neemt de regels van het probleem onder de cursor. Het
  geeft het model de meldingen van de taalserver voor die regels; zonder
  server vraagt het het model zelf de bugs te vinden. Het is ook de laatste rij van
  de snelle oplossingen (**Alt+Enter**, of het gloeilampje) op een regel met een probleem,
  en het gloeilampje verschijnt op zo'n regel zelfs als de server zelf geen oplossing
  heeft. Als je boven een probleem zweeft, verschijnen de links **Repareren met AI** en **Uitleggen** onder de
  melding; de tooltip blijft staan terwijl de aanwijzer erheen beweegt.
- **Documentatie toevoegen** schrijft het doc-commentaar dat de taal gebruikt (Javadoc, JSDoc, KDoc,
  `///` enzovoort) en voegt het in boven de eerste regel van de selectie, op haar
  inspringing. In Python komt de docstring binnen de definitie, onder de
  eerste regel ervan.
- **Tests genereren** opent een nieuw, niet-opgeslagen tabblad met een naam zoals het testbestand
  (`FooTest.java`, `test_foo.py`, `foo.test.ts`, `foo_test.go`). Sla het op waar
  je tests staan.
- **Naam voorstellen** biedt vijf namen aan in een kiezer. De naam die je kiest, gaat naar
  de vraag **Hernoemen** van de taalserver, zodat elk gebruik verandert. Waar geen server
  kan hernoemen, wordt de naam in plaats daarvan naar het klembord gekopieerd.
- **Regex op basis van beschrijving** (ook de AI-knop aan het einde van de opties
  van de zoekbalk) zet het patroon in de zoekbalk met reguliere expressies aan. Een patroon dat niet compileert, wordt in plaats daarvan naar het klembord
  gekopieerd, en de statusbalk zegt dat.
- **Shellopdracht op basis van beschrijving** (ook de AI-knop naast de
  **+** van de terminal, en het rechtsklikmenu van de terminal) typt de opdracht bij
  de prompt van de terminal maar voert haar niet uit; controleer haar en druk op **Enter**. Als er geen terminal
  klaar is, opent het er een en zet het de opdracht op het klembord.
- **Beschrijving van pull request schrijven** opent **Pull request maken** terwijl de
  beschrijving wordt geschreven. In dat formulier doet **Schrijven met AI** onder
  *Beschrijving* op elk moment hetzelfde. Het vervangt wat het beschrijvingsvak
  bevat.

Bovenaan de pagina **AI-acties** staat een statuslabel dat toont of de
provider antwoordt: een groen *Verbonden*, of een rood *Werkt niet* met de reden.
Instellingen openen stuurt geen verzoek. Editora controleert alleen zolang de pagina AI-acties
wordt getoond, met één klein verzoek, en toont een resultaat van de laatste drie
minuten opnieuw in plaats van twee keer te vragen. **Verbinding testen** naast het label
controleert altijd opnieuw. Zolang **AI inschakelen** of **AI-acties** uit staat, is het label
grijs en noemt het de schakelaar die uit staat, zijn de rijen van de pagina grijs, en zegt een opmerking
welke schakelaar je moet aanzetten.

Er is ook **inline aanvullen**: na een typpauze verschijnt bij de cursor een gedempte
suggestie van één regel als ghosttekst, en **Tab** accepteert die. Het gebruikt een eigen snel
model (standaard `claude-haiku-4-5`), los van het model voor acties (standaard
`claude-opus-4-8`).

## AI-agent

De **AI-agent** is een chat met een ingebouwde codeeragent via het
[Agent Client Protocol](https://agentclientprotocol.com) (ACP). De standaard is
de adapter `claude-agent-acp` van Claude Code, maar elke ACP-agent werkt
(Instellingen → AI-agent). De agent is een **externe tool die je zelf installeert, nooit
meegeleverd**. Elke client heeft een kaart met zijn opdracht en een regel die zegt of
hij aanwezig is, bijvoorbeeld *claude-agent-acp: gevonden (/usr/local/bin/claude-agent-acp)*
of *gemini: niet gevonden*; de kaart van de client die in gebruik is, is gemarkeerd met **In gebruik**.

Kies een client in de lijst **Actieve agentclient**. Acht zijn externe tools
met een eigen kaart, waar het opdrachtveld de standaardopdracht vervangt;
de negende, de [Editora-agent](#editora-agent), is ingebouwd.

| Client | Standaardopdracht |
| --- | --- |
| Claude Code | `claude-agent-acp` (de ACP-adapter: `npm install -g @agentclientprotocol/claude-agent-acp`) |
| Claude Code CLI (je Claude-abonnement) | `claude`, het officiële programma zelf: zie [Claude Code CLI](#claude-code-cli) |
| Gemini CLI | `gemini --acp` |
| GitHub Copilot CLI | `copilot --acp` |
| Codex CLI | `codex-acp` (de ACP-adapter: `npm install -g @agentclientprotocol/codex-acp @openai/codex`, daarna `codex login`) |
| Qwen Code | `qwen --acp` |
| OpenCode | `opencode acp` |
| LM Studio / Bionic (OpenCode) | `opencode acp`, gericht op het model en het lokale API-endpoint die voor LM Studio / Bionic zijn ingesteld op de pagina AI-acties |
| Editora-agent | geen: hij draait in Editora |

De adapter van Claude Code heeft een nieuwe naam, en Editora start alleen nog het nieuwe commando, `claude-agent-acp`. Het oude, `claude-code-acp`, krijgt geen updates meer en draait niet meer in zijn plaats: zegt een chat dat de adapter van Claude Code niet kon starten, installeer dan het pakket hierboven.

- Zolang de [MCP-server](/docs/mcp) aan staat, krijgt elke nieuwe sessie ook
  **de eigen tools van Editora**: je open bestanden, bewerkingen die je ongedaan kunt maken of kunt goedkeuren,
  diagnostiek, zoeken, definities en verwijzingen, reviewopmerkingen, testresultaten
  en de debugtoestand. De agent start daarvoor `editora mcp` van Editora,
  en vraagt je vóór elke actie toestemming, zoals voor zijn andere tools. **Instellingen → AI-agent
  → De agent de tools van Editora geven** zet dit uit; het geldt vanaf de
  volgende sessie. [ADE](/docs/ade)-chats krijgen ze ook, zonder dat er een IDE-venster open is.
- Als hij bestanden leest, ziet hij de **niet-opgeslagen** tekst van je open buffers.
- Zijn bewerkingen van open bestanden worden toegepast als **bufferbewerkingen die ongedaan kunnen worden gemaakt**, die je beoordeelt en
  opslaat.
- Een schrijfactie naar een bestand dat **niet open** is, gaat naar schijf. De vorige tekst van het bestand
  wordt eerst opgeslagen in de [lokale geschiedenis](/docs/local-history)
  (een rij met de naam *Vóór schrijven door agent*), en het schrijven wordt geweigerd als die kopie
  niet kan worden gemaakt. Met de lokale geschiedenis uit gaat het schrijven door zonder kopie.
  Het bestand behoudt zijn codering, byte-order mark en regeleinden.
- Hij **kan geen tekst vervangen die hij niet heeft gezien**. Een schrijfactie wordt geweigerd als het bestand
  of de buffer is gewijzigd sinds de agent het voor het laatst las, ook tekst die jij
  intussen hebt getypt; de agent krijgt te horen dat hij het bestand opnieuw moet lezen.
- Een actie die toestemming nodig heeft, wordt gevraagd in het transcript, als een oranje
  kaart: wat de agent wil doen en, bij een wijziging van een bestand, de eerste regels ervan
  (**Hele wijziging tonen** toont de rest). Kies hoe lang het antwoord geldt:
  **Eén keer toestaan**, **Toestaan voor deze sessie** (tot de agentsessie eindigt;
  andere chats vragen het nog steeds) of **Altijd toestaan in dit project**. Een regel op de
  kaart zegt wat een onthouden antwoord dekt: bij een opdracht het programma en zijn
  subcommando (*opdrachten die beginnen met “git status”*, nooit `git push`); bij een
  wijziging, wijzigingen aan bestanden in dit project. Een opdracht die een shell of een
  interpreter draait, of die koppelt, doorsluist, omleidt of substitueert, wordt onthouden
  voor die exacte tekst en alleen voor de sessie. Een wijziging buiten het project of
  in de eigen instellingen van Editora wordt elke keer gevraagd. Weigeren, of **Esc**,
  weigert het deze ene keer; een weigering wordt nooit onthouden, tenzij je het eigen
  "nooit"-antwoord van de agent kiest.
- Tab bereikt de antwoorden van de kaart; **↑** en **↓** gaan van het ene naar het andere, **Enter**
  antwoordt en **Esc** weigert. Van overal beantwoorden **Agent: Toestaan**
  (`agent.permission.allow`), **Agent: Toestaan voor deze sessie**
  (`agent.permission.allowAlways`) en **Agent: Weigeren**
  (`agent.permission.reject`) haar; "Altijd" wordt alleen ooit op de
  kaart gekozen. De kaart neemt nooit de toetsenbordfocus, dus wat je in de
  editor typt, blijft daar, en een moment nadat ze verschijnt, beantwoorden klikken, toetsen en
  opdrachten haar niet. Een verzoek dat nog openstaat als de beurt eindigt, sluit
  onbeantwoord. De statusbalk zegt het wanneer er een wacht.
- **Instellingen → AI-agent → Altijd toegestane verzoeken** toont elk antwoord "Altijd toestaan
  in dit project" met zijn project; **Verwijderen** (of het rechtsklikmenu van de rij) neemt er een
  terug, en de agent vraagt het opnieuw.
- In een projectmap die je niet hebt vertrouwd, vraagt de eerste prompt je om
  de map eerst te vertrouwen, zoals taalservers en builds dat doen: een agent kan
  de eigen instellingen van de map laden als hij start (Claude Code voert de hooks in zijn
  `.claude/settings.json` uit). Er start niets als je weigert.
- Hij werkt in het project dat in zijn eigen venster open is: die map is waar hij
  draait, en zijn lees- en schrijfacties van bestanden zijn ertoe beperkt. Zonder project
  is de map die van het actieve bestand. Zonder beide krijgt de agent een nieuwe,
  lege eigen map, die alleen jij kunt openen en die wordt verwijderd als de
  sessie eindigt; hij start nooit in je thuismap. Hij kan nooit
  de eigen configuratie van Editora aanraken, of versiebeheermetadata zoals
  `.git/`, en hij kan de eigen map `.editora/` van het project lezen maar niet schrijven
  (de taalserveropdrachten, gedeelde uitvoerconfiguraties en reviews ervan).
- Als het project van het venster verandert (bijvoorbeeld omdat Projecten worden uitgezet),
  eindigt de sessie en zegt het paneel dat. De volgende prompt start een nieuwe sessie
  in de nieuwe map, en vraagt het eerst als die map niet wordt vertrouwd.
- In een [groot bestand zonder ongedaan maken](/docs/undo-history#files-without-undo) gaat
  aan een bewerking van een agent een kopie in de lokale geschiedenis vooraf, of wordt ze geweigerd als die niet kan
  worden gemaakt.
- Antwoorden verschijnen terwijl ze binnenstromen. Externe afbeeldingen in een antwoord worden niet geladen; de
  alt-tekst en de URL worden in plaats daarvan getoond.
- Elke prompt begint een beurt, gemarkeerd met **Jij**, met eronder het bestand en de regel die de editor
  meestuurde.
- Elke toolaanroep van de agent is een kaart van één regel: een pictogram voor de soort
  (lezen, zoeken, bewerken, uitvoeren, ophalen), de titel en de status, die verandert
  terwijl hij loopt en eindigt met ✓ of ✗ en hoe lang hij duurde. Klik op de kaart, of
  druk erop op Enter of Space, om haar te openen: ze somt de bestanden op die de aanroep raakte,
  elk een link naar het bestand op zijn regel, en wat de aanroep teruggaf. Een aanroep die
  mislukte, opent vanzelf. Een aanroep die nog loopt als de beurt eindigt, wordt gemarkeerd als
  gestopt.
- Wat de agent denkt voordat hij antwoordt (modellen die hun redenering sturen,
  zoals de reasoner van DeepSeek), is één gesloten regel, *Denkt na…* terwijl het binnenkomt
  en *Dacht 4 s na* daarna. Open haar om het te lezen.
- Het transcript volgt de nieuwste tekst terwijl die binnenkomt. Alleen zelf naar boven scrollen
  (met het muiswiel, de schuifbalk of Page Up) stopt dat: het blijft dan
  waar je aan het lezen bent, en **Naar het nieuwste**, terugscrollen naar het einde, of
  een prompt versturen volgt het einde weer.
- Een aanroep die bestanden wijzigt, toont de wijziging: de kop van zijn kaart zegt hoeveel
  regels hij toevoegde en verwijderde en, bij de Editora-agent, de fouten en
  waarschuwingen die de taalserver daarna in die bestanden meldt (*Geen problemen*,
  *2 fouten*). Open de kaart om de eerste gewijzigde regels van elk bestand te zien.
- Een beurt die bestanden wijzigde, eindigt met een balk: hoeveel bestanden, de toegevoegde
  en verwijderde regels, een link naar elk bestand, **Bekijken** (de bestanden van vóór de beurt
  tegenover nu, in één difftabblad) en **Ongedaan maken** (zet ze terug, na een vraag).
- Boven de prompt tonen chips wat ermee meegaat. De eerste noemt het bestand en
  de regel (of de geselecteerde regels) die de editor als context meestuurt; de × ervan houdt de
  context alleen uit de volgende prompt. **@ Context toevoegen**, of `@` typen, opent
  een lijst om meer bij te voegen: de selectie, de problemen in het actieve bestand of in
  alle open bestanden, de Git-wijzigingen ten opzichte van `HEAD`, en bestanden en
  symbolen van het project uit de [projectindex](/docs/code-navigation#go-to-symbol-in-project). Up en Down bewegen in de lijst,
  Enter of Tab voegt bij, Esc sluit hem. Een bestand of symbool wordt gestuurd als een link
  die de agent leest; de selectie, problemen en Git-wijzigingen worden als tekst gestuurd.
- **📎 Bestanden bijvoegen** voegt bestanden van overal op schijf aan de prompt toe; je kunt
  ook bestanden op het paneel neerzetten, of ze (of een schermafbeelding) in de
  prompt plakken. Een afbeelding verschijnt als miniatuur boven de prompt (klik erop om de hele afbeelding te zien, × haalt haar weg); elk ander bestand als chip. Een tekstbestand gaat met de prompt mee als tekst
  (tot 256 KB); een afbeelding (PNG, JPEG, GIF, WebP, tot 5 MB) gaat als plaatje
  naar een agent die afbeeldingen leest, zoals Claude Code. Een bestand dat te
  groot is, geen tekst is, of een afbeelding voor een agent die geen afbeeldingen leest (de
  DeepSeek-modellen van de Editora-agent doen dat niet), wordt niet gestuurd, en het transcript
  zegt dat. Een geplakte schermafbeelding wordt opgeslagen in een privé tijdelijk bestand, dat wordt verwijderd
  als Editora afsluit.
- `/` typen aan het begin van de prompt toont opdrachten: `/new`, `/model`,
  `/mode`, `/agent`, `/history`, `/review`, `/undo`, `/copy`, en de opdrachten
  die de agent aanbiedt (een eigen opdracht van de agent wordt voor je uitgetypt zodat je hem kunt versturen).
- Up aan het begin van de prompt haalt de prompts terug die je in deze chat hebt verstuurd
  (ook die van een heropende chat); Down aan het einde gaat weer vooruit, terug naar wat je
  aan het schrijven was.
- Stop een beurt (Esc, **Stoppen** of **Agent: Stoppen**) en de prompt komt terug in
  het invoerveld, met wat erbij was gevoegd, zodat je hem kunt wijzigen en opnieuw versturen.
  Hij vervangt niets wat je al bent gaan schrijven. Een prompt die niet kon
  worden verstuurd (de map wordt niet vertrouwd, of de agent staat uit), komt op dezelfde
  manier terug.
- De prompt volgt de bewerkingstoetsen van je sneltoetsenschema, zoals andere prompts: met het
  sneltoetsenschema Emacs C-a, C-e, C-f, C-b, M-f, M-b, C-d, C-k, M-d, C-y en de rest.
  C-n en C-p bewegen in de lijst van @ en / en lopen door de prompts die je verstuurde, zoals Down
  en Up; C-g sluit de lijst; C-y plakt bestanden of een plaatje zoals Ctrl+V dat doet.
- Een prompt die wordt verstuurd terwijl een beurt loopt, wacht als chip **Hierna:** en wordt verstuurd als
  de beurt eindigt; de × ervan laat hem vallen. Verstuur er meer en elk wacht met een eigen
  chip: ze gaan één beurt tegelijk, in de volgorde waarin je ze verstuurde.
- Backspace in een lege prompt haalt de laatst bijgevoegde chip weg. Tab bereikt
  elke knop van het invoerveld (de × van de chips, **@ Context toevoegen**, **📎 Bestanden
  bijvoegen**) en, in het transcript, de knop **Kopiëren** van een antwoord en **Invoegen**
  en **Nieuw tabblad** van een codeblok, die verschijnen zolang het toetsenbord erop staat.
- In een smal dock verhuizen het model en wat de sessie verbruikte naar een eigen
  rij onder de knoppen.
- De kop toont de titel van de sessie (de eerste prompt). Onder de prompt
  staan de modus, het model, wat de sessie heeft verbruikt en gekost, en een balk die laat zien
  hoe vol het contextvenster van het model is (oranje boven 70%, rood boven 90%).
- Een codeblok in een antwoord heeft **Invoegen** (zet de code bij de cursor van de
  actieve editor, vervangt de selectie, als één bewerking die ongedaan kan worden gemaakt) en **Nieuw
  tabblad** (opent het in een nieuw, niet-opgeslagen tabblad, gekleurd voor zijn taal) naast
  zijn knop Kopiëren.
- Terwijl een beurt loopt, zegt de statusbalk wat de agent doet (*Agent:
  Read Foo.java*); hij wordt oranje zolang de agent op je antwoord wacht.
  Klik erop om het paneel te tonen.
- De agent kan worden gevraagd vanaf de plek van het probleem: **Oplossen met AI-agent** op een
  rij van het venster Problemen, **Agent: Probleem bij de cursor oplossen**
  (`agent.fixProblemAtCaret`) in de editor, en **AI-agent vragen naar deze
  fout** op een mislukte test in Testresultaten (dat stuurt de fout en de
  stacktrace). Het paneel opent, en de prompt wordt verstuurd, of wacht op de
  beurt die loopt. **Oplossen met agent** van een reviewopmerking wacht op dezelfde manier.
- Zolang er nog niets in staat, biedt het paneel manieren aan om te beginnen voor het actieve bestand
  en het project (het bestand uitleggen, de problemen ervan oplossen, je niet-vastgelegde
  wijzigingen reviewen). Als de Editora-agent geen API-sleutel heeft, biedt het in plaats daarvan **Instellen**
  aan, dat de pagina ervan in Instellingen opent.
- Een beurt die mislukt, eindigt met de fout en **Opnieuw**, dat dezelfde
  prompt en bijlagen opnieuw verstuurt.
- Wijs een prompt of een antwoord aan (of ga er met Tab naartoe) om de rij eronder te tonen: wanneer het
  is verstuurd (wijs de tijd aan voor de volledige datum), **Kopiëren**, en **Bewerken in het
  invoerveld** bij een prompt (zet de tekst ervan in de prompt, na wat je hebt
  geschreven, om te wijzigen en opnieuw te versturen) of **Openen in een nieuw tabblad** bij een antwoord (de
  Markdown ervan in een nieuw niet-opgeslagen tabblad). Een bericht dat vandaag is verstuurd, toont alleen de tijd; een
  ouder bericht toont ook de datum, en een chat die zijn agent opnieuw afspeelde, toont geen
  tijden. Je kunt ook met rechts op een antwoord of een prompt klikken en **Kopiëren** kiezen. Een
  antwoord wordt als Markdown gekopieerd. **Agent: Laatste antwoord kopiëren**
  (`agent.copyLastAnswer`) kopieert het nieuwste antwoord vanaf het toetsenbord.
- Het transcript is begrensd: één item bevat tot 200.000 tekens (een langer
  toolresultaat behoudt het begin en zegt hoeveel er is weggelaten), en het hele
  transcript tot 1.000.000 tekens of 2.000 items, waarbij de oudste het eerst
  verdwijnen.

### Claude Code CLI

**Claude Code CLI (je Claude-abonnement)** stuurt het officiële programma `claude`
rechtstreeks aan, zonder adapter om te installeren. Chats gebruiken het Claude-abonnement waarmee `claude`
is aangemeld (Pro, Max of een plek in Team of Enterprise), zoals Claude Code dat doet
in een terminal.

- Installeer Claude Code via [claude.com/claude-code](https://claude.com/claude-code)
  en meld je één keer aan in een terminal met `claude auth login`. Editora leest nooit
  de inloggegevens van Claude Code; het start `claude` en laat het zichzelf aanmelden.
- Zodat een chat op je abonnement wordt gefactureerd, start Editora `claude` zonder enige
  omgevingsvariabele `ANTHROPIC_` (een API-sleutel, een token of een ander endpoint
  dat je misschien voor andere tools hebt ingesteld).
- Een lege opdracht vindt `claude` in het `PATH` en waar de installatieprogramma's het neerzetten
  (`~/.local/bin`, `~/.claude/local`, Homebrew, de globale map van npm, op
  Windows `claude.exe` of de `claude.cmd` van npm), zodat een Editora die vanuit het
  Dock of het menu Start is gestart, het ook vindt. Zet de opdracht van de kaart op een pad om
  een ander te gebruiken; woorden na het programma worden eraan doorgegeven.
- Als `claude` ontbreekt of niet is aangemeld, zegt de chat dat, en wat je moet doen.
  De agentrij van de [Doctor](/docs/doctor) vindt `claude` op dezelfde manier en zegt
  of het is aangemeld.
- Afbeeldingen die je bij een bericht voegt (PNG, JPEG, GIF of WebP), worden als afbeeldingen naar Claude
  Code gestuurd; een ander soort afbeelding wordt bij zijn pad genoemd.
- Claude Code draait zijn eigen tools (bestanden lezen en bewerken, opdrachten uitvoeren,
  zoeken) en de tools van Editora als MCP-server, zoals hierboven. Zolang het de
  tools van Editora heeft, vragen een paar regels in zijn systeemprompt het die te verkiezen
  waar ze beter werken dan zijn eigen: diagnostiek na een bewerking,
  definities en verwijzingen in plaats van de tekst te doorzoeken, de laatste testrun,
  de lokale geschiedenis. Het kan nog steeds zijn eigen gebruiken. **Instellingen → AI-agent → De agent
  vragen de tools van Editora te verkiezen** zet dit uit; andere agents krijgen deze vraag
  niet. De lijst **Modus**
  is die van Claude Code: **Vragen** vraagt vóór elke wijziging en opdracht, **Bewerken**
  wijzigt bestanden zonder te vragen maar vraagt vóór opdrachten, **Plan** kijkt alleen;
  een plan goedkeuren schakelt over naar Vragen. **Auto** is de Auto-modus van Claude Code Desktop:
  Claude Code neemt de beslissingen over toestemming zelf, en controleert elke
  actie op risico. Waar je abonnement of het gekozen model geen Auto heeft, blijft Claude
  Code in een andere modus of valt het daarop terug, en de lijst Modus toont de modus
  waarin het draait. De lijst **Model** is die welke Claude Code je abonnement aanbiedt.
- Elke toestemming waar Claude Code om vraagt, is de gewone toestemmingskaart, met de
  diff van een bewerking en het menu voor de reikwijdte; er wordt niets in je instellingen van Claude Code
  geschreven. Waar de kaart geen menu voor de reikwijdte heeft, bewaart **Toestaan voor deze chat**
  de eigen regel van Claude Code alleen voor deze chat, en de knop noemt de regels die hij
  bewaart (bijvoorbeeld **Toestaan voor deze chat: Bash(git log:\*)**); alleen regels
  die een tool toestaan, worden bewaard, nooit een toegevoegde map of een wisseling van modus.
- Claude Code schrijft bestanden zelf in plaats van via de buffers van Editora. Voordat
  het een bestand wijzigt, in elke modus, bewaart Editora een kopie in de
  [lokale geschiedenis](/docs/local-history) en voegt het het bestand toe aan de
  wijzigingen van de beurt, zodat [Beoordelen](#reviewing-what-an-agent-changed) en Terugdraaien het zien. De
  wijziging wordt geweigerd als die kopie niet kan worden gemaakt, als de buffer van het bestand
  niet-opgeslagen wijzigingen heeft (sla ze eerst op of draai ze terug), of als het bestand de
  configuratie van Editora, versiebeheermetadata of de map `.editora` van een project is.
  Een opdracht die Claude Code uitvoert, kan nog steeds bestanden wijzigen zonder kopie. Als
  Claude Code een bestand heeft gewijzigd dat open is zonder niet-opgeslagen wijzigingen, toont het tabblad
  meteen de nieuwe tekst.
- **Stoppen** onderbreekt Claude Code; als het niet binnen een paar seconden stopt, wordt het
  beëindigd, en het volgende bericht pakt de chat weer op. Een chat heropenen uit
  **Chats** hervat de eigen sessie van Claude Code en toont de chat zoals hij was.
  Editora bewaart wat elke chat toonde (je prompts, met bijlagen bij naam genoemd
  maar niet gekopieerd, de antwoorden en de toolkaarten) in je
  configuratiemap, alleen voor jou leesbaar; de nieuwste 40 chats worden bewaard, en **Verwijderen…**
  verwijdert de kopie van een chat.

### Editora-agent

De **Editora-agent** is de eigen agent van Editora. Hij draait in de editor, zonder
iets te installeren, en praat met een modelaanbieder die je op zijn kaart kiest in
**Instellingen → AI-agent**, met een eigen sleutel en model, los van de AI-acties.
Elke aanbieder bewaart zijn eigen sleutel, dus van aanbieder wisselen stuurt nooit de sleutel van de ene
aanbieder naar een andere:

| Aanbieder | Endpoint | Sleutel |
| --- | --- | --- |
| DeepSeek (de standaard) | `https://api.deepseek.com/chat/completions` | nodig |
| OpenRouter | `https://openrouter.ai/api/v1/chat/completions` | nodig |
| LM Studio / Bionic | `http://127.0.0.1:1234/v1/chat/completions` | optioneel |
| Eigen | elke OpenAI-compatibele chat-completions-URL; een server-URL of een `/v1`-basis wordt aangevuld | optioneel |

- Elke prompt bevat een korte beschrijving van waar je naar kijkt: het
  actieve bestand, de cursorregel en de methode of klasse eromheen, de
  selectie, de open bestanden, en waar een gepauzeerde debugger stopte. Zo werkt "wat doet
  dit?" zonder code te plakken. **Editorcontext in prompts opnemen**
  zet ook dat uit.
- **Hij kijkt rond in het project zoals jij dat in de editor zou doen:** de **outline** van een bestand,
  de broncode van één symbool (**read_symbol**), **definitie**,
  **verwijzingen** en **hover** van de taalserver, **workspace-symbolen**,
  en voor de rest **read_file**, **search**, **list_files**,
  **diagnostiek** en **git status**. Elke aanroep is een rij in het paneel.
- **Hij wijzigt code** met **edit_file** (exacte tekst, één keer vervangen tenzij hij
  om elk voorkomen vraagt), **write_file** (een nieuw bestand, of een kort bestand
  in zijn geheel) en **rename_symbol** (de hernoeming van de taalserver, over bestanden heen;
  **Laatste refactoring ongedaan maken** draait haar terug). Zijn bewerkingen volgen de regels hierboven voor
  elke agent: een open bestand krijgt een niet-opgeslagen bewerking die ongedaan kan worden gemaakt, een bestand dat niet
  open is, wordt geschreven na een kopie in de lokale geschiedenis, en niets wat hij niet heeft gelezen, wordt
  overschreven. Na elke bewerking krijgt hij de **fouten en waarschuwingen van
  de taalserver** voor het bestand, zodat hij herstelt wat hij kapotmaakte zonder build.
- **Hij handelt in de editor:** **show_file** brengt een bestand op een regel naar voren,
  om je te laten zien waar hij het over heeft; **list_commands** en **run_command**
  vinden en voeren de eigen opdrachten van Editora uit (build, uitvoeren, testen, formatteren, een
  toolvenster), zoals jij dat vanuit het palet zou doen; **open_project** opent een map als
  project in een eigen venster, en laat deze chat waar hij is. Een
  opdracht uitvoeren of een project openen vraagt altijd eerst, in elke modus, met **Toestaan
  voor deze chat** voor die opdracht; de modus Plan biedt ze niet aan. Hij voert nooit
  opdrachten uit die de chat zouden beëindigen (afsluiten, herstarten, het project sluiten of
  wisselen), de AI-agent of de AI-schakelaars zouden aansturen, of een instelling voor plug-ins, vertrouwen
  of veiligheid zouden wijzigen.
- **Hij voert uit en test:** **run_tests** voert de test op een regel, een hele testklasse
  of alle tests van het project uit met de eigen testrunner van Editora, zodat de
  run verschijnt in het venster **Testresultaten**, en krijgt elke mislukking terug met de
  melding, stacktrace en locatie; **test_results** leest de laatste run, de jouwe
  of zijn eigen. **run_shell** voert een opdrachtregel (een build, een script, `git`) uit in
  de projectmap en krijgt de exitcode en uitvoer terug; lange uitvoer behoudt het
  begin en het einde. Beide vragen eerst, in elke modus, en de modus Plan biedt ze niet
  aan. **Toestaan voor deze sessie** of **Altijd toestaan in dit project** op een
  opdracht dekt alleen hetzelfde programma en subcommando (`git status` toestaan
  staat `git push` niet toe). Een opdracht waarvan het tweede woord geen gewoon
  subcommando is (een optie, zoals in `git --no-pager log`, of een pad), een opdracht die een
  shell, een interpreter, een andere opdracht of een andere machine draait (`bash`, `sh`,
  `python`, `node`, `env`, `xargs`, `sudo`, `ssh` en dergelijke), een opdracht waarvan het
  subcommando uitvoert wat erop volgt (`npm exec`, `uv run`, `docker run`) of instelt
  wat later draait (`git config`), en een opdracht die koppelt, doorsluist of omleidt,
  worden alleen voor die exacte tekst toegestaan, en alleen voor de sessie.
  Voordat een van beide draait, worden de bestanden die de agent bewerkte opgeslagen, zodat de run zijn
  wijzigingen ziet. **Stoppen** beëindigt een lopende opdracht (en wat die startte) of testrun.
  In een SSH-, WSL- of containerproject draait run_shell op die host,
  distributie of container (als het uitvoeren van opdrachten daar is aangezet en
  ervoor is toegestaan), en Stoppen beëindigt de opdracht daar ook.
- **Hij debugt de mislukte test:** **debug_test** voert één test (of zijn klasse) uit
  onder de debugger van Editora met de breakpoints die hij kiest, en krijgt terug
  waar de test stopte: de call stack en de variabelen van het gepauzeerde frame.
  Van daaruit **evaluate** een expressie in dat frame, **debug_step**
  (doorgaan, over, in, uit), **debug_state** en **debug_stop**. De
  sessie is die van het venster Debuggen zelf, dus je kunt meekijken of haar overnemen, en
  de breakpoints die hij zette, blijven in de marge. Een debugrun starten en
  evalueren (wat code kan uitvoeren) vragen eerst; **Toestaan voor deze chat** op een
  evaluatie dekt alleen diezelfde expressie. De modus Plan leest alleen de toestand.
  **breakpoints** toont, zet en verwijdert je breakpoints, zodat hij er een
  voor je kan achterlaten of zijn eigen kan wissen. In een [ADE](/docs/ade#the-agent-debugs-a-test)-sessie
  zonder IDE-venster op haar map voert de eigen debugger van de map de
  test in plaats daarvan uit.
- **Hij kent een Spring Boot-project:** **spring_mappings** vindt de handler van
  een URL, **spring_beans** toont hoe de beans verbonden zijn (en een injectie waarop geen
  bean antwoordt), en **spring_live** leest de mappings, beans of
  omgeving van de draaiende app. Alle drie lezen alleen; zie
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live).
- **Hij antwoordt in de editor, niet alleen in de chat:** **add_review_comment**
  laat een opmerking achter op regels, in de marge en het venster Reviewopmerkingen, die jij
  kunt beantwoorden en oplossen zoals elke reviewopmerking (hij kan threads ook opsommen, beantwoorden en
  oplossen); **propose_edit** toont een wijziging als diff die je kunt accepteren
  of afwijzen, en er verandert niets tenzij je accepteert; **show_on_map** leidt je
  langs de plekken waar zijn antwoord over gaat op de Projectkaart, een kaart per halte
  met zijn notitie ernaast, doorlopen met de routebalk (een niet-opgeslagen, alleen-lezen
  route: er wordt niets in het project geschreven). Geen van deze wijzigt zelf een bestand,
  dus de modus Plan behoudt ze.
- **Modi**, in de moduslijst van het paneel: **Bewerken** (de standaard) wijzigt bestanden
  zonder te vragen; **Vragen** vraagt vóór elke wijziging, met **Toestaan voor deze
  chat** om niet meer te vragen; **Plan** kijkt alleen en beschrijft wijzigingen.
- Opzoekingen bij de taalserver openen het bestand in een **tabblad op de achtergrond**, nooit je
  actieve, en die tabbladen sluiten als de beurt eindigt (een tabblad dat je intussen wijzigde of
  waar je naartoe ging, blijft). Elk pad blijft binnen de projectmap,
  en het lezen van bestanden ziet je niet-opgeslagen tekst.
- Een beurt stopt na 40 verzoeken aan het model, als dezelfde toolaanroep drie keer
  mislukt, of als hij exact dezelfde aanroep vijf keer doet (vanaf de derde krijgt hij
  te horen dat hij dat antwoord al heeft), en zegt dat; je volgende bericht laat hem
  verdergaan.
- **Geheimen blijven op je machine.** Voordat er iets naar het model gaat, worden elk
  toolresultaat (een bestand dat hij las, de uitvoer van een opdracht, zoekresultaten), de editorcontext
  en bijgevoegde bestanden gescand, en geheimen erin worden vervangen door
  `[REDACTED:<kind>]`: bekende sleutels en tokens (cloud, GitHub, GitLab, AI-aanbieders,
  Slack, Stripe, Google, JWT's), privésleutels (hele blokken, en het
  deel van een sleutel dat een regelbereik, de afgekapte uitvoer van een lange opdracht of een zoekresultaat toont),
  wachtwoorden in
  URL's, waarden die zijn toegekend aan namen zoals `password`, `token` of `api_key` in
  configuratie- en `.env`-bestanden (geen plaatshouders zoals `${API_KEY}` of
  `changeme`), de eigen API-sleutels van Editora, en de waarden van je omgevingsvariabelen
  waarvan de naam op een geheim wijst. De agent krijgt te horen dat er waarden zijn verborgen, en een
  schrijfactie die een plaatshouder terug in een bestand zou zetten, wordt geweigerd, zodat een echt
  geheim er nooit mee wordt overschreven. Wat je zelf typt, wordt verstuurd zoals je het
  typte. Toolrijen in het paneel tonen wat het model zag.
- **Hij doorstaat een slecht moment bij de aanbieder.** Een snelheidslimiet, een overbelaste
  of falende server of een verbroken verbinding wordt tot drie keer extra
  opnieuw geprobeerd, met wachttijden van 1, 2 en dan 4 seconden (of wat de aanbieder vraagt, hoogstens
  30), getoond als een gedachte; nooit als er al een deel van het antwoord is getoond. Als
  de chat niet meer in het contextvenster van het model past, wordt hij gecomprimeerd (zie
  hieronder) en wordt de stap opnieuw verstuurd; als één lange beurt het alleen vult, worden de
  oudere toolresultaten van die beurt ook weggelaten (de laatste paar blijven heel). Een beurt
  die mislukt nadat zijn tools draaiden, blijft in de chat, met een notitie van de fout,
  zodat de volgende prompt weet wat hij wijzigde. Een antwoord dat bij de lengtelimiet van het model werd afgekapt,
  gaat verder waar het stopte (hoogstens twee keer), en een antwoord dat alleen dacht en niets
  zei, wordt één keer om zijn antwoord gevraagd.
- De `AGENTS.md` en `CLAUDE.md` van het project worden aan het model gegeven als de
  instructies van het project.
- De kop van het paneel toont wat de chat tot nu toe heeft verbruikt en gekost, bijvoorbeeld
  *$0.0031 · 12k / 128k tokens*. De kosten gebruiken het eigen bedrag van de aanbieder als
  die er een geeft (OpenRouter), anders de lijstprijs; een model zonder bekende prijs
  toont alleen tokens.
- **Kostenlimiet per chat** (standaard $0.50; 0 voor geen): zodra een chat dat heeft uitgegeven,
  stopt de agent en zegt hij dat, in plaats van de volgende prompt te versturen. Begin een nieuwe
  chat, of verhoog de limiet.
- De modellijst in de kop van het paneel wisselt het model voor de rest van de
  chat. Een instelling die in Instellingen is gewijzigd, geldt vanaf de volgende chat.
- **Chats blijven bewaard tussen sessies.** Heropen er een uit de geschiedenislijst (**Agent: Sessie hervatten**, of `/history`) en de prompts, antwoorden en toolrijen komen
  terug, en het model heeft de hele chat weer. Er wordt niets opnieuw uitgevoerd: een toolaanroep
  die werd afgebroken (Editora werd afgesloten of crashte terwijl hij liep), verschijnt als mislukt,
  en de agent krijgt te horen dat hij al dan niet effect kan hebben gehad. De nieuwste 40
  chats worden bewaard, in de map `agent-chats` van de
  [configuratiemap](/docs/configuration#config-directory), alleen door jou leesbaar (op macOS en Linux zijn de
  map en elk bestand alleen van jou vanaf het moment dat ze worden gemaakt). Een chat
  die je verwijdert, blijft verwijderd, ook als zijn beurt nog liep.
- **Lange chats worden gecomprimeerd.** Als een verzoek drie kwart van het
  contextvenster van het model heeft gebruikt, worden de inhoud van oude toolresultaten weggelaten (de agent
  leest opnieuw wat hij nodig heeft) en, als dat niet genoeg is, vat de agent
  de oudste beurten samen en gaat hij verder vanuit de samenvatting. De laatste twee beurten blijven altijd
  heel. **/compact** doet het nu.
- De sleutel wordt bewaard zoals de sleutels van de AI-acties, onder
  [Waar API-sleutels worden bewaard](#where-api-keys-are-kept), en wordt geweigerd via
  gewone `http` naar alles behalve deze machine.

### Chats

De kolom **Chats** links in het paneel van de AI-agent somt de chats van dit project op,
nieuwste eerst, met wanneer elke chat het laatst is gebruikt en welke agent hem draaide; de
chat die open is, is gemarkeerd. Klik op een chat (of selecteer hem en druk op Enter) om hem te heropenen, met
zijn transcript als de agent dat opnieuw afspeelt (de Editora-agent doet dat). Typ in
**Chats zoeken** om op woorden in de titels te filteren. Klik met rechts op een chat (of druk op
F2 of Delete) om hem te **hernoemen** of te **verwijderen**; een chat van de Editora-agent verwijderen
verwijdert ook de opgeslagen kopie, zodat hij niet meer kan worden geopend. **Alle chats…**, onder een
lege lijst, opent de kiezer met de chats van elk project (**Agent: Sessie
hervatten**).

De kolom verschijnt vanzelf als het paneel breed is, zoals in de
[agent-indeling](#agent-layout); de klokknop in de kop van het paneel (of
**Agent: Chatlijst tonen/verbergen**) toont of verbergt hem, en die keuze blijft daarna bewaard.
De nieuwste 40 chats worden bewaard. De sessiezijbalk van het [ADE](/docs/ade)-venster
is dezelfde lijst: een chat die in een van beide wordt toegevoegd, hernoemd of verwijderd, verschijnt in
beide.

**Agent: Volgende chat** en **Agent: Vorige chat** (`Ctrl+Shift+]` en
`Ctrl+Shift+[`, `Cmd` op een Mac; `Ctrl+Alt+Shift+]` en `[` in het sneltoetsenschema Sublime
op Linux en Windows, waar de kortere toetsen vouwen) openen de chat eronder of erboven
in de lijst, of de kolom nu zichtbaar is of niet. Een worktree-chat brengt zijn venster
naar voren, en de volgende stap gaat van daaruit verder.

### Chats in hun eigen worktrees

**Agent: Nieuwe chat in worktree…** (ook **Nieuwe chat in worktree…** in de kolom
Chats) begint een chat die los van je bestanden werkt: hij vraagt wat de agent
moet doen, maakt daarvoor een Git-worktree naast de repository
(`<repo>-agent-<task>`, op een nieuwe branch `agent/<task>` vanaf de branch waarop je
staat; als er nog een branch met die naam van een eerdere chat is, wordt de volgende vrije naam
genomen, `agent/<task>-2` enzovoort), opent hem in een eigen venster in de [agent-indeling](#agent-layout), en
stuurt de taak daarheen als eerste prompt. Begin er zoveel als je wilt; elke chat loopt
zelfstandig terwijl jij doorwerkt, en geen enkele raakt de bestanden van de andere of
de jouwe. Een project dat je vertrouwt, laat zijn worktrees mee vertrouwen.

**Agent: Overdragen aan worktree…** doet hetzelfde voor een chat die al loopt,
als die groter blijkt dan je dacht. Hij maakt de worktree vanaf de
branch waarop je staat, genoemd naar de titel van de chat, verplaatst je niet-vastgelegde wijzigingen
daarheen (ook nieuwe bestanden; die verlaten deze map), en dezelfde chat gaat verder in het
venster van de worktree, met zijn hele geschiedenis. Dit venster begint een nieuwe chat. Het
werkt voor chats van de Editora-agent, tussen beurten, met elk open bestand opgeslagen.

De kolom Chats van het hoofdvenster somt deze chats ook op, elk met zijn branch en
of zijn agent **bezig** is of **wacht op jou** (een vraag die hij stelde).
Klikken op een chat brengt zijn venster naar voren (of opent het, en heropent de chat). Het menu van een
worktree-chat voegt toe:

- **Samenvoegen in \<branch\>**: commit alles wat de chat in zijn worktree wijzigde
  (met de titel van de chat als bericht, terwijl je commit-hooks draaien) en voegt
  zijn branch samen met de branch waarop je staat, zoals **Git: Samenvoegen met huidige branch…** doet, na
  een vraag. Niet zolang zijn agent nog bezig is, en niet zolang bestanden in het
  venster van zijn worktree niet zijn opgeslagen (de commit neemt wat op schijf staat): sla ze
  eerst op.
- **Worktree verwijderen…**: sluit zijn venster (en vraagt naar niet-opgeslagen werk) en
  verwijdert de worktree, na een vraag, zoals **Git: Worktrees beheren…** doet. De branch
  blijft.

Als de agent van een venster dat je niet gebruikt je iets vraagt of
zijn beurt afrondt, plaatst Editora een bureaubladmelding met de map van het venster, zodat
je chats kunt laten lopen en terugkomen als er een je nodig heeft. Zet dat uit met
**Instellingen → AI → Laat het me weten als een chat in een ander venster me nodig heeft**.

### Agent-indeling

**Beeld: agent-indeling** (onder AI → Chats, `Ctrl+Shift+H`, `Cmd+Shift+H` op een Mac)
geeft de chat van de AI-agent het hele venster, voor als je een taak delegeert in plaats
van haar zelf te coderen. Er herstart niets: hetzelfde venster, dezelfde buffers, taalservers
en chat. De werkbalk en de toolvensterbalken verdwijnen; de menubalk,
de tabbladen en de statusbalk blijven, en de statusbalk begint met de eigen
regel van de chat: de modus, hoe vol de context is, en wat hij heeft verbruikt.

De chat is één gecentreerde kolom: de titel bovenaan, het gesprek, en de
prompt met de modus en het model eronder. Stappen die alleen kijken (een
bestand lezen, zoeken), vouwen samen tot één rustige regel die je kunt openen. Een wijziging die de agent maakt,
verschijnt open, met de eerste gewijzigde regels en **Diff naast de chat openen**; ze
sluit weer als je volgende prompt begint. **Agent: Elke stap tonen** opent
elke rustige regel, elke tooluitvoer en elke gedachte van de chat, voor als je precies wilt zien
wat de agent deed; voer de opdracht nog eens uit om alles terug te zetten zoals het was.

Naast de lijst Chats openen de links onder **Werkruimte** de vensters Project, Commit, Terminal,
Testresultaten, Problemen en Debuggen naast de chat, elk met wat het nu
bevat (de gewijzigde bestanden, de laatste testrun, de problemen). Als de agent
je een bestand toont, of als je er een opent vanuit een toolrij of **Bekijken**, komt de editor
naast de chat; de indeling blijft aan. **Agent: Naar de chat**
(`Ctrl+Shift+J`), de knop bovenaan de chat, of een klik op de chatregel van de
statusbalk sluit wat naast de chat staat en geeft hem het venster weer.
Voer **Beeld: agent-indeling** opnieuw uit om de indeling te verlaten. Elk venster onthoudt haar
met zijn project; de Zen- en Expertmodus beëindigen haar, en zij beëindigt die.

`Ctrl+Shift+N` of `Ctrl+Shift+U` (`Ctrl+Alt+J` in het sneltoetsenschema IntelliJ IDEA)
begint een nieuwe chat en `Ctrl+Shift+.` toont of verbergt de lijst
Chats (`⇧⌘U` en `⇧⌘.` op een Mac). Vanuit een terminal opent `editora --agent .` een project
op deze manier, en `--prompt "…"` en `--resume` sturen een eerste prompt of heropenen de
laatste chat van het project (zie [Opdrachtregel](/docs/cli#flags)).

### Code aan de prompt toevoegen

Drie opdrachten zetten code in de prompt die je aan het schrijven bent, zonder hem te versturen, zodat
je je vraag eronder kunt toevoegen:

- **Agent: Selectie aan prompt toevoegen**: de geselecteerde regels, of de regel van de cursor,
  met het pad van het bestand en de regelnummers.
- **Reviewthread aan agentprompt toevoegen**: de [reviewthread](/docs/code-review)
  bij de cursor, de opmerkingen ervan en de regels zoals ze nu zijn.
- **Diff: Wijziging aan agentprompt toevoegen**: de wijziging bij de cursor van een diff (verplaats die
  met de volgende en vorige wijziging van de diff), als unified hunk.

Elke opdracht opent het paneel van de AI-agent en voegt een blok toe na wat je al hebt
geschreven. Om de agent een thread in plaats daarvan meteen te laten oplossen, gebruik je **Reviewthread
oplossen met agent**.

### Beoordelen wat een agent heeft gewijzigd

Elke beurt van de AI-agent (een prompt en het antwoord erop) bewaart de bestanden die hij schreef zoals ze
waren vóór zijn eerste schrijfactie. Bewerkingen van een [MCP](/docs/mcp)-client worden op
dezelfde manier bewaard; die hebben geen beurten, dus ze tellen als één beurt tot er twee minuten voorbijgaan
zonder bewerking. Claude Code in een terminal wordt ook gevolgd als zijn Editora-plug-in
is geïnstalleerd: voordat het een bestand schrijft, vertelt de hook van de plug-in dat aan Editora,
dat het bestand bewaart zoals het was, en elke beurt van Claude Code wordt hier één beurt. Als een beurt bestanden heeft gewijzigd, zegt de statusbalk hoeveel, en
eindigt een beurt van de AI-agent met een balk waarvan **Bekijken** en **Ongedaan maken** doen wat de twee
opdrachten hieronder voor die beurt doen. Zodra Editora die beurt niet meer bewaart (het
bewaart de laatste 20, minder bij heel grote bestanden), zeggen de knoppen van de balk dat.

- **In de editor** heeft elke regel die een agent wijzigde en die je nog niet hebt beoordeeld,
  een oranje markering in de marge, naast de Git-balk (een wig waar hij
  regels verwijderde), en in de minimap. De markeringen vergelijken het bestand met de tekst
  die je het laatst beoordeelde, dus ze blijven kloppen terwijl je typt. Klik op een markering, of gebruik
  **Agent: Wijziging bekijken** (`agent.peekChange`), voor een kaart die toont wat de
  wijziging verving, met **Houden** (de markering verdwijnt, de tekst blijft) en **Ongedaan maken**
  (de oude regels komen terug als één bewerking, die Bewerken → Ongedaan maken terugdraait).
  **Agent: Volgende wijziging** en **Agent: Vorige wijziging** gaan van de ene naar de andere;
  **Agent: Wijziging houden**, **Agent: Wijziging ongedaan maken**, **Agent: Alle wijzigingen in bestand
  houden** en **Agent: Alle wijzigingen in bestand ongedaan maken** werken bij de cursor of op het
  hele bestand. Je eigen bewerkingen binnen een wijziging van een agent tellen als deel ervan tot
  je haar houdt. Direct nadat je typte, voordat de markeringen bij zijn, doen Houden
  en Ongedaan maken niets en vragen ze je het zo dadelijk opnieuw te proberen; in een ingeperkt
  bestand vraagt Ongedaan maken van een wijziging die buiten het gebied reikt je eerst om het
  gebied te verbreden. Voor een bestand dat de agent aanmaakte, toont Alles ongedaan maken het bestand in de
  projectboom, voor Verwijderen daar. De markeringen blijven tot je de
  wijzigingen houdt of Editora sluit, en reiken terug over de laatste 20 beurten.
- Buiten de editor heeft een bestand met te beoordelen agentwijzigingen een oranje stip op
  zijn tabblad en een oranje markering in de projectboom, open of niet, en de statusbalk
  telt de bestanden (*2 bestanden met agentwijzigingen te beoordelen*). Klik op het
  aantal, of gebruik **Agent: Volgende wijziging beoordelen** (`agent.reviewNext`), om naar
  de volgende wijziging te gaan: in het actieve bestand, of de eerste van het volgende bestand. De
  samenvattingsbalk van een beurt heeft **Alles houden**, dat elke wijziging van de beurt houdt,
  en **Alles opslaan**, dat de open bestanden opslaat die de beurt niet-opgeslagen achterliet (een bestand
  dat een agent schreef terwijl het gesloten was, staat al op schijf). Je kunt de
  Editora-agent ook vragen om op te slaan: zijn tool **save_file** slaat de bestanden op die je noemt, als
  een bewerking (de modus Vragen vraagt eerst, de modus Plan slaat niet op).
- **Agent: Wijzigingen beoordelen** opent de laatste beurt die bestanden wijzigde als één
  reviewtabblad: elk bestand van vóór de beurt, tegenover het bestand nu. De rechterkant
  is je bestand, dus je kunt een enkele wijziging terugnemen vanaf links, zoals in elke
  diff van je bestand.
- **Beurt terugdraaien**, boven die review (of **Agent: Beurt terugdraaien**), zet elk
  bestand dat de beurt wijzigde terug zoals het vóór de beurt was, na een vraag. Elk bestand
  krijgt één bewerking die ongedaan kan worden gemaakt, en er wordt niets opgeslagen. Een bestand dat de beurt aanmaakte, wordt
  aan jou overgelaten om te verwijderen. De statusbalk telt de bestanden die zijn teruggezet, niet een
  bestand dat alleen-lezen is, al was zoals het was, of verwijderd is. Een oudere beurt terugdraaien
  neemt ook terug wat latere beurten in dezelfde bestanden wijzigden; de vraag
  noemt die beurten.
- **Agent: Wijzigingen sinds laatste beoordeling beoordelen** toont alleen wat agents wijzigden
  nadat je het laatst een van deze reviews opende. Elk bestand wordt getoond zoals je het
  toen zag, tegenover het bestand nu. Een bestand dat je nooit hebt beoordeeld, wordt getoond van vóór
  de eerste schrijfactie van de agent, en een bestand zonder iets nieuws sindsdien wordt weggelaten. Elke
  review van agentwijzigingen die je opent, telt als het zien van de bestanden ervan.
- **De bereikschakelaar** staat bovenaan deze reviews: **Laatste beurt**, **Sinds
  beoordeling**, **Niet vastgelegd** en **Branch**. Kies er een en de review ervan opent in
  plaats van die waarin je zit, zodat de review naast de chat volgt wat je
  wilt zien. **Niet vastgelegd** is elke wijziging sinds de laatste commit, nieuwe bestanden
  inbegrepen. **Branch** is wat deze branch wijzigt sinds hij van de standaard-branch
  afsplitste (die van origin, anders main, master, trunk of develop), niet-vastgelegde wijzigingen
  inbegrepen, zoals zijn pull request het zou tonen. **Agent: Niet-vastgelegde wijzigingen
  beoordelen** en **Agent: Wijzigingen van de branch beoordelen** openen die twee vanuit het
  opdrachtpalet.

De laatste 20 beurten worden bewaard zolang het venster open is, samen hoogstens
ongeveer 64 MB bestandstekst; daarboven gaan de oudste beurten het eerst, en een beurt die
weg is, kan niet meer worden beoordeeld of teruggedraaid. Een schrijfactie die de agent werd geweigerd,
of die mislukte, hoort niet bij zijn beurt. Als er meer dan één beurt is bewaard, vragen beide
opdrachten eerst welke beurt, de nieuwste bovenaan.

Voordat een beurt voor het eerst een bestand wijzigt dat open is, bewaart de [lokale geschiedenis](/docs/local-history)
het bestand zoals het was, gelabeld met de beurt (bijvoorbeeld *Vóór Beurt 3 ·
Claude Code*), zodat de beurt ook een herstelpunt heeft nadat het venster sluit. Een
bestand dat werd geschreven terwijl het niet open was, krijgt al een rij *Vóór schrijven door agent*.

Opdrachten: `tool.agent` (het toolvenster), `agent.addSelection`, `agent.copyLastAnswer`, `agent.reviewNext`, `agent.peekChange`, `agent.keepChange`, `agent.undoChange`, `agent.nextChange`, `agent.previousChange`, `agent.keepFile`, `agent.undoFile`, `agent.fixProblemAtCaret`, `agent.permission.allow`, `agent.permission.allowAlways`, `agent.permission.reject`, `agent.reviewChanges`, `agent.reviewSinceLastReview`, `agent.reviewUncommitted`, `agent.reviewBranch`, `agent.revertTurn`, `agent.newSession`,
`agent.resumeSession`, `agent.selectClient`, `agent.selectMode`,
`agent.selectModel`, `agent.stop`. AI zit achter een hoofdschakelaar **AI inschakelen**
(standaard uit) in **Instellingen → AI**.

![Het tabblad MCP-agent: wijzigingen (2 bestanden): een knop Beurt terugdraaien, de twee gewijzigde bestanden met elk een selectievakje en 0 van 2 bekeken, en een diff naast elkaar van het eerste bestand, vóór de agent links en de werkmap rechts](/screenshots/docs/agent-review-changes.png "Alles wat een agent in één beurt wijzigde, bestand voor bestand.")

## Providers

Kies een provider in Instellingen:

- **Anthropic API**: de API-sleutel komt uit de omgevingsvariabele `ANTHROPIC_API_KEY`
  of uit een waarde in Instellingen; de modellen zijn instelbaar.
- **Lokaal (OpenAI-compatibel)**: richt elke AI-functie op **LM Studio**,
  **Ollama** of een andere OpenAI-compatibele server. Hij heeft een eigen endpoint, actiemodel
  en inline model, en een optionele sleutel voor een server die erom vraagt.
- **LM Studio / Bionic**: een aparte lokale provider met een eigen endpoint,
  actiemodel, inline model en optioneel token. Hij kan ook het model leveren
  voor de ACP-agentvoorinstelling **OpenCode** zonder configuratiebestanden van OpenCode te schrijven.
  Installeer voor de voorinstelling de OpenCode CLI, kies **LM Studio / Bionic** op de
  pagina AI-acties en vul het model ervan in (de voorinstelling heeft er een nodig; de AI-acties
  zelf hoeven niet ingeschakeld te zijn). Een gewijzigd model, endpoint of token geldt
  vanaf de volgende agentsessie.
- **Editora-agent**: de AI-acties gebruiken de aanbieder, het endpoint, het model en de sleutel van de
  [Editora-agent](#editora-agent), zodat één sleutel van DeepSeek of OpenRouter
  beide bedient. De velden op de pagina AI-acties tonen die waarden maar kunnen ze niet
  wijzigen; wijzig ze op de kaart van de Editora-agent. Inline aanvullen gebruikt hetzelfde
  model.
- **Codex**: gebruik de zelf geïnstalleerde adapter `codex-acp` en een bestaande
  aanmelding bij Codex voor elke AI-actie. Installeer beide met
  `npm install -g @agentclientprotocol/codex-acp @openai/codex`, en meld je dan aan
  met `codex login`. De gewone `codex` start een terminalprogramma en kan
  hier niet worden gebruikt. Deze acties gebruiken
  aparte sessies met alleen tekst en laten je agentchat intact. Codex heeft een
  eigen veld **Model** (leeg gebruikt de standaard van Codex). Inline aanvullen is
  niet beschikbaar met deze provider, en hij neemt geen API-sleutel of endpoint.
- **Claude Code CLI**: elke AI-actie loopt via het officiële programma `claude`,
  aangemeld met `claude auth login`, zodat ze je Claude-abonnement Pro, Max,
  Team of Enterprise gebruikt in plaats van een API-sleutel. Het is hetzelfde programma dat de
  client **Claude Code CLI** van de AI-agent gebruikt: stel het pad één keer in, onder
  **Instellingen → AI-agent → Claude Code CLI** (leeg vindt `claude` in je
  `PATH` of in `~/.local/bin`). Elke actie start `claude` één keer, in een lege
  tijdelijke map, met al zijn tools en MCP-servers uitgeschakeld: het
  antwoordt alleen, en Editora past de tekst toe. Het draait in de veilige modus van Claude Code,
  zodat je eigen opzet erbuiten blijft: er gaat geen `CLAUDE.md`-bestand of automatisch geheugen
  mee met de prompt, en je hooks, geïnstalleerde plug-ins en hun skills,
  eigen opdrachten, agents en uitvoerstijlen worden niet geladen. Je aanmelding en
  het model werken zoals gewoonlijk; instellingen die je organisatie beheert (beleidsinstellingen),
  gelden nog steeds. Een `claude` die te oud is voor de veilige modus (`claude --help` toont of
  `--safe-mode` bestaat), laadt je opzet zoals het in een terminal zou doen. Annuleren of een
  time-out beëindigt `claude` en elk programma dat het startte. **Model** is optioneel (`haiku`,
  `sonnet`, `opus` of een volledige model-id; leeg gebruikt de standaard van de CLI). **Verbinding
  testen** controleert dat `claude` wordt gevonden en is aangemeld zonder iets
  uit te geven, en dat het model leeg is, een van de aliassen van de CLI of een volledige
  modelnaam: een verkeerd gespelde alias zoals `sonet` wordt rood in plaats van een groen
  label waarvan alle acties zouden mislukken. Met Codex of de Claude Code CLI
  gekozen toont de pagina AI-acties de eigen opmerking van die provider onder
  **Provider** en verbergt ze de rijen voor endpoint, API-sleutel en inline model, en zijn
  **Endpoint instellen**, **API-sleutel instellen…** en **Aanvullingsmodel instellen** in het menu AI
  grijs. Inline aanvullen is niet beschikbaar met deze provider, en hij neemt
  geen API-sleutel of endpoint.

Als de AI-acties zijn ingeschakeld en verbonden, heeft het rechtsklikmenu van de editor een
submenu **AI-acties** met elke actie die op de selectie of de
cursor werkt (Uitleggen, Reviewen, Repareren, Fout uitleggen, Naam voorstellen, Herschrijven en de andere
bewerkingen). Gegenereerde buffers `explanation.md`, `review.md` en `error.md` tonen de
provider en het antwoordmodel als de server dat meldt. Een verzoek dat mislukt,
of eindigt voordat er tekst kwam, sluit het lege resultaattabblad dat het opende (Uitleggen,
Reviewen, Fout uitleggen, de reviewwalkthrough en Tests genereren); de statusbalk
zegt waarom.

Elke provider heeft zijn **eigen** opgeslagen sleutel, endpoint en modellen: de velden in Instellingen
tonen alleen die van de gekozen provider, dus van provider wisselen stuurt nooit
de sleutel van de ene provider naar de server van een andere. De terugvaloptie `ANTHROPIC_API_KEY` geldt alleen voor de provider
Anthropic. En Editora hangt geen sleutel aan een gewoon `http://`-endpoint op een andere
machine: het weigert voordat het verbinding maakt en vraagt je `https` of een loopbackadres
te gebruiken, zodat je sleutel nooit onversleuteld over het netwerk gaat. Gewone http op
`127.0.0.1` (de gebruikelijke weg voor lokale inferentie) blijft werken.

### Waar API-sleutels worden bewaard

Een sleutel die in Instellingen wordt getypt, voor elke provider, wordt bewaard in de **sleutelhanger van het
systeem**: de macOS-sleutelhanger, Windows Credential Manager, of de Secret
Service op Linux (GNOME Keyring of KWallet, via libsecret). Een sleutel die in
`settings.json` wordt gevonden terwijl er een sleutelhanger beschikbaar is, verhuist bij het starten naar de sleutelhanger;
hij verlaat het bestand pas nadat de sleutelhanger hem heeft opgeslagen en dezelfde
tekst heeft teruggegeven. De opmerking onder **API-sleutel** op de pagina AI-acties
zegt waar de sleutels staan.

Waar geen sleutelhanger antwoordt (libsecret is niet geïnstalleerd, of er draait geen Secret Service,
zoals op een machine zonder scherm of in een SSH-sessie), worden sleutels opgeslagen in een
eigen versleuteld bestand, `keys/secrets.enc` in je
[configuratiemap](/docs/configuration) (`~/.editora/keys/secrets.enc`), nooit in
`settings.json`. Het is versleuteld met AES-256-GCM onder een willekeurige sleutel die Editora
ernaast genereert, `keys/secrets.key`; waar het bestandssysteem rechten heeft,
zijn de map en beide bestanden alleen door jou leesbaar. De opmerking zegt dat. Hetzelfde
gebeurt als de sleutelhanger die je sleutels bevat bij een start niet antwoordt (een
sleutel die in die sessie wordt getypt, gaat naar het bestand, en verhuist naar de sleutelhanger zodra die
weer antwoordt) en als de sleutelhanger een sleutel weigert.

Een sleutel die een oudere versie van Editora in `settings.json` achterliet, of in een back-up
daarvan, wordt bij de volgende start naar de sleutelhanger of het versleutelde bestand verplaatst en
in het bestand leeggemaakt. Als `secrets.enc` niet kan worden ontsleuteld, zegt de opmerking dat en
leest Editora het alsof het geen sleutels bevat; een sleutel opslaan zet het oude bestand dan opzij
in plaats van het te overschrijven. Het bestand beschermt sleutels tegen iedereen die je
instellingen kopieert, niet tegen iemand die je hele configuratiemap als jou kan lezen. Op een
gedeelde machine zonder sleutelhanger kun je het veld voor Anthropic leeg laten en
in plaats daarvan `ANTHROPIC_API_KEY` in je omgeving zetten.

AI-API-sleutels worden nooit geëxporteerd, en [Instellingensynchronisatie](/docs/settings-sync) neemt ze nooit
mee, waar ze ook worden bewaard. **Standaardwaarden herstellen** behoudt je sleutels; zie
[Exporteren en terugzetten](/docs/configuration#export-and-reset).

## Wat je machine verlaat

AI-acties sturen het volgende naar de provider die je koos: de API van Anthropic,
het endpoint dat je instelde voor een lokale provider of LM Studio, of de adapter
`codex-acp` die op je machine draait voor Codex, of het programma `claude`
op je machine (en van daaruit Anthropic) voor de Claude Code CLI. De externe
clients van de AI-agent, waaronder de Claude Code CLI, sturen wat jij en hun eigen tools ze
geven naar hun eigen dienst.

- **Commitbericht genereren** stuurt de gestagede diff (`git diff --cached`).
- **Uitleggen** stuurt de geselecteerde tekst en de naam van de taal van het bestand.
- **Herschrijven** stuurt de geselecteerde tekst, de naam van de taal en je instructie.
- **Repareren**, **Vereenvoudigen**, **Types toevoegen**, **Omzetten**, **Documentatie toevoegen**, **Tests
  genereren** en **Reviewen** sturen de geselecteerde tekst en de naam van de taal. Repareren stuurt ook
  de meldingen van de taalserver voor die regels, en Tests genereren de
  naam van het bestand.
- **Fout uitleggen** stuurt de melding van het probleem en tot 12 regels aan elke
  kant ervan, of de geselecteerde tekst als er geen probleem onder de cursor is.
- **Naam voorstellen** stuurt de naam onder de cursor en tot 25 regels aan elke
  kant ervan.
- **Regex op basis van beschrijving** en **Shellopdracht op basis van beschrijving** sturen wat
  je typte (en, voor de opdracht, de gebruikelijke shell van je platform).
- **Beschrijving van pull request schrijven** stuurt de commitonderwerpen van de branch en
  de vastgelegde diff ervan ten opzichte van de basisbranch (`git diff base...HEAD`).
- **Uitleggen met AI** op een kaart van de [Projectkaart](/docs/project-map-code#explain-with-ai)
  stuurt de code die de kaart toont; **Map uitleggen met AI** stuurt de
  inhoudslijst van de map (tot 200 namen, verborgen namen weggelaten) en de eerste 16 KB
  van de tekst-README ervan (`README`, `README.md`, `.txt`, `.rst`, `.adoc`…; een
  binair bestand met zo'n naam wordt niet gestuurd).
- **Reviewwalkthrough met AI-acties** stuurt de diff van elk beoordeeld bestand, tot
  80.000 tekens in totaal.
- Een gestagede diff, of een selectie die naar Uitleggen wordt gestuurd, van meer dan 120.000 tekens
  wordt op die lengte afgekapt. Herschrijven stuurt een selectie boven die lengte helemaal
  niet.
- **Geheimen worden verborgen** voor de acties die alleen lezen: het commitbericht,
  de beschrijving van een pull request, Uitleggen, Reviewen, Fout uitleggen, de
  reviewwalkthrough en Uitleggen van de Projectkaart. Voordat ze worden verstuurd, worden sleutels, tokens,
  wachtwoorden in URL's, waarden die zijn toegekend aan namen zoals `password` of `api_key`,
  de API-sleutel van de gekozen provider en de waarden van je omgevingsvariabelen
  met een geheime naam vervangen door `[REDACTED:<kind>]`, zoals bij de
  [Editora-agent](#editora-agent). De acties die je tekst vervangen (Herschrijven,
  Repareren, Vereenvoudigen en de andere) en Tests genereren sturen de selectie zoals ze is,
  omdat hun antwoord wordt teruggeschreven.
- **Inline aanvullen** stuurt de naam van de taal en de tekst rond de cursor,
  tot 4.000 tekens ervoor en 1.000 erna, één keer per typpauze. Het
  vraagt alleen iets als de cursor aan het einde van een regel staat.

De **AI-agent** krijgt je prompt. Met **Editorcontext in prompts opnemen**
aan (de standaard; `view.toggleAgentContext`) krijgt elke prompt ook
het pad van het actieve bestand, de cursorregel en de eerste 200 tekens van een eventuele
selectie voorafgaand. Al het andere dat de agent leest, vraagt hij zelf op, binnen de grenzen
die zijn opgesomd onder [AI-agent](#ai-agent).

De **Editora-agent** stuurt zijn gesprek naar de aanbieder op zijn kaart: je
prompts, zijn antwoorden, de `AGENTS.md` en `CLAUDE.md` van het project, bij elke
prompt de editorbeschrijving hierboven (paden, de cursorregel en het symbool, tot
4.000 tekens van de selectie, en het gepauzeerde frame van de debugger), en het resultaat
van elke tool die hij aanroept: de delen van de bestanden van het project, outlines, zoekresultaten,
diagnostiek en Git-status waar hij om vroeg, tot 20.000 tekens per resultaat.

De tekst van een open [versleuteld bestand](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file)
wordt nooit verstuurd: AI-acties weigeren het, en de editorcontext van de agent laat de
selectie ervan weg.

## Gerelateerd

Voor een venster dat rond agentsessies is gebouwd in plaats van rond bestanden, met een worktree,
een diff en een terminal per chat, zie de [ADE](/docs/ade).

Om een externe agent Editora te laten besturen (in plaats van dat Editora een
model aanroept), zie de [MCP-server](/docs/mcp).
