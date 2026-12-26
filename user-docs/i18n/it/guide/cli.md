---
title: Riga di comando
description: "Opzioni della riga di comando per aprire file, progetti, cartelle di configurazione e le modalità di concentrazione, ed eseguire file .http dalla riga di comando."
source: 073a67f7f622
---

Editora accetta alcuni argomenti della riga di comando. Con gli installatori
nativi li accetta il binario di avvio; dal sorgente, compila il jar e passali a
esso: `java -jar target/Editora-*.jar <flags>`.

## Dov'è il launcher?

Gli esempi di questa pagina scrivono il launcher come `editora`. Che quel comando
esista dipende da come hai installato:

| Pacchetto | Launcher |
| --- | --- |
| **Linux `.deb`** | `editora` nel tuo `PATH` (un link `/usr/bin/editora` a `/opt/editora/bin/editora`) |
| **Linux `.tar.gz`** | `editora` nel tuo `PATH` dopo `./install.sh` (`~/.local/bin/editora`, oppure `/usr/local/bin/editora` con `sudo`); oppure esegui `./Editora/bin/Editora` sul posto |
| **Linux `.rpm`** | `/opt/editora/bin/editora`; non viene aggiunto nessun comando `editora`, quindi aggiungi un tuo link simbolico se ne vuoi uno |
| **Linux `.AppImage`** | Il file `.AppImage` stesso; non viene aggiunto nulla al tuo `PATH` |
| **macOS `.dmg`** | Il launcher dell'applicazione installata; non viene aggiunto nessun comando `editora` al tuo `PATH` |
| **macOS Homebrew cask** | Come il `.dmg`: l'app va in Applicazioni, e non viene aggiunto nessun comando `editora` al tuo `PATH` |
| **Windows `.msi`** | `editora` nel tuo `PATH`: l'installatore vi aggiunge la cartella di Editora (e la rimuove alla disinstallazione). Per ciò che stampa nel terminale, usa `editora-cli` (vedi sotto) |
| **Fat jar** | `java -jar Editora-<version>-<platform>.jar` (richiede il JDK 25) |

Su Linux, `bin/editora` è un piccolo script che avvia l'app (`bin/Editora`) con
`MALLOC_ARENA_MAX=2`, che impedisce alla libreria C di riservare memoria per ogni
thread e riduce l'uso di memoria di Editora; un valore impostato da te viene
mantenuto. Le voci di menu del `.deb` e del tarball, il comando `editora` e
l'AppImage si avviano tutti tramite esso; la voce di menu del `.rpm` avvia
direttamente `bin/Editora`.

Dove non c'è un comando `editora`, sostituisci il launcher negli esempi.

Su Windows, `Editora.exe` è un programma a finestra: apre i file da qualsiasi
terminale, ma tutto ciò che stampa va perso e il terminale non lo aspetta.
Accanto c'è un launcher da console, **`editora-cli.exe`**, per i comandi che
stampano: `editora-cli --version`, `editora-cli --help` e
`editora-cli http api.http` scrivono nel terminale e restituiscono il loro codice
di uscita.

## Opzioni

