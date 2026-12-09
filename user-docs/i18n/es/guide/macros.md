---
title: Macros de teclado
description: "Graba una secuencia de ediciones y reprodúcela, pon nombre a las macros y guárdalas, y asígnales teclas."
source: 93c381730e3f
---

Editora graba y reproduce **macros de teclado**, al estilo de Emacs. La grabación captura
fielmente la secuencia intercalada de comandos invocados y de texto escrito literalmente, y
la reproducción repite exactamente esa secuencia, así que lo que se escribe al reproducir pasa por las mismas
ayudas de cierre automático y sangría automática que lo que escribes en directo.

## Grabar y reproducir

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Iniciar la grabación | `macro.startRecording` | `F3` |
| Detener la grabación | `macro.stopRecording` | `F4` |
| Iniciar o detener la grabación | `macro.toggleRecording` | (paleta) |
| Cancelar la grabación | `macro.cancelRecording` | (paleta) |
| Reproducir la última macro | `macro.replayLast` | `C-x e` |
| Reproducir N veces | `macro.replayLastN` | (paleta) |

Los demás mapas de teclado asignan un conjunto más pequeño de forma predeterminada: **Ctrl+Shift+R** inicia o
detiene una grabación en el mapa de teclado CUA, y **Ctrl+Shift+Q** reproduce la última macro
en el mapa de teclado Sublime Text. **Iniciar grabación**, **Detener grabación** y
**Reproducir última** están en el propio menú **Herramientas**; **Cancelar grabación**, **Reproducir
última N veces** y los comandos de macros guardadas están en su submenú **Macros**. Todos los
comandos de macros están en la paleta de comandos y se les puede asignar una tecla en
[Ajustes → Atajos de teclado](/docs/keymaps).

Mientras grabas, la barra de estado muestra **● REC**; haz clic en él para detener. **Esc** (o
`C-g` en el mapa de teclado Emacs) con el foco en el documento cancela la grabación
y conserva la macro anterior. Una grabación sin nada dentro también deja la
macro anterior en su sitio.

### Qué se graba

- Los comandos que invocas, con una tecla, un menú o la paleta.
- El texto que escribes, incluido lo que escribes en varios cursores y el texto de un método
  de entrada.
- Las teclas que actúan en lugar de escribir: Enter, Tab, Shift+Tab, Backspace, las flechas,
  Escape. Se reproducen por el mismo camino que la tecla, así que un Tab reproducido
  expande un fragmento o sangra exactamente como lo hace en directo.
- **Cuadros de entrada.** El texto y las teclas escritos en la barra de búsqueda, un cuadro superpuesto o un
  selector se graban y se reproducen en ese cuadro. Grabar `C-s`, `foo`,
  Enter, Esc se reproduce como una búsqueda de *foo*. Esc dentro de un cuadro cierra el
  cuadro y se graba; no cancela la grabación.
- Un prefijo numérico: `C-u 5` seguido de una tecla se graba tal como se escribió.

Los clics del ratón no se graban, así que mueve el cursor con el teclado. Un comando
que abre un diálogo bloqueante no se puede automatizar: lo que haces en el diálogo no
se graba, y una reproducción espera en ese paso a que actúes. En ambos casos aparece una pista en
la barra de estado mientras grabas.

![Shelf.java mientras se graba una macro: un comentario recién escrito al final de una línea, Grabando macro… a la izquierda de la barra de estado y una etiqueta roja REC a su derecha](/screenshots/docs/macro-recording.png "Mientras grabas, la barra de estado muestra REC; haz clic en ella para detener.")

### Reproducir

Una reproducción es **un solo paso de deshacer**, y también lo es una reproducción con un número: un solo Deshacer
retira todo lo que hizo. Indica un número con **Macro: Reproducir última N veces**
o con un argumento de prefijo (`C-u 50 C-x e`); el número tiene un máximo de 10.000.

Una reproducción larga se ejecuta por partes para que la ventana siga respondiendo. La barra de estado
muestra el progreso (*Reproduciendo macro… 120 de 500*), y **Esc** la detiene. Cuando
hay pasos que no se han podido ejecutar, la barra de estado dice por qué: lo escrito se omite en un búfer
de solo lectura, y un paso cuyo comando no existe se omite y se nombra.

## Guardar y reutilizar

| Acción | Comando |
| --- | --- |
| Poner nombre a la última macro y guardarla | `macro.nameAndSave` |
| Ejecutar una macro guardada | `macro.runSaved` |
| Eliminar una macro guardada | `macro.deleteSaved` |

![El cuadro Macro: Nombrar y guardar última sobre el editor con el nombre mark-reviewed escrito, los botones Cancelar y Guardar, y Macro grabada (2 pasos) en la barra de estado](/screenshots/docs/macro-save.png "Nombrar y guardar última conserva la grabación con un nombre que puedes ejecutar más tarde.")

Las macros guardadas se conservan entre sesiones (en `macros.json` en tu
[carpeta de configuración](/docs/configuration)). Cada macro guardada se convierte en su propio comando
de la paleta, listado como **Macro: ‹nombre›**, así que puedes **asignarle un atajo** en
[Ajustes → Atajos de teclado](/docs/keymaps) como a cualquier otro comando. Guardar con un nombre
que ya está ocupado pregunta antes de reemplazarlo, y eliminar una macro guardada pregunta
primero y quita su atajo de teclado.

**Ajustes → Macros** enumera tus macros guardadas, y ahí puedes cambiarle el nombre a una, editar
sus pasos, eliminarla o asignarle un atajo. Los pasos se editan según su tipo: un
paso de comando con un selector de comandos, un paso de texto como texto de varias líneas, y un paso de tecla
pulsando la tecla. Cualquier tecla puede ser un paso de tecla, Tab, Enter y Esc
incluidas: en ese campo Esc se graba y no cierra Ajustes. Un paso se puede
marcar como escrito en un cuadro de entrada en lugar de en el documento. **Subir** y
**Bajar** reordenan el paso seleccionado, y **Quitar paso** lo elimina.

Tus ediciones se aplican cuando haces clic en **Guardar**, cambias a otra macro o cierras
Ajustes; **Revertir** las descarta. Dos macros no pueden compartir nombre: la página lo
indica mientras escribes, y la macro conserva su nombre anterior. **Eliminar macro** pregunta primero,
con Cancelar como respuesta predeterminada. En la fila **Atajo**, **Grabar** establece el
atajo de la macro y **Quitar** lo elimina.

Una macro puede ejecutar otra macro guardada como uno de sus pasos. Una macro que se ejecutaría
a sí misma, directamente o a través de otra, se detiene con un mensaje.

`macros.json` es un archivo con versión (versión 2). Cada macro se guarda con un id
al que hace referencia su atajo, así que cambiar el nombre de una macro conserva su atajo. Un archivo
escrito por una versión anterior de Editora se migra la primera vez que se lee, y los
atajos existentes se conservan.

## Notas

Los enganches de grabación no hacen nada cuando no estás grabando, así que no hay coste
en reposo. Las macros no forman parte de la [sincronización de ajustes](/docs/settings-sync). Sus
atajos se sincronizan con tus demás atajos, pero en un ordenador que no
tiene la macro el atajo no hace nada.
