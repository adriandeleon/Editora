---
title: Extraits et modèles
description: "Développez du code passe-partout avec des extraits à tabulations, et créez de nouveaux fichiers à partir de modèles."
source: 8aca0b1f1e29
---

Editora a deux moyens apparentés pour ne plus retaper le code passe-partout : les **extraits** pour les
développements dans le texte, et les **modèles de fichiers** pour des fichiers entiers. Les deux ont
des syntaxes différentes : le corps d’un extrait utilise la syntaxe de tabulations de VS Code / TextMate,
et le corps d’un modèle est un fichier avec des espaces réservés `${variable}` nommés.

## Extraits

Tapez un déclencheur et appuyez sur **Tab**, ou choisissez dans la liste **Extrait : Insérer…**
(`C-c i`). Une fois l’extrait développé :

- Les espaces réservés sont présélectionnés pour que vous puissiez les remplacer en tapant.
- **Tab** / **Shift-Tab** parcourent les champs, et les miroirs se mettent à jour en direct.
- Un champ à choix affiche une liste déroulante.
- `$0` est l’endroit où le curseur arrive quand vous avez terminé.
- Chaque champ est encadré, les miroirs sont soulignés, et la position finale du curseur
  est marquée. La barre d’état indique où vous en êtes, par exemple **Extrait 2/3**.
- **Esc**, un clic sur ce segment de la barre d’état, ou **Extrait : Quitter les tabulations**
  (`snippets.endSession`) quitte les champs en gardant le texte. Sortir le curseur
  des champs fait de même, et Tab indente de nouveau.

