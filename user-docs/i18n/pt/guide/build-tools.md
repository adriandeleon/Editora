---
title: Ferramentas de compilação
description: "Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, o Clojure CLI, Leiningen e Babashka ganham cada um uma janela de tarefas no estilo do IntelliJ, que transmite a saída para um console Saída compartilhado."
source: 3e07b8f857c6
---

Cada ferramenta de compilação detectada ganha a sua própria **janela de tarefas** (a sua faixa aparece
quando o arquivo marcador da ferramenta está presente, encaixada à direita por padrão): uma
árvore navegável dos objetivos, scripts ou alvos da ferramenta, com uma mini barra de ferramentas
(Executar / Recarregar / Parar / Executar personalizado…).
Um clique duplo ou Enter executa uma tarefa, e a saída é transmitida para a janela compartilhada **Saída**,
que tem **uma aba por ferramenta** (criada na primeira execução e
selecionada enquanto ela roda), para que dois builds rodando ao mesmo tempo fiquem em abas separadas
em vez de se misturarem. Um popup de ações pesquisável também está disponível na
paleta (`<tool>.showActions`, por exemplo *Maven: mostrar ações*). `tool.<tool>` abre
a janela de tarefas; `tool.buildOutput` abre o console Saída. Ele fica **ativado por
padrão**, e cada ferramenta fica inerte até o seu arquivo marcador ser encontrado.

O console contém mais do que a saída dos builds. Ao lado de uma aba por ferramenta de compilação, ele
tem uma aba **CI** para um [log de GitHub Actions com falha](/docs/github), e uma aba
**Git** e outra **GitHub** com a transcrição dos comandos `git` / `gh` que o
Editora executou em seu nome, cada um com a sua saída, o código de saída e a duração.

Enquanto um build roda, um indicador gira ao lado do seu status e no título da sua aba,
para que um build em uma aba que você não está olhando continue mostrando que está rodando; uma aba **Git**
gira enquanto um clone é transmitido. Em **Resultados dos testes**, o indicador também cobre
a etapa de compilação antes de o primeiro teste informar o resultado.

| Ferramenta | Marcador | Ações |
| --- | --- | --- |
| Maven | `pom.xml` | Fases do ciclo de vida, perfis (três estados: desativado, `-P`, `-P!id`, com a condição que ativa cada um), os objetivos vinculados de cada plugin e a sua lista completa de objetivos, um botão *Reactor* em um módulo, uma seção *Projetos* quando os arquivos de build ficam abaixo da raiz, e *Executar personalizado…* |
| npm (a janela **Scripts do pacote**) | `package.json` | Uma entrada por nome em `scripts`, mais `install` / `ci` |
| Cargo | `Cargo.toml` | Subcomandos padrão, alvos `[[bin]]` / `[[example]]` e um botão `--release` |
| Go | `go.mod` / `go.work` | Subcomandos padrão sobre o módulo inteiro |
| Gradle | `build.gradle[.kts]` | Tarefas comuns, mais *Carregar todas as tarefas…* |
| sbt | `build.sbt` | Tarefas comuns (`compile`, `test`, `run`, `clean`, `package`, …), mais *Carregar todas as tarefas…*: `compile`, `test` e `run` de cada subprojeto |
| Mill | `build.mill` (ou um `build.sc` do Mill 0.x) | `__.compile`, `__.test`, `clean` e `resolve _`, mais *Carregar todas as tarefas…*: `compile` e `run` de cada módulo, e cada módulo de teste |
| Scala CLI | `project.scala` | `compile`, `run`, `test`, `package`, `fmt` e `clean` sobre a pasta do projeto |
| Clojure CLI | `deps.edn` | Os aliases que executam algo (`-M:test`, `-X:build`, `-T:build`), mais preparar (`-P`), `deps tree`, `deps list` e o classpath |
| Leiningen | `project.clj` | `run`, `test`, `check`, `compile`, `jar`, `uberjar`, `install`, `deps`, `clean` |
| Babashka | `bb.edn` | Cada tarefa de `:tasks` (`bb run <task>`), mais `bb tasks` |

