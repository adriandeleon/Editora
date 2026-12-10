---
title: Doctor
description: "Il rapporto di salute di Doctor: cosa controlla, come leggere una riga e agire, le righe dei language server e l'aggiornamento di server e strumenti a versione fissata."
source: 19641fb79bc9
---

**Vista: Doctor** (`View: Doctor`, nel menu Strumenti e nella palette dei comandi,
collegato dalla pagina di benvenuto e dal pulsante **Apri Doctor** del registro
messaggi) apre in una scheda intera un rapporto di salute di ogni comando esterno
su cui si basano le funzioni di Editora, nello spirito di `flutter doctor`.
Copre Git e la GitHub CLI (compreso se `gh` ha effettuato l'accesso), ripgrep,
GnuPG e la sua richiesta della passphrase per i file cifrati, gli strumenti di
anteprima e diagrammi (`mmdc`, `maid`, Graphviz, PlantUML, la CLI di Typst),
ogni language server attivo, il formattatore Python, ShellCheck e shfmt, ESLint,
Prettier e Biome di un progetto JavaScript, ogni adattatore di debug supportato
da Editora, gli interpreti di esecuzione (con un controllo del JDK 25 per Java, e
l'interprete Python e il Node.js condivisi da esecuzione, debug e language server),
il Node.js per gli script HTTP, gli strumenti di build, il provider IA e l'agente,
il motore di container (e WSL su Windows), il salvataggio come amministratore, i
browser, i prerequisiti dell'installatore integrato, se la finestra disegna con
la GPU ([Rendering grafico](/docs/troubleshooting#the-whole-window-lags-menus-scrolling-typing))
e i plugin che non sono riusciti a caricarsi o ad avviarsi.

Parti da qui quando qualcosa che dovrebbe funzionare non funziona: risponde in
un solo passaggio a "lo strumento è installato, è la versione che penso, ed
Editora guarda quello giusto?". Per vedere cosa stanno facendo ora quegli
strumenti e quanto costano, apri [Attività](/docs/activity). **Copia rapporto**
mette l'intero rapporto negli appunti, pronto da incollare in una segnalazione di
errore.

![La scheda Doctor scorsa fino a Strumenti di build: Maven, npm, Cargo, il toolchain Go, Clojure CLI, Leiningen e jkit 0.4.0 OK e altri cinque non installati; IA e agenti disattivati con Attiva; le altre sezioni ripiegate in una riga OK ciascuna](/screenshots/docs/doctor.png "Doctor mette prima ciò che richiede attenzione e ripiega le sezioni in cui è tutto OK.")

## Leggere il rapporto

Uno strumento mancante è un problema solo quando la finestra ne ha bisogno: è
aperto un file di quel linguaggio, il progetto contiene il file indicatore dello
strumento, oppure ne hai impostato il comando. Altrimenti compare come **Non
installato** e non viene contato. La riga **Formattatore Python** (Ruff o Black)
è facoltativa allo stesso modo: è un avviso solo mentre **Formatta al
salvataggio (Ruff/Black)** è attivo. Problemi e avvisi sono raccolti in alto
sotto **Da sistemare**; le sezioni in cui è tutto OK si ripiegano in una riga.

Ogni riga mostra il comando risolto e la sua versione o il suo percorso. Quando
qualcosa non va, la riga riporta un suggerimento in linguaggio semplice e la sua
soluzione: **Installa…** (l'installatore integrato), **Attiva** per una funzione
spenta, **Come installare**, e **Impostazioni…** che porta direttamente alla
pagina giusta. Mentre un'installazione scarica, la riga di stato dice quanto è
arrivato; **Installa: Annulla** (`install.cancel`) la ferma, e un download che
non invia nulla per un minuto viene abbandonato. Dietro un proxy, i download
passano da quello indicato da `HTTPS_PROXY`. Tutte le verifiche girano fuori dal
thread della UI, e solo quando apri o aggiorni la schermata.

Anche i pulsanti di una riga sono comandi, che agiscono sulla riga in cui si
trova la tastiera: **Doctor: Installa o aggiorna lo strumento del controllo**
(`doctor.installRow`), **Apri le istruzioni di installazione del controllo**
(`doctor.howToInstallRow`), **Apri le impostazioni del controllo**
(`doctor.openRowSettings`) e **Svuota la cache del controllo**
(`doctor.clearRow`); **Copia il controllo** (`doctor.copyRow`), **Copia il
percorso del controllo** (`doctor.copyRowPath`) e **Mostra il percorso del
controllo nel file manager** (`doctor.revealRowPath`) sono nel suo menu del clic
destro.

## Righe dei language server

Sotto il language server XML, la riga **Cache degli schemi XML** mostra quanto
ha scaricato il server (gli schemi e le DTD che i file XML nominano) e dove lo
tiene, `cache/lemminx` nella cartella di configurazione di Editora, con un
pulsante **Svuota**. Con il server XML spento, la riga si trova invece sotto il
server Maven `pom.xml`, e in entrambi i casi segue il suo server in **Da
sistemare**. Sotto il server Maven, la riga **Archivio artefatti di
lemminx-maven** mostra la dimensione della cartella `.lemminx-maven` in cui
lemminx-maven conserva ciò che risolve (accanto al tuo repository Maven locale:
`~/.m2/.lemminx-maven`, oppure accanto alla cartella indicata da
`<localRepository>` in `~/.m2/settings.xml`, con `${env.…}` espanso), con
**Svuota**, e **Mostra nel file manager** nel suo menu del clic destro. La riga
del server XML indica il ripiego Java (*lemminx Java 0.30.1 (ripiego)*) quando
XML gira su di esso, ed è un errore quando il comando XML caricherebbe
lemminx-maven, che Editora si rifiuta di avviare. Un language server che continua
ad arrestarsi in modo anomalo, o le cui richieste falliscono, è un avviso con un
pulsante **Installa…** che lo reinstalla e un pulsante **Riavvia il server**, che
riavvia solo quel server; lo stesso vale per un server che questa finestra ha
smesso di riavviare dopo continui arresti anomali, e per un server Node.js
(bash-language-server, Pyright, i server JSON, YAML e gli altri server npm)
quando non si trova nessun `node`. Le righe dei server installati con npm
mostrano la versione del pacchetto installato. Un language server che termina
appena avviato mostra ciò che ha stampato, invece di *OK*; per lemminx su un
Linux con glibc anteriore alla 2.34, vedi
[Installare lemminx](/docs/xml#installing-lemminx). Un server che continua a
fallire mentre esegue un comando che hai impostato nelle Impostazioni non ha
**Installa…**, perché installare non cambierebbe quel comando: il suo
suggerimento dice di correggere il comando o di svuotarlo per usare quello
predefinito, poi fare clic su **Riavvia il server**.

La riga **HTML** avvisa quando la copia di vscode-langservers-extracted in uso
non riesce a caricare le librerie di TypeScript, il che accade con qualsiasi
copia installata con npm per conto proprio: il JavaScript in `<script>` non ha
allora né DOM né libreria standard, nulla si completa dopo `document.` e non c'è
aiuto sui parametri. **Installa aggiornamento** installa la copia di Editora, che le ha, e un
comando HTML vuoto la usa. Un comando che è solo il testo predefinito
(`vscode-html-language-server --stdio`) conta come vuoto, quindi Installa aggiornamento viene
offerto anche per esso. Quando il comando HTML è tuo, il suggerimento dice di
svuotarne il comando nelle Impostazioni, poi fare clic su Installa aggiornamento. La copia di
Editora compare nella riga con il suo programma, come
*vscode-html-language-server --stdio (copia di Editora)*, invece che con il suo
lungo percorso nella cartella di configurazione. Vedi
[Installarlo](/docs/html-language-server#installing-it).

La riga **Node.js** conta i server installati con npm aperti (HTML, CSS, JSON,
YAML, Bash, Pyright…) come bisognosi di Node.js, non solo JavaScript e
TypeScript. Quando manca e uno di essi ne ha bisogno, il suggerimento nomina quel
server, oppure, quando ne hanno bisogno più server, li nomina e dice che sono
script Node.js, e dice di installare Node.js o di sceglierne uno nella scheda
**Node.js** in **Impostazioni → Strumenti di build**. La riga di un server che non
può avviarsi senza Node.js dice lo stesso: installa Node.js (o avvia Editora dove
si trova nel `PATH`), oppure scegline uno in Impostazioni → Strumenti di build →
Node.js, poi fai clic su **Riavvia il server**.

La riga **TypeScript / JavaScript** mostra il TypeScript usato dal server e dove
si trova. Avvisa quando quel TypeScript è la versione 6 o successiva: TypeScript 6
tralascia `@types/node` e gli altri pacchetti `@types` installati a meno che un
tsconfig li elenchi, e TypeScript 7 non ha `tsserver`, quindi il server non può
avviarsi su di esso. **Installa aggiornamento…** installa il TypeScript 5.9 di Editora, che il
server poi usa. Quando il comando del server è tuo, il suggerimento dice di usare
invece **Installa…** nella scheda TypeScript in Impostazioni → LSP; il tuo comando
usa allora il TypeScript di Editora. Vedi
[Le funzioni TypeScript sono spente o mostrano falsi errori](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors).


## ESLint, Prettier e Biome

Per un progetto con un `package.json` nella radice, **Formattazione e linting**
ha una riga **ESLint**, una **Prettier** e una **Biome**. Ciascuna legge lo
strumento dai `node_modules` del progetto e la sua versione dal `package.json`
dello strumento; non viene eseguito nulla.

- **OK**: lo strumento è installato e la cartella è attendibile. La riga mostra
  la sua versione e il suo percorso.
- **Non installato** (non contato): il progetto non ha una configurazione
  ESLint, oppure non usa Prettier o Biome.
- **Avviso**: il progetto ha una configurazione (o Prettier tra le dipendenze, o
  lo strumento scelto come **Formattatore**) ma lo strumento non è installato;
  esegui `npm install` nel progetto. Oppure lo strumento è installato ma la
  cartella non è attendibile, e gli strumenti girano solo nelle cartelle
  attendibili.
- **Disattivato**: **Controlla con ESLint** è spento nelle Impostazioni (solo la
  riga ESLint).

Il loro pulsante **Impostazioni…** apre Impostazioni → LSP; vedi
[ESLint](/docs/javascript-typescript#eslint) e
[Formattare JavaScript e TypeScript](/docs/javascript-typescript#formatting-javascript-and-typescript).

## Installa aggiornamento… per i server più vecchi di quelli di Editora

Editora installa alcuni server e strumenti esattamente alla versione con cui è
testato: jdtls (Java), il debugger JavaScript (js-debug), lemminx (XML), il server
Maven `pom.xml` (lemminx-maven), gls (Groovy), Metals (Scala), il server Kotlin,
clojure-lsp, bash-language-server, vscode-langservers-extracted (i server HTML,
CSS e JSON), ShellCheck e shfmt. Un Editora più recente può passare a una
versione più recente di uno di essi. Quando la copia che hai è più vecchia di
quella con cui è testato questo Editora, la sua riga in Doctor è un avviso che
nomina entrambe le versioni, e il suo pulsante **Installa…** diventa
**Installa aggiornamento…**.

**Installa aggiornamento…** scarica la versione con cui Editora è testato, sostituisce la
vecchia copia e riavvia il server su di essa. Se il download fallisce, il server
riparte sulla vecchia copia. Anche Installa… nelle Impostazioni sostituisce la
copia di Editora quando si sa che è più vecchia.

Cosa dice l'avviso dipende da chi possiede la copia:

- **L'ha installata Editora.** Per esempio *Editora ha installato 0.10.0; questa
  versione di Editora è testata con 0.11.0.* Installa aggiornamento la sostituisce.
- **Installata da un Editora precedente.** Editora registra la versione di ogni
  copia che installa. Per una copia senza registrazione, Doctor legge la versione
  dai suoi file, o da ciò che il programma stampa, dove può. Dove non riesce a
  dirlo (un server Kotlin di un Editora precedente, per esempio), la riga dice
  che la copia potrebbe essere più vecchia e offre Installa aggiornamento, che installa la
  versione testata.
- **La tua copia è più vecchia.** Un language server che hai installato tu, o
  uno ShellCheck o shfmt trovato nel tuo `PATH`: Installa aggiornamento installa la copia di
  Editora e usa quella, e la tua copia resta dov'è. Doctor avvisa della tua copia
  solo quando riesce a stabilirne la versione; altrimenti la riga resta OK.
- **Un percorso di ShellCheck o shfmt impostato nelle Impostazioni.** Ricevi
  l'avviso ma non Installa aggiornamento, perché le Impostazioni indicano quella copia di
  proposito. Aggiorna quella copia da te, oppure svuota il percorso in
  **Impostazioni → LSP** per usare quella di Editora.

bash-language-server è un pacchetto npm globale, non una copia nella cartella di
Editora. La sua riga avvisa quando è più vecchio della 5.7, la versione più
vecchia che funziona bene con Editora, e Installa aggiornamento installa la 5.8.1 testata.

vscode-langservers-extracted viene installato con npm in `plugins/lsp/web` nella
cartella di configurazione di Editora, alla 4.10.0. Per una copia tua, Doctor
legge la versione dal suo `package.json`.

## Cerca versioni più recenti

Molti altri server e strumenti Editora li installa alla loro ultima versione,
quindi non c'è una versione testata con cui confrontarli. **Cerca versioni più
recenti**, nell'intestazione di Doctor, chiede a dove ciascuno è pubblicato (npm,
il proxy dei moduli Go, GitHub e HashiCorp) la sua ultima versione. Copre Pyright,
i server YAML, Dockerfile, TOML e Astro, gopls, clangd, lua-language-server,
tinymist, terraform-ls e la CLI di Mermaid (`mmdc`), e solo quelli installati e
funzionanti. typescript-language-server non viene cercato: Editora lo installa
alla 5.3.0 con TypeScript 5.9.3 (vedi
[TypeScript e JavaScript](/docs/javascript-typescript#language-server)), e
**Installa…** sostituisce la copia di Editora quando è più vecchia di così.

Non si cerca nulla finché non fai clic sul pulsante: aprire Doctor o fare clic su
**Aggiorna** non chiede mai versioni più recenti. La barra di stato dice poi cosa
ha trovato il controllo: versioni più recenti per alcuni dei tuoi language server
e strumenti, che sono tutti alla loro ultima versione, oppure che alcuni non è
stato possibile controllarli (quando sei offline, per esempio).

Una riga con una versione più recente passa in **Aggiornamenti disponibili**,
sotto **Da sistemare**, e il riepilogo vi rimanda. La riga resta OK, dice quale
versione è installata e quale è l'ultima, e ha un pulsante **Installa aggiornamento…** che
installa l'ultima versione. Editora conserva ciò che il controllo ha trovato
finché non chiudi la finestra, quindi un Aggiorna mostra ancora il gruppo.

I server e gli strumenti a versione fissata [descritti sopra](#update-for-servers-older-than-editoras)
non vengono mai cercati: una nuova versione di Editora porta le loro versioni più
recenti, e **Installa aggiornamento…** sulle loro righe le installa. Nemmeno i server che un
toolchain tiene aggiornati, come rust-analyzer tramite rustup, vengono cercati.
