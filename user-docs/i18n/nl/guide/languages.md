---
title: Kleuring, aanvullen en spelling
description: "TextMate-grammatica's, de ondersteunde talen, automatisch aanvullen en spellingcontrole."
source: 87eaca980508
---

## Syntaxiskleuring

Kleuring gebruikt **TextMate-grammatica's** via tm4e. Als je een bestand opent,
koppelt Editora de extensie (of, voor een `Dockerfile`, de naam) aan een meegeleverde
grammatica en tokeniseert het document regel voor regel. Tokenisatie is **stateful**,
zodat blokcommentaar en heredocs correct over regels heen worden gekleurd, en
**incrementeel**, zodat een bewerking alleen vanaf de gewijzigde regel opnieuw tokeniseert, buiten de
UI-thread. Tokenkleuren komen uit het actieve editorthema.

Bestanden zonder meegeleverde grammatica blijven ongestileerd in plaats van dat er wordt gegokt.

Lange regels worden alleen gekleurd zolang dat goedkoop blijft. Een regel van 2.000 tekens
of meer die in meer dan 400 tokens uiteenvalt, of die niet klaar is binnen
de halve seconde die een kleuringsronde lange regels geeft, wordt getoond als platte tekst,
met ongekleurde haakjes. Een lang commentaar, een lange string of een lange Markdown-alinea heeft
weinig tokens, dus die houdt zijn kleuren. De semantische kleuren van een taalserver worden
niet getekend op regels van 2.000 tekens of meer, en een regel van meer dan 20.000
tekens wordt nooit gekleurd. Bestanden die vooral uit lange regels bestaan, openen in
[Weergavemodus](/docs/editing#read-only-and-view-mode).

### Ondersteunde talen

Editora levert een grammatica mee voor elk van deze:

| Groep | Talen en bestandstypen |
| --- | --- |
| JVM | Java, Kotlin, Groovy (en Gradle-buildbestanden), Scala (en sbt- en Mill-builds), Clojure (en EDN) |
| Systeemtalen | C, C++, C#, Go, Rust |
| Scripttalen | Python, Ruby, Elixir, PHP, Lua, Dart, JavaScript, TypeScript, JSX en TSX |
| Shells en builds | Bash en andere shellscripts, PowerShell, DOS-batch, Makefile, `justfile` |
| Web en documenten | HTML (en HTML-sjablonen), CSS, Astro, XML en zijn dialecten, Markdown, Typst |
| Data en configuratie | JSON, JSON Lines, YAML, TOML, INI, Java-`.properties`, CSV en TSV, `.env`, SQL, GraphQL, Protocol Buffers, Terraform en HCL, Dockerfile, pip-`requirements.txt` |
| Diagrammen en verzoeken | Mermaid, Markwhen, Graphviz DOT, PlantUML, `.http`-verzoekbestanden |
| Systeembestanden | systemd-units, desktop entries, crontab, Caddyfile, `/etc/hosts`, `fstab`, SSH-configuratie, Git-configuratie, `.gitattributes`, `.gitignore` en de andere ignore-bestanden, Debian-controlbestanden en -changelogs, APT-bronnen, netwerk-`interfaces`, logbestanden, diffs en patches |

Twee van de grammatica's werken alleen binnen andere: één voor Javadoc-commentaar, en één
voor de HTML in een Markdown-bestand. JavaScript gebruikt de TSX-grammatica, zodat JSX in een `.js`-bestand wordt gekleurd.

XML dekt ook zijn dialecten: DTD's (`.dtd`, `.ent`, `.mod`), RELAX NG,
XSL-FO, Schematron, projectbestanden van MSBuild en NuGet, `.resx`, XAML, XLIFF,
property lists, KML, GPX, DITA en andere openen als XML (de volledige lijst staat onder
[XML](/docs/xml#language-server)). DTD-declaraties (`<!ELEMENT>`, `<!ATTLIST>`,
`<!NOTATION>`, net als `<!ENTITY>`) worden gekleurd in een DOCTYPE en in een
DTD-bestand. Een `go.mod` blijft platte tekst, en `.xhtml` is HTML. Een `.mod`-, `.sch`-,
`.props`-, `.targets`- of `.fo`-bestand is alleen XML als zijn tekst begint met `<`,
zodat een Modula-2-module of een KiCad-schema opent als platte tekst.

**JSON Lines**-bestanden (`.jsonl`, `.ndjson`, `.jsonlines`) bevatten één JSON-waarde per
regel. Elke regel wordt gekleurd als JSON, en een regel die niet precies één
JSON-waarde is (een komma aan het eind, twee records op één regel, een record verdeeld over twee
regels), wordt onderstreept met wat er mis is. JSON Lines staat in **Bestand ▸ Nieuw**, en een
`jsonl`-fence in Markdown wordt ook gekleurd. Het voorbeeld staat onder
[Slimme bestandsvoorbeelden](/docs/previews#structured-data-and-api-docs).

De statusbalk en het venster Problemen schrijven de naam van elke taal zoals die
gewoonlijk wordt geschreven: XML, JSON, YAML, HTML, CSS, SQL, TOML, C++, C#, GraphQL,
PowerShell, en Platte tekst voor een bestand zonder taal.

HTML-sjablonen gebruiken de HTML-grammatica: bestanden van Jinja, Nunjucks, Twig, Liquid, Mustache,
ERB en EJS openen als **HTML Template**, en `.hbs`- / `.handlebars`-bestanden
als **Handlebars**, met het bewerken van HTML-tags, vouwen en Structuur van Editora. Een
sjabloon dat genoemd is naar het bestand dat het rendert (`nginx.conf.j2`, `config.yml.erb`),
opent in de taal van dat bestand. Zie [HTML](/docs/html#opening-html-files).

Veel van deze talen hebben een eigen pagina, met hun taalserver,
uitvoeren, tests en debuggen: [Java](/docs/java), [Kotlin](/docs/kotlin),
[Groovy](/docs/groovy), [Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[Go](/docs/go), [Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[Dart](/docs/dart), [Lua](/docs/lua), [Shell & Bash](/docs/shell),
[PowerShell](/docs/powershell), [HTML](/docs/html), [CSS & JSON](/docs/html-css-json),
[XML & pom.xml](/docs/xml), [Markdown](/docs/markdown) en
[Typst](/docs/typst). YAML, TOML, Dockerfile, SQL, Terraform en Astro hebben ook een
taalserver, beschreven onder
[Servers zonder eigen pagina](/docs/lsp#servers-without-a-page-of-their-own).

Astro-bestanden gebruiken de officiële TextMate-grammatica van Astro, inclusief gemengde
gebieden voor frontmatter, HTML en CSS. Dezelfde taalintegratie levert
symbolen voor Structuur en kan verbinding maken met `astro-ls` voor code-intelligentie.

Vouwen, commentaarsyntaxis en regels voor automatisch inspringen zijn per taal
naast de grammatica ingesteld. Veel dotfiles zonder extensie en configuratiebestanden met een naam (bijv.
`.editorconfig`, `.gitignore` en andere `.*ignore`-bestanden) worden op naam herkend, zodat
ze ook kleuring krijgen (en de bijbehorende taalserver als die is ingeschakeld).

### Eigen talen

Een taal die Editora niet meelevert, kan worden toegevoegd met een TextMate-grammatica, de
`.tmLanguage.json`-bestanden die VS Code, Sublime Text en shiki gebruiken. Zet de grammatica in
de map `grammars` van de [configuratiemap](/docs/configuration#config-directory).
Een grammatica die haar extensies in haar eigen `fileTypes` vermeldt, is zoals ze is al een taal:
haar bestanden openen erin, en ze staat in de taalkiezer van de statusbalk.

Voor meer dan dat voer je **Talen: Eigen talen bewerken**
(`languages.editUserLanguages`) uit. Het opent `languages.json`, de eerste keer geschreven met een
voorbeeld met commentaar:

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

- `id` is in kleine letters. Het is de taal die een
  [eigen taalserver](/docs/lsp#language-servers-of-your-own) noemt,
  en het mag niet een van die van Editora zijn.
- `extensions` en `fileNames` zijn de bestanden die in de taal openen. De jouwe winnen
  van die van Editora, dus `"extensions": ["conf"]` op een nginx-grammatica verplaatst
  `.conf`-bestanden van INI naar die grammatica.
- `lineComment` en `blockComment` zijn wat **Commentaar in-/uitschakelen** schrijft.
- `indentation` is `braces` (de standaard: Enter springt in na `{`, en blokken
  vouwen op hun accolades), `indent` (Enter houdt de inspringing van de regel, en een
  regel vouwt de regels die eronder zijn ingesprongen), of `none`.
- Een item zonder `grammar` voegt alleen namen toe aan een taal die er een heeft, van Editora
  of van jou: het tweede item hierboven opent een `Jenkinsfile` als Groovy.

Instellingen → LSP toont je talen, met **Bewerken…** om `languages.json` te openen.
`languages.json`, of een grammatica in de map `grammars`, opslaan in Editora leest
ze opnieuw in, en geopende bestanden nemen hun nieuwe taal aan; een bestand waarvan je de taal
in de statusbalk hebt gekozen, of dat door een shebang of modeline is benoemd, houdt die.
**Talen: Eigen talen opnieuw
laden** (`languages.reloadUserLanguages`) doet hetzelfde na een bewerking die
elders is gedaan. Een item dat Editora niet kan gebruiken, wordt in de statusbalk genoemd met de
reden. Een grammatica mag de eigen grammatica's van Editora inbedden op scope (`source.js`,
`text.html.basic`), maar kan er geen vervangen: een grammatica waarvan de `scopeName`
een van die van Editora is, wordt geweigerd.

Een [plug-in](/docs/plugins#languages-and-language-servers) kan ook een taal
meebrengen, in dezelfde vorm. De jouwe winnen: een taal van jou met het id van een plug-in
vervangt die van de plug-in, en een extensie of bestandsnaam die jij koppelt, is van jou, terwijl een
item van jou zonder `grammar` namen kan toevoegen aan de taal van een plug-in. Instellingen
→ LSP toont de talen van een plug-in bij die van jou, elk met de naam van de plug-in.

### Als de bestandsnaam niets zegt

Een bestand waarvan de naam geen taal geeft (een script zonder extensie, of een
`.txt`-bestand), haalt die uit zijn eigen eerste regels:

- **Een shebang** op de eerste regel: `#!/bin/sh`, `#!/usr/bin/env bash`,
  `#!/usr/bin/env -S bash -e`, `#!/usr/bin/env -u NAME bash`, `#!/bin/busybox sh`,
  en hetzelfde voor zsh, dash, ksh, mksh, ash en Bats, en ook voor interpreters van Python (en
  PyPy), Node, Deno, Bun, Ruby, PHP, Lua, Groovy en PowerShell,
  en `kotlin`, `scala`, `scala-cli` (`#!/usr/bin/env -S scala-cli shebang`),
  `clojure`, `clj` en `bb` van Babashka. Een versie- of build-achtervoegsel wordt genegeerd
  (`python3.12`, de free-threaded `python3.14t` en `python3-dbg` zijn Python),
  en `ipython`, `graalpy`, `micropython` en `pythonw` zijn ook Python.
  Een Python-runner telt ook mee: `#!/usr/bin/env -S uv run --script` (een script
  met inline dependencies), `pipx run`, en `poetry`, `pdm`, `hatch`, `rye` of
  `pipenv` die `python` uitvoeren. Een `java`-shebang telt mee als er een `--source N` op volgt
  (`#!/usr/bin/env -S java --source 25`).
- **Een modeline**, als er geen shebang is die Editora kent: een vim-modeline in de
  eerste of laatste vijf regels (`# vim: ft=sh`, `# vim: set filetype=bash :`), of een
  emacs-regel op de eerste regel, of de tweede na een shebang
  (`# -*- mode: sh -*-`, `# -*- sh -*-`).
- **Een XML-declaratie**, als geen van die beide een taal noemt: een bestand dat
  begint met `<?xml` (een `AndroidManifest` bijvoorbeeld) is XML. Een `.txt`- of
  `.text`-bestand wordt nooit op deze manier als XML gelezen.
- **Een HTML-begin**, als geen van die een taal noemt: een bestand dat begint
  met `<!doctype html` of een `<html>`-tag, in hoofd- of kleine letters, na eventuele lege
  regels en `<!-- -->`-commentaar, is HTML (een opgeslagen pagina, CGI-uitvoer). Een
  `.txt`-of `.text`-bestand blijft platte tekst.

Een shebang die je in een nieuw bestand of een bestand zonder extensie typt, wisselt de taal zodra je
stopt met typen. Een extensie of naam die een taal geeft, wint altijd van beide.

Om de taal zelf in te stellen, klik je op de taal in de statusbalk, of voer je
**Buffer: Taal instellen…** (`buffer.setLanguage`) uit. De keuze geldt meteen voor
alles wat van de taal afhangt: kleuring, commentaarsyntaxis, de
statusbalk, het bestandstypepictogram van het tabblad, de [taalserver](/docs/lsp), en de
knop Uitvoeren ▶ voor scripts. Ze blijft gelden zolang het bestand open blijft.

### Java-scripts

De pagina [Java](/docs/java) behandelt de Java-taalserver, projecten en
debuggen.

Een Java-bestand zonder `.java`-naam, zoals een
`java --source 25`-shebangscript zonder extensie of een bestand dat in de statusbalk op Java is gezet, wordt
bediend door de [Java-taalserver](/docs/lsp) als die is ingesteld, net als een
`.java`-bestand: aanvulling, hover, de outline en syntaxfouten.
Een aanvulling die een import toevoegt, zet die onder de `#!`-regel, zodat het script
nog steeds draait. De server ziet het script op zichzelf, buiten elk project, dus hij
meldt syntaxfouten maar geen typefouten, zoals voor elk `.java`-bestand buiten een
project. Dit werkt voor scripts op deze machine, niet voor een in een
[externe map](/docs/remote). Zie [Uitvoeren en debuggen](/docs/run-debug) om er een uit te voeren
en te debuggen.

### Scala en Clojure

De pagina's [Scala](/docs/scala) en [Clojure](/docs/clojure) behandelen hun
taalservers, uitvoeren en debuggen.

**Scala**-bestanden zijn `.scala`, scripts van Scala CLI en Ammonite (`.sc`), sbt-builds
(`.sbt`) en Mill-builds (`.mill`). De optionele accolades van Scala 3 worden begrepen:
Enter springt in na een regel die een blok opent (`class Shelf:`, `def f =`,
`case x =>`, `if … then`, `for … do`, `match`, `else`), en zo'n blok vouwt
van zijn eerste regel tot het einde van zijn inspringing, tot en met zijn `end`-markering als
het die heeft. Scala 2-code met accolades vouwt op zijn accolades, en een
`'symbol`-literal wordt niet gelezen als het begin van een string.

**Clojure**-bestanden zijn `.clj`, ClojureScript `.cljs`, gedeelde `.cljc` (en het
oudere `.cljx`), EDN-data (`.edn`, inclusief `deps.edn` en `bb.edn`),
Babashka-scripts (`.bb`) en project.clj van Leiningen.

- Commentaar in-/uitschakelen gebruikt `;;`.
- Enter en Tab springen in zoals Clojure wordt geschreven: de argumenten van een aanroep staan
  onder het eerste argument, de body van een definitie- of bindingsvorm (`defn`,
  `let`, `when`, `ns`, `with-…` en dergelijke) staat twee spaties ingesprongen, en de
  elementen van een vector of map staan uitgelijnd na het haakje. Tab zet een regel precies op die
  inspringing, en trekt een regel die te diep staat terug.
- Elke vorm die over meerdere regels loopt, vouwt. Haakjes binnen strings, commentaar,
  karakterliterals (`\(`) en regexen (`#"…"`) worden overgeslagen.
- Een `'` of een backtick typen voegt alleen dat teken in: ze zijn de quote
  van Clojure, geen stringscheidingstekens.
- Het paneel Structuur toont de namespace en de `def`-, `defn`-,
  `defmacro`-, `defmulti`-, `deftest`-, `defprotocol`- en `defrecord`-vormen op het hoogste niveau, met de
  parametervector van een functie naast de naam.

Beide talen hebben fragmenten, bestandspictogrammen, [Ga naar symbool](/docs/code-navigation)
zonder taalserver, en items in het menu **Nieuw ▸** van de projectboom:
**Scala** en **Clojure** onder Talen, **Scala CLI** en **Babashka** onder
Scripts.

### Shellscripts

De pagina [Shell & Bash](/docs/shell) behandelt de Bash-server, ShellCheck,
en het uitvoeren en debuggen van scripts.

Deze openen als shellscripts (bash, zsh, ksh en POSIX sh delen één grammatica):

- **Extensies:** `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command`, `.bats`,
  `.ebuild`, `.eclass`, en namen die eindigen op `.bashrc`, `.zshrc` of `.profile`.
- **Opstartbestanden**, zoals `.bashrc`, `.bash_profile`, `.bash_login`,
  `.bash_logout`, `.bash_aliases`, `.profile`, `.zshrc`, `.zshenv`, `.zprofile`,
  `.zlogin`, `.zlogout`, `.kshrc`, `.mkshrc`, `.xinitrc`, `.xprofile`,
  `.xsession`, `.bashrc.local` en `.zshrc.local`, plus `.envrc` van direnv.
- **Systeemkopieën:** `/etc/profile`, `/etc/bashrc`, `/etc/bash.bashrc`,
  `/etc/zshrc` en de bestanden in `/etc/zsh/`.
- **Andere namen:** de buildwrappers `mvnw` en `gradlew`, de pakketrecepten `PKGBUILD` en
  `APKBUILD`, en bash-completion-scripts (alles in een map
  `bash-completion/completions` of `bash_completion.d`).
- Elk bestand met een shell-shebang of -modeline, zoals hierboven, of een regel
  `# shellcheck shell=bash` (of `sh`, `dash`, `ksh`, `zsh`) in de eerste
  20 regels, zoals een gesourcet `.inc`-bestand.

De shellgrammatica is die van VS Code, met de eigen correcties van Editora. Opdrachten,
sleutelwoorden, variabelen, strings tussen aanhalingstekens, here-doc-tekst en commentaar worden gekleurd; de
kale argumenten en opties van een opdracht zijn platte tekst. Here-docs eindigen bij hun
scheidingsteken in elke vorm (`<<EOF`, `<<-EOF`, `<<'EOF'`, `<<"EOF"`, `<<\EOF`),
`$(( … ))` wordt gekleurd als rekenkunde, de rechterkant van `[[ … =~ … ]]` als
reguliere expressie, en de `)` die een `case`-patroon afsluit, wordt niet meegeteld door
het inkleuren van haakjesparen. zsh-bestanden gebruiken dezelfde grammatica, dus syntaxis die alleen zsh kent,
zoals `${(k)map}`, blijft ongekleurd.

zsh-opstartbestanden (`.zshrc`, `.zprofile`, `/etc/zsh/zshenv` en dergelijke) worden
niet geopend op de Bash-taalserver: niets erin zegt dat ze zsh zijn, dus die
zou ze als bash controleren en geldige zsh als fouten melden. `.zsh`-scripts blijven op
de server. Zie [Taalservers](/docs/lsp) voor de Bash-server, en
[Uitvoeren en debuggen](/docs/run-debug) voor het uitvoeren van scripts.

### Python

De pagina [Python](/docs/python) behandelt Pyright, de interpreter, uitvoeren en
debuggen.

`.py`-, `.pyw`- en `.pyi`-bestanden openen als Python, en dat doet ook elk bestand met een
Python-shebang of -modeline (zie hierboven). De grammatica dekt het huidige Python:
f-strings met geneste aanhalingstekens en formaatspecificaties (`f"{when:%Y-%m-%d}"`), t-strings
(`t"Hi {name}"`), `match`- en `case`-statements (een `match` die als gewone naam
of aanroep wordt gebruikt, blijft een naam), typeparameters (`def first[T](items: list[T])`,
`class Box[T]:`) en het `type`-aliasstatement. Een naam na `def` of `class`
wordt gekleurd als declaratie, inclusief `__init__` en een methode die heet als een
builtin (`def open`), en decorators lezen als decorators, van `@property` tot
elke expressie na de `@` (`@buttons[0].clicked.connect`).
Voor- en achtervoegsels van getallen (`0x`, `0b`, `3j`) horen bij het getal.

Sommige bestanden openen als Python onder een andere naam. Ze krijgen de Python-grammatica,
`#`-commentaar, inspringing en vouwen, maar geen Pyright en geen Uitvoeren:

- **Starlark** (buildbestanden van Bazel, Buck en Tilt): `.bzl`- en `.star`-bestanden,
  `BUILD.bazel`, `WORKSPACE.bazel`, `MODULE.bazel`, `Tiltfile`, en `BUILD`
  en `WORKSPACE` in hoofdletters gespeld (een `build` in kleine letters wordt aan de
  shell overgelaten).
- **Cython:** `.pyx`-, `.pxd`- en `.pxi`-bestanden.

SCons-buildscripts (`SConstruct`, `SConscript`) en een Python-opstartbestand
(`.pythonrc`, `.pythonstartup`) openen als Python zelf.

Zonder [taalserver](/docs/lsp) vouwen Python-bestanden nog steeds op inspringing
en krijgen ze vastgezet scrollen (zie [Bewerken](/docs/editing#python)), toont het toolvenster
Structuur klassen, functies en methoden genest op inspringing, en vindt
[Ga naar symbool in project](/docs/code-navigation#go-to-symbol-in-project)
ze in het hele project. Structuur toont ook de namen die een module of een klassebody
toewijst: een naam in hoofdletters als constante, andere modulenamen als variabelen, en
namen in de klassebody als velden. Namen die binnen een functie of een blok worden toegewezen, worden
weggelaten. De rij van een def draagt een kleine markering voor het soort def, met of
zonder server: `async`, `property`, `classmethod`, `staticmethod`,
`abstract`, `setter`, `deleter` of `overload`, gelezen uit het sleutelwoord `async` en
de decorators erboven.

De andere bestanden van een Python-project openen ook met een formaat:

- **pip-requirements:** `requirements.txt` en zijn varianten
  (`requirements-dev.txt`, `dev-requirements.txt`, `requirements.in`,
  `constraints.txt`, bestanden die eindigen op `.pip`, en elk `.txt`- of `.in`-bestand in een
  map `requirements`). Pakketnamen, extras, versiespecificaties,
  omgevingsmarkeringen, de opties `-r`, `-c` en `-e` en URL's worden gekleurd,
  Commentaar in-/uitschakelen gebruikt `#`, en alleen commentaar wordt op spelling gecontroleerd.
- **TOML:** `Pipfile`, `poetry.lock`, `uv.lock` en `pdm.lock`.
- **JSON:** `Pipfile.lock` en Jupyter-notebooks (`.ipynb`). Een notebook opent als
  zijn JSON-tekst, en het voorbeeld toont de cellen en uitvoer; zie
  [Jupyter-notebooks](/docs/previews#jupyter-notebooks).

### JavaScript en TypeScript

De pagina [JavaScript & TypeScript](/docs/javascript-typescript) behandelt de
TypeScript-server, uitvoeren, tests en debuggen.

`.js`-, `.mjs`- en `.cjs`-bestanden openen als JavaScript, `.jsx` als JSX, `.ts`,
`.mts` en `.cts` als TypeScript, en `.tsx` als TSX. JavaScript, JSX en TSX
delen één grammatica, dus JSX-markup wordt ook in een gewoon `.js`-bestand gekleurd. VS
Code-workspacebestanden (`.code-workspace`) en het tekstlockbestand van Bun (`bun.lock`) openen
als JSON.

Zonder [taalserver](/docs/lsp):

- **Vouwen.** Accolades vouwen in elk JavaScript- en TypeScript-bestand. In
  JavaScript-, JSX- en TSX-bestanden vouwen ook haakjes die over meerdere regels lopen (een
  `return (` … `);`-blok of een afgebroken aanroep), en dat doet ook elk JSX-element
  dat over meerdere regels is geschreven, van zijn openingstag tot de sluitingstag op dezelfde
  inspringing.
- **Structuur.** Het venster Structuur toont functies, klassen en methoden, en
  constanten op het hoogste niveau waarvan de waarde over meerdere regels loopt, zoals `const routes = { … }`.
  Een toewijzing als `module.exports.formatBytes = …` wordt getoond onder haar naam.
- **Ga naar definitie** zoekt een naam op per scope. Een
  parameter, een lokale `const`, `let` of `var` (ook gedestructureerde) of een
  `catch`-binding gaat naar zijn declaratie in de omsluitende scope, en een
  geïmporteerde naam gaat naar zijn `import`-regel. Alleen een naam die geen omsluitende scope
  declareert, valt terug op de declaraties op het hoogste niveau van het bestand en de
  [symbolenindex](/docs/code-navigation#go-to-definition-without-a-language-server).
- **Gerelateerd bestand** koppelt een TypeScript-bron aan de JavaScript die eruit is gecompileerd
  en aan het declaratiebestand: `util.ts`, `util.js` en `util.d.ts` (en de
  families `.mts` / `.mjs` / `.d.mts` en `.cts` / `.cjs` / `.d.cts`). Een
  `.tsx`-bestand hoort bij de `.jsx` met dezelfde naam. Zie
  [Gerelateerd bestand openen](/docs/code-navigation#go-to-related-file).
- **Bewerken.** Commentaar in-/uitschakelen schrijft `{/* … */}` in JSX-markup, en Enter na
  een openingstag springt één niveau in (zie
  [Bewerken](/docs/editing#auto-indent)). Een nieuw bestand springt in met 2 spaties.
- **Spellingcontrole** leest de tekst tussen JSX-tags en ook commentaar en
  strings.

## Automatisch aanvullen

Aanvulling verschijnt terwijl je typt, met debounce en buiten het kritieke pad. Aanvulling
van leden in Java start meteen na `.`, terwijl aanvulling van identifiers begint
na een korte pauze. Andere woordaanvulling start niet onder een voorvoegsel van twee
tekens.

- **Codebuffers** krijgen een pop-up die bronnen samenvoegt en rangschikt: resultaten van de taalserver
  (als [LSP](/docs/lsp) aan staat), dan fragmenten.
  Druk op **Enter** of **Tab** om te accepteren. Elk item dat de server stuurt, wordt getoond
  (`os.` in Python toont alle leden van de module). Terwijl een trage server
  nog antwoordt, toont de pop-up na een moment een rij die hem noemt, zoals **Wachten op
  Pyright…**. Volledige resultatenlijsten filteren lokaal en
  verouderde serververzoeken worden geannuleerd terwijl je verder typt. Een fragment accepteren
  start een sessie met tabstops; een Java-LSP-item accepteren kan veilig zijn import toevoegen
  na verder typen, gegroepeerd met de aanvulling als één actie voor ongedaan maken/opnieuw.
- **Prosabuffers** (platte tekst en Markdown) krijgen inline **spooktekst**, een gedempt
  vervolg dat je accepteert met **Tab**.

Start handmatig met `C-M-i` of `M-/`. Aanvulling start ook op de triggertekens die een
taalserver aankondigt, zodat `<` in HTML of `:` in CSS de
pop-up opent. In de pop-up verplaatsen **Up** / **Down** en `C-n` / `C-p` de selectie, en
sluit **Esc** of `C-g` hem.

De codepop-up is in IntelliJ-stijl: pictogrammen per soort (klasse, methode, sleutelwoord,
fragment, enzovoort), de overeenkomende tekens gemarkeerd, verouderde items doorgestreept,
en een **documentatiepop-up** naast de lijst. De documentatiepop-up verschijnt
automatisch en wordt omgeschakeld met `C-q` (*Bewerken: Aanvuldocumentatie in-/uitschakelen*).
Hij wordt breder voor een lange signatuur, en smaller naast de lijst waar het scherm
krap is.

Schakelaars staan in **Instellingen → Code-aanvulling**: een hoofdschakelaar plus schakelaars per bron
voor woorden (proza), fragmenten en Mermaid-trefwoorden. De equivalenten in het palet zijn
`view.toggleAutocomplete` en de varianten per bron.

## Spellingcontrole

Verkeerd gespelde woorden krijgen een rode golvende onderstreping. Klik met de rechtermuisknop voor **suggesties** (kies
er een om te vervangen), **Aan woordenboek toevoegen**, of **Negeren voor deze sessie**. **Negeren voor deze sessie** markeert
het woord niet meer in elk geopend bestand tot Editora wordt gesloten; **Aan woordenboek toevoegen** bewaart
het voorgoed.

![Een Java-bestand waarvan commentaar en string verkeerd gespelde woorden bevatten, rood onderstreept, terwijl identifiers en sleutelwoorden met rust worden gelaten](/screenshots/docs/spell-check.png "In code leest de spellingcontrole commentaar en strings, geen identifiers.")

Wat wordt gecontroleerd, hangt af van het bestandstype:

- **Platte tekst en Markdown** worden volledig gecontroleerd, behalve inline code en
  linkadressen; in Markdown worden ook fenced codeblokken, front matter, linkdefinities,
  HTML-tags en lint-directieven overgeslagen, terwijl linktekst
  en alt-tekst van afbeeldingen wel worden gecontroleerd.
- **HTML** (en HTML-sjablonen) laat de tekst die bezoekers lezen controleren, plus
  commentaar en de waarden van `alt`, `title`, `placeholder`, `aria-label` en
  `aria-description`. Tags, andere attributen en de inhoud van
  `<script>`, `<style>`, `<pre>`, `<code>`, `<kbd>`, `<samp>` en `<var>` worden
  met rust gelaten; de rest van een regel met een inline `<script>` wordt nog steeds
  gecontroleerd. Sjabloonexpressies en -tags (`{{ }}`, `{% %}`, `<% %>`) worden ook met rust
  gelaten, ook in waarden van `title` en `alt`, net als tagnamen
  die in commentaar worden genoemd. Zie [HTML](/docs/html#spell-checking).
- **Typst** laat de tekst van het document controleren, plus commentaar. Typst-wiskunde en
  regels die beginnen met een `#`-instructie worden met rust gelaten.
- **Broncode** laat alleen commentaar en stringliterals controleren, zodat identifiers
  niet worden gemarkeerd. In shellscripts worden de kale argumenten en opties van een opdracht
  (`pipefail`, pakketnamen, `-xzf`) niet gecontroleerd; strings tussen aanhalingstekens,
  here-doc-tekst en commentaar wel. In Python wordt het eerste woord van een string met voorvoegsel
  (`f"…"`, `rb'…'`) gecontroleerd zoals de rest, zonder het voorvoegsel, en in een
  pip-requirementsbestand wordt alleen het commentaar gecontroleerd. In JavaScript, JSX en TSX
  wordt ook de tekst tussen JSX-tags gecontroleerd.
- **Data- en configuratieformaten** staan standaard uit: JSON, JSON Lines, YAML, TOML, XML,
  CSV, INI, properties, `.env`, Git- en SSH-configuratie,
  systeemconfiguratiebestanden, logs en diffs.

**Instellingen → Spellingcontrole → Bestandstypen** heeft een selectievakje per bestandstype, en **Spellingcontrole:
In-/uitschakelen voor dit bestandstype** (`spell.toggleForLanguage`) zet het type van het actieve
bestand om. `view.toggleSpellCheck` zet de controle overal aan of uit.

### Opdrachten voor spellingcontrole

Alles in het rechtermuisknopmenu is ook een opdracht, zodat je een
bestand vanaf het toetsenbord kunt doorwerken.

| Actie | Opdracht | Emacs-toets |
| --- | --- | --- |
| Volgende spelfout | `spell.nextMisspelling` | (palet) |
| Vorige spelfout | `spell.previousMisspelling` | (palet) |
| Het woord bij de cursor corrigeren | `spell.correctWord` | `M-S-4` (`M-$`) |
| Het woord bij de cursor aan het woordenboek toevoegen | `spell.addWord` | (palet) |
| Het woord bij de cursor negeren | `spell.ignoreWord` | (palet) |
| Het woordenboek van het bestand instellen | `spell.setLanguage` | (palet) |
| Het persoonlijke woordenboek opnieuw laden | `spell.reloadDictionary` | (palet) |

**Woord bij cursor corrigeren** opent een lijst met suggesties om te filteren en uit te kiezen.
De andere sneltoetsenschema's koppelen de navigatietoetsen: in **CUA** gaan `F7` en `Shift+F7` naar
de volgende en vorige spelfout; in **Sublime Text** schakelt `F6` de spellingcontrole om
en gaan `Ctrl+F6` / `Ctrl+Shift+F6` naar de volgende en vorige spelfout.

### Woordenboeken

De spellingcontrole gebruikt de pure-Java-engine **Hunspell** van Apache Lucene, zonder native
afhankelijkheid. Engels (VS en VK), Spaans (Spanje en Mexico) en Frans worden met
de app meegeleverd. Het standaardwoordenboek wordt ingesteld in **Instellingen → Spellingcontrole**. De
statusbalk toont het woordenboek waarmee het actieve bestand wordt gecontroleerd; klik erop, of voer
**Spellingcontrole: Taal instellen…** uit, om het bestand een ander te geven. De kiezer toont
de talen op naam, markeert de huidige, en heeft een item dat het
bestand terugzet naar de standaard.

Woorden die je toevoegt, staan in `dictionary.txt` in je configuratiemap. **Instellingen →
Spellingcontrole** heeft een editor voor de lijst (`spell.manageDictionary`) en een schakelaar die
het persoonlijke woordenboek uitzet. Voer na het bewerken van `dictionary.txt` buiten
Instellingen **Spellingcontrole: Persoonlijk woordenboek opnieuw laden** uit.

Een meegeleverd **woordenboek met technische termen** (`config`, `async`, `middleware`,
`kubernetes` en dergelijke, plus gangbare Python-woorden zoals `kwargs`,
`asyncio`, `argparse` en `noqa`) voorkomt dat woorden rond code worden gemarkeerd,
in elke taal; zet het aan of uit in Instellingen of met `view.toggleTechnicalDictionary`.
De meer dan 2.000 termen dekken Git (`worktree`, `unstaged`, `rebasing`), editor- en
UI-woorden (`submenu`, `breakpoint`, `monospace`), shelltools (`ripgrep`, `fzf`),
Unix en C (`inode`, `glibc`, `malloc`), cryptografie, lettertypen en graphics
(`harfbuzz`, `grayscale`), de Java-toolchain (`jlink`, `jpackage`),
taalservers, web, devops en AI-namen, de -ed- en -ing-vormen van de woorden die het bevat
(`deserialized`, `symlinking`), en Britse spellingen (`tokenised`). Het laat
korte woorden weg die door een typefout kunnen ontstaan, zoals "nat" voor "not" of "elt" voor "let".

De bezittelijke vorm van een woord wordt geaccepteerd als het woord zelf wordt geaccepteerd: "someone else's" en
"another's" komen erdoor omdat het woordenboek "else" en "another" kent. Een woord in
je persoonlijke woordenboek of het technische woordenboek accepteert ook zijn meervoud
(`configs`, `regexes`), dus zet alleen de grondvorm in de lijst.
