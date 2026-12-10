---
title: Markdown, Mermaid en voorbeeld
description: "Het live Markdown-voorbeeld, opmaakopdrachten, wikilinks, linting, LaTeX-wiskunde, Mermaid, en export naar PDF, HTML, Word of OpenDocument."
source: f4bb37411445
---

Editora geeft Markdown zelf weer (zonder ingebouwde browser) en geeft Markdown-bestanden
daarbovenop een volledige set bewerkingshulpen. Bestanden die eindigen op `.md`, `.markdown`, `.mdown`,
`.mkd`, `.mkdn`, `.mdwn`, `.mdx`, `.Rmd` en `.qmd` openen allemaal als Markdown.

Deze pagina behandelt het [voorbeeld](#live-preview), [bewerken](#editing),
[tabellen](#tables), [opmaak](#formatting),
[aanvullen en navigatie](#completion-and-navigation),
[links, wikilinks en backlinks](#links-wiki-links-and-backlinks),
[linting](#linting-math-and-editing-aids), [Mermaid](#mermaid-diagrams),
[export](#export-and-print) en de [instellingen](#settings).

## Live voorbeeld

Markdown-bestanden krijgen een weergave met 3 modi in de stijl van IntelliJ, via een zwevend bedieningselement
rechtsboven in de editor:

- **Editor**: alleen de bron.
- **Gesplitst**: links de bron, rechts het voorbeeld.
- **Voorbeeld**: alleen de weergegeven pagina.

![Een Markdown-bestand in de modus Gesplitst: links de bron en rechts het weergegeven voorbeeld met een kop, een takenlijst, een tabel en een codeblok, en rechtsboven het bedieningselement Editor / Gesplitst / Voorbeeld](/screenshots/docs/markdown-preview.png "De modus Gesplitst: links de bron, rechts het live voorbeeld.")

Een bestand opent in de weergave waarin het het laatst werd getoond. Een bestand zonder onthouden weergave,
en een nieuwe naamloze Markdown-buffer, opent in de standaardweergave die is ingesteld in
**Instellingen → Markdown** (*Markdown-bestanden openen in*, standaard Editor).

In Gesplitst blijven de twee panelen op hetzelfde blok staan terwijl je in een van beide scrolt (schakel
dit uit met *Beeld: Scrollsynchronisatie van Markdown-voorbeeld in-/uitschakelen*), en het blok waarin
de cursor staat, wordt in het voorbeeld gemarkeerd. Overschakelen naar Voorbeeld opent de pagina op de
plek waar je aan het bewerken was. De zoom en de positie van de scheidingslijn van Gesplitst worden
per bestand onthouden.

Het voorbeeld is gebouwd op CommonMark + GFM en probeert GitHub te evenaren: echte
selectievakjes in takenlijsten, inline code als pil, onderstreepte koppen, tabellen en afbeeldingen
(lokaal en extern, ook SVG-badges; zie [Externe afbeeldingen](#remote-images)).
Het wordt live bijgewerkt terwijl je typt, volgt
het actieve thema of zijn eigen schakelaar voor licht/donker, en onthoudt zijn modus per bestand.
Een bewerking bouwt alleen het blok opnieuw op dat ze raakt, en een lang document wordt
stuk voor stuk opgebouwd.

Naast GFM geeft het ook weer:

- **YAML-front matter**, als een tabel bovenaan. *Front matter verbergen in het
  voorbeeld* laat die weg, ook uit afdrukken.
- **GitHub-alerts**: `> [!NOTE]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]` en
  `[!CAUTION]` als gekleurde vakken met een titel.
- **Voetnoten**, genummerd en in beide richtingen gelinkt, ook inline voetnoten
  (`^[…]`).
- **Emoji-shortcodes** (`:rocket:`), tekst met `==highlight==`, `^superscript^`,
  `~subscript~` en `++inserted++`. Eén paar tildes vast aan het woord
  ervoor is subscript (`H~2~O`); los staand is `~struck~`
  doorgehaald, net als `~~struck~~`.
- **Definitielijsten** en **koppelankers**.
- **LaTeX-wiskunde** (zie [LaTeX-wiskunde](#latex-math)) en **Mermaid**-diagrammen (zie
  [Mermaid-diagrammen](#mermaid-diagrams)).
- **Een veilige subset van HTML**: `<br>`, `<kbd>`, `<sub>` / `<sup>`, `<b>`, `<i>`,
  `<em>`, `<strong>`, `<code>`, `<a>`, `<img>`, `<details>` / `<summary>` en
  `align="center"`.

Codeblokken tonen hun taal en scrollen zijwaarts in plaats van af te breken, net als
brede tabellen. Wijs een omheind of ingesprongen codeblok aan en er verschijnt een kopieerknop
in de rechterbovenhoek, naast de taal: één klik kopieert de code van het blok,
en een vinkje bevestigt dat het gelukt is. Een blok ` ```console ` of ` ```shell-session ` wordt getoond als een terminalsessie:
de prompt (`$ `, `# `, `user@host:~$ `, `(venv) $ `) is gedempt, de
opdracht erna krijgt kleuring als shell, en de regels die ze afdrukte, blijven gewoon. Een ontbrekende afbeelding toont haar alternatieve tekst, en een lokale afbeelding die
op schijf verandert, wordt opnieuw geladen. Een leeg document zegt *Nog niets om te bekijken*. Het
toolvenster Structuur toont de kopstructuur `#`…`######` van het document voor snelle
navigatie.

Een Markdown-bestand van meer dan 2 miljoen tekens dat ook is geopend in de
[modus voor grote bestanden](/docs/troubleshooting#performance), is te veel voor het voorbeeld om elke
bewerking te volgen: een strook zegt dat, en de knop **Vernieuwen** (`preview.refresh`) geeft
het opnieuw weer. Tot 2 miljoen tekens blijft het voorbeeld live, ook in de modus voor grote
bestanden (een geplakte `data:`-afbeelding kan één regel zo lang maken).

Het voorbeeld begrenst tabelcellen en het nesten van blokken en inline-elementen. Tekst die dieper
dan de limiet is genest, verschijnt als platte tekst. Een tabel boven de **tabellimiet** (een tabel van 2,3 MB
bereikt die) wordt in het voorbeeld gemeld in plaats van het leeg te laten.

### Werken in het voorbeeld

Zoom met het bedieningselement `−` / `+` of met Ctrl+wiel. In de modus Voorbeeld scrollen **Space** /
**PageDown** en **Backspace** / **PageUp** de pagina. De knop voor licht/donker van het voorbeeld
gaat van het volgen van het app-thema naar het andere thema, dan naar het eigen thema
van de app, vastgezet, en dan weer terug naar volgen.

Een **link in het voorbeeld is klikbaar** en toont een handcursor. Links met `http`, `https`
en `mailto` openen in je systeembrowser of e-mailprogramma; een relatieve of
`file:`-link opent in Editora wanneer die naar een bestand in het project of in de
map van het document wijst; links met `#heading`, `other.md#heading`, verwijzingslinks en wikilinks springen
naar hun doel (zie [Links volgen](#following-links)). Elke andere link wordt
geweigerd met een statusmelding. Met rechts op een link klikken opent hem nooit.

- **Selectievakjes van taken** kun je aanklikken om het item in de bron aan of uit te vinken.
- **Een afbeelding of diagram** opent vergroot met een klik, met **Vergroot weergeven** in het
  rechtsklikmenu, of met Enter of Space wanneer het de toetsenbordfocus heeft. Esc
  sluit het.
- **Tab** gaat door de links en afbeeldingen van de pagina.
- **Zoeken** doorzoekt de weergegeven tekst wanneer alleen het voorbeeld zichtbaar is, met
  dezelfde opties voor hoofdletters, hele woorden en regex als de editor.
- **Naar de bron gaan**: dubbelklik naast de tekst van een blok (of
  Ctrl/Cmd+dubbelklik ergens erop), of kies **Ga naar bronregel** in het
  rechtsklikmenu, en de cursor van de editor komt op de regel waar het blok vandaan kwam.

Zolang alleen het voorbeeld zichtbaar is, worden bewerkingsopdrachten geweigerd met een statusmelding
in plaats van de verborgen bron te wijzigen; schakel over naar Editor of Gesplitst om te bewerken.

### Selecteren en kopiëren

Tekst in het voorbeeld selecteer je zoals tekst in een document: slepen, dubbelklikken op een woord,
driemaal klikken op een blok, Shift-klik, Shift+pijltjes en Alles selecteren werken over
alinea's, koppen, lijsten, tabellen, codeblokken en alerts heen. Kopiëren zet zowel platte
tekst als opgemaakte HTML op het klembord, zodat plakken in een tekstverwerker of een
e-mail de opmaak behoudt.

Het rechtsklikmenu biedt **Kopiëren** (wanneer er een selectie is), **Alles kopiëren**,
**Alles selecteren**, **Ga naar bronregel**, **Vergroot weergeven** (op een afbeelding), **Linkadres
kopiëren** (op een link), **Codeblok kopiëren** (op een codeblok) en **Kopiëren als
HTML**, daarna de exports en **Afdrukken…**.

| Actie | Opdracht |
| --- | --- |
| De selectie kopiëren, of de hele weergegeven pagina als opgemaakte tekst | `preview.copy` |
| De weergegeven pagina kopiëren als HTML-opmaak | `preview.copyHtml` |
| De hele weergegeven tekst kopiëren | `preview.copyAll` |
| Het codeblok of de link kopiëren waarin de selectie begint | `preview.copyCode` / `preview.copyLink` |
| De afbeelding of het diagram waarin de selectie staat op volle grootte tonen | `preview.enlarge` |
| De cursor van de editor naar de bron van de selectie verplaatsen | `preview.goToSource` |

### Voorbeeld ernaast of in een tabblad

Het voorbeeld kan ook in een eigen tabblad staan:

| Actie | Opdracht |
| --- | --- |
| Een voorbeeldtabblad openen in de volgende editorgroep | `view.markdownPreviewToSide` |
| Een voorbeeldtabblad openen in deze editorgroep | `view.markdownPreviewTab` |
| Het voorbeeldtabblad aan zijn bestand vergrendelen, of het weer laten volgen | `view.toggleMarkdownPreviewLock` |

Een voorbeeldtabblad volgt het actieve Markdown-bestand (de kop toont *Volgend*)
tot je het vergrendelt aan het bestand dat het toont (*Vergrendeld*). *Markdown: Voorbeeld
ernaast openen* staat ook in het menu **Beeld**.

### Externe afbeeldingen

**Externe afbeeldingen laden in het voorbeeld** in Instellingen → Markdown bepaalt wat er
gebeurt met afbeeldingen van het web:

- **Altijd** laadt ze.
- **Per document vragen** (de standaard) haalt niets op wanneer een document
  opent; een balk bovenaan het voorbeeld zegt dat het document externe afbeeldingen heeft
  en biedt **Laden** aan. Een README uit een repository die je net hebt gekloond, kan
  geen trackingafbeelding ophalen op het moment dat je het voorbeeld bekijkt.
- **Nooit** toont hun alternatieve tekst en haalt niets op.

*Markdown: Laden van externe afbeeldingen instellen…* kiest een van de drie, en *Beeld: Externe
afbeeldingen in Markdown-voorbeeld in-/uitschakelen* wisselt tussen Altijd en Nooit.

## De opmaakbalk

Selecteer tekst in een Markdown-bestand en er verschijnt een kleine opmaakbalk boven de
selectie met vet, cursief, doorhalen, inline code, link, lijsten met opsommingstekens,
genummerde lijsten en takenlijsten, citaatblok, tabel invoegen, en een kiezer voor het kopniveau.
De balk toont het huidige kopniveau en welke stijlen actief zijn, en de
tooltips noemen de sneltoets van elke opdracht als het sneltoetsenschema er een heeft. Dezelfde
acties zijn opdrachten met de toetscombinaties van Emacs `markdown-mode`:

![Een Markdown-bestand met drie geselecteerde woorden en de opmaakbalk erboven: vet, cursief, doorhalen, code, link, lijsten met opsommingstekens, genummerde lijsten en takenlijsten, citaatblok, tabel, en een kiezer voor het kopniveau met Normaal](/screenshots/docs/markdown-format-bar.png "Selecteer tekst en de opmaakbalk verschijnt erboven.")

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Vet / cursief / doorhalen / code | `markdown.bold` … | `C-c C-s b` / `i` / `s` / `c` |
| Lijst met opsommingstekens | `markdown.bulletList` | `C-c C-s u` |
| Link invoegen | `markdown.link` | `C-c C-a l` |
| Kop verhogen / verlagen | `markdown.headingPromote` / `Demote` | `C-c C-h p` / `d` |
| Link onder de cursor openen | `markdown.openLink` | `C-c C-o` |
| Tabel opnieuw opmaken | `markdown.reflowTable` | `C-c C-s t` |

Zonder selectie zetten vet en cursief het woord onder de cursor aan of uit. Lijsten en
citaten gaan bij Enter automatisch verder. Ctrl/Cmd-klik opent een link.
De opmaakbalk kun je uitschakelen in **Instellingen → Markdown → Bewerken** (of met
`markdown.toggleFormatBar`).

Je kunt ook een **inhoudsopgave** (`markdown.toc`) en een **takenlijst**
(`markdown.taskList`, `C-c C-s k`) invoegen.

## Bewerken

### Bewerkingsopdrachten

Deze staan in het palet en in het submenu **Markdown** van het rechtsklikmenu van de
editor. Markdown-opdrachten laten de cursor staan waar hij stond in plaats van
te selecteren wat ze hebben gewijzigd, en met meerdere cursors vallen die samen tot één en
melden ze dat.

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Een genummerde lijst aan/uit | `markdown.orderedList` | (palet) |
| Een citaatblok aan/uit | `markdown.blockquote` | (palet) |
| De regels in een omheind codeblok zetten, of er een weghalen | `markdown.codeFence` | (palet) |
| De taakitems aan- of uitvinken | `markdown.toggleTaskDone` | (palet) |
| Een genummerde lijst opnieuw op volgorde nummeren | `markdown.renumberList` | (palet) |
| Een voetnootverwijzing en de definitie ervan invoegen | `markdown.insertFootnote` | (palet) |
| De datum van vandaag invoegen (JJJJ-MM-DD) | `markdown.insertDate` | (palet) |
| Een horizontale lijn invoegen | `markdown.insertHorizontalRule` | (palet) |
| Een afbeelding kiezen, naar de map met assets kopiëren en ernaar linken | `markdown.insertImage` | (palet) |
| HTML of spreadsheetcellen plakken als Markdown | `markdown.pasteAsMarkdown` | (palet) |

Een kopopdracht op een lijst- of citaatregel zet de kop achter de markering,
en een H1 verhogen laat hem een H1.

### Lijsten, citaten en typen

- **Tab** / **Shift-Tab** springen een lijstitem samen met de
  onderliggende items in en uit.
- **Enter** zet een lijst of citaat voort; op een leeg genest item gaat het één
  niveau terug, en op de lege laatste rij van een tabel verlaat het de tabel.
- Een genummerde lijst wordt opnieuw genummerd na Enter, een verplaatste regel, of het verwijderen of
  knippen en plakken van hele items.
- `*` en `_` worden in paren getypt, zoals backticks, en `*`, `_` of `~` typen over een
  selectie omringt die.
- Met **Slimme typografie** aan (Instellingen → Markdown, standaard uit) worden rechte
  aanhalingstekens, dubbele streepjes en drie puntjes krullende aanhalingstekens, gedachtestreepjes en een
  beletselteken terwijl je lopende tekst typt.
- Lijsten en citaatblokken vouwen samen zoals andere blokken.

De bron zelf krijgt ook stijl: setext-koppen, aangevinkte en open taakvakjes,
doorgehaalde tekst, citaten, lijstmarkeringen, tabelstrepen, kale URL's, front matter en
inline HTML krijgen elk een eigen kleur, en omheinde code krijgt kleuring volgens haar
taal. Shell-blokken kun je markeren als `sh`, `bash`, `zsh`, `shell` of
`shellscript`.

### Afbeeldingen en plakken

Plak een afbeelding van het klembord, of zet afbeeldingsbestanden neer op een opgeslagen Markdown-buffer,
en het bestand wordt in de map met assets van het document geschreven, met de
link `![](…)` ingevoegd. De map (standaard `assets`, relatief aan het
document) en de bestandsnaam (`pasted-image`) stel je in via **Instellingen → Markdown →
Bewerken**, dat ook bij elke keer plakken om de alternatieve tekst kan vragen. Zonder dat is de
alternatieve tekst de naam van het bestand. Een afbeelding die je neerzet vanuit de eigen map
van het document, wordt gelinkt waar ze staat in plaats van gekopieerd.

Wanneer een document wordt opgeslagen, wordt een afbeelding die tijdens deze sessie is geplakt of neergezet en die het
document niet meer noemt, naar de prullenbak verplaatst (*Ongebruikte geplakte afbeeldingen bij
opslaan naar de prullenbak verplaatsen*, standaard aan).

Gewoon plakken zet gekopieerde HTML met een tabel, link, lijst of kop
om in Markdown; *Markdown: Plakken als Markdown* doet hetzelfde voor alle HTML en voor
spreadsheetcellen, ook samengevoegde cellen, geneste tabellen en definitielijsten.
Wanneer het klembord zowel een afbeelding als tekst bevat, voegt plakken de tekst in.
Een weblink naar een document slepen voegt een link in.

### Woordentelling en typemachinemodus

Voor Markdown- en platte-tekstbestanden toont de statusbalk het **aantal woorden** en een
geschatte **leestijd** (bij 200 woorden per minuut), of die van de selectie wanneer
er een is. Schakel het uit met *Woordenteller in de statusbalk tonen* in
**Instellingen → Editor → Weergave** (of met `view.toggleStatusBarWordCount`).

**Typemachinemodus** (`view.toggleTypewriterMode`, dezelfde instellingenpagina, standaard
uit) houdt de regel die wordt getypt in het midden van het venster.

## Tabellen

De bewerkingsacties van Markdown staan onder één submenu **Markdown** in het
rechtsklikmenu van de editor, met het submenu Tabel daarin genest.

Naast het opnieuw opmaken via de opmaakbalk bewerkt het submenu **Tabel** van het rechtsklikmenu (en het
palet) de tabel onder de cursor: een tabel **invoegen**
(`markdown.insertTable`), rijen en kolommen **toevoegen / verwijderen**
(`markdown.tableAddRow` / `tableAddColumn` / `tableDeleteRow` /
`tableDeleteColumn`), en Tab gaat van cel naar cel, waarbij Enter een rij toevoegt. De
groottekiezer van *Tabel: Invoegen…* opent bij de cursor en werkt met het toetsenbord.
Items die een tabel nodig hebben, zijn uitgeschakeld wanneer de cursor niet in een tabel staat, en een tabelopdracht
die niet kan worden toegepast, zegt waarom.

![De vraag Tabel invoegen boven een Markdown-bestand, die om een grootte in rijen x kolommen vraagt, met 3x3 ingevuld en de knoppen Annuleren en OK](/screenshots/docs/markdown-insert-table.png "Tabel: Invoegen… vraagt om de grootte en bouwt de tabel bij de cursor.")

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Een rij erboven invoegen | `markdown.tableAddRowAbove` | (palet) |
| Een kolom links invoegen | `markdown.tableAddColumnLeft` | (palet) |
| De rij omhoog / omlaag verplaatsen | `markdown.tableMoveRowUp` / `tableMoveRowDown` | (palet) |
| De kolom naar links / rechts verplaatsen | `markdown.tableMoveColumnLeft` / `tableMoveColumnRight` | (palet) |
| De rijen sorteren op de kolom van de cursor | `markdown.tableSortAscending` / `tableSortDescending` | (palet) |
| De kolom uitlijnen | `markdown.tableAlignLeft` / `tableAlignCenter` / `tableAlignRight` | (palet) |
| De hele tabel verwijderen | `markdown.tableDelete` | (palet) |

Sorteren vergelijkt getallen op hun waarde. Tabeltoetsen laten codeblokken met rust, werken in
tabellen binnen een citaatblok, en lijnen kolommen met CJK-tekst uit.

Tabellen werken samen met CSV en spreadsheets:

- Zet om **naar en van CSV** (`markdown.tableToCsv` / `markdown.tableFromCsv`,
  scheidingsteken automatisch herkend, aanhalingstekens volgens RFC 4180).
- Exporteer de tabel naar een **CSV**-, **Excel (`.xlsx`)**- of **ODF (`.ods`)**-bestand
  (`markdown.tableExportCsv` / `tableExportExcel` / `tableExportOds`).

Zie [CSV & TSV](/docs/csv) om databestanden rechtstreeks te bewerken.

## Opmaak

*Markdown: Document opmaken* (`markdown.formatDocument`) geeft het document één
consistente vorm zonder te veranderen wat erin staat: lijstmarkeringen en nummering,
stijl van nadruk en vet, ATX-koppen, stijl van lijnen, lege regels rond blokken,
uitgelijnde tabellen, en geen witruimte aan het einde van regels. Code, front matter en HTML blijven
precies zoals ze zijn geschreven, en een opgemaakt document opmaken verandert niets.
*Markdown: Selectie opmaken* (`markdown.formatSelection`) doet hetzelfde voor de
geselecteerde regels, of de regel van de cursor.

*Markdown: Kopnummers toevoegen/bijwerken* (`markdown.numberHeadings`) schrijft
sectienummers (1., 1.1., …) in de koppen of nummert ze opnieuw; één enkele bovenste
kop is de titel en blijft ongenummerd. *Markdown: Kopnummers verwijderen*
(`markdown.removeHeadingNumbers`) haalt ze weer weg.

*Markdown: Inhoudsopgave invoegen/bijwerken* (`markdown.toc`) voegt een inhoudsopgave
in bij de cursor, of maakt het bestaande blok `<!-- toc -->` opnieuw aan. De
links kun je volgen zoals alle andere. Instellingen → Markdown → Bewerken kiest de
kopniveaus die ze opsomt, of ze de documenttitel weglaat, of ze
genummerd is, en of ze bij elke keer opslaan wordt bijgewerkt.

## Aanvullen en navigatie

Aanvullen in Markdown biedt, naast woorden uit het woordenboek:

- **Relatieve paden** na `](`.
- **Koppelankers** na `#`, voor dit document of voor een ander bestand
  (`guide.md#`).
- **Verwijzingslabels** na `[text][`.
- **Wikinotities** na `[[`, en hun koppen na `[[note#`.
- **Emoji** na `:`.
- **Talen** na een openende code-omheining, en **Mermaid-trefwoorden** binnen een
  Mermaid-blok.

Links in de documentatiepopup van het aanvullen kun je volgen.

De bestandsbreadcrumb toont het pad van koppen bij de cursor, en *Project: Ga naar
Markdown-kop…* (`project.gotoMarkdownHeading`) doorzoekt de koppen van elk
Markdown-bestand in het project en springt naar degene die je kiest.

## Links, wikilinks en backlinks

### Links volgen

*Markdown: Link openen* (`markdown.openLink`, `C-c C-o`), Ctrl/Cmd-klik in de
bron, en een klik in het voorbeeld volgen:

- Web- en e-maillinks, in de browser of het e-mailprogramma.
- Relatieve bestandslinks, in Editora.
- Links met `#heading` binnen het document, links met `other.md#heading` naar een ander
  bestand, en verwijzingslinks (`[text][label]`).
- Wikilinks (zie hieronder).

De sprong wordt vastgelegd, dus *Ga naar: Terug* brengt je terug naar de link. Linkbestemmingen met
haakjes of in de vorm `<…>` worden correct gelezen.

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| De tekst en het adres van de link bewerken, of van de selectie een link maken | `markdown.editLink` | (palet) |
| De link vervangen door zijn tekst | `markdown.removeLink` | (palet) |
| Een inline link omzetten in een verwijzingslink | `markdown.linkToReference` | (palet) |
| Een verwijzingslink omzetten in een inline link | `markdown.linkToInline` | (palet) |
| Een wikilink omzetten in een Markdown-link, en terug | `markdown.convertWikiLink` | (palet) |

### Wikilinks

`[[note]]`, `[[note|label]]`, `[[note#heading]]` en `![[image.png]]` zijn links,
in het voorbeeld en in elke export. Een naam vindt:

1. Met een map erin (`[[guides/setup]]`), dat pad, relatief aan de
   map van het document of anders de hoofdmap van het project.
2. Anders het bestand met die naam naast het document, of anders het enige bestand met
   die naam in het project. Twee kandidaten maken de link dubbelzinnig, en hij
   leidt nergens heen.

Namen negeren hoofdletters, en de extensie van een Markdown-bestand is optioneel. Wikilinks kun je
volgen vanuit de bron en het voorbeeld, ze worden aangevuld na `[[`, worden herschreven
wanneer een notitie wordt hernoemd, en worden gecontroleerd door lint (`LINK003`). Schakel ze uit met
**Wikilinks** in Instellingen → Markdown (of *Beeld: Markdown-wikilinks in-/uitschakelen*).

### Backlinks

Het toolvenster **Backlinks** (`markdown.showBacklinks`, of *Toolvenster:
Backlinks*) somt elke link in de Markdown-bestanden van het project op die naar het
actieve bestand wijst, gegroepeerd per bestand.

![ideas.md geopend met daaronder het toolvenster Backlinks: 6 links naar dit bestand, gegroepeerd onder archive/old-plan.md en index.md, elk met zijn regelnummer en de linktekst](/screenshots/docs/markdown-backlinks.png "Het venster Backlinks somt elke notitie op die naar de geopende linkt.")

### Wanneer een bestand wordt hernoemd of verplaatst

Een bestand in het project hernoemen of verplaatsen biedt aan de Markdown-links bij te werken die
ernaar wijzen, en de eigen relatieve links van een verplaatst document. Inline links en verwijzingslinks,
HTML-paden in `src` / `href` en wikilinks worden allemaal herschreven. *Links bijwerken
wanneer een bestand wordt hernoemd of verplaatst* in Instellingen → Markdown kiest **Elke keer vragen**
(de standaard), **Altijd** of **Nooit**.

Editora houdt een index bij van de links van het project zolang het open is, zodat het bijwerken
niet elk bestand opnieuw hoeft te lezen. Een bestand dat niet open is, krijgt een item in Lokale geschiedenis
(*Vóór linkupdate*) voordat het wordt gewijzigd, en een bestand dat in een ander venster open is, wordt via dat
venster gewijzigd, als één stap voor ongedaan maken.

## Linting, wiskunde en bewerkingshulpen

- **Linting**: een ruim deel van de regels van markdownlint plus drie eigen regels van
  Editora verschijnen als kronkellijnen in de tekst met meldingen bij aanwijzen, **strepen op de schuifbalk en
  de minimap**, een aantal problemen in de statusbalk, en een toolvenster **Markdown Lint**.
  **Automatisch herstellen** (`markdownLint.fix`) verbetert de problemen die veilig mechanisch kunnen
  worden opgelost in één bewerking die ongedaan kan worden gemaakt, en meldt hoeveel het heeft opgelost en hoeveel een
  handmatige wijziging nodig hebben. Schakel afzonderlijke regels uit in *Instellingen → Markdown →
  Linting* of met
  `markdownLint.toggleRule`, gebruik inline commentaar `<!-- markdownlint-disable -->`,
  of een markdownlint-configuratie van het project. Standaard aan; schakel het in of uit met *Beeld: Markdown Lint
  in-/uitschakelen*.
- **LaTeX-wiskunde**: zie [LaTeX-wiskunde](#latex-math) hieronder.
- **Afbeeldingen plakken en slepen**: zie [Afbeeldingen en plakken](#images-and-pasting).
- **Slim links plakken**: plak een URL over een selectie om die te omringen als
  `[selection](url)`.
- **Tabellen bewerken**: **Tab** / **Shift-Tab** gaan van cel naar cel in een tabel met strepen, en
  **Enter** op de laatste rij voegt een rij toe, terwijl de tabel steeds opnieuw wordt opgemaakt.

![lint.md met kronkellijnen onder de opzettelijke problemen en daaronder het toolvenster Markdown Lint: lint.md 18 problemen, daarna rijen zoals Ln 1:1 MD041 Eerste regel moet een kop op het hoogste niveau zijn en Ln 6:1 MD001 Kopniveaus nemen met één toe; de statusbalk telt 18 lintproblemen](/screenshots/docs/markdown-lint.png "Lintproblemen als kronkellijnen, een aantal in de statusbalk, en het venster Markdown Lint met de regel achter elk probleem.")

### Lintregels

| Regel | Controleert | Regel | Controleert |
| --- | --- | --- | --- |
| MD001 | Kopniveaus nemen met één toe | MD031 | Omheinde code omgeven door lege regels |
| MD003 | Kopstijl | MD032 | Lijsten omgeven door lege regels ✎ |
| MD004 | Stijl van opsommingstekens ✎ | MD033 | Geen inline HTML (uit) |
| MD005 | Consistente inspringing van lijstitems | MD034 | Geen kale URL's of e-mailadressen |
| MD007 | Inspringing van geneste opsommingen | MD035 | Stijl van horizontale lijnen ✎ |
| MD009 | Spaties aan het einde van de regel ✎ | MD036 | Geen nadruk gebruikt als kop |
| MD010 | Harde tabs ✎ | MD037 | Geen spaties binnen nadrukmarkeringen ✎ |
| MD011 | Geen omgekeerde linksyntaxis ✎ | MD038 | Geen spaties binnen codefragmenten ✎ |
| MD012 | Meerdere opeenvolgende lege regels ✎ | MD039 | Geen spaties binnen linktekst ✎ |
| MD013 | Regellengte (uit) | MD040 | Omheinde code moet een taal opgeven |
| MD018 | Geen spatie na kopmarkering ✎ | MD041 | Eerste regel moet een kop op het hoogste niveau zijn |
| MD019 | Meerdere spaties na kopmarkering ✎ | MD042 | Geen lege links |
| MD022 | Koppen omgeven door lege regels | MD045 | Afbeeldingen hebben alternatieve tekst |
| MD023 | Koppen beginnen aan het begin van de regel ✎ | MD046 | Stijl van codeblokken |
| MD024 | Geen dubbele koppen (onder koppen op hetzelfde niveau) | MD047 | Bestand moet eindigen met één regeleinde ✎ |
| MD025 | Eén kop op het hoogste niveau | MD048 | Stijl van code-omheining |
| MD026 | Geen leesteken aan het einde van een kop ✎ | MD049 | Stijl van nadruk ✎ |
| MD029 | Nummering van genummerde lijsten | MD050 | Stijl van vet ✎ |
| MD030 | Spaties na lijstmarkeringen | MD051 | Linkfragmenten komen overeen met een kop |
| LINK001 | Het bestand van een relatieve link of afbeelding bestaat | MD052 | Verwijzingslinks hebben een definitie |
| LINK002 | De kop van een link bestaat in het andere bestand | MD053 | Verwijzingsdefinities worden gebruikt ✎ |
| LINK003 | Een wikilink leidt naar een notitie | MD055 | Stijl van tabelstrepen |
| | | MD056 | Aantal tabelkolommen |
| | | MD058 | Tabellen omgeven door lege regels ✎ |

✎ markeert de regels die automatisch herstellen kan verbeteren. MD013 en MD033 staan uit tot je ze
inschakelt. De `LINK`-regels zijn van Editora zelf. Een `title:` in de front matter telt als de
kop op het hoogste niveau van het document, zoals in markdownlint. Lint, en elke correctie, laten
code (omheind, ingesprongen, of genest in lijsten en citaten), HTML-blokken en -commentaar,
en YAML- of TOML-front matter precies zoals ze zijn geschreven.

Elke regel heeft een **ernst** (standaard Waarschuwing, of Fout of Hint), in te stellen ernaast
in Instellingen → Markdown → Linting of met **Markdown Lint: Ernst van regel
instellen…** (`markdownLint.setRuleSeverity`). **Lintproblemen oplossen bij opslaan** past de veilige
correcties toe telkens wanneer een Markdown-bestand wordt opgeslagen.

### Iets doen aan een probleem

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Naar het volgende / vorige probleem gaan | `markdownLint.next` / `markdownLint.previous` | (palet) |
| Het probleem bij de cursor herstellen | `markdownLint.fixAtCaret` | (palet) |
| De problemen in de geselecteerde regels herstellen | `markdownLint.fixSelection` | (palet) |
| De regel uitschakelen voor deze regel tekst (een commentaar `disable-next-line`) | `markdownLint.disableLine` | (palet) |
| De regel uitschakelen voor dit bestand (een commentaar `disable-file`) | `markdownLint.disableFile` | (palet) |
| De regel uitschakelen in de markdownlint-configuratie van het project | `markdownLint.disableProject` | (palet) |
| De regel uitschakelen in Instellingen | `markdownLint.disableRule` | (palet) |
| De markdownlint-documentatie van de regel openen | `markdownLint.ruleHelp` | (palet) |
| Elk Markdown-bestand van het project linten | `markdownLint.lintProject` | (palet) |
| Het actieve bestand opnieuw linten | `markdownLint.refresh` | (palet) |

Dezelfde acties staan in het rechtsklikmenu van de editor op een probleem en in het
toolvenster **Markdown Lint** (`tool.markdownLint`), dat het actieve tabblad volgt,
de bestandsnaam toont, een knop **Problemen oplossen** heeft, en **Kopiëren** aanbiedt in het menu van elke
rij. **Ernstigste eerst** (`markdownLint.toggleBySeverity`) zet fouten
vóór waarschuwingen en hints. De opdrachten `Markdown Lint: … Selected Issue`
(oplossen, kopiëren, uitschakelen voor de regel, het bestand of het project, Regeldocumentatie openen) werken
op de rij die daar is geselecteerd. *Project linten* toont de resultaten gegroepeerd per bestand. *Regel uitschakelen voor dit
project* biedt aan een configuratie te maken wanneer het project er geen heeft, en bewerkt configuraties in JSON,
YAML en `.markdownlint-cli2` op dezelfde manier. Wanneer de minimap zichtbaar is, gaat de
streep op de schuifbalk opzij, omdat de minimap dezelfde markeringen draagt.

### Projectconfiguratie

De dichtstbijzijnde `.markdownlint.jsonc`, `.markdownlint.json`, `.markdownlint.yaml`,
`.markdownlint.yml`, `.markdownlint-cli2.jsonc` of `.markdownlint-cli2.yaml`,
gezocht tot aan de hoofdmap van het project of van Git, wordt gelezen zoals markdownlint die leest:
commentaar, YAML, aliassen en tags van regels, `extends`, en de opties van de regels
die Editora implementeert. Een regel die het project inschakelt, wint van de globale "uit",
en de kaart Linting in Instellingen zegt wanneer een projectconfiguratie de regellijst
wijzigt. Geopende bestanden worden opnieuw gelint wanneer een configuratiebestand verandert; buiten een project wordt de
wijziging opgemerkt wanneer het venster weer de focus krijgt.

Inline commentaar `markdownlint-disable`, `enable`, `disable-line`,
`disable-next-line`, `disable-file`, `enable-file`, `capture`, `restore` en
`configure-file` wordt gevolgd, waarbij een regel wordt genoemd met zijn code of zijn alias.

### LaTeX-wiskunde

Inline `$…$` en weergave-wiskunde `$$…$$` worden in het voorbeeld (en in elke export) weergegeven
via JLaTeXMath, met de regels voor scheidingstekens van GitHub, zodat dollarbedragen in lopende tekst en
shellvariabelen zoals `$HOME/bin:$PATH` met rust worden gelaten. Blokken ```` ```math ````
en scheidingstekens `\(…\)` / `\[…\]` werken ook, een weergaveblok mag
meerdere regels beslaan, en wiskunde in code wordt nooit voor een formule aangezien. Formules worden
getekend voor het eigen lichte of donkere thema van het voorbeeld. **Standaard aan**; schakel het in of uit in
**Instellingen → Markdown → Voorbeeld & PDF** (*LaTeX-wiskunde weergeven*) of met *Beeld:
Wiskundeweergave in-/uitschakelen* (`view.toggleMath`).

## Mermaid-diagrammen

Mermaid wordt inline weergegeven. Een omheind blok ` ```mermaid ` in Markdown wordt een
diagram in het voorbeeld, en losse `.mmd`-bestanden krijgen hetzelfde voorbeeld met 3 modi.
Binnen een Mermaid-blok biedt aanvullen Mermaid-trefwoorden aan, en diagrammen worden
getekend voor het eigen lichte of donkere thema van het voorbeeld.

![Een Mermaid-stroomdiagram in de modus Gesplitst: links de bron en rechts het weergegeven stroomdiagram, met een beslissingsknoop die zich vertakt in ja en nee](/screenshots/features/mermaid.png "Een Mermaid-stroomdiagram weergegeven in het voorbeeld.")

Mermaid staat **standaard aan** en schakelt zichzelf in bij detectie, dus het blijft inactief tot
de opdracht `mmdc` (mermaid-cli) wordt gevonden. Installeer die met
`npm i -g @mermaid-js/mermaid-cli` (dat Node.js nodig heeft) of met de knop
**Installeren…** in de app, in **Instellingen → Mermaid** (`install.mermaidSupport`). Dezelfde
pagina bevat de schakelaar en de twee toolpaden: een leeg pad voor `mmdc` zoekt
`mmdc` op je `PATH`, en een leeg pad voor `maid` (de optionele linter) voert hem uit
als `npx -y @probelabs/maid`. Installeer maid met `npm i -g @probelabs/maid`.
Met die standaard vindt Editora maid aan de hand van zijn bestanden en voert het nooit `npx` uit om het te vragen,
omdat `npx` een ontbrekend pakket zou downloaden. Het zoekt naar een globale installatie
(naast de Node.js die in Instellingen is ingesteld, `node` op je `PATH`, of je npm-prefix),
een `maid` op je `PATH` die dat pakket is, en de eigen cache van `npx`.
Een eigen pad voor `maid` wordt uitgevoerd om het te controleren. Onder elk pad zegt een regel **Gedetecteerd**
of de tool er is, bijvoorbeeld
*mmdc: gevonden (/usr/local/bin/mmdc)* of
*maid: gevonden (0.0.29 · /usr/local/lib/node_modules/@probelabs/maid)*. Zonder
maid worden Mermaid-bestanden niet gelint; diagrammen worden nog steeds weergegeven. Editora houdt dat
antwoord vast tot een pad verandert, dus druk na het installeren van een tool in een terminal op
**Opnieuw controleren**.

`mmdc` stuurt een headless Chrome aan. Als het weergeven mislukt met *"Could not find
Chrome"*, installeer die dan één keer met
`npx puppeteer browsers install chrome-headless-shell`; het installatieprogramma in de app
doet dat voor je.

Het weergeven gebruikt `mmdc` en wordt per diagram in de cache bewaard; `.mmd`-bestanden krijgen live linting
die fouten onderstreept met precieze meldingen over regel en kolom. Exporteer een diagram
naar SVG, PNG of PDF met `mermaid.export`.

## Live voorbeeld van HTML

Het live voorbeeld van HTML-bestanden, dat een pagina in je browser opent en die opnieuw laadt
terwijl je bewerkt, wordt beschreven op de pagina [HTML](/docs/html-live-preview).

## Exporteren en afdrukken

Exporteer code naar een PDF met syntaxiskleuring, of het voorbeeld van Markdown / Mermaid naar een
rijk opgemaakte PDF met koppen, lijsten, tabellen, codeblokken en afbeeldingen als
native vectortekst. In het palet zijn dat *Bestand: Exporteren naar PDF…* voor de
brontekst en *Bestand: Voorbeeld exporteren naar PDF…* voor het opgemaakte document, met
*Bestand: Afdrukken…* en *Bestand: Weergegeven voorbeeld afdrukken…* ernaast. Je kunt ook
het voorbeeld van een Markdown-bestand exporteren naar een **losstaand `.html`-bestand** met *Bestand:
Voorbeeld exporteren naar HTML…*, dat het resultaat in een nieuw tabblad opent, of naar **MS Word
(`.docx`)** en **OpenDocument-tekst (`.odt`)** met *Bestand: Voorbeeld exporteren naar
Word (.docx)…* en *Bestand: Voorbeeld exporteren naar OpenDocument (.odt)…*. Ze staan allemaal
in het menu **Bestand ▸ Exporteren**. Koppen, stijlen, lijsten, tabellen, code, wiskunde,
Mermaid-diagrammen en afbeeldingen komen allemaal mee. Of druk een van beide af, met eerst een
voorbeeld per pagina (wat je in het voorbeeld ziet, wordt afgedrukt). PDF's en afdrukken
hebben altijd een licht thema, en alle uitvoer wordt buiten de UI-thread gemaakt.

De titel van het document, in de HTML-pagina en de Word- en OpenDocument-bestanden, is
de `title:` uit de front matter, anders de eerste kop, anders de bestandsnaam. Alerts
zijn gekleurd en hebben een titel, en definitielijsten springen in, in PDF, Word en
OpenDocument op dezelfde manier, en een wikilink wordt als link geschreven.

**De geëxporteerde HTML-pagina** staat op zichzelf: ze bevat haar stylesheet, sluit
de lokale afbeeldingen van het document in (*Lokale afbeeldingen insluiten in geëxporteerde HTML*; afbeeldingen van
het web blijven links), geeft codeblokken kleuring (*Code markeren in geëxporteerde HTML*),
tekent wiskunde als afbeeldingen en Mermaid-diagrammen wanneer de Mermaid CLI beschikbaar is, en
geeft elke kop een anker. Ze volgt de voorkeur van de lezer voor licht of donker,
de codekleuring inbegrepen, en verbiedt scripts. Beide instellingen staan in
**Instellingen → Markdown → HTML-export** en staan standaard aan.

**Word-documenten** krijgen echte kopstijlen, genummerde lijsten en lijsten met opsommingstekens, tabeluitlijning,
inline afbeeldingen, werkende links met `#heading` en een documenttitel.
**OpenDocument**-bestanden krijgen ook tabeluitlijning. In beide wordt een zacht regeleinde
als spatie geschreven, zodat alinea's opnieuw worden afgebroken.

Een Markdown-PDF of -afdruk bevat:

- **Tabellen** met vet, code en links behouden binnen cellen, hun kolomuitlijning,
  kolommen op maat van hun inhoud, en de koprij herhaald op
  elke pagina.
- **Takenlijsten** met hun selectievakjes, en `~~strikethrough~~` doorgehaald.
- **Markering**, **superscript** en **subscript**, en **emoji**, getekend met een
  meegeleverd monochroom emoji-lettertype (Noto Emoji).
- **Omheinde code** in een monospace-lettertype, gekleurd volgens de taal, met
  elke regel afgedrukt, hoe lang het blok ook is.
- **Afbeeldingen**, ook badges binnen een regel tekst, plus wiskunde en Mermaid-diagrammen
  op de grootte van de omringende tekst in plaats van opgeblazen tot een pagina.
  Een afbeelding die niet kan worden geladen, drukt haar alternatieve tekst af.
- In de PDF: **klikbare links** (web, e-mail, en links met `#heading` binnen het
  document), **bladwijzers** opgebouwd uit de koppen, en een titel, maker en
  datum. Op papier toont een link zijn adres.

Opdrachten: `editor.exportPdf`, `preview.exportPdf`, `preview.exportHtml`,
`preview.exportDocx`, `preview.exportOdt`, `editor.print`, `preview.print`. Regelnummers,
syntaxiskleuring, de paginavoettekst, en het paginaformaat, de
afdrukstand en de marges van de PDF staan in **Instellingen → Editor → Exporteren en afdrukken**. Het
afdrukvoorbeeld, het dialoogvenster Opslaan en waarop elke instelling van toepassing is, worden beschreven in
[Afdrukken en PDF-export](/docs/print-pdf).

### Lange documenten

Afgedrukte Markdown vult elke pagina. Een lijst, citaat, codeblok, tabel of alinea die lang is,
begint op de huidige pagina en gaat door op de volgende in plaats van
naar een nieuwe pagina te springen, en een kop blijft bij de tekst die erop volgt.
Lange inline code wordt afgebroken in plaats van van de pagina af te lopen. Een tabel wordt gesplitst tussen
rijen en herhaalt haar koprij.

De tekst blijft vector in plaats van als afbeelding in stukken te worden gesneden, dus hij is scherp op
papier. Lange reeksen worden bij witruimte afgebroken en geen woord wordt gebroken.

Een document dat grotendeels uit één heel lange lijst bestaat, wordt dus afgedrukt op zoveel pagina's
als de tekst nodig heeft, op volle grootte. Niets wordt verkleind om te passen, behalve een enkel blok,
zoals een te grote afbeelding, dat niet kan worden gesplitst.

## Instellingen

**Instellingen → Markdown** heeft vier kaarten. Elke instelling is ook een paletopdracht.

| Instelling | Standaard | Opdracht |
| --- | --- | --- |
| **Bewerken** | | |
| Opmaakbalk tonen bij tekstselectie | Aan | `markdown.toggleFormatBar` |
| Map voor geplakte afbeeldingen | assets | `markdown.setAssetsFolder` |
| Bestandsnaam voor geplakte afbeeldingen | pasted-image | `markdown.setImageName` |
| Om alternatieve tekst vragen wanneer een afbeelding wordt geplakt | Uit | `view.toggleMarkdownImageAltPrompt` |
| Ongebruikte geplakte afbeeldingen bij opslaan naar de prullenbak verplaatsen | Aan | `view.toggleMarkdownTrashUnusedImages` |
| Niveaus van inhoudsopgave | 1–6 | *Markdown: Bovenste niveau van inhoudsopgave instellen…* / *Diepste niveau van inhoudsopgave instellen…* |
| De documenttitel weglaten uit de inhoudsopgave | Uit | `view.toggleMarkdownTocSkipTitle` |
| De inhoudsopgave nummeren | Uit | `view.toggleMarkdownTocOrdered` |
| De inhoudsopgave bijwerken bij opslaan | Uit | `view.toggleMarkdownTocOnSave` |
| Slimme typografie | Uit | `view.toggleMarkdownSmartTypography` |
| Wikilinks | Aan | `view.toggleMarkdownWikiLinks` |
| Links bijwerken wanneer een bestand wordt hernoemd of verplaatst | Elke keer vragen | `markdown.setUpdateLinksOnRename` |
| **Voorbeeld & PDF** | | |
| Markdown-bestanden openen in | Editor | `markdown.setDefaultViewMode` |
| Lettergrootte van voorbeeld (pixels; 0 is de ingebouwde grootte) | 0 | `markdown.setPreviewFontSize` |
| Tekstbreedte van voorbeeld (pixels; 0 is de ingebouwde breedte) | 0 | `markdown.setPreviewWidth` |
| De editor en het voorbeeld samen scrollen | Aan | `view.toggleMarkdownScrollSync` |
| Front matter verbergen in het voorbeeld | Uit | `view.toggleMarkdownFrontMatter` |
| Thema van voorbeeld (Volgt het app-thema / Licht / Donker) | Volgt het app-thema | `view.toggleMarkdownPreviewTheme` |
| Externe afbeeldingen laden in het voorbeeld | Per document vragen | `markdown.setRemoteImagePolicy` |
| LaTeX-wiskunde weergeven ($…$, $$…$$) | Aan | `view.toggleMath` |
| **HTML-export** | | |
| Lokale afbeeldingen insluiten in geëxporteerde HTML | Aan | `view.toggleHtmlExportEmbedImages` |
| Code markeren in geëxporteerde HTML | Aan | `view.toggleHtmlExportHighlightCode` |
| **Linting** | | |
| Markdown-bestanden linten | Aan | `view.toggleMarkdownLint` |
| Lintproblemen oplossen bij opslaan | Uit | `view.toggleMarkdownLintFixOnSave` |
| Elke regel: aan of uit, en de ernst ervan | Zie [Lintregels](#lint-rules) | `markdownLint.toggleRule` |

De bestandsnaam voor geplakte afbeeldingen wordt zonder extensie opgegeven en mag `{name}`
(de naam van het document), `{date}` en `{time}` gebruiken; er wordt een nummer toegevoegd als de naam
al bezet is. **Instellingen → Editor → Weergave** bevat *Woordenteller in de statusbalk
tonen* (aan) en *Typemachinemodus* (uit), die ook voor Markdown gelden.
