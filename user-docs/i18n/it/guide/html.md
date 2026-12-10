---
title: HTML
description: "Chiusura e rinomina automatica dei tag, commenti e rientro dentro style e script, link da seguire, controlli del markup, template e formattazione."
source: 645205c73e42
---

I file che terminano in `.html`, `.htm` e `.xhtml` si aprono come HTML. Quasi tutto ciò che questa
pagina descrive funziona subito: evidenziazione, modifica dei tag, commenti,
ripiegamento, Struttura, controllo ortografico, snippet, link da seguire, controlli del markup
e Formatta documento non richiedono nessuna installazione. Il
[language server HTML](/docs/html-language-server) aggiunge completamento, hover,
problemi nel CSS e nel JavaScript incorporati e un proprio formattatore. L'[anteprima in tempo reale](/docs/html-live-preview)
apre la pagina nel tuo browser e la ricarica mentre
modifichi.

## Aprire i file HTML

Oltre alle tre estensioni, un file il cui nome non dice nulla (senza estensione)
si apre come HTML quando inizia con `<!doctype html` o con un tag `<html>`, in maiuscolo o minuscolo,
dopo un eventuale byte-order mark, righe vuote e commenti `<!-- -->`.
Un file `.txt` resta testo semplice.

Anche i **template** si aprono come HTML:

- I file Jinja, Nunjucks, Twig, Liquid, Mustache, ERB, EJS ed EEx e HEEx
  di Elixir (`.html.erb`, `.erb`, `.ejs`, `.njk`, `.jinja`, `.jinja2`, `.j2`,
  `.twig`, `.liquid`, `.mustache`, `.html.eex`, `.leex`, `.heex`) sono **HTML
  Template** nella barra di stato. EEx e HEEx colorano l'Elixir che contengono come
  Elixir: `<%= %>`, e in HEEx `{@assigns}` e attributi come
  `:if={…}`, con i tag `<.component>`.
- I file Handlebars (`.hbs`, `.handlebars`) sono **Handlebars**.

