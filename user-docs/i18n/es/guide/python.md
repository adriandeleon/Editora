---
title: Python
description: "Pyright y el intérprete de Python, los subproyectos y el formato, la ejecución de scripts y la depuración de Python con debugpy."
source: 17408a7a12e0
---

Python obtiene la inteligencia de código de Pyright, ejecuta un script desde su guarda `__main__` y depura con debugpy. Lo que comparten todos los lenguajes está en las páginas [Servidores de lenguaje (LSP)](/docs/lsp), [Ejecutar programas](/docs/run-debug) y [Depuración](/docs/debugging); esta página trata lo que es propio de Python.

## Servidor de lenguaje

Los archivos Python usan **Pyright** (`pyright-langserver --stdio`). Si los servidores
de lenguaje están desactivados (Ajustes → LSP), el primer archivo Python que abre una ventana pregunta
**¿Activar la inteligencia de código para Python?** con **Activar** y **Ahora no**. La oferta llega
una vez por ventana y sigue el mismo interruptor que los avisos de instalación
(`view.toggleInstallPrompts`). No se muestra mientras **Habilitar Python (Pyright)**
está desactivado en Ajustes → LSP.

### El intérprete de Python

Pyright analiza tu código con un intérprete de Python, y solo puede resolver
los paquetes instalados en ese intérprete. Editora elige un intérprete por
archivo y lo usa por igual para Ejecutar, Depurar, las pruebas, Pyright y Formatear documento.
Gana la primera coincidencia:

1. el campo **Intérprete** de una [configuración de ejecución](/docs/run-debug), para esa
   configuración;
2. el intérprete elegido para este proyecto (consulta más abajo);
3. el entorno desde el que se arrancó Editora (`$VIRTUAL_ENV` y luego
   `$CONDA_PREFIX`), así que activar un entorno virtual antes de arrancar
   Editora funciona;
