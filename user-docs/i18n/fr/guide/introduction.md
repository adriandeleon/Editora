---
title: Introduction
description: "Ce qu’est Editora et comment la documentation est organisée."
source: 58cd23009fde
---

**Editora** est un éditeur de texte pour programmeurs, rapide, piloté au clavier et
multiplateforme. Chaque action est une commande enregistrée, accessible par le jeu
de raccourcis de votre choix (Emacs, CUA, Sublime Text, VS Code ou IntelliJ IDEA) ou
par une palette de commandes à recherche approximative. Il est libre et open
source, sous licence MIT.

Il fonctionne sous macOS, Windows et Linux, embarque son propre environnement
d’exécution Java dans les installateurs natifs et garde tout en local : pas de
compte, pas de télémétrie, pas d’appels d’analyse.

Editora est écrit avec Claude Code, sous des garde-fous que le build impose
(la vérification des null comme erreur de build, les règles d’architecture sous
forme de tests, un test de non-régression pour chaque correctif) : le
[README](https://github.com/adriandeleon/Editora#how-its-built) explique
comment, chiffres à l’appui.

![La fenêtre d’Editora : la barre de menus et la barre d’outils, deux onglets Java avec ChordFormat.java dans l’éditeur, la fenêtre d’outils Structure à droite listant les champs et les méthodes de la classe, la bande des fenêtres d’outils en bas, et la barre d’état avec la branche, la position du curseur, le langage, l’indentation et l’encodage](/screenshots/docs/main-window.png "La fenêtre principale : l’éditeur au milieu, les fenêtres d’outils sur les côtés et en bas, la barre d’état en dessous.")

## Par où commencer

- **[Prise en main](/docs/getting-started)** : installez Editora et apprenez la
  poignée de touches qui le rendent rapide.
- **[Configuration](/docs/configuration)** : le dossier de configuration,
  `settings.json`, et la façon dont les préférences et l’état de session sont
  stockés.
- **[Clavier et raccourcis](/docs/keymaps)** : changez de jeu de raccourcis ou réaffectez
  n’importe quelle touche.

## Par domaine

Ces sections suivent les groupes de la barre latérale.

Prise en main :

- **[Prise en main](/docs/getting-started)**, **[Clavier et
  raccourcis](/docs/keymaps)** et **[Configuration](/docs/configuration)**,
  présentées ci-dessus sous *Par où commencer*.

Édition :

- **[Édition](/docs/editing)** : curseurs multiples, indentation automatique,
  crochets, commentaires et petites opérations sur le texte.
- **[Extraits et modèles](/docs/snippets-templates)** : développez du code
  répétitif et générez la structure de nouveaux fichiers.
- **[Markdown, Mermaid et aperçu](/docs/markdown)** : l’aperçu en direct, la
  barre de mise en forme, Mermaid et l’export en PDF.
- **[EditorConfig](/docs/editorconfig)** : respectez le `.editorconfig` d’un
  projet.
- **[Macros clavier](/docs/macros)** : enregistrez et rejouez des modifications.
- **[Historique d’annulation](/docs/undo-history)** : revenez à n’importe quel
  point de contrôle récent et récupérez les modifications non enregistrées
  après un plantage.
- **[Diagrammes en tant que code](/docs/diagrams)** : aperçu et export DOT et
  PlantUML.
- **[Aperçus de fichiers intelligents](/docs/previews)** : arbres JSON/YAML/TOML/XML,
  documentation OpenAPI et fichiers de configuration décodés.

Intelligence du code :

- **[Coloration, autocomplétion et orthographe](/docs/languages)** : grammaires,
  langages pris en charge et autocomplétion.
- **[Serveurs de langage (LSP)](/docs/lsp)** : définitions, références,
  diagnostics et autocomplétion.

Navigation :

- **[Navigation et recherche](/docs/navigation)** : sélecteurs de saut,
  recherche et recherche dans tout le projet.
- **[Navigation dans le code](/docs/code-navigation)** : aller au symbole,
  aperçu de la définition, défilement collant et fichiers liés.

Exécution et débogage :

- **[Exécuter des programmes](/docs/run-debug)** : exécutez des fichiers, la
  classe principale d’un projet et des configurations d’exécution enregistrées,
  en local, sur un hôte distant ou dans un conteneur.
- **[Débogage](/docs/debugging)** : points d’arrêt, pas à pas, valeurs,
  espions et threads dans tous les langages dotés d’un
  adaptateur de débogage, de Java, Python et JavaScript à Go, Rust, C et C++,
  C#, Ruby, PHP, Dart, Lua, Elixir, Bash et PowerShell.
- **[Outils de build](/docs/build-tools)** : Maven, npm, Cargo, Go et Gradle.
- **[Client HTTP](/docs/http-client)** : envoyez des requêtes depuis des
  fichiers `.http`.
- **[Déploiements](/docs/deployments)** : gardez un projet ici et exécutez-le
  ou déboguez-le sur un hôte SSH.

Langages :

- Ce qui est propre à un langage (son serveur de langage, sa façon de
  s’exécuter, de se déboguer, ses frameworks de test) se trouve sur sa propre
  page, comme [Java](/docs/java), [Python](/docs/python), [JavaScript &
  TypeScript](/docs/javascript-typescript), [Go](/docs/go) et
  [Rust](/docs/rust).
- **[HTML](/docs/html)** : édition des balises, liens, vérifications du
  balisage, le serveur de langage HTML et un aperçu en direct dans votre
  navigateur.
- **[CSS & JSON](/docs/html-css-json)** : les serveurs de langage CSS et JSON.
- **[Typst](/docs/typst)** : un aperçu en direct et l’export des fichiers
  `.typ`.

Gestion de versions :

- **[Git](/docs/git)** : l’intégration Git intégrée.
- **[Diff et fusion](/docs/diff-merge)** : la visionneuse de différences et
  l’outil de résolution des fusions.
- **[GitHub](/docs/github)** : pull requests, revues et journaux de CI via la
  CLI `gh`.

Espace de travail :

- **[Projets, fenêtres et fichiers](/docs/workspace)** : espaces de travail,
  onglets, groupes d’éditeurs, modes de concentration et historique local.
- **[Carte du projet](/docs/project-map)** : le projet sous forme de colonnes de
  dossiers, de fichiers et de symboles, avec des cartes de code que vous pouvez
  ouvrir côte à côte.
- **[Signets et notes](/docs/bookmarks-notes)** : marquez des lignes et annotez
  le code.
- **[Fichiers distants (SFTP)](/docs/remote)** : éditez via SSH, et exécutez
  Git, les builds, les serveurs de langage et les débogueurs sur l’hôte.
- **[Coloration des TODO](/docs/todo)** : mettez en évidence et listez les
  motifs TODO/FIXME.

Outils :

- **[Terminal](/docs/terminal)** : des shells dans une fenêtre d’outils, aux couleurs du thème de l’éditeur.
- **[Visionneuse de journaux serveur](/docs/log-viewer)** : coloration par gravité, suivi et filtrage des fichiers `.log`.
- **[CSV & TSV](/docs/csv)** : colonnes arc-en-ciel et grille modifiable pour les fichiers de données.
- **[Impression et export PDF](/docs/print-pdf)** : imprimez ou exportez un
  fichier, une sélection, un aperçu ou un tableau, avec un aperçu avant
  impression et des paramètres de page.
- **[Fichiers chiffrés](/docs/encrypted-files)** : ouvrez et enregistrez des
  fichiers chiffrés avec GnuPG sous forme de texte, et signez et vérifiez.

Personnalisation :

- **[Thèmes et polices](/docs/themes-fonts)** : apparence et zoom.
- **[Synchronisation des paramètres](/docs/settings-sync)** : les mêmes
  extraits, abréviations, modèles, dictionnaire et raccourcis sur chaque
  ordinateur.
- **[Outils externes](/docs/external-tools)** : exécutez vos propres commandes
  CLI.

Intégrations :

- **[Assistance IA](/docs/ai)** : actions d’IA et agent de codage intégré.
- **[ADE](/docs/ade)** (alpha) : une fenêtre pour faire tourner des sessions d’agent
  côte à côte, chacune dans son propre worktree.
- **[Serveur MCP](/docs/mcp)** : laissez un agent LLM observer et piloter
  l’éditeur.
- **[Extensions](/docs/plugins)** : installez et écrivez des extensions.

Aide :

- **[Questions fréquentes](/docs/faq)**, **[Dépannage](/docs/troubleshooting)**,
  **[Doctor](/docs/doctor)** (le rapport de santé des outils qu’utilise Editora)
  et **[Ligne de commande](/docs/cli)**.

À propos :

- **[Conformité à Pauta](/docs/pauta)** : l’édition de Pauta, les lignes
  directrices que suit la famille d’applications d’Editora, le degré de
  conformité d’Editora et chaque règle qu’il ne respecte pas à la lettre.

## Ce guide dans Editora

**Aide ▸ Documentation** (`help.documentation`) ouvre ce guide dans votre
navigateur à partir de la copie livrée avec Editora : les mêmes pages que le
site web, avec leurs images, la recherche et la page de chaque commande, pour la
version que vous utilisez, et sans connexion réseau. La page d’une commande
depuis la Palette de commandes (la touche d’aide indiquée dans son pied de page,
sur la commande sélectionnée), les liens *Aide sur* dans les Paramètres et
Conformité à Pauta l’ouvrent aussi. Les liens vers des pages qu’elle ne
contient pas, comme les actualités, mènent au site web. **Aide ▸ Documentation
en ligne** (`help.onlineDocumentation`) ouvre plutôt la copie du site web pour
votre version. Un build qui n’embarque aucune copie, comme un build compilé
depuis les sources sans le site web à côté, ouvre le site web dans les deux cas.

## Référence

- **[Commandes](/commands)** : toutes les commandes, regroupées par domaine.
- **[Raccourcis clavier](/keybindings)** : le jeu de raccourcis Emacs par défaut et les
  quatre autres.

Editora est développé en public. Le code source, les tickets et le journal des
modifications se trouvent sur [GitHub](https://github.com/adriandeleon/Editora).
