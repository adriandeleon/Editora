---
title: Geschiedenis ongedaan maken
description: "Spring terug naar een recent bewerkingscheckpoint uit de huidige sessie, en krijg niet-opgeslagen bewerkingen terug na een crash."
source: 23a070508669
---

Editora houdt tijdens het bewerken een **tijdlijn van checkpoints** bij voor de huidige
sessie, één per typereeks. Die is fijnmaziger dan de
[Lokale geschiedenis](/docs/local-history), die op opslaan is gebaseerd, en geldt alleen voor
de sessie (ze wordt niet bewaard, en staat uit in de modus voor grote bestanden en voor
documenten van meer dan een miljoen tekens).

![Een Python-bestand met het paneel Geschiedenis ongedaan maken rechts, met een lijst van checkpoints met tijdstempel, elk met de regel die het raakte](/screenshots/features/undo-history.png "Het paneel Geschiedenis ongedaan maken: één checkpoint per typereeks.")

Er worden maximaal **50** checkpoints bewaard, binnen een geheugenbudget, welke grens het
eerst wordt bereikt: een gewoon bestand krijgt alle 50, een groot bestand houdt er minder.
Het budget wordt gedeeld door **alle geopende bestanden samen** (64 miljoen tekens), en de
oudste checkpoints verdwijnen eerst. Een tabblad sluiten geeft zijn checkpoints meteen vrij.

Gewoon ongedaan maken (**Bewerken: Ongedaan maken**, `C-/` in het Emacs-sneltoetsenschema,
`Ctrl+Z` in de andere, `Cmd+Z` op macOS) draait een woord of een regel tegelijk terug, niet
een hele typereeks. Een stap voor ongedaan maken eindigt na typen dat eindigt op een spatie
of een regeleinde, na verwijderen over een spatie heen, en na een pauze van 400
milliseconden. Plakken, een fragment of opmaken is een eigen stap.

Gewoon ongedaan maken is op dezelfde manier begrensd als de checkpoints: een document houdt
tot 300 stappen voor ongedaan maken, en de stappen van alle geopende documenten samen
bevatten niet meer dan 64 miljoen tekens tekst. Daarboven geeft het document dat het langst
geleden is bewerkt eerst zijn oudste stappen op, en elk document houdt minstens zijn laatste
stap. Een tabblad sluiten geeft zijn stappen voor ongedaan maken meteen vrij.

## De pop-up (aanbevolen)

`undoHistory.jump` (`M-g v` in het Emacs-sneltoetsenschema) opent de checkpoints van de actieve buffer als een
filterbare pop-up, elk met een voorbeeld van de cursorregel en het tijdstip van vastleggen.
Typ om te filteren en kies er dan een om naar die staat terug te springen. De sprong is één
herstelactie die ongedaan kan worden gemaakt, dus je kunt hem terugdraaien (`edit.undo`).

![De pop-up Geschiedenis ongedaan maken boven shelf.py: een filterveld en vijf checkpoints, nieuwste eerst, elk met de regel die het raakte en het tijdstip waarop het is vastgelegd](/screenshots/docs/undo-history-popup.png "De pop-up Geschiedenis ongedaan maken: kies een checkpoint om ernaar terug te gaan.")

## Het toolvenster

Het toolvenster **Geschiedenis ongedaan maken** (`M-g u`) toont dezelfde tijdlijn;
dubbelklik op een checkpoint of druk erop op Enter om terug te springen. Het rechtsklikmenu
van een checkpoint (of de Menu-toets, of Shift+F10) bevat **Deze staat herstellen**, wat ook
de opdracht **Geschiedenis ongedaan maken: Deze staat herstellen** is (`undoHistory.restoreSelected`). De knop op de zijbalk staat standaard uit
(de pop-up is het belangrijkste toegangspunt); schakel hem in via **Instellingen →
Toolvensters** of met `tool.undoHistory`.

## Bestanden zonder ongedaan maken

