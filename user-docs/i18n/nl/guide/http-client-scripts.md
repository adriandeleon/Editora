---
title: HTTP-tests en responsehandlers
description: "Controles zonder JavaScript, responsehandlers en pre-requestscripts, ze debuggen, sessievariabelen, en wat een handler mag doen."
source: 8946404cd642
---

Onderdeel van de [HTTP-client](/docs/http-client).

Een verzoek kan zijn response testen en er waarden uit bewaren voor latere verzoeken,
met regels `# @assert` en `# @capture` of met een JavaScript-responsehandler.
Elke test verschijnt in het tabblad **Tests** van de responseweergave, met ✓ of ✗ en waarom hij
mislukte. Het aantal op het tabblad toont geslaagd van totaal (`2/3`), rood als een test mislukte,
en een uitvoering met een mislukte test opent op dat tabblad. De regel van het verzoek in de editor
toont het resultaat ook (zie [Resultaten op de verzoekregels](/docs/http-client-responses#results-on-the-request-lines)).

## Controles zonder JavaScript

Regels `# @assert` en `# @capture` staan boven de verzoekregel, samen met de andere
[directieven](/docs/http-client#directives). Ze hebben geen Node.js en geen vertrouwde map nodig:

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

Een `@assert` leest een van deze uit de response:

- `status`, of `time` (milliseconden);
- `header Name` (de eerste waarde; namen zijn niet hoofdlettergevoelig);
- `body` (de tekst);
- een JSONPath in een JSON-body: `$.user.id`, `$.items[0].name`, `$["a b"]`.

Hij vergelijkt die met `==`, `!=`, `<`, `<=`, `>` of `>=` (als getallen wanneer beide
kanten getallen zijn, anders als tekst), `contains` (tekst, of een element van een
array), `matches` (een reguliere expressie die ergens wordt gevonden; veranker hem met `^…$`),
of controleert `exists` / `!exists`. De waarde wordt geschreven zoals hij is: `200`, `true`,
`null`, `"quoted text"` of kale tekst, nooit een `{{variable}}`.

`# @capture name = subject` bewaart `status`, `header Name`, `body` of een
JSONPath-waarde als `{{name}}`. Een capture die niets vindt, wist de naam en zegt dat in
de waarschuwingen.

## Responsehandlers

Een JavaScript-responsehandler draait nadat de response is binnengekomen, op je eigen
[Node.js](https://nodejs.org). Schrijf hem na het verzoek, inline of in een bestand
naast het `.http`-bestand:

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

Handlers gebruiken de API van JetBrains:

| Object | Wat het heeft |
| --- | --- |
| `client` | `test(name, fn)`, `assert(condition, message)`, `log(…)` (ook `console.log`), `exit()`, `global.get/set/clear/clearAll/isEmpty` |
| `response` | `body` (geparsed als de response JSON is, anders tekst), `status`, `headers.valueOf(name)` / `valuesOf(name)`, `contentType.mimeType` / `.charset`, `cookies()`, `cookiesByName(name)` |
| `request` | `method`, `url`, `body` en `headers` zoals verzonden (`tryGetSubstituted()`, en `getRaw()` zoals geschreven), `environment.get(name)`, `variables.get(name)` |
| `jsonPath(value, path)` | Een waarde uit een object of JSON-tekst: `jsonPath(response.body, "$.items[0].id")` |

Op een test waarvan de functie een promise retourneert, wordt gewacht, zodat `fetch` kan worden gebruikt
met `await`. Een fout stopt de handler en verschijnt in het tabblad Tests met de
regel in het `.http`-bestand (of het handlerbestand); zonder test om te tellen toont
de kop van het tabblad **Fout in antwoordhandler** en is het aantal een rode ✗.
Regels van `client.log` verschijnen daar ook, onder **Scriptuitvoer** als dat alles
is wat er is. `xpath`, gestreamde responses en
`crypto.subtle` worden nog niet ondersteund.

## Pre-requestscripts

Een pre-requestscript draait voordat zijn verzoek wordt opgelost en verzonden. Schrijf het
boven de verzoekregel, inline of in een bestand:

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

Een pre-requestscript heeft `client` (zoals in een handler), `request` (`url`, `headers`
en `body` met `tryGetSubstituted()` voor het verzoek zoals het vóór het script
wordt opgelost en `getRaw()` zoals geschreven, `method`, `environment.get`,
`variables.get`) en:

| Hulpfunctie | Wat die doet |
| --- | --- |
| `request.variables.set(name, value)` | Een variabele alleen voor dit verzoek, gebruikt als `{{name}}`. Die gaat voor elke andere variabele, ook voor de `@name = value`-regels van het bestand |
| `crypto.sha256()`, `crypto.md5()`, `crypto.sha1()`, `crypto.sha384()`, `crypto.sha512()`, `crypto.sha3("256")` | Een hash: `.updateWithText(text)`, `.updateWithHex(hex)` of `.updateWithBase64(text)`, dan `.digest().toHex()` of `.digest().toBase64(urlSafe)` |
| `crypto.hmac.sha256()` (en de andere) | Een HMAC: eerst `.withTextSecret(secret)`, `.withHexSecret(hex)` of `.withBase64Secret(text)`, dan zoals een hash |
| `jwt.sign(payload, key, options)` / `jwt.verify(token, key, options)` / `jwt.decode(token)` | JSON Web Tokens met een geheim (HS256/384/512) of een PEM-sleutel (RS-, PS- en ES-algoritmen); opties zijn onder meer `algorithm`, `expiresIn`, `audience`, `issuer`, `subject` |

`crypto` en `jwt` werken ook in responsehandlers. Als een pre-requestscript niet kan
draaien (een niet-vertrouwde map, geen Node.js, een fout, een time-out), wordt het verzoek
**niet verzonden**, en opent de responseweergave op een kaart **Script vóór verzoek is niet
uitgevoerd** die zegt waarom (zie [Als een verzoek mislukt](/docs/http-client-responses#when-a-request-fails));
de andere verzoeken van Alles uitvoeren draaien nog wel. Een script dat met een fout stopte,
toont die in het tabblad Tests, onder **Fout in script vóór verzoek**; de knop
**Scriptuitvoer tonen** van de kaart opent het. `client.exit()` beëindigt het script en
verstuurt het verzoek.

## Scripts debuggen

**HTTP: Verzoek bij cursor debuggen** (`http.debugRequest`) verstuurt het verzoek bij de
cursor met zijn pre-requestscripts en responsehandlers onder de
[JavaScript-debugger](/docs/javascript-typescript#debugging). Het is ook **Verzoek debuggen** in
het rechtsklikmenu van een `.http`-bestand, en wat Debuggen doet in een `.http`-bestand. Een
script stopt bij zijn breakpoints met de aanroepstack, variabelen, watches en
het stappen van elke JavaScript-sessie. Als je hervat, gaat het verzoek verder.

- Zet breakpoints op de regels van een `{% %}`-blok in het `.http`-bestand zelf,
  of in een scriptbestand `./check.js`. Elders in een `.http`-bestand is er
  niets om bij te stoppen, dus daar wordt geen breakpoint gezet.
- Het heeft JavaScript-debuggen nodig, zoals voor een `.js`-bestand:
  [installeer vscode-js-debug](/docs/debugging-adapters#installing-adapters), en laat
  **Debuggen inschakelen (DAP)** aan staan in **Instellingen → Debugging** (het staat standaard aan).
- Een gepauzeerd script wordt niet gestopt door de time-out voor scripts. Als de debugger
  na 30 seconden niet is gekoppeld, wordt het script gestopt.
- **Herstarten** verstuurt het verzoek niet opnieuw; voer Verzoek debuggen opnieuw uit.
- Het script draait zoals gewoonlijk: alleen vanuit een vertrouwde map, zonder je
  omgevingsvariabelen, onder het permissiemodel van Node. De inspector van Node is
  alleen toegestaan voor Verzoek debuggen, op een willekeurige poort op deze machine. Node kan
  vanaf Node.js 24.12 een debugger toelaten onder zijn permissiemodel; op een
  oudere Node draait een script dat wordt gedebugd zonder het permissiemodel, en
  de Debug-console, de statusbalk en de waarschuwingen van de response zeggen dat.

## Sessievariabelen

Wat `client.global.set` of `@capture` bewaart, wordt door latere verzoeken gebruikt als
`{{name}}`: door de volgende verzoeken van een **Alles uitvoeren**, of als je ze een voor een
uitvoert, zolang het bestand open is. Het gaat voor een omgevingsvariabele
met dezelfde naam, en een regel `@name = value` in het bestand gaat
ervoor. De waarde wordt verzonden zoals hij is: een `{{…}}` erin wordt niet
ingevuld. Sessievariabelen worden gewist als je een andere omgeving kiest of
het bestand sluit. Een `{{name}}` die het bestand zo instelt (met `@capture`, of met
`client.global.set` of `request.variables.set` in een inline script of een scriptbestand
dat het bestand uitvoert), wordt niet onderstreept als onopgelost. Nadat je een scriptbestand
hebt bewerkt, worden de onderstrepingen bijgewerkt de volgende keer dat het `.http`-bestand wordt gecontroleerd: als
je het bewerkt of een andere omgeving kiest.

`client.global.headers.set(name, value)` voegt een header toe aan de verzoeken die
volgen, en aan het eigen verzoek als een pre-requestscript hem instelt. De eigen
header met die naam van een verzoek gaat voor, een `Host`-header wordt nooit ingesteld, en
`client.global.headers.clear(name)` verwijdert er een. Globale headers worden gewist samen met
de sessievariabelen.

## Wat een handler mag doen

Handlers en pre-requestscripts zijn code die met de map is meegekomen, dus ze
draaien alleen vanuit een **vertrouwde** map: Editora vraagt het één keer per uitvoering, met **Annuleren** als
standaardknop, en het antwoord is hetzelfde vertrouwen dat
[geheimen](/docs/http-client#secrets-and-trusted-folders) en buildscripts gebruiken. In een map die je
niet vertrouwt, worden handlers met een waarschuwing overgeslagen terwijl `@assert` en `@capture`
nog wel draaien, en een verzoek met een pre-requestscript wordt niet verzonden. Een scriptbestand
moet ook in een vertrouwde map staan, en hoogstens 1 MB zijn.

Node.js wordt gestart zonder je omgevingsvariabelen, dus een handler kan geen
token lezen uit `process.env`. Op Node.js 20 of nieuwer draait het onder het permissiemodel van Node:
het kan geen bestanden schrijven, geen processen starten en geen workerthreads gebruiken. Een waarde die het
verzoek uit `$processEnv`, `$env` of `$dotenv` heeft gelezen, komt gemaskeerd bij de handler aan.
Een script **mag** netwerkverzoeken doen. Het wordt na 10 seconden gestopt. Scripts
in een extern (SFTP-)bestand draaien niet.

Scripts zien nooit geheimen: `request.environment.get` geeft omgevingswaarden terug
zoals geschreven, dus `{{$dotenv KEY}}` blijft die tekst. Bewaar een ondertekeningssleutel in
`http-client.private.env.json` als gewone waarde. Een waarde die een script instelt, wordt verzonden zoals
hij is, nooit ingevuld, dus een script kan een verzoek niet `$env` of
`$dotenv` laten lezen. Als een verzoek dat een geheim leest naar een host gaat die is opgebouwd uit de
waarde van een script (of van een eerdere response), zegt de vraag over geheimen dat de host
door een eerder antwoord of een script is gekozen.

**Instellingen → Web** zet scripts uit, kiest de Node.js die wordt gebruikt en stelt de
time-out in. Leeg gelaten draaien scripts op dezelfde Node.js als Uitvoeren: de
`.nvmrc` of `.node-version` van een project, dan de instelling **Node.js**, dan `node` in het
`PATH` (zie [Welke Node.js draait](/docs/javascript-typescript#running)). Een regel Gedetecteerd
onder **Node.js voor HTTP-scripts** zegt of die node er is (*node: gevonden
(/usr/bin/node)* of *node: niet gevonden*), en de scriptrijen zijn grijs zolang
de HTTP-client of de scripts ervan uit staan. De
[Doctor](/docs/doctor) toont welke Node.js ze uitvoert en of het
permissiemodel aan staat.
