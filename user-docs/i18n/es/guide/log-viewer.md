---
title: Visor de registros del servidor
description: "Archivos de registro con colores por gravedad, un botón Seguir que sobrevive a la rotación, registros enormes abiertos por el final y filtros en vivo por nivel y texto."
source: 18b5e39a9d8f
---

Abre un archivo de registro y Editora cambia a un modo de registro dedicado, pensado para
leer la salida de un servidor. Está **activado de forma predeterminada** (Ajustes → Editor → Registros; actívalo o desactívalo
con *Ver: Alternar visor de registros*).

![Un registro con trazas de pila abierto en Modo Visualización: entradas ERROR teñidas de rojo, marcos de pila de Java, Python y Node, y la barra de control del registro con un filtro de nivel y un filtro de texto](/screenshots/features/log-viewer.png "Un archivo de registro en el visor de registros, con los filtros de nivel y de texto de la barra de control.")

## Qué archivos se abren como registros

Un archivo se abre en modo registro cuando su nombre indica que es un registro:

- `*.log`.
- Registros rotados: `app.log.1`, `app.log.2026-10-06` y nombres que terminan en `.old` o `.bak`.
- Nombres al estilo de Apache: `access_log`, `error_log`, también con un número de rotación.
- `syslog`, `dmesg`, `catalina.out` y `nohup.out`, también con un número de rotación
  (`syslog.1`).

Un registro que logrotate comprimió (`app.log.2.gz`, `syslog.3.gz`) también se abre,
descomprimido y de solo lectura, así que puedes filtrarlo como cualquier registro sin descomprimirlo
antes. Se muestran hasta 16 MB; si es más grande, son sus últimos 16 MB,
las líneas más recientes. Cualquier otro archivo `.gz` también se abre descomprimido y de solo lectura.
Seguir no está disponible para un registro comprimido, ya que no crece más. Los archivos
de varios ficheros (`.tar.gz`, `.zip`) no se abren de esta forma.

Un archivo de texto plano cuyo nombre no lo deja claro, como `server.out`,
`worker.err` o un archivo sin extensión (como la mayoría de `/var/log`), se comprueba
por su contenido: se abre como registro cuando bastantes de sus primeras líneas llevan un nivel o
empiezan con una marca de tiempo.

Para cualquier otro archivo, **Registro: Ver como registro** (`log.viewAsLog`) muestra el archivo actual
como registro. Es un conmutador: ejecútalo de nuevo para volver a la vista normal. Editora
recuerda la elección para ese archivo, también cuando desactivas un archivo que se
reconoció por su contenido.

## Resaltado por gravedad

Las líneas se colorean según su nivel (ERROR / WARN / INFO / DEBUG / TRACE, y FATAL
se dibuja como ERROR), tanto en el texto como
en una **barra en el borde izquierdo** que funciona incluso en registros enormes. Reconoce los formatos
habituales: Logback / Log4j, `java.util.logging`, syslog, nginx, estructurados / JSON,
zerolog y registros de acceso.

También reconoce:

- El **registrador de consola de .NET** (`trce:`, `dbug:`, `info:`, `warn:`, `fail:`,
  `crit:`).
- Un **nivel en minúsculas después de una marca de tiempo** (`2026-10-06T12:00:00Z error …`).
- **Líneas de syslog con un prefijo de nivel en el mensaje** (`… sshd[123]: error: …`).
- **klog** (Kubernetes), donde el nivel es la primera letra de la línea
  (`E1006 12:00:00.000000 …`).
- **Niveles numéricos de pino / bunyan** (`"level":50`).
- Una **clave de nivel JSON en cualquier parte de la línea** (`level`, `lvl`, `severity`,
  `levelname`), ya que las claves de una entrada JSON pueden venir en cualquier orden.
- **Registros de acceso** por código de estado: 5xx como error, 4xx como aviso.

