---
title: HTML
description: "Fermeture et renommage automatiques des balises, commentaires et indentation dans style et script, liens à suivre, vérification du balisage, gabarits et mise en forme."
source: 645205c73e42
---

Les fichiers en `.html`, `.htm` et `.xhtml` s’ouvrent en HTML. L’essentiel de ce que
décrit cette page fonctionne d’emblée : la coloration, l’édition des balises, les commentaires,
le pliage, Structure, la vérification orthographique, les extraits, le suivi des liens, la vérification
du balisage et Formater le document ne demandent aucune installation. Le
[serveur de langage HTML](/docs/html-language-server) ajoute la complétion, le survol,
les problèmes du CSS et du JavaScript intégrés, et son propre formateur.
L’[aperçu en direct](/docs/html-live-preview) ouvre la page dans votre navigateur et la recharge à mesure
que vous modifiez.

## Ouvrir des fichiers HTML

Outre ces trois extensions, un fichier dont le nom ne dit rien (sans extension)
s’ouvre en HTML quand il commence par `<!doctype html` ou une balise `<html>`, quelle que soit
la casse, après une éventuelle marque d’ordre des octets, des lignes vides et des commentaires `<!-- -->`.
Un fichier `.txt` reste du texte brut.

Les **gabarits** s’ouvrent aussi en HTML :

- Les fichiers Jinja, Nunjucks, Twig, Liquid, Mustache, ERB, EJS et EEx et
  HEEx d’Elixir (`.html.erb`, `.erb`, `.ejs`, `.njk`, `.jinja`, `.jinja2`, `.j2`,
  `.twig`, `.liquid`, `.mustache`, `.html.eex`, `.leex`, `.heex`) sont **HTML
  Template** dans la barre d’état. EEx et HEEx colorent l’Elixir qu’ils contiennent comme
  de l’Elixir : `<%= %>`, et en HEEx `{@assigns}` et les attributs comme
  `:if={…}`, avec les balises `<.component>`.
- Les fichiers Handlebars (`.hbs`, `.handlebars`) sont **Handlebars**.

