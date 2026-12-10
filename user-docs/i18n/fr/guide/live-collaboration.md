---
title: Live Collab
description: "Modifiez le même projet avec d’autres personnes en temps réel, chacune dans son propre Editora, avec ses curseurs, son nom et les fonctions de langage — sans compte et sans serveur de notre part."
source: f4feeb5c2ce2
---

Live Collab permet à plusieurs personnes de modifier les mêmes fichiers en même temps, chacune
dans sa propre copie d’Editora sur son propre ordinateur. Chacun voit les curseurs
et les sélections des autres dans leur couleur, avec leur nom, et ce qu’ils viennent de taper
reste teinté un moment.

Une personne **héberge** : son projet et ses fichiers sont ceux que l’on modifie,
enregistrés sur son disque. Les autres **rejoignent** la session avec un lien d’invitation et une clé SSH.
Il n’y a ni compte Editora ni serveur Editora : les invités se connectent directement à
l’hôte, ou par un hôte SSH sur lequel vous pouvez tous vous connecter, et la connexion
est chiffrée de bout en bout.

| Action | Commande |
| --- | --- |
| Partager le projet de cette fenêtre | `collab.shareProject` |
| Partager le projet via un hôte SSH | `collab.shareProjectSsh` |
| Partager seulement le fichier actif | `collab.share` |
| Copier une nouvelle invitation | `collab.copyInvite` |
| Rejoindre | `collab.join` |
| Arrêter le partage, ou quitter | `collab.stop` |
| La fenêtre d’outils Live Collab | `tool.collaboration` |

## Héberger

Ouvrez le projet et exécutez **Live Collab : Partager le projet**. Editora commence à
écouter et copie un lien d’invitation dans le presse-papiers ; envoyez-le à un invité.
Chaque lien vaut pour une personne, une fois, pendant dix minutes : **Copier l’invitation**
en crée un autre.

Quand un invité arrive, Editora vous demande s’il faut le laisser entrer : comme
**éditeur**, comme **spectateur** qui ne fait que regarder, ou pas du tout. Il affiche le nom
que l’invité a donné et l’empreinte de sa clé SSH, et peut mémoriser la clé pour que la même
personne entre la fois suivante sans demander. Un invité attend votre réponse trois minutes ;
passé ce délai, la question se ferme, et y répondre en retard ne laisse entrer personne. Un
nom contenant des sauts de ligne ou d’autres caractères de contrôle est nettoyé, et un nom contenant le
`·` du nom d’un agent IA le perd, si bien qu’aucun invité ne peut se faire passer pour l’agent de quelqu’un.

Les invités atteignent votre ordinateur à l’adresse de l’invitation : sur le même
réseau, par un VPN ou Tailscale, ou par un hôte SSH (voir plus bas). Editora choisit
l’adresse locale du réseau par lequel votre ordinateur accède à Internet,
en ignorant les ponts de conteneurs et de machines virtuelles (`docker0`, `virbr0`,
`vboxnet0`…) ; Paramètres → Live Collab en définit une autre, ainsi que le port.

### Ce que voient les invités

Les invités parcourent les dossiers de votre projet dans la fenêtre d’outils Live Collab et ouvrent
des fichiers depuis celle-ci. Ils ne voient jamais :

- ce que Git ignore (vos fichiers `.gitignore`, y compris les fichiers imbriqués, et
  `node_modules`),
- les fichiers `.git`, `.env` et `.env.*`, les dossiers `.ssh` et `.gnupg`,
- les clés, les identifiants et les fichiers chiffrés,
- les liens, ni rien en dehors du projet, quelle que soit l’écriture du chemin (une autre casse
  sur macOS et Windows atteint le même fichier, et est vérifiée comme le fichier
  sur le disque).

Un fichier qu’un invité ouvre s’ouvre de votre côté dans un onglet en arrière-plan, qui se referme
quand plus aucun invité n’a le fichier ouvert (ou que vous arrêtez le partage), sauf si vous l’avez
regardé ou s’il a des modifications non enregistrées. Un invité peut avoir jusqu’à 64 fichiers ouverts à
la fois. L’enregistrement vous revient :
**Enregistrer** dans l’onglet d’un invité vous demande d’enregistrer, avec vos paramètres (encodage, fins de
ligne, formatage à l’enregistrement), et l’onglet de l’invité indique quand votre copie a des modifications
non enregistrées. Fermer l’onglet d’un fichier de votre côté met fin aux copies de ce fichier chez les invités.

Un invité ne peut pas enregistrer un fichier qui exécute du code sur votre ordinateur quand il est enregistré :
les scripts et wrappers de build (`build.gradle`, `settings.gradle`, `pom.xml`,
`package.json`, `Cargo.toml`, `build.rs`, `Makefile`, `*.sbt`…) et les fichiers de
`.editora/`, `.vscode/` et `.mvn/`. Les éditeurs peuvent quand même les modifier ; les modifications
restent dans votre copie non enregistrée, la barre d’état vous indique qui l’a demandé, et vous les vérifiez
et les enregistrez vous-même.

### Via un hôte SSH

Quand vos invités ne peuvent pas atteindre votre ordinateur, exécutez **Live Collab : Partager le projet
via un hôte SSH…** et indiquez un hôte SSH sur lequel vous et eux pouvez tous vous connecter :
`host`, `user@host:port`, ou un `Host` de votre `~/.ssh/config`. Editora s’y connecte
comme il le fait pour les [fichiers distants](/docs/remote) et redirige un port de cet hôte vers
votre session ; l’invitation nomme l’hôte. Chaque invité s’y connecte avec son
propre compte.