| Opzione | Effetto |
| --- | --- |
| `--version`, `-V`, `-v` | Stampa la versione ed esce (senza interfaccia grafica) |
| `--help`, `-h` | Stampa l'uso ed esce (senza interfaccia grafica) |
| `--config-dir <path>`, `--config-dir=<path>` | Usa questa cartella di configurazione (oppure imposta `EDITORA_CONFIG_DIR`) |
| `--dev` | Usa una configurazione isolata in `~/.editora-dev/` |
| `--project <dir>`, `--project=<dir>` | Apre questa cartella come progetto (se i progetti sono attivi). Una cartella passata da sola, come in `editora .`, fa lo stesso |
| `--new-file[=name]` | Apre un nuovo buffer senza titolo (con un nome facoltativo) |
| `--zen` | Avvia in modalità Zen (solo per la sessione) |
| `--expert` | Avvia in modalità Expert, una modalità di concentrazione più leggera (solo per la sessione) |
| `--simple` | Avvia in modalità UI semplice (solo per la sessione) |
| `--agent` | Apre l'agente IA nella [disposizione dell'agente](/docs/ai#agent-layout): la chat occupa la finestra, e i file che mostra si aprono accanto. Con una cartella, come in `editora --agent .`, è la finestra di quel progetto |
| `--prompt <text>`, `--prompt=<text>` | Invia `<text>` all'agente IA appena la finestra è aperta, come in `editora --agent . --prompt "Fix the failing tests"` (implica `--agent`) |
| `--resume` | Riapre l'ultima chat dell'agente IA del progetto (implica `--agent`); con `--prompt`, il prompt va a quella chat |
| `--ade` | Apre l'ADE, la finestra delle sessioni degli agenti (alpha), invece dell'IDE; con `--project <dir>`, su quella cartella. I file indicati insieme si aprono comunque nell'IDE. Impostazioni → Area di lavoro → **Avvia con** sceglie la finestra che apre un avvio semplice |
| `--minimized` | Avvia l'ADE dietro la sua [icona nell'area di notifica](/docs/ade#the-tray-icon), o ridotto a icona quando l'icona è disattivata o non ne compare nessuna (implica `--ade`). È ciò che esegue l'[avvio all'accesso](/docs/ade#starting-at-login) |
| `--disable-plugins` | Avvia senza caricare alcun plugin (solo per la sessione) |
| `--single-window[=project]` | Apre una sola finestra, non l'intero insieme salvato (solo per la sessione) |
| `--no-session` | Apre solo i file indicati qui; non ripristina la sessione salvata |
| `--new-instance` | Avvia un processo dell'editor separato invece di passare l'avvio a quello già in esecuzione sulla stessa cartella di configurazione |
| `--diff-ui LEFT RIGHT` | Apre file o cartelle in uno spazio di lavoro di confronto isolato |
| `--wait`, `-w` | Termina solo quando i file indicati sono chiusi (vedi [Editora come editor di Git](#editora-as-gits-editor)) |
| `-` | Legge l'input standard in una nuova scheda (vedi [Inviare l'output di un comando a Editora](#piping-into-editora)) |
| `--report` | Scrive una segnalazione di problema anonimizzata (dettagli del sistema e gli ultimi due log di sessione) nella cartella corrente e apre una issue su GitHub, senza avviare l'editor (vedi [Segnalare un problema](/docs/troubleshooting#reporting-a-problem)) |
| `--` | Ogni argomento dopo di esso è un file (vedi [Aprire file](#opening-files)) |

Un'opzione che Editora non definisce interrompe l'avvio: `editora --config-dri /tmp/x`
stampa `Editora: unknown option: --config-dri` e come ottenere aiuto, ed esce con
codice 2 prima che si apra qualsiasi finestra, invece di partire con le tue
impostazioni reali. Questo vale anche per un'opzione con un solo trattino. Le
opzioni della JVM che un launcher può lasciare tra gli argomenti (`--add-exports`,
`--add-opens`, `-p`) vengono ignorate, insieme ai loro valori.

`--single-window` apre esattamente una finestra invece di ripristinare tutte le
finestre aperte all'ultima chiusura: da sola apre la finestra senza progetto; con
un nome (`--single-window=MyProject`), la finestra di quel progetto (ripiegando
su quella senza progetto se nessun progetto corrisponde). Vale solo per la
sessione, quindi la tua disposizione multi-finestra salvata non viene toccata e il
successivo avvio normale ripristina tutto.

`--no-session` salta del tutto i file della sessione salvata e apre solo ciò che
hai indicato sulla riga di comando. Serve per l'avvio da un file manager o da uno
script, dove ripristinare l'ultima sessione costa solo tempo: ogni file
ripristinato è un buffer da caricare e, una volta mostrato, un file da evidenziare
e un language server da eseguire, per file che non hai chiesto di vedere. Anche
questa vale solo per la sessione, quindi le tue schede salvate restano come erano
e non vengono sostituite dai file che hai aperto.

`--disable-plugins` non carica nessun plugin per la sessione, qualunque cosa
dicano Impostazioni → Plugin, e non salva nulla: è la via d'uscita da un plugin
che si blocca o rompe Editora all'avvio. Impostazioni → Plugin e Doctor dicono
quando è attiva. Spegni lì il plugin o rimuovilo; **Riavvia ora** riavvia Editora
senza l'opzione. Vedi [Plugin](/docs/plugins#if-a-plugin-breaks-startup).

## Editora come editor di Git

Con `--wait` (o `-w`) il comando termina solo quando i file che ha aperto sono chiusi,
che è ciò che Git e altri strumenti si aspettano da un editor:

```bash
git config --global core.editor "editora --wait"
export EDITOR="editora --wait"
```

`git commit` apre allora il messaggio in Editora: scrivilo, salva e chiudi la scheda per
proseguire. I file si aprono dove si aprono quelli di qualsiasi avvio, nell'editor in
esecuzione. Se non ce n'è nessuno, ne viene avviato uno, che poi resta aperto. Con più
file, il comando li aspetta tutti. Anche uscire da Editora mette fine all'attesa.

Con `--diff-ui` aspetta che la finestra del diff venga chiusa, per `git difftool`:

```bash
git config --global diff.tool editora
git config --global difftool.editora.cmd 'editora --wait --diff-ui "$LOCAL" "$REMOTE"'
```

Lo stato di uscita è 0 quando tutto è chiuso, 1 quando l'editor non è riuscito ad avviarsi
o è terminato senza chiudere i file (per un arresto anomalo, ad esempio) e 2 per un errore
d'uso, come `--wait` senza nulla da aspettare. Ctrl+C mette fine all'attesa e lascia aperta
la scheda. `--wait` non si può combinare con `--new-instance` o `--disable-plugins`. Su
Windows, usa `editora-cli` al posto di `editora`.

## Inviare l'output di un comando a Editora

`-` legge l'input standard:

```bash
git diff | editora -
kubectl logs -f deploy/api | editora -
```

- Quando il comando termina entro un secondo, il suo output si apre in una nuova scheda
  chiamata *stdin*, da modificare e salvare come qualsiasi testo non salvato.
- Quando è ancora in esecuzione, o scrive più di 16 MB, la scheda è di sola lettura e lo
  segue come un [log](/docs/log-viewer): i livelli sono colorati, e il filtro e «Segui»
  funzionano. Come per ogni flusso di log, di uno molto lungo resta solo la fine.
  Chiudere la scheda termina il comando.

L'input viene letto come UTF-8. Aggiungi `--wait` perché il comando termini solo quando la
scheda viene chiusa. Un file che si chiama davvero `-` si apre con `editora ./-`.

## Eseguire file .http

`editora http` esegue le richieste di uno o più file `.http` senza aprire una
finestra, per la CI e gli script, alla maniera di `ijhttp` di JetBrains:

```bash
editora http api.http
```

Ogni file viene eseguito come lo esegue **Esegui tutte** nell'editor: le sue
richieste in ordine, un solo cookie jar, le richieste successive che leggono le
risposte precedenti, e i controlli `# @assert` e i gestori JavaScript di ogni
richiesta dopo la sua risposta (vedi il
[client HTTP](/docs/http-client-scripts)). Stampa ogni risposta e ogni risultato
dei test. I file di ambiente vengono trovati come li trova l'editor.

| Opzione | Effetto |
| --- | --- |
| `-e`, `--env <name>` | Usa l'ambiente `<name>` dei file di ambiente |
| `--env-file <file>` | Il file di ambiente pubblico (predefinito: `http-client.env.json`, trovato come lo trova l'editor) |
| `--private-env-file <file>` | Il file di ambiente privato (predefinito: `http-client.private.env.json`) |
| `-V`, `--env-variables <name=value>` | Imposta una variabile sopra i file di ambiente; ripetila per altre |
| `-P`, `--private-env-variables <name=value>` | Lo stesso, con il valore mascherato in ciò che viene stampato |
| `-L`, `--log-level <level>` | `BASIC` (il predefinito), `HEADERS` o `VERBOSE` (anche i corpi) |
| `-r`, `--report[=<dir>]` | Scrive un rapporto JUnit XML in `<dir>/report.xml` (`reports` per impostazione predefinita) |
| `--no-scripts` | Non esegue i gestori JavaScript né gli script pre-richiesta, che richiedono Node.js |
| `--node <path>` | Il Node.js che li esegue (predefinito: `node`) |
| `-h`, `--help` | Stampa le opzioni ed esce |

I segreti (`$processEnv`, `$env`, `$dotenv`) vengono letti e gli script eseguiti
senza chiedere: eseguire il comando è il consenso che l'editor chiederebbe. Il
codice di uscita è 0 quando ogni richiesta ha ricevuto una risposta e ogni test è
passato, 1 quando una richiesta è fallita o non è stata inviata, un test è
fallito o un gestore si è fermato con un errore, e 2 per un errore d'uso, come
un'opzione sconosciuta, un file che non si può leggere o un ambiente che nessun
file di ambiente definisce. Uno stato come 404 da solo non è un fallimento; un
`# @assert` dice cosa ci si aspetta. Su Windows, eseguilo come
`editora-cli http …`.

## Collegare un agente tramite MCP

`editora mcp` serve gli [strumenti MCP](/docs/mcp) di Editora su standard input e
output, per un agente che avvia i suoi server MCP come programmi. Trova da solo
l'editor in esecuzione, quindi si configura una volta sola:

```bash
claude mcp add --scope user editora -- editora mcp
```

**Copia comando di connessione** in Impostazioni → Server MCP copia quella riga
con il launcher della tua installazione al posto di `editora`. Il comando non apre
nessuna finestra; Editora deve essere in esecuzione con il suo server MCP attivo
perché gli strumenti funzionino. Passa `--config-dir <path>` o `--dev` per
raggiungere un Editora avviato con quelle opzioni; senza di esse,
`EDITORA_DEV=1` fa ciò che fa `--dev` e `EDITORA_CONFIG_DIR` indica la cartella
di configurazione, come per Editora. `--root <folder>` (un percorso assoluto) fa
sì che le chiamate agli strumenti che non indicano alcun file, come una ricerca o
lo stato Git, riguardino quella cartella invece di quella della finestra con il
focus; gli agenti di Editora stesso lo passano. Su Windows, usa `editora-cli mcp`.

## Aprire file

Passa una o più destinazioni di file, ciascuna con una riga e una colonna
facoltative:

```
editora path/to/file.txt
editora src/Main.java:42
editora notes.md:10:5
```

Ogni destinazione si apre in una propria scheda con il focus e salta alla
posizione indicata. Destinazioni di file, `--project` e `--new-file` si
combinano, così puoi aprire un progetto e saltare in un file con un solo comando.

Ogni argomento dopo `--` è un file, quindi `editora -- -notes.txt` apre un file
il cui nome inizia con un trattino. Lì anche un `-` da solo è un nome di file.

## Un editor, non due

Se Editora è già in esecuzione sulla stessa cartella di configurazione, un
secondo avvio **passa all'editor in esecuzione ed esce**. Il processo in
esecuzione viene riusato, con i suoi language server e la sua memoria, e non
viene avviato un secondo editor. Cosa fa l'editor in esecuzione dipende da cosa
ha chiesto l'avvio:

| Avvio | Risultato |
| --- | --- |
| File (`editora notes.md`) | I file si aprono in una nuova finestra, o nella finestra di un progetto aperto a cui appartengono |
| `--project <dir>` | Si apre la finestra di quel progetto, o passa in primo piano se è già aperta; i file indicati insieme si aprono come schede in quella finestra |
| `--new-file` | Il nuovo buffer si apre in una nuova finestra |
| `--diff-ui LEFT RIGHT` | Il confronto si apre nella sua finestra |
| `--ade` | La finestra ADE si apre, o viene portata in primo piano se è già aperta (anche da dietro la sua icona nell'area di notifica) |
| `--minimized` | La finestra ADE si apre dietro la sua icona nell'area di notifica; una già aperta resta dov'è |
| Niente da aprire (`editora`, o l'icona dell'applicazione) | La finestra corrente dell'editor viene portata in primo piano |

I file si aprono in una **nuova finestra**, portata in primo piano, con qualsiasi
modalità di concentrazione tu abbia chiesto (`--expert`, per esempio) applicata a
essa, così una voce del desktop come "Editora Expert Mode" apre ancora in modalità
Expert. La finestra in cui stavi lavorando non viene toccata: i file non vi
arrivano come schede, e il suo aspetto non viene cambiato.

L'eccezione è un file **già aperto**. La finestra che lo contiene viene portata
in primo piano invece di aprirlo due volte, perché due buffer indipendenti sullo
stesso file perdono modifiche: salvarne uno lascia l'altro non aggiornato.

I file dentro la cartella di un progetto **aperto in una finestra** vanno in
quella finestra, come fanno con `code FILE` o `idea FILE`: eseguire
`editora src/App.java` da un terminale nel tuo progetto lo apre accanto agli altri
file del progetto, con la sua build, le configurazioni di esecuzione e l'attendibilità,
invece che in una finestra senza progetto.

Queste finestre restano fuori dalla tua disposizione salvata, così un file aperto
dal file manager non ricompare come finestra vuota al prossimo avvio.

Il passaggio esiste perché su Linux e Windows un file manager passa il percorso
come argomento della riga di comando, il che avvia un nuovo processo. Senza il
passaggio, fare clic su un file costerebbe un avvio a freddo completo e
lascerebbe residente un secondo editor. macOS non ha questo problema, perché il
Finder invia un evento all'app in esecuzione, e il passaggio confluisce in quello
stesso percorso del codice.

Due tipi di avvio avviano sempre un proprio processo:

- qualsiasi avvio che passi **`--new-instance`**
- `--disable-plugins`, poiché l'editor in esecuzione ha i suoi plugin caricati

Un'istanza è legata alla sua **cartella di configurazione**. `--dev` e
`--config-dir` non escludono il passaggio; scelgono a quale cartella, e quindi a
quale editor in esecuzione, appartiene un avvio. Un avvio con `--dev` va
all'editor già in esecuzione su `~/.editora-dev/`, mai a quello di tutti i
giorni, e due sessioni con `--config-dir` restano indipendenti. Se il passaggio
fallisce per qualsiasi motivo, l'avvio avvia un proprio editor.

`--new-instance` dà due processi su una sola cartella di configurazione. Nessuno
dei due sovrascrive le impostazioni o i dati dell'altro, ma ciascuno vede le
modifiche dell'altro solo dopo un riavvio; vedi
[Configurazione](/docs/configuration#two-editors-on-one-config-folder).

## Aprire file dal file manager

Editora si registra presso il desktop come editor di testo, così compare dove il
tuo file manager offre una scelta di applicazioni. Cosa può rivendicare
l'installatore cambia da piattaforma a piattaforma:

| Pacchetto | Registrazione |
| --- | --- |
| **Windows `.msi`** | Editora compare in *Apri con* di Esplora risorse per i tipi di testo e di sorgente che modifica |
| **Linux `.deb`** | Una voce *Apri con* e un comando `editora` nel tuo `PATH`; imposta anche *Editora Expert Mode* come editor di testo predefinito del sistema, che la tua scelta personale per utente comunque sostituisce |
| **macOS `.dmg`** | *Apri con* del Finder, tramite i tipi di documento dichiarati nel bundle dell'app |
| **Linux `.rpm`** | Nessuna associazione: esegui `/opt/editora/bin/Editora`, oppure apri i file da dentro Editora |
| **Linux `.tar.gz`** | `install.sh` aggiunge una voce al menu delle applicazioni e il comando `editora` |
| **Linux `.AppImage`** | Non viene registrato nulla: il file si esegue sul posto |

Windows passa a un'applicazione il file scelto in un file manager come argomento
della riga di comando, e nulla associa un'estensione a Editora a meno che
l'installatore non lo dica. L'MSI registra Editora per quei tipi, ed è ciò che
permette a un file manager di passargli un file.

**Non si appropria delle tue impostazioni predefinite esistenti.** Su Windows 8+
la scelta per utente della shell prevale su qualsiasi cosa scriva un installatore,
quindi un tipo che apri già con qualcos'altro continua ad aprirsi con quello ed
Editora viene proposto accanto. Un'estensione che nient'altro rivendica si apre
con Editora, che è il risultato voluto per tipi come `.tfvars`.

L'elenco è ogni estensione che Editora associa a un linguaggio, tranne `.html`,
`.htm`, `.xhtml` e `.svg`, che sono lasciate al browser e al visualizzatore di
immagini. Il pacchetto Linux fa la stessa scelta, così i due installatori
rivendicano gli stessi tipi.

## Esempi

```bash
# A throwaway instance that won't touch your real config
editora --dev

# Open a folder as a project and jump to a line
editora --project ~/code/app src/main/java/App.java:88

# Start a quick scratch buffer in Zen mode
editora --new-file=scratch.md --zen

# Open a file in a second editor rather than the running one
editora --new-instance notes.md

# Bring the running editor to the front
editora

# What a desktop "Open With" entry passes: just these files, no saved session
editora --expert --single-window --no-session README.md
```

`--zen`, `--expert` e `--simple` influiscono solo sulla sessione corrente; non
cambiano le tue preferenze salvate. Le opzioni per la cartella di configurazione
sono documentate in [Configurazione](/docs/configuration).
