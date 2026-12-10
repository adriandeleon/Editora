---
title: Lokale geschiedenis
description: "Elke keer opslaan bewaard op je eigen machine, met labels, diffs met de huidige tekst, het terugzetten van een versie of een verwijderd bestand, en de grenzen ervan."
source: 2168ead55f41
---

Onderdeel van [Projecten, vensters en bestanden](/docs/workspace).

**Lokale geschiedenis** maakt in de loop van de tijd momentopnamen van je lokale
bestanden, los van elk versiebeheer, zodat je ook buiten Git een vangnet hebt.
Een revisie wordt vastgelegd bij opslaan en bij automatisch opslaan. De eerste
keer opslaan in een sessie bewaart ook de tekst die het bestand daarvóór had,
vermeld als *Vóór eerste keer opslaan*, zodat de versie waarmee je begon ook in
de geschiedenis staat; een latere keer opslaan die merkt dat het bestand door
iets anders is gewijzigd, bewaart die versie als *Externe wijziging*. Opslaan
zonder wijziging voegt geen revisie toe, en automatisch opslaan dat minder dan
vijf minuten uit elkaar ligt, wordt samengevoegd tot één revisie, zodat een
reeks daarvan oudere revisies niet verdringt.
[Versleutelde bestanden](/docs/encrypted-files) krijgen geen revisies: hun tekst
blijft buiten de geschiedenis.

Editora bewaart ook de tekst van het bestand voordat iets anders die vervangt of
verwijdert, en elke rij zegt waarom:

