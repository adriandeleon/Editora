---
title: HTTP-client
description: "Verstuur HTTP-verzoeken vanuit .http- en .rest-bestanden, met omgevingen, variabelen en het ketenen van verzoeken."
source: 4f93c48e1fad
---

Open een `.http`- of `.rest`-bestand en klik op de groene ▶ naast een verzoek om het
te versturen. Het gebruikt de ingebouwde HTTP-client van de JDK, dus er is geen externe tool om
te installeren. De HTTP-client staat **standaard aan**; de schakelaar is de sectie HTTP-client
van **Instellingen → Web** (of `view.toggleHttpClient`).

Het bestandsformaat is het HTTP-verzoekformaat van JetBrains, plus wat syntaxis uit de VS
Code-extensie REST Client (`$dotenv`, `$processEnv`, `$datetime`, `$shared`, en
verwijzingen als `{{name.response…}}`).

## Verzoeken schrijven

Scheid verzoeken met een regel `###`. Een verzoek is een methode en een URL, gevolgd door
headers en een optionele body, van de headers gescheiden door een lege regel:

```http
### Get a user
GET https://api.example.com/users/42
Accept: application/json

### Create one
POST https://api.example.com/users
Content-Type: application/json

{ "name": "Ada" }
```

- **De verzoekregel.** De methode mag in elke hoofdlettervorm staan (`get` wordt verzonden als `GET`), en
  eigen methoden zoals `PROPFIND` of `QUERY` worden verzonden zoals ze geschreven zijn. Een regel met
  alleen een URL is een `GET`. Een URL zonder schema krijgt `http://`, en
  `GET /path` met een header `Host:` neemt de host uit die header. Een query kan
  doorlopen op ingesprongen regels die met `?` of `&` beginnen. `HTTP/1.1` of `HTTP/2` aan
  het einde van de regel kiest het protocol; zonder dat gebruiken `http://`-verzoeken
  HTTP/1.1 en onderhandelen `https://`-verzoeken over HTTP/2.
- **Headers.** Een ingesprongen regel onder een header zet de waarde ervan voort. Een `Host`-header
  kan worden ingesteld om een virtuele host via IP te bereiken.
