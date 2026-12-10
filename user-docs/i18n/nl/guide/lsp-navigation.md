---
title: Code navigeren en lezen
description: "Ga naar definitie, verwijzingen, symbolen, aanroep- en typehiërarchie, hover, signatuurhulp, inlay-hints, codelenzen en diagnostiek van een taalserver."
source: f992b4dadda2
---

Wat een [taalserver](/docs/lsp) toevoegt om je weg door code te vinden en haar te lezen.

## Navigatie

| Functie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Ga naar definitie | `lsp.gotoDefinition` | `M-.` | CUA, Sublime Text, VS Code: F12; IntelliJ: Ctrl+B |
| Definitie bekijken | `lsp.peekDefinition` | (palet) | VS Code: Alt+F12; IntelliJ: Ctrl+Shift+I |
| Ga naar definitie in splitsing | `lsp.gotoDefinitionInSplit` | (palet) | — |
| Ga naar implementatie | `lsp.gotoImplementation` | `C-c l i` | VS Code: Ctrl+F12; IntelliJ: Ctrl+Alt+B |
| Ga naar typedefinitie | `lsp.gotoTypeDefinition` | `C-c l d` | IntelliJ: Ctrl+Shift+B |
| Ga naar declaratie | `lsp.gotoDeclaration` | (palet) | — |
| Verwijzingen zoeken | `lsp.findReferences` | `M-S-/` | CUA, VS Code: Shift+F12; IntelliJ: Alt+F7 |
| Ga naar symbool in werkruimte | `lsp.gotoSymbol` | `M-g s` | Sublime Text: Ctrl+Shift+R; VS Code: Ctrl+T; IntelliJ: Ctrl+N |
| Aanroephiërarchie | `lsp.callHierarchy` | `C-c l c` | IntelliJ: Ctrl+Alt+H |
| Typehiërarchie | `lsp.typeHierarchy` | `C-c l h` | IntelliJ: Ctrl+H |
| Volgend / vorig probleem | `lsp.nextProblem`, `lsp.previousProblem` | `M-g M-n`, `M-g M-p` | CUA, Sublime Text, VS Code: F8; IntelliJ: F2 |
| Probleem bij cursor tonen | `lsp.problemAtCaret` | `C-c l e` | IntelliJ: Ctrl+F1 |

De kolom **Emacs-toets** is het standaard Emacs-sneltoetsenschema; **Andere sneltoetsenschema's** geeft
de toetscombinaties die de sneltoetsenschema's CUA, Sublime Text, VS Code en IntelliJ IDEA koppelen (— waar
geen enkele dat doet). Op macOS gebruiken die meestal ⌘ voor Ctrl; het
[sneltoetsenoverzicht](/keybindings) toont elk sneltoetsenschema.

![Shelf.java met de cursor op discountFor en het toolvenster Verwijzingen eronder: 2 verwijzingen naar discountFor in 2 bestanden, één in Shelf.java op 48:41 met de regel, en één in ShelfTest.java](/screenshots/docs/lsp-references.png "Verwijzingen zoeken in een Java-project, gegroepeerd per bestand.")

In de toolvensters Verwijzingen en Hiërarchie heeft het rechtermuisknopmenu van een rij (of de
Menu-toets, Shift+F10) Openen en Kopiëren, en de Kopiëren-toets kopieert de geselecteerde rij;
de opdrachten zijn Verwijzingen: Verwijzing openen / Regel kopiëren
(`references.openSelected`, `references.copySelected`) en Hiërarchie: Declaratie
openen / Naam kopiëren (`hierarchy.openSelected`, `hierarchy.copySelected`).

