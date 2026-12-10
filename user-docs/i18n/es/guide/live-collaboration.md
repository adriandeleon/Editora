---
title: Live Collab
description: "Edita el mismo proyecto con otras personas en tiempo real, cada una en su propio Editora, con sus cursores, sus nombres y las funciones de lenguaje: sin cuenta y sin ningún servidor nuestro."
source: f4feeb5c2ce2
---

Live Collab permite que varias personas editen los mismos archivos a la vez, cada una
en su propia copia de Editora en su propio equipo. Todos ven los cursores
y las selecciones de los demás en su color, con su nombre, y lo que acaban de escribir
queda teñido durante un momento.

Una persona **hace de anfitrión**: su proyecto y sus archivos son los que se editan,
guardados en su disco. Las demás **se unen** con un enlace de invitación y una clave SSH.
No hay cuenta de Editora ni servidor de Editora: los invitados se conectan directamente al
anfitrión, o a través de un host SSH en el que todos podéis iniciar sesión, y la conexión
está cifrada de extremo a extremo.

| Acción | Comando |
| --- | --- |
| Compartir el proyecto de esta ventana | `collab.shareProject` |
| Compartir el proyecto a través de un host SSH | `collab.shareProjectSsh` |
| Compartir solo el archivo activo | `collab.share` |
| Copiar una invitación nueva | `collab.copyInvite` |
| Unirse | `collab.join` |
| Dejar de compartir, o salir | `collab.stop` |
| La ventana de herramientas Live Collab | `tool.collaboration` |

## Ser anfitrión

Abre el proyecto y ejecuta **Live Collab: Compartir proyecto**. Editora empieza a
escuchar y copia un enlace de invitación en el portapapeles; envíaselo a un invitado.
Cada enlace sirve para una persona, una vez, durante diez minutos: **Copiar invitación**
crea otro.

Cuando llega un invitado, Editora te pregunta si dejarle entrar: como
**editor**, como **observador** que solo mira, o no dejarle entrar. Muestra el nombre
que dio y la huella de su clave SSH, y puede recordar la clave para que la misma
persona entre la próxima vez sin preguntar. Un invitado espera tres minutos tu
respuesta; después, la pregunta se cierra, y responderla tarde no deja entrar a nadie. Un
nombre con saltos de línea u otros caracteres de control se limpia, y uno con el
`·` del nombre de un agente de IA lo pierde, para que ningún invitado pueda hacerse pasar por el agente de alguien.

Los invitados llegan a tu equipo en la dirección de la invitación: en la misma
red, a través de una VPN o Tailscale, o a través de un host SSH (más abajo). Editora elige
la dirección local de la red por la que tu equipo llega a internet,
saltándose los puentes de contenedores y de máquinas virtuales (`docker0`, `virbr0`,
`vboxnet0`…); Ajustes → Live Collab fija otra, y el puerto.

### Lo que pueden ver los invitados

Los invitados exploran las carpetas de tu proyecto en la ventana de herramientas Live Collab y abren
archivos desde ahí. Nunca ven:

- lo que Git ignora (tus archivos `.gitignore`, también los anidados, y
  `node_modules`),
- los archivos `.git`, `.env` y `.env.*`, las carpetas `.ssh` y `.gnupg`,
- claves, credenciales y archivos cifrados,
- enlaces, ni nada fuera del proyecto, se escriba como se escriba (otra combinación de mayúsculas
  y minúsculas en macOS y Windows llega al mismo archivo, y se comprueba como el archivo
  en el disco).

Un archivo que abre un invitado se abre en tu lado como pestaña en segundo plano, que se vuelve a cerrar
cuando ya ningún invitado tiene el archivo abierto (o dejas de compartir), salvo que lo hayas
mirado o tenga cambios sin guardar. Un invitado puede tener hasta 64 archivos abiertos
a la vez. Guardar te corresponde a ti:
**Guardar** en la pestaña de un invitado te pide que guardes, con tus ajustes (codificación, finales
de línea, formatear al guardar), y la pestaña del invitado muestra cuándo tu copia tiene cambios
sin guardar. Cerrar la pestaña de un archivo en tu lado termina las copias de ese archivo de los invitados.

Un invitado no puede guardar un archivo que ejecuta código en tu equipo al guardarse:
scripts de compilación y wrappers (`build.gradle`, `settings.gradle`, `pom.xml`,
`package.json`, `Cargo.toml`, `build.rs`, `Makefile`, `*.sbt`…) y los archivos de
`.editora/`, `.vscode/` y `.mvn/`. Los editores pueden cambiarlos igualmente; las ediciones
se quedan en tu copia sin guardar, la barra de estado te dice quién lo pidió, y tú las revisas
y las guardas.

### A través de un host SSH

Cuando tus invitados no pueden llegar a tu equipo, ejecuta **Live Collab: Compartir proyecto
a través de un host SSH…** e indica un host SSH en el que tú y ellos podáis iniciar sesión:
`host`, `user@host:port` o un `Host` de tu `~/.ssh/config`. Editora inicia sesión
como lo hace para los [archivos remotos](/docs/remote) y reenvía un puerto de ese host a
tu sesión; la invitación nombra el host. Cada invitado inicia sesión ahí con su
propia cuenta.

