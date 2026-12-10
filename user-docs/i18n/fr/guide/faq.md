---
title: Questions fréquentes
description: "Licence, télémétrie, plateformes, signature, fonctions activées par défaut, outils externes, vitesse de démarrage et personnalisation."
source: c922200a798d
---

## Editora est-il gratuit et open source ?

Oui, il est gratuit et publié sous licence MIT. Le code source est sur
[GitHub](https://github.com/adriandeleon/Editora).

## Envoie-t-il des données ou collecte-t-il de la télémétrie ?

Il n’y a ni comptes, ni télémétrie, ni statistiques d’usage, ni envoi de
rapports de plantage (un rapport de problème est un fichier que vous choisissez
de joindre). Rien sur vous ni sur votre code n’est collecté. Voici tout ce
qu’Editora lui-même envoie sur le réseau :

- **La recherche de mises à jour.** Au premier lancement, la page Bienvenue
  demande s’il faut rechercher les nouvelles versions, et rien n’est envoyé tant
  que vous n’avez pas répondu. Si vous avez dit oui, quelques secondes après le
  démarrage et au plus une fois par jour, Editora demande à l’API de GitHub
  s’il existe une version plus récente. La requête ne contient rien sur vous ni
  sur vos fichiers ; GitHub voit votre adresse IP, comme pour toute requête, et
  la version d’Editora dans le User-Agent. C’est une case à cocher dans
  **Paramètres → Avancé → Mises à jour**, ou démarrez avec
  `-Deditora.updateCheck=off`. **À propos d’Editora** affiche la réponse sous
  la version, quand la dernière vérification a répondu, et un lien **Vérifier
  maintenant**.
- **GitHub, via votre propre `gh`.** Quand la [CLI GitHub](/docs/github) est
  installée et connectée, ouvrir un dépôt GitHub liste ses pull requests, ses
  issues et ses exécutions de workflows, ainsi que les vérifications de la
  branche sur laquelle vous êtes, avec vos identifiants `gh` et vers GitHub
  uniquement. Désactivez **GitHub** dans les Paramètres pour l’arrêter.
- **Ce que demande un dossier que vous avez approuvé.** Une fois que vous
  [approuvez un dossier](/docs/trusted-folders), son build Maven ou Gradle et
  les serveurs de langage qui le chargent téléchargent les dépendances du
  projet, et le serveur XML récupère les schémas que nomme un fichier
  (Paramètres → LSP → XML : *Télécharger les schémas*).
- **Ce sur quoi vous cliquez.** Installer un serveur de langage ou un débogueur,
  **Rechercher des versions plus récentes** dans Doctor, **Mettre à jour les
  versions** de Maven, les images distantes dans un aperçu Markdown (il demande
  d’abord), le registre des extensions, et tout ce que vous exécutez.
- **Les fonctions d’IA**, désactivées par défaut. Si vous les activez, le texte
  sur lequel vous agissez est envoyé au point d’accès que vous configurez (un
  modèle local, ou un fournisseur dont vous fournissez la clé). C’est ainsi que
  la fonction marche, et c’est la seule partie d’Editora qui transmet votre
  code, donc elle reste à activer volontairement.

Les outils qu’Editora lance pour vous (exécutions, builds, terminal, serveurs de
langage) sont vos propres programmes. Le SDK .NET et PowerShell reçoivent
l’instruction de désactiver leur télémétrie (`DOTNET_CLI_TELEMETRY_OPTOUT=1`,
`POWERSHELL_TELEMETRY_OPTOUT=1`) sauf si vous définissez ces variables
vous-même ; tout autre outil garde ses propres paramètres.

La [Synchronisation des paramètres](/docs/settings-sync), désactivée elle aussi
par défaut, envoie vos extraits, abréviations, modèles, dictionnaire et les
raccourcis que vous avez modifiés vers un dépôt Git que vous nommez et possédez,
et nulle part ailleurs.

Les extensions que vous installez tournent avec un accès complet et peuvent
agir à leur guise (voir plus bas).

## Quelles plateformes sont prises en charge ?

macOS (Intel et Apple Silicon), Windows (x64) et Linux (x64 et arm64).
Windows sur ARM exécute l’installateur x64 en émulation.

## Ai-je besoin d’installer Java ?

Pas pour les installateurs habituels de chaque plateforme ; ils embarquent leur
propre runtime Java. Le fat jar portable, lui, a besoin du JDK 25
(`java -jar`).

Exécuter votre propre code Java demande un JDK, mais pas forcément le JDK 25. Un
programme d’un seul fichier dont le `main` est `public` tourne sur le JDK 11 ou
plus récent ; un fichier source compact (un `void main` de premier niveau) ou un
`main` qui n’est pas `public` demande le JDK 25. Un projet peut nommer son
propre JDK (dans `.jkit.toml`, `.sdkmanrc` et autres) ; sinon Editora utilise le
JDK par défaut de **Paramètres → Outils de build**, et à défaut le `java` de
votre `PATH`. Voir
[Exécuter des programmes](/docs/run-debug#running-files) et
[Le JDK du projet](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm).

## L’installateur dit qu’il provient d’un développeur non identifié.

Il s’agit de l’installateur Windows, qui n’est pas signé. SmartScreen bloque le
`.msi` jusqu’à ce que vous l’autorisiez, et la demande d’administrateur qui suit
(il s’installe pour tous les utilisateurs) indique l’éditeur comme *Inconnu*.
Les étapes sont dans
[Dépannage](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

L’app macOS est signée et notarisée par Apple : macOS demande une fois s’il
faut ouvrir une app téléchargée sur Internet, et rien de plus. Les
téléchargements Linux portent des signatures OpenPGP, et chaque fichier de
version a une attestation de provenance de build :
[Vérifier un téléchargement](/docs/getting-started#checking-a-download).

## Quelles fonctions sont désactivées par défaut ?

Moins que vous ne le pensez : seulement les quelques-unes qui exécutent du code
ou accèdent au réseau, comme les extensions et les fonctions d’IA. Tout le reste
est activé. Les fonctions qui pilotent un outil externe, comme Git ou un serveur
de langage, restent invisibles tant qu’Editora ne trouve pas cet outil, donc une
installation neuve reste épurée et installer l’outil plus tard fait apparaître
la fonction d’elle-même.

[Activer les grandes fonctions](/docs/getting-started#turning-on-the-bigger-features)
liste les deux groupes, avec ce dont chaque fonction a besoin. Les projets sont
eux aussi activés dès le départ ; **Paramètres → Espace de travail** les
désactive.

## Que deviennent les modifications non enregistrées si Editora plante ?

Tant qu’un onglet a des modifications non enregistrées, Editora garde une copie
de récupération de son texte dans le dossier de configuration, tampons sans
titre compris. Si l’éditeur ne se ferme pas normalement (un plantage, un arrêt
forcé, une déconnexion, une coupure de courant), le lancement suivant liste ces
copies et propose de les restaurer comme onglets non enregistrés. La
restauration n’écrit jamais dans vos fichiers. Voir
[la récupération après plantage](/docs/undo-history#crash-recovery).

Les versions enregistrées sont une autre affaire : chaque enregistrement qui
modifie le fichier est consigné dans l’[Historique local](/docs/local-history).

## Puis-je utiliser les mêmes extraits et modèles sur plusieurs ordinateurs ?

Oui, avec la [Synchronisation des paramètres](/docs/settings-sync) (bêta,
désactivée par défaut). Elle garde identiques sur chaque ordinateur les
extraits, les abréviations, les modèles, votre dictionnaire personnel et les
raccourcis que vous avez modifiés (dans chaque jeu de raccourcis), grâce à un
dépôt Git privé que vous possédez. Le jeu de raccourcis que vous utilisez n’est
pas synchronisé, pas plus que vos autres préférences, macros et thèmes ; pour
les transférer, copiez le [dossier de configuration](/docs/configuration) ou
utilisez **Exporter la configuration…**.

## Comment ajouter un langage, un extrait ou un mot au dictionnaire ?

Langages : placez une grammaire TextMate (`.tmLanguage.json`) dans le dossier
`grammars` du dossier de configuration, et ses fichiers s’ouvrent avec elle ;
`languages.json` lui donne d’autres extensions, ses marqueurs de commentaire et
son indentation
([vos propres langages](/docs/languages#languages-of-your-own)). Votre propre
serveur de langage pour ce langage va dans `language-servers.json`
([vos propres serveurs de langage](/docs/lsp#language-servers-of-your-own)).
Pour un seul fichier, cliquez sur le langage dans la barre d’état, ou lancez
**Tampon : Définir le langage…** (`buffer.setLanguage`). Pour demander qu’un
langage soit fourni avec Editora,
[ouvrez un ticket](https://github.com/adriandeleon/Editora/issues).

Extraits : déposez un `snippets/<language>.json` dans votre dossier de
configuration (ils remplacent ceux fournis). Orthographe : « Ajouter au
dictionnaire » enregistre dans `dictionary.txt`, et vous choisissez une langue
par fichier avec « Orthographe : Définir la langue… ». Voir
[Configuration](/docs/configuration) et
[Coloration, autocomplétion et orthographe](/docs/languages).

## Dois-je installer autre chose ?

Non, pour l’édition, les aperçus et tout ce qui fonctionne sur du texte brut.
Oui, pour les fonctions qui pilotent un outil externe, et c’est voulu : Editora
fait appel au `git`, au `ripgrep`, aux serveurs de langage et aux outils de
diagrammes déjà présents sur votre machine au lieu d’embarquer ses propres
copies, donc vous avez vos versions et votre configuration.

Rien ne casse quand un outil manque. La fonction reste cachée jusqu’à ce qu’il
apparaisse. Lancez **Doctor** (`view.doctor`) pour voir ce qui a été trouvé, ce
qui n’est qu’à moitié configuré et ce qui manque, avec un bouton d’installation
sur ceux qu’Editora peut récupérer pour vous. Voir [Doctor](/docs/doctor).

## Est-ce un clone d’Emacs ? Dois-je connaître Emacs ?

Non, et non. Emacs est le jeu de raccourcis par défaut parce que le modèle
d’édition est hérité d’Emacs : un kill ring, un mark ring, les rectangles
`C-x r`, le rétrécissement, query-replace, les arguments préfixes `C-u`. Si
c’est votre mémoire musculaire, l’essentiel est déjà là, et
[l’héritage d’Emacs](/features/emacs-heritage) liste ce qui a été repris et ce
qui, délibérément, ne l’a pas été.

Sinon, choisissez CUA, Sublime Text, VS Code ou IntelliJ IDEA dans
**Paramètres → Raccourcis clavier** et vous ne croiserez jamais un raccourci
`C-x`. Il n’y a pas d’Elisp, et chaque commande se découvre par son nom dans la
palette au lieu d’être quelque chose qu’il faut connaître d’avance. Pour
l’édition modale, activez le [Mode Vim](/docs/vim).

## Comment se compare-t-il à VS Code ou IntelliJ ?

Il y a une page pour cela : [comment Editora se compare](/compare). Elle couvre
des mesures de démarrage prises sur une seule machine avec une seule méthode,
les points forts de chaque éditeur, et une section sur les cas où Editora n’est
probablement pas le bon choix pour vous.

## Puis-je réassigner des touches ou utiliser un autre jeu de raccourcis ?

Oui. Dans **Paramètres → Raccourcis clavier**, vous pouvez passer d’Emacs (par
défaut) à CUA, Sublime Text, VS Code et IntelliJ IDEA, et réassigner n’importe
quelle commande avec l’éditeur intégré. Les changements s’appliquent en direct
et sont enregistrés dans `settings.json`. Voir
[Clavier et raccourcis](/docs/keymaps).

## Les extensions sont-elles sûres ?

Les extensions sont désactivées par défaut et tournent avec un accès complet
(sans bac à sable), comme une extension VS Code ou IntelliJ. Le registre ajoute
des protections (une déclaration des capacités avant d’en activer une, une
vérification sha-256 des téléchargements et un index signé Ed25519), mais vous
ne devriez installer que des extensions en qui vous avez confiance. Voir
[Extensions](/docs/plugins).

## Où sont mes paramètres et comment les réinitialiser ?

Dans un dossier de configuration (`~/.editora/` par défaut). Son chemin actuel
figure dans **À propos d’Editora**. Vous pouvez l’exporter ou le réinitialiser
aux valeurs par défaut depuis **Paramètres → Avancé**, et lancer une
configuration jetable avec `--dev` ou `--config-dir`. Une réinitialisation
enregistre d’abord les préférences précédentes sous
`settings.json.before-reset-<date>.bak` dans ce dossier. Voir
[Configuration](/docs/configuration).

## Démarre-t-il lentement ? C’est une app Java.

C’est l’idée reçue habituelle, alors voici des mesures, prises sur Editora
0.22.0 en octobre 2026. Sur un MacBook Pro 14 pouces avec une puce Apple M5, en
ouvrant un seul fichier, Editora affichait sa fenêtre en
environ 0,52 seconde, contre 0,59 pour VS Code et 2,2 pour IntelliJ IDEA. En
ouvrant un vrai dossier de projet, il mettait environ 0,58 seconde contre 0,66
pour VS Code et 3,2 pour IntelliJ. Une avance de moins d’un dixième de seconde
sur VS Code est réelle mais imperceptible, et il s’agit de relances à chaud
chronométrées jusqu’à l’apparition de la fenêtre, pas de démarrages à froid ni
d’indexation. La machine, la méthode, les réserves et l’écart d’une exécution à
l’autre sont tous sur [comment Editora se compare](/compare).

Les builds natifs intègrent un cache de classes AOT, qui représente à lui seul
environ un tiers du temps de démarrage. Si le démarrage ou l’édition semble un
jour lent, voir [Dépannage](/docs/troubleshooting#performance).

## Pourquoi JavaFX ?

Editora est une seule base de code pour macOS, Windows et Linux, livrée sous
forme d’une app par plateforme avec son propre runtime Java, et sans moteur de
navigateur à l’intérieur. JavaFX est ce qui rend cette base de code unique
possible :

- **Il dessine avec le GPU et se stylise en CSS** sur les trois plateformes,
  c’est ainsi que fonctionnent les thèmes, la barre de titre personnalisée et
  les surfaces propres à l’éditeur.
- **La JVM a déjà la plupart des pièces d’un éditeur :** LSP4J parle aux
  serveurs de langage, Apache MINA SSHD assure le développement distant,
  JediTerm et pty4j font le terminal, et Jackson lit chaque fichier de
  configuration. La plupart des serveurs de langage qui en valent la peine
  (jdtls, les serveurs Kotlin et Groovy, Metals, lemminx) sont aussi des
  programmes JVM.
- **L’outillage de Java garde une grosse base de code sous contrôle :** la
  vérification des null est une erreur de build (NullAway), et les règles
  d’architecture sont des tests qui font échouer le build.

Ce que cela coûte, franchement :

- **La mémoire.** Environ 600 Mo avec la page Bienvenue ouverte, et davantage
  sur un gros projet. Un serveur de langage comme jdtls est une seconde JVM avec
  son propre heap. Un éditeur en code natif consomme moins.
- **Le démarrage.** Une JVM démarre plus lentement que du code natif. Les builds
  empaquetés utilisent un runtime allégé (jlink) et un cache de classes AOT pour
  afficher la fenêtre en environ une seconde ; voir
  [Démarre-t-il lentement ?](#is-it-slow-to-start-its-a-java-app).
- **La surface de texte a demandé du travail.** Editora édite avec RichTextFX,
  et livre ses propres forks de celui-ci (pour les indications en ligne) et de
  Flowless, la liste virtuelle en dessous (pour la vitesse de mise en page sur
  les longs fichiers).

Vous n’avez pas trouvé votre réponse ?
[Ouvrez un ticket](https://github.com/adriandeleon/Editora/issues).
