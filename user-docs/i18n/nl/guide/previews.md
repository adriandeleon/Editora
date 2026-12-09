---
title: Slimme bestandsvoorbeelden
description: "Weergegeven voorbeelden en uitleg in gewone taal van data- en configuratiebestanden, van bomen voor JSON, YAML en TOML en OpenAPI-documentatie tot bestanden voor systemd, ssh en crontab."
source: 67fdd1b02919
---

Veel bestandstypen krijgen hetzelfde voorbeeld met 3 modi (Editor / Gesplitst / Voorbeeld) als
Markdown, waarmee ruwe data en configuratie leesbaar worden. Elk staat **standaard
aan**, en elk type voorbeeld heeft zijn eigen schakelaar op de kaart **Bestandsvoorbeelden**
van **Instellingen → Editor**.

Welk bestand het ook is, dezelfde twee opdrachten wisselen de weergave: **`view.togglePreview`**
wisselt tussen de editor en het volledige voorbeeld, en **`view.toggleSplitPreview`**
wisselt tussen de editor en een gesplitste weergave van editor plus voorbeeld. Ze werken op het
soort voorbeeld dat het actieve bestand heeft, dus je hoeft per type niets te onthouden. Een zwevende
schakelaar met 3 modi verschijnt ook rechtsboven in elk bestand met een voorbeeld.

## Gestructureerde data en API-documentatie

- `.json`, `.yaml` en `.toml` tonen een inklapbare **databoom** met kleuren per type.
- JSON Lines (`.jsonl`, `.ndjson`, `.jsonlines`) toont de records als een boom
  met het regelnummer als sleutel; een regel die geen enkele JSON-waarde is, toont in plaats daarvan
  een link ernaartoe.
