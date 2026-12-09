---
title: HTTP-Client
description: "HTTP-Anfragen aus .http- und .rest-Dateien senden, mit Umgebungen, Variablen und verketteten Anfragen."
source: 4f93c48e1fad
---

Öffnen Sie eine `.http`- oder `.rest`-Datei und klicken Sie auf das grüne ▶ neben einer Anfrage, um sie
zu senden. Dafür wird der eingebaute HTTP-Client des JDK verwendet, es muss also kein externes Werkzeug
installiert werden. Der HTTP-Client ist **standardmäßig an**; sein Schalter ist der Abschnitt HTTP-Client
unter **Einstellungen → Web** (oder `view.toggleHttpClient`).

Das Dateiformat ist das HTTP-Anfrageformat von JetBrains, plus etwas Syntax aus der Erweiterung VS
Code REST Client (`$dotenv`, `$processEnv`, `$datetime`, `$shared` und
`{{name.response…}}`-Verweise).

## Anfragen schreiben

Trennen Sie Anfragen durch eine Zeile `###`. Eine Anfrage ist eine Methode und eine URL, gefolgt von
Headern und einem optionalen Body, der durch eine Leerzeile von den Headern getrennt ist:

```http
### Get a user
GET https://api.example.com/users/42
Accept: application/json

### Create one
POST https://api.example.com/users
Content-Type: application/json

{ "name": "Ada" }
```

- **Die Anfragezeile.** Die Methode kann in beliebiger Schreibweise stehen (`get` wird als `GET` gesendet), und
  eigene Methoden wie `PROPFIND` oder `QUERY` werden so gesendet, wie sie geschrieben sind. Eine Zeile mit
  nur einer URL ist ein `GET`. Eine URL ohne Schema bekommt `http://`, und
  `GET /path` mit einem Header `Host:` nimmt seinen Host aus diesem Header. Eine Query kann
  auf eingerückten Zeilen weitergehen, die mit `?` oder `&` beginnen. `HTTP/1.1` oder `HTTP/2` am
  Ende der Zeile wählt das Protokoll; ohne das verwenden `http://`-Anfragen
  HTTP/1.1, und `https://`-Anfragen handeln HTTP/2 aus.
- **Header.** Eine eingerückte Zeile unter einem Header setzt seinen Wert fort. Ein Header `Host`
  kann gesetzt werden, um einen virtuellen Host über die IP zu erreichen.
