---
title: Veelgestelde vragen
description: "Licentie, telemetrie, platforms, ondertekening, welke functies standaard aan staan, externe tools, opstartsnelheid en aanpassen."
source: c922200a798d
---

## Is Editora gratis en open source?

Ja, het is gratis en uitgebracht onder de MIT-licentie. De broncode staat op
[GitHub](https://github.com/adriandeleon/Editora).

## Belt het naar huis of verzamelt het telemetrie?

Er zijn geen accounts, geen telemetrie, geen analytics en geen uploads van crashes (een
probleemrapport is een bestand dat je zelf besluit bij te voegen). Er wordt niets over jou of je code
verzameld. Dit is alles wat Editora zelf over het netwerk verstuurt:

- **De updatecontrole.** Bij de eerste start vraagt de Welkom-pagina of er
  op nieuwe versies moet worden gecontroleerd, en er wordt niets verstuurd totdat je antwoordt. Heb je ja gezegd, dan vraagt
  Editora een paar seconden na het opstarten en hooguit één keer per dag aan de API van GitHub
  of er een nieuwere release bestaat. Daarbij gaat niets over jou of je bestanden mee; GitHub ziet je IP-adres,
  zoals bij elk verzoek, en de versie van Editora in de User-Agent. Het is een
  selectievakje in **Instellingen → Geavanceerd → Updates**, of start met
  `-Deditora.updateCheck=off`. **Over Editora** toont het antwoord onder de
  versie, wanneer de laatste controle antwoordde, en een link **Nu controleren**.
- **GitHub, via je eigen `gh`.** Wanneer de [GitHub CLI](/docs/github)
  geïnstalleerd en aangemeld is, toont het openen van een GitHub-repository de pull requests,
  issues en workflowruns ervan, en de checks van de branch waarop je zit, met je
  `gh`-gegevens en alleen naar GitHub. Zet **GitHub** uit in Instellingen om dat te
  stoppen.
- **Dingen waar een map die je vertrouwt om vraagt.** Zodra je [een map vertrouwt](/docs/trusted-folders),
  downloaden de Maven- of Gradle-build ervan en de taalservers die hem laden de
  dependencies van het project, en haalt de XML-server de schema's op die een bestand noemt
  (Instellingen → LSP → XML: *Schema’s downloaden*).
- **Dingen waarop je klikt.** Een taalserver of debugger installeren, **Op nieuwere versies controleren**
  van Doctor, **Versies bijwerken** van Maven, externe afbeeldingen in een
  Markdown-voorbeeld (het vraagt eerst), het plug-inregister, en alles wat je uitvoert.
- **De AI-functies**, die standaard uit staan. Als je ze aanzet, wordt de tekst
  waarop je ze toepast verstuurd naar het eindpunt dat je instelt (een lokaal model, of een
  provider waarvoor je een sleutel opgeeft). Zo werkt de functie, en het is het
  enige deel van Editora dat je code verstuurt, dus blijft het iets waarvoor je zelf kiest.

De tools die Editora voor je start (uitvoeringen, builds, de terminal, taalservers)
zijn je eigen programma's. De .NET SDK en PowerShell krijgen de opdracht om hun
telemetrie uit te schakelen (`DOTNET_CLI_TELEMETRY_OPTOUT=1`, `POWERSHELL_TELEMETRY_OPTOUT=1`),
tenzij je die variabelen zelf instelt; elke andere tool houdt zijn eigen instellingen.

[Instellingensynchronisatie](/docs/settings-sync), ook standaard uit, stuurt je fragmenten,
afkortingen, sjablonen, woordenboek en de sneltoetsen die je hebt gewijzigd naar een Git-repository
die jij noemt en bezit, en nergens anders heen.

Plug-ins die je installeert, draaien met volledige toegang en kunnen hun eigen gang gaan (zie hieronder).

## Welke platforms worden ondersteund?

macOS (Intel en Apple Silicon), Windows (x64) en Linux (x64 en arm64).
Windows op ARM draait het x64-installatieprogramma via emulatie.

## Moet Java geïnstalleerd zijn?

Niet voor de gewone installatieprogramma's per platform; die hebben hun eigen Java-runtime aan boord.
De draagbare fat jar heeft wel JDK 25 nodig (`java -jar`).

Je eigen Java-code uitvoeren heeft een JDK nodig, maar niet per se JDK 25. Een
programma van één bestand waarvan de `main` `public` is, draait op JDK 11 of nieuwer; een compact
bronbestand (een `void main` op het hoogste niveau) of een `main` die niet `public` is, heeft
JDK 25 nodig. Een project kan zijn eigen JDK noemen (in `.jkit.toml`, `.sdkmanrc` en
dergelijke); anders gebruikt Editora de Standaard-JDK in **Instellingen → Buildtools**,
en anders de `java` in je `PATH`. Zie
[Programma's uitvoeren](/docs/run-debug#running-files) en
[De JDK van het project](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm).

## Het installatieprogramma zegt dat het van een onbekende ontwikkelaar komt.

Dat is het Windows-installatieprogramma, dat niet ondertekend is. SmartScreen houdt de `.msi` tegen
totdat je hem toestaat, en de beheerdersprompt die volgt (het installeert voor
alle gebruikers) noemt de uitgever *Onbekend*. De stappen staan in
[Probleemoplossing](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

De macOS-app is ondertekend en door Apple genotariseerd: macOS vraagt één keer of je een
app die van internet is gedownload wilt openen, en verder niets. De Linux-downloads
hebben OpenPGP-handtekeningen, en elk releasebestand heeft een attestatie van de
build-herkomst: [Een download controleren](/docs/getting-started#checking-a-download).

## Welke functies staan standaard uit?

Minder dan je misschien verwacht: alleen de paar die code uitvoeren of het netwerk op gaan,
zoals plug-ins en de AI-functies. Al het andere staat aan. De functies die
een externe tool aansturen, zoals Git of een taalserver, blijven uit beeld
totdat Editora die tool vindt, dus een verse installatie is overzichtelijk en als je de
tool later installeert, verschijnt de functie vanzelf.

[De grotere functies inschakelen](/docs/getting-started#turning-on-the-bigger-features)
toont beide groepen, met wat elke functie nodig heeft. Projecten staan ook vanaf het begin
aan; **Instellingen → Werkruimte** schakelt ze uit.

## Wat gebeurt er met niet-opgeslagen wijzigingen als Editora crasht?

Zolang een tabblad niet-opgeslagen wijzigingen heeft, bewaart Editora een herstelkopie van de tekst in
de configuratiemap, naamloze buffers inbegrepen. Als de editor niet
normaal afsluit (een crash, een kill, uitloggen, een stroomstoring), toont de volgende start die
kopieën en biedt aan ze te herstellen als niet-opgeslagen tabbladen. Herstellen schrijft nooit naar
je bestanden. Zie [crashherstel](/docs/undo-history#crash-recovery).

Opgeslagen versies zijn een aparte zaak: elke keer opslaan die het bestand wijzigt, wordt
vastgelegd in [Lokale geschiedenis](/docs/local-history).

## Kan ik dezelfde fragmenten en sjablonen op meerdere computers gebruiken?

Ja, met [Instellingensynchronisatie](/docs/settings-sync) (bèta, standaard uit). Die houdt
fragmenten, afkortingen, sjablonen, je persoonlijke woordenboek en de
sneltoetsen die je hebt gewijzigd (in elk sneltoetsenschema) op elke computer gelijk via een
privé Git-repository die je zelf bezit. Welk sneltoetsenschema je gebruikt, wordt niet gesynchroniseerd, en
je andere voorkeuren, macro's en thema's ook niet; om die over te zetten, kopieer je de
[configuratiemap](/docs/configuration) of gebruik je **Configuratie exporteren…**.

## Hoe voeg ik een taal, fragment of woordenboekwoord toe?

Talen: zet een TextMate-grammatica (`.tmLanguage.json`) in de map
`grammars` van de configuratiemap, en de bestanden ervan openen in die taal; `languages.json` geeft hem meer
extensies, de commentaartokens en de inspringing
([eigen talen](/docs/languages#languages-of-your-own)). Een eigen taalserver
daarvoor komt in `language-servers.json`
([eigen taalservers](/docs/lsp#language-servers-of-your-own)). Voor
één bestand klik je op de taal in de statusbalk, of voer je **Buffer: Taal
instellen…** (`buffer.setLanguage`) uit. Om te vragen of een taal met Editora kan worden meegeleverd,
[open je een issue](https://github.com/adriandeleon/Editora/issues).

Fragmenten: zet een `snippets/<language>.json` in je configuratiemap (die gaan voor
de meegeleverde). Spellingcontrole: "Aan woordenboek toevoegen" slaat op in `dictionary.txt`,
en je kiest per bestand een taal met "Spellingcontrole: Taal instellen…". Zie
[Configuratie](/docs/configuration) en
[Kleuring, aanvullen en spelling](/docs/languages).

## Moet ik nog iets anders installeren?

Nee, voor bewerken, voorbeelden en alles wat op platte tekst werkt. Ja, voor
de functies die een externe tool aansturen, en dat is zo ontworpen: Editora roept
de `git`, `ripgrep`, taalservers en diagramtools aan die al op je
machine staan in plaats van eigen kopieën mee te leveren, zodat je jouw versies en jouw
configuratie krijgt.

Er gaat niets kapot als een tool ontbreekt. De functie blijft verborgen totdat hij
verschijnt. Voer **Doctor** (`view.doctor`) uit om te zien wat er is gevonden, wat maar
half is ingesteld en wat ontbreekt, met een installatieknop bij de tools die Editora
voor je kan ophalen. Zie [Doctor](/docs/doctor).

## Is dit een Emacs-kloon? Moet ik Emacs kennen?

Nee, en nee. Emacs is het standaardsneltoetsenschema omdat het bewerkingsmodel is overgenomen
van Emacs: een kill ring, een mark ring, rechthoeken met `C-x r`, narrowing,
query-replace, prefixargumenten met `C-u`. Als dat in je vingers zit, is het meeste
er al, en [De erfenis van Emacs](/features/emacs-heritage) toont wat er
is meegekomen en wat bewust niet.

Zo niet, kies dan CUA, Sublime Text, VS Code of IntelliJ IDEA in
**Instellingen → Sneltoetsenschema's** en je komt nooit een `C-x`-combinatie tegen. Er is geen Elisp, en elke opdracht is
op naam te vinden in het palet, in plaats van iets wat je vooraf moet
weten. Voor modaal bewerken zet je de [Vim-modus](/docs/vim) aan.

## Hoe verhoudt het zich tot VS Code of IntelliJ?

Daar is een pagina voor: [hoe Editora zich verhoudt](/compare). Die behandelt opstartmetingen
die op één machine met één methode zijn gedaan, waar elke editor
sterker is, en een sectie over wanneer Editora waarschijnlijk de verkeerde keuze voor je is.

## Kan ik toetsen opnieuw koppelen of een ander sneltoetsenschema gebruiken?

Ja. In **Instellingen → Sneltoetsenschema's** kun je wisselen tussen Emacs (standaard), CUA,
Sublime Text, VS Code en IntelliJ IDEA, en elke opdracht opnieuw koppelen met de
ingebouwde editor. Wijzigingen gelden direct en worden opgeslagen in `settings.json`. Zie
[Sneltoetsenschema's en sneltoetsen](/docs/keymaps).

## Zijn plug-ins veilig?

Plug-ins staan standaard uit en draaien met volledige toegang (geen sandbox), net als een extensie
voor VS Code of IntelliJ. Het register voegt verdedigingen toe (een overzicht van de mogelijkheden
voordat je er een inschakelt, sha-256-verificatie van downloads, en een met Ed25519 ondertekende
index), maar installeer toch alleen plug-ins die je vertrouwt. Zie
[Plug-ins](/docs/plugins).

## Waar staan mijn instellingen en hoe zet ik ze terug?

In een configuratiemap (standaard `~/.editora/`). Het actuele pad staat in **Over
Editora**. Je kunt hem exporteren of terugzetten naar de standaardwaarden via **Instellingen → Geavanceerd**,
en een wegwerpconfiguratie draaien met `--dev` of `--config-dir`. Terugzetten bewaart eerst
de vorige voorkeuren als `settings.json.before-reset-<date>.bak` in die
map. Zie [Configuratie](/docs/configuration).

## Start het traag op? Het is een Java-app.

Dat is de gebruikelijke aanname, dus hier zijn metingen, gedaan met Editora 0.22.0
in oktober 2026. Op één 14-inch MacBook Pro met een Apple M5, bij het openen van één
bestand, had Editora zijn venster in beeld na
ongeveer 0,52 seconden, tegen 0,59 voor VS Code en 2,2 voor IntelliJ IDEA. Bij het openen
van een echte projectmap duurde het ongeveer 0,58 seconden, tegen 0,66 voor VS Code en
3,2 voor IntelliJ. Een voorsprong van minder dan een tiende seconde op VS Code is echt, maar
niet een die je zult voelen, en dit zijn warme herstarts, gemeten tot het venster
verschijnt, geen koude starts of indexeren. De machine, de methode, de kanttekeningen
en de spreiding tussen runs staan allemaal op [hoe Editora zich verhoudt](/compare).

De native builds hebben een AOT-klassecache ingebakken, die op zichzelf ongeveer een derde van
de opstarttijd scheelt. Als opstarten of bewerken ooit traag aanvoelt, zie
[Probleemoplossing](/docs/troubleshooting#performance).

## Waarom JavaFX?

Editora is één codebase voor macOS, Windows en Linux, geleverd als een app per
platform met een eigen Java-runtime, en zonder browser-engine erin. JavaFX
maakt die ene codebase mogelijk:

- **Het tekent met de GPU en stijlt met CSS** op alle drie de platforms, en
  zo werken de thema's, de eigen titelbalk en de eigen oppervlakken van de editor.
- **De JVM heeft de meeste onderdelen van een editor al:** LSP4J praat met de
  taalservers, Apache MINA SSHD doet ontwikkeling op afstand, JediTerm en
  pty4j vormen de terminal, en Jackson leest elk configuratiebestand. De meeste
  taalservers die de moeite waard zijn (jdtls, de Kotlin- en Groovy-servers, Metals,
  lemminx) zijn ook JVM-programma's.
- **De tooling van Java houdt een grote codebase in toom:** null-controle is een buildfout
  (NullAway), en architectuurregels zijn tests die de build laten mislukken.

Wat het kost, eerlijk gezegd:

- **Geheugen.** Ongeveer 600 MB met de Welkom-pagina open, en meer bij een groot
  project. Een taalserver zoals jdtls is een tweede JVM met een eigen heap.
  Een editor in native code gebruikt minder.
- **Opstarten.** Een JVM start langzamer dan native code. De verpakte builds gebruiken een
  uitgeklede runtime (jlink) en een AOT-klassecache om het venster in ongeveer een
  seconde in beeld te krijgen; zie [Start het traag op?](#is-it-slow-to-start-its-a-java-app).
- **Het tekstoppervlak vroeg werk.** Editora bewerkt met RichTextFX, en levert
  eigen forks daarvan mee (voor inline hints) en van Flowless, de virtuele lijst eronder
  (voor layoutsnelheid bij lange bestanden).

Geen antwoord gevonden?
[Open een issue](https://github.com/adriandeleon/Editora/issues).
