---
title: Aan de slag
description: "Installeer Editora, open je eerste bestand en leer de basis van werken met het toetsenbord."
source: a4694eb0183f
---

Installeer Editora, open een map of een bestand en leer de handvol toetsen
waardoor het snel aanvoelt.

## Installeren

Elke release heeft native pakketten met een eigen Java-runtime, dus er hoeft
verder niets geïnstalleerd te worden. Haal ze van de
[releasepagina](https://github.com/adriandeleon/Editora/releases/latest) (of met de
knop op de [startpagina](/), die je besturingssysteem herkent), of laat een pakketbeheerder
Editora voor je ophalen en bijwerken.

| Je systeem | Beste keuze | Werkt ook |
| --- | --- | --- |
| Mac met Apple Silicon | [Homebrew](#package-managers), of `Editora-<version>-macos-arm64.dmg` | |
| Intel-Mac | `Editora-<version>-macos-x64.dmg` | |
| Windows x64 | `Editora-<version>-windows-x64.msi` | De draagbare jar |
| Debian, Ubuntu, Mint (x64) | De [apt-repository](#package-managers) | De `.deb`, de `.AppImage`, de `.tar.gz` |
| Fedora, RHEL, openSUSE (x64) | `Editora-<version>-linux-x64.rpm` | De `.AppImage`, de `.tar.gz` |
| Elke andere Linux (x64) | De `.AppImage` of de `.tar.gz` | De draagbare jar |
| Linux arm64 | `Editora-<version>-linux-arm64.tar.gz` | De draagbare jar |

Heb je al JDK 25, dan is er ook een draagbare jar voor Linux x64, Linux
arm64 en Windows x64 (`Editora-<version>-linux-x64.jar` enzovoort), die je start met
`java -jar`; zie de [opdrachtregelnaslag](/docs/cli). Elke jar is gebouwd voor
zijn platform, dus neem de jar die bij je systeem past.

### macOS

Download de `.dmg` voor je Mac (`macos-arm64` voor Apple Silicon, `macos-x64`
voor Intel), open hem en sleep Editora naar Programma's.

### Windows

Voer de `.msi` (x64) uit. Die installeert Editora voor elke gebruiker van de computer, dus
Windows vraagt om beheerdersrechten. Met het installatieprogramma kies je de map,
en het voegt een groep in het Startmenu en een snelkoppeling op het bureaublad toe.

### Linux

Kies het formaat dat bij je systeem past. `.deb`, `.rpm` en `.AppImage` zijn er
alleen voor x64; de `.tar.gz` is er voor x64 en arm64. Op Debian en Ubuntu installeert de
[apt-repository](#package-managers) dezelfde `.deb` en houdt hem
bijgewerkt.

```bash
# Debian / Ubuntu: adds an `editora` command and a menu entry
sudo apt install ./Editora-<version>-linux-x64.deb

# Fedora / RHEL / openSUSE: adds a menu entry; the launcher is /opt/editora/bin/editora
sudo dnf install ./Editora-<version>-linux-x64.rpm

# AppImage: no install step
chmod +x Editora-<version>-linux-x64.AppImage
./Editora-<version>-linux-x64.AppImage

# Tarball (x64 or arm64): adds an `editora` command and a menu entry
tar xzf Editora-<version>-linux-x64.tar.gz && cd editora-x86_64
./install.sh          # per-user  -> ~/.local/editora  (+ ~/.local/bin/editora)
sudo ./install.sh     # system    -> /opt/editora       (+ /usr/local/bin/editora)
./install.sh --uninstall   # remove it again
```

De tarball draait ook ter plekke zonder installatie: `./Editora/bin/Editora`
vanuit de uitgepakte map. Gebruik voor arm64 `linux-arm64` in de bestandsnaam en
`cd editora-aarch64`.

De `.deb` voegt ook een tweede menu-item toe, *Editora Expert Mode*, dat een
bestand opent in één venster met zo min mogelijk vensteronderdelen (zie
[focusmodi](/docs/workspace-layout#focus-modes)), en maakt dat de systeembrede
standaard voor tekst- en bronbestanden. Je eigen keuze per gebruiker gaat nog steeds voor, en de
vorige standaarden worden teruggezet als je het pakket verwijdert. Zie de
[opdrachtregelnaslag](/docs/cli) voor waar het startprogramma in elk
pakket staat.

### Pakketbeheerders

Een pakketbeheerder downloadt Editora, controleert de download voor je en installeert
nieuwe releases samen met je andere updates. De eigen updatecontrole van Editora vertelt je dat er een
nieuwere versie is, en **Editora bijwerken** toont de opdracht van de pakketbeheerder;
het bijwerken doet de pakketbeheerder.

**Homebrew (Mac met Apple Silicon).** Editora is een cask in een eigen tap. Intel-Macs
gebruiken de `macos-x64` `.dmg` hierboven.

```bash
brew install --cask adriandeleon/tap/editora   # install
brew upgrade --cask editora                    # update to the latest release
brew uninstall --cask editora                  # remove it
```

De cask installeert dezelfde ondertekende en genotariseerde app als de `.dmg` in
Programma's.

**apt (Debian, Ubuntu en hun afgeleiden, x64).** Editora staat in
[Vitrina](https://vitrina-project.dev), de apt-repository voor Editora en de
verwante apps, ondertekend met dezelfde releasesleutel als de downloads (zie
[Een download controleren](#checking-a-download)). Voeg de repository één keer toe:

```bash
sudo install -d -m 0755 /etc/apt/keyrings
curl -fsSL https://vitrina-project.dev/vitrina.asc | sudo tee /etc/apt/keyrings/vitrina.asc > /dev/null
sudo tee /etc/apt/sources.list.d/vitrina.sources > /dev/null <<'EOF'
Types: deb
URIs: https://vitrina-project.dev/apt
Suites: stable
Components: main
Architectures: amd64 arm64
Signed-By: /etc/apt/keyrings/vitrina.asc
EOF
sudo apt update
```

Daarna:

```bash
sudo apt install editora      # install
sudo apt update && sudo apt install --only-upgrade editora   # update it
sudo apt remove editora       # remove it
```

Dit installeert dezelfde `.deb` als de download, dus alles wat hierboven over de `.deb`
staat, geldt ook hier. Vitrina bevat alleen de nieuwste release en neemt een nieuwe
binnen een dag na publicatie op. Een `.deb` die je eerder met de hand hebt geïnstalleerd, wordt
ter plekke bijgewerkt door `apt upgrade` zodra de repository is toegevoegd.

Een winget-pakket voor Windows is onderweg maar nog niet beschikbaar; gebruik
tot die tijd de `.msi`.

### Controleren of het draait

Vraag het geïnstalleerde startprogramma om zijn versie. Het drukt de versie af en stopt
zonder een venster te openen:

| Pakket | Opdracht |
| --- | --- |
| `.deb`, apt, `.tar.gz` | `editora --version` |
| `.rpm` | `/opt/editora/bin/editora --version` |
| `.AppImage` | `./Editora-<version>-linux-x64.AppImage --version` |
| macOS (`.dmg` of Homebrew) | `/Applications/Editora.app/Contents/MacOS/Editora --version` |
| Windows `.msi` | `editora-cli --version` (in een nieuwe terminal, zodat het bijgewerkte `PATH` geldt) |
| Draagbare jar | `java -jar Editora-<version>-<platform>.jar --version` |

Start Editora daarna vanuit je menu, Launchpad of het Startmenu.
**`View: Doctor`** (in het menu Tools) toont de tools die het op je systeem heeft gevonden;
zie [Doctor](/docs/doctor).

### Eerste keer starten

De macOS-app is ondertekend met een Developer ID-certificaat en door Apple genotariseerd.
De eerste keer dat je hem opent, vraagt macOS één keer of je een app wilt openen die van
internet is gedownload; klik op **Open**.

Het installatieprogramma voor Windows is **niet ondertekend**, dus SmartScreen houdt de `.msi` tegen totdat je
hem toestaat, en de vraag om beheerdersrechten die volgt noemt de uitgever
*Onbekend*. De stappen staan in
[Probleemoplossing](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

### Een download controleren

Elke release vermeldt de SHA-256 van elk bestand in `checksums_sha256.txt`.
Download dat bestand in dezelfde map als het bestand en voer dan uit:

```bash
# Linux
sha256sum --ignore-missing -c checksums_sha256.txt

# macOS
grep macos-arm64.dmg checksums_sha256.txt | shasum -a 256 -c   # macos-x64.dmg on Intel
```

```powershell
# Windows (PowerShell): prints True when the file matches
$f = "Editora-<version>-windows-x64.msi"
(Get-FileHash $f).Hash -eq ((Select-String $f checksums_sha256.txt).Line -split '\s+')[0]
```

De Linux-downloads (`.deb`, `.rpm`, `.AppImage` en `.tar.gz`) hebben elk
een OpenPGP-handtekening ernaast (`.asc`), gemaakt met de releasesleutel die als
`editora-signing-key.asc` aan de release is toegevoegd (vingerafdruk
`8486 A7AF 4FC8 FEE9 3D83 CDB4 EA5F A138 C2C0 9C4A`):

```bash
gpg --import editora-signing-key.asc
gpg --verify Editora-<version>-linux-x64.deb.asc Editora-<version>-linux-x64.deb
```

De `.rpm` en `.deb` zijn ook van binnen ondertekend, voor `rpm -K`, dnf en
`debsig-verify`.

Elk releasebestand heeft ook een build provenance-attestatie: een ondertekend bewijs
dat het bestand door de releaseworkflow van de Editora-repository is gebouwd vanuit de
getagde commit. Voor de Windows-`.msi` is dat de enige handtekening. Met de
[GitHub CLI](https://cli.github.com/), op elk systeem:

```bash
gh attestation verify Editora-<version>-windows-x64.msi \
  --repo adriandeleon/Editora --source-ref refs/tags/v<version>
```

Gebruik de naam van het bestand dat je hebt gedownload; de opdracht is dezelfde voor de
`.dmg`, de Linux-pakketten en de jars.

### Bijwerken en verwijderen

Editora controleert hoogstens één keer per dag op een nieuwere release, en de statusbalk
toont dan **Update: X.Y.Z**. Klik erop, of op **Update beschikbaar** in Over, of kies
**Help → Editora bijwerken** (`help.updateEditora`) om de release-opmerkingen te zien en hoe je
deze kopie van Editora bijwerkt. **Help → Op updates controleren** vraagt het meteen, en opent
hetzelfde paneel als het een nieuwere release vindt. Editora weet hoe het is geïnstalleerd (Homebrew, de
`.dmg`, de `.msi`, de apt-repository, een `.deb`, een `.rpm`, de AppImage, een
tarball of een jar) en toont de bijbehorende rij van de tabel hieronder:

- **Bij een pakketbeheerder** de opdracht, met **Opdracht kopiëren**.
- **Bij een download** een knop **… downloaden** voor het bestand dat voor je systeem
  en processor is gemaakt.

Editora installeert niets en voert de opdracht niet voor je uit, en het
vervangt nooit bestanden die van een pakketbeheerder zijn.

| Pakket | Bijwerken | Verwijderen |
| --- | --- | --- |
| macOS `.dmg` | Sleep de nieuwe Editora naar Programma's en vervang de oude | Verplaats Editora van Programma's naar de Prullenmand |
| Homebrew-cask | `brew upgrade --cask editora` | `brew uninstall --cask editora` (`~/.editora/` blijft) |
| Windows `.msi` | Voer de nieuwe `.msi` uit; die vervangt de geïnstalleerde versie | In Windows-instellingen **Apps → Geïnstalleerde apps**, daarna **Verwijderen** bij Editora |
| `.deb` | `sudo apt install ./Editora-<version>-linux-x64.deb` | `sudo apt remove editora` |
| apt-repository | `sudo apt update && sudo apt install --only-upgrade editora` | `sudo apt remove editora` |
| `.rpm` | `sudo dnf install ./Editora-<version>-linux-x64.rpm` | `sudo dnf remove editora` |
| `.AppImage` | Vervang het bestand door het nieuwe | Verwijder het bestand |
| `.tar.gz` | Pak de nieuwe tarball uit en voer de bijbehorende `./install.sh` uit (met `sudo` voor een systeeminstallatie) | `./install.sh --uninstall` (met `sudo` voor een systeeminstallatie) |
| Draagbare jar | Vervang de jar | Verwijder de jar |

Als je Editora verwijdert, blijven je instellingen in de
[configuratiemap](/docs/configuration) (`~/.editora/`) staan; verwijder die map ook om
ze kwijt te raken.

### Of draai het vanuit de broncode

Vereist JDK 25+. De Maven-wrapper wordt meegeleverd (gebruik `mvnw.cmd` op Windows).

```bash
git clone https://github.com/adriandeleon/Editora.git
cd Editora
./mvnw javafx:run           # run the app
./mvnw -Pfatjar package     # build a self-contained jar
java -jar target/Editora-*.jar
```

## Een map of bestand openen

Een verse installatie opent op de **Welkomstpagina**. Bovenaan vraagt die **Welke toetsen
kennen je vingers?**: klik op Emacs, CUA, Sublime Text, VS Code of IntelliJ
IDEA en elke sneltoets in Editora volgt, of op **Emacs behouden**. De vraag komt één keer;
met [Kies je sneltoetsenschema](#choose-your-keymap) hieronder wijzig je het later. Daaronder
vraagt **Op nieuwe versies controleren?** of Editora één keer per dag aan GitHub mag vragen of er een
nieuwere release is (**Dagelijks controleren** of **Niet controleren**); er wordt niets verzonden voordat je
antwoordt, en **Instellingen → Geavanceerd** wijzigt het later. De knoppen daaronder
zijn de snelste weg naar binnen:

- **Map openen…** opent een map als project, met de bestandsboom in het
  toolvenster Project. Een klik opent de mapdialoog van je systeem; de sneltoets
  opent de eigen mapprompt van Editora, waarin je het pad typt. Zo werk je meestal aan een codebase; elk project
  krijgt een eigen venster en onthoudt de geopende bestanden.
- **Bestand openen…** opent één bestand.
- **Nieuw bestand** begint een lege buffer, en **Git-repository klonen…** haalt een
  repository op en opent die.

Elk hiervan is ook een opdracht in het palet. Open de pagina op elk moment opnieuw
met **Help → Welkomstpagina** of *Beeld: Welkomstpagina* in het palet.

![Het tabblad Welkom met het Editora-logo, een lijst Starten (Nieuw bestand, Bestand openen, Map als project openen, Git-repository klonen, Opdrachtpalet) met sneltoetsen, en lijsten Recente projecten en Recente bestanden](/screenshots/docs/welcome.png "De Welkomstpagina: open een map of een bestand, en wijzig het sneltoetsenschema of thema op dezelfde pagina.")

De pagina toont ook het sneltoetsenschema en het thema dat in gebruik is; klik op een van beide om het te wijzigen.
Editora begint met het Emacs-sneltoetsenschema, dus sneltoetsen zien eruit als `C-x C-f`
(Ctrl+X, dan Ctrl+F) en `M-x` (Alt+X). Kies daar desgewenst het sneltoetsenschema van VS Code, IntelliJ, Sublime
of CUA, en elke getoonde sneltoets schakelt over op de notatie van je
platform. Zie [Sneltoetsenschema's en sneltoetsen](/docs/keymaps).

Start je Editora opnieuw terwijl het al draait, dan opent er geen tweede editor: de
start gaat naar de editor die al draait. En als de editor ooit stopt zonder
normaal af te sluiten, biedt de volgende start je niet-opgeslagen bewerkingen terug aan; zie
[herstel na een crash](/docs/undo-history#crash-recovery).

## Kies je sneltoetsenschema

Editora levert vijf sneltoetsenschema's: **Emacs** (de standaard), **CUA**, **Sublime Text**,
**VS Code** en **IntelliJ IDEA**. De Welkomstpagina vraagt bij de eerste start welk
je wilt. Later wijzigen: open Instellingen (het tandwiel in de werkbalk,
of "Instellingen" in het palet), ga naar **Sneltoetsenschema's** en kies er een. De wijziging geldt
direct, en elke sneltoets die in menu's, tooltips en het palet wordt getoond, volgt mee.
Zie [Sneltoetsenschema's en sneltoetsen](/docs/keymaps).

### De toetsnotatie lezen

Deze documentatie schrijft de toetscombinaties van het Emacs-sneltoetsenschema op de manier van Emacs:

- `C-` is **Ctrl**, `M-` is **Alt** (**Option** op macOS) en `S-` is
  **Shift**. Dus `M-x` is Alt+X en `C-S-f` is Ctrl+Shift+F.
- Een spatie scheidt de stappen van een reeks: `C-x C-f` is Ctrl+X, dan Ctrl+F.
- `C-g` annuleert een half getypte reeks.

## Eerste stappen

Editora is gemaakt voor het toetsenbord. Hiermee kom je op gang:

| Doe dit | Emacs-sneltoetsenschema | VS Code-sneltoetsenschema |
| --- | --- | --- |
| Het opdrachtpalet openen (alles staat hier) | `M-x` | `Ctrl+Shift+P` of `F1` |
| Een bestand openen (op pad; in VS Code op naam in het project) | `C-x C-f` | `Ctrl+P` |
| Opslaan | `C-x C-s` | `Ctrl+S` |
| Naar een symbool in het bestand springen | `M-g i` | `Ctrl+Shift+O` |
| Wisselen tussen geopende bestanden | `C-x b` | (palet) |
| Zoeken in het huidige bestand | `C-s` | `Ctrl+F` |
| Overal zoeken | `M-S-x` | `Ctrl+Shift+E` |
| Een bladwijzer in-/uitschakelen | `C-c m` | (palet) |
| Instellingen openen | (palet) | `Ctrl+,` |

Op macOS gebruikt het VS Code-sneltoetsenschema `Cmd` waar de tabel `Ctrl` toont. De sneltoetsenschema's CUA,
Sublime Text en IntelliJ IDEA verschillen hier en daar; de pagina
[Sneltoetsen](/keybindings) heeft voor elk een tabblad.

Leer deze niet uit je hoofd. Open het palet, typ een paar letters van wat je wilt
en voer het uit. Elk item toont zijn toets, zodat je sneltoetsen gaandeweg oppikt. De
volledige lijst staat op de pagina's [Opdrachten](/commands) en [Sneltoetsen](/keybindings).

![Het opdrachtpalet boven een Java-bestand met fold getypt: Beeld: Samenvouwen, Alles samenvouwen, Samenvouwen in-/uitschakelen en Niveau 1 tot en met 5 samenvouwen, elk met zijn toetscombinatie, de beschrijving van de gemarkeerde rij eronder en een hintregel die de toetsen noemt](/screenshots/docs/command-palette.png "Typ een paar letters in het palet en de bijpassende opdrachten verschijnen met hun toetsen.")

Weet je nog niet *welke* kiezer de opdracht, het bestand of het symbool bevat dat je
zoekt, voer dan **Overal zoeken** uit en typ de naam. Zie
[Navigatie en zoeken](/docs/navigation#search-everywhere).

Blader je liever dan dat je iets onthoudt, dan is er ook een **menubalk** (Bestand / Bewerken /
Zoeken / Beeld / Navigeren / Code / Uitvoeren / Git / Tools / Venster / Help), gebouwd op
dezelfde opdrachten, waarbij elk item zijn huidige sneltoets toont. Het menu **Help**
linkt naar de documentatie voor de versie die je gebruikt, en bevat
**Sneltoetsen** (de toetsen van elke opdracht, doorzoekbaar en aanpasbaar) en
**Welkomstpagina**. F10 opent de menubalk in de sneltoetsenschema's Emacs en IntelliJ IDEA
en Ctrl+Shift+F10 in de andere; zie
[Menu's en knoppen via het toetsenbord](/docs/keymaps#menus-and-buttons-from-the-keyboard).

Een opdracht die nu niet kan worden uitgevoerd, blijft gedimd in de lijst staan in plaats van te
verdwijnen, of de functie nu is uitgeschakeld of er niets is waarop hij kan
werken. Beweeg de muis over een gedimde rij en die vertelt je welke van de twee het is, en noemt de opdracht die
het zou oplossen. Hetzelfde geldt in de menubalk, de contextmenu's en de
vervolgkeuzelijsten: met de muis boven een grijze rij zie je de reden, een schermlezer hoort die
bij de rij, en als je de rij kiest, verschijnt de reden in de statusbalk. (Op macOS is de menubalk
die van het systeem, en daar is een rij alleen uitgeschakeld.)

## Maak het je eigen

- **Thema's en lettertypen**: open Instellingen en ga naar Weergave. Editora Light en Dark
  zijn het standaardpaar. **Systeem** volgt de lichte of donkere instelling
  van je systeem, een High Contrast-paar haalt een contrast van 7:1 of beter, en meer thema's en
  vijf meegeleverde lettertypen staan in de kiezers. Zie [Thema's en lettertypen](/docs/themes-fonts).
- **Sneltoetsenschema**: wissel direct van sneltoetsenschema in **Instellingen → Sneltoetsenschema's**, of wijs
  afzonderlijke opdrachten opnieuw toe. Zie [Sneltoetsenschema's en sneltoetsen](/docs/keymaps).
- **Projecten**: standaard aan. *Project: Map openen…* (`C-x C-p` in het Emacs-sneltoetsenschema)
  opent een map als werkruimte, elk in een eigen venster, en **Nieuw
  project uit sjabloon** zet er een vanaf nul op. Zie
  [Projecten, vensters en bestanden](/docs/workspace).

## De grotere functies aanzetten

**Uit totdat je ze aanzet** zijn de functies die code uitvoeren of het
netwerk op gaan. Schakel in Instellingen de functies in die je wilt:

- **[Plug-ins](/docs/plugins)**.
- **[AI-ondersteuning](/docs/ai)** en de **[MCP-server](/docs/mcp)**.
- **[Instellingensynchronisatie](/docs/settings-sync)**, om fragmenten, afkortingen,
  sjablonen, je woordenlijst en de sneltoetsen die je hebt gewijzigd tussen computers te delen
  (welk sneltoetsenschema je gebruikt, wordt niet gesynchroniseerd).

**Aan, maar sluimerend totdat hun tool is geïnstalleerd** is de grotere groep:
**[Git](/docs/git)**, **[GitHub](/docs/github)**,
**[taalservers](/docs/lsp)**, **[debuggen](/docs/debugging)**,
**[Mermaid](/docs/markdown#mermaid-diagrams)**,
**[diagrammen](/docs/diagrams)** en **[Typst](/docs/typst)** staan standaard
aan, en hun knoppen en panelen verschijnen zodra Editora de opdracht vindt die ze
nodig hebben (`git`, `gh`, een taalserver, een debugadapter, `mmdc` enzovoort). Een bestand
waarvan de taalserver ontbreekt, toont een banner die aanbiedt hem te installeren. Voer
*Beeld: Doctor* uit om te zien wat er is gevonden; zie
[Doctor](/docs/doctor).

In een map die je niet [vertrouwt](/docs/trusted-folders), wacht een taalserver
die de build van het project zou moeten uitvoeren om het te laden: Java start
zonder zijn Maven- of Gradle-build, en de servers voor Kotlin, Scala, Rust, Ruby, C# en
Clojure starten zodra je op **Map vertrouwen** klikt.

Projecten, de **[HTTP-client](/docs/http-client)**,
**[HTML-voorbeeld](/docs/html-live-preview)** en
**[Persoonlijke notities](/docs/bookmarks-notes)** staan vanaf het begin aan en hebben
verder niets nodig.
