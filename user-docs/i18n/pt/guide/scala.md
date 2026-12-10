---
title: Scala
description: "Metals, a execução de programas e scripts Scala e a depuração de Scala."
source: 07d72af1515b
---

O Scala recebe inteligência de código do Metals, executa programas e scripts `.sc` a partir do gutter, e depura pelo Metals.

![Shelf.test.scala no editor, uma suíte munit cujos testes verificam a prateleira, e o painel Estrutura listando a ShelfSuite e as chamadas Shelf, Pricing e Restock dentro dos testes dela](/screenshots/docs/lang-scala.png "Uma suíte munit em Scala e o esboço dela no painel Estrutura.")

## Servidor de linguagem

O servidor Scala é o [Metals](https://scalameta.org/metals/) 1.6.9. Instale-o
pelo cartão dele em Configurações → LSP, pelo banner em um arquivo `.scala`, ou com **Instalar:
servidor de linguagem…**. Ele não tem comando até ser instalado: o instalador
o define como `java` com as opções da JVM do Metals e os jars baixados, e o Editora
o executa com o JDK escolhido para Maven, Gradle e Executar, não com o primeiro `java`
do seu `PATH`.

O Metals trabalha com o build que encontra na raiz do espaço de trabalho: um build sbt
(`build.sbt`), um build Mill (`build.mill`, ou um `build.sc` do Mill 0.x), um projeto Scala
CLI (`project.scala`), um build já exportado por BSP (`.bsp/`), ou um
build Gradle ou Maven. Na primeira vez que vê um, ele pergunta se deve **importar
o build**; a pergunta aparece como um diálogo, e o editor continua utilizável enquanto
ele está aberto. Qualquer pergunta de um servidor com botões recebe o mesmo diálogo. Uma importação executa a ferramenta de compilação e compila o projeto, o que leva
um minuto ou mais na primeira vez. O Metals mostra o progresso na barra de status.
Em uma pasta em que você não confiou, o Metals espera até você confiar nela (veja
[Servidores que carregam o build de um projeto](/docs/lsp#servers-that-load-a-projects-build)).

Ele reporta erros do compilador e oferece autocompletar, hover, ir para a definição,
referências, renomear, o esboço e formatação (com um `.scalafmt.conf`). Quando
o Metals pede um valor ou uma escolha própria, abre um campo de texto ou um seletor.

Um `build.sbt`, `build.mill`, `build.sc` ou `project.scala` na raiz de um projeto
faz o [Doctor](/docs/doctor) esperar o Metals.

## Execução

<a id="running-scala-files"></a>Como um arquivo Scala roda depende do build a que ele pertence:

- Um arquivo de um build **sbt** (com um `build.sbt` acima dele) executa a classe principal
  pelo sbt, no console sbt da [janela Saída](/docs/build-tools):
  `sbt "runMain demo.hello"` com os seus argumentos, a partir da raiz do build (a
  pasta mais alta com um `build.sbt`).
- Um arquivo de um build **Mill** roda pelo Mill do mesmo jeito:
  `./mill app.runMain demo.hello`, onde `app` é o módulo cuja pasta `src`
  contém o arquivo. O launcher `./mill` do próprio projeto é usado quando ele tem um.
- Um arquivo de um build **Gradle** ou **Maven** é executado pela janela de ferramentas
  desse build; Executar avisa isso em vez de executar o arquivo sozinho.
- Qualquer outro arquivo, e um script `.sc`, roda com o **Scala CLI**:
  `scala-cli run Main.scala -- args`. Em um projeto Scala CLI (uma pasta com
  `project.scala`), a pasta inteira roda, com a classe principal do arquivo. O Scala
  CLI lê as diretivas `//> using` para as dependências e a versão do Scala.

O sbt e o Mill compilam e executam o próprio código Scala do build (`build.sbt` e
`project/`, `build.mill` ou `build.sc`), e o Scala CLI, recebendo uma pasta de projeto,
executa as macros e os plugins de compilador de todas as fontes ali. Por isso a primeira execução em
uma pasta em que você não confiou pede que você
[confie na pasta](/docs/trusted-folders), como fazem as
[ferramentas de compilação](/docs/build-tools), e o mesmo vale para Depurar; recusar não executa nada.
Um arquivo que o Scala CLI executa sozinho roda sem perguntar.

O Scala CLI roda no JDK escolhido em Configurações para builds e execuções, que o Editora
passa como `JAVA_HOME`. O Editora o encontra como `scala-cli` no seu `PATH`, depois como
`scala` (o comando `scala` é o Scala CLI desde o Scala 3.5), depois como o
`scalacli` e o `scala` do SDKMAN. Quando não há nenhum, Executar avisa que o Scala CLI não está instalado
em vez de iniciar alguma coisa. A primeira execução de uma versão do Scala baixa o
compilador dela, então demora mais.

## Testes

Os testes Scala rodam com a tarefa de teste do próprio build a partir da
[janela de tarefas](/docs/build-tools) dele: `test` no sbt, `__.test` no Mill, `test` no
Scala CLI. A saída deles fica no console Saída, já que a janela
[Resultados dos testes](/docs/test-runner) ainda não a lê, e um
arquivo de teste Scala não tem ▶ por teste.

## Depuração

Um arquivo de um build sbt, Mill, Gradle ou Maven é depurado pelo
[Metals](#language-server), que importou o build: Depurar pede ao Metals que
compile o build target do arquivo e inicie o adaptador de depuração dele, que executa o
programa no classpath do build. O Metals precisa estar instalado, rodando para o
arquivo e ter terminado de importar o build; caso contrário, Depurar avisa isso. A primeira sessão
espera a compilação.

Um script `.sc`, um arquivo fora de qualquer build e um projeto Scala CLI são depurados
por um depurador embutido no Editora, então não há nada para instalar: o programa
roda com o Scala CLI como Executar o roda, com o agente do depurador passado como
`--java-opt`. Os pontos de interrupção se vinculam pelo nome do arquivo, já que o pacote de um arquivo Scala não
precisa corresponder à pasta dele. O passo a passo ignora a biblioteca padrão
(`scala.runtime`, as coleções, `Predef`). O frame de uma lambda mostra
`Main { lambda }`, o de uma definição de nível superior `Main.greet`, e os métodos de um objeto
`Util.twice`. As variáveis locais, `this` e os campos são mostrados sem executar nenhum
código no programa. Pontos de interrupção condicionais e logpoints ainda não são suportados
ali.
