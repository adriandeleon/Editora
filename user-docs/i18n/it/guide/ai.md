---
title: Assistenza IA
description: "Azioni IA immediate e un agente di programmazione integrato, con l'API Anthropic, un modello locale compatibile con OpenAI, il provider dell'Agente di Editora, Codex o la CLI di Claude Code. Disattivata per impostazione predefinita."
source: 084558b7a2a6
---

Editora ha un'IA facoltativa, **disattivata per impostazione predefinita** e configurata da te. Si
compone di due parti: azioni rapide immediate e un agente integrato completo.
Per eseguire più chat con gli agenti affiancate, ciascuna in un proprio worktree, c'è
anche l'[ADE](/docs/ade), una finestra costruita attorno alle sessioni degli agenti (alpha).

## Attivazione

1. Attiva **Abilita IA** in **Impostazioni → IA** (o `view.toggleAiEnabled`). Questo
   interruttore generale controlla tutto ciò che c'è in questa pagina: finché è spento, ogni
   funzione IA è disattivata qualunque cosa dica la sua impostazione.
2. Attiva la parte che vuoi: le **Azioni IA** (`view.toggleAi`), l'**Agente
   IA** (`view.toggleAgent`), o entrambe.
3. Per le Azioni IA, scegli un [provider](#providers), forniscigli una chiave o un
   endpoint e premi **Verifica connessione** nella pagina Azioni IA (o esegui
   **IA: Prova connessione**, `ai.testConnection`). Per l'agente, installa un agente
   ACP e controlla il suo comando in Impostazioni → Agente IA.
4. Il completamento in linea ha un suo interruttore sotto Azioni IA
   (`view.toggleAiCompletion`) e resta spento finché non lo attivi.

### Il menu IA

Finché l'interruttore generale è attivo, la barra dei menu ha un menu **IA**, tra Strumenti
e Finestra; spegni l'IA e il menu sparisce. Raccoglie ciò che altrimenti è
sparso tra la palette e i menu contestuali. Le voci che usi ogni giorno
sono al primo livello; il resto è un livello più sotto:

- l'**Agente IA**: aprirlo, avviare una sessione, andare alla chat, aggiungere la
  selezione al prompt, chiedergli di correggere il problema al cursore, fermarlo;
  **Chat** contiene la ripresa di una sessione, l'elenco delle chat, la chat successiva e
  precedente, le chat in un worktree, la copia dell'ultima risposta, la visualizzazione di ogni passo e
  il layout agente;
- le **Azioni IA** sul codice al cursore (Spiega, Rivedi, Correggi, Spiega
  errore, Suggerisci nome), con **Modifica con l’IA** per quelle che lo cambiano
  (Riscrivi, Semplifica, Converti, Aggiungi tipi, Aggiungi documentazione, Genera test) e
  **Genera con l’IA** per quelle che scrivono qualcosa altrove: un messaggio di commit,
  una descrizione di pull request, una regex, un comando di shell;
- **Rivedi con l’agente** (Rivedi le modifiche, Dall'ultima revisione, Non registrate,
  Ramo e Invia i commenti di revisione all’agente), **Modifiche dell’agente nel file** e
  **Annulla il turno**, per ciò che un agente ha modificato;
- l'interruttore generale dell'IA e tre sottomenu di impostazioni, ognuno con l'interruttore
  della sua parte in cima: quello dell'agente, quello del provider delle Azioni IA (con il
  completamento in linea), e **Server MCP e Claude Code** per la connessione usata dagli agenti
  esterni.

Una voce la cui parte è spenta è in grigio, e il suo tooltip nomina l'interruttore che
la attiva.

