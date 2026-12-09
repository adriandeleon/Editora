---
title: Visionneuse de journaux serveur
description: "Des fichiers journaux avec des couleurs par gravité, un bouton Suivre qui survit à la rotation, les gros journaux ouverts par la fin, et des filtres en direct par niveau et par texte."
source: 18b5e39a9d8f
---

Ouvrez un fichier journal et Editora passe dans un mode journal dédié, conçu pour
lire la sortie d’un serveur. Il est **activé par défaut** (Paramètres → Éditeur → Journaux ; à basculer
avec *Affichage : Activer/désactiver la visionneuse de journaux*).

![Un journal de traces de pile ouvert en mode Affichage : les entrées ERROR teintées de rouge, des frames de pile Java, Python et Node, et la barre de contrôle du journal avec un filtre de niveau et un filtre de texte](/screenshots/features/log-viewer.png "Un fichier journal dans la visionneuse, avec les filtres de niveau et de texte de la barre de contrôle.")

## Quels fichiers s’ouvrent comme journaux

Un fichier s’ouvre en mode journal quand son nom indique que c’est un journal :

- `*.log`.
- Les journaux après rotation : `app.log.1`, `app.log.2026-10-06`, et les noms qui finissent par `.old` ou `.bak`.
- Les noms à la Apache : `access_log`, `error_log`, aussi avec un numéro de rotation.
- `syslog`, `dmesg`, `catalina.out` et `nohup.out`, aussi avec un numéro de rotation
  (`syslog.1`).

Un journal que logrotate a compressé (`app.log.2.gz`, `syslog.3.gz`) s’ouvre aussi,
décompressé et en lecture seule, pour que vous puissiez le filtrer comme n’importe quel journal sans le
décompresser d’abord. Jusqu’à 16 Mo en sont affichés ; pour un plus gros, ce sont ses 16 derniers Mo,
les lignes les plus récentes. Tout autre fichier `.gz` s’ouvre lui aussi décompressé et en lecture seule.
Suivre n’est pas disponible pour un journal compressé, puisqu’il ne grandit plus. Les archives
de plusieurs fichiers (`.tar.gz`, `.zip`) ne s’ouvrent pas ainsi.

Un fichier texte dont le nom ne tranche pas, comme `server.out`,
`worker.err`, ou un fichier sans extension (comme la plupart de `/var/log`), est examiné
d’après son contenu : il s’ouvre comme journal quand assez de ses premières lignes portent un niveau ou
commencent par un horodatage.

Pour tout le reste, **Journal : Afficher comme journal** (`log.viewAsLog`) affiche le fichier actuel
comme un journal. C’est une bascule : relancez-la pour revenir à la vue simple. Editora
retient ce choix pour ce fichier, y compris quand vous désactivez un fichier qui avait été
reconnu par son contenu.

## Coloration par gravité

Les lignes sont colorées selon leur niveau (ERROR / WARN / INFO / DEBUG / TRACE, FATAL
étant dessiné comme ERROR), à la fois dans le texte et
sous forme de **barre sur le bord gauche** qui fonctionne même sur les très gros journaux. Elle reconnaît les
formats courants : Logback / Log4j, `java.util.logging`, syslog, nginx, structuré / JSON,
zerolog, et les journaux d’accès.

Elle reconnaît aussi :

- Le **journaliseur console .NET** (`trce:`, `dbug:`, `info:`, `warn:`, `fail:`,
  `crit:`).
- Un **niveau en minuscules après un horodatage** (`2026-10-06T12:00:00Z error …`).
- **Les lignes syslog avec un préfixe de niveau dans le message** (`… sshd[123]: error: …`).
- **klog** (Kubernetes), où le niveau est la première lettre de la ligne
  (`E1006 12:00:00.000000 …`).
- **Les niveaux numériques de pino / bunyan** (`"level":50`).
- Une **clé de niveau JSON n’importe où dans la ligne** (`level`, `lvl`, `severity`,
  `levelname`), puisque les clés d’un enregistrement JSON viennent dans n’importe quel ordre.
- **Les journaux d’accès** selon le code d’état : 5xx comme une erreur, 4xx comme un avertissement.

