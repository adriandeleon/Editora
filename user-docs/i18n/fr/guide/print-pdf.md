---
title: Impression et export PDF
description: "Imprimez ou exportez n’importe quel fichier, une sélection, un aperçu rendu, un tableau CSV, une image ou la Carte du projet, avec un aperçu avant impression et des paramètres de page."
source: 9285a07a9035
---

Editora imprime et exporte en PDF sous deux formes : le **texte** d’un fichier, tel que vous
le voyez dans l’éditeur, et l’**aperçu rendu** d’un fichier qui en a un
(Markdown, un diagramme, une arborescence de données, un tableau CSV). Les pages imprimées et les PDF exportés
sont toujours clairs, quel que soit le thème de l’éditeur.

![L’aperçu avant impression d’un fichier Java : la première page avec les numéros de ligne et les lignes renvoyées, la navigation indiquant Page 1 sur 5, et les boutons Imprimer et Fermer](/screenshots/features/export-pdf-print.png "L’aperçu avant impression, clair quel que soit le thème de l’éditeur.")

## Commandes

| Action | Commande | Touche Emacs | Autres jeux de raccourcis |
| --- | --- | --- | --- |
| Imprimer le texte du fichier actuel | `editor.print` | (palette) | CUA : Ctrl+P |
| Exporter le texte du fichier actuel en PDF | `editor.exportPdf` | (palette) | — |
| Imprimer les lignes sélectionnées | `editor.printSelection` | (palette) | — |
| Exporter les lignes sélectionnées en PDF | `editor.exportSelectionPdf` | (palette) | — |
| Imprimer l’aperçu rendu | `preview.print` | (palette) | — |
| Exporter l’aperçu rendu en PDF | `preview.exportPdf` | (palette) | — |
| Annuler un export PDF en cours | `file.cancelPdfExport` | (palette) | — |
| Ouvrir le dernier fichier exporté | `file.openLastExport` | (palette) | — |

La colonne **Touche Emacs** donne le jeu de raccourcis Emacs par défaut ; **Autres jeux de raccourcis** donne
les combinaisons que lient les jeux CUA, Sublime Text, VS Code et IntelliJ IDEA (— quand
aucun ne le fait). Sous macOS, ils utilisent le plus souvent ⌘ pour Ctrl ; la
[référence des raccourcis](/keybindings) liste tous les jeux.

**Imprimer…** pour le fichier actuel se trouve dans le menu **Fichier**, et **Exporter en PDF…**
sous **Fichier ▸ Exporter** avec les formats d’export de l’aperçu (le mode interface simple garde
les deux directement dans son menu Fichier). Les deux sont aussi dans le menu contextuel d’un onglet et dans le
menu contextuel de l’éditeur. Le menu contextuel de l’éditeur a aussi **Imprimer la sélection…**
et **Exporter la sélection en PDF…**.

Dans la palette, les commandes d’aperçu sont *Fichier : Imprimer l’aperçu…* et
*Fichier : Exporter l’aperçu en PDF…*. Elles sont indisponibles quand le fichier
actif n’a pas d’aperçu exportable, quand un fichier JSON, YAML, TOML ou XML
ne s’analyse pas, et pour les fichiers `.http`. Le menu contextuel d’un aperçu propose
aussi l’export.

## Ce qui est imprimé

- Le **texte source** s’imprime en chasse fixe avec les numéros de ligne et la coloration syntaxique
  (tous deux facultatifs). Une ligne longue est renvoyée à un espace quand il y en a un ; le PDF marque
  une ligne renvoyée avec `↪`.
