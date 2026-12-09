---
title: Despliegues
description: "Mantén un proyecto en este equipo y ejecútalo, compílalo y depúralo en un host SSH, copiando allí lo que cambió antes de cada ejecución."
source: 9f595f4f2f43
---

Un **despliegue** te permite trabajar en un proyecto en este equipo y ejecutar sus
programas en otro: un servidor con la base de datos, una máquina con GPU, o una máquina
con el sistema operativo o la arquitectura adecuados. El código fuente se queda aquí, junto
con tus servidores de lenguaje, Git y el historial local. Antes de una ejecución, Editora copia
lo que cambió en el proyecto a una carpeta de un **host SSH**, y luego ejecuta la
configuración **allí, en esa copia**.

Es lo contrario de una [carpeta remota](/docs/remote), donde el propio proyecto
vive en el host y lo editas por SFTP. Usa una carpeta remota cuando los archivos
pertenecen al host. Usa un despliegue cuando pertenecen a este equipo y solo el programa
necesita ejecutarse allí.

Un despliegue usa la misma conexión SSH, los mismos inicios de sesión, claves de host y
[permiso para ejecutar comandos](/docs/remote#allowing-a-host-to-run-commands) que una
carpeta remota. No se instala nada en el host, y este equipo no necesita
`ssh` ni `rsync`.

## Configurar uno

Los despliegues de un proyecto aparecen en la ventana **Despliegues**: **Ejecutar →
Despliegue → Editar despliegues…** (`deploy.edit`), o **Despliegues…** junto a
**Ejecutar en** en la ventana Configuraciones de ejecución. **Añadir** crea uno y **Quitar**
elimina uno. Cada campo se guarda al salir de él; no hay botón Guardar.

| Campo | Qué contiene |
| --- | --- |
| **Nombre** | Cómo se refieren a él las configuraciones de ejecución y los comandos. Cambiarle el nombre lo cambia en todas las configuraciones que lo usan. |
| **Servidor**, **Puerto** | El servidor SSH. **Desde un sitio guardado** rellena el host, el puerto, el usuario, la autenticación y el archivo de clave a partir de uno de tus [sitios guardados](/docs/remote#saved-sites), y la carpeta a partir de la última ruta del sitio si la carpeta sigue vacía. |
| **Usuario** | La cuenta en el host. |
| **Autenticación**, **Archivo de clave** | Tus claves predeterminadas de `~/.ssh`, un archivo de clave concreto o una contraseña, como en una [carpeta remota](/docs/remote#authentication). La contraseña o la frase de contraseña se piden al abrir la conexión y nunca se guardan. |
| **Carpeta en el host** | Una carpeta absoluta que contiene la copia, como `/home/you/apps/project`. Se crea en el primer despliegue si no existe. Una carpeta que no se puede usar se señala mientras escribes ([ver más abajo](#what-a-deploy-never-does)). |
| **Excluir** | Patrones de archivos que no se envían, uno por línea ([ver más abajo](#what-is-sent)). |
| **Opciones** | **Enviar solo lo que Git sigue o seguiría (.gitignore)**, **Eliminar los archivos borrados del proyecto** y **Subir al guardar**. Las dos primeras están activadas en un despliegue nuevo. |

![La ventana Despliegues con un despliegue, staging: servidor staging.example.com, puerto 22, usuario ada, autenticación automática, carpeta en el host /srv/apps/shelf, una lista Excluir vacía y las casillas de Opciones, con los botones Desplegar ahora y Cerrar](/screenshots/docs/deployments.png "Un despliegue a un host de staging, ya rellenado.")

Los despliegues pertenecen a un proyecto de este equipo. En un proyecto remoto, o en la
ventana Sin proyecto, los comandos de despliegue indican que abras la ventana de un proyecto
local.

## Ejecutar en un despliegue

En la ventana **Configuraciones de ejecución** (`run.editConfigs`), **Ejecutar en** elige
dónde se ejecuta una configuración: **Esta máquina** (la opción predeterminada), o uno de los
despliegues del proyecto. Los selectores que enumeran configuraciones, como **Ejecutar: Configuración
de ejecución…**, lo muestran tras lo que lanza la configuración:
*com.example.App · en app-server*.

Cuando **ejecutas** una configuración que se ejecuta en un despliegue, Editora:

1. Guarda todos los archivos editados del proyecto.
2. Despliega: copia lo que cambió a la carpeta del despliegue. La consola Ejecutar
   muestra el progreso, y su primera línea es el resumen del despliegue, como
   *Desplegado en app-server: 3 enviados, 1 eliminados, 412 al día*. Detener cancela el
   despliegue después del archivo que se está enviando.
3. Ejecuta el [paso previo al lanzamiento](/docs/run-debug#a-step-before-the-launch) de la configuración,
   y luego el programa, en el host, en la copia.

Otra ejecución mientras cualquiera de estos pasos está en marcha se rechaza, y deja el
despliegue y el lanzamiento como están: Detener sigue cancelándolos.

El programa se ejecuta como lo haría en un [proyecto remoto](/docs/run-debug#running-on-a-remote-host):
con los intérpretes, el JDK, las herramientas y el entorno de inicio de sesión del host, y con la salida,
la entrada y Detener por la misma conexión. Un script, un directorio de trabajo u
otra ruta que nombra un archivo dentro del proyecto se convierte en el mismo lugar
de la copia, y una relativa es relativa a la carpeta del despliegue. El campo
**JDK** de la configuración, que sustituye al JDK predeterminado, nombra una carpeta de este equipo, así que no se
usa allí; define en su lugar la **Carpeta del JDK** del host en
[Ajustes → Remoto → Este host](/docs/remote#what-runs-on-the-host).

Los enlaces a archivos de la consola Ejecutar, como los de un stack trace, abren los archivos locales,
ya que son iguales que la copia. **Repetir última** vuelve a desplegar antes de ejecutar.

### Java en un despliegue

Una configuración Java se **compila en el host**, a partir del código copiado, con
la propia herramienta de compilación del host:

- **Maven**: el `mvn` del host compila el proyecto y da el class path
  (como en un proyecto remoto, el del `PATH` en lugar de un wrapper `./mvnw`).
- **Gradle**: el `./gradlew` del proyecto cuando tiene wrapper; si no, el
  `gradle` del host.

Un proyecto Java sin ninguno de los dos no se puede ejecutar en un despliegue, y Ejecutar lo dice. Para ejecutar
un jar compilado de otra forma, usa una configuración de script de shell que lo ejecute.

### Depurar en un despliegue

**Depurar** en una configuración Java despliega, compila en el host e inicia el
programa allí bajo el depurador, escuchando solo en el propio loopback del host.
Editora tuneliza ese puerto por la conexión SSH y se conecta a él, así que
los puntos de interrupción, el paso a paso, las variables y la pila de llamadas funcionan sobre los archivos locales, como
en cualquier [sesión de depuración de Java](/docs/java#debugging). El túnel se cierra
cuando termina el programa.

Depurar necesita un archivo Java del proyecto abierto en una pestaña, a través del cual trabaja el
depurador. Depurar en un despliegue es solo para Java.

## Qué se envía

Un despliegue envía solo los archivos cuyo **contenido** cambió desde el último despliegue
a esa carpeta. Editora recuerda, en este equipo, lo que puso allí cada despliegue,
y pide al host los tamaños y las fechas de los archivos de la carpeta en un solo comando. Así, un
despliegue en el que no cambió nada cuesta un solo viaje de ida y vuelta, y un cambio de rama que solo
tocó las fechas de los archivos no envía nada. Los archivos van como un único flujo comprimido al
`tar` del host (archivo a archivo por SFTP cuando el host no tiene `tar`), y conservan
su fecha de modificación local.

Qué archivos cuentan como del proyecto:

- Con **Enviar solo lo que Git sigue o seguiría (.gitignore)** activado, y el
  proyecto en un repositorio Git, los archivos que Git sigue más los nuevos que no
  ignora. Si no, todos los archivos de la carpeta del proyecto.
- Algunas carpetas y archivos se excluyen siempre: `.git/`, `.hg/`, `.svn/`,
  `.idea/`, `.DS_Store`, `Thumbs.db`, `target/`, `build/`, `out/`, `.gradle/`,
  `node_modules/`, `.venv/`, `venv/`, `__pycache__/`, `*.pyc`, `*.class`,
  `*.hprof`, `*~` y `*.swp`. El host compila su propio `target/` o
  `node_modules/`; los tuyos locales no se envían.
- **Excluir** añade patrones propios, escritos como líneas de `.gitignore`:
  `*.log`, `data/`, `/docs/*.pdf`. Una línea `!pattern` envía, después de todo, uno de los que se excluyen
  siempre: `!build/` envía la carpeta `build/`.

Los secretos son archivos como cualquier otro: un `.env`, un `http-client.private.env.json`
o un archivo de clave del proyecto se envía salvo que **Excluir** lo nombre, o que Git
lo ignore mientras **Enviar solo lo que Git sigue o seguiría** está activado.

Con **Eliminar los archivos borrados del proyecto** activado, un archivo que un despliegue puso en el
host y que el proyecto ya no tiene se elimina del host, junto con cualquier
carpeta que quede vacía.

**Subir al guardar** despliega cada vez que guardas un archivo del proyecto, poco
después de guardarlo, sin ejecutar nada. Un despliegue cuya subida falla no
se vuelve a intentar en cada guardado; el siguiente despliegue que funciona lo reactiva.

## Lo que un despliegue nunca hace

Un despliegue tiene cuidado con los archivos que no puso él:

- **Solo elimina los archivos propios de Editora.** Un archivo solo se elimina cuando un despliegue
  lo envió, el proyecto ya no lo tiene y la copia del host sigue siendo la que se
  envió. La salida de compilación, los registros, las subidas y cualquier otra cosa que haya creado el host nunca se
  eliminan.
- **Pregunta antes de reemplazar un archivo cambiado en el host.** Cuando un archivo que un despliegue
  envió se ha cambiado después en el host, **Cambiados en el host** lo enumera y ofrece
  **Sobrescribir** con el archivo del proyecto, **Conservar los del host**, o Cancelar.
  Un archivo que conservas se recuerda como del host: los despliegues posteriores lo dejan en paz, y
  nunca lo eliminan, mientras el archivo del proyecto se queda como estaba. Edítalo en el
  proyecto y el siguiente despliegue vuelve a preguntar. Si el host pierde el archivo, se vuelve a
  enviar.
- **Un primer despliegue en una carpeta que ya tiene archivos pregunta antes.** Cuando la
  carpeta contiene archivos que el proyecto reemplazaría, **La carpeta no está vacía** los enumera
  y **Reemplazar** sigue adelante. Los archivos que ya son iguales se conservan tal
  como están, sin volver a enviarlos.
- **Rechaza una carpeta demasiado amplia.** La carpeta debe ser absoluta, y
  no puede ser `/`, una carpeta del sistema como `/usr`, `/etc`, `/var` o `/tmp`, la
  carpeta personal de la cuenta, ni una carpeta por encima de ella. Elige una carpeta propia dentro de ella,
  como `~/apps/project`.

## Comandos

Todos están en **Ejecutar → Despliegue**. Cada uno actúa sobre el despliegue de la
configuración seleccionada en la barra de herramientas, o sobre el único despliegue del proyecto, y
si no, pregunta cuál.

| Acción | Comando |
| --- | --- |
| Desplegar ahora: poner la copia al día sin ejecutar nada | `deploy.now` |
| Comparar con lo desplegado: el archivo activo junto a su copia en el host, en el [visor de diferencias](/docs/diff-merge) | `deploy.compare` |
| Abrir terminal en el despliegue: una pestaña de [Terminal](/docs/terminal) en el host, en la carpeta del despliegue | `deploy.terminal` |
| Editar despliegues… | `deploy.edit` |

La ventana Despliegues tiene su propio botón **Desplegar ahora** para el despliegue
seleccionado en ella.

## Compartirlos

Los despliegues se guardan con las configuraciones de ejecución del proyecto, en este equipo.
**Exportar configuraciones al proyecto** (`run.exportConfigs`) los escribe en
`.editora/run-configurations.json` junto con las configuraciones, e
**Importar** (`run.importConfigs`) los recupera, como se describe en
[Compartirlas con tu equipo](/docs/run-debug#sharing-them-with-your-team). Un
despliegue no contiene ninguna contraseña ni frase de contraseña, solo el host, el usuario, el método de
autenticación, la ruta del archivo de clave y la carpeta. La ruta del archivo de clave es la de este equipo, así que
revisa [qué contiene el archivo](/docs/run-debug#what-the-file-holds) antes de
hacer commit.

## Qué necesita el host

- Un servidor **OpenSSH** o **dropbear**, en Linux o macOS, con un shell de inicio de sesión
  POSIX, como para los [comandos remotos](/docs/remote#hosts-it-works-with). Los hosts
  Windows no son compatibles.
- **`sh`**, **`find`** y **`tar`**, además de `gzip` para comprimir el flujo.
  Funcionan las versiones de GNU, BSD y BusyBox. Sin `tar`, los archivos se envían uno a
  uno por SFTP.
- Permiso para ejecutar comandos. El primer despliegue a un host que no has permitido
  pregunta **¿Ejecutar comandos en** el host?, una sola vez, como hace una carpeta remota. **Ejecutar
  comandos en el host remoto** en Ajustes → Remoto debe estar activado; mientras está
  desactivado, no se puede desplegar nada.
- Para Java, un JDK y Maven o Gradle (basta con un wrapper de Gradle en el
  proyecto).
