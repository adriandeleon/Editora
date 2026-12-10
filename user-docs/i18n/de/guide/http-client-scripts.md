---
title: "HTTP-Tests & Antwort-Handler"
description: "Prüfungen ohne JavaScript, Antwort-Handler und Pre-Request-Skripte, ihr Debuggen, Sitzungsvariablen und was ein Handler tun darf."
source: 8946404cd642
---

Teil des [HTTP-Clients](/docs/http-client).

Eine Anfrage kann ihre Antwort testen und Werte daraus für spätere Anfragen behalten,
mit Zeilen `# @assert` und `# @capture` oder mit einem JavaScript-Antwort-Handler.
Jeder Test erscheint im Tab **Tests** der Antwortansicht, mit ✓ oder ✗ und dem Grund, warum er
fehlgeschlagen ist. Die Anzahl des Tabs lautet bestanden von gesamt (`2/3`), rot, wenn ein Test fehlgeschlagen ist,
und ein Lauf mit einem fehlgeschlagenen Test öffnet sich auf diesem Tab. Die Zeile der Anfrage im Editor
zeigt das Ergebnis ebenfalls (siehe [Ergebnisse an den Anfragezeilen](/docs/http-client-responses#results-on-the-request-lines)).

## Prüfungen ohne JavaScript

Zeilen `# @assert` und `# @capture` stehen über der Anfragezeile, bei den anderen
[Direktiven](/docs/http-client#directives). Sie brauchen weder Node.js noch einen vertrauenswürdigen Ordner:

```http
### Sign in
# @assert status == 200
# @assert header Content-Type contains json
# @assert $.user.id == 7
# @assert $.token exists
# @capture token = $.token
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{token}}
```

Ein `@assert` liest eines davon aus der Antwort:

- `status` oder `time` (Millisekunden);
- `header Name` (der erste Wert; bei Namen spielt Groß- und Kleinschreibung keine Rolle);
- `body` (der Text);
- einen JSONPath in einen JSON-Body: `$.user.id`, `$.items[0].name`, `$["a b"]`.

Es vergleicht ihn mit `==`, `!=`, `<`, `<=`, `>` oder `>=` (als Zahlen, wenn beide
Seiten Zahlen sind, sonst als Text), `contains` (Text oder ein Element eines
Arrays), `matches` (ein regulärer Ausdruck, irgendwo gefunden; verankern Sie ihn mit `^…$`)
oder prüft `exists` / `!exists`. Der Wert wird so geschrieben, wie er ist: `200`, `true`,
`null`, `"quoted text"` oder bloßer Text, nie eine `{{variable}}`.

`# @capture name = subject` behält `status`, `header Name`, `body` oder einen JSONPath-Wert
als `{{name}}`. Ein Capture, das nichts findet, leert den Namen und sagt das in
den Warnungen.

## Antwort-Handler

Ein JavaScript-Antwort-Handler läuft, nachdem die Antwort eingetroffen ist, auf Ihrem eigenen
[Node.js](https://nodejs.org). Schreiben Sie ihn hinter die Anfrage, inline oder in eine Datei
neben der `.http`-Datei:

```http
### Sign in
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

> {%
  client.test("signed in", () => {
    client.assert(response.status === 200, "status " + response.status);
    client.assert(response.body.token, "no token");
  });
  client.global.set("token", response.body.token);
  client.log("token for", response.body.user.name);
%}

> ./checks/login.js
```

Handler verwenden die API von JetBrains:

| Objekt | Was es hat |
| --- | --- |
| `client` | `test(name, fn)`, `assert(condition, message)`, `log(…)` (auch `console.log`), `exit()`, `global.get/set/clear/clearAll/isEmpty` |
| `response` | `body` (geparst, wenn die Antwort JSON ist, sonst Text), `status`, `headers.valueOf(name)` / `valuesOf(name)`, `contentType.mimeType` / `.charset`, `cookies()`, `cookiesByName(name)` |
| `request` | `method`, `url`, `body` und `headers` wie gesendet (`tryGetSubstituted()` und `getRaw()` wie geschrieben), `environment.get(name)`, `variables.get(name)` |
| `jsonPath(value, path)` | Ein Wert aus einem Objekt oder JSON-Text: `jsonPath(response.body, "$.items[0].id")` |

Auf einen Test, dessen Funktion ein Promise zurückgibt, wird gewartet, sodass `fetch`
mit `await` verwendet werden kann. Ein Fehler stoppt den Handler und erscheint im Tab Tests mit seiner
Zeile in der `.http`-Datei (oder der Handler-Datei); gibt es keinen Test zu zählen, lautet die
Überschrift des Tabs **Fehler im Skript zur Antwortverarbeitung**, und seine Anzahl ist ein rotes ✗.
Zeilen von `client.log` erscheinen dort ebenfalls, unter **Skriptausgabe**, wenn es nur sie
gibt. `xpath`, gestreamte Antworten und
`crypto.subtle` werden noch nicht unterstützt.

## Pre-Request-Skripte

Ein Pre-Request-Skript läuft, bevor seine Anfrage aufgelöst und gesendet wird. Schreiben Sie es
über die Anfragezeile, inline oder in eine Datei:

```http
### Signed upload
< {%
  const body = request.body.tryGetSubstituted();
  const signature = crypto.hmac.sha256()
    .withTextSecret(request.environment.get("signingKey"))
    .updateWithText(body)
    .digest().toHex();
  request.variables.set("signature", signature);
  request.variables.set("token", jwt.sign({ sub: "ada" }, request.environment.get("signingKey"), { expiresIn: 300 }));
%}
POST https://api.example.com/upload
X-Signature: {{signature}}
Authorization: Bearer {{token}}
Content-Type: application/json

{ "name": "report", "size": {{size}} }
```

Ein Pre-Request-Skript hat `client` (wie in einem Handler), `request` (`url`, `headers`
und `body` mit `tryGetSubstituted()` für die Anfrage, so weit sie sich
vor dem Skript auflöst, und `getRaw()` wie geschrieben, `method`, `environment.get`,
`variables.get`) und:

| Helfer | Was er tut |
| --- | --- |
| `request.variables.set(name, value)` | Eine Variable nur für diese Anfrage, verwendet als `{{name}}`. Sie hat Vorrang vor jeder anderen Variablen, einschließlich der `@name = value`-Zeilen der Datei |
| `crypto.sha256()`, `crypto.md5()`, `crypto.sha1()`, `crypto.sha384()`, `crypto.sha512()`, `crypto.sha3("256")` | Ein Hash: `.updateWithText(text)`, `.updateWithHex(hex)` oder `.updateWithBase64(text)`, dann `.digest().toHex()` oder `.digest().toBase64(urlSafe)` |
| `crypto.hmac.sha256()` (und die anderen) | Ein HMAC: zuerst `.withTextSecret(secret)`, `.withHexSecret(hex)` oder `.withBase64Secret(text)`, dann wie bei einem Hash |
| `jwt.sign(payload, key, options)` / `jwt.verify(token, key, options)` / `jwt.decode(token)` | JSON Web Tokens mit einem Geheimnis (HS256/384/512) oder einem PEM-Schlüssel (RS-, PS- und ES-Algorithmen); Optionen umfassen `algorithm`, `expiresIn`, `audience`, `issuer`, `subject` |

`crypto` und `jwt` funktionieren auch in Antwort-Handlern. Wenn ein Pre-Request-Skript nicht
laufen kann (ein nicht vertrauenswürdiger Ordner, kein Node.js, ein Fehler, eine Zeitüberschreitung), wird seine Anfrage
**nicht gesendet**, und die Antwortansicht öffnet sich auf einer Karte **Skript vor der Anfrage nicht
ausgeführt**, die sagt, warum (siehe [Wenn eine Anfrage fehlschlägt](/docs/http-client-responses#when-a-request-fails));
die anderen Anfragen von Alle ausführen laufen trotzdem. Ein Skript, das mit einem Fehler gestoppt hat,
zeigt ihn im Tab Tests, unter **Fehler im Skript vor der Anfrage**; die Schaltfläche
**Skriptausgabe anzeigen** der Karte öffnet ihn. `client.exit()` beendet das Skript und
sendet die Anfrage.

## Skripte debuggen

**HTTP: Anfrage an der Cursorposition debuggen** (`http.debugRequest`) sendet die Anfrage am
Cursor mit ihren Pre-Request-Skripten und Antwort-Handlern unter dem
[JavaScript-Debugger](/docs/javascript-typescript#debugging). Es ist auch **Anfrage debuggen** im
Kontextmenü einer `.http`-Datei und das, was Debuggen in einer `.http`-Datei tut. Ein
Skript hält an seinen Haltepunkten an, mit der Aufrufliste, den Variablen, Überwachungen und der
schrittweisen Ausführung jeder JavaScript-Sitzung. Wenn Sie fortsetzen, geht die Anfrage weiter.

- Setzen Sie Haltepunkte in den Zeilen eines Blocks `{% %}` in der `.http`-Datei selbst
  oder in einer Skriptdatei `./check.js`. Anderswo in einer `.http`-Datei gibt es
  nichts, wo angehalten werden könnte, daher wird dort kein Haltepunkt gesetzt.
- Es braucht die JavaScript-Debug-Unterstützung, wie bei einer `.js`-Datei:
  [installieren Sie vscode-js-debug](/docs/debugging-adapters#installing-adapters), und lassen Sie
  **Debuggen (DAP) aktivieren** unter **Einstellungen → Debuggen** an (standardmäßig ist es an).
- Ein pausiertes Skript wird nicht durch das Zeitlimit für Skripte gestoppt. Hat sich der Debugger
  nach 30 Sekunden nicht angehängt, wird das Skript gestoppt.
- **Neu starten** sendet die Anfrage nicht erneut; führen Sie Anfrage debuggen erneut aus.
- Das Skript läuft wie gewohnt: nur aus einem vertrauenswürdigen Ordner, ohne Ihre
  Umgebungsvariablen, unter dem Berechtigungsmodell von Node. Der Inspector von Node ist
  nur für Anfrage debuggen erlaubt, auf einem zufälligen Port auf diesem Rechner. Node kann
  ab Node.js 24.12 einen Debugger unter seinem Berechtigungsmodell zulassen; bei einem
  älteren Node läuft ein Skript, das debuggt wird, ohne das Berechtigungsmodell, und
  die Debug-Konsole, die Statusleiste und die Warnungen der Antwort sagen das.

## Sitzungsvariablen

Was `client.global.set` oder `@capture` behält, wird von späteren Anfragen als
`{{name}}` verwendet: von den nächsten Anfragen eines **Alle ausführen** oder, wenn Sie sie einzeln
ausführen, so lange die Datei geöffnet ist. Es hat Vorrang vor einer Umgebungsvariablen
desselben Namens, und eine `@name = value`-Zeile in der Datei hat
Vorrang davor. Sein Wert wird so gesendet, wie er ist: Ein `{{…}}` darin wird nicht
ausgefüllt. Sitzungsvariablen werden gelöscht, wenn Sie eine andere Umgebung wählen oder
die Datei schließen. Ein `{{name}}`, das die Datei auf diese Weise setzt (mit `@capture` oder mit
`client.global.set` oder `request.variables.set` in einem Inline-Skript oder einer Skriptdatei,
die die Datei ausführt), wird nicht als nicht aufgelöst unterstrichen. Nachdem Sie eine Skriptdatei
bearbeitet haben, holen die Unterstreichungen auf, wenn die `.http`-Datei das nächste Mal geprüft wird: wenn
Sie sie bearbeiten oder eine andere Umgebung wählen.

`client.global.headers.set(name, value)` fügt den folgenden Anfragen einen Header hinzu,
und auch seiner eigenen Anfrage, wenn ein Pre-Request-Skript ihn setzt. Ein eigener Header
der Anfrage mit diesem Namen hat Vorrang, ein Header `Host` wird nie gesetzt, und
`client.global.headers.clear(name)` entfernt einen. Globale Header werden zusammen mit
den Sitzungsvariablen gelöscht.

## Was ein Handler tun darf

Handler und Pre-Request-Skripte sind Code, der mit dem Ordner gekommen ist, daher laufen sie
nur aus einem **vertrauenswürdigen** Ordner: Editora fragt einmal pro Lauf, mit **Abbrechen** als
Standardschaltfläche, und die Antwort ist dasselbe Vertrauen, das
[Geheimnisse](/docs/http-client#secrets-and-trusted-folders) und Build-Skripte verwenden. In einem Ordner, dem Sie
nicht vertrauen, werden Handler mit einer Warnung übersprungen, während `@assert` und `@capture`
weiterhin laufen, und eine Anfrage mit einem Pre-Request-Skript wird nicht gesendet. Eine Skriptdatei
muss ebenfalls in einem vertrauenswürdigen Ordner liegen und darf höchstens 1 MB groß sein.

Node.js wird ohne Ihre Umgebungsvariablen gestartet, daher kann ein Handler kein
Token aus `process.env` lesen. Ab Node.js 20 läuft er unter dem Berechtigungsmodell
von Node: Er kann keine Dateien schreiben, keine Prozesse starten und keine Worker-Threads verwenden. Ein Wert, den die
Anfrage aus `$processEnv`, `$env` oder `$dotenv` gelesen hat, erreicht den Handler maskiert.
Ein Skript **darf** Netzwerkanfragen stellen. Es wird nach 10 Sekunden gestoppt. Skripte
in einer Remote-Datei (SFTP) laufen nicht.

Skripte sehen nie Geheimnisse: `request.environment.get` gibt Umgebungswerte
so zurück, wie sie geschrieben sind, daher bleibt `{{$dotenv KEY}}` dieser Text. Bewahren Sie einen Signierschlüssel in
`http-client.private.env.json` als einfachen Wert auf. Ein Wert, den ein Skript setzt, wird so gesendet,
wie er ist, nie ausgefüllt, daher kann ein Skript eine Anfrage nicht dazu bringen, `$env` oder
`$dotenv` zu lesen. Wenn eine Anfrage, die ein Geheimnis liest, an einen Host geht, der aus dem Wert eines
Skripts (oder einer früheren Antwort) gebildet wurde, sagt die Geheimnis-Abfrage, dass der Host
von einer früheren Antwort oder einem Skript bestimmt wird.

**Einstellungen → Web** schaltet Skripte aus, wählt das zu verwendende Node.js und legt das
Zeitlimit fest. Leer gelassen, laufen Skripte auf demselben Node.js wie Ausführen: das
`.nvmrc` oder `.node-version` eines Projekts, dann die Einstellung **Node.js**, dann `node` im
`PATH` (siehe [Welches Node.js läuft](/docs/javascript-typescript#running)). Eine Zeile Erkannt
unter **Node.js für HTTP-Skripte** sagt, ob dieses node vorhanden ist (*node: gefunden
(/usr/bin/node)* oder *node: nicht gefunden*), und die Skriptzeilen sind ausgegraut, solange
der HTTP-Client oder seine Skripte aus sind. Der
[Doctor](/docs/doctor) zeigt, welches Node.js sie ausführt und ob das Berechtigungsmodell
an ist.
