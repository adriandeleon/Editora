---
title: Disposition, fenêtres et modes de concentration
description: "Groupes d’éditeurs et deux vues d’un fichier, disposition des fenêtres d’outils, la page d’accueil, les modes de concentration Zen et interface simple, et les éléments de la fenêtre et la barre d’outils."
source: a4af86f17b1a
---

Fait partie de [Projets, fenêtres et fichiers](/docs/workspace) : comment une fenêtre est disposée et quelle part vous en voyez.

## Groupes d’éditeurs : deux fichiers à la fois

La zone d’édition se divise en **groupes d’éditeurs** indépendants, chacun avec ses propres
onglets et sa propre sélection, si bien qu’un en-tête peut se trouver à côté de son implémentation, ou un
test à côté de ce qu’il teste.

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Diviser le groupe vers la droite | `view.splitEditorRight` | (palette) |
| Diviser le groupe vers le bas | `view.splitEditorDown` | (palette) |
| Déplacer le fichier vers le groupe suivant | `view.moveToNextGroup` | (palette) |
| Activer le groupe suivant | `view.focusNextGroup` | (palette) |
| Refusionner tous les groupes en un seul | `view.unsplitEditorGroups` | (palette) |

Les cinq peuvent recevoir une touche dans Paramètres → Raccourcis clavier, comme toute autre commande.

- Les divisions **s’imbriquent** : une paire côte à côte peut contenir une paire empilée, et vous pouvez
  construire une disposition en L. Diviser deux fois dans la **même** direction élargit la
  rangée existante au lieu d’enchaîner, ce qui vous donne trois colonnes égales plutôt
  qu’une colonne et un reste qui rétrécit.
- **Faites glisser un onglet sur un autre groupe** pour l’y déplacer, ou sur le **bord** d’un groupe
  pour diviser ce groupe et déposer le fichier de ce côté ; une surbrillance translucide
  montre où il atterrira.
- Fermer le dernier fichier d’un groupe **réduit** ce groupe, si bien que vous ne vous retrouvez jamais devant
  un volet vide.
- La disposition est **enregistrée avec la session** et restaurée au lancement suivant. Un
  fichier qui a disparu entre-temps ne laisse pas de volet vide derrière lui.

![Deux groupes d’éditeurs côte à côte : Shelf.java à gauche et ShelfTest.java à droite, chacun avec sa propre barre d’onglets, son curseur et sa barre de défilement](/screenshots/docs/editor-groups.png "Diviser le groupe d’éditeurs à droite : un test à côté de ce qu’il teste, chaque groupe avec ses propres onglets.")

### Deux vues d’un même fichier

Indépendamment des groupes d’éditeurs, vous pouvez diviser le *fichier courant* en deux vues
du même tampon, ce qui sert à lire une partie tout en en modifiant une autre. Les deux
peuvent se combiner.

Les deux vues partagent **un seul historique d’annulation** : une modification faite dans un volet peut être annulée
depuis l’autre, une seule fois, et l’annulation déplace le curseur du volet où elle a été
lancée.

| Division | Commande | Touche Emacs | Autres raccourcis clavier |
| --- | --- | --- | --- |
| Côte à côte | `view.splitVertical` | `C-x 3` | VS Code : Ctrl+\ |
| Empilé | `view.splitHorizontal` | `C-x 2` | — |
| Annuler la division | `view.unsplit` | `C-x 1` | — |

Ces commandes sont désactivées sur les onglets qui ne sont pas des tampons de texte : les pages
d’accueil et Doctor, et les visionneuses d’images, hexadécimale, PDF et de diff.

## Disposition des fenêtres d’outils

Les fenêtres d’outils vivent sur trois barres latérales (gauche, droite et bas), et vous pouvez
les réorganiser sans quitter le clavier ni passer par une préférence.

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Agrandir / restaurer la fenêtre d’outils | `view.maximizeToolWindow` | `C-x f` |
| La détacher dans sa propre fenêtre | `view.floatToolWindow` | (palette) |
| Ouvrir une deuxième fenêtre d’un côté | `view.splitToolWindow` | (palette) |
| Fermer la fenêtre d’outils qui a le focus | `view.closeFocusedToolWindow` | `C-x 0`, ou `M-g` quand la fenêtre d’outils a le focus |

