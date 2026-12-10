---
title: Modifier le code avec un serveur
description: "Actions de code, correctifs rapides, renommage avec aperçu, refactorisations Java, formatage, et les plages de repli et de sélection du serveur."
source: b0415fdb00d6
---

Ce qu’un [serveur de langage](/docs/lsp) apporte pour modifier le code.

## Modifier le code

| Fonction | Commande | Touche Emacs | Autres jeux de raccourcis |
| --- | --- | --- | --- |
| Actions de code / correctifs rapides | `lsp.codeActions` | `C-c l a` | CUA, Sublime Text, VS Code : Ctrl+. ; IntelliJ : Alt+Enter, Ctrl+. |
| Générer (Java) | `lsp.generate` | `C-c l g` | IntelliJ : Alt+Insert |
| Refactoriser ceci (Java) | `lsp.refactorThis` | `C-c l t` | IntelliJ : Ctrl+Alt+Shift+T |
| Annuler la dernière refactorisation | `lsp.undoRefactoring` | `C-c l u` | — |
| Renommer le symbole | `lsp.rename` | `C-c l r` | CUA, Sublime Text, VS Code : F2 ; IntelliJ : Shift+F6 |
| Formater le document (ou la sélection) | `lsp.formatDocument` | `C-c l f` | CUA, Sublime Text, VS Code : Alt+Shift+F ; IntelliJ : Ctrl+Alt+L |
| Organiser les imports | `lsp.organizeImports` | `C-c l o` | VS Code : Alt+Shift+O ; IntelliJ : Ctrl+Alt+O |
| Nettoyer le fichier (Java) | `lsp.cleanUp` | (palette) | — |
| Complétion selon le type (Java) | `lsp.smartTypeCompletion` | (palette) | IntelliJ : Ctrl+Shift+Space |
| Copier le nom complet | `lsp.copyQualifiedName` | (palette) | IntelliJ : Ctrl+Alt+Shift+C |
| Recharger la configuration du projet | `lsp.reloadProject` | (palette) | — |
| Réindenter à la frappe | `view.toggleOnTypeFormatting` | (palette) | — |
| Ajouter les imports du Java collé | `view.togglePasteImports` | (palette) | — |
| Placement intelligent du point-virgule | `view.toggleSmartSemicolon` | (palette) | — |

