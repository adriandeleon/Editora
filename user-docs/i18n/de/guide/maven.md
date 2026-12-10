---
title: Maven
description: "Das Maven-Werkzeugfenster: was der Baum liest, Profile, Module, jedes Plug-in-Ziel, das Build-Menü und die Ausgabekonsole, neue Maven-Projekte und das Aktualisieren von Versionen."
source: 44eb6b318416
---

Teil von [Build-Werkzeuge](/docs/build-tools).

![Das Maven-Werkzeugfenster neben einer geöffneten pom.xml: eine Symbolleiste, die als Vertraut markierte Build-Wurzel, ein Suchfeld, die Lifecycle-Phasen von clean bis deploy und die Profile des Projekts](/screenshots/docs/maven.png "Das Maven-Werkzeugfenster listet die Lifecycle-Phasen und die Profile auf, die das POM deklariert.")

## Was der Baum liest

Der Baum wird aus der nächstgelegenen `pom.xml` gebaut, **zusammengeführt mit der `<parent>`-Kette,
die daneben auf der Festplatte liegt**. Ihr wird über `<relativePath>` gefolgt (Mavens
Standard `../pom.xml`), solange die Datei im geöffneten Projekt liegt und ihre
Koordinaten die sind, die das Kind nennt. Im üblichen Aufbau mit mehreren Modulen werden
Profile, Plug-ins und `<pluginManagement>` einmal im Parent deklariert. Der Baum eines Moduls
trägt also die Profile und Plug-ins seines Parents, ein
`pluginManagement`-Eintrag bekommt eine Zielgruppe mit dem Titel *(verwaltet)*, und eine Plug-in-Version,
die als `${property}` geschrieben ist, wird über die zusammengeführten Properties aufgelöst. So wird
die Zielliste aus der Version gelesen, die der Build ausführt. Es ist kein
effektives POM: Nichts wird aus einem Repository gelesen, und ein Parent, der nicht
unter dem Projekt auf der Festplatte liegt, trägt nichts bei.

