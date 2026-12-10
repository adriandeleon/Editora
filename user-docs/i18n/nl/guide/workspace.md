---
title: Projecten, vensters en bestanden
description: "Projecten en meerdere vensters, de projectboom, tabbladen, opslaan en terugzetten, bestandscoderingen en het opmerken van externe wijzigingen."
source: d74d636e5b0a
---

**Op deze pagina:** [Projecten](#projects) · [Projectkaart](#project-map) ·
[Een project starten vanuit een sjabloon](#starting-a-project-from-a-template) ·
[Instellingen die een project kan committen](#settings-a-project-can-commit) ·
[Meerdere vensters](#multiple-windows) · [Tabbladen](#tabs) ·
[Opslaan en terugzetten](#saving-and-reverting) ·
[Bestandscoderingen](#file-encodings) ·
[Externe wijzigingen opmerken](#external-change-detection). Editorgroepen,
toolvensters en focusmodi staan op [Indeling, vensters en focusmodi](/docs/workspace-layout);
[Lokale geschiedenis](/docs/local-history) en [Vertrouwde mappen](/docs/trusted-folders)
hebben een eigen pagina.

## Projecten

Een project is een werkruimte met één map in VS Code-stijl: een hoofdmap plus zijn
**eigen opgeslagen sessie** (geopende bestanden met cursors en vastzettingen, het
actieve tabblad, vouwen, de indeling van de editorgroepen en de indeling van de
toolvensters). Projecten staan **standaard aan**; Instellingen → Werkruimte zet ze uit.

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Een map als project openen | `project.open` | `C-x C-p` |
| Van project wisselen | `project.switch` | `C-x p` |
| Nieuw project uit een sjabloon | `project.newFromTemplate` | (palet) |
| De instellingen van dit project bewerken | `project.editSettings` | (palet) |

Vanuit de [bestandszoeker](/docs/navigation#the-file-finder) (`C-x C-f`) opent `C-d`
de gemarkeerde map ook als project.

Het toolvenster **Project** toont de mappenboom met toetsenbordnavigatie, een filter
dat het hele project op bestandsnaam doorzoekt, pictogrammen per bestandstype, en
acties via de rechtermuisknop: nieuw bestand, **nieuwe map**, nieuw uit sjabloon,
hernoemen, tonen, **Op kaart tonen**, terminal openen, Lokale geschiedenis tonen, en
Git stagen/terugdraaien. Het menu van een map heeft ook **Zoeken in map…** en Git ▸
**Git-geschiedenis tonen**. Typen in het filter markeert het eerste resultaat, zodat
Enter het opent en Down vanaf daar verdergaat. De **hoofdmap van het project heeft ook
een eigen menu** (zonder hernoemen, zodat je niet het hele project kunt verplaatsen).

Het filter doorzoekt elk bestand in het project, hoe diep ook, en toont nooit
`.git`. Een pad zoals `core/v1/types.go` verfijnt een veelvoorkomende naam. Overal
zoeken, de zoekfunctie van de Projectkaart en het filter van de boom delen één lijst
van de bestanden van het project, die bijgewerkt blijft terwijl je werkt, en ordenen
resultaten op dezelfde manier: de naam zoals je hem typte eerst, dan de eigen broncode
van het project, dan gevendorde code, dan tests. Zo vinden ze alle drie hetzelfde
bestand als eerste.
Vanaf het toetsenbord hernoemt **F2** het geselecteerde bestand en verwijdert
**Delete** het, en de **Menutoets** of **Shift+F10** opent het contextmenu van de
geselecteerde rij (ook in de toolvensters Bladwijzers, Notities, TODO, Git-log en
Structuur). Een bestand of map hernoemen of verplaatsen behoudt de bladwijzers,
persoonlijke notities, breakpoints, vouwstatus en andere instellingen per bestand.
Bladwijzers en notities gelden per project. Een project sluiten brengt je terug naar
de globale sessie zonder project.

Een map op een andere computer kan ook een project zijn: als je er via SFTP verbinding
mee maakt, opent ze als project in een eigen venster. Zie
[Externe mappen als projecten](/docs/remote#remote-folders-as-projects).

**Delete** verplaatst bestanden naar de prullenbak van het systeem op Linux en macOS,
en de bevestiging zegt wat er gaat gebeuren. Windows verwijdert definitief, net als
bij elk bestand dat de prullenbak niet kan opnemen; een definitieve verwijdering vraagt
het met **Annuleren** als standaardknop.

Selecteer meerdere bestanden en mappen in de boom met Ctrl/Cmd- en Shift-klik, en
sleep ze naar een map om ze te verplaatsen, waarbij geopende tabbladen het nieuwe pad
volgen; een naamconflict wordt overgeslagen in plaats van overschreven, en een map kan
niet naar haar eigen submappen worden verplaatst. Eén bestand slepen verplaatst het
meteen; een **map** of **meerdere items** slepen vraagt eerst. **Verplaatsing ongedaan
maken** in het rechtermuisknopmenu van de boom zet de laatste sleepverplaatsing terug.
**Delete** werkt in één keer op de hele selectie: niet-opgeslagen bestanden krijgen
één beslissing Opslaan/Verwerpen/Annuleren voordat de reeks begint, en Editora legt
een kopie in de Lokale geschiedenis vast van elk tekstbestand (tot 5 MB) voordat er
iets wordt verwijderd.

Bestanden die in een editortabblad open zijn, hebben een accentmarkering in de boom;
het actieve bestand heeft een sterkere markering. Het menu van een bestand of map kan
ook direct een bladwijzer of Persoonlijke notitie op de eerste regel toevoegen, met
compacte indicatoren die beide annotaties tonen.

Zonder geopend project wordt het toolvenster Project een verkenner **Huidige map** met
de bovenliggende map van het actieve bestand als basis, en volgt het het gefocuste
tabblad terwijl je van bestand wisselt. Het venster [Projectkaart](/docs/project-map)
volgt het niet: dat blijft op de map waarop het werd geopend.

### Projectkaart

De **Projectkaart** toont het project op een ruimtelijk canvas in een eigen venster:
kolommen van mappen in Miller-stijl, de structuur van een bestand, en alleen-lezen
codekaarten die Ga naar definitie, Gebruiken zoeken en de andere codevragen naast de
kaart beantwoorden. Open haar met **Kaart** naast het zoekveld van het toolvenster
Project, `Alt+Shift+1` (`⇧⌘1` op macOS, `C-c o m` in Emacs), of
`project.toggleMapView`. Zie [Projectkaart](/docs/project-map) voor de hele
handleiding.

### Een project starten vanuit een sjabloon

**Nieuw project uit sjabloon** (`project.newFromTemplate`) maakt een nieuwe map vanuit
een sjabloon met meerdere bestanden en opent die als project in een eigen venster; zie
[Een project starten](/docs/snippets-templates#starting-a-project).

### Instellingen die een project kan committen

Een project kan een bestand `.editora/settings.json` meedragen met waarden die je
eigen waarden overschrijven voor iedereen die dat project opent, zodat ze met de
repository meereizen:

- hoe de bestanden ervan worden bewerkt: inspringstijl, tabgrootte, linialen (ook per
  taal), regelafbreking voor code en voor proza, witruimte aan het eind weghalen en
  bestanden bij het opslaan met een nieuwe regel laten eindigen, en de taal van de
  spellingcontrole;
- de opdracht die elk build-tool uitvoert, en het programma van de Java-, Python- en
  JavaScript-debuggers;
- **welke taalserver voor een taal moet draaien, en of hij moet draaien**, en de
  opties van de Bash-server, zoals de argumenten van ShellCheck en de stijl van shfmt
  (zie [Opties van de Bash-server](/docs/shell#bash-server-options)).

De ene repository kan dan inspringen met twee spaties en een taalserver met JDK 17
gebruiken, terwijl een andere tabs en een met JDK 25 gebruikt, en niemand hoeft een
globale voorkeur om te zetten als hij tussen ze wisselt.

De waarden gelden pas zodra de map wordt vertrouwd: voer *Project: Instellingen van
dit project vertrouwen* (`lsp.trustProjectSettings`) uit, of gebruik **Map
vertrouwen…** in Instellingen. De regels van `.editorconfig` van een bestand gaan nog
steeds vóór de waarden van het project.

In een projectvenster heeft Instellingen bovenaan een schakelaar **Instellingen bewerken voor Alle projecten | Dit project: naam**.
Kies **Dit project** (de titel van het venster noemt dan ook het project) om de
waarden van het project te wijzigen in dezelfde rijen die je voor
je eigen waarden gebruikt; de wijziging wordt naar `.editora/settings.json` geschreven. In **Alle projecten** zegt een rij
die het project instelt "Overschreven door dit project", en in **Dit project** zegt ze
"Ingesteld voor dit project" en biedt ze **Mijn instelling gebruiken** aan.

**Project: Projectinstellingen bewerken…** (`project.editSettings`) maakt het bestand
met een voorbeeld en opent het. Weergave, sneltoetsenschema en lettertypen blijven
persoonlijk, omdat het uitchecken van een repository niet de editor van iemand anders
moet omgooien. De hele lijst, de sleutels van het bestand en de vertrouwensregels staan
in [Configuratie](/docs/configuration#inside-a-project). Uitvoerconfiguraties hebben
hun eigen gedeelde bestand, beschreven in [Uitvoeren en debuggen](/docs/run-debug).

## Meerdere vensters

Als projecten zijn ingeschakeld, **opent elk project in een eigen venster**, met eigen
tabbladen, toolvensters en sessie. De projectkiezer van het venster werkt als
vensterwisselaar: een project kiezen focust of opent dat venster. De set geopende
vensters wordt onthouden en bij de volgende start hersteld. Met projecten
uitgeschakeld blijft Editora één venster.

Alles in een venster werkt op het project van dat venster, welk venster je ook het
laatst gebruikte: Git, *Project: Projectinstellingen bewerken…*, uitvoerconfiguraties
exporteren en importeren, waar een nieuw bestand wordt aangeboden en waar de
bestandszoeker begint, de `${projectName}` van een sjabloon, fragmentvariabelen zoals
`$WORKSPACE_FOLDER`, de werkmap van de AI-agent, en het vinden van de bestanden van een
stacktrace. Een recent bestand dat bij een ander geopend project hoort, opent in het
venster van dat project.

Editora opnieuw starten terwijl het draait, geeft de start door aan de draaiende
editor in plaats van een tweede proces te starten. Start met `--new-instance` als je
een aparte wilt; zie de [opdrachtregel](/docs/cli).

## Tabbladen

Tabbladen kun je slepen om ze te herordenen, en ze kunnen worden **vastgezet**. De
tabbladenstrook, de wisselaar en de kiezer van geopende bestanden tonen allemaal
dezelfde markering voor niet-opgeslagen bestanden. Sluit het laatste tabblad en de
editor blijft leeg (er wordt geen nieuwe naamloze buffer gemaakt). Twee geopende
bestanden met dezelfde naam tonen hun map in het tabblad
(`pom.xml · core`, `pom.xml · web`); het achtervoegsel verschijnt als het tweede opent
en verdwijnt als het sluit.

Afbeeldings-, PDF- en hextabbladen zijn tabbladen als alle andere: hun
rechtermuisknopmenu heeft Sluiten, Andere tabbladen sluiten, Alle tabbladen sluiten,
Ongewijzigde tabbladen sluiten, Tabbladen links sluiten en Tabbladen rechts sluiten,
Op kaart tonen, Tonen in bestandsbeheer, Terminal hier openen, Pad kopiëren en
Tabblad vastzetten, en een vastzetting blijft na een herstart behouden. Een diff, een
review van een pull request, een Markdown-voorbeeld, een terminal die naar de editor is
verplaatst, Welkom en Doctor hebben de rijen voor sluiten ook, na hun eigen rijen. De
tooltip van een tabblad is het volledige pad van het bestand en, daaronder, de
Git-status ervan ("Git: gewijzigd", "Git: niet bijgehouden"), en afbeeldings-, PDF- en
hextabbladen krijgen een tint volgens die status, zoals editortabbladen.

Een bestand waar je alleen *even naar kijkt*, bijvoorbeeld terwijl je met de
pijltoetsen door een kiezer gaat of een definitie volgt, komt terecht in één
herbruikbaar **voorbeeldtabblad**, cursief weergegeven, zodat bladeren één tabblad kost
in plaats van één per blik. Het bewerken, of het expliciet openen, maakt het blijvend.
Zie [voorbeeldtabbladen](/docs/code-navigation#preview-tabs).

Per ongeluk een tabblad gesloten? **Buffer: Gesloten tabblad heropenen** (`buffer.reopenClosed`)
brengt het bestand terug waarvan je het tabblad het laatst sloot, met de cursor waar
die stond. Voer het opnieuw uit voor het tabblad daarvoor, tot de laatste 20 tabbladen
die in deze sessie in het venster zijn gesloten. Een bestand dat intussen is
verwijderd, wordt overgeslagen, en een bestand dat weer open is, krijgt gewoon de
focus. Het telt de tabbladen die je zelf sluit (de opdracht voor sluiten, *Andere
tabbladen sluiten* en de andere sluitopties in het tabbladmenu, of de **×** van een
tabblad), niet de tabbladen die verdwijnen als een venster sluit of je van project
wisselt, en het brengt alleen bestanden terug, geen diff- of voorbeeldtabbladen; een
afbeeldings-, PDF- of hextabblad komt terug in de viewer waarin het stond. Het is `Ctrl+Shift+T` (`⇧⌘T` op macOS) in
de sneltoetsenschema's van VS Code, Sublime Text en CUA, en het staat in het menu **Bestand**
onder **Map openen…**; in IntelliJ IDEA blijft `Ctrl+Shift+T` Ga naar test, dus daar is
het, net als in het Emacs-sneltoetsenschema, een paletopdracht.

## Opslaan en terugzetten

| Actie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Elk gewijzigd bestand in het venster opslaan | `file.saveAll` | `C-x s` | VS Code: Ctrl+K S |
| Niet-opgeslagen wijzigingen weggooien en het bestand opnieuw lezen | `file.revert` | (palet) | — |

De kolom **Emacs-toets** is het standaard Emacs-sneltoetsenschema; **Andere
sneltoetsenschema's** geeft de toetscombinaties die de sneltoetsenschema's CUA, Sublime Text,
VS Code en IntelliJ IDEA koppelen (— waar geen dat doet). Op macOS gebruiken die meestal
⌘ in plaats van Ctrl; het [sneltoetsenoverzicht](/keybindings) toont elk
sneltoetsenschema.

**Bestand: Alles opslaan** slaat elk gewijzigd bestand op dat in het venster open is,
in al zijn editorgroepen, precies zoals *Bestand: Opslaan* dat voor elk bestand zou
doen, zodat een bestand dat beheerdersrechten nodig heeft, de Markdown-correcties bij
het opslaan en de controle op een bestand dat op schijf is gewijzigd allemaal gelden.
Naamloze buffers worden overgeslagen. Als het klaar is, geeft één regel in de
statusbalk het aantal: hoeveel er zijn opgeslagen, hoeveel niet konden, en hoeveel
naamloze buffers zijn overgeslagen. In het sneltoetsenschema van VS Code is het `Ctrl+K S` (`⌥⌘S`
op macOS), en het staat in het menu **Bestand** onder Opslaan als.

**Bestand: Bestand terugzetten** leest het bestand opnieuw van schijf. Het vraagt
alleen eerst als dat niet-opgeslagen wijzigingen zou weggooien, en
[Lokale geschiedenis](/docs/local-history) bewaart er een kopie van. De cursor, de
scrollpositie en de vouwen blijven waar ze waren, en het bestand wordt gelezen in de
[codering die ervoor is gekozen](#file-encodings), als die er is. Een naamloze buffer
of een bestand dat niet meer op schijf bestaat, heeft niets om naar terug te zetten, en
de statusbalk zegt dat. Het staat in het menu **Bestand** onder Opslaan als beheerder.

## Bestandscoderingen

Editora leest een bestand als UTF-8, tenzij een byte-order mark of een regel `charset`
in een [`.editorconfig`](/docs/editorconfig) iets anders zegt. Een bestand dat in die
codering niet geldig is, opent toch zonder een byte te verliezen: het wordt getoond via
een vervangende codering van één byte (Windows-1252 of ISO-8859-1), en de statusbalk
tekent de codering ervan in de **waarschuwingskleur**, met een tooltip die zegt dat de
echte codering onbekend is. Totdat je het in de echte codering heropent, weigert het
bestand een opslag die het opnieuw zou coderen. Als je een teken typt dat de vervangende
codering niet kan opslaan, noemt de statusbalk het teken en de regel ervan, en kan het
bestand weer worden opgeslagen zodra het is verwijderd.

Klik op de codering in de statusbalk (*Buffer: Codering wijzigen…*,
`buffer.chooseEncoding`) om haar te corrigeren, of gebruik de twee opdrachten die het
aanbiedt vanuit het palet:

| Actie | Opdracht |
| --- | --- |
| Het bestand opnieuw lezen in een andere codering | `buffer.reopenWithEncoding` |
| De codering kiezen waarin het bestand wordt geschreven | `buffer.saveWithEncoding` |

De lijst zet ongeveer 45 gangbare coderingen bovenaan, gegroepeerd per schrift
(Unicode, West-Europees, Centraal-Europees, Cyrillisch, Grieks, Turks, Hebreeuws,
Arabisch, Baltisch, Vietnamees, Thai, Japans, Chinees, Koreaans en DOS), met
Shift_JIS, EUC-JP, ISO-2022-JP, GB18030, GBK, Big5, EUC-KR, windows-1251 en KOI8-R
daaronder, gevolgd door elke andere beschikbare codering. De lijst is op elk
besturingssysteem hetzelfde.

- **Heropenen met codering…** leest het bestand opnieuw van schijf in de codering die
  je kiest. Als de bytes daarin niet geldig zijn, verandert er niets, en noemt de
  statusbalk de eerste regel en kolom die niet konden worden gelezen. Met
  niet-opgeslagen wijzigingen vraagt het eerst, en bewaart de Lokale geschiedenis er een
  kopie van.
- **Opslaan met codering…** stelt de codering in waarin het bestand vanaf de volgende
  opslag wordt geschreven, wat `.editorconfig` ook zegt. Het tabblad wordt als
  gewijzigd getoond totdat je opslaat; de codering kiezen die het bestand al op schijf
  heeft, maakt het weer ongewijzigd. Als de tekst een teken bevat dat de codering niet
  kan opslaan, weigert de opdracht en noemt ze het teken en de regel ervan, en een
  opslag die later zo'n teken tegenkomt, weigert ook, in plaats van stilletjes UTF-8 te
  schrijven. Voor een bestand waarvan Editora de codering niet kon herkennen, heropen je
  het eerst in de juiste codering.

De codering die je kiest, wordt **voor dat bestand onthouden**: ze wordt gebruikt de
volgende keer dat je het opent, na een herstart en als een sessie wordt hersteld, ze
volgt het bestand als je het hernoemt, en ze werkt ook voor
[externe bestanden](/docs/remote). Als het bestand later niet meer geldig is in die
codering, vergeet Editora de keuze en zegt dat in de statusbalk. Een herstelkopie na
een crash bewaart een keuze die nog niet was opgeslagen.

Het toolvenster **Bestandsinformatie** (`tool.fileInformation`) toont de codering van
het bestand.

Geen van de drie heeft een standaardtoets of een plek in het menu **Bestand**; bereik
ze vanuit de statusbalk of het palet, en koppel ze aan een toets in Instellingen →
Sneltoetsenschema's als je ze vaak gebruikt.

## Externe wijzigingen opmerken

Als een bestand op schijf verandert terwijl je ermee werkt, merkt Editora dat op bij
het focussen van het venster en bij het wisselen van tabblad, en vraagt het of je het
opnieuw wilt laden of je eigen versie wilt houden. Als de buffer niet-opgeslagen
wijzigingen heeft, zegt de vraag dat en is **Mijn versie behouden** de standaard, zodat
Enter je eigen versie houdt; zonder niet-opgeslagen wijzigingen is **Opnieuw laden** de
standaard. De projectboom scant ook opnieuw bij het focussen, zodat bestanden die buiten
de editor zijn toegevoegd of verwijderd verschijnen, met behoud van je uitgevouwen
mappen en selectie, en een map wordt elke keer dat je haar opent opnieuw ingelezen.

Een bestand dat buiten Editora is **verwijderd**, houdt zijn tabblad en zijn tekst: het
tabblad wordt als niet-opgeslagen gemarkeerd, de statusbalk zegt dat het bestand niet
meer op schijf bestaat, en automatisch opslaan schrijft het niet terug. Sla het zelf op
om het bestand opnieuw te maken.

De map van een [extern project](/docs/remote) wordt op zijn host bewaakt als die host
[opdrachten mag uitvoeren](/docs/remote#allowing-a-host-to-run-commands), zodat een
`git pull` of een build daar de projectboom, Git, taalservers en een geopend bestand
dat is gewijzigd bijwerkt, net als bij een lokale map. Een host met `inotifywait`
meldt wijzigingen meteen; andere worden om de paar seconden gecontroleerd.

Een project waarvan de tools in een container draaien, wordt hier bewaakt, omdat een
bind-mounted map van deze computer zelf is. Een project in een WSL-distributie wordt
vanuit de distributie bewaakt terwijl de tools ervan [daar draaien](/docs/remote#outside-changes-in-wsl),
omdat Windows de share `\\wsl.localhost` niet kan bewaken.

## Meer over de werkruimte

- [Indeling, vensters en focusmodi](/docs/workspace-layout): editorgroepen en twee weergaven van een bestand, de indeling van toolvensters, de welkomstpagina, de focusmodi Zen en Simple UI, en het vensterkader en de werkbalk.
- [Lokale geschiedenis](/docs/local-history): elke opslag bewaard op je computer, met labels, diffs met de huidige tekst, een versie of een verwijderd bestand terugzetten, en de limieten ervan.
- [Vertrouwde mappen](/docs/trusted-folders): wat Editora vraagt voordat het de eigen code van een map uitvoert: builds, taalservers die de build van een project laden, en schema's die het ophaalt.
