---
title: Client HTTP
description: "Invia richieste HTTP da file .http e .rest, con ambienti, variabili e concatenamento delle richieste."
source: 4f93c48e1fad
---

Apri un file `.http` o `.rest` e fai clic sul ▶ verde accanto a una richiesta per
inviarla. Usa il client HTTP integrato nel JDK, quindi non c'è nessuno strumento esterno da
installare. Il client HTTP è **attivo per impostazione predefinita**; il suo interruttore è la sezione Client HTTP
di **Impostazioni → Web** (o `view.toggleHttpClient`).

Il formato dei file è il formato delle richieste HTTP di JetBrains, più un po' di sintassi dell'estensione
REST Client di VS Code (`$dotenv`, `$processEnv`, `$datetime`, `$shared` e i
riferimenti `{{name.response…}}`).

## Scrivere le richieste

Separa le richieste con una riga `###`. Una richiesta è un metodo e un URL seguiti da
intestazioni e da un corpo facoltativo, separato dalle intestazioni da una riga vuota:

```http
### Get a user
GET https://api.example.com/users/42
Accept: application/json

### Create one
POST https://api.example.com/users
Content-Type: application/json

{ "name": "Ada" }
```

- **La riga della richiesta.** Il metodo può essere in maiuscolo o minuscolo (`get` viene inviato come `GET`), e
  i metodi personalizzati come `PROPFIND` o `QUERY` vengono inviati come sono scritti. Una riga con
  solo un URL è un `GET`. Un URL senza schema riceve `http://`, e
  `GET /path` con un'intestazione `Host:` prende l'host da quell'intestazione. Una query può
  continuare su righe rientrate che iniziano con `?` o `&`. `HTTP/1.1` o `HTTP/2` alla
  fine della riga sceglie il protocollo; senza, le richieste `http://` usano
  HTTP/1.1 e le richieste `https://` negoziano HTTP/2.
- **Intestazioni.** Una riga rientrata sotto un'intestazione ne continua il valore. Un'intestazione `Host`
  può essere impostata per raggiungere un host virtuale tramite IP.