Agrandir et détacher ont aussi chacun un bouton dans l’en-tête de la fenêtre d’outils, et le
menu contextuel de l’en-tête contient les trois. Chacune agit sur la fenêtre d’outils qui a le focus,
ou sur la seule ouverte ; quand deux sont ouvertes et que le focus est ailleurs, la commande
le dit au lieu de deviner.

- **Agrandir** étend une fenêtre d’outils sur toute sa division, et un second appel revient en arrière. Cela ne vaut
  que pour la session et n’est jamais enregistré : une fenêtre agrandie ne peut pas se rouvrir
  au lancement suivant en couvrant l’éditeur.
- **Réancrez-la en faisant glisser son bouton de barre latérale** sur une autre barre. Le déposer sur
  un bouton existant l’insère avant ou après ; le déposer sur un espace vide de la barre
  l’ajoute à la fin de ce côté. Une fenêtre qui était ouverte reste ouverte de son nouveau
  côté.
- **Deux fenêtres peuvent partager un côté**, par exemple Projet au-dessus de Structure. Utilisez **Ouvrir en
  division** dans le menu contextuel du bouton de barre latérale, ou `view.splitToolWindow`,
  qui ne liste que les fenêtres qui pourraient rejoindre un côté à ce moment-là. Les côtés gauche
  et droit se divisent verticalement ; le bas se divise **horizontalement**, pour que deux
  consoles côte à côte restent toutes deux lisibles. Une troisième fenêtre évince
  la compagne, pas la principale. Ouvrir une fenêtre d’outils de toute autre façon
  *remplace* celle de son côté.
- **Détacher** place une fenêtre d’outils dans sa propre fenêtre, appartenant à l’éditeur. Elle
  flotte au-dessus de l’éditeur, se réduit avec lui et se ferme avec lui. Ses dimensions sont mémorisées,
  et réutilisées seulement si elles recouvrent encore un écran : une fenêtre enregistrée sur un
  moniteur débranché depuis est recentrée plutôt qu’ouverte là où vous ne pouvez pas
  l’atteindre. Fermer une fenêtre détachée ferme la fenêtre d’outils ; la rouvrir depuis la
  barre latérale l’ancre de nouveau.

Chaque fenêtre d’outils mémorise **sa propre taille**, plutôt que de partager une valeur par
côté, et toute la disposition est enregistrée avec la session.

Le bouton de barre latérale d’une fenêtre d’outils exécute la commande de la fenêtre : un bouton dont la
fonction est désactivée, ou la fenêtre TODO pour un fichier sans correspondance, indique pourquoi dans la
barre d’état au lieu de s’ouvrir. Une fenêtre affichée se masque par son bouton, et chaque
commande Fenêtre d’outils (Journal Git et celles des outils de build comprises) masque sa fenêtre quand
elle est exécutée de nouveau. L’infobulle d’un bouton suit le titre de sa fenêtre.

**Paramètres → Fenêtres d’outils** liste les fenêtres sous **Gauche**, **Droite** et
**Bas**, dans l’ordre où leurs boutons se trouvent sur chaque barre. Chaque ligne a un
interrupteur qui affiche ou masque le bouton de barre latérale de la fenêtre, le côté où elle s’ancre,
et ▲ ▼ pour la déplacer d’une place parmi les boutons affichés de ce côté ; la liste
suit chaque modification. Le côté d’une fenêtre masquée peut aussi être choisi. Une fenêtre
dont la fonction est désactivée (Projet, Commit, Notes personnelles, Problèmes, Débogage) a sa
ligne grisée, avec la page de Paramètres qui l’active. La ligne **Disposition**
indique que la disposition est enregistrée par projet (ou par fenêtre quand aucun projet n’est
ouvert), si bien que les autres projets gardent la leur, et que **Réinitialiser aux valeurs par défaut** ne la
change pas. Son bouton **Restaurer la disposition par défaut** remet chaque fenêtre de son
côté, affichée ou masquée comme après une nouvelle installation, dans l’ordre par défaut ; il demande
d’abord, sauf si la disposition est déjà celle par défaut.

