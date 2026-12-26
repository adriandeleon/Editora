---
title: Opdrachtregel
description: "Opdrachtregelopties voor het openen van bestanden, projecten, configuratiemappen en de focusmodi, en het uitvoeren van .http-bestanden vanaf de opdrachtregel."
source: 073a67f7f622
---

Editora accepteert een paar opdrachtregelargumenten. Bij de native installatieprogramma's neemt het
startprogramma ze aan; vanuit de broncode bouw je de jar en geef je ze daaraan mee:
`java -jar target/Editora-*.jar <flags>`.

## Waar staat het startprogramma?

De voorbeelden op deze pagina schrijven het startprogramma als `editora`. Of die opdracht
bestaat, hangt af van hoe je hebt geïnstalleerd:

| Pakket | Startprogramma |
| --- | --- |
| **Linux `.deb`** | `editora` in je `PATH` (een link `/usr/bin/editora` naar `/opt/editora/bin/editora`) |
| **Linux `.tar.gz`** | `editora` in je `PATH` na `./install.sh` (`~/.local/bin/editora`, of `/usr/local/bin/editora` met `sudo`); of voer `./Editora/bin/Editora` uit waar het staat |
| **Linux `.rpm`** | `/opt/editora/bin/editora`; er wordt geen opdracht `editora` toegevoegd, dus maak zelf een symlink als je er een wilt |
| **Linux `.AppImage`** | Het `.AppImage`-bestand zelf; er wordt niets aan je `PATH` toegevoegd |
| **macOS `.dmg`** | Het eigen startprogramma van de geïnstalleerde app; er wordt geen opdracht `editora` aan je `PATH` toegevoegd |
| **macOS Homebrew-cask** | Hetzelfde als de `.dmg`: de app komt in Programma's, en er wordt geen opdracht `editora` aan je `PATH` toegevoegd |
| **Windows `.msi`** | `editora` in je `PATH`: het installatieprogramma voegt de map van Editora eraan toe (en haalt hem weg bij het verwijderen). Voor wat in de terminal wordt afgedrukt, gebruik je `editora-cli` (zie hieronder) |
| **Fat jar** | `java -jar Editora-<version>-<platform>.jar` (heeft JDK 25 nodig) |

Op Linux is `bin/editora` een klein script dat de app (`bin/Editora`) start met
`MALLOC_ARENA_MAX=2`, wat voorkomt dat de C-bibliotheek per thread geheugen reserveert
en het geheugengebruik van Editora verlaagt; een waarde die je zelf instelt, blijft behouden. De menu-items van
de `.deb` en de tarball, de opdracht `editora` en de AppImage starten allemaal via dat script; het
menu-item van de `.rpm` start `bin/Editora` rechtstreeks.

Waar er geen opdracht `editora` is, vervang je die in de voorbeelden door het startprogramma.

Op Windows is `Editora.exe` een vensterprogramma: het opent bestanden vanuit elke
terminal, maar wat het afdrukt, gaat verloren en de terminal wacht er niet op.
Ernaast staat een consolestartprogramma, **`editora-cli.exe`**, voor de opdrachten die
iets afdrukken: `editora-cli --version`, `editora-cli --help` en
`editora-cli http api.http` schrijven naar de terminal en geven hun afsluitstatus terug.

## Opties

