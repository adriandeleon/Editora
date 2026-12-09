---
title: "Carte du projet : notes, modifications et parcours"
description: "Notes sur les cartes, modifications récentes et responsables, revue des modifications, dépendances et métriques, vues de travail, parcours, grands dossiers et export de la carte."
source: d54ae3533471
---

Fait partie de la [Carte du projet](/docs/project-map) : ce que la carte superpose à un projet, et les vues, les parcours et les images que vous en gardez.

## Notes sur les cartes

Sélectionnez du texte dans une carte d’aperçu (celle d’un fichier ou d’une déclaration) et une petite barre
apparaît au-dessus de la sélection avec **Ajouter une note personnelle** ; l’invite de note s’ouvre par-dessus
la fenêtre de la carte et nomme le fichier et les lignes. Les mêmes raccourcis qui ajoutent une note
ou basculent un signet dans un éditeur (`C-c n` et `C-c m` dans les raccourcis Emacs) fonctionnent
dans une carte qui a le focus, sur le fichier de cette carte.

Le bouton **Notes** avant **Ouvrir** compte les notes sur ce que montre la carte et
les colle à côté sous forme de petites feuilles modifiables, chacune reliée par un connecteur à sa
ligne, qui est marquée dans l’ambre de la note.

- Les touches de curseur du jeu de raccourcis fonctionnent dans une feuille comme dans la zone Notes de l’éditeur (`C-f`,
  `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f`, `M-b` dans les raccourcis Emacs), et de même
  dans une carte de note.
- Le **×** d’une feuille retire cette seule note de la carte ; elle reste enregistrée et
  revient la prochaine fois que la carte affiche ses notes.
- Jusqu’à deux piles de feuilles tiennent à côté d’une carte ; les autres se regroupent dans une seule feuille **+K
  autres notes** qui ouvre la carte de note du fichier.
- Les notes suivent les modifications apportées au fichier en dehors d’Editora ; une note dont le texte ne peut plus
  être trouvé est marquée comme orpheline.
- Pendant que **Masquer toutes les notes personnelles ouvertes** est activé, le bouton Notes le signale.

Le badge Notes personnelles d’un fichier sur la carte, et **Notes personnelles** dans le menu
de sa ligne, ouvrent la carte du fichier avec ses notes déjà sorties. Les notes d’un dossier s’ouvrent dans
une carte de note à elles. Dans une carte de note, chaque note est précédée de sa ligne ;
cliquez sur cet en-tête pour ouvrir le fichier à cet endroit.

## Modifications récentes et responsables

⋯ → **Afficher les modifications récentes** réchauffe chaque ligne selon la fréquence de ses modifications au cours des
90 derniers jours, avec une barre de chaleur le long du pied de la ligne. Survolez une ligne pour voir combien de
commits l’ont touchée et qui l’a modifiée en dernier. L’option est désactivée par défaut.

- Les fusions sont exclues, et un très long historique n’est lu que jusqu’à une limite, pour que
  la carte reste rapide ; un fichier renommé ou déplacé garde son historique.
- Un dossier n’est jamais plus chaud que le dossier qui le contient.
- Un clone superficiel ne compte que l’historique qu’il contient, si bien qu’un clone d’un seul commit
  n’affiche aucune chaleur.
- Quand il n’y a rien à afficher (un clone superficiel, pas d’historique Git, aucun commit dans
  la période) ou que seuls les commits les plus récents ont été lus, activer l’option le signale
  dans la ligne d’état de la carte.

Si le projet a un fichier `CODEOWNERS` (dans `.github/`, à la racine, dans `docs/` ou
`.gitlab/`, avec les sections GitLab et leurs responsables par défaut) ou des fichiers
`OWNERS` à la Kubernetes, l’infobulle de chaque ligne indique qui en est responsable, et qui la relit quand un
fichier `OWNERS` nomme des relecteurs. Un dossier dont le fichier `OWNERS` ne nomme que des relecteurs
les affiche comme relecteurs, et ses responsables viennent du dossier parent le plus proche qui
nomme des approbateurs. Les équipes et les alias s’affichent tels que le fichier les écrit : tout est
lu depuis les fichiers du projet lui-même, sans réseau, et un fichier de responsables modifié est
relu.

