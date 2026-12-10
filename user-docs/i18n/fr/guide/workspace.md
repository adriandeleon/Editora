---
title: Projets, fenêtres et fichiers
description: "Les projets et le multifenêtre, l’arborescence du projet, les onglets, l’enregistrement et le rétablissement, les encodages de fichiers et la détection des modifications externes."
source: d74d636e5b0a
---

**Sur cette page :** [Projets](#projects) · [Carte du projet](#project-map) ·
[Démarrer un projet à partir d’un modèle](#starting-a-project-from-a-template) ·
[Paramètres qu’un projet peut commiter](#settings-a-project-can-commit) ·
[Plusieurs fenêtres](#multiple-windows) · [Onglets](#tabs) ·
[Enregistrer et rétablir](#saving-and-reverting) ·
[Encodages de fichiers](#file-encodings) ·
[Détection des modifications externes](#external-change-detection). Les groupes d’éditeurs, les fenêtres
d’outils et les modes de concentration se trouvent dans [Disposition, fenêtres et modes de concentration](/docs/workspace-layout) ;
l’[Historique local](/docs/local-history) et les [Dossiers approuvés](/docs/trusted-folders)
ont leurs propres pages.

## Projets

Un projet est un espace de travail à dossier unique à la manière de VS Code : un dossier racine plus sa
**propre session enregistrée** (les fichiers ouverts avec leurs curseurs et leurs épingles, l’onglet actif, les replis,
la disposition des groupes d’éditeurs et celle des fenêtres d’outils). Les projets sont **activés par défaut** ;
Paramètres → Espace de travail permet de les désactiver.

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Ouvrir un dossier comme projet | `project.open` | `C-x C-p` |
| Changer de projet | `project.switch` | `C-x p` |
| Nouveau projet à partir d’un modèle | `project.newFromTemplate` | (palette) |
| Modifier les paramètres de ce projet | `project.editSettings` | (palette) |

Depuis le [chercheur de fichiers](/docs/navigation#the-file-finder) (`C-x C-f`), `C-d`
ouvre aussi le dossier en surbrillance comme projet.

La fenêtre d’outils **Projet** affiche l’arborescence des dossiers avec la navigation au clavier, un
filtre qui cherche dans tout le projet par nom de fichier, des icônes par type de fichier, et des
actions au clic droit : nouveau fichier, **nouveau dossier**, nouveau à partir d’un modèle, renommer, afficher,
**Afficher sur la carte**, ouvrir un terminal, Afficher l’historique local, et indexer/annuler dans Git. Le
menu d’un dossier propose aussi **Rechercher dans le dossier…** et Git ▸ **Afficher l’historique Git**.
Taper dans le filtre met en surbrillance le premier résultat, si bien qu’Enter l’ouvre et que Down
continue à partir de là. La **racine du projet a aussi son propre menu** (sans renommer,
pour que vous ne puissiez pas déplacer tout le projet).

Le filtre cherche dans chaque fichier du projet, quelle que soit sa profondeur, et ne liste jamais
`.git`. Un chemin comme `core/v1/types.go` départage un nom courant. Rechercher
partout, la recherche de la carte du projet et le filtre de l’arborescence partagent une seule liste des
fichiers du projet, tenue à jour pendant que vous travaillez, et classent les résultats de la même façon : le
nom tel que vous l’avez tapé d’abord, puis les sources propres au projet, puis le code vendorisé,
puis les tests. Chacun d’eux trouve donc le même fichier en premier.
Au clavier, **F2** renomme et **Delete** supprime le fichier sélectionné, et
la **touche Menu** ou **Shift+F10** ouvre le menu contextuel de la ligne sélectionnée (également dans
les fenêtres d’outils Signets, Notes, TODO, Journal Git et Structure). Renommer ou
déplacer un fichier ou un dossier conserve ses signets, ses notes personnelles, ses points d’arrêt, l’état
de ses replis et ses autres paramètres par fichier.
Les signets et les notes sont propres à chaque projet. Fermer un projet vous ramène à la
session globale, sans projet.

Un dossier sur une autre machine peut aussi être un projet : s’y connecter par SFTP
l’ouvre comme projet dans sa propre fenêtre. Voir
[Dossiers distants comme projets](/docs/remote#remote-folders-as-projects).

**Supprimer** déplace les fichiers vers la corbeille du système sous Linux et macOS, et la
confirmation indique ce qui va se passer. Windows supprime définitivement, comme pour tout
fichier que la corbeille ne peut pas prendre ; une suppression définitive demande confirmation avec **Annuler** comme
bouton par défaut.

Sélectionnez plusieurs fichiers et dossiers dans l’arborescence avec Ctrl/Cmd-clic et Shift-clic, et
faites-les glisser sur un dossier pour les déplacer, les onglets ouverts suivant le nouveau chemin ; un
conflit de nom est ignoré plutôt qu’écrasé, et un dossier ne peut pas être déplacé dans
sa propre sous-arborescence. Faire glisser un seul fichier le déplace aussitôt ; faire glisser un **dossier** ou
**plusieurs éléments** demande d’abord confirmation. **Annuler le déplacement** dans le menu contextuel de l’arborescence annule
le dernier déplacement par glisser. **Supprimer** agit sur toute la sélection d’un coup : les fichiers non enregistrés
font l’objet d’une seule décision Enregistrer/Abandonner/Annuler avant le début du lot, et Editora enregistre
une copie dans l’historique local de chaque fichier texte (jusqu’à 5 Mo) avant de supprimer quoi que ce soit.

Les fichiers ouverts dans un onglet de l’éditeur portent une marque d’accent dans l’arborescence ; le fichier actif
utilise une marque plus forte. Le menu d’un fichier ou d’un dossier peut aussi ajouter directement un signet sur la première ligne
ou une note personnelle, avec des indicateurs compacts qui affichent les deux annotations.

Sans projet ouvert, la fenêtre d’outils Projet devient un explorateur
**Dossier actuel** dont la racine est le dossier parent du fichier actif, et
suit l’onglet qui a le focus quand vous changez de fichier. La fenêtre de la [Carte du projet](/docs/project-map)
ne le suit pas : elle reste sur le dossier sur lequel elle a été ouverte.

### Carte du projet

La **carte du projet** affiche le projet sur un canevas spatial dans une fenêtre
à part : des colonnes de dossiers à la Miller, la structure d’un fichier, et des cartes de code
en lecture seule qui répondent à Aller à la définition, Rechercher les utilisations et aux autres questions de code
à côté de la carte. Ouvrez-la avec **Carte** à côté du champ de recherche de la fenêtre d’outils Projet,
`Alt+Shift+1` (`⇧⌘1` sur macOS, `C-c o m` dans Emacs), ou
`project.toggleMapView`. Voir [Carte du projet](/docs/project-map) pour le guide
complet.

### Démarrer un projet à partir d’un modèle

**Nouveau projet à partir d’un modèle** (`project.newFromTemplate`) crée un nouveau dossier
à partir d’un modèle de plusieurs fichiers et l’ouvre comme projet dans sa propre fenêtre ; voir
[Démarrer un projet](/docs/snippets-templates#starting-a-project).

### Paramètres qu’un projet peut commiter

Un projet peut contenir un fichier `.editora/settings.json` avec des valeurs qui remplacent
les vôtres pour quiconque ouvre ce projet, si bien qu’elles voyagent avec le dépôt :

- la façon dont ses fichiers sont modifiés : style d’indentation, taille des tabulations, règles verticales (aussi par langage),
  retour à la ligne pour le code et pour la prose, suppression des espaces en fin de ligne et ajout d’un saut de ligne
  final à l’enregistrement, et la langue de vérification orthographique ;
- la commande que lance chaque outil de build, et le programme des débogueurs Java, Python et
  JavaScript ;
- **quel serveur de langage lancer pour un langage, et s’il faut le lancer**, ainsi que
  les options du serveur Bash comme les arguments de ShellCheck et le style de shfmt
  (voir [Options du serveur Bash](/docs/shell#bash-server-options)).

Un dépôt peut alors utiliser une indentation de deux espaces et un serveur de langage JDK 17
tandis qu’un autre utilise des tabulations et un JDK 25, sans que personne ait à changer une
préférence globale en passant de l’un à l’autre.

Les valeurs ne s’appliquent qu’une fois le dossier approuvé : exécutez *Projet : Approuver les paramètres
de ce projet* (`lsp.trustProjectSettings`), ou utilisez **Approuver le dossier…** dans
Paramètres. Les règles `.editorconfig` d’un fichier passent toujours avant les valeurs
du projet.

Dans une fenêtre de projet, les Paramètres ont en haut un sélecteur **Modifier les paramètres de Tous les projets | Ce projet : nom**.
Choisissez **Ce projet** (le titre de la fenêtre nomme alors aussi le projet)
pour modifier les valeurs du projet sur les mêmes lignes que celles que vous utilisez pour
les vôtres ; la modification est écrite dans `.editora/settings.json`. Dans **Tous les projets**, une ligne
que le projet définit indique « Remplacé par ce projet », et dans **Ce projet** elle indique
« Défini pour ce projet » et propose **Utiliser mon paramètre**.

**Projet : Modifier les paramètres du projet…** (`project.editSettings`) crée le fichier
avec un exemple et l’ouvre. L’apparence, les raccourcis clavier et les polices restent personnels,
parce que récupérer un dépôt ne devrait pas réorganiser l’éditeur de quelqu’un d’autre.
La liste complète, les clés du fichier et les règles d’approbation se trouvent dans
[Configuration](/docs/configuration#inside-a-project). Les configurations d’exécution ont
leur propre fichier partagé, décrit dans [Exécuter des programmes](/docs/run-debug).

## Plusieurs fenêtres

Quand les projets sont activés, **chaque projet s’ouvre dans sa propre fenêtre**, avec ses propres
onglets, fenêtres d’outils et session. Le sélecteur de projet de la fenêtre sert de sélecteur
de fenêtres : choisir un projet donne le focus à sa fenêtre ou l’ouvre. L’ensemble des fenêtres
ouvertes est mémorisé et rétabli au lancement suivant. Avec les projets désactivés,
Editora reste une seule fenêtre.

Tout ce qui se passe dans une fenêtre agit sur le projet de cette fenêtre, quelle que soit la fenêtre utilisée
en dernier : Git, *Projet : Modifier les paramètres du projet…*, l’export et l’import des configurations
d’exécution, l’endroit proposé pour un nouveau fichier et celui où démarre le chercheur de fichiers, le
`${projectName}` d’un modèle, les variables d’extraits comme `$WORKSPACE_FOLDER`, le
dossier de travail de l’agent IA, et la recherche des fichiers d’une trace de pile. Un fichier
récent qui appartient à un autre projet ouvert s’ouvre dans la fenêtre de ce projet.

Lancer Editora de nouveau pendant qu’il tourne transmet le lancement à l’éditeur
en cours au lieu de démarrer un second processus. Démarrez avec `--new-instance` quand
vous en voulez un séparé ; voir la [ligne de commande](/docs/cli).

## Onglets

Les onglets se réordonnent par glisser-déposer et peuvent être **épinglés**. La barre d’onglets, le
sélecteur d’onglets et le sélecteur Fichiers ouverts affichent tous la même marque de fichier non enregistré. Fermez
le dernier onglet et l’éditeur reste vide (il ne recrée pas de tampon
sans titre). Deux fichiers ouverts portant le même nom affichent leur dossier dans l’onglet
(`pom.xml · core`, `pom.xml · web`) ; le suffixe apparaît quand le second s’ouvre
et disparaît quand il se ferme.

Les onglets d’image, de PDF et hexadécimaux sont des onglets comme les autres : leur menu contextuel propose
Fermer, Fermer les autres onglets, Fermer tous les onglets, Fermer les onglets non modifiés, Fermer les onglets à
gauche et à droite, Afficher sur la carte, Afficher dans le gestionnaire de fichiers, Ouvrir un terminal ici,
Copier le chemin et Épingler l’onglet, et une épingle est conservée après un redémarrage. Un diff, une revue de
pull request, un aperçu Markdown, un terminal déplacé dans l’éditeur, la page Bienvenue et Doctor
ont aussi les lignes Fermer, après les leurs. L’infobulle d’un onglet est le chemin complet du fichier
et, en dessous, son état Git (« Git : modifié », « Git : non suivi »), et les onglets d’image, de PDF
et hexadécimaux sont teintés selon cet état comme les onglets de l’éditeur.

Un fichier que vous ne faites que *survoler du regard*, par exemple en parcourant un sélecteur avec les flèches
ou en suivant une définition, arrive dans un seul **onglet d’aperçu** réutilisable, affiché en italique, si bien
que la navigation coûte un onglet plutôt qu’un par coup d’œil. Le modifier, ou l’ouvrir
explicitement, le rend permanent. Voir
[onglets d’aperçu](/docs/code-navigation#preview-tabs).

Vous avez fermé un onglet par erreur ? **Tampon : Rouvrir l’onglet fermé** (`buffer.reopenClosed`)
fait revenir le fichier dont vous avez fermé l’onglet en dernier, avec le curseur là où il était.
Exécutez-la de nouveau pour le précédent, jusqu’aux 20 derniers onglets fermés dans la fenêtre
pendant cette session. Un fichier supprimé entre-temps est ignoré, et un fichier de nouveau ouvert
reçoit simplement le focus. Elle compte les onglets que vous fermez vous-même (la commande de
fermeture, *Fermer les autres onglets* et les autres fermetures du menu d’onglet, ou le **×** d’un onglet), pas
ceux qui disparaissent quand une fenêtre se ferme ou que vous changez de projet, et elle ne fait revenir que
des fichiers, pas des onglets de diff ou d’aperçu ; un onglet d’image, de PDF ou hexadécimal revient dans la
visionneuse où il se trouvait. C’est `Ctrl+Shift+T` (`⇧⌘T` sur macOS) dans
les raccourcis VS Code, Sublime Text et CUA, et elle se trouve dans le menu **Fichier**
sous Ouvrir un dossier… Le `Ctrl+Shift+T` d’IntelliJ IDEA reste Aller au test, si bien que là,
comme dans les raccourcis Emacs, c’est une commande de la palette.

## Enregistrer et rétablir

| Action | Commande | Touche Emacs | Autres jeux de raccourcis |
| --- | --- | --- | --- |
| Enregistrer chaque fichier modifié de la fenêtre | `file.saveAll` | `C-x s` | VS Code : Ctrl+K S |
| Abandonner les modifications non enregistrées et relire le fichier | `file.revert` | (palette) | — |

La colonne **Touche Emacs** correspond au jeu de raccourcis Emacs par défaut ; **Autres jeux de raccourcis** donne
les combinaisons qu’associent les jeux CUA, Sublime Text, VS Code et IntelliJ IDEA (— quand
aucun ne le fait). Sous macOS, ils utilisent surtout ⌘ à la place de Ctrl ; la
[référence des raccourcis](/keybindings) liste tous les jeux de raccourcis.

**Fichier : Tout enregistrer** enregistre chaque fichier modifié ouvert dans la fenêtre, dans tous ses
groupes d’éditeurs, exactement comme *Fichier : Enregistrer* le ferait pour chacun, si bien qu’un fichier qui demande
des droits d’administrateur, les corrections Markdown à l’enregistrement et la vérification d’un fichier modifié
sur le disque s’appliquent tous. Les tampons sans titre sont ignorés. Une fois terminé, une ligne de la
barre d’état donne le compte : combien ont été enregistrés, combien n’ont pas pu l’être, et combien
de tampons sans titre ont été ignorés. Dans les raccourcis VS Code, c’est `Ctrl+K S` (`⌥⌘S`
sur macOS), et la commande se trouve dans le menu **Fichier** sous Enregistrer sous.

**Fichier : Rétablir le fichier** relit le fichier depuis le disque. Il ne demande confirmation que lorsque
cela abandonnerait des modifications non enregistrées, et l’[Historique local](/docs/local-history)
en garde une copie. Le curseur, la position de défilement et les replis restent là où ils étaient,
et le fichier est lu dans l’[encodage choisi pour lui](#file-encodings), s’il y en a un. Un
tampon sans titre ou un fichier qui n’existe plus sur le disque n’a rien vers quoi revenir,
et la barre d’état le signale. La commande se trouve dans le menu **Fichier** sous Enregistrer en tant
qu’administrateur.

## Encodages de fichiers

Editora lit un fichier en UTF-8 sauf si une marque d’ordre des octets ou une règle `charset` dans un
[`.editorconfig`](/docs/editorconfig) indique autre chose. Un fichier qui n’est pas valide dans
cet encodage s’ouvre quand même sans perdre un octet : il est affiché par un
encodage de remplacement à un octet (Windows-1252 ou ISO-8859-1), et la barre d’état dessine son
encodage dans la **couleur d’avertissement**, avec une infobulle qui dit que le véritable encodage est
inconnu. Tant que vous ne l’avez pas rouvert dans son véritable encodage, le fichier refuse un enregistrement qui
le réencoderait. Si vous tapez un caractère que l’encodage de remplacement ne peut pas stocker, la
barre d’état nomme le caractère et sa ligne, et le fichier peut de nouveau être enregistré
une fois le caractère retiré.

Cliquez sur l’encodage dans la barre d’état (*Tampon : Changer l’encodage…*,
`buffer.chooseEncoding`) pour le corriger, ou utilisez depuis la palette les deux commandes qu’il
propose :

| Action | Commande |
| --- | --- |
| Relire le fichier dans un autre encodage | `buffer.reopenWithEncoding` |
| Choisir l’encodage dans lequel le fichier est écrit | `buffer.saveWithEncoding` |

La liste place en premier environ 45 encodages courants, regroupés par écriture (Unicode,
occidental, Europe centrale, cyrillique, grec, turc, hébreu, arabe, balte,
vietnamien, thaï, japonais, chinois, coréen et DOS), avec parmi eux Shift_JIS, EUC-JP,
ISO-2022-JP, GB18030, GBK, Big5, EUC-KR, windows-1251 et KOI8-R,
suivis de tous les autres encodages disponibles. La liste est la même sur tous les
systèmes d’exploitation.

- **Rouvrir avec l’encodage…** relit le fichier depuis le disque dans l’encodage que vous
  choisissez. Si les octets n’y sont pas valides, rien ne change, et la barre d’état
  nomme la première ligne et la première colonne qui n’ont pas pu être lues. S’il y a des modifications non enregistrées,
  la commande demande d’abord confirmation, et l’historique local en garde une copie.
- **Enregistrer avec l’encodage…** fixe l’encodage dans lequel le fichier est écrit à partir de son prochain
  enregistrement, quoi que dise le `.editorconfig`. L’onglet apparaît comme modifié jusqu’à ce que vous
  enregistriez ; choisir l’encodage que le fichier a déjà sur le disque le rend de nouveau propre.
  Si le texte contient un caractère que l’encodage ne peut pas stocker, la commande refuse
  et nomme le caractère et sa ligne, et un enregistrement qui rencontre plus tard un tel caractère
  refuse aussi, plutôt que d’écrire discrètement de l’UTF-8. Pour un fichier dont
  Editora n’a pas pu détecter l’encodage, rouvrez-le d’abord dans le bon encodage.

L’encodage que vous choisissez est **mémorisé pour ce fichier** : il est utilisé la prochaine fois
que vous l’ouvrez, après un redémarrage et quand une session est rétablie, il suit le fichier
quand vous le renommez, et il fonctionne aussi pour les [fichiers distants](/docs/remote). Si le
fichier cesse plus tard d’être valide dans cet encodage, Editora oublie ce choix et
le signale dans la barre d’état. Une copie de récupération après plantage garde un choix qui n’avait pas encore
été enregistré.

La fenêtre d’outils **Informations du fichier** (`tool.fileInformation`) affiche l’encodage
du fichier.

Aucune des trois commandes n’a de touche par défaut ni de place dans le menu **Fichier** ; atteignez-les
depuis la barre d’état ou la palette, et associez-leur des touches dans Paramètres → Raccourcis clavier si vous
les utilisez souvent.

## Détection des modifications externes

Quand un fichier change sur le disque à votre insu, Editora le remarque quand la fenêtre reçoit le focus et quand vous changez
d’onglet, et vous propose de recharger ou de garder votre version. Quand le tampon a des modifications
non enregistrées, l’invite le signale et **Conserver la mienne** est le choix par défaut, si bien qu’appuyer sur Enter
garde votre version ; sans modifications non enregistrées, **Recharger** est le choix par défaut. L’arborescence du projet
se réanalyse aussi au focus pour que les fichiers ajoutés ou supprimés en dehors de l’éditeur apparaissent, en gardant
vos dossiers dépliés et votre sélection, et un dossier est listé à neuf chaque fois que vous
l’ouvrez.

Un fichier **supprimé** en dehors d’Editora garde son onglet et son texte : l’onglet est marqué
non enregistré, la barre d’état indique que le fichier n’existe plus sur le disque, et l’enregistrement automatique
ne le réécrit pas. Enregistrez-le vous-même pour recréer le fichier.

Le dossier d’un [projet distant](/docs/remote) est surveillé sur son hôte quand cet hôte
[peut exécuter des commandes](/docs/remote#allowing-a-host-to-run-commands), si bien qu’un
`git pull` ou un build sur place met à jour l’arborescence du projet, Git, les serveurs de langage et
un fichier ouvert qui a changé, comme pour un dossier local. Un hôte doté de `inotifywait`
signale les modifications aussitôt ; les autres sont vérifiés toutes les quelques secondes.

Un projet dont les outils tournent dans un conteneur est surveillé ici, puisqu’un dossier monté
par bind mount appartient à cette machine. Un projet dans une distribution WSL est surveillé
depuis l’intérieur de la distribution tant que ses outils [y tournent](/docs/remote#outside-changes-in-wsl),
parce que Windows ne peut pas surveiller le partage `\\wsl.localhost`.

## Plus sur l’espace de travail

- [Disposition, fenêtres et modes de concentration](/docs/workspace-layout) : les groupes d’éditeurs et deux vues d’un même fichier, la disposition des fenêtres d’outils, la page d’accueil, les modes de concentration Zen et interface simple, et le cadre de la fenêtre et la barre d’outils.
- [Historique local](/docs/local-history) : chaque enregistrement conservé sur votre machine, avec des étiquettes, des diffs par rapport au texte actuel, la restauration d’une version ou d’un fichier supprimé, et ses limites.
- [Dossiers approuvés](/docs/trusted-folders) : ce qu’Editora demande avant d’exécuter le code propre à un dossier : les builds, les serveurs de langage qui chargent le build d’un projet, et les schémas qu’il télécharge.
