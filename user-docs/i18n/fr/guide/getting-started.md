---
title: Prise en main
description: "Installez Editora, ouvrez votre premier fichier et apprenez l’essentiel du travail au clavier."
source: a4694eb0183f
---

Installez Editora, ouvrez un dossier ou un fichier, et apprenez la poignée de
touches qui le rendent rapide.

## Installation

Chaque version propose des paquets natifs qui embarquent leur propre
environnement d’exécution Java : il n’y a rien d’autre à installer. Récupérez-les
sur la [page des versions](https://github.com/adriandeleon/Editora/releases/latest) (ou
avec le bouton adapté à votre système sur la [page d’accueil](/)), ou laissez un
gestionnaire de paquets télécharger et mettre à jour Editora pour vous.

| Votre système | Meilleur choix | Fonctionne aussi |
| --- | --- | --- |
| Mac avec Apple Silicon | [Homebrew](#package-managers), ou `Editora-<version>-macos-arm64.dmg` | |
| Mac Intel | `Editora-<version>-macos-x64.dmg` | |
| Windows x64 | `Editora-<version>-windows-x64.msi` | Le jar portable |
| Debian, Ubuntu, Mint (x64) | Le [dépôt apt](#package-managers) | Le `.deb`, l’`.AppImage`, le `.tar.gz` |
| Fedora, RHEL, openSUSE (x64) | `Editora-<version>-linux-x64.rpm` | L’`.AppImage`, le `.tar.gz` |
| Tout autre Linux (x64) | L’`.AppImage` ou le `.tar.gz` | Le jar portable |
| Linux arm64 | `Editora-<version>-linux-arm64.tar.gz` | Le jar portable |

Si vous avez déjà le JDK 25, il existe aussi un jar portable pour Linux x64,
Linux arm64 et Windows x64 (`Editora-<version>-linux-x64.jar`, etc.), à lancer
avec `java -jar` ; voir la [référence de la ligne de commande](/docs/cli). Chaque
jar est compilé pour sa plateforme : prenez celui qui correspond à votre système.

### macOS

Téléchargez le `.dmg` pour votre Mac (`macos-arm64` pour Apple Silicon, `macos-x64`
pour Intel), ouvrez-le et faites glisser Editora dans Applications.

### Windows

Lancez le `.msi` (x64). Il installe Editora pour tous les utilisateurs de
l’ordinateur, donc Windows demande les droits d’administrateur. L’installateur
vous laisse choisir le dossier et ajoute un groupe au menu Démarrer et un
raccourci sur le bureau.

### Linux

Choisissez le format qui convient à votre système. `.deb`, `.rpm` et `.AppImage`
sont uniquement x64 ; le `.tar.gz` existe en x64 et en arm64. Sous Debian et
Ubuntu, le [dépôt apt](#package-managers) installe le même `.deb` et le tient à
jour.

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

L’archive tar fonctionne aussi sur place, sans installation : `./Editora/bin/Editora`
depuis le dossier extrait. Pour arm64, utilisez `linux-arm64` dans le nom du
fichier et `cd editora-aarch64`.

Le `.deb` ajoute aussi une seconde entrée de menu, *Editora Expert Mode*, qui
ouvre un fichier dans une seule fenêtre avec un habillage minimal (voir les
[modes de concentration](/docs/workspace-layout#focus-modes)), et en fait
l’application par défaut de tout le système pour les fichiers texte et source.
Votre propre choix par utilisateur l’emporte toujours, et les applications par
défaut précédentes sont rétablies quand vous désinstallez le paquet. Voir la
[référence de la ligne de commande](/docs/cli) pour l’emplacement du lanceur
dans chaque paquet.

### Gestionnaires de paquets

Un gestionnaire de paquets télécharge Editora, vérifie le téléchargement pour
vous et installe les nouvelles versions avec vos autres mises à jour. La
recherche de mises à jour d’Editora vous signale qu’une version plus récente
existe, et **Mettre à jour Editora** affiche la commande du gestionnaire de
paquets ; c’est le gestionnaire de paquets qui fait la mise à jour.

**Homebrew (Mac avec Apple Silicon).** Editora est un cask dans son propre tap.
Les Mac Intel utilisent le `.dmg` `macos-x64` ci-dessus.

```bash
brew install --cask adriandeleon/tap/editora   # install
brew upgrade --cask editora                    # update to the latest release
brew uninstall --cask editora                  # remove it
```

Le cask installe dans Applications la même application signée et notarisée que
le `.dmg`.

**apt (Debian, Ubuntu et leurs dérivées, x64).** Editora se trouve dans
[Vitrina](https://vitrina-project.dev), le dépôt apt d’Editora et de ses
applications sœurs, signé avec la même clé de publication que les
téléchargements (voir [Vérifier un téléchargement](#checking-a-download)).
Ajoutez le dépôt une fois :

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

Ensuite :

```bash
sudo apt install editora      # install
sudo apt update && sudo apt install --only-upgrade editora   # update it
sudo apt remove editora       # remove it
```

Il installe le même `.deb` que le téléchargement, donc tout ce qui est dit du
`.deb` ci-dessus reste valable. Vitrina ne propose que la dernière version, et
récupère une nouvelle version dans la journée qui suit sa publication. Un `.deb`
que vous avez installé à la main auparavant est mis à niveau sur place par
`apt upgrade` une fois le dépôt ajouté.

Un paquet winget pour Windows est en préparation mais pas encore disponible ;
en attendant, utilisez le `.msi`.

### Vérifier qu’il fonctionne

Demandez sa version au lanceur installé. Il affiche la version et se termine
sans ouvrir de fenêtre :

| Paquet | Commande |
| --- | --- |
| `.deb`, apt, `.tar.gz` | `editora --version` |
| `.rpm` | `/opt/editora/bin/editora --version` |
| `.AppImage` | `./Editora-<version>-linux-x64.AppImage --version` |
| macOS (`.dmg` ou Homebrew) | `/Applications/Editora.app/Contents/MacOS/Editora --version` |
| Windows `.msi` | `editora-cli --version` (dans un nouveau terminal, pour que le `PATH` mis à jour s’applique) |
| Jar portable | `java -jar Editora-<version>-<platform>.jar --version` |

Lancez ensuite Editora depuis votre menu, le Launchpad ou le menu Démarrer.
**`View: Doctor`** (dans le menu Outils) liste les outils qu’il a trouvés sur
votre système ; voir [Doctor](/docs/doctor).

### Premier lancement

L’application macOS est signée avec un certificat Developer ID et notarisée par
Apple. La première fois que vous l’ouvrez, macOS demande une fois s’il faut
ouvrir une application téléchargée depuis Internet ; cliquez sur **Ouvrir**.

L’installateur Windows n’est **pas signé** : SmartScreen bloque donc le `.msi`
jusqu’à ce que vous l’autorisiez, et l’invite d’administrateur qui suit indique
l’éditeur comme *Inconnu*. Les étapes sont dans
[Dépannage](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

### Vérifier un téléchargement

Chaque version liste le SHA-256 de chaque fichier dans `checksums_sha256.txt`.
Téléchargez-le dans le même dossier que le fichier, puis :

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

Les téléchargements Linux (`.deb`, `.rpm`, `.AppImage` et `.tar.gz`) sont chacun
accompagnés d’une signature OpenPGP (`.asc`), faite avec la clé de publication
jointe à la version sous le nom `editora-signing-key.asc` (empreinte
`8486 A7AF 4FC8 FEE9 3D83 CDB4 EA5F A138 C2C0 9C4A`) :

```bash
gpg --import editora-signing-key.asc
gpg --verify Editora-<version>-linux-x64.deb.asc Editora-<version>-linux-x64.deb
```

Le `.rpm` et le `.deb` sont aussi signés en interne, pour `rpm -K`, dnf et
`debsig-verify`.

Chaque fichier de version a aussi une attestation de provenance du build : un
enregistrement signé attestant que le fichier a été compilé par le workflow de
publication du dépôt Editora à partir du commit étiqueté. Pour le `.msi` Windows,
c’est la seule signature. Avec la [CLI GitHub](https://cli.github.com/), sur
n’importe quel système :

```bash
gh attestation verify Editora-<version>-windows-x64.msi \
  --repo adriandeleon/Editora --source-ref refs/tags/v<version>
```

Utilisez le nom du fichier que vous avez téléchargé ; la commande est la même
pour le `.dmg`, les paquets Linux et les jars.

### Mettre à jour et désinstaller

Editora recherche une version plus récente au plus une fois par jour, et la
barre d’état affiche alors **Mise à jour : X.Y.Z**. Cliquez dessus, ou sur
**Mise à jour disponible** dans À propos, ou lancez **Aide → Mettre à jour
Editora** (`help.updateEditora`), pour voir les notes de version et comment
mettre à jour cette copie d’Editora. **Aide → Rechercher des mises à jour**
interroge immédiatement, et ouvre le même panneau quand il trouve une version
plus récente. Editora sait comment il a été installé (Homebrew, le `.dmg`, le
`.msi`, le dépôt apt, un `.deb`, un `.rpm`, l’AppImage, une archive tar ou un
jar) et affiche la ligne correspondante du tableau ci-dessous :

- **Pour un gestionnaire de paquets,** la commande, avec **Copier la commande**.
- **Pour un téléchargement,** un bouton **Télécharger** pour le fichier conçu
  pour votre système et votre processeur.

Editora n’installe rien et n’exécute pas la commande à votre place, et il ne
remplace jamais des fichiers qui appartiennent à un gestionnaire de paquets.

| Paquet | Mettre à jour | Désinstaller |
| --- | --- | --- |
| macOS `.dmg` | Faites glisser le nouvel Editora dans Applications et remplacez l’ancien | Déplacez Editora d’Applications vers la Corbeille |
| Cask Homebrew | `brew upgrade --cask editora` | `brew uninstall --cask editora` (`~/.editora/` reste) |
| Windows `.msi` | Lancez le nouveau `.msi` ; il remplace la version installée | Dans les Paramètres Windows, **Applications → Applications installées**, puis **Désinstaller** pour Editora |
| `.deb` | `sudo apt install ./Editora-<version>-linux-x64.deb` | `sudo apt remove editora` |
| Dépôt apt | `sudo apt update && sudo apt install --only-upgrade editora` | `sudo apt remove editora` |
| `.rpm` | `sudo dnf install ./Editora-<version>-linux-x64.rpm` | `sudo dnf remove editora` |
| `.AppImage` | Remplacez le fichier par le nouveau | Supprimez le fichier |
| `.tar.gz` | Extrayez la nouvelle archive tar et lancez son `./install.sh` (avec `sudo` pour une installation système) | `./install.sh --uninstall` (avec `sudo` pour une installation système) |
| Jar portable | Remplacez le jar | Supprimez le jar |

Désinstaller Editora laisse vos paramètres dans le
[dossier de configuration](/docs/configuration) (`~/.editora/`) ; supprimez aussi
ce dossier pour les effacer.

### Ou exécuter depuis les sources

Nécessite le JDK 25 ou plus récent. Le wrapper Maven est inclus (utilisez
`mvnw.cmd` sous Windows).

```bash
git clone https://github.com/adriandeleon/Editora.git
cd Editora
./mvnw javafx:run           # run the app
./mvnw -Pfatjar package     # build a self-contained jar
java -jar target/Editora-*.jar
```

## Ouvrir un dossier ou un fichier

Une nouvelle installation s’ouvre sur la page **Bienvenue**. En haut, elle
demande **Quelles touches vos doigts connaissent-ils ?** : cliquez sur Emacs,
CUA, Sublime Text, VS Code ou IntelliJ IDEA et tous les raccourcis d’Editora
suivent, ou sur **Garder Emacs**. Elle ne le demande qu’une fois ;
[Choisir votre jeu de raccourcis](#choose-your-keymap) ci-dessous permet de le
changer plus tard. En dessous, **Rechercher les nouvelles versions ?** demande si
Editora peut interroger GitHub une fois par jour pour une version plus récente
(**Rechercher chaque jour** ou **Ne pas rechercher**) ; rien n’est envoyé avant
votre réponse, et **Paramètres → Avancé** permet de changer ce choix plus tard.
Les boutons en dessous sont le moyen le plus rapide de commencer :

- **Ouvrir un dossier…** ouvre un dossier comme projet, avec son arborescence de
  fichiers dans la fenêtre d’outils Projet. Un clic ouvre la boîte de dialogue
  de dossiers de votre système ; son raccourci ouvre l’invite de dossier
  d’Editora, où vous tapez le chemin. C’est la façon habituelle de travailler sur une base de code ;
  chaque projet a sa propre fenêtre et se souvient de ses fichiers ouverts.
- **Ouvrir un fichier…** ouvre un seul fichier.
- **Nouveau fichier** crée un tampon vide, et **Cloner un dépôt Git…** récupère
  un dépôt et l’ouvre.

Chacun de ces boutons est aussi une commande de la palette. Rouvrez la page à
tout moment avec **Aide → Page d’accueil** ou *Affichage : Page d’accueil* dans la
palette.

![L’onglet Bienvenue avec le logo d’Editora, une liste Démarrer (Nouveau fichier, Ouvrir un fichier, Ouvrir un dossier comme projet, Cloner un dépôt Git, Palette de commandes) avec les raccourcis, et les listes Projets récents et Fichiers récents](/screenshots/docs/welcome.png "La page d’accueil : ouvrez un dossier ou un fichier, et changez de jeu de raccourcis ou de thème depuis la même page.")

La page affiche aussi le jeu de raccourcis et le thème utilisés ; cliquez sur
l’un ou l’autre pour le changer. Editora démarre avec le jeu de raccourcis
Emacs, donc les raccourcis s’écrivent comme `C-x C-f` (Ctrl+X, puis Ctrl+F) et
`M-x` (Alt+X). Choisissez-y le jeu VS Code, IntelliJ, Sublime ou CUA si vous
préférez, et tous les raccourcis affichés passent à la notation de votre
plateforme. Voir [Clavier et raccourcis](/docs/keymaps).

Relancer Editora alors qu’il est déjà ouvert n’ouvre pas un second éditeur :
le lancement est transmis à celui qui tourne déjà. Et si l’éditeur s’arrête un
jour sans se fermer normalement, le lancement suivant vous propose de récupérer
vos modifications non enregistrées ; voir la
[récupération après plantage](/docs/undo-history#crash-recovery).

## Choisir votre jeu de raccourcis

Editora propose cinq jeux de raccourcis : **Emacs** (par défaut), **CUA**,
**Sublime Text**, **VS Code** et **IntelliJ IDEA**. La page Bienvenue vous
demande lequel au premier lancement. Pour en changer plus tard : ouvrez les
Paramètres (l’engrenage dans la barre d’outils, ou « Paramètres » dans la
palette), allez dans **Raccourcis clavier** et choisissez-en un. Le changement
est immédiat, et tous les raccourcis affichés dans les menus, les infobulles et
la palette le suivent. Voir [Clavier et raccourcis](/docs/keymaps).

### Lire la notation des touches

Cette documentation écrit les combinaisons du jeu Emacs à la manière d’Emacs :

- `C-` est **Ctrl**, `M-` est **Alt** (**Option** sous macOS) et `S-` est
  **Shift**. Ainsi `M-x` est Alt+X et `C-S-f` est Ctrl+Shift+F.
- Une espace sépare les étapes d’une séquence : `C-x C-f` est Ctrl+X, puis Ctrl+F.
- `C-g` annule une séquence à moitié tapée.

## Premiers pas

Editora privilégie le clavier. Voici de quoi démarrer :

| Action | Jeu Emacs | Jeu VS Code |
| --- | --- | --- |
| Ouvrir la palette de commandes (tout s’y trouve) | `M-x` | `Ctrl+Shift+P` ou `F1` |
| Ouvrir un fichier (par chemin ; dans VS Code, par nom dans le projet) | `C-x C-f` | `Ctrl+P` |
| Enregistrer | `C-x C-s` | `Ctrl+S` |
| Aller à un symbole du fichier | `M-g i` | `Ctrl+Shift+O` |
| Passer d’un fichier ouvert à l’autre | `C-x b` | (palette) |
| Rechercher dans le fichier actuel | `C-s` | `Ctrl+F` |
| Rechercher partout | `M-S-x` | `Ctrl+Shift+E` |
| Ajouter ou retirer un signet | `C-c m` | (palette) |
| Ouvrir les Paramètres | (palette) | `Ctrl+,` |

Sous macOS, le jeu VS Code utilise `Cmd` là où le tableau indique `Ctrl`. Les
jeux CUA, Sublime Text et IntelliJ IDEA diffèrent par endroits ; la page
[Raccourcis clavier](/keybindings) a un onglet pour chacun.

Ne les apprenez pas par cœur. Ouvrez la palette, tapez quelques lettres de ce
que vous voulez et lancez-le. Chaque entrée affiche sa touche, si bien que vous
apprenez les raccourcis au fil de l’eau. La liste complète se trouve sur les
pages [Commandes](/commands) et [Raccourcis clavier](/keybindings).

![La palette de commandes sur un fichier Java avec fold saisi : View: Fold, Fold All, Toggle Fold et Fold Level 1 à 5, chacune avec sa combinaison, la description de la ligne en surbrillance en dessous et une ligne d’aide nommant les touches](/screenshots/docs/command-palette.png "Tapez quelques lettres dans la palette et les commandes correspondantes apparaissent avec leurs touches.")

Si vous ne savez pas encore *quel* sélecteur contient la commande, le fichier
ou le symbole que vous cherchez, lancez **Rechercher partout** et tapez son nom.
Voir [Navigation et recherche](/docs/navigation#search-everywhere).

Si vous préférez parcourir plutôt que vous souvenir, il existe aussi une
**barre de menus** (Fichier / Édition / Rechercher / Affichage / Naviguer / Code /
Exécuter / Git / Outils / Fenêtre / Aide) construite sur les mêmes commandes,
chaque élément affichant son raccourci actuel. Son menu **Aide** mène à la
documentation de la version que vous utilisez, et contient **Raccourcis
clavier** (les touches de chaque commande, consultables et modifiables) et
**Page d’accueil**. F10 ouvre la barre de menus dans les jeux Emacs et IntelliJ
IDEA, et Ctrl+Shift+F10 dans les autres ; voir
[Menus et boutons au clavier](/docs/keymaps#menus-and-buttons-from-the-keyboard).

Une commande qui ne peut pas s’exécuter pour l’instant reste dans la liste,
grisée, au lieu de disparaître, que sa fonctionnalité soit désactivée ou qu’elle
n’ait rien sur quoi agir. Survolez une ligne grisée et elle vous dit laquelle de
ces raisons s’applique, et nomme la commande qui y remédierait. Il en va de même
dans la barre de menus, les menus contextuels et les listes déroulantes :
survoler une ligne grisée affiche la raison, un lecteur d’écran l’entend avec la
ligne, et choisir la ligne l’indique dans la barre d’état. (Sous macOS, la barre
de menus est celle du système, et une ligne y est seulement désactivée.)

## Personnaliser Editora

- **Thèmes et polices** : ouvrez les Paramètres et allez dans Apparence.
  Editora Light et Dark forment la paire par défaut. **Système** suit le paramètre
  clair ou sombre de votre système, une paire à contraste élevé (High Contrast)
  atteint un rapport de 7:1 ou mieux, et d’autres thèmes ainsi que cinq polices
  incluses se trouvent dans les sélecteurs. Voir [Thèmes et polices](/docs/themes-fonts).
- **Jeu de raccourcis** : changez de jeu à chaud dans **Paramètres → Raccourcis
  clavier**, ou réaffectez des commandes une à une. Voir
  [Clavier et raccourcis](/docs/keymaps).
- **Projets** : activés par défaut. *Projet : Ouvrir un dossier…* (`C-x C-p`
  dans le jeu Emacs) ouvre un dossier comme espace de travail, chacun dans sa
  propre fenêtre, et **Nouveau projet à partir d’un modèle** en crée un de toutes
  pièces. Voir [Projets, fenêtres et fichiers](/docs/workspace).

## Activer les grandes fonctionnalités

**Désactivées tant que vous ne les activez pas** : les fonctionnalités qui
exécutent du code ou accèdent au réseau. Activez celles que vous voulez dans
les Paramètres :

- **[Extensions](/docs/plugins)**.
- **[Assistance IA](/docs/ai)** et le **[serveur MCP](/docs/mcp)**.
- **[Synchronisation des paramètres](/docs/settings-sync)**, pour partager entre
  ordinateurs les extraits, les abréviations, les modèles, votre dictionnaire et
  les raccourcis que vous avez modifiés (le jeu de raccourcis que vous utilisez
  n’est pas synchronisé).

**Activées, mais en sommeil tant que leur outil n’est pas installé** : c’est le
groupe le plus large. **[Git](/docs/git)**, **[GitHub](/docs/github)**, les
**[serveurs de langage](/docs/lsp)**, le **[débogage](/docs/debugging)**,
**[Mermaid](/docs/markdown#mermaid-diagrams)**, les
**[diagrammes](/docs/diagrams)** et **[Typst](/docs/typst)** sont activés par
défaut, et leurs boutons et panneaux apparaissent dès qu’Editora trouve la
commande dont ils ont besoin (`git`, `gh`, un serveur de langage, un adaptateur
de débogage, `mmdc`, etc.). Un fichier dont le serveur de langage manque affiche
un bandeau qui propose de l’installer. Lancez *Affichage : Doctor* pour voir ce
qui a été trouvé ; voir [Doctor](/docs/doctor).

Dans un dossier que vous n’avez pas [approuvé](/docs/trusted-folders), un
serveur de langage qui devrait lancer le build du projet pour le charger
attend : Java démarre sans son build Maven ou Gradle, et les serveurs Kotlin,
Scala, Rust, Ruby, C# et Clojure démarrent dès que vous cliquez sur
**Approuver le dossier**.

Les projets, le **[client HTTP](/docs/http-client)**,
l’**[aperçu HTML](/docs/html-live-preview)** et les
**[notes personnelles](/docs/bookmarks-notes)** sont actifs dès le départ et
n’ont besoin de rien d’autre.
