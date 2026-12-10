---
title: Spring Boot
description: "Vervollständigung, Hover und Prüfungen für application.properties und application.yml eines Spring-Boot-Projekts sowie für seine Beans und Request-Mappings in Java-Dateien, vom eigenen Sprachserver von Spring."
source: f6dbe4fcd349
---

In einem Spring-Boot-Projekt kennen `application.properties` und `application.yml`
die Konfigurationsschlüssel von Spring Boot, und die Java-Dateien kennen die Beans
und Request-Mappings des Projekts. Sie bekommen Vervollständigung, während Sie einen Schlüssel tippen,
Typ, Standardwert und Beschreibung des Schlüssels beim Hover und eine Meldung zu Schlüsseln und Werten,
die falsch sind. Die Hilfe kommt vom Spring-Boot-Sprachserver aus Spring
Tools, demselben Server, den VS Code und Eclipse verwenden. Er liest die Konfigurations-Metadaten
jeder Bibliothek im Klassenpfad des Projekts und kennt daher auch die Schlüssel
dieser Bibliothek.

Der Rest eines Spring-Boot-Projekts ist Java, Maven und Gradle: siehe [Java](/docs/java)
für seinen Sprachserver, Ausführen und Debuggen (*Über Build-Tool debuggen* führt
`spring-boot:run` oder `bootRun` aus) sowie [Maven](/docs/maven) und
[Build-Werkzeuge](/docs/build-tools) für den Build.

## Ein Spring-Boot-Projekt anlegen

