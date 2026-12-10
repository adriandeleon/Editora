---
title: Diff en samenvoegen
description: "Reviews van bestanden, mappen, patches en Git; bewerkbare resultaten; acties per hunk; en driewegsamenvoeging om conflicten op te lossen."
source: 734d5d8b4c11
---

Editora heeft een ingebouwde diffviewer en een oplosser voor mergeconflicten. De
vergelijkingen op basis van Git hebben [Git](/docs/git) nodig; twee willekeurige
bestanden vergelijken niet.

## Diffviewer

Vergelijk bestanden in een eigen tab, **naast elkaar** of **verenigd**, met
achtergronden per regel, nadruk op woorden binnen een regel, wijzigingslinten
tussen bij elkaar horende hunks, en een overzicht van het hele document langs de
rechterrand.

![Een diff van Themes.java naast elkaar, HEAD links en de werkmap rechts, met één gemarkeerde gewijzigde regel, nadruk op woordniveau daarbinnen, en de ongewijzigde regels samengevouwen](/screenshots/features/diff-merge.png "De diffviewer naast elkaar, met de ongewijzigde regels weggevouwen.")

| Vergelijken | Opdracht | Emacs-toets |
| --- | --- | --- |
| Met HEAD | `diff.vsHead` | `C-x v =` |
| Met een commit | `diff.vsCommit` | (palet) |
| Met een branch | `diff.vsBranch` | (palet) |
| Met een tag | `diff.vsTag` | (palet) |
| Met een ander bestand | `diff.compareWith` | (palet) |
| Klembord of lege tekst met het actieve bestand | `diff.compareClipboard` / `diff.compareBlank` | (palet) |
| Twee mappen recursief | `diff.compareDirectories` | (palet) |
| Alle gestagede wijzigingen | `diff.reviewStaged` | (palet / venster Commit) |
| Alle niet-gestagede en ongevolgde wijzigingen | `diff.reviewUnstaged` | (palet / venster Commit) |
| Een `.patch`/`.diff` openen in de viewer | `diff.openPatchFile` | (palet) |

De andere sneltoetsenschema's binden standaard geen van deze; het
[sneltoetsenoverzicht](/keybindings) toont elk sneltoetsenschema.

Wanneer een bestand open is, wordt de live (mogelijk niet opgeslagen) tekst als
werkkant gebruikt. Een verenigd `.patch`/`.diff`-bestand opent als één
navigeerbare review van meerdere bestanden met status en statistieken per
bestand, en elke hunk draagt de regelnummers die zijn kop noemt, dus een hunk op
regel 500 is genummerd vanaf 500 en het gat tussen twee hunks is zichtbaar.
Git-reviews bieden dezelfde navigatie over elk gestaged bestand of bestand in de
werkmap. Open diffs **verversen live** wanneer de onderliggende bestanden op
schijf veranderen of na een Git-bewerking zoals een commit, stage of checkout,
waarbij de geselecteerde wijziging, de scrollposities, de kant met de focus en
de scheiding van de bestandslijst behouden blijven.

De vergelijkingsknoppen kunnen witruimte of hoofdletters negeren, slimme
regeluitlijning gebruiken, ongewijzigde context samenvouwen, lange regels laten
teruglopen, de indeling wisselen, de kanten omwisselen en een patch exporteren.
Binaire en zeer grote invoer valt terug op veilige metadata of begrensde
regelvergelijkingen in plaats van als gewone tekst te worden gedecodeerd of
getekend, en die vereenvoudigde vergelijkingen blijven alleen-lezen. In een blok
herschreven regels staan de verwijderde regels eerst en hun vervangingen erna,
met of zonder slimme uitlijning.

De knoppen zijn ook opdrachten, die werken op de diff waarin het toetsenbord
zich bevindt:

| Actie | Opdracht |
| --- | --- |
| Witruimte exact, getrimd of helemaal niet vergelijken | `diff.cycleWhitespace` |
| De ongewijzigde regels samenvouwen of tonen | `diff.toggleCollapseContext` |
| Lange regels laten teruglopen | `diff.toggleWrapLines` |
| De gewijzigde woorden binnen gewijzigde regels markeren | `diff.toggleWordHighlight` |
| Volgend / vorig bestand van een patch- of mapreview | `diff.nextFile` / `diff.previousFile` |
| Het bestand openen op de gewijzigde regel bij de cursor | `diff.openLineInEditor` |
| De vergelijking als patch exporteren | `diff.exportPatch` |