- **Kommentare.** Zeilen, die mit `#` oder `//` beginnen, sind Kommentare, auch in einem Body:
  Sie werden nicht gesendet. Um solche Zeilen zu senden, legen Sie den Body in eine Datei und verwenden
  `< ./file` (siehe [Verkettung, Bodys und Authentifizierung](#chaining-bodies-and-auth)).
- **Ein wörtliches `{{`.** Schreiben Sie `\{{`, um `{{` als Text zu senden (etwa in einem Vorlagen-Body);
  cURL aus Zwischenablage importieren schreibt jedes `{{` eines eingefügten Befehls auf diese Weise, sodass eingefügter Text
  nie Ihre Variablen liest.
- **Nicht unterstützt.** `GRAPHQL`-, `WEBSOCKET`- und `GRPC`-Anfragen werden als
  nicht unterstützt gemeldet und nicht gesendet. JavaScript-Pre-Request-Skripte (`< {% … %}`) und
  Antwort-Handler (`> {% … %}`) laufen: siehe
  [Tests und Antwort-Handler](/docs/http-client-scripts).

### Direktiven

Kommentarzeilen über der Anfragezeile setzen Optionen für diese Anfrage:

| Direktive | Wirkung |
| --- | --- |
| `# @name login` | Benennt die Anfrage, für die [Verkettung](#naming-a-request) |
| `# @no-redirect` | Weiterleitungen nicht folgen |
| `# @no-cookie-jar` | Keine Cookies senden oder behalten |
| `# @no-auto-encoding` | Die URL genau so senden, wie sie geschrieben ist |
| `# @no-log` | Die Antwort aus dem gespeicherten [Verlauf](/docs/http-client-responses#history) heraushalten |
| `# @timeout 5 s` | Aufgeben, wenn der Server so lange schweigt |
| `# @connection-timeout 2 s` | Den Verbindungsaufbau nach dieser Zeit aufgeben |
| `# @assert status == 200` | Die Antwort prüfen (siehe [Prüfungen ohne JavaScript](/docs/http-client-scripts#checks-without-javascript)) |
| `# @capture token = $.token` | Einen Wert der Antwort als `{{token}}` behalten |

Zeitlimits nehmen `ms`, `s` oder `m`; eine Zahl allein bedeutet Sekunden. Ohne sie bekommt eine
Verbindung 15 s, die Antwort-Header 60 s und der ganze Body 5 Minuten.

## Variablen und Umgebungen

`{{name}}` wird durch den Wert einer Variablen ersetzt, in der URL, den Headern, dem Body und
in `>>`-Pfaden. Variablen kommen aus:

- **`@name = value`-Zeilen** in der Datei. Eine Deklaration gilt für die Anfragen
  darunter; eine spätere mit demselben Namen übernimmt ab dort.
- **Umgebungen**, definiert in `http-client.env.json`, mit Geheimnissen in
  `http-client.private.env.json` (halten Sie diese aus Git heraus). Editora liest sie
  aus dem Ordner der Anfragedatei oder dem nächsten Ordner darüber, bis zum Stamm des geöffneten
  Projekts, sonst bis zum Stamm des Git-Repositorys (oder Mercurial-, Subversion-Repositorys) der Datei;
  außerhalb eines Repositorys zählt nur der eigene Ordner der Datei. Wählen Sie eine aus, wie
  unter [Eine Umgebung wählen](#choosing-an-environment) beschrieben; die Liste enthält auch
  Umgebungen, die nur in der privaten Datei definiert sind. Ein Abschnitt `$shared` gilt
  für jede Umgebung. Die private Datei hat Vorrang
  vor der öffentlichen, und eine benannte Umgebung hat Vorrang vor `$shared`. Verschachtelte
  Objekte erreichen Sie mit Punkten (`{{client.host.url}}`) oder Indizes
  (`{{users[0].name}}`), und ein Wert darf auf einen anderen Umgebungswert verweisen
  (nicht auf die `@var`-Zeilen der Datei). Die Dateien dürfen `//`-Kommentare und abschließende
  Kommas enthalten; eine, die sich nicht lesen lässt, wird im Umgebungsmenü, in den
  Warnungen der Antwort und in den Editor-Markierungen genannt.
- **Dynamische Variablen**: `{{$uuid}}`, `{{$timestamp}}`, `{{$isoTimestamp}}`,
  `{{$randomInt}}` (oder `{{$randomInt 1 10}}`), `{{$random.integer(1, 100)}}`,
  `{{$random.float}}`, `{{$random.alphabetic(8)}}`,
  `{{$random.alphanumeric(8)}}`, `{{$random.hexadecimal(8)}}`,
  `{{$random.email}}` und `{{$datetime iso8601}}` /
  `{{$localDatetime "DD-MM-YYYY" -1 d}}` mit einem Format (`iso8601`, `rfc1123` oder einem Day.js- oder Java-Muster;
  setzen Sie in Day.js wörtlichen Text in `[brackets]`, da ein unbekannter Buchstabe
  gemeldet wird) und einem optionalen Versatz (`y`, `M`, `w`, `d`, `h`, `m`, `s`, `ms`).
  `{{$timestamp}}`, `{{$isoTimestamp}}` und `{{$datetime}}` sind in UTC, wo auch immer
  Sie sind; `{{$localDatetime}}` verwendet Ihre Zeitzone.
- **Ihr System**: `{{$env.NAME}}` oder `{{$processEnv.NAME}}` liest eine
  Umgebungsvariable, und `{{$dotenv.NAME}}` liest eine `.env`-Datei neben der
  Anfragedatei (eine reguläre Datei von höchstens 1 MB in diesem Ordner; ein Link, der
  anderswohin führt, wird nicht gelesen).

Eine Variable, die sich nicht auflösen lässt (ein Tippfehler, keine Umgebung ausgewählt, eine Anfrage,
die die Datei nicht hat), wird beim Tippen unterstrichen; fahren Sie mit der Maus darüber, um den Grund zu sehen.
Wenn eine der Umgebungen der Datei sie definiert, wählt eine Schnellkorrektur **Umgebung dev verwenden**
diese Umgebung aus: Sie steht im Kontextmenü und im Popup der Code-Aktionen
(`lsp.codeActions`), das eine `.http`-Datei ohne
Sprachserver bedient. Ist eine andere Umgebung ausgewählt, sagt der Grund, welche
Umgebungen die Variable definieren. Wenn Sie trotzdem senden, geht sie als leerer
Wert hinaus, und die Antwort listet sie unter ihren Warnungen auf und nennt dabei ebenfalls
diese Umgebungen. Das Tippen von `{{` bietet die an dieser Stelle verfügbaren Variablen an, die dynamischen
Variablen, die Schlüssel der `.env`-Datei und `name.response.` für jede Anfrage in
der Datei.

### Eine Umgebung wählen

Die Umgebung wird pro `.http`-Datei gewählt, ab dem Moment, in dem die Datei sich öffnet, sodass
schon der erste Lauf einer Datei in ihr hinausgeht:

- **Die Umgebungsplakette** sitzt in jedem Ansichtsmodus neben dem Umschalter Editor / Geteilt / Vorschau:
  „● Umgebung: dev“ oder ein gedämpftes „Keine Umgebung“. Klicken Sie darauf für ihr Menü: die
  Umgebungen der Datei, **Keine Umgebung**, alle Probleme beim Lesen der Umgebungsdateien
  und **http-client.env.json öffnen** (und die private Datei, wenn es eine gibt).
  In einem Ordner ohne Umgebungsdatei sagt das Menü, dass neben der Datei keine `http-client.env.json`
  gefunden wurde.
- **Die Statusleiste** zeigt dieselbe Wahl („Umgebung: dev“ oder „Keine Umgebung“) für
  die aktive `.http`-Datei; klicken Sie darauf für dasselbe Menü.
- **HTTP: Umgebung auswählen** (`http.selectEnvironment`) öffnet das Menü über die
  Tastatur, auch vor jedem Lauf. Die Pfeiltasten und Enter wählen; Escape kehrt
  zum Editor zurück.

![environments.http geöffnet mit dem von seiner Umgebungsplakette aufgeklappten Umgebungsmenü: dev, prod und local, Keine Umgebung angehakt sowie http-client.env.json öffnen und http-client.private.env.json öffnen](/screenshots/docs/http-environments.png "Das Menü der Umgebungsplakette: Wählen Sie eine Umgebung oder öffnen Sie die Dateien, die sie definieren.")

Die Wahl wird mit dem Verlauf der Datei gespeichert, sodass sie zurückkommt, wenn Sie
die Datei erneut öffnen. Jede Antwort hält die Umgebung fest, in der sie gesendet wurde: Die
Antwortansicht zeigt sie neben Zeit und Größe („env dev“), und der Verlauf behält
sie.

### Geheimnisse und vertrauenswürdige Ordner

Eine Anfrage, die `$processEnv`, `$env` oder `$dotenv` liest (in jeder Form: direkt,
über eine `@var`-Zeile oder einen Umgebungswert, in einem Header, einer `<@`-Body-Datei oder
einem Multipart-Teil `<@`), läuft nur aus einem **vertrauenswürdigen** Ordner. In einem Ordner, dem Sie
nicht vertraut haben, fragt Editora zuerst und nennt die Variablen so, wie sie geschrieben sind (nie ihre
Werte), und die Hosts, an die die Anfrage geht, oder dass ein Host von einer früheren
Antwort bestimmt wird; eine Weiterleitung kann zu einem anderen Host führen. **Abbrechen** ist die Standardschaltfläche.
Wenn Sie ablehnen, wird nichts gesendet, was ein Geheimnis liest; bei Alle ausführen gehen die Anfragen,
die keines lesen, trotzdem hinaus.
Das ist dasselbe Vertrauen, das die Build-Skripte eines Projekts laufen lässt, daher wird bei einem Projekt,
dem Sie vertraut haben, nicht erneut gefragt. Bei Anfragen, die keine Geheimnisse lesen, wird nie
gefragt.

## Verkettung, Bodys und Authentifizierung

- **Verkettete Anfragen** verweisen auf die Antwort einer früheren Anfrage, sodass eine Anmeldung
  ein Token in den nächsten Aufruf einspeisen kann. Siehe [Eine Anfrage benennen](#naming-a-request).
- **Bodys** können inline stehen oder aus einer Datei kommen: `< ./body.json` sendet die Datei
  so, wie sie ist, und `<@ ./body.json` (oder `<@latin1 ./body.json`) füllt zuerst ihre
  `{{variables}}` aus. Auch der Pfad darf Variablen verwenden (`< ./fixtures/{{env}}.json`). Text-Bodys werden in dem Zeichensatz kodiert, den der
  Header `Content-Type` nennt (UTF-8, wenn keiner).
- **Multipart**-Formular-Bodys nehmen Inline-Teile und `< ./file`-Teile und füllen
  Variablen in Teil-Headern und Dateipfaden aus. Dateiteile werden von der Festplatte gestreamt,
  sodass ein großer Upload nicht in den Speicher gelesen wird. URLs werden automatisch prozentkodiert, einschließlich Emoji und
  Nicht-ASCII-Hostnamen. Body-Dateien und `>>`-Ziele bleiben im
  Ordner der Anfrage; ein symbolischer Link, der aus ihm hinausführt, wird abgelehnt.
- **Basic- / Digest-Authentifizierung** in Kurzform: `Authorization: Basic user password` wird
  für Sie kodiert, und `Authorization: Digest user password` beantwortet die
  Challenge des Servers (MD5, SHA-256 oder SHA-512-256). Das Passwort darf
  Leerzeichen enthalten.

### Eine Anfrage benennen

Eine spätere Anfrage verweist über den Namen auf eine frühere, als
`{{name.response.body.$.path}}`, `{{name.response.headers.Header-Name}}` oder
`{{name.response.status}}`. Eine Anfrage bekommt ihren Namen auf eine von zwei Arten:

- Ein Kommentar `# @name login` (oder `// @name login`) irgendwo im Abschnitt der Anfrage
  vor der Anfragezeile, unabhängig davon, ob das Trennzeichen `###` darüber
  einen Titel hat.
- Ihr `### Title`, wenn die Anfrage kein `@name` hat. Ein `@name` hat Vorrang
  vor dem Titel.

```http
### Sign in
# @name login
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{login.response.body.$.token}}
```

Jede `.http`-Datei behält die Antworten ihrer Läufe, solange sie geöffnet ist, sodass Sie
`Sign in` einmal ausführen und dann `Fetch the profile` für sich ausführen können. Das Ausführen der
ganzen Datei (`http.runFile`) sendet die Anfragen der Reihe nach, sodass jede auf
die vor ihr verweisen kann. Die festgehaltenen Antworten werden gelöscht, wenn Sie eine andere
Umgebung wählen oder die Datei schließen. Ein Verweis auf eine Anfrage, die nicht gelaufen ist oder
fehlgeschlagen ist, wird in den Warnungen der Antwort aufgeführt.

### Eine Antwort in einer Datei speichern

Eine Zeile `>>` nach einer Anfrage schreibt den Body der Antwort in eine Datei im Ordner der
Anfrage; der Pfad kann `{{variables}}` verwenden. Die beiden Formen unterscheiden sich darin, was sie tun,
wenn die Datei bereits existiert:

- `>> file.json` rührt eine vorhandene Datei nie an: Es schreibt `file-1.json`, dann
  `file-2.json` und so weiter.
- `>>! file` ersetzt eine vorhandene Datei, aber nur mit einer vollständigen, erfolgreichen
  Antwort. Ein Fehlerstatus oder ein abgeschnittener Body lässt die Datei, wie sie
  ist. Vor dem Ersetzen hält Editora den vorherigen Inhalt im
  [Lokalen Verlauf](/docs/local-history) fest (*Vor HTTP-Antwort*), und es lässt die Datei in Ruhe, wenn die Datei
  im Editor mit ungespeicherten Änderungen geöffnet ist.

Der Tab **Hinweise** der Antwort berichtet, was mit jedem Ziel geschehen ist: welche Dateien
geschrieben oder ersetzt wurden und welche nicht und warum.

## Von der Kommandozeile

`editora http api.http` führt die Anfragen einer Datei ohne Fenster aus, wie es Alle ausführen
tut, und gibt jede Antwort und jedes Testergebnis aus, für CI und Skripte. Seine
Optionen wählen die Umgebung, setzen Variablen und schreiben einen JUnit-XML-Bericht;
es endet mit 1, wenn eine Anfrage oder ein Test fehlschlägt. Siehe
[.http-Dateien ausführen](/docs/cli#running-http-files).

## Mehr zum HTTP-Client

- [HTTP-Tests & Antwort-Handler](/docs/http-client-scripts): Prüfungen ohne JavaScript, Antwort-Handler und Pre-Request-Skripte, ihr Debuggen, Sitzungsvariablen und was ein Handler tun darf.
- [Anfragen ausführen & Antworten](/docs/http-client-responses): eine Anfrage oder eine Datei ausführen, Ergebnisse an den Anfragezeilen, die Antwortansicht, fehlgeschlagene Anfragen, die Ergebnisse von Alle ausführen und der Anfrageverlauf.
