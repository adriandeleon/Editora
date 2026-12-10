---
title: Diagrammes en tant que code
description: "Un aperçu en direct à 3 modes pour les fichiers Graphviz DOT et PlantUML, avec export en SVG, PNG ou PDF."
source: 400da693859b
---

Les fichiers **Graphviz DOT** (`.dot` / `.gv`) et **PlantUML** (`.puml` /
`.plantuml`) autonomes ont le même aperçu à 3 modes (Éditeur / Scindé / Aperçu) que
Markdown et Mermaid.

Le rendu s’exécute hors du thread de l’interface, avec les CLI externes **`dot`** et **`plantuml`**.
Les deux produisent du PNG nativement, il n’y a donc pas de navigateur sans interface, et les résultats sont
mis en cache selon le hachage de la source : un diagramme inchangé n’est pas rendu de nouveau. Le zoom redimensionne
l’image.

![Un fichier Graphviz DOT en mode Scindé : la source à gauche et le graphe rendu à droite, avec un cluster nommé cache](/screenshots/features/diagrams.png "Un graphe DOT rendu à côté de sa source.")

PlantUML s’exécute avec `PLANTUML_SECURITY_PROFILE=SANDBOX`, si bien qu’un diagramme ne peut pas
faire un `!include` de fichiers locaux ou d’URL. Exportez vous-même cette variable avant de lancer
Editora pour choisir un autre profil. Les moteurs de rendu démarrent aussi sans les
variables d’environnement qui ressemblent à des secrets.

## Exporter

Exportez un diagramme en **SVG**, **PNG** ou **PDF** avec `diagram.export` (aussi dans
le menu contextuel de l’aperçu). *Fichier : Imprimer l’aperçu…*
(`preview.print`) l’imprime avec un [aperçu avant impression](/docs/print-pdf#print-preview).
Le PDF est dimensionné par Graphviz ou PlantUML : les paramètres de page PDF ne s’y appliquent donc pas,
et les diagrammes imprimés sont toujours clairs.

## Activation

L’aperçu est **activé par défaut** et s’active de lui-même selon la détection : il reste inerte tant que
l’outil n’est pas trouvé. Installez les outils avec votre gestionnaire de paquets, par exemple
`brew install graphviz plantuml`. L’interrupteur et les deux chemins des outils se trouvent dans
**Paramètres → Diagrammes**. Sous chaque chemin, une ligne **Détecté** indique si l’outil
est présent, par exemple *dot : trouvé (/usr/bin/dot)* ou *plantuml : introuvable*.
Editora n’a pas d’installateur pour ces outils : un outil manquant affiche donc un lien **Comment
l’installer** vers la [page de fonctionnalité Diagrammes](/features/diagrams) au lieu d’un
bouton Installer….
Les chemins sont grisés tant que l’aperçu est désactivé.

Pour les diagrammes intégrés au Markdown, voir [Mermaid](/docs/markdown#mermaid-diagrams).