- `.xml` (xsd, xsl, fxml, wsdl, rss enzovoort) toont een getrouwe **DOM-boom**
  van tags, attributen en tekst. Een `pom.xml` krijgt in plaats daarvan [een eigen
  weergave](#maven-poms). Wanneer een XML-bestand niet kan worden weergegeven, toont het
  voorbeeld de melding van de parser met een link **Regel N, kolom M** die
  naar de plek springt (een weergave met alleen het voorbeeld schakelt over naar Gesplitst om die te tonen). Een DTD
  (`.dtd`, `.ent`, `.mod`) is geen document, dus heeft geen voorbeeld; de
  Structuur ervan somt in plaats daarvan de declaraties op (zie
  [Zonder de XML-server](/docs/xml#without-the-xml-server)).
- Een JSON- of YAML-bestand dat wordt herkend als specificatie voor **OpenAPI 3 / Swagger 2**, wordt in plaats daarvan
  weergegeven als bladerbare **API-documentatie**: endpoints met gekleurde badges voor de methode,
  parameters, responses en schema’s. Wissel tussen de boom en de documentatie met
  `structured.toggleView`.

![petstore.yaml in de weergave Gesplitst: links de YAML en rechts API-documentatie met de titel Pet Store 1.0.0, met de server en kaarten voor de GET- en POST-endpoints met hun parameters en responses](/screenshots/docs/openapi-preview.png "Een OpenAPI-specificatie toont als voorbeeld API-documentatie naast de bron.")

## Maven-poms

Een `pom.xml` krijgt als voorbeeld een **overzicht** in plaats van de algemene XML-boom, die
elke dependency over vier geneste rijen verspreidt. Je krijgt de coördinaten, parent,
URL en SCM, daarna modules, dependencies, beheerde dependencies, plug-ins, beheerde
plug-ins, reporting-plug-ins, repository's, properties, en de eigen set van elk profiel.
De naam van het artifact en de versie staan in uitgelijnde kolommen, zodat je de versies
van boven naar beneden in een kolom kunt lezen, en een naam wordt in een smalle splitsing nooit midden in
een woord afgebroken. Een repository-rij krijgt het label *plug-in-repository* als het er een is, en
*niet Maven Central* als de URL ergens anders naartoe wijst. De rij van een profiel zegt wanneer
Maven het activeert (*wordt actief wanneer: jdk [17,), property env.CI*), naast de markering
*standaard actief*.

Het overzicht lost de omwegen op die je anders terugsturen naar boven in het bestand:

- Een **versie `${property}` wordt opgelost**, met de verwijzing ernaast
  (`5.10.2  ${junit.version}`), ook properties die in termen van andere
  properties zijn gedefinieerd en de ingebouwde `project.*`.
- Een **lege versie wordt ingevuld** vanuit de eigen `<dependencyManagement>`
  of `<pluginManagement>` van het bestand en krijgt het label *beheerd* (`2.0.17  managed`).
- Voor een lokaal bestand wordt ook de **keten van parents ernaast** gelezen, via
  `<relativePath>` (de standaard van Maven is `../pom.xml`) of, wanneer dat niets oplevert, de
  pom van de parent in je lokale repository, en evenzo de **BOM's** die het bestand
  importeert, opgezocht in de lokale repository. Een versie die zij beheren, toont het
  nummer met de bron: *van reactor-parent 2.0.0*, *van junit-bom 5.11.0
  (import)*. De parent-regel noemt de bestanden die zijn gelezen.

Waar de bestanden geen antwoord geven, zegt het overzicht dat: een lege versie onder een
gedeclareerde `<parent>` die niet werd gevonden, toont *geërfd*, een losse `${…}`
toont *niet opgelost*, en een versie die een BOM waarschijnlijk beheert maar die het overzicht
niet kan vastleggen, toont *waarschijnlijk van* die BOM. Een extern bestand (SFTP) wordt gewoon
als één bestand gelezen. Het overzicht is nog steeds geen effectieve pom: profielen, BOM's
die door een parent worden geïmporteerd en herschrijvingen van `<relativePath>` via instellingen worden niet
gevolgd.

Het overzicht is een plek om vanuit te werken, niet alleen om te lezen. Een rij brengt je naar het
element in de editor, een sectietitel klapt de rijen in (**Properties**
begint ingeklapt bij een pom met meer dan twaalf), en een veld **Rijen filteren…**
bovenaan beperkt elke sectie tot de rijen die de tekst noemen. Een pom die
niet kan worden geparsed, noemt de regel en kolom van de fout, en de melding is een
link ernaartoe.

Elk bestand met de naam `pom.xml` of `*.pom` komt in aanmerking, plus alles wat aan de inhoud als
pom wordt herkend, dus een `pom-template.xml` of een `effective-pom.xml` krijgt dezelfde weergave.
**`pom.toggleView`**, of **Tonen als XML-boom** in het rechtsklikmenu van het voorbeeld,
schakelt over naar de standaard XML-weergave en terug. Instellingen → Editor → Bestandsvoorbeelden
schakelt het overzicht helemaal uit.

Poms hebben ook een [Maven-submenu](/docs/maven#the-maven-submenu) in hun
rechtsklikmenu.

![Een pom.xml in de modus Voorbeeld: de naam van het artifact shelf-debug-demo en de coördinaten, daarna Dependencies met junit-jupiter 5.13.4 in test-scope, Plugins met hun versies in een kolom, en Properties met hun waarden, onder een rijfilter](/screenshots/docs/pom-preview.png "Het overzicht van een pom.xml: de versies van boven naar beneden in één kolom.")

## Configuratiebestanden, uitgelegd in gewone taal

![deploy.crontab in de weergave Gesplitst: rechts elk schema uitgelegd, zoals Elke 15 minuten en Om 02:30, maandag tot en met vrijdag, met de volgende uitvoertijden, en een foute regel gemarkeerd met minuut 99 buiten bereik](/screenshots/docs/crontab-preview.png "Een uitgelegde crontab: elk schema in gewone taal met de volgende uitvoeringen, en een misvormde regel gemarkeerd.")

- **crontab** (`crontab`, `*.cron`, `cron.d/*`): elk schema in gewone taal
  (`30 2 * * 1-5` wordt "Om 02:30, maandag tot en met vrijdag"), de volgende uitvoertijden,
  en de macro's `@reboot` / `@daily`. Misvormde regels worden gemarkeerd met de fout
  in het veld.
- **fstab**: elke mount-regel uitgelegd: de apparaatspecificatie (UUID / LABEL / pad / CIFS
  / NFS), het koppelpunt, het bestandssysteem en de opties.
- **systemd**-units (`.service` / `.timer` / `.socket` / …): elke directive
  toegelicht, met de `OnCalendar=` van een `.timer` uitgelegd in gewone taal plus de volgende
  activeringen.
- **SSH-configuratie**: een verbindingsoverzicht van één regel per `Host`-blok plus
  toelichting bij de opties.
- **Dockerfile**: een samenvatting per buildfase (basisimage, poorten, werkmap, gebruiker,
  entrypoint, health check).
- **GitHub Actions**-workflows (herkend aan de inhoud): een samenvatting in gewone taal van
  de triggers (met de crons van `schedule:` uitgelegd) en de runner en stappen van elke job.

## Markwhen-tijdlijnen

Een [Markwhen](https://markwhen.com)-bestand (`.mw` of `.markwhen`) toont als voorbeeld een
**tijdlijn**. Elke regel is een gebeurtenis: een datum of een bereik, een dubbele punt, daarna de
tekst, zoals in `2026-02 / 2026-04: Design and prototype #Work`. Een `#`-kop
begint een groep, een regel `#Tag: color` in de kop kleurt de gebeurtenissen met die
tag, en `title:` geeft de tijdlijn een naam. Een regel die het voorbeeld niet kan lezen, wordt overgeslagen, dus een
half getypt bestand toont nog steeds de rest.

- **Tijdlijn-/kalenderweergave wisselen** (`markwhen.toggleView`, ook in het
  rechtsklikmenu van het voorbeeld) schakelt over naar een **maandkalender**. Editora
  onthoudt de weergave per bestand. Gebeurtenissen die meer dan tien jaar beslaan, zijn
  te breed voor de kalender, die dan zegt dat je de tijdlijn moet gebruiken.
- **Tijdlijn exporteren naar JSON…** (`markwhen.exportJson`, ook in het rechtsklikmenu)
  slaat de geparste tijdlijn op: de titel, de tagkleuren, de groepen, en van elke
  gebeurtenis het label, de tags, de regel en de datums.
- Het [bestandssjabloon](/docs/snippets-templates#file-templates) **Markwhen Timeline**
  begint een jaar met groepen, bereiken en gekleurde tags.

## Jupyter-notebooks

Een Jupyter-notebook (`.ipynb`) opent als zijn JSON-tekst. Het voorbeeld toont het
notebook zoals Jupyter dat doet, in plaats van de JSON-boom:

- **Markdown-cellen** worden als Markdown weergegeven, met de afbeeldingen die aan de
  cel zijn gekoppeld.
- **Codecellen** krijgen kleuring in de taal van het notebook, onder hun
  `In [n]:`. `In [ ]:` markeert een cel die nooit heeft gedraaid.
- **Uitvoer** komt na de cel:
  - afgedrukte tekst, en wat naar `stderr` ging;
  - elke waarde in tekstvorm, en zo verschijnt een pandas-tabel; de
    eigen waarde van de cel (de laatste expressie) komt onder `Out [n]:`, zoals in
    Jupyter;
  - afbeeldingen (PNG, JPEG, GIF en SVG);
  - de traceback van een fout, zonder kleurcodes.

Niets in een notebook wordt uitgevoerd. Uitvoer die alleen HTML is, toont de tekst ervan, en
een interactieve widget wordt bij naam genoemd in plaats van getekend. Het voorbeeld is alleen-lezen:
bewerk de JSON in de editor, of het notebook in Jupyter, en het voorbeeld
volgt. De regels zijn niet die van de JSON, dus het scrolt niet mee met de
editor, en dubbelklikken springt niet naar de bron. Het wordt afgedrukt en geëxporteerd
naar PDF zoals een Markdown-bestand.

Een notebook in nbformat 3 of ouder, of een dat geen geldige JSON is, toont waarom het
niet kan worden gelezen. Schakel het voorbeeld uit met **Voorbeeld van Jupyter-notebooks** op de
kaart **Bestandsvoorbeelden**; een notebook krijgt dan de JSON-boom.

## Viewers

- `.pdf`-bestanden openen in een alleen-lezen **paginaviewer** (gerasterd via PDFBox). De
  balk bovenaan bladert en zoomt: −, +, **Passend** en **1:1**. Het muiswiel
  zoomt rond de aanwijzer, Ctrl/Cmd+wiel zoomt sneller, en knijpen op een touchpad
  zoomt ook; Shift+wiel verschuift opzij, Alt+wiel verschuift omlaag, zijwaarts
  vegen verschuift, en slepen verschuift, zoals op de [Projectkaart](/docs/project-map#panning-and-zooming).
- Afbeeldingen (`.png`, `.jpg`, `.gif` en `.bmp`) openen in een alleen-lezen
  **afbeeldingsviewer** met dezelfde knoppen −, +, **Passend** en **1:1**; Ctrl+wiel zoomt.
- `.svg`-bestanden blijven bewerkbare XML maar krijgen een live **vectorvoorbeeld**: het wordt getekend
  via het JavaFX-canvas van JSVG en opnieuw getekend op de grootte waarop het wordt getoond, zodat
  het bij elke zoom scherp blijft in plaats van vaag te worden boven 200%, zoals een geschaalde
  bitmap doet. Transparante bestanden krijgen een dambordpatroon erachter, zodat een wit pictogram
  op een transparante achtergrond zichtbaar is in plaats van eruit te zien als een leeg paneel.
  Een SVG die niet kan worden getekend, toont de melding van de parser en een link **Regel N, kolom
  M** naar de fout, zoals het XML-voorbeeld.
  Markdown-badges en elke exportroute (PDF, afdrukken, Word, ODF) rasteren nog steeds.
- Binaire bestanden openen als een alleen-lezen [hexdump](/docs/editing#hex-viewer).

Met een PDF of een afbeelding in het actieve tabblad werken **Beeld: Tekst inzoomen**, **Tekst
uitzoomen** en **Tekstzoom herstellen** (`view.textZoomIn`, `view.textZoomOut`,
`view.textZoomReset`) en hun toetsen als zoom voor dat bestand, net als de knoppen −, + en 1:1.

Elk voorbeeld kan **naar PDF exporteren** vanuit het rechtsklikmenu, en *Bestand:
Weergegeven voorbeeld afdrukken…* (`preview.print`) en *Bestand: Voorbeeld exporteren naar
PDF…* (`preview.exportPdf`) werken op het soort voorbeeld dat het actieve bestand heeft. Boom-
en overzichtsvoorbeelden breken pagina's tussen rijen af, een OpenAPI-bestand voert de
documentatieweergave uit wanneer die wordt getoond, en een bestand dat niet kan worden geparsed,
heeft niets om te exporteren tot de syntaxfout is verholpen. Een heel lange boom stopt bij
4.000 rijen en zegt dat. Afbeeldingstabbladen worden afgedrukt en geëxporteerd met *Bestand: Afdrukken…* en
*Bestand: Exporteren naar PDF…*. Zie [Afdrukken en PDF-export](/docs/print-pdf).
