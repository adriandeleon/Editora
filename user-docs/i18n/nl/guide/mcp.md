---
title: MCP-server
description: "Laat een LLM-agent de toestand van de editor bekijken en opdrachten uitvoeren via een ingebouwde Model Context Protocol-server."
source: e6aa0442acfb
---

Editora kan een kleine [Model Context Protocol](https://modelcontextprotocol.io)-server
in de editor draaien, zodat een LLM-agent (bijvoorbeeld Claude Code) kan zien waar
je aan werkt en kan handelen via de eigen opdrachten van Editora. Hij staat **standaard uit**
en wordt beschermd door een dialoogvenster met een beveiligingsmelding; schakel hem in via **Instellingen → MCP-server**.

Sessies in de [ADE](/docs/ade) krijgen de tools van Editora zonder die instelling. Als
die uit staat, draait de server nog steeds voor hen, maar alleen zij kunnen hem aanroepen: de agent van elke sessie
heeft een eigen sleutel, en zijn aanroepen blijven in zijn eigen map. MCP-clients
die je zelf verbindt, worden geweigerd tot je de instelling aanzet. **Instellingen → AI-agent
→ De agent de tools van Editora geven** zet de tools van de sessies uit.

## Wat hij aanbiedt

Een HTTP/JSON-RPC-server die **alleen op loopback** luistert, met **bearer-token-authenticatie**, biedt
deze tools aan, in vier groepen:

| Groep | Tools |
| --- | --- |
| **Lezen** | `list_open_files`, `list_tabs`, `read_buffer`, `get_selection`, `get_diagnostics`, `document_symbols`, `lsp_definition`, `lsp_references`, `lsp_hover`, `workspace_symbols`, `local_history`, `test_results`, `debug_state`, `spring_beans`, `spring_mappings`, `spring_live`, `git_status`, `todo_scan`, `find_in_files`, `list_commands` |
| **Schrijven** | `edit_buffer` (bewerkingen met str-replace die ongedaan kunnen worden gemaakt), `propose_edit` (dezelfde bewerking, eerst aan jou getoond om te accepteren of af te wijzen), `save_buffer` |
| **Acties** | `open_file`, `execute_command`, [`debug_test`, `debug_step`, `evaluate`, `debug_stop`, `breakpoints`](#debugging) |
| **Review** | `list_review_comments`, `add_review_comment`, `reply_to_review_comment`, `resolve_review_comment` |

Een chat die de ADE draait, krijgt ook `start_session`, `send_to_session` en
`list_sessions`, om zijn [nevensessies](/docs/ade#side-sessions) te starten en te bereiken,
en `terminal_read`, dat het [Terminal-paneel](/docs/ade#terminal) van
zijn map leest: de namen van de tabbladen en de laatste regels (hooguit 400) van het actieve tabblad
of een genoemd tabblad, met geheimen verborgen. Het leest alleen; geen enkele tool typt in je
terminal. Ze zijn aan die chat gekoppeld door een token in de omgeving van zijn MCP-relay,
zodat MCP-clients die je zelf verbindt ze nooit zien.

Zo kan een agent de actuele toestand bekijken, **bewerkingen maken die ongedaan kunnen worden gemaakt**, en de editor besturen
via hetzelfde opdrachtenregister dat het palet gebruikt. Hij draait op de ingebouwde
HTTP-server van de JDK, dus er komt geen nieuwe afhankelijkheid bij.

Elke tool zegt of hij alleen leest (`readOnlyHint`), en de tools die
iets veranderen, zeggen of de wijziging verloren kan gaan (`destructiveHint`): `save_buffer`
schrijft een bestand en `execute_command` kan alles uitvoeren, terwijl `edit_buffer` ongedaan
kan worden gemaakt en in de buffer blijft. Een agent kan dit gebruiken om te beslissen wat hij
je vraagt voordat hij een tool aanroept.

### Resources

Naast tools biedt de server **resources** aan, die een agent kan opsommen, lezen
en volgen:

| Resource | Wat hij leest |
| --- | --- |
| `file:///…` | De actuele tekst van elk bestand dat in het venster open is, niet-opgeslagen wijzigingen inbegrepen |
| `editora://diagnostics` | De diagnostiek van de taalserver voor elk open bestand, per pad (JSON) |
| `editora://reviews` | De open [reviewthreads](/docs/code-review) van de repository van het venster (JSON) |
| `editora://git/status` | De Git-status van het venster: branch, upstream, voor/achter, gewijzigde bestanden (JSON) |

Alleen open bestanden zijn resources: een bestand dat niet open is in Editora, kan
zo niet worden gelezen. Een agent die resources volgt, hoort het wanneer je een bestand opent of sluit
en wanneer een gevolgd bestand, de diagnostiek of de Git-status verandert. Editora kijkt
één keer per seconde, en alleen zolang er een agent luistert.

### Protocolversies

De server spreekt de huidige MCP-revisie, **2026-07-28**, en de eerdere
van **2024-11-05** tot **2025-11-25**. Een agent op een oudere revisie begint
met `initialize` en krijgt de revisie waar hij om vroeg; een agent op de huidige
revisie vraagt het met `server/discover`. Claude Code vindt zelf de juiste.

### Bewerken en opslaan

`edit_buffer` vervangt `old_text` door `new_text` in een open buffer, via de
geschiedenis voor ongedaan maken van de editor. Er wordt niets naar schijf geschreven tot `save_buffer`.

- `old_text` moet de exacte tekst zijn die moet worden vervangen en moet één keer in de
  buffer voorkomen, tenzij `replace_all` gelijk is aan `true`.
- Om de hele tekst van de buffer te vervangen, geeft de agent
  `replace_whole_buffer: true` en geen `old_text` mee. Een bewerking met een ontbrekende of lege
  `old_text` wordt geweigerd, en nooit uitgebreid tot de hele buffer. Het vervangen van de hele buffer
  wordt ook geweigerd als de buffer is gewijzigd sinds de agent hem voor het laatst las
  met `read_buffer`; hij leest de buffer dan opnieuw en probeert het nog eens.

### Voorgestelde bewerkingen

`propose_edit` neemt de argumenten van `edit_buffer` en een optionele `reason`, en
toont je de bewerking voordat ze wordt doorgevoerd: een tabblad **Voorgesteld** met een diff van de
buffer nu en erna, de reden van de agent, **Afwijzen** en **Accepteren**. De agent
wacht op je antwoord, tot 4 minuten.

- **Accepteren** past de bewerking toe als één stap die ongedaan kan worden gemaakt. Er wordt niets opgeslagen.
- **Bewerken** toont de voorgestelde tekst in een editor in plaats van de diff, zodat je
  hem eerst kunt wijzigen (**Diff tonen** gaat terug; de diff blijft het voorstel van de agent
  tonen, en een opmerking zegt dat jouw tekst degene is die Accepteren toepast). De agent
  krijgt `accepted_with_changes` te horen, met de tekst zoals jij hem hebt geaccepteerd.
- **Afwijzen** stuurt de agent wat je in het veld ernaast hebt getypt, als
  dat er is, zodat hij iets anders kan proberen. Het tabblad sluiten wijst ook af.
- Zonder antwoord binnen 4 minuten sluit het tabblad en verandert er niets; de agent
  hoort dat de tijd is verstreken. Een voorstel van de IDE-verbinding van Claude Code wacht tot
  30 minuten, omdat Claude Code aan zijn kant wacht zolang zijn vraag
  openstaat; Bewerken werkt daar ook, en Claude Code schrijft de tekst die je hebt geaccepteerd.
- Een agent waarvan de MCP-client **tasks** ondersteunt (MCP 2025-11-25, of de
  tasks-extensie van 2026-07-28), krijgt meteen een antwoord, een task, en vraagt
  later naar je beslissing; zo'n voorstel wacht tot 30 minuten, omdat er intussen geen
  verzoek open wordt gehouden. Als de agent de task annuleert, sluit het tabblad
  en verandert er niets. Een client zonder tasks wacht zoals hierboven, en
  het annuleren van zijn aanroep (`notifications/cancelled`) sluit het tabblad op dezelfde manier.
- Zodra je op Accepteren hebt geklikt, is de bewerking toegepast en hoort de agent dat:
  een annulering die daarna binnenkomt, wordt geweigerd.
- Het venster sluiten wijst de open voorstellen ervan af, en de agent hoort dat het
  venster is gesloten.
- Als je in het bestand typt terwijl het voorstel open is, past Accepteren niets toe
  en krijgt de agent te horen dat hij het bestand opnieuw moet lezen: wat je typt, wordt nooit
  overschreven.

Elke bewerking van een agent wordt zo voorgesteld, tenzij je **Instellingen → MCP-server
→ Vragen voordat de bewerkingen van een agent worden toegepast** uitzet (of **MCP: Vragen voordat bewerkingen van agents worden toegepast**
uitvoert vanuit het palet): `edit_buffer` wacht dan ook op je antwoord,
en een afwijzing komt bij de agent terug als een fout met je reden. Het
staat standaard aan, en de update die dat zo maakte, zette het ook aan voor een bestaande
installatie; uitgezet past `edit_buffer` meteen toe.

![Een tabblad Voorgesteld: Shelf.java: Claude Code stelt deze wijziging in Shelf.java voor omdat elk subtotaal op centen moet afronden, een veld Waarom niet voor een reden die met Afwijzen wordt teruggestuurd, de knoppen Bewerken, Afwijzen en Accepteren, en een diff naast elkaar van de ene gewijzigde regel](/screenshots/docs/mcp-proposed-edit.png "Een door een agent voorgestelde bewerking, wachtend op Accepteren of Afwijzen.")

### Opdrachten die een agent uitvoert

Voordat `execute_command` een opdracht uitvoert, vraagt Editora: *"Git: Push" uitvoeren voor
Claude Code?*, met de id van de opdracht. Een opdracht kan programma's uitvoeren, bestanden wijzigen
en pushen, dus **Niet uitvoeren** is de standaardknop.

- **Uitvoeren** voert hem deze ene keer uit; over de volgende opdracht van de agent wordt opnieuw gevraagd.
- **Altijd toestaan** voert hem uit en onthoudt die opdracht: een agent voert hem
  vanaf dan uit zonder te vragen. **MCP: Altijd toegestane agentopdrachten vergeten**
  vraagt weer over allemaal.
- **Niet uitvoeren**, de vraag sluiten, of geen antwoord binnen 4 minuten voert niets uit,
  en de agent krijgt een fout die dat zegt.

Om opdrachten van agents zonder vragen uit te voeren, zet je **Instellingen → MCP-server → Vragen
voordat de opdrachten van een agent worden uitgevoerd** uit (of voer je **MCP: Vragen voordat opdrachten van agents worden uitgevoerd** uit).

`save_buffer` wacht op het schrijven. Het resultaat is alleen `saved` als het bestand
op schijf staat, en een fout als het opslaan werd geweigerd, mislukte of nog wacht.
`execute_command` meldt alleen dat een opdracht is uitgevoerd, dus een agent die moet
weten dat een opslag de schijf heeft bereikt, gebruikt `save_buffer` in plaats van `file.save` uit te voeren.

Over `save_buffer` wordt nooit gevraagd, ook niet met **Vragen voordat de bewerkingen van een agent worden toegepast**
aan. Die instelling bewaakt wijzigingen in de tekst van een buffer; opslaan wijzigt geen
tekst, het schrijft wat de buffer al bevat: wat jij hebt getypt en de bewerkingen
die al zijn toegepast. Een agent kan dus elke open buffer met een bestand opslaan,
ook tekst die je hebt getypt en nog niet hebt opgeslagen. Hij kan geen naamloze
buffer opslaan (daarvoor is Opslaan als in de editor nodig) of een bestand waar hij niet naar mag schrijven (zie
[Welke bestanden een agent kan bereiken](#which-files-an-agent-can-reach)). Het is het
gewone opslaan van de editor, en [Lokale geschiedenis](/docs/local-history)
legt het vast, als die aan staat, zoals het jouw opslaan vastlegt.

### Code-intelligentie en lokale geschiedenis

Deze leestools antwoorden zoals de editor dat zou doen, voor een bestand dat in het venster open is:

- `lsp_definition`, `lsp_references` en `lsp_hover` nemen een `line` en
  `column` vanaf 1 in een open bestand (het actieve als `path` wordt weggelaten) en vragen het
  aan de taalserver ervan. Een plek in een bibliotheek heeft een URI zoals `jdt://` als
  pad.
- `workspace_symbols` vindt de symbolen van het project op een deel van hun naam,
  via de taalserver van het actieve bestand.
- `spring_beans`, `spring_mappings` en `spring_live` antwoorden vanuit de
  taalserver van [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live):
  de beans van het project en hoe ze verbonden zijn, de request-mappings
  en de live gegevens van de draaiende app.
- `local_history` somt de revisies in de lokale geschiedenis van een open bestand op, nieuwste eerst
  (tijd, reden, label, grootte), of geeft de tekst van één revisie terug met
  `revision` (0 is de nieuwste).

Een bestand dat geen taalserver bedient, een bestand dat niet open is en een versleuteld
bestand worden geweigerd, met de reden.

Nog twee lezen wat een venster toont, zonder iets uit te voeren:

- `test_results` geeft de laatste testrun in het venster Testresultaten: of
  hij nog loopt, de exitcode en aantallen, en elke test die niet slaagde,
  met de melding, stacktrace (tot 4.000 tekens) en bestand en regel.
  `include_passed` somt ook de geslaagde tests op.
- `debug_state` geeft de debugsessie met focus: de toestand (`SUSPENDED` zolang
  hij gepauzeerd is), de call stack, het geselecteerde frame, en de variabelen voor zover je
  ze in het venster Debuggen hebt uitgevouwen. Om een agent in een
  variabele te laten kijken, vouw je haar daar uit.

### Debuggen

Een agent kan ook zelf een test in de debugger uitvoeren, met dezelfde tools
en antwoorden als de [Editora-agent](/docs/ai):

- `debug_test` voert de test uit op `line` van het bestand op `path` (of zijn hele
  klasse, met `whole_class`) met de `breakpoints` die hij noemt (absolute
  paren `path:line`, gescheiden door komma's), en antwoordt waar hij stopte: de
  call stack en de variabelen van het gepauzeerde frame. Hij wacht tot `timeout`
  seconden (standaard 180) op een stop of het einde.
- `debug_step` zet het gepauzeerde programma verder (`continue`, `over`, `into`, `out`)
  en antwoordt waar het daarna stopt; `evaluate` evalueert een expressie in het
  gepauzeerde frame; `debug_stop` beëindigt de sessie.
- `breakpoints` toont (`action: list`), zet of verwijdert (`set`, `remove`,
  met `at` als absolute `path:line`) regelbreakpoints. Het zijn je eigen
  breakpoints: de editor toont ze.

In een map die een IDE-venster open heeft, is de run van dat venster: hij verschijnt in zijn
venster Debuggen. In een map waarin alleen een [ADE](/docs/ade#the-agent-debugs-a-test)-sessie
werkt, voert de eigen debugger van de map hem uit, voor tests in Java (Maven, Gradle),
Python en Node. `debug_test`, `debug_step`, `evaluate` en `debug_stop`
zijn gemarkeerd als tools die code uitvoeren, dus je agent vraagt het je ervoor, zoals
hij dat doet voor elke zulke tool.

### Reviewopmerkingen

Een agent kan meedoen aan [codereview](/docs/code-review) op elk bestand van een Git-repository,
zonder dat je eerst iets hoeft te openen (zie
[Welke bestanden een agent kan bereiken](#which-files-an-agent-can-reach)):

- `list_review_comments` somt de threads op (van één bestand, met `path`; van de
  repository bij `root`, zie hieronder), elk
  met zijn regels waar ze nu staan, zijn toestand en zijn opmerkingen.
- `add_review_comment` begint een thread op regels van een bestand, met een optionele
  `suggestion`, en voor een bevinding een `severity` (`blocker`, `important`,
  `minor`, `nit`) en een `category`. Hij verschijnt na die regels in de editor,
  zoals elke reviewopmerking, gemarkeerd als die van de agent.
- `reply_to_review_comment` beantwoordt een thread.
- `resolve_review_comment` lost een open thread op, met een notitie over wat
  er is gedaan; de notitie blijft bewaard, met de naam van de agent.

Een bevinding die je op bepaalde regels hebt afgewezen, wordt daar niet opnieuw toegevoegd:
`add_review_comment` weigert haar en geeft de agent je reden.

Deze tools wijzigen geen enkel bestand: ze schrijven alleen de reviewthreads. Een opmerking komt
alleen op een bestand dat de agent mag openen (zie hieronder), en het bestand is open in een venster
voordat de opmerking wordt geschreven, zodat je haar ziet. Niets ervan bereikt GitHub.

### Prompts

De server biedt ook **prompts** aan, die Claude Code als slash-opdrachten toont
(`/mcp__editora__<name>`). Elke prompt wordt samengesteld uit wat het venster op dat
moment heeft:

| Prompt | Wat hij de agent vraagt |
| --- | --- |
| `review_changes` | De niet-vastgelegde wijzigingen van de repository reviewen (de gewijzigde bestanden worden opgesomd; de agent leest de diff met `git`) en elke bevinding vastleggen met `add_review_comment`. Optioneel `focus`, bijv. `security`, en `root`: de repository die moet worden gereviewd. |
| `fix_open_comments` | Doen wat elke open reviewopmerking vraagt en haar oplossen met een notitie, of antwoorden als hij het er niet mee eens is. Optioneel `path`: de opmerkingen van één bestand; `root`: die van de repository. |
| `explain_selection` | De code uitleggen die in de editor is geselecteerd, of de regel van de cursor. |

### Welke bestanden een agent kan bereiken

Een tool die een bestand noemt, handelt in het venster waar het om gaat: het venster dat het
bestand toont, anders het venster waarvan de projectmap het bevat. Zo bereikt een agent
de bestanden van elk venster, welk venster de server ook startte of de focus heeft, en
`list_open_files` somt de open bestanden van elk venster op. Een tool die geen
bestand noemt, handelt in het venster waar de MCP-server bij hoort (het eerste dat hem
aanzette): `find_in_files` en `todo_scan` doorzoeken het project van dat venster, samen
met de niet-opgeslagen tekst van de open buffers, en `todo_scan` geeft van elke markering het
bestand, de regel en de kolom. De agent van een ADE-sessie kan `added_by_session` meegeven aan
`todo_scan` voor alleen de TODO-, FIXME-, XXX-, HACK- en NOTE-opmerkingen en overgeslagen
tests die zijn eigen wijzigingen toevoegden, zoals de stap **Achtergelaten** van de sessie ze toont.
Hij kan ook `coverage_of_changes` aanroepen voor de regels die zijn wijziging toevoegde en waarvan het
dekkingsrapport van de map zegt dat geen test ze uitvoerde, zoals de
[Niet-geteste wijzigingen](/docs/ade#untested-changes) van het paneel Uitvoeren ze tonen, met de leeftijd van het rapport
en elk bestand dat sindsdien is gewijzigd gemarkeerd als verouderd; zonder rapport zegt hij welke opdracht
er een zou schrijven. `get_selection` is de uitzondering: hij leest het venster waarin je
het laatst was, waar je de tekst selecteerde.

Een agent die in een andere checkout of worktree werkt, noemt die met **`root`**, het
absolute pad van de repository (of een map erin): `git_status`,
`find_in_files`, `todo_scan`, `list_review_comments` en de prompts `review_changes` en
`fix_open_comments` antwoorden dan voor die repository, vanuit het venster
waarvan het project hem bevat, welk venster de server ook startte. Als geen enkel venster
hem heeft, opent zijn repository als project in een eigen venster, zoals bij
`open_file` hieronder. Een `root` die niet kan worden bereikt (bijvoorbeeld in geen enkele Git-repository), wordt
geweigerd, en nooit beantwoord met de status van een andere repository. Zonder `root`
antwoorden ze voor het venster van de server, zoals voorheen; de resources `git-status` en `reviews`
doen dat altijd.

Editora raadt de repository niet aan de hand van wat de agent het laatst opende: één
server bedient elke verbonden client, dus een CLI-sessie die de ene worktree reviewt
en een desktopsessie in een andere zouden elkaars antwoorden sturen. Niets van een [versleuteld bestand](/docs/encrypted-files)
bereikt een agent: `read_buffer` weigert het, `find_in_files` en `todo_scan`
laten het weg, en `get_selection` geeft geen geselecteerde tekst erin.

`open_file` selecteert een bestand waar het al open is, of opent het in het venster
waarvan de **projectmap** het bevat. Als geen enkel venster het heeft, opent een bestand van een **Git-repository**
toch, zonder dat jij iets hoeft te doen: de repository wordt een
project in een eigen venster, zoals **Map openen…** het zou maken, en het venster
komt naar voren zodat je ziet wat de agent opende. `add_review_comment` doet
hetzelfde voor een bestand dat geen enkel venster heeft, voordat hij de opmerking schrijft. Een branch reviewen
die in een andere worktree is uitgecheckt, werkt gewoon. Met Projecten uitgezet
opent het bestand in plaats daarvan in het venster van de server.

Een repository die zo wordt geopend, vertrouwt niets: de taalservers, build en
uitvoerconfiguraties ervan wachten op je vertrouwen zoals bij elke map die je opent. `open_file`
weigert een bestand in **geen Git-repository en geen open project** (zoals een bestand
in je thuismap), een bestand van een repository die je thuismap bevat (een
dotfiles-repository), versiebeheermetadata zoals `.git/`, en de
[configuratiemap](/docs/configuration) van Editora. Een link telt waar hij naartoe leidt. Een geweigerd
verzoek vertelt de agent dat je het bestand zelf moet openen.

Bestanden die je zelf opent, waar ze ook staan, kunnen door de agent worden gelezen en bewerkt
zoals elke andere open buffer, met één uitzondering: `edit_buffer` en
`save_buffer` weigeren een buffer waarvan het bestand in de
[configuratiemap](/docs/configuration) van Editora staat, in versiebeheermetadata zoals
`.git/`, of in de eigen map `.editora/` van een project. Instellingen, sneltoetsenschema's, plug-ins
en Git-hooks kunnen de editor of Git opdrachten laten uitvoeren, en de
`.editora/` van een project bevat de taalserveropdrachten, gedeelde uitvoerconfiguraties en
reviews ervan, die Editora uitvoert bij je volgende herstart of uitvoering; daarom wordt geen ervan
namens een agent geschreven, een link ernaartoe inbegrepen. Een agent kan
ze nog wel lezen, en `propose_edit` weigert ze ook. De
[AI-agent](/docs/ai#ai-agent) heeft dezelfde grens.

### Plug-ins en vertrouwen

Plug-ins aanzetten en installeren zijn jouw beslissingen, nooit die van een agent,
en een map vertrouwen ook. `execute_command` weigert elke opdracht waarvan de id
vertrouwen noemt (zoals `workspace.trustFolder` en
`lsp.trustProjectSettings`) en laat ze weg uit `list_commands`.
`execute_command` weigert **Beeld: Plug-ins in-/uitschakelen** (`view.togglePlugins`) en
elke opdracht **Plug-ins:**: zoeken en installeren (`plugins.browse`,
`plugins.installFromDisk`), de vereiste van een ondertekend register
(`plugins.toggleRequireSignature`) en het adres van het register
(`plugins.setRegistryUrl`). Ze worden weggelaten uit `list_commands`, en een geweigerd
verzoek vertelt de agent dat hij jou moet vragen het uit te voeren. Een plug-in verwijderen kan alleen vanuit
Instellingen → Plug-ins, en `edit_buffer` en `save_buffer` weigeren bestanden in de
map met plug-ins en `plugins.json`, die in de configuratiemap staan.

`execute_command` weigert ook de opdrachten die bepalen wat een agent mag doen
zonder te vragen: de goedkeuringsschakelaars van MCP (`mcp.toggleEditApproval`,
`mcp.toggleCommandApproval`), MCP of de verbinding met Claude Code aan- of
uitzetten, de AI-agent de tools van Editora geven, en de vangnetten waar een bewerking op
steunt: alleen-lezenmodus, lokale geschiedenis, crashherstel, opslaan als beheerder, uitvoeren op afstand
en externe afbeeldingen. Ook die worden weggelaten uit `list_commands`.

Een agent kan nog wel de opdrachten uitvoeren die een ingeschakelde plug-in toevoegt.

### Controle van argumenten

Elke tool valideert zijn argumenten voordat hij iets doet:

- Een argument dat de tool niet definieert, wordt geweigerd, met de geaccepteerde namen in de
  fout, zodat een verkeerd gespeld argument niet stilletjes kan worden genegeerd.
- Een `path` moet absoluut zijn. Een leeg of relatief pad wordt geweigerd. Tools die
  een optionele `path` nemen, gebruiken de actieve buffer als die wordt weggelaten.

## Inschakelen en verbinden

1. Zet hem aan in **Instellingen → MCP-server** (of voer **Beeld: MCP-server in-/uitschakelen** uit,
   `view.toggleMcp`), en accepteer de beveiligingsmelding.
2. Klik op **Verbindingsopdracht kopiëren** op de pagina in Instellingen, klik op de indicator
   **MCP** in de statusbalk, of voer **MCP: Verbindingsopdracht kopiëren** (`mcp.copyEndpoint`) uit.
   Dat kopieert een regel zoals deze, met het startprogramma van je installatie:

   ```bash
   claude mcp add --scope user editora -- editora mcp
   ```

   Plak hem één keer in een terminal. Claude Code start dan
   [`editora mcp`](/docs/cli#connecting-an-agent-over-mcp), dat doorgeeft aan de
   draaiende editor en hem terugvindt na een herstart of een nieuw token, zodat er
   niets opnieuw hoeft te worden ingesteld. Met `--scope user` werkt het in elke map waarin je
   Claude Code draait.
3. De rij **Server** van de pagina toont **Draait op** de endpoint-URL, of **Uit**.
   Het endpoint wordt ook naar `mcp-endpoint.json` in je
   [configuratiemap](/docs/configuration) geschreven, zodat het gevonden kan worden.

Als Claude Code vóór Editora start, of de server uit staat, ziet het nog steeds de
tools, en elke aanroep antwoordt dat Editora moet worden gestart met de MCP-server
aan.

### De Claude Code-plug-in

In plaats van `claude mcp add` kun je de Claude Code-plug-in van Editora installeren. Die stelt
`editora mcp` voor je in en voegt twee skills toe: een om een wijziging te reviewen en de
bevindingen als [reviewopmerkingen](/docs/code-review) achter te laten, en een om de bestanden die je
open hebt te bewerken zonder niet-opgeslagen wijzigingen te verliezen. Vanuit de hoofdmap van een checkout van Editora:

```bash
claude plugin marketplace add ./integrations/claude-code
claude plugin install editora@editora
```

Als `editora` niet in je `PATH` staat, voeg dan `--config editora_bin=` toe met het startprogramma
dat **Verbindingsopdracht kopiëren** toont. De skills keuren vooraf alleen de alleen-lezentools van Editora
goed: Claude Code vraagt nog steeds voor een tool die iets wijzigt.

De plug-in bereikt de Editora die de gewone configuratiemap gebruikt. Om er een te bereiken die
met `--dev` is gestart, start je Claude Code met `EDITORA_DEV=1` ingesteld; voor een die is gestart
met een andere configuratiemap, zet je `EDITORA_CONFIG_DIR` op die map (zoals je misschien
al doet voor Editora). De server en de hooks van de plug-in geven ze allebei door.

De hooks van de plug-in vertellen Editora wanneer Claude Code op het punt staat een bestand te wijzigen en
wanneer zijn beurt eindigt, zodat **Agent: Wijzigingen beoordelen** elke beurt toont. Een beurt die je
onderbreekt, eindigt als je de volgende prompt verstuurt; een subagent die klaar is, beëindigt
de beurt niet.

### Verbinden via HTTP

Voor een agent die verbinding maakt met een URL in plaats van een programma te starten, kopieert **HTTP-opdracht
kopiëren** (**MCP: HTTP-opdracht kopiëren**, `mcp.copyHttpEndpoint`) een
opdracht `claude mcp add --transport http` met de endpoint-URL en het token. Die
opdracht is alleen geldig tot de server stopt of een nieuw token krijgt: kopieer haar opnieuw
na een herstart.

![Instellingen op de pagina MCP-server: de schakelaar MCP-server inschakelen aan, en de rij Server met Draait op een http://127.0.0.1-endpoint, met de knoppen Verbindingsopdracht kopiëren en Nieuw token](/screenshots/docs/settings-mcp.png "Instellingen → MCP-server terwijl de server draait, met de knop die de verbindingsopdracht kopieert.")

## Claude Desktop

Claude Desktop kan dezelfde tools gebruiken via de extensie **Editora** in
[`integrations/claude-desktop`](https://github.com/adriandeleon/Editora/tree/master/integrations/claude-desktop).
Open de `editora.mcpb` ervan met Claude Desktop, en als die om het
**Editora command** vraagt, laat je `editora` staan of geef je het volledige pad dat **Verbindingsopdracht
kopiëren** toont. Editora moet draaien, met de MCP-server aangezet. Voor
een Editora die met `--dev` is gestart, zet je de instelling **Development
instance** van de extensie aan; voor een die met een andere configuratiemap is gestart, geef je die
map op als **Config folder**.

## De IDE-verbinding van Claude Code (experimenteel)

Claude Code kan ook verbinding maken met een editor zoals zijn plug-ins voor VS Code en JetBrains
dat doen. **Instellingen → MCP-server → Claude Code laten verbinden als met een IDE**
(of **Claude Code: IDE-verbinding in-/uitschakelen**) zet dit voor elk venster aan,
samen met de schakelaar van de MCP-server:

- Het venster schrijft een lockbestand in `~/.claude/ide` (`$CLAUDE_CONFIG_DIR/ide`
  als die is ingesteld). Het bestand noemt de projectmap van het venster en bevat een
  willekeurig token, en alleen jij kunt het lezen. Het venster sluiten of de
  instelling uitzetten verwijdert het bestand.
- Voer in Claude Code `/ide` uit en kies Editora. Een `claude` die in een van
  de terminals van Editora is gestart, maakt zelf verbinding met het venster van die terminal.
- Als Claude Code om toestemming vraagt voor een bewerking, opent de wijziging in
  Editora als een difftabblad **Voorgesteld**. **Accepteren** laat Claude Code de
  wijziging schrijven, en je open bestand toont haar; **Afwijzen** weigert haar. Een bestand dat Claude
  Code aanmaakt, verschijnt als nieuw. Als je in plaats daarvan in Claude Code antwoordt, sluit het
  tabblad. In de automatische modus vraagt Claude Code niets, dus opent er geen diff.
- Wat je selecteert, wordt naar Claude Code gestuurd terwijl je het selecteert, zodat het weet wat
  "dit" betekent. **Claude Code: Selectie versturen** stuurt de geselecteerde regels als een
  @-vermelding. Claude Code kan ook vragen naar de open bestanden, de diagnostiek (met
  hun bereiken) en de gewijzigde toestand, en het kan bestanden openen en opslaan.

Anthropic documenteert deze verbinding niet. Editora volgt het gedrag van de plug-ins
zoals anderen het hebben beschreven, dus een update van Claude Code kan haar breken.
De MCP-server en `editora mcp` blijven de ondersteunde weg.

## Beveiliging

De server luistert alleen op loopback (nooit op het netwerk), vereist het bearer-token,
blijft uit tot je hem inschakelt, en toont eerst een beveiligingsmelding.
`open_file` opent alleen bestanden van open projecten en Git-repository's, nooit een
van de eigen bestanden van je thuismap, en de schrijftools weigeren de configuratiemap
en versiebeheermetadata (zie
[Welke bestanden een agent kan bereiken](#which-files-an-agent-can-reach)). Toch
kan `execute_command` bijna elke opdracht uitvoeren (niet die voor plug-ins of vertrouwen;
zie [Plug-ins en vertrouwen](#plugins-and-trust)), dus over elke opdracht wordt eerst gevraagd,
tenzij je dat uitzet (zie [Opdrachten die een agent uitvoert](#commands-an-agent-runs)),
en bewerkingen van agents worden je eerst getoond. Verbind alleen agents die je vertrouwt.
Geen enkele MCP-tool kan de tekst van een open
[versleuteld bestand](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file) lezen. De Eenvoudige
UI-modus zet hem uit.

`mcp-endpoint.json` bevat de endpoint-URL **en het bearer-token**. Waar het
bestandssysteem POSIX-rechten ondersteunt (dus niet op Windows), beperkt Editora het
bestand tot je gebruikersaccount. Het verwijdert het bestand als de server stopt en laat
het weg uit Configuratie exporteren. Het token is het enige dat een ander
programma op je computer tegenhoudt om de editor te besturen, dus elk programma dat
dat bestand kan lezen, kan verbinding maken. De poort en het token zijn bij elke start van de server nieuw.
`editora mcp` leest ze voor elk bericht uit het bestand, dus een agent die is ingesteld
met de verbindingsopdracht, blijft werken; een agent die is ingesteld met de HTTP-opdracht, heeft
haar opnieuw nodig. De verbindingsopdracht zelf bevat geen token.

**Nieuw token** in Instellingen → MCP-server vervangt het token terwijl de server op
dezelfde poort blijft draaien, en herschrijft `mcp-endpoint.json`. Elke agent die is ingesteld
met de HTTP-opdracht, wordt vanaf dan geweigerd, en zijn open notificatiestromen
worden gesloten; geef hem de nieuwe opdracht. Agents die via `editora mcp` verbonden zijn, pikken
het nieuwe token zelf op: het oude token blijft werken tot het bestand
het nieuwe bevat.

`editora mcp` stuurt het token alleen naar een gewoon `http://`-adres op de
loopback-interface van deze computer; het negeert een endpointbestand dat een ander adres noemt.

Een verzoek dat door een webpagina is verstuurd (een met een `Origin` die niet deze computer is), wordt
geweigerd, zelfs met het token, zodat een site die in je browser open is de
editor niet kan bereiken.

Opdrachten: `view.toggleMcp`, `mcp.copyEndpoint`, `mcp.copyHttpEndpoint`.
