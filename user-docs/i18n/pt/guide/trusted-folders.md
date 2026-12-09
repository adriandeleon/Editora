---
title: Pastas fidedignas
description: "O que o Editora pergunta antes de executar o próprio código de uma pasta: builds, servidores de linguagem que carregam o build de um projeto e esquemas que ele baixa."
source: e7f7f8f6cd7e
---

Parte de [Projetos, janelas e arquivos](/docs/workspace).

Abrir uma pasta não executa o código que veio com ela. Vários recursos
executariam, então cada um espera até você confiar na pasta. A confiança é uma
lista só, compartilhada por todos eles:

| Confiar em uma pasta permite… | Até lá |
| --- | --- |
| Que um [build do Maven ou do Gradle](#builds) rode (com ou sem wrapper), incluindo o build antes de Executar e Depurar | O primeiro build pergunta; recusar não roda nenhum build |
| Que as [configurações versionadas](/docs/workspace#settings-a-project-can-commit) do projeto (`.editora/settings.json`) se apliquem, incluindo comandos de servidores de linguagem, comandos de build e caminhos de depuradores | Valem as suas próprias configurações |
| Que servidores de linguagem [carreguem o build do projeto](/docs/lsp#servers-that-load-a-projects-build) ou os pacotes do próprio projeto (Java, Kotlin, Groovy, Scala, Rust, Ruby, C#, Clojure, Dart, Elixir, Astro, Terraform, PHP) | O Java inicia sem o build do Maven ou do Gradle; os outros esperam |
| Que o [servidor do `pom.xml` do Maven](/docs/xml#pomxml-and-the-maven-server) resolva parents, plugins e repositórios | O pom é editado com o servidor XML simples |
| Que o servidor XML baixe os esquemas que um arquivo cita (com *Baixar esquemas* em *Só em pastas confiáveis*) | Nenhum esquema é baixado |
| Que o [ESLint](/docs/javascript-typescript#eslint) carregue a configuração e os plugins do projeto, e que o Prettier ou o Biome formatem | O ESLint avisa uma vez que não está rodando; o formatador *Auto* usa o servidor do TypeScript, e uma escolha explícita de Prettier ou Biome avisa que precisa de confiança |
| Que os [manipuladores de resposta](/docs/http-client-scripts#response-handlers) de um arquivo `.http` rodem e leiam [segredos](/docs/http-client#secrets-and-trusted-folders) do ambiente ou do `.env` | O Editora pergunta antes da primeira execução |
| Que o [auto-fetch em segundo plano](/docs/git) do Git rode (também depois que você mesmo fizer fetch, pull ou push ali) | Nenhum fetch em segundo plano |
| Que o Python use o [ambiente virtual](/docs/python#the-python-interpreter) da própria pasta (`.venv`, `venv`, …) para o Pyright, a barra de status, o Doctor e a formatação: o `python` dele é o que a pasta trouxer | A sua configuração ou o Python do `PATH`; a dica do item da barra de status diz que o ambiente da pasta espera confiança. Um interpretador que você mesmo escolher é usado de qualquer forma |

Uma coisa fica de fora de propósito: builds do [Go](/docs/go) e o `gopls` rodam
sem confiança, porque as próprias ferramentas do Go nunca executam o código de
um módulo para um build. Os [filter drivers](/docs/git#what-runs-automatically) do Git que o
`.git/config` do próprio repositório define (o `git clone` nunca copia um, mas um
arquivo compactado descompactado pode trazê-lo) ficam esvaziados nas leituras
do Git que o Editora faz em segundo plano até você confiar na pasta; os seus,
como o Git LFS, rodam normalmente.

Um cliente MCP não pode confiar em uma pasta por você: todo comando de
confiança é [recusado a agentes](/docs/mcp#plugins-and-trust).

## Builds

Um build do Maven ou do Gradle executa código que está no repositório, e não
na sua máquina: um wrapper incluído (`./mvnw`, `./gradlew`), os plugins e as
extensões do pom, os arquivos em `.mvn/`, todo script de build do Gradle. Um
repositório que você apenas clonou e abriu poderia executar o próprio código no
primeiro build, com os seus privilégios, traga ele um wrapper ou não.

O Editora pergunta antes. O **primeiro build de qualquer tipo** em uma pasta
na qual ele não foi instruído a confiar mostra o que rodaria e espera: o
wrapper, as coordenadas dos plugins do pom, os arquivos de `.mvn/`, os scripts
do Gradle e uma substituição do comando de build em `.editora/project.json`. A
confiança é lembrada para a pasta que traz o wrapper, senão para o projeto que
você abriu, e é **herdada pelas subpastas**, então um repositório com vários
módulos pergunta uma vez e um módulo nunca cobre em silêncio um script um nível
acima. O padrão é sempre sem confiança, inclusive quando o arquivo de confiança
não pode ser lido. A mesma pergunta aparece antes de *Carregar todas as
tarefas…* do Gradle, do build antes de Executar e Depurar e do fallback de
classpath do Maven.

![A caixa de diálogo Executar a build na pasta java?: um build nesta pasta executa código que a própria pasta fornece, os plugins do pom.xml que ele rodaria listados por coordenada, um aviso de que um build pode ler, alterar ou apagar seus arquivos, o caminho da pasta e os botões Cancelar e Confiar na pasta e executar](/screenshots/docs/trust-folder.png "Antes do primeiro build em uma pasta, o Editora lista o que rodaria e pergunta.")

Recusar significa que **nenhum build** roda. O Editora não recorre ao
`mvn` ou ao `gradle` do seu `PATH`, porque isso não seria mais seguro: um `pom.xml` ou
`build.gradle` hostil executa código também por eles, já que os plugins de build e os scripts
do Gradle rodam no mesmo processo.

Só os builds do Maven e do Gradle perguntam. Todas as outras ferramentas de
build (npm, Cargo, Go) iniciam o seu próprio toolchain, e Executar e Depurar sempre chamam um interpretador do `PATH`, então
nenhum deles pergunta. Os outros recursos protegidos da tabela acima também
não perguntam: cada um oferece **Confiar na pasta** onde se aplica.

## Servidores de linguagem e esquemas

A mesma confiança cobre os servidores de linguagem que rodam o build de um
projeto para carregá-lo: em uma pasta sem confiança, o jdtls do Java inicia sem
o build do Maven ou do Gradle, e os servidores de Kotlin, Scala, Rust, Ruby, C#
e Clojure esperam. Veja
[Servidores que carregam o build de um projeto](/docs/lsp#servers-that-load-a-projects-build).

Ela também cobre dois recursos de XML. O
[servidor do `pom.xml` do Maven](/docs/xml#pomxml-and-the-maven-server) resolve os
parents, plugins e repositórios que um pom cita e pode executar o código deles, então um
`pom.xml` em uma pasta sem confiança é editado com o servidor XML simples até
você confiar nela. Com [Baixar esquemas](/docs/xml#xml-settings) deixado em *Só
em pastas confiáveis*, o servidor XML só baixa os esquemas que um arquivo cita
em uma pasta confiável. Em cada um desses casos o arquivo oferece **Confiar na
pasta**, e **Espaço de trabalho: confiar nesta pasta** na paleta confia na
pasta do arquivo ativo: o projeto aberto quando o arquivo está nele, senão o
próprio projeto Maven de um pom. Ele pergunta antes, com Cancelar como padrão,
e cobre os builds também. Revogar a pasta os desativa de novo.

Revise ou revogue a confiança em **Configurações → Avançado → Pastas
confiáveis**, com o botão **Revogar** no cabeçalho da janela do Maven ou do
Gradle (que mostra *Confiável* ou *Ainda sem confiança*), ou pela paleta com
`workspace.manageTrust` e `workspace.revokeTrust`. Revogar uma pasta que ainda
está coberta por uma pasta-mãe confiável avisa isso, em vez de anunciar uma
revogação que a pasta-mãe anularia. O botão **Remover todas** da lista pergunta antes e diz quantas
pastas perdem a confiança.

Uma pasta em um [host remoto](/docs/remote) é confiada por si só: confiar em
`/srv/app` em um servidor não confia em um `/srv/app` local, nem o contrário.
