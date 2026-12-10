---
title: Externe bestanden (SFTP)
description: "Bewerk bestanden op een SSH-host, en voer daar Git, builds, taalservers en debuggers uit, in een container of in WSL."
source: 7f8a20a4bcd7
---

Editora kan bestanden op een externe host bewerken via **SSH/SFTP**. Een externe
map opent als project in een eigen venster, en van daaruit werken bewerken,
syntaxiskleuring, zoeken, bladwijzers, notities en voorbeelden allemaal over de
lijn. Opslaan schrijft direct terug, zonder dialoogvenster wanneer de kopie op
de server ongewijzigd is. Als die is veranderd sinds je het bestand opende of
voor het laatst opsloeg, vraagt Editora het eerst voordat het hem overschrijft.

Op een host die je opdrachten laat uitvoeren, draaien de tools die Editora
aanstuurt **op die host**, via dezelfde SSH-verbinding: Git en `gh`, ripgrep,
builds, tests en Uitvoeren, [externe tools](/docs/external-tools), taalservers,
debuggers, en het volgen van wijzigingen van buitenaf. Zie
[Wat op afstand werkt, en wat niet](#what-works-remotely-and-what-doesnt).

Een project op deze machine kan zijn tools ook elders laten draaien, terwijl je
de bestanden hier bewerkt: in een Docker- of Podman-container waarin de map is
gekoppeld (zie [Tools in een container](#tools-in-a-container)), of, op Windows,
in de WSL-distributie waarin de map staat (zie
[Tools in WSL (Windows)](#tools-in-wsl-windows)).

Of het project blijft op deze machine en alleen de programma's ervan draaien op
een host: een [deployment](/docs/deployments) kopieert vóór elke run wat er is
veranderd naar een map daar, en voert het programma in die kopie uit, bouwt en
debugt het daar.

## Verbinden

| Actie | Opdracht |
| --- | --- |
| Verbinden met een host | `remote.connect` |
| Opgeslagen verbindingen beheren | `remote.manageConnections` |
| Een extern bestand openen via URI | `remote.openFile` |
| Verbinding verbreken | `remote.disconnect` |

![Het dialoogvenster Verbinden met SFTP boven de editor, met de velden Host, Poort, Gebruiker, Authenticatie, Sleutelbestand, Geheim en Pad](/screenshots/docs/remote-connect.png "Verbinden met een host via SFTP.")

`remote.connect` (*Extern: Verbinden met SFTP…*) opent een formulier voor host,
poort, gebruiker, de aanmeldmethode, en de map die moet openen (leeg is de
homemap). Het formulier heeft geen wachtwoordveld: een wachtwoord, de
wachtwoordzin van een sleutel of een 2FA-code wordt gevraagd terwijl de
aanmelding loopt, wanneer de server of de sleutel die nodig heeft (zie
[Authenticatie](#authentication)). Als het lukt, opent de externe map als
[project in een eigen venster](#remote-folders-as-projects), met het toolvenster
Project dat de boom ervan toont. Het venster van waaruit je verbinding maakte,
blijft zoals het was. Met projecten uitgeschakeld (Instellingen → Werkruimte)
wordt de map in plaats daarvan gekoppeld als de projectboom van het huidige
venster. Verbindingen worden onthouden in
`connections.json`.

### Hosts uit je SSH-config

Wanneer `~/.ssh/config` hosts noemt, heeft het formulier een knop **Uit
ssh-config** die ze toont: elke afzonderlijke hostnaam van een `Host`-regel, in
de volgorde van het bestand (patronen zoals `*.example.com` worden weggelaten).
Kies er een, of typ een naam die de config kent, en het formulier toont onder de
velden wat de config erover zegt, als
`From ~/.ssh/config: HostName … · ProxyJump … · IdentityFile …`, en vult de
**Gebruiker** en **Poort** ervan in, tot je zelf in die velden typt.

De aanmelding volgt de config dan zoals `ssh` dat doet:

- **HostName**, **Port** en **User** bepalen waarheen ze gaat en als wie.
- **ProxyJump** verbindt eerst via de jumphost. De sleutel van de jumphost wordt
  ook gecontroleerd met `known_hosts`, en er wordt op dezelfde manier naar
  gevraagd als hij nieuw is.
- **IdentityFile**-sleutels worden aangeboden door een automatische aanmelding,
  vóór de standaardsleutels; **IdentitiesOnly yes** laat de standaardsleutels
  weg.
- **IdentityAgent** kiest de [SSH-agent](#ssh-agent).
- **Include**-regels worden gevolgd, globs ook (`Include conf.d/*`, ook op
  Windows). Een relatieve naam valt onder `~/.ssh`, en de bestanden van een glob
  worden in naamvolgorde gelezen.

`Match`-secties worden overgeslagen, omdat Editora hun voorwaarden niet kan
evalueren, en de rest van het bestand wordt gelezen; opties die alleen in een
`Match`-sectie staan, gelden niet. `ProxyCommand` wordt niet ondersteund. Een
config die helemaal niet kan worden gelezen, wordt genegeerd, en het verbinden
gaat door alsof er geen was. Het bestand, en elk bestand dat het insluit, wordt
opnieuw gelezen wanneer het verandert.

![Het formulier Verbinden met SFTP boven shelf.py: Host staging gekozen uit het menu Uit ssh-config, Poort 2222 en Gebruiker ada ingevuld uit de config, aanmelding Automatisch (zoals ssh), Pad /srv/shelf, en onder de velden de regel From ~/.ssh/config: HostName staging.example.com · IdentityFile /home/ada/.ssh/id_ed25519](/screenshots/docs/remote-ssh-config.png "Een host uit ~/.ssh/config: het formulier toont wat de config erover zegt.")

### Wanneer verbinden mislukt

Een verbinding die mislukt, zegt waarom, in een dialoogvenster met advies en het
onderliggende bericht:

- De host **kon niet worden bereikt**: zo'n naam bestaat niet, er luistert niets
  op de poort, of er is geen route vanaf dit netwerk.
- De host **antwoordde niet op tijd**.
- **De hostsleutel van** de host **is gewijzigd**: zie
  [Verificatie van de hostsleutel](#host-key-verification).
- De host **accepteerde de aanmelding niet**: geen van de geprobeerde manieren
  werd geaccepteerd.

Al het andere toont **Kon geen verbinding maken met** de host, met het bericht
van de server. Een aanmeldvraag annuleren, of de sleutel van een nieuwe host
weigeren, zegt alleen **Aanmelden bij** de host **geannuleerd** in de
statusbalk.

**Verbinding verbreken** sluit elke verbinding van het venster, niet alleen de
gekoppelde, en sluit de SSH-verbinding zelf in plaats van alleen het
bestandskanaal ervan. Wanneer externe tabs niet-opgeslagen wijzigingen hebben,
noemt het ze en vraagt het eerst; hun tabs blijven open maar kunnen niet worden
opgeslagen tot je opnieuw verbinding maakt.

## Externe mappen als projecten

Een externe map is een project net als een lokale: ze staat met je andere
projecten in de projectwisselaar (`project.switch`), en ze heeft een eigen
venster, eigen opgeslagen tabs en indeling, en een eigen
[vertrouwen](/docs/trusted-folders). Een map op een server en een lokale map met
hetzelfde pad worden apart vertrouwd.

Verbinden met een externe map vanuit een ander venster meldt één keer aan. Het
venster van het project neemt
de verbinding over waarmee je net bent aangemeld, dus een wachtwoord of
wachtwoordzin wordt één keer gevraagd, en een server die een eenmalige 2FA-code
wil, heeft er maar één nodig. Het venster sluiten van waaruit je verbinding
maakte, laat het venster van het project verbonden. Alleen wanneer het venster
van waaruit je verbinding maakte nog tabs open heeft op die host, houdt het zijn
verbinding, en meldt het venster van het project zich dan zelf aan.

Een extern project opnieuw openen, vanuit de projectwisselaar of wanneer Editora
bij het opstarten zijn vensters herstelt, opent het venster ervan en toont het
verbindingsformulier ingevuld voor de host, omdat je wachtwoord of wachtwoordzin
nooit wordt opgeslagen. Tot er verbinding is, toont het paneel Project **Niet
verbonden met** de host, met een knop **Opnieuw verbinden**. De tabs die je open
had, komen terug wanneer de verbinding terugkomt, met hun cursors.

Hetzelfde paneel verschijnt wanneer de verbinding verloren gaat en na
**Verbinding verbreken**. Editora vraagt de server elke 30 seconden of hij er nog
is en geeft het op na drie onbeantwoorde vragen, dus een netwerk dat de
verbinding stilletjes laat vallen, wordt in ongeveer anderhalve minuut opgemerkt
in plaats van wanneer de TCP-timeout van het systeem afgaat.

![Een projectvenster voor de externe map shelf: de projectboom toont de Python-bestanden, test_shelf.py is open in de editor met een wolkje op de tab, en de statusbalk toont SFTP en No Git](/screenshots/docs/remote-project.png "Een externe map geopend als project in een eigen venster.")

## Opgeslagen sites

Opgeslagen sites hebben drie plekken naast de kiezer in het palet:

- Een toolvenster **Externe sites** (`tool.remote`; `M-g r` in het Emacs-sneltoetsenschema) dat elke opgeslagen
  site toont, met Nieuw, Verbinden en Verwijderen.
- Een pagina **Instellingen → Extern** (`remote.settings`) om sites toe te
  voegen, te bewerken en te verwijderen: label, host, poort, gebruiker,
  authenticatiemethode en sleutelpad, en, onder **Deze host**, of de host
  [opdrachten mag uitvoeren](#allowing-a-host-to-run-commands) en welke
  toolopdrachten daar moeten worden gebruikt.
- Een snelverbindingslijst **Externe sites** op de [Welkomstpagina](/docs/workspace).

Een site kiezen opent het verbindingsformulier vooraf ingevuld. Een wachtwoord of
wachtwoordzin van een sleutel wordt gevraagd bij elke aanmelding die het nodig
heeft, en wordt nooit opgeslagen.

Op de pagina Instellingen wordt elk veld opgeslagen wanneer je het verlaat of op
Enter drukt; er is geen knop Opslaan. Een waarde die niet kan werken, maakt het
veld rood, met de reden in de tooltip, en de site houdt zijn laatste goede
waarden tot je het verbetert:
**Poort** neemt een getal van 1 tot 65535 (leeg betekent 22), **Host** neemt
alleen de naam of het adres van de server (geen spaties, geen `user@`, geen poort en geen `sftp://`),
en **Gebruiker** neemt geen spaties, `@` of `:`. Een **Sleutelbestand** geschreven als
`~/.ssh/...` wordt opgeslagen met je homemap ingevuld, en **Bladeren…** opent
in `~/.ssh`. Een sleutelbestand dat niet kan worden gelezen, krijgt een
waarschuwing maar blijft staan, omdat de sleutel op een schijf kan staan die nog
niet is gekoppeld. **Verbinden…** slaat op wat er is getypt en opent het
verbindingsformulier voor de geselecteerde site. **Verwijderen** vraagt eerst
**“*site*” verwijderen?**; Annuleren is de standaardknop.

## Authenticatie

De keuze **Authenticatie** in het formulier bepaalt wat de aanmelding mag
gebruiken:

- **Automatisch (zoals ssh)**, de standaard, meldt aan zoals `ssh` dat doet:
  eerst de sleutels die je [SSH-agent](#ssh-agent) heeft, dan de
  `IdentityFile`-sleutels die `~/.ssh/config` voor de host noemt, dan de
  standaardsleutels in `~/.ssh` die bestaan (`id_ed25519`, `id_ecdsa`, `id_rsa`, tenzij de config
  `IdentitiesOnly yes` zegt), en dan een wachtwoord of de eigen vragen van de
  server, als de server die aanbiedt.
- **Privésleutelbestand** biedt alleen die sleutel aan: geen agent en geen ander
  sleutelbestand. Een server die na de sleutel om een 2FA-code vraagt, krijgt
  zijn vragen nog steeds.
- **Wachtwoord** meldt aan met een wachtwoord en de eigen vragen van de server,
  en biedt helemaal geen sleutel aan.

Geheimen worden nooit opgeslagen, alleen de verbindingsgegevens (host,
gebruiker, laatste pad, en welke methode moet worden gebruikt). Een wachtwoord of
wachtwoordzin die je typt, wordt nooit naar schijf geschreven, en die en de
sleutels worden uit de SSH-sessie verwijderd zodra de aanmelding klaar is.

Sleutels van elk type dat `ssh-keygen` maakt werken, ed25519 (de standaard ervan)
inbegrepen, en een server die alleen een ed25519-hostsleutel aanbiedt ook.

### Vragen tijdens een aanmelding

Wat een aanmelding nodig heeft, wordt gevraagd in een dialoogvenster
**Inloggen**, op het moment dat de server of de sleutel het nodig heeft, zoals
`ssh` het in de terminal vraagt:

- **Wachtwoord voor** *gebruiker@host*, wanneer de server een wachtwoord wil.
- **Wachtwoordzin voor de sleutel** *bestand*, alleen wanneer een sleutel
  versleuteld blijkt te zijn en op het punt staat te worden gebruikt.
- De eigen vragen van de server, zoals een 2FA- of eenmalige code of een
  Duo-antwoord, in zijn eigen woorden, elk in een eigen veld. Een antwoord is
  verborgen terwijl je typt, tenzij de server zegt dat het mag worden getoond.

Een antwoord dat niet wordt geaccepteerd, wordt opnieuw gevraagd, en het
dialoogvenster zegt **Dat werd niet geaccepteerd. Probeer het opnieuw.** Alleen
dezelfde vraag die opnieuw wordt gesteld, telt als nieuwe poging: een server die
in rondes vraagt (een wachtwoord, dan een code) toont de vraag om de code als een
nieuwe. Een wachtwoord en de wachtwoordzin van elke sleutel krijgen drie
pogingen. Een wachtwoordzin annuleren slaat die sleutel over en de aanmelding gaat door met de volgende manier
om binnen te komen. Een wachtwoord of een vraag van de server annuleren beëindigt
de aanmelding, en alleen de statusbalk zegt dat. Een vraag die twee minuten
onbeantwoord blijft, telt als geannuleerd, en het dialoogvenster ervan sluit; de vraag over de hostsleutel doet hetzelfde. Een server die om een nieuw wachtwoord vraagt omdat het oude is verlopen,
wordt niet ondersteund: de aanmelding mislukt.

De tijd die je aan antwoorden besteedt, de vraag over de hostsleutel en het
aanraken van een beveiligingssleutel inbegrepen, telt niet mee voor de tijdslimiet
van de aanmelding, dus een code die je van een telefoon afleest, laat het
verbinden niet verlopen.

### SSH-agent

Een automatische aanmelding gebruikt de sleutels die je SSH-agent heeft, vóór
elk sleutelbestand:
`ssh-agent`, 1Password, Secretive, gpg-agent, of de OpenSSH-agent van Windows. Zo
meldt een sleutel op een beveiligingssleutel (FIDO) of een smartcard, of een die
in een wachtwoordbeheerder wordt bewaard, aan, en een sleutel die de agent heeft
ontgrendeld, heeft geen wachtwoordzin nodig. Wachten op het aanraken van een
beveiligingssleutel of de goedkeuring van een wachtwoordbeheerder laat de
aanmelding niet verlopen.

De agent wordt gevonden zoals `ssh` hem vindt:

1. De `IdentityAgent` van de host in `~/.ssh/config`, wanneer die er een noemt: een socketpad
   (het mag met `~` beginnen en `%d` gebruiken voor je homemap en `%u` voor
   je gebruikersnaam), `SSH_AUTH_SOCK`, of een variabele zoals `$MY_AGENT_SOCK`.
   `IdentityAgent none` zet de agent uit voor die host.
2. Anders `$SSH_AUTH_SOCK`.
3. Anders, op Windows, de pipe van de OpenSSH-agent
   (`\\.\pipe\openssh-ssh-agent`), die 1Password ook kan bedienen.

Een agent die niet draait, wordt stilletjes overgeslagen, en de aanmelding gaat
door met de sleutelbestanden. Wanneer een automatische aanmelding via een
`ProxyJump`-jumphost gaat,
meldt de jumphost zich ook met de agent aan. Aanmeldingen met
Privésleutelbestand en Wachtwoord vragen de agent nooit iets, en de agent wordt
nooit naar de server doorgestuurd.

## Verificatie van de hostsleutel

Editora verifieert de hostsleutel van de server met `~/.ssh/known_hosts`, het
standaardbestand dat `ssh` gebruikt, dus een host die je al in de terminal hebt
geaccepteerd, verbindt zonder vraag. Hostnamen worden vergeleken zoals `ssh` ze
vergelijkt, zonder op hoofdletters te letten, gehashte vermeldingen inbegrepen. Dat is het enige bestand dat wordt gelezen: een `UserKnownHostsFile`
in je SSH-config en het systeembrede `ssh_known_hosts` niet, dus een host
die alleen daar bekend is, vraagt het één keer. Een host waarmee je nog nooit
verbinding hebt gemaakt, toont zijn vingerafdruk en vraagt het je eerst
(**Onbekende hostsleutel**); **Verbinden** slaat de sleutel op in `known_hosts`, zodat je
het niet opnieuw wordt gevraagd, en weigeren beëindigt het verbinden met alleen
een opmerking in de statusbalk. Via een `ProxyJump` wordt de sleutel van de
jumphost op dezelfde manier gecontroleerd.

Een host waarvan de sleutel **is gewijzigd**, wordt meteen geweigerd, zonder een
knop om hem toch door te laten, omdat een gewijzigde sleutel eruitziet zoals een
poging tot imitatie eruitziet. De foutmelding zegt dat, en geeft de opdracht die
de oude vermelding verwijdert
(`ssh-keygen -R host`, of `ssh-keygen -R [host]:port` voor een andere poort dan
22) voor wanneer de server opnieuw is geïnstalleerd of de sleutel bewust is
vervangen.

![De vraag Onbekende hostsleutel: de echtheid van host staging.example.com kan niet worden vastgesteld, de vingerafdruk van de ssh-ed25519-sleutel, het advies die te vergelijken met die van de server voordat je verbinding maakt, en de knoppen Annuleren en Verbinden](/screenshots/docs/remote-host-key.png "De eerste verbinding met een host vraagt naar de sleutel ervan.")

## Wat op afstand werkt, en wat niet

De bestandsfuncties werken altijd op een externe map: bewerken, kleuring, zoeken
en vervangen, Zoeken in bestanden, bladwijzers, notities, voorbeelden, en PDF of
afdrukken. Recente bestanden houden externe bestanden en openen ze opnieuw zodra
de verbinding open is.

Alles wat een programma uitvoert, heeft toestemming van de host nodig om
opdrachten uit te voeren. Zodra een host die heeft, draaien die tools **op de
host**, als het account waarmee je bent aangemeld, elk op een eigen kanaal van
dezelfde SSH-verbinding. Er wordt daar niets geïnstalleerd.

### Een host opdrachten laten uitvoeren

De eerste keer dat je een map op een host opent, vraagt Editora één keer:
**Opdrachten uitvoeren op** de host? De vraag noemt de host en het account, en
zegt dat de Java-taalserver zijn index daar in `~/.cache/editora` bewaart.

- **Toestaan** wordt onthouden voor die host (gebruiker, host en poort), naast
  de opgeslagen sites.
- **Niet nu** wordt gerespecteerd tot je Editora herstart; de bestandsfuncties
  blijven werken.

Om de toestemming van een host in te trekken, open je **Instellingen → Extern**
(`remote.settings`), kies je de site, en vink je **Opdrachten op deze host
toestaan** uit onder **Deze host**. Daar kun je ook een host toestaan waarop je
Niet nu zei. Wijzigingen bereiken elk open venster meteen: Git, taalservers en
het volgen van wijzigingen van buitenaf starten of stoppen dienovereenkomstig.

Een site verwijderen op Instellingen → Extern biedt aan ook de toestemming van
de host te vergeten (**Vergeet ook dat Editora opdrachten mag uitvoeren op** de
host, aangevinkt), wanneer de host was toegestaan en geen andere opgeslagen site
hem gebruikt; opnieuw verbinden vraagt het dan eerst. Een site verwijderen uit
het toolvenster Externe sites, of dat vakje uitgevinkt laten, houdt het antwoord
en de toolopdrachten ervan, dus de site weer toevoegen vraagt het niet opnieuw
en verliest ze ook niet.

De schakelaar voor alle hosts is **Opdrachten op de externe host uitvoeren** op
Instellingen → Extern, onder de opgeslagen sites, ook **Extern: Opdrachten op de
host in-/uitschakelen**
(`remote.toggleExecution`). Hij staat standaard aan; uitgezet voert geen enkele
host iets uit, wat hij ook mocht, en de sectie **Deze host** van elke site is
grijs. Hem weer aanzetten met een externe map open
vraagt naar die host als die nog niet is toegestaan. Dezelfde schakelaar geldt
voor [containers](#tools-in-a-container) en [WSL-distributies](#tools-in-wsl-windows):
zolang hij uit staat, draaien de tools van een project op deze machine.

Wat de toestemming dekt, zijn de tools die Editora al aanstuurt, hieronder
opgesomd, en de [Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl),
die een shell op de host opent wanneer je daarom vraagt. Editora start geen
AI-agent op de host. Het schrijft op de host alleen
waar die tools schrijven, plus `~/.cache/editora` (de index van de
Java-taalserver, de java-debug-plug-in, en klassen die zijn gecompileerd om te
debuggen).

### Wat er op de host draait

| Functie | Op een host die opdrachten mag uitvoeren |
| --- | --- |
| [Git](/docs/git) | Status, wijzigingsbalken, log, blame, stagen (ook losse hunks), commit, branches, stashes, fetch / pull / push, clone en init, allemaal door de `git` van de host met de inloggegevens van de host. Automatisch fetchen werkt zoals voor een lokale repository. Blame gebruikt de `.git-blame-ignore-revs` van de repository, en de Git-acties van de projectboom op een geneste repository, submodule of worktree werken op die repository. |
| [GitHub](/docs/github) | De eigen `gh` van de host, daar aangemeld. Links openen in je lokale browser. |
| [Zoeken in bestanden](/docs/navigation#find-in-files) | De ripgrep van de host doorzoekt de map in één opdracht, wanneer *Ripgrep gebruiken wanneer beschikbaar* aan staat en de host `rg` heeft. Anders wordt elk bestand via SFTP gelezen. |
| Bestanden in [Overal zoeken](/docs/navigation#search-everywhere) | De host toont de bestanden van het project, en slaat genegeerde bestanden over zoals bij een lokaal project. Er zijn geen symbolen voor een extern project. |
| [Uitvoeren, builds en tests](/docs/run-debug#running-on-a-remote-host) | Uitvoeren op een bestand (een shellscript onder de interpreter die zijn shebang op de host noemt, een Python-script onder de venv van het project op de host), een hoofdklasse, configuraties voor script / make / npm, met uitvoer, invoer en Stoppen zoals lokaal; en builds en testruns voor Maven, Gradle, npm, Cargo en Go, met uitvoer en Stoppen (de console Uitvoer neemt geen invoer). De Maven-build van een hoofdklasse draait op de host en stroomt naar de console Uitvoeren. |
| [Taalservers](/docs/lsp) | Elke server draait op de host: aanvulling, hover, diagnostiek, ga naar definitie, hernoemen en de rest. In een map die je niet hebt vertrouwd, wachten servers die de build van het project laden, zoals lokaal ([details](/docs/lsp#servers-that-load-a-projects-build)). |
| [Debugging](/docs/debugging) | Python (debugpy), JavaScript (vscode-js-debug) en Java (java-debug in de `jdtls` van de host). |
| [Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl) | Een echte terminal op de host, in de map van het project, met [shellintegratie](/docs/terminal#shell-integration). Terminal hier openen op een externe map opent daar. Een verbroken verbinding houdt de tekst van de tab en biedt Opnieuw verbinden aan. |
| Wijzigingen van buitenaf | De projectmap wordt op de host gevolgd, dus een `git pull` of een build daar werkt de projectboom, Git, taalservers en een open bestand dat is veranderd bij. Een host met `inotifywait` meldt het meteen; andere worden om de paar seconden gecontroleerd. |

De tools zijn degene die de eigen `PATH` van de host vindt. Wanneer die de
verkeerde vindt, of geen, stel dan de opdracht voor die host in onder
**Instellingen → Extern → Deze host**:
**Git**, **GitHub CLI**, **ripgrep**, **JDK-map**, **Maven**, **Node.js**,
**Python voor uitvoeren en tests**, **Python voor debuggen**,
**JavaScript-debugger (vscode-js-debug)**, **jar van de java-debug-plug-in**, en
**Taalservers**, elk één regel
`server = command` (bijvoorbeeld
`python = basedpyright-langserver --stdio`). Opdrachten en paden zijn zoals de
host ze kent; een wijziging geldt voor de volgende opdracht of server die daar
wordt gestart.
**Maven** is de `mvn` die een Maven-build op die host uitvoert wanneer het
project geen wrapper heeft; de classpath-resolutie van Uitvoeren en de build vóór
een start gebruiken hem ook, en schrijven het classpath dat ze bepalen naar een
bestand in de `/tmp` van de host.
**Python voor uitvoeren en tests** wordt gebruikt wanneer het project geen venv
op de host heeft en er geen interpreter voor is gekozen; leeg gelaten voert de
`python3` van de host meestal Python-bestanden uit (de volledige volgorde staat
in [Uitvoeren op een externe host](/docs/run-debug#running-on-a-remote-host)).
Instellingen die programma's op deze machine noemen, zoals je lokale
Git-opdracht of Standaard-JDK, worden nooit naar een host gestuurd.

Opdrachten draaien met de aanmeldomgeving van het account: het `PATH` en de
locale van de aanmeldshell, en elke variabele die het aanmeldprofiel
(`~/.bash_profile`,
`~/.zprofile` of `~/.profile`) exporteert, zoals `JAVA_HOME`, `MAVEN_OPTS`,
`GOPATH` of die van een versiebeheerder. Variabelen die bij de aanmeldsessie zelf
horen (de prompt, de geschiedenis, `SSH_*`, het beeldscherm) worden weggelaten.

### Nog steeds alleen lokaal

Deze werken alleen op bestanden op deze machine, wat een host ook toestaat:

- [Lokale geschiedenis](/docs/local-history)
- de [HTTP-client](/docs/http-client) en het
  [live voorbeeld van HTML](/docs/html-live-preview): een extern HTML-bestand
  heeft geen wereldbol, en de opdrachten HTML-voorbeeld zeggen dat het op een
  externe host staat
- *Tonen in bestandsbeheer* en *Opslaan als beheerder*
- een groeiend [logbestand](/docs/log-viewer) volgen dat vanaf de host is
  geopend; om er een op een host te volgen, gebruik **Log: Logstream openen…**
  met [Bestand via SSH](/docs/log-viewer#live-logs-from-other-places)
- de gecommitte `.editora/settings.json` van een project
- Ga naar symbool in project, dat elk bronbestand via het netwerk zou moeten
  lezen
- de Astro-taalserver, en debuggen van andere talen dan Python,
  JavaScript en Java

### Hosts waarmee het werkt

Externe opdrachten werken met **OpenSSH**-servers, op Linux en op macOS (waar
Extern inloggen er een is), en met **dropbear**. De aanmeldshell van het account
moet een POSIX-shell zijn (`sh`, `bash`, `dash`, `zsh`); Windows-hosts en fish- of csh-aanmeldshells
worden niet ondersteund. Stoppen beëindigt een programma samen met alles wat het
heeft gestart (op dropbear wanneer de host `setsid` heeft), en een verloren
verbinding beëindigt het ook op de host.

## Opslaan

- **Opslaan** schrijft terug naar de server, en vraagt het eerst wanneer de kopie
  op de server is veranderd sinds je haar opende of voor het laatst opsloeg.
- Een bestand **zonder schrijfbit** op de server opent in de
  [weergavemodus](/docs/editing#read-only-and-view-mode). Het wordt nooit
  stilzwijgend vervangen: Opslaan vraagt het eerst, en automatisch opslaan
  schrijft het niet.
- **Opslaan als** op een externe tab schrijft een **lokale kopie**, en de tab
  wordt dat lokale bestand. Dit werkt ook nadat de verbinding weg is, dus
  niet-opgeslagen extern werk kan altijd worden bewaard.
- Een extern bestand volgt de [`.editorconfig`](/docs/editorconfig) erboven op
  de host, de charset inbegrepen, net als een lokaal bestand. Zonder zo'n
  config moet voor een bestand in een andere codering dan UTF-8 de
  [codering worden gekozen](/docs/workspace#file-encodings) met *Buffer:
  Heropenen met codering…* of *Opslaan met codering…*. De keuze wordt voor dat
  bestand onthouden, net als voor een lokaal bestand.
- Een extern Markdown-bestand wordt gelint door de
  [markdownlint-config](/docs/markdown#project-configuration) erboven op de
  host, net als een lokaal bestand. Wat de mappen van een host bevatten, wordt
  een minuut bewaard; een config die in Editora wordt opgeslagen, geldt meteen.

Persoonlijke notities bij een extern bestand worden opgeslagen onder het pad
waarmee je het opende, niet het doel van een symlink, dus een bestand dat via
een symlink en via zijn echte pad wordt geopend, houdt voor elk een aparte set
notities.

## Achter de schermen

Een extern pad is een echt `java.nio.file.Path` op een SFTP-bestandssysteem, dus
dezelfde codepaden voor openen, opslaan, tonen en zoeken werken ongewijzigd. Het
transport is Apache MINA SSHD. Opslaan gebruikt een atomische hernoeming aan de
serverkant wanneer de host die ondersteunt. Als een veilige vervanging niet kan
worden voltooid, behoudt Editora de vorige externe kopie in plaats van een
gedeeltelijk bestand te riskeren.

Elk venster verbindt via één gedeelde SSH-client, waardoor een aangemelde
verbinding naar het venster van het project kan verhuizen; elk venster
controleert nog steeds zelf de hostsleutels en stelt zelf zijn aanmeldvragen.
Editora bereikt de SSH-agent via zijn Unix-socket of, op Windows, zijn named
pipe zonder native bibliotheek, en biedt de server geen agent-forwarding aan.

## Tools in een container

Een projectmap op deze machine die met een bind mount in een draaiende
**Docker**- of **Podman**-container is gekoppeld, kan zijn tools **in de
container** laten draaien: Git
en `gh`, Uitvoeren, builds en tests, taalservers en debuggers, elk met het eigen
`PATH`, de eigen omgeving en de eigen gebruiker van de container. De bestanden
blijven waar ze zijn en je bewerkt ze hier zoals in elk lokaal project; alleen
de opdrachten verhuizen.

### Welke container

- **De dev container van het project.** Wanneer de projectmap een
  dev-containerconfiguratie heeft
  (`.devcontainer/devcontainer.json`, `.devcontainer.json`, of een
  `.devcontainer`-map) en de Dev Containers CLI of VS Code er een container voor
  heeft gestart, vindt Editora die container aan de hand van de map waarvoor hij
  is gestart. Een project zonder zo'n configuratie wordt nooit opgezocht, dus
  het openen ervan voert geen engine-opdracht uit.
- **Een container die je kiest.** **Containers: Tools van dit project in een
  container uitvoeren…** (`container.attach`) toont de draaiende containers, en
  degene die je kiest, wordt onthouden voor de projectmap.

Hoe dan ook moet een van de bind mounts van de container de projectmap dekken;
een benoemd volume telt niet. Kies je er een die dat niet doet, dan zegt Editora
dat de container niet draait of de map niet koppelt. De opdracht werkt in het
venster van een project op deze machine; overal elders vraagt ze je er eerst een
te openen.

Editora zoekt de container wanneer het project opent, en opnieuw wanneer het
venster weer naar voren komt (hoogstens elke 30 seconden), zodat een dev
container die intussen is gestart of gestopt, wordt opgemerkt. De statusbalk
zegt wanneer de tools van het project in een container gaan draaien, en wanneer
ze weer op deze machine draaien.
Opdrachten draaien als de `remoteUser` (of `containerUser`) van de dev
container, anders als de eigen gebruiker van het image.

### Een container toestaan

De eerste keer dat de tools van een project in een container zouden kunnen
draaien, vraagt Editora één keer (**Tools in een container uitvoeren**) of ze
daar moeten draaien. De vraag noemt de container, de map en de engine-opdracht,
en zegt dat Editora daar werkbestanden bewaart in `~/.cache/editora`.

- **Toestaan** wordt onthouden voor die container, op naam, met de antwoorden
  voor de hosts in `connections.json`.
- **Niet nu** houdt de tools van het project op deze machine, en wordt niet
  opnieuw gevraagd tot je Editora herstart.

Een container kiezen met *Tools van dit project in een container uitvoeren…* is
zelf de toestemming, dus dat vraagt niets.

**Containers: Tools van dit project hier uitvoeren** (`container.detach`) gaat
terug: het vergeet de container die voor het project is gekozen, trekt de
toestemming in, en de tools draaien weer op deze machine. Naar een dev container
die je zo verlaat, wordt niet opnieuw gevraagd tot je Editora herstart.

Tot een container is toegestaan, en zolang
[Opdrachten op de externe host uitvoeren](#allowing-a-host-to-run-commands) uit
staat, draaien de tools van het project op deze machine, zoals bij elke lokale
map.

### Wat er in de container draait

| Functie | In een container |
| --- | --- |
| [Git](/docs/git) | Alles wat Git doet, door de `git` van de container met de configuratie en inloggegevens van de container. De ignore-revs-instellingen van blame werken zoals op een SSH-host. |
| [GitHub](/docs/github) | De eigen `gh` van de container, daar aangemeld. |
| [Uitvoeren, builds en tests](/docs/run-debug#running-in-a-container-or-wsl) | Uitvoeren op een bestand, een hoofdklasse, runconfiguraties, met uitvoer, invoer en Stoppen zoals lokaal; en builds en testruns voor Maven, Gradle, npm, Cargo en Go, met uitvoer en Stoppen (de console Uitvoer neemt geen invoer). Java is die van de container zelf. |
| [Taalservers](/docs/lsp#language-servers-in-a-container-or-wsl) | Elke server draait in de container, degene die het `PATH` ervan vindt. De jdtls van Java bewaart zijn index in de container. In een map die je niet hebt vertrouwd, wachten servers die de build van het project laden, zoals lokaal ([details](/docs/lsp#servers-that-load-a-projects-build)). |
| [Debugging](/docs/debugging-adapters#debugging-in-a-container-or-wsl) | Python (debugpy), JavaScript (vscode-js-debug) en Java (java-debug in de jdtls van de container), zoals op een SSH-host. |
| [Externe tools](/docs/external-tools#running) | Elke tool, met de paden van de container in zijn macro's. |

De tools zijn degene die het `PATH` van de container vindt; de toolopdrachten
per host onder **Instellingen → Extern → Deze host** horen bij opgeslagen
SSH-sites. Instellingen die programma's op deze machine noemen, zoals je lokale
Git-opdracht of Standaard-JDK, worden niet gebruikt voor een project waarvan de
tools in een container draaien.

Alles wat de bestanden leest, werkt er hier op, zoals in elk lokaal project:
bewerken, zoeken (Zoeken in bestanden gebruikt de ripgrep van deze machine),
Lokale geschiedenis, en het volgen van wijzigingen van buitenaf, omdat een map
met een bind mount van deze machine zelf is.

### Poorten en debuggers

Een debugger die op een poort in de container luistert, zoals vscode-js-debug of
de Java-debugpoort die jdtls opent, is vanaf hier bereikbaar, wat het netwerk van
de container ook is, rootless Podman en Docker Desktop inbegrepen. Voor elke
verbinding draait Editora een kleine relay in de container, die een van
`nc`, `bash` of `python3` nodig heeft. De meeste images hebben op zijn minst `bash`; in een image zonder een van
de drie kan de poort niet worden bereikt en meldt de debugsessie waarom.

### De bestanden van Editora in de container

Editora bewaart zijn werkbestanden in `~/.cache/editora` in de homemap van de
container: de index van de Java-taalserver, de java-debug-plug-in die het
meelevert, de klassen die het compileert om een Java-bestand buiten een project
te debuggen, en de ignore-revs-configuratie van blame. Zo overleeft de index een
herstart van Editora, en werkt Debuggen op een los Java-bestand en met de eigen
java-debug-plug-in van Editora, zoals op een SSH-host. De map bestaat zolang de
container bestaat: een opnieuw aangemaakte container begint zonder, en jdtls
bouwt zijn index opnieuw op.

### Wanneer Editora stopt

Bij normaal afsluiten stopt Editora de programma's die het in de container heeft
gestart. Het beëindigen van de kant van Editora van de verbinding beëindigt ze
niet, dus als Editora wordt gekild of crasht, stopt de volgende start elke
taalserver, debugger, build of run die het in de container heeft achtergelaten,
na te hebben gecontroleerd dat het proces nog steeds het proces is dat Editora
startte.

### Docker of Podman

De engine is de opdracht **Container-engine** in **Instellingen → Extern**, onder
*Opdrachten op de externe host uitvoeren*: `docker` (ook wanneer het veld leeg is) of `podman`,
dat dezelfde argumenten neemt. Het mag een opdrachtregel zijn, zoals
`flatpak-spawn --host docker`. Editora voert hem uit op deze machine met het `PATH`
dat het uit je aanmeldshell opnieuw opbouwt, dus een engine die je terminal
vindt, wordt ook gevonden wanneer Editora vanaf het bureaublad wordt gestart.

## Tools in WSL (Windows)

Op Windows kan een project in een WSL-distributie, geopend via zijn Windows-pad
`\\wsl.localhost\Ubuntu\home\ana\app` (of het oudere `\\wsl$\Ubuntu\…`), zijn
tools **in die distributie** laten draaien: Git en `gh`, Uitvoeren, builds en
tests, taalservers en debuggers, met de eigen Linux-tools van de distributie en
de aanmeldomgeving van haar account, in plaats van Windows-programma's die de
bestanden over de share lezen. Wat daar draait, is hetzelfde als voor een
[container](#what-runs-in-the-container).

### Een distributie toestaan

De eerste keer dat zo'n project opent, vraagt Editora één keer (**Tools in WSL
uitvoeren**) of de tools in de distributie moeten draaien. De vraag noemt de
distributie en de map, en zegt dat Editora daar werkbestanden bewaart in
`~/.cache/editora`.

- **Toestaan** wordt onthouden voor die distributie, met de antwoorden voor de
  hosts.
- **Niet nu** houdt de tools van het project op Windows tot je Editora herstart.

**Containers: Tools van dit project hier uitvoeren** (`container.detach`) neemt
het antwoord terug, en de tools draaien weer op Windows. Net als bij containers
moet de schakelaar
[Opdrachten op de externe host uitvoeren](#allowing-a-host-to-run-commands) aan
staan.

### Binnen de distributie

Een bestand in de distributie wordt aan de tools ervan gegeven via zijn
Linux-pad (`/home/ana/app/…`), en een bestand op een Windows-schijf via zijn pad `/mnt/c/…`
(de standaardkoppeling van de schijven in WSL). De
eerste opdracht kan wachten terwijl WSL de distributie start. De werkbestanden
van Editora, zoals de index van de Java-taalserver en de java-debug-plug-in,
staan in `~/.cache/editora` in de homemap van de distributie. De poort van een
debugger binnen de distributie wordt bereikt zoals in een container, via een
relay die daar `nc`,
`bash` of `python3` nodig heeft. Als Editora wordt gekild, stopt de volgende
start wat het in de distributie heeft laten draaien, met dezelfde controle als
voor een container.

### Wijzigingen van buitenaf in WSL

Windows kan een map op de share `\\wsl.localhost` niet volgen, dus volgt Editora
in plaats daarvan de projectmap binnen de distributie: een `git pull` of een
build die daar draait, bereikt de projectboom, Git en de taalservers. Met
`inotifywait` in de distributie (het pakket `inotify-tools`) worden wijzigingen
meteen gemeld; zonder wordt de map om de paar seconden gecontroleerd. Zolang de tools van het project op Windows draaien, worden wijzigingen
die buiten Editora in zo'n map worden gemaakt, niet gezien.
