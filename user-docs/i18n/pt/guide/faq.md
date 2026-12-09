---
title: Perguntas frequentes
description: "Licença, telemetria, plataformas, assinatura, quais recursos vêm ligados por padrão, ferramentas externas, velocidade de inicialização e personalização."
source: c922200a798d
---

## O Editora é gratuito e de código aberto?

Sim, ele é gratuito e distribuído sob a Licença MIT. O código-fonte está no
[GitHub](https://github.com/adriandeleon/Editora).

## Ele envia dados para casa ou coleta telemetria?

Não há contas, nem telemetria, nem análises, nem envio de relatórios de falha (um
relatório de problema é um arquivo que você escolhe anexar). Nada sobre você ou o
seu código é coletado. Isto é tudo o que o próprio Editora envia pela rede:

- **A verificação de atualizações.** Na primeira inicialização, a página de
  boas-vindas pergunta se deve procurar novas versões, e nada é enviado até você
  responder. Se você disse sim, alguns segundos depois da inicialização e no
  máximo uma vez por dia, o Editora pergunta à API do GitHub se existe uma versão
  mais nova. A pergunta não leva nada sobre você ou os seus arquivos; o GitHub vê
  o seu endereço IP, como em qualquer requisição, e a versão do Editora no
  User-Agent. É uma caixa de seleção em **Configurações → Avançado →
  Atualizações**, ou inicie com `-Deditora.updateCheck=off`. **Sobre o Editora**
  mostra a resposta abaixo da versão, quando a última verificação respondeu, e um
  link **Verificar agora**.
- **O GitHub, pelo seu próprio `gh`.** Quando a [CLI do GitHub](/docs/github) está
  instalada e com sessão iniciada, abrir um repositório do GitHub lista os seus
  pull requests, issues e execuções de workflow, e as verificações do branch em
  que você está, com as suas credenciais do `gh` e só para o GitHub. Desligue
  **GitHub** nas configurações para parar isso.
- **Coisas que uma pasta em que você confiou pede.** Depois que você
  [confia em uma pasta](/docs/trusted-folders), o build Maven ou Gradle dela e os
  servidores de linguagem que o carregam baixam as dependências do projeto, e o
  servidor XML busca os esquemas que um arquivo indica
  (Configurações → LSP → XML: *Baixar esquemas*).
- **Coisas em que você clica.** Instalar um servidor de linguagem ou um
  depurador, **Procurar versões mais recentes** do Doctor, **Atualizar versões** do Maven,
  imagens remotas em uma visualização de Markdown (ela pergunta antes), o registro
  de plugins e qualquer coisa que você execute.
- **Os recursos de IA**, que vêm desligados por padrão. Se você os ligar, o texto
  sobre o qual você age é enviado para o endpoint que você configurar (um modelo
  local, ou um provedor para o qual você fornece uma chave). É assim que o recurso
  funciona, e é a única parte do Editora que transmite o seu código, por isso ele
  continua sendo opcional.

As ferramentas que o Editora inicia para você (execuções, builds, o terminal,
servidores de linguagem) são programas seus. O .NET SDK e o PowerShell recebem a
instrução de desativar a telemetria deles (`DOTNET_CLI_TELEMETRY_OPTOUT=1`,
`POWERSHELL_TELEMETRY_OPTOUT=1`), a menos que você mesmo defina essas variáveis;
qualquer outra ferramenta mantém as próprias configurações.

A [Sincronização de configurações](/docs/settings-sync), também desligada por
padrão, envia os seus trechos, abreviaturas, modelos, dicionário e os atalhos que
você alterou para um repositório Git que você indica e que é seu, e para nenhum
outro lugar.

Os plugins que você instala rodam com acesso total e podem fazer o que quiserem
(veja abaixo).

## Quais plataformas são suportadas?

macOS (Intel e Apple Silicon), Windows (x64) e Linux (x64 e arm64).
O Windows em ARM executa o instalador x64 sob emulação.

## Preciso ter o Java instalado?

Não para os instaladores normais das plataformas; eles trazem o seu próprio
runtime Java. O fat jar portátil precisa do JDK 25 (`java -jar`).

Executar o seu próprio código Java precisa de um JDK, mas não necessariamente do
JDK 25. Um programa de arquivo único cujo `main` é `public` roda no JDK 11 ou
mais novo; um arquivo-fonte compacto (um `void main` de nível superior) ou um
`main` que não é `public` precisa do JDK 25. Um projeto pode indicar o seu próprio
JDK (em `.jkit.toml`, `.sdkmanrc` e semelhantes); caso contrário, o Editora usa o
**JDK padrão** em **Configurações → Ferramentas de compilação**, senão o
`java` do seu `PATH`. Veja
[Executar programas](/docs/run-debug#running-files) e
[O JDK do projeto](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm).

## O instalador diz que é de um desenvolvedor não identificado.

Esse é o instalador do Windows, que não é assinado. O SmartScreen bloqueia o
`.msi` até você permitir, e o pedido de administrador que vem em seguida (ele
instala para todos os usuários) indica o editor como *Desconhecido*. Os passos
estão em [Solução de problemas](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

O aplicativo para macOS é assinado e notarizado pela Apple: o macOS pergunta uma
vez se deve abrir um aplicativo baixado da Internet, e nada mais. Os downloads
para Linux trazem assinaturas OpenPGP, e cada arquivo de versão tem uma atestação
de proveniência do build: [Verificar um download](/docs/getting-started#checking-a-download).

## Quais recursos vêm desligados por padrão?

Menos do que você talvez espere: só os poucos que executam código ou acessam a
rede, como os plugins e os recursos de IA. Todo o resto vem ligado. Os recursos
que dependem de uma ferramenta externa, como o Git ou um servidor de linguagem,
ficam fora de vista até o Editora encontrar essa ferramenta, então uma instalação
nova fica limpa e instalar a ferramenta depois faz o recurso aparecer sozinho.

[Ligar os recursos maiores](/docs/getting-started#turning-on-the-bigger-features)
lista os dois grupos, com o que cada recurso precisa. Os projetos também vêm
ligados desde o início; **Configurações → Espaço de trabalho** os desliga.

## O que acontece com as alterações não salvas se o Editora travar?

Enquanto uma aba tem alterações não salvas, o Editora guarda uma cópia de
recuperação do texto dela na pasta de configuração, incluindo buffers sem título.
Se o editor não fechar normalmente (uma falha, um kill, um logout, uma queda de
energia), a próxima inicialização lista essas cópias e oferece restaurá-las como
abas não salvas. Restaurar nunca grava nos seus arquivos. Veja
[recuperação após falha](/docs/undo-history#crash-recovery).

As versões salvas são outro assunto: cada gravação que altera o arquivo fica
registrada no [Histórico local](/docs/local-history).

## Posso usar os mesmos trechos e modelos em vários computadores?

Sim, com a [Sincronização de configurações](/docs/settings-sync) (Beta,
desligada por padrão). Ela mantém iguais em todos os computadores os trechos, as
abreviaturas, os modelos, o seu dicionário pessoal e os atalhos que você alterou
(em todos os mapas de teclas), por meio de um repositório Git privado que é seu.
Qual mapa de teclas você usa não é sincronizado, e nem as suas outras
preferências, macros e temas; para levá-los, copie a
[pasta de configuração](/docs/configuration) ou use **Exportar configuração…**.

## Como adiciono uma linguagem, um trecho ou uma palavra ao dicionário?

Linguagens: coloque uma gramática TextMate (`.tmLanguage.json`) na pasta
`grammars` da pasta de configuração, e os arquivos dela abrem com essa gramática;
`languages.json` dá a ela mais extensões, os seus tokens de comentário e a sua
indentação ([linguagens próprias](/docs/languages#languages-of-your-own)). Um
servidor de linguagem próprio para ela vai em `language-servers.json`
([servidores de linguagem próprios](/docs/lsp#language-servers-of-your-own)). Para
um único arquivo, clique na linguagem na barra de status, ou execute **Buffer:
Definir linguagem…** (`buffer.setLanguage`). Para pedir que uma linguagem venha
com o Editora, [abra uma issue](https://github.com/adriandeleon/Editora/issues).

Trechos: coloque um `snippets/<language>.json` na sua pasta de configuração (eles
substituem os incluídos). Verificação ortográfica: "Adicionar ao dicionário"
salva em `dictionary.txt`, e você escolhe um idioma por arquivo com "Ortografia:
Definir idioma…". Veja [Configuração](/docs/configuration) e
[Realce, autocompletar e ortografia](/docs/languages).

## Preciso instalar mais alguma coisa?

Não, para edição, visualizações e tudo o que funciona com texto simples. Sim,
para os recursos que dependem de uma ferramenta externa, e de propósito: o
Editora chama o `git`, o `ripgrep`, os servidores de linguagem e as ferramentas
de diagramas que já estão na sua máquina, em vez de trazer as próprias cópias,
então você usa as suas versões e a sua configuração.

Nada quebra quando uma ferramenta falta. O recurso fica oculto até ela aparecer.
Execute o **Doctor** (`view.doctor`) para ver o que foi encontrado, o que está
só meio configurado e o que falta, com um botão de instalação nos que o Editora
consegue buscar para você. Veja [Doctor](/docs/doctor).

## Isto é um clone do Emacs? Preciso saber Emacs?

Não e não. O Emacs é o mapa de teclas padrão porque o modelo de edição é herdado
do Emacs: um kill ring, um mark ring, retângulos com `C-x r`, narrowing,
query-replace, argumentos de prefixo com `C-u`. Se isso é a sua memória muscular,
a maior parte já está aqui, e [a herança do Emacs](/features/emacs-heritage)
lista o que foi mantido e o que deliberadamente não foi.

Se não é, escolha CUA, Sublime Text, VS Code ou IntelliJ IDEA em
**Configurações → Mapas de teclas** e você nunca vai encontrar um atalho
`C-x`. Não há Elisp, e todo comando pode ser encontrado pelo nome na paleta, em
vez de ser algo que você precisa saber de antemão. Para edição modal, ligue o
[Modo Vim](/docs/vim).

## Como ele se compara ao VS Code ou ao IntelliJ?

Há uma página para isso: [como o Editora se compara](/compare). Ela traz medições
de inicialização feitas em uma só máquina com um só método, onde cada editor é mais
forte, e uma seção sobre quando o Editora provavelmente é a escolha errada para
você.

## Posso reassociar teclas ou usar outro mapa de teclas?

Sim. Em **Configurações → Mapas de teclas** você pode alternar entre Emacs
(padrão), CUA, Sublime Text, VS Code e IntelliJ IDEA, e reassociar qualquer
comando com o editor integrado. As alterações valem na hora e são salvas em
`settings.json`. Veja [Mapas de teclas e atalhos](/docs/keymaps).

## Os plugins são seguros?

Os plugins vêm desligados por padrão e rodam com acesso total (sem sandbox), como
uma extensão do VS Code ou do IntelliJ. O registro acrescenta defesas (uma
declaração das capacidades antes de você ativar um, verificação sha-256 dos
downloads e um índice assinado com Ed25519), mas mesmo assim você só deve instalar
plugins em que confia. Veja [Plugins](/docs/plugins).

## Onde ficam as minhas configurações e como as redefino?

Em uma pasta de configuração (`~/.editora/` por padrão). O caminho atual dela está
em **Sobre o Editora**. Você pode exportá-la ou redefinir os padrões em
**Configurações → Avançado**, e usar uma configuração descartável com `--dev` ou
`--config-dir`. Uma redefinição primeiro salva as preferências anteriores como
`settings.json.before-reset-<date>.bak` nessa pasta. Veja
[Configuração](/docs/configuration).

## Ele demora para iniciar? É um aplicativo Java.

Essa é a suposição comum, então aqui estão medições, feitas no Editora 0.22.0 em
outubro de 2026. Em um MacBook Pro de 14 polegadas com Apple M5, abrindo um único
arquivo, o Editora tinha a janela aberta em
cerca de 0,52 segundo, contra 0,59 do VS Code e 2,2 do IntelliJ IDEA. Abrindo a
pasta de um projeto real, levou cerca de 0,58 segundo, contra 0,66 do VS Code e
3,2 do IntelliJ. Uma vantagem de menos de um décimo de segundo sobre o VS Code é
real, mas não é algo que você vá sentir, e essas são reaberturas a quente medidas
até a janela aparecer, não inicializações a frio nem indexação. A máquina, o
método, as ressalvas e a variação entre execuções estão todos em
[como o Editora se compara](/compare).

Os builds nativos incluem um cache de classes AOT, que sozinho vale cerca de um
terço do tempo de inicialização. Se a inicialização ou a edição algum dia
parecerem lentas, veja [Solução de problemas](/docs/troubleshooting#performance).

## Por que JavaFX?

O Editora é uma única base de código para macOS, Windows e Linux, distribuída
como um aplicativo por plataforma com o seu próprio runtime Java, e sem nenhum
motor de navegador dentro. O JavaFX é o que torna possível essa base de código
única:

- **Ele desenha com a GPU e aplica estilos com CSS** nas três plataformas, e é
  assim que funcionam os temas, a barra de título personalizada e as superfícies
  próprias do editor.
- **A JVM já tem a maior parte das peças de um editor:** o LSP4J conversa com os
  servidores de linguagem, o Apache MINA SSHD faz o desenvolvimento remoto, o
  JediTerm e o pty4j fazem o terminal, e o Jackson lê todos os arquivos de
  configuração. A maioria dos servidores de linguagem que valem a pena (jdtls, os
  servidores de Kotlin e Groovy, Metals, lemminx) também são programas da JVM.
- **As ferramentas do Java mantêm uma base de código grande sob controle:** a
  verificação de nulos é um erro de build (NullAway), e as regras de arquitetura
  são testes que fazem o build falhar.

O que isso custa, sem rodeios:

- **Memória.** Cerca de 600 MB com a página de boas-vindas aberta, e mais em um
  projeto grande. Um servidor de linguagem como o jdtls é uma segunda JVM com o
  seu próprio heap. Um editor em código nativo usa menos.
- **Inicialização.** Uma JVM inicia mais devagar que código nativo. Os builds
  empacotados usam um runtime reduzido (jlink) e um cache de classes AOT para
  abrir a janela em cerca de um segundo; veja
  [Ele demora para iniciar?](#is-it-slow-to-start-its-a-java-app).
- **A superfície de texto precisou de trabalho.** O Editora edita com o
  RichTextFX, e distribui forks próprios dele (para dicas inline) e do Flowless,
  a lista virtual que fica por baixo dele (para velocidade de layout em arquivos
  longos).

Não encontrou a sua resposta?
[Abra uma issue](https://github.com/adriandeleon/Editora/issues).