La carte [Vue d’ensemble du projet](/docs/project-map#project-overview) ajoute les deux : **Les plus modifiés (90
jours)** liste les dossiers où se fait l’essentiel du travail, en comptant les commits sur
les fichiers propres à chaque dossier et en excluant les dossiers générés, vendorisés et ignorés,
et **Responsables** liste qui est responsable du projet et de ses dossiers de premier niveau. La
ligne d’état d’une carte se termine par la dernière modification de son fichier ou de sa déclaration ; dans un clone
superficiel, une modification plus ancienne que l’historique du clone se lit *avant l'historique de ce clone
superficiel*.

**Historique de la déclaration**, dans le sous-menu **Git** ▸ d’une carte de déclaration ou le menu d’une
ligne Structure (`projectMap.declarationHistory`), ouvre une carte à côté
qui liste chaque commit ayant modifié cette méthode, cette classe ou ce champ, du plus récent
au plus ancien, avec le nombre de commits et d’auteurs et qui l’a ajouté.

- Sous la liste, **Modifications** montre ce que le commit choisi y a changé, et
  **Blame** montre qui a modifié en dernier chacune de ses lignes.
- `Enter` ou un double-clic (ou **Ouvrir le commit**) ouvre le diff du commit pour le
  fichier dans l’éditeur.
- Les lignes pas encore commitées n’ont pas d’historique, et la carte le signale.

## Revoir les modifications

⋯ → **Revoir les modifications** (`projectMap.reviewChanges`), ou **Afficher les modifications**
(`projectMap.changes`) sur un fichier ou un dossier modifié, ouvre la carte **Modifications** :
chaque fichier modifié par rapport à HEAD sous le dossier de la carte, y compris les fichiers non suivis, avec
les lignes que chacun ajoute et retire, et en dessous le diff du fichier choisi, ses
lignes numérotées comme dans l’ancien et le nouveau fichier et les mots que change une ligne modifiée
marqués.

- `F7` / `Shift+F7`, les flèches, ou les touches Modification suivante / précédente de votre jeu de raccourcis
  (`git.nextChange`, `git.previousChange`) tapées sur la carte parcourent les
  blocs de modifications de tous les fichiers.
