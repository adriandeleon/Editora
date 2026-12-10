---
title: Groovy
description: "O servidor de linguagem Groovy, a execução de scripts Groovy, os testes Groovy e Spock e a depuração de Groovy."
source: 82061bb00516
---

O Groovy recebe inteligência de código do `gls`, executa scripts e classes a partir do gutter, e depura com o depurador Java.

![shelf.groovy no editor com um marcador de execução na linha 1, a lista de itens, e o painel Estrutura listando os métodos checkout e parseQuantity com os tipos de retorno](/screenshots/docs/lang-groovy.png "Um script Groovy e o esboço dele no painel Estrutura.")

## Servidor de linguagem

O servidor Groovy é o `gls`, do projeto gvy. Instale-o pelo cartão dele em Configurações → LSP, pelo banner
em um arquivo `.groovy`, ou com **Instalar: servidor de linguagem…**. Ele não tem comando até
ser instalado. O instalador define o comando dele como `java -jar` com o
jar baixado, e o Editora o executa com o JDK escolhido para Maven, Gradle e
Executar, não com o primeiro `java` do seu `PATH`.

Ele reporta erros do compilador Groovy e oferece autocompletar, hover, ir para a
definição, referências, renomear, o esboço e formatação. As regras de estilo do CodeNarc
ficam desativadas: elas marcam quase todas as linhas de Groovy comum.

Ao iniciar, o servidor resolve as dependências de um build Gradle ou Maven,
o que executa o build. Em uma pasta em que você não confiou, um build ali o faz
esperar até você confiar na pasta (veja
[Servidores que carregam o build de um projeto](/docs/lsp#servers-that-load-a-projects-build));
um script avulso ou um `Jenkinsfile` sem build ao lado inicia normalmente.

Um `Jenkinsfile` na raiz de um projeto faz o [Doctor](/docs/doctor)
esperar o servidor Groovy, como faz um arquivo `.groovy` aberto. Um `build.gradle` sozinho
não faz, porque a maioria dos projetos Gradle com um script de build em Groovy são projetos
Java.

## Execução

<a id="running-groovy-scripts"></a>Um arquivo Groovy roda com `groovy` no JDK escolhido em Configurações para builds e
execuções (o mesmo que o Maven, o Gradle e o Java usam), que o Editora passa como
`JAVA_HOME`. O Editora encontra o `groovy` pelo `GROOVY_HOME`, depois pelo seu `PATH`,
depois pelo SDKMAN. Quando nenhum deles o tem, Executar avisa que o Groovy não está instalado em vez
de iniciar alguma coisa. Um script de build do Gradle (`build.gradle`) e um
`Jenkinsfile` também são Groovy, mas não recebem ▶: ninguém os executa como
programa.

## Testes

Em um projeto Maven ou Gradle, um arquivo de teste Groovy recebe um ▶ no gutter em cada
teste e na classe dele, e **Executar teste no cursor** (`test.runAtCaret`) executa o
teste em que o cursor está, ou a classe inteira quando o cursor está entre testes:

- Testes **JUnit**: um método `void` ou `def` marcado com `@Test` (ou
  `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate`).
- Especificações **Spock**: uma classe que estende `Specification`. Cada método
  de feature, como `def "adds a book"()`, é um teste, sem anotação.

Executar teste no cursor e Depurar teste no cursor precisam de um projeto Maven ou Gradle, como
os ícones ▶ do gutter. O teste roda pela tarefa de teste do build (o
`-Dtest=` do Maven, o `--tests` do Gradle), e os resultados preenchem
[Resultados dos testes](/docs/test-runner). **Depurar teste no cursor**
(`test.debugAtCaret`) inicia a JVM de teste suspensa e anexa o depurador
a ela, como para um [teste Java](/docs/test-runner).

## Depuração

O Groovy é depurado por um depurador embutido no Editora, então não há nada para
instalar. Depurar em um arquivo Groovy o executa como [Executar faz](#running), e
Depurar em uma configuração de execução Script Groovy usa o script, os
argumentos, a pasta, o ambiente, o JDK e os argumentos da JVM dessa configuração.

- Os **pontos de interrupção** funcionam em scripts, classes e closures.
- O **passo a passo** vai de linha em linha do seu código e passa por cima do próprio
  runtime do Groovy, que fica entre quase todas as chamadas que um script faz.
- **Variáveis** mostra as variáveis locais do frame, `this`, e os campos de qualquer objeto ou
  os elementos de um array. O frame de uma closure recebe o nome do método em que ela
  está, como `Report.run { closure }`.
- **O hover e as Inspeções** leem uma variável ou um caminho de campos como `order.total`.
  Nunca chamam um método, então olhar não pode alterar o programa.
- **Exceções**: uma exceção que sai do seu código sem ser capturada para onde foi
  lançada. Isso vem ativado por padrão para o Groovy; **Parar em exceções capturadas** também
  para nas exceções que o seu próprio código captura. As exceções que o Groovy lança e captura dentro
  do runtime dele nunca param.

Ainda não suportado: condições, contagens de acertos e mensagens de log em um ponto de interrupção (um
ponto de interrupção assim aparece vazado e avisa isso), avaliar expressões ou chamadas de método,
substituição de código a quente, e depurar em um host remoto ou em um contêiner.