No se instala nada en esa máquina y no se abre ningún puerto a la red. El
host SSH solo ve tráfico cifrado, y no puede hacerse pasar por ti: la invitación
fija el certificado de tu sesión. Necesita permitir el reenvío TCP, como hace OpenSSH
de forma predeterminada. Si tu conexión SSH se cae, Editora vuelve a iniciar sesión y conserva
el mismo puerto, así que las invitaciones que ya enviaste siguen funcionando.

## Unirse

Copia el enlace de invitación, ejecuta **Live Collab: Unirse**, y comprueba el enlace, tu
nombre y la clave SSH que demuestra quién eres (de tu agente SSH o de `~/.ssh`).
Una vez que el anfitrión te deja entrar, la ventana de herramientas Live Collab muestra los archivos
del proyecto; ábrelos desde ahí (`Enter`, un doble clic, o clic derecho ▸ Abrir).

Tus pestañas son copias: los archivos se quedan en el equipo del anfitrión. El autocompletado, la información emergente,
ir a la definición, las referencias, el esquema, el plegado, el resaltado semántico, las sugerencias
insertadas y los problemas vienen todos del servidor de lenguaje **del anfitrión**, como si el
proyecto fuera tuyo. Lo que cambiaría archivos que el anfitrión no te ha mostrado
—renombrar, correcciones rápidas, formatear— no se ofrece a los invitados. Ir a la definición
dentro de una biblioteca abre su código fuente en solo lectura: solo un archivo de código fuente de una
carpeta de dependencias o de herramientas (`node_modules`, `~/.m2`, `~/.gradle`,
`~/.cargo`, `site-packages`…), nunca un archivo que tu sesión compartida oculta ni un archivo
de credenciales como `gradle.properties` o `settings.xml`.

Si tu conexión se cae, Editora vuelve a conectar durante dos minutos y recupera
todos los archivos que tenías abiertos, sin perder nada.

## Quién está dónde

La ventana de herramientas Live Collab enumera a todos los de la sesión, el archivo en el que está cada uno
y su rol. Las pestañas compartidas, y los archivos del árbol de un proyecto al que te uniste, llevan
un punto del color de cada persona que está ahí.

- **Seguir** abre el archivo en el que está alguien y mantiene su cursor a la vista. Escribir
  o hacer clic en el editor deja de seguirle.
- **Quitar** (solo el anfitrión) desconecta a un invitado, que no puede volver a conectarse sin una
  invitación nueva; Editora pregunta antes. Un invitado cuya conexión se ha caído aparece
  como **reconectando**, y también se puede quitar.
- **Dejar de compartir** termina la sesión para todos; **Salir** la termina para ti.

## Agentes de IA

Un agente de IA que trabaja a través de tu Editora —Claude Code u otro cliente del
[servidor MCP de Editora](/docs/mcp), o el panel del Agente de IA— participa en la
sesión como un participante propio. Cuando edita un archivo compartido, todos ven
su texto teñido en su propio color, su cursor con su nombre, como
**Claude Code · Hana**, y una fila para él en la ventana de herramientas Live Collab que
dice de quién es el agente. Puedes seguirlo como a cualquier otro.

Un agente siempre lleva el nombre de la persona a través de cuyo Editora trabaja, así que
no puede hacerse pasar por otra persona. Sale de la sesión cuando sale esa persona, y
no tiene un botón Quitar propio: quitar a la persona quita a sus agentes.
El agente de un invitado solo puede editar si el invitado es editor, no observador.

## Ajustes

Ajustes → Live Collab:

- **Tu nombre**: lo que ven los demás. Vacío usa tu nombre de autor.
- **Clave SSH para unirte**: la clave que Live Collab: Unirse elige primero.
- **Puerto** y **Escuchar en**: dónde escucha tu sesión cuando eres anfitrión (`0`:
  cualquier puerto libre; vacío: todas las interfaces de red).
- **Dirección en las invitaciones**: la dirección que usan los invitados para llegar a ti, cuando no
  es tu primera dirección local (una dirección de VPN o Tailscale, por ejemplo).
- **Etiquetas de nombre** y **Texto nuevo de otros**: cuánto tiempo permanece un nombre sobre el
  cursor de alguien después de que lo mueva, y cuánto tiempo queda teñido lo que escribió.

## Límites

- La sesión termina cuando sale el anfitrión; no se puede pasar el rol de anfitrión a otro.
- Solo se puede compartir un proyecto que está en el propio equipo del anfitrión, no uno abierto por
  SFTP.
- Un archivo cuyo texto ocupa más de 16 MB no se comparte. Un archivo compartido que
  crece más allá de lo que puede llevar un mensaje (32 MB, por ejemplo por un pegado enorme en el
  lado del anfitrión) termina las copias de los invitados.
- Los invitados no pueden iniciar las compilaciones, las pruebas, las sesiones de depuración ni los terminales del anfitrión.
- Admitir a un **editor** significa confiarle código que se ejecuta en tu
  máquina, como lo harías con alguien que puede hacer push a tu repositorio: puede
  cambiar cualquier archivo de código fuente compartido, y lo que cambia se ejecuta cuando compilas, pruebas
  o ejecutas. Los archivos de ajustes de compilación y ejecución necesitan que los guardes tú (más arriba), pero revisa
  lo que cambió un editor antes de ejecutar nada. Admite como observadores a las personas en las que no
  confías hasta ese punto.
