---
title: "Carte du projet : lire le code"
description: "La structure d’un fichier sur la carte, lire le code dans les cartes, suivre les définitions, les appelants et les tests, les hiérarchies, les problèmes et le débogueur."
source: 0c5e8092f569
---

Fait partie de la [Carte du projet](/docs/project-map) : ce que la carte affiche à l’intérieur d’un fichier, et les cartes qui lisent et suivent son code.

## Structure d’un fichier

Un fichier dont la fenêtre d’outils **Structure** sait établir le plan (Java, Python,
JavaScript et TypeScript, Go, Kotlin, titres Markdown, Typst, requêtes
`.http`, Clojure, YAML, Dockerfiles, Makefiles, poms Maven et d’autres) a une
**icône Structure**, trois lignes en escalier, juste avant son œil. Cliquez dessus pour ouvrir une
**colonne de structure** à côté du fichier : ses déclarations, dans l’ordre où elles sont
écrites, telles que les liste la fenêtre d’outils Structure.

- Une déclaration qui en contient d’autres, comme les membres d’une classe ou les
  sous-sections d’un titre, a son propre chevron et ouvre une colonne de plus, comme un dossier.
- Un fichier qui n’a qu’une seule classe de premier niveau ouvre tout de suite les membres de cette classe.
- Cliquez de nouveau sur l’icône, ou sur le **×** de la colonne, pour la fermer.

**Cliquez sur une déclaration** pour ouvrir une carte d’aperçu de **ses seules lignes** : son bloc,
avec le commentaire de documentation et les annotations écrits au-dessus. Ses numéros de ligne sont ceux
du fichier, dans l’ambre qu’utilise l’éditeur pour un fichier restreint, et le titre de la
carte nomme la déclaration avec les types de ses paramètres, par exemple
*App.java › add(int, int)*, pour distinguer facilement les surcharges. Dans la carte :

