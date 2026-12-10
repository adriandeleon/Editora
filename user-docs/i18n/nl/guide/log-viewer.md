---
title: Logviewer voor servers
description: "Logbestanden met kleuren per ernstniveau, een knop Volgen die rotatie overleeft, enorme logs die aan het einde openen, en live filters op niveau en tekst."
source: 18b5e39a9d8f
---

Open een logbestand en Editora schakelt over naar een eigen logmodus, gemaakt
om serveruitvoer te lezen. Die staat **standaard aan** (Instellingen → Editor → Logs;
zet hem aan of uit met *Beeld: Logviewer in-/uitschakelen*).

![Een log met stacktraces in de Weergavemodus: ERROR-records rood getint, stackframes van Java, Python en Node, en de logbalk met een niveaufilter en een tekstfilter](/screenshots/features/log-viewer.png "Een logbestand in de logviewer, met de niveau- en tekstfilters van de logbalk.")

## Welke bestanden openen als log

Een bestand opent in de logmodus wanneer de naam zegt dat het een log is:

- `*.log`.
- Geroteerde logs: `app.log.1`, `app.log.2026-10-06`, en namen die eindigen op `.old` of `.bak`.
- Namen in Apache-stijl: `access_log`, `error_log`, ook met een rotatienummer.
- `syslog`, `dmesg`, `catalina.out` en `nohup.out`, ook met een rotatienummer
  (`syslog.1`).

Een log dat logrotate heeft gecomprimeerd (`app.log.2.gz`, `syslog.3.gz`) opent
ook, uitgepakt en alleen-lezen, zodat je het kunt filteren zoals elk log zonder
het eerst uit te pakken. Er wordt maximaal 16 MB van getoond; bij een groter log
zijn dat de laatste 16 MB, de nieuwste regels. Elk ander `.gz`-bestand opent ook
uitgepakt en alleen-lezen. Volgen is niet beschikbaar voor een gecomprimeerd log,
omdat het niet meer groeit. Archieven met meerdere bestanden (`.tar.gz`, `.zip`)
openen niet op deze manier.

Een bestand met platte tekst waarvan de naam het niet uitmaakt, zoals `server.out`,
`worker.err`, of een bestand zonder extensie (zoals het meeste in `/var/log`), wordt
op inhoud gecontroleerd: het opent als log wanneer genoeg van de eerste regels een
niveau bevatten of met een tijdstempel beginnen.

Voor al het andere toont **Log: Weergeven als log** (`log.viewAsLog`) het huidige
bestand als log. Het is een schakelaar: voer het opnieuw uit om terug te gaan naar
de gewone weergave. Editora onthoudt de keuze voor dat bestand, ook wanneer je
het uitzet voor een bestand dat op inhoud werd herkend.

## Kleuring per ernstniveau

Regels krijgen een kleur per niveau (ERROR / WARN / INFO / DEBUG / TRACE, waarbij
FATAL wordt getekend zoals ERROR), zowel in de regel zelf als
met een **balk langs de linkerrand** die ook bij enorme logs werkt. De gangbare
formaten worden herkend: Logback / Log4j, `java.util.logging`, syslog, nginx,
gestructureerd / JSON, zerolog en toegangslogs.

Ook herkend worden:

- De **.NET-consolelogger** (`trce:`, `dbug:`, `info:`, `warn:`, `fail:`,
  `crit:`).
- Een **niveau in kleine letters na een tijdstempel** (`2026-10-06T12:00:00Z error …`).
- **syslog-regels met een niveauvoorvoegsel in het bericht** (`… sshd[123]: error: …`).
- **klog** (Kubernetes), waar het niveau de eerste letter van de regel is
  (`E1006 12:00:00.000000 …`).
- **Numerieke niveaus van pino / bunyan** (`"level":50`).
- Een **JSON-niveausleutel ergens in de regel** (`level`, `lvl`, `severity`,
  `levelname`), omdat de sleutels van een JSON-record in elke volgorde kunnen staan.
- **Toegangslogs** op statuscode: 5xx als fout, 4xx als waarschuwing.

