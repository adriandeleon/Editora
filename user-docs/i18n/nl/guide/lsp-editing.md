---
title: Code wijzigen met een server
description: "Codeacties, snelle oplossingen, hernoemen met een voorbeeld, Java-refactorings, opmaak, en de vouw- en selectiebereiken van de server."
source: b0415fdb00d6
---

Wat een [taalserver](/docs/lsp) toevoegt voor het wijzigen van code.

## De code wijzigen

| Functie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Codeacties / snelle oplossingen | `lsp.codeActions` | `C-c l a` | CUA, Sublime Text, VS Code: Ctrl+.; IntelliJ: Alt+Enter, Ctrl+. |
| Genereren (Java) | `lsp.generate` | `C-c l g` | IntelliJ: Alt+Insert |
| Dit refactoren (Java) | `lsp.refactorThis` | `C-c l t` | IntelliJ: Ctrl+Alt+Shift+T |
| Laatste refactoring ongedaan maken | `lsp.undoRefactoring` | `C-c l u` | — |
| Symbool hernoemen | `lsp.rename` | `C-c l r` | CUA, Sublime Text, VS Code: F2; IntelliJ: Shift+F6 |
| Document opmaken (of de selectie) | `lsp.formatDocument` | `C-c l f` | CUA, Sublime Text, VS Code: Alt+Shift+F; IntelliJ: Ctrl+Alt+L |
| Imports organiseren | `lsp.organizeImports` | `C-c l o` | VS Code: Alt+Shift+O; IntelliJ: Ctrl+Alt+O |
| Bestand opschonen (Java) | `lsp.cleanUp` | (palet) | — |
| Slimme typeaanvulling (Java) | `lsp.smartTypeCompletion` | (palet) | IntelliJ: Ctrl+Shift+Space |
| Volledig gekwalificeerde naam kopiëren | `lsp.copyQualifiedName` | (palet) | IntelliJ: Ctrl+Alt+Shift+C |
| Projectconfiguratie opnieuw laden | `lsp.reloadProject` | (palet) | — |
| Opnieuw inspringen tijdens het typen | `view.toggleOnTypeFormatting` | (palet) | — |
| Imports toevoegen voor geplakte Java-code | `view.togglePasteImports` | (palet) | — |
| Slimme plaatsing van puntkomma | `view.toggleSmartSemicolon` | (palet) | — |

