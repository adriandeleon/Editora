---
title: XML & pom.xml
description: "Der XML-Server lemminx, seine Einstellungen, Arbeiten ohne ihn und der Maven-bewusste Server für pom.xml."
source: e6ec81625364
---

XML-Dateien bekommen ihre Code-Intelligenz von lemminx, eine Maven-`pom.xml` von lemminx mit seiner Maven-Erweiterung.

## Sprachserver

XML-Dateien verwenden **lemminx**, den XML-Sprachserver von Red Hat. Editora installiert
eine feste Version davon (siehe [lemminx installieren](#installing-lemminx)), und eine
`pom.xml` in einem vertrauenswürdigen Ordner bekommt stattdessen den
[Maven-bewussten Server](#pomxml-and-the-maven-server). Sind die Sprachserver
aus (Einstellungen → LSP), fragt die erste XML-Datei, die ein Fenster öffnet,
ob sie eingeschaltet werden sollen, einmal pro Fenster.

Neben `.xml`, `.xsd`, `.xsl` und den anderen üblichen Endungen öffnen sich diese
XML-Dialekte als XML, mit Hervorhebung, Faltung, Kommentaren und dem Sprachserver:
DTDs und ihre Entity- und Moduldateien (`.dtd`, `.ent`, `.mod`),
RELAX NG (`.rng`), XSL-FO (`.fo`), XSpec, Schematron (`.sch`), MSBuild- und
NuGet-Dateien (`.csproj`, `.vbproj`, `.fsproj`, `.props`, `.targets`, `.nuspec`),
`.resx`, XAML, XLIFF (`.xlf`, `.xliff`), Property-Listen (`.plist`), XUL, KML,
GPX, JSP-Tag-Bibliotheken (`.tld`), Java Web Start (`.jnlp`), XMI und DITA
(`.dita`, `.ditamap`). Eine Datei, deren Name keine Sprache verrät und die mit
`<?xml` beginnt (etwa ein `AndroidManifest`), ist ebenfalls XML; siehe
[Wenn der Dateiname nichts verrät](/docs/languages#when-the-file-name-says-nothing).

Fünf dieser Endungen gehören auch zu anderen Formaten, daher öffnet sich eine
`.mod`-, `.sch`-, `.props`-, `.targets`- oder `.fo`-Datei nur dann als XML, wenn ihr Text mit
`<` beginnt (nach eventuellen Leerzeilen oder einer Byte-Order-Mark). Ein Modula-2-Modul oder ein
KiCad-Schaltplan öffnet sich als reiner Text und erreicht den XML-Server nie. Tippen Sie ein `<`
am Anfang einer solchen Datei, wird sie wieder XML; eine Sprache, die Sie selbst gewählt haben, oder
ein Shebang bleibt erhalten.

Die XML-Dateien des Projekts teilen sich einen Server, und alle XML-Dateien außerhalb des
Projekts teilen sich **einen weiteren pro Fenster**, egal in welchem Ordner oder Maven-Modul
sie liegen, statt eines Servers pro Ordner; die Statuszeile nennt dessen Ordner
*Dateien außerhalb des Projekts*. Eine XML-Datei behält den Server bis
**100.000 Zeilen**, auch oberhalb des Limits **Language-Server deaktivieren ab**
(standardmäßig 50.000 Zeilen); ab 200.000 Zeilen (oder 16 MB) öffnet sich jede Datei
im Modus für große Dateien, ohne ihren Sprachserver (siehe
[Leistung](/docs/troubleshooting#performance)).

### Was der XML-Server bietet

- **Validierung** gegen die XSD-, DTD- oder RELAX-NG-Grammatik der Datei. Eine Datei, die
  keine Grammatik nennt, bekommt kein Problem „No grammar constraints“; siehe
  [Dateien ohne Grammatik](#xml-settings).
- **Vervollständigung** der Elemente, Attribute und Aufzählungswerte des Schemas.
  Sie stehen nach `<` und innerhalb eines Elements vorn; *Insert Comment* und *Insert
  CDATA* stehen am Ende.
- **Gehe zur Definition** und Ctrl/Cmd-Klick auf ein `schemaLocation`, eine DOCTYPE-System-ID
  oder ein `xml-model`-href öffnet dieses Schema oder diese DTD, und auf dem `href`
  eines `xsl:include` oder `xsl:import` (oder eines XInclude-`xi:include`) öffnet es
  diese Datei, aufgelöst relativ zum Ordner des Dokuments. Ein prozentkodiertes href
  (`sub%20dir/lib.xsl`), eine `file:`-URI und ein XInclude im Standard-Namensraum
  funktionieren ebenfalls, ebenso `file://localhost/…` und ein href mit einer `?query`. Auf einem
  `schemaLocation` innerhalb einer XSD (`xs:include`, `xs:import`) öffnet es das
  eingebundene Schema. Fehlt die Datei, die ein Verweis nennt (ein Include, ein Schema-Ort,
  ein DOCTYPE), sagt die Statuszeile *lib.xsl existiert nicht*. Auf einem
  Element oder Attribut, das an eine XSD gebunden ist, springt es zur Deklaration in der XSD.
  Eine `pom.xml` auf dem Maven-Server bekommt dasselbe: F12 auf ihrem Schema-Ort oder
  auf einem Element, das die Maven-Erweiterung nicht behandelt, springt zum POM-Schema.
- **Dokumentation anzeigen** und **Problem am Cursor zeigen** zeigen das ganze Problem
  an der Cursorposition über jeder Dokumentation, einschließlich der Liste von lemminx mit den
  Elementen oder Werten, die dort erlaubt sind.
- **Dokument formatieren** formatiert über den Server, mit den XML-Standardwerten von VS Code
  unter den [Einstellungen unten](#xml-settings): Bis zu zwei
  Leerzeilen hintereinander bleiben erhalten, ein Start-Tag, das über mehrere Zeilen geschrieben ist
  (etwa der `<project>`-Kopf einer POM), behält seine Zeilenumbrüche, wobei die Folgezeilen
  um zwei eingerückt werden, und Kommentare und CDATA bleiben, wie sie geschrieben sind. Folgen von
  Leerzeichen und Zeilenumbrüchen im Text eines Elements werden zusammengefasst, es sei denn, das
  Element steht unter **Text unverändert lassen in** oder hat
  `xml:space="preserve"`.
- **Tab** rückt die aktuelle Zeile so ein, wie der Server sie formatieren würde,
  auch mit dem Cursor im Start-Tag eines Elements. Gibt der Server keine
  Antwort, rückt Tab so ein wie ohne Server.
- **Schnellkorrekturen.** In einer Datei ohne Grammatik schreiben die Korrekturen *Generate … and
  bind* von lemminx (XSD, DTD oder RelaxNG) die Grammatikdatei neben das Dokument
  und binden das Dokument mit `xsi:noNamespaceSchemaLocation`, einem DOCTYPE
  oder `xml-model` daran. Diese Korrekturen werden nur angeboten, solange
  [Dateien ohne Grammatik](#xml-settings) etwas meldet; **XML: Grammatik
  erzeugen…** bietet sie unabhängig von dieser Einstellung an. *Bind to existing
  grammar/schema* tut dasselbe wie **XML: An Grammatik binden…**. Eine Korrektur, die sich nicht
  anwenden lässt, schließt jeden Tab, den sie geöffnet hat. Erzeugte Grammatiken und Korrekturen werden
  wie die Datei eingerückt, so wie sie jetzt eingerückt ist, nicht wie beim Öffnen.
  *Minify XML* wird nicht als Korrektur für ein Problem angeboten; es steht unter Generate
  und in den Code-Aktionen einer Zeile ohne Problem.
- **Umbenennen** meldet, dass es nicht umbenennen kann, wo der Server ablehnt, statt
  einen Dialog zu öffnen, der nichts tut.
- **Code-Lenses** auf XSD- und DTD-Deklarationen zählen deren Referenzen, wenn
  Code-Lenses an sind. Sie werden erneut abgefragt, wenn der Server meldet, dass sie sich geändert haben,
  zum Beispiel nachdem Sie die XML-Kataloge geändert haben.

Vier Befehle der Palette gehören dazu:

| Befehl | Was er tut |
| --- | --- |
| **XML: Datei erneut validieren** | Validiert die Datei erneut, nachdem sich ihr Schema oder ihre DTD auf der Festplatte geändert hat. Funktioniert auch mit einer `pom.xml` auf dem Maven-Server. |
| **XML: Alle offenen Dateien erneut validieren** | Vergisst die zwischengespeicherten Grammatiken und validiert jede offene XML-Datei erneut. |
| **XML: An Grammatik binden…** | Wählt eine XSD-, DTD- oder RELAX-NG-Datei und bindet das Dokument dann mit einem Schema-Ort (`xsi:noNamespaceSchemaLocation` oder `xsi:schemaLocation`), einem DOCTYPE oder einer `<?xml-model?>`-Anweisung daran. Nur lokale Dateien. Ein Schematron-`xml-model` enthält Regeln, keine Grammatik, und zählt daher nicht als Bindung. |
| **XML: Grammatik erzeugen…** | Bittet den Server um eine aus der Datei erzeugte Grammatik (eine XSD, eine DTD oder RELAX NG, gebunden über einen Schema-Ort, einen DOCTYPE oder `xml-model`), lässt Sie eine wählen, schreibt sie dann neben die Datei und bindet die Datei daran. Nur lokale Dateien mit einem Wurzelelement. Eine XSD lässt sich in jedem Ordner erzeugen, vertrauenswürdig oder nicht: Editora liefert das W3C-Schema mit, das lemminx dafür braucht. Einer Datei, die schon einen DOCTYPE hat, wird kein zweiter angeboten. |

Beide Bindungsbefehle lassen eine Datei, die schon gebunden ist, in Ruhe: Die Statuszeile
sagt, woran und wodurch sie gebunden ist (einen externen DOCTYPE, ein
`xml-model` oder einen Schema-Ort an der Wurzel); entfernen Sie diese Bindung also zuerst.
Ein DOCTYPE, der nur eine interne Teilmenge enthält, ist keine Bindung; eine DTD wird dann
mit `xml-model` gebunden statt mit einem zweiten DOCTYPE. Bei einem Dokument, dessen Wurzelelement
in einem Namensraum liegt, fallen die beiden XSD-Optionen weg: Das Schema, das lemminx
erzeugt, hat keinen Namensraum und würde das Dokument sofort durchfallen lassen.

Ein Schema, eine DTD oder eine RELAX-NG-Datei, die außerhalb von Editora geändert wird (anderswo bearbeitet,
von einem Build neu erzeugt oder durch einen Pull oder Checkout geändert), validiert die offenen
XML-Dateien, die sie verwenden, erneut, auch wenn ihr Ordner im Projektbaum zugeklappt ist,
wenn das Schema selbst in einem Hintergrund-Tab offen ist und nachdem Sie es neu laden.

![config.xml mit einem vertippten End-Tag in Zeile 11 und das Fenster Probleme mit dem Fehler des XML-Servers: The element type author must be terminated by the matching end-tag </author> (ETagRequired); die Statusleiste zeigt LSP: lemminx](/screenshots/docs/xml-problems.png "Ein Wohlgeformtheitsfehler von lemminx, im Editor und in Probleme.")

### XML-Einstellungen

Die Karte **XML** unter **Einstellungen → LSP** enthält die Einstellungen des Servers, unter
drei Überschriften: **Validierung**, **Formatierung (XML-Server)** und **Struktur**.
Eine Suche in den Einstellungen, die eine Zeile findet, zeigt auch deren Überschrift. Editora sendet sie,
wenn der Server startet (auch der Maven-Server für `pom.xml` bekommt sie), und eine
Änderung erreicht den laufenden Server ohne Neustart.

| Einstellung | Auswahl | Standard |
| --- | --- | --- |
| **Schemas herunterladen** | Nie · Nur in vertrauenswürdigen Ordnern · Immer | Nur in vertrauenswürdigen Ordnern |
| **Dateien ohne Grammatik** | Nichts · Hinweis · Warnung | Nichts |
| **XML-Kataloge** | OASIS-Katalogdateien, durch Semikolons getrennt | keine |
| **Schema-Zuordnungen** | `pattern=schema`-Einträge, durch Semikolons getrennt | keine |
| **Langen Text beim Formatieren umbrechen** | an · aus | aus |
| **Text unverändert lassen in** | Elementnamen, durch Semikolons getrennt | `xsl:text`, `xsl:comment`, `xsl:processing-instruction`, `literallayout`, `programlisting`, `screen`, `synopsis`, `pre`, `xd:pre` |
| **Attribute beim Formatieren** | Wie geschrieben lassen · Eines pro Zeile · Eines pro Zeile, am ersten ausgerichtet | Wie geschrieben lassen |
| **Leere Elemente beim Formatieren** | Wie geschrieben lassen · Zu `<a/>` zusammenfassen · Zu `<a></a>` erweitern | Wie geschrieben lassen |
| **Leerzeichen vor />** | an (`<a />`) · aus (`<a/>`) | an |
| **Element-Limit der Struktur** | eine Zahl | 5.000 |

- **Schemas herunterladen** legt fest, ob lemminx die XSDs, DTDs und
  RELAX-NG-Grammatiken, die eine Datei nennt (`xsi:schemaLocation`, DOCTYPE, `xml-model`),
  aus dem Internet laden darf, auch über unverschlüsseltes http. Mit *Nur in vertrauenswürdigen Ordnern* bekommt eine
  Datei in einem [vertrauenswürdigen Ordner](/docs/trusted-folders) ihre
  Schemas, und wer einem Ordner vertraut, schaltet die Downloads für ihn ein. Dateien außerhalb des
  offenen Projekts liegen nie in einem vertrauenswürdigen Ordner. Wurde ein Schema nicht heruntergeladen,
  weil dem Ordner der Datei nicht vertraut wird, sagt die Datei das mit einer
  Schaltfläche **Ordner vertrauen**, und die Statuszeile nennt **Arbeitsbereich: Diesem Ordner
  vertrauen** und diese Einstellung. Vertrauen schaltet den Download ohne Neustart ein.
  Die Statuszeile nennt nur, was helfen würde: die Einstellung, wenn sie auf *Nie* steht,
  und für eine Datei außerhalb des Projekts das Öffnen ihres Ordners als Projekt.
  Externe Entitäten werden nie aufgelöst.
- **Dateien ohne Grammatik**: Ein Hinweis wird im Fenster Probleme ebenso aufgeführt
  wie eine Warnung.
- **XML-Kataloge** bilden Schema- und DTD-Adressen auf lokale Kopien ab, sodass sie
  ohne Downloads funktionieren. Ein relativer Pfad wird im Stammordner jedes Projekts
  gesucht.
- **Schema-Zuordnungen** binden Dateien nach Namen an eine Grammatik, zum Beispiel
  `*.myconf.xml=schemas/myconf.xsd`. Ein Muster ohne Ordner passt auf den
  Dateinamen in jedem Ordner, und ein relativer Schemapfad liegt unter dem Stammordner
  des Projekts. Ein relativer Pfad gilt also nur für Dateien im offenen Projekt;
  Dateien außerhalb bekommen die Zuordnungen, deren Schema ein absoluter Pfad oder eine
  URL ist. Dasselbe gilt für einen relativen Katalogpfad.
- **Langen Text umbrechen** bricht Text und lange Tags an der Füllspalte des Editors um
  (der Spalte, an der *Absatz umbrechen* den Text umbricht). Aus wird nichts umgebrochen, aber Folgen von
  Leerzeichen und Zeilenumbrüchen im Text eines Elements werden trotzdem zusammengefasst. Die Einrückung
  folgt immer der der Datei.
- **Text unverändert lassen in** nennt die Elemente, deren Text der Server nie
  neu umbricht: standardmäßig `xsl:text` aus XSLT und seine Geschwister sowie die wörtlichen
  Elemente aus DocBook und HTML wie `pre` und `programlisting`. Ein Element mit
  `xml:space="preserve"` bleibt immer, wie es geschrieben ist. Eine leere Liste bricht
  den Text jedes Elements neu um.
- Die Einstellungen **Attribute**, **Leere Elemente** und **Leerzeichen vor />** gelten
  wie Umbrechen nur über den Server.
- **Element-Limit der Struktur** begrenzt, wie viele Elemente Struktur und Faltung
  für eine Datei auflisten, mit oder ohne Server. Erreicht eine Datei das Limit, nennt die
  Statuszeile diese Einstellung. Öffnen Sie die Datei erneut, damit ein neues Limit gilt.

Die Schemas, die lemminx herunterlädt, liegen in `cache/lemminx` unter dem
Konfigurationsordner von Editora, nicht in `~/.lemminx`, und der Einstellungsexport lässt sie aus.
Die Zeile **XML-Schema-Cache** in [Doctor](/docs/doctor) zeigt ihre
Größe und ihren Ordner, mit **Leeren**.

### Ohne den XML-Server

- **Dokument formatieren** funktioniert bei XML weiterhin: Ein integrierter Formatierer setzt ein Element
  pro Zeile, in der eigenen Einrückung der Datei. Text, CDATA und
  `xml:space="preserve"`-Inhalt bleiben genau so, wie sie geschrieben sind, bis zu zwei Leerzeilen
  hintereinander bleiben erhalten, ein Kommentar in der Zeile dessen, worauf er folgt, bleibt
  dort, und der Cursor bleibt auf dem Zeichen, auf dem er stand. Eine Datei, deren Tags nicht
  verschachtelt sind, bleibt unverändert, mit einer Meldung „nicht wohlgeformt“. Er formatiert im
  Hintergrund, sodass eine große Datei das Fenster nicht einfriert. Wechseln Sie währenddessen
  den Tab, landet das Ergebnis trotzdem in dieser Datei, und die Statuszeile nennt
  sie; bearbeiten Sie die Datei währenddessen, wird nichts geändert, und die Statuszeile
  sagt, dass Sie es erneut ausführen sollen. Dokument formatieren auf derselben Datei, während sie formatiert wird, meldet
  das; ein anderer Tab kann gleichzeitig formatieren. Im Modus für große Dateien fragt er zuerst
  (*big.xml formatieren?*), bevor er formatiert, wenn sich die Zeilenzahl dadurch mehr als
  verdoppeln würde. Dieser Formatierer ignoriert die Formatierungseinstellungen oben,
  die nur über lemminx gelten.
- **Struktur** listet jedes Element auf, Blätter eingeschlossen, benannt nach seinem qualifizierten
  Namen und seinem Attribut `name`, `id`, `match` oder `ref`, zum Beispiel
  `xs:element name="note"` oder `xsl:template match="/"`. Mit dem Server zeigt die
  Gliederung nur das Dokument, ohne die Zeilen *Grammars* von lemminx.
- **Eine DTD** (`.dtd`, `.ent`, `.mod`) listet ihre Deklarationen in Struktur auf: jedes
  Element mit seinen Attributen, dann ihre Entitäten (`&name;` und `%name;`) und
  Notationen. Kommentare und `IGNORE`-Abschnitte werden übersprungen. Mit dem Server
  wird die eigene Gliederung von lemminx verwendet. Eine DTD hat keine XML-Baumvorschau.
- **HTML/XML-Tags automatisch schließen**: Tippen Sie aus Gewohnheit das schließende Tag nach dem,
  das Editora eingefügt hat (`x</from>`), wird es übersprungen, statt ein zweites zu schreiben,
  aber nur, wenn es das End-Tag des Elements ist, das Sie schließen. Das Tippen von
  `</b>` in `<p>Hello <b>world|</p>` schreibt `</b>` vor das `</p>`, und ein
  Tippfehler wie `</itme>` wird zu einem eigenen Tag, statt das End-Tag danach
  umzubenennen. Während es das End-Tag überspringt, wirkt jede Taste auf das, was Sie
  getippt haben, nicht auf das End-Tag: Backspace, Ctrl/Shift/Alt+Backspace, Delete,
  Enter, Tab, ein Einfügen und die Emacs-Löschbefehle (Kills). Ein Leerzeichen vor `>` ist kein Problem, und
  eine Bewegung des Cursors beendet das Überspringen. Dasselbe gilt in HTML, wo Tag-Namen
  ohne Rücksicht auf Groß- und Kleinschreibung passen. Ist automatisches Umbenennen an, lassen die Emacs-Wortlöschbefehle (M-DEL, M-d) auf
  einem Tag-Namen den Cursor in diesem Tag, sodass das erneute Tippen des Namens eines schließenden Tags
  sein eigenes Element umbenennt.

### lemminx installieren

**Installieren…** auf der XML-Karte, das Banner auf einer XML-Datei oder **Installieren: Sprachserver…**
installiert **lemminx 0.31.2**, den nativen Build aus der Version vscode-xml 0.29.3
von Red Hat auf GitHub (etwa 17 MB). Sowohl der Download als auch das
Programm darin werden gegen die SHA-256 geprüft, die die Version veröffentlicht. Dem
installierten Server wird eine Anfrage gestellt, bevor er behalten wird. Einstellungen und
[Doctor](/docs/doctor) zeigen, welches lemminx läuft, und Doctor
bietet **Aktualisieren…** an, wenn ein späteres Editora auf ein neueres wechselt.

Die Installation lässt den XML-Befehl in den Einstellungen leer, und ein leerer Befehl startet
Editoras eigene Kopie vor allem, was in Ihrem `PATH` liegt. **Auf Standard zurücksetzen** oder
von einem anderen Rechner importierte Einstellungen halten ihn daher verbunden.

Das Banner wird nicht angeboten, solange der XML-Server ausgeschaltet ist. Zeigt der XML-Befehl,
den Sie gesetzt haben, auf ein Programm, das fehlt, öffnet es die Einstellungen, statt
darüber zu installieren.

Der native Build von lemminx braucht unter Linux **glibc 2.34** oder neuer. Auf einem älteren
System sagt Installieren das und installiert nichts; ist der
[Maven-Server für `pom.xml`](#pomxml-and-the-maven-server)
installiert, verwenden XML-Dateien stattdessen dessen Java-lemminx, angezeigt als *Java-lemminx
0.30.1 (Ausweichlösung)* in Einstellungen und Doctor. Diese Ausweichlösung ist reines XML: Sie lädt
nie die Maven-Erweiterung, sodass eine POM in einem nicht vertrauten Ordner bei Schema allein bleibt,
und sie validiert und vervollständigt auch RELAX NG. Editora entfernt die Signaturdateien
aus den JARs des Servers, wenn es sie installiert (und repariert eine frühere
Installation beim nächsten Start), was die RELAX-NG-Unterstützung braucht. Ein eigener
XML-Befehl, der lemminx-maven laden würde, wird nicht gestartet: Die Statusleiste
sagt warum, Einstellungen → LSP zeigt es als Problem und Doctor als Fehler.
Das Aktualisieren des Maven-Servers stoppt auch XML, solange XML auf dessen Java-lemminx läuft. Ein Server, der
gleich nach dem Start beendet wird, zeigt seine eigene Fehlermeldung in Statuszeile, Einstellungen und
Doctor statt *gefunden* und *OK*.

### pom.xml und der Maven-Server

Eine `pom.xml` bekommt den **Maven-bewussten Server**: JVM-lemminx plus die
Erweiterung lemminx-maven, angezeigt als **lemminx-maven** in Einstellungen, Doctor und
Statusleiste. Er bietet Vervollständigung für Abhängigkeiten, Plug-ins und GAV, Vervollständigung von
`<scope>`, `<packaging>`, Phasen, Goals und Parametern in der `<configuration>` von Plug-ins,
Hover mit der verwalteten Version einer Abhängigkeit und dem Ort, an dem sie verwaltet wird,
Gehe zur Definition auf Parents, Properties, Modulen und Plug-ins, Mavens eigene
Prüfungen (ein Artefakt, das sich nicht auflösen lässt, eine fehlende oder doppelte verwaltete
Version, ein fehlendes Modul) und Refactorings wie *Extract as new property*.
Alle anderen XML-Dateien behalten das schnelle native lemminx, und die
[XML-Einstellungen](#xml-settings) gelten für beide.

Er läuft auf dem **Standard-JDK**, das unter Einstellungen → Build-Werkzeuge gewählt ist (sonst auf dem `java` in Ihrem `PATH`), für Installieren… ebenso wie für den
Server selbst. Sein Stamm ist die äußerste POM einer zusammenhängenden Kette, sodass ein
Reaktor mit mehreren Modulen von einer JVM bedient wird: im offenen Projekt, ohne
Projekt geöffnet und für ein Maven-Projekt neben dem offenen. Die Statusleiste meldet
*geladen und bereit* erst, wenn der Server seine eigene Maven-Initialisierung als
abgeschlossen meldet, denn er beantwortet den Handshake lange bevor er eine Anfrage beantworten kann. Seine
Diagnosen sind nach dem Server benannt, der Hinweis „resource is downloading“ des Schemas
wird als Information statt als Fehler angezeigt, und `${…}`-Property-Einträge
fehlen in einer Artefakt-Vervollständigung, es sei denn, Sie haben `$` getippt.

**Ordnervertrauen.** Um das Maven-Modell einer POM zu bauen, lädt lemminx-maven die
Parents, BOMs, Plug-ins und Erweiterungen, die die POM nennt, aus den Repositorys, die die
POM nennt, und lädt Plug-in-Code in seine JVM. Daher bedient es eine POM nur in einem
[vertrauenswürdigen Ordner](/docs/trusted-folders): Dem Ordner, auf dem es laufen würde
(der Spitze des Reaktors), muss vertraut werden. Jede andere `pom.xml` wird mit dem
reinen XML-Server bearbeitet, der sie gegen das mitgelieferte POM-Schema validiert und
vervollständigt, und ihr Tab sagt *Maven-bewusstes Bearbeiten ist aus, bis Sie diesem
Ordner vertrauen.* mit **Ordner vertrauen** und **Nicht jetzt**. **Ordner vertrauen** oder
**Arbeitsbereich: Diesem Ordner vertrauen** aus der Palette fragt zuerst nach (Abbrechen ist die
Vorgabe) und vertraut dann dem offenen Projekt, wenn die Datei darin liegt, sonst dem
eigenen Reaktor der POM. Für jede andere Datei außerhalb des Projekts vertraut es nichts:
Öffnen Sie zuerst den Ordner dieser Datei als Projekt. In jedem Fenster wechseln dann die offenen
POMs des Ordners, Hintergrund-Tabs eingeschlossen, sofort zum Maven-Server. Wird dieses
Vertrauen widerrufen (Einstellungen → Erweitert → Vertrauenswürdige Ordner), stoppt der Maven-Server für
den Ordner, und seine POMs wechseln mit ihren Diagnosen zurück zum XML-Server.
Solange der Maven-Server nicht installiert ist, bietet eine POM in einem nicht vertrauten Ordner stattdessen
an, ihn zu installieren, und sagt dabei, dass er nur in Ordnern läuft, denen Sie vertrauen.

**Mitgelieferte POM-Schemas.** Editora liefert die Maven-POM-Schemas 4.0.0 und 4.1.0 mit
und übergibt beiden XML-Servern auf diesem Rechner einen Katalog dafür, vor Ihren
eigenen Katalogen. Eine POM, die `maven-4.0.0.xsd` nennt (über http oder https, oder das ältere
`maven-v4_0_0.xsd`), validiert und vervollständigt daher bei ausgeschalteten Schema-Downloads,
in einem nicht vertrauten Ordner oder außerhalb jedes Projekts. Die Kopien liegen in `cache/schemas` unter
dem Konfigurationsordner von Editora; **Leeren** auf dem XML-Schema-Cache in Doctor lässt sie stehen.

**Vervollständigung** listet die Artefakte in Ihrem lokalen Repository (`~/.m2`). **Beim
Vervollständigen von pom.xml-Koordinaten Maven Central durchsuchen**, auf der Karte des Servers unter
Einstellungen → LSP und standardmäßig aus, fragt beim Tippen zusätzlich search.maven.org, sodass
das Getippte dorthin gesendet wird; vorab wird nichts heruntergeladen. Eine Änderung der
Einstellung startet den Server neu. Editora teilt dem Server mit, welches lokale Repository
er verwenden soll, und erweitert dabei `${env.…}` und Systemeigenschaften in `<localRepository>` so wie
Maven. lemminx-maven bewahrt, was es auflöst, in `.lemminx-maven` neben
diesem Repository auf: standardmäßig `~/.m2/.lemminx-maven` oder neben dem Ordner, den
`<localRepository>` in `~/.m2/settings.xml` nennt. Vervollständigungen für `${env.*}`-Properties
listen die Variablennamen, zeigen aber nie ihre Werte. [Doctor](/docs/doctor) führt es als
**Artefaktspeicher von lemminx-maven** mit **Leeren**.

**Die Installation.** Solange der Maven-Server nicht installiert ist, bietet eine `pom.xml` in einem
vertrauenswürdigen Ordner ihn in einem Banner an, das sagt, was er bietet, mit **Installieren**
und **Nicht jetzt**. Installieren lädt lemminx-maven 0.12.0 und die drei Bibliotheken,
die sein Paket auslässt (Guava, Commons Lang und jsoup), insgesamt etwa 16 MB, aus
dem Eclipse-Repository und von Maven Central, jeweils festgelegt per Version und Prüfsumme,
in einen Ordner. Dann startet es den Server und stellt ihm eine Hover-Anfrage, bevor
es die Installation behält. Ein Server, der nicht antworten kann, wird mit dem Grund abgelehnt,
und die vorherige Installation bleibt bestehen. Zeigt der Befehl, den Sie für den
Server gesetzt haben, auf ein Programm, das fehlt, bietet das Banner stattdessen **Einstellungen…**
an. Die Installation lässt den Befehl in den Einstellungen leer, und ein leerer Befehl
startet Editoras eigene Kopie, sodass **Auf Standard zurücksetzen** sie behält.

Ein Ordner, dem eines der JARs fehlt oder dessen jsoup keine Version 1.14 ist,
zählt nicht als installiert: `pom.xml` fällt auf den XML-Server zurück, die Karte unter Einstellungen →
LSP zeigt *lemminx-maven: unvollständig — Installieren… repariert es*, und
[Doctor](/docs/doctor) nennt die fehlenden JARs neben einer Schaltfläche
**Installieren…**. Ein Klick darauf repariert den Ordner. Installieren legt jsoup
1.14.3 hinein, die Linie, die der Dokumentations-Renderer des Servers braucht; mit einem neueren jsoup
schlägt jeder Hover auf einem im Schema dokumentierten Element fehl.

**Während Sie eine POM bearbeiten:**

- **Struktur** benennt ein `dependency`, `plugin`, `exclusion` oder `extension` nach
  seinem `groupId:artifactId` und ein `profile`, `execution`, `repository` oder
  `pluginRepository` nach seiner `id`, auf dem Maven-Server wie auf dem XML-Server.
- **Hover** auf einem Plug-in oder einer Abhängigkeit verlinkt auf die POM, in der es verwaltet wird;
  der Link öffnet diese POM an der verwaltenden Zeile. Jeder `file:`-Link,
  der auf `#L28` oder `#L28,22` endet, öffnet die Datei an dieser Zeile und Spalte, es sei denn,
  eine Markdown-Überschrift hat denselben Namen.
- ***Extract as new property in parent*** funktioniert mit geöffneter oder
  geschlossener Parent-POM. Hat die Parent-POM ungespeicherte Änderungen oder hat sie sich seit der
  Anfrage auf der Festplatte geändert, wird die Bearbeitung mit einem Grund abgelehnt; speichern Sie sie und versuchen Sie es erneut.
- Eine **fehlerhafte POM** (eine, die auf der Festplatte kein wohlgeformtes XML ist) würde die
  Abhängigkeits-Vervollständigung von lemminx-maven überall stoppen, sodass nur *Insert
  Comment* und *Insert CDATA* angeboten würden. Editora nimmt eine solche POM stattdessen aus dem
  Arbeitsbereich des Maven-Servers, sodass die Vervollständigung von groupId, artifactId und version
  weiter funktioniert, und die Statusleiste nennt sie: *broken/pom.xml ausgelassen (kein
  wohlgeformtes XML, Zeile 11)…*. Es prüft die Dateien, die der Maven-Server liest:
  `pom*.xml`, `*pom.xml` und `*.pom` bis zu zehn Ordner tief, `node_modules` und
  `build` eingeschlossen, aber keine versteckten Ordner und nicht `target`. Editora handelt nur, wenn
  der Maven-Server selbst den Fehler meldet, sodass eine ehrliche leere Antwort
  nichts ändert.
- lemminx-maven scheitert auch an manchen POMs, die wohlgeformtes XML sind: ein Tag, das
  doppelt vorkommt oder falsch geschrieben ist, oder ein DOCTYPE, der Entitäten deklariert, unter einem Parent, den es
  offline nicht auflösen kann. Dann sagt die Statusleiste einmal, dass die Maven-Vervollständigung
  aus ist, und nennt die vermutliche POM und Zeile, zum Beispiel *…vermutlich
  dup/pom.xml (`<dependencies>` kommt doppelt vor, Zeile 13)*; das Anwendungsprotokoll enthält
  die eigene Meldung des Servers.
- Sobald diese POM repariert ist (in Editora gespeichert oder durch einen Checkout oder einen anderen
  Editor repariert, in einem beliebigen Ordner), startet Editora den Maven-Server nur für dieses
  Projekt neu, und seine offenen POMs wechseln sofort zum neuen Server. Der Maven-Server
  jedes Projekts meldet *geladen und bereit* für sich.
- **XML: Datei erneut validieren** validiert die POM erneut.
