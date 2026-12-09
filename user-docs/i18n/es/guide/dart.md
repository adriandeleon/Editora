---
title: Dart
description: "Dart y Flutter: inteligencia de código del servidor de análisis de Dart, Ejecutar archivo, pruebas y depuración con el propio depurador del SDK."
source: 204f9d1a622f
---

Editora conoce Dart: coloreado de sintaxis, comentarios, sangría y plegado, el
panel Estructura e Ir al símbolo, fragmentos, una plantilla de Nuevo archivo y su icono de
archivo. El resto viene del SDK de Dart, o del que hay dentro de Flutter: instala
cualquiera de los dos y pon `dart` (y `flutter`, para aplicaciones Flutter) en tu `PATH`.

Un archivo pertenece al **paquete** de la carpeta más cercana por encima de él que tenga un
`pubspec.yaml`. Un paquete cuyo `pubspec.yaml` depende del SDK de Flutter es una
**aplicación Flutter**; uno que solo nombra `flutter_test` entre sus dependencias de desarrollo
no lo es.

## Servidor de lenguaje

<a id="code-intelligence"></a>El propio servidor de análisis de Dart (`dart language-server`) es el
[servidor de lenguaje](/docs/lsp) de Dart: errores y advertencias, autocompletado, navegación,
renombrado y formato. Su tarjeta es **Dart** en **Ajustes → LSP**;
un comando vacío ejecuta el `dart` de tu `PATH`.

Un `analysis_options.yaml` puede nombrar plugins del analizador, que el servidor ejecuta, así que
en una carpeta en la que no has [confiado](/docs/trusted-folders) el servidor
espera mientras la carpeta tenga uno
(consulta [Servidores que cargan la compilación de un proyecto](/docs/lsp#servers-that-load-a-projects-build)).

## Ejecución

Un archivo de Dart con un `main` de nivel superior tiene un ▶ en esa línea. **Ejecutar archivo**
(`file.run`: `C-c r` en el mapa de teclado de Emacs, Ctrl+Shift+B (⌘⇧B en macOS) en el de VS Code) lo ejecuta:

- un programa de Dart normal, con `dart run`, en la carpeta de su paquete (o en la propia
  carpeta del archivo fuera de un paquete);
- un archivo de una aplicación Flutter, con `flutter run -t`, en la carpeta de la aplicación, en el
  escritorio de este equipo (`linux`, `macos` o `windows`), o en el dispositivo indicado
  en **Dispositivo de Flutter** en la tarjeta Dart de **Ajustes → Depuración**: un
  id de dispositivo tal como lo lista `flutter devices`, como `chrome` o un emulador.

Los argumentos configurados con **Archivo: Ejecutar con argumentos…** van al programa. Las configuraciones
de ejecución de Dart se ejecutan y se depuran de la misma forma.

![bin/shelf_sample.dart en el editor con un marcador de ejecución junto a main, la ventana de herramientas Estructura listando main, y la ventana de herramientas Ejecutar con las líneas de total y de reposición del programa y Proceso finalizado con código de salida 0](/screenshots/docs/lang-dart.png "Ejecutar archivo en un programa de Dart.")

## Pruebas

Un archivo de pruebas (`_test.dart`) se ejecuta con `dart test`, o `flutter test` en un
paquete de Flutter, y sus resultados van a [Resultados de pruebas](/docs/test-runner).
**Ejecutar prueba en el cursor** (`test.runAtCaret`) ejecuta solo el `test`, `testWidgets`
o `group` en el que está el cursor (`--plain-name`); fuera de ellos, todas las pruebas del
archivo.

## Depuración

**Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` en el mapa de teclado de Emacs,
F5 en los de VS Code, CUA y Sublime Text, Shift+F9 (⌃D en macOS) en el de IntelliJ IDEA) o **Depurar archivo** depura un
archivo de Dart con el propio depurador del SDK: `dart debug_adapter` para un programa de Dart,
`flutter debug_adapter` para un archivo de una aplicación Flutter, en el mismo dispositivo que Ejecutar
archivo.

- **Puntos de interrupción**, con condiciones, y logpoints.
- **Paso a paso**, la **pila de llamadas**, **Variables**, inspecciones e información emergente.
- **Excepciones**: el programa se detiene en una excepción no capturada, como en VS Code;
  en la lista Puntos de interrupción, **Todas las excepciones** se detiene en cada excepción lanzada.
- Las paradas se quedan en tu propio código: las bibliotecas del SDK y de otros paquetes se
  saltan.

**Depurar prueba en el cursor** en un archivo `_test.dart` depura el `test`, `testWidgets`
o `group` en el que está el cursor, solo, con el ejecutor de pruebas de Dart (o de Flutter);
fuera de ellos, todas las pruebas del archivo.

## Instalación

El SDK de Dart, o el de Flutter, trae el servidor de lenguaje y el depurador: pon
`dart` (y `flutter`) en tu `PATH`, o configura sus rutas. La tarjeta Dart de
**Ajustes → Depuración**, **Dart y Flutter (dart debug_adapter)**, tiene los campos
**Ruta de dart** y **Ruta de flutter** (vacíos: el de tu `PATH`),
**Dispositivo de Flutter** y **Activar la depuración de Dart y Flutter**. Ni ella ni
la tarjeta Dart de Ajustes → LSP tienen un botón Instalar.
[Doctor](/docs/doctor) tiene filas para `dart` y
`flutter`.
