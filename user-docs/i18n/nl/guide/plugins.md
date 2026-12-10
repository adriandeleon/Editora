---
title: Plug-ins
description: "Installeer plug-ins uit het register, herstel er een die niet werkt, en schrijf je eigen om Editora uit te breiden."
source: 0f1f04b1462d
---

Editora kan worden uitgebreid met **plug-ins**, die opdrachten, sneltoetsen,
toolvensters, items in het editormenu en segmenten in de statusbalk toevoegen.
Bekijk de [plug-incatalogus](/plugins) voor wat er is, of schrijf je eigen.

> Plug-ins zijn in **bèta**: de API is stabiel genoeg om op te bouwen, en een plug-in blijft werken over
> releases heen, maar verwacht van release tot release nieuwe uitbreidingspunten. Plug-ins staan
> **standaard uit** en draaien met volledige toegang (geen sandbox). Installeer alleen plug-ins die je vertrouwt.

## Installeren

1. Schakel plug-ins in via **Instellingen → Plug-ins** (of **Beeld: Plug-ins in-/uitschakelen**,
   `view.togglePlugins`). In de Eenvoudige UI-modus staan plug-ins uit.
2. **Plug-ins zoeken…** (of de opdracht `plugins.browse`) installeert uit het
   officiële register; **Installeren vanuit bestand…** (`plugins.installFromDisk`)
   installeert een lokale `.zip`. Beide knoppen zijn grijs zolang plug-ins uit staan. De
   lijst met plug-ins opent in het hoofdvenster: het venster Instellingen gaat opzij
   als ze verschijnt en komt terug op de pagina Plug-ins als ze sluit.
