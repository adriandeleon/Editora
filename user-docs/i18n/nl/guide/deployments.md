---
title: Deployments
description: "Houd een project op deze machine en voer het uit, bouw en debug het op een SSH-host, waarbij wat er is gewijzigd vóór elke run daarheen wordt gekopieerd."
source: 9f595f4f2f43
---

Met een **deployment** werk je aan een project op deze machine en voer je de
programma's ervan uit op een andere: een server met de database, een GPU-machine, of een machine
met het juiste besturingssysteem of de juiste architectuur. De broncode blijft hier, samen
met je taalservers, Git en Lokale geschiedenis. Vóór een run kopieert Editora
wat er in het project is gewijzigd naar een map op een **SSH-host**, en voert dan de
configuratie **daar uit, in die kopie**.

Het is het omgekeerde van een [externe map](/docs/remote), waarbij het project zelf
op de host staat en je het via SFTP bewerkt. Gebruik een externe map als de bestanden
op de host thuishoren. Gebruik een deployment als ze hier thuishoren en alleen het programma
daar moet draaien.

Een deployment gebruikt dezelfde SSH-verbinding, aanmeldingen, hostsleutels en
[toestemming om opdrachten uit te voeren](/docs/remote#allowing-a-host-to-run-commands) als een
externe map. Er wordt niets op de host geïnstalleerd, en deze machine heeft geen
`ssh` of `rsync` nodig.

## Er een instellen

De deployments van een project staan in het venster **Deployments**: **Uitvoeren →
Deployment → Deployments bewerken…** (`deploy.edit`), of **Deployments…** naast
**Uitvoeren op** in het venster Uitvoerconfiguraties. **Toevoegen** maakt er een en **Verwijderen**
verwijdert er een. Elk veld wordt opgeslagen als je het verlaat; er is geen knop Opslaan.

| Veld | Wat het bevat |
| --- | --- |
| **Naam** | Hoe uitvoerconfiguraties en opdrachten ernaar verwijzen. Hernoemen hernoemt het in elke configuratie die het gebruikt. |
| **Host**, **Poort** | De SSH-server. **Van opgeslagen site** vult de host, poort, gebruiker, authenticatie en het sleutelbestand in vanuit een van je [opgeslagen sites](/docs/remote#saved-sites), en de map vanuit het laatste pad van de site als de map nog leeg is. |
| **Gebruiker** | Het account op de host. |
| **Authenticatie**, **Sleutelbestand** | Je standaardsleutels in `~/.ssh`, een specifiek sleutelbestand, of een wachtwoord, zoals bij een [externe map](/docs/remote#authentication). Om een wachtwoord of wachtwoordzin wordt gevraagd als de verbinding opent, en die wordt nooit opgeslagen. |
| **Map op host** | Een absolute map die de kopie bevat, zoals `/home/you/apps/project`. Die wordt bij de eerste deploy aangemaakt als hij ontbreekt. Een map die niet kan worden gebruikt, wordt gemeld terwijl je typt ([zie hieronder](#what-a-deploy-never-does)). |
| **Weglaten** | Patronen voor bestanden die niet moeten worden verzonden, één per regel ([zie hieronder](#what-is-sent)). |
| **Opties** | **Alleen sturen wat Git volgt of zou volgen (.gitignore)**, **Bestanden verwijderen die uit het project zijn verwijderd**, en **Uploaden bij opslaan**. De eerste twee staan aan voor een nieuwe deployment. |

![Het venster Deployments met één deployment, staging: Host staging.example.com, poort 22, Gebruiker ada, automatische authenticatie, Map op host /srv/apps/shelf, een lege lijst Weglaten en de selectievakjes Opties, met de knoppen Nu uitrollen en Sluiten](/screenshots/docs/deployments.png "Een deployment naar een staginghost, ingevuld.")

Deployments horen bij een project op deze machine. In een extern project, of in het
venster Geen project, zeggen de deploymentopdrachten dat je het venster van een lokaal project
moet openen.

## Uitvoeren op een deployment

In het venster **Uitvoerconfiguraties** (`run.editConfigs`) kiest **Uitvoeren op**
waar een configuratie draait: **Deze machine** (de standaard), of een van de
deployments van het project. Kiezers die configuraties opsommen, zoals **Uitvoeren: Uitvoerconfiguratie
uitvoeren…**, tonen het na wat de configuratie start:
*com.example.App · on app-server*.

Als je een configuratie die op een deployment draait **uitvoert**, doet Editora het volgende:

1. Het slaat elk bewerkt bestand van het project op.
2. Het rolt uit: het kopieert wat er is gewijzigd naar de map van de deployment. De console Uitvoeren
   toont de voortgang, en de eerste regel is de samenvatting van de deploy, zoals
   *Uitgerold naar app-server: 3 verzonden, 1 verwijderd, 412 up-to-date*. Stoppen annuleert de
   deploy na het bestand dat op dat moment wordt verzonden.
3. Het voert de [stap vóór het starten](/docs/run-debug#a-step-before-the-launch) van de configuratie uit,
   en daarna het programma, op de host, in de kopie.

Een nieuwe run terwijl een van deze stappen bezig is, wordt geweigerd, en laat de
deploy en het starten zoals ze zijn: Stoppen annuleert ze nog steeds.

Het programma draait zoals het in een [extern project](/docs/run-debug#running-on-a-remote-host) zou draaien:
met de interpreters, JDK, tools en aanmeldomgeving van de host, en met uitvoer,
invoer en Stoppen over dezelfde verbinding. Een script, een werkmap of
een ander pad dat een bestand in het project noemt, wordt omgezet naar dezelfde plek
in de kopie, en een relatief pad is relatief ten opzichte van de map van de deployment. De
**JDK-overschrijving** van de configuratie noemt een map op deze machine, dus die wordt daar niet
gebruikt; stel in plaats daarvan de **JDK-map** voor de host in onder
[Instellingen → Extern → Deze host](/docs/remote#what-runs-on-the-host).

Bestandslinks in de console Uitvoeren, zoals die van een stacktrace, openen de lokale bestanden,
omdat die gelijk zijn aan de kopie. **Opnieuw uitvoeren** rolt opnieuw uit voordat het draait.

### Java op een deployment

Een Java-configuratie wordt **op de host gebouwd**, vanuit de gekopieerde broncode, met
de eigen buildtool van de host:

- **Maven**: de `mvn` van de host compileert het project en geeft het classpath
  (zoals in een extern project, die uit `PATH` in plaats van een `./mvnw`-wrapper).
- **Gradle**: de `./gradlew` van het project als het een wrapper heeft, anders de
  `gradle` van de host.

Een Java-project zonder een van beide kan niet op een deployment draaien, en Uitvoeren zegt dat. Om
een jar uit te voeren die op een andere manier is gebouwd, gebruik je een shellscriptconfiguratie die hem uitvoert.

### Debuggen op een deployment

**Debuggen** op een Java-configuratie rolt uit, bouwt op de host en start het
programma daar onder de debugger, luisterend alleen op de eigen loopback van de host.
Editora tunnelt die poort door de SSH-verbinding en koppelt eraan, zodat
breakpoints, stappen, variabelen en de aanroepstack werken op de lokale bestanden, zoals
in elke [Java-debugsessie](/docs/java#debugging). De tunnel sluit
als het programma eindigt.

Debuggen heeft een Java-bestand van het project nodig dat in een tabblad open is, waarlangs de debugger
werkt. Debuggen op een deployment is alleen voor Java.

## Wat er wordt verzonden

Een deploy verzendt alleen de bestanden waarvan de **inhoud** is gewijzigd sinds de laatste deploy
naar die map. Editora onthoudt, op deze machine, wat elke deploy daar heeft gezet,
en vraagt de host in één opdracht om de bestandsgroottes en -tijden van de map. Zo kost een
deploy waarbij niets is gewijzigd één heen-en-terugreis, en een branchwissel die alleen
de tijden van bestanden heeft aangeraakt, verzendt niets. De bestanden gaan als één gecomprimeerde stroom naar
de `tar` van de host (bestand voor bestand via SFTP als de host geen `tar` heeft), en behouden
hun lokale wijzigingstijden.

Welke bestanden tot het project worden gerekend:

- Met **Alleen sturen wat Git volgt of zou volgen (.gitignore)** aan, en het
  project in een Git-repository, de bestanden die Git volgt plus de nieuwe die het
  niet negeert. Anders elk bestand in de projectmap.
- Sommige mappen en bestanden worden altijd weggelaten: `.git/`, `.hg/`, `.svn/`,
  `.idea/`, `.DS_Store`, `Thumbs.db`, `target/`, `build/`, `out/`, `.gradle/`,
  `node_modules/`, `.venv/`, `venv/`, `__pycache__/`, `*.pyc`, `*.class`,
  `*.hprof`, `*~` en `*.swp`. De host bouwt zijn eigen `target/` of
  `node_modules/`; je lokale worden niet verzonden.
- **Weglaten** voegt eigen patronen toe, geschreven als regels van `.gitignore`:
  `*.log`, `data/`, `/docs/*.pdf`. Een regel `!pattern` verzendt toch een van de altijd weggelaten
  items: `!build/` verzendt de map `build/`.

Geheimen zijn bestanden zoals alle andere: een `.env`, een `http-client.private.env.json`
of een sleutelbestand in het project wordt verzonden tenzij **Weglaten** het noemt, of Git
het negeert terwijl **Alleen sturen wat Git volgt of zou volgen** aan staat.

Met **Bestanden verwijderen die uit het project zijn verwijderd** aan, wordt een bestand dat een deploy op de
host heeft gezet en dat het project niet meer heeft, van de host verwijderd, samen met elke
map die daardoor leeg wordt.

**Uploaden bij opslaan** rolt uit telkens als je een bestand van het project opslaat, kort
na het opslaan, zonder iets uit te voeren. Een deployment waarvan de upload mislukt, wordt niet
bij elke opslag opnieuw geprobeerd; de volgende deploy die slaagt, zet het weer aan.

## Wat een deploy nooit doet

Een deploy gaat zorgvuldig om met bestanden die hij daar niet heeft gezet:

- **Hij verwijdert alleen de eigen bestanden van Editora.** Een bestand wordt alleen verwijderd als een deploy
  het heeft verzonden, het project het niet meer heeft, en de kopie op de host nog steeds de
  verzonden kopie is. Build-uitvoer, logs, uploads en alles wat de host verder heeft gemaakt, worden nooit
  verwijderd.
- **Hij vraagt het voordat hij een bestand vervangt dat op de host is gewijzigd.** Als een bestand dat een deploy
  heeft verzonden sindsdien op de host is gewijzigd, toont **Gewijzigd op de host** het en biedt
  **Overschrijven** met het bestand van het project, **Die van de host behouden**, of Annuleren aan.
  Een bestand dat je behoudt, wordt onthouden als dat van de host: latere deploys laten het met rust, en
  verwijderen het nooit, terwijl het bestand van het project blijft zoals het was. Bewerk het in het
  project en de volgende deploy vraagt het opnieuw. Als de host het bestand kwijtraakt, wordt het opnieuw
  verzonden.
- **Een eerste deploy naar een map die al bestanden heeft, vraagt het eerst.** Als de
  map bestanden bevat die het project zou vervangen, toont **Map niet leeg** ze
  en gaat **Vervangen** door. Bestanden die al gelijk zijn, blijven zoals ze
  zijn, zonder ze opnieuw te verzenden.
- **Hij weigert een map die te breed is.** De map moet absoluut zijn, en
  mag niet `/` zijn, een systeemmap zoals `/usr`, `/etc`, `/var` of `/tmp`, de
  thuismap van het account, of een map daarboven. Kies een eigen map daaronder,
  zoals `~/apps/project`.

## Opdrachten

Ze staan allemaal in **Uitvoeren → Deployment**. Elk werkt op de deployment van de
configuratie die in de werkbalk is geselecteerd, of op de enige deployment van het project, en
vraagt anders welke.

| Actie | Opdracht |
| --- | --- |
| Nu uitrollen: de kopie bijwerken zonder iets uit te voeren | `deploy.now` |
| Vergelijken met uitgerold: het actieve bestand naast de kopie op de host, in de [diffviewer](/docs/diff-merge) | `deploy.compare` |
| Terminal openen in deployment: een [Terminal](/docs/terminal)-tabblad op de host, in de map van de deployment | `deploy.terminal` |
| Deployments bewerken… | `deploy.edit` |

Het venster Deployments heeft een eigen knop **Nu uitrollen** voor de deployment
die daar is geselecteerd.

## Ze delen

Deployments worden bewaard bij de uitvoerconfiguraties van het project, op deze machine.
**Configuraties naar project exporteren** (`run.exportConfigs`) schrijft ze naar
`.editora/run-configurations.json` samen met de configuraties, en
**Importeren** (`run.importConfigs`) haalt ze terug, zoals beschreven in
[Delen met je team](/docs/run-debug#sharing-them-with-your-team). Een
deployment bevat geen wachtwoord of wachtwoordzin, alleen de host, gebruiker, authenticatiemethode,
 het pad van het sleutelbestand en de map. Het pad van het sleutelbestand is dat van deze computer, dus
controleer [wat het bestand bevat](/docs/run-debug#what-the-file-holds) voordat je
het commit.

## Wat de host nodig heeft

- Een **OpenSSH**- of **dropbear**-server, op Linux of macOS, met een POSIX-aanmeldshell,
  zoals voor [externe opdrachten](/docs/remote#hosts-it-works-with). Windows-hosts
  worden niet ondersteund.
- **`sh`**, **`find`** en **`tar`**, plus `gzip` om de stroom te comprimeren.
  GNU-, BSD- en BusyBox-versies werken allemaal. Zonder `tar` worden bestanden één voor
  één via SFTP verzonden.
- Toestemming om opdrachten uit te voeren. De eerste deploy naar een host die je niet hebt toegestaan,
  vraagt één keer **Opdrachten uitvoeren op** de host, zoals een externe map doet. **Opdrachten op de
  externe host uitvoeren** in Instellingen → Extern moet aan staan; zolang het
  uit staat, kan er niets worden uitgerold.
- Voor Java een JDK en Maven of Gradle (een Gradle-wrapper in het project is
  genoeg).
