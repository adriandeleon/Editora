---
title: Thèmes et polices
description: "Thèmes de couleurs de l’éditeur, polices à chasse fixe fournies et zoom du texte."
source: 3556a63ceb37
---

Les paramètres d’apparence se trouvent dans **Paramètres → Apparence**, qui
comprend un aperçu en direct dont les couleurs changent au fil de vos
modifications.

## Thèmes

**Editora Light** et **Editora Dark** forment la paire propre à l’application,
tirée de la palette de son icône : un accent bleu-vert, un fond bleu encre et
une teinte pervenche réservée aux raccourcis clavier. C’est sur eux que démarre
une nouvelle installation.

Trente thèmes sont fournis au total :

- **Editora** (clair et sombre), par défaut
- **High Contrast Light** et **High Contrast Dark**, avec des fonds noirs ou
  blancs, et un texte, des accents et des couleurs syntaxiques qui atteignent un
  contraste de 7:1 ou mieux
- **Primer** (dans le style de GitHub), **Nord** et **Cupertino**, chacun en
  clair et en sombre
- **Dracula**
- Un ensemble communautaire de dix-neuf thèmes répartis en douze familles :
  Army, Autumn, Blacky, Blue, Browny, Fall, Navy, News, Spring, Summer, Winter
  et Yacht (sept d’entre elles en clair et en sombre)

**Système**, en tête du sélecteur de thème de l’application, n’est pas un thème
en soi : c’est Editora Light tant que votre système est réglé en clair et
Editora Dark tant qu’il est réglé en sombre, et il bascule dès que le système
change, sans redémarrage.

Tant que le mode de contraste élevé de Windows est actif, Editora passe de
lui-même à High Contrast Light ou High Contrast Dark, selon celui qui
correspond au jeu de couleurs de Windows, et revient à votre thème quand le mode
prend fin.

L’habillage de l’application est mis en thème par AtlantaFX ; la surface de
l’éditeur, la gouttière, les éléments de syntaxe et l’arborescence du projet ont
leur propre thème. Le sélecteur **Thème de l’éditeur** commence par
**Automatique**, qui suit le thème de l’application. Un thème que vous y
choisissez reste en place quand le thème de l’application change ; choisissez
de nouveau **Automatique** pour le suivre à nouveau. Le thème de l’éditeur peut
aussi être réglé sur **Système** indépendamment, pour suivre le paramètre clair ou
sombre de votre système quel que soit le thème de l’application.

Les deux sélecteurs regroupent les thèmes sous les en-têtes **Clairs** et
**Sombres**, les membres d’une même famille étant côte à côte. Vos propres
thèmes sont listés en dernier, sous **Vos thèmes**. Les en-têtes ne sont que des
titres : la souris et les flèches les sautent.

![Le sélecteur Définir le thème de l’application sur l’éditeur : un champ de filtre au-dessus d’une liste qui commence par Editora Light, Editora Dark, Primer, Nord, Cupertino, Dracula et les thèmes Army et Autumn](/screenshots/docs/theme-picker.png "Définir le thème de l’application liste tous les thèmes ; tapez pour filtrer.")

