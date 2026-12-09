---
title: Live Collab
description: "Bewerk hetzelfde project in realtime met anderen, ieder in een eigen Editora, met hun cursors, namen en taalfuncties — geen account en geen server van ons."
source: f4feeb5c2ce2
---

Met Live Collab kunnen meerdere mensen tegelijk dezelfde bestanden bewerken, ieder
in een eigen exemplaar van Editora op de eigen computer. Iedereen ziet de cursors en
selecties van de anderen in hun kleur, met hun naam, en wat ze net hebben getypt,
blijft even getint.

Eén persoon **host**: diens project en bestanden zijn degene die worden bewerkt,
opgeslagen op diens schijf. De anderen **nemen deel** met een uitnodigingslink en een
SSH-sleutel. Er is geen Editora-account en geen Editora-server: de gasten maken
rechtstreeks verbinding met de host, of via een SSH-host waarop jullie allemaal kunnen
inloggen, en de verbinding is end-to-end versleuteld.

| Actie | Opdracht |
| --- | --- |
| Het project van dit venster delen | `collab.shareProject` |
| Het project delen via een SSH-host | `collab.shareProjectSsh` |
| Alleen het actieve bestand delen | `collab.share` |
| Een nieuwe uitnodiging kopiëren | `collab.copyInvite` |
| Deelnemen | `collab.join` |
| Stoppen met delen, of vertrekken | `collab.stop` |
| Het toolvenster Live Collab | `tool.collaboration` |

## Hosten

Open het project en voer **Live Collab: project delen** uit. Editora begint te
luisteren en kopieert een uitnodigingslink naar het klembord; stuur die naar één gast.
Elke link is geldig voor één persoon, één keer, tien minuten lang: **Uitnodiging
kopiëren** maakt een nieuwe.

Als er een gast aankomt, vraagt Editora je of je diegene wilt binnenlaten: als
**bewerker**, als **kijker** die alleen meekijkt, of helemaal niet. Het toont de naam
die de gast opgaf en de vingerafdruk van diens SSH-sleutel, en kan de sleutel
onthouden zodat dezelfde persoon de volgende keer zonder vragen binnenkomt. Een gast
wacht drie minuten op je antwoord; daarna sluit de vraag, en er laat antwoorden laat
niemand binnen. Een naam met regeleinden of andere stuurtekens wordt opgeschoond, en
een naam met de `·` van de naam van een AI-agent verliest die, zodat geen gast zich
kan voordoen als iemands agent.

De gasten bereiken je computer op het adres in de uitnodiging: op hetzelfde netwerk,
via een VPN of Tailscale, of via een SSH-host (zie hieronder). Editora kiest het
lokale adres van het netwerk waarlangs je computer het internet bereikt, en slaat
bridges van containers en virtuele machines over (`docker0`, `virbr0`,
`vboxnet0`…); Instellingen → Live Collab stelt een ander adres in, en de poort.

### Wat gasten kunnen zien

Gasten bladeren in het toolvenster Live Collab door de mappen van je project en
openen daar bestanden. Ze zien nooit:

- wat Git negeert (je bestanden `.gitignore`, ook geneste, en
  `node_modules`),
- `.git`, bestanden `.env` en `.env.*`, mappen `.ssh` en `.gnupg`,
- sleutels, inloggegevens en versleutelde bestanden,
- links, en niets buiten het project, in welke schrijfwijze ook (een ander
  hoofdlettergebruik op macOS en Windows bereikt hetzelfde bestand, en wordt
  gecontroleerd als het bestand op schijf).

Een bestand dat een gast opent, opent aan jouw kant als achtergrondtabblad, dat weer
sluit als geen gast het bestand nog open heeft (of je stopt met delen), tenzij je ernaar
hebt gekeken of het niet-opgeslagen wijzigingen heeft. Een gast kan tot 64 bestanden
tegelijk open hebben. Opslaan doe jij:
**Opslaan** op het tabblad van een gast vraagt jou om op te slaan, met jouw
instellingen (codering, regeleinden, formatteren bij opslaan), en het tabblad van de
gast toont wanneer jouw exemplaar niet-opgeslagen wijzigingen heeft. Het tabblad van
een bestand aan jouw kant sluiten beëindigt de kopieën van dat bestand bij de gasten.

Een gast kan geen bestand opslaan dat bij het opslaan code op jouw computer uitvoert:
buildscripts en wrappers (`build.gradle`, `settings.gradle`, `pom.xml`,
`package.json`, `Cargo.toml`, `build.rs`, `Makefile`, `*.sbt`…) en de bestanden in
`.editora/`, `.vscode/` en `.mvn/`. Bewerkers kunnen ze nog steeds wijzigen; de
bewerkingen blijven in jouw niet-opgeslagen exemplaar, de statusbalk vertelt je wie
erom vroeg, en jij controleert ze en slaat ze zelf op.

### Via een SSH-host

Als je gasten je computer niet kunnen bereiken, voer je **Live Collab: project delen
via SSH-host…** uit en geef je een SSH-host op waarop jij en zij allemaal kunnen
inloggen: `host`, `user@host:port`, of een `Host` uit je `~/.ssh/config`. Editora logt
in zoals het dat doet voor [externe bestanden](/docs/remote) en stuurt een poort op die
host door naar je sessie; de uitnodiging noemt de host. Elke gast logt daar in met een
eigen account.

