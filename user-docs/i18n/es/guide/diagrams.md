---
title: Diagramas como código
description: "Una vista previa en vivo de 3 modos para archivos Graphviz DOT y PlantUML, con exportación a SVG, PNG o PDF."
source: 400da693859b
---

Los archivos independientes **Graphviz DOT** (`.dot` / `.gv`) y **PlantUML** (`.puml` /
`.plantuml`) tienen la misma vista previa de 3 modos (Editor / Editor y vista previa / Vista previa) que
Markdown y Mermaid.

El renderizado se hace fuera del hilo principal mediante las herramientas de línea de comandos externas **`dot`** y **`plantuml`**.
Las dos rasterizan a PNG de forma nativa, así que no hay navegador sin interfaz, y los resultados se
guardan en caché según el hash del código fuente, de modo que un diagrama sin cambios no se vuelve a renderizar. El zoom cambia el tamaño de la
imagen.

![Un archivo Graphviz DOT en modo dividido: el código fuente a la izquierda y el grafo renderizado a la derecha, con un clúster etiquetado cache](/screenshots/features/diagrams.png "Un grafo DOT renderizado junto a su código fuente.")

PlantUML se ejecuta con `PLANTUML_SECURITY_PROFILE=SANDBOX`, así que un diagrama no puede
hacer `!include` de archivos locales ni de URL. Exporta tú mismo esa variable antes de iniciar
Editora para elegir otro perfil. Los renderizadores también se inician sin las
variables de entorno que parecen secretos.

## Exportar

Exporta un diagrama a **SVG**, **PNG** o **PDF** con `diagram.export` (también en
el menú contextual de la vista previa). *Archivo: Imprimir vista previa…*
(`preview.print`) lo imprime con una [vista previa de impresión](/docs/print-pdf#print-preview).
El tamaño del PDF lo decide Graphviz o PlantUML, así que los ajustes de página del PDF no se le aplican,
y los diagramas impresos siempre son claros.

## Activarlo

Está **activado de forma predeterminada** y se habilita solo al detectar las herramientas, así que no hace nada hasta que
encuentra la herramienta. Instálalas con tu gestor de paquetes, por ejemplo
`brew install graphviz plantuml`. El interruptor y las dos rutas de las herramientas están en
**Ajustes → Diagramas**. Bajo cada ruta, una línea **Detectado** indica si la
herramienta está, por ejemplo *dot: encontrado (/usr/bin/dot)* o *plantuml: no encontrado*.
Editora no tiene instalador para estas herramientas, así que a una que falta le aparece un enlace **Cómo
instalarlo** a la [página de la función Diagramas](/features/diagrams) en lugar de un
botón Instalar….
Las rutas aparecen atenuadas mientras la vista previa está desactivada.

Para los diagramas incrustados en Markdown, consulta [Mermaid](/docs/markdown#mermaid-diagrams).
