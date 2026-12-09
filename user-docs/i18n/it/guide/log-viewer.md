---
title: Visualizzatore di log del server
description: "File di log con colori per gravità, un pulsante Segui che sopravvive alla rotazione, log enormi aperti dalla fine e filtri dal vivo per livello e testo."
source: 18b5e39a9d8f
---

Apri un file di log ed Editora passa a una modalità log dedicata, pensata per
leggere l'output dei server. È **attiva per impostazione predefinita** (Impostazioni → Editor → Log; si attiva o disattiva
con *Vista: Attiva/disattiva visualizzatore di log*).

![Un log con stack trace aperto in Modalità Visualizzazione: voci ERROR colorate di rosso, frame di stack Java, Python e Node, e la barra di controllo del log con un filtro per livello e un filtro di testo](/screenshots/features/log-viewer.png "Un file di log nel visualizzatore di log, con i filtri per livello e per testo della barra di controllo.")

## Quali file si aprono come log

Un file si apre in modalità log quando il suo nome dice che è un log:

- `*.log`.
- Log ruotati: `app.log.1`, `app.log.2026-10-06` e nomi che terminano con `.old` o `.bak`.
- Nomi in stile Apache: `access_log`, `error_log`, anche con un numero di rotazione.
- `syslog`, `dmesg`, `catalina.out` e `nohup.out`, anche con un numero di rotazione
  (`syslog.1`).

Anche un log compresso da logrotate (`app.log.2.gz`, `syslog.3.gz`) si apre,
decompresso e in sola lettura, così puoi filtrarlo come qualsiasi log senza prima
estrarlo. Se ne mostrano fino a 16 MB; per uno più grande, sono gli ultimi 16 MB,
le righe più recenti. Anche qualsiasi altro file `.gz` si apre decompresso e in sola lettura.
Segui non è disponibile per un log compresso, dato che non cresce più. Gli archivi
di più file (`.tar.gz`, `.zip`) non si aprono in questo modo.

Un file di testo semplice il cui nome non basta a deciderlo, come `server.out`,
`worker.err` o un file senza estensione (come gran parte di `/var/log`), viene controllato
in base al contenuto: si apre come log quando abbastanza delle sue prime righe riportano un livello o
iniziano con un timestamp.

Per tutto il resto, **Log: visualizza come log** (`log.viewAsLog`) mostra il file corrente
come log. È un interruttore: eseguilo di nuovo per tornare alla vista semplice. Editora
ricorda la scelta per quel file, anche quando disattivi un file che era stato
riconosciuto dal contenuto.

## Evidenziazione della gravità

Le righe sono colorate per livello (ERROR / WARN / INFO / DEBUG / TRACE, con FATAL
disegnato come ERROR), sia nel testo sia
come **barra sul bordo sinistro** che funziona anche su log enormi. Riconosce i formati
comuni: Logback / Log4j, `java.util.logging`, syslog, nginx, strutturati / JSON,
zerolog e log di accesso.

Riconosce anche:

- Il **logger di console .NET** (`trce:`, `dbug:`, `info:`, `warn:`, `fail:`,
  `crit:`).
- Un **livello minuscolo dopo un timestamp** (`2026-10-06T12:00:00Z error …`).
- Le **righe syslog con un prefisso di livello nel messaggio** (`… sshd[123]: error: …`).
- **klog** (Kubernetes), dove il livello è la prima lettera della riga
  (`E1006 12:00:00.000000 …`).
- I **livelli numerici di pino / bunyan** (`"level":50`).
- Una **chiave di livello JSON in qualsiasi punto della riga** (`level`, `lvl`, `severity`,
  `levelname`), dato che le chiavi di una voce JSON arrivano in qualsiasi ordine.
- I **log di accesso** in base al codice di stato: 5xx come errore, 4xx come avviso.