| Optie | Effect |
| --- | --- |
| `--version`, `-V`, `-v` | De versie afdrukken en afsluiten (geen GUI) |
| `--help`, `-h` | Het gebruik afdrukken en afsluiten (geen GUI) |
| `--config-dir <path>`, `--config-dir=<path>` | Deze configuratiemap gebruiken (of stel `EDITORA_CONFIG_DIR` in) |
| `--dev` | Een afgezonderde configuratie in `~/.editora-dev/` gebruiken |
| `--project <dir>`, `--project=<dir>` | Deze map als project openen (als projecten zijn ingeschakeld). Een map die los wordt opgegeven, zoals in `editora .`, doet hetzelfde |
| `--new-file[=name]` | Een nieuwe naamloze buffer openen (eventueel met een naam) |
| `--zen` | Starten in de Zenmodus (alleen voor deze sessie) |
| `--expert` | Starten in de Expertmodus, een lichtere focusmodus (alleen voor deze sessie) |
| `--simple` | Starten in de Eenvoudige UI-modus (alleen voor deze sessie) |
| `--agent` | De AI-agent openen in de [agentindeling](/docs/ai#agent-layout): de chat krijgt het venster, en bestanden die hij toont, openen ernaast. Met een map, zoals in `editora --agent .`, is het het venster van dat project |
| `--prompt <text>`, `--prompt=<text>` | `<text>` naar de AI-agent sturen zodra het venster open is, zoals in `editora --agent . --prompt "Fix the failing tests"` (impliceert `--agent`) |
| `--resume` | De laatste chat met de AI-agent van het project heropenen (impliceert `--agent`); met `--prompt` gaat de prompt naar die chat |
| `--ade` | De ADE openen, het venster voor agentsessies (alfa), in plaats van de IDE; met `--project <dir>` op die map. Bestanden die ermee worden genoemd, openen nog steeds in de IDE. Instellingen → Werkruimte → **Starten met** kiest het venster dat een gewone start opent |
| `--minimized` | De ADE starten achter zijn [systeemvakpictogram](/docs/ade#the-tray-icon), of geminimaliseerd wanneer het pictogram uit staat of er geen verschijnt (houdt `--ade` in). Dit is wat [starten bij het aanmelden](/docs/ade#starting-at-login) uitvoert |
| `--disable-plugins` | Starten zonder geladen plug-ins (alleen voor deze sessie) |
| `--single-window[=project]` | Maar één venster openen, niet de hele opgeslagen set (alleen voor deze sessie) |
| `--no-session` | Alleen de hier opgegeven bestanden openen; de opgeslagen sessie niet herstellen |
| `--new-instance` | Een apart editorproces starten in plaats van de start over te dragen aan het proces dat al op dezelfde configuratiemap draait |
| `--diff-ui LEFT RIGHT` | Bestanden of mappen openen in een afgezonderde vergelijkingswerkruimte |
| `--wait`, `-w` | Pas terugkeren wanneer de opgegeven bestanden gesloten zijn (zie [Editora als editor voor Git](#editora-as-gits-editor)) |
| `-` | De standaardinvoer in een nieuw tabblad lezen (zie [Uitvoer naar Editora sturen](#piping-into-editora)) |
| `--report` | Een geredigeerd probleemrapport (systeemgegevens en de laatste twee sessielogs) in de huidige map schrijven en er een GitHub-issue voor openen, zonder de editor te starten (zie [Een probleem melden](/docs/troubleshooting#reporting-a-problem)) |
| `--` | Elk argument erna is een bestand (zie [Bestanden openen](#opening-files)) |

Een optie die Editora niet kent, stopt de start: `editora --config-dri /tmp/x`
drukt `Editora: unknown option: --config-dri` af en hoe je hulp krijgt, en sluit af
met status 2 voordat er een venster opent, in plaats van te starten met je echte
instellingen. Dat geldt ook voor een optie met één streepje. De JVM-opties die een
startprogramma tussen de argumenten kan laten staan (`--add-exports`, `--add-opens`, `-p`),
worden met hun waarden overgeslagen.

`--single-window` opent precies één venster in plaats van elk venster te herstellen
dat bij het laatste afsluiten open was: zonder waarde opent het het venster zonder project; met een naam
(`--single-window=MyProject`) het venster van dat project (en anders het venster zonder project
als er geen project overeenkomt). Het geldt alleen voor deze sessie, dus je opgeslagen indeling met meerdere vensters blijft
ongemoeid en de volgende gewone start herstelt alles.

`--no-session` slaat de bestanden van de opgeslagen sessie helemaal over en opent alleen wat je
op de opdrachtregel hebt genoemd. Het is bedoeld voor starten vanuit een bestandsbeheerder of een script,
waar het herstellen van de laatste sessie alleen tijd kost: elk hersteld bestand is een
buffer om te laden en, zodra het wordt getoond, een bestand om te kleuren en een taalserver om
te draaien, voor bestanden die je niet wilde zien. Het geldt ook alleen voor deze sessie, dus je opgeslagen tabbladen
blijven zoals ze waren en worden niet vervangen door de bestanden die je hebt geopend.

`--disable-plugins` laadt voor de sessie helemaal geen plug-ins, wat er in Instellingen
→ Plug-ins ook staat, en slaat niets op: het is de uitweg uit een plug-in die Editora
bij het opstarten laat hangen of kapotmaakt. Instellingen → Plug-ins en Doctor melden wanneer het aan staat.
Zet de plug-in daar uit of verwijder hem; **Nu herstarten** start Editora opnieuw
zonder de optie. Zie [Plug-ins](/docs/plugins#if-a-plugin-breaks-startup).

## Editora als editor voor Git

Met `--wait` (of `-w`) keert de opdracht pas terug wanneer de bestanden die ze heeft
geopend, gesloten zijn. Dat verwachten Git en andere tools van een editor:

```bash
git config --global core.editor "editora --wait"
export EDITOR="editora --wait"
```

`git commit` opent het bericht dan in Editora: schrijf het, sla het op en sluit het
tabblad om verder te gaan. De bestanden openen waar die van elke start openen, in de
draaiende editor. Draait er geen, dan wordt er een gestart, en die blijft daarna open.
Bij meerdere bestanden wacht de opdracht op allemaal. Ook Editora afsluiten beëindigt het
wachten.

Met `--diff-ui` wacht ze tot het diffvenster gesloten is, voor `git difftool`:

```bash
git config --global diff.tool editora
git config --global difftool.editora.cmd 'editora --wait --diff-ui "$LOCAL" "$REMOTE"'
```

De afsluitstatus is 0 zodra alles gesloten is, 1 wanneer de editor niet kon starten of
eindigde zonder de bestanden te sluiten (bijvoorbeeld door een crash), en 2 bij een
gebruiksfout, zoals `--wait` zonder iets om op te wachten. Ctrl+C beëindigt het wachten en
laat het tabblad open. `--wait` kan niet worden gecombineerd met `--new-instance` of
`--disable-plugins`. Gebruik op Windows `editora-cli` in plaats van `editora`.

## Uitvoer naar Editora sturen

`-` leest de standaardinvoer:

```bash
git diff | editora -
kubectl logs -f deploy/api | editora -
```

- Wanneer de opdracht binnen een seconde eindigt, opent de uitvoer in een nieuw tabblad met
  de naam *stdin*, dat je bewerkt en opslaat zoals elke niet-opgeslagen tekst.
- Wanneer ze nog loopt, of meer dan 16 MB schrijft, is het tabblad alleen-lezen en volgt het
  haar als een [log](/docs/log-viewer): niveaus zijn gekleurd, en het filter en ‘Volgen’
  werken. Zoals bij elke logstream blijft van een heel lange alleen het einde bewaard.
  Het tabblad sluiten beëindigt de opdracht.

De invoer wordt als UTF-8 gelezen. Voeg `--wait` toe om de opdracht pas te laten
terugkeren wanneer het tabblad gesloten is. Een bestand dat echt `-` heet, open je met
`editora ./-`.

## .http-bestanden uitvoeren

`editora http` voert de verzoeken van een of meer `.http`-bestanden uit zonder een
venster te openen, voor CI en scripts, op de manier van `ijhttp` van JetBrains:

```bash
editora http api.http
```

Elk bestand wordt uitgevoerd zoals **Alles uitvoeren** het in de editor uitvoert: de verzoeken op volgorde, één
cookiepot, latere verzoeken die eerdere responses lezen, en de
`# @assert`-controles en JavaScript-handlers van elk verzoek na de response ervan (zie de
[HTTP-client](/docs/http-client-scripts)). Het drukt elke
response en elk testresultaat af. Omgevingsbestanden worden gevonden zoals de editor
ze vindt.

| Optie | Effect |
| --- | --- |
| `-e`, `--env <name>` | Omgeving `<name>` uit de env-bestanden gebruiken |
| `--env-file <file>` | Het openbare env-bestand (standaard: `http-client.env.json`, gevonden zoals de editor het vindt) |
| `--private-env-file <file>` | Het privé env-bestand (standaard: `http-client.private.env.json`) |
| `-V`, `--env-variables <name=value>` | Een variabele instellen boven op de env-bestanden; herhaal de optie voor meer |
| `-P`, `--private-env-variables <name=value>` | Hetzelfde, met de waarde gemaskeerd in wat wordt afgedrukt |
| `-L`, `--log-level <level>` | `BASIC` (de standaard), `HEADERS`, of `VERBOSE` (ook bodies) |
| `-r`, `--report[=<dir>]` | Een JUnit XML-rapport schrijven naar `<dir>/report.xml` (standaard `reports`) |
| `--no-scripts` | Geen JavaScript-handlers of pre-request-scripts uitvoeren, die Node.js nodig hebben |
| `--node <path>` | De Node.js die ze uitvoert (standaard: `node`) |
| `-h`, `--help` | De opties afdrukken en afsluiten |

Geheimen (`$processEnv`, `$env`, `$dotenv`) worden gelezen en scripts worden uitgevoerd zonder
te vragen: de opdracht uitvoeren is de toestemming waar de editor om zou vragen. De
afsluitstatus is 0 wanneer elk verzoek een response kreeg en elke test slaagde, 1 wanneer een
verzoek mislukte of niet werd verstuurd, een test mislukte of een handler stopte met een
fout, en 2 bij een gebruiksfout, zoals een onbekende optie, een bestand dat niet kan worden
gelezen of een omgeving die geen enkel env-bestand definieert. Een status als 404 alleen is geen
fout; een `# @assert` zegt wat er wordt verwacht. Op Windows voer je het uit als
`editora-cli http …`.

## Een agent verbinden via MCP

`editora mcp` biedt de [MCP-tools](/docs/mcp) van Editora aan via standaardinvoer en -uitvoer,
voor een agent die zijn MCP-servers als programma's start. Het vindt de
draaiende editor zelf, dus je stelt het één keer in:

```bash
claude mcp add --scope user editora -- editora mcp
```

**Verbindingsopdracht kopiëren** op Instellingen → MCP-server kopieert die regel met het
startprogramma van je installatie in plaats van `editora`. De opdracht opent geen venster; Editora
moet draaien met de MCP-server aan om de tools te laten werken. Geef
`--config-dir <path>` of `--dev` mee om een Editora te bereiken die daarmee is gestart; zonder
die opties doet `EDITORA_DEV=1` wat `--dev` doet en noemt `EDITORA_CONFIG_DIR` de
configuratiemap, net als bij Editora. `--root <folder>` (een absoluut pad) zorgt ervoor dat
toolaanroepen die geen bestand noemen, zoals een zoekopdracht of de Git-status, over die
map gaan in plaats van over die van het venster met de focus; de eigen agents van Editora geven het mee. Op
Windows gebruik je `editora-cli mcp`.

## Bestanden openen

Geef een of meer bestandsdoelen op, elk eventueel met een regel en kolom:

```
editora path/to/file.txt
editora src/Main.java:42
editora notes.md:10:5
```

Elk doel opent in een eigen tabblad met focus en springt naar de opgegeven positie. Bestandsdoelen,
`--project` en `--new-file` zijn te combineren, dus je kunt een project openen en
in één opdracht naar een bestand springen.

Elk argument na `--` is een bestand, dus `editora -- -notes.txt` opent een bestand
waarvan de naam met een streepje begint. Daar is een losse `-` ook een bestandsnaam.

## Eén editor, niet twee

Als Editora al draait op dezelfde configuratiemap, **gaat een tweede start
naar de draaiende editor en sluit af**. Het draaiende proces wordt hergebruikt, met zijn
taalservers en zijn geheugen, en er wordt geen tweede editor gestart. Wat de
draaiende editor doet, hangt af van waar de start om vroeg:

| Start | Resultaat |
| --- | --- |
| Bestanden (`editora notes.md`) | De bestanden openen in een nieuw venster, of in het venster van een open project waar ze bij horen |
| `--project <dir>` | Het venster van dat project opent, of komt naar voren als het al open is; bestanden die ermee worden genoemd, openen als tabbladen in dat venster |
| `--new-file` | De nieuwe buffer opent in een nieuw venster |
| `--diff-ui LEFT RIGHT` | De vergelijking opent in een eigen venster |
| `--ade` | Het ADE-venster opent, of komt naar voren als het al open is (ook van achter zijn systeemvakpictogram) |
| `--minimized` | Het ADE-venster opent achter zijn systeemvakpictogram; een venster dat al open is, blijft waar het is |
| Niets te openen (`editora`, of het app-pictogram) | Het huidige venster van de editor wordt naar voren gehaald |

Bestanden openen in een **nieuw venster**, naar voren gehaald, met de focusmodus
waar je om vroeg (bijvoorbeeld `--expert`) erop toegepast, zodat een bureaubladitem als "Editora
Expert Mode" nog steeds in de Expertmodus opent. Het venster waarin je aan het werk was, blijft
met rust gelaten: de bestanden komen er niet als tabbladen in terecht, en de vensteropmaak verandert niet.

De uitzondering is een bestand dat **al open is**. Het venster waarin het staat, wordt
naar voren gehaald in plaats van het een tweede keer te openen, omdat twee onafhankelijke buffers
op één bestand bewerkingen kwijtraken: de ene opslaan maakt de andere verouderd.

Bestanden in de map van een project dat **in een venster open is**, gaan naar dat
venster, zoals bij `code FILE` of `idea FILE`:
`editora src/App.java` uitvoeren vanuit een terminal in je project opent het naast de andere bestanden van
het project, met de build, uitvoerconfiguraties en vertrouwen ervan, in plaats van in een
venster zonder project.

Deze vensters worden buiten je opgeslagen indeling gehouden, zodat een bestand dat vanuit de
bestandsbeheerder is geopend bij de volgende start niet terugkomt als leeg venster.

De overdracht bestaat omdat op Linux en Windows een bestandsbeheerder het pad
als opdrachtregelargument doorgeeft, wat een nieuw proces start. Zonder de overdracht
betaalt een klik op een bestand een volledige koude start en blijft er een tweede editor in het geheugen staan.
macOS heeft dat probleem niet, omdat Finder een gebeurtenis aan de draaiende
app levert, en de overdracht gebruikt datzelfde codepad.

Twee soorten starts starten altijd hun eigen proces:

- alles wat **`--new-instance`** meegeeft
- `--disable-plugins`, omdat de draaiende editor zijn plug-ins al heeft geladen

Een instantie hoort bij haar **configuratiemap**. `--dev` en `--config-dir`
schakelen de overdracht niet uit; ze kiezen bij welke map, en dus bij welke draaiende
editor, een start hoort. Een start met `--dev` gaat naar de editor die al draait
op `~/.editora-dev/`, nooit naar je dagelijkse, en twee sessies met `--config-dir`
blijven onafhankelijk. Als de overdracht om welke reden ook mislukt, krijgt de
start gewoon een eigen editor.

`--new-instance` geeft twee processen op één configuratiemap. Geen van beide overschrijft
de instellingen of gegevens van de ander, maar elk ziet de wijzigingen van de ander pas na een
herstart; zie
[Configuratie](/docs/configuration#two-editors-on-one-config-folder).

## Bestanden openen vanuit de bestandsbeheerder

Editora registreert zich bij het bureaublad als teksteditor, zodat het verschijnt waar
je bestandsbeheerder een keuze uit apps biedt. Wat het installatieprogramma kan claimen,
verschilt per platform:

| Pakket | Registratie |
| --- | --- |
| **Windows `.msi`** | Editora verschijnt onder *Openen met* in Verkenner voor de tekst- en brontypen die het bewerkt |
| **Linux `.deb`** | Een item *Openen met* en een opdracht `editora` in je `PATH`; het stelt ook *Editora Expert Mode* in als standaardteksteditor van het systeem, wat je eigen keuze per gebruiker nog steeds overschrijft |
| **macOS `.dmg`** | *Open met* in Finder, via de documenttypen die de app-bundel declareert |
| **Linux `.rpm`** | Geen koppeling: voer `/opt/editora/bin/Editora` uit, of open bestanden vanuit Editora |
| **Linux `.tar.gz`** | `install.sh` voegt een item in het toepassingsmenu toe en de opdracht `editora` |
| **Linux `.AppImage`** | Er wordt niets geregistreerd: het bestand draait waar het staat |

Windows geeft het bestand dat in een bestandsbeheerder is gekozen als opdrachtregelargument
aan een app door, en niets koppelt een extensie aan Editora tenzij het installatieprogramma dat
zegt. De MSI registreert Editora voor die typen, en daardoor kan een bestandsbeheerder
het een bestand doorgeven.

**Het neemt je bestaande standaarden niet over.** Op Windows 8+ wint de keuze per gebruiker
van de shell van alles wat een installatieprogramma schrijft, dus een type dat je al
met iets anders opent, blijft daarmee openen en Editora wordt
ernaast aangeboden. Een extensie die niets anders claimt, opent wel met Editora, wat het
bedoelde resultaat is voor typen zoals `.tfvars`.

De lijst bestaat uit elke extensie die Editora aan een taal koppelt, behalve `.html`,
`.htm`, `.xhtml` en `.svg`, die aan de browser en de afbeeldingsviewer worden overgelaten.
Het Linux-pakket maakt dezelfde keuze, dus de twee installatieprogramma's claimen dezelfde
typen.

## Voorbeelden

```bash
# A throwaway instance that won't touch your real config
editora --dev

# Open a folder as a project and jump to a line
editora --project ~/code/app src/main/java/App.java:88

# Start a quick scratch buffer in Zen mode
editora --new-file=scratch.md --zen

# Open a file in a second editor rather than the running one
editora --new-instance notes.md

# Bring the running editor to the front
editora

# What a desktop "Open With" entry passes: just these files, no saved session
editora --expert --single-window --no-session README.md
```

`--zen`, `--expert` en `--simple` gelden alleen voor de huidige sessie; ze veranderen je
opgeslagen voorkeuren niet. De opties voor de configuratiemap zijn beschreven in
[Configuratie](/docs/configuration).
