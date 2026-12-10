---
title: Configuratie
description: "De configuratiemap, settings.json, de sessiestatus, en hoe je die exporteert of terugzet."
source: 865b15f87257
---

Editora bewaart voorkeuren en de sessiestatus in een configuratiemap. De meeste
instellingen hebben een UI in het venster Instellingen; alles daaronder is
platte tekst die je met de hand kunt bewerken.

## Het venster Instellingen

Open het met **Beeld: Instellingen** (`view.settings`: `Ctrl+,` in de
sneltoetsenschema's CUA, Sublime en VS Code, `Ctrl+Alt+S` in IntelliJ, `⌘,` in alle
vier op macOS). De zijbalk groepeert de pagina's, elk met een pictogram voor de
naam (pagina's met een pictogram elders in Editora, zoals Git of Terminal,
gebruiken hetzelfde); een pagina waarvan de functie nog in bèta is (AI, AI-agent,
AI-acties, Extern, Synchronisatie, MCP-server, Plug-ins) heeft een label
**Bèta** in de zijbalk en naast de titel, en GitLab, dat nog vroeger in
ontwikkeling is, een label **Alfa**. Elke
paginatitel heeft een link **?** die de documentatie van die pagina opent voor de
versie van Editora die je gebruikt. Het venster past in elke taal binnen zijn
minimale breedte van 900 px.

