---
title: CSV & TSV
description: "Colonnes arc-en-ciel, l’indication du champ et un aperçu en grille CSV modifiable avec tri, filtre et export, plus l’alignement/réduction et l’échange avec les tableaux Markdown."
source: 4d6de2faaad9
---

Les fichiers `.csv` et `.tsv` s’ouvrent avec des outils façon tableur, en plus d’une
vraie coloration syntaxique CSV/TSV.

![people.csv dans l’aperçu en grille CSV : une ligne d’en-tête, six lignes de noms, de services et de salaires, un champ de filtre et le nombre de lignes et de colonnes](/screenshots/features/csv.png "L’aperçu en grille CSV d’un petit fichier.")

## Dans l’éditeur

- **Colonnes arc-en-ciel** : chaque colonne a sa propre couleur (le cycle recommence toutes les huit),
  pour que les lignes s’alignent d’un coup d’œil. Activé par défaut ; à changer dans **Paramètres → Éditeur →
  CSV** ou avec *Affichage : Basculer les colonnes CSV arc-en-ciel*.
- **Indication du champ** : la barre d’état affiche *Champ N sur M* pour la colonne du curseur.
- **Aligner / réduire** : *CSV : Aligner les colonnes* (`csv.align`) complète les champs avec des espaces
  pour que les séparateurs s’alignent dans un éditeur à chasse fixe ; *CSV : Réduire les colonnes*
  (`csv.shrink`) retire ce remplissage. Les deux sont réversibles et préservent les champs
  entre guillemets.

## La grille CSV

La **grille CSV** affiche le fichier actif comme une feuille de calcul. Ce n’est pas une fenêtre
d’outils : c’est l’aperçu du fichier, intégré à l’éditeur avec la même vue à 3 modes
(Éditeur / Scindé / Aperçu) que Markdown. Changez de mode avec la commande flottante
en haut à droite de l’éditeur, ou avec `view.togglePreview` et
`view.toggleSplitPreview`.

- Des largeurs de colonnes ajustées au contenu, une **zone de filtre**, le **tri par colonne** et
  la mise en évidence des lignes incohérentes.
- Des cellules et en-têtes **modifiables**, réécrits directement dans le fichier.
- Clic droit pour **Exporter en PDF / Imprimer / Excel (`.xlsx`) / ODF (`.ods`)**.

Les actions de la grille sont aussi des commandes, qui agissent sur la cellule active :

| Action | Commande |
| --- | --- |
| Trier selon la colonne active, de la plus petite ou de la plus grande valeur | `csv.sortAscending` / `csv.sortDescending` |
| Revenir à l’ordre des lignes du fichier | `csv.clearSort` |
| Renommer la colonne active (comme un double-clic sur son en-tête) | `csv.renameColumn` |
| Lire ou non la première ligne comme titres de colonnes | `csv.toggleHeaderRow` |
| Placer le curseur de l’éditeur sur le texte de la cellule active | `csv.revealFocusedCell` |

Elle est activée par défaut pour les fichiers CSV/TSV (**Paramètres → Éditeur → CSV**, ou *Affichage :
Basculer l’aperçu en grille CSV*).

## Impression et export

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Imprimer le tableau | `csv.print` | (palette) |
| Exporter le tableau en PDF | `csv.exportPdf` | (palette) |
| Exporter vers Excel (`.xlsx`) | `csv.exportExcel` | (palette) |
| Exporter vers un classeur ODF (`.ods`) | `csv.exportOds` | (palette) |

Les quatre mêmes actions sont dans le menu contextuel de la grille, et *Fichier : Imprimer
l’aperçu…* / *Fichier : Exporter l’aperçu en PDF…* impriment ou exportent le
tableau d’un fichier CSV.

Tant que la grille est affichée, les quatre **produisent ce que montre la grille** : seulement les
lignes que le filtre laisse visibles, dans l’ordre de tri affiché, avec le paramètre
*La première ligne est un en-tête* de la grille. Quand un filtre est actif, la barre d’état indique
le nombre de lignes, pour qu’un export partiel ne soit pas pris pour le fichier entier. Depuis
le mode source, la grille masquée, elles produisent le **fichier entier** avec la ligne 1 comme
en-tête.

Un tableau imprimé ou exporté plus haut qu’une page se coupe entre les lignes et
répète son en-tête sur chaque page ; une cellule plus haute qu’une page continue sur la
suivante, et un tableau très large est condensé pour tenir. Les pages sont toujours claires.
La taille de page, l’orientation, les marges et le pied de page se règlent dans **Paramètres → Éditeur →
Exportation et impression** ; voir [Impression et export PDF](/docs/print-pdf).

## Échange avec les tableaux Markdown

- *CSV : Copier comme tableau Markdown* (`csv.copyAsMarkdownTable`) copie tout le fichier
  sous forme de tableau GFM.
- Depuis un tableau Markdown, convertissez vers et depuis CSV (`markdown.tableFromCsv` /
  `markdown.tableToCsv`) ou exportez-le en CSV, Excel ou ODF (voir le
  [guide Markdown](/docs/markdown#tables)).
