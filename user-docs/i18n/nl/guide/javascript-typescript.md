---
title: JavaScript & TypeScript
description: "De TypeScript-server, ESLint en opmaak, Node.js- en Deno-scripts uitvoeren, tests met Jest, Vitest, Deno en node:test, en Node.js-, Deno- en browsercode debuggen."
source: 4a2036cf0015
---

JavaScript en TypeScript krijgen code-intelligentie van `typescript-language-server`, draaien onder Node.js (of Deno) vanuit de marge, voeren tests uit met Jest, Vitest, Deno of `node --test`, en debuggen met js-debug van VS Code, in Node.js of in een browser. Wat alle talen delen, staat op de pagina's over [taalservers](/docs/lsp), [uitvoeren](/docs/run-debug) en [debuggen](/docs/debugging); deze pagina gaat over wat bijzonder is aan JavaScript en TypeScript.

## Taalserver

JavaScript- en TypeScript-bestanden gebruiken **typescript-language-server**, dat de
eigen `tsserver` van TypeScript draait. **Installeren…** op de kaart ervan (of *Installeren: TypeScript-/JavaScript-taalondersteuning
(Node.js)*, `install.jsSupport`) installeert
typescript-language-server **5.3.0** en TypeScript **5.9.3** met npm in
`plugins/lsp/typescript` onder de configuratiemap van Editora. Er wordt niets globaal
geïnstalleerd, dus je eigen `tsc` blijft zoals hij is. Met de opdracht van de server leeg
gelaten draait Editora die kopie. De server draait op dezelfde Node.js als
[Uitvoeren](#running).

**Waarom TypeScript 5.9.** TypeScript 6 laat de geïnstalleerde `@types`-pakketten
weg, zoals `@types/node`, tenzij een tsconfig ze noemt. Node.js-code
toont dan onterechte fouten zoals *Cannot find name 'process'*, en gewoon
JavaScript krijgt geen typen voor de API's van Node. TypeScript 7 is een nieuwe compiler
die in Go is geschreven en heeft geen `tsserver`, dus typescript-language-server kan er niet
op draaien. TypeScript 5.9 heeft geen van beide problemen.

**Welk TypeScript draait**, in deze volgorde:

1. De eigen `node_modules/typescript` van de map, in een
   [vertrouwde map](/docs/trusted-folders).
2. Editora's eigen TypeScript 5.9.3, als dat is geïnstalleerd, zelfs voor een server
   die je zelf hebt geïnstalleerd of een opdracht die je hebt ingesteld.
3. Het TypeScript dat naast de server is geïnstalleerd.

De regel **TypeScript** van de kaart toont het gebruikte TypeScript, zoals *Eigen van Editora,
…*. Terwijl een JavaScript- of TypeScript-bestand actief is, noemt ook het LSP-segment
van de statusbalk het, bijvoorbeeld **LSP: TypeScript 5.9.3**.

Als het enige gevonden TypeScript versie 6 of nieuwer is, waarschuwen de TypeScript-regel van de kaart en
[Doctor](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors)
ervoor: *TypeScript 6.0.3: laat @types-pakketten weg*, of *TypeScript
7.0.2 heeft geen tsserver*. Zonder TypeScript met een `tsserver` (alleen een
TypeScript 7, of helemaal geen) start Editora de server niet. De statusbalk
zegt dat, met de oplossing eerst: *Installeer TypeScript 5.9 (Instellingen → LSP): TypeScript
7.0.2 heeft geen tsserver*. De installatiebanner van het bestand biedt **Installeren** aan, dat
Editora's eigen TypeScript 5.9.3 en typescript-language-server 5.3.0 met npm aan de eigen
map toevoegt; je eigen TypeScript wordt niet gewijzigd. **Niet nu** op de banner
en de schakelaar voor installatievragen werken zoals bij een ontbrekende server. Editora
probeert het niet opnieuw elke keer dat je een ander tabblad opent.

**Het eigen TypeScript van een map draait pas als je de map vertrouwt.** Veel projecten
hebben een eigen `node_modules/typescript`. Dat is code uit de map, dus
Editora gebruikt het alleen in een vertrouwde map, en de vertrouwensvraag vraagt ernaar
(zie [de vraag](#a-folders-own-typescript-and-the-trust-prompt)). Tot dan wordt
Editora's eigen TypeScript gebruikt, anders dat naast de server. Als het
eigen TypeScript van de map een andere hoofdversie heeft dan het draaiende, zegt de
statusbalk dat eenmalig, als de server klaar is: *Deze map heeft TypeScript
5.4.5, maar Editora draait hier 5.9.3 totdat de map wordt vertrouwd*, omdat resultaten
kunnen afwijken van de eigen `tsc` van de map. Als de eigen kopie van de map de enige
is, wacht de server totdat je *Project: Instellingen van dit project vertrouwen*
(`lsp.trustProjectSettings`) uitvoert. Zonder project zegt de statusbalk dat alleen
een project kan worden vertrouwd, en verwijst hij naar **Installeren…**. Op een externe host
kiest de server zijn TypeScript nog steeds zelf.

**Typedefinities worden niet gedownload.** Op zichzelf downloadt de server
`@types`-pakketten uit het npm-register voor de bibliotheken die je JavaScript gebruikt.
Editora zet dat uit. Om het aan te zetten, gebruik je **Typedefinities automatisch
downloaden** op de kaart TypeScript / JavaScript in **Instellingen → LSP**. Als
een map geen Node.js-typen heeft, stelt de statusbalk
`npm install --save-dev @types/node` voor, zodat hover en aanvulling de API's van Node kennen.
De hint vervangt de gereedregel van de server en blijft in de statusbalk staan.

**Wat hij toevoegt:**

- **LSP: Imports organiseren** (`lsp.organizeImports`) sorteert de imports en verwijdert
  ongebruikte. Op een regel met een probleem biedt het menu met codeacties ook
  **Fix all**, **Add all missing imports** en **Remove unused** aan, en snelle
  oplossingen volgen de eigen inspringing van het bestand.
- **Imports volgen verplaatste bestanden.** Een `.ts`- of `.js`-bestand verplaatsen of hernoemen in
  de projectboom werkt de imports bij die het noemen, in geopende en gesloten bestanden,
  en slaat ze op. Een hernoemde map doet hetzelfde, tenzij een Java-server
  hem bedient.
- **Details bij aanvulling**: het documentatiepaneel naast een aanvulling toont
  de signatuur, zoals de parameters van de methode of waar een automatische import
  vandaan komt.
- **Inlay-hints** voor parameternamen, returntypen en enumwaarden, als
  [inlay-hints](/docs/lsp-navigation#reading-the-code) aan staan.
- **Codelenzen**: een aantal verwijzingen bij elke functie, als codelenzen
  aan staan.
- **Gepaarde JSX-tags**: in JSX- en TSX-bestanden hernoemt het hernoemen van `<div>` zijn
  `</div>` terwijl je typt, en andersom; typen in `<>` geeft ook de
  `</>` van het fragment een naam. De server zegt welke tags bij elkaar horen, een moment nadat de
  cursor in een tagnaam tot rust komt. **Gepaarde HTML-/XML-tag automatisch hernoemen**
  (Instellingen → Editor → Bewerken) zet het uit, net als voor
  [HTML](/docs/html).

Een `tsserver` die crasht, herstart de server, binnen de
[crashlimiet](/docs/lsp#while-the-server-works), en de statusbalk zegt dat hij
onverwacht is gestopt. JavaScript- en TypeScript-bestanden houden hun server tot
**50.000 regels**, ook als de grens **Taalserver uitschakelen boven** lager is ingesteld.

**Een project dat te groot is voor het geheugen van de server.** `tsserver` draait in Node.js, dat
hem standaard een heap van 4 GB geeft; een heel groot programma (de eigen
repository van VS Code, 12.000 bestanden in één `tsconfig.json`) heeft meer nodig. Als het geheugen opraakt,
wordt de server niet opnieuw tegen dezelfde muur gestart: de statusbalk zegt "TypeScript
had op *project* te weinig geheugen (heap van 4 GB)", de tabbladen van het project verliezen hun
diagnostiek, en Editora biedt aan het geheugen te verdubbelen en de server opnieuw te starten, tot
de helft van het geheugen van je computer. **Instellingen → LSP → TypeScript → Geheugen van de
TypeScript-server (MB)** stelt het zelf in, voor elk project (0 behoudt de standaard van Node). Op een groot
project (2.000 TypeScript- en JavaScript-bestanden of meer, `node_modules`, `dist` en `out`
niet meegeteld) telt een server met meer dan het standaardgeheugen als een van de
[grote servers die om beurten draaien](/docs/lsp#workspace-roots-and-lifetime), naar
verhouding van zijn grootte: bij 8 GB kan hij wachten tot een Java-server eerst stopt. Een
kleiner project vult dat geheugen nooit, dus zijn server start meteen.

**Werkruimteroots.** Zonder geopend project is de serverroot van een bestand de
dichtstbijzijnde map met een `tsconfig.json` of `jsconfig.json`, dan een met een
`package.json`, dan de Git-repository. Een monorepo krijgt toch **één server**:
de root wordt verbreed tot de buitenste map erboven die de root van een workspace is, een
met een `package.json` die `"workspaces"` noemt, een `pnpm-workspace.yaml`, of een
`tsconfig.json` met `"references"`. Hij wordt nooit verbreed tot je thuismap of
daarboven, en nooit buiten een geopend project. Scripts zonder een van deze erboven
delen één server, waar ze ook staan, in plaats van elk een eigen server te starten.

![main.ts met de cursor op checkout en de hoverkaart van de TypeScript-server: (alias) checkout(shelf: readonly Item[], limit: number): Receipt, geïmporteerd uit ./shelf.ts; de statusbalk toont LSP: TypeScript 6.0.3](/screenshots/docs/ts-hover.png "De hover van de TypeScript-server op een geïmporteerde functie.")

### Het eigen TypeScript van een map en de vertrouwensvraag

Als een map niets te vertrouwen meebrengt behalve haar eigen TypeScript, vraagt de vertrouwensvraag
alleen daarnaar: **De eigen TypeScript van de map *name* uitvoeren?** Ze zegt dat,
eenmaal vertrouwd, de JavaScript- en TypeScript-functies die kopie draaien in plaats van
die van Editora, en dat de code ervan met jouw rechten draait. Elke kopie staat op
één regel, bijvoorbeeld *TypeScript 5.9.3 in node_modules/typescript, uitgevoerd door de
TypeScript-/JavaScript-server*. Als de map ook een
`.editora/settings.json` heeft met instellingen om te vertrouwen, is de vraag de gebruikelijke
**De instellingen van de map *name* gebruiken?**, met de TypeScript-regels in de
lijst.

De Astro-server laadt ook een TypeScript. Zijn regel (*… geladen door de Astro-server*)
verschijnt alleen als de map een `astro.config.*` heeft of er een `.astro`-bestand
open is. Vertrouwen wordt onthouden voor de map en de mappen erin;
trek het in via Instellingen → Geavanceerd, onder Vertrouwde mappen.

### ESLint

De eigen **ESLint** van een project controleert JavaScript- en TypeScript-bestanden (`.js`,
`.jsx`, `.mjs`, `.cjs`, `.ts`, `.tsx`, `.mts` en `.cts`) als het project een ESLint-configuratie
heeft (`eslint.config.*`, een `.eslintrc*`-bestand, of een `eslintConfig`-sleutel
in `package.json`) en ESLint geïnstalleerd in `node_modules`. Het controleert een
bestand als het tabblad ervan wordt getoond, 2 s nadat je stopt met typen, en bij opslaan. Zijn
problemen komen bij die van de TypeScript-server in de kronkellijnen, de probleemteller en
het venster Problemen, met **eslint** als bron. ESLint draait vanuit de map van zijn
configuratie, op de Node.js van het project, en alleen uit de
`node_modules` van het project: een globale kopie of een kopie op het `PATH` wordt nooit gebruikt.

- **Codeacties** toont de oplossingen en suggesties voor elk probleem, zoals *Dit
  no-var-probleem oplossen*, en *Alle automatisch op te lossen ESLint-problemen oplossen*. Ze verschijnen
  terwijl de TypeScript-server draait; het gloeilampje gaat niet branden voor een regel
  met alleen ESLint-problemen.
- **ESLint: Alle problemen oplossen** (`eslint.fixAll`) past elke automatische oplossing toe
  op het actieve bestand. De statusbalk zegt hoeveel problemen er over zijn. Een oplossing
  uit een controle die ouder is dan je laatste bewerking, wordt geweigerd met *Het bestand is gewijzigd
  sinds ESLint het controleerde*; probeer het een moment later opnieuw.

ESLint laadt de configuratie en plug-ins van het project, en dat is code, dus het
draait alleen in een [vertrouwde map](/docs/trusted-folders). In een
niet-vertrouwde map zegt het eerste JavaScript- of TypeScript-bestand van het project dat
eenmaal per venster, met **Map vertrouwen** en **Niet nu**. Een project met een
configuratie maar zonder geïnstalleerde ESLint blijft stil; de rij **ESLint** van Doctor
zegt *configuratie gevonden, maar ESLint is niet geïnstalleerd*.

De problemen van ESLint worden alleen getoond terwijl **LSP inschakelen (taalservers)** aan staat.
**ESLint: Alle problemen oplossen**, oplossingen bij opslaan en Prettier of Biome werken ook als het
uit staat. Om ESLint te stoppen, zet je **Controleren met ESLint** uit (zie
[de instellingen](#eslint-and-formatting-settings)).

### JavaScript en TypeScript opmaken

**Document opmaken** (`lsp.formatDocument`) op een JavaScript- of TypeScript-bestand
gebruikt de instelling **Formatter**:

- **Automatisch** (de standaard): de **Prettier** van het project als het project die
  gebruikt (een Prettier-configuratiebestand, een `prettier`-sleutel in `package.json`, of
  Prettier tussen de afhankelijkheden) en geïnstalleerd heeft; anders de **Biome** van het project
  als het een `biome.json` of `biome.jsonc` en Biome geïnstalleerd heeft; anders de
  TypeScript-server.
- **Prettier** of **Biome**: die tool, als hij in het project is geïnstalleerd,
  wat de configuratie ook zegt.
- **TypeScript-server**: altijd de server.

Prettier en Biome draaien uit de `node_modules` van het project op de Node.js van het
project, en alleen in een vertrouwde map. Met **Automatisch** laat een niet-vertrouwde map
of een ontbrekende tool het bestand over aan de server. Met **Prettier** of
**Biome** toont een tool die niet kan draaien de reden in de statusbalk en laat de
tekst zoals hij is. Het resultaat is één bewerking die ongedaan kan worden gemaakt, en de statusbalk noemt de
tool, bijvoorbeeld *Opgemaakt met Prettier*. Als de tool faalt, toont de statusbalk
zijn eerste foutregel en blijft de tekst zoals hij was.

Met een selectie geeft Document opmaken Prettier het bereik van de selectie. Biome,
of geen tool, laat het bereik over aan de server.

### Acties bij opslaan

Drie schakelaars ruimen een JavaScript- of TypeScript-bestand op nadat je het opslaat, in deze
volgorde: **Imports organiseren bij opslaan**, **ESLint-oplossingen toepassen bij opslaan** en
**Opmaken bij opslaan**. Ze draaien na expliciet opslaan, nooit na automatisch opslaan.
Als ze het bestand wijzigen, slaat Editora het opnieuw op, en één keer ongedaan maken neemt al
hun wijzigingen terug. Een stap wordt overgeslagen als je in het bestand typt terwijl hij draait.
Imports organiseren heeft de TypeScript-server nodig. Alle drie staan standaard uit.

### Instellingen voor ESLint en opmaak

De groep **ESLint en opmaak** op de kaart TypeScript / JavaScript in
**Instellingen → LSP** bevat:

| Instelling | Waarden | Standaard |
|---|---|---|
| **Controleren met ESLint** | Aan · Uit | Aan |
| **Formatter** | Automatisch · Prettier · Biome · TypeScript-server | Automatisch |
| **Imports organiseren bij opslaan** | Aan · Uit | Uit |
| **ESLint-oplossingen toepassen bij opslaan** | Aan · Uit | Uit |
| **Opmaken bij opslaan** | Aan · Uit | Uit |

Ze gelden voor alle vensters tegelijk.

## Uitvoeren

<a id="running-nodejs-scripts"></a>Een `.js`-, `.mjs`-, `.cjs`-, `.ts`-, `.mts`- of `.cts`-bestand draait onder Node.js, en
dat geldt ook voor een script waarvan de shebang `node` noemt. Een bestand met typedeclaraties (`.d.ts`)
bevat geen code, dus het krijgt geen ▶. JSX- en TSX-bestanden hebben een bundler nodig, dus Uitvoeren
start ze niet.

**Welke Node.js draait.** Uitvoeren, uitvoerconfiguraties, Debuggen, npm-scripts en de
TypeScript-taalserver gebruiken allemaal dezelfde Node.js. De eerste van deze wint:

1. het veld **Node.js** van een uitvoerconfiguratie;
2. de versie die een `.nvmrc`- of `.node-version`-bestand noemt, als nvm die
   versie geïnstalleerd heeft. Het bestand wordt gezocht vanaf de map van het script omhoog tot de
   projectroot, dus een `.nvmrc` in de root van een monorepo telt voor elk van zijn pakketten
   (zonder geopend project stopt het zoeken bij de pakketmap). De versies van nvm
   worden gezocht in `$NVM_DIR` (of `$XDG_CONFIG_HOME/nvm`), dan in
   `~/.nvm`. Een versie zoals
   `20` of `20.11` kiest de nieuwste passende installatie; een alias zoals `lts/*`
   wordt niet gevolgd;
3. het veld **Node.js** op de kaart **Node.js** onder **Instellingen → Buildtools**;
4. `node` op je `PATH` (het `PATH` van de loginshell, dus de standaard van nvm, fnm
   of Volta telt mee).

Als een `.nvmrc` om een versie vraagt die nvm niet heeft, gaat de run verder met
de volgende Node.js in de lijst, en zegt de Uitvoeren-console dat eerst, bijvoorbeeld
*.nvmrc vraagt om Node.js 18, wat nvm niet heeft: in plaats daarvan wordt de Node.js-instelling
gebruikt*.

Op een externe host, in WSL of in een container kiezen Uitvoeren, de ▶ van een testbestand en Debuggen
in dezelfde volgorde, met de antwoorden van die host. De `.nvmrc` of
`.node-version` wordt op de host gelezen, vanaf de map van het script omhoog tot het project
(of de pakketmap, zonder project). De versie komt van de nvm van de host
(`$NVM_DIR`, anders `$XDG_CONFIG_HOME/nvm`, dan `~/.nvm` daar). Stap 3 is
de **Node.js** die voor die host is ingesteld in Instellingen → Extern → Deze host, en stap 4
de `node` van de host. Een versie die de nvm van de host niet heeft, of een alias zoals
`lts/*`, valt terug op die twee, en de Uitvoeren-console zegt dat.

De andere npm-taalservers van Editora (HTML, CSS, JSON, YAML, Bash, Pyright…)
slaan stap 2 over: ze draaien op de instelling **Node.js**, anders `node` op je `PATH`, zodat
een oude Node.js die een project vastzet, ze niet kan breken.

De tooltip van de runtimechip in het venster Uitvoeren eindigt met waar die Node.js
vandaan is gekozen, zoals *Gekozen uit: .nvmrc, via nvm*, ook op een host.
[Doctor](/docs/doctor) heeft een rij **Node.js** die de gebruikte
Node.js noemt en waarom die is gekozen, bijvoorbeeld *Node.js-instelling* of
*.nvmrc, via nvm*.

**Waar het draait.** Een script draait in zijn pakketmap: de dichtstbijzijnde map erboven
met een `package.json`, nooit een binnen `node_modules` en nooit je thuismap.
Zonder `package.json` draait het in de eigen map van het script.

**Hoe het draait.** Editora voegt `--enable-source-maps` toe, zodat een stacktrace uit
gecompileerde code de oorspronkelijke bron noemt, en stelt `FORCE_COLOR=1` in, zodat de
Uitvoeren-console de kleuren van het programma toont (tenzij je `NO_COLOR` instelt). Een
`node`-shebang behoudt zijn vlaggen, zoals `#!/usr/bin/env -S node --no-warnings`, maar
draait onder de hierboven gekozen Node.js. Een shebang die `deno`, `bun`, `tsx`
of `ts-node` noemt, draait met dat programma, zoals geschreven.

**TypeScript** draait op de eerste manier die voor het bestand werkt:

1. **De tsx van het project.** Als `node_modules/tsx` in de map van het bestand of een
   map erboven staat (tot de projectroot), draait Node.js het bestand met
   `--import tsx`. Het is nog steeds de hierboven gekozen Node.js, met zijn vlaggen.
2. **Het gecompileerde bestand.** Als de dichtstbijzijnde `tsconfig.json` een `outDir` heeft en
   het bestand waarnaar hij compileert bestaat (`src/index.ts` → `dist/index.js`), draait dat
   bestand, met source maps. De eerste regel van de console zegt dat: *Het gecompileerde
   dist/index.js uitvoeren (gebouwd uit src/index.ts)*. Als het gecompileerde bestand
   ouder is dan de bron, zegt de regel dat je opnieuw moet bouwen om je laatste
   wijzigingen uit te voeren.
3. **Gewone Node.js** 22.18 of nieuwer, die de typen zelf verwijdert. Op een
   oudere Node.js zegt Uitvoeren dat het bestand 22.18 of nieuwer (of tsx) nodig heeft, in plaats
   van een syntaxfout te tonen. Gewone Node.js kan een import van `./greet.js` niet koppelen
   aan `greet.ts`, en zo schrijft een project met `"module": "NodeNext"` zijn
   imports; als die import mislukt, volgt er een hint op de fout: voeg tsx toe aan het
   project (`npm install -D tsx`), of bouw het, zodat Uitvoeren het gecompileerde bestand gebruikt.

De ▶ van een TypeScript-testbestand volgt dezelfde route.

**Testbestanden.** De ▶ van een testbestand voert de tests ervan uit, onder Jest, Vitest, Deno
of `node --test`; zie [Tests](#tests).

**Deno-projecten.** Een bestand waarvan het dichtstbijzijnde projectbestand erboven een `deno.json`
of `deno.jsonc` is (vóór een eventuele `package.json`), draait onder Deno, als
`deno run --allow-all`, vanuit de map van die `deno.json`. Elke machtiging
is toegestaan, omdat de Uitvoeren-console de machtigingsvragen van Deno niet kan beantwoorden. Een
shebang die een programma noemt, of een Node.js die in een uitvoerconfiguratie is ingesteld, wint
nog steeds. Editora vindt `deno` op je `PATH`, anders in `$DENO_INSTALL/bin`, anders in
`~/.deno/bin`; zonder Deno zegt Uitvoeren dat het bestand in een Deno-project staat en dat je
Deno moet installeren via deno.com.

Terwijl het programma draait, noemt het venster Uitvoeren de runtime, zoals
**Node.js 24.18.1** (zie
[Onder welke runtime een programma draait](/docs/run-debug#which-runtime-a-program-runs-under)).

## Tests

Een testbestand is een `*.test.*`- of `*.spec.*`-bestand, of een script onder een `test/`-,
`tests/`- of `__tests__/`-map. De ▶ ervan en Bestand uitvoeren voeren de tests uit met de
eigen runner van het pakket, en **Test bij cursor uitvoeren** (`test.runAtCaret`) voert alleen
de test of het `describe`-blok uit waarin de cursor staat. De test bij de cursor wordt gevonden
via de aanroepen van `describe`, `context`, `suite`, `it` en `test` eromheen (met
`.only`, `.skip`, `.each` en dergelijke); als een naam onderweg geen gewone
string is, zoals een template met `${…}`, draait het hele bestand. De resultaten vullen
[Testresultaten](/docs/test-runner), en **Mislukte tests opnieuw uitvoeren** en
**Deze test opnieuw uitvoeren** voeren ze opnieuw uit met het eigen filter van de runner.

**Jest en Vitest.** Een pakket gebruikt Vitest als het een `vitest.config.*`-bestand
heeft of `vitest` tussen zijn afhankelijkheden noemt, anders Jest als het een
`jest.config.*`-bestand heeft, een afhankelijkheid `jest` of `jest-cli`, of een `"jest"`-sleutel in
zijn `package.json`. De runner moet in `node_modules` zijn geïnstalleerd (in het
pakket of een map erboven, zoals in een workspace); vóór `npm install` draait het
bestand onder `node --test`. Editora voert het eigen script van de runner uit onder de
Node.js die is gekozen [zoals voor Uitvoeren](#running), vanuit de pakketmap:
Jest met `--runInBand`, Vitest met `vitest run`, dat één keer draait in plaats van
te blijven kijken. Een test bij de cursor wordt op naam doorgegeven (`-t`).

**Deno.** Een testbestand in een [Deno-project](#running) (`test.ts`,
`*_test.ts`, `*.test.ts` en dergelijke) draait onder `deno test --allow-all`; een
test bij de cursor draait alleen met `--filter`. Een `Deno.test(…)` op het hoogste niveau of een
aanroep van `describe`, `it` of `test` is de test bij de cursor, omdat het filter van Deno
alleen tests op het hoogste niveau vindt.

**node:test.** Zonder een van beide runners draait een testbestand onder `node --test`.
De Uitvoeren-console toont het eigen leesbare rapport van node, terwijl Testresultaten een
TAP-rapport van dezelfde run leest. Een testbestand dat niet kan worden geladen, bijvoorbeeld door een
ontbrekende module, is een mislukte rij met de naam van het bestand, met de fout en de
stacktrace. Een overgeslagen of todo-test verschijnt als overgeslagen onder zijn eigen naam, met of
zonder reden. Mislukte tests opnieuw uitvoeren op een bestand dat niet kon worden geladen, voert het hele
bestand opnieuw uit.

## Debuggen

**Debuggen** op een JavaScript- of TypeScript-bestand (`.js`, `.mjs`, `.cjs`, `.ts`,
`.mts`, `.cts`, of een script met een `node`-shebang) draait het onder vscode-js-debug,
precies zo gestart als Uitvoeren het start: dezelfde Node.js, vlaggen, omgeving en
map, en voor TypeScript de tsx van het project of het gecompileerde bestand (zie
[Node.js-scripts](#running)). Die Node.js wordt gekozen zoals beschreven in
[Welke Node.js draait](#running): die van een configuratie zelf, dan de
`.nvmrc` of `.node-version` van een project, dan de kaart **Node.js** onder **Instellingen → Buildtools**,
dan `node` op je `PATH`. De eerste regel van de Debug-console is de opdracht die draait. Als dat
een gecompileerd bestand is dat ouder is dan de bron, zegt een rode regel dat: bouw het project
eerst om je laatste wijzigingen te debuggen. De kaart **JavaScript** onder **Instellingen →
Debugging** heeft een link naar de Node.js-kaart, en de regel **Gedetecteerd** ervan noemt de
versie van vscode-js-debug en de Node.js waarop het draait, zoals *gevonden (1.117.0 ·
Node.js v24.18.1)*.

- **TypeScript**-bestanden zonder tsx of gecompileerd bestand worden gedebugd op gewone
  Node.js 22.18 of nieuwer. Met een oudere Node.js zegt Debuggen dat. In een project
  dat zijn TypeScript compileert, stopt een breakpoint in een `.ts`-bron daar als
  het gecompileerde JavaScript draait, via de source maps ervan.
- **JSX- en TSX**-bestanden kunnen niet door Node.js worden uitgevoerd. Debug in plaats daarvan het
  gecompileerde JavaScript; een breakpoint in het `.jsx`- of `.tsx`-bestand stopt daar nog steeds via
  de source map.
- **Uitvoer en invoer.** Alle uitvoer komt in de Debug-console in de volgorde waarin het
  programma haar schreef, met de kleuren, inclusief `process.stdout.write` en
  vragen van `readline`. Uitvoer naar stderr wordt niet rood getoond, omdat die de
  stroom van stdout deelt om die volgorde te bewaren. Het programma kan regels lezen die je daar typt
  (zie
  [Programma-invoer in de Debug-console](/docs/debugging#program-input-in-the-debug-console)).
- De eigen modules van Node.js worden overgeslagen, dus Stap in gaat er niet in. In de
  aanroepstack worden de eigen frames van Node.js samengevouwen tot één rij, zoals *… 7 frames van
  runtime- of bibliotheekcode (klik om te tonen)*; klik erop om ze te zien.
- Code die via `eval` draait, opent alleen-lezen waar ze stopt, en neemt
  breakpoints voor de sessie (zie [Code zonder bestand](/docs/debugging-threads#code-without-a-file)).
  **Debuggen: Geladen bronnen…** toont de scripts van het programma
  ([Geladen bronnen en modules](/docs/debugging-threads#loaded-sources-and-modules)).
- [Lambdabreakpoints](/docs/debugging-breakpoints#lambda-breakpoints) stoppen binnen arrowfuncties en
  functie-expressies elke keer dat ze draaien.
- Elk breakpoint wordt geplaatst voordat het programma begint te draaien, dus een breakpoint op de
  eerste regels van het programma, of in een functie die het meteen aanroept, stopt ook bij de
  eerste run.
- Een breakpointvoorwaarde die geen geldig JavaScript is, markeert het breakpoint als
  afgewezen, en de console zegt eenmalig waarom.
- Kindprocessen en workerthreads tonen al hun threads. De statusregel
  noemt het bestand waarin een thread stopte, zoals *Onderbroken in worker.js —
  parent.js*.
- **Test bij cursor debuggen** (`test.debugAtCaret`) voert de test bij de cursor uit
  onder de runner van het pakket (zie [Tests](#tests)) en stopt bij de
  breakpoints ervan: Jest in één proces (`--runInBand`), Vitest met zijn workers
  gekoppeld zodra ze starten, of `node --test` met een naampatroon.
- **Deno.** Debuggen op een bestand van een [Deno-project](#running) draait het onder
  `deno run` (`deno test` voor een test, of Test bij cursor debuggen) met
  `--inspect-wait`, en vscode-js-debug koppelt eraan.
- [Uitvoerconfiguraties](/docs/run-debug#run-configurations) van het type **Node.js-script** en **npm-script**
  kunnen worden gedebugd, gestart zoals Uitvoeren ze start.

**Electron-apps.** In een pakket waarvan de afhankelijkheden `electron` noemen, met
Electron geïnstalleerd in `node_modules`, debugt Debuggen op het hoofdbestand van de app (de
`main` van het pakket) of op een bestand dat `electron` laadt (een venstermodule, een
preloadscript) de hele app, zoals de configuraties *Electron: Main* en
*Electron: Renderer* van VS Code samen doen: het hoofdproces onder de
debugger, en de vensters van de app gekoppeld, in een tweede sessie. Breakpoints
stoppen zowel in de bestanden van het hoofdproces als in de scripts van de pagina's, en **Stoppen**
beëindigt beide sessies en de app. De argumenten die zijn ingesteld met **Bestand: Uitvoeren met
argumenten…** gaan naar Electron. *Bestand uitvoeren* op dezelfde bestanden start de app, zoals
`npm start` (`electron .`) dat doet. Electron downloadt zijn programma de eerste keer
dat het start, niet bij `npm install`; tot dan zegt Editora dat, en
`npx install-electron` in de map van de app (of één keer `npm start`) haalt het op.

**Koppelen aan een draaiend programma.** Start Node.js met `--inspect` (bijvoorbeeld
`node --inspect server.js`) en voer dan **Debuggen: Koppelen aan draaiend programma…**
(`debug.attach`) uit op een JavaScript- of TypeScript-bestand. Het vraagt om de
`host:port` van de inspector, zoals `localhost:9229`. Eenmaal gekoppeld noemt de console
het adres, zoals *Gekoppeld aan 127.0.0.1:9229.* Een programma dat met `--inspect-brk` is gestart, wacht
vóór zijn eerste regel; koppelen start het niet, dus druk op Hervatten. De
lijst met eerdere adressen is alleen voor een JVM: op een JavaScript- of TypeScript-bestand
vragen Koppelen en **Debuggen: Opnieuw koppelen** allebei om het adres van de inspector.
[Aan proces koppelen](/docs/debugging-sessions#attach-to-process) toont in plaats daarvan de Node.js-programma's die met
`--inspect` zijn gestart, zodat je het adres niet nodig hebt.

vscode-js-debug zelf heeft Node.js 18 of nieuwer nodig om te draaien. Een oudere Node.js
die voor een project is gekozen, voert het programma nog steeds uit, terwijl vscode-js-debug draait op de
nieuwste Node.js 18 of nieuwer die nvm heeft, anders `node` op je `PATH`. Als
vscode-js-debug niet kan starten, of er geen Node.js wordt gevonden die nieuw genoeg is, zegt Debuggen dat
in plaats van zonder een woord te stoppen. **Installeren…** op de JavaScript-kaart
installeert alleen vscode-js-debug v1.117.0, een versie die met Editora is getest.

## Debuggen in een browser

**Debuggen: Debuggen in browser…** (`debug.browser`, in **Uitvoeren ▸ Starten en koppelen**)
opent een webpagina in Chrome, Edge of een andere Chromium-browser (Chromium, Brave,
Vivaldi) onder vscode-js-debug, of in Firefox onder vscode-firefox-debug, zoals VS
Code dat doet. Breakpoints in de scripts van de
pagina stoppen haar, met variabelen, aanroepstack, console-uitvoer, stappen en
evaluatie zoals bij een Node.js-programma, en via source maps stopt ook een breakpoint in
je TypeScript- of frameworkbron. De lijst biedt het HTML-bestand in
de editor aan (*Deze pagina: …*), de pagina's die je eerder hebt gedebugd, en **Een andere
pagina…**, dat om een URL vraagt, zoals `localhost:5173` van je ontwikkelserver.

**Debuggen: Starten / Hervatten** (`debug.start`) op een HTML-bestand serveert de map ervan zoals het
[live voorbeeld](/docs/html-live-preview) dat doet en opent de pagina in de
browser. Een HTML-bestand neemt breakpoints in zijn inline scripts.

**Debuggen: Aan browser koppelen…** (`debug.attachBrowser`, ook in **Uitvoeren ▸ Starten
en koppelen**), of **Debuggen: Koppelen aan draaiend programma…** op een HTML-bestand,
koppelt aan een Chrome of Edge die is gestart met `--remote-debugging-port=9222`; het
vraagt om de poort. Met Firefox gekozen koppelt het aan een Firefox die is gestart met
`-start-debugger-server 6000`, waarvan `about:config` debuggen op afstand toestaat
(`devtools.debugger.remote-enabled` en `devtools.chrome.enabled` aan,
`devtools.debugger.prompt-connection` uit). Een `chrome`-, `msedge`- of `firefox`-configuratie
in [launch.json](/docs/debugging-sessions#launchjson-configurations)
start of koppelt zoals in VS Code.

De browser draait met een eigen profiel van Editora, dat tussen sessies bewaard blijft, dus een
pagina waarop je bent ingelogd, blijft ingelogd en je dagelijkse profiel blijft ongemoeid.
Stoppen sluit de browser. **Webpagina's debuggen in**, op de JavaScript-kaart van
**Instellingen → Debugging**, kiest de browser; **Automatisch** neemt de browser van het HTML-voorbeeld
als dat een Chromium-browser is, anders de eerste van Chrome, Edge,
Chromium, Brave en Vivaldi die is geïnstalleerd, en Firefox als dat de enige
is. Als de gekozen browser niet wordt gevonden, wordt een andere gebruikt en zegt de statusbalk
dat. Safari kan op deze manier niet worden gedebugd.

**Firefox** heeft zijn debugger nodig, vscode-firefox-debug (de adapter van
*Debugger for Firefox* van VS Code), die op Node.js draait: de kaart **Firefox** van
**Instellingen → Debugging** vindt hem zoals daar ingesteld, anders in de eigen installatie van Editora,
anders in de extensie van VS Code, en **Installeren…** daarop downloadt versie 2.15.0.
Firefox draait ook met een eigen profiel van Editora, dat tussen sessies bewaard blijft. Een
`debugger;`-statement stopt in Firefox zoals in Chrome; de uitzonderingsbreakpoints ervan
zijn *Alle uitzonderingen*, *Niet-opgevangen uitzonderingen* en *Debugger
Statements*, de laatste standaard aan.

De browser heeft 30 seconden om te starten; de eigen `timeout` van een launch.json-configuratie
stelt een andere grens in. Als de debugger het opgeeft met de browser, of de
browser afsluit tijdens het starten, zegt de statusbalk dat en toont de Debug-console
de eigen fout van de debugger.
