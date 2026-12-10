---
title: TODO-markering
description: "Markeer TODO, FIXME en je eigen regex-patronen in de editor en verzamel ze in een toolvenster."
source: 1b34f6e98c1a
---

Editora markeert **patronen in de stijl van TODO / FIXME** overal waar ze voorkomen,
zoals IntelliJ, en verzamelt ze in een toolvenster **TODO**. Het staat standaard aan.

![Een Java-bestand met gemarkeerde TODO-opmerkingen in de editor, en daaronder het toolvenster TODO, gegroepeerd per bestand](/screenshots/features/todo-highlighting.png "TODO-opmerkingen gemarkeerd in de editor en verzameld in het toolvenster TODO.")

## In de editor en het toolvenster

- Treffers worden in de tekst gemarkeerd en opgesomd in het toolvenster **TODO**
  (`tool.todo`, `M-g o`), gegroepeerd per bestand. Dubbelklik op een resultaat om erheen te springen.
- In een projectvenster scant het toolvenster de boom van het project, plus alle geopende
  bestanden daarbuiten. Het slaat over wat `.gitignore` uitsluit, en elke
  `node_modules`-map, zolang **Bestanden en mappen uit .gitignore uitsluiten van
  zoeken** aan staat (Instellingen → Zoeken).
- In het venster **Geen project** toont het toolvenster alleen het huidige tabblad en
  houdt het je bewerkingen bij. Het is verborgen, de zijknop inbegrepen, zolang het tabblad
  geen TODO's heeft; een nieuw, niet-opgeslagen bestand telt als een bestand zonder TODO's. Als het open was toen
  het werd verborgen, komt het terug bij het volgende tabblad of de volgende bewerking met TODO's.
- Treffers verschijnen ook als **overzichtsstrepen** over de schuifbalk en op de
  rand van de minimap, elk in de kleur van zijn patroon. Klik op een streep om te springen, beweeg
  erboven voor de regel.

## Patronen

Stel patronen in via **Instellingen → TODO → TODO-markering**. Elke rij heeft
een vakje om hem in te schakelen, een naam, een regex, een kleurkiezer, **Aa** (hoofdlettergevoelig) en een
knop om hem te verwijderen. Er worden er standaard zes meegeleverd, elk in een eigen kleur: **TODO**,
**FIXME**, **HACK**, **NOTE**, **XXX** en **DONE**. Voeg er snel een toe vanuit het
palet met **TODO: Markeerpatroon toevoegen…** (`todo.addPattern`).

- **Patroon toevoegen** voegt een lege rij toe met de cursor in de naam. Typ een naam
  zoals `BUG` en de regex wordt ingevuld als `\bBUG\b`: de naam als heel woord.
  Zolang de regex nog die van de naam is, verandert die mee als je het patroon hernoemt;
  een regex die je zelf hebt geschreven, blijft ongemoeid.
- Een rij heeft een naam en een regex nodig. Een lege naam, een lege regex of een regex die
  niet geldig is, maakt het veld rood, met de reden in de tooltip, en wordt pas
  opgeslagen als je het verbetert.
- De verwijderknop vraagt het eerst voordat hij een patroon verwijdert; **Annuleren** is de
  standaard.

## Gestructureerde TODO's

Een treffer kan na zijn trefwoord een tag en een prioriteit hebben:

```
// TODO [auth] (high) fix token refresh
```

De vorm is `KEYWORD [tag] (priority) description`. Alleen het trefwoord is
verplicht; de tag en de prioriteit zijn optioneel en komen in die volgorde. Een dubbele punt
direct na het trefwoord mag (`TODO: fix it`). De prioriteit is een van
`critical`, `high`, `medium` of `low`, in hoofd- of kleine letters. Elk deel krijgt zijn
eigen kleur, in te stellen in **Instellingen → TODO → Kleuren van TODO-onderdelen** of met
`todo.setPartColor`.

De keuzelijst **Groeperen op** van het toolvenster groepeert treffers op **Bestand**,
**Prioriteit**, **Tag** of **Trefwoord**. Klik met rechts op een treffer om hem in je
broncode te bewerken: **Markeren als gereed** herschrijft het trefwoord naar `DONE` (**Heropenen**
draait dat terug), **Prioriteit** stelt de prioriteit in of wist die, en **Beschrijving bewerken…** wijzigt de
tekst. Dezelfde acties werken vanuit het palet op de geselecteerde treffer:
`todo.markSelectedDone`, `todo.reopenSelected`, `todo.setSelectedPriority` en
`todo.editSelectedDescription`.

## Opdrachten

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Het toolvenster TODO in-/uitschakelen | `tool.todo` | `M-g o` |
| De scan vernieuwen | `todo.refresh` | (palet) |
| Een patroon toevoegen | `todo.addPattern` | (palet) |
| Volgende / vorige TODO | `todo.next` / `todo.previous` | `M-g ]` / `M-g [` |
| Een onderdeelkleur instellen | `todo.setPartColor` | (palet) |

Het markeren gebeurt buiten de UI-thread en met vertraging, en de projectscan is
lui (alleen wanneer het toolvenster open is of wordt vernieuwd), dus het blijft goedkoop.
Zonder project melden `tool.todo` en `todo.refresh` op een tabblad zonder TODO's dat
in de statusbalk, in plaats van een leeg venster te openen. Gebruik
*Beeld: TODO-markering in-/uitschakelen* om het uit te zetten.
