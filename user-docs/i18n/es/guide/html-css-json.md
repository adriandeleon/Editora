---
title: "CSS & JSON"
description: "Los servidores de lenguaje de CSS y JSON de vscode-langservers-extracted, que se instalan con el servidor HTML."
source: 51881141a9f8
---

Los archivos CSS y JSON obtienen la inteligencia de código de los servidores de lenguaje de CSS y
JSON. HTML, su servidor de lenguaje y su vista previa en vivo están en la página
[HTML](/docs/html).

## Servidores de lenguaje

Los archivos CSS y JSON usan **vscode-css-language-server** y
**vscode-json-language-server**, dos de los servidores extraídos de VS Code y
publicados juntos, con el servidor HTML, en el paquete de npm
**vscode-langservers-extracted**. Son programas de Node.js, así que necesitan
**Node.js**. Si los servidores de lenguaje están desactivados, el primer archivo CSS que abre una ventana
pregunta **¿Activar la inteligencia de código CSS?**, con **Activar** y **Ahora no**, como
la [oferta de Python](/docs/python#language-server).

Una sola instalación trae los servidores de CSS, JSON y HTML. **Instalar** en el aviso,
**Instalar…** en la tarjeta CSS, JSON o HTML de Ajustes → LSP, **Instalar…** de Doctor
o **Instalar: Servidor de lenguaje…** pone vscode-langservers-extracted
**4.10.0** en la carpeta propia de Editora; dónde va, qué npm y qué Node.js
usa, y cómo se actualiza una copia más antigua se explica en
[Instalarlo](/docs/html-language-server#installing-it) en la página de HTML. Los servidores de CSS y
JSON se ejecutan con el mismo Node.js que el servidor HTML: el elegido en la
tarjeta **Node.js** de **Ajustes → Herramientas de compilación**, o si no, `node` de tu `PATH`,
nunca el `.nvmrc` de un proyecto.

El servidor de CSS dibuja una pequeña muestra antes de cada color. Haz clic en la muestra, o
ejecuta **LSP: Elegir color…** con el cursor sobre el color, para elegir otro; consulta
[Selector de color](/docs/html-language-server#colour-picker) en la página de HTML.

**JSON con comentarios.** Estos archivos admiten comentarios y comas finales:
`tsconfig.json` y `jsconfig.json` (y sus variantes `tsconfig.*.json`),
`.eslintrc`, `.eslintrc.json`, `.babelrc`, `.babelrc.json`, `.swcrc`,
`deno.json`, `bun.lock`, cualquier archivo `.json` de una carpeta `.vscode`, y los archivos `*.jsonc`
y `*.code-workspace`. Los demás archivos `.json` son JSON estricto.

**package.json y tsconfig.json** se comprueban y completan con esquemas
incluidos en Editora, así que funcionan sin conexión. El servidor de JSON señala una opción
del compilador mal escrita como `"strictt"`, un valor incorrecto como `"type": "modul"`,
o unos `"scripts"` que no son un objeto, y completa y explica las claves y los
valores dentro de `compilerOptions`. El esquema de tsconfig cubre `tsconfig.json`,
`tsconfig.*.json`, `tsconfig-*.json`, `jsconfig.json` y `jsconfig.*.json`.
Las claves de nivel superior desconocidas en `package.json` se permiten, ya que las herramientas añaden las suyas.

![widget.css en el editor y la ventana de herramientas Estructura con sus reglas y sus líneas: :root, body, .widget, .count, .count.negative y .buttons button](/screenshots/docs/lang-css.png "Las reglas de una hoja de estilos en la ventana de herramientas Estructura.")