- `Enter` sur une ligne ouvre la carte de ce fichier à cet endroit, `Ctrl+Enter` (**Ouvrir dans
  l'éditeur**) l’éditeur, et **Comparer avec HEAD** le
  [diff](/docs/diff-merge#diff-viewer) côte à côte.
- La carte suit l’état Git à mesure que vous enregistrez et commitez ; **Actualiser** interroge de nouveau
  Git.

**Revoir une branche.** Le menu **Par rapport à** de la carte choisit ce à quoi l’arbre de travail
est comparé : *Modifications non validées (par rapport à HEAD)*, *Cette branche, depuis qu'elle a
quitté* la branche par défaut, ou *Depuis qu'elle a quitté une autre branche*. Les deux derniers montrent
tout ce que votre branche modifie, commité ou non, comme le fait une pull request. Les
fichiers modifiés de la branche reçoivent une bande sur la carte, et les dossiers qui les contiennent une bande
atténuée, avec une infobulle qui le dit. **Comparer avec la base** ouvre le
diff de l’éditeur d’un fichier par rapport au commit où la branche est partie.

## Dépendances et métriques du code

**Dépendances**, dans le menu d’un dossier ou d’un fichier source sur la carte ou dans le menu d’une carte
de code, et ⋯ → **Dépendances du projet**, ouvrent une carte qui montre ce qu’un
fichier ou un dossier utilise du projet et ce qui l’utilise.

- **Autour** le dessine au milieu, ce qui l’utilise à gauche et ce qu’il utilise
  à droite, **Fichiers** une boîte par fichier ou **Dossiers** une boîte par dossier,
  avec ce qui se trouve des deux côtés marqué **⇄**.
- Pour un dossier, **Dedans** montre comment ses parties s’utilisent entre elles sous forme de matrice
  ordonnée de façon à faire ressortir les cycles.
- Appuyez sur n’importe quoi (une boîte ou une cellule) pour lister les lignes d’import qui en sont la cause, et
  appuyez sur une ligne pour l’ouvrir ; `Enter` déplace la carte sur un fichier ou un dossier, et
  `Backspace` revient en arrière.

La carte lit les imports des fichiers en Java, Kotlin, Groovy, Scala, C#, PHP,
Python, JavaScript, TypeScript, Go, Rust, C, C++, Ruby et Dart, sans
build ni serveur de langage.

⋯ → **Afficher les dépendances de la sélection**
(`projectMap.toggleDependencyOverlay`) teinte les lignes que le fichier ou le
dossier sélectionné utilise (violet), les lignes qui l’utilisent (olive) et les lignes des deux côtés
(ambre), dossiers compris, si bien qu’un dossier replié montre quand même que quelque chose en
lui est concerné. L’infobulle indique de quel côté se trouve une ligne, et la ligne d’état
combien de fichiers dans chaque sens. Elle lit les mêmes imports que la carte Dépendances et
est mémorisée par espace de travail.

**Métriques du code**, dans le menu d’un dossier sur la carte, ou ⋯ → **Métriques du code
du projet**, ouvre une carte qui liste les fichiers du dossier (**Fichiers**) ou ses
sous-dossiers additionnés (**Parties**), avec leurs lignes de **Code** et de
**Commentaires**, leur **Complexité** (points de décision : `if`, boucles, `case`,
`catch`, `&&` et `||`, `?:`) et leurs **Modifications**, les commits des 90 derniers
jours.

- **Point chaud** note le code à la fois complexe et souvent modifié, 100 pour le
  plus chaud, et les plus chauds viennent en premier ; sans historique Git, ce sont les plus complexes
  qui viennent en premier.
- Toutes les colonnes se trient. Le résumé donne les totaux du dossier et son code par
  langage.
- `Enter` ouvre la carte d’un fichier ou regarde dans un sous-dossier, et `Backspace` revient
  en arrière.

## Vues de travail

Une vue de travail est une vue de la carte à laquelle vous pouvez revenir.

- **En enregistrer une.** Choisissez ⋯ → **Vues de travail** ▸ **Enregistrer la vue actuelle sous…** et donnez-lui
  un nom. Elle garde les dossiers ouverts, la ligne sélectionnée, le zoom et le déplacement, et
  les cartes ouvertes avec leurs colonnes Structure, leurs épingles, leur curseur et leur position de défilement,
  ainsi que les réponses demandées depuis elles (références, appelants et le reste, avec leurs
  liens et leur liste **+N de plus**), qui reviennent sans interroger de nouveau le serveur
  de langage. Enregistrer sous un nom déjà utilisé remplace cette vue.
- **La réafficher.** Choisissez la vue dans le même menu. Elle revient comme le ferait un
  redémarrage : la recherche est effacée, un parcours en cours se termine, les cartes que vous
  avez ouvertes se ferment, et les dossiers et les cartes de la vue reviennent au zoom
  et au déplacement que vous avez enregistrés. Tout ce qui a été supprimé entre-temps est écarté.
- **Supprimer** ▸ en retire une.

### Plusieurs vues de travail à la fois

- **Ajouter à la carte** ▸ *vue* (ou **Carte du projet : Ajouter un ensemble de travail à la carte**) ouvre les
  cartes d’une vue à côté des cartes que vous avez ouvertes, sans rien fermer, sous forme de
  **groupe** : ses cartes se placent dans un contour léger de la couleur du groupe, avec une
  puce qui le nomme en haut à gauche. Ajoutez une autre vue et elle arrive comme un groupe à
  elle. Seul le nombre de cartes que permet **Cartes ouvertes au plus** s’ouvre ; aucune des vôtres
  ne se ferme pour elles, et la ligne d’état indique combien ont été laissées de côté.
- **Déplacez un groupe** en faisant glisser sa puce, ou avec `Alt` et les touches fléchées
  pendant que la puce a le clavier.
- **Le menu de la puce** (cliquez dessus, ou son menu contextuel) : **Enregistrer le groupe** enregistre les
  cartes du groupe comme la vue de travail de son nom (quand une vue de travail de ce
  nom, quelle que soit la casse, montre déjà autre chose, il demande avant de la
  remplacer), **Ranger le groupe** écarte ses cartes
  les unes des autres, **Fermer le groupe** les ferme (les cartes épinglées restent), **Dissoudre le groupe**
  garde les cartes et retire le contour, et **Couleur** ▸ choisit l’une des six
  couleurs.
- **Les cartes rejoignent leur groupe.** Une carte que vous ouvrez depuis une carte d’un groupe — Aller à la
  définition, appelants, références — rejoint le groupe de cette carte. Le menu
  **Carte** ▸ d’une carte propose **Déplacer dans un groupe…** (un groupe de la carte, ou un nouveau que vous
  nommez) et **Retirer du groupe**.
- **Rassembler les cartes** garde chaque groupe ensemble, sur une rangée à lui.
- Les groupes, leurs couleurs et leurs cartes reviennent après un redémarrage.

Les vues de travail sont conservées par espace de travail, et le menu ne liste que les vues du
dossier qu’affiche la carte. Elles nécessitent un dossier local.

## Parcours

Un parcours est une visite guidée du code. Il est conservé dans le dossier
`.editora/map-trails/` du projet, si bien que l’équipe peut le commiter et que tout le monde a la
même visite.

- **Créer un parcours.** Choisissez ⋯ → **Parcours** ▸ **Nouveau parcours…** et donnez-lui un nom.
  Ouvrez ensuite une carte sur le code que vous voulez montrer et choisissez **Ajouter cette carte comme
  étape**, depuis le menu de la carte ou depuis ⋯ → **Parcours**. Écrivez une note pour l’étape,
  ou laissez-la vide. Une étape garde le fichier de la carte et ses lignes : la déclaration d’une carte
  de déclaration, sinon les lignes que vous avez sélectionnées, sinon les lignes visibles.
- **Le lire.** Choisissez ⋯ → **Parcours** ▸ **Lire** et le nom du parcours. Une barre en
  haut de la carte affiche *Étape 3 sur 9* et le titre de l’étape, avec **‹ ›** pour
  avancer ou reculer, ou `Ctrl+Right` / `Ctrl+Left` (`⌘` sur macOS) depuis la carte, la barre
  ou une note. Les commandes de la palette *Carte du projet : Étape suivante du parcours*
  (`projectMap.trailNext`), *Étape précédente du parcours* (`projectMap.trailPrevious`)
  et *Fermer le parcours* (`projectMap.trailClose`) font la même chose et peuvent être associées à des
  touches.
- **Chaque étape** ouvre sa carte aux lignes de l’étape, avec votre note collée à
  côté ; une carte que vous épinglez pendant une étape reste ouverte quand la visite continue. Si vous
  fermez la carte de l’étape, le titre de la barre indique *(carte fermée)* et cliquer dessus
  réaffiche l’étape.
- **Le terminer** avec le **×** de la barre, ou `Escape` sur la carte ou dans la barre. La
  visite se termine avant qu’aucune carte ne se ferme, et laisse la dernière carte ouverte.
- **Le modifier.** **Modifier** dans la barre ou dans ⋯ → **Parcours** ouvre les
  étapes du parcours dans une carte par-dessus la carte du projet. **Monter** et **Descendre** (`Alt+Up` /
  `Alt+Down`), **Retirer** (`Delete`), **Renommer…** et **Note…** modifient une étape ;
  **Lire à partir d’ici** (`Enter`, ou un double-clic) lance la visite à cette étape, et
  **Renommer le parcours…** renomme le parcours. Chaque modification est enregistrée aussitôt, sauf si
  le fichier a changé sur le disque entre-temps (un pull, par exemple) : l’éditeur affiche alors le
  parcours tel qu’il est maintenant et n’enregistre rien.

### Fichiers de parcours

- Une nouvelle étape va au parcours que vous avez créé, lu ou modifié en dernier ; s’il n’y en a encore aucun,
  Editora demande d’abord le nom d’un nouveau parcours.
- Un fichier de parcours peut être nommé ou renommé à la main.
- Une étape dont le fichier a disparu, ou dont les lignes dépassent la fin de son fichier, le signale
  dans la ligne d’état.
- Un fichier de parcours illisible est listé avec la raison et laissé tel quel,
  et un fichier écrit par un Editora plus récent, ou avec plus de 200 étapes ou des champs
  qu’Editora ne connaît pas, se lit mais ne peut pas être modifié.
- Les parcours nécessitent un dossier local.

## Grands dossiers

- **Un projet local.** Une colonne liste **tout son dossier**, jusqu’à 50 000
  entrées, si bien que vous pouvez faire défiler un dossier de milliers de fichiers de haut en bas.
  Les dossiers complets listent au plus 60 000 lignes à eux tous ; au-delà, un dossier se termine
  par **+N de plus…**.
- **Un [projet SSH](/docs/remote).** Une colonne affiche jusqu’à **300 lignes** d’un
  dossier et se termine par une ligne **+N de plus…** qui charge les 300 suivantes ; une fois
  celles-ci chargées, la sélection continue à la première nouvelle ligne.
- L’en-tête d’une colonne indique *affichées/total* chaque fois qu’un filtre ou une limite masque des
  lignes, et son propre filtre cherche dans tout le dossier, pas seulement dans les lignes déjà
  chargées.

La carte dans son ensemble affiche au plus **1 200 lignes** ; un long dossier en compte l’équivalent
d’un écran, si bien qu’il n’évince pas les autres colonnes. La colonne que vous
lisez garde ses lignes quand d’autres colonnes s’ouvrent.

- Quand la limite est atteinte, la ligne d’état le signale, et un dossier qui ne
  tient pas reste ouvert avec une ligne **Non chargé** jusqu’à ce que vous fermiez une colonne ; quand
  il n’y a pas d’autre colonne à fermer, tapez dans le filtre du long dossier pour trouver
  le reste.
- Un dossier vide ou illisible ouvre une colonne qui le signale (un dossier illisible
  aussi dans la ligne d’état).
- Un dossier sur un montage lent ou bloqué affiche **Ne répond pas** au lieu de
  bloquer la carte ; la carte ne l’attend plus.

La carte ne relit un dossier que lorsqu’il a changé. Ouvrir un fichier depuis la
carte ou passer d’une fenêtre d’Editora à l’autre ne relit pas vos dossiers, et
revenir d’un autre programme ne fait que vérifier lesquels ont changé. Sur un projet
SSH, la liste d’un dossier est réutilisée pendant 30 secondes.

Les fichiers sont triés dans l’ordre naturel (`note-2` avant `note-10`) ici et dans l’arborescence
du projet. Un dossier dont les noms sont tous des empreintes (un corpus de fuzzing, un cache, un magasin
d’objets) est trié dans l’ordre simple des caractères, pour que vous puissiez y chercher un préfixe d’empreinte.

## Gestion des fichiers

La carte agit sur **une ligne à la fois** : son menu contextuel, `F2` et `Delete` agissent sur
le fichier ou le dossier sélectionné, avec les actions Nouveau, Renommer, Supprimer et déplacer de l’arborescence.
Renommer vers un nom déjà pris le signale, et un renommage qui ne change que la casse
fonctionne sur les disques insensibles à la casse. La sélection multiple et le glisser-déplacer se trouvent dans
l’[arborescence du projet](/docs/workspace#projects), pas dans la carte. Les cartes d’aperçu et de note suivent un
fichier que vous renommez ou déplacez dans Editora.

## Imprimer et exporter la carte

**Imprimer…** et **PDF…** dans le menu d’options, ou *Carte du projet : Imprimer…*
(`projectMap.print`) et *Carte du projet : Exporter en PDF…*
(`projectMap.exportPdf`), produisent **toute la carte**, pas seulement la partie à l’écran,
avec le sens, les filtres, les branches ouvertes et les positions des colonnes actuels. Les colonnes
sont claires quel que soit le thème.

- Les cartes d’aperçu, de note et Vue d’ensemble ouvertes, ce qui y est collé et leurs
  connecteurs sont imprimés là où ils se trouvent sur la carte, tels qu’ils apparaissent à l’écran ;
  les pages s’agrandissent pour inclure une carte au-delà des colonnes.
- Une carte plus large que haute va sur une page en paysage.
- Une carte légèrement trop grande pour une page est un peu réduite, avec des étiquettes d’au moins
  6 pt ; une plus grande est répartie sur plusieurs pages, et la
  barre d’état indique combien. Une impression ou un PDF fait au plus 40 pages : une carte
  plus grande est réduite pour y tenir, et la barre d’état le signale.
- Un long dossier est produit sous la forme de ses 300 premières lignes et d’une ligne **+N de plus**, pas
  de chaque fichier.
- Le PDF est consultable : chaque nom y est du texte, si bien que la recherche, la
  sélection et la copie d’un lecteur PDF l’atteignent.

L’aperçu avant impression et la boîte de dialogue d’enregistrement s’ouvrent par-dessus la fenêtre de la carte. Voir
[Impression et export PDF](/docs/print-pdf) pour l’aperçu et la boîte de dialogue d’enregistrement.

⋯ → **Exporter** ▸ enregistre la carte sous forme d’image :

- **PNG…** enregistre toute la carte, y compris les parties hors de vue, telle qu’elle apparaît au
  zoom actuel et au double de sa taille, avec les cartes et leurs connecteurs mais sans la barre de zoom ni
  la vue d’ensemble. Une très grande carte est enregistrée plus petite, jusqu’à 8 192 pixels de côté.
- **SVG…** enregistre toute la carte, disposée comme l’impression et le PDF la disposent, avec chaque
  nom sous forme de texte que vous pouvez chercher et copier. Elle laisse de côté les cartes ouvertes.

La boîte de dialogue d’enregistrement s’ouvre par-dessus la fenêtre de la carte dans le dossier du projet, et la
ligne d’état indique où le fichier est allé.