- **Commenti.** Le righe che iniziano con `#` o `//` sono commenti, anche dentro un corpo:
  non vengono inviate. Per inviare righe del genere, metti il corpo in un file e usa
  `< ./file` (vedi [Concatenamento, corpi e autenticazione](#chaining-bodies-and-auth)).
- **Un `{{` letterale.** Scrivi `\{{` per inviare `{{` come testo (il corpo di un modello, per esempio);
  Importa cURL scrive così ogni `{{` di un comando incollato, in modo che il testo incollato
  non legga mai le tue variabili.
- **Non supportato.** Le richieste `GRAPHQL`, `WEBSOCKET` e `GRPC` vengono segnalate come
  non supportate e non vengono inviate. Gli script JavaScript pre-richiesta (`< {% … %}`) e
  i gestori delle risposte (`> {% … %}`) vengono eseguiti: vedi
  [Test HTTP e gestori delle risposte](/docs/http-client-scripts).

### Direttive

Le righe di commento sopra la riga della richiesta impostano opzioni per quella richiesta:

| Direttiva | Effetto |
| --- | --- |
| `# @name login` | Dà un nome alla richiesta, per il [concatenamento](#naming-a-request) |
| `# @no-redirect` | Non seguire i reindirizzamenti |
| `# @no-cookie-jar` | Non inviare né conservare i cookie |
| `# @no-auto-encoding` | Invia l'URL esattamente come è scritto |
| `# @no-log` | Tieni la risposta fuori dalla [cronologia](/docs/http-client-responses#history) salvata |
| `# @timeout 5 s` | Rinuncia quando il server resta in silenzio per questo tempo |
| `# @connection-timeout 2 s` | Rinuncia a connetterti dopo questo tempo |
| `# @assert status == 200` | Verifica la risposta (vedi [Controlli senza JavaScript](/docs/http-client-scripts#checks-without-javascript)) |
| `# @capture token = $.token` | Conserva un valore della risposta come `{{token}}` |

I timeout accettano `ms`, `s` o `m`; un numero da solo indica secondi. Senza di essi una
connessione ha 15 s, le intestazioni della risposta 60 s e l'intero corpo 5 minuti.

## Variabili e ambienti

`{{name}}` viene sostituito dal valore di una variabile, nell'URL, nelle intestazioni, nel corpo e nei
percorsi `>>`. Le variabili provengono da:

- **Righe `@name = value`** nel file. Una dichiarazione vale per le richieste
  sotto di essa; una successiva con lo stesso nome prende il suo posto da lì in poi.
- **Ambienti**, definiti in `http-client.env.json`, con i segreti in
  `http-client.private.env.json` (tieni quest'ultimo fuori da Git). Editora li legge
  dalla cartella del file di richiesta, o dalla cartella più vicina sopra di essa, fino alla radice
  del progetto aperto, altrimenti alla radice del repository Git (o Mercurial, Subversion) del file;
  fuori da un repository conta solo la cartella del file stesso. Scegline uno come descritto
  in [Scegliere un ambiente](#choosing-an-environment); l'elenco include
  gli ambienti definiti solo nel file privato. Una sezione `$shared` vale
  per ogni ambiente. Il file privato prevale
  su quello pubblico, e un ambiente con nome prevale su `$shared`. Gli oggetti
  annidati si raggiungono con i punti (`{{client.host.url}}`) o con gli indici
  (`{{users[0].name}}`), e un valore può fare riferimento a un altro valore dell'ambiente
  (non alle righe `@var` del file). I file possono contenere commenti `//` e virgole
  finali; uno che non si riesce a leggere viene indicato nel menu degli ambienti, negli avvisi
  della risposta e nei segni dell'editor.
- **Variabili dinamiche**: `{{$uuid}}`, `{{$timestamp}}`, `{{$isoTimestamp}}`,
  `{{$randomInt}}` (o `{{$randomInt 1 10}}`), `{{$random.integer(1, 100)}}`,
  `{{$random.float}}`, `{{$random.alphabetic(8)}}`,
  `{{$random.alphanumeric(8)}}`, `{{$random.hexadecimal(8)}}`,
  `{{$random.email}}`, e `{{$datetime iso8601}}` /
  `{{$localDatetime "DD-MM-YYYY" -1 d}}` con un formato (`iso8601`, `rfc1123`, o un pattern Day.js o
  Java; in Day.js, metti il testo letterale tra `[brackets]`, perché una lettera sconosciuta viene
  segnalata) e uno scostamento facoltativo (`y`, `M`, `w`, `d`, `h`, `m`, `s`, `ms`).
  `{{$timestamp}}`, `{{$isoTimestamp}}` e `{{$datetime}}` sono in UTC ovunque
  tu sia; `{{$localDatetime}}` usa il tuo fuso orario.
- **Il tuo sistema**: `{{$env.NAME}}` o `{{$processEnv.NAME}}` legge una
  variabile d'ambiente, e `{{$dotenv.NAME}}` legge un file `.env` accanto al
  file di richiesta (un file normale di al massimo 1 MB dentro quella cartella; un link che
  porta altrove non viene letto).

Una variabile che non si può risolvere (un errore di battitura, nessun ambiente selezionato, una richiesta
che il file non ha) viene sottolineata mentre digiti; passaci sopra con il mouse per conoscerne il motivo.
Quando uno degli ambienti del file la definisce, una correzione rapida **Usa l'ambiente dev**
seleziona quell'ambiente: è nel menu contestuale e nel popup Azioni
codice (`lsp.codeActions`), che serve un file `.http` senza un
language server. Con un altro ambiente selezionato, il motivo dice quali
ambienti definiscono la variabile. Se la invii comunque, parte come valore
vuoto, e la risposta la elenca tra i suoi avvisi, indicando anche quegli
ambienti. Digitare `{{` propone le variabili disponibili in quel punto, le variabili
dinamiche, le chiavi del file `.env` e `name.response.` per ogni richiesta del
file.

### Scegliere un ambiente

L'ambiente si sceglie per ogni file `.http`, dal momento in cui il file si apre, così
la prima esecuzione di un file parte già in quell'ambiente:

- **La pillola Ambiente** sta accanto all'interruttore Editor / Diviso / Anteprima in ogni modalità
  di visualizzazione: "● Ambiente: dev", o un tenue "Nessun ambiente". Fai clic per aprirne il menu: gli
  ambienti del file, **Nessun ambiente**, qualsiasi problema nel leggere i file di ambiente,
  e **Apri http-client.env.json** (e il file privato, quando c'è).
  In una cartella senza file di ambiente, il menu dice che non è stato trovato nessun `http-client.env.json`
  accanto al file.
- **La barra di stato** mostra la stessa scelta ("Ambiente: dev", o "Nessun ambiente") per
  il file `.http` attivo; fai clic per lo stesso menu.
- **HTTP: Seleziona ambiente** (`http.selectEnvironment`) apre il menu dalla
  tastiera, anche prima di qualsiasi esecuzione. I tasti freccia ed Enter scelgono; Escape torna
  all'editor.

![environments.http aperto con il menu degli ambienti aperto dalla sua pillola Ambiente: dev, prod e local, Nessun ambiente spuntato, e Apri http-client.env.json e Apri http-client.private.env.json](/screenshots/docs/http-environments.png "Il menu della pillola Ambiente: scegli un ambiente, o apri i file che li definiscono.")

La scelta viene ricordata con la cronologia del file, così torna quando
riapri il file. Ogni risposta registra l'ambiente in cui è stata inviata: la
vista della risposta lo mostra accanto al tempo e alla dimensione ("amb. dev"), e la Cronologia lo
conserva.

### Segreti e cartelle attendibili

Una richiesta che legge `$processEnv`, `$env` o `$dotenv` (in qualsiasi forma: direttamente,
tramite una riga `@var` o un valore dell'ambiente, in un'intestazione, in un file di corpo `<@` o
in una parte multipart `<@`) viene eseguita solo da una cartella **attendibile**. In una cartella che
non hai reso attendibile, Editora chiede prima, indicando le variabili come sono scritte (mai i loro
valori) e gli host a cui va la richiesta, o che un host viene scelto da una risposta
precedente; un reindirizzamento può portare a un altro host. **Annulla** è il pulsante predefinito.
Se rifiuti, non viene inviato nulla che legga un segreto; in un Esegui tutte, le richieste
che non ne leggono nessuno partono comunque.
È la stessa attendibilità che permette l'esecuzione degli script di build di un progetto, quindi a un progetto
che hai reso attendibile non viene chiesto di nuovo. Per le richieste che non leggono segreti non viene mai
chiesto nulla.

## Concatenamento, corpi e autenticazione

- Il **concatenamento delle richieste** fa riferimento alla risposta di una richiesta precedente, così un login può
  passare un token alla chiamata successiva. Vedi [Dare un nome a una richiesta](#naming-a-request).
- I **corpi** possono essere in linea, o provenire da un file: `< ./body.json` invia il file
  così com'è, e `<@ ./body.json` (o `<@latin1 ./body.json`) ne compila prima le
  `{{variables}}`. Anche il percorso può usare variabili (`< ./fixtures/{{env}}.json`). I corpi di testo sono codificati nel charset indicato
  dall'intestazione `Content-Type` (UTF-8 se non ce n'è).
- I corpi di modulo **multipart** accettano parti in linea e parti `< ./file`, e compilano
  le variabili nelle intestazioni delle parti e nei percorsi dei file. Le parti di file vengono lette in streaming dal disco,
  quindi un upload grande non viene caricato in memoria. Gli URL vengono codificati automaticamente con la codifica percentuale, comprese le emoji e
  i nomi host non ASCII. I file di corpo e le destinazioni `>>` restano dentro la
  cartella della richiesta; un link simbolico che ne esce viene rifiutato.
- Scorciatoia per l'autenticazione **Basic / Digest**: `Authorization: Basic user password` viene
  codificato per te, e `Authorization: Digest user password` risponde alla
  sfida del server (MD5, SHA-256 o SHA-512-256). La password può contenere
  spazi.

### Dare un nome a una richiesta

Una richiesta successiva fa riferimento a una precedente per nome, come
`{{name.response.body.$.path}}`, `{{name.response.headers.Header-Name}}` o
`{{name.response.status}}`. Una richiesta riceve il suo nome in uno di due modi:

- Un commento `# @name login` (o `// @name login`) in qualsiasi punto della sezione
  della richiesta prima della riga della richiesta, che il separatore `###` sopra di essa
  abbia o no un titolo.
- Il suo `### Title`, quando la richiesta non ha `@name`. Un `@name` ha la precedenza
  sul titolo.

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

Ogni file `.http` conserva le risposte delle sue esecuzioni finché è aperto, così puoi
eseguire `Sign in` una volta e poi eseguire `Fetch the profile` da solo. Eseguire
l'intero file (`http.runFile`) invia le richieste in ordine, così ciascuna può fare riferimento
a quelle precedenti. Le risposte catturate vengono cancellate quando scegli un altro
ambiente o chiudi il file. Un riferimento a una richiesta che non è stata eseguita, o che
è fallita, viene elencato negli avvisi della risposta.

### Salvare una risposta in un file

Una riga `>>` dopo una richiesta scrive il corpo della risposta in un file nella
cartella della richiesta; il percorso può usare `{{variables}}`. Le due forme differiscono in ciò che fanno
quando il file esiste già:

- `>> file.json` non tocca mai un file esistente: scrive `file-1.json`, poi
  `file-2.json`, e così via.
- `>>! file` sostituisce un file esistente, ma solo con una risposta completa e
  riuscita. Uno stato di errore, o un corpo troncato, lascia il file com'è.
  Prima di sostituirlo, Editora registra il contenuto precedente nella
  [Cronologia locale](/docs/local-history) (*Prima di una risposta HTTP*), e lascia stare il file quando il file
  è aperto nell'editor con modifiche non salvate.

La scheda **Note** della risposta riporta cosa è successo a ogni destinazione: quali file
sono stati scritti o sostituiti, e quali no e perché.

## Dalla riga di comando

`editora http api.http` esegue le richieste di un file senza una finestra, come fa Esegui
tutte, e stampa ogni risposta e ogni risultato dei test, per la CI e gli script. Le sue
opzioni scelgono l'ambiente, impostano le variabili e scrivono un report JUnit XML;
esce con 1 quando una richiesta o un test fallisce. Vedi
[Eseguire file .http](/docs/cli#running-http-files).

## Altro sul client HTTP

- [Test HTTP e gestori delle risposte](/docs/http-client-scripts): controlli senza JavaScript, gestori delle risposte e script pre-richiesta, il loro debug, le variabili di sessione e cosa può fare un gestore.
- [Esecuzione di richieste e risposte](/docs/http-client-responses): eseguire una richiesta o un file, i risultati sulle righe delle richieste, la vista della risposta, le richieste fallite, i risultati di Esegui tutte e la cronologia delle richieste.
