---
title: Erste Schritte
description: "Editora installieren, die erste Datei öffnen und die Grundlagen der Tastaturbedienung lernen."
source: a4694eb0183f
---

Installieren Sie Editora, öffnen Sie einen Ordner oder eine Datei, und lernen Sie die Handvoll Tasten,
mit denen es sich schnell anfühlt.

## Installieren

Jede Version hat native Pakete, die ihre eigene Java-Laufzeitumgebung mitbringen, Sie
müssen also nichts weiter installieren. Sie finden sie auf der
[Release-Seite](https://github.com/adriandeleon/Editora/releases/latest) (oder über die
Schaltfläche auf der [Startseite](/), die Ihr Betriebssystem erkennt), oder Sie lassen einen Paketmanager
Editora für Sie holen und aktualisieren.

| Ihr System | Beste Wahl | Geht auch |
| --- | --- | --- |
| Mac mit Apple Silicon | [Homebrew](#package-managers) oder `Editora-<version>-macos-arm64.dmg` | |
| Intel-Mac | `Editora-<version>-macos-x64.dmg` | |
| Windows x64 | `Editora-<version>-windows-x64.msi` | Das portable Jar |
| Debian, Ubuntu, Mint (x64) | Das [apt-Repository](#package-managers) | Die `.deb`, das `.AppImage`, das `.tar.gz` |
| Fedora, RHEL, openSUSE (x64) | `Editora-<version>-linux-x64.rpm` | Das `.AppImage`, das `.tar.gz` |
| Jedes andere Linux (x64) | Das `.AppImage` oder das `.tar.gz` | Das portable Jar |
| Linux arm64 | `Editora-<version>-linux-arm64.tar.gz` | Das portable Jar |

Wenn Sie bereits JDK 25 haben, gibt es außerdem ein portables Jar für Linux x64, Linux
arm64 und Windows x64 (`Editora-<version>-linux-x64.jar` und so weiter), das Sie mit
`java -jar` starten; siehe die [Kommandozeile](/docs/cli). Jedes Jar ist für
seine Plattform gebaut, nehmen Sie also das, das zu Ihrem System passt.

### macOS

Laden Sie die `.dmg` für Ihren Mac herunter (`macos-arm64` für Apple Silicon, `macos-x64`
für Intel), öffnen Sie sie und ziehen Sie Editora in den Ordner „Programme“.

### Windows

Führen Sie die `.msi` (x64) aus. Sie installiert Editora für alle Benutzer des Computers, daher
fragt Windows nach Administratorrechten. Im Installationsprogramm können Sie den Ordner wählen,
und es legt eine Gruppe im Startmenü und eine Verknüpfung auf dem Desktop an.

### Linux

Wählen Sie das Format, das zu Ihrem System passt. `.deb`, `.rpm` und `.AppImage` gibt es nur für x64;
das `.tar.gz` gibt es für x64 und arm64. Unter Debian und Ubuntu installiert das
[apt-Repository](#package-managers) dieselbe `.deb` und hält sie auf dem neuesten
Stand.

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

Das Tarball läuft auch ohne Installation direkt an Ort und Stelle: `./Editora/bin/Editora`
aus dem entpackten Ordner. Für arm64 verwenden Sie `linux-arm64` im Dateinamen und
`cd editora-aarch64`.

Die `.deb` fügt außerdem einen zweiten Menüeintrag hinzu, *Editora Expert Mode*, der eine
Datei in einem Fenster mit minimaler Oberfläche öffnet (siehe
[Fokusmodi](/docs/workspace-layout#focus-modes)), und macht ihn systemweit zum
Standard für Text- und Quelldateien. Ihre eigene Wahl als Benutzer hat weiterhin Vorrang, und die
vorherigen Standards werden wiederhergestellt, wenn Sie das Paket deinstallieren. In der
[Kommandozeile](/docs/cli) steht, wo der Starter in jedem
Paket liegt.

### Paketmanager

Ein Paketmanager lädt Editora herunter, prüft den Download für Sie und installiert
neue Versionen zusammen mit Ihren anderen Updates. Die eigene Update-Prüfung von Editora meldet Ihnen,
dass es eine neuere Version gibt, und **Editora aktualisieren** zeigt den Befehl des Paketmanagers;
das Aktualisieren übernimmt der Paketmanager.

**Homebrew (Mac mit Apple Silicon).** Editora ist ein Cask in einem eigenen Tap. Intel-Macs
verwenden die oben genannte `macos-x64` `.dmg`.

```bash
brew install --cask adriandeleon/tap/editora   # install
brew upgrade --cask editora                    # update to the latest release
brew uninstall --cask editora                  # remove it
```

Das Cask installiert dieselbe signierte und notarisierte App wie die `.dmg` in den Ordner
„Programme“.

**apt (Debian, Ubuntu und ihre Ableger, x64).** Editora liegt in
[Vitrina](https://vitrina-project.dev), dem apt-Repository für Editora und seine
Schwester-Apps, signiert mit demselben Release-Schlüssel wie die Downloads (siehe
[Einen Download prüfen](#checking-a-download)). Fügen Sie das Repository einmal hinzu:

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

Dann:

```bash
sudo apt install editora      # install
sudo apt update && sudo apt install --only-upgrade editora   # update it
sudo apt remove editora       # remove it
```

Es installiert dieselbe `.deb` wie der Download, also gilt alles, was oben über die `.deb`
steht. Vitrina führt nur die neueste Version und übernimmt eine neue innerhalb
eines Tages nach ihrer Veröffentlichung. Eine `.deb`, die Sie früher von Hand installiert haben, wird
von `apt upgrade` an Ort und Stelle aktualisiert, sobald das Repository hinzugefügt ist.

Ein winget-Paket für Windows ist unterwegs, aber noch nicht verfügbar; bis dahin
verwenden Sie die `.msi`.

### Prüfen, ob es läuft

Fragen Sie den installierten Starter nach seiner Version. Er gibt die Version aus und beendet sich,
ohne ein Fenster zu öffnen:

| Paket | Befehl |
| --- | --- |
| `.deb`, apt, `.tar.gz` | `editora --version` |
| `.rpm` | `/opt/editora/bin/editora --version` |
| `.AppImage` | `./Editora-<version>-linux-x64.AppImage --version` |
| macOS (`.dmg` oder Homebrew) | `/Applications/Editora.app/Contents/MacOS/Editora --version` |
| Windows `.msi` | `editora-cli --version` (in einem neuen Terminal, damit der aktualisierte `PATH` gilt) |
| Portables Jar | `java -jar Editora-<version>-<platform>.jar --version` |

Starten Sie Editora dann aus Ihrem Menü, dem Launchpad oder dem Startmenü.
**`View: Doctor`** (**Ansicht: Doctor**, im Menü **Werkzeuge**) listet die Werkzeuge auf, die es auf Ihrem System gefunden hat;
siehe [Doctor](/docs/doctor).

### Erster Start

Die macOS-App ist mit einem Developer-ID-Zertifikat signiert und von Apple notarisiert.
Wenn Sie sie zum ersten Mal öffnen, fragt macOS einmal, ob eine aus dem Internet geladene App
geöffnet werden soll; klicken Sie auf **Öffnen**.

Das Windows-Installationsprogramm ist **nicht signiert**, daher hält SmartScreen die `.msi` an, bis Sie
sie zulassen, und die anschließende Administratorabfrage nennt als Herausgeber
*Unbekannt*. Die Schritte stehen unter
[Fehlerbehebung](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

### Einen Download prüfen

Jede Version führt die SHA-256-Prüfsumme jeder Datei in `checksums_sha256.txt` auf.
Laden Sie sie in denselben Ordner wie die Datei herunter, dann:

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

Die Linux-Downloads (`.deb`, `.rpm`, `.AppImage` und `.tar.gz`) haben jeweils
eine OpenPGP-Signatur daneben (`.asc`), erstellt mit dem Release-Schlüssel, der
der Version als `editora-signing-key.asc` beiliegt (Fingerabdruck
`8486 A7AF 4FC8 FEE9 3D83 CDB4 EA5F A138 C2C0 9C4A`):

```bash
gpg --import editora-signing-key.asc
gpg --verify Editora-<version>-linux-x64.deb.asc Editora-<version>-linux-x64.deb
```

Die `.rpm` und die `.deb` sind zusätzlich intern signiert, für `rpm -K`, dnf und
`debsig-verify`.

Jede Release-Datei hat außerdem eine Build-Provenienz-Attestierung: einen signierten Nachweis,
dass die Datei vom Release-Workflow des Editora-Repositorys aus dem
getaggten Commit gebaut wurde. Für die Windows-`.msi` ist das die einzige Signatur. Mit der
[GitHub CLI](https://cli.github.com/), auf jedem System:

```bash
gh attestation verify Editora-<version>-windows-x64.msi \
  --repo adriandeleon/Editora --source-ref refs/tags/v<version>
```

Verwenden Sie den Namen der Datei, die Sie heruntergeladen haben; der Befehl ist derselbe für die
`.dmg`, die Linux-Pakete und die Jars.

### Aktualisieren und entfernen

Editora sucht höchstens einmal am Tag nach einer neueren Version, und die Statusleiste
zeigt dann **Update: X.Y.Z**. Klicken Sie darauf oder auf **Update verfügbar** unter „Über Editora“, oder führen Sie
**Hilfe → Editora aktualisieren** (`help.updateEditora`) aus, um die Versionshinweise zu sehen und zu erfahren, wie Sie
diese Kopie von Editora aktualisieren. **Hilfe → Nach Updates suchen** fragt sofort nach und öffnet
dasselbe Panel, wenn es eine neuere Version findet. Editora erkennt, wie es installiert wurde (Homebrew, die
`.dmg`, die `.msi`, das apt-Repository, eine `.deb`, eine `.rpm`, das AppImage, ein
Tarball oder ein Jar), und zeigt die passende Zeile der Tabelle unten:

- **Bei einem Paketmanager** den Befehl, mit **Befehl kopieren**.
- **Bei einem Download** eine Schaltfläche **… herunterladen** für die Datei, die für Ihr System
  und Ihren Prozessor gebaut ist.

Editora installiert nichts und führt den Befehl nicht für Sie aus, und es
ersetzt nie Dateien, die einem Paketmanager gehören.

| Paket | Aktualisieren | Entfernen |
| --- | --- | --- |
| macOS `.dmg` | Ziehen Sie das neue Editora in „Programme“ und ersetzen Sie das alte | Bewegen Sie Editora aus „Programme“ in den Papierkorb |
| Homebrew-Cask | `brew upgrade --cask editora` | `brew uninstall --cask editora` (`~/.editora/` bleibt) |
| Windows `.msi` | Führen Sie die neue `.msi` aus; sie ersetzt die installierte Version | In den Windows-Einstellungen **Apps → Installierte Apps**, dann bei Editora **Deinstallieren** |
| `.deb` | `sudo apt install ./Editora-<version>-linux-x64.deb` | `sudo apt remove editora` |
| apt-Repository | `sudo apt update && sudo apt install --only-upgrade editora` | `sudo apt remove editora` |
| `.rpm` | `sudo dnf install ./Editora-<version>-linux-x64.rpm` | `sudo dnf remove editora` |
| `.AppImage` | Ersetzen Sie die Datei durch die neue | Löschen Sie die Datei |
| `.tar.gz` | Entpacken Sie das neue Tarball und führen Sie dessen `./install.sh` aus (mit `sudo` bei einer systemweiten Installation) | `./install.sh --uninstall` (mit `sudo` bei einer systemweiten Installation) |
| Portables Jar | Ersetzen Sie das Jar | Löschen Sie das Jar |

Wenn Sie Editora entfernen, bleiben Ihre Einstellungen im
[Konfigurationsordner](/docs/configuration) (`~/.editora/`) erhalten; löschen Sie auch diesen Ordner, um
sie zu entfernen.

### Oder aus dem Quellcode starten

Erfordert JDK 25+. Der Maven-Wrapper ist enthalten (unter Windows `mvnw.cmd` verwenden).

```bash
git clone https://github.com/adriandeleon/Editora.git
cd Editora
./mvnw javafx:run           # run the app
./mvnw -Pfatjar package     # build a self-contained jar
java -jar target/Editora-*.jar
```

## Einen Ordner oder eine Datei öffnen

Eine frische Installation startet mit der **Willkommensseite**. Oben fragt sie **Welche Tasten
kennen Ihre Finger?**: Klicken Sie auf Emacs, CUA, Sublime Text, VS Code oder IntelliJ
IDEA, und jedes Tastenkürzel in Editora folgt, oder auf **Emacs behalten**. Sie fragt nur einmal;
mit [Tastenbelegung wählen](#choose-your-keymap) weiter unten ändern Sie das später. Darunter
fragt **Nach neuen Versionen suchen?**, ob Editora einmal am Tag bei GitHub nach einer
neueren Version fragen darf (**Täglich suchen** oder **Nicht suchen**); nichts wird gesendet, bevor Sie
antworten, und unter **Einstellungen → Erweitert** ändern Sie das später. Die Schaltflächen darunter
sind der schnellste Einstieg:

- **Ordner öffnen…** öffnet einen Ordner als Projekt, mit seinem Dateibaum im
  Werkzeugfenster „Projekt“. Ein Klick öffnet den Ordnerdialog Ihres Systems; sein Tastenkürzel
  öffnet die eigene Ordnerabfrage von Editora, in die Sie den Pfad tippen. So arbeiten Sie üblicherweise an einer Codebasis; jedes Projekt
  bekommt sein eigenes Fenster und merkt sich seine geöffneten Dateien.
- **Datei öffnen…** öffnet eine einzelne Datei.
- **Neue Datei** beginnt einen leeren Puffer, und **Git-Repository klonen…** holt ein
  Repository und öffnet es.

Jede davon ist auch ein Befehl in der Palette. Öffnen Sie die Seite jederzeit wieder
mit **Hilfe → Willkommensseite** oder *Ansicht: Willkommensseite* in der Palette.

![Der Tab „Willkommen“ mit dem Editora-Logo, einer Start-Liste (Neue Datei, Datei öffnen, Ordner als Projekt öffnen, Git-Repository klonen, Befehlspalette) mit Tastenkürzeln sowie den Listen der zuletzt verwendeten Projekte und Dateien](/screenshots/docs/welcome.png "Die Willkommensseite: Öffnen Sie einen Ordner oder eine Datei, und ändern Sie Tastenbelegung oder Design auf derselben Seite.")

Die Seite zeigt auch die verwendete Tastenbelegung und das Design; klicken Sie auf eines davon, um es zu ändern.
Editora startet mit der Emacs-Tastenbelegung, daher lesen sich Tastenkürzel wie `C-x C-f`
(Ctrl+X, dann Ctrl+F) und `M-x` (Alt+X). Wählen Sie dort die Tastenbelegung VS Code, IntelliJ, Sublime
oder CUA, wenn Ihnen das lieber ist, und jedes angezeigte Tastenkürzel wechselt in die Schreibweise Ihrer
Plattform. Siehe [Tastenbelegungen & Tastenkürzel](/docs/keymaps).

Wenn Sie Editora erneut starten, während es läuft, öffnet sich kein zweiter Editor: Der
Start geht an den bereits laufenden. Und falls der Editor einmal anhält, ohne
normal geschlossen zu werden, bietet Ihnen der nächste Start Ihre ungespeicherten Änderungen wieder an; siehe
[Wiederherstellung nach einem Absturz](/docs/undo-history#crash-recovery).

## Tastenbelegung wählen

Editora bringt fünf Tastenbelegungen mit: **Emacs** (die Vorgabe), **CUA**, **Sublime Text**,
**VS Code** und **IntelliJ IDEA**. Die Willkommensseite fragt beim ersten
Start, welche. Um sie später zu ändern: Öffnen Sie die Einstellungen (das Zahnrad in der Symbolleiste
oder „Einstellungen“ in der Palette), gehen Sie zu **Tastenbelegungen** und wählen Sie eine aus. Die Änderung
wirkt sofort, und jedes Tastenkürzel, das in Menüs, Tooltips und der Palette angezeigt wird, folgt ihr.
Siehe [Tastenbelegungen & Tastenkürzel](/docs/keymaps).

### Die Tastenschreibweise lesen

Diese Dokumentation schreibt die Kürzel der Emacs-Tastenbelegung so, wie Emacs es tut:

- `C-` ist **Ctrl**, `M-` ist **Alt** (**Option** unter macOS), und `S-` ist
  **Shift**. `M-x` ist also Alt+X und `C-S-f` ist Ctrl+Shift+F.
- Ein Leerzeichen trennt die Schritte einer Folge: `C-x C-f` ist Ctrl+X, dann Ctrl+F.
- `C-g` bricht eine halb getippte Folge ab.

## Die ersten Schritte

Editora ist auf die Tastatur ausgelegt. Damit kommen Sie in Gang:

| Das tun | Emacs-Tastenbelegung | VS-Code-Tastenbelegung |
| --- | --- | --- |
| Die Befehlspalette öffnen (hier ist alles) | `M-x` | `Ctrl+Shift+P` oder `F1` |
| Eine Datei öffnen (über den Pfad; in VS Code über den Namen im Projekt) | `C-x C-f` | `Ctrl+P` |
| Speichern | `C-x C-s` | `Ctrl+S` |
| Zu einem Symbol in der Datei springen | `M-g i` | `Ctrl+Shift+O` |
| Zwischen geöffneten Dateien wechseln | `C-x b` | (Palette) |
| In der aktuellen Datei suchen | `C-s` | `Ctrl+F` |
| Überall suchen | `M-S-x` | `Ctrl+Shift+E` |
| Ein Lesezeichen umschalten | `C-c m` | (Palette) |
| Die Einstellungen öffnen | (Palette) | `Ctrl+,` |

Unter macOS verwendet die VS-Code-Tastenbelegung `Cmd`, wo die Tabelle `Ctrl` zeigt. Die Tastenbelegungen CUA,
Sublime Text und IntelliJ IDEA weichen stellenweise ab; die
Seite [Tastenkürzel](/keybindings) hat für jede einen Tab.

Lernen Sie diese nicht auswendig. Öffnen Sie die Palette, tippen Sie ein paar Buchstaben dessen, was Sie wollen,
und führen Sie es aus. Jeder Eintrag zeigt seine Taste, so lernen Sie die Tastenkürzel nebenbei. Die
vollständige Liste steht auf den Seiten [Befehle](/commands) und [Tastenkürzel](/keybindings).

![Die Befehlspalette über einer Java-Datei mit eingetipptem fold: View: Fold, Fold All, Toggle Fold und Fold Level 1 bis 5, jeweils mit ihrem Kürzel, darunter die Beschreibung der markierten Zeile und eine Hinweiszeile mit den Tasten](/screenshots/docs/command-palette.png "Tippen Sie ein paar Buchstaben in die Palette, und die passenden Befehle erscheinen mit ihren Tasten.")

Wenn Sie noch nicht wissen, *welche* Auswahlliste den gesuchten Befehl, die Datei oder das Symbol
enthält, führen Sie **Überall suchen** aus und tippen Sie den Namen. Siehe
[Navigation & Suche](/docs/navigation#search-everywhere).

Wenn Sie lieber stöbern als sich erinnern, gibt es auch eine **Menüleiste** (Datei / Bearbeiten /
Suchen / Ansicht / Navigieren / Code / Ausführen / Git / Werkzeuge / Fenster / Hilfe), die auf
denselben Befehlen aufbaut und bei jedem Eintrag dessen aktuelles Tastenkürzel zeigt. Ihr Menü **Hilfe**
verlinkt auf die Dokumentation der Version, die Sie verwenden, und enthält
**Tastenkürzel** (die Tasten jedes Befehls, durchsuchbar und änderbar) und
**Willkommensseite**. F10 öffnet die Menüleiste in den Tastenbelegungen Emacs und IntelliJ IDEA,
Ctrl+Shift+F10 in den anderen; siehe
[Menüs und Schaltflächen per Tastatur](/docs/keymaps#menus-and-buttons-from-the-keyboard).

Ein Befehl, der gerade nicht ausgeführt werden kann, bleibt aufgelistet und ausgegraut, statt
zu verschwinden, ob seine Funktion ausgeschaltet ist oder es nichts gibt, worauf er
wirken kann. Fahren Sie mit der Maus über eine ausgegraute Zeile, und sie sagt Ihnen, was davon zutrifft, und nennt den Befehl, der
das beheben würde. Dasselbe gilt in der Menüleiste, den Kontextmenüs und den
Dropdown-Listen: Beim Überfahren einer ausgegrauten Zeile erscheint der Grund, ein Screenreader liest ihn
mit der Zeile vor, und wenn Sie die Zeile wählen, steht er in der Statusleiste. (Unter macOS ist die Menüleiste
die des Systems, und eine Zeile dort ist nur deaktiviert.)

## Passen Sie es an

- **Designs & Schriften**: Öffnen Sie die Einstellungen und gehen Sie zu „Erscheinungsbild“. Editora Light und Dark
  sind das Standardpaar. **System** folgt der Hell- oder Dunkel-Einstellung Ihres
  Systems, ein High-Contrast-Paar erreicht ein Kontrastverhältnis von 7:1 oder besser, und weitere Designs und
  fünf mitgelieferte Schriften finden Sie in den Auswahllisten. Siehe [Designs & Schriften](/docs/themes-fonts).
- **Tastenbelegung**: Wechseln Sie die Tastenbelegung sofort unter **Einstellungen → Tastenbelegungen**, oder belegen Sie
  einzelne Befehle neu. Siehe [Tastenbelegungen & Tastenkürzel](/docs/keymaps).
- **Projekte**: standardmäßig an. *Projekt: Ordner öffnen…* (`C-x C-p` in der Emacs-Tastenbelegung)
  öffnet einen Ordner als Arbeitsbereich, jeden in einem eigenen Fenster, und **Neues
  Projekt aus Vorlage** legt eines von Grund auf an. Siehe
  [Projekte, Fenster & Dateien](/docs/workspace).

## Die größeren Funktionen einschalten

**Aus, bis Sie sie einschalten**, sind die Funktionen, die Code ausführen oder auf das
Netzwerk zugreifen. Aktivieren Sie die gewünschten in den Einstellungen:

- **[Plug-ins](/docs/plugins)**.
- **[KI-Unterstützung](/docs/ai)** und der **[MCP-Server](/docs/mcp)**.
- **[Einstellungssynchronisierung](/docs/settings-sync)**, um Snippets, Abkürzungen,
  Vorlagen, Ihr Wörterbuch und die von Ihnen geänderten Tastenkürzel zwischen Computern zu teilen
  (welche Tastenbelegung Sie verwenden, wird nicht synchronisiert).

**An, aber untätig, bis ihr Werkzeug installiert ist**, ist die größere Gruppe:
**[Git](/docs/git)**, **[GitHub](/docs/github)**,
**[Sprachserver](/docs/lsp)**, **[Debuggen](/docs/debugging)**,
**[Mermaid](/docs/markdown#mermaid-diagrams)**,
**[Diagramme](/docs/diagrams)** und **[Typst](/docs/typst)** sind standardmäßig
aktiviert, und ihre Schaltflächen und Panels erscheinen, sobald Editora den Befehl findet, den sie
brauchen (`git`, `gh`, einen Sprachserver, einen Debug-Adapter, `mmdc` und so weiter). Eine Datei,
deren Sprachserver fehlt, zeigt ein Banner, das anbietet, ihn zu installieren. Führen Sie
*Ansicht: Doctor* aus, um zu sehen, was gefunden wurde; siehe
[Doctor](/docs/doctor).

In einem Ordner, dem Sie nicht [vertraut](/docs/trusted-folders) haben, wartet ein Sprachserver,
der zum Laden den Build des Projekts ausführen müsste: Java startet
ohne seinen Maven- oder Gradle-Build, und die Server für Kotlin, Scala, Rust, Ruby, C# und
Clojure starten, sobald Sie auf **Ordner vertrauen** klicken.

Projekte, der **[HTTP-Client](/docs/http-client)**,
die **[HTML-Vorschau](/docs/html-live-preview)** und
die **[Persönlichen Notizen](/docs/bookmarks-notes)** sind von Anfang an aktiv und brauchen
nichts weiter.
