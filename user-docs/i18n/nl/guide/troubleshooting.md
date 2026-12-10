---
title: Probleemoplossing
description: "Een geblokkeerde eerste start, externe tools vinden, Doctor, plug-ins die falen, het applicatielog, herstellen na een crash, prestaties en de configuratie terugzetten."
source: d44e5e5c7c4e
---

## Een startprogramma wordt bij de eerste start geblokkeerd

Het Windows-installatieprogramma is niet ondertekend, dus Windows houdt het tegen totdat je het toestaat. Dit
hoef je maar één keer te doen.

- **Windows**: wanneer je de gedownloade `.msi` uitvoert, toont SmartScreen *Windows
  heeft uw pc beschermd*. Klik op **Meer informatie** en dan op **Toch uitvoeren**. Het installatieprogramma
  installeert Editora voor alle gebruikers van de computer, dus Windows vraagt daarna om
  beheerdersrechten, en de prompt noemt de uitgever *Onbekend*.
  Eenmaal geïnstalleerd start Editora zonder deze prompts.
- **macOS**: de app is ondertekend en door Apple genotariseerd. De eerste keer dat je hem opent,
  vraagt macOS één keer of je een app die van internet is gedownload wilt openen;
  klik op **Open**.

Om te controleren of een download degene is die de release-workflow heeft gebouwd, zie
[Een download controleren](/docs/getting-started#checking-a-download).

## Externe tools worden niet gevonden

Taalservers, debugadapters, `git`, `mmdc` en de bestandsrunner zijn
externe programma's die Editora start. Een app die vanuit de GUI wordt gestart, erft een uitgeklede
`PATH` waarin vaak de mappen van Homebrew, npm en versiebeheerders ontbreken, dus een
tool die in je terminal werkt, kan in de app "niet gevonden" lijken.

Editora bouwt de `PATH` opnieuw op uit je login-shell plus de gebruikelijke installatielocaties voordat het iets start, wat de meeste opstellingen herstelt (inclusief
de bin-mappen per versie van nvm/fnm/asdf). Een Python-omgeving die je hebt geactiveerd voordat je
Editora startte (`$VIRTUAL_ENV`, `$CONDA_PREFIX`), blijft vooraan in die `PATH` staan.
[Doctor](#doctor) toont de opdracht die elke functie heeft gevonden, of dat er geen is gevonden.
Als een tool nog steeds niet wordt gevonden:

- Stel het absolute pad ervan in op de betreffende pagina van Instellingen (LSP, Debugging, Mermaid).
- Controleer of hij draait vanuit een gewone login-shell, want dat is de `PATH` die Editora leest.
- Op Windows bestaat er geen login-shell-conventie, dus stel daar bij voorkeur absolute paden in.

## Doctor

**Beeld: Doctor** (`view.doctor`, in het menu Tools) opent een gezondheidsrapport
op een volledig tabblad over elke externe opdracht waar de functies van Editora op leunen: of elke tool
geïnstalleerd is, welke versie, en of Editora naar de juiste kopie kijkt,
met een oplossing **Installeren…**, **Inschakelen** of **Instellingen…** op de rijen die er een nodig hebben.
Begin daar wanneer iets dat zou moeten werken het niet doet, en gebruik **Rapport kopiëren** om
het hele rapport in een bugrapport te plakken. Elke rij en knop wordt beschreven in
[Doctor](/docs/doctor).

### Bijwerken… voor servers die ouder zijn dan die van Editora

Een server of tool die Editora installeert op de release waarmee het is getest, krijgt een
knop **Bijwerken…** in Doctor wanneer je kopie ouder is. Zie
[Bijwerken… voor servers die ouder zijn dan die van Editora](/docs/doctor#update-for-servers-older-than-editoras).

## Een taalserver start maar doet niets

De statusbalk toont een segment **LSP: \<server\>**, met wat de server aan het
doen is (**· start**, **· bezig**, **· indexeert**, **· reageert niet**, **· gestopt**), en een
laadbalk terwijl hij initialiseert. **· indexeert** is normaal na Java-werkruimte opschonen of bij de eerste keer
openen: een groot Java-project kan enkele minuten nodig hebben om te indexeren, en zoekopdrachten en verwijzingen wachten daarop. *LSP: Serverlog tonen…* (`lsp.showServerLog`)
toont wat hij heeft gezegd, wat meestal het probleem noemt. Als hij nooit tot rust komt,
start hem dan opnieuw met *LSP: Server opnieuw starten…* (`lsp.restartServer`), of alle servers
met *LSP: Taalservers opnieuw starten* (`lsp.restartServers`). Specifiek voor Java kan een verouderd `jdtls`-proces van een
vorige run de werkruimtevergrendeling vasthouden; dat de laadbalk verdwijnt, is het teken
dat de handshake is voltooid. Een server die start maar daarna zijn verzoeken laat mislukken, wordt
gemeld in de statusbalk (`lemminx-maven: internal error on hover — see the
log`), gestopt na drie mislukkingen op rij, en als waarschuwing getoond in Doctor,
met **Installeren…** voor een server die Editora installeert;
de server voor Maven `pom.xml` waarvan in de map jars ontbreken, wordt als
*onvolledig* gemeld in Instellingen → LSP en Doctor, en **Installeren…** ervan herstelt hem.

Een server waarvan de verzoeken twee keer op rij een time-out krijgen, wordt één keer gemeld, met zijn
naam: *Reageert niet: zijn verzoeken lopen af. Voer “Server opnieuw starten…” uit om hem opnieuw
te starten.* Wanneer hij weer antwoordt, zegt de statusbalk *Reageert weer*.
Time-outs tellen niet mee terwijl de server bezig is: terwijl jdtls nog
een project importeert, of terwijl een server meldt dat er werk loopt. Verzoeken die zijn verstuurd voordat
de server klaar was met starten, tellen ook niet mee.

**Document opmaken** zegt waarom het niets heeft veranderd. *Al opgemaakt* betekent dat de
server antwoordde zonder bewerkingen, of met bewerkingen die samen niets veranderen
(bijvoorbeeld een HTML-pagina die al eindigt zoals de EditorConfig-instelling
`insert_final_newline` vraagt); er blijft geen stap voor ongedaan maken achter. Anders zegt het *Opmaken mislukt: de
taalserver antwoordde niet op tijd*, *Opmaken mislukt: de taalserver stopte
voordat hij antwoordde*, of *Opmaken mislukt:* met de eigen fout van de server.

## Java toont fouten bij elke import, of een server start nooit

In een map die je niet [vertrouwt](/docs/trusted-folders), worden taalservers die de build van het project zouden uitvoeren om het te laden, tegengehouden. jdtls van
Java start zonder de Maven- of Gradle-build, dus de dependencies van het project
en andere modules worden niet opgelost; de servers voor Kotlin, Scala, Rust, Ruby, C# en Clojure
starten helemaal niet. Het bestand meldt dat, met **Map vertrouwen**. De map
vertrouwen start de server opnieuw met de build. Zie
[Servers die de build van een project laden](/docs/lsp#servers-that-load-a-projects-build).

## JavaScript in een HTML-pagina vult niets aan

Als aanvullen na `document.` in een `<script>` niets aanbiedt en er geen
hulp bij parameters is, kan de HTML-server de bibliotheken van TypeScript niet vinden (het log ervan
zegt *Unable to load library*). Dat gebeurt met een kopie van
vscode-langservers-extracted die los met npm is geïnstalleerd, zoals met
`npm install -g`. De eerste HTML-pagina die een venster opent, meldt dat in een banner, en
de HTML-rij van Doctor ook: klik op **Bijwerken** in een van beide, of op **Installeren…** op de
HTML-kaart in Instellingen → LSP, om Editora's eigen kopie te installeren, en laat de HTML-opdracht
leeg zodat die wordt gebruikt. Zie
[Installeren](/docs/html-language-server#installing-it).

## Taalservers gebruiken de verkeerde Node.js

De Node.js die is gekozen op de kaart **Node.js** onder **Instellingen → Buildtools**
draait elke taalserver die met npm is geïnstalleerd, niet alleen die van TypeScript: de
servers voor HTML, CSS, JSON, YAML en Bash, Pyright en de andere. Leeg gelaten
draaien ze op de `node` in de `PATH`. De `.nvmrc` of `.node-version` van een project
verandert daar niets aan, dus een oude Node.js die voor het project is vastgepind, kan ze niet kapotmaken;
alleen de TypeScript-server volgt het versiebestand van het project (van nvm), zoals
[Uitvoeren](/docs/javascript-typescript#running) dat doet. Een serverrij die zou waarschuwen voor
een ontbrekende Node.js, doet dat niet wanneer die instelling er een noemt die bestaat.

Installeren gebruikt de npm naast die Node.js wanneer die er is, dus met npm geïnstalleerde
servers worden geïnstalleerd, zelfs als er niets in de `PATH` staat. Een server die met
`npm install -g` in die Node.js is geïnstalleerd (Bash, YAML, Pyright en de andere npm-servers),
wordt in zijn map gevonden, zelfs als die map niet in de
`PATH` staat: Instellingen, Doctor en de installatiecontrole van de banner kijken daar na de
`PATH`. Als npm is ingesteld om globale pakketten ergens anders neer te zetten, mislukt Installeren
en zegt het waar ze terecht zijn gekomen: *npm heeft het geïnstalleerd, maar Editora vindt
yaml-language-server niet; npm heeft het in …/bin gezet. Voeg die map toe aan PATH, of kies
de Node.js daar in Instellingen → Buildtools → Node.js, en probeer het opnieuw*.

De rij **Vereisten voor het installatieprogramma** van Doctor telt die Node.js en de npm ernaast
ook mee, dus een machine zonder `node` of `npm` in de `PATH` wordt niet gemeld als een machine waar
ze ontbreken; ze worden vermeld als *npm, node (uit Instellingen → Buildtools →
Node.js)*.

## TypeScript-functies staan uit of tonen onterechte fouten

JavaScript en TypeScript hebben een TypeScript met een `tsserver` nodig, en Editora
installeert een eigen exemplaar: **Installeren…** op de kaart TypeScript / JavaScript in
**Instellingen → LSP** zet typescript-language-server 5.3.0 en TypeScript 5.9.3
in de configuratiemap van Editora, niet in je globale npm-map. Installeer geen
nieuwere TypeScript globaal om de server te repareren:

- **TypeScript 6** laat `@types/node` en de andere geïnstalleerde `@types`-pakketten
  weg tenzij een tsconfig ze noemt. Node.js-code toont dan onterechte fouten
  zoals *Cannot find name 'process'*, en JavaScript toont bij hover de API's van Node als
  `any`. De rij TypeScript / JavaScript van Doctor en de regel **TypeScript** van de kaart
  waarschuwen: *TypeScript 6.0.3: laat @types-pakketten weg*.
- **TypeScript 7** heeft geen `tsserver`, dus de server kan niet starten. De statusbalk zegt *JavaScript- en TypeScript-functies staan uit: TypeScript 7.0.2 heeft geen
  tsserver*, en ook de rij van Doctor waarschuwt.

Klik in beide gevallen op **Bijwerken…** op de rij van Doctor, of op **Installeren…** op de kaart.
Editora's eigen TypeScript wordt dan gebruikt, zelfs door een server die je zelf hebt geïnstalleerd,
behalve in een vertrouwde map die een eigen exemplaar heeft. Welke TypeScript draait, en in
welke volgorde, staat onder [TypeScript en JavaScript](/docs/javascript-typescript#language-server).

Wanneer de statusbalk zegt *het enige TypeScript hier is dat van deze map zelf, en
de map wordt niet vertrouwd*, vertrouw dan de map met *Project: Instellingen van dit
project vertrouwen* (`lsp.trustProjectSettings`) of installeer Editora's eigen
TypeScript.

## Te veel open bestanden in een groot JavaScript-project

In een groot JavaScript- of TypeScript-project kan de TypeScript-server door zijn
bestandswatchers heen raken: hij bewaakt elke `node_modules`-map die hij leest. Op Linux
verschijnt dit als *too many open files*, of als een bereikte limiet voor bestandswatchers, en wijzigingen
op schijf bereiken de server dan mogelijk niet meer. Editora kan geen watch-opties doorgeven aan
`tsserver`, dus stel ze in het project in. Voeg dit toe aan `tsconfig.json` (of
`jsconfig.json`):

```json
"watchOptions": {
  "excludeDirectories": ["**/node_modules"]
}
```

Of verhoog de limiet van het systeem, bijvoorbeeld met
`sudo sysctl fs.inotify.max_user_watches=524288`, en zet
`fs.inotify.max_user_watches=524288` in een bestand onder `/etc/sysctl.d/` om het
te behouden. Voer daarna **LSP: Taalservers opnieuw starten** uit.

## Python-imports worden als fouten getoond

`Import "requests" could not be resolved` bij een pakket dat je hebt geïnstalleerd,
betekent dat Pyright naar een andere Python kijkt dan die waarin het pakket staat.

- Kijk naar het interpreter-item in de statusbalk, bijvoorbeeld
  `Python 3.13.5 (PATH)`. `(PATH)` betekent dat er geen projectomgeving is gevonden.
- Klik erop, of voer **Python: Interpreter selecteren** (`python.selectInterpreter`) uit,
  en kies de omgeving van het project, of **Bladeren…** naar de
  `python` van de omgeving. De server pikt de wijziging meteen op. De statusbalk toont de
  interpreter waarmee Pyright analyseert.
- Een `.venv` die is gemaakt nadat het project werd geopend, en pakketten die zijn toegevoegd met
  `pip install`, bereiken Pyright binnen een paar seconden. Het is niet nodig om
  de server opnieuw te starten.
- Een map met een eigen `pyproject.toml`, `setup.py`, `setup.cfg` of
  `pyrightconfig.json` krijgt een eigen Pyright, die de `.venv` van die map gebruikt.
  Een lid van een uv-werkruimte gebruikt de `.venv` van zijn werkruimte, met of zonder geopend
  project.
- Een omgeving met een andere naam dan `.venv`, `venv`, `env` of `.env`, of
  een omgeving buiten het project, wordt niet vanzelf gevonden: kies hem één keer, en het project
  onthoudt hem.
- Een `pyrightconfig.json` of een sectie `[tool.pyright]` die `venv` instelt, wint binnen Pyright
  van de keuze.
- De rij **Python-interpreter** van Doctor toont dezelfde interpreter, de versie ervan
  en waarom hij is gekozen. **Instellingen…** ervan opent de Python-kaart op
  **Instellingen → LSP**, waar de terugvalinterpreter wordt ingesteld.

Zie [de Python-interpreter](/docs/python#the-python-interpreter).

## Document opmaken in Python verandert niets

Document opmaken op een Python-bestand voert Ruff of Black uit, eerst uit de omgeving van het
project, dan uit je `PATH`. Wanneer het de tekst ongemoeid laat, zegt de
statusbalk waarom:

- **Geen Python-opmaakprogramma gevonden**: installeer `ruff` of `black` in de omgeving van het
  project of in je `PATH`.
- **drukte niets af, dus de tekst is ongewijzigd gelaten**: het opmaakprogramma heeft het
  bestand overgeslagen, meestal omdat het overeenkomt met de instelling `force-exclude` van Black of Ruff.
- **het resultaat is groter dan 10 MB**: de uitvoer is afgekapt, dus die wordt niet
  toegepast.
- **Vergroot de buffer om op te maken**: de buffer is beperkt (narrowing).
- **Ruff en Black kunnen nog geen bestand op een andere machine opmaken**: het bestand staat op
  een externe host, in WSL of in een container. Een Python-taalserver die
  opmaakt, maakt het nog steeds op.

Een alleen-lezen bestand wordt ook niet opgemaakt, en de statusbalk meldt dat.

## De tools van een project draaien niet in zijn container

De tools van een project [draaien in een container](/docs/remote#tools-in-a-container) alleen
wanneer aan al deze voorwaarden is voldaan:

- **Opdrachten op de externe host uitvoeren** staat aan in Instellingen → Extern.
- De container draait, en een van zijn bind mounts dekt de projectmap. Een dev container wordt alleen gevonden wanneer de projectmap zelf een
  map `.devcontainer` of een bestand `.devcontainer.json` heeft.
- Je hebt die container toegestaan. **Niet nu** geldt tot je Editora opnieuw start, en
  hetzelfde geldt voor teruggaan met *Containers: Tools van dit project hier uitvoeren*. De
  container kiezen met *Containers: Tools van dit project in een container uitvoeren…*
  staat hem meteen toe.

Editora zoekt naar een dev container wanneer het project opent en wanneer het venster ervan
weer naar voren komt, hooguit elke 30 seconden, dus een container die in de tussentijd is gestart, wordt
opgepikt zodra je terugschakelt naar het venster. Als de kiezer zegt dat er geen containers
draaien, controleer dan of de **Container-engine** in Instellingen → Extern de
engine noemt die je gebruikt (`docker` of `podman`) en of die je container in een
terminal toont.

Een debugsessie die haar poort in de container of WSL-distributie niet kan bereiken,
heeft daarin `nc`, `bash` of `python3` nodig; zie
[Poorten en debuggers](/docs/remote#ports-and-debuggers).

## Een WSL-project mist wijzigingen van buitenaf

Windows kan geen map op de share `\\wsl.localhost` bewaken. Editora bewaakt een
WSL-project vanuit de distributie, maar alleen zolang de
[tools van het project daar draaien](/docs/remote#tools-in-wsl-windows). Sta de distributie toe
wanneer daarom wordt gevraagd, en installeer `inotify-tools` erin om wijzigingen meteen te zien
in plaats van binnen een paar seconden. Zie
[Wijzigingen van buitenaf in WSL](/docs/remote#outside-changes-in-wsl).

## Shellscripts tonen geen problemen of worden niet opgemaakt

De Bash-taalserver heeft twee hulpprogramma's nodig: **ShellCheck** voor
diagnostiek en **shfmt** voor Document opmaken. Zonder die programma's lijkt een script
foutloos en verandert Document opmaken niets. Een banner boven het script meldt dat,
met **Installeren**, en de kaart **Bash / Shell** in **Instellingen → LSP** en
Doctor tonen of elk ervan is gevonden. Installeer ze met de knoppen Installeren…
daar, of met **Installeren: ShellCheck en shfmt** (`install.shellTools`) in het
palet. Als je **Linten met ShellCheck** of **Opmaken met shfmt** hebt uitgezet op
de kaart Bash / Shell, zet het dan weer aan. Zie [ShellCheck en shfmt](/docs/shell#shellcheck-and-shfmt).

Als ShellCheck draait maar een `.shellcheckrc` negeert, staat het bestand waarschijnlijk in een
submap van het project; ShellCheck leest het alleen uit de projectmap of
hoger. Zie [Waar ShellCheck .shellcheckrc vindt](/docs/shell#where-shellcheck-finds-shellcheckrc).

Een script waarvan de ShellCheck-problemen lijken te ontbreken, terwijl andere scripts
de hunne wel tonen, kan een zsh-script zijn: ShellCheck kan zsh niet controleren, en de probleemteller zegt **Niet gecontroleerd**. Een `PKGBUILD` toont bewust geen SC2034 of SC2154.

De eigen waarschuwingen van de server, zoals een hulpprogramma dat hij niet kon vinden, staan in het
Applicatielog (zie hieronder).

## Java-debuggen start niet of past wijzigingen niet toe

Wanneer de statusregel van het venster Debuggen *Niet gestart: de import is mislukt* toont, kon de
Java-taalserver het Maven- of Gradle-project niet importeren, dus is er niets
gebouwd of gestart. De Debug-console toont de fouten van de import. Herstel het
buildbestand en debug opnieuw. Wanneer de fouten een Java-versie noemen, kies dan
een andere **Standaard-JDK** in **Instellingen → Buildtools**.

*Niet gestart: de build is mislukt* betekent dat het project compileerfouten heeft; de
Debug-console toont ze, met een link naar elke regel.

Wanneer opslaan tijdens een sessie zegt *Codewijzigingen niet toegepast: het programma draait op
Java N, maar de code is gebouwd voor Java M*, draait het programma op een andere JDK
dan die waarvoor de taalserver bouwt. Kies de JDK van het programma als
**Standaard-JDK**, of start de debugsessie opnieuw. Zie
[Buildtools](/docs/build-tools) voor op welke JDK een programma draait.

## Een plug-in doet niets of houdt het starten van Editora tegen

De rij van een plug-in in **Instellingen → Plug-ins** zegt waarom hij niet is geladen of gestart, en
[`--disable-plugins`](/docs/cli#flags) start Editora zonder enige plug-in. Zie
[Plug-ins: Probleemoplossing](/docs/plugins#troubleshooting).

## Fouten zien in een verpakte build

Een verpakte app heeft geen zichtbare console. Editora vangt zijn logging en niet-afgevangen
exceptions op in een **Applicatielog**. Dat is het eigen log van Editora, niet de uitvoer
van een programma dat je debugt; die staat in de Debug-console.

- Open het met **Instellingen → Geavanceerd → Applicatielog tonen…** of
  **Beeld: Applicatielog** (`view.debugLog`).
- Het wordt ook gespiegeld naar `editora-session.log` in je configuratiemap, zodat het
  een crash overleeft voor een bugrapport. De vorige sessie houdt haar bestand als
  `editora-session.prev.log`, zodat Editora na een crash opnieuw openen het log
  dat de crash vastlegde niet wist. Geen van beide bestanden gaat mee in een configuratie-export.

Het **berichtenlog** (klik op het bericht in de statusbalk, of `view.messageLog`) bewaart een
geschiedenis per sessie van de vluchtige berichten in de statusbalk. Het contextmenu van een bericht
heeft **Kopiëren** (*Berichtenlog: Kopiëren*, `messageLog.copySelected`); Ctrl+C (⌘C),
of de kopieercombinatie van je sneltoetsenschema (`M-w` in Emacs), kopieert ook. Esc, of de
annuleercombinatie van je sneltoetsenschema (`C-g` in Emacs), sluit het. *Berichtenlog: Wissen* maakt het leeg.

## Een probleem melden

**Help → Een probleem melden…** (`help.reportProblem`, ook een knop in het venster
Applicatielog) stelt een bugrapport op uit het Applicatielog van deze sessie en de
vorige. Het vermeldt ook de versie van Editora, de Java waarop het draait, je besturingssysteem en je plug-ins, en sluit dat blok af met één regel *Settings:* die zegt hoe
Editora is ingesteld: het thema, de taal, het sneltoetsenschema, de zoom van de interface, de
lettergrootte, welke balken zichtbaar zijn en welke functies aan staan (taalservers,
debuggen, Git, plug-ins, AI enzovoort). Die regel bevat geen pad, adres of
sleutel. Voordat je het ziet, vervangt Editora wat er privé uitziet:
paden in je thuismap, je gebruikersnaam, e-mailadressen, inloggegevens in URL's,
authenticatieheaders en waarden die op tokens lijken. Het venster zegt hoeveel het
heeft vervangen.

Het rapport wordt getoond, en je kunt het bewerken, voordat er iets je computer verlaat.
Editora verstuurt zelf niets:

- **GitHub-issue openen** kopieert het rapport en opent een nieuw issue in je browser
  waarin het al is ingevuld. Een rapport dat te lang is voor de link, blijft in plaats daarvan op je klembord
  staan, zodat je het in het vak *Problem report* van het issue kunt plakken. Beschrijf wat er
  gebeurde en dien het issue daarna zelf in.
- **Kopiëren** en **Opslaan…** zijn er voor elke andere manier om het te versturen.

Het issue is openbaar, dus lees het rapport eerst en verwijder alles wat je
liever niet deelt.

Wanneer Editora niet wil starten, voer dan in plaats daarvan `editora --report` uit (zie
[opdrachtregelopties](/docs/cli#flags)). Het schrijft hetzelfde rapport naar de huidige
map, drukt het pad ervan af en de link van een nieuw issue, en opent beide. De regel
*Settings:* ervan komt uit het instellingenbestand, en meldt het wanneer dat bestand
niet kan worden gelezen.

## Na een crash of een onderbroken opslag

- **Niet-opgeslagen bewerkingen.** Als Editora niet normaal is afgesloten (een crash, een kill,
  uitloggen, een stroomstoring), opent de volgende start **Niet-opgeslagen bewerkingen herstellen** met de
  tekst van elk tabblad dat niet-opgeslagen wijzigingen had. Zie
  [crashherstel](/docs/undo-history#crash-recovery). Open de lijst op elk moment opnieuw
  met `file.recoverUnsavedEdits`.
- **Opslaan dat niet is voltooid.** Sommige bestanden worden ter plekke overschreven in plaats van
  vervangen. Terwijl dat gebeurt, wordt hun vorige inhoud bewaard in
  `save-backups/` in de configuratiemap. Als Editora halverwege stopt, toont de volgende
  start een dialoogvenster **Onvoltooid opslaan** dat de back-up noemt en
  **Vorige inhoud herstellen**, **Huidig bestand behouden** of **Later beslissen** aanbiedt.
  Huidig bestand behouden verwijdert de back-up. Wanneer het bestand zelf weg is, is de
  back-up de enige overgebleven kopie en heet die knop **Back-up verwijderen**.
- **Opslaan als beheerder.** Van het bestand wordt ernaast een back-up gemaakt
  (`<name>.editora-backup`) voordat het wordt overschreven, en die wordt teruggezet als het schrijven
  mislukt. Als ook terugzetten niet lukt, noemt de statusbalk de back-up, en
  wordt de volgende beheerdersopslag van dat bestand geweigerd totdat je hem herstelt of
  verwijdert.
- **Een refactoring die bestanden verplaatst of verwijdert.** Als Editora daar
  midden in wordt onderbroken, toont het opnieuw openen van het project een dialoogvenster **Onderbroken
  refactoring** dat de bestanden toont die opzij zijn gezet en aanbiedt ze
  terug te zetten.
- **Een beschadigd configuratiebestand.** Een configuratiebestand dat bij het opstarten leeg of onleesbaar
  is, wordt gekopieerd naar `<name>.corrupt.bak` en gemeld in de statusbalk
  in plaats van stilletjes te worden teruggezet. Zie
  [Configuratie](/docs/configuration#safety-copies).

## Twee editors tonen verschillende instellingen

Twee Editora-processen op dezelfde configuratiemap (de tweede gestart met
`--new-instance`) overschrijven elkaars gegevens niet, maar elk leest de
wijzigingen van de ander pas wanneer het start. Start het proces opnieuw dat verouderd lijkt. Zie
[Configuratie](/docs/configuration#two-editors-on-one-config-folder).

## Instellingensynchronisatie toont "Sync ⚠"

Het segment in de statusbalk betekent dat de laatste automatische synchronisatie is mislukt; klik erop om
**Instellingen → Synchronisatie** te openen, waar de rij Status de reden geeft. Automatische synchronisaties
vragen nooit om inloggegevens, dus een repository die een wachtwoord of een SSH-wachtwoordzin nodig heeft, mislukt totdat een credential helper of een SSH-agent die kan leveren. Voer
**Instellingensynchronisatie: Nu synchroniseren** (`sync.now`) uit om het met je credential helper te proberen. Zie
[Instellingensynchronisatie](/docs/settings-sync#credentials-and-failures).

## Een bestand toont de verkeerde tekens

Editora leest een bestand als UTF-8, tenzij een byte-order mark of een `.editorconfig`-regel
`charset` iets anders zegt. Een bestand in een andere codering opent nog steeds zonder
bytes te verliezen, maar tekst met accenten of niet-Latijnse tekst kan onleesbaar lijken, en de
codering in de statusbalk wordt in de waarschuwingskleur getoond. Klik erop en kies **Heropenen met codering…** met de
echte codering van het bestand (Shift_JIS, windows-1251, GBK enzovoort). Editora onthoudt de
keuze voor dat bestand. Zie [Bestandscoderingen](/docs/workspace#file-encodings).

## Prestaties

Editora probeert ook bij grote bestanden vlot te blijven reageren. Het laat de kostbare
functies los bij een bestand boven deze groottes, en meldt dat:

| Een bestand met | Opent |
| --- | --- |
| 50.000 regels of meer | Met alles behalve de taalserver, tenzij de taal die langer houdt (zie [Taalservers](/docs/lsp)); **Instellingen → Editor → Prestaties** stelt dat aantal regels in |
| 200.000 regels of meer, of 16 MB of meer | In de modus voor grote bestanden en de [Weergavemodus](/docs/editing#read-only-and-view-mode), zonder kleuring, vouwen, Structuur, spellingcontrole, de minimap, ongedaan maken en de taalserver; de statusregel toont wat uit staat, en het venster Structuur zegt waarom het leeg is |
| Een regel van een miljoen tekens of meer, of geminificeerde code | In de [Weergavemodus](/docs/editing#read-only-and-view-mode), met de reden |
| Ongeveer 50 MB of meer | Alleen-lezen, met een begrensde lading |
| Meer dan het geheugen dat over is (meestal een tweede of derde zeer groot bestand) | Alleen-lezen, als een stuk van het eerste deel; sluit andere grote tabbladen en open het opnieuw om het te bewerken |

Een bestand dat om een van deze redenen in de Weergavemodus staat, bewerk je met **Bewerken inschakelen**; de statusbalk zegt dan **Bewerkbaar, geen ongedaan maken** zolang ongedaan maken uit staat.

Binnen een bestand:

| Wat | Effect |
| --- | --- |
| Een regel langer dan 20.000 tekens | Geen syntaxiskleuring; de rest van het bestand wel |
| Een regel van 2.000 tekens of meer met meer dan 400 tokens, of een regel waarvan het kleuren te lang duurt | Zonder opmaak getoond |
| Een regel van 10.000 tekens, of een lange reeks zonder spaties (geminificeerde code, een ingesloten afbeelding) | Het bestand opent zonder regelafbreking, zelfs waar [regelafbreking](/docs/editing#word-wrap) aan staat; *Beeld: Regelafbreking in-/uitschakelen* breekt het toch af |
| Zoeken in een zeer groot bestand | Zoekt op de achtergrond en houdt hooguit 100.000 treffers rond de huidige vast, dus de telling kan "N van 100.000+" zijn; Volgende, Vorige, Vervangen en Alles vervangen bereiken nog steeds elke treffer |

Als bewerken of scrollen zwaar aanvoelt:

- Controleer of een taalserver bezig is (de LSP-laadbalk).
- Probeer de **Eenvoudige UI-modus** (`view.toggleSimpleMode`), die de marge,
  de minimap en de zwaardere functies weglaat.
- De native builds stellen behoudende heap- en GC-opties in en hebben een ingebakken AOT-klassecache voor sneller opstarten; een ontbrekende cache valt gewoon terug op een normale
  start.

### Het hele venster hapert (menu's, scrollen, typen)

[Activiteit](/docs/activity) toont waar de tijd heen gaat: de **Vertraging UI-thread**, de eigen CPU van Editora, en
of een taalserver, een build of een plug-in degene is die bezig is.

Als alles traag aanvoelt, niet één bestand, tekent Editora mogelijk op de CPU. Het
vraagt JavaFX eerst om de GPU; wanneer die niet kan starten, valt JavaFX terug op
softwarerendering. Editora meldt dat dan één keer in de statusbalk, de
rij **Grafische weergave** van [Doctor](#doctor) toont **software (CPU)**, en
menu's openen zonder schaduw, die op de CPU duur is om opnieuw te tekenen.

Op Linux is de gebruikelijke oorzaak een grafisch stuurprogramma dat is bijgewerkt zonder herstart: de
bibliotheken van het stuurprogramma passen niet meer bij de kernelmodule die nog geladen is, en OpenGL
kan niet starten. `nvidia-smi` meldt dan `Driver/library version mismatch`.
Start de computer opnieuw op. Een extern X-scherm (`ssh -X`), een virtuele machine zonder
3D-versnelling of een ontbrekend stuurprogramma veroorzaken het ook. Om de eigen reden van JavaFX te zien,
start je Editora vanuit een terminal met `-Dprism.verbose=true` in de Java-opties.

## De configuratie terugzetten of afzonderen

- **Standaardwaarden herstellen** in **Instellingen → Geavanceerd** zet elke voorkeur terug,
  inclusief de keuze van het sneltoetsenschema, die teruggaat naar Emacs. Tekstzoom blijft behouden, en
  je eigen toetskoppelingen blijven bewaard bij het sneltoetsenschema waarin je ze hebt gemaakt, zodat ze
  weer gelden wanneer je ernaar terugschakelt.
  De vorige voorkeuren worden eerst opgeslagen als
  `settings.json.before-reset-<date>.bak` in de configuratiemap, en de statusbalk noemt het bestand; kopieer het terug over `settings.json` terwijl Editora gesloten is
  om het terugzetten ongedaan te maken.
- **Configuratie exporteren…** pakt de actieve configuratiemap in een zip voor een back-up of een
  bugrapport.
- Start met `--dev` of `--config-dir <path>` om een aparte configuratie te gebruiken zonder
  je dagelijkse aan te raken. Zie [Configuratie](/docs/configuration) en de
  [opdrachtregelreferentie](/docs/cli).
