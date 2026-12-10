---
title: Verzoeken uitvoeren en responses
description: "Eén verzoek of een bestand uitvoeren, resultaten op de verzoekregels, de responseweergave, mislukte verzoeken, resultaten van Alles uitvoeren en de verzoekgeschiedenis."
source: 15b148cf72ec
---

Onderdeel van de [HTTP-client](/docs/http-client).

| Actie | Opdracht | Emacs-toets | Andere sneltoetsenschema's |
| --- | --- | --- | --- |
| Het verzoek bij de cursor uitvoeren | `http.runRequest` | `C-c C-c` (of de ▶ in de marge) | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+R |
| Elk verzoek in het bestand uitvoeren | `http.runFile` | `C-c C-r` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+Enter |
| Het lopende verzoek annuleren | `http.cancelRequest` | `C-c C-k` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+K |
| Omgeving selecteren | `http.selectEnvironment` | (palet, omgevingslabel of statusbalk) | — |
| De resultaten na verzoekregels tonen of verbergen | `http.toggleInlineResults` | (palet) | — |
| Het verzoek kopiëren als curl-opdracht | `http.copyAsCurl` | (pictogram Kopiëren als cURL) | — |
| Een curl-opdracht op het klembord omzetten in een verzoek | `http.importCurl` | (palet) | — |
| De responsebody in een eigen tabblad openen | `http.openResponseInTab` | (pictogram Openen in tabblad) | — |

De kolom **Emacs-toets** is het standaardsneltoetsenschema van Emacs; **Andere sneltoetsenschema's** geeft
de toetscombinaties die de sneltoetsenschema's van CUA, Sublime Text, VS Code en IntelliJ IDEA binden (— waar
geen enkele dat doet). Op macOS gebruiken die meestal ⌘ voor Ctrl; het
[sneltoetsenoverzicht](/keybindings) toont elk sneltoetsenschema.

![Een .http-bestand met een GET-verzoek en de responsehandler ervan, en het responsepaneel ernaast: een knop Uitvoeren, een statuslabel 200 OK, de responsekiezer, de tabbladen Inhoud, Headers, Verzoek en Notities, en de opgemaakte JSON-body](/screenshots/docs/http-response.png "Een verzoek uitvoeren: de response opent naast het bestand.")

In de andere sneltoetsenschema's is Verzoek uitvoeren `Ctrl+Alt+R`, Alles uitvoeren
`Ctrl+Alt+Shift+Enter` en Annuleren `Ctrl+Alt+K` (`Option+Cmd+R`,
`Option+Cmd+Shift+Enter` en `Option+Cmd+K` op macOS in de sneltoetsenschema's van CUA, Sublime en VS
Code). De cursor kan overal in de sectie van een verzoek staan, de
`###`-regel inbegrepen. **Bestand uitvoeren** en het rechtsklikmenu van de editor in een `.http`-bestand
voeren de verzoeken ervan ook uit. Terwijl een verzoek loopt, wordt de ▶ ervan een ■; klik erop
om te annuleren.

Een `.http`-bestand hoeft niet te zijn opgeslagen om verzoeken te versturen. Een naamloos bestand gebruikt
de omgevingsbestanden van het project, en de responses ervan blijven bewaard als je het opslaat. Een
verzoek dat de map van het bestand nodig heeft (een bodybestand, een `>>`-doel, `$dotenv`) wordt
pas verzonden als het bestand is opgeslagen. Verzoeken uit een extern (SFTP-)bestand kunnen nog niet
vanaf deze machine worden uitgevoerd; Editora zegt dat in plaats van ze te versturen.

De response verschijnt als het eigen **voorbeeld** van het `.http`-bestand, in dezelfde
weergave Editor / Gesplitst / Voorbeeld die elk ander rijk bestandstype gebruikt, zodat de response
naast het verzoek staat dat hem opleverde. Een verzoek uitvoeren vanaf de ▶ in de marge
opent de gesplitste weergave automatisch, en de weergavemodus wordt per bestand onthouden. Wissel
van weergave met `view.togglePreview` en `view.toggleSplitPreview`, of met de zwevende
schakelaar met 3 modi rechtsboven. Escape in de responseweergave gaat terug naar de
editor, en de body, de headers en de tekst van Verzoek reageren op de bewegings-
en kopieertoetsen van je sneltoetsenschema (`M-w`, `C-n`, `M->` in Emacs).