All'interno di una riga, le parti hanno colori propri: il timestamp, il livello,
l'id di processo di Spring Boot e `---`, un thread tra parentesi quadre, il logger, le
classi di eccezione nominate in un messaggio, `Caused by:` e un frame di stack con la sua
posizione `File.java:12`. Le console Esegui e Output colorano l'output dei programmi
allo stesso modo, e lo filtrano con la stessa barra (vedi
[Eseguire programmi](/docs/run-debug)).

Al di fuori di queste posizioni una parola di livello deve essere maiuscola, così la parola "error"
all'interno di un messaggio non ricolora una riga INFO. Una riga senza livello, come un
frame di uno stack trace, appartiene alla voce sopra di essa e ne prende il colore.

### Avvisi ed errori sulla barra di scorrimento

Una sottile striscia sopra la barra di scorrimento segna ogni riga WARN in ambra e ogni
riga ERROR o FATAL in rosso, con l'intero log mappato sulla sua altezza, così puoi
vedere dov'è il problema senza scorrere. Passa il mouse su un segno per leggerne la riga, e
fai clic per andarci. Quando è attivo un filtro, la striscia segna le righe che il filtro
ha mantenuto. Uno stack trace viene segnato una sola volta, alla prima riga della sua voce.

## La barra di controllo

La modalità log aggiunge sopra il testo una barra con questi controlli, tutti raggiungibili con Tab:

- Un pulsante **Segui** con etichetta.
- Un **elenco dei livelli**: *Tutti i livelli*, *Trace e superiori*, *Debug e superiori*, *Info e superiori*,
  *Warn e superiori*, *Error e superiori* e *Solo Fatal*.
- Un **campo filtro** per le voci da mostrare.
- Un **campo nascondi** per le voci da nascondere.
- **Aa**, che fa distinguere maiuscole e minuscole a entrambi i campi.

Mentre un filtro è attivo, la barra mostra quanta parte del log è visibile, per esempio
*65 di 185 righe*. **Log: vai al filtro** (`log.focusFilter`) porta la tastiera nel
campo filtro, ed Escape riporta al log. Mentre la tastiera è nella
barra, il tasto Maiuscole/minuscole di Trova attiva e disattiva **Aa**.

La barra e i comandi della palette mostrano lo stesso stato: un livello o un pattern impostato
con **Log: filtra per livello**, **Log: filtra per pattern** o **Log: nascondi
le voci corrispondenti** compare nella barra.

## Segui e log di grandi dimensioni

- **Segui** (`tail -f`): il pulsante Segui nella barra di controllo trasmette le nuove righe
  man mano che il file cresce e scorre automaticamente fino in fondo. Continua a trasmettere anche mentre
  il buffer è in sola lettura.
- **Apertura dalla fine**: i log molto grandi si aprono in sola lettura alla fine, così non
  aspetti che un file di diversi gigabyte si carichi dall'inizio.

I log si aprono in **Modalità Visualizzazione** (sola lettura con un banner *Attiva modifica*) per
impostazione predefinita, dato che servono per essere letti.

### Cosa fa Segui mentre leggi

Le nuove righe vengono aggiunte senza spostare il cursore né perdere la selezione. La
vista resta agganciata alla fine solo mentre sei alla fine; scorri verso l'alto per leggere e
resta dove sei. Mettere in pausa Segui e riattivarlo riprende da dove
si era fermato, così le righe scritte nel frattempo non vengono saltate.

Un log seguito non fa comparire la richiesta "File modificato su disco", e
le righe seguite non vengono registrate come modifiche: la scheda non diventa non salvata e Annulla
non le rimuove.

Segui è disponibile solo per i file locali.

### Rotazione

Segui continua attraverso la rotazione dei log. Quando il file viene rinominato o
troncato, Segui attende finché il file manca, poi legge il nuovo file dal
suo inizio e lo mostra al posto del vecchio. La barra di stato indica che il log
è stato ruotato.

Se hai digitato modifiche non salvate nel log, una rotazione non le sostituisce.
Segui invece si ferma, con un messaggio che dice che si è fermato per conservare le tue modifiche.

