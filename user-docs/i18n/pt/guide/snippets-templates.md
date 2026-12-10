---
title: Trechos e modelos
description: "Expanda código repetitivo com trechos de paradas de tabulação e crie novos arquivos a partir de modelos."
source: 8aca0b1f1e29
---

O Editora tem duas formas relacionadas de parar de redigitar código repetitivo:
**trechos** para expansões dentro da linha e **modelos de arquivo** para arquivos
novos inteiros. Os dois têm sintaxes diferentes: o corpo de um trecho usa a
sintaxe de paradas de tabulação do VS Code / TextMate, e o corpo de um modelo é
um arquivo com marcadores `${variable}` nomeados.

## Trechos

Digite um gatilho e pressione **Tab**, ou escolha na lista **Trecho: Inserir…**
(`C-c i`). Depois de expandido:

- Os marcadores vêm pré-selecionados para que você possa digitar por cima deles.
- **Tab** / **Shift-Tab** percorrem os campos, e os espelhos se atualizam ao vivo.
- Um campo de escolha mostra uma lista suspensa.
- `$0` é onde o cursor fica quando você termina.
- Cada campo tem um contorno, os espelhos ficam sublinhados e a posição final do
  cursor fica marcada. A barra de status mostra onde você está, como em
  **Trecho 2/3**.
- **Esc**, um clique nesse segmento da barra de status, ou **Trecho: Sair das
  paradas de tabulação** (`snippets.endSession`) sai dos campos e mantém o texto. Mover o cursor
  para fora dos campos faz o mesmo, então o Tab volta a recuar.