![Het venster Instellingen op de pagina Weergave: de knoppen voor het bereik Gebruiker en Project, een zoekveld, een zijbalk met pagina's met pictogrammen, en de instellingen voor taal, lettertype, thema en editorthema van de pagina boven een live voorbeeld](/screenshots/docs/settings.png "Het venster Instellingen: pagina's in de zijbalk, elk met zijn pictogram.")

- Wijzigingen gelden zodra je ze maakt. Er is geen knop OK of Opslaan, en de
  voettekst zegt dat ook. Elke instelling is ook een paletopdracht; zie
  [Instellingen vanuit het palet](#settings-from-the-palette).
- De eerste keer opent het venster gecentreerd op het editorvenster. Daarna
  blijft het de rest van de sessie staan waar je het neerzet.
- Een tekstveld wordt toegepast wanneer je op Enter drukt, wanneer je het
  verlaat en wanneer je het venster sluit.
- Een getalveld accepteert een geheel getal binnen zijn bereik. Een getal buiten
  het bereik, of andere tekst, blijft in het veld staan, rood gemarkeerd, met een
  tooltip die het bereik noemt; de instelling houdt haar waarde tot je de tekst
  verbetert of de pijltjes gebruikt.
- Andere invoer die niet bruikbaar is, zoals een lijst linialen, een TODO-patroon,
  een externe host of poort, een URL van een plug-inregister of een
  synchronisatiebranch, maakt het veld ook rood met de reden, en houdt wat je
  hebt getypt.
- Rijen die alleen ertoe doen terwijl een schakelaar aan staat, zijn grijs
  zolang die uit staat, met de opmerking "Zet “…” aan om deze instellingen te
  wijzigen." Dat geldt op elke pagina. Een schakelaar die uit staat, is zo
  getekend dat hij in elk thema zichtbaar is, en een uitgeschakelde is grijs.
- De lijsteditors (Fragmenten, Sjablonen, Afkortingen, Externe tools en
  externe sites) slaan ook elke wijziging op zodra je die maakt; alleen Macro's
  houdt Opslaan en Terugzetten. Bij het verwijderen van een item uit een lijst
  vraagt Editora eerst of je “…” wilt verwijderen, met Annuleren als
  standaardknop.
- Elke lijst op een pagina (Afkortingen, Externe tools, Macro's en hun stappen,
  Sjablonen, Fragmenten, het persoonlijke woordenboek, Vertrouwde mappen, de
  werkbalklijsten, externe sites, typeweergaven en de rest) heeft een
  rechtsklikmenu met wat de knoppen met een rij doen: Bewerken…, Hernoemen…,
  Omhoog en Omlaag, Verwijderen, Uitschakelen of Inschakelen, en Kopiëren waar
  de rij tekst heeft. De Menu-toets of Shift+F10 opent het bij de geselecteerde
  rij. De **Lijst**-opdrachten (*Lijst: Openen*, *Lijst: Kopiëren*,
  *Lijst: Naam wijzigen…*, *Lijst: Aan- of uitzetten*, *Lijst: Verwijderen*,
  *Lijst: Omhoog verplaatsen*, *Lijst: Omlaag verplaatsen*) doen hetzelfde
  vanuit het palet of met een eigen sneltoets, en halen eerst het venster
  Instellingen naar voren.
- De knoppen en links van het venster die iets doen, zijn ook opdrachten, zoals
  **Instellingen: Alles terugzetten naar standaard…**, **Instellingen: Back-up
  van instellingen herstellen…**, **Instellingen: Help voor getoonde pagina
  openen** en **Instellingen: Alleen gewijzigde in-/uitschakelen**.
- De pagina Editor is ingedeeld in Weergave, Bewerken, Klembord, Inspringing en
  Opslaan, gevolgd door Prestaties, Logs, CSV, Bestandsvoorbeelden en Exporteren
  en afdrukken. Updates, Vertrouwde mappen en
  [Applicatielog tonen…](/docs/troubleshooting#seeing-errors-in-a-packaged-build)
  staan op de pagina Geavanceerd.
- De **Taal** op de pagina Weergave stelt de taal van de interface in:
  **Automatisch (systeem)**, dat de taal van het systeem volgt en terugvalt op
  Engels, of Engels, Spaans, Frans, Duits, Italiaans, Portugees, Nederlands,
  Pools, Russisch, Vereenvoudigd Chinees of Hindi. Elk
  menu, dialoogvenster en bericht is in elk daarvan vertaald. Hindi gebruikt een
  lettertype dat met Editora wordt meegeleverd; Chinees wordt getekend met het
  Chinese lettertype van je systeem.
- Een paar instellingen gelden pas wanneer Editora start: de **Taal** op de
  pagina Weergave, het samenvoegen van de menubalk met de titelbalk, en het aan
  of uit zetten van plug-ins. Zodra je er een wijzigt, zegt de rij dat ze na een
  herstart geldt, en zegt de voettekst "Herstart Editora om N wijzigingen toe te
  passen." met een knop **Nu herstarten**. Nu herstarten, of **Applicatie:
  Herstarten** (`app.restart`) in het palet, sluit af zoals gewoonlijk, met de
  vraag over niet-opgeslagen bestanden, en start Editora opnieuw; annuleer je
  het afsluiten, dan wordt ook de herstart geannuleerd.

### Instellingen vanuit het palet

Elke instelling kan worden gewijzigd zonder het venster te openen. De meeste
pagina's hebben een opdracht die de instellingen van de pagina op naam toont,
met hun waarden: kies er een om hem om te zetten, uit zijn keuzes te kiezen of
zijn waarde te typen.

| Opdracht | Omvat |
| --- | --- |
| **Terminal: Een instelling wijzigen…** | De shell, het thema, de tekstgrootte, de cursor, bureaubladmeldingen en de rest van de pagina Terminal |
| **Debuggen: Instelling wijzigen…** | De pagina Debugging |
| **LSP: Taalinstelling wijzigen…** | ShellCheck en shfmt, XML- en HTML-opmaak, ESLint en de formatters, de acties bij opslaan |
| **Bouwen: Instelling wijzigen…** | De opdracht van elke build-tool, de standaard-JDK van Maven, Node.js, Bouwen vóór Uitvoeren |
| **Versleuteling: Een instelling wijzigen…** | De pagina Versleuteling |
| **Instellingensynchronisatie: Een instelling wijzigen…** | De pagina Synchronisatie |
| **Web: Een instelling wijzigen…** | De scripts van de HTTP-client en de browser die hij opent |
| **Editor: PDF-instelling wijzigen…** | De afdrukstand, de marges en de lettergrootte van code in geëxporteerde en afgedrukte PDF's |

Instellingen die op zichzelf staan, hebben een eigen opdracht, waaronder **Beeld:
Bestandsvoorbeeld in-/uitschakelen…**, **Beeld: Regelafbreking in proza
in-/uitschakelen**, **Beeld: Gloeilamp voor snelle oplossingen
in-/uitschakelen**, **Beeld: Probleemteller in-/uitschakelen**, **GitHub:
gh-opdracht instellen…**, **Extern: Container-engine instellen…**,
**Spellingcontrole: Standaardtaal instellen…**, **AI: API-sleutel instellen…**
(getypt in een veld met puntjes), **AI-agent: Opdracht van een client
instellen…** en **Markdown Lint: Ernst van regel instellen…**.

Elke opdracht bewaart wat de bijbehorende rij in Instellingen zou bewaren, en een
open venster Instellingen toont de wijziging meteen. De vraag voordat je
meerdere regels in een terminal plakt, heeft geen opdracht: die beschermt je,
dus alleen de rij ervan zet haar uit.

### Instellingen die je hebt gewijzigd

Een rij waarvan de waarde afwijkt van de standaardwaarde, heeft een markering aan
de beginrand, en een schermlezer leest die voor als "Gewijzigd". De zijbalk
toont naast elke pagina hoeveel van haar instellingen afwijken van de
standaardwaarde.

Een gewijzigde rij heeft onder haar tekst een link **Standaardwaarde
herstellen**, en hetzelfde item in haar rechtsklikmenu. Die zet de instellingen
van die rij terug naar hun standaardwaarden en laat elke andere rij met rust.
API-sleutels en de limieten van Lokale geschiedenis worden nooit per rij
gemarkeerd of teruggezet. Een rij die per ongeluk is teruggezet, komt terug met
[Bewerken: Laatste verwijdering ongedaan maken](/docs/undo-history#undo-last-removal),
uitgevoerd vanuit het editorvenster.

De schakelaar **Gewijzigd** naast het zoekvak toont alleen de instellingen die
afwijken van hun standaardwaarden; `@modified` typen in het zoekveld doet
hetzelfde. Een rij die je terugzet naar haar standaardwaarde, verdwijnt uit de
lijst.

In een projectvenster kiest de schakelaar **Instellingen bewerken voor Alle
projecten | Dit project: naam** bovenaan het venster wiens instellingen de
pagina's bewerken; zie [Binnen een project](#inside-a-project).

![Het venster Instellingen met Gewijzigd aan: de pagina Editor toont alleen haar vier gewijzigde instellingen, minimap tonen en sticky scroll uit, lange regels in code afbreken aan en tabgrootte 2, elk met Standaardwaarde herstellen, en de categorieën zonder wijzigingen grijs in de zijbalk](/screenshots/docs/settings-changed.png "Instellingen gefilterd op de waarden die je hebt gewijzigd.")

### Zoeken

Het zoekvak bovenaan de zijbalk vindt een instelling op haar titel, haar
beschrijving, de namen van haar kaart en pagina, de keuzes van een lijst, en
extra trefwoorden. Elk woord dat je typt moet voorkomen, in willekeurige
volgorde. Pagina's zonder overeenkomst worden grijs in de zijbalk, en rijen
waarvan de titel of beschrijving overeenkomt, worden gekleurd.

De pagina met de beste overeenkomst gaat open. Een overeenkomst in de titel van
een rij telt zwaarder dan een in de beschrijving of de trefwoorden, en een heel
woord zwaarder dan een deel ervan; woorden die een pagina noemen (*keymaps*,
*build tools*) openen die pagina. Sommige instellingen worden ook onder andere
namen gevonden: *zoom* vindt Lettergrootte, *line endings* en *crlf* de
EditorConfig-rij (end of line), *encoding* de charset ervan, *hotkey* en
*keybinding* de sneltoetsen, *colour scheme* de thema's, *soft wrap* de rijen
voor regelafbreking, en *gutter* de regelnummers. Een opdrachtnaam vindt de
pagina Sneltoetsenschema's en zet je woorden in het sneltoetsfilter daar.

- `Ctrl+F` (`Cmd+F` op macOS) gaat van overal in het venster naar het zoekvak.
  Een letter of cijfer typen terwijl de zijbalk de focus heeft, begint een
  zoekopdracht, en Down in het zoekvak gaat terug naar de zijbalk.
- Escape wist de zoekopdracht; een tweede Escape sluit het venster.
- `@modified` in het zoekvak toont alleen de instellingen die je hebt gewijzigd;
  zie [Instellingen die je hebt gewijzigd](#settings-you-changed).
- Een opdracht die Instellingen op een pagina opent, zoals **Fragment:
  Beheren…** of **Instellingensynchronisatie: Instellen…**, wist eerst de
  zoekopdracht. Open je het venster opnieuw, dan blijft de laatste zoekopdracht
  staan, geselecteerd, zodat typen haar vervangt.

## Configuratiemap

De map wordt gekozen in deze volgorde van voorrang:

| Bron | Locatie |
| --- | --- |
| `--config-dir <path>` (CLI) | dat pad |
| vlag `--dev` | `~/.editora-dev/` |
| `EDITORA_CONFIG_DIR` (omgevingsvariabele) | dat pad |
| standaard | `~/.editora/` |

`--dev` wint van de variabele, zodat een ontwikkelstart nooit je dagelijkse map
gebruikt; om een ontwikkelinstantie op een andere map te draaien, geef je die op
met `--config-dir`.

`~` is je thuismap; op Windows is dat `%USERPROFILE%`, dus de standaardmap is
`%USERPROFILE%\.editora`.

Gebruik `--dev` om een ontwikkelinstantie te draaien die nooit aan je dagelijkse
instellingen of sessie komt. Het actuele pad staat in **Over Editora**. Zie de
[naslag van de opdrachtregel](/docs/cli) voor alle vlaggen.

### Twee editors op één configuratiemap

Een tweede start gaat normaal naar de editor die al draait op dezelfde
configuratiemap, zodat één map één proces heeft. Start je er nog een met
[`--new-instance`](/docs/cli#one-editor-not-two), dan heb je twee processen die
de map delen. Dat is veilig: elk schrijft alleen wat het heeft gewijzigd, dus
instellingen, sessies, projecten, notities, bladwijzers, breakpoints, macro's,
het woordenboek en de Lokale geschiedenis van beide blijven behouden.

Het tweede proces toont eenmalig een melding in zijn statusbalk. Een wijziging
in het ene proces verschijnt pas in het andere nadat dat opnieuw is gestart, en
wanneer beide dezelfde instelling of hetzelfde item wijzigen, wint wat het
laatst is opgeslagen.
[Instellingensynchronisatie](/docs/settings-sync) draait alleen in het eerste
proces.

## Bestanden

| Bestand | Bevat |
| --- | --- |
| `settings.json` | Voorkeuren: lettertype, thema, sneltoetsenschema, tabgrootte, weergaveopties, automatisch opslaan, aangepaste sneltoetsen. Nooit AI-API-sleutels |
| `workspace-state.json` | Sessie van het venster zonder project: open bestanden, vouwingen, indeling van de toolvensters, venstergeometrie, en de [Python-interpreter](/docs/python#the-python-interpreter) die is gekozen voor losse bestanden |
| `windows/<id>.json` | Sessie van elk extra venster zonder project |
| `recent-files.json` | Lijst met recente bestanden |
| `search-history.json` | Je recente zoekopdrachten in [Zoeken in bestanden](/docs/navigation#find-in-files) |
| `agent-sessions.json` | Je recente chats met de [AI-agent](/docs/ai#ai-agent), zodat je ze kunt hervatten. De titel van elke chat komt uit de eerste prompt |
| `projects.json` + `projects/<id>.json` | Projectindex en de sessie van elk project, inclusief de [Python-interpreter](/docs/python#the-python-interpreter) die ervoor is gekozen |
| `bookmarks.json` | Bladwijzers (per project) |
| `notes.json` | Persoonlijke notities (per project) |
| `reviews.json` | Threads van [Codereview](/docs/code-review) (per repository) |
| `breakpoints.json` | Breakpoints van de debugger (per project) |
| `debug-adapters.json` | Je eigen [debugadapters](/docs/debugging-adapters#debug-adapters-of-your-own), geopend met **Debuggen: Debugadapters bewerken** |
| `languages.json`, `grammars/*.json` | Je eigen [talen](/docs/languages#languages-of-your-own) en hun TextMate-grammatica's, geopend met **Talen: Eigen talen bewerken** |
| `language-servers.json` | Je eigen [taalservers](/docs/lsp#language-servers-of-your-own), geopend met **LSP: Taalservers bewerken** |
| `connections.json` | Opgeslagen SFTP-verbindingen (zonder geheimen), met of elke host [opdrachten mag uitvoeren](/docs/remote) en zijn toolopdrachten, en welke containers en WSL-distributies de tools van een project mogen uitvoeren |
| `plugins.json` + `plugins/<id>/` | Ingeschakelde plug-ins en hun mappen |
| `dictionary.txt` | Je toegevoegde woorden voor de spellingcontrole |
| `macros.json` | Opgeslagen toetsenbordmacro's (formaatversie 2; een ouder bestand wordt bij het lezen omgezet, en de sneltoetsen ervan blijven behouden) |
| `abbreviations.json` | Je afkortingen |
| `trusted-folders.json` | Mappen die je vertrouwt: hun builds, projectinstellingen, JavaScript-tools en HTTP-scripts mogen draaien, en taalservers mogen hun builds laden ([wat vertrouwen toestaat](/docs/trusted-folders)) |
| `snippets/<lang>.json`, `templates/*.json` | Je fragmenten en bestandssjablonen |
| `themes/*.css`, `editor-themes/*.css` | Je [eigen thema's](/docs/themes-fonts) |
| `history/` | [Lokale geschiedenis](/docs/local-history) |
| `http-history/` | De laatste responses van de [HTTP-client](/docs/http-client) en de gekozen omgeving voor elk `.http`-bestand |
| `keys/secrets.enc` + `keys/secrets.key` | AI-API-sleutels, versleuteld met AES-256-GCM, alleen waar geen sleutelhanger van het systeem antwoordt (zie [waar API-sleutels worden bewaard](/docs/ai#where-api-keys-are-kept)). Het exporteren van instellingen laat de map weg |
| `cache/` | Gegevens die Editora downloadt of bouwt en opnieuw kan opbouwen: XML-schema's, de catalogus van Maven-archetypes, gecompileerde Kotlin-scripts, de scriptrunner van de HTTP-client. Het exporteren van instellingen laat dit weg |

Voorkeuren, sessies en lijstbestanden zijn **JSON**. Als `settings.json`
ontbreekt, zet Editora een bestaand `settings.toml` automatisch om. Zodra de
JSON-vervanging veilig is geschreven, wordt het oude bestand hernoemd naar
`settings.toml.migrated` en bewaard, omdat het JSON-bestand de opmerkingen ervan
niet overneemt.

### Veiligheidskopieën

Deze mappen en bestanden bevatten kopieën die Editora maakt voordat het iets
vervangt. Ze worden alleen aangemaakt wanneer dat nodig is.

| Pad | Bevat |
| --- | --- |
| `recovery/` | De tekst van tabbladen met niet-opgeslagen wijzigingen, voor [crashherstel](/docs/undo-history#crash-recovery). Verwijderd zodra je opslaat of sluit |
| `save-backups/` | De vorige inhoud van een bestand dat ter plekke wordt overschreven, tot die opslagactie klaar is. Een kopie die een onderbroken opslagactie heeft achtergelaten, wordt bij de volgende start aangeboden |
| `line-ending-originals/` | De oorspronkelijke bytes van de laatste 30 bestanden waarvan een opslagactie de [gemengde regeleinden](/docs/editorconfig#files-with-mixed-line-endings) heeft herschreven |
| `sync/` | De werkkopie van [Instellingensynchronisatie](/docs/settings-sync) (`sync/repo/`) en kopieën van bestanden die een synchronisatie heeft vervangen (`sync/backups/`) |
| `settings.json.before-reset-<date>.bak` | De voorkeuren zoals ze waren vóór **Standaardwaarden herstellen** of **Herstellen uit back-up…** |
| `backups/config.before-import-<date>.zip` | De hele configuratie zoals die was vóór **Configuratie importeren…**, inclusief HTTP-geschiedenis (nooit de AI-API-sleutels), alleen leesbaar voor jou |
| `<name>.v<n>.bak` | Een bestand dat door een nieuwere Editora is geschreven en door een oudere opzij is gezet (zie [Schemaversies](#schema-versioning)) |
| `<name>.corrupt.bak` | Een configuratiebestand dat leeg, beschadigd of geen geldige UTF-8 was toen het werd gelezen |

Een configuratiebestand dat niet kan worden gelezen, wordt nooit stilletjes door
standaardwaarden vervangen: het origineel wordt gekopieerd naar
`<name>.corrupt.bak` en het probleem wordt bij het opstarten in de statusbalk
gemeld.

### Binnen een project

Deze bestanden staan in het project zelf in plaats van in je configuratiemap,
zodat ze kunnen worden gecommit en gedeeld:

| Bestand | Bevat |
| --- | --- |
| `.editora/settings.json` | De eigen waarden van dit project voor hoe de bestanden worden bewerkt, de build-opdrachten, debuggerprogramma's en taalservers (de lijst volgt) |
| `.editora/run-configurations.json` | [Uitvoerconfiguraties](/docs/run-debug) geëxporteerd voor het team |
| `.editora/debug-adapters.json` | De eigen [debugadapters](/docs/debugging-adapters#debug-adapters-of-your-own) van het project, gebruikt zodra de map wordt vertrouwd |

Het `.editora/settings.json` van een project kan alleen dit instellen:

| Instelling | In het bestand |
| --- | --- |
| Inspringstijl (detecteren, spaties of tabs) en tabgrootte (1 tot 16) | `editor` → `indentStyle`, `tabSize` |
| Linialen, en linialen per taal (kolommen 1 tot 1000) | `editor` → `rulers`, `languageRulers` |
| Lange regels afbreken in code, en in Markdown en platte tekst | `editor` → `wordWrap`, `wordWrapProse` |
| Witruimte aan het regeleinde verwijderen bij opslaan, en bestanden bij opslaan met een nieuwe regel laten eindigen | `editor` → `trimTrailingWhitespace`, `insertFinalNewline` |
| Taal van de spellingcontrole (`en_US`, `en_GB`, `es`, `es_MX` of `fr`) | `editor` → `spellLanguage` |
| De opdracht die elke build-tool uitvoert (Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, Clojure, Leiningen, Babashka) | `buildCommands`, per tool |
| Het programma van de debuggers voor Java, Python, JavaScript, Go, Rust, C#, Ruby en PHP, en GDB | `debugTools`, per debugger |
| Welke taalserver voor een taal draait, en of hij draait | `lspCommands`, `lspEnabled`, per server |
| De [opties van de Bash-server](/docs/shell#bash-server-options) | `bashIde` |
| De [opties van de HTML-server](/docs/html-language-server#settings--lsp--html) (de `html.*`-namen van VS Code) | `html`, of de gestippelde `html.…`-sleutels van VS Code op het hoogste niveau |

```json
{
  "version": 2,
  "editor": { "tabSize": 2, "rulers": [100], "trimTrailingWhitespace": true },
  "buildCommands": { "maven": "./mvnw" },
  "lspEnabled": { "rust": false }
}
```

Weergave, sneltoetsenschema en lettertypen blijven persoonlijk, want het uitchecken
van een repository zou de editor van iemand anders niet moeten omgooien. Het
verwijderen van witruimte aan het regeleinde en de laatste nieuwe regel bestaan
alleen per project: voor jezelf worden ze aan `.editorconfig` overgelaten. Een
waarde buiten het bereik wordt genegeerd in plaats van passend gemaakt.

- **Vertrouwen.** De waarden van het project gelden pas zodra je de map
  vertrouwt (*Project: Instellingen van dit project vertrouwen*,
  `lsp.trustProjectSettings`, of **Map vertrouwen…** in Instellingen). Zonder
  vertrouwen kan een project toch een taalserver uitzetten, omdat er dan alleen
  minder draait, de opties van de Bash-server instellen behalve de
  programmapaden en de explainshell-server, en de opties van de HTML-server
  instellen, waarvan geen enkele een programma uitvoert.
- **`.editorconfig` wint** waar het iets zegt: de waarden van het project nemen
  de plaats van de jouwe in, en de `.editorconfig`-regels van een bestand gaan
  nog steeds voor.
- **In Instellingen.** In een projectvenster staat bovenaan Instellingen
  **Instellingen bewerken voor Alle projecten | Dit project: naam**. *Dit
  project* noemt het project (de naam die de titel van het venster toont, met de
  map in de tooltip); de tooltip van *Alle projecten* zegt dat het in elk venster
  wordt gebruikt tenzij een project een eigen waarde instelt. Zolang **Dit
  project** gekozen is, is de balk gekleurd, heet het venster *Instellingen —
  Project: naam*, en noemt de opmerking onder de balk het project en het
  `.editora/settings.json` waar de wijzigingen naartoe gaan. In **Alle
  projecten** bewerkt elke rij je eigen instellingen, en een rij die het project
  instelt, zegt "Overschreven door dit project". In **Dit project** kunnen alleen
  de hierboven genoemde rijen worden gewijzigd; elk toont de waarde van het
  project, of de jouwe als beginpunt, en een wijziging wordt naar het bestand van
  het project geschreven, waarbij de rest ervan blijft staan. Een rij die het
  project instelt, zegt "Ingesteld voor dit project" en heeft **Mijn instelling
  gebruiken**, dat de waarde van het project verwijdert. Zolang de map niet
  wordt vertrouwd, zegt de balk dat en heeft die **Map vertrouwen…**, en zeggen
  de rijen dat de waarde pas wordt toegepast als de map wordt vertrouwd.
- Een bestand dat door een nieuwere Editora is geschreven, wordt niet vanuit
  Instellingen gewijzigd; bewerk het dan als bestand. Het bestand van een extern
  project wordt niet gelezen.

**Project: Projectinstellingen bewerken…** (`project.editSettings`) maakt het
bestand aan met een voorbeeld. Een bestaand TOML-bestand van een project blijft
leesbaar en wordt omgezet wanneer je **Projectinstellingen bewerken** opent. Zie
[projecten](/docs/workspace#settings-a-project-can-commit).

## Voorkeuren (settings.json)

Bewerk ze in het venster Instellingen, of rechtstreeks:

```json
{
  "fontFamily": "JetBrains Mono",
  "fontSize": 14,
  "theme": "Editora Dark",
  "tabSize": 4,
  "autoSave": "afterDelay"
}
```

`autoSave` accepteert `off`, `afterDelay` of `onFocusChange`. Tekstzoom wordt
apart opgeslagen als `fontZoom` (aangepast met `C-=` / `C--` / `C-0` of
Ctrl+muiswiel). Zolang die niet 100% is, zegt de pagina Weergave dat, met een
link **Zoom herstellen**.

### settings.json met de hand bewerken

De link **Pad** op de pagina Geavanceerd opent `settings.json` in een
editortabblad. Sla je het daar op, dan wordt het meteen in elk venster
toegepast, ook in vensters van Instellingen, en zegt de statusbalk "De
opgeslagen settings.json is toegepast." Een bestand dat geen geldige JSON is,
past niets toe; verbeter het en sla het opnieuw op. Wijzigingen die met een ander
programma zijn gemaakt, gelden de volgende keer dat Editora start.

Onder het pad somt de pagina Geavanceerd de waarden op die niet worden gebruikt
zoals ze er staan:

- een sleutel die geen instelling is: die wordt genegeerd en bij de volgende
  opslag verwijderd;
- een waarde van het verkeerde type: de standaardwaarde wordt gebruikt;
- een waarde die passend is gemaakt, zoals een lettergrootte van -5, gebruikt
  als 6.

### Containers

`containerEngine` is de opdracht die Editora uitvoert voor een project waarvan de
[tools in een container draaien](/docs/remote#tools-in-a-container): leeg (de
standaard) betekent `docker`; `podman` werkt ook, net als een opdrachtregel zoals
`flatpak-spawn --host docker`. Het is het veld **Container-engine** in
Instellingen → Extern. `containerBindings` onthoudt de container die je voor elke
projectmap hebt gekozen met *Containers: Tools van dit project in een container
uitvoeren…*, van mappad naar containernaam; *Containers: Tools van dit project
hier uitvoeren* verwijdert het item van de map. Of een container of
WSL-distributie de tools van een project mag uitvoeren, wordt bewaard in
`connections.json`, samen met de antwoorden van de hosts.

### Tools voor JavaScript en TypeScript

`nodePath` is de Node.js die Uitvoeren, uitvoerconfiguraties, Debuggen, Package
Scripts, de taalservers en HTTP-scripts gebruiken. Het is het veld **Node.js**
op een eigen kaart onder **Instellingen → Buildtools**, naast npm. Leeg (de
standaard) betekent automatisch: de versie uit `.nvmrc` of `.node-version` van
een project wanneer nvm die heeft, anders `node` op het PATH.

ESLint en opmaak zijn de rijen **ESLint en opmaak** van de TypeScript-kaart
onder **Instellingen → LSP**. ESLint, Prettier en Biome draaien alleen in een
vertrouwde map:

| Sleutel | Rij in Instellingen | Standaard |
| --- | --- | --- |
| `eslintEnabled` | Controleren met ESLint | `true` |
| `jsFormatter` | Formatter: `auto` (Automatisch), `prettier`, `biome` of `server` (TypeScript-server) | `auto` |
| `jsOrganizeImportsOnSave` | Imports organiseren bij opslaan | `false` |
| `eslintFixOnSave` | ESLint-oplossingen toepassen bij opslaan | `false` |
| `jsFormatOnSave` | Opmaken bij opslaan | `false` |

**Automatisch** maakt op met de eigen Prettier of Biome van het project wanneer
het die heeft, anders met de TypeScript-server. De drie acties bij opslaan
draaien in die volgorde na een opslagactie die je zelf doet, nooit na automatisch
opslaan. Wanneer ze het bestand wijzigen, wordt het opnieuw opgeslagen, en hun
wijzigingen worden in één stap ongedaan gemaakt. Zie
[Taalservers (LSP)](/docs/lsp).

### Python

De Python-instellingen staan op de kaart **Python** onder **Instellingen →
LSP**. De kaart blijft bewerkbaar als taalservers en debuggen zijn
uitgeschakeld, omdat Uitvoeren en tests de interpreter ook gebruiken:

| Sleutel | Rij in Instellingen | Standaard |
| --- | --- | --- |
| `pythonDebugCommand` | Python-interpreter (terugval voor Uitvoeren, Debuggen en codeanalyse) | leeg (de eerste Python op het `PATH`) |
| `pythonFormatOnSave` | Opmaken bij opslaan (Ruff/Black) | `false` |

De interpreter is de terugval: hij wordt gebruikt wanneer een project geen
virtuele omgeving heeft (`.venv` of `venv`) en er geen voor is gekozen. Een pad
of een losse naam zoals `python3.12` werkt; een losse naam wordt opgezocht op
het `PATH`, voor Uitvoeren en Debuggen en voor Pyright. De knop **Kiezen…** van
de kaart voert **Python: Interpreter selecteren** (`python.selectInterpreter`)
uit, die de interpreter kiest voor het project van het venster; die keuze wordt
bewaard bij de sessie van het project, niet in `settings.json`. Zie
[De Python-interpreter](/docs/python#the-python-interpreter).

**Opmaken bij opslaan (Ruff/Black)** maakt een Python-bestand op met Ruff of
Black (eerst die van het project) na een opslagactie die je zelf doet, en slaat
het opnieuw op als dat iets heeft gewijzigd. Automatisch opslaan maakt niet op.

### Java debuggen

De instellingen van de Java-debugger staan op de kaart **Java** onder
**Instellingen → Debugging**:

| Sleutel | Rij in Instellingen | Standaard |
| --- | --- | --- |
| `debugHotCodeReplace` | Codewijzigingen toepassen op een draaiend Java-programma: `auto` (Bij opslaan), `manual` (Alleen met Debuggen: Codewijzigingen toepassen) of `off` (Nooit) | `auto` |
| `debugStepFilters` | Stap in slaat JDK-klassen en synthetische methoden over | `true` |
| `debugShowStatics` | Statische velden tonen in Variabelen | `true` |
| `debugShowToString` | toString()-waarden tonen | `true` |
| `debugSuspendAllThreads` | Alle threads onderbreken wanneer er een stopt | `false` |
| `debugExceptionTypes` | Uitzonderingsbreakpoints: alleen deze klassen (gescheiden door komma's) | leeg (elke uitzondering) |

**toString()-waarden tonen** toont wat de `toString()` van elk object
teruggeeft, wat bij elke stop code van je programma uitvoert; uit, lezen objecten
`Type@id`. Het geldt vanaf de volgende debugsessie. Zie
[Waarden inspecteren](/docs/debugging-values#inspecting-values).

**Alle threads onderbreken wanneer er een stopt** laat een breakpoint, een
uitzondering of een stap elke thread van het programma stoppen, en Doorgaan ze
allemaal hervatten; uit, stopt alleen de thread die erop stuitte. Het geldt vanaf
de volgende debugsessie. Zie
[Threads in een Java-programma](/docs/java#threads-in-a-java-program).

### Python debuggen

De kaart **Python** onder **Instellingen → Debugging** heeft:

| Sleutel | Rij in Instellingen | Standaard |
| --- | --- | --- |
| `debugPythonSubprocesses` | Python-subprocessen debuggen | `true` |
| `debugPythonTemplates` | Templatebreakpoints: `auto` (Automatisch), `on` (Django en Jinja) of `off` (Uit) | `auto` |

Aan wordt een proces dat een gedebugd Python-programma start (`multiprocessing`,
een Python-subproces) ook gedebugd, in een eigen sessie; uit draait het zonder
de debugger. **Templatebreakpoints** laat een breakpoint in een Django- of
Jinja-template op zijn regel stoppen; Automatisch zet het aan voor een project
dat Django of Jinja gebruikt. Zie
[Python debuggen](/docs/python#debugging).

### Go debuggen

De rijen **Go-goroutines** onder **Instellingen → Debugging** kiezen welke
goroutines de weergave Threads toont:

| Sleutel | Rij in Instellingen | Standaard |
| --- | --- | --- |
| `debugGoHideRuntimeGoroutines` | Runtime-goroutines verbergen | `true` |
| `debugGoPprofLabels` | pprof-labels in namen (`*` voor elk label, of sleutels zoals `job, region`) | `*` |
| `debugGoGoroutineFilter` | Goroutinefilter, in de syntaxis van Delve (`-with label job=*`) | leeg (elke goroutine) |

Zie [Goroutines](/docs/go#goroutines).

### Expressies evalueren

**Expressies evalueren** onder **Instellingen → Debugging** heeft:

| Sleutel | Rij in Instellingen | Standaard |
| --- | --- | --- |
| `debugEvaluationTimeLimit` | Tijdslimiet, in seconden (`0` is die van elke debugger zelf) | `10` |

GDB en de debugger van Python stoppen de aanroep van een expressie na deze tijd,
en het programma blijft gepauzeerd waar het was. Zie
[Tijdslimiet](/docs/debugging-values#time-limit).

### Linialen en inspringlijnen

Dit zijn de rijen onder **Instellingen → Editor → Weergave**:

| Sleutel | Rij in Instellingen | Standaard |
| --- | --- | --- |
| `showColumnRuler` | Linialen tonen | `true` |
| `rulers` | Linialen, zoals `80, 120` (leeg voor geen) | `[80]` |
| `languageRulers` | Linialen per taal, zoals `java: 100; python: 79, 88` | geen |
| `showIndentGuides` | Inspringlijnen tonen | `true` |

`languageRulers` koppelt een taal aan eigen kolommen, die in plaats van `rulers`
worden gebruikt voor bestanden in die taal; een lege lijst betekent dat die taal
geen linialen heeft. Kolommen lopen van 1 tot 1000. Een `max_line_length` in
`.editorconfig` vervangt de eerste liniaal (zie
[EditorConfig](/docs/editorconfig#rulers-and-max_line_length)). In de modus voor
grote bestanden staan de inspringlijnen uit, wat de instelling ook zegt.

De paletopdrachten die ze instellen, en hoe linialen en inspringlijnen worden
getekend, staan onder
[Witruimte en de kolomliniaal](/docs/editing#whitespace-and-the-column-ruler).

```json
{
  "rulers": [80, 120],
  "languageRulers": { "java": [100], "python": [79, 88], "markdown": [] },
  "showIndentGuides": true
}
```

### Regelafbreking

Twee rijen onder **Instellingen → Editor → Weergave**, een voor code en een voor
proza (zie [Regelafbreking](/docs/editing#word-wrap)):

| Sleutel | Rij in Instellingen | Standaard |
| --- | --- | --- |
| `wordWrap` | Lange regels in code afbreken | `false` |
| `wordWrapProse` | Lange regels in Markdown en platte tekst afbreken | `true` |

*Beeld: Regelafbreking in-/uitschakelen* (`view.toggleWordWrap`) zet de van de
twee om die geldt voor het bestand dat vooraan staat.

## Schemaversies

Elk gestructureerd configuratiebestand heeft een `schemaVersion`. Editora zet
oudere bestanden bij het lezen automatisch om naar de nieuwe versie. Een bestand
dat is geschreven door een **nieuwere** Editora dan die je gebruikt, wordt als
back-up bewaard in `<name>.v<n>.bak` en de standaardwaarden worden geladen,
zodat een oudere build nooit een nieuwere configuratie overschrijft. Ga je terug
naar de nieuwere build, dan zet die de kopie terug, mits het bestand dat er in
de plaats is achtergebleven nog steeds alleen standaardwaarden bevat.

## Exporteren en terugzetten

- **Configuratie exporteren…** (Instellingen → Geavanceerd, of `config.export`)
  pakt de actieve configuratiemap in een zip-archief met tijdstempel in je
  thuismap. `.bak`-back-ups en geïnstalleerde plug-ins worden meegenomen. Lokale
  geschiedenis wordt weggelaten, omdat die de tekst van je bestanden bevat in
  plaats van configuratie. Een dialoogvenster vraagt het vóór het exporteren
  wanneer er iets gevoeligs weg te laten is:
  - AI-API-sleutels worden nooit geëxporteerd: niet de sleutelhanger van het
    systeem en niet de versleutelde map `keys/` die ze bevat waar er geen
    sleutelhanger is (zie
    [Waar API-sleutels worden bewaard](/docs/ai#where-api-keys-are-kept)).
  - De geschiedenis van HTTP-responses van de HTTP-client wordt weggelaten,
    tenzij je **Geschiedenis van HTTP-antwoorden opnemen** aanvinkt: opgeslagen
    responses bevatten de body van de response en volledige verzoek-URL's, die
    tokens of sleutels kunnen bevatten.

  Een wachtwoord of token in de repository-URL van
  [Instellingensynchronisatie](/docs/settings-sync) wordt altijd uit de export
  verwijderd. Runtimebestanden worden nooit meegenomen: gedownloade taalservers
  en debugadapters, de geïnstalleerde ShellCheck en shfmt, de Typst CLI,
  `jdtls`-werkruimten, de map `sync/`, de lockbestanden, het bestand van het
  MCP-eindpunt met zijn actieve token, en het sessielog.
- **Standaardwaarden herstellen** (de voettekst van het venster, of Instellingen
  → Geavanceerd) vraagt het eerst, en **Annuleren** is de standaardknop. Het
  dialoogvenster somt op wat wordt teruggezet en wat behouden blijft, en noemt de
  back-up die het gaat schrijven.
  - Teruggezet: instellingen voor weergave, editor en taal, het gekozen
    sneltoetsenschema (terug naar Emacs), tool- en serveropdrachten, opties voor AI
    en taalservers, externe tools, TODO-patronen, de werkbalkindeling, en
    plug-ins (uitgeschakeld).
  - Behouden: AI-API-sleutels, de Sync-verbinding, opgeslagen externe sites,
    tekstzoom, je eigen sneltoetsen (bewaard bij het sneltoetsenschema waarin je ze
    hebt gemaakt; sneltoetsen van macro's, externe tools en
    uitvoerconfiguraties gaan mee naar het standaardsneltoetsenschema), fragmenten,
    sjablonen, afkortingen, macro's en het persoonlijke woordenboek. Een limiet
    van Lokale geschiedenis die hoger is dan de standaard, blijft ook behouden,
    zodat terugzetten nooit revisies verwijdert.

  Voordat er iets wordt teruggezet, worden de huidige voorkeuren naast
  `settings.json` opgeslagen als `settings.json.before-reset-<date>.bak`, en de
  statusbalk noemt dat bestand. Kan de kopie niet worden geschreven, dan wordt
  niets teruggezet.
- **Configuratie importeren…** (Instellingen → Geavanceerd, of *Configuratie:
  Importeren uit zip*, `config.import`) leest een zip die met Configuratie
  exporteren is gemaakt. Het dialoogvenster somt de onderdelen op: voorkeuren,
  het sneltoetsenschema en sneltoetsen, externe tools, fragmenten,
  bestandssjablonen, afkortingen, het persoonlijke woordenboek, macro's, je eigen
  thema's, externe sites, bladwijzers, notities en breakpoints, en plug-ins. Bij
  elk onderdeel staat of de zip het bevat en wat het hier zou vervangen,
  toevoegen en verwijderen. Vink een onderdeel uit om het jouwe te houden.
  Bladwijzers, notities en breakpoints (die noemen bestanden met de paden van de
  andere computer) en plug-ins (die voeren code uit) beginnen uitgevinkt.
  - Een onderdeel dat je importeert, vervangt het jouwe in zijn geheel. Een lege
    AI-API-sleutel in de zip behoudt de sleutel die je hebt, en een plug-in
    waarvan de kopie in de zip geen `data/` heeft, behoudt hier zijn gegevens.
  - Beveiligingsinstellingen worden nooit geïmporteerd: ondersteuning voor
    plug-ins, de URL van het plug-inregister en de controle van de handtekening
    ervan, ondersteuning voor MCP, de goedkeuringen voor bewerkingen en
    opdrachten en de opdrachten die je hebt toegestaan, en de IDE-verbinding met
    Claude Code blijven hier zoals ze zijn, wat de zip ook zegt. Het
    dialoogvenster zegt dat onder voorkeuren.
  - Geïmporteerde plug-ins die in de zip aan stonden, staan hier ook aan, maar
    geen ervan draait totdat je opnieuw instemt met wat hij doet: Instellingen →
    Plug-ins toont elk als *Gewijzigd sinds je hem inschakelde*, en aanvinken
    toont wat hij kan doen. Updates of verwijderingen die op de andere computer
    op een herstart wachtten, worden nooit geïmporteerd.
  - Vensterindelingen, recente bestanden, projecten, vertrouwde mappen en Lokale
    geschiedenis horen bij de andere computer en worden nooit geïmporteerd; het
    dialoogvenster zegt hoeveel bestanden het weglaat.
  - Voordat er iets wordt vervangen, wordt je huidige configuratie gekopieerd
    naar `backups/` in de configuratiemap.
  - Voorkeuren, sneltoetsen, externe tools, fragmenten, sjablonen, afkortingen
    en het woordenboek gelden meteen in elk open venster. Macro's, thema's,
    externe sites, bladwijzers en plug-ins gelden na een herstart, die het
    laatste dialoogvenster aanbiedt met **Nu herstarten**.
  - Een bestand dat geen zip is, een zip zonder `settings.json` bovenaan, een
    item buiten de configuratiemap, een zip die groter is dan een export zou
    zijn, of een export van een nieuwere Editora wordt geweigerd, en er wordt
    niets geïmporteerd.
- **Herstellen uit back-up…** (Instellingen → Geavanceerd, naast
  **Standaardwaarden herstellen**) toont die back-ups, nieuwste eerst, in een
  kiezer (typ om te filteren, Enter om te kiezen, Esc om te annuleren), en zet
  degene die je kiest terug. De geldende instellingen worden eerst als nieuwe
  back-up opgeslagen, zodat een herstel op dezelfde manier ongedaan kan worden
  gemaakt.

## Meer

- Sneltoetsenschema's en sneltoetsen aanpassen: [Sneltoetsenschema's en sneltoetsen](/docs/keymaps).
- Thema's, lettertypen en zoom: [Thema's en lettertypen](/docs/themes-fonts).
- Fragmenten en sjablonen: [Fragmenten en sjablonen](/docs/snippets-templates).
- Dezelfde fragmenten, afkortingen, sjablonen, hetzelfde woordenboek en dezelfde
  sneltoetsen op elke computer: [Instellingensynchronisatie](/docs/settings-sync).

Alle interne details staan in de
[README](https://github.com/adriandeleon/Editora/blob/master/README.md).