Au sein d’une ligne, les parties ont leurs propres couleurs : l’horodatage, le niveau,
l’identifiant de processus de Spring Boot et `---`, un thread entre crochets, le logger, les
classes d’exception qu’un message nomme, `Caused by:`, et une frame de pile avec son emplacement
`File.java:12`. Les consoles Exécuter et Sortie colorent la sortie des programmes de la
même façon, et la filtrent avec la même barre (voir
[Exécuter des programmes](/docs/run-debug)).

Hors de ces positions, un mot de niveau doit être en majuscules, pour que le mot « error »
dans un message ne recolore pas une ligne INFO. Une ligne sans niveau, comme une
frame de trace de pile, appartient à l’entrée au-dessus d’elle et prend la couleur de cette entrée.

### Avertissements et erreurs sur la barre de défilement

Une fine bande sur la barre de défilement marque chaque ligne WARN en ambre et chaque
ligne ERROR ou FATAL en rouge, tout le journal étant ramené à sa hauteur, pour que vous
voyiez où sont les problèmes sans faire défiler. Survolez une marque pour lire sa ligne, et
cliquez dessus pour y aller. Quand un filtre est actif, la bande marque les lignes que le filtre
a gardées. Une trace de pile n’est marquée qu’une fois, à la première ligne de son entrée.

## La barre de contrôle

Le mode journal ajoute au-dessus du texte une barre avec ces contrôles, tous accessibles avec Tab :

- Un bouton **Suivre** avec libellé.
- Une **liste de niveaux** : *Tous les niveaux*, *Trace et plus*, *Debug et plus*, *Info et plus*,
  *Warn et plus*, *Error et plus*, et *Fatal uniquement*.
- Un **champ de filtre** pour les entrées à afficher.
- Un **champ de masquage** pour les entrées à masquer.
- **Aa**, qui fait respecter la casse aux deux champs.

Tant qu’un filtre est actif, la barre indique quelle part du journal est visible, par exemple
*65 lignes sur 185*. **Journal : Aller au filtre** (`log.focusFilter`) place le clavier dans
le champ de filtre, et Escape revient au journal. Tant que le clavier est dans la
barre, la touche Respecter la casse de la recherche active et désactive **Aa**.

La barre et les commandes de la palette montrent le même état : un niveau ou un motif défini
avec **Journal : Filtrer par niveau**, **Journal : Filtrer par motif** ou **Journal : Masquer
les entrées correspondantes** apparaît dans la barre.

## Suivre et gros journaux

- **Suivre** (`tail -f`) : le bouton Suivre de la barre de contrôle diffuse les nouvelles lignes
  à mesure que le fichier grandit et défile automatiquement jusqu’en bas. Il continue même pendant
  que le tampon est en lecture seule.
- **Ouvrir par la fin** : les très gros journaux s’ouvrent en lecture seule à la fin, pour que vous n’attendiez pas
  qu’un fichier de plusieurs gigaoctets se charge depuis le début.

