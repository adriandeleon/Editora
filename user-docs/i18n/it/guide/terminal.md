---
title: Terminale
description: "Shell su questa macchina, su un host remoto, in un container o in WSL, con integrazione con la shell, ricerca nella cronologia, collegamenti cliccabili e programmi eseguiti o sottoposti a debug in una scheda."
source: 05085f5a6a11
---

La finestra strumenti **Terminale** esegue shell all'interno di Editora, una per scheda, in
basso nella finestra: sul tuo computer, oppure dove vengono eseguiti i comandi di un progetto,
su un [host remoto](#terminals-on-a-host-in-a-container-or-in-wsl), in un dev
container o in una distribuzione WSL. Un terminale con il focus possiede la tastiera, quindi
Ctrl+C, Escape e le scorciatoie della tua shell funzionano come in qualsiasi terminale.
I suoi colori seguono il tema dell'editor a meno che tu non
[scelga un tema per il terminale](#colors-and-font), il suo carattere è quello dell'editor, e un
Ctrl+clic (⌘-clic su macOS) su un nome di file nell'output apre quel file
nell'editor.

## Aprire un terminale

**Finestra strumenti: Terminale** (`tool.terminal`) mostra la finestra strumenti e avvia una
shell se non ce n'è nessuna in esecuzione. Quando il Terminale è aperto ma la tastiera è
altrove, porta la tastiera nel terminale; eseguilo dall'interno del
terminale per nascondere la finestra. Le shell di un Terminale nascosto continuano a funzionare, e il
successivo comando di attivazione le riporta in vista. Il menu Finestra contiene **Terminale** e **Nuovo
terminale**, e il menu File contiene **Apri terminale qui**.

![La finestra strumenti Terminale sotto l'editor, mentre esegue git status --short e git log --oneline nella cartella del progetto](/screenshots/docs/terminal.png "La finestra strumenti Terminale, avviata nella cartella del progetto.")

| Azione | Comando | Emacs | IntelliJ IDEA | VS Code, CUA, Sublime Text |
| --- | --- | --- | --- | --- |
| Mostra, attiva o nascondi il Terminale | `tool.terminal` | `M-0` | Alt+F12 (⌥F12 su macOS) | Ctrl+\` |
| Apri un altro terminale | `terminal.new` | (palette) | (palette) | Ctrl+Shift+\` |
| Torna all'editor, lasciando aperto il Terminale | `terminal.focusEditor` | Shift+Escape | Shift+Escape | Shift+Escape |
| Chiudi il terminale selezionato | `terminal.close` | (palette) | (palette) | (palette) |
| Cerca nel terminale selezionato | `terminal.find` | (palette) | (palette) | (palette) |
| Scheda del terminale successiva o precedente | `terminal.next`, `terminal.previous` | (palette) | (palette) | (palette) |
| Rinomina la scheda selezionata | `terminal.rename` | (palette) | (palette) | (palette) |
| Sposta la scheda selezionata a sinistra o a destra | `terminal.moveTabLeft`, `terminal.moveTabRight` | (palette) | (palette) | (palette) |

Ctrl+\` è il tasto Control anche su macOS, come in VS Code. Esegui i comandi
segnati con (palette) dalla palette dei comandi, che funziona anche dall'interno di un
terminale (vedi [Tasti](#keys)). All'interno di un terminale, la ricerca, il cambio di scheda e
lo spostamento delle schede hanno anche tasti propri, uguali in ogni mappatura: vedi
[I tasti propri del terminale](#the-terminals-own-keys). Anche il **+** all'estremità destra
della barra delle schede apre un altro terminale.

Un Terminale lasciato aperto quando Editora si chiude è di nuovo aperto all'avvio successivo, con
una nuova shell; si avvia senza togliere la tastiera all'editor.

## Schede del terminale

Ogni scheda ha un'etichetta che indica dove viene eseguita la sua shell (**Locale**, oppure il nome dell'host,
del container o della distribuzione). Il suo titolo è quello che imposta la shell o il suo
programma; altrimenti, mentre la shell esegue qualcosa, il nome di quel programma
(`vim`, `npm`, `ssh`); altrimenti il nome della sua cartella corrente. Puntando sulla scheda
si vede la cartella completa. Le schede con lo stesso titolo sono numerate: `project`,
`project (2)`. Il nome del programma viene letto su questo computer, quindi una scheda su un host,
in un container o in WSL mostra invece la sua cartella.

Il menu contestuale di una scheda contiene **Rinomina scheda…**, **Nuovo terminale**, **Chiudi**,
**Chiudi le altre schede**, **Chiudi le schede a destra**, **Sposta scheda a sinistra**,
**Sposta scheda a destra** e [**Sposta nell'editor**](#a-terminal-in-an-editor-tab).
**Terminale: Chiudi gli altri terminali** (`terminal.closeOthers`) e **Terminale:
Chiudi i terminali a destra** (`terminal.closeRight`) fanno lo stesso dalla
palette. Una scheda rinominata mantiene il suo nome qualunque cosa imposti la shell;
rinominarla con un nome vuoto le restituisce il titolo della shell. Trascina una scheda
per la sua intestazione per spostarla.

Quando un programma fa suonare il campanello in una scheda che non vedi, la scheda resta segnata finché
non la guardi. Anche una [notifica](#notifications-and-the-clipboard) di un
programma la segna, nel colore di accento.

Una scheda si chiude quando fai clic sulla sua **✕**, esegui **Terminale: Chiudi terminale**, oppure quando la
shell termina (`exit`, o Ctrl+D a un prompt vuoto). Quando l'ultima shell termina
o la sua scheda si chiude, la finestra strumenti Terminale si nasconde e l'editor riprende
la tastiera. Chiudere la finestra termina le sue shell. Chiudere una scheda, una finestra o
Editora mentre una shell sta eseguendo un programma
[chiede prima](#closing-a-busy-terminal).

## Un terminale in una scheda dell'editor

**Sposta nell'editor**, nel menu contestuale di una scheda del terminale, nel menu Finestra
o come **Terminale: Sposta nell'editor** (`terminal.moveToEditor`), mostra il
terminale selezionato come scheda dell'editor accanto ai tuoi file, come fa il terminale
di IntelliJ. La sua shell continua a funzionare e conserva ciò che ha stampato. Senza terminali aperti,
Sposta nell'editor ne apre uno nuovo nell'editor.

Il menu contestuale della scheda dell'editor la rinomina, la chiude o la rimette a posto con
**Sposta nella finestra Terminale** (`terminal.moveToToolWindow`), che apre il
Terminale con quella scheda selezionata. Chiuderla chiede prima quando la sua shell sta eseguendo
qualcosa, come nella finestra strumenti, e chiudere la finestra la elenca insieme alle
altre.

## Apri terminale qui

**Apri terminale qui** apre una nuova scheda del terminale in una determinata cartella. Si trova nel
menu contestuale di una scheda, nel menu contestuale dell'albero del progetto, nel
menu della barra di navigazione e nel menu File, ed è il comando **File: Apri terminale
qui** (`file.openTerminal`), che usa la cartella del file attivo. Su una
cartella nell'albero del progetto usa quella cartella; su un file, la cartella del file.
Se la finestra strumenti Terminale non aveva ancora una shell, si apre solo con quella scheda, non
con una seconda shell nella cartella del progetto accanto.

Per usare invece l'app terminale del sistema, attiva **Impostazioni → Terminale →
«Apri terminale qui» usa il terminale di sistema**. Apri terminale qui avvia allora
l'applicazione terminale del sistema, e la finestra strumenti Terminale non viene toccata.

Su un file o una cartella di un [progetto remoto](/docs/remote), Apri terminale qui
apre un terminale su quell'host, in quella cartella, qualunque cosa dica l'impostazione
del terminale di sistema. In [modalità UI semplice](/docs/workspace-layout#focus-modes) i menu contestuali
ridotti lo omettono; il comando funziona comunque.

Per una [distribuzione](/docs/deployments), **Esegui → Distribuzione → Apri terminale nella
distribuzione** (`deploy.terminal`) apre una scheda sull'host, nella cartella della
distribuzione.

## Dove si avvia una shell

Una nuova shell avviata dalla finestra strumenti Terminale, invece che da Apri
terminale qui, si avvia nel primo di questi che si applica:

1. La cartella del progetto: su questo computer, o sul suo host per un
   [progetto remoto](/docs/remote).
2. La cartella del file attivo, quando è un file su questo computer.
3. La tua cartella home.

Su questo computer la shell è quella indicata da **Impostazioni → Terminale → Shell**,
oppure la tua:

- **macOS e Linux:** la tua shell di login (`$SHELL`), avviata come shell di login
  così legge il tuo profilo. Senza `$SHELL` è zsh su macOS e bash su
  Linux, altrimenti `sh`.
- **Windows:** PowerShell 7 (`pwsh`) quando è installato, altrimenti Windows
  PowerShell, altrimenti il prompt dei comandi (`%COMSPEC%`, `cmd.exe`).

L'impostazione accetta un percorso o un programma nel tuo `PATH`, seguito da eventuali
argomenti, come `/bin/bash --norc` o `pwsh -NoLogo`. Una shell indicata senza
argomenti si avvia come shell di login (su Windows, solo bash e zsh lo fanno). Quando
la shell indicata non si trova o non può essere eseguita, il terminale avvia invece la tua shell
e la barra di stato spiega perché.

La shell viene eseguita con le stesse aggiunte al `PATH` dei programmi che Editora esegue, e
con `TERM=xterm-256color`, `COLORTERM=truecolor`, `TERM_PROGRAM=Editora` e
`TERM_PROGRAM_VERSION` impostate.

## Terminali su un host, in un container o in WSL

Una cartella i cui comandi vengono eseguiti altrove ha anche il suo terminale lì: il
terminale di un progetto remoto è una shell sul suo host SSH, e una cartella i cui strumenti
vengono eseguiti in un [dev container](/docs/remote#tools-in-a-container) o in una
[distribuzione WSL](/docs/remote#tools-in-wsl-windows) ha una shell al suo interno.
L'etichetta della scheda indica l'host, il container o la distribuzione, così puoi capire a
colpo d'occhio dove verrà eseguito un comando. Fanno parte di [File remoti (SFTP)](/docs/remote),
che è in Beta.

- **È un vero terminale.** vim, htop, less e il ridimensionamento funzionano, come in `ssh`.
- **È la shell di login dell'account su quella macchina**: `$SHELL`, altrimenti bash, altrimenti sh.
  Impostazioni → Terminale → Shell indica un programma su questo computer, quindi non viene mai
  inviata a un host.
- **Solo nei posti consentiti.** Un terminale esegue comandi lì, quindi si apre solo
  dove Editora può eseguire comandi: un host che hai
  [consentito](/docs/remote#allowing-a-host-to-run-commands), oppure un
  [container](/docs/remote#allowing-a-container) o una
  [distribuzione](/docs/remote#allowing-a-distribution) consentiti. È lo stesso permesso
  che usano Esegui, Git e i language server.
- **Si apre senza bloccare la finestra.** La scheda dice *Connessione a …*
  finché la shell non è pronta.
- **Ogni terminale su un host SSH usa uno dei canali della connessione per i
  programmi di lunga durata**, come fa un'esecuzione o un language server. Quando sono tutti
  in uso, aprirne un altro lo segnala; chiudi prima un terminale o ferma un programma.

**Quando la connessione cade**, l'host termina la shell e i programmi in
primo piano, come quando cade una sessione `ssh`. I programmi avviati con
`nohup` o all'interno di tmux o screen sopravvivono. La scheda conserva ciò che ha stampato sotto un
banner **Connessione persa** con **Riconnetti**, che avvia una nuova shell nella
stessa cartella appena la connessione torna.

In un container o in WSL non c'è una connessione da perdere: quando il container si ferma,
la shell termina e la sua scheda si chiude. Chiudere un terminale termina anche la shell all'interno del
container.

## Integrazione con la shell

Con bash o zsh, il terminale sa dove si trova la shell e dove ogni comando
inizia e finisce. Editora avvia la shell con un suo piccolo script che
esegue prima i tuoi soliti file di avvio (`~/.bash_profile`, `~/.zshrc` e gli
altri), così il prompt, gli alias e il `PATH` sono quelli di sempre, e nessuno dei tuoi
file viene modificato. Funziona allo stesso modo su un host, in un container e in WSL,
dove lo script è conservato in `~/.cache/editora`.

Cosa ti offre:

- **La scheda segue la cartella della shell**, su qualsiasi macchina, e i percorsi relativi
  nell'output aprono il file giusto (vedi
  [Aprire file e collegamenti](#open-files-and-links-from-the-output)).
- **Nuovo terminale qui** nel menu contestuale del terminale apre un'altra scheda nella
  cartella corrente della shell.
- **Salta tra i prompt** con **Ctrl+Shift+Up** e **Ctrl+Shift+Down**
  (**⌘↑** e **⌘↓** su macOS), per tornare indietro a dove è iniziato ogni comando.
- **Copia l'output dell'ultimo comando** nel menu contestuale copia ciò che l'ultimo
  comando ha stampato. La voce c'è solo quando la shell ha segnato i suoi
  prompt.

È attiva per impostazione predefinita; disattivala con **Impostazioni → Terminale → Integrazione
con la shell**, che si applica dal prossimo terminale che apri. Un terminale
si avvia senza di essa:

- con altre shell, come fish o PowerShell;
- con un bash o zsh eseguito direttamente su Windows, come Git Bash (un terminale
  WSL ce l'ha);
- quando **Impostazioni → Terminale → Shell** passa alla shell argomenti propri,
  come `/bin/bash --norc`. Solo una shell indicata da sola, o con il solo `-l`,
  la riceve.

## Cercare nel terminale

**Ctrl+Shift+F** (**⌘F** su macOS), **Terminale: Trova** (`terminal.find`) o
**Trova…** nel menu contestuale del terminale apre una barra di ricerca sopra il
terminale. Ogni corrispondenza nella cronologia e sullo schermo viene evidenziata, e
quella corrente parte dalla corrispondenza più recente:

- **Enter** va alla corrispondenza successiva verso l'alto, verso l'output più vecchio, e **Shift+Enter**
  verso il basso. Entrambi ricominciano dall'altro capo.
- **Aa** distingue maiuscole e minuscole.
- **Escape** chiude la barra e restituisce la tastiera alla shell.

La barra conta le corrispondenze, fino a 1.000; oltre dice *1000+* e mantiene
le più recenti. Le corrispondenze restano sul loro testo mentre scorre altro output. Il testo
selezionato su una riga, quando c'è, è quello con cui la barra parte.

![La finestra strumenti Terminale dopo git log --oneline, con la barra di ricerca aperta sopra: map digitato, ogni corrispondenza evidenziata negli oggetti dei commit, 4 di 4, un interruttore Aa, frecce su e giù e un pulsante di chiusura](/screenshots/docs/terminal-find.png "La ricerca nel terminale evidenzia ogni corrispondenza nella cronologia e le conta.")

## Tasti

Mentre un terminale ha il focus, i tasti vanno alla shell, non a Editora:

- **Ctrl+C** interrompe il programma in esecuzione, **Ctrl+W** elimina una parola e
  **Ctrl+R** cerca nella cronologia della shell.
- **Escape** raggiunge vim, less e altri programmi a schermo intero. **Shift+Escape**
  (`terminal.focusEditor`) è il modo per tornare all'editor senza chiudere
  il Terminale.
- Le sequenze di tasti appartengono alla shell: nella mappatura Emacs, `C-x` e le
  sequenze `M-g …` all'interno del terminale sono di Emacs o di readline, non
  di Editora.

Solo pochi comandi raggiungono ancora Editora da un terminale. Per impostazione predefinita sono:

- gli interruttori delle finestre strumenti (`tool.*`), così puoi aprire l'albero del progetto o nascondere
  il Terminale senza lasciarlo;
- la palette dei comandi (`palette.show`);
- Cerca ovunque (`search.everywhere`);
- i comandi del terminale (`terminal.*`).

Anche quelli raggiungono Editora solo con un tasto che una shell non usa, come una
combinazione Ctrl+Shift o Alt+Shift, Ctrl+\` o Alt+F12. Un tasto che una shell usa va alla
shell qualunque cosa gli assegni la mappatura: un semplice Ctrl+lettera, Ctrl+cifra,
Alt+lettera o Alt+cifra, e qualsiasi tasto senza Ctrl o Alt, tasti F compresi. Così
Ctrl+K di IntelliJ, Ctrl+B e F1 di VS Code, `M-1` … `M-9` della mappatura Emacs
e le finestre strumenti Alt+1 … Alt+9 di IntelliJ vanno alla shell. Un comando passa
solo quando la sua scorciatoia è una singola combinazione.

Dei comandi nell'elenco, due tipi passano con qualsiasi tasto:

- i comandi propri del Terminale (`tool.terminal` e `terminal.*`), così c'è
  sempre una via d'uscita: `M-0` nella mappatura Emacs e Shift+Escape in ogni
  mappatura funzionano dall'interno di un terminale;
- `M-x` della mappatura Emacs, che apre la palette dei comandi da un terminale.

Su macOS, anche ogni scorciatoia con ⌘ raggiunge Editora, che sia nell'elenco o no, dato che una shell
non usa ⌘. I tasti ⌘ propri del terminale, qui sotto, restano al terminale.

Cambia l'elenco in **Impostazioni → Terminale → Comandi che raggiungono Editora**:
voci separate da virgole, dove una voce è un id di comando, oppure termina con `.*`
per coprire ogni comando che inizia così. Una voce può anche essere un tasto,
scritto come lo scrivono le mappature di Editora, ad esempio `M-1`: quel tasto raggiunge allora
Editora qualunque sia il comando a cui è assegnato. Ogni altro tasto resta alla shell.
Le modifiche si applicano ai terminali aperti.

### I tasti propri del terminale

Questi appartengono al terminale stesso, in ogni mappatura, e non raggiungono né la
shell né la mappatura di Editora:

| Azione | Linux e Windows | macOS |
| --- | --- | --- |
| Copia la selezione | Ctrl+Shift+C, Ctrl+Insert | ⌘C |
| Incolla | Ctrl+Shift+V, Shift+Insert | ⌘V |
| [Trova](#find-in-the-terminal) | Ctrl+Shift+F | ⌘F |
| [Salta al prompt precedente o successivo](#shell-integration) | Ctrl+Shift+Up, Ctrl+Shift+Down | ⌘↑, ⌘↓ |
| Scheda del terminale successiva o precedente | Ctrl+PageDown, Ctrl+PageUp | Ctrl+PageDown, Ctrl+PageUp |
| Sposta la scheda selezionata a destra o a sinistra | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp |
| Scorri la cronologia di una pagina in su o in giù | Shift+PageUp, Shift+PageDown | Shift+PageUp, Shift+PageDown |
| Scorri all'inizio della cronologia, o torna al prompt | Shift+Home, Shift+End | Shift+Home, Shift+End |

I tasti della cronologia scorrono la cronologia del terminale. In un programma a schermo intero
come vim o less, che non ha cronologia, vanno al programma.

### Programmi che chiedono più tasti

Normalmente un terminale non distingue alcuni tasti: Ctrl+I è Tab, Ctrl+M è Enter,
ed Escape è l'inizio di ogni tasto Alt. I programmi che conoscono il **protocollo
tastiera di kitty**, come Neovim, Helix, fish e nushell, chiedono al terminale
tasti non ambigui, e il terminale di Editora li fornisce: Escape da solo,
Ctrl+I distinto da Tab, Shift+Enter come tasto a sé e, quando il programma
lo chiede, ripetizioni e rilasci dei tasti. Non serve attivare nulla. Un programma che
non lo chiede, e la tua shell al suo prompt, ricevono i soliti tasti del terminale, e la
richiesta di un programma a schermo intero termina con esso.

### Alt e Option

Su Linux e Windows, Alt è il tasto Meta della shell: Alt+B e Alt+F si spostano per
parole in readline, come `M-b` e `M-f`. Su macOS, Option digita i caratteri
che il layout della tastiera gli assegna, come @ [ ] { } in molti layout. Attiva
**Impostazioni → Terminale → Tasto Option come Meta (macOS)** per fare invece di Option il
tasto Meta della shell.

### Copiare e incollare

I comandi Copia e Incolla propri del terminale sono **Ctrl+Shift+C** e **Ctrl+Shift+V**
(**⌘C** e **⌘V** su macOS), e **Ctrl+Insert** e **Shift+Insert** come in
altri terminali. I semplici Ctrl+C e Ctrl+V appartengono alla shell. In un programma che
legge il mouse, come htop, vim o tmux, tieni premuto **Shift** per selezionare il testo
invece di fare clic nel programma.

Selezionare il testo:

- **Trascina** per selezionare. La selezione termina sul bordo tra i caratteri
  più vicino al puntatore, e ciò che è evidenziato è esattamente ciò che viene copiato.
- Il **doppio clic** seleziona una parola e il **triplo clic** una riga.
- **Trascina oltre il bordo superiore o inferiore** del terminale per scorrere la cronologia mentre
  selezioni; più il puntatore è lontano, più scorre velocemente.
- **Alt+trascinamento** (**Option+trascinamento** su macOS) seleziona un blocco di colonne, come
  una colonna di `ls -l`; viene copiato una riga per linea. Dove il desktop
  sposta le finestre con Alt+trascinamento, come fanno GNOME e KDE, usa **Ctrl+Alt+trascinamento**.
- Digitare non cancella la selezione, così puoi digitare un comando sotto una
  selezione dell'output sopra di esso. La selezione scompare quando il testo sotto di essa
  viene ridisegnato, e resta sul suo testo quando ridimensioni il terminale.
- **Impostazioni → Terminale → Copia alla selezione** copia una selezione negli appunti
  appena la fai.

Su Linux, una selezione è anche la *selezione primaria* che le altre app Linux incollano
con il pulsante centrale del mouse, e un **clic centrale** nel terminale incolla la
selezione primaria. Questo usa `wl-copy` e `wl-paste` su Wayland, oppure `xclip` o
`xsel` su X11; senza di essi, e su macOS e Windows, un clic centrale incolla
gli appunti.

Il menu contestuale del terminale contiene Copia, Incolla, Seleziona tutto, Copia l'output dell'ultimo
comando, Cancella cronologia, Nuovo terminale qui e Trova…, e, su un collegamento, Apri
collegamento e Copia indirizzo del collegamento (vedi
[Aprire file e collegamenti](#open-files-and-links-from-the-output)). Cancella
cronologia elimina la cronologia e mantiene ciò che è sullo schermo.

Un incolla è testo, mai sequenze di tasti: i caratteri di controllo negli appunti vengono
scartati, quindi un incolla non può eseguire un comando da solo né terminare in anticipo il bracketed
paste di bash. Incollare più righe in un programma che eseguirebbe ogni riga appena
arriva, come `sh`, un REPL o una vecchia shell remota, chiede prima, con
**Annulla** come predefinito. bash e zsh segnano un incolla e non chiedono mai. **Non chiedere
più** nella domanda disattiva **Impostazioni → Terminale → Conferma incolla
di più righe**.

## Aprire file e collegamenti dall'output

Tieni premuto **Ctrl** (**⌘** su macOS) e punta su un nome di file, un percorso o un URL nell'output
del terminale: viene sottolineato quando può essere aperto. Fai clic per aprirlo:

- **Un file** si apre nell'editor. Una posizione dopo di esso, come la stampano compilatori, test
  runner e stack trace (`src/Main.java:42` o
  `src/Main.java:42:7`), mette il cursore su quella riga e colonna.
- **Una cartella** viene mostrata nell'albero del progetto.
- **Un URL** (`http`, `https`, `ftp`, `ftps` o `mailto`) si apre nel browser
  o nell'app di posta. Un URL `file://` viene trattato come il percorso che indica, compreso uno
  che nomina questo computer, come li scrive `ls --hyperlink`.

Un percorso relativo viene letto rispetto alla cartella corrente della shell, quindi un nome semplice di
`ls` o un percorso di `grep -n` funziona così come è stampato. Su un host, è un percorso sull'host,
e il file si apre da lì. Viene sottolineato solo un percorso che
esiste, così le parole comuni non diventano mai collegamenti. Su un collegamento, il menu
contestuale del terminale contiene **Apri collegamento**, che fa lo stesso del clic, e
**Copia indirizzo del collegamento**.

**I collegamenti ipertestuali stampati dai programmi** funzionano allo stesso modo. Strumenti come
`ls --hyperlink`, gcc e git possono segnare un testo come collegamento a un indirizzo di loro
scelta (collegamenti ipertestuali OSC 8); Ctrl+clic apre quell'indirizzo. Quando il testo
non è l'indirizzo stesso, puntarci con Ctrl premuto mostra prima l'indirizzo
reale. Si aprono solo i collegamenti `http`, `https`, `ftp`, `mailto` e `file`.

Un semplice clic non apre mai un collegamento: avvia una selezione, oppure va a un programma
come vim o tmux che legge il mouse.

## Notifiche e appunti

**Notifiche.** Un programma può chiedere una notifica del desktop, come fa una lunga
build o un'esecuzione di test quando finisce; Editora comprende le due forme
comuni, OSC 9 e OSC 777. Per esempio:

```sh
make; printf '\e]777;notify;make;finished\a'
```

La scheda della notifica viene segnata se non la vedi, e la notifica
raggiunge il desktop a meno che tu non stia guardando quel terminale nella finestra
attiva. Viene mostrata con `notify-send` su Linux (o direttamente tramite il
servizio di notifiche del desktop quando quello strumento non è installato), con il
Centro Notifiche su macOS, e come notifica popup su Windows. Un terminale pubblica al
massimo una notifica ogni due secondi; le altre segnano solo la sua scheda. Disattiva la
parte del desktop con **Impostazioni → Terminale → Notifiche del desktop**.

**Gli appunti.** Un programma può mettere testo negli appunti (OSC 52), che è
il modo in cui tmux e gli editor da terminale copiano via SSH. Un programma non può mai leggere gli
appunti: una richiesta del genere resta senza risposta. Disattiva le scritture con **Impostazioni →
Terminale → Consenti ai programmi di copiare negli appunti**.

## Digitare su una connessione lenta

Su un collegamento lento a un host, ciò che digiti compare subito, attenuato, prima che la
shell lo ripeta, e viene sostituito dall'eco reale quando arriva. Questa è la
**digitazione anticipata**. Si attiva solo quando l'eco impiega più di 100 ms, quindi una shell su
questo computer non ne è mai influenzata, e resta fuori dai programmi a schermo intero
come vim. Disattivala con **Impostazioni → Terminale → Digitazione anticipata**.

## Eseguire e fare il debug di programmi in un terminale

I programmi che disegnano sullo schermo, leggono singoli tasti o chiedono una password hanno bisogno di
un vero terminale, che le console di esecuzione e di debug non sono. Per questi:

- L'opzione **Console:
  Esegui in una scheda Terminale** di una [configurazione di esecuzione](/docs/run-debug#run-configurations) esegue il suo programma nella finestra strumenti Terminale. Un
  passaggio prima dell'avvio viene comunque eseguito nella console di esecuzione.
- **Esegui il programma in una scheda Terminale**, nella scheda **Programmi in debug**
  di **Impostazioni → Debug**, fa lo stesso per un programma Java, Python o
  JavaScript di cui fai il debug. Richiede che sia attiva anche **Esegui il programma in debug nella
  console di debug (input del programma)**, accanto (vedi
  [Input del programma](/docs/debugging#program-input-in-the-debug-console)). La
  prima riga della console di debug indica la scheda in cui viene eseguito il programma.

Il programma viene eseguito dove viene eseguita la sua configurazione o il suo file: su questo computer,
sull'host del progetto, oppure nel suo container o nella sua distribuzione WSL. La sua scheda prende il nome
dalla configurazione o dal file, e il pulsante Arresta e la
striscia della finestra strumenti Esecuzione la seguono. Le variabili d'ambiente della configurazione prevalgono su quelle che
imposta il profilo di login, e una cartella di lavoro che non esiste fa fallire l'esecuzione, come
nella console.

Quando il programma termina, la scheda resta, con ciò che ha stampato e il suo codice di uscita
nell'angolo. L'esecuzione successiva della stessa configurazione prende il posto di quella scheda
invece di aprirne un'altra; un'esecuzione ancora in corso mantiene la sua scheda. Chiudere la scheda
mentre il programma è ancora in esecuzione chiede prima.

## Colori e carattere

Il terminale prende i suoi colori dal
[tema dell'editor](/docs/themes-fonts) attivo: il colore delle parole chiave del tema diventa il
rosso del terminale, il colore dei numeri il blu, e così via, con i colori di sfondo e del testo
dell'editor dietro e davanti. Cambiare tema ricolora
subito i terminali aperti.

Per dare al terminale colori propri, scegli uno schema in **Impostazioni →
Terminale → Tema**. **Tema dell'editor**, il predefinito, è il comportamento descritto sopra. Le
altre scelte sono schemi di colori fissi per il terminale, elencati sotto le intestazioni **Chiari** e
**Scuri**:

- **Editora Dark** ed **Editora Light**: i colori del terminale dei temi principali
  dell'editor, mantenuti qualunque cosa mostri l'editor
- **Solarized Dark** e **Solarized Light**
- **Dracula**
- **Nord**
- **Gruvbox Dark** e **Gruvbox Light**
- **One Half Dark** e **One Half Light**
- **Tango Dark** e **Tango Light**
- **Campbell**, il predefinito di Windows Terminal

Uno schema usa i sedici colori pubblicati dai suoi autori, così una shell appare come
in altri terminali con quello schema. Resta lo stesso quando cambi
tema dell'editor, così un editor chiaro può stare accanto a un terminale scuro. Scegliere uno
schema ricolora subito i terminali aperti. Il testo troppo tenue rispetto allo sfondo di uno schema
viene scurito o schiarito quanto basta per restare leggibile.

Il carattere è sempre quello dell'editor. **Impostazioni → Terminale → Dimensione del testo** imposta
la dimensione del terminale in modo indipendente; 0 mantiene la dimensione dell'editor. In entrambi i casi il
terminale segue lo zoom del testo dell'editor.

Le icone stampate da strumenti come `eza`, `lsd` e dai prompt powerline sono disegnate in un
[Nerd Font](https://www.nerdfonts.com): la versione Nerd Font del carattere dell'editor
quando è installata, altrimenti Symbols Nerd Font, incluso in
Editora, così le icone si vedono senza installare nulla. Le sue icone sono disegnate un
po' più larghe di un carattere, come le disegnano le versioni Nerd Font dei caratteri di testo;
i separatori powerline restano alla dimensione del testo.

## Chiudere un terminale occupato

Chiudere un terminale la cui shell sta eseguendo un programma, come una build o un
server, chiede prima e nomina il programma. **Annulla** è il predefinito; **Chiudi**
termina il programma insieme alla shell. Su un host, in un container o in WSL, Editora chiede a
quella macchina quali programmi sta eseguendo la shell; quando la macchina non
risponde entro pochi secondi, la scheda si chiude senza chiedere. Una scheda che esegue un
programma da Esegui o Debug chiede allo stesso modo mentre il programma è in esecuzione.

Chiudere una finestra, o uscire da Editora, chiede una sola volta per tutti i terminali che
stanno eseguendo programmi, elencando ogni scheda e ciò che esegue. Disattiva entrambe le domande
con **Impostazioni → Terminale → Chiedi prima di chiudere un terminale che sta eseguendo
un programma**.

## Impostazioni

**Impostazioni → Terminale** (sotto Linguaggi e strumenti), oppure **Terminale: Cambia
un'impostazione…** (`terminal.changeSetting`) per sceglierne una dalla palette:

| Impostazione | Predefinito | Cosa fa |
| --- | --- | --- |
| Shell | (vuoto) | La shell da avviare su questo computer, con eventuali argomenti. Vuoto usa la tua shell; vedi [Dove si avvia una shell](#where-a-shell-starts). |
| Integrazione con la shell | Attivo | Avvia bash e zsh con l'[integrazione con la shell](#shell-integration) di Editora. |
| Digitazione anticipata | Attivo | Mostra ciò che digiti prima che una shell lenta lo ripeta; vedi [Digitare su una connessione lenta](#typing-over-a-slow-connection). |
| «Apri terminale qui» usa il terminale di sistema | Disattivo | Disattivo: [Apri terminale qui](#open-terminal-here) apre una scheda nella finestra strumenti Terminale. Attivo: avvia l'applicazione terminale del sistema. |
| Tema | Tema dell'editor | I colori del terminale. Tema dell'editor segue il tema dell'editor; ogni altra scelta è uno schema di colori fisso. Vedi [Colori e carattere](#colors-and-font). |
| Dimensione del testo | 0 | La dimensione del testo del terminale, da 6 a 72. 0 usa la dimensione dell'editor. |
| Cursore | Blocco | Blocco, Sottolineato o Barra. |
| Lampeggia al carattere campanello | Attivo | Fa lampeggiare il terminale quando un programma fa suonare il campanello, e segna la sua scheda quando non è visibile. |
| Righe di cronologia | 5.000 | Righe di cronologia conservate sopra lo schermo, fino a 50.000. Ogni terminale può usare circa 1 MB ogni 1.000 righe. |
| Comandi che raggiungono Editora | `tool.*, palette.show, search.everywhere, terminal.*` | Vedi [Tasti](#keys). |
| Tasto Option come Meta (macOS) | Disattivo | Attivo: Option+tasto è il tasto Meta della shell. Disattivo: Option digita i caratteri del tuo layout. Vedi [Alt e Option](#alt-and-option). |
| Conferma incolla di più righe | Attivo | Chiede prima di incollare più righe in un programma che eseguirebbe subito ciascuna; vedi [Copiare e incollare](#copy-and-paste). |
| Copia alla selezione | Disattivo | Copia una selezione negli appunti appena viene fatta; vedi [Copiare e incollare](#copy-and-paste). |
| Consenti ai programmi di copiare negli appunti | Attivo | I programmi possono mettere testo negli appunti (OSC 52); vedi [Notifiche e appunti](#notifications-and-the-clipboard). |
| Notifiche del desktop | Attivo | La notifica di un programma raggiunge il desktop oltre a segnarne la scheda; vedi [Notifiche e appunti](#notifications-and-the-clipboard). |
| Chiedi prima di chiudere un terminale che sta eseguendo un programma | Attivo | Vedi [Chiudere un terminale occupato](#closing-a-busy-terminal). |

Tema, dimensione del testo, cursore, campanello, digitazione anticipata, l'elenco dei comandi, il tasto Option, la
domanda sull'incolla, la copia alla selezione, gli interruttori per appunti e notifiche e la
domanda alla chiusura si applicano ai terminali aperti. Shell, integrazione
con la shell e righe di cronologia si applicano dal prossimo terminale che apri.

## Limitazioni note

- **I prompt pensati per terminali scuri sono difficili da leggere con i temi chiari.** Alcuni
  temi del prompt, come *agnoster* di Oh My Bash, disegnano il testo nel colore
  predefinito su un segmento nero, che risulta scuro su scuro con un tema dell'editor chiaro.
  Nessuna tavolozza del terminale lo risolve; usa un tema del prompt adatto agli sfondi
  chiari, un tema dell'editor scuro o un
  [tema del terminale](#colors-and-font) scuro.
- Senza [integrazione con la shell](#shell-integration) (un'altra shell, un bash o
  zsh su Windows come Git Bash, un'impostazione Shell con argomenti propri,
  o l'impostazione disattivata), Editora legge la cartella corrente di una shell solo su Linux e macOS.
  Su Windows, i titoli delle schede allora non seguono la cartella, e solo i percorsi assoluti
  e gli URL nell'output diventano collegamenti, non i percorsi relativi. Un terminale su un host
  ha bisogno dell'integrazione con la shell anche solo per conoscere la cartella.
- Il `/bin/bash` di macOS è la versione 3.2, che non sa segnare dove inizia l'output
  di un comando: Copia l'output dell'ultimo comando richiede zsh o bash 4.4 o successivo.
- La ricerca trova corrispondenze all'interno di una riga dello schermo. Per essa, un testo andato a capo sulla
  riga successiva sono due righe.
- Le shell non sopravvivono a Editora: un Terminale di nuovo aperto all'avvio successivo ha nuove
  shell, senza l'output di quelle vecchie.
