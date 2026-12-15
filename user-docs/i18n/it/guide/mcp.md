---
title: Server MCP
description: "Consenti a un agente LLM di osservare lo stato dell'editor ed eseguire comandi tramite un server Model Context Protocol integrato."
source: e6aa0442acfb
---

Editora può eseguire un piccolo server [Model Context Protocol](https://modelcontextprotocol.io)
dentro l'editor, così un agente LLM (Claude Code, per esempio) può vedere su cosa
stai lavorando e agire tramite i comandi di Editora stesso. È **disattivato per impostazione predefinita**
e protetto da una finestra di avviso sulla sicurezza; attivalo in **Impostazioni → Server MCP**.

Le sessioni dell'[ADE](/docs/ade) ricevono gli strumenti di Editora anche senza
quell'impostazione. Se è disattivata, il server resta in esecuzione per loro, ma
solo loro possono chiamarlo: l'agente di ogni sessione ha una chiave propria, e
le sue chiamate restano nella sua cartella. I client MCP che colleghi tu vengono
rifiutati finché non attivi l'impostazione. **Impostazioni → Agente IA → Dai
all’agente gli strumenti di Editora** disattiva gli strumenti delle sessioni.

## Cosa espone

Un server HTTP/JSON-RPC **solo su loopback** con **autenticazione tramite token bearer** espone
questi strumenti, in quattro gruppi:

| Gruppo | Strumenti |
| --- | --- |
| **Letture** | `list_open_files`, `list_tabs`, `read_buffer`, `get_selection`, `get_diagnostics`, `document_symbols`, `lsp_definition`, `lsp_references`, `lsp_hover`, `workspace_symbols`, `local_history`, `test_results`, `debug_state`, `spring_beans`, `spring_mappings`, `spring_live`, `git_status`, `todo_scan`, `find_in_files`, `list_commands` |
| **Scritture** | `edit_buffer` (modifiche annullabili di sostituzione di stringhe), `propose_edit` (la stessa modifica, mostrata prima a te da accettare o rifiutare), `save_buffer` |
| **Azioni** | `open_file`, `execute_command`, [`debug_test`, `debug_step`, `evaluate`, `debug_stop`, `breakpoints`](#debugging) |
| **Revisione** | `list_review_comments`, `add_review_comment`, `reply_to_review_comment`, `resolve_review_comment` |

Una chat eseguita dall'ADE riceve anche `start_session`, `send_to_session` e
`list_sessions`, per avviare e raggiungere le sue [sessioni secondarie](/docs/ade#side-sessions),
e `terminal_read`, che legge il [pannello Terminale](/docs/ade#terminal) della
sua cartella: i nomi delle schede e le ultime righe (al massimo 400) della scheda attiva
o di una indicata per nome, con i segreti nascosti. Si limita a leggere; nessuno strumento scrive nel tuo
terminale. Sono legati a quella chat da un token nell'ambiente del suo relay MCP,
così i client MCP che colleghi tu non li vedono mai.

Così un agente può osservare lo stato in tempo reale, fare **modifiche annullabili** e guidare l'editor
tramite lo stesso registro dei comandi usato dalla palette. Gira sul server HTTP integrato
nel JDK, quindi non c'è alcuna nuova dipendenza.

Ogni strumento dice se si limita a leggere (`readOnlyHint`), e quelli che cambiano
qualcosa dicono se la modifica può andare persa (`destructiveHint`): `save_buffer`
scrive un file e `execute_command` può eseguire qualsiasi cosa, mentre `edit_buffer` è
annullabile e resta nel buffer. Un agente può usarlo per decidere cosa chiederti
prima di chiamare uno strumento.

### Risorse

Oltre agli strumenti, il server offre **risorse**, che un agente può elencare, leggere
e osservare:

| Risorsa | Cosa legge |
| --- | --- |
| `file:///…` | Il testo in tempo reale di ogni file aperto nella finestra, modifiche non salvate incluse |
| `editora://diagnostics` | La diagnostica dei language server di ogni file aperto, per percorso (JSON) |
| `editora://reviews` | I [thread di revisione](/docs/code-review) aperti del repository della finestra (JSON) |
| `editora://git/status` | Lo stato Git della finestra: ramo, upstream, avanti/indietro, file modificati (JSON) |

Solo i file aperti sono risorse: un file che non è aperto in Editora non si può leggere
in questo modo. Un agente che osserva le risorse viene avvisato quando apri o chiudi un file
e quando cambiano un file osservato, la diagnostica o lo stato Git. Editora controlla
una volta al secondo, e solo mentre un agente è in ascolto.

### Versioni del protocollo

Il server parla la revisione MCP attuale, **2026-07-28**, e quelle
precedenti dalla **2024-11-05** alla **2025-11-25**. Un agente su una revisione più vecchia inizia
con `initialize` e ottiene la revisione che ha chiesto; uno sulla revisione attuale
chiede con `server/discover`. Claude Code trova da solo quella giusta.

### Modifica e salvataggio

`edit_buffer` sostituisce `old_text` con `new_text` in un buffer aperto, tramite la
cronologia degli annullamenti dell'editor. Nulla viene scritto su disco fino a `save_buffer`.

- `old_text` deve essere il testo esatto da sostituire e deve comparire una sola volta nel
  buffer, a meno che `replace_all` non sia `true`.
- Per sostituire l'intero testo del buffer, l'agente passa
  `replace_whole_buffer: true` e nessun `old_text`. Una modifica con un
  `old_text` mancante o vuoto viene rifiutata, mai estesa all'intero buffer. Una sostituzione
  dell'intero buffer viene rifiutata anche quando il buffer è cambiato da quando l'agente l'ha letto l'ultima volta
  con `read_buffer`; l'agente rilegge il buffer e riprova.

### Modifiche proposte

`propose_edit` accetta gli argomenti di `edit_buffer` e un `reason` facoltativo, e
ti mostra la modifica prima che venga applicata: una scheda **Proposta** con un diff del
buffer ora e dopo, il motivo dell'agente, **Rifiuta** e **Accetta**. L'agente
attende la tua risposta, fino a 4 minuti.

- **Accetta** applica la modifica come un unico passo annullabile. Non viene salvato nulla.
- **Modifica** mostra il testo proposto in un editor invece del diff, così puoi
  cambiarlo prima (**Mostra diff** torna indietro; il diff continua a mostrare la proposta
  dell'agente, e una nota dice che Accetta applica il tuo testo). All'agente viene
  comunicato `accepted_with_changes`, con il testo come l'hai accettato.
- **Rifiuta** invia all'agente ciò che hai scritto nel campo accanto, se hai scritto
  qualcosa, così può provare altro. Anche chiudere la scheda equivale a rifiutare.
- Senza risposta entro 4 minuti la scheda si chiude e nulla cambia; all'agente viene
  detto che il tempo è scaduto. Una proposta dalla connessione IDE di Claude Code attende fino a
  30 minuti, poiché Claude Code attende dal suo lato finché la sua richiesta è
  aperta; Modifica funziona anche lì, e Claude Code scrive il testo che hai accettato.
- Un agente il cui client MCP supporta i **task** (MCP 2025-11-25, o l'estensione dei
  task della 2026-07-28) riceve subito una risposta, un task, e chiede la
  tua decisione più tardi; una proposta del genere attende fino a 30 minuti, poiché nel frattempo
  nessuna richiesta resta aperta. Se l'agente annulla il task, la scheda
  si chiude e nulla cambia. Un client senza task attende come sopra, e
  annullare la sua chiamata (`notifications/cancelled`) chiude la scheda allo stesso modo.
- Una volta che hai fatto clic su Accetta, la modifica viene applicata e l'agente ne viene informato:
  un annullamento che arriva dopo viene rifiutato.
- Chiudere la finestra rifiuta le sue proposte aperte, e all'agente viene detto che la
  finestra è stata chiusa.
- Se scrivi nel file mentre la proposta è aperta, Accetta non applica nulla
  e all'agente viene detto di rileggere il file: ciò che hai scritto non viene mai
  sovrascritto.

Ogni modifica di un agente viene proposta così, a meno che tu non disattivi **Impostazioni → Server
MCP → Chiedi prima di applicare le modifiche di un agente** (o non esegua **MCP: Chiedi prima di
applicare le modifiche degli agenti** dalla palette): anche `edit_buffer` attende la tua risposta,
e un rifiuto torna all'agente come errore con il tuo motivo.
È attivo per impostazione predefinita, e l'aggiornamento che l'ha reso tale l'ha attivato anche per un'installazione
esistente; se è disattivato, `edit_buffer` applica subito.

![Una scheda Proposed: Shelf.java: Claude Code propone questa modifica a Shelf.java perché ogni subtotale dovrebbe essere arrotondato ai centesimi, un campo Why not per un motivo inviato con Reject, i pulsanti Edit, Reject e Accept, e un diff affiancato dell'unica riga modificata](/screenshots/docs/mcp-proposed-edit.png "La modifica proposta da un agente, in attesa di Accetta o Rifiuta.")

### Comandi eseguiti da un agente

Prima che `execute_command` esegua un comando, Editora chiede: *Eseguire «Git: Push» per
Claude Code?*, con l'id del comando. Un comando può eseguire programmi, cambiare file
e fare push, quindi **Non eseguire** è il pulsante predefinito.

- **Esegui** lo esegue questa volta; sul comando successivo dell'agente la domanda viene posta di nuovo.
- **Consenti sempre** lo esegue e ricorda quel comando: da quel momento un agente lo esegue
  senza chiedere. **MCP: Dimentica i comandi degli agenti sempre consentiti**
  fa ripartire la domanda per tutti.
- **Non eseguire**, chiudere la domanda o nessuna risposta entro 4 minuti non esegue nulla,
  e l'agente riceve un errore che lo dice.

Per eseguire i comandi degli agenti senza chiedere, disattiva **Impostazioni → Server MCP → Chiedi
prima di eseguire i comandi di un agente** (o esegui **MCP: Chiedi prima di eseguire i comandi
degli agenti**).

`save_buffer` attende la scrittura. Il suo risultato è `saved` solo quando il file è
su disco, e un errore quando il salvataggio è stato rifiutato, è fallito o è ancora in sospeso.
`execute_command` riferisce solo che un comando è stato eseguito, quindi un agente che deve
sapere che un salvataggio è arrivato su disco usa `save_buffer` invece di eseguire `file.save`.

Per `save_buffer` non viene mai chiesto nulla, anche con **Chiedi prima di applicare le modifiche
di un agente** attivo. Quell'impostazione protegge le modifiche al testo di un buffer; un salvataggio non cambia
testo, scrive ciò che il buffer contiene già: ciò che hai scritto e le modifiche
già applicate. Quindi un agente può salvare qualsiasi buffer aperto che abbia un file,
compreso testo che hai scritto e non hai ancora salvato. Non può salvare un buffer
senza titolo (serve Salva con nome nell'editor) né un file che non può scrivere (vedi
[Quali file può raggiungere un agente](#which-files-an-agent-can-reach)). È il
normale salvataggio dell'editor, e la [Cronologia locale](/docs/local-history),
se attiva, lo registra come registra i tuoi.

### Intelligenza del codice e cronologia locale

Questi strumenti di lettura rispondono come farebbe l'editor, per un file aperto nella finestra:

- `lsp_definition`, `lsp_references` e `lsp_hover` accettano `line` e
  `column` a partire da 1 in un file aperto (quello attivo quando `path` è omesso) e interrogano
  il suo language server. Un punto in una libreria ha come percorso un URI come `jdt://`.
- `workspace_symbols` trova i simboli del progetto da una parte del loro nome,
  tramite il language server del file attivo.
- `spring_beans`, `spring_mappings` e `spring_live` rispondono dal
  language server di [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live):
  i bean del progetto e come sono collegati, le sue mappature
  delle richieste e i dati in tempo reale dell'app in esecuzione.
- `local_history` elenca le revisioni della cronologia locale di un file aperto, dalla più recente
  (ora, motivo, etichetta, dimensione), oppure restituisce il testo di una revisione con
  `revision` (0 è la più recente).

Un file che nessun language server serve, un file non aperto e un file cifrato
vengono rifiutati con il motivo.

Altri due leggono ciò che mostra una finestra, senza eseguire nulla:

- `test_results` restituisce l'ultima esecuzione dei test nella finestra Risultati dei test: se
  è ancora in corso, il suo codice di uscita e i conteggi, e ogni test non superato,
  con il messaggio, lo stack trace (fino a 4.000 caratteri) e il file e la riga.
  `include_passed` elenca anche i test superati.
- `debug_state` restituisce la sessione di debug attiva: il suo stato (`SUSPENDED` quando è
  in pausa), lo stack delle chiamate, il frame selezionato e le variabili fin dove le hai
  espanse nella finestra Debug. Per far vedere a un agente il contenuto di una
  variabile, espandila lì.

### Debug

Un agente può anche eseguire da solo un test nel debugger, con gli stessi
strumenti e le stesse risposte dell'[Agente di Editora](/docs/ai):

- `debug_test` esegue il test alla riga `line` del file in `path` (o la sua
  intera classe, con `whole_class`) con i `breakpoints` che indica (coppie
  `path:line` assolute, separate da virgole), e risponde dove si è fermato: lo
  stack delle chiamate e le variabili del frame in pausa. Aspetta fino a
  `timeout` secondi (180 per impostazione predefinita) una sosta o la fine.
- `debug_step` fa proseguire il programma in pausa (`continue`, `over`, `into`,
  `out`) e risponde dove si ferma dopo; `evaluate` valuta un'espressione nel
  frame in pausa; `debug_stop` termina la sessione.
- `breakpoints` elenca (`action: list`), imposta o rimuove (`set`, `remove`,
  con `at` come `path:line` assoluto) i breakpoint di riga. Sono i tuoi
  breakpoint: l'editor li mostra.

In una cartella che una finestra IDE ha aperta, l'esecuzione è di quella
finestra: compare nella sua finestra Debug. In una cartella in cui lavora solo
una sessione dell'[ADE](/docs/ade#the-agent-debugs-a-test), la esegue il
debugger della cartella stessa, per i test Java (Maven, Gradle), Python e Node.
`debug_test`, `debug_step`, `evaluate` e `debug_stop` sono contrassegnati come
strumenti che eseguono codice, quindi il tuo agente ti chiede prima di usarli,
come fa prima di qualsiasi strumento del genere.

### Commenti di revisione

Un agente può partecipare alla [revisione del codice](/docs/code-review) su qualsiasi file di un
repository Git, senza che tu debba aprire nulla prima (vedi
[Quali file può raggiungere un agente](#which-files-an-agent-can-reach)):

- `list_review_comments` elenca i thread (di un file, con `path`; del
  repository in `root`, vedi sotto), ognuno
  con le sue righe dove si trovano ora, il suo stato e i suoi commenti.
- `add_review_comment` avvia un thread su righe di un file, con un
  `suggestion` facoltativo e, per un rilievo, una `severity` (`blocker`, `important`,
  `minor`, `nit`) e una `category`. Compare dopo quelle righe nell'editor,
  come qualsiasi commento di revisione, contrassegnato come dell'agente.
- `reply_to_review_comment` risponde a un thread.
- `resolve_review_comment` risolve un thread aperto, con una nota che dice cosa
  è stato fatto; la nota viene conservata, con il nome dell'agente.

Un rilievo che hai scartato su certe righe non viene aggiunto di nuovo lì:
`add_review_comment` lo rifiuta e dà all'agente il tuo motivo.

Questi strumenti non cambiano alcun file: scrivono solo i thread di revisione. Un commento va
solo su un file che l'agente può aprire (vedi sotto), e il file viene aperto in una finestra
prima che il commento sia scritto, così lo vedi. Nulla arriva a GitHub.

### Prompt

Il server offre anche **prompt**, che Claude Code mostra come comandi slash
(`/mcp__editora__<name>`). Ognuno è scritto a partire da ciò che la finestra ha in quel
momento:

| Prompt | Cosa chiede all'agente |
| --- | --- |
| `review_changes` | Rivedere le modifiche non registrate del repository (i file modificati sono elencati; l'agente legge il diff con `git`) e registrare ogni rilievo con `add_review_comment`. Facoltativi `focus`, per esempio `security`, e `root`: il repository da rivedere. |
| `fix_open_comments` | Fare ciò che chiede ogni commento di revisione aperto e risolverlo con una nota, oppure rispondere quando non è d'accordo. Facoltativi `path`: i commenti di un file; `root`: quelli del repository. |
| `explain_selection` | Spiegare il codice selezionato nell'editor, o la riga del cursore. |

### Quali file può raggiungere un agente

Uno strumento che nomina un file agisce nella finestra a cui si riferisce: la finestra che mostra
il file, altrimenti la finestra la cui cartella di progetto lo contiene. Quindi un agente raggiunge
i file di ogni finestra, qualunque finestra abbia avviato il server o abbia il focus, e
`list_open_files` elenca i file aperti di ogni finestra. Uno strumento che non nomina alcun
file agisce sulla finestra a cui appartiene il server MCP (la prima che l'ha
attivato): `find_in_files` e `todo_scan` cercano nel progetto di quella finestra, insieme
al testo non salvato dei suoi buffer aperti, e `todo_scan` restituisce per ogni marcatore il
file, la riga e la colonna. L'agente di una sessione dell'ADE può passare
`added_by_session` a `todo_scan` per avere solo i commenti TODO, FIXME, XXX,
HACK e NOTE e i test saltati aggiunti dalle sue modifiche, come li elenca il
passo **Lasciati indietro** della sessione. Può anche chiamare
`coverage_of_changes` per le righe aggiunte dalla sua modifica che, secondo il
report di copertura della cartella, nessun test ha eseguito, come le elenca
[Modifiche non testate](/docs/ade#untested-changes) nel pannello Esegui, con
l'età del report e ogni file modificato da allora contrassegnato come non
aggiornato; senza report, dice quale comando ne scriverebbe uno. `get_selection` è l'eccezione: legge la finestra in cui
eri per ultimo, dove hai selezionato il testo.

Un agente che lavora in un altro checkout o worktree lo nomina con **`root`**, il
percorso assoluto del repository (o di una cartella al suo interno): `git_status`,
`find_in_files`, `todo_scan`, `list_review_comments` e i prompt `review_changes` e
`fix_open_comments` rispondono allora per quel repository, dalla finestra
il cui progetto lo contiene, qualunque finestra abbia avviato il server. Quando nessuna finestra lo ha,
il suo repository si apre come progetto in una finestra propria, come per
`open_file` più sotto. Un `root` che non si può raggiungere (in nessun repository Git, per esempio) viene
rifiutato, mai risposto con lo stato di un altro repository. Senza `root`, questi
rispondono per la finestra del server, come prima; le risorse `git-status` e `reviews`
lo fanno sempre.

Editora non indovina il repository da ciò che l'agente ha aperto per ultimo: un solo
server serve ogni client connesso, quindi una sessione CLI che rivede un worktree
e una sessione desktop in un altro si influenzerebbero a vicenda le risposte. Nulla di un [file cifrato](/docs/encrypted-files)
arriva a un agente: `read_buffer` lo rifiuta, `find_in_files` e `todo_scan`
lo escludono, e `get_selection` non restituisce testo selezionato al suo interno.

`open_file` seleziona un file dove è già aperto, oppure lo apre nella finestra
la cui **cartella di progetto** lo contiene. Quando nessuna finestra lo ha, un file di un **repository
Git** si apre comunque, senza alcun passaggio da parte tua: il repository diventa un
progetto in una finestra propria, come farebbe **Apri cartella**, e la finestra
viene in primo piano così vedi cosa ha aperto l'agente. `add_review_comment` fa lo
stesso per un file che nessuna finestra ha, prima di scrivere il commento. Rivedere un ramo
in checkout in un altro worktree funziona e basta. Con i Progetti disattivati, il file
si apre invece nella finestra del server.

Aprire un repository in questo modo non rende attendibile nulla: i suoi language server, la build e le
configurazioni di esecuzione attendono la tua approvazione come per qualsiasi cartella che apri. `open_file`
rifiuta un file in **nessun repository Git e nessun progetto aperto** (come un file
nella tua cartella home), un file di un repository che contiene la tua cartella home (un
repository di dotfile), i metadati del controllo versione come `.git/`, e la
[cartella di configurazione](/docs/configuration) di Editora. Un collegamento conta per dove porta. Una
richiesta rifiutata dice all'agente che devi aprire il file tu stesso.

I file che apri tu, ovunque si trovino, possono essere letti e modificati
dall'agente come qualsiasi altro buffer aperto, con un'eccezione: `edit_buffer` e
`save_buffer` rifiutano un buffer il cui file si trova nella
[cartella di configurazione](/docs/configuration) di Editora, nei metadati del controllo versione come
`.git/`, o nella cartella `.editora/` di un progetto. Impostazioni, mappature dei tasti, plugin
e hook di Git possono far eseguire comandi all'editor o a Git, e la cartella
`.editora/` di un progetto contiene i comandi dei suoi language server, le configurazioni di esecuzione condivise e le
revisioni, che Editora esegue al tuo prossimo riavvio o alla prossima esecuzione; quindi nessuno di questi viene
scritto per conto di un agente, compreso un collegamento a essi. Un agente può comunque leggerli,
e anche `propose_edit` li rifiuta. L'[Agente IA](/docs/ai#ai-agent) ha lo stesso limite.

### Plugin e attendibilità

Attivare i plugin e installarli sono decisioni tue, mai di un agente,
e lo stesso vale per rendere attendibile una cartella. `execute_command` rifiuta ogni comando il cui id
menziona trust (come `workspace.trustFolder` e
`lsp.trustProjectSettings`) e li esclude da `list_commands`.
`execute_command` rifiuta **Vista: Attiva/disattiva plugin** (`view.togglePlugins`) e
ogni comando **Plugin:**: sfogliare e installare (`plugins.browse`,
`plugins.installFromDisk`), il requisito del registro firmato
(`plugins.toggleRequireSignature`) e l'indirizzo del registro
(`plugins.setRegistryUrl`). Sono esclusi da `list_commands`, e una richiesta rifiutata
dice all'agente di chiederti di eseguirlo. Rimuovere un plugin si fa solo da
Impostazioni → Plugin, e `edit_buffer` e `save_buffer` rifiutano i file nella
cartella dei plugin e `plugins.json`, che si trovano nella cartella di configurazione.

`execute_command` rifiuta anche i comandi che decidono cosa un agente può fare
senza chiedere: gli interruttori di approvazione MCP (`mcp.toggleEditApproval`,
`mcp.toggleCommandApproval`), attivare o disattivare MCP o la connessione di Claude Code,
dare all'Agente IA gli strumenti di Editora, e le reti di sicurezza su cui si basa una modifica:
la modalità di sola lettura, la cronologia locale, il ripristino dopo un crash, il salvataggio come amministratore, l'esecuzione
remota e le immagini remote. Anche questi sono esclusi da `list_commands`.

Un agente può comunque eseguire i comandi che aggiunge un plugin attivo.

### Controlli sugli argomenti

Ogni strumento convalida i suoi argomenti prima di fare qualsiasi cosa:

- Un argomento che lo strumento non definisce viene rifiutato, con i nomi accettati
  nell'errore, così un argomento scritto male non può essere ignorato in silenzio.
- Un `path` deve essere assoluto. Un percorso vuoto o relativo viene rifiutato. Gli strumenti che
  accettano un `path` facoltativo usano il buffer attivo quando è omesso.

## Attivazione e connessione

1. Attivalo in **Impostazioni → Server MCP** (o esegui **Vista: Attiva/disattiva il server MCP**,
   `view.toggleMcp`) e accetta l'avviso sulla sicurezza.
2. Fai clic su **Copia comando di connessione** nella pagina delle Impostazioni, fai clic sull'indicatore
   **MCP** nella barra di stato, oppure esegui **MCP: Copia comando di connessione** (`mcp.copyEndpoint`).
   Copia una riga come questa, con il launcher della tua installazione:

   ```bash
   claude mcp add --scope user editora -- editora mcp
   ```

   Incollala una volta in un terminale. Claude Code avvia poi
   [`editora mcp`](/docs/cli#connecting-an-agent-over-mcp), che fa da tramite verso
   l'editor in esecuzione e lo ritrova dopo un riavvio o un nuovo token, quindi non c'è
   nulla da riconfigurare. Con `--scope user` funziona in ogni cartella in cui
   esegui Claude Code.
3. La riga **Server** della pagina mostra **In esecuzione su** con l'URL dell'endpoint, oppure **Spento**.
   L'endpoint viene anche scritto in `mcp-endpoint.json` nella tua
   [cartella di configurazione](/docs/configuration) per poterlo trovare.

Se Claude Code si avvia prima di Editora, o il server è spento, vede comunque gli
strumenti, e ogni chiamata risponde che Editora deve essere avviato con il suo server MCP
attivo.

### Il plugin per Claude Code

Invece di `claude mcp add`, puoi installare il plugin di Editora per Claude Code. Configura
`editora mcp` per te e aggiunge due skill: una per rivedere una modifica e lasciare
i rilievi come [commenti di revisione](/docs/code-review), una per modificare i file che
hai aperto senza perdere le modifiche non salvate. Dalla radice di un checkout di Editora:

```bash
claude plugin marketplace add ./integrations/claude-code
claude plugin install editora@editora
```

Se `editora` non è nel tuo `PATH`, aggiungi `--config editora_bin=` e il launcher
che mostra **Copia comando di connessione**. Le skill pre-approvano solo gli strumenti di sola lettura
di Editora: Claude Code chiede comunque prima di uno che cambia qualcosa.

Il plugin raggiunge l'Editora che usa la cartella di configurazione abituale. Per raggiungerne uno
avviato con `--dev`, avvia Claude Code con `EDITORA_DEV=1` impostato; per uno avviato
con un'altra cartella di configurazione, imposta `EDITORA_CONFIG_DIR` su quella cartella (come potresti
già fare per Editora). Il server e gli hook del plugin le passano entrambi.

Gli hook del plugin dicono a Editora quando Claude Code sta per modificare un file e
quando il suo turno finisce, così **Agente: Rivedi le modifiche** mostra ogni turno. Un turno che
interrompi finisce quando invii il prompt successivo; un subagente che finisce non conclude
il turno.

### Connessione via HTTP

Per un agente che si connette a un URL invece di avviare un programma, **Copia comando
HTTP** (**MCP: Copia comando HTTP**, `mcp.copyHttpEndpoint`) copia un
comando `claude mcp add --transport http` con l'URL dell'endpoint e il token. Quel
comando è valido solo finché il server non si ferma o non riceve un nuovo token: copialo di nuovo
dopo un riavvio.

![Le Impostazioni sulla pagina Server MCP: l'interruttore Enable MCP server attivo, e la riga Server che indica Running at con un endpoint http://127.0.0.1 e i pulsanti Copy Endpoint Command e New Token](/screenshots/docs/settings-mcp.png "Impostazioni → Server MCP mentre il server è in esecuzione, con il pulsante che copia il comando di connessione.")

## Claude Desktop

Claude Desktop può usare gli stessi strumenti tramite l'estensione **Editora** in
[`integrations/claude-desktop`](https://github.com/adriandeleon/Editora/tree/master/integrations/claude-desktop).
Apri il suo `editora.mcpb` con Claude Desktop e, quando chiede l'**Editora
command**, lascia `editora` oppure indica il percorso completo che mostra **Copia comando di
connessione**. Editora deve essere in esecuzione, con il server MCP attivo. Per
un Editora avviato con `--dev`, attiva l'impostazione **Development
instance** dell'estensione; per uno avviato con un'altra cartella di configurazione, indica quella
cartella come suo **Config folder**.

## La connessione IDE di Claude Code (sperimentale)

Claude Code può anche connettersi a un editor come fanno i suoi plugin per VS Code e JetBrains.
**Impostazioni → Server MCP → Lascia che Claude Code si connetta come a un IDE**
(o **Claude Code: Attiva o disattiva la connessione IDE**) attiva questa funzione per ogni finestra,
insieme all'interruttore del server MCP:

- La finestra scrive un file di blocco in `~/.claude/ide` (`$CLAUDE_CONFIG_DIR/ide`
  quando è impostato). Il file nomina la cartella di progetto della finestra e contiene un
  token casuale, e solo tu puoi leggerlo. Chiudere la finestra o disattivare
  l'impostazione rimuove il file.
- In Claude Code, esegui `/ide` e scegli Editora. Un `claude` avviato in uno dei
  terminali di Editora si connette da solo alla finestra di quel terminale.
- Quando Claude Code ti chiede il permesso per una modifica, la modifica si apre in
  Editora come scheda di diff **Proposta**. **Accetta** lascia che Claude Code scriva la
  modifica, e il tuo file aperto la mostra; **Rifiuta** la respinge. Un file che Claude
  Code sta creando compare come nuovo. Se rispondi invece in Claude Code, la scheda
  si chiude. In modalità auto Claude Code non chiede, quindi non si apre alcun diff.
- Ciò che selezioni viene inviato a Claude Code mentre lo selezioni, così sa cosa significa
  "questo". **Claude Code: Invia la selezione** invia le righe selezionate come
  menzione @. Claude Code può anche chiedere i file aperti, la diagnostica (con i
  loro intervalli) e lo stato di modifica non salvata, e può aprire e salvare file.

Anthropic non documenta questa connessione. Editora segue il comportamento dei plugin
come altri lo hanno descritto, quindi un aggiornamento di Claude Code può romperla.
Il server MCP e `editora mcp` restano la via supportata.

## Sicurezza

Il server si collega solo al loopback (mai alla rete), richiede il token
bearer, resta spento finché non lo attivi e mostra prima un avviso sulla sicurezza.
`open_file` apre solo file di progetti aperti e di repository Git, mai uno
dei file propri della tua cartella home, e gli strumenti di scrittura rifiutano la cartella di configurazione
e i metadati del controllo versione (vedi
[Quali file può raggiungere un agente](#which-files-an-agent-can-reach)). Anche così,
`execute_command` può eseguire quasi qualsiasi comando (non quelli dei plugin o dell'attendibilità;
vedi [Plugin e attendibilità](#plugins-and-trust)), quindi per ognuno viene chiesto prima
a meno che tu non lo disattivi (vedi [Comandi eseguiti da un agente](#commands-an-agent-runs)),
e le modifiche degli agenti ti vengono mostrate prima. Connetti solo agenti di cui ti fidi.
Nessuno strumento MCP può leggere il testo di un
[file cifrato](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file) aperto. La
modalità UI semplice lo disattiva.

`mcp-endpoint.json` contiene l'URL dell'endpoint **e il token bearer**. Dove il
file system supporta i permessi POSIX (quindi non su Windows), Editora limita il
file al tuo account utente. Elimina il file quando il server si ferma e lo
esclude da Esporta configurazione. Il token è l'unica cosa che impedisce a un altro
programma sul tuo computer di guidare l'editor, quindi qualsiasi programma che possa leggere
quel file può connettersi. La porta e il token sono nuovi a ogni avvio del server.
`editora mcp` li legge dal file per ogni messaggio, quindi un agente configurato
con il comando di connessione continua a funzionare; uno configurato con il comando HTTP ne ha
bisogno di nuovo. Il comando di connessione in sé non contiene alcun token.

**Nuovo token** in Impostazioni → Server MCP sostituisce il token mentre il server continua
a girare sulla stessa porta, e riscrive `mcp-endpoint.json`. Ogni agente configurato
con il comando HTTP viene rifiutato da quel momento, e i suoi flussi di notifica aperti
vengono chiusi; dagli il nuovo comando. Gli agenti connessi tramite `editora mcp` prendono
da soli il nuovo token: il vecchio token continua a funzionare finché il file non contiene
quello nuovo.

`editora mcp` invia il token solo a un indirizzo `http://` semplice sull'interfaccia
loopback di questo computer; ignora un file dell'endpoint che ne nomini un altro.

Una richiesta inviata da una pagina web (una il cui `Origin` non è questo computer) viene
rifiutata, anche con il token, così un sito aperto nel tuo browser non può raggiungere
l'editor.

Comandi: `view.toggleMcp`, `mcp.copyEndpoint`, `mcp.copyHttpEndpoint`.
