---
title: Typst
description: "Un aperçu en direct à 3 modes pour les fichiers .typ, un serveur de langage tinymist, une édition à la Markdown et l’export en PDF, PNG ou SVG."
source: 0ba0bf5f600c
---

Les fichiers `.typ` autonomes ([Typst](https://typst.app)) ont la même vue à 3 modes
(Éditeur / Scindé / Aperçu) que Markdown, rendue hors du fil principal par la CLI externe
**`typst`** sous forme de pile **multipage**, une image par page.

Le dernier rendu réussi reste à l’écran pendant que vous modifiez, sans scintillement, et une
erreur de compilation laisse les pages visibles sous un petit
bandeau. Le zoom redimensionne les pages.

![Un fichier Typst en mode Scindé : la source à gauche et la page rendue à droite avec un titre centré, un titre de section numéroté, du texte et une formule composée](/screenshots/features/typst.png "Un document Typst en mode Scindé.")

## Édition

Les fichiers Typst ont l’ergonomie de Markdown :

- Enter prolonge une liste `-` / `+` / `N.`.
- Sélectionner du texte fait apparaître une **barre de format** (gras `*`, emphase `_`, brut `` ` ``,
  lien, puce, titre), avec les actions correspondantes dans le menu contextuel et la palette
  (`typst.bold`, `typst.emph`, `typst.raw`, `typst.link`, `typst.bulletList`,
  `typst.headingPromote` / `Demote`).
- Insérez un tableau, une image ou une table des matières (`typst.insertTable`,
  `typst.insertImage`, `typst.outline`).
- Les extraits fournis couvrent les figures, les tableaux, et plus encore.

Les actions d’édition sont regroupées dans un seul sous-menu **Typst** du menu contextuel
de l’éditeur. Exécuter et Déboguer restent au premier niveau du menu.

## Serveur de langage

L’intelligence du code vient du serveur de langage **tinymist**. Editora peut
l’installer pour vous : cliquez sur **Installer** dans le bandeau qui apparaît quand vous ouvrez un
fichier `.typ` sans lui, utilisez **Installer…** à côté de lui dans **Paramètres → LSP**, ou lancez
**Installer : Serveur de langage…** (`install.languageServer`) ; voir
[Installation en un clic](/docs/lsp#one-click-install). Pour l’installer vous-même, utilisez
`brew install tinymist` ou un binaire des
[versions publiées de tinymist](https://github.com/Myriad-Dreamin/tinymist/releases) dans
votre `PATH`.

## Structure et pliage

Un fichier `.typ` **se replie et se structure par section**. Les titres (`=`, `==`, …) pilotent
les deux, si bien que la fenêtre Structure se lit comme la table des matières du document et
qu’une section se replie d’un bloc. Le pliage aux crochets `#align` / `#table` fonctionne
toujours à côté, et un long listing intégré se replie à sa clôture ` ``` `,
qui est en général ce que vous voulez le plus écarter.

Les liaisons `#let` et `#show` rejoignent la structure dans l’ordre du document, chacune imbriquée
sous la section où elle est écrite (celle qui précède le premier titre reste à la
racine), si bien qu’un fichier de modèle fait surtout de liaisons a quand même une structure.

Trois formes sont laissées de côté :

- **`#set`**, qui configure le document au lieu de définir quoi que ce soit. Une
  suite de `#set page` / `#set text` occuperait le haut de la plupart des fichiers.
- **Un `#let` indenté**, dans le corps d’une fonction, qui nomme quelque chose qui n’a
  pas de sens en dehors.
- **La déstructuration et les formes `#show:`**, qui ne nomment rien vers quoi sauter.

L’analyseur doit distinguer un marqueur de section de tous les autres `=` d’un fichier Typst
(une affectation dans `#let x = 1`, une égalité en mode math, une ligne de caractères
`=`) et de tout ce qui est écrit dans un bloc brut, un commentaire de ligne ou l’un
des commentaires de bloc imbriquables de Typst. Le pliage et la structure partagent un même
analyseur, si bien que les deux ne peuvent pas diverger sur l’endroit où commence une section.

## Export

Exportez le document avec `typst.export` : **PDF** (un fichier unique natif), **PNG**
ou **SVG** (aussi `typst.exportPng` / `typst.exportSvg`). L’impression pagine les
pages.

PNG et SVG écrivent un fichier par page. Un document d’**une page** est écrit sous
le nom que vous avez choisi (`report.png`) ; un document plus long devient des fichiers de pages numérotés
(`report-1.png`, `report-2.png`, …). Quand certains de ces fichiers de pages existent déjà,
l’export les liste et demande avant de les remplacer ; annuler ne remplace
rien.

Le PDF est mis en page par Typst lui-même : la taille de page, l’orientation et les marges
viennent donc du document (`#set page(…)`) et non des
[paramètres d’export et d’impression](/docs/print-pdf#settings) d’Editora.

## Activation

C’est **activé par défaut**, avec une détection automatique : rien ne se passe tant que la
CLI `typst` n’est pas trouvée. Installez-la avec votre gestionnaire de paquets
(`brew install typst`, `cargo install typst-cli`) ou le bouton **Installer…** intégré
(`install.typstCli`). L’interrupteur et le chemin de l’outil se trouvent sous **Paramètres →
Typst**, avec une ligne **Détecté** sous le chemin, par exemple *typst : trouvé
(/usr/local/bin/typst)* ou *typst : introuvable* à côté du bouton Installer….
