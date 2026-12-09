---
title: Doctor
description: "El informe de estado de Doctor: qué comprueba, cómo leer una fila y actuar sobre ella, las filas de los servidores de lenguaje y cómo actualizar los servidores y herramientas de versión fija."
source: 19641fb79bc9
---

**`View: Doctor`** (en el menú Herramientas y en la paleta de comandos, enlazado
desde la página de bienvenida y desde el botón **Abrir Doctor** del registro de
mensajes) abre en una pestaña completa un informe de estado de todos los
comandos externos de los que dependen las funciones de Editora, al estilo de
`flutter doctor`. Cubre Git y la CLI de GitHub (incluido si `gh` tiene la sesión
iniciada), ripgrep, GnuPG y su petición de frase de contraseña para los archivos
cifrados, las herramientas de vista previa y diagramas (`mmdc`, `maid`,
Graphviz, PlantUML, la CLI de Typst), todos los servidores de lenguaje
activados, el formateador de Python, ShellCheck y shfmt, ESLint, Prettier y
Biome de un proyecto JavaScript, todos los adaptadores de depuración que admite
Editora, los intérpretes de Ejecutar (con una comprobación de JDK 25 para Java,
y el intérprete de Python y el Node.js que comparten Ejecutar, Depurar y los
servidores de lenguaje), el Node.js para los scripts HTTP, las herramientas de
compilación, el proveedor y el agente de IA, el motor de contenedores (y WSL en
Windows), el guardado con privilegios elevados, los navegadores, los requisitos
previos del instalador integrado, si la ventana se dibuja con la GPU
([Representación gráfica](/docs/troubleshooting#the-whole-window-lags-menus-scrolling-typing))
y los complementos que no se pudieron cargar o iniciar.

Empieza aquí cuando algo que debería funcionar no funciona: responde de una
pasada a "¿está instalada la herramienta, es la versión que creo y está Editora
mirando la correcta?". Para ver qué están haciendo ahora esas herramientas y
cuánto cuestan, abre [Actividad](/docs/activity). **Copiar el informe** pone el
informe completo en el portapapeles, listo para pegarlo en un informe de error.

![La pestaña de Doctor desplazada hasta Herramientas de compilación: Maven, npm, Cargo, la cadena de herramientas de Go, Clojure CLI, Leiningen y jkit 0.4.0 en OK y otras cinco sin instalar; IA y agentes desactivado con Activar; las demás secciones plegadas en una línea OK cada una](/screenshots/docs/doctor.png "Doctor pone primero lo que requiere atención y pliega las secciones en las que todo está OK.")

## Leer el informe

Que falte una herramienta solo es un problema cuando la ventana la necesita: hay
abierto un archivo de ese lenguaje, el proyecto tiene el archivo marcador de la
herramienta o tú has configurado su comando. Cualquier otro caso se muestra como
**Sin instalar** y no se cuenta. La fila **Formateador de Python** (Ruff o
Black) es opcional del mismo modo: solo es una advertencia mientras
**Formatear al guardar (Ruff/Black)** está activado. Los problemas y las
advertencias se reúnen en **Requiere atención** arriba del todo; las secciones
en las que todo está OK se pliegan en una línea.

Cada fila muestra el comando resuelto y su versión o su ruta. Cuando algo no va
bien, la fila lleva un consejo en lenguaje llano y su solución: **Instalar…**
(el instalador integrado), **Activar** para una función desactivada, **Cómo
instalar** y **Ajustes…**, que lleva directamente a la página adecuada. Mientras
se descarga una instalación, la línea de estado indica cuánto ha llegado;
**Instalar: Cancelar** (`install.cancel`) la detiene, y una descarga que no
envía nada durante un minuto se abandona. Detrás de un proxy, las descargas
pasan por el que indica `HTTPS_PROXY`. Todas las comprobaciones se ejecutan
fuera del hilo de la interfaz, y solo cuando abres la pantalla o vuelves a comprobarla.

Los botones de una fila también son comandos, que actúan sobre la fila en la
que está el teclado: **Doctor: Instalar o actualizar la herramienta de la
comprobación** (`doctor.installRow`), **Abrir las instrucciones de instalación
de la comprobación** (`doctor.howToInstallRow`), **Abrir los ajustes de la
comprobación** (`doctor.openRowSettings`) y **Vaciar la caché de la
comprobación** (`doctor.clearRow`); **Copiar la comprobación**
(`doctor.copyRow`), **Copiar la ruta de la comprobación**
(`doctor.copyRowPath`) y **Mostrar la ruta de la comprobación en el gestor de
archivos** (`doctor.revealRowPath`) están en su menú contextual.

## Filas de los servidores de lenguaje

Bajo el servidor de lenguaje XML, la fila **Caché de esquemas XML** muestra
cuánto ha descargado el servidor (los esquemas y DTD que nombran los archivos
XML) y dónde lo guarda, `cache/lemminx` en la carpeta de configuración de
Editora, con un botón **Vaciar**. Con el servidor XML desactivado, la fila se
coloca bajo el servidor de `pom.xml` de Maven, y en ambos casos sigue a su
servidor a **Requiere atención**. Bajo el servidor de Maven, la fila **Almacén
de artefactos de lemminx-maven** muestra el tamaño de la carpeta
`.lemminx-maven` donde lemminx-maven guarda lo que resuelve (junto a tu
repositorio local de Maven: `~/.m2/.lemminx-maven`, o junto a la carpeta que
nombra `<localRepository>` en `~/.m2/settings.xml`, con `${env.…}` expandido),
con **Vaciar**, y **Mostrar en el explorador de archivos** en su menú
contextual. La fila del servidor XML nombra la alternativa de Java (*lemminx de
Java 0.30.1 (alternativa)*) cuando XML se ejecuta con ella, y es un error
cuando el comando de XML cargaría lemminx-maven, que Editora se niega a
iniciar. Un servidor de lenguaje que se bloquea una y otra vez, o en el que
fallan sus peticiones, es una advertencia con un botón **Instalar…** que lo
vuelve a instalar y un botón **Reiniciar servidor**, que reinicia solo ese
servidor; lo mismo ocurre con un servidor que esta ventana dejó de reiniciar
tras bloquearse varias veces, y con un servidor de Node.js
(bash-language-server, Pyright, los servidores de JSON, YAML y otros de npm)
cuando no se encuentra ningún `node`. Las filas de los servidores instalados con
npm muestran la versión del paquete instalado. Un servidor de lenguaje que
termina nada más arrancar muestra lo que imprimió, en lugar de *OK*; para
lemminx en un Linux anterior a glibc 2.34, consulta
[Instalar lemminx](/docs/xml#installing-lemminx). Un servidor que sigue
fallando mientras ejecuta un comando que configuraste en Ajustes no recibe
**Instalar…**, porque instalar no cambiaría ese comando: su consejo dice que
corrijas el comando o lo vacíes para usar el predeterminado, y que después
pulses **Reiniciar servidor**.

La fila **HTML** advierte cuando la copia de vscode-langservers-extracted en uso
no puede cargar las bibliotecas de TypeScript, que es lo que ocurre con
cualquier copia instalada con npm por su cuenta: el JavaScript de `<script>` se
queda entonces sin DOM ni biblioteca estándar, no se completa nada después de
`document.` y no hay ayuda de parámetros. **Actualizar** instala la copia
propia de Editora, que sí las tiene, y un comando de HTML en blanco la usa. Un
comando que es solo el texto predeterminado
(`vscode-html-language-server --stdio`) cuenta como en blanco, así que también
se ofrece Actualizar para él. Cuando el comando de HTML es tuyo, el consejo
dice que vacíes su comando en Ajustes y después pulses Actualizar. La copia
propia de Editora aparece en la fila por su programa, como
*vscode-html-language-server --stdio (copia de Editora)*, en lugar de por su
larga ruta en la carpeta de configuración. Consulta
[Instalarlo](/docs/html-language-server#installing-it).

La fila **Node.js** cuenta los servidores instalados con npm que están abiertos
(HTML, CSS, JSON, YAML, Bash, Pyright…) como necesitados de Node.js, no solo
JavaScript y TypeScript. Cuando falta y uno de ellos lo necesita, el consejo
nombra ese servidor o, cuando lo necesitan varios, los nombra y dice que son
scripts de Node.js, y dice que instales Node.js o elijas uno en la tarjeta
**Node.js** de **Ajustes → Herramientas de compilación**. La propia fila de un
servidor que no puede arrancar sin Node.js dice lo mismo: instala Node.js (o
abre Editora donde esté en el `PATH`), o elige uno en Ajustes → Herramientas de
compilación → Node.js, y después pulsa **Reiniciar servidor**.

La fila **TypeScript / JavaScript** muestra el TypeScript que ejecuta el
servidor y dónde está. Advierte cuando ese TypeScript es la versión 6 o
posterior: TypeScript 6 deja fuera `@types/node` y los demás paquetes `@types`
instalados salvo que un tsconfig los enumere, y TypeScript 7 no tiene
`tsserver`, así que el servidor no puede arrancar con él. **Actualizar…**
instala el TypeScript 5.9 propio de Editora, que el servidor usa a partir de
entonces. Cuando el comando del servidor es tuyo, el consejo dice que uses
**Instalar…** en la tarjeta de TypeScript de Ajustes → LSP; tu comando usa
entonces el TypeScript de Editora. Consulta
[Las funciones de TypeScript están desactivadas o muestran errores falsos](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors).


## ESLint, Prettier y Biome

Para un proyecto con un `package.json` en la raíz, **Formato y análisis** tiene
una fila **ESLint**, una **Prettier** y una **Biome**. Cada una lee la
herramienta de la carpeta `node_modules` del propio proyecto y su versión del
`package.json` de la herramienta; no se ejecuta nada.

- **OK**: la herramienta está instalada y la carpeta es de confianza. La fila
  muestra su versión y su ruta.
- **Sin instalar** (no se cuenta): el proyecto no tiene configuración de ESLint,
  o no usa Prettier ni Biome.
- **Advertencia**: el proyecto tiene una configuración (o Prettier entre sus
  dependencias, o la herramienta elegida como **Formateador**) pero la
  herramienta no está instalada; ejecuta `npm install` en el proyecto. O la
  herramienta está instalada pero la carpeta no es de confianza, y las
  herramientas solo se ejecutan en carpetas de confianza.
- **Desactivado**: **Revisar con ESLint** está desactivado en Ajustes (solo la
  fila de ESLint).

Su botón **Ajustes…** abre Ajustes → LSP; consulta
[ESLint](/docs/javascript-typescript#eslint) y
[Formatear JavaScript y TypeScript](/docs/javascript-typescript#formatting-javascript-and-typescript).

## Actualizar… para servidores más antiguos que los de Editora

Editora instala algunos servidores y herramientas en la versión exacta con la
que se ha probado: jdtls (Java), el depurador de JavaScript (js-debug), lemminx
(XML), el servidor de `pom.xml` de Maven (lemminx-maven), gls (Groovy), Metals
(Scala), el servidor de Kotlin, clojure-lsp, bash-language-server,
vscode-langservers-extracted (los servidores de HTML, CSS y JSON), ShellCheck y
shfmt. Un Editora más reciente puede pasar a una versión más reciente de alguno
de ellos. Cuando la copia que tienes es más antigua que la que se prueba con
este Editora, su fila de Doctor es una advertencia que nombra ambas versiones,
y su botón **Instalar…** pasa a decir **Actualizar…**.

**Actualizar…** descarga la versión con la que se prueba Editora, sustituye la
copia antigua y reinicia el servidor con ella. Si la descarga falla, el servidor
vuelve a arrancar con la copia antigua. Instalar… en Ajustes también sustituye
la copia propia de Editora cuando se sabe que es más antigua.

Lo que dice la advertencia depende de quién sea la copia:

- **La instaló Editora.** Por ejemplo, *Editora instaló 0.10.0; esta versión de
  Editora se prueba con 0.11.0.* Actualizar la sustituye.
- **La instaló un Editora anterior.** Editora registra la versión de cada copia
  que instala. Para una copia sin registro, Doctor lee la versión de sus
  archivos, o de lo que imprime el programa, cuando puede. Cuando no puede
  saberlo (un servidor de Kotlin de un Editora anterior, por ejemplo), la fila
  dice que la copia puede ser más antigua y ofrece Actualizar, que instala la
  versión probada.
- **Tu propia copia es más antigua.** Un servidor de lenguaje que instalaste tú
  mismo, o un ShellCheck o shfmt encontrado en tu `PATH`: Actualizar instala la
  copia propia de Editora y la usa en su lugar, y tu copia se queda donde está.
  Doctor advierte sobre tu propia copia solo cuando puede saber su versión; si
  no, la fila sigue en OK.
- **Una ruta de ShellCheck o shfmt configurada en Ajustes.** Recibes la
  advertencia pero no Actualizar, porque Ajustes nombra esa copia a propósito.
  Actualiza esa copia tú mismo, o vacía la ruta en **Ajustes → LSP** para usar
  la de Editora.

bash-language-server es un paquete global de npm, no una copia en la carpeta de
Editora. Su fila advierte cuando es anterior a 5.7, la versión más antigua que
funciona bien con Editora, y Actualizar instala la 5.8.1 probada.

vscode-langservers-extracted se instala con npm en `plugins/lsp/web` dentro de
la carpeta de configuración de Editora, en la versión 4.10.0. Para una copia
tuya, Doctor lee la versión de su `package.json`.

## Buscar versiones más recientes

Editora instala muchos otros servidores y herramientas en su última versión,
así que no hay versión probada con la que comparar. **Buscar versiones más recientes**,
en la cabecera de Doctor, pregunta dónde se publica cada uno (npm, el proxy de
módulos de Go, GitHub y HashiCorp) cuál es su última versión. Cubre Pyright,
los servidores de YAML, Dockerfile, TOML y Astro, gopls, clangd,
lua-language-server, tinymist, terraform-ls y la CLI de Mermaid (`mmdc`), y solo
los que están instalados y funcionan. typescript-language-server no se consulta:
Editora lo instala en la versión 5.3.0 con TypeScript 5.9.3 (consulta
[TypeScript y JavaScript](/docs/javascript-typescript#language-server)), y
**Instalar…** sustituye la copia propia de Editora cuando es más antigua.

No se consulta nada hasta que pulsas el botón: abrir Doctor o pulsar
**Volver a comprobar** nunca busca versiones más recientes. Después, la barra de estado dice
lo que encontró la comprobación: versiones nuevas de algunos de tus servidores
de lenguaje y herramientas, que todos están en su última versión, o que
algunos no se pudieron comprobar (cuando no tienes conexión, por ejemplo).

Una fila con una versión nueva pasa a **Actualizaciones disponibles**, debajo
de **Requiere atención**, y el resumen enlaza con ella. La fila sigue en OK,
dice qué versión está instalada y cuál es la última, y tiene un botón
**Actualizar…** que instala la última versión. Editora conserva lo que encontró
la comprobación hasta que cierras la ventana, así que al volver a comprobar la pantalla el
grupo sigue apareciendo.

Los servidores y herramientas de versión fija [de arriba](#update-for-servers-older-than-editoras)
nunca se consultan: una nueva versión de Editora trae sus versiones más
recientes, y **Actualizar…** en sus filas las instala. Los servidores que una
cadena de herramientas mantiene al día, como rust-analyzer mediante rustup,
tampoco se consultan.
