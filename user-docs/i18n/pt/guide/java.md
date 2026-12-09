---
title: Java
description: "O servidor de linguagem Java e as suas refatorações, projetos Java e a depuração de Java: substituição de código a quente, threads e depuração pelo Maven ou pelo Gradle."
source: 189317ad4854
---

O Java recebe inteligência de código do Eclipse JDT LS (`jdtls`), executa um arquivo-fonte compacto, um programa de arquivo único ou qualquer classe principal a partir do gutter, e depura com o adaptador de depuração Java. O que todas as linguagens compartilham está nas páginas de [servidores de linguagem](/docs/lsp), de [execução](/docs/run-debug) e de [depuração](/docs/debugging); esta página trata do que é próprio do Java.

## Servidor de linguagem

<a id="the-java-server-and-your-project"></a>

- **Pastas não confiáveis.** Em uma pasta em que você não confiou, o jdtls inicia
  sem o build Maven ou Gradle do projeto, e o arquivo avisa isso com
  **Confiar na pasta**; veja
  [Servidores que carregam o build de um projeto](/docs/lsp#servers-that-load-a-projects-build).
- **Qual jdtls.** A instalação baixa o jdtls **1.63.0**. O [Doctor](/docs/doctor)
  mostra a versão instalada e avisa quando ela é mais antiga, com um botão
  [Atualizar…](/docs/doctor#update-for-servers-older-than-editoras)
  que instala o 1.63.0 e reinicia o servidor com ele.
- **Qual JDK.** O próprio jdtls precisa de um Java recente (25 para o jdtls 1.63, lido
  do jdtls instalado), e recebe um que o Editora encontra mesmo quando o `JAVA_HOME` é
  mais antigo; quando não há nenhum, ele avisa, e a linha do jdtls no Doctor mostra o Java
  em que ele roda e a versão. De dois JDKs da mesma versão, um projeto recebe aquele
  que tem as fontes, para que os nomes de parâmetros e a documentação do JDK apareçam; quando nenhum JDK dessa
  versão as tem, o Doctor diz qual pacote as adiciona, lendo o JDK com que o build
  compila (o `<release>` do plugin do compilador, um pom pai, uma toolchain do Gradle
  ou um catálogo de versões). O
  JDK padrão dos seus projetos, no qual o Gradle também roda, é Configurações → Ferramentas
  de compilação → JDK padrão; senão, o JDK do `java` no seu `PATH`; senão,
  o `JAVA_HOME`; senão, o JDK mais recente instalado. É o JDK em que roda um arquivo Java sem
  ferramenta de compilação, então o jdtls compila um arquivo avulso ou uma pasta simples para o
  Java que o executa, e uma classe do JDK aberta durante a depuração mostra as fontes desse
  JDK. Uma alteração do JDK padrão chega de imediato a um jdtls em execução; só o Java em que
  o próprio jdtls roda espera por **LSP: Reiniciar servidor…** (ou por um reinício de todos os
  servidores). Os daemons do Gradle
  que o jdtls inicia para as suas importações param após 10 minutos ociosos.
- **Fontes das bibliotecas.** Uma classe de biblioteca Maven que você abre (com Ir para a definição,
  por exemplo) recebe as suas fontes quando um repositório as tem: a aba mostra o código real,
  com os nomes de parâmetros e o Javadoc. Uma classe que não as tem é mostrada
  descompilada, e a aba avisa isso com dois botões: **Baixar fontes** procura no
  seu repositório local e no Maven Central (cuja pesquisa pode consultar pelo checksum
  do jar), e **Escolher fontes…** associa um `-sources.jar` ou
  zip do disco, para um jar de `lib/` ou um artefato instalado só localmente. A
  paleta tem os dois como **LSP: Baixar as fontes da biblioteca**
  (`lsp.downloadLibrarySources`) e **LSP: Escolher as fontes da biblioteca…**
  (`lsp.attachLibrarySources`). As fontes de uma biblioteca Gradle vêm do build dela,
  e uma classe do JDK sem fontes é de um JDK sem `src.zip` (veja Qual JDK
  acima). Quando uma biblioteca recebe as fontes, todas as abas dela abertas as mostram
  de imediato. Para baixar de antemão as fontes de todas as dependências, ative Configurações → LSP →
  **Baixar as fontes das bibliotecas ao importar um projeto Java** (desativado por padrão;
  só Maven), ou execute **Exibir: Alternar a transferência das fontes das bibliotecas ao importar**
  (`view.toggleJavaDownloadSources`). Isso vale a partir da próxima importação; **LSP: limpar o espaço de trabalho
  Java e reiniciar** aplica agora. Na primeira vez que um projeto Maven é importado
  com isso desativado, o arquivo Java oferece a opção uma vez (o autocompletar mostra `arg0` para
  os parâmetros de um método de biblioteca até as fontes chegarem): **Baixar fontes**
  ativa a opção e importa o projeto de novo; **Agora não** a deixa desativada.
- **Uma importação que falha diz por quê.** Quando o jdtls não consegue importar o projeto, a barra
  de status mostra o motivo, cada um dos arquivos abertos dele diz **Não verificado**, e Problemas
  lista os erros do próprio arquivo de build. Isso cobre um build Gradle que não roda
  (um arquivo de settings que faz `include` de uma pasta que não existe, por exemplo), um pom que
  não é analisável e um pom do qual o Maven não consegue montar um modelo: uma dependência sem
  `<version>`, um pai que ele não consegue resolver. Uma falha que pertence a um módulo ou
  pasta é mostrada com o nome dele, como em **jdtls (app): o projeto não foi importado**, e
  o resto do projeto continua verificado. Um módulo com
  `<packaging>pom</packaging>` que contém fontes Java avisa que o Maven não compila nenhuma
  delas. Corrija o arquivo de build e salve-o, ou execute **LSP: recarregar configuração do projeto**:
  o projeto é importado de novo, após um erro de modelo de um pom com um espaço de trabalho limpo,
  e uma correção que chega por `git pull` ou por outro editor faz o mesmo. Um projeto
  que é importado com problemas de build (uma dependência Maven ou Gradle que não pode
  ser encontrada) é carregado e verificado, e Problemas os lista. Um arquivo que o build
  deixa de fora de propósito (um projeto de exemplo aninhado, `buildSrc`, uma fonte excluída)
  não faz um projeto saudável parecer quebrado.
- **A pasta do seu projeto fica limpa.** O jdtls guarda o `.project`,
  o `.classpath` e o `.settings/` do Eclipse no próprio espaço de trabalho dele, não no seu projeto.
- **Os arquivos de build sincronizam ao salvar.** Uma alteração no `pom.xml` ou no `build.gradle` chega
  ao classpath quando você o salva, também a de um módulo em uma pasta que você nunca expandiu,
  e o mesmo vale para uma feita fora do Editora (um `git pull`, uma troca de branch).
- **Um servidor por build.** Os arquivos dos módulos de um reactor Maven ou de um build Gradle
  compartilham um servidor mesmo sem um projeto aberto. Uma pasta simples de arquivos `.java`
  com pacotes, e sem arquivo de build, recebe a pasta de fontes certa assim que
  um arquivo é aberto. Os arquivos Java mantêm o servidor até 50.000 linhas.
- **O estilo de código do próprio projeto.** As configurações de importação do IntelliJ no
  `.editorconfig` do projeto (`ij_java_imports_layout`,
  `ij_java_class_count_to_use_import_on_demand`,
  `ij_java_names_count_to_use_import_on_demand`) definem a ordem das importações e quando
  elas viram `*`. O perfil do formatador do Eclipse com que o seu build formata
  (o `<eclipse><file>` ou `eclipse().configFile(…)` do Spotless; senão,
  `eclipse-formatter.xml` na raiz do projeto) é o que Formatar documento usa.
  Editar o perfil, ou removê-lo, tem efeito sem reiniciar o servidor,
  também para um perfil guardado na `.settings` do Eclipse ou em uma pasta `config`, e um
  perfil removido enquanto o Editora estava fechado deixa de formatar do jeito antigo. Um
  projeto que já tem uma pasta `.settings` do Eclipse recebe nela as configurações do compilador
  do jdtls (um `org.eclipse.jdt.core.prefs` versionado muda);
  um projeto sem ela não recebe nenhuma.
- **Lombok.** Para um projeto cujo build declara o Lombok, o jdtls roda com ele como
  agente, usando o jar do Lombok mais recente já presente no seu cache local do Maven ou do Gradle,
  para que os membros que o Lombok gera sejam vistos. Quando nenhum foi baixado
  ainda, o Editora se oferece para baixar o Lombok do Maven Central e reinicia o
  servidor com ele.
- **Análise de nulos.** Em um projeto com anotações de nulidade do JSpecify, `javax.annotation`, Spring ou
  Eclipse, o jdtls verifica o uso de `@Nullable` e `@NonNull`:
  desreferenciar um `@Nullable`, ou retornar null onde `@NonNull` está
  declarado. Ele não reclama de código que o próprio projeto não anota: um
  valor do JDK ou de uma biblioteca não é uma "conversão não verificada", e
  sobrescrever um método de biblioteca não anotado (`Application.start(Stage)`) em um
  pacote `@NullMarked` não é uma "redefinição ilegal", como no NullAway.
- **Um recomeço.** **LSP: limpar o espaço de trabalho Java e reiniciar**
  (`lsp.cleanJavaWorkspace`) apaga o índice do jdtls do projeto e o
  classpath que ele calculou, e depois importa o projeto de novo: a cura para um índice
  desatualizado ou corrompido.

![Shelf.java com o cursor em uma linha cujo tipo está errado e a lista de ações de código aberta no cursor: duas linhas Fix, Change type of label to double e Change type of total to String, e depois uma linha Assist, Add final modifier for label, cada uma descrita em palavras](/screenshots/docs/lsp-code-actions.png "Ações de código abertas no cursor: primeiro as correções, depois as assistências e as refatorações.")

### Refatorações Java que fazem uma pergunta

Três refatorações do menu Ações de código precisam de mais do que a posição do cursor,
então cada uma pergunta antes de rodar. Elas precisam do servidor de linguagem Java.

**Move** depende do que está sob o cursor:

| Sobre | Move para |
| --- | --- |
| Uma classe | outro pacote, escolhido de uma lista |
| Uma classe aninhada | um novo arquivo próprio, ou outra classe |
| Um membro estático | outra classe |
| Um método de instância | um dos seus parâmetros ou campos |

Mover uma classe lista os pacotes das pastas de fontes dela (para uma classe do código
principal: só os pacotes principais), e termina com **New package…**: digite um pacote que ainda não existe e a pasta dele
é criada na pasta de fontes atual. Um Move Instance Method em que o jdtls
encontra problemas os mostra primeiro e só move se você continuar.

**Extract Interface** mostra os métodos da classe como uma lista de caixas de seleção, e depois pede
o nome da interface e o pacote dela.

**Change Signature** apresenta a assinatura do método como uma linha de texto para
editar:

```java
public String greet(Helper helper, int n)
```

Nessa linha você pode renomear o método, mudar a visibilidade ou o tipo de retorno,
e reordenar, renomear, mudar o tipo ou remover parâmetros. Para **adicionar** um parâmetro, escreva-o
como `type name = value`; o valor é o que os chamadores existentes passam para ele:

```java
public String greet(Helper helper, int n, boolean loud = false)
```

Uma linha que não pode ser lida como assinatura de método é rejeitada e nada
muda. Quando Change Signature ou Move altera outros arquivos, eles são listados
primeiro, marcados, como em uma [renomeação](/docs/lsp-editing#rename-preview), e um arquivo que você desmarca
fica como está.

### Assistências só do Java

**O código colado importa o que precisa.** Cole um trecho em um arquivo Java e o servidor
é consultado sobre quais importações o texto colado precisa; elas são adicionadas para você, e só
para os nomes que o texto colado usa. Só o
servidor de linguagem pode fazer isso, porque precisa do resolvedor de tipos. Uma resposta que
perdeu a corrida para a sua digitação é descartada em vez de aplicada a um texto para o qual não
foi calculada. No mapa de teclas do Emacs, um yank (`C-y`) e cada `M-y` recebem as importações
de que o seu texto precisa, cada entrada do kill ring com o arquivo de onde foi recortada, e o `M-y`
continua funcionando depois que essas importações chegam.

**Colar dentro de uma string escapa o texto.** Colado entre as aspas de uma string
Java, `C:\temp "x"` vira `C:\\temp \"x\"`, e linhas coladas viram
strings concatenadas, cada uma terminando em `\n`. Um texto copiado de dentro de um literal de
string é colado como está, já escapado. Em um text block só as barras invertidas (e um
`"""`) são escapadas, e em um literal de caractere a barra invertida e a aspa. Um só Desfazer
reverte a colagem.

**Posicionamento inteligente do ponto e vírgula.** Digitar `;` no meio de uma expressão o coloca
no fim da instrução: `compute(1, 2|)` vira `compute(1, 2);|`. O
ponto e vírgula nunca fica retido esperando o servidor, pois isso faria uma
tecla esperar por uma ida e volta. Ele cai onde você o digitou e se move depois
se o servidor discordar, como um único passo de desfazer. Se você continuar digitando (o muito
comum `;` seguido de Enter), o documento já passou da resposta, então a
correção é ignorada em vez de aplicada tarde.

Os dois precisam do servidor de linguagem Java em execução. As importações do código colado estão **ativadas por
padrão**; o posicionamento inteligente do ponto e vírgula está **desativado por padrão**. Troque qualquer um deles em
Configurações → Conclusão de código, ou com `view.togglePasteImports` e
`view.toggleSmartSemicolon`.

**Reindentar ao digitar** faz o mesmo em `;`, `}` e Enter. É só
indentação, nunca uma reformatação da linha em que você está, e a indentação automática local ainda
age primeiro, então nada parece mais lento e o servidor só corrige os casos em que a
heurística erra. Desativado por padrão: ative em Configurações → Conclusão de código ou
com `view.toggleOnTypeFormatting`.

**Um Javadoc para a declaração abaixo.** Digitar `/**` acima de um método ou de uma classe
fecha o comentário e oferece o modelo **Javadoc comment** do servidor, com
`@param`, `@return` e `@throws` para essa declaração. Pressionar Enter em vez disso
divide o comentário como de costume.

**Organizar importações e formatar ao salvar.** **Organizar importações ao salvar (Java)** e
**Formatar ao salvar (Java)**, em Configurações → Conclusão de código → Recursos do servidor
de linguagem, arrumam um arquivo Java depois que você o salva, e o salvam de novo quando isso o
alterou, como fazem as Actions on Save do IntelliJ. Os dois vêm desativados por padrão. O salvamento automático nunca
os executa, já que organizar as importações enquanto você digita removeria uma que você
acabou de adicionar, e uma importação ambígua é deixada de fora em vez de perguntada. Enquanto
Organizar importações está perguntando qual classe importar, salvar não executa nenhum deles,
então a sua resposta continua valendo.

**Limpezas.** **Código → Limpar arquivo** aplica as limpezas do jdtls que você marca
em **Limpezas Java → Escolher limpezas…** na mesma página de Configurações: adicionar `@Override`
e `@Deprecated`, remover modificadores redundantes e chamadas `super()`, qualificar
membros, adicionar `final`, usar `instanceof` com pattern matching, expressões switch,
lambdas, try-with-resources e text blocks, e mais (19 no total). As quatro primeiras
vêm ativadas por padrão; as outras reescrevem o código, então a escolha é sua.
**Limpar ao salvar (Java)** as executa depois de um salvamento explícito, antes de Organizar
importações e Formatar.

## Execução

**Executar arquivo** (`file.run`: `C-c r` no mapa de teclas do Emacs, Ctrl+Shift+B (⌘⇧B no macOS) no VS Code) executa um arquivo-fonte
compacto, um programa de arquivo único (`java File.java`) ou um script shebang
`java --source`. Em um projeto Maven ou Gradle, todo `main` recebe um ▶ no gutter e
roda com o classpath do projeto. Uma aplicação JavaFX também roda: os jars do JavaFX
vão para o module path com `--add-modules`, como o `javafx:run` os coloca,
a menos que as opções da JVM da configuração já definam `--module-path` ou
`--add-modules`. Executar e Depurar fazem isso. Com o JavaFX 24 ou posterior ele também
concede `--enable-native-access` aos módulos do JavaFX que carregam código nativo, então o
JDK 24 e posteriores não mostram um aviso de "restricted method" a cada execução. Veja
[Executar arquivos](/docs/run-debug#running-files) e
[Executar a classe principal de um projeto](/docs/run-debug#running-a-projects-main-class).

## Testes

Os testes JUnit em um projeto Maven ou Gradle recebem um ▶ no gutter em cada teste
e classe de teste. **Executar teste no cursor** (`test.runAtCaret`) executa o teste em que
o cursor está pela ferramenta de compilação, e os resultados preenchem Resultados dos testes; veja o
[executor de testes](/docs/test-runner). Os testes que iniciam contêineres com o Testcontainers
rodam do mesmo jeito, desde que haja Docker ou Podman; veja
[Testcontainers](/docs/test-runner#testcontainers).

![A janela de ferramentas Resultados dos testes após uma execução do Maven: 9 de 9 testes aprovados com a barra toda verde e 2,0 s, um campo de filtro, a árvore dos métodos de ShelfTest cada um marcado com o seu tempo, e o resumo da execução à direita: 9 aprovados, 0 falharam, 0 ignorados](/screenshots/docs/test-results.png "Resultados dos testes após uma execução de testes do Maven: as contagens no cabeçalho, cada teste na árvore.")

## Depuração

Fontes `.java` compactas e arquivos shebang Java `--source 25+` sem extensão podem
ser depurados com pontos de interrupção, passo a passo e variáveis locais. O Editora mapeia
os pontos de interrupção e os frames da pilha para o arquivo original e remove os arquivos
compilados temporários depois da sessão. A depuração de Java precisa do servidor de linguagem
Java e do adaptador de depuração descritos abaixo. Em uma pasta em que você não
[confiou](/docs/trusted-folders), o servidor de linguagem Java roda
sem o build Maven ou Gradle do projeto, então confie na pasta antes de
depurar o código de um projeto.

Os testes JUnit são depurados pelo ícone no gutter, com *Depurar teste no cursor*, ou
com Depurar no arquivo de teste (veja [Iniciar uma sessão Java](#starting-a-java-session)),
incluindo os testes dentro de classes `@Nested`; veja o
[executor de testes](/docs/test-runner).

### Iniciar uma sessão Java

**Depurar** em um arquivo Java depura o próprio `main` desse arquivo. Quando o arquivo não tem
`main` e a pasta dele tem uma única classe principal, Depurar executa essa classe, e o
console de depuração diz qual programa roda. O ▶ de depuração do gutter e Depurar em um arquivo
usam a [configuração de execução](/docs/run-debug#run-configurations) salva que indica a mesma
classe, então os argumentos, as opções da JVM, o ambiente, a pasta de trabalho e o JDK dela
valem, como valem para o ▶ de execução. Antes de um início Java, o Editora salva todos os arquivos
Java não salvos do projeto.

Em um arquivo de teste JUnit de um projeto Maven ou Gradle, Depurar depura o teste no
cursor, ou a classe inteira quando o cursor está fora de um teste, como faz Depurar
teste. O cursor nas anotações de um teste, como `@Test`, conta como dentro desse
teste. Um arquivo com um `main` próprio é iniciado como programa.

Em um projeto Maven ou Gradle, Depurar compila primeiro, para que o programa rode o código
que você vê. Depurar em um arquivo compila o projeto com o servidor de linguagem Java: se
essa compilação encontrar erros de compilação, nada é iniciado, o console de depuração lista
os erros como links para as linhas deles (com caminhos relativos ao projeto), a
barra de status dá o número deles, e a janela Depurar mostra "Não iniciado: a
compilação falhou". Se o projeto não pôde ser importado, o console diz isso
em vez disso; quando os erros mencionam uma versão do Java, escolha outro JDK padrão em
**Configurações → Ferramentas de compilação**. Se a compilação não puder rodar, o programa inicia mesmo assim,
e o console avisa quando um arquivo de classe está faltando ou é mais antigo que a
fonte.

*Depurar classe principal* e Depurar em uma configuração salva compilam com a ferramenta
de compilação quando **Compilar antes de Executar e Depurar** está ativado (o padrão): Maven `compile`,
ou `test-compile` para uma classe em `src/test`; Gradle `compileJava` ou
`compileTestJava`. A compilação roda no console de depuração, pelo mesmo Maven
ou Gradle que a árvore de tarefas usa, e uma compilação que falha aborta o início.
Com a configuração desativada, eles compilam com o servidor de linguagem Java, como faz Depurar em um arquivo.
Em um projeto Gradle, o servidor de linguagem Java também compila depois do Gradle, já que
o programa roda a partir dos arquivos de classe que ele escreve, para que o programa rode o código
que você editou. O daemon do Gradle que essa compilação inicia para após 10 minutos
sem trabalho. Parar durante qualquer uma das compilações cancela o início. Uma configuração de execução
com um [passo antes do início](/docs/run-debug#a-step-before-the-launch) usa esse passo como a sua
compilação. O passo de uma configuração Java roda na raiz do projeto, qualquer que seja a
pasta de trabalho da configuração.

Uma classe com uma linha `package` em uma pasta sem `pom.xml` nem build Gradle
também pode ser depurada, e uma classe assim tem **Depurar arquivo** no menu de
contexto do editor. Em uma janela de projeto para uma pasta assim, *Depurar classe principal* e
Depurar em uma configuração Java salva funcionam, e o programa roda na raiz do
projeto.

Um arquivo `.java` avulso, ou uma pasta de projeto sem Maven nem Gradle, é compilado pelo
servidor de linguagem Java antes de cada Depurar, então o programa sempre roda o
código que você salvou. Quando essa compilação reporta erros ou não pode rodar (uma pasta com
vários pacotes pode ser mais do que o servidor de linguagem resolve sem uma
ferramenta de compilação), o Editora compila o arquivo com `javac` a partir da raiz de fontes que a
linha `package` indica. O `javac` compila só o código que o programa usa, então só
os erros ali impedem o início, listados no console de depuração como em um projeto
Maven; um arquivo quebrado que o programa nunca usa, ou um teste JUnit sem JUnit,
não impede. Código que não compila nunca roda. O passo antes do início de uma
configuração roda primeiro, e a compilação depois dele. O programa roda no
JDK padrão; senão, no `java` do seu `PATH` (veja
[Em qual runtime um programa roda](/docs/run-debug#which-runtime-a-program-runs-under)).
Quando a pasta do JDK padrão não existe mais, o console de depuração diz isso e
o `java` do seu `PATH` executa o programa. Um arquivo-fonte compacto é sempre
compilado pelo `javac`.

Enquanto o servidor de linguagem compila antes de um início, a janela Depurar mostra
*Compilando…* desde o momento em que você pressiona Depurar, e Parar cancela o início.

**Iniciar / Continuar** (e o ▶ verde da janela Depurar), **Depurar arquivo** no
menu de contexto do editor e Depurar teste fazem uma verificação antes de iniciar.
Iniciar / Continuar em uma sessão pausada a continua. Para outro arquivo, uma sessão
que está pausada, em execução ou ainda iniciando (compilando, esperando um
teste começar ou esperando você escolher uma classe principal) só é substituída
depois que você concorda, por exemplo com *Main.java está pausado no depurador. Pará-lo
e depurar App.java em vez dele?* Para o mesmo arquivo, a barra de status diz que ele já
está sendo depurado e se está em execução, pausado ou ainda iniciando. Esc
no seletor de classe principal cancela o início.

**Depurar: Anexar a um programa em execução…** (`debug.attach`) em um arquivo Java se anexa
a uma JVM que está esperando um depurador. Na primeira vez em um projeto, ele pede o
`host:port`, oferecendo `localhost:5005`. Depois disso, lista os endereços a que este
projeto se anexou, no máximo oito e o mais recente primeiro, depois **Outro
endereço…**, que pede um, oferecendo o mais recente, e por último
**Um programa desta máquina…**, que abre
[Anexar a um processo](/docs/debugging-sessions#attach-to-process). A lista fica guardada
com o projeto, então continua lá depois de um reinício. Quando nada está escutando no
endereço, o console de depuração mostra a opção `-agentlib:jdwp` que inicia uma JVM
escutando nele.

**Depurar: anexar novamente** (`debug.reattach`, `C-c C-d S-a`) se anexa de novo ao
último endereço a que este projeto se anexou, sem perguntar. Antes do primeiro anexo,
a barra de status diz para usar Anexar a um programa em execução. Anexar novamente está em
**Executar ▸ Iniciar e anexar**.

Quando a depuração Java não consegue iniciar, a barra de status diz o que
falta: o LSP está desativado, o servidor de linguagem Java está desligado, ou o jdtls ou o
java-debug não foi encontrado. O cartão Java de **Configurações → Depuração** tem um
botão **Instalar…** para o que falta.

### Passo a passo no código Java

Entrar ignora as classes do JDK (`java.*`, `javax.*`, `jdk.*`, `sun.*`, `com.sun.*`
e mais algumas) e os métodos sintéticos, e as variáveis de um frame incluem os campos
estáticos da classe dele. Você pode desativar qualquer um dos dois no cartão Java de
**Configurações → Depuração**: **Entrar ignora as classes do JDK e os métodos sintéticos**
e **Mostrar os campos estáticos em Variáveis**. Para que Entrar passe por cima também das suas classes ou
das de uma biblioteca, adicione-as a [Não entrar](/docs/debugging-values#dont-step-into).

Quando você entra mesmo assim no código do JDK ou de uma biblioteca, ou clica em um frame desses na
pilha de chamadas, a fonte dele abre em uma aba somente leitura. Uma parada em um ponto de interrupção, uma
Pausa ou uma exceção continua selecionando o frame mais próximo do seu próprio código.

**Depurar: Entrar de forma seletiva…** (`C-c C-d s`, também em Executar ▸ Passo a passo) lista as
chamadas da linha atual na ordem em que rodam, por exemplo `twice(1)`,
`twice(2)` e `add(twice(1), twice(2))`. Escolha uma para entrar nela. Em uma linha
com uma única chamada, ele entra direto. A lista fecha quando o programa segue
em frente.

**Depurar: Reiniciar frame** (`C-c C-d f`, o menu de contexto da pilha de chamadas, ou
Executar ▸ Passo a passo) executa de novo o método do frame selecionado desde a primeira linha
e pausa ali. Fica desativado no frame mais de baixo.

Se a conexão com o depurador se perder, o Editora encerra o programa de imediato e
diz isso no console de depuração e na barra de status.

![Shelf.java pausado na linha 52 em checkout, com total, subtotal e item.name() fixados na linha 54, a chave de fechamento do laço, que mostra ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook", e a janela Depurar abaixo com a pilha de chamadas e Variáveis](/screenshots/docs/debug-pinned-values.png "Três valores fixados em uma linha, avaliados na parada.")

### Threads em um programa Java

**Pausar** para o programa Java inteiro: todas as threads são suspensas, não só a
que está na tela. **Continuar** depois de uma Pausa retoma todas as threads. Um passo entre
as duas roda só a thread em que você avança, e o Continuar seguinte ainda retoma
todas.

Por padrão, um ponto de interrupção, uma exceção ou um passo param só a thread que
os atingiu, e as outras threads do programa continuam rodando. Para parar todas, ative
**Suspender todas as threads quando uma para** no cartão Java de **Configurações →
Depuração** (desativado por padrão). Continuar então retoma todas as threads. A configuração
tem efeito na próxima sessão de depuração.

Para pausar ou retomar uma thread e deixar as outras como estão, use a
[visualização Threads](/docs/debugging-threads#threads-view).

### Editar durante uma sessão

O programa em execução mantém o código com que foi iniciado. Quando você edita um arquivo
durante uma sessão, o Editora faz corresponder os pontos de interrupção e a linha parada ao código
que o programa roda, para que fiquem nas linhas certas. Em uma parada em um arquivo editado,
a barra de status diz que o programa ainda roda o código com que começou. Um
ponto de interrupção em uma linha que você altera no lugar, reindenta ou envolve em um bloco (como
um `if`) continua funcionando e parando ali; quando você divide uma linha em duas, o
ponto de interrupção fica na primeira metade. Um ponto de interrupção em uma linha que você adicionou durante
a sessão é mantido, e o hover dele diz que ele tem efeito na próxima
sessão. Para rodar o código novo, reinicie a sessão, ou deixe a
[substituição de código a quente](#hot-code-replace) carregar uma alteração no corpo de um método.

### Substituição de código a quente

Durante uma sessão Java, salvar um arquivo `.java` carrega a alteração no programa
em execução sem reiniciá-lo. O Editora compila o projeto com o servidor de linguagem
Java e envia as classes alteradas ao programa. O console de
depuração e a barra de status dizem quais classes foram substituídas, ou por que nenhuma
foi:

- o projeto tem erros de compilação: corrija-os e salve de novo;
- o programa recusou a alteração, com o motivo. Uma alteração no corpo de um método
  pode ser carregada; uma alteração como adicionar ou remover um método ou um campo precisa
  de um reinício, e o console avisa;
- para um arquivo sem Maven nem Gradle, o programa roda um Java mais antigo do que aquele para o qual o
  código foi compilado ("o programa usa Java N, mas o código foi compilado para
  Java M"): escolha o JDK do programa como JDK padrão em **Configurações → Ferramentas
  de compilação**, ou reinicie a sessão;
- o servidor de linguagem Java não conseguiu compilar o projeto;
- a sessão roda classes compiladas com `javac`, porque o servidor de linguagem
  Java não consegue compilar a pasta: reinicie a sessão para rodar as suas edições;
- o programa já roda este código.

Uma alteração em um método que está rodando quando você salva também é aplicada. Esse método
segue com o código antigo até retornar, e o frame dele na pilha de chamadas
mostra "código antigo (substituído enquanto rodava)". Para rodá-lo de novo com o código novo,
selecione o frame dele e use **Depurar: Reiniciar frame**. O primeiro método de uma
thread, como `main`, não tem chamador para executá-lo de novo, então mantém o código antigo
até o programa reiniciar, e o console avisa.

Escolha quando isso acontece com **Aplicar alterações de código a um programa Java em execução**
no cartão Java de **Configurações → Depuração**:

| Opção | O que salvar faz |
| --- | --- |
| **Ao salvar** (padrão) | carrega a alteração quando você mesmo salva um arquivo; o salvamento automático não |
| **Só com “Depurar: Aplicar alterações de código”** | mostra uma dica na barra de status; execute **Depurar: Aplicar alterações de código** (`C-c C-d h`, Executar ▸ Depurador) para carregar as alterações salvas |
| **Nunca** | nada; Depurar: Aplicar alterações de código avisa que está desativado |

Depurar: Aplicar alterações de código carrega só o que está salvo. Quando a aba Java ativa
tem edições não salvas, o console avisa.

A substituição de código a quente também funciona em uma sessão anexada e nas sessões de Depurar teste e de Depurar
via ferramenta de compilação. Ali o programa roda as classes que a sua ferramenta de compilação
compilou, então pode ser recusada uma alteração que uma sessão iniciada pelo Editora
aceitaria; o console então diz para reiniciar.

## Depurar pela ferramenta de compilação

Algumas aplicações foram feitas para ser iniciadas pela ferramenta de compilação e não por um simples
comando `java`. **Depurar: Depurar via ferramenta de compilação** (`debug.viaBuild`) inicia a
aplicação em uma JVM suspensa pelo Gradle (`run` ou `bootRun`) ou, para um projeto Maven Spring
Boot, pelo `spring-boot:run` com um agente JDWP. O Editora
observa a saída do build à procura do banner do JDWP e anexa o depurador quando a
aplicação está escutando. Isso complementa *Depurar classe principal*, que usa o servidor
de linguagem; um `main` Maven simples não tem um mecanismo uniforme de depuração pela ferramenta de compilação, então use
*Depurar classe principal* nesse caso. Dois casos são apontados na barra de status: um
`spring-boot-maven-plugin` cuja configuração define os seus próprios `<jvmArguments>`
substitui o agente de depuração que o Editora passa, então o início avisa de antemão, e um
build ainda rodando após 45 segundos sem banner diz que a aplicação pode ter
iniciado sem o agente e aponta para *Depurar classe principal* ou para a
configuração do plugin.

Para [Depurar teste](/docs/test-runner) e Depurar via ferramenta de compilação, no
Maven e no Gradle, toda JVM que o build inicia escuta em uma porta livre, então uma
porta 5005 ocupada não atrapalha. O Gradle e o `spring-boot:run` imprimem o
banner do JDWP, que o Editora lê para saber a porta. Uma JVM de testes do Maven é diferente:
o Surefire 3 só imprime esse banner depois que o teste rodou, então o Editora escolhe
a porta ele mesmo, passa-a em `-Dmaven.surefire.debug` e se anexa assim que
o fork escuta; a única linha "Debugger failed to attach: handshake failed"
que a JVM imprime é a verificação de porta do Editora, não um erro. Para o Gradle, o Editora
passa um init script que adiciona o agente de depuração à
tarefa `test`, `run` ou `bootRun`. Um build Gradle que roda em outra
máquina usa `--debug-jvm` e a porta fixa 5005. Quando uma execução inicia
várias JVMs, por exemplo JVMs de teste em fork, o Editora se anexa a cada uma por vez,
à medida que a sessão anterior termina. **Parar** em
uma sessão assim também encerra a execução de testes ou o build que iniciou a JVM, com as
JVMs que ainda estiverem esperando.
