---
title: Bewerken
description: "Meerdere cursors, automatisch inspringen, bijbehorende haakjes, commentaar en de kleine tekstbewerkingen."
source: 50d95a4fcc89
---

De editor heeft regelnummers, een goot om samen te vouwen, een minimap en een markering van
de huidige regel. De meeste hulp bij het bewerken gaat automatisch;
de rest is één opdracht verwijderd. Zie de volledige lijst op de pagina [Opdrachten](/commands).

## Meerdere cursors

Bewerk veel plaatsen tegelijk, zoals in VS Code.

![Shelf.java met elk voorkomen van Item tegelijk geselecteerd: elk voorkomen gemarkeerd met een eigen cursor, door de voorbeeldlijst heen en in de methoden eronder](/screenshots/docs/multiple-cursors.png "Alle voorkomens selecteren maakt van elke Item in het bestand een cursor.")

- **Voeg een cursor toe bij het volgende voorkomen** van de selectie
  (`edit.addCaretNextOccurrence`: `Ctrl+D` in de sneltoetsenschema's VS Code en Sublime,
  `⌘D` op macOS; `Alt+J` in IntelliJ, `Ctrl+G` op macOS), of **boven** /
  **onder** de huidige regel (`edit.addCaretAbove` / `Below`: `Ctrl+Alt+Up` /
  `Down` in de sneltoetsenschema's VS Code en Sublime, `⌥⌘↑` / `⌥⌘↓` op macOS). De
  sneltoetsenschema's Emacs en CUA laten deze aan het palet over.
- **Alle voorkomens selecteren** (`edit.selectAllOccurrences`: `Ctrl+Shift+L` in het
  sneltoetsenschema VS Code, `Alt+F3` in Sublime, `Ctrl+Cmd+G` in Sublime op macOS) maakt van
  elk voorkomen van de selectie, of van het woord onder de cursor, in één keer een cursor.
  De vergelijking is letterlijk en hoofdlettergevoelig.
- **Voorkomen overslaan** (`edit.skipOccurrence`: `Ctrl+K Ctrl+D` in de sneltoetsenschema's
  VS Code en Sublime) verplaatst de nieuwste selectie naar het volgende voorkomen in plaats
  van er een toe te voegen, zodat je een treffer die je niet wilt kunt overslaan. Het gaat
  verder vanaf het begin en slaat voorkomens over die andere cursors al bezetten.
- **Laatst toegevoegde cursor verwijderen** (`edit.undoLastCaret`: `Ctrl+U` in de
  sneltoetsenschema's VS Code en Sublime, `Alt+Shift+J` in IntelliJ) neemt de cursor terug die
  je het laatst hebt toegevoegd, en daarna die ervoor. De hoofdcursor wordt nooit verwijderd.
- **Selectie splitsen in regels** (`edit.splitSelectionIntoLines`:
  `Ctrl+Shift+L` in het sneltoetsenschema Sublime, en in het menu Bewerken) maakt van een selectie
  één selectie per regel die ze beslaat, elk met het geselecteerde deel van die regel.
  Een selectie die precies aan het begin van een regel eindigt, laat die regel weg.
- **Cursors toevoegen aan regeleinden** (`edit.addCaretsToLineEnds`: `Shift+Alt+I` in de
  sneltoetsenschema's VS Code en CUA, `Alt+Shift+G` in IntelliJ) zet een kale cursor aan het
  einde van elke geselecteerde regel, klaar om aan alle regels iets toe te voegen.
- Vanuit de zoekbalk doet **Alt+Enter** (`find.selectAllMatches`) hetzelfde voor
  elke overeenkomst met de huidige zoekopdracht en sluit de balk, dus de schakelaars voor
  hoofdletters, regex en hele woorden van de zoekopdracht bepalen wat een cursor krijgt.
- **Sleep met Alt** om een kolom- of blokselectie te maken.
- Typ, en de bewerking wordt naar elke cursor doorgegeven. Ongedaan maken draait een reeks
  getypte tekst bij alle cursors in één stap terug, net als met één cursor. **Esc** brengt
  ze terug tot één.
  Selecties die tegen elkaar aan groeien terwijl je ze uitbreidt, smelten samen tot één.
- Met meer dan één cursor doen de hulpjes voor één cursor een stap opzij: Enter voegt een
  gewoon regeleinde in zonder in te springen, haakjes en aanhalingstekens worden niet
  automatisch gesloten, en een getypt sluithaakje wordt niet teruggezet naar de inspringing
  van zijn blok. Breng ze terug tot één cursor (**Esc**) om ze weer te hebben.

Op macOS gebruiken de sneltoetsenschema's VS Code en Sublime `Cmd` waar hier `Ctrl` staat
(`Cmd+D`, `Cmd+K Cmd+D`, `Cmd+U`, `Cmd+Shift+L`). Het Emacs-sneltoetsenschema laat al
deze opdrachten aan het palet over.

Bewegingstoetsen worden ook doorgegeven: `C-f`, `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f` en
`M-b` verplaatsen elke cursor, net als de pijltjestoetsen. Bewegingen per document, alinea,
zin en pagina blijven bij de primaire cursor. Meerdere cursors kun je uitschakelen met
**Meerdere cursors en kolomselectie inschakelen** (Instellingen → Editor → Bewerken),
en ze zijn uitgeschakeld in de Eenvoudige UI-modus.

## Automatisch inspringen

**Enter** doet per taal het juiste: het behoudt de inspringing van de huidige regel,
voegt een niveau toe na het begin van een blok (accolades, een afsluitende `:` in Python of YAML,
`do` / `then` in shell, een openingstag in XML of HTML), en splitst een bijbehorend paar
in een ingesprongen blok met het sluitteken eronder. Als je een sluitteken typt, zoals
`)`, `]`, `}`, of een sleutelwoord als `end` / `fi` / `done`, wordt de regel opnieuw uitgelijnd
met zijn opening. Binnen de `<script>` of `<style>` van een HTML-pagina volgt Enter de
accoladeregels van de code daar: het springt in na `{`, en een getypte `}` wordt uitgelijnd
met zijn opening. Enter tussen `<style>` en `</style>` zet de eindtag op een eigen regel,
en Tab binnen `<pre>` of `<textarea>` laat de regel zoals hij is geschreven (zie
[HTML](/docs/html#comments-and-indentation)).

In talen met accolades (JavaScript, TypeScript, Java, C, Go en de andere) volgt Enter
ook deze vormen:

- **`case`-bodies.** Na een label `case …:` of `default:` springt de body in.
  Een nieuw label dat op het niveau van de body wordt getypt, gaat terug naar het niveau
  van het label erboven.
- **Kopregels zonder accolades.** Het ene statement onder een `if (…)`,
  `for (…)`, `while (…)` of `else` zonder accolades springt in, en de regel daarna gaat terug
  naar het niveau van de kopregel.
- **Open argumentlijsten.** Na `foo(a,` springt het volgende argument in, en
  na de regel die de aanroep sluit (`b);`) gaat de volgende regel terug naar het niveau van
  het statement.
- **Aanroepketens.** Een regel die met `.` begint, zet het statement erboven voort,
  zoals `.then(…)` onder `return fetch(url)`, en de regel nadat de keten eindigt, gaat
  terug naar de eerste regel van de keten.
- **Documentatiecommentaar.** Enter binnen een `/** … */`-commentaar (JSDoc, Javadoc) begint
  de nieuwe regel met ` * `. Enter direct na een nieuwe `/**` voegt ook de afsluitende
  ` */` eronder toe.
- **JSX-tags.** In JavaScript-, JSX- en TSX-bestanden springt de volgende regel één niveau
  in na Enter na een openingstag zoals `<div className="x">`. Enter tussen
  `<div>` en `</div>` zet de cursor op een ingesprongen regel, met de sluittag
  eronder op de inspringing van de openingstag. Fragmenten (`<>` en `</>`) werken op dezelfde
  manier.

**Slimme backspace** wist de inspringing van een regel in één keer. Op een lege,
automatisch ingesprongen regel springt één Backspace terug naar het einde van de vorige
regel. In Python en YAML, waar inspringing syntaxis is, verwijdert Backspace in de
inspringing in plaats daarvan één inspringniveau en voegt het nooit samen met de regel erboven.
De inspringeenheid (tabs of spaties) wordt afgeleid uit het bestand, inclusief de
breedte: een bestand met 2 spaties krijgt Tab, Enter en Shift-Tab van 2 spaties, wat de
instelling voor tabgrootte ook zegt. Een bestand waarin nog niets is ingesprongen, zoals een
nieuw bestand, krijgt de eigen eenheid van zijn taal: 2 spaties in JavaScript, TypeScript,
JSON en YAML, de tabgrootte elders. Een inspringregel uit `.editorconfig`, of een **Inspringstijl** van
spaties of tabs, gaat nog steeds voor. Een tabteken wordt getekend op de ingestelde
tabgrootte (de instelling of `.editorconfig`), standaard 4 kolommen.

### Shellscripts

In een shellscript (welke bestanden als zodanig tellen, staat op
[Talen](/docs/languages#shell-scripts)) komt de inspringing uit de structuur van het script,
niet uit de vorm van één regel. Editora leest aanhalingstekens en `$( … )` die over meerdere regels lopen, commentaar,
here-documents en de sleutelwoordblokken (`if … fi`, `for` / `while` / `until` /
`select … done`, `case … esac`, `{ … }` en `( … )`). Een sleutelwoord telt alleen waar
de shell het als zodanig behandelt, aan het begin van een opdracht, dus `echo what to do`
opent niets.

- Een body springt één niveau verder in dan de regel waarop zijn statement begint: na
  `then`, `do`, `else`, `case … in`, een `{` of `(`, en een case-patroon zoals
  `start|run)`.
- In een `case`-item blijft `;;` (of `;&`, `;;&`) op het niveau van de body van het item,
  de indeling die shfmt en de Google-stijlgids voor shell gebruiken. De volgende regel gaat
  terug naar het niveau van het patroon.
- `fi`, `else`, `elif`, `done` en `esac` worden uitgelijnd met de regel die hun blok
  opende. De opening wordt gevonden door paren te zoeken, dus een afgebroken voorwaarde of een
  `$( … )` ertussen brengt het niet van de wijs. `done=false` is een toewijzing, geen
  afsluiter.
- Binnen een here-document wordt niets opnieuw ingesprongen, omdat de body gegevens is.
  Wanneer **Enter** de regel met het scheidingsteken (`EOF`) afmaakt, wordt de inspringing
  ervan verwijderd, omdat bash `<<EOF` alleen beëindigt bij een niet-ingesprongen scheidingsteken (`<<-EOF` behoudt tabs). De
  volgende regel gaat terug naar het niveau van de regel `cat <<EOF`.
- **Tab** in de witruimte aan het begin van een regel volgt dezelfde regels.
- **Tab** of **Regels laten inspringen** over een selectie verschuift de regels, maar laat de
  shebang, de tekst van een here-document en het scheidingsteken staan waar ze staan (een
  `<<-`-here-document schuift alleen met tabs), omdat verplaatsen ervan zou veranderen wat
  het script doet.

Met de taalserver uit biedt aanvullen in een shellscript na de fragmenten de eigen functie-
en variabelenamen van het script aan, en alleen variabelen na
`$` of `${`. Met de [Bash-server](/docs/shell#language-server) aan komt het aanvullen
van de server, en blijven de shellfragmenten van Editora in de lijst staan.

Shellblokken kunnen ook [samenvouwen](/docs/navigation#folding): functies (vanaf de regel
met hun naam), `{ }`-groepen, `if … fi`, lussen, `case … esac` en elk case-item,
`( )` en `$( )` over meerdere regels, en here-documents. Vastgezet scrollen zet dezelfde
blokken vast. Een dubbelklik pakt een shellwoord met koppeltekens in zijn geheel, zoals
`--long-flag`, `my-func` of `a-b` in `a-b.sh`.

Een script met Windows-regeleinden (CRLF) of een byte-order mark krijgt een melding
boven de editor die het omzet. Zie
[EditorConfig](/docs/editorconfig#shell-scripts).

### Python

In een Python-bestand volgt Enter de eigen structuur van Python, zodat een blok dat je regel
voor regel typt, genest uitkomt zoals Python het leest:

- Na een regel die op `:` eindigt, gaat de volgende regel één niveau in, gemeten vanaf de
  regel waarop het statement begint. De body van een afgebroken
  `if (this_is_one_thing and` / `that_is_another_thing):` gaat één niveau verder dan
  de `if`, niet verder dan de vervolgregel.
- Na `return`, `pass`, `raise`, `break` of `continue` aan het einde van een regel
  gaat Enter één niveau terug, omdat er in dat blok niets meer wordt uitgevoerd.
- Als je de `:` van `else`, `elif …`, `except …`, `finally` of `case …` typt, wordt de regel
  verplaatst naar het statement waar hij bij hoort: de `if`, `for`, `while` of `try` van
  een `else`, de `try` van een `except` of `finally`, de vorige `case`. Een
  `finally` na een `if`/`else` binnen de body van de `try` gaat nog steeds naar de `try`.
- Een clausule zonder iets erboven om mee uit te lijnen, blijft waar je hem typte. De
  eerste `case` onder een `match` blijft één niveau binnen de `match`, en Enter aan het
  einde van een `case`-regel die al goed staat, laat hem daar.
- Binnen een open haakje dat de regel afsluit, hangt de volgende regel één niveau in.
  Wanneer er een argument op het haakje volgt (`result = some_function(arg_one,`), wordt de
  volgende regel uitgelijnd met dat argument, zoals PEP 8 laat zien. Na het sluithaakje
  gaat de volgende regel terug naar de inspringing van het statement.
- Een afsluitende `\` zet het statement één niveau verder ingesprongen voort.
- Binnen een docstring of een andere string met drie aanhalingstekens behoudt Enter de eigen
  inspringing van de regel. Enter tussen een openende `"""` en de sluitende `"""` zet de
  cursor op een eigen ingesprongen regel, met de sluitende aanhalingstekens eronder.
- Aanhalingstekens binnen de `{ }` van een f-string worden als code gelezen, dus een f-string die
  zijn eigen aanhalingsteken hergebruikt (`f"{d["key"]}"`), brengt de inspringing niet van de wijs.
- **Tab** in de witruimte aan het begin van een regel springt de regel in tot waar Enter hem
  zou hebben gezet.
- Backspace in de inspringing verwijdert één niveau.

De inspringgrootte wordt geraden uit de regels die een statement beginnen, zodat de
hangende inspringingen van afgebroken aanroepen en signaturen een bestand met 4 spaties niet
op een bestand met 8 spaties laten lijken.

Een bestand dat tabs en spaties mengt op een manier die Python afwijst met een `TabError`,
toont dat in de statusbalk: het inspringsegment luidt `Tab 4 · mixed indent` in
de waarschuwingskleur, en de tooltip noemt de regel die je moet herstellen.

**Beperken tot functie** (`C-x n d`) in een Python-bestand beperkt de weergave tot de
binnenste `def` of `class` rond de cursor, met de decorators erbij, zoals de python-mode van Emacs doet.
**Ga naar: Begin van defun** en **Ga naar: Einde van defun** (`C-M-a`, `C-M-e`) gebruiken
dezelfde regel.

Python-blokken kunnen [samenvouwen](/docs/navigation#folding) op inspringing, met of zonder
taalserver. Een statement dat op `:` eindigt, vouwt samen over zijn body, en een
statement dat over meerdere regels loopt (een afgebroken aanroep, een lijst of dict over
meerdere regels, een docstring), vouwt samen over zijn eigen regels. Commentaar op het eigen
niveau van het blok beëindigt het blok niet. Vastgezet scrollen zet dezelfde blokken vast.

## Haakjes en aanhalingstekens

Als je `(`, `[`, `{`, `"`, `'` of `` ` `` typt, wordt het bijbehorende sluitteken ingevoegd en blijft
de cursor ertussen staan. Typ je het sluitteken terwijl het al naast de cursor staat, dan
typt Editora eroverheen. Typ je een openingsteken met een selectie, dan wordt de selectie
ermee omsloten. Backspace binnen een leeg paar verwijdert beide helften. Een haakje krijgt
alleen een partner waar het sluitteken kan staan: vóór witruimte, een sluithaakje, een
scheidingsteken (`;`, `:`, `.`, `,`, `=`, `>`), een aanhalingsteken, of aan het einde van de regel.
Als je `(` vlak vóór `foo` typt, krijg je `(foo`, zodat je het sluitteken kunt typen waar het
hoort. Dit geldt in elke taal. Aanhalingstekens worden niet automatisch gepaard naast een
woordteken, dus de apostrof in `don't` blijft ongemoeid. Zodra de cursor naast een
haakje staat, worden het haakje en zijn partner gemarkeerd.

In Python krijgt ook een aanhalingsteken na een stringvoorvoegsel een partner (`f`, `r`, `b`, `u`, `t`, en
combinaties zoals `rb` of `fr`), dus `f'` geeft `f''`. Het derde aanhalingsteken van `"""` of
`'''` voegt de sluitende drie aanhalingstekens toe, met de cursor ertussen. Een backtick is
geen Python-syntaxis, dus daar krijgt hij geen partner.

In een HTML-starttag voegt het typen van `=` na een attribuutnaam de aanhalingstekens in
die zijn gekozen bij **Aanhalingstekens na een getypte of aangevulde =** (Instellingen → Editor →
Bewerken); zie [aanhalingstekens voor attributen](/docs/html#editing-tags).

**Ga naar: Bijbehorend haakje** (`nav.matchingBracket`, `Ctrl+Shift+\` in het sneltoetsenschema
VS Code) laat de cursor springen naar het haakje dat hoort bij het haakje ernaast; druk er
nog eens op om terug te springen. **Bewerken: Selecteren tot haakje** selecteert alles tussen
een paar, beide haakjes inbegrepen. De vergelijking is gebaseerd op tekst, net als de markering,
dus een haakje binnen een string of commentaar kan met het verkeerde haakje een paar vormen.

### Haakjesparen inkleuren

Los van die markering wordt elk `()`, `[]` en `{}` **gekleurd naar zijn
nestingsdiepte**, zodat je ziet hoe diep je zit zonder te tellen. De
markering toont waar *dit* haakje sluit en de kleur toont hoe diep het zit,
en de twee worden op hetzelfde teken gecombineerd.

Haakjes binnen strings en commentaar worden overgeslagen, omdat een losse `{` in een
string anders de kleur van elk haakje eronder zou verschuiven. Zes dieptekleuren
wisselen elkaar af, en een sluithaakje zonder partner is rood.

Standaard aan. Zet het uit met **Haakjesparen inkleuren** (Instellingen → Editor
→ Weergave) of met `view.toggleBracketColors`.

## Selectie uitbreiden en verkleinen

**Bewerken: Selectie uitbreiden** laat de selectie naar buiten groeien door syntactische niveaus:
woord, dan de omringende haakjes of string, de regel, de omringende definitie,
de alinea, het hele document. **Bewerken: Selectie verkleinen** loopt dezelfde stappen
terug. `Shift+Alt+Right` / `Left` in de sneltoetsenschema's VS Code, CUA en Sublime
(`Ctrl+Cmd+Shift+Right` / `Left` op macOS); `Ctrl+W` / `Ctrl+Shift+W` in
het sneltoetsenschema IntelliJ (`Option+Up` / `Down` op macOS); overal te vinden via het palet,
en zonder toets in het Emacs-sneltoetsenschema.

Waar een [taalserver](/docs/lsp-editing#folding-and-selection) draait, komt de ladder
uit de eigen ontleding van de server, dus houdt hij rekening met strings en commentaar. Zonder
taalserver valt hij terug op het zoeken van haakjes en strings op basis van tekst, de basis
die altijd beschikbaar is.

## Commentaar

`M-;` (comment-dwim van Emacs) zet commentaar aan of uit met de eigen syntaxis van de
taal. Een enkele regel schakelt een regelcommentaar om; een selectie over meerdere regels
schakelt een blok- of gebiedscommentaar om. Het dekt `//` en `/* */`, `#`, `<!-- -->`, `--` en
de rest, behoudt de inspringing, en zet het commentaar weer uit wanneer de tekst al
commentaar is. Wanneer meerdere regels commentaar worden, komt elke markering in één kolom,
op de inspringing van de minst ingesprongen regel, zodat de markeringen netjes onder elkaar staan.

**Bewerken: Commentaar in-/uitschakelen** (`edit.toggleComment`, ook in het menu Bewerken en als
**Commentaar in-/uitschakelen** in het rechtsklikmenu van de editor) is dezelfde actie.
Twee soorten regels in een script blijven ongemoeid, en de statusbalk zegt waarom:

- Een shebangregel `#!` bovenaan een bestand is geen commentaar, dus die wordt nooit
  omgeschakeld, in geen enkele taal: de `#` ervan verwijderen breekt een shell- of Python-script,
  en `// #!/usr/bin/env node` breekt een Node.js-script. Een selectie die
  de regel bevat, schakelt alleen de regels erna om. (De `#![…]` van Rust is code, en
  wordt gewoon omgeschakeld.)
- De body en het scheidingsteken van een here-document zijn gegevens. Een selectie die er
  zonder de regel `cat <<EOF` in reikt, schakelt niets om, omdat een `#` daar in de
  uitvoer van het script zou belanden. Als je het hele statement selecteert, wordt het
  als één blok commentaar, en het commentaar weghalen herstelt het.

In een INI-bestand zoals `setup.cfg`, `tox.ini` of `.flake8` is het
commentaarteken het teken dat het bestand al gebruikt: `#` wanneer het meeste commentaar
met `#` begint, anders `;`.

Een pip-bestand `requirements.txt` gebruikt `#` voor commentaar. Een bestandstype zonder
commentaarsyntaxis, zoals platte tekst, blijft zoals het is.

In HTML-pagina's, sjablonen en PHP-bestanden volgt de syntaxis waar de selectie
staat (opmaak, `<style>`, `<script>`, sjablooncode of een PHP-blok); zie
[HTML-commentaar](/docs/html#comments-and-indentation).

In JavaScript-, JSX- en TSX-bestanden krijgt een regel JSX-opmaak (tussen een openings- en
een sluittag, waar `//` paginatekst zou zijn) `{/* … */}`, en nog een keer omschakelen
haalt het weg. Een selectie van opmaak over meerdere regels wordt omsloten door één
`{/* … */}`. Regels code in hetzelfde bestand houden `//`.

## Kleine bewerkingen

| Bewerking | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Tekens omwisselen | `edit.transposeChars` | `C-t` | — |
| Woorden omwisselen | `edit.transposeWords` | `M-t` | — |
| Regels omwisselen | `edit.transposeLines` | `C-x C-t` | — |
| Regel dupliceren | `edit.duplicateLine` | (palet) | CUA, Sublime Text: Ctrl+Shift+D; VS Code: Alt+Shift+Down; IntelliJ: Ctrl+D |
| Regel omhoog / omlaag verplaatsen | `edit.moveLineUp` / `Down` | (palet) | CUA, Sublime Text, VS Code: Alt+Up / Alt+Down; IntelliJ: Alt+Shift+Up / Alt+Shift+Down |
| Regel eronder / erboven invoegen | `edit.insertLineBelow` / `Above` | (palet) | CUA, Sublime Text, VS Code: Ctrl+Enter / Ctrl+Shift+Enter; IntelliJ: Shift+Enter / Ctrl+Alt+Enter |
| Statement voltooien | `edit.completeStatement` | (palet) | IntelliJ: Ctrl+Shift+Enter |
| Regel verwijderen | `edit.deleteLine` | (palet) | CUA, Sublime Text, VS Code: Ctrl+Shift+K; IntelliJ: Ctrl+Y |
| Regel selecteren | `edit.selectLine` | (palet) | Sublime Text, VS Code: Ctrl+L |
| Regels laten inspringen / inspringing verminderen | `edit.indentLines` / `edit.outdentLines` | (palet) | Sublime Text, VS Code: Ctrl+] / Ctrl+[ |
| Regels opnieuw laten inspringen | `edit.reindentLines` | (palet) | Vim-modus: `=` |
| Alles selecteren | `edit.selectAll` | `C-x h` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+A |
| Alinea opvullen | `edit.fillParagraph` | `M-q` | — |
| Opvulkolom instellen | `edit.setFillColumn` | (palet) | — |
| Subwoord vooruit / achteruit | `nav.subwordForward` / `Backward` | (palet) | — |
| Subwoord vooruit / achteruit verwijderen | `edit.deleteSubword…` | (palet) | — |
| Inspringing omzetten naar spaties / tabs | `edit.indentationTo…` | (palet) | — |
| Gebied omzetten naar tabs / naar spaties | `edit.tabify` / `edit.untabify` | (palet) | — |
| Uitlijnen met regexp | `edit.alignRegexp` | (palet) | — |
| Kopiëren met syntaxiskleuring | `edit.copyWithHighlighting` | (palet) | — |

De kolom **Emacs-toets** is het standaard Emacs-sneltoetsenschema; **Andere sneltoetsenschema's** geeft
de toetsen die de sneltoetsenschema's CUA, Sublime Text, VS Code en IntelliJ IDEA koppelen (— waar
geen enkele dat doet). Op macOS gebruiken die meestal ⌘ voor Ctrl; de
[sneltoetsenreferentie](/keybindings) toont elk sneltoetsenschema.

Opvullen breekt een alinea opnieuw af op de opvulkolom (standaard 70), waarbij een eventueel
commentaar- of citaatvoorvoegsel op elke afgebroken regel wordt herhaald. **Automatisch opvullen**
(`view.toggleAutoFill`, standaard uit) doet het terwijl je typt, en breekt de regel af
wanneer die voorbij de opvulkolom gaat. Het werkt alleen op proza, dus het breekt nooit code af, en
elke afgebroken regel behoudt de inspringing van de alinea. In codetalen vullen Alinea
opvullen en Gebied opvullen **alleen commentaar** op (regelcommentaar, en blokcommentaar
dat aan het begin van een regel begint); ze voegen nooit codestatements samen.

Regel omhoog/omlaag verplaatsen en Regel dupliceren werken op **elke regel van een selectie**, niet
alleen op de regel van de cursor.

De **regelopdrachten** werken waar de cursor ook op de regel staat, en worden bij elke
cursor uitgevoerd als één stap voor ongedaan maken. Ze openen een samengevouwen gebied voordat
ze het wijzigen, nummeren een genummerde Markdown-lijst die ze wijzigen opnieuw, en werken ook
als meerdere cursors zijn uitgeschakeld.

- **Regel eronder invoegen** opent een nieuwe regel onder de huidige, ingesprongen zoals
  Enter aan het einde van de regel zou doen (een niveau dieper na `{`). Het zet geen
  Markdown- of Typst-lijst voort. **Regel erboven invoegen** opent er een erboven, met de
  inspringing van de huidige regel.
- **Statement voltooien** (Code → Statement voltooien) is Complete Current Statement van
  IntelliJ. Het maakt het statement op de regel van de cursor af, waar de cursor ook staat:
  het sluit een open string en de haakjes die het statement open liet,
  ook als die op regels erboven zijn geopend, en voegt toe wat het statement nodig heeft.
  - Een aanroep of toewijzing krijgt zijn `;`: `println("done` wordt
    `println("done");`.
  - Een controlekopregel, een type of een methode krijgt een `{ }`-blok met de cursor op
    de lege regel: `if (ready` wordt `if (ready) {`, een regel voor de body en `}`.
    Hetzelfde geldt voor `else`, `try`, `catch (…)`, `class Foo` en `void run(`.
  - Een `abstract` methode, of een methode in een interface, krijgt in plaats daarvan `;`.
  - Een regel die eindigt op `{` of `{}` opent zijn body.
  - Een statement dat al af is, een annotatie of een `case`-label
    krijgt een nieuwe regel eronder.

  Het werkt in Java, C, C++, C#, JavaScript, TypeScript, PHP en Kotlin (waar het
  geen `;` toevoegt). Andere talen krijgen Regel eronder invoegen.
- **Regel verwijderen** verwijdert de regel, of elke regel die een selectie raakt, en de
  cursor behoudt zijn kolom op de regel die omhoog schuift. Het raakt het klembord en de
  kill ring niet aan; *Hele regel verwijderen* van Emacs (`C-S-backspace`) knipt nog steeds
  naar de kill ring. Regel verwijderen staat ook in het menu Bewerken.
- **Regel selecteren** selecteert de hele regel met het regeleinde; voer het opnieuw uit om
  de volgende regel toe te voegen.
- **Regels laten inspringen** / **Inspringing van regels verminderen** verschuiven de regel,
  of elke regel van een selectie, met de eigen inspringeenheid van het bestand, en de cursor
  blijft bij zijn tekst.
- **Regels opnieuw laten inspringen** springt de regel, of elke regel van een selectie, in
  zoals typen dat zou hebben gedaan: zoals Enter inspringt na de regel erboven, met een sluitende
  `}`, `end`, `fi` of `</tag>` uitgelijnd met de opening. Lege regels worden leeggemaakt.
  Het is één stap voor ongedaan maken, en het is wat `=` in de Vim-modus uitvoert. Het werkt
  niet in Python of platte tekst, waar de regels erboven niet kunnen zeggen wat de inspringing
  moet zijn.

| Regelopdracht | VS Code, Sublime | CUA | IntelliJ |
| --- | --- | --- | --- |
| Regel eronder invoegen | `Ctrl+Enter` | `Ctrl+Enter` | `Shift+Enter` |
| Regel erboven invoegen | `Ctrl+Shift+Enter` | `Ctrl+Shift+Enter` | `Ctrl+Alt+Enter` |
| Statement voltooien | (palet) | (palet) | `Ctrl+Shift+Enter` |
| Regel verwijderen | `Ctrl+Shift+K` | `Ctrl+Shift+K` | `Ctrl+Y` |
| Regel selecteren | `Ctrl+L` | (palet) | (palet) |
| Regels laten inspringen / Inspringing verminderen | `Ctrl+]` / `Ctrl+[` | (palet) | (palet) |

Op macOS neemt `Cmd` de plaats in van `Ctrl` in de sneltoetsenschema's VS Code, Sublime en CUA,
behalve bij Regel verwijderen in Sublime, dat `Ctrl+Shift+K` blijft. Het macOS-sneltoetsenschema
IntelliJ gebruikt `Shift+Enter`, `Option+Cmd+Enter`, `Cmd+Shift+Enter` en
`Cmd+Backspace`. CUA
laat Regel selecteren zonder toets omdat `Cmd+L` op macOS Ga naar regel is. Het Emacs-sneltoetsenschema
laat de regelopdrachten aan het palet over.

Een **rechtsklik buiten de selectie** verplaatst de cursor naar de klik en laat extra
cursors vallen, zodat Plakken, Uitvoeren/Debuggen, de items van de taalserver,
spellingsuggesties en Bladwijzer toevoegen werken op de plek waar je klikte. Een rechtsklik binnen
een selectie laat die ongemoeid.

**Navigatie per subwoord** verplaatst en verwijdert per deel van camelCase en snake_case:
stappen door `getUserName` landt op `get`, `User`, `Name`, en acroniemen worden
correct gesplitst (`HTMLParser` geeft `HTML` en `Parser`). Deze hebben geen standaardtoets, dus
koppel ze via Instellingen → Sneltoetsenschema's als je `Ctrl+Alt+←/→` van VS Code wilt.

**Inspringing omzetten** herschrijft de witruimte *aan het begin van regels* in het hele
bestand tussen tabs en spaties. Uitlijning binnen een regel en de inhoud van strings blijven
ongemoeid, en elke richting draait de andere terug. **Gebied omzetten naar tabs / naar spaties**
werkt andersom: het zet reeksen witruimte overal in de selectie (of de buffer) om met de
tabbreedte. **Uitlijnen met regexp** vult de regels van een selectie aan met spaties zodat een
reguliere expressie in een kolom uitlijnt, en zo lijn je een blok `=`-toewijzingen
uit; het voegt alleen spaties toe, dus opnieuw uitvoeren verandert niets.

**Kopiëren met syntaxiskleuring** zet naast de platte tekst een gekleurde HTML-variant op het
klembord, zodat code die je in Slack, een e-mail of een document plakt, zijn
kleuring behoudt. Het staat standaard aan voor gewone kopieeracties (Instellingen → Editor →
Klembord, of `view.toggleCopyWithHighlighting`) en gebruikt een licht palet in GitHub-stijl, omdat
geplakte code meestal op een lichte achtergrond belandt. De expliciete opdracht negeert
zowel de instelling als de groottegrens. Platte tekst staat ook altijd op het klembord, dus
plakken in een veld voor platte tekst verandert niet.

## Afkortingen

Een woordenboek voor tekstvervanging: definieer een korte afkorting die wordt uitgevouwen tot
langere tekst. Vouw het woord vóór de cursor op verzoek uit met `C-x a e`, of zet de
**Afkortingsmodus** aan (`view.toggleAbbrevMode`) om automatisch uit te vouwen wanneer je een
spatie of leesteken typt. Definieer een nieuwe afkorting met `C-x a g`, en beheer het hele
woordenboek in **Instellingen → Afkortingen** (`abbrev.manage`).

Op die pagina kan een uitbreiding meerdere regels beslaan. Wijzigingen gelden zodra je ze
maakt, zonder knop Opslaan: de uitbreiding zodra je stopt met typen, de
afkorting zelf wanneer je op Enter drukt of het veld verlaat. **Verwijderen** vraagt om
bevestiging voordat het een afkorting verwijdert. Een afkorting die een andere herhaalt,
zonder op hoofdletters te letten, wordt geweigerd met een melding en de oude wordt teruggezet,
omdat de ene de andere zou verbergen.

Een afkorting kan naast letters en cijfers ook leestekens bevatten: `;sig`,
`e.g`, `adl-fn`. Wanneer meer dan één afkorting bij de cursor eindigt, wint de langste,
dus `adl-fn` wordt als zichzelf uitgevouwen, ook als `fn` ook is gedefinieerd.

Je getypte hoofdlettergebruik wordt overgenomen in de uitbreiding, dus `btw` geeft *by the way*, `Btw`
geeft *By the way*, en `BTW` geeft *BY THE WAY*; een afkorting in kleine letters behoudt
eventuele hoofdletters in haar uitbreiding.

Met de Afkortingsmodus aan toont een afkorting die je aan het einde van een regel volledig
hebt getypt, wat ze wordt als gedempte tekst na de cursor (`btw → by the way`),
zoals een fragmenttrigger dat doet. **Tab** vouwt haar meteen uit, **Esc** verbergt de
hint, en een spatie of leesteken typen vouwt haar zoals gewoonlijk uit. De hint hoort bij
automatisch aanvullen, dus hij verschijnt niet zolang automatisch aanvullen uit staat, en een
fragmenttrigger die op dezelfde plek is getypt, houdt Tab voor zichzelf.

## Het bewerkingsmodel van Emacs

Naast het sneltoetsenschema implementeert Editora de concepten waar een Emacs-gebruiker naar grijpt.
Zie [Emacs-erfgoed](/features/emacs-heritage) voor de volledige rondleiding.

| Functie | Toetsen |
| --- | --- |
| Kill ring, yank, yank-pop | `C-k` / `M-d` / `M-DEL` …, `C-y`, `M-y` |
| Mark ring, mark terughalen | `C-SPC`, `C-x C-SPC` |
| Beperken / verbreden | `C-x n n` / `d` / `f`, `C-x n w` |
| Rechthoeken | `C-x r k` / `M-w` / `y` / `d` / `c` / `o` / `t` / `N` |
| Registers | `C-x r s` / `i` / `SPC` / `j` |
| Query-replace, regexp | `M-%`, `C-M-%` |
| Occur | `M-s o` |
| Universeel argument | `C-u` |

De **kill ring** bewaart de laatste 120 kills, en opeenvolgende kills worden samengevoegd tot
één item, dus `C-k C-k C-k` gevolgd door `C-y` zet alle drie de regels terug. Kills worden ook
naar het systeemklembord geschreven, en tekst die in een andere applicatie is gekopieerd, wint
van een verouderd item in de ring. *Bewerken: Plakken uit kill-ring…*
kiest direct een ouder item. De ring geldt per venster en bestaat zolang de sessie duurt.

De **mark ring** geldt per buffer. `C-SPC` legt de plek vast, `C-x C-SPC` gaat terug
door oudere marks en rond naar waar je begon, en marks volgen hun tekst
terwijl je erboven bewerkt.

**Beperken** (narrowing) beperkt de buffer zelf en is meer dan een weergavefilter:
zoeken, vervangen, macro's en Alles selecteren zien alleen het gebied. De editor zegt dat
waar je kijkt: een amberkleurige balk boven de tekst noemt de toegankelijke
regels (*Beperkt tot regels 32–36 van 81*) en heeft een knop **Verbreden**, en de
goot houdt de regelnummers van het bestand aan zolang de beperking geldt, dus de eerste rij
van het gebied toont nog steeds 32, niet 1. **Ln** in de statusbalk en de rijnummers van het
venster Structuur tellen op dezelfde manier. De amberkleurige badge **Beperkt · Opheffen** in
de statusbalk toont de toestand ook en heft de beperking op bij een klik. Opslaan schrijft altijd het hele bestand.
Ondersteuning van de taalserver is opgeschort zolang de beperking geldt, bladwijzers, notities en
breakpoints worden niet meer bewaard totdat je verbreedt, en de geschiedenis voor ongedaan maken wordt
afgebroken bij de grens van de beperking (bewerkingen die tijdens de beperking zijn gemaakt, worden normaal ongedaan gemaakt).

Het toolvenster **Structuur** (`tool.structure`) beperkt per symbool met één
schakelaar aan het einde van de sorteerrij: **Beperken tot vouwgebied**. Een klik beperkt
de editor tot het eigen blok van het gekozen symbool — bij een ingesprongen methode de methode
zelf — en zet de modus aan; zonder gekozen rij wordt het blok rond de
regel van de cursor gebruikt. Een tweede klik toont weer het hele bestand en beëindigt de
modus. Zolang die aan staat, beperkt een klik op een ander symbool, of Enter erop, de weergave tot
dat symbool in plaats van er alleen naartoe te scrollen, zodat je een bestand functie voor
functie kunt doorlopen. Alleen een activering beperkt: de pijltjestoetsen, het filterveld en een
rechtsklik selecteren een rij en verplaatsen de cursor binnen het gebied, meer niet.
Het overzicht blijft dat van het hele bestand zolang de beperking geldt, met de regelnummers van
het bestand; rijen buiten het gebied zijn gedempt, en met de modus uit verbreedt Enter op zo'n rij
de weergave en gaat erheen. In Markdown beperkt de schakelaar een kop tot zijn
sectie. Hij is uitgeschakeld voor een bestand dat niet kan worden beperkt, en verborgen in de Eenvoudige
UI-modus. Vanaf het toetsenbord schakelt `f` hem om zolang het overzicht de focus heeft, en de
opdracht `structure.narrowFold` kan in elk sneltoetsenschema worden gekoppeld. De schakelaar volgt
de buffer: amber verlicht wanneer het venster de beperking instelde, onverlicht met een amberkleurige rand
wanneer een toetscombinatie zoals `C-x n n` dat deed (een klik beperkt dan in plaats daarvan tot het blok).
Verbreden op welke manier ook — de badge, de balk, `C-x n w` — beëindigt de
modus. `C-x n d` en `C-x n f` zoeken hun definitie en blok in het hele
document, zoals Emacs doet, dus een beperkte buffer kan worden beperkt tot de
definitie eromheen.

**Rechthoeken** werken op de kolommen tussen point en mark, en elke opdracht is één
stap voor ongedaan maken. Het zijn tekenkolommen, dus een tab telt als één, en de rechthoek
wordt apart van de kill ring onthouden, zoals in Emacs.

**Registers** bevatten een stuk tekst of een plek om naar terug te keren, elk onder een
naam van één toets:

| Registeropdracht | Opdracht | Emacs-toets |
| --- | --- | --- |
| De selectie naar een register kopiëren (`C-u` knipt haar) | `edit.copyToRegister` | `C-x r s` |
| De tekst van een register invoegen, cursor ervoor | `edit.insertRegister` | `C-x r i` |
| Het bestand en de positie van de cursor opslaan | `edit.pointToRegister` | `C-x r space` |
| Naar een opgeslagen positie springen | `edit.jumpToRegister` | `C-x r j` |
| Registers tonen | `edit.viewRegisters` | (palet) |

Elke opdracht leest de naam van het register uit de volgende toets die je typt, met een prompt
in de statusregel; Escape, de cursor verplaatsen of de editor verlaten annuleert.
Springen opent het bestand van de positie als het gesloten is, en een opgeslagen positie volgt
bewerkingen in haar bestand zolang dat bestand open is. Een niet-opgeslagen buffer heeft geen positie om
op te slaan. *Bewerken: Registers tonen* toont ze allemaal in een kiezer, en er een kiezen voegt
de tekst ervan in of springt naar de positie ervan. Registers bestaan zolang de sessie duurt, één set per
venster. Alleen het Emacs-sneltoetsenschema koppelt ze aan toetsen, maar elke registeropdracht staat in het
palet.

**Query-replace** stopt bij elke overeenkomst en wacht: `y` of Spatie vervangt, `n` of
Backspace slaat over, `!` vervangt alle overige, `.` vervangt deze en stopt, en
`q`, Enter of Escape stopt ermee. De regexp-modus vult groepsverwijzingen als `$1` in. In het
Emacs-sneltoetsenschema voert `M-%` query-replace uit in plaats van de vervangmodus van de zoekbalk
te openen; de andere sneltoetsenschema's blijven ongewijzigd.

Het **voorvoegselargument `C-u`** geeft de volgende opdracht een aantal: `C-u 5 C-n` gaat
vijf regels omlaag, `C-u 3 C-k` knipt er drie, `C-u 40 -` voegt veertig streepjes in. Een kale
`C-u` is 4 en herhalen vermenigvuldigt met vier, cijfers erna vormen dat getal,
en `C-g` annuleert een half getypt argument. `C-u C-SPC` wordt speciaal behandeld als
mark terughalen. Alleen het Emacs-sneltoetsenschema koppelt `C-u`.

Sommige delen van Emacs zijn niet overgenomen:

- Een aantal met `C-u` herhaalt de volgende opdracht. Het is geen echt numeriek argument, dus
  een negatief aantal keert een beweging niet om.
- Registers bevatten alleen tekst en posities: er zijn geen registers voor getallen, rechthoeken of
  vensterindelingen.
- De mark ring geldt per buffer; er is geen globale mark ring over buffers heen.
- Er is geen dabbrev. `M-/` opent in plaats daarvan het aanvullen, zoals `C-M-i`.

## Tekenreeksbewerking

Zet de **schrijfwijze** van de selectie of de identifier bij de cursor om
(camelCase, PascalCase, snake_case, SCREAMING_SNAKE_CASE, kebab-case, dot.case),
met *Schrijfwijze doorlopen*, dat een token bij herhaald drukken door de schrijfwijzen laat
lopen (`edit.case.cycle`), en *Hoofd-/kleine letters omwisselen* (`edit.case.swap`). Transformaties van hele regels
werken op de selectie of het hele bestand: oplopend/aflopend sorteren
(getallen herkend, hoofdletterongevoelig), sorteren op lengte, omkeren, schudden, dubbele
of lege regels verwijderen, en witruimte aan het einde van regels inkorten. Elk daarvan is een
opdracht in het palet, of je bereikt ze allemaal vanuit één filterbare kiezer, *Bewerken:
Tekenreeksbewerking…* (`C-c x`).

Daarnaast staan nog twee sorteringen: *Regels sorteren (hoofdlettergevoelig)*
(`edit.sortLinesCaseSensitive`) gebruikt de gewone tekenvolgorde, dus hoofdletters komen
vóór kleine letters en cijfers worden één voor één vergeleken, en *Regels sorteren, uniek*
(`edit.sortLinesUnique`) sorteert in natuurlijke volgorde en houdt van elke regel één exemplaar.

*Overeenkomende regels behouden…* (`edit.keepLines`) en *Overeenkomende regels verwijderen…*
(`edit.removeLines`) vragen om een reguliere expressie en behouden, of verwijderen, de regels
die ermee overeenkomen, in de regels van de selectie of het hele bestand, zoals keep-lines en
flush-lines van Emacs.

*Getal verhogen* (`edit.incrementNumber`, `C-c =`) en *Getal verlagen*
(`edit.decrementNumber`, `C-c -`) wijzigen het getal bij elke cursor, of het volgende
getal op die regel; met een selectie het eerste getal erin. Ze begrijpen
negatieve getallen (`x = -1`, terwijl `a-1` een aftrekking is), behouden voorloopnullen (`007`
wordt `008`), behouden de hoofdletters en breedte van een hexadecimaal getal (`0x0f` wordt
`0x10`), en kunnen getallen van elke grootte aan. `C-u 10 C-c =` verhoogt met tien. De
grafische sneltoetsenschema's laten ze aan het palet over.

De opdrachten voor **coderen en decoderen** herschrijven de geselecteerde tekst, bij elke selectie
tegelijk, als één stap voor ongedaan maken. Ze hebben een selectie nodig. Als een decodering
een van de selecties niet kan lezen, verandert er nergens iets en zegt de statusregel dat.

| Coderen / decoderen | Opdrachten | Wat het doet |
| --- | --- | --- |
| Base64 | `edit.encode.base64` / `edit.decode.base64` | De UTF-8-bytes van de tekst als Base64; decoderen accepteert het standaardalfabet en het URL-veilige alfabet en negeert witruimte |
| URL | `edit.encode.url` / `edit.decode.url` | Procentcodering, met spaties als `%20`; decoderen leest `+` ook als een spatie |
| JSON-tekenreeks | `edit.escape.json` / `edit.unescape.json` | Escapet voor gebruik binnen een JSON-tekenreeks, zonder de aanhalingstekens toe te voegen |
| HTML | `edit.escape.html` / `edit.unescape.html` | Escapet `&`, `<`, `>`, `"` en `'`; unescapen kent de gangbare benoemde entiteiten en elke numerieke, en laat onbekende ongemoeid |
| Unicode | `edit.escape.unicode` / `edit.unescape.unicode` | Elk niet-ASCII-teken als een escape `\uXXXX`, en terug |

## Hexviewer

Als je een **binair** bestand opent (een uitvoerbaar bestand, een archief, een `.class`, enzovoort), zie je een
alleen-lezen dump `offset | hex | ASCII` in plaats van onleesbare tekst. PDF's en afbeeldingen
zijn de uitzondering: die openen in hun eigen pagina- en afbeeldingsviewer. Binaire bestanden
worden herkend aan hun inhoud, en van grote bestanden wordt het eerste deel getoond met een
melding dat de rest is afgekapt. *Beeld: Openen als hex* (`view.openAsHex`) opent de bytes van elk
bestand geforceerd als hex, en *Beeld: Openen als tekst* schakelt terug.

Het rechtsklikmenu van de dump bevat **Kopiëren** en **Alles selecteren**, en Bewerken → Kopiëren en
Alles selecteren werken er met hun toetsen op zolang de dump de toetsenbordfocus heeft. Het tabblad ervan is een
tabblad zoals elk ander: het heeft het volledige tabbladmenu, kan worden vastgezet, en **Gesloten
tabblad heropenen** brengt het terug als hex.

![sample.bin alleen-lezen geopend in de hexviewer: een offsetkolom, zestien bytes per rij in hex, en de afdrukbare tekens rechts](/screenshots/docs/hex-viewer.png "Een binair bestand opent als een dump van offset, hex en ASCII.")

## Alleen-lezen en Weergavemodus

Maak een buffer alleen-lezen met `C-x C-q`, zodat hij niet per ongeluk kan worden bewerkt.
Typen en bewerkingsopdrachten worden geblokkeerd, terwijl kleuring, samenvouwen, zoeken en
kopiëren blijven werken. Een bestand dat op schijf niet beschrijfbaar is, opent automatisch
alleen-lezen, en wordt nooit stilzwijgend vervangen: Opslaan vraagt het eerst (één keer per bestand),
en automatisch opslaan meldt dat het niet kan schrijven. Een **balk Weergavemodus** zoals in Word staat boven de editor met
een knop *Bewerken inschakelen* wanneer het bestand beschrijfbaar is, en zolang het alleen-lezen is,
bladert **Spatie** omlaag en **Backspace** omhoog, zoals in een pager.

Sommige bestanden zijn traag of riskant om in te typen, dus de eerste keer dat een tabblad zo'n bestand laadt,
opent het in de Weergavemodus, en de balk zegt waarom:

- **Een bestand van 200.000 regels of meer**, of van 16 MB of meer. Het opent in de
  [modus voor grote bestanden](/docs/troubleshooting#performance), die geen ongedaan maken bijhoudt.
- **Een bestand met een regel van een miljoen tekens of meer** (1.048.576). Zo'n
  regel is te breed om snel op te maken, dus ook dat bestand opent zonder ongedaan maken.
- **Geminimaliseerde of gegenereerde code**: een bestand van minstens 100.000 tekens waarvan de
  regels gemiddeld 500 tekens of meer lang zijn, zoals `dist/bundle.min.js`. Dat houdt
  ongedaan maken. Markdown, Typst, platte tekst, logs, CSV en TSV, Markwhen en diffs tellen nooit
  als geminimaliseerd, omdat hun lange regels alinea's of records zijn.

**Bewerken inschakelen** maakt het bestand bewerkbaar, en opnieuw laden zet het niet
terug in de Weergavemodus. Zolang een bewerkbaar bestand geen ongedaan maken heeft, toont de statusbalk
**Bewerkbaar, geen ongedaan maken**; de tooltip zegt waarom, en een klik erop maakt het bestand
weer alleen-lezen. Zie [Bestanden zonder ongedaan maken](/docs/undo-history#files-without-undo)
voor hoe bulkbewerkingen daar veilig blijven.

![Een tekstbestand dat op schijf alleen-lezen is, geopend met de balk Weergavemodus erboven: Dit bestand is geopend om te bekijken, Spatie bladert omlaag, Backspace bladert omhoog, en rechts Alleen-lezen op schijf (geen schrijfrechten); de statusbalk toont Alleen-lezen](/screenshots/docs/view-mode.png "Een bestand zonder schrijfrechten opent in de Weergavemodus, en de balk zegt waarom.")

Voor bestaande lokale bestanden schrijft Opslaan eerst een vervangend bestand en zet het dat pas
op zijn plaats wanneer de volledige nieuwe inhoud klaar is. Als Editora geen
veilig tussenbestand kan maken, mislukt Opslaan zonder de bestaande bytes aan te raken. Een
bestand met harde links, of een bestand dat eigendom is van een andere gebruiker, wordt in plaats daarvan ter plekke beschreven, zodat
elke naam van het bestand de nieuwe inhoud krijgt en het eigendom behouden blijft.

Een bestand waarvan Editora de codering niet kan detecteren, zoals een Shift_JIS- of GBK-bestand,
opent zonder een byte te verliezen, met de codering in de waarschuwingskleur; zie
[Bestandscoderingen](/docs/workspace#file-encodings).

## Witruimte en de kolomliniaal

De kaart **Weergave** van Instellingen → Editor schakelt witruimtemarkeringen, de
linialen, inspringlijnen, de minimap en regelnummers in of uit. Deze worden getekend als
lichte overlays, alleen voor de zichtbare regels, zodat ze ook bij grote bestanden
weinig kosten. De andere kaarten van de pagina zijn **Bewerken** (meerdere cursors, tags
automatisch hernoemen en sluiten, [HTML-opmaakcontroles](/docs/html#markup-checks),
automatisch opvullen, de projectsymboolindex),
**Klembord**, **Inspringing**, **Opslaan** (automatisch opslaan, opslaan als beheerder),
**Prestaties**, **Logs**, **CSV**, **Bestandsvoorbeelden** en **Exporteren en afdrukken**.
Zolang de Eenvoudige UI-modus aan staat, zegt de kaart Weergave dat regelnummers, de
minimap en inspringlijnen verborgen blijven, wat hun schakelaars ook zeggen.

**Linialen** zijn verticale lijnen op gekozen kolommen, standaard 80. In Instellingen →
Editor neemt **Linialen** een lijst (`80, 120`; leeg voor geen) en neemt **Linialen per
taal** lijsten die haar voor een bestandstype vervangen
(`java: 100; python: 79, 88`; een bestandstype met niets na de dubbele punt heeft geen linialen). De namen zijn de
bestandstypen uit de lijst **Bestandstypen** op de pagina Spellingcontrole (`java`, `python`,
`shell`…), in elke combinatie van hoofd- en kleine letters; ze worden in kleine letters opgeslagen. Tekst die niet
kan worden gelezen, zoals een kolom boven 1000 of een naam die geen bestandstype heeft, kleurt het veld
rood met de reden in de tooltip, en er wordt niets opgeslagen totdat je het herstelt. Beide
rijen zijn grijs zolang **Linialen tonen** uit staat. Vanuit het palet stelt
*Editor: Linialen instellen…* (`editor.setRulers`) de globale lijst in en stelt *Editor: Linialen
voor deze taal instellen…* (`editor.setLanguageRulers`) die van de taal van het huidige bestand in,
waarbij een leeg antwoord teruggaat naar de globale linialen. Een
`.editorconfig` kan de eerste liniaal verplaatsen of ze allemaal verbergen; zie
[Linialen en max_line_length](/docs/editorconfig#rulers-and-max_line_length).
*Beeld: Linialen in-/uitschakelen* (`view.toggleColumnRuler`) toont of verbergt ze.

**Inspringlijnen** zijn vage verticale lijnen op elk inspringniveau, doorgetrokken
over lege regels en overgeslagen bij samengevouwen regels, in een kleur die het
thema volgt. Elke lijn staat op de kolom waar de tekst van zijn niveau begint, gemeten
aan de tekst zoals die is opgemaakt: ze volgt de tekst wanneer de regelnummers breder worden
of worden uitgezet en wanneer het lettertype verandert, en ze valt op de tabstops
van een bestand dat met tabs inspringt en op de spaties van een proportioneel lettertype. Wanneer je
zijwaarts scrolt, wordt een lijn waarvan de kolom onder de regelnummers is verdwenen, verborgen. Ze
staan standaard aan; zet ze uit in Instellingen → Editor of met *Beeld: Inspringlijnen
in-/uitschakelen* (`view.toggleIndentGuides`). Ze zijn verborgen in de Zenmodus, de Eenvoudige
UI en de modus voor grote bestanden.

### Regelafbreking

Regelafbreking wordt per soort bestand ingesteld. Markdown en platte tekst breken lange regels
standaard af op de breedte van de editor, omdat hun regels alinea's zijn; code doet dat niet,
en scrolt in plaats daarvan zijwaarts. Elk heeft een eigen rij onder **Instellingen → Editor →
Weergave**:

| Rij in Instellingen | Geldt voor | Standaard |
| --- | --- | --- |
| Lange regels afbreken in code | Elke taal behalve Markdown en platte tekst | Uit |
| Lange regels afbreken in Markdown en platte tekst | Markdown en platte tekst | Aan |

*Beeld: Regelafbreking in-/uitschakelen* (`view.toggleWordWrap`, geen standaardtoets) schakelt de rij
om die geldt voor het bestand dat vooraan staat, en de statusbalk zegt welke het heeft gewijzigd.

Een buffer die een regel van 10.000 tekens of meer krijgt, of een reeks van 2.000
tekens zonder spatie (een geminimaliseerd bestand, een geplakte `data:`-URI), blijft
onafgebroken, omdat het afbreken van zulke tekst heel traag is. *Beeld: Regelafbreking in-/uitschakelen*
breekt die buffer toch af.
