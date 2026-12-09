---
title: Sincronización de ajustes
description: "Mantén los fragmentos, las abreviaturas, las plantillas, tu diccionario personal y tus atajos iguales en todos tus equipos, mediante un repositorio Git privado tuyo."
source: 10f8ed2b8623
---

La sincronización de ajustes mantiene cinco tipos de datos personales iguales en todos los equipos
en los que usas Editora. Los datos viajan a través de un **repositorio Git tuyo**; no hay
cuenta de Editora ni servidor de Editora. Está **desactivada de forma predeterminada**.

## Qué se sincroniza

| Datos | Archivo en la [carpeta de configuración](/docs/configuration) |
| --- | --- |
| Fragmentos | `snippets/<language>.json` |
| Abreviaturas | `abbreviations.json` |
| Plantillas | `templates/<id>.json` |
| Diccionario personal | `dictionary.txt` |
| Atajos | parte de `settings.json`; `keybindings.json` en el repositorio |

Cada uno de los cinco tiene su propio interruptor en **Qué sincronizar**, así que puedes dejar
uno fuera.

No se sincroniza nada más. Tus demás preferencias de `settings.json` (incluido
el mapa de teclado que usas), las macros, los temas, los complementos y el estado de la sesión se quedan en el
equipo donde se crearon. La tarjeta **Qué sincronizar** también lo dice.

### Atajos

