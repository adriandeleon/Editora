---
title: HTML
description: "Cierre y renombrado automático de etiquetas, comentarios e indentación dentro de style y script, enlaces que puedes seguir, comprobaciones del marcado, plantillas y formato."
source: 645205c73e42
---

Los archivos que terminan en `.html`, `.htm` y `.xhtml` se abren como HTML. Casi todo lo que
describe esta página funciona sin más: el resaltado, la edición de etiquetas, los comentarios,
el plegado, Estructura, la corrección ortográfica, los fragmentos, seguir enlaces, las comprobaciones del marcado
y Formatear documento no necesitan nada instalado. El
[servidor de lenguaje HTML](/docs/html-language-server) añade autocompletado, información al pasar el ratón,
problemas en el CSS y el JavaScript incrustados, y su propio formateador. La
[vista previa en vivo](/docs/html-live-preview) abre la página en tu navegador y la recarga a medida que
editas.

## Abrir archivos HTML

Además de las tres extensiones, un archivo cuyo nombre no dice nada (sin extensión)
se abre como HTML cuando empieza con `<!doctype html` o una etiqueta `<html>`, en mayúsculas o minúsculas,
tras una marca de orden de bytes opcional, líneas en blanco y comentarios `<!-- -->`.
Un archivo `.txt` sigue siendo texto sin formato.

Las **plantillas** también se abren como HTML:

- Los archivos de Jinja, Nunjucks, Twig, Liquid, Mustache, ERB, EJS y EEx y
  HEEx de Elixir (`.html.erb`, `.erb`, `.ejs`, `.njk`, `.jinja`, `.jinja2`, `.j2`,
  `.twig`, `.liquid`, `.mustache`, `.html.eex`, `.leex`, `.heex`) son **HTML
  Template** en la barra de estado. EEx y HEEx colorean el Elixir que contienen como
  Elixir: `<%= %>`, y en HEEx `{@assigns}` y atributos como
  `:if={…}`, con etiquetas `<.component>`.
- Los archivos de Handlebars (`.hbs`, `.handlebars`) son **Handlebars**.

