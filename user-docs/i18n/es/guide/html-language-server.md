---
title: "Servidor de lenguaje HTML"
description: "Cómo instalar el servidor de lenguaje HTML, el autocompletado, la información al pasar el ratón y las comprobaciones que añade, el selector de color, sus ajustes y lo que no hace."
source: f42e420f7a7a
---

Forma parte de [HTML](/docs/html).

El servidor HTML es **vscode-html-language-server**, del paquete de npm
**vscode-langservers-extracted**: los servidores de HTML, CSS y JSON
extraídos de VS Code. Una sola instalación trae los tres
(también `vscode-css-language-server` y `vscode-json-language-server`). Es un
programa de Node.js, así que necesita **Node.js**.

Si los servidores de lenguaje están desactivados, el primer archivo HTML (o CSS) que abre una ventana pregunta
**¿Activar la inteligencia de código HTML?**, con **Activar** y **Ahora no**. El
interruptor es **Activar LSP (servidores de lenguaje)** en Ajustes → LSP. Consulta
[Servidores de lenguaje (LSP)](/docs/lsp).

El servidor lee archivos `.html`, `.htm` y `.xhtml`, archivos de Handlebars y
HTML Templates (consulta [Plantillas HTML](#html-templates)). Se ejecuta una vez por raíz del espacio de trabajo: el proyecto, o si no, la
carpeta más cercana con un `package.json` o un `.git` (uno en tu carpeta personal o por encima de ella
no cuenta). Una página suelta de un sitio estático sin ninguno de los dos tiene como raíz la
[raíz de su sitio](/docs/html-live-preview#what-is-served), la misma carpeta que sirve la vista previa en vivo. Qué
casos comparten raíz con la vista previa se explica en
[Qué se sirve](/docs/html-live-preview#what-is-served). Los archivos HTML conservan su servidor hasta 50.000
líneas.

## Instalarlo

**Instalar** en el aviso de un archivo HTML, **Instalar…** en la tarjeta HTML de
Ajustes → LSP, **Instalar…** de Doctor, o **Instalar: Servidor de lenguaje…**
(`install.languageServer`) ejecuta npm para poner **vscode-langservers-extracted
4.10.0** en la carpeta propia de Editora, `plugins/lsp/web` dentro de la
[carpeta de configuración](/docs/configuration), no con `npm install -g`. 4.10.0 es la
versión con la que se prueba Editora, no la más reciente de npm. Solo hacen falta Node.js y npm.
El aviso dice lo que hace Instalar antes de que hagas clic:

> El servidor de lenguaje de HTML no está instalado. Instalar añade
> vscode-langservers-extracted 4.10.0 con npm (necesita Node.js) en la carpeta
> propia de Editora; el mismo paquete trae los servidores de HTML, CSS y JSON.

Cuando hay un Node.js elegido en la tarjeta **Node.js** de **Ajustes → Herramientas de
compilación** y tiene npm al lado, Instalar usa ese npm, así que funciona sin
nada en tu `PATH`; si no, usa el npm de tu `PATH`. Cuando no se encuentra
ninguno, el aviso lo dice antes de que hagas clic: npm *no se ha encontrado ni en el PATH
ni junto al Node.js elegido en Ajustes*, con el consejo de instalar Node.js
o elegir uno en Ajustes.

La instalación también enlaza las bibliotecas de TypeScript que busca el servidor HTML, para que
el JavaScript de una página reciba el DOM y la biblioteca estándar. Una copia instalada
con npm por separado (`npm install -g vscode-langservers-extracted`) no puede cargarlas:
nada se completa tras `document.` y no hay ayuda de parámetros.
Cuando el servidor HTML en uso es una copia así, la primera página HTML que abre una ventana
lo dice en un aviso, una vez:

> Esta copia del servidor de lenguaje de HTML (de una instalación anterior con npm) no
> puede cargar las bibliotecas de TypeScript, así que el JavaScript de \<script\> no completa el DOM ni la
> biblioteca estándar. Actualizar instala la copia propia de Editora, que las
> tiene.

Su **Actualizar** instala la copia de Editora y pasa a ella los servidores en marcha.
El aviso no se muestra cuando el comando de HTML es el tuyo.
La fila de HTML de [Doctor](/docs/doctor) también avisa de una copia así
y ofrece **Actualizar**.

Con los comandos de HTML, CSS y JSON en blanco en Ajustes → LSP, Editora
ejecuta primero su propia copia y luego una de tu `PATH`. Un comando que establezcas siempre
gana; un comando que es solo el texto predeterminado
(`vscode-html-language-server --stdio`) cuenta como en blanco. El servidor se ejecuta con el
Node.js elegido en la tarjeta **Node.js** de **Ajustes → Herramientas de compilación**, o si no, con
`node` de tu `PATH`. El `.nvmrc` o el `.node-version` de un proyecto no lo
cambian, así que un Node.js antiguo fijado para el proyecto no puede romper el servidor.

## Lo que añade el servidor

- **Autocompletado** de elementos, atributos y sus valores, con la documentación
  de MDN de cada elemento junto a la lista como texto con formato y un enlace **MDN
  Reference** que funciona. El CSS de un `<style>` o de `style=""` se completa como en una
  hoja de estilos, y el JavaScript de un `<script>` o de un atributo `on…=""` recibe el DOM
  y la biblioteca estándar: autocompletado tras `document.`, ayuda de parámetros e
  información al pasar el ratón. Con el cierre automático activado, la lista no ofrece la etiqueta de cierre que Editora ya
  ha insertado. **Enter** y **Tab** aceptan el elemento seleccionado mientras se muestra la
  documentación; sus enlaces se abren con un clic. El panel de documentación
  es tan alto como su texto, hasta un límite, así que una descripción larga no se
  corta.
- **Autocompletados en dos pasos.** Aceptar una propiedad CSS abre la lista de sus
  valores, y aceptar una carpeta en un `href` o un `src` abre la lista de sus
  archivos. La segunda lista se queda abierta, como si hubieras pedido el autocompletado
  ahí.
- **Información al pasar el ratón** para elementos, atributos y propiedades CSS, que se abre
  al principio de su texto.
- **Problemas** en los scripts y estilos incrustados (cada uno se puede desactivar, más abajo),
  a los que se suman las [comprobaciones del marcado](/docs/html#markup-checks) de Editora.
- **Muestras de color.** Un color en un `<style>`, un atributo `style=""` o un archivo
  CSS muestra delante un pequeño cuadrado de su color. Los cuadrados se mueven con el
  texto cuando escribes delante de ellos; un cuadrado cuyo color sustituyes desaparece
  hasta que el servidor vuelve a responder. Un cuadrado abre el
  [selector de color](#colour-picker).
- **Estructura** de todos los elementos, como se explica [arriba](/docs/html#folding-and-structure).
- **Formatear documento** y **Formatear selección**, como se explica [arriba](/docs/html#formatting).

## Selector de color

Haz clic en la muestra de un color, o ejecuta **LSP: Elegir color…** (en el menú **Código**)
con el cursor sobre el color o justo después, para cambiarlo:

- Elige el color con los controles deslizantes **Tono**, **Saturación**, **Brillo** y
  **Opacidad**, o escríbelo en el campo hexadecimal (`#f00`, `#ff000080` …).
- **Escribir como** lista las formas en que el servidor de lenguaje escribe ese color. El servidor
  de CSS ofrece `rgb()`, hexadecimal, `hsl()`, `hwb()`, `lab()`, `lch()`, `oklab()` y
  `oklch()`; está seleccionada la forma en que está escrito ahora el color.
- **Enter** escribe la forma seleccionada sobre el color, como un solo paso de deshacer;
  **Escape**, o un clic fuera, cierra sin escribir nada. **Tab** se mueve
  entre el campo hexadecimal, los controles deslizantes y la lista, y **Up** y **Down** en
  el campo hexadecimal recorren la lista.

No se escribe nada si el archivo cambió mientras el selector estaba abierto. Un servidor
que no ofrece ninguna forma para un color te deja igualmente reescribir un color hexadecimal en su
propia forma (`#f00` se queda con tres dígitos cuando el nuevo color cabe).

## Ajustes → LSP → HTML

La tarjeta HTML de Ajustes → LSP tiene el interruptor del servidor, su comando y la línea
**Detectado**, y dos grupos de ajustes propios del servidor:

| Ajuste | Predeterminado | Qué hace |
| --- | --- | --- |
| **Formato (servidor HTML)** | | |
| Ajustar líneas en la columna | 120 | Formatear documento ajusta las líneas más largas que esto; 0 nunca ajusta. Gana el `max_line_length` de EditorConfig del archivo |
| Atributos al formatear | Ajustar solo si la línea es demasiado larga | Cómo se disponen los atributos de un elemento: también *Uno por línea después del primero*, *Uno por línea, alineados con el primero*, *Uno por línea, cada uno en una línea nueva*, *Ajustar si es demasiado larga, alineados con el primero*, *Dejar como están escritos* y *Dejar como están escritos, alineados con el primero* |
| Dejar el contenido tal cual en | `pre`, `code`, `textarea` | Los elementos cuyo contenido Formatear documento deja exactamente como está escrito, separados por comas. El código de `<script>` siempre se formatea como JavaScript, nunca como HTML |
| **Código incrustado (servidor HTML)** | | |
| Revisar los scripts incrustados | Activado | Señala problemas en los elementos `<script>` de un archivo HTML |
| Revisar los estilos incrustados | Activado | Señala problemas en los elementos `<style>` de un archivo HTML |

Las comillas que recibe un atributo tras su `=`, escrito o elegido en el autocompletado,
se establecen en Ajustes → Editor → Edición, con **Comillas tras un = escrito o
completado** junto a **Cierre automático de etiquetas HTML/XML** (consulta [Comillas de atributo](/docs/html#editing-tags)).
Buscar *comillas de atributo* en Ajustes lo encuentra.

Un proyecto puede establecerlos para todos los que lo abren, con un objeto `html` en su
`.editora/settings.json` (consulta
[Configuración](/docs/configuration#inside-a-project)). Usa los nombres de los
ajustes `html.*` de VS Code, sin el prefijo `html.`:

```json
{
  "html": {
    "format": { "wrapAttributes": "force-aligned", "wrapLineLength": 100 },
    "validate": { "scripts": false }
  }
}
```

Las claves con puntos de VS Code también funcionan, dentro del objeto (`"format.wrapAttributes"`)
o en el nivel superior del archivo con el prefijo, como en un `settings.json`
de VS Code:

```json
{
  "html.format.wrapAttributes": "force-aligned",
  "html.validate.scripts": false
}
```

Las claves son un objeto `format` (`wrapLineLength`, `wrapAttributes`,
`contentUnformatted`, `unformatted`, `indentInnerHtml`, `preserveNewLines`,
`maxPreserveNewLines`, `indentHandlebars`, `extraLiners`, `templating`,
`unformattedContentDelimiter`, `endWithNewline`, `wrapAttributesIndentSize`,
`indentScripts`), `validate` (`scripts`, `styles`), `suggest` (`html5`),
`hover` (`documentation`, `references`) y `completion`
(`attributeDefaultValue`). `format.endWithNewline` no se envía al servidor:
es la elección propia de Editora sobre el salto de línea final cuando el EditorConfig del archivo no dice
nada (consulta [Formato](/docs/html#formatting)). Una clave que el proyecto omite conserva tu
propio ajuste.

Los ajustes `html` del proyecto se aplican en cuanto su ventana abre una página,
incluida la primera, así que Formatear documento los usa desde el principio.

Una clave que Editora no usa, o un valor del tipo equivocado, se ignora, y la
barra de estado la nombra una vez, en cuanto la ventana abre una página, aquí para una
clave mal escrita: *No se usan de
.editora/settings.json (html): format.wrapAtributes*. Eso incluye
`customData` y `dataPaths`, que no son compatibles, y `autoClosingTags`,
que siempre sigue el interruptor **Cierre automático de etiquetas HTML/XML** propio de Editora.

Nada del objeto ejecuta un programa, así que también se aplica en carpetas que no son de confianza.
Se aplica
solo a los archivos propios del proyecto: una página de otra carpeta abierta en la misma
ventana conserva tus ajustes. El `max_line_length` y el
`insert_final_newline` de EditorConfig de un archivo siguen ganando.

## Plantillas HTML

Una HTML Template (Jinja, Django, Twig, Nunjucks, Liquid, Mustache, ERB, EJS,
EEx y HEEx; consulta [HTML](/docs/html)) llega al servidor como HTML, con sus
etiquetas de plantilla en blanco y cada carácter en su sitio:

- Una etiqueta que pone un valor en la página (`{{ user.name }}`, `{{{ html }}}`,
  `<%= @title %>`, `<%- raw %>`) se convierte en una palabra de guiones bajos. Dentro de
  `<script>` y `<style>` el código que la rodea se sigue analizando, así que
  `var count = {{ items|length }};` no se señala como error, y
  `class="{{ cls }}"` sigue siendo el valor de un atributo.
- Una sentencia o un comentario (`{% for %}`, `{# note #}`, `<% if %>`,
  `<%# note %>`, `{{#each}}`, `{{! note }}`) se convierte en espacios.

Así, el HTML que rodea el código de plantilla funciona como en una página:
- autocompletado de elementos y atributos, incluso dentro de un `{% for %}` o un
  `<% if %>`;
- información al pasar el ratón;
- los pares de elementos que **Renombrar etiqueta** edita a la vez;
- el esquema en Estructura;
- los enlaces y los colores;
- las comprobaciones del servidor sobre el `<script>` y el `<style>` de la página.

El lenguaje de plantillas en sí no se entiende. No hay autocompletado de
variables ni filtros de plantilla, y un elemento abierto en una rama de `{% if %}`
y cerrado en otra se lee como dos elementos separados.

**El servidor nunca formatea las plantillas.** Solo ve el texto en blanco,
así que formatear sustituiría el código de plantilla por espacios. **Formatear documento**
y el formato al guardar dejan una plantilla tal como está.

## Lo que no hace

- **Sin validación del marcado.** El servidor no señala elementos ni
  atributos desconocidos, anidamientos incorrectos ni anclas rotas; sus únicos problemas vienen del
  `<style>` y el `<script>` incrustados. Las propias
  [comprobaciones del marcado](/docs/html#markup-checks) de Editora cubren los elementos sin cerrar, las etiquetas de cierre sueltas y
  los archivos locales que faltan.
- **Sin Emmet del servidor.** Editora expande él mismo las abreviaturas de Emmet; consulta
  [Emmet](/docs/html#emmet).
- **Sin formato de HTML Templates.** Consulta [Plantillas HTML](#html-templates).