**Atajos** sincroniza los atajos de teclado que cambiaste en la
[página Atajos de teclado](/docs/keymaps#rebinding-commands): cada reasignación, cada atajo
que quitaste y cada restablecimiento. Abarca los cambios que hiciste en **todos los mapas
de teclado**: Editora guarda un conjunto por mapa de teclado para todos los sistemas, así que una combinación que
cambias en un Mac cambia también en Linux y Windows (Ctrl en uno es Cmd en el
otro en los mapas de teclado que tienen una variante para macOS). Un `keybindings.json` de esta versión
no lo lee un Editora más antiguo.

Qué mapa de teclado usa un equipo es decisión de ese equipo y no se sincroniza. Un equipo
que usa otro mapa de teclado conserva tus cambios al mapa de Emacs, por ejemplo, y los usa
cuando lo cambias a Emacs.

Un atajo de una macro, una herramienta externa o una configuración de ejecución se sincroniza
como cualquier otro, pero la macro, la herramienta o la configuración de ejecución en sí no. En un
equipo que no la tiene, el atajo no hace nada.

## Configurarla

Necesitas tener `git` instalado y un repositorio Git que esté vacío o que ya
use para sincronizar otro de tus equipos. Usa un repositorio **privado**:
los fragmentos y las plantillas pueden contener texto privado.

1. Abre **Ajustes → Sincronización**, o ejecuta **Sincronización de ajustes: Configurar…** (`sync.setup`).
2. Pega la URL del repositorio en **Repositorio**, por ejemplo
   `git@github.com:you/editora-sync.git`, y revisa la **Rama**.
   Cuando la [CLI de GitHub](/docs/github) está instalada y con la sesión iniciada, **Crear en
   GitHub…** pide un nombre, crea un repositorio privado y rellena la
   URL.
3. Haz clic en **Conectar**.

![La página Sincronización de la ventana de ajustes: un campo de URL del repositorio, un campo de rama con un botón Conectar, una fila de estado que dice No conectado con los botones Sincronizar ahora y Abrir carpeta de sincronización, y los primeros interruptores de Qué sincronizar para fragmentos, abreviaturas, plantillas y el diccionario personal](/screenshots/docs/settings-sync.png "Ajustes → Sincronización antes de conectar.")

El campo **Repositorio** no admite una URL con una contraseña o un token dentro
(`https://me:TOKEN@host/…`, o un token usado como nombre de usuario): el campo se pone
rojo, dice por qué y no se guarda nada. Una URL así quedaría en texto plano en tus
ajustes. Inicia sesión mediante un gestor de credenciales de Git (para GitHub,
`gh auth setup-git`), o usa una URL SSH. Un nombre de **Rama** que Git
rechazaría, como `a..b`, pone ese campo en rojo de la misma forma y no se guarda.

Conectar examina el repositorio antes de cambiar nada. Si ya contiene
datos, un diálogo indica cuántas entradas llegarían a este equipo, cuántas
enviaría este equipo y cuántas difieren en ambos. Conectar no quita nada en
ninguno de los dos lados. Mientras examina, **Cancelar** deja de esperar; no
cambia nada en ninguno de los dos lados.

Si Conectar no puede continuar (falta el repositorio o la rama, no se puede
acceder al repositorio, o GitHub informa de un error), la fila **Estado** dice por qué. El
motivo se queda ahí hasta que edites el repositorio, lo intentes de nuevo o te desconectes.

Repite los mismos pasos en cada uno de tus otros equipos, con la misma URL.
**Desconectar** deja de sincronizar en este equipo y deja el repositorio y
tus archivos locales como están.

## Cuándo se sincroniza

Con **Sincronizar automáticamente** activado, Editora sincroniza:

- unos segundos después del arranque,
- alrededor de medio minuto después de que cambies un fragmento, una abreviatura, una plantilla,
  el diccionario o un atajo (una reasignación, un restablecimiento o un cambio de mapa de teclado), y
- con el intervalo fijado en la página (15 minutos de forma predeterminada), mientras una ventana de
  Editora tiene el foco.

**Sincronización de ajustes: Sincronizar ahora** (`sync.now`) y el botón **Sincronizar ahora** ejecutan una
cuando quieras. Un archivo que editas a mano en la carpeta de configuración lo recoge la siguiente
sincronización programada.

Mientras se ejecuta una sincronización, **Cancelar** en la página Sincronización la detiene, hasta el momento en que
empieza a escribir los archivos combinados en este equipo. Una sincronización cancelada no cambia
nada aquí, y la siguiente empieza de cero. Una vez que se están escribiendo los archivos,
es demasiado tarde: la página lo dice y la sincronización termina.

La fila **Estado** empieza con una píldora:

- verde **Conectado**, con cuándo se sincronizó por última vez (*sincronizado hace 5 min*, o *aún
  sin sincronizar*);
- ámbar **No conectado**: la sincronización no está configurada o está desactivada, otro
  Editora con la misma carpeta de configuración se encarga de sincronizar, o no se pudo
  acceder al repositorio y la siguiente sincronización lo reintenta por sí sola;
- rojo **La sincronización falla**: te necesita, por ejemplo porque se rechazó el inicio de sesión,
  el repositorio no está, falta `git`, o una eliminación grande
  espera a **Sincronizar de todos modos**.

Mientras se ejecuta una sincronización, la píldora añade *sincronizando…*. La línea de debajo da el
motivo por el que falló una sincronización, o lo que hizo la última, por ejemplo «3 recibidas,
1 enviadas». Los cambios que llegan se aplican a todas las ventanas abiertas sin
reiniciar.

## Cómo se combinan los cambios

Los cambios se combinan **entrada por entrada**, no archivo por archivo: un fragmento, una
abreviatura, una palabra del diccionario, un atajo. Dos equipos que añadieron cada uno un
fragmento al mismo lenguaje acaban ambos con los dos, y dos equipos que
reasignaron cada uno un comando distinto conservan ambas reasignaciones. Una plantilla se combina como
un archivo completo.

Cuando la **misma entrada** cambió en dos equipos, el equipo que sincroniza
conserva su propia versión. La otra versión no se pierde: queda en el
historial de Git del repositorio. La fila de estado nombra las entradas a las que les pasó esto.

Un archivo que no se puede leer en uno de los dos lados, o que escribió un Editora
más nuevo, se deja como está en ambos lados y se nombra en la fila de estado.

Una sincronización que quitaría más de la mitad de una categoría que tiene diez o más
entradas se detiene y pregunta primero: la página Sincronización muestra **Sincronizar de todos modos**. Así se evita que un
archivo dañado en un equipo vacíe los demás.

## Copias de seguridad

Antes de que una sincronización sustituya o borre un archivo de tu carpeta de configuración, copia ese
archivo a `sync/backups/<timestamp>/` en la carpeta de configuración. Los atajos que sustituye
se guardan ahí como `keybindings.json`. Se conservan los últimos diez
conjuntos. **Abrir carpeta de sincronización** en la página Sincronización abre la carpeta.

## Credenciales y fallos

Editora inicia sesión en el repositorio con **tus propias credenciales de Git o tu clave
SSH**, las mismas que usa `git` en un terminal, y no guarda ninguna propia.

Cuando la URL del repositorio guardada contiene una contraseña o un token, por ejemplo una
escrita a mano en `settings.json`, la página Sincronización muestra un aviso sobre el
repositorio con dos botones. **Quitar de la URL** guarda la URL sin el
secreto; la siguiente sincronización inicia sesión con tu gestor de credenciales o tu clave SSH, así que configura
uno antes. **Mantener por ahora** oculta el aviso hasta que Editora se vuelva a iniciar.
**Exportar configuración…** siempre deja ese secreto fuera del archivo.

Con más de una cuenta en la [CLI de GitHub](/docs/github) (una cuenta personal y una
de trabajo, que se alternan con `gh auth switch`), la sincronización no depende de cuál
esté activa. Averigua cuál de tus cuentas de `gh` puede leer el
repositorio, recuerda el nombre de esa cuenta en este equipo e inicia sesión con ella
a partir de entonces; la fila **Estado** de Ajustes → Sincronización nombra la cuenta. Esto
se aplica a un repositorio `https://` en un host en el que `gh` tiene la sesión iniciada. Una URL SSH
u otro gestor de credenciales inicia sesión de la forma en que lo hace tu `git`. En cualquier caso, Git
pide el token a `gh`, y Editora nunca lo ve ni lo guarda.

Una configuración de Git que reescribe la URL del repositorio (una regla insteadOf, por
ejemplo una que convierte las URL HTTPS de GitHub en SSH) no afecta a la sincronización:
el repositorio se reconoce por la URL que escribiste.

Una sincronización automática nunca pide una contraseña ni una frase de contraseña y nunca abre un
diálogo. Si falla, el motivo aparece una vez en la barra de estado y un segmento
**Sinc. ⚠** se queda ahí hasta que una sincronización tenga éxito; al hacer clic en él se abre
Ajustes → Sincronización. Una sincronización que inicias tú con Sincronizar ahora puede usar tu
gestor de credenciales de Git.

Si una sincronización no puede acceder al repositorio, no cambia nada localmente y la siguiente
sincronización lo vuelve a intentar. Una sincronización interrumpida a medias la repite por completo la
siguiente.

Cuando dos procesos de Editora comparten una carpeta de configuración (consulta
[`--new-instance`](/docs/cli#one-editor-not-two)), solo sincroniza el primero.

## Comandos

| Acción | Comando | Tecla predeterminada |
| --- | --- | --- |
| Abrir los ajustes en la página Sincronización | `sync.setup` | (paleta) |
| Sincronizar una vez | `sync.now` | (paleta) |
| Activar o desactivar la sincronización automática | `sync.toggleAuto` | (paleta) |

## Relacionado

- [Fragmentos y plantillas](/docs/snippets-templates) y
  [Configuración](/docs/configuration) describen los archivos que se sincronizan.
- [Mapas de teclado y atajos](/docs/keymaps) describe cómo reasignar un comando.
- **Exportar configuración…** crea un archivo único de toda la carpeta de
  configuración; consulta [Exportar y restablecer](/docs/configuration#export-and-reset).
