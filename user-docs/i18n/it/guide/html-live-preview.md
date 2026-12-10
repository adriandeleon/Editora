---
title: Anteprima in tempo reale HTML
description: "Apri una pagina HTML nel tuo browser dal server locale di Editora e falla ricaricare mentre scrivi, per file locali, cifrati e remoti."
source: 4bfadb57a413
---

Fa parte di [HTML](/docs/html).

Su un file HTML, un pulsante flottante a forma di **globo** in alto a destra dell'editor
apre la pagina in un browser, servita da un piccolo web server interno a Editora che
solo questo computer può raggiungere. La pagina si ricarica mentre modifichi.

- **Anteprima HTML: Apri nel browser** (`htmlPreview.open`) apre la pagina nel
  browser che hai usato l'ultima volta, o in quello scelto nelle Impostazioni.
- **Anteprima HTML: Apri nel browser…** (`htmlPreview.openIn`) sceglie uno dei
  browser rilevati.
- L'anteprima è **attiva per impostazione predefinita**. Disattivala con **Abilita anteprima HTML
  live** nella scheda **Anteprima HTML** in Impostazioni → Web, o con *Vista:
  Attiva/disattiva anteprima HTML live* (`view.toggleHtmlPreview`). **Apri l’anteprima in**
  nella stessa scheda sceglie il browser (quello predefinito di sistema finché non ne scegli
  uno).