Er wordt niets op die computer geïnstalleerd en er wordt geen poort naar het netwerk
geopend. De SSH-host ziet alleen versleuteld verkeer, en kan zich niet voor jou
uitgeven: de uitnodiging legt het certificaat van je sessie vast. De host moet
TCP-forwarding toestaan, zoals OpenSSH standaard doet. Als je SSH-verbinding wegvalt,
logt Editora opnieuw in en houdt het dezelfde poort, zodat uitnodigingen die je al hebt
verstuurd blijven werken.

## Deelnemen

Kopieer de uitnodigingslink, voer **Live Collab: Deelnemen** uit, en controleer de
link, je naam en de SSH-sleutel waarmee je bewijst wie je bent (uit je SSH-agent of
`~/.ssh`). Zodra de host je binnenlaat, toont het toolvenster Live Collab de bestanden
van het project; open ze daar (`Enter`, een dubbelklik, of rechtermuisknop ▸ Openen).

Je tabbladen zijn kopieën: de bestanden blijven op de computer van de host.
Aanvullen, hover, ga naar definitie, verwijzingen, de outline, samenvouwen, semantische
markering, inlay-hints en de problemen komen allemaal van de taalserver van de
**host**, alsof het project van jou was. Wat bestanden zou wijzigen die de host je niet
heeft laten zien — hernoemen, snelle oplossingen, formatteren — wordt gasten niet
aangeboden. Ga naar definitie in een bibliotheek opent de broncode ervan alleen-lezen:
alleen een bronbestand in een
dependency- of toolchainmap (`node_modules`, `~/.m2`, `~/.gradle`,
`~/.cargo`, `site-packages`…), nooit een bestand dat je share verbergt en nooit een
bestand met inloggegevens zoals `gradle.properties` of `settings.xml`.

Als je verbinding wegvalt, probeert Editora twee minuten lang opnieuw te verbinden en
neemt het elk bestand dat je open had weer over, zonder dat er iets verloren gaat.

## Wie is waar

Het toolvenster Live Collab toont iedereen in de sessie, het bestand waarin ieder zit,
en ieders rol. Gedeelde tabbladen, en bestanden in de boom van een project waaraan je
deelneemt, hebben een stip in de kleur van elke persoon die er is.

- **Volgen** (Follow) opent het bestand waarin iemand zit en houdt diens cursor in
  beeld. Typen of klikken in de editor stopt het volgen.
- **Verwijderen** (Remove, alleen voor de host) verbreekt de verbinding met een gast,
  die zonder nieuwe uitnodiging niet opnieuw verbinding kan maken; Editora vraagt het
  eerst. Een gast van wie de verbinding is weggevallen, staat in de lijst als **maakt
  opnieuw verbinding**, en kan ook worden verwijderd.
- **Stoppen met delen** beëindigt de sessie voor iedereen; **Verlaten** beëindigt haar
  voor jou.

## AI-agents

Een AI-agent die via jouw Editora werkt — Claude Code of een andere client van de
[MCP-server van Editora](/docs/mcp), of het Agent-paneel — neemt deel aan de sessie als
een eigen deelnemer. Als hij een gedeeld bestand bewerkt, ziet iedereen zijn tekst
getint in zijn eigen kleur, zijn cursor met zijn naam, zoals
**Claude Code · Hana**, en een rij voor hem in het toolvenster Live Collab die zegt
van wie de agent is. Je kunt hem volgen zoals iedereen.

Een agent is altijd genoemd naar de persoon via wiens Editora hij werkt, zodat hij
zich niet als iemand anders kan voordoen. Hij verlaat de sessie als die persoon dat
doet, en hij heeft geen eigen knop Verwijderen: de persoon verwijderen verwijdert diens
agents. De agent van een gast kan alleen bewerken als de gast bewerker is, geen kijker.

## Instellingen

Instellingen → Live Collab:

- **Uw naam**: wat de anderen zien. Leeg gebruikt je auteursnaam.
- **SSH-sleutel om deel te nemen**: de sleutel die Live Collab: Deelnemen eerst selecteert.
- **Poort** en **Luisteren op**: waar je sessie luistert als je host (`0`:
  elke vrije poort; leeg: elke netwerkinterface).
- **Adres in uitnodigingen**: het adres dat gasten gebruiken om je te bereiken, als
  dat niet je eerste lokale adres is (een VPN- of Tailscale-adres, bijvoorbeeld).
- **Naamlabels** en **Nieuwe tekst van anderen**: hoe lang een naam boven iemands
  cursor blijft staan nadat die hem verplaatste, en hoe lang wat iemand typte getint
  blijft.

## Beperkingen

- De sessie eindigt als de host vertrekt; de hostrol kan niet worden overgedragen.
- Alleen een project op de eigen computer van de host kan worden gedeeld, niet een
  project dat via SFTP is geopend.
- Een bestand waarvan de tekst meer dan 16 MB beslaat, wordt niet gedeeld. Een gedeeld
  bestand dat groter wordt dan wat één bericht kan dragen (32 MB, bijvoorbeeld door
  een enorme plakactie aan de kant van de host), beëindigt de kopieën ervan bij de gasten.
- Gasten kunnen de builds, tests, debugsessies of terminals van de host niet starten.
- Een **bewerker** toelaten betekent dat je diegene vertrouwt met code die op jouw
  computer draait, zoals je iemand zou vertrouwen die naar je repository kan pushen:
  een bewerker kan elk gedeeld bronbestand wijzigen, en wat hij wijzigt, draait als jij
  het bouwt, test of uitvoert. Bestanden met build- en uitvoerinstellingen hebben jouw
  opslag nodig (zie hierboven), maar controleer wat een bewerker heeft gewijzigd voordat
  je iets uitvoert. Laat mensen die je niet zo ver vertrouwt toe als kijkers.
