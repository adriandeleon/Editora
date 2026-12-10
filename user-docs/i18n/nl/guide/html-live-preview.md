---
title: Live voorbeeld van HTML
description: "Open een HTML-pagina in je browser vanaf de lokale server van Editora en laat haar herladen terwijl je typt, voor lokale, versleutelde en externe bestanden."
source: 4bfadb57a413
---

Onderdeel van [HTML](/docs/html).

Op een HTML-bestand opent een zwevende knop met een **wereldbol** rechtsboven in de editor
de pagina in een browser, geserveerd door een kleine webserver binnen Editora die
alleen deze computer kan bereiken. De pagina herlaadt terwijl je bewerkt.

- **HTML-voorbeeld: Openen in browser** (`htmlPreview.open`) opent de pagina in de
  browser die je het laatst gebruikte, of de browser die in Instellingen is gekozen.
- **HTML-voorbeeld: Openen in browser…** (`htmlPreview.openIn`) kiest een van de
  gedetecteerde browsers.
- Het voorbeeld staat **standaard aan**. Zet het uit met **HTML-livevoorbeeld
  inschakelen** op de kaart **HTML-voorbeeld** in Instellingen → Web, of met *Beeld:
  HTML-livevoorbeeld in-/uitschakelen* (`view.toggleHtmlPreview`). **Het voorbeeld openen in**
  op dezelfde kaart kiest de browser (de standaardbrowser van het systeem totdat je er een
  kiest).

