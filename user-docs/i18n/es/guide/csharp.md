---
title: C#
description: "csharp-ls, las pruebas de C# en el cursor y la depuración de C# con netcoredbg."
source: 766d1287bc0e
---

C# obtiene la inteligencia de código de `csharp-ls`, ejecuta las pruebas con `dotnet test` y
depura con netcoredbg.

![Program.cs en el editor con sus instrucciones de nivel superior, y la ventana de herramientas Estructura listando la clase Shelf con sus miembros WriteLine, ParseQuantity y Run](/screenshots/docs/lang-csharp.png "Un programa de C# y su esquema en la ventana de herramientas Estructura.")

## Servidor de lenguaje

El servidor de lenguaje de C# es `csharp-ls`. Editora lo encuentra en el PATH o lo instala
por ti; consulta [Servidores de lenguaje (LSP)](/docs/lsp#servers-are-auto-detected-never-bundled).

## Ejecución

Ejecutar archivo no ejecuta archivos de C#. Depura un programa de C# como se describe en
[Depuración](#debugging), o ejecútalo con `dotnet run` en el
[terminal](/docs/terminal).

## Pruebas

**Ejecutar prueba en el cursor** (`test.runAtCaret`) en un proyecto de pruebas (uno que usa
`Microsoft.NET.Test.Sdk`, xUnit, NUnit o MSTest, el `.csproj` más cercano por encima del
archivo) ejecuta el método de prueba en el que está el cursor, o todas las pruebas de su clase cuando
el cursor está en la clase pero en ninguna prueba. Ejecuta `dotnet test` con un
`--filter` sobre el nombre completo de la prueba, en la carpeta del proyecto, tras la misma
pregunta de confianza que una compilación de depuración (consulta más abajo). Su salida va a la ventana
**Ejecutar**. La depuración de una prueba se describe en [Depuración](#debugging).

## Depuración

C# se depura con [netcoredbg](https://github.com/Samsung/netcoredbg), el
depurador de .NET de código abierto. **Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` en el mapa
de teclado de Emacs, F5 en los de VS Code, CUA y Sublime Text, Shift+F9 (⌃D en macOS) en el de IntelliJ IDEA) o
**Depurar archivo** en el menú contextual del editor compila el programa con
`dotnet build` en la consola de depuración, después de que Editora guarde los archivos de C#
editados del proyecto, y luego lo depura:

- **En un proyecto**, se compila el `.csproj` más cercano en la carpeta del archivo o por encima (de
  varios, el que tiene el nombre de la carpeta). MSBuild ejecuta los pasos de compilación
  propios del proyecto, así que la primera compilación te pide
  [confiar en la carpeta](/docs/trusted-folders).
- **Un archivo `.cs` suelto** se compila y se depura como una aplicación basada en archivo de .NET 10.
  La compilación que hace el SDK lee los `Directory.Build.props` y
  `Directory.Build.targets` de las carpetas superiores, que también son código, así que
  pide antes la misma confianza.

Rechazar la pregunta de confianza no compila ni ejecuta nada. El programa se ejecuta con `dotnet` en la carpeta del proyecto, con los argumentos configurados con
**Archivo: Ejecutar con argumentos…**; su salida llega a la consola de depuración. Una
excepción que tu código no maneja lo detiene, como en Visual Studio: el
[punto de interrupción de excepción](/docs/debugging-breakpoints#exception-breakpoints) **C#:
user-unhandled exceptions** está activado
por defecto, y **C#: all exceptions** se detiene en cada throw.

netcoredbg no registra por sí mismo los [logpoints](/docs/debugging-breakpoints#logpoints), así que Editora los registra:
el programa se pausa brevemente en cada acierto mientras el mensaje se escribe en la
consola de depuración.

**Depurar prueba en el cursor** (`test.debugAtCaret`) en un proyecto de pruebas (uno que usa
`Microsoft.NET.Test.Sdk`, xUnit, NUnit o MSTest) ejecuta la prueba en la que está el cursor,
o todas las pruebas de su clase cuando el cursor está en la clase pero en ninguna prueba,
con `dotnet test` en la consola de depuración. El host de pruebas espera a un depurador,
netcoredbg se conecta a él y la prueba se ejecuta bajo el depurador, así que sus
puntos de interrupción se detienen con los valores de la prueba. Una prueba es un método marcado con `[Fact]`,
`[Theory]`, `[Test]`, `[TestCase]`, `[TestMethod]` o `[DataTestMethod]`, también
en una clase de pruebas anidada. El proyecto se compila como arriba, tras la misma pregunta
de confianza. **Detener** termina la ejecución de `dotnet test`, y también lo hacen cerrar la
pestaña de la sesión o la ventana, o una conexión que falla; **Reiniciar** vuelve a ejecutar la misma
prueba.

No se ofrece conectarse a un programa .NET en ejecución; una configuración
`coreclr` de [launch.json](/docs/debugging-sessions#launchjson-configurations) puede conectarse
por id de proceso.

## Instalar netcoredbg

netcoredbg no viene incluido. Editora lo encuentra según lo configurado en la tarjeta **C# (netcoredbg)**
de **Ajustes → Depuración**; si no, en su propia instalación; si no, en la extensión libre de C#
para editores compatibles con VS Code (`muhammad-sammy.csharp`); y si no, en el
PATH. La propia extensión de C# de Microsoft incluye un depurador con licencia solo para
las herramientas de Microsoft, así que Editora no lo usa. **Instalar…** en la tarjeta descarga
netcoredbg 3.2.0-1092 y comprueba su suma de comprobación SHA-256; Samsung no publica compilaciones para
Mac con Intel. Editora no instala el SDK de .NET; lo encuentra en el PATH
y en `~/.dotnet`, donde lo pone el script de instalación de Microsoft.
