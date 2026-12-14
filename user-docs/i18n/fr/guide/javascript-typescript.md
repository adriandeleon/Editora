---
title: JavaScript & TypeScript
description: "Le serveur TypeScript, ESLint et le formatage, l’exécution de scripts Node.js et Deno, les tests Jest, Vitest, Deno et node:test, et le débogage du code Node.js, Deno et navigateur."
source: 4a2036cf0015
---

JavaScript et TypeScript tirent leur intelligence du code de `typescript-language-server`, s’exécutent sous Node.js (ou Deno) depuis la gouttière, lancent leurs tests avec Jest, Vitest, Deno ou `node --test`, et se déboguent avec js-debug de VS Code, dans Node.js ou dans un navigateur. Ce que tous les langages partagent se trouve dans les pages [serveurs de langage](/docs/lsp), [exécution](/docs/run-debug) et [débogage](/docs/debugging) ; cette page couvre ce qui est propre à JavaScript et TypeScript.

## Serveur de langage

Les fichiers JavaScript et TypeScript utilisent **typescript-language-server**, qui exécute
le `tsserver` de TypeScript lui-même. **Installer…** sur sa carte (ou *Installer : Prise en charge
de TypeScript / JavaScript (Node.js)*, `install.jsSupport`) installe
typescript-language-server **5.3.0** et TypeScript **5.9.3** avec npm dans
`plugins/lsp/typescript` sous le dossier de configuration d’Editora. Rien n’est installé
globalement : votre propre `tsc` reste donc tel quel. Avec la commande du serveur laissée
vide, Editora lance cette copie. Le serveur tourne sur le même Node.js que
[Exécuter](#running).

**Pourquoi TypeScript 5.9.** TypeScript 6 ignore les paquets `@types`
installés, comme `@types/node`, sauf si un tsconfig les liste. Le code Node.js
affiche alors de fausses erreurs comme *Cannot find name 'process'*, et le JavaScript
simple n’a aucun type pour les API de Node. TypeScript 7 est un nouveau compilateur
écrit en Go et n’a pas de `tsserver` : typescript-language-server ne peut donc pas tourner
dessus. TypeScript 5.9 n’a aucun de ces deux problèmes.

**Quel TypeScript s’exécute**, dans cet ordre :

1. Le `node_modules/typescript` propre au dossier, dans un
   [dossier approuvé](/docs/trusted-folders).
2. Le TypeScript 5.9.3 d’Editora, quand il est installé, même pour un serveur
   que vous avez installé vous-même ou une commande que vous avez définie.
3. Le TypeScript installé à côté du serveur.

La ligne **TypeScript** de la carte montre celui qui est utilisé, par exemple *celui d’Editora,
…*. Tant qu’un fichier JavaScript ou TypeScript est actif, le segment LSP de la barre d’état
le nomme aussi, par exemple **LSP : TypeScript 5.9.3**.

Quand le seul TypeScript trouvé est en version 6 ou plus récente, la ligne TypeScript de la carte et
[Doctor](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors)
avertissent : *TypeScript 6.0.3 : ignore les paquets @types*, ou *TypeScript
7.0.2 n’a pas de tsserver*. Sans TypeScript doté d’un `tsserver` (seulement un
TypeScript 7, ou aucun), Editora ne démarre pas le serveur. La barre
d’état le dit, la solution en premier : *Installez TypeScript 5.9 (Paramètres → LSP) : TypeScript
7.0.2 n’a pas de tsserver*. Le bandeau d’installation du fichier propose **Installer**, qui ajoute
le TypeScript 5.9.3 d’Editora et typescript-language-server 5.3.0 dans son propre
dossier avec npm ; votre propre TypeScript n’est pas modifié. Le **Plus tard** du bandeau
et l’interrupteur des invitations d’installation fonctionnent comme pour un serveur manquant. Editora
ne réessaie pas à chaque fois que vous ouvrez un autre onglet.

**Le TypeScript propre à un dossier ne s’exécute qu’une fois le dossier approuvé.** Beaucoup de projets
ont leur propre `node_modules/typescript`. C’est du code venu du dossier : Editora
ne l’utilise donc que dans un dossier approuvé, et l’invitation à approuver le mentionne
(voir [l’invitation](#a-folders-own-typescript-and-the-trust-prompt)). D’ici là,
le TypeScript d’Editora est utilisé, sinon celui qui est à côté du serveur. Quand le
TypeScript propre au dossier a une autre version majeure que celui qui tourne, la
barre d’état le dit une fois, quand le serveur est prêt : *Ce dossier a TypeScript
5.4.5, mais Editora exécute ici 5.9.3 tant que le dossier n’est pas approuvé*, puisque les résultats
peuvent différer du `tsc` propre au dossier. Quand la copie du dossier est la seule
disponible, le serveur attend que vous lanciez *Projet : Approuver les paramètres de ce projet*
(`lsp.trustProjectSettings`). Sans projet, la barre d’état indique que seul
un projet peut être approuvé, et renvoie à **Installer…**. Sur un hôte distant, le
serveur choisit toujours son TypeScript lui-même.

**Les définitions de types ne sont pas téléchargées.** Livré à lui-même, le serveur télécharge
depuis le registre npm les paquets `@types` des bibliothèques qu’utilise votre JavaScript.
Editora désactive cela. Pour l’activer, utilisez **Télécharger les définitions de types
automatiquement** sur la carte TypeScript / JavaScript de **Paramètres → LSP**. Quand
un dossier n’a pas de types Node.js, la barre d’état suggère
`npm install --save-dev @types/node`, pour que le survol et la complétion connaissent les API de Node.
L’indication remplace la ligne « prêt » du serveur et reste dans la barre d’état.

**Ce qu’il apporte :**

- **Organiser les imports** (`lsp.organizeImports`) trie les imports et retire ceux
  qui ne servent pas. Sur une ligne qui a un problème, le menu des actions de code propose aussi
  **Fix all**, **Add all missing imports** et **Remove unused**, et les correctifs rapides
  suivent l’indentation propre au fichier.
- **Les imports suivent les fichiers déplacés.** Déplacer ou renommer un fichier `.ts` ou `.js` dans
  l’arborescence Projet met à jour les imports qui le nomment, dans les fichiers ouverts et fermés,
  et les enregistre. Un dossier renommé fait de même, sauf si un serveur Java
  le sert.
- **Détails de complétion** : le volet de documentation à côté d’une complétion affiche
  la signature, comme les paramètres de la méthode ou la provenance d’un import automatique.
- **Indications intégrées** pour les noms de paramètres, les types de retour et les valeurs d’énumération, quand
  les [indications intégrées](/docs/lsp-navigation#reading-the-code) sont activées.
- **Code lenses** : un compteur de références sur chaque fonction, quand les code lenses sont
  activés.
- **Balises JSX appariées** : dans les fichiers JSX et TSX, renommer `<div>` renomme son
  `</div>` pendant la saisie, et inversement ; taper dans `<>` nomme aussi le
  `</>` du fragment. Le serveur indique quelles balises vont ensemble, un instant après que le
  curseur s’est arrêté dans un nom de balise. **Renommage automatique de la balise HTML/XML appariée**
  (Paramètres → Éditeur → Édition) le désactive, comme pour
  [HTML](/docs/html).

Un `tsserver` qui meurt redémarre le serveur, dans la limite du
[plafond de plantages](/docs/lsp#while-the-server-works), et la barre d’état indique qu’il s’est arrêté
de façon inattendue. Les fichiers JavaScript et TypeScript gardent leur serveur jusqu’à
**50 000 lignes**, même quand la limite **Désactiver le serveur de langage au-delà de** est plus basse.

**Un projet trop gros pour la mémoire du serveur.** `tsserver` s’exécute dans Node.js, qui
lui donne par défaut un heap de 4 Go ; un très gros programme (le propre dépôt de VS Code,
12 000 fichiers dans un seul `tsconfig.json`) a besoin de plus. Quand la mémoire lui manque,
le serveur n’est pas redémarré pour se heurter au même mur : la barre d’état indique « TypeScript
a manqué de mémoire sur *projet* avec un tas de 4 Go », les onglets du projet perdent leurs
diagnostics, et Editora propose de doubler la mémoire et de redémarrer le serveur, jusqu’à
la moitié de la mémoire de votre ordinateur. **Paramètres → LSP → TypeScript → Mémoire du
serveur TypeScript (Mo)** la règle vous-même, pour tous les projets (0 garde la valeur par
défaut de Node). Sur un gros projet (2 000 fichiers TypeScript et JavaScript ou plus, sans
compter `node_modules`, `dist` et `out`), un serveur doté de plus que la mémoire par défaut
compte parmi les
[gros serveurs qui se relaient](/docs/lsp#workspace-roots-and-lifetime), en
proportion de sa taille : à 8 Go, il peut attendre qu’un serveur Java s’arrête d’abord. Un
projet plus petit ne remplit jamais cette mémoire, si bien que son serveur démarre aussitôt.

**Racines d’espace de travail.** Sans projet ouvert, la racine du serveur d’un fichier est le
dossier le plus proche qui contient un `tsconfig.json` ou un `jsconfig.json`, puis un dossier avec un
`package.json`, puis le dépôt Git. Un monorepo n’a toujours qu’**un seul serveur** :
la racine s’élargit au dossier le plus extérieur au-dessus qui est la racine d’un workspace, un dossier
avec un `package.json` qui liste des `"workspaces"`, un `pnpm-workspace.yaml`, ou un
`tsconfig.json` avec des `"references"`. Elle ne s’élargit jamais à votre dossier personnel ni
au-dessus, ni hors d’un projet ouvert. Les scripts qui n’ont rien de tout cela au-dessus
d’eux partagent un même serveur, où qu’ils soient, au lieu d’en démarrer un chacun.

![main.ts avec le curseur sur checkout et la carte de survol du serveur TypeScript : (alias) checkout(shelf: readonly Item[], limit: number): Receipt, importé de ./shelf.ts ; la barre d’état affiche LSP : TypeScript 6.0.3](/screenshots/docs/ts-hover.png "Le survol du serveur TypeScript sur une fonction importée.")

### Le TypeScript propre à un dossier et l’invitation à approuver

Quand un dossier n’apporte rien d’autre à approuver que son propre TypeScript, l’invitation à approuver
ne demande que cela : **Exécuter le TypeScript du dossier *name* ?** Elle indique qu’une
fois le dossier approuvé, les fonctions JavaScript et TypeScript exécutent cette copie au lieu de
celle d’Editora, et que son code s’exécute avec vos privilèges. Chaque copie est listée sur
une ligne, par exemple *TypeScript 5.9.3 dans node_modules/typescript, exécuté par le
serveur TypeScript / JavaScript*. Quand le dossier a aussi un
`.editora/settings.json` avec des paramètres à approuver, l’invitation est la question habituelle
**Utiliser les paramètres du dossier *name* ?**, avec les lignes TypeScript dans sa
liste.

Le serveur Astro charge lui aussi un TypeScript. Sa ligne (*… chargé par le serveur
Astro*) n’apparaît que quand le dossier a un `astro.config.*` ou qu’un fichier `.astro`
est ouvert. L’approbation est mémorisée pour le dossier et les dossiers qu’il contient ;
révoquez-la dans Paramètres → Avancé, sous Dossiers approuvés.

### ESLint

L’**ESLint** propre à un projet vérifie les fichiers JavaScript et TypeScript (`.js`,
`.jsx`, `.mjs`, `.cjs`, `.ts`, `.tsx`, `.mts` et `.cts`) quand le projet a une configuration
ESLint (`eslint.config.*`, un fichier `.eslintrc*`, ou une clé `eslintConfig`
dans `package.json`) et ESLint installé dans `node_modules`. Il vérifie un
fichier quand son onglet s’affiche, 2 s après que vous arrêtez de taper, et à l’enregistrement. Ses
problèmes rejoignent ceux du serveur TypeScript dans les soulignements ondulés, le compteur de problèmes et
la fenêtre Problèmes, avec **eslint** comme source. ESLint s’exécute depuis le dossier de sa
configuration, sur le Node.js du projet, et seulement depuis le
`node_modules` du projet : une copie globale ou du `PATH` n’est jamais utilisée.

- **Actions de code** liste les correctifs et suggestions de chaque problème, comme *Corriger
  ce problème no-var*, et *Corriger tous les problèmes ESLint corrigeables automatiquement*. Ils s’affichent
  tant que le serveur TypeScript tourne ; l’ampoule ne s’allume pas sur une ligne
  qui n’a que des problèmes ESLint.
- **ESLint : Corriger tous les problèmes** (`eslint.fixAll`) applique toutes les corrections automatiques
  au fichier actif. La barre d’état indique combien de problèmes restent. Une correction
  issue d’une vérification antérieure à votre dernière modification est refusée avec *Le fichier a changé
  depuis la vérification d’ESLint* ; réessayez un instant plus tard.

ESLint charge la configuration et les plugins du projet, qui sont du code : il ne
s’exécute donc que dans un [dossier approuvé](/docs/trusted-folders). Dans un dossier
non approuvé, le premier fichier JavaScript ou TypeScript du projet le signale
une fois par fenêtre, avec **Approuver le dossier** et **Plus tard**. Un projet qui a une
configuration mais pas ESLint installé reste silencieux ; la ligne **ESLint** de Doctor
indique *Configuration ESLint trouvée, mais ESLint n’est pas installé*.

Les problèmes d’ESLint ne s’affichent que tant que **Activer LSP (serveurs de langage)** est activé.
**ESLint : Corriger tous les problèmes**, les corrections à l’enregistrement et Prettier ou Biome fonctionnent
même désactivé. Pour arrêter ESLint, désactivez **Vérifier avec ESLint** (voir
[les paramètres](#eslint-and-formatting-settings)).

### Formater JavaScript et TypeScript

**Formater le document** (`lsp.formatDocument`) sur un fichier JavaScript ou TypeScript
utilise le paramètre **Formateur** :

- **Automatique** (par défaut) : le **Prettier** du projet quand le projet l’utilise
  (un fichier de configuration Prettier, une clé `prettier` dans `package.json`, ou
  Prettier parmi ses dépendances) et l’a installé ; sinon son **Biome**
  quand il a un `biome.json` ou un `biome.jsonc` et Biome installé ; sinon le
  serveur TypeScript.
- **Prettier** ou **Biome** : cet outil, quand il est installé dans le projet,
  quoi que dise la configuration.
- **Serveur TypeScript** : toujours le serveur.

Prettier et Biome s’exécutent depuis le `node_modules` du projet, sur le
Node.js du projet, et seulement dans un dossier approuvé. Avec **Automatique**, un dossier non approuvé
ou un outil manquant laisse le fichier au serveur. Avec **Prettier** ou
**Biome**, un outil qui ne peut pas s’exécuter en donne la raison dans la barre d’état et laisse le
texte tel quel. Le résultat est une seule modification annulable, et la barre d’état nomme
l’outil, par exemple *Formaté avec Prettier*. Quand l’outil échoue, la barre
d’état affiche sa première ligne d’erreur et le texte reste tel qu’il était.

Avec une sélection, Formater le document donne à Prettier la plage de la sélection. Biome,
ou l’absence d’outil, laisse la plage au serveur.

### Actions à l’enregistrement

Trois interrupteurs rangent un fichier JavaScript ou TypeScript après son enregistrement, dans cet
ordre : **Organiser les imports à l’enregistrement**, **Appliquer les corrections ESLint à l’enregistrement** et
**Formater à l’enregistrement**. Ils s’exécutent après un enregistrement explicite, jamais après l’enregistrement automatique.
Quand ils modifient le fichier, Editora l’enregistre de nouveau, et une seule annulation reprend toutes
leurs modifications. Une étape est sautée si vous tapez dans le fichier pendant qu’elle s’exécute.
Organiser les imports a besoin du serveur TypeScript. Les trois sont désactivés par défaut.

### Paramètres ESLint et formatage

Le groupe **ESLint et formatage** de la carte TypeScript / JavaScript dans
**Paramètres → LSP** contient :

| Paramètre | Valeurs | Par défaut |
|---|---|---|
| **Vérifier avec ESLint** | Activé · Désactivé | Activé |
| **Formateur** | Automatique · Prettier · Biome · Serveur TypeScript | Automatique |
| **Organiser les imports à l’enregistrement** | Activé · Désactivé | Désactivé |
| **Appliquer les corrections ESLint à l’enregistrement** | Activé · Désactivé | Désactivé |
| **Formater à l’enregistrement** | Activé · Désactivé | Désactivé |

Ils s’appliquent à toutes les fenêtres à la fois.

## Exécution

<a id="running-nodejs-scripts"></a>Un fichier `.js`, `.mjs`, `.cjs`, `.ts`, `.mts` ou `.cts` s’exécute sous Node.js, de
même qu’un script dont le shebang nomme `node`. Un fichier de déclaration de types (`.d.ts`)
ne contient pas de code : il n’a donc pas de ▶. Les fichiers JSX et TSX ont besoin d’un bundler : Exécuter ne les
lance donc pas.

**Quel Node.js s’exécute.** Exécuter, les configurations d’exécution, Déboguer, les scripts npm et le
serveur de langage TypeScript utilisent tous le même Node.js. Le premier de ceux-ci l’emporte :

1. le champ **Node.js** d’une configuration d’exécution ;
2. la version que nomme un fichier `.nvmrc` ou `.node-version`, quand nvm a cette
   version installée. Le fichier est cherché depuis le dossier du script jusqu’à la
   racine du projet, si bien que le `.nvmrc` racine d’un monorepo vaut pour chacun de ses paquets
   (sans projet ouvert, la recherche s’arrête au dossier du paquet). Les
   versions de nvm sont cherchées dans `$NVM_DIR` (ou `$XDG_CONFIG_HOME/nvm`), puis dans
   `~/.nvm`. Une version comme
   `20` ou `20.11` prend l’installation correspondante la plus récente ; un alias comme `lts/*`
   n’est pas suivi ;
3. le champ **Node.js** de la carte **Node.js** de **Paramètres → Outils
   de build** ;
4. `node` de votre `PATH` (le `PATH` du shell de connexion, si bien que la version par défaut de nvm, fnm
   ou Volta compte).

Quand un `.nvmrc` demande une version que nvm n’a pas, l’exécution continue avec
le Node.js suivant de la liste, et la console Exécuter le dit d’abord, par exemple
*.nvmrc demande Node.js 18, que nvm n’a pas : utilisation à la place de paramètre
Node.js*.

Sur un hôte distant, dans WSL ou dans un conteneur, Exécuter, le ▶ d’un fichier de test et Déboguer
choisissent dans le même ordre, avec les réponses de cet hôte. Le `.nvmrc` ou le
`.node-version` est lu sur l’hôte, depuis le dossier du script jusqu’au projet
(ou au dossier du paquet, sans projet). La version vient du nvm de l’hôte
(`$NVM_DIR`, sinon `$XDG_CONFIG_HOME/nvm`, puis `~/.nvm` sur l’hôte). L’étape 3 est
le **Node.js** défini pour cet hôte dans Paramètres → Distant → Cet hôte, et l’étape 4
le `node` de l’hôte. Une version que le nvm de l’hôte n’a pas, ou un alias comme
`lts/*`, se rabat sur ces deux-là, et la console Exécuter le dit.

Les autres serveurs de langage npm d’Editora (HTML, CSS, JSON, YAML, Bash, Pyright…)
sautent l’étape 2 : ils tournent sur le paramètre **Node.js**, sinon `node` de votre `PATH`, si bien
qu’un ancien Node.js épinglé par un projet ne peut pas les casser.

L’infobulle de la puce d’environnement d’exécution de la fenêtre Exécuter se termine par l’origine du choix de ce Node.js,
par exemple *Choisi par : .nvmrc, via nvm*, sur un hôte aussi.
[Doctor](/docs/doctor) a une ligne **Node.js** qui nomme le
Node.js utilisé et la raison de ce choix, par exemple *paramètre Node.js* ou
*.nvmrc, via nvm*.

**Où il s’exécute.** Un script s’exécute dans le dossier de son paquet : le dossier le plus proche au-dessus
de lui qui contient un `package.json`, jamais un dossier dans `node_modules` et jamais votre dossier
personnel. Sans `package.json`, il s’exécute dans le dossier propre du script.

**Comment il s’exécute.** Editora ajoute `--enable-source-maps`, pour qu’une trace de pile issue de
code compilé nomme la source d’origine, et définit `FORCE_COLOR=1`, pour que la console
Exécuter affiche les couleurs du programme (sauf si vous définissez `NO_COLOR`). Un shebang
`node` garde ses options, comme `#!/usr/bin/env -S node --no-warnings`, mais
s’exécute sous le Node.js choisi ci-dessus. Un shebang qui nomme `deno`, `bun`, `tsx`
ou `ts-node` s’exécute avec ce programme, tel qu’écrit.

**TypeScript** s’exécute de la première façon qui fonctionne pour le fichier :

1. **Le tsx du projet.** Quand `node_modules/tsx` se trouve dans le dossier du fichier ou dans un
   dossier au-dessus (jusqu’à la racine du projet), Node.js exécute le fichier avec
   `--import tsx`. C’est toujours le Node.js choisi ci-dessus, avec ses options.
2. **Le fichier compilé.** Quand le `tsconfig.json` le plus proche a un `outDir` et
   que le fichier vers lequel il compile existe (`src/index.ts` → `dist/index.js`), ce fichier
   s’exécute, avec les source maps. La première ligne de la console le dit : *Exécution du fichier
   compilé dist/index.js (construit à partir de src/index.ts)*. Quand le fichier compilé est
   plus ancien que sa source, la ligne invite à recompiler pour exécuter vos dernières
   modifications.
3. **Node.js simple** 22.18 ou plus récent, qui retire lui-même les types. Sur un
   Node.js plus ancien, Exécuter indique que le fichier a besoin de 22.18 ou plus récent (ou de tsx) au lieu
   d’afficher une erreur de syntaxe. Node.js simple ne sait pas faire correspondre un import de `./greet.js`
   à `greet.ts`, ce qui est la façon dont un projet `"module": "NodeNext"` écrit ses
   imports ; quand cet import échoue, une indication suit l’erreur : ajoutez tsx au
   projet (`npm install -D tsx`), ou compilez-le pour qu’Exécuter utilise le fichier compilé.

Le ▶ d’un fichier de test TypeScript prend le même chemin.

**Fichiers de test.** Le ▶ d’un fichier de test exécute ses tests, sous Jest, Vitest, Deno
ou `node --test` ; voir [Tests](#tests).

**Projets Deno.** Un fichier dont le fichier de projet le plus proche au-dessus est un `deno.json`
ou un `deno.jsonc` (avant tout `package.json`) s’exécute sous Deno, comme
`deno run --allow-all`, depuis le dossier de ce `deno.json`. Toutes les permissions
sont accordées parce que la console Exécuter ne peut pas répondre aux demandes de permission de Deno. Un
shebang qui nomme un programme, ou un Node.js défini dans une configuration d’exécution, l’emporte
toujours. Editora trouve `deno` dans votre `PATH`, sinon dans `$DENO_INSTALL/bin`, sinon dans
`~/.deno/bin` ; sans lui, Exécuter indique que le fichier fait partie d’un projet Deno et qu’il faut
installer Deno depuis deno.com.

Pendant que le programme tourne, la fenêtre Exécuter nomme son environnement d’exécution, par exemple
**Node.js 24.18.1** (voir
[Sous quel environnement un programme s’exécute](/docs/run-debug#which-runtime-a-program-runs-under)).

## Tests

Un fichier de test est un fichier `*.test.*` ou `*.spec.*`, ou n’importe quel script sous un dossier `test/`,
`tests/` ou `__tests__/`. Son ▶ et Exécuter le fichier exécutent ses tests avec le
lanceur propre au paquet, et **Lancer le test au curseur** (`test.runAtCaret`) n’exécute que
le test ou le bloc `describe` où se trouve le curseur. Le test au curseur est trouvé
d’après les appels `describe`, `context`, `suite`, `it` et `test` qui l’entourent (avec
`.only`, `.skip`, `.each` et consorts) ; quand un nom sur le chemin n’est pas une simple
chaîne, comme un gabarit avec `${…}`, tout le fichier s’exécute. Les résultats remplissent
[Résultats des tests](/docs/test-runner), et **Relancer les tests échoués** et
**Relancer ce test** les relancent avec le filtre propre au lanceur.

**Jest et Vitest.** Un paquet utilise Vitest quand il a un fichier `vitest.config.*`
ou liste `vitest` dans ses dépendances, sinon Jest quand il a un fichier
`jest.config.*`, une dépendance `jest` ou `jest-cli`, ou une clé `"jest"` dans
son `package.json`. Le lanceur doit être installé dans `node_modules` (dans le
paquet ou un dossier au-dessus, comme dans un workspace) ; avant `npm install`, le
fichier s’exécute sous `node --test`. Editora exécute le script propre au lanceur sous le
Node.js choisi [comme pour Exécuter](#running), depuis le dossier du paquet :
Jest avec `--runInBand`, Vitest avec `vitest run`, qui s’exécute une fois au lieu
de surveiller. Un test au curseur est passé par son nom (`-t`).

**Deno.** Un fichier de test d’un [projet Deno](#running) (`test.ts`,
`*_test.ts`, `*.test.ts` et consorts) s’exécute sous `deno test --allow-all` ; un
test au curseur s’exécute seul avec `--filter`. Un appel `Deno.test(…)` de premier niveau ou un appel
`describe`, `it` ou `test` est le test au curseur, puisque le filtre de Deno
ne correspond qu’aux tests de premier niveau.

**node:test.** Sans l’un ou l’autre lanceur, un fichier de test s’exécute sous `node --test`.
La console Exécuter affiche le rapport lisible propre à node, tandis que Résultats des tests lit un
rapport TAP de la même exécution. Un fichier de test qui ne se charge pas, par exemple à cause d’un
module manquant, est une ligne en échec qui porte le nom du fichier, avec l’erreur et sa
pile. Un test ignoré ou marqué todo s’affiche comme ignoré sous son propre nom, avec ou
sans raison. Relancer les tests échoués sur un fichier qui ne s’est pas chargé relance tout le
fichier.

## Débogage

**Déboguer** sur un fichier JavaScript ou TypeScript (`.js`, `.mjs`, `.cjs`, `.ts`,
`.mts`, `.cts`, ou un script avec un shebang `node`) l’exécute sous vscode-js-debug,
lancé exactement comme Exécuter le lance : le même Node.js, les mêmes options, le même environnement et le même
dossier, et pour TypeScript le tsx du projet ou le fichier compilé (voir
[Scripts Node.js](#running)). Ce Node.js est choisi comme décrit dans
[Quel Node.js s’exécute](#running) : celui d’une configuration, puis le
`.nvmrc` ou le `.node-version` d’un projet, puis la carte **Node.js** de **Paramètres → Outils
de build**, puis `node` de votre `PATH`. La première ligne de la console de débogage est la commande exécutée. Quand
c’est un fichier compilé plus ancien que sa source, une ligne rouge le dit : compilez d’abord le projet
pour déboguer vos dernières modifications. La carte **JavaScript** de **Paramètres →
Débogage** a un lien vers la carte Node.js, et sa ligne **Détecté** nomme la
version de vscode-js-debug et le Node.js sur lequel il tourne, par exemple *trouvé (1.117.0 ·
Node.js v24.18.1)*.

- Les fichiers **TypeScript** sans tsx ni fichier compilé sont débogués sur Node.js
  simple 22.18 ou plus récent. Avec un Node.js plus ancien, Déboguer le dit. Dans un projet
  qui compile son TypeScript, un point d’arrêt dans une source `.ts` s’y arrête quand
  le JavaScript compilé s’exécute, grâce à ses source maps.
- Les fichiers **JSX et TSX** ne peuvent pas être exécutés par Node.js. Déboguez plutôt le JavaScript
  compilé ; un point d’arrêt dans le fichier `.jsx` ou `.tsx` s’y arrête quand même grâce à
  sa source map.
- **Sortie et entrée.** Toute la sortie arrive dans la console de débogage dans l’ordre où le
  programme l’a écrite, avec ses couleurs, y compris `process.stdout.write` et les invites
  `readline`. La sortie vers stderr n’est pas affichée en rouge, parce qu’elle partage le
  flux de stdout pour garder cet ordre. Le programme peut lire les lignes que vous y tapez
  (voir
  [Entrée du programme dans la console de débogage](/docs/debugging#program-input-in-the-debug-console)).
- Les modules propres à Node.js sont ignorés : « Entrer » n’y entre donc pas. Dans la
  pile d’appels, les cadres propres à Node.js se replient en une ligne, par exemple *… 7 cadres de
  code d’exécution ou de bibliothèque (cliquer pour les afficher)* ; cliquez dessus pour les voir.
- Le code exécuté via `eval` s’ouvre en lecture seule là où il s’arrête, et accepte des
  points d’arrêt pour la session (voir [Code sans fichier](/docs/debugging-threads#code-without-a-file)).
  **Débogage : Sources chargées…** liste les scripts du programme
  ([Sources et modules chargés](/docs/debugging-threads#loaded-sources-and-modules)).
- Les [points d’arrêt lambda](/docs/debugging-breakpoints#lambda-breakpoints) s’arrêtent dans les fonctions fléchées et les
  expressions de fonction à chaque exécution.
- Chaque point d’arrêt est placé avant que le programme commence à s’exécuter : un point d’arrêt sur les
  premières lignes du programme, ou dans une fonction qu’il appelle tout de suite, s’arrête donc dès la
  première exécution.
- Une condition de point d’arrêt qui n’est pas du JavaScript valide marque le point d’arrêt comme
  rejeté, et la console en donne la raison, une fois.
- Les processus enfants et les worker threads affichent tous leurs threads. La ligne d’état
  nomme le fichier où un thread s’est arrêté, par exemple *Suspendu dans worker.js —
  parent.js*.
- **Déboguer le test au curseur** (`test.debugAtCaret`) exécute le test au curseur
  sous le lanceur du paquet (voir [Tests](#tests)) et s’arrête à ses
  points d’arrêt : Jest dans un seul processus (`--runInBand`), Vitest avec ses workers
  attachés à mesure qu’ils démarrent, ou `node --test` avec un motif de nom.
- **Deno.** Déboguer sur un fichier d’un [projet Deno](#running) l’exécute sous
  `deno run` (`deno test` pour un test, ou Déboguer le test au curseur) avec
  `--inspect-wait`, et vscode-js-debug s’y attache.
- Les [configurations d’exécution](/docs/run-debug#run-configurations) **script Node.js** et **script npm**
  peuvent être déboguées, lancées comme Exécuter les lance.

**Applications Electron.** Dans un paquet dont les dépendances nomment `electron`, avec
Electron installé dans `node_modules`, Déboguer sur le fichier principal de l’application (le
`main` du paquet) ou sur n’importe quel fichier qui charge `electron` (un module de fenêtre, un
script de préchargement) débogue toute l’application, comme le font ensemble les configurations
*Electron: Main* et *Electron: Renderer* de VS Code : le processus principal sous le
débogueur, et les fenêtres de l’application auxquelles il s’attache, dans une seconde session. Les points d’arrêt
s’arrêtent aussi bien dans les fichiers du processus principal que dans les scripts des pages, et **Arrêter**
met fin aux deux sessions et à l’application. Les arguments définis par **Fichier : Exécuter avec des
arguments…** vont à Electron. *Exécuter le fichier* sur les mêmes fichiers démarre l’application, comme le fait
`npm start` (`electron .`). Electron télécharge son programme au premier
démarrage, pas lors de `npm install` ; d’ici là Editora le signale, et
`npx install-electron` dans le dossier de l’application (ou un `npm start`) le récupère.

**S’attacher à un programme en cours.** Démarrez Node.js avec `--inspect` (par exemple
`node --inspect server.js`), puis lancez **Débogage : Attacher à un programme en cours…**
(`debug.attach`) sur un fichier JavaScript ou TypeScript. Il demande le
`host:port` de l’inspecteur, comme `localhost:9229`. Une fois attachée, la console
nomme l’adresse, par exemple *Attaché à 127.0.0.1:9229.* Un programme démarré avec `--inspect-brk` attend
avant sa première ligne ; s’attacher ne le démarre pas : appuyez donc sur Continuer. La
liste des adresses précédentes ne vaut que pour une JVM : sur un fichier JavaScript ou TypeScript,
Attacher et **Débogage : Rattacher** demandent tous deux l’adresse de l’inspecteur.
[Attacher à un processus](/docs/debugging-sessions#attach-to-process) liste plutôt les programmes Node.js démarrés avec
`--inspect`, pour que vous n’ayez pas besoin de l’adresse.

vscode-js-debug lui-même a besoin de Node.js 18 ou plus récent pour tourner. Un Node.js plus ancien
choisi pour un projet exécute quand même le programme, tandis que vscode-js-debug tourne sur le
Node.js 18 ou plus récent le plus récent dont dispose nvm, sinon `node` de votre `PATH`. Quand
vscode-js-debug ne peut pas démarrer, ou qu’aucun Node.js assez récent n’est trouvé, Déboguer le dit
au lieu de s’arrêter sans un mot. **Installer…** sur la carte JavaScript
n’installe que vscode-js-debug v1.117.0, une version testée avec Editora.

## Déboguer dans un navigateur

**Débogage : Déboguer dans le navigateur…** (`debug.browser`, dans **Exécuter ▸ Lancer et attacher**)
ouvre une page web dans Chrome, Edge ou un autre navigateur Chromium (Chromium, Brave,
Vivaldi) sous vscode-js-debug, ou dans Firefox sous vscode-firefox-debug, comme le fait VS
Code. Les points d’arrêt dans les scripts
de la page l’arrêtent, avec ses variables, sa pile d’appels, la sortie de la console, le pas à pas et
l’évaluation comme pour un programme Node.js, et grâce aux source maps un point d’arrêt dans
votre source TypeScript ou de framework s’arrête aussi. La liste propose le fichier HTML de
l’éditeur (*Cette page : …*), les pages que vous avez déjà déboguées, et **Autre
page…**, qui demande une URL, comme le `localhost:5173` de votre serveur de développement.

**Débogage : Démarrer / Continuer** (`debug.start`) sur un fichier HTML sert son dossier comme le fait
l’[aperçu en direct](/docs/html-live-preview) et ouvre la page dans le
navigateur. Un fichier HTML accepte des points d’arrêt dans ses scripts en ligne.

**Débogage : Attacher au navigateur…** (`debug.attachBrowser`, aussi dans **Exécuter ▸ Lancer
et attacher**), ou **Débogage : Attacher à un programme en cours…** sur un fichier HTML,
s’attache à un Chrome ou un Edge démarré avec `--remote-debugging-port=9222` ; il
demande le port. Avec Firefox choisi, il s’attache à un Firefox démarré avec
`-start-debugger-server 6000`, dont `about:config` autorise le débogage distant
(`devtools.debugger.remote-enabled` et `devtools.chrome.enabled` activés,
`devtools.debugger.prompt-connection` désactivé). Une configuration `chrome`, `msedge` ou `firefox`
de [launch.json](/docs/debugging-sessions#launchjson-configurations)
lance ou s’attache comme dans VS Code.

Le navigateur tourne avec un profil propre à Editora, conservé entre les sessions : une
page sur laquelle vous vous êtes connecté le reste, et votre profil habituel n’est pas touché.
Arrêter ferme le navigateur. **Déboguer les pages web dans**, sur la carte JavaScript de
**Paramètres → Débogage**, choisit le navigateur ; **Automatique** prend le navigateur de l’aperçu
HTML quand c’est un navigateur Chromium, sinon le premier installé parmi Chrome, Edge,
Chromium, Brave et Vivaldi, et Firefox quand c’est le seul
installé. Quand le navigateur choisi est introuvable, un autre est utilisé et la barre
d’état le dit. Safari ne peut pas être débogué de cette façon.

**Firefox** a besoin de son débogueur, vscode-firefox-debug (l’adaptateur du
*Debugger for Firefox* de VS Code), qui tourne sur Node.js : la carte **Firefox** de
**Paramètres → Débogage** le trouve comme indiqué sur celle-ci, sinon dans l’installation propre d’Editora,
sinon dans l’extension de VS Code, et son bouton **Installer…** télécharge la version 2.15.0.
Firefox tourne lui aussi avec un profil propre à Editora, conservé entre les sessions. Une
instruction `debugger;` s’arrête dans Firefox comme dans Chrome ; ses points d’arrêt
sur exception sont *Toutes les exceptions*, *Exceptions non interceptées* et *Debugger
Statements*, cette dernière activée par défaut.

Le navigateur a 30 secondes pour démarrer ; le `timeout` propre à une configuration launch.json
fixe une autre limite. Quand le débogueur renonce au navigateur, ou que le
navigateur quitte pendant son démarrage, la barre d’état le dit et la console de débogage
affiche l’erreur propre au débogueur.