### Il limite di 12 MB di Segui

Per limitare la memoria, Segui aggiunge al massimo **12 MB** a ciò che la scheda conteneva quando Segui
è partito. Il limite conta solo ciò che Segui aggiunge, così un log grande che era
già aperto mantiene il suo inizio. Quando il testo aggiunto supera il limite, le righe più vecchie
vengono scartate e la barra di controllo segnala *righe più vecchie scartate*.

Una scheda che ha scartato righe contiene solo la fine del log, quindi Editora si rifiuta di
salvarla: il salvataggio troncherebbe il file su disco.

## Log dal vivo da altre fonti

**Log: apri flusso di log…** (`log.openStream`) mostra un log che un comando
stampa man mano che cresce, in una nuova scheda in sola lettura con i colori di livello, i filtri
e Segui del visualizzatore di log. Scegli da dove proviene:

| Fonte | Cosa viene eseguito | Cosa digiti |
| --- | --- | --- |
| Container… | `docker logs -f --tail 1000` (o il motore di container impostato nelle Impostazioni) | un container in esecuzione, scelto da un elenco |
| Kubernetes… | `kubectl logs -f --tail=1000` | `pod/name`, `deploy/api -n shop` |
| Unità systemd… | `journalctl -f -n 1000 -o short-iso -u` | `nginx` |
| File via SSH… | `ssh host tail -n 1000 -F path` | `user@host:/var/log/app.log` |
| Comando… | il comando che digiti | `docker compose logs -f api` |

Ognuno parte dalle ultime 1000 righe. Un comando e un'unità systemd vengono eseguiti dove
vengono eseguiti gli strumenti del progetto, cioè sul server per un progetto remoto; gli altri
vengono eseguiti su questo computer. File via SSH usa l'`ssh` del sistema con
`BatchMode=yes`, quindi richiede una chiave o un agente, non una password.

Disattivare Segui mette in pausa la scheda: il comando continua a essere eseguito e le sue nuove righe attendono
(fino a 12 MB) finché non segui di nuovo. Chiudere la scheda ferma il comando. Quando
il comando termina, la barra di stato lo segnala con il suo codice di uscita.

## Riepilogo di un log

**Log: riepiloga** (`log.summarize`) apre in una nuova scheda un report Markdown del log attivo,
sull'intero log anche mentre è attivo un filtro:

- Quante righe e voci contiene, e il periodo che copre.
- Quante voci ci sono per ogni livello.
- Voci nel tempo: una riga per intervallo (da un secondo fino a un giorno, scelto in modo che
  ci siano al massimo 40 righe), con quante di esse erano avvisi o errori,
  e una barra per vedere i picchi a colpo d'occhio.
- I messaggi che si ripetono di più, contati per il loro *modello*: la riga senza il
  timestamp e con numeri, id esadecimali, UUID e valori tra virgolette mascherati,
  così `user 41 timed out after 3000 ms` e `user 7 timed out after 2500 ms`
  contano come uno. Ognuno è accompagnato dalla riga in cui compare per la prima volta.
- I silenzi più lunghi: gli intervalli maggiori tra una riga con orario e la successiva,
  con i loro numeri di riga.

Il report è un normale file Markdown: puoi vederne l'anteprima, modificarlo o salvarlo per
conservarlo.

