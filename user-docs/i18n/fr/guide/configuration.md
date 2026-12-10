---
title: Configuration
description: "Le dossier de configuration, settings.json, l’état de session, et comment les exporter ou les réinitialiser."
source: 865b15f87257
---

Editora conserve les préférences et l’état de session dans un dossier de configuration. La plupart des paramètres
ont une interface dans la fenêtre Paramètres ; tout ce qui se trouve en dessous est du texte brut que vous pouvez
modifier à la main.

## La fenêtre Paramètres

Ouvrez-la avec **Affichage : Paramètres** (`view.settings` : `Ctrl+,` dans les raccourcis CUA, Sublime
et VS Code, `Ctrl+Alt+S` dans IntelliJ, `⌘,` dans les quatre sous macOS). La
barre latérale regroupe les pages, chacune avec une icône devant son nom (les pages qui ont une icône ailleurs dans Editora, comme Git ou Terminal,
utilisent la même) ; une page dont la fonction est encore en bêta (IA, Agent IA, Actions IA, Distant, Synchronisation, Serveur
MCP, Extensions) porte une pastille **Beta** dans la barre latérale et à côté de son titre, et GitLab, encore plus
précoce, une pastille **Alpha**. Chaque
titre de page a un lien **?** qui ouvre la documentation de cette page pour la
version d’Editora que vous utilisez. La fenêtre tient dans sa largeur minimale de 900 px dans
toutes les langues.

![La fenêtre Paramètres sur sa page Apparence : les boutons de portée Utilisateur et Projet, un champ de recherche, une barre latérale de pages avec leurs icônes, et les paramètres de langue, de police, de thème et de thème de l’éditeur de la page au-dessus d’un aperçu en direct](/screenshots/docs/settings.png "La fenêtre Paramètres : les pages dans la barre latérale, chacune avec son icône.")

