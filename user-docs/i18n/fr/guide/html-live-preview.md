---
title: Aperçu en direct HTML
description: "Ouvrir une page HTML dans votre navigateur depuis le serveur local d’Editora et la faire recharger pendant la saisie, pour les fichiers locaux, chiffrés et distants."
source: 4bfadb57a413
---

Fait partie de [HTML](/docs/html).

Sur un fichier HTML, un bouton flottant en forme de **globe**, en haut à droite de l’éditeur,
ouvre la page dans un navigateur, servie par un petit serveur web intégré à Editora que
seule cette machine peut joindre. La page se recharge pendant que vous modifiez.

- **Aperçu HTML : Ouvrir dans le navigateur** (`htmlPreview.open`) ouvre la page dans le
  navigateur utilisé la dernière fois, ou celui choisi dans les Paramètres.
- **Aperçu HTML : Ouvrir dans le navigateur…** (`htmlPreview.openIn`) choisit l’un des
  navigateurs détectés.
- L’aperçu est **activé par défaut**. Désactivez-le avec **Activer l'aperçu HTML en
  direct** sur la carte **Aperçu HTML** de Paramètres → Web, ou avec *Affichage :
  Activer/désactiver l'aperçu HTML en direct* (`view.toggleHtmlPreview`). **Ouvrir l’aperçu dans**,
  sur la même carte, choisit le navigateur (celui du système tant que vous n’en avez pas
  choisi un).