Rien n’est installé sur cette machine et aucun port n’est ouvert sur le réseau. L’hôte
SSH ne voit que du trafic chiffré, et ne peut pas se faire passer pour vous : l’invitation
épingle le certificat de votre session. Il doit autoriser la redirection TCP, comme le fait OpenSSH
par défaut. Si votre connexion SSH tombe, Editora se reconnecte et garde
le même port, si bien que les invitations déjà envoyées fonctionnent toujours.

## Rejoindre

Copiez le lien d’invitation, exécutez **Live Collab : Rejoindre**, et vérifiez le lien, votre
nom et la clé SSH qui prouve votre identité (depuis votre agent SSH ou `~/.ssh`).
Une fois que l’hôte vous a laissé entrer, la fenêtre d’outils Live Collab affiche les fichiers
du projet ; ouvrez-les depuis celle-ci (`Enter`, un double-clic, ou clic droit ▸ Ouvrir).

Vos onglets sont des copies : les fichiers restent sur l’ordinateur de l’hôte. L’autocomplétion, le survol,
l’accès à la définition, les références, le plan, le repli, la coloration sémantique, les indications
en ligne et les problèmes viennent tous du serveur de langage de l’**hôte**, comme si le
projet était le vôtre. Ce qui modifierait des fichiers que l’hôte ne vous a pas montrés —
renommage, correctifs rapides, formatage — n’est pas proposé aux invités. Aller à la définition
dans une bibliothèque ouvre sa source en lecture seule : seulement un fichier source d’un
dossier de dépendances ou de chaîne d’outils (`node_modules`, `~/.m2`, `~/.gradle`,
`~/.cargo`, `site-packages`…), jamais un fichier que votre partage masque ni un fichier
d’identifiants comme `gradle.properties` ou `settings.xml`.

Si votre connexion tombe, Editora tente de se reconnecter pendant deux minutes et reprend
chaque fichier que vous aviez ouvert, sans rien perdre.

## Qui est où

La fenêtre d’outils Live Collab liste toutes les personnes de la session, le fichier où se trouve chacune
et son rôle. Les onglets partagés, et les fichiers dans l’arborescence d’un projet rejoint, portent
un point de la couleur de chaque personne qui s’y trouve.

- **Suivre** ouvre le fichier où se trouve quelqu’un et garde son curseur en vue. Taper
  ou cliquer dans l’éditeur arrête le suivi.
- **Retirer** (hôte seulement) déconnecte un invité, qui ne peut pas se reconnecter sans une
  nouvelle invitation ; Editora demande d’abord confirmation. Un invité dont la connexion est tombée est
  listé comme **reconnexion**, et peut être retiré aussi.
- **Arrêter le partage** met fin à la session pour tout le monde ; **Quitter** y met fin pour vous.

## Agents IA

Un agent IA qui travaille par l’intermédiaire de votre Editora — Claude Code ou un autre client du
[serveur MCP d’Editora](/docs/mcp), ou le panneau Agent — participe à la
session comme un participant à part entière. Quand il modifie un fichier partagé, tout le monde voit
son texte teinté de sa propre couleur, son curseur avec son nom, comme
**Claude Code · Hana**, et une ligne pour lui dans la fenêtre d’outils Live Collab qui
indique à qui appartient l’agent. Vous pouvez le suivre comme n’importe qui.

Un agent porte toujours le nom de la personne dont l’Editora lui sert d’intermédiaire, si bien qu’il
ne peut pas se faire passer pour quelqu’un d’autre. Il quitte la session quand cette personne la quitte, et
il n’a pas de bouton Retirer à lui : retirer la personne retire ses agents.
L’agent d’un invité ne peut modifier que si l’invité est éditeur, et non spectateur.

## Paramètres

Paramètres → Live Collab :

- **Votre nom** : ce que voient les autres. Vide, c’est votre nom d’auteur qui est utilisé.
- **Clé SSH pour rejoindre** : la clé que Live Collab : Rejoindre sélectionne en premier.
- **Port** et **Écouter sur** : où votre session écoute quand vous hébergez (`0` :
  n’importe quel port libre ; vide : toutes les interfaces réseau).
- **Adresse dans les invitations** : l’adresse qu’utilisent les invités pour vous atteindre, quand ce
  n’est pas votre première adresse locale (une adresse VPN ou Tailscale, par exemple).
- **Étiquettes de nom** et **Nouveau texte des autres** : combien de temps un nom reste au-dessus du
  curseur de quelqu’un après qu’il s’est déplacé, et combien de temps ce qu’il a tapé reste teinté.

## Limites

- La session se termine quand l’hôte la quitte ; il n’est pas possible de transmettre le rôle d’hôte.
- Seul un projet situé sur l’ordinateur de l’hôte lui-même peut être partagé, pas un projet ouvert par
  SFTP.
- Un fichier dont le texte dépasse 16 Mo n’est pas partagé. Un fichier partagé qui
  dépasse ce qu’un message peut transporter (32 Mo, par exemple après un énorme collage du
  côté de l’hôte) met fin aux copies de ce fichier chez les invités.
- Les invités ne peuvent pas lancer les builds, les tests, les sessions de débogage ni les terminaux de l’hôte.
- Admettre un **éditeur** revient à lui confier du code qui s’exécute sur votre
  machine, comme vous le feriez pour quelqu’un qui peut pousser sur votre dépôt : il peut
  modifier n’importe quel fichier source partagé, et ce qu’il modifie s’exécute quand vous faites un build, testez
  ou lancez le programme. Les fichiers de paramètres de build et d’exécution doivent être enregistrés par vous (voir plus haut), mais vérifiez
  ce qu’un éditeur a modifié avant de lancer quoi que ce soit. Admettez comme spectateurs les personnes en qui vous n’avez pas
  autant confiance.
