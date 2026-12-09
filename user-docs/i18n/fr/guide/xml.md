---
title: "XML & pom.xml"
description: "Le serveur XML lemminx, ses paramètres, le travail sans lui, et le serveur pom.xml qui connaît Maven."
source: e6ec81625364
---

Les fichiers XML tirent leur intelligence du code de lemminx, et un `pom.xml` Maven de lemminx avec son extension Maven.

## Serveur de langage

Les fichiers XML utilisent **lemminx**, le serveur de langage XML de Red Hat. Editora en installe
une version figée (voir [Installer lemminx](#installing-lemminx)), et un
`pom.xml` dans un dossier approuvé reçoit à la place le
[serveur qui connaît Maven](#pomxml-and-the-maven-server). Si les serveurs
de langage sont désactivés (Paramètres → LSP), le premier fichier XML qu’une fenêtre ouvre demande
s’il faut les activer, une fois par fenêtre.

En plus de `.xml`, `.xsd`, `.xsl` et des autres extensions habituelles, ces dialectes
XML s’ouvrent comme du XML, avec coloration, repli, commentaires et serveur
de langage : les DTD et leurs fichiers d’entités et de modules (`.dtd`, `.ent`, `.mod`),
RELAX NG (`.rng`), XSL-FO (`.fo`), XSpec, Schematron (`.sch`), les fichiers MSBuild et
NuGet (`.csproj`, `.vbproj`, `.fsproj`, `.props`, `.targets`, `.nuspec`),
`.resx`, XAML, XLIFF (`.xlf`, `.xliff`), les listes de propriétés (`.plist`), XUL, KML,
GPX, les bibliothèques de balises JSP (`.tld`), Java Web Start (`.jnlp`), XMI et DITA
(`.dita`, `.ditamap`). Un fichier dont le nom n’indique aucun langage et qui commence par
`<?xml` (un `AndroidManifest`, par exemple) est aussi du XML ; voir
[Quand le nom du fichier ne dit rien](/docs/languages#when-the-file-name-says-nothing).

Cinq de ces extensions appartiennent aussi à d’autres formats : un fichier `.mod`, `.sch`,
`.props`, `.targets` ou `.fo` ne s’ouvre donc comme XML que si son texte commence par
`<` (après d’éventuelles lignes vides ou une marque d’ordre des octets). Un module Modula-2 ou un
schéma KiCad s’ouvre en texte brut et n’atteint jamais le serveur XML. Taper un `<` au
début d’un tel fichier le refait passer en XML ; un langage que vous avez choisi vous-même ou un
shebang est conservé.

Les fichiers XML du projet partagent un serveur, et tous les fichiers XML hors du
projet en partagent **un de plus par fenêtre**, quel que soit le dossier ou le module Maven où ils
se trouvent, plutôt qu’un serveur par dossier ; la ligne d’état appelle le dossier de celui-ci
*fichiers hors du projet*. Un fichier XML garde son serveur jusqu’à
**100 000 lignes**, même au-delà de la limite **Désactiver le serveur de langage au-delà de**
(50 000 lignes par défaut) ; à partir de 200 000 lignes (ou 16 Mo), tout fichier s’ouvre
en mode gros fichier, sans son serveur de langage (voir
[Performances](/docs/troubleshooting#performance)).

### Ce qu’ajoute le serveur XML

- **Validation** par rapport à la grammaire XSD, DTD ou RELAX NG du fichier. Un fichier qui
  ne désigne aucune grammaire ne reçoit pas de problème « No grammar constraints » ; voir
  [Fichiers sans grammaire](#xml-settings).
- **Complétion** des éléments, attributs et valeurs énumérées du schéma.
  Ils viennent en premier après `<` et à l’intérieur d’un élément ; *Insert Comment* et *Insert
  CDATA* sont listés en dernier.
- **Aller à la définition** et Ctrl/Cmd-clic sur un `schemaLocation`, un identifiant système de DOCTYPE
  ou un href `xml-model` ouvre ce schéma ou cette DTD, et sur le `href`
  d’un `xsl:include` ou `xsl:import` (ou d’un `xi:include` XInclude) ouvre
  ce fichier, résolu par rapport au dossier du document. Un href encodé en pourcentage
  (`sub%20dir/lib.xsl`), une URI `file:` et un XInclude dans l’espace de noms par défaut
  fonctionnent aussi, tout comme `file://localhost/…` et un href avec une `?query`. Sur un
  `schemaLocation` à l’intérieur d’un XSD (`xs:include`, `xs:import`), il ouvre le
  schéma inclus. Quand le fichier désigné par un lien est absent (un include, un emplacement
  de schéma, un DOCTYPE), la ligne d’état indique *lib.xsl n’existe pas*. Sur un
  élément ou un attribut lié à un XSD, il va à la déclaration dans le XSD.
  Un `pom.xml` sur le serveur Maven obtient la même chose : F12 sur son emplacement de schéma ou
  sur un élément que l’extension Maven ne gère pas va au schéma POM.
- **Afficher la documentation** et **Afficher le problème au curseur** montrent le problème entier
  au curseur au-dessus de toute documentation, y compris la liste lemminx des
  éléments ou valeurs autorisés à cet endroit.
- **Formater le document** formate via le serveur, avec les valeurs XML par défaut de VS Code
  selon les [paramètres ci-dessous](#xml-settings) : jusqu’à deux
  lignes vides d’affilée sont gardées, une balise ouvrante écrite sur plusieurs lignes (l’en-tête
  `<project>` d’un pom, par exemple) garde ses retours à la ligne avec ses lignes de continuation
  indentées de deux, et les commentaires et CDATA restent tels qu’écrits. Les suites
  d’espaces et de retours à la ligne dans le texte d’un élément sont fusionnées, sauf si
  l’élément figure sous **Garder le texte tel quel dans** ou porte
  `xml:space="preserve"`.
- **Tab** réindente la ligne courante comme le serveur la formaterait,
  y compris avec le curseur dans la balise ouvrante d’un élément. Quand le serveur ne donne pas de
  réponse, Tab indente comme il le fait sans serveur.
- **Corrections rapides.** Sur un fichier sans grammaire, les corrections lemminx *Generate … and
  bind* (XSD, DTD ou RelaxNG) écrivent le fichier de grammaire à côté du document
  et y lient le document avec `xsi:noNamespaceSchemaLocation`, un DOCTYPE
  ou `xml-model`. Ces corrections ne sont proposées que tant que
  [Fichiers sans grammaire](#xml-settings) signale quelque chose ; **XML : Générer une
  grammaire…** les propose quel que soit son réglage. *Bind to existing
  grammar/schema* fait ce que fait **XML : Lier à une grammaire…**. Une correction qui ne peut pas
  être appliquée ferme tout onglet qu’elle a ouvert. Les grammaires générées et les corrections sont indentées
  comme le fichier, tel qu’il est indenté maintenant et non à son ouverture.
  *Minify XML* n’est pas proposé comme correction d’un problème ; il se trouve sous Generate,
  et dans les actions de code sur une ligne sans problème.
- **Renommer** indique qu’il ne peut pas renommer quand le serveur refuse, au lieu
  d’ouvrir une boîte de dialogue qui ne fait rien.
- **Les lentilles de code** sur les déclarations XSD et DTD comptent leurs références, quand
  les lentilles de code sont activées. Elles sont redemandées quand le serveur signale qu’elles ont changé,
  par exemple après une modification des catalogues XML.

Quatre commandes de la palette l’accompagnent :

| Commande | Ce qu’elle fait |
| --- | --- |
| **XML : Revalider le fichier** | Valide à nouveau le fichier, après une modification de son schéma ou de sa DTD sur le disque. Fonctionne aussi sur un `pom.xml` sur le serveur Maven. |
| **XML : Revalider tous les fichiers ouverts** | Oublie les grammaires en cache et valide à nouveau chaque fichier XML ouvert. |
| **XML : Lier à une grammaire…** | Choisit un fichier XSD, DTD ou RELAX NG, puis y lie le document avec un emplacement de schéma (`xsi:noNamespaceSchemaLocation` ou `xsi:schemaLocation`), un DOCTYPE ou une instruction `<?xml-model?>`. Fichiers locaux uniquement. Un `xml-model` Schematron contient des règles, pas une grammaire : il ne compte donc pas comme une liaison. |
| **XML : Générer une grammaire…** | Demande au serveur une grammaire construite à partir du fichier (un XSD, une DTD ou RELAX NG, liée par un emplacement de schéma, un DOCTYPE ou `xml-model`), vous laisse en choisir une, puis l’écrit à côté du fichier et y lie le fichier. Fichiers locaux avec un élément racine uniquement. Un XSD peut être généré dans n’importe quel dossier, approuvé ou non : Editora fournit le schéma W3C dont lemminx a besoin pour cela. Un fichier qui a déjà un DOCTYPE ne s’en voit pas proposer un second. |

Les deux commandes de liaison laissent tel quel un fichier déjà lié : la ligne
d’état indique à quoi il est lié et par quoi (un DOCTYPE externe, un
`xml-model` ou un emplacement de schéma sur la racine) ; retirez donc d’abord cette liaison.
Un DOCTYPE qui ne contient qu’un sous-ensemble interne n’est pas une liaison ; une DTD est alors
liée avec `xml-model` plutôt qu’avec un second DOCTYPE. Pour un document dont l’élément
racine est dans un espace de noms, les deux choix XSD sont omis : le schéma que lemminx
génère n’a pas d’espace de noms et ferait échouer le document aussitôt.

Un schéma, une DTD ou un fichier RELAX NG modifié hors d’Editora (édité ailleurs,
régénéré par un build, ou changé par un pull ou un checkout) revalide les fichiers
XML ouverts qui l’utilisent, y compris quand son dossier est replié dans l’arborescence du projet,
quand le schéma lui-même est ouvert dans un onglet en arrière-plan, et après que vous l’avez rechargé.

![config.xml avec une balise fermante mal tapée à la ligne 11 et la fenêtre Problèmes listant l’erreur du serveur XML : The element type author must be terminated by the matching end-tag </author> (ETagRequired) ; la barre d’état affiche LSP: lemminx](/screenshots/docs/xml-problems.png "Une erreur de bonne formation de lemminx, dans l’éditeur et dans Problèmes.")

### Paramètres XML

La carte **XML** de **Paramètres → LSP** contient les paramètres du serveur, sous
trois titres : **Validation**, **Formatage (serveur XML)** et **Structure**.
Une recherche dans les paramètres qui trouve une ligne affiche aussi son titre. Editora les envoie
au démarrage du serveur (le serveur Maven `pom.xml` les reçoit aussi), et un
changement atteint le serveur en cours sans redémarrage.

| Paramètre | Choix | Par défaut |
| --- | --- | --- |
| **Télécharger les schémas** | Jamais · Seulement dans les dossiers de confiance · Toujours | Seulement dans les dossiers de confiance |
| **Fichiers sans grammaire** | Rien · Indication · Avertissement | Rien |
| **Catalogues XML** | Fichiers de catalogue OASIS, séparés par des points-virgules | aucun |
| **Associations de schémas** | Entrées `pattern=schema`, séparées par des points-virgules | aucune |
| **Couper le texte long au formatage** | activé · désactivé | désactivé |
| **Garder le texte tel quel dans** | noms d’éléments, séparés par des points-virgules | `xsl:text`, `xsl:comment`, `xsl:processing-instruction`, `literallayout`, `programlisting`, `screen`, `synopsis`, `pre`, `xd:pre` |
| **Attributs au formatage** | Garder tels quels · Un par ligne · Un par ligne, alignés sur le premier | Garder tels quels |
| **Éléments vides au formatage** | Garder tels quels · Réduire en `<a/>` · Développer en `<a></a>` | Garder tels quels |
| **Espace avant />** | activé (`<a />`) · désactivé (`<a/>`) | activé |
| **Limite d’éléments de Structure** | un nombre | 5 000 |

- **Télécharger les schémas** décide si lemminx peut récupérer sur Internet les XSD, DTD et
  grammaires RELAX NG qu’un fichier désigne (`xsi:schemaLocation`, DOCTYPE, `xml-model`),
  y compris en http non chiffré. Avec *Seulement dans les dossiers de confiance*, un
  fichier dans un [dossier approuvé](/docs/trusted-folders) reçoit ses
  schémas, et approuver un dossier active les téléchargements pour lui. Les fichiers hors du
  projet ouvert ne sont jamais dans un dossier approuvé. Quand un schéma n’a pas été téléchargé
  parce que le dossier du fichier n’est pas approuvé, le fichier l’indique avec un
  bouton **Approuver le dossier**, et la ligne d’état nomme **Espace de travail : Approuver ce
  dossier** et ce paramètre. Approuver active le téléchargement sans redémarrage.
  La ligne d’état ne nomme que ce qui aiderait : le paramètre quand il vaut *Jamais*,
  et l’ouverture du dossier comme projet pour un fichier qui en est hors.
  Les entités externes ne sont jamais résolues.
- **Fichiers sans grammaire** : une indication est listée dans la fenêtre Problèmes tout comme
  un avertissement.
- **Catalogues XML** associent les adresses de schémas et de DTD à des copies locales, pour qu’elles fonctionnent
  sans téléchargement. Un chemin relatif est cherché dans le dossier racine de chaque
  projet.
- **Associations de schémas** lient des fichiers à une grammaire selon leur nom, par exemple
  `*.myconf.xml=schemas/myconf.xsd`. Un motif sans dossier correspond au nom du
  fichier dans n’importe quel dossier, et un chemin de schéma relatif part du dossier racine
  du projet. Un chemin relatif ne s’applique donc qu’aux fichiers du projet ouvert ;
  les fichiers hors de celui-ci reçoivent les associations dont le schéma est un chemin absolu ou une
  URL. Il en va de même pour un chemin de catalogue relatif.
- **Couper le texte long** coupe le texte et les longues balises à la colonne de remplissage de l’éditeur
  (la colonne où Remplir le paragraphe coupe). Désactivé, rien n’est coupé, mais les suites
  d’espaces et de retours à la ligne dans le texte d’un élément sont quand même fusionnées. L’indentation
  suit toujours celle du fichier.
- **Garder le texte tel quel dans** nomme les éléments dont le serveur ne remet jamais en forme
  le texte : par défaut le `xsl:text` de XSLT et ses voisins, et les éléments verbatim DocBook et HTML
  comme `pre` et `programlisting`. Un élément avec
  `xml:space="preserve"` est toujours gardé tel qu’écrit. Une liste vide remet en forme
  le texte de chaque élément.
- Les paramètres **Attributs**, **Éléments vides** et **Espace avant />**,
  comme Couper, ne s’appliquent que via le serveur.
- **Limite d’éléments de Structure** plafonne le nombre d’éléments que Structure et le repli listent
  pour un fichier, avec ou sans le serveur. Quand un fichier l’atteint, la ligne
  d’état nomme ce paramètre. Rouvrez le fichier pour qu’une nouvelle limite s’applique.

Les schémas que lemminx télécharge sont gardés dans `cache/lemminx` sous le dossier de
configuration d’Editora, pas dans `~/.lemminx`, et l’export des paramètres les laisse de côté.
La ligne **Cache des schémas XML** de [Doctor](/docs/doctor) indique leur
taille et leur dossier, avec **Vider**.

### Sans le serveur XML

- **Formater le document** fonctionne toujours sur le XML : un formateur intégré met un élément
  par ligne, dans l’indentation propre au fichier. Le texte, les CDATA et le contenu
  `xml:space="preserve"` sont gardés exactement tels qu’écrits, jusqu’à deux lignes vides
  d’affilée sont gardées, un commentaire sur la ligne de ce qu’il suit y
  reste, et le curseur reste sur le caractère où il était. Un fichier dont les balises ne
  s’imbriquent pas est laissé tel quel, avec un message « mal formé ». Il formate en
  arrière-plan, pour qu’un gros fichier ne fige pas la fenêtre. Si vous changez d’onglet
  entre-temps, le résultat va quand même dans ce fichier et la ligne d’état le
  nomme ; si vous modifiez le fichier entre-temps, rien n’est changé et la ligne d’état
  dit de relancer. Formater le document sur le même fichier pendant qu’il est formaté
  le signale ; un autre onglet peut être formaté en même temps. En mode gros fichier, il demande d’abord
  (*Formater big.xml ?*) avant un formatage qui ferait plus que doubler le nombre
  de lignes. Ce formateur ignore les paramètres de formatage ci-dessus,
  qui ne s’appliquent que via lemminx.
- **Structure** liste chaque élément, feuilles comprises, nommé par son nom
  qualifié et son attribut `name`, `id`, `match` ou `ref`, par exemple
  `xs:element name="note"` ou `xsl:template match="/"`. Avec le serveur, le
  plan n’affiche que le document, sans les lignes *Grammars* de lemminx.
- **Une DTD** (`.dtd`, `.ent`, `.mod`) liste ses déclarations dans Structure : chaque
  élément avec ses attributs, puis ses entités (`&name;` et `%name;`) et
  notations. Les commentaires et les sections `IGNORE` sont ignorés. Avec le serveur,
  le plan propre à lemminx est utilisé. Une DTD n’a pas d’aperçu en arbre XML.
- **Fermeture automatique des balises HTML/XML** : taper par habitude la balise fermante après celle
  qu’Editora a insérée (`x</from>`) passe par-dessus au lieu d’en écrire une seconde,
  mais seulement si c’est la balise fermante de l’élément que vous fermez. Taper
  `</b>` dans `<p>Hello <b>world|</p>` écrit `</b>` avant le `</p>`, et une
  faute de frappe comme `</itme>` devient une balise à part au lieu de renommer la balise
  fermante qui la suit. Tant qu’il passe par-dessus la balise fermante, chaque touche agit sur ce que vous
  avez tapé, pas sur la balise fermante : Backspace, Ctrl/Shift/Alt+Backspace, Delete,
  Enter, Tab, un collage et les suppressions Emacs. Une espace avant `>` est acceptée, et
  déplacer le curseur met fin au passage par-dessus. Il en va de même en HTML, où les noms de balises
  correspondent sans tenir compte de la casse. Avec le renommage automatique activé, les suppressions de mots Emacs (M-DEL, M-d) sur
  un nom de balise gardent le curseur dans cette balise, si bien que retaper le nom d’une balise fermante
  renomme son propre élément.

### Installer lemminx

**Installer…** sur la carte XML, la bannière d’un fichier XML, ou **Installer : Serveur
de langage…** installe **lemminx 0.31.2**, la version native de la publication
vscode-xml 0.29.3 de Red Hat sur GitHub (environ 17 Mo). Le téléchargement et le
programme qu’il contient sont tous deux vérifiés par rapport au SHA-256 que publie la version. Le
serveur installé reçoit une requête avant d’être gardé. Les Paramètres et
[Doctor](/docs/doctor) indiquent quel lemminx tourne, et Doctor
propose **Mettre à jour…** quand une version ultérieure d’Editora passe à une plus récente.

L’installation laisse vide la commande XML dans les Paramètres, et une commande vide lance
la copie propre à Editora avant tout ce qui se trouve dans votre `PATH`. **Rétablir la valeur par défaut**, ou
des paramètres importés d’un autre ordinateur, la gardent donc connectée.

La bannière n’est pas proposée tant que le serveur XML est désactivé. Quand la commande
XML que vous avez définie pointe vers un programme absent, elle ouvre les Paramètres au lieu
d’installer par-dessus.

La version native de lemminx a besoin de **glibc 2.34** ou plus récente sous Linux. Sur un
système plus ancien, Installer le dit et n’installe rien ; si le
[serveur Maven `pom.xml`](#pomxml-and-the-maven-server) est
installé, les fichiers XML utilisent à la place son lemminx Java, affiché comme *lemminx Java
0.30.1 (solution de repli)* dans les Paramètres et Doctor. Cette solution de repli est du XML simple : elle ne
charge jamais l’extension Maven, si bien qu’un pom dans un dossier non approuvé reste limité au schéma,
et elle valide et complète aussi le RELAX NG. Editora retire les fichiers de
signature des jars du serveur lors de leur installation (et corrige une installation
antérieure au démarrage suivant), ce dont la prise en charge de RELAX NG a besoin. Une commande
XML à vous qui chargerait lemminx-maven n’est pas démarrée : la barre
d’état dit pourquoi, Paramètres → LSP l’affiche comme un problème et Doctor comme une erreur.
Mettre à jour le serveur Maven arrête aussi le XML tant que le XML tourne sur son lemminx Java. Un serveur qui se termine dès
qu’il démarre affiche son propre message d’erreur dans la ligne d’état, les Paramètres et
Doctor, au lieu de *trouvé* et *OK*.

### pom.xml et le serveur Maven

Un `pom.xml` reçoit le **serveur qui connaît Maven** : lemminx JVM plus
l’extension lemminx-maven, affiché comme **lemminx-maven** dans les Paramètres, Doctor et la
barre d’état. Il ajoute la complétion des dépendances, des plugins et des GAV, la complétion de
`<scope>`, `<packaging>`, des phases, des goals et des paramètres de `<configuration>`
des plugins, un survol avec la version gérée d’une dépendance et l’endroit où elle est gérée,
Aller à la définition sur les parents, propriétés, modules et plugins, les propres
vérifications de Maven (un artefact qui ne peut pas être résolu, une version gérée absente ou en double,
un module absent), et des refactorisations comme *Extract as new property*.
Tous les autres fichiers XML gardent le lemminx natif rapide, et les
[paramètres XML](#xml-settings) s’appliquent aux deux.

Il tourne sur le **JDK par défaut** choisi sous Paramètres → Outils de build (sinon le `java` de votre `PATH`), pour Installer… comme pour le
serveur lui-même. Sa racine est le pom le plus externe d’une chaîne contiguë, si bien qu’un
réacteur multimodule est servi par une seule JVM : dans le projet ouvert, ouvert sans
projet, et pour un projet Maven à côté de celui qui est ouvert. La barre d’état indique
*chargé et prêt* seulement quand le serveur signale que sa propre initialisation Maven
est terminée, car il répond à la poignée de main bien avant de pouvoir répondre à une requête. Ses
diagnostics portent le nom du serveur, l’avis « resource is downloading » du schéma
est affiché comme une information plutôt qu’une erreur, et les éléments de propriété `${…}`
sont omis d’une complétion d’artefact sauf si vous avez tapé `$`.

**Approbation du dossier.** Pour construire le modèle Maven d’un pom, lemminx-maven récupère les
parents, BOM, plugins et extensions que le pom nomme, depuis les dépôts que le
pom nomme, et charge du code de plugin dans sa JVM. Il ne sert donc un pom que dans un
[dossier approuvé](/docs/trusted-folders) : le dossier sur lequel il tournerait
(le haut du réacteur) doit être approuvé. Tout autre `pom.xml` est édité avec le
serveur XML simple, qui le valide et le complète d’après le schéma POM
fourni, et son onglet affiche *L’édition avec Maven est désactivée tant que vous n’approuvez pas ce
dossier.* avec **Approuver le dossier** et **Plus tard**. **Approuver le dossier**, ou
**Espace de travail : Approuver ce dossier** depuis la palette, demande d’abord (Annuler est la
valeur par défaut) puis approuve le projet ouvert quand le fichier s’y trouve, sinon le
réacteur propre au pom. Pour tout autre fichier hors du projet, il n’approuve rien :
ouvrez d’abord le dossier de ce fichier comme projet. Dans chaque fenêtre, les poms ouverts du
dossier, onglets en arrière-plan compris, passent alors aussitôt au serveur Maven. Révoquer
cette approbation (Paramètres → Avancé → Dossiers approuvés) arrête le serveur Maven sur
le dossier et renvoie ses poms au serveur XML, avec leurs diagnostics.
Tant que le serveur Maven n’est pas installé, un pom dans un dossier non approuvé
propose plutôt de l’installer, en précisant qu’il ne s’exécute que dans les dossiers que vous approuvez.

**Schémas POM fournis.** Editora fournit les schémas Maven POM 4.0.0 et 4.1.0
et remet aux deux serveurs XML de cette machine un catalogue pour eux, avant vos
propres catalogues. Un pom qui nomme `maven-4.0.0.xsd` (en http ou https, ou l’ancien
`maven-v4_0_0.xsd`) se valide et se complète donc avec les téléchargements de schémas
désactivés, dans un dossier non approuvé ou hors de tout projet. Les copies sont dans `cache/schemas` sous
le dossier de configuration d’Editora ; **Vider** du cache des schémas XML dans Doctor les laisse en place.

**La complétion** liste les artefacts de votre dépôt local (`~/.m2`). **Chercher
dans Maven Central en complétant les coordonnées de pom.xml**, sur la carte du serveur sous
Paramètres → LSP et désactivé par défaut, interroge aussi search.maven.org pendant que vous tapez : ce
que vous tapez lui est donc envoyé ; rien n’est téléchargé d’avance. Modifier le
paramètre redémarre le serveur. Editora indique au serveur quel dépôt local
utiliser, en développant `${env.…}` et les propriétés système dans `<localRepository>` comme
le fait Maven. lemminx-maven garde ce qu’il résout dans `.lemminx-maven` à côté de
ce dépôt : `~/.m2/.lemminx-maven` par défaut, ou à côté du dossier
que nomme `<localRepository>` dans `~/.m2/settings.xml`. Les complétions de propriétés `${env.*}`
listent les noms des variables mais n’affichent jamais leurs valeurs. [Doctor](/docs/doctor) le liste comme
**Stockage d’artefacts de lemminx-maven** avec **Vider**.

**L’installer.** Tant que le serveur Maven n’est pas installé, un `pom.xml` dans un
dossier approuvé le propose dans une bannière qui dit ce qu’il ajoute, avec **Installer**
et **Plus tard**. Installer télécharge lemminx-maven 0.12.0 et les trois bibliothèques
que son bundle omet (Guava, Commons Lang et jsoup), environ 16 Mo au total, depuis
le dépôt Eclipse et Maven Central, chacune figée par version et somme de contrôle,
dans un seul dossier. Il démarre ensuite le serveur et lui envoie une requête de survol avant
de garder l’installation. Un serveur qui ne peut pas répondre est refusé avec la raison,
et l’installation précédente reste en place. Quand la commande que vous avez définie pour le
serveur pointe vers un programme absent, la bannière propose **Réglages…**
à la place. L’installation laisse vide la commande dans les Paramètres, et une commande vide
lance la copie propre à Editora : **Rétablir la valeur par défaut** la garde donc.

Un dossier auquel il manque l’un des jars, ou dont le jsoup n’est pas une version 1.14, ne
compte pas comme installé : `pom.xml` revient au serveur XML, la carte Paramètres →
LSP affiche *lemminx-maven : incomplet — Installer… le répare*, et
[Doctor](/docs/doctor) nomme les jars manquants à côté d’un
bouton **Installer…**. Cliquez-le une fois pour réparer le dossier. Installer met jsoup
1.14.3, la branche dont a besoin le moteur de rendu de documentation du serveur ; avec un jsoup plus récent,
chaque survol d’un élément documenté par un schéma échoue.

**Pendant que vous éditez un pom :**

- **Structure** nomme une `dependency`, un `plugin`, une `exclusion` ou une `extension` par
  son `groupId:artifactId`, et un `profile`, une `execution`, un `repository` ou un
  `pluginRepository` par son `id`, sur le serveur Maven comme sur le serveur XML.
- **Le survol** d’un plugin ou d’une dépendance renvoie au pom où il est géré ;
  suivre le lien ouvre ce pom à la ligne qui le gère. Tout lien `file:`
  se terminant par `#L28` ou `#L28,22` ouvre le fichier à cette ligne et cette colonne, sauf si
  un titre Markdown répond au même nom.
- ***Extract as new property in parent*** fonctionne avec le pom parent ouvert ou
  fermé. Si le parent a des modifications non enregistrées, ou a changé sur le disque depuis la
  requête, la modification est refusée avec une raison ; enregistrez-le et réessayez.
- Un **pom mal formé** (qui n’est pas du XML bien formé sur le disque) arrêterait
  partout la complétion des dépendances de lemminx-maven, qui ne proposerait plus que *Insert
  Comment* et *Insert CDATA*. Editora retire plutôt un tel pom de l’espace de travail
  du serveur Maven, pour que la complétion de groupId, artifactId et version
  continue de fonctionner, et la barre d’état le nomme : *broken/pom.xml mis de côté (XML
  mal formé, ligne 11)…*. Il examine les fichiers que lit le serveur Maven :
  `pom*.xml`, `*pom.xml` et `*.pom` jusqu’à dix niveaux de dossiers, `node_modules` et
  `build` compris, mais pas les dossiers cachés ni `target`. Editora n’agit que quand
  le serveur Maven lui-même signale l’échec, si bien qu’une réponse vide honnête
  ne change rien.
- lemminx-maven échoue aussi sur certains poms qui sont du XML bien formé : une balise donnée
  deux fois ou mal orthographiée, ou un DOCTYPE qui déclare des entités, sous un parent qu’il
  ne peut pas résoudre hors ligne. La barre d’état dit alors une fois que la complétion Maven
  est désactivée et nomme le pom et la ligne probables, par exemple *…probablement
  dup/pom.xml (`<dependencies>` apparaît deux fois, ligne 13)* ; le journal de l’application contient
  le message propre au serveur.
- Une fois ce pom corrigé (enregistré dans Editora, ou corrigé par un checkout ou un autre
  éditeur, dans n’importe quel dossier), Editora redémarre le serveur Maven pour ce projet
  seulement, et ses poms ouverts passent aussitôt au nouveau serveur. Le serveur Maven
  de chaque projet signale *chargé et prêt* de son côté.
- **XML : Revalider le fichier** valide à nouveau le pom.
