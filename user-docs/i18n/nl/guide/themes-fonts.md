---
title: Thema's en lettertypen
description: "Kleurthema's voor de editor, meegeleverde lettertypen met vaste breedte en tekstzoom."
source: 3556a63ceb37
---

De weergave-instellingen staan in **Instellingen → Weergave**, met een live
voorbeeld dat meekleurt terwijl je dingen wijzigt.

## Thema's

**Editora Light** en **Editora Dark** zijn het eigen paar van de app, ontleend aan het
palet van het pictogram: een accent in teal, een inktblauwe ondergrond, en een lavendelblauw dat
gereserveerd is voor sneltoetsen. Een verse installatie begint ermee.

In totaal worden dertig thema's meegeleverd:

- **Editora** (licht en donker), de standaard
- **High Contrast Light** en **High Contrast Dark**, met zwarte of witte
  ondergronden en tekst, accenten en syntaxiskleuren met een contrast van 7:1 of beter
- **Primer** (in de stijl van GitHub), **Nord** en **Cupertino**, elk in licht en donker
- **Dracula**
- Een communityset van negentien thema's in twaalf families: Army, Autumn, Blacky,
  Blue, Browny, Fall, Navy, News, Spring, Summer, Winter en Yacht (zeven
  daarvan in licht en donker)

**Systeem**, als eerste in de kiezer voor het app-thema, is geen eigen thema: het is
Editora Light zolang je systeem op licht staat en Editora Dark zolang het
op donker staat, en het wisselt zodra het systeem wisselt, zonder herstart.

Zolang de modus voor hoog contrast van Windows aan staat, schakelt Editora zelf over op High Contrast
Light of High Contrast Dark, afhankelijk van welke bij het Windows-schema past,
en gaat het terug naar je thema als die modus eindigt.

De vensteronderdelen van de app krijgen hun thema van AtlantaFX; het editoroppervlak, de marge, de syntaxistokens
en de projectboom krijgen apart een thema. De kiezer **Editorthema** begint met
**Automatisch**, dat het app-thema volgt. Een thema dat je daar kiest, blijft behouden als
het app-thema verandert; kies opnieuw **Automatisch** om het weer te volgen.
Het editorthema kan ook los op **Systeem** worden gezet, om de lichte of donkere instelling
van je systeem te volgen, wat het app-thema ook is.

Beide kiezers groeperen de thema's onder de kopjes **Licht** en **Donker**, met de
leden van een familie naast elkaar. Je eigen thema's staan als laatste, onder
**Je thema's**. De kopjes zijn alleen titels: de muis en de pijltoetsen slaan
ze over.