Les journaux s’ouvrent en **mode Affichage** (lecture seule avec un bandeau *Activer l'édition*) par
défaut, puisqu’ils sont faits pour être lus.

### Ce que fait Suivre pendant que vous lisez

Les nouvelles lignes sont ajoutées sans déplacer le curseur ni perdre votre sélection. La
vue ne reste collée à la fin que tant que vous êtes à la fin ; remontez pour lire et
elle reste où vous êtes. Mettre Suivre en pause puis le réactiver reprend là où
il s’était arrêté, donc les lignes écrites entre-temps ne sont pas sautées.

Un journal suivi ne déclenche pas la question « Fichier modifié sur le disque », et
les lignes suivies ne sont pas enregistrées comme des modifications : l’onglet ne devient pas non enregistré et Annuler
ne les retire pas.

Suivre n’est disponible que pour les fichiers locaux.

### Rotation

Suivre continue à travers la rotation des journaux. Quand le fichier est renommé ou
tronqué, Suivre attend tant que le fichier est absent, puis lit le nouveau fichier depuis
son début et l’affiche à la place de l’ancien. La barre d’état indique la rotation du
journal.

Si vous avez tapé des modifications non enregistrées dans le journal, une rotation ne les remplace pas.
Suivre s’arrête à la place, avec un message disant qu’il s’est arrêté pour conserver vos modifications.

### La limite de suivi de 12 Mo

Pour borner la mémoire, Suivre ajoute au plus **12 Mo** à ce que contenait l’onglet quand Suivre
a démarré. La limite ne compte que ce que Suivre ajoute, donc un gros journal qui était
déjà ouvert garde son début. Une fois que le texte ajouté dépasse la limite, les lignes les plus
anciennes sont supprimées et la barre de contrôle indique *lignes anciennes supprimées*.

Un onglet qui a supprimé des lignes ne contient que la fin du journal, donc Editora refuse de
l’enregistrer : l’enregistrer tronquerait le fichier sur le disque.

## Journaux en direct venant d’ailleurs

**Journal : Ouvrir un flux de journal…** (`log.openStream`) affiche un journal qu’une commande
écrit au fil de l’eau, dans un nouvel onglet en lecture seule avec les couleurs de niveau, les filtres
et Suivre de la visionneuse. Choisissez d’où il vient :

| Source | Ce qui s’exécute | Ce que vous tapez |
| --- | --- | --- |
| Conteneur… | `docker logs -f --tail 1000` (ou le moteur de conteneurs défini dans les Paramètres) | un conteneur en cours d’exécution, choisi dans une liste |
| Kubernetes… | `kubectl logs -f --tail=1000` | `pod/name`, `deploy/api -n shop` |
| Unité systemd… | `journalctl -f -n 1000 -o short-iso -u` | `nginx` |
| Fichier par SSH… | `ssh host tail -n 1000 -F path` | `user@host:/var/log/app.log` |
| Commande… | la commande que vous tapez | `docker compose logs -f api` |

Chacune commence par les 1000 dernières lignes. Une commande et une unité systemd s’exécutent là où
s’exécutent les outils du projet, c’est-à-dire sur le serveur pour un projet distant ; les autres
s’exécutent sur cet ordinateur. Fichier par SSH utilise le `ssh` de votre système avec
`BatchMode=yes`, il lui faut donc une clé ou un agent, pas un mot de passe.

Désactiver Suivre met l’onglet en pause : la commande continue de s’exécuter et ses nouvelles lignes attendent
(jusqu’à 12 Mo) que vous suiviez à nouveau. Fermer l’onglet arrête la commande. Quand
la commande se termine, la barre d’état le signale avec son code de sortie.

## Résumé d’un journal

**Journal : Résumer** (`log.summarize`) ouvre un rapport Markdown du journal actif
dans un nouvel onglet, sur le journal entier même quand un filtre est actif :

- Combien de lignes et d’entrées il contient, et la période qu’il couvre.
- Combien d’entrées il y a à chaque niveau.
- Les entrées au fil du temps : une ligne par intervalle (d’une seconde à un jour, choisi pour
  qu’il y ait au plus 40 lignes), avec combien d’entre elles étaient des avertissements ou des erreurs,
  et une barre pour repérer les pics d’un coup d’œil.
- Les messages qui se répètent le plus, comptés par leur *modèle* : la ligne sans son
  horodatage, avec ses nombres, identifiants hexadécimaux, UUID et valeurs entre guillemets masqués,
  de sorte que `user 41 timed out after 3000 ms` et `user 7 timed out after 2500 ms`
  comptent pour un. Chacun est accompagné de la ligne où il apparaît pour la première fois.
- Les silences les plus longs : les plus grands écarts entre une ligne horodatée et la suivante,
  avec leurs numéros de ligne.

Le rapport est un fichier Markdown ordinaire : affichez son aperçu, modifiez-le ou enregistrez-le pour
le garder.

![app.log.1 résumé.md en mode Aperçu à côté de l’onglet du journal lui-même : un tableau avec 20 lignes, 9 entrées, la première et la dernière heure et une durée de 1 min 58 s, puis un tableau Niveaux qui compte les entrées FATAL, ERROR, WARN et INFO](/screenshots/docs/log-summary.png "Journal : Résumer sur un court journal d’application.")

## Fusionner des journaux

**Journal : Fusionner des journaux…** (`log.mergeLogs`) ouvre deux fichiers journaux ou plus comme un seul,
en lecture seule, avec leurs entrées dans l’ordre où elles ont été écrites : le journal d’une API
et celui de sa base de données, ou le même service sur deux machines. Chaque ligne a une
bande à la couleur de son fichier sur le bord droit, et le nom du fichier à côté.

Editora place les entrées selon leurs horodatages (voir **Heures** ci-dessous), donc une trace
de pile reste avec la ligne qui l’a journalisée. Chaque fichier garde son propre ordre : une
ligne qu’un thread a écrite un peu en retard n’est pas placée avant les lignes au-dessus d’elle.
Quand deux entrées ont la même heure, le fichier choisi en premier passe en premier. Les lignes
au-dessus du premier horodatage d’un fichier n’ont pas d’heure et viennent en haut. Un journal
compressé (`.gz`) est lu décompressé, et pour un gros fichier ce sont les 16 derniers Mo qui sont utilisés.

L’onglet fusionné se filtre, se recherche et se parcourt problème par problème comme n’importe quel journal.

## Filtrage en direct

Filtrez au fil de la frappe par un **niveau minimum**, un motif d’entrées à **afficher** et un
motif d’entrées à **masquer**. Chaque motif est une expression régulière, ou une
sous-chaîne littérale quand ce n’en est pas une valide. Une trace de pile hérite du niveau de son
entrée, donc une exception reste visible quand vous filtrez sur `WARN` et plus.

Les motifs ignorent la casse sauf si **Aa** est activé. Quand un motif n’est pas une expression
régulière valide, le champ prend une bordure ambre et son infobulle indique qu’il est
comparé comme texte brut. Pour afficher ou masquer plusieurs choses, mettez-les dans un même motif
avec `|` : `timeout|refused`.

Tant qu’un filtre affiche des entrées selon un motif, ses correspondances sont mises en évidence dans les
lignes visibles, comme la recherche met en évidence les siennes.

Chaque journal garde son niveau minimum et ses motifs : quand vous le rouvrez, dans cette
session ou la suivante, il s’ouvre filtré comme vous l’avez laissé. Effacez le
filtre et il s’ouvre à nouveau en entier.

### Filtrer par entrée

Un filtre garde ou masque des **entrées** entières, pas des lignes isolées. Une entrée est une ligne
avec un niveau, plus les lignes sans niveau qui la suivent, comme une trace de pile.

- Le niveau minimum garde une entrée quand sa première ligne est à ce niveau ou au-dessus.
- Un motif qui correspond à **n’importe quelle ligne** d’une entrée l’affiche en entier. Une correspondance dans
  une trace de pile fait venir la ligne qui dit ce qui a échoué, et une ligne ERROR qui correspond
  garde sa trace de pile.

Le motif de masquage agit aussi sur les entrées :

- Quand la **première ligne** d’une entrée correspond, toute l’entrée est masquée, trace
  de pile comprise. `HealthCheck` masque les entrées de contrôle de santé.
- Toute **autre ligne** qui correspond est masquée seule. `at org.springframework`
  raccourcit une trace de pile et laisse l’erreur à laquelle elle appartient.
- Le masquage l’emporte : une entrée qui correspond aux deux motifs est masquée.

Une entrée est jugée sur sa première ligne, pas sur une ligne plus bas, pour qu’un
journal suivi puisse afficher une nouvelle entrée dès qu’elle arrive.

### Un motif trop lent

Certains motifs, comme `(a+)+$` ou `(.*a){20}`, peuvent prendre des minutes sur une ligne à laquelle ils
correspondent presque. Editora arrête de comparer une ligne après 50 ms et la compte comme ne
correspondant pas. Après trois lignes de ce genre, il cesse d’utiliser le motif, et la barre indique
*motif trop lent sur certaines lignes*. Changez le motif pour filtrer à nouveau.

Les lignes filtrées gardent leurs vrais numéros de ligne dans la marge, et appliquer ou
effacer un filtre vous garde sur la ligne où vous étiez. Le filtrage fonctionne avec
Suivre : les nouvelles entrées sont filtrées à leur arrivée.

## Heures

Editora lit l’heure à laquelle chaque ligne a été écrite dans son horodatage : les dates ISO et
Logback (`2026-11-24 10:05:30,123`, `2026-11-24T10:05:30Z`), le format de Tomcat
`24-Nov-2026 10:05:30.123`, celui de syslog `Nov 24 10:05:30`, celui de klog
`I1124 10:05:30.000000`, celui d’un journal d’accès `[24/Nov/2026:10:05:30 +0000]`, et le
champ `time`, `timestamp` ou `ts` d’une ligne JSON, en texte ou en nombre epoch. Une ligne
sans horodatage, comme une frame de trace de pile, a été écrite à l’heure de la
ligne au-dessus. Une heure sans fuseau est dans le fuseau de votre ordinateur, et une date syslog
sans année est dans l’année en cours.

- **Journal : Aller à l’heure…** demande une heure et va à la première ligne écrite à ce moment
  ou après. Tapez une heure de la journée (`10:05`, `10:05:30.250`), qui se rapporte à la date de la ligne du
  curseur, ou une date et une heure complètes.
- **Journal : Filtrer par heure…** n’affiche que les entrées écrites entre deux heures :
  `10:05 - 10:20`, `2026-11-24 22:00 .. 2026-11-25 02:00`. Laissez un côté vide
  pour ne pas limiter (`10:05 ..`). La fin couvre tout ce qu’elle nomme, donc `10:20`
  va jusqu’à 10:20:59. La barre de contrôle affiche la plage à côté du nombre de lignes.
- **Journal : Afficher à partir de la ligne du curseur** et **Journal : Afficher jusqu’à la ligne du curseur** fixent une borne
  de la plage à l’heure de la ligne du curseur.
- **Journal : Retirer la plage horaire** retire la plage et garde le reste du filtre ;
  **Journal : Effacer le filtre** retire tout.

La plage horaire fonctionne avec le niveau minimum et les motifs : une entrée doit
les passer tous. Les lignes au-dessus du premier horodatage n’ont pas d’heure, donc une plage
les masque.

## Commandes

Dans un journal, **Problème suivant** et **Problème précédent** parcourent les lignes de niveau
avertissement ou plus, puisqu’un journal n’a pas de serveur de langage pour signaler des problèmes.
Les touches sont F8 et Shift+F8, F2 et Shift+F2 dans les jeux de raccourcis IntelliJ, et
`M-g M-n` et `M-g M-p` dans Emacs.

| Action | Commande | Touche par défaut |
| --- | --- | --- |
| Activer/désactiver Suivre (tail -f) | `log.toggleFollow` | Ctrl+Alt+Shift+L (macOS : ⌥⌘⇧L ; Emacs : `C-c C-l t`) |
| Aller au champ de filtre | `log.focusFilter` | Ctrl+Alt+Shift+F (macOS : ⌥⌘⇧F ; Emacs : `C-c C-l f`) |
| Filtrer par niveau | `log.setLevelFilter` | |
| Filtrer par motif | `log.setRegexFilter` | |
| Masquer les entrées correspondant à un motif | `log.setHideFilter` | |
| Effacer le filtre | `log.clearFilter` | |
| Aller à la première ligne d’une heure donnée | `log.goToTime` | |
| Filtrer par plage horaire | `log.setTimeRange` | |
| Afficher à partir de / jusqu’à l’heure de la ligne du curseur | `log.showFromCaret` / `log.showUpToCaret` | |
| Retirer la plage horaire | `log.clearTimeRange` | |
| Ouvrir un journal en direct depuis un conteneur, un pod, une unité, SSH ou une commande | `log.openStream` | |
| Résumer le journal (niveaux, au fil du temps, messages répétés, silences) | `log.summarize` | |
| Fusionner plusieurs journaux en un seul, par heure | `log.mergeLogs` | |
| Ligne suivante / précédente de niveau avertissement ou plus (**Journal : Avertissement ou erreur suivant**, **Journal : Avertissement ou erreur précédent**) | `log.nextError` / `log.previousError` | Problème suivant / précédent |
| Afficher le fichier comme journal, ou arrêter (bascule) | `log.viewAsLog` | |
| Activer/désactiver la fonctionnalité | `view.toggleLogViewer` | |
