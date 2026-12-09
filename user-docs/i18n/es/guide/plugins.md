---
title: Complementos
description: "Instala complementos desde el registro, arregla uno que no funciona y escribe los tuyos para ampliar Editora."
source: 0f1f04b1462d
---

Editora se puede ampliar con **complementos**, que añaden comandos, atajos de teclado, ventanas
de herramientas, elementos del menú del editor y segmentos de la barra de estado. Explora el
[catálogo de complementos](/plugins) para ver lo que hay disponible, o escribe el tuyo.

> Los complementos están en **Beta**: la API está lo bastante asentada como para construir sobre ella, y un complemento sigue
> funcionando de una versión a otra, pero cuenta con nuevos puntos de extensión en cada versión. Los complementos están **desactivados de forma
> predeterminada** y se ejecutan con acceso total (sin sandbox). Instala solo complementos en los que confíes.

## Instalación

1. Activa los complementos en **Ajustes → Complementos** (o con **Ver: Alternar complementos**,
   `view.togglePlugins`). Los complementos están desactivados en el modo de interfaz simple.
2. **Explorar complementos…** (o el comando `plugins.browse`) instala desde el
   registro oficial; **Instalar desde archivo…** (`plugins.installFromDisk`)
   instala un `.zip` local. Los dos botones aparecen en gris mientras los complementos están desactivados. La
   lista de complementos se abre en la ventana principal: la ventana de ajustes se aparta cuando
   aparece y vuelve a la página Complementos cuando se cierra.