- **Ouvrir** ouvre le fichier restreint au bloc de la déclaration.
- **Ouvrir restreint**, dans le menu contextuel de la carte, fait la même chose, comme le fait
  la bascule
  [Restreindre au bloc](/docs/editing#the-emacs-editing-model) de la fenêtre d’outils Structure.

Le menu contextuel propre à une ligne de déclaration propose **Aperçu**, **Ouvrir à la
déclaration** et **Ouvrir restreint** ; puis les questions de la carte à son sujet (Afficher
les références, les appelants, les appelés, les implémentations, les supertypes ou les sous-types en cartes,
Aller à la définition du type, Aller à la super-méthode, **Afficher la hiérarchie d’appels**, **Afficher la hiérarchie
des types** et **Graphe des symboles**, voir [Suivre le code](#following-the-code)) ;
**Dans l’éditeur** ▸ ; et **Test / sujet associé**, **Historique de la déclaration** et
**Afficher l’historique Git du fichier**.

**Nombre d’utilisations.** Une ligne de méthode, de classe ou de champ, dans les colonnes Structure de la carte
et dans celles d’une carte, indique combien de fois elle est utilisée (*12 utilisations*, *aucune utilisation*), comme
le fait la lentille de code de l’éditeur. Les nombres viennent d’un serveur de langage qui tourne déjà
pour le fichier (la carte n’en démarre jamais), et ils se mettent à jour un instant après que vous
arrêtez de taper. Sans serveur, une ligne n’affiche aucun nombre.

**Marques de redéfinition.** Une fois le nombre d’une ligne connu, le même serveur est interrogé
pour savoir si la méthode ou le type redéfinit ou étend quelque chose (**↑**) et s’il
est redéfini, implémenté ou étendu ailleurs (**↓**), comme les marque la gouttière
d’IntelliJ ; les flèches se placent avant le nombre, et l’infobulle de la ligne précise
lequel. Aller à la super-méthode et Afficher les implémentations en cartes dans le menu de la ligne
y mènent. Seuls les méthodes, les fonctions et les types sont interrogés, les 40 premiers d’un
fichier.

Les boutons **‹ ›** d’une carte de déclaration, ou `Alt+Page Up` / `Alt+Page Down`, affichent
la déclaration précédente ou suivante du même fichier dans la même carte. **Afficher dans la
structure**, dans le sous-menu **Carte** ▸ du menu de la carte, sélectionne la déclaration dans
la colonne Structure du fichier, en ouvrant la colonne si elle est fermée.

Plusieurs déclarations d’un même fichier peuvent être ouvertes côte à côte, dans la
limite de huit cartes. Les colonnes et les cartes suivent vos modifications :

- Une carte suit sa déclaration quand des lignes se déplacent au-dessus d’elle ou que sa signature
  change. Une carte dont la déclaration a été supprimée garde ses dernières lignes et le
  signale.
- Un fichier ouvert dans un onglet est lu depuis son texte non enregistré, avec les
  symboles du serveur de langage quand la fenêtre d’outils Structure les a.
- Quand un serveur de langage tourne déjà pour le langage d’un fichier, les
  colonnes Structure utilisent son plan même pour les fichiers que vous n’avez pas ouverts. La carte
  ne démarre jamais de serveur pour cela, et utilise son propre plan quand aucun ne
  tourne.
- Un fichier fermé est relu quand il change sur le disque.

Les colonnes Structure sont incluses quand la carte est imprimée, et elles ne sont pas
mémorisées au redémarrage d’Editora.

Les plans suivent les conventions propres au langage, ici et dans la fenêtre d’outils
Structure :

- Les fichiers **Go** sont listés comme gopls les liste : les méthodes par récepteur
  (`(*Kubelet).Run`) sous leur type, les champs de struct, les méthodes d’interface et
  les constantes, une constante typée sous son type. Les listes de paramètres s’affichent sous la forme `(…)`.
- Les champs **Java** sont listés, et une classe Java ou Kotlin dont l’en-tête se poursuit sur
  une ligne `extends` ou `implements` contient toujours ses membres. Les annotations Kotlin
  ne sont pas listées comme des types.
- Les **scripts Gradle Kotlin** (`*.gradle.kts`) listent leurs blocs `plugins`,
  `dependencies` et de tâches.
- La carte d’une clé **YAML** affiche tout son bloc ou toute sa liste. Les **Dockerfiles** sont
  découpés par étape de build, et une cible de **Makefile** définie dans plusieurs branches
  est étiquetée par sa ligne et inclut sa recette. Les membres d’une ligne, les règles CSS et
  une requête `.http` avec ses en-têtes et son corps sont listés aussi.

Une colonne de structure lit les fichiers jusqu’à **4 Mo**, si bien que même un très gros fichier source
liste toutes ses déclarations, et une carte de déclaration affiche ses propres lignes même
au-delà de la limite d’affichage de la carte du fichier entier. Un fichier plus gros indique que seul son début
a été analysé.

### La colonne Structure d’une carte

**Une carte d’aperçu a aussi une colonne Structure.** Quand le plan du fichier de la carte peut être
établi, sa barre de titre a un bouton **Structure**, avant **Notes**. Il colle
les déclarations du fichier à côté de la carte sous forme de liste indentée, colorée comme
l’éditeur les colore.

La colonne appartient à la carte : elle fonctionne même quand la ligne du fichier est filtrée
ou hors de la carte après défilement, elle se déplace, zoome et se ferme avec la carte, et ne
compte pas dans les huit cartes. Elle se place toujours à droite de la carte, pour que les
déclarations prolongent la lecture du code ; ouverte sur une carte près du bord droit, la
carte se décale d’abord vers la gauche pour lui faire de la place. Elle n’est qu’aussi large que l’exigent les lignes
visibles, de 200 à 360 pixels, si bien qu’un nom long dans une ligne fermée ne
l’élargit pas ; ouvrir ou fermer une ligne la réajuste.

- **Cliquez sur une déclaration**, ou appuyez sur `Enter` dessus, pour l’ouvrir dans une carte à
  elle, à droite de la colonne, au niveau de sa ligne et reliée à celle-ci. Quand il n’y a
  pas de place à cet endroit, la carte du fichier se décale vers la gauche pour en faire.
- **Shift-clic** ou `Shift+Enter` fait plutôt défiler la carte du fichier jusqu’à la déclaration
  et surligne ses lignes.
- Une carte de déclaration suit la colonne Structure depuis laquelle vous l’avez ouverte en dernier. Si
  la colonne Structure du fichier sur la carte du projet est ouverte aussi, cliquer sur la même
  déclaration à cet endroit déplace sa carte à côté de cette colonne, avec son connecteur partant de cette
  ligne ; cliquer dessus dans la colonne de la carte la ramène. Une carte épinglée reste
  là où elle est, et seul son connecteur bouge.
- Au clavier, la touche de la fenêtre d’outils Structure (`Alt+7` dans les raccourcis Emacs et
  IntelliJ, `⌘7` dans IntelliJ sur macOS) ou **Carte** ▸ **Afficher la structure de cet
  aperçu** dans le menu de la carte ouvre la colonne et y place le
  clavier ; la même touche revient à la carte. Les flèches et `C-n`,
  `C-p`, `C-f` et `C-b` se déplacent dans la colonne, son menu contextuel est celui
  d’une ligne de déclaration, et `Escape` ou son **×** la retire.

## Lire le code dans une carte

Une carte de code se lit comme l’éditeur. Elle affiche la coloration sémantique et les
indications en ligne du serveur de langage, et épingle les en-têtes de la classe ou de la méthode dans laquelle vous
avez fait défiler le texte, comme le fait le [défilement épinglé](/docs/code-navigation#sticky-scroll) ;
chacun suit son paramètre dans l’éditeur.

- **La gouttière.** À côté de chaque numéro de ligne, une carte affiche le point d’arrêt, le
  signet et la barre de modification Git de la ligne, et un **▶** sur un test JUnit ou une méthode Java
  `main` qui l’exécute, comme le fait la gouttière de l’éditeur. Chaque colonne n’apparaît que
  lorsque le fichier a quelque chose à y montrer, et une carte de déclaration marque les
  lignes propres au fichier.
- **Points d’arrêt.** Cliquez dans la colonne des points d’arrêt pour poser ou retirer un
  point d’arrêt, que le fichier soit ouvert dans un onglet ou non ; une session de débogage en cours
  en est informée aussitôt. *Carte du projet : Basculer le point d’arrêt dans la carte*
  (`projectMap.cardToggleBreakpoint`) et *Exécuter depuis la marge de la carte*
  (`projectMap.cardRun`) font la même chose à la ligne du curseur.
- **Problèmes.** Pendant qu’un serveur de langage tourne pour le fichier, une carte souligne
  ses erreurs et ses avertissements comme le fait l’éditeur, et sa ligne d’état les compte ;
  une carte de déclaration n’affiche que ceux de sa déclaration. Laissez la souris sur le texte
  pour voir les problèmes à cet endroit et, sur un nom, sa documentation.
- **Se déplacer.** Les touches de votre jeu de raccourcis déplacent le curseur de la carte, jamais celui de
  l’éditeur. Aller à la ligne (`nav.goToLine`) ouvre une petite barre sous le titre de la
  carte, numérotée comme le fichier numérote ses lignes, si bien qu’une carte de déclaration garde
  les numéros de ligne de son fichier ; le crochet correspondant et Début / Fin de la définition
  fonctionnent aussi.
- **Repli.** Une carte se replie comme l’éditeur, pour faire tenir une plus grande partie d’un fichier : la
  gouttière a les chevrons de l’éditeur (▾ ouvert, ▸ replié ; cliquez sur l’un d’eux pour basculer son
  bloc), et les touches Basculer le repli, Replier, Déplier, Tout replier et Tout déplier de votre
  jeu de raccourcis agissent sur la carte (`view.toggleFold`, `view.fold`, `view.unfold`,
  `view.foldAll`, `view.unfoldAll`). **Replier les corps** (le menu de la carte, ou Tout
  replier) replie les corps — les méthodes d’une classe, les fonctions d’un script — et garde
  ouverte la déclaration qui les entoure, si bien qu’il reste la forme du code ;
  **Tout déplier** les rouvre. Un arrêt du débogueur dans un corps replié ouvre
  ce repli.
- **Sauter.** Dans une carte de fichier, `Alt+Page Up` / `Alt+Page Down` déplacent le curseur
  vers la déclaration qui le précède ou le suit. Problème suivant et Problème précédent
  (`lsp.nextProblem`, `lsp.previousProblem`) parcourent les problèmes de la carte.
  Quand le curseur s’arrête sur un nom, ses autres utilisations dans la carte sont surlignées.
- **Copier.** Les touches Copier et Tout sélectionner de votre jeu de raccourcis (`M-w` et `C-x h` dans
  Emacs, Ctrl+C et Ctrl+A (⌘C, ⌘A) dans les autres) fonctionnent dans une carte. **Copier** dans le menu de la carte copie la
  sélection, ou tout le texte (**Tout copier**) quand rien n’est sélectionné.

**Le menu contextuel de la carte** propose, dans l’ordre :

- Copier, Tout sélectionner, **Rechercher dans la carte…** et **Aller à la ligne…**, puis **Replier
  les corps** et **Tout déplier** quand le texte de la carte se replie (une carte de déclaration
  met **Ouvrir restreint** en premier) ;
- les questions sur le code : **Aller à la définition** et **Afficher les références en cartes**, un
  sous-menu **Naviguer** ▸ (Aller à la déclaration, Aller à la définition du type, Afficher les
  implémentations en cartes, Aller à la super-méthode), un sous-menu **Hiérarchie** ▸
  (Afficher les appelants, les appelés, les supertypes et les sous-types en cartes, Afficher la hiérarchie
  d’appels, Afficher la hiérarchie des types et Graphe des symboles), **Documentation rapide** et
  **Dans l’éditeur** ▸ ;
- **Test / sujet associé**, **Dépendances**, un sous-menu **Git** ▸
  (Historique de la déclaration, Afficher l’historique Git du fichier, Annoter, Copier le permalien), Ajouter un
  signet et Ajouter une note ;
- un sous-menu **Carte** ▸ (la colonne Structure de la carte, Déclaration précédente et Déclaration
  suivante, Afficher dans la structure, Épingler la carte, Déplacer vers un espace libre).

Une ligne à laquelle le langage du fichier ne peut pas répondre, comme Afficher les appelants dans un `pom.xml`,
est grisée, et son infobulle dit pourquoi.

## Suivre le code

La navigation dans le code de l’éditeur fonctionne dans les cartes de la carte du projet et répond par des cartes
à côté, sans quitter la carte : Aller à la définition (et Aperçu de la définition),
Aller à la déclaration, Aller à la définition du type, Aller à l’implémentation, Aller à la
super-méthode, Rechercher les utilisations, Hiérarchie des appels et Hiérarchie des types.

- **Demandez** en tapant les touches de votre jeu de raccourcis dans une carte (`lsp.gotoDefinition`,
  `lsp.findReferences` et les autres), depuis le menu d’une carte ou d’une ligne de
  déclaration, ou par `Ctrl`+clic (`⌘`+clic sur macOS) sur un nom. Avec une ligne de déclaration
  sélectionnée, les mêmes touches interrogent sur cette déclaration.
- **Les réponses** sont des cartes, chacune reliée à la carte d’où elle vient par un
  lien étiqueté (*définition*, *implémente*, *étend*, *appelle*…). Le clavier suit une
  définition jusqu’à sa carte, et [Précédent et Suivant](/docs/project-map#finding-your-way) passent
  d’une carte suivie à l’autre.
- **Documentation rapide** (`lsp.hover`) affiche le survol du serveur de langage par-dessus
  une carte. **Garder en carte**, sous la documentation, la garde sur la carte du projet sous forme de carte
  Documentation à côté du code, pour qu’elle reste en vue pendant que vous continuez à lire ;
  **Garder la documentation en carte** dans le menu de la carte
  (`projectMap.keepDocumentation`) fait la même chose en une étape. Une seule
  carte Documentation est ouverte à la fois : garder la documentation d’un autre nom
  la remplit. Escape ou son × la ferme.
- **Qui répond.** Un serveur de langage qui tourne déjà pour le langage
  répond, même pour des fichiers sans onglet d’éditeur, et l’éditeur reste où il
  est. Sans serveur, Aller à la définition trouve les déclarations de ce nom.
- **Une seule carte pour une suite d’étapes.** Comme l’[onglet d’aperçu](/docs/code-navigation#preview-tabs)
  d’un éditeur, une carte ouverte par Aller à la
  définition, à la déclaration, à la définition du type ou à la super-méthode est un aperçu, avec
  son titre en italique. L’Aller à suivant depuis elle s’ouvre là où elle était et
  la remplace, si bien qu’une suite d’étapes garde une seule carte en vue. Épinglez, faites glisser ou redimensionnez
  un aperçu pour le garder.
- **Dans les bibliothèques.** Dans un projet Java, une définition, un appelant ou un supertype dans
  le JDK ou une dépendance ouvre la source de cette classe en carte, comme le font les onglets
  de bibliothèque de l’éditeur. Elle est colorée, découpée en plan et consultable comme n’importe quelle autre
  carte, et indique qu’il s’agit d’une source de bibliothèque ; son **Ouvrir** ouvre l’onglet de bibliothèque
  de cette classe dans l’éditeur.
- **Dans l’éditeur** ▸, dans le menu d’une carte et d’une ligne de déclaration, exécute plutôt Aller à la
  définition, Rechercher les utilisations, Aller à l’implémentation, Hiérarchie des types et Hiérarchie des
  appels dans l’éditeur, à cet endroit, en faisant passer la fenêtre de l’éditeur
  au premier plan.
- **Aller au fichier et Aller au symbole.** Tapés dans la fenêtre de la carte, le chercheur de fichiers
  (`file.find` ou `nav.gotoFile` ; `Ctrl+P` dans VS Code, `Ctrl+Shift+N` dans IntelliJ, `C-x C-f` dans
  Emacs) et Aller au symbole dans l’espace de travail (`lsp.gotoSymbol`) s’ouvrent par-dessus la carte, et
  ce que vous choisissez s’y ouvre en carte, son nom sélectionné. Le chercheur démarre dans
  le dossier de la carte où vous êtes, Aller au symbole interroge le serveur de langage
  de cette carte, et Précédent revient à la carte d’où vous veniez. Sans serveur
  de langage, Aller au symbole lance plutôt une recherche `@name` dans la carte.

### Appelants, références et appelés en cartes

Pour voir où une déclaration est utilisée, faites un clic droit dessus, ou sur un nom dans une carte, et
choisissez **Afficher les appelants en cartes**, **Afficher les références en cartes**, **Afficher les
implémentations en cartes** ou **Afficher les sous-types en cartes**. **Afficher les appelés en
cartes** (`projectMap.showCallees`, que vous pouvez associer à une touche) ouvre une carte pour
chaque déclaration qu’appelle la fonction, d’après la hiérarchie d’appels du serveur de langage,
avec le nombre d’appels sur son lien.

- Les endroits trouvés s’ouvrent en cartes autour d’elle, chacun relié à elle par un lien qui
  dit comment : *appelle*, *référence* ou *par nom*. Chacun s’ouvre à l’appel ou à l’utilisation,
  avec le nom sélectionné.
- Jusqu’à six s’ouvrent (deux de moins que ⋯ → **Cartes ouvertes au plus**), le code le plus proche de la déclaration d’abord et les tests en dernier, et une
  puce **+N de plus** sur la carte contient le reste. Quand les cartes épinglées ne laissent pas de place,
  les endroits restants vont aussi sous la puce, et la ligne d’état le signale.
- Fermer la carte depuis laquelle vous avez demandé ferme les cartes qu’elle a ouvertes, sauf les cartes
  épinglées, et la faire passer à une autre déclaration met fin à sa question.
- Sans serveur en cours, ou quand il échoue ou ne répond pas à temps, Editora
  cherche plutôt le nom dans les fichiers du projet : ces liens sont en pointillés et
  indiquent *par nom*, et la ligne d’état dit pourquoi.

La puce **+N de plus** ouvre une liste à côté de la carte avec **tous les endroits**,
regroupés par fichier, chacun avec le texte de sa ligne ; les endroits qui ont une carte sont
marqués. Tapez pour filtrer par fichier ou par texte, et décochez **Tests** pour exclure les fichiers
et dossiers de test. `Enter` ou un double-clic ouvre un endroit en carte à cette
ligne précise. *Carte du projet : Afficher tous les endroits* (`projectMap.allPlaces`) ouvre la
liste au clavier.

### Tests, historique et dossiers

- **Test / sujet associé**, dans le menu d’une ligne de fichier et d’une carte, trouve le
  test du fichier, ou la classe que teste un test, et l’affiche sur la carte ; quand il y en a
  plusieurs, vous en choisissez un.
- **Afficher l’historique Git du fichier** dans le sous-menu **Git** ▸ d’une carte affiche le journal du fichier. Le
  menu d’un dossier propose Git ▸ **Afficher l’historique Git**, le
  [journal Git](/docs/git#git-log) de ce dossier.
- **Rechercher dans le dossier…**, dans le menu d’un dossier, cherche dans le texte du dossier sur la
  carte (voir [Rechercher dans la carte](/docs/project-map#searching-the-map)) ; dans l’arborescence du projet, il
  ouvre [Rechercher dans les fichiers](/docs/navigation#find-in-files) sur ce dossier.

## Hiérarchies et graphe des symboles

**Afficher la hiérarchie d’appels** et **Afficher la hiérarchie des types**, dans le menu d’une carte ou
d’une ligne de déclaration, ou Hiérarchie des appels et Hiérarchie des types tapés à cet endroit
(`lsp.callHierarchy`, `lsp.typeHierarchy`), ouvrent un **arbre** à côté de la carte. Il
commence par les appelants (ou, pour un type, ses sous-types) ; ouvrez une ligne pour voir ses
propres appelants, un niveau à la fois, aussi profond que vous voulez.

- Il fonctionne avec un serveur de langage et, pour les appelants, sans serveur, en cherchant les
  noms.
- Une fonction qui s’appelle elle-même par l’intermédiaire d’autres est marquée *(récursif)* au lieu
  de se répéter à l’infini.
- Le bouton **⇄** (`projectMap.hierarchyFlip`) retourne l’arbre :
  appelants ⇄ appelés, sous-types ⇄ supertypes.
- `Enter` ou un double-clic ouvre la déclaration de cette ligne en carte, et Précédent
  revient là où vous étiez ; `Escape` ferme l’arbre.

**Graphe des symboles** (`projectMap.showSymbolGraph`), dans le menu d’une carte ou d’une ligne
de déclaration, ouvre une carte avec la méthode ou la classe au milieu : ce qui l’appelle
à gauche, ce qu’elle appelle à droite, les types qu’elle étend ou implémente
au-dessus, et ceux qui l’étendent ou l’implémentent en dessous. `Enter` sur l’un d’eux
déplace le graphe à cet endroit (**Afficher son graphe**), pour que vous puissiez parcourir le code ;
`Backspace` revient en arrière. Appuyez sur le milieu, ou choisissez **Ouvrir en carte**, pour ouvrir sa
carte. Une seule carte Graphe des symboles est ouverte à la fois.

## Problèmes sur la carte

Les fichiers qui contiennent des erreurs ou des avertissements, et les dossiers qui les contiennent, sont marqués sur la
carte d’un point rouge ou ambre et de noms colorés, comme les liste la fenêtre Problèmes ;
leur infobulle dit combien. La puce **Problèmes** de la rangée de filtres
(`projectMap.filterProblems`) les met en avant. Problème suivant et Problème précédent
(`lsp.nextProblem`, `lsp.previousProblem`) tapés sur la carte parcourent les problèmes de
tout le projet, en ouvrant la carte de chacun ; tapés dans une carte, ils parcourent
d’abord les problèmes de cette carte.

## Expliquer avec l’IA

Avec un [fournisseur d’IA](/docs/ai) configuré, **Expliquer avec l’IA** dans le menu d’une carte de
code (`projectMap.explainWithAi`) envoie le code qu’affiche la carte — un fichier entier,
ou les lignes d’une déclaration — et l’explication s’affiche au fil de l’eau dans la
carte Documentation à côté, intitulée *Explication*, avec le fournisseur et le modèle
à la fin. **Expliquer le dossier avec l’IA** dans le menu d’une ligne de dossier
(`projectMap.explainFolderWithAi`) envoie la liste du dossier et les
16 premiers Ko de son README texte (un `README.pdf` ou une image est exclu) et explique
à quoi sert le dossier. Les secrets contenus dans ce qui est envoyé sont d’abord masqués, comme le font les
[Actions IA](/docs/ai#what-leaves-your-machine). Sans fournisseur, les deux lignes sont grisées
et disent pourquoi. Un fichier chiffré n’est jamais envoyé.

## Couverture de tests sur la carte

Pendant que la [couverture de code](/docs/test-runner#code-coverage) est activée et qu’un rapport est
trouvé, chaque fichier et dossier de la carte dont parle le rapport porte une fine
bande le long de son bord supérieur : verte pour la part de ses lignes que les tests ont exécutées, rouge
pour le reste. Un dossier additionne les fichiers qu’il contient. L’infobulle donne le
pourcentage et le nombre de lignes, comme le fait la barre d’état pour le fichier actif. La
gouttière d’une carte a la bande de couverture de l’éditeur à côté de ses numéros de ligne, estompée
comme l’éditeur l’estompe quand le fichier a changé après le rapport. Sur la ligne
sélectionnée, la partie « exécutée » de la bande et le point TODO sont dessinés dans la couleur du texte de la ligne,
pour rester visibles sur la couleur d’accent. La carte
trouve les fichiers du rapport dans le projet lui-même (un rapport JaCoCo les nomme par
paquet), en excluant ce qu’exclut le `.gitignore`, et suit un nouveau rapport.

## TODO sur la carte

Les fichiers qui ont des commentaires TODO, et les dossiers qui les contiennent, ont un petit point
de couleur d’accent dans le coin supérieur de leur icône ; leur infobulle dit combien. Ce sont les
résultats de la [fenêtre TODO](/docs/todo) : la carte analyse tout le projet quand elle est
affichée, et un instant après qu’un fichier qu’elle contient a été enregistré, créé ou supprimé, elle relit
seulement les fichiers des dossiers qui ont changé. La fenêtre TODO, quand elle est ouverte,
affiche la même réponse, et son bouton Actualiser analyse de nouveau tout le projet. La puce **TODO** de la
rangée de filtres (`projectMap.filterTodos`) les met en avant. TODO suivant et TODO
précédent (`todo.next`, `todo.previous`) tapés sur la carte parcourent les TODO de tout le
projet, en ouvrant la carte de chacun, et la ligne d’état affiche la ligne
du TODO. Quand la coloration des TODO est désactivée, la carte n’en marque aucun.

## Beans Spring sur la carte

Dans un projet [Spring Boot](/docs/spring-boot), les fichiers qui déclarent des beans Spring
ont un petit point vert dans le coin inférieur gauche de leur icône. L’infobulle d’un fichier nomme
ses beans par stéréotype, comme `@Controller OrderController (GET /orders)`.
L’infobulle d’un dossier dit combien de beans il contient. La puce **Spring** de la
rangée de filtres (`projectMap.filterSpring`) les met en avant. Elle n’apparaît qu’une fois que le
projet a des beans.

Avec **Afficher les dépendances de la sélection** activé, les fichiers auxquels un bean est relié
comptent comme utilisés, et les fichiers dont les beans l’injectent comptent comme utilisateurs. Spring relie
par type, si bien que l’implémentation d’une interface injectée et une classe du même
paquet comptent aussi, sans import.

Les beans viennent de l’index du serveur Spring Boot. La carte les demande quand
elle est affichée, un instant après qu’un fichier qu’elle contient a été enregistré, créé ou supprimé, et
chaque fois que le serveur indique que son index du projet a changé : une fois qu’il a lu
le projet, et après chaque fichier Java que vous enregistrez. Elle ne s’adresse qu’à un serveur qui tourne déjà
pour le projet, si bien que tant qu’aucun fichier Java du projet n’est ouvert, rien
n’est marqué ; les beans apparaissent une fois qu’un fichier est ouvert et que le serveur a lu le
projet.

## Suivre le débogueur

Quand une session de débogage se met en pause pendant que la fenêtre de la carte est ouverte, la carte ouvre la carte
de la méthode où elle s’est arrêtée, marque la ligne avec la ligne d’exécution ambre et la flèche
de l’éditeur (en rouge sur une exception), et affiche la **Pile d’appels** à côté.

- Cliquez sur un cadre à cet endroit, ou appuyez sur `Enter`, pour l’afficher dans le débogueur ; la carte
  suit.
- Avec **Afficher les appelants en cartes** désactivé, chaque pas remplace la carte de l’arrêt là où elle
  se trouvait, sauf si vous l’avez épinglée, déplacée ou redimensionnée.
- La carte du projet se déplace jusqu’à la carte mais laisse le clavier où il est.
- Les méthodes qui l’ont appelée ont aussi des cartes, jusqu’à quatre cadres de votre projet :
  chacune s’ouvre à côté de la carte de la méthode qu’elle a appelée, son appel marqué en gris,
  avec une flèche vers cette carte (en pointillés quand du code de bibliothèque se trouve entre les deux).
- La carte de chaque cadre affiche les valeurs de ses variables locales au bout de ses
  lignes, comme le fait l’éditeur pendant une pause.
- Une carte qu’un pas laisse derrière lui reste comme *arrêt précédent* : estompée, avec un
  cadre en pointillés, sa ligne en gris et ses valeurs telles qu’elles étaient alors. Les trois
  plus récentes restent ; une plus ancienne se ferme sauf si vous l’avez épinglée, déplacée ou redimensionnée.
- Une reprise retire les marques et les valeurs en direct ; les arrêts précédents restent. Quand la
  session se termine (Arrêter, ou le programme se termine), ses arrêts précédents et les cartes des appelants
  disparaissent aussi.
- Désactivez les cartes des appelants avec ⋯ → **Afficher les appelants en cartes**
  (`projectMap.toggleCallerCards`).
- Désactivez tout avec ⋯ → **Suivre le débogueur**
  (`projectMap.toggleFollowDebugger`). Les deux choix sont mémorisés par
  espace de travail.

Les points d’arrêt posés depuis la gouttière d’une carte sont décrits sous
[Lire le code dans une carte](#reading-code-in-a-card).
