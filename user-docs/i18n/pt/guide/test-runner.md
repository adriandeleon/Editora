---
title: Executor de testes
description: "Execute e depure testes pelo gutter ou pela janela Resultados dos testes, com resultados ao vivo, reexecução das falhas e frameworks de Java, Python, JavaScript, Go, Rust e outros."
source: 4c66ff6da0f9
---

Parte de [Ferramentas de compilação](/docs/build-tools).

Executar a tarefa **test** de uma ferramenta de compilação, pela árvore de tarefas, pela paleta
(`test.run`) ou por um ícone do gutter, é interceptado e mostrado em uma janela de ferramentas
própria, **Resultados dos testes** (`M-g e` no mapa de teclas do Emacs), em vez de apenas como texto bruto no console. O mesmo
processo único continua rodando, e a sua saída bruta continua sendo transmitida para o console Saída.

A janela mostra um cabeçalho de status com as contagens de aprovados / com falha / ignorados, uma barra de progresso
e o tempo decorrido, sobre uma árvore de suítes e testes. Selecionar um teste mostra a sua
mensagem de falha, o stack trace e a saída capturada no painel de detalhes, com
**frames de pilha clicáveis**. Um clique duplo ou `Enter` em um teste leva ao seu
código-fonte. Um clique com o botão direito na linha de um teste oferece **Ir para o teste**, **Reexecutar este teste**
e **Depurar este teste**; na linha de uma classe, **Ir para a classe de teste**, **Reexecutar esta
classe** e **Depurar esta classe**. A entrada Depurar aparece onde o depurador
Java está disponível. As mesmas ações rodam pelo teclado sobre o teste selecionado:
`test.goToSelected`, `test.rerunSelected` e `test.debugSelected`. Os
botões de filtro são `test.togglePassed`, `test.toggleFailed` e
`test.toggleSkipped`, `test.toggleFollow` mantém o resultado mais recente à vista, e
`test.findInOutput` pesquisa na saída do teste selecionado. A saída, a mensagem de falha e o stack trace de um teste são
guardados até 200.000 caracteres; além disso, são mostrados o início e o fim, com
uma linha entre eles dizendo quanto foi omitido.

Os resultados são analisados por ferramenta: o Maven e o Gradle leem os relatórios JUnit XML à medida que
são escritos (um `<reportsDirectory>` do Surefire ou do Failsafe definido no próprio pom, ou
no seu pai, também é lido), o Go usa `go test -json`, o npm lê TAP quando o
reporter o emite, e o Cargo analisa a saída da libtest. Para `node --test`, Resultados dos testes também lê
a saída padrão do próprio node:test, então `"test": "node --test"` preenche a árvore sem nenhuma
flag de reporter. Na saída TAP, um bloco `describe` é um grupo, não um teste com falha,
e uma falha mostra o seu erro e a pilha.

Um arquivo de teste que *Executar arquivo* ou *Executar teste no cursor* executa com o seu próprio executor
também preenche Resultados dos testes, enquanto o console de execução mostra o relatório habitual do executor:

| Executor | Como Resultados dos testes o lê |
| --- | --- |
| Jest | `--json --outputFile`, quando a execução termina |
| Vitest | o seu reporter `json` ao lado do padrão, quando a execução termina |
| Deno | `deno test --junit-path`, quando a execução termina |
| RSpec | `--format json --out` ao lado do formato de console que o seu `.rspec` indica (senão `progress`), quando a execução termina |
| Minitest, `bin/rails test` | o console detalhado (`-v`), teste a teste |
| PHPUnit | `--log-junit`, quando a execução termina |
| ExUnit | `mix test --trace`, teste a teste |
| `dart test`, `flutter test` | `--file-reporter json:`, quando a execução termina |
| GoogleTest | `--gtest_output=xml:`, quando a execução termina |
| Catch2 | o seu reporter XML ao lado do de console (Catch2 2: só o reporter XML), quando a execução termina |
| doctest | o seu reporter XML, quando a execução termina (o console diz pouco) |