De opdrachten voor ga naar, verwijzingen en hover staan ook in het rechtermuisknopmenu van de editor
zolang er een server actief is, onder één submenu **LSP**, en je kunt
met **Ctrl/Cmd-klik** op een symbool naar zijn definitie springen. **Ga naar implementatie**
en **Ga naar typedefinitie** komen alleen in dat menu als de server
ze ondersteunt, zodat het nooit een dode optie aanbiedt. **Ga naar supermethode** (menu
Navigeren, en dit submenu voor Java) springt vanaf elke plek in een methode, haar `@Override`
en Javadoc inbegrepen, naar de methode die ze overschrijft of implementeert. Dat geldt ook voor
de methode van een anonieme klasse, waar de klasse ook staat: in een methode, een veld, een
initializer of een enum-constante. De typehiërarchie vult aan wat de server
mist, zodat de default-methode van een interface en een methode die twee interfaces declareren, allebei
ergens heen kunnen; van twee waarvan de ene de andere overschrijft, wordt de dichtstbijzijnde
aangeboden. Een statische of private methode, of een andere overload, heeft geen supermethode. In
een lambda gaat het naar de methode van de functionele interface, in een constructor naar de
superconstructor die hij aanroept (ook via `this(...)`), en vanaf een klasse naar haar
supertypen, de superklasse eerst en elk met de naam van zijn type (nooit
`java.lang.Object`, zoals in IntelliJ). Op een anonieme klasse zelf (haar kop,
van de naam van het type tot haar `{`, of een veld erin) opent het het type dat de klasse
instantieert, ook voor een genest type geschreven met `<>`, zoals
`new Outer.Mid.Sink<>() {…}` of een geïmporteerde `Map.Entry`. Commentaar direct boven een
methode, Javadoc of `//`, telt als dat van de methode. Meerdere doelen openen een kiezer,
en het werkt hetzelfde in een tabblad met bibliotheekbroncode.

Het submenu verandert niet welke acties een server bijdraagt. Een
server met alle functies biedt er tot acht. Door ze te groeperen blijven knippen, kopiëren, plakken
en de spellingsuggesties bovenaan het menu, en worden opties zoals
"Ga naar definitie" gelabeld als afkomstig van de taalserver.

Als een implementatie in de JDK of een dependency staat, toont Ga naar implementatie
elke implementatie in een kiezer, elk met zijn package en een geneste
klasse met haar eigen naam (`AbstractList.SubList`), en opent de gekozen als
alleen-lezen broncode.

**Verwijzingen zoeken** en Ga naar implementatie tonen meerdere resultaten in een doorbladerbaar
toolvenster **Verwijzingen** (`tool.references`), gegroepeerd per bestand met een regel en
voorbeeld; één enkel resultaat springt er direct heen. Als het bestand een open tabblad heeft,
is het voorbeeld de regel van de verwijzing met de syntaxiskleuring van de editor, in
het actieve kleurthema van de editor; voor een bestand zonder tabblad wordt de regel op de achtergrond van schijf
gelezen en even later ingevuld. De kop van elk bestand noemt zijn
map, zodat twee `Main.java` in verschillende packages uit elkaar te houden zijn, de samenvatting
noemt waarnaar is gezocht ("5 verwijzingen naar area in 4 bestanden"), en een verwijzing
die naar het symbool schrijft (een toewijzing, `+=`, `++`), wordt gemarkeerd met **(schrijven)**. De
declaratie zelf wordt niet getoond, dus Verwijzingen zoeken op een ongebruikt symbool zegt
dat er geen zijn. Een verzoek dat mislukt of een time-out krijgt, zegt dat in plaats van "Geen
verwijzingen".