**Patch exporteren…** slaat de huidige vergelijking op als een verenigd
`.patch`-bestand. De patch houdt de regeleinden van elke kant, dus een patch
gemaakt van een bestand met Windows-regeleinden (CRLF) is van toepassing op dat
bestand, en hij behoudt een ontbrekend laatste regeleinde aan beide gewijzigde
kanten. Een bestand in een single-byte-codering zoals Latin-1 of Windows-1252
krijgt zijn patch in die codering; anders is de patch UTF-8. De patch wordt op
de achtergrond berekend, en twee teksten die bijna niets gemeen hebben, worden
als één hunk geschreven. Exporteren is niet beschikbaar wanneer een kant binair
is of te groot om te laden.

Een `.patch`/`.diff` die open is voor review, kun je vanuit de viewer toepassen:
**Diff: Beoordeelde patch toepassen op werkmap** (`diff.applyPatchToWorkingTree`)
of **Diff: Beoordeelde patch toepassen op index** (`diff.applyPatchToIndex`).

Om een patch te maken van gestagede wijzigingen, niet-gestagede wijzigingen of
een commit, of om er een toe te passen op de werkmap of de index, zie
[Git-patches](/docs/git#patches).

### Code-intelligentie in een diff

Wanneer één kant van een diff jouw bestand is (een wijziging in de werkmap, of
een bestand vergeleken met HEAD, een branch of een revisie), werken deze
opdrachten vanaf die kant, naast elkaar:

- **Documentatie tonen (hover)** antwoordt boven de diff, bij de cursor.
- **Ga naar definitie** en **Verwijzingen zoeken** openen het bestand op de
  regel en kolom van de cursor en werken van daaruit.
- **Op kaart tonen** (`projectMap.revealActiveFile`) toont dat bestand op de
  Projectkaart.

Ze gebruiken je gewone sneltoetsen, en werken waar de cursor ook staat op een
regel van jouw bestand: aan zijn kant, op de ongewijzigde regels van de andere
kant (dat zijn dezelfde regels), en in de verenigde weergave op ongewijzigde en
toegevoegde regels.

Op een regel die jouw bestand niet heeft, zoals een gewijzigde regel van de
revisie of een verwijderde regel in de verenigde weergave, vragen
**Documentatie tonen (hover)** en **Ga naar definitie** naar de revisie zelf.
Editora geeft de tekst van de revisie aan de taalserver van je bestand als
tijdelijk document, naast het bestand maar nooit naar schijf geschreven, stelt
die ene vraag en sluit het weer. Een definitie binnen de revisie verplaatst de
cursor van de diff daarheen; een definitie elders opent zoals gewoonlijk. De
taalserver van het bestand moet draaien (open het bestand één keer als dat niet
zo is), en een revisie die er te groot voor is, wordt niet verstuurd. De meeste
servers antwoorden voor zo'n document. De Java-server antwoordt alleen in een
map die je vertrouwt, waar hij je build laadt; elders ziet hij elk bestand los. gopls leest het als deel van het pakket van het bestand, dus even
meldt hij de declaraties van de revisie als dubbel gedeclareerd. rust-analyzer
geeft geen antwoord, omdat het document geen deel is van de crate. **Verwijzingen zoeken** en **Op kaart tonen** zeggen dat de regel
niet in jouw bestand staat. In een diff van twee revisies is er geen bestand, en
de opdrachten werken zoals overal elders.

## Mappen vergelijken

Klik met de rechtermuisknop op een map in de projectboom om die recursief te
vergelijken met HEAD, een branch, een tag of een gekozen revisie.
`git.compareBranch` reviewt elk bestand dat verschilt tussen een branch en de
huidige, en de Git-log reviewt een commit of het verschil tussen twee
geselecteerde commits (zie [Git-log](/docs/git#git-log)). Je kunt ook twee
willekeurige mappen vergelijken met
`editora --diff-ui DIR DIR`. De scan loopt op de achtergrond, respecteert de
ignore-regels van Git aan beide kanten, sluit `.git` uit, en toont alleen
gewijzigde bestanden, bestanden die alleen links of alleen rechts staan, in een
luie review.

`editora --diff-ui LEFT RIGHT` start een afgezonderde vergelijkingswerkruimte
zonder een normale Editora-sessie te herstellen. Gebruik de knop met het
Editora-logo in de werkbalk ervan (of **Diff: Diff-only-venster verlaten**,
`diff.exitDiffMode`) om de volledige interface terug te halen zonder de
vergelijking te sluiten of opnieuw te laden. Wanneer Editora al draait, opent
de vergelijking in een eigen venster van die editor
(zie [Eén editor, niet twee](/docs/cli#one-editor-not-two)).

## Wijzigingen toepassen

Aan de bewerkbare kant kun je met pijlen in de marge **wijzigingen hunk voor
hunk toepassen**: een enkele chevron op elke gewijzigde rij, en een dubbele
chevron aan het begin van een hele hunk. **Alle wijzigingen toepassen** in de
werkbalk vervangt het bewerkbare bestand in één keer door de andere kant (na
een bevestiging). Git-vergelijkingen bieden ook de acties Stagen, Unstagen en
Terugdraaien voor de geselecteerde hunk of regel, plus Hunk kopiëren en
Gewijzigde regel in editor openen.

Toepassingen lopen via een buffer die ongedaan kan worden gemaakt, dus
**Ongedaan maken** en **Opslaan** in de werkbalk werken erop, en er wordt niets
naar schijf geschreven tot je opslaat. Welke kant bewerkbaar is, hangt af van de
vergelijking (het werkbestand bij vergelijken met HEAD en met een commit, je
lokale bestand bij vergelijken met een ander bestand). Regeleinden en de staat
van het laatste regeleinde blijven behouden, en verouderde lokale inhoud wordt
geweigerd in plaats van overschreven.

Bij een lokale vergelijking opent **Lokaal resultaat bewerken** een concept
Resultaat met syntaxiskleuring onder de diff. Het concept bewerken maakt na een
korte pauze een nieuwe diff; het toepassen wijzigt de echte editor als één
beschermde bewerking die ongedaan kan worden gemaakt. Het wordt nooit
stilzwijgend opgeslagen. Resultaatconcepten doen mee aan de bescherming bij het
sluiten van tabs en vensters, dus een bewerkt resultaat kan niet verdwijnen
zonder dezelfde keuze Opslaan / Verwerpen / Annuleren als een gewone buffer.
Verouderde hunks van Git of de index worden geweigerd in plaats van toegepast
op een nieuwere werkmap.

Dezelfde acties werken vanaf het toetsenbord:

| Actie | Opdracht |
| --- | --- |
| De wijziging bij de cursor, of alleen haar regel, toepassen op het lokale bestand | `diff.applyChange` / `diff.applyLine` |
| Het laatste regeleinde van de andere kant overnemen, of het ontbreken ervan | `diff.applyFinalNewline` |
| De laatst toegepaste wijziging terugnemen | `diff.undoApplied` |
| Het bestand opslaan waarop de wijzigingen zijn toegepast | `diff.saveResult` |
| Alleen de regel bij de cursor stagen, unstagen of terugdraaien | `diff.stageLine` / `diff.unstageLine` / `diff.revertLine` |
| Het bewerkte Resultaat toepassen of herstellen | `diff.applyResult` / `diff.resetResult` |

## Mergeconflicten

Wanneer Git niet-samengevoegde indexfasen heeft, opent `merge.resolve` een
driewegoplosser met de gemeenschappelijke voorouder, onze versie en hun versie.
Onafhankelijke en identieke bewerkingen worden automatisch gecombineerd;
uiteenlopende gebieden bieden de keuzes Basis, Onze en Hun boven een bewerkbaar
Resultaat. Toepassen kan ongedaan worden gemaakt en is beschermd tegen een buffer
die veranderde terwijl de oplosser open was. Zodra je het Resultaat met de hand
bewerkt, kan het kiezen van een andere oplossing die bewerkingen niet
stilzwijgend wissen.

De oplosser groepeert wijzigingen zoals Git dat doet: bewerkingen op
aangrenzende regels zijn één conflict, dus elk gebied dat Git als conflict
meldde, wordt getoond en geen enkel wordt ongezien gecombineerd. Elk conflict
kan **Onze accepteren**, **Hun accepteren**, **Beide accepteren** of **Basis
accepteren** krijgen, en de kop telt hoeveel er zijn opgelost. Een conflict dat
je niet oplost, wordt precies zo teruggeschreven als het was.

Als het bestand verschilt van de samenvoeging die Git van de drie versies maakt,
bijvoorbeeld omdat je sommige conflicten al met de hand hebt opgelost, werkt de
oplosser vanuit de conflictmarkeringen die het bestand nog heeft, en wat je hebt
opgelost, blijft opgelost. Wanneer hij niet kan zien wat je wilt, meestal omdat
het bestand geen markeringen meer heeft en al opgelost lijkt, vraagt hij het:
**Starten vanuit de versies van Git** toont elk conflict opnieuw, en het
toepassen van dat resultaat vervangt wat het bestand bevat; **De markeringen van
het bestand gebruiken** wordt aangeboden wanneer het bestand nog markeringen
heeft; Annuleren laat het bestand met rust.

Wanneer het bestand een van de conflictbestanden van de repository is en het
resultaat geen conflict meer heeft, slaat toepassen het bestand ook op en staget
het, waardoor het uit de groep Conflicten van het venster Commit verdwijnt. Een
gedeeltelijke oplossing wordt alleen in de buffer geschreven. Het venster Commit
is waar conflictbestanden worden getoond, met acties om één kant te houden en Als
opgelost markeren, en de knoppen Doorgaan / Overslaan / Afbreken voor de
bewerking; zie
[Lopende bewerkingen en conflicten](/docs/git#operations-in-progress-and-conflicts).
