---
title: Toetsenbordmacro's
description: "Neem een reeks bewerkingen op en speel die opnieuw af, geef macro's een naam en sla ze op, en koppel ze aan toetsen."
source: 93c381730e3f
---

Editora neemt **toetsenbordmacro's** op en speelt ze af, zoals Emacs. Een opname legt de
getrouwe, door elkaar lopende stroom vast van aangeroepen opdrachten en letterlijk getypte
tekst, en het afspelen herhaalt precies die reeks, zodat afgespeeld typen door dezelfde hulp
voor automatisch sluiten en automatisch inspringen gaat als live typen.

## Opnemen en afspelen

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Opname starten | `macro.startRecording` | `F3` |
| Opname stoppen | `macro.stopRecording` | `F4` |
| Opname starten of stoppen | `macro.toggleRecording` | (palet) |
| De opname annuleren | `macro.cancelRecording` | (palet) |
| De laatste macro afspelen | `macro.replayLast` | `C-x e` |
| N keer afspelen | `macro.replayLastN` | (palet) |

De andere sneltoetsenschema's koppelen standaard een kleinere set: **Ctrl+Shift+R** start of
stopt een opname in het CUA-sneltoetsenschema, en **Ctrl+Shift+Q** speelt de laatste macro af
in het Sublime Text-sneltoetsenschema. **Opname starten**, **Opname stoppen** en
**Laatste afspelen** staan direct in het menu **Tools**; **Opname annuleren**, **Laatste
N keer afspelen** en de opdrachten voor opgeslagen macro's staan in het submenu **Macro's**.
Elke macro-opdracht staat in het opdrachtpalet en kan een toets krijgen in
[Instellingen → Sneltoetsenschema's](/docs/keymaps).

Tijdens het opnemen toont de statusbalk **● REC**; klik erop om te stoppen. **Esc** (of
`C-g` in het Emacs-sneltoetsenschema) met de focus in het document annuleert de opname en
behoudt de vorige macro. Een opname zonder inhoud laat de vorige macro ook staan.

### Wat wordt opgenomen

- Opdrachten die je aanroept, met een toets, via een menu of via het palet.
- Tekst die je typt, ook typen bij meerdere cursors en tekst uit een invoermethode.
- Toetsen die iets doen in plaats van te typen: Enter, Tab, Shift+Tab, Backspace, de
  pijltjestoetsen, Escape. Ze worden afgespeeld via hetzelfde pad als de toets, dus een
  afgespeelde Tab vouwt een fragment uit of springt in, precies zoals live.
- **Prompts.** Tekst en toetsen die in de zoekbalk, een overlayprompt of een kiezer worden
  getypt, worden opgenomen en in die prompt afgespeeld. Een opname van `C-s`, `foo`,
  Enter, Esc wordt afgespeeld als een zoekopdracht naar *foo*. Esc in een prompt sluit de
  prompt en wordt opgenomen; het annuleert de opname niet.
- Een numeriek voorvoegsel: `C-u 5` gevolgd door een toets wordt opgenomen zoals getypt.

Muisklikken worden niet opgenomen, dus verplaats de cursor met het toetsenbord. Een opdracht
die een blokkerend dialoogvenster opent, kan niet worden gescript: wat je in het
dialoogvenster doet, wordt niet opgenomen, en bij het afspelen wacht die stap op jou. In
beide gevallen toont de statusbalk een hint terwijl je opneemt.

![Shelf.java terwijl een macro wordt opgenomen: een zojuist getypt commentaar aan het einde van een regel, Macro wordt opgenomen… links in de statusbalk en een rode REC-chip rechts](/screenshots/docs/macro-recording.png "Tijdens het opnemen toont de statusbalk REC; klik erop om te stoppen.")

### Afspelen

Eén keer afspelen is **één stap voor ongedaan maken**, en afspelen met een aantal ook: één
keer Ongedaan maken draait alles terug wat het deed. Geef een aantal op met **Macro: Laatste
N keer afspelen** of met een voorvoegselargument (`C-u 50 C-x e`); het aantal is begrensd
op 10.000.

Lang afspelen gebeurt in delen, zodat het venster blijft reageren. De statusbalk toont de
voortgang (*Macro wordt afgespeeld… 120 van 500*), en **Esc** stopt het. Wanneer stappen
niet konden worden uitgevoerd, zegt de statusbalk waarom: typen wordt overgeslagen in een
alleen-lezen buffer, en een stap waarvan de opdracht niet bestaat, wordt overgeslagen en
genoemd.

## Opslaan en hergebruiken

| Actie | Opdracht |
| --- | --- |
| De laatste macro een naam geven en opslaan | `macro.nameAndSave` |
| Een opgeslagen macro uitvoeren | `macro.runSaved` |
| Een opgeslagen macro verwijderen | `macro.deleteSaved` |

![De prompt Macro: Laatste een naam geven en opslaan boven de editor met de getypte naam mark-reviewed, de knoppen Annuleren en Opslaan, en Macro opgenomen (2 stappen) in de statusbalk](/screenshots/docs/macro-save.png "Laatste een naam geven en opslaan bewaart de opname onder een naam die je later kunt uitvoeren.")

Opgeslagen macro's blijven bewaard tussen sessies (in `macros.json` in je
[configuratiemap](/docs/configuration)). Elke opgeslagen macro wordt een eigen opdracht in
het palet, vermeld als **Macro: ‹naam›**, zodat je hem **aan een sneltoets kunt koppelen** in
[Instellingen → Sneltoetsenschema's](/docs/keymaps), zoals elke andere opdracht. Opslaan onder een
naam die al in gebruik is, vraagt eerst of de bestaande moet worden vervangen, en het
verwijderen van een opgeslagen macro vraagt eerst om bevestiging en verwijdert ook zijn
sneltoets.

**Instellingen → Macro's** toont je opgeslagen macro's; daar kun je een macro hernoemen,
zijn stappen bewerken, hem verwijderen of hem een sneltoets geven. Stappen worden per soort
bewerkt: een opdrachtstap met een opdrachtkiezer, een tekststap als tekst met meerdere
regels, en een toetsstap door op de toets te drukken. Elke toets kan een toetsstap zijn, ook
Tab, Enter en Esc: in dat veld wordt Esc opgenomen en sluit het Instellingen niet. Een stap
kan worden gemarkeerd als getypt in een prompt in plaats van in het document. **Omhoog** en
**Omlaag** verplaatsen de geselecteerde stap, en **Stap verwijderen** verwijdert hem.

Je wijzigingen worden toegepast wanneer je op **Opslaan** klikt, naar een andere macro
overschakelt of Instellingen sluit; **Terugzetten** gooit ze weg. Twee macro's kunnen niet
dezelfde naam hebben: de pagina zegt dat terwijl je typt, en de macro houdt zijn oude naam.
**Macro verwijderen** vraagt eerst om bevestiging, met Annuleren als standaardantwoord. In de
rij **Sneltoets** stelt **Opnemen** de sneltoets van de macro in en haalt **Verwijderen**
hem weg.

Een macro kan een andere opgeslagen macro als een van zijn stappen uitvoeren. Een macro die
zichzelf zou uitvoeren, rechtstreeks of via een andere, stopt met een melding.

`macros.json` is een bestand met een versie (versie 2). Elke macro wordt opgeslagen met een
id waarnaar zijn sneltoets verwijst, zodat een macro zijn sneltoets houdt als je hem
hernoemt. Een bestand dat door een eerdere versie van Editora is geschreven, wordt omgezet
wanneer het voor het eerst wordt gelezen, en bestaande sneltoetsen blijven behouden.

## Opmerkingen

De opnamehaken doen niets wanneer je niet opneemt, dus er zijn geen kosten in rust. Macro's
maken geen deel uit van [instellingensynchronisatie](/docs/settings-sync). Hun sneltoetsen
worden samen met je andere sneltoetsen gesynchroniseerd, maar op een computer die de macro
niet heeft, doet de sneltoets niets.