**Codeacties** vragen de server wat hij kan doen bij de cursor of selectie: snelle
oplossingen voor de diagnostiek daar, hulpacties, en refactorings om te extraheren en te inlinen.
De lijst **opent bij de cursor**, waar je kijkt, met de oplossingen eerst,
dan hulpacties, refactorings en bronacties, elke rij in woorden gelabeld als **Repareren**,
**Hulp**, **Refactoren** of **Genereren**, en een titel die de server twee keer aanbiedt, wordt
één keer getoond. De oplossingen voor het probleem van een regel worden overal op die regel aangeboden, niet
alleen op de kronkellijn. Typen verkleint de lijst tot titels die bevatten wat je typt
(Backspace maakt hem weer groter) in plaats van de code erachter te bewerken; pijltjestoetsen of
`C-n` / `C-p` verplaatsen, Enter past toe, Escape of `C-g` sluit. Elke vorm van actie wordt ondersteund, inclusief een opdracht aan de serverkant waarvan de
bewerkingen
terugkomen via `workspace/applyEdit`. Een bewerking van het geopende bestand is één
ongedaan-maakstap; een die andere bestanden wijzigt, wordt toegepast en opgeslagen als één
[refactoring](/docs/java#java-refactorings-that-ask-a-question), en samen ongedaan gemaakt. `Ctrl-.` / `Cmd-.` is gekoppeld in de sneltoetsenschema's VS Code, CUA, Sublime en IntelliJ,
en `C-c l a` in het Emacs-sneltoetsenschema; de opdracht staat in het palet en
het rechtermuisknopmenu in elk sneltoetsenschema.

**Imports organiseren** werkt zoals de server van het bestand het doet: het eigen
verzoek van jdtls, de organize-imports-opdracht van Pyright, of de organize-imports-codeactie
van de server. Als de server geen van deze heeft, meldt de statusbalk dat. Op een
Python-bestand gebruikt **Document opmaken** Ruff of Black; zie
[Python opmaken](/docs/python#formatting-python). Pyright biedt zelf geen snelle oplossingen,
dus op een Python-bestand voegt Editora **Importeren**, **Ongebruikte import verwijderen** en
**Negeren op deze regel** toe; zie [Snelle oplossingen voor Python](/docs/python#python-quick-fixes).

Een bewerking over meerdere bestanden wordt **helemaal of helemaal niet** toegepast. Een actie die
een map zou verwijderen of een bestaand bestand zou vervangen, vraagt het eerst en noemt de paden, en
alles wat een bewerking verwijdert of vervangt, wordt vooraf gekopieerd naar de
[lokale geschiedenis](/docs/local-history) (tekstbestanden tot 5 MB, zolang Lokale geschiedenis aan staat). Als Editora
wordt onderbroken midden in een bewerking die bestanden verplaatst of verwijdert, biedt de volgende
keer dat het project wordt geopend een dialoog **Onderbroken refactoring** aan om
de bestanden terug te zetten.

![Shelf.java met de cursor op een regel waarvan het type fout is en de lijst met codeacties open bij de cursor: twee rijen Repareren, Change type of label to double en Change type of total to String, dan een rij Hulp, Add final modifier for label, elk in woorden gelabeld](/screenshots/docs/lsp-code-actions.png "Codeacties openen bij de cursor: eerst oplossingen, dan hulpacties en refactorings.")

**Codegeneratie voor Java** heeft een eigen lijst, **Genereren…** (`lsp.generate`,
Alt+Insert in het IntelliJ-sneltoetsenschema): **Generate toString()**, **Generate
hashCode() and equals()**, **Generate Constructors**, **Generate Getters and
Setters**, **Generate Delegate Methods** en **Methoden overschrijven/implementeren…**
(`lsp.overrideMethods`, Ctrl+O in het IntelliJ-sneltoetsenschema). Voor Java worden ze niet
herhaald in de lijst met snelle oplossingen. Elk opent een lijst met selectievakjes zodat je kiest welke
velden of methoden je opneemt, met Space om aan of uit te vinken en Enter om te genereren;
hashCode() and equals() begint met elk veld aangevinkt, en Enter zonder iets
aangevinkt meldt dat. Delegate Methods vraagt eerst naar het veld waaraan gedelegeerd wordt, en
toont dan de methoden van dat veld. De server biedt deze alleen aan als de editor
verklaart dat hij de kiezer kan aansturen, en Editora doet dat.

![De lijst Genereren… boven Shelf.java: Generate Getters, Generate Constructors…, Generate hashCode() and equals()…, Generate toString()…, Override/Implement Methods… en Generate Delegate Methods…, elk gelabeld als Genereren](/screenshots/docs/lsp-generate.png "Genereren… op een Java-klasse.")

**Refactorings hebben eigen opdrachten**, in het submenu **Code ▸ Refactoren**
en het palet: **Dit refactoren…** (`lsp.refactorThis`) toont de refactorings bij de
cursor, en **Variabele extraheren**, **Constante extraheren**, **Veld extraheren**,
**Methode extraheren**, **Parameter introduceren**, **Inline**, **Verplaatsen…** en **Signatuur
wijzigen…** (`lsp.extractVariable`, `lsp.extractConstant`, `lsp.extractField`,
`lsp.extractMethod`, `lsp.introduceParameter`, `lsp.inline`, `lsp.move`,
`lsp.changeSignature`) voeren elk de refactoring uit die jdtls daar aanbiedt.

De extract-refactorings werken **bij een kale cursor**: zonder selectie vraagt Editora
de server welke expressies er zijn en laat je er een kiezen als er
meerdere zijn. Extraheren naar veld en Lokale variabele naar veld omzetten vragen waar het
veld geïnitialiseerd moet worden als er een keuze is. Na een extractie **opent Hernoemen op de naam die de
server koos** (`d`, `getTotal`), zodat je hem meteen een naam kunt geven.

Java heeft nog drie refactorings die eerst een vraag stellen (Verplaatsen, Interface
extraheren en Signatuur wijzigen): zie
[Java-refactorings die een vraag stellen](/docs/java#java-refactorings-that-ask-a-question).

**Een refactoring is één wijziging over bestanden heen.** Elk bestand dat een refactoring hernoemt,
verplaatst of aanmaakt, wordt opgeslagen, zodat het project meteen compileert, en een bestand dat ze
alleen opende om het te bewerken, wordt opgeslagen en het tabblad ervan gesloten. Een `.java`-bestand hernoemen in de
projectboom, of het (of een packagemap) naar een ander package slepen, is ook zo'n
refactoring: de klasse wordt hernoemd of de package-regel ervan meegewijzigd, en
de bestanden die haar gebruiken, worden bijgewerkt; **Verplaatsing ongedaan maken** zet haar op dezelfde manier terug.
Meerdere bestanden slepen is één refactoring: **Verplaatsing ongedaan maken** en **Laatste
refactoring ongedaan maken** zetten elk ze allemaal terug, en elk van beide beëindigt de ander. Alleen
bestanden slepen waarvoor jdtls niets te wijzigen heeft, zoals een tekstbestand, is geen
refactoring, dus de vorige blijft ongedaan te maken. Er loopt één sleepactie tegelijk: een drop
terwijl er een bezig is, zegt dat je opnieuw moet droppen als die klaar is, en Verplaatsing ongedaan maken zegt dat je
die ongedaan moet maken als die klaar is. Terwijl jdtls nog aan het laden is, of
niet antwoordt, vraagt Editora één keer voordat het Java-bestanden verplaatst zonder
hun package-regels bij te werken. **Ongedaan maken** in een van die bestanden
biedt aan de refactoring in al die bestanden ongedaan te maken, en **Laatste
refactoring ongedaan maken** (`lsp.undoRefactoring`) doet dat vanaf elke plek, waarbij hernoemde
bestanden worden teruggezet en aangemaakte worden verwijderd. Een hernoeming naar een naam die al bezet is,
wordt gemeld nadat ze is uitgevoerd, met de weg terug.

Drie opdrachten staan buiten het menu: **Imports organiseren** sorteert en snoeit de
imports van een bestand rechtstreeks (in Java, JavaScript en TypeScript), **Volledig gekwalificeerde naam kopiëren** zet de volledige naam van het
symbool bij de cursor op het klembord, en **Projectconfiguratie opnieuw laden** laat
de server `pom.xml` of `build.gradle` opnieuw lezen, ook vanuit het `pom.xml`-tabblad
zelf. Een buildbestand dat je opslaat, wordt vanzelf opgepikt, dus opnieuw laden is zelden
nodig. In Java vraagt Imports organiseren welke klasse een dubbelzinnige naam zoals
`Date` of `List` bedoelt, en dat doet de snelle oplossing **Add all missing imports** ook.
De vraag wacht op jou: ze krijgt geen time-out zolang ze open is, en verdwijnt
als de server stopt (een herstart). Een tweede Imports organiseren terwijl ze
open is, zegt dat je eerst moet antwoorden, en opslaan organiseert het bestand eronder niet.
Als het bestand verandert terwijl de vraag open is, geldt het antwoord niet meer en
zegt de status dat je Imports organiseren opnieuw moet uitvoeren.
Na een mislukte Gradle-import importeert het opslaan van het gerepareerde buildbestand het project
opnieuw, zoals **Projectconfiguratie opnieuw laden** doet vanuit elk van zijn tabbladen.

**Symbool hernoemen** hernoemt in de hele workspace. De prompt is vooraf ingevuld
met de huidige naam, en de server controleert eerst de plek, zodat je
vooraf hoort wanneer iets niet hernoemd kan worden. Een publieke Java-klasse hernoemen
**verplaatst ook haar `.java`-bestand**, en het tabblad, de sessiestatus en de taalserver volgen allemaal
naar het nieuwe pad. Een `.java`-bestand of een packagemap hernoemen in de
**Project**-boom hernoemt ook de klasse of het package, zodat verwijzingen,
`package`-regels en imports meegaan. `F2` is gekoppeld in de sneltoetsenschema's VS Code, CUA en
Sublime, `Shift+F6` in het IntelliJ-sneltoetsenschema, en `C-c l r` in het Emacs-sneltoetsenschema.

![De prompt Symbool hernoemen boven Shelf.java: een veld Nieuwe naam, vooraf ingevuld met discountFor, het symbool onder de cursor, met de knoppen Annuleren en OK](/screenshots/docs/lsp-rename.png "Symbool hernoemen: de prompt is vooraf ingevuld, en de server heeft de plek al gecontroleerd.")

<a id="rename-preview"></a>Een hernoeming die **verder reikt dan het bestand waar je naar kijkt**, laat je eerst zien wat ze
gaat doen: elk betrokken bestand, het aantal wijzigingen, en waar het naartoe verhuist, met
een vinkje naast elk bestand zodat je een bestand kunt weglaten. Het voorbeeld toont ook elk
bestand of elke map die de hernoeming **zou verwijderen** en elk bestaand bestand dat ze **zou
vervangen**, elk als zodanig gemarkeerd. Een hernoeming die beperkt blijft tot het huidige bestand, wordt
meteen toegepast, omdat het resultaat op het scherm staat en één keer ongedaan maken verwijderd is.

**Document opmaken** maakt het hele bestand opnieuw op via de server als die
opmaak aankondigt (ongedaan te maken, palet of rechtermuisknopmenu), inclusief `.json`, `.css` en
`.html` (voor HTML, zie [Opmaak](/docs/html#formatting) op de HTML-pagina:
`<pre>`, `<code>` en `<textarea>` blijven zoals ze geschreven zijn, en zonder de server maakt Editora
het zelf op). Met een selectie maakt het alleen de geselecteerde regels op. Het geeft de server de eigen inspringing van het bestand door: de `indent_style` en
`indent_size` uit [EditorConfig](/docs/editorconfig) als die er zijn, anders
wat het bestand al gebruikt, niet de globale tabgrootte. Een script met twee spaties blijft
twee spaties houden. Het geeft ook de `trim_trailing_whitespace` en
`insert_final_newline` van het bestand door (of de opslagregels van het project), zodat het opgemaakte bestand
er al uitziet zoals opslaan het schrijft; de XML-server voegt het laatste regeleinde
alleen toe als daarom wordt gevraagd. In een taal waarvan de server bereikopmaak ondersteunt, zet **Tab** ook
de inspringing van de huidige regel recht volgens de conventie van de server.

<a id="format-on-save"></a>**Opmaken bij opslaan met de taalserver** (Instellingen → LSP, standaard uit) voert
**Document opmaken** uit na elke keer dat je opslaat, voor elk bestand waarvan de server opmaakt: Go via gopls, Rust,
C en C++, shellscripts via shfmt, TOML, YAML, XML, HTML, CSS, JSON, Lua, Dart, C#, Terraform en de
andere. De opmaak en je opslag zijn één stap voor Ongedaan maken, en het bestand wordt opnieuw opgeslagen met de opmaak. Automatisch opslaan
maakt nooit op, en typen terwijl de server antwoordt, laat de opmaak vallen in plaats van op te slaan wat je typte.
**LSP: Opmaken bij opslaan voor deze taal in-/uitschakelen** (`lsp.toggleFormatOnSaveForLanguage`) laat de taal van het actieve
bestand weg, of neemt haar weer op; de weggelaten talen zijn de instelling *Talen die niet worden opgemaakt bij
opslaan* (`lspFormatOnSaveOff` in `settings.json`), die het palet ook bewerkt. Java,
JavaScript en TypeScript, en Python hebben hun eigen opmaken bij opslaan, op hun kaarten, waar deze instelling
niet aan komt: [Java](/docs/java#java-only-assists),
[JavaScript en TypeScript](/docs/javascript-typescript#actions-on-save) en
[Python](/docs/python#formatting-python).

## Vouwen en selectie

Waar een server draait, **komt het vouwen van code uit het eigen begrip
van de server van het bestand** in plaats van uit het scannen van accolades en inspringing: een importblok
vouwt als één gebied, javadoc en blokcommentaar vouwen, en expressies over meerdere regels
nesten correct. [Selectie uitbreiden en
verkleinen](/docs/editing#expand-and-shrink-selection) gebruikt dezelfde bron, dus het
houdt rekening met strings en commentaar in plaats van te gokken naar haakjes.

Beide vallen terug op het ingebouwde gedrag zodra LSP uit staat, het bestand op een
[externe host](/docs/remote) staat die geen opdrachten mag uitvoeren, of de server geen van beide biedt, dus een bestand is met een server nooit minder vouwbaar
dan zonder.