![Les Paramètres sur la page Fenêtres d’outils : une ligne Disposition avec Restaurer la disposition par défaut, puis les fenêtres listées sous Gauche et Droite, chaque ligne avec un interrupteur, un menu de côté et des flèches vers le haut et vers le bas](/screenshots/docs/settings-tool-windows.png "Paramètres → Fenêtres d’outils : affichez ou masquez le bouton de chaque fenêtre, choisissez son côté et ordonnez les barres latérales.")

## La page d’accueil

Sans session à restaurer, Editora ouvre une **page d’accueil** (un véritable onglet).
Rouvrez-la depuis **Aide → Page d’accueil** (`view.welcome`). De haut en bas, elle contient :

![L’onglet Bienvenue avec le logo d’Editora, une liste Démarrer (Nouveau fichier, Ouvrir un fichier, Ouvrir un dossier comme projet, Cloner un dépôt Git, Palette de commandes) avec les raccourcis, et les listes Projets récents et Fichiers récents](/screenshots/docs/welcome.png "La page d’accueil, avec la fenêtre d’outils Projet ouverte à côté.")

- **Démarrer** : Nouveau fichier, Ouvrir un fichier, Ouvrir un dossier (comme projet), Cloner un dépôt
  Git et la Palette de commandes, chacun avec son raccourci quand les raccourcis clavier
  lui en associent un.
- **Projets récents**, du plus récent au plus ancien. En choisir un ouvre la fenêtre de ce
  projet ou lui donne le focus. Un projet dont le dossier n’existe plus est omis.
- **Fichiers récents**. Chaque ligne affiche le nom du fichier, le projet auquel il appartient
  (ou l’hôte d’un fichier distant) et son dossier : relatif au projet, ou
  commençant par `~`. Un dossier long est raccourci par son début. Faites un clic droit sur une
  ligne pour copier son chemin ou la retirer de la liste.
- **Sites distants** : vos sites SFTP enregistrés ; en choisir un ouvre le formulaire de connexion
  prérempli.
- **Personnaliser** : les raccourcis clavier et le thème actuels ; cliquez sur l’un ou l’autre pour le changer. Avec
  les raccourcis Emacs, ce bloc explique aussi la notation (`C-` est Ctrl, `M-` est Alt).
  Au premier lancement, avant qu’il y ait quoi que ce soit de récent, ce bloc se place juste sous
  Démarrer.
- **Aide** : Documentation, Nouveautés (les notes de version de la version que vous
  utilisez) et Doctor.

Les neuf premiers projets et fichiers sont numérotés : appuyez sur **1**–**9** pour en ouvrir un.
Quand la page s’ouvre, la première entrée a le focus, donc Enter l’ouvre. Les longues
listes affichent cinq entrées et un lien « Afficher N de plus ».

Fermer le dernier onglet ne fait pas revenir la page d’accueil. La zone d’édition
affiche à la place une courte liste (Ouvrir un fichier, Ouvrir un dossier, Palette de commandes, Page
d’accueil) avec leurs raccourcis.

## Modes de concentration

- Le **mode Zen** masque les éléments de la fenêtre pour écrire sans distraction, avec un petit
  « Z » flottant pour en sortir. Basculez-le depuis la palette (`view.toggleZen`), `C-c z`,
  ou démarrez avec l’option `--zen`.
