---
title: Git
description: "De ingebouwde Git-integratie: branches, wijzigingsbalken, commits, conflicten, pull en push, log, blame, stashes, tags en patches."
source: 5ba83cc7ed4c
---

De Git-ondersteuning van Editora roept je geïnstalleerde `git` aan, zonder
meegeleverde bibliotheek. Ze staat **standaard aan**; zet haar uit in
**Instellingen → Versiebeheer → Git** of met `view.toggleGit`. Als `git` niet is
geïnstalleerd, blijft de integratie inactief.

## Git-integratie

- De **statusbalk** toont de huidige branch met het aantal commits voor en achter.
  Klik erop voor een keuzelijst om van branch te wisselen of branches te maken, en
  om te pullen, te fetchen en te pushen. Buiten een repository staat er "Geen Git"
  en biedt hij aan er een te klonen of een nieuwe te initialiseren. Terwijl een merge,
  rebase, cherry-pick of revert bezig is, noemt hij die (`main · MERGING`).
  Een repository waarin Git weigert te werken (bijvoorbeeld "dubious ownership")
  wordt met de reden van Git gemeld in de statusbalk en in het venster Commit.
- **Wijzigingsbalken in de marge** markeren toegevoegde en gewijzigde regels ten
  opzichte van HEAD; verwijderde regels verschijnen als een hoekvlaggetje boven aan
  de regel die erop volgt. Beweeg over een balk voor de diff van die hunk, of klik
  erop voor een kaart met acties (zie
  [Wijzigingen in de editor](#changes-in-the-editor)). Editortabbladen krijgen een
  tint volgens de Git-status van hun bestand, en de minimap markeert gewijzigde regels.
- De **projectboom markeert bestanden volgens hun Git-status**, zoals in IntelliJ:
  een voorvoegsel van één letter (M / A / D / R / U) en een kleur: toegevoegd
  (groen), gewijzigd (blauw), verwijderd (grijs), hernoemd (violet), niet gevolgd
  (olijfgroen), met gewijzigde mappen getint. De rijen van het venster Commit
  gebruiken dezelfde letters en kleuren, zodat beide er hetzelfde uitzien. De
  markering wordt bijgewerkt terwijl je bewerkt, staget, commit of van branch wisselt.
- Het toolvenster **Commit** (`M-4` in Emacs, Alt+0 of Ctrl+K in IntelliJ
  IDEA) groepeert gestagede, gewijzigde en niet-gevolgde bestanden
  met stagen, unstagen, verwerpen en een commitvak (Ctrl/Cmd+Enter om te committen).
  Zie [Het venster Commit](#the-commit-window).
- Een toolvenster **Git-log** (`C-x v S-l`), de Git-geschiedenis van het actieve bestand
  (**Git-geschiedenis tonen**, `git.fileHistory`, `C-x v l`), **blame-annotaties** in
  een kolom in de marge (aan en uit met `git.toggleBlame`), en **stashes**
  (`git.stashes`).

Dubbelklik in de Git-geschiedenis van een bestand op een commit of druk op Enter om
te openen wat die commit in het bestand heeft gewijzigd. **Vergelijken met werkmap**
in het menu van de rij opent in plaats daarvan de bewerkbare vergelijking: de
volledige diffviewer, met knoppen voor regel, hunk, heel bestand, Resultaat,
Ongedaan maken en Opslaan. Zie
[Git-geschiedenis van één bestand](#git-history-of-one-file). De revisies die Editora
zelf bij elke keer opslaan vastlegt, zijn een aparte functie:
[Lokale geschiedenis](/docs/local-history).

| Actie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Committen (het venster Commit openen) | `git.commit` | `C-x v v` | VS Code: Ctrl+Shift+G |
| Van branch wisselen (keuzelijst) | `git.switchBranch` | `C-x v b s` | IntelliJ: Ctrl+Shift+\` |
| Nieuwe branch | `git.newBranch` | `C-x v b c` | — |
| Pull | `git.pull` | `C-x v S-=` | IntelliJ: Ctrl+T |
| Push | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Fetch | `git.fetch` | (palet) | — |
| Volgende / vorige wijziging in het bestand | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Git-log | `tool.gitLog` | `C-x v S-l` | IntelliJ: Alt+9 |
| Git-geschiedenis tonen (de commits van het actieve bestand) | `git.fileHistory` | `C-x v l` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+H |
| Blame-annotaties in-/uitschakelen | `git.toggleBlame` | `C-x v g` | — |
| Een repository klonen | `git.clone` | (palet) | — |
| Een repository in een map maken | `git.init` | (palet) | — |
| Vernieuwen | `git.refresh` | (palet) | — |

De kolom **Emacs-toets** is het standaard Emacs-sneltoetsenschema; **Andere sneltoetsenschema's** geeft
de toetsen die de sneltoetsenschema's CUA, Sublime Text, VS Code en IntelliJ IDEA koppelen (— waar
geen enkele dat doet). Op macOS gebruiken die meestal ⌘ voor Ctrl; de
[sneltoetsenreferentie](/keybindings) toont elk sneltoetsenschema.

Het menu **Git** houdt de dagelijkse acties op het hoogste niveau (Commit, Commit en
push, Push, Pull, Fetch, Van branch wisselen, Git-log, en Doorgaan / Overslaan /
Afbreken) en groepeert de rest in submenu's: Wijzigingen, Branches, Remotes en
worktrees, Tags, Stash, Patches, Geschiedenis en blame, Lokale geschiedenis,
Vergelijken en GitHub.

Klonen vraagt om een URL en een bestemming, en opent daarna een bestand uit de kloon
(de README als die er is), zodat Git actief wordt zonder dat er een project wordt
gemaakt. Het kloonformulier neemt ook een branch (leeg is de standaard van de
remote), een ondiepe diepte (leeg is de hele geschiedenis) en een optie om
submodules te klonen. De bestemming mag met
`~` beginnen of relatief zijn; ontbrekende bovenliggende mappen worden gemaakt, en een
bestaande lege map wordt geaccepteerd.

**Git: Repository initialiseren…** (`git.init`) maakt een repository in een map die
je kiest. Een map die al binnen een Git-repository ligt, wordt geweigerd, en de
statusbalk noemt de repository waartoe ze behoort, zodat er nooit per ongeluk een
repository binnen een andere wordt gemaakt.

Van branch wisselen, pullen en pushen laden ongewijzigde open buffers opnieuw
waarvan het bestand op schijf is veranderd. Van branch wisselen, verwerpen en
stashen vervangen nooit ongemerkt een open kopie met niet-opgeslagen wijzigingen;
verwijderde en bewerkte buffers blijven beschikbaar om te herstellen. Een rollback
of het verwerpen van de wijzigingen van een bestand bewaart eerst de huidige tekst in
[Lokale geschiedenis](/docs/local-history), en wordt geweigerd als die
kopie niet kan worden gemaakt. Git-paden worden
letterlijk doorgegeven, ook namen die op opties lijken of ongebruikelijke tekens
bevatten, en items met conflicten blijven zichtbaar zolang een merge niet is opgelost.
Bewerkingen van de geschiedenis en verversingen controleren ook opnieuw het actieve
bestand en de staat van de werkmap voordat ze hun resultaat toepassen.

Editora gebruikt de `git` in je `PATH`; **Git: Git-opdracht instellen**
(`git.setCommand`) of het veld **Git-opdracht** op Instellingen → Versiebeheer →
Git laat het ergens anders naar wijzen, en een lege waarde gaat terug naar die in het `PATH`. De
rij **Gedetecteerd** op die pagina toont de gevonden versie, of, wanneer er niets
draait op het pad dat je hebt ingesteld, **Geen git op** dat pad. **Git inschakelen**
blijft hoe dan ook bruikbaar. Terwijl Git uit staat, zijn de rijen voor blame,
**Pull-modus** en **Automatisch fetchen** op de pagina grijs; het pad van de opdracht
blijft bewerkbaar.

### Inloggegevens

Editora vraagt zelf nooit om een wachtwoord, een wachtwoordzin voor een sleutel of
een bevestiging van een hostsleutel, en Git-opdrachten starten nooit een externe
editor en wachten nooit op een terminal: een opdracht die daar een getypt antwoord
nodig zou hebben, mislukt in plaats daarvan met de reden van Git. Stel de
authenticatie eerst buiten Editora in: een credential helper voor HTTPS-remotes,
een SSH-agent met je sleutel, en één verbinding vanuit een terminal zodat de
hostsleutel bekend is. Een grafisch askpass-programma (`SSH_ASKPASS`) vraagt nog
steeds in zijn eigen venster wanneer je kloont, fetcht, pullt of pusht. Wanneer een
remote weigert je aan te melden, zegt de foutmelding wat je moet instellen.

Ondertekende commits en tags (`commit.gpgSign`, `tag.gpgSign`) hebben een grafische
pinentry nodig, zoals pinentry-gnome3, pinentry-qt of pinentry-mac. Een pinentry
alleen voor de terminal (pinentry-curses of pinentry-tty) kan de vraag stellen in de
terminal waarvandaan gpg-agent is gestart, waar niemand kijkt, en de commit wacht
dan tot er een time-out optreedt.

## Het venster Commit

Het venster Commit (`tool.commit`; `M-4` in Emacs, Alt+0 of Ctrl+K in IntelliJ
IDEA, ⌘K op macOS) toont **Gestaged**, **Wijzigingen** en
**Niet gevolgd**, elke rij met het aantal toegevoegde en verwijderde regels. De kop
toont hoeveel commits wachten om gepusht of gepulld te worden, of dat de branch nog
niet is gepubliceerd. Wanneer er niets te committen is maar de branch commits heeft
die de upstream mist, zegt de lijst dat onder *Niets te committen — werkmap
schoon* (*2 commits om naar origin/main te pushen*), met een knop **Push**; een
branch zonder upstream houdt alleen de `↑ publish` in de kop.

![Het toolvenster Commit naast de editor: Shelf.java onder Wijzigingen met +3 −2 regels, twee niet-gevolgde items, de selectievakjes Aanpassen en Ondertekenen en een commitbericht dat wordt getypt; de marge van de editor markeert de gewijzigde regels](/screenshots/docs/git-commit.png "Het venster Commit toont wijzigingen en niet-gevolgde bestanden met hun aantal regels; de marge van de editor toont dezelfde wijzigingen.")

- **Space** staget of unstaget de geselecteerde rijen; op een groepskop werkt het op
  de hele groep. De groepsmenu's bieden **Alles in groep stagen**, **Alles unstagen**
  (`git.unstageAll`) en **Alle wijzigingen verwerpen…** (`git.discardAll`), dat
  gevolgde bestanden terugzet naar de laatste commit en niet-gevolgde bestanden na
  een bevestiging verwijdert. Beide bewaren eerst een kopie van elk bestand in
  [Lokale geschiedenis](/docs/local-history), en er wordt niets verworpen als een kopie niet kan worden gemaakt.
- **Aanpassen** (`git.commitAmend`) laat de volgende commit de laatste vervangen.
  Er hoeft niets gestaged te zijn om alleen het bericht te wijzigen. Als de commit
  al op de remote staat, zegt het venster dat het aanpassen ervan een force push
  nodig maakt.
- **Committen en pushen** (`git.commitAndPush`) commit en pusht daarna de branch.
  Een mislukte commit pusht niet.
- **Ondertekenen** (`git.toggleSignOff`) voegt een regel `Signed-off-by` toe
  (`git commit -s`). De keuze wordt voor de repository onthouden tot Editora
  sluit.
- **Nu committen** (`git.commitNow`) commit de gestagede wijzigingen met het bericht
  in het vak, zoals de knop Commit doet, waar het toetsenbord ook is.
- Een **lengtegids** onder het bericht toont de lengte van de onderwerpregel en telt
  lange regels in de body, volgens de 50/72-conventie. Het is alleen advies en
  blokkeert nooit een commit.
- **Recente commitberichten…** (`git.commitMessageHistory`) zet een bericht dat je
  eerder in deze sessie hebt gecommit terug in het vak. Wanneer de repository een
  `commit.template` heeft, begint het vak daarmee en blijven de commentaarregels
  ervan buiten de commit.
- **Laatste commit ongedaan maken…** (`git.undoLastCommit`) haalt de laatste commit
  van de branch, houdt de wijzigingen ervan gestaged en zet het bericht terug in het
  commitvak (`git reset --soft HEAD~1`). Het vraagt het eerst, en waarschuwt wanneer
  de commit al op de remote staat. Een merge-commit of de eerste commit van een
  branch wordt niet op deze manier ongedaan gemaakt.

Ctrl/Cmd+Enter doet niets wanneer er niets gestaged is of terwijl een commit loopt.
De lijst behoudt de selectie, ingeklapte groepen en de scrollpositie terwijl de
status wordt bijgewerkt.

## Lopende bewerkingen en conflicten

Een merge, rebase, cherry-pick of revert die halverwege stopt, wordt getoond in de
statusbalk en als banner boven in het venster Commit, met **Doorgaan**,
**Overslaan** en **Afbreken**.

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Doorgaan zodra de conflicten zijn opgelost | `git.continueOperation` | (palet) |
| De commit overslaan waarbij een rebase, cherry-pick of revert stopte | `git.skipOperation` | (palet) |
| Afbreken en teruggaan naar de toestand ervoor | `git.abortOperation` | (palet) |
| De oplosser openen voor het actieve bestand | `merge.resolve` | (palet) |

Elke Git-opdracht die stopt bij conflicten (pull, merge, rebase, revert,
cherry-pick, stash pop of een 3-way-patch) opent het venster Commit met de
bestanden met conflicten in een eigen groep **Conflicten**. Elk heeft:

- **Conflicten oplossen…**, dat de
  [driewegsoplosser](/docs/diff-merge#merge-conflicts) opent. Een volledige oplossing
  toepassen slaat het bestand op en staget het, waardoor het uit de groep verdwijnt.
- Acties die één kant geheel behouden. Ze zijn genoemd naar wat de kanten in de
  huidige bewerking betekenen: **Onze versie accepteren** / **Hun versie accepteren**
  in een merge, **De upstream-versie behouden (ours)** / **De versie van mijn commit
  behouden (theirs)** in een rebase, en **De versie van de commit accepteren
  (theirs)** in een cherry-pick of revert.
- **Als opgelost markeren**, voor een bestand dat je met de hand hebt gerepareerd.

Met meerdere bestanden met conflicten geselecteerd lossen **Onze kant accepteren
voor geselecteerde conflicten…** (`git.acceptOursSelected`) en **Hun kant
accepteren voor geselecteerde conflicten…** (`git.acceptTheirsSelected`) ze
allemaal met één kant op, na een vraag.

Committen is geblokkeerd zolang er conflicten niet zijn opgelost. Wanneer een merge
klaar is om af te ronden, is het commitvak vooraf ingevuld met het bericht dat Git
heeft voorbereid.

## Pullen en pushen

**Pull-modus** (Instellingen → Versiebeheer → Git, of `git.setPullMode`) bepaalt
hoe `git.pull` de commits van de remote binnenhaalt:

- **Alleen fast-forward** (de standaard) herschrijft of voegt nooit iets samen.
  Wanneer de branch en de upstream uiteen zijn gelopen, biedt de pull voor die ene
  pull **Rebase** of **Samenvoegen** aan.
- **Rebase** speelt je lokale commits opnieuw af bovenop die van de remote.
- **Samenvoegen** voegt de twee geschiedenissen samen met een merge-commit.

`git.pullRebase` en `git.pullMerge` pullen op één manier, ongeacht de instelling.
Pulls met rebase en merge nemen niet-gecommitte wijzigingen mee met `--autostash`
en melden wat ermee is gebeurd; als het terugzetten ervan conflicten geeft, blijven
ze in de stash en verschijnen de conflicten in het venster Commit.

| Actie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| De huidige branch pushen | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Naar een andere remote of onder een andere branchnaam pushen | `git.pushTo` | (palet) | — |
| Elke lokale tag pushen die de remote mist | `git.pushTags` | (palet) | — |

De eerste push van een branch publiceert hem naar de push-remote die in Git is
ingesteld (de `pushRemote` van de branch, daarna de `pushDefault` van de repository)
of naar de enige remote van de repository. Een branch waarvan de upstream een andere naam heeft (`feat`
die `origin/main` volgt) wordt gepusht naar een branch met zijn eigen naam op die
remote, die dan zijn upstream wordt; hij wordt nooit op de andere branch gepusht.
Een push die wordt geweigerd omdat de remote commits heeft die jij niet hebt, biedt
**Pullen, dan pushen**, **Force met lease** of Annuleren; er is geen aparte
opdracht voor een force push. De geforceerde push gebruikt altijd
`--force-with-lease` (en `--force-if-includes` met Git
2.30 of later) en noemt de ene branch die hij vervangt: hij wordt geweigerd als de
remote branch is verplaatst sinds je laatste fetch, of als een fetch op de
achtergrond commits binnenhaalde die je lokaal nooit had.

Klonen, fetchen, pullen en pushen wachten nooit op een antwoord in een terminal, en
op Linux draait Git zonder controlerende terminal. Wanneer er een grafisch
askpass-programma is ingesteld (`SSH_ASKPASS`, met een display op Linux), vraagt ssh
in zijn venster om een wachtwoordzin voor een sleutel of een nieuwe hostsleutel.
Anders draait ssh in batchmodus, tenzij je een eigen ssh-opdracht instelt
(`core.sshCommand` of `GIT_SSH_COMMAND`): een hostsleutel die
nog niet bekend is, of een sleutel waarvan de wachtwoordzin niet in je ssh-agent
staat, mislukt meteen met de melding van ssh ("Host key verification failed.") —
maak één keer verbinding vanuit een terminal, of voeg de sleutel toe aan je agent,
en probeer het opnieuw. Op Windows gebruikt de batchmodus de ssh die bij Git for
Windows hoort. Een remote waarvan de push-refspecs
(`remote.<name>.push`) allemaal `HEAD` pushen, zoals `HEAD:refs/for/main` van Gerrit,
behoudt ze, geforceerde pushes inbegrepen. Andere push-refspecs (notes, één vaste branch,
`refs/heads/*`) bepalen niet waar de huidige branch heen gaat: Editora noemt de
branch, zodat een push nooit alleen notes verstuurt of elke branch geforceerd pusht.

### Automatisch fetchen

**Automatisch fetchen** (Instellingen → Versiebeheer → Git, of
`git.toggleAutoFetch`) fetcht de actieve repository op de achtergrond, zodat
binnenkomende commits verschijnen zonder dat je erom vraagt. Het staat standaard
uit; het interval is 10 minuten, tenzij je het wijzigt (`git.setAutoFetchInterval`).
De fetch op de achtergrond vraagt nooit iets, en draait alleen in een vertrouwde
map of in een repository waarin je tijdens de sessie hebt gefetcht, gepulld of
gepusht. Een repository op een
[externe host](#repositories-on-a-remote-host) wordt op die host gefetcht, door de
`git` daar, onder dezelfde regel.

## Branches

De keuzelijst voor branches heeft een zoekveld boven drie secties: **Acties** (Nieuwe
branch, Pull, Fetch, Push en dergelijke), dan **Lokaal**, de lokale branches met de
huidige eerst, dan **Remote**, de remote branches, gegroepeerd per remote als er
meerdere zijn. Hij opent met de huidige branch geselecteerd (met een detached HEAD,
of met **Lokaal** samengevouwen, is er niets geselecteerd dat Enter zou uitvoeren).
Klikken op een rij checkt de branch uit. Een remote branch kiezen wisselt naar een
lokale branch die hem volgt, hoe die branch ook heet (die met dezelfde naam
eerst). Een branch die in een andere [worktree](#remotes-and-worktrees) is
uitgecheckt, wordt overgeslagen, omdat Git dezelfde branch niet twee keer uitcheckt.
Wanneer geen vrije lokale branch hem volgt, wordt er een nieuwe volgende branch
gemaakt onder de naam van de remote branch; als er al een lokale branch met die naam
bestaat (die iets anders volgt, niets volgt, of in een andere worktree is
uitgecheckt), vraagt hij in plaats daarvan om een naam voor de nieuwe volgende
branch. De knop `⋯` van een rij, een
rechtsklik of de Menu-toets opent de acties ervan; dezelfde acties staan in het
palet en onder **Git ▸ Branches**.

Elke sectie vouwt samen tot haar kop: klik op de kop, of selecteer hem en druk op
Enter, ← of →. Een samengevouwen kop toont hoeveel rijen hij verbergt, en de keuze
wordt met de werkruimte onthouden. Typen in het zoekveld doorzoekt elke sectie,
samengevouwen of niet.

![De pop-up Branches boven een Java-bestand: een zoekveld, een sectie Acties met Nieuwe branch, Project bijwerken (Pull), Fetch, Push, Wijzigingen stashen, Unstash en Commit met hun toetsen, dan Lokaal met master aangevinkt en de upstream origin/master, en Remote met origin/master](/screenshots/docs/git-branches.png "De pop-up voor branches: eerst acties, dan lokale en remote branches, elke sectie samenvouwbaar.")

| Actie | Opdracht |
| --- | --- |
| Nieuwe branch vanaf een willekeurige branch of tag, met of zonder ernaar te wisselen | `git.newBranchFrom` |
| Een tag, branch of commit op naam uitchecken | `git.checkoutRevision` |
| Een lokale branch hernoemen | `git.renameBranch` |
| Een branch samenvoegen met de huidige | `git.mergeBranch` |
| De huidige branch rebasen op een andere | `git.rebaseOnto` |
| De recente commits van de branch herschrijven ([interactieve rebase](#interactive-rebase)) | `git.interactiveRebase` |
| De bestanden reviewen die verschillen van de huidige branch | `git.compareBranch` |
| De upstream instellen of verwijderen | `git.setUpstream` / `git.unsetUpstream` |
| Een lokale branch verwijderen | `git.deleteBranch` |
| Een branch op zijn remote verwijderen | `git.deleteRemoteBranch` |

Een lokale branch verwijderen vraagt altijd eerst; wanneer hij commits heeft die
niet in de huidige branch zijn samengevoegd, noemt de vraag hoeveel. Een branch die
in een andere worktree is uitgecheckt, wordt niet aangeboden om te verwijderen, en
zijn rij Verwijderen zegt waar hij is uitgecheckt. Verwijderen op de remote vraagt
altijd. Een lokale branch waarvan de upstream is verwijderd, krijgt de markering
"(verdwenen)".

Een nieuwe branch die vanaf een andere is gemaakt (**Nieuwe branch vanaf**) volgt
nooit het punt waar hij begon, ook niet vanaf een remote branch zoals `origin/main`;
stel de upstream in wanneer je hem pusht. Samenvoegen en rebasen nemen niet-gecommitte
wijzigingen mee met
`--autostash`, zoals pulls dat doen; als het terugzetten ervan conflicten geeft,
blijven ze in de stash en verschijnen de conflicten in het venster Commit. Een tag
of een commit uitchecken meldt de detached HEAD. Een detached HEAD verlaten die
commits heeft die geen branch of tag vasthoudt — door van branch te wisselen, een
revisie, een tag of een remote branch uit te checken, een nieuwe branch te maken en
ernaar te wisselen, of een stash in een branch om te zetten — vraagt eerst, omdat
daarna alleen de reflog er nog naartoe leidt.

### Interactieve rebase

**Git: Interactieve rebase…** (`git.interactiveRebase`) vraagt naar de oudste
commit die herschreven moet worden, uit de laatste honderd van de branch, terug tot
de nieuwste merge (een merge, en de commits erachter, kunnen hier niet worden
herschreven); in de Git-log begint **Interactieve rebase vanaf hier** in het menu
van een commit (`git.log.interactiveRebase`) bij die commit. Het formulier toont die
commit en elke commit erna, de oudste eerst. Elke rij is een van:

| Actie | Toets | Wat het doet |
| --- | --- | --- |
| Behouden | `p` | Houdt de commit zoals hij is |
| Herformuleren | `r` | Houdt hem met het bericht dat je in het vak eronder schrijft |
| Samenvoegen | `s` | Vouwt hem in de commit erboven, met behoud van beide berichten |
| Verwerken | `f` | Vouwt hem in de commit erboven en laat zijn bericht vallen |
| Verwijderen | `d`, `Delete` | Laat hem weg |

`Alt+Up` en `Alt+Down`, of de pijlknoppen, verplaatsen de geselecteerde commit.
**Rebase starten** (`Ctrl+Enter`) voert het plan uit; de knop blijft grijs zolang het
plan niet kan draaien, zoals bij een squash zonder behouden commit erboven, en zegt
waarom. Wanneer sommige commits al op de upstream van de branch staan, zegt het
formulier boven de lijst hoeveel: ze herschrijven verandert geschiedenis die anderen
misschien al hebben, en de branch zal een force push nodig hebben. Een plan dat te
lang is voor één opdrachtregel (veel commits met lange berichten; Windows staat veel
minder toe dan Linux of macOS) wordt geweigerd voordat git start.
Niet-gecommitte wijzigingen worden meegenomen, zoals een pull ze meeneemt; als het
terugzetten ervan conflicten geeft, blijven ze in de stash, opent het venster Commit
op de conflicten, en zegt de statusbalk dat.

Onderweg opent er geen editor: de berichten die je hebt geschreven zijn de berichten
die de commits krijgen, wat `GIT_EDITOR` of `GIT_SEQUENCE_EDITOR` ook noemt. Een
conflict stopt de rebase zoals elke rebase stopt, en het venster Commit leidt je er
doorheen ([lopende bewerkingen](#operations-in-progress-and-conflicts)). Als je een
geherformuleerde of samengevoegde commit overslaat die bij een conflict stopte, gaat
het nieuwe bericht ervan mee: er wordt geen andere commit aangepast. Een bereik
met een merge-commit erin wordt geweigerd: de interactieve rebase hier herschrijft
geen merges.

## Remotes en worktrees

**Remotes beheren…** (`git.remotes`) toont de remotes van de repository met hun
fetch- en push-URL's en kan ze toevoegen, hernoemen, laten verwijzen naar een andere
URL (URL instellen), fetchen, opschonen en verwijderen; elke actie is ook een
opdracht (`git.addRemote`,
`git.renameRemote`, `git.setRemoteUrl`, `git.pruneRemote`, `git.removeRemote`)
die werkt op de remote die in de beheerder is geselecteerd zolang die open is, of op
een die je kiest. **Git ▸ Remotes en worktrees** bevat de pull-varianten, Pushen
naar, Tags pushen, Remote ophalen, automatisch fetchen en de twee beheerders.
**Remote ophalen…**
(`git.fetchRemote`) fetcht één remote en schoont de verwijderde branches ervan op;
een fetch of opschoning die vanuit de beheerder is gestart, meldt zich in de
statusbalk en laat de beheerder gesloten.

**Worktrees beheren…** (`git.worktrees`) toont de worktrees van de repository en kan
er een toevoegen (voor een bestaande branch of een nieuwe; een relatieve map wordt
naast de repository gemaakt), er een openen in een nieuw venster, er een verwijderen,
en items opschonen waarvan de map ontbreekt (`git.addWorktree`, `git.openWorktree`,
`git.removeWorktree`, `git.pruneWorktrees`). Er een toevoegen vereist een branch: de
naam van de nieuwe branch, of de bestaande branch of commit om uit te checken. Een
worktree verwijderen verwijdert de map ervan en behoudt de branch en de commits;
een worktree met gewijzigde of niet-gevolgde bestanden vraagt opnieuw voordat die
worden verwijderd. Een worktree die in een nieuw venster is geopend, wordt een
project; wanneer Editora die worktree in dezelfde sessie verwijdert of opschoont,
verdwijnt het project dat daarbij is gemaakt ook (een project dat je al had, blijft
behouden). In een repository op een [externe host](#repositories-on-a-remote-host)
worden worktrees op die host toegevoegd en verwijderd, en zegt Openen in nieuw
venster dat het alleen lokale worktrees opent.

## Tags

| Actie | Opdracht |
| --- | --- |
| Nieuwe tag op de commit die in de Git-log is geselecteerd, of op HEAD | `git.tag.create` |
| Een tag uitchecken | `git.tag.checkout` |
| Eén tag pushen | `git.tag.push` |
| Een tag verwijderen | `git.tag.delete` |

Dezelfde acties staan in het contextmenu van een commitrij in de Git-log. Een
nieuwe tag met een bericht is geannoteerd; als je het bericht leeg laat, wordt het
een lichtgewicht tag. Een tag verwijderen haalt hem alleen lokaal weg.

## Wijzigingen in de editor

De markeringen in de marge zijn ook de manier om aan één wijziging tegelijk te
werken, vergeleken met HEAD.

| Actie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Naar de volgende / vorige wijziging gaan | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| De wijziging bij de cursor bekijken | `git.peekChange` | (palet) | — |
| De wijziging bij de cursor terugdraaien | `git.revertHunk` | (palet) | — |
| De wijziging bij de cursor stagen | `git.stageHunk` | (palet) | — |
| Het hele bestand stagen / unstagen | `git.stageFile` / `git.unstageFile` | (palet) | — |
| De wijzigingen van het bestand verwerpen | `git.discardFile` | (palet) | — |

Volgende en vorige lopen rond aan de uiteinden van het bestand en melden de positie
("Wijziging 2 van 5"). Klikken op een wijzigingsbalk, of **Wijziging bij cursor
bekijken**, opent een kaart met de oude en nieuwe regels en **Hunk terugdraaien**,
**Hunk stagen**, **Oude tekst kopiëren**, **Diff openen** en Vorige / Volgende.
Terwijl de kaart open is, verplaatsen **Volgende wijziging bekijken** en **Vorige
wijziging bekijken** (`git.peekNextChange`,
`git.peekPreviousChange`) haar, en kopieert `git.copyPeekedOldLines` de oude
regels ervan.

![Shelf.java met twee gewijzigde regels gemarkeerd in de marge en de bekijkkaart voor die bij de cursor: Toegevoegd, wijziging 2 van 2, de regel uit de werkmap in groen, en de knoppen Vorige, Volgende, Hunk terugdraaien, Hunk stagen, Oude tekst kopiëren en Diff openen](/screenshots/docs/git-peek-change.png "Wijziging bij cursor bekijken toont één hunk ten opzichte van HEAD met de knoppen om hem terug te draaien of te stagen.")

**Hunk terugdraaien** zet de regels van HEAD terug in de buffer als een gewone
bewerking die ongedaan kan worden gemaakt; er wordt niets naar schijf geschreven.
**Hunk stagen** slaat eerst het bestand op en staget dan alleen die wijziging.
Wijzigingsbalken en blame-annotaties volgen niet-opgeslagen invoegingen en
verwijderingen terwijl je typt.

## Git-log

De Git-log (`tool.gitLog`, `C-x v S-l`) toont de commits van de huidige branch en
laadt er meer terwijl je scrolt, een pagina tegelijk, zodat hij de hele geschiedenis
bereikt (`git.log.loadMore` doet hetzelfde vanaf het toetsenbord).

![De gemaximaliseerde Git-log: een commitgraaf naast de hash van elke rij, labels voor branches en tags, onderwerp, auteur en datum, en daaronder de details en gewijzigde bestanden van de geselecteerde merge-commit](/screenshots/docs/git-log.png "De Git-log met zijn commitgraaf; de details en bestanden van de geselecteerde commit staan eronder.")

- **Alle branches** (`git.log.toggleAllBranches`) toont de commits van elke
  branch, remote en tag.
- Een **commitgraaf** wordt naast de rijen getekend wanneer de lijst een gewone
  doorloop van de geschiedenis is. Hij is verborgen bij de geschiedenis van een
  bestand, een zoekresultaat en een gefilterde lijst.
- Het **detailgebied** toont het volledige bericht, de auteur, de datum, de hash, de
  ouders en de refs van de geselecteerde commit, boven de bestanden die hij wijzigde.
- **Enter** op een commit (`git.log.reviewCommit`) opent alles wat hij heeft
  gewijzigd als één review van meerdere bestanden. Met twee commits geselecteerd
  reviewt **Geselecteerde commits vergelijken**
  (`git.log.compareSelected`) het verschil ertussen.
- Het contextmenu van een commit heeft Hash kopiëren, Checkout, Nieuwe branch vanaf
  hier…, Nieuwe tag…, Commit terugdraaien, Cherry-pick, Huidige branch hier naartoe
  resetten en Patch maken…. Een merge-commit terugdraaien of cherry-picken vraagt
  eerst welke ouder de hoofdlijn is. De bijbehorende paletopdrachten `Git Log: …` werken op de commit die
  in de zichtbare log is geselecteerd; wanneer de log verborgen is, openen ze hem en
  vragen ze om een commit.
- **Bestandsgeschiedenis** volgt het bestand over hernoemingen heen.

### Git-geschiedenis van één bestand

**Git-geschiedenis tonen** (`git.fileHistory`; `C-x v l`, of Ctrl+Alt+Shift+H in de
andere sneltoetsenschema's, ⌃⇧⌘H op macOS) toont de commits die het actieve bestand hebben gewijzigd, in het
toolvenster Git-log onder een chip **Git-geschiedenis: naam**. Het staat ook in het
menu van een tabblad, in de projectboom en in **Git ▸ Geschiedenis en blame**.

- **Enter** of een dubbelklik op een commit opent wat die in dat bestand heeft
  gewijzigd. Het menu van de rij begint met **Diff tonen** en **Vergelijken met
  werkmap**, en heeft nog steeds **Commit beoordelen** voor de hele commit.
- De **✕** van de chip, of Escape in de commitlijst, gaat terug naar de log van de branch.
- **Meer laden** gaat verder door de hele geschiedenis van het bestand, een pagina
  van 200 commits tegelijk.
- Een zoekopdracht vindt ook commits van vóór een hernoeming. Hij doorzoekt de
  nieuwste 5.000 commits van de geschiedenis van het bestand, en de lijst zegt dat
  wanneer oudere niet zijn doorzocht. Een term `path:` wordt genegeerd in de
  geschiedenis van een bestand, en de statusbalk zegt dat.
- Een bestand dat niet gevolgd wordt of nog niet is gecommit, zegt dat het geen
  commits heeft, en een ondiepe kloon zegt onder de laatste rij dat oudere
  geschiedenis lokaal niet beschikbaar is.
- In de lijst met bestanden onder de commit vergelijkt Enter die revisie met het
  bestand in de werkmap. Wanneer het bestand niet meer in de werkmap bestaat, toont
  het in plaats daarvan de wijziging van de commit.

Typen in het filtervak beperkt de commits die al zijn geladen. Op **Enter** drukken
daar (of **Git: Hele geschiedenis doorzoeken**, `git.log.searchHistory`) doorzoekt
de hele geschiedenis op wat er in het vak staat; `git.log.search` vraagt eerst om de
termen:

| Term | Betekenis |
| --- | --- |
| elk ander woord | tekst van het bericht; elk woord moet overeenkomen |
| `author:name` | naam of e-mailadres van de auteur bevat `name` |
| `content:text` | commits die `text` toevoegen of verwijderen |
| `since:date`, `until:date` | alles wat Git als datum leest |
| `path:glob` | commits die een overeenkomend pad raken, vanaf de root van de repository |

Termen worden gescheiden door spaties, dubbele aanhalingstekens houden spaties
binnen één term, en bij het vergelijken telt hoofdletter of kleine letter niet. Een
lopende zoekopdracht wordt geannuleerd wanneer je hem vervangt of wist.

**Reset** (Soft, Mixed of Hard) zegt hoeveel commits de branch verlaten en hoeveel
daarvan niet op de upstream staan, en vraagt voordat het er een achterlaat.
Een merge-commit terugdraaien vraagt welke ouder de hoofdlijn is.

## Blame

`git.toggleBlame` (`C-x v g`) toont de laatste commit, de auteur en de datum van elke
regel in een kolom in de marge; **Huidig bestand annoteren** (`git.annotate`) zet het aan. `git.blameShowCommit` opent de diff van de commit die de
regel van de cursor het laatst heeft gewijzigd.

![Een Java-bestand met de blame-marge aan: elke regel toont zijn auteur en datum, en de drie gewijzigde regels tonen Jij · Niet-gecommitte wijzigingen](/screenshots/docs/git-blame.png "Blame-annotaties in de marge; regels die je nog niet hebt gecommit, zeggen dat.")

- **Vorige revisie annoteren** (`git.blamePreviousRevision`) opent het bestand zoals
  het was vóór de commit waaraan de regel van de cursor wordt toegeschreven, op zijn
  beurt geannoteerd, zodat je een regel terug door de geschiedenis kunt volgen.
- **Wijzigingen in witruimte negeren** (`git.blame.ignoreWhitespace`) kijkt door
  commits heen die alleen witruimte hebben gewijzigd (`git blame -w`).
- **Verplaatste en gekopieerde regels detecteren** (`git.blame.detectMoves`) volgt
  regels die binnen en tussen bestanden zijn verplaatst of gekopieerd (`git blame -M -C`).
- Een bestand `.git-blame-ignore-revs` in de root van de repository wordt
  automatisch gebruikt wanneer de Git-instelling `blame.ignoreRevsFile` geen bestand noemt. Een `blame.ignoreRevsFile`
  in je globale Git-configuratie die een bestand noemt dat deze repository niet heeft,
  wordt overgeslagen, zodat het blame hier niet tegenhoudt. Hetzelfde geldt op een
  [externe host](#repositories-on-a-remote-host), waar de Git-configuratie van de
  host wordt gelezen.

De twee schakelaars gelden voor het venster waarin ze zijn ingesteld.

## Permalinks

**Permalink kopiëren** (`git.copyPermalink`, in **Git ▸ Geschiedenis en blame**)
kopieert het webadres van het huidige bestand op de HEAD-commit, met de geselecteerde
regels (of de regel van de cursor) gemarkeerd, klaar om in een chat of een issue te
plakken. Op de
[Projectkaart](/docs/project-map) staat het in het menu van een codekaart en in het
menu van een bestand of map (`projectMap.copyPermalink`).

- Het werkt met remotes van GitHub, GitLab, Bitbucket (Cloud, en Server / Data
  Center), Gitea, Forgejo, Codeberg, sourcehut en Azure DevOps, op de remote die de
  branch volgt (anders `origin`, anders de eerste). Een SSH-remote waarvan de host
  een alias in `~/.ssh/config` is (`git@github-work:org/repo.git`), linkt naar de
  host waarvoor de alias staat, en `ssh.github.com` naar github.com.
- Op GitHub opent een link met regels naar een bestand dat GitHub gerenderd toont
  (Markdown, een notebook, SVG, CSV) de bronweergave ervan, waar de regels zijn
  gemarkeerd.
- De regels blijven kloppen wanneer het bestand niet-opgeslagen of niet-gecommitte
  bewerkingen erboven heeft. Wanneer de geselecteerde regels allemaal niet gecommit
  zijn, gaat de link naar het hele bestand.
- De statusbalk toont de link die is gekopieerd, zegt wanneer HEAD nog niet is
  gepusht (de link werkt zodra dat wel zo is), en zegt waarom er geen is: geen
  repository, geen commit, geen remote op een webhost, of een bestand dat nog niet
  is gecommit.

## Stashes

**Wijzigingen stashen…** (`git.stash`) neemt een optioneel bericht en drie opties:
niet-gevolgde bestanden meenemen, alleen de gestagede wijzigingen stashen (Git 2.35
of later), en de gestagede wijzigingen in de index houden.

**Stashes…** (`git.stashes`) toont elke stash met de bestanden die erin zitten.
Enter toont de wijzigingen van een stash als review, en elke stash kan worden
toegepast, gepopt, verwijderd, omgezet in een branch, of de naam ervan kan worden
gekopieerd. `git.stashPop` past de nieuwste stash toe en verwijdert hem,
`git.unstash` past er een toe die je kiest, en
`git.stashDrop` verwijdert er een. De andere acties kiezen elk eerst een stash:
**Stash poppen…** (`git.stashPopChosen`), **Stash-wijzigingen tonen…** (`git.stashShow`),
**Branch van stash maken…** (`git.stashBranch`) en **Stashnaam kopiëren…**
(`git.stashCopyName`).

Een stash die met conflicten wordt toegepast, blijft bewaard, en de bestanden met
conflicten verschijnen in het venster Commit. Een stash die lokale wijzigingen zou
overschrijven, wordt niet toegepast.

## Patches

**Patch maken…** (`git.createPatch`) schrijft de gestagede wijzigingen, de
niet-gestagede wijzigingen, of een commit die je kiest als patch weg, naar een
bestand of naar een nieuwe naamloze buffer.
**Patch maken…** op een rij in de Git-log (`git.log.createPatch`) doet hetzelfde
voor die commit.

**Patch toepassen…** (`git.applyPatch`) past een bestand `.patch`/`.diff`, of de
actieve buffer als dat een patch is, toe op de werkmap of op de index. De patch
wordt eerst gecontroleerd: een patch die niet past, wijzigt niets, toont de melding
van Git, en biedt **3-way merge proberen** aan, dat toepast wat past en
conflictmarkeringen achterlaat waar het niet past. Die conflicten verschijnen in het
venster Commit zoals alle andere.

Zie [Diff en samenvoegen](/docs/diff-merge#diff-viewer) om een patch te lezen
voordat je hem toepast.

## Repository's op een externe host

Een repository in een [externe map](/docs/remote) werkt zoals een lokale, zodra de
host [opdrachten mag uitvoeren](/docs/remote#allowing-a-host-to-run-commands):
branch en aantallen voor/achter, gewijzigde bestanden, wijzigingsbalken, log en
blame, hele bestanden of losse hunks stagen, committen, branches, stashes, en
fetchen, pullen en pushen. Elke opdracht is de eigen `git` van de host, uitgevoerd
over dezelfde SSH-verbinding met de inloggegevens van de host (zijn SSH-sleutels en
credential helpers); er wordt niets gevraagd, dus een HTTPS-remote die een wachtwoord
nodig heeft, mislukt in plaats van erom te vragen. Om een andere `git` te gebruiken
dan die in het `PATH` van de host, stel je
**Git** voor die host in bij Instellingen → Extern; *Git: Git-opdracht instellen* is
alleen voor deze machine.

Een extern project kan andere repository's bevatten: een geneste repository, een
submodule of een andere worktree. De Git-acties in de projectboom en het menu van
een tabblad werken voor de bestanden daarin op de repository waartoe het bestand
behoort, zoals lokaal. Editora vraagt de host waar de repository's van het project
zijn wanneer het project opent, na een Klonen of Initialiseren, en wanneer de
projectboom wordt vernieuwd. Tot de host heeft geantwoord, telt een bestand in de
map van de huidige repository als onderdeel ervan.

In het venster van een extern project kloont **Klonen** op die host naar een map die
je typt zoals de host hem noemt (`~` is daar de thuismap van het account); het
formulier stelt de bovenliggende map van het project voor, en de knop Bladeren, die
een lokale map kiest, is verborgen. **Een repository maken** (`git.init`) maakt hem
ook op de host. Het toolvenster en de opdrachten van [GitHub](/docs/github) gebruiken
de eigen `gh` van de host, daar aangemeld.

Een repository in een project waarvan de tools [in een container draaien](/docs/remote#tools-in-a-container)
of [in een WSL-distributie](/docs/remote#tools-in-wsl-windows) werkt op dezelfde
manier, met de `git` die daar wordt gevonden en de configuratie en inloggegevens
daarvan. De ignore-revs-instellingen van blame werken daar zoals op een host.

## Wat automatisch draait

Sommige Git-opdrachten draaien zonder dat je erom vraagt: status, de diff in de
marge, log, blame en het opzoeken van bestandsinhoud gebeuren terwijl je bestanden
opent en van tabblad wisselt. Editora voert die leesacties op de achtergrond zo uit
dat de eigen configuratie van een repository er geen programma mee kan starten.
`core.fsmonitor` en hooks worden overschreven, externe diff- en textconv-drivers
worden uitgeschakeld, en Git wacht nooit op een vraag in een terminal.
Een partial clone krijgt ook de opdracht ontbrekende objecten niet op aanvraag op te
halen; dat vereist Git 2.45 of nieuwer (of een onderhoudsrelease 2.39.4–2.44.1), en
oudere versies negeren het.

Filterdrivers, gekozen via `.gitattributes`, draaien wanneer Git een gewijzigd
bestand opnieuw moet hashen. In een map die je niet [vertrouwt](/docs/trusted-folders),
maken de leesacties op de achtergrond de drivers leeg die de eigen `.git/config` van
de repository definieert, zodat een repository die uit een archief is uitgepakt,
op die manier geen programma kan aanwijzen om uit te voeren;
die in je eigen Git-configuratie (Git LFS, bijvoorbeeld) draaien zoals gewoonlijk.
In een vertrouwde map draaien alle filters.

Opdrachten die je zelf start (commit, checkout, pull, push en de rest) zijn niet
beperkt, dus je hooks draaien zoals in een terminal. Een revisienaam die met `-`
begint, wordt geweigerd in plaats van aan Git te worden doorgegeven, waar hij als
optie zou worden gelezen.

Geen van de automatische leesacties maakt contact met een remote. De enige
netwerkopdracht die Editora uit zichzelf start, is het optionele
[automatisch fetchen](#automatic-fetch), dat standaard uit staat.

## Zien wat er is uitgevoerd

De console **Uitvoer** (`tool.buildOutput`) heeft een tabblad **Git** met een
transcript van wat Editora namens jou heeft uitgevoerd: de opdrachtregel, de uitvoer
ervan, en de exitcode en de duur.

Het logt de opdrachten waar je *om hebt gevraagd*: commit, push, pull, fetch,
checkout, stash en clone. Het laat de leesacties `status` en `diff` weg die het bij elke
wissel van tabblad, verandering van focus en keer opslaan opnieuw uitvoert, omdat die
ze zouden ondersneeuwen.

Klonen, fetchen, pullen en pushen openen het tabblad Git zodra ze starten en tonen de
opdracht terwijl hij loopt: de opdrachtregel van `git`, dan de eigen voortgang van
Git (tellen, ontvangen, oplossen, schrijven) die ter plekke wordt bijgewerkt, dan de
afsluitregel. Terwijl er een loopt, annuleert de knop **Stoppen** van het tabblad of
`git.cancel` hem. Een opdracht die mislukt, brengt het tabblad ook naar voren. Een
lokale opdracht die slaagt, doet dat niet, zodat een actie in de Git-log de log in
beeld laat en het transcript er is wanneer je het venster opent.

Een push, pull, commit of andere Git-opdracht die nog loopt wanneer je het venster
ervan sluit, maakt zichzelf af. Als hij dan mislukt, opent er geen dialoogvenster, omdat niemand het zou kunnen zien. Een
ander open Editora-venster meldt het in plaats daarvan, in zijn statusbalk en
berichtenlog als een ongelezen fout die het project noemt, met de uitvoer van Git op
één regel: *Push mislukt (in het venster van site, nu gesloten): remote: rejected by
policy · …*. Als er geen ander venster open is, gaat de fout naar de
[Applicatielog](/docs/troubleshooting#seeing-errors-in-a-packaged-build).

Na een pull toont het transcript de bestanden die erdoor zijn gewijzigd. Klikken op
de wijzigingsgrafiek van een bestand (`4 ++--`) opent een diff van dat bestand tussen
de commit waarop je stond en de commit die de pull binnenhaalde; klikken op de
bestandsnaam opent het bestand.

Zie [Diff en samenvoegen](/docs/diff-merge) voor het vergelijken van bestanden en het
oplossen van mergeconflicten. Zie [GitHub](/docs/github) voor pull requests, reviews
en CI-runs.