Een bestand van 200.000 regels of meer (of van 16 MB of meer), of een bestand met een regel van een miljoen tekens of meer, opent in de
[Weergavemodus](/docs/editing#read-only-and-view-mode) en, zodra je bewerken inschakelt, in de
[modus voor grote bestanden](/docs/troubleshooting#performance), die helemaal geen stappen
voor ongedaan maken bewaart. Typen kan daar niet ongedaan worden gemaakt. Een **bulkbewerking**
wordt anders behandeld, omdat ze tekst wijzigt waar je niet naar kijkt: Vervangen in
bestanden, een regeltransformatie, de uitvoer van een externe tool, een herschrijving door
AI, een bewerking door de AI-agent, de MCP-server of een plug-in, een bewerking van een
taalserver, en het toepassen van een wijziging uit een diff.

Vóór zo'n bewerking slaat Editora de huidige tekst van het bestand, niet-opgeslagen
wijzigingen inbegrepen, op in de [Lokale geschiedenis](/docs/local-history) als een
revisie met het label "Vóór ‹bewerking› (niet ongedaan te maken)", en de statusbalk zegt waar
de kopie staat. De bewerking wacht even tot de kopie op schijf staat. Als de kopie niet kan
worden gemaakt (Lokale geschiedenis staat uit, het bestand heeft geen naam, is extern of
versleuteld, of het schrijven mislukt of wordt niet op tijd voltooid), wordt de bewerking
**niet toegepast** en zegt de statusbalk waarom.

## Crashherstel

Stappen voor ongedaan maken en checkpoints staan in het geheugen. Om niet-opgeslagen tekst
tegen een crash te beschermen, houdt Editora ook een **herstelkopie** op schijf bij van elk
tabblad met niet-opgeslagen wijzigingen, naamloze buffers inbegrepen, in elk venster. De
kopieën staan in de map `recovery/` van de [configuratiemap](/docs/configuration).

Een kopie wordt binnen een seconde of twee na een pauze in het typen geschreven, en minstens
elke tien seconden zolang je blijft typen; van zeer grote documenten wordt minder vaak een
kopie gemaakt. Ze wordt verwijderd wanneer je het bestand opslaat, het terugzet, het
terugbewerkt naar de opgeslagen tekst, of het tabblad sluit. Bij normaal afsluiten blijft er
geen achter.
[Versleutelde bestanden](/docs/encrypted-files) krijgen geen herstelkopie, zodat hun tekst
nooit onversleuteld op schijf komt.

### Na een abnormale afsluiting

Als Editora niet normaal is afgesloten (een crash, een kill, een afmelding, een
stroomstoring), opent de volgende start **Niet-opgeslagen bewerkingen herstellen**. Dat toont
elke bewaarde buffer met zijn naam, locatie en het tijdstip waarop de kopie is gemaakt, en
markeert de buffers die aandacht nodig hebben:

- het bestand is **op schijf gewijzigd** sinds de bewerkingen zijn gemaakt,
- het bestand **bestaat niet meer**, of
- het bestand is **extern**.

| Knop | Effect |
| --- | --- |
| **Alles herstellen** (Enter), **Selectie herstellen** | De bewaarde tekst openen als niet-opgeslagen tabbladen |
| **Selectie weggooien…**, **Alles weggooien…** | De kopieën verwijderen, na een bevestiging |
| **Later beslissen** (Escape) | Niets wijzigen; de lijst wordt bij de volgende start opnieuw aangeboden |

**Herstellen schrijft nooit naar je bestanden.** De tekst opent in een tabblad dat als
niet-opgeslagen is gemarkeerd, met de codering en regeleinden van het bestand, en er komt
niets op schijf totdat je opslaat. Een hersteld bestand dat intussen op schijf is gewijzigd,
wordt behandeld zoals elk ander bestand dat onder niet-opgeslagen bewerkingen is gewijzigd:
Editora meldt het en vraagt het je voordat opslaan het overschrijft. Als het bestand al
geopend is met eigen niet-opgeslagen wijzigingen, of een extern bestand is waarvan de
verbinding niet open is, opent de herstelde tekst in plaats daarvan in een aparte naamloze
buffer.

`file.recoverUnsavedEdits` (**Bestand: Niet-opgeslagen bewerkingen herstellen…**) opent de
lijst op elk moment opnieuw.

### Grenzen en de instelling

- Een buffer van meer dan **16 miljoen tekens** krijgt geen herstelkopie. De statusbalk
  zegt dat één keer; sla het bestand op om je wijzigingen te bewaren.
- Tabbladen die geen teksteditor zijn (afbeeldings-, hex-, PDF-, diff- en samenvoegweergaven),
  een gevolgde log en een bestand dat maar gedeeltelijk is geladen, vallen er niet onder.
- Een herstelkopie is platte tekst in je configuratiemap, alleen leesbaar voor je eigen
  gebruikersaccount waar het platform dat ondersteunt.

De instelling is **Een herstelkopie van niet-opgeslagen bewerkingen bewaren** in
**Instellingen → Werkruimte**, standaard aan; `view.toggleCrashRecovery` (**Beeld:
Crashherstel in-/uitschakelen**) schakelt haar ook om. Uitschakelen verwijdert de huidige
kopieën. Kopieën die een eerdere sessie heeft achtergelaten, worden nog steeds aangeboden.

Andere dingen die Editora na een onderbreking aanbiedt terug te zetten (een opslagactie die
niet is voltooid, een refactoring die is afgebroken), staan in
[Probleemoplossing](/docs/troubleshooting#after-a-crash-or-an-interrupted-save).

## Laatste verwijdering ongedaan maken

Editora vraagt overal op dezelfde manier om bevestiging voordat er iets verloren gaat. De
vraag noemt wat er verdwijnt, de bevestigingsknop draagt de eigen naam van de actie
(Verwijderen, Verwerpen, Vervangen, Overschrijven, Terugzetten) in het rood, en **Annuleren**
is de standaardknop: Enter behoudt wat je hebt, en alleen een klik op de rode knop verwijdert
het. Waar de vraag naast de rode actie een veilige actie aanbiedt, zoals Opslaan naast
Verwerpen, is in plaats daarvan de veilige actie de standaard. Elk dialoogvenster toont
Annuleren links van zijn acties, op Windows, macOS en Linux.

Sommige dingen worden met één toets en zonder vraag verwijderd, omdat een vraag telkens
vermoeiend zou zijn: een watch; een breakpoint met een voorwaarde, een logbericht of een
aantal treffers; een breakpointgroep of -filter; een methodebreakpoint of veldwatchpoint met
een voorwaarde; een exceptionbreakpoint; een waarde die aan een regel is vastgezet; een
bladwijzer met een geheugensteun; een sneltoets die je hebt verwijderd of teruggezet; een
woord uit je persoonlijke woordenboek; een instelling die naar haar standaardwaarde is
teruggezet; en de waarde van een project die van een instelling is gehaald. De statusbalk
zegt het wanneer een van deze verdwijnt, en **Bewerken: Laatste verwijdering ongedaan maken**
(`edit.undoRemoval`, in het menu **Bewerken**) zet de laatste terug zoals hij was: op zijn
plaats in zijn lijst, met zijn voorwaarde, zijn gepauzeerde staat of zijn geheugensteun. De
opdracht heeft geen toets totdat je er een toewijst.

- Ze bewaart de twintig nieuwste verwijderingen van een venster, totdat het venster sluit.
- Wanneer iets niet meer terug kan naar waar het was (het bestand is gesloten, de regel
  luidt nu anders, de toets voert nu een andere opdracht uit, er staat een nieuw breakpoint
  op de regel), zegt ze dat en verandert ze niets.
- Een gewoon breakpoint of een gewone bladwijzer wordt niet bijgehouden: de toets die hem
  verwijderde, zet hem opnieuw.
- Een verwijdering in Instellingen wordt gemeld in de statusbalk van het editorvenster en
  vanuit het editorvenster ongedaan gemaakt.

## Gerelateerd

Dit vult **ongedaan maken per woord of regel** aan, waarbij één keer ongedaan maken een woord
of regel weghaalt in plaats van een hele aaneengesloten typereeks. Voor herstel op langere
termijn, over sessies heen, zie [Lokale geschiedenis](/docs/local-history), die
opslagacties vastlegt; [crashherstel](#crash-recovery) is de enige van de drie die tekst dekt
die je nog niet hebt opgeslagen.