**Datei → Neues Projekt → Neues Spring-Boot-Projekt…** (oder **Spring Boot: Neues
Projekt…** in der Befehlspalette oder **Neu → Spring-Boot-Projekt…** auf einem Ordner
im Projektbaum) legt ein neues Projekt mit
[Spring Initializr](https://start.spring.io) an, dem Dienst hinter dem eigenen
Projektgenerator von Spring. Das Formular fragt nach:

- dem Namen des Projekts, dem Ordner, in den es kommt, seiner Gruppe und seinem Paket
  (aus Gruppe und Name ausgefüllt, bis Sie es ändern). Der Ordner
  liegt anfangs neben dem Projekt des Fensters, nicht darin; ein Ordner innerhalb eines Projekts
  ist erlaubt, und das Formular sagt das;
- dem Build (Maven oder Gradle mit der Groovy- oder Kotlin-DSL), der Sprache,
  der Spring-Boot-Version, der Java-Version, der Paketierung (jar oder war) und dem
  Konfigurationsformat (`.properties` oder YAML), jeweils vorbelegt mit dem, was
  start.spring.io vorschlägt;
- den Startern, nach Kategorie gruppiert, jeder mit seiner Beschreibung: Tippen Sie, um
  sie nach Name, ID, Gruppe oder Beschreibung zu suchen. <kbd>Enter</kbd> in der
  Suche wählt den ersten Treffer (er ist hervorgehoben), und <kbd>Down</kbd> wechselt
  in die Liste, wo <kbd>Space</kbd> oder <kbd>Enter</kbd> die Zeile wählt.
  Was Sie gewählt haben, erscheint als Chips über der Liste: Klicken Sie auf das × eines Chips oder drücken Sie
  <kbd>Enter</kbd> darauf, um ihn zu entfernen. Ein Starter, der mit der
  gewählten Spring-Boot-Version nicht funktioniert, wird nicht aufgelistet, und ein gewählter wird verworfen, wenn
  Sie zu einer Version wechseln, die er nicht unterstützt: Das Formular nennt, was es
  verworfen hat.

**Erstellen** (oder <kbd>Ctrl</kbd>+<kbd>Enter</kbd>, <kbd>Cmd</kbd>+<kbd>Enter</kbd>
unter macOS) lädt das Projekt von start.spring.io herunter, entpackt es in den
Ordner und öffnet es in einem eigenen Fenster. Das Formular bleibt während des Downloads offen;
schlägt er fehl, erscheint der Grund im Formular, und alles, was Sie gewählt haben, ist noch
da, um es erneut zu versuchen. Ein Java-Projekt öffnet sich mit seiner Anwendungsklasse,
mit einer Ausführungskonfiguration **Spring Boot**, die das Projekt zuerst mit
seinem eigenen Maven- oder Gradle-Wrapper baut. Ein Kotlin- oder Groovy-Projekt öffnet sich mit seiner
Build-Datei, ohne Ausführungskonfiguration, und die Statusleiste sagt, wie es sich ausführen lässt:
mit **Über Build-Tool debuggen** (`spring-boot:run` oder `bootRun`). **Erstellen** bleibt deaktiviert, solange der Ordner
etwas enthält, und ersetzt nie eine Datei oder einen Ordner, die dort zwischenzeitlich
auftauchen.

Was Sie wählen, wird an start.spring.io gesendet, das das Projekt erstellt; das Formular
sagt das. Ohne Verbindung zu start.spring.io meldet der Befehl, dass er es nicht
erreichen kann, und öffnet nichts. Für ein Projekt aus einem Maven-Archetyp verwenden Sie stattdessen
**Datei → Neues Projekt → Neues Maven-Projekt…** (siehe [Maven](/docs/maven)).

### Starter zu einem Projekt hinzufügen

**Spring Boot: Starter hinzufügen…** in der Befehlspalette (oder **Starter hinzufügen…** im
Werkzeugfenster Spring Boot) fügt dem Projekt, in dem Sie sich befinden, Starter hinzu, wie
*Edit Starters* in IntelliJ IDEA:

1. Es findet die `pom.xml`, `build.gradle` oder `build.gradle.kts` des Projekts (die
   nächstgelegene oberhalb der aktiven Datei, in einem Projekt, das Spring Boot verwendet) und
   öffnet sie.
2. Es fragt Spring Initializr nach den Startern der Spring-Boot-Version des Projekts,
   gelesen aus dem Build: die Version von `spring-boot-starter-parent` oder
   `spring-boot-dependencies` in einem POM oder die Version des
   Plug-ins `org.springframework.boot` in einem Gradle-Build. Nennt die
   Build-Datei sie nicht, kommt die Version aus dem, was der Build
   erbt: den Eltern-POMs eines Moduls (und ihren Properties) oder beim Gradle-Unterprojekt
   dem Root-Build, dem `pluginManagement` von `settings.gradle`, dem
   Versionskatalog (`gradle/libs.versions.toml`) oder `gradle.properties`. Das
   Formular nennt die Datei, aus der sie gelesen wurde. Nennt nichts sie (ein Eltern-POM
   der Firma aus einem Repository), fragt Editora Sie nach der Version, statt
   die neueste von Initializr zu verwenden, deren Starter es im Spring Boot Ihres
   Builds womöglich nicht gibt.
3. Die Auswahl ist die von Neues Spring-Boot-Projekt: Starter nach Kategorie gruppiert mit
   ihren Beschreibungen, eine Suche, in der **Enter** den hervorgehobenen Treffer wählt und
   **Down** in die Liste wechselt, und Ihre Auswahl als Chips. Starter, die der
   Build schon hat, auch solche, die ein Gradle-Build über seinen
   Versionskatalog nennt (`libs.spring.boot.starter.web`), sind angehakt und mit *im
   Build* markiert. Wählen Sie die hinzuzufügenden aus und dann **Änderungen prüfen**.
4. Die Änderung öffnet sich als Diff: jeder Starter so geschrieben, wie Initializr ihn schreibt
   (Scope, `optional` für einen Annotationsprozessor wie Lombok, die
   Version, wenn Spring Boot sie nicht verwaltet), mit der BOM, die er braucht (ein
   `dependencyManagement`-Import in einem POM, ein `mavenBom` in Gradle oder eine
   `platform`-Abhängigkeit, wenn der Build das Dependency-Management-Plug-in von Spring
   nicht anwendet), und jedem Repository, in dem er veröffentlicht ist. Ein
   Annotationsprozessor kommt außerdem in die `annotationProcessorPaths` eines POM,
   da JDK 23 keinen Prozessor ausführt, der nur im Klassenpfad liegt: hinzugefügt zu
   den Pfaden, die das POM hat, oder, in einem POM ohne solche, zu `maven-compiler-plugin`,
   wie Initializr es schreibt, mit den Prozessoren, die Initializr kennt und die der
   Build schon hat (sind Pfade gesetzt, führt Maven nur die dort aufgeführten
   Prozessoren aus; der Diff sagt das). Der Rest des Builds bleibt, wie Sie ihn geschrieben haben.
5. Nehmen Sie sie an, und die Änderung kommt in den Tab der Build-Datei, als eine Bearbeitung, die Sie
   rückgängig machen können; speichern Sie die Datei, um sie zu behalten. Hat sich die Datei geändert, während Sie hingesehen haben,
   wird nichts hinzugefügt.

Initializr kennt nur die Spring-Boot-Versionen, die es für neue Projekte anbietet (zum Zeitpunkt des Schreibens 4.0
und neuer auf start.spring.io). Für ein älteres Projekt,
etwa eines mit Spring Boot 3, sagt eine Karte, welche Versionen dieses Initializr
bedient und was Sie tun können: die Starter von Hand hinzufügen, den Build auf eine
Version umstellen, die es bedient, oder ein Initializr verwenden, das Ihre noch bedient (**Spring
Boot: Initializr-URL festlegen…**).

### Das eigene Initializr Ihrer Firma

Betreibt Ihre Firma ein eigenes Spring Initializr mit eigenen Startern und
Voreinstellungen, tragen Sie seine Adresse unter **Einstellungen → Build-Werkzeuge → Maven → Spring-Initializr-URL**
ein (oder führen Sie **Spring Boot: Initializr-URL festlegen…** in der Befehlspalette
aus), zum Beispiel `https://start.example.com`. Das nächste Neue Spring-Boot-Projekt
liest dann dieses Initializr, erstellt das Projekt damit und nennt es
im Formular und in der Statusleiste. Leeren Sie das Feld, um zu
start.spring.io zurückzukehren.

Die Adresse muss `https` verwenden oder `http` zu diesem Computer (`http://localhost:8080`,
für ein Initializr, das Sie selbst betreiben), da das Projekt, das es sendet, geöffnet und
sein Build-Wrapper ausgeführt wird. Eine andere Adresse wird nicht verwendet: Das Einstellungsfeld wird rot
und sagt, warum, und der Befehl meldet das in der Statusleiste. Was ein Initializr
anbietet, wird nach einer Stunde neu gelesen, sodass eine Version, die es streicht, ohne
Neustart nicht mehr angeboten wird. Aus demselben Grund behält ein Import von Einstellungen die
Adresse, die Sie haben, und ein über MCP verbundener KI-Agent kann sie nicht ändern.

## Welche Dateien

Eine Datei geht an den Spring-Boot-Server, wenn beides zutrifft:

- Ihr Name ist einer von Spring Boot: `application.properties`, `application.yml` oder
  `application.yaml`, die `application-<profile>.properties` oder
  `.yml` eines Profils oder eine `bootstrap`-Datei in denselben Formen.
- Sie gehört zu einem Spring-Boot-Projekt: Eine `pom.xml`, `build.gradle` oder
  `build.gradle.kts` in ihrem Ordner oder einem Ordner darüber (bis zum
  Stamm des Repositorys) verwendet Spring Boot als Eltern-POM, als BOM, über einen Starter oder über sein
  Gradle-Plug-in. Ein Modul, dessen Spring-Boot-Eltern-POM im Build
  darüber deklariert ist, zählt auch, ebenso ein Gradle-Build, der Spring Boot aus einem
  Versionskatalog bezieht (`alias(libs.plugins.spring.boot)` oder
  `libs.spring.boot.starter.web`, aus `gradle/libs.versions.toml`).

Eine Datei gleichen Namens in einem Quarkus-, Micronaut- oder einfachen Java-Projekt bleibt,
wo sie war: `.properties` nur mit Hervorhebung, `.yml` beim YAML-Server.
Ebenso eine Spring-Boot-Datei, solange der Spring-Boot-Server nicht installiert oder
ausgeschaltet ist.

Die Datei behält ihre eigene Hervorhebung, Faltung und Struktur. Nur ihr Sprachserver
ändert sich: Eine Spring-Boot-`.yml` wird vom Spring-Boot-Server bedient
statt vom YAML-Server, wie in VS Code.

## Den Server installieren

Der Server ist ein einzelnes Java-Programm, etwa 98 MB groß, heruntergeladen von Springs
`cdn.spring.io` und mit dem Hash geprüft, den Editora erwartet. Installieren Sie ihn über
das Banner in der ersten Spring-Boot-Konfigurationsdatei, die Sie öffnen, über seine
Karte unter Einstellungen → LSP (**Spring Boot**) oder mit **Installieren: Sprachserver…**.
Bis er installiert ist, hat er keinen Befehl. Das Installationsprogramm setzt seinen Befehl auf
`java … -jar` mit dem heruntergeladenen JAR. Editora führt ihn mit dem JDK aus, das für
Maven, Gradle und Ausführen gewählt ist; es muss Java 21 oder neuer sein.

Der Server startet, wenn Sie die erste Spring-Boot-Konfigurationsdatei oder Java-Datei
eines Projekts öffnen, nicht früher. Das dauert einige Sekunden, und solange er läuft, braucht er etwa ein halbes Gigabyte
Speicher. Ein Projekt, das kein Spring-Boot-Projekt ist, startet ihn nie.
[Doctor](/docs/doctor) erwartet den Server, solange eine Spring-Boot-Konfigurationsdatei
geöffnet ist.

## Was er tut

- **Vervollständigung** von Schlüsseln (tippen Sie `server.` für jeden Schlüssel darunter) und in YAML
  der nächsten Ebene eines Schlüssels.
- **Hover** auf einem Schlüssel: sein Typ, sein Standardwert und seine Beschreibung.
- **Prüfungen**, gemeldet während Sie tippen:
  - ein Schlüssel, den keine Bibliothek im Klassenpfad definiert, mit dem nächstliegenden echten Schlüssel,
    wenn es einen gibt (*Did you mean `server.port`?*);
  - ein Wert des falschen Typs (`server.port=eighty`);
  - derselbe Schlüssel zweimal in einer Datei gesetzt;
  - YAML, das nicht so geformt ist, wie der Wert eines Schlüssels es sein sollte.

Die Abhängigkeiten des Projekts müssen heruntergeladen sein, damit der Server ihre
Schlüssel kennt: Bauen Sie das Projekt einmal, oder lassen Sie den Server sie beim Start auflösen.
Ein Schlüssel, der aus Ihrer eigenen `@ConfigurationProperties`-Klasse stammt, ist bekannt, sobald
das Projekt mit dem Konfigurationsprozessor von Spring Boot kompiliert wurde.

## In Java-Dateien

Die `.java`-Dateien eines Spring-Boot-Projekts behalten jdtls als Sprachserver (siehe
[Java](/docs/java)), und der Spring-Boot-Server bedient sie zusätzlich, daneben:

- **Vervollständigung von Konfigurationsschlüsseln** in `@Value("${…}")`: Tippen Sie
  `@Value("${server.` für jeden Schlüssel unter `server.`.
- **Beans und Request-Mappings in Zu Symbol im Arbeitsbereich springen**: Suchen Sie nach `@/`,
  um alle Request-Mappings aufzulisten (`@/orders -- GET`), und nach `@+`, um alle
  Beans aufzulisten, jede mit ihrem Stereotyp (`@RestController`, `@Service`, …). Eine Auswahl
  öffnet ihre Deklaration.
- **Die eigenen Prüfungen von Spring Boot** für Java-Code erscheinen, wenn es welche meldet, neben
  denen von jdtls im Editor und unter Probleme.
- **Hover**: Was der Spring-Boot-Server zu einem Symbol sagt, folgt auf das, was jdtls
  sagt, unter einer Linie.
- **Markierungen in der Randspalte**: ein grünes Blatt neben der Deklaration jeder Bean (einer
  Klasse mit `@Service`, `@Component`, `@Configuration`… oder einer `@Bean`-Methode) und
  ein blauer Globus neben jedem Request-Mapping. Fahren Sie mit der Maus darüber, um zu sehen, was es ist. Klicken Sie auf ein
  Blatt, um zu wählen, wo die Bean injiziert wird oder was sie injiziert, und dorthin zu springen;
  klicken Sie auf einen Globus, um dem
  [HTTP-Client](/docs/http-client) eine Anfrage für das Mapping hinzuzufügen. Die Markierungen kommen aus dem Index des
  Spring-Boot-Servers, daher erscheinen sie, sobald er für das Projekt läuft, und folgen
  ihm, während Sie speichern. Die Markierung eines Plug-ins in derselben Zeile erscheint stattdessen.
- **Kein „0 references“ an den Einstiegspunkten von Spring**: Spring ruft die Methoden
  `main`, die Request-Mapping-, `@Bean`-, `@EventListener`- und
  `@Scheduled`-Methoden der Anwendung und ihre Stereotyp-Klassen selbst auf, daher wird das
  „0 references“ von jdtls darüber ausgeblendet. Eine Zahl über null erscheint weiterhin.

Alles andere (Gehe zur Definition, Referenzen, Umbenennen, Schnellkorrekturen, Formatieren,
die Strukturübersicht) bleibt allein bei jdtls. Auf die Antwort des Spring-Boot-Servers zu einer
Vervollständigung wird höchstens einen Moment gewartet: Eine langsame Antwort hält die Einträge von jdtls
nie zurück.

## Auf den neuesten Patch aktualisieren

Wenn in der `pom.xml` eines Maven-Projekts ein neueres Patch-Release der
Spring-Boot-Version des Projekts erschienen ist (etwa 3.5.3 → 3.5.16), meldet der Spring-Boot-Server
das in der Zeile der `<version>` des Eltern-POM: **Spring Boot auf 3.5.16 aktualisieren…**.

Klicken Sie darauf, und der Server ermittelt die Änderung: jede
`org.springframework.boot`-Version im POM, die des Eltern-POM und alle, die Sie
selbst geschrieben haben, auf dieses Release angehoben (er verwendet OpenRewrite, wie Spring Tools in
VS Code und Eclipse). Die Änderung öffnet sich in einem Tab als Diff des POM, mit einem
Link zu den Release Notes:

- **Annehmen** wendet sie auf die geöffnete `pom.xml` an, als ein Schritt, den Sie rückgängig machen können. Speichern Sie
  das POM, damit der Build es verwendet.
- **Bearbeiten** lässt Sie den vorgeschlagenen Text zuerst ändern; **Annehmen** wendet dann
  Ihren an.
- **Ablehnen** oder das Schließen des Tabs ändert nichts.

Das Angebot kommt vom Spring-Boot-Server. Ist ein XML-Sprachserver
(lemminx) installiert, läuft er daneben auf dem POM; ohne einen bedient der Spring-Boot-Server
das POM allein, sodass das Angebot trotzdem erscheint.

Ohne diese Prüfung wird nichts angewendet. Das Angebot folgt dem Text des POM: Sobald
es den neuesten Patch nennt, zeigt die Zeile nichts mehr. Angeboten werden nur Patch-Releases
(eine neue Minor- oder Major-Version braucht mehr als eine Versionsänderung), und
nur für Maven-Projekte; für andere Versionen listet **Maven: Abhängigkeits- und
Plug-in-Versionen aktualisieren…** auf, was neuer ist.

## Eine Spring-Boot-App ausführen

Eine Ausführungskonfiguration **Spring-Boot-App** führt die `main` einer Spring-Boot-Anwendung aus,
so wie es eine Konfiguration für eine Java-Hauptklasse tut: Ausführen, Debuggen, die Auswahl in der
Werkzeugleiste, Schritte vor dem Start und Bereitstellungen funktionieren alle gleich. Live-Daten
(siehe unten) gibt es mit Ausführen und Wiederholen; eine mit Debuggen gestartete App läuft mit denselben
Optionen, ist aber nicht verbunden. Unter **Hauptklasse** fügt sie hinzu:

- **Profile**: die zu aktivierenden Profile, etwa `dev, local`. Sie werden
  als `--spring.profiles.active=dev,local` übergeben, vor den Programmargumenten. Ein
  eigenes `--spring.profiles.active=…` in den Programmargumenten fügt seine
  Profile zu diesen hinzu: Spring Boot vereint beide. Leer läuft das
  Standardprofil. **Durchsuchen…** listet die Profile auf, für die das Projekt Dateien hat
  (`application-<profile>.properties`, `.yml` oder `.yaml`): Wählen Sie eines, um es hinzuzufügen,
  oder wählen Sie es erneut, um es zu entfernen.
- **Live-Daten** (an, solange Sie es nicht abwählen): Die App startet mit aktiviertem JMX und
  mit über JMX (nicht über HTTP) lesbaren Actuator-Endpunkten, benannt nach ihrem
  Projekt. Damit kann der Spring-Boot-Server die Beans,
  Mappings und die Umgebung einer laufenden App lesen. Jede dieser Optionen, die Sie selbst in **VM-Argumente**
  setzen, bleibt so, wie Sie sie gesetzt haben. Abgewählt läuft die App ohne jede davon
  und ist nicht verbunden.

Öffnet sich ein Spring-Boot-Projekt ganz ohne Ausführungskonfigurationen, erstellt Editora
eine für seine `@SpringBootApplication`-Klasse (im Projekt oder in einem
Modul ein oder zwei Ordner tiefer) und meldet das in der Statusleiste. Das geschieht
einmal pro Projekt: Löschen Sie sie, wird sie nicht erneut erstellt. Ein Projekt, das
seine Konfigurationen in `.editora/run-configurations.json` teilt, bekommt keine.

**Ausführen: Ausführungskonfiguration speichern…** (`run.saveConfig`) auf einer Klasse mit der Annotation
`@SpringBootApplication` erstellt eine Konfiguration Spring-Boot-App. Im
Fenster Ausführungskonfigurationen eines Spring-Boot-Projekts erstellt auch **Hinzufügen** eine.

Live-Daten brauchen den Actuator (`spring-boot-starter-actuator`) im Build des
Projekts. Ohne ihn läuft die App wie gewohnt, und der Tab Laufende App sagt das
sofort, mit **Actuator hinzufügen**: Das fügt den Starter zur `pom.xml` des Projekts
(oder zum obersten `dependencies`-Block seines Gradle-Builds) im Editor hinzu,
als Änderung, die Sie rückgängig machen können. Speichern Sie die Datei und führen Sie die App erneut aus. Ein Gradle-Build
ohne einen solchen Block bekommt stattdessen die Zeile, die hinzuzufügen ist.

### Die Live-Daten der laufenden App

Solange die App einer Ausführungskonfiguration Spring-Boot-App läuft, zeigt der Tab
**Laufende App** des Werkzeugfensters Spring Boot, was die App über sich selbst sagt:

- **Request-Mappings**: jedes Mapping mit seinen Methoden als Abzeichen, wie im
  Tab Struktur, und die Methode, die es behandelt, die eigenen der App zuerst, dann die von Spring (etwa `/error`), dann die
  des Actuators. **Enter** oder ein Doppelklick öffnet die Quelle des Handlers (über
  die Zeile des Tabs Struktur für dasselbe Mapping). Das Zeilenmenü eines Mappings hat
  **Öffnen** und **Neue HTTP-Anfrage**, wie im Tab Struktur.
- **Beans**: jede Bean, die die App erzeugt hat, ihre eigenen zuerst.
- **Umgebung**: jede Property und woher sie kommt. Spring Boot maskiert
  die Werte (`******`), sofern die App sie nicht zeigt. Um sie während der Arbeit zu sehen,
  setzen Sie `management.endpoint.env.show-values=always` in einem Profil, das Sie ausführen, nie
  in der Produktion.

Während sie läuft, zeigen die Java-Dateien der App **Live-Notizen** hinter ihren Zeilen, wie
Code-Lenses, auch wenn Code-Lenses ausgeschaltet sind:

- An einer Bean, womit sie verbunden ist: `→ OrderController` (diese Bean wird
  dort injiziert) oder `← OrderService` (diese hier wird hier injiziert). Klicken Sie darauf, um den
  Hover der laufenden App dazu mit den Einzelheiten zu sehen.
- An einem Request-Mapping seine URL in der laufenden App, etwa
  `http://127.0.0.1:8080/orders`. Klicken Sie darauf, um sie im Browser zu öffnen.

Die Notizen verschwinden, wenn die App stoppt.

Solange keine von Editora gestartete App läuft, bietet der Tab **Spring-Boot-App ausführen** an: Das
führt die Konfiguration Spring-Boot-App des Projekts aus oder erstellt zuerst eine, wenn das
Projekt keine hat.

Der Tab verbindet sich, wenn die App startet, und lässt sie los, wenn sie endet. Nach dem Start dauert es
einige Sekunden, während die App hochfährt: Der Tab sagt das. Um die
App zu finden, sieht sich der Spring-Boot-Server die Java-Prozesse Ihres eigenen Benutzers an
(über die Attach-API des JDK) und verbindet sich nur mit dem, den Editora gestartet hat. Er
liest Live-Daten in einer App, die aus der Ausführen-Konsole gestartet wurde. Eine App, die in einem
Terminal-Tab oder auf einer Bereitstellung läuft, wird nicht verbunden.

## Das Werkzeugfenster Spring Boot

**Werkzeugfenster: Spring Boot** (`tool.springBoot`, auch im Menü **Fenster**)
zeigt das Projekt so, wie der Spring-Boot-Server
es sieht. Seine Schaltfläche liegt auf der rechten Leiste, wenn das Projekt des Fensters
ein Spring-Boot-Projekt ist (seine eigene `pom.xml` oder sein Gradle-Build verwendet Spring
Boot, oder bei einem Build mit mehreren Modulen der eines seiner Module), und sonst
nirgends.

- Das **Projekt**, seine **Pakete** und in jedem die Gruppen, die der Server findet:
  **Request Mappings**, **Configuration classes**, **Controllers**,
  **Services**, **Repositories** und die anderen Spring-Stereotypen, jede mit
  ihren Klassen und Methoden, mit einem Symbol für jede Art. Request Mappings ist
  aufgeklappt, jedes Mapping mit einem Abzeichen für seine HTTP-Methode.
- **Filter** (über dem Baum) schränkt die Zeilen auf die ein, deren Text enthält,
  was Sie tippen, samt den Zeilen, die sie enthalten. Leeren Sie es, um den Baum so zurückzubekommen,
  wie Sie ihn gefaltet hatten.
- **Doppelklicken** Sie auf eine Zeile oder drücken Sie **Enter** darauf, um ihre Quelle in dieser
  Zeile zu öffnen.
- Auf einem Request-Mapping (einer Zeile wie `@/orders -- GET`) fügt **Neue HTTP-Anfrage**
  (die Anfrage-Schaltfläche der Werkzeugleiste oder das Kontextmenü der Zeile) dem
  [HTTP-Client](/docs/http-client) eine Anfrage dafür hinzu: der geöffneten `.http`-Datei, sonst
  einem neuen Tab `requests.http`. Sie geht an `http://localhost:<port>`. Solange die
  App läuft, die Sie aus einer Spring-Boot-Ausführungskonfiguration gestartet haben, ist der Port
  der, den ihr Webserver laut Ausführen-Konsole belegt hat (*Tomcat started on port
  8081*), sodass die Datei eines Profils, ein Argument `--server.port` und ein zufälliger Port
  (`server.port=0`) alle stimmen. Andernfalls ist es der Port, den die App
  aus der Spring-Boot-Ausführungskonfiguration des Fensters bekäme (der gewählten, sonst der
  ersten): ein Argument `--server.port`, eine Option `-Dserver.port` oder eine
  Variable `SERVER_PORT` (ihre eigene oder eine, die die Umgebung von Editora weitergibt), sonst der `server.port` des Projekts für die
  Profile, die sie aktiviert (ihr Feld Profile, ein Argument `--spring.profiles.active`,
  eine Option `-D` oder `SPRING_PROFILES_ACTIVE`; ohne solche das
  `spring.profiles.active` aus `application.properties` oder `.yml`; ganz ohne
  `default`). Eingeschlossene Profile (`spring.profiles.include` oder dasselbe
  Argument, dieselbe Option oder Variable) kommen vor den aktiven, und jedes Profil
  bringt direkt nach sich die Mitglieder seiner Gruppe (`spring.profiles.group.<name>`) mit.
  Wie in Spring Boot schlägt die Datei `application-<profile>` eines Profils `application`, das letzte
  Profil schlägt das erste, eine Datei in `config/` schlägt eine daneben,
  `.properties` schlägt YAML, und ein Dokument einer Datei mit mehreren Dokumenten zählt nur
  für die Profile, die sein `spring.config.activate.on-profile` nennt. Ein
  Platzhalter wie `${PORT:8081}` wird aufgelöst, wie Spring Boot es täte: aus
  den Argumenten, `-D`-Optionen und Variablen der Konfiguration (oder der
  Umgebung, die die App dort erbt, wo sie läuft), dann aus den eigenen Properties der
  Konfigurationsdateien, dann aus seinem Standardwert. Wo sie läuft, bestimmt diese
  Umgebung: dieser Computer bei einem lokalen Projekt; der Host eines
  Remote-Projekts; und bei einer Konfiguration, die auf einer Bereitstellung läuft, der Host dieser
  Bereitstellung, gelesen nur, solange eine Verbindung zu ihm offen ist (Editora meldet sich nie
  nur dafür an und verwendet stattdessen auch nicht die Variablen dieses Computers). 8080, wenn nichts
  einen Port setzt. Ein `POST`, `PUT` oder `PATCH`
  bekommt einen JSON-Body zum Ausfüllen, und eine Pfadvariable wie `{id}` bleibt für
  Sie zum Ersetzen stehen.
- **Aktualisieren** (der Pfeil der Werkzeugleiste) oder **Spring Boot: Struktur aktualisieren**
  (`springBoot.refresh`) fragt den Server erneut für den Tab, auf dem Sie sind. Sie brauchen das selten: Wenn Sie eine Java-Datei speichern,
  fragt das Fenster von selbst erneut und behält den Baum so, wie Sie ihn verlassen haben (Faltung,
  Auswahl, Scrollposition), bis die neue Struktur kommt.

Das Fenster zeigt das Projekt der Datei, die Sie geöffnet haben (bei einem Build mit mehreren Modulen ein Modul),
sonst das Projekt des Fensters. Es startet den Spring-Boot-Server
für das Projekt, wenn er noch nicht läuft. In einem Build mit mehreren Modulen bedient ein
Server, auf dem Stamm des Builds, jedes Modul: Das Werkzeugfenster, die Konfigurationsdateien
der Module und ihre Java-Dateien sprechen alle mit ihm. Ein zweites Fenster auf demselben
Projekt schließt sich diesem Server an, wie es sich jdtls anschließt, statt einen weiteren zu starten;
die Live-Notizen der laufenden App erscheinen in jedem Fenster, das die Datei geöffnet hat. Wenn es nicht geht, sagt es,
warum: Das Projekt ist kein Spring-Boot-Projekt, der Server ist ausgeschaltet oder nicht
installiert (mit **Installieren**), oder dem Ordner wird nicht vertraut.

## Auf der Projektkarte

In einem Spring-Boot-Projekt markiert die [Projektkarte](/docs/project-map-code#spring-beans-on-the-map)
die Dateien, die Spring-Beans deklarieren, mit einem kleinen grünen Punkt, und ihr
Chip **Spring** hebt sie hervor. Ist **Abhängigkeiten der Auswahl zeigen** an,
tönt die Auswahl einer Datei auch die Dateien, mit denen ihre Beans verbunden sind, und die Dateien,
deren Beans sie injizieren. Spring verbindet Beans nach Typ, daher wird ein Controller, der
ein Interface `OrderService` injiziert, so gezeigt, dass er dessen `OrderServiceImpl` verwendet, ohne
Import zwischen beiden.

Die Karte liest das aus dem Index des Spring-Boot-Servers über die Quellen, daher muss die
App nicht laufen. Sie fragt nur einen Server, der für das Projekt bereits läuft,
wie es der Fall ist, sobald eine Java-Datei des Projekts geöffnet ist, und fragt erneut, sobald
sich der Index des Servers für das Projekt ändert, wie nach dem Speichern einer
Java-Datei. Ein geöffnetes Werkzeugfenster Spring Boot zeigt dann ebenfalls die neue Struktur.
Solange der Server läuft, das Projekt aber noch nicht indiziert hat, erscheint der Chip **Spring**
abgeblendet und meldet, dass er auf den Index wartet.

## Für Agenten: spring_beans, spring_mappings, spring_live

Drei schreibgeschützte Werkzeuge lassen einen Agenten Spring-Fragen beantworten, ohne
jede Datei zu lesen. Sie sind sowohl [MCP-Werkzeuge](/docs/mcp) als auch Werkzeuge des
[Editora Agent](/docs/ai):

- **spring_beans** listet die Beans des Projekts aus dem Index des Servers: für jede
  Bean ihr Stereotyp, ihren Typ und ihre Datei, was sie injiziert und mit welcher Bean jede
  Injektion verbunden ist, die Beans, die sie injizieren, und ihre Request-Mappings.
  Eine Injektion, die mit keiner Bean des Projekts verbunden ist, ist ein `@Value`, eine Bean, die Spring
  Boot selbst konfiguriert, oder eine fehlende, was die Frage „Warum wird diese Bean
  nicht injiziert?“ beantwortet.
- **spring_mappings** listet die Request-Mappings: Methode, Pfad, Handler und
  wo er liegt. Es beantwortet „Welcher Endpunkt behandelt `/orders`?“.
- **spring_live** liest die Request-Mappings, Bean-Namen oder die
  Umgebung der laufenden App, wie es der [Tab Laufende App](#the-running-apps-live-data) tut. Seine
  Property-Werte werden maskiert, wie der Actuator sie maskiert.

Die ersten beiden arbeiten auf dem Projekt der aktiven Datei, sonst dem Projekt des Fensters,
und starten den Spring-Boot-Server, wenn er nicht läuft. Die erste
Antwort kann eine Minute dauern, während der Server das Projekt indiziert.

## Zwischen .properties und YAML umwandeln

Bei geöffneter `application.properties` wandelt **Werkzeuge → Spring Boot → .properties in YAML umwandeln**
oder **Spring Boot: .properties in
YAML umwandeln** (`springBoot.propertiesToYaml`) sie in `application.yml` um, mit
denselben Einstellungen: Der Text der Datei wird zum YAML, und die Datei wird umbenannt. **Spring
Boot: YAML in .properties umwandeln** (`springBoot.yamlToProperties`) macht das
Umgekehrte. Jeder Befehl wird nur angeboten, solange eine Datei der Art, aus der er umwandelt,
aktiv ist. Die Umwandlung stammt vom Spring-Boot-Server, wie in VS Code und Eclipse,
und sie ist eine einzige Bearbeitung: **Rückgängig** nimmt sie zurück.

- Kommentare überstehen die Umwandlung nicht. Die neue Datei beginnt mit einem Kommentar, der
  das sagt und alles andere auflistet, was die Umwandlung ändern musste. Ein Beispiel: Ein
  zweimal gesetzter Schlüssel wird zu einer Liste beider Werte.
- Die Datei eines Profils behält ihren Namen: `application-dev.properties` wird zu
  `application-dev.yml`.
- Die Umwandlung bricht ab und sagt das, wenn es bereits eine Datei mit dem neuen Namen gibt.

## Vertrauen

Um den Klassenpfad zu ermitteln, baut der Server das Maven-Modell des Projekts oder sein
Gradle-Modell, wofür die Gradle-Build-Skripte ausgeführt werden. In einem Ordner, dem Sie nicht
[vertraut](/docs/trusted-folders) haben, bleibt eine Spring-Boot-Konfigurationsdatei beim
Server ihrer einfachen Sprache und eine Java-Datei allein bei jdtls, bis Sie dem
Ordner vertrauen (siehe
[Server, die den Build eines Projekts laden](/docs/lsp#servers-that-load-a-projects-build)).

## Einstellungen

**Einstellungen → LSP → Spring Boot** schaltet den Server ein oder aus und enthält seinen
Befehl. Ausschalten schickt Spring-Boot-Konfigurationsdateien zurück an den Server ihrer einfachen
Sprache und überlässt Java-Dateien allein jdtls.
