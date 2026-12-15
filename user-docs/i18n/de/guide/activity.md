---
title: Aktivität
description: "Der Tab „Aktivität“: was Editora gerade ausführt und was es kostet – der eigene Speicher und die eigene CPU-Last, die gestarteten Programme, Hintergrundarbeit und die Zeit der Plug-ins – und wie Sie diese stoppen, neu starten oder abbrechen."
source: f0abc598c7d3
---

**`View: Activity`** (**Ansicht: Aktivität**, im Menü **Werkzeuge** neben Doctor und in der
Befehlspalette) öffnet einen Tab, der zeigt, was Editora gerade ausführt und was jeder Teil
kostet. Ein Klick auf die Beschäftigt-Anzeige in der Statusleiste öffnet ihn ebenfalls.

Nutzen Sie ihn, wenn sich Editora langsam anfühlt, die Lüfter aufdrehen oder ein Sprachserver
zu hängen scheint: Er zeigt Ihnen, ob die Last von Editora selbst kommt, von einem Sprachserver,
der neu indiziert, von einem Build, einem Terminalprogramm oder einem Plug-in. [Doctor](/docs/doctor)
beantwortet eine andere Frage – ob Ihre Werkzeuge installiert und eingerichtet sind.

Der Tab wird alle 2 Sekunden aktualisiert, solange Sie ihn ansehen. Ist er geschlossen, liegt er
hinter einem anderen Tab oder ist sein Fenster minimiert, misst er nichts.

![Der Tab „Aktivität“: oben Karten für CPU, Speicher, Heap, Verzögerung des UI-Threads, Garbage Collection, Threads und Puffer, die ersten drei über einer Linie ihrer letzten zwei Minuten; die Schaltflächen Stoppen, Neu starten, Aufgabe abbrechen und Bericht kopieren; die Liste zeigt unter „Von Editora gestartete Programme“ Editora selbst und die bash eines Terminals, aufgeklappt bis zum darin laufenden sleep 600, jeweils mit Symbol, PID, CPU, Speicher und Zeit, mit einem Balken unter CPU und Speicher; darunter das Terminal-Panel, in dem sleep 600 läuft](/screenshots/docs/activity.png "Aktivität mit geöffnetem Terminal: bash zählt das von ihm gestartete sleep mit und lässt sich aufklappen, um es zu zeigen.")

## Die Werte oben

Jeder Wert ist eine Karte. **CPU**, **Speicher** und **Verzögerung des UI-Threads** zeichnen
neben der Zahl ihre letzten zwei Minuten, sodass ein Anstieg oder eine Spitze auf einen Blick
zu sehen ist; **Heap** zeigt als Balken, wie voll er ist.

- **CPU** – wie beschäftigt Editora ist, in Prozent eines Kerns (200 % bedeutet die Leistung
  von zwei Kernen).
- **Speicher** – der gesamte Speicher, den der Editora-Prozess hält (der Heap plus die
  Java-Laufzeitumgebung, die Grafik-Pipeline und native Bibliotheken).
- **Heap** – der Speicher, den der Java-Code von Editora belegt, im Verhältnis zum Höchstwert,
  den er belegen darf.
- **Verzögerung des UI-Threads** – wie spät die Benutzeroberfläche antwortet, darunter die
  schlimmste Verzögerung der letzten 10 Sekunden. Einige Millisekunden sind normal; eine
  spürbare Verzögerung erscheint hier als Hunderte. **Bericht kopieren** nennt zudem die
  längste seit dem Öffnen des Tabs.
- **Garbage Collection** – die Zeit, die in der letzten Minute zum Freigeben von Speicher
  aufgewendet wurde. Sekunden bedeuten hier meist, dass der Heap fast voll ist.
- **Threads** und **Puffer** – die Anzahl der Threads und der Speicher außerhalb des Heaps
  (der Suchindex wird auf diese Weise von der Festplatte gelesen).

Eine Karte wird bernsteinfarben, wenn ihr Wert einen Blick wert ist, und rot, wenn er ein Problem ist:
eine Verzögerung des UI-Threads von 100 ms (rot ab einer halben Sekunde) in den letzten
10 Sekunden, ein zu 85 % voller Heap (rot ab 95 %) oder eine Sekunde Garbage Collection in
der letzten Minute (rot ab fünf).

## Ihre Aufmerksamkeit diese Woche

