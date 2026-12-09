---
title: PowerShell
description: "Inteligencia de código y depuración de PowerShell con PowerShell Editor Services."
source: b8df88f76b2a
---

PowerShell obtiene la inteligencia de código y la depuración de PowerShell Editor Services
(PSES), el motor de la extensión PowerShell de VS Code, que se ejecuta con `pwsh`
(PowerShell 7). Editora no instala ninguno de los dos; consulta
[Instalar PSES](#installing-pses).

![shelf.ps1 en el editor, con su bloque param y la lista de artículos, y la ventana de herramientas Estructura listando las funciones Invoke-Checkout, ConvertTo-Quantity e Invoke-Restock](/screenshots/docs/lang-powershell.png "Un script de PowerShell y su esquema en la ventana de herramientas Estructura.")

## Servidor de lenguaje

<a id="code-intelligence"></a>PSES es el [servidor de lenguaje](/docs/lsp) de PowerShell: diagnósticos de
PSScriptAnalyzer (un alias en un script, una variable sin usar), autocompletado,
información emergente, ir a la definición, referencias, renombrar, formato, símbolos del documento y
plegado. Un **Comando del servidor de PowerShell** vacío en **Ajustes → LSP** arranca
PSES desde donde lo encuentra el depurador, con `pwsh`; configura un comando propio para
arrancarlo de otra forma.

## Ejecución

Un script `.ps1` tiene un ▶ en su primera línea. **Ejecutar archivo** (`file.run`: `C-c r`
en el mapa de teclado de Emacs, Ctrl+Shift+B (⌘⇧B en macOS) en el de VS Code) lo ejecuta con
`pwsh -NoLogo -NoProfile -File`, en su carpeta, con los argumentos configurados con
**Archivo: Ejecutar con argumentos…**. En Windows sin `pwsh`, lo ejecuta el
`powershell` de Windows PowerShell. Un módulo (`.psm1`) o un archivo de datos (`.psd1`) no tiene ▶.

## Depuración

**Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` en el mapa de teclado de Emacs,
F5 en los de VS Code, CUA y Sublime Text, Shift+F9 (⌃D en macOS) en el de IntelliJ IDEA) en un `.ps1` lo depura con PSES,
en su carpeta, con sus argumentos:

- **Puntos de interrupción**, con condiciones, recuentos de aciertos y mensajes de registro, y
  **puntos de interrupción de función** por el nombre de un comando.
- **Paso a paso**, la **pila de llamadas** y **Variables** en los ámbitos de PowerShell:
  Auto, Local, Script y Global. **Establecer valor** cambia una variable.
- La **consola de depuración** evalúa una expresión en el marco detenido.
- **La salida del script** llega a la consola de depuración mientras se ejecuta: su salida,
  `Write-Host`, las advertencias (`WARNING:`), los mensajes detallados y de depuración, y los errores,
  con el formato que les da la propia consola de PowerShell.

Una configuración de **launch.json** de tipo `PowerShell` con `request: launch`
ejecuta su `script`, un archivo o un comando, con sus `args` y su `cwd`, de la misma
forma. No se admite conectarse a un PowerShell en ejecución.

PSES no tiene consola propia en una sesión de depuración (su consola necesita un terminal
real), así que el script se ejecuta envuelto: sus flujos se combinan y se escriben en la
salida de error estándar de PSES, que muestra la consola de depuración. Un script que lee
entrada con `Read-Host` no recibe ninguna.

## Instalar PSES

Instala [PowerShell](https://learn.microsoft.com/powershell/scripting/install/installing-powershell),
y la extensión PowerShell de VS Code o el zip de la versión de PSES de
[github.com/PowerShell/PowerShellEditorServices](https://github.com/PowerShell/PowerShellEditorServices/releases).
Editora encuentra el `Start-EditorServices.ps1` de PSES:

- en la ruta configurada en **Ajustes → Depuración → PowerShell**: el script, o
  la carpeta en la que descomprimiste la versión;
- si no, en la carpeta propia de Editora, `plugins/dap/powershell` dentro de su carpeta
  de ajustes (`~/.editora`): descomprime ahí la versión y no hace falta configurar nada;
- si no, en la extensión PowerShell de VS Code (`ms-vscode.powershell`), la más reciente.

La tarjeta **PowerShell** de **Ajustes → Depuración** dice si se encontró,
y **Doctor** tiene una fila para él.
