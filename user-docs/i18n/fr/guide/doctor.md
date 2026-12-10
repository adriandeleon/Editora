---
title: Doctor
description: "Le rapport de santé Doctor : ce qu’il vérifie, comment lire une ligne et agir dessus, les lignes des serveurs de langage, et la mise à jour des serveurs et outils épinglés."
source: 19641fb79bc9
---

**`View: Doctor`** (**Affichage : Doctor**, dans le menu Outils et la palette de
commandes, et accessible depuis la page Bienvenue et le bouton **Ouvrir Doctor**
du journal des messages) ouvre, dans un onglet entier, un rapport de santé de
chaque commande externe dont dépendent les fonctions d’Editora, dans l’esprit
de `flutter doctor`. Il couvre Git et la CLI GitHub (y compris si `gh` est
connecté), ripgrep, GnuPG et sa demande de phrase secrète pour les fichiers
chiffrés, les outils d’aperçu et de diagrammes (`mmdc`, `maid`, Graphviz,
PlantUML, la CLI Typst), chaque serveur de langage activé, le formateur Python,
ShellCheck et shfmt, l’ESLint, le Prettier et le Biome d’un projet JavaScript,
chaque adaptateur de débogage pris en charge par Editora, les interpréteurs
d’exécution (avec une vérification du JDK 25 pour Java, et l’interpréteur Python
et le Node.js que partagent l’exécution, le débogage et les serveurs de langage),
le Node.js des scripts HTTP, les outils de build, le fournisseur d’IA et l’agent,
le moteur de conteneurs (et WSL sous Windows), l’enregistrement en
administrateur, les navigateurs, les prérequis de l’installateur intégré, le
fait que la fenêtre se dessine ou non sur le GPU
([Rendu graphique](/docs/troubleshooting#the-whole-window-lags-menus-scrolling-typing)),
et les extensions qui n’ont pas pu se charger ou démarrer.

Commencez ici quand quelque chose qui devrait fonctionner ne fonctionne pas : il
répond en une passe à « l’outil est-il installé, est-ce la version que je crois,
et Editora regarde-t-il le bon ? ». Pour voir ce que font ces outils en ce moment
et ce qu’ils coûtent, ouvrez [Activité](/docs/activity). **Copier le rapport**
met tout le rapport dans le presse-papiers, prêt à être collé dans un rapport de
bogue.

![L’onglet Doctor défilé jusqu’à Outils de build : Maven, npm, Cargo, la chaîne d’outils Go, la CLI Clojure, Leiningen et jkit 0.4.0 OK et cinq autres non installés ; IA et agents désactivé avec Activer ; les autres sections repliées en une ligne OK chacune](/screenshots/docs/doctor.png "Doctor place en premier ce qui demande votre attention et replie les sections où tout est OK.")

## Lire le rapport

Un outil manquant n’est un problème que lorsque la fenêtre en a besoin : un
fichier de ce langage est ouvert, le projet contient le fichier marqueur de
l’outil, ou vous avez défini sa commande. Le reste apparaît comme **Non
installé** et n’est pas compté. La ligne **Formateur Python** (Ruff ou Black)
est facultative de la même façon : elle n’est un avertissement que tant que
**Formater à l’enregistrement (Ruff/Black)** est activé. Les problèmes et les
avertissements sont regroupés sous **À traiter** en haut ; les sections où tout
est OK se replient en une ligne.

Chaque ligne montre la commande résolue et sa version ou son chemin. Quand
quelque chose ne va pas, la ligne porte un conseil en langage clair et sa
correction : **Installer…** (l’installateur intégré), **Activer** pour une
fonction désactivée, **Comment installer**, et **Paramètres…** qui mène
directement à la bonne page. Pendant le téléchargement d’une installation, la
ligne d’état indique combien de données sont arrivées ; **Installer : Annuler**
(`install.cancel`) l’arrête, et un téléchargement qui n’envoie rien pendant une
minute est abandonné. Derrière un proxy, les téléchargements passent par celui
que nomme `HTTPS_PROXY`. Toutes les sondes tournent hors du thread de
l’interface, et seulement quand vous ouvrez ou actualisez l’écran.

Les boutons d’une ligne sont aussi des commandes, qui agissent sur la ligne où
se trouve le clavier : **Doctor : Installer ou mettre à jour l’outil de la
vérification** (`doctor.installRow`), **Ouvrir les instructions d’installation
de la vérification** (`doctor.howToInstallRow`), **Ouvrir les paramètres de la
vérification** (`doctor.openRowSettings`) et **Vider le cache de la
vérification** (`doctor.clearRow`) ; **Copier la vérification**
(`doctor.copyRow`), **Copier le chemin de la vérification**
(`doctor.copyRowPath`) et **Afficher le chemin de la vérification dans le
gestionnaire de fichiers** (`doctor.revealRowPath`) sont dans son menu
contextuel.

## Lignes des serveurs de langage

Sous le serveur de langage XML, la ligne **Cache des schémas XML** montre ce que
le serveur a téléchargé (les schémas et DTD que nomment les fichiers XML) et où
il le garde, `cache/lemminx` dans le dossier de configuration d’Editora, avec un
bouton **Vider**. Quand le serveur XML est désactivé, la ligne se place sous le
serveur `pom.xml` de Maven, et dans les deux cas elle suit son serveur dans
**À traiter**. Sous le serveur Maven, la ligne **Stockage d’artefacts de
lemminx-maven** montre la taille du dossier `.lemminx-maven` où lemminx-maven
garde ce qu’il résout (à côté de votre dépôt Maven local :
`~/.m2/.lemminx-maven`, ou à côté du dossier que nomme `<localRepository>` dans
`~/.m2/settings.xml`, avec `${env.…}` développé), avec **Vider**, et **Afficher
dans le gestionnaire de fichiers** dans son menu contextuel. La ligne du serveur
XML nomme le repli Java (*lemminx Java 0.30.1 (solution de repli)*) quand XML tourne
dessus, et devient une erreur quand la commande XML chargerait lemminx-maven,
qu’Editora refuse de démarrer. Un serveur de langage qui plante sans cesse, ou
dont les requêtes échouent, est un avertissement avec un bouton **Installer…**
qui le réinstalle et un bouton **Redémarrer le serveur**, qui redémarre ce seul
serveur ; il en va de même pour un serveur que cette fenêtre a cessé de
redémarrer après des plantages répétés, et pour un serveur Node.js
(bash-language-server, Pyright, les serveurs npm JSON, YAML et autres) quand
aucun `node` n’est trouvé. Les lignes des serveurs installés avec npm montrent
la version du paquet installé. Un serveur de langage qui se termine dès son
démarrage montre ce qu’il a affiché, au lieu de *OK* ; pour lemminx sur un Linux
antérieur à glibc 2.34, voir [Installer lemminx](/docs/xml#installing-lemminx).
Un serveur qui échoue sans cesse en exécutant une commande que vous avez définie
dans les Paramètres n’a pas de bouton **Installer…**, puisque l’installation ne
changerait pas cette commande : son conseil dit de corriger la commande ou de la
vider pour utiliser celle par défaut, puis de cliquer sur **Redémarrer le
serveur**.

La ligne **HTML** avertit quand la copie de vscode-langservers-extracted
utilisée ne peut pas charger les bibliothèques de TypeScript, ce qui est le cas
de toute copie installée seule avec npm : le JavaScript de `<script>` n’a alors
ni DOM ni bibliothèque standard, rien ne se complète après `document.` et il n’y
a pas d’aide sur les paramètres. **Mettre à jour** installe la copie propre à
Editora, qui les a, et une commande HTML vide l’utilise. Une commande qui n’est
que le texte par défaut (`vscode-html-language-server --stdio`) compte comme
vide, donc Mettre à jour est aussi proposé pour elle. Quand la commande HTML est
la vôtre, le conseil dit de vider sa commande dans les Paramètres, puis de
cliquer sur Mettre à jour. La copie propre à Editora apparaît dans la ligne par
son programme, *vscode-html-language-server --stdio (copie d’Editora)*, plutôt
que par son long chemin dans le dossier de configuration. Voir
[L’installer](/docs/html-language-server#installing-it).

La ligne **Node.js** compte les serveurs installés avec npm ouverts (HTML, CSS,
JSON, YAML, Bash, Pyright…) comme ayant besoin de Node.js, pas seulement
JavaScript et TypeScript. Quand il manque et que l’un d’eux en a besoin, le
conseil nomme ce serveur, ou, quand plusieurs en ont besoin, les nomme et
indique que ce sont des scripts Node.js, et dit d’installer Node.js ou d’en
choisir un sur la carte **Node.js** sous **Paramètres → Outils de build**. La
ligne d’un serveur qui ne peut pas démarrer sans Node.js dit la même chose :
installez Node.js (ou lancez Editora là où il est dans le `PATH`), ou choisissez-en
un dans Paramètres → Outils de build → Node.js, puis cliquez sur **Redémarrer le
serveur**.

La ligne **TypeScript / JavaScript** montre le TypeScript qu’exécute le serveur
et son emplacement. Elle avertit quand ce TypeScript est en version 6 ou plus
récente : TypeScript 6 ignore `@types/node` et les autres paquets `@types`
installés sauf si un tsconfig les liste, et TypeScript 7 n’a pas de `tsserver`,
donc le serveur ne peut pas démarrer dessus. **Mettre à jour…** installe le
TypeScript 5.9 propre à Editora, que le serveur utilise ensuite. Quand la
commande du serveur est la vôtre, le conseil dit d’utiliser plutôt
**Installer…** sur la carte TypeScript de Paramètres → LSP ; votre commande
utilise alors le TypeScript d’Editora. Voir
[Les fonctions TypeScript sont désactivées ou affichent de fausses erreurs](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors).


## ESLint, Prettier et Biome

Pour un projet avec un `package.json` à sa racine, **Formatage et analyse**
contient une ligne **ESLint**, une ligne **Prettier** et une ligne **Biome**.
Chacune lit l’outil dans le `node_modules` du projet et sa version dans le
`package.json` de l’outil ; rien n’est exécuté.

- **OK** : l’outil est installé et le dossier est approuvé. La ligne montre sa
  version et son chemin.
- **Non installé** (non compté) : le projet n’a pas de configuration ESLint, ou
  n’utilise pas Prettier ni Biome.
- **Avertissement** : le projet a une configuration (ou Prettier dans ses
  dépendances, ou l’outil choisi comme **Formateur**) mais l’outil n’est pas
  installé ; lancez `npm install` dans le projet. Ou bien l’outil est installé
  mais le dossier n’est pas approuvé, et les outils ne tournent que dans les
  dossiers approuvés.
- **Désactivé** : **Vérifier avec ESLint** est désactivé dans les Paramètres
  (ligne ESLint uniquement).

Leur bouton **Paramètres…** ouvre Paramètres → LSP ; voir
[ESLint](/docs/javascript-typescript#eslint) et
[Formater JavaScript et TypeScript](/docs/javascript-typescript#formatting-javascript-and-typescript).

## Mettre à jour… pour les serveurs plus anciens que ceux d’Editora

Editora installe certains serveurs et outils dans la version exacte avec
laquelle il est testé : jdtls (Java), le débogueur JavaScript (js-debug),
lemminx (XML), le serveur `pom.xml` de Maven (lemminx-maven), gls (Groovy),
Metals (Scala), le serveur Kotlin, clojure-lsp, bash-language-server,
vscode-langservers-extracted (les serveurs HTML, CSS et JSON), ShellCheck et
shfmt. Une version plus récente d’Editora peut passer à une version plus récente
de l’un d’eux. Quand votre copie est plus ancienne que celle avec laquelle cet
Editora est testé, sa ligne Doctor est un avertissement qui nomme les deux
versions, et son bouton **Installer…** devient **Mettre à jour…**.

**Mettre à jour…** télécharge la version avec laquelle Editora est testé,
remplace l’ancienne copie et redémarre le serveur dessus. Si le téléchargement
échoue, le serveur redémarre sur l’ancienne copie. Installer… dans les
Paramètres remplace aussi la copie propre à Editora quand elle est connue pour
être plus ancienne.

Ce que dit l’avertissement dépend de qui possède la copie :

- **Editora l’a installée.** Par exemple *Editora a installé 0.10.0 ; cette
  version d’Editora est testée avec 0.11.0.* Mettre à jour la remplace.
- **Installée par un Editora antérieur.** Editora enregistre la version de
  chaque copie qu’il installe. Pour une copie sans enregistrement, Doctor lit la
  version dans ses fichiers, ou dans ce qu’affiche le programme, quand il le
  peut. Quand il ne peut pas le savoir (un serveur Kotlin d’un Editora
  antérieur, par exemple), la ligne dit que la copie est peut-être plus ancienne
  et propose Mettre à jour, qui installe la version testée.
- **Votre propre copie est plus ancienne.** Un serveur de langage que vous avez
  installé vous-même, ou un ShellCheck ou un shfmt trouvé dans votre `PATH` :
  Mettre à jour installe la copie propre à Editora et l’utilise à la place, et
  votre copie reste où elle est. Doctor n’avertit au sujet de votre propre copie
  que lorsqu’il peut connaître sa version ; sinon la ligne reste OK.
- **Un chemin ShellCheck ou shfmt défini dans les Paramètres.** Vous recevez
  l’avertissement mais pas de Mettre à jour, puisque les Paramètres nomment
  cette copie volontairement. Mettez cette copie à jour vous-même, ou videz le
  chemin dans **Paramètres → LSP** pour utiliser celle d’Editora.

bash-language-server est un paquet npm global, pas une copie dans le dossier
d’Editora. Sa ligne avertit quand il est plus ancien que 5.7, la plus ancienne
version qui fonctionne bien avec Editora, et Mettre à jour installe la version
testée 5.8.1.

vscode-langservers-extracted est installé avec npm dans `plugins/lsp/web`, dans
le dossier de configuration d’Editora, en version 4.10.0. Pour une copie à vous,
Doctor lit la version dans son `package.json`.

## Rechercher des versions plus récentes

Editora installe beaucoup d’autres serveurs et outils dans leur dernière
version, donc il n’y a pas de version testée à laquelle comparer. **Rechercher
des versions plus récentes**, dans l’en-tête de Doctor, demande à l’endroit où chacun
est publié (npm, le proxy de modules Go, GitHub et HashiCorp) sa dernière
version. Cela couvre Pyright, les serveurs YAML, Dockerfile, TOML et Astro,
gopls, clangd, lua-language-server, tinymist, terraform-ls et la CLI Mermaid
(`mmdc`), et seulement ceux qui sont installés et fonctionnent.
typescript-language-server n’est pas recherché : Editora l’installe en version
5.3.0 avec TypeScript 5.9.3 (voir
[TypeScript et JavaScript](/docs/javascript-typescript#language-server)), et
**Installer…** remplace la copie propre à Editora quand elle est plus ancienne.

Rien n’est recherché tant que vous ne cliquez pas sur le bouton : ouvrir Doctor
ou cliquer sur **Actualiser** ne demande jamais de nouvelles versions. La barre
d’état indique ensuite ce que la vérification a trouvé : des versions plus
récentes pour certains de vos serveurs de langage et outils, qu’ils sont tous à
leur dernière version, ou que certains n’ont pas pu être vérifiés (quand vous
êtes hors ligne, par exemple).

Une ligne avec une version plus récente passe dans **Mises à jour
disponibles**, sous **À traiter**, et le résumé y renvoie. La ligne reste OK,
indique quelle version est installée et quelle est la dernière, et a un bouton
**Mettre à jour…** qui installe la dernière version. Editora garde ce que la
vérification a trouvé jusqu’à ce que vous fermiez la fenêtre, donc une
actualisation montre toujours le groupe.

Les serveurs et outils épinglés [ci-dessus](#update-for-servers-older-than-editoras)
ne sont jamais recherchés : une nouvelle version d’Editora apporte leurs
versions plus récentes, et **Mettre à jour…** sur leurs lignes les installe. Les
serveurs qu’une chaîne d’outils tient à jour, comme rust-analyzer via rustup, ne
sont pas recherchés non plus.
