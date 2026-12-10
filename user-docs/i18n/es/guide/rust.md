---
title: Rust
description: "rust-analyzer, la ejecución de programas y pruebas de Rust con Cargo, y la depuración de Rust con CodeLLDB: valores de Rust y panics."
source: d4193b5a4da5
---

Rust obtiene la inteligencia de código de `rust-analyzer`, ejecuta y prueba con Cargo,
y depura con CodeLLDB.

## Servidor de lenguaje

El servidor de lenguaje de Rust es `rust-analyzer`. Editora lo encuentra en el PATH o
lo instala por ti; consulta [Servidores de lenguaje (LSP)](/docs/lsp#servers-are-auto-detected-never-bundled).

En un proyecto, el servidor de un archivo de Rust arranca en su espacio de trabajo de Cargo: la
carpeta más externa por encima del archivo, dentro del proyecto, cuyo `Cargo.toml` tiene una
tabla `[workspace]`. Si no la hay, arranca en el propio crate del archivo, el
`Cargo.toml` más cercano por encima. Así, un crate anidado en lo profundo de un proyecto, como
`services/api`, también recibe inteligencia de código, y todos los archivos de un crate o
espacio de trabajo comparten un servidor.

## Ejecución

**Ejecutar archivo** (`file.run`: `C-c r` en el mapa de teclado de Emacs, Ctrl+Shift+B (⌘⇧B en macOS) en el de VS Code) ejecuta un archivo de Rust que
tiene un `fn main`, desde su paquete de Cargo, el `Cargo.toml` más cercano por encima. Un
archivo fuera de un paquete no se ejecuta; la línea de estado lo dice. Editora guarda los
archivos de Rust editados del paquete, ejecuta `cargo build` (`cargo build --example name`
para un archivo de `examples/`) en la carpeta del paquete, y luego ejecuta el programa compilado
a partir de ese archivo: un programa de `src/bin/` o un ejemplo por su propio archivo; si no,
el programa principal del paquete. La compilación y la salida del programa llegan a
la ventana **Ejecutar**.

Una compilación ejecuta los scripts `build.rs` y las macros procedurales del paquete y
de sus dependencias, así que la primera en una carpeta te pide
[confiar en la carpeta](/docs/trusted-folders); si lo rechazas, no se compila nada.
**Archivo: Ejecutar con argumentos…** (`file.runWithArgs`) pide los argumentos del
programa; se guardan para ese archivo y los usa cada Ejecutar archivo posterior.

## Pruebas

**Ejecutar prueba en el cursor** (`test.runAtCaret`) en una función `#[test]` (o
`#[tokio::test]` y similares) compila el binario de pruebas (`cargo test --no-run`,
con `--test name` para una prueba de integración de `tests/`) y ejecuta esa prueba
sola, por su ruta, exactamente. Su salida va a la ventana Ejecutar.

**Ejecutar pruebas** (`test.run`) en un proyecto de Cargo ejecuta `cargo test` y llena la
ventana [Resultados de pruebas](/docs/test-runner), donde las pruebas fallidas se pueden
volver a ejecutar. La depuración de una prueba se describe en [Depuración](#debugging).

## Depuración

Rust se depura con [CodeLLDB](https://github.com/vadimcn/codelldb), LLDB
con los formateadores de Rust, como lo depura VS Code con rust-analyzer. Un archivo de Rust se
depura desde su paquete de Cargo, el `Cargo.toml` más cercano por encima; fuera de un
paquete, Depurar lo dice. **Depurar: Iniciar / Continuar** (`debug.start`:
`C-c C-d d` en el mapa de teclado de Emacs, F5 en los de VS Code, CUA y Sublime Text,
Shift+F9 (⌃D en macOS) en el de IntelliJ IDEA), o **Depurar archivo** en el menú contextual del editor, depura, según
dónde esté el cursor:

- en una función `#[test]` (o `#[tokio::test]` y similares): esa prueba sola,
  en su binario de pruebas. **Depurar prueba en el cursor** (`test.debugAtCaret`) hace lo
  mismo.
- en un archivo de pruebas de integración (`tests/*.rs`), fuera de una prueba: todas sus pruebas.
- en un archivo de `examples/`: ese ejemplo.
- en cualquier otro sitio: el programa del paquete. En una biblioteca sin programa, las
  pruebas del archivo.

Cargo compila primero, en la consola de depuración, después de que Editora guarde los archivos de Rust
editados del paquete. Una compilación ejecuta los scripts `build.rs` y las macros procedurales
del paquete y de sus dependencias, así que la primera en una carpeta te pide
[confiar en la carpeta](/docs/trusted-folders), como hace una tarea de Cargo;
si lo rechazas, no se compila nada. Detener termina la compilación, y una compilación que falla no lanza
nada. Luego CodeLLDB depura el programa o el binario de pruebas que compiló Cargo, con los
argumentos configurados con **Archivo: Ejecutar con argumentos…**. **Reiniciar** vuelve a compilar y ejecutar
el mismo programa o la misma prueba.

- **Los valores** se muestran como valores de Rust: un `String` o un `&str` se lee como su texto, y
  un `Vec` o un `HashMap` se despliega en sus elementos.
- **Un panic** detiene el programa donde ocurrió: el
  [punto de interrupción de excepción](/docs/debugging-breakpoints#exception-breakpoints) **Rust: on panic** está activado por defecto.
- **Los puntos de interrupción** admiten condiciones, recuentos de aciertos y mensajes de registro, y
  funcionan el **paso a paso**, las **Inspecciones** y la [vista de hilos](/docs/debugging-threads#threads-view).
- Con la [entrada del programa](/docs/debugging#program-input-in-the-debug-console) activada, Editora arranca
  el programa para CodeLLDB, así que el programa lee las líneas escritas en la consola
  de depuración.
- Las [vistas de desensamblado y memoria](/docs/debugging-threads#disassembly-and-memory) muestran el
  código máquina y la memoria del programa, y avanzan instrucción a instrucción.

![shelf.rs en pausa en la línea 49, total += subtotal, con valores en línea como item: {sku:"A-2", name:"Notebook", quantity:3, …} en las líneas de arriba, y la ventana Depurar debajo: la pila de llamadas en shelf::shelf::checkout, y Variables con lines, un Vec\<String\> de tamaño 2, desplegado en "A-1  Pencil …" y "A-2  Notebook …", y luego total, item y discount = None](/screenshots/docs/debug-rust-values.png "Un programa de Rust en un punto de interrupción: un Vec se despliega en sus elementos, y cada String se lee como su texto.")

[Adjuntar a un proceso](/docs/debugging-sessions#attach-to-process) conecta CodeLLDB a un programa de Rust
que ya se está ejecutando, en Linux, cuando se compiló con información de depuración.
Detener deja ese programa en ejecución.
[Adjuntar a un programa remoto](/docs/debugging-sessions#attach-to-a-remote-program) depura un
programa de Rust bajo `gdbserver` en otra máquina o en un contenedor.
[Abrir volcado de memoria](/docs/debugging-sessions#opening-a-core-dump)
abre en CodeLLDB el volcado que dejó un programa de Rust que se bloqueó.

## Instalar CodeLLDB

CodeLLDB no viene incluido. Editora lo encuentra según lo configurado en la tarjeta **Rust, C y C++
(CodeLLDB)** de **Ajustes → Depuración** (el programa `codelldb`, o la
carpeta de una extensión CodeLLDB descomprimida); si no, en su propia instalación; si no, en
la extensión CodeLLDB de VS Code (`vadimcn.vscode-lldb`); y si no, en el PATH. **Instalar…** en la
tarjeta descarga CodeLLDB 1.12.3, la versión probada con Editora,
para Linux, macOS o Windows, comprueba su suma de comprobación SHA-256 y la descomprime en
tu carpeta de configuración. Cargo y Rust vienen de rustup; Editora no los
instala. El interruptor de la tarjeta, **Activar la depuración de Rust (CodeLLDB)**, está activado por
defecto, y [Doctor](/docs/doctor) comprueba si está CodeLLDB.