Binnen een regel krijgen de onderdelen een eigen kleur: het tijdstempel, het niveau,
het proces-id van Spring Boot en `---`, een thread tussen haken, de logger, de
exceptieklassen die een bericht noemt, `Caused by:`, en een stackframe met zijn
locatie `File.java:12`. De consoles Uitvoeren en Uitvoer kleuren programma-uitvoer
op dezelfde manier en filteren die met dezelfde balk (zie
[Programma's uitvoeren](/docs/run-debug)).

Buiten die posities moet een niveauwoord in hoofdletters staan, zodat het woord
"error" in een bericht geen INFO-regel herkleurt. Een regel zonder niveau, zoals
een frame van een stacktrace, hoort bij het record erboven en krijgt de kleur van
dat record.

### Waarschuwingen en fouten op de schuifbalk

Een dunne strook over de schuifbalk markeert elke WARN-regel in amber en elke
ERROR- of FATAL-regel in rood, met het hele log uitgezet over de hoogte, zodat je
ziet waar de problemen zitten zonder te scrollen. Beweeg de muis over een markering
om de regel te lezen, en klik erop om erheen te gaan. Wanneer er een filter aan
staat, markeert de strook de regels die het filter heeft behouden. Een stacktrace
wordt één keer gemarkeerd, op de eerste regel van zijn record.

## De logbalk

De logmodus voegt boven de tekst een balk toe met deze bedieningselementen, allemaal
bereikbaar met Tab:

- Een knop **Volgen** met label.
- Een **niveaulijst**: *Alle niveaus*, *Trace en hoger*, *Debug en hoger*, *Info en hoger*,
  *Warn en hoger*, *Error en hoger* en *Alleen Fatal*.
- Een **filterveld** voor de records die je wilt tonen.
- Een **verbergveld** voor de records die je wilt verbergen.
- **Aa**, waarmee beide velden hoofdlettergevoelig zoeken.

Zolang er een filter aan staat, toont de balk hoeveel van het log zichtbaar is,
bijvoorbeeld *65 van 185 regels*. **Log: Focus op filter** (`log.focusFilter`) zet
het toetsenbord in het filterveld, en Escape brengt je terug naar het log. Zolang
het toetsenbord in de balk staat, zet de toets van Zoeken voor Hoofdlettergevoelig
**Aa** aan en uit.

De balk en de opdrachten in het palet tonen dezelfde toestand: een niveau of patroon
dat je instelt met **Log: Filteren op niveau**, **Log: Filteren op patroon** of **Log: Overeenkomende records verbergen**
verschijnt in de balk.

## Volgen en grote logs

- **Volgen** (`tail -f`): de knop Volgen in de logbalk streamt nieuwe regels
  terwijl het bestand groeit en scrolt automatisch naar beneden. Hij blijft
  streamen, ook als de buffer alleen-lezen is.
- **Openen aan het einde**: heel grote logs openen alleen-lezen aan het einde, zodat
  je niet wacht tot een bestand van meerdere gigabytes vanaf het begin is geladen.

Logs openen standaard in de **Weergavemodus** (alleen-lezen, met een balk
*Bewerken inschakelen*), omdat ze om te lezen zijn.

### Wat Volgen doet terwijl je leest

Nieuwe regels worden toegevoegd zonder de cursor te verplaatsen of je selectie op
te heffen. De weergave blijft alleen aan het einde vastgezet zolang je aan het
einde bent; scrol omhoog om te lezen en de weergave blijft waar je bent. Volgen
pauzeren en weer aanzetten gaat verder waar het stopte, zodat regels die in de
tussentijd zijn geschreven niet worden overgeslagen.

Een log dat wordt gevolgd, roept de melding "Bestand gewijzigd op schijf" niet op,
en gevolgde regels worden niet als bewerkingen vastgelegd: het tabblad wordt niet
niet-opgeslagen en Ongedaan maken verwijdert ze niet.

Volgen is alleen beschikbaar voor lokale bestanden.

### Rotatie

Volgen gaat door over logrotatie heen. Wanneer het bestand wordt hernoemd of
afgekapt, wacht Volgen zolang het bestand ontbreekt, leest dan het nieuwe bestand
vanaf het begin en toont het in plaats van het oude. De statusbalk meldt dat het
log is geroteerd.

Als je niet-opgeslagen bewerkingen in het log hebt getypt, vervangt een rotatie die
niet. Volgen stopt in plaats daarvan, met een melding dat het is gestopt om je
bewerkingen te behouden.

### De volglimiet van 12 MB

Om het geheugen te begrenzen, voegt Volgen maximaal **12 MB** toe aan wat het
tabblad bevatte toen Volgen begon. De limiet telt alleen wat Volgen toevoegt, dus
een groot log dat al open was, houdt zijn begin. Zodra de toegevoegde tekst de
limiet passeert, worden de oudste regels weggelaten en vermeldt de logbalk
*oudere regels weggelaten*.

Een tabblad waaruit regels zijn weggelaten, bevat alleen het einde van het log,
dus Editora weigert het op te slaan: opslaan zou het bestand op schijf inkorten.

## Live logs van andere plekken

**Log: Logstream openen…** (`log.openStream`) toont een log dat een opdracht
afdrukt terwijl het groeit, in een nieuw alleen-lezen tabblad met de niveaukleuren,
filters en Volgen van de logviewer. Kies waar het vandaan komt:

| Bron | Wat er draait | Wat je typt |
| --- | --- | --- |
| Container… | `docker logs -f --tail 1000` (of de containerengine die in Instellingen is ingesteld) | een draaiende container, gekozen uit een lijst |
| Kubernetes… | `kubectl logs -f --tail=1000` | `pod/name`, `deploy/api -n shop` |
| systemd-unit… | `journalctl -f -n 1000 -o short-iso -u` | `nginx` |
| Bestand via SSH… | `ssh host tail -n 1000 -F path` | `user@host:/var/log/app.log` |
| Opdracht… | de opdracht die je typt | `docker compose logs -f api` |

Elke bron begint met de laatste 1000 regels. Een opdracht en een systemd-unit
draaien waar de tools van het project draaien, dat is de server bij een extern
project; de andere draaien op deze computer. Bestand via SSH gebruikt de `ssh` van
je systeem met
`BatchMode=yes`, dus het heeft een sleutel of agent nodig, geen wachtwoord.

Volgen uitzetten pauzeert het tabblad: de opdracht blijft draaien en de nieuwe
regels wachten (tot 12 MB) totdat je weer volgt. Het tabblad sluiten stopt de
opdracht. Wanneer de opdracht eindigt, meldt de statusbalk dat, met de exitcode.

## Samenvatting van een log

**Log: Samenvatten** (`log.summarize`) opent een Markdown-rapport van het actieve log
in een nieuw tabblad, over het hele log, ook als er een filter aan staat:

- Hoeveel regels en records het heeft, en welke tijd het beslaat.
- Hoeveel records er op elk niveau zijn.
- Records in de tijd: één rij per interval (van een seconde tot een dag, zo gekozen
  dat er hoogstens 40 rijen zijn), met hoeveel ervan waarschuwingen of fouten
  waren, en een balk om de pieken in één oogopslag te zien.
- De berichten die het vaakst terugkomen, geteld op hun *sjabloon*: de regel zonder
  tijdstempel en met getallen, hex-id's, UUID's en waarden tussen aanhalingstekens
  gemaskeerd, zodat `user 41 timed out after 3000 ms` en `user 7 timed out after 2500 ms`
  als één tellen. Bij elk staat de regel waarop het voor het eerst voorkomt.
- De langste stiltes: de grootste gaten tussen een regel met tijdstip en de
  volgende, met hun regelnummers.

Het rapport is een gewoon Markdown-bestand: bekijk het in het voorbeeld, bewerk
het, of sla het op om het te bewaren.

![app.log.1 samenvatting.md in de modus Voorbeeld naast het tabblad van het log zelf: een tabel met 20 regels, 9 records, het eerste en laatste tijdstip en een periode van 1 min 58 s, daarna een tabel Niveaus die FATAL-, ERROR-, WARN- en INFO-records telt](/screenshots/docs/log-summary.png "Log: Samenvatten op een kort applicatielog.")

## Logs samenvoegen

**Log: Logs samenvoegen…** (`log.mergeLogs`) opent twee of meer logbestanden als
één, alleen-lezen, met hun records in de volgorde waarin ze zijn geschreven: het
log van een API en dat van zijn database, of dezelfde service op twee machines.
Elke regel heeft aan de rechterrand een strook in de kleur van zijn bestand, met
de naam van het bestand ernaast.

Editora plaatst records op hun tijdstempel (zie **Tijden** hieronder), zodat een
stacktrace bij de regel blijft die hem heeft gelogd. Elk bestand houdt zijn eigen
volgorde: een regel die een thread iets te laat schreef, wordt niet vóór de regels
erboven gezet. Wanneer twee records hetzelfde tijdstip hebben, komt het eerst
gekozen bestand eerst. Regels boven het eerste tijdstempel van een bestand hebben
geen tijdstip en komen bovenaan. Een gecomprimeerd log (`.gz`) wordt uitgepakt
gelezen, en van een groot bestand worden de laatste 16 MB gebruikt.

Het samengevoegde tabblad filtert, doorzoekt en loopt door problemen zoals elk log.

## Live filteren

Filter terwijl je typt op een **minimumniveau**, een patroon voor records om te
**tonen** en een patroon voor records om te **verbergen**. Elk patroon is een
reguliere expressie, of een letterlijke deeltekenreeks als het geen geldige is.
Een stacktrace erft het niveau van zijn record, zodat een exceptie zichtbaar
blijft wanneer je filtert op `WARN` en hoger.

Patronen negeren hoofdletters, tenzij **Aa** aan staat. Wanneer een patroon geen
geldige reguliere expressie is, krijgt het veld een amberkleurige rand en zegt de
tooltip dat het als platte tekst wordt vergeleken. Om meerdere dingen te tonen of
te verbergen, zet je ze in één patroon met `|`: `timeout|refused`.

Zolang een filter records toont op een patroon, worden de overeenkomsten in de
zichtbare regels gemarkeerd, zoals Zoeken zijn overeenkomsten markeert.

Elk log houdt zijn minimumniveau en patronen: wanneer je het opnieuw opent, in deze
sessie of de volgende, opent het gefilterd zoals je het achterliet. Wis het filter
en het opent weer volledig.

### Filteren per record

Een filter behoudt of verbergt hele **records**, geen losse regels. Een record is
een regel met een niveau plus de regels zonder niveau erna, zoals een stacktrace.

- Het minimumniveau behoudt een record wanneer de eerste regel op of boven het niveau zit.
- Een patroon dat met **een willekeurige regel** van een record overeenkomt, toont
  het hele record. Een overeenkomst binnen een stacktrace haalt de regel mee die
  zegt wat er misging, en een gevonden ERROR-regel houdt zijn stacktrace.

Het verbergpatroon werkt ook op records:

- Wanneer de **eerste regel** van een record overeenkomt, wordt het hele record
  verborgen, stacktrace en al. `HealthCheck` verbergt de records van de health check.
- Elke **andere regel** die overeenkomt, wordt afzonderlijk verborgen. `at org.springframework`
  maakt een stacktrace korter en laat de fout staan waar hij bij hoort.
- Verbergen wint: een record dat met beide patronen overeenkomt, wordt verborgen.

Een record wordt beoordeeld op zijn eerste regel, niet op een regel verderop, zodat
een gevolgd log een nieuw record kan tonen zodra het binnenkomt.

### Een patroon dat te lang duurt

Sommige patronen, zoals `(a+)+$` of `(.*a){20}`, kunnen minuten duren op een regel
waarmee ze bijna overeenkomen. Editora stopt na 50 ms met het vergelijken van een
regel en telt die als niet-overeenkomend. Na drie zulke regels stopt het met het
patroon, en de balk meldt *patroon te traag op sommige regels*. Wijzig het patroon
om weer te filteren.

Gefilterde regels behouden hun echte regelnummers in de marge, en een filter
toepassen of wissen houdt je op de regel waar je was. Filteren werkt samen met
Volgen: nieuwe records worden gefilterd terwijl ze binnenkomen.

## Tijden

Editora leest uit het tijdstempel het tijdstip waarop elke regel is geschreven:
ISO- en Logback-datums (`2026-11-24 10:05:30,123`, `2026-11-24T10:05:30Z`), die van Tomcat
`24-Nov-2026 10:05:30.123`, die van syslog `Nov 24 10:05:30`, die van klog
`I1124 10:05:30.000000`, die van een toegangslog `[24/Nov/2026:10:05:30 +0000]`, en de
`time`, `timestamp` of `ts` van een JSON-regel, als tekst of als epochgetal. Een regel
zonder tijdstempel, zoals een frame van een stacktrace, is geschreven op het tijdstip
van de regel erboven. Een tijdstip zonder zone ligt in de zone van je computer, en een
syslog-datum zonder jaar valt in het huidige jaar.

- **Log: Ga naar tijdstip…** vraagt om een tijdstip en gaat naar de eerste regel die
  toen of later is geschreven. Typ een tijd van de dag (`10:05`, `10:05:30.250`), die
  op de datum van de cursorregel valt, of een volledige datum en tijd.
- **Log: Filteren op tijd…** toont alleen de records die tussen twee tijdstippen zijn geschreven:
  `10:05 - 10:20`, `2026-11-24 22:00 .. 2026-11-25 02:00`. Laat een kant leeg
  voor geen limiet (`10:05 ..`). Het einde omvat alles wat het noemt, dus `10:20`
  loopt tot 10:20:59. De logbalk toont het bereik naast het aantal regels.
- **Log: Tonen vanaf cursorregel** en **Log: Tonen tot cursorregel** zetten één kant
  van het bereik op het tijdstip van de regel bij de cursor.
- **Log: Tijdsbereik wissen** verwijdert het bereik en houdt de rest van het filter;
  **Log: Filter wissen** verwijdert alles.

Het tijdsbereik werkt samen met het minimumniveau en de patronen: een record moet
door alle filters komen. Regels boven het eerste tijdstempel hebben geen tijdstip,
dus een bereik verbergt ze.

## Opdrachten

In een log lopen **Volgend probleem** en **Vorig probleem** door de regels op
waarschuwingsniveau of hoger, omdat een log geen taalserver heeft die problemen meldt.
De toetsen zijn F8 en Shift+F8, F2 en Shift+F2 in de IntelliJ-sneltoetsenschema's, en
`M-g M-n` en `M-g M-p` in Emacs.

| Actie | Opdracht | Standaardtoets |
| --- | --- | --- |
| Volgen in-/uitschakelen (tail -f) | `log.toggleFollow` | Ctrl+Alt+Shift+L (macOS: ⌥⌘⇧L; Emacs: `C-c C-l t`) |
| Focus op het filterveld | `log.focusFilter` | Ctrl+Alt+Shift+F (macOS: ⌥⌘⇧F; Emacs: `C-c C-l f`) |
| Filteren op niveau | `log.setLevelFilter` | |
| Filteren op patroon | `log.setRegexFilter` | |
| Records verbergen die met een patroon overeenkomen | `log.setHideFilter` | |
| Het filter wissen | `log.clearFilter` | |
| Naar de eerste regel op een tijdstip gaan | `log.goToTime` | |
| Filteren op tijdsbereik | `log.setTimeRange` | |
| Tonen vanaf / tot het tijdstip van de cursorregel | `log.showFromCaret` / `log.showUpToCaret` | |
| Het tijdsbereik wissen | `log.clearTimeRange` | |
| Een live log openen van een container, pod, unit, SSH of een opdracht | `log.openStream` | |
| Het log samenvatten (niveaus, in de tijd, herhaalde berichten, stiltes) | `log.summarize` | |
| Meerdere logs op tijd samenvoegen tot één | `log.mergeLogs` | |
| Volgende / vorige regel op waarschuwingsniveau of hoger (**Log: Volgende waarschuwing of fout**, **Log: Vorige waarschuwing of fout**) | `log.nextError` / `log.previousError` | Volgend / Vorig probleem |
| Het bestand als log tonen, of daarmee stoppen (schakelaar) | `log.viewAsLog` | |
| De functie in-/uitschakelen | `view.toggleLogViewer` | |
