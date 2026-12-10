---
title: Esecuzione di richieste e risposte
description: "Eseguire una richiesta o un file, i risultati sulle righe delle richieste, la vista della risposta, le richieste fallite, i risultati di Esegui tutte e la cronologia delle richieste."
source: 15b148cf72ec
---

Fa parte del [Client HTTP](/docs/http-client).

| Azione | Comando | Tasto Emacs | Altre mappature dei tasti |
| --- | --- | --- | --- |
| Eseguire la richiesta al cursore | `http.runRequest` | `C-c C-c` (o il ▶ nel margine) | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+R |
| Eseguire tutte le richieste del file | `http.runFile` | `C-c C-r` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+Enter |
| Annullare la richiesta in corso | `http.cancelRequest` | `C-c C-k` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+K |
| Selezionare l'ambiente | `http.selectEnvironment` | (palette, pillola Ambiente o barra di stato) | — |
| Mostrare o nascondere i risultati dopo le righe di richiesta | `http.toggleInlineResults` | (palette) | — |
| Copiare la richiesta come comando curl | `http.copyAsCurl` | (icona Copia come cURL) | — |
| Trasformare un comando curl negli appunti in una richiesta | `http.importCurl` | (palette) | — |
| Aprire il corpo della risposta in una scheda propria | `http.openResponseInTab` | (icona Apri in scheda) | — |

La colonna **Tasto Emacs** è la mappatura dei tasti Emacs predefinita; **Altre mappature dei tasti** indica
le combinazioni assegnate dalle mappature dei tasti CUA, Sublime Text, VS Code e IntelliJ IDEA (— dove
nessuna lo fa). Su macOS usano per lo più ⌘ al posto di Ctrl; il
[riferimento delle scorciatoie](/keybindings) elenca ogni mappatura dei tasti.

![Un file .http con una richiesta GET e il suo gestore della risposta, e il pannello della risposta accanto: un pulsante Esegui, una pillola di stato 200 OK, il selettore della risposta, le schede Corpo, Intestazioni, Richiesta e Note, e il corpo JSON formattato](/screenshots/docs/http-response.png "Eseguire una richiesta: la risposta si apre accanto al file.")

Nelle altre mappature dei tasti, Esegui richiesta è `Ctrl+Alt+R`, Esegui tutte è
`Ctrl+Alt+Shift+Enter` e Annulla è `Ctrl+Alt+K` (`Option+Cmd+R`,
`Option+Cmd+Shift+Enter` e `Option+Cmd+K` su macOS nelle mappature dei tasti CUA, Sublime e VS
Code). Il cursore può trovarsi in qualsiasi punto della sezione di una richiesta, compresa la
sua riga `###`. Anche **Esegui file** e il menu contestuale dell'editor su un file `.http`
ne eseguono le richieste. Mentre una richiesta è in corso, il suo ▶ diventa un ■; fai clic
per annullarla.

Un file `.http` non deve essere salvato per inviare richieste. Uno senza titolo usa
i file di ambiente del progetto, e le sue risposte vengono conservate quando lo salvi. Una
richiesta che ha bisogno della cartella del file (un file di corpo, una destinazione `>>`, `$dotenv`) non
viene inviata finché il file non è salvato. Le richieste di un file remoto (SFTP) non si possono ancora eseguire
da questo computer; Editora lo dice invece di inviarle.

La risposta appare come **anteprima** del file `.http` stesso, nella stessa
vista Editor / Diviso / Anteprima che usano tutti gli altri tipi di file ricchi, così la risposta
sta accanto alla richiesta che l'ha prodotta. Eseguire una richiesta dal ▶ nel margine
apre automaticamente la vista divisa, e la modalità di visualizzazione viene ricordata per ogni file. Cambia
vista con `view.togglePreview` e `view.toggleSplitPreview`, o con l'interruttore
fluttuante a 3 modalità in alto a destra. Escape nella vista della risposta torna
all'editor, e il corpo, le intestazioni e il testo della Richiesta rispondono ai tasti di movimento
e di copia della tua mappatura dei tasti (`M-w`, `C-n`, `M->` in Emacs).