- Le **mode Expert** est un mode de concentration plus léger que Zen : il ne retire que les éléments
  de la fenêtre (la barre de menus, la barre d’outils, la barre d’onglets, le fil d’Ariane, la bande des fenêtres d’outils, les guides d’espaces) mais
  **garde toute la vue de l’éditeur**, les numéros de ligne, la barre d’état, la minicarte, les règles,
  les guides d’indentation et la mise en évidence de la ligne courante, pour que vous restiez orienté. Basculez-le
  depuis la palette (`view.toggleExpert`), `C-c C-e`, Paramètres → Interface → Modes, le
  bouton flottant « E », ou l’option `--expert`. Expert et Zen s’excluent
  mutuellement, et comme Zen, il s’applique par fenêtre et ne change jamais vos paramètres enregistrés.
  Avec la barre de menus fusionnée avec la barre de titre, seuls les menus s’en vont ; le titre
  de la fenêtre et ses boutons restent. Les commandes restent sur leurs touches et dans la palette.
- Le **mode interface simple** réduit l’éditeur à l’essentiel : il masque les groupes supplémentaires
  de la barre d’outils, la bande des fenêtres d’outils, le fil d’Ariane, la gouttière et la
  minicarte, et désactive les fonctions plus lourdes (LSP, débogage, Git, curseurs
  multiples) pour une surface calme. Basculez-le depuis Paramètres → Interface → Modes, le
  bouton de la barre d’outils à l’extrémité droite à côté de Paramètres (il ne passe jamais dans le
  menu de débordement), la palette
  (`view.toggleSimpleMode`), ou l’option `--simple` (pour la session seulement). Le désactiver
  restaure tout.

  Il **garde une barre de menus**, réduite à Fichier, Édition, Rechercher, Affichage et Aide : les
  menus des fonctions que le mode désactive (intelligence du code, exécution et
  débogage, gestion de versions, fenêtres d’outils) sont retirés. Le menu Affichage réduit
  garde la bascule du mode interface simple, pour que vous puissiez quitter le mode comme vous y
  êtes entré.

  Les menus contextuels sont réduits de la même façon :

  - **Onglet :** Enregistrer, Enregistrer sous, Chiffrer… (Verrouiller le fichier sur un fichier chiffré), Imprimer,
    Exporter en PDF, Fermer, Fermer les autres onglets, Fermer tous les onglets, Afficher sur la carte (quand les projets
    sont activés), Afficher dans le gestionnaire de fichiers, Copier le chemin et Renommer. Désépingler reste sur un onglet
    qui était épinglé auparavant.
  - **Éditeur :** Commenter / Décommenter, les suggestions d’orthographe, Couper, Copier,
    Coller, Annuler, Rétablir, Tout sélectionner, Imprimer et Exporter en PDF.
  - **Arborescence du projet :** Nouveau (un fichier ou un dossier), Renommer, Annuler le déplacement, Supprimer,
    Afficher sur la carte et Afficher dans le gestionnaire de fichiers.
  - **Aperçu** (Markdown, Typst, Markwhen, diagrammes) : les actions de copie, Aller à la
    ligne source, Agrandir, Exporter en PDF et Imprimer. Copier en HTML et les autres formats
    d’export sont masqués.

  Git, l’historique local, les actions de comparaison, Ouvrir un terminal, Épingler, les signets et
  les notes, les Outils externes et les éléments des extensions, et les sous-menus Exécuter, Débogage, serveur de langage,
  build, IA, Markdown et Typst sont omis. Désactiver le mode simple fait revenir chaque entrée.

## Éléments de la fenêtre

Chaque rangée d’éléments de la fenêtre peut être masquée séparément sous **Paramètres → Interface →
Éléments de la fenêtre** : la barre de menus, la barre d’outils, la barre d’état, la barre d’onglets, le fil d’Ariane et
la bande des fenêtres d’outils. (Masquer la bande des fenêtres d’outils masque le bouton de chaque fenêtre d’outils,
quoi qu’indique la page Fenêtres d’outils ; les fenêtres s’ouvrent toujours avec leurs
raccourcis clavier et depuis la palette.)

**Fusionner la barre de menus avec la barre de titre** va plus loin : la fenêtre est dessinée
sans barre de titre système, et les menus, le titre de la fenêtre et les boutons
système partagent cette seule rangée, ce qui rend à l’éditeur une barre entière d’espace
vertical. Réduire, agrandir, fermer, faire glisser pour déplacer, double-cliquer pour agrandir,
redimensionner par les bords et l’ancrage restent tous ceux de la plateforme ; seule la position des
menus change. La fenêtre se fait glisser depuis le
titre au milieu de la barre ainsi que depuis ses parties vides.

