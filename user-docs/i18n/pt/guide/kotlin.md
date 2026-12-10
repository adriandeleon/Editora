---
title: Kotlin
description: "O servidor de linguagem Kotlin da JetBrains, a execução de arquivos e scripts Kotlin, os testes em Kotlin e a depuração de Kotlin."
source: 7e017d9531c0
---

O Kotlin recebe inteligência de código do Kotlin LSP da JetBrains, executa arquivos `.kt` e scripts `.kts` a partir do gutter, e depura com o depurador Java.

![ShelfTest.kt no editor com marcadores de execução no gutter ao lado da classe de teste e de cada método de teste, e o painel Estrutura listando os testes pelos seus nomes entre crases](/screenshots/docs/lang-kotlin.png "Uma classe de teste JUnit 5 em Kotlin: cada teste tem o seu próprio marcador de execução.")

## Servidor de linguagem

O servidor Kotlin é o Kotlin LSP da JetBrains. Instale-o pelo cartão dele em Configurações → LSP,
pelo banner em um arquivo `.kt`, ou com **Instalar: servidor de linguagem…**; o Editora diz
qual o tamanho do download e espera a sua resposta. O instalador define o
comando do servidor como o launcher baixado. Se ficar vazio, o comando é
`kotlin-lsp --stdio`, o nome que o `kotlin-lsp` do Homebrew lhe dá. Um comando que você
mesmo define é mantido, então o `kotlin-language-server` do fwcd continua funcionando ali.

