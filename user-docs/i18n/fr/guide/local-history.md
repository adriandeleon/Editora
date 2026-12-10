---
title: Historique local
description: "Chaque enregistrement conservé sur votre machine, avec des libellés, des diffs par rapport au texte actuel, la restauration d’une version ou d’un fichier supprimé, et ses limites."
source: 2168ead55f41
---

Fait partie de [Projets, fenêtres et fichiers](/docs/workspace).

L’**historique local** prend des instantanés de vos fichiers locaux au fil du temps, indépendamment de tout
système de gestion de versions, pour que vous ayez un filet de sécurité même en dehors de Git. Une révision est
enregistrée à chaque enregistrement et à chaque enregistrement automatique. Le premier enregistrement d’une session conserve aussi le
texte que le fichier contenait avant, listé comme *Avant le premier enregistrement*, si bien que la version dont vous
êtes parti figure elle aussi dans l’historique ; un enregistrement ultérieur qui trouve le fichier modifié
par autre chose conserve cette version comme *Modification externe*. Un enregistrement qui ne change
rien n’ajoute aucune révision, et les enregistrements automatiques espacés de moins de cinq minutes fusionnent
en un seul, si bien qu’une série d’entre eux ne fait pas sortir les révisions plus anciennes.
Les [Fichiers chiffrés](/docs/encrypted-files) n’ont pas de révisions : leur texte reste en dehors
de l’historique.

Editora conserve aussi le texte du fichier avant que quoi que ce soit d’autre ne le remplace ou ne le supprime,
et chaque ligne dit pourquoi :

