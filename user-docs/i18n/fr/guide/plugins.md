---
title: Extensions
description: "Installez des extensions depuis le registre, réparez celle qui ne fonctionne pas et écrivez la vôtre pour étendre Editora."
source: 0f1f04b1462d
---

Editora peut être étendu par des **extensions**, qui ajoutent des commandes, des raccourcis, des fenêtres
d’outils, des entrées du menu de l’éditeur et des segments de la barre d’état. Parcourez le
[catalogue des extensions](/plugins) pour voir ce qui existe, ou écrivez la vôtre.

> Les extensions sont en **bêta** : l’API est assez stable pour bâtir dessus, et une extension continue de fonctionner d’une version à l’autre,
> mais attendez-vous à de nouveaux points d’extension au fil des versions. Les extensions sont **désactivées par défaut** et s’exécutent avec un accès
> complet (sans bac à sable). N’installez que des extensions de confiance.

## Installation

1. Activez les extensions dans **Paramètres → Extensions** (ou **Affichage : Activer/désactiver les extensions**,
   `view.togglePlugins`). Les extensions sont désactivées en mode interface simple.
2. **Parcourir les extensions…** (ou la commande `plugins.browse`) installe depuis le
   registre officiel ; **Installer depuis un fichier…** (`plugins.installFromDisk`)
   installe un `.zip` local. Les deux boutons sont grisés tant que les extensions sont désactivées. La
   liste des extensions s’ouvre dans la fenêtre principale : la fenêtre Paramètres s’efface quand
   elle apparaît et revient sur la page Extensions quand elle se ferme.
