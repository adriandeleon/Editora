---
title: Java
description: "Der Java-Sprachserver und seine Refactorings, Java-Projekte und das Debuggen von Java: Hot Code Replace, Threads und Debuggen über Maven oder Gradle."
source: 189317ad4854
---

Java bekommt seine Code-Intelligenz von Eclipse JDT LS (`jdtls`), führt eine kompakte Quelldatei, ein Programm aus einer einzigen Datei oder jede Hauptklasse aus der Randspalte aus und debuggt mit dem Java-Debug-Adapter. Was alle Sprachen gemeinsam haben, steht auf den Seiten [Sprachserver](/docs/lsp), [Ausführen](/docs/run-debug) und [Debuggen](/docs/debugging); diese Seite beschreibt, was für Java besonders ist.

## Sprachserver

<a id="the-java-server-and-your-project"></a>

- **Nicht vertrauenswürdige Ordner.** In einem Ordner, dem Sie nicht vertraut haben, startet jdtls
  ohne den Maven- oder Gradle-Build des Projekts, und die Datei sagt das mit
  **Ordner vertrauen**; siehe
  [Server, die den Build eines Projekts laden](/docs/lsp#servers-that-load-a-projects-build).
- **Welches jdtls.** Die Installation lädt jdtls **1.63.0**. [Doctor](/docs/doctor)
  nennt die installierte Version und warnt, wenn sie älter ist, mit einer
  Schaltfläche [Aktualisieren…](/docs/doctor#update-for-servers-older-than-editoras),
  die 1.63.0 installiert und den Server damit neu startet.
- **Welches JDK.** jdtls selbst braucht ein aktuelles Java (25 für jdtls 1.63, gelesen aus
  dem installierten jdtls) und bekommt eines, das Editora findet, auch wenn `JAVA_HOME`
  älter ist; gibt es keines, sagt es das, und die jdtls-Zeile in Doctor nennt das Java,
  auf dem es läuft, und dessen Version. Von zwei JDKs derselben Version bekommt ein Projekt das
  mit den Quellen, sodass Parameternamen und Dokumentation des JDK erscheinen; hat kein JDK dieser
  Version sie, sagt Doctor, welches Paket sie hinzufügt, und liest dazu das JDK, mit dem der Build
  kompiliert (das `<release>` des Compiler-Plugins, ein Eltern-POM, eine Gradle-Toolchain
  oder ein Versionskatalog). Das
  Standard-JDK für Ihre Projekte, auf dem auch Gradle läuft, ist Einstellungen → Build-Werkzeuge →
  Standard-JDK, sonst das JDK des `java` in Ihrem `PATH`, sonst
  `JAVA_HOME`, sonst das neueste installierte JDK. Auf diesem JDK läuft eine Java-Datei ohne
  Build-Werkzeug, daher baut jdtls eine einzelne Datei oder einen einfachen Ordner für das
  Java, das sie ausführt, und eine JDK-Klasse, die beim Debuggen geöffnet wird, zeigt die Quellen dieses JDK.
  Ein geändertes Standard-JDK erreicht ein laufendes jdtls sofort; nur das Java, auf dem
  jdtls selbst läuft, wartet auf **LSP: Server neu starten…** (oder einen Neustart aller
  Server). Die Gradle-Daemons, die
  jdtls für seine Importe startet, beenden sich nach 10 Minuten Leerlauf.
- **Bibliotheksquellen.** Eine Maven-Bibliotheksklasse, die Sie öffnen (etwa mit Gehe zur Definition),
  bekommt ihre Quellen, wenn ein Repository sie hat: Der Tab zeigt den echten Code
  mit seinen Parameternamen und dem Javadoc. Eine Klasse ohne Quellen wird
  dekompiliert angezeigt, und ihr Tab sagt das mit zwei Schaltflächen: **Quellen herunterladen** sucht in
  Ihrem lokalen Repository und auf Maven Central (dessen Suche es anhand der Prüfsumme des
  JARs befragen kann), und **Quellen wählen…** hängt ein `-sources.jar` oder
  ZIP von der Festplatte an, für ein JAR in `lib/` oder ein Artefakt, das nur lokal installiert ist. Die
  Befehlspalette hat beides als **LSP: Bibliotheksquellen herunterladen**
  (`lsp.downloadLibrarySources`) und **LSP: Bibliotheksquellen wählen…**
  (`lsp.attachLibrarySources`). Die Quellen einer Gradle-Bibliothek kommen aus ihrem Build,
  und eine JDK-Klasse ohne Quellen gehört zu einem JDK ohne `src.zip` (siehe „Welches JDK“
  oben). Sobald eine Bibliothek ihre Quellen hat, zeigen alle ihre offenen Tabs sie
  sofort. Um die Quellen aller Abhängigkeiten vorab zu laden, schalten Sie Einstellungen → LSP →
  **Bibliotheksquellen beim Import eines Java-Projekts herunterladen** ein (standardmäßig aus;
  nur Maven) oder führen **Ansicht: Bibliotheksquellen beim Import herunterladen umschalten**
  (`view.toggleJavaDownloadSources`) aus. Das gilt beim nächsten Import; **LSP: Java-Arbeitsbereich
  bereinigen und neu starten** wendet es sofort an. Wenn ein Maven-Projekt zum ersten Mal
  mit ausgeschalteter Einstellung importiert wird, bietet seine Java-Datei es einmal an (die Vervollständigung zeigt `arg0` für die
  Parameter einer Bibliotheksmethode, bis die Quellen da sind): **Quellen herunterladen**
  schaltet es ein und importiert das Projekt neu; **Nicht jetzt** lässt es aus.
- **Ein fehlgeschlagener Import sagt, warum.** Wenn jdtls das Projekt nicht importieren kann, nennt die
  Statusleiste den Grund, jede seiner offenen Dateien zeigt **Nicht geprüft**, und Probleme
  listet die Fehler der Build-Datei selbst. Das gilt für einen Gradle-Build, der nicht läuft
  (etwa eine Settings-Datei, die mit `include` einen Ordner einbindet, den es nicht gibt), ein POM, das
  sich nicht parsen lässt, und ein POM, aus dem Maven kein Modell bauen kann: eine Abhängigkeit ohne
  `<version>`, ein Eltern-POM, das es nicht auflösen kann. Ein Fehler, der zu einem Modul oder
  Ordner gehört, wird mit diesem genannt, etwa **jdtls (app): Das Projekt wurde nicht importiert**, und
  der Rest des Projekts wird weiter geprüft. Ein Modul mit
  `<packaging>pom</packaging>`, das Java-Quellen enthält, meldet, dass Maven keine davon
  kompiliert. Korrigieren Sie die Build-Datei und speichern Sie sie, oder führen Sie **Projektkonfiguration neu laden** aus:
  Das Projekt wird erneut importiert, nach einem Modellfehler im POM mit bereinigtem Arbeitsbereich,
  und eine Korrektur, die per `git pull` oder aus einem anderen Editor kommt, bewirkt dasselbe. Ein Projekt,
  das mit Build-Problemen importiert wird (eine Maven- oder Gradle-Abhängigkeit, die nicht
  gefunden wird), wird geladen und geprüft, und Probleme listet sie auf. Eine Datei, die der Build
  absichtlich auslässt (ein verschachteltes Beispielprojekt, `buildSrc`, eine ausgeschlossene Quelle),
  lässt ein gesundes Projekt nicht kaputt aussehen.
- **Ihr Projektordner bleibt sauber.** jdtls legt Eclipses `.project`,
  `.classpath` und `.settings/` in seinem eigenen Arbeitsbereich ab, nicht in Ihrem Projekt.
- **Build-Dateien werden beim Speichern abgeglichen.** Eine Änderung an `pom.xml` oder `build.gradle` erreicht
  den Klassenpfad, wenn Sie sie speichern, auch die eines Moduls in einem Ordner, den Sie nie aufgeklappt haben,
  und ebenso eine Änderung außerhalb von Editora (ein `git pull`, ein Wechsel des Branches).
- **Ein Server pro Build.** Dateien der Module eines Maven-Reaktors oder eines Gradle-Builds
  teilen sich einen Server, auch ohne geöffnetes Projekt. Ein einfacher Ordner mit `.java`-Dateien
  mit Paketen und ohne Build-Datei bekommt den richtigen Quellordner, sobald
  eine Datei geöffnet wird. Java-Dateien behalten ihren Server bis 50.000 Zeilen.
- **Der eigene Codestil des Projekts.** Die Import-Einstellungen von IntelliJ in der
  `.editorconfig` des Projekts (`ij_java_imports_layout`,
  `ij_java_class_count_to_use_import_on_demand`,
  `ij_java_names_count_to_use_import_on_demand`) legen die Reihenfolge der Importe fest und wann
  Importe zu `*` werden. Das Eclipse-Formatierungsprofil, mit dem Ihr Build formatiert
  (Spotlessʼ `<eclipse><file>` oder `eclipse().configFile(…)`, sonst
  `eclipse-formatter.xml` im Projektstamm), verwendet Dokument formatieren.
  Ein bearbeitetes oder entferntes Profil gilt ohne Neustart des Servers,
  auch für ein Profil in Eclipses `.settings` oder einem `config`-Ordner, und ein
  Profil, das entfernt wurde, während Editora geschlossen war, formatiert nicht mehr auf die alte Weise. Ein
  Projekt, das schon einen Eclipse-Ordner `.settings` hat, bekommt die Compiler-Einstellungen von jdtls
  dort hineingeschrieben (eine eingecheckte `org.eclipse.jdt.core.prefs` ändert sich);
  ein Projekt ohne einen solchen Ordner bekommt keine.
- **Lombok.** Bei einem Projekt, dessen Build Lombok deklariert, läuft jdtls mit Lombok als
  Agent und verwendet dabei das neueste Lombok-JAR, das schon in Ihrem lokalen Maven- oder Gradle-Cache
  liegt, sodass die von Lombok erzeugten Member erkannt werden. Wurde noch keines heruntergeladen,
  bietet Editora an, Lombok von Maven Central herunterzuladen, und startet den
  Server damit neu.
- **Null-Analyse.** In einem Projekt mit Null-Annotationen von JSpecify, `javax.annotation`, Spring oder
  Eclipse prüft jdtls die Verwendung von `@Nullable` und `@NonNull`:
  das Dereferenzieren eines `@Nullable` oder die Rückgabe von null, wo `@NonNull`
  deklariert ist. Zu Code, den das Projekt nicht selbst annotiert, schweigt es: Ein
  Wert aus dem JDK oder einer Bibliothek ist keine „unchecked conversion“, und das
  Überschreiben einer nicht annotierten Bibliotheksmethode (`Application.start(Stage)`) in einem
  `@NullMarked`-Paket ist keine „illegal redefinition“, wie bei NullAway.
- **Ein Neuanfang.** **LSP: Java-Arbeitsbereich bereinigen und neu starten**
  (`lsp.cleanJavaWorkspace`) löscht den jdtls-Index des Projekts und den
  Klassenpfad, den es ermittelt hat, und importiert das Projekt dann erneut: das Mittel gegen einen veralteten
  oder beschädigten Index.

![Shelf.java mit dem Cursor auf einer Zeile mit falschem Typ und der am Cursor geöffneten Liste der Code-Aktionen: zwei Korrekturzeilen, Change type of label to double und Change type of total to String, dann eine Hilfszeile, Add final modifier for label, jeweils in Worten beschriftet](/screenshots/docs/lsp-code-actions.png "Code-Aktionen am Cursor: zuerst Korrekturen, dann Hilfen und Refactorings.")

### Java-Refactorings, die nachfragen

Drei Refactorings im Menü der Code-Aktionen brauchen mehr als die Cursorposition,
daher fragt jedes nach, bevor es läuft. Sie brauchen den Java-Sprachserver.

**Verschieben** hängt davon ab, worauf der Cursor steht:

| Auf | Verschiebt es in |
| --- | --- |
| Einer Klasse | ein anderes Paket, aus einer Liste gewählt |
| Einer verschachtelten Klasse | eine eigene neue Datei oder eine andere Klasse |
| Einem statischen Member | eine andere Klasse |
| Einer Instanzmethode | einen ihrer Parameter oder eines ihrer Felder |

Beim Verschieben einer Klasse werden die Pakete ihrer eigenen Quellordner aufgelistet (für eine Klasse im Hauptcode:
nur die Hauptpakete), und am Ende steht **Neues Paket…**: Geben Sie ein Paket ein, das es noch nicht gibt, und sein Ordner
wird unter dem aktuellen Quellordner angelegt. Findet jdtls Probleme beim Verschieben einer Instanzmethode,
zeigt es sie zuerst und verschiebt nur, wenn Sie fortfahren.

**Interface extrahieren** zeigt die Methoden der Klasse als Liste mit Kontrollkästchen und fragt dann
nach dem Namen und dem Paket des Interfaces.

**Signatur ändern** zeigt die Signatur der Methode als eine Textzeile zum
Bearbeiten:

```java
public String greet(Helper helper, int n)
```

In dieser Zeile können Sie die Methode umbenennen, ihre Sichtbarkeit oder ihren Rückgabetyp ändern
und Parameter umordnen, umbenennen, ihren Typ ändern oder entfernen. Um einen Parameter **hinzuzufügen**, schreiben Sie
ihn als `type name = value`; der Wert ist das, was bestehende Aufrufer dafür übergeben:

```java
public String greet(Helper helper, int n, boolean loud = false)
```

Eine Zeile, die sich nicht als Methodensignatur lesen lässt, wird abgelehnt, und nichts
ändert sich. Wenn Signatur ändern oder Verschieben andere Dateien ändert, werden diese
zuerst aufgelistet, angehakt, wie bei einer [Umbenennung](/docs/lsp-editing#rename-preview), und eine Datei, deren Haken Sie entfernen, bleibt
unverändert.

### Hilfen nur für Java

**Eingefügter Code importiert selbst.** Fügen Sie einen Codeschnipsel in eine Java-Datei ein, und der Server
wird gefragt, welche Importe der eingefügte Text braucht; sie werden für Sie hinzugefügt, und zwar nur
für Namen, die der eingefügte Text verwendet. Das kann nur der
Sprachserver, weil dafür die Typauflösung nötig ist. Eine Antwort, die das Rennen gegen Ihr Tippen
verloren hat, wird verworfen, statt auf Text angewendet zu werden, für den sie nicht
berechnet wurde. In der Emacs-Tastaturbelegung bekommen ein Yank (`C-y`) und jedes `M-y` die Importe,
die ihr Text braucht, jeder Eintrag im Kill-Ring mit der Datei, aus der er ausgeschnitten wurde, und `M-y`
funktioniert weiter, nachdem diese Importe eingetragen sind.

**Einfügen in eine Zeichenkette maskiert den Text.** Zwischen die Anführungszeichen einer Java-Zeichenkette
eingefügt, wird `C:\temp "x"` zu `C:\\temp \"x\"`, und eingefügte Zeilen werden zu
verketteten Zeichenketten, die jeweils auf `\n` enden. Text, der aus dem Inneren eines
Zeichenkettenliterals kopiert wurde, wird unverändert eingefügt, da er schon maskiert ist. In einem Textblock werden nur Backslashes (und ein
`"""`) maskiert, in einem Zeichenliteral sein Backslash und sein Anführungszeichen. Ein Rückgängig nimmt
das Einfügen zurück.

**Intelligente Semikolon-Platzierung.** Wenn Sie `;` mitten in einem Ausdruck tippen, landet es
am Ende der Anweisung: `compute(1, 2|)` wird zu `compute(1, 2);|`. Das
Semikolon wird nie zurückgehalten, um auf den Server zu warten, denn dann müsste ein
Tastendruck auf eine Rundreise warten. Es landet dort, wo Sie es getippt haben, und wandert danach,
wenn der Server anderer Meinung ist, als ein einziger Rückgängig-Schritt. Tippen Sie weiter (das sehr
häufige `;` und dann Enter), ist das Dokument schon über die Antwort hinaus, daher wird die
Korrektur übersprungen, statt verspätet angewendet zu werden.

Beides braucht den laufenden Java-Sprachserver. Importe für eingefügten Code sind **standardmäßig
an**; die intelligente Semikolon-Platzierung ist **standardmäßig aus**. Schalten Sie beides unter
Einstellungen → Code-Vervollständigung um oder mit `view.togglePasteImports` und
`view.toggleSmartSemicolon`.

**Beim Tippen neu einrücken** tut dasselbe bei `;`, `}` und Enter. Es betrifft nur die
Einrückung, nie eine Neuformatierung der Zeile unter Ihnen, und die lokale automatische Einrückung wirkt
weiterhin zuerst, sodass sich nichts langsamer anfühlt und der Server nur die Fälle korrigiert, in denen die
Heuristik danebenliegt. Standardmäßig aus: Schalten Sie es unter Einstellungen → Code-Vervollständigung oder
mit `view.toggleOnTypeFormatting` ein.

**Ein Javadoc für die Deklaration darunter.** Wenn Sie `/**` über einer Methode oder Klasse tippen,
wird der Kommentar geschlossen und die Vorlage **Javadoc comment** des Servers angeboten, mit
`@param`, `@return` und `@throws` für diese Deklaration. Drücken Sie stattdessen Enter,
wird der Kommentar wie gewohnt geteilt.

**Importe organisieren und formatieren beim Speichern.** **Importe beim Speichern organisieren (Java)** und
**Beim Speichern formatieren (Java)** unter Einstellungen → Code-Vervollständigung → Sprachserver-Funktionen
räumen eine Java-Datei auf, nachdem Sie sie gespeichert haben, und speichern sie erneut, wenn sich dabei
etwas geändert hat, wie die Actions on Save von IntelliJ. Beide sind standardmäßig aus. Automatisches Speichern
führt sie nie aus, denn das Organisieren der Importe während des Tippens würde einen Import entfernen, den Sie
gerade hinzugefügt haben, und ein mehrdeutiger Import wird ausgelassen, statt nachzufragen. Während
Importe organisieren Sie fragt, welche Klasse importiert werden soll, führt ein Speichern keinen der beiden aus,
damit Ihre Antwort weiterhin gilt.

**Bereinigungen.** **Code → Datei bereinigen** wendet die jdtls-Bereinigungen an, die Sie
unter **Java-Bereinigungen → Bereinigungen wählen…** auf derselben Einstellungsseite ankreuzen: `@Override`
und `@Deprecated` ergänzen, überflüssige Modifikatoren und `super()`-Aufrufe entfernen, Member
qualifizieren, `final` ergänzen, Pattern Matching mit `instanceof`, Switch-Ausdrücke,
Lambdas, try-with-resources und Textblöcke verwenden und mehr (insgesamt 19). Die ersten
vier sind standardmäßig an; die anderen schreiben Code um, daher wählen Sie sie selbst aus.
**Beim Speichern bereinigen (Java)** führt sie nach einem ausdrücklichen Speichern aus, vor Importe
organisieren und Formatieren.

## Ausführen

**Datei: Ausführen** (`file.run`: `C-c r` in der Emacs-Tastaturbelegung, Ctrl+Shift+B (⌘⇧B unter macOS) in VS Code) führt eine kompakte Quelldatei,
ein Programm aus einer einzigen Datei (`java File.java`) oder ein `java --source`-Shebang-Skript
aus. In einem Maven- oder Gradle-Projekt bekommt jede `main` ein ▶ in der Randspalte und
läuft mit dem Klassenpfad des Projekts. Auch eine JavaFX-Anwendung läuft: Ihre JavaFX-JARs
kommen mit `--add-modules` auf den Modulpfad, so wie `javafx:run` sie einbindet,
es sei denn, die VM-Optionen der Konfiguration setzen bereits `--module-path` oder
`--add-modules`. Ausführen und Debuggen tun beide das. Ab JavaFX 24 erhalten
die JavaFX-Module, die nativen Code laden, außerdem `--enable-native-access`, sodass
JDK 24 und neuer nicht bei jedem Lauf eine Warnung „restricted method“ ausgeben. Siehe
[Dateien ausführen](/docs/run-debug#running-files) und
[Die Hauptklasse eines Projekts ausführen](/docs/run-debug#running-a-projects-main-class).

## Tests

JUnit-Tests in einem Maven- oder Gradle-Projekt bekommen ein ▶ in der Randspalte an jedem Test
und jeder Testklasse. **Test an Cursorposition ausführen** (`test.runAtCaret`) führt den Test, in dem der
Cursor steht, über das Build-Werkzeug aus, und die Ergebnisse füllen Testergebnisse; siehe den
[Test-Runner](/docs/test-runner). Tests, die mit Testcontainers Container starten,
laufen genauso, sofern Docker oder Podman vorhanden ist; siehe
[Testcontainers](/docs/test-runner#testcontainers).

![Das Werkzeugfenster Testergebnisse nach einem Maven-Lauf: 9 von 9 Tests bestanden mit vollem grünen Balken und 2.0 s, ein Filterfeld, der Baum der Methoden von ShelfTest, jede abgehakt mit ihrer Zeit, und rechts die Zusammenfassung des Laufs: 9 passed, 0 failed, 0 skipped](/screenshots/docs/test-results.png "Testergebnisse nach einem Maven-Testlauf: Zahlen in der Kopfzeile, jeder Test im Baum.")

## Debuggen

Kompakte `.java`-Quellen und Java-Shebang-Dateien mit `--source 25+` ohne Dateiendung lassen sich
mit Haltepunkten, schrittweiser Ausführung und lokalen Variablen debuggen. Editora ordnet
Haltepunkte und Stack-Frames der ursprünglichen Datei zu und entfernt seine temporären
kompilierten Dateien nach der Sitzung. Das Debuggen von Java braucht den Java-Sprachserver
und den unten beschriebenen Debug-Adapter. In einem Ordner, dem Sie nicht
[vertraut](/docs/trusted-folders) haben, läuft der Java-Sprachserver
ohne den Maven- oder Gradle-Build des Projekts, daher vertrauen Sie dem Ordner, bevor Sie
den Code eines Projekts debuggen.

JUnit-Tests werden über ihr Symbol in der Randspalte, mit *Test an Cursorposition debuggen* oder
mit Debuggen in der Testdatei debuggt (siehe [Eine Java-Sitzung starten](#starting-a-java-session)),
auch Tests in `@Nested`-Klassen; siehe den
[Test-Runner](/docs/test-runner).

### Eine Java-Sitzung starten

**Debuggen** auf einer Java-Datei debuggt die eigene `main` dieser Datei. Hat die Datei keine
`main` und ihr Ordner genau eine Hauptklasse, startet Debuggen diese Klasse, und die
Debug-Konsole sagt, welches Programm läuft. Das Debuggen-▶ in der Randspalte und Debuggen auf einer Datei
verwenden die gespeicherte [Ausführungskonfiguration](/docs/run-debug#run-configurations), die dieselbe
Klasse nennt, sodass deren Argumente, VM-Optionen, Umgebung, Arbeitsverzeichnis und JDK
gelten, wie bei Ausführen ▶. Vor einem Java-Start speichert Editora jede ungespeicherte
Java-Datei des Projekts.

In einer JUnit-Testdatei eines Maven- oder Gradle-Projekts debuggt Debuggen den Test am
Cursor oder die ganze Klasse, wenn der Cursor außerhalb eines Tests steht, so wie Test debuggen
es tut. Der Cursor auf den Annotationen eines Tests, etwa `@Test`, zählt als in diesem
Test. Eine Datei mit einer eigenen `main` wird stattdessen als Programm gestartet.

In einem Maven- oder Gradle-Projekt baut Debuggen zuerst, sodass das Programm den Code ausführt,
den Sie sehen. Debuggen auf einer Datei baut das Projekt mit dem Java-Sprachserver: Findet
dieser Build Kompilierfehler, wird nichts gestartet, die Debug-Konsole listet
die Fehler als Links zu ihren Zeilen (mit Pfaden relativ zum Projekt), die
Statusleiste nennt ihre Anzahl, und das Debug-Fenster zeigt „Nicht gestartet: Der
Build ist fehlgeschlagen“. Konnte das Projekt nicht importiert werden, sagt die Konsole stattdessen das;
nennen ihre Fehler eine Java-Version, wählen Sie ein anderes Standard-JDK unter
**Einstellungen → Build-Werkzeuge**. Kann der Build nicht laufen, startet das Programm trotzdem,
und die Konsole warnt Sie, wenn eine Klassendatei fehlt oder älter ist als ihre
Quelle.

*Hauptklasse debuggen* und Debuggen einer gespeicherten Konfiguration kompilieren mit dem Build-Werkzeug,
wenn **Vor Ausführen und Debuggen bauen** an ist (die Voreinstellung): Maven `compile`
oder `test-compile` für eine Klasse unter `src/test`; Gradle `compileJava` oder
`compileTestJava`. Der Build läuft in der Debug-Konsole, über dasselbe Maven
oder Gradle, das der Aufgabenbaum ausführt, und ein fehlgeschlagener Build bricht den Start ab. Ist die
Einstellung aus, bauen sie mit dem Java-Sprachserver, wie Debuggen auf einer Datei.
In einem Gradle-Projekt baut der Java-Sprachserver auch nach Gradle, da
das Programm aus den Klassendateien läuft, die er schreibt, sodass das Programm den Code ausführt,
den Sie bearbeitet haben. Der Gradle-Daemon, den dieser Build startet, beendet sich nach 10 Minuten
ohne Arbeit. Stoppen während eines der beiden Builds bricht den Start ab. Eine Ausführungskonfiguration
mit einem [Schritt vor dem Start](/docs/run-debug#a-step-before-the-launch) verwendet stattdessen diesen Schritt als ihren
Build. Der Schritt einer Java-Konfiguration läuft im Projektstamm, unabhängig vom
Arbeitsverzeichnis der Konfiguration.

Eine Klasse mit einer `package`-Zeile in einem Ordner ohne `pom.xml` oder Gradle-Build
lässt sich ebenfalls debuggen, und eine solche Klasse hat **Datei debuggen** im Rechtsklickmenü
des Editors. In einem Projektfenster für einen solchen Ordner funktionieren *Hauptklasse debuggen* und
Debuggen einer gespeicherten Java-Konfiguration, und das Programm läuft im Projektstamm.

Eine einzelne `.java`-Datei oder ein Projektordner ohne Maven oder Gradle wird vor jedem Debuggen
vom Java-Sprachserver gebaut, sodass das Programm immer den
Code ausführt, den Sie gespeichert haben. Meldet dieser Build Fehler oder kann er nicht laufen (ein Ordner mit
mehreren Paketen kann mehr sein, als der Sprachserver ohne Build-Werkzeug
durchschaut), kompiliert Editora die Datei mit `javac` aus dem Quellstamm, den ihre
`package`-Zeile nennt. `javac` kompiliert nur den Code, den das Programm verwendet, daher stoppen nur
Fehler dort den Start, aufgelistet in der Debug-Konsole wie in einem Maven-Projekt;
eine kaputte Datei, die das Programm nie verwendet, oder ein JUnit-Test ohne JUnit
stoppt ihn nicht. Code, der nicht kompiliert, läuft nie. Der Schritt vor dem Start einer Konfiguration
läuft zuerst und der Build danach. Das Programm läuft auf dem
Standard-JDK, sonst auf dem `java` in Ihrem `PATH` (siehe
[Unter welcher Laufzeit ein Programm läuft](/docs/run-debug#which-runtime-a-program-runs-under)).
Gibt es den Ordner des Standard-JDK nicht mehr, sagt die Debug-Konsole das, und
das `java` in Ihrem `PATH` führt das Programm aus. Eine kompakte Quelldatei wird immer
von `javac` kompiliert.

Während der Sprachserver vor einem Start baut, zeigt das Debug-Fenster
*Wird gebaut…*, sobald Sie Debuggen drücken, und Stoppen bricht den Start ab.

**Starten / Fortsetzen** (und das grüne ▶ des Debug-Fensters), **Datei debuggen** im
Rechtsklickmenü des Editors und Test debuggen prüfen vor dem Start eine Sache.
Starten / Fortsetzen auf einer angehaltenen Sitzung setzt sie fort. Für eine andere Datei wird eine Sitzung,
die angehalten ist, läuft oder noch startet (baut, kompiliert, auf den Start eines
Tests wartet oder darauf, dass Sie eine Hauptklasse wählen), erst ersetzt,
nachdem Sie zugestimmt haben, etwa bei *Main.java ist im Debugger angehalten. Beenden
und stattdessen App.java debuggen?* Für dieselbe Datei meldet die Statusleiste, dass sie
bereits debuggt wird und ob sie läuft, angehalten ist oder noch startet. Esc
in der Auswahl der Hauptklasse bricht den Start ab.

**Debuggen: An laufendes Programm anhängen…** (`debug.attach`) auf einer Java-Datei hängt sich
an eine JVM an, die auf einen Debugger wartet. Beim ersten Mal in einem Projekt fragt es nach
`host:port` und schlägt `localhost:5005` vor. Danach listet es die Adressen auf, an die sich dieses
Projekt angehängt hat, höchstens acht und die neueste zuerst, dann **Andere
Adresse…**, das nach einer fragt und die neueste vorschlägt, und zuletzt
**Ein Programm auf diesem Rechner…**, das
[An Prozess anhängen](/docs/debugging-sessions#attach-to-process) öffnet. Die Liste wird
mit dem Projekt gespeichert, sodass sie nach einem Neustart noch da ist. Wenn an der
Adresse nichts lauscht, zeigt die Debug-Konsole die Option `-agentlib:jdwp`, mit der eine JVM
startet, die auf dieser Adresse lauscht.

**Debuggen: Erneut anhängen** (`debug.reattach`, `C-c C-d S-a`) hängt sich ohne Nachfrage erneut an die
Adresse an, an die sich dieses Projekt zuletzt angehängt hat. Vor dem ersten Anhängen
sagt die Statusleiste, dass Sie An laufendes Programm anhängen verwenden sollen. Erneut anhängen steht unter
**Ausführen ▸ Starten und Anhängen**.

Wenn das Debuggen von Java nicht starten kann, nennt die Statusleiste das fehlende
Teil: LSP ist aus, der Java-Sprachserver ist ausgeschaltet, oder jdtls oder
java-debug wurde nicht gefunden. Die Java-Karte unter **Einstellungen → Debuggen** hat eine
Schaltfläche **Installieren…** für das, was fehlt.

### Java-Code schrittweise ausführen

Hineinspringen überspringt JDK-Klassen (`java.*`, `javax.*`, `jdk.*`, `sun.*`, `com.sun.*`
und einige mehr) und synthetische Methoden, und die Variablen eines Frames enthalten die statischen Felder
seiner Klasse. Beides können Sie auf der Java-Karte unter
**Einstellungen → Debuggen** ausschalten: **Hineinspringen überspringt JDK-Klassen und synthetische Methoden**
und **Statische Felder unter Variablen anzeigen**. Damit Hineinspringen auch Ihre eigenen Klassen oder
die einer Bibliothek überspringt, fügen Sie sie zu [Nicht hineinspringen](/docs/debugging-values#dont-step-into) hinzu.

Wenn Sie trotzdem in JDK- oder Bibliothekscode hineinspringen oder einen solchen Frame im
Aufruf-Stack anklicken, öffnet sich seine Quelle in einem schreibgeschützten Tab. Ein Halt an einem Haltepunkt, ein
Pausieren oder eine Ausnahme wählt weiterhin den nächstgelegenen Frame Ihres eigenen Codes.

**Debuggen: Gezielt hineinspringen…** (`C-c C-d s`, auch unter Ausführen ▸ Schrittweise Ausführung) listet die
Aufrufe in der aktuellen Zeile in der Reihenfolge auf, in der sie laufen, zum Beispiel `twice(1)`,
`twice(2)` und `add(twice(1), twice(2))`. Wählen Sie einen aus, um in ihn hineinzuspringen. In einer Zeile
mit einem einzigen Aufruf springt es direkt hinein. Die Liste schließt sich, wenn das Programm
weiterläuft.

**Debuggen: Frame neu starten** (`C-c C-d f`, das Rechtsklickmenü des Aufruf-Stacks oder
Ausführen ▸ Schrittweise Ausführung) führt die Methode des gewählten Frames erneut ab ihrer ersten Zeile aus
und hält dort an. Auf dem untersten Frame ist es ausgegraut.

Geht die Verbindung zum Debugger verloren, beendet Editora das Programm sofort und
meldet das in der Debug-Konsole und in der Statusleiste.

![Shelf.java angehalten in Zeile 52 in checkout, mit total, subtotal und item.name() an Zeile 54 angeheftet, der schließenden Klammer der Schleife, die ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook" zeigt, und darunter das Debug-Fenster mit Aufruf-Stack und Variablen](/screenshots/docs/debug-pinned-values.png "Drei an eine Zeile angeheftete Werte, beim Halt ausgewertet.")

### Threads in einem Java-Programm

**Pausieren** hält das ganze Java-Programm an: Jeder Thread wird angehalten, nicht nur
der auf dem Bildschirm. **Fortsetzen** nach einem Pausieren setzt jeden Thread fort. Ein Schritt zwischen
beiden führt nur den Thread aus, den Sie schrittweise ausführen, und das nächste Fortsetzen setzt weiterhin
alle fort.

Standardmäßig hält ein Haltepunkt, eine Ausnahme oder ein Schritt nur den Thread an, der
darauf gestoßen ist, und die anderen Threads des Programms laufen weiter. Um alle anzuhalten, schalten Sie
**Alle Threads anhalten, wenn einer anhält** auf der Java-Karte unter **Einstellungen →
Debuggen** ein (standardmäßig aus). Fortsetzen setzt dann jeden Thread fort. Die Einstellung
gilt ab der nächsten Debug-Sitzung.

Um einen Thread anzuhalten oder fortzusetzen und die anderen so zu lassen, wie sie sind, verwenden Sie die
[Thread-Ansicht](/docs/debugging-threads#threads-view).

### Bearbeiten während einer Sitzung

Das laufende Programm behält den Code, mit dem es gestartet wurde. Wenn Sie eine Datei
während einer Sitzung bearbeiten, ordnet Editora Haltepunkte und die angehaltene Zeile dem Code zu,
den das Programm ausführt, sodass sie auf den richtigen Zeilen bleiben. Bei einem Halt in einer bearbeiteten Datei
meldet die Statusleiste, dass das Programm noch den Code ausführt, mit dem es gestartet wurde. Ein
Haltepunkt auf einer Zeile, die Sie an Ort und Stelle ändern, neu einrücken oder in einen Block einschließen (etwa
ein `if`), funktioniert weiter und hält dort an; teilen Sie eine Zeile in zwei, bleibt der
Haltepunkt auf ihrer ersten Hälfte. Ein Haltepunkt auf einer Zeile, die Sie während
der Sitzung hinzugefügt haben, bleibt erhalten, und sein Hover sagt, dass er in der nächsten
Sitzung wirkt. Um den neuen Code auszuführen, starten Sie die Sitzung neu oder lassen Sie
[Hot Code Replace](#hot-code-replace) eine Änderung an einem Methodenrumpf laden.

### Hot Code Replace

Während einer Java-Sitzung lädt das Speichern einer `.java`-Datei die Änderung in das laufende
Programm, ohne es neu zu starten. Editora baut das Projekt mit dem Java-Sprachserver
und schickt die geänderten Klassen an das Programm. Die Debug-Konsole
und die Statusleiste sagen, welche Klassen ersetzt wurden oder warum nichts
ersetzt wurde:

- das Projekt hat Kompilierfehler: Beheben Sie sie und speichern Sie erneut;
- das Programm hat die Änderung abgelehnt, mit seinem Grund. Eine Änderung am Rumpf einer Methode
  lässt sich laden; eine Änderung wie das Hinzufügen oder Entfernen einer Methode oder eines Felds braucht
  einen Neustart, und die Konsole sagt Ihnen das;
- bei einer Datei ohne Maven oder Gradle läuft das Programm mit einem älteren Java als dem, für das
  der Code gebaut wurde („Das Programm läuft mit Java N, der Code wurde aber für
  Java M gebaut“): Wählen Sie das JDK des Programms als Standard-JDK unter **Einstellungen → Build-Werkzeuge**
  oder starten Sie die Sitzung neu;
- der Java-Sprachserver konnte das Projekt nicht bauen;
- die Sitzung führt mit `javac` kompilierte Klassen aus, weil der Java-Sprachserver
  den Ordner nicht bauen kann: Starten Sie die Sitzung neu, um Ihre Änderungen auszuführen;
- das Programm führt diesen Code bereits aus.

Auch eine Änderung an einer Methode, die beim Speichern gerade läuft, wird übernommen. Diese Methode
läuft mit ihrem alten Code weiter, bis sie zurückkehrt, und ihr Frame im Aufruf-Stack
zeigt „alter Code (ersetzt, während er lief)“. Um sie mit dem neuen Code erneut auszuführen,
wählen Sie ihren Frame und verwenden **Debuggen: Frame neu starten**. Die erste Methode eines
Threads, etwa `main`, hat keinen Aufrufer, der sie erneut ausführen könnte, daher behält sie ihren alten Code,
bis das Programm neu startet, und die Konsole sagt das.

Wann das geschieht, wählen Sie mit **Codeänderungen in ein laufendes Java-Programm übernehmen**
auf der Java-Karte unter **Einstellungen → Debuggen**:

| Auswahl | Was ein Speichern bewirkt |
| --- | --- |
| **Beim Speichern** (Voreinstellung) | lädt die Änderung, wenn Sie eine Datei selbst speichern; automatisches Speichern nicht |
| **Nur mit „Debuggen: Codeänderungen übernehmen“** | zeigt einen Hinweis in der Statusleiste; führen Sie **Debuggen: Codeänderungen übernehmen** (`C-c C-d h`, Ausführen ▸ Debugger) aus, um die gespeicherten Änderungen zu laden |
| **Nie** | nichts; Debuggen: Codeänderungen übernehmen meldet, dass es ausgeschaltet ist |

Debuggen: Codeänderungen übernehmen lädt nur, was gespeichert ist. Hat der aktive Java-Tab
ungespeicherte Änderungen, sagt die Konsole das.

Hot Code Replace läuft auch in einer angehängten Sitzung sowie in Sitzungen von Test debuggen und Über
Build-Tool debuggen. Dort führt das Programm die Klassen aus, die Ihr Build-Werkzeug
kompiliert hat, daher kann eine Änderung abgelehnt werden, die eine von Editora gestartete Sitzung
annehmen würde; die Konsole fordert Sie dann zum Neustart auf.

## Debuggen über das Build-Werkzeug

Manche Anwendungen sind dafür gedacht, vom Build-Werkzeug gestartet zu werden statt von einem bloßen
`java`-Befehl. **Debuggen: Über Build-Tool debuggen** (`debug.viaBuild`) startet die
Anwendung in einer angehaltenen JVM über Gradle (`run` oder `bootRun`) oder, bei einem Spring-Boot-Maven-Projekt,
über `spring-boot:run` mit einem JDWP-Agenten. Editora
beobachtet die Build-Ausgabe auf das JDWP-Banner und hängt den Debugger an, sobald die
Anwendung lauscht. Es ergänzt *Hauptklasse debuggen*, das den Sprachserver
verwendet; ein einfaches Maven-`main` hat keinen einheitlichen Debug-Mechanismus über das Build-Werkzeug, daher verwenden Sie
dort *Hauptklasse debuggen*. Zwei Fälle werden in der Statusleiste angesprochen: Ein
`spring-boot-maven-plugin`, dessen Konfiguration eigene `<jvmArguments>` setzt,
ersetzt den Debug-Agenten, den Editora übergibt, daher warnt der Start vorab, und ein
Build, der nach 45 Sekunden noch ohne Banner läuft, meldet, dass die Anwendung womöglich
ohne den Agenten gestartet ist, und verweist auf *Hauptklasse debuggen* oder die Konfiguration
des Plugins.

Bei [Test debuggen](/docs/test-runner) und Über Build-Tool debuggen, in
Maven und in Gradle, lauscht jede JVM, die der Build startet, auf einem freien Port, sodass ein
belegter Port 5005 nicht stört. Gradle und `spring-boot:run` geben das
JDWP-Banner aus, aus dem Editora den Port liest. Eine Maven-Test-JVM ist anders:
Surefire 3 gibt dieses Banner erst aus, nachdem der Test gelaufen ist, daher wählt Editora
den Port selbst, übergibt ihn in `-Dmaven.surefire.debug` und hängt sich an, sobald
der Fork lauscht; die eine Zeile „Debugger failed to attach: handshake failed“,
die die JVM ausgibt, ist die Portprüfung von Editora, kein Fehler. Bei Gradle übergibt Editora
ein Init-Skript, das den Debug-Agenten zur
Aufgabe `test`, `run` oder `bootRun` hinzufügt. Ein Gradle-Build, der auf einem anderen
Rechner läuft, verwendet stattdessen `--debug-jvm` und dessen festen Port 5005. Startet ein Lauf
mehrere JVMs, zum Beispiel geforkte Test-JVMs, hängt sich Editora nacheinander an jede an,
sobald die Sitzung davor endet. **Stoppen** in
einer solchen Sitzung beendet auch den Test- oder Build-Lauf, der die JVM gestartet hat, samt allen
JVMs, die noch warten.
