---
title: "Vista previa en vivo de HTML"
description: "Abre una página HTML en tu navegador desde el servidor local de Editora y haz que se recargue mientras escribes, para archivos locales, cifrados y remotos."
source: 4bfadb57a413
---

Forma parte de [HTML](/docs/html).

En un archivo HTML, un botón flotante con un **globo** arriba a la derecha del editor
abre la página en un navegador, servida por un pequeño servidor web dentro de Editora al que
solo puede acceder esta máquina. La página se recarga a medida que editas.

- **Vista previa HTML: Abrir en el navegador** (`htmlPreview.open`) abre la página en el
  navegador que usaste la última vez, o en el elegido en Ajustes.
- **Vista previa HTML: Abrir en el navegador…** (`htmlPreview.openIn`) elige uno de los
  navegadores detectados.
- La vista previa está **activada de forma predeterminada**. Desactívala con **Habilitar vista previa HTML
  en vivo** en la tarjeta **Vista previa HTML** de Ajustes → Web, o con *Ver:
  Alternar vista previa HTML en vivo* (`view.toggleHtmlPreview`). **Abrir la vista previa en**
  en la misma tarjeta elige el navegador (el predeterminado del sistema hasta que eliges
  uno).

El globo aparece en los archivos `.html`, `.htm` y `.xhtml` y en un archivo que se abre
como HTML por sus primeras líneas o su modeline, no en las plantillas ni en los
[archivos cifrados](#encrypted-files). Una página nueva sin título
debe guardarse una vez, para que sus hojas de estilos e imágenes tengan una carpeta desde la que
cargarse: *Guarda primero el archivo HTML para que se carguen sus recursos.*

La vista previa sigue a un archivo hasta su nuevo nombre. Después de **Guardar como**, **Cifrar
archivo…** o un renombrado (desde el menú de la pestaña o el árbol de Proyecto, incluida una carpeta movida con
el archivo dentro), la dirección antigua sirve el archivo del disco, o nada
cuando ya no existe, y el nombre nuevo sirve tus ediciones; el sitio se recarga. Después de
Cifrar archivo…, el nuevo nombre `.gpg` nunca se sirve y tus ediciones no llegan a ninguno de los dos
nombres (consulta [Archivos cifrados](#encrypted-files)).

## Qué se sirve

La vista previa sirve todo el **sitio** de la página, así que los enlaces `../css/site.css` y
los relativos a la raíz como `/img/logo.png` se cargan. La raíz del sitio es:

- para un archivo del proyecto, la carpeta del proyecto;
- si no, la carpeta que se encuentra subiendo desde la carpeta del archivo: la carpeta
  más cercana que contiene un `index.html`, y luego hacia arriba mientras la carpeta de encima también
  tenga uno. `site/blog/post.html` se sirve desde `site/` cuando tanto `site/` como
  `site/blog/` tienen un `index.html`, y una página guardada más arriba, en Descargas
  o en `~/src`, no se alcanza pasando por una carpeta que no lo tenga. La subida nunca entra
  en tu carpeta personal ni por encima de ella, ni en Descargas, Escritorio, Documentos o una carpeta
  temporal;
- si no, la propia carpeta del archivo.

[Ir a la definición](/docs/html#following-links) sobre un enlace `/css/…`, las
[comprobaciones del marcado](/docs/html#markup-checks) y el
[servidor de lenguaje HTML](/docs/html-language-server) parten de la misma carpeta,
y así abren el archivo que carga el navegador, en estos casos:

- una página del proyecto, salvo que el proyecto sea tu carpeta personal, Descargas,
  Escritorio, Documentos o una carpeta temporal: entonces la vista previa usa las reglas
  de un archivo suelto, mientras que Ctrl-clic y el servidor parten del proyecto;
- una página fuera del proyecto sin `package.json` ni `.git` en su carpeta ni
  en ninguna carpeta por encima (uno en tu carpeta personal o por encima de ella no cuenta):
  ambos usan la raíz del sitio descrita arriba.

Cuando una página así sí tiene un `package.json` o un `.git` por encima, Ctrl-clic y
el servidor parten de esa carpeta, y la vista previa sigue sirviendo la raíz del sitio.
Los dos coinciden solo cuando esa carpeta es la raíz del sitio; para una página de la
carpeta `docs/` de un repositorio, por ejemplo, la vista previa sirve `docs/`, mientras que
Ctrl-clic busca `/css/site.css` en la parte superior del repositorio.

Las direcciones de carpeta funcionan como en un alojamiento estático: `/` y un enlace a una carpeta como
`blog/` sirven el `index.html` de esa carpeta, y `blog` sin la barra
redirige a `blog/`. No hay listado de carpetas: una carpeta sin
`index.html`, incluida la raíz del sitio, no se encuentra.

Algunos archivos nunca se sirven, pida lo que pida la página; responden *not
found*:

- los archivos y carpetas ocultos (`.env`, `.git/`, `.ssh/`, `.npmrc`…), excepto
  `.well-known`;
- las claves privadas: `*.pem`, `*.key`, y los archivos al estilo de `id_rsa` sin
  extensión o que terminan en `.pub`;
- los almacenes de certificados y contraseñas (`*.p12`, `*.pfx`, `*.kdbx`), el estado
  y las variables de Terraform (`*.tfstate`, `*.tfstate.backup`, `*.tfvars`),
  las bases de datos (`*.sqlite`, `*.sqlite3`, `*.db`), `credentials*.json` y
  `secrets.*`;
- los [archivos cifrados](#encrypted-files) (`*.gpg`, `*.asc`, `*.pgp`).

Una página que previsualizas en una carpeta oculta, como `.github/` o `.vitepress/`, se
sirve con los archivos de su propia carpeta, aun así sin los archivos ocultos ni los
secretos que contenga. Nunca se sirve nada de `.git`, `.ssh`, `.gnupg`, `.aws`, `.docker`, `.kube`
ni de una carpeta `.env…`.

Una página situada directamente en tu carpeta personal, Descargas, Escritorio o Documentos
(también sus formas de OneDrive, bajo `~/OneDrive` o las carpetas que nombra `%OneDrive%`
en Windows), en una carpeta temporal (`/tmp`, `/var/tmp`, `/dev/shm`,
`/private/tmp` de macOS y la propia del sistema), o en la raíz de una unidad, se
rechaza, porque se serviría la carpeta entera: *No se sirve …: el servidor de vista
previa expone toda la carpeta del archivo. Mueve antes el archivo HTML a una carpeta propia.*
Cuando el proyecto es tu carpeta personal, se aplican en su lugar las reglas de un archivo
suelto.

El vídeo y el audio se reproducen y permiten saltar (también en Safari), porque los archivos se transmiten
por rangos de bytes. Solo las páginas HTML de hasta 20 MB y el texto sin guardar de los archivos
abiertos se componen en la memoria de Editora, unos pocos a la vez; todo lo demás se
transmite desde el disco, incluidos los archivos de texto. Si algo pide esas páginas y
deja de leerlas, las demás páginas esperan como mucho 10 segundos su turno y luego
responden *503 Service Unavailable* en lugar de quedarse colgadas; vuelven a cargarse cuando esas
conexiones se cierran. Los archivos transmitidos y la recarga en vivo no se retrasan. Un archivo abierto
en [modo de archivo grande](/docs/troubleshooting#performance), o con más de
unos 4 millones de caracteres, se sirve desde el disco sin sus ediciones sin guardar. Cada
página conserva su propia codificación de caracteres.

## Recarga en vivo

La página se recarga cuando la editas, cuando la guardas, y cuando editas o guardas
cualquier otro archivo de su sitio que esté abierto en Editora: una hoja de estilos, un script,
otra página. Abrir un archivo sin editarlo no recarga nada. Las ediciones sin guardar
se sirven a medida que escribes. Una edición de una hoja de estilos solo cambia las hojas de estilos
propias de la página sin recargarla, así que la página conserva su posición de desplazamiento y su estado;
las hojas de estilos de una CDN o de otro sitio no se tocan. Cerrar un archivo vuelve a servirlo
desde el disco. Los archivos cambiados fuera de Editora, como los que una herramienta de compilación escribe en
`dist/`, no se vigilan.

Cada sitio previsualizado tiene su propia dirección, con su propio puerto en `127.0.0.1` y
su propia ruta aleatoria. El navegador mantiene separados los sitios con direcciones distintas, así que
una página que previsualizas después, como una descargada, no puede leer los archivos
ni las ediciones sin guardar de otro sitio. Previsualizar una página de un sitio que ya se sirve lo reutiliza.
Se sirven hasta 32 sitios a la vez; a partir de ahí, se detiene el que se sirvió hace más
tiempo. Cada **Abrir** abre una pestaña nueva del navegador. Las pestañas siguen funcionando hasta que el
servidor se detiene: cuando se desactiva la vista previa o se cierra la ventana. La dirección
cambia cada vez que arranca el servidor. Una pestaña cuyo servidor se ha detenido espera
cada vez más entre reintentos y luego dice *El servidor de vista previa de Editora se ha detenido. Vuelve a abrir la vista previa
desde Editora.*

## Navegadores

Editora detecta Safari, Google Chrome, Chromium, Firefox, Firefox Developer
Edition, Microsoft Edge, Brave, Vivaldi, Opera y Arc. En Linux también encuentra
instalaciones de Flatpak y Snap y otros navegadores web por sus lanzadores de escritorio: un
lanzador de la categoría `WebBrowser` (o uno que abre tanto direcciones web como
archivos HTML) que no está oculto y está pensado para tu escritorio. Un lanzador cuyo
programa `TryExec` ya no existe no se lista, tanto si nombra un programa de tu
`PATH` como una ruta, por ejemplo una AppImage o un navegador en `/opt`, así que un navegador que
desinstalaste desaparece del menú de navegadores y de Doctor. Una aplicación que solo abre enlaces,
como una aplicación de chat, no se lista. En Windows también encuentra las instalaciones por usuario. Un
navegador instalado más tarde aparece sin volver a abrir la ventana. La fila **Navegadores
web** de Doctor lista lo que se encontró.

Si el navegador que elegiste ya no está instalado, **Abrir** usa el navegador predeterminado
del sistema y dice *No se encontró Brave, así que el navegador predeterminado abrió
la vista previa en …*. Tu elección se conserva, así que Ajustes → Web la muestra como *Brave
(no encontrado)* hasta que elijas otro o lo vuelvas a instalar.

## Mensajes de estado

La barra de estado dice lo que ha pasado:

- *Abriendo en Firefox…*, y luego *Vista previa HTML en http://127.0.0.1:…*.
- *No se pudo iniciar el servidor de vista previa: …* para un problema del servidor.
- *No se pudo abrir el navegador: …* para un navegador que no se pudo iniciar.
- *No se encontró Brave, así que el navegador predeterminado abrió la vista previa en …* cuando el
  navegador elegido ya no está.
- *Firefox se cerró enseguida (código de salida 1). La vista previa está en …*, con la
  dirección para abrirla a mano.

## Archivos cifrados

La vista previa nunca sirve un [archivo cifrado](/docs/encrypted-files), porque
cualquier script que ejecute la página, incluido un script de una CDN o de analítica, podría leer
lo que recibe. Una página cifrada no tiene globo, y los comandos de Vista previa HTML
dicen *La vista previa HTML en vivo no sirve archivos cifrados: cualquier script de la página
podría leer el texto descifrado.* El texto descifrado de un archivo cifrado
que tienes abierto nunca llega a la vista previa, y el propio archivo cifrado no se
encuentra.

Eso también vale cuando un archivo pasa a estar cifrado mientras la vista previa funciona. Después de
**Cifrar archivo…**, la dirección antigua ya no sirve tus ediciones: sirve el
archivo sin cifrar que sigue en el disco, si lo conservaste, y nada una vez que se borra.
El texto que escribiste antes de cifrar y nunca guardaste sin cifrar no se sirve.

## Archivos remotos

La vista previa solo sirve archivos locales. Un archivo en un [host SFTP](/docs/remote) no
tiene globo, y los comandos de Vista previa HTML dicen *La vista previa HTML en vivo solo sirve archivos
locales; este archivo está en un equipo remoto.*
