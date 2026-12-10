---
title: Solución de problemas
description: "Un primer arranque bloqueado, encontrar herramientas externas, Doctor, complementos que fallan, el registro de la aplicación, la recuperación tras un bloqueo, el rendimiento y restablecer la configuración."
source: d44e5e5c7c4e
---

## Un lanzador queda bloqueado en el primer arranque

El instalador de Windows no está firmado, así que Windows lo detiene hasta que
lo permites. Solo tienes que hacerlo una vez.

- **Windows**: al ejecutar el `.msi` descargado, SmartScreen muestra *Windows
  protegió su PC*. Haz clic en **Más información** y después en **Ejecutar de
  todas formas**. El instalador instala Editora para todos los usuarios del
  ordenador, así que después Windows pide permisos de administrador, y su
  petición nombra al editor como *Desconocido*. Una vez instalado, Editora
  arranca sin estas peticiones.
- **macOS**: la aplicación está firmada y notarizada por Apple. La primera vez
  que la abres, macOS pregunta una vez si abrir una aplicación descargada de
  Internet; haz clic en **Abrir**.

Para comprobar que una descarga es la que compiló el flujo de trabajo de
publicación, consulta
[Comprobar una descarga](/docs/getting-started#checking-a-download).

## No se encuentran las herramientas externas

Los servidores de lenguaje, los adaptadores de depuración, `git`, `mmdc` y el
ejecutor de archivos son programas externos que Editora lanza. Una aplicación
lanzada desde la interfaz gráfica hereda un `PATH` recortado que a menudo no
incluye los directorios de Homebrew, npm y los gestores de versiones, así que
una herramienta que funciona en tu terminal puede parecer "no encontrada" en la
aplicación.

Editora reconstruye el `PATH` a partir de tu shell de inicio de sesión más las
ubicaciones de instalación habituales antes de lanzar nada, lo que arregla la
mayoría de las configuraciones (incluidos los binarios por versión de
nvm/fnm/asdf). Un entorno de Python que activaste antes de iniciar Editora
(`$VIRTUAL_ENV`, `$CONDA_PREFIX`) se mantiene el primero en ese `PATH`.
[Doctor](#doctor) muestra el comando que encontró cada función, o que no
encontró ninguno. Si una herramienta sigue sin encontrarse:

- Configura su ruta absoluta en la página de Ajustes correspondiente (LSP,
  Depuración, Mermaid).
- Comprueba que se ejecuta desde un shell de inicio de sesión limpio, porque ese
  es el `PATH` que lee Editora.
- En Windows no existe la convención del shell de inicio de sesión, así que es
  preferible configurar rutas absolutas.

## Doctor

**Ver: Doctor** (`view.doctor`, en el menú Herramientas) abre en una pestaña
completa un informe de estado de todos los comandos externos de los que
dependen las funciones de Editora: si cada herramienta está instalada, qué
versión tiene y si Editora está mirando la copia correcta, con una solución
**Instalar…**, **Activar** o **Ajustes…** en las filas que la necesitan.
Empieza por ahí cuando algo que debería funcionar no funciona, y usa **Copiar el
informe** para pegar el informe completo en un informe de error. Cada fila y
cada botón se describen en [Doctor](/docs/doctor).

### Actualizar… para servidores más antiguos que los de Editora

Un servidor o una herramienta que Editora instala en la versión con la que se ha
probado recibe un botón **Actualizar…** en Doctor cuando tu copia es más
antigua. Consulta
[Actualizar… para servidores más antiguos que los de Editora](/docs/doctor#update-for-servers-older-than-editoras).

## Un servidor de lenguaje arranca pero no hace nada

La barra de estado muestra un segmento **LSP: \<servidor\>**, con lo que está
haciendo el servidor (**· iniciando**, **· trabajando**, **· indexando**,
**· no responde**, **· detenido**), y una barra de carga mientras se
inicializa. **· indexando** es normal después de limpiar el espacio de trabajo
de Java o en la primera apertura: un proyecto Java grande puede tardar varios
minutos en indexarse, y las búsquedas y las referencias lo esperan. *LSP:
Mostrar registro del servidor…* (`lsp.showServerLog`) muestra lo que dijo, que
normalmente nombra el problema. Si nunca se estabiliza, reinícialo con *LSP:
Reiniciar servidor…* (`lsp.restartServer`), o todos los servidores con *LSP:
Reiniciar servidores de lenguaje* (`lsp.restartServers`). En el caso concreto
de Java, un proceso `jdtls` obsoleto de una ejecución anterior puede retener el
bloqueo de su espacio de trabajo; que desaparezca la barra de carga es la señal
de que el intercambio inicial se completó. Un servidor que arranca pero después
falla en sus peticiones se anuncia en la barra de estado (`lemminx-maven: internal error on hover — see the
log`), se detiene tras tres fallos seguidos y aparece como advertencia en
Doctor, con **Instalar…** para un servidor que instala Editora; el servidor de
`pom.xml` de Maven cuya carpeta no tiene todos los jars aparece como
*incompleto* en Ajustes → LSP y en Doctor, y su **Instalar…** lo repara.

Un servidor cuyas peticiones agotan el tiempo dos veces seguidas se informa una
vez, con su nombre: *No responde: sus peticiones agotan el tiempo. Ejecuta
«Reiniciar servidor…» para volver a arrancarlo.* Cuando vuelve a responder, la
barra de estado dice *Vuelve a responder*. Los tiempos agotados no cuentan
mientras el servidor está ocupado: mientras jdtls todavía está importando un
proyecto, o mientras un servidor informa de trabajo en curso. Tampoco cuentan
las peticiones enviadas antes de que el servidor terminara de arrancar.

**Formatear documento** dice por qué no cambió nada. *Ya está formateado*
significa que el servidor respondió sin cambios, o con cambios que en conjunto
no cambian nada (una página HTML que ya termina como pide su
`insert_final_newline` de EditorConfig, por ejemplo); no queda ningún paso de
deshacer. Si no, dice *Error al formatear: el servidor de lenguaje no respondió
a tiempo*, *Error al formatear: el servidor de lenguaje se detuvo antes de
responder* o *Error al formatear:* con el error propio del servidor.

## Java muestra errores en cada import, o un servidor nunca arranca

En una carpeta en la que no has [confiado](/docs/trusted-folders), se retienen
los servidores de lenguaje que ejecutarían el build del proyecto para cargarlo.
El jdtls de Java arranca sin el build de Maven o Gradle, así que las
dependencias y los demás módulos del proyecto no se resuelven; los servidores de
Kotlin, Scala, Rust, Ruby, C# y Clojure no arrancan en absoluto. El archivo lo
indica, con **Confiar en la carpeta**. Confiar en la carpeta reinicia el
servidor con el build. Consulta
[Servidores que cargan el build de un proyecto](/docs/lsp#servers-that-load-a-projects-build).

## El JavaScript de una página HTML no completa nada

Si el autocompletado después de `document.` en un `<script>` no ofrece nada y
no hay ayuda de parámetros, el servidor de HTML no encuentra las bibliotecas de
TypeScript (su registro dice *Unable to load library*). Eso ocurre con una copia
de vscode-langservers-extracted instalada con npm por su cuenta, como
`npm install -g`. La primera página HTML que abre una ventana lo indica en un
aviso, y también la fila HTML de Doctor: pulsa **Actualizar** en cualquiera de
los dos, o **Instalar…** en la tarjeta HTML de Ajustes → LSP, para instalar la
copia propia de Editora, y deja en blanco el comando de HTML para que se use.
Consulta [Instalarlo](/docs/html-language-server#installing-it).

## Los servidores de lenguaje ejecutan el Node.js equivocado

El Node.js elegido en la tarjeta **Node.js** de **Ajustes → Herramientas de
compilación** ejecuta todos los servidores de lenguaje instalados con npm, no
solo el de TypeScript: los servidores de HTML, CSS, JSON, YAML y Bash, Pyright y
los demás. Si se deja en blanco, se ejecutan con el `node` del `PATH`. El
`.nvmrc` o el `.node-version` de un proyecto no los cambia, así que un Node.js
antiguo fijado para el proyecto no puede romperlos; solo el servidor de
TypeScript sigue el archivo de versión del proyecto (de nvm), como hace
[Ejecutar](/docs/javascript-typescript#running). Una fila de servidor que
advertiría de que falta Node.js no lo hace cuando ese ajuste nombra uno que
existe.

Instalar usa el npm que está junto a ese Node.js cuando lo hay, así que los
servidores instalados con npm se instalan aunque no haya nada en el `PATH`. Un
servidor instalado con `npm install -g` en ese Node.js (Bash, YAML, Pyright y
los demás servidores de npm) se encuentra en su carpeta aunque esa carpeta no
esté en el `PATH`: Ajustes, Doctor y la comprobación de instalación del aviso
miran allí después del `PATH`. Si npm está configurado para poner los paquetes
globales en otro sitio, Instalar falla y dice adónde fueron: *npm lo instaló,
pero Editora no encuentra yaml-language-server: npm lo puso en …/bin. Añade esa
carpeta al PATH, o elige el Node.js de allí en Ajustes → Herramientas de
compilación → Node.js, y vuelve a intentarlo*.

La fila **Requisitos del instalador** de Doctor también cuenta ese Node.js y el
npm que está junto a él, así que una máquina sin `node` ni `npm` en el `PATH` no
se da por falta de ellos; aparecen como *npm, node (de Ajustes → Herramientas de
compilación → Node.js)*.

## Las funciones de TypeScript están desactivadas o muestran errores falsos

JavaScript y TypeScript necesitan un TypeScript con `tsserver`, y Editora
instala el suyo propio: **Instalar…** en la tarjeta TypeScript / JavaScript de
**Ajustes → LSP** pone typescript-language-server 5.3.0 y TypeScript 5.9.3 en la
carpeta de configuración de Editora, no en tu carpeta global de npm. No
instales un TypeScript más reciente de forma global para arreglar el servidor:

- **TypeScript 6** deja fuera `@types/node` y los demás paquetes `@types`
  instalados salvo que un tsconfig los enumere. El código de Node.js muestra
  entonces errores falsos como *Cannot find name 'process'*, y al pasar el ratón
  en JavaScript las API de Node aparecen como `any`. La fila TypeScript /
  JavaScript de Doctor y la línea **TypeScript** de la tarjeta advierten:
  *TypeScript 6.0.3: deja fuera los paquetes @types*.
- **TypeScript 7** no tiene `tsserver`, así que el servidor no puede arrancar.
  La barra de estado dice *Las funciones de JavaScript y TypeScript están
  desactivadas: TypeScript 7.0.2 no tiene tsserver*, y la fila de Doctor
  también advierte.

En ambos casos, pulsa **Actualizar…** en la fila de Doctor, o **Instalar…** en
la tarjeta. A partir de entonces se usa el TypeScript propio de Editora incluso
con un servidor que instalaste tú mismo, salvo en una carpeta de confianza que
tenga el suyo. Qué TypeScript se ejecuta, y en qué orden, se explica en
[TypeScript y JavaScript](/docs/javascript-typescript#language-server).

Cuando la barra de estado dice *el único TypeScript aquí es el propio de esta
carpeta, y la carpeta no es de confianza*, confía en la carpeta con *Proyecto:
Confiar en los ajustes de este proyecto* (`lsp.trustProjectSettings`) o instala
el TypeScript propio de Editora.

## Demasiados archivos abiertos en un proyecto JavaScript grande

En un proyecto JavaScript o TypeScript grande, el servidor de TypeScript puede
quedarse sin vigilantes de archivos: vigila cada carpeta `node_modules` que lee.
En Linux esto aparece como *too many open files*, o como que se alcanzó el
límite de vigilantes de archivos, y los cambios en disco pueden dejar de llegar
al servidor. Editora no puede pasar opciones de vigilancia a `tsserver`, así que
configúralas en el proyecto. Añade esto a `tsconfig.json` (o `jsconfig.json`):

```json
"watchOptions": {
  "excludeDirectories": ["**/node_modules"]
}
```

O sube el límite del sistema, por ejemplo con
`sudo sysctl fs.inotify.max_user_watches=524288`, y pon
`fs.inotify.max_user_watches=524288` en un archivo bajo `/etc/sysctl.d/` para
conservarlo. Después ejecuta **LSP: Reiniciar servidores de lenguaje**.

## Los imports de Python aparecen como errores

`Import "requests" could not be resolved` en un paquete que tienes instalado
significa que Pyright está mirando un Python distinto de aquel en el que está el
paquete.

- Mira el elemento del intérprete en la barra de estado, por ejemplo
  `Python 3.13.5 (PATH)`. `(PATH)` significa que no se encontró ningún entorno
  del proyecto.
- Haz clic en él, o ejecuta **Python: Seleccionar intérprete**
  (`python.selectInterpreter`), y elige el entorno del proyecto, o usa
  **Examinar…** para ir al `python` del entorno. El servidor recoge el cambio al
  instante. La barra de estado muestra el intérprete con el que analiza Pyright.
- Un `.venv` creado después de abrir el proyecto, y los paquetes añadidos con
  `pip install`, llegan a Pyright en pocos segundos. No hace falta reiniciar el
  servidor.
- Una carpeta con su propio `pyproject.toml`, `setup.py`, `setup.cfg` o
  `pyrightconfig.json` recibe su propio Pyright, que usa el `.venv` de esa
  carpeta. Un miembro de un workspace de uv usa el `.venv` de su workspace, con
  o sin un proyecto abierto.
- Un entorno con un nombre distinto de `.venv`, `venv`, `env` o `.env`, o uno
  fuera del proyecto, no se encuentra solo: elígelo una vez, y el proyecto lo
  conserva.
- Una sección `pyrightconfig.json` o `[tool.pyright]` que define `venv` tiene
  prioridad sobre la elección dentro de Pyright.
- La fila **Intérprete de Python** de Doctor muestra el mismo intérprete, su
  versión y por qué se eligió. Su botón **Ajustes…** abre la tarjeta de Python
  en **Ajustes → LSP**, donde se configura el intérprete alternativo.

Consulta [el intérprete de Python](/docs/python#the-python-interpreter).

## Formatear documento en Python no cambia nada

Formatear documento en un archivo Python ejecuta Ruff o Black, primero desde el
entorno del proyecto y después desde tu `PATH`. Cuando deja el texto como
estaba, la barra de estado dice por qué:

- **No se encontró un formateador de Python**: instala `ruff` o `black` en el
  entorno del proyecto o en tu `PATH`.
- **no devolvió nada, así que el texto no cambia**: el formateador omitió el
  archivo, normalmente porque coincide con el ajuste `force-exclude` de Black o
  de Ruff.
- **el resultado supera los 10 MB**: la salida se cortó, así que no se aplica.
- **Amplía el búfer para formatearlo**: el búfer está acotado (narrowing).
- **Ruff y Black aún no pueden formatear un archivo de otra máquina**: el
  archivo está en un host remoto, en WSL o en un contenedor. Un servidor de
  lenguaje de Python que formatee sigue formateándolo.

Un archivo de solo lectura tampoco se formatea, y la barra de estado lo indica.

## Las herramientas de un proyecto no se ejecutan en su contenedor

Las herramientas de un proyecto [se ejecutan en un contenedor](/docs/remote#tools-in-a-container)
solo cuando se cumple todo esto:

- **Ejecutar comandos en el host remoto** está activado en Ajustes → Remoto.
- El contenedor está en marcha y uno de sus montajes de enlace cubre la carpeta
  del proyecto. Un contenedor de desarrollo solo se encuentra cuando la propia
  carpeta del proyecto tiene una carpeta `.devcontainer` o un archivo
  `.devcontainer.json`.
- Has permitido ese contenedor. **Ahora no** se mantiene hasta que reinicias
  Editora, y lo mismo ocurre al volver atrás con *Contenedores: Ejecutar las
  herramientas de este proyecto aquí*. Elegir el contenedor con *Contenedores:
  Ejecutar las herramientas de este proyecto en un contenedor…* lo permite al
  instante.

Editora busca un contenedor de desarrollo cuando se abre el proyecto y cuando su
ventana vuelve al frente, como mucho cada 30 segundos, así que uno iniciado
entretanto se detecta en cuanto vuelves a la ventana. Si el selector dice que no
hay contenedores en marcha, comprueba que el **Motor de contenedores** de
Ajustes → Remoto nombra el motor que usas (`docker` o `podman`) y que este
muestra tu contenedor en un terminal.

Una sesión de depuración que no puede llegar a su puerto en el contenedor o en
la distribución de WSL necesita `nc`, `bash` o `python3` en ella; consulta
[Puertos y depuradores](/docs/remote#ports-and-debuggers).

## Un proyecto de WSL no ve los cambios externos

Windows no puede vigilar una carpeta del recurso compartido `\\wsl.localhost`.
Editora vigila un proyecto de WSL desde dentro de la distribución, pero solo
mientras las [herramientas del proyecto se ejecutan allí](/docs/remote#tools-in-wsl-windows).
Permite la distribución cuando se te pregunte, e instala `inotify-tools` en ella
para que los cambios aparezcan al instante y no en unos segundos. Consulta
[Cambios externos en WSL](/docs/remote#outside-changes-in-wsl).

## Los scripts de shell no muestran problemas o no se formatean

El servidor de lenguaje de Bash necesita dos programas auxiliares:
**ShellCheck** para los diagnósticos y **shfmt** para Formatear documento. Sin
ellos un script parece limpio y Formatear documento no cambia nada. Un aviso
encima del script lo indica, con **Instalar**, y la tarjeta **Bash / Shell** de
**Ajustes → LSP** y Doctor muestran si se encuentra cada uno. Instálalos con los
botones Instalar… de allí, o con **Instalar: ShellCheck y shfmt**
(`install.shellTools`) en la paleta. Si desactivaste **Analizar con ShellCheck**
o **Formatear con shfmt** en la tarjeta Bash / Shell, vuelve a activarlo.
Consulta [ShellCheck y shfmt](/docs/shell#shellcheck-and-shfmt).

Si ShellCheck se ejecuta pero ignora un `.shellcheckrc`, probablemente el
archivo está en una subcarpeta del proyecto; ShellCheck solo lo lee de la
carpeta del proyecto o de las superiores. Consulta
[Dónde encuentra ShellCheck el .shellcheckrc](/docs/shell#where-shellcheck-finds-shellcheckrc).

Un script cuyos problemas de ShellCheck parecen faltar, mientras otros muestran
los suyos, puede ser un script de zsh: ShellCheck no puede comprobar zsh, y el
contador de problemas dice **Sin comprobar**. Un `PKGBUILD` no muestra SC2034
ni SC2154 a propósito.

Las advertencias propias del servidor, como un programa auxiliar que no
encontró, están en el Registro de la aplicación (más abajo).

## La depuración de Java no arranca o no aplica los cambios

Cuando la línea de estado de la ventana de depuración dice *No iniciado: la
importación falló*, el servidor de lenguaje de Java no pudo importar el
proyecto de Maven o Gradle, así que no se compiló ni se lanzó nada. La consola
de depuración muestra los errores de la importación. Corrige el archivo de build
y vuelve a depurar. Cuando los errores nombran una versión de Java, elige otro
**JDK predeterminado** en **Ajustes → Herramientas de compilación**.

*No iniciado: la compilación falló* significa que el proyecto tiene errores de
compilación; la consola de depuración los muestra, con un enlace a cada línea.

Cuando un guardado durante una sesión dice *Code changes not applied: the
program runs Java N, but the code was built for Java M* (los cambios de código
no se aplicaron: el programa usa Java N, pero el código se compiló para Java
M), el programa se ejecuta con un JDK distinto de aquel para el que compila el
servidor de lenguaje. Elige el JDK del programa como **JDK predeterminado**, o
reinicia la sesión de depuración. Consulta
[Herramientas de compilación](/docs/build-tools) para saber con qué JDK se
ejecuta un programa.

## Un complemento no hace nada o impide que Editora arranque

La fila de un complemento en **Ajustes → Complementos** dice por qué no se cargó
o no arrancó, y [`--disable-plugins`](/docs/cli#flags) inicia Editora sin ningún
complemento. Consulta
[Complementos: solución de problemas](/docs/plugins#troubleshooting).

## Ver los errores en una compilación empaquetada

Una aplicación empaquetada no tiene consola visible. Editora recoge sus
registros y las excepciones no capturadas en un **Registro de la aplicación**.
Es el registro propio de Editora, no la salida de un programa que depuras, que
está en la consola de depuración.

- Ábrelo con **Ajustes → Avanzado → Mostrar registro de la aplicación…** o con
  **Ver: Registro de la aplicación** (`view.debugLog`).
- También se copia en `editora-session.log` en tu carpeta de configuración, así
  que sobrevive a un bloqueo para un informe de error. La sesión anterior
  conserva su archivo como `editora-session.prev.log`, así que volver a abrir
  Editora tras un bloqueo no borra el registro que lo recogió. Ninguno de los
  dos archivos entra en una exportación de la configuración.

El **registro de mensajes** (haz clic en el mensaje de la barra de estado, o
`view.messageLog`) guarda un historial de la sesión con los mensajes pasajeros
de la barra de estado. El menú contextual de un mensaje tiene **Copiar**
(*Registro de mensajes: Copiar*, `messageLog.copySelected`); Ctrl+C (⌘C), o el
atajo de copiar de tu mapa de teclado (`M-w` en Emacs), también copia. Esc, o el
atajo de cancelar de tu mapa de teclado (`C-g` en Emacs), lo cierra.
*Registro de mensajes: Vaciar* lo vacía.

## Informar de un problema

**Ayuda → Informar de un problema…** (`help.reportProblem`, también un botón en
la ventana del Registro de la aplicación) prepara un informe de error a partir
del Registro de la aplicación de esta sesión y de la anterior. También indica la
versión de Editora, el Java con el que se ejecuta, tu sistema operativo y tus
complementos, y termina ese bloque con una línea *Settings:* que dice cómo está
configurado Editora: el tema, el idioma, el mapa de teclado, el zoom de la
interfaz, el tamaño de fuente, qué barras se muestran y qué funciones están
activadas (servidores de lenguaje, depuración, Git, complementos, IA, etc.). Esa
línea no contiene ninguna ruta, dirección ni clave. Antes de que lo veas,
Editora sustituye lo que parece privado: las rutas de tu carpeta personal, tu
nombre de usuario, las direcciones de correo electrónico, las credenciales en
URL, las cabeceras de autenticación y los valores con forma de token. La ventana
dice cuántos sustituyó.

El informe se muestra, y puedes editarlo, antes de que nada salga de tu
ordenador. Editora no envía nada por sí mismo:

- **Abrir incidencia en GitHub** copia el informe y abre una incidencia nueva en
  tu navegador con él ya rellenado. Un informe demasiado largo para el enlace se
  queda en tu portapapeles, para que lo pegues en el campo *Problem report* de
  la incidencia. Describe lo que pasó y envía tú mismo la incidencia.
- **Copiar** y **Guardar…** están ahí para cualquier otra forma de enviarlo.

La incidencia es pública, así que lee primero el informe y borra todo lo que
prefieras no compartir.

Cuando Editora no arranca, ejecuta `editora --report` en su lugar (consulta las
[opciones de línea de comandos](/docs/cli#flags)). Escribe el mismo informe en
la carpeta actual, imprime su ruta y el enlace de una incidencia nueva, y abre
ambos. Su línea *Settings:* sale del archivo de ajustes, y lo indica cuando ese
archivo no se puede leer.

## Tras un bloqueo o un guardado interrumpido

- **Cambios sin guardar.** Si Editora no se cerró con normalidad (un bloqueo, un
  kill, un cierre de sesión, un corte de luz), el siguiente arranque abre
  **Recuperar cambios sin guardar** con el texto de cada pestaña que tenía
  cambios sin guardar. Consulta
  [recuperación tras un bloqueo](/docs/undo-history#crash-recovery). Vuelve a
  abrir la lista cuando quieras con `file.recoverUnsavedEdits`.
- **Un guardado que no terminó.** Algunos archivos se sobrescriben en su sitio
  en lugar de sustituirse. Mientras ocurre, su contenido anterior se guarda en
  `save-backups/` en la carpeta de configuración. Si Editora se detiene a mitad,
  el siguiente arranque muestra un diálogo **Guardado sin terminar** que nombra
  la copia de seguridad y ofrece **Restaurar el contenido anterior**,
  **Conservar el archivo actual** o **Decidir más tarde**. Conservar el archivo
  actual elimina la copia de seguridad. Cuando el propio archivo ha
  desaparecido, la copia de seguridad es la única que queda y ese botón pasa a
  decir **Eliminar la copia**.
- **Guardar como administrador.** Se hace una copia de seguridad del archivo
  junto a él (`<name>.editora-backup`) antes de sobrescribirlo, y se vuelve a
  poner si la escritura falla. Si tampoco se puede volver a poner, la barra de
  estado nombra la copia de seguridad, y el siguiente guardado como
  administrador de ese archivo se rechaza hasta que la restaures o la quites.
- **Una refactorización que mueve o elimina archivos.** Si Editora se
  interrumpe en mitad de una, al volver a abrir el proyecto aparece un diálogo
  **Refactorización interrumpida** que muestra los archivos que se apartaron y
  ofrece volver a ponerlos en su sitio.
- **Un archivo de configuración dañado.** Un archivo de configuración que está
  vacío o es ilegible al arrancar se copia a `<name>.corrupt.bak` y se informa
  en la barra de estado en lugar de restablecerse en silencio. Consulta
  [Configuración](/docs/configuration#safety-copies).

## Dos editores muestran ajustes distintos

Dos procesos de Editora sobre la misma carpeta de configuración (el segundo
iniciado con `--new-instance`) no sobrescriben los datos del otro, pero cada uno
solo lee los cambios del otro al arrancar. Reinicia el que parezca desfasado.
Consulta
[Configuración](/docs/configuration#two-editors-on-one-config-folder).

## La sincronización de ajustes muestra "Sinc. ⚠"

El segmento de la barra de estado significa que la última sincronización
automática falló; haz clic en él para abrir **Ajustes → Sincronización**, donde
la fila Estado da el motivo. Las sincronizaciones automáticas nunca piden
credenciales, así que un repositorio que necesita una contraseña o una frase de
contraseña de SSH falla hasta que un asistente de credenciales o un agente de
SSH puede proporcionarla. Ejecuta **Sincronización de ajustes: Sincronizar
ahora** (`sync.now`) para intentarlo con tu asistente de credenciales. Consulta
[Sincronización de ajustes](/docs/settings-sync#credentials-and-failures).

## Un archivo muestra caracteres incorrectos

Editora lee un archivo como UTF-8 salvo que una marca de orden de bytes o una
regla `charset` de `.editorconfig` diga otra cosa. Un archivo en otra
codificación se abre igualmente sin perder ningún byte, pero su texto con
acentos o no latino puede verse ilegible, y la codificación de la barra de
estado se dibuja en el color de advertencia. Haz clic en ella y elige
**Reabrir con codificación…** con la codificación real del archivo (Shift_JIS,
windows-1251, GBK, etc.). Editora recuerda la elección para ese archivo.
Consulta [Codificaciones de archivo](/docs/workspace#file-encodings).

## Rendimiento

Editora intenta seguir respondiendo con archivos grandes. Renuncia a las
funciones costosas en un archivo que supera estos tamaños, y lo indica:

| Un archivo con | Se abre |
| --- | --- |
| 50.000 líneas o más | Con todo menos su servidor de lenguaje, salvo que el lenguaje lo mantenga más tiempo (consulta [Servidores de lenguaje](/docs/lsp)); **Ajustes → Editor → Rendimiento** fija ese número de líneas |
| 200.000 líneas o más, o 16 MB o más | En modo de archivo grande y en [Modo de vista](/docs/editing#read-only-and-view-mode), sin resaltado, plegado, Estructura, corrección ortográfica, minimapa, deshacer ni servidor de lenguaje; la línea de estado enumera lo que está desactivado, y la ventana Estructura dice por qué está vacía |
| Una línea de un millón de caracteres o más, o código minificado | En [Modo de vista](/docs/editing#read-only-and-view-mode), con el motivo |
| Unos 50 MB o más | De solo lectura, con una carga limitada |
| Más que la memoria que queda (normalmente un segundo o tercer archivo muy grande) | De solo lectura, como un fragmento de su primera parte; cierra otras pestañas grandes y vuelve a abrirlo para editarlo |

Un archivo en Modo de vista por uno de estos motivos se edita con **Activar
edición**; la barra de estado dice entonces **Editable, sin deshacer** mientras
deshacer está desactivado.

Dentro de un archivo:

| Qué | Efecto |
| --- | --- |
| Una línea de más de 20.000 caracteres | Sin resaltado de sintaxis; el resto del archivo sí lo tiene |
| Una línea de 2.000 caracteres o más con más de 400 tokens, o una que tarda demasiado en colorearse | Se muestra sin formato |
| Una línea de 10.000 caracteres, o una secuencia larga sin espacios (código minificado, una imagen incrustada) | El archivo se abre sin ajuste de línea aunque el [ajuste de línea](/docs/editing#word-wrap) esté activado; *Ver: Alternar ajuste de línea* lo ajusta de todos modos |
| Buscar en un archivo muy grande | Busca en segundo plano y conserva como mucho 100.000 coincidencias alrededor de la actual, así que el contador puede decir "N de 100.000+"; Siguiente, Anterior, Reemplazar y Reemplazar todo siguen llegando a todas las coincidencias |

Si editar o desplazarte se nota pesado:

- Comprueba si hay un servidor de lenguaje ocupado (la barra de carga de LSP).
- Prueba el **Modo de interfaz simple** (`view.toggleSimpleMode`), que quita el
  margen, el minimapa y las funciones más pesadas.
- Las compilaciones nativas fijan opciones conservadoras de heap y GC e
  incorporan una caché de clases AOT para arrancar más rápido; si falta la
  caché, simplemente se hace un arranque normal.

### Toda la ventana va con retraso (menús, desplazamiento, escritura)

[Actividad](/docs/activity) muestra adónde va el tiempo: el **Retraso del hilo
de la interfaz**, la CPU del propio Editora y si el ocupado es un servidor de
lenguaje, un build o un complemento.

Si todo va lento, no solo un archivo, puede que Editora esté dibujando con la
CPU. Pide primero la GPU a JavaFX; cuando no puede arrancar, JavaFX recurre al
renderizado por software. Editora lo indica entonces una vez en la barra de
estado, la fila **Representación gráfica** de [Doctor](#doctor) muestra
**software (CPU)**, y los menús se abren sin sombra, que es costosa de redibujar
con la CPU.

En Linux la causa habitual es un controlador gráfico actualizado sin reiniciar:
las bibliotecas del controlador ya no coinciden con el módulo del kernel que
sigue cargado, y OpenGL no puede arrancar. `nvidia-smi` informa entonces de
`Driver/library version mismatch`. Reinicia el ordenador. Una pantalla X remota
(`ssh -X`), una máquina virtual sin aceleración 3D o un controlador que falta
también lo provocan. Para ver el motivo que da JavaFX, inicia Editora desde un
terminal con `-Dprism.verbose=true` en sus opciones de Java.

## Restablecer o aislar tu configuración

- **Restablecer valores predeterminados** en **Ajustes → Avanzado** restablece
  todas las preferencias, incluida la elección del mapa de teclado, que vuelve a
  Emacs. El zoom del texto se conserva, y tus reasignaciones de teclas quedan
  guardadas con el mapa de teclado en el que las hiciste, así que se vuelven a
  aplicar cuando vuelves a él.
  Las preferencias anteriores se guardan antes como
  `settings.json.before-reset-<date>.bak` en la carpeta de configuración, y la
  barra de estado nombra el archivo; cópialo encima de `settings.json` con
  Editora cerrado para deshacer el restablecimiento.
- **Exportar configuración…** comprime la carpeta de configuración activa en un
  zip para una copia de seguridad o un informe de error.
- Ejecuta con `--dev` o `--config-dir <path>` para usar una configuración
  aparte sin tocar la de tu día a día. Consulta
  [Configuración](/docs/configuration) y la
  [referencia de la línea de comandos](/docs/cli).