De wereldbol verschijnt op `.html`-, `.htm`- en `.xhtml`-bestanden en op een bestand dat
als HTML opent op basis van zijn eerste regels of zijn modeline, niet op sjablonen of
[versleutelde bestanden](#encrypted-files). Een nieuwe, naamloze
pagina moet één keer worden opgeslagen, zodat haar stylesheets en afbeeldingen een map hebben om uit te laden:
*Sla eerst het HTML-bestand op, zodat de bijbehorende bestanden kunnen laden.*

Het voorbeeld volgt een bestand naar zijn nieuwe naam. Na **Opslaan als**, **Bestand
versleutelen…** of een hernoeming (vanuit het tabbladmenu of de projectboom, inclusief een map die
wordt verplaatst met het bestand erin), serveert het oude adres het bestand op schijf, of niets
zodra het weg is, en serveert de nieuwe naam je bewerkingen; de site herlaadt. Na
Bestand versleutelen… wordt de nieuwe `.gpg`-naam nooit geserveerd en bereiken je bewerkingen geen van beide
namen (zie [Versleutelde bestanden](#encrypted-files)).

## Wat er wordt geserveerd

Het voorbeeld serveert de hele **site** van de pagina, dus links als `../css/site.css` en
root-relatieve `/img/logo.png` laden. De siteroot is:

- voor een bestand in het project, de projectmap;
- anders de map die wordt gevonden door vanuit de map van het bestand omhoog te klimmen: de dichtstbijzijnde
  map met een `index.html`, en dan verder omhoog zolang de map erboven er
  ook een heeft. `site/blog/post.html` wordt geserveerd vanuit `site/` als zowel `site/` als
  `site/blog/` een `index.html` hebben, en een opgeslagen pagina hoger op, in Downloads
  of `~/src`, wordt niet bereikt voorbij een map zonder. De klim gaat nooit
  naar je thuismap of daarboven, Downloads, Bureaublad, Documenten of een tijdelijke
  map;
- anders de eigen map van het bestand.

[Ga naar definitie](/docs/html#following-links) op een `/css/…`-link, de
[markupcontroles](/docs/html#markup-checks) en de
[HTML-taalserver](/docs/html-language-server) beginnen in dezelfde map,
en openen dus het bestand dat de browser laadt, in deze gevallen:

- een pagina in het project, tenzij het project je thuismap, Downloads,
  Bureaublad, Documenten of een tijdelijke map is: het voorbeeld gebruikt dan de regels
  voor een los bestand, terwijl Ctrl-klik en de server bij het project beginnen;
- een pagina buiten het project zonder `package.json` of `.git` in haar map of
  in een map daarboven (een in je thuismap of daarboven telt niet):
  beide gebruiken de siteroot hierboven.

Als zo'n pagina wel een `package.json` of `.git` boven zich heeft, beginnen Ctrl-klik en
de server in die map, en serveert het voorbeeld nog steeds de siteroot.
De twee komen alleen overeen als die map de siteroot is; voor een pagina in de
`docs/`-map van een repository serveert het voorbeeld bijvoorbeeld `docs/`, terwijl
Ctrl-klik `/css/site.css` bovenaan de repository zoekt.

Mapadressen werken als op een statische host: `/` en een maplink zoals
`blog/` serveren de `index.html` van die map, en `blog` zonder de schuine streep
verwijst door naar `blog/`. Er is geen mapoverzicht: een map zonder
`index.html`, de siteroot inbegrepen, wordt niet gevonden.

Sommige bestanden worden nooit geserveerd, wat de pagina ook vraagt; ze antwoorden *not
found*:

- verborgen bestanden en mappen (`.env`, `.git/`, `.ssh/`, `.npmrc`…), behalve
  `.well-known`;
- privésleutels: `*.pem`, `*.key`, en bestanden in de stijl van `id_rsa` zonder
  extensie of eindigend op `.pub`;
- certificaat- en wachtwoordopslag (`*.p12`, `*.pfx`, `*.kdbx`), Terraform-state
  en -variabelen (`*.tfstate`, `*.tfstate.backup`, `*.tfvars`),
  databases (`*.sqlite`, `*.sqlite3`, `*.db`), `credentials*.json` en
  `secrets.*`;
- [versleutelde bestanden](#encrypted-files) (`*.gpg`, `*.asc`, `*.pgp`).

Een pagina die je bekijkt in een verborgen map, zoals `.github/` of `.vitepress/`, wordt
geserveerd met de bestanden van haar eigen map, nog steeds zonder de dotfiles en
geheimen erin. Niets in `.git`, `.ssh`, `.gnupg`, `.aws`, `.docker`, `.kube`
of een `.env…`-map wordt ooit geserveerd.

Een pagina die direct in je thuismap, Downloads, Bureaublad of Documenten staat
(ook hun OneDrive-vormen, onder `~/OneDrive` of de mappen die `%OneDrive%`
op Windows aanwijst), in een tijdelijke map (`/tmp`, `/var/tmp`, `/dev/shm`,
`/private/tmp` van macOS en die van het systeem zelf), of bovenaan een schijf, wordt
geweigerd, omdat de hele map zou worden geserveerd: *… wordt niet geserveerd: de voorbeeldserver
maakt de hele map van het bestand toegankelijk. Verplaats het HTML-bestand eerst naar een eigen map.*
Als het project je thuismap is, gelden in plaats daarvan de regels voor een los bestand.

Video en audio spelen af en kunnen worden doorgespoeld (ook in Safari), omdat bestanden worden gestreamd
met bytebereiken. Alleen HTML-pagina's tot 20 MB en de niet-opgeslagen tekst van geopende
bestanden worden in het geheugen van Editora samengesteld, een paar tegelijk; al het andere wordt
vanaf schijf gestreamd, tekstbestanden inbegrepen. Als iets zulke pagina's opvraagt en
stopt met lezen, wachten andere pagina's hoogstens 10 seconden op hun beurt en
antwoorden dan *503 Service Unavailable* in plaats van te blijven hangen; ze laden weer zodra die
verbindingen sluiten. Gestreamde bestanden en live herladen worden niet opgehouden. Een bestand dat open is
in de [modus voor grote bestanden](/docs/troubleshooting#performance), of met meer dan
ongeveer 4 miljoen tekens, wordt vanaf schijf geserveerd zonder zijn niet-opgeslagen bewerkingen. Elke
pagina behoudt haar eigen tekencodering.

## Live herladen

De pagina herlaadt als je haar bewerkt, als je haar opslaat, en als je een ander bestand
van haar site bewerkt of opslaat dat open is in Editora: een stylesheet, een script,
een andere pagina. Een bestand openen zonder het te bewerken, herlaadt niets. Niet-opgeslagen bewerkingen
worden geserveerd terwijl je typt. Een bewerking van een stylesheet vervangt alleen de eigen
stylesheets van de pagina zonder te herladen, dus de pagina behoudt haar scrollpositie en toestand;
stylesheets van een CDN of een andere site blijven ongemoeid. Een bestand sluiten serveert
het weer vanaf schijf. Bestanden die buiten Editora worden gewijzigd, zoals een buildtool die
`dist/` schrijft, worden niet in de gaten gehouden.

Elke bekeken site heeft een eigen adres, met een eigen poort op `127.0.0.1` en
een eigen willekeurig pad. De browser houdt sites op verschillende adressen gescheiden, dus
een pagina die je later bekijkt, zoals een gedownloade, kan de bestanden of niet-opgeslagen
bewerkingen van een andere site niet lezen. Een pagina bekijken van een site die al wordt geserveerd, hergebruikt die.
Er worden tot 32 sites tegelijk geserveerd; daarboven stopt de site die het langst niet is
geserveerd. Elke keer **Openen** opent een nieuw browsertabblad. De tabbladen blijven werken totdat de
server stopt: als het voorbeeld wordt uitgeschakeld of het venster sluit. Het adres
verandert elke keer dat de server start. Een tabblad waarvan de server is gestopt, wacht steeds langer
en zegt dan *De voorbeeldserver van Editora is gestopt. Open het voorbeeld opnieuw
vanuit Editora.*

## Browsers

Editora detecteert Safari, Google Chrome, Chromium, Firefox, Firefox Developer
Edition, Microsoft Edge, Brave, Vivaldi, Opera en Arc. Op Linux vindt het ook
Flatpak- en Snap-installaties en andere webbrowsers via hun desktopstarters: een
starter in de categorie `WebBrowser` (of een die zowel webadressen als
HTML-bestanden opent) die niet verborgen is en bedoeld is voor jouw desktop. Een starter waarvan het
`TryExec`-programma weg is, wordt niet getoond, of het nu een programma op je
`PATH` noemt of een pad zoals een AppImage of een browser in `/opt`, dus een browser die je
hebt verwijderd, verdwijnt uit het browsermenu en uit Doctor. Een app die alleen links opent,
zoals een chatapp, wordt niet getoond. Op Windows vindt het ook installaties per gebruiker. Een
browser die later wordt geïnstalleerd, verschijnt zonder het venster opnieuw te openen. De rij
**Webbrowsers** van Doctor toont wat er is gevonden.

Als de browser die je koos niet meer is geïnstalleerd, gebruikt **Openen** de standaardbrowser
van het systeem en zegt *Brave is niet gevonden, dus de standaardbrowser opende
het voorbeeld op …*. Je keuze blijft bewaard, dus Instellingen → Web toont haar als *Brave
(niet gevonden)* totdat je een andere kiest of hem opnieuw installeert.

## Statusmeldingen

De statusbalk zegt wat er is gebeurd:

- *Openen in Firefox…*, daarna *HTML-voorbeeld op http://127.0.0.1:…*.
- *Kon de voorbeeldserver niet starten: …* bij een probleem met de server.
- *Kan de browser niet openen: …* bij een browser die niet kon worden gestart.
- *Brave is niet gevonden, dus de standaardbrowser opende het voorbeeld op …* als de
  gekozen browser weg is.
- *Firefox sloot meteen af (exitcode 1). Het voorbeeld staat op …*, met het
  adres om met de hand te openen.

## Versleutelde bestanden

Het voorbeeld serveert nooit een [versleuteld bestand](/docs/encrypted-files), omdat
elk script dat de pagina uitvoert, een CDN- of analysescript inbegrepen, zou kunnen lezen
wat het krijgt. Een versleutelde pagina heeft geen wereldbol, en de opdrachten van HTML-voorbeeld
zeggen *HTML Live Preview bedient geen versleutelde bestanden: elk script dat de pagina
uitvoert, kan de ontsleutelde tekst lezen.* De ontsleutelde tekst van een versleuteld bestand
dat je open hebt, bereikt het voorbeeld nooit, en het versleutelde bestand zelf wordt niet
gevonden.

Dat geldt ook als een bestand wordt versleuteld terwijl het voorbeeld draait. Na
**Bestand versleutelen…** serveert het oude adres je bewerkingen niet meer: het serveert het
onversleutelde bestand dat nog op schijf staat, als je het hebt bewaard, en niets zodra het is verwijderd.
Tekst die je vóór het versleutelen typte en nooit onversleuteld opsloeg, wordt niet geserveerd.

## Externe bestanden

Het voorbeeld serveert alleen lokale bestanden. Een bestand op een [SFTP-host](/docs/remote) heeft
geen wereldbol, en de opdrachten van HTML-voorbeeld zeggen *HTML Live Preview bedient alleen lokale
bestanden; dit bestand staat op een externe host.*
