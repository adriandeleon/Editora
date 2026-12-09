---
title: Implantações
description: "Mantenha um projeto nesta máquina e execute, compile e depure em um host SSH, com o que mudou copiado para lá antes de cada execução."
source: 9f595f4f2f43
---

Uma **implantação** permite trabalhar em um projeto nesta máquina e executar os
programas dele em outra: um servidor com o banco de dados, uma máquina com GPU, ou uma máquina
com o sistema operacional ou a arquitetura certos. Os códigos-fonte ficam aqui, junto
com os seus servidores de linguagem, o Git e o Histórico local. Antes de uma execução, o Editora copia
o que mudou no projeto para uma pasta em um **host SSH** e depois executa a
configuração **lá, nessa cópia**.

É o inverso de uma [pasta remota](/docs/remote), em que o próprio projeto
fica no host e você o edita por SFTP. Use uma pasta remota quando os arquivos
pertencem ao host. Use uma implantação quando eles pertencem a esta máquina e só o programa
precisa rodar lá.

Uma implantação usa a mesma conexão SSH, os mesmos logins, chaves de host e
[permissão para executar comandos](/docs/remote#allowing-a-host-to-run-commands) que uma
pasta remota. Nada é instalado no host, e esta máquina não precisa de
`ssh` nem de `rsync`.

## Configurar uma

As implantações de um projeto ficam listadas na janela **Implantações**: **Executar →
Implantação → Editar implantações…** (`deploy.edit`), ou **Implantações…** ao lado de
**Executar em** na janela Configurações de execução. **Adicionar** cria uma e **Remover**
apaga uma. Cada campo é salvo quando você sai dele; não há botão Salvar.

| Campo | O que contém |
| --- | --- |
| **Nome** | Como as configurações de execução e os comandos se referem a ela. Renomeá-la a renomeia em todas as configurações que a usam. |
| **Servidor**, **Porta** | O servidor SSH. **De um site salvo** preenche o host, a porta, o usuário, a autenticação e o arquivo de chave a partir de um dos seus [sites salvos](/docs/remote#saved-sites), e a pasta a partir do último caminho do site quando a pasta ainda está em branco. |
| **Usuário** | A conta no host. |
| **Autenticação**, **Arquivo de chave** | As suas chaves padrão de `~/.ssh`, um arquivo de chave específico ou uma senha, como para uma [pasta remota](/docs/remote#authentication). Uma senha ou frase secreta é pedida quando a conexão abre e nunca é guardada. |
| **Pasta no servidor** | Uma pasta absoluta que contém a cópia, como `/home/you/apps/project`. Ela é criada na primeira implantação se não existir. Uma pasta que não pode ser usada é sinalizada enquanto você digita ([veja abaixo](#what-a-deploy-never-does)). |
| **Excluir** | Padrões de arquivos que não devem ser enviados, um por linha ([veja abaixo](#what-is-sent)). |
| **Opções** | **Enviar só o que o Git rastreia ou rastrearia (.gitignore)**, **Remover arquivos apagados do projeto** e **Enviar ao salvar**. As duas primeiras vêm ativadas em uma nova implantação. |

![A janela Implantações com uma implantação, staging: host staging.example.com, porta 22, usuário ada, autenticação automática, pasta no servidor /srv/apps/shelf, uma lista Excluir vazia e as caixas de seleção de Opções, com os botões Implantar agora e Fechar](/screenshots/docs/deployments.png "Uma implantação para um host de staging, preenchida.")

As implantações pertencem a um projeto nesta máquina. Em um projeto remoto, ou na
janela Sem projeto, os comandos de implantação dizem para abrir a janela de um
projeto local.

## Executar em uma implantação

Na janela **Configurações de execução** (`run.editConfigs`), **Executar em** escolhe
onde uma configuração roda: **Esta máquina** (o padrão) ou uma das
implantações do projeto. Os seletores que listam configurações, como **Executar: Configuração
de execução…**, mostram isso depois do que a configuração inicia:
*com.example.App · em app-server*.

Quando você **executa** uma configuração que roda em uma implantação, o Editora:

1. Salva todos os arquivos editados do projeto.
2. Implanta: copia o que mudou para a pasta da implantação. O console Executar
   mostra o progresso, e a primeira linha dele é o resumo da implantação, como
   *Implantado em app-server: 3 enviados, 1 removidos, 412 atualizados*. Parar cancela a
   implantação depois do arquivo que está sendo enviado.
3. Executa o [passo antes do lançamento](/docs/run-debug#a-step-before-the-launch) da configuração,
   depois o programa, no host, na cópia.

Outra execução enquanto qualquer um desses passos está em andamento é recusada, e deixa a
implantação e a inicialização como estão: Parar ainda as cancela.

O programa roda como rodaria em um [projeto remoto](/docs/run-debug#running-on-a-remote-host):
com os interpretadores, o JDK, as ferramentas e o ambiente de login do host, e com saída,
entrada e Parar pela mesma conexão. Um script, um diretório de trabalho ou
outro caminho que aponta para um arquivo dentro do projeto é convertido para o mesmo lugar
na cópia, e um caminho relativo é relativo à pasta da implantação. O
campo **JDK** da configuração indica uma pasta nesta máquina, então não é
usado lá; defina a **Pasta do JDK** para o host em
[Configurações → Remoto → Este host](/docs/remote#what-runs-on-the-host) em vez disso.

Os links de arquivo no console Executar, como os de um stack trace, abrem os arquivos locais,
já que eles são iguais à cópia. **Executar: repetir última** implanta de novo antes de executar.

### Java em uma implantação

Uma configuração Java é **compilada no host**, a partir dos códigos-fonte copiados, com
a própria ferramenta de build do host:

- **Maven**: o `mvn` do host compila o projeto e dá o class path
  (como em um projeto remoto, o do `PATH` em vez de um wrapper `./mvnw`).
- **Gradle**: o `./gradlew` do projeto quando ele tem um wrapper, senão o
  `gradle` do host.

Um projeto Java sem nenhum dos dois não pode rodar em uma implantação, e Executar avisa. Para executar
um jar compilado de outro jeito, use uma configuração de script de shell que o execute.

### Depurar em uma implantação

**Depurar** em uma configuração Java implanta, compila no host e inicia o
programa lá sob o depurador, escutando só no loopback do próprio host.
O Editora faz um túnel dessa porta pela conexão SSH e se anexa a ela, então
pontos de interrupção, passo a passo, variáveis e a pilha de chamadas funcionam nos arquivos locais, como
em qualquer [sessão de depuração Java](/docs/java#debugging). O túnel fecha
quando o programa termina.

Depurar precisa de um arquivo Java do projeto aberto em uma aba, por meio do qual o depurador
trabalha. A depuração em uma implantação é só para Java.

## O que é enviado

Uma implantação envia só os arquivos cujo **conteúdo** mudou desde a última implantação
para aquela pasta. O Editora lembra, nesta máquina, o que cada implantação colocou lá,
e pede ao host os tamanhos e horários dos arquivos da pasta em um só comando. Assim, uma
implantação em que nada mudou custa uma ida e volta, e uma troca de branch que só
mexeu nos horários dos arquivos não envia nada. Os arquivos vão como um único fluxo comprimido para
o `tar` do host (arquivo por arquivo por SFTP quando o host não tem `tar`), e mantêm
os horários de modificação locais.

Quais arquivos contam como do projeto:

- Com **Enviar só o que o Git rastreia ou rastrearia (.gitignore)** ativado, e o
  projeto em um repositório Git, os arquivos que o Git rastreia mais os novos que ele
  não ignora. Caso contrário, todos os arquivos da pasta do projeto.
- Algumas pastas e arquivos sempre ficam de fora: `.git/`, `.hg/`, `.svn/`,
  `.idea/`, `.DS_Store`, `Thumbs.db`, `target/`, `build/`, `out/`, `.gradle/`,
  `node_modules/`, `.venv/`, `venv/`, `__pycache__/`, `*.pyc`, `*.class`,
  `*.hprof`, `*~` e `*.swp`. O host compila o próprio `target/` ou
  `node_modules/`; os seus locais não são enviados.
- **Excluir** adiciona padrões seus, escritos como linhas de `.gitignore`:
  `*.log`, `data/`, `/docs/*.pdf`. Uma linha `!pattern` envia mesmo assim um dos que sempre ficam
  de fora: `!build/` envia a pasta `build/`.

Segredos são arquivos como quaisquer outros: um `.env`, um `http-client.private.env.json`
ou um arquivo de chave no projeto é enviado, a menos que **Excluir** o indique, ou que o Git
o ignore enquanto **Enviar só o que o Git rastreia ou rastrearia** está ativado.

Com **Remover arquivos apagados do projeto** ativado, um arquivo que uma implantação colocou no
host e que o projeto não tem mais é removido do host, junto com qualquer
pasta que fique vazia.

**Enviar ao salvar** implanta cada vez que você salva um arquivo do projeto, logo
depois de salvar, sem executar nada. Uma implantação cujo envio falha não é
tentada de novo a cada salvamento; a próxima implantação bem-sucedida a reativa.

## O que uma implantação nunca faz

Uma implantação toma cuidado com arquivos que ela não colocou lá:

- **Ela remove só os arquivos do próprio Editora.** Um arquivo só é removido quando uma implantação
  o enviou, o projeto não o tem mais, e a cópia do host ainda é a que foi
  enviada. Saída de build, logs, uploads e qualquer outra coisa que o host criou nunca são
  removidos.
- **Ela pergunta antes de substituir um arquivo alterado no host.** Quando um arquivo que uma implantação
  enviou foi alterado no host desde então, **Alterados no servidor** o lista e oferece
  **Sobrescrever** com o arquivo do projeto, **Manter os do servidor** ou Cancelar.
  Um arquivo que você mantém é lembrado como do host: as implantações seguintes o deixam em paz, e
  nunca o removem, enquanto o arquivo do projeto fica como estava. Edite-o no
  projeto e a próxima implantação pergunta de novo. Se o host perder o arquivo, ele é enviado
  de novo.
- **Uma primeira implantação em uma pasta que já tem arquivos pergunta antes.** Quando a
  pasta contém arquivos que o projeto substituiria, **Pasta não vazia** os lista
  e **Substituir** prossegue. Os arquivos que já são iguais são mantidos como
  estão, sem enviá-los de novo.
- **Ela recusa uma pasta ampla demais.** A pasta precisa ser absoluta, e
  não pode ser `/`, uma pasta do sistema como `/usr`, `/etc`, `/var` ou `/tmp`, a
  pasta pessoal da conta, nem uma pasta acima dela. Escolha uma pasta própria abaixo dela,
  como `~/apps/project`.

## Comandos

Todos estão em **Executar → Implantação**. Cada um age sobre a implantação da
configuração selecionada na barra de ferramentas, ou sobre a única implantação do projeto, e
senão pergunta qual.

| Ação | Comando |
| --- | --- |
| Implantar agora: atualizar a cópia sem executar nada | `deploy.now` |
| Comparar com o implantado: o arquivo ativo ao lado da cópia dele no host, no [visualizador de diff](/docs/diff-merge) | `deploy.compare` |
| Abrir terminal na implantação: uma aba do [Terminal](/docs/terminal) no host, na pasta da implantação | `deploy.terminal` |
| Editar implantações… | `deploy.edit` |

A janela Implantações tem o seu próprio botão **Implantar agora** para a implantação
selecionada nela.

## Compartilhá-las

As implantações são guardadas com as configurações de execução do projeto, nesta máquina.
**Exportar configurações para o projeto** (`run.exportConfigs`) as grava em
`.editora/run-configurations.json` junto com as configurações, e
**Importar** (`run.importConfigs`) as traz de volta, como descrito em
[Compartilhá-las com a sua equipe](/docs/run-debug#sharing-them-with-your-team). Uma
implantação não guarda nenhuma senha ou frase secreta, só o host, o usuário, o método de
autenticação, o caminho do arquivo de chave e a pasta. O caminho do arquivo de chave é o deste computador, então
confira [o que o arquivo contém](/docs/run-debug#what-the-file-holds) antes de
fazer commit dele.

## O que o host precisa

- Um servidor **OpenSSH** ou **dropbear**, em Linux ou macOS, com um shell de login
  POSIX, como para [comandos remotos](/docs/remote#hosts-it-works-with). Hosts
  Windows não são suportados.
- **`sh`**, **`find`** e **`tar`**, mais `gzip` para comprimir o fluxo.
  As versões GNU, BSD e BusyBox funcionam. Sem `tar`, os arquivos são enviados um por
  um por SFTP.
- Permissão para executar comandos. A primeira implantação em um host que você não autorizou
  pergunta **Executar comandos em** o host, uma vez, como uma pasta remota faz. **Executar
  comandos no host remoto** em Configurações → Remoto precisa estar ativado; enquanto estiver
  desativado, nada pode ser implantado.
- Para Java, um JDK e Maven ou Gradle (um wrapper do Gradle no projeto é
  suficiente).