Il globo compare sui file `.html`, `.htm` e `.xhtml` e su un file che si apre
come HTML in base alle sue prime righe o alla sua modeline, non sui template né sui
[file cifrati](#encrypted-files). Una pagina nuova, senza titolo,
va salvata una volta, così i suoi fogli di stile e le sue immagini hanno una cartella da cui
caricarsi: *Salva prima il file HTML così le sue risorse possono caricarsi.*

L'anteprima segue un file al suo nuovo nome. Dopo **Salva con nome**, **Cifra
file…** o una rinomina (dal menu della scheda o dall'albero del progetto, compresa una cartella spostata con
il file dentro), il vecchio indirizzo serve il file su disco, o niente
una volta che non c'è più, e il nuovo nome serve le tue modifiche; il sito si ricarica. Dopo
Cifra file… il nuovo nome `.gpg` non viene mai servito e le tue modifiche non raggiungono nessuno dei due
nomi (vedi [File cifrati](#encrypted-files)).

## Cosa viene servito

L'anteprima serve l'intero **sito** della pagina, così i link `../css/site.css` e quelli
relativi alla radice come `/img/logo.png` si caricano. La radice del sito è:

- per un file nel progetto, la cartella del progetto;
- altrimenti, la cartella trovata risalendo dalla cartella del file: la cartella più vicina
  che contiene un `index.html`, poi ancora su finché anche la cartella superiore
  ne contiene uno. `site/blog/post.html` viene servito da `site/` quando sia `site/` sia
  `site/blog/` hanno un `index.html`, e una pagina salvata più in alto, in Download
  o in `~/src`, non viene raggiunta oltre una cartella che non ne ha. La risalita non entra mai
  nella tua cartella home o sopra di essa, in Download, Scrivania, Documenti o in una cartella
  temporanea;
- altrimenti, la cartella del file stesso.

[Vai alla definizione](/docs/html#following-links) su un link `/css/…`, i
[controlli del markup](/docs/html#markup-checks) e il
[language server HTML](/docs/html-language-server) partono dalla stessa cartella,
e quindi aprono il file che il browser carica, in questi casi:

- una pagina nel progetto, a meno che il progetto sia la tua cartella home, Download,
  Scrivania, Documenti o una cartella temporanea: l'anteprima usa allora le regole
  per un file sciolto, mentre Ctrl-clic e il server partono dal progetto;
- una pagina fuori dal progetto senza `package.json` né `.git` nella sua cartella o in
  qualsiasi cartella superiore (uno nella tua cartella home o sopra di essa non conta):
  entrambi usano la radice del sito descritta sopra.

Quando una pagina del genere ha un `package.json` o un `.git` sopra di sé, Ctrl-clic e
il server partono da quella cartella, e l'anteprima serve comunque la radice del sito.
I due coincidono solo quando quella cartella è la radice del sito; per una pagina nella cartella
`docs/` di un repository, per esempio, l'anteprima serve `docs/`, mentre
Ctrl-clic cerca `/css/site.css` nella cima del repository.

Gli indirizzi delle cartelle funzionano come su un host statico: `/` e un link a una cartella come
`blog/` servono l'`index.html` di quella cartella, e `blog` senza la barra
reindirizza a `blog/`. Non c'è elenco delle cartelle: una cartella senza un
`index.html`, compresa la radice del sito, non viene trovata.

Alcuni file non vengono mai serviti, qualunque cosa chieda la pagina; rispondono *non
trovato*:

- file e cartelle nascosti (`.env`, `.git/`, `.ssh/`, `.npmrc`…), tranne
  `.well-known`;
- chiavi private: `*.pem`, `*.key`, e i file in stile `id_rsa` senza
  estensione o che terminano con `.pub`;
- archivi di certificati e password (`*.p12`, `*.pfx`, `*.kdbx`), stato e variabili
  di Terraform (`*.tfstate`, `*.tfstate.backup`, `*.tfvars`),
  database (`*.sqlite`, `*.sqlite3`, `*.db`), `credentials*.json` e
  `secrets.*`;
- [file cifrati](#encrypted-files) (`*.gpg`, `*.asc`, `*.pgp`).

Una pagina di cui fai l'anteprima in una cartella nascosta, come `.github/` o `.vitepress/`, viene
servita con i file della sua cartella, sempre senza i dotfile e i
segreti che contiene. Nulla in `.git`, `.ssh`, `.gnupg`, `.aws`, `.docker`, `.kube`
o in una cartella `.env…` viene mai servito.

Una pagina che si trova direttamente nella tua cartella home, in Download, Scrivania o Documenti
(anche nelle loro forme OneDrive, sotto `~/OneDrive` o nelle cartelle indicate da `%OneDrive%`
su Windows), in una cartella temporanea (`/tmp`, `/var/tmp`, `/dev/shm`,
`/private/tmp` di macOS e quella del sistema), o nella radice di un'unità, viene
rifiutata, perché verrebbe servita l'intera cartella: *… non viene servita: il server di
anteprima espone l'intera cartella del file. Sposta prima il file HTML in una cartella
dedicata.* Quando il progetto è la tua cartella home, valgono invece le regole per un file sciolto.

Video e audio si riproducono e si possono scorrere (Safari compreso), perché i file vengono trasmessi
con intervalli di byte. Solo le pagine HTML fino a 20 MB e il testo non salvato dei file aperti
vengono assemblati nella memoria di Editora, pochi alla volta; tutto il resto viene
trasmesso dal disco, file di testo compresi. Se qualcosa richiede pagine del genere e
smette di leggerle, le altre pagine aspettano al massimo 10 secondi il loro turno e poi
rispondono *503 Service Unavailable* invece di bloccarsi; si caricano di nuovo quando quelle
connessioni si chiudono. I file trasmessi e il ricaricamento in tempo reale non vengono rallentati. Un file aperto
in [modalità file grandi](/docs/troubleshooting#performance), o con più di
circa 4 milioni di caratteri, viene servito dal disco senza le sue modifiche non salvate. Ogni
pagina mantiene la propria codifica dei caratteri.

## Ricaricamento in tempo reale

La pagina si ricarica quando la modifichi, quando la salvi, e quando modifichi o salvi
qualsiasi altro file del suo sito aperto in Editora: un foglio di stile, uno script,
un'altra pagina. Aprire un file senza modificarlo non ricarica nulla. Le modifiche non salvate
vengono servite mentre scrivi. Una modifica a un foglio di stile sostituisce solo i fogli di stile
della pagina senza ricaricarla, così la pagina mantiene la posizione di scorrimento e il suo stato;
i fogli di stile da una CDN o da un altro sito restano come sono. Chiudere un file lo serve
di nuovo dal disco. I file cambiati fuori da Editora, come quelli che uno strumento di build scrive in
`dist/`, non vengono osservati.

Ogni sito in anteprima ha il proprio indirizzo, con la propria porta su `127.0.0.1` e
il proprio percorso casuale. Il browser tiene separati i siti con indirizzi diversi, così
una pagina di cui fai l'anteprima più tardi, per esempio una scaricata, non può leggere i file
o le modifiche non salvate di un altro sito. L'anteprima di una pagina di un sito già servito lo riusa.
Vengono serviti fino a 32 siti alla volta; oltre, quello servito meno di recente
si ferma. Ogni **Apri** apre una nuova scheda del browser. Le schede continuano a funzionare finché il
server non si ferma: quando l'anteprima viene disattivata o la finestra si chiude. L'indirizzo
cambia ogni volta che il server si avvia. Una scheda il cui server si è fermato riprova a intervalli crescenti
e poi dice *Il server di anteprima di Editora si è fermato. Riapri l'anteprima
da Editora.*

## Browser

Editora rileva Safari, Google Chrome, Chromium, Firefox, Firefox Developer
Edition, Microsoft Edge, Brave, Vivaldi, Opera e Arc. Su Linux trova anche
le installazioni Flatpak e Snap e altri browser web tramite i loro launcher del desktop: un
launcher nella categoria `WebBrowser` (o uno che apre sia indirizzi web sia
file HTML) che non è nascosto ed è pensato per il tuo desktop. Un launcher il cui
programma `TryExec` non c'è più non viene elencato, che nomini un programma nel tuo
`PATH` o un percorso come un AppImage o un browser in `/opt`, così un browser che hai
rimosso sparisce dal menu dei browser e da Doctor. Un'app che apre solo link,
come un'app di chat, non viene elencata. Su Windows trova anche le installazioni per utente. Un
browser installato dopo compare senza riaprire la finestra. La riga **Browser
web** di Doctor elenca ciò che è stato trovato.

Se il browser che hai scelto non è più installato, **Apri** usa il browser predefinito
di sistema e dice *Brave non è stato trovato, quindi il browser predefinito ha aperto
l'anteprima su …*. La tua scelta viene mantenuta, così Impostazioni → Web la mostra come *Brave
(non trovato)* finché non ne scegli un altro o non lo reinstalli.

## Messaggi di stato

La barra di stato dice cosa è successo:

- *Apertura in Firefox…*, poi *Anteprima HTML su http://127.0.0.1:…*.
- *Impossibile avviare il server di anteprima: …* per un problema del server.
- *Impossibile aprire il browser: …* per un browser che non è stato possibile avviare.
- *Brave non è stato trovato, quindi il browser predefinito ha aperto l'anteprima su …* quando il
  browser scelto non c'è più.
- *Firefox si è chiuso subito (codice di uscita 1). L'anteprima è su …*, con
  l'indirizzo da aprire a mano.

## File cifrati

L'anteprima non serve mai un [file cifrato](/docs/encrypted-files), perché
qualsiasi script eseguito dalla pagina, compreso uno di una CDN o di analisi, potrebbe leggere
ciò che riceve. Una pagina cifrata non ha il globo, e i comandi di Anteprima HTML
dicono *L'anteprima HTML dal vivo non serve file cifrati: qualsiasi script della pagina
potrebbe leggere il testo decifrato.* Il testo decifrato di un file cifrato
che hai aperto non raggiunge mai l'anteprima, e il file cifrato stesso non viene
trovato.

Questo vale anche quando un file diventa cifrato mentre l'anteprima è in esecuzione. Dopo
**Cifra file…**, il vecchio indirizzo non serve più le tue modifiche: serve il
file non cifrato ancora su disco, se l'hai tenuto, e niente una volta eliminato.
Il testo che hai scritto prima di cifrare e che non hai mai salvato in chiaro non viene servito.

## File remoti

L'anteprima serve solo file locali. Un file su un [host SFTP](/docs/remote) non ha
il globo, e i comandi di Anteprima HTML dicono *L'anteprima HTML dal vivo serve solo file
locali; questo file è su un host remoto.*