| Rij | Wanneer |
| --- | --- |
| *Externe wijziging* | Voordat een tabblad opnieuw wordt geladen omdat het bestand op schijf is gewijzigd, en voordat **Naar bestand ontsleutelen** een bestaand bestand vervangt |
| *Vóór terugdraaien* | Voordat **Bestand: Bestand terugzetten** of **Heropenen met codering** niet-opgeslagen bewerkingen weggooit |
| *Vóór Vervangen in bestanden* | Voordat Vervangen in bestanden, of Maven **Versies bijwerken**, een bestand herschrijft dat niet geopend is |
| *Vóór linkupdate* | Voordat een [update van Markdown-links](/docs/markdown) een bestand herschrijft dat niet geopend is |
| *Vóór schrijven door agent* | Voordat de [AI-agent](/docs/ai) een bestand schrijft dat niet geopend is |
| *Vóór HTTP-respons* | Voordat een regel `>>!` van de [HTTP-client](/docs/http-client) een bestand vervangt |
| *Vóór herstel* | Voordat een herstel vanuit de mapweergave een bestand overschrijft |
| *Verwijderd* | Voordat Editora een bestand verwijdert: vanuit de projectboom, door een bewerking van een taalserver, of doordat Git niet-gevolgde bestanden verwerpt |
| *Vóór ‹bewerking› (niet ongedaan te maken)* | Vóór een bulkbewerking in een [bestand zonder ongedaan maken](/docs/undo-history#files-without-undo) |

Ook **Rollback** en **Verwerpen** van gevolgde bestanden in Git bewaren eerst de
huidige tekst, en worden geweigerd als die kopie niet kan worden gemaakt.
**Opslaan als beheerder** bewaart de versie die het vervangt, zoals gewoon
opslaan dat doet.

Een bewerking van een taalserver die mappen verwijdert, kopieert hoogstens 200
van hun bestanden. Als er meer zouden verdwijnen, zegt Editora hoeveel er zonder
kopie verdwijnen en vraagt het eerst of het door moet gaan.

De versies die bij opslaan worden vervangen, worden bewaard ongeacht hun
grootte. De kopieën die vóór een verwijdering of een herstel vanuit de
mapweergave worden gemaakt, bevatten tekstbestanden tot 5 MB: een binair
bestand, of een groter bestand, wordt zonder kopie verwijderd of vervangen. Een
stap die een kopie belooft (een verwijdering, een schrijfactie van de agent, het
verwerpen in Git) gaat zonder kopie door als Lokale geschiedenis uit staat.

Het toolvenster **Lokale geschiedenis** toont de revisies van het actieve
bestand, de nieuwste eerst, onder kopjes per dag. Elke rij toont het label als
er een is, de tijd, en de reden waarom de revisie is vastgelegd; de grootte en
de volledige datum staan in de tooltip. De nieuwste rij krijgt de markering
*Huidig* wanneer die gelijk is aan de tekst in de editor, en *Laatste* wanneer
de editor verder is gegaan (niet-opgeslagen bewerkingen, een ongedaanmaking, of
het terugzetten van een oudere rij). Als je naar een tabblad zonder bestand
gaat, zoals een diff of een terminal, gaat het venster opzij, en het komt terug
bij het volgende tabblad met een lokaal bestand.

| Actie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Lokale geschiedenis tonen of verbergen | `tool.fileHistory` | `M-g l` | CUA, Sublime Text, VS Code, IntelliJ: Alt+Shift+H (⌃⌘H op macOS) |
| De geschiedenis van het huidige bestand tonen (blijft open) | `history.showActiveFile` | (palet) | — |
| Label plaatsen | `history.putLabel` | (palet) | — |
| Recente wijzigingen | `history.recentChanges` | (palet) | — |
| Lokale geschiedenis in-/uitschakelen | `view.toggleLocalHistory` | (palet) | — |

![Het toolvenster Lokale geschiedenis naast een Java-bestand: de revisies van het bestand, de nieuwste eerst, onder kopjes per dag, elk met de tijd en de reden, en de geselecteerde als diff naast elkaar met de huidige tekst, met Terugzetten](/screenshots/features/local-file-history.png "Lokale geschiedenis: elke keer opslaan en automatisch opslaan van het bestand, elk op één diff afstand.")

**Git ▸ Lokale geschiedenis** bevat het toolvenster, **Label plaatsen…** en
**Recente wijzigingen…**, en *Lokale geschiedenis tonen* staat in het
rechtsklikmenu van een tabblad en in de projectboom. Lokale geschiedenis wordt
ingeschakeld in **Instellingen → Werkruimte → Lokale geschiedenis** (*Lokale
geschiedenis inschakelen*). De Git-log per bestand is een aparte opdracht,
[Git-geschiedenis tonen](/docs/git#git-log).

Selecteer een revisie voor een diff naast elkaar met het huidige bestand; de
diff volgt de bewerkingen die je in de editor maakt. **Witruimte negeren**
(`history.toggleIgnoreWhitespace`) vergelijkt regels zonder hun spaties en tabs, en
**Woorden markeren** (`history.toggleHighlightWords`) markeert de gewijzigde
woorden binnen gewijzigde regels. **Terugzetten** vervangt de tekst van het
bestand door die revisie, of gebruik de **toepassingspijltjes om afzonderlijke
fragmenten** terug te kopiëren. Hoe dan ook komt de wijziging in het geopende
tabblad terecht als een bewerking die ongedaan kan worden gemaakt, en er wordt
niets naar schijf geschreven totdat je opslaat; ongedaan maken brengt terug wat
het terugzetten verving. Terugzetten vraagt alleen eerst om bevestiging als het
tabblad niet-opgeslagen bewerkingen heeft.

| Toets | Resultaat |
| --- | --- |
| `Enter` | Naar de diff van de geselecteerde revisie gaan |
| `F2` | Het label van de revisie instellen of bewerken |
| `F5` | De lijst opnieuw laden (`history.refresh`) |
| Menutoets of `Shift+F10` | Het menu van de rij openen (*Deze versie terugzetten*, *Label instellen…*) |
| `Tab` | De diff verlaten voor het filter en de lijst |
| `Escape` | Een getypt filter wissen en daarna teruggaan naar de editor |

De items van het rijmenu zijn ook opdrachten, voor de geselecteerde rij:
`history.restoreSelected` en `history.labelSelected`.

Het weerspiegelt meer van de Local History van IntelliJ:

- **Benoemde momentopnamen** met *Label plaatsen* (`history.putLabel`), vet
  weergegeven in de lijst, ook als de inhoud niet is gewijzigd.
- Een **filter** over de lijst met revisies dat overeenkomt met de woorden die
  de rijen tonen (label, reden, tijd en dag), plus een kiezer **Recente
  wijzigingen** (`history.recentChanges`) met de nieuwste revisies van het
  project van het venster (in een venster zonder project: van elk bestand). Als
  je er een kiest, wordt die geopend; voor een verwijderd bestand opent de
  mapweergave met die revisie geselecteerd.
- Een **mapweergave**: klik met de rechtermuisknop op een map in de projectboom
  en kies *Lokale geschiedenis tonen* om elk bestand eronder met geschiedenis te
  tonen, met **verwijderde bestanden doorgestreept en gemarkeerd**, en een
  filter dat overeenkomt met de naam van een bestand of met het label, de reden
  of de tijd van een revisie. F2 (of het menu van de rij) stelt het label van
  een revisie in, en Delete op een bestandsrij verwijdert na een vraag de
  geschiedenis van dat bestand. Als je een revisie selecteert, zie je de diff
  ervan, en Enter of **Terugzetten** zet die terug, waarbij een verwijderd
  bestand opnieuw wordt aangemaakt; voor een bestand dat nog bestaat wordt
  gevraagd voordat het wordt overschreven, en een bestand dat in een willekeurig
  venster geopend is, wordt daar in zijn tabblad teruggezet. De weergave blijft
  open en houdt je plek vast terwijl je meerdere bestanden terugzet, en het menu
  van een bestandsrij heeft *Geschiedenis verwijderen…* voor dat ene bestand
  (`localHistory.purgeSelectedFile`). *Lokale geschiedenis: Terug naar het
  huidige bestand* (`history.backToFile`) verlaat de weergave. Als je in
  Editora een tekstbestand tot 5 MB verwijdert, wordt er eerst een momentopname
  van gemaakt, of je het nu had geopend of niet, zodat een per ongeluk
  verwijderd bestand te herstellen is.
- De geschiedenis **volgt het bestand**. Een bestand hernoemen of verplaatsen
  vanuit de projectboom behoudt de revisies, en een bestand dat met **Opslaan
  als** is gemaakt, begint met een kopie van de geschiedenis van het origineel,
  uit elk venster, zodra de eerste keer opslaan is vastgelegd (het origineel
  houdt zijn eigen geschiedenis). De kopie deelt de opgeslagen inhoud, dus ze
  voegt niets toe aan de grootte van het project.
- **Geschiedenis definitief verwijderen**: *Lokale geschiedenis: Geschiedenis
  van huidig bestand verwijderen…* (`localHistory.purgeFile`) en *Lokale
  geschiedenis: Geschiedenis van project verwijderen…*
  (`localHistory.purgeProject`) verwijderen momentopnamen voorgoed, uit de
  gegevens van elk venster, na een bevestiging die zegt hoeveel momentopnamen
  verdwijnen. Als een kopie via Opslaan als een deel van de momentopnamen van
  een bestand deelt, biedt de vraag aan om ook die gedeelde momentopnamen van de
  kopieën te verwijderen. Als de inhoud niet meteen van de schijf kan
  verdwijnen, zegt de statusbalk waarom: een andere draaiende Editora deelt de
  configuratie, een back-up van de index vermeldt die nog, of de index van de
  geschiedenis is nog niet betrouwbaar.

Terugzetten controleert de opgeslagen revisie en verifieert dat het bestand niet
is gewijzigd terwijl de revisie werd geladen. Als een van beide controles
mislukt, blijven het huidige bestand en de inhoud van de editor onaangeroerd, en
zegt de statusbalk welke controle is mislukt. Een herstel vanuit de mapweergave
dat een bestand op schijf overschrijft, slaat eerst een kopie op van wat het
vervangt (*Vóór herstel*).

De Lokale geschiedenis van een bestand is in elk venster dezelfde, welk
projectvenster haar ook heeft vastgelegd, en een geopend paneel volgt het
opslaan, de labels en de verwijderingen die in een ander venster worden gedaan.

Momentopnamen worden op inhoud ontdubbeld en gzip-gecomprimeerd opgeslagen in je
configuratiemap, en opgeschoond volgens instelbare limieten (**Instellingen →
Werkruimte → Lokale geschiedenis**, of de drie opdrachten):

| Limiet | Opdracht | Standaard |
| --- | --- | --- |
| Max. revisies per bestand | `history.setMaxPerFile` | 50 |
| Max. leeftijd in dagen; 0 betekent geen leeftijdslimiet | `history.setMaxAgeDays` | 30 |
| Max. grootte per project, in MB ongecomprimeerde tekst | `history.setMaxTotalMb` | 50 |

De groottelimiet geldt per project en telt inhoud die door meerdere revisies
wordt gedeeld één keer. Als een project erboven zit, verliest een bestand dat
boven zijn redelijke aandeel zit eerst zijn eigen oudere revisies, zodat één
groot bestand de geschiedenis van de andere bestanden niet verdringt, ook niet
als de grote bestanden alleen al boven de limiet zitten. De limiet is zacht: de
nieuwste revisie van een bestand, gelabelde revisies en kopieën die vóór een
verwijdering zijn gemaakt, worden nooit om de grootte verwijderd. Gelabelde
revisies en kopieën die vóór een verwijdering zijn gemaakt, tellen ook niet mee
voor het aantal revisies per bestand, en samen met de nieuwste revisie van een
bestand overleven ze de leeftijdslimiet: ze worden zes keer zo lang bewaard
(minstens 180 dagen). Een limiet verlagen vraagt eerst om bevestiging als dat
bestaande geschiedenis zou verwijderen, en zegt hoeveel momentopnamen van
hoeveel bestanden zouden verdwijnen. Het staat standaard aan, is alleen lokaal,
en staat uit in de Eenvoudige UI-modus.
