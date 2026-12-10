---
title: Sneltoetsenschema's en sneltoetsen
description: "Wissel tussen vijf ingebouwde sneltoetsenschema's en wijs elke opdracht opnieuw toe."
source: 9460edf453f0
---

Editora is gemaakt voor het toetsenbord, en elke actie is een opdracht, dus de toetsenbordlaag
kun je helemaal naar je hand zetten.

## De vijf sneltoetsenschema's

Editora levert vijf complete sneltoetsenschema's, te kiezen in **Instellingen → Sneltoetsenschema's** of met
`keymap.select`:

- **Emacs** (standaard)
- **CUA**
- **Sublime Text**
- **VS Code**
- **IntelliJ IDEA**

Geen van alle is modaal: het zijn verschillende koppelingen van toetscombinatie naar opdracht
over dezelfde opdracht-id's, dus wisselen verandert de sneltoetsen zonder dat er een
functie onbereikbaar wordt. Wil je de modale bewerking van Vim, zet dan
[Vim-modus](/docs/vim) aan bovenop een van deze. Wisselen gebeurt **direct, zonder herstart**, en elke
sneltoetshint wordt meteen bijgewerkt: de menubalk, contextmenu's en vervolgkeuzelijsten, tooltips van de werkbalk
en van knoppen, het opdrachtpalet, tooltips van toolvensters en de sneltoetsen
op de Welkomstpagina. Hints worden geschreven in de notatie van het
actieve sneltoetsenschema en platform: `Ctrl+Shift+P`, `⇧⌘P`, of Emacs-notatie in het
Emacs-sneltoetsenschema.

Ongedaan maken en commentaar in-/uitschakelen hebben ook toetscombinaties die te typen zijn op toetsenborden waar
`/` een toets met Shift is: `C-x u`, `C-_` en Ctrl+Shift+7 maken ongedaan in het Emacs-sneltoetsenschema,
en Ctrl+Shift+7 of de schuine streep op het numerieke toetsenblok zetten commentaar aan of uit in de andere sneltoetsenschema's.

Op macOS gebruiken de sneltoetsenschema's behalve Emacs meestal ⌘ waar de
[sneltoetsennaslag](/keybindings) Ctrl toont. Een paar toetscombinaties verschillen meer dan
alleen de modifier, waar macOS de voor de hand liggende zelf gebruikt: Vervangen is bijvoorbeeld ⌥⌘F in plaats van
Ctrl+H in de sneltoetsenschema's CUA, Sublime Text en VS Code. Het opdrachtpalet
toont altijd de toetscombinatie die op jouw machine geldt. Emacs gebruikt Control
op elk platform.

Emacs-notatie leest `C-` als Ctrl, `M-` als Alt (Option op macOS) en `S-` als
Shift, en een spatie scheidt de stappen van een reeks: `C-x C-s` is Ctrl+X, dan
Ctrl+S.

## Toetsen die op een prefix kunnen volgen

Druk op de eerste toets van een reeks, zoals `C-x` in het Emacs-sneltoetsenschema of
`Ctrl+K` in dat van VS Code, en wacht even: een kaart onderaan het
venster toont elke toets die kan volgen, met de opdracht die hij uitvoert. Bij een toets die
verder leidt, zoals `C-x v`, staat hoeveel opdrachten erachter liggen, en
als je erop drukt, worden die toetsen op hun beurt getoond. De lijst volgt het geldende sneltoetsenschema en
je eigen toewijzingen, loopt over in kolommen als hij lang is, en verdwijnt zodra
de reeks wordt uitgevoerd of geannuleerd.

De kaart neemt nooit het toetsenbord over: de volgende toets doet wat hij ook
zonder de kaart zou doen. Een reeks die je snel typt, zoals `C-x C-s`, is klaar voordat de
kaart verschijnt, dus die komt dan nooit in beeld.