![De kiezer App-thema instellen boven de editor: een filterveld boven een lijst die begint met Editora Light, Editora Dark, Primer, Nord, Cupertino, Dracula en de thema's Army en Autumn](/screenshots/docs/theme-picker.png "App-thema instellen toont elk thema; typ om te filteren.")

De [terminal](/docs/terminal#colors-and-font) volgt ook het editorthema,
tenzij je hem een eigen kleurenschema geeft in **Instellingen → Terminal →
Thema**.

### Wat de kleuren betekenen

Kleuren hebben in de hele interface een vaste betekenis, en ze volgen het
thema in plaats van vaste waarden te zijn die maar bij één achtergrond passen:

| Kleur | Betekent |
| --- | --- |
| Amber | Nog niet opgeslagen — een niet-opgeslagen tabblad, een alleen-lezen of versmalde buffer, een momentopname |
| Rood | Kapot |
| Groen | Geverifieerd |
| Olijf / violet | Niet gevolgd / hernoemd in Git |
| Lavendelblauw | Een sneltoets, en alleen ooit een sneltoets |

Toetsenbordlabels (in het opdrachtpalet, op de Welkomstpagina, in menu's, en op de pagina Sneltoetsenschema's
en in de sneltoetsvelden van het venster Instellingen) nemen hun kleuren over van het
app-thema, wat het editorthema ook is, zodat ze op elk meegeleverd thema
leesbaar blijven.

Het Markdown-voorbeeld kan los van de app een thema krijgen met een eigen
licht/donker-schakelaar (een zon/maan-knop op de zoombediening van het voorbeeld), zodat je
een lichte pagina in GitHub-stijl kunt lezen in een donkere editor.

**Gebruikersthema's**: zet je eigen thema-CSS in een map `themes/` (app- en editorthema) of
`editor-themes/` (alleen editor) in je [configuratiemap](/docs/configuration),
en het verschijnt in de kiezer onder zijn bestandsnaam. De rij **Je eigen thema's** op de
pagina Weergave heeft de links **Themamap openen** en **Thema's opnieuw laden**;
*Thema: Gebruikersthema's opnieuw laden* (`theme.reloadUserThemes`) doet hetzelfde herladen vanuit
het palet, zonder herstart.

## Lettertypen

Vijf families met vaste breedte worden met de app meegeleverd, dus er hoeft niets op het systeem te worden geïnstalleerd:

- **JetBrains Mono** (standaard)
- **Cascadia Code**
- **Fira Code**
- **IBM Plex Mono**
- **Source Code Pro**

Ze staan als eerste in de lettertypekiezer, gemarkeerd met "(meegeleverd)", vóór de
families met vaste breedte van je systeem. Alleen lettertypen met vaste breedte worden getoond. Een gewicht of stijl
die een lettertype als een eigen familie installeert (zoals "IBM Plex Mono Light"), wordt
weggelaten als de familie zelf in de lijst staat, en dat geldt ook voor wiskunde- en symboollettertypen.

De **interface zelf** gebruikt op elk platform **Inter**, zodat Editora er
overal hetzelfde uitziet in plaats van het standaard UI-lettertype van elk systeem
over te nemen. Het Markdown-voorbeeld en de lopende tekst in PDF's gebruiken ook Inter.

## Tekstzoom

Zoom de editortekst in of uit, los van de ingestelde lettergrootte:

| Actie | Standaardtoets |
| --- | --- |
| Inzoomen | `C-=` |
| Uitzoomen | `C--` |
| Herstellen | `C-0` |

De opdrachten zijn **Beeld: Tekst inzoomen**, **Beeld: Tekst uitzoomen** en **Beeld:
Tekstzoom herstellen** (`view.textZoomIn`, `view.textZoomOut`, `view.textZoomReset`),
onder **Beeld → Zoom** in de menubalk. Ctrl+muiswiel zoomt ook, en de statusbalk
heeft knoppen `−` / `+`. Als de actieve buffer een Markdown-voorbeeld is, zoomen
dezelfde gebaren het voorbeeld in plaats van de editortekst, en met een afbeelding of een
PDF in het actieve tabblad zoomen ze die, zoals de knoppen `−`, `+` en `1:1` doen. Het
zoomniveau wordt opgeslagen als `fontZoom`. Het heeft geen veld in Instellingen,
maar zolang de tekst is ingezoomd, meldt de pagina Weergave dat onder **Lettergrootte**
("Tekstzoom is 160%, dus de editor en het voorbeeld tonen 29 px.") met een
link **Zoom herstellen**, en het live voorbeeld gebruikt de ingezoomde grootte.

## Interfacezoom

De **interfacezoom** schaalt de menu's, de werkbalk, tabbladen, toolvensters, dialoogvensters
en de statusbalk samen, van 80% tot 200% in stappen van 10%. De tekst van de editor
houdt zijn eigen [tekstzoom](#text-zoom), zodat de twee los van elkaar in te stellen zijn.

| Actie | Opdracht |
| --- | --- |
| Inzoomen | `view.uiZoomIn` (**Beeld: Interface inzoomen**) |
| Uitzoomen | `view.uiZoomOut` (**Beeld: Interface uitzoomen**) |
| Terug naar 100% | `view.uiZoomReset` (**Beeld: Interfacezoom herstellen**) |

Ze staan onder **Beeld → Zoom**, naast de opdrachten van de tekstzoom, en hebben geen
standaardtoets. **Interfacezoom** op de pagina Weergave van Instellingen stelt dezelfde
waarde in. Een wijziging geldt meteen voor elk geopend venster en blijft bewaard
tussen sessies.

Afgedrukte en geëxporteerde pagina's worden niet beïnvloed. De balk en de grootte van het venster
[Afdrukvoorbeeld](/docs/print-pdf) volgen de interfacezoom,
terwijl de pagina op 100% zo groot wordt getekend als de tekst eromheen en
precies zo wordt afgedrukt als voorheen.