Dentro de una línea, las partes tienen sus propios colores: la marca de tiempo, el nivel,
el id de proceso de Spring Boot y `---`, un hilo entre corchetes, el registrador, las
clases de excepción que nombra un mensaje, `Caused by:` y un marco de pila con su
ubicación `File.java:12`. Las consolas de Ejecutar y Salida colorean la salida de los programas
de la misma forma, y la filtran con la misma barra (consulta
[Ejecutar programas](/docs/run-debug)).

Fuera de esas posiciones, una palabra de nivel tiene que estar en mayúsculas, así que la palabra "error"
dentro de un mensaje no cambia el color de una línea INFO. Una línea sin nivel, como un
marco de una traza de pila, pertenece a la entrada de encima y toma el color de esa entrada.

### Avisos y errores en la barra de desplazamiento

Una franja fina sobre la barra de desplazamiento marca cada línea WARN en ámbar y cada
línea ERROR o FATAL en rojo, con todo el registro representado a lo largo de su altura, así puedes
ver dónde están los problemas sin desplazarte. Pasa el puntero sobre una marca para leer su línea, y
haz clic en ella para ir allí. Cuando hay un filtro activo, la franja marca las líneas que el filtro
conservó. Una traza de pila se marca una sola vez, en la primera línea de su entrada.

## La barra de control

El modo registro añade una barra encima del texto con estos controles, todos accesibles con Tab:

- Un botón **Seguir** con etiqueta.
- Una **lista de niveles**: *Todos los niveles*, *Trace y superiores*, *Debug y superiores*, *Info y superiores*,
  *Warn y superiores*, *Error y superiores* y *Solo Fatal*.
- Un **campo de filtro** para las entradas que mostrar.
- Un **campo de ocultar** para las entradas que ocultar.
- **Aa**, que hace que ambos campos distingan mayúsculas y minúsculas.

Mientras hay un filtro activo, la barra muestra cuánto del registro es visible, por ejemplo
*65 de 185 líneas*. **Registro: Ir al filtro** (`log.focusFilter`) lleva el teclado al
campo de filtro, y Escape vuelve al registro. Mientras el teclado está en la
barra, la tecla de Coincidir mayúsculas y minúsculas de Buscar activa y desactiva **Aa**.

La barra y los comandos de la paleta muestran el mismo estado: un nivel o un patrón establecido
con **Registro: Filtrar por nivel**, **Registro: Filtrar por patrón** o **Registro: Ocultar
entradas coincidentes** aparece en la barra.

## Seguir y registros grandes

- **Seguir** (`tail -f`): el botón Seguir de la barra de control transmite las líneas nuevas
  a medida que crece el archivo y se desplaza automáticamente al final. Sigue transmitiendo incluso mientras
  el búfer es de solo lectura.
- **Abrir por el final**: los registros muy grandes se abren de solo lectura por el final, así no
  esperas a que un archivo de varios gigabytes se cargue desde el principio.

Los registros se abren en **Modo Visualización** (solo lectura con un aviso *Activar edición*) de forma
predeterminada, ya que son para leerlos.

### Qué hace Seguir mientras lees

Las líneas nuevas se añaden sin mover el cursor ni perder tu selección. La
vista solo se queda fijada al final mientras estás al final; desplázate hacia arriba para leer y
se queda donde estás. Pausar Seguir y volver a activarlo continúa desde donde
se detuvo, así que no se omiten las líneas escritas entretanto.

Un registro que se está siguiendo no muestra el aviso "Archivo modificado en disco", y
las líneas seguidas no se registran como ediciones: la pestaña no queda sin guardar y Deshacer
no las elimina.

Seguir solo está disponible para archivos locales.

### Rotación

Seguir continúa a través de la rotación del registro. Cuando el archivo se renombra o se
trunca, Seguir espera mientras falta el archivo, después lee el archivo nuevo desde
su inicio y lo muestra en lugar del antiguo. La barra de estado indica que el registro
rotó.

