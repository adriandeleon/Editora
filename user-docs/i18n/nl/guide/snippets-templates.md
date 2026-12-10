---
title: Fragmenten en sjablonen
description: "Vouw standaardtekst uit met fragmenten met tabstops, en zet nieuwe bestanden op vanuit sjablonen."
source: 8aca0b1f1e29
---

Editora heeft twee verwante manieren om niet steeds dezelfde standaardtekst te
hoeven typen: **fragmenten** voor uitbreidingen in de tekst, en
**bestandssjablonen** voor complete nieuwe bestanden. De twee hebben een
verschillende syntaxis: de tekst van een fragment gebruikt de tabstopsyntaxis
van VS Code / TextMate, en de tekst van een sjabloon is een bestand met benoemde
`${variable}` plaatshouders.

## Fragmenten

Typ een trigger en druk op **Tab**, of kies uit de lijst **Fragment: Invoegen…**
(`C-c i`). Na het uitvouwen:

- Plaatshouders zijn al geselecteerd, zodat je eroverheen kunt typen.
- **Tab** / **Shift-Tab** lopen door de velden, en spiegelingen worden direct
  bijgewerkt.
- Een keuzeveld toont een vervolgkeuzelijst.
- `$0` is waar de cursor terechtkomt als je klaar bent.
- Elk veld is omlijnd, spiegelingen zijn onderstreept, en de uiteindelijke
  cursorpositie is gemarkeerd. De statusbalk toont waar je bent, zoals in
  **Fragment 2/3**.
- **Esc**, een klik op dat segment van de statusbalk, of **Fragment: Tabstops
  verlaten** (`snippets.endSession`) verlaat de velden en behoudt de tekst. De
  cursor uit de velden bewegen doet hetzelfde, zodat Tab weer inspringt.