## Risultati sulle righe delle richieste

Dopo l'esecuzione di una richiesta, la sua riga con metodo e URL mostra com'è andata, dopo il
testo: `200 OK · 83 ms · ✗ 1 of 3 tests`, `404 Not Found · 1 ms`,
`Connection refused` o `Not sent`. Lo stato è nel colore dell'esito,
i test falliti e gli errori degli script sono in rosso, e i test superati appaiono in modo discreto
(`✓ 3 tests`). Anche il ▶ nel margine prende il colore dell'esito: ambra per un
4xx, rosso per un 5xx, un errore o dei test falliti, e il colore d'accento per un 3xx;
un successo mantiene il ▶ verde.

- Fai clic su un risultato per mostrare quella risposta (una vista Editor passa a Diviso);
  passaci sopra con il mouse per vedere quando è stata eseguita.
- Il testo è disegnato dopo la riga, mai aggiunto a essa: non viene copiato,
  cercato, salvato o annullato.
- I risultati vengono dalla [cronologia](#history) del file, quindi tornano quando
  riapri il file. Un risultato resta finché la riga con metodo e URL è uguale a
  quando la richiesta è stata eseguita; modifica quella riga e il risultato sparisce. Modificare le
  intestazioni o il corpo lo mantiene.
- Una richiesta annullata lascia il risultato precedente, perché non viene conservata nella
  Cronologia.

**Mostra i risultati dopo ogni riga di richiesta**, nella sezione Client HTTP di
**Impostazioni → Web**, li disattiva (attivo per impostazione predefinita), come fa
**HTTP: Attiva/disattiva i risultati dopo le righe di richiesta**.

## La vista della risposta

La vista della risposta ha una riga di intestazione, una riga di schede e il contenuto della scheda.

**La riga di intestazione** contiene **Esegui**, con accanto il tasto di Esegui, poi lo stato
come pillola colorata (`200 OK`), il tempo e la dimensione (`32 ms · 44 B`),
l'ambiente in cui è stata inviata la richiesta, e il selettore **Cronologia**. Passa il mouse sullo
stato per vedere la riga di stato completa e quando è stata inviata la richiesta. **Esegui** invia
di nuovo la richiesta da cui proviene la risposta mostrata, trovata per nome (o per
metodo e URL) anche se il file è cambiato nel frattempo; diventa **Annulla** mentre
una richiesta è in corso.

**Le schede** sono:

| Scheda | Cosa mostra |
| --- | --- |
| **Corpo** | Il corpo della risposta (la scheda predefinita) |
| **Intestazioni** | Il protocollo e lo stato (`HTTP/2 200 OK`), poi le intestazioni come tabella di nomi e valori, con il loro numero sulla scheda |
| **Test** | I [test](/docs/http-client-scripts) della richiesta, il log degli script ed eventuali errori; il conteggio indica superati su totali, in rosso quando uno è fallito |
| **Richiesta** | La richiesta come è stata inviata, con le variabili compilate, e l'indirizzo a cui è terminato un reindirizzamento |
| **Note** | Gli avvisi (variabili non risolte, script saltati, intestazioni che non è stato possibile inviare, un reindirizzamento verso un altro host che portava intestazioni personalizzate) e i file scritti da `>>`; il conteggio è ambra quando c'è un avviso |

Intestazioni, Test e Note compaiono solo quando contengono qualcosa. Un'esecuzione
si apre su **Test** quando un test o uno script è fallito, e su **Corpo** quando la
richiesta non ha ricevuto risposta; gli avvisi non cambiano mai scheda. Altrimenti una scheda che hai scelto
resta da un'esecuzione all'altra finché la risposta ce l'ha. I tasti freccia, Home e End si spostano
tra le schede. Nella tabella Intestazioni, fai clic destro per copiare un valore, un'intestazione o tutte
le intestazioni; il tasto di copia copia le righe selezionate (`http.copyHeaderValue`,
`http.copyAllHeaders`).

**Le azioni** stanno alla fine della striscia delle schede come icone: **A capo** (righe lunghe del
corpo, `http.toggleResponseWrap`; la scheda Richiesta va sempre a capo), **Copia come cURL**, **Apri in scheda** e
**Salva risposta**. I loro tooltip mostrano i loro tasti. **Pulisci** è nel menu **⋯**.
In un pannello stretto il selettore Cronologia si restringe per primo, poi il tempo e la dimensione
si nascondono, poi la Cronologia passa a una seconda riga; le icone confluiscono nel menu ⋯, e
poi le schede mostrano solo i loro conteggi.

**Il corpo** viene decodificato da gzip o deflate e impaginato secondo il suo tipo:

- Il JSON viene formattato con un rientro di 2 spazi, un campo o elemento di array per
  riga (`"id": 42`), e `[]` / `{}` per quelli vuoti. L'NDJSON mostra un valore per
  riga, e **Salva risposta** e **Apri in scheda** danno a un corpo inviato come
  `application/x-ndjson` l'estensione `.jsonl`, così si apre come
  [JSON Lines](/docs/languages#supported-languages).
- L'HTML su una sola riga viene rientrato, un elemento di blocco per riga, con il testo in linea mantenuto
  sulla riga del suo blocco (`<h1>Not Found</h1>`). `pre`, `script`, `style` e
  i commenti vengono mantenuti esattamente; l'HTML già rientrato dal server viene lasciato com'è.
- L'XML su una sola riga viene rientrato.
- Un'immagine viene mostrata come immagine, con una didascalia (`PNG · 160 × 160 · 858 B`), una
  scacchiera sotto i pixel trasparenti, e **Adatta** / **100%**
  (`http.imageFit`, `http.imageActualSize`). Adatta, il valore predefinito, si limita a
  rimpicciolire un'immagine, mai a ingrandirla.
- Gli altri corpi binari vengono riassunti.

L'impaginazione vale solo per la vista: **Salva risposta** e **Apri in scheda** hanno il
corpo esattamente come è stato ricevuto. Le risposte oltre 50 MB vengono troncate, e la vista lo dice.

**Copia come cURL** produce un comando per bash o zsh che si può incollare in sicurezza e che
riproduce ciò che è stato inviato, compresi i file di corpo, i moduli, l'autenticazione Digest e
i reindirizzamenti, i tipi delle parti multipart e la versione HTTP, anche per una risposta
ripristinata dalla cronologia. **Importa cURL** legge un comando curl dagli appunti
(il "Copy as cURL" di un browser, `curl.exe` o una riga `$ curl` di un README) nel file `.http` attivo, o in una nuova scheda quando
nessun file `.http` è attivo; le righe di corpo che il formato non invierebbe (da una riga `>`,
`<>` o `###` in poi) diventano commenti, così un comando incollato non aggiunge mai un
gestore. **Salva risposta** scrive il corpo esattamente come è stato
ricevuto (un'immagine viene salvata come immagine); il testo con stato e intestazioni è la
seconda scelta nella finestra di dialogo.

## Prima, durante e dopo un'esecuzione

- **Prima della prima esecuzione**, e dopo **Pulisci**, la scheda Corpo dice cosa invierà Esegui
  ("Esegui invierà **Get a user**", la richiesta al cursore), mostra il tasto di
  Esegui ed elenca le richieste del file. Fai clic su una, o spostati su di essa e premi Enter,
  per eseguirla.
- **Mentre una richiesta è in corso**, lo stato dice "Invio di Get a user… 1.2 s"
  ("Invio di 3 di 10: …" in un Esegui tutte), con una sottile linea di avanzamento sotto la
  riga di intestazione. La scheda Corpo mostra una riga **Precedente** ("Precedente: 200 OK ·
  16:42:31 · Get a user") al posto del vecchio corpo; fai clic per vedere quella risposta.
- **Dopo Annulla**, lo stato dice "Annullato dopo 4.2 s", la riga Precedente
  torna, e la Cronologia mostra quella risposta selezionata.
- **Mentre attende una richiesta di attendibilità** (per i [segreti](/docs/http-client#secrets-and-trusted-folders) o
  gli [script](/docs/http-client-scripts#what-a-handler-may-do)), il pannello dice "In attesa della tua risposta…",
  senza orologio: non è ancora stato inviato nulla, e il tempo parte quando rispondi.
  Annullare mentre la richiesta è aperta torna a ciò che era mostrato prima.

## Quando una richiesta fallisce

Una richiesta che non ha ricevuto risposta si apre sulla scheda Corpo con una scheda informativa:

- un titolo che indica cosa è andato storto: **Connessione rifiutata**, **Host non trovato**,
  **Host irraggiungibile**, **Tempo scaduto**, **Problema di certificato**, **Connessione
  sicura non riuscita**, **Connessione chiusa**, **Non è un server HTTP**, **URL
  non valido**, **Non inviata** o **Lo script pre-richiesta non è stato eseguito**;
- la spiegazione, come una frase che puoi selezionare e copiare, come
  "Connessione rifiutata: c’è un server in ascolto su …?";
- **Esegui di nuovo** e **Copia come cURL** (disattivato per una richiesta mai inviata),
  più **Mostra l’output dello script** quando uno script pre-richiesta non è stato eseguito.

## Risultati di Esegui tutte

Dopo un Esegui tutte, un elenco delle sue richieste sta tra la riga di intestazione e le
schede.

- **La riga del titolo** dà l'esito come pillola colorata ("3 di 10 non riuscite",
  "Tutte le 10 riuscite", "Annullato · eseguite 2 di 4"), "test non riusciti in 2 richieste" in
  rosso quando ce ne sono, e quanto è durata l'esecuzione. **Solo errori** mantiene le
  richieste non riuscite, non inviate o con un test fallito
  (`http.toggleOnlyFailures`), e la freccia comprime l'elenco.
- **Ogni riga** mostra lo stato (il codice, "non riuscita" o "non inviata"), il
  nome della richiesta con il suo metodo e il percorso, il suo tempo e i suoi test (`✗ 2/3`,
  `✓ 3` o `—`).
- **Selezionare una riga** mostra quella risposta nelle schede. La prima richiesta
  non riuscita, altrimenti la prima con test falliti, viene selezionata quando l'esecuzione termina.
  Enter o un doppio clic porta alla richiesta nell'editor; fai clic destro per
  **Esegui di nuovo**, **Copia come cURL** o **Vai alla richiesta**
  (`http.runSelectedAgain`, `http.goToSelectedRequest`).

L'elenco occupa al massimo circa il 40% del pannello e scorre da solo. Sparisce
all'esecuzione successiva e con **Pulisci**. Un Esegui tutte annullato conserva ed elenca le
richieste che erano terminate.

## Cronologia

Il selettore **Cronologia** nella riga di intestazione contiene le risposte recenti del file,
ciascuna con il nome della sua richiesta e l'ora. Le ultime 10 vengono salvate nella cartella di
configurazione di Editora e tornano quando riapri il file. I corpi salvati sono limitati a 1 MB,
e i valori delle intestazioni di credenziali (Authorization, cookie, e intestazioni con nomi
come token, segreti, chiavi API e password) vengono mascherati, così come ogni valore che
un'esecuzione ha letto da `$processEnv`, `$env` o `$dotenv`. Una richiesta segnata
`# @no-log` non viene mai salvata. **HTTP: Mostra la cronologia delle risposte…**
(`http.showHistory`) apre il selettore dalla tastiera, e **HTTP: Esegui di nuovo la richiesta
mostrata** (`http.runShownAgain`) invia la richiesta della risposta passata
mostrata. **Pulisci**, nel menu ⋯ (`http.clearHistory`), svuota la cronologia del file,
copia salvata compresa. La cronologia segue un file rinominato o spostato, viene
rimossa con un file eliminato, ed è condivisa da tutte le finestre che mostrano il file.
**Esporta configurazione** la include solo quando spunti "Includi la cronologia delle risposte
HTTP".

I cookie durano per una sola esecuzione: Esegui tutte li condivide tra le sue richieste, e una
richiesta eseguita da sola parte senza nessuno.
