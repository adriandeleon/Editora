---
title: Go
description: "gopls, la ejecución de programas y pruebas de Go, y la depuración de Go con Delve: goroutines, pruebas y volcados de memoria."
source: 56b0e4955184
---

Go obtiene la inteligencia de código de `gopls`, ejecuta y prueba con el comando `go`,
y depura con Delve.

## Servidor de lenguaje

El servidor de lenguaje de Go es `gopls`. Editora lo encuentra en el PATH o lo instala
por ti; consulta [Servidores de lenguaje (LSP)](/docs/lsp#servers-are-auto-detected-never-bundled).

## Ejecución

**Ejecutar archivo** (`file.run`: `C-c r` en el mapa de teclado de Emacs, Ctrl+Shift+B (⌘⇧B en macOS) en el de VS Code) ejecuta un archivo de Go que tiene
`package main` y una `func main()`. Editora guarda el archivo, y los demás archivos de Go
editados del módulo, compila el programa con `go build` en su carpeta
de caché y lo ejecuta en la carpeta del archivo:

- Un archivo de un módulo (un `go.mod` en su carpeta o por encima) compila su
  **paquete**, como hace `go run .`.
- Un archivo fuera de cualquier módulo se compila solo, como hace `go run file.go`.

El comando de compilación y la salida del programa llegan a la ventana **Ejecutar**.
**Archivo: Ejecutar con argumentos…** (`file.runWithArgs`) pide los argumentos del
programa; se guardan para ese archivo y los usa cada Ejecutar archivo posterior.
**Repetir última** lo vuelve a compilar y ejecutar. Las compilaciones de Go no te piden
[confiar en la carpeta](/docs/trusted-folders). Un archivo en un
[host remoto](/docs/remote) no se ejecuta.

## Pruebas

En un archivo `_test.go`, **Ejecutar prueba en el cursor** (`test.runAtCaret`) compila el
binario de pruebas del paquete (`go test -c`) y ejecuta la función de prueba en la que está el cursor
(`-test.run ^Name$ -test.v`), o todas las pruebas del paquete cuando el cursor
está fuera de una función de prueba. Una función `Benchmark…` se ejecuta sola como benchmark
(`-test.run ^$ -test.bench ^Name$`). Su salida va a la ventana Ejecutar.
**Repetir última** vuelve a ejecutar la misma prueba. Ejecutar archivo en un archivo `_test.go` ejecuta
las pruebas del paquete.

**Ejecutar pruebas** (`test.run`) en un módulo de Go ejecuta `go test -json ./...` y llena
la ventana [Resultados de pruebas](/docs/test-runner), donde las pruebas fallidas
se pueden volver a ejecutar. La depuración de una prueba se describe en [Depuración](#debugging).

## Depuración

Go se depura con [Delve](https://github.com/go-delve/delve), el depurador
que usa la extensión Go de VS Code. Depura un archivo de Go con **Depurar: Iniciar / Continuar**
(`debug.start`: `C-c C-d d` en el mapa de teclado de Emacs, F5 en los de VS Code, CUA y
Sublime Text, Shift+F9 (⌃D en macOS) en el de IntelliJ IDEA), o con
**Depurar archivo** en el menú contextual del editor:

- Un archivo de un módulo (un `go.mod` en su carpeta o por encima) depura su
  **paquete**, como lo ejecuta `go run .`.
- Un archivo fuera de cualquier módulo se depura solo, como lo ejecuta `go run file.go`.
- En un archivo `_test.go`, Depurar y **Depurar prueba en el cursor**
  (`test.debugAtCaret`) ejecutan sola la función de prueba en la que está el cursor
  (una función `Benchmark…` se ejecuta sola como benchmark), y todas las pruebas del
  paquete cuando el cursor está fuera de una función de prueba.

**Reiniciar** vuelve a ejecutar el mismo programa o la misma prueba, esté donde esté el cursor
para entonces. Los argumentos configurados con **Archivo: Ejecutar con argumentos…** (`file.runWithArgs`)
se pasan al programa, o al binario de pruebas.

Delve compila él mismo el programa, con las optimizaciones desactivadas, usando el `go` que
ejecuta la [herramienta de compilación de Go](/docs/build-tools). Compila a partir de los archivos del disco, así que
Depurar y Reiniciar guardan antes los archivos de Go editados del paquete. Su compilación va a
la carpeta temporal, así que no queda ningún archivo `__debug_bin` en tu paquete. La
salida del programa llega a la consola de depuración.

- **Los puntos de interrupción** admiten condiciones, recuentos de aciertos y mensajes de registro. Una línea que
  solo contiene un comentario no admite ninguno.
- Funcionan el **paso a paso**, **Variables**, las **Inspecciones**, los valores al pasar el ratón y los valores
  en línea. Una struct, un slice o un map se despliega en sus campos o elementos.
- **Las goroutines son hilos.** La lista de hilos de la pila de llamadas y la
  [vista de hilos](/docs/debugging-threads#threads-view) nombran cada una, como
  `[Go 6] main.restock.func1`. Delve lista como mucho 1024 goroutines. Consulta
  [Goroutines](#goroutines) para saber cuáles se listan.
- **Un panic** detiene el programa donde ocurrió. Delve lo hace por sí mismo,
  así que Go no tiene [puntos de interrupción de excepción](/docs/debugging-breakpoints#exception-breakpoints) que elegir.

![restock.go en pausa en la línea 16, restocked++, dentro de una goroutine que inicia restock, con valores en línea en las líneas de arriba, y la ventana Depurar debajo: la vista de hilos listando las goroutines del programa, como [Go 1] sync.runtime_SemacquireWaitGroup, varias runtime.gopark y la main.restock.func1 suspendida, Variables con w, mu, restocked y wg, y la salida del programa en la consola](/screenshots/docs/debug-go-goroutines.png "Un programa de Go detenido en una goroutine: cada goroutine es un hilo en la vista de hilos.")

[Adjuntar a un proceso](/docs/debugging-sessions#attach-to-process) conecta Delve a un programa de Go que
ya se está ejecutando, en Linux y macOS. Detener deja ese programa en ejecución.
[Adjuntar a Delve remoto](/docs/debugging-sessions#attach-to-a-remote-go-program) depura un programa de Go
bajo el servidor headless de Delve (`dlv debug --headless --listen=:2345`) en otra máquina o en un
contenedor, igual que una configuración `go` de launch.json con `"mode": "remote"`.
[Abrir volcado de memoria](/docs/debugging-sessions#opening-a-core-dump) abre en Delve el volcado que dejó un
programa de Go que se bloqueó.

### Goroutines

La vista de hilos lista las goroutines de tu programa. Se dejan fuera las propias del runtime, como
los trabajadores del recolector de basura, el finalizador y el scavenger.
Una goroutine iniciada con etiquetas pprof (`pprof.Do`) las muestra en su nombre:
`[Go 20 job:resize-0] main.worker`.

Haz clic derecho en la vista de hilos para:

- **Ocultar goroutines del runtime** (`debug.toggleRuntimeGoroutines`): desmárcalo para
  volver a listar las goroutines del runtime.
- **Filtrar goroutines…** (`debug.filterGoroutines`): listar solo las goroutines
  que conserva el propio filtro de Delve, como `-with label job=*`,
  `-without go runtime.*` o `-with user`. Vacío lista todas las goroutines.

Ambos se aplican al instante al programa en ejecución y se conservan. Un filtro puede dejar fuera
la goroutine en la que se detuvo el programa.

**Goroutines de Go** en **Ajustes → Depuración** contiene las mismas opciones:
**Ocultar las goroutines del runtime** (activado), **Etiquetas pprof en los nombres** (`*` para todas las
etiquetas, o las claves que mostrar, como `job, region`; vacío no muestra ninguna, a partir de la
próxima sesión) y **Filtro de goroutines**.

## Instalar Delve

Delve no viene incluido. Editora encuentra `dlv` según lo configurado en la tarjeta **Go (Delve)** de
**Ajustes → Depuración**; si no, en el PATH; y si no, donde lo pone `go install`
(`$GOBIN`, `$GOPATH/bin` o `~/go/bin`), así que también se encuentra un Delve instalado mientras Editora
se ejecuta. **Instalar…** en la tarjeta ejecuta
`go install github.com/go-delve/delve/cmd/dlv@latest`, que necesita Go. Sin
Delve, Depurar dice *No se encontró Delve (dlv)* y cómo conseguirlo. El
interruptor de la tarjeta, **Activar la depuración de Go (Delve)**, está activado por defecto, y
[Doctor](/docs/doctor) comprueba si está Delve.