![app.log.1 riepilogo.md in modalità Anteprima accanto alla scheda del log: una tabella con 20 righe, 9 voci, il primo e l'ultimo orario e una durata di 1 min 58 s, poi una tabella Livelli che conta le voci FATAL, ERROR, WARN e INFO](/screenshots/docs/log-summary.png "Log: riepiloga su un breve log di applicazione.")

## Unire i log

**Log: unisci log…** (`log.mergeLogs`) apre due o più file di log come uno solo,
in sola lettura, con le voci nell'ordine in cui sono state scritte: il log di un'API
e quello del suo database, o lo stesso servizio su due macchine. Ogni riga ha una
striscia del colore del suo file sul bordo destro e il nome del file accanto.

Editora colloca le voci in base ai loro timestamp (vedi **Orari** più sotto), così uno stack
trace resta con la riga che lo ha registrato. Ogni file mantiene il proprio ordine: una
riga che un thread ha scritto con un po' di ritardo non viene spostata prima delle righe sopra di essa.
Quando due voci hanno lo stesso orario, viene prima il file scelto per primo. Le righe
sopra il primo timestamp di un file non hanno orario e finiscono in cima. Un log
compresso (`.gz`) viene letto decompresso, e di un file grande si usano gli ultimi 16 MB.

La scheda unita filtra, cerca e scorre i problemi come qualsiasi log.

## Filtri dal vivo

Filtra mentre digiti in base a una **soglia di livello**, un pattern di voci da **mostrare** e un
pattern di voci da **nascondere**. Ogni pattern è un'espressione regolare, oppure una
sottostringa letterale quando non è un'espressione valida. Uno stack trace eredita il livello della sua
voce, così un'eccezione resta visibile quando filtri da `WARN` in su.

I pattern ignorano maiuscole e minuscole a meno che **Aa** non sia attivo. Quando un pattern non è un'espressione
regolare valida, il campo ha un bordo ambra e il suo suggerimento dice che viene
confrontato come testo semplice. Per mostrare o nascondere più cose, mettile in un unico pattern
con `|`: `timeout|refused`.

Mentre un filtro mostra le voci in base a un pattern, le sue corrispondenze sono evidenziate nelle
righe visibili, come Trova evidenzia le sue corrispondenze.

Ogni log mantiene la sua soglia di livello e i suoi pattern: quando lo riapri, in questa
sessione o nella successiva, si apre filtrato come lo avevi lasciato. Cancella il
filtro e si riapre per intero.

### Filtrare per voce

Un filtro mantiene o nasconde **voci** intere, non singole righe. Una voce è una riga
con un livello più le righe senza livello che la seguono, come uno stack trace.

- La soglia di livello mantiene una voce quando la sua prima riga è al livello o sopra di esso.
- Un pattern che corrisponde a **una qualsiasi riga** di una voce la mostra tutta. Una corrispondenza all'interno
  di uno stack trace porta con sé la riga che dice cosa è fallito, e una riga ERROR corrispondente
  mantiene il suo stack trace.

Anche il pattern da nascondere lavora sulle voci:

- Quando la **prima riga** di una voce corrisponde, l'intera voce viene nascosta, stack
  trace compreso. `HealthCheck` nasconde le voci dei controlli di stato.
- Qualsiasi **altra riga** che corrisponde viene nascosta da sola. `at org.springframework`
  accorcia uno stack trace e lascia l'errore a cui appartiene.
- Nascondere ha la precedenza: una voce che corrisponde a entrambi i pattern viene nascosta.

Una voce viene giudicata dalla sua prima riga, non da una riga più in basso, così che un
log seguito possa mostrare una nuova voce appena arriva.

### Un pattern che impiega troppo

Alcuni pattern, come `(a+)+$` o `(.*a){20}`, possono richiedere minuti su una riga a cui
corrispondono quasi. Editora smette di confrontare una riga dopo 50 ms e la considera non
corrispondente. Dopo tre righe di questo tipo smette di usare il pattern, e la barra indica
*pattern troppo lento su alcune righe*. Cambia il pattern per filtrare di nuovo.

Le righe filtrate mantengono i loro numeri di riga reali nel margine, e applicare o
cancellare un filtro ti mantiene sulla riga in cui eri. Il filtro funziona insieme
a Segui: le nuove voci vengono filtrate man mano che arrivano.

## Orari

Editora legge l'orario in cui ogni riga è stata scritta dal suo timestamp: date ISO e
Logback (`2026-11-24 10:05:30,123`, `2026-11-24T10:05:30Z`), il formato di Tomcat
`24-Nov-2026 10:05:30.123`, quello di syslog `Nov 24 10:05:30`, quello di klog
`I1124 10:05:30.000000`, quello di un log di accesso `[24/Nov/2026:10:05:30 +0000]`, e
`time`, `timestamp` o `ts` di una riga JSON, come testo o come numero epoch. Una riga
senza timestamp, come un frame di uno stack trace, è stata scritta all'orario della
riga sopra di essa. Un orario senza fuso è nel fuso del tuo computer, e una data syslog
senza anno è nell'anno corrente.

- **Log: vai all’ora…** chiede un orario e porta alla prima riga scritta in quel momento
  o dopo. Digita un'ora del giorno (`10:05`, `10:05:30.250`), che si riferisce alla data della riga
  del cursore, oppure una data e un'ora complete.
- **Log: filtra per ora…** mostra solo le voci scritte tra due orari:
  `10:05 - 10:20`, `2026-11-24 22:00 .. 2026-11-25 02:00`. Lascia vuoto un lato
  per non avere limite (`10:05 ..`). La fine copre tutto ciò che indica, quindi `10:20`
  arriva fino alle 10:20:59. La barra di controllo mostra l'intervallo accanto al conteggio delle righe.
- **Log: mostra dalla riga del cursore** e **Log: mostra fino alla riga del cursore** impostano un estremo
  dell'intervallo all'orario della riga del cursore.
- **Log: rimuovi l’intervallo di tempo** rimuove l'intervallo e mantiene il resto del filtro;
  **Log: cancella filtro** rimuove tutto.

L'intervallo di tempo funziona con la soglia di livello e con i pattern: una voce deve
superarli tutti. Le righe sopra il primo timestamp non hanno orario, quindi un intervallo
le nasconde.

## Comandi

In un log, **Problema successivo** e **Problema precedente** scorrono le righe di
livello avviso o superiore, dato che un log non ha un language server che segnali i problemi.
I tasti sono F8 e Shift+F8, F2 e Shift+F2 nelle mappature IntelliJ, e
`M-g M-n` e `M-g M-p` in Emacs.

| Azione | Comando | Tasto predefinito |
| --- | --- | --- |
| Attiva/disattiva Segui (tail -f) | `log.toggleFollow` | Ctrl+Alt+Shift+L (macOS: ⌥⌘⇧L; Emacs: `C-c C-l t`) |
| Porta il focus sul campo filtro | `log.focusFilter` | Ctrl+Alt+Shift+F (macOS: ⌥⌘⇧F; Emacs: `C-c C-l f`) |
| Filtra per livello | `log.setLevelFilter` | |
| Filtra per pattern | `log.setRegexFilter` | |
| Nascondi le voci che corrispondono a un pattern | `log.setHideFilter` | |
| Cancella il filtro | `log.clearFilter` | |
| Vai alla prima riga a un dato orario | `log.goToTime` | |
| Filtra per intervallo di tempo | `log.setTimeRange` | |
| Mostra a partire da / fino all'orario della riga del cursore | `log.showFromCaret` / `log.showUpToCaret` | |
| Rimuovi l'intervallo di tempo | `log.clearTimeRange` | |
| Apri un log dal vivo da un container, un pod, un'unità, SSH o un comando | `log.openStream` | |
| Riepiloga il log (livelli, andamento nel tempo, messaggi ripetuti, silenzi) | `log.summarize` | |
| Unisci più log in uno, per orario | `log.mergeLogs` | |
| Riga successiva / precedente di livello avviso o superiore (**Log: avviso o errore successivo**, **Log: avviso o errore precedente**) | `log.nextError` / `log.previousError` | Problema successivo / precedente |
| Mostra il file come log, o smetti (interruttore) | `log.viewAsLog` | |
| Attiva/disattiva la funzione | `view.toggleLogViewer` | |