Uma linha abre o seu teste onde ele falhou, senão onde é declarado. **Reexecutar
testes com falha** e **Reexecutar este teste** restringem a execução do arquivo com o próprio
filtro do executor: `-t` para Jest e Vitest, `--filter` para Deno e PHPUnit, `--example`
para RSpec, `-n` para Minitest, `--only test:` para ExUnit, `--name` para Dart,
`--gtest_filter` para GoogleTest, uma especificação de teste para Catch2 e `--test-case` para
doctest. Um programa de teste em C ou C++ é compilado de novo antes deles
([C & C++](/docs/c-cpp#tests)).
*Executar arquivo* em um arquivo de teste Dart executa `dart test` (`flutter test` em um
pacote Flutter). Os testes do sbt, do Mill e do Scala CLI ainda não são
lidos: a saída deles fica no console Saída. Onde não há um formato estruturado disponível, a
janela avisa isso e aponta para o console Saída.

Em uma execução JVM sem filtro, o Editora examina de antemão as fontes de teste do projeto e
**pré-carrega a lista esperada inteira em cinza**, tornando cada entrada verde ou
vermelha à medida que os resultados chegam, para que uma execução longa se leia como uma barra de progresso, em vez de classes
que aparecem já terminadas. Testes parametrizados e dinâmicos ficam fora da
pré-carga, já que os ids dos seus casos são gerados em tempo de execução.

![A janela de ferramentas Resultados dos testes após uma execução Maven: 9 de 9 testes aprovados, com a barra toda verde e 2,0 s, um campo de filtro, a árvore dos métodos de ShelfTest, cada um marcado com o seu tempo, e o resumo da execução à direita: 9 aprovados, 0 com falha, 0 ignorados](/screenshots/docs/test-results.png "Resultados dos testes após uma execução de testes Maven: as contagens no cabeçalho, cada teste na árvore.")

Um teste que o Surefire reexecutou (`rerunFailingTestsCount`) mostra as suas novas tentativas: um
teste que passou em uma nova tentativa é marcado como **instável ×n**, um que falhou em todas
como **repetido ×n**, e o painel de detalhes guarda o trace de cada tentativa. Um filtro que
não corresponde a nada, como um `-Dtest=` digitado à mão em *Executar personalizado…*, diz
*Nenhum teste correspondeu ao filtro — nada foi executado* em vez de um build com falha.

As classes e os métodos de teste JUnit também recebem um **ícone de execução no gutter** (com uma
dica que diz o que ele executa), e o menu de contexto de um arquivo de teste oferece **Executar
testes** para a classe inteira. `test.runAtCaret` e `test.runClassAtCaret` fazem o
mesmo pelo teclado (`test.debugClassAtCaret` depura a classe), e `test.rerun`, `test.rerunFailed` e `test.stop`
controlam a execução. Esses ícones JUnit do gutter precisam de um projeto Maven ou Gradle
detectado. Os arquivos de teste Kotlin e Groovy também os recebem: um teste JUnit em Kotlin pode
ter um nome entre crases (``fun `adds a book`()``), os métodos de funcionalidade de uma especificação Spock
(`def "adds a book"()`) são testes, e uma spec Kotest (`StringSpec`,
`FunSpec`, `DescribeSpec` e os outros estilos de spec) roda como uma classe inteira (veja
[Testes em Kotlin](/docs/kotlin#tests) e [Testes em Groovy](/docs/groovy#tests)).
Os arquivos de teste Python recebem os seus próprios, um por teste (veja
[Testes Python](#python-tests)). Um arquivo de teste JavaScript ou TypeScript tem um único ▶ para
o arquivo inteiro, que o executa com Jest, Vitest, Deno ou `node --test` (veja
[Testes em JavaScript e TypeScript](/docs/javascript-typescript#tests)); os seus
resultados podem ser reexecutados um teste de cada vez ou só os que falharam.

**Executar teste no cursor** (`test.runAtCaret`) também executa um único teste nos outros arquivos
de teste que o Editora depura no cursor, sem o depurador: ele executa o arquivo como
*Executar arquivo* faz, restrito ao teste em que o cursor está (o arquivo inteiro quando o
cursor não está em nenhum). Isso vale para um teste Go (`-test.run`), um `#[test]` do Rust (o seu caminho,
exatamente), um `test` ou `group` do Dart (`dart test --plain-name`), um teste
`node:test` (`--test-name-pattern`, para Resultados dos testes), um teste Deno, um teste Jest ou Vitest,
um exemplo RSpec (`rspec file:line`), um teste Minitest
(`bin/rails test file:line` em um app Rails, senão `-n`), um teste PHPUnit (`--filter`), um teste
ExUnit (`mix test file:line`) e um teste C# (`dotnet test --filter`). A sua saída
vai para onde vai a de *Executar arquivo*: o console de execução, e Resultados dos testes para todos
esses executores, exceto Go, Rust e C#.

Os testes em **classes aninhadas** têm os seus próprios ícones: um método dentro de uma classe JUnit
`@Nested`, ou dentro de uma classe de teste aninhada estática, recebe um ▶, e o mesmo vale para
a própria classe aninhada. Executar e Depurar endereçam a classe aninhada como
`Outer$Inner`, então só os testes dessa classe rodam. Uma classe cujos testes estão todos em
classes aninhadas é marcada da mesma forma.

**Depurar teste no cursor** (`test.debugAtCaret`) e o menu de contexto dos resultados dos testes
iniciam o método ou a classe JUnit selecionada pelo Maven ou pelo Gradle com a sua JVM
suspensa, e então anexam o depurador Java do Editora automaticamente. Isso precisa do
mesmo adaptador de depuração Java que a depuração Java comum. No Maven, o Editora escolhe uma
porta de loopback livre antes do início, a passa em `-Dmaven.surefire.debug`,
e se anexa assim que a JVM bifurcada escuta nela, porque o Surefire 3 imprime
o aviso JDWP "Listening for transport" só depois de o teste ter rodado. Enquanto
espera, o cabeçalho de Resultados dos testes diz *Depurar: aguardando a JVM de teste abrir a
porta N…*, e **Depurar: Parar** (`debug.stop`) encerra a execução do Maven antes de existir uma sessão. Após
60 s sem ninguém escutando, o status avisa isso e aponta para a janela Saída. Um
fork seguinte da mesma execução (vários forks, reexecuções) é anexado depois que o
primeiro terminou; os forks são depurados um de cada vez. A JVM de teste imprime uma
linha "Debugger failed to attach: handshake failed" no console Saída: isso
é a verificação de porta do Editora, não um erro. O Gradle mantém o seu próprio aviso. Em um arquivo de teste JavaScript ou TypeScript,
Depurar teste no cursor depura o teste no cursor com o seu executor (veja
[Depurar JavaScript e TypeScript](/docs/javascript-typescript#debugging)). Em um arquivo de teste Go, ele depura a
função de teste no cursor com o Delve, e em uma função `#[test]` do Rust, apenas esse
teste com o CodeLLDB (veja [Depurar Go](/docs/go#debugging) e
[Depurar Rust](/docs/rust#debugging)).

## Testcontainers

Os testes JUnit que usam [Testcontainers](https://testcontainers.com) não precisam de nada
do Editora além do que qualquer teste Maven ou Gradle precisa: a ferramenta de compilação os executa,
o Testcontainers inicia os seus contêineres, e Resultados dos testes, o ▶ do gutter e
Executar e Depurar teste no cursor funcionam como para qualquer outro teste. O que eles precisam
é de um mecanismo de contêineres que o Testcontainers consiga alcançar: Docker, ou Podman com o seu socket
de API ativado (`systemctl --user enable --now podman.socket` no Linux).

A JVM de teste recebe o ambiente do Editora, com o `PATH` do seu shell de login acrescentado,
mas não as outras variáveis que os arquivos de inicialização do seu shell definem. Iniciado a partir de um
terminal, o Editora repassa `DOCKER_HOST` e as outras variáveis `TESTCONTAINERS_`.
Iniciado pela área de trabalho, ele não as tem, então um socket do Podman definido apenas
em `DOCKER_HOST` não é encontrado. Em vez disso, coloque o socket em `~/.testcontainers.properties`,
que o Testcontainers lê independentemente de como a JVM foi iniciada:

```properties
docker.host=unix:///run/user/1000/podman/podman.sock
```

Use o seu próprio id de usuário no lugar de `1000` (`id -u`). O Docker Desktop, e o
socket do próprio Docker no Linux, não precisam de nenhuma configuração.

A primeira execução baixa cada imagem, o que pode levar algum tempo. O Testcontainers registra o
download e o início do contêiner pelo SLF4J, então um `slf4j-simple` com escopo de teste
os mostra no console Saída, enquanto Resultados dos testes espera pelo primeiro
resultado. Marque a classe com `@Testcontainers(disabledWithoutDocker = true)` para que
ela seja ignorada, em vez de falhar, em uma máquina sem nenhum mecanismo em execução.

![Resultados dos testes após uma execução Maven de ShelfTest, cujos testes usam PostgreSQL em um contêiner: 1 de 7 testes falhou, 5 aprovados, 1 com falha e 1 ignorado. O teste com falha está selecionado, e o painel de detalhes mostra a sua asserção, esperado 0.00 mas foi 0. O editor acima tem a classe @Testcontainers e o seu campo PostgreSQLContainer.](/screenshots/docs/test-results-testcontainers.png "Uma classe de teste Testcontainers em Resultados dos testes: o contêiner inicia uma vez, e depois o resultado de cada teste aparece.")

`samples/tests/testcontainers/` na árvore de código-fonte é um projeto Maven cujos testes
rodam contra o PostgreSQL desta forma.

## Testes Python

Os testes Python não precisam de ferramenta de compilação. Um arquivo de teste (`test_*.py` ou `*_test.py`) recebe
um ▶ em cada teste que o pytest coletaria: cada função `test`, cada classe chamada
`Test…` ou derivada de `unittest.TestCase`, e cada um dos seus métodos `test`.
A primeira linha recebe mais um ▶, **Executar os testes deste arquivo**. Executar arquivo
(`file.run`) em um arquivo de teste executa os seus testes em vez do arquivo. O menu de contexto
oferece **Executar este teste** ou **Executar testes**, e **Executar teste no cursor**
(`test.runAtCaret`) e **Executar classe de teste no cursor** (`test.runClassAtCaret`)
funcionam pelo teclado. **Executar testes** (`test.run`) executa todos os testes do
projeto quando há um arquivo Python à frente, ou quando nenhuma ferramenta de compilação é encontrada e a
raiz do projeto tem um `pyproject.toml`, `setup.py`, `setup.cfg`, `pytest.ini`,
`tox.ini` ou `conftest.py`.

Os testes rodam com o mesmo Python que Executar (veja
[Scripts Python](/docs/python#running)), com a raiz do projeto e a sua
pasta `src/` no `PYTHONPATH`:

- **Com o pytest** instalado para esse Python, o Editora executa `python -m pytest`
  a partir da raiz do projeto (a pasta do arquivo quando não há projeto) e lê
  o seu relatório JUnit XML em Resultados dos testes. Localizações de falhas como
  `tests/test_cart.py:14` são clicáveis.
- **Sem o pytest**, os testes escritos com `unittest.TestCase` rodam com o próprio
  `python -m unittest` do Python, a partir da pasta do arquivo de teste (uma execução do projeto inteiro
  a partir da pasta `tests` do projeto, senão da sua raiz), e a linha de status avisa
  isso. Os resultados preenchem Resultados dos testes à medida que são impressos.
- **Caso contrário**, a linha de status indica o Python e como instalar o pytest
  nele, por exemplo `.venv/bin/python -m pip install pytest`.

A saída do comando é transmitida para o console **Executar**, que começa com a
linha de comando; Parar ali ou em Resultados dos testes para os testes. **Reexecutar testes
com falha** (`test.rerunFailed`) executa apenas os testes que falharam, e
**Reexecutar este teste**, **Ir para o teste** e **Reexecutar testes** (`test.rerun`) funcionam como
no JUnit; **Repetir última** na janela Executar também repete a execução de testes.
**Depurar este teste** e Depurar teste no cursor são descritos em
[Depuração](/docs/debugging). Com o executor de testes desativado, os testes Python
continuam rodando, apenas no console de execução.

Ative ou desative todo o recurso em **Configurações → Ferramentas de compilação**
(`view.toggleTestRunner`). Ele fica desativado no [modo de interface simples](/docs/workspace).

## Cobertura de código

O Editora mostra a cobertura que as suas próprias ferramentas medem: ele lê os relatórios que elas
escrevem, e **Executar testes com cobertura** pode fazê-las escrever um. Cada arquivo que um relatório cobre
recebe uma faixa fina no gutter, antes das barras de alterações do Git:

- **verde**: os testes executaram a linha;
- **âmbar**: a linha foi executada, mas alguns dos seus ramos nunca foram;
- **vermelho**: os testes nunca executaram a linha.

Passe o mouse sobre uma faixa para ver o que ela significa. A barra de status mostra a parcela de
linhas cobertas do arquivo, como **Cobertura 82%**. A dica dá as contagens, e
clicar nela leva à próxima linha vermelha ou âmbar
(**Cobertura: Ir para a próxima linha não coberta**, `coverage.nextUncoveredLine`,
voltando ao topo no final).

O Editora procura relatórios na pasta do projeto e em cada pasta logo
abaixo dela (um módulo Maven, um subprojeto Gradle, um pacote de um monorepo), onde
as ferramentas comuns os escrevem por padrão:

| Formato | Escrito por | Procurado em |
|---|---|---|
| LCOV | Jest, Vitest, c8, nyc, Karma, Dart e Flutter, `cargo llvm-cov --lcov` | `coverage/lcov.info`, `lcov.info`, `coverage/lcov/lcov.info` |
| Cobertura XML | coverage.py (`coverage xml`, `pytest --cov-report=xml`), o reporter cobertura do Jest | `coverage.xml`, `coverage/cobertura-coverage.xml`, `cobertura.xml`, `target/site/cobertura/coverage.xml` |
| JaCoCo XML | Maven e Gradle com JaCoCo, Kover | `target/site/jacoco/jacoco.xml`, `target/site/jacoco-aggregate/jacoco.xml`, `build/reports/jacoco/test/jacocoTestReport.xml`, `build/reports/kover/report.xml` |
| Perfil de cobertura do Go | `go test -coverprofile=…` | `coverage.out`, `cover.out`, `coverage.txt`, `c.out` |

Vários relatórios são combinados: uma linha conta como executada se algum relatório disser que ela
foi executada. Os caminhos relativos de um relatório pertencem à pasta para a qual ele foi escrito (o
módulo ou o pacote cujo `coverage/` ou `target/` o contém): um caminho LCOV é um arquivo
dessa pasta, e um caminho JaCoCo, Cobertura ou Go só corresponde a arquivos dentro dessa
pasta. Assim, os `src/index.ts` de dois pacotes mantêm cada um a sua cobertura. Um perfil Go
nomeia os arquivos pelo caminho de importação, e o Editora associa esses caminhos aos arquivos usando o
módulo do `go.mod`.

Os relatórios são procurados de novo quando uma execução de testes termina, quando a janela volta
para a frente, quando você troca de aba (no máximo a cada poucos segundos) e em
**Cobertura: Recarregar** (`coverage.reload`), que também diz o que encontrou. Um
relatório que não mudou não é lido de novo. Em um projeto em outro computador (por
SSH), a procura é feita uma vez quando você o abre; depois disso, só quando uma execução de testes termina e
em **Cobertura: Recarregar**, já que cada procura ali é uma ida e volta por local. Uma procura
lê no máximo 256 MB de relatórios, cada um com até 128 MB. As faixas acompanham as linhas que você
insere ou exclui, e ficam nessas linhas quando você salva. Uma linha que você digitou depois
do relatório não tem faixa. Quando você salva um arquivo mais novo que o relatório, as suas
faixas esmaecem até os testes rodarem de novo.

### Executar testes com cobertura

**Executar testes com cobertura** (`test.runWithCoverage`, em **Executar → Build**) executa os
testes do projeto pela sua ferramenta de compilação com a cobertura medida, sem precisar de nenhuma
alteração no projeto. Os resultados preenchem Resultados dos testes como de costume, e o gutter
mostra a cobertura quando a execução termina, mesmo quando Resultados dos testes está desativado ou ocupado com
outra execução.

| Ferramenta de compilação | Como | Relatório |
|---|---|---|
| Maven | JaCoCo nomeado por extenso em volta de `test` (`-Dmaven.test.failure.ignore=true org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent test …:report`) | `target/site/jacoco/jacoco.xml` |
| Gradle (7 ou mais recente) | JaCoCo aplicado por um script de inicialização que o Editora escreve na sua pasta de configuração, para cada projeto com o plugin Java | `build/reports/jacoco/test/jacocoTestReport.xml` |
| Go | `go test ./... -coverprofile=coverage.out` | `coverage.out` |
| npm | `npm run test -- --coverage`, que o Jest aceita | `coverage/lcov.info` |

- **O Maven com testes com falha** ainda escreve o relatório: a execução continua até
  `jacoco:report` depois de um teste com falha. Resultados dos testes mostra as falhas, lidas
  dos relatórios do Surefire, embora o próprio Maven termine com BUILD SUCCESS.
- **O Vitest** só escreve LCOV quando a sua configuração o pede:
  `coverage: { reporter: ['text', 'lcov'] }`.
- **Outras ferramentas** não conseguem fazer isso sem alterações no projeto, e o comando avisa isso.
  Para o Cargo, `cargo llvm-cov --lcov --output-path lcov.info` escreve um relatório
  que o Editora lê.
- **Python:** execute o pytest com o pytest-cov (`pytest --cov --cov-report=xml`).
- **Gradle em um host remoto** não é oferecido, já que o script de inicialização fica nesta
  máquina.
- **Cobertura desativada:** o comando pede que você a ative primeiro.

Desative a cobertura em **Configurações → Ferramentas de compilação → Mostrar cobertura de código**, ou com
**Cobertura: Alternar cobertura** (`coverage.toggle`). A cobertura precisa de um projeto
aberto, e um relatório salvo em outro lugar não é encontrado.