Le [terminal](/docs/terminal#colors-and-font) suit lui aussi le thème de
l’éditeur, sauf si vous lui donnez un jeu de couleurs propre dans
**Paramètres → Terminal → Thème**.

### Ce que signifient les couleurs

Les couleurs ont un sens fixe dans toute l’interface, et elles suivent le thème
au lieu d’être des valeurs figées qui ne conviennent qu’à un seul fond :

| Couleur | Signification |
| --- | --- |
| Ambre | Pas encore enregistré : un onglet non enregistré, un tampon en lecture seule ou restreint, un instantané |
| Rouge | Cassé |
| Vert | Vérifié |
| Olive / violet | Non suivi / renommé dans Git |
| Pervenche | Un raccourci clavier, et uniquement un raccourci clavier |

Les pastilles de touches (dans la palette de commandes, la page Bienvenue, les
menus, et la page Raccourcis clavier et les champs de raccourci de la fenêtre
des Paramètres) prennent leurs couleurs dans le thème de l’application, quel
que soit le thème de l’éditeur, et restent ainsi lisibles avec tous les thèmes
fournis.

L’aperçu Markdown peut avoir un thème indépendant de celui de l’application,
avec sa propre bascule clair/sombre (un bouton soleil/lune sur le contrôle de
zoom de l’aperçu) : vous pouvez ainsi lire une page claire de style GitHub dans
un éditeur sombre.

**Thèmes utilisateur** : déposez votre propre CSS de thème dans un dossier
`themes/` (thème de l’application et de l’éditeur) ou `editor-themes/`
(éditeur uniquement) de votre [dossier de configuration](/docs/configuration),
et il rejoint le sélecteur sous son nom de fichier. La ligne **Vos propres
thèmes** de la page Apparence a les liens **Ouvrir le dossier des thèmes** et
**Recharger les thèmes** ; *Thème : Recharger les thèmes utilisateur*
(`theme.reloadUserThemes`) fait le même rechargement depuis la palette, sans
redémarrage.

## Polices

Cinq familles à chasse fixe sont fournies avec l’application, si bien que rien
ne doit être installé sur le système :

- **JetBrains Mono** (par défaut)
- **Cascadia Code**
- **Fira Code**
- **IBM Plex Mono**
- **Source Code Pro**

Elles sont listées en premier dans le sélecteur de police, marquées « (fournie) »,
avant les familles à chasse fixe de votre système. Seules les polices à chasse
fixe sont listées. Une graisse ou un style qu’une police installe comme une
famille à part entière (comme « IBM Plex Mono Light ») est omis quand la famille
elle-même est listée, tout comme les polices mathématiques et de symboles.

L’**interface elle-même** est composée en **Inter** sur toutes les plateformes :
Editora a ainsi le même aspect partout où vous l’exécutez, au lieu d’hériter de
la police d’interface par défaut de chaque système. L’aperçu Markdown et le
texte des PDF utilisent aussi Inter.

## Zoom du texte

Zoomez le texte de l’éditeur indépendamment de la taille de police configurée :

| Action | Touche par défaut |
| --- | --- |
| Agrandir | `C-=` |
| Réduire | `C--` |
| Réinitialiser | `C-0` |

Les commandes sont **Affichage : Agrandir le texte**, **Affichage : Réduire le
texte** et **Affichage : Réinitialiser le zoom du texte** (`view.textZoomIn`,
`view.textZoomOut`, `view.textZoomReset`), sous **Affichage → Zoom** dans la
barre de menus. Ctrl+molette zoome aussi, et la barre d’état a des boutons `−` /
`+`. Quand le tampon actif est un aperçu Markdown, les mêmes gestes zooment
l’aperçu au lieu du texte de l’éditeur, et avec une image ou un PDF dans
l’onglet actif, ils le zooment, comme le font ses boutons `−`, `+` et `1:1`. Le
niveau de zoom est enregistré sous `fontZoom`. Il n’a pas de champ dans les
Paramètres, mais tant que le texte est zoomé, la page Apparence l’indique sous
**Taille de police** (« Le zoom du texte est de 160 %, donc l’éditeur et l’aperçu
affichent 29 px. ») avec un lien **Réinitialiser le zoom**, et l’aperçu en
direct utilise la taille zoomée.

## Zoom de l’interface

Le **zoom de l’interface** met à l’échelle les menus, la barre d’outils, les
onglets, les fenêtres d’outils, les boîtes de dialogue et la barre d’état
ensemble, de 80 % à 200 % par pas de 10 %. Le texte de l’éditeur garde son
propre [zoom du texte](#text-zoom), si bien que les deux peuvent être réglés
séparément.

| Action | Commande |
| --- | --- |
| Agrandir | `view.uiZoomIn` (**Affichage : Agrandir l’interface**) |
| Réduire | `view.uiZoomOut` (**Affichage : Réduire l’interface**) |
| Revenir à 100 % | `view.uiZoomReset` (**Affichage : Réinitialiser le zoom de l’interface**) |

Elles se trouvent sous **Affichage → Zoom**, à côté des commandes du zoom du
texte, et n’ont pas de touche par défaut. **Zoom de l’interface** sur la page
Apparence des Paramètres règle la même valeur. Un changement s’applique à toutes
les fenêtres ouvertes à la fois et est conservé d’un lancement à l’autre.

Les pages imprimées et exportées ne sont pas affectées. La barre et la taille de
la fenêtre [Aperçu avant impression](/docs/print-pdf) suivent le zoom de
l’interface, tandis que sa page à 100 % est dessinée aussi grande que le texte
qui l’entoure et s’imprime exactement comme avant.