Si escribiste ediciones sin guardar en el registro, una rotación no las reemplaza.
En su lugar, Seguir se detiene, con un mensaje que dice que se detuvo para conservar tus ediciones.

### El límite de seguimiento de 12 MB

Para acotar la memoria, Seguir añade como máximo **12 MB** a lo que tenía la pestaña cuando Seguir
empezó. El límite cuenta solo lo que Seguir añade, así que un registro grande que ya
estaba abierto conserva su inicio. Cuando el texto añadido supera el límite, se descartan las
líneas más antiguas y la barra de control indica *líneas antiguas descartadas*.

Una pestaña que ha descartado líneas solo contiene el final del registro, así que Editora se niega a
guardarla: guardarla truncaría el archivo en el disco.

## Registros en vivo de otros lugares

**Registro: Abrir flujo de registro…** (`log.openStream`) muestra un registro que un comando
imprime a medida que crece, en una pestaña nueva de solo lectura con los colores de nivel, los
filtros y Seguir del visor de registros. Elige de dónde viene:

| Origen | Qué se ejecuta | Qué escribes |
| --- | --- | --- |
| Contenedor… | `docker logs -f --tail 1000` (o el motor de contenedores configurado en Ajustes) | un contenedor en ejecución, elegido de una lista |
| Kubernetes… | `kubectl logs -f --tail=1000` | `pod/name`, `deploy/api -n shop` |
| Unidad de systemd… | `journalctl -f -n 1000 -o short-iso -u` | `nginx` |
| Archivo por SSH… | `ssh host tail -n 1000 -F path` | `user@host:/var/log/app.log` |
| Comando… | el comando que escribes | `docker compose logs -f api` |

Cada uno empieza con las últimas 1000 líneas. Un comando y una unidad de systemd se ejecutan donde
se ejecutan las herramientas del proyecto, que es el servidor en un proyecto remoto; los demás
se ejecutan en este equipo. Archivo por SSH usa el `ssh` de tu sistema con
`BatchMode=yes`, así que necesita una clave o un agente, no una contraseña.

Desactivar Seguir pausa la pestaña: el comando sigue ejecutándose y sus líneas nuevas esperan
(hasta 12 MB) hasta que vuelvas a seguirlo. Cerrar la pestaña detiene el comando. Cuando
el comando termina, la barra de estado lo indica con su código de salida.

## Resumen de un registro

**Registro: Resumir** (`log.summarize`) abre un informe en Markdown del registro activo
en una pestaña nueva, de todo el registro incluso mientras hay un filtro activo:

- Cuántas líneas y entradas tiene, y el periodo de tiempo que abarca.
- Cuántas entradas hay de cada nivel.
- Entradas a lo largo del tiempo: una fila por intervalo (de un segundo a un día, elegido para que
  haya como máximo 40 filas), con cuántas de ellas fueron avisos o errores,
  y una barra para ver las ráfagas de un vistazo.
- Los mensajes que más se repiten, contados por su *plantilla*: la línea sin su
  marca de tiempo y con sus números, ids hexadecimales, UUID y valores entre comillas ocultos,
  de modo que `user 41 timed out after 3000 ms` y `user 7 timed out after 2500 ms`
  cuentan como uno. Cada uno viene con la línea en la que aparece por primera vez.
- Los silencios más largos: los mayores huecos entre una línea con hora y la siguiente,
  con sus números de línea.

El informe es un archivo Markdown normal: obtén su vista previa, edítalo o guárdalo para
conservarlo.

![app.log.1 resumen.md en modo Vista previa junto a la pestaña del propio registro: una tabla con 20 líneas, 9 entradas, la primera y la última hora y una duración de 1 min 58 s, y después una tabla Niveles que cuenta las entradas FATAL, ERROR, WARN e INFO](/screenshots/docs/log-summary.png "Registro: Resumir sobre un registro breve de una aplicación.")

## Combinar registros

