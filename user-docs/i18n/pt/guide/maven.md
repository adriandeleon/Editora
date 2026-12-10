---
title: Maven
description: "A janela de ferramentas Maven: o que a árvore lê, perfis, módulos, todos os objetivos de cada plugin, o menu Build e o console Saída, novos projetos Maven e a atualização de versões."
source: 44eb6b318416
---

Parte de [Ferramentas de compilação](/docs/build-tools).

![A janela de ferramentas Maven ao lado de um pom.xml aberto: uma barra de ferramentas, a raiz do build marcada como Confiável, um campo de pesquisa, as fases do ciclo de vida de clean a deploy e os perfis do projeto](/screenshots/docs/maven.png "A janela de ferramentas Maven lista as fases do ciclo de vida e os perfis que o pom declara.")

## O que a árvore lê

A árvore é montada a partir do `pom.xml` mais próximo **mesclado com a cadeia de `<parent>`
encontrada ao lado dele no disco**, seguida por meio de `<relativePath>` (o padrão do
Maven é `../pom.xml`) enquanto o arquivo estiver dentro do projeto aberto e as suas
coordenadas forem as que o filho indica. No layout multimódulo habitual, os
perfis, os plugins e o `<pluginManagement>` são declarados uma vez no pai, então
a árvore de um módulo traz os perfis e os plugins do pai, uma entrada de
`pluginManagement` recebe um grupo de objetivos com o título *(gerenciado)*, e uma versão de plugin
escrita como `${property}` é resolvida pelas propriedades mescladas, de modo que
a lista de objetivos é lida da versão que o build executa. Não é um
pom efetivo: nada é lido de um repositório, e um pai que não está no
disco dentro do projeto não contribui com nada.

