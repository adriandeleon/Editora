---
title: Shell & Bash
description: "Il language server Bash, ShellCheck e shfmt, l'esecuzione di script shell e il debug di Bash."
source: b5d240838eca
---

Gli script shell ricevono l'intelligenza del codice da `bash-language-server` con ShellCheck e shfmt, si eseguono dal margine, e gli script Bash fanno il debug con bashdb. Ciò che tutti i linguaggi condividono è nelle pagine [language server](/docs/lsp), [esecuzione](/docs/run-debug) e [debug](/docs/debugging).

## Language server

Gli script shell usano **bash-language-server** (`bash-language-server start`).
Serve i file `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command` e `.bats`,
i dotfile della shell come `.bashrc` e `.profile`, i file il cui shebang
nomina una shell, e qualsiasi file con una riga `# shellcheck shell=bash` (o `sh`, `dash`,
`ksh`) vicino all'inizio, come un file `.inc` incluso con source. Anche un `PKGBUILD` è uno
script shell; le sue variabili `pkgname`, `pkgver` e le altre variabili di makepkg non vengono
segnalate come inutilizzate (SC2034) o non impostate (SC2154).

Se i language server sono disattivati (Impostazioni → LSP), il primo script shell che una finestra
apre chiede **Attivare l’intelligenza del codice per gli script shell?** con **Attiva** e
**Non ora**, una volta per finestra, come l'[offerta per Python](/docs/python#language-server).

I file di avvio di zsh (`.zshrc`, `.zshenv`, `.zprofile`, `.zlogin`, `.zlogout`)
non vengono aperti sul server Bash. ShellCheck non ha una modalità zsh e segnalerebbe
errori nello zsh valido, quindi questi file ricevono evidenziazione e piegatura ma nessun
language server. Uno script zsh (un file `.zsh`, uno shebang zsh, o una
riga `# shellcheck shell=zsh`) resta sul server per completamento, hover e
simboli, ma niente lo analizza: l'errore di ShellCheck "only supports sh/bash" è
nascosto, e il contatore dei problemi dice **Non controllato: ShellCheck non ha una modalità
zsh**.

Gli script fuori da qualsiasi repository Git (in `~/bin`, `/etc` o in una cartella sciolta)
condividono un solo server Bash per finestra, che non legge altri script in
background.

### Installare il server Bash

**Installa** sul banner, in Impostazioni → LSP o in Doctor installa
bash-language-server **5.8.1** con npm, la versione con cui Editora è testato,
insieme a ShellCheck e shfmt quando mancano. Richiede **Node.js
20 o successivo**; con un Node.js più vecchio l'installazione si ferma e dice quale versione
ha trovato. La riga **Bash / Shell** di Doctor mostra la versione installata e avvisa,
con **Aggiorna**, quando è più vecchia della 5.7. Un comando Bash impostato nelle Impostazioni
che non viene trovato riceve un banner che apre le Impostazioni invece di un'installazione.

bash-language-server è un programma Node.js. Quando Editora parte dove `node` non
è nel `PATH` (da un launcher del desktop, senza la configurazione di nvm), il server
non può avviarsi: Doctor dice che il server richiede Node.js, e il suo pulsante **Riavvia i language
server** riprova una volta sistemato.

### ShellCheck e shfmt

Il server Bash trova i problemi con **ShellCheck** e formatta con **shfmt**.
Senza ShellCheck uno script non riceve diagnostica; senza shfmt **Formatta
documento** non cambia nulla. Editora mostra se ciascuno è presente:

- La scheda **Bash / Shell** in **Impostazioni → LSP** ha un campo comando e una
  riga Rilevato per ciascuno, ad esempio *ShellCheck: trovato (/usr/bin/shellcheck)*
  o *shfmt: non trovato*.
- [Doctor](/docs/doctor) ha una riga **ShellCheck** e una **shfmt**
  sotto il server Bash / Shell.
- Aprire uno script quando il server è installato ma ShellCheck o shfmt no
  mostra un banner che dice cosa si perde (*ShellCheck e shfmt non sono
  installati — gli script shell non mostrano problemi né si possono formattare*) con **Installa**
  e **Non ora**. Non ora vale per la finestra. Formatta documento senza shfmt
  dice che shfmt non è stato trovato.

Per installarli, usa il pulsante **Installa…** accanto a una delle due righe nelle Impostazioni,
il pulsante Installa… in Doctor, o **Installa: ShellCheck e shfmt**
(`install.shellTools`) nella palette, che installa quello che manca.
Editora scarica la release ufficiale per il tuo sistema (ShellCheck 0.11.0 e
shfmt 3.14.1, per Linux x64 e arm64, macOS Intel e Apple silicon, e
Windows x64). Verifica ogni download con un hash SHA-256 incorporato in
Editora e rifiuta quello che non corrisponde, quindi nulla viene installato da un
file modificato o danneggiato. I programmi vanno in `plugins/tools` nella tua cartella
di configurazione.