Les **actions de code** demandent au serveur ce qu’il peut faire au curseur ou
sur la sélection : des correctifs rapides pour les diagnostics qui s’y trouvent,
des assistances, et des refactorisations d’extraction et d’incorporation.
La liste **s’ouvre au curseur**, là où vous regardez, avec les correctifs en
premier, puis les assistances, les refactorisations et les actions de source,
chaque ligne étiquetée en toutes lettres **Correction**, **Assistance**,
**Refactorisation** ou **Générer**, et un titre que le serveur propose deux fois
n’est listé qu’une fois. Les correctifs du problème d’une ligne sont proposés
depuis n’importe où sur cette ligne, pas seulement sur le soulignement ondulé.
Taper du texte réduit la liste aux titres qui contiennent ce que vous tapez
(Backspace l’élargit à nouveau) au lieu de modifier le code derrière elle ; les
flèches ou
`C-n` / `C-p` déplacent la sélection, Enter applique, Escape ou `C-g` ferme la liste. Toutes les formes d’action sont prises en charge, y compris une commande côté serveur dont les
modifications
reviennent par `workspace/applyEdit`. Une modification du fichier ouvert est une
seule étape d’annulation ; une modification qui touche d’autres fichiers est
appliquée et enregistrée comme une seule
[refactorisation](/docs/java#java-refactorings-that-ask-a-question), annulée d’un bloc. `Ctrl-.` / `Cmd-.` est associé dans les jeux de raccourcis VS Code, CUA, Sublime et IntelliJ,
et `C-c l a` dans le jeu de raccourcis Emacs ; la commande est dans la palette et
dans le menu contextuel avec tous les jeux de raccourcis.

**Organiser les imports** fonctionne comme le serveur du fichier le fait : la
requête propre à jdtls, la commande organize-imports de Pyright, ou l’action de
code organize-imports du serveur. Si le serveur n’a rien de tout cela, la barre
d’état le dit. Sur un fichier Python, **Formater le document** utilise Ruff ou
Black ; voir [Formater du Python](/docs/python#formatting-python). Pyright ne
propose aucun correctif rapide à lui, donc sur un fichier Python Editora ajoute
**Importer**, **Supprimer l’import inutilisé** et **Ignorer sur cette ligne** ;
voir [Correctifs rapides Python](/docs/python#python-quick-fixes).

Une modification sur plusieurs fichiers est appliquée **entièrement ou pas du
tout**. Une action qui supprimerait un dossier ou remplacerait un fichier
existant demande d’abord et nomme les chemins, et tout ce qu’une modification
supprime ou remplace est copié au préalable dans
l’[historique local](/docs/local-history) (fichiers texte jusqu’à 5 Mo, tant que
l’historique local est activé). Si Editora
est interrompu au milieu d’une modification qui déplace ou supprime des
fichiers, la prochaine fois que le projet est ouvert une boîte de dialogue
**Refactorisation interrompue** propose de remettre les fichiers en place.

![Shelf.java avec le curseur sur une ligne dont le type est faux et la liste des actions de code ouverte au curseur : deux lignes Correction, Change type of label to double et Change type of total to String, puis une ligne Assistance, Add final modifier for label, chacune étiquetée en toutes lettres](/screenshots/docs/lsp-code-actions.png "Les actions de code s’ouvrent au curseur : les correctifs d’abord, puis les assistances et les refactorisations.")

La **génération de code Java** a sa propre liste, **Générer…** (`lsp.generate`,
Alt+Insert dans le jeu de raccourcis IntelliJ) : **Generate toString()**,
**Generate hashCode() and equals()**, **Generate Constructors**, **Generate
Getters and Setters**, **Generate Delegate Methods** et **Redéfinir/implémenter
des méthodes**
(`lsp.overrideMethods`, Ctrl+O dans le jeu de raccourcis IntelliJ). Pour Java,
elles ne sont pas répétées dans la liste des correctifs rapides. Chacune ouvre
une liste de cases à cocher pour choisir les champs ou les méthodes à inclure,
avec Space pour cocher ou décocher et Enter pour générer ; hashCode() et
equals() commence avec tous les champs cochés, et Enter sans rien de coché le
signale. Delegate Methods demande d’abord le champ auquel déléguer, puis liste
les méthodes de ce champ. Le serveur ne les propose que si l’éditeur déclare
qu’il sait piloter le sélecteur, ce que fait Editora.

![La liste Générer… au-dessus de Shelf.java : Generate Getters, Generate Constructors…, Generate hashCode() and equals()…, Generate toString()…, Override/Implement Methods… et Generate Delegate Methods…, chacune étiquetée Générer](/screenshots/docs/lsp-generate.png "Générer… sur une classe Java.")

**Les refactorisations ont leurs propres commandes**, dans le sous-menu
**Code ▸ Refactoriser** et dans la palette : **Refactoriser ceci…**
(`lsp.refactorThis`) liste celles disponibles au curseur, et **Extraire une
variable**, **Extraire une constante**, **Extraire un champ**, **Extraire une
méthode**, **Introduire un paramètre**, **Incorporer**, **Déplacer…** et
**Changer la signature…** (`lsp.extractVariable`, `lsp.extractConstant`, `lsp.extractField`,
`lsp.extractMethod`, `lsp.introduceParameter`, `lsp.inline`, `lsp.move`,
`lsp.changeSignature`) lancent chacune celle que jdtls propose à cet endroit.

Les refactorisations d’extraction fonctionnent **avec un simple curseur** : sans
sélection, Editora demande au serveur quelles expressions se trouvent là et vous
laisse en choisir une quand il y en a plusieurs. Extraire vers un champ et
Convertir la variable locale en champ demandent où initialiser le champ quand
il y a le choix. Après une extraction, **le renommage s’ouvre sur le nom choisi
par le serveur** (`d`, `getTotal`), pour que vous puissiez le nommer tout de suite.

Java a trois autres refactorisations qui posent d’abord une question (Déplacer,
Extraire une interface et Changer la signature) : voir
[Refactorisations Java qui posent une question](/docs/java#java-refactorings-that-ask-a-question).

**Une refactorisation est une seule modification sur plusieurs fichiers.** Chaque
fichier qu’une refactorisation renomme, déplace ou crée est enregistré, pour que
le projet compile aussitôt, et un fichier qu’elle n’a ouvert que pour le modifier
est enregistré et son onglet fermé. Renommer un fichier `.java` dans
l’arborescence Projet, ou le faire glisser (ou un dossier de package) dans un
autre package, est aussi une telle
refactorisation : la classe est renommée ou sa ligne de package modifiée avec
lui, et les fichiers qui l’utilisent sont mis à jour ; **Annuler le
déplacement** le remet en place de la même façon.
Faire glisser plusieurs fichiers est une seule refactorisation : **Annuler le
déplacement** et **Annuler la dernière refactorisation** les ramènent tous, et
l’un comme l’autre met fin à l’autre. Faire glisser
uniquement des fichiers pour lesquels jdtls n’a rien à changer, comme un fichier
texte, n’est pas une refactorisation, donc la précédente reste annulable. Un seul
glisser-déposer s’exécute à la fois : un dépôt pendant qu’un autre est en cours
invite à déposer de nouveau une fois qu’il est terminé, et Annuler le
déplacement invite à l’annuler une fois qu’il est terminé. Tant que jdtls est
encore en cours de chargement, ou
ne répond pas, Editora demande une fois avant de déplacer des fichiers Java sans
mettre à jour leurs lignes de package. **Annuler** dans l’un de ces fichiers
propose d’annuler la refactorisation dans tous, et **Annuler la dernière
refactorisation** (`lsp.undoRefactoring`) le fait depuis n’importe où, en
remettant en place les fichiers renommés et en supprimant ceux qui ont été
créés. Un renommage vers un nom déjà pris
est signalé une fois appliqué, avec le moyen de revenir en arrière.

Trois commandes se trouvent hors du menu : **Organiser les imports** trie et
élague directement les imports d’un fichier (en Java, JavaScript et TypeScript), **Copier le nom complet** place le nom complet du
symbole au curseur dans le presse-papiers, et **Recharger la configuration du
projet** fait relire au serveur `pom.xml` ou `build.gradle`, aussi depuis
l’onglet `pom.xml`
lui-même. Un fichier de build que vous enregistrez est pris en compte de lui-même,
donc le rechargement est rarement nécessaire. En Java, Organiser les imports
demande quelle classe désigne un nom ambigu comme
`Date` ou `List`, et le correctif rapide **Add all missing imports** fait de même.
La question vous attend : elle n’expire pas tant qu’elle est ouverte, et
disparaît quand le serveur s’arrête (un redémarrage). Un second Organiser les
imports pendant qu’elle est ouverte invite à y répondre d’abord, et un
enregistrement n’organise pas le fichier en dessous.
Si le fichier change pendant que la question est ouverte, la réponse ne
s’applique plus et la barre d’état invite à relancer Organiser les imports.
Après un import Gradle raté, enregistrer le fichier de build corrigé importe le
projet de nouveau, comme le fait **Recharger la configuration du projet** depuis
n’importe lequel de ses onglets.

**Renommer le symbole** renomme dans tout l’espace de travail. L’invite est
pré-remplie avec le nom actuel, et le serveur valide d’abord l’emplacement, donc
vous savez dès le départ quand quelque chose ne peut pas être renommé. Renommer
une classe Java publique **déplace aussi son fichier `.java`**, et l’onglet,
l’état de session et le serveur de langage suivent tous vers le nouveau chemin.
Renommer un fichier `.java` ou un dossier de package dans l’arborescence
**Projet** renomme aussi la classe ou le package, donc les références, les lignes
`package`
et les imports suivent. `F2` est associé dans les jeux de raccourcis VS Code, CUA
et Sublime, `Shift+F6` dans le jeu de raccourcis IntelliJ, et `C-c l r` dans le jeu de raccourcis Emacs.

![L’invite Renommer le symbole au-dessus de Shelf.java : un champ Nouveau nom pré-rempli avec discountFor, le symbole sous le curseur, avec les boutons Annuler et OK](/screenshots/docs/lsp-rename.png "Renommer le symbole : l’invite est pré-remplie, et le serveur a déjà vérifié l’emplacement.")

<a id="rename-preview"></a>Un renommage qui va **au-delà du fichier que vous regardez** vous montre d’abord
ce qu’il va faire : chaque fichier concerné, son nombre de modifications, et où
il est déplacé, avec une case cochée à côté de chacun pour que vous puissiez
écarter un fichier. L’aperçu liste aussi tout fichier ou dossier que le renommage
**supprimerait** et tout fichier existant qu’il **remplacerait**, chacun marqué
comme tel. Un renommage limité au fichier courant s’applique
tout de suite, parce que le résultat est à l’écran et à une annulation près.

**Formater le document** reformate tout le fichier par le serveur quand celui-ci
annonce le formatage (annulable, palette ou menu contextuel), y compris `.json`, `.css` et
`.html` (pour le HTML, voir [Formatage](/docs/html#formatting) sur la page HTML :
`<pre>`, `<code>` et `<textarea>` sont gardés tels qu’écrits, et sans le serveur Editora
le formate lui-même). Avec une sélection, il ne formate que les lignes
sélectionnées. Il indique au serveur l’indentation propre au fichier : `indent_style` et
`indent_size` d’[EditorConfig](/docs/editorconfig) quand il y en a, sinon
ce que le fichier utilise déjà, et non la taille de tabulation globale. Un script
à deux espaces reste à deux espaces. Il transmet aussi `trim_trailing_whitespace` et
`insert_final_newline` du fichier (ou les règles d’enregistrement du projet), donc
le fichier formaté ressemble déjà à ce que l’enregistrement écrit ; le serveur XML
n’ajoute le saut de ligne final que si on le lui demande. Dans un langage dont le
serveur prend en charge le formatage de plage, **Tab** aligne aussi
l’indentation de la ligne courante sur la convention du serveur.

<a id="format-on-save"></a>**Formater à l’enregistrement avec le serveur de langage** (Paramètres → LSP, désactivé par défaut) lance
**Formater le document** après chaque enregistrement que vous faites, pour chaque
fichier dont le serveur formate : Go avec gopls, Rust,
C et C++, les scripts shell avec shfmt, TOML, YAML, XML, HTML, CSS, JSON, Lua,
Dart, C#, Terraform et les autres. Le formatage et votre enregistrement forment
une seule étape d’annulation, et le fichier est enregistré de nouveau avec le
formatage. L’enregistrement automatique
ne formate jamais, et taper pendant que le serveur répond abandonne le formatage
plutôt que d’enregistrer ce que vous avez tapé.
**LSP : Activer/désactiver le formatage à l’enregistrement pour ce langage** (`lsp.toggleFormatOnSaveForLanguage`) exclut le langage du
fichier actif, ou le réintègre ; les langages exclus forment le paramètre *Langages non formatés à
l’enregistrement* (`lspFormatOnSaveOff` dans `settings.json`), que la palette modifie aussi. Java,
JavaScript et TypeScript, et Python ont leur propre formatage à l’enregistrement,
sur leurs cartes, que ce paramètre
laisse tel quel : [Java](/docs/java#java-only-assists),
[JavaScript et TypeScript](/docs/javascript-typescript#actions-on-save) et
[Python](/docs/python#formatting-python).

## Repli et sélection

Là où un serveur tourne, **le repli du code vient de la compréhension que le
serveur a du fichier** au lieu d’une analyse des accolades et de l’indentation :
un bloc d’imports se replie en une seule région, la javadoc et les commentaires
de bloc se replient, et les expressions sur plusieurs lignes s’imbriquent
correctement. [Étendre et réduire la
sélection](/docs/editing#expand-and-shrink-selection) utilise la même source, donc
elle respecte les chaînes et les commentaires au lieu de deviner les crochets.

Les deux reviennent au comportement intégré dès que LSP est désactivé, que le
fichier est sur un [hôte distant](/docs/remote) qui n’a pas le droit d’exécuter
des commandes, ou que le serveur ne propose ni l’un ni l’autre, donc un fichier
n’est jamais moins repliable avec un serveur
que sans.
