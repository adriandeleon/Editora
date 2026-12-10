---
title: Vertrauenswürdige Ordner
description: "Was Editora fragt, bevor es den eigenen Code eines Ordners ausführt: Builds, Sprachserver, die den Build eines Projekts laden, und Schemas, die es herunterlädt."
source: e7f7f8f6cd7e
---

Teil von [Projekte, Fenster & Dateien](/docs/workspace).

Das Öffnen eines Ordners führt keinen Code aus, der mit ihm kam. Mehrere Funktionen würden das tun, daher
wartet jede, bis Sie dem Ordner vertrauen. Das Vertrauen ist eine einzige Liste, die alle gemeinsam nutzen:

| Einem Ordner zu vertrauen erlaubt… | Bis dahin |
| --- | --- |
| Einen [Maven- oder Gradle-Build](#builds) auszuführen (mit Wrapper oder ohne), einschließlich des Builds vor Ausführen und Debuggen | Der erste Build fragt; eine Ablehnung führt keinen Build aus |
| Die [eingecheckten Einstellungen](/docs/workspace#settings-a-project-can-commit) des Projekts (`.editora/settings.json`) anzuwenden, einschließlich Sprachserver-Befehlen, Build-Befehlen und Debugger-Pfaden | Ihre eigenen Einstellungen gelten |
| Sprachservern, [den Build des Projekts](/docs/lsp#servers-that-load-a-projects-build) oder seine eigenen Pakete zu laden (Java, Kotlin, Groovy, Scala, Rust, Ruby, C#, Clojure, Dart, Elixir, Astro, Terraform, PHP) | Java startet ohne seinen Maven- oder Gradle-Build; die anderen warten |
| Dem [Maven-Server für `pom.xml`](/docs/xml#pomxml-and-the-maven-server), Eltern, Plug-ins und Repositorys aufzulösen | Die pom wird mit dem einfachen XML-Server bearbeitet |
| Dem XML-Server, die Schemas herunterzuladen, die eine Datei nennt (mit *Schemas herunterladen* auf *Nur in vertrauenswürdigen Ordnern*) | Es werden keine Schemas abgerufen |
| [ESLint](/docs/javascript-typescript#eslint), die Konfiguration und die Plug-ins des Projekts zu laden, und Prettier oder Biome, zu formatieren | ESLint meldet einmal, dass es nicht läuft; der Formatierer *Automatisch* verwendet den TypeScript-Server, und eine ausdrückliche Wahl von Prettier oder Biome meldet, dass sie Vertrauen braucht |
| Die [Antwort-Handler](/docs/http-client-scripts#response-handlers) einer `.http`-Datei auszuführen und [Geheimnisse](/docs/http-client#secrets-and-trusted-folders) aus der Umgebung oder `.env` zu lesen | Editora fragt vor der ersten Ausführung |
| Gits [automatischen Hintergrund-Fetch](/docs/git) auszuführen (auch nachdem Sie dort selbst fetchen, pullen oder pushen) | Kein Hintergrund-Fetch |
| Python, die eigene [virtuelle Umgebung](/docs/python#the-python-interpreter) des Ordners (`.venv`, `venv`, …) für Pyright, die Statusleiste, Doctor und die Formatierung zu verwenden: deren `python` ist, was auch immer der Ordner mitliefert | Ihre Einstellung oder das Python aus `PATH`; der Tooltip des Statuselements sagt, dass die Umgebung des Ordners auf Vertrauen wartet. Ein Interpreter, den Sie selbst wählen, wird in jedem Fall verwendet |

Eines liegt bewusst außerhalb davon: [Go](/docs/go)-Builds und `gopls` laufen
ohne Vertrauen, weil Gos eigene Werkzeuge für einen Build niemals den Code eines Moduls ausführen.
Gits [Filtertreiber](/docs/git#what-runs-automatically), die die eigene
`.git/config` eines Repositorys definiert (`git clone` kopiert nie einen, aber ein
entpacktes Archiv kann einen mitbringen), werden in Editoras Git-Lesevorgängen im Hintergrund geleert,
bis Sie dem Ordner vertrauen; Ihre eigenen, etwa Git LFS, laufen wie gewohnt.

Ein MCP-Client kann einem Ordner nicht für Sie vertrauen: Jeder Vertrauensbefehl wird
[Agenten verweigert](/docs/mcp#plugins-and-trust).

## Builds

Ein Maven- oder Gradle-Build führt Code aus, der im Repository liegt statt auf
Ihrem Rechner: einen mitgelieferten Wrapper (`./mvnw`, `./gradlew`), die Plug-ins und
Erweiterungen der pom, die Dateien unter `.mvn/`, jedes Gradle-Build-Skript. Ein Repository,
das Sie nur geklont und geöffnet haben, könnte beim ersten Build seinen eigenen Code ausführen,
mit Ihren Rechten, ob es einen Wrapper mitliefert oder nicht.

Editora fragt zuerst. Der **erste Build jeder Art** in einem Ordner, dem es nicht
ausdrücklich vertrauen soll, zeigt, was laufen würde, und wartet: den Wrapper, die
Plug-in-Koordinaten der pom, die Dateien in `.mvn/`, die Gradle-Skripte und eine
Überschreibung des Build-Befehls in `.editora/project.json`. Das Vertrauen wird für den
Ordner gespeichert, der den Wrapper mitliefert, sonst für das geöffnete Projekt, und **von
Unterordnern geerbt**, sodass ein Repository mit mehreren Modulen einmal fragt und ein Modul nie
stillschweigend ein Skript eine Ebene höher abdeckt. Die Vorgabe ist immer „nicht vertrauenswürdig“,
auch wenn die Vertrauensdatei nicht gelesen werden kann. Dieselbe Frage steht vor
Gradles *Alle Aufgaben laden…*, dem Build vor Ausführen und Debuggen und Mavens
Klassenpfad-Rückfall.

![Der Dialog Im Ordner java bauen?: Ein Build in diesem Ordner führt Code aus, den der Ordner selbst mitbringt, die pom.xml-Plug-ins, die er ausführen würde, nach Koordinaten aufgelistet, eine Warnung, dass ein Build Ihre Dateien lesen, ändern oder löschen kann, der Pfad des Ordners und die Schaltflächen Abbrechen und Ordner vertrauen und ausführen](/screenshots/docs/trust-folder.png "Vor dem ersten Build in einem Ordner listet Editora auf, was laufen würde, und fragt.")

Ablehnen heißt, dass überhaupt **kein Build** läuft. Editora weicht nicht auf das
`mvn` oder `gradle` in Ihrem `PATH` aus, weil das nicht sicherer wäre: Eine bösartige `pom.xml` oder
`build.gradle` führt auch über diese Code aus, da Build-Plug-ins und Gradle-Skripte
im selben Prozess laufen.

Nur Maven- und Gradle-Builds fragen. Jedes andere Build-Werkzeug (npm, Cargo, Go) startet
Ihre eigene Toolchain, und Ausführen und Debuggen rufen immer einen Interpreter aus `PATH` auf, daher
fragt keines von ihnen nach. Auch die anderen geschützten Funktionen in der Tabelle oben fragen
nicht: Jede bietet **Ordner vertrauen** an, wo sie greift.

## Sprachserver und Schemas

Dasselbe Vertrauen gilt für Sprachserver, die den Build eines Projekts ausführen, um es zu laden:
In einem nicht vertrauenswürdigen Ordner startet Javas jdtls ohne seinen Maven- oder Gradle-Build,
und die Server für Kotlin, Scala, Rust, Ruby, C# und Clojure warten. Siehe
[Server, die den Build eines Projekts laden](/docs/lsp#servers-that-load-a-projects-build).

Es gilt auch für zwei XML-Funktionen. Der
[Maven-Server für `pom.xml`](/docs/xml#pomxml-and-the-maven-server) löst die
Eltern, Plug-ins und Repositorys auf, die eine pom nennt, und kann deren Code ausführen, daher wird eine
`pom.xml` in einem nicht vertrauenswürdigen Ordner mit dem einfachen XML-Server bearbeitet, bis Sie
ihm vertrauen. Steht [Schemas herunterladen](/docs/xml#xml-settings) auf *Nur in
vertrauenswürdigen Ordnern*, lädt der XML-Server die Schemas, die eine Datei nennt, nur in einem
vertrauenswürdigen Ordner herunter. In jedem dieser Fälle bietet die Datei **Ordner vertrauen** an, und
**Arbeitsbereich: Diesem Ordner vertrauen** in der Palette vertraut dem Ordner der aktiven Datei:
dem geöffneten Projekt, wenn die Datei darin liegt, sonst dem eigenen Maven-Projekt einer pom. Der Befehl
fragt zuerst, mit Abbrechen als Vorgabe, und deckt auch Builds ab. Das Widerrufen des Vertrauens
schaltet sie wieder aus.

Prüfen oder widerrufen Sie das Vertrauen unter **Einstellungen → Erweitert → Vertrauenswürdige Ordner**, mit der
Schaltfläche **Widerrufen** in der Kopfzeile des Maven- oder Gradle-Fensters (die
*Vertraut* oder *Noch nicht vertraut* anzeigt) oder aus der Palette mit
`workspace.manageTrust` und `workspace.revokeTrust`. Wenn Sie einem Ordner das Vertrauen entziehen, der
noch von einem vertrauenswürdigen übergeordneten Ordner abgedeckt ist, sagt Ihnen Editora das, statt einen Widerruf zu melden,
den der übergeordnete Ordner aufheben würde. **Alle entfernen** in der Liste fragt zuerst und nennt, wie viele
Ordner ihr Vertrauen verlieren.

Einem Ordner auf einem [Remote-Host](/docs/remote) wird eigenständig vertraut: `/srv/app`
auf einem Server zu vertrauen, vertraut keinem lokalen `/srv/app`, und umgekehrt.
