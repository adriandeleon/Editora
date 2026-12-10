---
title: Bladwijzers en notities
description: "Bladwijzers en persoonlijke notities bij code of projectmappen, met navigatie over bestanden heen."
source: 02f6fa88ab9d
---

Twee manieren om code te markeren. Beide gelden per project en worden buiten je
bestanden opgeslagen.

## Bladwijzers

Zet een bladwijzer op een regel aan of uit met `C-c m`, of via het rechtsklikmenu van de editor
(**Bladwijzer toevoegen** / **Bladwijzer verwijderen**, voor de regel waarop je klikte). Hij toont een
markering in de marge en kan een korte notitie dragen. De markering zelf dient alleen voor weergave.
Klikken in de marge zet geen bladwijzer aan of uit, omdat de breakpointstrook en de ▶ van Uitvoeren
smalle doelen in diezelfde marge zijn en een klik die net naast valt een
verdwaalde bladwijzer zou toevoegen in plaats van te raken waar je op mikte.

![Het toolvenster Bladwijzers naast Shelf.java: bladwijzers gegroepeerd onder het huidige project en daarna per bestand, elk met de tekst en het nummer van de regel; de marge van de editor markeert de regel met de bladwijzer](/screenshots/docs/bookmarks.png "Het toolvenster Bladwijzers groepeert bladwijzers per project en bestand.")

De menu's van de projectboom en de Kaart kunnen een bladwijzer op de eerste regel van een bestand zetten
zonder het eerst te openen, of een bladwijzer direct aan een map hangen. Beide tonen
een compacte bladwijzerindicator na de naam van het bestand of de map.

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Bladwijzer in-/uitschakelen | `bookmarks.toggle` | `C-c m` |
| Volgende / vorige in bestand | `bookmarks.next` / `previous` | `C-c ]` / `C-c [` |
| Springen (over bestanden heen) | `bookmarks.jump` | `M-g b` |
| Een geheugensteun instellen | `bookmarks.setMnemonic` | (palet) |

### Geheugensteunen