Os corpos usam a sintaxe padrão: `$1`, `${1:default}`, espelhos (um número
repetido), escolhas `${1|a,b|}` e [variáveis](#snippet-variables). Há trechos
para 35 linguagens, mais um conjunto global que vale para todos os arquivos. O
conjunto do TypeScript também vale para arquivos JSX e TSX.

![O seletor Inserir trecho sobre um arquivo Java: cada gatilho (main, psvm, cmain, class, interface, record, enum, sealed, package, import, ctor, method) com sua descrição e uma prévia do corpo](/screenshots/docs/snippet-picker.png "Trecho: Inserir… lista os trechos da linguagem do arquivo, cada um com seu gatilho e uma prévia.")

### Expandir com Tab

Um gatilho pode ser uma palavra (`fori`), um token com pontuação (`#include`) ou
até três palavras (`else if`). O Tab não expande um gatilho dentro de um
comentário ou de uma string, nem em um arquivo CSV/TSV; ali ele recua como de
costume. Um nome digitado logo depois de um `.` é um membro, não um gatilho,
então Tab depois de `self.property`,
`re.match` ou `os.s` nunca expande um trecho, em nenhuma linguagem.

Em Markdown e em texto simples, onde gatilhos como `code`, `link`, `bold` ou
`note` também são palavras comuns, o Tab toma cuidado para não expandir um no
meio de uma frase:

- Um trecho que forma um bloco próprio (um título, uma citação ou alerta, uma
  lista, uma tabela, um bloco cercado, ou qualquer coisa de várias linhas) só
  expande quando o gatilho começa a linha, depois de qualquer recuo ou marcas de
  citação `>`.
- Um gatilho feito só de letras só expande quando está sozinho na linha.
  Um com dígitos ou pontuação (`h2`, `;sig`), ou um grudado ao
  caractere anterior (`(code`), expande em qualquer lugar.

A lista de autocompletar continua oferecendo o trecho no meio da frase, então
você pode escolhê-lo ali.

Um gatilho digitado por inteiro passa à frente dos outros itens de
autocompletar. Em Markdown e em texto simples, nenhuma sugestão do dicionário ou
sugestão em linha da IA é mostrada por cima dele, então o Tab expande o trecho.
Com um servidor de linguagem, o trecho do gatilho é a primeira linha, destacada,
da lista de autocompletar, então Tab ou Enter o escolhe.

Os trechos incluídos `date` e `time` são palavras comuns, então o Tab sozinho os
deixa em paz. Eles são oferecidos na lista de autocompletar e na lista
**Trecho: Inserir…**, e em Markdown e em texto simples como uma sugestão em
linha no fim de uma linha (`date → Current date (YYYY-MM-DD)`), que o Tab aceita.

### Trechos de shell

Os trechos de shell incluídos seguem o script em que se expandem. Em um script
cuja linha
`#!` nomeia um shell POSIX sem o `[[ ]]` do bash (`sh`, `dash`, `ash` ou
`posh`), `if`, `elif`, `while` e `until` escrevem o teste como `[ condition ]`
em vez de `[[ condition ]]`. Sem linha `#!`, um script é tratado como bash.

Os gatilhos incluem `if`, `elif` (também `elseif`), `else`, `for_in`, `for_i`,
`while`, `until`, `case`, `function`, `arith` (também `expr`, para `$(( … ))`),
`echo`, `read` e `break`. O trecho `case` coloca cada `;;` no nível do corpo do
seu item, do jeito que o editor recua um que você digita.

Vários desses gatilhos também são palavras-chave do shell. Por isso, em um
script de shell, **Enter** em uma linha do autocompletar que só repete a palavra
que você acabou de digitar fecha a lista e começa uma nova linha: digitar
`else`, fazer uma pausa e pressionar Enter dá uma nova linha, não o trecho
`else`. **Tab** continua expandindo-o, e Enter continua escolhendo uma linha mais
longa como `elseif`.

**Configurações → Trechos → Expandir trechos com Tab** (ativado por padrão,
também **Exibir: Alternar expansão de trechos com Tab**, `view.toggleSnippetTabExpansion`) desliga de vez a
expansão com Tab. Os trechos passam então a vir só da lista de autocompletar e
de **Trecho: Inserir…**.

### Trechos de Python

Os trechos de Python incluídos cobrem as instruções habituais: `def` e `defs` (um
método com `self`), `deft` e `defst` (com tipo de retorno), `class`, `classd`
(com uma classe base) e `classi` (com uma docstring e um `__init__`), `if`,
`elif`, `else`, `ifelse`, `ifmain` (a guarda `if __name__ == "__main__":`),
`for`, `forr` (sobre um `range`), `while`, `with`, `try`, `trya`, `tryf` e
`tryef` (com blocos `else` e `finally`), `except`, `exceptas`, `match`,
`case`, `casew` (o curinga `case _:`), `lambda`, `property`, `import` e
`fromim`. Os corpos de `except` relançam com um `raise` simples, que mantém o
traceback original. `#env` escreve uma linha `#!/usr/bin/env python3`, e `#cell`
e `#mark` escrevem marcadores de célula `# %%`.

Alguns escrevem um pedaço de linha: `self` escreve `self.`, `dunder` um nome no
estilo
`__init__` com o nome selecionado, `doc` uma docstring cujas aspas de fechamento
ficam na linha seguinte e `##` uma de uma linha só, e `#ignore` um comentário `# pyright: ignore[]`
com o cursor entre os colchetes. Nenhum gatilho de Python é um único caractere,
então Tab depois de um `s` ou `#` sozinho recua.

Vários deles têm o nome de uma palavra-chave (`try`, `if`, `for`). Quando a
lista mostra um trecho que só repete a palavra que você digitou, Enter termina a
linha como de costume; pressione Tab para expandir o trecho.

### Trechos de Java

Os trechos de Java incluídos cobrem:

- **Declarações:** `class`, `interface`, `record` e `enum` com o nome do
  arquivo, `sealed` (uma interface selada com duas implementações record),
  `package` (o pacote da pasta sob `src/main/java` ou
  `src/test/java`), `import`, `ctor` (um construtor para a classe do arquivo),
  `main` (também `psvm`) e `cmain` (o `void main()` de um arquivo-fonte
  compacto).
- **Métodos e campos:** `method`, `static_method` e `field` (cada um com uma
  escolha de modificador de acesso), `private_method`, `public_method`,
  `protected_method`, `private_static_method`, `public_static_method`,
  `private_field`, `protected_field`, `public_field`, `const` (também `psf`, uma
  constante `static final`) e `new`.
- **Saída e log:** `sysout` (também `sout`), `soutv` (um valor com o seu
  nome), `souf` (também `printf`), `syserr` (também `serr`), `ioprintln` (também
  `iop`) e `ioreadln` para a classe IO do JDK 25, `logger` (um campo
  `System.Logger`, sem dependência) e `slf4j` (um campo de logger SLF4J com os
  seus imports).
- **Instruções:** `if`, `ifelse`, `ifnull` (também `ifn`), `ifnotnull` (também
  `inn`), `instanceof` (também `inst`, com uma variável de padrão), `switch` (com
  casos de seta), `switchexpr` (também `sw`), `fori`, `forr` (em contagem
  regressiva),
  `foreach` (também `iter`), `formap` (sobre as entradas de um mapa), `while`,
  `dowhile`, `try_catch`, `try_finally`, `try_resources` (também `twr`), `throw`
  (também `thr`) e `synchronized`.
- **Expressões e threads:** `lambda`, `stream` (um pipeline de filter, map e
  toList), `textblock` (também `tb`), `vthread` (inicia uma thread virtual) e
  `vexecutor` (um executor de uma thread virtual por tarefa, fechado no fim).
- **JUnit 5:** `test`, `ptest` (um teste parametrizado), `beforeeach`,
  `aftereach` e `assertthrows`.

**Envolver com.** Selecione linhas inteiras e escolha `if`, `ifelse`, `ifnull`,
`ifnotnull`, `fori`, `forr`, `foreach`, `while`, `dowhile`, `try_catch`,
`try_finally`, `try_resources` ou `synchronized`, e as linhas se tornam o corpo
do bloco, com o recuo ajustado. **Código ▸ Envolver com…**
(`snippets.surround`; Ctrl+Alt+T, ⌥⌘T no macOS, no mapa de teclas do IntelliJ)
lista só os trechos que envolvem uma seleção; sem nada selecionado, envolve a
linha atual, e uma seleção de várias linhas envolve as linhas inteiras que ela
toca. Esc devolve o cursor e a seleção que você tinha. **Trecho: Inserir…**
(Ctrl+J, ⌘J no macOS, no mapa de teclas do IntelliJ) oferece os mesmos trechos
entre todos os outros, e sem nada selecionado eles expandem como de costume.
Qualquer trecho que
use `$TM_SELECTED_TEXT` envolve uma seleção da mesma forma: o valor de uma
variável de várias linhas assume o recuo da linha em que está.

O servidor de linguagem Java oferece modelos próprios com alguns dos mesmos
nomes (`sysout`, `fori`, `try_catch` e outros). Um modelo do servidor com o nome
de um dos seus trechos, incluído ou seu, fica fora da lista de autocompletar,
então a lista mostra uma única linha para o gatilho: o trecho que o Tab expande.

### Trechos de HTML

Os trechos de HTML cobrem os elementos pelo nome (`div`, `ul`, `table`, `form`,
`video` e o resto), mais `div.`, `div#` e `div.#` (e o mesmo para `p`,
`ul` e `ol`) para um elemento com uma classe, um id ou ambos.

- `!` e `html5` inserem uma página inteira. O primeiro campo é o valor de `lang`
  (`en`), e o cursor termina no `<body>`. `html5` também vincula uma folha de
  estilos.
- `doctype` insere `<!DOCTYPE html>`, e `link` um link de folha de estilos
  (`<link rel="stylesheet" href="">`).
- Elementos obsoletos (`big`, `command`, `keygen`, `menuitem`) não são oferecidos.

Em uma página HTML, os trechos oferecidos seguem o lugar onde você está
digitando: trechos de CSS dentro de um `<style>`, trechos de JavaScript dentro
de um `<script>`, e nenhum
dentro de uma tag, então `col` em uma folha de estilos oferece `color` em vez de `<col>`.
O lugar onde você está é lido para trás até a tag de abertura `<script>` ou `<style>`, até
100.000 caracteres para trás, então um script em linha longo ainda conta.
Modelos HTML (Jinja, Twig, ERB…) e arquivos Handlebars recebem os trechos de
HTML. Onde nenhum trecho corresponde, o Tab expande uma
[abreviação Emmet](/docs/html#emmet).

### Trechos de XML

Os 25 trechos de XML cobrem:

- **Marcação:** `?xml` (a declaração XML), `tag` (um elemento cujo nome é
  espelhado na tag de fechamento), `tagc` (autofechado), `taga` (com um atributo),
  `tagb` (o conteúdo em linhas próprias com recuo), `attr`, `comment`, `cdata` e
  `pi` (uma instrução de processamento).
- **Vincular uma gramática:** `xsi` (um XSD sem namespace de destino), `xsins` (um
  XSD com namespace de destino), `xml-model` (um RELAX NG ou outro esquema) e
  `doctype` (uma DTD externa).
- **XSD:** `xsschema`, `xselement`, `xscomplex` (um elemento com tipo complexo
  e uma sequência), `xsattribute` e `xssimple` (um tipo simples restrito a uma
  enumeração).
- **XSLT:** `xslstylesheet`, `xsltemplate`, `xslvalue`, `xslforeach`, `xslif`,
  `xslchoose` e `xslapply`.

`tag`, `taga`, `tagb`, `comment`, `cdata`, `xscomplex`, `xsltemplate`,
`xslforeach`, `xslif` e `xslchoose` envolvem a seleção, então **Envolver com**
funciona em XML: selecione algumas linhas e envolva-as em um elemento, um
comentário, CDATA ou um bloco XSLT.

### Trechos de pom do Maven

Um `pom.xml` (ou qualquer arquivo que
[é visualizado como pom](/docs/previews#maven-poms)) recebe trechos próprios além
dos de XML: `dep` (uma dependência com group, artifact e version), `depm` (uma
dependência sem versão, gerenciada por um pai ou BOM), `dept` (uma
dependência com escopo de teste), `bom` (uma importação de BOM para `<dependencyManagement>`),
`plugin` (um plugin com um bloco `<configuration>`), `exec` (uma `<execution>`
que vincula um goal a uma fase), `profile` (um perfil ativado por uma propriedade),
`prop` (uma entrada de `<properties>` cujo nome é espelhado na tag de fechamento),
`module` e `repo`. Eles ficam em `maven-pom.json`, então os seus vão em
`snippets/maven-pom.json`.

### Variáveis de trecho

Uma variável se escreve `$NAME` ou `${NAME}`, e `${NAME:default}` fornece um
valor para quando ela estiver vazia. Um `$name` que o Editora não conhece fica no
texto como foi digitado.

| Variáveis | Valor |
| --- | --- |
| `TM_FILENAME`, `TM_FILENAME_BASE`, `TM_DIRECTORY`, `TM_FILEPATH` | O nome do arquivo, o nome sem extensão, a pasta e o caminho completo |
| `RELATIVE_FILEPATH` | O caminho do arquivo relativo ao projeto |
| `WORKSPACE_NAME`, `WORKSPACE_FOLDER` | O nome e a pasta do projeto aberto na janela do trecho (vazios sem projeto e em um buffer sem título) |
| `TM_SELECTED_TEXT`, `SELECTION` | A seleção no momento em que o trecho foi inserido |
| `TM_CURRENT_LINE`, `TM_CURRENT_WORD` | A linha e a palavra no cursor |
| `TM_LINE_INDEX`, `TM_LINE_NUMBER` | A linha do cursor, contada a partir de 0 e a partir de 1 |
| `CLIPBOARD` | O texto da área de transferência |
| `CURRENT_YEAR`, `CURRENT_YEAR_SHORT`, `CURRENT_MONTH`, `CURRENT_MONTH_NAME`, `CURRENT_MONTH_NAME_SHORT`, `CURRENT_DATE`, `CURRENT_DAY_NAME`, `CURRENT_DAY_NAME_SHORT` | Partes da data de hoje |
| `CURRENT_HOUR`, `CURRENT_MINUTE`, `CURRENT_SECOND`, `CURRENT_SECONDS_UNIX`, `CURRENT_TIMEZONE_OFFSET` | Partes da hora atual |
| `UUID`, `RANDOM`, `RANDOM_HEX` | Um UUID aleatório, seis dígitos aleatórios, seis dígitos hexadecimais aleatórios |
| `LINE_COMMENT`, `BLOCK_COMMENT_START`, `BLOCK_COMMENT_END` | Os marcadores de comentário da linguagem do arquivo |

### Os seus próprios trechos

Os trechos do usuário ficam na sua pasta de configuração, em `snippets/<language>.json` (ou
`global.json`). Os trechos são mesclados pelo nome na ordem incluídos, de plugin,
do usuário, então o seu trecho substitui um incluído ou de plugin com o mesmo
nome. Quando dois trechos compartilham um gatilho, os dois ficam na lista de
autocompletar e no seletor, e o Tab expande o seu antes de um de plugin ou de um
incluído. Três comandos os gerenciam:

- **Trecho: Gerenciar…** abre **Configurações → Trechos**, onde você os
  adiciona, edita e remove sem tocar no JSON. A lista tem um filtro e uma
  coluna de gatilhos, e o seletor **Linguagem** lista todas as linguagens que o
  Editora conhece, então você pode começar trechos para uma linguagem que ainda
  não tem nenhum.
- **Trecho: Editar trechos do usuário…** abre o arquivo da linguagem atual. Ele
  é recarregado quando você salva.
- **Trecho: Recarregar trechos** aplica as mudanças sem reiniciar.

A página Trechos não tem botão Salvar. Uma mudança vale quando você pressiona
Enter, quando sai do campo, ou um momento depois de parar de digitar. Um novo
**Nome** só vale com Enter ou quando você sai desse campo, então um nome digitado
pela metade nunca renomeia o trecho. **Remover** pergunta antes de excluir um dos
seus trechos. Um gatilho não pode conter espaço, porque o Tab nunca poderia
expandi-lo: o campo **Gatilhos** fica vermelho e diz por quê, e nada é salvo até
você corrigir.

Uma mudança na página Trechos reescreve o arquivo inteiro da linguagem como JSON
simples, então os comentários que houver nele se perdem. Quando o arquivo tem
comentários, o Editora pergunta antes da primeira mudança; **Não** não grava nada
e deixa o arquivo como estava. Para manter os seus comentários, edite o arquivo
com **Trecho: Editar trechos do usuário…**.

O formato é o JSON de trechos do VS Code, e o leitor é tolerante com arquivos do
mundo real. Um trecho pode ter vários gatilhos: um array `prefix` no
JSON, ou uma lista separada por vírgulas no campo **Gatilhos** das
Configurações. Um campo `scope`
(uma lista de ids de linguagem separados por vírgulas) limita um trecho a essas
linguagens. Um arquivo com um erro é informado com o nome, o motivo e a linha, e
só a entrada com problema é ignorada.

Um arquivo de trechos que o Editora grava leva `"schemaVersion": 1`, que diz em
qual formato ele está. Um arquivo sem isso carrega como antes e recebe o marcador
na próxima vez que o Editora o salvar. Um arquivo de trechos gravado por um
Editora mais novo em um formato mais novo não é carregado: fica exatamente como
está, uma cópia é guardada ao lado dele
(`java.json.v2.bak`, por exemplo), salvar nele é recusado, e a
[Sincronização de configurações](/docs/settings-sync) não o mescla.

### Alterar ou desativar um trecho incluído

Os trechos incluídos aparecem em **Configurações → Trechos** junto com os seus.
Editar um salva a sua própria versão com o mesmo nome, que substitui o trecho
incluído em todos os gatilhos dele; **Remover** traz o incluído de volta.
**Desativar** desliga um trecho sem excluir nada, e **Ativar** o restaura. No
JSON, um trecho incluído desativado é uma entrada com o nome desse trecho e
`"disabled": true`.

## Modelos de arquivo

**Novo arquivo a partir de modelo** (`C-c C-n`, também um botão da barra de
ferramentas) cria um arquivo, ou um conjunto inteiro de arquivos, a partir de um
modelo reutilizável. Um seletor escolhe o modelo e mostra de onde cada um vem
(incluído, seu ou de um plugin), e depois um pequeno assistente pede as
variáveis declaradas que o Editora não consegue preencher sozinho.

![O seletor Novo arquivo a partir de modelo: Java Class, Java Compact Source, HTML Page, Markdown Document, Python Script, Node.js Script, Shell Script, Zsh Script, JUnit 5 Test e mais, cada um marcado como Incluído e com uma descrição](/screenshots/docs/template-picker.png "Novo arquivo a partir de modelo mostra de onde vem cada modelo e o que ele cria.")

O Editora traz 37 modelos:

- **Código:** uma classe Java, um arquivo-fonte compacto Java, um teste JUnit 5,
  um script Java com shebang (um arquivo sem extensão que o lançador `java` executa diretamente), um
  `pom.xml` do Maven (no formato quickstart: Java 21, JUnit 5 pelo seu BOM,
  Surefire 3), um script Python, um módulo de teste pytest, um script Node.js,
  scripts de shell e Zsh, uma página HTML (**HTML Page**) e uma página HTML com
  uma folha de estilos vinculada (**HTML Page + CSS**), ambas com `<!DOCTYPE html>`,
  `UTF-8` e a meta viewport.
- **XML:** um XML Schema (XSD) com namespace de destino e um elemento, uma folha
  de estilos XSLT com o template de identidade, e um documento XML vinculado a
  um esquema
  (`xsi:noNamespaceSchemaLocation`), para que o
  [servidor de XML](/docs/xml#language-server) o valide e complete desde o início.
- **Arquivos que o Editora visualiza ou executa:** um documento Markdown, um
  documento Typst (sozinho ou com a configuração de página em um `template.typ`
  reutilizável), um diagrama Mermaid, uma linha do tempo Markwhen, e requisições
  HTTP com verificações `@assert` e `@capture`
  mais arquivos de ambiente de dev e prod.
- **Escrita:** um README, um changelog no formato Keep a Changelog, um registro
  de decisão de arquitetura, um post de blog com front matter YAML, e notas de
  reunião.
- **Arquivos de projeto:** a licença MIT (com o ano atual e o seu nome de autor)
  e a licença Apache 2.0, arquivos `.gitignore` para Java, Python e Node, um
  `.editorconfig`, modelos de issue e de pull request do GitHub, e um Dockerfile
  Java multiestágio, sozinho ou com um `compose.yaml` e um `.dockerignore`.
- **Projetos:** um projeto Python e um projeto Node.js TypeScript (que instala o
  TypeScript 5.9; veja [por quê](/docs/javascript-typescript#language-server)). O
  `npm start` do projeto TypeScript executa `tsx src/index.ts`, e o seu `npm test`
  executa `node --import tsx --test` nos arquivos `src/**/*.test.ts`; `tsx`,
  `typescript` e `@types/node` são as suas dependências de desenvolvimento, e `npm run build` compila para
  `dist/` com `tsc`.

Todo campo que o assistente mostra já vem preenchido, então pressionar **Criar**
sem mudar nada dá um arquivo que funciona.

### Sintaxe dos modelos

O corpo de um modelo é um arquivo, não um trecho. Exatamente três formas são
especiais, em um corpo, um nome de arquivo ou um caminho:

| Forma | Significado |
| --- | --- |
| `${variable}` | Uma variável: interna, ou uma que o assistente pede |
| `${variable:default}` | O mesmo, com o valor usado quando nada fornece um. O assistente o pré-preenche. |
| `${cursor}` | Onde o cursor fica quando o arquivo abre. É removido do texto. |

Todo o resto é escrito como está: `$1`, `$HOME`, `$@`, `${arr[0]}`, `$(date)`
e barras invertidas são literais, então conteúdo de shell e awk não precisa de
escape. Para escrever um `${name}` literal, duplique o cifrão: `$${name}`.

Estas variáveis são preenchidas para você em vez de serem pedidas: `${author}`,
`${projectName}`, `${packageName}`, `${packageDeclaration}`, `${fileName}`,
`${baseName}`, `${extension}`, `${date}`, `${year}` e `${time}`.
`${packageDeclaration}` é uma linha `package x.y;` inteira seguida de uma linha
em branco, ou nada quando o arquivo está fora de um pacote. As variáveis de
trecho que começam com `TM_` ou `CURRENT_` também funcionam em modelos.

### O assistente

O assistente pede todas as variáveis que não são internas, mais as internas que
ele não consegue deduzir. Isso inclui o nome principal do modelo (o nome da
classe, o nome-base do arquivo ou o pacote) quando o nome do arquivo depende
dele, e o nome do projeto quando nenhum projeto está aberto. Os campos têm
rótulos legíveis: um modelo pode fornecer os próprios, e senão um nome como
`issueTitle` é mostrado como *Issue title*.

O assistente tem um campo **Pasta** (com um botão Procurar). Para um modelo de um
só arquivo ele é opcional: deixe-o em branco para criar um buffer não salvo, ou
escolha uma pasta para gravar o arquivo no disco. Um modelo de vários arquivos
exige uma pasta. Invocar **Novo → A partir de modelo…** pelo menu de botão
direito de uma pasta do projeto pré-preenche essa pasta. Os dois fluxos também
são os comandos `template.new` e
`template.newInFolder`.

Antes de gravar qualquer coisa, o assistente lista os arquivos que já existem na
pasta. Eles são mantidos como estão; pressionar **Criar** de novo cria só os que
faltam. Um modelo nunca sobrescreve um arquivo. Quando termina, o arquivo que
contém `${cursor}` abre com o cursor ali.

Os arquivos criados terminam com uma quebra de linha e seguem o
[`.editorconfig`](/docs/editorconfig) do projeto: os seus finais de linha, e o
seu `indent_style` e `indent_size`. Os corpos dos modelos são escritos com
níveis de quatro espaços, e cada nível vira uma tabulação ou o número de espaços
configurado. Um script de shell é a exceção para os finais de linha: é sempre
gravado com LF, porque o bash não consegue executar um script com finais de
linha CRLF.

O modelo **Node.js Script** grava um arquivo `.js` com um shebang `#!/usr/bin/env node`
e uma `async function main(args)`. Um erro lançado em `main` é
impresso e define um código de saída diferente de zero. Ele é executado pelo ▶
da sua margem (veja
[scripts Node.js](/docs/javascript-typescript#running)). **Novo ▸ Scripts ▸
Node.js** no menu de botão direito da árvore do projeto cria o mesmo tipo de
arquivo sem o assistente.

Um arquivo que começa com `#!`, como os scripts de shell, Zsh e Node.js, é
criado como executável no Linux e no macOS. Em um sistema de arquivos sem essa
permissão (Windows, FAT, algumas unidades de rede), a barra de status avisa:
execute o script com o seu interpretador (`bash tool.sh`), e marque-o como
executável no Git com
`git update-index --chmod=+x tool.sh`.

### Pacotes Java

Um modelo Java criado em uma pasta recebe o pacote dessa pasta. O Editora
procura uma pasta `src/main/java` ou `src/test/java` acima do arquivo, ou um `src` simples
diretamente sob a raiz do projeto, e lê o pacote a partir do caminho abaixo
dela. A busca para na raiz do projeto, e pastas como
`src/main/resources` não são raízes de código-fonte. O modelo Java Class grava a
linha `package` correspondente, ou nenhuma fora de um pacote.

### Os seus próprios modelos

Coloque arquivos JSON de modelo na sua pasta de configuração, em `templates/`. O nome do arquivo
sem `.json` é o id do modelo, e os modelos se sobrepõem pelo id na ordem
incluídos, de plugin, do usuário. O nome de autor usado por `${author}` vem de
**Configurações → Modelos → Autor** (o padrão é o seu usuário do sistema
operacional).

- **Modelo: gerenciar…** abre **Configurações → Modelos** para adicionar, editar ou
  remover modelos de um só arquivo, incluindo os que os plugins fornecem. Editar
  um modelo incluído ou de plugin salva uma cópia na sua pasta `templates/` que o substitui;
  **Remover** pergunta antes, exclui a sua cópia, e o original volta. Não há
  botão Salvar: uma mudança vale com Enter, quando você sai do campo, ou um
  momento depois de parar de digitar. O **Id** é o nome do arquivo, então só
  vale com Enter ou quando você sai dele, e um Id em branco mantém o antigo.
- **Modelo: Editar modelos do usuário…** (`template.editUser`) abre uma lista:
  escolha um dos seus modelos para abri-lo como JSON, escolha **Novo modelo…**
  para um arquivo inicial, ou escolha **Personalizar** em um modelo incluído ou
  de plugin para copiá-lo para a sua pasta. Os modelos de vários arquivos são
  editados assim.
- **Modelo: Recarregar modelos** relê a pasta. Salvar um arquivo de modelo no
  Editora o aplica na hora.

Um modelo de um só arquivo se parece com isto:

```json
{
  "name": "Java Class",
  "description": "A public Java class with a main method",
  "language": "java",
  "fileName": "${className:Main}.java",
  "labels": { "className": "Class name" },
  "body": ["${packageDeclaration}public class ${className:Main} {", "    ${cursor}", "}"]
}
```

- `name` é obrigatório. `body` é uma string ou um array de linhas.
- `fileName` é o nome do arquivo criado e pode conter variáveis.
- `language` define a gramática do arquivo criado quando o nome sozinho não
  seleciona uma.
- `labels` associa uma variável ao rótulo que o campo do assistente mostra.
- Um modelo de vários arquivos tem `"files": [{ "path": "...", "body": "..." }]`
  em vez de `fileName` e `body`. Os caminhos são relativos à pasta escolhida,
  podem conter variáveis e não podem levar para fora dessa pasta.

Um arquivo que não tem esse formato é ignorado. O seletor e **Modelo: Recarregar
modelos** dão o nome do arquivo, o motivo e a linha de um erro de sintaxe JSON.

Um modelo que você salva leva `"schemaVersion": 1`, que diz em qual formato ele
está; um modelo sem isso carrega como antes. Um modelo gravado por um Editora
mais novo em um formato mais novo não é carregado: fica exatamente como está, e
uma cópia é guardada ao lado dele (`<id>.json.v2.bak`, por exemplo).

### Começar um projeto

**Novo projeto a partir de modelo** (`project.newFromTemplate`) usa um modelo de
vários arquivos para começar um projeto. Escolha o modelo e depois informe um
**Nome do projeto** e um **Local**; o assistente mostra a pasta que vai criar. O
Editora cria
`<location>/<name>`, grava ali os arquivos do modelo e abre a pasta como projeto
em uma janela própria, no arquivo principal do modelo. O local padrão é a pasta
ao lado do projeto ativo, ou a sua pasta pessoal. Uma pasta que já existe e não
está vazia é recusada. O nome que você informa é
`${projectName}` e, em uma forma válida para um pacote (`my-app` vira `my_app`),
o padrão de `${packageName}`.

O modelo **Python Project** grava um layout `src`: `src/<package>/` com
`__init__.py` e `main.py`, um `tests/test_main.py` que roda com `unittest` ou
pytest, um `pyproject.toml` com um comando de console para `main()` e as
configurações do pytest que encontram `src/`, um `.gitignore` e um README. Os
comandos do README funcionam no projeto recém-criado: crie um ambiente virtual com
`python3 -m venv .venv`, instale o pacote nele com `pip install -e .`,
depois execute-o com `python -m <package>.main` (ou o comando instalado) e teste-o
com `python -m unittest discover -s tests` ou `pytest`.

O modelo **Node.js TypeScript Project** grava um módulo, um teste `node:test`,
`package.json`, `tsconfig.json`, um `.gitignore` e um README. Todos os outros
modelos de vários arquivos, incluindo os seus, aparecem no mesmo seletor.

## Novos arquivos por tipo

**Arquivo: Novo arquivo de tipo…** (`file.newFileOfType`, também **Novo** no menu
de botão direito da árvore do projeto) cria um arquivo vazio ou mínimo de um
tipo escolhido (uma classe, interface, record ou enum Java, um arquivo Markdown,
um script Python, YAML e assim por diante) na pasta atual. Ele só pede um nome.

- A extensão do tipo é adicionada a menos que o nome já termine em uma
  conhecida, então
  `release-1.2` como arquivo Markdown vira `release-1.2.md`.
- Um tipo Java recebe a linha `package` da sua pasta, como descrito em
  [Pacotes Java](#java-packages).
- Um arquivo Shell começa com `#!/usr/bin/env bash` e `set -euo pipefail`, e um
  arquivo Zsh com `#!/usr/bin/env zsh`, `emulate -L zsh` e
  `setopt errexit nounset pipefail` (o mesmo preâmbulo do modelo Zsh Script).
  O cursor espera depois de uma linha em branco. Os dois são criados como
  executáveis e, como os modelos, seguem o `.editorconfig`.
- Um arquivo Python começa como o modelo Python Script: uma linha
  `#!/usr/bin/env python3`, uma docstring, uma função `main()` e uma guarda
  `if __name__ == "__main__":`, com o cursor em `main()`. Ele também é criado
  como executável.
- **HTML** começa com uma página HTML5: o doctype, `lang="en"`, as metas de
  charset e viewport, e um `<title>` com o nome que você digitou, com o cursor
  no `<body>`.
- **XML** começa com uma declaração XML e um elemento `<root>`, com o cursor
  dentro dele. **XML Schema** (`.xsd`) começa com um `xs:schema` e um
  elemento, **XSLT** (`.xsl`) com uma folha de estilos com o template de
  identidade, e **SVG** com um elemento `<svg>` e o seu `viewBox`.
- Um nome que não pode funcionar é recusado com o motivo: um nome que o Windows
  reserva (`CON`, `NUL`, `COM1`), um dos caracteres `< > : " | ? *`, um ponto ou
  espaço no final, ou um nome que começa com `~`. Para tipos Java, uma
  palavra-chave ou um nome com outra extensão (`Foo.txt`) também é recusado.

## Sobreposição com o autocompletar

Os prefixos dos trechos também aparecem no [autocompletar](/docs/languages#autocomplete):
aceitar um trecho na lista de autocompletar inicia uma sessão completa de
paradas de tabulação, em vez de inserir texto simples.
