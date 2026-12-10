---
title: Language server HTML
description: "Installare il language server HTML, il completamento, l'hover e i controlli che aggiunge, il selettore di colore, le sue impostazioni e ciò che non fa."
source: f42e420f7a7a
---

Fa parte di [HTML](/docs/html).

Il server HTML è **vscode-html-language-server**, dal pacchetto npm
**vscode-langservers-extracted**: i server HTML, CSS e JSON
estratti da VS Code. Una sola installazione li fornisce tutti e tre
(anche `vscode-css-language-server` e `vscode-json-language-server`). È un
programma Node.js, quindi richiede **Node.js**.

Se i language server sono disattivati, il primo file HTML (o CSS) aperto da una finestra chiede
**Attivare l’intelligenza del codice HTML?**, con **Attiva** e **Non ora**.
L'interruttore è **Abilita LSP (language server)** in Impostazioni → LSP. Vedi
[Language server](/docs/lsp).

Il server legge i file `.html`, `.htm` e `.xhtml`, i file Handlebars e
gli HTML Template (vedi [HTML Template](#html-templates)). Gira una volta per radice dell'area di lavoro: il progetto, altrimenti la cartella più vicina
con un `package.json` o un `.git` (uno nella tua cartella home o sopra di essa
non conta). Una pagina sciolta di un sito statico che non ha né l'uno né l'altro ha come radice la
sua [radice del sito](/docs/html-live-preview#what-is-served), la stessa cartella servita dall'anteprima in tempo reale. Quali
casi condividono una radice con l'anteprima è spiegato in
[Cosa viene servito](/docs/html-live-preview#what-is-served). I file HTML mantengono il loro server fino a 50.000
righe.

## Installarlo

**Installa** nel banner di un file HTML, **Installa…** nella scheda HTML in
Impostazioni → LSP, **Installa…** di Doctor, o **Installa: Language server…**
(`install.languageServer`) esegue npm per mettere **vscode-langservers-extracted
4.10.0** nella cartella di Editora, `plugins/lsp/web` dentro la
[cartella di configurazione](/docs/configuration), non `npm install -g`. La 4.10.0 è la
versione con cui Editora è testato, non l'ultima di npm. Servono solo Node.js e npm.
Il banner dice cosa fa Installa prima che tu faccia clic:

> Il language server HTML non è installato. Installa aggiunge
> vscode-langservers-extracted 4.10.0 con npm (richiede Node.js) nella cartella
> di Editora; lo stesso pacchetto porta i server HTML, CSS e JSON.

Quando nella scheda **Node.js** in **Impostazioni → Strumenti
di build** è scelto un Node.js che ha npm accanto, Installa usa quel npm, quindi funziona senza
niente nel tuo `PATH`; altrimenti usa il npm del tuo `PATH`. Quando non ne trova
nessuno dei due, il banner lo dice prima che tu faccia clic: npm *non è stato trovato né nel PATH
né accanto al Node.js scelto nelle Impostazioni*, con il consiglio di installare Node.js
o di sceglierne uno nelle Impostazioni.

L'installazione collega anche le librerie TypeScript che il server HTML cerca, così
il JavaScript in una pagina riceve il DOM e la libreria standard. Una copia installata
con npm per conto proprio (`npm install -g vscode-langservers-extracted`) non riesce a caricarle:
dopo `document.` non si completa nulla e non c'è aiuto sui parametri.
Quando il server HTML in uso è una copia del genere, la prima pagina HTML aperta da una finestra
lo segnala in un banner, una volta:

> Questa copia del language server HTML (da una precedente installazione npm) non riesce
> a caricare le librerie di TypeScript, quindi il JavaScript in \<script\> non ha il completamento
> del DOM né della libreria standard. Installa aggiornamento mette al suo posto la copia di Editora, che le ha.

Il suo pulsante **Installa aggiornamento** installa la copia di Editora e vi sposta i server in esecuzione.
Il banner non viene mostrato quando il comando HTML è tuo.
Anche la riga HTML di [Doctor](/docs/doctor) avvisa di una copia del genere
e offre **Installa aggiornamento**.

Con i comandi HTML, CSS e JSON lasciati vuoti in Impostazioni → LSP, Editora
esegue prima la propria copia, poi una nel tuo `PATH`. Un comando che imposti tu vince
sempre; un comando che è solo il testo predefinito
(`vscode-html-language-server --stdio`) conta come vuoto. Il server gira sul
Node.js scelto nella scheda **Node.js** in **Impostazioni → Strumenti di build**, altrimenti su
`node` nel tuo `PATH`. Il `.nvmrc` o il `.node-version` di un progetto non
lo cambiano, quindi un Node.js vecchio fissato per il progetto non può rompere il server.

## Cosa aggiunge il server

- **Completamento** di elementi, attributi e dei loro valori, con la documentazione
  MDN di ogni voce accanto all'elenco come testo formattato, con un link **MDN
  Reference** funzionante. Il CSS in un `<style>` o in uno `style=""` si completa come un
  foglio di stile, e il JavaScript in un `<script>` o in un attributo `on…=""` riceve il DOM
  e la libreria standard: completamento dopo `document.`, aiuto sui parametri e
  hover. Con la chiusura automatica attiva, l'elenco non propone il tag di chiusura che Editora ha
  già inserito. **Enter** e **Tab** accettano la voce selezionata mentre la
  documentazione è visibile; i link in essa si aprono con un clic. Il pannello della documentazione
  è alto quanto il suo testo, fino a un limite, così una descrizione lunga non viene
  tagliata.
- **Completamenti in due passi.** Accettare una proprietà CSS apre l'elenco dei suoi
  valori, e accettare una cartella in un `href` o `src` apre l'elenco dei suoi
  file. Il secondo elenco resta aperto, come se avessi chiesto il completamento
  lì.
- Documentazione al passaggio del mouse (**hover**) per elementi, attributi e proprietà CSS, che si apre
  all'inizio del suo testo.
- **Problemi** negli script e negli stili incorporati (ciascuno si può disattivare, vedi sotto),
  con in più i [controlli del markup](/docs/html#markup-checks) di Editora.
- **Campioni di colore.** Un colore in un `<style>`, in un attributo `style=""` o in un file
  CSS mostra prima di sé un quadratino del suo colore. I quadratini si spostano con il
  testo quando scrivi prima di essi; un quadratino il cui colore sostituisci scompare
  finché il server non risponde di nuovo. Un quadratino apre il
  [selettore di colore](#colour-picker).
- **Struttura** di ogni elemento, come [sopra](/docs/html#folding-and-structure).
- **Formatta documento** e **Formatta selezione**, come [sopra](/docs/html#formatting).

## Selettore di colore

Fai clic sul campione di un colore, o esegui **LSP: Scegli colore…** (nel menu **Codice**)
con il cursore sul colore o subito dopo, per cambiarlo:

- Scegli il colore con i cursori **Tonalità**, **Saturazione**, **Luminosità** e
  **Opacità**, o scrivilo nel campo esadecimale (`#f00`, `#ff000080` …).
- **Scrivi come** elenca i modi in cui il language server scrive quel colore. Il server
  CSS offre `rgb()`, esadecimale, `hsl()`, `hwb()`, `lab()`, `lch()`, `oklab()` e
  `oklch()`; la forma in cui il colore è scritto ora è selezionata.
- **Enter** scrive la forma selezionata sopra il colore, come un solo passo di annullamento;
  **Escape**, o un clic fuori, chiude senza scrivere. **Tab** passa
  tra il campo esadecimale, i cursori e l'elenco, e **Up** e **Down** nel
  campo esadecimale scorrono l'elenco.

Non viene scritto nulla se il file è cambiato mentre il selettore era aperto. Un server
che non offre alcuna forma per un colore ti permette comunque di riscrivere un colore esadecimale nella sua
forma (`#f00` resta di tre cifre quando il nuovo colore ci sta).

## Impostazioni → LSP → HTML

La scheda HTML in Impostazioni → LSP ha l'interruttore del server, il suo comando e la riga
**Rilevato**, e due gruppi di impostazioni proprie del server:

| Impostazione | Predefinito | Cosa fa |
| --- | --- | --- |
| **Formattazione (server HTML)** | | |
| Andare a capo alla colonna | 120 | Formatta documento manda a capo le righe più lunghe di così; 0 non va mai a capo. Il `max_line_length` dell'EditorConfig di un file ha la precedenza |
| Attributi durante la formattazione | A capo solo se la riga è troppo lunga | Come vengono disposti gli attributi di un elemento: anche *Uno per riga dopo il primo*, *Uno per riga, allineati al primo*, *Uno per riga, ognuno su una nuova riga*, *A capo se troppo lunga, allineati al primo*, *Lasciare come scritti* e *Lasciare come scritti, allineati al primo* |
| Lasciare il contenuto com'è in | `pre`, `code`, `textarea` | Gli elementi il cui contenuto Formatta documento lascia esattamente com'è scritto, separati da virgole. Il codice di `<script>` viene sempre formattato come JavaScript, mai come HTML |
| **Codice incorporato (server HTML)** | | |
| Controllare gli script incorporati | Attivo | Segnala i problemi negli elementi `<script>` di un file HTML |
| Controllare gli stili incorporati | Attivo | Segnala i problemi negli elementi `<style>` di un file HTML |

Le virgolette che un attributo riceve dopo il suo `=`, digitato o scelto dal completamento,
si impostano in Impostazioni → Editor → Modifica, con **Virgolette dopo un = digitato o
completato** accanto a **Chiusura automatica dei tag HTML/XML** (vedi [Virgolette degli attributi](/docs/html#editing-tags)).
Cercando *virgolette attributi* nelle Impostazioni la trovi.

Un progetto può impostarle per chiunque lo apra, con un oggetto `html` nel suo
`.editora/settings.json` (vedi
[Configurazione](/docs/configuration#inside-a-project)). Usa i nomi delle
impostazioni `html.*` di VS Code, senza il prefisso `html.`:

```json
{
  "html": {
    "format": { "wrapAttributes": "force-aligned", "wrapLineLength": 100 },
    "validate": { "scripts": false }
  }
}
```

Funzionano anche le chiavi puntate di VS Code, dentro l'oggetto (`"format.wrapAttributes"`)
o al livello principale del file con il prefisso, come in un
`settings.json` di VS Code:

```json
{
  "html.format.wrapAttributes": "force-aligned",
  "html.validate.scripts": false
}
```

Le chiavi sono un oggetto `format` (`wrapLineLength`, `wrapAttributes`,
`contentUnformatted`, `unformatted`, `indentInnerHtml`, `preserveNewLines`,
`maxPreserveNewLines`, `indentHandlebars`, `extraLiners`, `templating`,
`unformattedContentDelimiter`, `endWithNewline`, `wrapAttributesIndentSize`,
`indentScripts`), `validate` (`scripts`, `styles`), `suggest` (`html5`),
`hover` (`documentation`, `references`) e `completion`
(`attributeDefaultValue`). `format.endWithNewline` non viene inviato al server:
è la scelta di Editora sul ritorno a capo finale quando l'EditorConfig del file non dice
nulla (vedi [Formattazione](/docs/html#formatting)). Una chiave che il progetto omette mantiene la tua
impostazione.

Le impostazioni `html` del progetto si applicano appena la sua finestra apre una pagina, la
prima compresa, così Formatta documento le usa fin dall'inizio.

Una chiave che Editora non usa, o un valore del tipo sbagliato, viene ignorato, e la
barra di stato lo nomina una volta, appena la finestra apre una pagina, qui per una
chiave scritta male: *Non usati da
.editora/settings.json (html): format.wrapAtributes*. Questo comprende
`customData` e `dataPaths`, che non sono supportati, e `autoClosingTags`,
che segue sempre l'interruttore **Chiusura automatica dei tag HTML/XML** di Editora.

Nulla nell'oggetto esegue un programma, quindi si applica anche nelle cartelle non attendibili.
Si applica
solo ai file del progetto: una pagina di un'altra cartella aperta nella stessa
finestra mantiene le tue impostazioni. Il `max_line_length` e
l'`insert_final_newline` dell'EditorConfig di un file hanno comunque la precedenza.

## HTML Template

Un HTML Template (Jinja, Django, Twig, Nunjucks, Liquid, Mustache, ERB, EJS,
EEx e HEEx; vedi [HTML](/docs/html)) va al server come HTML, con i suoi
tag di template svuotati e ogni carattere lasciato al suo posto:

- Un tag che mette un valore nella pagina (`{{ user.name }}`, `{{{ html }}}`,
  `<%= @title %>`, `<%- raw %>`) diventa una parola di trattini bassi. Dentro
  `<script>` e `<style>` il codice attorno viene comunque analizzato, così
  `var count = {{ items|length }};` non viene segnalato come errore, e
  `class="{{ cls }}"` resta il valore di un attributo.
- Un'istruzione o un commento (`{% for %}`, `{# note #}`, `<% if %>`,
  `<%# note %>`, `{{#each}}`, `{{! note }}`) diventa spazi.

Così l'HTML attorno al codice del template funziona come in una pagina:
- completamento di elementi e attributi, anche dentro un `{% for %}` o un
  `<% if %>`;
- hover;
- le coppie di elementi che **Rinomina tag** modifica insieme;
- la struttura in Struttura;
- link e colori;
- i controlli del server su `<script>` e `<style>` della pagina.

Il linguaggio di template in sé non viene compreso. Non c'è completamento delle
variabili o dei filtri del template, e un elemento aperto in un ramo `{% if %}`
e chiuso in un altro risulta come due elementi separati.

**I template non vengono mai formattati dal server.** Vede solo il testo svuotato,
quindi la formattazione sostituirebbe il codice del template con spazi vuoti. **Formatta documento**
e la formattazione al salvataggio lasciano un template com'è.

## Cosa non fa

- **Nessuna validazione del markup.** Il server non segnala elementi o
  attributi sconosciuti, annidamenti sbagliati o ancore non valide; i suoi unici problemi vengono da
  `<style>` e `<script>` incorporati. I
  [controlli del markup](/docs/html#markup-checks) di Editora coprono elementi non chiusi, tag di chiusura isolati e
  file locali mancanti.
- **Nessun Emmet dal server.** Editora espande da sé le abbreviazioni Emmet; vedi
  [Emmet](/docs/html#emmet).
- **Nessuna formattazione degli HTML Template.** Vedi [HTML Template](#html-templates).
