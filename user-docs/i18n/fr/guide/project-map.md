---
title: Carte du projet
description: "Parcourez un projet sous forme de colonnes sur un canevas, prévisualisez des fichiers dans des cartes, cherchez dans la carte et repérez-vous grâce à la vue d’ensemble."
source: 6da82e76ffcf
---

La carte du projet affiche le projet sur un canevas spatial, dans une **fenêtre
à part** : une colonne par dossier, la structure d’un fichier au-delà, et des cartes de
code en lecture seule qui répondent aux questions de code de l’éditeur à côté de la carte. La
[fenêtre d’outils Projet](/docs/workspace#projects) continue d’afficher l’arborescence.

## Démarrage rapide

1. Appuyez sur `Alt+Shift+1` (`⇧⌘1` sur macOS, `C-c o m` dans Emacs) pour ouvrir la fenêtre de la carte.
2. Cliquez sur un dossier pour ouvrir sa colonne ; cliquez sur un fichier pour l’ouvrir dans l’éditeur.
3. Cliquez sur l’**œil** d’un fichier, ou appuyez sur `Shift+Enter`, pour obtenir une carte d’aperçu en lecture seule.
4. Tapez dans **Rechercher dans la carte…** (`Ctrl+F`, `C-s` dans Emacs) pour trouver n’importe quel fichier, `@declaration` ou `%text`.
5. `Alt+Left` / `Alt+Right` reculent et avancent ; **?** liste tous les gestes et toutes les touches.

## Clavier

Le canevas se parcourt entièrement au clavier.

| Touche | Résultat |
| --- | --- |
| `Alt+Shift+1` (`⇧⌘1` sur macOS, `C-c o m` dans Emacs) | Ouvrir ou fermer la fenêtre de la carte, depuis n’importe où |
| `Alt+F1` (`C-c o r` dans Emacs) | Afficher le fichier actif sur la carte, depuis n’importe où |
| Touches fléchées | Avancer dans le sens de la carte (dans un dossier, la structure d’un fichier ou une déclaration ; retour au parent) et passer d’un élément voisin à l’autre |
| `Ctrl+N` / `Ctrl+P` | Sélectionner l’élément voisin suivant ou précédent |
| `Page Down` / `Page Up` | Se déplacer de dix lignes, en s’arrêtant au bout de la colonne |
| `Home` / `End` | Sélectionner la première ou la dernière ligne de la colonne (`Shift+Home` : la première ligne de la première colonne) |
| Taper un nom | Sauter à la ligne suivante de la colonne dont le nom commence par ce que vous avez tapé |
| `Enter` ou `Space` | Ouvrir le fichier sélectionné ou la carte d’une déclaration, ou déplier ou replier le dossier sélectionné |
| `Shift+Enter` | Ouvrir ou fermer la carte d’aperçu du fichier ou de la déclaration sélectionné |
| `Backspace` | Sélectionner le parent (le dossier du projet depuis la première colonne) |
| `Alt+Left` / `Alt+Right` | Reculer ou avancer parmi les endroits que vous avez visités |
| `Ctrl+F` (`⌘F` sur macOS, `C-s` dans Emacs) | Placer le focus dans le champ de recherche de la carte |
| `F3` / `Shift+F3` | Passer au résultat de recherche suivant / précédent |
| `/` | Placer le focus dans le filtre de la colonne courante ; `Enter` à cet endroit revient à la carte sur le premier résultat |
| `Ctrl+0` (`⌘0` sur macOS) | Ajuster toute la carte à la fenêtre |
| `F2` | Renommer le fichier ou le dossier sélectionné |
| `Delete` | Supprimer la sélection, comme dans l’arborescence |
| Touche Menu ou `Shift+F10` | Ouvrir le menu contextuel de la ligne sélectionnée, avec Aperçu, Structure, Notes personnelles, Dépendances, Fermer la colonne et Fermer les autres branches |
| `Alt`+flèches / `Alt`+`Shift`+flèches | Dans une carte qui a le focus : la déplacer / la redimensionner |
| `Ctrl+F` (`⌘F` sur macOS, `C-s` dans Emacs) | Dans une carte qui a le focus : rechercher dans la carte ; `Enter` / `Shift+Enter` ou `F3` / `Shift+F3` parcourent les résultats |
| `Alt+Page Up` / `Alt+Page Down` | Dans une carte de déclaration : afficher la déclaration précédente / suivante du fichier. Dans une carte de fichier : placer le curseur sur la déclaration avant / après |
| `Ctrl+Right` / `Ctrl+Left` (`⌘` sur macOS) | Pendant la lecture d’un parcours : l’étape suivante / précédente |
| Touche Menu ou `Shift+F10` | Dans une carte qui a le focus : ouvrir son menu au curseur (voir [Lire le code dans une carte](/docs/project-map-code#reading-code-in-a-card)) |
| `Alt+7` (raccourcis Emacs et IntelliJ ; `⌘7` dans IntelliJ sur macOS) | Dans une carte qui a le focus : ouvrir sa colonne Structure et s’y placer, ou revenir à la carte |
| `F12` / `Shift+F12` (raccourcis CUA et VS Code) | Dans une carte qui a le focus, ou sur une ligne de déclaration : Aller à la définition / Rechercher les utilisations, avec la réponse sous forme de cartes sur la carte du projet |
| `Ctrl+Shift`+flèches | Déplacer le clavier vers la carte la plus proche dans cette direction, depuis une carte ou depuis la ligne sélectionnée |
| Touche des fichiers récents (`Ctrl+E` dans IntelliJ, `Ctrl+R` dans VS Code) | Passer à une autre carte ouverte par son nom |
| `F7` / `Shift+F7` | La modification suivante / précédente dans la carte Modifications |
| `Escape` | Dans une carte : fermer sa barre de recherche, puis la carte. Sur la carte du projet : arrêter un parcours en cours, fermer les cartes ouvertes (pas les cartes épinglées), puis effacer la recherche (votre position reste ; `Alt+Left` revient à ce qui précédait), puis revenir à la fenêtre de l’éditeur |

Ces touches atteignent la carte dans tous les jeux de raccourcis tant qu’elle a le focus, y compris les
combinaisons qu’un jeu de raccourcis attribue à autre chose, comme `Ctrl+N` ou `Ctrl+0`. `Tab`
ne se déplace qu’entre les contrôles visibles.

**Chaque ligne et chaque bouton de la carte est une commande.** Les options et les éléments
du menu ⋯, les filtres et **Effacer**, la barre de zoom, les flèches et la liste des résultats de recherche,
les options Afficher masqués, verrou et fermeture d’une colonne, les lignes des menus d’une ligne, d’une
déclaration et d’une carte, les boutons, la barre de recherche et la gouttière d’une carte, et les
barres et menus des cartes Modifications, Historique, Dépendances, Métriques du code et Graphe des
symboles ont chacun une commande *Carte du projet :* (`projectMap.toggleFollowDebugger`,
`projectMap.showSymbolGraph`, `projectMap.cardPin`, …).

- Exécutez-les depuis la palette de commandes, ou attribuez-leur des touches sous Paramètres →
  Raccourcis clavier ; une ligne de menu affiche sa touche.
- Chacune agit sur ce sur quoi se trouve le clavier de la carte : la ligne sélectionnée, la carte, la
  position dans une carte.
- Les vues de travail, les parcours, les endroits du fil d’Ariane et les cartes ouvertes se choisissent
  dans une liste (`projectMap.showWorkingSet`, `projectMap.playTrail`,
  `projectMap.breadcrumb`, `projectMap.switchCard`).
- Là où la ligne ou le bouton ne ferait rien, la ligne d’état de la carte dit pourquoi.

## La fenêtre de la carte

Cliquez sur **Carte** à côté du champ de recherche de la fenêtre d’outils Projet, appuyez sur
`Alt+Shift+1` (`⇧⌘1` sur macOS, `C-c o m` dans Emacs), ou exécutez *Projet :
Ouvrir / fermer la fenêtre de la carte du projet* (`project.toggleMapView`) pour l’ouvrir ; si elle est
déjà ouverte, elle passe au premier plan. La touche et la commande fonctionnent même quand la
fenêtre d’outils Projet est fermée, et ferment la fenêtre de la carte quand c’est la fenêtre
utilisée.

![La fenêtre de la carte du projet : des colonnes pour les dossiers debug, java et src, une colonne intitulée main / java / com / example / shelf pour une chaîne de dossiers à enfant unique avec Shelf.java sélectionné, la colonne Structure du fichier, et une colonne listant le record, le champ, le constructeur et les méthodes de la classe Shelf](/screenshots/docs/project-map.png "La carte du projet suit le fichier ouvert : une colonne par dossier, les dossiers à enfant unique enchaînés dans une seule colonne, et la structure d’un fichier au-delà.")

- **Sa propre fenêtre.** La fenêtre de la carte est redimensionnable et peut se placer à côté de la fenêtre
  de l’éditeur ou sur un autre écran. Elle ne reste pas au-dessus de la fenêtre de l’éditeur :
  ouvrir un fichier depuis la carte fait passer la fenêtre de l’éditeur au premier plan. Elle se ferme avec
  sa fenêtre d’éditeur ou son projet.
- **Mémorisée.** Si la fenêtre était ouverte, où, et si elle était
  agrandie, est mémorisé par espace de travail, si bien qu’un espace de travail dont la carte était ouverte
  la dernière fois la rouvre, même si la fenêtre d’outils Projet est fermée.
- **Sans projet**, la carte reste sur le dossier sur lequel vous l’avez ouverte pendant que vous
  ouvrez des fichiers et changez d’onglet ; fermez-la et rouvrez-la pour cartographier le dossier de
  l’onglet courant.
- **Sa propre ligne d’état.** Tout ce que la carte a à vous dire apparaît dans la
  ligne d’état sous la carte, et non dans la fenêtre de l’éditeur : un dossier qu’elle ne peut pas lire,
  la limite de lignes, ce que la recherche a trouvé, et le résultat d’un déplacement, d’une annulation ou d’une
  suppression.
- **Aide.** Le bouton **?** liste tous les gestes de souris et toutes les touches, y compris les cartes,
  les notes, la recherche et la façon de savoir où vous êtes, dans votre langue.
- Les **lecteurs d’écran** lisent les lignes à l’écran comme une arborescence, et la ligne sélectionnée a
  le focus du lecteur. Ils annoncent ses états, le dossier où elle se trouve, sa place
  parmi les lignes visibles et, pendant une recherche, de quel résultat il s’agit (« résultat 2 sur
  14 »).

## Colonnes

La carte affiche le projet sous forme de colonnes à la Miller : sélectionner un dossier révèle
ses enfants dans la colonne suivante, et plusieurs branches ouvertes se placent côte à côte
sans se mélanger.

La première colonne liste les fichiers et dossiers du projet lui-même sous le nom du
projet. Cliquez sur ce titre (ou sur le premier élément du fil d’Ariane) pour sélectionner le dossier du projet,
et faites un clic droit dessus pour le menu du dossier.

Une chaîne de dossiers à enfant unique, comme `src/main/java/com/acme` dans un projet
Java, s’ouvre d’un seul clic et s’affiche comme **une seule colonne** intitulée
`src / main / java / com / acme` ; chaque dossier de la chaîne figure toujours dans le
fil d’Ariane.

- **Cliquez sur un fichier** pour l’ouvrir dans un onglet de l’éditeur. Si vous préférez sélectionner les fichiers
  d’un clic et les ouvrir par un double-clic ou `Enter`, désactivez **Un clic
  ouvre les fichiers** dans le menu ⋯.
- **Cliquez sur un dossier** pour le sélectionner et afficher sa colonne ; cliquer sur un dossier
  déjà ouvert le sélectionne et fait apparaître sa colonne. Le **chevron** d’un dossier
  le déplie ou le replie, et le **×** d’une colonne ferme cette branche
  (toute une chaîne de dossiers d’un coup).
- ⋯ → **Tout replier** réduit la carte au chemin où vous êtes : il ferme
  toutes les colonnes sauf la première et celles qui mènent à la sélection, avec les
  cartes ouvertes depuis elles. **Fermer les autres branches** sur une ligne ne garde que le chemin jusqu’à
  cette ligne.
- ⋯ → **Sens** fixe la direction : de gauche à droite (par défaut), de droite à gauche,
  de haut en bas ou de bas en haut. La direction des connecteurs et la navigation avec les touches fléchées
  changent ensemble, et le sens est mémorisé par espace de travail.
- Faites glisser l’en-tête d’une colonne pour la repositionner et utilisez son verrou pour empêcher les déplacements
  accidentels. Le verrou ne s’affiche que pendant que vous utilisez cette colonne (le pointeur est dessus
  ou le clavier y est) ou une fois qu’elle est verrouillée.
- Les colonnes prennent la largeur du nom chargé le plus long, jusqu’à une limite. Un nom plus
  long est raccourci là où il diffère de ses voisins, en gardant son
  extension, pour que les noms semblables restent distincts ; l’infobulle donne le nom complet.
- Les fichiers et dossiers ignorés, de dépendances (`node_modules`), vendorisés et générés
  sont **affichés en grisé**, et leur infobulle dit pourquoi. ⋯ → **Masquer l’ignoré et
  le généré** les retire de la carte.
- Cliquez sur l’**icône Structure** d’un fichier, juste avant l’œil, pour ouvrir une colonne de
  ses classes, méthodes ou titres. Voir [Structure d’un fichier](/docs/project-map-code#file-structure).

Les fichiers cachés (commençant par un point) suivent **Paramètres → Espace de travail → Afficher les fichiers cachés dans
l’arborescence du projet**, activé par défaut : `.github/`, `.editorconfig`,
`.gitignore` et `.env` sont des fichiers du projet. Le `.git` du dépôt lui-même n’est jamais
listé, que le paramètre soit activé ou non. La case **Afficher masqués** d’une colonne
remplace le paramètre pour ce seul dossier.

### Déplacement et zoom

- Faites glisser n’importe où pour déplacer la vue, y compris depuis une ligne, et utilisez la molette pour zoomer
  autour du pointeur ; `Shift` ou `Alt` avec la molette déplacent la vue à la place.
- **Ajuster à la fenêtre**, **Centrer la ligne sélectionnée** et **Réinitialiser la vue** recentrent la disposition. Le zoom va
  de 15 % à 225 %, si bien qu’Ajuster peut afficher même une grande carte.
- En dessous de 60 %, les colonnes deviennent des **blocs étiquetés** : chaque ligne est une barre, les résultats
  sont dans la couleur d’accent, et chaque colonne porte son titre, le nombre
  d’éléments qu’elle liste et le nombre de résultats.
- La vue d’ensemble dans le coin peut être cliquée ou glissée ; elle reste sur la carte et
  est masquée dans les petites fenêtres. Quand la barre de zoom ou la vue d’ensemble couvre une ligne
  sous le pointeur, elle s’estompe et laisse passer le pointeur jusqu’à cette ligne.

### Filtres

Filtrez globalement par état ouvert, non enregistré, modifié dans Git, avec signet, Notes personnelles,
**Problèmes** ou **TODO**, et par type de fichier. Les résultats et les dossiers qui les contiennent
restent mis en avant tandis que tout le reste s’estompe (en restant lisible), ou disparaît avec
**Masquer le reste**. La puce Git inclut les fichiers à l’intérieur d’un nouveau dossier
non suivi. **Effacer** désactive les filtres et efface la recherche. Chaque colonne autre que la racine
a aussi un filtre de nom approximatif et une case **Afficher masqués**.

**Masquer le reste**, une case de la rangée de filtres, retire de la carte les lignes qu’un filtre
ne retient pas au lieu de les estomper, si bien que seuls les résultats et les
dossiers qui y mènent restent. Sans filtre actif, elle ne fait rien.

- Les lignes masquées sont toujours comptées : un badge orange **N lignes masquées** apparaît
  à côté de la case, et le compteur de l’en-tête de chaque colonne indique *affichées/total* (par
  exemple `1/5`).
- Une ligne en italique *N masquées* se trouve sous les lignes de la colonne, ou sur sa ligne vide
  quand il ne reste rien dans la colonne.
- Les lignes **+N de plus…** et **Dossier vide** restent, et les colonnes ouvertes d’un dossier masqué
  disparaissent avec lui.
- Décochez la case pour faire revenir les lignes estompées. Le choix est mémorisé par
  espace de travail.

### Le menu d’options

Le **menu d’options (⋯)** contient, en trois groupes :

- les options **Conserver le zoom actuel**, **Centrer la nouvelle colonne**, **Un clic ouvre
  les fichiers**, **Compacter les chaînes de dossiers**, **Lignes compactes**, **Masquer l’ignoré et
  le généré**, **Afficher les modifications récentes**, **Afficher les dépendances de la sélection**,
  **Suivre le débogueur**, **Afficher les appelants en cartes**, **Écarter les cartes**, **Masquer toutes les notes
  personnelles ouvertes**, **Toujours sélectionner le fichier ouvert**, **Sens ▸** et **Cartes ouvertes au plus ▸** ;
- **Afficher le fichier actif**, **Vue d’ensemble du projet**, **Dépendances du projet**,
  **Métriques du code du projet**, **Revoir les modifications**, **Cartes ouvertes**, **Ranger les cartes**,
  **Rassembler les cartes**, **Tout replier**, **Vues de travail ▸** et **Parcours ▸** ;
- **Imprimer…**, **PDF…** et **Exporter ▸**.

Conserver le zoom actuel, Centrer la nouvelle colonne, Un clic ouvre les fichiers, Compacter les chaînes
de dossiers, Suivre le débogueur, Afficher les appelants en cartes et Écarter les cartes sont activés par défaut ; toutes les options
à activer ou désactiver, sauf Masquer toutes les notes personnelles ouvertes, sont mémorisées par espace de travail.

Avec Conserver le zoom actuel et Centrer la nouvelle colonne, ouvrir un dossier conserve
l’échelle actuelle et fait apparaître sa nouvelle colonne, et une nouvelle carte est centrée dans
la fenêtre. Désactiver la conservation du zoom rétablit l’ajustement au contenu quand la carte
s’agrandit.

**Lignes compactes** fait tenir plus de lignes à l’écran ; chaque colonne n’affiche alors son filtre,
Afficher masqués et son verrou que lorsque le pointeur est dessus, qu’elle contient la sélection,
ou que l’un d’eux est activé.

### Menus des lignes

Faites un clic droit sur un nœud pour **Aperçu**, **Afficher la structure**, **Notes personnelles**,
**Fermer la colonne** et **Fermer les autres branches**, puis les mêmes actions Nouveau, Maven, renommer,
supprimer, afficher, terminal, historique local et Git que dans l’arborescence.

- Le menu d’un fichier ajoute **Test / sujet associé**, et celui d’un dossier ajoute **Rechercher dans le
  dossier…** et Git ▸ **Afficher l’historique Git** (voir
  [Suivre le code](/docs/project-map-code#following-the-code)).
- Un fichier ou un dossier a aussi **Copier le permalien** ; un dossier ou un fichier source
  **Dépendances**, un dossier **Métriques du code**, et un fichier ou dossier modifié
  **Afficher les modifications** (voir [Dépendances et métriques du code](/docs/project-map-review#dependencies-and-code-metrics)
  et [Revoir les modifications](/docs/project-map-review#reviewing-changes)).
- Renommer, Nouveau dossier, Supprimer, Annuler le déplacement et Afficher restent dans la fenêtre de la carte et
  y posent leurs questions ; un dossier ou un fichier créé depuis la carte y est affiché et sélectionné.
  Les autres actions font passer la fenêtre de l’éditeur au premier plan.

## Cartes d’aperçu

Cliquez sur l’**œil** d’un fichier (ou sélectionnez-le et appuyez sur `Shift+Enter`) pour une carte d’aperçu
en lecture seule, déplaçable, redimensionnable et avec coloration syntaxique, dans la police de l’éditeur ;
cliquez de nouveau sur l’œil, ou appuyez de nouveau sur `Shift+Enter`, pour la fermer.

- L’aperçu utilise le texte non enregistré du tampon quand il existe, le signale, et suit
  les modifications ultérieures. **Ouvrir** le transforme en onglet d’éditeur normal.
- Une carte de code s’ouvre après l’en-tête de licence du fichier.
- Le badge Notes personnelles d’un fichier ouvre sa carte d’aperçu avec les notes collées
  à côté (voir [Notes sur les cartes](/docs/project-map-review#notes-on-cards)). Le badge d’un dossier ouvre une
  carte de note modifiable pour le dossier.

![Une carte d’aperçu en lecture seule de Shelf.java sur la carte du projet, ouverte au-delà de la colonne du fichier et reliée à sa ligne par un connecteur, affichant du Java avec coloration syntaxique, avec la dernière modification du fichier et les boutons de la carte dans son en-tête](/screenshots/docs/project-map-card.png "Une carte d’aperçu s’ouvre dans le sens de la carte, au-delà de la colonne du fichier.")

Les cartes servent à jeter un coup d’œil à côté de la carte du projet ; **Ouvrir** amène le fichier dans l’éditeur
pour le lire et le modifier. Le verrou d’une carte le dit : *Aperçu en lecture seule ; ouvrez-le pour
le modifier*.

### Où s’ouvre une carte

Une carte, de code ou de note, s’ouvre comme une nouvelle colonne : au-delà de la colonne de sa ligne,
dans le sens de la carte (à droite quand la carte va de gauche à droite, en dessous
quand elle va vers le bas, et ainsi de suite), au niveau de sa ligne, et au-delà de toute colonne ou carte
déjà ouverte à cet endroit.

- Une deuxième carte ouverte depuis une ligne de la même colonne s’aligne sur la première :
  au même bord gauche et en dessous quand la carte va de côté, au même
  bord supérieur et à côté quand elle va vers le haut ou le bas.
- La carte se déplace alors pour placer la carte ouverte au milieu de la fenêtre, avec sa ligne
  toujours visible. Cela suit **Centrer la nouvelle colonne** dans le menu d’options (⋯), comme
  pour les colonnes.
- Quand Centrer la nouvelle colonne est désactivé, la carte ne se déplace jamais pour une carte ouverte : une carte s’ouvre au-delà de
  sa colonne quand il y a de la place dans la fenêtre, et sinon à côté de la
  colonne, au niveau de sa ligne, sans couvrir les dossiers qui mènent au
  fichier, l’endroit où sa prochaine colonne s’ouvrira, la barre de zoom ou la
  vue d’ensemble.
- Une carte de déclaration ouverte depuis la colonne Structure d’une carte s’ouvre à sa droite,
  au niveau de sa ligne, et une carte ouverte depuis la colonne Structure de la carte du projet s’ouvre au-delà de
  cette colonne.
- **Déplacer vers un espace libre** dans le menu d’une carte la replace.
- **Les cartes s’écartent les unes des autres.** Quand une carte de code s’ouvre, ou que vous
  la faites glisser, la redimensionnez ou la déplacez avec les touches, les cartes qu’elle couvre s’écartent
  perpendiculairement au sens de la carte (vers le bas ou le haut quand elle va de côté, vers la droite ou la gauche quand elle
  va vers le bas ou le haut), et poussent à leur tour les cartes qu’elles couvrent alors. La carte que vous avez
  déplacée reste là où vous l’avez mise. Une carte qui serait poussée au-dessus du haut de la carte du projet
  (ou au-delà de son bord gauche) part dans l’autre sens, pour que sa barre de titre reste
  accessible. Désactivez ce comportement avec ⋯ → **Écarter les cartes** ;
  les cartes rétablies depuis une vue de travail ou la dernière session ne poussent jamais.
- ⋯ → **Ranger les cartes** déplace les cartes qui se chevauchent jusqu’à ce qu’aucune ne se chevauche.
  Chacune se déplace perpendiculairement au sens de la carte (vers le bas quand elle va de côté, vers la droite quand elle
  va vers le bas ou le haut), au-delà de la carte qu’elle couvrait, avec sa colonne Structure et ses
  notes ; les cartes qui ne couvrent rien restent où elles sont.
- ⋯ → **Rassembler les cartes** dispose toutes les cartes ouvertes en rangées dans la fenêtre, les plus
  récemment utilisées d’abord, à l’écart de la barre de zoom et de la vue d’ensemble : un moyen rapide de retrouver
  des cartes laissées en arrière par un déplacement de la vue. Les rangées qui ne tiennent pas continuent en dessous.

### Passer d’une carte à l’autre

Les cartes d’aperçu et de note se placent sur la carte du projet comme des colonnes : le déplacement de la vue les emporte,
le zoom les met à l’échelle avec les colonnes qui les entourent, et vous pouvez faire glisser une carte au-delà
du bord de la fenêtre et y revenir plus tard en déplaçant la vue.

- La vue d’ensemble marque chaque carte ouverte, et ⋯ → **Cartes ouvertes** les liste, les
  plus récemment utilisées d’abord ; cliquez sur une marque ou choisissez une carte pour la faire revenir
  dans la vue avec le clavier dedans.
- **Changer de carte…**, en tête de ce menu, ou la touche des fichiers récents tapée sur la carte du projet
  (`Ctrl+E` dans le jeu de raccourcis IntelliJ, `Ctrl+R` dans celui de VS Code), liste les cartes ouvertes
  par leur nom, en commençant par celle où vous étiez avant : tapez pour filtrer, `Enter` pour
  y aller.
- `Ctrl+Shift`+touches fléchées déplacent le clavier vers la carte la plus proche dans cette
  direction, depuis une carte ou depuis la ligne sélectionnée de la carte du projet ; la vue ne bouge que
  lorsque cette carte est en partie hors de vue.
- Quand une carte a le focus, `Alt`+touches fléchées la déplacent et `Alt`+`Shift`+touches fléchées
  la redimensionnent. Le coin de redimensionnement d’une carte reste sous le pointeur quel que soit le zoom.
- Les cartes, la barre de zoom et la vue d’ensemble ne se masquent jamais les unes les autres. Chaque carte
  garde aussi un connecteur actif vers sa ligne d’origine.

### Ce qu’affiche une carte

- Les aperçus d’images prennent en charge les formats bitmap courants.
- La carte d’un fichier binaire affiche sa taille, son type et sa date avec **Afficher dans le
  gestionnaire de fichiers** au lieu de ses octets.
- Un très long fichier est coloré pour ses premières lignes, et la carte indique
  combien. Une carte coupée à sa limite d’affichage indique ce qu’elle montre (*Lignes
  1–7 515 affichées sur 9 135*) et se termine par une ligne, *L’aperçu s’arrête ici ; Ouvrir pour lire la
  suite*, qui ouvre le fichier quand vous cliquez dessus.
- Les boutons **−** et **+** propres à une carte de texte ou d’image dimensionnent son contenu en plus du
  zoom de la carte du projet, pour qu’une carte reste lisible quand la carte du projet est dézoomée.

Au plus **huit cartes** sont ouvertes à la fois par défaut, aperçus et notes
compris ; en ouvrir une de plus remplace la moins récemment utilisée qui n’est pas
épinglée. ⋯ → **Cartes ouvertes au plus ▸** choisit une autre limite (6, 8, 12, 16 ou 24),
mémorisée par espace de travail ; **Carte du projet : Plus de cartes ouvertes** et **Carte du projet : Moins de cartes
ouvertes** passent de l’une à l’autre. L’abaisser ferme les cartes non épinglées les moins récemment utilisées
au-delà de la nouvelle limite. Une question dont la réponse prend la forme de cartes (Rechercher les utilisations, appelants…)
en ouvre deux de moins que la limite, six par défaut. Chaque carte de code ouverte est un éditeur
à part entière, d’environ 2,3 Mo de mémoire, si bien qu’une limite plus haute coûte de la mémoire, pas de la
vitesse. Les cartes Vue d’ensemble, Modifications, Historique, Dépendances, Métriques du code, Graphe des symboles
et Documentation existent en un seul exemplaire chacune et ne comptent pas dans la limite.

- **Épinglez** une carte depuis sa barre de titre, ou avec **Carte** ▸ **Épingler la carte** dans son menu, pour la garder
  ouverte jusqu’à ce que vous la fermiez avec son propre **×** : elle n’est jamais fermée pour faire de la
  place, et fermer son dossier, **Tout replier**, **Fermer les autres branches**,
  `Escape` sur la carte du projet ou un parcours qui avance la laissent tous ouverte. Quand toutes les cartes
  sont épinglées, une nouvelle carte est refusée, et la ligne d’état vous demande d’en désépingler une.
- **Recherchez dans une carte** avec `Ctrl+F` (`⌘F` sur macOS, `C-s` dans Emacs) pendant que la
  carte a le clavier, ou avec **Rechercher dans la carte…** dans son menu. Une barre de recherche s’ouvre
  sous la barre de titre avec *k sur N*, précédent et suivant, et **Aa** pour respecter la
  casse. Chaque résultat est surligné, le résultat courant plus fortement. `Enter` et
  `Shift+Enter` (ou `F3` et `Shift+F3`) parcourent les résultats. `Escape`
  ferme la barre de recherche en laissant le résultat sélectionné ; un second `Escape` ferme
  la carte.
- **Qui l’a modifié en dernier.** Dans un projet Git, la ligne d’état d’une carte se termine par la
  dernière modification de son fichier, ou des lignes d’une carte de déclaration : *Dernière modification : Ada,
  il y a 3 jours*. Survolez-la pour voir le sujet du commit. **Annoter**, dans le sous-menu **Git** ▸
  du menu de la carte à côté de **Afficher l’historique Git du fichier**, ouvre le fichier avec les
  [annotations de blame](/docs/git#blame).

## Rechercher dans la carte

La fenêtre de la carte a son propre champ de recherche, **Rechercher dans la carte…**, en haut (le
champ de la fenêtre d’outils Projet ne filtre que l’arborescence). `Ctrl+F` (`⌘F` sur macOS,
`C-s` dans Emacs) dans la fenêtre de la carte y place le curseur. La recherche couvre **tout le
projet**, jusqu’à 200 000 fichiers et 64 niveaux de profondeur, et répond à mesure que vous tapez.

- Tapez un **nom** pour trouver des fichiers et des dossiers. Un dossier trouvé est sélectionné et
  ouvert.
- Tapez une partie d’un **chemin**, comme `core/v1/types.go` ou `cmd/kube-scheduler`,
  pour départager un nom de fichier courant ; plusieurs mots doivent tous correspondre au chemin. Terminez la
  requête par `/` pour ne trouver que des dossiers.
- Commencez par **`#`** pour ne trouver que des fichiers, ou par **`@`** pour trouver des déclarations
  (`@NewScheduler`), comme dans [Rechercher partout](/docs/navigation#search-everywhere).
  Une déclaration s’affiche dans la colonne Structure de son fichier.
- Commencez par **`%`** pour trouver du **texte dans les fichiers** (`%needle`) au lieu de leurs
  noms. Les fichiers qui le contiennent ressortent sur la carte, et chaque pas parmi
  les lignes trouvées ouvre la carte de la déclaration qui contient la ligne, avec le
  texte sélectionné. Le pas suivant remplace cette carte, sauf si vous la gardez avec
  `Ctrl+Enter`, la déplacez ou l’épinglez. Rechercher dans les fichiers (`search.inFiles`) tapé dans
  la fenêtre de la carte lance la même recherche, et **Rechercher dans le dossier…** sur un dossier de
  la carte la lance limitée à ce dossier ; la ligne d’état nomme le dossier
  parcouru.

Le meilleur résultat vient en premier : le nom exact, puis les mots entiers, puis les correspondances
partielles ; un nom dans la casse que vous avez tapée ; les sources avant les tests, les fixtures, les ressources
et la documentation ; votre code avant le code vendorisé ; et un `README.md` de premier niveau avant les
README imbriqués. Une requête d’un seul caractère ne filtre que ce qui est déjà sur la carte ;
tapez au moins deux caractères pour chercher dans tout le projet. La requête correspond aussi
aux déclarations des colonnes Structure ouvertes.

Pendant qu’une requête cherche, une **bande de résultats** sous le champ de recherche compte les
résultats (*3 sur 49*), avec des boutons précédent et suivant et une liste déroulante de tous
les résultats et de leur dossier ; les dossiers et les déclarations sont signalés.

| Touche (dans le champ de recherche) | Résultat |
| --- | --- |
| `Enter` / `Shift+Enter` | Passer au résultat suivant / précédent (les deux reprennent au début) |
| `F3` / `Shift+F3` | La même chose, également sur la carte |
| `Ctrl+Enter` (`⌘Enter` sur macOS) | Ouvrir le résultat courant : un fichier dans l’éditeur, une déclaration dans sa carte |

Des limites gardent une recherche large lisible :

- La recherche garde les 2 000 meilleurs résultats et n’ouvre les dossiers que des **30
  meilleurs**, si bien qu’une recherche large ne transforme pas la carte en tour de colonnes ;
  passer à un résultat plus loin ouvre ses dossiers.
- Pendant une recherche, la ligne **+N de plus** d’une colonne devient **+N sans correspondance**, si bien qu’aucun
  résultat ne se cache derrière.
- La ligne d’état indique quand il y a eu plus de résultats que ceux conservés et quand la recherche
  n’a pas atteint tout le projet (elle liste jusqu’à 200 000 fichiers, sur 64 niveaux de
  profondeur), et la bande indique alors *partielle*.
- Quand rien ne correspond, **Aucun fichier ne correspond** nomme votre requête. Tant que **Exclure
  de la recherche les fichiers et dossiers du .gitignore** (Paramètres → Recherche) est activé, les fichiers
  ignorés ne sont pas parcourus, et Aucun fichier ne correspond le précise.
- Sur un [projet SSH](/docs/remote), l’hôte liste les fichiers du projet en une seule
  commande.

**Effacer la recherche garde votre position.** Appuyez sur `Escape`, sur le **×** du champ ou sur
**Effacer** : la ligne où la recherche vous a mené reste sélectionnée, avec les dossiers qui
y mènent et ceux que vous avez ouverts pendant la recherche toujours ouverts. **Précédent** revient à
l’endroit où vous étiez avant la recherche.

## Se repérer

**Précédent** et **Suivant** (`Alt+Left` / `Alt+Right`) parcourent les **endroits**
que vous avez visités : les fichiers que vous avez ouverts ou prévisualisés, là où une recherche a abouti, les affichages,
les sauts dans le fil d’Ariane et les lignes sur lesquelles vous avez cliqué, et les cartes par lesquelles vous avez
[suivi le code](/docs/project-map-code#following-the-code), dans l’ordre où vous les avez
visités.

- Une série de touches fléchées compte pour un seul pas, si bien que Précédent revient là où la série a commencé.
- Le même historique répond aux boutons, à `Alt+Left` / `Alt+Right` sur la carte,
  et aux touches Précédent et Suivant de votre jeu de raccourcis (`nav.back`, `nav.forward`) tapées n’importe où
  dans la fenêtre de la carte, carte ouverte comprise ; elles ne déplacent jamais l’éditeur.
- Une carte revient avec son curseur là où vous l’avez laissé, et une carte que vous avez fermée
  depuis se rouvre à cette ligne.
- Faites un clic droit sur l’un ou l’autre bouton, ou exécutez *Carte du projet : Historique…*
  (`projectMap.history`), pour obtenir la liste des endroits ; l’endroit d’une carte indique à quelle
  ligne elle était.

*Carte du projet : Afficher le fichier actif* (`projectMap.revealActiveFile` ; `Alt+F1`,
`C-c o r` dans Emacs) ouvre la fenêtre de la carte, ou la fait passer au premier plan, et sélectionne le
fichier que vous modifiez.

- Le bouton **viseur** après le fil d’Ariane et ⋯ → **Afficher le fichier actif**
  font la même chose, et **Afficher sur la carte** dans
  [Rechercher partout](/docs/navigation#search-everywhere) le fait pour le
  fichier en surbrillance.
- Pour trouver n’importe quel autre fichier sur la carte, faites un clic droit sur son onglet d’éditeur, ou sur le fichier dans
  l’arborescence du projet, et choisissez **Afficher sur la carte**.
- Activez **Toujours sélectionner le fichier ouvert** dans le menu ⋯ pour que la carte suive
  chaque fichier que vous ouvrez. Une carte ouverte sans rien de sélectionné commence sur le fichier
  courant.

Une ligne affichée, comme l’aboutissement d’une recherche ou un pas en arrière, apparaît au tiers
de la hauteur avec les dossiers qui y mènent (en dézoomant jusqu’à 70 % au minimum quand
cela en montre davantage), et clignote brièvement (sauf quand le paramètre système de réduction des animations
est activé).

Dans une colonne, **tapez les premières lettres d’un nom** pour y sauter ; une pause d’une seconde
fait recommencer, et la même lettre tapée de nouveau passe à la ligne suivante qui a cette
initiale. `Home` et `End` vont à la première et à la dernière ligne de la colonne.

### Vue d’ensemble du projet

La première fois que la carte affiche un dossier dans une session (pas de nouveau quand vous fermez la
fenêtre et la rouvrez plus tard dans la même session), une carte **Vue d’ensemble du projet** affiche
son README, son système de build et ses modules, ses langages, ses dossiers de premier niveau avec leur
nombre de fichiers, ses points d’entrée probables, et l’emplacement des tests et de la documentation. Cliquez sur n’importe lequel
de ces éléments pour le voir sur la carte.

- Elle s’ouvre avant la propre colonne du projet, dans le sens de la carte (à gauche,
  à droite, au-dessus ou en dessous), et la carte s’écarte juste assez pour lui faire
  de la place.
- Ses boutons **−** et **+** rendent son texte plus petit ou plus grand, comme ceux d’une carte de fichier, et
  la vue d’ensemble suivante s’ouvre à la même taille.
- Rouvrez-la depuis ⋯ → **Vue d’ensemble du projet** ; elle ne compte pas dans les huit
  cartes.

Les dossiers de modules portent un petit badge de paquet, et l’infobulle d’un dossier donne son
chemin relatif au projet et le nombre de dossiers et de fichiers qu’il contient.

### Ce que la carte mémorise

**La carte mémorise votre exploration** d’un projet local d’un redémarrage à l’autre : les
dossiers que vous avez ouverts, la ligne sélectionnée, Précédent et Suivant, le zoom et la position de la vue, et les
cartes de code que vous aviez ouvertes, avec leur position, leur taille, leur colonne Structure, leur curseur et
leur position de défilement. Les réponses demandées depuis une carte (références, appelants, une
définition et le reste) reviennent avec leurs liens et leur liste **+N de plus**,
sans interroger de nouveau le serveur de langage.

Tout cela est enregistré quelques instants après chaque changement, si bien que cela survit aussi à un plantage. Cela
revient la première fois que la carte affiche de nouveau ce dossier ; tout ce qui a été supprimé
entre-temps est abandonné. Les cartes de note ne sont pas conservées. Pour garder une vue à laquelle vous voulez revenir
volontairement, enregistrez-la comme [vue de travail](/docs/project-map-review#working-sets).

## Plus sur la carte du projet

- [Carte du projet : lire le code](/docs/project-map-code) : la structure d’un fichier sur la carte, la lecture du code dans les cartes, le suivi des définitions, des appelants et des tests, les hiérarchies, les problèmes et le débogueur.
- [Carte du projet : notes, modifications et parcours](/docs/project-map-review) : les notes sur les cartes, les modifications récentes et leurs auteurs, la revue des modifications, les dépendances et les métriques, les vues de travail, les parcours, les gros dossiers et l’export de la carte.
