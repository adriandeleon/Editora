---
title: Archivos remotos (SFTP)
description: "Edita archivos en un host SSH y ejecuta allí Git, compilaciones, servidores de lenguaje y depuradores, en un contenedor o en WSL."
source: 7f8a20a4bcd7
---

Editora puede editar archivos en un host remoto por **SSH/SFTP**. Una carpeta remota
se abre como proyecto en su propia ventana, y desde ahí la edición, el resaltado de
sintaxis, la búsqueda, los marcadores, las notas y la vista previa funcionan a través de la red. Guardar
escribe directamente de vuelta, sin ningún diálogo cuando la copia del servidor no ha cambiado. Si
cambió desde que abriste o guardaste por última vez el archivo, Editora pregunta antes de
sobrescribirla.

En un host al que permites ejecutar comandos, las herramientas que maneja Editora se ejecutan **en ese
host**, por la misma conexión SSH: Git y `gh`, ripgrep, compilaciones, pruebas y
Ejecutar, las [herramientas externas](/docs/external-tools), los servidores de lenguaje, los depuradores y
la vigilancia de cambios externos. Consulta
[Qué funciona en remoto y qué no](#what-works-remotely-and-what-doesnt).

Un proyecto de este equipo también puede ejecutar sus herramientas en otro sitio mientras editas
sus archivos aquí: en un contenedor de Docker o Podman en el que está montada la carpeta (consulta
[Herramientas en un contenedor](#tools-in-a-container)) o, en Windows, en la
distribución de WSL que contiene la carpeta (consulta
[Herramientas en WSL (Windows)](#tools-in-wsl-windows)).

O bien el proyecto se queda en este equipo y solo sus programas se ejecutan en un host: un
[despliegue](/docs/deployments) copia lo que cambió a una carpeta de allí antes de
cada ejecución, y después ejecuta, compila y depura el programa en esa copia.

## Conectarse

| Acción | Comando |
| --- | --- |
| Conectarse a un host | `remote.connect` |
| Gestionar las conexiones guardadas | `remote.manageConnections` |
| Abrir un archivo remoto por URI | `remote.openFile` |
| Desconectar | `remote.disconnect` |

![El diálogo Conectar a SFTP sobre el editor, con los campos Servidor, Puerto, Usuario, Autenticación, Archivo de clave, Secreto y Ruta](/screenshots/docs/remote-connect.png "Conexión a un host por SFTP.")

`remote.connect` (*Remoto: Conectar a SFTP…*) abre un formulario para el host, el puerto,
el usuario, el método de inicio de sesión y la carpeta que se abrirá (vacía es la carpeta personal). El
formulario no tiene campo de contraseña: la contraseña, la frase de contraseña de una clave o un código 2FA se
piden mientras se inicia la sesión, cuando el servidor o la clave los necesitan (consulta
[Autenticación](#authentication)). Si todo va bien, la carpeta remota se abre como un
[proyecto en su propia ventana](#remote-folders-as-projects), con la ventana de herramientas Proyecto
mostrando su árbol. La ventana desde la que te conectaste se queda como estaba. Con
los proyectos desactivados (Ajustes → Espacio de trabajo), la carpeta se monta en su lugar como el
árbol Proyecto de la ventana actual. Las conexiones se recuerdan en
`connections.json`.

### Hosts de tu configuración de SSH

Cuando `~/.ssh/config` nombra hosts, el formulario tiene un botón **Desde ssh config**
que los enumera: cada nombre de host individual de una línea `Host`, en el orden del archivo (los patrones
como `*.example.com` quedan fuera). Elige uno, o escribe un nombre que la configuración
conozca, y el formulario muestra bajo los campos lo que la configuración dice de él, como
`From ~/.ssh/config: HostName … · ProxyJump … · IdentityFile …`, y rellena
sus campos **Usuario** y **Puerto** hasta que escribas tú mismo en ellos.

El inicio de sesión sigue entonces la configuración como lo hace `ssh`:

- **HostName**, **Port** y **User** deciden adónde va y con qué usuario.
- **ProxyJump** se conecta primero a través del host de salto. La clave del host de salto
  también se comprueba con `known_hosts`, y se pregunta por ella de la misma forma si es
  nueva.
- Las claves **IdentityFile** las ofrece un inicio de sesión Automático, antes de las claves
  predeterminadas; **IdentitiesOnly yes** deja fuera las claves predeterminadas.
- **IdentityAgent** elige el [agente SSH](#ssh-agent).
- Las líneas **Include** se siguen, también con comodines (`Include conf.d/*`, también en
  Windows). Un nombre relativo está bajo `~/.ssh`, y los archivos de un comodín se leen en
  orden alfabético.

Las secciones `Match` se omiten, ya que Editora no puede evaluar sus condiciones,
y se lee el resto del archivo; las opciones definidas solo en una sección `Match` no
se aplican. `ProxyCommand` no está admitido. Una configuración que no se puede leer en absoluto se
ignora, y la conexión continúa como si no hubiera ninguna. El archivo, y cada
archivo que incluye, se vuelve a leer cuando cambia.

![El formulario Conectar a SFTP sobre shelf.py: el host staging elegido en el menú Desde ssh config, Puerto 2222 y Usuario ada rellenados a partir de la configuración, inicio de sesión Automático (como ssh), Ruta /srv/shelf y, bajo los campos, la línea From ~/.ssh/config: HostName staging.example.com · IdentityFile /home/ada/.ssh/id_ed25519](/screenshots/docs/remote-ssh-config.png "Un host de ~/.ssh/config: el formulario muestra lo que la configuración dice de él.")

### Cuando una conexión falla

Una conexión que falla dice por qué, en un diálogo con consejos y el mensaje
subyacente:

- **No se pudo llegar a** ese host: no existe ese nombre, no hay nada escuchando en el puerto
  o no hay ruta desde esta red.
- El host **no respondió a tiempo**.
- **La clave de host de** ese host **ha cambiado**: consulta
  [Verificación de la clave de host](#host-key-verification).
- El host **no aceptó el inicio de sesión**: no se aceptó ninguna de las formas probadas.

Cualquier otra cosa dice **No se pudo conectar a** ese host, con el
mensaje del servidor. Cancelar una pregunta del inicio de sesión, o rechazar la clave de un host nuevo, solo dice
**Inicio de sesión en** ese host **cancelado** en la barra de estado.

**Desconectar** cierra todas las conexiones de la ventana, no solo la montada,
y cierra la propia conexión SSH en lugar de solo su canal de archivos. Cuando
hay pestañas remotas con cambios sin guardar, las nombra y pregunta antes; sus pestañas siguen
abiertas pero no se pueden guardar hasta que vuelvas a conectarte.

## Carpetas remotas como proyectos

Una carpeta remota es un proyecto como uno local: aparece junto a tus otros
proyectos en el selector de proyectos (`project.switch`), y tiene su propia ventana,
sus propias pestañas y disposición guardadas, y su propia [confianza](/docs/trusted-folders).
Una carpeta de un servidor y una carpeta local con la misma ruta reciben la confianza
por separado.

Conectarse a una carpeta remota desde otra ventana inicia sesión una sola vez. La ventana del
proyecto se queda con
la conexión con la que acabas de iniciar sesión, así que la contraseña o la frase de contraseña se piden
una vez, y un servidor que exige un código 2FA de un solo uso necesita solo uno. Cerrar
la ventana desde la que te conectaste deja conectada la ventana del proyecto. Solo cuando
la ventana desde la que te conectaste aún tiene pestañas abiertas en ese host conserva su
conexión, y entonces la ventana del proyecto inicia sesión por su cuenta.

Volver a abrir un proyecto remoto, desde el selector de proyectos o cuando Editora restaura
sus ventanas al arrancar, abre su ventana y muestra el formulario de conexión rellenado
para su host, ya que tu contraseña o frase de contraseña nunca se guarda. Hasta que
se conecta, la ventana de herramientas Proyecto dice **Sin conexión con** el host, con un
botón **Reconectar**. Las pestañas que tenías abiertas vuelven cuando vuelve la conexión,
con sus cursores.

Lo mismo aparece cuando se pierde la conexión y después de **Desconectar**.
Editora pregunta al servidor si sigue ahí cada 30 segundos y se rinde
tras tres preguntas sin respuesta, así que una red que corta la conexión en silencio se
detecta en un minuto y medio aproximadamente, en lugar de cuando salte el
tiempo de espera TCP del sistema.

![Una ventana de proyecto para la carpeta remota shelf: el árbol Proyecto enumera sus archivos Python, test_shelf.py está abierto en el editor con una nube en su pestaña y la barra de estado muestra SFTP y No Git](/screenshots/docs/remote-project.png "Una carpeta remota abierta como proyecto en su propia ventana.")

## Sitios guardados

Los sitios guardados tienen tres superficies además del selector de la paleta:

- Una ventana de herramientas **Sitios remotos** (`tool.remote`; `M-g r` en el mapa de teclado Emacs) que enumera cada sitio
  guardado, con Nuevo, Conectar y Eliminar.
- Una página **Ajustes → Remoto** (`remote.settings`) para añadir, editar y eliminar
  sitios: etiqueta, host, puerto, usuario, método de autenticación y ruta de la clave y, en **Este
  host**, si el host puede [ejecutar comandos](#allowing-a-host-to-run-commands)
  y qué comandos de herramientas usar allí.
- Una lista de conexión rápida **Sitios remotos** en la [página de bienvenida](/docs/workspace).

Elegir un sitio abre el formulario de conexión ya rellenado. La contraseña o la frase de contraseña de la
clave se piden en cada inicio de sesión que las necesita, y nunca se guardan.

En la página de Ajustes, cada campo se guarda al salir de él o al pulsar Enter;
no hay botón Guardar. Un valor que no puede funcionar pone su campo en rojo, con el
motivo en su descripción emergente, y el sitio conserva sus últimos valores válidos hasta que lo corrijas:
**Puerto** admite un número de 1 a 65535 (vacío significa 22), **Servidor** admite solo
el nombre o la dirección del servidor (sin espacios, sin `user@`, sin puerto y sin `sftp://`),
y **Usuario** no admite espacios, `@` ni `:`. Un **Archivo de clave** escrito como
`~/.ssh/...` se guarda con tu carpeta personal ya completada, y **Examinar…** se abre
en `~/.ssh`. Un archivo de clave que no se puede leer se marca con una advertencia pero se conserva,
ya que la clave puede estar en una unidad que aún no está montada. **Conectar…** guarda
lo escrito y abre el formulario de conexión del sitio seleccionado. **Eliminar** pregunta
primero **¿Eliminar «*sitio*»?**; Cancelar es el botón predeterminado.

## Autenticación

La opción **Autenticación** del formulario decide qué puede usar el inicio de sesión:

- **Automático (como ssh)**, el predeterminado, inicia sesión como lo hace `ssh`: primero las
  claves que guarda tu [agente SSH](#ssh-agent), después las claves `IdentityFile`
  que `~/.ssh/config` nombra para el host, después las claves predeterminadas de `~/.ssh` que
  existan (`id_ed25519`, `id_ecdsa`, `id_rsa`, salvo que la configuración diga
  `IdentitiesOnly yes`), y después una contraseña o las propias preguntas del servidor, si
  el servidor las ofrece.
- **Archivo de clave privada** ofrece solo esa clave: ni agente ni otro archivo de clave. Un
  servidor que pide un código 2FA después de la clave sigue recibiendo sus preguntas.
- **Contraseña** inicia sesión con una contraseña y las propias preguntas del servidor, y
  no ofrece ninguna clave.

Los secretos nunca se guardan, solo los datos de la conexión (host, usuario, última ruta
y qué método usar). Una contraseña o frase de contraseña que escribes nunca se escribe
en disco, y tanto ella como las claves se descartan de la sesión SSH en cuanto
termina el inicio de sesión.

Funcionan las claves de todos los tipos que genera `ssh-keygen`, ed25519 (su tipo predeterminado) incluido, y
también un servidor que ofrece solo una clave de host ed25519.

### Preguntas durante un inicio de sesión

Lo que necesita un inicio de sesión se pide en un diálogo **Iniciar sesión**, en el momento en que el
servidor o la clave lo necesitan, igual que `ssh` pregunta en el terminal:

- **Contraseña de** *usuario@host*, cuando el servidor quiere una contraseña.
- **Frase de contraseña de la clave** *archivo*, solo cuando una clave resulta estar cifrada
  y está a punto de usarse.
- Las propias preguntas del servidor, como un código 2FA o de un solo uso o una respuesta de Duo,
  con sus propias palabras, cada una en su propio campo. Una respuesta se oculta mientras escribes
  salvo que el servidor diga que puede mostrarse.

Una respuesta que no se acepta se vuelve a pedir, y el diálogo dice **No se aceptó.
Inténtalo de nuevo.** Solo la misma pregunta hecha otra vez cuenta como un
reintento: un servidor que pregunta por rondas (una contraseña y después un código) muestra la pregunta del código
como una nueva. Una contraseña y la frase de contraseña de cada clave tienen tres
intentos. Cancelar una frase de contraseña omite esa clave y el inicio de sesión continúa con la siguiente forma
de entrar. Cancelar una contraseña o una pregunta del servidor termina el inicio de sesión, y solo la
barra de estado lo dice. Una pregunta que queda sin responder durante dos minutos cuenta como
cancelada, y su diálogo se cierra; la pregunta de la clave de host hace lo mismo. Un servidor que pide una contraseña nueva porque la anterior caducó
no está admitido: el inicio de sesión falla.

El tiempo que pasas respondiendo, incluidos la pregunta de la clave de host y el toque de una llave de
seguridad, no cuenta para el límite de tiempo del inicio de sesión, así que un código leído en un
teléfono no hace que la conexión agote el tiempo.

### Agente SSH

Un inicio de sesión Automático usa las claves que guarda tu agente SSH, antes de cualquier archivo de clave:
`ssh-agent`, 1Password, Secretive, gpg-agent o el agente OpenSSH de Windows. Así, una
clave en una llave de seguridad (FIDO) o una tarjeta inteligente, o una guardada en un
gestor de contraseñas, inicia sesión, y una clave que el agente ha desbloqueado no necesita frase de contraseña.
Esperar el toque de una llave de seguridad o la aprobación de un gestor de contraseñas no
hace que el inicio de sesión agote el tiempo.

El agente se encuentra como lo encuentra `ssh`:

1. El `IdentityAgent` del host en `~/.ssh/config`, cuando nombra uno: una ruta de
   socket (puede empezar por `~` y usar `%d` para tu carpeta personal y `%u` para
   tu nombre de usuario), `SSH_AUTH_SOCK`, o una variable como `$MY_AGENT_SOCK`.
   `IdentityAgent none` desactiva el agente para ese host.
2. Si no, `$SSH_AUTH_SOCK`.
3. Si no, en Windows, la tubería del agente OpenSSH
   (`\\.\pipe\openssh-ssh-agent`), que 1Password también puede servir.

Un agente que no está en ejecución se pasa por alto sin avisar, y el inicio de sesión continúa con
los archivos de clave. Cuando un inicio de sesión Automático pasa por un host de salto `ProxyJump`,
el host de salto también inicia sesión con el agente. Los inicios de sesión con Archivo de clave privada y Contraseña
nunca consultan al agente, y el agente nunca se reenvía al servidor.

## Verificación de la clave de host

Editora verifica la clave de host del servidor con `~/.ssh/known_hosts`, el
archivo predeterminado que usa `ssh`, así que un host que ya aceptaste en el terminal
se conecta sin preguntar. Los nombres de host se comparan como lo hace `ssh`, sin distinguir
mayúsculas y minúsculas, incluidas las entradas con hash. Es el único archivo que se lee: un `UserKnownHostsFile`
de tu configuración de SSH y el `ssh_known_hosts` de todo el sistema no se leen, así que un host
conocido solo allí pregunta una vez. Un host al que nunca te has conectado muestra su huella y te pregunta
primero (**Clave de host desconocida**); **Conectar** guarda la clave en `known_hosts`, así que
no se te vuelve a preguntar, y rechazarla termina la conexión con solo una nota en la
barra de estado. A través de un `ProxyJump`, la clave del host de salto se comprueba de la misma forma.

Un host cuya clave ha **cambiado** se rechaza directamente, sin ningún botón para
dejarlo pasar, ya que una clave cambiada es justo el aspecto de un intento de suplantación.
El error lo dice, y da el comando que elimina la entrada antigua
(`ssh-keygen -R host`, o `ssh-keygen -R [host]:port` para un puerto distinto del
22) para cuando el servidor se reinstaló o su clave se sustituyó a propósito.

![La pregunta Clave de host desconocida: no se puede establecer la autenticidad del host staging.example.com, la huella de su clave ssh-ed25519, el consejo de compararla con la del servidor antes de conectarse y los botones Cancelar y Conectar](/screenshots/docs/remote-host-key.png "La primera conexión a un host pregunta por su clave.")

## Qué funciona en remoto y qué no

Las funciones de archivo siempre funcionan en una carpeta remota: edición, resaltado, buscar
y reemplazar, Buscar en archivos, marcadores, notas, vista previa y PDF o impresión. Los archivos
recientes conservan los archivos remotos y los vuelven a abrir cuando la conexión está abierta.

Todo lo que ejecuta un programa necesita el permiso del host para ejecutar comandos.
Cuando un host lo tiene, esas herramientas se ejecutan **en el host**, con la cuenta con la que
iniciaste sesión, cada una en su propio canal de la misma conexión SSH. No se
instala nada allí.

### Permitir que un host ejecute comandos

La primera vez que abres una carpeta en un host, Editora pregunta una vez: **¿Ejecutar comandos
en** ese host? La pregunta nombra el host y la cuenta, y dice que el
servidor de lenguaje de Java guarda allí su índice en `~/.cache/editora`.

- **Permitir** se recuerda para ese host (usuario, host y puerto), junto a los
  sitios guardados.
- **Ahora no** se respeta hasta que reinicias Editora; las funciones de archivo siguen
  funcionando.

Para retirar el permiso de un host, abre **Ajustes → Remoto**
(`remote.settings`), elige el sitio y desmarca **Permitir ejecutar comandos en este
host** en **Este host**. Ahí es también donde puedes permitir un host al que dijiste
Ahora no. Los cambios llegan a todas las ventanas abiertas a la vez: Git, los servidores de lenguaje y
la vigilancia de cambios externos se inician o se detienen según corresponda.

Eliminar un sitio en Ajustes → Remoto ofrece olvidar también el permiso del host
(**Olvidar también que Editora puede ejecutar comandos en** el host, marcada), cuando
el host estaba permitido y ningún otro sitio guardado lo usa; volver a conectarse pregunta entonces
primero. Eliminar un sitio desde la ventana de herramientas Sitios remotos, o dejar esa casilla
sin marcar, conserva su respuesta y sus comandos de herramientas, así que volver a añadirlo ni pregunta
de nuevo ni los pierde.

El interruptor para todos los hosts es **Ejecutar comandos en el host remoto** en
Ajustes → Remoto, bajo los sitios guardados, también **Remoto: Alternar la ejecución
de comandos en el host**
(`remote.toggleExecution`). Está activado por defecto; desactivado, ningún host ejecuta
nada, se le haya permitido o no, y la sección **Este host** de cada sitio
aparece atenuada. Volver a activarlo con una carpeta remota abierta
pregunta por ese host si aún no se ha permitido. El mismo interruptor cubre los
[contenedores](#tools-in-a-container) y las [distribuciones de WSL](#tools-in-wsl-windows):
mientras está desactivado, las herramientas de un proyecto se ejecutan en este equipo.

Lo que cubre el permiso son las herramientas que Editora ya maneja, enumeradas abajo,
y el [Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl),
que abre un shell en el host cuando lo pides. Editora no inicia un
agente de IA en el host. Solo escribe en el host
donde escriben esas herramientas, además de `~/.cache/editora` (el índice del servidor de lenguaje de Java,
el plugin java-debug y las clases compiladas para depurar).

### Qué se ejecuta en el host

| Función | En un host que puede ejecutar comandos |
| --- | --- |
| [Git](/docs/git) | Estado, barras de cambios, historial, blame, preparación (también de bloques sueltos), commit, ramas, stashes, fetch / pull / push, clone e init, todo con el `git` del host y las credenciales del host. El fetch automático funciona como en un repositorio local. Blame usa el `.git-blame-ignore-revs` del repositorio, y las acciones de Git del árbol Proyecto sobre un repositorio anidado, un submódulo o un árbol de trabajo actúan sobre ese repositorio. |
| [GitHub](/docs/github) | El propio `gh` del host, con la sesión iniciada allí. Los enlaces se abren en tu navegador local. |
| [Buscar en archivos](/docs/navigation#find-in-files) | El ripgrep del host busca en la carpeta con un solo comando, cuando *Usar ripgrep si está disponible* está activado y el host tiene `rg`. Si no, cada archivo se lee por SFTP. |
| Archivos de [Buscar en todas partes](/docs/navigation#search-everywhere) | El host enumera los archivos del proyecto, omitiendo los ignorados como en un proyecto local. No hay símbolos para un proyecto remoto. |
| [Ejecución, compilaciones y pruebas](/docs/run-debug#running-on-a-remote-host) | Ejecutar sobre un archivo (un script de shell con el intérprete que nombra su shebang en el host, un script de Python con el venv del proyecto en el host), una clase principal, configuraciones de script / make / npm, con salida, entrada y Detener como en local; y compilaciones y ejecuciones de pruebas de Maven, Gradle, npm, Cargo y Go, con salida y Detener (la consola Salida no admite entrada). La compilación Maven de una clase principal se ejecuta en el host y se va mostrando en la consola Ejecutar. |
| [Servidores de lenguaje](/docs/lsp) | Cada servidor se ejecuta en el host: autocompletado, ayuda flotante, diagnósticos, ir a la definición, renombrar y lo demás. En una carpeta en la que no confías, los servidores que cargan la compilación del proyecto esperan, como en local ([detalles](/docs/lsp#servers-that-load-a-projects-build)). |
| [Depuración](/docs/debugging) | Python (debugpy), JavaScript (vscode-js-debug) y Java (java-debug en el `jdtls` del host). |
| [Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl) | Un terminal real en el host, en la carpeta del proyecto, con [integración del shell](/docs/terminal#shell-integration). Abrir terminal aquí sobre una carpeta remota lo abre allí. Una conexión caída conserva el texto de la pestaña y ofrece Reconectar. |
| Cambios externos | La carpeta del proyecto se vigila en el host, así que un `git pull` o una compilación allí actualiza el árbol Proyecto, Git, los servidores de lenguaje y un archivo abierto que haya cambiado. Un host con `inotifywait` avisa al instante; los demás se comprueban cada pocos segundos. |

Las herramientas son las que encuentra el propio `PATH` del host. Cuando encuentra la equivocada,
o ninguna, define el comando para ese host en **Ajustes → Remoto → Este host**:
**Git**, **GitHub CLI**, **ripgrep**, **Carpeta del JDK**, **Maven**, **Node.js**,
**Python para Ejecutar y pruebas**, **Python para depurar**, **Depurador de JavaScript
(vscode-js-debug)**, **JAR del plugin java-debug** y **Servidores de lenguaje**, una línea
`server = command` por servidor (por ejemplo
`python = basedpyright-langserver --stdio`). Los comandos y las rutas son los que conoce
el host; un cambio se aplica al siguiente comando o servidor que se inicie allí.
**Maven** es el `mvn` que ejecuta una compilación Maven en ese host cuando el proyecto no tiene
wrapper; la resolución del classpath de Ejecutar y la compilación previa a un lanzamiento también lo usan,
y escriben el classpath que resuelven en un archivo del `/tmp` del host.
**Python para Ejecutar y pruebas** se usa cuando el proyecto no tiene venv en el host
y no se eligió ningún intérprete para él; si se deja vacío, normalmente el `python3` del host
ejecuta los archivos Python (el orden completo está en
[Ejecutar en un host remoto](/docs/run-debug#running-on-a-remote-host)).
Los ajustes que nombran programas de este equipo, como tu comando de Git local o el
JDK predeterminado, nunca se envían a un host.

Los comandos se ejecutan con el entorno de inicio de sesión de la cuenta: el `PATH` y la configuración regional de su
shell de inicio de sesión, y cada variable que exporta su perfil de inicio de sesión (`~/.bash_profile`,
`~/.zprofile` o `~/.profile`), como `JAVA_HOME`, `MAVEN_OPTS`,
`GOPATH` o la de un gestor de versiones. Las variables que pertenecen a la propia
sesión de inicio (el prompt, el historial, `SSH_*`, la pantalla) quedan fuera.

### Solo en local

Esto funciona solo con archivos de este equipo, permita lo que permita un host:

- [Historial local](/docs/local-history)
- el [cliente HTTP](/docs/http-client) y la
  [vista previa en vivo de HTML](/docs/html-live-preview): un archivo HTML remoto no tiene globo,
  y los comandos de Vista previa HTML dicen que está en un host remoto
- *Mostrar en el explorador de archivos* y *Guardar como administrador*
- seguir un [archivo de registro](/docs/log-viewer) que crece abierto desde el host; para
  seguir uno en un host, usa **Registro: Abrir flujo de registro…** con
  [Archivo por SSH](/docs/log-viewer#live-logs-from-other-places)
- el `.editora/settings.json` confirmado de un proyecto
- Ir a símbolo del proyecto, que tendría que leer cada archivo fuente a través de la
  red
- el servidor de lenguaje de Astro, y la depuración de lenguajes distintos de Python,
  JavaScript y Java

### Hosts con los que funciona

Los comandos remotos funcionan con servidores **OpenSSH**, en Linux y en macOS (donde
Sesión remota lo es), y con **dropbear**. El shell de inicio de sesión de la cuenta debe ser
un shell POSIX (`sh`, `bash`, `dash`, `zsh`); los hosts Windows y los shells de inicio de sesión fish o csh
no están admitidos. Detener termina un programa junto con todo lo que
inició (en dropbear, cuando el host tiene `setsid`), y una conexión perdida también lo termina
en el host.

## Guardar

- **Guardar** escribe de vuelta en el servidor, y pregunta antes cuando la copia del servidor cambió
  desde que la abriste o la guardaste por última vez.
- Un archivo **sin permiso de escritura** en el servidor se abre en
  [modo Visualización](/docs/editing#read-only-and-view-mode). Nunca se sustituye
  sin avisar: Guardar pregunta antes, y el guardado automático no lo escribe.
- **Guardar como** en una pestaña remota escribe una **copia local**, y la pestaña pasa a ser ese
  archivo local. Esto también funciona cuando la conexión ya no está, así que el trabajo remoto
  sin guardar siempre se puede conservar.
- Un archivo remoto sigue el [`.editorconfig`](/docs/editorconfig) que tiene por encima en
  el host, incluido su charset, como un archivo local. Sin él, un archivo en
  una codificación distinta de UTF-8 necesita que se
  [elija su codificación](/docs/workspace#file-encodings) con *Búfer: Reabrir con
  codificación…* o *Guardar con codificación…*. La elección se recuerda para ese archivo,
  como para uno local.
- Un archivo Markdown remoto se revisa con la
  [configuración de markdownlint](/docs/markdown#project-configuration) que tiene por encima en el
  host, como un archivo local. Lo que contienen las carpetas de un host se recuerda durante un minuto; una
  configuración guardada en Editora se aplica al instante.

Las notas personales de un archivo remoto se guardan bajo la ruta con la que lo abriste, no
el destino de un enlace simbólico, así que un archivo abierto a través de un enlace simbólico y por su ruta
real tiene un conjunto de notas distinto para cada una.

## Entre bastidores

Una ruta remota es un `java.nio.file.Path` real sobre un sistema de archivos SFTP, así que el mismo
código de abrir, guardar, enumerar y buscar funciona sin cambios. El transporte es Apache
MINA SSHD. Los guardados usan un renombrado atómico en el servidor cuando el host lo admite. Si no
se puede completar una sustitución segura, Editora conserva la copia remota anterior
en lugar de arriesgarse a dejar un archivo parcial.

Todas las ventanas se conectan a través de un único cliente SSH compartido, que es lo que permite que una
conexión con la sesión iniciada pase a la ventana del proyecto; aun así, cada ventana comprueba
las claves de host y hace sus preguntas de inicio de sesión por su cuenta. Editora llega al agente SSH
por su socket Unix o, en Windows, por su tubería con nombre, sin biblioteca nativa,
y no ofrece al servidor reenvío del agente.

## Herramientas en un contenedor

Una carpeta de proyecto de este equipo que está montada (bind mount) en un contenedor **Docker**
o **Podman** en ejecución puede ejecutar sus herramientas **dentro del contenedor**: Git
y `gh`, Ejecutar, compilaciones y pruebas, servidores de lenguaje y depuradores, cada uno con el
`PATH`, el entorno y el usuario propios del contenedor. Los archivos se quedan donde están y
los editas aquí como en cualquier proyecto local; solo se mueven los comandos.

### Qué contenedor

- **El dev container del proyecto.** Cuando la carpeta del proyecto tiene una
  configuración de dev container (`.devcontainer/devcontainer.json`, `.devcontainer.json`, o una
  carpeta `.devcontainer`) y la CLI de Dev Containers o VS Code ha iniciado un
  contenedor para ella, Editora encuentra ese contenedor por la carpeta para la que se inició.
  Un proyecto sin esa configuración nunca se busca, así que abrirlo
  no ejecuta ningún comando del motor.
- **Un contenedor que eliges.** **Contenedores: Ejecutar las herramientas de este proyecto en un
  contenedor…** (`container.attach`) enumera los contenedores en ejecución, y el que
  eliges se recuerda para la carpeta del proyecto.

En ambos casos, uno de los bind mounts del contenedor tiene que cubrir la carpeta del proyecto;
un volumen con nombre no cuenta. Si eliges uno que no la cubre, Editora dice que el
contenedor no está en ejecución o no monta la carpeta. El comando funciona en la ventana de un
proyecto de este equipo; en cualquier otro sitio te pide que abras uno primero.

Editora busca el contenedor cuando se abre el proyecto, y otra vez cuando su
ventana vuelve al frente (como mucho cada 30 segundos), así que un dev container
iniciado o detenido entretanto se detecta. La barra de estado avisa cuando las herramientas del
proyecto empiezan a ejecutarse en un contenedor, y cuando vuelven a ejecutarse en este equipo.
Los comandos se ejecutan como el `remoteUser` (o `containerUser`) del dev container, o si no como
el propio usuario de la imagen.

### Permitir un contenedor

La primera vez que las herramientas de un proyecto podrían ejecutarse en un contenedor, Editora pregunta una vez
(**Ejecutar herramientas en un contenedor**) si ejecutarlas allí. La pregunta nombra el
contenedor, la carpeta y el comando del motor, y dice que Editora guarda
allí archivos de trabajo en `~/.cache/editora`.

- **Permitir** se recuerda para ese contenedor, por nombre, junto con las respuestas de los hosts
  en `connections.json`.
- **Ahora no** mantiene las herramientas del proyecto en este equipo, y no se vuelve a preguntar
  hasta que reinicias Editora.

Elegir un contenedor con *Ejecutar las herramientas de este proyecto en un contenedor…* es el
propio consentimiento, así que no pregunta nada.

**Contenedores: Ejecutar las herramientas de este proyecto aquí** (`container.detach`) da marcha atrás:
olvida el contenedor elegido para el proyecto, retira el consentimiento, y las
herramientas vuelven a ejecutarse en este equipo. Por un dev container que dejas de esta forma no se vuelve a
preguntar hasta que reinicias Editora.

Hasta que se permite un contenedor, y mientras
[Ejecutar comandos en el host remoto](#allowing-a-host-to-run-commands) está desactivado, las
herramientas del proyecto se ejecutan en este equipo, como en cualquier carpeta local.

### Qué se ejecuta en el contenedor

| Función | En un contenedor |
| --- | --- |
| [Git](/docs/git) | Todo lo que hace Git, con el `git` del contenedor y la configuración y las credenciales del contenedor. Los ajustes de ignore-revs de blame funcionan como en un host SSH. |
| [GitHub](/docs/github) | El propio `gh` del contenedor, con la sesión iniciada allí. |
| [Ejecución, compilaciones y pruebas](/docs/run-debug#running-in-a-container-or-wsl) | Ejecutar sobre un archivo, una clase principal, configuraciones de ejecución, con salida, entrada y Detener como en local; y compilaciones y ejecuciones de pruebas de Maven, Gradle, npm, Cargo y Go, con salida y Detener (la consola Salida no admite entrada). Java es el del propio contenedor. |
| [Servidores de lenguaje](/docs/lsp#language-servers-in-a-container-or-wsl) | Cada servidor se ejecuta en el contenedor, el que encuentra su `PATH`. El jdtls de Java guarda su índice en el contenedor. En una carpeta en la que no confías, los servidores que cargan la compilación del proyecto esperan, como en local ([detalles](/docs/lsp#servers-that-load-a-projects-build)). |
| [Depuración](/docs/debugging-adapters#debugging-in-a-container-or-wsl) | Python (debugpy), JavaScript (vscode-js-debug) y Java (java-debug en el jdtls del contenedor), como en un host SSH. |
| [Herramientas externas](/docs/external-tools#running) | Cada herramienta, con las rutas del contenedor en sus macros. |

Las herramientas son las que encuentra el `PATH` del contenedor; los comandos de herramientas por host
de **Ajustes → Remoto → Este host** pertenecen a los sitios SSH guardados. Los ajustes que
nombran programas de este equipo, como tu comando de Git local o el JDK predeterminado,
no se usan en un proyecto cuyas herramientas se ejecutan en un contenedor.

Todo lo que lee los archivos trabaja con ellos aquí, como en cualquier proyecto local:
la edición, la búsqueda (Buscar en archivos usa el ripgrep de este equipo), el Historial local y
la vigilancia de cambios externos, ya que una carpeta montada con bind mount es de este
equipo.

### Puertos y depuradores

Un depurador que escucha en un puerto dentro del contenedor, como vscode-js-debug
o el puerto de depuración de Java que abre jdtls, se alcanza desde aquí sea cual sea la
red del contenedor, incluidos Podman sin root y Docker Desktop. Para cada
conexión, Editora ejecuta un pequeño relé en el contenedor, que necesita uno de
`nc`, `bash` o `python3`. La mayoría de las imágenes tienen al menos `bash`; en una que no tenga ninguno de
los tres, no se puede alcanzar el puerto y la sesión de depuración informa del motivo.

### Los archivos de Editora en el contenedor

Editora guarda sus archivos de trabajo en `~/.cache/editora` en la carpeta personal del contenedor:
el índice del servidor de lenguaje de Java, el plugin java-debug que incluye, las clases que
compila para depurar un archivo Java fuera de un proyecto y la configuración de ignore-revs
de blame. Así el índice sobrevive a un reinicio de Editora, y Depurar funciona con un
archivo Java suelto y con el propio plugin java-debug de Editora, como en un host SSH. La
carpeta dura lo que dura el contenedor: un contenedor creado de nuevo empieza
sin ella, y jdtls vuelve a construir su índice.

### Cuando Editora se detiene

Al salir normalmente, Editora detiene los programas que inició en el contenedor. Terminar
el lado de Editora de la conexión no los termina, así que si Editora se mata o
falla, el siguiente inicio detiene cualquier servidor de lenguaje, depurador, compilación o ejecución que
dejó en el contenedor, tras comprobar que el proceso sigue siendo el que Editora
inició.

### Docker o Podman

El motor es el comando **Motor de contenedores** de **Ajustes → Remoto**, en
*Ejecutar comandos en el host remoto*: `docker` (también cuando está vacío) o `podman`,
que admite los mismos argumentos. Puede ser una línea de comandos, como
`flatpak-spawn --host docker`. Editora lo ejecuta en este equipo con el `PATH`
que reconstruye a partir de tu shell de inicio de sesión, así que un motor que encuentra tu terminal también se encuentra
cuando Editora se inicia desde el escritorio.

## Herramientas en WSL (Windows)

En Windows, un proyecto dentro de una distribución de WSL, abierto por su ruta de Windows
`\\wsl.localhost\Ubuntu\home\ana\app` (o la antigua `\\wsl$\Ubuntu\…`), puede ejecutar
sus herramientas **dentro de esa distribución**: Git y `gh`, Ejecutar, compilaciones y pruebas,
servidores de lenguaje y depuradores, con las propias herramientas Linux de la distribución y
el entorno de inicio de sesión de su cuenta, en lugar de programas de Windows que leen los archivos
a través del recurso compartido. Lo que se ejecuta allí es lo mismo que en un
[contenedor](#what-runs-in-the-container).

### Permitir una distribución

La primera vez que se abre un proyecto así, Editora pregunta una vez (**Ejecutar herramientas en WSL**)
si ejecutar sus herramientas en la distribución. La pregunta nombra la
distribución y la carpeta, y dice que Editora guarda allí archivos de trabajo en
`~/.cache/editora`.

- **Permitir** se recuerda para esa distribución, junto con las respuestas de los hosts.
- **Ahora no** mantiene las herramientas del proyecto en Windows hasta que reinicias Editora.

**Contenedores: Ejecutar las herramientas de este proyecto aquí** (`container.detach`) retira la
respuesta, y las herramientas vuelven a ejecutarse en Windows. Como en los contenedores, el interruptor
[Ejecutar comandos en el host remoto](#allowing-a-host-to-run-commands) debe estar activado.

### Dentro de la distribución

Un archivo de la distribución se pasa a sus herramientas por su ruta Linux
(`/home/ana/app/…`), y un archivo de una unidad de Windows por su ruta `/mnt/c/…`
(el montaje predeterminado de las unidades en WSL). El
primer comando puede esperar mientras WSL inicia la distribución. Los archivos de trabajo de Editora,
como el índice del servidor de lenguaje de Java y el plugin java-debug, están
en `~/.cache/editora` en la carpeta personal de la distribución. El puerto de un depurador dentro de la
distribución se alcanza como en un contenedor, mediante un relé que necesita `nc`,
`bash` o `python3` allí. Si Editora se mata, el siguiente inicio detiene lo que
dejó en ejecución en la distribución, con la misma comprobación que para un contenedor.

### Cambios externos en WSL

Windows no puede vigilar una carpeta del recurso compartido `\\wsl.localhost`, así que Editora vigila
la carpeta del proyecto dentro de la distribución: un `git pull` o una compilación ejecutada
allí llega al árbol Proyecto, a Git y a los servidores de lenguaje. Con
`inotifywait` en la distribución (el paquete `inotify-tools`) los cambios se
notifican al instante; sin él, la carpeta se comprueba cada pocos segundos. Mientras las herramientas del proyecto se ejecutan en Windows, los cambios hechos fuera de Editora
en una carpeta así no se ven.