Sobald Sie die ADE verwendet haben, zählt eine Reihe von Karten unter den Werten, wie viel
Ihrer Aufmerksamkeit ihre Sitzungen diese Woche beansprucht haben, mit der Zahl der letzten Woche
unter jeder:

- **Hat Sie gefragt** – wie oft eine Sitzung angehalten hat, um Sie etwas zu fragen: eine
  Berechtigung, eine Frage oder einen Plan zur Freigabe.
- **Auf Sie gewartet** – wie lange Sitzungen insgesamt auf diese Antworten gewartet haben.
- **Gestoppte Züge** und **Zurückspulen** – die Züge, die Sie während ihres Laufs gestoppt haben,
  und wie oft Sie eine Sitzung auf einen früheren Prompt zurückgespult haben.
- **Nicht überprüft** – Züge, die Code geändert und danach keine Prüfung ausgeführt haben.
- **Schien festzustecken** – Züge, die sich im Kreis gedreht haben.

Weniger ist besser: dieselbe Arbeit, die weniger von Ihnen verlangt. Die Zählungen bleiben nur auf
diesem Computer, eine kleine Datei pro Woche im Ordner `attention` des Einstellungsordners von
Editora, und nichts wird irgendwohin gesendet. Dateien, die älter als 26 Wochen sind, werden
entfernt.

## Die Liste

**Von Editora gestartete Programme** listet Editora selbst und jedes Programm auf, das es ausführt:
Sprachserver, Debug-Adapter, Terminal-Shells, Ausführungskonfigurationen, Builds, Agenten und
Dateiüberwachungen. Jede Zeile zeigt, welche Art von Programm es ist, und seinen Projektordner,
dazu CPU, Speicher und die bisherige Laufzeit. Ein Symbol zeigt, welche Art von Programm jede
Zeile ist, und ein Balken unter CPU und Speicher zeigt, welche Zeilen am meisten kosten. Eine Zeile zählt die Programme mit, die es seinerseits
gestartet hat (jdtls etwa ist ein Skript, das Java startet); klappen Sie sie auf, um sie zu sehen.

**Nicht von Editora verfolgt** erscheint nur, wenn Editora einen Kindprozess hat, den es nicht über
seine Prozessverwaltung gestartet hat. Diese werden beim Beenden von Editora nicht gestoppt.
Bleibt einer davon in der Liste, melden Sie ihn bitte mit **Bericht kopieren**.

**Auf anderen Rechnern** listet Programme auf, die über SSH, in einem Container oder in WSL laufen.
Für sie gibt es keine CPU- oder Speicherwerte.

**Hintergrundarbeit** listet, was jedes Fenster im Hintergrund tut – eine Suche, eine Installation,
eine Gradle-Aufgabenliste – und wie lange es schon läuft.

**Plug-ins** listet jedes laufende Plug-in mit der Anzahl seiner Aufrufe, die Editora gemessen hat,
dem langsamsten Aufruf, der Gesamtzeit und etwaigen Fehlschlägen. Plug-ins teilen sich den Speicher
von Editora, daher lässt sich nur ihre Zeit zeigen, nicht ihr Speicher. Die Messung beginnt, wenn
Sie den Tab zum ersten Mal öffnen.

## Mit einer Zeile arbeiten

Wählen Sie eine Zeile aus und verwenden Sie dann die Schaltflächen über der Liste, ihr Kontextmenü
oder die Befehlspalette:

| Aktion | Befehl | Gilt für |
| --- | --- | --- |
| **Stoppen** | `activity.stopSelected` | Ein von Editora gestartetes Programm, samt der Programme, die es gestartet hat. Terminals, Ausführungen, Builds und Agenten fragen vorher nach, weil beim Stoppen Arbeit verloren gehen kann. |
| **Neu starten** | `activity.restartSelected` | Einen Sprachserver. |
| **Aufgabe abbrechen** | `activity.cancelSelected` | Hintergrundarbeit, die abgebrochen werden kann. |
| **Befehlszeile kopieren** | `activity.copyCommandLine` | Jeden Prozess. |
| **Bericht kopieren** | `activity.copyReport` | Den ganzen Tab, als Text für einen Fehlerbericht. |

![Die Stopp-Abfrage über dem Tab „Aktivität“, mit ausgewählter bash: „bash“ und die davon gestarteten Programme stoppen? Alles, was dort nicht gespeichert wurde, geht verloren. Abbrechen und eine rote Schaltfläche Stoppen](/screenshots/docs/activity-stop.png "Stoppen fragt bei einem Terminal vorher nach; Abbrechen lässt es weiterlaufen.")
