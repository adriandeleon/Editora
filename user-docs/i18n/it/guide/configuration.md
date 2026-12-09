---
title: Configurazione
description: "La cartella di configurazione, settings.json, lo stato della sessione e come esportarli o ripristinarli."
source: 865b15f87257
---

Editora conserva le preferenze e lo stato della sessione in una cartella di configurazione. La maggior parte delle
impostazioni ha un'interfaccia nella finestra Impostazioni; tutto ciò che sta sotto è testo semplice che puoi
modificare a mano.

## La finestra Impostazioni

Aprila con **Vista: Impostazioni** (`view.settings`: `Ctrl+,` nelle mappature CUA, Sublime
e VS Code, `Ctrl+Alt+S` in IntelliJ, `⌘,` in tutte e quattro su macOS). La
barra laterale raggruppa le pagine, ciascuna con un'icona prima del nome (le pagine che hanno un'icona altrove in Editora, come Git o Terminale,
usano la stessa); una pagina la cui funzione è ancora in beta (IA, Agente IA, Azioni IA, Remoto, Sincronizzazione, Server
MCP, Plugin) porta un'etichetta **Beta** nella barra laterale e accanto al titolo, e GitLab, che è ancora più
acerbo, un'etichetta **Alfa**. Ogni
titolo di pagina ha un link **?** che apre la documentazione di quella pagina per la
versione di Editora che stai usando. La finestra rientra nella sua larghezza minima di 900 px in
ogni lingua.

![La finestra Impostazioni sulla pagina Aspetto: i pulsanti di ambito Utente e Progetto, un campo di ricerca, una barra laterale di pagine con icone e le impostazioni di lingua, carattere, tema e tema dell'editor della pagina sopra un'anteprima dal vivo](/screenshots/docs/settings.png "La finestra Impostazioni: le pagine nella barra laterale, ciascuna con la sua icona.")

