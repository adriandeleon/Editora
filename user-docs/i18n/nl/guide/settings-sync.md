---
title: Instellingensynchronisatie
description: "Houd fragmenten, afkortingen, sjablonen, je persoonlijke woordenboek en je sneltoetsen gelijk op elke computer, via een privé-Git-repository van jezelf."
source: 10f8ed2b8623
---

Instellingensynchronisatie houdt vijf soorten persoonlijke gegevens gelijk op
elke computer waarop je Editora gebruikt. De gegevens gaan via een
**Git-repository van jezelf**; er is geen Editora-account en geen
Editora-server. Het staat **standaard uit**.

## Wat wordt gesynchroniseerd

| Gegevens | Bestand in de [configuratiemap](/docs/configuration) |
| --- | --- |
| Fragmenten | `snippets/<language>.json` |
| Afkortingen | `abbreviations.json` |
| Sjablonen | `templates/<id>.json` |
| Persoonlijk woordenboek | `dictionary.txt` |
| Sneltoetsen | deel van `settings.json`; `keybindings.json` in de repository |

Elk van de vijf heeft een eigen schakelaar onder **Wat te synchroniseren**, zodat
je er een kunt weglaten.

Verder wordt niets gesynchroniseerd. Je andere voorkeuren in `settings.json`
(waaronder welk sneltoetsenschema je gebruikt), macro's, thema's, plug-ins en de
sessiestatus blijven op de computer waarop ze zijn gemaakt. De kaart **Wat te
synchroniseren** zegt dat ook.

### Sneltoetsen

