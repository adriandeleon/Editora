---
title: "Lua"
description: "Intelligence du code Lua avec lua-language-server, et débogage avec Local Lua Debugger."
source: 887508a09ea9
---

Lua tire son intelligence du code de **lua-language-server** et son débogage de
**Local Lua Debugger**, le débogueur de l’extension Local Lua Debugger de VS Code.

![shelf.lua dans l’éditeur et la fenêtre d’outils Structure listant ses fonctions locales item, checkout et parse_quantity, avec la ligne où chacune commence](/screenshots/docs/lang-lua.png "Un script Lua et son plan dans la fenêtre d’outils Structure.")

## Serveur de langage

<a id="code-intelligence"></a>`lua-language-server` est le [serveur de langage](/docs/lsp) de Lua : diagnostics,
complétion, survol, aller à la définition, références, renommage et symboles du document.
Editora le trouve dans votre `PATH`, ou à la commande définie sur la carte Lua de
**Paramètres → LSP** ; le bouton **Installer…** de la carte télécharge sa version
pour votre système dans votre dossier de configuration
(voir [Installation en un clic](/docs/lsp#one-click-install)).

## Exécution

Un fichier Lua n’a ni ▶ ni Exécuter le fichier. Exécutez un script sous le débogueur avec
**Débogage : Démarrer / Continuer** (voir [Débogage](#debugging)), ou avec `lua` dans le
[Terminal](/docs/terminal).

## Débogage

**Débogage : Démarrer / Continuer** (`debug.start` : `C-c C-d d` dans le clavier Emacs,
F5 dans les claviers VS Code, CUA et Sublime Text, Shift+F9 (⌃D sur macOS) dans le clavier IntelliJ IDEA) sur un script `.lua`
le débogue, dans son dossier, avec les arguments définis par **Fichier : Exécuter avec des arguments…** :

- **Points d’arrêt**, avec conditions.
- **Pas à pas** et la **pile d’appels**.
- **Variables** : les variables locales, upvalues et globales du cadre. **Définir la valeur**
  modifie une variable.
- **Les Espions**, les survols et la console de débogage évaluent une expression dans le
  cadre arrêté.
- Une erreur levée **arrête** le programme là où elle a été levée.
- **La sortie du script** apparaît dans la console de débogage.

Le script tourne sur le `lua` de votre `PATH` ; sans lui, Editora prend le
premier qu’il trouve parmi `lua5.4`, `lua5.3`, `luajit`, `lua5.2` et `lua5.1`.

Une configuration **launch.json** de type `lua-local` avec `request: launch`
fonctionne aussi, comme dans VS Code : son `program` nomme l’interpréteur `lua` et
le `file` à exécuter, avec ses `args` et son `cwd`. Local Lua Debugger ne fait que lancer
des scripts : un attachement `lua-local` n’est donc pas pris en charge.

## Installer Local Lua Debugger

Editora trouve le `debugAdapter.js` de Local Lua Debugger :

- au chemin défini sur la carte **Lua (local-lua-debugger)** de
  **Paramètres → Débogage** (le fichier ou son dossier) ;
- sinon dans l’installation propre à Editora, que télécharge le bouton **Installer…** de la carte
  (Local Lua Debugger 0.3.3, vérifié par rapport à son SHA-256) ;
- sinon dans l’extension Local Lua Debugger de VS Code
  (`tomblind.local-lua-debugger-vscode`).

Le débogueur tourne sur **Node.js**, qui doit être dans votre `PATH`. L’interrupteur
**Activer le débogage Lua (local-lua-debugger)** de la carte désactive et réactive le débogage Lua, et
[Doctor](/docs/doctor) a une ligne pour lui.
