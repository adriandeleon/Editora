---
title: Evidenziazione, completamento e ortografia
description: "Grammatiche TextMate, i linguaggi supportati, il completamento automatico e il controllo ortografico."
source: 87eaca980508
---

## Evidenziazione della sintassi

L'evidenziazione usa **grammatiche TextMate** tramite tm4e. Quando apri un file,
Editora associa la sua estensione (o, per un `Dockerfile`, il suo nome) a una
grammatica inclusa e suddivide il documento in token riga per riga. La tokenizzazione è **con stato**,
quindi i commenti a blocco e gli heredoc vengono evidenziati correttamente su più righe, e
**incrementale**, quindi una modifica ritokenizza solo dalla riga cambiata, fuori dal thread
dell'interfaccia. I colori dei token vengono dal tema dell'editor attivo.

I file senza una grammatica inclusa restano senza stile invece di essere indovinati.

Le righe lunghe vengono colorate solo finché resta poco costoso. Una riga di 2.000 caratteri
o più che si divide in più di 400 token, o che non finisce entro
il mezzo secondo che un passaggio di evidenziazione concede alle righe lunghe, viene mostrata come testo semplice,
con le parentesi non colorate. Un lungo commento, una stringa o un paragrafo Markdown hanno
pochi token, quindi mantengono i loro colori. I colori semantici di un language server non
vengono disegnati sulle righe di 2.000 caratteri o più, e una riga oltre i 20.000
caratteri non viene mai evidenziata. I file composti per lo più da righe lunghe si aprono in
[Modalità Visualizzazione](/docs/editing#read-only-and-view-mode).

### Linguaggi supportati

Editora include una grammatica per ciascuno di questi:

| Gruppo | Linguaggi e tipi di file |
| --- | --- |
| JVM | Java, Kotlin, Groovy (e i file di build Gradle), Scala (e le build sbt e Mill), Clojure (ed EDN) |
| Sistemi | C, C++, C#, Go, Rust |
| Scripting | Python, Ruby, Elixir, PHP, Lua, Dart, JavaScript, TypeScript, JSX e TSX |
| Shell e build | Bash e altri script di shell, PowerShell, batch DOS, Makefile, `justfile` |
| Web e documenti | HTML (e i modelli HTML), CSS, Astro, XML e i suoi dialetti, Markdown, Typst |
| Dati e configurazione | JSON, JSON Lines, YAML, TOML, INI, `.properties` di Java, CSV e TSV, `.env`, SQL, GraphQL, Protocol Buffers, Terraform e HCL, Dockerfile, `requirements.txt` di pip |
| Diagrammi e richieste | Mermaid, Markwhen, Graphviz DOT, PlantUML, file di richiesta `.http` |
| File di sistema | unità systemd, voci desktop, crontab, Caddyfile, `/etc/hosts`, `fstab`, configurazione SSH, configurazione Git, `.gitattributes`, `.gitignore` e gli altri file ignore, file control e changelog di Debian, sorgenti APT, `interfaces` di rete, file di log, diff e patch |

Due delle sue grammatiche funzionano solo dentro altre: una per i commenti Javadoc, e una
per l'HTML in un file Markdown. JavaScript usa la grammatica TSX, quindi il JSX in un file `.js` viene evidenziato.

XML copre anche i suoi dialetti: DTD (`.dtd`, `.ent`, `.mod`), RELAX NG,
XSL-FO, Schematron, i file di progetto MSBuild e NuGet, `.resx`, XAML, XLIFF,
property list, KML, GPX, DITA e altri si aprono come XML (l'elenco completo è in
[XML](/docs/xml#language-server)). Le dichiarazioni DTD (`<!ELEMENT>`, `<!ATTLIST>`,
`<!NOTATION>`, come `<!ENTITY>`) vengono evidenziate in un DOCTYPE e in un file
DTD. Un `go.mod` resta testo semplice, e `.xhtml` è HTML. Un file `.mod`, `.sch`,
`.props`, `.targets` o `.fo` è XML solo quando il suo testo inizia con `<`,
così un modulo Modula-2 o uno schema KiCad si apre come testo semplice.

I file **JSON Lines** (`.jsonl`, `.ndjson`, `.jsonlines`) contengono un valore JSON per
riga. Ogni riga viene colorata come JSON, e una riga che non è esattamente un valore
JSON (una virgola finale, due record su una riga, un record diviso su due
righe) viene sottolineata con ciò che non va. JSON Lines è in **File ▸ Nuovo**, e anche un
blocco `jsonl` in Markdown viene colorato. L'anteprima è descritta in
[Anteprime intelligenti dei file](/docs/previews#structured-data-and-api-docs).

La barra di stato e la finestra Problemi scrivono il nome di ogni linguaggio come si
scrive di solito: XML, JSON, YAML, HTML, CSS, SQL, TOML, C++, C#, GraphQL,
PowerShell, e Testo semplice per un file senza linguaggio.

I modelli HTML usano la grammatica HTML: i file Jinja, Nunjucks, Twig, Liquid, Mustache,
ERB ed EJS si aprono come **HTML Template**, e i file `.hbs` / `.handlebars`
come **Handlebars**, con la modifica dei tag HTML, la compressione e la Struttura di Editora. Un
modello che porta il nome del file che genera (`nginx.conf.j2`, `config.yml.erb`)
si apre nel linguaggio di quel file. Vedi [HTML](/docs/html#opening-html-files).

Molti di questi linguaggi hanno una pagina propria, con il loro language server,
l'esecuzione, i test e il debug: [Java](/docs/java), [Kotlin](/docs/kotlin),
[Groovy](/docs/groovy), [Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[Go](/docs/go), [Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[Dart](/docs/dart), [Lua](/docs/lua), [Shell & Bash](/docs/shell),
[PowerShell](/docs/powershell), [HTML](/docs/html), [CSS & JSON](/docs/html-css-json),
[XML & pom.xml](/docs/xml), [Markdown](/docs/markdown) e
[Typst](/docs/typst). Anche YAML, TOML, Dockerfile, SQL, Terraform e Astro hanno un
language server, descritto in
[Server senza una pagina propria](/docs/lsp#servers-without-a-page-of-their-own).

I file Astro usano la grammatica TextMate ufficiale di Astro, comprese le regioni miste di
frontmatter, HTML e CSS. La stessa integrazione del linguaggio fornisce
i simboli della Struttura e può collegarsi a `astro-ls` per l'intelligenza del codice.

Compressione, sintassi dei commenti e regole di indentazione automatica sono definite per linguaggio insieme
alla grammatica. Molti dotfile senza estensione e file di configurazione con nome (per es.
`.editorconfig`, `.gitignore` e gli altri file `.*ignore`) vengono riconosciuti per nome, così
ricevono anch'essi l'evidenziazione (e il language server corrispondente quando è abilitato).

### Linguaggi tuoi

Un linguaggio che Editora non include si può aggiungere con una grammatica TextMate, i
file `.tmLanguage.json` che usano VS Code, Sublime Text e shiki. Metti la grammatica nella
cartella `grammars` della [cartella di configurazione](/docs/configuration#config-directory).
Una grammatica che elenca le sue estensioni nel proprio `fileTypes` è un linguaggio così
com'è: i suoi file si aprono in esso, ed è nel selettore del linguaggio della barra di stato.

Per qualcosa di più, esegui **Linguaggi: Modifica i tuoi linguaggi**
(`languages.editUserLanguages`). Apre `languages.json`, scritto con un
esempio commentato la prima volta:

```jsonc
{
  "languages": [
    {
      "id": "zig",
      "name": "Zig",
      "grammar": "grammars/zig.tmLanguage.json",
      "extensions": ["zig", "zon"],
      "fileNames": [],
      "lineComment": "//",
      "blockComment": ["/*", "*/"],
      "indentation": "braces"
    },
    { "id": "groovy", "fileNames": ["Jenkinsfile"] }
  ]
}
```

- `id` è in minuscolo. È il linguaggio indicato da un
  [language server tuo](/docs/lsp#language-servers-of-your-own),
  e non può essere uno di quelli di Editora.
- `extensions` e `fileNames` sono i file che si aprono nel linguaggio. I tuoi prevalgono
  su quelli di Editora, quindi `"extensions": ["conf"]` su una grammatica nginx sposta i file `.conf`
  da INI a essa.
- `lineComment` e `blockComment` sono ciò che scrive **Attiva/disattiva commento**.
- `indentation` è `braces` (il valore predefinito: Enter indenta dopo `{`, e i blocchi
  si comprimono sulle loro graffe), `indent` (Enter mantiene l'indentazione della riga, e una
  riga comprime le righe indentate sotto di essa), oppure `none`.
- Una voce senza `grammar` aggiunge solo nomi a un linguaggio che ne ha una, di Editora
  o tuo: la seconda voce qui sopra apre un `Jenkinsfile` come Groovy.

Impostazioni → LSP elenca i tuoi linguaggi, con **Modifica…** per aprire `languages.json`.
Salvare `languages.json`, o una grammatica nella cartella `grammars`, in Editora li rilegge,
e i file aperti prendono il loro nuovo linguaggio; un file il cui linguaggio hai
scelto nella barra di stato, o che uno shebang o una modeline hanno indicato, lo mantiene.
**Linguaggi: Ricarica i tuoi
linguaggi** (`languages.reloadUserLanguages`) fa lo stesso dopo una modifica fatta
altrove. Una voce che Editora non può usare viene indicata nella barra di stato con il
motivo. Una grammatica può incorporare le grammatiche di Editora per scope (`source.js`,
`text.html.basic`), ma non può sostituirne una: una grammatica il cui `scopeName` è
uno di quelli di Editora viene rifiutata.

Anche un [plugin](/docs/plugins#languages-and-language-servers) può portare un linguaggio,
nella stessa forma. I tuoi prevalgono: un tuo linguaggio con l'id di quello di un plugin
lo sostituisce, e un'estensione o un nome di file che associ è tuo, mentre una
tua voce senza `grammar` può aggiungere nomi al linguaggio di un plugin. Impostazioni
→ LSP elenca i linguaggi di un plugin insieme ai tuoi, ciascuno con il nome del plugin.

### Quando il nome del file non dice nulla

Un file il cui nome non indica un linguaggio (uno script senza estensione, o un file
`.txt`) lo prende dalle sue prime righe:

- **Uno shebang** sulla prima riga: `#!/bin/sh`, `#!/usr/bin/env bash`,
  `#!/usr/bin/env -S bash -e`, `#!/usr/bin/env -u NAME bash`, `#!/bin/busybox sh`,
  e lo stesso per zsh, dash, ksh, mksh, ash e Bats, oltre agli interpreti Python (e
  PyPy), Node, Deno, Bun, Ruby, PHP, Lua, Groovy e PowerShell,
  e `kotlin`, `scala`, `scala-cli` (`#!/usr/bin/env -S scala-cli shebang`),
  `clojure`, `clj` e il `bb` di Babashka. Un suffisso di versione o di build viene ignorato
  (`python3.12`, il free-threaded `python3.14t` e `python3-dbg` sono Python),
  e anche `ipython`, `graalpy`, `micropython` e `pythonw` sono Python.
  Conta anche un runner Python: `#!/usr/bin/env -S uv run --script` (uno script
  con dipendenze inline), `pipx run`, e `poetry`, `pdm`, `hatch`, `rye` o
  `pipenv` che eseguono `python`. Uno shebang `java` conta quando lo segue un `--source N`
  (`#!/usr/bin/env -S java --source 25`).
- **Una modeline**, quando non c'è uno shebang che Editora conosce: una modeline vim nelle
  prime o nelle ultime cinque righe (`# vim: ft=sh`, `# vim: set filetype=bash :`), o una
  riga emacs sulla prima riga, o sulla seconda dopo uno shebang
  (`# -*- mode: sh -*-`, `# -*- sh -*-`).
- **Una dichiarazione XML**, quando nessuna delle due indica un linguaggio: un file che
  inizia con `<?xml` (un `AndroidManifest`, per esempio) è XML. Un file `.txt` o `.text`
  non viene mai letto come XML in questo modo.
- **Un inizio HTML**, quando nessuna di queste indica un linguaggio: un file che inizia
  con `<!doctype html` o con un tag `<html>`, in maiuscolo o minuscolo, dopo eventuali righe vuote
  e commenti `<!-- -->`, è HTML (una pagina salvata, un output CGI). Un file `.txt`
  o `.text` resta testo semplice.

Uno shebang digitato in un file nuovo o senza estensione cambia il linguaggio appena
smetti di digitare. Un'estensione o un nome che indica un linguaggio prevale sempre su entrambi.

Per impostare tu il linguaggio, fai clic sul linguaggio nella barra di stato, o esegui
**Buffer: Imposta linguaggio…** (`buffer.setLanguage`). La scelta si applica subito a
tutto ciò che dipende dal linguaggio: evidenziazione, sintassi dei commenti, la
barra di stato, l'icona del tipo di file della scheda, il [language server](/docs/lsp), e il
▶ Esegui per gli script. Dura finché il file resta aperto.

### Script Java

La pagina [Java](/docs/java) tratta il language server Java, i progetti e
il debug.

Un file Java senza un nome `.java`, come uno script shebang
`java --source 25` senza estensione o un file impostato su Java nella barra di stato, è
servito dal [language server Java](/docs/lsp) quando è configurato, come un file `.java`:
completamento, hover, la struttura e gli errori di sintassi.
Un completamento che aggiunge un import lo mette sotto la riga `#!`, così lo script
funziona ancora. Il server vede lo script da solo, fuori da qualsiasi progetto, quindi
segnala gli errori di sintassi ma non quelli di tipo, come per qualsiasi file `.java` fuori da un
progetto. Questo funziona per gli script su questa macchina, non per uno in una
[cartella remota](/docs/remote). Vedi [Esecuzione e debug](/docs/run-debug) per eseguirne
uno e farne il debug.

### Scala e Clojure

Le pagine [Scala](/docs/scala) e [Clojure](/docs/clojure) trattano i loro
language server, l'esecuzione e il debug.

I file **Scala** sono `.scala`, gli script Scala CLI e Ammonite (`.sc`), le build sbt
(`.sbt`) e le build Mill (`.mill`). Le graffe facoltative di Scala 3 vengono comprese:
Enter indenta dopo una riga che apre un blocco (`class Shelf:`, `def f =`,
`case x =>`, `if … then`, `for … do`, `match`, `else`), e un blocco del genere si comprime
dalla sua prima riga fino alla fine della sua indentazione, compreso il suo marcatore `end` quando
ne ha uno. Il codice Scala 2 in stile graffe si comprime sulle graffe, e un letterale `'symbol`
non viene letto come l'inizio di una stringa.

I file **Clojure** sono `.clj`, `.cljs` di ClojureScript, `.cljc` condivisi (e il
vecchio `.cljx`), dati EDN (`.edn`, compresi `deps.edn` e `bb.edn`), script
Babashka (`.bb`) e il project.clj di Leiningen.

- L'attivazione/disattivazione dei commenti usa `;;`.
- Enter e Tab indentano come si scrive Clojure: gli argomenti di una chiamata si allineano
  sotto il primo argomento, il corpo di una definizione o di una forma di binding (`defn`,
  `let`, `when`, `ns`, `with-…` e simili) rientra di due spazi, e gli
  elementi di un vettore o di una mappa si allineano dopo la parentesi. Tab porta una riga esattamente a
  quell'indentazione, riportando indietro una riga troppo rientrata.
- Ogni forma che si estende su più righe si comprime. Le parentesi dentro stringhe, commenti,
  letterali di carattere (`\(`) ed espressioni regolari (`#"…"`) vengono saltate.
- Digitare `'` o un backtick inserisce solo quel carattere: sono il
  quote di Clojure, non delimitatori di stringa.
- La finestra strumenti Struttura elenca il namespace e le forme di primo livello `def`, `defn`,
  `defmacro`, `defmulti`, `deftest`, `defprotocol` e `defrecord`, con il
  vettore dei parametri di una funzione accanto al suo nome.

Entrambi i linguaggi hanno snippet, icone dei file, [Vai al simbolo](/docs/code-navigation)
senza un language server, e voci nel menu **Nuovo ▸** dell'albero del Progetto:
**Scala** e **Clojure** sotto Linguaggi, **Scala CLI** e **Babashka** sotto
Script.

### Script di shell

La pagina [Shell & Bash](/docs/shell) tratta il server Bash, ShellCheck,
l'esecuzione e il debug degli script.

Questi si aprono come script di shell (bash, zsh, ksh e sh POSIX condividono una grammatica):

- **Estensioni:** `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command`, `.bats`,
  `.ebuild`, `.eclass`, e i nomi che terminano in `.bashrc`, `.zshrc` o `.profile`.
- **File di avvio**, come `.bashrc`, `.bash_profile`, `.bash_login`,
  `.bash_logout`, `.bash_aliases`, `.profile`, `.zshrc`, `.zshenv`, `.zprofile`,
  `.zlogin`, `.zlogout`, `.kshrc`, `.mkshrc`, `.xinitrc`, `.xprofile`,
  `.xsession`, `.bashrc.local` e `.zshrc.local`, più il `.envrc` di direnv.
- **Copie di sistema:** `/etc/profile`, `/etc/bashrc`, `/etc/bash.bashrc`,
  `/etc/zshrc` e i file in `/etc/zsh/`.
- **Altri nomi:** i wrapper di build `mvnw` e `gradlew`, le ricette di pacchetto `PKGBUILD` e
  `APKBUILD`, e gli script di bash-completion (qualsiasi cosa in una cartella
  `bash-completion/completions` o `bash_completion.d`).
- Qualsiasi file con uno shebang o una modeline di shell, come sopra, o una riga
  `# shellcheck shell=bash` (o `sh`, `dash`, `ksh`, `zsh`) nelle sue prime
  20 righe, come un file `.inc` incluso con source.

La grammatica della shell è quella che usa VS Code, con correzioni proprie di Editora. Comandi,
parole chiave, variabili, stringhe tra virgolette, testo here-doc e commenti vengono colorati; gli
argomenti e le opzioni semplici di un comando sono testo semplice. Gli here-doc terminano al loro
delimitatore in ogni forma (`<<EOF`, `<<-EOF`, `<<'EOF'`, `<<"EOF"`, `<<\EOF`),
`$(( … ))` viene colorato come aritmetica, il lato destro di `[[ … =~ … ]]` come
espressione regolare, e la `)` che chiude un pattern di `case` non viene contata dalla
colorazione delle coppie di parentesi. I file zsh usano la stessa grammatica, quindi la sintassi solo zsh
come `${(k)map}` resta semplice.

I file di avvio di zsh (`.zshrc`, `.zprofile`, `/etc/zsh/zshenv` e simili)
non vengono aperti sul language server Bash: niente in essi dice che sono zsh, quindi
li controllerebbe come bash e segnalerebbe come errori lo zsh valido. Gli script `.zsh` restano sul
server. Vedi [Language server](/docs/lsp) per il server Bash, e
[Esecuzione e debug](/docs/run-debug) per eseguire gli script.

### Python

La pagina [Python](/docs/python) tratta Pyright, l'interprete, l'esecuzione e
il debug.

I file `.py`, `.pyw` e `.pyi` si aprono come Python, e così qualsiasi file con uno
shebang o una modeline Python (vedi sopra). La grammatica copre il Python attuale:
f-string con virgolette annidate e specificatori di formato (`f"{when:%Y-%m-%d}"`), t-string
(`t"Hi {name}"`), istruzioni `match` e `case` (un `match` usato come semplice nome
o chiamata resta un nome), parametri di tipo (`def first[T](items: list[T])`,
`class Box[T]:`) e l'istruzione di alias `type`. Un nome dopo `def` o `class`
viene colorato come dichiarazione, compresi `__init__` e un metodo con il nome di una
funzione predefinita (`def open`), e i decoratori si leggono come decoratori, da `@property` a
qualsiasi espressione dopo la `@` (`@buttons[0].clicked.connect`).
I prefissi e i suffissi numerici (`0x`, `0b`, `3j`) fanno parte del numero.

Alcuni file si aprono come Python sotto un altro nome. Ricevono la grammatica Python,
i commenti `#`, l'indentazione e la compressione, ma niente Pyright e niente Esegui:

- **Starlark** (file di build di Bazel, Buck e Tilt): i file `.bzl` e `.star`,
  `BUILD.bazel`, `WORKSPACE.bazel`, `MODULE.bazel`, `Tiltfile`, e `BUILD`
  e `WORKSPACE` scritti in maiuscolo (un `build` in minuscolo è lasciato alla
  shell).
- **Cython:** i file `.pyx`, `.pxd` e `.pxi`.

Gli script di build SCons (`SConstruct`, `SConscript`) e un file di avvio di Python
(`.pythonrc`, `.pythonstartup`) si aprono come Python vero e proprio.

Senza un [language server](/docs/lsp), i file Python si comprimono comunque per indentazione
e hanno lo scorrimento fisso (vedi [Modifica](/docs/editing#python)), la finestra strumenti
Struttura elenca classi, funzioni e metodi annidati per indentazione, e
[Vai al simbolo nel progetto](/docs/code-navigation#go-to-symbol-in-project) li
trova in tutto il progetto. La Struttura elenca anche i nomi che un modulo o il corpo di una classe
assegnano: un nome in maiuscolo come costante, gli altri nomi del modulo come variabili, e
i nomi del corpo della classe come campi. I nomi assegnati dentro una funzione o un blocco sono
esclusi. La riga di un def porta un piccolo indicatore del tipo di def, con o
senza server: `async`, `property`, `classmethod`, `staticmethod`,
`abstract`, `setter`, `deleter` o `overload`, letto dalla parola chiave `async` e
dai decoratori sopra di esso.

Anche gli altri file di un progetto Python si aprono con un formato:

- **Requisiti pip:** `requirements.txt` e le sue varianti
  (`requirements-dev.txt`, `dev-requirements.txt`, `requirements.in`,
  `constraints.txt`, i file che terminano in `.pip`, e qualsiasi file `.txt` o `.in` in una
  cartella `requirements`). Nomi dei pacchetti, extra, specificatori di versione,
  marcatori di ambiente, le opzioni `-r`, `-c` e `-e` e gli URL vengono colorati,
  Attiva/disattiva commento usa `#`, e solo i commenti vengono controllati dall'ortografia.
- **TOML:** `Pipfile`, `poetry.lock`, `uv.lock` e `pdm.lock`.
- **JSON:** `Pipfile.lock` e i notebook Jupyter (`.ipynb`). Un notebook si apre come
  il suo testo JSON, e la sua anteprima mostra le celle e gli output; vedi
  [Notebook Jupyter](/docs/previews#jupyter-notebooks).

### JavaScript e TypeScript

La pagina [JavaScript & TypeScript](/docs/javascript-typescript) tratta il
server TypeScript, l'esecuzione, i test e il debug.

I file `.js`, `.mjs` e `.cjs` si aprono come JavaScript, `.jsx` come JSX, `.ts`,
`.mts` e `.cts` come TypeScript, e `.tsx` come TSX. JavaScript, JSX e TSX
condividono una grammatica, quindi il markup JSX viene colorato anche in un semplice file `.js`. I file
di area di lavoro di VS Code (`.code-workspace`) e il lockfile di testo di Bun (`bun.lock`) si aprono
come JSON.

Senza un [language server](/docs/lsp):

- **Compressione.** Le graffe si comprimono in ogni file JavaScript e TypeScript. Nei file
  JavaScript, JSX e TSX si comprimono anche le parentesi tonde che si estendono su più righe (un
  blocco `return (` … `);` o una chiamata spezzata), e così ogni elemento JSX
  scritto su più righe, dal tag di apertura al tag di chiusura alla
  stessa indentazione.
- **Struttura.** La finestra Struttura elenca funzioni, classi e metodi, e le
  costanti di primo livello il cui valore si estende su più righe, come `const routes = { … }`.
  Un'assegnazione come `module.exports.formatBytes = …` è elencata con il suo nome.
- **Vai alla definizione** risolve un nome per ambito. Un
  parametro, una `const`, `let` o `var` locale (anche destrutturate) o un
  binding di `catch` va alla sua dichiarazione nell'ambito che lo contiene, e un
  nome importato va alla sua riga `import`. Solo un nome che nessun ambito contenitore
  dichiara ripiega sulle dichiarazioni di primo livello del file e
  sull'[indice dei simboli](/docs/code-navigation#go-to-definition-without-a-language-server).
- **File correlato** abbina un sorgente TypeScript al JavaScript compilato da
  esso e al suo file di dichiarazione: `util.ts`, `util.js` e `util.d.ts` (e le
  famiglie `.mts` / `.mjs` / `.d.mts` e `.cts` / `.cjs` / `.d.cts`). Un file `.tsx`
  si abbina al `.jsx` con lo stesso nome. Vedi
  [Vai al file correlato](/docs/code-navigation#go-to-related-file).
- **Modifica.** Attiva/disattiva commento scrive `{/* … */}` nel markup JSX, e Enter dopo
  un tag di apertura indenta di un livello (vedi
  [Modifica](/docs/editing#auto-indent)). Un file nuovo indenta con 2 spazi.
- **Il controllo ortografico** legge il testo tra i tag JSX oltre a commenti e
  stringhe.

## Completamento automatico

Il completamento compare mentre digiti, con un ritardo (debounce) e tenuto fuori dal percorso critico. Il completamento
dei membri Java scatta subito dopo `.`, mentre il completamento degli identificatori inizia
dopo una breve pausa. Il completamento delle altre parole non scatta sotto un prefisso di
due caratteri.

- I **buffer di codice** ricevono un popup che unisce le fonti e le ordina: i risultati
  del language server (quando [LSP](/docs/lsp) è attivo), poi gli snippet.
  Premi **Enter** o **Tab** per accettare. Ogni elemento che il server invia viene elencato
  (`os.` in Python elenca tutti i membri del modulo). Mentre un server lento sta
  ancora rispondendo, il popup mostra dopo un momento una riga che lo indica, come **In attesa
  di Pyright…**. Gli elenchi di risultati completi filtrano in locale e le
  richieste obsolete al server vengono annullate mentre continui a digitare. Accettare uno snippet
  avvia una sessione di tab stop; accettare un elemento LSP Java può aggiungere senza problemi il suo import
  anche dopo che hai continuato a digitare, raggruppato con il completamento come un'unica azione di annulla/ripeti.
- I **buffer di prosa** (testo semplice e Markdown) ricevono il **testo fantasma** in linea, un
  suffisso attenuato che accetti con **Tab**.

Attivalo manualmente con `C-M-i` o `M-/`. Il completamento scatta anche sui caratteri
di attivazione dichiarati da un language server, così `<` in HTML o `:` in CSS fa comparire il
popup. Nel popup, **Up** / **Down** e `C-n` / `C-p` spostano la selezione, e
**Esc** o `C-g` lo chiude.

Il popup del codice è in stile IntelliJ: icone per tipo (classe, metodo, parola chiave,
snippet e così via), i caratteri corrispondenti evidenziati, gli elementi deprecati
barrati, e un **popup di documentazione** accanto all'elenco. Il popup della documentazione compare
automaticamente e si attiva o disattiva con `C-q` (*Modifica: Attiva/disattiva documentazione completamento*).
Si allarga per contenere una firma lunga, e si restringe accanto all'elenco dove lo schermo
è stretto.

Gli interruttori sono in **Impostazioni → Completamento codice**: un interruttore generale più interruttori per fonte
per le parole (prosa), gli snippet e le parole chiave Mermaid. Gli equivalenti nella palette sono
`view.toggleAutocomplete` e le varianti per fonte.

## Controllo ortografico

Le parole scritte male ricevono una sottolineatura ondulata rossa. Fai clic destro per i **suggerimenti** (scegline
uno per sostituire), **Aggiungi al dizionario** o **Ignora per questa sessione**. **Ignora per questa sessione** smette di segnalare
la parola in tutti i file aperti finché Editora non viene chiuso; **Aggiungi al dizionario** la conserva
per sempre.

![Un file Java i cui commenti e la cui stringa contengono parole scritte male sottolineate in rosso, mentre identificatori e parole chiave restano intatti](/screenshots/docs/spell-check.png "Nel codice, il controllo ortografico legge commenti e stringhe, non gli identificatori.")

Ciò che viene controllato dipende dal tipo di file:

- **Testo semplice e Markdown** vengono controllati per intero, tranne il codice inline e
  gli indirizzi dei link; in Markdown vengono saltati anche i blocchi di codice delimitati, il front matter, le definizioni
  dei link, i tag HTML e le direttive di lint, mentre il testo dei link
  e il testo alternativo delle immagini vengono controllati.
- In **HTML** (e nei modelli HTML) si controlla il testo che leggono i visitatori, più
  i commenti e i valori `alt`, `title`, `placeholder`, `aria-label` e
  `aria-description`. I tag, gli altri attributi e il contenuto di
  `<script>`, `<style>`, `<pre>`, `<code>`, `<kbd>`, `<samp>` e `<var>` vengono
  lasciati stare; il resto di una riga che contiene uno `<script>` inline viene comunque
  controllato. Anche le espressioni e i tag dei modelli (`{{ }}`, `{% %}`, `<% %>`) vengono lasciati
  stare, anche nei valori `title` e `alt`, e così i nomi dei tag
  citati nei commenti. Vedi [HTML](/docs/html#spell-checking).
- In **Typst** si controlla il testo del documento, più i commenti. La matematica di Typst e
  le righe che iniziano con un'istruzione `#` vengono lasciate stare.
- Nel **codice sorgente** si controllano solo i commenti e i letterali stringa, quindi gli identificatori
  non vengono segnalati. Negli script di shell gli argomenti e le opzioni semplici di un comando
  (`pipefail`, nomi di pacchetti, `-xzf`) non vengono controllati; le stringhe tra virgolette, il testo
  here-doc e i commenti sì. In Python la prima parola di una stringa con prefisso
  (`f"…"`, `rb'…'`) viene controllata come il resto, senza il prefisso, e in un file
  di requisiti pip vengono controllati solo i commenti. In JavaScript, JSX e TSX
  viene controllato anche il testo tra i tag JSX.
- I **formati di dati e di configurazione** sono disattivati per impostazione predefinita: JSON, JSON Lines, YAML, TOML, XML,
  CSV, INI, properties, `.env`, configurazione Git e SSH, file di configurazione
  di sistema, log e diff.

**Impostazioni → Ortografia → Tipi di file** ha una casella di controllo per ogni tipo di file, e **Ortografia:
Attiva/disattiva per questo tipo di file** (`spell.toggleForLanguage`) cambia il tipo del
file attivo. `view.toggleSpellCheck` attiva o disattiva il controllo ovunque.

### Comandi del controllo ortografico

Tutto ciò che è nel menu contestuale è anche un comando, così puoi lavorare su un
file dalla tastiera.

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Errore successivo | `spell.nextMisspelling` | (palette) |
| Errore precedente | `spell.previousMisspelling` | (palette) |
| Correggi la parola al cursore | `spell.correctWord` | `M-S-4` (`M-$`) |
| Aggiungi al dizionario la parola al cursore | `spell.addWord` | (palette) |
| Ignora la parola al cursore | `spell.ignoreWord` | (palette) |
| Imposta il dizionario del file | `spell.setLanguage` | (palette) |
| Ricarica il dizionario personale | `spell.reloadDictionary` | (palette) |

**Correggi la parola al cursore** apre un elenco di suggerimenti da filtrare e da cui scegliere.
Le altre mappature assegnano i tasti di navigazione: in **CUA**, `F7` e `Shift+F7` vanno
all'errore successivo e precedente; in **Sublime Text**, `F6` attiva o disattiva il controllo ortografico
e `Ctrl+F6` / `Ctrl+Shift+F6` vanno all'errore successivo e precedente.

### Dizionari

Il controllo ortografico usa il motore **Hunspell** in puro Java di Apache Lucene, senza dipendenze
native. Inglese (USA e Regno Unito), spagnolo (Spagna e Messico) e francese sono inclusi
nell'app. Il dizionario predefinito si imposta in **Impostazioni → Ortografia**. La barra
di stato mostra il dizionario con cui viene controllato il file attivo; fai clic su di esso, o esegui
**Ortografia: Imposta lingua…**, per assegnare al file un altro dizionario. Il selettore elenca
le lingue per nome, segna quella corrente, e ha una voce che riporta il
file al dizionario predefinito.

Le parole che aggiungi stanno in `dictionary.txt` nella tua cartella di configurazione. **Impostazioni →
Ortografia** ha un editor per l'elenco (`spell.manageDictionary`) e un interruttore che
disattiva il dizionario personale. Dopo aver modificato `dictionary.txt` fuori dalle
Impostazioni, esegui **Ortografia: Ricarica dizionario personale**.

Un **dizionario di termini tecnici** incluso (`config`, `async`, `middleware`,
`kubernetes` e simili, più parole comuni di Python come `kwargs`,
`asyncio`, `argparse` e `noqa`) evita che le parole vicine al codice vengano segnalate
in qualsiasi linguaggio; attivalo o disattivalo nelle Impostazioni o con `view.toggleTechnicalDictionary`.
I suoi oltre 2.000 termini coprono Git (`worktree`, `unstaged`, `rebasing`), parole dell'editor e
dell'interfaccia (`submenu`, `breakpoint`, `monospace`), strumenti di shell (`ripgrep`, `fzf`),
Unix e C (`inode`, `glibc`, `malloc`), crittografia, caratteri e grafica
(`harfbuzz`, `grayscale`), la toolchain Java (`jlink`, `jpackage`), i nomi di language
server, web, devops e IA, le forme in -ed e -ing delle parole che elenca
(`deserialized`, `symlinking`), e le grafie britanniche (`tokenised`). Esclude
le parole brevi che un refuso potrebbe produrre, come "nat" per "not" o "elt" per "let".

Il possessivo di una parola è accettato quando lo è la parola stessa: "someone else's" e
"another's" passano perché il dizionario contiene "else" e "another". Una parola nel
tuo dizionario personale o nel dizionario tecnico accetta anche il suo plurale
(`configs`, `regexes`), quindi elenca solo la forma base.
