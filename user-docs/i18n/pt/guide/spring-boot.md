---
title: Spring Boot
description: "Autocompletar, hover e verificações para o application.properties e o application.yml de um projeto Spring Boot, e para os beans e mapeamentos de requisições nos arquivos Java, pelo próprio servidor de linguagem do Spring."
source: f6dbe4fcd349
---

Em um projeto Spring Boot, o `application.properties` e o `application.yml` conhecem
as chaves de configuração do Spring Boot, e os arquivos Java conhecem os beans e os
mapeamentos de requisições do projeto. Você recebe autocompletar enquanto digita uma chave, o
tipo, o valor padrão e a descrição da chave no hover, e um relatório das chaves e dos valores
que estão errados. A ajuda vem do servidor de linguagem Spring Boot do Spring
Tools, o mesmo servidor que o VS Code e o Eclipse usam. Ele lê os metadados de configuração
de todas as bibliotecas no classpath do projeto, então também conhece as chaves dessas
bibliotecas.

O resto de um projeto Spring Boot é Java, Maven e Gradle: veja [Java](/docs/java)
para o servidor de linguagem, a execução e a depuração (*Depurar via ferramenta de compilação* executa
`spring-boot:run` ou `bootRun`), e [Maven](/docs/maven) e
[Ferramentas de compilação](/docs/build-tools) para o build.

## Criar um projeto Spring Boot