I campi **Comando di ShellCheck** e **Comando di shfmt** nella scheda Bash scelgono
quale copia esegue il server. Se vuoti, usano la copia installata da Editora,
altrimenti il programma con quel nome nel tuo `PATH`. Un percorso che inserisci vince sempre.
Su un [host remoto](/docs/lsp#language-servers-on-a-remote-host), in un container e in
WSL, ShellCheck e shfmt sono quelli che trova il `PATH` di quel lato.

![shelf.sh con i rilievi di ShellCheck sottolineati e la finestra Problemi che ne elenca tre con i loro codici: item appears unused (SC2034), missing_variable is referenced but not assigned (SC2154), e Double quote to prevent globbing and word splitting (SC2086)](/screenshots/docs/shell-shellcheck.png "Rilievi di ShellCheck dal server Bash, sottolineati nello script ed elencati in Problemi.")

### Opzioni del server Bash

La scheda Bash / Shell contiene anche le impostazioni del server stesso:

| Impostazione | Cosa fa |
| --- | --- |
| Analizza con ShellCheck | Attiva per impostazione predefinita. Disattivata: gli script non ricevono problemi di ShellCheck ed Editora smette di dire che ShellCheck manca; completamento, hover e navigazione continuano a funzionare |
| Formatta con shfmt | Attiva per impostazione predefinita. Disattivata: Formatta documento lascia gli script come sono ed Editora smette di dire che shfmt manca |
| Argomenti di ShellCheck | Aggiunti a ogni esecuzione di ShellCheck, ad esempio `--severity=warning` per nascondere note e suggerimenti di stile o `--exclude=SC2034`. Metti tra virgolette un argomento che contiene spazi. I file inclusi con source sono già seguiti, quindi `-x` non serve |
| Spiega le righe source che il server non sa seguire | Attiva per impostazione predefinita. Una riga `source` il cui percorso è calcolato, come `source "$(dirname "$0")/lib.sh"` o `source "${BASH_SOURCE%/*}/lib.sh"`, riceve un suggerimento. Aggiungi `# shellcheck source=lib.sh` sopra di essa, e Vai alla definizione, hover e completamento raggiungono quel file |
| Dialetto di shfmt | La sintassi shell che legge Formatta documento: Automatico (dallo shebang), Bash, POSIX sh, mksh o Bats |
| Rientra i rami di case, Metti && e \|\| all’inizio della riga, Graffa di apertura di una funzione su una riga a sé, Spazio dopo i reindirizzamenti, Semplifica il codice durante la formattazione, Mantieni l’allineamento in colonne | Gli interruttori di stile di shfmt, tutti disattivati per impostazione predefinita |
| Ignora le opzioni shfmt di .editorconfig | Se un `.editorconfig` imposta **una qualsiasi** proprietà di shfmt (come `switch_case_indent`), tutte le opzioni sopra, dialetto compreso, vengono ignorate per quel file a meno che questa non sia attiva |
| Script letti in background | Quanti script dell'area di lavoro il server legge per Vai al simbolo e il completamento tra file (500 per impostazione predefinita; 0 lo disattiva) |
| Simboli da tutti gli script dell’area di lavoro | Completa, trova e rinomina funzioni e variabili di tutti gli script, non solo di quelli inclusi con source |
| Server explainshell | L'indirizzo di un server [explainshell](https://github.com/idank/explainshell), per l'aiuto in hover sulle opzioni di un comando. L'hover gli invia **l'intera riga di comando** sotto il cursore, comprese eventuali password o token. Usa `https://`; `http://` semplice è accettato solo per questo computer (`localhost`). Un hover che aspetta più di 5 secondi rinuncia con *explainshell non ha risposto*. Vuoto (il valore predefinito) lo disattiva |

Un progetto può impostare le stesse opzioni per chiunque lo apra, con un oggetto `bashIde`
nel suo `.editora/settings.json` (vedi
[Sostituzioni per progetto](/docs/lsp#per-project-overrides)). Usa i nomi delle chiavi
del server stesso, gli stessi che usa l'estensione Bash IDE di VS Code:

```json
{
  "bashIde": {
    "shellcheckArguments": ["--severity=warning"],
    "backgroundAnalysisMaxFiles": 2000,
    "globPattern": "**/*@(.sh|.bash|.inc)",
    "shfmt": { "caseIndent": true, "languageDialect": "bash" }
  }
}
```

Le chiavi sono `shellcheckPath`, `shellcheckArguments` (una stringa o un elenco),
`explainshellEndpoint`, `backgroundAnalysisMaxFiles`,
`includeAllWorkspaceSymbols`, `enableSourceErrorDiagnostics`, `globPattern`,
`logLevel`, `shellcheckExternalSources`, `backgroundAnalysisIgnore`, e un
oggetto `shfmt` con `path`, `languageDialect`, `simplifyCode`,
`binaryNextLine`, `caseIndent`, `funcNextLine`, `spaceRedirects`,
`keepPadding`, `ignoreEditorconfig` e `additionalArguments`.
`shellcheckExternalSources` e `backgroundAnalysisIgnore` richiedono
bash-language-server 5.7 o successivo. Una chiave che il progetto omette mantiene la tua
impostazione, e un valore del tipo sbagliato viene ignorato. `"shellcheckPath": ""` o
`"shfmt": {"path": ""}` disattiva quello strumento per il progetto.

Il `bashIde` di un progetto si applica solo agli script di quel progetto. Uno script
di un'altra cartella aperto nella stessa finestra mantiene le tue impostazioni. Il
percorso di ShellCheck, il percorso di shfmt, il server explainshell e qualsiasi chiave che Editora
non conosce nominano un programma da eseguire o un luogo a cui inviare il tuo codice, quindi
si applicano solo in una cartella attendibile, come i comandi dei server di un progetto; le altre
chiavi si applicano sempre. Quando un progetto sostituisce delle opzioni, la scheda Bash / Shell
dice quali.

### Formattare, rinominare e trovare riferimenti negli script

- **Formatta documento** dice perché shfmt non è riuscito a formattare uno script, con la riga:
  *Impossibile formattare: riga 5: `for` statement must end with `done`*. Uno
  script `#!/bin/sh` che usa array o `[[ ]]` viene letto come POSIX sh, e il
  messaggio suggerisce di cambiare lo shebang in bash o di impostare il dialetto di shfmt.
  Il server non sa formattare una selezione, quindi Formatta selezione formatta l'intero
  file e lo dice.
- **Rinomina** funziona sulle tue funzioni e variabili, attraverso i file che
  si includono a vicenda con source. Su un comando come `echo`, `cd` o `ls` viene rifiutato:
  *echo è un comando, non una funzione o una variabile definita nei tuoi script*. Il
  nuovo nome deve essere un nome shell valido; un nome di funzione può contenere anche `-`,
  `.` e `:`.
- **Trova riferimenti** su una chiamata elenca ogni chiamata, compresa quella in cui ti trovi,
  ed esclude la definizione.
- Le **correzioni rapide** dicono cosa fanno: *Correggi SC2006: Use $(...) notation instead of
  legacy backticks*. *Disattiva SC2086 per questo comando* aggiunge una riga
  `# shellcheck disable=SC2086` sopra il comando (bash-language-server 5.8
  la offre anche per l'intero file); queste soppressioni sono elencate sotto
  **Silenzia**, dopo le correzioni.
- Il **completamento** elenca prima parole chiave e snippet, poi le funzioni e le variabili
  del tuo script, poi builtin e comandi, ciascuno con un'etichetta. Dopo `$`
  o `${` offre solo variabili.
- Una libreria che includi con `source` e che cambia su disco (un `git pull`, un altro editor) viene
  riletta, così Vai alla definizione e il completamento la seguono senza riavvio.

Le posizioni su una riga con emoji o altri caratteri fuori dal Basic
Multilingual Plane sono corrette: Editora converte le colonne di ShellCheck.

bash-language-server non sa seguire `source` in una cartella il cui percorso contiene
uno spazio o un altro carattere che va codificato in un URL (`My Scripts`,
`Proyectos 2026`). Vai alla definizione, hover e completamento tra file non
funzionano per gli script lì; la diagnostica e tutto ciò che sta in un solo file sì.

### Dove ShellCheck trova .shellcheckrc

ShellCheck cerca un file `.shellcheckrc` nella radice dell'area di lavoro del server (la
cartella del progetto o del repository) e nelle cartelle sopra di essa. Gli script fuori da qualsiasi
repository condividono un server la cui radice è nella cartella di configurazione di Editora, quindi
un `.shellcheckrc` accanto a uno script del genere non viene letto; usa direttive `# shellcheck`
nello script, o un `~/.shellcheckrc`. Un `.shellcheckrc` in una sottocartella del progetto non viene
letto, perché il server passa a ShellCheck il testo dello script invece del suo
percorso. Metti le impostazioni condivise nel `.shellcheckrc`
della radice, e usa `# shellcheck disable=SC2086` (o altre
direttive `# shellcheck`) nello script stesso per tutto ciò che riguarda
una sola cartella o un solo file.

## Esecuzione

<a id="running-scripts"></a>Uno script shell gira con l'interprete che il suo **shebang** nomina, come farebbe `./script`
in un terminale, con le opzioni dello shebang:

| Prima riga | Esegue |
| --- | --- |
| `#!/bin/bash -eu` | `/bin/bash -eu script` |
| `#!/usr/bin/env -S bash -e` | `bash -e script` |
| `#!/bin/sh` | `/bin/sh script` |
| `#!/usr/bin/env zsh` | `zsh script` |
| `#!/usr/bin/env python3` | `python3 script` |
| nessuna | `bash script`, o `zsh` per un file `.zsh` |

Le forme con `env` vengono lette come le legge `env`: `env -u NAME` esegue lo script
senza `NAME` impostata, e `env -C DIR` lo esegue in quella cartella (Esegui segnala una
cartella che non esiste). `#!/bin/busybox sh` esegue la shell di busybox. Quando il
percorso di un interprete nello shebang non esiste su questo computer, Esegui usa invece il
comando con quel nome nel tuo `PATH`. Una
[configurazione di esecuzione](/docs/run-debug#run-configurations) può impostare un proprio interprete.

Un'esecuzione shell riceve `TERM=xterm-256color`, così gli script che chiedono i colori a `tput`
li ottengono. Quando uno script bash fa una domanda con `read -p "Name: "`, il
prompt compare nella console, anche se bash stampa questi prompt solo su un
terminale; scrivi la risposta nel campo di input.

Se lo script ha fine riga Windows (CRLF) o inizia con un byte order mark,
Esegui avvisa prima, perché bash poi fallisce con errori che non nominano mai la
causa. **Converti ed esegui** salva il file con fine riga LF (e UTF-8
senza byte order mark) e lo esegue; **Esegui comunque** lo esegue così com'è. Quando
`.editorconfig` richiede CRLF per il file, viene offerto solo Esegui comunque.

Su **Windows**, `bash` e `sh` vengono da **Git Bash**: quello accanto al
`git.exe` nel tuo `PATH`, poi un'installazione standard di Git for Windows, poi qualsiasi altro
`bash` nel tuo `PATH` (MSYS2, Cygwin). Il launcher di WSL in `System32` non viene mai
usato, perché non sa aprire un percorso Windows. Le righe digitate nella console
arrivano allo script con fine riga Unix.

Anche uno script Bash può essere sottoposto a debug: vedi [Debug di Bash](#debugging). Uno
script di un'altra shell, come zsh o fish, no; usa
[Esegui con traccia](/docs/run-debug#run-with-trace) per vedere ogni riga mentre viene eseguita.

## Debug

Il debug di uno script Bash si fa con bashdb, tramite Bash Debug (vscode-bash-debug),
l'adattatore dell'estensione Bash Debug di VS Code. **Debug: Avvia / Continua**
(`debug.start`: `C-c C-d d` nella mappatura dei tasti Emacs, F5 nelle mappature dei tasti VS Code, CUA e
Sublime Text, Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA) o **Debug del file** esegue lo script con il bashdb che
Bash Debug include, nella cartella dello script, con gli argomenti impostati da **File: Esegui
con argomenti…**, e lo esegue fino al tuo primo breakpoint. Scavalca, Entra ed
Esci procedono riga per riga, e l'output dello script arriva nella console di debug.

Uno script viene sottoposto a debug quando il suo shebang nomina `bash` o `sh`, o quando non ha
shebang. Uno script di un'altra shell, come un file `.zsh` o `.fish` o uno
script `#!/usr/bin/env zsh`, no: Debug lo dice e rimanda a
[Esegui con traccia](/docs/run-debug#run-with-trace). Nemmeno una
[configurazione di esecuzione](/docs/run-debug#run-configurations) shell può essere sottoposta a debug; apri il suo
script e fai il debug di quello.

Variabili elenca solo ciò che dà bashdb, come `$PWD` e `$?`. Leggi una
variabile in un'[espressione di controllo](/docs/debugging-values#watches), nella console di debug o passandoci sopra con il mouse: `total`,
`$total` e `${total}` danno tutti il suo valore. Bash non ha eccezioni, quindi non ci
sono breakpoint di eccezione. Una configurazione
`bashdb` di [launch.json](/docs/debugging-sessions#launchjson-configurations) avvia uno script come fa VS Code; Bash Debug non può
collegarsi a uno script già in esecuzione.

Bash Debug gira su Node.js e usa `bash`, `cat`, `mkfifo` e `pkill`
del tuo `PATH`. Editora trova Bash Debug
come impostato nella scheda **Bash (bashdb)** di **Impostazioni → Debug** (il suo
`bashDebug.js`), altrimenti nella propria installazione, altrimenti nell'estensione Bash Debug
di VS Code (`rogalmic.bash-debug`). Il pulsante **Installa…** della scheda scarica Bash Debug
0.3.9 da Open VSX, con il suo bashdb; Editora non installa
Bash stesso.
