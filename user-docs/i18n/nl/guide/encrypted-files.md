---
title: Versleutelde bestanden
description: "Open, bewerk en sla met GnuPG versleutelde .gpg-, .pgp- en .asc-bestanden op als de tekst die erin staat, kies wie ze kan lezen, en onderteken en verifieer tekst, met je eigen gpg."
source: 3922f7f8a88d
---

Editora opent bestanden die met [GnuPG](https://gnupg.org/) zijn versleuteld als
de tekst die erin staat, en slaat ze weer versleuteld op. Open `notes.md.gpg` en
je bewerkt een Markdown-bestand, met Markdown-kleuring en -voorbeeld; druk op
Opslaan en het bestand op schijf wordt voor dezelfde mensen, in hetzelfde formaat,
versleuteld als voorheen. De platte tekst wordt nooit naar schijf geschreven, en
Editora houdt hem weg uit de plekken waar het anders de tekst van een open
bestand naartoe zou kopiëren.

Editora gebruikt de `gpg` die je hebt geïnstalleerd, op deze machine, met je eigen
sleutelbos, vertrouwensinstellingen, smartcards en wachtwoordzincache. Het vraagt
je nooit een sleutel te exporteren. Als GnuPG nog niet is geïnstalleerd, zie
[GnuPG installeren](#install-gnupg).

## Een versleuteld bestand openen

Een bestand waarvan de naam eindigt op `.gpg`, `.pgp` of `.asc` en waarvan de inhoud
een versleuteld OpenPGP-bericht is, opent ontsleuteld. De naam zonder de
versleutelingsextensie bepaalt de taal: `notes.md.gpg` is Markdown, `config.yaml.asc`
is YAML, `secrets.gpg` is platte tekst. Editora herkent versleutelde bestanden aan
hun naam, dus een versleuteld bestand met een andere extensie opent als een gewoon
(binair) bestand.

Een `.asc`-bestand dat geen versleuteld bericht is, opent als de tekst die het is.
Wanneer het een openbare OpenPGP-sleutel bevat, biedt een balk **Sleutel importeren**
aan.

Wanneer je een versleuteld bestand opent, kan GnuPG om je wachtwoordzin vragen (zie
[Wachtwoordzinnen](#passphrases)). Editora ontsleutelt op de achtergrond; het tabblad
toont **Ontsleutelen…** met een knop **Annuleren** totdat het klaar is.

### Het slotje en het statusitem Versleuteld

Het tabblad van een versleuteld bestand heeft een slotje, en de statusbalk toont
voor wie het bestand is versleuteld:

| Statusitem | Betekenis |
| --- | --- |
| **Versleuteld · 2** | Versleuteld voor de openbare sleutels van twee mensen. |
| **Versleuteld · Wachtwoordzin** | Versleuteld met een wachtwoordzin. |
| **Versleuteld · 2 (niet opgeslagen)** | Je hebt de ontvangers gewijzigd; de wijziging geldt zodra je opslaat. |
| **Vergrendeld** | Het tabblad is vergrendeld: de tekst is niet ontsleuteld. |

Klik op het item, of voer **Versleuteling: Versleutelingsdetails tonen**
(`crypto.showInfo`) uit, voor de detailkaart **Versleuteld met GnuPG**:

- **Leesbaar voor**: elke persoon voor wie het bestand is versleuteld, gemarkeerd met
  **Jij** voor je eigen sleutels, en met **Geverifieerd** of **Niet geverifieerd**
  volgens je vertrouwensinstellingen in GnuPG. Een persoon van wie de openbare sleutel
  niet in je sleutelbos staat, wordt gemarkeerd met **Sleutel niet in sleutelbos**;
  een bestand met een wachtwoordzin toont **Iedereen met de wachtwoordzin**.
- **Bestand**, **Formaat** (**Binair (.gpg)** of **ASCII armor (.asc)**) en
  **Handtekening**, wanneer het bestand is ondertekend.
- **Herstel na crash**: **Uit voor versleutelde bestanden** (zie
  [Wat Editora buiten houdt](#what-editora-keeps-out-of-an-encrypted-file)).

De kaart heeft de knoppen **Ontvangers wijzigen…**, **Versleuteling verwijderen…** en
**Bestand vergrendelen**.

![release.md.gpg geopend als Markdown met een slotje op het tabblad en Versleuteld · 2 in de statusbalk, en de kaart Versleuteld met GnuPG: Leesbaar voor Ada, gemarkeerd met Jij en Geverifieerd, en Sam, Geverifieerd; Formaat Binair (.gpg); Herstel na crash Uit voor versleutelde bestanden; en de knoppen Ontvangers wijzigen…, Versleuteling verwijderen… en Bestand vergrendelen](/screenshots/docs/encrypted-details.png "Een versleuteld Markdown-bestand en zijn detailkaart.")

### Vergrendelde tabbladen

Een tabblad waarvan het bestand niet is ontsleuteld, is *vergrendeld*: het toont wat
er gebeurde en de volgende stap in plaats van de bytes van het bestand.

| Het tabblad zegt | Waarom | Knop |
| --- | --- | --- |
| *Je hebt de vraag om de wachtwoordzin geannuleerd.* | Je hebt de prompt van GnuPG gesloten. | **Ontsleutelen** |
| *Die wachtwoordzin opende het bestand niet.* | Verkeerde wachtwoordzin. | **Opnieuw proberen** |
| *Geen van je sleutels kan dit bestand openen.* | Het bestand is voor geen enkele geheime sleutel op deze machine versleuteld. | (geen) |
| *GnuPG kan hier niet om je wachtwoordzin vragen.* | gpg-agent heeft geen prompt die het kan tonen. | **Ontsleutelen** (Editora vraagt) |
| *GnuPG is niet geïnstalleerd* | Editora kan `gpg` niet vinden. Het tabblad zegt hoe je het op je systeem installeert. | **Doctor openen**, **gpg-pad instellen…** |
| *Het ontsleutelde bestand is geen tekst.* | Een versleutelde afbeelding, een archief of andere binaire inhoud. | **Naar bestand ontsleutelen…** |
| *Dit bestand is te groot om in de editor te ontsleutelen.* | Groter dan 8 MB. | **Naar bestand ontsleutelen…** |
| *GnuPG kon het bestand niet ontsleutelen.* | Al het andere; **Details** toont het eigen bericht van GnuPG. | **Opnieuw proberen** |

Een vergrendeld tabblad heeft meestal ook **Versleutelde tekst tonen**: een bestand
met ASCII armor toont zijn armor in het tabblad, een binair bestand opent in een
hexweergave.

**Herstelde tabbladen blijven vergrendeld.** Tabbladen die uit je vorige sessie zijn
hersteld, zijn vergrendeld totdat je ze ontsleutelt, zodat het opstarten nooit om
een reeks wachtwoordzinnen vraagt. Zo'n tabblad zegt *Druk op Enter om te ontsleutelen. Het
tabblad sluiten bewaart niets.* Druk op Enter, of klik op **Ontsleutelen**.

**Versleuteling: Bestand vergrendelen** (`crypto.lockFile`), ook in het
rechtermuisknopmenu van het tabblad en op de detailkaart, legt een open versleuteld
bestand weg: de tekst verdwijnt uit het geheugen totdat je het opnieuw ontsleutelt.
Sla het bestand eerst op; Editora vergrendelt geen bestand met niet-opgeslagen
wijzigingen.

Wanneer een open versleuteld bestand op schijf verandert, laadt Editora het op de
gebruikelijke manier opnieuw en ontsleutelt het de nieuwe inhoud.

![Een vergrendeld tabblad voor vendor.yaml.gpg: een slotje, vendor.yaml.gpg is vergrendeld, Versleuteld voor Release Team, Geen van je sleutels kan dit bestand openen, een knop Versleutelde tekst tonen en een link Details; de statusbalk toont Vergrendeld](/screenshots/docs/encrypted-locked.png "Een bestand dat voor iemand anders is versleuteld, blijft vergrendeld.")

## Een bestand versleutelen

**Versleuteling: Bestand versleutelen…** (`crypto.encryptFile`) versleutelt het
actieve bestand. Het staat in **Tools ▸ Versleuteling**, en als
**Versleutelen…** in het rechtermuisknopmenu van een tabblad en in dat van een
bestand in de projectboom. Het opent de [ontvangerskiezer](#the-recipient-picker),
en schrijft daarna het versleutelde bestand naast het origineel: `notes.md` wordt
`notes.md.gpg`, of `notes.md.asc` wanneer je het formaat **ASCII armor (.asc)**
kiest. Het tabblad schakelt over naar het versleutelde bestand.

Het platte origineel blijft op schijf staan totdat je beslist. Een balk zegt dat en
biedt **Origineel naar de prullenbak verplaatsen** of **Behouden** aan; wanneer Git
het origineel bijhoudt, voegt de balk eraan toe dat Git ook de eerdere versies heeft.
Wanneer [Lokale geschiedenis](/docs/local-history) platte kopieën van het origineel
bevat, zegt de balk hoeveel en biedt hij **Geschiedenis verwijderen…** aan, dat het
eerst vraagt voordat het ze verwijdert.

**Opslaan als** naar een naam die eindigt op `.gpg` of `.asc` versleutelt ook:
Editora opent de kiezer voordat het schrijft. Een naamloos tabblad wordt op deze
manier versleuteld.

## De ontvangerskiezer

De kiezer bepaalt wie het bestand kan openen. Hij heeft twee modi, **Openbare
sleutels** en **Wachtwoordzin**.

**Openbare sleutels** toont de sleutels in je GnuPG-sleutelbos: eerst je eigen
sleutels, dan de mensen voor wie je het laatst hebt versleuteld, dan alle anderen op
naam. Typ om te zoeken op naam, e-mailadres of sleutel-ID, verplaats met ↑ en ↓,
selecteer met Space, accepteer met Enter en annuleer met Esc. Je kunt meerdere
mensen tegelijk kiezen; elk van hen kan het bestand openen met de eigen geheime
sleutel.

![De kiezer README.md versleutelen in de modus Openbare sleutels: Ada Lovelace en Sam Rivera aangevinkt en als chips getoond, Release Team niet aangevinkt, een sleutel die alleen kan ondertekenen grijs onderaan, een menu Formaat en een knop Versleutelen voor 2 mensen](/screenshots/docs/encrypt-recipients.png "De ontvangerskiezer met twee gekozen mensen; een sleutel die alleen kan ondertekenen, staat als laatste.")

- **Je eigen sleutel is standaard inbegrepen**, zodat je het bestand weer kunt
  openen. Zet dit uit in [Instellingen ▸ Versleuteling](#settings) (**Mijn sleutel
  altijd opnemen**). Als je je sleutel weglaat, waarschuwt de kiezer *Je kunt dit
  bestand zelf niet openen.* en heet de knop **Versleutelen zonder mijn sleutel**.
- **Sleutels die je niet hebt geverifieerd**, zijn gemarkeerd met **Niet
  geverifieerd**. Wanneer je er een kiest, toont de kiezer de volledige vingerafdruk
  en vraagt hij je die met de eigenaar te vergelijken voordat je geheimen deelt.
- **Sleutels die niet kunnen versleutelen**, staan als laatste, met de reden:
  **Verlopen**, **Ingetrokken**, **Uitgeschakeld**, **Ongeldig** of **Alleen
  ondertekenen**.
- **Openbare sleutel importeren…** voegt een sleutel uit een bestand toe zonder de
  kiezer te verlaten.

Zonder enige sleutel zegt de kiezer dat en biedt hij **In plaats daarvan een
wachtwoordzin gebruiken** en **Openbare sleutel importeren…** aan.

**Wachtwoordzin** versleutelt met een wachtwoordzin in plaats van sleutels
(symmetrische versleuteling): iedereen met de wachtwoordzin kan het bestand openen.
Typ hem twee keer. Editora houdt de wachtwoordzin in het geheugen zolang het bestand
open is, zodat opslaan niet opnieuw vraagt, en vergeet hem als je het tabblad sluit.

Wanneer je een bestand versleutelt, biedt de kiezer ook het **Formaat** aan: **Binair
(.gpg)** of **ASCII armor (.asc)**, de tekstvorm die je in een e-mail kunt plakken.

### Standaardontvangers per map: .gpg-id

Een map kan zijn standaardontvangers noemen in een `.gpg-id`-bestand: één sleutel-ID
of vingerafdruk per regel, het formaat dat de wachtwoordbeheerder
[`pass`](https://www.passwordstore.org/) gebruikt. Wanneer je een bestand versleutelt
dat nog niet versleuteld is, begint de kiezer met de mensen in de dichtstbijzijnde
`.gpg-id` in of boven de map van het bestand (plus je eigen sleutel). Zo versleutelt
een wachtwoordopslag die je in Editora opent nieuwe items voor dezelfde mensen als
`pass` zou doen.

Voor een bestand op deze computer heeft de kiezer een selectievakje **Deze ontvangers
gebruiken voor nieuwe bestanden in *map*/** dat de `.gpg-id` van de map schrijft.

### Wijzigen wie een bestand kan lezen

**Versleuteling: Ontvangers wijzigen…** (`crypto.changeRecipients`) opent de kiezer
voor het actieve versleutelde bestand, beginnend bij de huidige ontvangers. De
wijziging geldt de volgende keer dat je opslaat (de knop van de kiezer heet
**Toepassen bij opslaan**, en het statusitem toont *(niet opgeslagen)*). **Bestand
versleutelen…** uitvoeren op een bestand dat al versleuteld is, doet hetzelfde.

## Een versleuteld bestand opslaan

**Opslaan versleutelt het bestand opnieuw** voor de ontvangers, in het eigen formaat
(binair of ASCII armor), voordat er iets op schijf komt: de stappen van Editora voor
back-ups en veilig opslaan zien alleen ooit de versleutelde bytes.

**Een opslag die niet versleuteld kan worden, schrijft niets.** Het tabblad toont een
balk die begint met *Niet opgeslagen.* en zegt waarom, bijvoorbeeld:

- *De openbare sleutel van …  staat niet in je sleutelbos, dus het bestand kan niet voor
  die persoon worden versleuteld. Importeer de sleutel, of wijzig de ontvangers.*
- *Dit bestand opent met een wachtwoordzin, en Editora heeft die niet. Kies er een
  met Ontvangers wijzigen.*
- *De sleutel van een ontvanger kan niet versleutelen: hij is verlopen, ingetrokken
  of alleen bedoeld voor ondertekenen.*
- *GnuPG is niet geïnstalleerd, dus het bestand kon niet worden versleuteld.*

Je bewerkingen blijven in het tabblad; los de oorzaak op en sla opnieuw op.

**Opslaan als naar een gewone naam vraagt het eerst.** De tekst van een versleuteld
bestand opslaan onder een naam zonder `.gpg`, `.pgp` of `.asc` toont *Opslaan zonder
versleuteling?*: het nieuwe bestand is platte tekst die iedereen kan lezen die de map
kan lezen. Klik op **Opslaan zonder versleuteling** om door te gaan; het versleutelde
origineel blijft zoals het is. Opslaan als naar een andere `.gpg`- of `.asc`-naam
houdt het bestand versleuteld, in het formaat dat de nieuwe naam aangeeft.

**Versleuteling: Versleuteling verwijderen…** (`crypto.removeEncryption`) doet
hetzelfde, maar bewust: na een vraag slaat het de tekst op als het platte bestand
ernaast (`notes.md.gpg` → `notes.md`) en wordt het tabblad dat bestand.

## Versleutelingsopdrachten

Al deze opdrachten staan in **Tools ▸ Versleuteling** en in het opdrachtpalet. De
Eenvoudige UI-modus heeft geen menu Tools, dus daar staan ze in het palet.

| Actie | Opdracht |
| --- | --- |
| Het actieve bestand versleutelen | `crypto.encryptFile` |
| Wijzigen voor wie het actieve bestand is versleuteld | `crypto.changeRecipients` |
| Het actieve versleutelde bestand opslaan als platte tekst | `crypto.removeEncryption` |
| Het actieve versleutelde bestand vergrendelen | `crypto.lockFile` |
| De detailkaart van de versleuteling tonen | `crypto.showInfo` |
| De geselecteerde tekst versleutelen | `crypto.encryptSelection` |
| Het bericht met armor bij de cursor ontsleutelen | `crypto.decryptBlock` |
| De ontsleutelde inhoud naar een bestand schrijven | `crypto.decryptToFile` |
| De actieve tekst met een leesbare handtekening ondertekenen | `crypto.clearSign` |
| Een losse handtekening voor het actieve bestand schrijven | `crypto.signDetached` |
| Een handtekening verifiëren | `crypto.verifySignature` |
| Openbare sleutels in je sleutelbos importeren | `crypto.importPublicKey` |
| Het vergrendelde bestand in het actieve tabblad ontsleutelen (de knop **Ontsleutelen** of **Opnieuw proberen**) | `crypto.decryptLocked` |
| Een lopende ontsleuteling stoppen | `crypto.cancelDecrypt` |
| Het onversleutelde origineel dat de balk van het tabblad noemt naar de prullenbak verplaatsen | `crypto.trashOriginal` |
| Het programma `gpg` instellen | `crypto.setGpgPath` |
| Een versleutelingsinstelling wijzigen vanuit het palet | `crypto.changeSetting` |

Geen ervan heeft een standaardtoets; koppel er een in [Sneltoetsenschema's en sneltoetsen](/docs/keymaps/).

### Een deel van een tekst

**Versleuteling: Selectie versleutelen…** (`crypto.encryptSelection`) vervangt de
geselecteerde tekst door een bericht met ASCII armor voor de mensen die je kiest,
bijvoorbeeld een geheim in een verder gewone notitie of e-mail. Als de tekst
verandert terwijl GnuPG bezig is, wordt er niets vervangen.

**Versleuteling: Blok bij cursor ontsleutelen** (`crypto.decryptBlock`) ontsleutelt
het bericht met armor (`-----BEGIN PGP MESSAGE-----` … `-----END PGP MESSAGE-----`)
waarin de cursor staat, en toont de tekst ervan in een alleen-lezen kaart
**Ontsleuteld bericht** met **Kopiëren**, **Blok vervangen door tekst** en **Sluiten**
(`crypto.copyPeeked`,
`crypto.replacePeeked`). Vervangen in een
versleuteld bestand is veilig: opslaan versleutelt het hele bestand opnieuw. Vervangen
in een gewoon bestand zet het geheim als platte tekst in dat bestand, en de kaart
meldt dat.

**Versleuteling: Naar bestand ontsleutelen…** (`crypto.decryptToFile`) schrijft de
ontsleutelde inhoud van een versleuteld bestand naar een bestand dat je kiest, voor
inhoud die geen tekst is of te groot is om te bewerken. Het werkt ook op een
vergrendeld tabblad.

### Sleutels

**Versleuteling: Openbare sleutel importeren…** (`crypto.importPublicKey`) voegt de
openbare sleutels in een bestand dat je kiest, of in het open `.asc`-bestand, toe aan
je GnuPG-sleutelbos, en zegt hoeveel er nieuw waren. Een open `.asc`-bestand met een
openbare sleutel biedt ook **Sleutel importeren** aan in een balk.

### Handtekeningen

Ondertekenen gebruikt je geheime sleutel, dus GnuPG kan om de wachtwoordzin ervan
vragen.

- **Versleuteling: Tekst met leesbare handtekening ondertekenen** (`crypto.clearSign`)
  verpakt de actieve tekst in een leesbare handtekening (`-----BEGIN PGP SIGNED MESSAGE-----`):
  de tekst blijft leesbaar, en iedereen met je openbare sleutel kan controleren dat hij
  niet is gewijzigd.
- **Versleuteling: Bestand ondertekenen (losse handtekening)** (`crypto.signDetached`)
  schrijft `file.asc` naast het opgeslagen bestand, een aparte handtekening die anderen
  kunnen controleren. Sla het bestand eerst op, zodat de handtekening overeenkomt met
  wat op schijf staat.
- **Versleuteling: Handtekening verifiëren** (`crypto.verifySignature`) controleert een
  tekst met leesbare handtekening, het actieve bestand tegen de `.asc` of `.sig` ernaast,
  of, in een open handtekeningbestand, het bestand dat het ondertekent. Het resultaat
  noemt de ondertekenaar en zegt of de handtekening goed is, of diens sleutel is
  geverifieerd, en of de handtekening of sleutel is verlopen of ingetrokken. Een
  *Slechte handtekening* betekent dat de tekst na het ondertekenen is gewijzigd.

## Wachtwoordzinnen

Standaard **vraagt GnuPG om wachtwoordzinnen** met de eigen prompt van gpg-agent (de
*pinentry*), en werkt de wachtwoordzincache van GnuPG zoals in een terminal. Editora
ziet de wachtwoordzin nooit.

**Editora vraagt** in een eigen prompt, en geeft de wachtwoordzin rechtstreeks aan
GnuPG zonder hem te bewaren, wanneer:

- gpg-agent hier geen prompt kan tonen, omdat zijn pinentry een terminal nodig heeft
  of er geen is. De prompt meldt dat.
- het bestand alleen met een wachtwoordzin is versleuteld. Editora houdt die
  wachtwoordzin in het geheugen zolang het tabblad open is, zodat opslaan niet opnieuw
  vraagt, en vergeet hem als je het tabblad sluit.
- je **Editora** kiest als **Wachtwoordzinprompt** in
  [Instellingen ▸ Versleuteling](#settings).

Om het eigen dialoogvenster van GnuPG te gebruiken in plaats van een pinentry in de
terminal, installeer je een grafische pinentry (`pinentry-mac`, `pinentry-gnome3` of `pinentry-qt`) en stel je
`pinentry-program` in `~/.gnupg/gpg-agent.conf` in. De rij **Wachtwoordzinprompt** van
Doctor toont welke gpg-agent gebruikt.

![De wachtwoordzinprompt van Editora boven het tabblad van wifi.txt.gpg, een bestand dat alleen met een wachtwoordzin is versleuteld: Voer de wachtwoordzin voor wifi.txt.gpg in, een wachtwoordzinveld, en de knoppen Annuleren en Ontsleutelen](/screenshots/docs/encrypted-passphrase.png "Een bestand met alleen een wachtwoordzin: Editora vraagt zelf om de wachtwoordzin.")

## Wat Editora buiten een versleuteld bestand houdt

Zolang een versleuteld bestand open is, behandelt Editora de tekst als gevoelig en
houdt het die buiten alles wat het anders ergens anders zou schrijven of naartoe zou
sturen:

- **Geen herstel na crash.** Editora bewaart geen herstelkopie van de niet-opgeslagen
  bewerkingen van een versleuteld bestand, dus die gaan verloren als Editora crasht.
  Sla vaak op, of zet automatisch opslaan aan. (Een kopie die is gemaakt voordat het
  bestand werd versleuteld, wordt verwijderd.)
- **Geen Lokale geschiedenis.** Voor versleutelde bestanden wordt niets vastgelegd. Een
  `.asc`-bestand dat geen versleuteld bericht is, zoals een openbare sleutel of een
  handtekening, wordt vastgelegd zoals elk ander tekstbestand.
- **Bladwijzers en breakpoints** bewaren alleen regelnummers, niet de tekst van de regel.
- **Geen persoonlijke notities**: een notitie bewaart een onversleutelde kopie van de
  tekst waarover hij gaat.
- **Geen taalservers**, tenzij je **Taalservers versleutelde bestanden laten lezen**
  aanzet in Instellingen ▸ Versleuteling. Een taalserver krijgt de volledige
  ontsleutelde tekst en kan die in eigen caches of logs bewaren.
- **Geen agents, MCP-clients of AI-acties**: de ingebouwde agent en MCP-clients kunnen
  het bestand niet lezen, en AI-acties sturen de tekst nergens heen.
- **Geen HTML-livevoorbeeld**: een versleutelde pagina heeft geen wereldbol, de
  ontsleutelde tekst bereikt de voorbeeldserver nooit, en `.gpg`-, `.asc`- en
  `.pgp`-bestanden worden nooit geserveerd, omdat elk script dat een getoonde pagina
  uitvoert ze zou kunnen lezen. Dit geldt ook voor een bestand dat je versleutelt
  terwijl het voorbeeld draait: na **Bestand versleutelen…** serveert het oude adres
  alleen het onversleutelde bestand dat op schijf is achtergebleven, als je het hebt
  bewaard, nooit je bewerkingen (zie [HTML](/docs/html-live-preview#encrypted-files)).
- **Geen Git-wijzigingsbalken of blame**, geen diagramvoorbeelden (die renderen via
  tijdelijke bestanden; Mermaid-blokken in een versleuteld Markdown-bestand worden als
  code getoond), en Vervangen in bestanden herschrijft geen versleutelde bestanden die
  niet open zijn.
- **Exporteren, afdrukken en externe tools vragen het eerst**, één keer per tabblad:
  exporteren of afdrukken schrijft de tekst onversleuteld weg, en een externe tool
  krijgt de ontsleutelde tekst.

Versleutelde bestanden op een [externe host](/docs/remote/), in een container of in WSL
worden als versleutelde bytes gelezen en geschreven; ze worden ontsleuteld op jouw
computer, waar je sleutels zijn.

## Instellingen

**Instellingen ▸ Versleuteling**:

| Instelling | Wat het doet |
| --- | --- |
| **gpg-pad** | Laat leeg om `gpg` in PATH en in de gebruikelijke installatiemappen te zoeken (GPG Suite, Gpg4win, Git for Windows). De pagina toont welke `gpg` er is gevonden. |
| **Mijn sleutel altijd opnemen** | Standaard aan: een bestand dat je voor anderen versleutelt, wordt ook voor jou versleuteld. |
| **Wachtwoordzinprompt** | **GnuPG (gpg-agent)** (standaard) of **Editora**. Editora vraagt er altijd om bij bestanden met alleen een wachtwoordzin, en wanneer GnuPG zijn eigen prompt niet kan tonen. |
| **Taalservers versleutelde bestanden laten lezen** | Standaard uit. |

## Doctor

**Beeld: Doctor** heeft een sectie **Versleuteling** met twee rijen:

- **GnuPG**: de `gpg` die Editora gebruikt en de versie ervan, of *Niet geïnstalleerd.
  Alleen versleutelde bestanden hebben het nodig.*
- **Wachtwoordzinprompt**: de pinentry die gpg-agent gebruikt. Een waarschuwing
  betekent dat GnuPG zijn prompt niet in Editora kan tonen (een pinentry in de
  terminal, of geen), dus vraagt Editora het in plaats daarvan; de waarschuwing zegt
  hoe je een grafische installeert. Met **Editora** gekozen in Instellingen zegt de
  rij *Editora vraagt (Instellingen)*.

## GnuPG installeren

GnuPG is alleen nodig voor versleutelde bestanden. Installeer het en open het bestand
daarna opnieuw (of klik op **Ontsleutelen**); als Editora het nog steeds niet kan
vinden, stel dan **gpg-pad** in bij Instellingen ▸ Versleuteling.

- **macOS**: `brew install gnupg` met [Homebrew](https://brew.sh/), of installeer
  [GPG Suite](https://gpgtools.org/), met een grafisch wachtwoordzindialoogvenster.
  De GnuPG van Homebrew komt meestal met een pinentry voor de terminal, dus Editora
  vraagt zelf om wachtwoordzinnen; voor het eigen dialoogvenster van GnuPG voer je
  `brew install pinentry-mac` uit en stel je het in als `pinentry-program` in `~/.gnupg/gpg-agent.conf`.
- **Linux**: installeer het pakket `gnupg`: `sudo apt install gnupg` op Debian
  en Ubuntu, `sudo dnf install gnupg2` op Fedora. De meeste desktops hebben het al,
  met een grafische pinentry.
- **Windows**: installeer [Gpg4win](https://www.gpg4win.org/). Editora vindt ook de
  `gpg` die bij Git for Windows hoort.

Als je nog geen sleutel hebt, maak er dan een met `gpg --full-generate-key` (of
Kleopatra op Windows, GPG Keychain op macOS), of versleutel in plaats daarvan met een
wachtwoordzin.

## De GnuPG-plug-in

Versleuteling is een onderdeel van Editora, geen plug-in. De plug-in `gpg-tools` uit
het register is buiten gebruik gesteld: zie [buiten gebruik gestelde plug-ins](/docs/plugins#publishing).
