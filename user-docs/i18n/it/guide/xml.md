---
title: XML & pom.xml
description: "Il server XML lemminx, le sue impostazioni, come lavorare senza di esso, e il server per pom.xml che conosce Maven."
source: e6ec81625364
---

I file XML ricevono l'intelligenza del codice da lemminx, e un `pom.xml` di Maven da lemminx con la sua estensione Maven.

## Language server

I file XML usano **lemminx**, il language server XML di Red Hat. Editora ne installa una
release fissa (vedi [Installare lemminx](#installing-lemminx)), e un
`pom.xml` in una cartella attendibile riceve invece il
[server che conosce Maven](#pomxml-and-the-maven-server). Se i language
server sono disattivati (Impostazioni → LSP), il primo file XML che una finestra apre chiede
se attivarli, una volta per finestra.

Oltre a `.xml`, `.xsd`, `.xsl` e le altre estensioni consuete, questi dialetti XML
si aprono come XML, con evidenziazione, piegatura, commenti e il language
server: le DTD e i loro file di entità e di modulo (`.dtd`, `.ent`, `.mod`),
RELAX NG (`.rng`), XSL-FO (`.fo`), XSpec, Schematron (`.sch`), i file MSBuild e
NuGet (`.csproj`, `.vbproj`, `.fsproj`, `.props`, `.targets`, `.nuspec`),
`.resx`, XAML, XLIFF (`.xlf`, `.xliff`), le property list (`.plist`), XUL, KML,
GPX, le librerie di tag JSP (`.tld`), Java Web Start (`.jnlp`), XMI e DITA
(`.dita`, `.ditamap`). Anche un file il cui nome non indica alcun linguaggio e che inizia con
`<?xml` (un `AndroidManifest`, ad esempio) è XML; vedi
[Quando il nome del file non dice nulla](/docs/languages#when-the-file-name-says-nothing).

Cinque di quelle estensioni appartengono anche ad altri formati, quindi un file `.mod`, `.sch`,
`.props`, `.targets` o `.fo` si apre come XML solo quando il suo testo inizia con
`<` (dopo eventuali righe vuote o byte order mark). Un modulo Modula-2 o uno schema
KiCad si apre come testo semplice e non raggiunge mai il server XML. Digitare un `<` in
cima a un file del genere lo rende di nuovo XML; un linguaggio che hai scelto tu o uno
shebang viene mantenuto.

I file XML del progetto condividono un solo server, e ogni file XML fuori dal
progetto ne condivide **un altro per finestra**, qualunque sia la cartella o il modulo Maven in cui si
trova, invece di un server per cartella; la barra di stato chiama la cartella di quest'ultimo
*file fuori dal progetto*. Un file XML mantiene il server fino
a **100.000 righe**, anche oltre il limite **Disattiva il language server oltre**
(50.000 righe per impostazione predefinita); da 200.000 righe (o 16 MB) ogni file si apre
in modalità file grandi, senza il suo language server (vedi
[Prestazioni](/docs/troubleshooting#performance)).

### Cosa aggiunge il server XML

- **Validazione** rispetto alla grammatica XSD, DTD o RELAX NG del file. Un file che
  non nomina alcuna grammatica non riceve un problema "No grammar constraints"; vedi
  [File senza grammatica](#xml-settings).
- **Completamento** degli elementi, degli attributi e dei valori enumerati dello schema.
  Vengono per primi dopo `<` e dentro un elemento; *Insert Comment* e *Insert
  CDATA* sono elencati per ultimi.
- **Vai alla definizione** e Ctrl/Cmd-clic su uno `schemaLocation`, su un system id di DOCTYPE
  o su un href di `xml-model` apre quello schema o quella DTD, e sull'`href`
  di un `xsl:include` o `xsl:import` (o di un `xi:include` XInclude) apre
  quel file, risolto rispetto alla cartella del documento. Funzionano anche un href codificato con percentuali
  (`sub%20dir/lib.xsl`), un URI `file:` e un XInclude nel namespace predefinito,
  così come `file://localhost/…` e un href con una `?query`. Su uno
  `schemaLocation` dentro un XSD (`xs:include`, `xs:import`) apre lo schema
  incluso. Quando il file nominato da un link manca (un include, una posizione di
  schema, un DOCTYPE), la barra di stato dice *lib.xsl non esiste*. Su un
  elemento o attributo legato a un XSD, va alla dichiarazione nell'XSD.
  Un `pom.xml` sul server Maven riceve lo stesso: F12 sulla posizione del suo schema o
  su un elemento che l'estensione Maven non gestisce va allo schema POM.
- **Mostra documentazione** e **Mostra il problema al cursore** mostrano l'intero problema
  al cursore sopra qualsiasi documentazione, compreso l'elenco di lemminx degli
  elementi o dei valori ammessi lì.
- **Formatta documento** formatta tramite il server, con i valori predefiniti XML di VS Code
  sotto le [impostazioni descritte più avanti](#xml-settings): vengono mantenute fino a due
  righe vuote di seguito, un tag di apertura scritto su più righe (l'intestazione
  `<project>` di un pom, ad esempio) mantiene i suoi a capo con le righe di continuazione
  rientrate di due, e commenti e CDATA restano come sono scritti. Le sequenze di
  spazi e a capo dentro il testo di un elemento vengono unite, a meno che l'elemento
  non sia in **Mantieni il testo com’è in** o abbia
  `xml:space="preserve"`.
- **Tab** reindenta la riga corrente come la formatterebbe il server,
  anche con il cursore dentro il tag di apertura di un elemento. Quando il server non dà
  risposta, Tab rientra come fa senza server.
- **Correzioni rapide.** Su un file senza grammatica, le correzioni *Generate … and
  bind* di lemminx (XSD, DTD o RelaxNG) scrivono il file della grammatica accanto al documento
  e vi legano il documento con `xsi:noNamespaceSchemaLocation`, un DOCTYPE
  o `xml-model`. Queste correzioni sono offerte solo mentre
  [File senza grammatica](#xml-settings) segnala qualcosa; **XML: Genera
  grammatica…** le offre qualunque sia l'impostazione. *Bind to existing
  grammar/schema* fa ciò che fa **XML: Associa a una grammatica…**. Una correzione che non può essere
  applicata chiude ogni scheda che ha aperto. Le grammatiche generate e le correzioni sono rientrate
  come il file, così come è rientrato ora e non quando è stato aperto.
  *Minify XML* non viene offerto come correzione di un problema; si trova in Genera,
  e in Azioni codice su una riga senza problemi.
- **Rinomina** dice che non può rinominare dove il server rifiuta, invece di
  aprire una finestra di dialogo che non fa nulla.
- Le **code lens** sulle dichiarazioni XSD e DTD contano i loro riferimenti, quando
  le code lens sono attive. Vengono richieste di nuovo quando il server dice che sono cambiate,
  ad esempio dopo che hai cambiato i cataloghi XML.

Quattro comandi della palette vanno con esso:

| Comando | Cosa fa |
| --- | --- |
| **XML: Riconvalida file** | Convalida di nuovo il file, dopo che il suo schema o la sua DTD è cambiato su disco. Funziona anche su un `pom.xml` sul server Maven. |
| **XML: Riconvalida tutti i file aperti** | Dimentica le grammatiche in cache e convalida di nuovo ogni file XML aperto. |
| **XML: Associa a una grammatica…** | Sceglie un file XSD, DTD o RELAX NG, poi vi lega il documento con una posizione di schema (`xsi:noNamespaceSchemaLocation` o `xsi:schemaLocation`), un DOCTYPE o un'istruzione `<?xml-model?>`. Solo file locali. Un `xml-model` Schematron contiene regole, non una grammatica, quindi non conta come legame. |
| **XML: Genera grammatica…** | Chiede al server una grammatica ricavata dal file (un XSD, una DTD o RELAX NG, legata da una posizione di schema, un DOCTYPE o `xml-model`), te ne fa scegliere una, poi la scrive accanto al file e vi lega il file. Solo file locali con un elemento radice. Un XSD si può generare in qualsiasi cartella, attendibile o no: Editora include lo schema W3C che serve a lemminx per farlo. A un file che ha già un DOCTYPE non ne viene offerto un secondo. |

Entrambi i comandi di associazione lasciano stare un file già legato: la barra
di stato dice a cosa è legato e tramite cosa (un DOCTYPE esterno, un
`xml-model`, o una posizione di schema sulla radice), quindi rimuovi prima quel legame.
Un DOCTYPE che contiene solo un subset interno non è un legame; una DTD viene allora
legata con `xml-model` invece che con un secondo DOCTYPE. Per un documento il cui elemento
radice è in un namespace, le due scelte XSD vengono escluse: lo schema che lemminx
genera non ha namespace e boccerebbe subito il documento.

Uno schema, una DTD o un file RELAX NG cambiato fuori da Editora (modificato altrove,
rigenerato da una build, o cambiato da un pull o un checkout) riconvalida i file XML
aperti che lo usano, anche quando la sua cartella è compressa nell'albero del progetto,
quando lo schema stesso è aperto in una scheda in background, e dopo che lo ricarichi.

![config.xml con un tag di chiusura sbagliato alla riga 11 e la finestra Problemi che elenca l'errore del server XML: The element type author must be terminated by the matching end-tag </author> (ETagRequired); la barra di stato mostra LSP: lemminx](/screenshots/docs/xml-problems.png "Un errore di buona formazione da lemminx, nell'editor e in Problemi.")

### Impostazioni XML

La scheda **XML** in **Impostazioni → LSP** contiene le impostazioni del server, sotto
tre intestazioni: **Validazione**, **Formattazione (server XML)** e **Struttura**.
Una ricerca nelle impostazioni che trova una riga mostra anche la sua intestazione. Editora le invia
quando il server si avvia (le riceve anche il server Maven per `pom.xml`), e una
modifica raggiunge il server in esecuzione senza riavvio.

| Impostazione | Scelte | Predefinito |
| --- | --- | --- |
| **Scarica gli schemi** | Mai · Solo nelle cartelle attendibili · Sempre | Solo nelle cartelle attendibili |
| **File senza grammatica** | Niente · Suggerimento · Avviso | Niente |
| **Cataloghi XML** | file di catalogo OASIS, separati da punti e virgola | nessuno |
| **Associazioni di schemi** | voci `pattern=schema`, separate da punti e virgola | nessuna |
| **Manda a capo il testo lungo durante la formattazione** | attivo · disattivo | disattivo |
| **Mantieni il testo com’è in** | nomi di elementi, separati da punti e virgola | `xsl:text`, `xsl:comment`, `xsl:processing-instruction`, `literallayout`, `programlisting`, `screen`, `synopsis`, `pre`, `xd:pre` |
| **Attributi durante la formattazione** | Lascia come sono · Uno per riga · Uno per riga, allineati al primo | Lascia come sono |
| **Elementi vuoti durante la formattazione** | Lascia come sono · Comprimi in `<a/>` · Espandi in `<a></a>` | Lascia come sono |
| **Spazio prima di />** | attivo (`<a />`) · disattivo (`<a/>`) | attivo |
| **Limite di elementi della Struttura** | un numero | 5.000 |

- **Scarica gli schemi** decide se lemminx può scaricare da internet gli XSD, le DTD e le
  grammatiche RELAX NG che un file nomina (`xsi:schemaLocation`, DOCTYPE, `xml-model`),
  http semplice compreso. Con *Solo nelle cartelle attendibili*, un
  file in una [cartella attendibile](/docs/trusted-folders) riceve i suoi
  schemi, e rendere attendibile una cartella attiva i download per essa. I file fuori dal
  progetto aperto non sono mai in una cartella attendibile. Quando uno schema non è stato scaricato
  perché la cartella del file non è attendibile, il file lo dice con un
  pulsante **Rendi attendibile**, e la barra di stato nomina **Area di lavoro: Rendi attendibile questa
  cartella** e questa impostazione. Rendere attendibile attiva il download senza riavvio.
  La barra di stato nomina solo ciò che aiuterebbe: l'impostazione quando è *Mai*,
  e l'apertura della cartella come progetto per un file che ne è fuori.
  Le entità esterne non vengono mai risolte.
- **File senza grammatica**: un suggerimento viene elencato nella finestra Problemi così
  come un avviso.
- **Cataloghi XML** mappa gli indirizzi di schemi e DTD su copie locali, così funzionano
  senza download. Un percorso relativo viene cercato nella cartella radice di ogni
  progetto.
- **Associazioni di schemi** lega i file a una grammatica per nome, ad esempio
  `*.myconf.xml=schemas/myconf.xsd`. Un pattern senza cartella corrisponde al
  nome del file in qualsiasi cartella, e un percorso di schema relativo sta sotto la cartella
  radice del progetto. Quindi un percorso relativo si applica solo ai file del progetto aperto;
  i file fuori da esso ricevono le associazioni il cui schema è un percorso assoluto o un
  URL. Lo stesso vale per un percorso di catalogo relativo.
- **Manda a capo il testo lungo** manda a capo testo e tag lunghi alla colonna di riempimento dell'editor
  (la colonna a cui manda a capo Riempi paragrafo). Se disattivato, non si manda a capo nulla, ma le sequenze di
  spazi e a capo nel testo di un elemento vengono comunque unite. Il rientro
  segue sempre quello del file.
- **Mantieni il testo com’è in** nomina gli elementi il cui testo il server non
  riformatta mai: per impostazione predefinita `xsl:text` di XSLT e i suoi fratelli, e gli elementi
  verbatim di DocBook e HTML come `pre` e `programlisting`. Un elemento con
  `xml:space="preserve"` resta sempre com'è scritto. Un elenco vuoto riformatta
  il testo di ogni elemento.
- Le impostazioni **Attributi**, **Elementi vuoti** e **Spazio prima di />**,
  come quella per andare a capo, si applicano solo tramite il server.
- **Limite di elementi della Struttura** limita quanti elementi Struttura e piegatura elencano
  per un file, con o senza il server. Quando un file lo raggiunge, la barra di
  stato nomina questa impostazione. Riapri il file perché un nuovo limite si applichi.

Gli schemi scaricati da lemminx vengono conservati in `cache/lemminx` sotto la cartella
di configurazione di Editora, non in `~/.lemminx`, e l'esportazione delle impostazioni li esclude.
La riga **Cache degli schemi XML** di [Doctor](/docs/doctor) ne mostra
dimensione e cartella, con **Svuota**.

### Senza il server XML

- **Formatta documento** funziona comunque su XML: un formattatore integrato mette un elemento
  per riga, con il rientro del file stesso. Testo, CDATA e contenuto
  `xml:space="preserve"` restano esattamente come sono scritti, vengono mantenute fino a due righe vuote
  di seguito, un commento sulla riga di ciò che segue resta
  lì, e il cursore resta sul carattere su cui era. Un file i cui tag non
  si annidano viene lasciato com'è, con un messaggio "non ben formato". Formatta in
  background, quindi un file grande non blocca la finestra. Se nel frattempo cambi scheda,
  il risultato va comunque in quel file e la barra di stato lo
  nomina; se nel frattempo modifichi il file, non cambia nulla e la barra di stato
  dice di eseguirlo di nuovo. Formatta documento sullo stesso file mentre formatta lo
  dice; un'altra scheda può formattare contemporaneamente. In modalità file grandi chiede prima
  (*Formattare big.xml?*) prima di una formattazione che più che raddoppierebbe il numero
  di righe. Questo formattatore ignora le impostazioni di formattazione descritte sopra,
  che si applicano solo tramite lemminx.
- **Struttura** elenca ogni elemento, foglie comprese, nominato con il suo nome
  qualificato e il suo attributo `name`, `id`, `match` o `ref`, ad esempio
  `xs:element name="note"` o `xsl:template match="/"`. Con il server, lo
  schema mostra solo il documento, senza le righe *Grammars* di lemminx.
- **Una DTD** (`.dtd`, `.ent`, `.mod`) elenca le sue dichiarazioni in Struttura: ogni
  elemento con i suoi attributi, poi le sue entità (`&name;` e `%name;`) e
  le notazioni. Commenti e sezioni `IGNORE` vengono saltati. Con il server,
  viene usato lo schema di lemminx stesso. Una DTD non ha anteprima ad albero XML.
- **Chiusura automatica dei tag HTML/XML**: digitare per abitudine il tag di chiusura dopo quello
  che Editora ha inserito (`x</from>`) lo scavalca invece di scriverne un secondo,
  ma solo quando è il tag di chiusura dell'elemento che stai chiudendo. Digitare
  `</b>` dentro `<p>Hello <b>world|</p>` scrive `</b>` prima di `</p>`, e un
  errore di battitura come `</itme>` diventa un tag a sé invece di rinominare il tag
  di chiusura che lo segue. Mentre scavalca il tag di chiusura, ogni tasto agisce su ciò che hai
  digitato, non sul tag di chiusura: Backspace, Ctrl/Shift/Alt+Backspace, Delete,
  Enter, Tab, un incolla e le kill di Emacs. Uno spazio prima di `>` va bene, e
  spostare il cursore pone fine allo scavalcamento. Lo stesso vale in HTML, dove i nomi dei tag
  corrispondono senza distinzione di maiuscole. Con la rinomina automatica attiva, le kill di parola di Emacs (M-DEL, M-d) su
  un nome di tag tengono il cursore in quel tag, così ridigitare il nome di un tag di chiusura
  rinomina il suo elemento.

### Installare lemminx

**Installa…** nella scheda XML, il banner su un file XML, o **Installa: Language
server…** installa **lemminx 0.31.2**, la build nativa della release
vscode-xml 0.29.3 di Red Hat su GitHub (circa 17 MB). Sia il download sia il
programma al suo interno vengono verificati con lo SHA-256 pubblicato dalla release. Al
server installato viene posta una richiesta prima di tenerlo. Le Impostazioni e
[Doctor](/docs/doctor) mostrano quale lemminx è in esecuzione, e Doctor
offre **Installa aggiornamento…** quando una versione successiva di Editora passa a uno più recente.

L'installazione lascia vuoto il comando XML nelle Impostazioni, e un comando vuoto esegue
la copia di Editora prima di qualsiasi cosa nel tuo `PATH`. **Ripristina il valore predefinito**, o
le impostazioni importate da un altro computer, quindi lo mantengono collegato.

Il banner non viene offerto mentre il server XML è disattivato. Quando il comando
XML che hai impostato punta a un programma che manca, apre le Impostazioni invece di
installare sopra di esso.

La build nativa di lemminx richiede **glibc 2.34** o successiva su Linux. Su un sistema
più vecchio Installa lo dice e non installa nulla; se il
[server Maven per `pom.xml`](#pomxml-and-the-maven-server) è
installato, i file XML usano il suo lemminx Java, mostrato come *lemminx Java
0.30.1 (ripiego)* nelle Impostazioni e in Doctor. Quel ripiego è XML semplice: non
carica mai l'estensione Maven, quindi un pom in una cartella non attendibile resta solo con lo schema,
e convalida e completa anche RELAX NG. Editora rimuove i file di firma
dai jar del server quando li installa (e sistema un'installazione precedente
al successivo avvio), cosa di cui ha bisogno il supporto RELAX NG. Un comando
XML tuo che caricherebbe lemminx-maven non viene avviato: la barra
di stato dice perché, Impostazioni → LSP lo mostra come problema e Doctor come errore.
Anche aggiornare il server Maven ferma l'XML mentre l'XML gira sul suo lemminx Java. Un server che termina appena
si avvia mostra il proprio messaggio di errore nella barra di stato, nelle Impostazioni e in
Doctor, invece di *trovato* e *OK*.

### pom.xml e il server Maven

Un `pom.xml` riceve il **server che conosce Maven**: lemminx su JVM più
l'estensione lemminx-maven, indicato come **lemminx-maven** nelle Impostazioni, in Doctor e nella
barra di stato. Aggiunge il completamento di dipendenze, plugin e GAV, il completamento di
`<scope>`, `<packaging>`, fasi, goal e parametri di `<configuration>` dei plugin,
l'hover con la versione gestita di una dipendenza e il punto in cui è gestita,
Vai alla definizione su parent, proprietà, moduli e plugin, i controlli di Maven stesso
(un artefatto che non si può risolvere, una versione gestita mancante o duplicata, un
modulo mancante), e refactoring come *Extract as new property*.
Ogni altro file XML mantiene il veloce lemminx nativo, e le
[impostazioni XML](#xml-settings) si applicano a entrambi.

Gira sul **JDK predefinito** scelto in Impostazioni → Strumenti di build (altrimenti il `java` del tuo `PATH`), sia per Installa… sia per il
server stesso. La sua radice è il pom più esterno di una catena contigua, quindi un
reactor multimodulo è servito da una sola JVM: nel progetto aperto, aperto senza
progetto, e per un progetto Maven accanto a quello aperto. La barra di stato dice
*caricato e pronto* solo quando il server segnala completata la propria inizializzazione
di Maven, poiché risponde all'handshake molto prima di poter rispondere a una richiesta. La sua
diagnostica porta il nome del server, l'avviso "resource is downloading" dello schema
viene mostrato come informazione invece che come errore, e le voci di proprietà `${…}`
vengono escluse dal completamento di un artefatto a meno che tu non abbia digitato `$`.

**Attendibilità della cartella.** Per costruire il modello Maven di un pom, lemminx-maven scarica i
parent, i BOM, i plugin e le estensioni che il pom nomina, dai repository che il
pom nomina, e carica codice di plugin nella sua JVM. Quindi serve un pom solo in una
[cartella attendibile](/docs/trusted-folders): la cartella su cui girerebbe
(la cima del reactor) deve essere attendibile. Ogni altro `pom.xml` si modifica con il
server XML semplice, che lo convalida e completa rispetto allo schema POM incluso,
e la sua scheda dice *La modifica con Maven è disattivata finché non rendi attendibile questa
cartella.* con **Rendi attendibile** e **Non ora**. **Rendi attendibile**, o
**Area di lavoro: Rendi attendibile questa cartella** dalla palette, chiede prima (Annulla è
la scelta predefinita) e poi rende attendibile il progetto aperto quando il file vi si trova, altrimenti il
reactor del pom stesso. Per qualsiasi altro file fuori dal progetto non rende attendibile nulla:
apri prima la cartella di quel file come progetto. In ogni finestra, i pom aperti della cartella,
schede in background comprese, passano allora subito al server Maven. Revocare
quell'attendibilità (Impostazioni → Avanzate → Cartelle attendibili) ferma il server Maven sulla
cartella e riporta i suoi pom al server XML, con la loro diagnostica.
Mentre il server Maven non è installato, un pom in una cartella non attendibile offre invece
di installarlo, dicendo che gira solo nelle cartelle attendibili.

**Schemi POM inclusi.** Editora include gli schemi Maven POM 4.0.0 e 4.1.0
e fornisce a entrambi i server XML su questo computer un catalogo per essi, prima dei tuoi
cataloghi. Un pom che nomina `maven-4.0.0.xsd` (via http o https, o il più vecchio
`maven-v4_0_0.xsd`) quindi si convalida e si completa con i download degli schemi
disattivati, in una cartella non attendibile o fuori da qualsiasi progetto. Le copie stanno in `cache/schemas` sotto
la cartella di configurazione di Editora; **Svuota** di Doctor sulla cache degli schemi XML le lascia.

Il **completamento** elenca gli artefatti nel tuo repository locale (`~/.m2`). **Cerca
in Maven Central completando le coordinate di pom.xml**, nella scheda del server in
Impostazioni → LSP e disattivata per impostazione predefinita, interroga anche search.maven.org mentre digiti, quindi
ciò che digiti gli viene inviato; nulla viene scaricato in anticipo. Cambiare
l'impostazione riavvia il server. Editora dice al server quale repository locale
usare, espandendo `${env.…}` e le proprietà di sistema in `<localRepository>` come
fa Maven. lemminx-maven conserva ciò che risolve in `.lemminx-maven` accanto a
quel repository: `~/.m2/.lemminx-maven` per impostazione predefinita, o accanto alla cartella
che `<localRepository>` nomina in `~/.m2/settings.xml`. I completamenti di proprietà `${env.*}`
elencano i nomi delle variabili ma non ne mostrano mai i valori. [Doctor](/docs/doctor) lo elenca come
**Archivio artefatti di lemminx-maven** con **Svuota**.

**Installarlo.** Mentre il server Maven non è installato, un `pom.xml` in una
cartella attendibile lo offre in un banner che dice cosa aggiunge, con **Installa**
e **Non ora**. Installa scarica lemminx-maven 0.12.0 e le tre librerie che
il suo bundle esclude (Guava, Commons Lang e jsoup), circa 16 MB in tutto, dal
repository Eclipse e da Maven Central, ciascuna fissata per versione e checksum,
in un'unica cartella. Poi avvia il server e gli pone una richiesta di hover prima
di tenere l'installazione. Un server che non sa rispondere viene rifiutato con il motivo,
e l'installazione precedente resta al suo posto. Quando il comando impostato per il
server punta a un programma che manca, il banner offre invece **Impostazioni…**.
L'installazione lascia vuoto il comando nelle Impostazioni, e un comando vuoto
esegue la copia di Editora, quindi **Ripristina il valore predefinito** la mantiene.

Una cartella a cui manca uno qualsiasi dei jar, o il cui jsoup non è una release 1.14,
non conta come installata: `pom.xml` ripiega sul server XML, la scheda di Impostazioni →
LSP indica *lemminx-maven: incompleto — Installa… lo ripara*, e
[Doctor](/docs/doctor) nomina i jar mancanti accanto a un pulsante
**Installa…**. Fai clic una volta per riparare la cartella. Installa mette jsoup
1.14.3, la linea di cui ha bisogno il renderer della documentazione del server; con un jsoup più recente,
ogni hover su un elemento documentato dallo schema fallisce.

**Mentre modifichi un pom:**

- **Struttura** nomina una `dependency`, un `plugin`, una `exclusion` o un'`extension` con
  il suo `groupId:artifactId`, e un `profile`, un'`execution`, un `repository` o un
  `pluginRepository` con il suo `id`, sul server Maven come sul server XML.
- L'**hover** su un plugin o una dipendenza rimanda al pom in cui è gestito;
  seguire il link apre quel pom alla riga che lo gestisce. Qualsiasi link `file:`
  che termina con `#L28` o `#L28,22` apre il file a quella riga e colonna, a meno che
  un'intestazione Markdown non risponda allo stesso nome.
- ***Extract as new property in parent*** funziona con il pom parent aperto o
  chiuso. Se il parent ha modifiche non salvate, o è cambiato su disco dopo la
  richiesta, la modifica viene rifiutata con un motivo; salvalo e riprova.
- Un **pom malformato** (uno che su disco non è XML ben formato) fermerebbe
  ovunque il completamento delle dipendenze di lemminx-maven, che offrirebbe solo *Insert
  Comment* e *Insert CDATA*. Editora invece toglie un pom del genere dall'area di lavoro
  del server Maven, così il completamento di groupId, artifactId e version
  continua a funzionare, e la barra di stato lo nomina: *broken/pom.xml escluso (XML non
  ben formato, riga 11)…*. Guarda i file che legge il server Maven:
  `pom*.xml`, `*pom.xml` e `*.pom` fino a dieci cartelle di profondità, `node_modules` e
  `build` compresi, ma non le cartelle nascoste né `target`. Editora agisce solo quando
  è il server Maven stesso a segnalare il fallimento, quindi una risposta vuota legittima
  non cambia nulla.
- lemminx-maven fallisce anche su alcuni pom che sono XML ben formato: un tag dato
  due volte o scritto male, o un DOCTYPE che dichiara entità, sotto un parent che
  non può risolvere offline. Allora la barra di stato dice una volta che il completamento Maven
  è disattivato e nomina il pom e la riga probabili, ad esempio *…probabilmente
  dup/pom.xml (`<dependencies>` compare due volte, riga 13)*; il log dell'applicazione ha
  il messaggio del server stesso.
- Una volta sistemato quel pom (salvato in Editora, o sistemato da un checkout o da un altro
  editor, in qualsiasi cartella), Editora riavvia il server Maven solo per quel progetto,
  e i suoi pom aperti passano subito al nuovo server. Il server Maven di ogni progetto
  segnala *caricato e pronto* per conto proprio.
- **XML: Riconvalida file** convalida di nuovo il pom.
