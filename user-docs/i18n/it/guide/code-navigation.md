---
title: Navigazione nel codice
description: "L'indice dei simboli del progetto, lo scorrimento fisso, l'anteprima della definizione, le schede di anteprima, i file correlati e i salti senza perdere il punto in cui eri."
source: edbc2620efc9
---

Questa pagina tratta due aspetti dello spostarsi nel codice. La **portata** è se
una cosa si può trovare del tutto, e se ne occupa l'indice dei simboli che non
richiede server. Il **flusso** è se puoi saltare senza perdere il punto in cui
eri, e se ne occupano i comandi di anteprima, di scheda di anteprima e di file
correlato.

Per i selettori, la ricerca e la ricerca in tutto il progetto, vedi
[Navigazione e ricerca](/docs/navigation).

## Vai al simbolo nel progetto

**Vai al simbolo nel progetto** (`index.gotoSymbol`) trova una classe, un metodo
o una funzione in qualsiasi punto del progetto **senza alcun language server
installato**. Editora porta con sé un proprio scanner delle dichiarazioni, quindi
il comando funziona al primo avvio e in ogni linguaggio che ha una grammatica ma
nessun server. Un progetto in una [cartella remota](/docs/remote) non ha simboli.

![Il selettore Vai al simbolo nel progetto che elenca classi e metodi il cui nome corrisponde a Keymap, ciascuno con il suo file e la sua riga](/screenshots/features/code-navigation.png "Vai al simbolo nel progetto, senza nessun language server in esecuzione.")

Copre Java, Kotlin, Groovy, Scala, Clojure, C#, Python, JavaScript, JSX,
TypeScript, TSX, Go, Dart, Rust, C, C++, Ruby, Elixir, PHP, shell e Lua.
Registra
i tipi di simbolo che uno schema può identificare in modo affidabile: tipo,
interfaccia, enum, metodo, funzione, campo, variabile e modulo. LSP ha ventisei
tipi, e per distinguerne la maggior parte serve una vera risoluzione dei tipi.

In Clojure registra il namespace e le definizioni scritte nella prima colonna
(`def`, `defonce`, `defn`, `defn-`, `defmacro`, `defmulti`, `deftest`,
`defprotocol`, `definterface`, `defrecord`, `deftype`), quindi una forma dentro
un blocco `(comment …)` viene esclusa. In Groovy, `task foo(…)` e le altre
chiamate di una build Gradle non vengono scambiate per metodi.

Negli script di shell registra le funzioni in ogni forma comune (`name()`,
`function name`, `name ()` con la graffa sulla riga successiva), compresi nomi
come `mylib::helper`, `lib.fn` e `my-fn`. Registra anche le variabili a livello
di script dichiarate all'inizio di una riga con `readonly`, `declare`, `typeset`
o `export NAME=`. Le variabili `local` di una funzione e le semplici assegnazioni
`x=1` vengono escluse. Il testo dentro un here-document o in una stringa tra
virgolette che si estende su più righe viene saltato, quindi uno script generato
o un messaggio d'uso non aggiungono nulla. Uno script senza estensione, come
`bin/release`, viene indicizzato in base alla sua riga `#!`.

In Python registra classi, funzioni e metodi (anche `async def`), le costanti
scritte in maiuscolo all'inizio di una riga (`MAX_SIZE = 10`) e gli alias di tipo
(`type Vector = list[float]`, `Json: TypeAlias = dict[str, object]`). Un metodo
mostra la classe sotto cui è indentato, classi annidate comprese, così
`Point.norm` e il `norm` di un'altra classe si distinguono. Un `def` o una `class`
dentro una stringa o una docstring vengono saltati.