Le globe apparaît sur les fichiers `.html`, `.htm` et `.xhtml` et sur un fichier qui s’ouvre
en HTML d’après ses premières lignes ou sa modeline, pas sur les gabarits ni sur les
[fichiers chiffrés](#encrypted-files). Une nouvelle page sans titre
doit être enregistrée une fois, pour que ses feuilles de style et ses images aient un dossier d’où se
charger : *Enregistre d'abord le fichier HTML pour que ses ressources se chargent.*

L’aperçu suit un fichier sous son nouveau nom. Après **Enregistrer sous…**, **Chiffrer le
fichier…** ou un renommage (depuis le menu de l’onglet ou l’arborescence Projet, y compris un dossier déplacé avec
le fichier dedans), l’ancienne adresse sert le fichier sur le disque, ou plus rien
une fois qu’il a disparu, et le nouveau nom sert vos modifications ; le site se recharge. Après
Chiffrer le fichier…, le nouveau nom `.gpg` n’est jamais servi et vos modifications n’atteignent ni l’un
ni l’autre nom (voir [Fichiers chiffrés](#encrypted-files)).

## Ce qui est servi

L’aperçu sert tout le **site** de la page, si bien que les liens `../css/site.css` et
`/img/logo.png` relatifs à la racine se chargent. La racine du site est :

- pour un fichier du projet, le dossier du projet ;
- sinon, le dossier trouvé en remontant depuis le dossier du fichier : le dossier le plus
  proche qui contient un `index.html`, puis plus haut tant que le dossier au-dessus en contient
  un aussi. `site/blog/post.html` est servi depuis `site/` quand `site/` et
  `site/blog/` ont tous deux un `index.html`, et une page enregistrée plus haut, dans Téléchargements
  ou `~/src`, n’est pas atteinte au-delà d’un dossier qui n’en a pas. La remontée n’entre jamais
  dans votre dossier personnel ni au-dessus, ni dans Téléchargements, Bureau, Documents ou un dossier
  temporaire ;
- sinon, le dossier propre du fichier.

[Aller à la définition](/docs/html#following-links) sur un lien `/css/…`, la
[vérification du balisage](/docs/html#markup-checks) et le
[serveur de langage HTML](/docs/html-language-server) partent du même dossier,
et ouvrent donc le fichier que charge le navigateur, dans ces cas :

- une page du projet, sauf si le projet est votre dossier personnel, Téléchargements,
  Bureau, Documents ou un dossier temporaire : l’aperçu utilise alors les règles
  d’un fichier isolé, tandis que Ctrl-clic et le serveur partent du projet ;
- une page hors du projet sans `package.json` ni `.git` dans son dossier ou
  dans un dossier au-dessus (un dossier dans votre dossier personnel ou au-dessus ne compte pas) :
  les deux utilisent la racine du site ci-dessus.

Quand une telle page a bien un `package.json` ou un `.git` au-dessus d’elle, Ctrl-clic et
le serveur partent de ce dossier, et l’aperçu sert toujours la racine du site.
Les deux ne concordent que quand ce dossier est la racine du site ; pour une page du
dossier `docs/` d’un dépôt, par exemple, l’aperçu sert `docs/`, tandis que
Ctrl-clic cherche `/css/site.css` en haut du dépôt.

Les adresses de dossier fonctionnent comme sur un hébergement statique : `/` et un lien de dossier comme
`blog/` servent l’`index.html` de ce dossier, et `blog` sans la barre oblique
redirige vers `blog/`. Il n’y a pas de liste de dossier : un dossier sans
`index.html`, racine du site comprise, est introuvable.

Certains fichiers ne sont jamais servis, quoi que la page demande ; ils répondent *not
found* :

- les fichiers et dossiers cachés (`.env`, `.git/`, `.ssh/`, `.npmrc`…), sauf
  `.well-known` ;
- les clés privées : `*.pem`, `*.key`, et les fichiers du genre `id_rsa` sans
  extension ou se terminant par `.pub` ;
- les magasins de certificats et de mots de passe (`*.p12`, `*.pfx`, `*.kdbx`), l’état
  et les variables de Terraform (`*.tfstate`, `*.tfstate.backup`, `*.tfvars`),
  les bases de données (`*.sqlite`, `*.sqlite3`, `*.db`), `credentials*.json` et
  `secrets.*` ;
- les [fichiers chiffrés](#encrypted-files) (`*.gpg`, `*.asc`, `*.pgp`).

Une page dont vous affichez l’aperçu dans un dossier caché, comme `.github/` ou `.vitepress/`, est
servie avec les fichiers de son propre dossier, toujours sans les fichiers cachés et les
secrets qu’il contient. Rien dans `.git`, `.ssh`, `.gnupg`, `.aws`, `.docker`, `.kube`
ou un dossier `.env…` n’est jamais servi.

Une page placée directement dans votre dossier personnel, Téléchargements, Bureau ou Documents
(aussi leurs formes OneDrive, sous `~/OneDrive` ou les dossiers que désigne `%OneDrive%`
sous Windows), dans un dossier temporaire (`/tmp`, `/var/tmp`, `/dev/shm`,
le `/private/tmp` de macOS et celui du système), ou à la racine d’un disque, est
refusée, parce que tout le dossier serait servi : *… n'est pas servi : le serveur d'aperçu
expose tout le dossier du fichier. Déplace d'abord le fichier HTML dans son propre
dossier.* Quand le projet est votre dossier personnel, ce sont plutôt les règles d’un fichier isolé
qui s’appliquent.

La vidéo et l’audio se lisent et se parcourent (Safari compris), car les fichiers sont diffusés
par plages d’octets. Seules les pages HTML jusqu’à 20 Mo et le texte non enregistré des fichiers
ouverts sont assemblés dans la mémoire d’Editora, quelques-uns à la fois ; tout le reste est
diffusé depuis le disque, fichiers texte compris. Si quelque chose demande de telles pages et
cesse de les lire, les autres pages attendent leur tour au plus 10 secondes puis
répondent *503 Service Unavailable* au lieu de rester bloquées ; elles se chargent de nouveau une fois ces
connexions fermées. Les fichiers diffusés et le rechargement en direct ne sont pas retardés. Un fichier ouvert
en [mode gros fichier](/docs/troubleshooting#performance), ou de plus
d’environ 4 millions de caractères, est servi depuis le disque sans ses modifications non enregistrées. Chaque
page garde son propre encodage de caractères.

## Rechargement en direct

La page se recharge quand vous la modifiez, quand vous l’enregistrez, et quand vous modifiez ou enregistrez
n’importe quel autre fichier de son site ouvert dans Editora : une feuille de style, un script,
une autre page. Ouvrir un fichier sans le modifier ne recharge rien. Les modifications non enregistrées
sont servies pendant la saisie. Une modification d’une feuille de style remplace seulement les feuilles de style
propres à la page, sans rechargement, si bien que la page garde sa position de défilement et son état ;
les feuilles de style d’un CDN ou d’un autre site ne sont pas touchées. Fermer un fichier le sert
de nouveau depuis le disque. Les fichiers modifiés hors d’Editora, comme un outil de build qui écrit
`dist/`, ne sont pas surveillés.

Chaque site prévisualisé a sa propre adresse, avec son propre port sur `127.0.0.1` et
son propre chemin aléatoire. Le navigateur sépare les sites d’adresses différentes, si bien
qu’une page prévisualisée plus tard, par exemple une page téléchargée, ne peut pas lire les fichiers
ou les modifications non enregistrées d’un autre site. Prévisualiser une page d’un site déjà servi le réutilise.
Jusqu’à 32 sites sont servis à la fois ; au-delà, celui servi le moins récemment
s’arrête. Chaque **Ouvrir** ouvre un nouvel onglet du navigateur. Les onglets continuent de fonctionner jusqu’à ce que le
serveur s’arrête : quand l’aperçu est désactivé ou que la fenêtre se ferme. L’adresse
change à chaque démarrage du serveur. Un onglet dont le serveur s’est arrêté espace ses tentatives
puis indique *Le serveur d'aperçu d'Editora s'est arrêté. Rouvre l'aperçu
depuis Editora.*

## Navigateurs

Editora détecte Safari, Google Chrome, Chromium, Firefox, Firefox Developer
Edition, Microsoft Edge, Brave, Vivaldi, Opera et Arc. Sous Linux, il trouve aussi les
installations Flatpak et Snap et d’autres navigateurs web par leurs lanceurs de bureau : un
lanceur de la catégorie `WebBrowser` (ou un lanceur qui ouvre à la fois les adresses web et les
fichiers HTML) qui n’est pas masqué et qui est destiné à votre bureau. Un lanceur dont le programme
`TryExec` a disparu n’est pas listé, qu’il désigne un programme de votre
`PATH` ou un chemin comme une AppImage ou un navigateur dans `/opt`, si bien qu’un navigateur que vous
avez supprimé disparaît du menu des navigateurs et de Doctor. Une application qui ne fait qu’ouvrir des liens,
comme une application de discussion, n’est pas listée. Sous Windows, il trouve aussi les installations par utilisateur. Un
navigateur installé plus tard apparaît sans rouvrir la fenêtre. La ligne **Navigateurs
web** de Doctor liste ce qui a été trouvé.

Si le navigateur que vous avez choisi n’est plus installé, **Ouvrir** utilise le navigateur par défaut
du système et indique *Brave est introuvable, le navigateur par défaut a donc ouvert
l'aperçu à …*. Votre choix est conservé : Paramètres → Web l’affiche donc comme *Brave
(introuvable)* jusqu’à ce que vous en choisissiez un autre ou le réinstalliez.

## Messages d’état

La barre d’état indique ce qui s’est passé :

- *Ouverture dans Firefox…*, puis *Aperçu HTML sur http://127.0.0.1:…*.
- *Impossible de démarrer le serveur d'aperçu : …* pour un problème de serveur.
- *Impossible d'ouvrir le navigateur : …* pour un navigateur qui n’a pas pu être lancé.
- *Brave est introuvable, le navigateur par défaut a donc ouvert l'aperçu à …* quand le
  navigateur choisi a disparu.
- *Firefox s'est fermé aussitôt (code de sortie 1). L'aperçu est à …*, avec
  l’adresse à ouvrir à la main.

## Fichiers chiffrés

L’aperçu ne sert jamais un [fichier chiffré](/docs/encrypted-files), parce que
chaque script exécuté par la page, y compris un script de CDN ou d’analyse d’audience, pourrait lire
ce qu’on lui donne. Une page chiffrée n’a pas de globe, et les commandes Aperçu HTML
indiquent *L'aperçu HTML en direct ne sert pas les fichiers chiffrés : tout script de la page
pourrait lire le texte déchiffré.* Le texte déchiffré d’un fichier chiffré
que vous avez ouvert n’atteint jamais l’aperçu, et le fichier chiffré lui-même est
introuvable.

Cela vaut aussi quand un fichier devient chiffré pendant que l’aperçu tourne. Après
**Chiffrer le fichier…**, l’ancienne adresse ne sert plus vos modifications : elle sert le
fichier non chiffré encore sur le disque, si vous l’avez gardé, et plus rien une fois qu’il est supprimé.
Le texte tapé avant le chiffrement et jamais enregistré en clair n’est pas servi.

## Fichiers distants

L’aperçu ne sert que des fichiers locaux. Un fichier sur un [hôte SFTP](/docs/remote) n’a
pas de globe, et les commandes Aperçu HTML indiquent *L'aperçu HTML en direct ne sert que des fichiers
locaux ; ce fichier est sur un hôte distant.*
