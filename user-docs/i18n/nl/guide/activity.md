---
title: Activiteit
description: "Het tabblad Activiteit: wat Editora draait en wat het kost — het eigen geheugen en de eigen CPU, de programma's die het heeft gestart, achtergrondwerk en de tijd van plug-ins — en hoe je ze stopt, opnieuw start of annuleert."
source: f0abc598c7d3
---

**`View: Activity`** (**Beeld: Activiteit**, in het menu Tools, naast Doctor, en in het
opdrachtpalet) opent een tabblad dat laat zien wat Editora op dit moment draait en wat elk
onderdeel kost. Klikken op de bezigheidsindicator in de statusbalk opent het ook.

Gebruik het wanneer Editora traag aanvoelt, de ventilatoren aanslaan of een taalserver
vast lijkt te zitten: het vertelt je of de kosten bij Editora zelf liggen, bij een taalserver die
opnieuw indexeert, een build, een terminalprogramma of een plug-in. [Doctor](/docs/doctor)
beantwoordt een andere vraag: of je tools geïnstalleerd en ingesteld zijn.

Het tabblad wordt elke 2 seconden bijgewerkt zolang het het tabblad is waar je naar kijkt. Als het
gesloten is, achter een ander tabblad ligt of het venster geminimaliseerd is, meet het niets.

