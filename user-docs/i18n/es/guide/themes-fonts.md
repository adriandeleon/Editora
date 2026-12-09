---
title: Temas y fuentes
description: "Temas de color del editor, fuentes monoespaciadas incluidas y zoom del texto."
source: 3556a63ceb37
---

Los ajustes de apariencia están en **Ajustes → Apariencia**, que incluye una vista
previa en vivo que cambia de color a medida que cambias cosas.

## Temas

**Editora Light** y **Editora Dark** son la pareja propia de la aplicación, sacada de la
paleta de su icono: un acento verde azulado, un fondo azul tinta y un azul lavanda reservado
para los atajos de teclado. Son con los que empieza una instalación nueva.

En total se incluyen treinta temas:

- **Editora** (claro y oscuro), el predeterminado
- **High Contrast Light** y **High Contrast Dark**, con fondos negros o blancos
  y textos, acentos y colores de sintaxis que alcanzan un contraste de 7:1 o más
- **Primer** (al estilo de GitHub), **Nord** y **Cupertino**, cada uno en claro y oscuro
- **Dracula**
- Un conjunto de la comunidad de diecinueve temas en doce familias: Army, Autumn, Blacky,
  Blue, Browny, Fall, Navy, News, Spring, Summer, Winter y Yacht (siete de
  ellas en claro y oscuro)

**Sistema**, el primero del selector de tema de la aplicación, no es un tema en sí: es
Editora Light mientras tu sistema está en modo claro y Editora Dark mientras está
en modo oscuro, y cambia en cuanto cambia el sistema, sin reiniciar.

Mientras el modo de contraste alto de Windows está activado, Editora pasa por sí solo a High Contrast
Light o High Contrast Dark, el que corresponda al esquema de Windows,
y vuelve a tu tema cuando el modo termina.

La interfaz de la aplicación la tematiza AtlantaFX; la superficie del editor, el margen, los tokens de sintaxis
y el árbol del proyecto se tematizan por separado. El selector **Tema del editor** empieza con
**Automático**, que sigue el tema de la aplicación. Un tema que elijas ahí se mantiene cuando
cambia el tema de la aplicación; elige **Automático** de nuevo para volver a seguirlo.
El tema del editor también se puede poner en **Sistema** por su cuenta, para que siga el
ajuste claro u oscuro de tu sistema sea cual sea el tema de la aplicación.

Ambos selectores agrupan los temas bajo los encabezados **Claros** y **Oscuros**, con los
miembros de una familia uno junto a otro. Tus propios temas aparecen al final, bajo
**Tus temas**. Los encabezados son solo títulos: el ratón y las teclas de flecha
los pasan por alto.

![El selector Establecer tema de la app sobre el editor: un campo de filtro encima de una lista que empieza por Editora Light, Editora Dark, Primer, Nord, Cupertino, Dracula y los temas Army y Autumn](/screenshots/docs/theme-picker.png "Establecer tema de la app lista todos los temas; escribe para filtrar.")