Lo stesso indice alimenta le parti dedicate a file e simboli di
[Cerca ovunque](/docs/navigation#search-everywhere),
[Vai al file correlato](#go-to-related-file) e
[Vai alla definizione senza un language server](#go-to-definition-without-a-language-server).

### Viene costruito quando serve

L'indice **non** viene costruito all'apertura di un progetto, perché scorrere
ogni file è lavoro sprecato se non chiedi mai un simbolo. La prima richiesta fa
la scansione. Richiede meno di un secondo su un progetto di 650 file e viene
annunciata nella barra di stato, così non sembra un blocco. Dopo di che l'indice
è incrementale: salvare un file riesamina solo quel file, a partire dal testo già
in memoria.

Non c'è un secondo watcher del filesystem; l'[albero del progetto](/docs/workspace)
ne esegue già uno, e un file che segnala come modificato fuori dall'editor viene
riesaminato da solo. Quando l'albero non riesce a dar conto di una modifica (molti
file insieme, per esempio), l'indice viene segnato come non aggiornato e la
richiesta successiva scorre di nuovo il progetto. **Ricostruisci l'indice dei
simboli** (`index.rebuild`) forza quella scansione.

Rispetta il tuo `.gitignore` allo stesso modo di Trova nei file e dell'albero del
progetto, salta `node_modules` anche senza un `.gitignore` (vedi
[Trova nei file](/docs/navigation#find-in-files)),
salta i file oltre 2 MB, ed è limitato a 20.000 file e 400.000 simboli perché non
possa crescere senza limite in background. Con **Escludi dalla ricerca i file e
le cartelle in .gitignore** disattivato, anche `node_modules` viene scorso, ma
solo dopo i file del progetto, così un `node_modules` grande non può riempire
l'indice e lasciare fuori il tuo codice.

### Riporta meno di proposito

Quando lo scanner non è sicuro, non registra nulla. Una dichiarazione mancante ti
costa un ripiego sulla ricerca, mentre una inventata ti manda in un posto che non
esiste.

L'indice è un **ripiego** per quando non c'è un language server in esecuzione.
Dove un [language server](/docs/lsp) è in esecuzione, fa meglio sotto ogni
aspetto, quindi lì usa **LSP: Vai al simbolo nell'area di lavoro**
(`lsp.gotoSymbol`).

Disattivalo in **Impostazioni → Editor → Modifica** ("Indice dei simboli del
progetto"), oppure con `view.toggleSymbolIndex`. Disattivarlo libera i simboli
del progetto.

## Vai alla definizione senza un language server

**LSP: Vai alla definizione** (`lsp.gotoDefinition`) chiede prima al
[language server](/docs/lsp). Quando LSP è spento, quando nessun server gestisce
il file, o quando il server non trova nulla, Editora cerca da sé il nome sotto il
cursore: prima nelle dichiarazioni del file stesso, poi nell'indice dei simboli
del progetto. Una corrispondenza ci salta; più corrispondenze aprono il selettore
dei simboli. La barra di stato dice quando ha risposto l'indice, oppure che non è
stata trovata nessuna dichiarazione.

Funziona per i linguaggi che l'indice legge (vedi l'elenco sopra). In JavaScript
e TypeScript la ricerca nel file stesso segue lo scope: un parametro, una
variabile locale o un binding di `catch` porta alla sua dichiarazione nella
funzione o nel blocco che lo contiene, e un nome importato alla sua riga
`import`, anziché a un nome di primo livello che per caso coincide (vedi
[Linguaggi](/docs/languages#javascript-and-typescript)). Negli altri linguaggi il
comando ha ancora bisogno di un server. Anche Ctrl+clic su un nome richiede un
server in esecuzione.

In una pagina HTML, Vai alla definizione e Ctrl/Cmd-clic su un `href` o un `src`
aprono il file indicato dal link, all'elemento indicato dal suo `#fragment`, con o
senza server; vedi [Seguire i link](/docs/html#following-links).

Tieni premuto Ctrl (Cmd su macOS) sopra il codice per vedere dove porterebbe
Ctrl/Cmd-clic: il simbolo sotto il mouse viene sottolineato e il puntatore
diventa una mano quando Vai alla definizione può portarti da qualche parte da lì,
cioè un simbolo che il language server risolve, oppure l'`href` o lo `src` di una
pagina HTML. Fai clic per andarci; rilascia il tasto e la sottolineatura sparisce.
Non viene sottolineato nulla dove un clic non troverebbe niente, né in un file
Markdown (i suoi link hanno già lo stile dei link) o in un file aperto in modalità
file di grandi dimensioni.

## Scorrimento fisso

Lo **scorrimento fisso** fissa le intestazioni degli ambiti che contengono il
codice sopra l'area visibile, così anche in fondo a un metodo lungo vedi ancora la
classe, il metodo e il blocco a cui appartiene. Un clic su una riga fissata salta
a quell'intestazione. Le intestazioni sono i blocchi che si ripiegano, quindi in
Python derivano dall'indentazione e non serve nessun language server.

Due regole lo tengono fuori dai piedi:

- **Un'intestazione già sullo schermo non viene fissata.** Fissarla coprirebbe la
  riga vera con una copia di sé stessa.
- **Quando la catena è più profonda del limite (5 righe), si tengono le voci più
  *esterne*.** L'ambito più interno è quello che puoi dedurre dal codice che hai
  davanti; il tipo a livello di file è quello fuori dallo schermo da più tempo.

Le righe vengono ricostruite dall'evidenziazione che l'editor ha già applicato,
quindi corrispondono a ciò che c'è sullo schermo e non costano tokenizzazione in
più. Un'intestazione fissata inizia alla stessa colonna del codice, oltre il
margine, così si allinea con le righe sottostanti. È attivo per impostazione
predefinita, e spento in
[modalità file di grandi dimensioni](/docs/troubleshooting#performance) insieme
all'altro lavoro per area visibile.
Attivalo o disattivalo in **Impostazioni → Editor → Visualizzazione** o con
`view.toggleStickyScroll`.

## Anteprima della definizione

**LSP: Anteprima definizione** (`lsp.peekDefinition`) mostra una definizione
*sopra* l'editor e lascia come erano il punto in cui eri, la posizione di
scorrimento e il numero di schede.

Spesso da una definizione ti servono solo la firma e qualche riga del corpo, e
non vale la pena lasciare il punto in cui eri. L'anteprima mostra un paio di
righe di contesto e una dozzina della definizione, con l'evidenziazione della
sintassi. **Enter** fa il salto vero e **Esc** chiude l'anteprima.

Una destinazione in una libreria senza un file da leggere ripiega sul normale
Vai alla definizione invece di segnalare un errore.

Richiede un [language server](/docs/lsp) per il file.

![Una finestra di anteprima sopra Main.java che mostra il metodo checkout di Shelf.java alla riga 39, con la riga della definizione evidenziata tra quelle attorno, e in basso il suggerimento per aprire con Enter e chiudere con Esc](/screenshots/docs/peek-definition.png "Anteprima definizione su una chiamata a checkout: il corpo del metodo, letto senza lasciare Main.java.")

## Vai alla definizione in una divisione

**LSP: Vai alla definizione in una divisione** (`lsp.gotoDefinitionInSplit`)
mette la definizione in un nuovo [gruppo di editor](/docs/workspace-layout#editor-groups-two-files-at-once)
e lascia l'origine dov'era, così la chiamata e ciò che viene chiamato sono sullo
schermo insieme.

Una definizione nello *stesso file* salta senza dividere: c'è una sola scheda,
quindi la divisione la sposterebbe e lascerebbe vuoto il gruppo da cui proviene.

## Schede di anteprima

Sfogliare usa una sola scheda, per quanti file tu guardi di sfuggita. Scorrere
con le frecce un selettore, o seguire una definizione per vedere cos'è qualcosa,
riusa un unico posto il cui titolo è in **corsivo** per indicare che non è ancora
permanente, la stessa idea dell'indicatore di modifiche non salvate.

Diventa una scheda permanente quando ti impegni con essa:

- **modificare il file** la promuove, e
- **aprirlo esplicitamente** (dal selettore dei file, dall'albero del progetto,
  da qualsiasi punto che non sia un'occhiata) la promuove.

Un file già aperto non viene **mai retrocesso** in quel posto. L'hai aperto
apposta, e in quel posto verrebbe sostituito la prossima volta che guardi
qualcos'altro. Nemmeno un file con modifiche non salvate viene mai riusato.

## Vai al file correlato

**Vai: File correlato** (`nav.relatedFile`) abbina un file alla sua controparte:
un test e la classe che verifica, un header e la sua implementazione, un
componente e il suo foglio di stile. Funziona in entrambe le direzioni, e da un
test viene proposta per prima la classe sotto test. Si trova nel menu **Naviga**,
su `C-c S-t` nella mappatura dei tasti Emacs e su Ctrl+Shift+T nella mappatura dei tasti
IntelliJ.

| Da | Propone |
| --- | --- |
| `Foo.java` | `FooTest.java`, `FooTests.java`, `FooSpec.java`, `FooIT.java` |
| `FooTest.java` | `Foo.java` |
| `test_foo.py` | `foo.py` |
| `foo.c` | `foo.h` |
| `foo.cpp` | `foo.hpp`, `foo.hxx`, `foo.h` |
| `util.ts` | `util.d.ts`, `util.js` |
| `util.d.ts` | `util.ts`, `util.js` |
| `util.mts`, `util.cts` | `util.d.mts` e `util.mjs`, `util.d.cts` e `util.cjs` |
| `Button.tsx` | `Button.jsx`, `Button.css`, `Button.scss` |
| `Button.jsx` | `Button.tsx`, `Button.css`, `Button.scss` |
| `app.js` | `app.ts`, `app.d.ts`, `app.css`, `app.scss`, `app.html` |
| `index.html` | i fogli di stile e gli script che carica (`<link href>`, `<script src>`) |
| `site.css`, `main.js`, `main.mjs` | le pagine del progetto che lo caricano, per prime |
| `x_test.go`, `x.test.ts`, `x.spec.ts` | `x.go`, `x.ts` |

Le due righe sulle pagine web derivano dai link delle pagine anziché dai nomi. Da
un foglio di stile o da uno script, Editora legge fino a 500 delle pagine
indicizzate del progetto per trovare quelle che lo caricano, quindi quella
direzione richiede l'[indice dei simboli](#go-to-symbol-in-project).

Sono convenzioni, quindi Editora propone nomi candidati in ordine di preferenza e
offre solo quelli che **esistono**. Una convenzione che non vale nel tuo progetto
non costa nulla, ed è per questo che l'elenco può essere generoso. Una
controparte si trova di rado accanto al suo partner (un test sta sotto
`src/test`, un header sotto `include`), quindi la cartella accanto è solo il
primo posto in cui si cerca; l'[indice dei simboli](#go-to-symbol-in-project)
conosce ogni file del progetto e trova il resto.

Una corrispondenza si apre. Più corrispondenze offrono un selettore, poiché
`Foo.css` e `Foo.scss` possono esistere entrambi e solo tu sai quale intendevi.

A una classe Java sotto `src/main/java` senza test ne viene proposto uno: Editora
chiede di creare un test JUnit 5 nello stesso package sotto `src/test/java`, la
cartella in cui guardano Maven e Gradle, e lo apre.

## Non perdere il punto in cui eri

Un salto (Vai alla definizione, un clic in Struttura, un risultato di ricerca)
scorre lateralmente fino alla colonna della destinazione oltre che alla sua riga,
così la riga non viene mai mostrata con l'inizio tagliato e una destinazione
lontana su una riga lunga è sullo schermo.

Qui lavorano insieme tre cose, e ciascuna è documentata dove si trova:

- [**Indietro e Avanti**](/docs/navigation#back-and-forward) percorrono l'elenco
  dei salti.
- [**Posizioni recenti**](/docs/navigation#recent-locations) elenca il percorso
  della sessione con la riga in cui eri, e mostra un'anteprima mentre lo scorri
  con le frecce.
- [**Segnalibri**](/docs/bookmarks-notes) segnano i posti in cui vuoi tornare
  deliberatamente, e un **mnemonico** ne trasforma uno in una sola scorciatoia.

Ogni mappatura dei tasti associa Indietro e Avanti; i segnalibri hanno scorciatoie
predefinite solo nella mappatura dei tasti Emacs. Anteprima definizione è associata
nella [mappatura dei tasti IntelliJ](/docs/keymaps#java-chords) (`Ctrl+Shift+I`) e
nella mappatura dei tasti VS Code (`Alt+F12`), e File correlato in IntelliJ
(`Ctrl+Shift+T`) ed Emacs (`C-c S-t`). Vai al simbolo nel progetto, Posizioni
recenti e Vai alla definizione in una divisione non hanno una scorciatoia
predefinita. Associa quelli che usi da **Impostazioni → Mappature tasti**.
