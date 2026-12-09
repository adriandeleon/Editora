---
title: GitLab (alfa)
description: "Merge requests, issues en pipelines via je eigen glab CLI: reviewen, uitchecken, aanmaken, goedkeuren, reageren en mislukte jobs lezen."
source: 228a9646f752
---

> **Alfa.** De GitLab-integratie is nieuw en heeft nog ruwe randjes. Ze staat **standaard
> uit**: zet haar aan in **Instellingen → Versiebeheer → GitLab** (gemarkeerd als
> *Alfa*) of met **GitLab: Ondersteuning in-/uitschakelen** (`view.toggleGitlab`).

Editora praat met GitLab via de [`glab` CLI](https://gitlab.com/gitlab-org/cli)
die je al hebt geïnstalleerd en waarmee je bent aangemeld. **Editora komt nooit aan een token.** Het
roept `glab` aan, zoals de [GitHub-integratie](/docs/github) dat met `gh` doet, dus
gitlab.com en zelfbeheerde GitLab-instanties werken allebei, zonder eigen
hostconfiguratie.

Het werkt zoals de GitHub-integratie, met de woorden van GitLab: een **merge request**
waar GitHub een pull request heeft, een **pipeline** waar GitHub een workflowrun heeft,
en de **jobs** van de head-pipeline waar GitHub checks heeft. Alles wat hieronder niet
wordt beschreven, werkt zoals de [GitHub-pagina](/docs/github) zegt.

Zodra het aan staat, blijft het onzichtbaar totdat al deze voorwaarden kloppen:

1. [Git-ondersteuning](/docs/git) staat aan.
2. `glab` staat in je `PATH` (of de locatie ervan is ingesteld in **glab-opdracht / pad** op
   de pagina van Instellingen, of met **GitLab: glab-opdracht instellen…**, `gitlab.setCommand`).
3. `glab` is aangemeld (`glab auth status`).
4. Een van de remotes van de repository wijst naar een GitLab-host: een host met `gitlab`
   in zijn naam, of elke host waarop `glab` een account heeft.
5. De repository heeft een open merge request, een open issue of een pipeline.

Als een van deze niet klopt, verschijnen het toolvenster GitLab en de indicator in de
statusbalk niet, en meldt elke opdracht de reden.

## Aanmelden

Authenticatie gebeurt buiten de editor. Voer uit:

```bash
glab auth login
```

Voeg voor een zelfbeheerde instantie `--hostname gitlab.example.com` toe. Voer daarna
**GitLab: Vernieuwen** (`gitlab.refresh`) uit, of gebruik gewoon een willekeurige GitLab-opdracht: een
opdracht die merkt dat `glab` ontbreekt of is afgemeld, controleert het opnieuw.

## Het toolvenster GitLab

**Toolvenster: GitLab** (`tool.gitlab`) opent een venster zoals dat van GitHub, met
vier segmenten:

- **Merge requests**: dubbelklikken (of **Diff reviewen**) opent de merge request in
  een reviewtabblad; **Uitchecken** voert `glab mr checkout` uit.
- **Issues**: opent in de browser.
- **Runs** (de pipelines): **Foutlog bekijken** drukt de log van de mislukte jobs van de pipeline af
  (niet die welke mogen mislukken) in het tabblad CI van de console Uitvoer; **Mislukte
  jobs opnieuw uitvoeren** voert de mislukte en geannuleerde jobs ervan opnieuw uit; **Opnieuw uitvoeren** start een nieuwe
  pipeline op dezelfde branch of tag; **Run annuleren** vraagt het eerst. Een pipeline
  die op een handmatige job wacht, wordt getoond als wachtend; hij wordt op GitLab gestart.
- **Takenlijst**: je GitLab-taken voor dit project; zie
  [De takenlijst](#the-to-do-list).

Het statusfilter, **Van mij** (de merge requests en issues die jij hebt geopend), het
filtervak, het zoeken op GitLab daarvan, en **meer laden** werken zoals op GitHub.

## De takenlijst

Het segment **Takenlijst** (**GitLab: Takenlijst tonen**,
`gitlab.showNotifications`, ook in Git ▸ GitLab) is de tegenhanger in GitLab van de
meldingen van GitHub. Het toont je taken voor alleen dit project
(`glab api todos?project_id=:id`), de nieuwste eerst; die van andere projecten blijven
op GitLab. Elke rij toont een stip zolang de taak openstaat, waar ze over gaat
(merge request, issue, commit, epic, design, alert, …), de titel, waarom ze is
gemaakt (review gevraagd, toegewezen, genoemd, aan jou gericht, pipeline mislukt,
goedkeuring vereist, kan niet worden samengevoegd, door jou toegevoegd, …) en hoe lang geleden ze
veranderde. De statuskiezer wisselt tussen **Openstaand** en **Alle**, dat ook
de taken toont die al gedaan zijn.

Dubbelklikken of `Enter` opent de taak: een merge request opent zijn reviewtabblad, zoals
zijn rij in Merge requests doet, en al het andere opent op GitLab in je
browser. Een openstaande taak openen markeert haar op GitLab als gedaan. Het rijmenu biedt
**Als gedaan markeren**, openen op GitLab en URL kopiëren.

- **GitLab: Geselecteerde taak als gedaan markeren** (`gitlab.markNotificationRead`)
  markeert de geselecteerde taak als gedaan zonder haar te openen.
- **GitLab: Alle taken van dit project als gedaan markeren**
  (`gitlab.markAllNotificationsRead`) markeert de openstaande taken van dit project als gedaan,
  één voor één, en toont ze dan opnieuw. GitLabs eigen "alles als gedaan markeren" zou
  ook de taken van elk ander project als gedaan markeren, dus dat wordt niet gebruikt. Een taak die
  binnenkomt terwijl dit loopt, blijft openstaan.

De takenlijst heeft een `glab`-token nodig met de scope `api`. Wanneer GitLab het token
weigert vanwege de scope, zegt het segment dat; meld je opnieuw aan met `glab auth login`
met zo'n token. Elke andere weigering (een project dat je niet kunt zien, een geblokkeerd
account) wordt getoond zoals GitLab haar geeft. Editora peilt niet naar taken en toont er geen badge voor.

## Jobs en artefacten van een pipeline

Het rijmenu van een pipeline heeft ook **Jobs tonen…** en **Artefacten downloaden…**, voor
elke pipeline, ongeacht de status. Ze staan in het palet als **GitLab: Jobs van
geselecteerde pipeline tonen** (`gitlab.showRunJobs`) en **GitLab: Artefacten van
geselecteerde pipeline downloaden** (`gitlab.downloadRunArtifacts`).

**Jobs tonen…** toont de jobs van de pipeline, elk met zijn stage, zijn status en hoe
lang hij heeft gedraaid (of *bezig*, *niet gestart*). Kies er een om de **volledige log** ervan te zien in
het tabblad CI, zoals die op dat moment is, met dezelfde klikbare stackframes en
staart van 3.000 regels als een foutlog. Zo kom je bij een job die is geslaagd, of bij een job van
een pipeline die nog bezig is. Een job die opnieuw is geprobeerd, wordt één keer getoond, als zijn laatste poging.

**Artefacten downloaden…** toont de jobs van de pipeline die een artefactenarchief hebben bewaard,
elk genoemd naar zijn job en getoond met de grootte van het archief. Kies er een en kies een
map: Editora downloadt het archief van die job
(`glab api projects/:fullpath/jobs/<id>/artifacts`) en pakt het daar uit, in een map met
de naam van de job, en de statusbalk zegt waar. Het archief wordt opgehaald via het id
van de job, dus het is altijd de job van deze pipeline, niet de nieuwste met die naam op
de branch. Een archief met een item dat buiten die map zou belanden (een
`../`-pad, een absoluut pad, of een pad via een symbolische link) wordt in zijn
geheel geweigerd, en er wordt niets uitgepakt. Een archief waarvan de vervaldatum is verstreken, staat in de lijst als
*verlopen* en wordt niet gedownload, omdat GitLab de bestanden ervan niet meer heeft.

## Een merge request reviewen

Het reviewtabblad toont de beschrijving en de gewijzigde bestanden van de merge request,
gelezen via de GitLab-API. **Review indienen…** biedt **Opmerking** en **Goedkeuren** (GitLab
heeft geen review "wijzigingen aanvragen" die een API-client kan versturen). Een review vanuit het tabblad
is vastgezet op de head-commit die het laadde: regelopmerkingen die je als concept in de
bestandsdiffs ervan hebt geschreven, worden als diffdiscussies op die regels verstuurd, dan de opmerking, dan de
goedkeuring, die GitLab weigert als er intussen nieuwe commits zijn gepusht. Wanneer de
head is verplaatst voordat je indient, wordt er niets verstuurd en zegt de statusregel dat je moet
vernieuwen.

Diffdiscussies die al op de merge request staan, worden op hun regels gemarkeerd, met
**Antwoorden** en **Oplossen** / **Heropenen**. Een discussie die op een eerdere head is geplaatst,
staat in de lijst als verouderd, met haar oorspronkelijke regel.

GitLab houdt geen markering "bekeken" per gebruiker bij die `glab` kan lezen, dus het reviewtabblad
heeft geen vakjes **Bekeken** en geen link **Wijzigingen sinds je laatste review**.

## Pipelinestatus in de statusbalk

Op een branch met een open merge request toont de statusbalk de jobs van de
head-pipeline ervan, samengevat zoals op GitHub (✓, ✗ of ○ met de aantallen), en peilt hij
zolang er een in behandeling is. Merge requests worden geschreven zoals GitLab ze schrijft
(`!12`), hier en overal elders in Editora. Klik erop (of voer **GitLab: Checks van merge request tonen** uit,
`gitlab.showChecks`) voor de lijst met jobs, met een link naar elke job en de log van een
mislukte job.

## Een merge request aanmaken

**GitLab: Merge request aanmaken…** (`gitlab.createPr`) opent hetzelfde formulier als op
GitHub, ingevuld uit de commits van de branch en het standaardsjabloon van het project
(`.gitlab/merge_request_templates/Default.md`). De doelbranch, concept,
reviewers, toegewezenen en labels gaan naar `glab mr create`; de beschrijving gaat via
de standaardinvoer.

## Openen op GitLab

**GitLab: Bestand openen op GitLab** (`gitlab.openOnGitLab`) opent het actieve bestand op
de regel van de cursor op de huidige branch.

## Bekende beperkingen van de alfa

- De teksten in andere talen dan het Engels zijn aangepast van die voor GitHub en moeten
  nog door een moedertaalspreker worden nagekeken.
- Een merge request in een project waarvan de instantie via een niet-standaardpoort wordt
  bereikt, wordt gereviewd via de remote die `glab` kiest, niet via het eigen
  adres van de merge request.
- Een GitLab-instantie die onder een subpad is geïnstalleerd (`example.com/gitlab/…`), wordt
  nog niet ondersteund voor reviews.