C’est **activé par défaut** et **s’applique au redémarrage**, car le style d’une fenêtre
est fixé une fois qu’elle a été affichée. Désactivez-le pour avoir la barre de titre système avec la
barre de menus en dessous. **Linux et Windows uniquement :** sous
macOS, les menus sont dans la barre de menus du système, donc la case est désactivée, avec une
note qui explique pourquoi. Aussi dans la palette sous `view.toggleExtendedWindow`.

Le **fil d’Ariane** se trouve directement sous la zone d’édition, aussi large que l’éditeur.
Il écrit votre dossier personnel comme un seul élément `~`, qui y mène toujours.
Dans un fichier Markdown, il continue avec le chemin des titres au
curseur.

Dans la **barre d’état**, l’indentation, les fins de ligne et l’encodage forment un seul segment
(`Tab 4 · LF · UTF-8`). Chaque partie est une cible de clic distincte, avec sa propre infobulle
et sa commande, et le segment n’apparaît que lorsqu’un fichier est ouvert. Dans un
fichier Python qui mélange tabulations et espaces d’une façon que Python rejette, la partie indentation
affiche `Tab 4 · mixed indent` dans la couleur d’avertissement (voir
[Édition](/docs/editing#python)). L’encodage
est affiché dans la couleur d’avertissement quand Editora a dû le deviner ; voir
[Encodages de fichiers](/docs/workspace#file-encodings). Un fichier dont les
lignes ne se terminent pas toutes de la même façon affiche **Mixtes** avec sa fin de ligne dominante, par
exemple `Mixed (LF)` ; voir
[Fichiers aux fins de ligne mixtes](/docs/editorconfig#files-with-mixed-line-endings).

### La barre d’outils

**Paramètres → Barre d’outils** ajoute, retire et réordonne les icônes ; faites un clic droit sur la
barre d’outils et choisissez *Personnaliser la barre d’outils…* pour les faire glisser directement sur la barre (faites-en
glisser une hors de la barre pour la retirer). *Restaurer la disposition par défaut* la remet en état.

La barre se compose de deux conteneurs sur une seule rangée. Le **groupe d’icônes** est ce que vous
personnalisez, et c’est lui qui se replie dans le chevron de débordement quand la fenêtre
devient étroite. La **fin** est fixée à l’extrémité droite et ne déborde jamais, si bien qu’une
fenêtre étroite ne peut pas cacher la commande qui lance une exécution. Elle contient le
sélecteur de configuration d’exécution avec ses boutons Exécuter, Déboguer et Arrêter, le
sélecteur de projet, Ouvrir un dossier, les badges de build et Paramètres. Le sélecteur et ses boutons Exécuter,
Déboguer et Arrêter ne sont pas des éléments déplaçables dans Paramètres → Barre d’outils.

Un bouton dont la commande ne peut pas agir (Enregistrer sous sans fichier au premier plan, Commit hors
d’un dépôt) est grisé, comme sa ligne de menu. Chaque bouton porte le nom de sa
commande, avec sa touche dans l’infobulle, et Tab passe au-delà des boutons de la barre.

**Fichiers récents se trouve dans le groupe d’icônes**, entre Enregistrer sous et Annuler, et peut être
déplacé ailleurs ou retiré comme toute autre icône.

Sa liste déroulante est aussi large que le nom de fichier le plus long, jusqu’à une limite, avec l’étiquette
de projet de chaque fichier alignée dans une colonne. Survolez une ligne pour voir le chemin complet du
fichier. L’icône de corbeille d’une ligne demande confirmation avant de retirer ce fichier de la liste, et la
question affiche le chemin complet, si bien que deux fichiers du même nom sont faciles à
distinguer.

Couper, copier et coller ne font pas partie de la disposition par défaut. Ce sont des éléments du catalogue
que vous pouvez faire glisser sur la barre.
