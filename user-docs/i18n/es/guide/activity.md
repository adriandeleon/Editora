---
title: Actividad
description: "La pestaña Actividad: lo que Editora está ejecutando y lo que cuesta (su propia memoria y CPU, los programas que inició, el trabajo en segundo plano y el tiempo de los complementos) y cómo detenerlos, reiniciarlos o cancelarlos."
source: f0abc598c7d3
---

**`View: Activity`** (en el menú Herramientas, junto a Doctor, y en la paleta de
comandos) abre una pestaña que muestra lo que Editora está ejecutando ahora
mismo y lo que cuesta cada parte. También se abre al hacer clic en el indicador
de actividad de la barra de estado.

Úsala cuando Editora vaya lento, los ventiladores se aceleren o un servidor de
lenguaje parezca atascado: te dice si el coste es del propio Editora, de un
servidor de lenguaje que vuelve a indexar, de un build, de un programa de la
terminal o de un complemento. [Doctor](/docs/doctor) responde a otra pregunta:
si tus herramientas están instaladas y configuradas.

La pestaña se actualiza cada 2 segundos mientras es la pestaña que estás
mirando. Cuando está cerrada, detrás de otra pestaña o con su ventana
minimizada, no mide nada.

![La pestaña Actividad: tarjetas de CPU, Memoria, Heap, retraso del hilo de la UI, recolección de basura, hilos y búferes arriba, las tres primeras sobre una línea de sus últimos dos minutos; los botones Detener, Reiniciar, Cancelar tarea y Copiar el informe; la lista muestra Programas que inició Editora con el propio Editora y el bash de un terminal, desplegado hasta el sleep 600 que ejecuta, cada uno con su icono, PID, CPU, memoria y tiempo, con una barra bajo CPU y Memoria; abajo, la ventana de herramientas Terminal ejecuta sleep 600](/screenshots/docs/activity.png "Actividad con un terminal abierto: bash cuenta el sleep que inició y se despliega para mostrarlo.")

## Las cifras de arriba

Cada cifra es una tarjeta. **CPU**, **Memoria** y **Retraso del hilo de la UI**
dibujan sus últimos dos minutos junto al número, así que una subida o un pico
se ven de un vistazo; **Heap** muestra una barra de lo lleno que está.

- **CPU**: lo ocupado que está Editora, como porcentaje de un núcleo (200 %
  equivale a dos núcleos).
- **Memoria**: toda la memoria que ocupa el proceso de Editora (el heap, más el
  entorno de ejecución de Java, la canalización gráfica y las bibliotecas
  nativas).
- **Heap**: la memoria que usa el código Java de Editora, sobre el máximo que
  puede usar.
- **Retraso del hilo de la UI**: con cuánto retraso responde la interfaz de
  usuario, con el peor retraso de los últimos 10 segundos debajo. Unos pocos
  milisegundos es lo normal; un retraso que se nota aparece aquí como cientos.
  **Copiar el informe** también da el más largo desde que se abrió la pestaña.
- **Recolección de basura**: el tiempo dedicado a liberar memoria en el último
  minuto. Ver segundos aquí suele significar que el heap está casi lleno.
- **Hilos** y **Búferes**: el número de hilos, y la memoria fuera del heap (el
  índice de búsqueda se lee del disco de esta forma).

Una tarjeta se vuelve ámbar cuando su cifra merece un vistazo y roja cuando es
un problema: un retraso del hilo de la UI de 100 ms (rojo a partir de medio
segundo) en los últimos 10 segundos, un heap lleno al 85 % (rojo a partir del
95 %) o un segundo de recolección de basura en el último minuto (rojo a partir
de cinco).

## Tu atención esta semana

Cuando ya has usado el ADE, una fila de tarjetas bajo las cifras cuenta cuánta
de tu atención se llevaron sus sesiones esta semana, con el número de la semana
pasada bajo cada una:

- **Te preguntaron**: cuántas veces una sesión se detuvo para preguntarte algo:
  un permiso, una pregunta o un plan que aprobar.
- **Te esperaron**: cuánto tiempo esperaron las sesiones esas respuestas, en
  total.
- **Turnos detenidos** y **Rebobinados**: los turnos que detuviste mientras se
  ejecutaban y las veces que rebobinaste una sesión hasta un prompt anterior.
- **Sin verificar**: turnos que cambiaron código y no ejecutaron ninguna
  comprobación después.
- **Parecían atascados**: turnos que dieron vueltas en círculo.

Menos es mejor: el mismo trabajo pidiéndote menos. Los recuentos se guardan
solo en este equipo, un archivo pequeño por semana en la carpeta `attention` de
la carpeta de configuración de Editora, y no se envía nada a ningún sitio. Los
archivos de más de 26 semanas se eliminan.

## La lista

**Programas que inició Editora** muestra el propio Editora y cada programa que
ejecuta: servidores de lenguaje, adaptadores de depuración, shells del
terminal, configuraciones de ejecución, builds, agentes y vigilantes de
archivos. Cada fila muestra qué tipo de programa es y su carpeta de proyecto,
con la CPU, la memoria y cuánto tiempo lleva en marcha. Un icono indica qué
tipo de programa es cada fila, y una barra bajo CPU y Memoria muestra qué filas
cuestan más. Una fila cuenta los
programas que a su vez inició (jdtls, por ejemplo, es un script que inicia
Java); despliégala para verlos.

**Sin seguimiento de Editora** solo aparece cuando Editora tiene un proceso hijo
que no inició a través de su registro de procesos. Esos no se detienen cuando
Editora se cierra. Si uno sigue en la lista, infórmalo con **Copiar el informe**.

**En otras máquinas** muestra los programas que se ejecutan por SSH, en un
contenedor o en WSL. No tienen cifras de CPU ni de memoria.

**Trabajo en segundo plano** muestra lo que cada ventana está haciendo en
segundo plano (una búsqueda, una instalación, una lista de tareas de Gradle),
con cuánto tiempo lleva en marcha.

**Complementos** muestra cada complemento en ejecución con el número de sus
llamadas que Editora ha medido, la más lenta, el tiempo total y los fallos. Los
complementos comparten la memoria de Editora, así que solo se puede mostrar su
tiempo, no su memoria. La medición empieza cuando abres la pestaña por primera
vez.

## Actuar sobre una fila

Selecciona una fila y usa los botones de encima de la lista, su menú contextual
o la paleta de comandos:

| Acción | Comando | Funciona con |
| --- | --- | --- |
| **Detener** | `activity.stopSelected` | Un programa que inició Editora, con los programas que este inició. Los terminales, ejecuciones, builds y agentes preguntan antes, porque detenerlos puede hacer perder trabajo. |
| **Reiniciar** | `activity.restartSelected` | Un servidor de lenguaje. |
| **Cancelar tarea** | `activity.cancelSelected` | El trabajo en segundo plano que se puede cancelar. |
| **Copiar línea de comando** | `activity.copyCommandLine` | Cualquier proceso. |
| **Copiar el informe** | `activity.copyReport` | La pestaña entera, como texto para un informe de error. |

![La pregunta de Detener sobre la pestaña Actividad, con bash seleccionado: ¿Detener «bash» y los programas que inició? Se pierde todo lo que no haya guardado. Cancelar y un botón rojo Detener](/screenshots/docs/activity-stop.png "Detener sobre un terminal pregunta antes; Cancelar lo deja en marcha.")