- Le modifiche si applicano mentre le fai. Non c'è un pulsante OK o Salva, e il piè di pagina
  lo dice. Ogni impostazione è anche un comando della palette; vedi
  [Impostazioni dalla palette](#settings-from-the-palette).
- La prima volta la finestra si apre centrata sulla finestra dell'editor. Dopo
  resta dove l'hai messa per il resto della sessione.
- Un campo di testo si applica quando premi Enter, quando lo lasci e quando
  chiudi la finestra.
- Un campo numerico accetta un numero intero nel suo intervallo. Un numero fuori intervallo, o
  qualsiasi altro testo, resta nel campo, segnato in rosso, con un suggerimento che indica
  l'intervallo; l'impostazione mantiene il suo valore finché non correggi il testo o usi le frecce.
- Anche altri input che non possono essere usati, come un elenco di righelli, un modello TODO, un
  host o una porta di Remoto, un URL del registro dei plugin o un branch di sincronizzazione, fanno diventare
  rosso il campo con il motivo e conservano ciò che hai scritto.
- Le righe che contano solo mentre un interruttore è attivo sono in grigio mentre è disattivato,
  con una nota (Attiva «…» per modificare queste impostazioni.). Questo vale in ogni
  pagina. Un interruttore disattivato è disegnato in modo da vedersi in ogni tema, e uno
  disabilitato è grigio.
- Anche gli editor di elenchi (Snippet, Modelli, Abbreviazioni, Strumenti esterni e
  siti di Remoto) salvano ogni modifica mentre la fai; solo Macro mantiene Salva
  e Ripristina. Eliminare una voce da un elenco chiede prima conferma (Eliminare «…»?), con
  Annulla come pulsante predefinito.
- Ogni elenco in una pagina (Abbreviazioni, Strumenti esterni, Macro e i loro passi,
  Modelli, Snippet, il dizionario personale, Cartelle attendibili, gli elenchi della barra
  degli strumenti, i siti di Remoto, i renderer di tipo e gli altri) ha un menu contestuale con
  ciò che i suoi pulsanti fanno a una riga: Modifica…, Rinomina…, Sposta su e giù, Rimuovi,
  Disattiva o Attiva, e Copia dove la riga ha del testo. Il tasto Menu o Shift+F10
  lo apre sulla riga selezionata. I comandi **Elenco** (*Elenco: Apri*,
  *Elenco: Copia*, *Elenco: Rinomina…*, *Elenco: Attiva o disattiva*, *Elenco: Rimuovi*,
  *Elenco: Sposta su*, *Elenco: Sposta giù*) fanno lo stesso dalla palette o da un tasto
  tuo, portando prima in primo piano la finestra Impostazioni.
- Anche i pulsanti e i link della finestra che eseguono un'azione sono comandi, come
  **Impostazioni: Ripristina tutto ai valori predefiniti…**, **Impostazioni: Ripristina un backup delle impostazioni…**,
  **Impostazioni: Apri la guida della pagina mostrata** e **Impostazioni: Attiva o disattiva Solo modificate**.
- La pagina Editor è raggruppata in Visualizzazione, Modifica, Appunti, Indentazione e
  Salvataggio, seguiti da Prestazioni, Log, CSV, Anteprime dei file ed Esportazione e stampa.
  Aggiornamenti, Cartelle attendibili e
  [Mostra log dell’applicazione…](/docs/troubleshooting#seeing-errors-in-a-packaged-build)
  sono nella pagina Avanzate.
- La **Lingua** nella pagina Aspetto imposta la lingua dell'interfaccia:
  **Automatica (sistema)**, che segue la lingua del sistema e ripiega
  sull'inglese, oppure inglese, spagnolo, francese, tedesco, italiano, portoghese, olandese,
  polacco, russo, cinese semplificato o hindi. Ogni
  menu, finestra di dialogo e messaggio è tradotto in ciascuna di esse. L'hindi usa un carattere
  fornito con Editora; il cinese è disegnato con il carattere cinese del tuo sistema.
- Alcune impostazioni si applicano solo all'avvio di Editora: la **Lingua** nella
  pagina Aspetto, l'unione della barra dei menu con la barra del titolo e l'attivazione
  o disattivazione dei plugin. Quando ne cambi una, la sua riga dice che si applica dopo un riavvio, e
  il piè di pagina dice «Riavvia Editora per applicare N modifiche.» con un pulsante **Riavvia ora**.
  Riavvia ora, o **Applicazione:
  Riavvia** (`app.restart`) nella palette, esce nel modo consueto, chiedendo dei
  file non salvati, e avvia di nuovo Editora; annullare l'uscita annulla il
  riavvio.

### Impostazioni dalla palette

Ogni impostazione si può cambiare senza aprire la finestra. La maggior parte delle pagine ha un
comando che elenca per nome le impostazioni della pagina con i loro valori: scegline una per
invertirla, scegliere tra le sue opzioni o digitarne il valore.

| Comando | Copre |
| --- | --- |
| **Terminale: Cambia un'impostazione…** | La shell, il tema, la dimensione del testo, il cursore, le notifiche desktop e il resto della pagina Terminale |
| **Debug: Cambia un'impostazione…** | La pagina Debug |
| **LSP: Cambia un'impostazione di linguaggio…** | ShellCheck e shfmt, la formattazione XML e HTML, ESLint e i formattatori, le azioni al salvataggio |
| **Build: Cambia un'impostazione…** | Il comando di ogni strumento di build, il JDK predefinito di Maven, Node.js, la build prima dell'esecuzione |
| **Crittografia: Cambia un'impostazione…** | La pagina Crittografia |
| **Sincronizzazione impostazioni: Cambia un'impostazione…** | La pagina Sincronizzazione |
| **Web: Cambia un'impostazione…** | Gli script del client HTTP e il browser che apre |
| **Editor: Cambia un'impostazione PDF…** | L'orientamento, i margini e la dimensione del carattere del codice dei PDF esportati e stampati |

Le impostazioni a sé stanti hanno un comando proprio, tra cui **Visualizza:
Attiva/disattiva un'anteprima di file…**, **Visualizza: Attiva/disattiva a capo automatico nella prosa**, **Visualizza: Attiva/disattiva
la lampadina delle correzioni**, **Visualizza: Attiva/disattiva il contatore dei problemi**, **GitHub: Imposta il
comando gh…**, **Remoto: Imposta il motore dei container…**, **Controllo ortografico: Imposta la lingua
predefinita…**, **IA: Imposta la chiave API…** (digitata in un campo di punti), **Agente IA: Imposta
il comando di un client…** e **Markdown Lint: Imposta la gravità di una regola…**.

Ognuno conserva ciò che conserverebbe la sua riga in Impostazioni, e una finestra Impostazioni aperta
mostra subito la modifica. La domanda prima di incollare più righe in un terminale
non ha un comando: ti protegge, quindi solo la sua riga la disattiva.

### Impostazioni che hai cambiato

Una riga il cui valore è diverso da quello predefinito ha un indicatore sul bordo iniziale,
e un lettore di schermo la legge come «Modificato». La barra laterale mostra accanto a ogni pagina
quante delle sue impostazioni sono diverse da quelle predefinite.

Una riga modificata ha un link **Ripristina il valore predefinito** sotto il testo, e la stessa
voce nel menu contestuale. Riporta le impostazioni di quella riga ai valori
predefiniti e lascia stare tutte le altre righe. Le chiavi API e i limiti della Cronologia
locale non vengono mai segnati né ripristinati riga per riga. Una riga ripristinata per errore torna
con [Modifica: Annulla l'ultima rimozione](/docs/undo-history#undo-last-removal), eseguito dalla
finestra dell'editor.

L'interruttore **Modificate** accanto alla casella di ricerca elenca solo le impostazioni che
differiscono dai valori predefiniti; digitare `@modified` nella ricerca fa lo stesso. Una
riga che riporti al valore predefinito esce dall'elenco.

In una finestra di progetto, l'interruttore **Modifica le impostazioni di Tutti i progetti | Questo progetto: nome**
in cima alla finestra sceglie di chi sono le impostazioni che le pagine modificano; vedi
[Dentro un progetto](#inside-a-project).

![La finestra Impostazioni con Modificate attivo: la pagina Editor mostra solo le sue quattro impostazioni cambiate, Mostra minimappa e Scorrimento fisso disattivati, A capo automatico nel codice attivo e Dimensione tabulazione 2, ciascuna con Ripristina il valore predefinito, e le categorie senza modifiche in grigio nella barra laterale](/screenshots/docs/settings-changed.png "Impostazioni filtrate sui valori che hai cambiato.")

### Ricerca

La casella di ricerca in cima alla barra laterale trova un'impostazione per titolo,
descrizione, nomi della scheda e della pagina, opzioni di un elenco e parole chiave
aggiuntive. Ogni parola che digiti deve comparire, in qualsiasi ordine. Le pagine senza corrispondenze
sono in grigio nella barra laterale, e le righe il cui titolo o la cui descrizione corrisponde sono
evidenziate.

Si apre la pagina con la corrispondenza migliore. Una corrispondenza nel titolo di una riga conta più
di una nella descrizione o nelle parole chiave, e una parola intera più di una parte di parola;
le parole che nominano una pagina (*keymaps*, *build tools*) aprono quella pagina. Alcune impostazioni
si trovano anche con altri nomi: *zoom* trova Dimensione carattere, *line endings* e *crlf*
la riga EditorConfig (fine riga), *encoding* il suo charset, *hotkey* e
*keybinding* le scorciatoie, *colour scheme* i temi, *soft wrap* le righe
dell'a capo automatico e *gutter* i numeri di riga. Il nome di un comando trova la pagina Scorciatoie e
mette le tue parole nel suo filtro delle scorciatoie.

- `Ctrl+F` (`Cmd+F` su macOS) porta alla casella di ricerca da qualsiasi punto della
  finestra. Digitare una lettera o una cifra mentre la barra laterale ha il focus avvia una
  ricerca, e Giù nella casella di ricerca torna alla barra laterale.
- Esc cancella la ricerca; un secondo Esc chiude la finestra.
- `@modified` nella casella di ricerca mostra solo le impostazioni che hai cambiato; vedi
  [Impostazioni che hai cambiato](#settings-you-changed).
- Un comando che apre Impostazioni su una pagina, come **Snippet: Gestisci…** o
  **Sincronizzazione impostazioni: Configura…**, prima cancella la ricerca. Riaprire la finestra
  mantiene l'ultima ricerca, selezionata in modo che digitando la sostituisci.

## Cartella di configurazione

La cartella viene scelta con questa precedenza:

| Origine | Posizione |
| --- | --- |
| `--config-dir <path>` (CLI) | quel percorso |
| opzione `--dev` | `~/.editora-dev/` |
| `EDITORA_CONFIG_DIR` (variabile d'ambiente) | quel percorso |
| predefinita | `~/.editora/` |

`--dev` prevale sulla variabile, quindi un avvio di sviluppo non usa mai la tua cartella
di tutti i giorni; per eseguire un'istanza di sviluppo su un'altra cartella, indicala con
`--config-dir`.

`~` è la tua cartella home; su Windows è `%USERPROFILE%`, quindi la cartella
predefinita è `%USERPROFILE%\.editora`.

Usa `--dev` per eseguire un'istanza di sviluppo che non tocca mai le impostazioni
o la sessione di tutti i giorni. Il percorso in uso è mostrato in **Informazioni su Editora**. Vedi il
[riferimento della riga di comando](/docs/cli) per tutte le opzioni.

### Due editor su una sola cartella di configurazione

Un secondo avvio normalmente va all'editor già in esecuzione sulla stessa
cartella di configurazione, quindi una cartella ha un solo processo. Avviarne un altro con
[`--new-instance`](/docs/cli#one-editor-not-two) dà due processi che condividono
la cartella. È sicuro: ognuno scrive solo ciò che ha cambiato, quindi impostazioni,
sessioni, progetti, note, segnalibri, breakpoint, macro, il dizionario e la
Cronologia locale di entrambi vengono conservati.

Il secondo processo mostra un avviso una tantum nella barra di stato. Una modifica fatta in
un processo compare nell'altro solo dopo che quest'ultimo si riavvia, e quando entrambi
cambiano la stessa impostazione o voce, vince quella salvata per ultima.
La [Sincronizzazione impostazioni](/docs/settings-sync) viene eseguita solo nel primo processo.

## File

| File | Contiene |
| --- | --- |
| `settings.json` | Preferenze: carattere, tema, mappatura dei tasti, dimensione della tabulazione, opzioni di visualizzazione, salvataggio automatico, scorciatoie personalizzate. Mai le chiavi API dell'IA |
| `workspace-state.json` | Sessione della finestra senza progetto: file aperti, piegature, disposizione dei pannelli, geometria della finestra e l'[interprete Python](/docs/python#the-python-interpreter) scelto per i file sciolti |
| `windows/<id>.json` | Sessione di ogni finestra aggiuntiva senza progetto |
| `recent-files.json` | Elenco dei file recenti |
| `search-history.json` | Le tue ricerche recenti in [Trova nei file](/docs/navigation#find-in-files) |
| `agent-sessions.json` | Le tue chat recenti dell'[Agente IA](/docs/ai#ai-agent), per poterle riprendere. Il titolo di ciascuna è preso dal suo primo prompt |
| `projects.json` + `projects/<id>.json` | Indice dei progetti e sessione di ogni progetto, incluso l'[interprete Python](/docs/python#the-python-interpreter) scelto per esso |
| `bookmarks.json` | Segnalibri (per progetto) |
| `notes.json` | Note personali (per progetto) |
| `reviews.json` | Thread di [revisione del codice](/docs/code-review) (per repository) |
| `breakpoints.json` | Breakpoint del debugger (per progetto) |
| `debug-adapters.json` | I tuoi [adattatori di debug](/docs/debugging-adapters#debug-adapters-of-your-own), aperti da **Debug: Modifica gli adattatori di debug** |
| `languages.json`, `grammars/*.json` | I tuoi [linguaggi](/docs/languages#languages-of-your-own) e le loro grammatiche TextMate, aperti da **Linguaggi: Modifica i tuoi linguaggi** |
| `language-servers.json` | I tuoi [language server](/docs/lsp#language-servers-of-your-own), aperti da **LSP: Modifica i server di linguaggio** |
| `connections.json` | Connessioni SFTP salvate (senza segreti), con l'indicazione se ogni host può [eseguire comandi](/docs/remote) e i suoi comandi degli strumenti, e quali container e distribuzioni WSL possono eseguire gli strumenti di un progetto |
| `plugins.json` + `plugins/<id>/` | Plugin attivati e le loro cartelle |
| `dictionary.txt` | Le parole che hai aggiunto al controllo ortografico |
| `macros.json` | Macro da tastiera salvate (versione del formato 2; un file più vecchio viene convertito quando viene letto, e le sue scorciatoie vengono mantenute) |
| `abbreviations.json` | Le tue abbreviazioni |
| `trusted-folders.json` | Le cartelle che hai considerato attendibili: le loro build, le impostazioni di progetto, gli strumenti JavaScript e gli script HTTP possono essere eseguiti, e i language server possono caricarne le build ([cosa consente l'attendibilità](/docs/trusted-folders)) |
| `snippets/<lang>.json`, `templates/*.json` | I tuoi snippet e modelli di file |
| `themes/*.css`, `editor-themes/*.css` | I tuoi [temi](/docs/themes-fonts) |
| `history/` | [Cronologia locale](/docs/local-history) |
| `http-history/` | Le ultime risposte del [client HTTP](/docs/http-client) e l'ambiente scelto per ogni file `.http` |
| `keys/secrets.enc` + `keys/secrets.key` | Le chiavi API dell'IA, cifrate con AES-256-GCM, solo dove nessun portachiavi di sistema risponde (vedi [dove sono conservate le chiavi API](/docs/ai#where-api-keys-are-kept)). L'esportazione delle impostazioni esclude la cartella |
| `cache/` | Dati che Editora scarica o costruisce e può ricostruire: schemi XML, il catalogo degli archetipi Maven, script Kotlin compilati, l'esecutore degli script del client HTTP. L'esportazione delle impostazioni la esclude |

Preferenze, sessioni e file di elenco sono **JSON**. Se `settings.json` manca,
Editora converte automaticamente un `settings.toml` esistente. Una volta scritto in modo sicuro
il sostituto JSON, il vecchio file viene rinominato in
`settings.toml.migrated` e conservato, perché il file JSON non ne riporta i
commenti.

### Copie di sicurezza

Queste cartelle e questi file contengono copie che Editora fa prima di sostituire qualcosa.
Vengono creati solo quando servono.

| Percorso | Contiene |
| --- | --- |
| `recovery/` | Il testo delle schede con modifiche non salvate, per il [ripristino dopo un crash](/docs/undo-history#crash-recovery). Rimosso man mano che salvi o chiudi |
| `save-backups/` | Il contenuto precedente di un file che viene sovrascritto sul posto, finché quel salvataggio non termina. Uno lasciato da un salvataggio interrotto viene proposto all'avvio successivo |
| `line-ending-originals/` | I byte originali degli ultimi 30 file i cui [fine riga misti](/docs/editorconfig#files-with-mixed-line-endings) sono stati riscritti da un salvataggio |
| `sync/` | La copia di lavoro della [Sincronizzazione impostazioni](/docs/settings-sync) (`sync/repo/`) e le copie dei file sostituiti da una sincronizzazione (`sync/backups/`) |
| `settings.json.before-reset-<date>.bak` | Le preferenze com'erano prima di **Ripristina valori predefiniti** o **Ripristina da backup…** |
| `backups/config.before-import-<date>.zip` | L'intera configurazione com'era prima di **Importa configurazione…**, cronologia HTTP inclusa (mai le chiavi API dell'IA), leggibile solo da te |
| `<name>.v<n>.bak` | Un file scritto da un Editora più recente, messo da parte da uno più vecchio (vedi [Versioni dello schema](#schema-versioning)) |
| `<name>.corrupt.bak` | Un file di configurazione che era vuoto, danneggiato o non in UTF-8 valido quando è stato letto |

Un file di configurazione che non si riesce a leggere non viene mai sostituito in silenzio con i valori predefiniti:
l'originale viene copiato in `<name>.corrupt.bak` e il problema viene segnalato nella
barra di stato all'avvio.

### Dentro un progetto

Questi file vivono nel progetto stesso anziché nella tua cartella di configurazione, quindi
possono essere inclusi in un commit e condivisi:

| File | Contiene |
| --- | --- |
| `.editora/settings.json` | I valori propri di questo progetto su come si modificano i suoi file, i suoi comandi di build, i programmi del debugger e i language server (l'elenco segue) |
| `.editora/run-configurations.json` | [Configurazioni di esecuzione](/docs/run-debug) esportate per il team |
| `.editora/debug-adapters.json` | Gli [adattatori di debug](/docs/debugging-adapters#debug-adapters-of-your-own) propri del progetto, usati una volta che la cartella è attendibile |

Il `.editora/settings.json` di un progetto può impostare solo questi:

| Impostazione | Nel file |
| --- | --- |
| Stile di indentazione (rileva, spazi o tabulazioni) e dimensione della tabulazione (da 1 a 16) | `editor` → `indentStyle`, `tabSize` |
| Righelli, e righelli per linguaggio (colonne da 1 a 1000) | `editor` → `rulers`, `languageRulers` |
| A capo delle righe lunghe nel codice, e in Markdown e testo semplice | `editor` → `wordWrap`, `wordWrapProse` |
| Rimuovere gli spazi finali al salvataggio, e terminare i file con un a capo al salvataggio | `editor` → `trimTrailingWhitespace`, `insertFinalNewline` |
| Lingua del controllo ortografico (`en_US`, `en_GB`, `es`, `es_MX` o `fr`) | `editor` → `spellLanguage` |
| Il comando che esegue ogni strumento di build (Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, Clojure, Leiningen, Babashka) | `buildCommands`, per strumento |
| Il programma dei debugger Java, Python, JavaScript, Go, Rust, C#, Ruby e PHP, e GDB | `debugTools`, per debugger |
| Quale language server eseguire per un linguaggio, e se eseguirlo | `lspCommands`, `lspEnabled`, per server |
| Le [opzioni del server Bash](/docs/shell#bash-server-options) | `bashIde` |
| Le [opzioni del server HTML](/docs/html-language-server#settings--lsp--html) (i nomi `html.*` di VS Code) | `html`, o le chiavi puntate `html.…` di VS Code al livello superiore |

```json
{
  "version": 2,
  "editor": { "tabSize": 2, "rulers": [100], "trimTrailingWhitespace": true },
  "buildCommands": { "maven": "./mvnw" },
  "lspEnabled": { "rust": false }
}
```

Aspetto, mappatura dei tasti e caratteri restano personali, perché fare il checkout di un repository
non dovrebbe riorganizzare l'editor di qualcun altro. La rimozione degli spazi finali e
l'a capo finale esistono solo per progetto: per conto tuo sono affidati a
`.editorconfig`. Un valore fuori intervallo viene ignorato anziché adattato.

- **Attendibilità.** I valori del progetto si applicano solo dopo che consideri attendibile la cartella
  (*Progetto: considera attendibili le impostazioni di questo progetto*, `lsp.trustProjectSettings`, o
  **Considera attendibile la cartella…** in Impostazioni). Senza attendibilità, un progetto può comunque disattivare un
  language server, dato che così si esegue solo di meno, impostare le opzioni del server Bash
  diverse dai percorsi dei programmi e dal server explainshell, e impostare le
  opzioni del server HTML, nessuna delle quali esegue un programma.
- **`.editorconfig` prevale** dove dice qualcosa: i valori del progetto prendono
  il posto dei tuoi, e le regole `.editorconfig` di un file vengono comunque prima.
- **In Impostazioni.** In una finestra di progetto, la parte superiore di Impostazioni riporta **Modifica
  le impostazioni di Tutti i progetti | Questo progetto: nome**. *Questo progetto* nomina il
  progetto (il nome mostrato nel titolo della finestra, con la cartella nel suggerimento);
  il suggerimento di *Tutti i progetti* dice che è usato in ogni finestra a meno che un progetto
  non imposti i propri. Mentre è scelto **Questo progetto** la barra è colorata, la finestra
  si intitola *Impostazioni — Progetto: nome*, e la nota sotto la barra nomina il
  progetto e il `.editora/settings.json` in cui vanno le modifiche. In **Tutti i
  progetti**, ogni riga modifica le tue impostazioni, e una riga
  che il progetto imposta dice «Sostituito da questo progetto». In **Questo progetto**, si possono cambiare solo le
  righe elencate sopra; ciascuna mostra il valore del progetto, o il tuo
  come punto di partenza, e una modifica viene scritta nel file del progetto, conservandone
  il resto. Una riga che il progetto imposta dice «Impostato per questo progetto» e ha
  **Usa la mia impostazione**, che rimuove il valore del progetto. Finché la cartella non è
  attendibile, la barra lo dice e ha **Considera attendibile la cartella…**, e le righe dicono che il
  valore non viene applicato finché la cartella non è attendibile.
- Un file scritto da un Editora più recente non viene modificato da Impostazioni; modificalo come
  file. Il file di un progetto remoto non viene letto.

**Progetto: modifica le impostazioni del progetto…** (`project.editSettings`) crea il file
con un esempio. Un file TOML di progetto esistente resta leggibile e viene
convertito quando apri **Modifica le impostazioni del progetto**. Vedi
[progetti](/docs/workspace#settings-a-project-can-commit).

## Preferenze (settings.json)

Modificale nella finestra Impostazioni, o direttamente:

```json
{
  "fontFamily": "JetBrains Mono",
  "fontSize": 14,
  "theme": "Editora Dark",
  "tabSize": 4,
  "autoSave": "afterDelay"
}
```

`autoSave` accetta `off`, `afterDelay` o `onFocusChange`. Lo zoom del testo è memorizzato
a parte come `fontZoom` (regolato con `C-=` / `C--` / `C-0` o Ctrl+rotellina).
Quando non è al 100%, la pagina Aspetto lo dice, con un link
**Ripristina zoom**.

### Modificare settings.json a mano

Il link **Percorso** nella pagina Avanzate apre `settings.json` in una scheda dell'editor.
Salvarlo lì lo applica subito in ogni finestra, finestre Impostazioni comprese,
e la barra di stato dice «Il settings.json salvato è stato applicato.» Un file che non è
JSON valido non applica nulla; correggilo e salva di nuovo. Le modifiche fatte con un altro
programma si applicano al successivo avvio di Editora.

Sotto il percorso, la pagina Avanzate elenca i valori che non sono usati come
scritti:

- una chiave che non è un'impostazione: viene ignorata e rimossa al salvataggio successivo;
- un valore del tipo sbagliato: viene usato il valore predefinito;
- un valore che è stato adattato, come una dimensione del carattere di -5, usata come 6.

### Container

`containerEngine` è il comando che Editora esegue per un progetto i cui
[strumenti vengono eseguiti in un container](/docs/remote#tools-in-a-container): vuoto (il
predefinito) significa `docker`; funziona anche `podman`, e così una riga di comando come
`flatpak-spawn --host docker`. È il campo **Motore dei container**
in Impostazioni → Remoto. `containerBindings` ricorda il container che hai
scelto per ogni cartella di progetto con *Container: Esegui gli strumenti di questo progetto in un
container…*, dal percorso della cartella al nome del container; *Container: Esegui gli strumenti
di questo progetto qui* rimuove la voce della cartella. Se un container o una distribuzione WSL
possono eseguire gli strumenti di un progetto è conservato in `connections.json`, con le
risposte degli host.

### Strumenti JavaScript e TypeScript

`nodePath` è il Node.js che usano Esegui, le configurazioni di esecuzione, Debug, Script del pacchetto,
i language server e gli script HTTP. È il campo **Node.js** nella sua
scheda sotto **Impostazioni → Strumenti di build**, accanto a npm. Vuoto (il predefinito) significa
automatico: la versione `.nvmrc` o `.node-version` di un progetto quando nvm ce l'ha,
altrimenti `node` nel PATH.

ESLint e la formattazione sono le righe **ESLint e formattazione** della scheda TypeScript
sotto **Impostazioni → LSP**. ESLint, Prettier e Biome vengono eseguiti solo in una cartella
attendibile:

| Chiave | Riga in Impostazioni | Predefinito |
| --- | --- | --- |
| `eslintEnabled` | Controlla con ESLint | `true` |
| `jsFormatter` | Formattatore: `auto` (Automatico), `prettier`, `biome` o `server` (Server TypeScript) | `auto` |
| `jsOrganizeImportsOnSave` | Organizza le importazioni al salvataggio | `false` |
| `eslintFixOnSave` | Applica le correzioni ESLint al salvataggio | `false` |
| `jsFormatOnSave` | Formatta al salvataggio | `false` |

**Automatico** formatta con il Prettier o il Biome del progetto quando ne ha uno,
altrimenti con il server TypeScript. Le tre azioni al salvataggio vengono eseguite in quest'ordine
dopo un salvataggio fatto da te, mai dopo un salvataggio automatico. Quando cambiano il
file, questo viene salvato di nuovo, e le loro modifiche si annullano in un solo passo. Vedi
[Language server](/docs/lsp).

### Python

Le impostazioni di Python sono nella scheda **Python** sotto **Impostazioni → LSP**. La
scheda resta modificabile con i language server e il debug disattivati, dato che anche Esegui
e i test usano l'interprete:

| Chiave | Riga in Impostazioni | Predefinito |
| --- | --- | --- |
| `pythonDebugCommand` | Interprete Python (predefinito per Esegui, Debug e intelligenza del codice) | vuoto (il primo Python nel `PATH`) |
| `pythonFormatOnSave` | Formatta al salvataggio (Ruff/Black) | `false` |

L'interprete è il ripiego: viene usato quando un progetto non ha un ambiente
virtuale (`.venv` o `venv`) e non ne è stato scelto uno. Funziona un percorso o un nome
semplice come `python3.12`; un nome semplice viene cercato nel `PATH`, sia per
Esegui e Debug sia per Pyright. Il pulsante **Scegli…** della scheda esegue
**Python: Seleziona interprete** (`python.selectInterpreter`), che sceglie
l'interprete per il progetto della finestra; quella scelta è conservata con la
sessione del progetto, non in `settings.json`. Vedi
[L'interprete Python](/docs/python#the-python-interpreter).

**Formatta al salvataggio (Ruff/Black)** formatta un file Python con Ruff o Black (prima
quelli del progetto) dopo un salvataggio fatto da te, e lo salva di nuovo se
questo l'ha cambiato. Il salvataggio automatico non formatta.

### Debug di Java

Le impostazioni del debugger Java sono nella scheda **Java** sotto **Impostazioni →
Debug**:

| Chiave | Riga in Impostazioni | Predefinito |
| --- | --- | --- |
| `debugHotCodeReplace` | Applica le modifiche al codice a un programma Java in esecuzione: `auto` (Al salvataggio), `manual` (Solo con «Debug: Applica le modifiche al codice») o `off` (Mai) | `auto` |
| `debugStepFilters` | Entra salta le classi del JDK e i metodi sintetici | `true` |
| `debugShowStatics` | Mostra i campi statici in Variabili | `true` |
| `debugShowToString` | Mostra i valori di toString() | `true` |
| `debugSuspendAllThreads` | Sospendi tutti i thread quando uno si ferma | `false` |
| `debugExceptionTypes` | Punti di interruzione di eccezione: solo queste classi (separate da virgole) | vuoto (ogni eccezione) |

**Mostra i valori di toString()** mostra ciò che restituisce il `toString()` di ogni oggetto,
il che esegue codice del tuo programma a ogni fermata; disattivato, gli oggetti appaiono come `Type@id`. Ha
effetto dalla sessione di debug successiva. Vedi
[Ispezionare i valori](/docs/debugging-values#inspecting-values).

**Sospendi tutti i thread quando uno si ferma** fa sì che un breakpoint, un'eccezione o un
passo fermino ogni thread del programma, e che Continua li riprenda tutti; disattivato, si ferma solo
il thread che l'ha incontrato. Ha effetto dalla sessione di debug successiva. Vedi
[I thread in un programma Java](/docs/java#threads-in-a-java-program).

### Debug di Python

La scheda **Python** sotto **Impostazioni → Debug** ha:

| Chiave | Riga in Impostazioni | Predefinito |
| --- | --- | --- |
| `debugPythonSubprocesses` | Esegui il debug dei sottoprocessi Python | `true` |
| `debugPythonTemplates` | Breakpoint nei template: `auto` (Automatico), `on` (Django e Jinja) o `off` (Disattivato) | `auto` |

Attivato, un processo avviato da un programma Python in debug (`multiprocessing`, un
sottoprocesso Python) viene anch'esso sottoposto a debug, in una sessione propria; disattivato, viene eseguito
senza il debugger. **Breakpoint nei template** fa fermare un breakpoint in un template Django
o Jinja sulla sua riga; Automatico lo attiva per un progetto che
usa Django o Jinja. Vedi
[Debug di Python](/docs/python#debugging).

### Debug di Go

Le righe **Goroutine di Go** sotto **Impostazioni → Debug** scelgono quali
goroutine elenca la vista dei thread:

| Chiave | Riga in Impostazioni | Predefinito |
| --- | --- | --- |
| `debugGoHideRuntimeGoroutines` | Nascondi le goroutine del runtime | `true` |
| `debugGoPprofLabels` | Etichette pprof nei nomi (`*` per ogni etichetta, o chiavi come `job, region`) | `*` |
| `debugGoGoroutineFilter` | Filtro delle goroutine, nella sintassi di Delve (`-with label job=*`) | vuoto (ogni goroutine) |

Vedi [Goroutine](/docs/go#goroutines).

### Valutazione delle espressioni

**Valutazione delle espressioni** sotto **Impostazioni → Debug** ha:

| Chiave | Riga in Impostazioni | Predefinito |
| --- | --- | --- |
| `debugEvaluationTimeLimit` | Tempo massimo, in secondi (`0` è quello di ogni debugger) | `10` |

GDB e il debugger di Python interrompono la chiamata di un'espressione dopo questo tempo, e il
programma resta in pausa dove si trovava. Vedi
[Tempo massimo](/docs/debugging-values#time-limit).

### Righelli e guide di rientro

Queste sono le righe sotto **Impostazioni → Editor → Visualizzazione**:

| Chiave | Riga in Impostazioni | Predefinito |
| --- | --- | --- |
| `showColumnRuler` | Mostra righelli | `true` |
| `rulers` | Righelli, come `80, 120` (vuoto per nessuno) | `[80]` |
| `languageRulers` | Righelli per linguaggio, come `java: 100; python: 79, 88` | nessuno |
| `showIndentGuides` | Mostra guide di rientro | `true` |

`languageRulers` associa a un linguaggio le sue colonne, usate al posto di `rulers`
per i file in quel linguaggio; un elenco vuoto significa che quel linguaggio non ha righelli.
Le colonne vanno da 1 a 1000. Un `max_line_length` di `.editorconfig` sostituisce il
primo righello (vedi [EditorConfig](/docs/editorconfig#rulers-and-max_line_length)).
In modalità file grandi le guide di rientro sono disattivate, qualunque cosa dica l'impostazione.

I comandi della palette che li impostano, e come vengono disegnati righelli e guide di rientro,
sono descritti in
[Spazi e righello di colonna](/docs/editing#whitespace-and-the-column-ruler).

```json
{
  "rulers": [80, 120],
  "languageRulers": { "java": [100], "python": [79, 88], "markdown": [] },
  "showIndentGuides": true
}
```

### A capo automatico

Due righe sotto **Impostazioni → Editor → Visualizzazione**, una per il codice e una per la prosa
(vedi [A capo automatico](/docs/editing#word-wrap)):

| Chiave | Riga in Impostazioni | Predefinito |
| --- | --- | --- |
| `wordWrap` | A capo automatico nel codice | `false` |
| `wordWrapProse` | A capo automatico in Markdown e testo semplice | `true` |

*Vista: Attiva/disattiva a capo automatico* (`view.toggleWordWrap`) inverte quella delle due
che governa il file in primo piano.

## Versioni dello schema

Ogni file di configurazione strutturato porta uno `schemaVersion`. Editora porta avanti automaticamente
i file più vecchi durante la lettura. Un file scritto da un Editora **più recente** di quello che stai usando
viene salvato come `<name>.v<n>.bak` e vengono caricati i valori predefiniti, così una build più vecchia
non sovrascrive mai una configurazione più recente. Quando torni alla build più recente, questa rimette al suo posto
quella copia, purché il file lasciato al suo posto contenga ancora solo valori predefiniti.

## Esportazione e ripristino

- **Esporta configurazione…** (Impostazioni → Avanzate, o `config.export`) comprime la
  cartella di configurazione attiva in un archivio con data e ora nella tua cartella home.
  I backup `.bak` e i plugin installati sono inclusi. La Cronologia locale è esclusa,
  perché contiene il testo dei tuoi file anziché la configurazione. Una finestra di dialogo
  chiede conferma prima dell'esportazione quando c'è qualcosa di sensibile da escludere:
  - Le chiavi API dell'IA non vengono mai esportate: né il portachiavi di sistema né la
    cartella cifrata `keys/` che le contiene dove non c'è un portachiavi (vedi
    [Dove sono conservate le chiavi API](/docs/ai#where-api-keys-are-kept)).
  - La cronologia delle risposte del client HTTP è esclusa a meno che tu non selezioni **Includi
    la cronologia delle risposte HTTP**: le risposte salvate contengono i corpi delle risposte e gli URL
    completi delle richieste, che possono contenere token o chiavi.

  Una password o un token nell'URL del repository della [Sincronizzazione impostazioni](/docs/settings-sync)
  viene sempre rimosso dall'esportazione. I file di runtime non sono mai inclusi:
  language server e adattatori di debug scaricati, ShellCheck e
  shfmt installati, la CLI di Typst, gli spazi di lavoro di `jdtls`, la cartella `sync/`, i file di lock,
  il file dell'endpoint MCP con il suo token attivo e il log della sessione.
- **Ripristina valori predefiniti** (il piè di pagina della finestra, o Impostazioni → Avanzate) chiede
  prima conferma, e **Annulla** è il pulsante predefinito. La finestra di dialogo elenca cosa viene ripristinato
  e cosa viene mantenuto, e nomina il backup che sta per scrivere.
  - Ripristinati: le impostazioni di aspetto, editor e linguaggio, la scelta della mappatura dei tasti (di nuovo
    Emacs), i comandi di strumenti e server, le opzioni dell'IA e dei language server, gli strumenti
    esterni, i modelli TODO, la disposizione della barra degli strumenti e i plugin (disattivati).
  - Mantenuti: le chiavi API dell'IA, la connessione di sincronizzazione, i siti di Remoto salvati, lo zoom del testo, le tue
    scorciatoie personalizzate (conservate con la mappatura in cui le hai create; le scorciatoie di
    macro, strumenti esterni e configurazioni di esecuzione passano alla mappatura
    predefinita), snippet, modelli, abbreviazioni, macro e il dizionario
    personale. Anche un limite della Cronologia locale più alto di quello predefinito viene mantenuto,
    così un ripristino non elimina mai revisioni.

  Prima di ripristinare qualsiasi cosa, le preferenze attuali vengono salvate accanto a
  `settings.json` come `settings.json.before-reset-<date>.bak`, e la barra di stato
  nomina quel file. Se la copia non può essere scritta, non viene ripristinato nulla.
- **Importa configurazione…** (Impostazioni → Avanzate, o *Configurazione: Importa
  da ZIP*, `config.import`) legge uno zip creato da Esporta configurazione. La sua
  finestra di dialogo elenca le parti: preferenze, la mappatura dei tasti e le scorciatoie, gli strumenti
  esterni, gli snippet, i modelli di file, le abbreviazioni, il dizionario personale,
  le macro, i tuoi temi, i siti di Remoto, segnalibri, note e breakpoint, e i
  plugin. Ogni parte dice se lo zip la contiene e cosa sostituirebbe,
  aggiungerebbe e rimuoverebbe qui. Deseleziona una parte per tenere la tua. Segnalibri, note e
  breakpoint (nominano i file con i percorsi dell'altro computer) e i plugin
  (eseguono codice) partono deselezionati.
  - Una parte che importi sostituisce interamente la tua. Una chiave API dell'IA vuota nello zip
    mantiene la chiave che hai, e un plugin la cui copia nello zip non ha `data/`
    mantiene qui i suoi dati.
  - Le impostazioni di sicurezza non vengono mai importate: il supporto dei plugin, l'URL del registro
    dei plugin e la verifica della sua firma, il supporto MCP, le sue approvazioni di modifiche e comandi
    e i comandi che hai consentito, e la connessione IDE di Claude Code restano come
    sono qui, qualunque cosa dica lo zip. La finestra di dialogo lo dice sotto
    le preferenze.
  - I plugin importati che erano attivi nello zip sono attivi anche qui, ma nessuno
    di essi viene eseguito finché non accetti di nuovo ciò che fa: Impostazioni → Plugin mostra
    ciascuno come *È cambiato da quando l’hai attivato*, e selezionarlo mostra cosa può
    fare. Gli aggiornamenti o le rimozioni che attendevano un riavvio sull'altro
    computer non vengono mai importati.
  - Le disposizioni delle finestre, i file recenti, i progetti, le cartelle attendibili e la Cronologia locale
    appartengono all'altro computer e non vengono mai importati; la finestra di dialogo dice quanti
    file lascia fuori.
  - Prima di sostituire qualsiasi cosa, la tua configurazione attuale viene copiata in
    `backups/` nella cartella di configurazione.
  - Preferenze, scorciatoie, strumenti esterni, snippet, modelli,
    abbreviazioni e il dizionario si applicano subito in ogni finestra aperta.
    Macro, temi, siti di Remoto, segnalibri e plugin si applicano dopo un riavvio,
    che l'ultima finestra di dialogo propone con **Riavvia ora**.
  - Un file che non è uno zip, uno zip senza `settings.json` al primo livello, una
    voce fuori dalla cartella di configurazione, uno zip più grande di quanto sarebbe un'esportazione, o
    un'esportazione da un Editora più recente viene rifiutato, e non viene importato nulla.
- **Ripristina da backup…** (Impostazioni → Avanzate, accanto a **Ripristina valori predefiniti**)
  elenca quei backup, dal più recente, in un selettore (digita per filtrare, Enter per
  scegliere, Esc per annullare), e rimette al suo posto quello che scegli. Le
  impostazioni in vigore vengono prima salvate come nuovo backup, così un ripristino può essere annullato
  allo stesso modo.

## Altro

- Mappature dei tasti e riassegnazione: [Mappe dei tasti e scorciatoie](/docs/keymaps).
- Temi, caratteri e zoom: [Temi e caratteri](/docs/themes-fonts).
- Snippet e modelli: [Snippet e modelli](/docs/snippets-templates).
- Gli stessi snippet, abbreviazioni, modelli, dizionario e scorciatoie su
  ogni computer: [Sincronizzazione impostazioni](/docs/settings-sync).

I dettagli interni completi sono nel
[README](https://github.com/adriandeleon/Editora/blob/master/README.md).