- Les modifications s’appliquent à mesure que vous les faites. Il n’y a pas de bouton OK ni Enregistrer, et le pied
  de fenêtre le dit. Chaque paramètre est aussi une commande de la palette ; voir
  [Les paramètres depuis la palette](#settings-from-the-palette).
- La première fois, la fenêtre s’ouvre centrée sur la fenêtre de l’éditeur. Ensuite, elle
  reste là où vous l’avez mise pour le reste de la session.
- Un champ de texte s’applique quand vous appuyez sur Enter, quand vous le quittez et quand vous
  fermez la fenêtre.
- Un champ numérique accepte un nombre entier dans sa plage. Un nombre hors plage, ou
  tout autre texte, reste dans le champ, marqué en rouge, avec une infobulle qui indique la
  plage ; le paramètre garde sa valeur jusqu’à ce que vous corrigiez le texte ou utilisiez les flèches.
- Toute autre saisie inutilisable, comme une liste de règles, un motif TODO, un
  hôte ou un port Distant, une URL de registre d’extensions ou une branche de synchronisation, colore aussi son
  champ en rouge avec la raison et garde ce que vous avez tapé.
- Les lignes qui ne comptent que lorsqu’un interrupteur est activé sont grisées tant qu’il est désactivé,
  avec la note *Activez « … » pour modifier ces paramètres.* C’est vrai sur chaque
  page. Un interrupteur désactivé est dessiné de façon à se voir dans tous les thèmes, et un
  interrupteur indisponible est gris.
- Les éditeurs de listes (Extraits, Modèles, Abréviations, Outils externes et
  sites Distant) enregistrent eux aussi chaque modification à mesure ; seul Macros garde Enregistrer
  et Rétablir. Supprimer une entrée d’une liste demande d’abord *Supprimer « … » ?*, avec
  Annuler comme bouton par défaut.
- Chaque liste d’une page (Abréviations, Outils externes, Macros et leurs étapes,
  Modèles, Extraits, le dictionnaire personnel, les dossiers approuvés, les listes de la barre
  d’outils, les sites Distant, les afficheurs de types et les autres) a un menu contextuel avec
  ce que ses boutons font à une ligne : Modifier…, Renommer…, Monter et Descendre, Supprimer,
  Désactiver ou Activer, et Copier là où la ligne contient du texte. La touche Menu ou Shift+F10
  l’ouvre sur la ligne sélectionnée. Les commandes **Liste** (*Liste : Ouvrir*,
  *Liste : Copier*, *Liste : Renommer…*, *Liste : Activer ou désactiver*, *Liste : Supprimer*,
  *Liste : Monter*, *Liste : Descendre*) font la même chose depuis la palette ou une touche que
  vous choisissez, en amenant d’abord la fenêtre Paramètres au premier plan.
- Les boutons et liens de la fenêtre qui agissent sont aussi des commandes, comme
  **Paramètres : Tout réinitialiser…**, **Paramètres : Restaurer une sauvegarde des paramètres…**,
  **Paramètres : Ouvrir l’aide de la page affichée** et **Paramètres : Activer ou désactiver Modifiés seulement**.
- La page Éditeur est regroupée en Affichage, Édition, Presse-papiers, Indentation et
  Enregistrement, suivis de Performances, Journaux, CSV, Aperçus de fichiers et Exportation et impression.
  Mises à jour, Dossiers approuvés et
  [Afficher le journal de l’application…](/docs/troubleshooting#seeing-errors-in-a-packaged-build)
  se trouvent sur la page Avancé.
- La **Langue** de la page Apparence définit la langue de l’interface :
  **Automatique (système)**, qui suit la langue du système et se rabat sur
  l’anglais, ou l’anglais, l’espagnol, le français, l’allemand, l’italien, le portugais, le néerlandais,
  le polonais, le russe, le chinois simplifié ou le hindi. Chaque
  menu, boîte de dialogue et message est traduit dans chacune d’elles. Le hindi utilise une police
  fournie avec Editora ; le chinois est dessiné avec la police chinoise de votre système.
- Quelques paramètres ne s’appliquent qu’au démarrage d’Editora : la **Langue** de la
  page Apparence, la fusion de la barre de menus dans la barre de titre, et l’activation ou la désactivation
  des extensions. Dès que vous en modifiez un, sa ligne indique qu’il s’applique après un redémarrage, et
  le pied de fenêtre affiche *Redémarrez Editora pour appliquer N modifications.* avec un bouton **Redémarrer maintenant**.
  Redémarrer maintenant, ou **Application :
  Redémarrer** (`app.restart`) dans la palette, quitte de la manière habituelle, en posant la question des
  fichiers non enregistrés, et relance Editora ; annuler la fermeture annule le
  redémarrage.

### Les paramètres depuis la palette

Chaque paramètre peut être modifié sans ouvrir la fenêtre. La plupart des pages ont une
commande qui liste les paramètres de la page par leur nom avec leurs valeurs : choisissez-en un pour
l’inverser, choisir parmi ses options ou taper sa valeur.

| Commande | Couvre |
| --- | --- |
| **Terminal : Modifier un paramètre…** | Le shell, le thème, la taille du texte, le curseur, les notifications du bureau et le reste de la page Terminal |
| **Débogage : Modifier un paramètre…** | La page Débogage |
| **LSP : Modifier un paramètre de langage…** | ShellCheck et shfmt, le formatage XML et HTML, ESLint et les formateurs, les actions à l’enregistrement |
| **Build : Modifier un paramètre…** | La commande de chaque outil de build, le JDK par défaut de Maven, Node.js, la compilation avant l’exécution |
| **Chiffrement : Modifier un paramètre…** | La page Chiffrement |
| **Synchronisation des paramètres : Modifier un paramètre…** | La page Synchronisation |
| **Web : Modifier un paramètre…** | Les scripts du client HTTP et le navigateur qu’il ouvre |
| **Éditeur : Modifier un paramètre PDF…** | L’orientation, les marges et la taille de police du code des PDF exportés et imprimés |

Les paramètres isolés ont leur propre commande, parmi lesquelles **Affichage :
Activer/désactiver un aperçu de fichier…**, **Affichage : Activer/désactiver le retour à la ligne dans la prose**, **Affichage : Activer/désactiver
l’ampoule des corrections**, **Affichage : Activer/désactiver le compteur de problèmes**, **GitHub : Définir la commande
gh…**, **Distant : Définir le moteur de conteneurs…**, **Orthographe : Définir la langue
par défaut…**, **IA : Définir la clé d’API…** (saisie dans un champ de points), **Agent IA : Définir
la commande d’un client…** et **Markdown Lint : Définir la gravité d’une règle…**.

Chacune conserve ce que conserverait sa ligne dans Paramètres, et une fenêtre Paramètres ouverte affiche
la modification aussitôt. La question posée avant de coller plusieurs lignes dans un terminal
n’a pas de commande : elle vous protège, donc seule sa ligne la désactive.

### Paramètres que vous avez modifiés

Une ligne dont la valeur diffère de la valeur par défaut porte un marqueur sur son bord d’attaque,
et un lecteur d’écran la lit comme « Modifié ». La barre latérale indique à côté de chaque page
combien de ses paramètres diffèrent de la valeur par défaut.

Une ligne modifiée a un lien **Rétablir la valeur par défaut** sous son texte, et le même
élément dans son menu contextuel. Il remet les paramètres de cette ligne à leurs
valeurs par défaut et ne touche à aucune autre ligne. Les clés d’API et les limites de l’historique
local ne sont jamais marquées ni réinitialisées ligne par ligne. Une ligne réinitialisée par erreur revient
avec [Édition : Annuler la dernière suppression](/docs/undo-history#undo-last-removal), lancée depuis
la fenêtre de l’éditeur.

L’interrupteur **Modifiés** à côté du champ de recherche ne liste que les paramètres qui
diffèrent de leur valeur par défaut ; taper `@modified` dans la recherche fait de même. Une
ligne que vous remettez à sa valeur par défaut quitte la liste.

Dans une fenêtre de projet, le sélecteur **Modifier les paramètres de Tous les projets | Ce projet : nom**
en haut de la fenêtre choisit de qui les pages modifient les paramètres ; voir
[Dans un projet](#inside-a-project).

![La fenêtre Paramètres avec Modifiés activé : la page Éditeur n’affiche que ses quatre paramètres modifiés, Afficher la minicarte et Défilement collant désactivés, Renvoyer les longues lignes dans le code activé et Taille de tabulation 2, chacun avec Rétablir la valeur par défaut, et les catégories sans modification grisées dans la barre latérale](/screenshots/docs/settings-changed.png "Les paramètres filtrés sur les valeurs que vous avez modifiées.")

### Recherche

Le champ de recherche en haut de la barre latérale trouve un paramètre par son titre, sa
description, les noms de sa carte et de sa page, les options d’une liste et des mots-clés
supplémentaires. Chaque mot que vous tapez doit apparaître, dans n’importe quel ordre. Les pages sans correspondance
sont grisées dans la barre latérale, et les lignes dont le titre ou la description correspond sont
teintées.

La page qui correspond le mieux s’ouvre. Une correspondance dans le titre d’une ligne compte plus
qu’une dans sa description ou ses mots-clés, et un mot entier plus qu’une partie de mot ;
les mots qui désignent une page (*keymaps*, *build tools*) ouvrent cette page. Certains paramètres
se trouvent aussi sous d’autres noms : *zoom* trouve Taille de police, *line endings* et *crlf*
la ligne EditorConfig (fin de ligne), *encoding* son jeu de caractères, *hotkey* et
*keybinding* les raccourcis, *colour scheme* les thèmes, *soft wrap* les lignes de
retour à la ligne, et *gutter* les numéros de ligne. Un nom de commande trouve la page Raccourcis clavier et
place vos mots dans son filtre de raccourcis.

- `Ctrl+F` (`Cmd+F` sous macOS) va au champ de recherche depuis n’importe où dans la
  fenêtre. Taper une lettre ou un chiffre pendant que la barre latérale a le focus lance une
  recherche, et Down dans le champ de recherche revient à la barre latérale.
- Escape efface la recherche ; un second Escape ferme la fenêtre.
- `@modified` dans le champ de recherche n’affiche que les paramètres que vous avez modifiés ; voir
  [Paramètres que vous avez modifiés](#settings-you-changed).
- Une commande qui ouvre Paramètres sur une page, comme **Extrait : Gérer…** ou
  **Synchronisation des paramètres : Configurer…**, efface d’abord la recherche. Rouvrir la fenêtre
  garde la dernière recherche, sélectionnée pour que la saisie la remplace.

## Dossier de configuration

Le dossier est choisi selon cet ordre de priorité :

| Source | Emplacement |
| --- | --- |
| `--config-dir <path>` (CLI) | ce chemin |
| option `--dev` | `~/.editora-dev/` |
| `EDITORA_CONFIG_DIR` (variable d’environnement) | ce chemin |
| par défaut | `~/.editora/` |

`--dev` l’emporte sur la variable, si bien qu’un lancement de développement n’utilise jamais votre dossier
de tous les jours ; pour lancer une instance de développement sur un autre dossier, nommez-le avec
`--config-dir`.

`~` est votre dossier personnel ; sous Windows, c’est `%USERPROFILE%`, donc le dossier par défaut
est `%USERPROFILE%\.editora`.

Utilisez `--dev` pour lancer une instance de développement qui ne touche jamais à vos paramètres
ni à votre session de tous les jours. Le chemin actif est affiché dans **À propos d’Editora**. Voir la
[référence de la ligne de commande](/docs/cli) pour toutes les options.

### Deux éditeurs sur un même dossier de configuration

Un second lancement va normalement à l’éditeur déjà en cours d’exécution sur le même
dossier de configuration, si bien qu’un dossier a un seul processus. En démarrer un autre avec
[`--new-instance`](/docs/cli#one-editor-not-two) donne deux processus qui partagent
le dossier. C’est sans risque : chacun n’écrit que ce qu’il a modifié, donc les paramètres,
sessions, projets, notes, signets, points d’arrêt, macros, le dictionnaire et
l’historique local des deux sont conservés.

Le second processus affiche une seule fois un avis dans sa barre d’état. Une modification faite dans
un processus n’apparaît dans l’autre qu’après le redémarrage de celui-ci, et quand les deux
modifient le même paramètre ou la même entrée, le dernier enregistré l’emporte.
La [Synchronisation des paramètres](/docs/settings-sync) ne s’exécute que dans le premier processus.

## Fichiers

| Fichier | Contenu |
| --- | --- |
| `settings.json` | Préférences : police, thème, raccourcis clavier, taille de tabulation, options d’affichage, enregistrement automatique, raccourcis redéfinis. Jamais les clés d’API de l’IA |
| `workspace-state.json` | Session de la fenêtre sans projet : fichiers ouverts, replis, disposition des fenêtres d’outils, géométrie de la fenêtre, et l’[interpréteur Python](/docs/python#the-python-interpreter) choisi pour les fichiers isolés |
| `windows/<id>.json` | Session de chaque fenêtre sans projet supplémentaire |
| `recent-files.json` | Liste des fichiers récents |
| `search-history.json` | Vos requêtes récentes de [Rechercher dans les fichiers](/docs/navigation#find-in-files) |
| `agent-sessions.json` | Vos conversations récentes avec l’[Agent IA](/docs/ai#ai-agent), pour pouvoir les reprendre. Le titre de chacune est tiré de sa première invite |
| `projects.json` + `projects/<id>.json` | Index des projets et session de chaque projet, y compris l’[interpréteur Python](/docs/python#the-python-interpreter) choisi pour lui |
| `bookmarks.json` | Signets (par projet) |
| `notes.json` | Notes personnelles (par projet) |
| `reviews.json` | Fils de [Revue de code](/docs/code-review) (par dépôt) |
| `breakpoints.json` | Points d’arrêt du débogueur (par projet) |
| `debug-adapters.json` | Vos propres [adaptateurs de débogage](/docs/debugging-adapters#debug-adapters-of-your-own), ouverts par **Débogage : Modifier les adaptateurs de débogage** |
| `languages.json`, `grammars/*.json` | Vos propres [langages](/docs/languages#languages-of-your-own) et leurs grammaires TextMate, ouverts par **Langages : Modifier vos langages** |
| `language-servers.json` | Vos propres [serveurs de langage](/docs/lsp#language-servers-of-your-own), ouverts par **LSP : Modifier les serveurs de langage** |
| `connections.json` | Les connexions SFTP enregistrées (sans secrets), avec pour chaque hôte s’il peut [exécuter des commandes](/docs/remote) et ses commandes d’outils, et quels conteneurs et distributions WSL peuvent exécuter les outils d’un projet |
| `plugins.json` + `plugins/<id>/` | Extensions activées et leurs dossiers |
| `dictionary.txt` | Les mots que vous avez ajoutés au correcteur orthographique |
| `macros.json` | Macros clavier enregistrées (format version 2 ; un fichier plus ancien est converti à la lecture, et ses raccourcis sont conservés) |
| `abbreviations.json` | Vos abréviations |
| `trusted-folders.json` | Les dossiers que vous avez approuvés : leurs builds, paramètres de projet, outils JavaScript et scripts HTTP peuvent s’exécuter, et les serveurs de langage peuvent charger leurs builds ([ce que permet l’approbation](/docs/trusted-folders)) |
| `snippets/<lang>.json`, `templates/*.json` | Vos extraits et modèles de fichiers |
| `themes/*.css`, `editor-themes/*.css` | Vos [propres thèmes](/docs/themes-fonts) |
| `history/` | [Historique local](/docs/local-history) |
| `http-history/` | Les dernières réponses du [Client HTTP](/docs/http-client) et l’environnement choisi pour chaque fichier `.http` |
| `keys/secrets.enc` + `keys/secrets.key` | Les clés d’API de l’IA, chiffrées en AES-256-GCM, uniquement là où aucun trousseau système ne répond (voir [où sont conservées les clés d’API](/docs/ai#where-api-keys-are-kept)). L’export des paramètres laisse ce dossier de côté |
| `cache/` | Les données qu’Editora télécharge ou construit et peut reconstruire : schémas XML, catalogue d’archétypes Maven, scripts Kotlin compilés, l’exécuteur de scripts du client HTTP. L’export des paramètres le laisse de côté |

Les préférences, les sessions et les fichiers de listes sont en **JSON**. Si `settings.json` est absent,
Editora convertit automatiquement un `settings.toml` existant. Une fois le fichier JSON
de remplacement écrit en toute sécurité, l’ancien fichier est renommé en
`settings.toml.migrated` et conservé, car le fichier JSON ne reprend pas ses
commentaires.

### Copies de sécurité

Ces dossiers et fichiers contiennent des copies qu’Editora fait avant de remplacer quelque chose.
Ils ne sont créés qu’en cas de besoin.

| Chemin | Contenu |
| --- | --- |
| `recovery/` | Le texte des onglets avec des modifications non enregistrées, pour la [récupération après plantage](/docs/undo-history#crash-recovery). Supprimé à mesure que vous enregistrez ou fermez |
| `save-backups/` | Le contenu précédent d’un fichier en cours d’écrasement sur place, jusqu’à la fin de cet enregistrement. Une copie laissée par un enregistrement interrompu est proposée au lancement suivant |
| `line-ending-originals/` | Les octets d’origine des 30 derniers fichiers dont un enregistrement a réécrit les [fins de ligne mixtes](/docs/editorconfig#files-with-mixed-line-endings) |
| `sync/` | La copie de travail de la [Synchronisation des paramètres](/docs/settings-sync) (`sync/repo/`) et les copies des fichiers qu’une synchronisation a remplacés (`sync/backups/`) |
| `settings.json.before-reset-<date>.bak` | Les préférences telles qu’elles étaient avant **Réinitialiser aux valeurs par défaut** ou **Restaurer depuis une sauvegarde…** |
| `backups/config.before-import-<date>.zip` | Toute la configuration telle qu’elle était avant **Importer la configuration…**, historique HTTP compris (jamais les clés d’API de l’IA), lisible par vous seul |
| `<name>.v<n>.bak` | Un fichier écrit par un Editora plus récent, mis de côté par un plus ancien (voir [Versions du schéma](#schema-versioning)) |
| `<name>.corrupt.bak` | Un fichier de configuration vide, endommagé ou qui n’était pas en UTF-8 valide à sa lecture |

Un fichier de configuration illisible n’est jamais remplacé en silence par les valeurs par défaut :
l’original est copié dans `<name>.corrupt.bak` et le problème est signalé dans la
barre d’état au démarrage.

### Dans un projet

Ces fichiers se trouvent dans le projet lui-même plutôt que dans votre dossier de configuration, si bien
qu’ils peuvent être commités et partagés :

| Fichier | Contenu |
| --- | --- |
| `.editora/settings.json` | Les valeurs propres à ce projet pour la façon dont ses fichiers sont modifiés, ses commandes de build, les programmes de débogage et les serveurs de langage (la liste suit) |
| `.editora/run-configurations.json` | Les [configurations d’exécution](/docs/run-debug) exportées pour l’équipe |
| `.editora/debug-adapters.json` | Les [adaptateurs de débogage](/docs/debugging-adapters#debug-adapters-of-your-own) propres au projet, utilisés une fois le dossier approuvé |

Le `.editora/settings.json` d’un projet ne peut définir que ceci :

| Paramètre | Dans le fichier |
| --- | --- |
| Style d’indentation (détecter, espaces ou tabulations) et taille de tabulation (1 à 16) | `editor` → `indentStyle`, `tabSize` |
| Règles, et règles par langage (colonnes 1 à 1000) | `editor` → `rulers`, `languageRulers` |
| Retour à la ligne des longues lignes dans le code, et en Markdown et en texte brut | `editor` → `wordWrap`, `wordWrapProse` |
| Suppression des espaces en fin de ligne à l’enregistrement, et saut de ligne final à l’enregistrement | `editor` → `trimTrailingWhitespace`, `insertFinalNewline` |
| Langue de l’orthographe (`en_US`, `en_GB`, `es`, `es_MX` ou `fr`) | `editor` → `spellLanguage` |
| La commande lancée par chaque outil de build (Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, Clojure, Leiningen, Babashka) | `buildCommands`, par outil |
| Le programme des débogueurs Java, Python, JavaScript, Go, Rust, C#, Ruby et PHP, et GDB | `debugTools`, par débogueur |
| Quel serveur de langage lancer pour un langage, et s’il faut le lancer | `lspCommands`, `lspEnabled`, par serveur |
| Les [options du serveur Bash](/docs/shell#bash-server-options) | `bashIde` |
| Les [options du serveur HTML](/docs/html-language-server#settings--lsp--html) (les noms `html.*` de VS Code) | `html`, ou les clés pointées `html.…` de VS Code au premier niveau |

```json
{
  "version": 2,
  "editor": { "tabSize": 2, "rulers": [100], "trimTrailingWhitespace": true },
  "buildCommands": { "maven": "./mvnw" },
  "lspEnabled": { "rust": false }
}
```

L’apparence, les raccourcis clavier et les polices restent personnels, car récupérer un dépôt
ne doit pas réorganiser l’éditeur de quelqu’un d’autre. La suppression des espaces en fin de ligne et
le saut de ligne final n’existent que par projet : pour vous seul, ils sont laissés à
`.editorconfig`. Une valeur hors plage est ignorée plutôt qu’ajustée.

- **Approbation.** Les valeurs du projet ne s’appliquent qu’une fois le dossier approuvé
  (*Projet : Approuver les paramètres de ce projet*, `lsp.trustProjectSettings`, ou
  **Approuver le dossier…** dans Paramètres). Sans approbation, un projet peut quand même désactiver un
  serveur de langage, puisque cela ne fait qu’exécuter moins de choses, définir les options du serveur Bash
  autres que ses chemins de programmes et son serveur explainshell, et définir les
  options du serveur HTML, dont aucune n’exécute de programme.
- **`.editorconfig` l’emporte** là où il dit quelque chose : les valeurs du projet prennent
  la place des vôtres, et les règles `.editorconfig` d’un fichier passent toujours en premier.
- **Dans Paramètres.** Dans une fenêtre de projet, le haut de Paramètres indique **Modifier
  les paramètres de Tous les projets | Ce projet : nom**. *Ce projet* nomme le
  projet (le nom qu’affiche le titre de la fenêtre, avec le dossier dans son infobulle) ;
  l’infobulle de *Tous les projets* indique qu’il est utilisé dans toutes les fenêtres, sauf si un projet
  définit les siens. Tant que **Ce projet** est choisi, la barre est teintée, la fenêtre
  s’intitule *Paramètres — Projet : nom*, et la note sous la barre nomme le
  projet et le `.editora/settings.json` où vont les modifications. Dans **Tous les
  projets**, chaque ligne modifie vos propres paramètres, et une ligne
  que le projet définit indique « Remplacé par ce projet ». Dans **Ce projet**, seules les
  lignes listées ci-dessus peuvent être modifiées ; chacune affiche la valeur du projet, ou la vôtre
  comme point de départ, et une modification est écrite dans le fichier du projet, en conservant
  le reste. Une ligne que le projet définit indique « Défini pour ce projet » et propose
  **Utiliser mon paramètre**, qui retire la valeur du projet. Tant que le dossier n’est
  pas approuvé, la barre le dit et propose **Approuver le dossier…**, et les lignes indiquent que la
  valeur n’est pas appliquée tant que le dossier n’est pas approuvé.
- Un fichier écrit par un Editora plus récent n’est pas modifié depuis Paramètres ; modifiez-le comme un
  fichier. Le fichier d’un projet distant n’est pas lu.

**Projet : Modifier les paramètres du projet…** (`project.editSettings`) crée le fichier
avec un exemple. Un fichier TOML de projet existant reste lisible et est
converti quand vous ouvrez **Modifier les paramètres du projet**. Voir
[projets](/docs/workspace#settings-a-project-can-commit).

## Préférences (settings.json)

Modifiez-les dans la fenêtre Paramètres, ou directement :

```json
{
  "fontFamily": "JetBrains Mono",
  "fontSize": 14,
  "theme": "Editora Dark",
  "tabSize": 4,
  "autoSave": "afterDelay"
}
```

`autoSave` accepte `off`, `afterDelay` ou `onFocusChange`. Le zoom du texte est stocké
à part, sous `fontZoom` (réglé avec `C-=` / `C--` / `C-0` ou Ctrl+molette).
Tant qu’il n’est pas à 100 %, la page Apparence l’indique, avec un lien
**Réinitialiser le zoom**.

### Modifier settings.json à la main

Le lien **Chemin** de la page Avancé ouvre `settings.json` dans un onglet de l’éditeur.
L’y enregistrer l’applique aussitôt dans toutes les fenêtres, fenêtres Paramètres comprises,
et la barre d’état affiche « Le fichier settings.json enregistré a été appliqué. » Un fichier qui n’est pas
du JSON valide n’applique rien ; corrigez-le et enregistrez de nouveau. Les modifications faites avec un autre
programme s’appliquent au prochain démarrage d’Editora.

Sous le chemin, la page Avancé liste les valeurs qui ne sont pas utilisées telles
qu’écrites :

- une clé qui n’est pas un paramètre : elle est ignorée et retirée au prochain enregistrement ;
- une valeur du mauvais type : la valeur par défaut est utilisée ;
- une valeur ajustée pour entrer dans la plage, comme une taille de police de -5, utilisée comme 6.

### Conteneurs

`containerEngine` est la commande qu’Editora lance pour un projet dont les
[outils s’exécutent dans un conteneur](/docs/remote#tools-in-a-container) : vide (la
valeur par défaut) signifie `docker` ; `podman` fonctionne aussi, de même qu’une ligne de commande comme
`flatpak-spawn --host docker`. C’est le champ **Moteur de conteneurs**
de Paramètres → Distant. `containerBindings` retient le conteneur que vous avez
choisi pour chaque dossier de projet avec *Conteneurs : Exécuter les outils de ce projet dans un
conteneur…*, du chemin du dossier au nom du conteneur ; *Conteneurs : Exécuter les outils de ce
projet ici* retire l’entrée du dossier. Le fait qu’un conteneur ou une distribution WSL
puisse exécuter les outils d’un projet est conservé dans `connections.json`, avec les
réponses des hôtes.

### Outils JavaScript et TypeScript

`nodePath` est le Node.js qu’utilisent Exécuter, les configurations d’exécution, Déboguer, les scripts de package,
les serveurs de langage et les scripts HTTP. C’est le champ **Node.js** sur sa
propre carte sous **Paramètres → Outils de build**, à côté de npm. Vide (la valeur par défaut) signifie
automatique : la version `.nvmrc` ou `.node-version` d’un projet quand nvm l’a,
sinon `node` dans le PATH.

ESLint et le formatage sont les lignes **ESLint et formatage** de la carte TypeScript
sous **Paramètres → LSP**. ESLint, Prettier et Biome ne s’exécutent que dans un dossier
approuvé :

| Clé | Ligne dans Paramètres | Par défaut |
| --- | --- | --- |
| `eslintEnabled` | Vérifier avec ESLint | `true` |
| `jsFormatter` | Formateur : `auto` (Automatique), `prettier`, `biome` ou `server` (Serveur TypeScript) | `auto` |
| `jsOrganizeImportsOnSave` | Organiser les imports à l’enregistrement | `false` |
| `eslintFixOnSave` | Appliquer les corrections ESLint à l’enregistrement | `false` |
| `jsFormatOnSave` | Formater à l’enregistrement | `false` |

**Automatique** formate avec le Prettier ou le Biome du projet quand il en a un,
sinon avec le serveur TypeScript. Les trois actions à l’enregistrement s’exécutent dans cet ordre
après un enregistrement que vous faites vous-même, jamais après un enregistrement automatique. Quand elles modifient le
fichier, il est enregistré de nouveau, et leurs modifications s’annulent en une seule étape. Voir
[Serveurs de langage (LSP)](/docs/lsp).

### Python

Les paramètres Python se trouvent sur la carte **Python** sous **Paramètres → LSP**. La
carte reste modifiable avec les serveurs de langage et le débogage désactivés, puisque l’exécution
et les tests utilisent aussi l’interpréteur :

| Clé | Ligne dans Paramètres | Par défaut |
| --- | --- | --- |
| `pythonDebugCommand` | Interpréteur Python (par défaut pour Exécuter, Déboguer et l’intelligence du code) | vide (le premier Python du `PATH`) |
| `pythonFormatOnSave` | Formater à l’enregistrement (Ruff/Black) | `false` |

L’interpréteur est la solution de repli : il est utilisé quand un projet n’a pas d’environnement
virtuel (`.venv` ou `venv`) et qu’aucun n’a été choisi pour lui. Un chemin ou un simple
nom comme `python3.12` fonctionne ; un simple nom est cherché dans le `PATH`, pour
Exécuter et Déboguer comme pour Pyright. Le bouton **Choisir…** de la carte lance
**Python : Choisir l’interpréteur** (`python.selectInterpreter`), qui choisit
l’interpréteur pour le projet de la fenêtre ; ce choix est conservé avec la session du projet,
pas dans `settings.json`. Voir
[L’interpréteur Python](/docs/python#the-python-interpreter).

**Formater à l’enregistrement (Ruff/Black)** formate un fichier Python avec Ruff ou Black (ceux du
projet d’abord) après un enregistrement que vous faites vous-même, et l’enregistre de nouveau si
cela l’a modifié. L’enregistrement automatique ne formate pas.

### Débogage Java

Les paramètres du débogueur Java se trouvent sur la carte **Java** sous **Paramètres →
Débogage** :

| Clé | Ligne dans Paramètres | Par défaut |
| --- | --- | --- |
| `debugHotCodeReplace` | Appliquer les modifications du code à un programme Java en cours : `auto` (À l’enregistrement), `manual` (Seulement avec Débogage : Appliquer les modifications du code) ou `off` (Jamais) | `auto` |
| `debugStepFilters` | Entrer ignore les classes du JDK et les méthodes synthétiques | `true` |
| `debugShowStatics` | Afficher les champs statiques dans Variables | `true` |
| `debugShowToString` | Afficher les valeurs toString() | `true` |
| `debugSuspendAllThreads` | Suspendre tous les threads quand l’un s’arrête | `false` |
| `debugExceptionTypes` | Points d’arrêt d’exception : seulement ces classes (séparées par des virgules) | vide (toutes les exceptions) |

**Afficher les valeurs toString()** affiche ce que renvoie le `toString()` de chaque objet,
ce qui exécute du code de votre programme à chaque arrêt ; désactivé, les objets s’affichent `Type@id`. Le
paramètre prend effet à la prochaine session de débogage. Voir
[Inspecter des valeurs](/docs/debugging-values#inspecting-values).

**Suspendre tous les threads quand l’un s’arrête** fait qu’un point d’arrêt, une exception ou un
pas arrête tous les threads du programme, et que Continuer les reprend tous ; désactivé, seul
le thread qui l’a atteint s’arrête. Le paramètre prend effet à la prochaine session de débogage. Voir
[Les threads d’un programme Java](/docs/java#threads-in-a-java-program).

### Débogage Python

La carte **Python** sous **Paramètres → Débogage** contient :

| Clé | Ligne dans Paramètres | Par défaut |
| --- | --- | --- |
| `debugPythonSubprocesses` | Déboguer les sous-processus Python | `true` |
| `debugPythonTemplates` | Points d’arrêt dans les templates : `auto` (Automatique), `on` (Django et Jinja) ou `off` (Désactivé) | `auto` |

Activé, un processus que lance un programme Python débogué (`multiprocessing`, un
sous-processus Python) est débogué lui aussi, dans sa propre session ; désactivé, il s’exécute
sans le débogueur. **Points d’arrêt dans les templates** fait qu’un point d’arrêt dans un template Django
ou Jinja s’arrête sur sa ligne ; Automatique l’active pour un projet qui
utilise Django ou Jinja. Voir
[Déboguer du Python](/docs/python#debugging).

### Débogage Go

Les lignes **Goroutines Go** sous **Paramètres → Débogage** choisissent les
goroutines que liste la vue des threads :

| Clé | Ligne dans Paramètres | Par défaut |
| --- | --- | --- |
| `debugGoHideRuntimeGoroutines` | Masquer les goroutines du runtime | `true` |
| `debugGoPprofLabels` | Étiquettes pprof dans les noms (`*` pour toutes les étiquettes, ou des clés comme `job, region`) | `*` |
| `debugGoGoroutineFilter` | Filtre de goroutines, dans la syntaxe de Delve (`-with label job=*`) | vide (toutes les goroutines) |

Voir [Goroutines](/docs/go#goroutines).

### Évaluer des expressions

**Évaluation des expressions** sous **Paramètres → Débogage** contient :

| Clé | Ligne dans Paramètres | Par défaut |
| --- | --- | --- |
| `debugEvaluationTimeLimit` | Délai maximal, en secondes (`0` laisse celui de chaque débogueur) | `10` |

GDB et le débogueur de Python arrêtent l’appel d’une expression au bout de ce délai, et le
programme reste en pause là où il était. Voir
[Délai maximal](/docs/debugging-values#time-limit).

### Règles et guides d’indentation

Ce sont les lignes sous **Paramètres → Éditeur → Affichage** :

| Clé | Ligne dans Paramètres | Par défaut |
| --- | --- | --- |
| `showColumnRuler` | Afficher les règles | `true` |
| `rulers` | Règles, par exemple `80, 120` (vide pour aucune) | `[80]` |
| `languageRulers` | Règles par langage, par exemple `java: 100; python: 79, 88` | aucune |
| `showIndentGuides` | Afficher les guides d’indentation | `true` |

`languageRulers` associe à un langage ses propres colonnes, utilisées à la place de `rulers`
pour les fichiers de ce langage ; une liste vide signifie que ce langage n’a pas de règles.
Les colonnes vont de 1 à 1000. Un `max_line_length` de `.editorconfig` remplace la
première règle (voir [EditorConfig](/docs/editorconfig#rulers-and-max_line_length)).
En mode gros fichier, les guides d’indentation sont désactivés, quoi que dise le paramètre.

Les commandes de la palette qui les règlent, et la façon dont les règles et les guides d’indentation sont
dessinés, sont décrites dans
[Espaces et règle de colonne](/docs/editing#whitespace-and-the-column-ruler).

```json
{
  "rulers": [80, 120],
  "languageRulers": { "java": [100], "python": [79, 88], "markdown": [] },
  "showIndentGuides": true
}
```

### Retour à la ligne

Deux lignes sous **Paramètres → Éditeur → Affichage**, une pour le code et une pour la prose
(voir [Retour à la ligne](/docs/editing#word-wrap)) :

| Clé | Ligne dans Paramètres | Par défaut |
| --- | --- | --- |
| `wordWrap` | Renvoyer les longues lignes dans le code | `false` |
| `wordWrapProse` | Renvoyer les longues lignes en Markdown et en texte brut | `true` |

*Affichage : Basculer le retour à la ligne* (`view.toggleWordWrap`) inverse celle des deux
qui gouverne le fichier au premier plan.

## Versions du schéma

Chaque fichier de configuration structuré porte un `schemaVersion`. Editora migre automatiquement les fichiers plus anciens
à la lecture. Un fichier écrit par un Editora **plus récent** que celui que vous utilisez
est sauvegardé sous `<name>.v<n>.bak` et les valeurs par défaut sont chargées, si bien qu’une version plus ancienne
n’écrase jamais une configuration plus récente. Quand vous revenez à la version plus récente, elle remet cette
copie en place, à condition que le fichier laissé à sa place ne contienne toujours que des valeurs par défaut.

## Export et réinitialisation

- **Exporter la configuration…** (Paramètres → Avancé, ou `config.export`) compresse le
  dossier de configuration actif dans une archive horodatée de votre dossier personnel.
  Les sauvegardes `.bak` et les extensions installées sont incluses. L’historique local est laissé de côté,
  car il contient le texte de vos fichiers plutôt que de la configuration. Une boîte de dialogue
  demande confirmation avant l’export quand il y a quelque chose de sensible à laisser de côté :
  - Les clés d’API de l’IA ne sont jamais exportées : ni le trousseau système ni le
    dossier chiffré `keys/` qui les contient là où il n’y a pas de trousseau (voir
    [Où sont conservées les clés d’API](/docs/ai#where-api-keys-are-kept)).
  - L’historique des réponses du client HTTP est laissé de côté sauf si vous cochez **Inclure
    l’historique des réponses HTTP** : les réponses enregistrées contiennent les corps des réponses et les URL
    complètes des requêtes, qui peuvent contenir des jetons ou des clés.

  Un mot de passe ou un jeton dans l’URL du dépôt de [Synchronisation des paramètres](/docs/settings-sync)
  est toujours retiré de l’export. Les fichiers d’exécution ne sont jamais inclus :
  les serveurs de langage et adaptateurs de débogage téléchargés, ShellCheck et
  shfmt installés, la CLI Typst, les espaces de travail `jdtls`, le dossier `sync/`, les fichiers de verrou,
  le fichier du point de terminaison MCP avec son jeton actif, et le journal de session.
- **Réinitialiser aux valeurs par défaut** (le pied de la fenêtre, ou Paramètres → Avancé) demande
  d’abord confirmation, et **Annuler** est le bouton par défaut. La boîte de dialogue liste ce qui est réinitialisé
  et ce qui est conservé, et nomme la sauvegarde qu’elle s’apprête à écrire.
  - Réinitialisé : apparence, paramètres de l’éditeur et des langages, le choix des raccourcis clavier (de retour à
    Emacs), les commandes des outils et des serveurs, les options de l’IA et des serveurs de langage, les outils
    externes, les motifs TODO, la disposition de la barre d’outils, et les extensions (désactivées).
  - Conservé : les clés d’API de l’IA, la connexion de synchronisation, les sites Distant enregistrés, le zoom du texte, vos
    raccourcis personnalisés (stockés avec les raccourcis clavier dans lesquels vous les avez créés ; les raccourcis des
    macros, des outils externes et des configurations d’exécution suivent vers les raccourcis clavier
    par défaut), les extraits, les modèles, les abréviations, les macros et le dictionnaire
    personnel. Une limite de l’historique local plus élevée que la valeur par défaut est conservée
    aussi, si bien qu’une réinitialisation ne supprime jamais de révisions.

  Avant toute réinitialisation, les préférences actuelles sont enregistrées à côté de
  `settings.json` sous `settings.json.before-reset-<date>.bak`, et la barre d’état
  nomme ce fichier. Si la copie ne peut pas être écrite, rien n’est réinitialisé.
- **Importer la configuration…** (Paramètres → Avancé, ou *Configuration : Importer
  depuis un ZIP*, `config.import`) lit un zip créé par Exporter la configuration. Sa
  boîte de dialogue liste les parties : préférences, raccourcis clavier et raccourcis, outils
  externes, extraits, modèles de fichiers, abréviations, dictionnaire personnel,
  macros, vos propres thèmes, sites Distant, signets, notes et points d’arrêt, et
  extensions. Chaque partie indique si le zip la contient et ce qu’elle remplacerait,
  ajouterait et retirerait ici. Décochez une partie pour garder la vôtre. Les signets, notes et
  points d’arrêt (ils désignent les fichiers par les chemins de l’autre ordinateur) et les extensions
  (elles exécutent du code) sont décochés au départ.
  - Une partie que vous importez remplace la vôtre en entier. Une clé d’API de l’IA vide dans le zip
    garde la clé que vous avez, et une extension dont la copie dans le zip n’a pas de `data/`
    garde ses données d’ici.
  - Les paramètres de sécurité ne sont jamais importés : la prise en charge des extensions, l’URL du registre
    d’extensions et sa vérification de signature, la prise en charge de MCP, ses approbations de modifications et de commandes
    et les commandes que vous avez autorisées, ainsi que la connexion IDE de Claude Code restent tels
    qu’ils sont ici, quoi que dise le zip. La boîte de dialogue le précise sous
    les préférences.
  - Les extensions importées qui étaient activées dans le zip le sont aussi ici, mais aucune
    ne s’exécute avant que vous acceptiez de nouveau ce qu’elle fait : Paramètres → Extensions affiche
    chacune comme *A changé depuis que vous l’avez activée*, et la cocher montre ce qu’elle peut
    faire. Les mises à jour ou suppressions qui attendaient un redémarrage sur l’autre
    ordinateur ne sont jamais importées.
  - Les dispositions des fenêtres, les fichiers récents, les projets, les dossiers approuvés et l’historique local
    appartiennent à l’autre ordinateur et ne sont jamais importés ; la boîte de dialogue indique combien
    de fichiers elle laisse de côté.
  - Avant tout remplacement, votre configuration actuelle est copiée dans
    `backups/` du dossier de configuration.
  - Les préférences, les raccourcis, les outils externes, les extraits, les modèles,
    les abréviations et le dictionnaire s’appliquent aussitôt dans toutes les fenêtres ouvertes.
    Les macros, les thèmes, les sites Distant, les signets et les extensions s’appliquent après un redémarrage,
    que la dernière boîte de dialogue propose avec **Redémarrer maintenant**.
  - Un fichier qui n’est pas un zip, un zip sans `settings.json` à sa racine, une
    entrée hors du dossier de configuration, un zip plus gros que ne le serait un export, ou
    un export d’un Editora plus récent est refusé, et rien n’est importé.
- **Restaurer depuis une sauvegarde…** (Paramètres → Avancé, à côté de **Réinitialiser aux valeurs par défaut**)
  liste ces sauvegardes, de la plus récente à la plus ancienne, dans un sélecteur (tapez pour filtrer, Enter pour
  choisir, Esc pour annuler), et remet en place celle que vous choisissez. Les
  paramètres en vigueur sont d’abord enregistrés comme une nouvelle sauvegarde, si bien qu’une restauration peut être annulée
  de la même façon.

## Pour aller plus loin

- Raccourcis clavier et redéfinition : [Clavier et raccourcis](/docs/keymaps).
- Thèmes, polices et zoom : [Thèmes et polices](/docs/themes-fonts).
- Extraits et modèles : [Extraits et modèles](/docs/snippets-templates).
- Les mêmes extraits, abréviations, modèles, dictionnaire et raccourcis sur
  chaque ordinateur : [Synchronisation des paramètres](/docs/settings-sync).

Tous les détails internes se trouvent dans le
[README](https://github.com/adriandeleon/Editora/blob/master/README.md).