**Sneltoetsen** synchroniseert de sneltoetsen die je hebt gewijzigd op de
[pagina Sneltoetsenschema's](/docs/keymaps#rebinding-commands): elke nieuwe toewijzing,
elke sneltoets die je hebt verwijderd en elke herstelactie. Het omvat de
wijzigingen die je in **elk sneltoetsenschema** hebt gemaakt: Editora houdt één
verzameling per sneltoetsenschema bij voor elk systeem, dus een toetscombinatie die
je op een Mac wijzigt, wordt ook op Linux en Windows gewijzigd (Ctrl op het ene
is Cmd op het andere in de sneltoetsenschema's met een macOS-vorm). Een
`keybindings.json` van deze versie wordt niet gelezen door een oudere Editora.

Welk sneltoetsenschema een computer gebruikt, is de eigen keuze van die computer en
wordt niet gesynchroniseerd. Een computer die een ander sneltoetsenschema gebruikt,
houdt bijvoorbeeld je wijzigingen aan het Emacs-sneltoetsenschema bij en gebruikt ze
wanneer je hem overschakelt naar Emacs.

Een sneltoets voor een macro, een externe tool of een uitvoerconfiguratie wordt
gesynchroniseerd zoals elke andere, maar de macro, tool of uitvoerconfiguratie
zelf niet. Op een computer die die niet heeft, doet de sneltoets niets.

## Instellen

Je hebt `git` nodig en een Git-repository die leeg is of al door een andere van
je computers voor synchronisatie wordt gebruikt. Gebruik een **privé**-repository:
fragmenten en sjablonen kunnen privétekst bevatten.

1. Open **Instellingen → Synchronisatie**, of voer
   **Instellingensynchronisatie: Instellen…** (`sync.setup`) uit.
2. Plak de URL van de repository in **Repository**, bijvoorbeeld
   `git@github.com:you/editora-sync.git`, en controleer de **Branch**.
   Wanneer de [GitHub CLI](/docs/github) is geïnstalleerd en aangemeld, vraagt
   **Maken op GitHub…** om een naam, maakt een privérepository en vult de URL
   in.
3. Klik op **Verbinden**.

![De pagina Synchronisatie van het venster Instellingen: een veld voor de URL van de repository, een veld Branch met een knop Verbinden, een rij Status met Niet verbonden en de knoppen Nu synchroniseren en Synchronisatiemap openen, en de eerste schakelaars onder Wat te synchroniseren voor fragmenten, afkortingen, sjablonen en het persoonlijke woordenboek](/screenshots/docs/settings-sync.png "Instellingen → Synchronisatie vóór het verbinden.")

Het veld **Repository** accepteert geen URL met een wachtwoord of token erin
(`https://me:TOKEN@host/…`, of een token gebruikt als gebruikersnaam): het veld
wordt rood, zegt waarom, en er wordt niets opgeslagen. Zo'n URL zou als platte
tekst in je instellingen staan. Meld je in plaats daarvan aan via een Git
credential helper (voor GitHub `gh auth setup-git`), of gebruik een SSH-URL. Een
naam in **Branch** die Git zou weigeren, zoals `a..b`, maakt dat veld op
dezelfde manier rood en wordt niet opgeslagen.

Verbinden bekijkt de repository voordat er iets verandert. Bevat die al
gegevens, dan meldt een dialoogvenster hoeveel items er op deze computer zouden
binnenkomen, hoeveel deze computer zou versturen, en hoeveel er aan beide kanten
verschillen. Door te verbinden wordt aan geen van beide kanten iets verwijderd.
Terwijl het kijkt, stopt **Annuleren** het wachten; aan geen van beide kanten
verandert iets.

Kan Verbinden niet doorgaan (de repository of branch ontbreekt, de repository is
niet bereikbaar, of GitHub meldt een fout), dan zegt de rij **Status** waarom. De
reden blijft daar staan tot je de repository bewerkt, het opnieuw probeert of de
verbinding verbreekt.

Herhaal dezelfde stappen op elke andere computer, met dezelfde URL.
**Verbinding verbreken** stopt het synchroniseren op deze computer en laat de repository
en je lokale bestanden zoals ze zijn.

## Wanneer er wordt gesynchroniseerd

Met **Automatisch synchroniseren** aan synchroniseert Editora:

- een paar seconden na het opstarten,
- ongeveer een halve minuut nadat je een fragment, een afkorting, een sjabloon,
  het woordenboek of een sneltoets wijzigt (een nieuwe toewijzing, een
  herstelactie of een wissel van sneltoetsenschema), en
- met het interval dat op de pagina is ingesteld (standaard 15 minuten), zolang
  een venster van Editora de focus heeft.

**Instellingensynchronisatie: Nu synchroniseren** (`sync.now`) en de knop **Nu
synchroniseren** voeren er op verzoek een uit. Een bestand dat je met de hand
in de configuratiemap bewerkt, wordt bij de volgende geplande synchronisatie
meegenomen.

Terwijl een synchronisatie loopt, stopt **Annuleren** op de pagina
Synchronisatie haar, tot het moment waarop ze de samengevoegde bestanden op deze
computer begint te schrijven. Een geannuleerde synchronisatie verandert hier
niets, en de volgende begint opnieuw. Zodra de bestanden worden geschreven, is
het te laat: de pagina zegt dat en de synchronisatie maakt haar werk af.

De rij **Status** begint met een label:

- groen **Verbonden**, met wanneer er voor het laatst is gesynchroniseerd (*5 min
  geleden gesynchroniseerd*, of *nog niet gesynchroniseerd*);
- oranje **Niet verbonden**: synchronisatie is niet ingesteld of staat uit, een
  andere Editora op dezelfde configuratiemap doet het synchroniseren, of de
  repository was niet bereikbaar en de volgende synchronisatie probeert het
  vanzelf opnieuw;
- rood **Synchronisatie mislukt**: het heeft jou nodig, bijvoorbeeld omdat de
  aanmelding werd geweigerd, de repository er niet is, `git` ontbreekt, of een
  grote verwijdering wacht op **Toch synchroniseren**.

Terwijl een synchronisatie loopt, krijgt het label er *synchroniseren…* bij. De
regel eronder geeft de reden waarom een synchronisatie mislukte, of wat de
laatste deed, bijvoorbeeld "3 ontvangen, 1 verzonden". Wijzigingen die
binnenkomen, worden zonder herstart in elk open venster toegepast.

## Hoe wijzigingen worden samengevoegd

Wijzigingen worden **item voor item** samengevoegd, niet bestand voor bestand:
één fragment, één afkorting, één woord in het woordenboek, één sneltoets. Twee
computers die elk een fragment aan dezelfde taal hebben toegevoegd, krijgen
allebei beide, en twee computers die elk een andere opdracht een nieuwe
sneltoets gaven, houden allebei beide toewijzingen. Een sjabloon wordt als heel
bestand samengevoegd.

Wanneer **hetzelfde item** op twee computers is gewijzigd, houdt de computer die
synchroniseert zijn eigen versie. De andere versie gaat niet verloren: die blijft
in de Git-geschiedenis van de repository. De statusrij noemt de items waarbij
dat gebeurde.

Een bestand dat aan een van beide kanten niet kan worden gelezen, of dat door een
nieuwere Editora is geschreven, blijft aan beide kanten ongemoeid en wordt in de
statusrij genoemd.

Een synchronisatie die meer dan de helft zou verwijderen van een categorie met
tien of meer items, stopt en vraagt het eerst: de pagina Synchronisatie toont
**Toch synchroniseren**. Zo kan een beschadigd bestand op één computer de andere
niet leegmaken.

## Back-ups

Voordat een synchronisatie een bestand in je configuratiemap vervangt of
verwijdert, kopieert ze dat bestand naar `sync/backups/<timestamp>/` in de
configuratiemap. Sneltoetsen die ze vervangt, worden daar opgeslagen als
`keybindings.json`. De laatste tien sets worden
bewaard. **Synchronisatiemap openen** op de pagina Synchronisatie opent de map.

## Inloggegevens en fouten

Editora meldt zich bij de repository aan met **je eigen Git-inloggegevens of
SSH-sleutel**, dezelfde die `git` in een terminal gebruikt, en bewaart zelf
geen.

Wanneer de opgeslagen URL van de repository een wachtwoord of token bevat,
bijvoorbeeld een die met de hand in `settings.json` is gezet, toont de pagina
Synchronisatie een waarschuwing boven de repository met twee knoppen. **Uit URL
verwijderen** slaat de URL op zonder het geheim; de volgende synchronisatie
meldt zich aan met je credential helper of SSH-sleutel, dus stel er eerst een
in. **Voorlopig houden** verbergt de waarschuwing tot Editora opnieuw start.
**Configuratie exporteren…** laat zo'n geheim altijd uit het archief weg.

Met meer dan één account in de [GitHub CLI](/docs/github) (een persoonlijk en
een werkaccount, gewisseld met `gh auth switch`) hangt synchronisatie er niet
van af welk account actief is. Ze zoekt uit welke van je `gh`-accounts de
repository kan lezen, onthoudt de naam van dat account op deze computer, en
meldt zich vanaf dan als dat account aan; de rij **Status** in Instellingen →
Synchronisatie noemt het account. Dit geldt voor een `https://`-repository op
een host waarbij `gh` is aangemeld. Een SSH-URL of een andere credential helper
meldt zich aan zoals je `git` dat doet. Hoe dan ook vraagt Git het token aan
`gh`, en Editora ziet of bewaart het nooit.

Een Git-configuratie die de URL van de repository herschrijft (een
insteadOf-regel, bijvoorbeeld een die HTTPS-URL's van GitHub in SSH-URL's
omzet), heeft geen invloed op synchronisatie: de repository wordt herkend aan de
URL die je hebt ingevoerd.

Een automatische synchronisatie vraagt nooit om een wachtwoord of wachtzin en
opent nooit een dialoogvenster. Mislukt ze, dan verschijnt de reden één keer in
de statusbalk en blijft er een segment **Sync ⚠** staan tot een synchronisatie
slaagt; erop klikken opent Instellingen → Synchronisatie. Een synchronisatie
die je zelf start met Nu synchroniseren, kan je Git credential helper
gebruiken.

Kan een synchronisatie de repository niet bereiken, dan verandert er lokaal
niets en probeert de volgende synchronisatie het opnieuw. Een synchronisatie die
halverwege wordt onderbroken, wordt door de volgende helemaal herhaald.

Wanneer twee processen van Editora één configuratiemap delen (zie
[`--new-instance`](/docs/cli#one-editor-not-two)), synchroniseert alleen het
eerste.

## Opdrachten

| Actie | Opdracht | Standaardtoets |
| --- | --- | --- |
| Instellingen openen op de pagina Synchronisatie | `sync.setup` | (palet) |
| Eén keer synchroniseren | `sync.now` | (palet) |
| Automatisch synchroniseren aan- of uitzetten | `sync.toggleAuto` | (palet) |

## Zie ook

- [Fragmenten en sjablonen](/docs/snippets-templates) en
  [Configuratie](/docs/configuration) beschrijven de bestanden die worden
  gesynchroniseerd.
- [Sneltoetsenschema's en sneltoetsen](/docs/keymaps) beschrijft hoe je een opdracht
  een andere sneltoets geeft.
- **Configuratie exporteren…** maakt een eenmalig archief van de hele
  configuratiemap; zie [Exporteren en terugzetten](/docs/configuration#export-and-reset).