Uma execução vinculada com um id próprio roda como `prefix:goal@id`, então um plugin
vinculado duas vezes executa a execução que você escolheu, não as duas. Um pom que não pode ser analisado
mantém a seção **Ciclo de vida**, então `clean` ou `compile` continuam rodando, e mostra
o erro de análise abaixo da árvore com um link **Abrir pom.xml**. **Executar** na
mini barra de ferramentas fica acinzentado até uma tarefa ser selecionada e enquanto um build roda.
No [modo de interface simples](/docs/workspace-layout#focus-modes) as ferramentas de compilação ficam desativadas, e
um comando de build avisa isso.

## Perfis

Cada `<profile>` é um botão de **três estados**. O primeiro clique o ativa
(`-Pid`); o segundo o desativa mesmo que o Maven fosse ativá-lo por conta própria
(`-P!id`); o terceiro o deixa como o pom diz. A linha de um perfil indica por que o Maven
o ativaria sem `-P`: *ativo salvo se outro perfil o estiver*
(`activeByDefault`), ou a sua condição de `<activation>` (`jdk [17,)`, `os linux`,
`property env.CI`, `file exists src/main/native`). Um perfil que o seu
`~/.m2/settings.xml` lista em `<activeProfiles>` aparece marcado e
bloqueado: ele fica ativo independentemente do que a linha de comando diga. A árvore e o popup
*Mostrar ações* compartilham um mesmo conjunto de perfis marcados por raiz de build, e
todas as tarefas dessa raiz os levam.

## Projetos abaixo da raiz

Um projeto cujos arquivos de build ficam uma ou duas pastas abaixo da raiz (uma subpasta `java/`,
um repositório com vários builds pequenos) os lista em uma
seção **Projetos** no topo da árvore. Escolher um o torna a raiz do
build até você mudar para um arquivo de outro; o atual é marcado como
*(atual)*. A detecção nunca sobe acima da pasta que você abriu, então um projeto
aberto dentro de um módulo nunca compila o pom acima dele.

## Todos os objetivos que um plugin oferece

Uma leitura literal do `pom.xml` só consegue mostrar um objetivo escrito dentro de uma
`<execution>` explícita. Um plugin declarado para **invocação direta**, como o
javafx-maven-plugin, o spring-boot-maven-plugin ou o exec-maven-plugin, traz apenas
`<configuration>` e nenhuma execução, então essa leitura não lhe dá nenhuma linha, e
`javafx:run` só seria alcançável digitando-o em *Executar personalizado…*.

Por isso cada plugin recebe uma **seção recolhida que lista todos os objetivos que ele oferece**,
lida do próprio descritor do plugin, com a descrição de cada objetivo (sem a marcação
Javadoc) como dica. Como os objetivos vêm do
descritor e não de uma tabela embutida de objetivos conhecidos, a seção
cobre quaisquer plugins que estejam no seu pom. A dica do grupo indica a versão
que ele leu; quando o pom não fixa uma versão que o Editora consiga ler, ela diz que os objetivos são
os da versão instalada mais recente e que o build pode executar outra.

A seção plana *Plugins* e esses grupos por plugin se sobrepõem de propósito e
respondem a perguntas diferentes: a plana é *o que este build executa* (com a
fase e o id da execução na dica), um grupo é *o que este plugin pode executar*.

Ele lê **apenas o seu repositório local, nunca a rede**, então abrir um projeto
nunca baixa nada, e um plugin que você não baixou não contribui com
nada. Os resultados ficam em cache, já que a detecção roda de novo a cada salvamento e a cada troca
de aba. Um objetivo de um plugin declarado apenas dentro de um perfil não é
listado, mesmo quando esse perfil está marcado.

## Compilar um módulo a partir da raiz do reactor

Em um projeto multimódulo, a janela de ferramentas Maven de um módulo começa com uma
seção **Reactor** com um único botão, *Compilar a partir de \<root\> (-pl \<module\> -am)*.
Com ele ativado, cada tarefa roda a partir da raiz do reactor como
`mvn -f <root>/pom.xml -pl <module> -am <task>`, então `compile` ou `test` em um
módulo que depende de um irmão compila o irmão também, em vez de falhar com
"Could not find artifact" até o irmão ser instalado. O botão só é oferecido quando o pom raiz
lista o módulo e a raiz está dentro do projeto aberto; um projeto de nível superior
não tem seção Reactor.

## Executar personalizado… e Repetir última

**Executar personalizado…** (`maven.runCustom`) aceita uma sequência livre de objetivos. A pergunta
começa com a última sequência que você executou, as aspas agrupam um argumento (`"a b"` é
um só), e ela diz quais botões marcados (perfis, o botão do reactor) ela
*não* vai adicionar, para que você os digite quando quiser. Cada projeto guarda um
**histórico** das sequências que executou, mostradas como linhas **Recentes** no topo do
popup *Mostrar ações*. **Repetir última execução** (`maven.rerunLast`) repete a última
invocação com a mesma raiz, tarefa e botões, e a linha de status indica
a pasta em que roda quando não é a do arquivo ativo.

## O menu Build e as teclas

O submenu **Executar ▸ Build** contém *Mostrar ações*, *Executar objetivo personalizado…*,
*Repetir última execução*, *Parar* e *Atualizar pom.xml*, e depois as janelas de ferramentas Maven e
Saída, para que possam ser alcançadas pelo menu, além da faixa e da
paleta.
**Repetir última execução** não tem tecla padrão em nenhum mapa de teclas. O mapa de teclas do IntelliJ associa a
janela Saída a `Alt+Shift+B` (`⌥⇧B`), como o IntelliJ IDEA faz; os outros
mapas de teclas não associam nada por padrão, e qualquer comando `maven.*` pode ser associado
em [Mapas de teclas e atalhos](/docs/keymaps).

## O console Saída

A aba Maven do console Saída colore as linhas `[ERROR]`, `[WARNING]`,
`BUILD SUCCESS` e `BUILD FAILURE` em todos os temas do editor (e, em qualquer aba, o
carimbo de data e hora, o nível, a thread, o logger, as exceções e os frames de pilha de uma linha de log), e uma localização do compilador
como `App.java:[5,18]` é um link que abre o arquivo nessa linha
e coluna, como as linhas de stack trace já faziam. O seu cabeçalho tem quatro controles
ao lado de Parar e Limpar:

- **Localizar** (a lupa, ou o atalho de Localizar do editor enquanto o console tem
  o foco) abre uma barra de pesquisa sobre a saída. Todas as ocorrências ficam realçadas enquanto a
  barra está aberta, a atual com mais destaque, e a saída que chega nesse meio-tempo
  também é realçada e contada.
- **Filtrar** (o funil, ou *Saída: filtrar*, `buildOutput.filter`) mostra apenas
  as linhas de um nível ou acima, ou que correspondem a um padrão, como o
  [visualizador de logs](/docs/log-viewer) filtra um log. Um stack trace fica com a sua
  linha ERROR, e a saída nova é filtrada à medida que chega.
- **Execução anterior** guarda a execução antes desta atrás de um botão, para que uma falha
  possa ser comparada com o build anterior sem executar de novo; Limpar a descarta.
  Os botões do cabeçalho também são comandos: *Saída: limpar a saída*
  (`buildOutput.clear`), *Saída: mostrar a execução anterior* (`buildOutput.previousRun`)
  e *Saída: parar o trabalho da saída* (`buildOutput.stop`).
- **Salvar saída…** grava o console em um arquivo (`maven-output.txt` é
  sugerido).
- **Parar** encerra o build, e o cabeçalho do console, a barra de status e Resultados dos
  testes passam a dizer **Parado**, e não um código de saída ou "A execução falhou".

Iniciar uma tarefa enquanto outra roda pergunta **Parar e executar**: a nova tarefa começa
assim que o build parado terminar. O console guarda os 200.000
caracteres mais recentes e avisa no topo quando descartou saída mais antiga.

## O submenu Maven

Um submenu **Maven** aparece onde quer que haja um pom à mão: em um `pom.xml` no
menu de contexto do editor, e em uma pasta ou em uma linha `pom.xml` da árvore
Projeto. Ele contém **Atualizar versões de dependências e plugins…**, **Mostrar ações** e **Executar objetivo personalizado…**, e
cada um age sobre o pom em que foi aberto: clique com o botão direito em `moduleB/pom.xml` (ou na sua
pasta) e eles leem, listam e executam esse módulo, não aquele em que está a aba ativa
do editor. Quando essa pasta não é a da aba ativa, a linha de status a indica.
*Repetir última execução* e *Parar* valem para a janela inteira, então não estão no submenu; a
paleta e a janela de ferramentas os mantêm. Dentro do submenu as entradas perdem
o prefixo "Maven:", já que o submenu já o indica.

Um único construtor serve as três superfícies, então elas sempre oferecem as mesmas ações.
Ele não oferece nada quando o Maven está desativado, quando não há pom acima da pasta, ou em
um arquivo que não é ele próprio um `pom.xml`.

## Novo projeto Maven

**Maven: novo projeto Maven…** (`maven.newProject`) cria um projeto a partir de um
arquétipo e o abre em uma janela própria. Ele está no menu Arquivo (**Novo projeto ▸
Projeto Maven…**), no submenu **Novo ▸** da árvore Projeto sobre uma pasta, e na paleta, onde
**Maven: novo projeto Maven na pasta…** (`maven.newProjectHere`) pergunta primeiro a pasta
pai. Ele executa o seu próprio Maven (o comando personalizado, senão o `mvn` no seu
`PATH`), nunca um wrapper encontrado na pasta de destino, e avisa antes de o
assistente abrir quando não há nenhum. Esse Maven roda no **JDK padrão** escolhido
em Ferramentas de compilação, e enquanto ele gera, a janela Saída abre em uma aba **Novo
projeto** e uma tarefa em segundo plano aparece na barra de status.

O seletor de arquétipos começa com uma **lista selecionada de oito** que geram e
compilam em um JDK atual: os `maven-archetype-quickstart`, `-webapp`,
`-simple`, `-site` e `-plugin` (1.5) da Apache, os `javafx-archetype-simple` e
`javafx-archetype-fxml` do OpenJFX, e o `camel-archetype-java` do Apache Camel. Abaixo deles,
**Arquétipo personalizado…** aceita um `groupId:artifactId:version`, e **Carregar o
catálogo completo…** baixa o catálogo do Maven Central. Esse arquivo tem cerca de 18 MB e lista
todas as versões publicadas de todos os arquétipos; o Editora o lê em fluxo e gera uma linha por
arquétipo na sua versão mais recente (cerca de 3.800 linhas) e guarda o resultado em cache em
`~/.editora/cache/archetype-catalog.json` por um dia; depois disso, o próximo carregamento
pergunta ao Central se o arquivo mudou antes de baixá-lo de novo. Um download que
falha recorre às linhas em cache, ou à lista selecionada, mostrando o
erro. Cada linha diz `groupId:artifactId:version — description`, digitar
filtra pelas duas partes, e onde o catálogo lista um arquétipo selecionado, a versão fixada
da lista selecionada prevalece. Um arquétipo selecionado roda de imediato; um que você digitou ou carregou é
código de terceiros, então o assistente pergunta antes de o Maven baixá-lo e executá-lo. A
pergunta indica o repositório do arquétipo; **Gerar** o permite uma vez,
**Confiar e gerar** também pula a pergunta para esse arquétipo até o
Editora ser fechado, e **Cancelar** volta ao formulário com os seus campos preservados.
**Maven: definir URL do catálogo de arquétipos…** (`maven.setArchetypeCatalogUrl`) aponta
*Carregar o catálogo completo…* para outro lugar (apenas `https`).

O formulário pede então o nome, a localização e as coordenadas. O pacote é
derivado do group id e do artifact id em minúsculas, como o IntelliJ faz
(`my-app` vira `my_app`). A linha de status abaixo do formulário diz qual campo
ainda bloqueia **Criar**, e quando o formulário está completo ela diz *Vai criar
\<folder\>*, com uma localização relativa ou com `~` resolvida para a pasta a que se refere.
A pasta pode existir se estiver vazia; uma pasta com arquivos é recusada. Uma
seção **Avançado** recolhida aceita a `<url>` do projeto, a release do Java
(para o arquétipo quickstart, ela é passada como o próprio
`javaCompilerVersion` do arquétipo) e a opção **Atualizar dependências e plugins para as versões
mais recentes** descrita abaixo. Quando o arquétipo está no seu repositório
local, uma seção **Propriedades do arquétipo** lista as propriedades que o
arquétipo declara (uma versão do JavaFX ou do JUnit, por exemplo) com os seus valores padrão; um
valor que você deixa vazio mantém o que o arquétipo escreve.

O `pom.xml` gerado abre na janela do novo projeto, e o projeto
recebe uma configuração de execução para a sua classe principal cujo
[passo antes do lançamento](/docs/run-debug#a-step-before-the-launch) é
`maven:compile` e cujo diretório de trabalho fica vazio (a raiz do projeto), então
o primeiro Executar compila antes de iniciar. Um arquétipo JavaFX não recebe configuração
de execução, porque a sua classe principal não pode ser iniciada como um simples programa
de classpath; a linha de status diz para executá-lo com `javafx:run`. Um projeto gerado
dentro de um agregador aberto é adicionado aos `<modules>` desse agregador e continua sendo um
módulo dele, em vez de abrir como um segundo projeto.

## Atualizar as versões de um projeto existente

**`maven.updateVersions`** confere as dependências e os plugins do `pom.xml` mais próximo
com o Maven Central e **mostra o que mudaria antes de gravar
qualquer coisa**. As consultas rodam em paralelo em uma tarefa em segundo plano; elas param na
primeira falha de conexão (*Não foi possível contactar o Maven Central*), e
executar o comando de novo enquanto uma verificação está em andamento cancela a primeira. O
diálogo lista uma **caixa de seleção por linha**, atual → mais recente, agrupadas em
**Dependências**, **Importações BOM**, **Plugins**, **Pai** e **Propriedades**;
um salto do número inicial (JUnit 5 → 6) leva uma etiqueta **maior**, e uma importação
BOM tem o seu próprio grupo porque o seu aumento muda a versão de tudo o que ela gerencia.
Desmarque as linhas que você não quer, ou recuse o diálogo inteiro. Nada é
gravado até você aceitar.

A atualização é aplicada **pelo buffer aberto como uma única edição**, então um
`C-z` desfaz tudo e o buffer fica modificado para você salvar.
Só um pom que não está aberto é gravado direto no disco.

Ela tem três limites:

- O marcador `<release>` do Maven Central **não é considerado confiável**. Ele significa "a mais recente
  publicada que não é snapshot", o que para o `maven-surefire-plugin` foi um milestone durante
  anos; em vez disso, a lista completa de versões é filtrada por estabilidade.
- Uma versão **nunca anda para trás**, o que um definir-como-mais-recente sem proteção
  faria com um pom fixado de propósito. As versões são ordenadas pelas próprias
  regras do Maven (uma adaptação do seu `ComparableVersion`), não como semver, então um número vence um
  qualificador e `guava 33.0.0-jre` nunca é "atualizado" para `r09`; um candidato cujo
  número inicial é menor que o atual também nunca é oferecido.
- Uma **versão definida por propriedade** (`${junit.version}`) nunca é reescrita no
  lugar, e um intervalo (`[2.0,3.0)`) ou `LATEST` / `RELEASE` também não. Quando a
  propriedade é declarada neste pom e referenciada **apenas em elementos
  `<version>`**, o diálogo oferece a própria propriedade em **Propriedades**, então
  a forma moderna de fixar versões fica coberta. Uma propriedade usada também em outro lugar (uma
  configuração de plugin, um filtro de recursos) é deixada de lado, assim como um nome que
  os próprios `<properties>` do pom não declaram, como `${project.version}`.

O rodapé do diálogo conta o que não foi verificado e por quê: *3 versões não foram
verificadas: 2 definidas por propriedade, 1 herdada*. Uma dependência ou um plugin sem
`<version>` própria é *herdado*: a sua versão vem de um pai ou de um
BOM, e escrever uma mudaria a forma como ele é resolvido. Em um módulo, o diálogo
oferece a **versão do pai** como uma linha e um botão **Verificar o pom.xml pai**
que roda a mesma verificação no pai encontrado por meio de `<relativePath>`.
Um pom que não fixa nada próprio avisa isso com as mesmas duas contagens. Cada
artefato é resolvido de forma independente, então uma coordenada ausente do Central
deixa essa versão como está em vez de fazer o resto falhar.

A mesma opção é oferecida de antemão ao
[gerar um novo projeto](#new-maven-project): a opção **Atualizar
dependências e plugins para as versões mais recentes** do assistente resolve ambos por este
mesmo caminho do Maven Central e o mesmo filtro de estabilidade, então um projeto novinho nunca
começa em um milestone ou beta, e o status informa as duas contagens (*Versões
atualizadas: 3 dependências, 2 plugins*).