3. Lisez la boîte de dialogue **Activer cette extension ?**, qui liste ce que l’extension fera
   (voir [Ce que montre la boîte de dialogue de consentement](#what-the-consent-dialog-shows)), et
   choisissez **Activer**. Rien ne change dans votre dossier d’extensions avant cela : si
   vous annulez, rien n’est installé.
4. Redémarrez Editora pour la charger.

Vous pouvez aussi copier vous-même le dossier d’une extension dans `plugins/<id>/` de votre dossier
de configuration, cliquer sur **Recharger les extensions** et la cocher (derrière la même boîte de dialogue).

![Paramètres sur la page Extensions : Activer les extensions activé, la section Extensions installées avec Recharger les extensions et le dossier des extensions, les boutons Parcourir les extensions et Installer depuis un fichier, et l’URL du registre](/screenshots/docs/settings-plugins.png "Paramètres → Extensions avec les extensions activées et aucune encore installée.")

La liste du registre marque chaque entrée : **Installer**, **Installée**, **Mise à jour
disponible** (avec la version que vous avez), **Version plus récente installée**,
**Nécessite l’API d’extensions** *N* (grisée, impossible à installer tant qu’Editora n’est pas mis à jour), ou **Obsolète**
avec la raison donnée par le registre. Avant de télécharger, Editora demande s’il faut
**Installer**, **Mettre à jour** (ancienne → nouvelle version), **Réinstaller** ou revenir à une version antérieure,
en comparant les versions à la manière semver : `1.10` est plus récente que `1.9`, `rc10` plus récente que
`rc2`, une préversion plus ancienne que sa version finale, et un `v` initial et les métadonnées `+build`
sont ignorés. Une entrée venant d’un autre registre que le registre intégré nomme ce
registre dans la question et, avec **Exiger un registre signé** désactivé, la
question indique quand le registre n’est pas signé par la clé de confiance.

Les extensions installées se trouvent dans votre dossier de configuration sous `plugins/<id>/`, où le
nom du dossier est l’identifiant de l’extension, et l’ensemble des extensions activées est suivi dans
`plugins.json`.

![La liste Parcourir les extensions au-dessus de l’éditeur : un champ de filtre et les extensions du registre, chacune avec sa version, Installer, son éditeur et sa description, comme Example Plugin, Lorem Ipsum, Text Tools, Insert Tools, Scratchpad et Format Runner](/screenshots/docs/plugin-browse.png "Parcourir les extensions : les extensions du registre officiel.")

### Mettre à jour et supprimer

Une mise à jour remplace le dossier de l’extension mais conserve `plugins/<id>/data/`, où une
extension enregistre ses propres fichiers. Si vous refusez une mise à jour, la version que vous aviez
reste installée, et activée si elle l’était.

Si une autre extension déclare l’identifiant d’une extension que vous avez installée, Editora demande d’abord
**Remplacer** *A* **par** *B* ? : elle prendrait la place de cette extension et les
données qu’elle a enregistrées.

**Supprimer** sur une ligne supprime l’extension de cette ligne, après avoir demandé confirmation avec le
nom de l’extension et, quand elle a des données enregistrées, en précisant que ces données disparaissent aussi. Son `plugin.json` est supprimé
en dernier, si bien qu’un dossier qui ne peut pas être entièrement supprimé reste listé et peut être
supprimé de nouveau.

Au clavier, **Extensions : Activer une extension…**, **Extensions : Désactiver une extension…**
et **Extensions : Supprimer une extension…** dans la palette de commandes choisissent une extension et font
ce que font la case à cocher et le bouton **Supprimer** de sa ligne.

Exporter la configuration laisse de côté les données enregistrées par les extensions, sauf si vous cochez
**Inclure les données enregistrées par les extensions** (la question n’est posée que si une extension a enregistré
des données). Le dossier de données d’une extension peut contenir des jetons, des clés ou des notes : laissez donc l’option décochée
pour un export que vous allez partager. Les dossiers de préparation de l’installateur ne sont jamais
exportés.

### Après une mise à jour d’Editora

Les extensions installées continuent de fonctionner quand Editora est mis à jour : leurs dossiers, leurs paramètres et votre consentement restent
tels quels. Une extension cesse de se charger seulement si elle nécessite une API d’extensions plus récente que celle de votre Editora ; sa ligne indique
alors « Nécessite l’API d’extensions N », et mettre à jour Editora la fait revenir.

### Quand les changements prennent effet

Les extensions sont chargées une seule fois, au démarrage, et chaque fenêtre d’une session exécute les
extensions chargées au lancement, y compris les fenêtres que vous ouvrez plus tard. Installer,
mettre à jour, activer, désactiver ou supprimer une extension prend effet au prochain
démarrage. Le jar d’une extension en cours d’exécution reste ouvert, si bien que sa mise à jour ou sa suppression est appliquée au
prochain démarrage, avant tout chargement.

Les [langages et serveurs de langage](#languages-and-language-servers) d’une extension
font exception : ils suivent immédiatement, dans chaque fenêtre. Activer ou installer
l’extension donne son langage aux fichiers ouverts portant ses extensions de fichier et démarre son serveur quand
il en faut un ; la désactiver ou la supprimer les remet en texte brut (ou dans le langage propre à Editora)
et arrête son serveur. Une mise à jour qui attend un redémarrage conserve
les langages de la version en cours jusque-là.

Chaque ligne de **Extensions installées** indique ce qu’un redémarrage va changer, avec un
bouton **Redémarrer maintenant** à côté :

- **Redémarrer pour appliquer** : une extension que vous avez activée ou désactivée.
- **La version** *N* **s’exécute après un redémarrage** : une mise à jour qui attend de remplacer la
  version en cours.
- **Supprimée au redémarrage d’Editora** : une extension en cours d’exécution que vous avez supprimée.
- **A changé depuis que vous l’avez activée : cochez-la pour voir ce qu’elle fait maintenant** : voir
  [Sécurité](#security). Cette ligne n’a pas de bouton Redémarrer maintenant ; cochez-la pour donner de nouveau votre accord.

### La page des paramètres

**Paramètres → Extensions** comporte trois parties :

- L’avertissement indiquant que les extensions s’exécutent avec un accès complet, **Activer les extensions**, et une note
  précisant que les changements s’appliquent après un redémarrage.
- **Extensions installées** : **Recharger les extensions**, le dossier des extensions, et une ligne par
  extension avec sa case à cocher, sa version, son identifiant, **Supprimer**, tout redémarrage en attente et
  tout problème. Une extension dont le `plugin.json` ne peut pas être lu est listée avec la
  raison (et la ligne et la colonne où la lecture s’est arrêtée, quand on les connaît) et ne peut pas
  être cochée ; le texte de l’analyseur lui-même est affiché en dessous. Un langage ou un serveur de
  langage de l’extension qui n’a pas pu être utilisé (une grammaire illisible, un chemin
  hors de son dossier, un langage qu’une autre extension apporte en premier) est nommé sous sa
  ligne aussi, et dans le Journal des messages ; ses autres langages et contributions se chargent
  quand même. Sous une extension qui décore les fichiers, **Afficher les décorations** désactive ses
  couleurs, marques et problèmes (et les réactive) sans désactiver l’extension.
  Les lignes sont grisées tant que **Activer les extensions** est désactivé.
- **Parcourir et installer** : **Parcourir les extensions…**, **Installer depuis un fichier…**,
  l’**URL du registre** et **Exiger un registre signé**.

Le résultat d’une recherche ou d’une installation lancée ici s’affiche sous ses boutons, ainsi
que dans la barre d’état. Les erreurs d’installation et de registre sont des phrases dans votre
langue, dans une boîte de dialogue intitulée **Extensions** ; une extension qui ne démarre pas, ou
dont la classe principale est introuvable, est signalée dans le Journal des messages et sur sa ligne.

## Sécurité

Les extensions ne sont pas isolées dans un bac à sable : une extension activée s’exécute avec le même accès à vos
fichiers et à votre système qu’Editora lui-même. Ce qu’Editora vérifie, c’est la provenance d’une extension,
et que vous l’avez acceptée.

- **Registre signé.** Le `index.json` du registre est vérifié avec une clé publique
  Ed25519 fournie avec Editora. **Exiger un registre signé**
  (Paramètres → Extensions, activé par défaut ; **Extensions : Exiger ou non un registre signé**,
  `plugins.toggleRequireSignature`) bloque la navigation et l’installation depuis un
  registre dont la signature manque ou ne se vérifie pas. Un `.zip` que vous installez
  depuis un fichier n’est pas vérifié. Un registre à vous
  (`plugins.setRegistryUrl`) ne peut pas être signé avec cette clé : en utiliser un
  implique de désactiver cette exigence.
- **Somme de contrôle.** Une extension téléchargée depuis le registre doit correspondre au SHA-256
  indiqué dans l’index, et doit être l’extension et la version que nomme son entrée. Le
  registre et ses téléchargements passent uniquement par HTTPS. Le champ **URL du registre** et
  **Extensions : Définir l’URL du registre…** n’acceptent qu’une adresse `https://` : toute autre
  est refusée (le champ devient rouge), et le registre en usage reste le même. Un `.zip`
  installé depuis un fichier n’a pas de somme de contrôle à vérifier. La lecture d’un index de registre s’arrête
  au bout d’une minute et celle d’un téléchargement au bout de cinq minutes, si bien qu’un serveur qui
  se bloque ne peut pas figer l’installation ; une archive de plus de 128 Mo est refusée, et un
  fichier choisi aussi gros est refusé avant d’être lu.
- **Installations préparées.** Une archive est décompressée dans un dossier de préparation à côté des
  extensions, et rien ne change dans `plugins/` avant que vous ayez vu ce qu’elle fait
  et choisi **Activer**. Les dossiers de préparation laissés par un plantage sont supprimés au
  démarrage. Une installation par-dessus un dossier d’extension qui est un lien vers un dossier ailleurs
  (une extension que vous développez) est refusée.
- **Consentement.** Avant qu’une extension soit activée, une boîte de dialogue liste ce qu’elle peut faire. Chaque
  extension a son propre interrupteur d’activation, et une extension dont les capacités ne peuvent pas être
  affichées reste désactivée.
- **Le consentement appartient au dossier.** L’identifiant d’une extension est le nom de son dossier. Un
  dossier dont le `plugin.json` déclare un autre identifiant est listé avec une erreur (« renommez
  le dossier en … ») et ne se charge jamais : un second dossier ne peut donc pas s’exécuter sous le
  consentement donné à l’extension dont il a copié l’identifiant.
- **Le consentement appartient à ce qu’on vous a montré.** `plugins.json` enregistre une
  empreinte de ce qui a été déclaré avec chaque consentement : la classe principale, les noms des
  jars, chaque commande, chaque combinaison, et chaque langage et serveur de langage (sa
  commande et ses langages), mais pas le nom ni la version. Une extension
  dont la déclaration diffère de ce que vous avez accepté (une mise à jour qui ajoute du code, une
  commande, une combinaison, un langage ou un serveur) ne se charge pas ; sa ligne indique **A changé depuis que vous
  l’avez activée**, et la cocher affiche la nouvelle déclaration. Une version qui ne change que son
  numéro de version conserve votre consentement. Les entrées des extensions dont le dossier a disparu sont
  supprimées au démarrage, si bien qu’un consentement périmé ne peut pas armer ce qui apparaîtrait plus tard sous ce
  nom.
- **Agents.** Les clients MCP ne peuvent pas activer d’extensions, modifier l’exigence de registre
  signé, définir le registre, ni installer ou supprimer des extensions ; voir
  [Serveur MCP](/docs/mcp#security).

Une signature valide vous dit qui a publié le registre. Elle ne rend pas une
extension sûre.

### Ce que montre la boîte de dialogue de consentement

La boîte de dialogue liste :

- si l’extension exécute du code : sa **classe principale** et **chaque jar**
  qu’elle charge ;
- chaque **commande externe**, avec son titre, ses arguments exacts (jamais
  abrégés) et le dossier où elle s’exécute ;
- chaque **combinaison** qu’elle associe, dans la notation de votre jeu de raccourcis, avec la commande qu’elle
  remplace ou le raccourci qu’elle retire, y compris les combinaisons pour d’autres jeux de raccourcis et
  celles qui s’appliquent à tous les jeux de raccourcis n’ayant pas de combinaisons propres. Une combinaison qui
  masque un groupe de raccourcis à plusieurs touches (comme `C-c C-h` qui masque `C-c C-h p`)
  ou qui ne peut jamais se déclencher parce qu’une combinaison plus courte s’exécute d’abord (comme
  `C-c C-e` quand `C-c` est Copier) le signale ;
- chaque **serveur de langage**, avec sa ligne de commande exacte et les langages qu’il
  sert : un serveur est un programme, démarré quand vous ouvrez un fichier de ses langages ;
- chaque **langage**, avec ses extensions de fichier, ses noms de fichier et son fichier de grammaire. Une grammaire
  est une donnée, pas du code ;
- si elle ajoute des extraits ou des modèles de fichier.

Le texte du manifeste est échappé (les sauts de ligne, tabulations, caractères de contrôle et
bidirectionnels sont affichés, pas interprétés), les noms et titres sont
abrégés quand ils sont longs, la
liste défile dans une zone de hauteur fixe, et **Annuler** est le bouton par défaut.

![La boîte de dialogue Activer Word Count 1.2.0 ? : cette extension exécutera des commandes externes, avec le titre et les arguments exacts de la commande, modifiera des raccourcis clavier, C-c w vers la commande de l’extension à la place de View: Toggle Hidden Characters, et ajoutera des extraits ; une note indiquant que les extensions s’exécutent avec un accès complet, et Annuler, le bouton par défaut, et Activer](/screenshots/docs/plugin-consent.png "La boîte de dialogue de consentement d’une extension avec une commande, une combinaison et des extraits.")

## Ce qu’une extension peut faire

Une extension peut :

- **Enregistrer des commandes** (elles apparaissent dans la palette, avec les combinaisons qui leur sont
  associées) et **associer des touches** à celles-ci.
- **Ajouter une fenêtre d’outils** (à gauche / à droite / en bas) avec une interface personnalisée. Sa commande d’affichage
  s’appelle **Fenêtre d’outil :** suivi du titre de la fenêtre.
- **Ajouter des entrées au menu contextuel de l’éditeur**, dans leur propre groupe du menu, et
  des **segments de la barre d’état**, accessibles au clavier et qui nomment leur
  extension dans l’info-bulle.
- **Fournir des extraits et des modèles de fichier** qui s’ajoutent aux ensembles intégrés. L’entrée d’une
  extension remplace une entrée fournie de même nom ou identifiant, et la vôtre
  remplace les deux.
- **Exécuter des outils externes** (formateurs, lanceurs de tâches) via un sous-processus. Ce qu’affiche une
  commande déclarée apparaît dans la barre d’état et le Journal des messages.
- **Apporter un langage** : une grammaire TextMate avec ses extensions de fichier, ses marqueurs de commentaire
  et son indentation, et un serveur de langage pour celui-ci, comme vous le pouvez avec
  [vos propres langages](/docs/languages#languages-of-your-own) et
  [serveurs](/docs/lsp#language-servers-of-your-own). Voir
  [Langages et serveurs de langage](#languages-and-language-servers).
- **Décorer les fichiers** pendant la frappe : colorer des mots comme mots-clés, types ou chaînes,
  teinter une plage d’une couleur du thème, signaler des problèmes (soulignés, sur la
  barre de défilement et dans **Problèmes**, avec le nom de l’extension comme source), ajouter
  des notes en ligne, et placer dans la gouttière des marques cliquables. Elles suivent
  le texte pendant que vous modifiez et sont calculées à l’écart de votre frappe. Les couleurs d’un serveur
  de langage l’emportent sur celles d’une extension quand les deux colorent le même mot. Une
  extension dont les décorations prennent plus de dix secondes est nommée dans la barre d’état,
  et n’est plus sollicitée avant d’avoir terminé.

Les commandes et fenêtres d’outils d’une extension sont toujours dans son propre espace de noms : leurs identifiants
sont `plugin.<id>.<name>`, si bien qu’une extension ne peut pas remplacer une commande intégrée ni celle
d’une autre extension. Une commande enregistrée sans titre affiche le nom de l’extension.
Une commande, une entrée de menu ou un segment d’état qui échoue est signalé avec le nom de
l’extension.

Vos propres raccourcis l’emportent toujours sur ceux d’une extension. Une combinaison qu’une extension prend à
une autre commande est nommée dans la barre d’état quand l’extension se charge.

## Écrire une extension

Une extension est un dossier contenant un manifeste `plugin.json` et, éventuellement, un jar Java
et des répertoires `snippets/` / `templates/`. Les extensions les plus simples sont purement
**déclaratives** (commandes qui exécutent une commande shell, raccourcis, dossiers de ressources) ;
les plus riches implémentent l’interface `Plugin` avec l’API exportée
`com.editora.plugin`.

L’`id` du manifeste, s’il est donné, doit être le nom du dossier : lettres ASCII,
chiffres, `-`, `_` et `.`, commençant par une lettre ou un chiffre, ne se terminant pas par un point,
et pas un nom de périphérique Windows comme `con` ou `com1`. Son `keymap` associe des
combinaisons dans tous les jeux de raccourcis ; `keymaps` donne les combinaisons d’un seul jeu de raccourcis
(`emacs`, `cua`, `vscode`, `intellij` ou `sublime`), utilisées **à la place de**
`keymap` tant que ce jeu de raccourcis est actif :

```json
{
  "keymap": { "C-M-S-e": "insertStamp" },
  "keymaps": { "emacs": { "C-c C-x s": "insertStamp" } }
}
```

Un nom de commande seul (`insertStamp`) est une commande propre à l’extension ; un identifiant avec des points est
une commande intégrée. Les combinaisons n’ont pas le même sens selon le jeu de raccourcis (`C-c` copie en CUA mais
commence un préfixe en Emacs), si bien qu’une seule table à plat leur convient rarement à tous.

### Langages et serveurs de langage

Une extension apporte des langages avec `"languages"` et des serveurs de langage avec
`"languageServers"` dans son `plugin.json`, chaque entrée écrite comme dans
[`languages.json`](/docs/languages#languages-of-your-own) et
[`language-servers.json`](/docs/lsp#language-servers-of-your-own). Aucun code n’est
nécessaire :

```json
{
  "id": "gemtext",
  "name": "Gemtext",
  "version": "1.0.0",
  "languages": [
    {
      "id": "gemtext",
      "name": "Gemtext",
      "grammar": "grammars/gemtext.tmLanguage.json",
      "extensions": ["gmi", "gemini"],
      "indentation": "none"
    }
  ],
  "languageServers": [
    { "id": "gemini-ls", "command": ["bin/gemini-ls", "--stdio"], "languages": ["gemtext"] }
  ]
}
```

- Une `grammar` est un chemin à l’intérieur du dossier de l’extension. Un chemin absolu, un `..`
  et un lien qui mène hors du dossier sont refusés.
- La `command` d’un serveur est un programme de votre `PATH` (`"zls"`), un chemin vers un programme
  (`"/usr/bin/zls"`), ou un programme fourni par l’extension, sous forme de chemin relatif à son dossier
  (`"bin/gemini-ls"`), qui doit rester à l’intérieur de celui-ci.
- Une extension ajoute des langages ; elle ne peut pas remplacer ceux d’Editora. Son langage ne peut pas prendre
  l’identifiant ou la portée de grammaire d’un langage d’Editora, ni une extension de fichier ou un nom de fichier
  qu’Editora attribue à un autre langage, et son serveur ne peut pas prendre un langage que sert l’un des serveurs
  d’Editora.
- Vos propres entrées l’emportent : un langage, une extension de fichier, un nom de fichier ou un identifiant de serveur à vous
  remplace celui de l’extension. De deux extensions qui apportent le même identifiant de langage,
  la même extension de fichier, le même nom de fichier ou le même serveur, la première par identifiant d’extension l’obtient, et la ligne
  de l’autre le signale.
- Une portée de grammaire appartient à un seul langage : un langage d’extension dont la grammaire a la
  portée de l’un de vos langages, ou de celui d’une extension antérieure, est laissé de côté, et
  sa ligne le signale.
- Les versions plus anciennes d’Editora ignorent ces champs : une telle extension s’y charge sans ses
  langages. Ils ne nécessitent pas d’`apiVersion` plus récente.

Le dépôt [`examples/gemtext-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/gemtext-plugin)
contient une extension avec une grammaire et rien d’autre.

Le `start` d’une extension Java s’exécute sur le thread JavaFX à l’ouverture de chaque fenêtre : il
doit donc rendre la main rapidement. Editora le chronomètre : celui qui prend 250 ms ou plus est nommé dans
le Journal des messages, sur sa ligne des Paramètres et dans le Doctor. Si `start` lève une exception, ce
qu’il avait ajouté (commandes, combinaisons, fenêtres d’outils, entrées de menu, segments d’état) est
retiré et son `stop` est appelé. Les appels à l’API d’extensions doivent se faire sur le thread
JavaFX : depuis un autre thread, une écriture lui est confiée et une lecture lève une exception.

`activeEditor()` renvoie le tampon actif au moment de l’appel, et reste
sur celui-ci : un formateur qui termine sur un thread de travail écrit dans le fichier sur lequel il a
commencé, jamais dans l’onglet qui se trouve devant à ce moment-là. Une fois cet onglet
fermé, il se lit comme vide et ignore les écritures ; redemandez l’onglet courant.
`caretLine()` compte depuis le haut du fichier, y compris dans un tampon restreint.

Partez de l’**[Example Plugin](https://github.com/adriandeleon/editora-plugins/tree/main/plugins/example)**,
qui utilise tous les points d’extension. La copie dans le dépôt d’Editora
([`examples/example-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/example-plugin))
associe Ctrl+Alt+Shift+E et Ctrl+Alt+Shift+Y, des combinaisons libres dans tous les
jeux de raccourcis. Lisez le guide complet de création dans
[`docs/plugins.md`](https://github.com/adriandeleon/Editora/blob/master/docs/plugins.md).

## Publication

Le registre officiel est
[adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins),
un `index.json` sélectionné avec soin, plus le code source de chaque extension et un `.zip` téléchargeable
(vérifié par sha-256 à l’installation). Ouvrez-y une pull request pour ajouter la vôtre. L’`id`
et la `version` de chaque entrée doivent correspondre au `plugin.json` contenu dans son archive.

Une extension du registre dont la fonction a été intégrée à Editora est retirée : une copie installée
est supprimée au démarrage et son identifiant n’est plus jamais listé, installé ni chargé.
Retirées jusqu’ici :

- l’extension GnuPG (`gpg-tools`), puisque les
  [fichiers chiffrés](/docs/encrypted-files) sont intégrés ; son chemin gpg et son dernier
  destinataire sont conservés ;
- l’extension Markdown TOC (`markdown-toc`), puisque **Markdown : Insérer/mettre à jour la table
  des matières** (`markdown.toc`) est intégré ; elle n’avait rien à conserver.

## Dépannage

### Une extension ne fait rien

Regardez d’abord sa ligne dans **Paramètres → Extensions**. Une extension qui ne s’est pas chargée
en donne la raison : son `plugin.json` n’a pas pu être lu, sa classe principale est introuvable,
elle n’a pas démarré, ou elle a changé depuis que vous l’avez activée. Une ligne qui indique
qu’un redémarrage changera quelque chose signifie que l’extension que vous voyez n’est pas encore celle qui
s’exécute. La section **Extensions** du Doctor (**Affichage : Doctor**) liste les
extensions qui n’ont pas pu se charger ou démarrer, et une extension qui ne démarre pas est aussi
nommée dans le Journal des messages.

### La combinaison d’une extension ne fait rien

Vos propres raccourcis l’emportent sur ceux d’une extension : un raccourci à vous sur la même
combinaison la masque. Une extension peut aussi donner des combinaisons pour un seul jeu de raccourcis (voir
[Écrire une extension](#writing-a-plugin)), qui ne font rien dans un autre jeu de raccourcis.
Une combinaison à plusieurs touches dont la première touche exécute une commande dans votre jeu de raccourcis ne se déclenche jamais :
`C-c C-e` ne fait rien dans un jeu de raccourcis où `C-c` est Copier. La boîte de dialogue de consentement
et la barre d’état le signalent quand l’extension l’associe. La commande reste de toute façon dans
la palette.

### Si une extension empêche le démarrage

Démarrez Editora avec [`--disable-plugins`](/docs/cli#flags) pour ne charger aucune extension pendant
cette session ; rien n’est enregistré, et Paramètres → Extensions et le Doctor indiquent que l’option est
active. Désactivez ensuite l’extension ou supprimez-la, puis redémarrez. **Redémarrer maintenant** depuis
cette session démarre Editora sans l’option.

La section **Extensions** du Doctor indique combien d’extensions s’exécutent et combien sont
installées, et a une ligne pour chaque extension qui n’a pas pu se charger, n’a pas pu démarrer,
ou a démarré lentement, avec un lien vers Paramètres → Extensions.
