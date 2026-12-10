---
title: CSS & JSON
description: "Les serveurs de langage CSS et JSON de vscode-langservers-extracted, installés avec le serveur HTML."
source: 51881141a9f8
---

Les fichiers CSS et JSON tirent leur intelligence du code des serveurs de langage
CSS et JSON. HTML, son serveur de langage et son aperçu en direct sont sur la page
[HTML](/docs/html).

## Serveurs de langage

Les fichiers CSS et JSON utilisent **vscode-css-language-server** et
**vscode-json-language-server**, deux des serveurs extraits de VS Code et
publiés ensemble, avec le serveur HTML, dans le paquet npm
**vscode-langservers-extracted**. Ce sont des programmes Node.js : il leur faut
donc **Node.js**. Si les serveurs de langage sont désactivés, le premier fichier CSS
qu’une fenêtre ouvre demande **Activer l’intelligence de code CSS ?**, avec **Activer** et **Plus tard**, comme
l’[offre Python](/docs/python#language-server).

Une seule installation fournit les serveurs CSS, JSON et HTML. **Installer** sur le bandeau,
**Installer…** sur la carte CSS, JSON ou HTML de Paramètres → LSP, **Installer…** de Doctor
ou **Installer : Serveur de langage…** placent vscode-langservers-extracted
**4.10.0** dans le dossier propre d’Editora ; l’emplacement, le npm et le Node.js
utilisés, et la mise à jour d’une copie plus ancienne sont décrits sous
[L’installer](/docs/html-language-server#installing-it) sur la page HTML. Les serveurs CSS et JSON
tournent sur le même Node.js que le serveur HTML : celui choisi sur la carte
**Node.js** de **Paramètres → Outils de build**, sinon `node` de votre `PATH`,
jamais le `.nvmrc` d’un projet.

Le serveur CSS dessine une petite pastille devant chaque couleur. Cliquez sur la pastille, ou
lancez **LSP : Choisir une couleur…** avec le curseur sur la couleur, pour en choisir une autre ; voir
[Sélecteur de couleur](/docs/html-language-server#colour-picker) sur la page HTML.

**JSON avec commentaires.** Ces fichiers acceptent les commentaires et les virgules finales :
`tsconfig.json` et `jsconfig.json` (et leurs variantes `tsconfig.*.json`),
`.eslintrc`, `.eslintrc.json`, `.babelrc`, `.babelrc.json`, `.swcrc`,
`deno.json`, `bun.lock`, tout fichier `.json` d’un dossier `.vscode`, et les fichiers `*.jsonc`
et `*.code-workspace`. Les autres fichiers `.json` sont en JSON strict.

**package.json et tsconfig.json** sont vérifiés et complétés selon des schémas
fournis avec Editora : ils fonctionnent donc hors ligne. Le serveur JSON signale une option
de compilateur mal orthographiée comme `"strictt"`, une valeur erronée comme `"type": "modul"`,
ou des `"scripts"` qui ne sont pas un objet, et complète et explique les clés et
valeurs de `compilerOptions`. Le schéma tsconfig couvre `tsconfig.json`,
`tsconfig.*.json`, `tsconfig-*.json`, `jsconfig.json` et `jsconfig.*.json`.
Les clés de premier niveau inconnues de `package.json` sont acceptées, puisque les outils y ajoutent les leurs.

![widget.css dans l’éditeur et la fenêtre d’outils Structure listant ses règles avec leurs lignes : :root, body, .widget, .count, .count.negative et .buttons button](/screenshots/docs/lang-css.png "Les règles d’une feuille de style dans la fenêtre d’outils Structure.")
