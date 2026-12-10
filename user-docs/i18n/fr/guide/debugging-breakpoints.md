---
title: Points d’arrêt
description: "Points d’arrêt de ligne, conditionnels, logpoints, temporaires, déclenchés, dans la lambda, en ligne, de méthode, de champ et d’exception, et leur gestion, leur regroupement et leur partage."
source: c3e0b7b9a38c
---

Fait partie de [Débogage](/docs/debugging), qui démarre une session, décrit la fenêtre Débogage et liste toutes les commandes du débogueur.

Les points d’arrêt se trouvent dans une bande de la gouttière tout à gauche et sont enregistrés par projet. Cliquez
sur la bande pour en poser ou en retirer un ; chaque sorte ci-dessous a sa propre commande et son propre symbole.

## Modifier le point d’arrêt

**Modifier le point d’arrêt** (`debug.editBreakpoint`, `C-c C-d e` dans le jeu de raccourcis Emacs,
aussi dans le menu contextuel d’un point d’arrêt) est un formulaire avec une **condition**, un **nombre de passages**, un **message
de journal** (qui le transforme en [logpoint](#logpoints) qui journalise et ne suspend jamais), un
interrupteur **Activé**, **Supprimer une fois atteint**, qui en fait un
[point d’arrêt temporaire](#temporary-breakpoints), **Enregistrer et continuer**,
qui en fait un [point d’arrêt d’enregistrement](#recording-breakpoints), **Attendre**,
qui en fait un [point d’arrêt déclenché](#triggered-breakpoints),
**Groupe**, qui le place dans un [groupe](#breakpoint-groups), et trois
[filtres](#breakpoint-filters) qui le limitent à certains threads, à certains appelants ou à un seul
objet. Son titre nomme le fichier et la ligne, comme *Modifier le point d’arrêt
— Main.java:27*, et le code de la ligne s’affiche au-dessus des champs, car
le formulaire peut recouvrir cette ligne. Le nombre de passages ne le fait s’arrêter qu’à ce passage : `5`
s’arrête au cinquième. Python accepte aussi des formes comme `>= 3` ou `% 2` ; les autres
débogueurs n’acceptent qu’un nombre, et l’indication du champ dit lequel. Un point d’arrêt
avec une condition ou un nombre de passages est dessiné comme conditionnel. Les points d’arrêt des fichiers
fermés sont aussi respectés.

![Le formulaire Modifier le point d’arrêt pour la ligne 50 de Shelf.java par-dessus l’éditeur : le code de la ligne au-dessus des champs, un champ Condition où est tapé item.price() > 1.0, un Message de journal vide, un champ Nombre de passages dont l’indication dit Chaque passage, ou un nombre : 5 s’arrête au cinquième, Activé coché, Supprimer une fois atteint, et les boutons Annuler et OK](/screenshots/docs/edit-breakpoint.png "Modifier le point d’arrêt : une condition, un nombre de passages, ou un message de journal qui le transforme en logpoint.")

## Points d’arrêt déplacés et non vérifiés

Le débogueur peut poser un point d’arrêt sur une autre ligne que celle que vous avez choisie : en
Python, un point d’arrêt sur une ligne vide ou de commentaire va sur une ligne de code voisine.
Le point d’arrêt se déplace alors sur cette ligne, et la barre d’état le signale. Si cette ligne
a déjà un point d’arrêt, celui qui a été déplacé est supprimé et celui qui s’y trouvait déjà,
avec sa condition, est conservé.

Pendant qu’une session tourne, un point d’arrêt que le débogueur n’a **pas vérifié** (son code
n’est pas encore chargé, ou la ligne n’a pas de code) est dessiné comme un anneau creux, avec
l’explication du débogueur au survol. Chaque point d’arrêt est creux du début de
la session jusqu’à la réponse du débogueur, et les marqueurs redeviennent normaux quand
la session se termine.

## Gérer les points d’arrêt

Le symbole d’un point d’arrêt montre sa sorte par sa forme autant que par sa couleur : un point pour un
point d’arrêt simple, un losange pour un logpoint, deux barres « = » pour un point d’arrêt avec
une condition ou un nombre de passages, un « 1 » pour un
[point d’arrêt temporaire](#temporary-breakpoints), un λ pour un
[point d’arrêt dans la lambda](#lambda-breakpoints), violet avec un anneau pour un
[point d’arrêt d’enregistrement](#recording-breakpoints), un sablier pour un
[point d’arrêt déclenché](#triggered-breakpoints), et gris pour un point d’arrêt désactivé. Les
[points d’arrêt de méthode et points de surveillance de champ](#method-breakpoints-and-field-watchpoints) Java
ont leurs propres marques sur la ligne de leur membre.
Son survol nomme la condition, le message de journal, le nombre de passages et le groupe, et indique s’il est
désactivé, supprimé une fois atteint, enregistré dans l’historique de débogage, ou s’il attend un autre
point d’arrêt. Un nombre de
passages s’arrête à ce passage en Java aussi : `3` s’arrête la troisième fois que la ligne s’exécute.

Faites un clic droit sur un symbole pour **Modifier le point d’arrêt…**, **Activer le point d’arrêt** ou
**Désactiver le point d’arrêt**, **Supprimer le point d’arrêt**, **Ajouter un point d’arrêt déclenché…**,
**Déplacer le point d’arrêt dans un groupe…** et **Points d’arrêt…** ; sur une ligne qui commence une
lambda ou, en JavaScript et TypeScript, une fonction, le menu propose aussi
**S’arrêter sur la ligne** et **S’arrêter dans la lambda n** (voir
[Points d’arrêt dans les lambdas](#lambda-breakpoints)). Le menu contextuel de l’éditeur a un
sous-menu **Points d’arrêt** avec toutes les actions de point d’arrêt pour la ligne : Activer/désactiver
le point d’arrêt, Activer/désactiver un point d’arrêt temporaire, Activer/désactiver un point d’arrêt d’enregistrement, Activer/désactiver
un point d’arrêt dans la lambda sur une ligne qui commence une lambda, Ajouter un logpoint, Ajouter un point d’arrêt
déclenché, Modifier le point d’arrêt, Déplacer le point d’arrêt dans un groupe, Activer / désactiver le
point d’arrêt, puis Points d’arrêt… et Rendre les points d’arrêt muets. Quand le programme est
en pause, le menu de l’éditeur propose aussi Exécuter jusqu’au curseur,
[Forcer l’exécution jusqu’au curseur](/docs/debugging-values#force-run-to-cursor), Afficher la valeur au curseur,
[Évaluer une expression](/docs/debugging-values#the-evaluate-window) et Ajouter aux espions.

Cliquez sur la bande de la gouttière pour activer ou désactiver un point d’arrêt ; Shift+clic pour ajouter un
[logpoint](#logpoints). Un point d’arrêt ne peut pas être posé sur une ligne vide ou sur une ligne qui ne contient qu’un
commentaire ; la barre d’état le signale. En retirer un est toujours possible. Une ligne qui ne contient
qu’une `}` fermante accepte un point d’arrêt.

Retirer un point d’arrêt que vous avez configuré ne demande rien : un point d’arrêt avec une condition, un message
de journal, un nombre de passages, un groupe ou un filtre, un point d’arrêt de méthode ou un point de surveillance
de champ avec une condition, ou un
[point d’arrêt d’exception par type](#exception-breakpoints-by-type). La barre d’état
indique qu’il a été retiré, et
[**Édition : Annuler la dernière suppression**](/docs/undo-history#undo-last-removal)
(`edit.undoRemoval`, dans le menu Édition ; sans touche tant que vous ne lui en donnez pas) remet le
dernier tel qu’il était, avec sa condition, son groupe et ses filtres. Elle fait de même
pour un [espion](/docs/debugging-values#watches) et une [valeur épinglée](/docs/debugging-values#pinned-values). Quand le point d’arrêt
ne peut pas revenir à sa place (le fichier a été fermé, la ligne contient autre chose,
ou un nouveau point d’arrêt s’y trouve), elle le signale et ne change rien. Un point d’arrêt
simple n’est pas mémorisé : un clic le repose.

**Débogage : Points d’arrêt…** (`C-c C-d l` ; Ctrl+Shift+F8 dans le jeu de raccourcis IntelliJ,
⇧⌘F8 sous macOS) liste tous les points d’arrêt. Chaque ligne a le symbole de la gouttière pour sa sorte, son fichier,
sa ligne et son code, et en dessous ce qu’il fait (sa condition ou son message de journal) et
son dossier, relatif au projet (aucun pour un fichier à la racine du projet), ou avec
votre dossier personnel abrégé en `~`. Sans points d’arrêt, la liste dit comment en poser
un. Un point d’arrêt qui en attend un autre dit lequel, comme *Attend que
shelf.js:12 soit atteint*, et un point d’arrêt dans un [groupe](#breakpoint-groups) le nomme, comme
*Groupe : checkout*. Tapez pour filtrer la liste, par fichier, code ou nom de groupe ; Enter va
au point d’arrêt sélectionné, Alt+E l’active ou le désactive, Alt+D le supprime,
Alt+G active ou désactive tout son groupe, et Alt+M les rend tous muets. Ces touches sont
propres à la liste dans tous les jeux de raccourcis : dans Emacs, Alt+G ne lance pas ici les touches de
déplacement `M-g`. Les
[points d’arrêt de méthode et points de surveillance de champ](#method-breakpoints-and-field-watchpoints) Java
sont listés après les points d’arrêt de ligne.

**Débogage : Rendre les points d’arrêt muets** (`C-c C-d m`) désactive tous les points d’arrêt sans
les retirer, jusqu’à ce que vous relanciez la commande. Elle empêche aussi les points d’arrêt sur exceptions
d’arrêter le programme ; vos choix pour les exceptions interceptées et non interceptées reviennent quand vous
la désactivez. Tant que les points d’arrêt sont muets, chaque symbole est estompé, le survol d’un symbole indique
qu’aucun d’eux n’arrête le programme, Rendre les points d’arrêt muets est coché dans
Exécuter ▸ Points d’arrêt, et la ligne d’état de la fenêtre Débogage indique « points d’arrêt muets ».
Editora conserve ce choix pour chaque projet : un projet muet l’est donc toujours
quand vous le rouvrez. **Débogage : Activer / désactiver le point d’arrêt** (`C-c C-d t`)
bascule le point d’arrêt de la ligne du curseur. Ces commandes se trouvent dans
**Exécuter ▸ Points d’arrêt**.

## Logpoints

Un logpoint journalise un message chaque fois que sa ligne s’exécute, et le programme continue
sans s’arrêter, comme un `print` que vous n’avez pas à ajouter au code puis à retirer
ensuite. IntelliJ IDEA les appelle des points d’arrêt non suspensifs avec un message de journal,
et VS Code des logpoints.

Pour en ajouter un en une seule étape, faites **Shift+clic** dans la gouttière des points d’arrêt sur la ligne,
comme dans IntelliJ, ou lancez **Débogage : Ajouter un logpoint…** (`debug.addLogpoint` ;
`C-c C-d g` dans le jeu de raccourcis Emacs) sur la ligne du curseur. Il se trouve aussi dans le sous-menu
**Points d’arrêt** du menu contextuel de l’éditeur et dans **Exécuter ▸ Points d’arrêt**. Un petit formulaire,
*Ajouter un logpoint* avec le fichier et la ligne dans son titre, ne demande que le
**message de journal**. Mettez une expression entre accolades pour inclure sa valeur :
`{item.name}: total = {total}`. Quand le programme est en pause, le champ complète
l’`{expression}` au curseur, comme le fait le formulaire complet
[Modifier le point d’arrêt](#edit-breakpoint).

![Le formulaire Ajouter un logpoint — shelf.js:13 par-dessus l’éditeur : le code de la ligne total += subtotal; au-dessus d’un champ Message de journal contenant {item.name}: total = {total}, une indication disant qu’il est journalisé chaque fois que la ligne s’exécute et que le programme n’est pas suspendu, et les boutons Annuler et OK](/screenshots/docs/debug-add-logpoint.png "Ajouter un logpoint ne demande que le message ; les accolades incluent une valeur.")

OK fait de la ligne un logpoint, dessiné comme un losange bleu, et la barre d’état indique
qu’il journalise et ne suspend jamais. OK est grisé tant que le message est vide : le
formulaire ne laisse donc jamais un point d’arrêt qui arrête le programme ; Annuler n’ajoute rien.
Sur une ligne qui a déjà un point d’arrêt, le formulaire s’ouvre avec son message
actuel, et OK ne change que le message : sa condition et son nombre de passages restent.
Une ligne sans code est refusée, comme pour un point d’arrêt. Un simple clic dans la
gouttière bascule toujours un point d’arrêt ordinaire.

Chaque fois que la ligne s’exécute, le message, avec les valeurs remplies, apparaît dans
la console de la fenêtre Débogage. Une condition ou un nombre de passages, réglé dans
**Modifier le point d’arrêt**, décide quelles exécutions de la ligne journalisent.

Un message peut aussi dire où il s’est exécuté, avec les jetons de tracepoint de Visual Studio :
`$FUNCTION` pour la fonction ou la méthode, `$CALLER` pour celle qui l’a appelée,
`$CALLSTACK` pour toute la pile d’appels (un cadre par ligne, sous le message),
et `$TID` et `$TNAME` pour l’identifiant et le nom du thread, comme dans
`total = {total} in $FUNCTION, called from $CALLER`. Aucun débogueur ne connaît ces
jetons : un logpoint qui en utilise un met donc brièvement le programme en pause à chaque passage
pendant qu’Editora écrit le message, puis le laisse continuer.

![Une session JavaScript en pause à la ligne 20 de shelf.js, le losange bleu du logpoint à la ligne 13, et la console de la fenêtre Débogage montrant quatre lignes journalisées : 'Pencil': total = 0, 'Notebook': total = 4.800000000000001, 'Stapler': total = 13.05 et 'Marker': total = 21.950000000000003](/screenshots/docs/debug-logpoint-console.png "Chaque passage dans la boucle journalise une ligne dans la console ; le programme ne s’y est jamais arrêté.")

Le débogueur JVM propre à Editora, qui débogue les scripts [Groovy](/docs/groovy#debugging),
[Kotlin](/docs/kotlin#debugging), [Clojure](/docs/clojure#debugging) et
[Scala](/docs/scala#debugging), ne prend pas encore en charge les logpoints : un
logpoint n’y est pas posé, et son survol dit pourquoi. netcoredbg, le débogueur C#, ne les journalise pas lui-même :
c’est donc Editora qui le fait. À chaque passage, le programme marque une brève pause, chaque `{expression}` est
évaluée là où il s’est arrêté, le message est écrit dans la console de débogage, et
le programme continue. L’éditeur n’est pas amené à la ligne, et l’arrêt n’est pas
conservé dans l’[historique de débogage](/docs/debugging-threads#debug-history).

## Points d’arrêt temporaires

Un point d’arrêt temporaire est supprimé dès que le programme s’y arrête : il n’arrête donc
le programme qu’une fois. **Débogage : Activer/désactiver un point d’arrêt temporaire**
(`C-c C-d 1` ; Ctrl+Alt+Shift+F8 dans le jeu de raccourcis IntelliJ, ⌥⇧⌘F8 sous macOS) agit
sur la ligne du curseur :

- sur une ligne sans point d’arrêt, il en ajoute un temporaire ;
- sur une ligne avec un point d’arrêt ordinaire, il rend ce point d’arrêt temporaire,
  en gardant sa condition et son nombre de passages ;
- sur une ligne avec un point d’arrêt temporaire, il le supprime.

La commande se trouve aussi dans **Exécuter ▸ Points d’arrêt** et dans le sous-menu **Points d’arrêt**
du menu contextuel de l’éditeur. Dans **Modifier le point d’arrêt**, **Supprimer une fois atteint** rend n’importe quel point d’arrêt
temporaire, ou le rend de nouveau ordinaire.

Le point d’un point d’arrêt temporaire porte un « 1 » (celui qui a une condition ou un nombre de passages
affiche plutôt les barres « = »), et son survol et sa ligne dans **Débogage : Points d’arrêt…**
indiquent *Supprimé une fois atteint*. Quand le programme s’y arrête, Editora le supprime, y compris
de la session en cours, et la barre d’état indique *Point d’arrêt temporaire de la ligne
N atteint et supprimé.* Un point d’arrêt temporaire avec une condition ou un nombre de passages n’est
supprimé que lorsqu’il arrête réellement le programme. Un logpoint n’arrête jamais le
programme : il n’est donc jamais supprimé.

## Points d’arrêt d’enregistrement

Un point d’arrêt d’enregistrement conserve un arrêt au lieu de rester arrêté. Chaque fois qu’il
est atteint, l’[historique de débogage](/docs/debugging-threads#debug-history) conserve cet arrêt, avec sa pile d’appels,
les valeurs locales du cadre arrêté, vos espions et les valeurs en ligne de la ligne,
et le programme continue aussitôt. L’éditeur ne saute pas à la ligne, et la
console de débogage note chacun sous la forme *Arrêt n enregistré :* suivi de l’endroit où il a eu lieu.
Ensuite, Précédent, Suivant et Afficher l’historique de la valeur lisent les arrêts enregistrés comme
n’importe quels autres : vous pouvez ainsi suivre l’évolution d’une valeur sur de nombreux passages d’une boucle
sans avancer pas à pas dans chacun. C’est ce que font les tracepoints de Visual Studio et
les points d’arrêt non suspensifs d’IntelliJ, avec les valeurs conservées au lieu d’être
journalisées.

**Débogage : Activer/désactiver un point d’arrêt d’enregistrement** (`debug.toggleRecordingBreakpoint`, dans
**Exécuter ▸ Points d’arrêt** et le sous-menu **Points d’arrêt** du menu contextuel de l’éditeur) agit
sur la ligne du curseur :

- sur une ligne sans point d’arrêt, il en ajoute un d’enregistrement ;
- sur une ligne avec un point d’arrêt ordinaire, il fait enregistrer ce point d’arrêt,
  en gardant sa condition et son nombre de passages ;
- sur une ligne avec un point d’arrêt d’enregistrement, il le supprime.

Dans **Modifier le point d’arrêt**, **Enregistrer et continuer** transforme n’importe quel point d’arrêt en
point d’arrêt d’enregistrement, ou l’inverse. Un point d’arrêt d’enregistrement est dessiné en violet avec un anneau,
et son survol indique *Enregistré dans l’historique de débogage ; le programme continue*. Une
condition ou un nombre de passages décide toujours quand il enregistre. Un logpoint n’arrête jamais
le programme : il n’enregistre donc rien.

Une session enregistre au plus 500 arrêts. Au-delà, un point d’arrêt d’enregistrement arrête
le programme comme le fait un point d’arrêt ordinaire, et la barre d’état dit pourquoi. Il
s’arrête aussi normalement quand l’historique de débogage est désactivé dans **Paramètres → Débogage →
Historique**, puisqu’il n’y a nulle part où conserver l’arrêt.

## Points d’arrêt déclenchés

Un point d’arrêt déclenché attend qu’un autre point d’arrêt soit atteint. Jusque-là, il
n’arrête pas le programme ; à partir de là, il s’arrête comme n’importe quel autre point d’arrêt,
pour le reste de cette session de débogage. À la session suivante, il attend de nouveau. Utilisez-en un
quand une ligne s’exécute souvent mais ne compte qu’après qu’autre chose s’est produit : un
point d’arrêt dans une boucle qui ne doit s’arrêter qu’une fois une requête particulière
arrivée, par exemple. C’est le triggered breakpoint de VS Code, le
*Disable until hitting the following breakpoint* d’IntelliJ IDEA et le *Only
enable when the following breakpoint is hit* de Visual Studio.

**Débogage : Ajouter un point d’arrêt déclenché…** (`debug.addTriggeredBreakpoint`) agit sur
la ligne du curseur. Il liste les autres points d’arrêt de ligne, avec leur fichier, leur ligne et
leur code ; choisissez celui à attendre. La ligne reçoit un point d’arrêt si elle n’en a pas,
et un point d’arrêt ordinaire garde sa condition et son nombre de passages. Le point d’arrêt qu’il attend
déjà est coché, et le choisir de nouveau fait s’arrêter le point d’arrêt
normalement. La liste omet tout point d’arrêt qui attend, directement ou par
d’autres, celui-ci : deux points d’arrêt ne s’attendent donc jamais l’un l’autre. Sans
autre point d’arrêt à attendre, la barre d’état dit de poser d’abord celui-là. La
commande se trouve dans la palette, dans **Exécuter ▸ Points d’arrêt**, dans le sous-menu **Points d’arrêt**
du menu contextuel de l’éditeur et dans le menu de gouttière d’un point d’arrêt. Dans **Modifier le
point d’arrêt**, le champ **Attendre** fait la même chose ; choisissez *Aucun autre
point d’arrêt* pour ne plus attendre.

![shelf.js avec des points d’arrêt aux lignes 12 et 13 et, à la ligne 21, un point d’arrêt portant un sablier ; par-dessus l’éditeur, la liste Débogage : Ajouter un point d’arrêt déclenché… pour la ligne 21 avec shelf.js:12 const subtotal = item.price * item.qty; coché et shelf.js:13 total += subtotal; en dessous](/screenshots/docs/debug-triggered-breakpoint.png "Un point d’arrêt déclenché à la ligne 21 attend celui de la ligne 12.")

Un point d’arrêt déclenché porte un sablier sur son point, et son survol indique
*Attend que shelf.js:12 soit atteint*. Pendant qu’une session tourne et que son déclencheur n’a pas
été atteint, il est dessiné creux et son survol indique *En attente : shelf.js:12 n’a pas encore
été atteint dans cette session*. Quand le déclencheur arrête le programme, la barre d’état
et la console de débogage le signalent, comme *shelf.js:12 a été atteint : le point d’arrêt qui
l’attend arrête désormais*. Un [point d’arrêt d’enregistrement](#recording-breakpoints) peut
aussi être un déclencheur : il enregistre l’arrêt et laisse s’arrêter les points d’arrêt en attente.

L’attente est gérée par Editora, pas par le débogueur : les points d’arrêt déclenchés
fonctionnent donc avec tous les débogueurs qu’Editora exécute, et dans des fichiers qui ne sont pas ouverts. Ils sont
enregistrés avec les points d’arrêt du projet, et le lien tient quand vous modifiez le fichier
et que les lignes se déplacent. Si vous supprimez le point d’arrêt qu’il attend, un point d’arrêt
déclenché devient un point d’arrêt ordinaire et s’arrête aussitôt. Seuls les points d’arrêt de ligne peuvent
être des déclencheurs ; un [point d’arrêt de méthode ou un point de surveillance
de champ](#method-breakpoints-and-field-watchpoints) ne le peut pas.

## Filtres de points d’arrêt

Un point d’arrêt sur une ligne par laquelle passent de nombreux threads ou appelants peut ne s’arrêter
que pour ceux qui vous intéressent, comme le font les filtres de points d’arrêt d’IntelliJ IDEA.
[Modifier le point d’arrêt](#edit-breakpoint) a trois champs pour cela :

- **Seulement dans les threads :** s’arrête seulement dans les threads dont le nom correspond, comme
  `worker-*`.
- **Seulement si appelé depuis :** s’arrête seulement quand la fonction qui a appelé celle-ci
  correspond, comme `OrderService.save`.
- **Seulement sur l’objet marqué :** s’arrête seulement quand `this` (`self` en Python, Ruby
  et Rust, `$this` en PHP) est l’objet auquel vous avez donné cette étiquette avec
  [Marquer l’objet](/docs/debugging-values#marking-objects).

Les motifs sont séparés par des virgules, `*` et `?` sont des jokers, `!` devant un
motif l’exclut, et la casse est ignorée : `worker-*, !worker-0` désigne tous les
workers sauf le premier. Un point d’arrêt avec des filtres est dessiné comme conditionnel, et
son survol et la liste des points d’arrêt les nomment, comme *Seulement dans les threads :
`worker-*`*.

Les filtres sont vérifiés par Editora, pas par le débogueur : ils fonctionnent donc avec
tous les langages. À chaque passage, Editora regarde le thread, l’appelant et
l’objet, et quand l’un d’eux ne correspond pas, laisse le programme continuer sans afficher
l’arrêt. Le [nombre de passages](#edit-breakpoint) et le
[message de journal](#logpoints) d’un point d’arrêt filtré ne comptent que les passages qui franchissent les filtres.

Pour vous arrêter sur un seul objet, marquez-le au premier arrêt du point d’arrêt : tant qu’aucun objet
ne porte l’étiquette, le filtre d’instance laisse passer chaque passage, et dès qu’un objet
la porte, les arrêts suivants sont ceux de cet objet.

## Groupes de points d’arrêt

Les points d’arrêt peuvent être placés dans des groupes nommés, comme dans IntelliJ IDEA, et un groupe entier
activé ou désactivé d’un coup : les points d’arrêt d’un bogue, ou d’une partie du
programme, peuvent rester posés pendant que vous travaillez sur autre chose.

**Débogage : Déplacer le point d’arrêt dans un groupe…** (`debug.moveBreakpointToGroup`) demande
le groupe du point d’arrêt de la ligne du curseur : choisissez l’un des groupes existants,
tapez un nouveau nom, ou laissez vide pour aucun. La commande se trouve dans **Exécuter ▸ Points d’arrêt**, dans le
sous-menu **Points d’arrêt** du menu contextuel de l’éditeur et dans le menu de gouttière d’un point d’arrêt. Sur
une ligne sans point d’arrêt, la barre d’état le signale. Dans **Modifier le point d’arrêt**,
le champ **Groupe** fait la même chose.

**Débogage : Activer/désactiver un groupe de points d’arrêt…** (`debug.toggleBreakpointGroup`)
liste les groupes, chacun avec son nombre de points d’arrêt, coché (✓) quand tous
sont activés et marqué – quand seuls certains le sont. Choisir un groupe active tous ses
points d’arrêt, ou les désactive tous quand ils sont déjà tous activés. Une session en cours en est
informée aussitôt. Les points d’arrêt des fichiers qui ne sont pas ouverts suivent aussi, de même que
les points d’arrêt de méthode et les points de surveillance de champ entrés dans un groupe depuis
[un fichier importé](#exporting-and-importing-breakpoints).

Dans **Débogage : Points d’arrêt…**, chaque ligne nomme son groupe, taper le nom d’un groupe
liste ses points d’arrêt, et Alt+G active ou désactive le groupe de la ligne sélectionnée.

![La liste Points d’arrêt par-dessus shelf.js : shelf.js:12 et shelf.js:13, creux, marqués Désactivé · Groupe : checkout, et shelf.js:21 marqué Attend que shelf.js:12 soit atteint · Groupe : report ; la ligne des touches se termine par Alt+G groupe oui/non et Alt+M tous muets](/screenshots/docs/debug-breakpoint-groups.png "La liste Points d’arrêt avec le groupe checkout désactivé.")

## Exporter et importer des points d’arrêt

**Débogage : Exporter les points d’arrêt…** (`debug.exportBreakpoints`) écrit vos
points d’arrêt dans un fichier que vous pouvez conserver, ou partager avec un collègue, comme le fait
l’Export Breakpoints de Visual Studio. Quand certains points d’arrêt sont dans des groupes, la commande demande d’abord
s’il faut les écrire tous ou ceux d’un seul groupe. Le fichier conserve pour chaque
point d’arrêt sa condition, son message de journal, son nombre de passages, ses lambdas, s’il enregistre ou
est supprimé une fois atteint, son groupe, et le point d’arrêt qu’il attend, ainsi que
les points d’arrêt de méthode et les points de surveillance de champ. Les fichiers situés dans le projet sont écrits
relativement à celui-ci : le fichier fonctionne donc dans une autre copie du projet. Le code d’une
ligne d’un [fichier chiffré](/docs/encrypted-files) en est exclu.

**Débogage : Importer des points d’arrêt…** (`debug.importBreakpoints`) repose les points d’arrêt
d’un tel fichier. Chacun va sur la ligne où se trouve son code aujourd’hui : les modifications
faites depuis l’export ne le placent donc pas sur la mauvaise ligne. Une ligne qui a déjà un
point d’arrêt garde le sien, et les points d’arrêt des fichiers absents sont
ignorés. La barre d’état les compte, comme *5 points d’arrêt importés ; 1 déjà
posés, 0 dans des fichiers introuvables.* Une session en cours reçoit aussitôt les points d’arrêt importés,
dans les fichiers ouverts comme dans les fichiers fermés. Un fichier qui n’est pas un fichier de points d’arrêt
Editora, ou un fichier écrit par une version plus récente d’Editora, est refusé, et rien n’est importé.

Les deux commandes se trouvent dans **Exécuter ▸ Points d’arrêt** et dans la palette.

## Points d’arrêt dans les lambdas

En Java, un point d’arrêt de ligne s’arrête une fois, quand sa ligne s’exécute, et jamais à l’intérieur d’une
lambda de cette ligne. Sur `items.forEach(x -> System.out.println(x));`, il
s’arrête avant l’appel de `forEach`, et non chaque fois que le corps de la lambda s’exécute, car le corps
s’exécute plus tard, comme du code à part entière. Un point d’arrêt dans la lambda s’y arrête. En JavaScript
et TypeScript, il en va de même pour les fonctions fléchées et les expressions de fonction :
sur `items.filter((item) => item.price < 1)`, un point d’arrêt dans la lambda s’arrête dans
`item.price < 1` une fois pour chaque élément.

**Débogage : Activer/désactiver un point d’arrêt dans la lambda** (`debug.toggleLambdaBreakpoint`) pose un
point d’arrêt qui s’arrête dans la lambda où se trouve le curseur, ou dans la première de
la ligne du curseur, chaque fois que son corps s’exécute, avec les paramètres de la lambda dans
Variables. Ses touches sont Shift+F9 (⇧F9 sous macOS) dans les jeux de raccourcis VS Code, CUA et Sublime
Text et `C-c C-d S-l` dans le jeu Emacs. La commande se trouve dans
**Exécuter ▸ Points d’arrêt**, et dans le sous-menu **Points d’arrêt** du menu contextuel de l’éditeur sur
une ligne qui commence une lambda.

- Sur une ligne sans point d’arrêt, elle en ajoute un qui ne s’arrête que dans cette lambda.
- Sur une ligne avec un point d’arrêt, elle ajoute cette lambda aux endroits où il s’arrête.
- Sur une lambda où le point d’arrêt s’arrête déjà, elle retire la lambda, et
  supprime le point d’arrêt quand il ne s’arrête nulle part ailleurs.

La barre d’état dit lequel, comme *Point d’arrêt dans la lambda 1 de la ligne 12.* Sur une
ligne qui ne commence aucune lambda, elle le signale, et dans les autres langages elle indique que les points d’arrêt
dans les lambdas sont pour les fichiers Java, JavaScript et TypeScript.

Faites un clic droit sur le point d’un point d’arrêt, sur une ligne avec des lambdas, pour choisir où il
s’arrête, dans n’importe quelle combinaison : **S’arrêter sur la ligne** (**Débogage : Activer ou désactiver S’arrêter sur la
ligne**, `debug.toggleStopOnLine`, sur la ligne du curseur), et **S’arrêter dans la lambda 1**,
**S’arrêter dans la lambda 2**… pour chaque lambda que la ligne commence, numérotées depuis la gauche,
chacune suivie du début de sa lambda.
Au moins une reste cochée : sans lambda cochée, le point d’arrêt s’arrête de nouveau
sur la ligne.

![Shelf.java avec un point d’arrêt à la ligne 56, .filter(item -> item.price() < 1.0), son point portant un λ, et le menu contextuel du point : Modifier le point d’arrêt…, Désactiver le point d’arrêt, Supprimer le point d’arrêt, S’arrêter sur la ligne non coché, S’arrêter dans la lambda 1 : item -> item.price() < 1.0) coché, et Points d’arrêt…](/screenshots/docs/debug-lambda-breakpoint.png "Un point d’arrêt dans la lambda : le λ sur son point, et le menu qui choisit où il s’arrête.")

Un tel point d’arrêt porte un λ sur son point, et son survol indique *S’arrête aussi dans la
lambda 1* ou *S’arrête seulement dans la lambda 1*. Il garde sa condition, son nombre de passages et
son message de journal pour chaque endroit où il s’arrête, et est enregistré avec les points d’arrêt
du projet. Les lambdas sont repérées par leur numéro sur la ligne : modifier le début
de la ligne ne les fait donc pas perdre ; quand la ligne n’a plus cette lambda, le
point d’arrêt s’arrête plutôt sur la ligne.

En JavaScript et TypeScript, les lambdas d’une ligne sont ses fonctions fléchées
(y compris les `async` et celles qui ont un type de retour TypeScript, comme
`async (id): Promise<Item> => …`) et les expressions `function`
qui ne commencent pas la ligne, comme un callback passé sous la forme
`function (item) { … }`. Une déclaration de fonction qui commence sa ligne n’a pas besoin de
point d’arrêt dans la lambda : un point d’arrêt de ligne à cet endroit s’y arrête déjà. Les flèches à l’intérieur
des chaînes, des littéraux de gabarit et des commentaires ne comptent pas. Le point d’arrêt s’arrête là où
commence le corps de la fonction : l’expression après `=>`, ou la première instruction
entre ses accolades.

Java, JavaScript et TypeScript ont des points d’arrêt dans les lambdas. Les autres langages
de la JVM et les autres débogueurs utilisent des points d’arrêt de ligne.

## Points d’arrêt en ligne

Un point d’arrêt de ligne s’arrête là où sa ligne commence. Sur `load(); render(items);`, il
s’arrête avant que `load()` s’exécute. Un point d’arrêt en ligne s’arrête plutôt à une position plus loin dans
la ligne : avant `render(items)`, une fois que `load()` s’est exécuté.

**Débogage : Basculer le point d’arrêt en ligne** (`debug.toggleInlineBreakpoint`) en pose un
au curseur. La commande se trouve dans le sous-menu **Points d’arrêt** du menu contextuel de l’éditeur dans
les fichiers Java, JavaScript et TypeScript, et dans la palette de commandes ; elle n’a pas de
touche à elle. L’endroit où il va dépend du débogueur :

- **Pendant un débogage avec le débogueur JavaScript, ou avec le débogueur Java sur une
  ligne qui a déjà un point d’arrêt,** Editora demande au débogueur où la
  ligne peut s’arrêter. Le point d’arrêt va à la dernière de ces positions située au curseur ou
  avant lui.
- **En JavaScript et TypeScript sans débogueur en cours,** il va au
  début du mot au curseur. Le débogueur le déplace à l’endroit le plus proche
  où il peut s’arrêter quand la session démarre.
- **En Java, avec le curseur dans une lambda,** c’est un
  [point d’arrêt dans la lambda](#lambda-breakpoints) dans cette lambda.
- **Les autres langages** nécessitent un débogueur en cours qui indique où ses lignes peuvent
  s’arrêter. Le débogueur de Python et ceux de Rust/C/C++ (CodeLLDB, GDB) n’indiquent pas
  de colonnes : c’est donc pour JavaScript, TypeScript et Java pour l’instant.

Sur une ligne sans point d’arrêt, la commande en ajoute un qui ne s’arrête qu’à cet endroit. Sur une ligne
avec un point d’arrêt, elle ajoute cette position aux endroits où il s’arrête. Relancée à la même
position, elle retire la position, et supprime le point d’arrêt quand il ne
s’arrête nulle part ailleurs. La barre d’état dit lequel, comme
*Point d’arrêt en ligne à la ligne 12, colonne 9.*

Chaque position affiche un petit point rouge dans le code, gris quand le point d’arrêt est
désactivé. Le point du point d’arrêt dans la gouttière porte le λ des points d’arrêt dans les lambdas,
et son survol indique *S’arrête aussi à la colonne 9* ou *S’arrête seulement à la colonne 9*.
Les positions sont enregistrées avec les points d’arrêt du projet. Elles suivent la frappe sur
leur ligne ; une position située après un saut de ligne que vous tapez ou supprimez à cet endroit est
abandonnée.

## Points d’arrêt de méthode et points de surveillance de champ

En Java, un point d’arrêt peut porter sur une méthode ou un champ plutôt que sur une ligne.

**Débogage : Activer/désactiver un point d’arrêt de méthode** (`debug.toggleMethodBreakpoint`,
`C-c C-d S-m`) arrête le programme à l’entrée dans la méthode où se trouve le curseur,
avant que son corps s’exécute. Il couvre toutes les surcharges de ce nom dans cette classe, mais
pas la méthode d’une sous-classe. **Débogage : Activer/désactiver un point de surveillance de champ**
(`debug.toggleFieldWatchpoint`, `C-c C-d S-w`) arrête le programme quand le
champ déclaré sur la ligne du curseur est affecté, dans n’importe quelle instance de la classe.
Relancez l’une ou l’autre sur la même méthode ou le même champ pour le retirer ; la barre d’état indique
ce qui a été ajouté ou retiré. Les deux se trouvent dans **Exécuter ▸ Points d’arrêt**. Le jeu de raccourcis
IntelliJ IDEA n’a pas de touches pour elles.

Hors d’une méthode ou d’un champ, elles en demandent un par son nom : la classe, `#`, et le
membre, comme `com.example.Order#total` ou `com.example.Order#count`. Le
champ de saisie s’ouvre avec la classe du curseur déjà remplie. Une classe imbriquée s’écrit avec
`$`, comme dans `com.example.Order$Line#price`. `com.example.Order::total` et
`com.example.Order.total()` sont lus de la même façon.

Quand le programme est en pause, **S’arrêter quand la valeur change** dans le menu contextuel de l’arbre
Variables (`debug.watchSelectedField`) pose un point de surveillance de champ sur le champ qu’affiche une ligne, comme
un champ de `this` ou d’un objet que vous avez déplié. Une variable locale ne peut pas être
surveillée, et la barre d’état le signale.

Les points d’arrêt de méthode et les points de surveillance de champ sont enregistrés par projet avec les points d’arrêt
de ligne, et chaque session Java les reçoit. **Débogage : Points d’arrêt…** les liste
après les points d’arrêt de ligne, comme *Point d’arrêt de méthode* ou *Point de surveillance de champ,
s’arrête sur : affectation*. Là, Alt+E en active ou désactive un, Alt+D le supprime,
et Enter ouvre la méthode ou le champ, trouvé par le serveur de langage Java.
**Rendre les points d’arrêt muets** les rend muets avec les autres, et
[Forcer l’exécution jusqu’au curseur](/docs/debugging-values#force-run-to-cursor) les dépasse. Quand l’un d’eux arrête le programme,
la ligne d’état de la fenêtre Débogage indique *Suspendu à l’entrée dans une méthode* ou
*Suspendu sur un accès à un champ*.

Chacun est marqué dans la gouttière sur la ligne de déclaration de son membre, dans un fichier
Java ouvert : un point avec une flèche qui y entre pour un point d’arrêt de méthode, sur la ligne de
chaque surcharge où il s’arrête, et un point avec un œil pour un point de surveillance de champ. Une
marque est dorée quand le point d’arrêt a une condition ou un nombre de passages, grise quand il
est désactivé, et estompée tant que les points d’arrêt sont muets. Survolez-la pour voir ce que c’est,
comme le nom de la méthode et *Point d’arrêt de méthode* ; cliquez dessus pour la retirer.
Faites un clic droit dessus pour **Désactiver le point d’arrêt** ou **Activer le point d’arrêt**,
**Supprimer le point d’arrêt de méthode** ou **Supprimer le point de surveillance de champ**, et
**Points d’arrêt…**. Au clavier, **Débogage : Activer ou désactiver les points d’arrêt de méthode
de la ligne** (`debug.toggleMarkedMembersEnabled`) et **Débogage : Supprimer les points d’arrêt
de méthode de la ligne** (`debug.removeMarkedMembers`) agissent sur les marques de
la ligne du curseur. La marque suit son membre pendant que vous modifiez le code. Quand une ligne a aussi un
point d’arrêt de ligne, la gouttière affiche le point d’arrêt de ligne, et un clic sur une
ligne non marquée pose toujours un point d’arrêt de ligne.

![Shelf.java avec la marque d’un point de surveillance de champ, un point avec un œil, à côté de la ligne 13, private final List\<Item\> items;, et la marque d’un point d’arrêt de méthode, un point avec une flèche qui y entre, à côté de la ligne 39, Receipt checkout(int limit) {](/screenshots/docs/debug-member-marks.png "Un point de surveillance de champ marqué sur son champ et un point d’arrêt de méthode sur sa méthode.")

Les marques sont placées d’après le plan du fichier fourni par le serveur de langage Java : sans
lui, il n’y en a donc aucune ; les points d’arrêt arrêtent toujours le programme. Seul le
débogueur Java a des points d’arrêt de méthode et des points de surveillance de champ.

## Points d’arrêt sur exceptions

**Débogage : Points d’arrêt sur exceptions** (`debug.toggleExceptionBreakpoints`) liste
les filtres d’exceptions du débogueur pour le langage de la session en cours (ou
celui du fichier actif, quand aucune session ne tourne). Une coche marque ceux qui sont
activés ; en choisir un l’active ou le désactive, y compris pendant une session.

| Langage | Filtres | Activés au départ |
| --- | --- | --- |
| Python | Exceptions levées, Exceptions non interceptées, Exceptions non interceptées dans votre code | Exceptions non interceptées |
| Java | Exceptions interceptées, Exceptions non interceptées | aucun |
| JavaScript | Exceptions interceptées, Exceptions non interceptées | aucun |
| Groovy, Kotlin, Clojure, Scala | Exceptions interceptées, Exceptions non interceptées | Exceptions non interceptées |
| Rust | Rust: on panic | Rust: on panic |
| C et C++ (CodeLLDB) | C++: on throw, C++: on catch | C++: on throw |
| C# | C#: user-unhandled exceptions, C#: all exceptions | C#: user-unhandled exceptions |
| Ruby | Ruby: any raised exception, Ruby: RuntimeError | aucun |
| PHP | PHP : exceptions, erreurs, avertissements, notices, dépréciations, tout | aucun |
| Dart et Flutter | Toutes les exceptions, Exceptions non interceptées | Exceptions non interceptées |
| JavaScript dans Firefox | Toutes les exceptions, Exceptions non interceptées, Debugger Statements | Debugger Statements |

Go n’en a aucun à choisir : Delve s’arrête de lui-même sur un panic. Le débogueur de Lua s’arrête
aussi de lui-même sur une erreur non interceptée. Elixir et PowerShell n’en ont aucun, et Bash
n’a pas d’exceptions.

### Conditions des filtres d’exceptions

Certains débogueurs acceptent une condition sur leurs propres filtres d’exceptions : les
Exceptions interceptées et non interceptées du débogueur JavaScript, par exemple.
**Débogage : Condition de filtre d’exceptions…** (`debug.exceptionFilterCondition`)
propose les filtres du débogueur de la session en cours qui en acceptent une et demande
la condition, que le débogueur vérifie quand une exception est levée : il
ne s’arrête que si la condition est vraie. Ce qu’une condition peut nommer dépend du
débogueur ; le débogueur JavaScript appelle l’exception `error`, comme dans
`error.name === "TypeError"` ou `error.message.includes("timeout")`. Le champ de saisie
indique ce que le débogueur en a dit à Editora. Donner une condition à un filtre
désactivé active le filtre ; une condition vide l’efface. La liste des points d’arrêt sur exceptions
affiche la condition de chaque filtre après son nom, et les
conditions sont conservées avec le projet.

Ce n’est pas la condition d’un
[point d’arrêt d’exception par type](#exception-breakpoints-by-type), qu’Editora
évalue dans le cadre qui a levé l’exception, pour tous les débogueurs. Une condition de filtre est
celle du débogueur : seuls les débogueurs qui en proposent une en ont donc, et ce n’est qu’une fois
qu’une session a démarré qu’Editora peut savoir lesquels de ses filtres en acceptent une.

**Débogage : Arrêter sur les exceptions interceptées** s’arrête partout où une exception est levée,
même une exception que le programme intercepte. **Débogage : Arrêter sur les exceptions non interceptées** s’arrête sur
une exception que rien n’intercepte. Les deux se trouvent dans Exécuter ▸ Points d’arrêt, cochés quand ils sont actifs,
et dans le menu du bouton ⚠ de la barre d’outils de la fenêtre Débogage. Tant que l’un d’eux est
actif, le ⚠ est dessiné dans la couleur d’accentuation, et son infobulle indique lesquels sont actifs.
Ils agissent sur le langage de la session en cours, ou sinon sur celui du fichier actif, et
Editora conserve votre choix pour chaque projet. Pour ne vous arrêter que sur certaines classes d’exceptions
Java, listez-les, séparées par des virgules, dans **Points d’arrêt d’exception : seulement ces classes**
sur la carte Java de **Paramètres → Débogage** (par exemple
java.lang.IllegalStateException). Laissé vide, les deux s’arrêtent sur toute exception.

À un arrêt sur exception, la ligne qui a levé l’exception est dessinée en rouge, la
[carte d’exception](#exception-card) s’ouvre en dessous, et le type et le
message de l’exception forment la première ligne de Variables.

Une session démarre avec les filtres que son débogueur active par défaut : un
programme Python s’arrête donc là où une exception non interceptée est levée, avec le
type et le message de l’exception dans la fenêtre Débogage et la barre d’état. En
Python, `sys.exit()` avec un code non nul compte aussi comme une exception non interceptée ;
Continuer termine alors le programme. Editora conserve votre choix pour chaque langage et
chaque projet.

## Points d’arrêt d’exception par type

Pour ne vous arrêter que sur certaines exceptions, nommez leur type, comme le font les points d’arrêt
d’exception d’IntelliJ IDEA. **Débogage : Ajouter un point d’arrêt d’exception…**
(`debug.addExceptionBreakpoint`, aussi dans **Exécuter ▸ Points d’arrêt**) ouvre un formulaire
avec :

- **Type d’exception** : un type, ou des motifs séparés par des virgules. `*` et `?` sont des
  jokers et `!` devant un motif l’exclut : `java.io.*`, `*Error`
  et `!InterruptedException` fonctionnent donc tous. Un motif correspond au type complet ou à sa
  dernière partie : `KeyError` correspond donc au `KeyError` de Python. Vide signifie n’importe quel type.
- **Langage** : le langage dont il concerne les exceptions.
- **Condition** (facultative) : une expression évaluée là où l’exception a été
  levée. `KeyError` avec `order.id == 42` s’arrête sur l’erreur de cette seule commande et
  laisse passer les autres.
- **Activé**.

Quand le programme est arrêté sur une exception, le formulaire propose le type de cette
exception. Les sous-classes ne correspondent pas d’elles-mêmes : nommez-les, ou utilisez un motif
comme `*IOException`.

Le programme ne s’arrête alors que sur une exception qui correspond ; les autres passent.
Une exception que rien n’intercepte arrête toujours le programme, et tant que **Arrêter sur les exceptions
interceptées** est actif, chaque exception l’arrête comme avant. Si la condition ne peut pas être
évaluée, le programme s’arrête et la barre d’état dit pourquoi.

Les points d’arrêt d’exception sont listés dans **Débogage : Points d’arrêt sur exceptions**, après
les filtres propres au débogueur. Choisissez-en un pour le modifier, le désactiver ou le supprimer.
Ils sont conservés par projet, avec les autres points d’arrêt, et fonctionnent avec tous les
langages dont le débogueur s’arrête sur les exceptions.

## Carte d’exception

Quand le programme s’arrête sur une exception, une carte s’ouvre sous la ligne qui l’a
levée, une fois par arrêt. Son titre indique de quelle sorte d’arrêt il s’agit :

- **Exception non interceptée**, en rouge, pour une exception que rien n’intercepte ;
- **Exception (interceptée)** pour une exception que le programme intercepte ;
- **Exception** quand le débogueur ne précise pas laquelle. Le débogueur Java le
  précise.

Sous le titre figurent le type de l’exception et son message. Quand le débogueur
les envoie, la carte liste aussi les exceptions qui l’ont causée, chacune sur une
ligne **Causée par**, et la trace de pile. Les débogueurs Python et JavaScript
les envoient ; le débogueur Java n’envoie que le type et le message.

- **Copier** copie le type, le message, les causes et la trace de pile ; tout
  comme **Débogage : Copier l’exception** (`debug.copyException`).
- **Ne pas s’arrêter sur les exceptions interceptées** apparaît sur une exception interceptée tant que
  **Arrêter sur les exceptions interceptées** est actif, et le désactive : le programme ne
  s’arrête plus sur les exceptions qu’il intercepte.

La carte ne prend jamais le focus : la frappe reste donc dans l’éditeur. Esc dans l’éditeur,
le ✕ de la carte ou un clic n’importe où ailleurs la ferme, de même que Continuer, un pas,
le choix d’un autre cadre dans la pile d’appels, ou la fin de la session. Elle suit sa
ligne quand vous faites défiler, et se ferme quand la ligne sort de l’écran.

**Débogage : Afficher l’exception** (`debug.showException`, dans **Exécuter ▸ Débogueur** quand
le programme est en pause) rouvre la carte. Si un autre cadre est affiché, elle revient
d’abord au cadre qui a levé l’exception. Quand le programme ne s’est pas arrêté sur une
exception, la barre d’état le signale.
