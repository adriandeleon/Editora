---
title: Plugin
description: "Installa plugin dal registro, sistema quello che non funziona e scrivi i tuoi per estendere Editora."
source: 0f1f04b1462d
---

Editora si può estendere con i **plugin**, che aggiungono comandi, scorciatoie, finestre
strumenti, voci del menu dell'editor e segmenti della barra di stato. Sfoglia il
[catalogo dei plugin](/plugins) per vedere cosa è disponibile, oppure scrivi il tuo.

> I plugin sono in **Beta**: l'API è abbastanza stabile per costruirci sopra, e un plugin continua a funzionare da una
> versione all'altra, ma aspettati nuovi punti di estensione a ogni versione. I plugin sono **disattivati per
> impostazione predefinita** e vengono eseguiti con pieno accesso (nessuna sandbox). Installa solo plugin di cui ti fidi.

## Installazione

1. Attiva i plugin in **Impostazioni → Plugin** (oppure con **Vista: attiva/disattiva plugin**,
   `view.togglePlugins`). I plugin sono disattivati nella modalità UI semplice.
2. **Sfoglia plugin…** (o il comando `plugins.browse`) installa dal
   registro ufficiale; **Installa da file…** (`plugins.installFromDisk`)
   installa un `.zip` locale. Entrambi i pulsanti sono in grigio finché i plugin sono disattivati.
   L'elenco dei plugin si apre nella finestra principale: la finestra delle Impostazioni si sposta da parte
   quando compare e torna sulla pagina Plugin quando si chiude.
