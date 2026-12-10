---
title: Domande frequenti
description: "Licenza, telemetria, piattaforme, firma, quali funzioni sono attive per impostazione predefinita, strumenti esterni, velocità di avvio e personalizzazione."
source: c922200a798d
---

## Editora è gratuito e open source?

Sì, è gratuito e rilasciato con la licenza MIT. Il codice sorgente è su
[GitHub](https://github.com/adriandeleon/Editora).

## Comunica con l'esterno o raccoglie telemetria?

Non ci sono account, telemetria, analisi statistiche né invio di crash (una
segnalazione di problema è un file che scegli tu di allegare). Non viene raccolto
nulla su di te o sul tuo codice. Ecco tutto ciò che Editora stesso invia in rete:

- **Il controllo degli aggiornamenti.** Al primo avvio la pagina di benvenuto
  chiede se cercare nuove versioni, e non viene inviato nulla finché non
  rispondi. Se hai detto sì, qualche secondo dopo l'avvio e al massimo una volta
  al giorno Editora chiede all'API di GitHub se esiste una versione più recente.
  Non contiene nulla su di te o sui tuoi file; GitHub vede il tuo indirizzo IP,
  come per qualsiasi richiesta, e la versione di Editora nello User-Agent. È una
  casella in **Impostazioni → Avanzate → Aggiornamenti**, oppure avvia con
  `-Deditora.updateCheck=off`. **Informazioni su Editora** mostra la risposta
  sotto la versione, quando ha risposto l'ultimo controllo, e un link **Controlla
  ora**.
- **GitHub, tramite il tuo `gh`.** Quando la [GitHub CLI](/docs/github) è
  installata e ha effettuato l'accesso, aprire un repository GitHub ne elenca le
  pull request, le issue e le esecuzioni dei workflow, e i controlli del ramo su
  cui ti trovi, con le credenziali del tuo `gh` e solo verso GitHub. Disattiva
  **GitHub** nelle Impostazioni per fermarlo.
- **Ciò che chiede una cartella che hai reso attendibile.** Una volta che
  [rendi attendibile una cartella](/docs/trusted-folders), la sua build Maven o
  Gradle e i language server che la caricano scaricano le dipendenze del
  progetto, e il server XML recupera gli schemi che un file nomina (Impostazioni →
  LSP → XML: *Scarica gli schemi*).
- **Ciò su cui fai clic.** Installare un language server o un debugger, **Cerca
  versioni più recenti** di Doctor, **Aggiorna versioni** di Maven, le immagini
  remote in un'anteprima Markdown (chiede prima), il registro dei plugin e
  qualsiasi cosa tu esegua.
- **Le funzioni IA**, che sono spente per impostazione predefinita. Se le attivi,
  il testo su cui agisci viene inviato all'endpoint che configuri (un modello
  locale, o un provider per cui fornisci una chiave). È così che funziona la
  funzione, ed è l'unica parte di Editora che trasmette il tuo codice, quindi
  resta su scelta esplicita.

Gli strumenti che Editora avvia per te (esecuzioni, build, il terminale, i
language server) sono programmi tuoi. All'SDK .NET e a PowerShell viene chiesto
di rinunciare alla loro telemetria (`DOTNET_CLI_TELEMETRY_OPTOUT=1`,
`POWERSHELL_TELEMETRY_OPTOUT=1`) a meno che tu non imposti quelle variabili
personalmente; ogni altro strumento mantiene le proprie impostazioni.

La [Sincronizzazione impostazioni](/docs/settings-sync), anch'essa spenta per
impostazione predefinita, invia i tuoi snippet, abbreviazioni, modelli,
dizionario e le scorciatoie che hai modificato a un repository Git che indichi
tu e che possiedi tu, e da nessun'altra parte.

I plugin che installi girano con accesso completo e possono agire per conto
proprio (vedi sotto).

## Quali piattaforme sono supportate?

macOS (Intel e Apple Silicon), Windows (x64) e Linux (x64 e arm64).
Windows su ARM esegue l'installatore x64 in emulazione.

## Mi serve Java installato?

Non per i normali installatori di piattaforma; includono il proprio runtime Java.
Il fat jar portabile richiede invece il JDK 25 (`java -jar`).

