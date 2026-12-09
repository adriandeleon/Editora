---
title: GitHub
description: "Pull requests reviewen, uitchecken en aanmaken, reviews indienen, CI-checks volgen en logs van mislukte CI-runs lezen, allemaal via je eigen gh CLI."
source: 334ebb1c0733
---

Editora praat met GitHub via de [`gh` CLI](https://cli.github.com) die je al
hebt geïnstalleerd en waarmee je bent aangemeld. **Editora komt nooit aan een token.** Het
roept `gh` aan, zoals de [Git-integratie](/docs/git) `git` aanroept,
dus alles wat `gh` kan bereiken, kan Editora bereiken, ook GitHub
Enterprise, zonder eigen hostconfiguratie.

Het staat **standaard aan** maar schakelt zichzelf in, dus het blijft onzichtbaar
totdat al deze voorwaarden kloppen:

1. De GitHub-integratie is ingeschakeld in **Instellingen → Versiebeheer → GitHub**,
   en [Git-ondersteuning](/docs/git) staat aan.
2. `gh` staat in je `PATH` (of de locatie ervan is ingesteld in **gh-opdracht / pad** op
   die pagina van Instellingen, of met **GitHub: gh-opdracht instellen…**, `github.setCommand`;
   een pad met spaties erin werkt). Wanneer er niets draait op het pad dat je hebt
   ingesteld, zegt de rij **Gedetecteerd** op de pagina **Geen gh op** dat pad.
3. `gh` is aangemeld (`gh auth status`).
4. Een van de remotes van de repository wijst naar een GitHub-host.
5. De repository heeft een open pull request, issue of workflowrun.

Als een van deze niet klopt, verschijnen het toolvenster en de indicator in de
statusbalk niet, en meldt elke opdracht de reden.

### Vereisten en hosts

- **`gh` 2.50 of nieuwer** is nodig voor de [indicator voor checks in de
  statusbalk](#ci-checks-in-the-status-bar) en **GitHub: Checks van pull request
  tonen**. Met een oudere `gh` werkt al het andere; Instellingen, Doctor en de
  opdracht voor checks zeggen welke versie nodig is.
- **`gh` 2.81 of nieuwer** is nodig voor de accountnaam in de
  [inforij](#the-info-row) van het toolvenster.
- **Elke remote telt**, niet alleen `origin`, en beide URL-vormen worden herkend,
  ook de scp-vorm zonder gebruiker (`github.example.com:org/repo`).
- **SSH-hostaliassen en poort 443**: een remote zoals `git@github-work:org/repo.git`,
  waarvan de host een `Host`-alias in `~/.ssh/config` is (twee accounts op één site), wordt
  herkend aan de host waarvoor de alias staat, zoals `ssh -G` die meldt (op de
  machine waarop de repository staat, bij een externe map). Het
  SSH-over-443-adres van GitHub, `ssh.github.com`, telt als github.com. Nadat je
  `~/.ssh/config` bewerkt, of een bestand dat het binnenhaalt met `Include`, worden de nieuwe aliassen
  vanzelf opgepikt; **GitHub:
  Vernieuwen** vraagt het opnieuw aan `ssh`.
- **GitHub Enterprise**: een host wordt als GitHub behandeld wanneer `gh` er een
  account op heeft, dus een Enterprise-host waarvoor je `gh auth login --hostname` hebt uitgevoerd, werkt zoals
  github.com.
- **Externe mappen**: een repository in een [externe map](/docs/remote) gebruikt de
  eigen `gh` van de host, daar aangemeld (een **GitHub CLI**-opdracht per host kan
  worden ingesteld in Instellingen → Extern). Links openen nog steeds in je lokale browser.
- **Containers en WSL**: een project waarvan de tools [in een container draaien](/docs/remote#tools-in-a-container)
  of in een WSL-distributie, gebruikt de `gh` die daar wordt gevonden, daar aangemeld.

### Wanneer Git-ondersteuning uit staat, of GitHub niet bereikbaar is

GitHub leunt op de Git-integratie. Met Git-ondersteuning uit zegt elke GitHub-opdracht
dat GitHub-functies Git-ondersteuning nodig hebben en noemt de opdracht die haar
aanzet (**Beeld: Git-ondersteuning in-/uitschakelen**, `view.toggleGit`).

Offline zijn schakelt de integratie niet uit. Als `gh` een account heeft maar GitHub
niet bereikbaar is om de aanmelding te controleren, blijven de opdrachten en het
toolvenster beschikbaar, tonen de Instellingen dat de aanmelding niet kon worden
gecontroleerd, en toont een opdracht die GitHub nog steeds niet kan bereiken de eigen netwerkfout van `gh`. Een aanmelding die
GitHub weigert, wordt als zodanig gemeld, met het advies om `gh auth refresh` uit te voeren.
Met accounts op meerdere hosts zegt een repository op de host waarvan de aanmelding
is geweigerd dat ook, met de opdracht voor die host (`gh auth refresh -h <host>`),
in plaats van dat het toolvenster gewoon verborgen blijft. Een fork met een remote op die host
en een op een host waar je bent aangemeld, blijft werken, tenzij de remote die `gh` zou
gebruiken (`upstream` eerst, dan `github`, dan `origin`) de geweigerde is. Een organisatie die
single sign-on (SAML) vereist voor het token van `gh`, wordt één keer gemeld, met het advies om
`gh` te autoriseren; Editora blijft er niet om vragen totdat je **GitHub: Vernieuwen** uitvoert.

## Aanmelden

Authenticatie gebeurt buiten de editor. Voer uit:

```bash
gh auth login
```

Editora leest het resultaat, maar bewaart, vraagt of verstuurt nooit zelf
inloggegevens. Een ontbrekende of afgemelde `gh` wordt opnieuw gecontroleerd de
volgende keer dat een GitHub-opdracht hem nodig heeft, dus `gh` installeren of je
aanmelden werkt zonder herstart. **GitHub: Vernieuwen** (`github.refresh`) detecteert
hem opnieuw wanneer je dat wilt.

## Een pull request reviewen

**GitHub: Diff van pull request reviewen…** (`github.viewPrDiff`) toont de open pull
requests en opent degene die je kiest als tabblad **bestanden gewijzigd**, naar
het voorbeeld van de eigen reviewweergave van GitHub:

- Elk gewijzigd bestand staat in de lijst met zijn statusletter en per bestand de aantallen `+` / `−`.
- De beschrijving van de pull request wordt als **Markdown** weergegeven in een kaart boven de lijst.
  Lange beschrijvingen klappen in achter een schakelaar *Meer tonen*.
- Klikken op een bestand opent de **alleen-lezen diff** van dat bestand (basis tegen head).
- **Alle bestanden openen** opent elk bestand tegelijk. Boven een dozijn bestanden vraagt
  het eerst om bevestiging.

Het tabblad heeft ook de links *Openen op GitHub*, *Review indienen…* en *Vernieuwen*
(`github.openReviewedPr`, `github.submitReview`, `github.refreshReviewedPr`),
en **Alle bestanden openen** is **GitHub: Alle beoordeelde bestanden openen**
(`github.openReviewedFiles`) in het palet. Een
pull request met één bestand opent hetzelfde tabblad, zodat de beschrijving en die
links bereikbaar blijven. De opdracht opnieuw uitvoeren op een pull request die je al
open hebt, selecteert en vernieuwt dat tabblad in plaats van een tweede te openen.

![Een tabblad bestanden gewijzigd voor een pull request: de beschrijving als Markdown in een kaart, de links Openen op GitHub, Review indienen… en Vernieuwen, en de gewijzigde bestanden met hun statusletters en aantallen plussen en minnen](/screenshots/docs/github-pr-review.png "Diff van pull request reviewen: de beschrijving, de bestandenlijst, en een alleen-lezen diff één klik verder.")

In elke alleen-lezen diff gaan `n` en `p` naar de volgende en vorige wijziging, zodat
je een bestand van begin tot eind kunt lezen zonder naar de muis te grijpen. Elke hunk
wordt op zijn echte regelnummers getoond, en een ontbrekend laatste regeleinde wordt gemarkeerd.

### Bekeken bestanden en wijzigingen sinds je laatste review

Elke bestandsrij heeft een vakje **Bekeken**, en de kop telt hoeveel bestanden je
hebt bekeken. De markeringen zijn die van GitHub zelf, dezelfde als op de website: ze
volgen je naar andere computers, en GitHub wist de markering van een bestand dat
verandert nadat je het hebt bekeken.

Wanneer de pull request nieuwe commits heeft sinds je laatst ingediende review, opent
**Wijzigingen sinds je laatste review** één reviewtabblad met alleen wat er is
gewijzigd tussen de commit die je hebt gereviewd en de head. Als de branch sindsdien
is gerebased of samengevoegd, vergelijkt GitHub de twee commits zoals ze zijn, dus
wijzigingen van de basisbranch kunnen ook verschijnen; de statusbalk zegt dat. Als een
force push de commit heeft verwijderd die je hebt gereviewd, kan GitHub hem niet
vergelijken en zegt Editora dat.

### Grote pull requests

GitHub weigert één diff te maken voor een pull request met meer dan 300
bestanden of 20.000 regels. Editora bouwt de review dan in plaats daarvan op uit de
bestandenlijst van GitHub, en een melding in het reviewtabblad zegt dat. Bestanden
waarvan de wijzigingen te groot zijn voor die lijst, worden in de melding geteld en
kunnen op GitHub worden geopend. Als de lijst zelf is ingekort, zegt het tabblad
hoeveel bestanden het toont.

De kiezers achter **Diff van pull request reviewen…** en **Pull request uitchecken…**
tonen de eerste 200 open pull requests en zeggen het als er meer zijn; het
toolvenster kan de rest laden.

### Een review indienen

**GitHub: Review van pull request indienen…** (`github.submitReview`), of de link *Review
indienen…* in het reviewtabblad, opent een klein formulier: kies **Goedkeuren**,
**Wijzigingen aanvragen** of **Opmerking**, en voeg een tekst toe. Het formulier
begint op **Opmerking**, dus het indienen zonder iets te typen doet niets; een
goedkeuring moet worden gekozen, en alleen dan mag de tekst leeg zijn. Het formulier
blijft open terwijl `gh` draait en bewaart wat je hebt getypt als het indienen mislukt.

Een review die vanuit het reviewtabblad wordt ingediend, geldt voor de commit die het
tabblad toonde: als er nieuwe commits zijn gepusht terwijl je las, geldt je goedkeuring
voor de commit die je hebt gereviewd, niet voor die commits. Vernieuw het tabblad om
de nieuwste commit te reviewen. Als het vernieuwen de details van de pull request niet
opnieuw kan lezen, houdt het tabblad de bestanden die het toonde en zegt het dat, in
plaats van nieuwe wijzigingen onder de oude commit te tonen; vernieuw opnieuw voordat
je indient. Als er commits worden gepusht terwijl het tabblad laadt, kunnen de
bestanden bij een andere commit horen dan de details: het tabblad zegt dat, en totdat
je het vernieuwt, is een review ervan niet aan een commit gekoppeld. Een review van
een pull request op een GitHub Enterprise-adres met een poortnummer is ook niet aan een
commit gekoppeld.

### Regelopmerkingen en threads

De diff van een bestand die vanuit het reviewtabblad is geopend, toont de
reviewthreads van de pull request van GitHub: een markering in de marge van de kant en
de regel waarop elke thread staat. Klik erop om de thread te lezen, te antwoorden, hem
op te lossen (**Oplossen**) of te heropenen (**Heropenen**), of hem op GitHub te
openen. De samenvattingsregel van het reviewtabblad telt de open en opgeloste threads.

Om op regels te reageren, zet je de cursor erop (of selecteer je een bereik) aan een
van beide kanten en voer je **Reviewopmerking toevoegen** (`review.addComment`) uit,
of klik je op **Hier reageren** op de kaart van een regel. De opmerking is een
**concept**: ze wordt in het reviewtabblad bewaard, niet verstuurd. Een blok
`suggestion` erin wordt een voorgestelde wijziging op GitHub. Concepten worden
gemarkeerd zoals threads, en met hun kaart kun je ze bewerken of verwijderen. **Review
indienen…** verstuurt ze allemaal met de review, als de regelopmerkingen ervan, voor de
commit die het tabblad toonde. Het reviewtabblad sluiten terwijl er concepten zijn,
vraagt eerst: **Concepten bewaren** houdt het open.

Concepten worden ook opgeslagen, zodat een crash ze niet doet verdwijnen: de volgende
keer dat je de pull request opent, komen ze terug. Als die dan een nieuwere
head-commit heeft, kunnen hun regels zijn verschoven, dus worden ze in het
reviewtabblad getoond om te lezen of te verwijderen, en worden ze nooit verstuurd.
Zolang er concepten wachten, verplaatst **Vernieuwen** het tabblad niet naar een
nieuwere head-commit; dien ze eerst in of verwijder ze. Een opmerking op een bereik
blijft binnen één hunk van de diff.

Een thread waarvan de regels niet meer in de diff staan (GitHub noemt hem verouderd),
heeft geen regel om te markeren. Het reviewtabblad toont deze gesprekken onder de
samenvatting, waar je ze kunt lezen, beantwoorden en oplossen.

Antwoorden en oplossen gaan naar GitHub wanneer je erop klikt; concepten gaan alleen
mee met de review die je indient. Een antwoord dat mislukt, blijft in zijn kaart, en
de statusbalk zegt wat `gh` meldde. Als een antwoord of een review zo lang duurt dat
het wordt gestopt, kan het GitHub toch hebben bereikt: de threads worden opnieuw
gelezen, dus controleer dat voordat je het opnieuw verstuurt.

## Werken met pull requests

- **GitHub: Pull request uitchecken…** (`github.checkoutPr`) kiest een open pull
  request en checkt de branch ervan uit. Open bestanden die niet zijn gewijzigd,
  worden opnieuw van schijf geladen, en de Git-onderdelen worden vernieuwd, net als
  wanneer je van branch wisselt. Vanaf een detached HEAD vraagt Editora eerst of je
  de daar gemaakte commits die geen branch of tag vasthoudt wilt achterlaten, zoals
  elke andere checkout doet.
- **GitHub: Pull request aanmaken…** (`github.createPr`) maakt er een vanuit de
  huidige branch. Zie [Een pull request aanmaken](#creating-a-pull-request).
- **GitHub: Bestand openen op GitHub** (`github.openOnGitHub`) opent het actieve bestand
  in je browser op de regel van de cursor, op de huidige branch. Dit loopt via
  `gh browse`, dus het blijft kloppen op GitHub Enterprise en bij repository's waarvan
  de standaardbranch is hernoemd.

### Een pull request aanmaken

**GitHub: Pull request aanmaken…** (ook de knop *Pull request aanmaken…* in de
werkbalk van het toolvenster) controleert eerst de branch en opent dan een formulier
dat al is ingevuld.

Voordat het formulier opent:

- De **standaardbranch** van de repository wordt geweigerd, met een melding die je
  vraagt over te schakelen naar de branch die je wilt laten reviewen. Een detached HEAD ook.
- Als de branch **al een open pull request heeft**, toont Editora het nummer en de
  titel ervan en biedt het **Pull request openen** aan in plaats van een formulier dat
  `gh` zou weigeren.

Het formulier begint met wat de branch bevat:

- **Titel en beschrijving** komen uit de commits van de branch. Eén commit levert zijn
  onderwerp en tekst. Meerdere commits leveren een titel die is gemaakt van de
  branchnaam en een lijst met opsommingstekens van de onderwerpen van de commits, de oudste eerst.
- Als de repository een **sjabloon voor pull requests** heeft, is het sjabloon in
  plaats daarvan de beschrijving.
- **Van branch** toont de branch waar de pull request vandaan komt.
- **Basisbranch** is een kiezer met de branches van de remote, met de
  standaardbranch van de repository geselecteerd. Je kunt ook een branchnaam typen; als
  je het leeg laat, wordt de standaardbranch gebruikt.
- **Reviewers**, **Toegewezenen** en **Labels** nemen kommagescheiden waarden, en
  **Als concept maken** opent de pull request als concept.
- Wanneer de branch geen upstream heeft, of erop voorloopt, wordt een selectievakje
  **Branch … eerst naar origin pushen** aangeboden, al aangevinkt, zodat de pull request
  je nieuwste commits bevat.

Het formulier blijft open terwijl `gh` draait. Als het aanmaken mislukt, bewaart het wat je hebt getypt.

## Het toolvenster

Het toolvenster **GitHub** (`M-g p`, of `tool.github`) heeft vier segmenten:

- **Pull requests** en **Issues**, waar een dubbelklik of `Enter` de diff van de pull
  request reviewt of de issue in je browser opent. Het rechtsklikmenu van elke rij
  biedt uitchecken, diff reviewen, openen op GitHub en URL kopiëren.
- **Runs**, met recente workflowruns van GitHub Actions met een statussymbool. Het
  menu van de rij biedt foutlog bekijken, opnieuw uitvoeren, mislukte jobs opnieuw
  uitvoeren, annuleren, openen en URL kopiëren, elk alleen ingeschakeld waar het zinvol
  is voor de status van die run. Een run die op GitHub op goedkeuring wacht (⏸,
  bijvoorbeeld de pull request van iemand die voor het eerst bijdraagt) is geen
  mislukking: hij heeft geen log en hier valt niets opnieuw uit te voeren; open hem
  op GitHub om hem goed te keuren.
- **Meldingen**, je GitHub-meldingen voor deze repository; zie
  [Meldingen](#notifications).

**GitHub: Pull requests tonen** (`github.showPrs`), **GitHub: Issues tonen**
(`github.showIssues`), **GitHub: Workflowruns tonen** (`github.showRuns`) en
**GitHub: Meldingen tonen** (`github.showNotifications`) openen het venster op een
bepaald segment. De rijmenu's openen ook met de Menu-toets,
en de segmentknoppen zijn bereikbaar met Tab. Een draaiend wieltje in de werkbalk is
zichtbaar terwijl `gh` bezig is.

![Het toolvenster GitHub op het segment Runs: de knoppen Pull requests, Issues en Runs, een inforij met de URL van de repository, de branch master en het account adriandeleon, een filterveld, en recente workflowruns, elk met een statussymbool, de naam van de workflow en het onderwerp van de commit](/screenshots/docs/github-tool-window.png "Het toolvenster GitHub: pull requests, issues en workflowruns, rechtstreeks uit gh.")

Het venster is **gebonden aan de repository, niet aan het bestand**, dus het blijft
staan terwijl je van tabblad wisselt, ook naar het tabblad Welkom.

### De inforij

Een rij onder de werkbalk toont waar het venster naar kijkt:

- De **URL van de repository**, zoals `gh` die voor deze map heeft bepaald. Klik erop om
  de repository op GitHub te openen; klik met rechts om de URL te kopiëren. **GitHub:
  Repository openen op GitHub** (`github.openRepository`) en **GitHub: Repository-URL
  kopiëren** (`github.copyRepositoryUrl`) doen hetzelfde vanuit het palet.
  De lijsten en elke run-actie werken op deze repository.
- De **branch** die is uitgecheckt.
- Het **GitHub-account** waarmee `gh` op die host is aangemeld (vereist `gh` 2.81 of
  nieuwer).

### Status, "Van mij" en meer laden

De lijsten met pull requests en issues worden voor één status tegelijk opgehaald. De
statuskiezer in de werkbalk biedt **Open** (de standaard), **Gesloten**, **Samengevoegd**
(alleen pull requests) en **Alle**. **Van mij** (`github.toggleMine`) beperkt de
lijst tot die jij hebt geopend; het geldt voor pull requests en issues samen.
Runs hebben geen van beide, en meldingen hebben alleen de statuskiezer, met
**Ongelezen** (de standaard) en **Alle**. **GitHub: Lijst vernieuwen** (`github.refreshList`)
haalt de getoonde lijst opnieuw op.

Een lijst toont de eerste 50 pull requests, issues of meldingen, of de eerste 30 runs. Als
er meer zijn, staat in de laatste rij *De eerste N worden getoond — meer laden*; die
activeren haalt de volgende reeks op.

### Filteren en toetsen

Alle segmenten delen **één filtervak**. Het zoekt in alles wat een rij toont of in
een tooltip heeft (nummer, titel, auteur, branch, status, labels, en het soort en de
reden van een melding), en een
`#` vooraan is optioneel, dus `42` en `#42` vinden allebei PR 42. Het filter wordt gewist
wanneer je van segment wisselt (een zoekopdracht die je voor pull requests typte,
betekent niets voor runs) en blijft staan na een vernieuwing.

Het filter doorzoekt de rijen die al zijn geladen. Wanneer het daar niets vindt en
GitHub er meer heeft, biedt een rij aan om **op GitHub te zoeken** naar de tekst (pull
requests en issues), wat toont wat GitHub vindt, beschrijvingen inbegrepen. Bij de pull
requests biedt een nummer zoals `#1234` in plaats daarvan aan om die pull request te openen.
Het filter wijzigen gaat terug naar de gewone lijst.

Het venster opent met de focus in het filter en de eerste rij geselecteerd. `C-n` /
`C-p` verplaatsen de selectie **zonder het vak te verlaten**, Down gaat de lijst in (waar
ook gewoon `n` / `p` verplaatsen, omdat de lijst geen tekstinvoer heeft), en Enter opent.

### Vanuit het palet werken op de geselecteerde rij

Deze opdrachten werken op de rij die in het toolvenster is geselecteerd, dus ze kunnen
vanuit het palet worden uitgevoerd of aan toetsen worden gekoppeld:

- **GitHub: Geselecteerde rij openen op GitHub** (`github.openSelected`) opent de
  geselecteerde pull request, issue of run in de browser.
- **GitHub: Geselecteerde pull request beoordelen** (`github.reviewSelectedPr`) en
  **GitHub: Geselecteerde pull request uitchecken** (`github.checkoutSelectedPr`)
  reviewen de geselecteerde pull request of checken hem uit.
- **GitHub: Foutlog van geselecteerde run bekijken** (`github.viewSelectedRunLog`)
  toont de log van de mislukte jobs van de geselecteerde run.
- **GitHub: Jobs van geselecteerde run tonen** (`github.showRunJobs`) en **GitHub:
  Artefacten van geselecteerde run downloaden** (`github.downloadRunArtifacts`) duiken
  in de geselecteerde run; zie [Jobs en artefacten van een run](#a-runs-jobs-and-artifacts).

- **GitHub: Geselecteerde workflowrun opnieuw uitvoeren** (`github.rerunRun`) voert de
  geselecteerde run opnieuw uit. Een run die nog bezig is, moet eerst klaar zijn of worden geannuleerd.
- **GitHub: Mislukte jobs van geselecteerde run opnieuw uitvoeren** (`github.rerunFailedJobs`)
  voert alleen de mislukte jobs van een mislukte run opnieuw uit.
- **GitHub: Geselecteerde workflowrun annuleren** (`github.cancelRun`) annuleert een
  run in de wachtrij of een lopende run, na een vraag: een geannuleerde run kan niet
  worden hervat, alleen opnieuw vanaf het begin worden uitgevoerd.
- **GitHub: URL van geselecteerde rij kopiëren** (`github.copyUrl`) kopieert de GitHub-URL
  van de geselecteerde pull request, issue, run of melding.
- **GitHub: Geselecteerde melding als gelezen markeren** (`github.markNotificationRead`)
  markeert de geselecteerde melding op GitHub als gelezen.

Zonder geselecteerde rij zegt elke opdracht dat en vraagt ze je eerst een rij te selecteren.

## Meldingen

Het segment **Meldingen** toont je GitHub-meldingen voor alleen deze
repository (die van andere repository's blijven op GitHub), de nieuwste eerst. Elke rij
toont een stip als hij ongelezen is, waar de melding over gaat (pull request,
issue, workflowrun of check-suite, release, discussie, commit), de titel, waarom
je hem kreeg (review gevraagd, genoemd, toegewezen, auteur, reactie, CI-activiteit,
statuswijziging, geabonneerd, teamvermelding, …) en hoe lang geleden hij veranderde. De
statuskiezer wisselt tussen **Ongelezen** en **Alle**.

Dubbelklikken of `Enter` opent de melding: een pull request opent zijn reviewtabblad,
zoals zijn rij in Pull requests doet, en al het andere opent op GitHub in je
browser (een workflowrun of check-suite opent de Actions-pagina van de repository).
Een melding openen markeert haar op GitHub als gelezen. Het rijmenu biedt **Als
gelezen markeren**, openen op GitHub en URL kopiëren.

- **GitHub: Geselecteerde melding als gelezen markeren** (`github.markNotificationRead`)
  markeert de geselecteerde rij als gelezen zonder haar te openen.
- **GitHub: Alle meldingen als gelezen markeren** (`github.markAllNotificationsRead`)
  markeert elke melding van deze repository als gelezen en toont ze dan opnieuw.

Meldingen hebben een `gh`-token nodig met de scope `notifications` (of `repo`). Wanneer
het token die mist, zegt het segment dat; voer `gh auth refresh -s notifications` uit
en vernieuw de lijst. Editora peilt niet naar meldingen en toont er geen badge voor:
de lijst wordt opgehaald wanneer je het segment opent of vernieuwt.

Het venster van GitLab heeft op die plaats een segment **Takenlijst**; zie
[GitLab](/docs/gitlab#the-to-do-list).

## Een mislukte CI-run lezen

Dubbelklikken op een mislukte run, of
**GitHub: CI-foutlog bekijken…** (`github.viewRunLog`) uitvoeren, haalt de foutlog van
die run binnen in een tabblad **CI** van de gedeelde console
[Uitvoer](/docs/build-tools), met fouten en waarschuwingen in kleur.

**De stackframes zijn klikbaar.** Een CI-log drukt paden af zoals ze
op de runner bestonden, zoals
`/home/runner/work/your-repo/your-repo/src/main/java/…`, dat niet bestaat op
je machine. Editora koppelt die terug aan je lokale checkout door steeds kortere
achtervoegsels relatief aan de repository te vergelijken, zodat klikken op een frame in
een rode build het bestand op die regel opent.

Logs worden één keer opgehaald, omdat de log van een afgeronde run niet groeit. Een zeer
grote log wordt ingekort tot de laatste 3.000 regels, waar de fout staat, met een
opmerking dat eerdere uitvoer is weggelaten. De knop **Stoppen** van de console stopt `gh`
terwijl een log nog wordt gedownload, en een andere log opvragen doet dat ook.

## Jobs en artefacten van een run

Het rijmenu van een run heeft ook **Jobs tonen…** en **Artefacten downloaden…**, voor
elke run, ongeacht de status.

**Jobs tonen…** (`github.showRunJobs`) toont de jobs van de run met hun status en
hoe lang elke job heeft gedraaid (of *bezig*, *niet gestart*). Kies er een om de
**volledige log** ervan te zien in het tabblad CI, met dezelfde klikbare stackframes en
dezelfde staart van 3.000 regels als een foutlog. Zo kom je bij een job die is
geslaagd. GitHub geeft de log van een job pas als de hele run is voltooid
(`gh run view --log` weigert daarvoor), dus voor een job die nog draait, of een job
van een run die nog bezig is, zegt de statusbalk dat in plaats daarvan; op GitLab wordt de
log van een lopende job getoond zoals hij tot dan toe is.

**Artefacten downloaden…** (`github.downloadRunArtifacts`) toont wat de run heeft
geüpload, met de grootte van elk artefact. Kies er een en kies een map: Editora
downloadt het en pakt het daar uit (`gh run download`) in een map met de naam van het
artefact, en de statusbalk zegt waar. Een artefact waarvan de bewaartermijn is
verstreken, staat in de lijst als *verlopen* en wordt niet gedownload, omdat GitHub de
bestanden ervan niet meer heeft. In een extern project (SSH, WSL of een container) is
Artefacten downloaden nog niet beschikbaar: `gh` draait op de externe host en zou de
bestanden daar opslaan.

De pipelines van GitLab hebben beide ook; zie [GitLab](/docs/gitlab#a-pipelines-jobs-and-artifacts).

## CI-checks in de statusbalk

Wanneer de huidige branch een pull request heeft, toont de statusbalk een compacte
indicator voor checks (een vinkje, een kruis of een cirkel, plus een aantal mislukkingen) die de
pull request bij nummer noemt. Hij verschijnt vanzelf: Editora haalt de checks één keer
per repository en branch op, zonder op een opdracht te wachten. De tooltip geeft de
aantallen geslaagd, mislukt, in behandeling en overgeslagen.

Zolang een check nog in behandeling is, werkt de indicator zichzelf bij. Editora vraagt
het opnieuw na 15 seconden, dan na 30 seconden, 1 minuut en 2 minuten, daarna elke 5
minuten, en stopt na ongeveer twee uur. Een peiling die aan de beurt is terwijl het venster
geen focus heeft, wacht tot het weer focus heeft. Zodra er niets meer in behandeling is,
is er **geen peiling op de achtergrond**; **GitHub: Vernieuwen** haalt de checks opnieuw op.

De indicator vereist `gh` 2.50 of nieuwer.

### De lijst met checks

Klik op de indicator, of voer **GitHub: Checks van pull request tonen**
(`github.showChecks`) uit, om een lijst met de checks van de pull request te openen.
Mislukte checks komen eerst, dan die in behandeling. Elke rij toont de status van de
check, de naam en de workflow, met:

- **Openen**, dat die check op GitHub opent.
- **Foutlog bekijken**, bij een mislukte job van GitHub Actions, dat de log laadt in
  het tabblad **CI** zoals beschreven in [Een mislukte CI-run
  lezen](#reading-a-failed-ci-run). Een check die door een externe dienst is gemeld, heeft geen
  log die `gh` kan ophalen, dus hij biedt alleen de link.

De lijst heeft een eigen knop **Vernieuwen** en is met het toetsenbord te gebruiken (Tab,
Enter, Escape).

Wanneer `gh` de checks niet kan opzoeken (offline, een limiet op het aantal verzoeken,
een geweigerde aanmelding), wordt dat niet opgevat als een teken dat de branch geen pull
request heeft: de indicator houdt wat
hij toonde, de lijst zegt waarom het opzoeken mislukte, en Editora probeert het na een
paar minuten opnieuw (hoogstens drie keer, daarna bij **GitHub: Vernieuwen**). Een nieuwe
poging die aan de beurt is terwijl het venster geen focus heeft, wacht tot het weer focus heeft.

### Wat Editora GitHub uit zichzelf vraagt

Naast de checks roept Editora `gh` in één geval ongevraagd aan. Om te bepalen of
het toolvenster moet worden getoond, controleert het of `gh` is aangemeld en vraagt het,
één keer per repository, aan GitHub of er een open pull request, een open issue of
een workflowrun is. Deze aanroepen op de achtergrond laten het wieltje van het toolvenster niet draaien en
worden niet geschreven in het transcript **GitHub** van de console Uitvoer.

## Het menu Git

**Git ▸ GitHub** is een submenu met de GitHub-opdrachten: het toolvenster en
de segmenten ervan, aanmaken, reviewen, uitchecken en review indienen, de lijst met checks
en de CI-foutlog, de run-acties, **Bestand openen op GitHub**, **URL van geselecteerde
rij kopiëren** en **Vernieuwen**.

## Opdrachten

| Opdracht | Id |
| --- | --- |
| GitHub: Diff van pull request reviewen… | `github.viewPrDiff` |
| GitHub: Review van pull request indienen… | `github.submitReview` |
| GitHub: Pull request uitchecken… | `github.checkoutPr` |
| GitHub: Pull request aanmaken… | `github.createPr` |
| GitHub: Bestand openen op GitHub | `github.openOnGitHub` |
| GitHub: Pull requests tonen | `github.showPrs` |
| GitHub: Issues tonen | `github.showIssues` |
| GitHub: Workflowruns tonen | `github.showRuns` |
| GitHub: Meldingen tonen | `github.showNotifications` |
| GitHub: Geselecteerde melding als gelezen markeren | `github.markNotificationRead` |
| GitHub: Alle meldingen als gelezen markeren | `github.markAllNotificationsRead` |
| GitHub: Checks van pull request tonen | `github.showChecks` |
| GitHub: CI-foutlog bekijken… | `github.viewRunLog` |
| GitHub: Geselecteerde workflowrun opnieuw uitvoeren | `github.rerunRun` |
| GitHub: Mislukte jobs van geselecteerde run opnieuw uitvoeren | `github.rerunFailedJobs` |
| GitHub: Geselecteerde workflowrun annuleren | `github.cancelRun` |
| GitHub: Jobs van geselecteerde run tonen | `github.showRunJobs` |
| GitHub: Artefacten van geselecteerde run downloaden | `github.downloadRunArtifacts` |
| GitHub: URL van geselecteerde rij kopiëren | `github.copyUrl` |
| GitHub: Vernieuwen | `github.refresh` |
| Toolvenster: GitHub | `tool.github` (`M-g p`) |
| GitHub: Ondersteuning in-/uitschakelen | `view.toggleGithub` |

## Beperkingen

De integratie kan alleen wat `gh` kan, inclusief de aanroepen `gh api` ervan. Opmerkingen op bestanden die niet in de diff van de
pull request staan, worden niet ondersteund. Diffs van pull requests worden in hun geheel
opgehaald in plaats van per bestand
(zie [Grote pull requests](#large-pull-requests) voor de uitzondering), en een bestand
zonder tekstwijzigingen, zoals een hernoeming, een wijziging van de modus of een binair
bestand, heeft geen diff om te tonen.

De integratie is ook uitgeschakeld in de [Eenvoudige UI-modus](/docs/workspace), samen met
de andere zwaardere functies.