- **Commentaar.** Regels die met `#` of `//` beginnen, zijn commentaar, ook in een body:
  ze worden niet verzonden. Om zulke regels te versturen, zet je de body in een bestand en gebruik je
  `< ./file` (zie [Ketenen, bodies en authenticatie](#chaining-bodies-and-auth)).
- **Een letterlijke `{{`.** Schrijf `\{{` om `{{` als tekst te versturen (bijvoorbeeld in een sjabloonbody);
  cURL importeren schrijft elke `{{` van een geplakte opdracht zo, zodat geplakte tekst
  nooit je variabelen leest.
- **Niet ondersteund.** Verzoeken met `GRAPHQL`, `WEBSOCKET` en `GRPC` worden gemeld als
  niet ondersteund en niet verzonden. JavaScript-pre-requestscripts (`< {% … %}`) en
  responsehandlers (`> {% … %}`) worden wel uitgevoerd: zie
  [HTTP-tests en responsehandlers](/docs/http-client-scripts).

### Directieven

Commentaarregels boven de verzoekregel stellen opties in voor dat verzoek:

| Directief | Effect |
| --- | --- |
| `# @name login` | Geeft het verzoek een naam, voor [ketenen](#naming-a-request) |
| `# @no-redirect` | Redirects niet volgen |
| `# @no-cookie-jar` | Geen cookies versturen of bewaren |
| `# @no-auto-encoding` | De URL precies zo versturen als hij geschreven is |
| `# @no-log` | De response buiten de opgeslagen [geschiedenis](/docs/http-client-responses#history) houden |
| `# @timeout 5 s` | Opgeven als de server zo lang stil is |
| `# @connection-timeout 2 s` | Het verbinden na zo lang opgeven |
| `# @assert status == 200` | De response testen (zie [Controles zonder JavaScript](/docs/http-client-scripts#checks-without-javascript)) |
| `# @capture token = $.token` | Een waarde van de response bewaren als `{{token}}` |

Time-outs nemen `ms`, `s` of `m`; een los getal is in seconden. Zonder time-outs krijgt een
verbinding 15 s, de responseheaders 60 s en de hele body 5 minuten.

## Variabelen en omgevingen

`{{name}}` wordt vervangen door de waarde van een variabele, in de URL, headers, body en
`>>`-paden. Variabelen komen van:

- **`@name = value`-regels** in het bestand. Een declaratie geldt voor de verzoeken
  eronder; een latere met dezelfde naam neemt het vanaf daar over.
- **Omgevingen**, gedefinieerd in `http-client.env.json`, met geheimen in
  `http-client.private.env.json` (houd dat bestand buiten Git). Editora leest ze
  uit de map van het verzoekbestand, of de dichtstbijzijnde map erboven, tot aan de root van het
  geopende project, anders de root van de Git-repository (of Mercurial, Subversion) van het bestand;
  buiten een repository telt alleen de eigen map van het bestand. Kies er een zoals beschreven
  in [Een omgeving kiezen](#choosing-an-environment); de lijst bevat ook
  omgevingen die alleen in het privébestand zijn gedefinieerd. Een sectie `$shared` geldt
  voor elke omgeving. Het privébestand gaat
  voor het openbare, en een benoemde omgeving gaat voor `$shared`. Geneste
  objecten worden bereikt met punten (`{{client.host.url}}`) of indexen
  (`{{users[0].name}}`), en een waarde kan naar een andere omgevingswaarde verwijzen
  (niet naar de `@var`-regels van het bestand). De bestanden mogen `//`-commentaar en afsluitende
  komma's bevatten; een bestand dat niet kan worden gelezen, wordt genoemd in het omgevingsmenu, de
  waarschuwingen van de response en de markeringen in de editor.
- **Dynamische variabelen**: `{{$uuid}}`, `{{$timestamp}}`, `{{$isoTimestamp}}`,
  `{{$randomInt}}` (of `{{$randomInt 1 10}}`), `{{$random.integer(1, 100)}}`,
  `{{$random.float}}`, `{{$random.alphabetic(8)}}`,
  `{{$random.alphanumeric(8)}}`, `{{$random.hexadecimal(8)}}`,
  `{{$random.email}}`, en `{{$datetime iso8601}}` /
  `{{$localDatetime "DD-MM-YYYY" -1 d}}` met een formaat (`iso8601`, `rfc1123`, of een Day.js- of
  Java-patroon; zet in Day.js letterlijke tekst tussen `[brackets]`, omdat een onbekende letter
  wordt gemeld) en een optionele verschuiving (`y`, `M`, `w`, `d`, `h`, `m`, `s`, `ms`).
  `{{$timestamp}}`, `{{$isoTimestamp}}` en `{{$datetime}}` zijn in UTC waar
  je ook bent; `{{$localDatetime}}` gebruikt je tijdzone.
- **Je systeem**: `{{$env.NAME}}` of `{{$processEnv.NAME}}` leest een
  omgevingsvariabele, en `{{$dotenv.NAME}}` leest een `.env`-bestand naast het
  verzoekbestand (een gewoon bestand van hoogstens 1 MB in die map; een link die
  ergens anders heen leidt, wordt niet gelezen).

Een variabele die niet kan worden opgelost (een typfout, geen omgeving geselecteerd, een verzoek
dat het bestand niet heeft) wordt onderstreept terwijl je typt; houd de muis erboven voor de reden.
Als een van de omgevingen van het bestand hem definieert, selecteert een snelle oplossing **Omgeving dev gebruiken**
die omgeving: die staat in het rechtsklikmenu en in de popup
Codeacties (`lsp.codeActions`), die een `.http`-bestand bedient zonder
taalserver. Als er een andere omgeving is geselecteerd, zegt de reden welke
omgevingen de variabele definiëren. Als je het verzoek toch verstuurt, gaat de variabele mee als een lege
waarde, en de response noemt hem onder de waarschuwingen, ook met die omgevingen
erbij. Als je `{{` typt, worden de variabelen aangeboden die op die plek beschikbaar zijn, de dynamische
variabelen, de sleutels van het `.env`-bestand, en `name.response.` voor elk verzoek in
het bestand.

### Een omgeving kiezen

De omgeving wordt per `.http`-bestand gekozen, vanaf het moment dat het bestand opent, zodat
de eerste uitvoering van een bestand al in die omgeving verstuurd wordt:

- **Het omgevingslabel** staat naast de schakelaar Editor / Gesplitst / Voorbeeld in elke
  weergavemodus: "● Omgeving: dev", of een gedempt "Geen omgeving". Klik erop voor het menu: de
  omgevingen van het bestand, **Geen omgeving**, eventuele problemen bij het lezen van de env-bestanden,
  en **http-client.env.json openen** (en het privébestand, als dat er is).
  In een map zonder env-bestand zegt het menu dat er geen `http-client.env.json`
  naast het bestand is gevonden.
- **De statusbalk** toont dezelfde keuze ("Omgeving: dev", of "Geen omgeving") voor
  het actieve `.http`-bestand; klik erop voor hetzelfde menu.
- **HTTP: Omgeving selecteren** (`http.selectEnvironment`) opent het menu vanaf het
  toetsenbord, ook vóór een uitvoering. De pijltoetsen en Enter kiezen; Escape gaat terug
  naar de editor.

![environments.http geopend met het omgevingsmenu uitgeklapt vanaf het omgevingslabel: dev, prod en local, Geen omgeving aangevinkt, en http-client.env.json openen en http-client.private.env.json openen](/screenshots/docs/http-environments.png "Het menu van het omgevingslabel: kies een omgeving, of open de bestanden die ze definiëren.")

De keuze wordt onthouden met de geschiedenis van het bestand, dus ze komt terug als je
het bestand opnieuw opent. Elke response legt de omgeving vast waarin hij is verstuurd: de
responseweergave toont die naast de tijd en grootte ("omgeving dev"), en Geschiedenis bewaart
hem.

### Geheimen en vertrouwde mappen

Een verzoek dat `$processEnv`, `$env` of `$dotenv` leest (in welke vorm ook: rechtstreeks,
via een `@var`-regel of een omgevingswaarde, in een header, een `<@`-bodybestand of
een multipart-`<@`-deel) wordt alleen uitgevoerd vanuit een **vertrouwde** map. In een map die je
niet hebt vertrouwd, vraagt Editora het eerst, en noemt daarbij de variabelen zoals ze geschreven zijn (nooit hun
waarden) en de hosts waar het verzoek heen gaat, of dat een host door een eerdere
response wordt gekozen; een redirect kan naar een andere host leiden. **Annuleren** is de standaardknop.
Als je weigert, wordt niets verzonden dat een geheim leest; bij Alles uitvoeren gaan de verzoeken
die geen geheim lezen nog wel uit.
Dit is hetzelfde vertrouwen dat de buildscripts van een project laat draaien, dus voor een project
dat je hebt vertrouwd, wordt het niet opnieuw gevraagd. Voor verzoeken die geen geheimen lezen, wordt het nooit
gevraagd.

## Ketenen, bodies en authenticatie

- **Verzoeken ketenen** verwijst naar de response van een eerder verzoek, zodat een aanmelding
  een token aan de volgende aanroep kan doorgeven. Zie [Een verzoek een naam geven](#naming-a-request).
- **Bodies** kunnen inline staan, of uit een bestand komen: `< ./body.json` verstuurt het bestand
  zoals het is, en `<@ ./body.json` (of `<@latin1 ./body.json`) vult eerst de
  `{{variables}}` ervan in. Het pad mag ook variabelen gebruiken (`< ./fixtures/{{env}}.json`). Tekstbodies worden gecodeerd in de tekenset die de
  `Content-Type`-header noemt (UTF-8 als er geen is).
- **Multipart**-formulierbodies nemen inline delen en `< ./file`-delen, en vullen
  variabelen in de headers van delen en in bestandspaden in. Bestandsdelen worden vanaf schijf gestreamd,
  zodat een grote upload niet in het geheugen wordt gelezen. URL's worden automatisch procent-gecodeerd, ook emoji en
  niet-ASCII-hostnamen. Bodybestanden en `>>`-doelen blijven binnen de
  map van het verzoek; een symlink die eruit leidt, wordt geweigerd.
- **Basic- / Digest-authenticatie** in verkorte vorm: `Authorization: Basic user password` wordt
  voor je gecodeerd, en `Authorization: Digest user password` beantwoordt de
  challenge van de server (MD5, SHA-256 of SHA-512-256). Het wachtwoord mag
  spaties bevatten.

### Een verzoek een naam geven

Een later verzoek verwijst naar een eerder verzoek via de naam, als
`{{name.response.body.$.path}}`, `{{name.response.headers.Header-Name}}` of
`{{name.response.status}}`. Een verzoek krijgt zijn naam op een van twee manieren:

- Een commentaar `# @name login` (of `// @name login`) ergens in de sectie van het verzoek
  vóór de verzoekregel, of het scheidingsteken `###` erboven nu
  een titel heeft of niet.
- Zijn `### Title`, als het verzoek geen `@name` heeft. Een `@name` gaat
  voor de titel.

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

Elk `.http`-bestand bewaart de responses van zijn uitvoeringen zolang het open is, zodat je
`Sign in` één keer kunt uitvoeren en daarna `Fetch the profile` apart. Het
hele bestand uitvoeren (`http.runFile`) verstuurt de verzoeken op volgorde, zodat elk verzoek kan verwijzen
naar de verzoeken ervoor. De vastgelegde responses worden gewist als je een andere
omgeving kiest of het bestand sluit. Een verwijzing naar een verzoek dat niet is uitgevoerd, of dat
is mislukt, wordt in de waarschuwingen van de response genoemd.

### Een response in een bestand opslaan

Een regel `>>` na een verzoek schrijft de responsebody naar een bestand in de map van het
verzoek; het pad kan `{{variables}}` gebruiken. De twee vormen verschillen in wat ze doen
als het bestand al bestaat:

- `>> file.json` raakt een bestaand bestand nooit aan: het schrijft `file-1.json`, dan
  `file-2.json`, enzovoort.
- `>>! file` vervangt een bestaand bestand, maar alleen met een volledige, geslaagde
  response. Een foutstatus, of een body die is afgekapt, laat het bestand zoals het
  is. Vóór het vervangen legt Editora de vorige inhoud vast in
  [Lokale geschiedenis](/docs/local-history) (*Vóór HTTP-respons*), en het laat het bestand met rust als het bestand
  in de editor open is met niet-opgeslagen wijzigingen.

Het tabblad **Notities** van de response meldt wat er met elk doel is gebeurd: welke bestanden
zijn geschreven of vervangen, en welke niet en waarom.

## Vanaf de opdrachtregel

`editora http api.http` voert de verzoeken van een bestand uit zonder venster, zoals Alles uitvoeren
dat doet, en drukt elke response en elk testresultaat af, voor CI en scripts. De
opties kiezen de omgeving, stellen variabelen in en schrijven een JUnit XML-rapport;
het sluit af met 1 als een verzoek of een test mislukt. Zie
[.http-bestanden uitvoeren](/docs/cli#running-http-files).

## Meer over de HTTP-client

- [HTTP-tests en responsehandlers](/docs/http-client-scripts): controles zonder JavaScript, responsehandlers en pre-requestscripts, ze debuggen, sessievariabelen, en wat een handler mag doen.
- [Verzoeken uitvoeren en responses](/docs/http-client-responses): één verzoek of een bestand uitvoeren, resultaten op de verzoekregels, de responseweergave, mislukte verzoeken, resultaten van Alles uitvoeren en de verzoekgeschiedenis.