O servidor importa o build Gradle ou Maven do projeto, então a raiz dele é a
pasta com o `settings.gradle.kts` (ou `settings.gradle`) ou, senão, o
`build.gradle.kts`, `build.gradle` ou `pom.xml` mais próximo: todos os módulos de um build
de vários módulos compartilham um servidor. Em uma pasta em que você não confiou, o servidor espera
até você confiar nela, já que a importação executa o build (veja
[Servidores que carregam o build de um projeto](/docs/lsp#servers-that-load-a-projects-build)).
Quando a importação termina (alguns segundos para um projeto
pequeno, mais na primeira vez que o Gradle baixa os plugins), ele reporta
erros e avisos do compilador e oferece autocompletar, hover, ir para a definição,
referências, renomear, o esboço, formatação e ações de código.

O servidor está em alfa. Ele verifica os arquivos `.kt` nas pastas de fontes do
build; um script `.kts`, o `build.gradle.kts` e um arquivo `.kt` fora de um build
não recebem dele diagnósticos nem hover. Uma pasta sem arquivo de build não é
importada de forma alguma.

## Execução

<a id="running-kotlin-files"></a>O Kotlin roda com o compilador Kotlin, `kotlinc`, no JDK escolhido em Configurações
para builds e execuções (o mesmo que o Maven, o Gradle e o Java usam). O Editora encontra o
`kotlinc` pelo `KOTLIN_HOME`, depois pelo seu `PATH`, depois pelo SDKMAN (`sdk install kotlin`). Quando nenhum deles o tem, Executar avisa que o Kotlin não está instalado em vez de
iniciar alguma coisa. Só o `kotlinc` é usado: o comando da toolchain Kotlin mais nova da JetBrains
também se chama `kotlin` e não é o compilador.

- Um **script** (`.kts`, `.main.kts`) roda com `kotlinc -script`, desde o início.
- Um **programa** (um arquivo `.kt` com um `fun main` de nível superior) é compilado primeiro,
  junto com a biblioteca padrão do Kotlin, em um jar que o Editora guarda
  na pasta de configuração dele, e depois roda com `java -jar`. A compilação aparece na
  janela Executar, e Parar a encerra. Executar o arquivo de novo sem alterá-lo
  pula a compilação; depois de uma edição, o arquivo é compilado de novo e o jar antigo
  é apagado. O arquivo é compilado sozinho, então um arquivo `.kt` que usa outros
  arquivos de um projeto Gradle roda pela ferramenta de compilação.

Um script de build do Gradle (`build.gradle.kts`, `settings.gradle.kts`) não recebe ▶. Um
programa Kotlin em uma [pasta remota](/docs/remote) não é compilado daqui;
um script Kotlin ali roda no host dele.

## Testes

Em um projeto Maven ou Gradle, um arquivo de teste Kotlin recebe um ▶ no gutter em cada
teste e na classe dele, e **Executar teste no cursor** (`test.runAtCaret`) executa o
teste em que o cursor está, ou a classe inteira quando o cursor está entre testes:

- Testes **JUnit**: uma função marcada com `@Test` (ou `@ParameterizedTest`,
  `@RepeatedTest`, `@TestFactory`, `@TestTemplate`), também com um nome entre crases
  como ``fun `adds a book`()``.
- Specs do **Kotest**: uma classe que estende `StringSpec`, `FunSpec`,
  `DescribeSpec`, `ShouldSpec`, `BehaviorSpec`, `WordSpec`, `FreeSpec`,
  `FeatureSpec`, `ExpectSpec` ou `AnnotationSpec`. Uma spec do Kotest roda
  inteira: os testes dela são strings, não funções, então um único teste não roda
  sozinho (as funções `@Test` de uma `AnnotationSpec` rodam).

Executar teste no cursor e Depurar teste no cursor precisam de um projeto Maven ou Gradle, como
os ícones ▶ do gutter. O teste roda pela tarefa de teste do build (o
`-Dtest=` do Maven, o `--tests` do Gradle), e os resultados preenchem
[Resultados dos testes](/docs/test-runner). **Depurar teste no cursor**
(`test.debugAtCaret`) inicia a JVM de teste suspensa e anexa o depurador
a ela, como para um [teste Java](/docs/test-runner).

## Depuração

O Kotlin é depurado por um depurador embutido no Editora, então não há nada para
instalar além do compilador Kotlin. Depurar em um arquivo Kotlin o executa como
[Executar faz](#running), compilando primeiro um programa, e Depurar em uma configuração de execução
Kotlin usa o arquivo, os argumentos, a pasta, o ambiente, o
JDK e os argumentos da JVM dessa configuração.

- Os **pontos de interrupção** funcionam em programas, scripts e lambdas, esteja ou não o
  arquivo em uma pasta com o nome do pacote dele.
- Os **frames** recebem os nomes que o Kotlin lhes dá: `Hello.main` para uma função de nível
  superior em `Hello.kt`, e `Hello.main { lambda }` para uma lambda dentro dela.
- O **passo a passo** vai de linha em linha do seu código e passa por cima da biblioteca
  padrão do Kotlin e da maquinaria das corrotinas.
- **Variáveis** mostra as variáveis locais do frame, `this`, e os campos de qualquer objeto ou
  os elementos de um array. **O hover e as Inspeções** leem uma variável ou um caminho de
  campos; nunca chamam um método.
- **Exceções**: uma exceção que sai do seu código sem ser capturada para onde é
  lançada, ativado por padrão; **Parar em exceções capturadas** também para nas
  exceções que o seu código captura.

Para um projeto Gradle, abra um arquivo Kotlin e use
[Depurar via ferramenta de compilação](/docs/java#debug-via-the-build-tool): o Gradle inicia a aplicação em
uma JVM suspensa e o depurador Kotlin do Editora se anexa a ela, então os pontos de interrupção em
arquivos `.kt` se vinculam. **Depurar: Anexar a um programa em execução…** (`debug.attach`) a partir de um arquivo Kotlin se anexa do mesmo
jeito a qualquer JVM que esteja esperando um depurador.

Ainda não suportado: condições, contagens de acertos e mensagens de log em um ponto de interrupção (um
ponto de interrupção assim aparece vazado e avisa isso), avaliar expressões ou chamadas de método,
substituição de código a quente, e depurar em um host remoto ou em um contêiner.