Eseguire il tuo codice Java richiede un JDK, ma non necessariamente il JDK 25. Un
programma a file singolo il cui `main` è `public` gira su JDK 11 o successivo; un
file sorgente compatto (un `void main` di primo livello) o un `main` che non è
`public` richiede il JDK 25. Un progetto può indicare il proprio JDK (in
`.jkit.toml`, `.sdkmanrc` e simili); altrimenti Editora usa il JDK predefinito in
**Impostazioni → Strumenti di build**, altrimenti il `java` nel tuo `PATH`. Vedi
[Eseguire programmi](/docs/run-debug#running-files) e
[Il JDK del progetto](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm).

## L'installatore dice che proviene da uno sviluppatore non identificato.

È l'installatore Windows, che non è firmato. SmartScreen blocca il `.msi` finché
non lo consenti, e la richiesta di amministratore che segue (installa per tutti
gli utenti) indica l'editore come *Sconosciuto*. I passaggi sono in
[Risoluzione dei problemi](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

L'app macOS è firmata e autenticata da Apple: macOS chiede una volta se aprire
un'app scaricata da Internet, e nient'altro. I download per Linux hanno firme
OpenPGP, e ogni file della release ha un'attestazione di provenienza della build:
[Verificare un download](/docs/getting-started#checking-a-download).

## Quali funzioni sono spente per impostazione predefinita?

Meno di quanto ti aspetteresti: solo le poche che eseguono codice o accedono alla
rete, come i plugin e le funzioni IA. Tutto il resto è attivo. Le funzioni che
usano uno strumento esterno, come Git o un language server, restano nascoste
finché Editora non trova quello strumento, così un'installazione nuova è ordinata
e installare lo strumento in seguito fa comparire la funzione da sola.

[Attivare le funzioni più grandi](/docs/getting-started#turning-on-the-bigger-features)
elenca entrambi i gruppi, con ciò che serve a ogni funzione. Anche i progetti sono
attivi fin dall'inizio; **Impostazioni → Area di lavoro** li disattiva.

## Cosa succede alle modifiche non salvate se Editora si arresta in modo anomalo?

Finché una scheda ha modifiche non salvate, Editora tiene una copia di recupero
del suo testo nella cartella di configurazione, buffer senza titolo compresi. Se
l'editor non si chiude normalmente (un arresto anomalo, un kill, un logout, un
calo di corrente), l'avvio successivo elenca quelle copie e offre di ripristinarle
come schede non salvate. Il ripristino non scrive mai nei tuoi file. Vedi
[recupero dopo un arresto anomalo](/docs/undo-history#crash-recovery).

Le versioni salvate sono un'altra questione: ogni salvataggio che modifica il
file viene registrato nella [Cronologia locale](/docs/local-history).

## Posso usare gli stessi snippet e modelli su più computer?

Sì, con la [Sincronizzazione impostazioni](/docs/settings-sync) (Beta, spenta per
impostazione predefinita). Mantiene uguali su ogni computer snippet,
abbreviazioni, modelli, il tuo dizionario personale e le scorciatoie che hai
modificato (in ogni mappatura dei tasti), tramite un repository Git privato che
possiedi. Quale mappatura dei tasti usi non viene sincronizzato, e nemmeno le altre
preferenze, le macro e i temi; per spostarli, copia la
[cartella di configurazione](/docs/configuration) o usa **Esporta
configurazione…**.

## Come aggiungo un linguaggio, uno snippet o una parola al dizionario?

Linguaggi: metti una grammatica TextMate (`.tmLanguage.json`) nella cartella
`grammars` della cartella di configurazione, e i suoi file si aprono con essa;
`languages.json` le assegna altre estensioni, i suoi token di commento e la sua
indentazione ([linguaggi tuoi](/docs/languages#languages-of-your-own)). Un
language server tuo per quel linguaggio va in `language-servers.json`
([language server tuoi](/docs/lsp#language-servers-of-your-own)). Per un solo
file, fai clic sul linguaggio nella barra di stato, oppure esegui **Buffer:
Imposta linguaggio…** (`buffer.setLanguage`). Per chiedere che un linguaggio sia
incluso in Editora,
[apri una issue](https://github.com/adriandeleon/Editora/issues).

Snippet: metti un `snippets/<language>.json` nella cartella di configurazione
(sostituiscono quelli inclusi). Controllo ortografico: "Aggiungi al dizionario"
salva in `dictionary.txt`, e scegli una lingua per ciascun file con "Ortografia:
Imposta lingua…". Vedi [Configurazione](/docs/configuration) e
[Evidenziazione, completamento e ortografia](/docs/languages).

## Devo installare qualcos'altro?

No, per modificare, per le anteprime e per tutto ciò che funziona su testo
semplice. Sì, per le funzioni che usano uno strumento esterno, e per scelta:
Editora si appoggia a `git`, `ripgrep`, ai language server e agli strumenti per
diagrammi già presenti sulla tua macchina invece di includerne copie proprie,
così ottieni le tue versioni e la tua configurazione.

Non si rompe nulla quando manca uno strumento. La funzione resta nascosta finché
lo strumento non compare. Esegui **Doctor** (`view.doctor`) per vedere cosa è
stato trovato, cosa è configurato solo a metà e cosa manca, con un pulsante di
installazione su quelli che Editora può scaricare per te. Vedi
[Doctor](/docs/doctor).

## È un clone di Emacs? Devo conoscere Emacs?

No, e no. Emacs è la mappatura dei tasti predefinita perché il modello di modifica è
ereditato da Emacs: un kill ring, un mark ring, i rettangoli `C-x r`, il
narrowing, il query-replace, gli argomenti prefisso `C-u`. Se è la tua memoria
muscolare, la maggior parte è già qui, ed [eredità di Emacs](/features/emacs-heritage)
elenca cosa è stato portato e cosa deliberatamente no.

Se non lo è, scegli CUA, Sublime Text, VS Code o IntelliJ IDEA in
**Impostazioni → Mappature tasti** e non incontrerai mai una scorciatoia `C-x`. Non
c'è Elisp, e ogni comando si può trovare per nome nella palette invece di essere
qualcosa che devi sapere in anticipo. Per la modifica modale, attiva la
[Modalità Vim](/docs/vim).

## Come si confronta con VS Code o IntelliJ?

C'è una pagina apposta: [come si confronta Editora](/compare). Riporta misure di
avvio prese su una sola macchina con un solo metodo, dove ciascun editor è più
forte, e una sezione su quando Editora è probabilmente la scelta sbagliata per te.

## Posso riassegnare i tasti o usare una mappatura dei tasti diversa?

Sì. In **Impostazioni → Mappature tasti** puoi passare tra Emacs (predefinita), CUA,
Sublime Text, VS Code e IntelliJ IDEA, e riassegnare qualsiasi comando con
l'editor integrato. Le modifiche si applicano subito e vengono salvate in
`settings.json`. Vedi [Mappe dei tasti e scorciatoie](/docs/keymaps).

## I plugin sono sicuri?

I plugin sono spenti per impostazione predefinita e girano con accesso completo
(nessuna sandbox), come un'estensione di VS Code o di IntelliJ. Il registro
aggiunge delle difese (una dichiarazione delle capacità prima che tu ne attivi
uno, la verifica sha-256 dei download e un indice firmato Ed25519), ma dovresti
comunque installare solo plugin di cui ti fidi. Vedi [Plugin](/docs/plugins).

## Dove sono le mie impostazioni e come le reimposto?

In una cartella di configurazione (`~/.editora/` per impostazione predefinita).
Il suo percorso effettivo è in **Informazioni su Editora**. Puoi esportarla o
ripristinare i valori predefiniti da **Impostazioni → Avanzate**, ed eseguire una
configurazione usa e getta con `--dev` o `--config-dir`. Un ripristino salva
prima le preferenze precedenti come `settings.json.before-reset-<date>.bak` in
quella cartella. Vedi [Configurazione](/docs/configuration).

## È lento ad avviarsi? È un'app Java.

È il presupposto abituale, quindi ecco delle misure, prese su Editora 0.22.0 a
ottobre 2026. Su un MacBook Pro da 14 pollici con Apple M5, aprendo un singolo
file, Editora aveva la finestra pronta in
circa 0,52 secondi, contro 0,59 di VS Code e 2,2 di IntelliJ IDEA. Aprendo una
vera cartella di progetto, ha impiegato circa 0,58 secondi contro 0,66 di VS Code
e 3,2 di IntelliJ. Un vantaggio di meno di un decimo di secondo su VS Code è reale
ma non lo percepirai, e questi sono riavvii a caldo cronometrati fino alla
comparsa della finestra, non avvii a freddo né indicizzazione. La macchina, il
metodo, le avvertenze e la variazione tra un'esecuzione e l'altra sono tutti in
[come si confronta Editora](/compare).

Le build native includono una cache AOT delle classi, che da sola vale circa un
terzo del tempo di avvio. Se l'avvio o la modifica ti sembrano lenti, vedi
[Risoluzione dei problemi](/docs/troubleshooting#performance).

## Perché JavaFX?

Editora è un solo codice sorgente per macOS, Windows e Linux, distribuito come
un'app per piattaforma con il proprio runtime Java, e senza alcun motore di
browser al suo interno. JavaFX è ciò che rende possibile quel codice unico:

- **Disegna con la GPU e applica gli stili con CSS** su tutte e tre le
  piattaforme, ed è così che funzionano i temi, la barra del titolo
  personalizzata e le superfici proprie dell'editor.
- **La JVM ha già la maggior parte dei pezzi di un editor:** LSP4J parla con i
  language server, Apache MINA SSHD gestisce lo sviluppo remoto, JediTerm e pty4j
  fanno il terminale, e Jackson legge ogni file di configurazione. Anche la
  maggior parte dei language server che vale la pena avere (jdtls, i server
  Kotlin e Groovy, Metals, lemminx) sono programmi JVM.
- **Gli strumenti di Java tengono sotto controllo un codice sorgente grande:** il
  controllo dei null è un errore di build (NullAway), e le regole di architettura
  sono test che fanno fallire la build.

Cosa costa, senza giri di parole:

- **Memoria.** Circa 600 MB con la pagina di benvenuto aperta, e di più su un
  progetto grande. Un language server come jdtls è una seconda JVM con il suo
  heap. Un editor in codice nativo ne usa meno.
- **Avvio.** Una JVM si avvia più lentamente del codice nativo. Le build
  pacchettizzate usano un runtime ridotto (jlink) e una cache AOT delle classi
  per avere la finestra pronta in circa un secondo; vedi
  [È lento ad avviarsi?](#is-it-slow-to-start-its-a-java-app).
- **La superficie del testo ha richiesto lavoro.** Editora modifica il testo con
  RichTextFX, e include fork propri di esso (per i suggerimenti in linea) e di
  Flowless, la lista virtuale sottostante (per la velocità di layout sui file
  lunghi).

Non hai trovato la risposta?
[Apri una issue](https://github.com/adriandeleon/Editora/issues).
