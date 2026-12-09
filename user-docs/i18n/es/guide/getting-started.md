---
title: Primeros pasos
description: "Instala Editora, abre tu primer archivo y aprende lo esencial para trabajar con el teclado."
source: a4694eb0183f
---

Instala Editora, abre una carpeta o un archivo y aprende el puñado de teclas que
lo hacen sentir rápido.

## Instalación

Cada versión tiene paquetes nativos que incluyen su propio entorno de ejecución de Java, así que
no hay nada más que instalar. Descárgalos de la
[página de versiones](https://github.com/adriandeleon/Editora/releases/latest) (o del
botón que detecta tu sistema operativo en la [página de inicio](/)), o deja que un gestor de paquetes descargue y
actualice Editora por ti.

| Tu sistema | La mejor opción | También funciona |
| --- | --- | --- |
| Mac con Apple Silicon | [Homebrew](#package-managers), o `Editora-<version>-macos-arm64.dmg` | |
| Mac con Intel | `Editora-<version>-macos-x64.dmg` | |
| Windows x64 | `Editora-<version>-windows-x64.msi` | El jar portable |
| Debian, Ubuntu, Mint (x64) | El [repositorio apt](#package-managers) | El `.deb`, el `.AppImage`, el `.tar.gz` |
| Fedora, RHEL, openSUSE (x64) | `Editora-<version>-linux-x64.rpm` | El `.AppImage`, el `.tar.gz` |
| Cualquier otro Linux (x64) | El `.AppImage` o el `.tar.gz` | El jar portable |
| Linux arm64 | `Editora-<version>-linux-arm64.tar.gz` | El jar portable |

Si ya tienes JDK 25, también hay un jar portable para Linux x64, Linux
arm64 y Windows x64 (`Editora-<version>-linux-x64.jar`, etc.), que se ejecuta con
`java -jar`; consulta la [referencia de la línea de comandos](/docs/cli). Cada jar se compila para
su plataforma, así que toma el que corresponda a tu sistema.

### macOS

Descarga el `.dmg` para tu Mac (`macos-arm64` para Apple Silicon, `macos-x64`
para Intel), ábrelo y arrastra Editora a Aplicaciones.

### Windows

Ejecuta el `.msi` (x64). Instala Editora para todos los usuarios del equipo, así que
Windows pide permisos de administrador. El instalador te deja elegir la carpeta
y añade un grupo en el menú Inicio y un acceso directo en el escritorio.

### Linux

Elige el formato que convenga a tu sistema. `.deb`, `.rpm` y `.AppImage` son solo
para x64; el `.tar.gz` viene para x64 y arm64. En Debian y Ubuntu, el
[repositorio apt](#package-managers) instala el mismo `.deb` y lo mantiene
actualizado.

```bash
# Debian / Ubuntu: adds an `editora` command and a menu entry
sudo apt install ./Editora-<version>-linux-x64.deb

# Fedora / RHEL / openSUSE: adds a menu entry; the launcher is /opt/editora/bin/editora
sudo dnf install ./Editora-<version>-linux-x64.rpm

# AppImage: no install step
chmod +x Editora-<version>-linux-x64.AppImage
./Editora-<version>-linux-x64.AppImage

# Tarball (x64 or arm64): adds an `editora` command and a menu entry
tar xzf Editora-<version>-linux-x64.tar.gz && cd editora-x86_64
./install.sh          # per-user  -> ~/.local/editora  (+ ~/.local/bin/editora)
sudo ./install.sh     # system    -> /opt/editora       (+ /usr/local/bin/editora)
./install.sh --uninstall   # remove it again
```

El tarball también se ejecuta en su sitio sin instalarlo: `./Editora/bin/Editora`
desde la carpeta extraída. Para arm64, usa `linux-arm64` en el nombre del archivo y
`cd editora-aarch64`.

El `.deb` además añade una segunda entrada de menú, *Editora Expert Mode*, que abre un
archivo en una sola ventana con la interfaz mínima (consulta
[modos de enfoque](/docs/workspace-layout#focus-modes)), y lo convierte en la aplicación
predeterminada de todo el sistema para archivos de texto y de código fuente. Tu propia elección como usuario sigue mandando, y
los valores predeterminados anteriores se restauran al desinstalar el paquete. Consulta la
[referencia de la línea de comandos](/docs/cli) para saber dónde está el lanzador en cada
paquete.

### Gestores de paquetes

Un gestor de paquetes descarga Editora, comprueba la descarga por ti e instala
las versiones nuevas junto con tus demás actualizaciones. La propia comprobación de actualizaciones de Editora te avisa de que
existe una versión más reciente, y **Actualizar Editora** muestra el comando del gestor de
paquetes; es el gestor de paquetes el que actualiza.

**Homebrew (Mac con Apple Silicon).** Editora es un cask en su propio tap. Los Mac
con Intel usan el `.dmg` `macos-x64` de arriba.

```bash
brew install --cask adriandeleon/tap/editora   # install
brew upgrade --cask editora                    # update to the latest release
brew uninstall --cask editora                  # remove it
```

El cask instala en Aplicaciones la misma aplicación firmada y notarizada que el
`.dmg`.

**apt (Debian, Ubuntu y sus derivadas, x64).** Editora está en
[Vitrina](https://vitrina-project.dev), el repositorio apt de Editora y sus
aplicaciones hermanas, firmado con la misma clave de publicación que las descargas (consulta
[Comprobar una descarga](#checking-a-download)). Añade el repositorio una vez:

```bash
sudo install -d -m 0755 /etc/apt/keyrings
curl -fsSL https://vitrina-project.dev/vitrina.asc | sudo tee /etc/apt/keyrings/vitrina.asc > /dev/null
sudo tee /etc/apt/sources.list.d/vitrina.sources > /dev/null <<'EOF'
Types: deb
URIs: https://vitrina-project.dev/apt
Suites: stable
Components: main
Architectures: amd64 arm64
Signed-By: /etc/apt/keyrings/vitrina.asc
EOF
sudo apt update
```

Después:

```bash
sudo apt install editora      # install
sudo apt update && sudo apt install --only-upgrade editora   # update it
sudo apt remove editora       # remove it
```

Instala el mismo `.deb` que la descarga, así que todo lo dicho arriba sobre el `.deb`
se aplica. Vitrina solo ofrece la última versión, y recoge una nueva
en el plazo de un día desde su publicación. Un `.deb` que instalaste a mano antes lo
actualiza en su sitio `apt upgrade` una vez añadido el repositorio.

Hay un paquete de winget para Windows en camino, pero aún no está disponible; hasta entonces,
usa el `.msi`.

### Comprobar que funciona

Pide al lanzador instalado su versión. Imprime la versión y termina
sin abrir ninguna ventana:

| Paquete | Comando |
| --- | --- |
| `.deb`, apt, `.tar.gz` | `editora --version` |
| `.rpm` | `/opt/editora/bin/editora --version` |
| `.AppImage` | `./Editora-<version>-linux-x64.AppImage --version` |
| macOS (`.dmg` o Homebrew) | `/Applications/Editora.app/Contents/MacOS/Editora --version` |
| Windows `.msi` | `editora-cli --version` (en una terminal nueva, para que se aplique el `PATH` actualizado) |
| Jar portable | `java -jar Editora-<version>-<platform>.jar --version` |

Después inicia Editora desde tu menú, Launchpad o el menú Inicio.
**`View: Doctor`** (**Ver: Doctor**, en el menú Herramientas) lista las herramientas que encontró en tu sistema;
consulta [Doctor](/docs/doctor).

### Primer inicio

La aplicación de macOS está firmada con un certificado Developer ID y notarizada por Apple.
La primera vez que la abres, macOS pregunta una vez si quieres abrir una aplicación descargada
de Internet; haz clic en **Abrir**.

El instalador de Windows **no está firmado**, así que SmartScreen detiene el `.msi` hasta que
lo permitas, y la solicitud de administrador que sigue muestra como editor
*Desconocido*. Los pasos están en
[Solución de problemas](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

### Comprobar una descarga

Cada versión indica el SHA-256 de cada archivo en `checksums_sha256.txt`.
Descárgalo en la misma carpeta que el archivo y después:

```bash
# Linux
sha256sum --ignore-missing -c checksums_sha256.txt

# macOS
grep macos-arm64.dmg checksums_sha256.txt | shasum -a 256 -c   # macos-x64.dmg on Intel
```

```powershell
# Windows (PowerShell): prints True when the file matches
$f = "Editora-<version>-windows-x64.msi"
(Get-FileHash $f).Hash -eq ((Select-String $f checksums_sha256.txt).Line -split '\s+')[0]
```

Las descargas de Linux (`.deb`, `.rpm`, `.AppImage` y `.tar.gz`) vienen cada una con
una firma OpenPGP al lado (`.asc`), hecha con la clave de publicación adjunta
a la versión como `editora-signing-key.asc` (huella digital
`8486 A7AF 4FC8 FEE9 3D83 CDB4 EA5F A138 C2C0 9C4A`):

```bash
gpg --import editora-signing-key.asc
gpg --verify Editora-<version>-linux-x64.deb.asc Editora-<version>-linux-x64.deb
```

El `.rpm` y el `.deb` también van firmados por dentro, para `rpm -K`, dnf y
`debsig-verify`.

Cada archivo de la versión tiene además una atestación de procedencia de compilación: un registro firmado
de que el archivo lo compiló el flujo de trabajo de publicación del repositorio de Editora a partir del
commit etiquetado. Para el `.msi` de Windows es la única firma. Con la
[CLI de GitHub](https://cli.github.com/), en cualquier sistema:

```bash
gh attestation verify Editora-<version>-windows-x64.msi \
  --repo adriandeleon/Editora --source-ref refs/tags/v<version>
```

Usa el nombre del archivo que descargaste; el comando es el mismo para el
`.dmg`, los paquetes de Linux y los jars.

### Actualizar y desinstalar

Editora busca una versión más reciente como mucho una vez al día, y entonces la barra de estado
muestra **Actualización: X.Y.Z**. Haz clic ahí, o en **Actualización disponible** en Acerca de, o ejecuta
**Ayuda → Actualizar Editora** (`help.updateEditora`), para ver las notas de la versión y cómo
actualizar esta copia de Editora. **Ayuda → Buscar actualizaciones** pregunta al momento, y abre
el mismo panel cuando encuentra una versión más reciente. Editora sabe cómo se instaló (Homebrew, el
`.dmg`, el `.msi`, el repositorio apt, un `.deb`, un `.rpm`, el AppImage, un
tarball o un jar) y muestra la fila correspondiente de la tabla de abajo:

- **Para un gestor de paquetes,** el comando, con **Copiar comando**.
- **Para una descarga,** un botón **Descargar** para el archivo hecho para tu sistema
  y tu procesador.

Editora no instala nada ni ejecuta el comando por ti, y nunca
sustituye archivos que pertenecen a un gestor de paquetes.

| Paquete | Actualizar | Desinstalar |
| --- | --- | --- |
| `.dmg` de macOS | Arrastra el nuevo Editora a Aplicaciones y sustituye el antiguo | Mueve Editora de Aplicaciones a la Papelera |
| Cask de Homebrew | `brew upgrade --cask editora` | `brew uninstall --cask editora` (`~/.editora/` se conserva) |
| `.msi` de Windows | Ejecuta el nuevo `.msi`; sustituye la versión instalada | En Configuración de Windows, **Aplicaciones → Aplicaciones instaladas**, y luego **Desinstalar** en Editora |
| `.deb` | `sudo apt install ./Editora-<version>-linux-x64.deb` | `sudo apt remove editora` |
| Repositorio apt | `sudo apt update && sudo apt install --only-upgrade editora` | `sudo apt remove editora` |
| `.rpm` | `sudo dnf install ./Editora-<version>-linux-x64.rpm` | `sudo dnf remove editora` |
| `.AppImage` | Sustituye el archivo por el nuevo | Borra el archivo |
| `.tar.gz` | Extrae el nuevo tarball y ejecuta su `./install.sh` (con `sudo` para una instalación de sistema) | `./install.sh --uninstall` (con `sudo` para una instalación de sistema) |
| Jar portable | Sustituye el jar | Borra el jar |

Desinstalar Editora deja tus ajustes en la
[carpeta de configuración](/docs/configuration) (`~/.editora/`); borra también esa carpeta para
eliminarlos.

### O ejecútalo desde el código fuente

Requiere JDK 25 o posterior. El wrapper de Maven viene incluido (usa `mvnw.cmd` en Windows).

```bash
git clone https://github.com/adriandeleon/Editora.git
cd Editora
./mvnw javafx:run           # run the app
./mvnw -Pfatjar package     # build a self-contained jar
java -jar target/Editora-*.jar
```

## Abrir una carpeta o un archivo

Una instalación nueva se abre en la página de **Bienvenido**. Arriba pregunta **¿Qué teclas
conocen tus dedos?**: haz clic en Emacs, CUA, Sublime Text, VS Code o IntelliJ
IDEA y todos los atajos de Editora lo siguen, o en **Mantener Emacs**. Lo pregunta una vez;
[Elige tu mapa de teclado](#choose-your-keymap), más abajo, lo cambia después. Debajo,
**¿Buscar versiones nuevas?** pregunta si Editora puede consultar a GitHub una vez al día si hay una
versión más reciente (**Buscar cada día** o **No buscar**); no se envía nada hasta que
respondas, y **Ajustes → Avanzado** lo cambia después. Los botones que hay debajo
son la forma más rápida de empezar:

- **Abrir carpeta…** abre una carpeta como proyecto, con su árbol de archivos en la
  ventana de herramientas Proyecto. Un clic abre el diálogo de carpetas de tu sistema; su atajo
  abre el selector de carpetas propio de Editora, donde escribes la ruta. Es la forma habitual de trabajar en un código fuente; cada proyecto
  tiene su propia ventana y recuerda sus archivos abiertos.
- **Abrir archivo…** abre un único archivo.
- **Nuevo archivo** crea un búfer vacío, y **Clonar repositorio Git…** descarga un
  repositorio y lo abre.

Cada uno de ellos es también un comando de la paleta. Vuelve a abrir la página cuando quieras
con **Ayuda → Página de bienvenida** o *Ver: Página de bienvenida* en la paleta.

![La pestaña Bienvenido con el logotipo de Editora, una lista Inicio (Nuevo archivo, Abrir archivo, Abrir carpeta como proyecto, Clonar repositorio Git, Paleta de comandos) con sus atajos, y las listas Proyectos recientes y Archivos recientes](/screenshots/docs/welcome.png "La página de bienvenida: abre una carpeta o un archivo, y cambia el mapa de teclado o el tema desde la misma página.")

La página también muestra el mapa de teclado y el tema en uso; haz clic en cualquiera de ellos para cambiarlo.
Editora empieza con el mapa de teclado Emacs, así que los atajos se leen como `C-x C-f`
(Ctrl+X y luego Ctrl+F) y `M-x` (Alt+X). Si lo prefieres, elige ahí el mapa de teclado de VS Code, IntelliJ, Sublime
o CUA, y todos los atajos mostrados pasan a la notación de tu
plataforma. Consulta [Mapas de teclado y atajos](/docs/keymaps).

Iniciar Editora de nuevo mientras está en marcha no abre un segundo editor: el
inicio va al que ya está en marcha. Y si alguna vez el editor se detiene sin
cerrarse con normalidad, el siguiente inicio te ofrece recuperar tus ediciones sin guardar; consulta
[recuperación tras un cierre inesperado](/docs/undo-history#crash-recovery).

## Elige tu mapa de teclado

Editora incluye cinco mapas de teclado: **Emacs** (el predeterminado), **CUA**, **Sublime Text**,
**VS Code** e **IntelliJ IDEA**. La página de bienvenida pregunta cuál en el primer
inicio. Para cambiarlo después: abre Ajustes (el engranaje de la barra de herramientas,
o "Ajustes" en la paleta), ve a **Atajos de teclado** y elige uno. El cambio se aplica
al momento, y todos los atajos que se muestran en menús, descripciones emergentes y la paleta lo siguen.
Consulta [Mapas de teclado y atajos](/docs/keymaps).

### Cómo leer la notación de teclas

Esta documentación escribe los acordes del mapa de teclado Emacs a la manera de Emacs:

- `C-` es **Ctrl**, `M-` es **Alt** (**Option** en macOS) y `S-` es
  **Shift**. Así, `M-x` es Alt+X y `C-S-f` es Ctrl+Shift+F.
- Un espacio separa los pasos de una secuencia: `C-x C-f` es Ctrl+X y luego Ctrl+F.
- `C-g` cancela una secuencia a medio escribir.

## Primeras acciones

Editora está pensado para el teclado. Con esto empiezas a moverte:

| Haz esto | Mapa de teclado Emacs | Mapa de teclado VS Code |
| --- | --- | --- |
| Abrir la paleta de comandos (aquí está todo) | `M-x` | `Ctrl+Shift+P` o `F1` |
| Abrir un archivo (por ruta; en VS Code, por nombre dentro del proyecto) | `C-x C-f` | `Ctrl+P` |
| Guardar | `C-x C-s` | `Ctrl+S` |
| Ir a un símbolo del archivo | `M-g i` | `Ctrl+Shift+O` |
| Cambiar entre archivos abiertos | `C-x b` | (paleta) |
| Buscar en el archivo actual | `C-s` | `Ctrl+F` |
| Buscar en todas partes | `M-S-x` | `Ctrl+Shift+E` |
| Activar o desactivar un marcador | `C-c m` | (paleta) |
| Abrir Ajustes | (paleta) | `Ctrl+,` |

En macOS el mapa de teclado de VS Code usa `Cmd` donde la tabla muestra `Ctrl`. Los mapas de teclado CUA,
Sublime Text e IntelliJ IDEA difieren en algunos puntos; la
página [Atajos de teclado](/keybindings) tiene una pestaña para cada uno.

No los memorices. Abre la paleta, escribe unas letras de lo que quieres
y ejecútalo. Cada entrada muestra su tecla, así que aprendes los atajos sobre la marcha. La
lista completa está en las páginas [Comandos](/commands) y [Atajos de teclado](/keybindings).

![La paleta de comandos sobre un archivo Java con fold escrito: Ver: Plegar, Plegar todo, Alternar plegado y Plegar nivel 1 a 5, cada uno con su acorde, la descripción de la fila resaltada debajo y una línea de ayuda que nombra las teclas](/screenshots/docs/command-palette.png "Escribe unas letras en la paleta y aparecen los comandos que coinciden, con sus teclas.")

Si aún no sabes *qué* selector contiene el comando, el archivo o el símbolo que
buscas, ejecuta **Buscar en todas partes** y escribe su nombre. Consulta
[Navegación y búsqueda](/docs/navigation#search-everywhere).

Si prefieres explorar a recordar, también hay una **barra de menús** (Archivo / Editar /
Buscar / Ver / Navegar / Código / Ejecutar / Git / Herramientas / Ventana / Ayuda) construida sobre
los mismos comandos, en la que cada elemento muestra su atajo actual. Su menú **Ayuda**
enlaza con la documentación de la versión que estás usando, y tiene
**Atajos de teclado** (las teclas de cada comando, que puedes buscar y cambiar) y
**Página de bienvenida**. F10 abre la barra de menús en los mapas de teclado Emacs e IntelliJ IDEA,
y Ctrl+Shift+F10 en los demás; consulta
[Menús y botones desde el teclado](/docs/keymaps#menus-and-buttons-from-the-keyboard).

Un comando que no se puede ejecutar en este momento sigue en la lista, atenuado, en lugar de
desaparecer, tanto si su función está desactivada como si no hay nada sobre lo que
actuar. Pasa el puntero sobre una fila atenuada y te dice cuál de las dos es, y nombra el comando que
lo resolvería. Lo mismo ocurre en la barra de menús, los menús contextuales y las
listas desplegables: al pasar el puntero sobre una fila en gris se muestra el motivo, un lector de pantalla lo oye
junto con la fila, y elegir la fila lo indica en la barra de estado. (En macOS la barra de menús
es la del sistema, y ahí una fila solo aparece desactivada.)

## Hazlo tuyo

- **Temas y fuentes**: abre Ajustes y ve a Apariencia. Editora Light y Dark
  son la pareja predeterminada. **Sistema** sigue el ajuste claro u oscuro de tu
  sistema, una pareja High Contrast alcanza un contraste de 7:1 o más, y en los selectores hay más temas y
  cinco fuentes incluidas. Consulta [Temas y fuentes](/docs/themes-fonts).
- **Mapa de teclado**: cambia de mapa de teclado al momento en **Ajustes → Atajos de teclado**, o reasigna
  comandos concretos. Consulta [Mapas de teclado y atajos](/docs/keymaps).
- **Proyectos**: activados de forma predeterminada. *Proyecto: Abrir carpeta…* (`C-x C-p` en el mapa de teclado
  Emacs) abre una carpeta como espacio de trabajo, cada una en su propia ventana, y **Nuevo
  proyecto desde plantilla** crea uno desde cero. Consulta
  [Proyectos, ventanas y archivos](/docs/workspace).

## Activar las funciones más grandes

**Desactivadas hasta que las actives** están las funciones que ejecutan código o acceden a la
red. Activa las que quieras en Ajustes:

- **[Complementos](/docs/plugins)**.
- **[Asistencia de IA](/docs/ai)** y el **[Servidor MCP](/docs/mcp)**.
- **[Sincronización de ajustes](/docs/settings-sync)**, para compartir fragmentos, abreviaturas,
  plantillas, tu diccionario y los atajos que cambiaste entre equipos
  (el mapa de teclado que usas no se sincroniza).

**Activadas, pero en reposo hasta que se instale su herramienta** está el grupo más grande:
**[Git](/docs/git)**, **[GitHub](/docs/github)**,
**[servidores de lenguaje](/docs/lsp)**, **[depuración](/docs/debugging)**,
**[Mermaid](/docs/markdown#mermaid-diagrams)**,
**[diagramas](/docs/diagrams)** y **[Typst](/docs/typst)** están activados de
forma predeterminada, y sus botones y paneles aparecen en cuanto Editora encuentra el comando que
necesitan (`git`, `gh`, un servidor de lenguaje, un adaptador de depuración, `mmdc`, etc.). Un archivo
cuyo servidor de lenguaje falta muestra un aviso que ofrece instalarlo. Ejecuta
*Ver: Doctor* para ver qué se encontró; consulta
[Doctor](/docs/doctor).

En una carpeta en la que no has [confiado](/docs/trusted-folders), un servidor de
lenguaje que tendría que ejecutar la compilación del proyecto para cargarlo espera: Java arranca
sin su compilación de Maven o Gradle, y los servidores de Kotlin, Scala, Rust, Ruby, C# y
Clojure arrancan en cuanto haces clic en **Confiar en la carpeta**.

Los proyectos, el **[Cliente HTTP](/docs/http-client)**,
la **[Vista previa en vivo de HTML](/docs/html-live-preview)** y
las **[Notas personales](/docs/bookmarks-notes)** están activados desde el principio y no necesitan
nada más.