3. Leggi la finestra **Attivare** *plugin versione*?, che elenca cosa farà il plugin
   (vedi [Cosa mostra la finestra di consenso](#what-the-consent-dialog-shows)), e
   scegli **Attiva**. Nella tua cartella dei plugin non cambia nulla prima di allora: se
   annulli, non viene installato nulla.
4. Riavvia Editora per caricarlo.

Puoi anche copiare tu stesso la cartella di un plugin in `plugins/<id>/` nella tua cartella di
configurazione, fare clic su **Ricarica plugin** e selezionarlo (dietro la stessa finestra).

![Le Impostazioni sulla pagina Plugin: Abilita plugin attivo, la sezione Plugin installati con Ricarica plugin e la cartella dei plugin, i pulsanti Sfoglia plugin e Installa da file, e l'URL del registro](/screenshots/docs/settings-plugins.png "Impostazioni → Plugin con i plugin attivati e nessuno ancora installato.")

Sfoglia contrassegna ogni voce del registro: **Installa**, **Installato**, **Aggiornamento
disponibile** (con la versione che hai), **Installata una versione più recente**,
**Richiede la API dei plugin** *N* (in grigio, non installabile finché Editora non viene aggiornato) oppure **Deprecato**
con il motivo indicato dal registro. Prima di scaricare, Editora chiede se
**Installare**, **Aggiornare** (vecchia → nuova versione), **Reinstallare** o **Riportare** a una versione precedente,
confrontando le versioni secondo semver: `1.10` è più recente di `1.9`, `rc10` più recente di
`rc2`, una pre-release più vecchia della sua versione finale, e una `v` iniziale e i metadati `+build`
vengono ignorati. Una voce di un registro diverso da quello integrato nomina quel
registro nella domanda e, con **Richiedi un registro firmato** disattivato, la
domanda dice quando il registro non è firmato con la chiave attendibile.

I plugin installati si trovano nella tua cartella di configurazione sotto `plugins/<id>/`, dove il
nome della cartella è l'id del plugin, e l'insieme dei plugin attivi è registrato in
`plugins.json`.

![L'elenco Sfoglia plugin sopra l'editor: un campo di filtro e i plugin del registro, ognuno con la sua versione, Installa, l'editore e la descrizione, come Example Plugin, Lorem Ipsum, Text Tools, Insert Tools, Scratchpad e Format Runner](/screenshots/docs/plugin-browse.png "Sfoglia plugin: i plugin del registro ufficiale.")

### Aggiornare e rimuovere

Un aggiornamento sostituisce la cartella del plugin ma conserva `plugins/<id>/data/`, dove un
plugin salva i propri file. Se rifiuti un aggiornamento, la versione che avevi
resta installata, e attiva se lo era.

Se un plugin diverso dichiara l'id di uno che hai installato, Editora prima chiede
**Sostituire** *A* **con** *B*?: prenderebbe il posto di quel plugin e dei dati
che aveva salvato.

**Rimuovi** su una riga elimina il plugin di quella riga, dopo averlo chiesto con il nome del
plugin e, quando ha dati salvati, avvisando che vengono eliminati anche quelli. Il suo `plugin.json` viene eliminato
per ultimo, quindi una cartella che non si riesce a eliminare del tutto resta in elenco e si può
rimuovere di nuovo.

Da tastiera, **Plugin: attiva plugin…**, **Plugin: disattiva plugin…**
e **Plugin: rimuovi plugin…** nella palette dei comandi scelgono un plugin e fanno
ciò che fanno la casella di controllo e **Rimuovi** della sua riga.

Esporta configurazione esclude i dati salvati dai plugin, a meno che tu non selezioni
**Includi i dati salvati dai plugin** (la domanda compare solo quando un plugin ha dati
salvati). La cartella dei dati di un plugin può contenere token, chiavi o note, quindi lascia l'opzione disattivata
per un'esportazione che condividerai. Le cartelle di preparazione dell'installatore non vengono mai
esportate.

### Dopo un aggiornamento di Editora

I plugin installati continuano a funzionare quando Editora si aggiorna: le loro cartelle, le impostazioni e il tuo consenso restano
come erano. Un plugin smette di caricarsi solo se richiede un'API dei plugin più recente di quella del tuo Editora; la sua riga allora
dice "richiede la API dei plugin N", e aggiornare Editora lo fa tornare.

### Quando le modifiche hanno effetto

I plugin vengono caricati una volta sola, all'avvio, e ogni finestra di una sessione esegue i
plugin caricati all'avvio, comprese le finestre che apri dopo. Installare,
aggiornare, attivare, disattivare o rimuovere un plugin ha effetto all'avvio
successivo. Il jar di un plugin in esecuzione resta aperto, quindi il suo aggiornamento o la sua rimozione vengono applicati
all'avvio successivo, prima che venga caricato qualsiasi cosa.

I [linguaggi e i language server](#languages-and-language-servers) di un plugin
sono l'eccezione: si applicano subito, in ogni finestra. Attivarlo o installarlo
dà ai file aperti con le sue estensioni il suo linguaggio e avvia il suo server quando
ne serve uno; disattivarlo o rimuoverlo li riporta a testo semplice (o al linguaggio
di Editora) e ferma il suo server. Un aggiornamento che attende un riavvio mantiene
fino ad allora i linguaggi della versione in esecuzione.

Ogni riga in **Plugin installati** dice cosa cambierà un riavvio, con un
pulsante **Riavvia ora** accanto:

- **Riavvia per applicare**: un plugin che hai attivato o disattivato.
- **La versione** *N* **è attiva dopo un riavvio**: un aggiornamento in attesa di sostituire la
  versione in esecuzione.
- **Rimosso al riavvio di Editora**: un plugin in esecuzione che hai rimosso.
- **È cambiato da quando l’hai attivato: selezionalo per vedere cosa fa ora**: vedi
  [Sicurezza](#security). Questa riga non ha Riavvia ora; selezionalo per dare di nuovo il consenso.

### La pagina delle Impostazioni

**Impostazioni → Plugin** ha tre parti:

- L'avviso che i plugin vengono eseguiti con pieno accesso, **Abilita plugin** e una nota
  che le modifiche si applicano dopo un riavvio.
- **Plugin installati**: **Ricarica plugin**, la cartella dei plugin e una riga per
  plugin con la sua casella di controllo, la versione, l'id, **Rimuovi**, l'eventuale riavvio in sospeso ed
  eventuali problemi. Un plugin il cui `plugin.json` non si riesce a leggere è elencato con il
  motivo (e la riga e la colonna in cui la lettura si è fermata, quando sono note) e non si può
  selezionare; il testo del parser è mostrato sotto. Un linguaggio o un language
  server del plugin che non si è potuto usare (una grammatica illeggibile, un percorso
  fuori dalla sua cartella, un linguaggio che un altro plugin porta per primo) è nominato anch'esso sotto la sua
  riga, e nel Registro messaggi; gli altri suoi linguaggi e contributi vengono comunque
  caricati. Sotto un plugin che decora i file, **Mostra le decorazioni** spegne i suoi
  colori, segni e problemi (e li riaccende) senza disattivare il
  plugin. Le righe sono in grigio finché **Abilita plugin** è disattivato.
- **Sfoglia e installa**: **Sfoglia plugin…**, **Installa da file…**, l'**URL del registro**
  e **Richiedi un registro firmato**.

Il risultato di una ricerca in Sfoglia o di un'installazione avviata qui è mostrato sotto i suoi pulsanti, oltre che
nella barra di stato. Gli errori di installazione e del registro sono frasi nella tua
lingua, in una finestra intitolata **Plugin**; un plugin che non riesce ad avviarsi, o
la cui classe principale manca, è segnalato nel Registro messaggi e sulla sua riga.

## Sicurezza

I plugin non sono in una sandbox: un plugin attivo viene eseguito con lo stesso accesso ai tuoi
file e al sistema di Editora stesso. Ciò che Editora controlla è da dove viene un plugin
e che tu abbia dato il consenso.

- **Registro firmato.** L'`index.json` del registro viene verificato con una
  chiave pubblica Ed25519 inclusa in Editora. **Richiedi un registro firmato**
  (Impostazioni → Plugin, attivo per impostazione predefinita; **Plugin: attiva/disattiva richiesta di firma**,
  `plugins.toggleRequireSignature`) blocca la consultazione e l'installazione da un
  registro la cui firma manca o non è valida. Un `.zip` che installi
  da file non viene controllato. Un registro tuo
  (`plugins.setRegistryUrl`) non può essere firmato con quella chiave, quindi usarne uno
  significa disattivare il requisito.
- **Checksum.** Un plugin scaricato dal registro deve corrispondere allo SHA-256
  indicato nell'indice, e deve essere il plugin e la versione che la sua voce nomina. Il
  registro e i suoi download sono solo HTTPS. Il campo **URL del registro** e
  **Plugin: imposta URL del registro…** accettano solo un indirizzo `https://`: qualsiasi altro
  viene rifiutato (il campo diventa rosso) e il registro in uso resta. Un `.zip`
  installato da file non ha un checksum da confrontare. La lettura dell'indice di un registro si ferma
  dopo un minuto e la lettura di un download dopo cinque minuti, quindi un server che
  si blocca non può bloccare l'installazione; un archivio oltre 128 MB viene rifiutato, e un
  file scelto così grande viene rifiutato prima di essere letto.
- **Installazioni preparate.** Un archivio viene estratto in una cartella di preparazione accanto ai
  plugin, e in `plugins/` non cambia nulla finché non hai visto cosa fa
  e scelto **Attiva**. Le cartelle di preparazione lasciate da un crash vengono rimosse
  all'avvio. Un'installazione sopra una cartella di plugin che è un collegamento a una cartella altrove
  (un plugin che stai sviluppando) viene rifiutata.
- **Consenso.** Prima che un plugin venga attivato, una finestra elenca cosa può fare. Ogni
  plugin ha il proprio interruttore di attivazione, e un plugin le cui capacità non si possono
  mostrare resta disattivato.
- **Il consenso appartiene alla cartella.** L'id di un plugin è il nome della sua cartella. Una
  cartella il cui `plugin.json` dichiara un altro id è elencata con un errore ("rinomina
  la cartella in …") e non viene mai caricata, quindi una seconda cartella non può essere eseguita con il
  consenso dato al plugin di cui ha copiato l'id.
- **Il consenso appartiene a ciò che ti è stato mostrato.** `plugins.json` conserva
  un'impronta di ciò che è stato dichiarato insieme a ogni consenso: la classe principale, i nomi
  dei jar, ogni comando, ogni combinazione di tasti e ogni linguaggio e language server (il suo
  comando e i suoi linguaggi), ma non il nome né la versione. Un plugin
  le cui dichiarazioni differiscono da quelle che hai approvato (un aggiornamento che aggiunge codice, un
  comando, una combinazione, un linguaggio o un server) non viene caricato; la sua riga dice **È cambiato da quando
  l’hai attivato**, e selezionarlo mostra le nuove dichiarazioni. Una versione che cambia solo il
  numero di versione mantiene il tuo consenso. Le voci dei plugin la cui cartella non esiste più vengono
  eliminate all'avvio, così un consenso rimasto non può abilitare qualsiasi cosa compaia con quel
  nome in seguito.
- **Agenti.** I client MCP non possono attivare i plugin, cambiare il requisito del registro
  firmato, impostare il registro, né installare o rimuovere plugin; vedi
  [Server MCP](/docs/mcp#security).

Una firma valida ti dice chi ha pubblicato il registro. Non rende sicuro un
plugin.

### Cosa mostra la finestra di consenso

La finestra elenca:

- se il plugin esegue codice: la sua **classe principale** e **ogni jar**
  che carica;
- ogni **comando esterno**, con il suo titolo, i suoi argomenti esatti (mai
  abbreviati) e la cartella in cui viene eseguito;
- ogni **combinazione di tasti** che assegna, nella notazione della tua mappatura, con il comando che
  sostituisce o la scorciatoia che rimuove, comprese le combinazioni per altre mappature e
  quelle che valgono per ogni mappatura senza combinazioni proprie. Una combinazione che
  nasconde un gruppo di scorciatoie a più tasti (come `C-c C-h` che nasconde `C-c C-h p`)
  o che non può mai attivarsi perché una combinazione più corta viene eseguita prima (come
  `C-c C-e` quando `C-c` è Copia) lo dice;
- ogni **language server**, con la sua riga di comando esatta e i linguaggi che
  serve: un server è un programma, avviato quando apri un file dei suoi linguaggi;
- ogni **linguaggio**, con le sue estensioni, i nomi di file e il file della grammatica. Una grammatica
  è un dato, non codice;
- se aggiunge snippet o modelli di file.

Il testo del manifesto viene reso innocuo (interruzioni di riga, tabulazioni, caratteri di controllo e
bidirezionali vengono mostrati, non eseguiti), nomi e titoli vengono
abbreviati quando sono lunghi, l'elenco
scorre dentro un riquadro ad altezza fissa, e **Annulla** è il pulsante predefinito.

![La finestra Attivare Word Count 1.2.0?: Questo plugin potrà eseguire comandi esterni, con il titolo del comando e gli argomenti esatti, rimappare scorciatoie da tastiera, C-c w sul comando del plugin al posto di View: Toggle Hidden Characters, e aggiungere snippet; una nota che i plugin hanno pieno accesso, e Annulla, quello predefinito, e Attiva](/screenshots/docs/plugin-consent.png "La finestra di consenso di un plugin con un comando, una combinazione e degli snippet.")

## Cosa può fare un plugin

Un plugin può:

- **Registrare comandi** (compaiono nella palette, con le combinazioni assegnate
  a loro) e **assegnare tasti** a questi comandi.
- **Aggiungere una finestra strumenti** (sinistra / destra / in basso) con un'interfaccia propria. Il suo comando per mostrarla
  si chiama **Finestra strumenti:** seguito dal titolo della finestra.
- **Aggiungere voci al menu contestuale dell'editor**, in un gruppo proprio del menu, e
  **segmenti della barra di stato**, raggiungibili da tastiera e che nominano il loro
  plugin nel tooltip.
- **Fornire snippet e modelli di file** che si uniscono agli insiemi integrati. La voce di un
  plugin sostituisce una inclusa con lo stesso nome o id, e la tua
  sostituisce entrambe.
- **Eseguire strumenti esterni** (formattatori, esecutori di task) tramite un sottoprocesso. Ciò che un
  comando dichiarato stampa compare nella barra di stato e nel Registro messaggi.
- **Portare un linguaggio**: una grammatica TextMate con le sue estensioni, i token dei commenti
  e l'indentazione, e un language server per esso, come puoi fare con
  [i tuoi linguaggi](/docs/languages#languages-of-your-own) e
  [i tuoi server](/docs/lsp#language-servers-of-your-own). Vedi
  [Linguaggi e language server](#languages-and-language-servers).
- **Decorare i file** mentre scrivi: colorare parole come parole chiave, tipi o stringhe,
  dare a un intervallo uno sfondo di un colore del tema, segnalare problemi (sottolineati, sulla
  barra di scorrimento e in **Problemi**, con il nome del plugin come fonte), aggiungere
  note in linea e mettere nel margine segni cliccabili. Seguono
  il testo mentre modifichi e vengono calcolati lontano dalla tua digitazione. I colori di un language
  server hanno la precedenza su quelli di un plugin dove entrambi colorano la stessa parola. Un
  plugin le cui decorazioni richiedono più di dieci secondi viene nominato nella barra di stato,
  e non viene interrogato di nuovo finché non finisce.

I comandi e le finestre strumenti di un plugin stanno sempre nel suo spazio dei nomi: i loro id
sono `plugin.<id>.<name>`, quindi un plugin non può sostituire un comando integrato né
quello di un altro plugin. Un comando registrato senza titolo mostra il nome del plugin.
Un comando, una voce di menu o un segmento di stato che fallisce viene segnalato con il nome
del plugin.

Le tue scorciatoie hanno sempre la precedenza su quelle di un plugin. Una combinazione che un plugin toglie a
un altro comando viene nominata nella barra di stato quando il plugin si carica.

## Scrivere un plugin

Un plugin è una cartella con un manifesto `plugin.json` più, facoltativamente, un jar Java
e le cartelle `snippets/` / `templates/`. I plugin più semplici sono puramente
**dichiarativi** (comandi che eseguono un comando di shell, scorciatoie, cartelle di risorse);
quelli più ricchi implementano l'interfaccia `Plugin` sull'API esportata
`com.editora.plugin`.

L'`id` del manifesto, se indicato, deve essere il nome della cartella: lettere ASCII,
cifre, `-`, `_` e `.`, che inizi con una lettera o una cifra, non finisca con un punto
e non sia un nome di dispositivo Windows come `con` o `com1`. Il suo `keymap` assegna
combinazioni in ogni mappatura; `keymaps` dà le combinazioni per una sola mappatura
(`emacs`, `cua`, `vscode`, `intellij` o `sublime`), usate **al posto di**
`keymap` finché quella mappatura è attiva:

```json
{
  "keymap": { "C-M-S-e": "insertStamp" },
  "keymaps": { "emacs": { "C-c C-x s": "insertStamp" } }
}
```

Un nome di comando semplice (`insertStamp`) è un comando del plugin stesso; un id con punti è
un comando integrato. Le combinazioni significano cose diverse in ogni mappatura (`C-c` copia in CUA ma
avvia un prefisso in Emacs), quindi una sola mappa piatta raramente va bene per tutte.

### Linguaggi e language server

Un plugin porta linguaggi con `"languages"` e language server con
`"languageServers"` nel suo `plugin.json`, ogni voce scritta come in
[`languages.json`](/docs/languages#languages-of-your-own) e
[`language-servers.json`](/docs/lsp#language-servers-of-your-own). Non serve
codice:

```json
{
  "id": "gemtext",
  "name": "Gemtext",
  "version": "1.0.0",
  "languages": [
    {
      "id": "gemtext",
      "name": "Gemtext",
      "grammar": "grammars/gemtext.tmLanguage.json",
      "extensions": ["gmi", "gemini"],
      "indentation": "none"
    }
  ],
  "languageServers": [
    { "id": "gemini-ls", "command": ["bin/gemini-ls", "--stdio"], "languages": ["gemtext"] }
  ]
}
```

- Una `grammar` è un percorso dentro la cartella del plugin. Un percorso assoluto, un `..`
  e un collegamento che porta fuori dalla cartella vengono rifiutati.
- Il `command` di un server è un programma nel tuo `PATH` (`"zls"`), un percorso a un programma
  (`"/usr/bin/zls"`), oppure uno fornito dal plugin, come percorso relativo alla sua cartella
  (`"bin/gemini-ls"`), che deve restare al suo interno.
- Un plugin aggiunge linguaggi; non può sostituire quelli di Editora. Il suo linguaggio non può prendere
  l'id o lo scope della grammatica di uno di quelli di Editora, né un'estensione o un nome di file che
  Editora assegna a un altro linguaggio, e il suo server non può prendere un linguaggio servito da uno dei
  server di Editora.
- Le tue voci hanno la precedenza: un tuo linguaggio, estensione, nome di file o id di server
  sostituisce quello del plugin. Tra due plugin che portano lo stesso id di linguaggio,
  estensione, nome di file o server, lo ottiene il primo per id del plugin, e la riga dell'altro
  lo dice.
- Lo scope di una grammatica appartiene a un solo linguaggio: un linguaggio di un plugin la cui grammatica ha lo
  scope di uno dei tuoi linguaggi, o di quello di un plugin precedente, viene escluso, e
  la sua riga lo dice.
- Le versioni più vecchie di Editora ignorano questi campi: un plugin del genere vi si carica senza i suoi
  linguaggi. Non serve un `apiVersion` più recente.

Il [`examples/gemtext-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/gemtext-plugin) del repository
è un plugin con una grammatica e nient'altro.

Lo `start` di un plugin Java viene eseguito sul thread JavaFX all'apertura di ogni finestra, quindi
deve tornare in fretta. Editora lo cronometra: uno che impiega 250 ms o più viene nominato nel
Registro messaggi, sulla sua riga delle Impostazioni e in Doctor. Se `start` lancia un'eccezione, ciò che
aveva aggiunto (comandi, combinazioni, finestre strumenti, voci di menu, segmenti di stato) viene
ritirato e viene chiamato il suo `stop`. Le chiamate all'API dei plugin vanno fatte sul thread
JavaFX: da un altro thread, una scrittura gli viene passata e una lettura lancia un'eccezione.

`activeEditor()` restituisce il buffer attivo nel momento in cui viene chiamato, e resta
su quello: un formattatore che finisce su un thread di lavoro scrive nel file da cui
è partito, mai nella scheda che nel frattempo è in primo piano. Una volta chiusa quella scheda,
si legge come vuota e ignora le scritture; chiedi di nuovo la scheda corrente.
`caretLine()` conta dall'inizio del file anche in un buffer ristretto.

Parti dall'**[Example Plugin](https://github.com/adriandeleon/editora-plugins/tree/main/plugins/example)**,
che usa ogni punto di estensione. La copia nel repository di Editora
([`examples/example-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/example-plugin))
assegna Ctrl+Alt+Shift+E e Ctrl+Alt+Shift+Y, combinazioni libere in ogni
mappatura. Leggi la guida completa per gli autori in
[`docs/plugins.md`](https://github.com/adriandeleon/Editora/blob/master/docs/plugins.md).

## Pubblicazione

Il registro ufficiale è
[adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins),
un `index.json` curato più il sorgente di ogni plugin e uno `.zip` scaricabile
(verificato con sha-256 all'installazione). Apri lì una pull request per aggiungere il tuo. L'`id`
e la `version` di ogni voce devono corrispondere al `plugin.json` dentro il suo archivio.

Un plugin del registro la cui funzione è passata dentro Editora viene ritirato: una copia installata
viene rimossa all'avvio e il suo id non viene mai più elencato, installato o caricato.
Ritirati finora:

- il plugin GnuPG (`gpg-tools`), da quando
  i [file cifrati](/docs/encrypted-files) sono integrati; il percorso di gpg e l'ultimo
  destinatario vengono conservati;
- il plugin Markdown TOC (`markdown-toc`), da quando **Markdown: Inserisci/aggiorna
  sommario** (`markdown.toc`) è integrato; non aveva nulla da conservare.

## Risoluzione dei problemi

### Un plugin non fa nulla

Guarda prima la sua riga in **Impostazioni → Plugin**. Un plugin che non si è caricato
lì dice perché: il suo `plugin.json` non si è potuto leggere, la sua classe principale non è stata
trovata, non è riuscito ad avviarsi, oppure è cambiato da quando l'hai attivato. Una riga che dice
che un riavvio cambierà qualcosa significa che il plugin che vedi non è ancora quello
in esecuzione. La sezione **Plugin** di Doctor (**Vista: Doctor**) elenca i
plugin che non si sono caricati o avviati, e un plugin che non riesce ad avviarsi viene anche
nominato nel Registro messaggi.

### La combinazione di un plugin non fa nulla

Le tue scorciatoie hanno la precedenza su quelle di un plugin, quindi una tua scorciatoia sulla stessa
combinazione la nasconde. Un plugin può anche dare combinazioni per una sola mappatura (vedi
[Scrivere un plugin](#writing-a-plugin)), che non fanno nulla in un'altra mappatura.
Una combinazione a più tasti il cui primo tasto esegue un comando nella tua mappatura non si attiva mai:
`C-c C-e` non fa nulla in una mappatura in cui `C-c` è Copia. La finestra di consenso
e la barra di stato lo dicono quando il plugin la assegna. Il comando resta comunque nella
palette.

### Se un plugin blocca l'avvio

Avvia Editora con [`--disable-plugins`](/docs/cli#flags) per non caricare alcun plugin in
quella sessione; non viene salvato nulla, e Impostazioni → Plugin e Doctor dicono che è
attivo. Poi disattiva o rimuovi il plugin e riavvia. **Riavvia ora** da
quella sessione avvia Editora senza il flag.

La sezione **Plugin** di Doctor mostra quanti plugin sono in esecuzione e quanti sono
installati, e ha una riga per ogni plugin che non si è caricato, non si è avviato
o si è avviato lentamente, con un link a Impostazioni → Plugin.