**Arquivo → Novo projeto → Novo projeto Spring Boot…** (ou **Spring Boot: novo
projeto…** na paleta de comandos, ou **Novo → Projeto Spring Boot…** em uma pasta
da árvore do projeto) cria um projeto novo com o
[Spring Initializr](https://start.spring.io), o serviço por trás do gerador de
projetos do próprio Spring. O formulário pede:

- o nome do projeto, a pasta onde ele fica, o grupo e o pacote dele
  (preenchido a partir do grupo e do nome até você mudá-lo). A pasta
  começa ao lado do projeto da janela, não dentro dele; uma pasta dentro de um projeto
  é permitida, e o formulário avisa isso;
- o build (Maven, ou Gradle com a DSL Groovy ou Kotlin), a linguagem,
  a versão do Spring Boot, a versão do Java, o empacotamento (jar ou war) e o
  formato de configuração (`.properties` ou YAML), cada um começando no que o
  start.spring.io sugere;
- os starters, agrupados por categoria, cada um com a sua descrição: digite para
  pesquisá-los por nome, id, grupo ou descrição. <kbd>Enter</kbd> na
  pesquisa escolhe a primeira correspondência (ela fica destacada), e <kbd>Down</kbd> entra
  na lista, onde <kbd>Space</kbd> ou <kbd>Enter</kbd> escolhe a linha.
  O que você escolheu aparece como chips acima da lista: clique no × de um chip, ou pressione
  <kbd>Enter</kbd> nele, para retirá-lo. Um starter que não funciona com a
  versão do Spring Boot escolhida não é listado, e um que você escolheu é retirado quando
  você muda para uma versão que ele não suporta: o formulário diz o que
  retirou.

**Criar** (ou <kbd>Ctrl</kbd>+<kbd>Enter</kbd>, <kbd>Cmd</kbd>+<kbd>Enter</kbd>
no macOS) baixa o projeto do start.spring.io, descompacta-o na
pasta e o abre em uma janela própria. O formulário fica aberto enquanto ele baixa;
se isso falhar, o motivo aparece no formulário e tudo o que você escolheu continua
lá para tentar de novo. Um projeto Java abre na sua classe
de aplicação, com uma configuração de execução **Spring Boot** que compila o projeto com
o próprio wrapper Maven ou Gradle dele primeiro. Um projeto Kotlin ou Groovy abre no seu
arquivo de build, sem configuração de execução, e a barra de status diz como executá-lo:
com **Depurar via ferramenta de compilação** (`spring-boot:run` ou `bootRun`). **Criar** fica desativado enquanto a pasta
contém algo, e nunca substitui um arquivo ou pasta que apareça ali
nesse meio-tempo.

O que você escolhe é enviado ao start.spring.io, que cria o projeto; o formulário
avisa isso. Sem conexão com o start.spring.io, o comando diz que não consegue
alcançá-lo e não abre nada. Para um projeto a partir de um arquétipo Maven, use
**Arquivo → Novo projeto → Novo projeto Maven…** (veja [Maven](/docs/maven)).

### Adicionar starters a um projeto

**Spring Boot: adicionar starters…** na paleta de comandos (ou **Adicionar starters…** na
janela de ferramentas Spring Boot) adiciona starters ao projeto em que você está, como o
*Edit Starters* do IntelliJ IDEA:

1. Ele encontra o `pom.xml`, o `build.gradle` ou o `build.gradle.kts` do projeto (o
   mais próximo acima do arquivo ativo, em um projeto que usa Spring Boot) e
   o abre.
2. Ele pede ao Spring Initializr os starters da versão do Spring Boot do projeto,
   lida do build: a versão do `spring-boot-starter-parent` ou do
   `spring-boot-dependencies` em um pom, ou a versão do plugin
   `org.springframework.boot` em um build Gradle. Quando o
   arquivo de build não a indica, a versão vem do que o build
   herda: os poms pais de um módulo (e as propriedades deles), ou o build raiz de um
   subprojeto Gradle, o `pluginManagement` do `settings.gradle`, o
   catálogo de versões (`gradle/libs.versions.toml`) ou o `gradle.properties`. O
   formulário indica o arquivo de onde ela foi lida. Quando nada a indica (um pom pai
   da empresa vindo de um repositório), o Editora pergunta a versão a você em vez
   de usar a mais recente do Initializr, cujos starters podem não existir no Spring Boot
   do seu build.
3. O seletor é o de Novo projeto Spring Boot: starters agrupados por categoria com
   as suas descrições, uma pesquisa em que **Enter** escolhe a correspondência destacada e
   **Down** entra na lista, e as suas escolhas mostradas como chips. Os starters que o
   build já tem, incluindo os que um build Gradle indica pelo catálogo de versões
   (`libs.spring.boot.starter.web`), aparecem marcados e com a indicação *no
   build*. Escolha os que quer adicionar e clique em **Rever alterações**.
4. A alteração abre como um diff: cada starter escrito como o Initializr o escreve
   (escopo, `optional` para um processador de anotações como o Lombok, a
   versão quando o Spring Boot não a gerencia), com o BOM de que precisa (um
   import em `dependencyManagement` em um pom, um `mavenBom` no Gradle, ou uma dependência
   `platform` quando o build não aplica o plugin
   dependency-management do Spring) e qualquer repositório em que esteja publicado. Um
   processador de anotações também vai para os `annotationProcessorPaths` de um pom,
   já que o JDK 23 não roda nenhum processador que esteja só no class path: adicionado aos
   caminhos que o pom tem, ou, em um pom sem nenhum, ao `maven-compiler-plugin`
   como o Initializr o escreve, com os processadores que o Initializr conhece e que o
   build já tem (com os caminhos definidos, o Maven roda só os processadores listados
   ali; o diff avisa isso). O resto do build fica como você o escreveu.
5. Aceite e a alteração vai para a aba do arquivo de build, como uma edição que você
   pode desfazer; salve o arquivo para mantê-la. Se o arquivo mudou enquanto você olhava,
   nada é adicionado.

O Initializr só conhece as versões do Spring Boot que oferece a projetos novos (4.0
e posteriores no start.spring.io, no momento em que isto foi escrito). Para um projeto mais antigo,
como um de Spring Boot 3, um cartão diz quais versões esse Initializr
serve e o que você pode fazer: adicionar os starters à mão, levar o build a uma
versão que ele serve, ou usar um Initializr que ainda sirva a sua (**Spring
Boot: definir URL do Initializr…**).

### O Initializr da sua empresa

Se a sua empresa roda o próprio Spring Initializr, com os seus próprios starters e
valores padrão, defina o endereço dele em **Configurações → Ferramentas de compilação → Maven → URL do Spring
Initializr** (ou execute **Spring Boot: definir URL do Initializr…** na paleta de
comandos), por exemplo `https://start.example.com`. O próximo Novo projeto Spring
Boot lê esse Initializr, cria o projeto com ele e o indica
no formulário e na barra de status. Esvazie o campo para voltar ao
start.spring.io.

O endereço deve usar `https`, ou `http` para este computador (`http://localhost:8080`,
para um Initializr que você mesmo roda), já que o projeto que ele envia é aberto e
o wrapper de build dele é executado. Outro endereço não é usado: o campo das Configurações fica vermelho
e diz por quê, e o comando avisa na barra de status. O que um Initializr
oferece é lido de novo após uma hora, então uma versão que ele deixa de servir deixa de ser oferecida
sem reiniciar. Pelo mesmo motivo, uma importação de configurações mantém o
endereço que você tem, e um agente de IA conectado por MCP não pode alterá-lo.

## Quais arquivos

Um arquivo vai para o servidor Spring Boot quando as duas condições valem:

- O nome é do Spring Boot: `application.properties`, `application.yml` ou
  `application.yaml`, o `application-<profile>.properties` ou
  `.yml` de um perfil, ou um arquivo `bootstrap` das mesmas formas.
- Pertence a um projeto Spring Boot: um `pom.xml`, `build.gradle` ou
  `build.gradle.kts` na pasta dele ou em uma pasta acima (até a raiz do
  repositório) usa o Spring Boot como pai, o BOM dele, um starter ou o plugin
  Gradle dele. Conta um módulo cujo pai Spring Boot é declarado pelo build
  acima dele, e também um build Gradle que obtém o Spring Boot de um
  catálogo de versões (`alias(libs.plugins.spring.boot)` ou
  `libs.spring.boot.starter.web`, de `gradle/libs.versions.toml`).

Um arquivo de mesmo nome em um projeto Quarkus, Micronaut ou Java simples fica
onde estava: `.properties` só com realce, `.yml` no servidor YAML.
O mesmo vale para um arquivo Spring Boot enquanto o servidor Spring Boot não está instalado ou está
desligado.

O arquivo mantém o próprio realce, a dobra e a Estrutura. Só o servidor de
linguagem muda: um `.yml` do Spring Boot é servido pelo servidor Spring Boot
em vez do servidor YAML, como no VS Code.

## Instalar o servidor

O servidor é um único programa Java, de cerca de 98 MB, baixado do
`cdn.spring.io` do Spring e verificado com o hash que o Editora espera. Instale-o pelo
banner do primeiro arquivo de configuração Spring Boot que você abrir, pelo cartão dele em
Configurações → LSP (**Spring Boot**), ou com **Instalar: servidor de linguagem…**.
Ele não tem comando até ser instalado. O instalador define o comando dele como
`java … -jar` com o jar baixado. O Editora o executa com o JDK escolhido para
Maven, Gradle e Executar, que deve ser Java 21 ou mais recente.

O servidor inicia quando você abre o primeiro arquivo de configuração Spring Boot ou o primeiro arquivo Java
de um projeto, não antes. Ele leva alguns segundos, e cerca de meio gigabyte de
memória enquanto roda. Um projeto que não é um projeto Spring Boot nunca o inicia.
O [Doctor](/docs/doctor) espera o servidor enquanto um arquivo de configuração Spring Boot
estiver aberto.

## O que ele faz

- **Autocompletar** das chaves (digite `server.` para todas as chaves abaixo dela) e, em YAML,
  do próximo nível de uma chave.
- **Hover** em uma chave: o tipo, o valor padrão e a descrição.
- **Verificações**, reportadas enquanto você digita:
  - uma chave que nenhuma biblioteca no classpath define, com a chave real mais próxima
    quando existe uma (*Você quis dizer `server.port`?*);
  - um valor do tipo errado (`server.port=eighty`);
  - a mesma chave definida duas vezes em um arquivo;
  - YAML que não tem a forma que o valor de uma chave deveria ter.

As dependências do projeto precisam estar baixadas para que o servidor conheça as chaves
delas: compile o projeto uma vez, ou deixe o servidor resolvê-las quando ele iniciar.
Uma chave que vem de uma classe `@ConfigurationProperties` sua passa a ser conhecida depois que
o projeto foi compilado com o processador de configuração do Spring Boot.

## Em arquivos Java

Os arquivos `.java` de um projeto Spring Boot mantêm o jdtls como servidor de linguagem (veja
[Java](/docs/java)), e o servidor Spring Boot também os serve, ao lado dele:

- **Autocompletar de chaves de configuração** dentro de `@Value("${…}")`: digite
  `@Value("${server.` para todas as chaves abaixo de `server.`.
- **Beans e mapeamentos de requisições em Ir para símbolo no espaço de trabalho**: pesquise por `@/`
  para listar todos os mapeamentos de requisições (`@/orders -- GET`), e por `@+` para listar todos
  os beans, cada um com o seu estereótipo (`@RestController`, `@Service`, …). Escolher
  um abre a declaração dele.
- **As próprias verificações do Spring Boot** sobre o código Java, quando ele reporta alguma, aparecem ao lado
  das do jdtls no editor e em Problemas.
- **Hover**: o que o servidor Spring Boot diz de um símbolo vem depois do que o jdtls
  diz, abaixo de uma linha.
- **Marcas no gutter**: uma folha verde ao lado da declaração de cada bean (uma classe
  `@Service`, `@Component`, `@Configuration`…, ou um método `@Bean`), e
  um globo azul ao lado de cada mapeamento de requisição. Passe o cursor sobre uma para ver o que é. Clique em uma
  folha para escolher onde o bean é injetado ou o que ele injeta, e ir até lá;
  clique em um globo para adicionar uma requisição para o mapeamento ao
  [cliente HTTP](/docs/http-client). As marcas vêm do índice do servidor
  Spring Boot, então aparecem assim que ele está rodando para o projeto, e o acompanham
  à medida que você salva. A marca de um plugin na mesma linha aparece no lugar delas.
- **Sem "0 referências" nos pontos de entrada do Spring**: o Spring chama ele mesmo o
  `main` da aplicação, os métodos de mapeamento de requisições, `@Bean`, `@EventListener` e
  `@Scheduled` e as classes de estereótipo, então o
  "0 referências" do jdtls sobre eles fica oculto. Uma contagem acima de zero continua aparecendo.

Todo o resto (ir para a definição, referências, renomear, correções rápidas, formatação,
o esboço da Estrutura) continua só com o jdtls. A resposta do servidor Spring Boot a um
pedido de autocompletar é esperada no máximo por um instante: uma resposta lenta nunca retém os
itens do jdtls.

## Atualizar para o patch mais recente

No `pom.xml` de um projeto Maven, quando sai uma versão de patch mais nova da versão do
Spring Boot do projeto (3.5.3 → 3.5.16, por exemplo), o servidor Spring Boot avisa
na linha do `<version>` do pai: **Atualizar o Spring Boot para 3.5.16…**.

Clique nisso, e o servidor calcula a alteração: todas as versões de
`org.springframework.boot` no pom, a do pai e qualquer uma que você mesmo
escreveu, passam para essa versão (ele usa o OpenRewrite, como fazem o Spring Tools no
VS Code e no Eclipse). A alteração abre em uma aba como um diff do pom, com um
link para as notas da versão:

- **Aceitar** a aplica ao `pom.xml` aberto, como um passo que você pode desfazer. Salve
  o pom para que o build a use.
- **Editar** permite mudar antes o texto proposto; **Aceitar** então aplica
  o seu.
- **Rejeitar**, ou fechar a aba, não muda nada.

A oferta vem do servidor Spring Boot. Com um servidor de linguagem XML
(lemminx) instalado, ele roda ao lado dele no pom; sem um, o servidor Spring Boot
serve o pom sozinho, então a oferta aparece mesmo assim.

Nada é aplicado sem essa revisão. A oferta acompanha o texto do pom: assim que
ele indica o patch mais recente, a linha não diz mais nada. Só versões de patch são
oferecidas (uma nova versão minor ou major exige mais do que uma mudança de versão), e
só para projetos Maven; para outras versões, **Maven: Atualizar versões de dependências e
plugins…** lista o que há de mais novo.

## Executar uma aplicação Spring Boot

Uma configuração de execução **Aplicação Spring Boot** executa o `main` de uma aplicação Spring Boot
do jeito que uma configuração de classe principal Java faz: Executar, Depurar, o seletor da
barra de ferramentas, os passos antes do início e as implantações funcionam todos do mesmo jeito. Os dados ao
vivo (abaixo) vêm com Executar e Repetir; uma aplicação iniciada com Depurar roda com as mesmas
opções, mas não é conectada. Ela adiciona, abaixo de **Classe principal**:

- **Perfis**: os perfis a ativar, como `dev, local`. Eles são passados
  como `--spring.profiles.active=dev,local`, antes dos argumentos do programa. Um
  `--spring.profiles.active=…` seu nos argumentos do programa adiciona os
  perfis dele a estes: o Spring Boot junta os dois. Vazio executa o perfil
  padrão. **Procurar…** lista os perfis para os quais o projeto tem arquivos
  (`application-<profile>.properties`, `.yml` ou `.yaml`): escolha um para adicioná-lo,
  ou escolha-o de novo para retirá-lo.
- **Dados ao vivo** (ativado a menos que você o desmarque): a aplicação inicia com JMX ativado e
  os endpoints do actuator legíveis por JMX (não por HTTP), com o nome do
  projeto. É isso que permite ao servidor Spring Boot ler os beans,
  os mapeamentos e o ambiente de uma aplicação em execução. Cada uma dessas opções que você mesmo define em **Argumentos
  da JVM** é mantida como você a definiu. Desmarcado, a aplicação roda sem nenhuma delas
  e não é conectada.

Quando um projeto Spring Boot abre sem nenhuma configuração de execução, o Editora
cria uma para a classe `@SpringBootApplication` dele (no projeto, ou em um
módulo uma ou duas pastas abaixo) e avisa na barra de status. Ele faz isso
uma vez por projeto: apague-a, e ela não é criada de novo. Um projeto que compartilha
as configurações em `.editora/run-configurations.json` não recebe nenhuma.

**Executar: Salvar configuração de execução…** (`run.saveConfig`) em uma classe anotada com
`@SpringBootApplication` cria uma configuração Aplicação Spring Boot. Na
janela Configurações de execução de um projeto Spring Boot, **Adicionar** também cria uma.

Os dados ao vivo precisam do actuator (`spring-boot-starter-actuator`) no build do
projeto. Sem ele a aplicação roda normalmente, e a aba Aplicação em execução avisa isso
de imediato, com **Adicionar actuator**: ele adiciona o starter ao `pom.xml` do projeto
(ou ao bloco `dependencies` de nível superior do build Gradle) no editor,
como uma alteração que você pode desfazer. Salve o arquivo e execute a aplicação de novo. Um build Gradle
sem esse bloco recebe em vez disso a linha a adicionar.

### Os dados ao vivo da aplicação em execução

Enquanto a aplicação de uma configuração de execução Aplicação Spring Boot roda, a aba **Aplicação em execução**
da janela de ferramentas Spring Boot mostra o que a aplicação diz sobre si mesma:

- **Mapeamentos de requisições**: cada mapeamento com os seus métodos como selos, como na
  aba Estrutura, e o método que o trata, primeiro os da própria aplicação, depois os do Spring (como `/error`), depois os do
  actuator. **Enter** ou um clique duplo abre a fonte do manipulador (pela
  linha da aba Estrutura para o mesmo mapeamento). O menu da linha de um mapeamento tem
  **Abrir** e **Nova requisição HTTP**, como na aba Estrutura.
- **Beans**: todos os beans que a aplicação criou, os dela primeiro.
- **Ambiente**: todas as propriedades e de onde vêm. O Spring Boot mascara
  os valores (`******`) a menos que a aplicação os mostre. Para vê-los enquanto trabalha,
  defina `management.endpoint.env.show-values=always` em um perfil que você executa, nunca
  em produção.

Enquanto ela roda, os arquivos Java da aplicação mostram **notas ao vivo** depois das linhas, como
fazem as lentes de código, mesmo com as lentes de código desativadas:

- Em um bean, a que ele está ligado: `→ OrderController` (este bean é injetado
  ali) ou `← OrderService` (aquele é injetado aqui). Clique para ver o
  hover da aplicação em execução sobre ele, com os detalhes.
- Em um mapeamento de requisição, a URL dele na aplicação em execução, como
  `http://127.0.0.1:8080/orders`. Clique para abri-la no navegador.

As notas somem quando a aplicação para.

Enquanto nenhuma aplicação iniciada pelo Editora roda, a aba oferece **Executar app Spring Boot**: ele
executa a configuração Aplicação Spring Boot do projeto, ou cria uma antes quando o
projeto não tem nenhuma.

A aba se conecta quando a aplicação inicia, e a solta quando ela termina. Leva
alguns segundos depois do início, enquanto a aplicação sobe: a aba avisa isso. Para encontrar
a aplicação, o servidor Spring Boot olha os processos Java do seu próprio usuário
(pela attach API do JDK) e se conecta só àquele que o Editora iniciou. Ele
lê os dados ao vivo de uma aplicação iniciada pelo console de execução. Uma aplicação executada em uma
aba do Terminal ou em uma implantação não é conectada.

## A janela de ferramentas Spring Boot

**Janela de ferramentas: Spring Boot** (`tool.springBoot`, também no menu **Janela**)
mostra o projeto como o servidor Spring
Boot o vê. O botão dela fica na faixa da direita quando o projeto da janela
é um projeto Spring Boot (o próprio `pom.xml` ou build Gradle dele usa o Spring
Boot ou, em um build de vários módulos, o de um dos módulos usa), e em nenhum outro
caso.

- O **projeto**, os **pacotes** dele e, em cada um, os grupos que o servidor encontra:
  **Request Mappings**, **Configuration classes**, **Controllers**,
  **Services**, **Repositories** e os outros estereótipos do Spring, cada um listando
  as suas classes e métodos, com um ícone para cada tipo. Request Mappings abre
  expandido, cada mapeamento com um selo para o método HTTP.
- **Filtrar linhas** (acima da árvore) restringe as linhas às que contêm
  o que você digita, com as linhas que as contêm. Esvazie o campo para ter a árvore de volta
  dobrada como você a deixou.
- **Clique duas vezes** em uma linha, ou pressione **Enter** nela, para abrir a fonte dela naquela
  linha.
- Em um mapeamento de requisição (uma linha como `@/orders -- GET`), **Nova requisição HTTP**
  (o botão de requisição da barra de ferramentas, ou o menu de contexto da linha) adiciona uma requisição para ele ao
  [cliente HTTP](/docs/http-client): ao arquivo `.http` que você tem aberto ou, senão, a
  uma nova aba `requests.http`. Ela vai para `http://localhost:<port>`. Enquanto a
  aplicação que você iniciou a partir de uma configuração de execução Spring Boot roda, a porta é a
  que o servidor web dela diz ter usado no console de execução (*Tomcat started on port
  8081*), então o arquivo de um perfil, um argumento `--server.port` e uma porta aleatória
  (`server.port=0`) dão todos certo. Caso contrário, é a porta que a aplicação receberia
  da configuração de execução Spring Boot da janela (a selecionada ou, senão, a
  primeira): um argumento `--server.port`, uma opção `-Dserver.port` ou uma
  variável `SERVER_PORT` (dela mesma, ou uma que o ambiente do Editora repassa); senão, o `server.port` do projeto para os
  perfis que ela ativa (o campo Perfis, um argumento `--spring.profiles.active`,
  uma opção `-D` ou `SPRING_PROFILES_ACTIVE`; sem nenhum, o
  `spring.profiles.active` do `application.properties` ou do `.yml`; sem nada
  disso, `default`). Os perfis incluídos (`spring.profiles.include`, ou o mesmo
  argumento, opção ou variável) vêm antes dos ativos, e cada perfil
  traz os membros do seu grupo (`spring.profiles.group.<name>`) logo depois dele.
  Como no Spring Boot, o arquivo `application-<profile>` de um perfil vence o `application`, o último
  perfil vence o primeiro, um arquivo em `config/` vence um ao lado dele,
  `.properties` vence YAML, e um documento de um arquivo com vários documentos só conta
  para os perfis que o `spring.config.activate.on-profile` dele indica. Um
  placeholder como `${PORT:8081}` é resolvido como o Spring Boot faria: a partir
  dos argumentos, das opções `-D` e das variáveis da configuração (ou do
  ambiente que a aplicação herda onde roda), depois das próprias propriedades dos arquivos de
  configuração, e por fim do valor padrão dele. Onde ela roda decide esse
  ambiente: este computador para um projeto local; o host de um projeto
  remoto; e, para uma configuração que roda em uma implantação, o host dessa
  implantação, lido só enquanto uma conexão com ele está aberta (o Editora nunca
  faz login só para isso, e não usa as variáveis deste computador no lugar delas). 8080 quando nada
  define uma porta. Um `POST`, `PUT` ou `PATCH`
  recebe um corpo JSON para preencher, e uma variável de caminho como `{id}` fica para
  você substituir.
- **Atualizar** (a seta da barra de ferramentas), ou **Spring Boot: atualizar estrutura**
  (`springBoot.refresh`), consulta de novo o servidor para a aba em que você está. Raramente é preciso: quando você salva um arquivo Java, a
  janela consulta de novo sozinha, mantendo a árvore como você a deixou (dobras,
  seleção, rolagem) até a nova estrutura chegar.

A janela mostra o projeto do arquivo que você tem aberto (um módulo, em um
build de vários módulos) ou, senão, o projeto da janela. Ela inicia o servidor Spring Boot
para o projeto quando ele ainda não está rodando. Em um build de vários módulos, um
servidor, na raiz do build, serve todos os módulos: a janela de ferramentas, os arquivos de
configuração dos módulos e os arquivos Java deles falam todos com ele. Uma segunda janela do
mesmo projeto se junta a esse servidor, como se junta ao jdtls, em vez de iniciar outro;
as notas ao vivo da aplicação em execução aparecem em todas as janelas que têm o arquivo aberto. Quando não consegue, ela diz
por quê: o projeto não é um projeto Spring Boot, o servidor está desligado ou não
instalado (com **Instalar**), ou a pasta não é confiável.

## No Mapa do projeto

Em um projeto Spring Boot, o [Mapa do projeto](/docs/project-map-code#spring-beans-on-the-map)
marca os arquivos que declaram beans do Spring com um pequeno ponto verde, e o chip
**Spring** dele os destaca. Com **Mostrar dependências da seleção** ativado,
selecionar um arquivo também colore os arquivos a que os beans dele estão ligados, e os arquivos
cujos beans o injetam. O Spring liga os beans por tipo, então um controller que injeta
uma interface `OrderService` aparece usando a `OrderServiceImpl` dela, sem
import entre as duas.

O Mapa lê isso do índice das fontes do servidor Spring Boot, então a
aplicação não precisa estar rodando. Ele só consulta um servidor que já está rodando para o
projeto, como acontece assim que um arquivo Java do projeto é aberto, e consulta de novo cada
vez que o índice do projeto no servidor muda, como acontece depois que você salva um
arquivo Java. Uma janela de ferramentas Spring Boot aberta também mostra a nova estrutura nesse momento.
Enquanto o servidor está rodando mas ainda não indexou o projeto, o chip **Spring**
aparece esmaecido e diz que está aguardando o índice.

## Para agentes: spring_beans, spring_mappings, spring_live

Três ferramentas somente leitura permitem que um agente responda a perguntas sobre o Spring sem ler
todos os arquivos. Elas são ao mesmo tempo [ferramentas MCP](/docs/mcp) e ferramentas do
[Agente do Editora](/docs/ai):

- **spring_beans** lista os beans do projeto a partir do índice do servidor: o
  estereótipo, o tipo e o arquivo de cada bean, o que ele injeta e a que bean cada
  injeção está ligada, os beans que o injetam, e os mapeamentos de requisições dele.
  Uma injeção ligada a nenhum bean do projeto é um `@Value`, um bean que o Spring
  Boot configura ele mesmo, ou um que falta, o que responde a "por que este bean
  não é injetado?".
- **spring_mappings** lista os mapeamentos de requisições: método, caminho, manipulador e
  onde está. Responde a "qual endpoint trata `/orders`?".
- **spring_live** lê os mapeamentos de requisições, os nomes dos beans ou o
  ambiente da aplicação em execução, como faz a [aba Aplicação em execução](#the-running-apps-live-data). Os
  valores de propriedades dela vêm mascarados como o actuator os mascara.

As duas primeiras funcionam no projeto do arquivo ativo ou, senão, no projeto da
janela, e iniciam o servidor Spring Boot se ele não estiver rodando. A primeira
resposta pode levar um minuto enquanto o servidor indexa o projeto.

## Converter entre .properties e YAML

Com um `application.properties` aberto, **Ferramentas → Spring Boot → Converter
.properties em YAML**, ou **Spring Boot: converter .properties em
YAML** (`springBoot.propertiesToYaml`) o transforma em `application.yml`, com as
mesmas configurações: o texto do arquivo vira o YAML e o arquivo é renomeado. **Spring
Boot: converter YAML em .properties** (`springBoot.yamlToProperties`) faz o
inverso. Cada um só é oferecido enquanto um arquivo do tipo de que ele converte está
ativo. A conversão é a do servidor Spring Boot, como no VS Code e no Eclipse,
e é uma única edição: **Desfazer** a reverte.

- Os comentários não sobrevivem à conversão. O novo arquivo começa com um comentário que
  avisa isso e lista qualquer outra coisa que a conversão teve de mudar. Um exemplo: uma
  chave definida duas vezes vira uma lista com os dois valores.
- O arquivo de um perfil mantém o nome: `application-dev.properties` vira
  `application-dev.yml`.
- A conversão para, e avisa, quando já existe um arquivo com o novo nome.

## Confiança

Para conhecer o classpath, o servidor monta o modelo Maven do projeto, ou o
modelo Gradle, o que executa os scripts de build do Gradle. Em uma pasta em que você não
[confiou](/docs/trusted-folders), um arquivo de configuração Spring Boot fica no
servidor da sua linguagem simples, e um arquivo Java só no jdtls, até você confiar na
pasta (veja
[Servidores que carregam o build de um projeto](/docs/lsp#servers-that-load-a-projects-build)).

## Configurações

**Configurações → LSP → Spring Boot** liga ou desliga o servidor, e guarda o
comando dele. Desligá-lo devolve os arquivos de configuração Spring Boot ao servidor da
sua linguagem simples, e deixa os arquivos Java só com o jdtls.
