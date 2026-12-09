---
title: Realce, autocompletar e ortografia
description: "Gramáticas TextMate, as linguagens suportadas, o autocompletar e a verificação ortográfica."
source: 87eaca980508
---

## Realce de sintaxe

O realce usa **gramáticas TextMate** através do tm4e. Quando você abre um arquivo,
o Editora associa a sua extensão (ou, no caso de um `Dockerfile`, o seu nome) a uma gramática
incluída e tokeniza o documento linha por linha. A tokenização é **com estado**,
então comentários de bloco e heredocs são realçados corretamente entre linhas, e
**incremental**, então uma edição só retokeniza a partir da linha alterada, fora da thread
da interface. As cores dos tokens vêm do tema do editor ativo.

Os arquivos sem gramática incluída ficam sem estilo em vez de serem adivinhados.

As linhas longas só são coloridas enquanto isso continua barato. Uma linha de 2.000 caracteres
ou mais que se divide em mais de 400 tokens, ou que não termina dentro do
meio segundo que uma passada de realce dá às linhas longas, é mostrada como texto simples,
com os seus colchetes sem cor. Um comentário, uma string ou um parágrafo Markdown longo tem
poucos tokens, então mantém as suas cores. As cores semânticas de um servidor de linguagem não
são desenhadas em linhas de 2.000 caracteres ou mais, e uma linha com mais de 20.000
caracteres nunca é realçada. Os arquivos compostos sobretudo de linhas longas abrem no
[Modo Visualização](/docs/editing#read-only-and-view-mode).

### Linguagens suportadas

O Editora traz uma gramática para cada uma destas:

| Grupo | Linguagens e tipos de arquivo |
| --- | --- |
| JVM | Java, Kotlin, Groovy (e arquivos de build do Gradle), Scala (e builds do sbt e do Mill), Clojure (e EDN) |
| Sistemas | C, C++, C#, Go, Rust |
| Scripts | Python, Ruby, Elixir, PHP, Lua, Dart, JavaScript, TypeScript, JSX e TSX |
| Shells e builds | Bash e outros scripts de shell, PowerShell, batch do DOS, Makefile, `justfile` |
| Web e documentos | HTML (e modelos HTML), CSS, Astro, XML e os seus dialetos, Markdown, Typst |
| Dados e configuração | JSON, JSON Lines, YAML, TOML, INI, `.properties` do Java, CSV e TSV, `.env`, SQL, GraphQL, Protocol Buffers, Terraform e HCL, Dockerfile, `requirements.txt` do pip |
| Diagramas e requisições | Mermaid, Markwhen, Graphviz DOT, PlantUML, arquivos de requisição `.http` |
| Arquivos de sistema | unidades do systemd, entradas de desktop, crontab, Caddyfile, `/etc/hosts`, `fstab`, configuração do SSH, configuração do Git, `.gitattributes`, `.gitignore` e os outros arquivos de ignorar, arquivos de controle e changelogs do Debian, fontes do APT, `interfaces` de rede, arquivos de log, diffs e patches |

Duas das suas gramáticas só funcionam dentro de outras: uma para comentários Javadoc e uma
para o HTML dentro de um arquivo Markdown. O JavaScript usa a gramática TSX, então o JSX em um arquivo `.js` é realçado.

O XML abrange também os seus dialetos: DTDs (`.dtd`, `.ent`, `.mod`), RELAX NG,
XSL-FO, Schematron, arquivos de projeto do MSBuild e do NuGet, `.resx`, XAML, XLIFF,
listas de propriedades, KML, GPX, DITA e outros abrem como XML (a lista completa está em
[XML](/docs/xml#language-server)). As declarações de DTD (`<!ELEMENT>`, `<!ATTLIST>`,
`<!NOTATION>`, como `<!ENTITY>`) são realçadas em um DOCTYPE e em um arquivo
DTD. Um `go.mod` fica como texto simples, e `.xhtml` é HTML. Um arquivo `.mod`, `.sch`,
`.props`, `.targets` ou `.fo` só é XML quando o seu texto começa com `<`,
então um módulo Modula-2 ou um esquemático do KiCad abre como texto simples.

Os arquivos **JSON Lines** (`.jsonl`, `.ndjson`, `.jsonlines`) têm um valor JSON por
linha. Cada linha é colorida como JSON, e uma linha que não seja exatamente um valor
JSON (uma vírgula final, dois registros em uma linha, um registro dividido em duas
linhas) é sublinhada com o que está errado. JSON Lines está em **Arquivo ▸ Novo**, e um
bloco cercado `jsonl` em Markdown também é colorido. A visualização está em
[Visualizações inteligentes de arquivos](/docs/previews#structured-data-and-api-docs).

A barra de status e a janela Problemas escrevem o nome de cada linguagem como ele
costuma ser escrito: XML, JSON, YAML, HTML, CSS, SQL, TOML, C++, C#, GraphQL,
PowerShell, e Texto sem formatação para um arquivo sem linguagem.

Os modelos HTML usam a gramática HTML: arquivos Jinja, Nunjucks, Twig, Liquid, Mustache,
ERB e EJS abrem como **HTML Template**, e arquivos `.hbs` / `.handlebars`
como **Handlebars**, com a edição de tags HTML, a dobra e a Estrutura do Editora. Um
modelo nomeado a partir do arquivo que ele gera (`nginx.conf.j2`, `config.yml.erb`)
abre na linguagem desse arquivo. Veja [HTML](/docs/html#opening-html-files).

Muitas destas linguagens têm uma página própria, com o seu servidor de linguagem,
execução, testes e depuração: [Java](/docs/java), [Kotlin](/docs/kotlin),
[Groovy](/docs/groovy), [Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[Go](/docs/go), [Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[Dart](/docs/dart), [Lua](/docs/lua), [Shell & Bash](/docs/shell),
[PowerShell](/docs/powershell), [HTML](/docs/html), [CSS & JSON](/docs/html-css-json),
[XML & pom.xml](/docs/xml), [Markdown](/docs/markdown) e
[Typst](/docs/typst). YAML, TOML, Dockerfile, SQL, Terraform e Astro também têm um
servidor de linguagem, descrito em
[Servidores sem página própria](/docs/lsp#servers-without-a-page-of-their-own).

Os arquivos Astro usam a gramática TextMate oficial do Astro, incluindo regiões mistas de
frontmatter, HTML e CSS. A mesma integração de linguagem fornece
símbolos para a Estrutura e pode se conectar ao `astro-ls` para a inteligência de código.

A dobra, a sintaxe de comentários e as regras de indentação automática são configuradas por linguagem junto com
a gramática. Muitos dotfiles sem extensão e arquivos de configuração com nome próprio (por exemplo,
`.editorconfig`, `.gitignore` e outros arquivos `.*ignore`) são reconhecidos pelo nome, então
também recebem realce (e o servidor de linguagem correspondente, quando ativado).

### Linguagens próprias

Uma linguagem que o Editora não traz pode ser acrescentada com uma gramática TextMate, os
arquivos `.tmLanguage.json` que o VS Code, o Sublime Text e o shiki usam. Coloque a gramática na
pasta `grammars` da [pasta de configuração](/docs/configuration#config-directory).
Uma gramática que lista as suas extensões no seu próprio `fileTypes` já é uma linguagem
assim: os seus arquivos abrem nela, e ela aparece no seletor de linguagem da barra de status.

Para mais do que isso, execute **Linguagens: Editar suas linguagens**
(`languages.editUserLanguages`). Ele abre `languages.json`, escrito com um
exemplo comentado na primeira vez:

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

- `id` é em minúsculas. É a linguagem que um
  [servidor de linguagem próprio](/docs/lsp#language-servers-of-your-own) nomeia,
  e não pode ser uma das do Editora.
- `extensions` e `fileNames` são os arquivos que abrem na linguagem. Os seus prevalecem
  sobre os do Editora, então `"extensions": ["conf"]` em uma gramática do nginx leva os arquivos `.conf`
  do INI para ela.
- `lineComment` e `blockComment` são o que **Alternar comentário** escreve.
- `indentation` é `braces` (o padrão: Enter indenta depois de `{`, e os blocos
  dobram nas suas chaves), `indent` (Enter mantém a indentação da linha, e uma
  linha dobra as linhas indentadas abaixo dela) ou `none`.
- Uma entrada sem `grammar` só acrescenta nomes a uma linguagem que tem uma, do Editora
  ou sua: a segunda entrada acima abre um `Jenkinsfile` como Groovy.

Configurações → LSP lista as suas linguagens, com **Editar…** para abrir `languages.json`.
Salvar `languages.json`, ou uma gramática da pasta `grammars`, no Editora as lê
de novo, e os arquivos abertos assumem a sua nova linguagem; um arquivo cuja linguagem você
escolheu na barra de status, ou que um shebang ou uma modeline nomeou, a mantém.
**Linguagens: Recarregar suas
linguagens** (`languages.reloadUserLanguages`) faz o mesmo depois de uma edição feita
em outro lugar. Uma entrada que o Editora não consegue usar é nomeada na barra de status com o
motivo. Uma gramática pode embutir as gramáticas do próprio Editora por escopo (`source.js`,
`text.html.basic`), mas não pode substituir uma: uma gramática cujo `scopeName` é
um dos do Editora é recusada.

Um [plugin](/docs/plugins#languages-and-language-servers) pode trazer uma linguagem
também, na mesma forma. As suas prevalecem: uma linguagem sua com o id de um plugin
substitui a do plugin, e uma extensão ou nome de arquivo que você associa é seu, enquanto uma
entrada sua sem `grammar` pode acrescentar nomes à linguagem de um plugin. Configurações
→ LSP lista as linguagens de um plugin junto com as suas, cada uma com o nome do plugin.

### Quando o nome do arquivo não diz nada

Um arquivo cujo nome não indica linguagem (um script sem extensão ou um arquivo `.txt`)
a obtém das suas próprias primeiras linhas:

- **Um shebang** na primeira linha: `#!/bin/sh`, `#!/usr/bin/env bash`,
  `#!/usr/bin/env -S bash -e`, `#!/usr/bin/env -u NAME bash`, `#!/bin/busybox sh`,
  e o mesmo para zsh, dash, ksh, mksh, ash e Bats, assim como os interpretadores de Python (e
  PyPy), Node, Deno, Bun, Ruby, PHP, Lua, Groovy e PowerShell,
  e `kotlin`, `scala`, `scala-cli` (`#!/usr/bin/env -S scala-cli shebang`),
  `clojure`, `clj` e o `bb` do Babashka. Um sufixo de versão ou de build é ignorado
  (`python3.12`, o `python3.14t` free-threaded e `python3-dbg` são Python),
  e `ipython`, `graalpy`, `micropython` e `pythonw` também são Python.
  Um executor de Python também conta: `#!/usr/bin/env -S uv run --script` (um script
  com dependências inline), `pipx run`, e `poetry`, `pdm`, `hatch`, `rye` ou
  `pipenv` executando `python`. Um shebang `java` conta quando um `--source N` vem depois
  dele (`#!/usr/bin/env -S java --source 25`).
- **Uma modeline**, quando não há um shebang que o Editora conheça: uma modeline do vim nas
  cinco primeiras ou últimas linhas (`# vim: ft=sh`, `# vim: set filetype=bash :`), ou uma
  linha do emacs na primeira linha, ou na segunda depois de um shebang
  (`# -*- mode: sh -*-`, `# -*- sh -*-`).
- **Uma declaração XML**, quando nenhum dos dois nomeia uma linguagem: um arquivo que
  começa com `<?xml` (um `AndroidManifest`, por exemplo) é XML. Um arquivo `.txt` ou `.text`
  nunca é lido como XML dessa forma.
- **Um início de HTML**, quando nenhum desses nomeia uma linguagem: um arquivo que começa
  com `<!doctype html` ou uma tag `<html>`, em maiúsculas ou minúsculas, depois de quaisquer linhas em branco
  e comentários `<!-- -->`, é HTML (uma página salva, saída de CGI). Um arquivo `.txt`
  ou `.text` continua como texto simples.

Um shebang digitado em um arquivo novo ou sem extensão troca a linguagem assim que você
para de digitar. Uma extensão ou um nome que indica uma linguagem sempre prevalece sobre os dois.

Para definir a linguagem você mesmo, clique na linguagem na barra de status ou execute
**Buffer: Definir linguagem…** (`buffer.setLanguage`). A escolha se aplica na hora a
tudo o que depende da linguagem: o realce, a sintaxe de comentários, a
barra de status, o ícone de tipo de arquivo da aba, o [servidor de linguagem](/docs/lsp) e o
Executar ▶ para scripts. Ela vale enquanto o arquivo continuar aberto.

### Scripts Java

A página [Java](/docs/java) trata do servidor de linguagem Java, dos projetos e da
depuração.

Um arquivo Java sem nome `.java`, como um script shebang `java --source 25` sem
extensão ou um arquivo definido como Java na barra de status, é
atendido pelo [servidor de linguagem Java](/docs/lsp) quando ele está configurado, como um arquivo `.java`:
conclusão, documentação ao passar o ponteiro, o esboço e os erros de sintaxe.
Uma conclusão que acrescenta uma importação a coloca abaixo da linha `#!`, então o script
continua executando. O servidor vê o script sozinho, fora de qualquer projeto, então ele
informa erros de sintaxe mas não erros de tipo, como para qualquer arquivo `.java` fora de um
projeto. Isso funciona para scripts nesta máquina, não para um em uma
[pasta remota](/docs/remote). Veja [Executar programas](/docs/run-debug) para executar
e depurar um.

### Scala e Clojure

As páginas [Scala](/docs/scala) e [Clojure](/docs/clojure) tratam dos seus
servidores de linguagem, da execução e da depuração.

Os arquivos **Scala** são `.scala`, scripts do Scala CLI e do Ammonite (`.sc`), builds do sbt
(`.sbt`) e builds do Mill (`.mill`). As chaves opcionais do Scala 3 são entendidas:
Enter indenta depois de uma linha que abre um bloco (`class Shelf:`, `def f =`,
`case x =>`, `if … then`, `for … do`, `match`, `else`), e um bloco assim dobra
da sua primeira linha até o fim da sua indentação, passando pelo seu marcador `end` quando
ele tem um. O código Scala 2 no estilo com chaves dobra nas suas chaves, e um literal `'symbol`
não é lido como o início de uma string.

Os arquivos **Clojure** são `.clj`, `.cljs` do ClojureScript, `.cljc` compartilhado (e o
antigo `.cljx`), dados EDN (`.edn`, incluindo `deps.edn` e `bb.edn`), scripts do
Babashka (`.bb`) e o project.clj do Leiningen.

- Alternar comentário usa `;;`.
- Enter e Tab indentam do jeito que o Clojure é escrito: os argumentos de uma chamada se alinham
  sob o seu primeiro argumento, o corpo de uma forma de definição ou de binding (`defn`,
  `let`, `when`, `ns`, `with-…` e afins) fica dois espaços para dentro, e os
  elementos de um vetor ou mapa se alinham depois do colchete. Tab coloca uma linha exatamente
  nessa indentação, puxando de volta uma linha que está funda demais.
- Toda forma que ocupa várias linhas dobra. Os colchetes dentro de strings, comentários,
  literais de caractere (`\(`) e regexes (`#"…"`) são ignorados.
- Digitar `'` ou um acento grave insere só esse caractere: eles são a
  quote do Clojure, não delimitadores de string.
- O painel Estrutura lista o namespace e as formas `def`, `defn`,
  `defmacro`, `defmulti`, `deftest`, `defprotocol` e `defrecord` de nível superior, com o
  vetor de parâmetros de uma função ao lado do seu nome.

As duas linguagens têm trechos, ícones de arquivo, [Ir para símbolo](/docs/code-navigation)
sem servidor de linguagem e entradas no menu **Novo ▸** da árvore do Projeto:
**Scala** e **Clojure** em Linguagens, **Scala CLI** e **Babashka** em
Scripts.

### Scripts de shell

A página [Shell & Bash](/docs/shell) trata do servidor Bash, do ShellCheck,
da execução e da depuração de scripts.

Estes abrem como scripts de shell (bash, zsh, ksh e POSIX sh compartilham uma gramática):

- **Extensões:** `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command`, `.bats`,
  `.ebuild`, `.eclass`, e nomes que terminam em `.bashrc`, `.zshrc` ou `.profile`.
- **Arquivos de inicialização**, como `.bashrc`, `.bash_profile`, `.bash_login`,
  `.bash_logout`, `.bash_aliases`, `.profile`, `.zshrc`, `.zshenv`, `.zprofile`,
  `.zlogin`, `.zlogout`, `.kshrc`, `.mkshrc`, `.xinitrc`, `.xprofile`,
  `.xsession`, `.bashrc.local` e `.zshrc.local`, mais o `.envrc` do direnv.
- **Cópias do sistema:** `/etc/profile`, `/etc/bashrc`, `/etc/bash.bashrc`,
  `/etc/zshrc` e os arquivos em `/etc/zsh/`.
- **Outros nomes:** os wrappers de build `mvnw` e `gradlew`, as receitas de pacote `PKGBUILD` e
  `APKBUILD`, e os scripts do bash-completion (qualquer coisa em uma pasta
  `bash-completion/completions` ou `bash_completion.d`).
- Qualquer arquivo com um shebang ou uma modeline de shell, como acima, ou uma linha
  `# shellcheck shell=bash` (ou `sh`, `dash`, `ksh`, `zsh`) nas suas primeiras
  20 linhas, como um arquivo `.inc` incluído com source.

A gramática de shell é a que o VS Code usa, com correções do próprio Editora. Comandos,
palavras-chave, variáveis, strings entre aspas, texto de here-doc e comentários são coloridos; os
argumentos e opções simples de um comando ficam como texto simples. Os here-docs terminam no seu
delimitador em todas as formas (`<<EOF`, `<<-EOF`, `<<'EOF'`, `<<"EOF"`, `<<\EOF`),
`$(( … ))` é colorido como aritmética, o lado direito de `[[ … =~ … ]]` como uma
expressão regular, e o `)` que termina um padrão de `case` não é contado pela
colorização de pares de colchetes. Os arquivos zsh usam a mesma gramática, então a sintaxe exclusiva do zsh,
como `${(k)map}`, fica simples.

Os arquivos de inicialização do zsh (`.zshrc`, `.zprofile`, `/etc/zsh/zshenv` e afins)
não são abertos no servidor de linguagem Bash: nada neles diz que são zsh, então ele
os verificaria como bash e informaria zsh válido como erro. Os scripts `.zsh` continuam no
servidor. Veja [Servidores de linguagem](/docs/lsp) para o servidor Bash, e
[Executar programas](/docs/run-debug) para executar scripts.

### Python

A página [Python](/docs/python) trata do Pyright, do interpretador, da execução e da
depuração.

Os arquivos `.py`, `.pyw` e `.pyi` abrem como Python, assim como qualquer arquivo com um
shebang ou uma modeline de Python (veja acima). A gramática cobre o Python atual:
f-strings com aspas aninhadas e especificações de formato (`f"{when:%Y-%m-%d}"`), t-strings
(`t"Hi {name}"`), instruções `match` e `case` (um `match` usado como nome simples
ou chamada continua sendo um nome), parâmetros de tipo (`def first[T](items: list[T])`,
`class Box[T]:`) e a instrução de alias `type`. Um nome depois de `def` ou `class`
é colorido como declaração, incluindo `__init__` e um método com nome de
builtin (`def open`), e os decoradores são lidos como decoradores, de `@property` a
qualquer expressão depois do `@` (`@buttons[0].clicked.connect`).
Os prefixos e sufixos numéricos (`0x`, `0b`, `3j`) fazem parte do número.

Alguns arquivos abrem como Python com outro nome. Eles recebem a gramática Python,
comentários `#`, indentação e dobra, mas não o Pyright nem o Executar:

- **Starlark** (arquivos de build do Bazel, do Buck e do Tilt): arquivos `.bzl` e `.star`,
  `BUILD.bazel`, `WORKSPACE.bazel`, `MODULE.bazel`, `Tiltfile`, e `BUILD`
  e `WORKSPACE` escritos em maiúsculas (um `build` em minúsculas fica para o
  shell).
- **Cython:** arquivos `.pyx`, `.pxd` e `.pxi`.

Os scripts de build do SCons (`SConstruct`, `SConscript`) e um arquivo de inicialização do Python
(`.pythonrc`, `.pythonstartup`) abrem como o próprio Python.

Sem um [servidor de linguagem](/docs/lsp), os arquivos Python continuam dobrando por indentação
e têm rolagem fixa (veja [Edição](/docs/editing#python)), a janela de ferramentas Estrutura
lista classes, funções e métodos aninhados por indentação, e
[Ir para símbolo do projeto](/docs/code-navigation#go-to-symbol-in-project) os encontra
em todo o projeto. A Estrutura também lista os nomes que um módulo ou o corpo de uma classe
atribui: um nome em maiúsculas como constante, os outros nomes de módulo como variáveis, e
os nomes do corpo de classe como campos. Os nomes atribuídos dentro de uma função ou de um bloco ficam
de fora. A linha de um def traz um pequeno marcador do tipo de def que ele é, com ou
sem servidor: `async`, `property`, `classmethod`, `staticmethod`,
`abstract`, `setter`, `deleter` ou `overload`, lido da palavra-chave `async` e
dos decoradores acima dele.

Os outros arquivos de um projeto Python também abrem com um formato:

- **Requisitos do pip:** `requirements.txt` e as suas variantes
  (`requirements-dev.txt`, `dev-requirements.txt`, `requirements.in`,
  `constraints.txt`, arquivos que terminam em `.pip`, e qualquer arquivo `.txt` ou `.in` em uma
  pasta `requirements`). Os nomes de pacote, extras, especificadores de versão,
  marcadores de ambiente, as opções `-r`, `-c` e `-e` e as URLs são coloridos,
  Alternar comentário usa `#`, e só os comentários passam pela verificação ortográfica.
- **TOML:** `Pipfile`, `poetry.lock`, `uv.lock` e `pdm.lock`.
- **JSON:** `Pipfile.lock` e notebooks Jupyter (`.ipynb`). Um notebook abre como
  o seu texto JSON, e a sua visualização mostra as células e as saídas; veja
  [Notebooks Jupyter](/docs/previews#jupyter-notebooks).

### JavaScript e TypeScript

A página [JavaScript & TypeScript](/docs/javascript-typescript) trata do
servidor TypeScript, da execução, dos testes e da depuração.

Os arquivos `.js`, `.mjs` e `.cjs` abrem como JavaScript, `.jsx` como JSX, `.ts`,
`.mts` e `.cts` como TypeScript, e `.tsx` como TSX. JavaScript, JSX e TSX
compartilham uma gramática, então a marcação JSX é colorida também em um `.js` simples. Os arquivos
de espaço de trabalho do VS Code (`.code-workspace`) e o lockfile de texto do Bun (`bun.lock`) abrem
como JSON.

Sem um [servidor de linguagem](/docs/lsp):

- **Dobra.** As chaves dobram em todo arquivo JavaScript e TypeScript. Em
  arquivos JavaScript, JSX e TSX, os parênteses que ocupam várias linhas também dobram (um
  bloco `return (` … `);` ou uma chamada quebrada em linhas), assim como todo elemento JSX
  escrito em várias linhas, da sua tag de abertura até a tag de fechamento na
  mesma indentação.
- **Estrutura.** A janela Estrutura lista funções, classes e métodos, e
  as constantes de nível superior cujo valor ocupa várias linhas, como `const routes = { … }`.
  Uma atribuição como `module.exports.formatBytes = …` é listada pelo seu nome.
- **Ir para a definição** resolve um nome por escopo. Um
  parâmetro, um `const`, `let` ou `var` local (também os desestruturados) ou um
  binding de `catch` vai para a sua declaração no escopo que o envolve, e um
  nome importado vai para a sua linha `import`. Só um nome que nenhum escopo envolvente
  declara recorre às declarações de nível superior do arquivo e ao
  [índice de símbolos](/docs/code-navigation#go-to-definition-without-a-language-server).
- **Arquivo relacionado** emparelha um código-fonte TypeScript com o JavaScript compilado a partir
  dele e com o seu arquivo de declaração: `util.ts`, `util.js` e `util.d.ts` (e as
  famílias `.mts` / `.mjs` / `.d.mts` e `.cts` / `.cjs` / `.d.cts`). Um arquivo `.tsx`
  emparelha com o `.jsx` de mesmo nome. Veja
  [Ir para arquivo relacionado](/docs/code-navigation#go-to-related-file).
- **Edição.** Alternar comentário escreve `{/* … */}` na marcação JSX, e Enter depois de
  uma tag de abertura indenta um nível (veja
  [Edição](/docs/editing#auto-indent)). Um arquivo novo indenta com 2 espaços.
- **A verificação ortográfica** lê o texto entre as tags JSX, além de comentários e
  strings.

## Autocompletar

A conclusão aparece enquanto você digita, com debounce e fora do caminho crítico. A conclusão
de membros Java dispara imediatamente depois de `.`, enquanto a conclusão de identificadores começa
após uma breve pausa. A conclusão de outras palavras não dispara com um prefixo de menos de dois
caracteres.

- Os **buffers de código** recebem uma janela que mescla fontes e as classifica: resultados do servidor
  de linguagem (quando o [LSP](/docs/lsp) está ativado), depois os trechos.
  Pressione **Enter** ou **Tab** para aceitar. Todo item que o servidor envia é listado
  (`os.` em Python lista todos os membros do módulo). Enquanto um servidor lento
  ainda está respondendo, a janela mostra, depois de um momento, uma linha que o nomeia, como **Aguardando
  Pyright…**. Listas de resultados completas filtram localmente e
  requisições obsoletas ao servidor são canceladas enquanto você continua digitando. Aceitar um trecho
  inicia uma sessão de pontos de tabulação; aceitar um item do LSP Java pode acrescentar com segurança a sua importação
  depois de você continuar digitando, agrupada com a conclusão como uma só ação de desfazer/refazer.
- Os **buffers de prosa** (texto simples e Markdown) recebem **texto fantasma** inline, um
  sufixo discreto que você aceita com **Tab**.

Dispare manualmente com `C-M-i` ou `M-/`. A conclusão também dispara nos caracteres de
disparo anunciados por um servidor de linguagem, então `<` em HTML ou `:` em CSS abre a
janela. Na janela, **Up** / **Down** e `C-n` / `C-p` movem a seleção, e
**Esc** ou `C-g` a fecha.

A janela de código é no estilo do IntelliJ: ícones por tipo (classe, método, palavra-chave,
trecho e assim por diante), os caracteres correspondentes realçados, itens obsoletos
riscados e uma **janela de documentação** ao lado da lista. A janela de documentação aparece
automaticamente e é alternada com `C-q` (*Edição: alternar documentação de conclusão*).
Ela se alarga para caber uma assinatura longa, e se estreita ao lado da lista onde a tela
é apertada.

Os interruptores ficam em **Configurações → Conclusão de código**: um interruptor geral mais interruptores por fonte
para palavras (prosa), trechos e palavras-chave do Mermaid. Os equivalentes na paleta são
`view.toggleAutocomplete` e as variantes por fonte.

## Verificação ortográfica

As palavras com erro recebem um sublinhado ondulado vermelho. Clique com o botão direito para ver **sugestões** (escolha
uma para substituir), **Adicionar ao dicionário** ou **Ignorar nesta sessão**. **Ignorar nesta sessão** deixa de assinalar
a palavra em todos os arquivos abertos até o Editora ser fechado; **Adicionar ao dicionário** a mantém
para sempre.

![Um arquivo Java cujos comentários e string contêm palavras com erro sublinhadas em vermelho, enquanto os identificadores e as palavras-chave ficam intactos](/screenshots/docs/spell-check.png "No código, a verificação ortográfica lê comentários e strings, não identificadores.")

O que é verificado depende do tipo de arquivo:

- **Texto simples e Markdown** são verificados por inteiro, exceto o código inline e
  os endereços de links; em Markdown, os blocos de código cercados, o front matter, as definições
  de links, as tags HTML e as diretivas de lint também são ignorados, enquanto o texto dos links
  e o texto alternativo das imagens são verificados.
- **HTML** (e os modelos HTML) tem verificado o texto que os visitantes leem, mais
  os comentários e os valores `alt`, `title`, `placeholder`, `aria-label` e
  `aria-description`. As tags, os outros atributos e o conteúdo de
  `<script>`, `<style>`, `<pre>`, `<code>`, `<kbd>`, `<samp>` e `<var>` ficam
  intactos; o resto de uma linha que contém um `<script>` inline continua sendo
  verificado. As expressões e tags de modelo (`{{ }}`, `{% %}`, `<% %>`) também ficam
  intactas, inclusive nos valores `title` e `alt`, assim como os nomes de tags
  mencionados em comentários. Veja [HTML](/docs/html#spell-checking).
- **Typst** tem verificado o texto do documento, mais os comentários. A matemática do Typst e
  as linhas que começam com uma instrução `#` ficam intactas.
- O **código-fonte** só tem verificados os comentários e os literais de string, então os identificadores
  não são assinalados. Em scripts de shell, os argumentos e opções simples de um comando
  (`pipefail`, nomes de pacotes, `-xzf`) não são verificados; as strings entre aspas, o texto de
  here-doc e os comentários são. Em Python, a primeira palavra de uma string com prefixo
  (`f"…"`, `rb'…'`) é verificada como o resto, sem o seu prefixo, e em um arquivo de requisitos
  do pip só os comentários são verificados. Em JavaScript, JSX e TSX,
  o texto entre as tags JSX também é verificado.
- Os **formatos de dados e de configuração** ficam desativados por padrão: JSON, JSON Lines, YAML, TOML, XML,
  CSV, INI, properties, `.env`, configuração do Git e do SSH, arquivos de configuração
  do sistema, logs e diffs.

**Configurações → Ortografia → Tipos de arquivo** tem uma caixa de seleção por tipo de arquivo, e **Ortografia:
Alternar para este tipo de arquivo** (`spell.toggleForLanguage`) inverte o tipo do arquivo
ativo. `view.toggleSpellCheck` liga ou desliga a verificação em todo lugar.

### Comandos de ortografia

Tudo o que está no menu de contexto também é um comando, então você pode percorrer um
arquivo pelo teclado.

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Próximo erro ortográfico | `spell.nextMisspelling` | (paleta) |
| Erro ortográfico anterior | `spell.previousMisspelling` | (paleta) |
| Corrigir a palavra no cursor | `spell.correctWord` | `M-S-4` (`M-$`) |
| Adicionar ao dicionário a palavra no cursor | `spell.addWord` | (paleta) |
| Ignorar a palavra no cursor | `spell.ignoreWord` | (paleta) |
| Definir o dicionário do arquivo | `spell.setLanguage` | (paleta) |
| Recarregar o dicionário pessoal | `spell.reloadDictionary` | (paleta) |

**Corrigir a palavra no cursor** abre uma lista de sugestões para filtrar e escolher.
Os outros mapas de teclas associam as teclas de navegação: no **CUA**, `F7` e `Shift+F7` vão para
o próximo erro ortográfico e para o anterior; no **Sublime Text**, `F6` alterna a verificação ortográfica
e `Ctrl+F6` / `Ctrl+Shift+F6` vão para o próximo erro ortográfico e para o anterior.

### Dicionários

A verificação ortográfica usa o mecanismo **Hunspell** em Java puro do Apache Lucene, sem nenhuma
dependência nativa. Inglês (EUA e Reino Unido), espanhol (Espanha e México) e francês vêm
no aplicativo. O dicionário padrão é definido em **Configurações → Ortografia**. A barra
de status mostra o dicionário com que o arquivo ativo é verificado; clique nele, ou execute
**Ortografia: Definir idioma…**, para dar outro ao arquivo. O seletor lista
os idiomas pelo nome, marca o atual e tem uma entrada que devolve o
arquivo ao padrão.

As palavras que você acrescenta ficam em `dictionary.txt` na sua pasta de configuração. **Configurações →
Ortografia** tem um editor para a lista (`spell.manageDictionary`) e um interruptor que
desliga o dicionário pessoal. Depois de editar `dictionary.txt` fora de
Configurações, execute **Ortografia: Recarregar dicionário pessoal**.

Um **dicionário de termos técnicos** incluído (`config`, `async`, `middleware`,
`kubernetes` e afins, mais palavras comuns do Python, como `kwargs`,
`asyncio`, `argparse` e `noqa`) evita que palavras próximas do código sejam assinaladas
em qualquer idioma; ative-o ou desative-o em Configurações ou com `view.toggleTechnicalDictionary`.
Os seus mais de 2.000 termos cobrem o Git (`worktree`, `unstaged`, `rebasing`), palavras de editor e de
interface (`submenu`, `breakpoint`, `monospace`), ferramentas de shell (`ripgrep`, `fzf`),
Unix e C (`inode`, `glibc`, `malloc`), criptografia, fontes e gráficos
(`harfbuzz`, `grayscale`), a toolchain Java (`jlink`, `jpackage`), servidores de
linguagem, nomes de web, devops e IA, as formas em -ed e -ing das palavras que ele lista
(`deserialized`, `symlinking`) e grafias britânicas (`tokenised`). Ele deixa
de fora palavras curtas que um erro de digitação poderia formar, como "nat" por "not" ou "elt" por "let".

O possessivo inglês de uma palavra é aceito quando a própria palavra é: "someone else's" e
"another's" passam porque o dicionário conhece "else" e "another". Uma palavra no
seu dicionário pessoal ou no dicionário técnico também aceita o seu plural
(`configs`, `regexes`), então liste só a forma base.
