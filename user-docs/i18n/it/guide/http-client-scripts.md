---
title: Test HTTP e gestori delle risposte
description: "Controlli senza JavaScript, gestori delle risposte e script pre-richiesta, il loro debug, le variabili di sessione e cosa può fare un gestore."
source: 8946404cd642
---

Fa parte del [Client HTTP](/docs/http-client).

Una richiesta può verificare la sua risposta e conservarne dei valori per le richieste successive,
con righe `# @assert` e `# @capture` o con un gestore della risposta JavaScript.
Ogni test appare nella scheda **Test** della vista della risposta, con ✓ o ✗ e il motivo per cui è
fallito. Il conteggio della scheda indica superati su totali (`2/3`), in rosso quando un test è fallito,
e un'esecuzione con un test fallito si apre su quella scheda. Anche la riga della richiesta nell'editor
mostra il risultato (vedi [Risultati sulle righe delle richieste](/docs/http-client-responses#results-on-the-request-lines)).

## Controlli senza JavaScript

Le righe `# @assert` e `# @capture` vanno sopra la riga della richiesta, con le altre
[direttive](/docs/http-client#directives). Non richiedono né Node.js né una cartella attendibile:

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

Un `@assert` legge dalla risposta uno di questi:

- `status`, o `time` (millisecondi);
- `header Name` (il primo valore; i nomi non distinguono maiuscole e minuscole);
- `body` (il testo);
- un JSONPath in un corpo JSON: `$.user.id`, `$.items[0].name`, `$["a b"]`.

Lo confronta con `==`, `!=`, `<`, `<=`, `>` o `>=` (come numeri quando entrambi
i lati sono numeri, altrimenti come testo), `contains` (testo, o un elemento di un
array), `matches` (un'espressione regolare trovata in qualsiasi punto; ancorala con `^…$`),
oppure verifica `exists` / `!exists`. Il valore si scrive così com'è: `200`, `true`,
`null`, `"quoted text"` o testo semplice, mai una `{{variable}}`.

`# @capture name = subject` conserva un valore `status`, `header Name`, `body` o JSONPath
come `{{name}}`. Una cattura che non trova nulla cancella il nome e lo dice negli
avvisi.

## Gestori delle risposte

Un gestore della risposta JavaScript viene eseguito dopo l'arrivo della risposta, sul tuo
[Node.js](https://nodejs.org). Scrivilo dopo la richiesta, in linea o in un file
accanto al file `.http`:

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

I gestori usano l'API di JetBrains:

| Oggetto | Cosa contiene |
| --- | --- |
| `client` | `test(name, fn)`, `assert(condition, message)`, `log(…)` (anche `console.log`), `exit()`, `global.get/set/clear/clearAll/isEmpty` |
| `response` | `body` (analizzato quando la risposta è JSON, altrimenti testo), `status`, `headers.valueOf(name)` / `valuesOf(name)`, `contentType.mimeType` / `.charset`, `cookies()`, `cookiesByName(name)` |
| `request` | `method`, `url`, `body` e `headers` come sono stati inviati (`tryGetSubstituted()`, e `getRaw()` come sono scritti), `environment.get(name)`, `variables.get(name)` |
| `jsonPath(value, path)` | Un valore da un oggetto o da un testo JSON: `jsonPath(response.body, "$.items[0].id")` |

Un test la cui funzione restituisce una promise viene atteso, quindi si può usare `fetch`
con `await`. Un errore ferma il gestore e appare nella scheda Test con la sua
riga nel file `.http` (o nel file del gestore); senza test da contare,
l'intestazione della scheda dice **Errore dello script di gestione della risposta** e il suo conteggio è una ✗ rossa.
Anche le righe di `client.log` appaiono lì, sotto **Output dello script** quando sono tutto ciò
che c'è. `xpath`, le risposte in streaming e
`crypto.subtle` non sono ancora supportati.

## Script pre-richiesta

Uno script pre-richiesta viene eseguito prima che la sua richiesta venga risolta e inviata. Scrivilo
sopra la riga della richiesta, in linea o in un file:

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

Uno script pre-richiesta ha `client` (come in un gestore), `request` (`url`, `headers`
e `body` con `tryGetSubstituted()` per la richiesta per quanto si risolve
prima dello script e `getRaw()` come è scritta, `method`, `environment.get`,
`variables.get`) e:

| Funzione di supporto | Cosa fa |
| --- | --- |
| `request.variables.set(name, value)` | Una variabile solo per questa richiesta, usata come `{{name}}`. Prevale su ogni altra variabile, comprese le righe `@name = value` del file |
| `crypto.sha256()`, `crypto.md5()`, `crypto.sha1()`, `crypto.sha384()`, `crypto.sha512()`, `crypto.sha3("256")` | Un hash: `.updateWithText(text)`, `.updateWithHex(hex)` o `.updateWithBase64(text)`, poi `.digest().toHex()` o `.digest().toBase64(urlSafe)` |
| `crypto.hmac.sha256()` (e gli altri) | Un HMAC: prima `.withTextSecret(secret)`, `.withHexSecret(hex)` o `.withBase64Secret(text)`, poi come un hash |
| `jwt.sign(payload, key, options)` / `jwt.verify(token, key, options)` / `jwt.decode(token)` | JSON Web Token con un segreto (HS256/384/512) o una chiave PEM (algoritmi RS, PS ed ES); le opzioni includono `algorithm`, `expiresIn`, `audience`, `issuer`, `subject` |

`crypto` e `jwt` funzionano anche nei gestori delle risposte. Se uno script pre-richiesta non può
essere eseguito (una cartella non attendibile, nessun Node.js, un errore, un timeout), la sua richiesta **non
viene inviata**, e la vista della risposta si apre su una scheda **Lo script pre-richiesta non è stato
eseguito** che dice perché (vedi [Quando una richiesta fallisce](/docs/http-client-responses#when-a-request-fails));
le altre richieste di un Esegui tutte vengono comunque eseguite. Uno script fermato da un errore
lo mostra nella scheda Test, sotto **Errore dello script pre-richiesta**; il pulsante
**Mostra l’output dello script** della scheda informativa lo apre. `client.exit()` termina lo script e
invia la richiesta.

## Debug degli script

**HTTP: Esegui il debug della richiesta al cursore** (`http.debugRequest`) invia la richiesta al
cursore con i suoi script pre-richiesta e gestori delle risposte sotto il
[debugger JavaScript](/docs/javascript-typescript#debugging). È anche **Debug della richiesta** nel
menu contestuale di un file `.http`, ed è ciò che fa Debug in un file `.http`. Uno
script si ferma ai suoi breakpoint con lo stack delle chiamate, le variabili, le espressioni di controllo e
il passo passo di qualsiasi sessione JavaScript. Quando continui, la richiesta prosegue.

- Imposta i breakpoint sulle righe di un blocco `{% %}` nel file `.http` stesso,
  o in un file di script `./check.js`. Altrove in un file `.http` non c'è
  nulla su cui fermarsi, quindi lì non viene impostato nessun breakpoint.
- Richiede il debug JavaScript, come per un file `.js`:
  [installa vscode-js-debug](/docs/debugging-adapters#installing-adapters), e lascia
  **Abilita il debug (DAP)** attivo in **Impostazioni → Debug** (è attivo per impostazione predefinita).
- Uno script in pausa non viene fermato dal timeout degli script. Se il debugger non si è
  collegato dopo 30 secondi, lo script viene fermato.
- **Riavvia** non invia di nuovo la richiesta; esegui di nuovo Debug della richiesta.
- Lo script viene eseguito come al solito: solo da una cartella attendibile, senza le tue
  variabili d'ambiente, sotto il modello di permessi di Node. L'inspector di Node è
  consentito solo per Debug della richiesta, su una porta casuale di questo computer. Node può
  ammettere un debugger sotto il suo modello di permessi da Node.js 24.12 in poi; con un
  Node più vecchio, uno script in debug viene eseguito senza il modello di permessi, e
  la console di debug, la barra di stato e gli avvisi della risposta lo dicono.

## Variabili di sessione

Ciò che `client.global.set` o `@capture` conservano viene usato dalle richieste successive come
`{{name}}`: dalle richieste successive di un **Esegui tutte**, o quando le esegui una
per una, finché il file è aperto. Ha la precedenza su una variabile d'ambiente
con lo stesso nome, e una riga `@name = value` nel file ha la
precedenza su di essa. Il suo valore viene inviato così com'è: un `{{…}}` al suo interno non viene
compilato. Le variabili di sessione vengono cancellate quando scegli un altro ambiente o
chiudi il file. Un `{{name}}` che il file imposta in questo modo (con `@capture`, o con
`client.global.set` o `request.variables.set` in uno script in linea o in un file di script
che il file esegue) non viene sottolineato come non risolto. Dopo che modifichi un file di
script, le sottolineature si aggiornano la volta successiva in cui il file `.http` viene controllato: quando
lo modifichi o scegli un altro ambiente.

`client.global.headers.set(name, value)` aggiunge un'intestazione alle richieste
successive, e alla propria richiesta quando la imposta uno script pre-richiesta. Un'intestazione
con quel nome della richiesta stessa prevale, un'intestazione `Host` non viene mai impostata, e
`client.global.headers.clear(name)` ne rimuove una. Le intestazioni globali vengono cancellate con
le variabili di sessione.

## Cosa può fare un gestore

I gestori e gli script pre-richiesta sono codice arrivato con la cartella, quindi
vengono eseguiti solo da una cartella **attendibile**: Editora chiede una volta per esecuzione, con **Annulla** come
pulsante predefinito, e la risposta è la stessa attendibilità che usano
i [segreti](/docs/http-client#secrets-and-trusted-folders) e gli script di build. In una cartella che
non consideri attendibile, i gestori vengono saltati con un avviso mentre `@assert` e `@capture`
vengono comunque eseguiti, e una richiesta con uno script pre-richiesta non viene inviata. Anche un file di script
deve trovarsi in una cartella attendibile, e pesare al massimo 1 MB.

Node.js viene avviato senza le tue variabili d'ambiente, quindi un gestore non può leggere un
token da `process.env`. Su Node.js 20 o successivo viene eseguito sotto il modello di permessi
di Node: non può scrivere file, avviare processi o usare worker thread. Un valore che la
richiesta ha letto da `$processEnv`, `$env` o `$dotenv` arriva al gestore mascherato.
Uno script **può** fare richieste di rete. Viene fermato dopo 10 secondi. Gli script
in un file remoto (SFTP) non vengono eseguiti.

Gli script non vedono mai i segreti: `request.environment.get` restituisce i valori dell'ambiente
come sono scritti, quindi `{{$dotenv KEY}}` resta quel testo. Tieni una chiave di firma in
`http-client.private.env.json` come valore semplice. Un valore impostato da uno script viene inviato così
com'è, mai compilato, quindi uno script non può far leggere a una richiesta `$env` o
`$dotenv`. Quando una richiesta che legge un segreto va a un host costruito dal valore di uno
script (o di una risposta precedente), la richiesta di conferma per i segreti dice che l'host è
scelto da una risposta precedente o da uno script.

**Impostazioni → Web** disattiva gli script, sceglie il Node.js da usare e imposta il
timeout. Se lasciato vuoto, gli script vengono eseguiti sullo stesso Node.js di Esegui: il
`.nvmrc` o `.node-version` di un progetto, poi l'impostazione **Node.js**, poi `node` nel
`PATH` (vedi [Quale Node.js viene eseguito](/docs/javascript-typescript#running)). Una riga Rilevato
sotto **Node.js per gli script HTTP** dice se quel node è presente (*node: trovato
(/usr/bin/node)* o *node: non trovato*), e le righe degli script sono in grigio mentre
il client HTTP o i suoi script sono disattivati. Il
[Doctor](/docs/doctor) mostra quale Node.js li esegue e se il modello di permessi
è attivo.
