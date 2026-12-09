---
title: Debug-Sitzungen & Anhängen
description: "Mehrere Sitzungen gleichzeitig, launch.json-Konfigurationen, Verbünde, Anhängen an ein laufendes oder entferntes Programm und Öffnen eines Core-Dumps."
source: 7a7b54d225fe
---

Teil von [Debuggen](/docs/debugging): Dort wird eine Sitzung gestartet, das Debug-Fenster beschrieben und jeder Debugger-Befehl aufgelistet.

Neben Starten / Fortsetzen und **Datei debuggen** auf der aktuellen Datei kann eine Sitzung
aus einer launch.json-Konfiguration, einem Verbund, einem bereits laufenden Programm,
einem entfernten Debug-Server oder einem Core-Dump starten.

## Mehrere Sitzungen

Editora kann mehrere Programme gleichzeitig debuggen, jedes in einer eigenen Sitzung: einen
Server und seinen Client oder ein Programm und einen seiner Tests. Beginnen Sie, eine
weitere Datei zu debuggen, während eine Sitzung läuft, mit F5, **Datei debuggen** oder **Test an
Cursorposition debuggen**, und Editora fragt, was zu tun ist:

- **Beide debuggen** debuggt die neue Datei in einer eigenen Sitzung, neben der
  laufenden.
- **Beenden und debuggen** stoppt die Sitzung und debuggt stattdessen die neue Datei.
- **Abbrechen** lässt alles, wie es ist.

![Die Frage Eine weitere Datei debuggen?: main.go wird gerade debuggt. shelf_test.go zusätzlich in einer eigenen Sitzung debuggen, oder main.go stoppen und stattdessen shelf_test.go debuggen? mit den Schaltflächen Beenden und debuggen, Abbrechen und Beide debuggen](/screenshots/docs/debug-both-question.png "Eine weitere Datei zu debuggen, während eine Sitzung läuft, fragt zuerst nach.")

Ist eine Sitzung angehalten, setzt F5 sie fort, statt zu fragen; starten Sie eine weitere
Datei dann also mit **Datei debuggen** oder **Test an Cursorposition debuggen**. **Beide debuggen** wird
neben einer Sitzung angeboten, die gestartet ist: Solange eine noch vorbereitet wird
(etwa ihr Build), hat die Frage nur **Beenden und debuggen** und **Abbrechen**.
Eine Datei debuggen zu wollen, die eine Sitzung bereits debuggt, startet nichts: Diese
Sitzung wird gezeigt, und die Statusleiste sagt das.

