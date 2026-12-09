---
title: Progetti, finestre e file
description: "Progetti e finestre multiple, l'albero del progetto, le schede, il salvataggio e il ripristino, le codifiche dei file e il rilevamento delle modifiche esterne."
source: d74d636e5b0a
---

**In questa pagina:** [Progetti](#projects) · [Mappa del progetto](#project-map) ·
[Avviare un progetto da un modello](#starting-a-project-from-a-template) ·
[Impostazioni di cui un progetto può fare il commit](#settings-a-project-can-commit) ·
[Finestre multiple](#multiple-windows) · [Schede](#tabs) ·
[Salvare e ripristinare](#saving-and-reverting) ·
[Codifiche dei file](#file-encodings) ·
[Rilevamento delle modifiche esterne](#external-change-detection). I gruppi di editor, le finestre
strumenti e le modalità di concentrazione sono in [Disposizione, finestre e modalità di concentrazione](/docs/workspace-layout);
[Cronologia locale](/docs/local-history) e [Cartelle attendibili](/docs/trusted-folders)
hanno pagine proprie.

## Progetti

Un progetto è un'area di lavoro a cartella singola in stile VS Code: una cartella radice più la sua
**sessione salvata propria** (file aperti con cursori e blocchi, la scheda attiva, le compressioni,
la disposizione dei gruppi di editor e la disposizione delle finestre strumenti). I progetti sono **attivi per impostazione predefinita**;
Impostazioni → Area di lavoro li disattiva.

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Aprire una cartella come progetto | `project.open` | `C-x C-p` |
| Cambiare progetto | `project.switch` | `C-x p` |
| Nuovo progetto da un modello | `project.newFromTemplate` | (palette) |
| Modificare le impostazioni di questo progetto | `project.editSettings` | (palette) |

Dal [cercatore di file](/docs/navigation#the-file-finder) (`C-x C-f`), anche `C-d`
apre come progetto la cartella evidenziata.

La finestra strumenti **Progetto** mostra l'albero delle cartelle con navigazione da tastiera, un
filtro che cerca nell'intero progetto per nome di file, icone per tipo di file e
azioni con il clic destro: nuovo file, **nuova cartella**, nuovo da modello, rinomina, mostra,
**Mostra nella mappa**, apri terminale, Mostra cronologia locale, e prepara/ripristina in Git. Il
menu di una cartella ha anche **Trova nella cartella…** e Git ▸ **Mostra cronologia Git**.
Scrivere nel filtro evidenzia il primo risultato, così Enter lo apre e Down
prosegue da lì. Anche la **radice del progetto ha un menu proprio** (senza
rinomina, così non puoi spostare l'intero progetto).

Il filtro cerca in ogni file del progetto, a qualsiasi profondità, e non elenca mai
`.git`. Un percorso come `core/v1/types.go` restringe un nome comune. Cerca
ovunque, la ricerca della Mappa del progetto e il filtro dell'albero condividono un unico elenco dei
file del progetto, tenuto aggiornato mentre lavori, e ordinano i risultati allo stesso modo: prima
il nome come l'hai scritto, poi il sorgente del progetto, poi il codice vendorizzato,
poi i test. Così ciascuno di essi trova per primo lo stesso file.
Da tastiera, **F2** rinomina e **Delete** elimina il file selezionato, e
il **tasto Menu** o **Shift+F10** apre il menu contestuale della riga selezionata (anche nelle
finestre strumenti Segnalibri, Note, TODO, Log Git e Struttura). Rinominare o
spostare un file o una cartella ne conserva i segnalibri, le note personali, i breakpoint, lo stato delle
compressioni e le altre impostazioni per file.
I segnalibri e le note sono limitati al progetto. Chiudere un progetto ti riporta alla
sessione globale, senza progetto.

Anche una cartella su un'altra macchina può essere un progetto: collegarsi a essa via SFTP
la apre come progetto in una finestra propria. Vedi
[Cartelle remote come progetti](/docs/remote#remote-folders-as-projects).

**Elimina** sposta i file nel cestino di sistema su Linux e macOS, e la
conferma dice cosa succederà. Windows elimina in modo permanente, come per qualsiasi
file che il cestino non può accettare; un'eliminazione permanente chiede conferma con **Annulla** come
pulsante predefinito.

Seleziona più file e cartelle nell'albero con Ctrl/Cmd-clic e Shift-clic, e
trascinali su una cartella per spostarli, con le schede aperte che seguono il nuovo percorso; un
conflitto di nomi viene saltato invece di essere sovrascritto, e una cartella non può essere spostata dentro
il proprio sottoalbero. Trascinare un solo file lo sposta subito; trascinare una **cartella** o
**più elementi** chiede prima. **Annulla spostamento** nel menu contestuale dell'albero rimette a posto
l'ultimo spostamento per trascinamento. **Elimina** agisce su tutta la selezione in una volta: i file non salvati
ricevono un'unica decisione Salva/Scarta/Annulla prima che inizi l'operazione, ed Editora registra
una copia nella Cronologia locale di ogni file di testo (fino a 5 MB) prima di rimuovere qualsiasi cosa.

I file aperti in una qualsiasi scheda dell'editor portano un indicatore d'accento nell'albero; il file attivo
usa un indicatore più marcato. Il menu di un file o di una cartella può anche aggiungere direttamente un segnalibro
alla prima riga o una nota personale, con indicatori compatti che mostrano entrambe le annotazioni.

Senza un progetto aperto, la finestra strumenti Progetto diventa un esploratore della
**Cartella corrente** con radice nella cartella che contiene il file attivo, e
segue la scheda con il focus mentre cambi file. La finestra della [Mappa del progetto](/docs/project-map)
non la segue: resta sulla cartella su cui è stata aperta.

### Mappa del progetto

La **Mappa del progetto** mostra il progetto su un'area di disegno spaziale in una finestra
propria: colonne di cartelle in stile Miller, la struttura di un file e schede di codice
in sola lettura che rispondono a Vai alla definizione, Trova utilizzi e alle altre domande sul codice
accanto alla mappa. Aprila con **Mappa** accanto al campo di ricerca della finestra strumenti Progetto,
con `Alt+Shift+1` (`⇧⌘1` su macOS, `C-c o m` in Emacs), o con
`project.toggleMapView`. Vedi [Mappa del progetto](/docs/project-map) per la guida
completa.

### Avviare un progetto da un modello

**Nuovo progetto da modello** (`project.newFromTemplate`) crea una nuova cartella
da un modello di più file e la apre come progetto in una finestra propria; vedi
[Avviare un progetto](/docs/snippets-templates#starting-a-project).

### Impostazioni di cui un progetto può fare il commit

Un progetto può portare con sé un file `.editora/settings.json` con valori che sostituiscono
i tuoi per chiunque apra quel progetto, così viaggiano con il repository:

- come si modificano i suoi file: stile di indentazione, dimensione della tabulazione, righelli (anche per linguaggio),
  a capo per il codice e per la prosa, rimozione degli spazi finali e
  newline alla fine dei file al salvataggio, e la lingua del controllo ortografico;
- il comando eseguito da ogni strumento di build, e il programma dei debugger Java, Python e
  JavaScript;
- **quale language server eseguire per un linguaggio, e se eseguirlo**, e
  le opzioni del server Bash come gli argomenti di ShellCheck e lo stile di shfmt
  (vedi [Opzioni del server Bash](/docs/shell#bash-server-options)).

Un repository può così usare l'indentazione a due spazi e un language server con JDK 17
mentre un altro usa le tabulazioni e uno con JDK 25, e nessuno deve cambiare una
preferenza globale passando dall'uno all'altro.

I valori si applicano solo quando la cartella è attendibile: esegui *Progetto: considera attendibili le
impostazioni di questo progetto* (`lsp.trustProjectSettings`), o usa **Considera attendibile la cartella…** nelle
Impostazioni. Le regole `.editorconfig` di un file vengono comunque prima dei valori
del progetto.

In una finestra di progetto, le Impostazioni hanno in alto un selettore **Modifica le impostazioni di Tutti i progetti | Questo progetto: nome**.
Scegli **Questo progetto** (il titolo della finestra nomina allora anche il
progetto) per cambiare i valori del progetto sulle stesse righe che usi per
i tuoi; la modifica viene scritta in `.editora/settings.json`. In **Tutti i progetti**, una riga
che il progetto imposta dice «Sostituito da questo progetto», e in **Questo progetto** dice
«Impostato per questo progetto» e offre **Usa la mia impostazione**.

**Progetto: modifica le impostazioni del progetto…** (`project.editSettings`) crea il file
con un esempio e lo apre. Aspetto, mappatura dei tasti e caratteri restano personali,
perché fare il checkout di un repository non dovrebbe riorganizzare l'editor di qualcun altro.
L'elenco completo, le chiavi del file e le regole di attendibilità sono in
[Configurazione](/docs/configuration#inside-a-project). Le configurazioni di esecuzione hanno
un proprio file condiviso, descritto in [Esecuzione e debug](/docs/run-debug).

## Finestre multiple

Quando i progetti sono attivi, **ogni progetto si apre in una finestra propria**, con le sue
schede, finestre strumenti e sessione. Il selettore di progetti della finestra funziona come selettore
di finestre: scegliere un progetto porta in primo piano o apre quella finestra. L'insieme delle finestre
aperte viene ricordato e ripristinato all'avvio successivo. Con i progetti disattivati,
Editora resta una sola finestra.

Tutto in una finestra agisce sul progetto di quella finestra, qualunque finestra tu abbia usato
per ultima: Git, *Progetto: modifica le impostazioni del progetto…*, l'esportazione e l'importazione delle configurazioni
di esecuzione, dove viene proposto un nuovo file e da dove parte il cercatore di file, il
`${projectName}` di un modello, le variabili degli snippet come `$WORKSPACE_FOLDER`, la
cartella di lavoro dell'agente IA, e la ricerca dei file di uno stack trace. Un file
recente che appartiene a un altro progetto aperto si apre nella finestra di quel progetto.

Avviare di nuovo Editora mentre è in esecuzione passa l'avvio all'editor in
esecuzione invece di avviare un secondo processo. Avvialo con `--new-instance` quando
ne vuoi uno separato; vedi la [riga di comando](/docs/cli).

## Schede

Le schede si possono trascinare per riordinarle e si possono **fissare**. La barra delle schede, il
selettore e il selettore File aperti mostrano tutti lo stesso indicatore di file non salvato. Chiudi
l'ultima scheda e l'editor resta vuoto (non ricrea un buffer
Senza titolo). Due file aperti con lo stesso nome mostrano la loro cartella nella scheda
(`pom.xml · core`, `pom.xml · web`); il suffisso compare quando si apre il secondo
e scompare quando si chiude.

Le schede di immagini, PDF ed esadecimali sono schede come le altre: il loro menu contestuale ha
Chiudi, Chiudi le altre schede, Chiudi tutte le schede, Chiudi le schede non modificate, Chiudi le schede
a sinistra e a destra, Mostra nella mappa, Mostra nel file manager, Apri terminale qui,
Copia percorso e Fissa scheda, e il blocco viene mantenuto dopo un riavvio. Un diff, una revisione
di pull request, un'anteprima Markdown, un terminale spostato nell'editor, Benvenuto e Doctor
hanno anch'essi le voci Chiudi, dopo le proprie. Il suggerimento di una scheda è il percorso completo
del file e, sotto, il suo stato Git («Git: modificato», «Git: non tracciato»), e le schede di immagini, PDF
ed esadecimali sono colorate in base a quello stato come le schede dell'editor.

Un file a cui stai solo *dando un'occhiata*, per esempio mentre scorri con le frecce un selettore
o segui una definizione, finisce in un'unica **scheda di anteprima** riutilizzabile, mostrata in corsivo, così
la navigazione costa una scheda invece di una per ogni occhiata. Modificarlo, o aprirlo
esplicitamente, lo rende permanente. Vedi
[schede di anteprima](/docs/code-navigation#preview-tabs).

Hai chiuso una scheda per errore? **Buffer: Riapri scheda chiusa** (`buffer.reopenClosed`)
riporta il file la cui scheda hai chiuso per ultima, con il cursore dov'era.
Eseguilo di nuovo per quella precedente, fino alle ultime 20 schede chiuse nella finestra
durante questa sessione. Un file eliminato nel frattempo viene saltato, e un file di nuovo
aperto riceve semplicemente il focus. Conta le schede che chiudi tu (il comando di
chiusura, *Chiudi le altre schede* e le altre chiusure del menu della scheda, o la **×** di una scheda), non
quelle che se ne vanno quando si chiude una finestra o cambi progetto, e riporta
solo file, non schede di diff o di anteprima; una scheda di immagine, PDF o esadecimale torna nel
visualizzatore in cui era. È `Ctrl+Shift+T` (`⇧⌘T` su macOS) nelle
mappature VS Code, Sublime Text e CUA, e si trova nel menu **File**
sotto Apri cartella…; il `Ctrl+Shift+T` di IntelliJ IDEA resta Vai al test, quindi lì,
come nella mappatura Emacs, è un comando della palette.

## Salvare e ripristinare

| Azione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Salvare ogni file modificato nella finestra | `file.saveAll` | `C-x s` | VS Code: Ctrl+K S |
| Scartare le modifiche non salvate e rileggere il file | `file.revert` | (palette) | — |

La colonna **Tasto Emacs** è la mappatura Emacs predefinita; **Altre mappature** indica
le combinazioni assegnate dalle mappature CUA, Sublime Text, VS Code e IntelliJ IDEA (— dove
nessuna lo fa). Su macOS queste usano per lo più ⌘ al posto di Ctrl; il
[riferimento delle scorciatoie](/keybindings) elenca ogni mappatura.

**File: Salva tutto** salva ogni file modificato aperto nella finestra, in tutti i suoi
gruppi di editor, esattamente come farebbe *File: Salva* per ciascuno, quindi valgono tutti: un file che richiede
diritti di amministratore, le correzioni Markdown al salvataggio e il controllo di un file modificato
sul disco. I buffer senza titolo vengono saltati. Al termine, una riga nella
barra di stato dà il conteggio: quanti sono stati salvati, quanti non è stato possibile salvare e
quanti buffer senza titolo sono stati saltati. Nella mappatura di VS Code è `Ctrl+K S` (`⌥⌘S`
su macOS), e si trova nel menu **File** sotto Salva con nome.

**File: Ripristina file** rilegge il file dal disco. Chiede prima solo quando
questo scarterebbe modifiche non salvate, e la [Cronologia locale](/docs/local-history)
ne conserva una copia. Il cursore, la posizione di scorrimento e le compressioni restano dov'erano,
e il file viene letto nella [codifica scelta per esso](#file-encodings), se presente. Un
buffer senza titolo o un file che non esiste più sul disco non ha nulla a cui tornare,
e la barra di stato lo dice. Si trova nel menu **File** sotto Salva come
amministratore.

## Codifiche dei file

Editora legge un file come UTF-8 a meno che un byte-order mark o una regola `charset` in un
[`.editorconfig`](/docs/editorconfig) non dica altrimenti. Un file che non è valido in
quella codifica si apre comunque senza perdere un byte: viene mostrato attraverso un
sostituto a byte singolo (Windows-1252 o ISO-8859-1), e la barra di stato disegna la sua
codifica nel **colore di avviso**, con un suggerimento che dice che la codifica reale è
sconosciuta. Finché non lo riapri nella sua codifica reale, il file rifiuta un salvataggio che
lo ricodificherebbe. Se scrivi un carattere che il sostituto non può memorizzare, la
barra di stato nomina il carattere e la sua riga, e il file si può salvare di nuovo
una volta rimosso il carattere.

Fai clic sulla codifica nella barra di stato (*Buffer: Cambia codifica…*,
`buffer.chooseEncoding`) per correggerla, o usa dalla palette i due comandi che
offre:

| Azione | Comando |
| --- | --- |
| Rileggere il file in un'altra codifica | `buffer.reopenWithEncoding` |
| Scegliere la codifica in cui è scritto il file | `buffer.saveWithEncoding` |

L'elenco mette per prime circa 45 codifiche comuni, raggruppate per sistema di scrittura (Unicode,
occidentali, dell'Europa centrale, cirillico, greco, turco, ebraico, arabo, baltico,
vietnamita, thai, giapponese, cinese, coreano e DOS), tra cui Shift_JIS, EUC-JP,
ISO-2022-JP, GB18030, GBK, Big5, EUC-KR, windows-1251 e KOI8-R,
seguite da ogni altra codifica disponibile. L'elenco è lo stesso su ogni
sistema operativo.

- **Riapri con codifica…** rilegge il file dal disco nella codifica che
  scegli. Se i byte non sono validi in essa, non cambia nulla, e la barra di stato
  nomina la prima riga e la prima colonna che non è stato possibile leggere. Con modifiche non salvate
  chiede prima, e la Cronologia locale ne conserva una copia.
- **Salva con codifica…** imposta la codifica in cui il file viene scritto a partire dal suo prossimo
  salvataggio, qualunque cosa dica `.editorconfig`. La scheda appare modificata finché non
  salvi; scegliere la codifica che il file ha già sul disco la rende di nuovo pulita.
  Se il testo contiene un carattere che la codifica non può memorizzare, il comando rifiuta
  e nomina il carattere e la sua riga, e anche un salvataggio che incontra un carattere simile
  in seguito rifiuta, invece di scrivere silenziosamente UTF-8. Per un file la cui
  codifica Editora non è riuscito a rilevare, riaprilo prima nella codifica giusta.

La codifica che scegli viene **ricordata per quel file**: viene usata la volta successiva
che lo apri, dopo un riavvio e quando una sessione viene ripristinata, segue il file
quando lo rinomini, e funziona anche per i [file remoti](/docs/remote). Se il
file in seguito smette di essere valido in quella codifica, Editora dimentica la scelta e
lo dice nella barra di stato. Una copia di recupero dopo un crash conserva una scelta non ancora
salvata.

La finestra strumenti **Informazioni file** (`tool.fileInformation`) mostra la
codifica del file.

Nessuno dei tre ha un tasto predefinito o un posto nel menu **File**; raggiungili
dalla barra di stato o dalla palette, e assegna loro dei tasti in Impostazioni → Scorciatoie se li
usi spesso.

## Rilevamento delle modifiche esterne

Quando un file cambia sul disco a tua insaputa, Editora se ne accorge quando la finestra riceve il focus e quando cambi
scheda, e chiede se ricaricarlo o mantenere la tua versione. Quando il buffer ha modifiche
non salvate, la richiesta lo dice e **Mantieni la mia** è il pulsante predefinito, così premere Enter
mantiene la tua versione; senza modifiche non salvate il predefinito è **Ricarica**. Anche l'albero del progetto
rianalizza le cartelle quando riceve il focus, così compaiono i file aggiunti o rimossi fuori dall'editor, mantenendo
le cartelle espanse e la selezione, e una cartella viene rielencata ogni volta che la
apri.

Un file **eliminato** fuori da Editora mantiene la sua scheda e il suo testo: la scheda viene segnata come
non salvata, la barra di stato dice che il file non esiste più sul disco, e il salvataggio automatico
non lo riscrive. Salvalo tu per ricreare il file.

La cartella di un [progetto remoto](/docs/remote) viene sorvegliata sul suo host quando quell'host
[può eseguire comandi](/docs/remote#allowing-a-host-to-run-commands), così un
`git pull` o una build lì aggiorna l'albero del progetto, Git, i language server e
un file aperto che è cambiato, come per una cartella locale. Un host con `inotifywait`
segnala le modifiche subito; gli altri vengono controllati ogni pochi secondi.

Un progetto i cui strumenti vengono eseguiti in un container viene sorvegliato qui, dato che una
cartella montata con bind mount appartiene a questa macchina. Un progetto dentro una distribuzione WSL viene sorvegliato
dall'interno della distribuzione mentre i suoi strumenti [vengono eseguiti lì](/docs/remote#outside-changes-in-wsl),
perché Windows non può sorvegliare la condivisione `\\wsl.localhost`.

## Altro sull'area di lavoro

- [Disposizione, finestre e modalità di concentrazione](/docs/workspace-layout): gruppi di editor e due viste di un file, disposizione delle finestre strumenti, la pagina di benvenuto, le modalità di concentrazione Zen e Simple UI, e la cornice della finestra e la barra degli strumenti.
- [Cronologia locale](/docs/local-history): ogni salvataggio conservato sulla tua macchina, con etichette, diff rispetto al testo attuale, ripristino di una versione o di un file eliminato, e i suoi limiti.
- [Cartelle attendibili](/docs/trusted-folders): cosa chiede Editora prima di eseguire il codice di una cartella: build, language server che caricano la build di un progetto, e schemi che scarica.