Les corps utilisent la syntaxe standard : `$1`, `${1:default}`, les miroirs (un numéro
répété), les choix `${1|a,b|}`, et les [variables](#snippet-variables). Des extraits sont fournis
pour 35 langages, plus un jeu global qui s’applique à tous les fichiers. Le jeu
TypeScript s’applique aussi aux fichiers JSX et TSX.

![Le sélecteur d’extraits au-dessus d’un fichier Java : chaque déclencheur (main, psvm, cmain, class, interface, record, enum, sealed, package, import, ctor, method) avec sa description et un aperçu de son corps](/screenshots/docs/snippet-picker.png "Extrait : Insérer… liste les extraits du langage du fichier, chacun avec son déclencheur et un aperçu.")

### Développer avec Tab

Un déclencheur peut être un mot (`fori`), un jeton avec ponctuation (`#include`), ou jusqu’à
trois mots (`else if`). Tab ne développe pas un déclencheur à l’intérieur d’un commentaire ou d’une
chaîne, ni dans un fichier CSV/TSV ; là, il indente comme d’habitude. Un nom tapé juste
après un `.` est un membre, pas un déclencheur, donc Tab après `self.property`,
`re.match` ou `os.s` ne développe jamais d’extrait, dans aucun langage.

En Markdown et en texte brut, où des déclencheurs comme `code`, `link`, `bold` ou
`note` sont aussi des mots ordinaires, Tab prend soin de ne pas en développer un au milieu
d’une phrase :

- Un extrait qui forme un bloc à lui seul (un titre, une citation ou une alerte, une liste,
  un tableau, un bloc délimité, ou tout ce qui fait plusieurs lignes) ne se développe que lorsque son
  déclencheur commence la ligne, après l’éventuelle indentation ou les marques de citation `>`.
- Un déclencheur fait uniquement de lettres ne se développe que lorsqu’il est seul sur sa ligne.
  Un déclencheur avec des chiffres ou de la ponctuation (`h2`, `;sig`), ou collé au
  caractère qui le précède (`(code`), se développe n’importe où.

La liste d’autocomplétion propose toujours l’extrait en milieu de phrase, pour que vous puissiez
l’y choisir.

Un déclencheur tapé en entier passe avant les autres complétions. En Markdown et en
texte brut, aucune suggestion du dictionnaire ni suggestion IA en ligne ne s’affiche par-dessus, donc Tab
développe l’extrait. Avec un serveur de langage, l’extrait du déclencheur est la première
ligne, en surbrillance, de la liste d’autocomplétion, donc Tab ou Enter le prend.

Les extraits fournis `date` et `time` sont des mots ordinaires, donc Tab seul les laisse
tranquilles. Ils sont proposés dans la liste d’autocomplétion et dans la liste **Extrait : Insérer…**,
et, en Markdown et en texte brut, comme suggestion en ligne en fin de
ligne (`date → Current date (YYYY-MM-DD)`), que Tab accepte.

### Extraits shell

Les extraits shell fournis s’adaptent au script dans lequel ils se développent. Dans un script dont
la ligne `#!` nomme un shell POSIX sans le `[[ ]]` de bash (`sh`, `dash`, `ash` ou
`posh`), `if`, `elif`, `while` et `until` écrivent leur test sous la forme `[ condition ]`
au lieu de `[[ condition ]]`. Sans ligne `#!`, un script est traité comme du bash.

Les déclencheurs comprennent `if`, `elif` (aussi `elseif`), `else`, `for_in`, `for_i`,
`while`, `until`, `case`, `function`, `arith` (aussi `expr`, pour `$(( … ))`),
`echo`, `read` et `break`. L’extrait `case` place chaque `;;` au niveau du
corps de son élément, comme l’éditeur l’indente quand vous le tapez.

Plusieurs de ces déclencheurs sont aussi des mots-clés du shell. Ainsi, dans un script shell,
**Enter** sur une ligne d’autocomplétion qui ne fait que répéter le mot que vous venez de taper ferme
la liste et commence une nouvelle ligne : taper `else`, marquer une pause, puis appuyer sur Enter
donne une nouvelle ligne, pas l’extrait `else`. **Tab** le développe toujours, et Enter
prend toujours une ligne plus longue comme `elseif`.

**Paramètres → Extraits → Développer les extraits avec Tab** (activé par défaut, aussi **Affichage :
Basculer le développement des extraits avec Tab**, `view.toggleSnippetTabExpansion`) désactive complètement
le développement avec Tab. Les extraits ne viennent alors que de la liste d’autocomplétion et de
**Extrait : Insérer…**.

### Extraits Python

Les extraits Python fournis couvrent les instructions habituelles : `def` et `defs` (une
méthode avec `self`), `deft` et `defst` (avec un type de retour), `class`, `classd`
(avec une classe de base) et `classi` (avec une docstring et un `__init__`), `if`,
`elif`, `else`, `ifelse`, `ifmain` (la garde `if __name__ == "__main__":`),
`for`, `forr` (sur un `range`), `while`, `with`, `try`, `trya`, `tryf` et
`tryef` (avec des blocs `else` et `finally`), `except`, `exceptas`, `match`,
`case`, `casew` (le joker `case _:`), `lambda`, `property`, `import` et
`fromim`. Les corps `except` relancent avec un simple `raise`, ce qui conserve la
trace d’appels d’origine. `#env` écrit une ligne `#!/usr/bin/env python3`, et `#cell`
et `#mark` écrivent des marqueurs de cellule `# %%`.

Quelques-uns écrivent un morceau de ligne : `self` écrit `self.`, `dunder` un
nom de style `__init__` avec le nom sélectionné, `doc` une docstring dont les guillemets
fermants sont sur la ligne suivante et `##` une docstring sur une ligne, et `#ignore` un commentaire `# pyright: ignore[]`
avec le curseur entre les crochets. Aucun déclencheur Python ne fait un seul caractère, donc
Tab après un `s` ou un `#` isolé indente.

Plusieurs portent le nom d’un mot-clé (`try`, `if`, `for`). Quand la
liste propose un extrait qui ne fait que répéter le mot que vous avez tapé, Enter termine la ligne
comme d’habitude ; appuyez sur Tab pour développer l’extrait.

### Extraits Java

Les extraits Java fournis couvrent :

- **Déclarations :** `class`, `interface`, `record` et `enum` nommés d’après le
  fichier, `sealed` (une interface scellée avec deux implémentations record),
  `package` (le paquetage du dossier sous `src/main/java` ou
  `src/test/java`), `import`, `ctor` (un constructeur pour la classe du fichier),
  `main` (aussi `psvm`) et `cmain` (le `void main()` d’un fichier source
  compact).
- **Méthodes et champs :** `method`, `static_method` et `field` (chacun avec un
  choix de modificateur d’accès), `private_method`, `public_method`,
  `protected_method`, `private_static_method`, `public_static_method`,
  `private_field`, `protected_field`, `public_field`, `const` (aussi `psf`, une
  constante `static final`) et `new`.
- **Sortie et journalisation :** `sysout` (aussi `sout`), `soutv` (une valeur avec son
  nom), `souf` (aussi `printf`), `syserr` (aussi `serr`), `ioprintln` (aussi
  `iop`) et `ioreadln` pour la classe IO du JDK 25, `logger` (un champ `System.Logger`,
  sans dépendance) et `slf4j` (un champ de journalisation SLF4J avec ses
  imports).
- **Instructions :** `if`, `ifelse`, `ifnull` (aussi `ifn`), `ifnotnull` (aussi
  `inn`), `instanceof` (aussi `inst`, avec une variable de motif), `switch` (avec
  des cas fléchés), `switchexpr` (aussi `sw`), `fori`, `forr` (en décomptant),
  `foreach` (aussi `iter`), `formap` (sur les entrées d’une map), `while`,
  `dowhile`, `try_catch`, `try_finally`, `try_resources` (aussi `twr`), `throw`
  (aussi `thr`) et `synchronized`.
- **Expressions et threads :** `lambda`, `stream` (un pipeline filter, map et
  toList), `textblock` (aussi `tb`), `vthread` (lance un thread virtuel) et
  `vexecutor` (un exécuteur à un thread virtuel par tâche, fermé à la fin).
- **JUnit 5 :** `test`, `ptest` (un test paramétré), `beforeeach`,
  `aftereach` et `assertthrows`.

**Entourer de.** Sélectionnez des lignes entières et choisissez `if`, `ifelse`, `ifnull`,
`ifnotnull`, `fori`, `forr`, `foreach`, `while`, `dowhile`, `try_catch`,
`try_finally`, `try_resources` ou `synchronized`, et les lignes deviennent le
corps du bloc, réindentées pour s’y ajuster. **Code ▸ Entourer de…**
(`snippets.surround` ; Ctrl+Alt+T, ⌥⌘T sur macOS, dans le jeu de raccourcis IntelliJ) ne liste
que les extraits qui entourent une sélection ; sans sélection, il entoure la
ligne courante, et une sélection sur plusieurs lignes entoure les lignes entières qu’elle
touche. Esc rend le curseur et la sélection que vous aviez. **Extrait : Insérer…**
(Ctrl+J, ⌘J sur macOS, dans le jeu de raccourcis IntelliJ) propose les mêmes extraits parmi tous
les autres, et sans sélection ils se développent comme d’habitude. Tout extrait qui
utilise `$TM_SELECTED_TEXT` entoure une sélection de la même façon : la valeur d’une variable sur plusieurs
lignes prend l’indentation de la ligne où elle se trouve.

Le serveur de langage Java propose ses propres modèles sous certains des mêmes
noms (`sysout`, `fori`, `try_catch` et d’autres). Un modèle du serveur portant le nom
d’un de vos extraits, fourni ou personnel, est retiré de la liste d’autocomplétion,
si bien que la liste n’affiche qu’une ligne pour le déclencheur : l’extrait que Tab développe.

### Extraits HTML

Les extraits HTML couvrent les éléments par leur nom (`div`, `ul`, `table`, `form`,
`video` et les autres), plus `div.`, `div#` et `div.#` (et de même pour `p`,
`ul` et `ol`) pour un élément avec une classe, un id ou les deux.

- `!` et `html5` insèrent une page entière. Le premier champ est la valeur de `lang`
  (`en`), et le curseur finit dans le `<body>`. `html5` lie aussi une feuille de style.
- `doctype` insère `<!DOCTYPE html>`, et `link` un lien vers une feuille de style
  (`<link rel="stylesheet" href="">`).
- Les éléments obsolètes (`big`, `command`, `keygen`, `menuitem`) ne sont pas proposés.

Dans une page HTML, les extraits proposés dépendent de l’endroit où vous tapez : les extraits
CSS dans un `<style>`, les extraits JavaScript dans un `<script>`, et aucun
à l’intérieur d’une balise, si bien que `col` dans une feuille de style propose `color` plutôt que `<col>`.
L’endroit où vous êtes est déterminé en remontant jusqu’à la balise ouvrante `<script>` ou `<style>`, jusqu’à
100 000 caractères en arrière, si bien qu’un long script en ligne compte toujours. Les modèles HTML
(Jinja, Twig, ERB…) et les fichiers Handlebars reçoivent les extraits HTML. Là où aucun
extrait ne correspond, Tab développe une [abréviation Emmet](/docs/html#emmet).

### Extraits XML

Les 25 extraits XML couvrent :

- **Balisage :** `?xml` (la déclaration XML), `tag` (un élément dont le nom est
  reproduit dans la balise fermante), `tagc` (autofermant), `taga` (avec un attribut),
  `tagb` (son contenu sur ses propres lignes indentées), `attr`, `comment`, `cdata` et
  `pi` (une instruction de traitement).
- **Associer une grammaire :** `xsi` (un XSD sans espace de noms cible), `xsins` (un
  XSD avec un espace de noms cible), `xml-model` (un schéma RELAX NG ou autre) et
  `doctype` (une DTD externe).
- **XSD :** `xsschema`, `xselement`, `xscomplex` (un élément avec un type complexe
  et une séquence), `xsattribute` et `xssimple` (un type simple restreint à une
  énumération).
- **XSLT :** `xslstylesheet`, `xsltemplate`, `xslvalue`, `xslforeach`, `xslif`,
  `xslchoose` et `xslapply`.

`tag`, `taga`, `tagb`, `comment`, `cdata`, `xscomplex`, `xsltemplate`,
`xslforeach`, `xslif` et `xslchoose` entourent la sélection, donc **Entourer de**
fonctionne en XML : sélectionnez quelques lignes et entourez-les d’un élément, d’un commentaire, de CDATA ou
d’un bloc XSLT.

### Extraits pom Maven

Un `pom.xml` (ou tout fichier qui
[s’affiche en aperçu comme un pom](/docs/previews#maven-poms)) reçoit ses propres extraits en plus
des extraits XML : `dep` (une dépendance avec groupe, artefact et version), `depm` (une
dépendance sans version, gérée par un parent ou un BOM), `dept` (une
dépendance de portée test), `bom` (un import de BOM pour `<dependencyManagement>`),
`plugin` (un plugin avec un bloc `<configuration>`), `exec` (une `<execution>`
qui lie un goal à une phase), `profile` (un profil activé par une propriété),
`prop` (une entrée `<properties>` dont le nom est reproduit dans la balise fermante),
`module` et `repo`. Ils se trouvent dans `maven-pom.json`, donc les vôtres vont dans
`snippets/maven-pom.json`.

### Variables d’extrait

Une variable s’écrit `$NAME` ou `${NAME}`, et `${NAME:default}` fournit une
valeur pour le cas où elle est vide. Un `$name` qu’Editora ne connaît pas reste dans le texte tel que
tapé.

| Variables | Valeur |
| --- | --- |
| `TM_FILENAME`, `TM_FILENAME_BASE`, `TM_DIRECTORY`, `TM_FILEPATH` | Le nom du fichier, son nom sans extension, son dossier et son chemin complet |
| `RELATIVE_FILEPATH` | Le chemin du fichier relatif au projet |
| `WORKSPACE_NAME`, `WORKSPACE_FOLDER` | Le nom et le dossier du projet ouvert dans la fenêtre de l’extrait (vides sans projet, et dans un tampon sans titre) |
| `TM_SELECTED_TEXT`, `SELECTION` | La sélection au moment où l’extrait a été inséré |
| `TM_CURRENT_LINE`, `TM_CURRENT_WORD` | La ligne et le mot au curseur |
| `TM_LINE_INDEX`, `TM_LINE_NUMBER` | La ligne du curseur, comptée à partir de 0 et à partir de 1 |
| `CLIPBOARD` | Le texte du presse-papiers |
| `CURRENT_YEAR`, `CURRENT_YEAR_SHORT`, `CURRENT_MONTH`, `CURRENT_MONTH_NAME`, `CURRENT_MONTH_NAME_SHORT`, `CURRENT_DATE`, `CURRENT_DAY_NAME`, `CURRENT_DAY_NAME_SHORT` | Des parties de la date du jour |
| `CURRENT_HOUR`, `CURRENT_MINUTE`, `CURRENT_SECOND`, `CURRENT_SECONDS_UNIX`, `CURRENT_TIMEZONE_OFFSET` | Des parties de l’heure actuelle |
| `UUID`, `RANDOM`, `RANDOM_HEX` | Un UUID aléatoire, six chiffres aléatoires, six chiffres hexadécimaux aléatoires |
| `LINE_COMMENT`, `BLOCK_COMMENT_START`, `BLOCK_COMMENT_END` | Les marqueurs de commentaire du langage du fichier |

### Vos propres extraits

Les extraits utilisateur se trouvent dans votre dossier de configuration sous `snippets/<language>.json` (ou
`global.json`). Les extraits sont fusionnés par nom dans l’ordre fourni, plugin, utilisateur,
si bien que votre extrait remplace un extrait fourni ou de plugin du même nom. Quand deux
extraits partagent un déclencheur, les deux restent dans la liste d’autocomplétion et dans le sélecteur, et
Tab développe le vôtre avant celui d’un plugin ou un extrait fourni. Trois commandes permettent de
les gérer :

- **Extrait : Gérer…** ouvre **Paramètres → Extraits**, où vous les ajoutez, modifiez et
  supprimez sans toucher au JSON. La liste a un filtre et une colonne de déclencheurs,
  et le sélecteur **Langage** liste tous les langages qu’Editora connaît, pour que
  vous puissiez commencer des extraits pour un langage qui n’en a pas encore.
- **Extrait : Modifier les extraits utilisateur…** ouvre le fichier du langage courant. Il
  se recharge quand vous enregistrez.
- **Extrait : Recharger les extraits** prend en compte les modifications sans redémarrage.

La page Extraits n’a pas de bouton Enregistrer. Une modification s’applique quand vous appuyez sur Enter,
quand vous quittez le champ, ou un instant après que vous avez arrêté de taper. Un nouveau **Nom**
ne s’applique que sur Enter ou quand vous quittez ce champ, si bien qu’un nom à moitié tapé ne
renomme jamais l’extrait. **Supprimer** demande confirmation avant de supprimer un de vos extraits. Un
déclencheur ne peut pas contenir d’espace, car Tab ne pourrait jamais le développer : le
champ **Déclencheurs** devient rouge et dit pourquoi, et rien n’est enregistré avant que vous ne
corrigiez.

Une modification sur la page Extraits réécrit tout le fichier du langage en JSON simple,
si bien que les commentaires qu’il contient sont perdus. Quand le fichier a des commentaires, Editora demande confirmation avant
la première modification ; **Non** n’écrit rien et laisse le fichier tel quel. Pour garder
vos commentaires, modifiez plutôt le fichier avec **Extrait : Modifier les extraits utilisateur…**.

Le format est le JSON des extraits de VS Code, et le lecteur est tolérant avec les
fichiers du monde réel. Un extrait peut avoir plusieurs déclencheurs : un tableau `prefix` dans le
JSON, ou une liste séparée par des virgules dans le champ **Déclencheurs** des Paramètres. Un champ `scope`
(une liste d’identifiants de langage séparés par des virgules) limite un extrait à ces
langages. Un fichier qui contient une erreur est signalé avec son nom, la raison et la
ligne, et seule l’entrée fautive est ignorée.

Un fichier d’extraits écrit par Editora porte `"schemaVersion": 1`, qui indique dans quel
format il est. Un fichier qui ne l’a pas se charge comme avant et reçoit le marqueur la prochaine
fois qu’Editora l’enregistre. Un fichier d’extraits écrit par un Editora plus récent dans un format plus
récent n’est pas chargé : il est laissé exactement tel quel, une copie est conservée à côté
(`java.json.v2.bak`, par exemple), l’enregistrement dans ce fichier est refusé, et la
[Synchronisation des paramètres](/docs/settings-sync) ne le fusionne pas.

### Modifier ou désactiver un extrait fourni

Les extraits fournis apparaissent dans **Paramètres → Extraits** à côté des vôtres. En modifier un
enregistre votre propre version sous le même nom, qui remplace l’extrait fourni
pour tous ses déclencheurs ; **Supprimer** rétablit l’extrait fourni. **Désactiver**
coupe un extrait sans rien supprimer, et **Activer** le rétablit. Dans
le JSON, un extrait fourni désactivé est une entrée qui porte le nom de cet extrait et
`"disabled": true`.

## Modèles de fichiers

**Nouveau fichier depuis un modèle** (`C-c C-n`, aussi un bouton de la barre d’outils) crée un fichier,
ou tout un ensemble de fichiers, à partir d’un modèle réutilisable. Un sélecteur choisit le
modèle et indique d’où vient chacun (fourni, le vôtre ou celui d’un plugin), puis
un petit assistant demande les variables qu’il déclare et qu’Editora ne peut pas remplir
lui-même.

![Le sélecteur Nouveau fichier depuis un modèle : Java Class, Java Compact Source, HTML Page, Markdown Document, Python Script, Node.js Script, Shell Script, Zsh Script, JUnit 5 Test et d’autres, chacun marqué Bundled avec une description](/screenshots/docs/template-picker.png "Nouveau fichier depuis un modèle indique d’où vient chaque modèle et ce qu’il crée.")

Editora fournit 37 modèles :

- **Code :** une classe Java, un fichier source Java compact, un test JUnit 5, un script
  Java avec shebang (un fichier sans extension que le lanceur `java` exécute directement), un
  `pom.xml` Maven (dans la forme de quickstart : Java 21, JUnit 5 via son BOM,
  Surefire 3), un script Python, un module de test pytest, un script Node.js, des scripts shell
  et Zsh, une page HTML (**HTML Page**), et une page HTML avec une
  feuille de style qu’elle lie (**HTML Page + CSS**), les deux avec `<!DOCTYPE html>`,
  `UTF-8` et la balise meta viewport.
- **XML :** un schéma XML (XSD) avec un espace de noms cible et un élément, une feuille de style
  XSLT avec le modèle identité, et un document XML associé à un schéma
  (`xsi:noNamespaceSchemaLocation`), si bien que le
  [serveur XML](/docs/xml#language-server) le valide et le complète dès le départ.
- **Fichiers qu’Editora affiche en aperçu ou exécute :** un document Markdown, un document Typst
  (seul, ou avec sa mise en page dans un `template.typ` réutilisable), un diagramme
  Mermaid, une chronologie Markwhen, et des requêtes HTTP avec des vérifications `@assert` et `@capture`
  plus des fichiers d’environnement dev et prod.
- **Rédaction :** un README, un journal des modifications au format Keep a Changelog, un
  enregistrement de décision d’architecture, un article de blog avec un en-tête YAML, et des notes
  de réunion.
- **Fichiers de projet :** la licence MIT (avec l’année en cours et votre nom d’auteur) et
  la licence Apache 2.0, des fichiers `.gitignore` pour Java, Python et Node, un
  `.editorconfig`, des modèles d’issue et de pull request GitHub, et un Dockerfile
  Java multi-étapes, seul ou avec un `compose.yaml` et un `.dockerignore`.
- **Projets :** un projet Python et un projet Node.js TypeScript (qui installe
  TypeScript 5.9 ; voir [pourquoi](/docs/javascript-typescript#language-server)). Le
  `npm start` du projet TypeScript exécute `tsx src/index.ts`, et son `npm test`
  exécute `node --import tsx --test` sur les fichiers `src/**/*.test.ts` ;
  `tsx`, `typescript` et `@types/node` sont ses dépendances de développement, et `npm run build` compile vers
  `dist/` avec `tsc`.

Chaque champ affiché par l’assistant est prérempli, si bien qu’appuyer sur **Créer** sans
rien changer donne un fichier qui fonctionne.

### Syntaxe des modèles

Le corps d’un modèle est un fichier, pas un extrait. Exactement trois formes sont spéciales, dans un
corps, un nom de fichier ou un chemin :

| Forme | Signification |
| --- | --- |
| `${variable}` | Une variable : une variable intégrée, ou une que l’assistant demande |
| `${variable:default}` | La même, avec la valeur utilisée quand rien n’en fournit. L’assistant la préremplit. |
| `${cursor}` | L’endroit où le curseur arrive à l’ouverture du fichier. Elle est retirée du texte. |

Tout le reste est écrit tel quel : `$1`, `$HOME`, `$@`, `${arr[0]}`, `$(date)`
et les barres obliques inverses sont littéraux, si bien que du contenu shell ou awk n’a besoin d’aucun échappement. Pour
écrire un `${name}` littéral, doublez le dollar : `$${name}`.

Ces variables sont remplies pour vous au lieu d’être demandées : `${author}`,
`${projectName}`, `${packageName}`, `${packageDeclaration}`, `${fileName}`,
`${baseName}`, `${extension}`, `${date}`, `${year}` et `${time}`.
`${packageDeclaration}` est une ligne `package x.y;` complète suivie d’une ligne vide,
ou rien quand le fichier est en dehors d’un paquetage. Les variables d’extrait qui commencent
par `TM_` ou `CURRENT_` fonctionnent aussi dans les modèles.

### L’assistant

L’assistant demande chaque variable qui n’est pas intégrée, plus les variables intégrées qu’il
ne peut pas déterminer. Cela inclut le nom principal du modèle (le nom de la classe, le
nom de base du fichier ou le paquetage) quand le nom du fichier en dépend, et le
nom du projet quand aucun projet n’est ouvert. Les champs ont des libellés lisibles : un modèle
peut fournir les siens, et sinon un nom comme `issueTitle` s’affiche comme *Issue
title*.

L’assistant a un champ **Dossier** (avec un bouton Parcourir). Pour un modèle à un seul fichier,
il est facultatif : laissez-le vide pour créer un tampon non enregistré, ou choisissez un
dossier pour écrire le fichier sur le disque. Un modèle multi-fichiers exige un dossier.
Lancer **Nouveau → Depuis un modèle…** depuis le menu contextuel d’un dossier du projet
préremplit ce dossier. Les deux parcours sont aussi les commandes `template.new` et
`template.newInFolder`.

Avant d’écrire quoi que ce soit, l’assistant liste les fichiers qui existent déjà dans le
dossier. Ils sont conservés tels quels ; appuyer de nouveau sur **Créer** ne crée que ceux
qui manquent. Un modèle n’écrase jamais un fichier. Une fois terminé, le fichier qui
contient `${cursor}` s’ouvre avec le curseur à cet endroit.

Les fichiers créés se terminent par un saut de ligne et suivent le
[`.editorconfig`](/docs/editorconfig) du projet : ses fins de ligne, et ses
`indent_style` et `indent_size`. Les corps de modèles sont écrits avec des niveaux de quatre
espaces, et chaque niveau devient une tabulation ou le nombre d’espaces configuré. Un
script shell fait exception pour les fins de ligne : il est toujours écrit avec LF,
car bash ne peut pas exécuter un script avec des fins de ligne CRLF.

Le modèle **Node.js Script** écrit un fichier `.js` avec un shebang `#!/usr/bin/env node`
et une `async function main(args)`. Une erreur levée depuis `main` est
affichée et fixe un code de sortie non nul. Il s’exécute depuis son ▶ dans la gouttière (voir
[Scripts Node.js](/docs/javascript-typescript#running)). **Nouveau ▸ Scripts ▸
Node.js** dans le menu contextuel de l’arborescence du projet crée le même type de fichier
sans l’assistant.

Un fichier qui commence par `#!`, comme les scripts shell, Zsh et Node.js, est
créé exécutable sous Linux et macOS. Sur un système de fichiers sans cette permission
(Windows, FAT, certains lecteurs réseau), la barre d’état le signale : exécutez le script avec
son interpréteur (`bash tool.sh`), et marquez-le exécutable dans Git avec
`git update-index --chmod=+x tool.sh`.

### Paquetages Java

Un modèle Java créé dans un dossier reçoit le paquetage de ce dossier. Editora
cherche un dossier `src/main/java` ou `src/test/java` au-dessus du fichier, ou un simple
`src` directement sous la racine du projet, et lit le paquetage dans le chemin qui suit.
La recherche s’arrête à la racine du projet, et des dossiers comme
`src/main/resources` ne sont pas des racines de sources. Le modèle Java Class écrit la
ligne `package` correspondante, ou aucune en dehors d’un paquetage.

### Vos propres modèles

Déposez des fichiers JSON de modèles dans votre dossier de configuration sous `templates/`. Le nom du fichier
sans `.json` est l’identifiant du modèle, et les modèles se remplacent les uns les autres par identifiant dans
l’ordre fourni, plugin, utilisateur. Le nom d’auteur utilisé par `${author}` vient de
**Paramètres → Modèles → Auteur** (par défaut, votre utilisateur du système).

- **Modèle : Gérer…** ouvre **Paramètres → Modèles** pour ajouter, modifier ou supprimer
  des modèles à un seul fichier, y compris ceux que fournissent les plugins. Modifier un modèle fourni
  ou de plugin enregistre dans votre dossier `templates/` une copie qui le remplace ;
  **Supprimer** demande d’abord confirmation, supprime votre copie, et l’original revient. Il n’y
  a pas de bouton Enregistrer : une modification s’applique sur Enter, quand vous quittez le champ, ou un
  instant après que vous avez arrêté de taper. L’**Id** est le nom du fichier, il ne s’applique donc que
  sur Enter ou quand vous quittez le champ, et un Id vide conserve l’ancien.
- **Modèle : Modifier les modèles utilisateur…** (`template.editUser`) ouvre une liste : choisissez
  un de vos modèles pour l’ouvrir en JSON, choisissez **Nouveau modèle…** pour un fichier
  de départ, ou choisissez **Personnaliser** sur un modèle fourni ou de plugin pour le copier dans
  votre dossier. Les modèles multi-fichiers se modifient de cette façon.
- **Modèle : Recharger les modèles** relit le dossier. Enregistrer un fichier de modèle dans
  Editora l’applique aussitôt.

Un modèle à un seul fichier ressemble à ceci :

```json
{
  "name": "Java Class",
  "description": "A public Java class with a main method",
  "language": "java",
  "fileName": "${className:Main}.java",
  "labels": { "className": "Class name" },
  "body": ["${packageDeclaration}public class ${className:Main} {", "    ${cursor}", "}"]
}
```

- `name` est obligatoire. `body` est une chaîne ou un tableau de lignes.
- `fileName` est le nom du fichier créé et peut contenir des variables.
- `language` fixe la grammaire du fichier créé quand son nom seul n’en
  sélectionne pas une.
- `labels` associe une variable au libellé qu’affiche son champ dans l’assistant.
- Un modèle multi-fichiers a `"files": [{ "path": "...", "body": "..." }]`
  au lieu de `fileName` et `body`. Les chemins sont relatifs au dossier choisi, peuvent
  contenir des variables et ne peuvent pas mener en dehors de ce dossier.

Un fichier qui n’a pas cette forme est ignoré. Le sélecteur et **Modèle : Recharger
les modèles** nomment le fichier, la raison, et la ligne d’une erreur de syntaxe JSON.

Un modèle que vous enregistrez porte `"schemaVersion": 1`, qui indique dans quel format il
est ; un modèle qui ne l’a pas se charge comme avant. Un modèle écrit par un
Editora plus récent dans un format plus récent n’est pas chargé : il est laissé exactement tel quel, et une copie
est conservée à côté (`<id>.json.v2.bak`, par exemple).

### Démarrer un projet

**Nouveau projet à partir d’un modèle** (`project.newFromTemplate`) utilise un modèle multi-fichiers
pour démarrer un projet. Choisissez le modèle, puis saisissez un **Nom du projet**
et un **Emplacement** ; l’assistant affiche le dossier qu’il crée. Editora crée
`<location>/<name>`, y écrit les fichiers du modèle, et ouvre le dossier comme
projet dans sa propre fenêtre sur le fichier principal du modèle. L’emplacement par défaut
est le dossier à côté du projet actif, ou votre dossier personnel. Un dossier qui
existe déjà et n’est pas vide est refusé. Le nom que vous saisissez est
`${projectName}` et, sous une forme valide pour un paquetage (`my-app` devient `my_app`),
la valeur par défaut de `${packageName}`.

Le modèle **Python Project** écrit une disposition `src` : `src/<package>/` avec
`__init__.py` et `main.py`, un `tests/test_main.py` qui s’exécute avec `unittest` ou
pytest, un `pyproject.toml` avec une commande console pour `main()` et les paramètres de pytest
qui trouvent `src/`, un `.gitignore` et un README. Les commandes du README
fonctionnent sur le projet tout juste créé : créez un environnement virtuel avec
`python3 -m venv .venv`, installez-y le paquet avec `pip install -e .`,
puis exécutez-le avec `python -m <package>.main` (ou la commande installée) et testez-le
avec `python -m unittest discover -s tests` ou `pytest`.

Le modèle **Node.js TypeScript Project** écrit un module, un test `node:test`,
`package.json`, `tsconfig.json`, un `.gitignore` et un README. Tous les autres
modèles multi-fichiers, y compris les vôtres, apparaissent dans le même sélecteur.

## Nouveaux fichiers par type

**Fichier : Nouveau fichier de type…** (`file.newFileOfType`, aussi **Nouveau** dans le menu contextuel de
l’arborescence du projet) crée un fichier vide ou minimal d’un type choisi
(une classe, une interface, un record ou une enum Java, un fichier Markdown, un script Python,
du YAML, etc.) dans le dossier courant. Il ne demande qu’un nom.

- L’extension du type est ajoutée sauf si le nom se termine déjà par une extension connue, si bien que
  `release-1.2` en tant que fichier Markdown devient `release-1.2.md`.
- Un type Java reçoit la ligne `package` de son dossier, comme décrit sous
  [Paquetages Java](#java-packages).
- Un fichier Shell commence par `#!/usr/bin/env bash` et `set -euo pipefail`, et un
  fichier Zsh par `#!/usr/bin/env zsh`, `emulate -L zsh` et
  `setopt errexit nounset pipefail` (le même préambule que le modèle Zsh
  Script). Le curseur attend après une ligne vide. Les deux sont créés exécutables,
  et, comme les modèles, ils suivent `.editorconfig`.
- Un fichier Python commence comme le modèle Python Script : une ligne
  `#!/usr/bin/env python3`, une docstring, une fonction `main()` et une
  garde `if __name__ == "__main__":`, avec le curseur dans `main()`. Il est aussi créé
  exécutable.
- **HTML** commence par une page HTML5 : le doctype, `lang="en"`, les balises meta charset
  et viewport, et un `<title>` contenant le nom que vous avez tapé, avec le curseur
  dans le `<body>`.
- **XML** commence par une déclaration XML et un élément `<root>`, avec le curseur
  à l’intérieur. **XML Schema** (`.xsd`) commence par un `xs:schema` et un
  élément, **XSLT** (`.xsl`) par une feuille de style contenant le modèle identité,
  et **SVG** par un élément `<svg>` et son `viewBox`.
- Un nom qui ne peut pas fonctionner est refusé avec la raison : un nom que Windows réserve
  (`CON`, `NUL`, `COM1`), l’un des caractères `< > : " | ? *`, un point ou une espace
  final, ou un nom qui commence par `~`. Pour les types Java, un mot-clé ou un nom
  avec une autre extension (`Foo.txt`) est également refusé.

## Chevauchement avec l’autocomplétion

Les préfixes d’extraits apparaissent aussi dans l’[autocomplétion](/docs/languages#autocomplete) :
accepter un extrait depuis la liste d’autocomplétion démarre une vraie session de tabulations
au lieu d’insérer du texte brut.