![Het tabblad Activiteit: bovenaan kaarten voor CPU, Geheugen, Heap, vertraging van de UI-thread, garbagecollection, threads en buffers, de eerste drie boven een lijn van hun laatste twee minuten; de knoppen Stoppen, Opnieuw starten, Taak annuleren en Rapport kopiëren; de lijst toont Programma's gestart door Editora met Editora zelf en de bash van een terminal, uitgeklapt tot de sleep 600 die hij draait, elk met zijn pictogram, PID, CPU, geheugen en tijd, met een balk onder CPU en Geheugen; het Terminal-paneel eronder draait sleep 600](/screenshots/docs/activity.png "Activiteit met een open terminal: bash telt de sleep die hij heeft gestart mee, en klapt uit om die te tonen.")

## De cijfers bovenaan

Elk cijfer is een kaart. **CPU**, **Geheugen** en **Vertraging UI-thread** tekenen hun
laatste twee minuten naast het getal, zodat een stijging of een piek in één oogopslag zichtbaar is;
**Heap** toont een balk van hoe vol hij is.

- **CPU**: hoe druk Editora is, als percentage van één kern (200 % betekent het werk van twee
  kernen).
- **Geheugen**: al het geheugen dat het Editora-proces vasthoudt (de heap, plus de
  Java-runtime, de grafische pijplijn en native bibliotheken).
- **Heap**: het geheugen dat de Java-code van Editora gebruikt, van het maximum dat het mag gebruiken.
- **Vertraging UI-thread**: hoe laat de gebruikersinterface antwoordt, met de slechtste
  vertraging van de laatste 10 seconden eronder. Een paar milliseconden is normaal; een vertraging
  die je kunt voelen, verschijnt hier als honderden. **Rapport kopiëren** geeft ook de
  langste sinds het tabblad werd geopend.
- **Garbage collection**: de tijd die in de laatste minuut is besteed aan het vrijmaken van geheugen.
  Seconden hier betekenen meestal dat de heap bijna vol is.
- **Threads** en **Buffers**: het aantal threads, en geheugen buiten de
  heap (de zoekindex wordt op deze manier van schijf gelezen).

Een kaart wordt oranje wanneer het cijfer een blik waard is en rood wanneer het een
probleem is: een vertraging van de UI-thread van 100 ms (rood bij een halve seconde) in de laatste 10
seconden, een heap die voor 85 % vol is (rood bij 95 %), of een seconde garbagecollection in
de laatste minuut (rood bij vijf).

## Uw aandacht deze week

Zodra je de ADE hebt gebruikt, telt een rij kaarten onder de cijfers hoeveel
van je aandacht de sessies ervan deze week vroegen, met het getal van vorige week onder
elk:

- **Vroegen u iets**: hoe vaak een sessie stopte om je iets te vragen: een
  toestemming, een vraag of een plan om goed te keuren.
- **Op u gewacht**: hoe lang sessies op die antwoorden wachtten, bij elkaar opgeteld.
- **Gestopte beurten** en **Terugspoelingen**: de beurten die je stopte terwijl ze liepen,
  en de keren dat je een sessie terugspoelde naar een eerdere prompt.
- **Niet gecontroleerd**: beurten die code wijzigden en daarna geen controle uitvoerden.
- **Leken vast te zitten**: beurten die in rondjes liepen.

Minder is beter: hetzelfde werk dat minder van je vraagt. De tellingen worden alleen op deze
computer bewaard, één klein bestand per week in de map `attention` van de
instellingenmap van Editora, en er wordt niets verzonden. Bestanden ouder dan 26 weken worden
verwijderd.

## De lijst

**Programma's gestart door Editora** toont Editora zelf en elk programma dat het draait: taalservers,
debugadapters, terminalshells, Uitvoeren-configuraties, builds, agents
en bestandswatchers. Elke rij toont wat voor programma het is en de projectmap,
met CPU, geheugen en hoe lang het al draait. Een pictogram zegt wat voor
programma elke rij is, en een balk onder CPU en Geheugen laat zien welke rijen het meest
kosten. Een rij telt de programma's die het op zijn beurt
heeft gestart (jdtls is bijvoorbeeld een script dat Java start); klap de rij uit om
ze te zien.

**Niet gevolgd door Editora** verschijnt alleen wanneer Editora een kindproces heeft dat het niet
via zijn procesregister heeft gestart. Die worden niet gestopt wanneer Editora afsluit.
Blijft er een in de lijst staan, meld het dan met **Rapport kopiëren**.

**Op andere machines** toont programma's die via SSH, in een container of in WSL draaien.
Ze hebben geen cijfers voor CPU of geheugen.

**Achtergrondwerk** toont wat elk venster op de achtergrond doet (een
zoekopdracht, een installatie, een lijst met Gradle-taken) en hoe lang dat al loopt.

**Plug-ins** toont elke draaiende plug-in met het aantal van zijn aanroepen dat Editora heeft
gemeten, de traagste, de totale tijd en eventuele fouten. Plug-ins delen
het geheugen van Editora, dus alleen hun tijd kan worden getoond, niet hun geheugen. Het meten
begint wanneer je het tabblad voor het eerst opent.

## Iets doen met een rij

Selecteer een rij en gebruik dan de knoppen boven de lijst, het contextmenu ervan of het
opdrachtpalet:

| Actie | Opdracht | Werkt op |
| --- | --- | --- |
| **Stoppen** | `activity.stopSelected` | Een programma dat Editora heeft gestart, met de programma's die het heeft gestart. Terminals, uitvoeringen, builds en agents vragen eerst, omdat stoppen werk kan doen verloren gaan. |
| **Opnieuw starten** | `activity.restartSelected` | Een taalserver. |
| **Taak annuleren** | `activity.cancelSelected` | Achtergrondwerk dat geannuleerd kan worden. |
| **Opdrachtregel kopiëren** | `activity.copyCommandLine` | Elk proces. |
| **Rapport kopiëren** | `activity.copyReport` | Het hele tabblad, als tekst voor een bugrapport. |

![De vraag Stoppen boven het tabblad Activiteit, met bash geselecteerd: “bash” en de programma's die het heeft gestart stoppen? Alles wat het niet heeft opgeslagen gaat verloren. Annuleren en een rode knop Stoppen](/screenshots/docs/activity-stop.png "Stoppen op een terminal vraagt eerst; Annuleren laat hem draaien.")