La [terminal](/docs/terminal#colors-and-font) también sigue el tema del editor,
salvo que le des un esquema de colores propio en **Ajustes → Terminal →
Tema**.

### Qué significan los colores

Los colores tienen un significado fijo en toda la interfaz, y siguen el
tema en lugar de ser valores fijos que solo encajan con un fondo:

| Color | Significa |
| --- | --- |
| Ámbar | Aún sin guardar: una pestaña sin guardar, un búfer de solo lectura o acotado, una instantánea |
| Rojo | Roto |
| Verde | Verificado |
| Oliva / violeta | Sin seguimiento / renombrado en Git |
| Azul lavanda | Un atajo de teclado, y nunca otra cosa que un atajo de teclado |

Las etiquetas de teclas (en la paleta de comandos, la página de bienvenida, los menús, y la página
Atajos de teclado y los campos de atajos de la ventana de Ajustes) toman sus colores del
tema de la aplicación, sea cual sea el tema del editor, así que se leen bien con todos los
temas incluidos.

La vista previa de Markdown se puede tematizar con independencia de la aplicación con su propio
interruptor claro/oscuro (un botón de sol/luna en el control de zoom de la vista previa), así que puedes
leer una página clara al estilo de GitHub dentro de un editor oscuro.

**Temas de usuario**: deja el CSS de tu propio tema en una carpeta `themes/` (tema de la aplicación y del editor) o
`editor-themes/` (solo del editor) dentro de tu [directorio de configuración](/docs/configuration),
y se une al selector con su nombre de archivo. La fila **Tus propios temas** de la
página Apariencia tiene los enlaces **Abrir carpeta de temas** y **Recargar temas**;
*Tema: Recargar temas de usuario* (`theme.reloadUserThemes`) hace la misma recarga desde
la paleta, sin reiniciar.

## Fuentes

Cinco familias monoespaciadas vienen con la aplicación, así que no hace falta instalar nada en el sistema:

- **JetBrains Mono** (predeterminada)
- **Cascadia Code**
- **Fira Code**
- **IBM Plex Mono**
- **Source Code Pro**

Aparecen primero en el selector de fuentes, marcadas "(incluida)", por delante de las
familias monoespaciadas de tu sistema. Solo se listan fuentes monoespaciadas. Un peso o estilo
que una fuente instala como familia propia (como "IBM Plex Mono Light") se
omite cuando la propia familia está listada, y lo mismo ocurre con las fuentes matemáticas y de símbolos.

La **propia interfaz** usa **Inter** en todas las plataformas, así que Editora se ve
igual dondequiera que lo ejecutes en lugar de heredar la fuente de interfaz predeterminada
de cada sistema. La vista previa de Markdown y el texto de los PDF también usan Inter.

## Zoom del texto

Amplía o reduce el texto del editor con independencia del tamaño de fuente configurado:

| Acción | Tecla predeterminada |
| --- | --- |
| Acercar | `C-=` |
| Alejar | `C--` |
| Restablecer | `C-0` |

Los comandos son **Ver: Acercar texto**, **Ver: Alejar texto** y **Ver:
Restablecer zoom de texto** (`view.textZoomIn`, `view.textZoomOut`, `view.textZoomReset`),
en **Ver → Zoom** en la barra de menús. Ctrl+rueda del ratón también hace zoom, y la barra de estado
tiene los botones `−` / `+`. Cuando el búfer activo es una vista previa de Markdown, los mismos
gestos hacen zoom en la vista previa en lugar de en el texto del editor, y con una imagen o un
PDF en la pestaña activa hacen zoom en él, como sus botones `−`, `+` y `1:1`. El
nivel de zoom se guarda como `fontZoom`. No tiene campo en Ajustes,
pero mientras el texto tiene zoom, la página Apariencia lo indica bajo **Tamaño de fuente**
("El zoom del texto es 160 %, así que el editor y la vista previa muestran 29 px.") con un
enlace **Restablecer zoom**, y la vista previa en vivo usa el tamaño con zoom.

## Zoom de la interfaz

El **zoom de la interfaz** escala a la vez los menús, la barra de herramientas, las pestañas, las ventanas de herramientas, los diálogos
y la barra de estado, del 80 % al 200 % en pasos del 10 %. El texto del editor
conserva su propio [zoom del texto](#text-zoom), así que los dos se pueden ajustar por separado.

| Acción | Comando |
| --- | --- |
| Acercar | `view.uiZoomIn` (**Ver: Acercar interfaz**) |
| Alejar | `view.uiZoomOut` (**Ver: Alejar interfaz**) |
| Restablecer al 100 % | `view.uiZoomReset` (**Ver: Restablecer zoom de la interfaz**) |

Están en **Ver → Zoom**, junto a los comandos del zoom del texto, y no tienen
tecla predeterminada. **Zoom de la interfaz** en la página Apariencia de Ajustes establece el
mismo valor. Un cambio se aplica a la vez en todas las ventanas abiertas y se conserva entre
inicios.

Las páginas impresas y exportadas no se ven afectadas. La barra y el tamaño de la ventana
[Vista previa de impresión](/docs/print-pdf) siguen el zoom de la
interfaz, mientras que su página al 100 % se dibuja tan grande como el texto que la rodea y se imprime
exactamente igual que antes.
