---
title: Pas à pas et inspection des valeurs
description: "Avancer pas à pas, exécuter jusqu’au curseur et revenir en arrière ; l’arbre Variables, les espions, l’évaluation d’expressions et les façons d’afficher une valeur."
source: 6388f083492c
---

Fait partie de [Débogage](/docs/debugging), qui démarre une session, décrit la fenêtre Débogage et liste toutes les commandes du débogueur.

## Pas à pas

« Passer par-dessus », « Entrer » et « Sortir » font avancer le programme d’une ligne à la fois, Continuer
l’exécute jusqu’au point d’arrêt suivant, et Pause l’arrête là où il est ; leurs touches sont
dans [Commandes et menus](/docs/debugging#commands-and-menus).

### Forcer l’exécution jusqu’au curseur

**Exécuter jusqu’au curseur** (`debug.runToCursor`) exécute le programme jusqu’à la ligne du curseur
et s’y arrête, sauf si un point d’arrêt en chemin l’arrête avant.
**Forcer l’exécution jusqu’au curseur** (`debug.forceRunToCursor`) exécute jusqu’à la ligne du curseur comme Exécuter jusqu’au curseur, mais aucun
point d’arrêt ni point de journalisation en chemin ne l’arrête, dans aucun fichier. Les points d’arrêt sur exceptions
arrêtent toujours le programme. Les points d’arrêt reviennent à l’arrêt suivant, où qu’il
soit : la ligne du curseur, une exception ou Pause. Ses touches sont `C-c C-d S-u` dans
le clavier Emacs et Ctrl+Alt+F9 (⌥⌘F9 sur macOS) dans le clavier IntelliJ IDEA ;
elle est aussi dans **Exécuter ▸ Pas à pas** et, pendant que le programme est en pause, dans le
menu contextuel de l’éditeur.

Pendant que le programme est en pause, pointer sur un numéro de ligne le transforme en flèche,
et son infobulle nomme la ligne : cliquez dessus pour exécuter jusqu’à cette ligne, comme le fait Exécuter jusqu’au curseur,
ou faites Shift+clic pour y arriver en passant tous les points d’arrêt en chemin, comme le fait Forcer
l’exécution jusqu’au curseur.

### Aller à la ligne

**Aller à la ligne** déplace le programme vers une autre ligne sans exécuter le code
entre les deux. Il faut un débogueur qui sache le faire : debugpy de Python le sait. Les débogueurs Java
et JavaScript ne le savent pas, et Aller à la ligne indique alors que ce n’est pas pris en charge.

### Durée des pas

Après un pas ou Continuer, le temps pendant lequel le programme s’est exécuté avant de s’arrêter apparaît
en clair après la ligne où il s’est arrêté, comme le montrent les PerfTips de Visual Studio.
**Afficher la durée de chaque pas**, en haut de **Paramètres → Débogage** (activé par
défaut), le désactive.

### Ne pas entrer

**Ne pas entrer**, dans **Paramètres → Débogage**, liste le code que « Entrer »
passe par-dessus : un pas qui y aboutit en ressort aussitôt. Une entrée peut nommer :

- une classe ou un paquet : `com.shop.util.*`
- un module : `requests`
- une fonction : `fmt.*`, `std::*`
- un fichier : `**/vendor/**`

`*` représente n’importe quel texte. Chaque entrée vaut pour un langage ou pour tous les langages, et
a son propre interrupteur. **Ajouter…**, **Modifier…** et **Supprimer** modifient la liste.

Pour ajouter le code où vous êtes, faites un clic droit sur un cadre de la pile d’appels et choisissez
**Ne pas entrer ici…** (`debug.dontStepIntoFrame`, aussi dans
**Exécuter ▸ Pas à pas**). Il propose le code du cadre tel que son langage le nomme : la
classe en Java, le fichier en Python (ou le paquet npm en JavaScript), le
paquet en Go et en C#, ou l’espace de noms externe en C++ et en Rust.

Un point d’arrêt dans du code de la liste s’arrête toujours. Les débogueurs Java, Python et
JavaScript, et ceux des autres langages JVM, sautent ce code eux-mêmes ;
avec Go, Rust, C et C++ et les autres, Editora ressort quand un pas
y aboutit.

### Revenir en arrière

Dans une session qui peut exécuter le programme à rebours, la fenêtre Débogage a deux boutons
de plus : **Pas en arrière** (`debug.stepBack`) revient sur la dernière instruction, avec les
variables telles qu’elles étaient avant elle, et **Continuer en arrière**
(`debug.reverseContinue`) exécute à rebours jusqu’au point d’arrêt précédent, ou aussi loin
en arrière que le programme a été enregistré. Les deux sont aussi dans **Exécuter ▸ Pas à pas** et,
dans la fenêtre Débogage, sur les touches `b` et Shift+C. Contrairement à
l’[historique de débogage](/docs/debugging-threads#debug-history), qui affiche un arrêt tel qu’il était sans toucher
au programme, ceux-ci ramènent le programme lui-même en arrière, et vous pouvez de nouveau avancer
à partir de là.

Pour C et C++ débogués avec **GDB** (**Débogueur C et C++** sur la
[carte Rust, C et C++](/docs/c-cpp#debugging) de **Paramètres → Débogage**), activez
**Enregistrer l’exécution** (`debug.toggleRecording`, un bouton à bascule dans la fenêtre Débogage
et dans **Exécuter ▸ Pas à pas**) pendant que le programme est en pause. GDB enregistre le programme à partir de là, la ligne d’état
de la fenêtre Débogage indique *enregistrement*, et Pas en arrière et Continuer en arrière reviennent sur
ce qui s’est exécuté depuis. Relancez-le pour arrêter l’enregistrement. L’enregistrement ralentit beaucoup
le programme, donc activez-le juste avant la partie que vous voulez rejouer, pas
au début. L’enregistreur de GDB n’a besoin de rien d’installé, et il enregistre jusqu’à
200 000 instructions machine par défaut. Dans une session GDB, Pas en arrière et
Continuer en arrière sont présents dès le début, mais désactivés tant qu’Enregistrer l’exécution
n’est pas activé.

Un débogueur qui annonce savoir revenir en arrière par lui-même est utilisé tel quel : les boutons
apparaissent dans ses sessions, et Enregistrer l’exécution n’est pas nécessaire. Dans une session qui
ne peut pas exécuter à rebours, les commandes sont grisées dans la palette de commandes et disent
pourquoi.

## Inspecter les valeurs

La ligne où le programme est arrêté est ambre, avec une flèche dans la marge, et
elle défile pour être visible sous tout en-tête collant. Les valeurs en ligne n’apparaissent que sur
les lignes jusqu’à la ligne arrêtée. Quand le serveur de langage du fichier sait dire
quelles valeurs vont sur quelles lignes (les valeurs en ligne LSP, que le serveur C# de Roslyn
propose quand vous le choisissez comme serveur C# ; la plupart des serveurs ne le font pas encore),
Editora affiche les valeurs du serveur au lieu de sa propre estimation.
Les expressions qu’il nomme ne sont affichées que si leur évaluation ne peut pas modifier votre
programme. Survoler un nom affiche sa valeur une fois que la
souris s’immobilise ; les noms dans les commentaires et les chaînes sont ignorés. **Débogage : Afficher la valeur au
curseur** (`C-c C-d v`) fait la même chose au clavier.

Une valeur simple, comme un nombre, s’affiche sur une ligne. Un objet, un tableau ou une
collection s’affiche sous forme d’arbre qui s’ouvre avec son premier niveau déplié ; dépliez une
ligne pour voir ses champs ou ses éléments. Une `String` Java affiche tout son texte,
renvoyé à la ligne, sous une ligne qui donne sa longueur, avec un bouton **Copier la valeur**. Un
grand tableau arrive une page à la fois : sa dernière ligne est « Afficher N de plus… ». Faites un clic droit sur une
ligne pour **Copier la valeur**, **Ajouter aux espions** et **Épingler à la ligne**, qui
[épingle](#pinned-values) son expression à la ligne pour laquelle la fenêtre contextuelle s’est ouverte ; le
menu d’une valeur sur une ligne a Copier la valeur et Épingler à la ligne. La fenêtre contextuelle se ferme avec Esc ou quand la souris la quitte. Quand vous l’ouvrez
avec Afficher la valeur au curseur, le clavier la pilote tant qu’elle est ouverte :

| Touche | Action |
| --- | --- |
| Up / Down | Passer d’une ligne à l’autre |
| Right | Déplier la ligne |
| Left | Replier la ligne, ou aller à son parent |
| Enter | Déplier ou replier la ligne, ou charger la page suivante sur « Afficher N de plus… » |
| Shift+Enter | Ajouter l’expression de la ligne aux espions |
| Ctrl+C (⌘C sur macOS) | Copier la valeur de la ligne |
| Esc | Fermer la fenêtre contextuelle |

Toute autre touche ferme la fenêtre contextuelle et fait son action habituelle dans l’éditeur. Quand la
fenêtre contextuelle a été ouverte à la souris, n’importe quelle touche la ferme.

Les emoji et les autres caractères hors du plan multilingue de base s’affichent tels
qu’écrits dans les valeurs de chaînes Java : dans Variables, les espions, la fenêtre contextuelle de survol et
les valeurs en ligne. Une limite subsiste, due à un bogue du débogueur du serveur de langage
Java : une chaîne construite par une évaluation, comme `name + "!"`, et le
texte d’un résultat de `toString()` peuvent encore afficher ces caractères déformés.

Après un pas ou tout autre arrêt, une valeur dans Variables ou Espions qui a changé
depuis l’arrêt précédent est **mise en évidence** : sa ligne est teintée et la valeur est en
gras, en gardant ses couleurs. Chaque cadre est comparé à ce que ce même cadre
affichait à l’arrêt précédent, donc après être sorti d’un appel, les variables de l’appelant
sont comparées à ce qu’elles étaient avant l’appel. Une variable qui
n’existait pas avant, comme une variable tout juste déclarée, n’est pas mise en évidence, et une nouvelle
session démarre sans rien à comparer. Choisir un autre cadre puis revenir,
ou définir une valeur, conserve les mises en évidence de l’arrêt en cours.

### L’arbre Variables

Dans l’arbre Variables, le menu contextuel propose **Copier la valeur** (une chaîne est
copiée sans ses guillemets ni ses échappements), **Copier le nom**, **Copier comme expression**,
**Ajouter aux espions**, qui ajoute l’expression complète de la ligne, comme
`order.items`, **Définir la valeur…**, **Aller à la source du type**,
[Aller à l’index…](#long-lists-and-arrays) sur une longue liste ou un long tableau, en Java
[S’arrêter quand la valeur change](/docs/debugging-breakpoints#method-breakpoints-and-field-watchpoints) sur un
champ, [Marquer l’objet…](#marking-objects) sur un objet,
[Afficher comme](#viewing-a-string-as-json-xml-or-text) sur une chaîne, et **Afficher les
nombres en hexadécimal**. Ctrl+C (⌘C sur macOS) copie la valeur sélectionnée, et Delete supprime
l’[espion](#watches) ou le résultat d’évaluation sélectionné.

**Copier comme expression** copie ce qui donne la valeur dans le code arrêté, tel que
le débogueur lui-même le nomme : `items.get(0)` en Java ou `d['k']` en Python, plutôt
que `items[0]`. Ajouter aux espions, Définir la valeur et Afficher comme utilisent la même
expression. **Aller à la source du type** ouvre la classe qu’a réellement la valeur, qui
peut être une sous-classe du type de la variable, dans votre code ou dans celui du JDK ; c’est
proposé là où le serveur de langage du fichier sait trouver un type par son nom.

Chacune de ces lignes est aussi une commande qui agit sur la ligne sélectionnée, donc on peut
lui donner une touche sous Paramètres → Raccourcis clavier : **Débogage : Copier la valeur sélectionnée**
(`debug.copySelectedValue`), **Débogage : Copier le nom sélectionné**
(`debug.copySelectedName`), **Débogage : Copier la variable sélectionnée comme expression**
(`debug.copySelectedExpression`), **Débogage : Ajouter la sélection aux espions…**
(`debug.watchSelected`) et **Débogage : Aller à la source du type de la valeur sélectionnée**
(`debug.jumpToSelectedType`) ; les commandes des autres lignes sont nommées dans leurs
sections ci-dessous.

En Java, **Définir la valeur…** définit directement un nombre, un booléen, un caractère ou une String,
et une variable `Integer`, record ou enum en affectant ce que vous tapez comme
expression, par exemple `Color.RED`.

En Java, un objet dont la classe a son propre `toString()`, comme un record, une
enum ou une date, affiche ce texte après son type, par exemple
`Main$Point@17 "Point[x=3, y=4]"`, et se déplie toujours sur ses champs. Un nombre
encapsulé, comme un `Integer`, n’affiche que sa valeur : `42`. Une lambda se lit
`lambda@19`. Variables, les espions, les valeurs en ligne et la fenêtre contextuelle de survol affichent tous
les valeurs de cette façon. Une ligne de Variables affiche au plus 200 caractères d’une valeur ; Afficher
la valeur et Copier la valeur donnent le texte complet.

Chaque `toString()` est du code de votre propre programme, exécuté une fois par objet à chaque arrêt,
donc un arrêt leur accorde 1,5 seconde en tout. Une ligne dont le `toString()` n’a pas
répondu d’ici là affiche *(toString() pas encore chargé : cliquez pour charger)*, et se charge
quand vous cliquez dessus, appuyez sur Enter dessus ou la dépliez. Après Pause, les objets affichent
`Type@id` avec *(toString() indisponible après Pause)*. Tant qu’un `toString()`
n’est pas revenu, le débogueur ne traite aucune autre demande, et la barre d’état le
dit : attendez, ou appuyez sur Arrêter. **Afficher les valeurs toString()** sur la carte Java de
**Paramètres → Débogage** (activé par défaut) désactive ces appels : les objets affichent alors
`Type@id`, à partir de la session de débogage suivante.

### Automatiques

À chaque arrêt, la fin de la vue Variables a une liste **Automatiques**, comme Visual
Studio : ouvrez-la pour voir les valeurs des variables et des champs utilisés sur la
ligne où le programme s’est arrêté et sur la ligne précédente. Une fois ouverte, elle reste
ouverte d’un arrêt à l’autre. Elle fonctionne avec tous les débogueurs qu’Editora exécute.

### Valeurs de retour

Quand un pas quitte une fonction, Variables affiche ce que la fonction a renvoyé,
en tête des variables locales de l’appelant, sous la forme `(return) name`. Cela fonctionne en Python, et en
Kotlin, Groovy et Clojure sur le propre débogueur JVM d’Editora, pour la fonction dont vous
sortez. Le débogueur JavaScript affiche sa propre « Return value ».

### La pile d’appels

La liste des threads omet les threads de maintenance de la JVM elle-même et place le
thread arrêté en premier, marqué « (en pause) ». La [vue des threads](/docs/debugging-threads#threads-view)
affiche tous les threads à la fois. Une fois le programme terminé, la ligne d’état
conserve « Terminé avec le code N ».

Une pile profonde liste d’abord ses 50 cadres du sommet, puis une ligne comme
*… 250 cadres de plus (cliquer pour les afficher)* : la choisir liste les cadres en dessous,
jusqu’à 1 000 en tout. Les pas restent rapides dans une récursion profonde ou une pile de framework.

**Copier la pile d’appels**, dans le menu contextuel de la pile d’appels, copie toute la pile du
thread affiché sous forme de texte (les cadres pas encore listés sont d’abord récupérés), prête à coller dans un rapport de bogue ou une discussion.
Ctrl+C (⌘C sur macOS) dans la pile d’appels fait la même chose. Les cadres repliés en une seule
ligne sont copiés aussi. Le texte se lit comme une trace de pile Java : le nom du thread,
puis une ligne par cadre, le cadre du sommet en premier :

```text
Thread "main"
    at Main.total(Main.java:12)
    at Main.main(Main.java:5)
```

Un cadre sans fichier source est copié avec son nom seulement.

### Évaluer des expressions

Pendant que le programme est en pause, une expression peut être évaluée dans le cadre
sélectionné dans la pile d’appels, comme dans IntelliJ IDEA : dans le champ en haut de
Variables, dans une fenêtre Évaluer, ou avec Alt+clic dans l’éditeur. Une
expression peut appeler une méthode, comme `items.add(7)`, et l’appel s’exécute dans
votre programme. Après une évaluation, Variables, les espions et les valeurs en ligne sont
récupérés de nouveau, donc une affectation comme `count = 5` apparaît aussitôt. Une
expression qui lève une exception dit ce qu’elle a levé, par exemple *L’expression a levé
NullPointerException dans length()*.

Les expressions ne sont évaluées qu’à un arrêt. Pendant que vous regardez un arrêt précédent dans
l’[historique de débogage](/docs/debugging-threads#debug-history), les champs disent de revenir d’abord à l’arrêt
en cours. Un pas demandé pendant qu’une évaluation tourne est refusé, et la barre d’état
dit pourquoi.

#### Le champ d’évaluation dans Variables

Les Variables de la fenêtre Débogage commencent par un champ d’évaluation. Tapez une expression
et appuyez sur Enter : son résultat est la première ligne de l’arbre, et un objet, une liste
ou une map s’ouvre en dessous, une ligne par champ ou par élément. Ces lignes fonctionnent comme toute
autre ligne de Variables, avec **Définir la valeur…**, **Copier la valeur**, **Copier le nom** et
**Ajouter aux espions** dans leur menu contextuel. Le résultat reste jusqu’à ce que le
programme avance ; **Effacer le résultat**, dans le menu de la ligne du résultat, ou Delete dessus,
le supprime plus tôt (`debug.clearResult`).

Le bouton à côté du champ ajoute l’expression aux [espions](#watches), pour que vous
puissiez la suivre à chaque arrêt (`debug.watchEvaluated`). **Débogage : Aller au champ d’évaluation**
(`debug.focusEvaluate`) place le clavier dans le champ depuis n’importe où.

#### La fenêtre Évaluer

**Débogage : Évaluer une expression** (`debug.evaluate` : Alt+F8 dans le clavier IntelliJ IDEA,
`C-c C-d x` dans Emacs, et dans le menu contextuel de l’éditeur pendant que le
programme est en pause) ouvre une fenêtre **Évaluer**. Elle s’ouvre avec la sélection,
ou l’expression au curseur, prête à être évaluée ou remplacée par ce que vous tapez. La fenêtre
n’est pas modale : gardez-la à côté de l’éditeur pendant que vous avancez pas à pas, ou ouvrez-en plusieurs à
la fois, chacune avec sa propre expression.

Enter, ou le bouton **Évaluer**, affiche le résultat en dessous sous forme d’arbre, qui
s’ouvre comme celui de Variables, avec Copier la valeur, Copier le nom et Ajouter aux espions
sur ses lignes. Un échec affiche à sa place la raison donnée par le débogueur. La ligne
à côté des boutons, *Évalue dans …*, nomme le cadre dans lequel la fenêtre évalue,
avec sa ligne et son fichier. Pendant que le programme s’exécute, la ligne dit qu’il n’est pas en pause et Évaluer est
grisé. **Ajouter aux espions** ajoute l’expression aux espions, et le
bouton Historique à côté du champ (`debug.evaluateHistory`) liste vos dernières expressions ; choisissez-en une pour la remettre
dans le champ. Esc ou **Fermer** ferme la fenêtre. Une fois que le programme a
avancé, le dernier résultat reste lisible mais ne se déplie plus ; évaluez de nouveau pour le
nouvel arrêt.

Pour taper plutôt dans le champ d’évaluation de Variables, utilisez
[Aller au champ d’évaluation](#the-evaluate-field-in-variables).

#### Taper une expression

Le champ d’évaluation et le champ de la fenêtre Évaluer sont de petits éditeurs de code :

- Ils sont **colorés** dans le langage dans lequel le programme est arrêté.
- Ils acceptent les touches de déplacement et d’édition de votre **clavier**. Dans le clavier Emacs,
  ce sont `C-a` et `C-e`, `M-f` et `M-b`, `C-d`, `C-k`, `M-d`, `M-DEL`,
  `C-w`, `M-w` et `C-y`, et `C-/` pour annuler.
- L’**autocomplétion** liste ce que le débogueur peut compléter : appuyez sur Ctrl+Space, ou
  tapez `.` (voir plus bas).
- Ils partagent un même **historique**, conservé entre les sessions. Up et Down ramènent
  les expressions que vous avez évaluées avant ; dans Emacs, `C-p` et `C-n` le font aussi à la
  première et à la dernière ligne, de même que `M-p` et `M-n`.
- **Shift+Enter**, ou le bouton d’expansion à côté du champ, le transforme en fragment de code
  de plusieurs lignes, où Enter commence une nouvelle ligne et **Ctrl+Enter**
  évalue.

Java et JavaScript donnent la valeur d’un fragment : `int x = 2; return x * 3;` en
Java, ou `let x = 2; x * 3` en JavaScript, affiche 6. Python exécute un fragment mais
n’affiche aucune valeur ; évaluez une expression seule pour en voir une.

Pendant que le programme est en pause, l’**autocomplétion** fonctionne dans le
[champ d’évaluation](#the-evaluate-field-in-variables) au-dessus de Variables, la
[fenêtre Évaluer](#the-evaluate-window), le champ de saisie de la console de débogage, les
invites Ajouter un espion et Modifier l’espion, et la condition et le message de journal d’un point d’arrêt.
Appuyez sur Ctrl+Space, ou tapez `.`, pour lister ce que le débogueur peut compléter dans le
cadre arrêté. Continuez à taper pour réduire la liste, utilisez Up et Down pour vous y déplacer,
Enter ou Tab pour insérer l’élément sélectionné, et Esc pour la fermer. Dans un champ qui
évalue, Enter insère l’élément et n’évalue pas encore. Dans un message de journal, seule la partie `{expression}` au curseur est complétée.
Quand le programme n’est pas en pause, Ctrl+Space indique sous le champ que
l’autocomplétion a besoin d’une pause. La condition d’un point d’arrêt est complétée par rapport au
cadre où le programme est arrêté, pas par rapport à la ligne du point d’arrêt.

#### Évaluation rapide

Pendant que le programme est en pause, faites **Alt+clic** sur une expression dans l’éditeur pour
l’évaluer aussitôt. Cliquer sur un nom l’évalue avec les noms qui le précèdent, comme
le fait le survol : `order.total` pour le `total` de `order.total`, et `order`
seul pour `order`. Cliquer sur le nom d’une méthode inclut l’appel et ses
arguments, donc sur `get` dans `list.get(i + 1)` cela exécute `list.get(i + 1)`, ce que
le survol ne fait jamais. Alt+clic dans une sélection évalue plutôt la sélection.
La valeur s’affiche dans la même
fenêtre contextuelle qu’un [survol](#inspecting-values), sous forme d’arbre pour un objet, et une
expression qui échoue affiche la raison donnée par le débogueur. Contrairement au survol, l’évaluation
rapide exécute du code, donc un appel qu’elle évalue a ses effets. **Débogage : Évaluation
rapide au curseur** (`debug.quickEvaluate`) fait la même chose au clavier,
pour la sélection ou l’expression au curseur.

#### Délai maximal

Une expression qui appelle une fonction qui ne revient jamais, dans un espion, la
console de débogage ou un survol, bloquerait pour de bon le programme en pause. Avec GDB et
le débogueur de Python, l’appel est arrêté au bout d’un délai : le programme reste
en pause sur la même ligne, et l’expression suivante y est évaluée. Réglez-le
avec **Délai maximal** sous **Évaluation des expressions** dans
**Paramètres → Débogage** : 10 s par défaut, ou 5 s, 30 s, 60 s, 300 s, ou
**Celui de chaque débogueur**. Il s’applique à partir de la session suivante.

CodeLLDB arrête lui-même un tel appel dans un espion ou un survol. Les débogueurs Java,
JavaScript et Go n’ont pas de délai à régler : au bout de 30 secondes, Editora
cesse d’attendre et indique que le programme exécute toujours l’expression.

### Espions

Un espion est une expression évaluée à chaque arrêt et listée sous **Espions**
dans Variables. Ajoutez-en un avec **Ajouter aux espions** dans le menu d’une ligne de Variables, le
bouton à côté du [champ d’évaluation](#the-evaluate-field-in-variables), la
fenêtre Évaluer, le menu contextuel de l’éditeur pendant une pause (**Débogage : Ajouter
l’expression au curseur aux espions…**, `debug.addWatchAtCaret`), ou
*Débogage : Ajouter un espion* (`C-c C-d w`). Delete, ou **Débogage : Supprimer l’espion sélectionné**
(`debug.removeSelectedWatch`), supprime l’espion sélectionné, et
[Annuler la dernière suppression](/docs/undo-history#undo-last-removal) le remet à sa place, en pause
ou non. **Modifier l’espion…** (`debug.editSelectedWatch`) change son expression.

Le menu contextuel d’une ligne d’espion propose :

- **Suspendre l’espion** : l’espion reste listé, marqué *(suspendu)*, mais n’est pas
  évalué à chaque arrêt. Utilisez-le pour une expression lente ou dont vous
  n’avez besoin que de temps en temps. **Reprendre l’espion** l’évalue de nouveau à chaque arrêt.
  Un espion suspendu reste suspendu dans les sessions suivantes. Les deux sont
  `debug.pauseSelectedWatch`.
- **Évaluer une fois** (`debug.evaluateSelectedWatchOnce`), sur un espion suspendu
  pendant que le programme est en pause : l’évalue pour l’arrêt affiché, et il reste
  suspendu.
- **Définir la valeur…**, pendant que le programme est en pause et que l’espion a une valeur : donne
  une nouvelle valeur à l’expression de l’espion, comme une variable, un champ ou un
  élément. L’invite commence par la valeur actuelle, et chaque espion et chaque valeur
  affichés sont ensuite réévalués. Python et JavaScript définissent l’expression
  elle-même ; Java, Go et C et C++ définissent la variable que nomme l’espion, et Java
  évalue une affectation pour un champ comme `o.n`.
- **Supprimer tous les espions**, aussi sur l’en-tête Espions : supprime tous les espions.

### Valeurs épinglées

Une valeur épinglée est une expression conservée sur une ligne et affichée à la fin de cette
ligne à chaque arrêt, comme les DataTips épinglés de Visual Studio et les espions en ligne
d’IntelliJ, pour que vous puissiez la suivre à côté du code plutôt que dans Espions.

**Débogage : Épingler la valeur à la ligne** (`debug.pinValue`, dans **Exécuter ▸ Débogueur**) épingle la
sélection, ou l’expression au curseur, à la ligne du curseur. Sans l’une ni l’autre,
elle demande une expression. La relancer sur la même expression la désépingle.
**Épingler à la ligne** dans le menu contextuel de la [fenêtre contextuelle de valeur](#inspecting-values),
affiché sous la forme *Épingler `total` à la ligne 12*, épingle l’expression de la fenêtre contextuelle à la ligne pour laquelle elle
s’est ouverte (`debug.pinShownValue`). Une ligne contient au plus quatre valeurs épinglées. **Débogage : Désépingler les valeurs
de la ligne** (`debug.unpinLine`) supprime toutes les valeurs épinglées à la ligne du curseur. La
barre d’état indique ce qui a été épinglé ou désépinglé, et
[Annuler la dernière suppression](/docs/undo-history#undo-last-removal) remet une valeur, ou les
valeurs d’une ligne, que vous avez désépinglées.

À chaque arrêt, et quand vous choisissez un autre cadre, chaque valeur épinglée dans les
fichiers ouverts est évaluée dans le cadre sélectionné et peinte après les valeurs que
l’éditeur affiche de lui-même, dans la couleur d’information :

```
◆ total = 3  ·  items.size() = 2
```

Une valeur est coupée à 60 caractères. Une valeur qui ne peut pas être évaluée à cet endroit, comme une
variable hors de portée, affiche *unavailable:* et le message du débogueur. Les
valeurs sont effacées pendant que le programme s’exécute et quand la session se termine.

![Shelf.java en pause à la ligne 52 dans checkout, avec total, subtotal et item.name() épinglés à la ligne 54, l’accolade fermante de la boucle, qui affiche ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook", et la fenêtre Débogage en dessous avec la pile d’appels et Variables](/screenshots/docs/debug-pinned-values.png "Trois valeurs épinglées à une ligne, évaluées à l’arrêt.")

Les épingles sont conservées quand aucune session ne tourne, bien qu’elles ne s’affichent que lorsque le programme est
en pause. Elles suivent leur ligne quand vous modifiez au-dessus, sont enregistrées avec les
points d’arrêt du projet, et reviennent sur leur ligne quand le fichier se rouvre.

### Filtrer Variables

Le champ **Filtrer** à côté de l’en-tête Variables réduit chaque portée aux
variables dont le nom contient ce que vous tapez, sans tenir compte de la casse : `id` garde `id`,
`userId` et `ID_PREFIX`. Les lignes qui arrivent plus tard, comme la page suivante d’une
portée, sont filtrées à leur arrivée. Les espions ne sont jamais filtrés. Dans le champ, Esc
l’efface et Down passe dans l’arbre Variables.

### Longues listes et tableaux

Une liste ou un tableau s’ouvre par 100 éléments à la fois dans Variables et Espions ; la dernière
ligne affiche *Afficher N de plus… (M restants)*. Une fois ouverte une liste ou un tableau de plus de
100 éléments, son menu contextuel propose **Aller à l’index…**
(`debug.goToSelectedIndex`), qui demande
un index de 0 au dernier et affiche les éléments à partir de là, toujours 100 à
la fois. L’index peut s’écrire `250`, `[250]`, `1_000` ou `1,000`. Aller à
l’index 0 revient au début. Pendant que vous regardez une partie d’une liste de cette façon,
ses autres enfants, comme les champs d’une liste Java, sont omis.

### Valeurs hexadécimales

**Débogage : Afficher les nombres en hexadécimal** (`debug.toggleHex`), aussi dans
**Exécuter ▸ Débogueur** et comme élément à cocher dans le menu contextuel de l’arbre Variables,
affiche
les valeurs entières en hexadécimal dans Variables, les espions, la fenêtre contextuelle de survol et les valeurs
en ligne, donc `255` se lit `0xff`. Relancez-la pour revenir au décimal. Les valeurs
sont récupérées de nouveau aussitôt, et le paramètre vaut pour les sessions suivantes jusqu’à ce que vous le
désactiviez ou quittiez Editora. Basculer ne marque pas chaque nombre comme
[modifié](#inspecting-values).

Le débogueur met en forme les nombres : les débogueurs Java et Python le font,
celui de JavaScript non, donc les nombres d’un programme JavaScript restent en décimal. CodeLLDB
et Delve l’ignorent aussi ; [Afficher la valeur en](#show-value-as) fonctionne avec tous les
débogueurs.

### Afficher la valeur en

Faites un clic droit sur un nombre entier dans Variables ou un espion et choisissez **Afficher la valeur en ▸
Décimal**, **Hexadécimal**, **Binaire**, **Octal** ou **Caractère** pour voir cette
seule valeur de cette façon, les autres restant telles quelles. **Comme le débogueur
l’affiche** revient en arrière.

- Un nombre négatif s’affiche en complément à deux pour son type : `-42` en tant que
  `int` vaut `0xffffffd6`. Un `char` affiche son code.
- Choisi sur un tableau ou un objet, il s’applique aux nombres qu’il contient, sauf à
  ceux qui ont leur propre choix.
- Le choix tient à l’arrêt suivant et dans la session suivante, jusqu’à ce que la fenêtre
  se ferme.
- **Copier la valeur** copie ce qui est affiché.
- Sur une valeur qui n’est pas un nombre, le sous-menu est grisé et dit pourquoi.

Cela fonctionne avec tous les débogueurs. GDB et Delve ne donnent pas le type d’une valeur, donc avec
eux un nombre négatif garde son signe, comme `-0x2a`.

### Marquer des objets

**Marquer l’objet…**, dans le menu contextuel d’une ligne de Variables, d’espion ou de
[résultat d’évaluation](#evaluating-expressions) qui affiche un objet, donne
à cet objet une étiquette de votre choix, comme Mark Object d’IntelliJ IDEA. L’invite
commence par le nom de la ligne ; tapez-en un autre, de 40 caractères au plus, et
appuyez sur Enter. L’étiquette s’affiche alors entre crochets avant la valeur de l’objet
partout où cet objet apparaît dans la session : dans Variables, les espions, les résultats
d’évaluation, la fenêtre contextuelle de valeur et l’[historique de débogage](/docs/debugging-threads#debug-history). Ainsi, quand le même
objet réapparaît dans une autre variable, un champ ou une collection, vous pouvez voir que c’est
celui que vous avez marqué. Sur une ligne marquée, le menu propose **Modifier la marque…** et
**Retirer la marque**, et dès qu’un objet est marqué, **Retirer toutes les marques**. **Débogage :
Marquer l’objet sélectionné…** (`debug.markSelectedObject`) et **Débogage : Retirer la marque de
l’objet sélectionné** (`debug.unmarkSelectedObject`) le font pour la ligne sélectionnée.

![Shelf.java en pause à la ligne 48 dans checkout, et les Variables de la fenêtre Débogage en dessous : l’espion items.get(0) et la variable locale item affichent tous deux [pencil] Item@11 "Item[sku=A-1, name=Pencil, quantity=12, price=0.4]"](/screenshots/docs/debug-mark-object.png "L’objet marqué pencil, reconnu dans un espion et une variable.")

Un objet est reconnu par l’identité que son débogueur affiche pour lui, donc Marquer
l’objet est proposé là où le débogueur en affiche une : les objets Java (`Item@11`),
les objets Python avec une adresse (`<Box object at 0x7f…>`), et les pointeurs en
code natif, comme en C et C++. Le débogueur JavaScript n’affiche aucune identité pour
un objet, donc les objets JavaScript et TypeScript ne peuvent pas être marqués, pas plus
qu’un nombre ou une chaîne.

Les marques appartiennent à la session de débogage. Elles restent après Arrêter, pour que l’historique de débogage
les affiche encore, et sont effacées quand le programme est de nouveau débogué, car un
objet d’une exécution n’est pas le même objet dans la suivante. Une étiquette ne fait qu’afficher
l’objet ; elle ne peut pas servir dans une expression. Les *Referring
Objects* d’IntelliJ IDEA ne sont pas proposés : le débogueur Java n’a aucun moyen de trouver quels objets
font référence à un autre.

### Afficher une chaîne en JSON, XML ou texte

**Afficher comme ▸ JSON**, **Afficher comme ▸ XML** et **Afficher comme ▸ Texte**, dans le
menu contextuel d’une ligne de Variables, d’espion ou de résultat d’évaluation qui contient une
chaîne, ouvrent tout le texte de la chaîne dans un onglet en lecture seule, pour que vous puissiez le replier,
y chercher et le copier. JSON et XML sont mis en forme et colorés ; Texte l’ouvre tel
quel. L’onglet porte le nom de la ligne, comme *order (JSON)*. Une chaîne qui
n’est pas du JSON ou du XML valide s’ouvre en texte, et la ligne d’état dit pourquoi, par exemple
*Pas du JSON valide, donc affiché comme texte : …*. Les trois sont aussi
`debug.viewSelectedAsJson`, `debug.viewSelectedAsXml` et
`debug.viewSelectedAsText`, pour la ligne sélectionnée.

![Un onglet en lecture seule nommé order (JSON) affichant la chaîne mise en forme en JSON indenté, avec lines, sku, qty et total, et la fenêtre Débogage en dessous avec Variables filtré sur order, dont la ligne affiche '{"customer":"Ada","lines":[{"sku":"A-1","qty":12},…'](/screenshots/docs/debug-view-as-json.png "Une chaîne JavaScript ouverte avec Afficher comme ▸ JSON.")

Le texte est celui de la chaîne elle-même, sans les guillemets ni les échappements que le débogueur
affiche, et il est récupéré de nouveau en entier pendant que le programme est en pause, donc une longue
chaîne qu’une ligne tronque (JavaScript en affiche environ 1 000 caractères) s’ouvre
complète. À un arrêt précédent dans l’historique de débogage, il ouvre ce que cet arrêt a conservé.
Le XML est lu sans sa DTD et sans rien charger en dehors du texte.

### Afficher une collection en tableau

**Afficher en tableau** (`debug.viewSelectedAsTable`), dans le menu contextuel d’une
ligne de Variables, d’espion ou de résultat d’évaluation qui contient une liste, un tableau, une slice, un set
ou une map, ouvre la collection dans
une fenêtre à part, comme IntelliJ IDEA et Visual Studio : une ligne par
élément et une colonne par champ, donc une liste de commandes se lit comme un
tableau de leurs identifiants, clients et totaux. La première colonne est l’index de l’élément,
ou la clé d’une map ; un élément sans champs, comme un nombre, affiche sa
valeur. Les lignes propres au débogueur sous une collection, comme les *special
variables* de Python ou le `length` d’un tableau, sont omises.

- Cliquez sur l’en-tête d’une colonne pour trier selon elle. Les nombres sont triés par valeur, donc `10` vient
  après `9`.
- Le champ **Filtrer les lignes** garde les lignes qui contiennent ce que vous tapez dans une
  cellule quelconque.
- **Copier** (Ctrl+C) place les lignes sélectionnées, ou toutes les lignes affichées, dans le
  presse-papiers sous forme de texte séparé par des tabulations, prêt à coller dans un tableur.
- **Ouvrir en CSV** (`debug.openTableAsCsv`) ouvre les lignes affichées dans un
  onglet [CSV](/docs/csv).
- **Actualiser** (`debug.refreshTable`) évalue de nouveau la collection à
  l’arrêt en cours et affiche ce qu’elle contient maintenant ; il faut que le programme soit en pause.

Le tableau garde les valeurs de l’arrêt où il a été ouvert, et sa note le dit,
par exemple *12 éléments, à cet arrêt.*, pour que vous puissiez avancer et comparer. Une grande
collection affiche ses 1 000 premiers éléments, et la note dit combien il y en
a. Chaque collection ouvre sa propre fenêtre. Les [rendus de types](#type-renderers)
s’appliquent aux cellules. Vérifié avec Python, Java et Go.

#### DataFrames et tableaux numpy

Dans un programme Python, la ligne s’appelle **Afficher en DataFrame** sur un DataFrame
ou une Series pandas, et **Afficher en tableau numpy** sur un tableau numpy, comme le visualiseur de données
de PyCharm. Elle ouvre les lignes des données, pas les attributs de l’objet :

- Les colonnes gardent leur nom, et survoler l’en-tête d’une colonne affiche son dtype.
  L’en-tête de la fenêtre indique le type et la forme.
- Une Series, ou un tableau à une dimension, est une seule colonne de valeurs. Les champs
  d’un tableau structuré sont ses colonnes.
- Un tableau à plusieurs dimensions est disposé en lignes de sa dernière dimension, chaque ligne
  nommée par les index qui la précèdent, comme `(1, 2)`.
- Les 1 000 premières lignes s’affichent ; **Charger plus** apporte les 1 000 suivantes.

Filtrer, trier, Copier et Ouvrir en CSV fonctionnent comme pour tout tableau, et Actualiser relit
les premières lignes pendant que le programme est en pause.

### Rendus de types

Un rendu de type choisit comment le débogueur affiche une valeur d’un type, comme les type
renderers d’IntelliJ IDEA et natvis de Visual Studio : un `Money` sous la forme `12.50 EUR`
plutôt que `Money@1f3a`, et, une fois déplié, les champs ou expressions qui
comptent au lieu de chaque champ. Les enfants propres au débogueur restent sous une dernière
ligne, **[Raw View]**.

Faites un clic droit sur une valeur dans Variables et choisissez **Personnaliser le rendu…**
(`debug.customizeSelectedRendering`) pour en créer un pour le type de cette valeur, ou pour modifier celui qu’il a. Le formulaire contient :

- **Type :** le nom du type, rempli à partir de la ligne, comme `com.shop.Money`
  ou `Money`.
- **Langage :** le langage débogué auquel il s’applique, ou **Tous les langages**.
- **Valeur :** une expression pour la valeur affichée sur la ligne, comme
  `this.amount + " " + this.currency`. Vide garde celle du débogueur.
- **Enfants :** un `name = expression` par ligne, comme
  `owner = this.owner.name`. Vide garde les enfants du débogueur.
- **Activé**, pour garder un rendu sans l’utiliser.

Les expressions sont écrites dans le langage du programme débogué et évaluées là où
il s’est arrêté, avec `this` (ou `self`) pour la valeur. Une valeur d’une sous-classe a son
propre type, donc un rendu pour `Item` ne s’applique pas à un `SpecialItem`. Une valeur
ou un enfant qui ne peut pas être évalué garde la valeur du débogueur, ou affiche son
message.

Les rendus sont listés sous **Paramètres → Débogage → Rendus de types**, où
**Ajouter…**, **Modifier…** et **Supprimer** les gèrent. Ils s’appliquent dans Variables,
les [espions](#watches), la [fenêtre Évaluer](#the-evaluate-window), la fenêtre contextuelle de
survol et [Afficher en tableau](#viewing-a-collection-as-a-table). Un espion ou une
évaluation dont l’expression appelle une méthode ou fait une affectation n’est pas évalué une seconde
fois pour son rendu, donc il ne s’exécute jamais deux fois. Définir la valeur d’un
enfant d’un rendu affecte son expression.

**Désactiver les rendus de types** (`debug.muteRenderers`), dans le menu contextuel de l’arbre Variables
et **Exécuter ▸ Débogueur**, affiche chaque valeur telle que le débogueur la
donne ; relancez-le pour réactiver les rendus. Vérifié avec Java, Python et
Go.