**Registro: Combinar registros…** (`log.mergeLogs`) abre dos o más archivos de registro como uno solo,
de solo lectura, con sus entradas en el orden en que se escribieron: el registro de una API
y el de su base de datos, o el mismo servicio en dos máquinas. Cada línea tiene una
franja del color de su archivo en el borde derecho y el nombre del archivo al lado.

Editora coloca las entradas según sus marcas de tiempo (consulta **Horas** más abajo), así que una
traza de pila se queda con la línea que la registró. Cada archivo conserva su propio orden: una
línea que un hilo escribió un poco tarde no se adelanta a las líneas de encima.
Cuando dos entradas tienen la misma hora, va primero el archivo elegido primero. Las líneas
anteriores a la primera marca de tiempo de un archivo no tienen hora y van arriba del todo. Un registro
comprimido (`.gz`) se lee descomprimido, y de un archivo grande se usan los últimos 16 MB.

La pestaña combinada se filtra, se busca y se recorre por problemas como cualquier registro.

## Filtrado en vivo

Filtra mientras escribes por un **nivel mínimo**, un patrón de entradas que **mostrar** y un
patrón de entradas que **ocultar**. Cada patrón es una expresión regular, o una
subcadena literal cuando no es una válida. Una traza de pila hereda el nivel de su
entrada, así que una excepción sigue visible cuando filtras a `WARN` y superiores.

Los patrones no distinguen mayúsculas y minúsculas a menos que **Aa** esté activado. Cuando un patrón no es una
expresión regular válida, el campo recibe un borde ámbar y su información sobre herramientas indica que se está
comparando como texto plano. Para mostrar u ocultar varias cosas, ponlas en un solo patrón
con `|`: `timeout|refused`.

Mientras un filtro muestra entradas por un patrón, sus coincidencias se resaltan en las
líneas visibles, como Buscar resalta las suyas.

Cada registro conserva su nivel mínimo y sus patrones: cuando lo vuelves a abrir, en esta
sesión o en la siguiente, se abre filtrado como lo dejaste. Borra el
filtro y vuelve a abrirse completo.

### Filtrar por entrada

Un filtro conserva u oculta **entradas** completas, no líneas sueltas. Una entrada es una línea
con un nivel más las líneas sin nivel que la siguen, como una traza de pila.

- El nivel mínimo conserva una entrada cuando su primera línea está en ese nivel o por encima.
- Un patrón que coincide con **cualquier línea** de una entrada la muestra completa. Una coincidencia dentro
  de una traza de pila trae la línea que dice qué falló, y una línea ERROR que coincide
  conserva su traza de pila.

El patrón de ocultar también trabaja sobre entradas:

- Cuando coincide la **primera línea** de una entrada, se oculta la entrada completa, traza
  de pila incluida. `HealthCheck` oculta las entradas de comprobación de estado.
- Cualquier **otra línea** que coincida se oculta por sí sola. `at org.springframework`
  acorta una traza de pila y deja el error al que pertenece.
- Ocultar tiene prioridad: una entrada que coincide con ambos patrones se oculta.

Una entrada se juzga por su primera línea, no por una línea más abajo, para que un
registro seguido pueda mostrar una entrada nueva en cuanto llega.

### Un patrón que tarda demasiado

Algunos patrones, como `(a+)+$` o `(.*a){20}`, pueden tardar minutos en una línea con la que
casi coinciden. Editora deja de comparar una línea después de 50 ms y la cuenta como no
coincidente. Después de tres líneas así deja de usar el patrón, y la barra indica
*patrón demasiado lento en algunas líneas*. Cambia el patrón para volver a filtrar.

Las líneas filtradas conservan sus números de línea reales en el margen, y aplicar o
quitar un filtro te mantiene en la línea en la que estabas. El filtrado funciona junto
con Seguir: las entradas nuevas se filtran a medida que llegan.

## Horas

