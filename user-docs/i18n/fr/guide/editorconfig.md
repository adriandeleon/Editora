---
title: EditorConfig
description: "Editora respecte le .editorconfig d’un projet pour l’indentation, les fins de ligne, le jeu de caractères et les corrections à l’enregistrement."
source: ec6f2e534037
---

Editora lit le [`.editorconfig`](https://editorconfig.org) d’un projet pour que vos
fichiers suivent les conventions du projet sans paramètre fichier par fichier. Il est **activé par
défaut** ; activez-le ou désactivez-le dans **Paramètres → Éditeur → Indentation** ou avec *Affichage :
Activer/désactiver la prise en charge d’EditorConfig*.

## Fonctionnement de la résolution

Quand vous ouvrez un fichier, Editora trouve le `.editorconfig` le plus proche en remontant
l’arborescence des dossiers jusqu’à un fichier contenant `root = true`. Les dossiers les plus proches l’emportent :
une configuration imbriquée remplace donc celle d’un dossier parent.

Un fichier sur un [hôte distant](/docs/remote) suit les fichiers `.editorconfig` situés au-dessus
de lui sur cet hôte. Chaque dossier coûte un ou deux allers-retours, donc ce qui y a été lu est
conservé une minute : une configuration modifiée sur l’hôte par autre chose atteint les
fichiers ouverts dans la minute, et une configuration que vous enregistrez dans Editora les atteint aussitôt.

## Clés prises en charge

| Clé | Effet |
| --- | --- |
| `indent_style`, `indent_size`, `tab_width` | L’indentation de Tab et d’Enter, et celle des [nouveaux fichiers créés à partir de modèles](/docs/snippets-templates#file-templates) |
| `end_of_line` | LF / CRLF / CR, conservé à l’enregistrement |
| `charset` | utf-8, utf-8-bom, latin1, utf-16le/be, conservé à la lecture et à l’enregistrement |
| `max_line_length` | Place la première règle ; `off` les masque toutes |
| `trim_trailing_whitespace` | Supprime les espaces en fin de ligne à l’enregistrement |
| `insert_final_newline` | Garantit un saut de ligne final à l’enregistrement |

Les corrections à l’enregistrement (suppression des espaces, saut de ligne final) et la conversion d’encodage s’appliquent quand
le fichier est écrit, pour que le contenu sur le disque corresponde à la configuration.

Quand une règle `charset` fait qu’un enregistrement écrit le fichier dans un autre encodage, ou
ajoute ou retire sa marque d’ordre des octets, le message d’enregistrement dans la barre d’état le
dit : il nomme l’ancien encodage, le nouveau, et la règle `charset` à l’origine du
changement. Il indique aussi quand `insert_final_newline = false` a laissé de côté des sauts de ligne
en fin de fichier.

Un encodage que vous choisissez vous-même avec *Tampon : Rouvrir avec l’encodage…* ou *Tampon :
Enregistrer avec l’encodage…* l’emporte sur `charset` : Editora lit et écrit ce fichier dans
votre choix, et s’en souvient pour ce fichier. Voir
[Encodages de fichiers](/docs/workspace#file-encodings).

### Les règles et max_line_length

Un `max_line_length` ne remplace que la **première**
[règle](/docs/editing#whitespace-and-the-column-ruler) : les autres restent là où
vous les avez mises (sans règle définie, il en ajoute une), et `max_line_length = off`
les masque toutes pour les fichiers que la règle couvre.

![Un fichier notes.txt dans un dossier dont le .editorconfig fixe max_line_length = 40 et end_of_line = crlf pour les fichiers texte : la règle se trouve à la colonne 40 et la barre d’état affiche EditorConfig et CRLF](/screenshots/docs/editorconfig.png "Un max_line_length de 40 déplace la première règle à la colonne 40 ; la barre d’état montre que le fichier suit un .editorconfig et ses fins de ligne CRLF.")

## Fichiers aux fins de ligne mixtes

Un fichier qui utilise plus d’une sorte de fin de ligne (par exemple un fichier CRLF avec quelques lignes
en LF seul) est affiché dans la barre d’état comme **Mixtes**, avec sa fin de ligne
dominante entre parenthèses : « Mixtes (LF) ». Cela s’applique avec ou sans
`.editorconfig`.

- **L’enregistrer sans le modifier réécrit le fichier octet pour octet.** Rien
  n’est normalisé.
- **Enregistrer une modification** écrit la fin de ligne dominante sur chaque ligne. La barre d’état
  le dit, et les octets que le fichier avait auparavant sont d’abord copiés dans
  `line-ending-originals/` du [dossier de configuration](/docs/configuration), qui
  garde les 30 derniers.
- Si le fichier contient aussi des **données binaires**, réécrire ses sauts de ligne modifierait
  ces données : l’enregistrement demande donc d’abord (**Réécrire et enregistrer**).

## Scripts shell

Bash ne peut pas exécuter un script aux fins de ligne Windows (CRLF), et une
marque d’ordre des octets (BOM) UTF-8 au début d’un script masque sa ligne `#!` et devient
une partie de la première commande. Les scripts shell ont donc deux règles particulières :

- **Un script shell garde LF et pas de BOM.** Dans un tampon shell, une règle
  `end_of_line = crlf` (ou `cr`) et une règle `charset = utf-8-bom` ne sont pas
  appliquées, ni à l’ouverture ni à l’enregistrement. Toutes les autres règles s’appliquent. Les nouveaux fichiers shell
  créés à partir des [modèles et de Fichier : Nouveau fichier de type…](/docs/snippets-templates) sont
  eux aussi écrits avec LF.
- **Une notification propose de corriger un script qui en a.** Quand un script shell s’ouvre
  avec des fins de ligne CRLF ou un BOM, une barre au-dessus de l’éditeur le signale, avec
  **Convertir en LF** (ou **Supprimer le BOM**) et **Laisser tel quel**. L’action convertit
  le tampon en LF sans BOM, et le prochain enregistrement l’écrit. La notification est
  réévaluée à chaque chargement du fichier : elle disparaît donc une fois le fichier
  corrigé.

Les autres fichiers aux fins de ligne CRLF ne sont pas concernés. Pour convertir n’importe quel fichier
à la main, utilisez **Tampon : Convertir les fins de ligne (LF/CRLF)…**
(`buffer.convertLineEndings`).

## Sans .editorconfig

L’unité d’indentation est normalement déduite pour chaque fichier. Vous pouvez l’imposer avec la préférence globale
**Style d’indentation** (Détecter depuis le fichier / Espaces / Tabulations) dans **Paramètres → Éditeur →
Indentation**, ou
la commande *Éditeur : Définir le style d’indentation…*. En présence d’un `.editorconfig`, son
`indent_style` l’emporte sur la préférence globale.

La commande *EditorConfig : Ouvrir le fichier actif* (`editorConfig.openActive`, aussi le
segment EditorConfig de la barre d’état) ouvre le `.editorconfig` qui régit le fichier
courant.