Maven, Gradle e Mill preferem o lançador do próprio projeto, `./mvnw` / `./gradlew` /
`./mill`, recorrendo a `mvn` / `gradle` / `mill` no seu `PATH`. O sbt
executa `sbt`, e o Scala CLI `scala-cli`, a partir do seu `PATH`; o sbt executa cada tarefa como um
único comando em lote (`sbt compile`), o que com o sbt 2 inicia o servidor do sbt em
segundo plano e o mantém para a próxima tarefa. *Carregar todas as tarefas…* executa a ferramenta uma vez
para listar o build (`sbt projects`, `mill resolve __.compile`), o que leva
algum tempo na primeira vez. Um projeto `package.json` usa o seu próprio gerenciador de pacotes
(npm, pnpm, yarn ou bun); veja
[npm e outros gerenciadores de pacotes](#npm-and-other-package-managers).

Um build executa código fornecido pelo repositório, com os seus privilégios, além da
tarefa que você escolhe: um `./mvnw`, `./gradlew` ou `./mill` incluído, os plugins do pom
e os arquivos em `.mvn/`, cada script de build do Gradle, o `build.sbt` e o
`project/` do sbt e o `build.mill` do Mill (Scala que o build compila e executa),
o `project.clj` do Leiningen e os seus plugins, o `:init` e o
`:depends` de uma tarefa do Babashka, as opções da JVM que um alias do `deps.edn` adiciona (como um `-javaagent`),
os scripts `build.rs` e as macros procedurais do Cargo, as macros e os plugins
do compilador que uma compilação do Scala CLI executa, e os scripts `pre` e `post`, os hooks de instalação
do npm e um yarn que o repositório inclui por meio do `yarnPath` do `.yarnrc.yml`. Por isso
o **primeiro build de qualquer tipo** em uma pasta em que você não confiou pergunta uma vez,
quer ele vá executar o lançador do repositório ou o seu próprio `mvn`, `sbt`,
`mill`, `lein`, `cargo` ou `npm`. O aviso **Confiança do espaço de trabalho** lista o que
encontrou: o script lançador, as coordenadas dos plugins do pom (os oito primeiros, depois
"e mais *n*"), os arquivos de `.mvn/`, os scripts de build do Gradle, os arquivos de build do sbt e do Mill
com um meta-build `mill-build/`, os arquivos de opções do lançador
(`.jvmopts`, `.sbtopts`, `.mill-jvm-opts`, `.lein-classpath`), as configurações do Cargo e
do gerenciador de pacotes (`.cargo/config.toml`, `rust-toolchain.toml`,
`.npmrc`, `.yarnrc.yml`, `.pnpmfile.cjs`), e um
`.editora/settings.json` do projeto que substitui o comando de build, com o comando que ele
define. A confiança é lembrada
para a pasta que inclui o wrapper, senão para o projeto aberto, e para as
pastas dentro dela; um módulo nunca cobre em silêncio um script um nível acima. O
cabeçalho da janela de tarefas mostra **Confiável** ou **Ainda sem confiança**, com um
botão **Revogar**. A mesma pergunta aparece antes de *Carregar todas as tarefas…*, de Resultados dos testes,
do build antes de Executar e Depurar, de Executar e Depurar em um arquivo de um projeto Leiningen,
`deps.edn`, `bb.edn` ou Scala CLI ou de um build sbt ou Mill, de uma
[configuração de execução](/docs/run-debug#what-a-configuration-can-launch) npm, e
do recurso ao classpath do Maven. Recusar cancela a execução; nada mais discreto roda
no lugar. Revise ou revogue a confiança em
[Pastas fidedignas](/docs/trusted-folders). Só os builds Go não
perguntam: `go build` nunca executa o código de um módulo, e `go run` e `go test`
o executam porque essa é a tarefa que você escolheu.

Escolha o JDK usado pelo Maven em **Configurações → Ferramentas de compilação → JDK padrão**.
O seletor encontra os JDKs instalados nos locais padrão da plataforma e por meio de SDKMAN, asdf, mise, Jabba e instalações gerenciadas pela JetBrains;
**Padrão do sistema** continua usando `JAVA_HOME` / `PATH`. A escolha fornece tanto o
`JAVA_HOME` quanto o executável `java` correspondente às tarefas do Maven, à resolução
do classpath do Maven, a Executar e Depurar em Java e aos comandos antes do lançamento, e o mesmo JDK
roda o sbt, o Mill, o Scala CLI e Executar e Depurar em Scala, o Maven do assistente
[Novo projeto Maven](/docs/maven#new-maven-project) e o
[servidor Maven do `pom.xml`](/docs/xml#pomxml-and-the-maven-server).
Um arquivo Java sem ferramenta de compilação (um arquivo avulso, ou uma pasta de projeto sem
`pom.xml` nem build Gradle) também é executado e depurado nele, e ele é o JDK padrão
do [servidor de linguagem Java](/docs/java#language-server): o
JDK para o qual ele compila esses arquivos, do qual mostra as fontes do JDK e no qual roda as importações
do Gradle. Com **Padrão do sistema**, eles usam o `java` do seu `PATH`. Uma alteração do
JDK padrão chega de imediato a um servidor de linguagem em execução, sem reinício.
Uma configuração de execução salva pode substituí-lo para um projeto ou uma execução. Com
**Padrão do sistema** e sem `JAVA_HOME`, o programa que um Executar do Maven inicia usa o
`java` do seu `PATH`, que pode não ser a versão com que o Maven compilou.
O comando antes do lançamento de uma configuração de execução Java roda na raiz do projeto,
qualquer que seja o diretório de trabalho da configuração, para que um passo `mvn compile` ou
`gradle classes` encontre o arquivo de build.

## O JDK, o Maven, o Gradle, o sbt e o GraalVM do projeto

Um projeto pode indicar o seu próprio JDK, Maven, Gradle, sbt e GraalVM, para que todos que
o abrem compilem com as mesmas versões. O Editora os lê, nesta ordem para
cada ferramenta:

1. **As configurações de projeto do Editora** (`toolchain` em `.editora/settings.json`),
   aplicadas apenas em uma [pasta confiável](/docs/trusted-folders).
2. **Os arquivos do projeto**, da forma como o [jkit](https://jkit-project.dev/) os lê:
   `jkit.toml` (ou `.jkit.toml`), ou então `.sdkmanrc`, `.tool-versions`
   (asdf, mise) e `.java-version` em conjunto. Quando o jkit está instalado, o Editora
   pergunta ao próprio jkit (`jkit status`), para que o editor, os seus shells e a CI concordem;
   sem o jkit, o Editora lê o `.sdkmanrc`.
3. A sua própria escolha em Configurações (o **JDK padrão** acima), senão o `PATH`.

O JDK encontrado desta forma roda Executar e Depurar em Java, os builds Maven e Gradle e o
servidor de linguagem Java; o Maven, o Gradle ou o sbt roda os builds desse projeto quando ele
não tem wrapper. As versões são procuradas entre o que o jkit e o SDKMAN instalaram
e todos os outros JDKs da máquina. Quando o projeto indica um que não está
instalado, a linha de status avisa isso uma vez; **Toolchain Java: Instalar as ferramentas
do projeto** (`toolchain.installProjectTools`) o instala com `jkit sync`.

**Toolchain Java: Definir o JDK do projeto…** (e Maven, Gradle, sbt, GraalVM) escolhe uma
instalação e pergunta onde guardar a escolha: `jkit.toml` (escrito por `jkit pin`,
lido pelo jkit em qualquer lugar), `.sdkmanrc` ou as configurações de projeto do Editora. Um novo
`jkit.toml` substitui, para o jkit, o `.sdkmanrc`, o `.tool-versions` e o
`.java-version` da pasta, então as versões que eles fixavam são copiadas para ele antes.
Escolher **O meu (Configurações), não o do projeto** remove a escolha do projeto dos três.

### jkit

O [jkit](https://jkit-project.dev/) instala e alterna JDKs, Maven, Gradle e
sbt. O Editora o controla pela sua saída `--json`: cada comando do jkit está na
paleta de comandos em **Toolchain Java**, e em **Ferramentas ▸ Toolchain Java**.
Eles ficam ativos na janela sem projeto e em um projeto em que foi encontrado Maven, Gradle,
sbt, Mill, Scala CLI ou um build Clojure; em qualquer outro projeto ficam
acinzentados.

| Comando | jkit |
| --- | --- |
| Instalar um JDK / GraalVM / Maven / Gradle / sbt com o jkit… | `jkit search`, `jkit install` |
| Sincronizar o projeto com o jkit | `jkit sync` (primeiro uma simulação; builds que o jkit não consegue verificar só se você disser) |
| Mostrar o status do jkit | `jkit status`: a versão fixada de cada ferramenta, o que ele escolhe e as dicas do jkit |
| Atualizar as instalações do jkit | `jkit upgrade` (o build mais recente de cada versão instalada) |
| Mostrar as instalações do jkit… / Definir o padrão do jkit… / Remover uma instalação do jkit… | `jkit list`, `jkit use --global`, `jkit remove` |
| Remover builds antigos do jkit… | `jkit prune` |
| Configurações do jkit… / Definir o fornecedor de JDK ou GraalVM padrão do jkit… / Ativar/desativar a troca do jkit no cd | `jkit config` |
| Verificar a configuração (e a rede) do jkit | `jkit doctor` |
| Adicionar o jkit ao meu shell… | `jkit hook --install` |
| Atualizar o jkit | `jkit self-update` |

**Configurações → Ferramentas de compilação → jkit** define o programa jkit (vazio encontra o `jkit` no
`PATH`), mostra se ele foi encontrado e tem links para **Configurações do jkit…** e
**Verificar configuração**. As configurações próprias do jkit (os fornecedores padrão, a troca no `cd`)
ficam no `~/.jkit/config.toml` do jkit; um valor definido por uma variável de ambiente
prevalece ali e é mostrado, mas não pode ser alterado. A seção Ferramentas de compilação
do [Doctor](/docs/doctor) tem uma linha do jkit com o primeiro problema que `jkit doctor` encontra.
O Editora precisa do jkit 0.4.0 ou mais recente para as suas configurações e para **Atualizar o jkit**; um jkit
mais antigo avisa isso.

Em um [projeto remoto](/docs/remote#allowing-a-host-to-run-commands), os builds e as execuções de testes de Maven,
Gradle, npm, Cargo e Go começam no host, pela mesma
conexão SSH, com a saída e Parar como em um build local (o console Saída
não aceita entrada: um build não é interativo). Os wrappers são procurados no
host, e o Java é o do próprio host (ou a **Pasta do JDK** definida para esse host em
Configurações → Remoto), nunca o JDK padrão local. Um comando **Maven** também pode ser definido
ali por host, ao lado da pasta do JDK, para um host cujo `PATH` encontra o
`mvn` errado ou nenhum.

Um projeto cujas ferramentas [rodam em um contêiner](/docs/remote#tools-in-a-container)
ou, no Windows, [em uma distribuição WSL](/docs/remote#tools-in-wsl-windows) executa
ali os seus builds e as suas execuções de testes da mesma forma, com os wrappers, o Java e o
ambiente encontrados lá dentro. O wrapper executado ali é o `./mvnw` ou
`./gradlew` POSIX, também quando o próprio Editora roda no Windows.

A detecção analisa o arquivo marcador diretamente, sem chamar o shell e sem nenhuma
dependência nova, então é instantânea e funciona offline. Ative ou desative cada uma em **Configurações → Ferramentas
de compilação**.

O cartão de cada ferramenta ali tem um campo **Comando personalizado** com **Procurar…** e uma
linha **Detectado** para o programa que uma execução usa quando o projeto não tem wrapper:
o comando personalizado, ou então o comando da própria ferramenta. Por exemplo *mvn: encontrado
(/usr/bin/mvn)* ou *gradle: não encontrado*. Um comando personalizado escrito errado ainda é salvo;
a linha mostra que ele não foi encontrado. Abaixo dela, **Projeto** diz se o
projeto do arquivo ativo usa a ferramenta e, para o Maven e o Gradle, qual programa um
build dele realmente executa: *./mvnw (confiável)*, *./mvnw (ainda sem confiança)*, *mvn
no PATH*, ou o comando personalizado. A seção Ferramentas de compilação do [Doctor](/docs/doctor)
diz o mesmo. A linha do comando fica acinzentada enquanto essa ferramenta está desativada.

A mesma página tem **Compilar antes de Executar e Depurar** (ativado): em um projeto Maven ou Gradle,
Executar, **Depurar: Depurar classe principal…** e Depurar em uma configuração de execução primeiro
compilam com a ferramenta de compilação (`compile` ou `compileJava`, ou a variante de teste para
uma classe em `src/test`), como descrito em
[Executar a classe principal de um projeto](/docs/run-debug#running-a-projects-main-class).
Uma configuração de execução com o seu próprio passo antes do lançamento executa esse passo no lugar.
Desative a opção e Executar inicia o que houver em `target/classes`, enquanto Depurar compila
com o servidor de linguagem Java.

Depurar em um arquivo (**Depurar: Iniciar / Continuar** em um arquivo Java, ou o
Depurar ▶ do gutter) sempre compila com o servidor de linguagem Java, e para em erros de
compilação. Em um
projeto Gradle, o servidor de linguagem escreve as suas classes em `bin/` na pasta
do projeto, então adicione `bin/` ao seu `.gitignore`. Os daemons do Gradle que ele inicia para
as suas importações param após 10 minutos ociosos.

## Clojure

Um `deps.edn` ganha uma janela de tarefas **Clojure CLI**. Um alias com `:main-opts` é
listado como `-M:<alias>`, um com `:exec-fn` como `-X:<alias>`, e um com apenas
`:ns-default` como a ferramenta `-T:<alias>`; um alias que só adiciona dependências ou
caminhos não executa nada por si só e não é listado. Os comandos do próprio CLI vêm em seguida:
baixar as dependências (`clojure -P`), imprimir a árvore e a lista de dependências,
e imprimir o classpath.

Um `project.clj` ganha uma janela **Leiningen** com as tarefas `lein` comuns. Um
`project.clj` é código Clojure, então os seus aliases e as tarefas dos seus plugins não são
lidos; execute-os com *Executar personalizado…*.

Um `bb.edn` ganha uma janela **Babashka** com uma entrada por tarefa do seu `:tasks`,
na ordem do arquivo, executada como `bb run <task>`. As tarefas privadas (um nome que começa com `-`)
ficam de fora, como `bb tasks` as deixa de fora.

As três ferramentas executam `clojure`, `lein` e `bb` a partir do seu `PATH`, ou o comando
personalizado dos seus cartões em Configurações. As suas tarefas de teste são transmitidas para o console Saída;
a janela Resultados dos testes não lê a saída dos executores de testes do Clojure. Executar e
depurar um único arquivo Clojure é explicado em
[Arquivos Clojure](/docs/clojure#running).

## npm e outros gerenciadores de pacotes

Os scripts do `package.json` estão na janela de ferramentas **Scripts do pacote**
(`tool.npm`). Cada linha mostra o nome de um script; passe o mouse sobre ela para ver o comando que ele
executa. Execute um com um clique duplo ou Enter. Os scripts rodam como
`<manager> run <name>`, em que o gerenciador é o que o projeto usa:

1. o campo `packageManager` do `package.json` (por exemplo `"pnpm@9.12.0"`);
2. senão o lockfile: `pnpm-lock.yaml` → pnpm, `yarn.lock` → yarn, um lockfile
   `bun` → bun;
3. senão o npm.

Em um **workspace** (um monorepo), um pacote membro não tem lockfile próprio, então
o Editora sobe até a raiz do workspace que tem o campo `packageManager`,
o lockfile ou um `pnpm-workspace.yaml`, e para na raiz do projeto. Um membro
de um workspace pnpm executa portanto o pnpm, não o npm, e nunca recebe a oferta de
`npm install`. `install` a partir de um membro roda na pasta do membro; o pnpm, o yarn
e o npm 7 ou mais recente encontram a raiz do workspace sozinhos. As configurações de execução
do tipo npm usam o mesmo gerenciador.

Os seus comandos são **Scripts do pacote: mostrar ações** (`npm.showActions`),
**Scripts do pacote: executar tarefa personalizada…** (`npm.runCustom`), **Scripts do pacote:
parar** (`npm.stop`), **Scripts do pacote: repetir última execução** (`npm.rerunLast`) e
**Scripts do pacote: atualizar package.json** (`npm.refresh`). **Exibir: Alternar
Scripts do pacote** (`view.toggleNpmSupport`) ativa ou desativa a janela, o seu popup de ações
e a sua aba em Saída.

O cartão **Node.js** em **Configurações → Ferramentas de compilação**, logo
acima do cartão npm, tem o campo **Node.js**: o Node.js para Executar, os scripts npm,
Depurar, os servidores de linguagem e os scripts HTTP. Se ficar vazio, o Editora usa o `node`
do seu `PATH`. O `.nvmrc` ou o `.node-version` de um projeto prevalece sobre o campo
quando o nvm tem essa versão (veja
[Qual Node.js roda](/docs/javascript-typescript#running)). O cartão pode ser editado
enquanto a depuração de JavaScript está desativada.

O cartão npm da mesma página indica o gerenciador
que o projeto ativo usa e por quê, por exemplo *pnpm (pnpm-lock.yaml)*. O seu
**Comando personalizado** só se aplica quando indica esse mesmo gerenciador, ou é um
script wrapper seu; um comando personalizado `npm` não faz um projeto pnpm ou yarn
executar o npm.

A janela sempre mostra o próprio `package.json` do projeto: abrir um arquivo dentro de
`node_modules` não a faz mudar para os scripts dessa dependência.

![package.json aberto ao lado da janela de ferramentas Scripts do pacote: raiz do build npm, um campo de filtro, a seção Scripts com start, build, test e lint, e uma seção Comuns com install e ci](/screenshots/docs/package-scripts.png "Scripts do pacote lista os scripts do package.json do projeto, mais install e ci; um clique duplo executa um.")

**Quando algo está faltando,** o console Saída diz como resolver em vez de
mostrar um erro do Java:

- um npm ausente diz para instalar o Node.js (o npm vem com ele);
- um pnpm ou yarn ausente diz qual arquivo o pediu, e para executar
  `corepack enable` (o corepack vem com o Node.js) ou instalá-lo;
- um bun ausente diz para instalá-lo a partir de bun.sh;
- um script que falha enquanto o pacote não tem `node_modules` sugere executar
  `<manager> install` primeiro;
- um `package.json` que não pode ser lido diz onde está o erro.

As execuções são transmitidas para a aba **Scripts do pacote** da janela Saída, que mostra
as cores que o script imprime e o Node.js em que ele roda, como
**Node.js 24.18.1**. A aba, e o console de execução de uma configuração de script
npm, começam com a linha de comando executada, e a barra de status indica
o gerenciador que rodou, por exemplo *pnpm terminou com sucesso*.

Os scripts usam o mesmo Node.js que [Executar](/docs/javascript-typescript#running): a
pasta desse Node.js vem primeiro no `PATH` do script, e o npm ao lado dele é o que roda.
Assim, o `node` que os próprios comandos de um script chamam também é o mesmo Node.js. Parar
primeiro envia Ctrl+C (SIGINT), para que o script e os seus processos filhos possam fazer a
limpeza.

## Mais sobre builds

- [Maven](/docs/maven): a janela de ferramentas Maven: o que a árvore lê, perfis, módulos, todos os objetivos de cada plugin, o menu Build e o console Saída, novos projetos Maven e a atualização de versões.
- [Executor de testes](/docs/test-runner): execute e depure testes pelo gutter ou pela janela Resultados dos testes, com resultados ao vivo, reexecução das falhas e frameworks de Java, Python, JavaScript, Go, Rust e outros.
