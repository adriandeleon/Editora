---
title: Codereview
description: "Geef opmerkingen bij regels van de bestanden in je repository, stel wijzigingen voor, en beantwoord reviewthreads, los ze op of wijs ze af, in de editor en in diffs."
source: 53ce029cbda3
---

Met Editora review je code waar je die leest. Een **reviewthread** is een
opmerking bij een of meer regels van een bestand in een Git-repository, met de
antwoorden erop. Threads volgen hun regels terwijl het bestand verandert, en
zeggen het wanneer de code waarover ze gingen weg is. Ze zijn van jou en blijven
op deze computer, tenzij je ervoor kiest ze
[in het project te bewaren](#keeping-threads-in-the-project).

## Opmerkingen bij regels

Selecteer de regels (of zet de cursor op één regel) en voer
**Reviewopmerking toevoegen** (`review.addComment`) uit, vanuit het opdrachtpalet
of het rechtsklikmenu van de editor. Schrijf de opmerking in het vak dat opent;
het is Markdown. **Opmerking plaatsen** slaat haar op.

**Wijziging voorstellen** (`review.suggestChange`) begint de opmerking met de
geselecteerde regels in een suggestieblok, zoals op GitHub:

````markdown
Use a clearer name.

```suggestion
    int retryCount = 3;
```
````

Bewerk de regels in het blok tot wat ze zouden moeten zijn. Elke opmerking kan
zo een suggestie bevatten, een antwoord ook.

## Een thread lezen en beantwoorden

Een thread verschijnt als markering na zijn laatste regel, zoals de code lens
van een taalserver: `💬 2 · Use a clearer name.` geeft het aantal opmerkingen en
het begin van de eerste. Klik erop, of voer **Reviewthread tonen**
(`review.showThread`) uit met de cursor op zijn regels, om zijn kaart onder de
regels te openen. De kaart toont elke opmerking met haar auteur en tijd, en wat
een suggestie voorstelt. Van daaruit kun je:

| Knop | Wat hij doet |
| --- | --- |
| **Antwoorden** | Voegt toe wat je in het vak hebt geschreven. Een antwoord op een opgeloste of afgewezen thread opent hem opnieuw. |
| **Oplossen** / **Heropenen** | Markeert de thread als klaar, of niet meer klaar. |
| **Afwijzen…** | Sluit de thread zonder er iets mee te doen, met de reden die je opgeeft. De reden wordt bewaard. |
| **Suggestie toepassen** | Vervangt de regels van de thread door de laatste suggestie, als één bewerking die Ongedaan maken terugdraait, en lost de thread op. Er wordt niets opgeslagen tot je opslaat. |
| **Bewerken** | Wijzigt je laatste opmerking in de thread. |
| **Verwijderen** | Verwijdert de thread en al zijn opmerkingen, na een vraag. |

**Volgende reviewopmerking** (`review.next`) en **Vorige reviewopmerking**
(`review.previous`) verplaatsen de cursor van thread naar thread in het bestand,
en gaan aan de uiteinden rond.

![Een reviewthread open boven regel 50 van Shelf.java: het pad en de regel, de opmerking Round the subtotal to cents before it goes into total met haar auteur en tijd, een antwoordveld, en de knoppen Antwoorden, Oplossen, Afwijzen, Suggestie toepassen, Oplossen met agent, Bewerken en Verwijderen](/screenshots/docs/review-comment.png "De thread van een opmerking, geopend bij zijn regel.")

## Wanneer de code verandert

Een thread is verankerd aan de tekst van zijn regels en een beetje van wat
eromheen staat, net als een [persoonlijke notitie](/docs/bookmarks-notes).
Bewerkingen verplaatsen zijn markering met de regels mee; wanneer je opslaat,
wordt de thread bewaard waar zijn regels nu staan. Wanneer zijn regels worden
gewijzigd of verwijderd, is de thread **verouderd**: zijn kaart zegt dat, en
**Suggestie toepassen** wordt geweigerd, omdat de regels die hij zou vervangen er
niet zijn. Als de regels terugkomen, door ongedaan maken of terugdraaien, komt
de thread ook terug.

Een bestand dat je hernoemt of verplaatst in het toolvenster Project neemt zijn
threads mee, en een map ook. **Opslaan als** maakt een kopie zonder eigen
threads: het origineel houdt ze.

## In een diff

In een diff naast elkaar waarvan een kant jouw bestand is zoals het op schijf
staat (een bestand vergeleken met HEAD, een branch of een revisie, of een
wijziging in de werkmap), markeert de marge van die kant de regels met een
thread. Een klik op de markering opent het bestand bij de thread met zijn kaart.
**Reviewopmerking toevoegen** en **Wijziging voorstellen** werken daar ook, met
de cursor of de selectie aan de kant van jouw bestand.

## Meerdere bestanden reviewen

Een review van meerdere bestanden (**Werkwijzigingen reviewen**, **Gestagede
wijzigingen reviewen**, een stash, twee revisies of een patchbestand) toont ze
per soort: eerst broncode, dan tests, configuratie, docs, en gegenereerde
bestanden zoals lockbestanden en geminificeerde of gebouwde uitvoer. Binnen de
broncode en binnen de tests komt een bestand dat door een ander bestand van de
review wordt gebruikt vóór dat bestand, zodat je leest wat gebruikt wordt
voordat je leest wat het gebruikt: een bestand telt als gebruikt wanneer een
ander het noemt (zijn bestandsnaam zonder extensie, als heel woord). Platte
tekstbestanden en bestanden waarvan de naam korter is dan drie tekens doen hier
niet aan mee, en bestanden die elkaar gebruiken, of niets, houden hun volgorde.

Gegenereerde bestanden zijn eerst verborgen: **N gegenereerde bestanden tonen**
onder de lijst haalt ze terug, gedimd, en **Gegenereerde bestanden verbergen**
verbergt ze weer. Een review van niets dan gegenereerde bestanden toont ze
allemaal. Wanneer de review meer dan één soort heeft, markeert een klein kopje
waar elke soort begint.

**Diff: Agent om een reviewwalkthrough vragen** stuurt de diffs van de review,
in die volgorde, naar de [AI-agent](/docs/ai) en vraagt wat de wijziging doet,
waar ze het waarschijnlijkst fout is, en in welke volgorde je haar moet lezen.
De agent wordt gevraagd geen enkel bestand te wijzigen. Wanneer de AI-agent uit
staat maar AI-acties aan staan, schrijven AI-acties dezelfde walkthrough; met
beide uit zegt de statusbalk wat je moet aanzetten. Er wordt tot 80.000 tekens
diff verstuurd; de prompt zegt hoeveel bestanden zijn weggelaten.

**Diff: Reviewwalkthrough met AI-acties** gebruikt altijd AI-acties (de provider
en het model in Instellingen → AI-acties): de walkthrough stroomt in een nieuwe
tab `walkthrough.md` die als Markdown-voorbeeld wordt getoond, zoals **AI:
Selectie uitleggen**, en eindigt met de provider en het model die hem schreven.

## Bekeken bestanden

Een review van meerdere bestanden (**Werkwijzigingen reviewen**, **Gestagede
wijzigingen reviewen**, een stash of twee revisies) heeft bij elk bestand een
vakje om het als bekeken te markeren, en telt de bestanden die tot nu toe zijn
bekeken. Het bestand markeren dat je leest, gaat door naar het volgende dat je
nog niet hebt bekeken. **Diff: Bestand in review als bekeken markeren** doet
hetzelfde vanaf het toetsenbord.

De markeringen worden per repository bewaard in de configuratiemap van Editora,
nooit in het project, dus een review die je opnieuw opent, onthoudt ze. Een
bestand waarvan de diff is veranderd sinds je het markeerde, staat weer als niet
bekeken. Voor pull requests, zie [GitHub](/docs/github): hun markeringen zijn
die van GitHub.

## Het venster Reviewopmerkingen

**Toolvenster: Reviewopmerkingen** (`tool.reviews`) toont de threads van de
repository van het actieve bestand, per bestand. Typ om te filteren op pad, tekst
of auteur. **Opgelost en afgewezen** toont die ook. **Enter** of een dubbelklik
opent een thread bij zijn regels met zijn kaart, **Delete** verwijdert hem, en
het menu van elke rij heeft **Open**, **Oplossen** of **Heropenen**, en
**Verwijderen**.

![Shelf.java met een opmerkingsmarkering en haar eerste woorden aan het eind van regel 50, en rechts het venster Reviewopmerkingen dat die open thread onder zijn bestand toont, met een filterveld en een schakelaar Opgelost](/screenshots/docs/review-comments-window.png "Het venster Reviewopmerkingen toont de threads van het project per bestand.")

## Agents

Een agent die via [MCP](/docs/mcp#review-comments) is verbonden, zoals Claude
Code, kan de threads lezen, eigen threads toevoegen op regels die hij heeft
gereviewd, antwoorden, en een thread oplossen zodra hij heeft gedaan wat de
thread vraagt, met een notitie die dat zegt. Zijn opmerkingen dragen zijn naam;
een bevinding die hij met een ernst markeert, toont die eerst,
`◆ IMPORTANT · Off by one`, en zijn kaart noemt de categorie. Je beantwoordt
ze, lost ze op of wijst ze af zoals elke andere thread.

In Claude Code vraagt `/mcp__editora__review_changes` hem je niet-vastgelegde
wijzigingen te reviewen en zijn bevindingen hier achter te laten, en
`/mcp__editora__fix_open_comments` vraagt hem de open threads af te werken
(zie [MCP-prompts](/docs/mcp#prompts)).

## Bevindingen

Een bevinding is een thread die een agent met een ernst heeft gemarkeerd:
blocker, important, minor of nit. **Bevindingen** in het venster
Reviewopmerkingen (`review.toggleFindings`) toont alleen die, van alle bestanden
samen, de ernstigste eerst. Het menu van elke rij heeft, net als de kaart:

| Rij | Wat het doet |
| --- | --- |
| **Oplossen met agent** | Stuurt het paneel [AI-agent](/docs/ai#ai-agent) wat er moet worden opgelost: het bestand en zijn regels zoals ze nu zijn, elke opmerking, en de suggestie als die er is. Los de thread op zodra het klaar is. |
| **Fix-prompt kopiëren** | Kopieert dezelfde tekst, om in een agent in een terminal te plakken, zoals Claude Code. Hij bevat de id van de thread, zodat een agent met de MCP-tools van Editora de thread zelf kan oplossen. |
| **Afwijzen…** | Sluit de bevinding met jouw reden. |

**Reviewthread oplossen met agent** (`review.fixWithAgent`) en **Fix-prompt
kopiëren** (`review.copyFixPrompt`) doen hetzelfde voor de thread bij de cursor.
Ze werken op elke thread, ook een opmerking van jezelf.

Een afgewezen bevinding blijft afgewezen: een agent die opnieuw een bevinding op
dezelfde regels probeert toe te voegen, wordt geweigerd en krijgt jouw reden te
horen.

### Al je opmerkingen tegelijk sturen

**Reviewopmerkingen naar de agent sturen** (`review.sendWaitingToAgent`, onder AI →
Beoordelen met agent, en **Naar agent sturen** bovenaan het venster Reviewopmerkingen) stuurt de
AI-agent elke open thread van de repository die je reviewt waarin jij het laatste
woord hebt, in één bericht, bestand voor bestand en regel voor regel. Geef
opmerkingen bij de regels van een diff terwijl je die leest, en stuur ze dan
allemaal: de fixes van de agent komen terug als zijn volgende beurt, die je
reviewt zoals elke andere. De knop telt de wachtende threads. Elke thread wordt
één keer gestuurd; antwoord erop (nadat de agent heeft geantwoord, bijvoorbeeld)
en hij wacht weer. Een eigen bevinding van een agent wordt pas naar hem
teruggestuurd als jij antwoordt. Los elke thread op zodra hij klaar is.

## Threads in het project bewaren

Threads worden per repository bewaard in `reviews.json` in de
[configuratiemap](/docs/configuration) van Editora: privé voor jou en deze
computer. Zet **Instellingen → Git → Reviewopmerkingen in het project bewaren**
aan om de threads van elke repository in plaats daarvan in haar eigen
`.editora/reviews.json` te bewaren, die je kunt committen en delen. Threads die
al zijn geschreven, blijven waar ze zijn geschreven.

Elk venster deelt één kopie van de threads van een repository. Wanneer het
bestand op schijf verandert (een pull, een branchwissel, de commit van een
teamgenoot), worden je wijzigingen er thread voor thread en opmerking voor
opmerking in samengevoegd, zodat die van geen van beide kanten verloren gaan. Als
het bestand niet kan worden gelezen, bijvoorbeeld omdat een merge er
conflictmarkeringen in heeft achtergelaten, of een nieuwere Editora het heeft
geschreven, schrijft Editora er nooit overheen: de statusbalk zegt waarom, je
nieuwe opmerkingen blijven in het geheugen, en ze worden aan het bestand
toegevoegd zodra het weer kan worden gelezen (de volgende keer dat je een van de
bestanden van de repository opent).
