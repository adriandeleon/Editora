---
title: Doctor
description: "Het gezondheidsrapport van Doctor: wat het controleert, hoe je een rij leest en ernaar handelt, rijen voor taalservers, en het bijwerken van vastgepinde servers en tools."
source: 19641fb79bc9
---

**`View: Doctor`** (**Beeld: Doctor**, in het menu Tools en het opdrachtpalet, gelinkt vanaf de
Welkom-pagina en vanaf de knop **Doctor openen** van het berichtenlogboek) opent een gezondheidsrapport
op een volledig tabblad over elke externe opdracht waar de functies van Editora op leunen, in de
geest van `flutter doctor`. Het dekt Git en de GitHub CLI (inclusief of
`gh` is aangemeld), ripgrep, GnuPG en de wachtwoordzinprompt ervan voor versleutelde
bestanden, de voorbeeld- en diagramtools (`mmdc`, `maid`, Graphviz, PlantUML, de
Typst CLI), elke ingeschakelde taalserver, het Python-opmaakprogramma, ShellCheck en
shfmt, ESLint, Prettier en Biome van een JavaScript-project, elke debugadapter
die Editora ondersteunt, de interpreters voor Uitvoeren (met een JDK 25-controle voor Java, en de Python-interpreter en Node.js die Uitvoeren,
Debuggen en de taalservers delen), de Node.js voor HTTP-scripts, de build-tools,
de AI-provider en -agent, de container-engine (en WSL op Windows),
opslaan met verhoogde rechten, browsers, de vereisten van het ingebouwde installatieprogramma, of het venster
op de GPU tekent ([Grafische weergave](/docs/troubleshooting#the-whole-window-lags-menus-scrolling-typing)),
en plug-ins die niet konden laden of starten.

Begin hier wanneer iets dat zou moeten werken het niet doet: het beantwoordt in één keer "is de tool
geïnstalleerd, is het de versie die ik denk, en kijkt Editora naar de juiste". Om te zien wat
die tools op dit moment doen en wat ze kosten, open je
[Activiteit](/docs/activity). **Rapport kopiëren** zet het hele rapport op het klembord, klaar om
in een bugrapport te plakken.

![Het tabblad Doctor, gescrold naar Build-tools: Maven, npm, Cargo, de Go-toolchain, Clojure CLI, Leiningen en jkit 0.4.0 OK en nog vijf niet geïnstalleerd; AI en agents uitgeschakeld met Inschakelen; de andere secties elk ingeklapt tot één regel OK](/screenshots/docs/doctor.png "Doctor zet wat aandacht nodig heeft bovenaan en klapt de secties in waar alles OK is.")

## Het rapport lezen

Een ontbrekende tool is alleen een probleem wanneer het venster hem nodig heeft: er is een bestand in die
taal geopend, het project heeft het markeringsbestand van de tool, of je hebt zijn opdracht ingesteld.
Al het andere verschijnt als **Niet geïnstalleerd** en telt niet mee. De rij **Python-opmaakprogramma**
(Ruff of Black) is op dezelfde manier optioneel: het is alleen een waarschuwing
zolang **Opmaken bij opslaan (Ruff/Black)** aan staat. Problemen en waarschuwingen
worden bovenaan verzameld onder **Aandacht nodig**; secties waar alles
OK is, klappen in tot één regel.

Elke rij toont de gevonden opdracht en de versie of het pad ervan. Wanneer er iets
mis is, heeft de rij een tip in gewone taal en de oplossing ervoor: **Installeren…** (het ingebouwde
installatieprogramma), **Inschakelen** voor een uitgeschakelde functie, **Installatie-instructies**, en
**Instellingen…** rechtstreeks naar de juiste pagina. Terwijl een installatie downloadt, vermeldt de
statusregel hoeveel er binnen is; **Installeren: Annuleren** (`install.cancel`) stopt het,
en een download die een minuut lang niets stuurt, wordt opgegeven. Achter een proxy
gaan downloads via de proxy die `HTTPS_PROXY` noemt. Alle controles draaien buiten de UI-thread, en
alleen wanneer je het scherm opent of vernieuwt.

De knoppen van een rij zijn ook opdrachten, die werken op de rij waar het toetsenbord in staat:
**Doctor: Tool van controle installeren of bijwerken** (`doctor.installRow`), **Installatie-instructies
van controle openen** (`doctor.howToInstallRow`), **Instellingen van controle
openen** (`doctor.openRowSettings`) en **Cache van controle wissen**
(`doctor.clearRow`); **Controle kopiëren** (`doctor.copyRow`), **Pad van controle kopiëren**
(`doctor.copyRowPath`) en **Pad van controle tonen in bestandsbeheer**
(`doctor.revealRowPath`) staan in het contextmenu.

## Rijen voor taalservers

Onder de XML-taalserver toont de rij **XML-schemacache** hoeveel de
server heeft gedownload (de schema's en DTD's die XML-bestanden noemen) en waar hij dat bewaart,
`cache/lemminx` in de configuratiemap van Editora, met een knop **Wissen**. Als
de XML-server uit staat, staat de rij in plaats daarvan onder de server voor Maven `pom.xml`, en
hoe dan ook volgt hij zijn server naar **Aandacht nodig**. Onder de Maven-server
toont de rij **lemminx-maven-artifactopslag** de grootte van de
map `.lemminx-maven` waarin lemminx-maven bewaart wat het ophaalt (naast je
lokale Maven-repository: `~/.m2/.lemminx-maven`, of naast de map die
`<localRepository>` noemt in `~/.m2/settings.xml`, met `${env.…}` uitgewerkt), met
**Wissen**, en **Tonen in bestandsbeheer** in het contextmenu. De rij van de XML-server
noemt de Java-terugval (*Java lemminx 0.30.1 (fallback)*) wanneer
XML daarop draait, en is een fout wanneer de XML-opdracht lemminx-maven zou laden,
wat Editora weigert te starten. Een taalserver
die blijft crashen, of waarvan verzoeken mislukken, is een waarschuwing met een
knop **Installeren…** die hem opnieuw installeert en een knop **Server opnieuw starten**,
die alleen die server opnieuw start; hetzelfde geldt voor een server die dit venster niet meer opnieuw startte nadat hij
bleef crashen, en voor een Node.js-server (bash-language-server, Pyright, de
JSON-, YAML- en andere npm-servers) wanneer er geen `node` wordt gevonden. De rijen van
met npm geïnstalleerde servers tonen de geïnstalleerde pakketversie. Een taalserver
die direct na het starten afsluit, toont wat hij heeft afgedrukt, in plaats van *OK*; voor lemminx op een Linux ouder dan glibc 2.34, zie
[lemminx installeren](/docs/xml#installing-lemminx). Een server die blijft
falen terwijl hij een opdracht draait die je in Instellingen hebt ingesteld, krijgt geen **Installeren…**,
omdat installeren die opdracht niet zou veranderen: de tip zegt dat je de
opdracht moet repareren of leegmaken om de standaard te gebruiken, en daarna op **Server opnieuw starten** moet klikken.

De rij **HTML** waarschuwt wanneer de gebruikte kopie van vscode-langservers-extracted
de bibliotheken van TypeScript niet kan laden, wat het geval is voor elke kopie die
los met npm is geïnstalleerd: JavaScript in `<script>` heeft dan geen DOM of standaardbibliotheek, er wordt niets aangevuld na `document.` en er is geen hulp bij parameters.
**Bijwerken** installeert Editora's eigen kopie, die ze wel heeft, en een lege HTML-opdracht
gebruikt die. Een opdracht die gewoon de standaardtekst is
(`vscode-html-language-server --stdio`) telt als leeg, dus ook dan wordt Bijwerken
aangeboden. Wanneer de HTML-opdracht je eigen opdracht is, zegt de tip dat je de
opdracht in Instellingen moet leegmaken en daarna op Bijwerken moet klikken. Editora's eigen kopie verschijnt in de rij met
het programma, als *vscode-html-language-server --stdio (Editora’s copy)*, in plaats
van met het lange pad in de configuratiemap. Zie
[Installeren](/docs/html-language-server#installing-it).

De rij **Node.js** telt de geopende met npm geïnstalleerde servers (HTML, CSS, JSON,
YAML, Bash, Pyright…) als servers die Node.js nodig hebben, niet alleen JavaScript en TypeScript.
Wanneer het ontbreekt en een ervan het nodig heeft, noemt de tip die server, of,
wanneer meerdere het nodig hebben, noemt hij ze en zegt dat het Node.js-scripts zijn, en zegt hij dat je
Node.js moet installeren of er een moet kiezen op de kaart **Node.js** onder **Instellingen →
Build-tools**. De eigen rij van een server die niet zonder Node.js kan starten, zegt
hetzelfde: installeer Node.js (of start Editora waar het in `PATH` staat), of kies er een
in Instellingen → Build-tools → Node.js, en klik dan op **Server opnieuw starten**.

De rij **TypeScript / JavaScript** toont de TypeScript die de server draait en
waar die staat. Hij waarschuwt wanneer die TypeScript versie 6 of nieuwer is: TypeScript 6 laat
`@types/node` en de andere geïnstalleerde `@types`-pakketten weg tenzij een tsconfig
ze noemt, en TypeScript 7 heeft geen `tsserver`, dus de server kan er niet
op starten. **Bijwerken…** installeert Editora's eigen TypeScript 5.9, die de server dan
gebruikt. Wanneer de opdracht van de server je eigen opdracht is, zegt de tip dat je in plaats daarvan **Installeren…**
moet gebruiken op de TypeScript-kaart in Instellingen → LSP; je opdracht gebruikt dan
de TypeScript van Editora. Zie
[TypeScript-functies staan uit of tonen onterechte fouten](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors).


## ESLint, Prettier en Biome

Voor een project met een `package.json` in de hoofdmap heeft **Opmaak en linting**
een rij **ESLint**, een rij **Prettier** en een rij **Biome**. Elke rij leest de tool uit
de eigen `node_modules` van het project en de versie uit de
`package.json` van de tool; er wordt niets uitgevoerd.

- **OK**: de tool is geïnstalleerd en de map is vertrouwd. De rij toont de
  versie en het pad.
- **Niet geïnstalleerd** (telt niet mee): het project heeft geen ESLint-configuratie, of
  gebruikt geen Prettier of Biome.
- **Waarschuwing**: het project heeft een configuratie (of Prettier in de
  afhankelijkheden, of de tool gekozen als **Formatter**) maar de tool is niet
  geïnstalleerd; voer `npm install` uit in het project. Of de tool is geïnstalleerd maar de
  map is niet vertrouwd, en de tools draaien alleen in vertrouwde mappen.
- **Uit**: **Controleren met ESLint** staat uit in Instellingen (alleen de ESLint-rij).

Hun knop **Instellingen…** opent Instellingen → LSP; zie
[ESLint](/docs/javascript-typescript#eslint) en
[JavaScript en TypeScript opmaken](/docs/javascript-typescript#formatting-javascript-and-typescript).

## Bijwerken… voor servers die ouder zijn dan die van Editora

Editora installeert sommige servers en tools precies op de release waarmee het is getest:
jdtls (Java), de JavaScript-debugger (js-debug), lemminx (XML), de server voor Maven
`pom.xml` (lemminx-maven), gls (Groovy), Metals (Scala), de Kotlin-server, clojure-lsp,
bash-language-server, vscode-langservers-extracted (de HTML-, CSS- en JSON-servers),
ShellCheck en shfmt. Een nieuwere Editora kan overstappen op een nieuwere release van een van
deze. Wanneer de kopie die je hebt ouder is dan die waarmee deze Editora is getest,
is de Doctor-rij ervan een waarschuwing die beide versies noemt, en heet de knop **Installeren…**
dan **Bijwerken…**.

**Bijwerken…** downloadt de release waarmee Editora is getest, vervangt de oude kopie,
en start de server daarop opnieuw. Als de download mislukt, start de server weer op de
oude kopie. Installeren… in Instellingen vervangt ook Editora's eigen kopie wanneer bekend is
dat die ouder is.

Wat de waarschuwing zegt, hangt af van wiens kopie het is:

- **Editora heeft hem geïnstalleerd.** Bijvoorbeeld *Editora installed 0.10.0; this release
  of Editora is tested with 0.11.0.* Bijwerken vervangt hem.
- **Geïnstalleerd door een eerdere Editora.** Editora noteert de versie van elke
  kopie die het installeert. Voor een kopie zonder notitie leest Doctor de versie uit
  de bestanden, of uit wat het programma afdrukt, waar dat kan. Waar het dat niet kan zien
  (bijvoorbeeld een Kotlin-server van een eerdere Editora), zegt de rij dat de kopie
  ouder kan zijn en biedt Bijwerken aan, wat de geteste release installeert.
- **Je eigen kopie is ouder.** Een taalserver die je zelf hebt geïnstalleerd, of een
  ShellCheck of shfmt die in je `PATH` is gevonden: Bijwerken installeert Editora's eigen kopie
  en gebruikt die in plaats daarvan, en je eigen kopie blijft waar hij is. Doctor waarschuwt over je
  eigen kopie alleen wanneer het de versie kan bepalen; anders blijft de rij OK.
- **Een pad voor ShellCheck of shfmt ingesteld in Instellingen.** Je krijgt de waarschuwing maar geen
  Bijwerken, omdat Instellingen die kopie met opzet noemt. Werk die kopie zelf bij,
  of maak het pad leeg in **Instellingen → LSP** om die van Editora te gebruiken.

bash-language-server is een globaal npm-pakket, geen kopie in de map van Editora.
De rij ervan waarschuwt wanneer het ouder is dan 5.7, de oudste release die goed werkt
met Editora, en Bijwerken installeert de geteste 5.8.1.

vscode-langservers-extracted wordt met npm geïnstalleerd in `plugins/lsp/web` in
de configuratiemap van Editora, op 4.10.0. Voor een eigen kopie leest Doctor de
versie uit de `package.json` ervan.

## Op nieuwere versies controleren

Veel andere servers en tools installeert Editora op hun nieuwste release, dus er
is geen geteste versie om mee te vergelijken. **Op nieuwere versies controleren**, in de
kop van Doctor, vraagt bij de plek waar elk ervan wordt gepubliceerd (npm, de Go-moduleproxy, GitHub en
HashiCorp) naar de nieuwste release. Het dekt Pyright, de YAML-, Dockerfile-, TOML-
en Astro-servers, gopls, clangd, lua-language-server, tinymist, terraform-ls
en de Mermaid CLI (`mmdc`), en alleen die welke geïnstalleerd zijn en werken.
typescript-language-server wordt niet opgezocht: Editora installeert het op 5.3.0 met
TypeScript 5.9.3 (zie [TypeScript en JavaScript](/docs/javascript-typescript#language-server)),
en **Installeren…** vervangt Editora's eigen kopie wanneer die ouder is.

Er wordt niets opgezocht totdat je op de knop klikt: Doctor openen of op
**Vernieuwen** klikken vraagt nooit naar nieuwere versies. De statusbalk zegt daarna wat de
controle heeft gevonden: nieuwere releases voor sommige van je taalservers en tools, dat
ze allemaal op hun nieuwste release zitten, of dat sommige niet gecontroleerd konden worden (wanneer
je bijvoorbeeld offline bent).

Een rij met een nieuwere release verhuist naar **Updates beschikbaar**, onder **Aandacht
nodig**, en de samenvatting linkt ernaar. De rij blijft OK, zegt welke versie
geïnstalleerd is en welke de nieuwste release is, en heeft een knop **Bijwerken…**
die de nieuwste release installeert. Editora onthoudt wat de controle heeft gevonden totdat je
het venster sluit, dus na Vernieuwen is de groep nog steeds te zien.

De vastgepinde servers en tools [hierboven](#update-for-servers-older-than-editoras)
worden nooit opgezocht: een nieuwe release van Editora brengt hun nieuwere versies mee, en
**Bijwerken…** op hun rijen installeert ze. Servers die een toolchain up-to-date
houdt, zoals rust-analyzer via rustup, worden ook niet opgezocht.