Een bladwijzer kan **één teken** dragen, en dat teken wordt een
sneltoets die er overal in het project naartoe springt. Stel er een in met
`bookmarks.setMnemonic` op de regel met de bladwijzer; een leeg antwoord wist hem. In een
[versmalde](/docs/editing#the-emacs-editing-model) buffer vraagt de opdracht
je eerst te verbreden.

Een geheugensteun is **uniek binnen een project**, dus `3` betekent één plek in het
project en niet één plek per bestand. Zo springt de toetscombinatie altijd naar één
locatie. Een geheugensteun toewijzen die al in gebruik is, verplaatst hem, zonder foutmelding.

Elk van de tien cijfers krijgt een eigen opdracht, `bookmarks.gotoMnemonic0` tot en met
`bookmarks.gotoMnemonic9`, zodat je elk aan één toetscombinatie kunt koppelen in
**Instellingen → Sneltoetsenschema's** en met één toetsaanslag zonder vraag kunt springen.
Letters werken ook als geheugensteun en zijn bereikbaar via de bladwijzerkiezer; alleen
de cijfers hebben een eigen koppelbare opdracht.

Het paneel toont de geheugensteun **vooraan in de rij**, omdat het het enige deel
van een bladwijzer is dat anders onzichtbaar is.

### Het venster Bladwijzers

Het toolvenster **Bladwijzers** (`M-2`) somt ze over bestanden heen op in een volgorde die je
zelf bepaalt: verplaats een bladwijzer of een hele bestandsgroep met Alt+Up/Down, een rechtsklik op
Verplaatsen, of slepen en neerzetten. Het groepeert per project en toont altijd de groep **Algemeen**
(zonder project) plus het **huidige project**, met een schakelaar **Alle projecten tonen**
(`bookmarks.toggleAllProjects`) om de bladwijzers van elk ander project
te tonen en ernaar te springen. De rijacties zijn ook opdrachten, en werken op de geselecteerde
rij: `bookmarks.moveSelectedUp` / `bookmarks.moveSelectedDown`,
`bookmarks.editSelectedNote`, `bookmarks.deleteSelected` en
`bookmarks.deleteAllInSelectedFile`. Bladwijzers volgen
hun inhoud bij bewerkingen, en worden opnieuw verankerd aan de opgeslagen regeltekst wanneer
een bestand buiten de editor verandert, zodat ze externe bewerkingen overleven. Ze staan in
`bookmarks.json`.

## Persoonlijke notities

Persoonlijke notities hangen een aantekening aan een **woord, regel, bereik of projectmap**,
opgeslagen *buiten* het bestand. Ze zijn bedoeld voor alleen-lezen, gegenereerde of
gedeelde code, en voor projectcontext die niet in een bronbestand thuishoort.
Notities staan **standaard aan**; schakel ze in of uit in **Instellingen → Werkruimte → Functies**
(*Persoonlijke notities inschakelen*).

![Het toolvenster Persoonlijke notities naast Shelf.java met een notitie op regel 48, Check the discount rounding before the release; de regel met de notitie is in de editor getint en in de marge gemarkeerd](/screenshots/docs/notes.png "Een persoonlijke notitie op een regel: getint in de editor, opgesomd in het toolvenster Persoonlijke notities.")

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Een notitie toevoegen | `notes.add` | `C-c n` |
| De notitie bij de cursor bewerken | `notes.editNote` | `C-c e` |
| De notitie oplossen / heropenen | `notes.toggleResolved` | (palet) |
| Volgende / vorige | `notes.next` / `previous` | (palet) |
| Springen (over bestanden heen) | `notes.jump` | `M-g n` |
| Zoeken in de volledige tekst | `notes.search` | (palet) |
| Notitie op de regel verwijderen | `notes.delete` | (palet) |
| Notities naar JSON exporteren | `notes.export` | (palet) |

Voeg er een toe via het rechtsklikmenu van de editor (*Persoonlijke notitie toevoegen* / *Notitie aan
selectie toevoegen*) of met `C-c n`. Een stuk tekst met een notitie krijgt een zachte markering en een amberkleurige beginmarkering
waarop je kunt **klikken om te bewerken**, en als je erboven beweegt, zie je de tekst van de notitie, weergegeven als
Markdown. De tekst van een notitie bewerk je in een dialoogvenster met meerdere regels (Ctrl/Cmd+Enter slaat op)
dat de cursortoetsen van je sneltoetsenschema volgt.

Je kunt ook een notitie op de eerste regel van een bestand zetten, of een notitie direct aan een map hangen,
vanuit het menu van de projectboom of de Kaart. Een indicator na de naam maakt paden met een notitie
zichtbaar tijdens het navigeren. Notities bij mappen verschijnen als tooltips in de projectboom;
een mapitem in het venster Persoonlijke notities activeren opent de projectverkenner met
die map geselecteerd.

Notities volgen hun anker bij bewerkingen en vinden zichzelf terug aan de hand van de omringende
tekst wanneer een bestand extern verandert; ze markeren zichzelf alleen als verweesd als het
anker verdwijnt. Het toolvenster **Persoonlijke notities** (`M-5`) groepeert ze per bestand
met een filter, en net als Bladwijzers groepeert het per project, Algemeen plus het huidige
project, met een schakelaar **Alle projecten tonen** (`notes.toggleAllProjects`). De rijacties
werken ook vanuit het palet op de geselecteerde notitie: `notes.editSelected`,
`notes.toggleSelectedResolved`, `notes.deleteSelected` en
`notes.deleteAllInSelectedFile`. Rijen voor bestanden en mappen gebruiken bijpassende
pictogrammen, zodat hun doel duidelijk blijft. Ze staan in `notes.json`. Een tweede
schakelaar, **Tekst met een persoonlijke notitie markeren** (**Instellingen → Editor → Weergave**, of
`view.toggleNoteIndicators`), verbergt alleen de markering en de beginmarkering,
terwijl notities aan blijven. De markering bedekt alleen de eigen tekst van de notitie op elke
rij van een afgebroken regel, en een notitie op een samengevouwen regel verschijnt zodra de vouw
wordt geopend.

Bronverwijzingen in het venster Persoonlijke notities gebruiken dezelfde compacte, ingetogen stijl voor regelnummers
als Structuur en Bladwijzers, zodat de tekst van de notitie visueel voorop blijft staan.