![Le Impostazioni sulla pagina IA: l'interruttore generale Abilita IA attivo, con la sua descrizione, e le pagine Agente IA e Azioni IA elencate sotto IA nella barra laterale](/screenshots/docs/settings-ai.png "Impostazioni → IA: l'interruttore generale di ogni funzione IA.")

## Azioni IA

Queste chiamano direttamente il modello (in streaming) e si attivano in **Impostazioni → Azioni
IA**:

| Azione | Comando |
| --- | --- |
| Generare un messaggio di commit dal diff in stage | `ai.generateCommitMessage` |
| Spiegare la selezione (in un nuovo buffer Markdown) | `ai.explainSelection` |
| Riscrivere la selezione secondo un'istruzione (annullabile) | `ai.rewriteSelection` |
| Correggere la selezione, o il problema sotto il cursore, dalla diagnostica del language server (annullabile) | `ai.fixSelection` |
| Semplificare la selezione senza cambiare ciò che fa (annullabile) | `ai.simplifySelection` |
| Aggiungere annotazioni di tipo, type hint o annotazioni di nullità (annullabile) | `ai.addTypes` |
| Convertire la selezione: stile funzionale, cicli semplici, async/await, JSON, YAML o un formato che scrivi tu (annullabile) | `ai.convertSelection` |
| Scrivere il commento di documentazione della selezione e inserirlo (annullabile) | `ai.addDocs` |
| Scrivere test unitari per la selezione in una nuova scheda | `ai.generateTests` |
| Rivedere la selezione in cerca di bug (in un nuovo buffer Markdown) | `ai.reviewSelection` |
| Spiegare il problema sotto il cursore, o un errore o uno stack trace selezionato | `ai.explainError` |
| Suggerire nomi per il simbolo sotto il cursore, poi rinominarlo | `ai.suggestName` |
| Scrivere un'espressione regolare da una descrizione, nella barra di ricerca | `ai.regexFromDescription` |
| Scrivere un comando di shell da una descrizione, al prompt del terminale | `ai.shellCommandFromDescription` |
| Scrivere la descrizione di una pull request dal diff del ramo | `ai.generatePrDescription` |
| Fermare la generazione in corso | `ai.cancel` |
| Verificare la connessione al provider | `ai.testConnection` |

**Riscrivi selezione** e **Genera messaggio di commit** inseriscono il testo del modello nel
tuo lavoro, quindi applicano una risposta solo quando è **completa**. Una risposta
troncata al limite di output del modello, terminata perché la connessione si è chiusa, tornata
vuota o rifiutata viene scartata, e la barra di stato dice quale caso. Una
riscrittura viene scartata anche se il testo selezionato è cambiato mentre la risposta veniva
generata. Spiega
scrive in un buffer proprio, quindi una spiegazione parziale viene conservata e contrassegnata come
incompleta.

Riscrivi rifiuta una selezione più lunga di 120.000 caratteri invece di inviarne
una parte, perché la risposta sostituisce l'intera selezione. Correggi, Semplifica, Aggiungi
tipi e Converti sono Riscrivi con un'istruzione integrata, quindi a loro si applicano le stesse
regole.

La barra fluttuante sopra una selezione ha **Spiega** e **Riscrivi**, e un
menu **Altre azioni IA** con le altre. Il sottomenu **Azioni IA** del menu contestuale dell'editor
le elenca tutte. Le azioni che cambiano il testo sono escluse in un buffer
di sola lettura.

- **Correggi** senza selezione prende le righe del problema sotto il cursore. Comunica
  al modello i messaggi del language server per quelle righe; senza un
  server chiede al modello di trovare da solo i bug. È anche l'ultima voce delle
  correzioni rapide (**Alt+Enter**, o la lampadina) su una riga con un problema,
  e la lampadina compare su una riga del genere anche quando il server non ha una correzione
  propria. Passando il mouse su un problema compaiono i link **Correggi con l'IA** e **Spiega** sotto il suo
  messaggio; il tooltip resta mentre il puntatore ci si sposta sopra.
- **Aggiungi documentazione** scrive il commento di documentazione che usa il linguaggio (Javadoc, JSDoc, KDoc,
  `///` e così via) e lo inserisce sopra la prima riga della selezione, alla sua
  indentazione. In Python la docstring va dentro la definizione, sotto la sua
  prima riga.
- **Genera test** apre una nuova scheda non salvata con il nome del file di test
  (`FooTest.java`, `test_foo.py`, `foo.test.ts`, `foo_test.go`). Salvala dove
  stanno i tuoi test.
- **Suggerisci nome** offre cinque nomi in un selettore. Quello che scegli va nella
  richiesta **Rinomina simbolo** del language server, così cambia ogni uso. Dove nessun server
  può rinominare, il nome viene invece copiato negli appunti.
- **Regex da descrizione** (anche il pulsante IA alla fine delle opzioni della barra di
  ricerca) mette il pattern nella barra di ricerca con le espressioni regolari attive. Un pattern che non compila viene invece copiato negli appunti,
  e la barra di stato lo dice.
- **Comando shell da descrizione** (anche il pulsante IA accanto al
  **+** del terminale, e il menu contestuale del terminale) scrive il comando al
  prompt del terminale ma non lo esegue; controllalo e premi **Enter**. Se nessun terminale è
  pronto, ne apre uno e mette il comando negli appunti.
- **Scrivi descrizione della pull request** apre **Crea pull request** con la
  descrizione in corso di scrittura. In quel modulo, **Scrivi con l'IA** sotto
  *Descrizione* fa lo stesso in qualsiasi momento. Sostituisce ciò che contiene il
  campo della descrizione.

In cima alla pagina **Azioni IA** c'è un indicatore di stato che mostra se il
provider risponde: un *Connesso* verde, o un *Non funziona* rosso con il motivo.
Aprire le Impostazioni non invia alcuna richiesta. Editora controlla solo mentre la pagina Azioni IA
è visibile, con una minuscola richiesta, e mostra di nuovo un risultato degli ultimi tre
minuti invece di chiedere due volte. **Verifica connessione** accanto all'indicatore
controlla sempre di nuovo. Finché **Abilita IA** o **Azioni IA** è spento, l'indicatore è
grigio e nomina l'interruttore spento, le righe della pagina sono in grigio e una nota
dice quale interruttore attivare.

C'è anche il **completamento in linea**: dopo una pausa nella digitazione, un suggerimento fantasma attenuato
di una riga compare al cursore, e **Tab** lo accetta. Usa un suo modello
veloce (predefinito `claude-haiku-4-5`), separato dal modello delle azioni (predefinito
`claude-opus-4-8`).

## Agente IA

L'**Agente IA** è una chat con un agente di programmazione integrato tramite
l'[Agent Client Protocol](https://agentclientprotocol.com) (ACP). Quello predefinito è
l'adattatore `claude-agent-acp` di Claude Code, ma funziona qualsiasi agente ACP
(Impostazioni → Agente IA). L'agente è uno **strumento esterno installato dall'utente, mai
incluso**. Ogni client ha una scheda con il suo comando e una riga che dice se
è presente, per esempio *claude-agent-acp: trovato (/usr/local/bin/claude-agent-acp)*
o *gemini: non trovato*; la scheda del client in uso è contrassegnata **In uso**.

Scegli un client nell'elenco **Client agente attivo**. Otto sono strumenti esterni
con una scheda propria, dove il campo del comando sostituisce il comando predefinito;
il nono, l'[Agente di Editora](#editora-agent), è integrato.

| Client | Comando predefinito |
| --- | --- |
| Claude Code | `claude-agent-acp` (l'adattatore ACP: `npm install -g @agentclientprotocol/claude-agent-acp`) |
| Claude Code CLI (il tuo piano Claude) | `claude`, il programma ufficiale stesso: vedi [Claude Code CLI](#claude-code-cli) |
| Gemini CLI | `gemini --acp` |
| GitHub Copilot CLI | `copilot --acp` |
| Codex CLI | `codex-acp` (l'adattatore ACP: `npm install -g @agentclientprotocol/codex-acp @openai/codex`, poi `codex login`) |
| Qwen Code | `qwen --acp` |
| OpenCode | `opencode acp` |
| LM Studio / Bionic (OpenCode) | `opencode acp`, puntato sul modello e sull'endpoint dell'API locale impostati per LM Studio / Bionic nella pagina Azioni IA |
| Agente di Editora | nessuno: gira dentro Editora |

L’adattatore di Claude Code è stato rinominato, ed Editora esegue solo il nuovo comando, `claude-agent-acp`. Il vecchio, `claude-code-acp`, non riceve più aggiornamenti e non viene più eseguito al suo posto: se una chat dice che non è riuscita ad avviare l’adattatore di Claude Code, installa il pacchetto indicato sopra.

- Finché il [server MCP](/docs/mcp) è attivo, ogni nuova sessione riceve anche
  **gli strumenti di Editora**: i tuoi file aperti, modifiche che puoi annullare o approvare,
  diagnostica, ricerca, definizioni e riferimenti, commenti di revisione, risultati dei
  test e stato del debug. Per questo l'agente avvia `editora mcp` di Editora,
  e ti chiede prima di ogni azione come per i suoi altri strumenti. **Impostazioni → Agente
  IA → Dai all’agente gli strumenti di Editora** disattiva questa funzione; vale dalla
  sessione successiva. Anche le chat dell'[ADE](/docs/ade) li ricevono, senza alcuna finestra IDE aperta.
- Le sue letture dei file vedono il testo **non salvato** dei tuoi buffer aperti.
- Le sue modifiche ai file aperti vengono applicate come **modifiche annullabili del buffer** che rivedi e
  salvi.
- Una scrittura su un file **non aperto** va su disco. Il testo precedente del file
  viene prima salvato nella [cronologia locale](/docs/local-history)
  (una riga chiamata *Prima di una modifica dell’agente IA*), e la scrittura viene rifiutata se quella copia
  non si può fare. Con la cronologia locale disattivata, la scrittura procede senza copia.
  Il file mantiene la sua codifica, il byte-order mark e i fine riga.
- **Non può sostituire testo che non ha visto**. Una scrittura viene rifiutata quando il file
  o il buffer è cambiato dall'ultima volta che l'agente l'ha letto, compreso il testo che hai scritto nel
  frattempo; all'agente viene detto di rileggere il file.
- Un'azione che richiede un permesso viene chiesta nella trascrizione, come una scheda
  ambra: cosa vuole fare l'agente e, per una modifica a un file, le sue prime righe
  (**Mostra tutta la modifica** mostra il resto). Scegli quanto dura la risposta:
  **Consenti una volta**, **Consenti per questa sessione** (finché la sessione dell'agente non finisce;
  le altre chat chiedono comunque) o **Consenti sempre in questo progetto**. Una riga sulla
  scheda dice cosa copre una risposta ricordata: per un comando, il programma e il suo
  sottocomando (*comandi che iniziano con “git status”*, mai `git push`); per una
  modifica, le modifiche ai file di questo progetto. Un comando che avvia una shell o un
  interprete, o che concatena, usa pipe, reindirizza o sostituisce, viene ricordato
  per quel testo esatto e solo per la sessione. Una modifica fuori dal progetto o
  alle impostazioni di Editora stesso viene chiesta ogni volta. Rifiuta, o **Esc**,
  nega questa volta; un rifiuto non viene mai ricordato, a meno che tu non scelga la risposta
  "mai" dell'agente stesso.
- Tab raggiunge le risposte della scheda; **↑** e **↓** si spostano tra di esse, **Enter**
  risponde ed **Esc** nega. Da qualsiasi punto, **Agente: Consenti**
  (`agent.permission.allow`), **Agente: Consenti per questa sessione**
  (`agent.permission.allowAlways`) e **Agente: Rifiuta**
  (`agent.permission.reject`) le rispondono; "Sempre" si sceglie solo sulla
  scheda. La scheda non prende mai il focus della tastiera, quindi ciò che stai
  scrivendo nell'editor resta lì, e per un attimo dopo la sua comparsa clic, tasti e
  comandi non le rispondono. Una richiesta ancora aperta quando il turno finisce si chiude
  senza risposta. La barra di stato dice quando una è in attesa.
- **Impostazioni → Agente IA → Richieste sempre consentite** elenca ogni risposta "Consenti sempre
  in questo progetto" con il suo progetto; **Rimuovi** (o il menu contestuale della riga) ne ritira una,
  e l'agente chiede di nuovo.
- In una cartella di progetto che non hai reso attendibile, il primo prompt ti chiede di
  rendere prima attendibile la cartella, come fanno i language server e le build: un agente può caricare
  le impostazioni proprie della cartella all'avvio (Claude Code esegue gli hook del suo
  `.claude/settings.json`). Se rifiuti, non si avvia nulla.
- Lavora nel progetto aperto nella sua finestra: quella cartella è dove
  viene eseguito, e le sue letture e scritture di file sono confinate al suo interno. Senza un progetto,
  la cartella è quella del file attivo. Senza nessuno dei due, l'agente riceve una cartella nuova
  e vuota tutta sua, che solo tu puoi aprire e che viene eliminata quando la
  sessione finisce; non si avvia mai nella tua cartella home. Non può mai
  toccare la configurazione di Editora, né i metadati del controllo versione come
  `.git/`, e può leggere ma non scrivere la cartella `.editora/` del progetto
  (i comandi dei suoi language server, le configurazioni di esecuzione condivise e le revisioni).
- Quando il progetto della finestra cambia (per esempio, se i Progetti vengono disattivati),
  la sessione finisce e la finestra strumenti lo dice. Il prompt successivo avvia una nuova sessione
  nella nuova cartella, chiedendo prima se quella cartella non è attendibile.
- In un [file grande senza annullamento](/docs/undo-history#files-without-undo), una
  modifica dell'agente è preceduta da una copia nella cronologia locale, o rifiutata quando non se ne può
  fare una.
- Le risposte compaiono man mano che arrivano. Le immagini remote in una risposta non vengono caricate; al loro posto
  vengono mostrati il testo alternativo e l'URL.
- Ogni prompt avvia un turno, contrassegnato **Tu**, con il file e la riga che l'editor
  ha inviato insieme, indicati sotto.
- Ogni chiamata a uno strumento fatta dall'agente è una scheda di una riga: un'icona per il suo tipo
  (lettura, ricerca, modifica, esecuzione, recupero), il suo titolo e il suo stato, che cambia
  mentre è in corso, finendo con ✓ o ✗ e il tempo impiegato. Fai clic sulla scheda, o
  premi Enter o Space su di essa, per aprirla: elenca i file toccati dalla chiamata,
  ognuno con un link al file alla sua riga, e ciò che la chiamata ha restituito. Una chiamata
  fallita si apre da sola. Una chiamata ancora in corso quando il turno finisce viene contrassegnata
  come fermata.
- Ciò che l'agente pensa prima di rispondere (modelli che inviano il loro ragionamento,
  come il reasoner di DeepSeek) è una riga chiusa, *Sto pensando…* mentre arriva
  e *Ha pensato per 4 s* dopo. Aprila per leggerlo.
- La trascrizione segue il testo più recente man mano che arriva. Solo scorrere verso l'alto
  tu stesso (la rotella del mouse, la barra di scorrimento o Page Up) lo interrompe: resta allora
  dove stai leggendo, e **Vai all’ultimo**, tornare alla fine scorrendo o
  inviare un prompt fa di nuovo seguire la fine.
- Una chiamata che cambia file mostra la modifica: l'intestazione della sua scheda dice quante
  righe ha aggiunto e rimosso e, per l'Agente di Editora, gli errori e gli
  avvisi che il language server segnala poi in quei file (*Nessun problema*,
  *2 errori*). Apri la scheda per vedere le prime righe modificate di ogni file.
- Un turno che ha cambiato file finisce con una barra: quanti file, le righe aggiunte
  e rimosse, un link a ogni file, **Rivedi** (i file prima del turno
  rispetto a ora, in una scheda di diff) e **Annulla** (li riporta indietro, dopo aver chiesto).
- Sopra il prompt, dei chip mostrano cosa viene inviato insieme. Il primo nomina il file e
  la riga (o le righe selezionate) che l'editor invia come contesto; la sua × esclude il
  contesto solo dal prompt successivo. **@ Aggiungi contesto**, o digitare `@`, apre
  un elenco per allegare altro: la selezione, i problemi del file attivo o di
  tutti i file aperti, le modifiche Git rispetto a `HEAD`, e file e
  simboli del progetto dall'[indice del progetto](/docs/code-navigation#go-to-symbol-in-project). Up e Down si spostano nell'elenco,
  Enter o Tab allega, Esc lo chiude. Un file o un simbolo viene inviato come link
  che l'agente legge; la selezione, i problemi e le modifiche Git vengono inviati come testo.
- **📎 Allega file** aggiunge al prompt file da qualsiasi punto del disco; puoi
  anche trascinare file sulla finestra strumenti, o incollarli (o uno screenshot) nel
  prompt. Un'immagine compare come miniatura sopra il prompt (fai clic per vederla per intero, × la toglie); ogni altro file come chip. Un file di testo va con il prompt come testo
  (fino a 256 KB); un'immagine (PNG, JPEG, GIF, WebP, fino a 5 MB) va come immagine
  a un agente che legge le immagini, come Claude Code. Un file troppo
  grande, non di testo, o un'immagine per un agente che non legge immagini (i
  modelli DeepSeek dell'Agente di Editora non le leggono) non viene inviato, e la trascrizione
  lo dice. Uno screenshot incollato viene salvato in un file temporaneo privato, eliminato
  quando Editora si chiude.
- Digitare `/` all'inizio del prompt elenca i comandi: `/new`, `/model`,
  `/mode`, `/agent`, `/history`, `/review`, `/undo`, `/copy`, e i comandi
  offerti dall'agente (un comando proprio dell'agente viene scritto per esteso perché tu lo invii).
- Up all'inizio del prompt riporta i prompt che hai inviato in questa chat
  (anche quelli di una chat riaperta); Down alla sua fine va di nuovo avanti, fino a ciò che stavi
  scrivendo.
- Ferma un turno (Esc, **Ferma** o **Agente: Ferma**) e il suo prompt torna nel
  compositore, con ciò che era allegato, così puoi cambiarlo e inviarlo di nuovo.
  Non sostituisce qualcosa che hai iniziato a scrivere. Un prompt che non si è potuto
  inviare (la cartella non è attendibile, o l'agente è spento) torna allo stesso
  modo.
- Il prompt segue i tasti di modifica della tua mappatura, come gli altri prompt: con la
  mappatura Emacs, C-a, C-e, C-f, C-b, M-f, M-b, C-d, C-k, M-d, C-y e gli altri.
  C-n e C-p si spostano nell'elenco di @ e / e scorrono i prompt che hai inviato, come fanno Down
  e Up; C-g chiude l'elenco; C-y incolla file o un'immagine come fa Ctrl+V.
- Un prompt inviato mentre un turno è in corso attende come chip **Prossimo:** e viene inviato quando
  il turno finisce; la sua × lo scarta. Inviane altri e ognuno attende con un chip
  proprio: partono un turno alla volta, nell'ordine in cui li hai inviati.
- Backspace in un prompt vuoto toglie l'ultimo chip allegato. Tab raggiunge
  ogni pulsante del compositore (le × dei chip, **@ Aggiungi contesto**, **📎 Allega
  file**) e, nella trascrizione, il **Copia** di una risposta e l'**Inserisci** e il **Nuova
  scheda** di un blocco di codice, che compaiono quando la tastiera è su di essi.
- In una finestra strumenti agganciata stretta, il modello e ciò che la sessione ha usato passano su una riga
  propria sotto i pulsanti.
- L'intestazione mostra il titolo della sessione (il suo primo prompt). Sotto il prompt
  ci sono la modalità, il modello, ciò che la sessione ha usato e speso, e una barra di
  quanto è pieno il contesto del modello (ambra oltre il 70%, rossa oltre il 90%).
- Un blocco di codice in una risposta ha **Inserisci** (mette il codice al cursore dell'editor
  attivo, sostituendo la selezione, come una modifica annullabile) e **Nuova
  scheda** (lo apre in una nuova scheda non salvata, evidenziato per il suo linguaggio) accanto
  al suo pulsante Copia.
- Mentre un turno è in corso, la barra di stato dice cosa sta facendo l'agente (*Agente:
  Read Foo.java*); diventa ambra mentre l'agente attende la tua risposta.
  Fai clic per mostrare la finestra strumenti.
- All'agente si può chiedere dal punto in cui si trova il problema: **Correggi con l’Agente IA** su una
  riga della finestra Problemi, **Agente: Correggi il problema al cursore**
  (`agent.fixProblemAtCaret`) nell'editor, e **Chiedi all’Agente IA di questo
  errore** su un test fallito in Risultati dei test (invia l'errore e lo
  stack trace). La finestra strumenti si apre, e il prompt viene inviato, o attende il
  turno in corso. Il **Correggi con l’agente** di un commento di revisione attende allo stesso modo.
- Quando è ancora vuoto, la finestra strumenti propone modi per iniziare con il file attivo
  e il progetto (spiegare il file, correggerne i problemi, rivedere le tue modifiche
  non registrate). Quando l'Agente di Editora non ha una chiave API, propone invece **Configura**,
  che apre la sua pagina delle Impostazioni.
- Un turno che fallisce finisce con l'errore e **Riprova**, che invia di nuovo lo stesso
  prompt e gli stessi allegati.
- Punta un prompt o una risposta (o raggiungilo con Tab) per mostrare la riga sotto di esso: quando è
  stato inviato (punta l'ora per la data completa), **Copia**, e **Modifica nella casella del
  prompt** su un prompt (mette il suo testo nel prompt, dopo ciò che hai scritto, per
  modificarlo e inviarlo di nuovo) o **Apri in una nuova scheda** su una risposta (il suo
  Markdown in una nuova scheda non salvata). Un messaggio inviato oggi mostra solo l'ora; uno
  più vecchio mostra anche la data, e una chat che il suo agente ha riprodotto non mostra
  orari. Puoi anche fare clic destro su una risposta o un prompt e scegliere **Copia**. Una
  risposta viene copiata come Markdown. **Agente: Copia ultima risposta**
  (`agent.copyLastAnswer`) copia l'ultima risposta da tastiera.
- La trascrizione ha dei limiti: una voce contiene fino a 200.000 caratteri (un risultato
  di strumento più lungo mantiene l'inizio e dice quanto è stato tagliato), e l'intera
  trascrizione fino a 1.000.000 di caratteri o 2.000 voci, eliminando prima le più
  vecchie.

### Claude Code CLI

**Claude Code CLI (il tuo piano Claude)** guida direttamente il programma ufficiale `claude`,
senza adattatori da installare. Le chat usano il piano Claude con cui `claude` ha
effettuato l'accesso (Pro, Max o un posto Team o Enterprise), come fa Claude Code
in un terminale.

- Installa Claude Code da [claude.com/claude-code](https://claude.com/claude-code)
  ed effettua l'accesso una volta in un terminale con `claude auth login`. Editora non legge mai
  le credenziali di Claude Code; avvia `claude` e lascia che effettui l'accesso da solo.
- Perché una chat venga addebitata al tuo piano, Editora avvia `claude` senza alcuna
  variabile d'ambiente `ANTHROPIC_` (una chiave API, un token o un altro endpoint
  che potresti aver impostato per altri strumenti).
- Un comando vuoto trova `claude` nel `PATH` e dove lo mettono i suoi installer
  (`~/.local/bin`, `~/.claude/local`, Homebrew, la cartella globale di npm, su
  Windows `claude.exe` o il `claude.cmd` di npm), così lo trova anche un Editora avviato dal
  Dock o dal menu Start. Imposta il comando della scheda su un percorso per usarne
  un altro; le parole dopo il programma gli vengono passate.
- Se `claude` manca o non ha effettuato l'accesso, la chat lo dice e indica cosa fare.
  La riga dell'agente di [Doctor](/docs/doctor) trova `claude` allo stesso modo e dice
  se ha effettuato l'accesso.
- Le immagini che alleghi a un messaggio (PNG, JPEG, GIF o WebP) vengono inviate a Claude
  Code come immagini; un altro tipo di immagine viene indicato con il suo percorso.
- Claude Code esegue i propri strumenti (leggere e modificare file, eseguire comandi,
  cercare) e gli strumenti di Editora come server MCP, come sopra. Finché ha gli
  strumenti di Editora, alcune righe aggiunte al suo prompt di sistema gli chiedono di preferirli
  dove funzionano meglio dei suoi: la diagnostica dopo una modifica, definizioni e
  riferimenti invece di cercare nel testo, l'ultima esecuzione dei test, la cronologia
  locale. Può comunque usare i suoi. **Impostazioni → Agente IA → Chiedi all’agente di
  preferire gli strumenti di Editora** disattiva questa funzione; agli altri agenti non viene
  chiesto. L'elenco **Modalità**
  è quello di Claude Code: **Chiedi** chiede prima di ogni modifica e comando, **Modifica**
  cambia i file senza chiedere ma chiede prima dei comandi, **Piano** si limita a guardare;
  approvare un piano passa a Chiedi. **Auto** è la modalità Auto di Claude Code Desktop:
  Claude Code prende da solo le decisioni sui permessi, valutando il rischio di ogni
  azione. Dove il tuo piano o il modello scelto non ha Auto, Claude
  Code resta in un'altra modalità o vi ripiega, e l'elenco Modalità mostra quella
  in cui gira. L'elenco **Modello** è quello che Claude Code offre al tuo piano.
- Ogni permesso che Claude Code chiede è la solita scheda dei permessi, con il
  diff di una modifica e il suo menu dell'ambito; nulla viene scritto nelle tue impostazioni di
  Claude Code. Dove la scheda non ha un menu dell'ambito, **Consenti per questa chat** mantiene
  la regola di Claude Code stesso solo per questa chat, e il pulsante nomina le regole
  che mantiene (per esempio **Consenti per questa chat: Bash(git log:\*)**); vengono mantenute solo le regole
  che consentono uno strumento, mai una cartella aggiunta o un cambio di modalità.
- Claude Code scrive i file da sé invece che tramite i buffer di Editora. Prima
  che modifichi un file, in qualsiasi modalità, Editora ne conserva una copia nella
  [cronologia locale](/docs/local-history) e aggiunge il file alle modifiche del
  turno, così [Rivedi](#reviewing-what-an-agent-changed) e l'annullamento del turno lo vedono. La
  modifica viene rifiutata se quella copia non si può fare, se il buffer del file ha
  modifiche non salvate (salvale o annullale prima), o se il file è la
  configurazione di Editora, metadati del controllo versione o la cartella `.editora` di un progetto.
  Un comando eseguito da Claude Code può comunque modificare file senza copia. Quando
  Claude Code ha modificato un file aperto senza modifiche non salvate, la sua scheda
  mostra subito il nuovo testo.
- **Ferma** interrompe Claude Code; se non si ferma entro pochi secondi viene
  terminato, e il messaggio successivo riprende la chat. Riaprire una chat da
  **Chat** riprende la sessione di Claude Code e mostra la chat com'era.
  Editora conserva ciò che ogni chat mostrava (i tuoi prompt, con gli allegati nominati
  ma non copiati, le risposte e le schede degli strumenti) nella tua cartella di
  configurazione, leggibile solo da te; vengono conservate le 40 chat più recenti, ed **Elimina…**
  rimuove la copia di una chat.

### Agente di Editora

L'**Agente di Editora** è l'agente proprio di Editora. Gira dentro l'editor, senza
nulla da installare, e parla con un provider di modelli che scegli sulla sua scheda in
**Impostazioni → Agente IA**, con chiave e modello propri, separati dalle Azioni IA.
Ogni provider conserva la propria chiave, quindi cambiare provider non invia mai la chiave di un
provider a un altro:

| Provider | Endpoint | Chiave |
| --- | --- | --- |
| DeepSeek (predefinito) | `https://api.deepseek.com/chat/completions` | necessaria |
| OpenRouter | `https://openrouter.ai/api/v1/chat/completions` | necessaria |
| LM Studio / Bionic | `http://127.0.0.1:1234/v1/chat/completions` | facoltativa |
| Personalizzato | qualsiasi URL chat-completions compatibile con OpenAI; un URL di server o una base `/v1` viene completato | facoltativa |

- Ogni prompt porta con sé una breve descrizione di ciò che stai guardando: il
  file attivo, la riga del cursore e il metodo o la classe che la contiene, la
  selezione, i file aperti e il punto in cui si è fermato un debugger in pausa. Così "cosa fa
  questo?" funziona senza incollare codice. **Includi il contesto dell'editor nei prompt**
  disattiva anche questo.
- **Esplora il progetto come faresti tu nell'editor:** la **struttura** di un file,
  il sorgente di un simbolo (**read_symbol**), **definizione**,
  **riferimenti** e **hover** dal language server, **simboli
  dell'area di lavoro**, e per il resto **read_file**, **search**, **list_files**,
  **diagnostics** e **git status**. Ogni chiamata è una riga nella finestra strumenti.
- **Modifica il codice** con **edit_file** (testo esatto, sostituito una volta a meno che non
  chieda ogni occorrenza), **write_file** (un file nuovo, o uno corto per
  intero) e **rename_symbol** (la rinomina del language server, tra più file;
  **LSP: Annulla l’ultimo refactoring** la annulla). Le sue modifiche seguono le regole sopra per
  ogni agente: un file aperto riceve una modifica annullabile e non salvata, un file non
  aperto viene scritto dopo una copia nella cronologia locale, e nulla che non abbia letto viene
  sovrascritto. Dopo ogni modifica riceve gli **errori e avvisi del
  language server** per il file, così corregge ciò che ha rotto senza una build.
- **Agisce sull'editor:** **show_file** porta un file in primo piano a una riga,
  per mostrarti di cosa sta parlando; **list_commands** e **run_command**
  trovano ed eseguono i comandi di Editora (build, esecuzione, test, formattazione, una finestra
  strumenti), come faresti dalla palette; **open_project** apre una cartella come
  progetto in una finestra propria, lasciando questa chat dov'è. Eseguire un
  comando o aprire un progetto chiede sempre prima, in ogni modalità, con **Consenti
  per questa chat** per quel comando; la modalità Piano non li offre. Non
  esegue mai comandi che chiuderebbero la chat (uscire, riavviare, chiudere o cambiare il
  progetto), che guidano l'Agente IA o gli interruttori IA, o che cambiano un'impostazione di plugin,
  di attendibilità o di sicurezza.
- **Esegue e testa:** **run_tests** esegue il test a una riga, un'intera classe di test
  o tutti i test del progetto con l'esecutore di test di Editora, così l'esecuzione
  compare nella finestra **Risultati dei test**, e riceve ogni errore con il suo
  messaggio, lo stack trace e la posizione; **test_results** legge l'ultima esecuzione, tua
  o sua. **run_shell** esegue una riga di comando (una build, uno script, `git`) nella
  cartella del progetto e riceve il codice di uscita e l'output; un output lungo mantiene
  l'inizio e la fine. Entrambi chiedono prima, in ogni modalità, e la modalità Piano non li
  offre. **Consenti per questa sessione** o **Consenti sempre in questo progetto** su un
  comando copre solo lo stesso programma e sottocomando (consentire `git status`
  non consente `git push`). Un comando la cui seconda parola non è un semplice
  sottocomando (un flag, come in `git --no-pager log`, o un percorso), uno che avvia una
  shell, un interprete, un altro comando o un'altra macchina (`bash`, `sh`,
  `python`, `node`, `env`, `xargs`, `sudo`, `ssh` e simili), uno il cui
  sottocomando esegue ciò che lo segue (`npm exec`, `uv run`, `docker run`) o prepara
  ciò che verrà eseguito dopo (`git config`), e uno che concatena, usa pipe o reindirizza
  vengono consentiti solo per quel testo esatto, e solo per la sessione.
  Prima che uno dei due venga eseguito, i file modificati dall'agente vengono salvati, così l'esecuzione vede le sue
  modifiche. **Ferma** termina un comando in corso (e ciò che ha avviato) o un'esecuzione di test.
  In un progetto SSH, WSL o in un container, run_shell viene eseguito su quell'host,
  distribuzione o container (quando l'esecuzione di comandi lì è attivata e
  consentita), e Ferma termina il comando anche lì.
- **Fa il debug del test che fallisce:** **debug_test** esegue un test (o la sua classe)
  nel debugger di Editora con i breakpoint che sceglie, e riceve
  dove il test si è fermato: lo stack delle chiamate e le variabili del frame in pausa.
  Da lì **evaluate** valuta un'espressione in quel frame, **debug_step**
  (continua, salta, entra, esci), **debug_state** e **debug_stop**. La
  sessione è quella della finestra Debug, quindi puoi osservarla o prenderne il controllo, e
  i breakpoint che ha impostato restano nel margine. Avviare un'esecuzione di debug e
  valutare (che può eseguire codice) chiedono prima; **Consenti per questa chat** su una
  valutazione copre solo quella stessa espressione. La modalità Piano legge solo lo stato.
  **breakpoints** elenca, imposta e rimuove i tuoi breakpoint, così può lasciarne uno
  per te o togliere i propri. In una sessione dell'[ADE](/docs/ade#the-agent-debugs-a-test)
  senza una finestra IDE sulla sua cartella, il test lo esegue invece il debugger
  della cartella stessa.
- **Conosce un progetto Spring Boot:** **spring_mappings** trova il gestore di
  un URL, **spring_beans** mostra come sono collegati i bean (e un'iniezione a cui nessun
  bean risponde), e **spring_live** legge le mappature, i bean o
  l'ambiente dell'app in esecuzione. Tutti e tre si limitano a leggere; vedi
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live).
- **Risponde nell'editor, non solo nella chat:** **add_review_comment**
  lascia un commento su delle righe, nel margine e nella finestra Commenti di revisione, perché tu
  risponda e lo risolva come qualsiasi commento di revisione (può anche elencare thread, rispondervi e
  risolverli); **propose_edit** mostra una modifica come diff da accettare
  o rifiutare, e nulla cambia se non accetti; **show_on_map** ti guida
  tra i punti di cui parla la sua risposta sulla Mappa del progetto, una scheda per tappa
  con la sua nota accanto, da percorrere con la barra del percorso (un percorso non salvato e di sola lettura:
  nel progetto non viene scritto nulla). Nessuno di questi cambia un file
  da solo, quindi la modalità Piano li mantiene.
- **Modalità**, nell'elenco delle modalità della finestra strumenti: **Modifica** (la predefinita) cambia i file
  senza chiedere; **Chiedi** chiede prima di ogni modifica, con **Consenti per questa
  chat** per smettere di chiedere; **Piano** si limita a guardare e descrive le modifiche.
- Le ricerche nel language server aprono il file in una **scheda in background**, mai in quella
  attiva, e quelle schede si chiudono quando il turno finisce (una scheda che hai modificato o
  in cui sei passato nel frattempo resta). Ogni percorso resta dentro la cartella del progetto,
  e le letture dei file vedono il tuo testo non salvato.
- Un turno si ferma dopo 40 richieste al modello, quando la stessa chiamata a uno strumento fallisce tre
  volte, o quando fa esattamente la stessa chiamata cinque volte (dalla terza gli viene
  detto che ha già quella risposta), e lo dice; il tuo messaggio successivo lo fa
  continuare.
- **I segreti restano sul tuo computer.** Prima che qualsiasi cosa vada al modello, ogni
  risultato di strumento (un file letto, l'output di un comando, i risultati di ricerca), il contesto
  dell'editor e i file allegati vengono analizzati, e i segreti al loro interno vengono sostituiti da
  `[REDACTED:<kind>]`: chiavi e token noti (cloud, GitHub, GitLab, provider
  di IA, Slack, Stripe, Google, JWT), chiavi private (blocchi interi, e la
  parte che ne mostra un intervallo di righe, l'output tagliato di un comando lungo o un risultato di ricerca),
  password negli
  URL, valori assegnati a nomi come `password`, `token` o `api_key` in
  file di configurazione e `.env` (non segnaposto come `${API_KEY}` o
  `changeme`), le chiavi API di Editora stesso, e i valori delle tue variabili
  d'ambiente i cui nomi indicano un segreto. All'agente viene detto che dei valori sono stati nascosti, e una
  scrittura che rimetterebbe un segnaposto in un file viene rifiutata, così un vero
  segreto non viene mai sovrascritto con esso. Ciò che scrivi tu viene inviato così come l'hai
  scritto. Le righe degli strumenti nella finestra strumenti mostrano ciò che ha visto il modello.
- **Supera i momenti difficili del provider.** Un limite di frequenza, un server sovraccarico
  o in errore o una connessione caduta vengono ritentati fino ad altre tre
  volte, attendendo 1, 2 e poi 4 secondi (o quanto chiede il provider, al massimo
  30), mostrati come un pensiero; mai dopo che una parte della risposta è stata mostrata. Quando
  la chat non entra più nel contesto del modello, viene compattata (vedi
  sotto) e il passo viene inviato di nuovo; quando un solo turno lungo lo riempie da solo, vengono
  eliminati anche i risultati di strumento più vecchi di quel turno (gli ultimi vengono mantenuti interi). Un turno
  che fallisce dopo che i suoi strumenti sono stati eseguiti resta nella chat, con una nota dell'errore,
  così il prompt successivo sa cosa ha cambiato. Una risposta troncata al limite di lunghezza del modello
  riprende da dove si era fermata (al massimo due volte), e a una che ha solo pensato senza dire
  nulla viene chiesta una volta la sua risposta.
- L'`AGENTS.md` e il `CLAUDE.md` del progetto vengono dati al modello come
  istruzioni del progetto.
- L'intestazione della finestra strumenti mostra cosa la chat ha usato e speso finora, per esempio
  *$0.0031 · 12k / 128k token*. Il costo usa la cifra del provider quando
  la fornisce (OpenRouter), altrimenti il suo prezzo di listino; un modello senza prezzo noto
  mostra solo i token.
- **Tetto di spesa per chat** (predefinito $0.50; 0 per nessuno): una volta che una chat l'ha speso,
  l'agente si ferma e lo dice invece di inviare il prompt successivo. Avvia una nuova
  chat, o alza il tetto.
- L'elenco dei modelli nell'intestazione della finestra strumenti cambia il modello per il resto della
  chat. Un'impostazione cambiata nelle Impostazioni vale dalla chat successiva.
- **Le chat vengono conservate tra un avvio e l'altro.** Riaprine una dall'elenco della cronologia (**Agente:
  Riprendi sessione**, o `/history`) e i suoi prompt, le risposte e le righe degli strumenti tornano,
  e il modello ha di nuovo l'intera chat. Nulla viene rieseguito: una chiamata a uno strumento
  interrotta (Editora si è chiuso o è andato in crash mentre era in corso) compare come fallita,
  e all'agente viene detto che potrebbe aver avuto effetto o no. Vengono conservate le 40
  chat più recenti, nella cartella `agent-chats` della
  [cartella di configurazione](/docs/configuration#config-directory), leggibili solo da te (su macOS e Linux la
  cartella e ogni file sono solo tuoi dal momento in cui vengono creati). Una chat
  che elimini resta eliminata, anche quando il suo turno era ancora in corso.
- **Le chat lunghe vengono compattate.** Quando una richiesta ha usato tre quarti del
  contesto del modello, il corpo dei vecchi risultati degli strumenti viene eliminato (l'agente
  rilegge ciò che gli serve) e, se non basta, l'agente riassume
  i turni più vecchi e prosegue dal riassunto. Gli ultimi due turni vengono sempre
  mantenuti interi. **/compact** lo fa subito.
- La chiave viene conservata come le chiavi delle Azioni IA, come descritto in
  [Dove sono conservate le chiavi API](#where-api-keys-are-kept), e viene rifiutata su
  `http` semplice verso qualsiasi destinazione che non sia questo computer.

### Chat

La colonna **Chat** a sinistra della finestra strumenti Agente IA elenca le chat di questo progetto,
dalla più recente, con quando è stata usata l'ultima volta e quale agente l'ha eseguita; quella
aperta è contrassegnata. Fai clic su una (o selezionala e premi Enter) per riaprirla, con
la sua trascrizione quando l'agente la riproduce (l'Agente di Editora lo fa). Scrivi in
**Cerca chat** per filtrare per parole nei titoli. Fai clic destro su una chat (o premi
F2 o Delete) per **Rinomina…** o **Elimina…**; eliminare una chat dell'Agente di Editora
elimina anche la sua copia salvata, quindi non si può più riaprire. **Tutte le chat…**, sotto un
elenco vuoto, apre il selettore con le chat di ogni progetto (**Agente: Riprendi
sessione**).

La colonna compare da sola quando la finestra strumenti è larga, come nel
[layout agente](#agent-layout); il pulsante con l'orologio nell'intestazione della finestra strumenti (o
**Agente: Mostra o nascondi l’elenco delle chat**) la mostra o la nasconde, e quella scelta poi resta.
Vengono conservate le 40 chat più recenti. La barra laterale delle sessioni della finestra
[ADE](/docs/ade) è lo stesso elenco: una chat aggiunta, rinominata o eliminata in una delle due
compare in entrambe.

**Agente: Chat successiva** e **Agente: Chat precedente** (`Ctrl+Shift+]` e
`Ctrl+Shift+[`, `Cmd` su Mac; `Ctrl+Alt+Shift+]` e `[` nella mappatura Sublime
su Linux e Windows, dove i tasti più corti comprimono il codice) aprono la chat sotto o sopra
nell'elenco, che la colonna sia visibile o no. Una chat in un worktree porta la sua finestra
in primo piano, e il passo successivo prosegue da lì.

### Chat in worktree propri

**Agente: Nuova chat in un worktree…** (anche **Nuova chat in un worktree…** nella colonna
Chat) avvia una chat che lavora separata dai tuoi file: chiede cosa deve fare
l'agente, crea per lui un worktree Git accanto al repository
(`<repo>-agent-<task>`, su un nuovo ramo `agent/<task>` dal ramo su cui
sei; quando un ramo con quel nome è rimasto da una chat precedente, viene preso il nome
libero successivo, `agent/<task>-2` e così via), lo apre in una finestra propria nel [layout agente](#agent-layout) e
vi invia il compito come primo prompt. Avviane quante vuoi; ognuna lavora
per conto suo mentre continui a lavorare, e nessuna tocca i file delle altre o
i tuoi. Un progetto che hai reso attendibile rende attendibili anche i suoi worktree.

**Agente: Passa a un worktree…** fa lo stesso per una chat già avviata,
quando si rivela più grande di quanto pensavi. Crea il worktree dal
ramo su cui sei, con il nome del titolo della chat, sposta lì le tue modifiche non registrate
(anche i file nuovi; lasciano questa cartella), e la stessa chat continua nella
finestra del worktree, con tutta la sua cronologia. Questa finestra inizia una nuova chat.
Funziona per le chat dell'Agente di Editora, tra un turno e l'altro, con ogni file aperto salvato.

Anche la colonna Chat della finestra principale elenca queste chat, ognuna con il suo ramo e
se il suo agente è **al lavoro** o **ti aspetta** (per una domanda che ha fatto).
Fare clic su una porta la sua finestra in primo piano (o la apre, riaprendo la chat). Il
menu di una chat in un worktree aggiunge:

- **Unisci in \<branch\>**: fa il commit di tutto ciò che la chat ha cambiato nel suo worktree
  (con il titolo della chat come messaggio, eseguendo i tuoi hook di commit) e unisce
  il suo ramo nel ramo su cui sei, come fa **Git: Unisci nel ramo corrente…**, dopo
  avertelo chiesto. Non mentre il suo agente è ancora al lavoro, e non mentre dei file nella
  finestra del suo worktree non sono salvati (il commit prende ciò che è su disco): salvali
  prima.
- **Rimuovi worktree…**: chiude la sua finestra (chiedendo del lavoro non salvato) e
  rimuove il worktree, chiedendo prima, come fa **Git: Gestisci alberi di lavoro…**. Il ramo
  resta.

Quando l'agente di una finestra che non stai usando ti chiede qualcosa o finisce
il suo turno, Editora invia una notifica del desktop con il nome della cartella della finestra, così
puoi lasciare le chat in esecuzione e tornare quando una ha bisogno di te. Disattivala con
**Impostazioni → IA → Avvisami quando una chat in un’altra finestra ha bisogno di me**.

### Layout agente

**Vista: Layout agente** (in IA → Chat, `Ctrl+Shift+H`, `Cmd+Shift+H` su Mac)
dà alla chat dell'Agente IA l'intera finestra, per quando deleghi un compito invece
di scrivere il codice tu stesso. Nulla si riavvia: la stessa finestra, gli stessi buffer, language
server e chat. La barra degli strumenti e le strisce delle finestre strumenti si nascondono; la barra dei menu,
le schede e la barra di stato restano, e la barra di stato inizia con la riga propria della chat:
la sua modalità, quanto è pieno il suo contesto e ciò che ha usato.

La chat è un'unica colonna centrata: il suo titolo in alto, la conversazione e il
prompt con la modalità e il modello sotto. I passi che si limitano a guardare (leggere un
file, una ricerca) si ripiegano in un'unica riga discreta che puoi aprire. Una modifica fatta dall'agente
compare aperta, con le sue prime righe modificate e **Apri il diff accanto alla chat**; si
richiude quando inizia il tuo prompt successivo. **Agente: Mostra ogni passo** apre
ogni riga discreta, output di strumento e pensiero della chat, per quando vuoi vedere
esattamente cosa ha fatto l'agente; eseguilo di nuovo per riportare ognuno com'era.

Accanto all'elenco Chat, i link di **Area di lavoro** aprono le finestre Progetto, Commit, Terminale,
Risultati dei test, Problemi e Debug accanto alla chat, ognuna con ciò che
contiene ora (i file modificati, l'ultima esecuzione dei test, i problemi). Quando l'agente
ti mostra un file, o ne apri uno da una riga di strumento o da **Rivedi**, l'editor
compare accanto alla chat; il layout resta attivo. **Agente: Vai alla chat**
(`Ctrl+Shift+J`), il pulsante in cima alla chat, o un clic sulla riga della chat nella barra
di stato chiude ciò che sta accanto alla chat e le restituisce la finestra.
Esegui di nuovo **Vista: Layout agente** per uscire dal layout. Ogni finestra lo ricorda
con il suo progetto; le modalità Zen ed Expert lo terminano, e lui termina loro.

`Ctrl+Shift+N` o `Ctrl+Shift+U` (`Ctrl+Alt+J` nella mappatura dei tasti IntelliJ IDEA)
avvia una nuova chat e `Ctrl+Shift+.` mostra o nasconde l'elenco
Chat (`⇧⌘U` e `⇧⌘.` su Mac). Da un terminale, `editora --agent .` apre un progetto
in questo modo, e `--prompt "…"` e `--resume` inviano un primo prompt o riaprono
l'ultima chat del progetto (vedi [Riga di comando](/docs/cli#flags)).

### Aggiungere codice al prompt

Tre comandi mettono del codice nel prompt che stai scrivendo, senza inviarlo, così
puoi aggiungere la tua domanda sotto:

- **Agente: Aggiungi la selezione al prompt**: le righe selezionate, o la riga del cursore,
  con il percorso del file e i numeri di riga.
- **Aggiungi il thread di revisione al prompt dell’agente**: il [thread di revisione](/docs/code-review)
  al cursore, i suoi commenti e le sue righe come sono ora.
- **Diff: Aggiungi la modifica al prompt dell’agente**: la modifica al cursore di un diff (spostalo
  con la modifica successiva e precedente del diff), come hunk unificato.

Ognuno apre la finestra strumenti Agente IA e aggiunge un blocco dopo ciò che hai già
scritto. Per far correggere subito un thread all'agente, usa invece **Correggi il thread di
revisione con l’agente**.

### Rivedere cosa ha modificato un agente

Ogni turno dell'Agente IA (un prompt e la sua risposta) conserva i file che ha scritto come
erano prima della sua prima scrittura. Le modifiche di un client [MCP](/docs/mcp) vengono conservate allo
stesso modo; non hanno turni, quindi contano come un unico turno finché non passano due minuti
senza modifiche. Viene seguito anche Claude Code in un terminale quando il suo plugin per Editora
è installato: prima che scriva un file, l'hook del plugin avvisa Editora,
che conserva il file com'era, e ogni turno di Claude Code diventa un turno qui. Quando un turno ha modificato dei file, la barra di stato dice quanti, e
un turno dell'Agente IA finisce con una barra i cui **Rivedi** e **Annulla** fanno ciò che fanno i due
comandi qui sotto per quel turno. Quando Editora non conserva più quel turno (ne
conserva gli ultimi 20, meno per file molto grandi), i pulsanti della sua barra lo dicono.

- **Nell'editor**, ogni riga cambiata da un agente che non hai rivisto
  ha un segno ambra nel margine, accanto alla barra Git (un cuneo dove ha
  rimosso righe), e nella minimappa. I segni confrontano il file con il testo
  che hai rivisto per ultimo, quindi restano corretti mentre scrivi. Fai clic su un segno, o usa
  **Agente: Mostra modifica** (`agent.peekChange`), per una scheda che mostra cosa ha
  sostituito la modifica, con **Tieni** (il segno sparisce, il testo resta) e **Annulla**
  (le vecchie righe tornano come un'unica modifica, che Modifica → Annulla ritira).
  **Agente: Modifica successiva** e **Agente: Modifica precedente** si spostano tra di esse;
  **Agente: Tieni modifica**, **Agente: Annulla modifica**, **Agente: Tieni tutte le modifiche
  del file** e **Agente: Annulla tutte le modifiche del file** agiscono al cursore o sull'intero
  file. Le tue modifiche dentro una modifica dell'agente contano come parte di essa finché
  non la tieni. Premuti subito dopo aver scritto, prima che i segni si siano aggiornati, Tieni
  e Annulla non fanno nulla e ti chiedono di riprovare tra un attimo; in un file
  ristretto, Annulla su una modifica che esce dalla regione ti chiede di allargarla
  prima. Per un file creato dall'agente, Annulla tutte mostra il file nell'albero
  Progetto per eliminarlo lì. I segni durano finché non tieni le
  modifiche o chiudi Editora, e coprono gli ultimi 20 turni.
- Fuori dall'editor, un file con modifiche dell'agente da rivedere ha un punto ambra sulla
  sua scheda e un indicatore ambra nell'albero Progetto, aperto o no, e la barra di
  stato conta i file (*2 file con modifiche dell’agente da rivedere*). Fai clic sul
  conteggio, o usa **Agente: Rivedi la modifica successiva** (`agent.reviewNext`), per andare
  alla modifica successiva: nel file attivo, o alla prima del file successivo. La
  barra riepilogativa di un turno ha **Tieni tutto**, che tiene ogni modifica fatta dal turno,
  e **Salva tutto**, che salva i file aperti che il turno ha lasciato non salvati (un file
  che un agente ha scritto mentre era chiuso è già su disco). Puoi anche chiedere
  all'Agente di Editora di salvare: il suo strumento **save_file** salva i file che nomini, come
  una modifica (la modalità Chiedi chiede prima, la modalità Piano non salva).
- **Agente: Rivedi le modifiche** apre l'ultimo turno che ha modificato file come un'unica
  scheda di revisione: ogni file prima del turno, rispetto al file ora. Il lato destro
  è il tuo file, quindi puoi ritirare una singola modifica dal lato sinistro, come in qualsiasi
  diff del tuo file.
- **Annulla il turno**, sopra quella revisione (o **Agente: Annulla il turno**), riporta ogni
  file modificato dal turno com'era prima del turno, dopo aver chiesto. Ogni file
  riceve una modifica annullabile, e non viene salvato nulla. Un file creato dal turno
  viene lasciato a te da eliminare. La barra di stato conta i file riportati indietro, escluso quello
  di sola lettura, già com'era o eliminato. Annullare un turno più vecchio
  ritira anche ciò che i turni successivi hanno cambiato negli stessi file; la domanda
  nomina quei turni.
- **Agente: Rivedi le modifiche dall’ultima revisione** mostra solo ciò che gli agenti hanno cambiato
  dopo che hai aperto l'ultima di queste revisioni. Ogni file viene mostrato come lo vedevi
  allora, rispetto al file ora. Un file che non hai mai rivisto viene mostrato da prima della
  prima scrittura dell'agente, e un file senza nulla di nuovo da allora viene escluso. Ogni
  revisione di modifiche di agenti che apri conta come aver visto i suoi file.
- **Il selettore di ambito** sta in cima a queste revisioni: **Ultimo turno**, **Dalla
  revisione**, **Non registrate** e **Ramo**. Scegline uno e la sua revisione si apre al
  posto di quella in cui sei, così la revisione accanto alla chat segue ciò che
  vuoi vedere. **Non registrate** è ogni modifica dall'ultimo commit, file nuovi
  inclusi. **Ramo** è ciò che questo ramo cambia da quando ha lasciato il ramo
  predefinito (quello di origin, altrimenti main, master, trunk o develop), modifiche non registrate
  incluse, come lo mostrerebbe la sua pull request. **Agente: Rivedi le modifiche non
  registrate** e **Agente: Rivedi le modifiche del ramo** aprono queste due dalla
  palette dei comandi.

Gli ultimi 20 turni vengono conservati finché la finestra è aperta, per un totale massimo di
circa 64 MB di testo dei file; oltre, i turni più vecchi vengono eliminati per primi, e un turno
eliminato non si può più rivedere né annullare. Una scrittura che all'agente è stata rifiutata,
o che è fallita, non fa parte del suo turno. Con più di un turno conservato, entrambi i
comandi chiedono prima quale turno, con il più recente in cima.

Prima che un turno modifichi per la prima volta un file aperto, la [Cronologia locale](/docs/local-history)
conserva il file com'era, etichettato con il turno (per esempio *Prima di Turno 3 ·
Claude Code*), così il turno ha un punto di ripristino anche dopo la chiusura della finestra. Un
file scritto mentre non era aperto ha già una riga *Prima di una modifica dell’agente IA*.

Comandi: `tool.agent` (la finestra strumenti), `agent.addSelection`, `agent.copyLastAnswer`, `agent.reviewNext`, `agent.peekChange`, `agent.keepChange`, `agent.undoChange`, `agent.nextChange`, `agent.previousChange`, `agent.keepFile`, `agent.undoFile`, `agent.fixProblemAtCaret`, `agent.permission.allow`, `agent.permission.allowAlways`, `agent.permission.reject`, `agent.reviewChanges`, `agent.reviewSinceLastReview`, `agent.reviewUncommitted`, `agent.reviewBranch`, `agent.revertTurn`, `agent.newSession`,
`agent.resumeSession`, `agent.selectClient`, `agent.selectMode`,
`agent.selectModel`, `agent.stop`. L'IA è controllata da un interruttore generale **Abilita IA**
(spento per impostazione predefinita) in **Impostazioni → IA**.

![La scheda MCP agent: changes (2 files): un pulsante Revert Turn, i due file modificati ognuno con una casella di controllo e 0 of 2 viewed, e un diff affiancato del primo file, prima dell'agente a sinistra e l'albero di lavoro a destra](/screenshots/docs/agent-review-changes.png "Tutto ciò che un agente ha modificato in un turno, file per file.")

## Provider

Scegli un provider nelle Impostazioni:

- **API Anthropic**: la chiave API viene dalla variabile d'ambiente `ANTHROPIC_API_KEY`
  o da un valore impostato nelle Impostazioni; i modelli sono configurabili.
- **Locale (compatibile OpenAI)**: punta ogni funzione IA su **LM Studio**,
  **Ollama** o qualsiasi server compatibile con OpenAI. Ha un suo endpoint, un modello per le azioni
  e un modello per il completamento in linea, e una chiave facoltativa per un server che la richiede.
- **LM Studio / Bionic**: un provider locale separato con un suo endpoint,
  modello per le azioni, modello in linea e token facoltativo. Può anche fornire il modello
  per il preset dell'agente ACP **OpenCode** senza scrivere file di configurazione di OpenCode.
  Per il preset, installa la CLI di OpenCode, seleziona **LM Studio / Bionic** nella
  pagina Azioni IA e compila il suo modello (il preset ne ha bisogno; le Azioni IA
  in sé non devono essere attive). Un modello, un endpoint o un token cambiato vale
  dalla sessione successiva dell'agente.
- **Agente di Editora**: le Azioni IA usano il provider, l'endpoint, il modello e la chiave
  dell'[Agente di Editora](#editora-agent), così una sola chiave DeepSeek o OpenRouter serve
  a entrambi. I campi della pagina Azioni IA mostrano quei valori ma non possono cambiarli;
  cambiali sulla scheda dell'Agente di Editora. Il completamento in linea usa lo stesso
  modello.
- **Codex**: usa l'adattatore `codex-acp` installato dall'utente e un accesso Codex
  esistente per ogni azione IA. Installa entrambi con
  `npm install -g @agentclientprotocol/codex-acp @openai/codex`, poi effettua l'accesso
  con `codex login`. Il semplice `codex` avvia un programma da terminale e non si può usare
  qui. Queste azioni usano
  sessioni separate di solo testo e lasciano intatta la tua chat con l'agente. Codex ha un
  suo campo **Modello** (vuoto usa il predefinito di Codex). Il completamento in linea non è
  disponibile con questo provider, che non richiede chiave API né endpoint.
- **Claude Code CLI**: ogni azione IA passa per il programma ufficiale `claude`,
  con l'accesso fatto tramite `claude auth login`, così usa il tuo piano Claude Pro, Max,
  Team o Enterprise invece di una chiave API. È lo stesso programma usato dal client
  **Claude Code CLI** dell'Agente IA: imposta il suo percorso una volta, in
  **Impostazioni → Agente IA → Claude Code CLI** (vuoto trova `claude` nel tuo
  `PATH` o in `~/.local/bin`). Ogni azione avvia `claude` una volta, in una cartella
  temporanea vuota, con tutti i suoi strumenti e server MCP disattivati: si
  limita a rispondere, ed Editora applica il testo. Gira nella modalità sicura di Claude Code,
  così la tua configurazione resta fuori: nessun file `CLAUDE.md` né memoria automatica
  va con il prompt, e i tuoi hook, i plugin installati e le loro skill,
  i comandi personalizzati, gli agenti e gli stili di output non vengono caricati. Il tuo accesso e
  il modello funzionano come al solito; le impostazioni gestite dalla tua organizzazione (impostazioni di policy)
  si applicano comunque. Un `claude` troppo vecchio per avere la modalità sicura (`claude --help` elenca
  `--safe-mode`) carica la tua configurazione come farebbe in un terminale. Annullare o un
  timeout termina `claude` e ogni programma che ha avviato. **Modello** è facoltativo (`haiku`,
  `sonnet`, `opus` o l'id completo di un modello; vuoto usa il predefinito della CLI). **Verifica
  connessione** controlla che `claude` venga trovato e abbia effettuato l'accesso senza spendere
  nulla, e che il modello sia vuoto, uno degli alias della CLI o un nome di modello
  completo: un alias scritto male come `sonet` diventa rosso invece di un indicatore verde
  le cui azioni fallirebbero tutte. Con Codex o Claude Code CLI
  selezionato, la pagina Azioni IA mostra la nota propria di quel provider sotto
  **Provider** e nasconde le righe di endpoint, chiave API e modello in linea, e le voci
  **Imposta endpoint**, **Imposta la chiave API** e **Imposta modello di completamento** del menu IA sono
  in grigio. Il completamento in linea non è disponibile con questo provider, che non richiede
  chiave API né endpoint.

Quando le Azioni IA sono attive e connesse, il menu contestuale dell'editor ha un
sottomenu **Azioni IA** con ogni azione che lavora sulla selezione o sul
cursore (Spiega, Rivedi, Correggi, Spiega errore, Suggerisci nome, Riscrivi e le altre
modifiche). I buffer `explanation.md`, `review.md` e `error.md` generati mostrano il
provider e il modello della risposta quando il server lo comunica. Una richiesta che fallisce,
o che finisce prima che arrivi del testo, chiude la scheda vuota del risultato che aveva aperto (Spiega,
Rivedi, Spiega errore, la guida alla revisione e Genera test); la barra di stato
dice perché.

Ogni provider ha la sua chiave, il suo endpoint e i suoi modelli **propri**: i campi delle Impostazioni
mostrano solo quelli del provider selezionato, quindi cambiare provider non invia mai
la chiave di un provider al server di un altro. Il ripiego su `ANTHROPIC_API_KEY` vale solo per il provider
Anthropic. Inoltre Editora non allega una chiave a un endpoint `http://` semplice su un'altra
macchina: rifiuta prima di connettersi e ti chiede di usare `https` o un indirizzo
di loopback, così la tua chiave non attraversa mai la rete in chiaro. L'http semplice su
`127.0.0.1` (il solito percorso per l'inferenza locale) non è interessato.

### Dove sono conservate le chiavi API

Una chiave inserita nelle Impostazioni, per qualsiasi provider, viene conservata nel **portachiavi
di sistema**: il Portachiavi di macOS, la Gestione credenziali di Windows o il Secret
Service su Linux (GNOME Keyring o KWallet, tramite libsecret). Una chiave trovata in
`settings.json` quando un portachiavi è disponibile passa nel portachiavi all'avvio;
lascia il file solo dopo che il portachiavi l'ha salvata e ha restituito lo
stesso testo. La nota sotto **Chiave API** nella pagina Azioni IA
dice dove si trovano le chiavi.

Dove nessun portachiavi risponde (libsecret non è installato, o nessun Secret Service
è in esecuzione, come su una macchina senza interfaccia grafica o in una sessione SSH), le chiavi vengono salvate in un
file cifrato a parte, `keys/secrets.enc` nella tua
[cartella di configurazione](/docs/configuration) (`~/.editora/keys/secrets.enc`), mai in
`settings.json`. È cifrato con AES-256-GCM con una chiave casuale che Editora
genera accanto, `keys/secrets.key`; dove il file system ha i permessi,
la cartella ed entrambi i file sono leggibili solo da te. La nota lo dice. Lo stesso
succede quando il portachiavi che contiene le tue chiavi non risponde all'avvio (una
chiave inserita in quella sessione va nel file, e passa nel portachiavi quando questo
risponde di nuovo) e quando il portachiavi rifiuta una chiave.

Una chiave che una versione più vecchia di Editora ha lasciato in `settings.json`, o in una sua copia di sicurezza,
viene spostata nel portachiavi o nel file cifrato all'avvio successivo e
cancellata dal file. Se `secrets.enc` non si può decifrare, la nota lo dice ed
Editora lo legge come se non contenesse chiavi; salvare una chiave sposta allora il vecchio file da parte
invece di sovrascriverlo. Il file protegge le chiavi da chi copia le tue
impostazioni, non da chi può leggere l'intera tua cartella di configurazione come te. Su una
macchina condivisa senza portachiavi, puoi lasciare vuoto il campo di Anthropic e
impostare invece `ANTHROPIC_API_KEY` nel tuo ambiente.

Le chiavi API dell'IA non vengono mai esportate, e la [Sincronizzazione impostazioni](/docs/settings-sync) non
le trasporta mai, ovunque siano conservate. **Ripristina valori predefiniti** mantiene le tue chiavi; vedi
[Esportazione e ripristino](/docs/configuration#export-and-reset).

## Cosa lascia il tuo computer

Le Azioni IA inviano quanto segue al provider che hai selezionato: l'API di Anthropic,
l'endpoint che hai configurato per un provider locale o LM Studio, l'adattatore
`codex-acp` in esecuzione sul tuo computer per Codex, oppure il programma `claude`
sul tuo computer (e da lì Anthropic) per Claude Code CLI. I client esterni
dell'Agente IA, tra cui Claude Code CLI, inviano al proprio servizio ciò che tu e i loro
strumenti gli fornite.

- **Genera messaggio di commit** invia il diff in stage (`git diff --cached`).
- **Spiega** invia il testo selezionato e il nome del linguaggio del file.
- **Riscrivi** invia il testo selezionato, il nome del linguaggio e la tua istruzione.
- **Correggi**, **Semplifica**, **Aggiungi tipi**, **Converti**, **Aggiungi documentazione**, **Genera
  test** e **Rivedi** inviano il testo selezionato e il nome del linguaggio. Correggi
  invia anche i messaggi del language server per quelle righe, e Genera test il
  nome del file.
- **Spiega errore** invia il messaggio del problema e fino a 12 righe da ciascun
  lato, oppure il testo selezionato quando non c'è un problema sotto il cursore.
- **Suggerisci nome** invia il nome sotto il cursore e fino a 25 righe da ciascun
  lato.
- **Regex da descrizione** e **Comando shell da descrizione** inviano ciò che
  hai scritto (e, per il comando, la shell abituale della tua piattaforma).
- **Scrivi descrizione della pull request** invia gli oggetti dei commit del ramo e
  il suo diff dei commit rispetto al ramo di base (`git diff base...HEAD`).
- **Spiega con l’IA** su una scheda della [Mappa del progetto](/docs/project-map-code#explain-with-ai)
  invia il codice mostrato dalla scheda; **Spiega la cartella con l’IA** invia
  l'elenco della cartella (fino a 200 nomi, esclusi quelli nascosti) e i primi 16 KB
  del suo README testuale (`README`, `README.md`, `.txt`, `.rst`, `.adoc`…; un
  file binario con un nome del genere non viene inviato).
- **Guida alla revisione con le azioni IA** invia il diff di ogni file rivisto, fino a
  80.000 caratteri in tutto.
- Un diff in stage, o una selezione inviata a Spiega, più lungo di 120.000 caratteri
  viene tagliato a quella lunghezza. Riscrivi non invia affatto una selezione oltre quella
  lunghezza.
- **I segreti vengono nascosti** alle azioni che si limitano a leggere: il messaggio di commit,
  la descrizione della pull request, Spiega, Rivedi, Spiega errore, la guida
  alla revisione e lo Spiega della Mappa. Prima che vengano inviati, chiavi, token,
  password negli URL, valori assegnati a nomi come `password` o `api_key`,
  la chiave API del provider selezionato e i valori delle tue variabili d'ambiente
  con nomi da segreto diventano `[REDACTED:<kind>]`, come per
  l'[Agente di Editora](#editora-agent). Le azioni che sostituiscono il tuo testo (Riscrivi,
  Correggi, Semplifica e le altre) e Genera test inviano la selezione così com'è,
  poiché la loro risposta viene riscritta nel testo.
- **Il completamento in linea** invia il nome del linguaggio e il testo intorno al cursore,
  fino a 4.000 caratteri prima e 1.000 dopo, una volta per ogni pausa nella digitazione.
  Chiede solo quando il cursore è alla fine di una riga.

L'**Agente IA** riceve il tuo prompt. Con **Includi il contesto dell'editor nei prompt**
attivo (il valore predefinito; `view.toggleAgentContext`), ogni prompt viene anche preceduto
dal percorso del file attivo, dalla riga del cursore e dai primi 200 caratteri di un'eventuale
selezione. Qualsiasi altra cosa l'agente legga, la richiede da sé, entro i limiti
elencati in [Agente IA](#ai-agent).

L'**Agente di Editora** invia la sua conversazione al provider indicato sulla sua scheda: i tuoi
prompt, le sue risposte, l'`AGENTS.md` e il `CLAUDE.md` del progetto, con ogni
prompt la descrizione dell'editor vista sopra (percorsi, la riga del cursore e il simbolo, fino a
4.000 caratteri di selezione e il frame del debugger in pausa), e il risultato
di ogni strumento che chiama: le parti dei file del progetto, le strutture, i risultati di ricerca,
la diagnostica e lo stato Git che ha chiesto, fino a 20.000 caratteri ciascuno.

Il testo di un [file cifrato](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file) aperto
non viene mai inviato: le azioni IA lo rifiutano, e il contesto dell'editor dell'agente esclude la sua
selezione.

## Vedi anche

Per una finestra costruita attorno alle sessioni degli agenti invece che ai file, con un worktree,
un diff e un terminale per chat, vedi l'[ADE](/docs/ade).

Per far guidare Editora da un agente esterno (invece che Editora chiami un
modello), vedi il [Server MCP](/docs/mcp).