Eine gebundene Ausführung mit eigener ID läuft als `prefix:goal@id`. Ein Plug-in,
das zweimal gebunden ist, führt also die gewählte Ausführung aus, nicht beide. Ein POM, das sich nicht parsen lässt,
behält den Abschnitt **Lifecycle**, sodass `clean` oder `compile` weiterhin laufen, und zeigt
den Parse-Fehler unter dem Baum mit einem Link **pom.xml öffnen**. **Ausführen** in der
Mini-Symbolleiste ist ausgegraut, bis eine Aufgabenzeile ausgewählt ist, und solange ein Build läuft.
Im [einfachen UI-Modus](/docs/workspace-layout#focus-modes) sind die Build-Werkzeuge aus, und
ein Build-Befehl sagt das.

## Profile

Jedes `<profile>` ist ein Schalter mit **drei Zuständen**. Der erste Klick schaltet es ein
(`-Pid`); der zweite schaltet es aus, auch wenn Maven es von selbst aktivieren würde
(`-P!id`); der dritte lässt es so, wie das POM es sagt. Die Zeile eines Profils nennt, warum Maven
es ohne `-P` aktivieren würde: *aktiv, solange kein anderes Profil aktiv ist*
(`activeByDefault`), oder seine `<activation>`-Bedingung (`jdk [17,)`, `os linux`,
`property env.CI`, `file exists src/main/native`). Ein Profil, das Ihre
`~/.m2/settings.xml` unter `<activeProfiles>` aufführt, wird angehakt und
gesperrt gezeigt: Es ist an, was auch immer die Befehlszeile sagt. Der Baum und das
Popup *Aktionen anzeigen* teilen sich eine Menge angehakter Profile pro Build-Wurzel, und
jede Aufgabe dieser Wurzel trägt sie mit.

## Projekte unterhalb der Wurzel

Ein Projekt, dessen Build-Dateien ein oder zwei Ordner unterhalb der Wurzel liegen (ein Unterordner
`java/`, ein Repository mit mehreren kleinen Builds), listet sie in einem
Abschnitt **Projekte** oben im Baum auf. Wenn Sie eines wählen, wird es zur Build-Wurzel,
bis Sie zu einer Datei eines anderen wechseln; das aktuelle ist als
*(aktuell)* markiert. Die Erkennung geht nie über den geöffneten Ordner hinaus nach oben. Ein Projekt,
das innerhalb eines Moduls geöffnet wurde, baut also nie das POM darüber.

## Jedes Ziel, das ein Plug-in anbietet

Eine wörtliche Lesart der `pom.xml` kann nur ein Ziel zeigen, das in einer ausdrücklichen
`<execution>` steht. Ein Plug-in, das für den **direkten Aufruf** deklariert ist, etwa
javafx-maven-plugin, spring-boot-maven-plugin oder exec-maven-plugin, trägt nur
`<configuration>` und keine Ausführungen. Diese Lesart gibt ihm also keine Zeile, und
`javafx:run` wäre nur erreichbar, indem man es in *Benutzerdefiniert ausführen…* eintippt.

Jedes Plug-in bekommt deshalb einen **eingeklappten Abschnitt mit jedem Ziel, das es anbietet**,
gelesen aus dem eigenen Deskriptor des Plug-ins, mit der Beschreibung jedes Ziels (ohne
Javadoc-Markup) als Tooltip. Weil die Ziele aus dem
Deskriptor kommen und nicht aus einer eingebauten Tabelle bekannter Ziele, deckt der Abschnitt
alle Plug-ins ab, die in Ihrem POM stehen. Der Tooltip der Gruppe nennt die gelesene Version;
legt das POM keine Version fest, die Editora lesen kann, sagt er, dass die Ziele
die der neuesten installierten Version sind und der Build eine andere ausführen kann.

Der flache Abschnitt *Plug-ins* und diese Gruppen pro Plug-in überschneiden sich gewollt und
beantworten verschiedene Fragen: Der flache sagt, *was dieser Build ausführt* (mit der
Phase und der Ausführungs-ID im Tooltip), eine Gruppe sagt, *was dieses Plug-in ausführen kann*.

Gelesen wird **nur Ihr lokales Repository, nie das Netzwerk**. Das Öffnen eines Projekts
lädt also nie etwas herunter, und ein Plug-in, das Sie nicht heruntergeladen haben, trägt
nichts bei. Die Ergebnisse werden zwischengespeichert, da die Erkennung bei jedem Speichern und
Tab-Wechsel neu läuft. Ein Ziel eines Plug-ins, das nur innerhalb eines Profils deklariert ist, wird nicht
aufgeführt, auch wenn dieses Profil angehakt ist.

## Ein Modul von seiner Reactor-Wurzel aus bauen

In einem Projekt mit mehreren Modulen beginnt das Maven-Werkzeugfenster eines Moduls mit einem
Abschnitt **Reactor**, der einen Schalter enthält: *Aus \<root\> bauen (-pl \<module\> -am)*.
Ist er an, läuft jede Aufgabe von der Reactor-Wurzel aus als
`mvn -f <root>/pom.xml -pl <module> -am <task>`. So baut `compile` oder `test` in einem
Modul, das von einem Geschwistermodul abhängt, auch dieses Geschwistermodul, statt mit
„Could not find artifact“ zu scheitern, bis das Geschwistermodul installiert ist. Der Schalter wird nur angeboten, wenn das Wurzel-POM
das Modul aufführt und die Wurzel im geöffneten Projekt liegt; ein Projekt auf oberster Ebene
hat keinen Abschnitt Reactor.

## Benutzerdefiniert ausführen… und Letzte Ausführung wiederholen

**Benutzerdefiniert ausführen…** (`maven.runCustom`) nimmt eine frei formulierte Zielzeichenkette. Die Abfrage
beginnt mit der zuletzt ausgeführten Zeichenkette, Anführungszeichen fassen ein Argument zusammen (`"a b"` ist
eines), und sie sagt, welche angehakten Schalter (Profile, der Reactor-Schalter) sie
*nicht* hinzufügt; diese tippen Sie also selbst ein, wenn Sie sie möchten. Jedes Projekt führt einen
**Verlauf** der ausgeführten Zeichenketten, gezeigt als Zeilen unter **Zuletzt** oben im
Popup *Aktionen anzeigen*. **Letzte Ausführung wiederholen** (`maven.rerunLast`) wiederholt den letzten
Aufruf mit derselben Wurzel, Aufgabe und denselben Schaltern, und die Statuszeile nennt
den Ordner, in dem er läuft, wenn das nicht der Ordner der aktiven Datei ist.

## Das Build-Menü und Tasten

Das Untermenü **Ausführen ▸ Build** enthält *Aktionen anzeigen*, *Benutzerdefiniertes Ziel ausführen…*,
*Letzte Ausführung wiederholen*, *Stoppen* und *pom.xml aktualisieren*, danach die Werkzeugfenster Maven und Ausgabe.
So sind sie auch über das Menü erreichbar, nicht nur über die Leiste und die
Palette.
**Letzte Ausführung wiederholen** hat in keiner Tastenbelegung eine Standardtaste. Die IntelliJ-Belegung legt das
Ausgabefenster auf `Alt+Shift+B` (`⌥⇧B`), wie IntelliJ IDEA es tut; die anderen
Belegungen binden standardmäßig nichts, und jeder `maven.*`-Befehl lässt sich
unter [Tastenbelegungen & Tastenkürzel](/docs/keymaps) binden.

## Die Ausgabekonsole

Der Maven-Tab der Ausgabekonsole färbt Zeilen mit `[ERROR]`, `[WARNING]`,
`BUILD SUCCESS` und `BUILD FAILURE` in jedem Editor-Design ein (und in jedem Tab die Zeitstempel,
Ebenen, Threads, Logger, Ausnahmen und Stack-Frames von Log-Zeilen), und eine Compiler-Fundstelle
wie `App.java:[5,18]` ist ein Link, der die Datei an dieser Zeile und
Spalte öffnet, wie es Stacktrace-Zeilen schon taten. Ihre Kopfzeile hat neben Stoppen und Leeren vier
Bedienelemente:

- **Suchen** (die Lupe, oder das Such-Tastenkürzel des Editors, während die Konsole den
  Fokus hat) öffnet eine Suchleiste über der Ausgabe. Jeder Treffer ist hervorgehoben, solange die
  Leiste offen ist, der aktuelle stärker, und Ausgabe, die in der Zwischenzeit ankommt,
  wird ebenfalls hervorgehoben und mitgezählt.
- **Filtern** (der Trichter, oder *Ausgabe: Filtern*, `buildOutput.filter`) zeigt nur
  die Zeilen ab einer Ebene oder die zu einem Muster passen, so wie der
  [Server-Log-Viewer](/docs/log-viewer) ein Log filtert. Ein Stacktrace bleibt bei seiner
  ERROR-Zeile, und neue Ausgabe wird gefiltert, sobald sie ankommt.
- **Vorheriger Lauf** hält den Lauf vor diesem hinter einem Schalter bereit, sodass sich ein Fehlschlag
  mit dem Build davor vergleichen lässt, ohne neu zu bauen; Leeren verwirft ihn.
  Die Schaltflächen der Kopfzeile sind auch Befehle: *Ausgabe: Ausgabe leeren*
  (`buildOutput.clear`), *Ausgabe: Vorherigen Lauf anzeigen* (`buildOutput.previousRun`)
  und *Ausgabe: Auftrag der Ausgabe stoppen* (`buildOutput.stop`).
- **Ausgabe speichern…** schreibt die Konsole in eine Datei (`maven-output.txt` wird
  vorgeschlagen).
- **Stoppen** beendet den Build, und die Kopfzeile der Konsole, die Statusleiste und die
  Testergebnisse zeigen dann **Gestoppt**, keinen Exit-Code und kein „Lauf fehlgeschlagen“.

Wenn Sie eine Aufgabe starten, während eine andere läuft, fragt Editora **Anhalten und ausführen**: Die neue Aufgabe startet,
sobald der gestoppte Build beendet ist. Die Konsole behält die neuesten 200.000
Zeichen und sagt oben, wenn sie ältere Ausgabe verworfen hat.

## Das Untermenü Maven

Ein Untermenü **Maven** erscheint überall, wo ein POM zur Hand ist: auf einer `pom.xml` im
Kontextmenü des Editors und auf einem Ordner oder einer `pom.xml`-Zeile im
Projektbaum. Es enthält **Abhängigkeits- und Plug-in-Versionen aktualisieren…**, **Aktionen anzeigen** und **Benutzerdefiniertes Ziel ausführen…**, und
jeder Eintrag wirkt auf das POM, auf dem es geöffnet wurde: Klicken Sie mit der rechten Maustaste auf `moduleB/pom.xml` (oder seinen
Ordner), lesen, listen und führen sie dieses Modul aus, nicht das, in dem der aktive Editor-Tab
liegt. Ist dieser Ordner nicht der des aktiven Tabs, nennt ihn die Statuszeile.
*Letzte Ausführung wiederholen* und *Stoppen* gelten für das ganze Fenster und stehen deshalb nicht im Untermenü; die
Palette und das Werkzeugfenster behalten sie. Im Untermenü lassen die Einträge
ihr Präfix „Maven:“ weg, da das Untermenü es schon sagt.

Ein einziger Baustein bedient alle drei Stellen, sodass sie immer dieselben Aktionen anbieten.
Er bietet nichts an, wenn Maven aus ist, wenn über dem Ordner kein POM liegt, oder auf
einer Datei, die selbst keine `pom.xml` ist.

## Neues Maven-Projekt

**Maven: Neues Maven-Projekt…** (`maven.newProject`) erstellt ein Projekt aus einem
Archetyp und öffnet es in einem eigenen Fenster. Es steht im Menü Datei (**Neues Projekt ▸
Maven-Projekt…**), im Untermenü **Neu ▸** des Projektbaums auf einem Ordner und in der Palette, wo
**Maven: Neues Maven-Projekt im Ordner…** (`maven.newProjectHere`) zuerst nach dem übergeordneten
Ordner fragt. Es führt Ihr eigenes Maven aus (den überschriebenen Befehl, sonst `mvn` in Ihrem
`PATH`), nie einen Wrapper aus dem Zielordner, und sagt es, bevor sich der
Assistent öffnet, wenn es keines gibt. Dieses Maven läuft auf dem **Standard-JDK**, das
unter Build-Werkzeuge gewählt ist, und während es generiert, öffnet sich das Ausgabefenster auf einem Tab **Neues
Projekt**, und eine Hintergrundaufgabe erscheint in der Statusleiste.

Die Archetyp-Auswahl beginnt mit einer **kuratierten Liste von acht**, die auf einem aktuellen JDK
generieren und bauen: Apaches `maven-archetype-quickstart`, `-webapp`,
`-simple`, `-site` und `-plugin` (1.5), OpenJFX' `javafx-archetype-simple` und
`javafx-archetype-fxml` sowie Apache Camels `camel-archetype-java`. Darunter
nimmt **Eigener Archetyp…** ein `groupId:artifactId:version` entgegen, und **Vollständigen
Katalog laden…** holt den Katalog von Maven Central. Diese Datei ist etwa 18 MB groß und listet
jede veröffentlichte Version jedes Archetyps auf; Editora liest sie als Stream zu einer Zeile pro
Archetyp in seiner neuesten Version (etwa 3.800 Zeilen) und speichert das Ergebnis unter
`~/.editora/cache/archetype-catalog.json` für einen Tag zwischen. Danach fragt das nächste Laden
bei Central, ob sich die Datei geändert hat, bevor es sie erneut herunterlädt. Ein Abruf, der
fehlschlägt, greift auf die zwischengespeicherten Zeilen oder auf die kuratierte Liste zurück und zeigt den Fehler
an. Jede Zeile lautet `groupId:artifactId:version — description`, Tippen
filtert nach beidem, und wo der Katalog einen kuratierten Archetyp aufführt, gewinnt die kuratierte
Festlegung. Ein kuratierter Archetyp läuft sofort; einer, den Sie eingetippt oder geladen haben, ist
Fremdcode, also fragt der Assistent, bevor Maven ihn herunterlädt und ausführt. Die
Frage nennt das Repository des Archetyps; **Generieren** erlaubt es einmal,
**Vertrauen und generieren** überspringt die Frage für diesen Archetyp außerdem, bis
Editora geschlossen wird, und **Abbrechen** kehrt mit Ihren Eingaben zum Formular zurück.
**Maven: URL des Archetyp-Katalogs festlegen…** (`maven.setArchetypeCatalogUrl`) lässt
*Vollständigen Katalog laden…* woanders laden (nur `https`).

Das Formular nimmt dann Namen, Speicherort und Koordinaten entgegen. Das Paket wird
aus Group- und Artifact-ID in Kleinbuchstaben abgeleitet, so wie IntelliJ es macht
(`my-app` wird zu `my_app`). Die Statuszeile unter dem Formular sagt, welches Feld
**Erstellen** noch blockiert, und sobald das Formular vollständig ist, sagt sie *Erstellt
\<folder\>*, wobei ein relativer oder mit `~` beginnender Speicherort zu dem Ordner aufgelöst wird, den er meint.
Der Ordner darf existieren, wenn er leer ist; ein Ordner mit Dateien darin wird abgelehnt. Ein
eingeklappter Abschnitt **Erweitert** nimmt die Projekt-`<url>`, das Java-Release
(beim Quickstart-Archetyp wird es als dessen eigene
`javaCompilerVersion` übergeben) und die unten beschriebene Option **Abhängigkeiten und Plug-ins auf die neuesten
Versionen aktualisieren** entgegen. Sobald der Archetyp in Ihrem lokalen
Repository liegt, listet ein Abschnitt **Archetyp-Properties** die Properties auf, die der
Archetyp deklariert (etwa eine JavaFX- oder JUnit-Version), mit ihren Standardwerten; ein
Wert, den Sie leer lassen, behält, was der Archetyp schreibt.

Die generierte `pom.xml` öffnet sich im Fenster des neuen Projekts, und das Projekt
bekommt eine Ausführungskonfiguration für seine Hauptklasse, deren
[Schritt vor dem Start](/docs/run-debug#a-step-before-the-launch)
`maven:compile` ist und deren Arbeitsverzeichnis leer bleibt (der Projektstamm). So
baut die erste Ausführung, bevor sie startet. Ein JavaFX-Archetyp bekommt keine Ausführungskonfiguration,
weil seine Hauptklasse nicht als einfaches Classpath-Programm gestartet werden kann;
die Statuszeile sagt, dass er mit `javafx:run` auszuführen ist. Ein Projekt, das
innerhalb eines geöffneten Aggregators generiert wird, wird zu dessen `<modules>` hinzugefügt und bleibt ein
Modul davon, statt als zweites Projekt geöffnet zu werden.

## Die Versionen in einem bestehenden Projekt aktualisieren

**`maven.updateVersions`** prüft die Abhängigkeiten und Plug-ins der nächstgelegenen `pom.xml`
gegen Maven Central und **zeigt, was sich ändern würde, bevor irgendetwas
geschrieben wird**. Die Abfragen laufen parallel in einer Hintergrundaufgabe; sie stoppen beim
ersten Verbindungsfehler (*Maven Central ist nicht erreichbar.*), und wenn Sie
den Befehl erneut ausführen, während eine Prüfung läuft, wird die erste abgebrochen. Der
Dialog zeigt **ein Kontrollkästchen pro Zeile**, aktuell → neueste, gruppiert unter
**Abhängigkeiten**, **BOM-Importe**, **Plug-ins**, **Parent** und **Properties**;
ein Sprung der führenden Zahl (JUnit 5 → 6) trägt die Markierung **Major**, und ein BOM-Import
hat eine eigene Gruppe, weil seine Anhebung alles neu versioniert, was er verwaltet.
Entfernen Sie den Haken bei den Zeilen, die Sie nicht wollen, oder lehnen Sie den ganzen Dialog ab. Nichts wird
geschrieben, bis Sie zustimmen.

Die Aktualisierung wird **über den geöffneten Puffer als eine einzige Bearbeitung** angewendet, sodass ein
`C-z` alles zurücknimmt und der Puffer ungespeichert bleibt, damit Sie ihn speichern.
Nur ein POM, das nicht geöffnet ist, wird direkt auf die Festplatte geschrieben.

Es gibt drei Grenzen:

- Der Marker `<release>` von Maven Central gilt **nicht als verlässlich**. Er bedeutet „neueste
  veröffentlichte Nicht-Snapshot-Version“, und das war bei `maven-surefire-plugin`
  jahrelang ein Meilenstein; stattdessen wird die vollständige Versionsliste nach Stabilität gefiltert.
- Eine Version wird **nie zurückgesetzt**, wie es ein ungeschütztes „auf neueste setzen“
  mit einem absichtlich festgelegten POM täte. Versionen werden nach Mavens eigenen
  Regeln geordnet (eine Portierung seiner `ComparableVersion`), nicht nach Semver, sodass eine Zahl
  einen Qualifier schlägt und `guava 33.0.0-jre` nie auf `r09` „aktualisiert“ wird; ein Kandidat, dessen
  führende Zahl unter der aktuellen liegt, wird ebenfalls nie angeboten.
- Eine **Version aus einer Property** (`${junit.version}`) wird nie an Ort und Stelle
  umgeschrieben, ebenso wenig ein Bereich (`[2.0,3.0)`) oder `LATEST` / `RELEASE`. Wenn die
  Property in diesem POM deklariert ist und **nur aus `<version>`-Elementen** referenziert
  wird, bietet der Dialog die Property selbst unter **Properties** an, sodass
  die moderne Art des Festlegens abgedeckt ist. Eine Property, die auch anderswo verwendet wird (eine
  Plug-in-Konfiguration, ein Ressourcenfilter), bleibt unberührt, ebenso ein Name, den die
  eigenen `<properties>` des POMs nicht deklarieren, etwa `${project.version}`.

Die Fußzeile des Dialogs zählt, was nicht geprüft wurde und warum: *3 Versionen wurden nicht
geprüft: 2 über Properties, 1 geerbt*. Eine Abhängigkeit oder ein Plug-in ohne eigene
`<version>` ist *geerbt*: Die Version kommt aus einem Parent oder einem
BOM, und eine eigene zu schreiben würde ändern, wie sie aufgelöst wird. In einem Modul bietet der Dialog
die **Version des Parents** als Zeile an sowie eine Schaltfläche **Stattdessen die Parent-pom.xml prüfen**,
die dieselbe Prüfung auf dem Parent ausführt, der über `<relativePath>` gefunden wird.
Ein POM, das selbst nichts festlegt, sagt das mit denselben beiden Zahlen. Jedes
Artefakt wird unabhängig aufgelöst, sodass eine Koordinate, die in Central fehlt,
nur diese Version unverändert lässt, statt den Rest scheitern zu lassen.

Dieselbe Option wird schon vorab angeboten, wenn Sie
[ein neues Projekt generieren](#new-maven-project): Die Option **Abhängigkeiten und Plug-ins auf die neuesten Versionen aktualisieren**
des Assistenten löst beide über denselben Weg zu Maven Central und denselben Stabilitätsfilter auf, sodass ein brandneues Projekt nie
mit einem Meilenstein oder einer Beta beginnt, und der Status meldet beide Zahlen (*Versionen
aktualisiert: 3 Abhängigkeiten, 2 Plug-ins*).