De tekst gebruikt de standaardsyntaxis: `$1`, `${1:default}`, spiegelingen (een
herhaald nummer), `${1|a,b|}` keuzes, en [variabelen](#snippet-variables).
Fragmenten worden meegeleverd voor 35 talen, plus een globale set die voor elk
bestand geldt. De TypeScript-set geldt ook voor JSX- en TSX-bestanden.

![De kiezer Fragment invoegen boven een Java-bestand: elke trigger (main, psvm, cmain, class, interface, record, enum, sealed, package, import, ctor, method) met zijn beschrijving en een voorbeeld van zijn tekst](/screenshots/docs/snippet-picker.png "Fragment: Invoegen… toont de fragmenten voor de taal van het bestand, elk met zijn trigger en een voorbeeld.")

### Uitvouwen met Tab

Een trigger kan een woord zijn (`fori`), een token met leestekens (`#include`),
of maximaal drie woorden (`else if`). Tab vouwt geen trigger uit binnen een
commentaar of een string, of in een CSV/TSV-bestand; daar springt het gewoon in.
Een naam die direct na een `.` wordt getypt, is een member, geen trigger, dus
Tab na `self.property`, `re.match` of `os.s` vouwt nooit een fragment uit, in
geen enkele taal.

In Markdown en platte tekst, waar triggers als `code`, `link`, `bold` of
`note` ook gewone woorden zijn, past Tab op dat het er geen midden in een zin
uitvouwt:

- Een fragment dat een eigen blok maakt (een kop, een citaat of melding, een
  lijst, een tabel, een omheind blok, of iets van meerdere regels) wordt alleen
  uitgevouwen als de trigger aan het begin van de regel staat, na eventuele
  inspringing of `>` citaattekens.
- Een trigger die alleen uit letters bestaat, wordt alleen uitgevouwen als hij
  alleen op zijn regel staat. Een trigger met cijfers of leestekens (`h2`, `;sig`), of een die
  vastzit aan het teken ervoor (`(code`), wordt overal uitgevouwen.

De aanvullingspopup biedt het fragment midden in een zin nog steeds aan, zodat
je het daar kunt kiezen.

Een volledig uitgetypte trigger gaat vóór andere aanvullingen. In Markdown en
platte tekst wordt er geen woordenboeksuggestie of inline AI-suggestie
overheen getoond, zodat Tab het fragment uitvouwt. Met een taalserver is het
fragment van de trigger de eerste en gemarkeerde rij van de aanvullingslijst,
zodat Tab of Enter het neemt.

De meegeleverde fragmenten `date` en `time` zijn gewone woorden, dus Tab alleen
laat ze met rust. Ze worden aangeboden in de aanvullingspopup en de lijst
**Fragment: Invoegen…**, en in Markdown en platte tekst als inline suggestie aan
het eind van een regel (`date → Current date (YYYY-MM-DD)`), die Tab accepteert.

### Shell-fragmenten

De meegeleverde shell-fragmenten volgen het script waarin ze worden uitgevouwen.
In een script waarvan de regel `#!` een POSIX-shell zonder de `[[ ]]` van bash
noemt (`sh`, `dash`, `ash` of `posh`), schrijven `if`, `elif`, `while` en
`until` hun test als `[ condition ]` in plaats van `[[ condition ]]`. Zonder
regel `#!` wordt een script als bash behandeld.

De triggers zijn onder meer `if`, `elif` (ook `elseif`), `else`, `for_in`, `for_i`,
`while`, `until`, `case`, `function`, `arith` (ook `expr`, voor `$(( … ))`),
`echo`, `read` en `break`. Het fragment `case` zet elke `;;` op het niveau van
de body van zijn item, zoals de editor er een inspringt die je zelf typt.

Een aantal van deze triggers zijn ook shell-sleutelwoorden. Daarom sluit in een
shellscript **Enter** op een aanvullingsrij die alleen het woord herhaalt dat je
net typte de popup en begint een nieuwe regel: `else` typen, even wachten en dan
op Enter drukken geeft een nieuwe regel, niet het fragment `else`. **Tab** vouwt
het nog steeds uit, en Enter neemt nog steeds een langere rij zoals `elseif`.

**Instellingen → Fragmenten → Fragmenten uitbreiden met Tab** (standaard aan,
ook **Beeld: Fragment uitbreiden met Tab in-/uitschakelen**, `view.toggleSnippetTabExpansion`) zet het
uitvouwen met Tab helemaal uit. Fragmenten komen dan alleen nog uit de
aanvullingspopup en **Fragment: Invoegen…**.

### Python-fragmenten

De meegeleverde Python-fragmenten dekken de gebruikelijke statements: `def` en `defs` (een
methode met `self`), `deft` en `defst` (met een returntype), `class`, `classd`
(met een basisklasse) en `classi` (met een docstring en een `__init__`), `if`,
`elif`, `else`, `ifelse`, `ifmain` (de guard `if __name__ == "__main__":`),
`for`, `forr` (over een `range`), `while`, `with`, `try`, `trya`, `tryf` en
`tryef` (met blokken `else` en `finally`), `except`, `exceptas`, `match`,
`case`, `casew` (de wildcard `case _:`), `lambda`, `property`, `import` en
`fromim`. De `except` bodies gooien opnieuw met een kale `raise`, die de
oorspronkelijke traceback behoudt. `#env` schrijft een regel `#!/usr/bin/env python3`, en `#cell`
en `#mark` schrijven celmarkeringen `# %%`.

Een paar schrijven een stuk van een regel: `self` schrijft `self.`, `dunder` een
naam in de stijl van `__init__` met de naam geselecteerd, `doc` een docstring waarvan de afsluitende
aanhalingstekens op de volgende regel staan en `##` een docstring van één regel, en `#ignore` een commentaar `# pyright: ignore[]`
met de cursor tussen de haken. Geen enkele Python-trigger is één teken, dus
Tab na een losse `s` of `#` springt in.

Een aantal hiervan is genoemd naar een sleutelwoord (`try`, `if`, `for`). Als de
popup een fragment toont dat alleen het woord herhaalt dat je typte, beëindigt
Enter de regel zoals gewoonlijk; druk op Tab om het fragment uit te vouwen.

### Java-fragmenten

De meegeleverde Java-fragmenten dekken:

- **Declaraties:** `class`, `interface`, `record` en `enum`, genoemd naar het
  bestand, `sealed` (een sealed interface met twee record-implementaties),
  `package` (het package van de map onder `src/main/java` of
  `src/test/java`), `import`, `ctor` (een constructor voor de klasse van het bestand),
  `main` (ook `psvm`) en `cmain` (de `void main()` van een compact
  bronbestand).
- **Methoden en velden:** `method`, `static_method` en `field` (elk met een
  keuze van toegangsmodifier), `private_method`, `public_method`,
  `protected_method`, `private_static_method`, `public_static_method`,
  `private_field`, `protected_field`, `public_field`, `const` (ook `psf`, een
  `static final` constante) en `new`.
- **Uitvoer en logging:** `sysout` (ook `sout`), `soutv` (een waarde met haar
  naam), `souf` (ook `printf`), `syserr` (ook `serr`), `ioprintln` (ook
  `iop`) en `ioreadln` voor de klasse IO van JDK 25, `logger` (een veld `System.Logger`,
  zonder dependency) en `slf4j` (een SLF4J-loggerveld met zijn
  imports).
- **Statements:** `if`, `ifelse`, `ifnull` (ook `ifn`), `ifnotnull` (ook
  `inn`), `instanceof` (ook `inst`, met een patroonvariabele), `switch` (met
  pijl-cases), `switchexpr` (ook `sw`), `fori`, `forr` (aftellend),
  `foreach` (ook `iter`), `formap` (over de entries van een map), `while`,
  `dowhile`, `try_catch`, `try_finally`, `try_resources` (ook `twr`), `throw`
  (ook `thr`) en `synchronized`.
- **Expressies en threads:** `lambda`, `stream` (een pipeline met filter, map en
  toList), `textblock` (ook `tb`), `vthread` (start een virtuele thread) en
  `vexecutor` (een executor met een virtuele thread per taak, gesloten als hij klaar is).
- **JUnit 5:** `test`, `ptest` (een geparametriseerde test), `beforeeach`,
  `aftereach` en `assertthrows`.

**Omringen met.** Selecteer hele regels en kies `if`, `ifelse`, `ifnull`,
`ifnotnull`, `fori`, `forr`, `foreach`, `while`, `dowhile`, `try_catch`,
`try_finally`, `try_resources` of `synchronized`, en de regels worden de body
van het blok, opnieuw ingesprongen zodat ze passen. **Code ▸ Omringen met…**
(`snippets.surround`; Ctrl+Alt+T, ⌥⌘T op macOS, in het IntelliJ-sneltoetsenschema) toont
alleen de fragmenten die een selectie omringen; zonder selectie omringt het de
huidige regel, en een selectie over meerdere regels omringt de hele regels die
ze raakt. Esc geeft je de cursor en selectie terug die je had. **Fragment:
Invoegen…** (Ctrl+J, ⌘J op macOS, in het IntelliJ-sneltoetsenschema) biedt dezelfde
fragmenten tussen alle andere aan, en zonder selectie worden ze gewoon
uitgevouwen. Elk fragment dat
`$TM_SELECTED_TEXT` gebruikt, omringt een selectie op dezelfde manier: een
variabelewaarde van meerdere regels neemt de inspringing over van de regel waarop
ze staat.

De Java-taalserver biedt eigen templates aan onder een aantal van dezelfde
namen (`sysout`, `fori`, `try_catch` en andere). Een servertemplate met dezelfde
naam als een van je fragmenten, meegeleverd of van jezelf, wordt weggelaten uit
de aanvullingslijst, zodat de popup één rij voor de trigger toont: het fragment
dat Tab uitvouwt.

### HTML-fragmenten

De HTML-fragmenten dekken de elementen op naam (`div`, `ul`, `table`, `form`,
`video` en de rest), plus `div.`, `div#` en `div.#` (en hetzelfde voor `p`,
`ul` en `ol`) voor een element met een klasse, een id of beide.

- `!` en `html5` voegen een hele pagina in. Het eerste veld is de waarde van `lang`
  (`en`), en de cursor eindigt in de `<body>`. `html5` koppelt ook een stylesheet.
- `doctype` voegt `<!DOCTYPE html>` in, en `link` een stylesheetlink
  (`<link rel="stylesheet" href="">`).
- Verouderde elementen (`big`, `command`, `keygen`, `menuitem`) worden niet aangeboden.

In een HTML-pagina volgen de aangeboden fragmenten de plek waar je typt:
CSS-fragmenten binnen een `<style>`, JavaScript-fragmenten binnen een `<script>`, en geen
binnen een tag, dus `col` in een stylesheet biedt `color` aan in plaats van `<col>`.
Waar je bent, wordt teruggelezen tot de starttag `<script>` of `<style>`, tot
100.000 tekens terug, zodat een lang inline script nog meetelt. HTML-sjablonen
(Jinja, Twig, ERB…) en Handlebars-bestanden krijgen de HTML-fragmenten. Waar geen
fragment overeenkomt, vouwt Tab een [Emmet-afkorting](/docs/html#emmet) uit.

### XML-fragmenten

De 25 XML-fragmenten dekken:

- **Markup:** `?xml` (de XML-declaratie), `tag` (een element waarvan de naam
  wordt gespiegeld in de eindtag), `tagc` (zelfsluitend), `taga` (met één attribuut),
  `tagb` (de inhoud op eigen ingesprongen regels), `attr`, `comment`, `cdata` en
  `pi` (een processing instruction).
- **Een grammatica koppelen:** `xsi` (een XSD zonder target namespace), `xsins` (een
  XSD met een target namespace), `xml-model` (een RELAX NG- of ander schema) en
  `doctype` (een externe DTD).
- **XSD:** `xsschema`, `xselement`, `xscomplex` (een element met een complex type
  en een sequence), `xsattribute` en `xssimple` (een simple type beperkt tot een
  opsomming).
- **XSLT:** `xslstylesheet`, `xsltemplate`, `xslvalue`, `xslforeach`, `xslif`,
  `xslchoose` en `xslapply`.

`tag`, `taga`, `tagb`, `comment`, `cdata`, `xscomplex`, `xsltemplate`,
`xslforeach`, `xslif` en `xslchoose` omringen de selectie, dus **Omringen met**
werkt in XML: selecteer een paar regels en omring ze met een element, een
commentaar, CDATA of een XSLT-blok.

### Maven-pom-fragmenten

Een `pom.xml` (of elk bestand dat
[als pom wordt weergegeven](/docs/previews#maven-poms)) krijgt eigen fragmenten bovenop
de XML-fragmenten: `dep` (een dependency met group, artifact en versie), `depm` (een
dependency zonder versie, beheerd door een parent of BOM), `dept` (een
dependency met test-scope), `bom` (een BOM-import voor `<dependencyManagement>`),
`plugin` (een plugin met een blok `<configuration>`), `exec` (een `<execution>`
die een goal aan een fase koppelt), `profile` (een profiel dat door een property wordt geactiveerd),
`prop` (een item in `<properties>` waarvan de naam in de afsluitende tag wordt gespiegeld),
`module` en `repo`. Ze staan in `maven-pom.json`, dus je eigen fragmenten gaan in
`snippets/maven-pom.json`.

### Fragmentvariabelen

Een variabele schrijf je als `$NAME` of `${NAME}`, en `${NAME:default}` geeft een
waarde voor als hij leeg is. Een `$name` die Editora niet kent, blijft in de tekst
staan zoals getypt.

| Variabelen | Waarde |
| --- | --- |
| `TM_FILENAME`, `TM_FILENAME_BASE`, `TM_DIRECTORY`, `TM_FILEPATH` | De naam van het bestand, de naam zonder extensie, de map en het volledige pad |
| `RELATIVE_FILEPATH` | Het pad van het bestand ten opzichte van het project |
| `WORKSPACE_NAME`, `WORKSPACE_FOLDER` | De naam en de map van het project dat geopend is in het venster van het fragment (leeg zonder project, en in een naamloze buffer) |
| `TM_SELECTED_TEXT`, `SELECTION` | De selectie toen het fragment werd ingevoegd |
| `TM_CURRENT_LINE`, `TM_CURRENT_WORD` | De regel en het woord bij de cursor |
| `TM_LINE_INDEX`, `TM_LINE_NUMBER` | De regel van de cursor, geteld vanaf 0 en vanaf 1 |
| `CLIPBOARD` | De tekst op het klembord |
| `CURRENT_YEAR`, `CURRENT_YEAR_SHORT`, `CURRENT_MONTH`, `CURRENT_MONTH_NAME`, `CURRENT_MONTH_NAME_SHORT`, `CURRENT_DATE`, `CURRENT_DAY_NAME`, `CURRENT_DAY_NAME_SHORT` | Delen van de datum van vandaag |
| `CURRENT_HOUR`, `CURRENT_MINUTE`, `CURRENT_SECOND`, `CURRENT_SECONDS_UNIX`, `CURRENT_TIMEZONE_OFFSET` | Delen van de huidige tijd |
| `UUID`, `RANDOM`, `RANDOM_HEX` | Een willekeurige UUID, zes willekeurige cijfers, zes willekeurige hexadecimale cijfers |
| `LINE_COMMENT`, `BLOCK_COMMENT_START`, `BLOCK_COMMENT_END` | De commentaartekens van de taal van het bestand |

### Je eigen fragmenten

Gebruikersfragmenten staan in je configuratiemap onder `snippets/<language>.json` (of
`global.json`). Fragmenten worden op naam samengevoegd in de volgorde meegeleverd,
plug-in, gebruiker, dus je eigen fragment vervangt een meegeleverd fragment of een
plug-infragment met dezelfde naam. Als twee fragmenten een trigger delen, blijven
ze allebei in de aanvullingspopup en de kiezer, en vouwt Tab het jouwe uit vóór
dat van een plug-in of een meegeleverd fragment. Drie opdrachten beheren ze:

- **Fragment: Beheren…** opent **Instellingen → Fragmenten**, waar je ze
  toevoegt, bewerkt en verwijdert zonder de JSON aan te raken. De lijst heeft een
  filter en een kolom met triggers, en de kiezer **Taal** toont elke taal die
  Editora kent, zodat je fragmenten kunt beginnen voor een taal die er nog geen heeft.
- **Fragment: Gebruikersfragmenten bewerken…** opent het bestand voor de huidige
  taal. Het wordt opnieuw geladen als je opslaat.
- **Fragment: Fragmenten opnieuw laden** neemt wijzigingen over zonder herstart.

De pagina Fragmenten heeft geen knop Opslaan. Een wijziging wordt toegepast als je
op Enter drukt, als je het veld verlaat, of kort nadat je stopt met typen. Een
nieuwe **Naam** wordt alleen toegepast bij Enter of als je dat veld verlaat,
zodat een half getypte naam het fragment nooit hernoemt. **Verwijderen** vraagt
het eerst voordat het een van je fragmenten verwijdert. Een trigger mag geen
spatie bevatten, omdat Tab hem dan nooit zou kunnen uitvouwen: het veld
**Triggers** wordt rood en zegt waarom, en er wordt niets opgeslagen totdat je
het oplost.

Een wijziging op de pagina Fragmenten herschrijft het hele taalbestand als
gewone JSON, dus eventueel commentaar erin gaat verloren. Als het bestand
commentaar bevat, vraagt Editora het vóór de eerste wijziging; **Nee** schrijft
niets en laat het bestand zoals het was. Om je commentaar te behouden, bewerk je
het bestand in plaats daarvan met **Fragment: Gebruikersfragmenten bewerken…**.

Het formaat is de fragment-JSON van VS Code, en de lezer is coulant met
bestanden uit de praktijk. Een fragment kan meerdere triggers hebben: een array `prefix` in de
JSON, of een door komma's gescheiden lijst in het veld **Triggers** in Instellingen. Een veld `scope`
(een door komma's gescheiden lijst met taal-id's) beperkt een fragment tot die
talen. Een bestand met een fout wordt gemeld met zijn naam, de reden en de
regel, en alleen het foute item wordt overgeslagen.

Een fragmentbestand dat Editora schrijft, bevat `"schemaVersion": 1`, wat aangeeft in welk
formaat het is. Een bestand zonder die markering laadt zoals voorheen en krijgt
de markering de volgende keer dat Editora het opslaat. Een fragmentbestand dat
door een nieuwere Editora in een nieuwer formaat is geschreven, wordt niet
geladen: het blijft precies zoals het is, er wordt een kopie naast bewaard
(`java.json.v2.bak`, bijvoorbeeld), opslaan erin wordt geweigerd, en
[Instellingensynchronisatie](/docs/settings-sync) voegt het niet samen.

### Een meegeleverd fragment wijzigen of uitschakelen

Meegeleverde fragmenten staan in **Instellingen → Fragmenten** naast de jouwe.
Als je er een bewerkt, wordt je eigen versie onder dezelfde naam opgeslagen, die
het meegeleverde fragment onder al zijn triggers vervangt; **Verwijderen** brengt
het meegeleverde fragment terug. **Uitschakelen** zet een fragment uit zonder
iets te verwijderen, en **Inschakelen** zet het terug. In de JSON is een
uitgeschakeld meegeleverd fragment een item met de naam van dat fragment en
`"disabled": true`.

## Bestandssjablonen

**Nieuw bestand uit sjabloon** (`C-c C-n`, ook een knop op de werkbalk) zet een
bestand, of een hele set bestanden, op vanuit een herbruikbaar sjabloon. Een
kiezer kiest het sjabloon en toont waar elk sjabloon vandaan komt (meegeleverd,
van jou of van een plug-in), daarna vraagt een kleine wizard om de variabelen die
het declareert en die Editora niet zelf kan invullen.

![De kiezer Nieuw bestand uit sjabloon: Java Class, Java Compact Source, HTML Page, Markdown Document, Python Script, Node.js Script, Shell Script, Zsh Script, JUnit 5 Test en meer, elk gemarkeerd als Meegeleverd met een beschrijving](/screenshots/docs/template-picker.png "Nieuw bestand uit sjabloon toont waar elk sjabloon vandaan komt en wat het maakt.")

Editora levert 37 sjablonen mee:

- **Code:** een Java-klasse, een compact Java-bronbestand, een JUnit 5-test, een
  Java-shebangscript (een bestand zonder extensie dat de launcher `java` direct
  uitvoert), een Maven `pom.xml` (in de vorm van quickstart: Java 21, JUnit 5 via
  zijn BOM, Surefire 3), een Python-script, een pytest-testmodule, een
  Node.js-script, shell- en Zsh-scripts, een HTML-pagina (**HTML Page**), en een
  HTML-pagina met een stylesheet die ze koppelt (**HTML Page + CSS**), allebei met `<!DOCTYPE html>`,
  `UTF-8` en de viewport-meta.
- **XML:** een XML Schema (XSD) met een target namespace en één element, een
  XSLT-stylesheet met het identity template, en een XML-document dat aan een schema gekoppeld is
  (`xsi:noNamespaceSchemaLocation`), zodat de
  [XML-server](/docs/xml#language-server) het vanaf het begin valideert en aanvult.
- **Bestanden die Editora weergeeft of uitvoert:** een Markdown-document, een
  Typst-document (los, of met de pagina-instellingen in een herbruikbare `template.typ`), een
  Mermaid-diagram, een Markwhen-tijdlijn, en HTTP-verzoeken met `@assert`- en `@capture`
  controles plus omgevingsbestanden voor dev en prod.
- **Schrijven:** een README, een changelog in het formaat van Keep a Changelog,
  een architecture decision record, een blogpost met YAML-front matter, en
  vergadernotities.
- **Projectbestanden:** de MIT-licentie (met dit jaar en je auteursnaam) en
  de Apache 2.0-licentie, `.gitignore`-bestanden voor Java, Python en Node, een
  `.editorconfig`, GitHub-sjablonen voor issues en pull requests, en een
  multi-stage Java-Dockerfile, los of met een `compose.yaml` en `.dockerignore`.
- **Projecten:** een Python-project en een Node.js-TypeScript-project (dat
  TypeScript 5.9 installeert; zie [waarom](/docs/javascript-typescript#language-server)). De
  `npm start` van het TypeScript-project voert `tsx src/index.ts` uit, en zijn `npm test`
  voert `node --import tsx --test` uit op de bestanden `src/**/*.test.ts`; `tsx`,
  `typescript` en `@types/node` zijn de dev-dependencies, en `npm run build` compileert naar
  `dist/` met `tsc`.

Elk veld dat de wizard toont, is al ingevuld, dus op **Aanmaken** drukken zonder
iets te veranderen levert een werkend bestand op.

### Syntaxis van sjablonen

De tekst van een sjabloon is een bestand, geen fragment. Precies drie vormen zijn
speciaal, in een tekst, een bestandsnaam of een pad:

| Vorm | Betekenis |
| --- | --- |
| `${variable}` | Een variabele: een ingebouwde, of een waar de wizard om vraagt |
| `${variable:default}` | Hetzelfde, met de waarde die wordt gebruikt als niets er een levert. De wizard vult die vooraf in. |
| `${cursor}` | Waar de cursor terechtkomt als het bestand opent. Het wordt uit de tekst verwijderd. |

Al het andere wordt geschreven zoals het is: `$1`, `$HOME`, `$@`, `${arr[0]}`, `$(date)`
en backslashes zijn letterlijk, dus shell- en awk-inhoud hoeft niet te worden
geëscapet. Om een letterlijke `${name}` te schrijven, verdubbel je de dollar: `$${name}`.

Deze variabelen worden voor je ingevuld in plaats van gevraagd: `${author}`,
`${projectName}`, `${packageName}`, `${packageDeclaration}`, `${fileName}`,
`${baseName}`, `${extension}`, `${date}`, `${year}` en `${time}`.
`${packageDeclaration}` is een hele regel `package x.y;` gevolgd door een lege regel,
of niets als het bestand buiten een package staat. De fragmentvariabelen die
beginnen met `TM_` of `CURRENT_` werken ook in sjablonen.

### De wizard

De wizard vraagt naar elke variabele die niet ingebouwd is, plus de ingebouwde
die hij niet kan afleiden. Daaronder valt de hoofdnaam van het sjabloon (de
klassenaam, de basisnaam van het bestand, of het package) als de bestandsnaam
ervan afhangt, en de projectnaam als er geen project open is. Velden hebben
leesbare labels: een sjabloon kan zijn eigen labels leveren, en anders wordt een naam als
`issueTitle` getoond als *Issue title*.

De wizard heeft een veld **Map** (met een knop Bladeren…). Voor een sjabloon met
één bestand is het optioneel: laat het leeg om een niet-opgeslagen buffer te
maken, of kies een map om het bestand naar schijf te schrijven. Een sjabloon met
meerdere bestanden vereist een map. **Nieuw → Uit sjabloon…** aanroepen vanuit
het rechtsklikmenu van een projectmap vult die map vooraf in. De twee werkwijzen
zijn ook de opdrachten `template.new` en
`template.newInFolder`.

Voordat er iets wordt geschreven, toont de wizard de bestanden die al in de
map bestaan. Die blijven zoals ze zijn; nogmaals op **Aanmaken** drukken maakt
alleen de ontbrekende aan. Een sjabloon overschrijft nooit een bestand. Als het
klaar is, opent het bestand dat `${cursor}` bevat met de cursor op die plek.

Aangemaakte bestanden eindigen met een regeleinde en volgen de
[`.editorconfig`](/docs/editorconfig) van het project: de regeleinden, en de
`indent_style` en `indent_size`. De tekst van sjablonen is geschreven met
inspringniveaus van vier spaties, en elk niveau wordt een tab of het ingestelde
aantal spaties. Een shellscript is de uitzondering voor regeleinden: het wordt
altijd met LF geschreven, omdat bash geen script met CRLF-regeleinden kan uitvoeren.

Het sjabloon **Node.js Script** schrijft een `.js` bestand met een shebang
`#!/usr/bin/env node` en een `async function main(args)`. Een fout die vanuit `main` wordt gegooid,
wordt afgedrukt en zet een exitcode die niet nul is. Het draait vanaf zijn ▶ in
de marge (zie [Node.js-scripts](/docs/javascript-typescript#running)). **Nieuw ▸ Scripts ▸
Node.js** in het rechtsklikmenu van de projectboom maakt hetzelfde soort bestand
aan zonder de wizard.

Een bestand dat begint met `#!`, zoals de shell-, Zsh- en Node.js-scripts, wordt
op Linux en macOS uitvoerbaar aangemaakt. Op een bestandssysteem zonder die
permissie (Windows, FAT, sommige netwerkschijven) zegt de statusbalk dat: voer
het script uit met zijn interpreter (`bash tool.sh`), en markeer het in Git als
uitvoerbaar met
`git update-index --chmod=+x tool.sh`.

### Java-packages

Een Java-sjabloon dat in een map wordt aangemaakt, krijgt het package van die
map. Editora zoekt naar een map `src/main/java` of `src/test/java` boven het bestand, of een gewone
`src` direct onder de projectroot, en leest het package af uit het pad daaronder.
Het zoeken stopt bij de projectroot, en mappen zoals
`src/main/resources` zijn geen bronroots. Het sjabloon Java Class schrijft de
bijbehorende regel `package`, of geen buiten een package.

### Je eigen sjablonen

Zet JSON-bestanden met sjablonen in je configuratiemap onder `templates/`. De
bestandsnaam zonder `.json` is de id van het sjabloon, en sjablonen overschrijven elkaar per id in
de volgorde meegeleverd, plug-in, gebruiker. De auteursnaam die `${author}` gebruikt, komt uit
**Instellingen → Sjablonen → Auteur** (standaard je gebruiker van het besturingssysteem).

- **Sjabloon: Beheren…** opent **Instellingen → Sjablonen** om sjablonen met één
  bestand toe te voegen, te bewerken of te verwijderen, inclusief die van
  plug-ins. Als je een meegeleverd sjabloon of een plug-insjabloon bewerkt,
  wordt een kopie in je map `templates/` opgeslagen die het overschrijft;
  **Verwijderen** vraagt het eerst, verwijdert je kopie, en het origineel komt
  terug. Er is geen knop Opslaan: een wijziging wordt toegepast bij Enter, als je
  het veld verlaat, of kort nadat je stopt met typen. De **Id** is de
  bestandsnaam, dus die wordt alleen toegepast bij Enter of als je het veld
  verlaat, en een lege Id behoudt de oude.
- **Sjabloon: Gebruikerssjablonen bewerken…** (`template.editUser`) opent een lijst: kies
  een van je sjablonen om als JSON te openen, kies **Nieuw sjabloon…** voor een
  startbestand, of kies **Aanpassen** bij een meegeleverd sjabloon of een
  plug-insjabloon om het naar je map te kopiëren. Sjablonen met meerdere
  bestanden worden zo bewerkt.
- **Sjabloon: Sjablonen opnieuw laden** leest de map opnieuw in. Een
  sjabloonbestand opslaan in Editora past het meteen toe.

Een sjabloon met één bestand ziet er zo uit:

```json
{
  "name": "Java Class",
  "description": "A public Java class with a main method",
  "language": "java",
  "fileName": "${className:Main}.java",
  "labels": { "className": "Class name" },
  "body": ["${packageDeclaration}public class ${className:Main} {", "    ${cursor}", "}"]
}
```

- `name` is verplicht. `body` is een string of een array van regels.
- `fileName` is de naam van het aangemaakte bestand en mag variabelen bevatten.
- `language` stelt de grammatica van het aangemaakte bestand in als de naam alleen
  er geen selecteert.
- `labels` koppelt een variabele aan het label dat het bijbehorende wizardveld toont.
- Een sjabloon met meerdere bestanden heeft `"files": [{ "path": "...", "body": "..." }]`
  in plaats van `fileName` en `body`. Paden zijn relatief ten opzichte van de gekozen map, mogen
  variabelen bevatten, en kunnen niet buiten die map leiden.

Een bestand dat niet deze vorm heeft, wordt overgeslagen. De kiezer en **Sjabloon:
Sjablonen opnieuw laden** noemen het bestand, de reden, en de regel van een
JSON-syntaxisfout.

Een sjabloon dat je opslaat, bevat `"schemaVersion": 1`, wat aangeeft in welk formaat het
is; een sjabloon zonder die markering laadt zoals voorheen. Een sjabloon dat door
een nieuwere Editora in een nieuwer formaat is geschreven, wordt niet geladen: het
blijft precies zoals het is, en er wordt een kopie naast bewaard
(`<id>.json.v2.bak`, bijvoorbeeld).

### Een project beginnen

**Nieuw project uit sjabloon** (`project.newFromTemplate`) gebruikt een sjabloon
met meerdere bestanden om een project te beginnen. Kies het sjabloon en vul
daarna een **Projectnaam** en een **Locatie** in; de wizard toont de map die hij
aanmaakt. Editora maakt
`<location>/<name>` aan, schrijft de bestanden van het sjabloon daarin, en opent de map als
project in een eigen venster op het hoofdbestand van het sjabloon. De locatie is
standaard de map naast het actieve project, of je thuismap. Een map die al
bestaat en niet leeg is, wordt geweigerd. De naam die je invult, is
`${projectName}` en, in een vorm die geldig is voor een package (`my-app` wordt `my_app`),
de standaardwaarde voor `${packageName}`.

Het sjabloon **Python Project** schrijft een `src` indeling: `src/<package>/` met
`__init__.py` en `main.py`, een `tests/test_main.py` die draait met `unittest` of
pytest, een `pyproject.toml` met een consoleopdracht voor `main()` en de
pytest-instellingen die `src/` vinden, een `.gitignore`, en een README. De
opdrachten in de README werken op het verse project: maak een virtuele omgeving met
`python3 -m venv .venv`, installeer het package daarin met `pip install -e .`,
voer het daarna uit met `python -m <package>.main` (of de geïnstalleerde opdracht) en test
het met `python -m unittest discover -s tests` of `pytest`.

Het sjabloon **Node.js TypeScript Project** schrijft een module, een `node:test`
test, `package.json`, `tsconfig.json`, een `.gitignore`, en een README. Elk ander
sjabloon met meerdere bestanden, ook die van jou, verschijnt in dezelfde kiezer.

## Nieuwe bestanden per type

**Bestand: Nieuw bestand van type…** (`file.newFileOfType`, ook **Nieuw** in het
rechtsklikmenu van de projectboom) maakt een leeg of minimaal bestand van een
gekozen soort (een Java-klasse, -interface, -record of -enum, een Markdown-bestand, een Python-script,
YAML, enzovoort) in de huidige map. Het vraagt alleen om een naam.

- De extensie van het type wordt toegevoegd, tenzij de naam al op een bekende eindigt, dus
  `release-1.2` als Markdown-bestand wordt `release-1.2.md`.
- Een Java-type krijgt de regel `package` van zijn map, zoals beschreven onder
  [Java-packages](#java-packages).
- Een Shell-bestand begint met `#!/usr/bin/env bash` en `set -euo pipefail`, en een
  Zsh-bestand met `#!/usr/bin/env zsh`, `emulate -L zsh` en
  `setopt errexit nounset pipefail` (dezelfde preambule als het sjabloon Zsh
  Script). De cursor wacht na een lege regel. Beide worden uitvoerbaar aangemaakt,
  en net als sjablonen volgen ze `.editorconfig`.
- Een Python-bestand begint zoals het sjabloon Python Script: een regel
  `#!/usr/bin/env python3`, een docstring, een functie `main()` en een guard
  `if __name__ == "__main__":`, met de cursor in `main()`. Het wordt ook
  uitvoerbaar aangemaakt.
- **HTML** begint met een HTML5-pagina: de doctype, `lang="en"`, de meta's voor
  charset en viewport, en een `<title>` met de naam die je typte, met de cursor
  in de `<body>`.
- **XML** begint met een XML-declaratie en een element `<root>`, met de cursor
  erbinnen. **XML Schema** (`.xsd`) begint met een `xs:schema` en één
  element, **XSLT** (`.xsl`) met een stylesheet met het identity template,
  en **SVG** met een element `<svg>` en zijn `viewBox`.
- Een naam die niet kan werken, wordt geweigerd met de reden: een naam die Windows reserveert
  (`CON`, `NUL`, `COM1`), een van de tekens `< > : " | ? *`, een punt of spatie
  aan het eind, of een naam die begint met `~`. Voor Java-types wordt ook een
  sleutelwoord of een naam met een andere extensie (`Foo.txt`) geweigerd.

## Overlap met automatisch aanvullen

Fragmentprefixen verschijnen ook bij [automatisch aanvullen](/docs/languages#autocomplete):
een fragment accepteren uit de aanvullingspopup start een volledige sessie met
tabstops in plaats van platte tekst in te voegen.