Entrambi ricevono i colori dell'HTML, la chiusura e la rinomina automatica dei tag, il ripiegamento, la Struttura,
il controllo ortografico, gli snippet HTML e i commenti `<!-- -->` (una riga di codice
di template riceve il commento del motore stesso; vedi
[Commenti e rientro](#comments-and-indentation)). Il language
server HTML legge un HTML Template con i suoi tag di template svuotati, così
l'HTML attorno riceve completamento, hover, coppie di tag e la struttura, e la
sintassi del template non viene mai segnalata come errore. I template non vengono formattati
(vedi [HTML Template nel server](/docs/html-language-server#html-templates)).
I file Handlebars ricevono il completamento, l'hover e la formattazione del server così come
sono. Un template che porta il nome del file che produce,
come `nginx.conf.j2`, `config.yml.erb` o `theme.css.liquid`, si apre invece nel linguaggio di quel
file, così un template di Ansible o di Chef non viene chiamato HTML.
`page.html.erb` resta un HTML Template. Per scegliere tu un linguaggio, fai clic sul
linguaggio nella barra di stato (vedi [Evidenziazione, completamento e ortografia](/docs/languages#when-the-file-name-says-nothing)).

## Modificare i tag

- **Chiusura automatica.** Digitare il `>` che termina un tag di apertura inserisce il suo tag di chiusura
  dopo il cursore: `<section>` dà `<section>|</section>`. Gli elementi vuoti
  come `<br>`, `<img>` e `<input>` non ne ricevono.
- **Digitare comunque il tag di chiusura.** Se digiti `</section>` per abitudine, il `/`
  si unisce al tag di chiusura già presente e il resto lo scavalca, così non
  ne ottieni un secondo. Si unisce solo il tag di chiusura dell'elemento che stai chiudendo:
  digitare `</b>` dentro `<p>Hello <b>world|</p>` scrive `</b>` prima di
  `</p>`. I nomi dei tag corrispondono in maiuscolo o minuscolo. Mentre lo scavalchi
  non compare nessun elenco di completamento.
- **Rinomina automatica.** Modificare il nome di un tag di apertura rinomina il suo tag di chiusura, e
  viceversa. Dove il language server sa quali tag formano una coppia (il
  server HTML, lemminx per XML, il server TypeScript per i tag JSX e TSX,
  frammenti compresi, e il server Astro), Editora glielo chiede quando il cursore
  si ferma in un nome di tag, e segue la sua risposta. Digitare uno spazio o qualsiasi altra cosa
  che non può far parte di un nome chiude l'accoppiamento, così `<div class` non
  rinomina il tag di chiusura. Un solo Annulla annulla un tasto premuto e il suo compagno rinominato
  insieme.
- **Virgolette degli attributi.** In un tag di apertura, digitare `=` subito dopo il nome di un attributo
  inserisce le virgolette scelte in **Virgolette dopo un = digitato o completato**
  (Impostazioni → Editor → Modifica, accanto a **Chiusura automatica dei tag HTML/XML**), con il
  cursore dentro: `<a class=` dà `<a class="|">` con *Virgolette doppie* (il
  predefinito), o `<a class='|'>` con *Virgolette singole*; *Senza virgolette* lascia il `=`
  com'è. La stessa scelta vale per un attributo scelto dal completamento del language
  server, e si può cambiare anche con i language server disattivati.
  - I binding di Angular contano come nomi di attributo: `=` dopo `(click)`, `[value]`,
    `[(ngModel)]` o `*ngIf` porta anch'esso le sue virgolette, come in
    `<button (click)="|">`.
  - Se poi digiti tu stesso la stessa virgoletta, viene presa come virgoletta di apertura,
    così digitare `class="x"` dà comunque `class="x"`.
  - Digitare l'altra virgoletta sostituisce la coppia, così digitare `class='x'` dà
    `class='x'` anche con le virgolette doppie scelte.
  - Uno spazio o un `>` digitato mentre la coppia è ancora vuota toglie la coppia,
    così digitare `a=>` dà `a=>`.
  - Non vengono aggiunte virgolette dentro i tag di template (`{% %}`, `{{ }}`, `<% %>`), né
    nel codice di uno `<script>`, anche lungo.

  Fa parte della chiusura automatica, nelle pagine HTML e nei template, non in XML.

La chiusura e la rinomina automatica sono attive per impostazione predefinita. Disattivale con **Chiusura automatica
dei tag HTML/XML** e **Rinomina automatica del tag accoppiato HTML/XML** in Impostazioni → Editor →
Modifica, o con *Vista: Attiva/disattiva la chiusura automatica dei tag* (`view.toggleAutoCloseTags`)
e *Vista: Attiva/disattiva la rinomina automatica dei tag* (`view.toggleAutoRenameTag`).

## Commenti e rientro

**Modifica: Attiva/disattiva commento** (`edit.toggleComment`; `M-;` nella mappatura dei tasti Emacs,
Ctrl+/ nelle altre, ⌘/ su macOS) usa la sintassi del punto in cui si trova la selezione:

- `<!-- -->` nel markup,
- `/* */` dentro uno `<style>`,
- `//` dentro uno `<script>`.

Su una riga che contiene anche i tag, come `<script>init()</script>`, viene commentato
solo il codice, con `/* */`. Una selezione che va dal markup a
uno script o a uno stile viene rifiutata, e la barra di stato dice *La selezione va dall'HTML
a uno script, uno stile o un blocco PHP: commenta ogni parte separatamente*. Il
contenuto di `<script type="text/x-template">` conta come markup.

**In un template**, una riga che contiene codice di template (`{% %}`, `{{ }}`, `{# #}`,
`<% %>`) viene commentata nella sintassi del motore stesso, perché un commento HTML non
ferma un motore di template: `<!-- {% include "x" %} -->` include comunque, e
`<!-- <% deleteAll() %> -->` viene comunque eseguito.

| Motore | File | Commento |
| --- | --- | --- |
| Jinja, Twig, Nunjucks | `.jinja`, `.jinja2`, `.j2`, `.twig`, `.njk` | `{# … #}` |
| Liquid | `.liquid` | `{% comment %} … {% endcomment %}` |
| ERB, EJS | `.erb`, `.ejs` | ogni tag diventa un tag di commento: `<%= x %>` dà `<%#= x %>` |
| Handlebars | `.hbs`, `.handlebars` | `{{!-- … --}}` |
| Mustache | `.mustache` | `<!-- … -->`, con ogni tag trasformato in tag di commento: `{{x}}` dà `{{!x}}` |

Mustache non ha un commento di blocco: il suo `{{! }}` termina al primo `}}`, quindi una
riga commentata finirebbe prima del tempo. Ogni tag sulla riga diventa invece un tag di commento
(`{{{x}}}` dà `{{!{x}}`, e un commento `{{! c}}` dà `{{!! c}}`),
e la riga viene racchiusa in `<!-- -->`. Togliere il commento annulla entrambe le cose.

In ERB ed EJS, un tag che è già un commento (`<%# note %>`) riceve un secondo
`#` quando commenti il blocco in cui si trova, e togliere il commento toglie un `#` da
ogni tag, così commentare e poi scommentare un blocco ti restituisce i tuoi
commenti `<%# … %>`.

Una pagina `.html` viene giudicata da ciò che usa:

- `<% %>` è ERB.
- `{%` o `{#` è Liquid in una pagina con front matter o sotto `_includes/` o
  `_layouts/` (Jekyll). Altrimenti è Django o Jinja, e ogni riga riceve il
  proprio `{# #}`, poiché il commento di Django è di una sola riga.
- I blocchi Handlebars (`{{#each}}`, `{{/if}}`) prendono `{{!-- --}}`.
- Le azioni dei template Go (`{{ if }}`, `{{ range }}` di Hugo) prendono `{{/* */}}`.
- Una pagina con solo `{{ value }}` di Angular o Vue mantiene `<!-- -->`.

Le righe senza codice di template mantengono `<!-- -->`, e un commento che si anniderebbe viene
rifiutato.

**In un file PHP** la parte HTML viene commentata con `<!-- -->`, e il codice di una
riga che apre un blocco PHP viene commentato al suo interno: `<?php echo 1; ?>` dà
`<?php /* echo 1; */ ?>`. Una selezione che inizia su una riga con solo `<?php`
commenta le righe di codice sotto di essa. Su una riga con solo `<?php`, o con un echo `<?=`,
la barra di stato dice *Questa riga apre un blocco PHP: commenta il codice dopo
l’apertura, o seleziona le righe sotto*.

**Enter** dopo un tag di apertura fa rientrare la riga successiva. Dentro uno `<script>` o
uno `<style>`, Enter segue invece le regole delle graffe: rientra dopo `{`, e una
`}` digitata si allinea con la sua apertura. Enter tra `<style>` e `</style>` (o
`<script>` e `</script>`) apre una riga rientrata e mette il tag di chiusura su una
riga a sé sotto di essa.

**Tab** nello spazio iniziale di una riga la fa rientrare di nuovo:

- In uno `<script>` o `<style>` inline, Tab segue le graffe del codice
  che contiene. La prima riga di codice sta un livello dentro il tag di apertura, e
  `</script>` si allinea con `<script>`.
- Su una riga dentro `<pre>` o `<textarea>` (o `<listing>`, `<xmp>`,
  `<plaintext>`), Tab mantiene lo spazio della riga e sposta il cursore alla
  fine del suo rientro. Su una riga vuota, o con il cursore a metà riga, inserisce
  un rientro.

Queste righe non vengono mai inviate al language server per il rientro, così il codice e
il testo preformattato non vengono spinti al rientro del markup.

Enter e Tab trovano lo `<script>` o lo `<style>` in cui si trovano come fa un browser,
leggendo all'indietro fino a 100.000 caratteri: un lungo script inline mantiene le
regole delle graffe fino in fondo, e una stringa in uno script che contiene `'<style>'`
o `'<pre>'` non lo termina, perché lo termina solo `</script>`.

## Ripiegamento e Struttura

Gli elementi che occupano più righe si ripiegano. Senza il language server, Editora
li ripiega da sé: i nomi dei tag corrispondono in maiuscolo o minuscolo (`<DIV>`…`</div>`), gli elementi
vuoti non aprono nulla, e il contenuto di `<script>` e `<style>` viene saltato,
così uno script che contiene `a < b` non rompe i ripiegamenti sotto di esso. Con il server
in esecuzione, vengono usate le sue aree di ripiegamento (vedi
[Ripiegamento e selezione](/docs/lsp-editing#folding-and-selection)).

**Struttura** mostra lo schema della pagina:

- **Con il server**, Struttura, **Struttura: Vai a…** e le breadcrumb elencano
  ogni elemento, compresi i fratelli ripetuti (ogni link di un `<nav>`, un secondo
  `<script>`), e le funzioni di ogni script inline.
- **Senza di esso**, Editora etichetta gli elementi come fa il server
  (`header#hero.card`, il tag, poi `#id`, poi `.class`) ed elenca gli elementi che
  occupano più righe, più i titoli di una riga (da `<h1>` a `<h6>`) e gli elementi
  con un `id`. I tag di chiusura omessi, gli elementi vuoti e il contenuto degli script vengono gestiti.
  Il **Limite di elementi della Struttura** del server XML (vedi
  [Impostazioni XML](/docs/xml#xml-settings), 5.000 per impostazione predefinita) limita quanti ne vengono
  elencati.

![widget.html con la finestra strumenti Struttura aperta e nessun language server: html, head, body, main.widget, h1, p#count.count e div.buttons, ognuno con la sua riga](/screenshots/docs/html-structure.png "Struttura senza il language server: elementi etichettati con il tag, poi #id, poi .class.")

## Controllo ortografico

In una pagina HTML viene controllato il testo che i visitatori leggono, e i commenti. I tag e
i nomi degli attributi no, e nemmeno la maggior parte dei valori degli attributi. I valori
che i visitatori leggono vengono controllati: `alt`, `title`, `placeholder`, `aria-label` e
`aria-description`. Il contenuto di `<script>`, `<style>`, `<pre>`, `<code>`,
`<kbd>`, `<samp>` e `<var>` viene saltato, mentre il resto di una riga che contiene
uno `<script>` inline viene comunque controllato. Un tag citato in un commento non
disattiva il controllo, e il suo nome non viene controllato come parola. Le espressioni
e i tag di template (`{{ … }}`, `{% … %}`, `<% … %>`) vengono saltati ovunque
si trovino, anche nei valori di `title` e `alt`; i commenti di template (`{# #}`,
`<%# %>`) vengono controllati come prosa. Vedi
[Controllo ortografico](/docs/languages#spell-checking).

## Snippet e nuovi file

Gli snippet coprono gli elementi per nome, con le forme `div.` e `div#`, `!` e
`html5` per una pagina intera, e snippet CSS e JavaScript dentro `<style>` e
`<script>`; vedi [Snippet HTML](/docs/snippets-templates#html-snippets).

**Modello: Nuovo file da modello…** (`template.new`) ha **HTML Page** (una pagina HTML5
minima) e **HTML Page + CSS** (la pagina e un foglio di stile che collega), entrambi
con `<!DOCTYPE html>`, `UTF-8` e il meta viewport. **File: Nuovo file di
tipo…** (`file.newFileOfType`) → **HTML** crea lo stesso tipo di pagina.

## Emmet

Tab dopo un'abbreviazione [Emmet](https://emmet.io) la espande, nei file HTML
e nei template HTML:

| Digiti | Ottieni |
| --- | --- |
| `ul>li.item$*3` | un elenco di tre voci, con le classi da `item1` a `item3` |
| `nav>a{Home}+a{About}` | un nav con due link |
| `.card>h2+p` | un `div` di classe `card` che contiene un titolo e un paragrafo |
| `table>tr*2>td*3` | una tabella di due righe e tre colonne |
| `form>label+input[type=email name=email]` | un modulo con un campo con etichetta |

La sintassi è quella di Emmet: un nome di elemento (nessuno dà `div`, o ciò che il genitore
implica: `li` in un elenco, `td` in una riga), `#id`, `.class`, `[attr=value]` e
`{text}`; `>` entra, `+` aggiunge un fratello, `^` risale, `*N` ripete e
`(…)` raggruppa. `$` numera un elemento ripetuto (`$$` lo completa con zeri, `$@3` parte da 3,
`$@-` conta all'indietro). Gli attributi e gli elementi vuoti sono tab stop: Tab si sposta
tra di essi, come in uno snippet. Il testo tra graffe può contenere spazi.

Tab espande solo ciò che è chiaramente un'abbreviazione: una che usa un operatore, o
che nomina un singolo elemento HTML. Una parola semplice come `hello`, `file.txt` o
`self-contained` resta come è stata digitata, e così qualsiasi cosa in uno `<script>`, in uno
`<style>`, dentro un tag o dentro un tag di template (`{{ … }}`, `{% … %}`). Quando
il trigger di uno snippet termina un'abbreviazione (`ul>li`), si espande l'intera abbreviazione;
un trigger digitato da solo (`a`) resta lo snippet. **Emmet: Espandi abbreviazione** (`emmet.expandAbbreviation`)
espande qualsiasi abbreviazione, compreso un elemento personalizzato come `my-card`. **Espandi
le abbreviazioni Emmet con Tab in HTML** in Impostazioni → Snippet disattiva l'espansione
con Tab.

## Seguire i link

**Vai alla definizione** (`lsp.gotoDefinition`: `M-.` nella mappatura dei tasti Emacs, F12 nelle
mappature dei tasti VS Code, CUA e Sublime, Ctrl+B in quella di IntelliJ) o **Ctrl/Cmd-clic**
su un attributo `href`, `src`, `poster`, `action` o simile apre il file che
nomina. Funziona con o senza il language server HTML, e con LSP disattivato.

Editora risolve prima il link da sé, come fa un browser, e chiede al
language server solo quando questo non nomina nulla su disco:

- Il `<base href>` della pagina viene seguito, una `?query` viene scartata, `%20`, `%23` e
  gli altri escape vengono decodificati. Così uno `style.css?v=3` con cache-busting, una pagina che
  usa `<base href>` e un file chiamato `C#notes.html` (collegato come
  `C%23notes.html`) aprono il loro file, anche con il server HTML in esecuzione.
- Un link relativo alla radice (`/css/site.css`) parte dalla radice che il
  [language server HTML](/docs/html-language-server) ha per la pagina, che
  un server sia in esecuzione o no: il progetto, per una pagina che ne fa parte. Per una pagina fuori
  dal progetto, è la cartella più vicina, da quella della pagina in su, con un
  `package.json` o un `.git` (uno nella tua cartella home o sopra di essa non
  conta), altrimenti il sito della pagina stessa, la cartella che contiene il suo `index.html` più in alto,
  come lo trova l'[anteprima in tempo reale](/docs/html-live-preview#what-is-served). I
  [controlli del markup](#markup-checks) usano la stessa radice.
- Un link con un `#fragment` apre il file all'elemento il cui `id` (o
  `<a name>`) corrisponde. Un link che è solo `#top` si sposta all'interno della pagina. Un frammento
  che non nomina alcun elemento dice *Nessun elemento ha l’id «top»*.
- Un link a una cartella apre il suo `index.html`. Una cartella che non ne ha uno dice
  *pages/ è una cartella senza index.html*.
- Un indirizzo web chiede **Aprire https://… nel browser?** con **Apri**, ogni
  volta, e poi si apre nel tuo browser.
- Un link a un file che non esiste dice *File non trovato: missing.html*.
  `mailto:`, `javascript:` e i valori di template (`{{ url }}`) dicono *Niente da
  aprire per …*.

## Controlli del markup

Editora controlla da sé il markup di una pagina HTML e segna tre cose come
avvisi:

- un elemento che non viene mai chiuso: *L’elemento \<div\> non è chiuso*;
- un tag di chiusura che non chiude nulla: *Il tag di chiusura \</span\> non chiude alcun elemento aperto*;
- un link a un file locale che non esiste: *File non trovato: missing.html*.

Gli elementi il cui tag di chiusura è facoltativo (`<li>`, `<p>`, `<td>`, `<option>` e gli
altri che l'HTML ammette), gli elementi vuoti, i commenti e il contenuto di `<script>` e
`<style>` non contano mai. Come in un browser, `/>` chiude solo un elemento vuoto o un
elemento dentro `<svg>` o `<math>`: `<div/>` e `<x-icon/>` aprono il loro elemento,
e un `<a href=/about/>` minificato è un normale tag di apertura.

I **template Angular** vengono compilati da Angular, che chiude qualsiasi elemento con
`/>`, quindi lì `<app-header />` è chiuso. Una pagina conta come template Angular
quando è un file `*.component.html`, quando un `angular.json` si trova in una cartella
sopra di essa (fino alla radice del progetto), o quando usa la sintassi di Angular (`@if (…) {`,
`@for`, `@switch`, `@defer`, `*ngIf=`, `[value]="…"`, `(click)="…"`) fuori dal
codice che si limita a mostrare. Una semplice pagina HTML segnala comunque `<my-el />` come non chiuso.

Il controllo dei file mancanti guarda solo i link la cui ultima parte ha un'estensione, così
percorsi come `/about` e `docs/` non vengono segnalati, e salta gli indirizzi web, gli
`action` dei moduli e `<base>`. Viene eseguito solo per le pagine su questo computer. Un link non viene
segnalato quando il file c'è per lo strumento di build del sito:

- un link relativo alla radice (o qualsiasi link sotto un `<base href>` relativo alla radice) nomina
  un file nella cartella `public/` o `static/` del progetto (Vite, Create React
  App, Angular, SvelteKit, Hugo); senza un progetto, contano quelle cartelle accanto alla
  pagina;
- un link relativo alla pagina nomina un file allo stesso percorso sotto `public/` o
  `static/`, in un progetto la cui radice ha il file di uno strumento di build: `package.json`,
  `angular.json`, `vite.config.*`, `svelte.config.*`, `hugo.toml` (`.yaml`,
  `.json`) o `config.toml`. Su un semplice sito statico, senza nessuno di questi, un
  link relativo alla pagina il cui file esiste solo sotto `public/` viene segnalato come
  mancante, perché niente lo servirà da lì;
- `assets/` non è una di queste cartelle (Angular serve `src/assets` su
  `/assets/`, e Hugo compila il suo `assets/` invece di pubblicarlo): un link
  a `img/logo.png` il cui file si trova solo in `assets/img/logo.png` viene segnalato come
  mancante;
- in un template Angular, un link relativo alla pagina nomina un file nella cartella dei sorgenti
  dell'app (la cartella più vicina sopra che contiene un `index.html`, di solito `src/`) o
  nel `public/` o `static/` del progetto, così l'`assets/logo.svg` di un componente
  viene trovato in `src/assets/`;
- il link contiene un segnaposto di build come `%PUBLIC_URL%`;
- un `.css` mancante ha un sorgente `.scss`, `.sass` o `.less` con lo stesso nome
  nella stessa cartella (Jekyll compila `assets/css/style.css` da uno di essi).

Un link relativo alla radice parte dalla stessa radice di
[Vai alla definizione](#following-links), anche per una pagina fuori dal progetto.

I segni seguono il disco: creare, eliminare o rinominare un file collegato li aggiorna
senza modificare la pagina.

**Pagine template.** Una pagina `.html` che usa la sintassi di un template (Django, Jinja,
Jekyll, Hugo, Handlebars, ERB: `{% %}`, `{# #}`, `<% %>`, `{{#each}}`,
`{{ if }}`…) non viene controllata per elementi non chiusi e tag di chiusura isolati, poiché
i suoi tag sono divisi tra più file; i suoi link invece sì. Lo stesso vale per una pagina
in una cartella di template (`templates/`, `_includes/`, `_layouts/`, `layouts/`,
`partials/`, `_partials/` o `includes/`) tra la radice del progetto e la
pagina. Una pagina che ha solo `{{ value }}` di Angular o Vue viene controllata come al solito.
La sintassi di template conta solo nel markup della pagina stessa, non nel codice che mostra o
che contiene come dati: una pagina che mostra `{% if %}` in un `<pre>` o `<code>` (o in una
`<textarea>`, un commento, uno `<style>` o uno `<script>`), o che tiene un template
Underscore in uno `<script type="text/template">`, viene comunque controllata per gli elementi
non chiusi, e viene comunque formattata.

Con il language server HTML, questi avvisi si uniscono alla diagnostica del server
nella finestra Problemi e nel contatore dei problemi, con `editora` come
origine. Senza di esso, compaiono come sottolineature ondulate nella pagina, con il messaggio
al passaggio del mouse, ma non nella finestra Problemi.

I controlli si applicano ai file `.html` e `.htm`, non a `.xhtml` né ai template. Sono
attivi per impostazione predefinita; disattivali con **Controllo del markup HTML** in Impostazioni →
Editor → Modifica.

## File correlato

**Vai: File correlato** (`nav.relatedFile`) da una pagina propone prima i fogli di stile e
gli script che carica (`<link href>`, `<script src>`), quelli che esistono.
Da un file `.css`, `.js` o `.mjs` propone le pagine del progetto che lo caricano.
Questa direzione legge le pagine indicizzate del progetto, quindi richiede l'[indice dei
simboli](/docs/code-navigation#go-to-symbol-in-project). Vedi
[Vai al file correlato](/docs/code-navigation#go-to-related-file).

## Formattazione

**Formatta documento** (`lsp.formatDocument`: `C-c l f` nella mappatura dei tasti Emacs,
Shift+Alt+F nelle mappature dei tasti VS Code, CUA e Sublime, Ctrl+Alt+L in quella di IntelliJ)
formatta un file HTML con o senza il language server.

**Con il server**, viene usato il suo formattatore, con le impostazioni della
[scheda HTML](/docs/html-language-server#settings--lsp--html):

- Il contenuto di `<pre>`, `<code>` e `<textarea>` resta esattamente com'è scritto,
  così gli esempi di codice e il valore predefinito di una textarea mantengono i loro spazi. Il codice
  di `<script>` non viene mai riorganizzato come HTML; viene formattato come JavaScript.
- È Editora, non il server, a gestire il ritorno a capo finale: il file
  termina con uno quando il suo `insert_final_newline` dell'EditorConfig lo dice, altrimenti quando
  l'oggetto `html` del progetto imposta `format.endWithNewline`, altrimenti quando ne aveva uno
  prima. Così non compare una riga vuota prima di ogni `</style>`, e formattare una
  pagina già formattata dice *Già formattato* e non lascia alcun passo di
  annullamento, anche con `insert_final_newline = true`.
- Il codice in uno `<script>` riceve la spaziatura JavaScript di VS Code
  (`function f() { return 1 }`), e uno `<style>` la formattazione CSS di VS Code.
- Le righe lunghe vanno a capo al `max_line_length` dell'EditorConfig del file (mai, con
  `off`), altrimenti ad **Andare a capo alla colonna** (120 per impostazione predefinita).
- Il rientro è quello del file stesso: `indent_style` e
  `indent_size` dell'EditorConfig, altrimenti quello che il file usa già.

**Formatta selezione** formatta solo le righe selezionate. Quando il server va
in timeout, si ferma o rifiuta, la barra di stato dice *Formattazione non riuscita: …* con il motivo
invece di *Già formattato*.

**Senza il server** (LSP disattivato, o nessun server HTML in esecuzione), il formattatore
di Editora mette un elemento di blocco per riga e rientra secondo l'annidamento, nell'unità
di rientro del file.

- Solo gli elementi di blocco ricevono una riga propria. Tutto il resto resta nella
  riga di testo in cui si trova: `<select>`, `<textarea>`, `<svg>`, `<video>`, gli elementi
  personalizzati e un commento dentro una parola (`foo<!-- x -->bar`), così la formattazione non aggiunge
  spazi alla pagina resa.
- Il contenuto di `<pre>` e `<textarea>` viene mantenuto esattamente. Il codice in uno
  `<style>`, o in uno `<script>` JavaScript o JSON, mantiene i propri rientri relativi
  e si sposta con il suo tag di apertura, un livello dentro di esso, e un tag di chiusura su
  una riga a sé si allinea con il tag di apertura. Quando una stringa nel codice si estende su
  più righe, si sposta solo il tag di chiusura.
- Qualsiasi altro script, come uno `<script type="text/x-template">` che contiene un
  template Vue o Underscore, viene mantenuto esattamente com'è scritto.
- In una pagina che usa il control flow di Angular, le righe di un blocco `@if`, `@for`,
  `@switch`, `@case` o `@defer` (e dopo un `} @else {`) vengono rientrate
  di un livello al suo interno, e la `}` che lo chiude si allinea con il suo `@`.
- I tuoi a capo attorno al testo vengono mantenuti, e fino a una riga vuota consecutiva.

Dice *Formattato con il formattatore HTML integrato*. Quando un tag, un commento,
uno script o un `<pre>` resta aperto, dice *Non formattato: un tag, un commento, uno script
o un \<pre\> non è chiuso* e non cambia nulla.

**Le pagine template non vengono formattate**, né con il server né senza: una pagina `.html`
che usa la sintassi di un template (Django, Jinja, Hugo, Handlebars, ERB: `{% %}`,
`<% %>`, `{{#each}}`, `{{ if }}`…) nel proprio markup, come per i
[controlli del markup](#markup-checks), viene lasciata com'è con *Non formattato: questa pagina
usa la sintassi di un template*, perché un formattatore romperebbe i suoi tag. In un file HTML
Template (Jinja, Twig, ERB…), che nessun server legge, Formatta documento dice
*Nessun formattatore disponibile per questo file*, con LSP attivo o disattivato. I file Handlebars
(`.hbs`) vengono comunque formattati con il server.

## Altro su HTML

- [Language server HTML](/docs/html-language-server): installare il language server HTML, il completamento, l'hover e i controlli che aggiunge, il selettore di colore, le sue impostazioni e ciò che non fa.
- [Anteprima in tempo reale HTML](/docs/html-live-preview): apri una pagina HTML nel tuo browser dal server locale di Editora e falla ricaricare mentre scrivi, per file locali, cifrati e remoti.