Les deux ont les couleurs HTML, la fermeture et le renommage automatiques des balises, le pliage, Structure,
la vérification orthographique, les extraits HTML et les commentaires `<!-- -->` (une ligne de code de
gabarit reçoit le commentaire propre au moteur ; voir
[Commentaires et indentation](#comments-and-indentation)). Le serveur de langage HTML
lit un HTML Template avec ses balises de gabarit masquées, si bien que le
HTML qui les entoure a la complétion, le survol, les paires de balises et la structure, et que la
syntaxe du gabarit n’est jamais signalée comme une erreur. Les gabarits ne sont pas mis en forme
(voir [Gabarits HTML sur le serveur](/docs/html-language-server#html-templates)).
Les fichiers Handlebars ont la complétion, le survol et la mise en forme du serveur tels
quels. Un gabarit nommé d’après le fichier qu’il produit,
comme `nginx.conf.j2`, `config.yml.erb` ou `theme.css.liquid`, s’ouvre plutôt dans le langage de ce
fichier, si bien qu’un gabarit Ansible ou Chef n’est pas qualifié de HTML.
`page.html.erb` reste un HTML Template. Pour choisir un langage vous-même, cliquez sur le
langage dans la barre d’état (voir [Langages](/docs/languages#when-the-file-name-says-nothing)).

## Modifier les balises

- **Fermeture automatique.** Taper le `>` qui termine une balise ouvrante insère sa balise fermante
  après le curseur : `<section>` donne `<section>|</section>`. Les éléments vides
  comme `<br>`, `<img>` et `<input>` n’en reçoivent pas.
- **Taper quand même la balise fermante.** Si vous tapez `</section>` par habitude, le `/`
  rejoint la balise fermante déjà présente et le reste passe par-dessus, si bien que vous
  n’en obtenez pas une seconde. Seule la balise fermante de l’élément que vous fermez est
  rejointe : taper `</b>` dans `<p>Hello <b>world|</p>` écrit `</b>` avant le
  `</p>`. Les noms de balises correspondent quelle que soit la casse. Aucune liste de complétion ne s’ouvre pendant que vous
  tapez par-dessus.
- **Renommage automatique.** Modifier le nom d’une balise ouvrante renomme sa balise fermante, et
  inversement. Là où le serveur de langage sait quelles balises vont ensemble (le
  serveur HTML, lemminx pour XML, le serveur TypeScript pour les balises JSX et TSX,
  fragments compris, et le serveur Astro), Editora l’interroge dès que le curseur
  s’arrête dans un nom de balise, et suit sa réponse. Taper une espace ou tout autre caractère
  qui ne peut pas faire partie d’un nom met fin à l’appariement, si bien que `<div class` ne
  renomme pas la balise fermante. Une seule annulation reprend une frappe et sa partenaire renommée
  ensemble.
- **Guillemets d’attribut.** Dans une balise ouvrante, taper `=` juste après un nom d’attribut
  insère les guillemets choisis dans **Guillemets après un = tapé ou complété**
  (Paramètres → Éditeur → Édition, à côté de **Fermeture automatique des balises HTML/XML**), avec le
  curseur entre eux : `<a class=` donne `<a class="|">` avec *Guillemets doubles* (la
  valeur par défaut), ou `<a class='|'>` avec *Guillemets simples* ; *Sans guillemets* laisse le `=`
  tel quel. Le même choix s’applique à un attribut choisi dans la complétion du serveur
  de langage, et il peut être modifié avec les serveurs de langage désactivés.
  - Les liaisons Angular comptent comme des noms d’attribut : `=` après `(click)`, `[value]`,
    `[(ngModel)]` ou `*ngIf` apporte aussi ses guillemets, comme dans
    `<button (click)="|">`.
  - Si vous tapez ensuite vous-même le même guillemet, il est pris comme guillemet
    ouvrant, si bien que taper `class="x"` donne toujours `class="x"`.
  - Taper l’autre guillemet remplace la paire, si bien que taper `class='x'` donne
    `class='x'` même avec les guillemets doubles choisis.
  - Une espace ou un `>` tapé alors que la paire est encore vide retire la paire,
    si bien que taper `a=>` donne `a=>`.
  - Aucun guillemet n’est ajouté dans les balises de gabarit (`{% %}`, `{{ }}`, `<% %>`), ni
    dans le code d’un `<script>`, même long.

  Cela fait partie de la fermeture automatique, dans les pages HTML et les gabarits, pas en XML.

La fermeture et le renommage automatiques sont activés par défaut. Désactivez-les avec **Fermeture automatique
des balises HTML/XML** et **Renommage automatique de la balise HTML/XML appariée** dans Paramètres → Éditeur →
Édition, ou avec *Affichage : Basculer la fermeture automatique des balises* (`view.toggleAutoCloseTags`)
et *Affichage : Basculer le renommage automatique des balises* (`view.toggleAutoRenameTag`).

## Commentaires et indentation

**Édition : Basculer le commentaire** (`edit.toggleComment` ; `M-;` dans le keymap Emacs,
Ctrl+/ dans les autres, ⌘/ sous macOS) utilise la syntaxe de l’endroit où se trouve la sélection :

- `<!-- -->` dans le balisage,
- `/* */` dans un `<style>`,
- `//` dans un `<script>`.

Sur une ligne qui contient aussi les balises, comme `<script>init()</script>`, seul
le code est commenté, avec `/* */`. Une sélection qui va du balisage jusque dans
un script ou un style est refusée, et la barre d’état indique *La sélection va du HTML à un script, un style ou un bloc PHP : commentez chaque partie séparément*. Le
contenu de `<script type="text/x-template">` compte comme du balisage.

**Dans un gabarit**, une ligne qui contient du code de gabarit (`{% %}`, `{{ }}`, `{# #}`,
`<% %>`) est commentée dans la syntaxe propre au moteur, parce qu’un commentaire HTML n’arrête
pas un moteur de gabarits : `<!-- {% include "x" %} -->` inclut toujours, et
`<!-- <% deleteAll() %> -->` s’exécute toujours.

| Moteur | Fichiers | Commentaire |
| --- | --- | --- |
| Jinja, Twig, Nunjucks | `.jinja`, `.jinja2`, `.j2`, `.twig`, `.njk` | `{# … #}` |
| Liquid | `.liquid` | `{% comment %} … {% endcomment %}` |
| ERB, EJS | `.erb`, `.ejs` | chaque balise devient une balise de commentaire : `<%= x %>` donne `<%#= x %>` |
| Handlebars | `.hbs`, `.handlebars` | `{{!-- … --}}` |
| Mustache | `.mustache` | `<!-- … -->`, chaque balise devenant une balise de commentaire : `{{x}}` donne `{{!x}}` |

Mustache n’a pas de commentaire de bloc : son `{{! }}` se termine au premier `}}`, si bien qu’une
ligne commentée se terminerait trop tôt. Chaque balise de la ligne devient plutôt une balise de commentaire
(`{{{x}}}` donne `{{!{x}}`, et un commentaire `{{! c}}` donne `{{!! c}}`),
et la ligne est entourée de `<!-- -->`. Décommenter défait les deux.

En ERB et EJS, une balise qui est déjà un commentaire (`<%# note %>`) reçoit un second
`#` quand vous commentez le bloc où elle se trouve, et décommenter retire un `#` de
chaque balise, si bien que commenter puis décommenter un bloc vous rend vos propres
commentaires `<%# … %>`.

Une page `.html` est jugée d’après ce qu’elle utilise :

- `<% %>` est de l’ERB.
- `{%` ou `{#` est du Liquid dans une page avec un front matter ou sous `_includes/` ou
  `_layouts/` (Jekyll). Sinon c’est du Django ou du Jinja, et chaque ligne reçoit son
  propre `{# #}`, puisque le commentaire de Django tient sur une seule ligne.
- Les blocs Handlebars (`{{#each}}`, `{{/if}}`) prennent `{{!-- --}}`.
- Les actions de gabarit Go (`{{ if }}`, `{{ range }}` de Hugo) prennent `{{/* */}}`.
- Une page qui n’a que des `{{ value }}` Angular ou Vue garde `<!-- -->`.

Les lignes sans code de gabarit gardent `<!-- -->`, et un commentaire qui s’imbriquerait est
refusé.

**Dans un fichier PHP**, la partie HTML est commentée avec `<!-- -->`, et le code d’une
ligne qui ouvre un bloc PHP est commenté à l’intérieur : `<?php echo 1; ?>` donne
`<?php /* echo 1; */ ?>`. Une sélection qui commence sur une ligne `<?php` seule
commente les lignes de code qui suivent. Sur une ligne qui n’a que `<?php`, ou un echo `<?=`,
la barre d’état indique *Cette ligne ouvre un bloc PHP : commentez le code qui suit l’ouverture, ou sélectionnez les lignes en dessous*.

**Enter** après une balise ouvrante indente la ligne suivante. Dans un `<script>` ou
un `<style>`, Enter suit plutôt les règles des accolades : il indente après `{`, et un
`}` tapé s’aligne sur son ouverture. Enter entre `<style>` et `</style>` (ou
`<script>` et `</script>`) ouvre une ligne indentée et place la balise fermante sur sa
propre ligne en dessous.

**Tab** dans les espaces de début d’une ligne la réindente :

- Dans un `<script>` ou un `<style>` en ligne, Tab suit les accolades du code
  qui s’y trouve. La première ligne de code se place un niveau à l’intérieur de la balise ouvrante, et
  `</script>` s’aligne sur `<script>`.
- Sur une ligne dans `<pre>` ou `<textarea>` (ou `<listing>`, `<xmp>`,
  `<plaintext>`), Tab garde les espaces de la ligne et place le curseur à la
  fin de son indentation. Sur une ligne vide, ou avec le curseur au milieu de la ligne, il insère
  un niveau d’indentation.

Ces lignes ne sont jamais envoyées au serveur de langage pour être réindentées, si bien que le code et
le texte préformaté ne sont pas poussés à l’indentation du balisage.

Enter et Tab trouvent le `<script>` ou le `<style>` où ils se trouvent comme le fait
un navigateur, en remontant jusqu’à 100 000 caractères : un long script en ligne garde les
règles des accolades jusqu’en bas, et une chaîne d’un script qui contient `'<style>'`
ou `'<pre>'` ne le termine pas, puisque seul `</script>` le fait.

## Pliage et Structure

Les éléments qui s’étendent sur plusieurs lignes se plient. Sans le serveur de langage, Editora
les plie lui-même : les noms de balises correspondent quelle que soit la casse (`<DIV>`…`</div>`), les
éléments vides n’ouvrent rien, et le contenu de `<script>` et `<style>` est ignoré,
si bien qu’un script contenant `a < b` ne casse pas les plis qui suivent. Quand le serveur
tourne, ses plages de pliage sont utilisées (voir
[Pliage et sélection](/docs/lsp-editing#folding-and-selection)).

**Structure** donne le plan de la page :

- **Avec le serveur**, Structure, **Structure : Aller à…** et le fil d’Ariane listent
  chaque élément, éléments frères répétés compris (chaque lien d’un `<nav>`, un second
  `<script>`), et les fonctions de chaque script en ligne.
- **Sans lui**, Editora nomme les éléments comme le fait le serveur
  (`header#hero.card`, la balise puis `#id` puis `.class`) et liste les éléments qui
  s’étendent sur plusieurs lignes, plus les titres sur une ligne (`<h1>` à `<h6>`) et les éléments
  qui ont un `id`. Les balises fermantes omises, les éléments vides et le contenu des scripts sont pris en charge.
  La **Limite d’éléments de Structure** du serveur XML (voir
  [Paramètres XML](/docs/xml#xml-settings), 5 000 par défaut) plafonne le nombre d’éléments
  listés.

![widget.html avec la fenêtre d’outils Structure ouverte et sans serveur de langage : html, head, body, main.widget, h1, p#count.count et div.buttons, chacun avec sa ligne](/screenshots/docs/html-structure.png "Structure sans le serveur de langage : les éléments nommés par la balise, puis #id, puis .class.")

## Vérification orthographique

Dans une page HTML, le texte que lisent les visiteurs est vérifié, ainsi que les commentaires. Les balises et
les noms d’attribut ne le sont pas, pas plus que la plupart des valeurs d’attribut. Les valeurs que
lisent les visiteurs sont vérifiées : `alt`, `title`, `placeholder`, `aria-label` et
`aria-description`. Le contenu de `<script>`, `<style>`, `<pre>`, `<code>`,
`<kbd>`, `<samp>` et `<var>` est ignoré, tandis que le reste d’une ligne qui contient
un `<script>` en ligne est quand même vérifié. Une balise mentionnée dans un commentaire ne
désactive pas la vérification, et son nom n’est pas vérifié comme un mot. Les expressions
et balises de gabarit (`{{ … }}`, `{% … %}`, `<% … %>`) sont ignorées où qu’elles
soient, dans les valeurs de `title` et `alt` aussi ; les commentaires de gabarit (`{# #}`,
`<%# %>`) sont vérifiés comme de la prose. Voir
[Vérification orthographique](/docs/languages#spell-checking).

## Extraits et nouveaux fichiers

Les extraits couvrent les éléments par leur nom, avec les formes `div.` et `div#`, `!` et
`html5` pour une page entière, et des extraits CSS et JavaScript dans `<style>` et
`<script>` ; voir [Extraits HTML](/docs/snippets-templates#html-snippets).

**Nouveau fichier depuis un modèle** (`template.new`) propose **HTML Page** (une page HTML5
minimale) et **HTML Page + CSS** (la page et une feuille de style qu’elle lie), toutes deux
avec `<!DOCTYPE html>`, `UTF-8` et la balise meta viewport. **Fichier : Nouveau fichier de
type…** (`file.newFileOfType`) → **HTML** démarre le même genre de page.

## Emmet

Tab après une abréviation [Emmet](https://emmet.io) la développe, dans les fichiers HTML
et les gabarits HTML :

| Vous tapez | Vous obtenez |
| --- | --- |
| `ul>li.item$*3` | une liste de trois éléments, de classes `item1` à `item3` |
| `nav>a{Home}+a{About}` | un nav avec deux liens |
| `.card>h2+p` | un `div` de classe `card` contenant un titre et un paragraphe |
| `table>tr*2>td*3` | un tableau de deux lignes et trois colonnes |
| `form>label+input[type=email name=email]` | un formulaire avec un champ étiqueté |

La syntaxe est celle d’Emmet : un nom d’élément (sans nom, on obtient `div`, ou ce que le parent
implique : `li` dans une liste, `td` dans une ligne), `#id`, `.class`, `[attr=value]` et
`{text}` ; `>` entre dedans, `+` ajoute un frère, `^` remonte, `*N` répète et
`(…)` regroupe. `$` numérote un élément répété (`$$` le complète par des zéros, `$@3` commence à 3,
`$@-` compte à rebours). Les attributs et éléments vides sont des arrêts de tabulation : Tab les
parcourt, comme dans un extrait. Le texte entre accolades peut contenir des espaces.

Tab ne développe que ce qui est clairement une abréviation : une abréviation qui utilise un opérateur, ou
qui nomme un seul élément HTML. Un simple mot comme `hello`, `file.txt` ou
`self-contained` reste tel que tapé, de même que tout ce qui se trouve dans un `<script>`, un
`<style>`, dans une balise ou dans une balise de gabarit (`{{ … }}`, `{% … %}`). Quand le
déclencheur d’un extrait termine une abréviation (`ul>li`), toute l’abréviation se
développe ; un déclencheur tapé seul (`a`) reste l’extrait. **Emmet : Développer l’abréviation** (`emmet.expandAbbreviation`)
développe n’importe quelle abréviation, y compris un élément personnalisé comme `my-card`. **Développer
les abréviations Emmet avec Tab en HTML** dans Paramètres → Extraits désactive le développement
par Tab.

## Suivre les liens

**Aller à la définition** (`lsp.gotoDefinition` : `M-.` dans le keymap Emacs, F12 dans
les keymaps VS Code, CUA et Sublime, Ctrl+B dans celui d’IntelliJ) ou **Ctrl/Cmd-clic**
sur un attribut `href`, `src`, `poster`, `action` ou semblable ouvre le fichier qu’il
désigne. Cela fonctionne avec ou sans le serveur de langage HTML, et avec LSP désactivé.

Editora résout d’abord le lien lui-même, comme le fait un navigateur, et n’interroge le
serveur de langage que quand ce lien ne désigne rien sur le disque :

- Le `<base href>` de la page est suivi, une `?query` est retirée, `%20`, `%23` et
  les autres séquences d’échappement sont décodées. Ainsi un `style.css?v=3` anti-cache, une page qui
  utilise `<base href>` et un fichier nommé `C#notes.html` (lié comme
  `C%23notes.html`) ouvrent leur fichier, même avec le serveur HTML en marche.
- Un lien relatif à la racine (`/css/site.css`) part de la racine que le
  [serveur de langage HTML](/docs/html-language-server) a pour la page, qu’un
  serveur tourne ou non : le projet, pour une page qui en fait partie. Pour une page hors du
  projet, c’est le dossier le plus proche, en remontant depuis celui de la page, qui contient un
  `package.json` ou un `.git` (un dossier dans votre dossier personnel ou au-dessus ne
  compte pas), sinon le site propre de la page, le dossier qui contient son `index.html` de plus haut niveau,
  tel que l’[aperçu en direct](/docs/html-live-preview#what-is-served) le trouve. La
  [vérification du balisage](#markup-checks) utilise la même racine.
- Un lien avec un `#fragment` ouvre le fichier sur l’élément dont l’`id` (ou le
  `<a name>`) correspond. Un lien qui n’est que `#top` se déplace dans la page. Un fragment
  qui ne désigne aucun élément indique *Aucun élément n’a l’id « top »*.
- Un lien vers un dossier ouvre son `index.html`. Un dossier qui n’en a pas indique
  *pages/ est un dossier sans index.html*.
- Une adresse web demande **Ouvrir https://… dans le navigateur ?** avec **Ouvrir**, à chaque
  fois, puis s’ouvre dans votre navigateur.
- Un lien vers un fichier qui n’existe pas indique *Fichier introuvable : missing.html*.
  `mailto:`, `javascript:` et les valeurs de gabarit (`{{ url }}`) indiquent *Rien à
  ouvrir pour …*.

## Vérification du balisage

Editora vérifie lui-même le balisage d’une page HTML et signale trois choses comme
avertissements :

- un élément qui n’est jamais fermé : *L’élément \<div\> n’est pas fermé* ;
- une balise fermante qui ne ferme rien : *La balise de fin \</span\> ne ferme aucun élément ouvert* ;
- un lien vers un fichier local qui n’existe pas : *Fichier introuvable : missing.html*.

Les éléments dont la balise fermante est facultative (`<li>`, `<p>`, `<td>`, `<option>` et les
autres que HTML autorise), les éléments vides, les commentaires et le contenu de `<script>` et
`<style>` ne comptent jamais. Comme dans un navigateur, `/>` ne ferme qu’un élément vide ou un
élément dans `<svg>` ou `<math>` : `<div/>` et `<x-icon/>` ouvrent leur élément,
et un `<a href=/about/>` minifié est une balise ouvrante ordinaire.

Les **gabarits Angular** sont compilés par Angular, qui ferme tout élément avec
`/>`, si bien que `<app-header />` y est fermé. Une page compte comme gabarit Angular
quand c’est un fichier `*.component.html`, quand un `angular.json` se trouve dans un dossier
au-dessus d’elle (jusqu’à la racine du projet), ou quand elle utilise la syntaxe Angular (`@if (…) {`,
`@for`, `@switch`, `@defer`, `*ngIf=`, `[value]="…"`, `(click)="…"`) en dehors
du code qu’elle se contente d’afficher. Une page HTML ordinaire signale toujours `<my-el />` comme non fermé.

La vérification des fichiers manquants ne regarde que les liens dont la dernière partie a une extension : les
routes comme `/about` et `docs/` ne sont donc pas signalées, et elle ignore les adresses web, les
`action` de formulaire et `<base>`. Elle ne s’exécute que pour les pages de cette machine. Un lien n’est pas
signalé quand le fichier est là pour l’outil de build du site :

- un lien relatif à la racine (ou tout lien sous un `<base href>` relatif à la racine) désigne
  un fichier du dossier `public/` ou `static/` du projet (Vite, Create React
  App, Angular, SvelteKit, Hugo) ; sans projet, ces dossiers à côté de la
  page comptent ;
- un lien relatif à la page désigne un fichier au même chemin sous `public/` ou
  `static/`, dans un projet dont la racine contient le fichier d’un outil de build : `package.json`,
  `angular.json`, `vite.config.*`, `svelte.config.*`, `hugo.toml` (`.yaml`,
  `.json`) ou `config.toml`. Sur un simple site statique, sans aucun d’eux, un
  lien relatif à la page dont le fichier n’existe que sous `public/` est signalé comme
  manquant, puisque rien ne le servira depuis là ;
- `assets/` ne fait pas partie de ces dossiers (Angular sert `src/assets` à
  `/assets/`, et Hugo construit son `assets/` au lieu de le publier) : un lien
  vers `img/logo.png` dont le fichier n’est qu’à `assets/img/logo.png` est signalé comme
  manquant ;
- dans un gabarit Angular, un lien relatif à la page désigne un fichier du dossier source
  de l’application (le dossier le plus proche au-dessus qui contient un `index.html`, en général `src/`) ou
  du `public/` ou `static/` du projet, si bien que l’`assets/logo.svg` d’un composant
  est trouvé dans `src/assets/` ;
- le lien contient un espace réservé de build comme `%PUBLIC_URL%` ;
- un `.css` manquant a une source `.scss`, `.sass` ou `.less` du même nom
  dans le même dossier (Jekyll construit `assets/css/style.css` à partir de l’une d’elles).

Un lien relatif à la racine part de la même racine que
[Aller à la définition](#following-links), pour une page hors du projet aussi.

Les marques suivent le disque : créer, supprimer ou renommer un fichier lié les met à jour
sans modifier la page.

**Pages de gabarit.** Une page `.html` qui utilise une syntaxe de gabarit (Django, Jinja,
Jekyll, Hugo, Handlebars, ERB : `{% %}`, `{# #}`, `<% %>`, `{{#each}}`,
`{{ if }}`…) n’est pas vérifiée pour les éléments non fermés et les balises fermantes isolées, puisque
ses balises sont réparties entre plusieurs fichiers ; ses liens le sont toujours. Il en va de même pour une page
d’un dossier de gabarits (`templates/`, `_includes/`, `_layouts/`, `layouts/`,
`partials/`, `_partials/` ou `includes/`) situé entre la racine du projet et la
page. Une page qui n’a que des `{{ value }}` Angular ou Vue est vérifiée normalement.
La syntaxe de gabarit ne compte que dans le balisage propre de la page, pas dans le code qu’elle affiche ou
contient comme données : une page qui affiche `{% if %}` dans un `<pre>` ou un `<code>` (ou un
`<textarea>`, un commentaire, un `<style>` ou un `<script>`), ou qui garde un gabarit Underscore
dans un `<script type="text/template">`, est quand même vérifiée pour les éléments
non fermés, et se met quand même en forme.

Avec le serveur de langage HTML, ces avertissements rejoignent les propres
diagnostics du serveur dans la fenêtre Problèmes et le compteur de problèmes, avec `editora` comme
source. Sans lui, ils s’affichent comme des soulignements ondulés dans la page, avec le message
au survol, mais pas dans la fenêtre Problèmes.

La vérification s’applique aux fichiers `.html` et `.htm`, pas aux `.xhtml` ni aux gabarits. Elle
est activée par défaut ; désactivez-la avec **Vérification du balisage HTML** dans Paramètres →
Éditeur → Édition.

## Fichier associé

**Aller : Fichier associé** (`nav.relatedFile`) depuis une page propose d’abord les feuilles de style et
les scripts qu’elle charge (`<link href>`, `<script src>`), ceux qui existent.
Depuis un fichier `.css`, `.js` ou `.mjs`, il propose les pages du projet qui le chargent.
Ce sens-là lit les pages indexées du projet : il lui faut donc
l’[index des symboles](/docs/code-navigation#go-to-symbol-in-project). Voir
[Aller au fichier associé](/docs/code-navigation#go-to-related-file).

## Mise en forme

**Formater le document** (`lsp.formatDocument` : `C-c l f` dans le keymap Emacs,
Shift+Alt+F dans les keymaps VS Code, CUA et Sublime, Ctrl+Alt+L dans celui d’IntelliJ)
met en forme un fichier HTML avec ou sans le serveur de langage.

**Avec le serveur**, son formateur est utilisé, avec les réglages de la
[carte HTML](/docs/html-language-server#settings--lsp--html) :

- Le contenu de `<pre>`, `<code>` et `<textarea>` est laissé exactement tel qu’écrit,
  si bien que les exemples de code et la valeur par défaut d’un textarea gardent leurs espaces. Le code
  d’un `<script>` n’est jamais remis en forme comme du HTML ; il est mis en forme comme du JavaScript.
- Editora garde lui-même le saut de ligne final, plutôt que le serveur : le fichier
  se termine par un saut de ligne quand le `insert_final_newline` de son EditorConfig le demande, sinon quand
  l’objet `html` du projet définit `format.endWithNewline`, sinon s’il en avait un
  avant. Ainsi aucune ligne vide n’apparaît avant chaque `</style>`, et mettre en forme une
  page déjà mise en forme indique *Déjà formaté* et ne laisse aucune étape d’annulation,
  avec `insert_final_newline = true` aussi.
- Le code d’un `<script>` reçoit l’espacement JavaScript de VS Code
  (`function f() { return 1 }`), et un `<style>` la mise en forme CSS de VS Code.
- Les longues lignes sont coupées au `max_line_length` de l’EditorConfig du fichier (jamais, pour
  `off`), sinon à **Couper les lignes à la colonne** (120 par défaut).
- L’indentation est celle du fichier : `indent_style` et
  `indent_size` d’EditorConfig, sinon ce que le fichier utilise déjà.

**Formater la sélection** ne met en forme que les lignes sélectionnées. Quand le serveur dépasse
le délai, s’arrête ou refuse, la barre d’état indique *Échec de la mise en forme : …* avec la raison
plutôt que *Déjà formaté*.

**Sans le serveur** (LSP désactivé, ou aucun serveur HTML en marche), le formateur propre
d’Editora place un élément de bloc par ligne et indente selon l’imbrication, avec
l’unité d’indentation du fichier.

- Seuls les éléments de bloc ont leur propre ligne. Tout le reste reste dans la
  ligne de texte où il se trouve : `<select>`, `<textarea>`, `<svg>`, `<video>`, les éléments
  personnalisés et un commentaire au milieu d’un mot (`foo<!-- x -->bar`), si bien que la mise en forme
  n’ajoute aucune espace à la page rendue.
- Le contenu de `<pre>` et `<textarea>` est gardé exactement. Le code d’un
  `<style>`, ou d’un `<script>` JavaScript ou JSON, garde ses propres indentations
  relatives et se déplace avec sa balise ouvrante, un niveau à l’intérieur, et une balise fermante sur
  sa propre ligne s’aligne sur la balise ouvrante. Quand une chaîne du code s’étend sur
  plusieurs lignes, seule la balise fermante se déplace.
- Tout autre script, comme un `<script type="text/x-template">` contenant un
  gabarit Vue ou Underscore, est gardé exactement tel qu’écrit.
- Dans une page qui utilise le flux de contrôle d’Angular, les lignes d’un bloc `@if`, `@for`,
  `@switch`, `@case` ou `@defer` (et après un `} @else {`) sont indentées
  d’un niveau, et l’accolade `}` qui le termine s’aligne sur son `@`.
- Vos sauts de ligne autour du texte sont gardés, ainsi qu’une ligne vide au plus d’affilée.

Il indique *Mis en forme avec le formateur HTML intégré*. Quand une balise, un commentaire,
un script ou un `<pre>` reste ouvert, il indique *Non mis en forme : une balise, un commentaire, un script
ou un \<pre\> n’est pas fermé* et ne change rien.

**Les pages de gabarit ne sont pas mises en forme**, avec ou sans le serveur : une page `.html`
qui utilise une syntaxe de gabarit (Django, Jinja, Hugo, Handlebars, ERB : `{% %}`,
`<% %>`, `{{#each}}`, `{{ if }}`…) dans son propre balisage, comme pour la
[vérification du balisage](#markup-checks), est laissée telle quelle avec *Non mis en forme : cette page
utilise une syntaxe de gabarit*, puisqu’un formateur casserait ses balises. Dans un fichier HTML
Template (Jinja, Twig, ERB…), qu’aucun serveur ne lit, Formater le document indique
*Aucun formateur disponible pour ce fichier*, avec LSP activé ou désactivé. Les fichiers Handlebars
(`.hbs`) sont toujours mis en forme avec le serveur.

## Plus sur HTML

- [Serveur de langage HTML](/docs/html-language-server) : installer le serveur de langage HTML, la complétion, le survol et les vérifications qu’il ajoute, le sélecteur de couleur, ses réglages, et ce qu’il ne fait pas.
- [Aperçu en direct HTML](/docs/html-live-preview) : ouvrir une page HTML dans votre navigateur depuis le serveur local d’Editora et la faire recharger pendant la saisie, pour les fichiers locaux, chiffrés et distants.