Ambos reciben los colores de HTML, el cierre y renombrado automático de etiquetas, el plegado, Estructura,
la corrección ortográfica, los fragmentos de HTML y los comentarios `<!-- -->` (una línea de código de plantilla
recibe el comentario propio del motor; consulta
[Comentarios e indentación](#comments-and-indentation)). El servidor de lenguaje HTML
lee una HTML Template con sus etiquetas de plantilla en blanco, así que el
HTML que las rodea recibe autocompletado, información al pasar el ratón, pares de etiquetas y el esquema, y la
sintaxis de plantilla nunca se señala como error. Las plantillas no se formatean
(consulta [Plantillas HTML en el servidor](/docs/html-language-server#html-templates)).
Los archivos de Handlebars reciben el autocompletado, la información al pasar el ratón y el formato del servidor tal
como son. Una plantilla cuyo nombre es el del archivo que genera,
como `nginx.conf.j2`, `config.yml.erb` o `theme.css.liquid`, se abre en el lenguaje de ese
archivo, así que una plantilla de Ansible o de Chef no se llama HTML.
`page.html.erb` sigue siendo una HTML Template. Para elegir tú el lenguaje, haz clic en el
lenguaje de la barra de estado (consulta [Resaltado, autocompletado y ortografía](/docs/languages#when-the-file-name-says-nothing)).

## Editar etiquetas

- **Cierre automático.** Escribir el `>` que termina una etiqueta de apertura inserta su etiqueta de cierre
  tras el cursor: `<section>` da `<section>|</section>`. Los elementos vacíos
  como `<br>`, `<img>` y `<input>` no reciben ninguna.
- **Escribir de todos modos la etiqueta de cierre.** Si escribes `</section>` por costumbre, la `/`
  se une a la etiqueta de cierre que ya está ahí y el resto pasa por encima de ella, así que no
  obtienes una segunda. Solo se une la etiqueta de cierre del elemento que estás cerrando:
  escribir `</b>` dentro de `<p>Hello <b>world|</p>` escribe `</b>` antes de la
  `</p>`. Los nombres de etiqueta coinciden sin distinguir mayúsculas. No aparece ninguna lista de autocompletado
  mientras escribes por encima.
- **Renombrado automático.** Editar el nombre de una etiqueta de apertura renombra su etiqueta de cierre, y
  al revés. Donde el servidor de lenguaje sabe qué etiquetas forman pareja (el
  servidor HTML, lemminx para XML, el servidor de TypeScript para las etiquetas JSX y TSX,
  incluidos los fragmentos, y el servidor de Astro), Editora se lo pregunta en cuanto el cursor
  se detiene en un nombre de etiqueta, y sigue su respuesta. Escribir un espacio o cualquier otra cosa
  que no pueda formar parte de un nombre termina el emparejamiento, así que `<div class` no
  renombra la etiqueta de cierre. Un solo Deshacer revierte una pulsación y su pareja renombrada
  a la vez.
- **Comillas de atributo.** En una etiqueta de apertura, escribir `=` justo después del nombre de un atributo
  inserta las comillas elegidas en **Comillas tras un = escrito o completado**
  (Ajustes → Editor → Edición, junto a **Cierre automático de etiquetas HTML/XML**), con el
  cursor dentro: `<a class=` da `<a class="|">` con *Comillas dobles* (el
  valor predeterminado), o `<a class='|'>` con *Comillas simples*; *Sin comillas* deja el `=`
  tal cual. La misma elección se aplica a un atributo elegido en el autocompletado del
  servidor de lenguaje, y se puede cambiar con los servidores de lenguaje desactivados.
  - Los enlaces de datos de Angular cuentan como nombres de atributo: `=` después de `(click)`, `[value]`,
    `[(ngModel)]` o `*ngIf` también trae sus comillas, como en
    `<button (click)="|">`.
  - Si a continuación escribes tú la misma comilla, se toma como la comilla de
    apertura, así que escribir `class="x"` sigue dando `class="x"`.
  - Escribir la otra comilla sustituye el par, así que escribir `class='x'` da
    `class='x'` incluso con las comillas dobles elegidas.
  - Un espacio o un `>` escritos mientras el par sigue vacío retiran el par,
    así que escribir `a=>` da `a=>`.
  - No se añaden comillas dentro de etiquetas de plantilla (`{% %}`, `{{ }}`, `<% %>`), ni
    en el código de un `<script>`, aunque sea largo.

  Esto forma parte del cierre automático, en páginas HTML y plantillas, no en XML.

El cierre y el renombrado automáticos están activados de forma predeterminada. Desactívalos con **Cierre automático
de etiquetas HTML/XML** y **Renombrar automáticamente la etiqueta HTML/XML emparejada** en Ajustes → Editor →
Edición, o con *Ver: Alternar cierre automático de etiquetas* (`view.toggleAutoCloseTags`)
y *Ver: Alternar renombrado automático de etiquetas* (`view.toggleAutoRenameTag`).

## Comentarios e indentación

**Editar: Alternar comentario** (`edit.toggleComment`; `M-;` en el mapa de teclado Emacs,
Ctrl+/ en los demás, ⌘/ en macOS) usa la sintaxis del lugar donde está la selección:

- `<!-- -->` en el marcado,
- `/* */` dentro de un `<style>`,
- `//` dentro de un `<script>`.

En una línea que también contiene las etiquetas, como `<script>init()</script>`, solo
se comenta el código, con `/* */`. Una selección que va del marcado a
un script o un estilo se rechaza, y la barra de estado dice *La selección va del HTML a un script, un estilo o un bloque PHP: comenta cada parte por separado*. El
contenido de `<script type="text/x-template">` cuenta como marcado.

**En una plantilla**, una línea que contiene código de plantilla (`{% %}`, `{{ }}`, `{# #}`,
`<% %>`) se comenta con la sintaxis propia del motor, porque un comentario HTML no
detiene a un motor de plantillas: `<!-- {% include "x" %} -->` sigue incluyendo, y
`<!-- <% deleteAll() %> -->` sigue ejecutándose.

| Motor | Archivos | Comentario |
| --- | --- | --- |
| Jinja, Twig, Nunjucks | `.jinja`, `.jinja2`, `.j2`, `.twig`, `.njk` | `{# … #}` |
| Liquid | `.liquid` | `{% comment %} … {% endcomment %}` |
| ERB, EJS | `.erb`, `.ejs` | cada etiqueta pasa a ser una etiqueta de comentario: `<%= x %>` da `<%#= x %>` |
| Handlebars | `.hbs`, `.handlebars` | `{{!-- … --}}` |
| Mustache | `.mustache` | `<!-- … -->`, con cada etiqueta como etiqueta de comentario: `{{x}}` da `{{!x}}` |

Mustache no tiene comentario de bloque: su `{{! }}` termina en el primer `}}`, así que una
línea comentada terminaría antes de tiempo. En su lugar, cada etiqueta de la línea pasa a ser una etiqueta de comentario
(`{{{x}}}` da `{{!{x}}`, y un comentario `{{! c}}` da `{{!! c}}`),
y la línea se envuelve en `<!-- -->`. Quitar el comentario deshace ambas cosas.

En ERB y EJS, una etiqueta que ya es un comentario (`<%# note %>`) recibe una segunda
`#` cuando comentas el bloque en el que está, y quitar el comentario quita una `#` de
cada etiqueta, así que comentar y descomentar un bloque te devuelve tus propios
comentarios `<%# … %>`.

Una página `.html` se juzga por lo que usa:

- `<% %>` es ERB.
- `{%` o `{#` es Liquid en una página con front matter o bajo `_includes/` o
  `_layouts/` (Jekyll). Si no, es Django o Jinja, y cada línea recibe su
  propio `{# #}`, ya que el comentario de Django es de una sola línea.
- Los bloques de Handlebars (`{{#each}}`, `{{/if}}`) usan `{{!-- --}}`.
- Las acciones de plantillas de Go (`{{ if }}`, `{{ range }}` de Hugo) usan `{{/* */}}`.
- Una página que solo tiene `{{ value }}` de Angular o Vue conserva `<!-- -->`.

Las líneas sin código de plantilla conservan `<!-- -->`, y un comentario que quedaría anidado se
rechaza.

**En un archivo PHP** la parte HTML se comenta con `<!-- -->`, y el código de una
línea que abre un bloque PHP se comenta dentro de él: `<?php echo 1; ?>` da
`<?php /* echo 1; */ ?>`. Una selección que empieza en una línea con solo `<?php`
comenta las líneas de código de debajo. En una línea con solo `<?php`, o un eco `<?=`,
la barra de estado dice *Esta línea abre un bloque PHP: comenta el código que sigue a la apertura, o selecciona las líneas de debajo*.

**Enter** después de una etiqueta de apertura indenta la línea siguiente. Dentro de un `<script>` o
un `<style>`, Enter sigue en cambio las reglas de las llaves: indenta después de `{`, y una
`}` escrita se alinea con su apertura. Enter entre `<style>` y `</style>` (o
`<script>` y `</script>`) abre una línea indentada y pone la etiqueta de cierre en su
propia línea debajo.

**Tab** en el espacio en blanco inicial de una línea la vuelve a indentar:

- En un `<script>` o `<style>` en línea, Tab sigue las llaves del código
  que hay ahí. La primera línea de código queda un nivel dentro de la etiqueta de apertura, y
  `</script>` se alinea con `<script>`.
- En una línea dentro de `<pre>` o `<textarea>` (o `<listing>`, `<xmp>`,
  `<plaintext>`), Tab conserva el espacio en blanco de la línea y lleva el cursor al
  final de su sangría. En una línea en blanco, o con el cursor a mitad de línea, inserta
  una indentación.

Estas líneas nunca se envían al servidor de lenguaje para indentarlas, así que el código y
el texto preformateado no se desplazan a la indentación del marcado.

Enter y Tab encuentran el `<script>` o el `<style>` en el que están como lo hace un navegador,
leyendo hacia atrás hasta 100.000 caracteres: un script en línea largo conserva las
reglas de las llaves hasta el final, y una cadena de un script que contiene `'<style>'`
o `'<pre>'` no lo termina, ya que solo lo hace `</script>`.

## Plegado y Estructura

Los elementos que ocupan varias líneas se pliegan. Sin el servidor de lenguaje, Editora
los pliega por sí mismo: los nombres de etiqueta coinciden sin distinguir mayúsculas (`<DIV>`…`</div>`), los elementos
vacíos no abren nada, y el contenido de `<script>` y `<style>` se omite,
así que un script que contiene `a < b` no rompe los pliegues de debajo. Con el servidor
en marcha, se usan sus rangos de plegado (consulta
[Plegado y selección](/docs/lsp-editing#folding-and-selection)).

**Estructura** muestra el esquema de la página:

- **Con el servidor**, Estructura, **Estructura: Ir a…** y las migas de pan listan
  todos los elementos, incluidos los hermanos repetidos (cada enlace de un `<nav>`, un segundo
  `<script>`), y las funciones de cada script en línea.
- **Sin él**, Editora etiqueta los elementos como lo hace el servidor
  (`header#hero.card`, la etiqueta, luego `#id` y luego `.class`) y lista los elementos que
  ocupan varias líneas, más los encabezados de una línea (`<h1>` a `<h6>`) y los elementos
  con un `id`. Se tienen en cuenta las etiquetas de cierre omitidas, los elementos vacíos y el contenido de los scripts.
  El **Límite de elementos de Estructura** del servidor XML (consulta
  [Ajustes de XML](/docs/xml#xml-settings), 5.000 de forma predeterminada) limita cuántos se
  listan.

![widget.html con la ventana de herramientas Estructura abierta y sin servidor de lenguaje: html, head, body, main.widget, h1, p#count.count y div.buttons, cada uno con su línea](/screenshots/docs/html-structure.png "Estructura sin el servidor de lenguaje: elementos etiquetados con la etiqueta, luego #id y luego .class.")

## Corrección ortográfica

En una página HTML se revisa el texto que leen los visitantes, y los comentarios. Las etiquetas y
los nombres de atributo no, y tampoco la mayoría de los valores de atributo. Sí se revisan los valores
que leen los visitantes: `alt`, `title`, `placeholder`, `aria-label` y
`aria-description`. El contenido de `<script>`, `<style>`, `<pre>`, `<code>`,
`<kbd>`, `<samp>` y `<var>` se omite, mientras que el resto de una línea que contiene
un `<script>` en línea se sigue revisando. Una etiqueta mencionada dentro de un comentario no
desactiva la revisión, y su nombre no se revisa como palabra. Las expresiones y etiquetas
de plantilla (`{{ … }}`, `{% … %}`, `<% … %>`) se omiten estén donde
estén, también en los valores de `title` y `alt`; los comentarios de plantilla (`{# #}`,
`<%# %>`) se revisan como prosa. Consulta
[Corrección ortográfica](/docs/languages#spell-checking).

## Fragmentos y archivos nuevos

Los fragmentos cubren los elementos por su nombre, con formas `div.` y `div#`, `!` y
`html5` para una página completa, y fragmentos de CSS y JavaScript dentro de `<style>` y
`<script>`; consulta [Fragmentos de HTML](/docs/snippets-templates#html-snippets).

**Nuevo archivo desde plantilla** (`template.new`) tiene **HTML Page** (una página HTML5
mínima) y **HTML Page + CSS** (la página y una hoja de estilos que enlaza), ambas
con `<!DOCTYPE html>`, `UTF-8` y la meta viewport. **Archivo: Nuevo archivo de
tipo…** (`file.newFileOfType`) → **HTML** empieza el mismo tipo de página.

## Emmet

Tab después de una abreviatura de [Emmet](https://emmet.io) la expande, en archivos HTML
y plantillas HTML:

| Escribes | Obtienes |
| --- | --- |
| `ul>li.item$*3` | una lista de tres elementos, con las clases `item1` a `item3` |
| `nav>a{Home}+a{About}` | un nav con dos enlaces |
| `.card>h2+p` | un `div` de clase `card` que contiene un encabezado y un párrafo |
| `table>tr*2>td*3` | una tabla de dos filas y tres columnas |
| `form>label+input[type=email name=email]` | un formulario con un campo etiquetado |

La sintaxis es la de Emmet: un nombre de elemento (sin nombre da `div`, o lo que implique el padre:
`li` en una lista, `td` en una fila), `#id`, `.class`, `[attr=value]` y
`{text}`; `>` entra, `+` añade un hermano, `^` sube un nivel, `*N` repite y
`(…)` agrupa. `$` numera un elemento repetido (`$$` lo rellena con ceros, `$@3` empieza en 3,
`$@-` cuenta hacia atrás). Los atributos y elementos vacíos son puntos de tabulación: Tab se mueve
por ellos, como en un fragmento. El texto entre llaves puede contener espacios.

Tab solo expande lo que es claramente una abreviatura: una que usa un operador, o
que nombra un único elemento HTML. Una palabra simple como `hello`, `file.txt` o
`self-contained` se queda tal como se escribió, y lo mismo cualquier cosa en un `<script>`, un
`<style>`, dentro de una etiqueta o dentro de una etiqueta de plantilla (`{{ … }}`, `{% … %}`). Cuando el
activador de un fragmento termina una abreviatura (`ul>li`), se expande la abreviatura entera;
un activador escrito por sí solo (`a`) sigue siendo el fragmento. **Emmet: Expandir abreviatura** (`emmet.expandAbbreviation`)
expande cualquier abreviatura, incluido un elemento personalizado como `my-card`. **Expandir
abreviaturas de Emmet con Tab en HTML** en Ajustes → Fragmentos desactiva la expansión
con Tab.

## Seguir enlaces

**Ir a la definición** (`lsp.gotoDefinition`: `M-.` en el mapa de teclado Emacs, F12 en
los mapas de teclado VS Code, CUA y Sublime, Ctrl+B en el de IntelliJ) o **Ctrl/Cmd-clic**
en un atributo `href`, `src`, `poster`, `action` o similar abre el archivo que
nombra. Funciona con o sin el servidor de lenguaje HTML, y con LSP desactivado.

Editora resuelve primero el enlace por sí mismo, como lo hace un navegador, y pregunta al
servidor de lenguaje solo cuando eso no nombra nada en el disco:

- Se sigue el `<base href>` de la página, se descarta una `?query`, y se decodifican `%20`, `%23` y
  otros escapes. Así, un `style.css?v=3` con rotura de caché, una página que
  usa `<base href>` y un archivo llamado `C#notes.html` (enlazado como
  `C%23notes.html`) abren su archivo, también con el servidor HTML en marcha.
- Un enlace relativo a la raíz (`/css/site.css`) parte de la raíz que el
  [servidor de lenguaje HTML](/docs/html-language-server) tiene para la página, haya
  o no un servidor en marcha: el proyecto, para una página que está en él. Para una página fuera
  del proyecto, es la carpeta más cercana, desde la de la propia página hacia arriba, con un
  `package.json` o un `.git` (uno en tu carpeta personal o por encima de ella no
  cuenta); si no, el propio sitio de la página, la carpeta que contiene su `index.html` superior,
  tal como lo encuentra la [vista previa en vivo](/docs/html-live-preview#what-is-served). Las
  [comprobaciones del marcado](#markup-checks) usan la misma raíz.
- Un enlace con un `#fragment` abre el archivo en el elemento cuyo `id` (o
  `<a name>`) coincide. Un enlace que es solo `#top` se mueve dentro de la página. Un fragmento
  que no nombra ningún elemento dice *Ningún elemento tiene el id «top»*.
- Un enlace a una carpeta abre su `index.html`. Una carpeta sin él dice
  *pages/ es una carpeta sin index.html*.
- Una dirección web pregunta **¿Abrir https://… en el navegador?** con **Abrir**, cada
  vez, y luego se abre en tu navegador.
- Un enlace a un archivo que no existe dice *No se encontró el archivo: missing.html*.
  `mailto:`, `javascript:` y los valores de plantilla (`{{ url }}`) dicen *No hay nada que
  abrir para …*.

## Comprobaciones del marcado

Editora comprueba por sí mismo el marcado de una página HTML y marca tres cosas como
advertencias:

- un elemento que nunca se cierra: *El elemento \<div\> no se cierra*;
- una etiqueta de cierre que no cierra nada: *La etiqueta de cierre \</span\> no cierra ningún elemento abierto*;
- un enlace a un archivo local que no existe: *No se encontró el archivo: missing.html*.

Los elementos cuya etiqueta de cierre es opcional (`<li>`, `<p>`, `<td>`, `<option>` y los
demás que HTML permite), los elementos vacíos, los comentarios y el contenido de `<script>` y
`<style>` nunca cuentan. Como en un navegador, `/>` solo cierra un elemento vacío o un
elemento dentro de `<svg>` o `<math>`: `<div/>` y `<x-icon/>` abren su elemento,
y un `<a href=/about/>` minificado es una etiqueta de apertura normal.

**Las plantillas de Angular** las compila Angular, que cierra cualquier elemento con
`/>`, así que `<app-header />` queda cerrado allí. Una página cuenta como plantilla de Angular
cuando es un archivo `*.component.html`, cuando hay un `angular.json` en una carpeta
por encima de ella (hasta la raíz del proyecto), o cuando usa sintaxis de Angular (`@if (…) {`,
`@for`, `@switch`, `@defer`, `*ngIf=`, `[value]="…"`, `(click)="…"`) fuera del
código que solo muestra. Una página HTML normal sigue señalando `<my-el />` como no cerrado.

La comprobación de archivos que faltan solo mira los enlaces cuya última parte tiene extensión, así
que rutas como `/about` y `docs/` no se señalan, y omite las direcciones web, los
`action` de formularios y `<base>`. Solo se ejecuta para páginas de esta máquina. Un enlace no
se señala cuando el archivo está ahí para la herramienta de compilación del sitio:

- un enlace relativo a la raíz (o cualquier enlace bajo un `<base href>` relativo a la raíz) nombra
  un archivo de la carpeta `public/` o `static/` del proyecto (Vite, Create React
  App, Angular, SvelteKit, Hugo); sin proyecto, cuentan esas carpetas junto a la
  página;
- un enlace relativo a la página nombra un archivo en la misma ruta bajo `public/` o
  `static/`, en un proyecto cuya raíz tiene un archivo de herramienta de compilación: `package.json`,
  `angular.json`, `vite.config.*`, `svelte.config.*`, `hugo.toml` (`.yaml`,
  `.json`) o `config.toml`. En un sitio estático simple, sin ninguno de ellos, un
  enlace relativo a la página cuyo archivo solo existe bajo `public/` se señala como
  que falta, ya que nada lo servirá desde ahí;
- `assets/` no es una de estas carpetas (Angular sirve `src/assets` en
  `/assets/`, y Hugo compila su `assets/` en lugar de publicarlo): un enlace
  a `img/logo.png` cuyo archivo solo está en `assets/img/logo.png` se señala como
  que falta;
- en una plantilla de Angular, un enlace relativo a la página nombra un archivo de la carpeta de código
  fuente de la aplicación (la carpeta más cercana por encima que contiene un `index.html`, normalmente `src/`) o
  de `public/` o `static/` del proyecto, así que el `assets/logo.svg` de un componente
  se encuentra en `src/assets/`;
- el enlace contiene un marcador de compilación como `%PUBLIC_URL%`;
- a un `.css` que falta le corresponde una fuente `.scss`, `.sass` o `.less` con el mismo nombre
  en la misma carpeta (Jekyll compila `assets/css/style.css` a partir de una).

Un enlace relativo a la raíz parte de la misma raíz que
[Ir a la definición](#following-links), también para una página fuera del proyecto.

Las marcas siguen al disco: crear, borrar o renombrar un archivo enlazado las actualiza
sin editar la página.

**Páginas de plantilla.** Una página `.html` que usa sintaxis de plantilla (Django, Jinja,
Jekyll, Hugo, Handlebars, ERB: `{% %}`, `{# #}`, `<% %>`, `{{#each}}`,
`{{ if }}`…) no se comprueba en busca de elementos sin cerrar ni etiquetas de cierre sueltas, ya que
sus etiquetas están repartidas entre archivos; sus enlaces sí. Lo mismo vale para una página
en una carpeta de plantillas (`templates/`, `_includes/`, `_layouts/`, `layouts/`,
`partials/`, `_partials/` o `includes/`) entre la raíz del proyecto y la
página. Una página que solo tiene `{{ value }}` de Angular o Vue se comprueba como siempre.
La sintaxis de plantilla solo cuenta en el propio marcado de la página, no en el código que muestra o
guarda como datos: una página que muestra `{% if %}` en un `<pre>` o `<code>` (o en un
`<textarea>`, un comentario, un `<style>` o un `<script>`), o guarda una plantilla de
Underscore en un `<script type="text/template">`, se sigue comprobando en busca de elementos sin cerrar,
y se sigue formateando.

Con el servidor de lenguaje HTML, estas advertencias se suman a los diagnósticos
propios del servidor en la ventana Problemas y en el contador de problemas, con `editora` como
origen. Sin él, se muestran como subrayados ondulados en la página, con el mensaje
al pasar el ratón, pero no en la ventana Problemas.

Las comprobaciones se aplican a los archivos `.html` y `.htm`, no a `.xhtml` ni a las plantillas.
Están activadas de forma predeterminada; desactívalas con **Comprobación del marcado HTML** en Ajustes →
Editor → Edición.

## Archivo relacionado

**Ir: Archivo relacionado** (`nav.relatedFile`) desde una página ofrece primero las hojas de estilos y
los scripts que carga (`<link href>`, `<script src>`), los que existen.
Desde un archivo `.css`, `.js` o `.mjs` ofrece las páginas del proyecto que lo cargan.
Esa dirección lee las páginas indexadas del proyecto, así que necesita el
[índice de símbolos](/docs/code-navigation#go-to-symbol-in-project). Consulta
[Ir a archivo relacionado](/docs/code-navigation#go-to-related-file).

## Formato

**Formatear documento** (`lsp.formatDocument`: `C-c l f` en el mapa de teclado Emacs,
Shift+Alt+F en los mapas de teclado VS Code, CUA y Sublime, Ctrl+Alt+L en el de IntelliJ)
formatea un archivo HTML con o sin el servidor de lenguaje.

**Con el servidor**, se usa su formateador, con los ajustes de la
[tarjeta HTML](/docs/html-language-server#settings--lsp--html):

- El contenido de `<pre>`, `<code>` y `<textarea>` se deja exactamente como está escrito,
  así que los ejemplos de código y el valor predeterminado de un textarea conservan sus espacios. El código de
  `<script>` nunca se reorganiza como HTML; se formatea como JavaScript.
- Editora conserva por sí mismo el salto de línea final, en lugar del servidor: el archivo
  termina con uno cuando su `insert_final_newline` de EditorConfig lo dice; si no, cuando
  el objeto `html` del proyecto establece `format.endWithNewline`; y si no, cuando lo tenía
  antes. Así no aparece ninguna línea en blanco antes de cada `</style>`, y formatear una
  página ya formateada dice *Ya está formateado* y no deja ningún paso de deshacer,
  también con `insert_final_newline = true`.
- El código de un `<script>` recibe el espaciado de JavaScript de VS Code
  (`function f() { return 1 }`), y un `<style>` el formato de CSS de VS Code.
- Las líneas largas se ajustan en el `max_line_length` de EditorConfig del archivo (nunca, con
  `off`); si no, en **Ajustar líneas en la columna** (120 de forma predeterminada).
- La indentación es la propia del archivo: `indent_style` e
  `indent_size` de EditorConfig, o si no, la que el archivo ya usa.

**Formatear selección** formatea solo las líneas seleccionadas. Cuando el servidor agota
el tiempo, se detiene o se niega, la barra de estado dice *Error al formatear: …* con el motivo
en lugar de *Ya está formateado*.

**Sin el servidor** (LSP desactivado, o ningún servidor HTML en marcha), el formateador
propio de Editora pone un elemento de bloque por línea e indenta según el anidamiento, con la
unidad de indentación del archivo.

- Solo los elementos de bloque reciben una línea propia. Todo lo demás se queda en la
  línea de texto en la que está: `<select>`, `<textarea>`, `<svg>`, `<video>`, los elementos
  personalizados, y un comentario dentro de una palabra (`foo<!-- x -->bar`), así que formatear no añade
  espacios a la página que se muestra.
- El contenido de `<pre>` y `<textarea>` se conserva exactamente. El código de un
  `<style>`, o de un `<script>` de JavaScript o JSON, conserva sus propias sangrías
  relativas y se mueve con su etiqueta de apertura, un nivel dentro de ella, y una etiqueta de cierre en
  su propia línea se alinea con la etiqueta de apertura. Cuando una cadena del código ocupa varias
  líneas, solo se mueve la etiqueta de cierre.
- Cualquier otro script, como un `<script type="text/x-template">` que contiene una
  plantilla de Vue o de Underscore, se conserva exactamente como está escrito.
- En una página que usa el flujo de control de Angular, las líneas de un bloque `@if`, `@for`,
  `@switch`, `@case` o `@defer` (y las que siguen a un `} @else {`) se indentan
  un nivel dentro de él, y la `}` que lo termina se alinea con su `@`.
- Se conservan tus saltos de línea alrededor del texto, y hasta una línea en blanco seguida.

Dice *Formateado con el formateador HTML integrado*. Cuando una etiqueta, un comentario,
un script o un `<pre>` quedan abiertos, dice *Sin formatear: una etiqueta, un comentario, un script
o un \<pre\> quedan sin cerrar* y no cambia nada.

**Las páginas de plantilla no se formatean**, ni con el servidor ni sin él: una página `.html`
que usa sintaxis de plantilla (Django, Jinja, Hugo, Handlebars, ERB: `{% %}`,
`<% %>`, `{{#each}}`, `{{ if }}`…) en su propio marcado, como en las
[comprobaciones del marcado](#markup-checks), se deja tal cual con *Sin formatear: esta página
usa sintaxis de plantilla*, ya que un formateador rompería sus etiquetas. En un archivo HTML
Template (Jinja, Twig, ERB…), que ningún servidor lee, Formatear documento dice
*No hay formateador disponible para este archivo*, con LSP activado o desactivado. Los archivos de Handlebars
(`.hbs`) se siguen formateando con el servidor.

## Más sobre HTML

- [Servidor de lenguaje HTML](/docs/html-language-server): cómo instalar el servidor de lenguaje HTML, el autocompletado, la información al pasar el ratón y las comprobaciones que añade, el selector de color, sus ajustes y lo que no hace.
- [Vista previa en vivo de HTML](/docs/html-live-preview): abre una página HTML en tu navegador desde el servidor local de Editora y haz que se recargue mientras escribes, para archivos locales, cifrados y remotos.