## Resultaten op de verzoekregels

Nadat een verzoek is uitgevoerd, toont de regel met de methode en de URL hoe het ging, na de
tekst: `200 OK · 83 ms · ✗ 1 of 3 tests`, `404 Not Found · 1 ms`,
`Connection refused` of `Not sent`. De status staat in de kleur van de uitkomst,
mislukte tests en scriptfouten zijn rood, en geslaagde tests verschijnen onopvallend
(`✓ 3 tests`). De ▶ in de marge krijgt ook de kleur van de uitkomst: amber voor een
4xx, rood voor een 5xx, een mislukking of mislukte tests, en de accentkleur voor een 3xx;
een succes houdt de groene ▶.

- Klik op een resultaat om die response te tonen (een weergave Editor schakelt over naar Gesplitst);
  houd de muis erboven om te zien wanneer het verzoek is uitgevoerd.
- De tekst wordt na de regel getekend, nooit eraan toegevoegd: hij wordt niet gekopieerd,
  doorzocht, opgeslagen of ongedaan gemaakt.
- De resultaten komen uit de [geschiedenis](#history) van het bestand, dus ze zijn terug als
  je het bestand opnieuw opent. Een resultaat blijft staan zolang de regel met de methode en de URL leest zoals
  toen het verzoek werd uitgevoerd; bewerk die regel en het resultaat verdwijnt. De
  headers of de body bewerken laat het staan.
- Een geannuleerd verzoek laat het vorige resultaat staan, omdat het niet in
  Geschiedenis wordt bewaard.

**Resultaten na elke verzoekregel tonen**, in de sectie HTTP-client van
**Instellingen → Web**, zet ze uit (standaard aan), net als
**HTTP: Resultaten na verzoekregels in-/uitschakelen**.

## De responseweergave

De responseweergave heeft één koprij, een rij tabbladen, en de inhoud van het tabblad.

**De koprij** bevat **Uitvoeren**, met de toets ervoor ernaast, dan de status
als gekleurd label (`200 OK`), de tijd en grootte (`32 ms · 44 B`), de
omgeving waarin het verzoek is verzonden, en de kiezer **Geschiedenis**. Houd de muis boven de
status voor de volledige statusregel en het moment waarop het verzoek is verzonden. **Uitvoeren** verstuurt
opnieuw het verzoek waar de getoonde response vandaan kwam, gevonden op de naam (of de
methode en URL), ook als het bestand sindsdien is gewijzigd; het wordt **Annuleren** terwijl
een verzoek loopt.

**De tabbladen** zijn:

| Tabblad | Wat het toont |
| --- | --- |
| **Inhoud** | De responsebody (het standaardtabblad) |
| **Headers** | Het protocol en de status (`HTTP/2 200 OK`), dan de headers als tabel met naam en waarde, met hun aantal op het tabblad |
| **Tests** | De [tests](/docs/http-client-scripts) van het verzoek, het log van de scripts en eventuele fouten; het aantal toont geslaagd van totaal, rood als er een is mislukt |
| **Verzoek** | Het verzoek zoals het is verzonden, met de variabelen ingevuld, en het adres waar een redirect eindigde |
| **Notities** | De waarschuwingen (onopgeloste variabelen, overgeslagen scripts, headers die niet konden worden verzonden, een redirect naar een andere host die eigen headers meenam) en de bestanden die `>>` heeft geschreven; het aantal is amber als er een waarschuwing is |

Headers, Tests en Notities verschijnen alleen als er iets in staat. Een uitvoering
opent op **Tests** als een test of een script is mislukt, en op **Inhoud** als het
verzoek geen response kreeg; waarschuwingen wisselen nooit van tabblad. Anders blijft een tabblad dat je hebt gekozen
over uitvoeringen heen staan zolang de response het heeft. De pijltoetsen, Home en End bewegen
tussen tabbladen. Klik in de tabel Headers met rechts om een waarde, een header of alle headers
te kopiëren; de kopieertoets kopieert de geselecteerde rijen (`http.copyHeaderValue`,
`http.copyAllHeaders`).

**De acties** staan aan het einde van de tabbladstrook als pictogrammen: **Terugloop** (lange bodyregels,
`http.toggleResponseWrap`; het tabblad Verzoek loopt altijd terug), **Kopiëren als cURL**, **Openen in tabblad** en
**Antwoord opslaan**. Hun tooltips tonen hun toetsen. **Wissen** staat in het menu
**⋯**. In een smal paneel wordt eerst de kiezer Geschiedenis smaller, dan verdwijnen de tijd en grootte,
dan gaat Geschiedenis naar een tweede rij; de pictogrammen vouwen in het menu ⋯, en
daarna tonen de tabbladen alleen hun aantallen.

**De body** wordt gedecodeerd uit gzip of deflate en opgemaakt volgens het type:

- JSON wordt netjes opgemaakt met een inspringing van 2 spaties, één veld of array-element per
  regel (`"id": 42`), en `[]` / `{}` voor lege. NDJSON toont één waarde per
  regel, en **Antwoord opslaan** en **Openen in tabblad** geven een body die is verzonden als
  `application/x-ndjson` de extensie `.jsonl`, zodat hij opent als
  [JSON Lines](/docs/languages#supported-languages).
- HTML op één regel wordt ingesprongen, één blokelement per regel, met inline tekst
  op de regel van zijn blok (`<h1>Not Found</h1>`). `pre`, `script`, `style` en
  commentaar blijven precies behouden; HTML die de server al heeft ingesprongen, blijft zoals hij is.
- XML op één regel wordt ingesprongen.
- Een afbeelding wordt als plaatje getoond, met een bijschrift (`PNG · 160 × 160 · 858 B`), een
  schaakbord onder transparante pixels, en **Passend** / **100%**
  (`http.imageFit`, `http.imageActualSize`). Passend, de standaard, schaalt een plaatje
  alleen ooit omlaag.
- Andere binaire bodies worden samengevat.

De opmaak is alleen voor de weergave: **Antwoord opslaan** en **Openen in tabblad** hebben de
body precies zoals ontvangen. Responses van meer dan 50 MB worden afgekapt, en de weergave zegt dat.

**Kopiëren als cURL** maakt een opdracht voor bash of zsh die veilig te plakken is en
nabootst wat er is verzonden, inclusief bodybestanden, formulieren, Digest-authenticatie en
redirects, typen van multipart-delen en de HTTP-versie, ook voor een response die
uit de geschiedenis is hersteld. **cURL importeren** leest een curl-opdracht van het klembord
("Copy as cURL" van een browser, `curl.exe` of een regel `$ curl` uit een README) in het actieve `.http`-bestand, of in een nieuw tabblad als
er geen `.http`-bestand actief is; bodyregels die het formaat niet zou versturen (vanaf een regel `>`,
`<>` of `###`) worden commentaar, zodat een geplakte opdracht nooit een
handler toevoegt. **Antwoord opslaan** schrijft de body precies zoals
ontvangen (een afbeelding wordt als afbeelding opgeslagen); de tekst met status en headers is de
tweede keuze in het dialoogvenster.

## Vóór, tijdens en na een uitvoering

- **Vóór de eerste uitvoering**, en na **Wissen**, zegt het tabblad Inhoud wat Uitvoeren zal
  versturen ("Uitvoeren verzendt **Get a user**", het verzoek bij de cursor), toont het de toets voor Uitvoeren,
  en somt het de verzoeken van het bestand op. Klik op een ervan, of ga erheen en druk op Enter,
  om het uit te voeren.
- **Terwijl een verzoek loopt**, toont de status "Get a user verzenden… 1,2 s"
  ("3 van 10: … verzenden" bij Alles uitvoeren), met een dunne voortgangslijn onder de
  koprij. Het tabblad Inhoud toont een rij **Vorige** ("Vorige: 200 OK ·
  16:42:31 · Get a user") in plaats van de oude body; klik erop om die response te zien.
- **Na Annuleren** toont de status "Geannuleerd na 4,2 s", komt de rij Vorige
  terug, en toont Geschiedenis die response als geselecteerd.
- **Terwijl een vertrouwensvraag wacht** (voor [geheimen](/docs/http-client#secrets-and-trusted-folders) of
  [scripts](/docs/http-client-scripts#what-a-handler-may-do)), zegt het paneel "Wachten op jouw antwoord…",
  zonder klok: er is nog niets verzonden, en de tijd begint als je antwoordt.
  Annuleren terwijl de vraag open is, gaat terug naar wat er eerder werd getoond.

## Als een verzoek mislukt

Een verzoek dat geen response kreeg, opent op het tabblad Inhoud met een kaart:

- een titel die noemt wat er misging: **Verbinding geweigerd**, **Host niet gevonden**,
  **Host onbereikbaar**, **Time-out**, **Certificaatprobleem**, **Beveiligde
  verbinding mislukt**, **Verbinding gesloten**, **Geen HTTP-server**, **Ongeldige
  URL**, **Niet verzonden** of **Script vóór verzoek is niet uitgevoerd**;
- de uitleg, als een zin die je kunt selecteren en kopiëren, zoals
  "Verbinding geweigerd — luistert er een server op …?";
- **Opnieuw uitvoeren** en **Kopiëren als cURL** (uit voor een verzoek dat nooit is verzonden),
  plus **Scriptuitvoer tonen** als een pre-requestscript niet is uitgevoerd.

## Resultaten van Alles uitvoeren

Na Alles uitvoeren staat een lijst met de verzoeken ervan tussen de koprij en de
tabbladen.

- **De titelregel** geeft de uitkomst als gekleurd label ("3 van 10 mislukt",
  "Alle 10 geslaagd", "Geannuleerd · 2 van 4 uitgevoerd"), "tests mislukt in 2 verzoeken" in
  rood als dat zo is, en hoe lang de uitvoering duurde. **Alleen mislukte** houdt de
  verzoeken over die mislukten, niet zijn verzonden of een mislukte test hadden
  (`http.toggleOnlyFailures`), en de chevron klapt de lijst in.
- **Elke rij** toont de status (de code, "mislukt" of "niet verzonden"), de
  naam van het verzoek met de methode en het pad, de tijd, en de tests (`✗ 2/3`,
  `✓ 3` of `—`).
- **Een rij selecteren** toont die response in de tabbladen. Het eerste mislukte
  verzoek, anders het eerste waarvan de tests mislukten, wordt geselecteerd als de uitvoering eindigt.
  Enter of dubbelklikken gaat naar het verzoek in de editor; klik met rechts voor
  **Opnieuw uitvoeren**, **Kopiëren als cURL** of **Ga naar verzoek**
  (`http.runSelectedAgain`, `http.goToSelectedRequest`).

De lijst neemt hoogstens ongeveer 40% van het paneel in en scrolt zelfstandig. Hij verdwijnt
bij de volgende uitvoering en bij **Wissen**. Een geannuleerde Alles uitvoeren houdt de
verzoeken die klaar waren en somt ze op.

## Geschiedenis

De kiezer **Geschiedenis** in de koprij bevat de recente responses van het bestand,
elk met de naam en tijd van het verzoek. De laatste 10 worden opgeslagen in de configuratiemap
van Editora en komen terug als je het bestand opnieuw opent. Opgeslagen bodies zijn beperkt tot 1 MB,
en de waarden van headers met inloggegevens (Authorization, cookies, en headers met namen
als tokens, secrets, API keys en passwords) worden gemaskeerd, net als elke waarde die een
uitvoering heeft gelezen uit `$processEnv`, `$env` of `$dotenv`. Een verzoek gemarkeerd met
`# @no-log` wordt nooit opgeslagen. **HTTP: Responsgeschiedenis tonen…**
(`http.showHistory`) opent de kiezer vanaf het toetsenbord, en **HTTP: Getoond
verzoek opnieuw uitvoeren** (`http.runShownAgain`) verstuurt het verzoek van de getoonde
response uit het verleden. **Wissen**, in het menu ⋯ (`http.clearHistory`), leegt de geschiedenis van het
bestand, inclusief de opgeslagen kopie. De geschiedenis volgt een hernoemd of verplaatst bestand, wordt
verwijderd met een verwijderd bestand, en wordt gedeeld door elk venster dat het bestand toont.
**Configuratie exporteren** neemt hem alleen op als je "Geschiedenis van HTTP-antwoorden
opnemen" aanvinkt.

Cookies gelden voor één uitvoering: Alles uitvoeren deelt ze tussen de verzoeken, en een
verzoek dat apart wordt uitgevoerd, begint zonder cookies.
