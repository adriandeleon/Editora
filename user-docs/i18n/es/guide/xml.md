---
title: XML & pom.xml
description: "El servidor XML lemminx, sus ajustes, el trabajo sin él y el servidor de pom.xml que entiende Maven."
source: e6ec81625364
---

Los archivos XML obtienen la inteligencia de código de lemminx, y un `pom.xml` de Maven, de lemminx con su extensión de Maven.

## Servidor de lenguaje

Los archivos XML usan **lemminx**, el servidor de lenguaje XML de Red Hat. Editora instala una
versión fija (consulta [Instalar lemminx](#installing-lemminx)), y un
`pom.xml` en una carpeta de confianza recibe en su lugar el
[servidor que entiende Maven](#pomxml-and-the-maven-server). Si los servidores
de lenguaje están desactivados (Ajustes → LSP), el primer archivo XML que abre una ventana pregunta
si quieres activarlos, una vez por ventana.

Además de `.xml`, `.xsd`, `.xsl` y las demás extensiones habituales, estos dialectos
XML se abren como XML, con resaltado, plegado, comentarios y el servidor
de lenguaje: los DTD y sus archivos de entidades y de módulos (`.dtd`, `.ent`, `.mod`),
RELAX NG (`.rng`), XSL-FO (`.fo`), XSpec, Schematron (`.sch`), los archivos de MSBuild y
NuGet (`.csproj`, `.vbproj`, `.fsproj`, `.props`, `.targets`, `.nuspec`),
`.resx`, XAML, XLIFF (`.xlf`, `.xliff`), las listas de propiedades (`.plist`), XUL, KML,
GPX, las bibliotecas de etiquetas JSP (`.tld`), Java Web Start (`.jnlp`), XMI y DITA
(`.dita`, `.ditamap`). Un archivo cuyo nombre no indica ningún lenguaje y que empieza por
`<?xml` (un `AndroidManifest`, por ejemplo) también es XML; consulta
[Cuando el nombre del archivo no dice nada](/docs/languages#when-the-file-name-says-nothing).

Cinco de esas extensiones pertenecen también a otros formatos, así que un archivo `.mod`, `.sch`,
`.props`, `.targets` o `.fo` se abre como XML solo cuando su texto empieza por
`<` (tras las líneas en blanco o la marca de orden de bytes que haya). Un módulo de Modula-2 o un
esquemático de KiCad se abre como texto sin formato y nunca llega al servidor XML. Escribir un `<` al
principio de un archivo así lo vuelve a hacer XML; se respeta un lenguaje que hayas elegido tú o un
shebang.

Los archivos XML del proyecto comparten un servidor, y todos los archivos XML fuera del
proyecto comparten **uno más por ventana**, sea cual sea la carpeta o el módulo de Maven en que estén,
en lugar de un servidor por carpeta; la línea de estado llama a la carpeta de ese servidor
*archivos fuera del proyecto*. Un archivo XML mantiene el servidor hasta
las **100.000 líneas**, incluso por encima del límite **Desactivar el servidor de lenguaje por encima de**
(50.000 líneas por defecto); a partir de 200.000 líneas (o 16 MB) todos los archivos se abren
en modo de archivo grande, sin su servidor de lenguaje (consulta
[Rendimiento](/docs/troubleshooting#performance)).

### Lo que añade el servidor XML

- **Validación** con la gramática XSD, DTD o RELAX NG del archivo. Un archivo que
  no nombra ninguna gramática no recibe el problema "No grammar constraints"; consulta
  [Archivos sin gramática](#xml-settings).
- **Autocompletado** de los elementos, atributos y valores enumerados del esquema.
  Aparecen primero tras `<` y dentro de un elemento; *Insert Comment* e *Insert
  CDATA* se listan al final.
- **Ir a la definición** y Ctrl/Cmd-clic en un `schemaLocation`, un identificador de sistema de DOCTYPE
  o un href de `xml-model` abre ese esquema o DTD, y en el `href`
  de un `xsl:include` o `xsl:import` (o un `xi:include` de XInclude) abre
  ese archivo, resuelto respecto a la carpeta del documento. También funcionan un href con codificación por
  porcentaje (`sub%20dir/lib.xsl`), una URI `file:` y un XInclude en el espacio de nombres
  predeterminado, igual que `file://localhost/…` y un href con una `?query`. En un
  `schemaLocation` dentro de un XSD (`xs:include`, `xs:import`) abre el
  esquema incluido. Cuando falta el archivo que nombra un enlace (un include, una ubicación
  de esquema, un DOCTYPE), la línea de estado dice *lib.xsl no existe*. En un
  elemento o atributo vinculado a un XSD, va a la declaración en el XSD.
  Un `pom.xml` en el servidor de Maven recibe lo mismo: F12 en su ubicación de esquema o
  en un elemento que la extensión de Maven no maneja va al esquema POM.
- **Mostrar documentación** y **Mostrar el problema en el cursor** muestran el problema completo
  en el cursor encima de cualquier documentación, incluida la lista de lemminx de los
  elementos o valores permitidos ahí.
- **Formatear documento** formatea a través del servidor, con los valores predeterminados de XML de VS Code
  bajo los [ajustes de más abajo](#xml-settings): se conservan hasta dos
  líneas en blanco seguidas, una etiqueta de apertura escrita en varias líneas (la cabecera
  `<project>` de un pom, por ejemplo) conserva sus saltos de línea con sus líneas de
  continuación sangradas en dos, y los comentarios y el CDATA se dejan como están escritos. Los espacios
  repetidos y los saltos de línea dentro del texto de un elemento se unen, salvo que el
  elemento esté en **Mantener el texto tal cual en** o tenga
  `xml:space="preserve"`.
- **Tab** vuelve a sangrar la línea actual como la formatearía el servidor,
  también con el cursor dentro de la etiqueta de apertura de un elemento. Cuando el servidor no da
  respuesta, Tab sangra como lo hace sin servidor.
- **Correcciones rápidas.** En un archivo sin gramática, las correcciones *Generate … and
  bind* de lemminx (XSD, DTD o RelaxNG) escriben el archivo de gramática junto al documento
  y vinculan el documento a él con `xsi:noNamespaceSchemaLocation`, un DOCTYPE
  o `xml-model`. Estas correcciones solo se ofrecen mientras
  [Archivos sin gramática](#xml-settings) informa de algo; **XML: Generar
  gramática…** las ofrece tenga el valor que tenga. *Bind to existing
  grammar/schema* hace lo mismo que **XML: Vincular a una gramática…**. Una corrección que no se puede
  aplicar cierra cualquier pestaña que haya abierto. Las gramáticas generadas y las correcciones se sangran
  como el archivo, tal como está sangrado ahora y no como cuando se abrió.
  *Minify XML* no se ofrece como corrección de un problema; está en Generar,
  y en Acciones de código en una línea sin problemas.
- **Renombrar** dice que no puede renombrar donde el servidor se niega, en lugar de
  abrir un diálogo que no hace nada.
- **Lentes de código** en las declaraciones de XSD y DTD cuentan sus referencias, cuando
  las lentes de código están activadas. Se vuelven a pedir cuando el servidor dice que cambiaron,
  por ejemplo después de cambiar los catálogos XML.

Cuatro comandos de la paleta lo acompañan:

| Comando | Qué hace |
| --- | --- |
| **XML: Revalidar archivo** | Vuelve a validar el archivo, después de que su esquema o DTD cambiara en el disco. También funciona en un `pom.xml` en el servidor de Maven. |
| **XML: Revalidar todos los archivos abiertos** | Olvida las gramáticas en caché y vuelve a validar todos los archivos XML abiertos. |
| **XML: Vincular a una gramática…** | Elige un archivo XSD, DTD o RELAX NG y vincula el documento a él con una ubicación de esquema (`xsi:noNamespaceSchemaLocation` o `xsi:schemaLocation`), un DOCTYPE o una instrucción `<?xml-model?>`. Solo archivos locales. Un `xml-model` de Schematron contiene reglas, no una gramática, así que no cuenta como vínculo. |
| **XML: Generar gramática…** | Pide al servidor una gramática hecha a partir del archivo (un XSD, un DTD o RELAX NG, vinculado con una ubicación de esquema, un DOCTYPE o `xml-model`), te deja elegir una y la escribe junto al archivo y vincula el archivo a ella. Solo archivos locales con un elemento raíz. Un XSD se puede generar en cualquier carpeta, de confianza o no: Editora incluye el esquema del W3C que lemminx necesita para ello. A un archivo que ya tiene un DOCTYPE no se le ofrece un segundo. |

Los dos comandos de vinculación dejan tal cual un archivo que ya está vinculado: la línea
de estado dice a qué está vinculado y con qué (un DOCTYPE externo, un
`xml-model` o una ubicación de esquema en la raíz), así que quita antes ese vínculo.
Un DOCTYPE que solo contiene un subconjunto interno no es un vínculo; entonces un DTD se
vincula con `xml-model` en lugar de con un segundo DOCTYPE. Para un documento cuyo elemento
raíz está en un espacio de nombres, se omiten las dos opciones XSD: el esquema que genera lemminx
no tiene espacio de nombres y haría fallar el documento al instante.

Un esquema, DTD o archivo RELAX NG cambiado fuera de Editora (editado en otro sitio,
regenerado por una compilación o cambiado por un pull o un checkout) vuelve a validar los archivos
XML abiertos que lo usan, también cuando su carpeta está contraída en el árbol Proyecto,
cuando el propio esquema está abierto en una pestaña en segundo plano y después de recargarlo.

![config.xml con una etiqueta de cierre mal escrita en la línea 11 y la ventana Problemas con el error del servidor XML: The element type author must be terminated by the matching end-tag </author> (ETagRequired); la barra de estado muestra LSP: lemminx](/screenshots/docs/xml-problems.png "Un error de buena formación de lemminx, en el editor y en Problemas.")

### Ajustes de XML

La tarjeta **XML** de **Ajustes → LSP** contiene los ajustes del servidor, bajo
tres encabezados: **Validación**, **Formato (servidor XML)** y **Estructura**.
Una búsqueda en los ajustes que coincide con una fila muestra también su encabezado. Editora los envía
cuando arranca el servidor (el servidor de `pom.xml` de Maven también los recibe), y un
cambio llega al servidor en ejecución sin reiniciarlo.

| Ajuste | Opciones | Predeterminado |
| --- | --- | --- |
| **Descargar esquemas** | Nunca · Solo en carpetas de confianza · Siempre | Solo en carpetas de confianza |
| **Archivos sin gramática** | Nada · Pista · Advertencia | Nada |
| **Catálogos XML** | Archivos de catálogo OASIS, separados por punto y coma | ninguno |
| **Asociaciones de esquemas** | Entradas `pattern=schema`, separadas por punto y coma | ninguna |
| **Ajustar el texto largo al formatear** | activado · desactivado | desactivado |
| **Mantener el texto tal cual en** | nombres de elementos, separados por punto y coma | `xsl:text`, `xsl:comment`, `xsl:processing-instruction`, `literallayout`, `programlisting`, `screen`, `synopsis`, `pre`, `xd:pre` |
| **Atributos al formatear** | Dejar como están · Uno por línea · Uno por línea, alineados con el primero | Dejar como están |
| **Elementos vacíos al formatear** | Dejar como están · Contraer a `<a/>` · Expandir a `<a></a>` | Dejar como están |
| **Espacio antes de />** | activado (`<a />`) · desactivado (`<a/>`) | activado |
| **Límite de elementos de Estructura** | un número | 5.000 |

- **Descargar esquemas** decide si lemminx puede descargar de internet los XSD, DTD y
  gramáticas RELAX NG que nombra un archivo (`xsi:schemaLocation`, DOCTYPE, `xml-model`),
  también por http sin cifrar. Con *Solo en carpetas de confianza*, un
  archivo en una [carpeta de confianza](/docs/trusted-folders) recibe sus
  esquemas, y confiar en una carpeta activa las descargas para ella. Los archivos fuera del
  proyecto abierto nunca están en una carpeta de confianza. Cuando un esquema no se descargó
  porque la carpeta del archivo no es de confianza, el archivo lo dice con un botón
  **Confiar en la carpeta**, y la línea de estado nombra **Espacio de trabajo: Confiar en esta
  carpeta** y este ajuste. Confiar activa la descarga sin reiniciar.
  La línea de estado nombra solo lo que ayudaría: el ajuste cuando está en *Nunca*,
  y abrir la carpeta como proyecto para un archivo que está fuera de él.
  Las entidades externas nunca se resuelven.
- **Archivos sin gramática**: una pista aparece en la ventana Problemas igual
  que una advertencia.
- **Catálogos XML** asignan direcciones de esquemas y DTD a copias locales, para que funcionen
  sin descargas. Una ruta relativa se busca en la carpeta raíz de cada
  proyecto.
- **Asociaciones de esquemas** vincula archivos a una gramática por su nombre, por ejemplo
  `*.myconf.xml=schemas/myconf.xsd`. Un patrón sin carpeta coincide con el
  nombre del archivo en cualquier carpeta, y una ruta de esquema relativa está bajo la carpeta
  raíz del proyecto. Así que una ruta relativa solo se aplica a los archivos del proyecto abierto;
  los archivos fuera de él reciben las asociaciones cuyo esquema es una ruta absoluta o una
  URL. Lo mismo vale para una ruta de catálogo relativa.
- **Ajustar el texto largo** ajusta el texto y las etiquetas largas en la columna de relleno del editor
  (la columna en la que ajusta Rellenar párrafo). Desactivado, no se ajusta nada, pero los espacios
  repetidos y los saltos de línea del texto de un elemento se siguen uniendo. La sangría
  siempre sigue la del propio archivo.
- **Mantener el texto tal cual en** nombra los elementos cuyo texto el servidor nunca
  reorganiza: por defecto `xsl:text` de XSLT y sus hermanos, y los elementos literales de DocBook y HTML
  como `pre` y `programlisting`. Un elemento con
  `xml:space="preserve"` siempre se deja como está escrito. Una lista vacía reorganiza
  el texto de todos los elementos.
- Los ajustes **Atributos**, **Elementos vacíos** y **Espacio antes de />**,
  igual que Ajustar, solo se aplican a través del servidor.
- **Límite de elementos de Estructura** limita cuántos elementos listan Estructura y el plegado
  para un archivo, con o sin el servidor. Cuando un archivo lo alcanza, la línea
  de estado nombra este ajuste. Vuelve a abrir el archivo para que se aplique un límite nuevo.

Los esquemas que descarga lemminx se guardan en `cache/lemminx` dentro de la carpeta de
configuración de Editora, no en `~/.lemminx`, y la exportación de ajustes los deja fuera.
La fila **Caché de esquemas XML** de [Doctor](/docs/doctor) muestra su
tamaño y su carpeta, con **Vaciar**.

### Sin el servidor XML

- **Formatear documento** sigue funcionando en XML: un formateador integrado pone un elemento
  por línea, con la sangría propia del archivo. El texto, el CDATA y el contenido
  `xml:space="preserve"` se conservan exactamente como están escritos, se conservan hasta dos líneas
  en blanco seguidas, un comentario en la línea de lo que le precede se queda
  ahí, y el cursor se queda en el carácter en el que estaba. Un archivo cuyas etiquetas no
  se anidan se deja tal cual, con un mensaje de "no está bien formado". Formatea en
  segundo plano, así que un archivo grande no congela la ventana. Si cambias de pestaña
  mientras tanto, el resultado va igualmente a ese archivo y la línea de estado lo
  nombra; si editas el archivo mientras tanto, no se cambia nada y la línea de estado
  dice que lo vuelvas a ejecutar. Formatear documento en el mismo archivo mientras se formatea lo
  dice; otra pestaña puede formatearse a la vez. En modo de archivo grande pregunta antes
  (*¿Formatear big.xml?*) un formateo que más que duplicaría el número
  de líneas. Este formateador ignora los ajustes de formato de arriba,
  que solo se aplican a través de lemminx.
- **Estructura** lista todos los elementos, hojas incluidas, nombrados por su nombre
  cualificado y su atributo `name`, `id`, `match` o `ref`, por ejemplo
  `xs:element name="note"` o `xsl:template match="/"`. Con el servidor, el
  esquema muestra solo el documento, sin las filas *Grammars* de lemminx.
- **Un DTD** (`.dtd`, `.ent`, `.mod`) lista sus declaraciones en Estructura: cada
  elemento con sus atributos, luego sus entidades (`&name;` y `%name;`) y
  notaciones. Se omiten los comentarios y las secciones `IGNORE`. Con el servidor,
  se usa el esquema propio de lemminx. Un DTD no tiene vista previa en árbol XML.
- **Cierre automático de etiquetas HTML/XML**: escribir por costumbre la etiqueta de cierre tras la que
  Editora insertó (`x</from>`) pasa por encima de ella en lugar de escribir una segunda,
  pero solo cuando es la etiqueta de cierre del elemento que estás cerrando. Escribir
  `</b>` dentro de `<p>Hello <b>world|</p>` escribe `</b>` antes del `</p>`, y una
  errata como `</itme>` se convierte en una etiqueta propia en lugar de renombrar la etiqueta de cierre
  que le sigue. Mientras pasa por encima de la etiqueta de cierre, cada tecla actúa sobre lo que
  escribiste, no sobre la etiqueta de cierre: Backspace, Ctrl/Shift/Alt+Backspace, Delete,
  Enter, Tab, un pegado y los cortes de Emacs. Un espacio antes de `>` no importa, y
  mover el cursor termina el paso por encima. Lo mismo vale en HTML, donde los nombres de etiqueta
  coinciden sin importar mayúsculas. Con el renombrado automático activado, los cortes de palabra de Emacs (M-DEL, M-d) en
  un nombre de etiqueta mantienen el cursor en esa etiqueta, así que volver a escribir el nombre de una etiqueta de cierre
  renombra su propio elemento.

### Instalar lemminx

**Instalar…** en la tarjeta XML, el aviso en un archivo XML o **Instalar: Servidor
de lenguaje…** instala **lemminx 0.31.2**, la compilación nativa de la versión
vscode-xml 0.29.3 de Red Hat en GitHub (unos 17 MB). Tanto la descarga como el
programa que contiene se comprueban con el SHA-256 que publica la versión. Al servidor
instalado se le hace una petición antes de conservarlo. Ajustes y
[Doctor](/docs/doctor) muestran qué lemminx se ejecuta, y Doctor
ofrece **Actualizar…** cuando una versión posterior de Editora pasa a una más nueva.

La instalación deja vacío el comando de XML en Ajustes, y un comando vacío ejecuta
la copia propia de Editora antes que cualquier cosa de tu `PATH`. Por eso **Restablecer el valor
predeterminado**, o los ajustes importados de otro equipo, lo mantienen conectado.

El aviso no se ofrece mientras el servidor XML está desactivado. Cuando el comando de XML
que configuraste apunta a un programa que falta, abre Ajustes en lugar de
instalar encima.

La compilación nativa de lemminx necesita **glibc 2.34** o posterior en Linux. En un
sistema más antiguo, Instalar lo dice y no instala nada; si el
[servidor de `pom.xml` de Maven](#pomxml-and-the-maven-server) está
instalado, los archivos XML ejecutan su lemminx de Java en su lugar, que se muestra como *lemminx de Java
0.30.1 (alternativa)* en Ajustes y Doctor. Esa alternativa es XML a secas: nunca
carga la extensión de Maven, así que un pom en una carpeta que no es de confianza se queda solo con el esquema,
y también valida y completa RELAX NG. Editora quita los archivos de firma
de los jar del servidor al instalarlos (y corrige una instalación
anterior la próxima vez que arranca), algo que necesita la compatibilidad con RELAX NG. Un comando de XML
propio que cargaría lemminx-maven no se arranca: la barra de estado
dice por qué, Ajustes → LSP lo muestra como un problema y Doctor como un error.
Actualizar el servidor de Maven también detiene XML mientras XML se ejecuta con su lemminx de Java. Un servidor que termina en cuanto
arranca muestra su propio mensaje de error en la línea de estado, Ajustes y
Doctor, en lugar de *encontrado* y *OK*.

### pom.xml y el servidor de Maven

Un `pom.xml` recibe el **servidor que entiende Maven**: lemminx de JVM más la
extensión lemminx-maven, que se muestra como **lemminx-maven** en Ajustes, Doctor y la
barra de estado. Añade autocompletado de dependencias, plugins y GAV, autocompletado de
`<scope>`, `<packaging>`, fases, goals y parámetros de `<configuration>` de plugins,
información emergente con la versión gestionada de una dependencia y dónde se gestiona,
Ir a la definición en padres, propiedades, módulos y plugins, las comprobaciones propias de Maven
(un artefacto que no se puede resolver, una versión gestionada que falta o está duplicada, un módulo que falta)
y refactorizaciones como *Extract as new property*.
Todos los demás archivos XML conservan el lemminx nativo rápido, y los
[ajustes de XML](#xml-settings) se aplican a ambos.

Se ejecuta con el **JDK predeterminado** elegido en Ajustes → Herramientas de compilación (si no, el `java` de tu `PATH`), tanto para Instalar… como para el
propio servidor. Su raíz es el pom más externo de una cadena contigua, así que un
reactor multimódulo lo atiende una sola JVM: en el proyecto abierto, abierto sin
proyecto y para un proyecto Maven junto al abierto. La barra de estado dice
*cargado y listo* solo cuando el servidor informa de que terminó su propia inicialización de Maven,
porque responde al saludo inicial mucho antes de poder responder a una petición. Sus
diagnósticos llevan el nombre del servidor, el aviso "resource is downloading" del esquema
se muestra como información en lugar de como error, y los elementos de propiedad `${…}`
se omiten del autocompletado de un artefacto salvo que hayas escrito `$`.

**Confianza en la carpeta.** Para construir el modelo de Maven de un pom, lemminx-maven descarga los
padres, BOM, plugins y extensiones que nombra el pom, de los repositorios que nombra el
pom, y carga código de plugins en su JVM. Por eso solo atiende un pom en una
[carpeta de confianza](/docs/trusted-folders): la carpeta en la que se ejecutaría
(la cima del reactor) debe ser de confianza. Cualquier otro `pom.xml` se edita con el
servidor XML a secas, que lo valida y lo completa con el esquema POM
incluido, y su pestaña dice *La edición con Maven está desactivada hasta que confíes en esta
carpeta.* con **Confiar en la carpeta** y **Ahora no**. **Confiar en la carpeta**, o
**Espacio de trabajo: Confiar en esta carpeta** desde la paleta, pregunta primero (Cancelar es la
opción predeterminada) y luego confía en el proyecto abierto cuando el archivo está en él, o si no en el
reactor propio del pom. Para cualquier otro archivo fuera del proyecto no confía en nada:
abre antes la carpeta de ese archivo como proyecto. En todas las ventanas, los poms abiertos de la carpeta,
pestañas en segundo plano incluidas, pasan entonces al servidor de Maven al instante. Revocar
esa confianza (Ajustes → Avanzado → Carpetas de confianza) detiene el servidor de Maven en
la carpeta y devuelve sus poms al servidor XML, con sus diagnósticos.
Mientras el servidor de Maven no está instalado, un pom en una carpeta que no es de confianza
ofrece en cambio instalarlo, diciendo que solo se ejecuta en carpetas en las que confías.

**Esquemas POM incluidos.** Editora incluye los esquemas POM 4.0.0 y 4.1.0 de Maven
y entrega a los dos servidores XML de este equipo un catálogo para ellos, por delante de tus
propios catálogos. Por eso un pom que nombra `maven-4.0.0.xsd` (por http o https, o el antiguo
`maven-v4_0_0.xsd`) se valida y se completa con las descargas de esquemas
desactivadas, en una carpeta que no es de confianza o fuera de cualquier proyecto. Las copias están en `cache/schemas` dentro de
la carpeta de configuración de Editora; **Vaciar** en la caché de esquemas XML de Doctor las conserva.

**Autocompletado** lista los artefactos de tu repositorio local (`~/.m2`). **Buscar
en Maven Central al completar coordenadas de pom.xml**, en la tarjeta del servidor en
Ajustes → LSP y desactivado por defecto, consulta también search.maven.org mientras escribes, así que
lo que escribes se le envía; no se descarga nada de antemano. Cambiar el
ajuste reinicia el servidor. Editora le dice al servidor qué repositorio local
usar, expandiendo `${env.…}` y las propiedades del sistema en `<localRepository>` como
hace Maven. lemminx-maven guarda lo que resuelve en `.lemminx-maven` junto a
ese repositorio: `~/.m2/.lemminx-maven` por defecto, o junto a la carpeta
que nombra `<localRepository>` en `~/.m2/settings.xml`. Los autocompletados de propiedades `${env.*}`
listan los nombres de las variables pero nunca muestran sus valores. [Doctor](/docs/doctor) lo lista como
**Almacén de artefactos de lemminx-maven** con **Vaciar**.

**Instalarlo.** Mientras el servidor de Maven no está instalado, un `pom.xml` en una
carpeta de confianza lo ofrece en un aviso que dice lo que añade, con **Instalar**
y **Ahora no**. Instalar descarga lemminx-maven 0.12.0 y las tres bibliotecas
que su paquete deja fuera (Guava, Commons Lang y jsoup), unos 16 MB en total, del
repositorio de Eclipse y de Maven Central, cada una fijada por versión y suma de comprobación,
en una sola carpeta. Luego arranca el servidor y le hace una petición de hover antes
de conservar la instalación. Un servidor que no puede responder se rechaza con el motivo,
y la instalación anterior se queda en su sitio. Cuando el comando que configuraste para el
servidor apunta a un programa que falta, el aviso ofrece **Ajustes…**
en su lugar. La instalación deja vacío el comando en Ajustes, y un comando vacío
ejecuta la copia propia de Editora, así que **Restablecer el valor predeterminado** lo conserva.

Una carpeta a la que le falta alguno de los jar, o cuyo jsoup no es una versión 1.14,
no cuenta como instalada: `pom.xml` vuelve al servidor XML, la tarjeta de Ajustes →
LSP dice *lemminx-maven: incompleto — Instalar… lo repara*, y
[Doctor](/docs/doctor) nombra los jar que faltan junto a un
botón **Instalar…**. Haz clic una vez para reparar la carpeta. Instalar pone jsoup
1.14.3, la línea que necesita el renderizador de documentación del servidor; con un jsoup más nuevo,
falla toda información emergente sobre un elemento documentado en el esquema.

**Mientras editas un pom:**

- **Estructura** nombra una `dependency`, un `plugin`, una `exclusion` o una `extension` por
  su `groupId:artifactId`, y un `profile`, una `execution`, un `repository` o un
  `pluginRepository` por su `id`, tanto en el servidor de Maven como en el servidor XML.
- **La información emergente** sobre un plugin o una dependencia enlaza al pom en el que se gestiona;
  seguir el enlace abre ese pom en la línea que lo gestiona. Cualquier enlace `file:`
  que termine en `#L28` o `#L28,22` abre el archivo en esa línea y columna, salvo que
  un encabezado de Markdown responda al mismo nombre.
- ***Extract as new property in parent*** funciona con el pom padre abierto o
  cerrado. Si el padre tiene cambios sin guardar, o cambió en el disco desde la
  petición, la edición se rechaza con un motivo; guárdalo y vuelve a intentarlo.
- Un **pom mal formado** (uno que no es XML bien formado en el disco) detendría
  el autocompletado de dependencias de lemminx-maven en todas partes, ofreciendo solo *Insert
  Comment* e *Insert CDATA*. Editora saca en cambio ese pom del espacio de trabajo del servidor
  de Maven, para que el autocompletado de groupId, artifactId y versión
  siga funcionando, y la barra de estado lo nombra: *Se dejó fuera broken/pom.xml (XML
  mal formado, línea 11)…*. Mira los archivos que lee el servidor de Maven:
  `pom*.xml`, `*pom.xml` y `*.pom` hasta diez carpetas de profundidad, `node_modules` y
  `build` incluidas, pero no las carpetas ocultas ni `target`. Editora actúa solo cuando
  el propio servidor de Maven informa del fallo, así que una respuesta vacía legítima
  no cambia nada.
- lemminx-maven también falla con algunos poms que son XML bien formado: una etiqueta repetida
  o mal escrita, o un DOCTYPE que declara entidades, bajo un padre que
  no puede resolver sin conexión. Entonces la barra de estado dice una vez que el completado de Maven
  está desactivado y nombra el pom y la línea probables, por ejemplo *…probablemente
  dup/pom.xml (`<dependencies>` aparece dos veces, línea 13)*; el registro de la aplicación tiene
  el mensaje propio del servidor.
- En cuanto se corrige ese pom (guardado en Editora, o corregido por un checkout o por otro
  editor, en cualquier carpeta), Editora reinicia el servidor de Maven solo para ese proyecto,
  y sus poms abiertos pasan al nuevo servidor al instante. El servidor de Maven
  de cada proyecto informa de *cargado y listo* por su cuenta.
- **XML: Revalidar archivo** vuelve a validar el pom.
