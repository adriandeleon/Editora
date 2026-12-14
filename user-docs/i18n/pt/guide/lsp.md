---
title: Servidores de linguagem (LSP)
description: "29 servidores de linguagem: como o Editora os encontra e instala, raízes do espaço de trabalho, servidores em um host remoto ou em um contêiner, e o que fazer enquanto um deles trabalha."
source: 0c6455c3e758
---

O Editora fala o **Language Server Protocol**, então, com um servidor instalado,
você ganha inteligência de linguagem de verdade. O LSP vem **ativado por padrão**: cada servidor inicia assim que
é instalado, e um arquivo cujo servidor está faltando oferece instalá-lo. Em uma
pasta em que você não confiou, os servidores que executariam o build do projeto esperam
(veja [Servidores que carregam o build de um projeto](#servers-that-load-a-projects-build)).
O interruptor geral é **Ativar LSP (servidores de linguagem)** em **Configurações → LSP**.

Esta página trata de encontrar, instalar e executar servidores. O que todo servidor
oferece está em [Navegar e ler código](/docs/lsp-navigation) e
[Alterar código com um servidor](/docs/lsp-editing). O que é próprio de uma linguagem
(as configurações do seu servidor, refatorações extras, configuração do projeto, execução e
depuração) está na página dessa linguagem: [Java](/docs/java),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[HTML](/docs/html), [CSS & JSON](/docs/html-css-json), [XML & pom.xml](/docs/xml),
[Shell & Bash](/docs/shell), [Kotlin](/docs/kotlin), [Groovy](/docs/groovy),
[Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure), [Go](/docs/go),
[Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[PowerShell](/docs/powershell), [Dart](/docs/dart), [Lua](/docs/lua) e
[Typst](/docs/typst#language-server). As linguagens cujo servidor não precisa de nada
em particular (YAML, TOML, Dockerfile, SQL, Terraform e Astro) são descritas
em [Servidores sem página própria](#servers-without-a-page-of-their-own).

## Enquanto o servidor trabalha

Os servidores que informam trabalho demorado pelo canal de progresso do LSP (o jdtls
importando e indexando um projeto, o gopls carregando pacotes, a primeira
verificação do rust-analyzer) acionam a barra de carregamento da barra de status e mostram o que estão fazendo, com um
título e uma porcentagem, na área de eco. Cada mensagem começa com o nome do
servidor de onde vem, por exemplo `bash-language-server: …`.

A inicialização termina com uma linha que diz que acabou, como
`jdtls: Loaded and ready`. Ela aparece assim que o servidor está pronto e ficou sem trabalho pendente por
um momento; no caso do jdtls, isso é depois da importação do projeto, não no seu "Ready"
anterior. Depois disso, o trabalho em segundo plano (diagnósticos após uma edição, uma pesquisa) só é
mostrado quando ainda está em andamento depois desse momento, e o trabalho que foi mostrado
termina com outra linha de pronto, para que a última linha nunca pareça uma tarefa deixada
pela metade. O trabalho que um servidor pronto começou mas nunca informou como concluído conta como
encerrado quando o servidor fica em silêncio por 30 segundos, então a linha de pronto e o
fim da barra de carregamento sempre chegam. Uma linha que repete a que acabou de ser mostrada é
ignorada.

O item **LSP** da barra de status nomeia o servidor do arquivo em primeiro plano e o que ele
está fazendo: **LSP: jdtls · iniciando**, **· trabalhando** enquanto importa ou indexa,
**· não responde** quando as suas requisições expiram, e nada depois do nome
quando está pronto. Quando o servidor foi abandonado (continuou travando, falhou nas
suas requisições ou se recusou a iniciar), o item permanece, marcado, como **· parado**. Clique
nele para abrir um menu: reiniciar esse servidor, mostrar o seu log, abrir Problemas, Doctor ou as suas
configurações. A barra de carregamento segue o mesmo servidor: o servidor de outro arquivo
terminar o seu trabalho não a interrompe.

*LSP: Mostrar log do servidor…* (`lsp.showServerLog`) abre o que um servidor disse, o do
arquivo ativo, a menos que você escolha outro: o que ele escreveu no stderr, cada mensagem
de log que enviou (também as de Info, que o Registro da aplicação deixa de fora) e
os seus avisos. Um servidor que travou ou foi parado mantém o seu último log até
que outro do mesmo tipo termine.

As alterações externas em arquivos são repassadas aos servidores em execução, então o
modelo de projeto de um servidor continua atualizado depois de um `git checkout`, de uma troca de ramo, de um build pela CLI
ou de uma edição em um editor externo. Em uma janela sem projeto, e para um
servidor cuja pasta está fora do projeto, o Editora observa a pasta do servidor
por conta própria (exceto pastas ocultas, `node_modules`, `__pycache__` e ambientes virtuais),
então um módulo criado pelo `git` ou por um terminal é resolvido sem reiniciar.
Um servidor que morre no meio da sessão (uma falha, um
OOM-kill, um handshake que falhou) é anunciado na barra de status, tem os seus
diagnósticos desatualizados apagados e é reiniciado para os arquivos afetados, com um limite para que um
servidor que continua travando não seja relançado para sempre.

Um servidor que *responde* a uma requisição com um erro interno não é confundido com
um que não tem nada a dizer. O erro é registrado com o detalhe do próprio servidor, e
a primeira falha de cada tipo de requisição é anunciada na barra de status, como
`lemminx-maven: internal error on hover — see the log`. A documentação flutuante passa então a dizer
*Falha na documentação flutuante: …* com o motivo, em vez de "Nenhuma documentação no cursor".
Três erros internos seguidos sem nenhuma resposta boa entre eles param o
servidor só para aquele projeto: o mesmo servidor em outro projeto continua
em execução. A barra de status avisa, o Doctor mostra o servidor como um aviso com o
motivo, e *LSP: Reiniciar servidor…* (`lsp.restartServer`) tenta de novo. Uma resposta que só diz que a posição da requisição está desatualizada (o que uma
edição rápida pode causar) ou que o servidor não tem o recurso é anunciada, mas
nunca para o servidor.

Um servidor que envia uma mensagem de erro própria, como o
*Failed to load workspace* do rust-analyzer, a mostra como erro e a mantém no Registro de
mensagens, em vez de como uma linha de status que a próxima substitui.

Uma sessão de depuração Java roda dentro do servidor de linguagem Java. *Reiniciar servidores
de linguagem* pergunta antes de encerrar uma, e um reinício que o Editora faria por conta própria
(depois de instalar o Lombok, quando o pacote do depurador muda, quando você confia
na pasta ou muda o comando do servidor) espera até a sessão de depuração terminar.
Revogar a confiança em uma pasta para o servidor na hora.

## Os servidores são detectados automaticamente, nunca incluídos

O Editora não traz servidores de linguagem. Ele procura cada um no seu `PATH` (um
campo de Configurações pode substituir o comando por servidor) e o usa se estiver presente.
São suportados vinte e nove servidores:

- **Java** (`jdtls`), **TypeScript / JavaScript** (`typescript-language-server`),
  **Python** (`pyright-langserver`), **Go** (`gopls`), **Rust**
  (`rust-analyzer`), **C / C++** (`clangd`), **C#** (`csharp-ls`)
- **Ruby** (`ruby-lsp`), **PHP** (`phpactor`), **Kotlin**
  (o Kotlin LSP da JetBrains, `kotlin-lsp`), **Groovy** (`gls`, do gvy), **Clojure** (`clojure-lsp`),
  **Scala** (Metals), **Lua** (`lua-language-server`), **Elixir** (ElixirLS, `elixir-ls`),
  **PowerShell** ([PowerShell Editor Services](/docs/powershell#language-server), no `pwsh`),
  **Dart** ([o servidor de análise do Dart](/docs/dart#language-server), `dart language-server`)
- **Astro** (`astro-ls`), **HTML** (`vscode-html-language-server`), **CSS**
  (`vscode-css-language-server`), **JSON** (`vscode-json-language-server`),
  **YAML** (`yaml-language-server`), **XML** (`lemminx`), **Bash**
  (`bash-language-server`), **Dockerfile** (`docker-langserver`), **SQL**
  (`sqls`), **Terraform** (`terraform-ls`), **TOML** (`taplo`), **Typst**
  (`tinymist`)

Os servidores de HTML, CSS e JSON vêm de um só pacote npm,
**vscode-langservers-extracted** (os servidores extraídos do VS Code), então uma
instalação dá os três; veja [CSS & JSON](/docs/html-css-json#language-servers)
e [Instalação](/docs/html-language-server#installing-it) na página de HTML.

Há também um **servidor de `pom.xml` que conhece o Maven** (o lemminx para JVM mais a
extensão lemminx-maven), mostrado como **lemminx-maven** em Configurações, no Doctor e
na barra de status, onde o servidor XML é **lemminx**. Um `pom.xml` em uma pasta
confiável recebe dele a conclusão de dependências, plugins e GAV, enquanto todos os outros arquivos XML
continuam com o lemminx nativo e rápido; veja
[pom.xml e o servidor Maven](/docs/xml#pomxml-and-the-maven-server).

### Servidores sem página própria

Estes servidores não precisam de nada além do que esta página descreve. Cada um tem um cartão em
**Configurações → LSP** com o seu comando e um botão **Instalar…**:

| Linguagem | Servidor | Arquivos | Instalado com |
| --- | --- | --- | --- |
| YAML | `yaml-language-server` | `.yaml`, `.yml` | npm |
| TOML | `taplo` | `.toml`, como `Cargo.toml` e `pyproject.toml` | npm |
| Dockerfile | `docker-langserver` | `Dockerfile` e `Containerfile`, também com um sufixo como `Dockerfile.dev` | npm |
| SQL | `sqls` | `.sql` | `go install` (precisa do Go) |
| Terraform | `terraform-ls` | `.tf`, `.tfvars`, `.hcl` | uma versão baixada |
| Astro | `astro-ls` | `.astro` | npm, com um SDK do TypeScript (veja [Instalação com um clique](#one-click-install)) |

Eles dão o que o servidor oferece: diagnósticos, conclusão, documentação ao passar o ponteiro, o esboço
e, onde o servidor formata, Formatar documento. As gramáticas que colorem esses
arquivos estão listadas em [Linguagens suportadas](/docs/languages#supported-languages).

**Configurações → LSP** mostra os servidores de uma linguagem por vez: escolha-a em
**Linguagem**. Uma pesquisa em Configurações ignora a escolha e mostra todas as linguagens
com correspondência. Cada servidor tem ali um cartão: o seu interruptor de ativação, o seu
campo de comando com **Procurar…** e uma linha **Detectado** como *jdtls: encontrado
(/usr/bin/jdtls)* ou *rust-analyzer: não encontrado*, com um botão **Instalar…**
enquanto ele estiver faltando. Um comando deixado em branco usa o programa do seu `PATH`. Enquanto
**Ativar LSP (servidores de linguagem)** está desligado, os cartões ficam acinzentados e uma nota pede para
ativá-lo. Os interruptores de dicas inline, lentes de código e dos outros recursos do servidor
ficam no cartão **Recursos do servidor de linguagem** em Configurações → Conclusão de
código; a página LSP tem um link para lá.
O [Doctor](/docs/doctor) informa a mesma detecção para todos os
servidores ativados em um só lugar.

### Servidores de linguagem próprios

Uma linguagem para a qual o Editora não tem servidor pode ter um seu: qualquer programa que
fale o Language Server Protocol pela entrada e saída padrão. Execute
**LSP: Editar servidores de linguagem** (`lsp.editCustomServers`); ele abre
`language-servers.json` na [pasta de configuração](/docs/configuration#config-directory),
escrito com um exemplo comentado na primeira vez:

```jsonc
{
  "servers": [
    {
      "id": "zls",
      "name": "ZLS",
      "command": ["zls"],
      "languages": ["zig"],
      "rootMarkers": ["build.zig", ".git"],
      "initializationOptions": {},
      "settings": { "zls": { "enable_snippets": true } }
    }
  ]
}
```

- `command` é o programa e os seus argumentos, uma string cada. Um nome simples é
  procurado no seu `PATH`.
- `languages` são ids de linguagem do editor: um dos do Editora (o nome na barra
  de status) ou um dos [seus](/docs/languages#languages-of-your-own). Uma linguagem que
  um dos servidores do Editora atende fica com ele; para executar outro programa para ela,
  mude o comando desse servidor em Configurações → LSP.
- `rootMarkers` são os arquivos que marcam a raiz de um projeto: a pasta mais próxima
  acima de um arquivo que tenha um deles é o espaço de trabalho do servidor. Sem eles, é o
  repositório (`.git`).
- `initializationOptions` é enviado quando o servidor inicia. `settings` responde
  às requisições `workspace/configuration` do servidor por seção (`zls`, ou
  `zls.enable_snippets`), e é enviado como `workspace/didChangeConfiguration`.
- `"enabled": false` mantém um servidor no arquivo sem iniciá-lo.

Salvar o arquivo no Editora inicia os servidores que ele acrescenta e para os que ele
retira. Configurações → LSP lista os seus servidores no topo da página, com
**Editar…** para abrir o arquivo, e o [Doctor](/docs/doctor) verifica cada um como
verifica os do próprio Editora: se o seu programa é encontrado e se ele continua
falhando. O seu **Configurações…** abre `language-servers.json`. Um servidor seu recebe o que o Editora dá a todo servidor: diagnósticos
em Problemas, conclusão, documentação ao passar o ponteiro, Ir para a definição, referências, renomear, ações
de código, formatação e o resto, na medida em que o servidor os oferece. Ele roda em um
[host remoto](#language-servers-on-a-remote-host) ou em um contêiner também, com
o mesmo comando ali. O arquivo é da própria pasta de configuração; um projeto não pode
acrescentar servidores.

Um [plugin](/docs/plugins#languages-and-language-servers) pode trazer um servidor na
mesma forma, e ele roda como os seus: só enquanto o LSP está ativado, passando pelas mesmas
verificações do Doctor, listado em Configurações → LSP e no Doctor com o nome do plugin. Um
servidor seu prevalece sobre o de um plugin: um com o mesmo `id` o substitui (então
`{"id": "<its id>", "command": ["x"], "languages": ["x"], "enabled": false}`
o desliga sem desligar o plugin), e uma linguagem que o seu servidor
atende fica com o seu. O servidor de um plugin nunca pega uma linguagem que um dos
servidores do Editora atende.

### Substituições por projeto

Um projeto pode fazer commit de um `.editora/settings.json` que diga **qual servidor executar para
uma linguagem e se deve executá-lo**, o que substitui a sua preferência global para
qualquer pessoa que abra esse projeto. Ele também pode definir as
[opções do servidor Bash](/docs/shell#bash-server-options) e as
[do servidor HTML](/docs/html-language-server#settings--lsp--html). Isso cobre um repositório que precisa de um
servidor com JDK 17 e outro com JDK 25, sem que ninguém precise lembrar de mudar uma
configuração ao alternar entre eles. O mesmo arquivo também pode definir indentação,
réguas, comandos de build e programas de depuração; veja
[projetos](/docs/workspace#settings-a-project-can-commit) e a lista completa em
[Configuração](/docs/configuration#inside-a-project).

Como esses comandos são programas que rodam na sua máquina, eles só se aplicam
a uma **pasta confiável**. Em uma pasta não confiável, os comandos de servidor do projeto
(e qualquer tentativa de reativar um servidor que você desligou) são ignorados até você
executar *Projeto: confiar nas configurações deste projeto* (`lsp.trustProjectSettings`).

Configurações → LSP mostra os seus próprios comandos. Quando o projeto da janela
substitui um servidor, o cartão desse servidor avisa: qual comando o projeto executa,
qual ele pede para executar até você confiar nele, ou que ele liga ou desliga o
servidor.

O `.editora/settings.json` de um projeto remoto não é lido; defina o comando de um servidor
para um host em Configurações → Remoto (veja
[Servidores de linguagem em um host remoto](#language-servers-on-a-remote-host)).

### Servidores que carregam o build de um projeto

Alguns servidores executam o código do próprio projeto só para carregá-lo: os scripts de um
build do Gradle, extensões de build do Maven, build scripts e proc macros do Rust, um
`Gemfile` e add-ons do Ruby LSP, projetos MSBuild, Leiningen, os pacotes npm
do próprio projeto, providers do Terraform, um autoloader do Composer. Em uma pasta em que você
não [confiou](/docs/trusted-folders), o Editora segura isso:

| Servidor | Em uma pasta não confiável |
| --- | --- |
| Java (jdtls) | Inicia sem o build do Maven ou do Gradle. Verificação de sintaxe, os tipos do JDK e a navegação dentro do arquivo continuam funcionando. |
| Kotlin | Espera quando a pasta tem um `pom.xml`, `build.gradle(.kts)` ou `settings.gradle(.kts)`. |
| Groovy | Espera quando a pasta, ou uma pasta um nível abaixo, tem um build do Gradle ou do Maven (ou o seu wrapper) ou uma pasta `.bsp`, ou quando uma pasta acima tem um `settings.gradle(.kts)`: o servidor resolve as dependências do build ao iniciar. |
| Spring Boot | Não é usado: um `application.properties` ou `.yml` do Spring Boot fica no servidor da sua linguagem simples. O servidor monta o modelo Maven do projeto, ou o seu modelo Gradle, o que executa os scripts de build. |
| Scala (Metals) | Espera quando a pasta tem um `build.sbt`, `build.sc`, `build.mill`, `build.mill.yaml` ou `project.scala`, ou uma pasta `.bsp` ou `.bloop`. |
| Rust (rust-analyzer) | Espera quando a pasta ou qualquer pasta um nível abaixo (pastas com ponto e `build/` incluídas) tem um `Cargo.toml` ou `rust-project.json`, ou uma pasta acima tem um. |
| Ruby (Ruby LSP) | Sempre espera: o servidor carrega todo add-on do Ruby LSP (`ruby_lsp/**/addon.rb`) em qualquer lugar da pasta, e executa o Bundler em um `Gemfile` aqui ou em uma pasta acima. |
| C# (csharp-ls) | Espera quando a pasta, ou uma pasta até dois níveis abaixo, tem uma solução, um arquivo de projeto ou `Directory.Build.props`/`.targets`, ou quando uma pasta acima tem `Directory.Build.props`/`.targets`. |
| Clojure (clojure-lsp) | Espera quando a pasta tem um `project.clj`, `build.boot`, `shadow-cljs.edn` ou `.lsp/config.edn` (que pode indicar o comando do classpath). Um `deps.edn` ou `bb.edn` é lido como dados e não o segura. |
| Dart (servidor de análise) | Espera quando a pasta ou uma pasta acima tem um `analysis_options.yaml`, que pode indicar plugins do analisador que o servidor executa. |
| Elixir (ElixirLS) | Espera quando a pasta tem um `mix.exs`: o servidor compila o projeto Mix, e `mix.exs` é código Elixir. |
| Astro (astro-ls) | Espera quando a pasta ou uma pasta acima tem um `node_modules`: o servidor carrega dali os pacotes de framework do projeto e o Prettier. |
| Terraform (terraform-ls) | Espera quando um módulo até três níveis abaixo tem uma pasta `.terraform`: o servidor inicia os providers instalados ali para obter os seus esquemas. |
| PHP (Phpactor) | Espera quando a pasta tem um `vendor/autoload.php`, `.phpactor.json` ou `.phpactor.yml`: o servidor carrega o autoloader do Composer, e a sua configuração pode ativar ferramentas de `vendor/bin`. |

Uma pasta grande demais para terminar a busca (mais de 400 pastas) é considerada como tendo um
build, então o servidor espera em vez de iniciar em uma pasta que não foi totalmente examinada.

Um arquivo de uma dessas linguagens avisa isso, com **Confiar na pasta** e **Agora
não**. O botão confia na pasta na hora; **O que permite confiar?**
ao lado da mensagem lista tudo o que a confiança deixa a pasta executar, e pergunta ali.
**Espaço de trabalho: confiar nesta pasta** faz a mesma pergunta. Até lá, a barra
de status diz que o servidor funciona sem o build do projeto (só sintaxe).
Confiar reinicia o servidor com o build; retirar a confiança em Configurações → Avançado →
Pastas confiáveis o para de novo. Um arquivo solto, sem build ao lado, inicia o seu
servidor normalmente. Outros servidores, entre eles o Pyright, não são segurados.

## Instalação com um clique

Se um servidor não estiver instalado, o Editora pode buscá-lo para você. Todos os servidores menos
dois são cobertos por um dos canais abaixo, escolhido por servidor. As duas
exceções vêm com algo que você mesmo instala: o servidor de análise do **Dart**
faz parte do SDK do Dart (e portanto do Flutter), e o servidor do **PowerShell**,
PowerShell Editor Services, vem da extensão PowerShell do VS Code ou do seu
zip de versão (veja [Instalar o PSES](/docs/powershell#installing-pses)). Os
canais:

- Pacotes **npm** (Astro, Bash, YAML, Dockerfile, TOML, Python/Pyright),
  que precisam do Node.
- **Pacotes npm fixados** para TypeScript / JavaScript, typescript-language-server
  5.3.0 e TypeScript 5.9.3, instalados com npm na pasta do próprio Editora
  em vez de globalmente (veja [TypeScript e JavaScript](/docs/javascript-typescript#language-server)).
  Precisam do Node.
- Um **pacote npm fixado** para HTML, CSS e JSON, vscode-langservers-extracted
  4.10.0, instalado com npm na pasta do próprio Editora em vez de globalmente
  (veja [Instalação](/docs/html-language-server#installing-it)). Precisa do Node.
- Instalações por **toolchain**, que usam o gerenciador de pacotes da própria linguagem (Go, Ruby,
  C#, Rust, PHP e SQL, cujo `sqls` se instala com `go install`), e que só rodam
  quando essa toolchain já está no seu `PATH`.
- Versões **binárias** baixadas por SO/arquitetura (clangd, terraform-ls,
  Lua e tinymist para Typst), cada uma verificada contra o SHA-256 que o seu editor
  publica (o digest da versão no GitHub ou o `SHA256SUMS` da HashiCorp) e extraída
  na sua pasta de configuração. Um download que não confere não é instalado.
- O **ElixirLS**, servidor e depurador de Elixir em um só, a partir do zip da sua versão fixada 0.31.1
  verificado contra o seu SHA-256 (**Instalar…** no cartão Elixir de
  **Configurações → Depuração**). A sua primeira inicialização o compila com o seu Elixir,
  o que leva um ou dois minutos. Ele compila o seu projeto Mix também, então espera
  até você confiar na pasta.
- Um **binário nativo fixado** para o lemminx, o servidor XML, de uma versão do
  vscode-xml, com o zip e o programa verificados contra o
  SHA-256 da versão (veja [Instalar o lemminx](/docs/xml#installing-lemminx)).
- Uma **versão fixada** para o servidor Java, o Eclipse JDT LS (a versão está
  em [O servidor Java e o seu projeto](/docs/java#language-server)),
  verificada contra o seu SHA-256 fixado e descompactada na sua pasta de configuração. Um servidor instalado antes mantém a sua versão até
  você instalá-lo de novo.
- Uma **distribuição fixada** para o servidor Kotlin, verificada contra o checksum
  publicado. São cerca de 370 MB para baixar e cerca de 1,2 GB depois de instalada,
  porque ela traz o seu próprio runtime Java, então o Editora pergunta antes de começar.
- Um **zip JVM com as suas dependências** para o servidor de `pom.xml` que conhece o Maven, que
  precisa de um JDK, mais três jars do Maven Central que o zip deixa de fora, cada um
  verificado contra o seu checksum publicado. O servidor é iniciado e recebe uma
  requisição antes de a instalação ser mantida.
- Um **único jar** para o servidor Groovy (`gls`, do gvy), fixado em uma versão e verificado
  contra o seu checksum publicado. Ele roda no JDK escolhido para builds e execuções
  (Java 17 ou posterior).
- Um **binário nativo fixado** para o clojure-lsp, um por SO e arquitetura, cada um
  verificado contra o seu SHA-256 antes de ser descompactado. Não precisa de JVM.
- O **Coursier** para o Metals, o servidor Scala, que só é publicado como artefatos
  Maven: o Editora baixa o launcher do coursier (fixado e verificado contra
  o seu checksum publicado), que busca os jars do Metals na sua pasta de configuração.
  Ele roda no JDK escolhido para builds e execuções (Java 17 ou posterior).

Há três pontos de entrada: um botão **Instalar…** por servidor em **Configurações → LSP**, um
**banner** no editor quando você abre um arquivo cujo servidor está faltando (desligue o aviso
com `view.toggleInstallPrompts`; o seu **Agora não** vale para todos os arquivos
desse tipo na janela) e o seletor **Instalar: servidor de linguagem…**
(`install.languageServer`). Depois de instalado, o servidor é detectado automaticamente
e é ativado sem reiniciar. O Editora nunca instala os runtimes de base
(Node, Python, Go, …); se faltar um, ele diz qual instalar primeiro.

Um servidor que o Editora não consegue instalar (o do Dart, o do PowerShell ou um dos seus em
`language-servers.json`) também recebe um banner quando está ligado mas não é
encontrado: ele nomeia o programa que o Editora procurou, e o seu botão abre o lugar onde esse
comando é definido (o cartão do servidor em Configurações → LSP, ou `language-servers.json`
para um dos seus). **Agora não** funciona como na instalação.

**LSP: Alternar servidor…** e **LSP: Definir comando do servidor…** listam todos os servidores pelo
nome, os seus por último; escolher um dos seus abre `language-servers.json`, onde ficam o seu
interruptor e o seu comando. Um comando que você define ali e que não está no seu
`PATH` nem é um arquivo executável é salvo mesmo assim (ele pode ser destinado a um host
remoto), e a barra de status avisa que o servidor pode não iniciar.

O servidor Bash faz lint com o ShellCheck e formata com o shfmt, que ele não
instala por conta própria. O Editora instala esses dois separadamente; veja
[ShellCheck e shfmt](/docs/shell#shellcheck-and-shfmt).

Instalar por cima de uma versão existente pode ser repetido com segurança. Um servidor baixado é
descompactado ao lado do instalado e só o substitui quando está completo e
é a ferramenta esperada, então uma instalação que falhou ou foi interrompida deixa a versão
que funciona no lugar.

Para o Astro, a inicialização também localiza o SDK do TypeScript exigido pelo `astro-ls`,
esteja ele içado no espaço de trabalho ou seja o TypeScript 5.9.3 do próprio Editora, a
mesma cópia que o [servidor TypeScript / JavaScript](/docs/javascript-typescript#language-server)
usa. Um SDK do TypeScript dentro do projeto só é carregado a partir de uma pasta
confiável; caso contrário, o Editora usa o seu ou o que está ao lado do servidor, ou não
inicia o servidor até você confiar na pasta. O pedido de confiança lista o SDK quando a pasta tem um
`astro.config.*` ou há um arquivo `.astro` aberto.

## Raízes do espaço de trabalho e ciclo de vida

Um servidor roda uma vez por raiz do espaço de trabalho. A raiz é o projeto ativo, senão o
marcador de build mais próximo (`pom.xml`, `package.json`, `go.mod`, `Cargo.toml` e
assim por diante), senão a pasta do arquivo. Arquivos da mesma linguagem em um projeto compartilham um
único servidor. O Python procura primeiro os seus próprios marcadores, e um subprojeto Python
dentro de um projeto ganha um servidor próprio; veja
[Subprojetos Python](/docs/python#python-sub-projects).
Uma página HTML sem projeto, e sem `package.json` nem `.git` acima dela (um na
sua pasta pessoal ou acima dela não conta), tem como raiz a raiz do seu site, pela
mesma regra que a Visualização em tempo real de HTML também usa: a pasta mais próxima com um
`index.html`, e então para cima enquanto a pasta acima também tiver um, nunca entrando na sua
pasta pessoal, em Downloads, Área de Trabalho, Documentos ou em uma pasta temporária. Assim, o site
estático inteiro compartilha um servidor, os seus links `/css/…` são resolvidos, e o Ctrl-clique e
o navegador concordam. Uma página com um `package.json` ou `.git` acima dela tem a raiz
ali, enquanto a visualização continua servindo a raiz do site, então os dois só concordam
quando essa pasta é a raiz do site (veja
[O que é servido](/docs/html-live-preview#what-is-served)). Ir para a definição em um link `/…`
e as verificações de marcação usam a raiz do servidor para uma página fora do projeto
mesmo quando nenhum servidor está em execução.

Um arquivo diretamente na sua pasta pessoal, na pasta de arquivos temporários ou no topo de
uma unidade (`~/.bashrc`, `/tmp/x.sh`) tem essa pasta inteira como raiz. O Editora
diz ao servidor Bash para não varrer uma pasta assim em busca de outros scripts, então abrir
um arquivo solto não percorre a sua pasta pessoal inteira. O próprio arquivo continua recebendo
diagnósticos, conclusão e navegação.

**Um processo de servidor pode atender várias raízes.** Um servidor que aceita pastas
de espaço de trabalho conforme elas vêm e vão (Pyright, gopls, rust-analyzer, yaml-language-server
e outros que dizem isso ao iniciar) recebe uma segunda raiz da mesma janela
como mais uma pasta de espaço de trabalho em vez de um segundo processo: um subprojeto Python,
ou um arquivo Go de outro repositório. Cada raiz mantém as suas próprias configurações, como
o `.venv` próprio de um subprojeto Python, e os seus diagnósticos e o Ir para a definição
funcionam como antes. Uma raiz sai do espaço de trabalho do servidor três minutos depois que o seu
último arquivo é fechado, e volta quando você abre um de novo. Os servidores Java, XML, Maven,
HTML, Bash, TypeScript e Astro, que iniciam com configurações tiradas da
sua raiz, continuam rodando uma vez por raiz, assim como um servidor que não aceita
pastas de espaço de trabalho (typescript-language-server) e todo servidor de um projeto em
um host remoto, em um contêiner ou no WSL. Um servidor que carrega o build de um projeto
(o rust-analyzer, por exemplo) só acrescenta uma raiz quando as duas são pastas confiáveis, e
revogar a confiança de uma raiz acrescentada o reinicia. Inicie o Editora com
`-Deditora.lsp.multiRoot=false` para voltar a executar um servidor por raiz.

Os servidores iniciam **por aba, à medida que você a visita**, em vez de todos de uma vez enquanto uma
sessão é restaurada, e **são encerrados quando o seu último arquivo é fechado**, depois de
um período de carência de três minutos, para que reabrir um arquivo encontre o servidor ainda quente. Uma pergunta
que um agente faz ao servidor de um projeto sem nenhum arquivo aberto (os problemas dele, referências,
símbolos, uma definição ou um hover) conta como uso: o servidor para três minutos
depois que o seu último arquivo foi fechado e a sua última pergunta foi feita, o que vier por último.

**Os servidores grandes se revezam.** O jdtls (Java), o servidor do Kotlin e o Metals
(Scala) ocupam um ou dois gigabytes cada um, e indexar um projeto grande mantém vários
núcleos ocupados por um minuto. O pyright (Python) se junta a eles em um projeto grande (2.000
arquivos Python ou mais): pesquisar o projeto inteiro (Ir para símbolo no espaço de trabalho,
Localizar referências, a pesquisa de símbolos de um agente) o faz ler todos os arquivos, e ele
passa então a ocupar 1,5–4 GB. Não importa quantas janelas e worktrees de agente você tenha
abertas, o Editora executa no máximo de um a seis deles ao mesmo tempo, conforme a memória do seu computador
(um com 8 GB, dois com 16 GB, cinco com 32 GB, seis com 64 GB ou mais), e
deixa no máximo de um a três indexarem um projeto do zero ao mesmo tempo (mais com 32 GB
e 8 núcleos). Um servidor acima do limite espera, e a barra de status avisa
("jdtls: Java aguarda um espaço livre"); ele inicia quando outro para.
Um servidor cujos arquivos estão todos fechados, e ao qual nenhum agente perguntou nada nos
últimos três minutos, é encerrado na hora para abrir espaço, em vez de depois do seu
período de carência. Um projeto Java já aberto antes volta a iniciar a partir do seu
índice salvo em poucos segundos e não espera a indexação de outro projeto.
Um servidor TypeScript com mais memória que o padrão do Node (veja
[JavaScript & TypeScript](/docs/javascript-typescript#language-server)) também conta
em um projeto grande (2.000 arquivos TypeScript e JavaScript ou mais), com peso
conforme a sua memória. Os outros servidores (TypeScript com a memória padrão ou em um
projeto menor, XML, …), e o pyright em um projeto menor, nunca esperam.
O pyright e o TypeScript nunca esperam a indexação de outro projeto, só um
espaço livre.

**Duas janelas em um mesmo projeto compartilham os seus servidores de linguagem.** A segunda janela
se junta aos servidores que a primeira executa, então um projeto Java não é importado duas vezes e a
segunda janela não custa memória extra (um jdtls ocupa cerca de 1,5 GB). O mesmo
vale para todo servidor que roda neste computador (pyright, gopls,
rust-analyzer, …); os servidores de um projeto remoto pertencem à janela dele. As duas janelas
mostram os seus diagnósticos; uma janela que abre enquanto o jdtls ainda está importando o
projeto espera que ele termine antes de dizer que o projeto está pronto. Uma pergunta
que o servidor faz, como qual classe importar,
vai para a janela em que você está trabalhando. Fechar uma janela deixa o servidor para
a outra, e ele para quando a última janela é fechada. Reiniciá-lo em qualquer
janela o reinicia para as duas, e a outra janela reabre os seus arquivos no novo
servidor. O servidor do Spring Boot é compartilhado entre janelas da mesma forma.

*LSP: Reiniciar servidor…* (`lsp.restartServer`) reinicia um servidor, o do arquivo
ativo, a menos que você escolha outro, e deixa todos os outros servidores em execução. *LSP:
Reiniciar servidores de linguagem* (`lsp.restartServers`) reinicia todos os servidores da
janela, em todos os projetos. Os dois perguntam antes quando há uma sessão de depuração Java em execução
dentro do servidor Java, já que reiniciá-lo encerra essa sessão. Projetos em um host remoto, em um contêiner ou no
WSL continuam com um servidor por janela.

O jdtls mantém um índice para cada pasta Java que você abriu, em
`jdtls-workspaces` na sua pasta de configuração: cerca de 40 MB cada um, e muitas vezes bem mais.
**LSP: limpar caches de índice do Java** (`lsp.clearJavaIndexCaches`) exclui todos os
índices que nenhum servidor em execução está usando e informa o espaço que liberou; os que
estão em uso são mantidos e contados. O jdtls reconstrói o índice de um projeto na próxima vez que o
projeto for aberto. Funciona também com o LSP desligado.

Os índices do JDK e das suas bibliotecas são mantidos uma única vez para todos os projetos, em
`jdtls-shared-index` ao lado de `jdtls-workspaces`, então cada projeto ou
worktree a mais acrescenta só as próprias fontes. O comando limpa essa pasta também, mas só
quando nenhum servidor Java está em execução, nesta janela ou em qualquer outro Editora; caso contrário,
ele a mantém e a conta junto com os que estão em uso.

Um arquivo Java sem nome `.java` (um script shebang `java --source 25` sem
extensão, ou um arquivo definido como Java na barra de status) é mostrado ao jdtls como uma
cópia `.java` temporária, já que o jdtls só trabalha com arquivos de nome `.java`. Ele recebe
conclusão, documentação ao passar o ponteiro, o esboço e os erros de sintaxe, e uma importação que uma conclusão
acrescenta vai para baixo da linha `#!`. A cópia fica fora de qualquer projeto, então os erros
de tipo não são informados. Um script em uma pasta remota não recebe cópia.

## Servidores de linguagem em um host remoto

Um arquivo em uma [pasta remota](/docs/remote) é atendido por um servidor de linguagem que roda
no host dele, assim que esse host
[pode executar comandos](/docs/remote#allowing-a-host-to-run-commands): conclusão,
documentação ao passar o ponteiro, diagnósticos, ir para a definição, renomear e o resto funcionam como para um arquivo
local. O servidor é aquele que o `PATH` do host encontra. Para usar outro, acrescente uma
linha `server = command` para esse host em **Servidores de linguagem**, em Configurações →
Remoto, por exemplo `python = basedpyright-langserver --stdio`. Um comando definido em
Configurações → LSP só é usado no host quando é um nome de programa simples, e não
um caminho nesta máquina.

- Todos os arquivos do host do projeto compartilham o servidor do projeto, incluindo um arquivo
  fora da pasta do projeto, como o código-fonte de uma biblioteca alcançado por Ir para a
  definição.
- Renomeações e outras edições entre arquivos criam, movem e excluem arquivos no host.
- O **`pom.xml`** usa o servidor XML simples do host, a menos que uma linha `maven-pom = command`
  para o host, ou um nome de programa simples definido em Configurações → LSP, indique um
  servidor Maven ali. A cópia do próprio Editora, que roda a partir de uma pasta nesta
  máquina, nunca é enviada ao host. O mesmo vale em um contêiner ou no WSL.
- **Python**: o Pyright no host recebe o ambiente virtual do projeto com o nome
  que o host lhe dá, encontrado ali do jeito que o [Executar](/docs/run-debug) o encontra, senão
  a própria ferramenta `python` do host. O item da barra de status o nomeia, por exemplo
  `python (.venv)`, sem executá-lo nesta máquina. Se a conexão
  cair, é usado o próprio `python3` do host.
- O **Java** também funciona: o jdtls roda no host com os JDKs do host e mantém o seu
  índice em `~/.cache/editora` ali.
  *LSP: limpar caches de índice do Java* limpa só os índices desta máquina.
- Os arquivos alterados no host, por um `git pull` em um terminal, por exemplo, chegam ao
  servidor quando a janela do Editora volta ao primeiro plano, e a cada minuto enquanto
  ela continua ali. Cada verificação lista até 300 pastas e 5.000 arquivos, e ignora
  ambientes virtuais.
- Perder a conexão para os servidores do host sem informar uma falha, e
  reconectar os inicia de novo.
- O servidor do Astro ainda não roda em um host.

## Servidores de linguagem em um contêiner ou no WSL

Um projeto cujas ferramentas [rodam em um contêiner](/docs/remote#tools-in-a-container)
ou, no Windows, [em uma distribuição WSL](/docs/remote#tools-in-wsl-windows) tem
os seus servidores de linguagem executados ali, cada um aquele que o `PATH` do contêiner ou da distribuição
encontra, e informados sobre os arquivos pelos nomes que eles têm lá dentro. Um comando
definido em Configurações → LSP só é usado ali quando é um nome de programa simples.

- Quando as ferramentas do projeto passam para um contêiner ou saem dele, um servidor iniciado
  do outro lado é parado e os seus arquivos são reabertos no lado certo.
- **Java**: o jdtls roda lá dentro com os JDKs encontrados ali, e mantém o seu índice em
  `~/.cache/editora` lá dentro, então ele é mantido entre reinícios do Editora enquanto
  o contêiner existir. *LSP: limpar caches de índice do Java* limpa só os índices
  desta máquina.
- **Python**: o Pyright lá dentro recebe o ambiente virtual do projeto pelo
  nome que ele tem lá dentro, como em um host remoto.
- Os arquivos alterados lá dentro chegam ao servidor da mesma forma que em um host remoto: quando
  a janela volta ao primeiro plano, e a cada minuto enquanto ela continua ali.
- O servidor do Astro ainda não roda em um contêiner nem em uma distribuição.

## Encontrar o binário do servidor

Um aplicativo iniciado pela interface gráfica herda um `PATH` reduzido que muitas vezes não inclui as pastas do Homebrew, do npm
e dos gerenciadores de versão. O Editora reconstrói o `PATH` a partir do seu shell
de login mais os locais de instalação habituais antes de iniciar um servidor, o que recupera
coisas como a pasta bin do `node` de cada versão do nvm. Se um servidor ainda assim não for encontrado, defina o seu
caminho absoluto em Configurações. Veja [Solução de problemas](/docs/troubleshooting#external-tools-arent-found)
para mais detalhes.

## Notas e limites

Um arquivo chega ao seu servidor depois de carregado, com todo o seu texto na única
mensagem de abertura. O servidor nunca o vê vazio antes, então um arquivo XML não mostra
um erro passageiro "Premature end of file" enquanto abre. A indentação que o servidor
recebe, que as correções rápidas e os arquivos gerados seguem, é lida do arquivo e
mantida atualizada enquanto você edita. A sincronização de documentos é **incremental** para os servidores que
a aceitam (a maioria deles), com uma ressincronização completa periódica como rede de segurança contra divergências, e o realce semântico
transfere só o que mudou nos servidores que suportam deltas de tokens. Os diagnósticos de
arquivos que não estão abertos são descartados por padrão, para manter a janela Problemas
focada no que você está editando, e o seletor de projeto inteiro descrito acima retira esse limite
quando você quiser. O Java pode [organizar importações e formatar ao
salvar](/docs/java#java-only-assists), JavaScript e TypeScript têm as suas próprias
[ações ao salvar](/docs/javascript-typescript#actions-on-save), e o Python pode
[formatar ao salvar](/docs/python#formatting-python) com Ruff ou Black; todas as outras
linguagens cujo servidor formata podem
[formatar ao salvar com o servidor de linguagem](/docs/lsp-editing#format-on-save).

A biblioteca do protocolo é **LSP 3.18 / DAP 1.70**. Dois campos que ela ampliou afetam o
Editora. A mensagem de um diagnóstico pode ser marcação em vez de texto simples;
o texto da marcação é usado, então um sublinhado ondulado sempre traz a sua explicação. Uma
edição de documento pode ser uma edição de **snippet** com marcadores `${1:name}`.
O Editora a **recusa** em vez de aplicá-la, já que inseri-la como texto simples
escreveria a marcação do marcador no seu arquivo. É a mesma regra de
tudo ou nada que já cobre criações e exclusões de arquivos, e na
prática nenhum servidor envia uma, porque o Editora não anuncia essa
capacidade.

## O que os servidores fazem

- [Navegar e ler código](/docs/lsp-navigation): ir para a definição, referências, símbolos, hierarquia de chamadas e de tipos, documentação ao passar o ponteiro, ajuda de assinatura, dicas inline, lentes de código e diagnósticos de um servidor de linguagem.
- [Alterar código com um servidor](/docs/lsp-editing): ações de código, correções rápidas, renomear com pré-visualização, refatorações Java, formatação e os intervalos de dobra e de seleção do servidor.
