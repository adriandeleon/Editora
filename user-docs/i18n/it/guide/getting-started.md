---
title: Per iniziare
description: "Installa Editora, apri il tuo primo file e impara le basi per lavorare con la tastiera."
source: a4694eb0183f
---

Installa Editora, apri una cartella o un file e impara la manciata di tasti che
lo rendono veloce.

## Installazione

Ogni versione ha pacchetti nativi che includono un proprio runtime Java, quindi
non c'è altro da installare. Scaricali dalla
[pagina delle versioni](https://github.com/adriandeleon/Editora/releases/latest) (o dal
pulsante che rileva il sistema operativo nella [home page](/)), oppure lascia che un gestore di pacchetti scarichi e
aggiorni Editora per te.

| Il tuo sistema | Scelta migliore | Funziona anche |
| --- | --- | --- |
| Mac con Apple Silicon | [Homebrew](#package-managers), oppure `Editora-<version>-macos-arm64.dmg` | |
| Mac Intel | `Editora-<version>-macos-x64.dmg` | |
| Windows x64 | `Editora-<version>-windows-x64.msi` | Il jar portabile |
| Debian, Ubuntu, Mint (x64) | Il [repository apt](#package-managers) | Il `.deb`, l'`.AppImage`, il `.tar.gz` |
| Fedora, RHEL, openSUSE (x64) | `Editora-<version>-linux-x64.rpm` | L'`.AppImage`, il `.tar.gz` |
| Qualsiasi altro Linux (x64) | L'`.AppImage` o il `.tar.gz` | Il jar portabile |
| Linux arm64 | `Editora-<version>-linux-arm64.tar.gz` | Il jar portabile |

Se hai già JDK 25, c'è anche un jar portabile per Linux x64, Linux
arm64 e Windows x64 (`Editora-<version>-linux-x64.jar` e così via), da eseguire con
`java -jar`; vedi il [riferimento della riga di comando](/docs/cli). Ogni jar è compilato per
la sua piattaforma, quindi prendi quello che corrisponde al tuo sistema.

### macOS

Scarica il `.dmg` per il tuo Mac (`macos-arm64` per Apple Silicon, `macos-x64`
per Intel), aprilo e trascina Editora in Applicazioni.

### Windows

Esegui il `.msi` (x64). Installa Editora per tutti gli utenti del computer, quindi
Windows chiede i diritti di amministratore. Il programma di installazione ti fa scegliere la cartella
e aggiunge un gruppo nel menu Start e un collegamento sul desktop.

### Linux

Scegli il formato adatto al tuo sistema. `.deb`, `.rpm` e `.AppImage` sono solo per x64;
il `.tar.gz` esiste per x64 e arm64. Su Debian e Ubuntu, il
[repository apt](#package-managers) installa lo stesso `.deb` e lo mantiene
aggiornato.

```bash
# Debian / Ubuntu: adds an `editora` command and a menu entry
sudo apt install ./Editora-<version>-linux-x64.deb

# Fedora / RHEL / openSUSE: adds a menu entry; the launcher is /opt/editora/bin/editora
sudo dnf install ./Editora-<version>-linux-x64.rpm

# AppImage: no install step
chmod +x Editora-<version>-linux-x64.AppImage
./Editora-<version>-linux-x64.AppImage

# Tarball (x64 or arm64): adds an `editora` command and a menu entry
tar xzf Editora-<version>-linux-x64.tar.gz && cd editora-x86_64
./install.sh          # per-user  -> ~/.local/editora  (+ ~/.local/bin/editora)
sudo ./install.sh     # system    -> /opt/editora       (+ /usr/local/bin/editora)
./install.sh --uninstall   # remove it again
```

Il tarball funziona anche sul posto senza installarlo: `./Editora/bin/Editora`
dalla cartella estratta. Per arm64, usa `linux-arm64` nel nome del file e
`cd editora-aarch64`.

Il `.deb` aggiunge anche una seconda voce di menu, *Editora Expert Mode*, che apre un
file in una sola finestra con un'interfaccia ridotta al minimo (vedi
[modalità di concentrazione](/docs/workspace-layout#focus-modes)), e lo rende il programma
predefinito di sistema per i file di testo e di codice sorgente. La scelta del singolo utente prevale comunque, e
le impostazioni predefinite precedenti vengono ripristinate quando disinstalli il pacchetto. Vedi il
[riferimento della riga di comando](/docs/cli) per sapere dove si trova il programma di avvio in ogni
pacchetto.

### Gestori di pacchetti

Un gestore di pacchetti scarica Editora, verifica il download per te e installa
le nuove versioni insieme agli altri aggiornamenti. Il controllo degli aggiornamenti di Editora ti dice che
esiste una versione più recente, e **Aggiorna Editora** mostra il comando del gestore di
pacchetti; l'aggiornamento lo fa il gestore di pacchetti.

**Homebrew (Mac con Apple Silicon).** Editora è un cask nel suo tap. I Mac
Intel usano il `.dmg` `macos-x64` indicato sopra.

```bash
brew install --cask adriandeleon/tap/editora   # install
brew upgrade --cask editora                    # update to the latest release
brew uninstall --cask editora                  # remove it
```

Il cask installa in Applicazioni la stessa app firmata e notarizzata del `.dmg`.

**apt (Debian, Ubuntu e derivate, x64).** Editora è in
[Vitrina](https://vitrina-project.dev), il repository apt di Editora e delle
app sorelle, firmato con la stessa chiave di rilascio dei download (vedi
[Verificare un download](#checking-a-download)). Aggiungi il repository una volta:

```bash
sudo install -d -m 0755 /etc/apt/keyrings
curl -fsSL https://vitrina-project.dev/vitrina.asc | sudo tee /etc/apt/keyrings/vitrina.asc > /dev/null
sudo tee /etc/apt/sources.list.d/vitrina.sources > /dev/null <<'EOF'
Types: deb
URIs: https://vitrina-project.dev/apt
Suites: stable
Components: main
Architectures: amd64 arm64
Signed-By: /etc/apt/keyrings/vitrina.asc
EOF
sudo apt update
```

Poi:

```bash
sudo apt install editora      # install
sudo apt update && sudo apt install --only-upgrade editora   # update it
sudo apt remove editora       # remove it
```

Installa lo stesso `.deb` del download, quindi vale tutto ciò che è detto sopra sul `.deb`.
Vitrina contiene solo l'ultima versione e ne recepisce una nuova
entro un giorno dalla pubblicazione. Un `.deb` che hai installato a mano in precedenza viene
aggiornato sul posto da `apt upgrade` una volta aggiunto il repository.

Un pacchetto winget per Windows è in arrivo ma non è ancora disponibile; fino ad allora,
usa il `.msi`.

### Verificare che funzioni

Chiedi la versione al programma di avvio installato. Stampa la versione ed esce
senza aprire una finestra:

| Pacchetto | Comando |
| --- | --- |
| `.deb`, apt, `.tar.gz` | `editora --version` |
| `.rpm` | `/opt/editora/bin/editora --version` |
| `.AppImage` | `./Editora-<version>-linux-x64.AppImage --version` |
| macOS (`.dmg` o Homebrew) | `/Applications/Editora.app/Contents/MacOS/Editora --version` |
| Windows `.msi` | `editora-cli --version` (in un nuovo terminale, così si applica il `PATH` aggiornato) |
| Jar portabile | `java -jar Editora-<version>-<platform>.jar --version` |

Poi avvia Editora dal menu, dal Launchpad o dal menu Start.
**`View: Doctor`** (nel menu Strumenti) elenca gli strumenti trovati nel tuo sistema;
vedi [Doctor](/docs/doctor).

### Primo avvio

L'app per macOS è firmata con un certificato Developer ID e notarizzata da Apple.
La prima volta che la apri, macOS chiede una volta se aprire un'app scaricata
da Internet; fai clic su **Apri**.

Il programma di installazione per Windows **non è firmato**, quindi SmartScreen blocca il `.msi` finché non
lo consenti, e la richiesta di amministratore che segue indica l'editore come
*Sconosciuto*. I passaggi sono in
[Risoluzione dei problemi](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

### Verificare un download

Ogni versione elenca lo SHA-256 di ogni file in `checksums_sha256.txt`.
Scaricalo nella stessa cartella del file, poi:

```bash
# Linux
sha256sum --ignore-missing -c checksums_sha256.txt

# macOS
grep macos-arm64.dmg checksums_sha256.txt | shasum -a 256 -c   # macos-x64.dmg on Intel
```

```powershell
# Windows (PowerShell): prints True when the file matches
$f = "Editora-<version>-windows-x64.msi"
(Get-FileHash $f).Hash -eq ((Select-String $f checksums_sha256.txt).Line -split '\s+')[0]
```

I download per Linux (`.deb`, `.rpm`, `.AppImage` e `.tar.gz`) hanno ciascuno
una firma OpenPGP accanto (`.asc`), creata con la chiave di rilascio allegata
alla versione come `editora-signing-key.asc` (impronta
`8486 A7AF 4FC8 FEE9 3D83 CDB4 EA5F A138 C2C0 9C4A`):

```bash
gpg --import editora-signing-key.asc
gpg --verify Editora-<version>-linux-x64.deb.asc Editora-<version>-linux-x64.deb
```

Il `.rpm` e il `.deb` sono firmati anche internamente, per `rpm -K`, dnf e
`debsig-verify`.

Ogni file di una versione ha anche un'attestazione di provenienza della build: un registro firmato
che attesta che il file è stato compilato dal workflow di rilascio del repository di Editora a partire
dal commit con il tag. Per il `.msi` di Windows è l'unica firma. Con la
[CLI di GitHub](https://cli.github.com/), su qualsiasi sistema:

```bash
gh attestation verify Editora-<version>-windows-x64.msi \
  --repo adriandeleon/Editora --source-ref refs/tags/v<version>
```

Usa il nome del file che hai scaricato; il comando è lo stesso per il
`.dmg`, i pacchetti Linux e i jar.

### Aggiornare e rimuovere

Editora cerca una versione più recente al massimo una volta al giorno, e la barra di stato
mostra allora **Aggiornamento: X.Y.Z**. Fai clic lì, o su **Aggiornamento disponibile** in Informazioni, oppure esegui
**Aiuto → Aggiorna Editora** (`help.updateEditora`), per vedere le note di rilascio e come
aggiornare questa copia di Editora. **Aiuto → Controlla aggiornamenti** chiede subito, e apre
lo stesso pannello quando trova una versione più recente. Editora capisce come è stato installato (Homebrew, il
`.dmg`, il `.msi`, il repository apt, un `.deb`, un `.rpm`, l'AppImage, un
tarball o un jar) e mostra la riga corrispondente della tabella qui sotto:

- **Per un gestore di pacchetti,** il comando, con **Copia comando**.
- **Per un download,** un pulsante **Scarica** per il file adatto al tuo sistema
  e al tuo processore.

Editora non installa nulla né esegue il comando per te, e non sostituisce mai i file
che appartengono a un gestore di pacchetti.

| Pacchetto | Aggiornare | Rimuovere |
| --- | --- | --- |
| macOS `.dmg` | Trascina il nuovo Editora in Applicazioni e sostituisci quello vecchio | Sposta Editora da Applicazioni al Cestino |
| Cask di Homebrew | `brew upgrade --cask editora` | `brew uninstall --cask editora` (`~/.editora/` resta) |
| Windows `.msi` | Esegui il nuovo `.msi`; sostituisce la versione installata | Nelle Impostazioni di Windows, **App → App installate**, poi **Disinstalla** di Editora |
| `.deb` | `sudo apt install ./Editora-<version>-linux-x64.deb` | `sudo apt remove editora` |
| Repository apt | `sudo apt update && sudo apt install --only-upgrade editora` | `sudo apt remove editora` |
| `.rpm` | `sudo dnf install ./Editora-<version>-linux-x64.rpm` | `sudo dnf remove editora` |
| `.AppImage` | Sostituisci il file con quello nuovo | Elimina il file |
| `.tar.gz` | Estrai il nuovo tarball ed esegui il suo `./install.sh` (con `sudo` per un'installazione di sistema) | `./install.sh --uninstall` (con `sudo` per un'installazione di sistema) |
| Jar portabile | Sostituisci il jar | Elimina il jar |

Rimuovere Editora lascia le tue impostazioni nella
[cartella di configurazione](/docs/configuration) (`~/.editora/`); elimina anche quella cartella per
rimuoverle.

### Oppure eseguilo dai sorgenti

Richiede JDK 25+. Il wrapper di Maven è incluso (usa `mvnw.cmd` su Windows).

```bash
git clone https://github.com/adriandeleon/Editora.git
cd Editora
./mvnw javafx:run           # run the app
./mvnw -Pfatjar package     # build a self-contained jar
java -jar target/Editora-*.jar
```

## Aprire una cartella o un file

Un'installazione nuova si apre sulla **Pagina di benvenuto**. In alto chiede **Quali tasti
conoscono le tue dita?**: fai clic su Emacs, CUA, Sublime Text, VS Code o IntelliJ
IDEA e ogni scorciatoia di Editora si adegua, oppure su **Mantieni Emacs**. Lo chiede una volta;
[Scegliere la mappatura dei tasti](#choose-your-keymap) qui sotto spiega come cambiarla in seguito. Sotto,
**Cercare nuove versioni?** chiede se Editora può interrogare GitHub una volta al giorno per una
versione più recente (**Cerca ogni giorno** o **Non cercare**); non viene inviato nulla finché non
rispondi, e **Impostazioni → Avanzate** lo cambia in seguito. I pulsanti sotto
questi sono il modo più rapido per cominciare:

- **Apri cartella…** apre una cartella come progetto, con il suo albero dei file nella
  finestra strumenti Progetto. Un clic apre la finestra di selezione cartelle del sistema; la sua scorciatoia
  apre il prompt di cartella di Editora, dove digiti il percorso. È il modo abituale di lavorare su una codebase; ogni progetto
  ha la sua finestra e ricorda i file aperti.
- **Apri file…** apre un singolo file.
- **Nuovo file** crea un buffer vuoto, e **Clona repository Git…** scarica un
  repository e lo apre.

Ognuno di questi è anche un comando della palette. Riapri la pagina in qualsiasi momento
con **Aiuto → Pagina di benvenuto** o *Vista: Pagina di benvenuto* nella palette.

![La scheda di benvenuto con il logo di Editora, un elenco Inizio (Nuovo file, Apri file, Apri cartella come progetto, Clona repository Git, Palette dei comandi) con le scorciatoie, e gli elenchi Progetti recenti e File recenti](/screenshots/docs/welcome.png "La Pagina di benvenuto: apri una cartella o un file, e cambia la mappatura dei tasti o il tema dalla stessa pagina.")

La pagina mostra anche la mappatura dei tasti e il tema in uso; fai clic su uno dei due per cambiarlo.
Editora parte con la mappatura Emacs, quindi le scorciatoie si leggono come `C-x C-f`
(Ctrl+X, poi Ctrl+F) e `M-x` (Alt+X). Se preferisci, scegli lì la mappatura VS Code, IntelliJ, Sublime
o CUA, e ogni scorciatoia mostrata passa alla notazione della tua
piattaforma. Vedi [Mappature tasti e scorciatoie](/docs/keymaps).

Avviare di nuovo Editora mentre è in esecuzione non apre un secondo editor:
l'avvio passa a quello già aperto. E se l'editor si arresta senza
chiudersi normalmente, l'avvio successivo ti propone le modifiche non salvate; vedi
[recupero dopo un crash](/docs/undo-history#crash-recovery).

## Scegliere la mappatura dei tasti

Editora include cinque mappature dei tasti: **Emacs** (la predefinita), **CUA**, **Sublime Text**,
**VS Code** e **IntelliJ IDEA**. La Pagina di benvenuto chiede quale usare al primo
avvio. Per cambiarla in seguito: apri le Impostazioni (l'ingranaggio nella barra degli strumenti,
o "Impostazioni" nella palette), vai a **Mappature tasti** e scegline una. Il cambio è
immediato, e ogni scorciatoia mostrata in menu, tooltip e palette si adegua.
Vedi [Mappature tasti e scorciatoie](/docs/keymaps).

### Leggere la notazione dei tasti

Questa documentazione scrive le combinazioni della mappatura Emacs alla maniera di Emacs:

- `C-` è **Ctrl**, `M-` è **Alt** (**Option** su macOS) e `S-` è
  **Shift**. Quindi `M-x` è Alt+X e `C-S-f` è Ctrl+Shift+F.
- Uno spazio separa i passi di una sequenza: `C-x C-f` è Ctrl+X, poi Ctrl+F.
- `C-g` annulla una sequenza digitata a metà.

## Primi passi

Editora è pensato per la tastiera. Questi tasti ti fanno partire:

| Azione | Mappatura Emacs | Mappatura VS Code |
| --- | --- | --- |
| Aprire la palette dei comandi (qui c'è tutto) | `M-x` | `Ctrl+Shift+P` o `F1` |
| Aprire un file (per percorso; in VS Code, per nome nel progetto) | `C-x C-f` | `Ctrl+P` |
| Salvare | `C-x C-s` | `Ctrl+S` |
| Saltare a un simbolo nel file | `M-g i` | `Ctrl+Shift+O` |
| Passare da un file aperto all'altro | `C-x b` | (palette) |
| Cercare nel file corrente | `C-s` | `Ctrl+F` |
| Cerca ovunque | `M-S-x` | `Ctrl+Shift+E` |
| Attivare/disattivare un segnalibro | `C-c m` | (palette) |
| Aprire le Impostazioni | (palette) | `Ctrl+,` |

Su macOS la mappatura VS Code usa `Cmd` dove la tabella mostra `Ctrl`. Le mappature CUA,
Sublime Text e IntelliJ IDEA differiscono in alcuni punti; la pagina
[Scorciatoie](/keybindings) ha una scheda per ciascuna.

Non imparare questi tasti a memoria. Apri la palette, digita qualche lettera di ciò che ti serve
ed eseguilo. Ogni voce mostra il suo tasto, così impari le scorciatoie strada facendo. L'elenco
completo è nelle pagine [Comandi](/commands) e [Scorciatoie](/keybindings).

![La palette dei comandi sopra un file Java con fold digitato: View: Fold, Fold All, Toggle Fold e Fold Level da 1 a 5, ciascuno con la sua combinazione, sotto la descrizione della riga evidenziata e una riga di suggerimento che indica i tasti](/screenshots/docs/command-palette.png "Digita qualche lettera nella palette e compaiono i comandi corrispondenti con i loro tasti.")

Se non sai ancora *quale* selettore contiene il comando, il file o il simbolo che
cerchi, esegui **Cerca ovunque** e digitane il nome. Vedi
[Navigazione e ricerca](/docs/navigation#search-everywhere).

Se preferisci sfogliare anziché ricordare, c'è anche una **barra dei menu** (File / Modifica /
Trova / Visualizza / Naviga / Codice / Esegui / Git / Strumenti / Finestra / Aiuto) costruita sugli
stessi comandi, con ogni voce che mostra la sua scorciatoia attuale. Il suo menu **Aiuto**
rimanda alla documentazione della versione che stai usando, e contiene
**Scorciatoie da tastiera** (i tasti di ogni comando, consultabili e modificabili) e
**Pagina di benvenuto**. F10 apre la barra dei menu nelle mappature Emacs e IntelliJ IDEA
e Ctrl+Shift+F10 nelle altre; vedi
[Menu e pulsanti dalla tastiera](/docs/keymaps#menus-and-buttons-from-the-keyboard).

Un comando che al momento non può essere eseguito resta in elenco, attenuato, invece di
sparire, sia che la sua funzione sia disattivata sia che non ci sia nulla su cui
agire. Passa il mouse su una riga attenuata e ti dice quale dei due casi è, e indica il comando che
risolverebbe. Lo stesso vale nella barra dei menu, nei menu contestuali e negli
elenchi a discesa: passando il mouse su una riga in grigio compare il motivo, uno screen reader lo legge
con la riga, e scegliere la riga lo mostra nella barra di stato. (Su macOS la barra dei
menu è quella del sistema, e lì una riga è soltanto disattivata.)

## Personalizzarlo

- **Temi e caratteri**: apri le Impostazioni e vai ad Aspetto. Editora Light e Dark
  sono la coppia predefinita. **Sistema** segue l'impostazione chiara o scura del
  sistema, una coppia ad alto contrasto si legge con un rapporto di 7:1 o migliore, e altri temi e
  cinque caratteri inclusi sono nei selettori. Vedi [Temi e caratteri](/docs/themes-fonts).
- **Mappatura dei tasti**: cambia mappatura al volo in **Impostazioni → Mappature tasti**, o riassegna
  singoli comandi. Vedi [Mappature tasti e scorciatoie](/docs/keymaps).
- **Progetti**: attivi per impostazione predefinita. *Progetto: Apri cartella…* (`C-x C-p` nella mappatura
  Emacs) apre una cartella come area di lavoro, ognuna nella propria finestra, e **Nuovo
  progetto da modello** ne crea uno da zero. Vedi
  [Progetti, finestre e file](/docs/workspace).

## Attivare le funzioni più grandi

**Disattivate finché non le attivi** sono le funzioni che eseguono codice o accedono alla
rete. Attiva quelle che vuoi nelle Impostazioni:

- **[Plugin](/docs/plugins)**.
- **[Assistenza IA](/docs/ai)** e il **[Server MCP](/docs/mcp)**.
- **[Sincronizzazione impostazioni](/docs/settings-sync)**, per condividere snippet, abbreviazioni,
  modelli, il tuo dizionario e le scorciatoie che hai cambiato tra un computer e l'altro
  (la mappatura dei tasti che usi non viene sincronizzata).

**Attive, ma dormienti finché il loro strumento non è installato** è il gruppo più grande:
**[Git](/docs/git)**, **[GitHub](/docs/github)**,
**[language server](/docs/lsp)**, **[debug](/docs/debugging)**,
**[Mermaid](/docs/markdown#mermaid-diagrams)**,
**[diagrammi](/docs/diagrams)** e **[Typst](/docs/typst)** sono attivi per
impostazione predefinita, e i loro pulsanti e le loro finestre strumenti compaiono non appena Editora trova il comando di cui
hanno bisogno (`git`, `gh`, un language server, un adattatore di debug, `mmdc` e così via). Un file
il cui language server manca mostra un banner che propone di installarlo. Esegui
*Vista: Doctor* per vedere cosa è stato trovato; vedi
[Doctor](/docs/doctor).

In una cartella che non hai reso [attendibile](/docs/trusted-folders), un language
server che dovrebbe eseguire la build del progetto per caricarlo resta in attesa: Java parte
senza la sua build Maven o Gradle, e i server di Kotlin, Scala, Rust, Ruby, C# e
Clojure partono quando fai clic su **Rendi attendibile**.

I progetti, il **[Client HTTP](/docs/http-client)**,
l'**[Anteprima in tempo reale HTML](/docs/html-live-preview)** e
le **[Note personali](/docs/bookmarks-notes)** sono attivi fin dall'inizio e non richiedono
nient'altro.
