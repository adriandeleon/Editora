---
title: Aperçus de fichiers intelligents
description: "Des aperçus rendus et en langage clair des fichiers de données et de configuration, des arbres JSON, YAML et TOML et de la documentation OpenAPI aux fichiers systemd, ssh et crontab."
source: 67fdd1b02919
---

De nombreux types de fichiers ont le même aperçu à 3 modes (Éditeur / Partagé / Aperçu) que
Markdown, qui rend lisibles les données brutes et la configuration. Chacun est **activé par
défaut**, et chaque type d’aperçu a son propre interrupteur dans la carte **Aperçus de fichiers**
de **Paramètres → Éditeur**.

Quel que soit le fichier, les deux mêmes commandes changent la vue : **`view.togglePreview`**
bascule entre l’éditeur et l’aperçu complet, et **`view.toggleSplitPreview`**
bascule entre l’éditeur et une vue partagée éditeur plus aperçu. Elles agissent sur le type d’aperçu
du fichier actif, quel qu’il soit, si bien qu’il n’y a rien à retenir par type. Une bascule flottante
à 3 modes apparaît aussi en haut à droite de tout fichier qui a un aperçu.

## Données structurées et documentation d’API

- `.json`, `.yaml` et `.toml` affichent un **arbre de données** repliable, coloré selon les types.
- JSON Lines (`.jsonl`, `.ndjson`, `.jsonlines`) affiche ses enregistrements sous forme d’arbre
  indexé par numéro de ligne ; une ligne qui n’est pas une seule valeur JSON affiche à la place un lien
  vers elle.