![Shelf.java na C-x in het Emacs-sneltoetsenschema: een kaart onderaan het venster toont in vier kolommen elke toets die kan volgen met zijn opdracht, zoals C-s Opslaan, C-f Bestand zoeken…, o Ander (editor / toolvenster), en v +11 opdrachten voor een toets die verder leidt](/screenshots/docs/keymap-prefix-card.png "De kaart na C-x: elke volgende toets en de opdracht die hij uitvoert.")

## Menu's en knoppen via het toetsenbord

**Beeld: Menubalk focussen** (`view.focusMenuBar`) opent het eerste menu, en met de
pijltoetsen loop je vanaf daar door de menubalk. Het zit op F10 in de sneltoetsenschema's Emacs en IntelliJ
IDEA en op Ctrl+Shift+F10 in de sneltoetsenschema's CUA, VS Code en Sublime Text,
waar F10 een stap in de debugger zet. Op macOS is de menubalk die van het systeem, dus de
opdracht zegt in plaats daarvan dat je de eigen sneltoets van het systeem moet gebruiken.

De **Menutoets** of **Shift+F10** (ook op macOS) opent het contextmenu van de geselecteerde rij
in elke lijst, boom en tabel, bij die rij. Een rij van een
contextmenu of een vervolgkeuzelijst toont de toets van de opdracht die hij uitvoert, zoals de
menubalk dat doet, en een rij die iets verwijdert, weggooit, terugdraait of terugzet, wordt
in het rood weergegeven.

