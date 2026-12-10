---
title: Codenavigatie
description: "De symbolenindex van het project, vastgezet scrollen, Definitie bekijken, voorbeeldtabbladen, gerelateerde bestanden, en springen zonder je plek kwijt te raken."
source: edbc2620efc9
---

Deze pagina behandelt twee kanten van je verplaatsen door code. **Bereik** is of het
ding überhaupt te vinden is, wat de symbolenindex zonder server regelt. **Flow**
is of je kunt springen zonder je plek kwijt te raken, wat de opdrachten voor bekijken, voorbeelden en
gerelateerde bestanden regelen.

Voor kiezers, zoeken en zoeken in het hele project, zie
[Navigatie en zoeken](/docs/navigation).

## Ga naar symbool in project

**Ga naar symbool in project** (`index.gotoSymbol`) vindt een klasse, methode of
functie overal in het project **zonder dat er een taalserver is geïnstalleerd**. Editora
heeft een eigen scanner voor declaraties, dus de opdracht werkt bij de eerste keer en in
elke taal die een grammatica meebrengt maar geen server heeft. Een project in een
[externe map](/docs/remote) heeft geen symbolen.

![De kiezer Ga naar symbool in project met klassen en methoden waarvan de naam overeenkomt met Keymap, elk met bestand en regel](/screenshots/features/code-navigation.png "Ga naar symbool in project, zonder draaiende taalserver.")

Hij dekt Java, Kotlin, Groovy, Scala, Clojure, C#, Python, JavaScript, JSX,
TypeScript, TSX, Go, Dart, Rust, C, C++, Ruby, Elixir, PHP, shell en Lua. Hij
legt
de soorten symbolen vast die een patroon betrouwbaar kan herkennen: type, interface, enum,
methode, functie, veld, variabele en module. LSP kent zesentwintig soorten, en de meeste
daarvan hebben echte typeresolutie nodig om ze uit elkaar te houden.

In Clojure legt hij de namespace vast en de definities die in de eerste
kolom staan (`def`, `defonce`, `defn`, `defn-`, `defmacro`, `defmulti`, `deftest`,
`defprotocol`, `definterface`, `defrecord`, `deftype`), dus een vorm binnen een
`(comment …)`-blok wordt weggelaten. In Groovy worden `task foo(…)` en de andere aanroepen van
een Gradle-build niet voor methoden aangezien.

In shellscripts legt hij functies vast in elke gangbare vorm (`name()`,
`function name`, `name ()` met de accolade op de volgende regel), inclusief namen
zoals `mylib::helper`, `lib.fn` en `my-fn`. Hij legt ook variabelen op scriptniveau vast
die aan het begin van een regel worden gedeclareerd met `readonly`, `declare`, `typeset`
of `export NAME=`. De `local`-variabelen van een functie en gewone toewijzingen als `x=1`
worden weggelaten. Tekst binnen een here-document of een string tussen aanhalingstekens die over meerdere regels loopt,
wordt overgeslagen, dus een gegenereerd script of een gebruiksbericht voegt niets toe. Een script zonder
extensie, zoals `bin/release`, wordt geïndexeerd aan de hand van de `#!`-regel.

In Python legt hij klassen, functies en methoden vast (ook `async def`),
constanten in hoofdletters aan het begin van een regel (`MAX_SIZE = 10`), en type-aliassen
(`type Vector = list[float]`, `Json: TypeAlias = dict[str, object]`). Een
methode toont de klasse waaronder hij is ingesprongen, geneste klassen inbegrepen, dus
`Point.norm` en de `norm` van een andere klasse worden uit elkaar gehouden. Een `def` of `class` binnen
een string of docstring wordt overgeslagen.

