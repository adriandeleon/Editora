---
title: Fichiers chiffrés
description: "Ouvrez, modifiez et enregistrez des fichiers .gpg, .pgp et .asc chiffrés avec GnuPG comme le texte qu’ils contiennent, choisissez qui peut les lire, et signez et vérifiez du texte, avec votre propre gpg."
source: 3922f7f8a88d
---

Editora ouvre les fichiers chiffrés avec [GnuPG](https://gnupg.org/) comme le texte
qu’ils contiennent et les enregistre à nouveau chiffrés. Ouvrez `notes.md.gpg` et vous modifiez un
fichier Markdown, avec la coloration et l’aperçu Markdown ; enregistrez et le fichier
sur le disque est chiffré pour les mêmes personnes, dans le même format, qu’avant. Le
texte en clair n’est jamais écrit sur le disque, et Editora le tient à l’écart des endroits où il
copierait sinon le texte d’un fichier ouvert.

Editora utilise le `gpg` que vous avez installé, sur cette machine, avec votre propre
trousseau, vos paramètres de confiance, vos cartes à puce et votre cache de phrases secrètes. Il ne vous demande jamais
d’exporter une clé. Si GnuPG n’est pas encore installé, voir
[Installer GnuPG](#install-gnupg).

## Ouvrir un fichier chiffré

Un fichier dont le nom finit par `.gpg`, `.pgp` ou `.asc` et dont le contenu est un
message OpenPGP chiffré s’ouvre déchiffré. Le nom sans l’extension de chiffrement
détermine le langage : `notes.md.gpg` est du Markdown, `config.yaml.asc`
est du YAML, `secrets.gpg` est du texte brut. Editora reconnaît les fichiers chiffrés à leur
nom, donc un fichier chiffré avec une autre extension s’ouvre comme un fichier ordinaire
(binaire).

Un fichier `.asc` qui n’est pas un message chiffré s’ouvre comme le texte qu’il est. Quand
il contient une clé publique OpenPGP, un bandeau propose **Importer la clé**.

Quand vous ouvrez un fichier chiffré, GnuPG peut vous demander votre phrase secrète (voir
[Phrases secrètes](#passphrases)). Editora déchiffre en arrière-plan ; l’onglet affiche
**Déchiffrement…** avec un bouton **Annuler** jusqu’à ce que ce soit fait.

### Le cadenas et l’élément d’état Chiffré

L’onglet d’un fichier chiffré porte un cadenas, et la barre d’état indique pour qui le fichier
est chiffré :

| Élément d’état | Signification |
| --- | --- |
| **Chiffré · 2** | Chiffré pour les clés publiques de deux personnes. |
| **Chiffré · Phrase secrète** | Chiffré avec une phrase secrète. |
| **Chiffré · 2 (non enregistré)** | Vous avez changé les destinataires ; le changement s’applique à l’enregistrement. |
| **Verrouillé** | L’onglet est verrouillé : son texte n’est pas déchiffré. |

Cliquez sur l’élément, ou lancez **Chiffrement : Afficher les détails du chiffrement**
(`crypto.showInfo`), pour la fiche de détails, **Chiffré avec GnuPG** :

- **Lisible par** : chaque personne pour qui le fichier est chiffré, marquée **Vous** pour
  vos propres clés, et **Vérifiée** ou **Non vérifiée** selon vos paramètres de confiance
  GnuPG. Une personne dont la clé publique n’est pas dans votre trousseau est marquée
  **Clé absente du trousseau** ; un fichier à phrase secrète affiche **Toute personne ayant la
  phrase secrète**.
- **Fichier**, **Format** (**Binaire (.gpg)** ou **ASCII armor (.asc)**) et
  **Signature**, quand le fichier est signé.
- **Récupération après plantage** : **Désactivée pour les fichiers chiffrés** (voir
  [Ce qu’Editora tient à l’écart](#what-editora-keeps-out-of-an-encrypted-file)).

La fiche a les boutons **Modifier les destinataires…**, **Retirer le chiffrement…** et **Verrouiller le fichier**.

![release.md.gpg ouvert comme Markdown avec un cadenas sur son onglet et Chiffré · 2 dans la barre d’état, et la fiche Chiffré avec GnuPG : Lisible par Ada, marquée Vous et Vérifiée, et Sam, Vérifiée ; Format Binaire (.gpg) ; Récupération après plantage Désactivée pour les fichiers chiffrés ; et les boutons Modifier les destinataires…, Retirer le chiffrement… et Verrouiller le fichier](/screenshots/docs/encrypted-details.png "Un fichier Markdown chiffré et sa fiche de détails.")

### Onglets verrouillés

Un onglet dont le fichier n’est pas déchiffré est *verrouillé* : il montre ce qui s’est passé et
l’étape suivante au lieu des octets du fichier.

| L’onglet indique | Pourquoi | Bouton |
| --- | --- | --- |
| *Vous avez annulé la demande de phrase secrète.* | Vous avez fermé la demande de GnuPG. | **Déchiffrer** |
| *Cette phrase secrète n’a pas ouvert le fichier.* | Mauvaise phrase secrète. | **Réessayer** |
| *Aucune de vos clés ne peut ouvrir ce fichier.* | Le fichier n’est chiffré pour aucune clé secrète de cette machine. | (aucun) |
| *GnuPG n’a aucun moyen de demander votre phrase secrète ici.* | gpg-agent n’a aucune demande qu’il puisse afficher. | **Déchiffrer** (Editora demande) |
| *GnuPG n’est pas installé* | Editora ne trouve pas `gpg`. L’onglet indique comment l’installer sur votre système. | **Ouvrir Doctor**, **Définir le chemin de gpg…** |
| *Le fichier déchiffré n’est pas du texte.* | Une image, une archive ou un autre fichier binaire chiffré. | **Déchiffrer vers un fichier…** |
| *Ce fichier est trop volumineux pour être déchiffré dans l’éditeur.* | Plus de 8 Mo. | **Déchiffrer vers un fichier…** |
| *GnuPG n’a pas pu déchiffrer le fichier.* | Tout autre cas ; **Détails** affiche le message de GnuPG lui-même. | **Réessayer** |

Un onglet verrouillé a généralement aussi **Afficher le texte chiffré** : un fichier en armure ASCII affiche
son armure dans l’onglet, un fichier binaire s’ouvre dans une vue hexadécimale.

**Les onglets restaurés restent verrouillés.** Les onglets restaurés de votre dernière session sont verrouillés
jusqu’à ce que vous les déchiffriez, pour que le démarrage ne demande jamais
une série de phrases secrètes. Un tel onglet indique *Appuyez sur Entrée pour déchiffrer. Fermer l’onglet
ne garde rien.* Appuyez sur Enter, ou cliquez sur **Déchiffrer**.

**Chiffrement : Verrouiller le fichier** (`crypto.lockFile`), aussi dans le menu contextuel de l’onglet
et sur la fiche de détails, range un fichier chiffré ouvert : son texte quitte la
mémoire jusqu’à ce que vous le déchiffriez à nouveau. Enregistrez d’abord le fichier ; Editora ne verrouille pas un
fichier qui a des modifications non enregistrées.

Quand un fichier chiffré ouvert change sur le disque, Editora le recharge de la manière habituelle
et déchiffre le nouveau contenu.

![Un onglet verrouillé pour vendor.yaml.gpg : un cadenas, vendor.yaml.gpg est verrouillé, Chiffré pour Release Team, Aucune de vos clés ne peut ouvrir ce fichier, un bouton Afficher le texte chiffré et un lien Détails ; la barre d’état affiche Verrouillé](/screenshots/docs/encrypted-locked.png "Un fichier chiffré pour quelqu’un d’autre reste verrouillé.")

## Chiffrer un fichier

**Chiffrement : Chiffrer le fichier…** (`crypto.encryptFile`) chiffre le fichier actif.
Elle se trouve dans **Outils ▸ Chiffrement**, et
**Chiffrer…** est dans le menu contextuel d’un onglet et dans le menu contextuel d’un fichier dans
l’arborescence Projet. Elle ouvre le [sélecteur de destinataires](#the-recipient-picker),
puis écrit le fichier chiffré à côté de l’original : `notes.md` devient
`notes.md.gpg`, ou `notes.md.asc` quand vous choisissez le format **ASCII armor (.asc)**.
L’onglet passe au fichier chiffré.

L’original en clair reste sur le disque jusqu’à ce que vous décidiez. Un bandeau le signale et propose
**Mettre l’original à la corbeille** ou **Le garder** ; quand Git suit l’original, le
bandeau ajoute que Git en garde aussi les versions précédentes. Quand
l’[Historique local](/docs/local-history) contient des copies en clair de
l’original, le bandeau indique combien et propose **Supprimer l’historique…**, qui demande
confirmation avant de les supprimer.

**Enregistrer sous** un nom finissant par `.gpg` ou `.asc` chiffre aussi : Editora ouvre
le sélecteur avant d’écrire. Un onglet sans titre est chiffré de cette façon.

## Le sélecteur de destinataires

Le sélecteur choisit qui peut ouvrir le fichier. Il a deux modes, **Clés publiques**
et **Phrase secrète**.

**Clés publiques** liste les clés de votre trousseau GnuPG : vos propres clés d’abord, puis
les personnes pour qui vous avez chiffré le plus récemment, puis tous les autres par nom. Tapez pour
rechercher par nom, adresse e-mail ou ID de clé, déplacez-vous avec ↑ et ↓, sélectionnez avec Space, validez
avec Enter et annulez avec Esc. Vous pouvez choisir plusieurs personnes à la fois ; chacune
peut ouvrir le fichier avec sa propre clé secrète.

![Le sélecteur Chiffrer README.md en mode Clés publiques : Ada Lovelace et Sam Rivera cochés et affichés comme pastilles, Release Team non coché, une clé de signature seule grisée en bas, un menu Format et un bouton Chiffrer pour 2 personnes](/screenshots/docs/encrypt-recipients.png "Le sélecteur de destinataires avec deux personnes choisies ; une clé qui ne peut que signer est listée en dernier.")

- **Votre propre clé est incluse par défaut**, pour que vous puissiez rouvrir le fichier.
  Désactivez cela dans [Paramètres ▸ Chiffrement](#settings) (**Toujours inclure ma
  clé**). Si vous laissez votre clé de côté, le sélecteur avertit *Vous ne pourrez pas
  ouvrir ce fichier vous-même.* et son bouton devient **Chiffrer sans ma clé**.
- **Les clés que vous n’avez pas vérifiées** sont marquées **Non vérifiée**. Quand vous en choisissez
  une, le sélecteur affiche son empreinte complète et vous demande de la comparer avec
  son propriétaire avant de partager des secrets.
- **Les clés qui ne peuvent pas chiffrer** sont listées en dernier avec la raison : **Expirée**,
  **Révoquée**, **Désactivée**, **Invalide** ou **Signature seulement**.
- **Importer une clé publique…** ajoute une clé depuis un fichier sans quitter le sélecteur.

Sans aucune clé, le sélecteur le signale et propose **Utiliser une phrase
secrète** et **Importer une clé publique…**.

**Phrase secrète** chiffre avec une phrase secrète au lieu de clés (chiffrement
symétrique) : toute personne ayant la phrase secrète peut ouvrir le fichier. Tapez-la deux fois.
Editora garde la phrase secrète en mémoire tant que le fichier est ouvert, pour que l’enregistrement
ne la redemande pas, et l’oublie quand vous fermez l’onglet.

Quand vous chiffrez un fichier, le sélecteur propose aussi le **Format** : **Binaire
(.gpg)** ou **ASCII armor (.asc)**, la forme texte que vous pouvez coller dans un e-mail.

### Destinataires par défaut d’un dossier : .gpg-id

Un dossier peut nommer ses destinataires par défaut dans un fichier `.gpg-id` : un ID de clé ou
une empreinte par ligne, le format qu’utilise le gestionnaire de mots de passe
[`pass`](https://www.passwordstore.org/). Quand vous chiffrez un fichier qui n’est pas encore chiffré,
le sélecteur commence avec les personnes du `.gpg-id` le plus proche, dans le dossier du
fichier ou au-dessus (plus votre propre clé). Ainsi, un magasin de mots de passe ouvert dans Editora
chiffre les nouvelles entrées pour les mêmes personnes que `pass`.

Pour un fichier sur cet ordinateur, le sélecteur a une case à cocher **Utiliser ces destinataires pour les nouveaux
fichiers de *dossier*/** qui écrit le `.gpg-id` du dossier.

### Changer qui peut lire un fichier

**Chiffrement : Modifier les destinataires…** (`crypto.changeRecipients`) ouvre le sélecteur
pour le fichier chiffré actif, en partant de ses destinataires actuels. Le changement
s’applique au prochain enregistrement (le bouton du sélecteur devient **Appliquer à l’enregistrement**,
et l’élément d’état affiche *(non enregistré)*). Lancer **Chiffrer le fichier…** sur un fichier qui
est déjà chiffré fait la même chose.

## Enregistrer un fichier chiffré

**L’enregistrement chiffre à nouveau le fichier** pour ses destinataires, dans son format (binaire ou
armure ASCII), avant que quoi que ce soit n’atteigne le disque : la sauvegarde et les étapes de
sécurité de l’enregistrement d’Editora ne voient jamais que les octets chiffrés.

**Un enregistrement qui ne peut pas être chiffré n’écrit rien.** L’onglet affiche un bandeau qui
commence par *Non enregistré.* et dit pourquoi, par exemple :

- *La clé publique de … n’est pas dans votre trousseau, le fichier ne peut donc pas être chiffré
  pour cette personne. Importez la clé, ou modifiez les destinataires.*
- *Ce fichier s’ouvre avec une phrase secrète qu’Editora n’a pas. Choisissez-en une
  avec Modifier les destinataires.*
- *La clé d’un destinataire ne peut pas chiffrer : elle a expiré, a été révoquée ou ne sert
  qu’à signer.*
- *GnuPG n’est pas installé, le fichier n’a donc pas pu être chiffré.*

Vos modifications restent dans l’onglet ; corrigez la cause et enregistrez à nouveau.

**Enregistrer sous un nom en clair demande d’abord.** Enregistrer le texte d’un fichier chiffré sous un
nom sans `.gpg`, `.pgp` ou `.asc` affiche *Enregistrer sans chiffrement ?* : le nouveau
fichier est du texte en clair que toute personne pouvant lire le dossier peut lire. Cliquez sur **Enregistrer
sans chiffrement** pour continuer ; l’original chiffré reste tel quel. Enregistrer
sous un autre nom en `.gpg` ou `.asc` garde le fichier chiffré, dans le format qu’indique le
nouveau nom.

**Chiffrement : Retirer le chiffrement…** (`crypto.removeEncryption`) fait la même chose
volontairement : après confirmation, il enregistre le texte comme le fichier en clair à côté
(`notes.md.gpg` → `notes.md`) et l’onglet devient ce fichier.

## Commandes de chiffrement

Toutes se trouvent dans **Outils ▸ Chiffrement** et dans la palette de commandes. Le mode interface
simple n’a pas de menu Outils, elles sont donc dans la palette.

| Action | Commande |
| --- | --- |
| Chiffrer le fichier actif | `crypto.encryptFile` |
| Changer pour qui le fichier actif est chiffré | `crypto.changeRecipients` |
| Enregistrer le fichier chiffré actif en texte clair | `crypto.removeEncryption` |
| Verrouiller le fichier chiffré actif | `crypto.lockFile` |
| Afficher la fiche de détails du chiffrement | `crypto.showInfo` |
| Chiffrer le texte sélectionné | `crypto.encryptSelection` |
| Déchiffrer le message en armure sous le curseur | `crypto.decryptBlock` |
| Écrire le contenu déchiffré dans un fichier | `crypto.decryptToFile` |
| Signer en clair le texte actif | `crypto.clearSign` |
| Écrire une signature détachée pour le fichier actif | `crypto.signDetached` |
| Vérifier une signature | `crypto.verifySignature` |
| Importer des clés publiques dans votre trousseau | `crypto.importPublicKey` |
| Déchiffrer le fichier verrouillé de l’onglet actif (son bouton **Déchiffrer** ou **Réessayer**) | `crypto.decryptLocked` |
| Arrêter un déchiffrement en cours | `crypto.cancelDecrypt` |
| Mettre à la corbeille l’original non chiffré que nomme le bandeau de l’onglet | `crypto.trashOriginal` |
| Définir le programme `gpg` | `crypto.setGpgPath` |
| Modifier un paramètre de chiffrement depuis la palette | `crypto.changeSetting` |

Aucune n’a de touche par défaut ; associez-en une dans [Clavier et raccourcis](/docs/keymaps/).

### Une partie d’un texte

**Chiffrement : Chiffrer la sélection…** (`crypto.encryptSelection`) remplace le
texte sélectionné par un message en armure ASCII pour les personnes que vous choisissez, par
exemple un secret dans une note ou un e-mail par ailleurs en clair. Si le texte change
pendant que GnuPG travaille, rien n’est remplacé.

**Chiffrement : Déchiffrer le bloc sous le curseur** (`crypto.decryptBlock`) déchiffre le
message en armure (`-----BEGIN PGP MESSAGE-----` … `-----END PGP MESSAGE-----`)
dans lequel se trouve le curseur et affiche son texte dans une fiche **Message déchiffré** en lecture seule
avec **Copier**, **Remplacer le bloc par le texte** et **Fermer** (`crypto.copyPeeked`,
`crypto.replacePeeked`). Remplacer dans un
fichier chiffré est sans risque : l’enregistrement chiffre à nouveau tout le fichier. Remplacer dans un
fichier en clair met le secret en clair dans ce fichier, et la fiche le signale.

**Chiffrement : Déchiffrer vers un fichier…** (`crypto.decryptToFile`) écrit le contenu déchiffré
d’un fichier chiffré dans un fichier que vous choisissez, pour un contenu qui n’est pas du texte ou
est trop volumineux à modifier. Elle fonctionne aussi sur un onglet verrouillé.

### Clés

**Chiffrement : Importer une clé publique…** (`crypto.importPublicKey`) ajoute les clés publiques
d’un fichier que vous choisissez, ou du fichier `.asc` ouvert, à votre trousseau GnuPG,
et indique combien étaient nouvelles. Une clé publique `.asc` ouverte propose aussi **Importer
la clé** dans un bandeau.

### Signatures

La signature utilise votre clé secrète, donc GnuPG peut demander sa phrase secrète.

- **Chiffrement : Signer le texte en clair** (`crypto.clearSign`) enveloppe le texte actif dans
  une signature en clair (`-----BEGIN PGP SIGNED MESSAGE-----`) : le texte reste
  lisible, et toute personne ayant votre clé publique peut vérifier qu’il n’a pas changé.
- **Chiffrement : Signer le fichier (signature détachée)** (`crypto.signDetached`) écrit
  `file.asc` à côté du fichier enregistré, une signature séparée que d’autres peuvent vérifier. Enregistrez
  d’abord le fichier, pour que la signature corresponde à ce qui est sur le disque.
- **Chiffrement : Vérifier la signature** (`crypto.verifySignature`) vérifie un
  texte signé en clair, le fichier actif d’après le `.asc` ou le `.sig` à côté de lui,
  ou, dans un fichier de signature ouvert, le fichier qu’il signe. Le résultat nomme le signataire
  et indique si la signature est valide, si sa clé est vérifiée, et
  si la signature ou la clé a expiré ou a été révoquée. Une *Signature invalide*
  signifie que le texte a changé après avoir été signé.

## Phrases secrètes

Par défaut, **GnuPG demande les phrases secrètes** avec la propre demande de gpg-agent (son
*pinentry*), et le cache de phrases secrètes de GnuPG fonctionne comme dans un terminal.
Editora ne voit jamais la phrase secrète.

**Editora demande** dans sa propre fenêtre, et transmet la phrase secrète directement à GnuPG
sans la garder, quand :

- gpg-agent ne peut pas afficher de demande ici, parce que son pinentry a besoin d’un terminal ou
  qu’il n’y en a pas. La demande le signale.
- le fichier est chiffré avec une phrase secrète seulement. Editora garde cette phrase secrète
  en mémoire tant que l’onglet est ouvert, pour que l’enregistrement ne la redemande pas, et l’oublie
  quand vous fermez l’onglet.
- vous choisissez **Editora** comme **Demande de phrase secrète** dans
  [Paramètres ▸ Chiffrement](#settings).

Pour utiliser la boîte de dialogue de GnuPG plutôt qu’un pinentry en terminal, installez un pinentry
graphique (`pinentry-mac`, `pinentry-gnome3` ou `pinentry-qt`) et définissez
`pinentry-program` dans `~/.gnupg/gpg-agent.conf`. La ligne **Demande de phrase secrète** de Doctor
indique lequel gpg-agent utilise.

![La demande de phrase secrète d’Editora au-dessus de l’onglet de wifi.txt.gpg, un fichier chiffré avec une phrase secrète seulement : Saisissez la phrase secrète de wifi.txt.gpg, un champ de phrase secrète, et les boutons Annuler et Déchiffrer](/screenshots/docs/encrypted-passphrase.png "Un fichier à phrase secrète seule : Editora demande lui-même la phrase secrète.")

## Ce qu’Editora tient à l’écart d’un fichier chiffré

Tant qu’un fichier chiffré est ouvert, Editora traite son texte comme sensible et le tient
à l’écart de tout ce qu’il écrirait ou enverrait sinon ailleurs :

- **Pas de récupération après plantage.** Editora ne garde aucune copie de récupération des
  modifications non enregistrées d’un fichier chiffré, elles sont donc perdues si Editora plante. Enregistrez souvent, ou activez
  l’enregistrement automatique. (Une copie prise avant que le fichier ne soit chiffré est supprimée.)
- **Pas d’historique local.** Rien n’est enregistré pour les fichiers chiffrés. Un fichier `.asc`
  qui n’est pas un message chiffré, comme une clé publique ou une signature,
  est enregistré comme n’importe quel autre fichier texte.
- **Les signets et les points d’arrêt** ne gardent que les numéros de ligne, pas le texte de la ligne.
- **Pas de notes personnelles** : une note garde une copie non chiffrée du texte qu’elle
  concerne.
- **Pas de serveurs de langage**, sauf si vous activez **Laisser les serveurs de langage lire les fichiers
  chiffrés** dans Paramètres ▸ Chiffrement. Un serveur de langage reçoit tout le texte
  déchiffré et peut le garder dans ses propres caches ou journaux.
- **Pas d’agents, de clients MCP ni d’actions IA** : l’agent intégré et les clients MCP
  ne peuvent pas lire le fichier, et les actions IA n’envoient son texte nulle part.
- **Pas d’aperçu en direct HTML** : une page chiffrée n’a pas de globe, le texte déchiffré
  n’atteint jamais le serveur d’aperçu, et les fichiers `.gpg`, `.asc` et `.pgp` ne sont
  jamais servis, puisque tout script qu’exécute une page en aperçu pourrait les lire. Cela
  couvre un fichier que vous chiffrez pendant que l’aperçu tourne : après **Chiffrer le fichier…**,
  l’ancienne adresse ne sert que le fichier non chiffré resté sur le disque, si vous l’avez gardé,
  jamais vos modifications (voir [Aperçu en direct HTML](/docs/html-live-preview#encrypted-files)).
- **Pas de barres de modification Git ni de blame**, pas d’aperçus de diagrammes (ils passent par des
  fichiers temporaires ; les blocs Mermaid d’un fichier Markdown chiffré s’affichent comme du code),
  et Remplacer dans les fichiers ne réécrit pas les fichiers chiffrés qui ne sont pas ouverts.
- **L’export, l’impression et les outils externes demandent d’abord**, une fois par onglet : exporter ou
  imprimer écrit le texte en clair, et un outil externe reçoit le texte
  déchiffré.

Les fichiers chiffrés sur un [hôte distant](/docs/remote/), dans un conteneur ou dans WSL sont
lus et écrits sous forme d’octets chiffrés ; ils sont déchiffrés sur votre ordinateur, là où
se trouvent vos clés.

## Paramètres

**Paramètres ▸ Chiffrement** :

| Paramètre | Ce qu’il fait |
| --- | --- |
| **Chemin de gpg** | Laissez vide pour chercher `gpg` dans le PATH et dans les dossiers d’installation habituels (GPG Suite, Gpg4win, Git for Windows). La page indique quel `gpg` a été trouvé. |
| **Toujours inclure ma clé** | Activé par défaut : un fichier que vous chiffrez pour d’autres personnes est aussi chiffré pour vous. |
| **Demande de phrase secrète** | **GnuPG (gpg-agent)** (par défaut) ou **Editora**. Editora demande toujours pour les fichiers à phrase secrète seule, et chaque fois que GnuPG ne peut pas afficher sa propre demande. |
| **Laisser les serveurs de langage lire les fichiers chiffrés** | Désactivé par défaut. |

## Doctor

**Affichage : Doctor** a une section **Chiffrement** avec deux lignes :

- **GnuPG** : le `gpg` qu’utilise Editora et sa version, ou *Non installé. Seuls les
  fichiers chiffrés en ont besoin.*
- **Demande de phrase secrète** : le pinentry qu’utilise gpg-agent. Un avertissement signifie que GnuPG
  ne peut pas afficher sa demande dans Editora (un pinentry en terminal, ou aucun), donc Editora
  demande à sa place ; il indique comment en installer un graphique. Avec **Editora**
  choisi dans les Paramètres, la ligne indique *Editora demande (Paramètres)*.

## Installer GnuPG

GnuPG n’est nécessaire que pour les fichiers chiffrés. Installez-le, puis rouvrez le fichier (ou
cliquez sur **Déchiffrer**) ; si Editora ne le trouve toujours pas, définissez **Chemin de gpg** dans
Paramètres ▸ Chiffrement.

- **macOS** : `brew install gnupg` avec [Homebrew](https://brew.sh/), ou installez
  [GPG Suite](https://gpgtools.org/), qui inclut une boîte de dialogue graphique de phrase secrète.
  Le GnuPG de Homebrew vient généralement avec un pinentry en terminal, donc Editora
  demande lui-même les phrases secrètes ; pour la boîte de dialogue de GnuPG,
  `brew install pinentry-mac` puis définissez-le comme `pinentry-program` dans `~/.gnupg/gpg-agent.conf`.
- **Linux** : installez le paquet `gnupg` : `sudo apt install gnupg` sur Debian
  et Ubuntu, `sudo dnf install gnupg2` sur Fedora. La plupart des bureaux l’ont déjà,
  avec un pinentry graphique.
- **Windows** : installez [Gpg4win](https://www.gpg4win.org/). Editora trouve aussi
  le `gpg` fourni avec Git for Windows.

Si vous n’avez pas encore de clé, créez-en une avec `gpg --full-generate-key` (ou
Kleopatra sous Windows, GPG Keychain sous macOS), ou chiffrez plutôt avec une phrase
secrète.

## L’extension GnuPG

Le chiffrement fait partie d’Editora, ce n’est pas une extension. L’extension `gpg-tools` du registre
est retirée : voir les [extensions retirées](/docs/plugins#publishing).