**Ga naar symbool in werkruimte** opent een live zoekopdracht over elk symbool in het
project, methoden inbegrepen, met typen uit de JDK en bibliotheken na die van het project zelf,
gelabeld met hun module of jar. Waar de server zijn treffers stuurt terwijl hij ze
vindt (Pyright doet dat), vult de lijst zich terwijl de zoekopdracht nog loopt, en de
rij waar je naartoe ging, blijft geselecteerd. Met een draaiende Java-server toont
[Overal zoeken](/docs/navigation#search-everywhere) die
bibliotheekklassen ook, in dezelfde volgorde. Waar geen server draait, beantwoordt Editora's eigen
[symbolenindex van het project](/docs/code-navigation#go-to-symbol-in-project) dezelfde
vraag.

**Definitie bekijken** toont de definitie boven de editor in plaats van je erheen
te brengen, en laat je plek, scrollpositie en aantal tabbladen waar ze waren; Enter
maakt er de echte sprong van. **Ga naar definitie in splitsing** zet de definitie in
een nieuwe editorgroep naast de code die ernaar verwees. Beide worden behandeld in
[Codenavigatie](/docs/code-navigation).

**Definities binnen bibliotheken werken ook.** Een Java-definitie die in de
JDK of een dependency staat, wordt bij de server opgehaald en geopend in een alleen-lezen,
gekleurd tabblad op de declaratie, niet aan het begin van haar Javadoc. Binnen dat
tabblad blijft de taalserver werken: Ga naar definitie, hover, Verwijzingen zoeken
(dat de aanroepen in je project vindt), Ga naar implementatie, typedefinitie en
declaratie, Definitie bekijken en beide hiërarchieën, verder in een andere
bibliotheekklasse of terug naar je eigen code. Definitie bekijken op een lid van een bibliotheek toont de
broncode ervan in het bekijkvenster in plaats van een tabblad te openen.

**Aanroep- en typehiërarchie** openen in een toolvenster **Hiërarchie**. De aanroephiërarchie
toont wie de methode onder de cursor aanroept, of wat zij aanroept (wissel met de
schakelaar Aanroepers / Aangeroepen); een lid dat meer dan eens wordt aangeroepen, is één rij met zijn
aantal, zoals in `append(String) ×2`. De typehiërarchie toont de supertypen en
subtypen van een type, en op een interface opent ze op de subtypen, de implementaties ervan.
Elk niveau wordt bij de server opgehaald als je het uitklapt, en Enter of
dubbelklikken springt naar elk item, ook een uit de JDK of een bibliotheek.

**Volgend probleem** en **Vorig probleem** zetten de cursor op de volgende of
vorige fout van het bestand, met terugspringen aan het einde (de waarschuwingen als het geen fouten heeft), en zeggen
wat het is; **Probleem bij cursor tonen** noemt het probleem onder de cursor, of het
ergste op die regel. In een logbestand stappen ze in plaats daarvan door de waarschuwingen en fouten
(zie [de logviewer](/docs/log-viewer)). De sneltoetsenschema's CUA en Sublime
koppelen ze aan F8 en Shift+F8, zoals VS Code.

## De code lezen

| Functie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Documentatie bij hover | `lsp.hover` | `C-c h` | VS Code: Ctrl+K Ctrl+I; IntelliJ: Ctrl+Q |
| Signatuurhulp | `lsp.signatureHelp` | `C-c l s` (ook automatisch) | VS Code: Ctrl+Shift+Space; IntelliJ: Ctrl+P |
| Inlay-hints in-/uitschakelen | `view.toggleInlayHints` | (palet) | — |
| Codelenzen in-/uitschakelen | `view.toggleCodeLens` | (palet) | — |

**Documentatie bij hover** opent in een pop-up bij de cursor. Lange documentatie, zoals de
manpagina die bash-language-server toont voor een opdracht als `ls`, scrollt binnen een
pop-up die niet hoger is dan een deel van het venster. **Page Down** en **Page Up** scrollen
hem vanaf het toetsenbord (en `C-v` / `M-v` in het Emacs-sneltoetsenschema); Escape sluit hem. Een
manpagina krijgt zijn volle 80 kolommen.

![Een hover-pop-up boven discountFor in Shelf.java met de signatuur Discount com.example.shelf.Pricing.discountFor(Item item), de Javadoc en de parameter](/screenshots/docs/lsp-hover.png "Documentatie bij hover: de signatuur en Javadoc bij de cursor.")

**Signatuurhulp** toont de lijst met overloads van de server als je `(` of `,` typt in een
aanroep: de actieve signatuur met de huidige parameter gemarkeerd, een teller *n/m*
voor de overloads, en de documentatie van de signatuur (voor Java de Javadoc van de methode,
voorafgegaan door de eigen `@param`-tekst van de huidige parameter). Ze volgt je typen terwijl
argumenten worden ingevoerd, blijft open bij aanroepen over meerdere regels, en laat je wisselen
tussen overloads met `lsp.nextSignature` en `lsp.previousSignature`. Ze
sluit als de cursor de aanroep verlaat, bij Escape, of bij scrollen. Afgeronde
aanroepen zonder argumenten en methodereferenties openen geen irrelevante
signatuurpop-up.

**Inlay-hints** zijn de annotaties van de server met parameternamen en afgeleide typen,
in grijze cursief inline getekend, op de positie die ze beschrijven. Ze staan **standaard
uit**; zet ze aan in de kaart **Functies van de taalserver** van Instellingen →
Code-aanvulling of met `Toggle Inlay Hints`. Een hint houdt de ruimte die de server
vraagt, zodat het type van een lambda leest als `String s ->`. Met de muis boven een hint zie je wat de
server erover zegt (rust-analyzer en de TypeScript-server leggen daar een type uit),
en Ctrl-klik (Cmd-klik op macOS) op een hint waarvan de server het type
vindt, gaat naar de definitie van dat type. Een hint die de server in de
code kan schrijven (`: i32` van rust-analyzer na een `let`, de typeannotaties van basedpyright),
zegt dat bij hover: dubbelklik erop en hij wordt tekst, als één ongedaan-maakstap.
Standaard verschijnt een parameternaamhint
alleen waar het argument een literal is; **LSP: Inlay-hintfilter instellen**
(`lsp.setInlayHintMode`) wisselt tussen dat en hints bij alle argumenten. Typehints worden nooit gefilterd; in Java
tonen ze het afgeleide type van een `var` en van de parameters van een lambda. Argumenten
die alleen een nummer als naam hebben (`List.of(e1: 1, e2: 2)`), krijgen geen hint. Ze kosten niets
zolang ze uit staan. Niet elke server geeft ze; Pyright bijvoorbeeld niet. Inlay-hints
aanzetten in zo'n bestand meldt dat in de statusbalk (*Inlay-hints staan aan, maar
Pyright levert er geen voor dit bestand.*), en **Inlay-hintfilter instellen** zegt dat er
niets te filteren valt in plaats van zijn lijst te openen. **Beeld: Semantische markering
in-/uitschakelen** (`view.toggleSemanticHighlight`) aanzetten geeft dezelfde melding
als de server van het bestand geen semantische tokens stuurt, en het bestand houdt zijn
grammaticakleuren.

**Codelenzen** zijn de aantallen verwijzingen en implementaties van de server, getekend
na een declaratie (`3 references`, `2 implementations`). Een lens licht op
onder de aanwijzer, en een klik opent wat hij telt. Een lens voor verwijzingen opent altijd
het toolvenster **Verwijzingen** met de eerste rij geselecteerd, ook bij
één verwijzing en bij `0 references`, wat de lege lijst toont. Een
lens voor implementaties voert Ga naar implementatie uit. Als een declaratie meer
dan één lens heeft, vraagt een korte lijst welke. Ze staan **standaard uit**,
omdat elk aantal een zoekopdracht op de server is; zet ze aan in Instellingen → Code-aanvulling
("Codelenzen") of met `view.toggleCodeLens` (**Beeld: Codelenzen
in-/uitschakelen**). Ze aanzetten in een bestand waarvan de server er geen geeft, zoals een
Python-bestand onder Pyright, meldt dat in de statusbalk.

**Markering van voorkomens** heeft geen opdracht nodig: laat de cursor op een symbool rusten en
elk voorkomen in het bestand krijgt een subtiele kleurtint, met schrijfacties (toewijzingen) warmer
gekleurd dan leesacties. Het is semantisch in plaats van tekstueel, dus een lokale `x` laat
een niet-gerelateerd veld `x` niet oplichten, en het verdwijnt zodra de cursor beweegt.

**Diagnostiek** verschijnt als kronkellijnen in de tekst, in het toolvenster **Problemen**
(`M-8`), en als markeringen op de minimap en de schuifbalk. Een hint (het niveau "style" van
ShellCheck bijvoorbeeld) wordt getekend als een vage stippellijn in plaats van een volle
kronkellijn, code die de server als ongebruikt markeert, zoals een variabele die niemand leest,
wordt vervaagd getekend, en een aanroep die de server als verouderd markeert, wordt doorgestreept.
Die markeringen voor ongebruikt en verouderd worden niet getoond in het venster Problemen en
niet meegeteld door de probleemteller.

![Shelf.java met een rode kronkellijn onder een typefout op regel 44, een rode markering in de marge, de probleemteller rechtsboven in de editor met 1, en het toolvenster Problemen eronder: 1 probleem in 1 bestand, gegroepeerd onder Java en Shelf.java](/screenshots/docs/lsp-problems.png "Diagnostiek: een kronkellijn in de editor, een teller rechtsboven en het venster Problemen met de lijst.")

De **probleemteller** rechtsboven in de editor toont de fouten
en waarschuwingen van het bestand, en een gedempt aantal opmerkingen (informatie en hints, zoals
het advies van ShellCheck over aanhalingstekens). Het groene vinkje betekent dat de server helemaal geen
problemen heeft gevonden. Tot de server het bestand heeft
gecontroleerd, staat er **Analyseren…** (voor Java tot het project is geladen,
en opnieuw na een herstart), en **Niet gecontroleerd** als het project van het bestand niet
is geïmporteerd. De pijlen gaan naar het vorige en volgende probleem in dat
bestand, opmerkingen inbegrepen, en klikken op de aantallen toont of verbergt Problemen. Zolang
het venster Problemen open is, selecteren de pijlen en **Volgend probleem** / **Vorig
probleem** het probleem dat ze bereiken ook daar, en blijft de focus in de
editor. De teller verdwijnt als het
codepaneel smaller is dan 520 pixels. Als de cursor rust op een regel waar de
server **een fout kan oplossen**, verschijnt er een rode **gloeilamp** met een `!` in de
marge; een amberkleurige markeert andere snelle acties, de oplossingen voor een waarschuwing inbegrepen.
Klik erop voor de lijst die **Codeacties** (`C-c l a` in Emacs, `Ctrl+.` in de
andere sneltoetsenschema's, ook `Alt+Enter` in IntelliJ) toont, voor zijn eigen regel.
Refactorings, bronacties en Add Javadoc, die een server bijna
overal aanbiedt, laten geen lamp branden, en de lamp verdwijnt zodra je zijn regel bewerkt. In een
splitsing verschijnt hij alleen in de weergave waarin je typt; een tabblad waar je naar terugkeert, houdt
hem; en zijn kleuren komen uit het editorthema (in Summer Dark, Navy Dark, Fall
Dark en Blacky, waarvan de accentkleur het geel van de bladwijzer is, neemt de lamp voor snelle acties
de tekstkleur aan). Beide
kunnen worden uitgezet in Instellingen → Code-aanvulling → Functies van de taalserver.
**Aanvulling** wordt samengevoegd in
de pop-up voor [automatisch aanvullen](/docs/languages#autocomplete), die elke rij houdt die de
server stuurt (`os.` in Python toont alle leden van de module). Als de
server na 300 ms nog niet heeft geantwoord, zoals Pyright bij een heel groot bestand soms niet doet,
toont de pop-up de rijen die Editora zonder hem heeft, met **Wachten op Pyright…**
(of de naam van de server van het bestand) eronder, en het antwoord van de server vervangt
ze als het komt. Het toolvenster **Structuur**
bouwt zijn outline op uit de documentsymbolen van de server, met echte
soorten, pictogrammen per soort en methodesignaturen. Een server die zijn symbolen
plat opsomt, zoals bash-language-server doet, krijgt ze genest onder de functie die
ze bevat, en een variabele die meerdere keren in één scope wordt toegewezen, wordt
één keer getoond. In een `pom.xml` noemt de outline wat de XML-server alleen op
element opsomt: een `dependency`, `plugin`, `exclusion` of `extension` op zijn
`groupId:artifactId`, en een `profile`, `execution`, `repository` of
`pluginRepository` op zijn `id`, zodat vijf rijen "dependency" een lijst worden waaruit je
kunt kiezen.

Elke rij in het venster Problemen eindigt met de code van de regel als de server die
geeft, bijvoorbeeld `[SC2086]` (maar niet de numerieke probleem-id's van jdtls, die nergens
naartoe linken). Klik met de rechtermuisknop op een rij voor **Regeldocumentatie openen**,
dat de pagina van de regel opent (ShellCheck linkt elke code naar zijn wiki), en
**Code kopiëren**, dat de code op het klembord zet.

Java-aanvulling reageert meteen na toegang tot een lid en begint aanvulling van identifiers
na een korte pauze. De documentatiepop-up toont de Javadoc van het item;
de typen in **Uitgesloten van import en aanvulling (Java)** in de kaart Functies van de taalserver (de lijst van vscode-java,
`sun.*`, `com.sun.*`, `jdk.*` en dergelijke, plus standaard `java.awt.*`) worden niet
aangeboden, geïmporteerd of getoond door Ga naar symbool en Overal zoeken; statische leden van JUnit en Mockito
zoals `assertEquals` en `mock` worden aangeboden zonder import, die
dan wordt toegevoegd; en in een argument of toewijzing biedt ze ook een aanroepketen aan die
het verwachte type oplevert, zoals `Collectors.toList()` binnen `collect(`. De
lijst vergelijkt wat je typt met de naam, niet met de parameterlijst. Enter en Tab accepteren het geselecteerde item zonder
ook een nieuwe regel of inspringing in te voegen; volledige resultatenlijsten filteren lokaal,
en verouderde verzoeken worden geannuleerd terwijl je verder typt. Overloads blijven
onderscheiden, commit-tekens en serverbereiken worden gerespecteerd, en
methodeaanvulling hergebruikt haakjes die al in het bestand staan voordat ze signatuurhulp
opvraagt. Automatische imports kunnen veilig volgen op verder typen en blijven gegroepeerd met
de aanvulling voor ongedaan maken en opnieuw; een antwoord dat niet meer op de nieuwe tekst kan worden overgezet, wordt
weggegooid in plaats van nieuwere tekst aan te raken.

**Slimme typeaanvulling** (Bewerken → Slimme typeaanvulling; Ctrl+Shift+Space in de
IntelliJ-sneltoetsenschema's) opent de lijst met alleen wat past bij het type dat de code
bij de cursor verwacht, en de statusbalk noemt dat type. Editora leest het type uit:

- een declaratie (`String s = `);
- een toewijzing, met het type waarmee de naam is gedeclareerd;
- `return`, met het returntype van de methode;
- een voorwaarde (`if (`, `while (`, na `&&`, `||` of `!`), die
  `boolean` verwacht;
- het argument van een aanroep, met de parameter die signatuurhulp toont, in elke
  overload die de aanroep kan zijn: `System.out.println(` biedt zowel een `int` als een
  `char[]` aan, en de statusbalk noemt de andere typen.

De typevariabele van een generieke methode neemt het type aan dat de regel declareert, vergeleken
met het returntype van de methode: `List<String> l = List.of(` verwacht een `String`,
en `String[] a = names.toArray(` een `String[]`. Binnen het argument van een andere aanroep
(`names.contains(requireNonNull(`) blijft het open.

De lijst houdt de velden, variabelen en methoden van een passend type, `null` voor
een object, en `true` en `false` voor een boolean. Na `new` houdt ze de
klassen die het type implementeren (`ArrayList` voor een `List`). Een eigen klasse
die het verwachte type implementeert of uitbreidt, blijft ook staan, omdat jdtls haar als
treffer rangschikt. Waar de code geen bepaald type verwacht, opent de volledige lijst en
meldt de statusbalk dat.

**Inline suggesties** (spooktekst) komen van een server die ze aanbiedt, zoals
de Copilot-taalserver (LSP 3.18 `textDocument/inlineCompletion`). Na een
korte typpauze verschijnt de suggestie van de server in gedempte tekst bij de
cursor; een suggestie die meerdere regels beslaat, toont haar andere regels onder de regel van de cursor,
over de regels die daar staan, tot ze wordt geaccepteerd of weggeklikt. Er staat niets van in het
bestand tot je haar accepteert: opslaan, ongedaan maken en de problemen worden niet aangeraakt.

| Actie | Opdracht | Toets |
| --- | --- | --- |
| De suggestie accepteren | — | Tab |
| Haar wegklikken | — | Escape |
| Haar volgende woord accepteren | `edit.inlineCompletion.acceptWord` | Ctrl+Right (macOS: Option+Right) |
| Volgende / vorige suggestie | `edit.inlineCompletion.next` / `.previous` | Alt+] / Alt+[ |
| Nu vragen | `edit.inlineCompletion` | VS Code-sneltoetsenschema's: Alt+\ |
| Ze in-/uitschakelen | `view.toggleInlineCompletion` | (palet) |

Tab accepteert alleen zolang er een suggestie zichtbaar is; anders springt het in, vouwt het een
fragment uit of neemt het de rij van de aanvullijst zoals voorheen. Met de aanvullijst
open wordt haar rij meegestuurd en houdt de lijst Tab en Enter. Tekst die je typt en die
overeenkomt met de suggestie, laat de rest zichtbaar; al het andere laat haar vallen, en elke
toetsaanslag annuleert het verzoek dat onderweg is. Een geaccepteerde suggestie vervangt de tekst
die de server zegt te herschrijven (een automatisch gesloten `)`, overgetekend zolang de spooktekst
zichtbaar is), wordt uitgevouwen als fragment als ze er een is, en voert daarna de
vervolgopdracht van de server uit. In Vim-modus verschijnt ze alleen in invoegmodus. Zet ze uit met
**Inline suggesties (spooktekst) van de taalserver** in Instellingen → Code-aanvulling;
zolang een server van het bestand ze aanbiedt, vervangen ze daar de
[AI-inline-aanvulling](/docs/ai).

Het venster Problemen heeft een keuze **Geopende bestanden / Hele project**
(`lsp.toggleProjectProblems`), plus een opdracht **Project bouwen**
(`lsp.buildWorkspace`) die het Java-project opnieuw compileert en het venster vult; ze meldt
wanneer de build fouten vond. Met **Geopende bestanden** geselecteerd komen problemen alleen
uit bestanden die je open hebt, dus een compileerfout in een bestand dat je niet hebt aangeraakt, wordt
niet getoond. Geopende bestanden is de standaard, dus het venster toont alleen meer als je
erom vraagt. Met **Hele project** geselecteerd draait het opslaan van een Java-bestand een stille
incrementele build, zodat een fout in een gesloten bestand verdwijnt zodra de oorzaak is opgelost.
Met Geopende bestanden draait dezelfde build als er een ander bestand van het project open is, in
dit venster of een ander venster op hetzelfde project, zodat
een bestand dat een methode aanroept die je net elders hebt hernoemd, de fout meteen toont.

Voor Python laat **Hele project** Pyright elk Python-bestand van het
project controleren, geopend of niet, wat bij een groot project een tijd kan duren; **Geopende bestanden**
laat het alleen de geopende controleren. **Project bouwen** op een Python-bestand zet
Problemen op Hele project en meldt dat in de statusbalk.

Een taalserver die op verzoek zijn hele project meldt (workspace-diagnostiek van LSP,
aangeboden door servers zoals basedpyright, vtsls en Roslyn), vult
**Hele project** op dezelfde manier: de bestanden worden getoond terwijl de server ze controleert,
opslaan vraagt opnieuw naar wat het veranderde, en **Project bouwen** op een van zijn bestanden
vraagt alles opnieuw op. Een geopend bestand houdt de problemen die de server geeft voor zijn huidige
tekst. Er worden maximaal 5.000 bestanden met problemen per server getoond.

Problemen van het project in plaats van een bestand, zoals een JDK-versie die de build
verwacht en de machine niet heeft, worden gemeld nadat een
Maven- of Gradle-project is geïmporteerd: in de statusregel vermeld, en getoond in Problemen in beide
bereiken.
