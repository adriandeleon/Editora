---
title: C & C++
description: "clangd, la ejecución de programas de C y C++ y de pruebas de GoogleTest, Catch2 y doctest, y la depuración con CodeLLDB o GDB."
source: 0a7768471bfd
---

C y C++ obtienen la inteligencia de código de `clangd`, ejecutan sus programas y pruebas
desde CMake, Make o un archivo suelto, y depuran con CodeLLDB o GDB.

## Servidor de lenguaje

El servidor de lenguaje de C y C++ es `clangd`. Editora lo encuentra en el PATH o
lo instala por ti; consulta [Servidores de lenguaje (LSP)](/docs/lsp#servers-are-auto-detected-never-bundled).

## Ejecución

**Ejecutar archivo** (`file.run`: `C-c r` en el mapa de teclado de Emacs, Ctrl+Shift+B (⌘⇧B en macOS) en el de VS Code) en un archivo de C o C++ con
un `main` compila el programa como lo compila [Depurar archivo](#debugging) (CMake, Make
o el archivo solo), con la misma pregunta de confianza, y luego lo ejecuta en la ventana
**Ejecutar** con los argumentos configurados con **Archivo: Ejecutar con argumentos…**
(`file.runWithArgs`). Un archivo de pruebas ejecuta sus pruebas (consulta [Pruebas](#tests)).

## Pruebas

Un archivo de C o C++ que incluye GoogleTest (`gtest/gtest.h`, `gmock/gmock.h`),
Catch2 (`catch2/catch_…`, o el `catch.hpp` de Catch2 2) o doctest
(`doctest/doctest.h`, `doctest.h`) es un archivo de pruebas. Cada prueba tiene un ▶ en el
margen, y la primera línea tiene uno para el archivo entero:

- **GoogleTest:** `TEST`, `TEST_F`, `TEST_P` (con cada valor con el que se
  instancia), `TYPED_TEST` y `TYPED_TEST_P`.
- **Catch2:** `TEST_CASE`, `TEST_CASE_METHOD`, `SCENARIO`, `SCENARIO_METHOD`
  y los casos de prueba con plantilla (cada tipo).
- **doctest:** `TEST_CASE`, `TEST_CASE_FIXTURE`, `SCENARIO` y
  `TEST_CASE_TEMPLATE`.

Una prueba creada con una macro propia de tu proyecto no se detecta.

Su programa se compila como lo compila [Depurar archivo](#debugging) (CMake, Make o
el archivo solo), y luego se ejecuta con el filtro propio de la prueba: `--gtest_filter` para
GoogleTest, el nombre de la prueba como especificación de prueba de Catch2, `--test-case` para doctest.

- **Ejecutar archivo** y el ▶ de la primera línea ejecutan todas las pruebas del programa.
- **Ejecutar prueba en el cursor** (`test.runAtCaret`) y el ▶ de una prueba ejecutan esa prueba; con
  el cursor fuera de cualquier prueba, se ejecutan todas.
- **Depurar prueba en el cursor** (`test.debugAtCaret`), y **Depurar esta prueba** en el menú de un ▶,
  depuran el programa con CodeLLDB o GDB, ejecutado con el filtro de la prueba.

Los resultados llenan [Resultados de pruebas](/docs/test-runner): cada prueba
superada, fallida u omitida, una comprobación fallida con sus valores y su sección, y
una fila que abre la línea donde falló. **Reejecutar pruebas**, **Reejecutar pruebas fallidas** y
**Reejecutar esta prueba** vuelven a compilar antes el programa. Editora no instala los
frameworks de pruebas; los encuentra el `find_package` de CMake (o tu Makefile).
CTest no se ejecuta: el programa de pruebas se ejecuta directamente.

## Depuración

C y C++ se depuran con el mismo [CodeLLDB](/docs/rust#debugging) que Rust, o
con GDB si lo eliges. **Depurar: Iniciar / Continuar** (`debug.start`:
`C-c C-d d` en el mapa de teclado de Emacs, F5 en los de VS Code, CUA y Sublime Text,
Shift+F9 (⌃D en macOS) en el de IntelliJ IDEA) o **Depurar archivo** en el menú contextual del editor compila antes
el programa, en la consola de depuración, después de que Editora guarde los archivos de C y C++
editados del proyecto:

- **En un proyecto CMake** (un `CMakeLists.txt` en la carpeta del archivo o por encima),
  configura una compilación Debug en `build/editora-debug` y la compila, y luego
  depura el programa cuyas fuentes contienen el archivo o, si no, el único
  programa del proyecto.
- **En un proyecto Make** (el makefile más cercano por encima del archivo), ejecuta `make`
  en esa carpeta y luego depura el programa que compiló: el que tiene el nombre del
  archivo, en la carpeta o en su `bin/` o `build/`; si no, el único; y si no, el
  más reciente.
- **Un archivo fuera de un proyecto** se compila con `cc`, o `c++` para C++, con
  `-g -O0`, en la carpeta de caché de Editora. Un archivo de cabecera fuera de un proyecto dice que
  abras en su lugar su archivo fuente.

CMake y Make ejecutan código propio del proyecto, así que la primera compilación te pide
[confiar en la carpeta](/docs/trusted-folders), como hacen Maven y Cargo. Un
archivo suelto compilado con `cc` no pregunta nada. Una compilación que falla no lanza nada.
**Reiniciar** vuelve a compilar, y los argumentos configurados con **Archivo: Ejecutar con
argumentos…** se pasan al programa.

- **Valores:** `std::string` se lee como su texto, y `std::vector` y
  `std::map` se despliegan en sus elementos.
- **Una excepción de C++ lanzada** detiene el programa donde se lanzó: el
  [punto de interrupción de excepción](/docs/debugging-breakpoints#exception-breakpoints) **C++: on throw** está activado por
  defecto.
- Funcionan los **puntos de interrupción**, el **paso a paso**, las **Inspecciones**, la
  [vista de hilos](/docs/debugging-threads#threads-view) y las
  [vistas de desensamblado y memoria](/docs/debugging-threads#disassembly-and-memory).

[Adjuntar a un proceso](/docs/debugging-sessions#attach-to-process) lista los programas de C y C++ en ejecución compilados
con información de depuración, en Linux, y conecta CodeLLDB al que elijas.
[Abrir volcado de memoria](/docs/debugging-sessions#opening-a-core-dump) abre el volcado de un programa que se bloqueó en
CodeLLDB. [Adjuntar a un programa remoto](/docs/debugging-sessions#attach-to-a-remote-program)
depura un programa bajo `gdbserver` en otra máquina, en un contenedor o en una
placa. Con GDB, **Grabar la ejecución** te permite
[retroceder paso a paso](/docs/debugging-values#stepping-backward) por lo que el programa acaba de hacer.

## Instalar el depurador

CodeLLDB se instala desde la tarjeta **Rust, C y C++ (CodeLLDB)** de
**Ajustes → Depuración**, como se describe en la
[página de Rust](/docs/rust#installing-codelldb). La misma tarjeta tiene el interruptor
**Activar la depuración de C y C++ (CodeLLDB)**, activado por defecto, y **Depurador de C
y C++**, que elige **CodeLLDB** o **GDB**. GDB depura a través de su propio
modo Debug Adapter Protocol (`gdb -i dap`), que necesita GDB 14 o posterior. Editora
encuentra `gdb` según lo configurado en **Ruta de GDB** en la misma tarjeta o, si no, en el PATH; sin
él, Depurar dice que no se encontró GDB. Editora no instala GDB.

![El selector Lenguaje de Ajustes → Depuración en Rust, C y C++ (CodeLLDB), y debajo esa tarjeta: Activar la depuración de Rust (CodeLLDB) activado, Activar la depuración de C y C++ (CodeLLDB) activado, Depurador de C y C++ en CodeLLDB con la indicación de que GDB depura con su propio modo DAP (GDB 14 o posterior), una Ruta de GDB vacía, una Ruta de CodeLLDB (codelldb) vacía con Examinar… y Detectado codelldb: encontrado](/screenshots/docs/debug-settings-cpp.png "La tarjeta Rust, C y C++: C y C++ pueden pasar de CodeLLDB a GDB.")