- **Une sélection** imprime les lignes sélectionnées, numérotées comme dans le fichier.
- **Markdown** s’imprime comme un document mis en forme. Voir
  [l’export Markdown](/docs/markdown#export-and-print) pour ce qu’il contient.
- **CSV et TSV** s’impriment comme un tableau qui se coupe entre les lignes et répète son
  en-tête sur chaque page. Voir [CSV & TSV](/docs/csv#print-and-export).
- **Les onglets d’image** impriment et exportent l’image. Une image large fait passer la page du PDF
  en paysage, et une image très large est répartie sur plusieurs pages.
- **Les aperçus en arborescence, en chronologie et en résumé** (JSON, YAML, TOML, XML, les pom et les
  fichiers de configuration décodés) coupent les pages entre les lignes. Un fichier OpenAPI produit sa
  vue de documentation quand c’est ce que montre l’aperçu. Une arborescence s’arrête à 4 000
  lignes et la barre d’état le signale.
- **Les PDF Mermaid, Graphviz, PlantUML et Typst** sont produits par ces outils,
  qui choisissent eux-mêmes la taille de page.
- **La Carte du projet** imprime et exporte la carte entière. Voir
  [Imprimer et exporter la carte](/docs/project-map-review#printing-and-exporting-the-map).

Un onglet sans texte, comme la visionneuse PDF ou la visionneuse hexadécimale, n’a rien à
imprimer, et un document vide signale « Rien à imprimer ».

## Aperçu avant impression

Imprimer ouvre d’abord l’**Aperçu avant impression**, et ce que montre l’aperçu est ce qui
s’imprime. La feuille est dessinée à la taille du papier avec ses marges, et la fenêtre
indique l’imprimante, le papier et l’orientation utilisés.

- **Mise en page…** change le papier, l’orientation et les marges ; l’aperçu est
  recomposé pour la nouvelle page. Si la mise en page change dans la boîte de dialogue
  d’impression du système, rien n’est imprimé tant que vous n’avez pas vu le nouvel aperçu et choisi
  de nouveau **Imprimer…**.
- **Zoom** : Page entière, Largeur de page, ou 50–400 %, avec `Ctrl` + molette de la souris et
  `Ctrl +` / `Ctrl −` / `Ctrl 0`.
- **Pagination** : `Page Up` / `Page Down`, `Left` / `Right`, et `Home` / `End`, ou
  tapez un numéro de page dans le champ de page.
- Une plage de pages choisie dans la boîte de dialogue d’impression du système est respectée.
- Pendant la tâche, la fenêtre affiche « Impression de la page n sur N… » avec un bouton
  **Annuler**.

L’aperçu ne bloque que la fenêtre à laquelle il appartient, et il garde sa taille et son zoom
pour le reste de la session. Les liens d’un document imprimé affichent leur adresse,
puisqu’on ne peut pas cliquer sur du papier.

Sans imprimante installée, Imprimer propose **Exporter en PDF…** à la place.

## Exporter en PDF

La boîte de dialogue d’enregistrement s’ouvre à côté du document (ou, pour un fichier sans dossier, dans le
dernier dossier d’export). Elle ajoute l’extension `.pdf` si vous l’omettez et demande
avant de remplacer un fichier existant. Il en va de même pour les boîtes de dialogue d’export HTML, Word,
OpenDocument, tableur et CSV.

La barre d’état affiche la page en cours d’écriture. Un second export lancé pendant qu’un autre
est en cours est mis en file d’attente, et la barre d’état indique combien le précèdent. *Fichier :
Annuler l’exportation PDF* arrête l’export en cours et tous ceux en attente derrière lui. *Fichier :
Ouvrir le dernier fichier exporté* ouvre le dernier fichier exporté par la fenêtre : un PDF ou une
page HTML dans un onglet, un fichier Word, OpenDocument ou tableur dans l’application
avec laquelle votre système l’ouvre.

Un PDF exporté contient :

- **Des liens cliquables** : adresses web et e-mail, et liens `#heading` à l’intérieur du
  document.
- **Des signets** construits à partir des titres du document, pour le panneau de plan du lecteur.
- **Des métadonnées** : un titre, un créateur et une date.

Un PDF ouvert dans un onglet se recharge quand un export remplace son fichier.

## Paramètres

**Paramètres → Éditeur → Exportation et impression** contient les options de page. L’impression prend
son papier, son orientation et ses marges dans Mise en page, donc plusieurs d’entre elles ne s’appliquent qu’au
PDF.

| Paramètre | S’applique à |
| --- | --- |
| **Inclure les numéros de ligne** | Texte source, imprimé et exporté |
| **Coloration syntaxique** | Texte source, imprimé et exporté |
| **Pied de page** (nom du document et « Page n sur N ») | Texte source, Markdown et tableaux CSV, imprimés et exportés |
| **Taille de page PDF** (Letter ou A4) | Les PDF qu’Editora met en page lui-même : texte source, Markdown, tableaux CSV, images et aperçus en arborescence |
| **Orientation du PDF** (Portrait ou Paysage) | PDF de texte source, de Markdown et de tableaux CSV |
| **Marges du PDF** (Normales, Étroites 0,5 po, Larges 1 po) | PDF de texte source, de Markdown et de tableaux CSV |
| **Taille de police du code en PDF** (7–12 pt) | PDF de texte source |

- La **Taille de page PDF** d’une nouvelle installation suit le papier de la région :
  Letter là où c’est le format courant, A4 ailleurs.
- Les PDF d’images et d’arborescences orientent chaque page selon l’image et gardent leur propre
  marge, donc l’orientation et les marges ne s’y appliquent pas, et ils n’ont pas de
  pied de page.
- Les PDF Mermaid, Graphviz, PlantUML et Typst sont dimensionnés par leurs outils et ignorent
  ces paramètres.

Les trois cases à cocher sont aussi des commandes de la palette (`view.togglePdfLineNumbers`,
`view.togglePdfSyntaxHighlighting`, `view.togglePageFooter`), et
`editor.setPdfPageSize` choisit la taille de page.
