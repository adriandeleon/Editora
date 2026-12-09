---
title: Executar programas
description: "Execute arquivos pelo gutter, execute a classe principal de um projeto e salve configurações de execução, localmente, em um host remoto ou em um contêiner."
source: 831d3358d5ac
---

Esta página trata de executar programas e salvar configurações de execução. Os pontos de interrupção,
a execução passo a passo e a janela Depurar estão em [Depuração](/docs/debugging), e o que é
próprio de uma linguagem está na página dela em **Linguagens**, na barra lateral.

## Executar arquivos

Você pode executar programas Java de arquivo único, scripts Python, Node.js, Deno e de shell,
arquivos Groovy, Kotlin, Clojure, Scala, PHP, Ruby, Elixir, PowerShell e Dart,
e programas C, C++, Go e Rust, mesmo com os
[serviços de linguagem](/docs/lsp) desativados. Um ▶ verde aparece no gutter de um
arquivo executável:

- um **arquivo-fonte compacto Java** (JEP 512, um `.java` com um
  `void main` de nível superior) ou um arquivo Java sem extensão com um shebang
  `java --source 25+`,
- um **programa Java de arquivo único**: um `.java` fora de um projeto Maven ou Gradle
  cuja primeira classe tem um `static void main(String[] args)`. O ▶ fica nesse
  `main`, e Executar arquivo executa o arquivo com o lançador de código-fonte
  (`java Hello.java`), que primeiro o compila em memória. Um main `public` roda
  no JDK 11 ou mais recente; um que não é `public` precisa do JDK 25. O lançador executa
  a primeira classe do arquivo, então um `main` em uma classe posterior não recebe ▶. Em um
  projeto Maven ou Gradle, o `main` de uma classe roda pelo build, a partir
  do seu próprio ▶ (veja [Executar a classe principal de um projeto](#running-a-projects-main-class)),
- um script **Python** (o ▶ fica na guarda `if __name__ == "__main__"`,
  escrita em qualquer ordem, com qualquer tipo de aspas ou entre parênteses; veja
  [Scripts Python](/docs/python#running)),
- um arquivo **JavaScript ou TypeScript** (`.js`, `.mjs`, `.cjs`, `.ts`, `.mts`,
  `.cts`) ou um script cujo shebang indica `node` (veja
  [Scripts Node.js](/docs/javascript-typescript#running)). Em um
  projeto **Deno** (a pasta mais próxima acima do arquivo com um `deno.json` ou
  `deno.jsonc`), o arquivo roda com `deno run --allow-all` a partir dessa pasta,
  e um arquivo de teste com `deno test`,
- um script de **shell**: `.sh`, `.bash`, `.zsh`, `.ksh` e os outros tipos de
  shell, ou um arquivo cujo shebang indica um shell (veja
  [Scripts de shell](/docs/shell#running)). Os arquivos de inicialização que um shell lê em vez
  de executar, como `.bashrc`, `.profile`, `.zshrc`, `.bash_logout`,
  `.xinitrc` e `.envrc`, não recebem ▶.
- um script ou classe **Groovy** (`.groovy`): o ▶ fica no seu
  `static void main` quando ele tem um, senão na primeira linha. Veja
  [Scripts Groovy](/docs/groovy#running).
- um script **Kotlin** (`.kts`, `.main.kts`), com o ▶ na primeira linha, ou um
  arquivo `.kt` com um `fun main` de nível superior, com o ▶ nessa linha. Veja
  [Arquivos Kotlin](/docs/kotlin#running).
- um arquivo **Clojure** (`.clj`, `.cljc`, `.bb`, ou um script com um shebang `clojure` ou
  `bb`): o ▶ fica no seu `(defn -main` quando ele tem um, senão na
  primeira linha. Os arquivos EDN (`deps.edn` e semelhantes), o `project.clj` e o
  ClojureScript (`.cljs`) não recebem ▶. Veja [Arquivos Clojure](/docs/clojure#running).
- um programa **Scala**: o ▶ fica em um `@main def`, em um `object … extends App`
  ou no `def main(args: Array[String])` de um objeto, e na primeira linha de um
  script `.sc`. Uma definição de build (`build.sbt`, `build.mill`, `build.sc`) não recebe
  nenhum. Veja [Arquivos Scala](/docs/scala#running).
- um script **PHP** com código próprio, o `index.php` de uma aplicação web, o
  `artisan` do Laravel (o ▶ na primeira linha), ou um arquivo de teste PHPUnit (o ▶ na sua
  classe). Um arquivo só de classes não recebe nenhum. Veja [Arquivos PHP](/docs/php#running).
- um script **Ruby**, um arquivo RSpec ou Minitest, ou o ponto de entrada de uma aplicação Rails ou Rack,
  como `config.ru`. Um arquivo só de classes, módulos e métodos não recebe nenhum.
  Veja [Arquivos Ruby](/docs/ruby#running).
- um arquivo de teste **Elixir** (`…_test.exs`, o ▶ no seu `defmodule`) ou um script
  (`.exs`, o ▶ na primeira linha): `mix test` ou `mix run` em um projeto Mix,
  `elixir file` fora de um. Um módulo (`.ex`) não recebe ▶. Veja
  [Elixir](/docs/elixir#running).
- um script **PowerShell** (`.ps1`), o ▶ na primeira linha, executado com `pwsh`.
  Um módulo (`.psm1`) ou um arquivo de dados (`.psd1`) não recebe nenhum. Veja
  [PowerShell](/docs/powershell#running).
- um programa **C, C++, Go ou Rust**: um arquivo C ou C++ avulso, ou de um projeto CMake ou
  Make, com um `main`; um arquivo Go de `package main` (ou um arquivo de teste Go);
  um arquivo Rust de um pacote Cargo com um `main`. Executar arquivo o compila como
  [Depurar arquivo](/docs/debugging#start-debugging) faz (`cc -g -O0` para um arquivo C avulso, o
  build do próprio projeto nos outros casos) e executa o programa no console de execução, com
  a sua saída e o código de saída.
- um arquivo **Dart** com um `main` de nível superior, executado com `dart run`, ou com
  `flutter run` em uma aplicação Flutter. Veja [Dart](/docs/dart#running).

Clique no ▶, use *Executar arquivo* no menu de contexto, ou pressione a tecla de **Executar arquivo**
(`file.run`: `C-c r` no Emacs, Ctrl+Shift+B no VS Code). A saída
é transmitida para a janela de ferramentas **Executar** (`M-9`), que aceita **stdin**, para que
programas de console funcionem. Dê um clique duplo em uma **linha de stack trace** para ir ao
arquivo e à linha: frames JVM de código Java, Kotlin, Groovy, Scala e Clojure
(e o próprio `at my-app.core/f (core.clj:4)` do Clojure), frames Python e Node, e
erros de shell como `deploy.sh: line 12: …`. Um frame Node ou um erro do `tsc` abre
também na sua coluna, inclusive para o caminho `file://` de um módulo ES e para um caminho com espaços.
No Python isso cobre frames de traceback de qualquer arquivo (inclusive um script sem a extensão
`.py`), localizações `app.py:12:` em avisos e na saída do pytest, do mypy ou do Ruff,
e as linhas `> app.py(12)` do pdb; os frames `<stdin>` e `<frozen …>` não têm
arquivo para abrir.

A primeira linha do console, desenhada em tom apagado, é o comando que iniciou um script ou
uma execução de testes: qual interpretador rodou, com quais opções, sobre qual arquivo.

![hello.py com uma seta verde de execução no gutter, na sua guarda __main__, e a janela de ferramentas Executar abaixo, mostrando o chip de runtime Python 3.13, Process finished with exit code 0, a linha de comando em tom apagado e a saída do script](/screenshots/docs/run-file.png "Um script Python depois de uma execução: o ▶ no gutter, o chip de runtime e a linha de comando acima da saída.")

O console lê os códigos de terminal que os programas imprimem: as cores são desenhadas nas
cores do tema, um retorno de carro (`\r`) reescreve a linha atual, para que uma
barra de progresso fique em uma só linha, e `clear` esvazia o console. Os outros códigos
de cursor são descartados. Parar encerra o programa e tudo o que ele iniciou, e o
console passa a dizer **Parado**. No macOS e no Linux, um programa Python ou Node.js
(e npm, pnpm, yarn ou bun) iniciado neste computador recebe primeiro Ctrl-C
(SIGINT), para que possa fazer a limpeza (os blocos `finally` e os handlers `atexit`
de um programa Python rodam), e só é encerrado se ainda estiver rodando um instante depois.

O console guarda a saída mais recente. Quando um programa imprime mais rápido do que o
console consegue mostrar, algumas linhas são puladas (o programa nunca é desacelerado),
mas a última tela cheia está sempre completa, e o console avisa que houve saída
pulada. Quando o console atinge o seu limite de tamanho, ele descarta a saída mais
antiga e avisa isso no topo. **Terminar entrada** no cabeçalho do console, ou
`Ctrl+D` no campo de entrada vazio, fecha a entrada do programa, para que um laço que
lê linhas até o fim da entrada possa terminar (*Executar: terminar a entrada do programa*,
`run.endInput`).

Enquanto um programa roda, um pequeno **indicador giratório** gira ao lado do status da janela Executar,
desde o início (incluindo o comando antes do lançamento de uma configuração) até o
programa terminar, ser parado ou não conseguir iniciar, para que um script que imprime pouco
não pareça travado. O botão Executar na faixa da janela de ferramentas mostra o mesmo
indicador no seu ícone, o que indica que uma execução está viva com a janela Executar fechada ou
com outra janela aberta no lugar dela.

### Em qual runtime um programa roda

Ao lado do status, a janela Executar indica o runtime em que o programa roda:
**Java 25.0.4 (Temurin)**, **Python 3.13.5**, **Node.js 24.18.1**,
**Groovy 5.1.3 (Java 25.0.4)**, **Kotlin 2.4.21 (Java 25.0.4)**, **Clojure CLI 1.12.6.1673**,
**Leiningen 2.13.0**, **Babashka 1.13.226**, **Scala CLI 1.18.0 (Scala 3.9.0)**, **Bash 5.2.37** ou **GNU Make 4.4.1**. Um runtime Java também mostra a sua
distribuição (Temurin, Corretto, Zulu, GraalVM CE e outras) quando o JDK
indica uma. Passe o mouse sobre o nome para ver o texto de versão do próprio runtime e, no Java,
a pasta do JDK.

O nome vem do próprio programa que a execução inicia, consultado na pasta da execução
e com o seu ambiente. O JDK de uma configuração de execução, o `python` de um ambiente virtual,
uma versão escolhida pelo pyenv e o runtime próprio de um host remoto ou de um contêiner
são, portanto, o que ele mostra, e não o que estiver primeiro no seu
PATH. Ele aparece um instante depois do início (o programa não espera por
ele), continua depois que o programa termina e é substituído pela próxima execução. Um script
`sh` simples e um programa compilado não mostram runtime, assim como o
comando antes do lançamento de uma configuração.

Um frame **Java** clicado no console de execução, de testes ou de build é resolvido pelo
servidor de linguagem, então um frame dentro de uma dependência ou do JDK abre o seu código-fonte
em vez de informar "não encontrado". Os frames do seu próprio código abrem como de costume, e a
correspondência por nome de arquivo cuida de tudo o que o servidor não consegue localizar, além de todos os
traces que não são Java.

Passe **argumentos do programa** por arquivo com `file.runWithArgs` (lembrados entre
execuções e reutilizados pelo depurador), e repita a última execução com `run.rerun`.
Repetir primeiro salva o arquivo que executa, mesmo quando outra aba está à frente. *Executar: localizar
na saída* (`run.findInOutput`) abre uma barra de pesquisa sobre o console de execução, com todas as
ocorrências realçadas.

A saída de log é colorida parte por parte, como um terminal a mostraria: o
carimbo de data e hora, o nível, o id do processo, a thread, o logger, as exceções que uma
mensagem cita e os frames de um stack trace com as suas localizações `File.java:12`.
Os layouts do Spring Boot, Logback, Log4j, java.util.logging e do `logging` do Python
são lidos como estão; uma linha que o próprio programa coloriu mantém as suas cores.
O botão **Filtrar** (o funil), ou *Executar: filtrar a saída*
(`run.filterOutput`), abre a barra de filtro do [visualizador de logs](/docs/log-viewer) sobre
o console: um nível mínimo, um padrão de linhas a mostrar e outro de linhas a ocultar. Uma
linha ERROR mantém o seu stack trace, e a saída que chega enquanto um filtro está definido
é filtrada à medida que chega. Feche a barra para ver tudo de novo.
Os argumentos são separados como um shell os separa: coloque entre aspas um argumento que
contenha espaços (`"two words"` ou `'two words'`), e ponha uma barra invertida antes de um
espaço, de uma aspa ou de uma barra invertida para mantê-los (`O\'Brien`). Dentro de aspas duplas, `\"`
e `\\` são sequências de escape; uma barra invertida antes de qualquer outro caractere permanece, então um
caminho do Windows como `C:\tools\x.exe` é mantido como digitado. Uma aspa não fechada
interrompe a execução com uma mensagem, em vez de juntar o resto da linha em um único
argumento. `$NAME` em um argumento é passado como escrito.
Um arquivo-fonte compacto Java precisa do JDK 25 ou mais recente; um programa de arquivo único precisa
do JDK indicado acima. O Editora verifica o lançador exato que escolheu antes de
executar, e um shebang sem extensão pode pedir uma release de código-fonte mais recente.

O JDK que roda o Java é o do próprio projeto, quando ele indica um, senão
**Configurações → Ferramentas de compilação → JDK padrão**, senão o `java` do seu `PATH`. Um
projeto o indica em `.sdkmanrc`; em `jkit.toml`, `.tool-versions` ou
`.java-version` quando o [jkit](/docs/build-tools#jkit) está instalado; ou em
`.editora/settings.json` em uma pasta confiável (veja
[O JDK do projeto](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm)).
Esse JDK é usado por Executar, Depurar, a resolução do classpath do Maven, as tarefas do Maven e
os passos antes do lançamento, tanto em um projeto Maven quanto em um arquivo ou pasta Java sem
Maven nem Gradle, e o servidor de linguagem Java compila para ele. Os JDKs
instalados são descobertos nos locais habituais da plataforma e nos gerenciadores de versões
comuns. O campo **JDK** de uma configuração de execução pode herdar essa escolha ou
substituí-la para uma configuração. Uma alteração do
JDK padrão chega de imediato a um servidor de linguagem em execução, sem reinício.

### Executar com rastreio

**Executar: executar com rastreio** (`run.trace`, também no menu Executar e no
menu de contexto do editor sobre um script de shell) executa o script de shell ativo com `-x`,
mantendo o interpretador do shebang. No bash, cada comando é impresso antes de
rodar, com o seu arquivo e linha:

```
+/home/me/deploy.sh:12: tar czf site.tgz public
```

Dê um clique duplo em uma linha de rastreio para abrir essa linha. As linhas de rastreio são desenhadas em tom apagado, não
como erros. Um script executado por `sh` ou `dash` também é rastreado, mas as suas linhas de rastreio
não trazem arquivo nem linha, porque esses shells não conseguem imprimi-los. Os scripts zsh e
os scripts em outras linguagens não podem ser rastreados.

Para rastrear uma [configuração de execução](#run-configurations), coloque `-x` nas suas
**Opções do interpretador**; as linhas de rastreio apontam para o código-fonte da mesma forma.

### Executar em um host remoto

Um arquivo em uma [pasta remota](/docs/remote) roda no seu host, quando esse host
[pode executar comandos](/docs/remote#allowing-a-host-to-run-commands); caso contrário,
Executar avisa isso quando você o inicia. O Remoto está em Beta. Isso cobre Executar em um arquivo, a classe
principal de um projeto Java (o ▶ do gutter, *Executar classe principal* ou uma configuração salva, com o
classpath que o `jdtls` ou o Maven do host fornece), e as configurações de script, make e npm
de um projeto remoto. Um script de shell roda com o interpretador
que o seu shebang indica, encontrado no host, e Executar com rastreio também funciona ali; os
prompts `read -p` descritos acima só aparecem em uma execução local. A saída, a entrada e
Parar funcionam como em uma execução local, pela mesma conexão SSH, e um makefile na raiz de um projeto remoto
mostra a barra de ferramentas de configurações de execução como faz localmente. O diretório
de trabalho de uma configuração é uma pasta no host.

É usado o próprio `java` do host, ou a **Pasta do JDK** definida para esse host em
Configurações → Remoto. O seu JDK padrão local e o JDK definido em uma configuração
são caminhos nesta máquina, por isso não são enviados ao host.

Um script ou configuração Python roda com o
**Interpretador** da configuração, o interpretador escolhido para o projeto, ou o venv do projeto
no host (uma pasta `.venv`, `venv`, `env` ou `.env` ali). Sem nenhum deles,
usa o **Python para Executar e testes** do host, em Configurações → Remoto → Este host
(veja [Remoto](/docs/remote#what-runs-on-the-host)), depois o **Interpretador
Python** em **Configurações → LSP → Python**, quando ele é um simples nome de comando
e não um caminho nesta máquina, e depois o `python3` do host. O `PYTHONPATH` recebe
a raiz do projeto e a sua pasta `src/`; o próprio `PYTHONPATH` do host não é
mantido, porque o Editora não o conhece. Parar encerra um programa remoto
imediatamente, sem o Ctrl-C que um programa Python local recebe primeiro.

Um script Node.js roda ali a partir da pasta do seu pacote, a pasta mais próxima acima
dele no host com um `package.json`, como faz localmente. Isso vale também em um
contêiner e no WSL. Um `.nvmrc` ou `.node-version` no host escolhe o seu
Node.js no nvm do host (veja [Scripts Node.js](/docs/javascript-typescript#running)).

Um projeto nesta máquina também pode rodar em um host: defina **Executar
em** de uma configuração como uma [implantação](/docs/deployments), e o Editora copia o que mudou no
projeto para uma pasta no host antes de cada execução, e então executa o programa ali.

### Executar em um contêiner ou no WSL

Um projeto cujas ferramentas [rodam em um contêiner](/docs/remote#tools-in-a-container)
ou, no Windows, [em uma distribuição WSL](/docs/remote#tools-in-wsl-windows) executa
ali os seus programas: Executar em um arquivo, uma classe principal e todos os tipos de configuração
de execução, com o `java`, os interpretadores e o ambiente que o contêiner ou a
distribuição tem. A saída, a entrada e Parar funcionam como em uma execução local, e Parar encerra
o que o programa iniciou lá dentro. Os arquivos são passados pelos nomes que
têm lá dentro, e o diretório de trabalho absoluto de uma configuração é lido como uma
pasta ali. Os contêineres e o WSL fazem parte de [Remoto](/docs/remote), que está em
Beta.

Um script Python escolhe o seu interpretador como em um host remoto: o
**Interpretador** da configuração, a escolha do projeto ou o venv do projeto (um criado dentro
do contêiner ou da distribuição, indicado pelo seu caminho ali), senão o `python3`
encontrado lá dentro. Parar o encerra imediatamente, como em um host remoto.

## Executar a classe principal de um projeto

Além de arquivos avulsos, **Executar: Executar classe principal…** (`run.mainClass`) e
**Depurar: Depurar classe principal…** (`debug.mainClass`) escolhem qualquer classe principal no
**projeto Maven ou Gradle** do arquivo ativo e a executam no console de execução ou a depuram
com pontos de interrupção. Um ▶ verde também aparece no gutter ao lado de cada
`public static void main`, e o menu de contexto do editor oferece
*Executar '….main()'* e *Depurar '….main()'* (**Depurar: Depurar a classe principal
no cursor**, `debug.mainClassAtCaret`).

**Executar: executar o contexto do cursor** (`run.context`; Ctrl+Shift+F10, ou ⌃⇧R no
macOS, nos mapas de teclas do IntelliJ) executa aquilo em que o cursor está: o teste no
cursor (a classe de teste inteira quando o cursor está acima da sua declaração), senão o
`main` da classe, como o seu ▶ faz, senão o arquivo. Uma classe Java sem nenhum dos dois avisa isso.

Há dois caminhos por baixo disso, escolhidos automaticamente:

- Com o **servidor de linguagem Java** configurado, o Editora pede a ele as
  classes principais do projeto e o classpath resolvido. Esse é o caminho rápido, que vale para o projeto inteiro, e
  é o único que consegue depurar. Em uma pasta em que você não confiou, o
  servidor roda sem o build, então só conhece as classes do JDK e as
  fontes do projeto (veja
  [Servidores que carregam o build de um projeto](/docs/lsp#servers-that-load-a-projects-build)).
- Sem ele, o **Executar** simples recorre à **ferramenta de compilação**: o Maven resolve o
  classpath (`compile dependency:build-classpath`) e executa o
  `main` do arquivo, e o Gradle delega à sua tarefa `run`, ou `bootRun` em um projeto
  Spring Boot. Em um build Maven multimódulo, o recurso encontra o
  reactor do módulo pelos `<modules>` dos poms (um agregador um nível abaixo, ou uma
  pasta `modules/` sem pom próprio, conta; a busca nunca sai do
  projeto aberto) e, quando a raiz lista o módulo, executa a partir da raiz
  com `-pl <module> -am`, para que um submódulo que depende de um irmão não instalado
  ainda rode. Um módulo que o reactor não contém é compilado sozinho, e um build que
  falha com "Could not find the selected project in the reactor" é tentado de novo
  só para o módulo; o console de execução diz qual modo rodou. Os
  perfis e flags marcados na janela Maven são acrescentados (o seu botão *Reactor* não
  é: o recurso decide isso por si). O Maven que ele executa é o mesmo que a
  janela Maven executa (`./mvnw` depois de confiável, o comando personalizado, senão o `mvn` no
  seu `PATH`), no console de execução: a sua saída é transmitida ali, Parar o encerra, e
  um segundo Executar é recusado enquanto ele roda. Quando ele falha, o status cita
  a primeira linha `[ERROR]` do Maven. O classpath do programa leva apenas os escopos de compilação e
  de runtime; uma classe em `src/test` recebe o classpath de teste. O
  programa roda no `java` do JDK padrão; sem nenhum selecionado, no
  `$JAVA_HOME/bin/java`, aquele com que o Maven compilou, e só sem um
  `JAVA_HOME` no `java` do seu `PATH`.

O recurso compila como parte da resolução do classpath, e em um projeto Maven ou
Gradle neste computador o caminho do servidor de linguagem também **compila primeiro**:
o `compile` do Maven (`test-compile` para uma classe em `src/test`) ou o
`compileJava` do Gradle (`compileTestJava`) roda no console de execução ou de depuração antes do
início, pelo wrapper do projeto depois de confiável, pelo comando personalizado ou pela
ferramenta no seu `PATH`. A compilação do Maven compila a partir da raiz do reactor com
`-pl <module> -am` quando a raiz lista o módulo, senão o módulo sozinho, e
leva os perfis e flags marcados na janela Maven, como o recurso faz.
Um build com falha cancela o início, então um clone novo não
para com `ClassNotFoundException` e um arquivo editado nunca executa o
binário anterior. Para pular esse build, desative **Compilar antes de Executar e Depurar**
em **Configurações → Ferramentas de compilação** (ativado por padrão); uma configuração de execução com o seu próprio
[passo antes do lançamento](#a-step-before-the-launch) mantém esse passo e não é
compilada duas vezes. Um início que rodou sem o build imprime uma dica para compilar quando
a JVM não encontra a classe principal.

## Executar testes

Um arquivo de teste tem um ▶ ao lado de cada teste que contém, nas linguagens cujos testes
o Editora executa. **Executar teste no cursor** (`test.runAtCaret`) executa o teste em que o cursor
está, **Depurar teste no cursor** (`test.debugAtCaret`) o depura, e
**Executar testes** (`test.run`) executa a tarefa de teste da ferramenta de compilação. Os resultados preenchem
a janela [Resultados dos testes](/docs/test-runner), com uma linha por teste
para reexecutar, depurar ou abrir. A página de cada linguagem em **Linguagens** diz quais
frameworks de teste ela executa.

## Configurações de execução

Uma configuração de execução salva como algo é iniciado: um nome, o que
iniciar, **argumentos do programa**, **argumentos da JVM**, **variáveis de ambiente**, uma
**substituição de JDK** opcional e um diretório de trabalho.

As configurações de execução pertencem a um [projeto](/docs/workspace#projects): cada
janela de projeto tem a sua própria lista. A janela sem projeto não tem nenhuma; ali, um
script ou um arquivo Java compacto roda pelo ▶ do gutter ou por **Arquivo: Executar**
(`file.run`), como descrito em [Executar arquivos](#running-files).

**Ambiente** aceita pares `KEY=value`, com aspas e escapes como os
[argumentos do programa](#running-files). `$NAME` e `${NAME}` em um valor se expandem
para essa variável: uma definida antes no mesmo campo, ou então o ambiente
que o programa receberia de qualquer forma, então `PATH=/opt/tools/bin:$PATH` adiciona uma pasta ao
`PATH` real. As aspas simples mantêm o `$` como está. Em um projeto remoto, uma
variável que não foi definida antes no campo é passada ao host como escrita.

Uma entrada `@path`, sem `=`, carrega um **arquivo `.env`**, como o `envFile` do VS Code
faz: `@.env`, ou `"@config/dev env/.env"` entre aspas quando o caminho tem espaços.
Um caminho relativo é relativo ao diretório de trabalho da configuração. O arquivo
contém um `NAME=value` por linha, lido da forma como as ferramentas dotenv o leem:

- as linhas vazias e as linhas que começam com `#` são ignoradas, e um `export` antes
  do nome é descartado;
- um valor entre aspas simples é usado como escrito;
- um valor entre aspas duplas expande `$NAME` e `${NAME}`, e lê `\n`, `\t`,
  `\"` e `\\` como sequências de escape;
- um valor sem aspas termina em um comentário ` #`, tem os espaços das pontas removidos e expande `$NAME` e
  `${NAME}`.

Um nome se expande para uma variável definida antes no arquivo ou no campo, senão para o
ambiente que o programa receberia de qualquer forma. As variáveis do arquivo são definidas onde
a entrada está, então um `NAME=value` posterior substitui uma delas e pode usá-la
como `$NAME`: `@.env DEBUG=1` mantém os valores do arquivo, mas ativa `DEBUG`. Quando
o arquivo não pode ser lido, Executar e Depurar param antes de iniciar, e a barra de status
indica a configuração e o arquivo, como *Configuração "API":
não é possível ler o arquivo de ambiente /home/me/api/.env*.

Um **Diretório de trabalho** relativo é relativo à raiz do projeto, e um vazio
significa a raiz do projeto, exceto para um script Python: ele roda na
própria pasta do script, como o seu ▶ do gutter faz. Um caminho de script relativo é relativo
à raiz do projeto também, qualquer que seja o diretório de trabalho.
Executar indica um diretório de trabalho ou um script que não existe, e abre a
configuração no campo a corrigir.

**Executar em** escolhe onde a configuração roda: **Esta máquina**, ou uma das
[implantações](/docs/deployments) do projeto, uma pasta em um host SSH para a qual o
projeto é copiado antes da execução. **Implantações…** ao lado abre a lista.

### O que uma configuração pode iniciar

Escolha um **Tipo** na janela **Configurações de execução** do projeto:

| Tipo | Inicia |
| --- | --- |
| Classe main Java | um `main` do projeto, pelo servidor de linguagem ou pela ferramenta de compilação |
| Aplicação Spring Boot | o `main` de uma aplicação Spring Boot, como uma classe main Java roda, com os seus perfis ativos e os dados ao vivo ativados (veja [Spring Boot](/docs/spring-boot#running-a-spring-boot-app)) |
| Script Python | um arquivo `.py` com o Python do projeto (veja [Scripts Python](/docs/python#running)) |
| Módulo Python | um módulo pelo nome, como `python -m app.main` faz, a partir da raiz do projeto |
| Script de shell | um script com o interpretador que o seu shebang indica (ou `bash`), a menos que **Interpretador** esteja definido |
| Script Node.js | um arquivo `.js` ou `.ts` com o Node.js |
| Script Groovy | um arquivo `.groovy` com `groovy`, no JDK da configuração; os seus argumentos da JVM vão para `JAVA_OPTS` |
| Arquivo Kotlin | um script `.kts` com `kotlinc -script`, ou um programa `.kt` compilado e executado com `java -jar`, no JDK da configuração |
| Script Clojure | um arquivo Clojure com a ferramenta que [Executar arquivo escolhe](/docs/clojure#running), no JDK da configuração; os seus argumentos da JVM vão para a JVM do programa (argumentos `-J` para o Clojure CLI, `JVM_OPTS` para o Leiningen) |
| Scala (Scala CLI) | um arquivo `.scala` ou `.sc` com o Scala CLI, no JDK da configuração; os seus argumentos da JVM são passados como `--java-opt` |
| Programa C / Programa C++ | um arquivo C ou C++, compilado da forma como Depurar o compila: o seu projeto CMake ou Make, ou o arquivo sozinho com `cc` ou `c++` |
| Programa Go | o pacote de um arquivo Go (ou o arquivo sozinho fora de um módulo); um arquivo de teste executa todos os seus testes |
| Programa Rust (Cargo) | o pacote Cargo de um arquivo Rust; um arquivo de teste executa todos os seus testes |
| Programa Dart (dart ou flutter) | um arquivo Dart com `dart run`, ou com `flutter run` em uma aplicação Flutter, como [Executar arquivo](/docs/dart#running) o executa |
| Alvo make | um alvo em um makefile |
| Script npm | um script nomeado do `package.json`, executado com o gerenciador de pacotes do projeto |

Uma configuração C, C++, Go, Rust ou Dart indica um arquivo de código e o compila da
forma como Depurar faz; depois, Executar inicia o programa no console de execução (ou em uma
aba do Terminal) e Depurar o inicia com o CodeLLDB (o GDB quando ele é o depurador de C e C++),
o Delve ou o depurador do SDK do Dart. Ambos usam os argumentos, as variáveis de ambiente, o diretório
de trabalho e o passo antes do lançamento da configuração; um diretório de trabalho vazio é a pasta que Depurar
usa para o arquivo. Essas configurações compilam e rodam apenas neste computador,
não em um host remoto, em um contêiner ou em uma implantação, e Executar em um arquivo Go
de um pacote que não é `main` avisa que o arquivo não tem programa para executar.

O formulário **mostra apenas os campos que o tipo selecionado usa**. Uma classe main Java
não tem o campo Script / alvo; uma configuração Python, Node.js, de shell, Make ou npm
não tem Classe principal, Módulo, Argumentos da JVM nem JDK, e uma Groovy,
Clojure ou Scala mantém apenas Argumentos da JVM e JDK desses. Um campo oculto
mantém o seu valor, então mudar o tipo e voltar não perde nada. Um arquivo Python,
Node.js, de shell, Groovy, Clojure ou Scala pode ser escolhido com **Procurar…**
ao lado de Script / alvo;
um script dentro do projeto é salvo de forma relativa à raiz do projeto. Uma configuração
Clojure sem diretório de trabalho roda na pasta do seu projeto. Em uma
configuração npm, **Procurar…** lista os scripts do `package.json`.

Uma configuração de classe main Java tem **Procurar…** ao lado de **Classe principal**: escolha um
arquivo `.java` e o seu nome de classe totalmente qualificado é preenchido, então
`src/main/java/test/App.java` dá test.App. O nome vem de um método `main`
que o arquivo declara, ou então do pacote e do nome do arquivo. Uma
configuração ainda chamada "Nova configuração", ou com o nome da classe que
iniciava antes, é renomeada com o nome da nova classe; um nome que você digitou é mantido.

Uma configuração **Script Node.js** tem **Script**, **Opções do Node.js** (como
`--max-old-space-size=4096`), **Node.js**, argumentos do programa e
ambiente. Se ficar vazio, o **Node.js** é escolhido da forma como Executar o escolhe (veja
[Scripts Node.js](/docs/javascript-typescript#running)), e um diretório de trabalho vazio é a
pasta do pacote, a mais próxima com um `package.json`. Um caminho de **Node.js** que
não existe interrompe a execução com uma mensagem que o indica, e a
configuração abre para que você possa corrigi-lo. **Antes do lançamento** pode executar um comando
primeiro, como `npm run build`.

Uma configuração **Script npm** executa `<manager> run <name>`, com os seus argumentos
depois de `--`. O gerenciador é o que o projeto usa (npm, pnpm, yarn ou bun), como
na janela [Scripts do pacote](/docs/build-tools#npm-and-other-package-managers),
então um membro de um workspace pnpm também executa o pnpm. O comando npm definido em
Configurações → Ferramentas de compilação só se aplica quando indica esse mesmo gerenciador, ou é um
script wrapper. Um script do pacote também executa os seus scripts `pre` e `post`, então
Executar e Depurar em uma configuração npm primeiro pedem que você
[confie na pasta](/docs/trusted-folders), como a janela Scripts do pacote
faz; recusar não executa nada.

Uma configuração de shell também tem **Interpretador** e **Opções do interpretador**.
Se ficarem vazios, o shebang do script decide (veja [Scripts de shell](/docs/shell#running));
definidos, eles o substituem, por exemplo `/opt/homebrew/bin/bash` com `-eu`. Opções
sozinhas mantêm o interpretador do shebang e substituem as suas opções.

Uma configuração de script ou módulo Python também os tem. **Interpretador** indica o
Python desta configuração (um caminho relativo à raiz do projeto, como
`.venv-311/bin/python`, funciona); se ficar vazio, o Python do projeto o executa, escolhido
como descrito em [Scripts Python](/docs/python#running). **Opções do interpretador** vão
entre o interpretador e o script, por exemplo `-X dev -W error`. Uma configuração de módulo
Python recebe o nome do módulo em Script / alvo, a parte depois de
`python -m` (por exemplo app.main).

As configurações de script e make **não precisam de servidor de linguagem**.
Todos os tipos, exceto script de shell e alvo make, podem ser depurados: Java, script e
módulo Python, script Node.js, script npm, Groovy, Kotlin, Clojure, Scala,
C, C++, Go, Rust e Dart. Uma configuração Node.js
ou npm é depurada da forma como Executar a inicia, com o mesmo Node.js,
gerenciador de pacotes, pasta e ambiente (veja
[Depurar JavaScript e TypeScript](/docs/javascript-typescript#debugging)).
Depurar uma configuração Node.js ou npm de um projeto remoto ainda não é
suportado. Depurar em qualquer outro tipo avisa isso. Para uma configuração de shell, ele diz para
abrir o seu script Bash e [depurá-lo ali](/docs/shell#debugging), ou para usar
[Executar com rastreio](#run-with-trace).

### O seletor da barra de ferramentas

A barra de ferramentas tem uma lista suspensa de configurações com **Executar**, **Depurar** e **Parar**
ao lado; a sua escolha é lembrada entre reinícios. A lista termina com
**Editar configurações…**, que abre a janela separada Configurações de execução
com a configuração que você tinha selecionado já escolhida. A mesma janela está
disponível como **Executar: Editar configurações de execução…** (`run.editConfigs`).

Sem nenhuma configuração selecionada, a lista indica a última execução, como
*HelloApp (última execução)* depois de um ▶ no gutter, e o seu botão **Executar** a inicia
de novo, como **Executar: repetir última** (`run.rerun`) faz. Salve-a com **Executar: Salvar configuração
de execução…** para mantê-la.

Iniciar um arquivo ou uma configuração sempre abre e dá foco à janela de ferramentas
**Executar**. Se esse processo já está ativo, Executar traz de volta o seu console existente
em vez de esconder a saída útil atrás de uma mensagem de ocupado.

O grupo só aparece em uma janela de projeto em que você poderia iniciar algo: um
arquivo de build Maven, Gradle, npm, Cargo ou Go *dentro* do projeto, ou um makefile
na sua raiz. Qualquer coisa que você já salvou mantém o grupo visível
de qualquer forma, porque uma configuração só precisa de um método `main`, e uma pasta Java
simples pode conter um. Os comandos da paleta funcionam em qualquer projeto de qualquer forma. A
janela sem projeto nunca mostra o grupo, e os seus comandos de configuração de execução dizem
para abrir um projeto.

Cada configuração também **se torna um comando real**, então aparece na paleta
pelo nome e pode receber um atalho de teclado próprio em Configurações → Mapas de teclas, da
mesma forma que as [macros](/docs/macros) salvas e as
[ferramentas externas](/docs/external-tools) funcionam.

### Um passo antes do lançamento

Uma configuração pode indicar um comando a executar primeiro, como um build ou uma etapa
de geração de código. Uma
**saída diferente de zero cancela o início**, então um binário desatualizado nunca é executado por acidente.
O passo roda no diretório de trabalho da configuração; para um script Python
com um diretório vazio, ele roda na raiz do projeto. O passo de uma configuração Java
sempre roda na raiz do projeto, qualquer que seja o diretório de trabalho, porque ele é
normalmente um build.

O passo pode indicar uma ferramenta de compilação em vez de um programa: `maven:compile` ou
`gradle:compileJava` executa esse objetivo ou tarefa pelo próprio Maven ou
Gradle do projeto (o seu wrapper depois de confiável, o comando personalizado, senão a ferramenta no seu
`PATH`), resolvido no momento da execução, para que a configuração salva não congele um
comando que fica desatualizado quando o seu Maven muda de lugar. Um projeto gerado por
[Novo projeto Maven](/docs/maven#new-maven-project) guarda `maven:compile`
e deixa o diretório de trabalho vazio, o que significa a raiz do projeto. Uma configuração
Java salva compila e roda no módulo a que pertencem o seu nome de projeto (o
`artifactId` do pom) ou o arquivo-fonte da sua classe principal, qualquer que seja o arquivo
ativo quando você a executa.
Uma configuração Java com um passo próprio executa esse passo em vez do
build automático antes de um início.

### Executar em uma aba do Terminal

A opção **Console** de uma configuração, **Executar em uma aba do Terminal**, executa o seu
programa na janela de ferramentas [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
em vez do console de execução. Use-a para programas que desenham na
tela, leem teclas isoladas ou pedem uma senha, que precisam de um terminal real.
Funciona com todos os tipos, neste computador, no host do projeto e no seu
contêiner ou distribuição WSL.

- **O passo antes do lançamento** continua rodando primeiro no console de execução.
- **A aba** recebe o nome da configuração. Quando o programa termina, ela
  continua aberta, com o código de saída do programa no canto, e a barra de status também informa
  o código de saída. Fechar a aba enquanto o programa roda pede confirmação antes.
- **As ferramentas próprias do console de execução não se aplicam.** Os links de stack trace, o chip
  de runtime, Terminar entrada e Parar pertencem ao console. Repetir repete a última execução
  que usou o console, então depois de uma execução no terminal ele fica indisponível até a
  próxima execução no console.

### Compartilhá-las com a sua equipe

| Ação | Comando |
| --- | --- |
| Gravá-las no projeto | `run.exportConfigs` |
| Mesclar de volta as do projeto | `run.importConfigs` |

**Exportar configurações para o projeto** as grava em
`.editora/run-configurations.json` dentro do projeto, onde podem ser
incluídas em commits junto com as [configurações incluídas no projeto](/docs/workspace).
**Importar** as mescla de volta **pelo nome**, então importar duas vezes não duplica nada, e
uma edição de um colega atualiza uma configuração em vez de duplicá-la.

#### O que o arquivo contém

Exportar grava todas as configurações da janela, e as
[implantações](/docs/deployments#sharing-them) do projeto, substituindo o arquivo. É
JSON simples, um objeto por configuração:

```json
{
  "configurations": [
    {
      "name": "App",
      "type": "java",
      "mainClass": "com.example.App",
      "args": "--port 8080",
      "vmArgs": "-Xmx512m",
      "env": "LOG_LEVEL=debug",
      "beforeLaunch": "maven:compile"
    },
    {
      "name": "serve.py",
      "type": "python",
      "target": "scripts/serve.py",
      "workingDir": ""
    }
  ]
}
```

`type` é `java`, `python`, `python-module`, `shell`, `make`, `npm`, `node`,
`groovy`, `kotlin`, `scala`, `clojure`, `c`, `cpp`, `go`, `rust` ou `dart`. Um campo omitido fica vazio, e um
campo vazio significa o padrão descrito acima. Os caminhos relativos em `target` e
`workingDir` são relativos à raiz do projeto.

Antes de fazer o commit:

- **Os caminhos da máquina também viajam.** Um JDK (`jdkHome`), um caminho de interpretador ou de Node.js
  (`interpreter`) ou o arquivo de chave de uma implantação é gravado como você o definiu,
  então um caminho que só existe no seu computador falha no de um colega. Deixe-os
  vazios para usar o padrão de cada máquina. Um interpretador Python também pode ser
  um caminho relativo à raiz do projeto, como `.venv/bin/python`.
- **Os valores de ambiente são gravados como digitados.** Mantenha os segredos fora de uma
  configuração que você compartilha.
- **Um arquivo que não pode ser lido conta como vazio.** Uma edição manual que quebra o
  JSON faz Importar dizer que não há configurações compartilhadas, em vez de
  indicar o erro. As chaves desconhecidas são ignoradas.

### Criá-las e editá-las

A janela **Configurações de execução** (`run.editConfigs`, ou **Editar
configurações…** na lista suspensa da barra de ferramentas) é um editor mestre-detalhe para a
lista, e
**Executar: Salvar configuração de execução…** cria uma a partir da paleta;
**Executar: Configuração de execução…** executa uma e **Executar: Excluir configuração de execução…**
remove uma.

![A janela Configurações de execução com uma entrada hello.py na lista e o seu formulário: Nome, Tipo (Script Python), Script, Interpretador, Opções do interpretador, Argumentos do programa, Diretório de trabalho, Ambiente, Antes do lançamento, Console e Executar em](/screenshots/docs/run-configurations.png "Adicionar parte do arquivo aberto: aqui, uma configuração de script Python, preenchida a partir de hello.py.")

**Adicionar** (`run.addConfig`) parte do arquivo que você está olhando em vez de uma
entrada vazia. Para um script Python, Node.js ou de shell ativo, ele adiciona uma configuração
desse tipo para o script, com o nome do arquivo; um arquivo C, C++, Go ou Rust recebe
também uma configuração do seu tipo. Com um makefile à frente, Adicionar cria uma configuração **Alvo
make**, e com um `package.json`, uma **Script npm**, cada uma definida
para rodar na pasta desse arquivo. Um arquivo Python, de shell, Node.js, Groovy, Kotlin, Scala ou
Clojure que ainda não foi salvo também recebe uma configuração do seu tipo, e um
arquivo que nenhum tipo inicia (uma nota, um arquivo C#) recebe uma Java. A caixa **Tipo** mostra
cada tipo com o ícone que os seus arquivos levam nas abas e na árvore Projeto. Para um arquivo Java, ele
preenche a classe principal a partir do arquivo Java ativo (ou da que o seu build Gradle
declara como `mainClass`, `mainClass.set(…)` ou o antigo `mainClassName`), dá à
configuração o nome dessa classe e coloca o cursor no campo que ainda
precisa de você. Adicionar duas vezes a partir do mesmo arquivo dá "App" e "App (2)", em vez de
duas entradas com o mesmo nome.

**Executar: Salvar configuração de execução…** salva a classe principal do arquivo Java ativo, ou o
script Python, Node.js ou de shell ativo, com os argumentos do programa do arquivo. Para
um script, Adicionar e Salvar gravam em **Diretório de trabalho** a pasta em que o seu ▶ do gutter o executa,
para que a configuração rode exatamente como o ▶ faz. Ele fica vazio quando
essa pasta é a raiz do projeto, e para um script Node.js, que roda a partir da
pasta do seu pacote.

Executar uma configuração **incompleta** abre o seu formulário no campo que você precisa
preencher, em vez de indicar o problema e deixar você procurá-lo. Os argumentos da JVM
e as variáveis de ambiente valem tanto para Executar quanto para Depurar. Antes de uma configuração
de script rodar, o Editora salva esse script se ele tiver edições não salvas em qualquer
aba.

Uma configuração salva não depende de qual aba está à frente: qualquer arquivo Java aberto
no projeto serve, e ela só informa um erro quando não há nenhum.
