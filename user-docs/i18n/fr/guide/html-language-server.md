---
title: Serveur de langage HTML
description: "Installer le serveur de langage HTML, la complétion, le survol et les vérifications qu’il ajoute, le sélecteur de couleur, ses réglages, et ce qu’il ne fait pas."
source: f42e420f7a7a
---

Fait partie de [HTML](/docs/html).

Le serveur HTML est **vscode-html-language-server**, du paquet npm
**vscode-langservers-extracted** : les serveurs HTML, CSS et JSON
extraits de VS Code. Une seule installation fournit les trois
(`vscode-css-language-server` et `vscode-json-language-server` aussi). C’est un
programme Node.js : il lui faut donc **Node.js**.

Si les serveurs de langage sont désactivés, le premier fichier HTML (ou CSS) qu’une fenêtre ouvre demande
**Activer l’intelligence de code HTML ?**, avec **Activer** et **Plus tard**.
L’interrupteur est **Activer LSP (serveurs de langage)** dans Paramètres → LSP. Voir
[Serveurs de langage](/docs/lsp).

Le serveur lit les fichiers `.html`, `.htm` et `.xhtml`, les fichiers Handlebars et les
HTML Templates (voir [Gabarits HTML](#html-templates)). Il tourne une fois par racine d’espace de travail : le projet, sinon le dossier
le plus proche qui contient un `package.json` ou un `.git` (un dossier dans votre dossier personnel ou au-dessus
ne compte pas). Une page isolée d’un site statique qui n’a ni l’un ni l’autre a pour racine la
[racine de son site](/docs/html-live-preview#what-is-served), le dossier même que sert l’aperçu en direct. Les
cas qui partagent une racine avec l’aperçu sont décrits sous
[Ce qui est servi](/docs/html-live-preview#what-is-served). Les fichiers HTML gardent leur serveur jusqu’à 50 000
lignes.

## L’installer

**Installer** sur le bandeau d’un fichier HTML, **Installer…** sur la carte HTML de
Paramètres → LSP, **Installer…** de Doctor, ou **Installer : Serveur de langage…**
(`install.languageServer`) lance npm pour placer **vscode-langservers-extracted
4.10.0** dans le dossier propre d’Editora, `plugins/lsp/web` sous le
[dossier de configuration](/docs/configuration), et non `npm install -g`. 4.10.0 est la
version avec laquelle Editora est testé, pas la dernière de npm. Seuls Node.js et npm sont
nécessaires. Le bandeau dit ce que fait Installer avant que vous cliquiez :

> Le serveur de langage HTML n’est pas installé. Installer ajoute
> vscode-langservers-extracted 4.10.0 avec npm (il faut Node.js) dans le dossier
> d’Editora ; le même paquet apporte les serveurs HTML, CSS et JSON.

Quand un Node.js est choisi sur la carte **Node.js** de **Paramètres → Outils
de build** et a npm à côté de lui, Installer utilise ce npm : cela fonctionne donc avec
rien dans votre `PATH` ; sinon il utilise le npm de votre `PATH`. Quand aucun des deux
n’est trouvé, le bandeau le dit avant que vous cliquiez : npm est *introuvable ni dans le PATH
ni à côté du Node.js choisi dans les Paramètres*, avec le conseil d’installer Node.js
ou d’en choisir un dans les Paramètres.

L’installation lie aussi les bibliothèques TypeScript que cherche le serveur HTML, si bien que
le JavaScript d’une page a le DOM et la bibliothèque standard. Une copie installée
avec npm seul (`npm install -g vscode-langservers-extracted`) ne peut pas les
charger : rien ne se complète après `document.` et il n’y a pas d’aide aux paramètres.
Quand le serveur HTML utilisé est une telle copie, la première page HTML qu’une fenêtre ouvre
le signale sur un bandeau, une fois :

> Cette copie du serveur de langage HTML (d’une installation npm antérieure) ne peut pas
> charger les bibliothèques de TypeScript, donc le JavaScript de \<script\> n’a pas de complétion du DOM ni
> de la bibliothèque standard. Mettre à jour installe la copie d’Editora, qui
> les a.

Son bouton **Mettre à jour** installe la copie d’Editora et y fait passer les serveurs en cours.
Le bandeau n’apparaît pas quand la commande HTML est la vôtre.
La ligne HTML de [Doctor](/docs/doctor) avertit aussi d’une telle copie
et propose **Mettre à jour**.

Avec les commandes HTML, CSS et JSON laissées vides dans Paramètres → LSP, Editora
lance d’abord sa propre copie, puis une copie de votre `PATH`. Une commande que vous définissez
l’emporte toujours ; une commande qui n’est que le texte par défaut
(`vscode-html-language-server --stdio`) compte comme vide. Le serveur tourne sur le
Node.js choisi sur la carte **Node.js** de **Paramètres → Outils de build**, sinon
`node` de votre `PATH`. Le `.nvmrc` ou le `.node-version` d’un projet ne
le change pas, si bien qu’un ancien Node.js épinglé pour le projet ne peut pas casser le serveur.

## Ce qu’apporte le serveur

- La **complétion** des éléments, des attributs et de leurs valeurs, avec la documentation
  MDN de chaque élément à côté de la liste, en texte mis en forme avec un lien **MDN
  Reference** qui fonctionne. Le CSS d’un `<style>` ou d’un `style=""` se complète comme une
  feuille de style, et le JavaScript d’un `<script>` ou d’un attribut `on…=""` a le DOM
  et la bibliothèque standard : complétion après `document.`, aide aux paramètres et
  survols. Avec la fermeture automatique activée, la liste ne propose pas la balise fermante qu’Editora a
  déjà insérée. **Enter** et **Tab** acceptent l’élément sélectionné pendant que la
  documentation s’affiche ; ses liens s’ouvrent d’un clic. Le panneau de documentation
  est aussi haut que son texte, jusqu’à une limite, si bien qu’une longue description n’est pas
  coupée.
- **Complétions en deux temps.** Accepter une propriété CSS ouvre la liste de ses
  valeurs, et accepter un dossier dans un `href` ou un `src` ouvre la liste de ses
  fichiers. La seconde liste reste ouverte, comme si vous aviez demandé la complétion
  à cet endroit.
- La documentation au **survol** des éléments, des attributs et des propriétés CSS, qui s’ouvre
  au début de son texte.
- Les **problèmes** des scripts et styles intégrés (chacun peut être désactivé, voir ci-dessous),
  auxquels s’ajoute la [vérification du balisage](/docs/html#markup-checks) d’Editora.
- **Pastilles de couleur.** Une couleur dans un `<style>`, un attribut `style=""` ou un fichier
  CSS affiche devant elle un petit carré de sa couleur. Les carrés se déplacent avec le
  texte quand vous tapez avant eux ; un carré dont vous remplacez la couleur disparaît
  jusqu’à ce que le serveur réponde de nouveau. Un carré ouvre le
  [sélecteur de couleur](#colour-picker).
- La **Structure** de chaque élément, comme [plus haut](/docs/html#folding-and-structure).
- **Formater le document** et **Formater la sélection**, comme [plus haut](/docs/html#formatting).

## Sélecteur de couleur

Cliquez sur la pastille d’une couleur, ou lancez **LSP : Choisir une couleur…** (dans le menu **Code**)
avec le curseur sur la couleur ou juste après, pour la modifier :

- Choisissez la couleur avec les curseurs **Teinte**, **Saturation**, **Luminosité** et
  **Opacité**, ou tapez-la dans le champ hexadécimal (`#f00`, `#ff000080` …).
- **Écrire sous la forme** liste les façons dont le serveur de langage écrit cette couleur. Le serveur
  CSS propose `rgb()`, hex, `hsl()`, `hwb()`, `lab()`, `lch()`, `oklab()` et
  `oklch()` ; la forme dans laquelle la couleur est écrite actuellement est sélectionnée.
- **Enter** écrit la forme sélectionnée à la place de la couleur, en une seule étape d’annulation ;
  **Escape**, ou un clic à l’extérieur, ferme sans rien écrire. **Tab** passe
  du champ hexadécimal aux curseurs puis à la liste, et **Up** et **Down** dans
  le champ hexadécimal parcourent la liste.

Rien n’est écrit si le fichier a changé pendant que le sélecteur était ouvert. Un serveur
qui ne propose aucune forme pour une couleur vous laisse quand même réécrire une couleur hexadécimale dans sa
propre forme (`#f00` reste à trois chiffres quand la nouvelle couleur s’y prête).

## Paramètres → LSP → HTML

La carte HTML de Paramètres → LSP contient l’interrupteur du serveur, sa commande et sa ligne
**Détecté**, et deux groupes de réglages propres au serveur :

| Réglage | Par défaut | Ce qu’il fait |
| --- | --- | --- |
| **Mise en forme (serveur HTML)** | | |
| Couper les lignes à la colonne | 120 | Formater le document coupe les lignes plus longues que cela ; 0 ne coupe jamais. Le `max_line_length` de l’EditorConfig d’un fichier l’emporte |
| Attributs lors de la mise en forme | Couper seulement si la ligne est trop longue | La disposition des attributs d’un élément : aussi *Un par ligne après le premier*, *Un par ligne, alignés sur le premier*, *Un par ligne, chacun sur une nouvelle ligne*, *Couper si trop longue, alignés sur le premier*, *Laisser tels qu'écrits* et *Laisser tels qu'écrits, alignés sur le premier* |
| Laisser le contenu tel quel dans | `pre`, `code`, `textarea` | Les éléments dont Formater le document laisse le contenu exactement tel qu’écrit, séparés par des virgules. Le code d’un `<script>` est toujours mis en forme comme du JavaScript, jamais comme du HTML |
| **Code intégré (serveur HTML)** | | |
| Vérifier les scripts intégrés | Activé | Signaler les problèmes dans les éléments `<script>` d’un fichier HTML |
| Vérifier les styles intégrés | Activé | Signaler les problèmes dans les éléments `<style>` d’un fichier HTML |

Les guillemets que reçoit un attribut après son `=`, tapé ou choisi dans la complétion,
se règlent dans Paramètres → Éditeur → Édition, avec **Guillemets après un = tapé ou
complété** à côté de **Fermeture automatique des balises HTML/XML** (voir [Guillemets d’attribut](/docs/html#editing-tags)).
Une recherche de *attribute quotes* dans les Paramètres le trouve.

Un projet peut les définir pour tous ceux qui l’ouvrent, avec un objet `html` dans son
`.editora/settings.json` (voir
[Configuration](/docs/configuration#inside-a-project)). Il utilise les noms des
réglages `html.*` de VS Code, sans le préfixe `html.` :

```json
{
  "html": {
    "format": { "wrapAttributes": "force-aligned", "wrapLineLength": 100 },
    "validate": { "scripts": false }
  }
}
```

Les clés pointées de VS Code fonctionnent aussi, dans l’objet (`"format.wrapAttributes"`)
ou au premier niveau du fichier avec le préfixe, comme dans un `settings.json`
de VS Code :

```json
{
  "html.format.wrapAttributes": "force-aligned",
  "html.validate.scripts": false
}
```

Les clés sont un objet `format` (`wrapLineLength`, `wrapAttributes`,
`contentUnformatted`, `unformatted`, `indentInnerHtml`, `preserveNewLines`,
`maxPreserveNewLines`, `indentHandlebars`, `extraLiners`, `templating`,
`unformattedContentDelimiter`, `endWithNewline`, `wrapAttributesIndentSize`,
`indentScripts`), `validate` (`scripts`, `styles`), `suggest` (`html5`),
`hover` (`documentation`, `references`) et `completion`
(`attributeDefaultValue`). `format.endWithNewline` n’est pas envoyé au serveur :
c’est le choix propre d’Editora pour le saut de ligne final quand l’EditorConfig du fichier ne dit
rien (voir [Mise en forme](/docs/html#formatting)). Une clé que le projet omet garde votre
propre réglage.

Les réglages `html` du projet s’appliquent dès que sa fenêtre ouvre une page, la
première comprise, si bien que Formater le document les utilise dès le départ.

Une clé qu’Editora n’utilise pas, ou une valeur du mauvais type, est ignorée, et la
barre d’état la nomme une fois, dès que la fenêtre ouvre une page, ici pour une
clé mal orthographiée : *Non utilisés dans
.editora/settings.json (html) : format.wrapAtributes*. Cela comprend
`customData` et `dataPaths`, qui ne sont pas pris en charge, et `autoClosingTags`,
qui suit toujours l’interrupteur **Fermeture automatique des balises HTML/XML** d’Editora.

Rien dans l’objet n’exécute de programme : il s’applique donc aussi dans les dossiers non approuvés.
Il ne s’applique
qu’aux fichiers propres du projet : une page d’un autre dossier ouverte dans la même
fenêtre garde vos réglages. Le `max_line_length` et le
`insert_final_newline` de l’EditorConfig d’un fichier l’emportent toujours.

## Gabarits HTML

Un HTML Template (Jinja, Django, Twig, Nunjucks, Liquid, Mustache, ERB, EJS,
EEx et HEEx ; voir [HTML](/docs/html)) est envoyé au serveur comme du HTML, avec ses
balises de gabarit masquées et chaque caractère laissé à sa place :

- Une balise qui insère une valeur dans la page (`{{ user.name }}`, `{{{ html }}}`,
  `<%= @title %>`, `<%- raw %>`) devient un mot fait de tirets bas. Dans
  `<script>` et `<style>`, le code qui l’entoure s’analyse toujours, si bien que
  `var count = {{ items|length }};` n’est pas signalé comme une erreur, et que
  `class="{{ cls }}"` reste une valeur d’attribut.
- Une instruction ou un commentaire (`{% for %}`, `{# note #}`, `<% if %>`,
  `<%# note %>`, `{{#each}}`, `{{! note }}`) devient des espaces.

Ainsi le HTML qui entoure le code de gabarit fonctionne comme dans une page :
- la complétion des éléments et des attributs, même dans un `{% for %}` ou un
  `<% if %>` ;
- le survol ;
- les paires d’éléments que **Renommer la balise** modifie ensemble ;
- la structure dans Structure ;
- les liens et les couleurs ;
- les vérifications par le serveur du `<script>` et du `<style>` de la page.

Le langage de gabarit lui-même n’est pas compris. Il n’y a pas de complétion des
variables ou des filtres du gabarit, et un élément ouvert dans une branche `{% if %}`
et fermé dans une autre se lit comme deux éléments distincts.

**Les gabarits ne sont jamais mis en forme par le serveur.** Il ne voit que le texte masqué :
la mise en forme remplacerait donc le code de gabarit par des blancs. **Formater le document**
et la mise en forme à l’enregistrement laissent un gabarit tel quel.

## Ce qu’il ne fait pas

- **Pas de validation du balisage.** Le serveur ne signale ni éléments ni
  attributs inconnus, ni imbrication incorrecte, ni ancres cassées ; ses seuls problèmes viennent
  du `<style>` et du `<script>` intégrés. La
  [vérification du balisage](/docs/html#markup-checks) d’Editora couvre les éléments non fermés, les balises fermantes isolées et
  les fichiers locaux manquants.
- **Pas d’Emmet côté serveur.** Editora développe lui-même les abréviations Emmet ; voir
  [Emmet](/docs/html#emmet).
- **Pas de mise en forme des HTML Templates.** Voir [Gabarits HTML](#html-templates).