3. Lee el diálogo **¿Activar…?**, que enumera lo que hará el complemento
   (consulta [Qué muestra el diálogo de consentimiento](#what-the-consent-dialog-shows)), y
   elige **Activar**. Nada cambia en tu carpeta de complementos antes de que lo hagas: si
   cancelas, no se instala nada.
4. Reinicia Editora para cargarlo.

También puedes copiar tú mismo una carpeta de complemento en `plugins/<id>/` dentro de tu carpeta de configuración,
hacer clic en **Recargar complementos** y marcarlo (tras el mismo diálogo).

![Ajustes en la página Complementos: Habilitar complementos activado, la sección Complementos instalados con Recargar complementos y la carpeta de complementos, los botones Explorar complementos e Instalar desde archivo, y la URL del registro](/screenshots/docs/settings-plugins.png "Ajustes → Complementos con los complementos activados y ninguno instalado todavía.")

Explorar marca cada entrada del registro: **Instalar**, **Instalado**, **Actualización
disponible** (con la versión que tienes), **Versión más nueva instalada**,
**Necesita la API de complementos** *N* (en gris, no se puede instalar hasta que actualices Editora) u **Obsoleto**
con el motivo del registro. Antes de descargar, Editora pregunta si quieres
**Instalar**, **Actualizar** (versión antigua → nueva), **Reinstalar** o **Volver** a una versión anterior,
comparando versiones al modo semver: `1.10` es más nueva que `1.9`, `rc10` más nueva que
`rc2`, una versión preliminar es anterior a su versión final, y se ignoran una `v` inicial y los metadatos `+build`.
Una entrada de un registro distinto del integrado nombra ese
registro en la pregunta y, con **Exigir un registro firmado** desactivado, la
pregunta indica cuándo el registro no está firmado con la clave de confianza.

Los complementos instalados viven en tu carpeta de configuración, en `plugins/<id>/`, donde el
nombre de la carpeta es el id del complemento, y el conjunto de complementos activados se guarda en
`plugins.json`.

![La lista Explorar complementos sobre el editor: un campo de filtro y los complementos del registro, cada uno con su versión, Instalar, su editor y su descripción, como Example Plugin, Lorem Ipsum, Text Tools, Insert Tools, Scratchpad y Format Runner](/screenshots/docs/plugin-browse.png "Explorar complementos: los complementos del registro oficial.")

### Actualizar y quitar

Una actualización sustituye la carpeta del complemento pero conserva `plugins/<id>/data/`, donde un
complemento guarda sus propios archivos. Si rechazas una actualización, la versión que tenías
sigue instalada, y activada si lo estaba.

Si otro complemento declara el id de uno que tienes instalado, Editora pregunta antes
**¿Sustituir** *A* **por** *B*?: ocuparía el lugar de ese complemento y recibiría los
datos que guardó.

**Quitar** en una fila elimina el complemento de esa fila, tras preguntar con el nombre del
complemento y, cuando tiene datos guardados, avisando de que los datos también se eliminan. Su `plugin.json` se elimina
al final, de modo que una carpeta que no se puede eliminar del todo sigue en la lista y se puede
volver a quitar.

Desde el teclado, **Complementos: Activar complemento…**, **Complementos: Desactivar complemento…**
y **Complementos: Quitar complemento…** en la paleta de comandos eligen un complemento y hacen
lo mismo que la casilla de su fila y **Quitar**.

Exportar configuración deja fuera los datos que guardaron los complementos salvo que marques
**Incluir los datos que guardaron los complementos** (solo se pregunta cuando algún complemento tiene datos
guardados). La carpeta de datos de un complemento puede contener tokens, claves o notas, así que déjalo desmarcado
en una exportación que vayas a compartir. Las carpetas de preparación del instalador nunca se
exportan.

### Después de una actualización de Editora

Los complementos instalados siguen funcionando cuando Editora se actualiza: sus carpetas, sus ajustes y tu consentimiento quedan como
estaban. Un complemento solo deja de cargarse si necesita una API de complementos más nueva que la de tu Editora; su fila dice entonces
«necesita la API de complementos N», y actualizar Editora lo recupera.

### Cuándo se aplican los cambios

Los complementos se cargan una vez, al arrancar, y todas las ventanas de una sesión ejecutan los
complementos que se cargaron al iniciar, incluidas las ventanas que abras después. Instalar,
actualizar, activar, desactivar o quitar un complemento surte efecto en el siguiente
arranque. El jar de un complemento en ejecución sigue abierto, así que su actualización o eliminación se aplica en
el siguiente arranque, antes de que se cargue nada.

Los [lenguajes y servidores de lenguaje](#languages-and-language-servers) de un complemento
son la excepción: se aplican al momento, en todas las ventanas. Activarlo o instalarlo
da su lenguaje a los archivos abiertos de sus extensiones e inicia su servidor cuando
hace falta; desactivarlo o quitarlo los devuelve a texto plano (o al lenguaje propio de
Editora) y detiene su servidor. Una actualización que espera a un reinicio conserva
los lenguajes de la versión en ejecución hasta entonces.

Cada fila de **Complementos instalados** dice qué cambiará un reinicio, con un botón
**Reiniciar ahora** al lado:

- **Reinicia para aplicar**: un complemento que activaste o desactivaste.
- **La versión** *N* **se ejecuta tras reiniciar**: una actualización que espera para sustituir a la
  versión en ejecución.
- **Se quita cuando Editora se reinicie**: un complemento en ejecución que quitaste.
- **Ha cambiado desde que lo activaste: márcalo para ver qué hace ahora**: consulta
  [Seguridad](#security). Esta fila no tiene Reiniciar ahora; márcalo para volver a dar tu consentimiento.

### La página de Ajustes

**Ajustes → Complementos** tiene tres partes:

- El aviso de que los complementos se ejecutan con acceso total, **Habilitar complementos** y una nota
  de que los cambios se aplican tras un reinicio.
- **Complementos instalados**: **Recargar complementos**, la carpeta de complementos y una fila por
  complemento con su casilla, su versión, su id, **Quitar**, el reinicio pendiente si lo hay y
  el problema si lo hay. Un complemento cuyo `plugin.json` no se puede leer aparece con el
  motivo (y la línea y la columna donde se detuvo la lectura, cuando se conocen) y no se puede
  marcar; el texto del propio analizador se muestra debajo. Un lenguaje o servidor de
  lenguaje del complemento que no se pudo usar (una gramática que no puede leer, una ruta
  fuera de su carpeta, un lenguaje que otro complemento aporta antes) también se nombra bajo su
  fila, y en el Registro de mensajes; sus otros lenguajes y aportaciones se siguen
  cargando. Bajo un complemento que decora archivos, **Mostrar decoraciones** desactiva sus
  colores, marcas y problemas (y los vuelve a activar) sin desactivar el
  complemento. Las filas aparecen en gris mientras **Habilitar complementos** está desactivado.
- **Explorar e instalar**: **Explorar complementos…**, **Instalar desde archivo…**, la
  **URL del registro** y **Exigir un registro firmado**.

El resultado de una exploración o instalación iniciada aquí se muestra bajo sus botones, además
de en la barra de estado. Los errores de instalación y del registro son frases en tu
idioma, en un diálogo titulado **Complementos**; un complemento que no consigue arrancar, o
cuya clase principal falta, se informa en el Registro de mensajes y en su fila.

## Seguridad

Los complementos no se ejecutan en un sandbox: un complemento activado se ejecuta con el mismo acceso a tus
archivos y a tu sistema que el propio Editora. Lo que Editora comprueba es de dónde vino un complemento
y que diste tu consentimiento.

- **Registro firmado.** El `index.json` del registro se verifica con una
  clave pública Ed25519 incluida en Editora. **Exigir un registro firmado**
  (Ajustes → Complementos, activado de forma predeterminada; **Complementos: Alternar exigir firma**,
  `plugins.toggleRequireSignature`) bloquea la exploración y la instalación desde un
  registro cuya firma falta o no se verifica. Un `.zip` que instalas
  desde un archivo no se comprueba. Un registro propio
  (`plugins.setRegistryUrl`) no puede estar firmado con esa clave, así que usarlo
  implica desactivar el requisito.
- **Suma de comprobación.** Un complemento descargado del registro debe coincidir con el SHA-256
  indicado en el índice, y debe ser el complemento y la versión que nombra su entrada. El
  registro y sus descargas son solo HTTPS. El campo **URL del registro** y
  **Complementos: Establecer URL del registro…** solo aceptan una dirección `https://`: cualquier otra cosa
  se rechaza (el campo se pone en rojo), y el registro en uso se mantiene. Un `.zip`
  instalado desde un archivo no tiene suma de comprobación con la que coincidir. La lectura del índice de un registro se detiene
  al cabo de un minuto y la de una descarga al cabo de cinco minutos, así que un servidor que
  se atasca no puede bloquear la instalación; un archivo comprimido de más de 128 MB se rechaza, y un
  archivo elegido de ese tamaño se rechaza antes de leerlo.
- **Instalaciones preparadas.** Un archivo comprimido se descomprime en una carpeta de preparación junto a los
  complementos, y nada cambia en `plugins/` hasta que has visto lo que hace
  y has elegido **Activar**. Las carpetas de preparación que dejó un fallo se eliminan al
  arrancar. Se rechaza una instalación sobre una carpeta de complemento que es un enlace a una carpeta de otro sitio
  (un complemento que estás desarrollando).
- **Consentimiento.** Antes de activar un complemento, un diálogo enumera lo que puede hacer. Cada
  complemento tiene su propio interruptor de activación, y un complemento cuyas capacidades no se pueden
  mostrar sigue desactivado.
- **El consentimiento pertenece a la carpeta.** El id de un complemento es el nombre de su carpeta. Una
  carpeta cuyo `plugin.json` declara otro id aparece con un error («cambia el nombre de
  la carpeta a …») y nunca se carga, de modo que una segunda carpeta no puede ejecutarse con el
  consentimiento dado al complemento cuyo id copió.
- **El consentimiento pertenece a lo que se te mostró.** `plugins.json` guarda una
  huella de la información mostrada con cada consentimiento: la clase principal, los nombres de
  los jars, cada comando, cada atajo y cada lenguaje y servidor de lenguaje (su
  comando y sus lenguajes), pero no el nombre ni la versión. Un complemento
  cuya información difiere de lo que aceptaste (una actualización que añade código, un
  comando, un atajo, un lenguaje o un servidor) no se carga; su fila dice **Ha cambiado desde que lo
  activaste**, y marcarlo muestra la nueva información. Una versión que solo cambia su
  número de versión conserva tu consentimiento. Las entradas de complementos cuya carpeta ya no existe se
  descartan al arrancar, de modo que un consentimiento antiguo no puede habilitar lo que aparezca con ese
  nombre más adelante.
- **Agentes.** Los clientes MCP no pueden activar complementos, cambiar el requisito de registro
  firmado, establecer el registro ni instalar o quitar complementos; consulta
  [Servidor MCP](/docs/mcp#security).

Una firma válida te dice quién publicó el registro. No hace que un
complemento sea seguro.

### Qué muestra el diálogo de consentimiento

El diálogo enumera:

- si el complemento ejecuta código: su **clase principal** y **cada jar**
  que carga;
- cada **comando externo**, con su título, sus argumentos exactos (nunca
  acortados) y la carpeta en la que se ejecuta;
- cada **atajo** que asigna, en la notación de tu mapa de teclado, con el comando al que
  sustituye o el atajo que elimina, incluidos los atajos de otros mapas de teclado y
  los que se aplican a todos los mapas de teclado que no tienen atajos propios. Un atajo que
  oculta un grupo de atajos de varias teclas (como `C-c C-h`, que oculta `C-c C-h p`)
  o que nunca puede dispararse porque antes se ejecuta un atajo más corto (como
  `C-c C-e` cuando `C-c` es Copiar) lo indica;
- cada **servidor de lenguaje**, con su línea de comandos exacta y los lenguajes que
  atiende: un servidor es un programa, que se inicia cuando abres un archivo de sus lenguajes;
- cada **lenguaje**, con sus extensiones, nombres de archivo y archivo de gramática. Una gramática
  son datos, no código;
- si añade fragmentos o plantillas de archivo.

El texto del manifiesto se escapa (los saltos de línea, las tabulaciones y los caracteres de control y
bidireccionales se muestran, no se obedecen), los nombres y títulos se
acortan cuando son largos, la
lista se desplaza dentro de un cuadro de altura fija y **Cancelar** es el botón predeterminado.

![El diálogo ¿Activar Word Count 1.2.0?: Este complemento ejecutará comandos externos, con el título del comando y sus argumentos exactos, cambiará atajos de teclado, C-c w al comando del complemento en lugar de Ver: Alternar caracteres ocultos, y añadirá fragmentos; una nota de que los complementos se ejecutan con acceso total, y Cancelar, el predeterminado, y Activar](/screenshots/docs/plugin-consent.png "El diálogo de consentimiento de un complemento con un comando, un atajo y fragmentos.")

## Qué puede hacer un complemento

Un complemento puede:

- **Registrar comandos** (aparecen en la paleta, con los atajos asignados a
  ellos) y **asignarles teclas**.
- **Añadir una ventana de herramientas** (izquierda / derecha / abajo) con una interfaz propia. Su interruptor se
  llama **Ventana de herramientas:** seguido del título de la ventana.
- **Añadir elementos al menú contextual del editor**, en su propio grupo del menú, y
  **segmentos de la barra de estado**, a los que se puede llegar con el teclado y que nombran su
  complemento en la descripción emergente.
- **Incluir fragmentos y plantillas de archivo** que se combinan con los conjuntos integrados. La
  entrada de un complemento sustituye a una integrada con el mismo nombre o id, y la tuya
  sustituye a ambas.
- **Ejecutar herramientas externas** (formateadores, ejecutores de tareas) mediante un subproceso. Lo que
  imprime un comando declarado se muestra en la barra de estado y en el Registro de mensajes.
- **Aportar un lenguaje**: una gramática TextMate con sus extensiones, sus marcas de comentario
  y su indentación, y un servidor de lenguaje para él, como puedes hacer con
  [tus propios lenguajes](/docs/languages#languages-of-your-own) y
  [servidores](/docs/lsp#language-servers-of-your-own). Consulta
  [Lenguajes y servidores de lenguaje](#languages-and-language-servers).
- **Decorar archivos** mientras escribes: colorear palabras como palabras clave, tipos o cadenas,
  teñir un rango con un color del tema, informar de problemas (subrayados, en la
  barra de desplazamiento y en **Problemas**, con el nombre del complemento como origen), añadir
  notas en línea y poner en el margen marcas en las que se puede hacer clic. Siguen
  al texto mientras editas y se calculan sin interferir con lo que escribes. Los colores de un servidor
  de lenguaje ganan a los de un complemento cuando ambos colorean la misma palabra. Un
  complemento cuyas decoraciones tardan más de diez segundos se nombra en la barra de estado,
  y no se le vuelve a pedir nada hasta que termina.

Los comandos y las ventanas de herramientas de un complemento están siempre en su propio espacio de nombres: sus ids
son `plugin.<id>.<name>`, así que un complemento no puede sustituir un comando integrado ni
el de otro complemento. Un comando registrado sin título muestra el nombre del complemento.
Un comando, elemento de menú o segmento de estado que falla se informa con el nombre del
complemento.

Tus propios atajos de teclado siempre ganan a los de un complemento. Un atajo que un complemento quita a
otro comando se nombra en la barra de estado cuando el complemento se carga.

## Escribir un complemento

Un complemento es una carpeta con un manifiesto `plugin.json` y, opcionalmente, un jar de Java
y directorios `snippets/` / `templates/`. Los complementos más sencillos son puramente
**declarativos** (comandos que ejecutan un comando de shell, atajos de teclado, carpetas de recursos);
los más completos implementan la interfaz `Plugin` sobre la API exportada
`com.editora.plugin`.

El `id` del manifiesto, si se indica, debe ser el nombre de la carpeta: letras ASCII,
dígitos, `-`, `_` y `.`, empezando por una letra o un dígito, sin terminar en punto
y sin ser un nombre de dispositivo de Windows como `con` o `com1`. Su `keymap` asigna
atajos en todos los mapas de teclado; `keymaps` da los atajos de un solo mapa de teclado
(`emacs`, `cua`, `vscode`, `intellij` o `sublime`), que se usan **en lugar de**
`keymap` mientras ese mapa de teclado está activo:

```json
{
  "keymap": { "C-M-S-e": "insertStamp" },
  "keymaps": { "emacs": { "C-c C-x s": "insertStamp" } }
}
```

Un nombre de comando sin más (`insertStamp`) es un comando propio del complemento; un id con puntos es
uno integrado. Los atajos significan cosas distintas en cada mapa de teclado (`C-c` copia en CUA pero
inicia un prefijo en Emacs), así que un único mapa plano rara vez sirve para todos.

### Lenguajes y servidores de lenguaje

Un complemento aporta lenguajes con `"languages"` y servidores de lenguaje con
`"languageServers"` en su `plugin.json`, cada entrada escrita como en
[`languages.json`](/docs/languages#languages-of-your-own) y
[`language-servers.json`](/docs/lsp#language-servers-of-your-own). No hace falta
código:

```json
{
  "id": "gemtext",
  "name": "Gemtext",
  "version": "1.0.0",
  "languages": [
    {
      "id": "gemtext",
      "name": "Gemtext",
      "grammar": "grammars/gemtext.tmLanguage.json",
      "extensions": ["gmi", "gemini"],
      "indentation": "none"
    }
  ],
  "languageServers": [
    { "id": "gemini-ls", "command": ["bin/gemini-ls", "--stdio"], "languages": ["gemtext"] }
  ]
}
```

- Una `grammar` es una ruta dentro de la carpeta del complemento. Se rechazan una ruta absoluta, un `..`
  y un enlace que lleve fuera de la carpeta.
- El `command` de un servidor es un programa de tu `PATH` (`"zls"`), una ruta a uno
  (`"/usr/bin/zls"`) o uno que incluye el complemento, como ruta relativa a su carpeta
  (`"bin/gemini-ls"`), que debe quedar dentro de ella.
- Un complemento añade lenguajes; no puede sustituir los de Editora. Su lenguaje no puede tomar
  el id ni el ámbito de gramática de uno de los de Editora, ni una extensión o un nombre de archivo
  que Editora asigna a otro lenguaje, y su servidor no puede tomar un lenguaje que atiende uno de los
  servidores de Editora.
- Tus propias entradas ganan: un lenguaje, una extensión, un nombre de archivo o un id de servidor tuyo
  sustituye al del complemento. De dos complementos que aportan el mismo id de lenguaje,
  extensión, nombre de archivo o servidor, se lo queda el primero por id de complemento, y la
  fila del otro lo indica.
- Un ámbito de gramática pertenece a un solo lenguaje: un lenguaje de complemento cuya gramática tiene el
  ámbito de uno de tus lenguajes, o de un complemento anterior, se deja fuera, y
  su fila lo indica.
- Las versiones anteriores de Editora ignoran estos campos: allí ese complemento se carga sin sus
  lenguajes. No necesitan un `apiVersion` más nuevo.

El [`examples/gemtext-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/gemtext-plugin) del repositorio
es un complemento con una gramática y nada más.

El `start` de un complemento de Java se ejecuta en el hilo de JavaFX a medida que se abre cada ventana, así que
debe volver enseguida. Editora lo cronometra: uno que tarda 250 ms o más se nombra en
el Registro de mensajes, en su fila de Ajustes y en el Doctor. Si `start` lanza una excepción, lo que
había añadido (comandos, atajos, ventanas de herramientas, elementos de menú, segmentos de estado) se
retira y se llama a su `stop`. Las llamadas a la API de complementos corresponden al hilo de
JavaFX: desde otro hilo, una escritura se le entrega y una lectura lanza una excepción.

`activeEditor()` devuelve el búfer que está activo cuando se llama, y se queda
en él: un formateador que termina en un hilo de trabajo escribe en el archivo en el que
empezó, nunca en la pestaña que esté delante para entonces. Una vez cerrada esa pestaña,
se lee como vacía e ignora las escrituras; vuelve a pedir la pestaña actual.
`caretLine()` también cuenta desde el principio del archivo en un búfer acotado.

Empieza a partir del **[Example Plugin](https://github.com/adriandeleon/editora-plugins/tree/main/plugins/example)**,
que usa todos los puntos de extensión. La copia del repositorio de Editora
([`examples/example-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/example-plugin))
asigna Ctrl+Alt+Shift+E y Ctrl+Alt+Shift+Y, atajos que están libres en todos los
mapas de teclado. Lee la guía completa para autores en
[`docs/plugins.md`](https://github.com/adriandeleon/Editora/blob/master/docs/plugins.md).

## Publicación

El registro oficial es
[adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins),
un `index.json` curado más el código fuente de cada complemento y un `.zip` descargable
(verificado con sha-256 al instalarlo). Abre allí una pull request para añadir el tuyo. El
`id` y la `version` de cada entrada deben coincidir con el `plugin.json` de su archivo comprimido.

Un complemento del registro cuya función pasó a formar parte de Editora se retira: una copia instalada
se elimina al arrancar y su id nunca se vuelve a listar, instalar ni cargar.
Retirados hasta ahora:

- el complemento de GnuPG (`gpg-tools`), ya que los
  [archivos cifrados](/docs/encrypted-files) están integrados; se conservan su ruta de gpg y el último
  destinatario;
- el complemento Markdown TOC (`markdown-toc`), ya que **Markdown: Insertar/actualizar tabla
  de contenido** (`markdown.toc`) está integrado; no tenía nada que conservar.

## Solución de problemas

### Un complemento no hace nada

Mira primero su fila en **Ajustes → Complementos**. Un complemento que no se cargó
dice allí por qué: no se pudo leer su `plugin.json`, no se encontró su clase principal,
no consiguió arrancar o cambió desde que lo activaste. Una fila que dice que
un reinicio cambiará algo significa que el complemento que ves aún no es el que se está
ejecutando. La sección **Complementos** del Doctor (**Ver: Doctor**) enumera los
complementos que no se cargaron o no arrancaron, y un complemento que no consigue arrancar también
se nombra en el Registro de mensajes.

### El atajo de un complemento no hace nada

Tus propios atajos de teclado ganan a los de un complemento, así que una asignación tuya en la misma
combinación lo oculta. Un complemento también puede dar atajos para un solo mapa de teclado (consulta
[Escribir un complemento](#writing-a-plugin)), que no hacen nada en otro mapa de teclado.
Un atajo de varias teclas cuya primera tecla ejecuta un comando en tu mapa de teclado nunca se dispara:
`C-c C-e` no hace nada en un mapa de teclado donde `C-c` es Copiar. El diálogo de consentimiento
y la barra de estado lo indican cuando el complemento lo asigna. El comando sigue en
la paleta en cualquier caso.

### Si un complemento rompe el arranque

Inicia Editora con [`--disable-plugins`](/docs/cli#flags) para no cargar ningún complemento en
esa sesión; no se guarda nada, y Ajustes → Complementos y el Doctor indican que está
activo. Después desactiva el complemento o quítalo, y reinicia. **Reiniciar ahora** desde
esa sesión inicia Editora sin la opción.

La sección **Complementos** del Doctor muestra cuántos complementos se ejecutan y cuántos están
instalados, y tiene una fila por cada complemento que no se cargó, no arrancó
o arrancó con lentitud, con un enlace a Ajustes → Complementos.
