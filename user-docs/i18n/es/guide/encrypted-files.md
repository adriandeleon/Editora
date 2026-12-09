---
title: Archivos cifrados
description: "Abre, edita y guarda archivos .gpg, .pgp y .asc cifrados con GnuPG como el texto que contienen, elige quién puede leerlos, y firma y verifica texto, con tu propio gpg."
source: 3922f7f8a88d
---

Editora abre los archivos cifrados con [GnuPG](https://gnupg.org/) como el texto
que contienen y los guarda cifrados de nuevo. Abre `notes.md.gpg` y editas un
archivo Markdown, con resaltado y vista previa de Markdown; pulsa Guardar y el archivo
en el disco queda cifrado para las mismas personas, en el mismo formato, que antes. El
texto sin cifrar nunca se escribe en el disco, y Editora lo mantiene fuera de los lugares a los que
de otro modo copiaría el texto de un archivo abierto.

Editora usa el `gpg` que tienes instalado, en este equipo, con tu propio
llavero, tus ajustes de confianza, tus tarjetas inteligentes y tu caché de frases de contraseña. Nunca te pide
exportar una clave. Si todavía no tienes GnuPG instalado, consulta
[Instalar GnuPG](#install-gnupg).

## Abrir un archivo cifrado

Un archivo cuyo nombre termina en `.gpg`, `.pgp` o `.asc` y cuyo contenido es un
mensaje OpenPGP cifrado se abre descifrado. El nombre sin la extensión de cifrado
decide el lenguaje: `notes.md.gpg` es Markdown, `config.yaml.asc`
es YAML, `secrets.gpg` es texto plano. Editora reconoce los archivos cifrados por
su nombre, así que un archivo cifrado con otra extensión se abre como un archivo normal
(binario).

Un archivo `.asc` que no es un mensaje cifrado se abre como el texto que es. Cuando
contiene una clave pública OpenPGP, un aviso ofrece **Importar clave**.

Cuando abres un archivo cifrado, puede que GnuPG te pida la frase de contraseña (consulta
[Frases de contraseña](#passphrases)). Editora descifra en segundo plano; la pestaña muestra
**Descifrando…** con un botón **Cancelar** hasta que termina.

### El candado y el indicador Cifrado

La pestaña de un archivo cifrado lleva un candado, y la barra de estado muestra para quién está
cifrado el archivo:

| Indicador de estado | Significado |
| --- | --- |
| **Cifrado · 2** | Cifrado para las claves públicas de dos personas. |
| **Cifrado · Frase de contraseña** | Cifrado con una frase de contraseña. |
| **Cifrado · 2 (sin guardar)** | Cambiaste los destinatarios; el cambio se aplica al guardar. |
| **Bloqueado** | La pestaña está bloqueada: su texto no está descifrado. |

Haz clic en el indicador, o ejecuta **Cifrado: Mostrar detalles del cifrado**
(`crypto.showInfo`), para ver la tarjeta de detalles, **Cifrado con GnuPG**:

- **Pueden leerlo**: cada persona para la que está cifrado el archivo, marcada **Tú** en
  tus propias claves, y **Verificada** o **Sin verificar** según tus ajustes de confianza de
  GnuPG. Una persona cuya clave pública no está en tu llavero se marca con
  **Clave no está en el llavero**; un archivo con frase de contraseña muestra **Cualquiera con la
  frase de contraseña**.
- **Archivo**, **Formato** (**Binario (.gpg)** o **ASCII armor (.asc)**) y
  **Firma**, cuando el archivo está firmado.
- **Recuperación tras fallos**: **Desactivada en archivos cifrados** (consulta
  [Qué deja fuera Editora](#what-editora-keeps-out-of-an-encrypted-file)).

La tarjeta tiene los botones **Cambiar destinatarios…**, **Quitar el cifrado…** y **Bloquear archivo**.

![release.md.gpg abierto como Markdown con un candado en su pestaña y Cifrado · 2 en la barra de estado, y la tarjeta Cifrado con GnuPG: Pueden leerlo Ada, marcada Tú y Verificada, y Sam, Verificada; Formato Binario (.gpg); Recuperación tras fallos Desactivada en archivos cifrados; y los botones Cambiar destinatarios…, Quitar el cifrado… y Bloquear archivo](/screenshots/docs/encrypted-details.png "Un archivo Markdown cifrado y su tarjeta de detalles.")

### Pestañas bloqueadas

Una pestaña cuyo archivo no está descifrado está *bloqueada*: muestra qué ocurrió y el
siguiente paso en lugar de los bytes del archivo.

| La pestaña dice | Por qué | Botón |
| --- | --- | --- |
| *Cancelaste la petición de la frase de contraseña.* | Cerraste la petición de GnuPG. | **Descifrar** |
| *Esa frase de contraseña no abrió el archivo.* | Frase de contraseña incorrecta. | **Reintentar** |
| *Ninguna de tus claves puede abrir este archivo.* | El archivo no está cifrado para ninguna clave secreta de este equipo. | (ninguno) |
| *GnuPG no tiene forma de pedir aquí tu frase de contraseña.* | gpg-agent no tiene ninguna petición que pueda mostrar. | **Descifrar** (pregunta Editora) |
| *GnuPG no está instalado* | Editora no encuentra `gpg`. La pestaña indica cómo instalarlo en tu sistema. | **Abrir Doctor**, **Indicar la ruta de gpg…** |
| *El archivo descifrado no es texto.* | Una imagen, un archivo comprimido u otro binario cifrado. | **Descifrar a un archivo…** |
| *Este archivo es demasiado grande para descifrarlo en el editor.* | Mayor de 8 MB. | **Descifrar a un archivo…** |
| *GnuPG no pudo descifrar el archivo.* | Cualquier otro caso; **Detalles** muestra el propio mensaje de GnuPG. | **Reintentar** |

Una pestaña bloqueada suele tener también **Mostrar el texto cifrado**: un archivo con ASCII armor muestra
su armor en la pestaña, y uno binario se abre en una vista hexadecimal.

**Las pestañas restauradas siguen bloqueadas.** Las pestañas restauradas de tu última sesión están bloqueadas
hasta que las descifras, así que el inicio nunca te pide
una serie de frases de contraseña. Una pestaña así dice *Pulsa Intro para descifrar. Al cerrar la pestaña
no queda nada.* Pulsa Enter, o haz clic en **Descifrar**.

**Cifrado: Bloquear archivo** (`crypto.lockFile`), también en el menú contextual
de la pestaña y en la tarjeta de detalles, guarda un archivo cifrado abierto: su texto sale de la
memoria hasta que lo descifras de nuevo. Guarda antes el archivo; Editora no bloquea un
archivo con cambios sin guardar.

Cuando un archivo cifrado abierto cambia en el disco, Editora lo recarga de la forma habitual
y descifra el contenido nuevo.

![Una pestaña bloqueada de vendor.yaml.gpg: un candado, vendor.yaml.gpg está bloqueado, Cifrado para Release Team, Ninguna de tus claves puede abrir este archivo, un botón Mostrar el texto cifrado y un enlace Detalles; la barra de estado muestra Bloqueado](/screenshots/docs/encrypted-locked.png "Un archivo cifrado para otra persona sigue bloqueado.")

## Cifrar un archivo

**Cifrado: Cifrar archivo…** (`crypto.encryptFile`) cifra el archivo activo.
Está en **Herramientas ▸ Cifrado**, y como
**Cifrar…** en el menú contextual de una pestaña y en el menú contextual de un archivo en
el árbol del proyecto. Abre el [selector de destinatarios](#the-recipient-picker),
y después escribe el archivo cifrado junto al original: `notes.md` pasa a ser
`notes.md.gpg`, o `notes.md.asc` cuando eliges el formato **ASCII armor (.asc)**.
La pestaña cambia al archivo cifrado.

El original sin cifrar se queda en el disco hasta que decidas. Un aviso lo indica y ofrece
**Mover el original a la papelera** o **Conservarlo**; cuando Git sigue el original, el
aviso añade que Git también guarda sus versiones anteriores. Cuando el
[Historial local](/docs/local-history) guarda copias sin cifrar del
original, el aviso dice cuántas y ofrece **Eliminar historial…**, que pregunta
antes de eliminarlas.

**Guardar como** con un nombre que termine en `.gpg` o `.asc` también cifra: Editora abre
el selector antes de escribir. Una pestaña sin título se cifra de esta forma.

## El selector de destinatarios

El selector elige quién puede abrir el archivo. Tiene dos modos, **Claves públicas**
y **Frase de contraseña**.

**Claves públicas** lista las claves de tu llavero de GnuPG: primero tus propias claves, después
las personas para las que cifraste más recientemente, y después todas las demás por nombre. Escribe para
buscar por nombre, correo o ID de clave, muévete con ↑ y ↓, selecciona con Space, acepta
con Enter y cancela con Esc. Puedes elegir varias personas a la vez; cada una
puede abrir el archivo con su propia clave secreta.

![El selector Cifrar README.md en modo Claves públicas: Ada Lovelace y Sam Rivera marcados y mostrados como chips, Release Team sin marcar, una clave solo de firma en gris al final, un menú Formato y un botón Cifrar para 2 personas](/screenshots/docs/encrypt-recipients.png "El selector de destinatarios con dos personas elegidas; una clave que solo puede firmar aparece al final.")

- **Tu propia clave se incluye de forma predeterminada**, para que puedas volver a abrir el archivo.
  Desactívalo en [Ajustes ▸ Cifrado](#settings) (**Incluir siempre mi
  clave**). Si dejas fuera tu clave, el selector avisa *Tú no podrás abrir este archivo.*
  y su botón dice **Cifrar sin mi clave**.
- **Las claves que no has verificado** se marcan **Sin verificar**. Cuando eliges
  una, el selector muestra su huella completa y te pide que la compares con
  su propietario antes de compartir secretos.
- **Las claves que no pueden cifrar** aparecen al final con el motivo: **Caducada**,
  **Revocada**, **Desactivada**, **No válida** o **Solo firma**.
- **Importar clave pública…** añade una clave desde un archivo sin salir del selector.

Si no hay ninguna clave, el selector lo indica y ofrece **Usar una frase de
contraseña** e **Importar clave pública…**.

**Frase de contraseña** cifra con una frase de contraseña en lugar de con claves (cifrado
simétrico): cualquiera con la frase de contraseña puede abrir el archivo. Escríbela dos veces.
Editora guarda la frase de contraseña en memoria mientras el archivo está abierto, para que al guardar
no te la vuelva a pedir, y la olvida al cerrar la pestaña.

Cuando cifras un archivo, el selector también ofrece el **Formato**: **Binario
(.gpg)** o **ASCII armor (.asc)**, la forma de texto que puedes pegar en un correo.

### Destinatarios predeterminados de una carpeta: .gpg-id

Una carpeta puede indicar sus destinatarios predeterminados en un archivo `.gpg-id`: un ID de clave o
una huella por línea, el formato que usa el gestor de contraseñas
[`pass`](https://www.passwordstore.org/). Cuando cifras un archivo que todavía no está cifrado,
el selector empieza con las personas del `.gpg-id` más cercano en la carpeta del
archivo o por encima de ella (más tu propia clave). Así, un almacén de contraseñas abierto en Editora
cifra las entradas nuevas para las mismas personas que lo haría `pass`.

Para un archivo de este equipo, el selector tiene una casilla **Usar estos destinatarios en archivos nuevos
de *carpeta*/** que escribe el `.gpg-id` de la carpeta.

### Cambiar quién puede leer un archivo

**Cifrado: Cambiar destinatarios…** (`crypto.changeRecipients`) abre el selector
para el archivo cifrado activo, empezando por sus destinatarios actuales. El cambio
se aplica la próxima vez que guardas (el botón del selector dice **Aplicar al guardar**,
y el indicador de estado muestra *(sin guardar)*). Ejecutar **Cifrar archivo…** en un archivo que
ya está cifrado hace lo mismo.

## Guardar un archivo cifrado

**Guardar vuelve a cifrar el archivo** para sus destinatarios, en su formato (binario o
ASCII armor), antes de que nada llegue al disco: la copia de seguridad y los pasos de seguridad al guardar
de Editora solo ven los bytes cifrados.

**Un guardado que no se puede cifrar no escribe nada.** La pestaña muestra un aviso que
empieza con *No guardado.* y explica por qué, por ejemplo:

- *La clave pública de … no está en tu llavero, así que no se puede cifrar el archivo
  para esa persona. Importa la clave o cambia los destinatarios.*
- *Este archivo se abre con una frase de contraseña que Editora no tiene. Elige una
  con Cambiar destinatarios.*
- *La clave de un destinatario no puede cifrar: ha caducado, está revocada o solo sirve
  para firmar.*
- *GnuPG no está instalado, así que no se pudo cifrar el archivo.*

Tus ediciones se quedan en la pestaña; corrige la causa y vuelve a guardar.

**Guardar como con un nombre sin cifrado pregunta antes.** Guardar el texto de un archivo cifrado con un
nombre sin `.gpg`, `.pgp` o `.asc` muestra *¿Guardar sin cifrar?*: el archivo nuevo
es texto sin cifrar que puede leer cualquiera que pueda leer la carpeta. Haz clic en **Guardar
sin cifrar** para continuar; el original cifrado se queda como está. Guardar
como con otro nombre `.gpg` o `.asc` mantiene el archivo cifrado, en el formato que indica el
nuevo nombre.

**Cifrado: Quitar el cifrado…** (`crypto.removeEncryption`) hace lo mismo
a propósito: después de preguntar, guarda el texto como el archivo sin cifrar que está a su lado
(`notes.md.gpg` → `notes.md`) y la pestaña pasa a ser ese archivo.

## Comandos de cifrado

Todos están en **Herramientas ▸ Cifrado** y en la paleta de comandos. El modo de interfaz
simple no tiene menú Herramientas, así que allí están en la paleta.

| Acción | Comando |
| --- | --- |
| Cifrar el archivo activo | `crypto.encryptFile` |
| Cambiar para quién está cifrado el archivo activo | `crypto.changeRecipients` |
| Guardar el archivo cifrado activo como texto sin cifrar | `crypto.removeEncryption` |
| Bloquear el archivo cifrado activo | `crypto.lockFile` |
| Mostrar la tarjeta de detalles del cifrado | `crypto.showInfo` |
| Cifrar el texto seleccionado | `crypto.encryptSelection` |
| Descifrar el mensaje con armor del cursor | `crypto.decryptBlock` |
| Escribir el contenido descifrado en un archivo | `crypto.decryptToFile` |
| Firmar en claro el texto activo | `crypto.clearSign` |
| Escribir una firma separada del archivo activo | `crypto.signDetached` |
| Verificar una firma | `crypto.verifySignature` |
| Importar claves públicas a tu llavero | `crypto.importPublicKey` |
| Descifrar el archivo bloqueado de la pestaña activa (su botón **Descifrar** o **Reintentar**) | `crypto.decryptLocked` |
| Detener un descifrado en curso | `crypto.cancelDecrypt` |
| Mover a la papelera el original sin cifrar que nombra el aviso de la pestaña | `crypto.trashOriginal` |
| Establecer el programa `gpg` | `crypto.setGpgPath` |
| Cambiar un ajuste de cifrado desde la paleta | `crypto.changeSetting` |

Ninguno tiene tecla predeterminada; asigna una en [Mapas de teclado y atajos](/docs/keymaps/).

### Parte de un texto

**Cifrado: Cifrar la selección…** (`crypto.encryptSelection`) reemplaza el
texto seleccionado por un mensaje con ASCII armor para las personas que elijas, por
ejemplo un secreto dentro de una nota o un correo por lo demás sin cifrar. Si el texto cambia
mientras GnuPG trabaja, no se reemplaza nada.

**Cifrado: Descifrar el bloque del cursor** (`crypto.decryptBlock`) descifra el
mensaje con armor (`-----BEGIN PGP MESSAGE-----` … `-----END PGP MESSAGE-----`)
en el que está el cursor y muestra su texto en una tarjeta de solo lectura **Mensaje descifrado**
con **Copiar**, **Sustituir el bloque por el texto** y **Cerrar** (`crypto.copyPeeked`,
`crypto.replacePeeked`). Sustituir en un
archivo cifrado es seguro: al guardar se cifra de nuevo el archivo completo. Sustituir en un
archivo sin cifrar pone el secreto en ese archivo como texto sin cifrar, y la tarjeta lo indica.

**Cifrado: Descifrar a un archivo…** (`crypto.decryptToFile`) escribe el contenido
descifrado de un archivo cifrado en un archivo que eliges, para contenido que no es texto o
que es demasiado grande para editarlo. También funciona en una pestaña bloqueada.

### Claves

**Cifrado: Importar clave pública…** (`crypto.importPublicKey`) añade las claves
públicas de un archivo que eliges, o del archivo `.asc` abierto, a tu llavero de GnuPG,
e indica cuántas eran nuevas. Una clave pública `.asc` abierta también ofrece **Importar
clave** en un aviso.

### Firmas

Firmar usa tu clave secreta, así que puede que GnuPG te pida su frase de contraseña.

- **Cifrado: Firmar texto en claro** (`crypto.clearSign`) envuelve el texto activo en
  una firma en texto claro (`-----BEGIN PGP SIGNED MESSAGE-----`): el texto sigue siendo
  legible, y cualquiera con tu clave pública puede comprobar que no ha cambiado.
- **Cifrado: Firmar archivo (firma separada)** (`crypto.signDetached`) escribe
  `file.asc` junto al archivo guardado, una firma separada que otros pueden comprobar. Guarda
  antes el archivo, para que la firma coincida con lo que hay en el disco.
- **Cifrado: Verificar la firma** (`crypto.verifySignature`) comprueba un
  texto firmado en claro, el archivo activo frente al `.asc` o `.sig` que tiene al lado,
  o, en un archivo de firma abierto, el archivo que firma. El resultado nombra al firmante
  e indica si la firma es válida, si su clave está verificada y
  si la firma o la clave han caducado o se han revocado. Una *Firma no válida*
  significa que el texto cambió después de firmarse.

## Frases de contraseña

De forma predeterminada, **GnuPG pide las frases de contraseña** con la petición propia de gpg-agent (su
*pinentry*), y la caché de frases de contraseña de GnuPG funciona igual que en un terminal.
Editora nunca ve la frase de contraseña.

**Editora pregunta** con su propia petición, y entrega la frase de contraseña directamente a GnuPG
sin guardarla, cuando:

- gpg-agent no puede mostrar aquí una petición, porque su pinentry necesita un terminal o
  no hay ninguno. La petición lo indica.
- el archivo está cifrado solo con una frase de contraseña. Editora guarda esa frase de contraseña
  en memoria mientras la pestaña está abierta, para que al guardar no te la vuelva a pedir, y la olvida
  al cerrar la pestaña.
- eliges **Editora** como **Petición de la frase de contraseña** en
  [Ajustes ▸ Cifrado](#settings).

Para usar el propio diálogo de GnuPG en lugar de un pinentry de terminal, instala un
pinentry gráfico (`pinentry-mac`, `pinentry-gnome3` o `pinentry-qt`) e indica
`pinentry-program` en `~/.gnupg/gpg-agent.conf`. La fila **Petición de la frase de contraseña** de Doctor
muestra cuál usa gpg-agent.

![La petición de frase de contraseña de Editora sobre la pestaña de wifi.txt.gpg, un archivo cifrado solo con una frase de contraseña: Escribe la frase de contraseña de wifi.txt.gpg, un campo de frase de contraseña y los botones Cancelar y Descifrar](/screenshots/docs/encrypted-passphrase.png "Un archivo solo con frase de contraseña: Editora pide la frase él mismo.")

## Qué deja fuera Editora de un archivo cifrado

Mientras un archivo cifrado está abierto, Editora trata su texto como confidencial y lo mantiene
fuera de todo lo que de otro modo escribiría o enviaría a otro sitio:

- **Sin recuperación tras fallos.** Editora no guarda ninguna copia de recuperación de las ediciones
  sin guardar de un archivo cifrado, así que se pierden si Editora se bloquea. Guarda a menudo, o activa
  el guardado automático. (Se elimina una copia tomada antes de cifrar el archivo).
- **Sin historial local.** No se registra nada de los archivos cifrados. Un archivo `.asc`
  que no es un mensaje cifrado, como una clave pública o una firma,
  se registra como cualquier otro archivo de texto.
- **Los marcadores y los puntos de interrupción** solo conservan los números de línea, no el texto de la línea.
- **Sin notas personales**: una nota guarda una copia sin cifrar del texto al que
  se refiere.
- **Sin servidores de lenguaje**, a menos que actives **Dejar que los servidores de lenguaje lean
  archivos cifrados** en Ajustes ▸ Cifrado. Un servidor de lenguaje recibe todo el
  texto descifrado y puede guardarlo en sus propias cachés o registros.
- **Sin agentes, clientes MCP ni acciones de IA**: el agente integrado y los clientes MCP
  no pueden leer el archivo, y las acciones de IA no envían su texto a ningún sitio.
- **Sin vista previa HTML en vivo**: una página cifrada no tiene globo, el texto descifrado
  nunca llega al servidor de vista previa, y los archivos `.gpg`, `.asc` y `.pgp` nunca
  se sirven, ya que cualquier script que ejecute una página en vista previa podría leerlos. Esto
  incluye un archivo que cifras mientras la vista previa está en marcha: después de **Cifrar archivo…**
  la dirección antigua solo sirve el archivo sin cifrar que quedó en el disco, si lo conservaste,
  nunca tus ediciones (consulta [HTML](/docs/html-live-preview#encrypted-files)).
- **Sin barras de cambios de Git ni blame**, sin vistas previas de diagramas (se renderizan mediante
  archivos temporales; los bloques Mermaid de un archivo Markdown cifrado se muestran como código),
  y Reemplazar en archivos no reescribe los archivos cifrados que no están abiertos.
- **Exportar, imprimir y las herramientas externas preguntan antes**, una vez por pestaña: exportar o
  imprimir escribe el texto sin cifrar, y una herramienta externa recibe el texto
  descifrado.

Los archivos cifrados en un [host remoto](/docs/remote/), en un contenedor o en WSL se
leen y se escriben como bytes cifrados; se descifran en tu equipo, donde
están tus claves.

## Ajustes

**Ajustes ▸ Cifrado**:

| Ajuste | Qué hace |
| --- | --- |
| **Ruta de gpg** | Déjalo vacío para buscar `gpg` en el PATH y en las carpetas de instalación habituales (GPG Suite, Gpg4win, Git for Windows). La página muestra qué `gpg` se encontró. |
| **Incluir siempre mi clave** | Activado de forma predeterminada: un archivo que cifras para otras personas también se cifra para ti. |
| **Petición de la frase de contraseña** | **GnuPG (gpg-agent)** (predeterminado) o **Editora**. Editora siempre pregunta en los archivos que solo usan frase de contraseña, y siempre que GnuPG no puede mostrar su propia petición. |
| **Dejar que los servidores de lenguaje lean archivos cifrados** | Desactivado de forma predeterminada. |

## Doctor

**Ver: Doctor** tiene una sección **Cifrado** con dos filas:

- **GnuPG**: el `gpg` que usa Editora y su versión, o *No está instalado. Solo
  lo necesitan los archivos cifrados.*
- **Petición de la frase de contraseña**: el pinentry que usa gpg-agent. Un aviso significa que GnuPG
  no puede mostrar su petición en Editora (un pinentry de terminal, o ninguno), así que Editora
  pregunta en su lugar; indica cómo instalar uno gráfico. Con **Editora**
  elegido en Ajustes, la fila dice *Pregunta Editora (Ajustes)*.

## Instalar GnuPG

GnuPG solo es necesario para los archivos cifrados. Instálalo y vuelve a abrir el archivo (o
haz clic en **Descifrar**); si Editora sigue sin encontrarlo, indica la **Ruta de gpg** en
Ajustes ▸ Cifrado.

- **macOS**: `brew install gnupg` con [Homebrew](https://brew.sh/), o instala
  [GPG Suite](https://gpgtools.org/), que incluye un diálogo gráfico de frase de contraseña.
  El GnuPG de Homebrew suele venir con un pinentry de terminal, así que Editora
  pide las frases de contraseña él mismo; para el propio diálogo de GnuPG,
  `brew install pinentry-mac` e indícalo como `pinentry-program` en `~/.gnupg/gpg-agent.conf`.
- **Linux**: instala el paquete `gnupg`: `sudo apt install gnupg` en Debian
  y Ubuntu, `sudo dnf install gnupg2` en Fedora. La mayoría de los escritorios ya lo
  tienen, con un pinentry gráfico.
- **Windows**: instala [Gpg4win](https://www.gpg4win.org/). Editora también encuentra
  el `gpg` que viene con Git for Windows.

Si todavía no tienes una clave, crea una con `gpg --full-generate-key` (o
Kleopatra en Windows, GPG Keychain en macOS), o cifra con una frase de contraseña
en su lugar.

## El complemento de GnuPG

El cifrado forma parte de Editora, no es un complemento. El complemento `gpg-tools` del registro
está retirado: consulta [complementos retirados](/docs/plugins#publishing).