| Ligne | Quand |
| --- | --- |
| *Modification externe* | Avant qu’un onglet soit rechargé parce que le fichier a changé sur le disque, et avant que **Déchiffrer vers un fichier** remplace un fichier existant |
| *Avant Rétablir* | Avant que **Fichier : Rétablir le fichier** ou **Rouvrir avec l’encodage** abandonne des modifications non enregistrées |
| *Avant Remplacer dans les fichiers* | Avant que Remplacer dans les fichiers, ou **Mettre à jour les versions** de Maven, réécrive un fichier qui n’est pas ouvert |
| *Avant une mise à jour des liens* | Avant qu’une [mise à jour des liens Markdown](/docs/markdown) réécrive un fichier qui n’est pas ouvert |
| *Avant une modification par l’agent IA* | Avant que l’[agent IA](/docs/ai) écrive un fichier qui n’est pas ouvert |
| *Avant une réponse HTTP* | Avant qu’une ligne `>>!` du [client HTTP](/docs/http-client) remplace un fichier |
| *Avant une restauration* | Avant qu’une restauration depuis la vue de dossier écrase un fichier |
| *Supprimé* | Avant qu’Editora supprime un fichier : depuis l’arborescence du projet, par une modification d’un serveur de langage, ou quand Git abandonne des fichiers non suivis |
| *Avant ‹opération› (sans annulation)* | Avant une modification en masse dans un [fichier sans annulation](/docs/undo-history#files-without-undo) |

Les actions **Rollback** et **Abandonner** de Git sur des fichiers suivis conservent aussi d’abord le texte
actuel, et sont refusées si cette copie ne peut pas être faite. **Enregistrer en tant qu’administrateur**
conserve la version qu’il remplace, comme un enregistrement ordinaire.

Une modification d’un serveur de langage qui supprime des dossiers copie au plus 200 de leurs fichiers.
Quand elle en supprimerait davantage, Editora indique combien partent sans copie et demande confirmation
avant de continuer.

Les versions qu’un enregistrement remplace sont conservées quelle que soit leur taille. Les copies prises avant une
suppression ou une restauration depuis la vue de dossier contiennent des fichiers texte jusqu’à 5 Mo : un fichier binaire,
ou un fichier plus gros, est supprimé ou remplacé sans copie. Une étape qui promet une
copie (une suppression, une écriture de l’agent, un abandon Git) se poursuit sans copie quand
l’historique local est désactivé.

La fenêtre d’outils **Historique local** liste les révisions du fichier actif, de la plus récente
à la plus ancienne, sous des intitulés de jour. Chaque ligne affiche son libellé s’il en a un, l’heure,
et la raison de son enregistrement ; la taille et la date complète sont dans l’infobulle. La
ligne la plus récente porte l’étiquette *Actuel* quand elle est égale au texte de l’éditeur et *Dernière*
quand l’éditeur a évolué depuis (modifications non enregistrées, une annulation, ou la restauration d’une ligne
plus ancienne). Quand vous passez à un onglet sans fichier, comme un diff ou un terminal, la
fenêtre s’efface, et elle revient sur le prochain onglet qui a un fichier local.

| Action | Commande | Touche Emacs | Autres raccourcis |
| --- | --- | --- | --- |
| Afficher ou masquer l’historique local | `tool.fileHistory` | `M-g l` | CUA, Sublime Text, VS Code, IntelliJ : Alt+Shift+H (⌃⌘H sur macOS) |
| Afficher l’historique du fichier actuel (le laisse ouvert) | `history.showActiveFile` | (palette) | — |
| Poser un libellé | `history.putLabel` | (palette) | — |
| Modifications récentes | `history.recentChanges` | (palette) | — |
| Activer ou désactiver l’historique local | `view.toggleLocalHistory` | (palette) | — |

![La fenêtre d’outils Historique local à côté d’un fichier Java : les révisions du fichier de la plus récente à la plus ancienne sous des intitulés de jour, chacune avec son heure et sa raison, celle sélectionnée affichée en diff côte à côte avec le texte actuel, avec Restaurer](/screenshots/features/local-file-history.png "Historique local : chaque enregistrement et enregistrement automatique du fichier, chacun à un diff près.")

**Git ▸ Historique local** contient la fenêtre d’outils, **Poser un libellé…** et **Modifications
récentes…**, et *Afficher l’historique local* se trouve dans le menu contextuel d’un onglet et dans
l’arborescence du projet. L’historique local s’active
dans **Paramètres → Espace de travail → Historique local** (*Activer l’Historique local*). Le journal
Git par fichier est une commande distincte, [Afficher l’historique Git du fichier](/docs/git#git-log).

Sélectionnez une révision pour obtenir un diff côte à côte avec le fichier actuel ; le diff
suit les modifications que vous faites dans l’éditeur. **Ignorer les espaces**
(`history.toggleIgnoreWhitespace`) compare les lignes sans leurs espacements, et
**Surligner les mots** (`history.toggleHighlightWords`) marque les mots modifiés
à l’intérieur des lignes modifiées. **Restaurer** remplace le texte du fichier par cette révision,
ou bien utilisez les **chevrons d’application pour recopier des fragments un par un**. Dans les deux cas,
la modification va dans l’onglet ouvert sous forme d’édition annulable, et rien n’est écrit sur
le disque tant que vous n’enregistrez pas ; l’annulation rétablit ce que la restauration a remplacé. Restaurer ne demande
confirmation que lorsque l’onglet a des modifications non enregistrées.

| Touche | Résultat |
| --- | --- |
| `Enter` | Entrer dans le diff de la révision sélectionnée |
| `F2` | Définir ou modifier le libellé de la révision |
| `F5` | Recharger la liste (`history.refresh`) |
| Touche Menu ou `Shift+F10` | Ouvrir le menu de la ligne (*Restaurer cette version*, *Définir un libellé…*) |
| `Tab` | Quitter le diff pour le filtre et la liste |
| `Escape` | Effacer un filtre saisi, puis revenir à l’éditeur |

Les entrées du menu de ligne sont aussi des commandes, pour la ligne sélectionnée :
`history.restoreSelected` et `history.labelSelected`.

Il reprend davantage de l’historique local d’IntelliJ :

- Des **instantanés nommés** avec *Poser un libellé* (`history.putLabel`), affichés en gras dans la
  liste même quand le contenu n’a pas changé.
- Un **filtre** sur la liste des révisions qui correspond aux mots que les lignes affichent
  (libellé, raison, heure et jour), plus un sélecteur **Modifications récentes**
  (`history.recentChanges`) des révisions les plus récentes du projet de la fenêtre
  (dans une fenêtre sans projet, de tous les fichiers). En choisir une l’ouvre ; pour un
  fichier supprimé, cela ouvre la vue de dossier avec cette révision sélectionnée.
- Une **vue de dossier** : faites un clic droit sur un dossier dans l’arborescence du projet et choisissez *Afficher
  l’historique local* pour lister chaque fichier qu’il contient qui a un historique, avec les **fichiers
  supprimés barrés et marqués d’un badge**, et un filtre qui correspond au nom d’un fichier ou
  au libellé, à la raison ou à l’heure d’une révision. F2 (ou le menu de la ligne) définit le
  libellé d’une révision, et Suppr sur une ligne de fichier supprime l’historique de ce fichier après confirmation.
  Sélectionner une révision affiche son diff, et Enter ou **Restaurer** la remet en place,
  en recréant un fichier supprimé ; pour un fichier qui existe encore, une confirmation est demandée avant qu’il soit
  écrasé, et un fichier ouvert dans n’importe quelle fenêtre est restauré dans son onglet, là-bas.
  La vue reste affichée, en gardant votre position, pendant que vous restaurez plusieurs fichiers, et le
  menu d’une ligne de fichier propose *Supprimer l’historique…* pour ce seul fichier
  (`localHistory.purgeSelectedFile`). *Historique local : Revenir à l’historique du fichier*
  (`history.backToFile`) la quitte. Supprimer un fichier texte de 5 Mo au plus dans
  Editora en prend d’abord un instantané, que vous l’ayez ouvert ou non, si bien qu’une
  suppression accidentelle est récupérable.
- L’historique **suit le fichier**. Renommer ou déplacer un fichier depuis l’arborescence du projet
  conserve ses révisions, et un fichier créé avec **Enregistrer sous** commence avec une copie de
  l’historique de l’original, depuis toutes les fenêtres, une fois son premier enregistrement consigné
  (l’original garde le sien). La copie partage le contenu stocké, elle n’ajoute donc
  rien à la taille du projet.
- **Supprimer l’historique définitivement** : *Historique local : Supprimer l’historique du fichier
  actuel…* (`localHistory.purgeFile`) et *Historique local : Supprimer l’historique du
  projet…* (`localHistory.purgeProject`) suppriment des instantanés définitivement, des enregistrements de
  toutes les fenêtres, après une confirmation qui indique combien d’instantanés
  disparaissent. Quand une copie faite avec Enregistrer sous partage certains instantanés d’un fichier, la question
  propose de supprimer aussi les instantanés partagés de ces copies. Si le contenu ne peut pas
  quitter le disque tout de suite, la barre d’état dit pourquoi : un autre Editora en cours d’exécution
  partage la configuration, une sauvegarde de l’index le liste encore, ou l’index de l’historique
  n’est pas encore fiable.

La restauration valide la révision stockée et vérifie que le fichier n’a pas
changé pendant son chargement. Si l’une des vérifications échoue, le fichier actuel et le contenu de l’éditeur
restent intacts, et la barre d’état dit quelle vérification a échoué. Une
restauration depuis la vue de dossier qui écrase un fichier sur le disque stocke d’abord une copie de
ce qu’elle remplace (*Avant une restauration*).

L’historique local d’un fichier est le même dans toutes les fenêtres, quelle que soit la fenêtre de projet
qui l’a enregistré, et une fenêtre d’outils ouverte suit les enregistrements, libellés et suppressions faits dans
une autre fenêtre.

Les instantanés sont dédupliqués par contenu et stockés compressés en gzip dans votre dossier de
configuration, élagués selon des limites configurables (**Paramètres → Espace de travail → Historique local**,
ou les trois commandes) :

| Limite | Commande | Par défaut |
| --- | --- | --- |
| Nombre maximal de révisions par fichier | `history.setMaxPerFile` | 50 |
| Âge maximal en jours ; 0 signifie aucune limite d’âge | `history.setMaxAgeDays` | 30 |
| Taille maximale par projet, en Mo de texte non compressé | `history.setMaxTotalMb` | 50 |

La limite de taille s’applique à chaque projet et compte une seule fois le contenu partagé par plusieurs
révisions. Quand un projet la dépasse, un fichier au-delà de sa juste part perd
d’abord ses propres révisions les plus anciennes, si bien qu’un gros fichier ne fait pas sortir l’historique des
autres fichiers, même quand les gros fichiers dépassent à eux seuls la limite. La limite est
souple : la révision la plus récente d’un fichier, les révisions avec libellé et les copies prises avant une
suppression ne sont jamais retirées pour cause de taille. Les révisions avec libellé et les copies prises avant une
suppression ne comptent pas non plus dans les révisions par fichier, et, avec la révision la plus
récente d’un fichier, elles survivent à la limite d’âge : elles sont conservées six fois plus longtemps (au
moins 180 jours). Abaisser une limite demande d’abord confirmation quand cela supprimerait de l’historique
existant, en indiquant combien d’instantanés de combien de fichiers disparaîtraient. Il est activé par
défaut, purement local, et désactivé en mode interface simple.