3. Lees het dialoogvenster **Plug-in inschakelen?**, dat opsomt wat de plug-in zal doen
   (zie [Wat het toestemmingsvenster toont](#what-the-consent-dialog-shows)), en
   kies **Inschakelen**. Er verandert niets in je map met plug-ins voordat je dat doet: als
   je annuleert, wordt er niets geïnstalleerd.
4. Start Editora opnieuw om hem te laden.

Je kunt ook zelf een map van een plug-in naar `plugins/<id>/` in je configuratiemap
kopiëren, op **Plug-ins opnieuw laden** klikken en hem aanvinken (achter hetzelfde dialoogvenster).

![Instellingen op de pagina Plug-ins: Plug-ins inschakelen aan, de sectie Geïnstalleerde plug-ins met Plug-ins opnieuw laden en de map met plug-ins, de knoppen Plug-ins zoeken en Installeren vanuit bestand, en de Registry-URL](/screenshots/docs/settings-plugins.png "Instellingen → Plug-ins met plug-ins ingeschakeld en nog geen enkele geïnstalleerd.")

Zoeken markeert elk item van het register: **Installeren**, **Geïnstalleerd**, **Update
beschikbaar** (met de versie die je hebt), **Nieuwere versie geïnstalleerd**,
**Vereist plug-in-API** *N* (grijs, niet te installeren tot Editora is bijgewerkt), of **Verouderd**
met de reden van het register. Voor het downloaden vraagt Editora of het moet
**installeren**, **bijwerken** (oude → nieuwe versie), **opnieuw installeren** of **downgraden**,
en vergelijkt het versies volgens semver: `1.10` is nieuwer dan `1.9`, `rc10` nieuwer dan
`rc2`, een pre-release ouder dan zijn release, en een `v` vooraan en `+build`-metadata
worden genegeerd. Bij een item uit een ander register dan het ingebouwde noemt de vraag
dat register, en met **Een ondertekend register vereisen** uit zegt de
vraag het wanneer het register niet met de vertrouwde sleutel is ondertekend.

Geïnstalleerde plug-ins staan in je configuratiemap onder `plugins/<id>/`, waarbij de
mapnaam de id van de plug-in is, en welke zijn ingeschakeld wordt bijgehouden in
`plugins.json`.

![De lijst Plug-ins zoeken boven de editor: een filterveld en de plug-ins van het register, elk met zijn versie, Installeren, uitgever en beschrijving, zoals Example Plugin, Lorem Ipsum, Text Tools, Insert Tools, Scratchpad en Format Runner](/screenshots/docs/plugin-browse.png "Plug-ins zoeken: de plug-ins van het officiële register.")

### Bijwerken en verwijderen

Een update vervangt de map van de plug-in maar behoudt `plugins/<id>/data/`, waar een
plug-in zijn eigen bestanden bewaart. Als je een update afslaat, blijft de versie die je had
geïnstalleerd, en ingeschakeld als hij dat was.

Als een andere plug-in de id opgeeft van een die je hebt geïnstalleerd, vraagt Editora
eerst *A* **vervangen door** *B*?: hij zou de plaats van die plug-in innemen, met de
gegevens die die opsloeg.

**Verwijderen** op een rij verwijdert de plug-in van die rij, na een vraag met de naam
van de plug-in en, als hij gegevens heeft opgeslagen, de melding dat die ook verdwijnen. Zijn `plugin.json` wordt als
laatste verwijderd, zodat een map die niet helemaal kan worden verwijderd nog in de lijst staat en
opnieuw kan worden verwijderd.

Vanaf het toetsenbord kiezen **Plug-ins: Plug-in inschakelen…**, **Plug-ins: Plug-in uitschakelen…**
en **Plug-ins: Plug-in verwijderen…** in het opdrachtpalet een plug-in en doen ze
wat het selectievakje en **Verwijderen** van zijn rij doen.

Configuratie exporteren laat de gegevens die plug-ins opsloegen weg, tenzij je
**De door plug-ins opgeslagen gegevens opnemen** aanvinkt (dat wordt alleen gevraagd als een plug-in gegevens
heeft opgeslagen). De gegevensmap van een plug-in kan tokens, sleutels of notities bevatten, dus laat het uit
bij een export die je gaat delen. De tijdelijke installatiemappen van het installatieprogramma worden nooit
geëxporteerd.

### Na een update van Editora

Geïnstalleerde plug-ins blijven werken als Editora wordt bijgewerkt: hun mappen, instellingen en je toestemming
blijven zoals ze waren. Een plug-in laadt alleen niet meer als hij een nieuwere plug-in-API nodig heeft dan je Editora
heeft; zijn rij zegt dan "vereist plug-in-API N", en Editora bijwerken brengt hem terug.

### Wanneer wijzigingen ingaan

Plug-ins worden één keer geladen, bij het starten, en elk venster van een sessie draait de
plug-ins die bij het opstarten zijn geladen, ook vensters die je later opent. Een plug-in
installeren, bijwerken, in- of uitschakelen of verwijderen gaat in bij de volgende
start. De jar van een draaiende plug-in blijft open, dus de update of verwijdering ervan wordt bij
de volgende start toegepast, voordat er iets laadt.

De [talen en taalservers](#languages-and-language-servers) van een plug-in
zijn de uitzondering: die volgen meteen, in elk venster. De plug-in inschakelen of installeren
geeft open bestanden met zijn extensies zijn taal en start zijn server als die
nodig is; hem uitschakelen of verwijderen maakt ze weer platte tekst (of de eigen taal van
Editora) en stopt zijn server. Een update die op een herstart wacht, houdt de
talen van de draaiende versie tot dan.

Elke rij in **Geïnstalleerde plug-ins** zegt wat een herstart zal veranderen, met een
knop **Nu herstarten** ernaast:

- **Herstart om toe te passen**: een plug-in die je aan of uit hebt gezet.
- **Versie** *N* **draait na een herstart**: een update die wacht om de
  draaiende versie te vervangen.
- **Verwijderd zodra Editora opnieuw start**: een draaiende plug-in die je hebt verwijderd.
- **Gewijzigd sinds je hem inschakelde: vink hem aan om te zien wat hij nu doet**: zie
  [Beveiliging](#security). Deze rij heeft geen Nu herstarten; vink hem aan om opnieuw akkoord te gaan.

### De pagina in Instellingen

**Instellingen → Plug-ins** heeft drie delen:

- De waarschuwing dat plug-ins met volledige toegang draaien, **Plug-ins inschakelen**, en een opmerking
  dat wijzigingen na een herstart ingaan.
- **Geïnstalleerde plug-ins**: **Plug-ins opnieuw laden**, de map met plug-ins, en één rij per
  plug-in met zijn selectievakje, versie, id, **Verwijderen**, een eventuele wachtende herstart en
  een eventueel probleem. Een plug-in waarvan `plugin.json` niet kan worden gelezen, staat in de lijst met de
  reden (en de regel en kolom waar het lezen stopte, als die bekend zijn) en kan niet
  worden aangevinkt; de eigen tekst van de parser staat eronder. Een taal of taalserver
  van de plug-in die niet kon worden gebruikt (een grammatica die niet te lezen is, een pad
  buiten zijn map, een taal die een andere plug-in eerst brengt) wordt ook onder zijn
  rij genoemd, en in het Berichtenlog; zijn andere talen en bijdragen laden gewoon.
  Onder een plug-in die bestanden decoreert, zet **Decoraties tonen** zijn
  kleuren, markeringen en problemen uit (en weer aan) zonder de plug-in
  uit te zetten. Rijen zijn grijs zolang **Plug-ins inschakelen** uit staat.
- **Zoeken en installeren**: **Plug-ins zoeken…**, **Installeren vanuit bestand…**, de
  **Registry-URL** en **Een ondertekend register vereisen**.

Het resultaat van zoeken of een installatie die hier is gestart, staat onder de knoppen, en
ook in de statusbalk. Installatie- en registerfouten zijn zinnen in jouw
taal, in een dialoogvenster met de titel **Plug-ins**; een plug-in die niet start, of
waarvan de hoofdklasse ontbreekt, wordt gemeld in het Berichtenlog en op zijn rij.

## Beveiliging

Plug-ins draaien niet in een sandbox: een ingeschakelde plug-in draait met dezelfde toegang tot je
bestanden en systeem als Editora zelf. Wat Editora controleert, is waar een plug-in
vandaan komt, en dat je ermee hebt ingestemd.

- **Ondertekend register.** De `index.json` van het register wordt gecontroleerd tegen een
  openbare Ed25519-sleutel die met Editora wordt meegeleverd. **Een ondertekend register vereisen**
  (Instellingen → Plug-ins, standaard aan; **Plug-ins: Handtekening vereisen in-/uitschakelen**,
  `plugins.toggleRequireSignature`) blokkeert zoeken en installeren uit een
  register waarvan de handtekening ontbreekt of niet klopt. Een `.zip` die je
  vanuit een bestand installeert, wordt niet gecontroleerd. Een eigen register
  (`plugins.setRegistryUrl`) kan niet met die sleutel worden ondertekend, dus als je er een gebruikt,
  moet je de vereiste uitzetten.
- **Checksum.** Een plug-in die uit het register is gedownload, moet overeenkomen met de SHA-256
  die in de index staat, en moet de plug-in en versie zijn die zijn item noemt. Het
  register en de downloads ervan zijn alleen HTTPS. Het veld **Registry-URL** en
  **Plug-ins: Register-URL instellen…** accepteren alleen een `https://`-adres: al het andere
  wordt geweigerd (het veld wordt rood), en het register dat in gebruik is, blijft. Een `.zip`
  die vanuit een bestand is geïnstalleerd, heeft geen checksum om mee te vergelijken. Het lezen van een registerindex stopt
  na een minuut en het lezen van een download na vijf minuten, zodat een server die
  blijft hangen de installatie niet kan laten vastlopen; een archief van meer dan 128 MB wordt geweigerd, en een
  gekozen bestand van die grootte wordt geweigerd voordat het wordt gelezen.
- **Installaties in een tussenmap.** Een archief wordt uitgepakt in een tijdelijke map naast de
  plug-ins, en er verandert niets in `plugins/` tot je hebt gezien wat het doet
  en **Inschakelen** hebt gekozen. Tijdelijke mappen die een crash achterliet, worden bij het
  starten verwijderd. Een installatie over een map van een plug-in die een link naar een map elders is
  (een plug-in die je ontwikkelt), wordt geweigerd.
- **Toestemming.** Voordat een plug-in wordt ingeschakeld, somt een dialoogvenster op wat hij kan doen. Elke
  plug-in heeft zijn eigen schakelaar, en een plug-in waarvan de mogelijkheden niet kunnen worden
  getoond, blijft uitgeschakeld.
- **Toestemming hoort bij de map.** De id van een plug-in is de naam van zijn map. Een
  map waarvan `plugin.json` een andere id opgeeft, staat in de lijst met een fout ("hernoem
  de map naar …") en laadt nooit, zodat een tweede map niet kan draaien onder de
  toestemming die is gegeven aan de plug-in waarvan hij de id kopieerde.
- **Toestemming hoort bij wat je is getoond.** `plugins.json` bewaart bij elke toestemming een
  vingerafdruk van wat er is getoond: de hoofdklasse, de namen van
  de jars, elke opdracht, elke toetscombinatie, en elke taal en taalserver (de
  opdracht en talen ervan), maar niet de naam of versie. Een plug-in
  waarvan de opsomming afwijkt van waarmee je hebt ingestemd (een update die code, een
  opdracht, een toetscombinatie, een taal of een server toevoegt), laadt niet; zijn rij zegt **Gewijzigd sinds je hem
  inschakelde**, en hem aanvinken toont de nieuwe opsomming. Een release die alleen zijn
  versie verandert, behoudt je toestemming. Items van plug-ins waarvan de map weg is, worden
  bij het starten verwijderd, zodat een verouderde toestemming niet geldt voor wat later onder die
  naam verschijnt.
- **Agents.** MCP-clients kunnen geen plug-ins aanzetten, de vereiste van een ondertekend
  register niet wijzigen, het register niet instellen, en geen plug-ins installeren of verwijderen; zie
  [MCP-server](/docs/mcp#security).

Een geldige handtekening vertelt je wie het register heeft gepubliceerd. Ze maakt een
plug-in niet veilig.

### Wat het toestemmingsvenster toont

Het dialoogvenster somt op:

- of de plug-in uitvoerbare code draait: zijn **hoofdklasse** en **elke jar**
  die hij laadt;
- elke **externe opdracht**, met de titel, de exacte argumenten (nooit
  ingekort) en de map waarin ze draait;
- elke **toetscombinatie** die hij toewijst, in de notatie van je sneltoetsenschema, met de opdracht die ze
  vervangt of de sneltoets die ze verwijdert, ook toetscombinaties voor andere sneltoetsenschema's en
  de combinaties die gelden voor elk sneltoetsenschema zonder eigen combinaties. Een toetscombinatie die
  een groep sneltoetsen van meerdere toetsen verbergt (zoals `C-c C-h` die `C-c C-h p` verbergt)
  of die nooit kan werken omdat een kortere combinatie eerst wordt uitgevoerd (zoals
  `C-c C-e` als `C-c` Kopiëren is), zegt dat;
- elke **taalserver**, met zijn exacte opdrachtregel en de talen die hij
  bedient: een server is een programma, gestart als je een bestand in een van zijn talen opent;
- elke **taal**, met de extensies, bestandsnamen en het grammaticabestand. Een grammatica
  is data, geen code;
- of hij fragmenten of bestandssjablonen toevoegt.

Tekst uit het manifest wordt geëscaped (regeleinden, tabs, besturings- en
bidirectionele tekens worden getoond, niet uitgevoerd), namen en titels worden
ingekort als ze lang zijn, de
lijst scrolt binnen een vak van vaste hoogte, en **Annuleren** is de standaardknop.

![Het dialoogvenster Word Count 1.2.0 inschakelen?: Deze plug-in zal externe opdrachten uitvoeren, met de titel en de exacte argumenten van de opdracht, sneltoetsen opnieuw toewijzen, C-c w aan de opdracht van de plug-in in plaats van Beeld: Verborgen tekens in-/uitschakelen, en fragmenten toevoegen; een opmerking dat plug-ins met volledige toegang draaien, en Annuleren, de standaard, en Inschakelen](/screenshots/docs/plugin-consent.png "Het toestemmingsvenster van een plug-in met een opdracht, een toetscombinatie en fragmenten.")

## Wat een plug-in kan doen

Een plug-in kan:

- **Opdrachten registreren** (ze verschijnen in het palet, met de toetscombinaties die eraan zijn toegewezen) en
  er **toetsen aan toewijzen**.
- **Een toolvenster toevoegen** (links / rechts / onder) met een eigen UI. Zijn schakelaar
  heet **Toolvenster:** gevolgd door de titel van het venster.
- **Items aan het rechtsklikmenu van de editor toevoegen**, in een eigen groep van het menu, en
  **segmenten in de statusbalk**, die met het toetsenbord bereikbaar zijn en hun
  plug-in in de tooltip noemen.
- **Fragmenten en bestandssjablonen meeleveren** die worden samengevoegd met de ingebouwde sets. Het
  item van een plug-in gaat voor een meegeleverd item met dezelfde naam of id, en je eigen
  gaat voor allebei.
- **Externe tools uitvoeren** (formatters, taakrunners) via een subproces. Wat een
  opgegeven opdracht afdrukt, verschijnt in de statusbalk en het Berichtenlog.
- **Een taal meebrengen**: een TextMate-grammatica met de extensies, commentaartekens
  en inspringing, en een taalserver ervoor, zoals je dat kunt met
  [je eigen talen](/docs/languages#languages-of-your-own) en
  [servers](/docs/lsp#language-servers-of-your-own). Zie
  [Talen en taalservers](#languages-and-language-servers).
- **Bestanden decoreren** terwijl je typt: woorden kleuren als sleutelwoorden, types of strings,
  een bereik in een themakleur zetten, problemen melden (onderstreept, op de
  scrollbalk en in **Problemen**, met de naam van de plug-in als bron), notities
  inline toevoegen, en markeringen in de marge zetten waarop je kunt klikken. Ze volgen
  de tekst terwijl je bewerkt en worden berekend buiten je typen om. De kleuren van een taalserver
  winnen van die van een plug-in waar beide hetzelfde woord kleuren. Een
  plug-in waarvan de decoraties meer dan tien seconden duren, wordt in de statusbalk genoemd,
  en wordt niet opnieuw gevraagd tot hij klaar is.

De opdrachten en toolvensters van een plug-in staan altijd in zijn eigen namespace: hun id's
zijn `plugin.<id>.<name>`, zodat een plug-in geen ingebouwde opdracht of die van
een andere plug-in kan vervangen. Een opdracht die zonder titel is geregistreerd, toont de naam van de plug-in.
Een opdracht, menu-item of statussegment dat faalt, wordt gemeld met de naam van de
plug-in.

Je eigen sneltoetsen winnen altijd van die van een plug-in. Een toetscombinatie die een plug-in
van een andere opdracht overneemt, wordt in de statusbalk genoemd wanneer de plug-in laadt.

## Een plug-in schrijven

Een plug-in is een map met een manifest `plugin.json` plus, optioneel, een Java-jar
en de mappen `snippets/` / `templates/`. De eenvoudigste plug-ins zijn puur
**declaratief** (opdrachten die een shellopdracht uitvoeren, sneltoetsen, mappen met bestanden);
rijkere implementeren de interface `Plugin` tegen de geëxporteerde
API `com.editora.plugin`.

De `id` van het manifest moet, als die is opgegeven, de naam van de map zijn: ASCII-letters,
cijfers, `-`, `_` en `.`, beginnend met een letter of cijfer, niet eindigend op een punt,
en geen Windows-apparaatnaam zoals `con` of `com1`. Zijn `keymap` wijst
toetscombinaties toe in elk sneltoetsenschema; `keymaps` geeft de combinaties voor één sneltoetsenschema
(`emacs`, `cua`, `vscode`, `intellij` of `sublime`), die **in plaats van**
`keymap` worden gebruikt zolang dat sneltoetsenschema actief is:

```json
{
  "keymap": { "C-M-S-e": "insertStamp" },
  "keymaps": { "emacs": { "C-c C-x s": "insertStamp" } }
}
```

Een kale opdrachtnaam (`insertStamp`) is de eigen opdracht van de plug-in; een id met punten is
een ingebouwde. Toetscombinaties betekenen per sneltoetsenschema iets anders (`C-c` kopieert in CUA maar
begint een prefix in Emacs), dus één platte lijst past zelden bij alle.

### Talen en taalservers

Een plug-in brengt talen mee met `"languages"` en taalservers met
`"languageServers"` in zijn `plugin.json`, waarbij elk item wordt geschreven zoals in
[`languages.json`](/docs/languages#languages-of-your-own) en
[`language-servers.json`](/docs/lsp#language-servers-of-your-own). Er is geen code
nodig:

```json
{
  "id": "gemtext",
  "name": "Gemtext",
  "version": "1.0.0",
  "languages": [
    {
      "id": "gemtext",
      "name": "Gemtext",
      "grammar": "grammars/gemtext.tmLanguage.json",
      "extensions": ["gmi", "gemini"],
      "indentation": "none"
    }
  ],
  "languageServers": [
    { "id": "gemini-ls", "command": ["bin/gemini-ls", "--stdio"], "languages": ["gemtext"] }
  ]
}
```

- Een `grammar` is een pad binnen de map van de plug-in. Een absoluut pad, een `..`
  en een link die uit de map leidt, worden geweigerd.
- De `command` van een server is een programma in je `PATH` (`"zls"`), een pad ernaartoe
  (`"/usr/bin/zls"`), of een dat de plug-in meelevert, als pad relatief aan zijn map
  (`"bin/gemini-ls"`), dat erbinnen moet blijven.
- Een plug-in voegt talen toe; hij kan die van Editora niet vervangen. Zijn taal mag niet
  de id of de grammaticascope van een taal van Editora nemen, en geen extensie of bestandsnaam
  die Editora aan een andere taal geeft, en zijn server mag geen taal nemen die een van
  de servers van Editora bedient.
- Je eigen items winnen: een taal, extensie, bestandsnaam of server-id van jou
  vervangt die van de plug-in. Van twee plug-ins die dezelfde taal-id,
  extensie, bestandsnaam of server meebrengen, krijgt de eerste op plug-in-id hem, en de rij
  van de andere zegt dat.
- Een grammaticascope hoort bij één taal: een taal van een plug-in waarvan de grammatica de
  scope heeft van een van je eigen talen, of van een eerdere plug-in, wordt weggelaten, en
  zijn rij zegt dat.
- Oudere versies van Editora negeren deze velden: zo'n plug-in laadt daar zonder zijn
  talen. Ze hebben geen nieuwere `apiVersion` nodig.

[`examples/gemtext-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/gemtext-plugin) in de repository
is een plug-in met één grammatica en verder niets.

De `start` van een Java-plug-in draait op de JavaFX-thread terwijl elk venster opent, dus hij
moet snel terugkeren. Editora meet de tijd: een die 250 ms of langer duurt, wordt genoemd in
het Berichtenlog, op zijn rij in Instellingen en in de Doctor. Als `start` een uitzondering gooit, wordt wat
hij had toegevoegd (opdrachten, toetscombinaties, toolvensters, menu-items, statussegmenten)
teruggedraaid en wordt zijn `stop` aangeroepen. Aanroepen van de plug-in-API horen op de JavaFX-thread:
vanaf een andere thread wordt een schrijfactie eraan doorgegeven en gooit een leesactie een uitzondering.

`activeEditor()` geeft de buffer terug die actief is op het moment van de aanroep, en blijft
daarbij: een formatter die op een werkthread klaar is, schrijft in het bestand waarin hij
begon, nooit in het tabblad dat dan toevallig vooraan staat. Zodra dat tabblad is
gesloten, leest het als leeg en negeert het schrijfacties; vraag opnieuw naar het huidige tabblad.
`caretLine()` telt ook in een ingeperkte buffer vanaf het begin van het bestand.

Begin met de **[Example Plugin](https://github.com/adriandeleon/editora-plugins/tree/main/plugins/example)**,
die elk uitbreidingspunt gebruikt. De kopie in de repository van Editora
([`examples/example-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/example-plugin))
wijst Ctrl+Alt+Shift+E en Ctrl+Alt+Shift+Y toe, toetscombinaties die in elk
sneltoetsenschema vrij zijn. Lees de volledige handleiding voor auteurs in
[`docs/plugins.md`](https://github.com/adriandeleon/Editora/blob/master/docs/plugins.md).

## Publiceren

Het officiële register is
[adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins),
een samengestelde `index.json` plus de broncode van elke plug-in en een downloadbare `.zip`
(bij installatie gecontroleerd met sha-256). Open daar een pull request om de jouwe toe te voegen. De
`id` en `version` van elk item moeten overeenkomen met de `plugin.json` in het archief.

Een plug-in uit het register waarvan de functie naar Editora is verhuisd, wordt met pensioen gestuurd: een geïnstalleerde kopie
wordt bij het opstarten verwijderd en zijn id wordt nooit meer getoond, geïnstalleerd of geladen.
Tot nu toe met pensioen:

- de GnuPG-plug-in (`gpg-tools`), omdat
  [versleutelde bestanden](/docs/encrypted-files) ingebouwd zijn; het gpg-pad en de laatste
  ontvanger blijven bewaard;
- de plug-in Markdown TOC (`markdown-toc`), omdat **Markdown: Inhoudsopgave invoegen/bijwerken**
  (`markdown.toc`) ingebouwd is; die had niets te bewaren.

## Probleemoplossing

### Een plug-in doet niets

Kijk eerst naar zijn rij in **Instellingen → Plug-ins**. Een plug-in die niet is geladen,
zegt daar waarom: zijn `plugin.json` kon niet worden gelezen, zijn hoofdklasse werd niet
gevonden, hij kon niet starten, of hij is gewijzigd sinds je hem inschakelde. Een rij die zegt
dat een herstart iets zal veranderen, betekent dat de plug-in die je ziet nog niet degene is die
draait. De sectie **Plug-ins** van de Doctor (**Beeld: Doctor**) somt de
plug-ins op die niet konden laden of starten, en een plug-in die niet start, wordt ook
genoemd in het Berichtenlog.

### De toetscombinatie van een plug-in doet niets

Je eigen sneltoetsen winnen van die van een plug-in, dus een sneltoets van jou op dezelfde
toetscombinatie overschaduwt hem. Een plug-in kan ook toetscombinaties geven voor één sneltoetsenschema (zie
[Een plug-in schrijven](#writing-a-plugin)), die in een ander sneltoetsenschema niets doen.
Een toetscombinatie van meerdere toetsen waarvan de eerste toets in je sneltoetsenschema een opdracht uitvoert, werkt nooit:
`C-c C-e` doet niets in een sneltoetsenschema waar `C-c` Kopiëren is. Het toestemmingsvenster
en de statusbalk zeggen dat wanneer de plug-in hem toewijst. De opdracht staat hoe dan ook nog in
het palet.

### Als een plug-in het opstarten breekt

Start Editora met [`--disable-plugins`](/docs/cli#flags) om voor die sessie geen enkele plug-in te
laden; er wordt niets opgeslagen, en Instellingen → Plug-ins en de Doctor zeggen dat de optie
aan staat. Zet de plug-in dan uit of verwijder hem, en start opnieuw. **Nu herstarten** vanuit
die sessie start Editora zonder de optie.

De sectie **Plug-ins** van de Doctor toont hoeveel plug-ins draaien en hoeveel er
geïnstalleerd zijn, en heeft een rij voor elke plug-in die niet kon laden, niet kon starten
of traag startte, met een link naar Instellingen → Plug-ins.
