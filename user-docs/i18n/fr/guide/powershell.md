---
title: "PowerShell"
description: "Intelligence du code et débogage PowerShell avec PowerShell Editor Services."
source: b8df88f76b2a
---

PowerShell tire son intelligence du code et son débogage de PowerShell Editor Services
(PSES), le moteur de l’extension PowerShell de VS Code, qui tourne sur `pwsh`
(PowerShell 7). Editora n’installe ni l’un ni l’autre ; voir
[Installer PSES](#installing-pses).

![shelf.ps1 dans l’éditeur, avec son bloc param et la liste des articles, et le panneau Structure listant les fonctions Invoke-Checkout, ConvertTo-Quantity et Invoke-Restock](/screenshots/docs/lang-powershell.png "Un script PowerShell et son plan dans le panneau Structure.")

## Serveur de langage

<a id="code-intelligence"></a>PSES est le [serveur de langage](/docs/lsp) de PowerShell : diagnostics de
PSScriptAnalyzer (un alias dans un script, une variable inutilisée), complétion,
survol, aller à la définition, références, renommage, mise en forme, symboles du document et
repli. Une **Commande du serveur PowerShell** vide sous **Paramètres → LSP** démarre
PSES depuis l’endroit où le débogueur le trouve, sur `pwsh` ; définissez votre propre commande pour
le démarrer autrement.

## Exécution

Un script `.ps1` a un ▶ sur sa première ligne. **Exécuter le fichier** (`file.run` : `C-c r`
dans le clavier Emacs, Ctrl+Shift+B (⌘⇧B sur macOS) dans VS Code) l’exécute avec
`pwsh -NoLogo -NoProfile -File`, dans son dossier, avec les arguments définis par
**Fichier : Exécuter avec des arguments…**. Sous Windows sans `pwsh`, c’est le
`powershell` de Windows PowerShell qui l’exécute. Un module (`.psm1`) ou un fichier de données (`.psd1`) n’a pas de ▶.

## Débogage

**Débogage : Démarrer / Continuer** (`debug.start` : `C-c C-d d` dans le clavier Emacs,
F5 dans les claviers VS Code, CUA et Sublime Text, Shift+F9 (⌃D sur macOS) dans le clavier IntelliJ IDEA) sur un `.ps1` le débogue sur PSES,
dans son dossier, avec ses arguments :

- **Points d’arrêt**, avec conditions, nombres de passages et messages de journal, et
  **points d’arrêt de fonction** par le nom d’une commande.
- **Pas à pas**, la **pile d’appels**, et **Variables** dans les portées de PowerShell :
  Auto, Local, Script et Global. **Définir la valeur** modifie une variable.
- La **console de débogage** évalue une expression dans le cadre arrêté.
- **La sortie du script** arrive dans la console de débogage pendant son exécution : sa sortie,
  `Write-Host`, les avertissements (`WARNING:`), les messages verbose et debug, et les erreurs,
  mis en forme comme la console de PowerShell les met en forme.

Une configuration **launch.json** de type `PowerShell` avec `request: launch`
exécute son `script`, un fichier ou une commande, avec ses `args` et son `cwd`, de la même
façon. S’attacher à un PowerShell en cours d’exécution n’est pas pris en charge.

PSES n’a pas de console propre dans une session de débogage (sa console a besoin d’un vrai
terminal) : le script s’exécute donc enveloppé, ses flux sont fusionnés et écrits sur la
sortie d’erreur standard de PSES, que la console de débogage affiche. Un script qui lit
une saisie avec `Read-Host` ne reçoit rien.

## Installer PSES

Installez [PowerShell](https://learn.microsoft.com/powershell/scripting/install/installing-powershell),
et soit l’extension PowerShell de VS Code, soit le zip de la version de PSES depuis
[github.com/PowerShell/PowerShellEditorServices](https://github.com/PowerShell/PowerShellEditorServices/releases).
Editora trouve le `Start-EditorServices.ps1` de PSES :

- au chemin défini sous **Paramètres → Débogage → PowerShell** : le script, ou
  le dossier où vous avez décompressé la version ;
- sinon dans le dossier propre à Editora, `plugins/dap/powershell` sous son dossier
  de paramètres (`~/.editora`) : décompressez-y la version et rien n’est à régler ;
- sinon dans l’extension PowerShell de VS Code (`ms-vscode.powershell`), la plus récente.

La carte **PowerShell** de **Paramètres → Débogage** indique s’il a été trouvé,
et **Doctor** a une ligne pour lui.