Dezelfde index ligt onder de bestands- en symboolhelft van
[Overal zoeken](/docs/navigation#search-everywhere),
[Gerelateerd bestand openen](#go-to-related-file) en
[Ga naar definitie zonder taalserver](#go-to-definition-without-a-language-server).

### Hij wordt pas opgebouwd wanneer nodig

De index wordt **niet** opgebouwd wanneer een project opent, want door elk bestand lopen is
verspild werk als je nooit naar een symbool vraagt. De eerste zoekvraag doet die ronde. Die
duurt minder dan een seconde voor een project van 650 bestanden en wordt in de statusbalk aangekondigd, zodat
het er niet uitziet alsof alles vastloopt. Daarna is de index incrementeel: een bestand opslaan
scant alleen dat bestand opnieuw, vanuit de tekst die al in het geheugen staat.

Er is geen tweede bestandssysteemwatcher; de [projectboom](/docs/workspace)
draait er al een, en een bestand dat hij meldt als buiten de editor gewijzigd, wordt
vanzelf opnieuw gescand. Wanneer de boom een wijziging niet kan verklaren (bijvoorbeeld veel bestanden
tegelijk), wordt de index als verouderd gemarkeerd en loopt de volgende zoekvraag opnieuw door het
project. **Symbolenindex opnieuw opbouwen** (`index.rebuild`) dwingt die ronde af.

Hij respecteert je `.gitignore` op dezelfde manier als Zoeken in bestanden en de projectboom,
slaat `node_modules` over, zelfs zonder `.gitignore` (zie
[Zoeken in bestanden](/docs/navigation#find-in-files)),
slaat bestanden groter dan 2 MB over, en is begrensd op 20.000 bestanden en 400.000 symbolen, zodat
hij op de achtergrond niet onbeperkt kan groeien. Met **Bestanden en mappen uit .gitignore
uitsluiten van zoeken** uit wordt ook `node_modules` doorlopen, maar pas
na de eigen bestanden van het project, zodat een grote `node_modules` de index niet kan vullen
en je eigen code buiten de boot laat vallen.

### Hij meldt met opzet te weinig

Wanneer de scanner het niet zeker weet, legt hij niets vast. Een ontbrekende declaratie kost
je één terugval op zoeken, terwijl een verzonnen declaratie je naar iets stuurt dat
niet bestaat.

De index is een **terugval** voor wanneer er geen taalserver draait. Waar een
[taalserver](/docs/lsp) draait, is die hier in alle opzichten beter in,
dus gebruik daar **LSP: Ga naar symbool in werkruimte** (`lsp.gotoSymbol`).

Schakel hem uit in **Instellingen → Editor → Bewerken** ("Projectsymbolenindex (geen taalserver nodig)"), of met
`view.toggleSymbolIndex`. Uitschakelen geeft de symbolen van het project vrij.

## Ga naar definitie zonder taalserver

**LSP: Ga naar definitie** (`lsp.gotoDefinition`) vraagt het eerst aan de
[taalserver](/docs/lsp). Wanneer LSP uit staat, wanneer geen
server het bestand afhandelt, of wanneer de server niets vindt, zoekt Editora de
naam bij de cursor zelf op: eerst in de eigen declaraties van het bestand, dan in de
symbolenindex van het project. Eén treffer springt daarheen; meerdere openen de symboolkiezer.
De statusbalk meldt wanneer de index het antwoord gaf, of dat er geen declaratie is gevonden.

Dit werkt voor de talen die de index leest (zie de lijst hierboven). In
JavaScript en TypeScript gaat het opzoeken in het bestand zelf per scope: een parameter, een
lokale variabele of een `catch`-binding gaat naar de declaratie ervan in de omringende
functie of het omringende blok, en een geïmporteerde naam naar de `import`-regel ervan, in plaats van naar een
naam op het hoogste niveau die toevallig overeenkomt (zie
[Kleuring, aanvullen en spelling](/docs/languages#javascript-and-typescript)). In andere
talen heeft de opdracht nog steeds een server nodig. Ctrl+klik op een naam heeft ook
een draaiende server nodig.

In een HTML-pagina openen Ga naar definitie en Ctrl/Cmd-klik op een `href` of `src`
het bestand dat de link noemt, bij het element dat het `#fragment` ervan noemt, met of
zonder server; zie [Links volgen](/docs/html#following-links).

Houd Ctrl (Cmd op macOS) ingedrukt boven code om te zien waar Ctrl/Cmd-klik naartoe zou gaan: het
symbool onder de muis wordt onderstreept en de aanwijzer wordt een hand wanneer Ga naar
definitie je van daaruit ergens heen kan brengen, dus bij een symbool dat de taalserver
oplost, of bij de `href` of `src` van een HTML-pagina. Klik om erheen te gaan; laat de toets
los en de onderstreping verdwijnt. Er wordt niets onderstreept waar een klik
niets zou vinden, en ook niet in een Markdown-bestand (de links daarin zien er al als links
uit) of een bestand dat in de modus voor grote bestanden is geopend.

## Vastgezet scrollen

**Vastgezet scrollen** zet de koppen van de omringende scopes vast boven het zichtbare gebied, zodat je diep
in een lange methode nog steeds de klasse, de methode en het blok ziet waar je
in zit. Klikken op een vastgezette rij springt naar die kop. De koppen zijn de
blokken die kunnen worden samengevouwen, dus in Python komen ze uit de inspringing en is er geen
taalserver nodig.

Twee regels zorgen dat het niet in de weg zit:

- **Een kop die al op het scherm staat, wordt niet vastgezet.** Vastzetten zou de echte
  regel bedekken met een kopie van zichzelf.
- **Wanneer de keten dieper is dan het maximum (5 rijen), blijven de *buitenste* items
  staan.** De binnenste scope kun je afleiden uit de code die voor je
  staat; het type op bestandsniveau staat het langst buiten beeld.

Rijen worden opnieuw opgebouwd uit de kleuring die de editor al heeft toegepast, zodat ze
overeenkomen met wat er op het scherm staat en geen extra tokenizing kosten. Een vastgezette kop begint in
dezelfde kolom als de code, voorbij de marge, zodat hij uitlijnt met de regels
eronder. Het staat standaard aan, en uit in de
[modus voor grote bestanden](/docs/troubleshooting#performance), samen met het andere werk per zichtbaar gebied.
Schakel het in of uit in **Instellingen → Editor → Weergave** of met `view.toggleStickyScroll`.

## Definitie bekijken

**LSP: Definitie bekijken** (`lsp.peekDefinition`) toont een definitie *boven* de
editor en laat je plek, scrollpositie en aantal tabbladen zoals ze waren.

Vaak heb je van een definitie alleen de signatuur en een paar regels van de body nodig,
en daarvoor is het niet de moeite waard om je plek te verlaten. Het venster toont een paar regels
context en een stuk of twaalf van de definitie, met syntaxiskleuring. **Enter** maakt de
echte sprong en **Esc** sluit het venster.

Een doel in een bibliotheek zonder bestand om te lezen valt terug op de volledige ga-naar-definitie
in plaats van een fout te melden.

Heeft een [taalserver](/docs/lsp) voor het bestand nodig.

![Een bekijkvenster boven Main.java dat de methode checkout uit Shelf.java op regel 39 toont, met de definitieregel gemarkeerd tussen de regels eromheen, en onderaan "Enter om te openen · Esc om te sluiten"](/screenshots/docs/peek-definition.png "Definitie bekijken op een aanroep van checkout: de body van de methode, gelezen zonder Main.java te verlaten.")

## Naar definitie gaan in een splitsing

**LSP: Ga naar definitie in splitsing** (`lsp.gotoDefinitionInSplit`) zet de
definitie in een nieuwe [editorgroep](/docs/workspace-layout#editor-groups-two-files-at-once) en laat de
oorsprong waar hij was, zodat de aanroep en het aangeroepene samen op het scherm staan.

Een definitie in *hetzelfde bestand* springt zonder te splitsen: er is maar één tabblad, dus
de splitsing zou het verplaatsen en de groep waar het vandaan kwam leeg achterlaten.

## Voorbeeldtabbladen

Rondkijken gebruikt één tabblad, hoeveel bestanden je ook even bekijkt. Met de pijltjestoetsen door een
kiezer lopen, of een definitie volgen om te zien wat iets is, hergebruikt één enkele plek
waarvan de titel **cursief** is om te laten zien dat hij nog niet permanent is, hetzelfde idee als
de markering voor niet-opgeslagen wijzigingen.

Het wordt een permanent tabblad wanneer je ervoor kiest:

- **het bestand bewerken** maakt het permanent, en
- **het expliciet openen** (vanuit de bestandszoeker, de projectboom, overal
  waar het geen vluchtige blik is) maakt het permanent.

Een bestand dat al open is, wordt **nooit teruggezet** naar de voorbeeldplek. Je hebt het met
opzet geopend, en op die plek zou het vervangen worden zodra je naar iets
anders keek. Een bestand met niet-opgeslagen wijzigingen wordt ook nooit hergebruikt.

## Gerelateerd bestand openen

**Ga naar: Gerelateerd bestand** (`nav.relatedFile`) koppelt een bestand aan zijn tegenhanger: een
test en de klasse die hij test, een header en de implementatie ervan, een component en de
stylesheet ervan. Het werkt in beide richtingen, en vanuit een test wordt eerst de geteste klasse
aangeboden. Het staat in het menu **Navigeren**, op `C-c S-t` in het Emacs-sneltoetsenschema
en Ctrl+Shift+T in het IntelliJ-sneltoetsenschema.

| Van | Biedt aan |
| --- | --- |
| `Foo.java` | `FooTest.java`, `FooTests.java`, `FooSpec.java`, `FooIT.java` |
| `FooTest.java` | `Foo.java` |
| `test_foo.py` | `foo.py` |
| `foo.c` | `foo.h` |
| `foo.cpp` | `foo.hpp`, `foo.hxx`, `foo.h` |
| `util.ts` | `util.d.ts`, `util.js` |
| `util.d.ts` | `util.ts`, `util.js` |
| `util.mts`, `util.cts` | `util.d.mts` en `util.mjs`, `util.d.cts` en `util.cjs` |
| `Button.tsx` | `Button.jsx`, `Button.css`, `Button.scss` |
| `Button.jsx` | `Button.tsx`, `Button.css`, `Button.scss` |
| `app.js` | `app.ts`, `app.d.ts`, `app.css`, `app.scss`, `app.html` |
| `index.html` | de stylesheets en scripts die het laadt (`<link href>`, `<script src>`) |
| `site.css`, `main.js`, `main.mjs` | de pagina's van het project die het laden, eerst |
| `x_test.go`, `x.test.ts`, `x.spec.ts` | `x.go`, `x.ts` |

De twee rijen voor webpagina's komen uit de links van de pagina's en niet uit namen. Vanuit een
stylesheet of script leest Editora tot 500 van de geïndexeerde pagina's van het project om
de pagina's te vinden die het laden, dus die richting heeft de
[symbolenindex](#go-to-symbol-in-project) nodig.

Dit zijn conventies, dus Editora stelt kandidaatnamen voor in volgorde van voorkeur
en biedt alleen de namen aan die **bestaan**. Een conventie die in je
project niet opgaat, kost niets, en daarom kan de lijst ruim zijn. Een
tegenhanger staat zelden naast zijn partner (een test staat onder `src/test`, een
header onder `include`), dus de naastgelegen map is alleen de eerste plek waar wordt gekeken;
de [symbolenindex](#go-to-symbol-in-project) kent elk bestand in het project en
vindt de rest.

Eén treffer wordt geopend. Bij meerdere verschijnt een kiezer, omdat `Foo.css` en `Foo.scss` allebei
kunnen bestaan en alleen jij weet welke bedoeld was.

Een Java-klasse onder `src/main/java` zonder test krijgt er een aangeboden: Editora vraagt of het
een JUnit 5-test moet maken in hetzelfde package onder `src/test/java`, de map
waarin Maven en Gradle kijken, en opent hem.

## Je plek behouden

Een sprong (Ga naar definitie, een klik in Structuur, een zoekresultaat) scrollt zijwaarts
naar de kolom van het doel en ook naar de regel ervan, zodat de regel nooit wordt getoond met
het begin afgesneden en een doel ver in een lange regel op het scherm staat.

Drie dingen werken hier samen, en elk ervan is beschreven waar het thuishoort:

- [**Terug en vooruit**](/docs/navigation#back-and-forward) loopt door de
  spronglijst.
- [**Recente locaties**](/docs/navigation#recent-locations) toont het spoor van de
  sessie met de regel waarop je stond, en toont een voorbeeld terwijl je er met de pijltjestoetsen doorheen loopt.
- [**Bladwijzers**](/docs/bookmarks-notes) markeren plekken waar je bewust naar wilt
  terugkeren, en een **geheugensteun** maakt van een bladwijzer één toetscombinatie.

Elk sneltoetsenschema koppelt Terug en Vooruit; bladwijzers hebben alleen standaardcombinaties in het
Emacs-sneltoetsenschema. Definitie bekijken is gekoppeld in het
[IntelliJ-sneltoetsenschema](/docs/keymaps#java-chords) (`Ctrl+Shift+I`) en het VS Code-sneltoetsenschema
(`Alt+F12`), en Gerelateerd bestand in IntelliJ (`Ctrl+Shift+T`) en Emacs
(`C-c S-t`). Ga naar symbool in project, Recente locaties en Ga naar definitie in
splitsing hebben geen standaardcombinatie. Koppel de opdrachten die je gebruikt via **Instellingen → Sneltoetsenschema's**.