Ab zwei Sitzungen hat eine Reihe von Tabs oben im Debug-Fenster einen
Tab pro Sitzung, mit ihrer Datei (oder ihrem Test) und ihrem Zustand, etwa *main.go ·
angehalten*. Klicken Sie auf einen Tab, um diese Sitzung zu zeigen. Jede Sitzung hat ihre eigene Konsole,
Aufrufliste, Variablen und ihren eigenen [Debug-Verlauf](/docs/debugging-threads#debug-history). Die Werkzeugleiste, die
Debugger-Tasten, die Ausführungszeile, die Inline-Werte und die Hover-Anzeigen folgen der gezeigten
Sitzung. Eine Sitzung, die anhält, wird von selbst gezeigt, sodass Sie sehen, wo sie angehalten hat;
ein Halt an einem [aufzeichnenden Haltepunkt](/docs/debugging-breakpoints#recording-breakpoints) wechselt nicht.
Haltepunkte, Stummschalten, Ausnahme-Haltepunkte und hexadezimale Werte gelten für jede
Sitzung.

![Das Debug-Fenster mit zwei Go-Sitzungen: die Tabs main.go · angehalten und TestCheckoutTotals · angehalten über der Werkzeugleiste, Alle stoppen rechts, und die Sitzung des Tests gezeigt, angehalten in Zeile 8 von shelf_test.go mit lines und total unter Variablen](/screenshots/docs/debug-sessions.png "Ein Programm und einer seiner Tests, jedes in einer eigenen Sitzung.")

**Stoppen** stoppt die gezeigte Sitzung. **Alle stoppen**, rechts neben den Tabs, solange
zwei oder mehr Sitzungen laufen, beendet sie alle; es steht auch im Menü **Ausführen** und in
der Befehlspalette als **Debuggen: Alle Sitzungen stoppen** (`debug.stopAll`). Eine Sitzung, die
endet, behält ihren Tab und ihre Ausgabe, markiert als *beendet*, bis Sie den Tab mit
seinem × schließen oder mit **Debuggen: Beendete Sitzung schließen** (`debug.closeEndedSession`), während
sie gezeigt wird. **Debuggen: Debug-Sitzung wechseln…** (`debug.switchSession`) wählt die
zu zeigende Sitzung per Tastatur. Ein Fenster behält bis zu acht Sitzungen: Darüber hinaus
nimmt eine neue den Platz der ältesten beendeten ein.

Eine [launch.json-Konfiguration](#launchjson-configurations), die gestartet wird, während eine
Sitzung läuft, wird daneben debuggt, wie in VS Code, ohne Nachfrage. Ein
[Verbund](#compounds) startet mehrere Programme zusammen, und die
[Unterprozesse](/docs/python#debugging) eines Python-Programms bekommen eigene Sitzungen.

## launch.json-Konfigurationen

**Debuggen: Konfiguration starten…** (`debug.startConfiguration`, unter **Ausführen ▸ Starten
und Anhängen**) listet die Konfigurationen der `.vscode/launch.json` des Projekts oder
der nächsten über der aktiven Datei sowie ihre [Verbünde](#compounds) auf und
startet die gewählte so, wie VS Code es täte. Eine Konfiguration, die gestartet wird, während eine
Sitzung läuft, wird daneben in einer eigenen Sitzung debuggt
([Mehrere Sitzungen](#several-sessions)). Tippen Sie, um die Liste zu filtern; die zuletzt gestartete Konfiguration steht
zuoberst. Gibt es keine `launch.json`, sagt das die Statusleiste.

| `type` | Debugger |
| --- | --- |
| `lldb`, `codelldb` | CodeLLDB, für Rust, C oder C++. Sein Feld `cargo` führt zuerst Cargo aus und debuggt das Programm, das Cargo gebaut hat |
| `gdb` | der eigene Debug-Adapter-Modus von GDB (ab GDB 14); hängt sich über `pid` an |
| `cppdbg` | GDB, oder CodeLLDB, wenn `MIMode` gleich `lldb` ist; hängt sich über `processId` an |
| `go` | Delve, mit `exec` für ein Programm, das Sie selbst gebaut haben; `"mode": "remote"` mit einem `port` hängt sich an ein Headless-Delve an ([An ein entferntes Go-Programm anhängen](#attach-to-a-remote-go-program)) |
| `debugpy`, `python` | debugpy; ein Anhängen verbindet sich mit seiner `connect`-Adresse |
| `node`, `pwa-node` | vscode-js-debug; ein Anhängen verbindet sich mit seinen `address` und `port` |
| `java` | der Java-Debugger: `mainClass`, `projectName`, `args`, `vmArgs`, `cwd` und `env`; er kann sich nicht anhängen (verwenden Sie [Debuggen: An laufendes Programm anhängen…](/docs/debugging#commands-and-menus)) |
| `coreclr` | netcoredbg, wobei `program` die gebaute Assembly ist; hängt sich über `processId` an |
| `rdbg` | rdbg, mit `useBundler` für `bundle exec`; ein Anhängen verbindet sich mit einem lokalen `debugPort` |
| `php` | PHP Debug; ohne `program` wartet es auf Xdebug |
| `bashdb` | Bash Debug, das ein Skript unter bashdb startet; es kann sich nicht anhängen |
| `lua-local` | [Local Lua Debugger](/docs/lua#debugging), der sein `program` (`lua` und `file`) mit seinen `args` startet; er kann sich nicht anhängen |
| `PowerShell` | [PowerShell Editor Services](/docs/powershell#debugging), das ein `script` (eine Datei oder einen Befehl) mit seinen `args` startet; es kann sich nicht anhängen |
| `chrome`, `msedge`, `pwa-chrome`, `pwa-msedge` | vscode-js-debug, das einen [Browser](/docs/javascript-typescript#debugging-in-a-browser) steuert: Ein Start braucht eine `url` oder eine `file`; ein Anhängen verbindet sich mit seinem `port` |
| `firefox` | vscode-firefox-debug, das [Firefox](/docs/javascript-typescript#debugging-in-a-browser) steuert, gestartet oder angehängt |
| `mix_task` | [ElixirLS](/docs/elixir#debugging), das eine Mix-`task` mit ihren `taskArgs` ausführt; es kann sich nicht anhängen |

Ein [eigener Debug-Adapter](/docs/debugging-adapters#debug-adapters-of-your-own) wird ebenfalls über seinen
`type` verwendet. Jeder andere Typ, etwa `dotnet` von C# Dev Kit oder `dart` der
Dart-Erweiterung, wird mit einer Meldung abgelehnt; Dart und Flutter starten stattdessen über
[Starten / Fortsetzen](/docs/dart#debugging).

Die Datei wird so gelesen, wie VS Code sie liest: Kommentare und abschließende Kommas sind erlaubt,
und die Teile `linux`, `osx` und `windows` einer Konfiguration gelten auf dem jeweiligen System,
mit dem Rest zusammengeführt (ein `env` in beiden hat die Variablen beider). Eine
`envFile` (`.env`-Syntax) wird beim Start der Sitzung gelesen, nach der
`preLaunchTask`, und ihre Variablen werden zu `env` hinzugefügt, das Vorrang hat, wo beide
dieselbe nennen, egal welcher Debugger die Konfiguration ausführt. Eine `attach`-Konfiguration
für Python oder Node.js wird so gesendet, wie sie geschrieben ist, daher gelten ihre
`pathMappings`, `localRoot`/`remoteRoot`, `justMyCode` oder `skipFiles`.

- **Variablen:** `${workspaceFolder}`, `${file}` und der Rest der Familie `${file…}`,
  `${relativeFile}`, `${lineNumber}`, `${selectedText}`, `${env:NAME}`,
  `${userHome}` und `${pathSeparator}` werden ausgefüllt. `${input:id}` fragt einmal pro Start
  nach seinem Wert, als Auswahlliste (`pickString`) oder als Eingabeaufforderung
  (`promptString`), bevor irgendetwas läuft. `${command:…}` und `${config:…}` nennen
  eigene Befehle und Einstellungen von VS Code, daher werden sie mit einer Meldung abgelehnt.
- **`preLaunchTask`:** Eine Aufgabe der `.vscode/tasks.json`, die ein `shell`- oder
  `process`-Befehl ist, läuft zuerst, in der Debug-Konsole, nachdem Editora die bearbeiteten Dateien
  des Ordners gespeichert hat. Der Befehl ist eigener Code des Ordners, daher bittet er Sie in einem Ordner,
  dem Sie nicht vertraut haben, zuerst, [dem Ordner zu vertrauen](/docs/trusted-folders), und nennt
  den Befehl; lehnen Sie ab, läuft nichts. **Neu starten** führt die Aufgabe erneut aus. Sie läuft in dem
  Ordner, den ihr `options.cwd` nennt, mit ihrem `options.env`, und nach einem `${input:…}`,
  das sie verwendet, wird ebenfalls gefragt. Jede andere Art von Aufgabe oder eine mit `dependsOn`
  wird nicht ausgeführt: Die Statusleiste sagt, dass Sie sie zuerst selbst ausführen sollen. Ebenso wenig eine
  Hintergrundaufgabe (`isBackground`, ein Watcher oder ein Server), die nie endet:
  Starten Sie sie selbst, dann die Sitzung.
- **`postDebugTask`:** Eine Aufgabe der `tasks.json` derselben Arten, die läuft,
  wenn die Sitzung endet, in der Debug-Konsole nach der Ausgabe des Programms.
  **Neu starten** führt sie vor der `preLaunchTask` und dem neuen Start aus, wie VS Code
  es tut, und startet auch dann neu, wenn die Aufgabe fehlschlägt.
- **`serverReadyAction`:** Editora beobachtet die Ausgabe des Programms auf die
  Adresse des Servers, und beim ersten Mal, dass es sie sieht, öffnet es die Adresse oder
  debuggt sie:

  ```json
  {
    "name": "Server", "type": "node", "request": "launch",
    "program": "${workspaceFolder}/server.js",
    "serverReadyAction": { "action": "debugWithChrome", "killOnServerStop": true }
  }
  ```

  - `pattern`: ein regulärer Ausdruck, der in jeder Ausgabezeile gesucht wird, ohne
    Rücksicht auf Groß- und Kleinschreibung und ohne Farbcodes. Er lautet `listening on.* (https?://\S+|[0-9]+)`,
    wenn Sie ihn weglassen, was auf „listening on port 3000“ und
    „Now listening on: https://localhost:5001“ passt.
  - `uriFormat`: die Adresse, gebildet aus dem, was die erste Gruppe des Musters erfasst hat,
    wobei `%s` dafür steht. Eine Portnummer ergibt `http://localhost:%s` und
    eine Adresse sich selbst. Ein Muster ohne Gruppe verwendet `uriFormat` unverändert.
  - `action`: `openExternally` (die Voreinstellung) öffnet die Adresse in Ihrem
    Browser. `debugWithChrome` und `debugWithEdge` öffnen sie in Chrome oder Edge
    im Debugger, in einer Sitzung neben der des Servers, mit `webRoot`
    (dem Arbeitsbereichsordner, wenn Sie nichts anderes festlegen) für die Skripte der Seite.
    `startDebugging` startet eine andere Konfiguration: die mit dem Namen `name` oder
    die als `config` angegebene.
  - `killOnServerStop`: Endet die Sitzung des Servers, stoppt auch die Sitzung, die die
    Adresse gestartet hat.

  Die Debug-Konsole sagt, was mit der Adresse getan wurde. Die Ausgabe des Programms
  wird nur in der Debug-Konsole beobachtet: Ein Programm, das Sie in einem Terminal-Tab ausführen
  ([Programmeingabe](/docs/debugging#program-input-in-the-debug-console)), wird nicht beobachtet.

## Verbünde

Ein Verbund startet mehrere Konfigurationen zusammen, jede in einer eigenen
Sitzung ([Mehrere Sitzungen](#several-sessions)), in der Reihenfolge, in der er sie auflistet: etwa einen
Server und seinen Client. Er kommt aus der `.vscode/launch.json` des Projekts
oder aus den eigenen gespeicherten Ausführungskonfigurationen des Projekts.

Ein **launch.json-Verbund** ist ein Eintrag in `compounds`, gelesen wie VS Code ihn liest.
**Debuggen: Konfiguration starten…** listet ihn neben den Konfigurationen auf, als
*Verbund · 2 Konfigurationen*:

```json
{
  "version": "0.2.0",
  "configurations": [
    { "name": "Server", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/server.py" },
    { "name": "Client", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/client.py" }
  ],
  "compounds": [
    { "name": "Server and client", "configurations": ["Server", "Client"], "stopAll": true }
  ]
}
```

- `configurations`: die Konfigurationen, die er startet, nach Namen.
- `preLaunchTask`: eine Aufgabe, die einmal läuft, vor allen. Die eigene
  `preLaunchTask` jeder Konfiguration läuft weiterhin vor dieser Konfiguration.
- `stopAll`: Wird eine Sitzung des Verbunds gestoppt, werden alle gestoppt.

Nach einem `${input:…}`, das mehrere seiner Konfigurationen verwenden, wird einmal gefragt. Nennt ein
Verbund eine Konfiguration, die nicht in der Datei steht, startet nichts, und die
Statusleiste nennt die fehlende.

Ein **Verbund aus Ausführungskonfigurationen** debuggt die gespeicherten
[Ausführungskonfigurationen](/docs/run-debug#run-configurations) des Projekts zusammen. **Debuggen: Verbünde
bearbeiten…** (`debug.editCompounds`, unter **Ausführen ▸ Starten und Anhängen**) öffnet das
Fenster **Verbünde**: links die Verbünde des Projekts und, für den
ausgewählten, sein **Name**, die anzuhakenden **Gemeinsam zu debuggende Ausführungskonfigurationen**
und **Wird eine gestoppt, werden alle gestoppt**. **Hinzufügen** (`debug.addCompound`) legt einen Verbund an, **Entfernen**
löscht ihn, und **Debuggen** startet ihn. Jede Änderung wird sofort gespeichert, mit
dem Projekt. Die angehakten Konfigurationen starten in der Reihenfolge, in der die Ausführungskonfigurationen
aufgelistet sind, jede so debuggt, wie **Eine gespeicherte Ausführungskonfiguration
debuggen** sie debuggt, daher muss jede von einer Art sein, die sich debuggen lässt (siehe
[Was eine Konfiguration starten kann](/docs/run-debug#what-a-configuration-can-launch)).

![Das Fenster Verbünde: links ein Verbund namens Server and worker; rechts sein Name, die Liste Gemeinsam zu debuggende Ausführungskonfigurationen mit API server und Restock worker angehakt und Web client und Price check nicht, Wird eine gestoppt, werden alle gestoppt angehakt, und die Schaltflächen Hinzufügen, Entfernen, Debuggen und Schließen](/screenshots/docs/debug-compounds.png "Ein Verbund aus zwei gespeicherten Ausführungskonfigurationen, angelegt in Debuggen: Verbünde bearbeiten….")

**Debuggen: Verbund starten…** (`debug.startCompound`, unter **Ausführen ▸ Starten und Anhängen**) listet
beide Arten auf, die des Projekts zuerst. Tippen Sie, um zu filtern; **Neuer Verbund…**, ganz unten in
der Liste, öffnet das Fenster Verbünde mit einem neuen.

Die Sitzungen eines Verbunds bauen gleichzeitig. Stoppt der Verbund
alle, stoppt **Stoppen** in einer beliebigen seiner Sitzungen jede, die noch läuft.
**Alle stoppen** stoppt jede Sitzung, ob Verbund oder nicht, und ein Programm, das von
selbst endet, beendet nur seine eigene Sitzung.

## An Prozess anhängen

**Debuggen: An Prozess anhängen…** (`debug.attachToProcess`, unter **Ausführen ▸ Starten und
Anhängen**) listet die Java-, Node.js-, Python-, Go-, Rust-, C- und C++-Programme auf,
die auf diesem Rechner unter Ihrem Benutzer laufen, sodass Sie sich an eines anhängen können, ohne seine Adresse zu tippen.
Es ist auch die letzte Zeile, *Ein Programm auf diesem Rechner…*, der
[Anhängen-Liste](/docs/java#starting-a-java-session), die eine Java-Datei zeigt, sobald sich das Projekt
schon einmal angehängt hat. Tippen Sie, um die Liste zu filtern. Programme, die auf einen
Debugger warten, stehen zuerst:

- eine **JVM**, die mit dem JDWP-Agenten als Server auf einem festen Port gestartet wurde, etwa
  `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005` (oder
  `-Xrunjdwp:…`). An eine JVM, die mit `server=n` oder `address=0` gestartet wurde, kann man sich nicht
  anhängen;
- ein **Node.js**, das mit `--inspect`, `--inspect-brk` oder `--inspect-wait` gestartet wurde
  (Port 9229, sofern es keinen anderen nennt);
- ein **Python**-Programm, das unter debugpy gestartet wurde, mit
  `python -m debugpy --listen 5678 app.py`;
- jedes **Go**-Programm, unter Linux und macOS. Delve hängt sich über seine Prozess-ID
  an, daher braucht es kein Flag; Editora erkennt ein Go-Programm, indem es seine
  ausführbare Datei liest;
- ein **Rust**-, **C**- oder **C++**-Programm, das mit Debug-Informationen gebaut wurde, unter
  Linux. CodeLLDB hängt sich über seine Prozess-ID an. Editora unterscheidet ein Rust-Programm
  von einem C- oder C++-Programm, das als *Nativ (C, C++)* aufgeführt wird, indem es seine
  ausführbare Datei liest. Ein Programm, das ohne Debug-Informationen gebaut wurde, wird nicht aufgeführt.

Jede Zeile nennt die Hauptklasse, das JAR, das Skript oder das Programm und die Prozess-ID, und
darunter die Art des Programms und wo es wartet, etwa *Java · wartet auf
localhost:5005*, *Go · Delve hängt sich über die Prozess-ID an* oder *Nativ (C, C++) ·
CodeLLDB hängt sich über die Prozess-ID an*. Ein Programm dieser Arten, das ohne Debuggen gestartet wurde, wird
ebenfalls aufgeführt, mit dem, womit es stattdessen zu starten ist: *nicht zum Debuggen gestartet
(starten mit --inspect)*. Eine solche Zeile zu wählen, sagt dasselbe in der Statusleiste
und hängt nichts an. Läuft keines dieser Programme, sagt die Liste das.

![Die Liste An Prozess anhängen über Main.java: com.example.inventory.InventoryServer (PID 11), Java · wartet auf localhost:5005; server.js (PID 13), Node.js · wartet auf localhost:9229; worker.py (PID 15), Python · wartet auf localhost:5678; dann com.example.inventory.ReportJob (PID 12) und watch.js (PID 14), nicht zum Debuggen gestartet, jeweils mit dem, womit sie zu starten sind](/screenshots/docs/debug-attach-to-process.png "An Prozess anhängen: Programme, die auf einen Debugger warten, stehen zuerst, dann die ohne Debuggen gestarteten.")

Ein wartendes Programm zu wählen, hängt den passenden Debugger daran an und öffnet das
Debug-Fenster. **Stoppen** trennt die Verbindung: Das Programm läuft weiter, und Sie können sich
erneut anhängen.

- **Java** hängt sich so an, wie es [An laufendes Programm anhängen](/docs/java#starting-a-java-session)
  tut, über eine Java-Datei des Projekts des Programms: den aktiven Tab, wenn er
  eine ist, sonst den ersten offenen Java-Tab. Ist keine Java-Datei offen, bittet die
  Statusleiste Sie, eine zu öffnen, da der Debugger die Klassen des Programms über
  sie findet. Die Adresse wird der Anhängen-Liste des Projekts hinzugefügt, sodass
  **Debuggen: Erneut anhängen** zu ihr zurückkehrt.
- **Node.js** hängt sich über vscode-js-debug an, wie es
  [An ein laufendes Programm anhängen](/docs/javascript-typescript#debugging) tut.
- **Python** verbindet sich mit dem debugpy im Programm, daher braucht Editora
  kein eigenes debugpy. An ein Programm, das nur auf einer anderen Netzwerkadresse dieses
  Rechners wartet, nicht auf `localhost`, kann man sich noch nicht anhängen.
- **Go** hängt [Delve](/docs/go#debugging) an den Prozess an, mit den Haltepunkten
  der Go-Dateien des Projekts. Unter Linux darf sich ein Debugger an ein Programm, das er
  nicht gestartet hat, nur anhängen, wenn `kernel.yama.ptrace_scope` gleich 0 ist, was viele
  Distributionen nicht zur Voreinstellung machen; `sudo sysctl kernel.yama.ptrace_scope=0`
  setzt das bis zum nächsten Neustart. Nicht unter Windows.
- **Rust, C und C++** hängen [CodeLLDB](/docs/rust#debugging) über seine
  Prozess-ID an den Prozess an. Dieselbe Einstellung `ptrace_scope` gilt. Ein macOS-Programm hält seine Debug-Informationen
  außerhalb der ausführbaren Datei, daher wird es dort nicht aufgeführt.

## An ein entferntes Programm anhängen

**Debuggen: An entferntes Programm anhängen…** (`debug.attachRemote`, ebenfalls unter **Ausführen ▸
Starten und Anhängen**) debuggt ein C-, C++- oder Rust-Programm, das auf einem anderen
Rechner, in einem Container oder auf einem Board unter einem Debug-Server läuft: Starten Sie es dort
mit `gdbserver :2345 ./app` (oder `lldb-server gdbserver :2345 ./app`). Editora
fragt nach der Adresse des Servers, etwa `board:2345` (ein Port allein bedeutet diesen
Rechner), dann nach dem Programm hier: demselben Build, mit seinen Debug-Symbolen,
damit der Debugger seine Funktionen und Quellzeilen kennt. Zuletzt, wenn das Programm
dort drüben in einem anderen Ordner gebaut wurde, etwa `/build/app` in einem Container,
geben Sie diesen Ordner an, und lassen Sie das Feld leer, wenn die Pfade gleich sind: Der Debugger
ordnet ihn dann Ihrem Projekt (oder dem Ordner des Programms) zu, sodass Ihre Haltepunkte
greifen und jeder Halt die Datei hier öffnet. Die Antworten werden beim nächsten Mal
wieder angeboten.

C und C++ hängen sich mit dem Debugger an, der für sie unter **Einstellungen →
Debuggen** gewählt ist (CodeLLDB oder GDB); Rust mit CodeLLDB. Der Server hält das
Programm vor seiner ersten Anweisung fest: Editora lässt es bis zu Ihren
Haltepunkten weiterlaufen, statt diesen Halt zu zeigen. **Stoppen** beendet das Programm und
mit ihm den Server.

Eine [launch.json](#launchjson-configurations)-Konfiguration `cppdbg` mit
`miDebuggerServerAddress` oder ein `gdb`-Anhängen mit einem `target` hängt sich
genauso an, wie in VS Code. Ihr `sourceFileMap` ordnet die Ordner zu, mit GDB wie mit
CodeLLDB (eine `lldb`-Konfiguration hat das eigene `sourceMap` von CodeLLDB):

```json
"sourceFileMap": { "/build/app": "${workspaceFolder}" }
```

## An ein entferntes Go-Programm anhängen

**Debuggen: An entferntes Delve anhängen…** (`debug.attachRemoteGo`, ebenfalls unter **Ausführen ▸
Starten und Anhängen**) debuggt ein Go-Programm, das unter dem Headless-Server von Delve
auf einem anderen Rechner, in einem Container oder auf diesem läuft. Starten Sie es dort mit:

```sh
dlv debug --headless --listen=:2345 --accept-multiclient ./cmd/app
```

`dlv exec --headless … ./app` führt eine Binärdatei aus, die Sie gebaut haben (mit
`-gcflags="all=-N -l"` für die beste schrittweise Ausführung), und
`dlv attach --headless … <pid>` übernimmt ein Programm, das bereits läuft. Editora fragt nach der
Adresse des Servers, etwa `box:2345` (ein Port allein bedeutet diesen Rechner). Wurde das
Programm dort drüben aus einem anderen Ordner gebaut, etwa `/app` in einem
Container, geben Sie als Nächstes diesen Ordner an, und lassen Sie das Feld leer, wenn die Pfade
gleich sind: Delve ordnet dann die Dateien Ihres Projekts diesem Ordner zu und umgekehrt, sodass Ihre
Haltepunkte greifen und jeder Halt die Datei hier öffnet. Beide Antworten werden
beim nächsten Mal wieder angeboten. Editora braucht dafür kein eigenes Delve: Es spricht mit
dem Server.

Delve lässt das Programm warten, bis Sie sich anhängen; dann läuft es bis zu Ihren
Haltepunkten weiter. **Stoppen** nimmt Ihre Haltepunkte heraus, lässt das Programm weiterlaufen und
trennt die Verbindung. Mit `--accept-multiclient` bleibt der Server bestehen, sodass Sie sich später
erneut anhängen können; ohne endet der Server, wenn Sie stoppen, und beendet ein Programm, das er
gestartet hat (`dlv debug`, `dlv exec`), mit sich.

Eine [launch.json](#launchjson-configurations)-Konfiguration `go` mit
`"mode": "remote"`, einem `port` und, wenn es nicht dieser Rechner ist, einem `host`
hängt sich genauso an, wie in VS Code; ihr `substitutePath` ordnet die Ordner zu:

```json
{
  "name": "Container",
  "type": "go",
  "request": "attach",
  "mode": "remote",
  "host": "127.0.0.1",
  "port": 2345,
  "substitutePath": [{ "from": "${workspaceFolder}", "to": "/app" }]
}
```

## Einen Core-Dump öffnen

**Debuggen: Core-Dump öffnen…** (`debug.openCoreDump`, ebenfalls unter **Ausführen ▸ Starten und
Anhängen**) öffnet die Core-Datei, die ein abgestürztes **Go**-, **C**-, **C++**- oder **Rust**-Programm
hinterlassen hat, oder eine mit `gcore` erstellte, wie GoLand und CLion es tun. Wählen Sie
die Core-Datei; unter Linux ist das Programm, dessen Speicher sie ist, im Core
genannt, sodass Editora es findet. Andernfalls, oder wenn das Programm seitdem verschoben wurde,
fragt Editora auch nach dem Programm. Ein Go-Core öffnet sich in [Delve](/docs/go#debugging),
die anderen in [CodeLLDB](/docs/rust#debugging).

Die Sitzung öffnet sich angehalten dort, wo das Programm abgestürzt ist, mit dem Signal in der
Zustandszeile des Debug-Fensters, etwa *Core-Dump: SIGSEGV…*. Der Halt zeigt den
ersten Frame im eigenen Code des Programms, nicht den Frame der Laufzeit oder der C-Bibliothek,
der das Signal ausgelöst hat, sodass die als Absturz gezeichnete Zeile Ihre Zeile ist. Jeder
Thread ist mit seiner Aufrufliste und seinen Variablen da, und
[Auswerten](/docs/debugging-values#evaluating-expressions), [Überwachungen](/docs/debugging-values#watches), die
[Threads-Ansicht](/docs/debugging-threads#threads-view) und [Thread-Dump](/docs/debugging-threads#thread-dump) funktionieren wie an jedem
Halt.

Ein Core ist der Speicher eines beendeten Programms, daher kann er nicht laufen: Fortsetzen,
die Schritte, Bis zum Cursor ausführen, Zu Zeile springen, Frame neu starten und Thread fortsetzen sind
deaktiviert, und ihre Tooltips und die Befehlspalette sagen, warum. Eine
[launch.json-Konfiguration](#launchjson-configurations), die einen Core öffnet, etwa
`"mode": "core"` von Delve, wird genauso behandelt.