Editora lee la hora en que se escribió cada línea a partir de su marca de tiempo: fechas ISO y de
Logback (`2026-11-24 10:05:30,123`, `2026-11-24T10:05:30Z`), la de Tomcat
`24-Nov-2026 10:05:30.123`, la de syslog `Nov 24 10:05:30`, la de klog
`I1124 10:05:30.000000`, la de un registro de acceso `[24/Nov/2026:10:05:30 +0000]`, y el
`time`, `timestamp` o `ts` de una línea JSON, como texto o como número de época. Una línea
sin marca de tiempo, como un marco de una traza de pila, se escribió a la hora de la
línea de encima. Una hora sin zona está en la zona de tu equipo, y una fecha de syslog
sin año está en el año actual.

- **Registro: Ir a la hora…** pide una hora y va a la primera línea escrita a esa hora
  o después. Escribe una hora del día (`10:05`, `10:05:30.250`), que se toma en la fecha de la
  línea del cursor, o una fecha y hora completas.
- **Registro: Filtrar por hora…** muestra solo las entradas escritas entre dos horas:
  `10:05 - 10:20`, `2026-11-24 22:00 .. 2026-11-25 02:00`. Deja un lado vacío
  para no poner límite (`10:05 ..`). El final abarca todo lo que nombra, así que `10:20`
  llega hasta las 10:20:59. La barra de control muestra el intervalo junto al número de líneas.
- **Registro: Mostrar desde la línea del cursor** y **Registro: Mostrar hasta la línea del cursor** fijan un extremo
  del intervalo en la hora de la línea del cursor.
- **Registro: Quitar el intervalo de tiempo** elimina el intervalo y conserva el resto del filtro;
  **Registro: Borrar filtro** lo elimina todo.

El intervalo de tiempo funciona junto con el nivel mínimo y los patrones: una entrada tiene que
cumplirlos todos. Las líneas anteriores a la primera marca de tiempo no tienen hora, así que un intervalo
las oculta.

## Comandos

En un registro, **Siguiente problema** y **Problema anterior** recorren las líneas de nivel
aviso o superior, ya que un registro no tiene un servidor de lenguaje que informe de problemas.
Las teclas son F8 y Shift+F8, F2 y Shift+F2 en los mapas de teclado de IntelliJ, y
`M-g M-n` y `M-g M-p` en Emacs.

| Acción | Comando | Tecla predeterminada |
| --- | --- | --- |
| Alternar Seguir (tail -f) | `log.toggleFollow` | Ctrl+Alt+Shift+L (macOS: ⌥⌘⇧L; Emacs: `C-c C-l t`) |
| Ir al campo de filtro | `log.focusFilter` | Ctrl+Alt+Shift+F (macOS: ⌥⌘⇧F; Emacs: `C-c C-l f`) |
| Filtrar por nivel | `log.setLevelFilter` | |
| Filtrar por patrón | `log.setRegexFilter` | |
| Ocultar las entradas que coinciden con un patrón | `log.setHideFilter` | |
| Borrar el filtro | `log.clearFilter` | |
| Ir a la primera línea de una hora | `log.goToTime` | |
| Filtrar por intervalo de tiempo | `log.setTimeRange` | |
| Mostrar desde / hasta la hora de la línea del cursor | `log.showFromCaret` / `log.showUpToCaret` | |
| Quitar el intervalo de tiempo | `log.clearTimeRange` | |
| Abrir un registro en vivo de un contenedor, un pod, una unidad, SSH o un comando | `log.openStream` | |
| Resumir el registro (niveles, a lo largo del tiempo, mensajes repetidos, silencios) | `log.summarize` | |
| Combinar varios registros en uno, por hora | `log.mergeLogs` | |
| Línea siguiente / anterior de nivel aviso o superior (**Registro: Siguiente aviso o error**, **Registro: Aviso o error anterior**) | `log.nextError` / `log.previousError` | Siguiente problema / Problema anterior |
| Mostrar el archivo como registro, o dejar de hacerlo (conmutador) | `log.viewAsLog` | |
| Activar/desactivar la función | `view.toggleLogViewer` | |