Elke rij van een contextmenu en elke knop van een paneel is ook een opdracht,
dus het palet bereikt die en je kunt er een toets aan geven onder
[Opdrachten opnieuw toewijzen](#rebinding-commands). Zo'n opdracht werkt op waar het
toetsenbord zich bevindt: de geselecteerde rij, de kaart of het actieve tabblad. Is daar niets,
of staat het op een rij waarvan het menu de opdracht niet zou bieden, dan meldt de statusbalk dat en
gebeurt er niets. De tooltip van een knop toont de toets van zijn opdracht. Voor de lijsten
van de pagina's in Instellingen en de andere vensters doen de **Lijst**-opdrachten wat het
menu van een rij doet: *Lijst: Openen*, *Lijst: Kopiëren*, *Lijst: Naam wijzigen…*, *Lijst: Aan- of
uitzetten*, *Lijst: Verwijderen*, *Lijst: Omhoog verplaatsen* en *Lijst: Omlaag verplaatsen*.

Tab gaat door de inhoud van een venster en slaat de werkbalk, de
toolvensterstroken, de kopknoppen van een toolvenster en de paneelknoppen die
ook door een opdracht worden uitgevoerd over; die bereik je via hun opdrachten, het palet of de menu's.

## Toetsen in tekstvelden

De bewerkingstoetsen van je sneltoetsenschema werken ook in de tekstvelden van Editora: de bestandszoeker
en elke kiezer en prompt, de zoekbalken van de editor, de consoles, de
terminal en de kaarten van de Projectkaart, en de velden van dialoogvensters. In het Emacs-sneltoetsenschema
zijn dat `C-a` en `C-e`, `C-k` en `C-y`, en `M-DEL`, dat het
woord vóór de cursor verwijdert (in een pad één map tegelijk); in de andere sneltoetsenschema's
Ctrl+V, Ctrl+X, Ctrl+C en Ctrl+Z (⌘ op macOS). Een veld houdt nog steeds zijn eigen
Enter, Tab en Esc.

## Debuggertoetsen

Elk sneltoetsenschema wijst toetsen toe aan de opdrachten van de debugger. Die van het Emacs-sneltoetsenschema staan onder
[Debugging](/docs/debugging); daarnaast herstart `C-c C-d` gevolgd door
`r`, toont `v` de waarde bij de cursor, evalueert `x`, voegt `w` een
watch toe, toont `l` de breakpoints, dempt `m` ze, schakelt `t` het breakpoint
op de cursorregel in of uit, zet `1` een tijdelijk breakpoint aan of uit, doet `s` slim
instappen, herstart `f` het stackframe en past `h` codewijzigingen toe. Met Shift
voert `C-c C-d S-u` uit tot de cursor voorbij elk breakpoint, koppelt `C-c C-d S-a`
opnieuw aan het laatste adres, en in Java zet `C-c C-d S-m` een methode-breakpoint
aan of uit, `C-c C-d S-w` een veld-watchpoint en `C-c C-d S-l` een
[lambdabreakpoint](/docs/debugging-breakpoints#lambda-breakpoints). De andere sneltoetsenschema's hebben
geen toetsen voor methode-breakpoints en veld-watchpoints.

De sneltoetsenschema's CUA en Sublime Text gebruiken de functietoetsen van VS Code:

| Toets | Actie |
| --- | --- |
| F5 | Starten of hervatten |
| Shift+F5 | Stoppen |
| Ctrl+Shift+F5 | Herstarten |
| F6 | Pauzeren (alleen CUA: in Sublime Text is F6 de spellingcontrole) |
| F9 | Breakpoint in-/uitschakelen |
| Shift+F9 | Lambdabreakpoint in-/uitschakelen (Java) |
| F10 | Stap over |
| F11 | Stap in terwijl het programma gepauzeerd is, anders Volledig scherm |
| Shift+F11 | Stap uit |
| Ctrl+Shift+Y | Het venster Debuggen openen (⌘⇧Y op macOS) |

Omdat F11 alleen instapt terwijl een programma gepauzeerd is, heeft Volledig scherm in deze twee sneltoetsenschema's
ook Ctrl+Alt+F (Ctrl+⌘F op macOS). Het VS Code-sneltoetsenschema heeft dezelfde
debuggertoetsen, met F11 altijd Stap in en Ctrl+Shift+D (⌘⇧D) voor het venster
Debuggen. Het heeft geen toets voor Volledig scherm; gebruik **Venster ▸ Volledig scherm in-/uitschakelen** of het
palet.

Het IntelliJ IDEA-sneltoetsenschema voegt aan zijn gebruikelijke debuggertoetsen Ctrl+F5 Herstarten, Alt+F8 Expressie evalueren, Ctrl+Alt+F8
Waarde bij cursor tonen, Ctrl+Shift+F8 Breakpoints, Ctrl+Alt+Shift+F8 Tijdelijk breakpoint
in-/uitschakelen (⌥⇧⌘F8 op macOS), Ctrl+Alt+F9 Uitvoeren tot cursor forceren (⌥⌘F9
op macOS), Shift+F7 Slim instappen en Ctrl+F9 Codewijzigingen toepassen
toe.

Sommige debuggertoetsen zijn in elk sneltoetsenschema hetzelfde. Terwijl het programma gepauzeerd is,
vult Ctrl+Space een expressie aan in het evalueerveld, het venster Evalueren,
een watch-prompt en de voorwaarde en het logbericht van een breakpoint, en als je `.` typt,
opent dezelfde lijst. In de evalueervelden begint Shift+Enter een fragment van
meerdere regels, dat Ctrl+Enter evalueert; de eigen bewerkingstoetsen van je sneltoetsenschema werken
daar ook. Alt+klik op een expressie in de editor evalueert die
([Snel evalueren](/docs/debugging-values#quick-evaluate)).
In de waardepopup van Waarde bij cursor tonen bewegen en openklappen de pijltoetsen,
klapt Enter een rij open of laadt de volgende pagina, voegt Shift+Enter de rij toe aan
Watches, kopieert Ctrl+C (⌘C op macOS) de waarde en sluit Esc de popup. Zie
[Waarden inspecteren](/docs/debugging-values#inspecting-values).

## Java-toetscombinaties

Het **IntelliJ IDEA**-sneltoetsenschema gebruikt de toetscombinaties van IntelliJ voor de Java-tools:

| Toetscombinatie | Opdracht |
| --- | --- |
| Alt+Enter | Snelle oplossingen |
| Shift+F6 | Hernoemen |
| F2 / Shift+F2 | Volgend / vorig probleem |
| Ctrl+F1 | Probleem bij cursor tonen |
| Alt+Insert | Genereren (Nieuw in de projectboom) |
| Ctrl+O / Ctrl+I | Methoden overschrijven / implementeren |
| Ctrl+Alt+L / Ctrl+Alt+O | Opmaken / imports organiseren |
| Ctrl+N, Ctrl+Alt+Shift+N | Ga naar symbool in werkruimte |
| Ctrl+Alt+B / Ctrl+Shift+B | Ga naar implementatie / typedefinitie |
| Ctrl+H / Ctrl+Alt+H | Type- / aanroephiërarchie |
| Ctrl+P | Parameterinfo |
| Ctrl+Shift+I | Definitie bekijken |
| Ctrl+Shift+T | Verwant bestand (test ⇄ klasse) |
| Ctrl+Alt+V / C / F / M / P / N | Variabele / constante / veld / methode extraheren, parameter introduceren, inline maken |
| F6 / Ctrl+F6 | Verplaatsen / signatuur wijzigen |
| Ctrl+Alt+Shift+T | Refactor This |
| Ctrl+Alt+T | Omringen met |
| Ctrl+J | Fragment invoegen |
| Ctrl+Shift+Enter | Statement voltooien |
| Ctrl+Shift+Space | Slim aanvullen op type |
| Ctrl+Alt+Left / Right | Terug / vooruit |
| Ctrl+Shift+F10 | Context bij cursor uitvoeren: de test bij de cursor (de klasse boven haar declaratie), anders de `main` van de klasse, anders het bestand |
| Ctrl+U | Ga naar supermethode |
| Ctrl+Alt+Shift+C | Volledig gekwalificeerde naam kopiëren (Copy Reference van IntelliJ) |
| Ctrl+Alt+F7 | Gebruik zoeken |
| Ctrl+Shift+= / Ctrl+Shift+- (ook op het numerieke toetsenblok) | Alle vouwgebieden openklappen / samenvouwen |

In dat sneltoetsenschema is F2 dus niet Hernoemen (dat is Shift+F6), en is Alt+Insert alleen Nieuw in de
projectboom; Nieuw bestand is elders Ctrl+Alt+Insert. Op macOS volgt het sneltoetsenschema
dat van IntelliJ: ⌘N is Genereren in de editor en Nieuw in de projectboom, Nieuw bestand
is ⌃⌘N, ⌃I is Methoden overschrijven/implementeren, ⌘J is Fragment invoegen, ⌃⇧R voert de
context bij de cursor uit, ⌘U gaat naar de supermethode, ⌘⇧= / ⌘⇧- klappen alle vouwgebieden open en dicht, en ⌘[ / ⌘] gaan terug
en vooruit. Tekstzoom houdt Ctrl+= / Ctrl+- (⌘= / ⌘-). Het opdrachtpalet
vindt opdrachten ook onder de namen die IntelliJ en VS Code ervoor gebruiken: **Optimize Imports**,
**Show Context Actions**, **Reformat Code**, **Find Usages**, **Go to Test**,
**Copy Reference**, **Show Call Hierarchy**, **Find Action**, **Super Method** en andere; volledig
getypt komt zo'n naam bovenaan. Menu's in dit sneltoetsenschema tonen Alt+Enter voor Codeacties. Het
**VS Code**-sneltoetsenschema wijst Ctrl+F12 toe aan Ga naar implementatie, Alt+F12 aan Definitie bekijken,
Ctrl+T aan Ga naar symbool in werkruimte, Shift+Alt+F aan Document opmaken, Shift+Alt+O aan
Imports organiseren en Ctrl+Shift+Space aan Signatuurhulp (⌘F12, ⌥F12, ⌘T, ⇧⌥F, ⇧⌥O
en ⇧⌘Space op macOS). Het **CUA**-sneltoetsenschema heeft dezelfde taalservertoetsen
als VS Code: F2 Hernoemen, F12 Ga naar definitie, Shift+F12 Verwijzingen zoeken, Ctrl+.
Codeacties (⌘. op macOS) en Shift+Alt+F Document opmaken. Ctrl+Space opent
de aanvullijst in elk sneltoetsenschema behalve Emacs, waar het de markering zet en
`C-M-i` of `M-/` aanvult. **Sublime Text**
voegt Ctrl+Shift+R Ga naar symbool in werkruimte (⌘⇧R) en Shift+Alt+F Document
opmaken toe. Het standaard **Emacs**-sneltoetsenschema verzamelt de taalserveropdrachten
onder een prefix `C-c l` (`C-c l a` codeacties, `C-c l g` genereren,
`C-c l t` refactor this, `C-c l r` hernoemen, `C-c l f` opmaken, `C-c l o` imports
organiseren, `C-c l e` probleem bij cursor, `C-c l u` laatste refactoring ongedaan maken, en
andere), `M-g s` voor Ga naar symbool in werkruimte, met `M-g M-n` / `M-g M-p` voor het volgende en vorige probleem en `M-,` /
`C-M-,` voor terug en vooruit. Elk sneltoetsenschema wijst Terug en Vooruit toe. De
pagina [Sneltoetsen](/keybindings) toont ze allemaal.

## Opdrachten opnieuw toewijzen

De pagina **Instellingen → Sneltoetsenschema's** toont elke opdracht met haar huidige toetscombinatie.
**Help → Sneltoetsen** (`help.keyboardShortcuts`, *Sneltoetsen*
in het palet) opent die vanaf elke plek. Klik op een rij, of ga ernaartoe met de
pijltoetsen en druk op Enter, om de knoppen te tonen:

- **Opnemen** legt een nieuwe toetscombinatie vast. Reeksen van meerdere toetsen zoals `C-x C-s` werken.
  Het veld toont de toetscombinatie in de notatie van het actieve sneltoetsenschema (`Ctrl+Shift+K`,
  `⇧⌘K`, of `C-S-k` in het Emacs-sneltoetsenschema), en dat geldt ook voor de vraag over een
  conflicterende toetscombinatie en het bericht in de statusbalk. Enter slaat op en Esc annuleert.
- **Terugzetten** herstelt de standaardtoetscombinatie van die opdracht. Heeft een andere opdracht
  die toetscombinatie overgenomen, dan vraagt Editora het eerst, omdat de andere opdracht hem kwijtraakt.
- **Verwijderen** haalt de toewijzing van de opdracht weg. Delete of Backspace op een rij doet hetzelfde.
  Een toewijzing die je hebt verwijderd of teruggezet, komt terug met
  [Bewerken: Laatste verwijdering ongedaan maken](/docs/undo-history#undo-last-removal).
- **Alle sneltoetsen terugzetten** wist elke aanpassing van het sneltoetsenschema dat in gebruik is. Aanpassingen
  die onder een ander sneltoetsenschema zijn gemaakt, blijven bij dat sneltoetsenschema.

Een toetscombinatie kan niet beginnen met een toets die een teken typt, zoals een letter, een
cijfer, een leesteken of Space zonder andere modifier dan Shift. Toegewezen zou die toets
de opdracht overal uitvoeren waar je typt, dus Editora weigert hem en vraagt je
Ctrl, Alt of een andere modifier toe te voegen. Botst een nieuwe toetscombinatie met bestaande
toewijzingen, dan toont Editora die en vraagt het eerst of je hem wilt toewijzen.

![Instellingen op de pagina Sneltoetsenschema's: de keuzelijst Sneltoetsenschema op Emacs, en daaronder een filterbare lijst van elke opdracht met haar toetscombinatie of Geen sneltoets](/screenshots/docs/settings-keymaps.png "Instellingen → Sneltoetsenschema's: kies een sneltoetsenschema en wijs daarna elke opdracht in de lijst eronder opnieuw toe.")

Het veld **Opdrachten filteren…** zoekt op elk woord dat je typt, in willekeurige volgorde, dus
`save file` vindt **Bestand: Opslaan**. Je kunt ook een toetscombinatie in elke notatie typen:
`Ctrl+S`, `C-s`, `⇧⌘S` of een reeks zoals `Ctrl+K Ctrl+W` toont de opdrachten op
die toetscombinatie, geschreven zoals het actieve sneltoetsenschema die schrijft.

Wijzigingen gelden direct in alle vensters. Je aanpassingen worden opgeslagen in
`settings.json` (de naam `keymap` plus items per opdracht) en liggen bovenop het
actieve sneltoetsenschema, dus je bewaart alleen wat je wijzigt. Aanpassingen worden **per
sneltoetsenschema** bewaard: wisselen van sneltoetsenschema haalt geen ongerelateerde toetsen weg, en terugwisselen
herstelt de toewijzingen die je daar hebt gemaakt. Sneltoetsen van opdrachten die geen enkel sneltoetsenschema
standaard toewijst (opgeslagen macro's, externe tools en uitvoerconfiguraties) gaan in plaats daarvan
mee naar het nieuwe sneltoetsenschema. Gebruikt het nieuwe sneltoetsenschema die toetscombinatie al, of zou de
toetscombinatie botsen met een van zijn toetscombinaties, dan blijft de sneltoets bij het sneltoetsenschema waarin hij
is gemaakt, en komt hij terug als je terugwisselt.

Je aanpassingen zijn **één set voor elk besturingssysteem**. In een sneltoetsenschema met een
macOS-variant (CUA, VS Code, IntelliJ IDEA en Sublime Text) wordt een toetscombinatie die je
met Ctrl opneemt op een Mac met ⌘ gebruikt, en een toetscombinatie die op een Mac met ⌘ is opgenomen, wordt
op Windows en Linux met Ctrl gebruikt. De toetscombinaties van het Emacs-sneltoetsenschema zijn overal
hetzelfde. Een toetscombinatie die alleen een Mac kan typen (de Control-toets in een sneltoetsenschema dat
⌘ zet waar de andere Ctrl hebben, of ⌘ in het Emacs-sneltoetsenschema) blijft van de Mac,
en Windows en Linux houden de toetscombinatie die ze voor die opdracht hadden.
[Instellingensynchronisatie](/docs/settings-sync#shortcuts) kan je aanpassingen, voor
elk sneltoetsenschema, naar je andere computers meenemen; welk sneltoetsenschema elke computer gebruikt, blijft
zijn eigen keuze.

## De naslagpagina's

- De pagina [Opdrachten](/commands) toont elke opdracht gegroepeerd per onderwerp, met haar
  beschrijving en standaardtoetscombinatie per sneltoetsenschema.
- De pagina [Sneltoetsen](/keybindings) toont de toewijzingen van elk sneltoetsenschema gegroepeerd per
  onderwerp, met een tabblad per sneltoetsenschema.

## Vim-modus

[Vim-modus](/docs/vim) (alfa) is geen zesde sneltoetsenschema maar een laag bovenop het
sneltoetsenschema dat je kiest: Vim neemt de toetsen die het nodig heeft, en de toetscombinaties van het sneltoetsenschema doen al het andere.
**Instellingen → Sneltoetsenschema's → Vim** zet het aan en bepaalt welke Control-toetsen naar Vim
gaan en welke naar het sneltoetsenschema.