4. un entorno virtual en el proyecto: una carpeta `.venv`, `venv`, `env` o `.env`
   con un `pyvenv.cfg`, que se busca desde la carpeta del archivo hasta la
   raíz del proyecto. Pyright y el elemento de la barra de estado buscan desde la carpeta en la que
   tiene su raíz Pyright, así que un [subproyecto de Python](#python-sub-projects) encuentra el suyo.
   Solo en una [carpeta de confianza](/docs/trusted-folders): el
   `python` del entorno es lo que traiga la carpeta, y Pyright ejecuta el intérprete que se
   le indica. Hasta entonces responden los pasos siguientes, y la descripción emergente del elemento de estado dice
   que el entorno de la carpeta espera a la confianza;
5. **Ajustes → LSP → Python → Intérprete de Python (por defecto para Ejecutar, Depurar e
   inteligencia de código)**, que puede ser una ruta o un nombre suelto como python3.12
   que se busca en el `PATH`;
6. el Python del sistema en el `PATH` (`python3` y luego `python`; en Windows `py -3`
   y luego `python`, nunca el sustituto de Microsoft Store).

Un elemento de la barra de estado en los archivos Python muestra el resultado y el porqué, por ejemplo
`Python 3.13.5 (.venv)`, `Python 3.12.4 (PATH)` o `Python 3.13.5 (picked)`.
Es el intérprete con el que analiza Pyright. Pasa el ratón por encima para ver el comando completo.
Haz clic en él, pulsa Enter sobre él después de llegar con Tab, o ejecuta **Python: Seleccionar
intérprete** (`python.selectInterpreter`) para elegir otro: **Detectar
automáticamente** (el orden de arriba), el que está en uso, los entornos del proyecto,
todos los Python del `PATH`, o **Examinar…** para cualquier archivo. La fila de un entorno nombra
su carpeta, por ejemplo `Python 3.13.5 — .venv` o
`Python 3.13.5 — services/api/venv`, con una ruta larga acortada por el medio, y escribir
filtra las filas por ruta además de por nombre. Un intérprete que se encuentra dos veces en el
`PATH` se lista una sola vez. **Examinar…** comprueba que el archivo responde a `--version` como
lo hace Python y no cambia nada cuando no lo hace. La elección conserva el
comando completo, argumentos incluidos. Se guarda por proyecto; dentro de la carpeta del proyecto
se guarda como ruta relativa. En una ventana sin proyecto se aplica a
todos los archivos Python sueltos de esa ventana.

La tarjeta **Python** de Ajustes → LSP contiene el intérprete por defecto, una
fila **Python: Seleccionar intérprete** cuyo botón **Elegir…** abre el mismo
selector para el proyecto de esta ventana, y **Formatear al guardar (Ruff/Black)**. La tarjeta
se puede editar con los servidores de lenguaje y la depuración desactivados.

A Pyright se le indica el intérprete, así que los paquetes del `.venv` de un proyecto se resuelven
sin `pyrightconfig.json`. Una elección cambiada llega al momento al servidor en ejecución.
También un entorno virtual creado con el proyecto abierto, en cuanto se escribe su
`pyvenv.cfg`, y un paquete instalado en él con `pip install`:
sus importaciones se resuelven en segundos, sin reiniciar.
Un `pyrightconfig.json` o una sección `[tool.pyright]` con `venvPath` y `venv`
sigue ganando dentro de Pyright, y ajustes como `pythonVersion` o
`typeCheckingMode` también van ahí.
[Doctor](/docs/doctor) muestra el mismo intérprete en su fila
**Intérprete de Python**, cuyo botón **Ajustes…** abre la tarjeta Python.

### Subproyectos de Python

La raíz del servidor de Python es la carpeta más cercana con un `pyproject.toml`,
`setup.py`, `setup.cfg` o `pyrightconfig.json`; si no, el repositorio (`.git`);
y si no, el `requirements.txt` o `Pipfile` más cercano. Por eso un `docs/requirements.txt`
no separa la documentación del paquete que documenta.

En una ventana de proyecto, la raíz es la raíz del proyecto, salvo para un subproyecto
de Python: una carpeta dentro del proyecto con su propio `pyproject.toml`,
`setup.py`, `setup.cfg` o `pyrightconfig.json`, como un `backend/` junto a un
`frontend/`. Es una carpeta de espacio de trabajo propia, con su propio `.venv`, su propio
`src/` y sus propios ajustes `[tool.pyright]`, y el elemento de la barra de estado en sus
archivos nombra ese `.venv`. El proyecto y sus subproyectos comparten un proceso
de Pyright: cada subproyecto se le añade como carpeta de espacio de trabajo (consulta
[Raíces del espacio de trabajo y ciclo de vida](/docs/lsp#workspace-roots-and-lifetime)). Un miembro de un espacio de trabajo de uv (bajo un `pyproject.toml` con
`[tool.uv.workspace]`) comparte el servidor del espacio de trabajo y su único `.venv`.
Sin proyecto, un miembro de un espacio de trabajo de uv sigue encontrando el `.venv` del espacio de trabajo.
Los proyectos remotos mantienen un servidor en la raíz del proyecto.

### Lo que añade Pyright

- **Los nombres sin usar se atenúan** (una importación o una variable que nada lee) y
  **las llamadas a una función obsoleta se tachan**. Estas marcas se dibujan
  en el editor, pero no se listan en la ventana Problemas ni las cuenta el contador
  de problemas, donde enterrarían los errores reales.
- **Organizar importaciones** (`lsp.organizeImports`) ordena y agrupa las importaciones
  con el comando propio de Pyright. Deja en su sitio las que no se usan; son las
  atenuadas.
- **Buscar referencias** desde una llamada lista esa llamada junto con las demás, y en la
  única llamada de una función se queda ahí en lugar de saltar a la definición.
- **Ir a la definición** en la biblioteca estándar, en site-packages (incluido el propio
  `.venv` del proyecto) o en los stubs que incluye Pyright abre ese archivo en modo
  Visualización, en el servidor del proyecto y sin los errores de tipos propios de la biblioteca.
  La barra de estado dice **Solo lectura**, y **Activar edición** en la franja
  del modo Visualización lo hace editable.
- Un búfer **sin título** con el lenguaje Python también se analiza. En una ventana de proyecto
  ve los módulos del proyecto. En cuanto lo guardas, su archivo toma el relevo.
- Un archivo Python mantiene su servidor hasta las **50.000 líneas**, aunque el límite
  **Desactivar el servidor de lenguaje por encima de** (50.000 líneas por defecto) esté
  más bajo. Pyright puede tardar varios segundos en responder en un
  archivo tan grande; mientras tanto, el autocompletado dice **Esperando a Pyright…**.

Pyright no da sugerencias en línea, resaltado semántico ni lentes de código. Activar alguna
de ellas en un archivo Python lo indica en la barra de estado. basedpyright, configurado como
servidor de Python como se explica abajo, da sugerencias en línea y resaltado semántico.

Para usar otro servidor, configura el comando de Python en **Ajustes → LSP**, por ejemplo
`basedpyright-langserver --stdio`. Si no se encuentra ese comando, el aviso
lo nombra y ofrece **Ajustes…**, en lugar de instalar Pyright.

![shelf.py con el cursor en una llamada a checkout y la tarjeta de información emergente de Pyright: def checkout(shelf: tuple[Item, ...], limit: int) -> tuple[list[str], float] y su docstring; la barra de estado muestra LSP: pyright-langserver y Python 3.13.5 (PATH)](/screenshots/docs/python-hover.png "La información emergente de Pyright: la firma inferida y el docstring.")

### Correcciones rápidas de Python

Pyright responde con nada a una petición de acciones de código, así que Editora añade las
suyas a **Acciones de código** y a la bombilla en un problema de Python:

- **Importar Path de pathlib** (o **Importar os**) en un nombre que no está
  definido. Las sugerencias de importación propias de Pyright van primero; cuando no tiene ninguna, una
  lista integrada de nombres y módulos comunes de la biblioteca estándar aporta la
  importación. La línea nueva va tras las importaciones del archivo, o dentro de su
  `from pathlib import …` de una línea ya existente. No se ofrece un módulo de tu proyecto que
  nada del archivo alcanza todavía.
- **Quitar la importación sin usar sys** en una importación atenuada, de nombre en nombre.
- **Ignorar reportAssignmentType en esta línea**, listado bajo **Silenciar**, en
  un error, advertencia o información que nombra su regla de Pyright. Añade
  `# pyright: ignore[reportAssignmentType]` al final de la línea, o añade la
  regla al comentario ignore que ya tenga la línea. No se ofrece en una línea que
  termina dentro de una cadena o con una barra invertida.

### Formatear Python

Pyright no formatea. **LSP: Formatear documento** (`lsp.formatDocument`) en un
archivo Python ejecuta **Ruff** (`ruff format`) o, si no, **Black**, pasándoles
el texto del editor con el nombre del archivo para que lean el
`pyproject.toml` del proyecto. Cada uno se busca primero en el entorno del intérprete
(el `.venv` del proyecto) y luego en el `PATH`, en este orden: el Ruff del entorno,
el Black del entorno, Ruff en el `PATH`, Black en el `PATH`. El resultado es una sola
edición que se puede deshacer, y la barra de estado nombra la herramienta, por ejemplo
`Formatted with ruff`. También funciona con los servidores de lenguaje desactivados.

Si no hay ninguno instalado, la barra de estado lo dice; instala uno en el entorno
del proyecto (`pip install ruff`). Un servidor de Python que formatea por sí mismo, como
`ruff server`, conserva el trabajo. La fila **Formateador de Python** de Doctor muestra qué
herramienta usará Formatear documento. Ahí, un formateador que falta es opcional, y solo es una
advertencia mientras Formatear al guardar está activado.

El texto se deja como estaba, y la barra de estado dice por qué, cuando:

- el formateador no devuelve nada para un archivo que no está en blanco, lo que normalmente significa
  que el archivo coincide con su ajuste `force-exclude`;
- el resultado supera los 10 MB;
- el búfer está acotado (*Amplía el búfer para formatearlo*) o es de solo lectura;
- el archivo está en otra máquina (*Ruff y Black aún no pueden formatear un archivo de
  otra máquina*). Un servidor de Python que formatea por sí mismo sigue formateando
  archivos remotos.

Un formateador que escribe finales de línea CRLF no añade líneas en blanco, y el archivo se
guarda con sus propios finales de línea. Un formateo que termina después de cambiar de pestaña
llega igualmente a su propio archivo.

**Formatear al guardar (Ruff/Black)** en la tarjeta Python de Ajustes → LSP formatea un
archivo Python con Ruff o Black después de guardarlo, y luego lo vuelve a guardar. Está
desactivado por defecto, se ejecuta solo tras un guardado explícito (nunca tras el guardado automático) y
usa Ruff o Black aunque haya en ejecución un servidor de Python que formatea. Si no se
encuentra ningún formateador, un guardado lo dice en la barra de estado.

## Ejecución

<a id="running-scripts"></a>Ejecutar, las [configuraciones de ejecución](/docs/run-debug#run-configurations) de Python, el
[ejecutor de pruebas](/docs/test-runner) y el depurador usan todos el mismo
Python. El elemento de la barra de estado en un archivo Python muestra cuál y por qué, por
ejemplo `Python 3.13.5 (.venv)`; haz clic en él, o usa **Python: Seleccionar
intérprete** (`python.selectInterpreter`), para elegir otro para el proyecto
(consulta [El intérprete de Python](#the-python-interpreter)). Gana el primero
de estos:

1. el **Intérprete** de una configuración de ejecución;
2. el intérprete elegido para el proyecto;
3. un entorno que estaba activo cuando arrancó Editora (`$VIRTUAL_ENV` y luego
   `$CONDA_PREFIX`);
4. una carpeta `.venv`, `venv`, `env` o `.env` que contenga un `pyvenv.cfg`, que se busca
   desde la carpeta del script hasta la raíz del proyecto;
5. el **Intérprete de Python** de la tarjeta Python de **Ajustes → LSP**;
6. `python3` y luego `python`, en tu `PATH`. En Windows: el lanzador `py`
   (`py -3`) y luego `python`, nunca el acceso directo de Microsoft Store.

Se sigue un **shebang** que pide un Python concreto, igual que lo seguiría
`./script`. Uno que nombra `python` o `python3` a secas no pide ningún
Python concreto, así que ejecuta el script el del proyecto, con las opciones del shebang:

| Primera línea | Ejecuta |
| --- | --- |
| `#!/usr/bin/env python3` | el Python del proyecto |
| `#!/usr/bin/python3 -O` | el Python del proyecto con `-O` |
| `#!/usr/bin/env python3.12` | `python3.12` |
| `#!/usr/bin/env -S uv run --script` | `uv run --script script` |

Los shebangs de `pypy`, `pipx`, `poetry` y `pdm` se siguen de la misma forma. Cuando el
intérprete que pide un shebang no está instalado, el Python del proyecto ejecuta el
script, y la consola y la línea de estado lo dicen. El **Intérprete** de una configuración
gana a cualquier shebang.

El script se ejecuta en **su propia carpeta**. En un proyecto, la raíz del proyecto, y su
carpeta `src/` cuando la hay, van delante de `PYTHONPATH` (lo que configures
ahí queda detrás de ellas), así que `from mypackage import x` funciona en un archivo situado
muy dentro del paquete. Sin un proyecto abierto, `PYTHONPATH` se deja como está.
La salida aparece a medida que el programa la imprime, no en un bloque al final
(`PYTHONUNBUFFERED=1`), y en UTF-8 en todas las plataformas (`PYTHONIOENCODING`), así que
`print("✓")` funciona también en Windows. El **Entorno** de una configuración puede dar
otro valor a cualquiera de las dos variables.

Un stub `.pyi` no recibe ▶, y tampoco `__init__.py` ni `conftest.py` salvo que
tengan una guarda `__main__`. Una guarda dentro de una cadena o un docstring no
cuenta. Un archivo de pruebas (`test_*.py`, `*_test.py`) recibe en cambio un ▶ por cada prueba,
y Ejecutar en él ejecuta sus pruebas: consulta [Ejecutor de pruebas](/docs/test-runner).

## Aplicaciones web

Ejecutar archivo y Depurar archivo en el archivo que arranca una aplicación Django, Flask o FastAPI
sirven la aplicación, con el Python que usa [Ejecutar](#running):

| Archivo | Ejecuta |
| --- | --- |
| un `manage.py` que menciona Django | `manage.py runserver` |
| un módulo que crea `app = Flask(…)` | `python -m flask --app module:app run --reload` |
| un módulo que crea `app = FastAPI(…)` | `python -m uvicorn module:app --reload` |

La variable de la aplicación puede tener cualquier nombre, y un módulo dentro de paquetes (carpetas
con un `__init__.py`) se nombra con su paquete, como `shop.web:app`, y
se sirve desde la carpeta que está sobre el paquete superior, para que sus importaciones funcionen. Una aplicación creada
solo dentro de una función fábrica, como `create_app()`, no se reconoce, y
tampoco un archivo con una guarda `if __name__ == "__main__":`, que arranca su
propio servidor: esos se ejecutan como scripts. Los argumentos configurados con **Archivo: Ejecutar con
argumentos…** van detrás del comando; en `manage.py` sustituyen a `runserver`, así que
`migrate` ejecuta una migración. Se usa el puerto predeterminado del propio framework, y no
se abre ningún navegador. Detener termina el servidor y su recargador.

El depurador sigue al recargador: el proceso recargado del servidor se depura
en una sesión propia (consulta los subprocesos más abajo), así que los puntos de interrupción siguen
deteniendo después de que cada cambio de código lo recargue. En un host remoto, en WSL o en un
contenedor, el servidor se depura en cambio sin su recargador (`--noreload`,
`--no-reload`). Los puntos de interrupción en plantillas de Django y Jinja se describen en
[Depuración](#debugging).

**Ejecutar: Añadir una configuración de ejecución** (`run.addConfig`) en un archivo así sugiere una configuración con el nombre
del framework, como `app.py (Flask)`.

## Pruebas

Las pruebas de Python se ejecutan con pytest, o con `unittest` cuando pytest no está instalado,
con un ▶ en cada prueba, Ejecutar prueba en el cursor y sus resultados en Resultados de pruebas;
consulta [Pruebas de Python](/docs/test-runner#python-tests). La depuración de una prueba se
describe al final de [Depuración](#debugging).

## Depuración

Depura un archivo Python con **Depurar: Iniciar / Continuar** (`debug.start`:
`C-c C-d d` en el mapa de teclado de Emacs, F5 en los de VS Code, CUA y Sublime Text,
Shift+F9 (⌃D en macOS) en el de IntelliJ IDEA), o con
**Depurar archivo** en el menú contextual del editor, junto a **Ejecutar archivo**. El
programa se ejecuta como lo ejecuta [Ejecutar](#running): con el mismo
intérprete (el entorno virtual del proyecto, el elegido para el proyecto
o el del shebang), en la propia carpeta del script, con la raíz del proyecto y su
carpeta `src/` delante de `PYTHONPATH`, y con los argumentos configurados con
**Archivo: Ejecutar con argumentos…** (`file.runWithArgs`). La primera línea de la consola de depuración
muestra el comando que se ejecuta. Cuando el programa termina, la consola muestra su
código de salida.

Un script cuyo shebang lo entrega a un ejecutor (`uv run --script`, `pipx run`,
`poetry run python`, `pdm run python`) se depura con el Python del proyecto:
el depurador necesita un intérprete, no un ejecutor.

El propio depurador (debugpy) se ejecuta con el mismo intérprete cuando ese
intérprete puede importar debugpy; si no, con el **Intérprete de Python** configurado en
la tarjeta Python de Ajustes → LSP.

Un proceso que arranca el programa, con `multiprocessing` o como subproceso
de Python, también se depura, en una sesión propia junto a la del programa (consulta
[Varias sesiones](/docs/debugging-sessions#several-sessions)). Su pestaña se llama como la llama debugpy,
por ejemplo *Subprocess 1234*. Sus puntos de interrupción detienen, y la ventana Depurar lo muestra
cuando se detiene. Detener el programa detiene sus subprocesos, y la pestaña de un subproceso
desaparece en cuanto termina, salvo que sea la que se muestra. Reiniciar no está disponible en la
sesión de un subproceso: reinicia el programa que lo arrancó. Para ejecutar
subprocesos sin el depurador, desactiva **Depurar subprocesos de Python** en
la tarjeta Python de **Ajustes → Depuración**. Un programa depurado en un
[host remoto](/docs/debugging-adapters#debugging-on-a-remote-host) ejecuta sus subprocesos sin el
depurador.

Un punto de interrupción en una línea de una **plantilla de Django o Jinja** se detiene en esa línea.
El marco superior de la pila de llamadas es la plantilla, y Variables muestra el
contexto de la plantilla, como el elemento de un bucle y `forloop`. Editora lo activa para un
proyecto que usa Django (un `manage.py`, o Django en sus requisitos) o
Jinja (Jinja2, Flask o Quart en sus requisitos). **Puntos de interrupción en plantillas**
en la tarjeta Python de **Ajustes → Depuración** lo fija para todos los proyectos:
**Automático** (el predeterminado), **Django y Jinja** o **Desactivado**. Un proyecto en una
carpeta remota no se detecta, así que elige ahí Django y Jinja.

Un DataFrame o una Series de pandas, o un array de numpy, se abre como una tabla de sus filas
con [Ver como DataFrame o Ver como array](/docs/debugging-values#dataframes-and-numpy-arrays).

Una prueba de pytest se depura desde su archivo de pruebas:

- **Depurar prueba en el cursor** (`test.debugAtCaret`) depura la prueba en el cursor
  (el archivo entero fuera de cualquier prueba).
- El menú contextual del editor en una prueba tiene **Depurar esta prueba** (o **Depurar
  esta clase**).
- En [Resultados de pruebas](/docs/test-runner), el menú contextual de una prueba de Python
  tiene **Depurar esta prueba** (en una fila de clase: **Depurar esta clase**).

La prueba se ejecuta como `python -m pytest` con su node id, desde la raíz del proyecto (la
carpeta del archivo cuando no hay proyecto), bajo el depurador. Cuando el
intérprete no tiene pytest, una prueba `unittest.TestCase` se ejecuta en cambio con
`python -m unittest`; para cualquier otra prueba, la barra de estado nombra el
intérprete al que le falta pytest. Una
[configuración de ejecución](/docs/run-debug#run-configurations) de Python se ejecuta pero no se puede depurar; depura su
archivo en su lugar.
