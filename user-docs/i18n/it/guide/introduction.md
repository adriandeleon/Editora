---
title: Introduzione
description: "Che cos'è Editora e come è organizzata la documentazione."
source: 58cd23009fde
---

**Editora** è un editor di testo per programmatori veloce, guidato dalla tastiera e multipiattaforma.
Ogni azione è un comando registrato, raggiungibile con la mappatura dei tasti che preferisci
(Emacs, CUA, Sublime Text, VS Code o IntelliJ IDEA) o con una palette dei comandi a ricerca
approssimata. È gratuito e open source con licenza MIT.

Funziona su macOS, Windows e Linux, include un proprio runtime Java negli installer
nativi e tiene tutto in locale: niente account, niente telemetria, nessuna chiamata
di analisi.

Editora è scritto con Claude Code, entro limiti che la build fa rispettare (il controllo
dei null come errore di build, le regole di architettura come test, un test di regressione per
ogni correzione): il [README](https://github.com/adriandeleon/Editora#how-its-built)
spiega come, con i numeri.

![La finestra di Editora: la barra dei menu e la barra degli strumenti, due schede Java con ChordFormat.java nell'editor, la finestra strumenti Struttura a destra con i campi e i metodi della classe, la barra delle finestre strumenti in basso e la barra di stato con il ramo, la posizione del cursore, il linguaggio, l'indentazione e la codifica](/screenshots/docs/main-window.png "La finestra principale: l'editor al centro, le finestre strumenti ai lati e in basso, la barra di stato sotto di esse.")

## Da dove cominciare

- **[Per iniziare](/docs/getting-started)**: installa Editora e impara la
  manciata di tasti che lo rendono veloce.
- **[Configurazione](/docs/configuration)**: la cartella di configurazione, `settings.json`,
  e come vengono salvati le preferenze e lo stato della sessione.
- **[Mappature tasti e scorciatoie](/docs/keymaps)**: cambia mappatura dei tasti o riassegna qualsiasi cosa.

## Per area

Seguono i gruppi della barra laterale.

Per iniziare:

- **[Per iniziare](/docs/getting-started)**, **[Mappature tasti
e scorciatoie](/docs/keymaps)** e **[Configurazione](/docs/configuration)**,
  elencate sopra sotto *Da dove cominciare*.

Modifica:

- **[Modifica](/docs/editing)**: cursori multipli, indentazione automatica, parentesi,
  commenti e le piccole operazioni sul testo.
- **[Snippet e modelli](/docs/snippets-templates)**: espandi il codice ripetitivo e
  crea l'ossatura di nuovi file.
- **[Markdown, Mermaid e anteprima](/docs/markdown)**: l'anteprima in tempo reale, la
  barra di formattazione, Mermaid e l'esportazione in PDF.
- **[EditorConfig](/docs/editorconfig)**: rispetta il file `.editorconfig` di un progetto.
- **[Macro da tastiera](/docs/macros)**: registra e riproduci le modifiche.
- **[Cronologia annullamenti](/docs/undo-history)**: torna a qualsiasi punto di controllo recente
  e recupera le modifiche non salvate dopo un crash.
- **[Diagrammi come codice](/docs/diagrams)**: anteprima ed esportazione di DOT e PlantUML.
- **[Anteprime intelligenti dei file](/docs/previews)**: alberi JSON/YAML/TOML/XML, documentazione
  OpenAPI e file di configurazione decodificati.

Intelligenza del codice:

- **[Evidenziazione, completamento e ortografia](/docs/languages)**: grammatiche, linguaggi
  supportati e completamento automatico.
- **[Language server (LSP)](/docs/lsp)**: definizioni, riferimenti, diagnostica
  e completamento.

Navigazione:

- **[Navigazione e ricerca](/docs/navigation)**: selettori di salto, ricerca e
  ricerca in tutto il progetto.
- **[Navigazione nel codice](/docs/code-navigation)**: vai al simbolo, anteprima della definizione,
  scorrimento con intestazioni fisse e file correlati.

Esecuzione e debug:

- **[Eseguire programmi](/docs/run-debug)**: esegui file, la classe principale di un progetto
  e le configurazioni di esecuzione salvate, in locale, su un host remoto o in un container.
- **[Debug](/docs/debugging)**: breakpoint, esecuzione passo passo, valori, espressioni di controllo e
  thread in ogni linguaggio con un adattatore di debug, da Java, Python e
  JavaScript a Go, Rust, C e C++, C#, Ruby, PHP, Dart, Lua, Elixir, Bash
  e PowerShell.
- **[Strumenti di build](/docs/build-tools)**: Maven, npm, Cargo, Go e Gradle.
- **[Client HTTP](/docs/http-client)**: invia richieste dai file `.http`.
- **[Distribuzioni](/docs/deployments)**: tieni un progetto qui ed eseguilo o fanne il debug
  su un host SSH.

Linguaggi:

- Ciò che è proprio di un linguaggio (il suo language server, come si esegue, come se ne
  fa il debug, i suoi framework di test) si trova nella sua pagina, come [Java](/docs/java),
  [Python](/docs/python), [JavaScript &
  TypeScript](/docs/javascript-typescript), [Go](/docs/go) e
  [Rust](/docs/rust).
- **[HTML](/docs/html)**: modifica dei tag, link, controlli del markup, il language
  server HTML e un'anteprima in tempo reale nel browser.
- **[CSS & JSON](/docs/html-css-json)**: i language server CSS e JSON.
- **[Typst](/docs/typst)**: anteprima in tempo reale ed esportazione per i file `.typ`.

Controllo versione:

- **[Git](/docs/git)**: l'integrazione Git incorporata.
- **[Diff e merge](/docs/diff-merge)**: il visualizzatore delle differenze e lo strumento di risoluzione dei merge.
- **[GitHub](/docs/github)**: pull request, revisioni e log della CI tramite la
  CLI `gh`.

Area di lavoro:

- **[Progetti, finestre e file](/docs/workspace)**: aree di lavoro, schede, gruppi di
  editor, modalità di concentrazione e cronologia locale.
- **[Mappa del progetto](/docs/project-map)**: il progetto come colonne di cartelle,
  file e simboli, con schede di codice da aprire una accanto all'altra.
- **[Segnalibri e note](/docs/bookmarks-notes)**: contrassegna righe e annota il codice.
- **[File remoti (SFTP)](/docs/remote)**: modifica via SSH ed esegui Git, build,
  language server e debugger sull'host.
- **[Evidenziazione dei TODO](/docs/todo)**: evidenzia ed elenca i pattern TODO/FIXME.

Strumenti:

- **[Terminale](/docs/terminal)**: shell in una finestra strumenti, con il tema dell'editor.
- **[Visualizzatore di log del server](/docs/log-viewer)**: evidenziazione per gravità, inseguimento e filtri per i file `.log`.
- **[CSV & TSV](/docs/csv)**: colonne arcobaleno e una griglia modificabile per i file di dati.
- **[Stampa ed esportazione PDF](/docs/print-pdf)**: stampa o esporta un file, una
  selezione, un'anteprima o una tabella, con anteprima di stampa e impostazioni di pagina.
- **[File cifrati](/docs/encrypted-files)**: apri e salva i file cifrati con GnuPG
  come testo, e firma e verifica.

Personalizzazione:

- **[Temi e caratteri](/docs/themes-fonts)**: aspetto e zoom.
- **[Sincronizzazione impostazioni](/docs/settings-sync)**: gli stessi snippet, abbreviazioni,
  modelli, dizionario e scorciatoie su ogni computer.
- **[Strumenti esterni](/docs/external-tools)**: esegui i tuoi comandi da riga di comando.

Integrazioni:

- **[Assistenza IA](/docs/ai)**: azioni IA e un agente di programmazione integrato.
- **[ADE](/docs/ade)** (alpha): una finestra per eseguire sessioni degli agenti
  affiancate, ciascuna in un proprio worktree.
- **[Server MCP](/docs/mcp)**: lascia che un agente LLM osservi e guidi l'editor.
- **[Plugin](/docs/plugins)**: installa e scrivi estensioni.

Aiuto:

- **[Domande frequenti](/docs/faq)**, **[Risoluzione dei problemi](/docs/troubleshooting)**,
  **[Doctor](/docs/doctor)** (il rapporto sullo stato degli strumenti che Editora usa) e
  **[Riga di comando](/docs/cli)**.

Informazioni:

- **[Conformità a Pauta](/docs/pauta)**: l'edizione di Pauta, le linee guida che
  segue la famiglia di app di Editora, quanto Editora vi si conforma e ogni regola
  che non rispetta alla lettera.

## Questa guida dentro Editora

**Aiuto ▸ Documentazione** (`help.documentation`) apre questa guida nel tuo
browser dalla copia inclusa in Editora: le stesse pagine del sito web,
con le immagini, la ricerca e la pagina di ogni comando, per la versione che stai
usando, e senza connessione di rete. Anche la pagina di un comando dalla
Palette dei comandi (il tasto di aiuto indicato nel suo piè di pagina, sul comando selezionato), i
link *Guida a* nelle Impostazioni e Conformità a Pauta la aprono. I link a pagine che
non contiene, come le novità, portano al sito web. **Aiuto ▸ Documentazione
online** (`help.onlineDocumentation`) apre invece la copia del sito web per la tua
versione. Una build che non contiene alcuna copia, come una compilata dai sorgenti
senza il sito web accanto, apre il sito web in entrambi i casi.

## Riferimento

- **[Comandi](/commands)**: ogni comando, raggruppato per area.
- **[Scorciatoie](/keybindings)**: la mappatura dei tasti Emacs predefinita e le altre quattro.

Editora è sviluppato apertamente. Il codice sorgente, le issue e il changelog sono su
[GitHub](https://github.com/adriandeleon/Editora).
