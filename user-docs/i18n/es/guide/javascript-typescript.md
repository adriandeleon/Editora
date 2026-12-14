---
title: "JavaScript & TypeScript"
description: "El servidor de TypeScript, ESLint y el formato, ejecutar scripts de Node.js y Deno, pruebas de Jest, Vitest, Deno y node:test, y depurar código de Node.js, Deno y del navegador."
source: 4a2036cf0015
---

JavaScript y TypeScript obtienen la inteligencia de código de `typescript-language-server`, se ejecutan con Node.js (o Deno) desde el margen, ejecutan pruebas con Jest, Vitest, Deno o `node --test`, y se depuran con js-debug de VS Code, en Node.js o en un navegador. Lo que comparten todos los lenguajes está en las páginas [Servidores de lenguaje (LSP)](/docs/lsp), [Ejecutar programas](/docs/run-debug) y [Depuración](/docs/debugging); esta página trata lo que es propio de JavaScript y TypeScript.

## Servidor de lenguaje

Los archivos JavaScript y TypeScript usan **typescript-language-server**, que ejecuta
el propio `tsserver` de TypeScript. **Instalar…** en su tarjeta (o *Instalar: Soporte del lenguaje
TypeScript / JavaScript (Node.js)*, `install.jsSupport`) instala
typescript-language-server **5.3.0** y TypeScript **5.9.3** con npm en
`plugins/lsp/typescript` dentro de la carpeta de configuración de Editora. No se instala nada
de forma global, así que tu propio `tsc` se queda como está. Con el comando del servidor
en blanco, Editora ejecuta esa copia. El servidor se ejecuta con el mismo Node.js que
[Ejecutar](#running).

**Por qué TypeScript 5.9.** TypeScript 6 deja fuera los paquetes `@types`
instalados, como `@types/node`, salvo que un tsconfig los nombre. El código de Node.js
muestra entonces errores falsos como *Cannot find name 'process'*, y el JavaScript
simple no recibe tipos para las API de Node. TypeScript 7 es un compilador nuevo
escrito en Go y no tiene `tsserver`, así que typescript-language-server no puede ejecutarse
con él. TypeScript 5.9 no tiene ninguno de los dos problemas.

**Qué TypeScript se ejecuta**, en este orden:

1. El propio `node_modules/typescript` de la carpeta, en una
   [carpeta de confianza](/docs/trusted-folders).
2. El TypeScript 5.9.3 propio de Editora, cuando está instalado, incluso para un servidor
   que instalaste tú o un comando que estableciste.
3. El TypeScript instalado junto al servidor.

La línea **TypeScript** de la tarjeta muestra el que está en uso, como *el propio de Editora,
…*. Mientras hay un archivo JavaScript o TypeScript activo, el segmento LSP de la barra de estado
también lo nombra, por ejemplo **LSP: TypeScript 5.9.3**.

Cuando el único TypeScript que se encuentra es el 6 o posterior, la línea TypeScript de la tarjeta y
[Doctor](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors)
avisan de ello: *TypeScript 6.0.3: deja fuera los paquetes @types*, o *TypeScript
7.0.2 no tiene tsserver*. Sin ningún TypeScript que tenga `tsserver` (solo un
TypeScript 7, o ninguno), Editora no arranca el servidor. La barra de estado
lo dice, con la solución primero: *Instala TypeScript 5.9 (Ajustes → LSP): TypeScript
7.0.2 no tiene tsserver*. El aviso de instalación del archivo ofrece **Instalar**, que añade
el TypeScript 5.9.3 propio de Editora y typescript-language-server 5.3.0 a su propia
carpeta con npm; tu propio TypeScript no cambia. **Ahora no** en el aviso
y el interruptor de las ofertas de instalación funcionan como con un servidor que falta. Editora
no vuelve a intentarlo cada vez que abres otra pestaña.

**El TypeScript propio de una carpeta solo se ejecuta cuando confías en la carpeta.** Muchos proyectos
tienen su propio `node_modules/typescript`. Es código de la carpeta, así que
Editora solo lo usa en una carpeta de confianza, y la pregunta de confianza lo menciona
(consulta [la pregunta](#a-folders-own-typescript-and-the-trust-prompt)). Hasta entonces,
se usa el TypeScript propio de Editora, o si no, el que está junto al servidor. Cuando el
TypeScript propio de la carpeta tiene otra versión principal distinta de la que se ejecuta, la
barra de estado lo dice una vez, cuando el servidor está listo: *Esta carpeta tiene TypeScript
5.4.5, pero Editora ejecuta aquí 5.9.3 hasta que se confíe en la carpeta*, ya que los resultados
pueden diferir del propio `tsc` de la carpeta. Cuando la copia propia de la carpeta es la única,
el servidor espera hasta que ejecutes *Proyecto: Confiar en los ajustes de este proyecto*
(`lsp.trustProjectSettings`). Sin un proyecto, la barra de estado dice que solo
se puede confiar en un proyecto, y remite a **Instalar…**. En un host remoto, el
servidor sigue eligiendo su TypeScript por sí mismo.

**Las definiciones de tipos no se descargan.** Si se le deja, el servidor descarga
paquetes `@types` del registro de npm para las bibliotecas que usa tu JavaScript.
Editora lo desactiva. Para activarlo, usa **Descargar definiciones de tipos
automáticamente** en la tarjeta TypeScript / JavaScript de **Ajustes → LSP**. Cuando
una carpeta no tiene tipos de Node.js, la barra de estado sugiere
`npm install --save-dev @types/node`, para que la información al pasar el ratón y el autocompletado conozcan las API de Node.
La sugerencia sustituye la línea de servidor listo y se queda en la barra de estado.

**Lo que añade:**

- **Organizar importaciones** (`lsp.organizeImports`) ordena las importaciones y quita
  las que no se usan. En una línea con un problema, el menú de acciones de código también ofrece
  **Fix all**, **Add all missing imports** y **Remove unused**, y las correcciones
  rápidas siguen la indentación propia del archivo.
- **Las importaciones siguen a los archivos movidos.** Mover o renombrar un archivo `.ts` o `.js` en
  el árbol de Proyecto actualiza las importaciones que lo nombran, en archivos abiertos y cerrados,
  y los guarda. Una carpeta renombrada hace lo mismo, salvo que la sirva un servidor
  de Java.
- **Detalles del autocompletado**: el panel de documentación junto a un autocompletado muestra
  la firma, como los parámetros del método o de dónde viene una importación
  automática.
- **Sugerencias en línea** para nombres de parámetros, tipos de retorno y valores de enum, cuando
  las [sugerencias en línea](/docs/lsp-navigation#reading-the-code) están activadas.
- **Lentes de código**: un recuento de referencias en cada función, cuando las lentes de código
  están activadas.
- **Etiquetas JSX emparejadas**: en archivos JSX y TSX, renombrar `<div>` renombra su
  `</div>` mientras escribes, y al revés; escribir dentro de `<>` también nombra el
  `</>` del fragmento. El servidor dice qué etiquetas forman pareja, un momento después de que el
  cursor se detenga en un nombre de etiqueta. **Renombrar automáticamente la etiqueta HTML/XML emparejada**
  (Ajustes → Editor → Edición) lo desactiva, como hace para
  [HTML](/docs/html).

Un `tsserver` que muere reinicia el servidor, dentro del
[límite de caídas](/docs/lsp#while-the-server-works), y la barra de estado dice que se detuvo
de forma inesperada. Los archivos JavaScript y TypeScript conservan su servidor hasta
**50.000 líneas**, aunque el límite **Desactivar el servidor de lenguaje por encima de** sea menor.

**Un proyecto demasiado grande para la memoria del servidor.** `tsserver` se ejecuta en
Node.js, que le da un heap de 4 GB de forma predeterminada; un programa muy grande (el propio
repositorio de VS Code, 12.000 archivos en un solo `tsconfig.json`) necesita más. Cuando se
queda sin memoria, el servidor no se reinicia para chocar contra el mismo muro: la barra de
estado dice que TypeScript se quedó sin memoria en *proyecto* (heap de 4 GB), las pestañas del
proyecto pierden sus diagnósticos y Editora ofrece duplicar la memoria y reiniciar el servidor,
hasta la mitad de la memoria de tu equipo. **Ajustes → LSP → TypeScript → Memoria del servidor
de TypeScript (MB)** la fija tú mismo, para todos los proyectos (0 mantiene el valor
predeterminado de Node). En un proyecto grande (2.000 archivos TypeScript y JavaScript o más,
sin contar `node_modules`, `dist` y `out`), un servidor con más memoria de la predeterminada
cuenta como uno de los
[servidores grandes que se turnan](/docs/lsp#workspace-roots-and-lifetime), en proporción a su
tamaño: con 8 GB puede esperar a que antes se detenga un servidor de Java. Un proyecto más
pequeño nunca llena esa memoria, así que su servidor arranca enseguida.

**Raíces del espacio de trabajo.** Sin un proyecto abierto, la raíz del servidor de un archivo es la
carpeta más cercana con un `tsconfig.json` o un `jsconfig.json`, luego una con un
`package.json`, y luego el repositorio Git. Un monorepo sigue teniendo **un solo servidor**:
la raíz se amplía a la carpeta más externa por encima que sea la raíz de un espacio de trabajo, una
con un `package.json` que lista `"workspaces"`, un `pnpm-workspace.yaml`, o un
`tsconfig.json` con `"references"`. Nunca se amplía a tu carpeta personal ni por
encima, ni nunca fuera de un proyecto abierto. Los scripts sin ninguno de estos por encima
comparten un solo servidor, estén donde estén, en lugar de arrancar uno cada uno.

![main.ts con el cursor sobre checkout y la tarjeta de información del servidor de TypeScript: (alias) checkout(shelf: readonly Item[], limit: number): Receipt, importado de ./shelf.ts; la barra de estado muestra LSP: TypeScript 6.0.3](/screenshots/docs/ts-hover.png "La información al pasar el ratón del servidor de TypeScript sobre una función importada.")

### El TypeScript propio de una carpeta y la pregunta de confianza

Cuando una carpeta no trae nada en lo que confiar salvo su propio TypeScript, la pregunta de confianza
pregunta solo por eso: **¿Ejecutar el TypeScript propio de la carpeta *nombre*?** Dice que,
una vez que confíes, las funciones de JavaScript y TypeScript ejecutan esa copia en lugar de la
de Editora, y que su código se ejecuta con tus privilegios. Cada copia aparece en
una línea, por ejemplo *TypeScript 5.9.3 en node_modules/typescript, ejecutado por el
servidor de TypeScript / JavaScript*. Cuando la carpeta también tiene un
`.editora/settings.json` con ajustes en los que confiar, la pregunta es la habitual
**¿Usar los ajustes de la carpeta *nombre*?**, con las líneas de TypeScript en su
lista.

El servidor de Astro también carga un TypeScript. Su línea (*… cargado por el servidor
de Astro*) solo aparece cuando la carpeta tiene un `astro.config.*` o hay un archivo `.astro`
abierto. La confianza se recuerda para la carpeta y las carpetas que contiene;
retírala en Ajustes → Avanzado, en Carpetas de confianza.

### ESLint

El propio **ESLint** de un proyecto revisa los archivos JavaScript y TypeScript (`.js`,
`.jsx`, `.mjs`, `.cjs`, `.ts`, `.tsx`, `.mts` y `.cts`) cuando el proyecto tiene una configuración de ESLint
(`eslint.config.*`, un archivo `.eslintrc*`, o una clave `eslintConfig`
en `package.json`) y ESLint instalado en `node_modules`. Revisa un
archivo cuando se muestra su pestaña, 2 s después de que dejes de escribir, y al guardar. Sus
problemas se suman a los del servidor de TypeScript en los subrayados ondulados, el contador de problemas y
la ventana Problemas, con **eslint** como origen. ESLint se ejecuta desde la carpeta de su
configuración, con el Node.js del proyecto, y solo desde el `node_modules`
del proyecto: nunca se usa una copia global ni del `PATH`.

- **Acciones de código** lista las correcciones y sugerencias de cada problema, como *Corregir
  este problema de no-var*, y *Corregir todos los problemas de ESLint corregibles automáticamente*. Se muestran
  mientras el servidor de TypeScript está en marcha; la bombilla no se enciende en una línea
  que solo tiene problemas de ESLint.
- **ESLint: Corregir todos los problemas** (`eslint.fixAll`) aplica todas las correcciones automáticas
  al archivo activo. La barra de estado dice cuántos problemas quedan. Una corrección
  de una revisión anterior a tu última edición se rechaza con *El archivo cambió
  desde que ESLint lo revisó*; vuelve a intentarlo un momento después.

ESLint carga la configuración y los plugins del proyecto, que son código, así que
solo se ejecuta en una [carpeta de confianza](/docs/trusted-folders). En una
que no es de confianza, el primer archivo JavaScript o TypeScript del proyecto lo dice
una vez por ventana, con **Confiar en la carpeta** y **Ahora no**. Un proyecto con una
configuración pero sin ESLint instalado no dice nada; la fila **ESLint** de Doctor
dice *hay configuración de ESLint, pero ESLint no está instalado*.

Los problemas de ESLint solo se muestran mientras **Activar LSP (servidores de lenguaje)** está activado.
**ESLint: Corregir todos los problemas**, las correcciones al guardar y Prettier o Biome funcionan con él
desactivado. Para detener ESLint, desactiva **Revisar con ESLint** (consulta
[los ajustes](#eslint-and-formatting-settings)).

### Formatear JavaScript y TypeScript

**Formatear documento** (`lsp.formatDocument`) en un archivo JavaScript o TypeScript
usa el ajuste **Formateador**:

- **Automático** (el predeterminado): el **Prettier** del proyecto cuando el proyecto lo
  usa (un archivo de configuración de Prettier, una clave `prettier` en `package.json`, o
  Prettier entre sus dependencias) y lo tiene instalado; si no, su **Biome**
  cuando tiene un `biome.json` o un `biome.jsonc` y Biome instalado; y si no, el
  servidor de TypeScript.
- **Prettier** o **Biome**: esa herramienta, cuando está instalada en el proyecto,
  diga lo que diga la configuración.
- **Servidor de TypeScript**: siempre el servidor.

Prettier y Biome se ejecutan desde el `node_modules` del proyecto con el Node.js
del proyecto, y solo en una carpeta de confianza. Con **Automático**, una carpeta que no es de confianza
o una herramienta que falta dejan el archivo al servidor. Con **Prettier** o
**Biome**, una herramienta que no puede ejecutarse muestra el motivo en la barra de estado y deja el
texto como está. El resultado es una sola edición que se puede deshacer, y la barra de estado nombra la
herramienta, por ejemplo *Formateado con Prettier*. Cuando la herramienta falla, la barra
de estado muestra su primera línea de error y el texto se queda como estaba.

Con una selección, Formatear documento le pasa a Prettier el rango de la selección. Biome,
o ninguna herramienta, deja el rango al servidor.

### Acciones al guardar

Tres interruptores ordenan un archivo JavaScript o TypeScript después de guardarlo, en este
orden: **Organizar importaciones al guardar**, **Aplicar correcciones de ESLint al guardar** y
**Formatear al guardar**. Se ejecutan tras un guardado explícito, nunca tras el guardado automático.
Cuando cambian el archivo, Editora lo vuelve a guardar, y un solo deshacer revierte todos
sus cambios. Un paso se omite cuando escribes en el archivo mientras se ejecuta.
Organizar importaciones necesita el servidor de TypeScript. Los tres están desactivados de forma predeterminada.

### Ajustes de ESLint y formato

El grupo **ESLint y formato** de la tarjeta TypeScript / JavaScript de
**Ajustes → LSP** contiene:

| Ajuste | Valores | Predeterminado |
|---|---|---|
| **Revisar con ESLint** | Activado · Desactivado | Activado |
| **Formateador** | Automático · Prettier · Biome · Servidor de TypeScript | Automático |
| **Organizar importaciones al guardar** | Activado · Desactivado | Desactivado |
| **Aplicar correcciones de ESLint al guardar** | Activado · Desactivado | Desactivado |
| **Formatear al guardar** | Activado · Desactivado | Desactivado |

Se aplican a todas las ventanas a la vez.

## Ejecutar

<a id="running-nodejs-scripts"></a>Un archivo `.js`, `.mjs`, `.cjs`, `.ts`, `.mts` o `.cts` se ejecuta con Node.js, y
también un script cuyo shebang nombra `node`. Un archivo de declaración de tipos (`.d.ts`)
no tiene código, así que no recibe ▶. Los archivos JSX y TSX necesitan un empaquetador, así que Ejecutar no
los arranca.

**Qué Node.js se ejecuta.** Ejecutar, las configuraciones de ejecución, Depurar, los scripts de npm y el
servidor de lenguaje de TypeScript usan todos el mismo Node.js. Gana el primero de estos:

1. el campo **Node.js** de una configuración de ejecución;
2. la versión que nombra un archivo `.nvmrc` o `.node-version`, cuando nvm tiene esa
   versión instalada. El archivo se busca desde la carpeta del script hasta la
   raíz del proyecto, así que el `.nvmrc` raíz de un monorepo cuenta para cada uno de sus paquetes
   (sin un proyecto abierto, la búsqueda se detiene en la carpeta del paquete). Las versiones de nvm
   se buscan en `$NVM_DIR` (o `$XDG_CONFIG_HOME/nvm`), y luego en
   `~/.nvm`. Una versión como
   `20` o `20.11` elige la instalación coincidente más reciente; un alias como `lts/*`
   no se sigue;
3. el campo **Node.js** de la tarjeta **Node.js** de **Ajustes → Herramientas de
   compilación**;
4. `node` de tu `PATH` (el `PATH` del shell de inicio de sesión, así que cuenta el predeterminado de nvm, fnm
   o Volta).

Cuando un `.nvmrc` pide una versión que nvm no tiene, la ejecución sigue con
el siguiente Node.js de la lista, y la consola de Ejecutar lo dice primero, por ejemplo
*.nvmrc pide Node.js 18, que nvm no tiene: se usa en su lugar el ajuste Node.js*.

En un host remoto, en WSL o en un contenedor, Ejecutar, el ▶ de un archivo de prueba y Depurar
eligen en el mismo orden, con las respuestas de ese host. El `.nvmrc` o el
`.node-version` se lee en el host, desde la carpeta del script hasta el proyecto
(o la carpeta del paquete, sin proyecto). La versión viene del nvm del host
(`$NVM_DIR`, si no `$XDG_CONFIG_HOME/nvm`, y luego `~/.nvm` allí). El paso 3 es
el **Node.js** establecido para ese host en Ajustes → Remoto → Este host, y el paso 4
el `node` del host. Una versión que el nvm del host no tiene, o un alias como
`lts/*`, recurre a esos dos, y la consola de Ejecutar lo dice.

Los demás servidores de lenguaje de npm de Editora (HTML, CSS, JSON, YAML, Bash, Pyright…)
se saltan el paso 2: se ejecutan con el ajuste **Node.js**, o si no, con `node` de tu `PATH`, así que
un Node.js antiguo que fija un proyecto no puede romperlos.

La información emergente del chip de entorno de ejecución de la ventana Ejecutar termina con el origen de ese Node.js,
como *Elegido por: .nvmrc, con nvm*, también en un host.
[Doctor](/docs/doctor) tiene una fila **Node.js** que nombra el
Node.js en uso y por qué se eligió, por ejemplo *ajuste Node.js* o
*.nvmrc, con nvm*.

**Dónde se ejecuta.** Un script se ejecuta en la carpeta de su paquete: la carpeta más cercana por encima
de él con un `package.json`, nunca una dentro de `node_modules` y nunca tu carpeta
personal. Sin un `package.json`, se ejecuta en la propia carpeta del script.

**Cómo se ejecuta.** Editora añade `--enable-source-maps`, para que una traza de pila de
código compilado nombre el código fuente original, y establece `FORCE_COLOR=1`, para que la consola
de Ejecutar muestre los colores del programa (salvo que establezcas `NO_COLOR`). Un shebang de `node`
conserva sus opciones, como `#!/usr/bin/env -S node --no-warnings`, pero
se ejecuta con el Node.js elegido arriba. Un shebang que nombra `deno`, `bun`, `tsx`
o `ts-node` se ejecuta con ese programa, tal como está escrito.

**TypeScript** se ejecuta de la primera forma que funcione para el archivo:

1. **El tsx del proyecto.** Cuando `node_modules/tsx` está en la carpeta del archivo o en una
   carpeta por encima (hasta la raíz del proyecto), Node.js ejecuta el archivo con
   `--import tsx`. Sigue siendo el Node.js elegido arriba, con sus opciones.
2. **El archivo compilado.** Cuando el `tsconfig.json` más cercano tiene un `outDir` y
   el archivo al que compila existe (`src/index.ts` → `dist/index.js`), se ejecuta ese archivo,
   con mapas de código fuente. La primera línea de la consola lo dice: *Ejecutando el archivo
   compilado dist/index.js (generado a partir de src/index.ts)*. Cuando el archivo compilado es
   más antiguo que su código fuente, la línea dice que vuelvas a compilar para ejecutar tus últimos
   cambios.
3. **Node.js simple** 22.18 o posterior, que elimina los tipos por sí mismo. Con un
   Node.js más antiguo, Ejecutar dice que el archivo necesita 22.18 o posterior (o tsx) en lugar
   de mostrar un error de sintaxis. Node.js simple no puede asociar una importación de `./greet.js`
   a `greet.ts`, que es como un proyecto `"module": "NodeNext"` escribe sus
   importaciones; cuando esa importación falla, tras el error aparece una sugerencia: añade tsx al
   proyecto (`npm install -D tsx`), o compílalo para que Ejecutar use el archivo compilado.

El ▶ de un archivo de prueba de TypeScript sigue el mismo camino.

**Archivos de prueba.** El ▶ de un archivo de prueba ejecuta sus pruebas, con Jest, Vitest, Deno
o `node --test`; consulta [Pruebas](#tests).

**Proyectos de Deno.** Un archivo cuyo archivo de proyecto más cercano por encima es un `deno.json`
o un `deno.jsonc` (antes que cualquier `package.json`) se ejecuta con Deno, como
`deno run --allow-all`, desde la carpeta de ese `deno.json`. Se permiten todos los permisos
porque la consola de Ejecutar no puede responder a las preguntas de permisos de Deno. Un
shebang que nombra un programa, o un Node.js establecido en una configuración de ejecución, sigue
ganando. Editora encuentra `deno` en tu `PATH`, si no en `$DENO_INSTALL/bin`, y si no en
`~/.deno/bin`; sin él, Ejecutar dice que el archivo está en un proyecto de Deno y que
instales Deno desde deno.com.

Mientras el programa se ejecuta, la ventana Ejecutar nombra su entorno de ejecución, como
**Node.js 24.18.1** (consulta
[Con qué entorno de ejecución se ejecuta un programa](/docs/run-debug#which-runtime-a-program-runs-under)).

## Pruebas

Un archivo de prueba es un archivo `*.test.*` o `*.spec.*`, o cualquier script bajo una carpeta `test/`,
`tests/` o `__tests__/`. Su ▶ y Ejecutar archivo ejecutan sus pruebas con el
ejecutor propio del paquete, y **Ejecutar prueba en el cursor** (`test.runAtCaret`) ejecuta solo
la prueba o el bloque `describe` en el que está el cursor. La prueba del cursor se encuentra
a partir de las llamadas `describe`, `context`, `suite`, `it` y `test` que la rodean (con
`.only`, `.skip`, `.each` y similares); cuando un nombre del camino no es una cadena
simple, como una plantilla con `${…}`, se ejecuta el archivo entero. Los resultados llenan
[Resultados de pruebas](/docs/test-runner), y **Reejecutar pruebas fallidas** y
**Reejecutar esta prueba** los vuelven a ejecutar con el filtro propio del ejecutor.

**Jest y Vitest.** Un paquete usa Vitest cuando tiene un archivo `vitest.config.*`
o lista `vitest` entre sus dependencias; si no, Jest cuando tiene un archivo
`jest.config.*`, una dependencia `jest` o `jest-cli`, o una clave `"jest"` en
su `package.json`. El ejecutor debe estar instalado en `node_modules` (en el
paquete o en una carpeta por encima, como en un espacio de trabajo); antes de `npm install`, el
archivo se ejecuta con `node --test`. Editora ejecuta el script propio del ejecutor con el
Node.js elegido [como para Ejecutar](#running), desde la carpeta del paquete:
Jest con `--runInBand`, Vitest con `vitest run`, que se ejecuta una vez en lugar de
quedarse vigilando. La prueba del cursor se pasa por su nombre (`-t`).

**Deno.** Un archivo de prueba de un [proyecto de Deno](#running) (`test.ts`,
`*_test.ts`, `*.test.ts` y similares) se ejecuta con `deno test --allow-all`; la
prueba del cursor se ejecuta sola con `--filter`. Una llamada `Deno.test(…)` de nivel superior o una
llamada `describe`, `it` o `test` es la prueba del cursor, ya que el filtro de Deno
solo coincide con pruebas de nivel superior.

**node:test.** Sin ninguno de los dos ejecutores, un archivo de prueba se ejecuta con `node --test`.
La consola de Ejecutar muestra el informe legible propio de node, mientras que Resultados de pruebas lee un
informe TAP de la misma ejecución. Un archivo de prueba que no se carga, por ejemplo por un
módulo que falta, es una fila fallida con el nombre del archivo, con el error y su
pila. Una prueba omitida o pendiente (todo) aparece como omitida con su propio nombre, con o
sin motivo. Reejecutar pruebas fallidas en un archivo que no se cargó vuelve a ejecutar el archivo
entero.

## Depuración

**Depurar** en un archivo JavaScript o TypeScript (`.js`, `.mjs`, `.cjs`, `.ts`,
`.mts`, `.cts`, o un script con shebang de `node`) lo ejecuta con vscode-js-debug,
arrancado exactamente como lo arranca Ejecutar: el mismo Node.js, las mismas opciones, el mismo entorno y la misma
carpeta, y para TypeScript el tsx del proyecto o el archivo compilado (consulta
[Scripts de Node.js](#running)). Ese Node.js se elige como se describe en
[Qué Node.js se ejecuta](#running): el propio de una configuración, luego el
`.nvmrc` o el `.node-version` de un proyecto, luego la tarjeta **Node.js** de **Ajustes → Herramientas
de compilación**, y luego `node` de tu `PATH`. La primera línea de la consola de Depurar es el comando que se ejecuta. Cuando
es un archivo compilado más antiguo que su código fuente, una línea roja lo dice: compila el proyecto
antes para depurar tus últimos cambios. La tarjeta **JavaScript** de **Ajustes →
Depuración** tiene un enlace a la tarjeta Node.js, y su línea **Detectado** nombra la
versión de vscode-js-debug y el Node.js con el que se ejecuta, como *encontrado (1.117.0 ·
Node.js v24.18.1)*.

- Los archivos **TypeScript** sin tsx ni archivo compilado se depuran con Node.js simple
  22.18 o posterior. Con un Node.js más antiguo, Depurar lo dice. En un proyecto
  que compila su TypeScript, un punto de interrupción en un código fuente `.ts` se detiene ahí cuando
  se ejecuta el JavaScript compilado, a través de sus mapas de código fuente.
- Los archivos **JSX y TSX** no los puede ejecutar Node.js. Depura en su lugar el JavaScript
  compilado; un punto de interrupción en el archivo `.jsx` o `.tsx` se sigue deteniendo ahí a través de
  su mapa de código fuente.
- **Salida y entrada.** Toda la salida llega a la consola de Depurar en el orden en que el
  programa la escribió, con sus colores, incluidos `process.stdout.write` y las preguntas
  de `readline`. La salida a stderr no se muestra en rojo, porque comparte
  el flujo de stdout para mantener ese orden. El programa puede leer las líneas que escribas ahí
  (consulta
  [Entrada del programa en la consola de depuración](/docs/debugging#program-input-in-the-debug-console)).
- Los módulos propios de Node.js se omiten, así que Entrar no entra en ellos. En la
  pila de llamadas, los marcos propios de Node.js se pliegan en una fila, como *… 7 marcos de
  código del entorno o de bibliotecas (haz clic para verlos)*; haz clic en ella para verlos.
- El código ejecutado con `eval` se abre en solo lectura donde se detiene, y admite
  puntos de interrupción durante la sesión (consulta [Código sin archivo](/docs/debugging-threads#code-without-a-file)).
  **Depurar: Fuentes cargadas…** lista los scripts del programa
  ([Fuentes y módulos cargados](/docs/debugging-threads#loaded-sources-and-modules)).
- Los [puntos de interrupción lambda](/docs/debugging-breakpoints#lambda-breakpoints) se detienen dentro de funciones flecha y
  expresiones de función cada vez que se ejecutan.
- Todos los puntos de interrupción se colocan antes de que el programa empiece a ejecutarse, así que uno en las
  primeras líneas del programa, o en una función a la que llama enseguida, también se detiene en la
  primera ejecución.
- Una condición de punto de interrupción que no es JavaScript válido marca el punto de interrupción como
  rechazado, y la consola dice por qué, una vez.
- Los procesos hijos y los hilos de worker muestran todos sus hilos. La línea de estado
  nombra el archivo en el que se detuvo un hilo, como *Suspendido en worker.js —
  parent.js*.
- **Depurar prueba en el cursor** (`test.debugAtCaret`) ejecuta la prueba del cursor
  con el ejecutor del paquete (consulta [Pruebas](#tests)) y se detiene en sus
  puntos de interrupción: Jest en un solo proceso (`--runInBand`), Vitest con sus workers
  conectados a medida que arrancan, o `node --test` con un patrón de nombre.
- **Deno.** Depurar en un archivo de un [proyecto de Deno](#running) lo ejecuta con
  `deno run` (`deno test` para una prueba, o Depurar prueba en el cursor) con
  `--inspect-wait`, y vscode-js-debug se conecta a él.
- Las [configuraciones de ejecución](/docs/run-debug#run-configurations) de **script de Node.js** y de **script de npm**
  se pueden depurar, arrancadas como las arranca Ejecutar.

**Aplicaciones Electron.** En un paquete cuyas dependencias nombran `electron`, con
Electron instalado en `node_modules`, Depurar en el archivo principal de la aplicación (el
`main` del paquete) o en cualquier archivo que cargue `electron` (un módulo de ventana, un script de
precarga) depura la aplicación entera, como hacen juntas las configuraciones *Electron: Main* y
*Electron: Renderer* de VS Code: el proceso principal bajo el
depurador, y las ventanas de la aplicación conectadas, en una segunda sesión. Los puntos de interrupción
se detienen igual en los archivos del proceso principal que en los scripts de las páginas, y **Detener**
termina ambas sesiones y la aplicación. Los argumentos establecidos con **Archivo: Ejecutar con
argumentos…** van a Electron. *Ejecutar archivo* en los mismos archivos arranca la aplicación, como hace
`npm start` (`electron .`). Electron descarga su programa la primera vez
que arranca, no en `npm install`; hasta entonces Editora lo dice, y
`npx install-electron` en la carpeta de la aplicación (o un `npm start`) lo descarga.

**Conectar a un programa en ejecución.** Arranca Node.js con `--inspect` (por ejemplo
`node --inspect server.js`) y luego ejecuta **Depurar: Conectar a un programa en ejecución…**
(`debug.attach`) en un archivo JavaScript o TypeScript. Pide el
`host:port` del inspector, como `localhost:9229`. Una vez conectado, la consola
nombra la dirección, como *Conectado a 127.0.0.1:9229.* Un programa arrancado con `--inspect-brk` espera
antes de su primera línea; conectarse no lo arranca, así que pulsa Continuar. La
lista de direcciones anteriores es solo para una JVM: en un archivo JavaScript o TypeScript,
Conectar y **Depurar: Volver a conectar** piden ambos la dirección del inspector.
[Adjuntar a un proceso](/docs/debugging-sessions#attach-to-process) lista en cambio los programas de Node.js arrancados con
`--inspect`, así que no necesitas la dirección.

vscode-js-debug necesita Node.js 18 o posterior para ejecutarse. Un Node.js más antiguo
elegido para un proyecto sigue ejecutando el programa, mientras que vscode-js-debug se ejecuta con el
Node.js 18 o posterior más reciente que tenga nvm, o si no, con `node` de tu `PATH`. Cuando
vscode-js-debug no puede arrancar, o no se encuentra ningún Node.js lo bastante nuevo, Depurar lo dice
en lugar de detenerse sin decir nada. **Instalar…** en la tarjeta JavaScript
instala solo vscode-js-debug v1.117.0, una versión probada con Editora.

## Depurar en un navegador

**Depurar: Depurar en el navegador…** (`debug.browser`, en **Ejecutar ▸ Iniciar y conectar**)
abre una página web en Chrome, Edge u otro navegador Chromium (Chromium, Brave,
Vivaldi) con vscode-js-debug, o en Firefox con vscode-firefox-debug, como hace VS
Code. Los puntos de interrupción en los scripts de la
página la detienen, con sus variables, pila de llamadas, salida de consola, ejecución paso a paso y
evaluación como para un programa de Node.js, y gracias a los mapas de código fuente también se detiene un punto de interrupción en
tu código fuente de TypeScript o del framework. La lista ofrece el archivo HTML del
editor (*Esta página: …*), las páginas que depuraste antes, y **Otra
página…**, que pide una URL, como `localhost:5173` de tu servidor de desarrollo.

**Depurar: Iniciar / Continuar** (`debug.start`) en un archivo HTML sirve su carpeta como lo hace la
[vista previa en vivo](/docs/html-live-preview) y abre la página en el
navegador. Un archivo HTML admite puntos de interrupción en sus scripts en línea.

**Depurar: Adjuntar al navegador…** (`debug.attachBrowser`, también en **Ejecutar ▸ Iniciar
y conectar**), o **Depurar: Conectar a un programa en ejecución…** en un archivo HTML,
se conecta a un Chrome o Edge arrancado con `--remote-debugging-port=9222`;
pide el puerto. Con Firefox elegido, se conecta a un Firefox arrancado con
`-start-debugger-server 6000`, cuyo `about:config` permite la depuración remota
(`devtools.debugger.remote-enabled` y `devtools.chrome.enabled` activados,
`devtools.debugger.prompt-connection` desactivado). Una configuración `chrome`, `msedge` o `firefox`
de [launch.json](/docs/debugging-sessions#launchjson-configurations)
arranca el navegador o se conecta a él como en VS Code.

El navegador se ejecuta con un perfil propio de Editora, que se conserva entre sesiones, así que una
página en la que iniciaste sesión sigue con la sesión iniciada y tu perfil de todos los días no se toca.
Detener cierra el navegador. **Depurar páginas web en**, en la tarjeta JavaScript de
**Ajustes → Depuración**, elige el navegador; **Automático** toma el navegador de la vista
previa HTML cuando es un navegador Chromium; si no, el primero de Chrome, Edge,
Chromium, Brave y Vivaldi que esté instalado, y Firefox cuando es el único.
Cuando no se encuentra el navegador elegido, se usa otro y la barra
de estado lo dice. Safari no se puede depurar de esta forma.

**Firefox** necesita su depurador, vscode-firefox-debug (el adaptador de
*Debugger for Firefox* de VS Code), que se ejecuta con Node.js: la tarjeta **Firefox** de
**Ajustes → Depuración** lo encuentra como se indica ahí; si no, en la instalación propia de Editora;
y si no, en la extensión de VS Code, y su **Instalar…** descarga la versión 2.15.0.
Firefox también se ejecuta con un perfil propio de Editora, que se conserva entre sesiones. Una
sentencia `debugger;` se detiene en Firefox como en Chrome; sus puntos de interrupción
de excepción son *Todas las excepciones*, *Excepciones no capturadas* y *Debugger
Statements* (sentencias debugger), este último activado de forma predeterminada.

El navegador tiene 30 segundos para arrancar; el propio
`timeout` de una configuración de launch.json establece otro límite. Cuando el depurador se rinde con el navegador, o el
navegador termina mientras arranca, la barra de estado lo dice y la consola de Depurar
muestra el error propio del depurador.
