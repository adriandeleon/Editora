---
title: Coloration, autocomplétion et orthographe
description: "Grammaires TextMate, langages pris en charge, autocomplétion et vérification orthographique."
source: 87eaca980508
---

## Coloration syntaxique

La coloration utilise des **grammaires TextMate** via tm4e. Quand vous ouvrez un
fichier, Editora associe son extension (ou, pour un `Dockerfile`, son nom) à une
grammaire embarquée et découpe le document en jetons ligne par ligne. Ce
découpage est **avec état**, donc les commentaires de bloc et les heredocs sont
colorés correctement sur plusieurs lignes, et **incrémental**, donc une
modification ne redécoupe qu’à partir de la ligne modifiée, hors du thread de
l’interface. Les couleurs des jetons viennent du thème actif de l’éditeur.

Les fichiers sans grammaire embarquée restent sans style plutôt que d’être
colorés au hasard.

Les longues lignes ne sont colorées que tant que cela reste peu coûteux. Une
ligne de 2 000 caractères ou plus qui se découpe en plus de 400 jetons, ou qui
ne se termine pas dans la demi-seconde qu’une passe de coloration accorde aux
longues lignes, est affichée en texte brut, avec ses crochets non colorés. Un
long commentaire, une longue chaîne ou un long paragraphe Markdown a peu de
jetons, donc il garde ses couleurs. Les couleurs sémantiques d’un serveur de
langage ne sont pas dessinées sur les lignes de 2 000 caractères ou plus, et une
ligne de plus de 20 000 caractères n’est jamais colorée. Les fichiers faits
surtout de longues lignes s’ouvrent en
[Mode Affichage](/docs/editing#read-only-and-view-mode).

### Langages pris en charge

Editora fournit une grammaire pour chacun de ceux-ci :

| Groupe | Langages et types de fichiers |
| --- | --- |
| JVM | Java, Kotlin, Groovy (et les fichiers de build Gradle), Scala (et les builds sbt et Mill), Clojure (et EDN) |
| Systèmes | C, C++, C#, Go, Rust |
| Scripts | Python, Ruby, Elixir, PHP, Lua, Dart, JavaScript, TypeScript, JSX et TSX |
| Shells et builds | Bash et les autres scripts shell, PowerShell, batch DOS, Makefile, `justfile` |
| Web et documents | HTML (et les modèles HTML), CSS, Astro, XML et ses dialectes, Markdown, Typst |
| Données et configuration | JSON, JSON Lines, YAML, TOML, INI, `.properties` Java, CSV et TSV, `.env`, SQL, GraphQL, Protocol Buffers, Terraform et HCL, Dockerfile, `requirements.txt` de pip |
| Diagrammes et requêtes | Mermaid, Markwhen, Graphviz DOT, PlantUML, fichiers de requêtes `.http` |
| Fichiers système | unités systemd, entrées de bureau, crontab, Caddyfile, `/etc/hosts`, `fstab`, configuration SSH, configuration Git, `.gitattributes`, `.gitignore` et les autres fichiers d’exclusion, fichiers de contrôle et changelogs Debian, sources APT, `interfaces` réseau, fichiers journaux, diffs et patchs |

Deux de ses grammaires ne fonctionnent qu’à l’intérieur d’autres : une pour les
commentaires Javadoc, et une pour le HTML dans un fichier Markdown. JavaScript
utilise la grammaire TSX, donc le JSX dans un fichier `.js` est coloré.

XML couvre aussi ses dialectes : les DTD (`.dtd`, `.ent`, `.mod`), RELAX NG,
XSL-FO, Schematron, les fichiers de projet MSBuild et NuGet, `.resx`, XAML,
XLIFF, les listes de propriétés, KML, GPX, DITA et d’autres s’ouvrent en XML (la
liste complète est sous [XML](/docs/xml#language-server)). Les déclarations DTD
(`<!ELEMENT>`, `<!ATTLIST>`,
`<!NOTATION>`, comme `<!ENTITY>`) sont colorées dans un DOCTYPE et dans un
fichier DTD. Un `go.mod` reste en texte brut, et `.xhtml` est du HTML. Un fichier
`.mod`, `.sch`,
`.props`, `.targets` ou `.fo` n’est du XML que si son texte commence par `<`,
donc un module Modula-2 ou un schéma KiCad s’ouvre en texte brut.

Les fichiers **JSON Lines** (`.jsonl`, `.ndjson`, `.jsonlines`) contiennent une
valeur JSON par ligne. Chaque ligne est colorée comme du JSON, et une ligne qui
n’est pas exactement une valeur JSON (une virgule finale, deux enregistrements
sur une ligne, un enregistrement coupé sur deux lignes) est soulignée avec ce qui
ne va pas. JSON Lines est dans **Fichier ▸ Nouveau**, et un bloc délimité
`jsonl` en Markdown est coloré aussi. L’aperçu est décrit sous
[Aperçus de fichiers intelligents](/docs/previews#structured-data-and-api-docs).

La barre d’état et la fenêtre Problèmes écrivent le nom de chaque langage comme
on l’écrit d’habitude : XML, JSON, YAML, HTML, CSS, SQL, TOML, C++, C#, GraphQL,
PowerShell, et Texte brut pour un fichier sans langage.

Les modèles HTML utilisent la grammaire HTML : les fichiers Jinja, Nunjucks,
Twig, Liquid, Mustache, ERB et EJS s’ouvrent en **HTML Template**, et les
fichiers `.hbs` / `.handlebars`
en **Handlebars**, avec l’édition des balises HTML, le repli et la Structure
d’Editora. Un modèle nommé d’après le fichier qu’il produit (`nginx.conf.j2`, `config.yml.erb`)
s’ouvre dans le langage de ce fichier. Voir [HTML](/docs/html#opening-html-files).

Beaucoup de ces langages ont leur propre page, avec leur serveur de langage,
l’exécution, les tests et le débogage : [Java](/docs/java), [Kotlin](/docs/kotlin),
[Groovy](/docs/groovy), [Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[Go](/docs/go), [Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[Dart](/docs/dart), [Lua](/docs/lua), [Shell & Bash](/docs/shell),
[PowerShell](/docs/powershell), [HTML](/docs/html), [CSS & JSON](/docs/html-css-json),
[XML & pom.xml](/docs/xml), [Markdown](/docs/markdown) et
[Typst](/docs/typst). YAML, TOML, Dockerfile, SQL, Terraform et Astro ont aussi
un serveur de langage, décrit sous
[Serveurs sans page dédiée](/docs/lsp#servers-without-a-page-of-their-own).

Les fichiers Astro utilisent la grammaire TextMate officielle d’Astro, y compris
les régions mixtes de frontmatter, de HTML et de CSS. La même intégration du
langage fournit les symboles de Structure et peut se connecter à `astro-ls` pour
l’intelligence du code.

Le repli, la syntaxe des commentaires et les règles d’indentation automatique
sont définis par langage à côté de la grammaire. Beaucoup de fichiers cachés
sans extension et de fichiers de configuration nommés (par exemple
`.editorconfig`, `.gitignore` et les autres fichiers `.*ignore`) sont reconnus
par leur nom, donc ils sont colorés aussi (et reçoivent le serveur de langage
correspondant quand il est activé).

### Vos propres langages

Un langage qu’Editora ne fournit pas peut être ajouté avec une grammaire
TextMate, les fichiers `.tmLanguage.json` qu’utilisent VS Code, Sublime Text et
shiki. Placez la grammaire dans le dossier `grammars` du
[dossier de configuration](/docs/configuration#config-directory).
Une grammaire qui liste ses extensions dans son propre `fileTypes` est un langage
tel quel : ses fichiers s’ouvrent avec elle, et elle figure dans le sélecteur de
langage de la barre d’état.

Pour aller plus loin, lancez **Langages : Modifier vos langages**
(`languages.editUserLanguages`). La commande ouvre `languages.json`, écrit avec
un exemple commenté la première fois :

```jsonc
{
  "languages": [
    {
      "id": "zig",
      "name": "Zig",
      "grammar": "grammars/zig.tmLanguage.json",
      "extensions": ["zig", "zon"],
      "fileNames": [],
      "lineComment": "//",
      "blockComment": ["/*", "*/"],
      "indentation": "braces"
    },
    { "id": "groovy", "fileNames": ["Jenkinsfile"] }
  ]
}
```

- `id` est en minuscules. C’est le langage que nomme un
  [serveur de langage à vous](/docs/lsp#language-servers-of-your-own),
  et ce ne peut pas être l’un de ceux d’Editora.
- `extensions` et `fileNames` sont les fichiers qui s’ouvrent dans le langage.
  Les vôtres l’emportent sur ceux d’Editora, donc `"extensions": ["conf"]` sur
  une grammaire nginx fait passer les fichiers `.conf` d’INI à celle-ci.
- `lineComment` et `blockComment` sont ce qu’écrit **Basculer le commentaire**.
- `indentation` vaut `braces` (la valeur par défaut : Enter indente après `{`,
  et les blocs se replient sur leurs accolades), `indent` (Enter garde
  l’indentation de la ligne, et une ligne replie les lignes indentées sous
  elle), ou `none`.
- Une entrée sans `grammar` ne fait qu’ajouter des noms à un langage qui en a
  une, celui d’Editora ou le vôtre : la deuxième entrée ci-dessus ouvre un
  `Jenkinsfile` en Groovy.

Paramètres → LSP liste vos langages, avec **Modifier…** pour ouvrir `languages.json`.
Enregistrer `languages.json`, ou une grammaire du dossier `grammars`, dans
Editora les relit, et les fichiers ouverts prennent leur nouveau langage ; un
fichier dont vous avez choisi le langage dans la barre d’état, ou qu’un shebang
ou une modeline a nommé, le garde.
**Langages : Recharger vos
langages** (`languages.reloadUserLanguages`) fait de même après une modification
faite ailleurs. Une entrée qu’Editora ne peut pas utiliser est nommée dans la
barre d’état avec la raison. Une grammaire peut intégrer les grammaires d’Editora
par portée (`source.js`,
`text.html.basic`), mais elle ne peut pas en remplacer une : une grammaire dont
le `scopeName` est l’un de ceux d’Editora est refusée.

Une [extension](/docs/plugins#languages-and-language-servers) peut aussi apporter
un langage, sous la même forme. Les vôtres l’emportent : un langage à vous avec
l’identifiant de celui d’une extension le remplace, et une extension de fichier
ou un nom de fichier que vous associez vous revient, tandis qu’une entrée à vous
sans `grammar` peut ajouter des noms au langage d’une extension. Paramètres
→ LSP liste les langages d’une extension avec les vôtres, chacun avec le nom de
l’extension.

### Quand le nom du fichier ne dit rien

Un fichier dont le nom ne donne aucun langage (un script sans extension, ou un
fichier `.txt`) le tire de ses propres premières lignes :

- **Un shebang** sur la première ligne : `#!/bin/sh`, `#!/usr/bin/env bash`,
  `#!/usr/bin/env -S bash -e`, `#!/usr/bin/env -u NAME bash`, `#!/bin/busybox sh`,
  et de même pour zsh, dash, ksh, mksh, ash et Bats, ainsi que les interpréteurs
  Python (et PyPy), Node, Deno, Bun, Ruby, PHP, Lua, Groovy et PowerShell,
  et `kotlin`, `scala`, `scala-cli` (`#!/usr/bin/env -S scala-cli shebang`),
  `clojure`, `clj` et le `bb` de Babashka. Un suffixe de version ou de build est
  ignoré (`python3.12`, le `python3.14t` sans GIL et `python3-dbg` sont du Python),
  et `ipython`, `graalpy`, `micropython` et `pythonw` sont aussi du Python.
  Un lanceur Python compte aussi : `#!/usr/bin/env -S uv run --script` (un script
  avec des dépendances en ligne), `pipx run`, et `poetry`, `pdm`, `hatch`, `rye`
  ou `pipenv` lançant `python`. Un shebang `java` compte quand il est suivi d’un
  `--source N` (`#!/usr/bin/env -S java --source 25`).
- **Une modeline**, quand il n’y a pas de shebang connu d’Editora : une modeline
  vim dans les cinq premières ou cinq dernières lignes (`# vim: ft=sh`, `# vim: set filetype=bash :`), ou une
  ligne emacs sur la première ligne, ou la deuxième après un shebang
  (`# -*- mode: sh -*-`, `# -*- sh -*-`).
- **Une déclaration XML**, quand aucun des deux ne nomme de langage : un fichier
  qui commence par `<?xml` (un `AndroidManifest`, par exemple) est du XML. Un
  fichier `.txt` ou `.text` n’est jamais lu comme du XML de cette façon.
- **Un début HTML**, quand aucun de ceux-là ne nomme de langage : un fichier qui
  commence par `<!doctype html` ou une balise `<html>`, en majuscules ou en
  minuscules, après d’éventuelles lignes vides et commentaires `<!-- -->`, est du
  HTML (une page enregistrée, une sortie CGI). Un fichier `.txt`
  ou `.text` reste en texte brut.

Un shebang tapé dans un fichier nouveau ou sans extension change le langage dès
que vous arrêtez de taper. Une extension ou un nom qui donne un langage
l’emporte toujours sur les deux.

Pour définir vous-même le langage, cliquez sur le langage dans la barre d’état,
ou lancez **Tampon : Définir le langage…** (`buffer.setLanguage`). Le choix
s’applique aussitôt à tout ce qui dépend du langage : la coloration, la syntaxe
des commentaires, la barre d’état, l’icône de type de fichier de l’onglet, le
[serveur de langage](/docs/lsp), et le bouton Exécuter ▶ des scripts. Il dure
tant que le fichier reste ouvert.

### Scripts Java

La page [Java](/docs/java) traite du serveur de langage Java, des projets et du
débogage.

Un fichier Java sans nom en `.java`, comme un script shebang
`java --source 25` sans extension ou un fichier passé en Java dans la barre
d’état, est servi par le [serveur de langage Java](/docs/lsp) quand il est
configuré, comme un fichier `.java` : complétion, survol, plan et erreurs de
syntaxe.
Une complétion qui ajoute un import le place sous la ligne `#!`, donc le script
s’exécute toujours. Le serveur voit le script seul, hors de tout projet, donc il
signale les erreurs de syntaxe mais pas les erreurs de type, comme pour tout
fichier `.java` hors d’un projet. Cela fonctionne pour les scripts sur cette
machine, pas pour un script dans un [dossier distant](/docs/remote). Voir
[Exécuter des programmes](/docs/run-debug) pour en exécuter et en déboguer un.

### Scala et Clojure

Les pages [Scala](/docs/scala) et [Clojure](/docs/clojure) traitent de leurs
serveurs de langage, de l’exécution et du débogage.

Les fichiers **Scala** sont les `.scala`, les scripts Scala CLI et Ammonite
(`.sc`), les builds sbt (`.sbt`) et les builds Mill (`.mill`). Les accolades
facultatives de Scala 3 sont comprises : Enter indente après une ligne qui ouvre
un bloc (`class Shelf:`, `def f =`,
`case x =>`, `if … then`, `for … do`, `match`, `else`), et un tel bloc se replie
de sa première ligne jusqu’à la fin de son indentation, jusqu’à son marqueur
`end` quand il en a un. Le code Scala 2 à accolades se replie sur ses
accolades, et un littéral `'symbol`
n’est pas lu comme le début d’une chaîne.

Les fichiers **Clojure** sont les `.clj`, les `.cljs` ClojureScript, les `.cljc`
partagés (et les anciens `.cljx`), les données EDN (`.edn`, y compris `deps.edn`
et `bb.edn`), les scripts Babashka (`.bb`) et le project.clj de Leiningen.

- Basculer les commentaires utilise `;;`.
- Enter et Tab indentent comme on écrit le Clojure : les arguments d’un appel
  s’alignent sous son premier argument, le corps d’une forme de définition ou de
  liaison (`defn`,
  `let`, `when`, `ns`, `with-…` et autres) est décalé de deux espaces, et les
  éléments d’un vecteur ou d’une map s’alignent après le crochet. Tab place une
  ligne exactement à cette indentation, en ramenant une ligne trop décalée.
- Chaque forme qui s’étend sur plusieurs lignes se replie. Les crochets à
  l’intérieur des chaînes, des commentaires, des littéraux de caractère (`\(`)
  et des regex (`#"…"`) sont ignorés.
- Taper `'` ou un accent grave n’insère que ce caractère : ce sont des
  guillemets de citation Clojure, pas des délimiteurs de chaîne.
- La fenêtre d’outils Structure liste l’espace de noms et les formes `def`, `defn`,
  `defmacro`, `defmulti`, `deftest`, `defprotocol` et `defrecord` de premier
  niveau, avec le vecteur de paramètres d’une fonction à côté de son nom.

Les deux langages ont des extraits, des icônes de fichier, [Aller au symbole](/docs/code-navigation)
sans serveur de langage, et des entrées dans le menu **Nouveau ▸** de
l’arborescence Projet : **Scala** et **Clojure** sous Langages, **Scala CLI** et
**Babashka** sous Scripts.

### Scripts shell

La page [Shell & Bash](/docs/shell) traite du serveur Bash, de ShellCheck, de
l’exécution et du débogage des scripts.

Ceux-ci s’ouvrent comme scripts shell (bash, zsh, ksh et sh POSIX partagent une
seule grammaire) :

- **Extensions :** `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command`, `.bats`,
  `.ebuild`, `.eclass`, et les noms se terminant par `.bashrc`, `.zshrc` ou `.profile`.
- **Fichiers de démarrage**, comme `.bashrc`, `.bash_profile`, `.bash_login`,
  `.bash_logout`, `.bash_aliases`, `.profile`, `.zshrc`, `.zshenv`, `.zprofile`,
  `.zlogin`, `.zlogout`, `.kshrc`, `.mkshrc`, `.xinitrc`, `.xprofile`,
  `.xsession`, `.bashrc.local` et `.zshrc.local`, plus le `.envrc` de direnv.
- **Copies système :** `/etc/profile`, `/etc/bashrc`, `/etc/bash.bashrc`,
  `/etc/zshrc` et les fichiers de `/etc/zsh/`.
- **Autres noms :** les wrappers de build `mvnw` et `gradlew`, les recettes de
  paquets `PKGBUILD` et
  `APKBUILD`, et les scripts bash-completion (tout ce qui se trouve dans un
  dossier `bash-completion/completions` ou `bash_completion.d`).
- Tout fichier avec un shebang ou une modeline shell, comme ci-dessus, ou une
  ligne `# shellcheck shell=bash` (ou `sh`, `dash`, `ksh`, `zsh`) dans ses
  20 premières lignes, comme un fichier `.inc` sourcé.

La grammaire shell est celle qu’utilise VS Code, avec les correctifs propres à
Editora. Les commandes, les mots-clés, les variables, les chaînes entre
guillemets, le texte des here-docs et les commentaires sont colorés ; les
arguments et options nus d’une commande sont en texte brut. Les here-docs se
terminent à leur délimiteur sous toutes leurs formes (`<<EOF`, `<<-EOF`, `<<'EOF'`, `<<"EOF"`, `<<\EOF`),
`$(( … ))` est coloré comme de l’arithmétique, le côté droit de `[[ … =~ … ]]`
comme une expression régulière, et la `)` qui termine un motif `case` n’est pas
comptée par la colorisation des paires de crochets. Les fichiers zsh utilisent
la même grammaire, donc une syntaxe propre à zsh
comme `${(k)map}` reste en texte brut.

Les fichiers de démarrage zsh (`.zshrc`, `.zprofile`, `/etc/zsh/zshenv` et
autres) ne sont pas ouverts sur le serveur de langage Bash : rien en eux
n’indique qu’ils sont en zsh, donc il les vérifierait comme du bash et
signalerait du zsh valide comme des erreurs. Les scripts `.zsh` restent sur
le serveur. Voir [Serveurs de langage (LSP)](/docs/lsp) pour le serveur Bash, et
[Exécuter des programmes](/docs/run-debug) pour exécuter des scripts.

### Python

La page [Python](/docs/python) traite de Pyright, de l’interpréteur, de
l’exécution et du débogage.

Les fichiers `.py`, `.pyw` et `.pyi` s’ouvrent en Python, de même que tout
fichier avec un shebang ou une modeline Python (voir ci-dessus). La grammaire
couvre le Python actuel : les f-strings avec guillemets imbriqués et
spécifications de format (`f"{when:%Y-%m-%d}"`), les t-strings
(`t"Hi {name}"`), les instructions `match` et `case` (un `match` utilisé comme
simple nom ou appel reste un nom), les paramètres de type (`def first[T](items: list[T])`,
`class Box[T]:`) et l’instruction d’alias `type`. Un nom après `def` ou `class`
est coloré comme une déclaration, y compris `__init__` et une méthode nommée
comme une fonction intégrée (`def open`), et les décorateurs se lisent comme des
décorateurs, de `@property` à n’importe quelle expression après le `@` (`@buttons[0].clicked.connect`).
Les préfixes et suffixes de nombres (`0x`, `0b`, `3j`) font partie du nombre.

Certains fichiers s’ouvrent en Python sous un autre nom. Ils reçoivent la
grammaire Python, les commentaires `#`, l’indentation et le repli, mais ni
Pyright ni Exécuter :

- **Starlark** (fichiers de build Bazel, Buck et Tilt) : les fichiers `.bzl` et
  `.star`, `BUILD.bazel`, `WORKSPACE.bazel`, `MODULE.bazel`, `Tiltfile`, et
  `BUILD` et `WORKSPACE` écrits en majuscules (un `build` en minuscules est
  laissé au shell).
- **Cython :** les fichiers `.pyx`, `.pxd` et `.pxi`.

Les scripts de build SCons (`SConstruct`, `SConscript`) et un fichier de
démarrage Python (`.pythonrc`, `.pythonstartup`) s’ouvrent en Python lui-même.

Sans [serveur de langage](/docs/lsp), les fichiers Python se replient toujours
selon l’indentation et ont le défilement épinglé (voir [Édition](/docs/editing#python)),
la fenêtre d’outils Structure liste les classes, les fonctions et les méthodes
imbriquées selon l’indentation, et
[Aller au symbole du projet](/docs/code-navigation#go-to-symbol-in-project) les
trouve dans tout le projet. Structure liste aussi les noms qu’un module ou le
corps d’une classe affecte : un nom en majuscules comme constante, les autres
noms de module comme variables, et les noms du corps d’une classe comme champs.
Les noms affectés dans une fonction ou un bloc sont laissés de côté. La ligne
d’un def porte un petit marqueur indiquant le genre de def, avec ou sans
serveur : `async`, `property`, `classmethod`, `staticmethod`,
`abstract`, `setter`, `deleter` ou `overload`, lu à partir du mot-clé `async` et
des décorateurs au-dessus.

Les autres fichiers d’un projet Python s’ouvrent aussi avec un format :

- **Exigences pip :** `requirements.txt` et ses variantes
  (`requirements-dev.txt`, `dev-requirements.txt`, `requirements.in`,
  `constraints.txt`, les fichiers se terminant par `.pip`, et tout fichier `.txt`
  ou `.in` dans un dossier `requirements`). Les noms de packages, les extras, les
  spécificateurs de version, les marqueurs d’environnement, les options `-r`,
  `-c` et `-e` et les URL sont colorés, Basculer le commentaire utilise `#`, et
  seuls les commentaires passent la vérification orthographique.
- **TOML :** `Pipfile`, `poetry.lock`, `uv.lock` et `pdm.lock`.
- **JSON :** `Pipfile.lock` et les notebooks Jupyter (`.ipynb`). Un notebook
  s’ouvre sous forme de texte JSON, et son aperçu montre ses cellules et ses
  sorties ; voir [Notebooks Jupyter](/docs/previews#jupyter-notebooks).

### JavaScript et TypeScript

La page [JavaScript & TypeScript](/docs/javascript-typescript) traite du serveur
TypeScript, de l’exécution, des tests et du débogage.

Les fichiers `.js`, `.mjs` et `.cjs` s’ouvrent en JavaScript, `.jsx` en JSX,
`.ts`, `.mts` et `.cts` en TypeScript, et `.tsx` en TSX. JavaScript, JSX et TSX
partagent une seule grammaire, donc le balisage JSX est coloré aussi dans un
simple fichier `.js`. Les fichiers d’espace de travail VS Code
(`.code-workspace`) et le lockfile texte de Bun (`bun.lock`) s’ouvrent
en JSON.

Sans [serveur de langage](/docs/lsp) :

- **Repli.** Les accolades se replient dans tous les fichiers JavaScript et
  TypeScript. Dans les fichiers JavaScript, JSX et TSX, les parenthèses qui
  s’étendent sur plusieurs lignes se replient aussi (un bloc
  `return (` … `);` ou un appel coupé sur plusieurs lignes), de même que chaque
  élément JSX écrit sur plusieurs lignes, de sa balise ouvrante à la balise
  fermante au même niveau d’indentation.
- **Structure.** La fenêtre Structure liste les fonctions, les classes et les
  méthodes, et les constantes de premier niveau dont la valeur s’étend sur
  plusieurs lignes, comme `const routes = { … }`.
  Une affectation comme `module.exports.formatBytes = …` est listée sous son nom.
- **Aller à la définition** résout un nom selon sa portée. Un
  paramètre, un `const`, `let` ou `var` local (déstructuré aussi) ou une liaison
  `catch` mène à sa déclaration dans la portée englobante, et un nom importé
  mène à sa ligne `import`. Seul un nom qu’aucune portée englobante ne déclare se
  rabat sur les déclarations de premier niveau du fichier et sur
  l’[index des symboles](/docs/code-navigation#go-to-definition-without-a-language-server).
- **Fichier associé** associe une source TypeScript au JavaScript compilé à
  partir d’elle et à son fichier de déclaration : `util.ts`, `util.js` et `util.d.ts` (et les familles
  `.mts` / `.mjs` / `.d.mts` et `.cts` / `.cjs` / `.d.cts`). Un fichier `.tsx`
  s’associe au `.jsx` du même nom. Voir
  [Aller au fichier associé](/docs/code-navigation#go-to-related-file).
- **Édition.** Basculer le commentaire écrit `{/* … */}` dans le balisage JSX,
  et Enter après une balise ouvrante indente d’un niveau (voir
  [Édition](/docs/editing#auto-indent)). Un nouveau fichier indente avec 2 espaces.
- **La vérification orthographique** lit le texte entre les balises JSX ainsi
  que les commentaires et les chaînes.

## Autocomplétion

La complétion apparaît pendant que vous tapez, avec un délai et en dehors du
chemin critique. La complétion des membres Java se déclenche immédiatement après
`.`, tandis que la complétion des identifiants commence après une courte pause.
La complétion des autres mots ne se déclenche pas en dessous d’un préfixe de
deux caractères.

- Les **tampons de code** ont une fenêtre qui fusionne les sources et les
  classe : les résultats du serveur de langage (quand [LSP](/docs/lsp) est activé), puis les extraits.
  Appuyez sur **Enter** ou **Tab** pour accepter. Chaque élément que le serveur
  envoie est listé
  (`os.` en Python liste tous les membres du module). Pendant qu’un serveur lent
  répond encore, la fenêtre affiche après un instant une ligne qui le nomme,
  comme **En attente de
  Pyright…**. Les listes de résultats complètes se filtrent localement et les
  requêtes obsolètes au serveur sont annulées pendant que vous continuez à
  taper. Accepter un extrait démarre une session de points de tabulation ;
  accepter un élément du LSP Java peut ajouter son import sans risque après une
  saisie continue, groupé avec la complétion en une seule action
  d’annulation/rétablissement.
- Les **tampons de prose** (texte brut et Markdown) ont un **texte fantôme** en
  ligne, un suffixe atténué que vous acceptez avec **Tab**.

Déclenchez-la manuellement avec `C-M-i` ou `M-/`. La complétion se déclenche
aussi sur les caractères déclencheurs annoncés par un serveur de langage, donc
`<` en HTML ou `:` en CSS ouvre la fenêtre. Dans la fenêtre, **Up** / **Down** et
`C-n` / `C-p` déplacent la sélection, et
**Esc** ou `C-g` la ferme.

La fenêtre de code est dans le style d’IntelliJ : des icônes par type (classe,
méthode, mot-clé, extrait, etc.), les caractères correspondants mis en
évidence, les éléments obsolètes barrés, et une **fenêtre de documentation** à
côté de la liste. La fenêtre de documentation s’affiche automatiquement et se
bascule avec `C-q` (*Édition : Afficher/masquer la documentation de complétion*).
Elle s’élargit pour contenir une longue signature, et se rétrécit à côté de la
liste quand l’écran est étroit.

Les interrupteurs se trouvent dans **Paramètres → Complétion** : un interrupteur
général plus des interrupteurs par source pour les mots (prose), les extraits et
les mots-clés Mermaid. Les équivalents dans la palette sont
`view.toggleAutocomplete` et les variantes par source.

## Vérification orthographique

Les mots mal orthographiés reçoivent un soulignement ondulé rouge. Faites un
clic droit pour les **suggestions** (choisissez-en une pour remplacer),
**Ajouter au dictionnaire**, ou **Ignorer pour cette session**. **Ignorer pour
cette session** cesse de signaler le mot dans tous les fichiers ouverts jusqu’à
la fermeture d’Editora ; **Ajouter au dictionnaire** le garde pour de bon.

![Un fichier Java dont les commentaires et une chaîne contiennent des mots mal orthographiés soulignés en rouge, tandis que les identifiants et les mots-clés sont laissés tranquilles](/screenshots/docs/spell-check.png "Dans le code, la vérification orthographique lit les commentaires et les chaînes, pas les identifiants.")

Ce qui est vérifié dépend du type de fichier :

- Le **texte brut et le Markdown** sont vérifiés en entier, sauf le code en
  ligne et les adresses des liens ; en Markdown, les blocs de code délimités, le
  front matter, les définitions de liens, les balises HTML et les directives de
  lint sont aussi ignorés, tandis que le texte des liens et le texte alternatif
  des images sont vérifiés.
- Le **HTML** (et les modèles HTML) voit vérifier le texte que lisent les
  visiteurs, plus les commentaires et les valeurs `alt`, `title`, `placeholder`, `aria-label` et
  `aria-description`. Les balises, les autres attributs et le contenu de
  `<script>`, `<style>`, `<pre>`, `<code>`, `<kbd>`, `<samp>` et `<var>` sont
  laissés de côté ; le reste d’une ligne qui contient un `<script>` en ligne est
  quand même vérifié. Les expressions et balises de modèle (`{{ }}`, `{% %}`, `<% %>`) sont aussi laissées
  de côté, y compris dans les valeurs `title` et `alt`, de même que les noms de
  balises mentionnés dans les commentaires. Voir [HTML](/docs/html#spell-checking).
- Le **Typst** voit vérifier le texte du document, plus les commentaires. Les
  formules mathématiques Typst et les lignes qui commencent par une instruction
  `#` sont laissées de côté.
- Le **code source** ne voit vérifier que les commentaires et les littéraux de
  chaîne, donc les identifiants ne sont pas signalés. Dans les scripts shell, les
  arguments et options nus d’une commande
  (`pipefail`, noms de paquets, `-xzf`) ne sont pas vérifiés ; les chaînes entre
  guillemets, le texte des here-docs et les commentaires le sont. En Python, le
  premier mot d’une chaîne préfixée
  (`f"…"`, `rb'…'`) est vérifié comme le reste, sans son préfixe, et dans un
  fichier d’exigences pip seuls les commentaires sont vérifiés. En JavaScript,
  JSX et TSX, le texte entre les balises JSX est vérifié aussi.
- Les **formats de données et de configuration** sont désactivés par défaut :
  JSON, JSON Lines, YAML, TOML, XML,
  CSV, INI, properties, `.env`, configuration Git et SSH, fichiers de
  configuration système, journaux et diffs.

**Paramètres → Orthographe → Types de fichiers** a une case à cocher par type de
fichier, et **Orthographe : Basculer pour ce type de fichier**
(`spell.toggleForLanguage`) bascule le type du fichier actif.
`view.toggleSpellCheck` active ou désactive la vérification partout.

### Commandes d’orthographe

Tout ce qui est dans le menu contextuel est aussi une commande, donc vous pouvez
parcourir un fichier au clavier.

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Faute suivante | `spell.nextMisspelling` | (palette) |
| Faute précédente | `spell.previousMisspelling` | (palette) |
| Corriger le mot sous le curseur | `spell.correctWord` | `M-S-4` (`M-$`) |
| Ajouter le mot sous le curseur au dictionnaire | `spell.addWord` | (palette) |
| Ignorer le mot sous le curseur | `spell.ignoreWord` | (palette) |
| Définir le dictionnaire du fichier | `spell.setLanguage` | (palette) |
| Recharger le dictionnaire personnel | `spell.reloadDictionary` | (palette) |

**Corriger le mot sous le curseur** ouvre une liste de suggestions à filtrer et
dans laquelle choisir. Les autres jeux de raccourcis associent les touches de
navigation : dans **CUA**, `F7` et `Shift+F7` vont à la faute suivante et à la
précédente ; dans **Sublime Text**, `F6` bascule la vérification orthographique
et `Ctrl+F6` / `Ctrl+Shift+F6` vont à la faute suivante et à la précédente.

### Dictionnaires

La vérification orthographique utilise le moteur **Hunspell** en Java pur
d’Apache Lucene, sans dépendance native. L’anglais (États-Unis et Royaume-Uni),
l’espagnol (Espagne et Mexique) et le français sont fournis avec l’application.
Le dictionnaire par défaut se définit dans **Paramètres → Orthographe**. La barre
d’état affiche le dictionnaire avec lequel le fichier actif est vérifié ;
cliquez dessus, ou lancez **Orthographe : Définir la langue…**, pour donner un
autre dictionnaire au fichier. Le sélecteur liste les langues par leur nom,
marque la langue actuelle, et a une entrée qui rend au fichier le dictionnaire
par défaut.

Les mots que vous ajoutez sont enregistrés dans `dictionary.txt` dans votre
dossier de configuration. **Paramètres →
Orthographe** a un éditeur pour cette liste (`spell.manageDictionary`) et un
interrupteur qui désactive le dictionnaire personnel. Après avoir modifié
`dictionary.txt` en dehors des Paramètres, lancez **Orthographe : Recharger le
dictionnaire personnel**.

Un **dictionnaire de termes techniques** embarqué (`config`, `async`, `middleware`,
`kubernetes`, etc., plus des mots Python courants comme `kwargs`,
`asyncio`, `argparse` et `noqa`) évite que des mots proches du code soient
signalés, quelle que soit la langue ; activez-le ou désactivez-le dans les
Paramètres ou avec `view.toggleTechnicalDictionary`.
Ses plus de 2 000 termes couvrent Git (`worktree`, `unstaged`, `rebasing`), le
vocabulaire des éditeurs et des interfaces (`submenu`, `breakpoint`, `monospace`),
les outils shell (`ripgrep`, `fzf`),
Unix et C (`inode`, `glibc`, `malloc`), la cryptographie, les polices et le
graphisme (`harfbuzz`, `grayscale`), la chaîne d’outils Java (`jlink`, `jpackage`),
les serveurs de langage, le web, le devops et les noms de l’IA, les formes en
-ed et -ing des mots qu’il liste
(`deserialized`, `symlinking`), et les orthographes britanniques (`tokenised`).
Il laisse de côté les mots courts qu’une faute de frappe pourrait produire,
comme « nat » pour « not » ou « elt » pour « let ».

Le possessif d’un mot est accepté quand le mot lui-même l’est : « someone
else's » et « another's » passent parce que le dictionnaire connaît « else » et
« another ». Un mot de votre dictionnaire personnel ou du dictionnaire technique
accepte aussi son pluriel (`configs`, `regexes`), donc ne listez que la forme de
base.
