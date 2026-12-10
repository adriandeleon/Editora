---
title: Navigatie en zoeken
description: "Spring-kiezers, de bestandszoeker, de tabwisselaar, zoeken in een bestand, zoeken in het hele project, en AceJump."
source: 5e3acdff0514
---

Deze pagina behandelt de fuzzy kiezers en zoekopdrachten die je overal brengen
zonder de muis.

Voor het navigeren door *code* in het bijzonder (symbolen, definities, de scope
waarin je zit), zie [Codenavigatie](/docs/code-navigation).

## Opdrachtpalet

Het **opdrachtpalet** (`palette.show`) toont elke opdracht op naam. Typ een paar
letters (de vergelijking is fuzzy, zie [Hoe de vergelijking werkt](/docs/navigation#how-matching-works)),
druk op Enter, en de opdracht wordt uitgevoerd.

| Sneltoetsenschema | Toetscombinatie |
| --- | --- |
| Emacs | `M-x` |
| CUA, Sublime, VS Code | `Ctrl`/`Cmd`+`Shift`+`P` (VS Code ook `F1`) |
| IntelliJ | `Ctrl`/`Cmd`+`Shift`+`A` |

Elke rij toont de huidige sneltoets van de opdracht, en de beschrijving van de
gemarkeerde rij verschijnt onder de lijst. De **documentatietoets** opent de
documentatie van die opdracht in je browser: `C-h` in het Emacs-sneltoetsenschema, en
`F1` of `Shift+F1` in de sneltoetsenschema's die `Ctrl+H` of `F1` al voor iets anders
gebruiken. De hintregel onderaan noemt de toets die geldt.

Een opdracht wordt ook gevonden op het eerste woord van haar id wanneer haar
titel dat niet bevat, dus "markdown table" vindt de opdrachten *Tabel: …* van
Markdown. Die treffers staan onder elke treffer op een titel.

Een opdracht die op dit moment niet kan worden uitgevoerd, blijft in de lijst
staan, gedimd, met een uitleg van wat haar zou inschakelen, in plaats van te
verdwijnen.

Een schermlezer hoort de geselecteerde rij terwijl de pijltjestoetsen die
verplaatsen, met de titel en de toetsen van de opdracht, en de reden wanneer de
opdracht niet kan worden uitgevoerd. De andere kiezers kondigen hun
geselecteerde rij op dezelfde manier aan.

Het palet bereikt ook elke instelling. De meeste pagina's van Instellingen hebben
een opdracht die de instellingen van de pagina met hun waarden toont en de
instelling wijzigt die je kiest, zoals **Terminal: Een instelling wijzigen…** of
**Debuggen: Instelling wijzigen…**; zie
[Het venster Instellingen](/docs/configuration#the-settings-window).

![Het opdrachtpalet boven een Java-bestand met fold getypt: Beeld: Samenvouwen, Alles samenvouwen, Samenvouwen in-/uitschakelen en Niveau 1 tot 5 samenvouwen, elk met zijn toetscombinatie, de beschrijving van de gemarkeerde rij eronder en een hintregel die de toetsen noemt](/screenshots/docs/command-palette.png "Het palet na het typen van fold: elke overeenkomende opdracht, haar toets, en wat de gemarkeerde doet.")

## Overal zoeken

**Overal zoeken** (`search.everywhere`) is één kiezer over **opdrachten,
projectbestanden en symbolen**, zodat je de *naam* van het ding kunt typen in
plaats van eerst te beslissen in welke van de vijf kiezers van Editora, elk
achter een eigen toetscombinatie, het zich bevindt.

![Overal zoeken geopend boven een Java-bestand met de zoekterm theme, met eerst de overeenkomende projectbestanden en daarna de overeenkomende symbolen, elk met zijn pad](/screenshots/features/search-everywhere.png "Overal zoeken: bestanden en symbolen uit één zoekopdracht.")

Met een Java-taalserver actief bevatten de symbolen ook de klassen van de JDK en
van je afhankelijkheden (`List`, `Assertions`), getoond na die van het project
zelf en geopend als alleen-lezen bibliotheekbroncode.

Een voorvoegsel beperkt het tot één bron wanneer je die al weet:

| Voorvoegsel | Doorzoekt |
| --- | --- |
| (geen) | opdrachten, bestanden en symbolen samen |
| `>` | alleen opdrachten |
| `#` | alleen bestanden |
| `@` | alleen symbolen |

Dit zijn de voorvoegsels van VS Code, gekozen omdat het spiergeheugen ervoor al
bestaat.

**Ga naar: Bestand…** (`nav.gotoFile`: Ctrl+P in de sneltoetsenschema's VS Code en
Sublime, Ctrl+Shift+N in dat van IntelliJ, ⌘P en ⌘⇧O op macOS) opent het met
`#` al getypt, zodat de naam die je daarna typt een projectbestand vindt, waar
het ook staat. In een venster zonder project opent het in plaats daarvan
Bestand zoeken (`file.find`). Broncode komt eerst: build-uitvoer
(`.class`-bestanden, en bestanden in mappen zoals `target/` en `build/`) staat na
elk bronbestand dat overeenkomt.

Terwijl de eerste index van een project nog wordt opgebouwd, zegt de kiezer
**Project indexeren…** in plaats van **Niets gevonden**, en een Enter die je dan
indrukt, opent het bovenste bestand zodra de index klaar is.

Resultaten blijven **gegroepeerd per bron** in plaats van door elkaar op ruwe
score. De bronnen verschillen ordes van grootte in omvang (tienduizenden
symbolen, duizenden bestanden, een paar honderd opdrachten), dus een platte
samenvoeging zou de lijst vullen uit de grootste bron en de andere twee eruit
duwen. Elke
bron krijgt een gegarandeerd aandeel (8 rijen, 24 in totaal), de groepen
concurreren op hun *beste* resultaat in plaats van op hun massa, en de totale
limiet kort de staart van een groep in in plaats van een bron helemaal te
laten vallen.

**Een zoekopdracht met één bron heeft geen limiet.** Wanneer een voorvoegsel de
kiezer tot één bron beperkt, of wanneer de zoekopdracht leeg is (die toont
opdrachten), is er geen kleinere bron die een grote kan verdringen, dus krijg je
de hele lijst: een zoekopdracht met `>` toont evenveel opdrachten als het
opdrachtpalet.

Een **lege zoekopdracht toont elke opdracht** en raakt geen ander corpus aan,
zodat openen een lijst geeft om door te bladeren in plaats van een leeg vak. Een
los voorvoegsel is een *bereik* en geen lege zoekopdracht: het noemt wat het zal
doorzoeken en doorloopt niets.

Een selectie van één regel vult de zoekopdracht in, net als de zoekbalk en
Zoeken in bestanden.

**Bestandsresultaten** komen uit dezelfde lijst met projectbestanden als het
zoeken in de [Projectkaart](/docs/project-map#searching-the-map) en het
[filter van de projectboom](/docs/workspace#projects), bijgehouden terwijl je
werkt, en ze worden op dezelfde manier gerangschikt: eerst de naam zoals je hem
typte, dan de eigen broncode van het project, dan meegeleverde code, dan tests.
Zo vinden alle drie hetzelfde bestand als eerste. Projecten worden doorzocht tot
200.000 bestanden en 64 niveaus diep, en een pad zoals
`core/v1/types.go` verkleint een veelvoorkomende naam.

**Op kaart tonen** selecteert het gemarkeerde bestand, of het bestand van een
symbool, op de [Projectkaart](/docs/project-map), en opent zo nodig het venster
van de kaart.
De toets is `Alt-Enter` waar het sneltoetsenschema die vrijlaat, anders `Shift-Enter`
of `Alt-M`; de hintregel noemt hem.

De helft met symbolen steunt op Editora's eigen
[symboolindex van het project](/docs/code-navigation#go-to-symbol-in-project),
dus het werkt zonder geïnstalleerde taalserver.

In een [extern project](/docs/remote) waarvan de host
[opdrachten mag uitvoeren](/docs/remote#allowing-a-host-to-run-commands), somt de
host de bestanden van het project op met één opdracht, zodat bestanden worden
aangeboden zonder de map over het netwerk te doorlopen. Er zijn geen symbolen voor
een extern project: om ze te vinden zou elk bronbestand over de verbinding moeten
worden gelezen.

### Opdrachten die je nog niet kunt uitvoeren

Een opdracht waarvan de functie is uitgeschakeld, wordt **getoond, grijs, met
een uitleg die de instelling noemt die haar zou inschakelen**, op dezelfde manier
als het [opdrachtpalet](/docs/navigation#command-palette) dat doet, zodat je
leert dat de opdracht bestaat. Grijze rijen staan na alles wat je kunt
uitvoeren, en zowel de cursor als de muis slaan ze over.

De **beschrijving** van de gemarkeerde rij verschijnt onder de lijst, en de
documentatietoets (**`C-h`** in het Emacs-sneltoetsenschema) opent de documentatie
van die opdracht in je browser. Beide werken zoals in het palet. De hintregel
onderaan noemt ze, naast `C-n`/`C-p`.

### Openen

| Sneltoetsenschema | Toetscombinatie |
| --- | --- |
| Emacs | `M-S-x` |
| CUA, Sublime, VS Code, IntelliJ | `Ctrl`/`Cmd`+`Shift`+`E` |

`M-S-x` is gekozen omdat het naast `M-x` ligt.

Het kan ook **de sneltoets van het opdrachtpalet overnemen**: zet *Palet-sneltoets
opent Overal zoeken* aan onder **Instellingen → Interface → Kiezers**, of voer
`view.togglePaletteSearchEverywhere` uit. Het staat standaard uit, omdat welke
kiezer een toetscombinatie opent spiergeheugen is en een release dat niet voor
je zou moeten veranderen. Je verliest niets door over te schakelen: een lege
zoekopdracht toont elke opdracht precies zoals het palet, en typen bereikt ook
projectbestanden en symbolen. Overal zoeken houdt hoe dan ook zijn eigen
toetscombinatie.

## Hoe de vergelijking werkt

Elke kiezer geeft een score aan wat je typte in plaats van alleen te testen of het
overeenkwam, en maakt de tekens die voor de overeenkomst zorgen vet.

- **Aaneengeslotenheid, grenzen en hoofdletters.** Een teken krijgt een bonus
  wanneer het op een woordgrens valt (het begin, na een scheidingsteken, een
  camelCase-bult, een overgang van letter naar cijfer) of een reeks voortzet.
  Verspreide overeenkomsten krijgen een straf. Zo wint een exact voorvoegsel van
  een acroniem, en een acroniem van een verspreide deelreeks.
- **De beste uitlijning, niet de eerste.** De overeenkomst wordt berekend met
  dynamisch programmeren in plaats van gretig van links naar rechts, dus `mc`
  komt overeen met de twee bulten van `MainController` in plaats van met de `c`
  die het eerst komt.
- **Meerdere termen, elke volgorde.** Witruimte splitst de zoekopdracht in termen
  die allemaal moeten overeenkomen, in willekeurige volgorde, dus `toggle git`
  vindt *Git: Blame-annotaties in-/uitschakelen*.
- **Paden kennen hun basisnaam.** Het filter van de projectboom, de bestanden van
  Overal zoeken en het zoeken in de Projectkaart vergelijken met de naam van een
  bestand, en een zoekopdracht met een `/` erin vergelijkt met het relatieve pad,
  dus `core/v1/types.go` of `cmd/kube-scheduler` kan zowel een map als een
  bestand noemen.

Gegroepeerde en gestructureerde lijsten (build-acties, branches, de
Structuur-boom) gebruiken dezelfde vergelijking maar houden hun eigen volgorde,
omdat een boom die onder een filter van volgorde verandert, moeilijker te lezen
is.

## Spring-kiezers

Elk van deze opent een kiezer in het venster met een legenda van de toetsen
onderaan. Typ om te filteren; Enter opent.

| Springen naar | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Recente bestanden | `recent.jump` | `C-x C-r` | VS Code: Ctrl+R; IntelliJ: Ctrl+E |
| Symbolen / bestandsstructuur | `structure.jump` | `M-g i` | Sublime Text: Ctrl+R; VS Code: Ctrl+Shift+O; IntelliJ: Ctrl+F12 |
| Open tabbladen | `buffer.jump` | `C-x b` | — |
| Toolvensters | `tool.jump` | `M-g t` | — |
| Bladwijzers (over bestanden heen) | `bookmarks.jump` | `M-g b` | — |
| Notities (over bestanden heen) | `notes.jump` | `M-g n` | — |
| Markdown-koppen, in het hele project ([meer](/docs/markdown#completion-and-navigation)) | `project.gotoMarkdownHeading` | (palet) | — |

De kolom **Emacs-toets** is het standaard Emacs-sneltoetsenschema; **Andere
sneltoetsenschema's** geeft de toetscombinaties die de sneltoetsenschema's CUA, Sublime
Text, VS Code en IntelliJ IDEA toewijzen (— waar geen dat doet). Op macOS
gebruiken die meestal ⌘ voor Ctrl; het
[overzicht van sneltoetsen](/keybindings) toont elk sneltoetsenschema.

De kiezers delen hun opmaak en markeringen voor gewijzigde bestanden, dus een
niet-opgeslagen buffer toont dezelfde stip die je op zijn tabblad ziet. Een
kiezer zonder iets om te tonen zegt dat ("Geen bladwijzers in dit project"), en
toont "Geen treffers" wanneer wat je typte nergens mee overeenkomt.

## De bestandszoeker

`C-x C-f` opent een padzoeker in de stijl van Emacs' `find-file` met aanvulling
op voorvoegsel. Typ en druk op Tab om aan te vullen, op Enter om een map in te
gaan of een bestand te openen (of te maken). Er is een vergelijkbare mapzoeker
om een map te kiezen.

**`C-d` opent een map als project**, net als
[*Project: Map openen…*](/docs/workspace) (`project.open`), en sluit de zoeker.
De map die het opent, is:

- de gemarkeerde map, wanneer je die hebt gekozen: de naam getypt, of de
  markering erop gezet;
- de map die wordt getoond, wanneer het veld eindigt op een padscheidingsteken
  en je de markering niet hebt verplaatst (de eerste rij is dan gewoon het
  eerste item van de map, geen keuze);
- op een bestandsrij, de map waarin dat bestand staat.

De toetslegenda toont het als "C-d openen als project". Het wordt alleen
aangeboden wanneer projecten aan staan (Instellingen → Werkruimte), niet in de
kiezer van *Project: Map openen…* (waar Enter al een map kiest), en niet in het
IntelliJ-sneltoetsenschema voor macOS, waar `C-d` het debuggen start.

**Opslaan als vanaf het toetsenbord** (`file.saveAs`: `C-x C-w` in het
Emacs-sneltoetsenschema, `Ctrl+Shift+S`, of `Cmd+Shift+S` op macOS, in de andere)
gebruikt dezelfde kaart. Het begint bij het huidige pad van het bestand met de
naam geselecteerd, zodat het typen van een nieuwe naam die vervangt. De map
waarin je typt, wordt getoond, en Tab vult map- en bestandsnamen aan. Enter op
een map gaat erin en houdt de naam van het bestand, zodat een tweede Enter daar
opslaat. Anders slaat Enter op onder precies wat je typte: de eerste rij is
alleen gemarkeerd, dus `notes` typen naast `notes.txt` slaat `notes` op.
Verplaats de markering met de pijltjestoetsen naar een rij om dat bestand of die
map te kiezen. Een relatieve naam wordt naast het huidige bestand opgeslagen, en
`~` is je thuismap.

## De tabwisselaar

`C-x C-b` (`switcher.show`) opent een wisselaar in IntelliJ-stijl over de open
bestanden, in de volgorde van de tabbladen, met het huidige tabblad
voorgeselecteerd. `C-n` / `C-p` of de pijltjestoetsen gaan door de lijst, Ctrl
loslaten of op Enter drukken wisselt, en `C-g` of Esc annuleert. De
toetscombinatie is die van het Emacs-sneltoetsenschema; de andere sneltoetsenschema's
laten de opdracht zonder toets, dus voer haar uit vanuit het palet of wijs er een
toe in Instellingen → Sneltoetsenschema's.

**Buffer: Volgende** (`buffer.next`) en **Buffer: Vorige** (`buffer.previous`)
gaan naar het tabblad na of vóór het geselecteerde, en beginnen aan de uiteinden
weer aan de andere kant. Beide staan in het menu **Venster** en hebben geen toets
tot je ze er een geeft.

## Zoeken in het huidige bestand

`C-s` / `C-r` openen de balk Zoeken/Vervangen bovenaan de editor. Die zoekt
terwijl je typt (incrementeel), markeert elke overeenkomst en toont een telling
"{n} van {total}". Een herhaalde `C-s` / `C-r` gaat naar de volgende of vorige
overeenkomst, net als Enter en Shift+Enter in het zoekveld; `C-g` sluit de balk.
Schakelaars voor hoofdletters, regex en hele woorden staan op de balk, samen met
**`AB`** (hoofdletters behouden) en **`Sel`** (zoeken in selectie); een
wisknop (`✕`) maakt een veld met één klik leeg.

**Hoofdletters behouden** past de hoofdletters van elke vervanging aan de tekst
aan die ze vervangt, dus `foo` vervangen door `bar` herschrijft `FOO` als `BAR`
en `Foo` als `Bar`, in plaats van alles naar kleine letters om te zetten.
`snake_case` en `kebab-case` krijgen hoofdletters per segment. **Zoeken in
selectie** wordt automatisch gekozen wanneer je de balk opent met een selectie
van *meerdere regels*: zowel zoeken als Alles vervangen worden daartoe beperkt,
en het gebied wordt gevolgd terwijl je bewerkt; een selectie van één regel vult in
plaats daarvan de zoekopdracht in.

Vervangen begrijpt **capture groups van regex**: zoek `(\w+)_(\w+)` en vervang
door `$2-$1`. In regex-modus voegen `\n` en `\t` in de vervanging een nieuwe
regel en een tab in, en `\\` en `\$` een backslash en een dollarteken. Een
vervanging die een groep noemt die het patroon niet heeft, meldt de fout en laat
de buffer ongemoeid. In letterlijke modus (geen regex) worden `$` en `\` letterlijk
ingevoegd.
**Alt+Enter** zet in één keer een cursor op elke overeenkomst (zie
[Meerdere cursors](/docs/editing#multiple-cursors)).

Open de balk in vervangmodus met `Ctrl+H` in de sneltoetsenschema's CUA, Sublime en
VS Code of `Ctrl+R` in IntelliJ (`Option+Cmd+F` en `Cmd+R` op macOS). Het
**Emacs-sneltoetsenschema** heeft er geen toetscombinatie voor: daar voert `M-%` in
plaats daarvan [query-replace](/docs/editing#the-emacs-editing-model) uit, de
lus van vervangen met bevestiging, en het eigen vervangen van de zoekbalk staat
nog steeds op de balk en in het palet.

De schakelaars van de zoekbalk zijn ook opdrachten, dus een eigen toets kan ze
omzetten: **Zoeken: Hoofdlettergevoelig in-/uitschakelen**, **Zoeken:
Reguliere expressie in-/uitschakelen**, **Zoeken: Heel woord
in-/uitschakelen**, **Zoeken: Hoofdletters behouden in-/uitschakelen** en **Zoeken: In
selectie in-/uitschakelen**.
**Bewerken: Zoekveld wissen** (`edit.clearSearchField`) maakt het zoek- of
filterveld leeg waarin het toetsenbord staat, zoals de `✕` ervan doet.

## Zoeken in een console

De consoles Uitvoer, Uitvoeren, Externe tools en Debuggen, de testuitvoer in
Testresultaten en het Applicatielog hebben elk een zoekbalk. Druk op de
zoektoets van je sneltoetsenschema terwijl de console het toetsenbord heeft (het
Applicatielog heeft ook een knop **Zoeken**), of voer de eigen opdracht van de
console uit vanuit het palet:

| Console | Opdracht |
| --- | --- |
| Uitvoer (builds) | `buildOutput.find` |
| Uitvoeren | `run.findInOutput` |
| Externe tools | `externalTool.findInOutput` |
| Debuggen | `debug.findInConsole` |
| Testresultaten | `test.findInOutput` |
| Applicatielog | `debugLog.find` |

Geen ervan heeft een standaardtoets; geef ze er een onder Instellingen →
Sneltoetsenschema's. Elk toont zijn paneel en opent de balk. De balk zoekt terwijl je
typt, vanaf de plek waar de cursor stond toen hij openging, markeert elke
overeenkomst en toont een telling. Enter gaat naar de volgende overeenkomst en
Shift+Enter naar de vorige, waarbij aan het eind weer aan het begin wordt
begonnen, en opnieuw op de zoektoets drukken, of de opdracht opnieuw uitvoeren,
gaat ook naar de volgende overeenkomst. Escape sluit de balk en geeft het
toetsenbord terug aan de tekst. Ook in de terminal gaat het indrukken van de
zoektoets terwijl de balk open is naar de volgende overeenkomst; zie
[Zoeken in de terminal](/docs/terminal#find-in-the-terminal).

## Occur

**Bewerken: Occur…** (`edit.occur`; `M-s o` in het Emacs-sneltoetsenschema) is
**Zoeken ▸ Overeenkomende regels tonen…** in de menubalk. Het toont elke regel
in de huidige buffer die overeenkomt met een reguliere expressie in een
toetsenbordkiezer, en een regel kiezen springt ernaartoe. Het is de tegenhanger
van Zoeken in bestanden voor één buffer, en het eigen filter van de kiezer
verkleint de lijst verder terwijl je typt.

## Zoeken in bestanden

`C-S-f` opent het toolvenster **Zoeken in bestanden** en zet de cursor in het
zoekveld; wanneer het venster al open is, verplaatst het de cursor daarheen, en
nogmaals drukken vanuit het venster sluit het. Het doorzoekt het actieve project
(waarbij mappen die met een punt beginnen, binaire bestanden en bestanden boven
2 MB worden overgeslagen) plus de tekst in het geheugen van open buffers, zodat
niet-opgeslagen bewerkingen worden meegenomen. Resultaten worden per bestand
gegroepeerd; Enter of dubbelklikken springt naar een overeenkomst. Hoofdletters,
regex en hele woorden gelden hier ook. Het rechtsklikmenu van een overeenkomst
(of de Menu-toets, of Shift+F10) heeft **Openen** en **Kopiëren**, en de
kopieertoets van je sneltoetsenschema kopieert de regel van de geselecteerde
overeenkomst, of het pad van een bestandskop. Als opdrachten zijn ze
**Zoeken in bestanden: Resultaat openen** (`searchResults.openSelected`) en
**Zoeken in bestanden: Regel kopiëren** (`searchResults.copySelected`).

![Het toolvenster Zoeken in bestanden naast een Java-bestand: de zoekterm discountFor, schakelaars voor hoofdletters, regex en hele woorden, velden voor vervangen, opnemen en uitsluiten, en dan 4 overeenkomsten in 4 bestanden, gegroepeerd onder Pricing.java, Shelf.java, ShelfTest.java en README.md](/screenshots/docs/find-in-files.png "Zoeken in bestanden: overeenkomsten gegroepeerd per bestand, met een ripgrep-badge wanneer die het zoeken deed.")

Zolang **Bestanden en mappen uit .gitignore uitsluiten van zoeken** aan staat
(Instellingen → Zoeken, standaard aan), slaat Zoeken in bestanden over wat de
`.gitignore` van het project uitsluit. Het slaat ook elke map `node_modules`
over, zelfs in een project dat nog geen `.gitignore` heeft, omdat een
`node_modules` vaak tienduizenden bestanden bevat. De symboolindex, Ga naar
bestand, Overal zoeken, het TODO-venster en het filter van de projectboom slaan
die op dezelfde manier over. Om erin te zoeken, voeg je `!node_modules/` toe aan
de `.gitignore`, of noem je het in een include-glob zoals
`node_modules/react/**`. Met de instelling uit nemen de symboolindex en Ga naar
bestand eerst de eigen bestanden van het project en daarna `node_modules`, zodat
hun bestandslimiet niet op is voordat je eigen code aan de beurt komt.

Zoeken in bestanden stopt bij 5.000 overeenkomsten, en zegt dat wanneer het daar
stopt. De ingebouwde zoekfunctie en ripgrep slaan allebei bestanden boven 2 MB
over, zoals een gebouwde `dist/bundle.min.js`, zonder ze te tellen, dus de
resultaten zeggen alleen *(afgekapt)* wanneer het zoeken voortijdig stopte: bij
de limiet van overeenkomsten of bestanden, of bij een map die het niet kon lezen.

**Vervangen in bestanden** herschrijft overeenkomsten in het hele project na een
bevestiging: open buffers worden in het geheugen bewerkt (ongedaan te maken) en
gesloten bestanden worden op schijf herschreven, met behoud van hun regeleinden.
Daarna wordt de zoekopdracht opnieuw uitgevoerd om het paneel bij te werken.

Er is ook een lichte **popup Zoeken in bestanden** (`search.inFilesPopup`) als je
liever snel en vanaf het toetsenbord zoekt zonder het toolvenster te openen.

Wanneer ripgrep is geïnstalleerd, gebruikt Zoeken in bestanden het om sneller te
zoeken (**Ripgrep gebruiken wanneer beschikbaar** onder Instellingen → Zoeken,
standaard aan). In een [externe map](/docs/remote) doet de eigen ripgrep van de
host het zoeken in één opdracht wanneer de host
[opdrachten mag uitvoeren](/docs/remote#allowing-a-host-to-run-commands)
en `rg` heeft; anders wordt elk bestand over de verbinding gelezen. Of deze
machine ripgrep heeft, doet daar niet ter zake.

## Samenvouwen

De goot heeft een vouwpijltje naast elk gebied dat kan worden samengevouwen. Naast
erop klikken:

| Actie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Samenvouwen bij de cursor | `view.fold` | `C-c C-f` | Sublime Text: Ctrl+Shift+[ |
| Uitvouwen bij de cursor | `view.unfold` | `C-c C-u` | Sublime Text: Ctrl+Shift+] |
| De vouw bij de cursor omzetten | `view.toggleFold` | `C-c C-t` | — |
| Alles samenvouwen | `view.foldAll` | `C-c f` | IntelliJ: Ctrl+Shift+- |
| Alles uitvouwen | `view.unfoldAll` | `C-c u` | Sublime Text: Ctrl+K Ctrl+0; IntelliJ: Ctrl+Shift+= |
| Samenvouwen per nestingsniveau (1 tot 7) | `view.foldLevel1` … `7` | (palet) | — |
| Recursief samen- / uitvouwen | `view.foldRecursively` / `view.unfoldRecursively` | (palet) | — |
| Naar bovenliggende / volgende / vorige vouw gaan | `view.gotoParentFold` … | (palet) | — |
| De selectie samenvouwen | `view.createFoldFromSelection` | (palet) | — |
| Je handmatige vouwen verwijderen | `view.removeManualFolds` | (palet) | — |
| Alle blokcommentaren samenvouwen | `view.foldAllBlockComments` | (palet) | — |
| Alle `#region`-markeringen samen- / uitvouwen | `view.foldAllMarkerRegions` | (palet) | — |
| Alles behalve bij de cursor samen- / uitvouwen | `view.foldAllExcept` / `view.unfoldAllExcept` | (palet) | — |

![Shelf.java na Alles samenvouwen: elke methode en de javadoc-commentaren samengevouwen tot elk één regel, met een vouwpijltje in de goot naast elk gebied](/screenshots/docs/fold-all.png "Alles samenvouwen vouwt elk gebied in; met de pijltjes in de goot open je ze een voor een.")

**Niveau *n* samenvouwen** vouwt alles op die nestingsdiepte samen, zoals
`Ctrl+K Ctrl+1..7` in VS Code. **Recursief samenvouwen** vouwt het gebied bij de
cursor samen *en* alles wat erin genest is, en recursief uitvouwen toont de hele
deelboom. De drie opdrachten **Ga naar … vouw** zetten de cursor op de kop van
een vouw, en tonen die eerst als hij verborgen is. Geen van deze heeft een
standaardtoets; wijs ze toe in Instellingen → Sneltoetsenschema's.

### Eigen vouwen

**De selectie samenvouwen** maakt een vouwbereik van de regels die je hebt
gekozen, zonder syntactische basis. Anders dan een gedetecteerd gebied, dat
terwijl je typt opnieuw uit de tekst wordt berekend, wordt een handmatig bereik
door je bewerkingen heen gevolgd, en het **blijft bewaard na herstarten**, samen
met de rest van je sessie. **Handmatige vouwbereiken verwijderen** wist ze voor
het bestand, na het te vragen; de tekst zelf verandert niet.

**Alle blokcommentaren samenvouwen** en **Alle `#region`-markeringen
samenvouwen** vouwen precies die samen. De herkende families van markeringen zijn
`//#region`, `//region`, `#region`, `# region`, `#pragma region`,
`<!-- #region -->` en `--region`; Markdown en Markwhen zijn uitgesloten, omdat
`# region` daar een geldige kop is.
**Alles samenvouwen behalve bij cursor** vouwt alles samen behalve het blok
waarin je staat. Alles samenvouwen, Alles uitvouwen en de andere houden de
cursor waar hij was, of zetten hem op de vouw die hem nu verbergt.

Al deze worden **samengevoegd** met de vouwen die Editora detecteert, en met die
welke een taalserver meldt, in plaats van ze te vervangen.

Waar een [taalserver](/docs/lsp-editing#folding-and-selection) actief is, komen
de vouwgebieden van de server in plaats van uit het scannen van accolades en
inspringing, zodat importblokken en javadoc als één gebied samenvouwen.
Samengevouwen gebieden worden per bestand opgeslagen en met je sessie hersteld.

## Terug en vooruit

Spring rond en loop door je navigatiegeschiedenis met **Ga naar: Terug**
(`nav.back`) en **Ga naar: Vooruit** (`nav.forward`), zoals terug/vooruit in een
browser, maar dan voor de cursor.

| Sneltoetsenschema | Terug | Vooruit |
| --- | --- | --- |
| Emacs | `M-,` | `C-M-,` |
| CUA | `Ctrl+Alt+Left` (`Cmd+[` op macOS) | `Ctrl+Alt+Right` (`Cmd+]` op macOS) |
| Sublime | `Alt+-` (`Ctrl+-` op macOS) | `Alt+Shift+-` (`Ctrl+Shift+-` op macOS) |
| VS Code | `Ctrl+Alt+-` (`Ctrl+-` op macOS) | `Ctrl+Shift+-` |
| IntelliJ | `Ctrl+Alt+Left` (`Option+Cmd+Left` of `Cmd+[` op macOS) | `Ctrl+Alt+Right` (`Option+Cmd+Right` of `Cmd+]` op macOS) |

### Recente locaties

**Ga naar: Recente locaties…** (`nav.recentLocations`) toont het spoor van de
sessie, nieuwste eerst, waarbij elke rij **de regel waarop je stond** toont. Een
locatie zoals `Foo.java:214` zegt niets over waarom je daar was, en de tekst van
de regel meestal wel.

Het leest hetzelfde spoor dat Terug doorloopt in plaats van een tweede logboek
bij te houden, zodat de kiezer en Terug het nooit oneens kunnen zijn over waar je
bent geweest.

De kiezer geeft ook een **voorbeeld**: de gemarkeerde rij wordt in de editor
getoond terwijl de selectie beweegt, en het sluiten van de kiezer zet alles terug
zoals het was. Zonder dat herstel zou je, na met de pijltjes door een lijst te
gaan en op Escape te drukken, achterblijven waar de cursor stopte. Het voorbeeld
navigeert zonder de focus te nemen en zonder geschiedenis vast te leggen, zodat
het bladeren door een kiezer zelf niet iets wordt om terug doorheen te
navigeren, en een locatie waarvan het bestand niet open is, komt terecht in het
[voorbeeldtabblad](/docs/code-navigation#preview-tabs), zodat een lijst van
twintig locaties één tabblad kost in plaats van twintig.

## AceJump

`M-g j` geeft elk zichtbaar voorkomen van het volgende teken dat je typt een
label. Typ een label om de cursor daarheen te laten springen. **Esc** of `C-g`
annuleert. Het is de snelste manier om de cursor naar iets te verplaatsen dat je
kunt zien. **Regelmodus** (`nav.aceJumpLine`, `M-g S-l`) geeft elke zichtbare
regel een label, zodat je er direct naartoe kunt springen.

## Tussen de editor en de toolvensters

**Venster: Ander** (`window.other`) verplaatst het toetsenbord van de editor naar
het volgende open toolvenster, en zo rond weer naar de editor. **Venster:
Andere, omgekeerd** (`window.otherReverse`) gaat de andere kant op. Elk
sneltoetsenschema wijst beide toe, en beide staan in het menu **Venster**:

| Sneltoetsenschema | Ander | Andere, omgekeerd |
| --- | --- | --- |
| Emacs | `C-x o` | `C-x S-o` |
| CUA, Sublime, VS Code, IntelliJ | `Alt+Page Down` (`Option+Page Down` op macOS) | `Alt+Page Up` (`Option+Page Up` op macOS) |

## Toolvensters sluiten

`M-g` sluit een toolvenster met focus (welk dan ook) en geeft de focus terug aan
de editor. *Beeld: Huidig toolvenster sluiten* (`view.closeFocusedToolWindow`,
`C-x 0`) doet hetzelfde als gewone opdracht.