- `.xml` (xsd, xsl, fxml, wsdl, rss, etc.) affiche un **arbre DOM** fidèle
  des balises, des attributs et du texte. Un `pom.xml` a son [propre
  rendu](#maven-poms) à la place. Quand un fichier XML ne peut pas être rendu, l’aperçu
  affiche le message de l’analyseur avec un lien **Ligne N, colonne M** qui
  mène à l’endroit (une vue en aperçu seul passe en Partagé pour le montrer). Une DTD
  (`.dtd`, `.ent`, `.mod`) n’est pas un document, elle n’a donc pas d’aperçu ; sa
  Structure liste ses déclarations à la place (voir
  [Sans le serveur XML](/docs/xml#without-the-xml-server)).
- Un fichier JSON ou YAML reconnu comme une spécification **OpenAPI 3 / Swagger 2** s’affiche
  à la place comme une **documentation d’API** navigable : les points de terminaison avec des badges de méthode colorés,
  les paramètres, les réponses et les schémas. Basculez entre l’arbre et la documentation avec
  `structured.toggleView`.

![petstore.yaml en vue Partagé : le YAML à gauche et, à droite, la documentation d’API intitulée Pet Store 1.0.0 avec son serveur et des cartes de points de terminaison GET et POST listant les paramètres et les réponses](/screenshots/docs/openapi-preview.png "Une spécification OpenAPI s’affiche comme documentation d’API à côté de sa source.")

## Poms Maven

Un `pom.xml` s’affiche sous forme de **résumé** plutôt que comme l’arbre XML générique, qui
étale chaque dépendance sur quatre lignes imbriquées. Vous obtenez les coordonnées, le parent,
l’URL et le SCM, puis les modules, les dépendances, les dépendances gérées, les plugins, les plugins
gérés, les plugins de rapport, les dépôts, les propriétés, et l’ensemble propre à chaque
profil. Le nom de l’artefact et sa version sont dans des colonnes alignées, si bien que les versions
se lisent de haut en bas dans une colonne, et un nom n’est jamais coupé au milieu d’un mot dans une vue
partagée étroite. Une ligne de dépôt est marquée *dépôt de plugins* quand c’en est un, et
*pas Maven Central* quand son URL pointe ailleurs. La ligne d’un profil indique quand
Maven l’active (*actif quand : jdk [17,), property env.CI*) à côté de sa
mention *actif par défaut*.

Le résumé résout les indirections qui, sinon, vous renvoient plus haut dans le fichier :

- Une **version `${property}` est résolue**, avec la référence gardée à côté
  (`5.10.2  ${junit.version}`), y compris les propriétés définies à partir d’autres
  propriétés et les propriétés intégrées `project.*`.
- Une **version vide est complétée** depuis le `<dependencyManagement>` du fichier
  ou son `<pluginManagement>`, et marquée *gérée* (`2.0.17  managed`).
- Pour un fichier local, la **chaîne de parents à côté de lui** est lue aussi, via
  `<relativePath>` (le `../pom.xml` par défaut de Maven) ou, quand cela échoue, le
  pom du parent dans votre dépôt local, tout comme les **BOM** que le fichier
  importe, recherchés dans le dépôt local. Une version qu’ils gèrent affiche son
  numéro avec sa source : *de reactor-parent 2.0.0*, *de junit-bom 5.11.0
  (import)*. La ligne du parent nomme les fichiers qu’il a lus.

Là où les fichiers ne peuvent pas répondre, le résumé le dit : une version vide sous un
`<parent>` déclaré qui n’a pas été trouvé indique *héritée*, un `${…}` orphelin
indique *non résolu*, et une version qu’un BOM gère probablement mais que le résumé
ne peut pas déterminer indique *probablement de* ce BOM. Un fichier distant (SFTP) garde la
lecture limitée à un seul fichier. Le résumé n’est toujours pas un pom effectif : les profils, les BOM
importés par un parent et les réécritures de `<relativePath>` via les paramètres ne sont pas
suivis.

Le résumé est un endroit d’où travailler, pas seulement à lire. Une ligne vous mène à son
élément dans l’éditeur, un titre de section replie ses lignes (**Propriétés**
démarre replié sur un pom qui en a plus de douze), et un champ **Filtrer les lignes…**
en haut réduit chaque section aux lignes qui mentionnent le texte. Un pom qui
ne s’analyse pas nomme la ligne et la colonne de l’erreur, et le message est un
lien vers elle.

Tout fichier nommé `pom.xml` ou `*.pom` est concerné, plus tout ce qui ressemble à un
pom, si bien qu’un `pom-template.xml` ou un `effective-pom.xml` a la même vue.
**`pom.toggleView`**, ou **Afficher en arbre XML** dans le menu contextuel de l’aperçu,
passe au rendu XML standard et inversement. Paramètres → Éditeur → Aperçus de
fichiers désactive entièrement le résumé.

Les poms ont aussi un [sous-menu Maven](/docs/maven#the-maven-submenu) dans leur
menu contextuel.

![Un pom.xml en mode Aperçu : le nom d’artefact shelf-debug-demo et ses coordonnées, puis Dépendances avec junit-jupiter 5.13.4 en portée test, Plugins avec leurs versions dans une colonne, et Propriétés avec leurs valeurs, sous un filtre de lignes](/screenshots/docs/pom-preview.png "L’aperçu résumé d’un pom.xml : les versions se lisent dans une seule colonne.")

## Fichiers de configuration, décodés en langage clair

![deploy.crontab en vue Partagé : chaque planification décodée à droite, comme Toutes les 15 minutes et À 02:30, du lundi au vendredi, avec ses prochaines exécutions, et une ligne erronée signalée avec la minute 99 hors plage](/screenshots/docs/crontab-preview.png "Une crontab décodée : chaque planification en langage clair avec ses prochaines exécutions, et une ligne mal formée signalée.")

- **crontab** (`crontab`, `*.cron`, `cron.d/*`) : chaque planification en langage clair
  (`30 2 * * 1-5` devient « À 02:30, du lundi au vendredi »), les prochaines heures de déclenchement,
  et les macros `@reboot` / `@daily`. Les lignes mal formées sont signalées avec l’erreur
  du champ.
- **fstab** : chaque ligne de montage décodée, la spécification du périphérique (UUID / LABEL / chemin / CIFS
  / NFS), le point de montage, le système de fichiers et les options.
- Unités **systemd** (`.service` / `.timer` / `.socket` / …) : chaque directive
  expliquée, avec le `OnCalendar=` d’un `.timer` décodé en langage clair plus ses prochains
  déclenchements.
- **Configuration SSH** : un résumé de connexion d’une ligne par bloc `Host` plus des explications
  des options.
- **Dockerfile** : un condensé par étape de build (image de base, ports, répertoire de travail, utilisateur,
  point d’entrée, contrôle de santé).
- Workflows **GitHub Actions** (détectés par leur contenu) : un condensé en langage clair
  des déclencheurs (avec les crons de `schedule:` décodés) et du runner et des étapes de chaque job.

## Chronologies Markwhen

Un fichier [Markwhen](https://markwhen.com) (`.mw` ou `.markwhen`) s’affiche comme une
**chronologie**. Chaque ligne est un événement : une date ou une plage, un deux-points, puis le
texte, comme dans `2026-02 / 2026-04: Design and prototype #Work`. Un titre `#`
commence un groupe, une ligne `#Tag: color` dans l’en-tête colore les événements qui ont cette
étiquette, et `title:` nomme la chronologie. Une ligne que l’aperçu ne peut pas lire est ignorée, si bien qu’un
fichier à moitié tapé affiche quand même le reste.

- **Basculer vue chronologie / calendrier** (`markwhen.toggleView`, aussi dans le
  menu contextuel de l’aperçu) passe à un **calendrier** mensuel. Editora
  mémorise la vue pour chaque fichier. Les événements qui s’étendent sur plus de dix ans sont
  trop larges pour le calendrier, qui invite alors à utiliser la chronologie.
- **Exporter la chronologie en JSON…** (`markwhen.exportJson`, aussi dans le menu
  contextuel) enregistre la chronologie analysée : son titre, les couleurs des étiquettes, les groupes, et pour chaque
  événement son libellé, ses étiquettes, sa ligne et ses dates.
- Le [modèle de fichier](/docs/snippets-templates#file-templates) **Markwhen Timeline**
  commence une année avec des groupes, des plages et des étiquettes colorées.

## Notebooks Jupyter

Un notebook Jupyter (`.ipynb`) s’ouvre comme son texte JSON. Son aperçu montre le
notebook comme le fait Jupyter, à la place de l’arbre JSON :

- Les **cellules Markdown** sont rendues en Markdown, avec les images attachées à la
  cellule.
- Les **cellules de code** sont colorées dans le langage du notebook sous leur
  `In [n]:`. `In [ ]:` marque une cellule qui ne s’est jamais exécutée.
- Les **sorties** viennent après leur cellule :
  - le texte affiché, et ce qui est allé sur `stderr` ;
  - chaque valeur sous sa forme texte, qui est la façon dont s’affiche un tableau pandas ; la
    valeur propre de la cellule (sa dernière expression) vient sous `Out [n]:`, comme dans
    Jupyter ;
  - les images (PNG, JPEG, GIF et SVG) ;
  - la trace d’une erreur, sans ses codes de couleur.

Rien dans un notebook n’est exécuté. Une sortie qui n’est que du HTML affiche son texte, et
un widget interactif est nommé plutôt que dessiné. L’aperçu est en lecture seule :
modifiez le JSON dans l’éditeur, ou le notebook dans Jupyter, et l’aperçu
suit. Ses lignes ne sont pas celles du JSON, il ne défile donc pas avec
l’éditeur, et un double-clic ne mène pas à la source. Il s’imprime et s’exporte
en PDF comme un fichier Markdown.

Un notebook en nbformat 3 ou plus ancien, ou qui n’est pas du JSON valide, indique pourquoi il
ne peut pas être lu. Désactivez l’aperçu avec **Aperçu des notebooks Jupyter (cellules et sorties)** dans la
carte **Aperçus de fichiers** ; un notebook a alors l’arbre JSON.

## Visionneuses

- Les fichiers `.pdf` s’ouvrent dans une **visionneuse de pages** en lecture seule (rastérisée via PDFBox). Sa
  barre du haut tourne les pages et zoome : −, +, **Ajuster** et **1:1**. La molette de la
  souris zoome autour du pointeur, Ctrl/Cmd+molette zoome plus vite, et un pincement sur le pavé tactile
  zoome aussi ; Shift+molette fait défiler horizontalement, Alt+molette fait défiler vers le bas, un balayage latéral
  fait défiler, et le glisser fait défiler, comme sur la [Carte du projet](/docs/project-map#panning-and-zooming).
- Les images (`.png`, `.jpg`, `.gif` et `.bmp`) s’ouvrent dans une
  **visionneuse d’images** en lecture seule avec les mêmes boutons −, +, **Ajuster** et **1:1** ; Ctrl+molette zoome.
- Les fichiers `.svg` restent du XML modifiable mais gagnent un aperçu **vectoriel** en direct : il est dessiné
  via le canevas JavaFX de JSVG et redessiné à la taille à laquelle il est affiché, si bien
  qu’il reste net à tous les niveaux de zoom au lieu de devenir flou au-delà de 200 % comme une image
  matricielle mise à l’échelle. Les fichiers transparents ont un damier derrière eux, si bien qu’une icône blanche
  sur fond transparent est visible au lieu de ressembler à un panneau vide.
  Un SVG qui ne peut pas être dessiné affiche le message de l’analyseur et un lien **Ligne N, colonne M**
  vers l’erreur, comme l’aperçu XML.
  Les badges Markdown et tous les chemins d’export (PDF, impression, Word, ODF) restent rastérisés.
- Les fichiers binaires s’ouvrent en [vidage hexadécimal](/docs/editing#hex-viewer) en lecture seule.

Avec un PDF ou une image dans l’onglet actif, **Affichage : Agrandir le texte**, **Réduire le
texte** et **Réinitialiser le zoom du texte** (`view.textZoomIn`, `view.textZoomOut`,
`view.textZoomReset`) et leurs touches le zooment, comme le font ses boutons −, + et 1:1.

Chaque aperçu peut **s’exporter en PDF** depuis son menu contextuel, et *Fichier :
Imprimer l’aperçu…* (`preview.print`) et *Fichier : Exporter l’aperçu en
PDF…* (`preview.exportPdf`) agissent sur le type d’aperçu du fichier actif, quel qu’il soit. Les aperçus en arbre
et en résumé coupent les pages entre les lignes, un fichier OpenAPI produit sa
vue documentation quand c’est celle qui est affichée, et un fichier qui ne s’analyse pas
n’a rien à exporter tant que l’erreur de syntaxe n’est pas corrigée. Un très long arbre s’arrête à
4 000 lignes et le signale. Les onglets d’image s’impriment et s’exportent avec *Fichier : Imprimer…* et
*Fichier : Exporter en PDF…*. Voir [Impression et export PDF](/docs/print-pdf).
