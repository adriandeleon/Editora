---
title: Doctor
description: "O relatório de saúde do Doctor: o que ele verifica, como ler uma linha e agir sobre ela, as linhas dos servidores de linguagem e a atualização de servidores e ferramentas com versão fixada."
source: 19641fb79bc9
---

**`View: Doctor`** (**Exibir: Doctor**, no menu **Ferramentas** e na paleta de
comandos, com link a partir da página de boas-vindas e do botão **Abrir o Doctor**
do registro de mensagens) abre, em uma aba inteira, um relatório de saúde de todos
os comandos externos de que os recursos do Editora dependem, no espírito do
`flutter doctor`. Ele cobre o Git e a CLI do GitHub (inclusive se o
`gh` tem sessão iniciada), o ripgrep, o GnuPG e o seu pedido de senha para
arquivos criptografados, as ferramentas de visualização e de diagramas (`mmdc`,
`maid`, Graphviz, PlantUML, a CLI do Typst), todo servidor de linguagem ativado,
o formatador Python, o ShellCheck e o shfmt, o ESLint, o Prettier e o Biome de um
projeto JavaScript, todo adaptador de depuração que o Editora suporta, os
interpretadores de execução (com uma verificação do JDK 25 para Java, e o
interpretador Python e o Node.js que a execução, a depuração e os servidores de
linguagem compartilham), o Node.js para scripts HTTP, as ferramentas de compilação, o
provedor de IA e o agente, o motor de contêineres (e o WSL no Windows), o
salvamento com privilégios elevados, os navegadores, os pré-requisitos do
instalador integrado, se a janela desenha na GPU
([Renderização gráfica](/docs/troubleshooting#the-whole-window-lags-menus-scrolling-typing))
e os plugins que não conseguiram carregar ou iniciar.

Comece por aqui quando algo que deveria funcionar não funciona: ele responde "a
ferramenta está instalada, é a versão que eu acho, e o Editora está olhando para
a certa?" de uma só vez. Para ver o que essas ferramentas estão fazendo agora e
quanto custam, abra a [Atividade](/docs/activity). **Copiar relatório** coloca o
relatório inteiro na área de transferência, pronto para colar em um relatório de
bug.

![A aba do Doctor rolada até Ferramentas de compilação: Maven, npm, Cargo, a toolchain do Go, Clojure CLI, Leiningen e jkit 0.4.0 OK e mais cinco não instalados; IA e agentes desligado, com Ativar; as outras seções dobradas em uma linha OK cada](/screenshots/docs/doctor.png "O Doctor coloca primeiro o que precisa de atenção e dobra as seções em que tudo está OK.")

## Ler o relatório

Uma ferramenta que falta só é um problema quando a janela precisa dela: um
arquivo daquela linguagem está aberto, o projeto tem o arquivo marcador da
ferramenta, ou você definiu o comando dela. Qualquer outra aparece como **Não
instalado** e não é contada. A linha **Formatador Python** (Ruff ou Black) é
opcional da mesma forma: ela só é um aviso enquanto **Formatar ao salvar
(Ruff/Black)** está ligado. Problemas e avisos são reunidos em **Requer atenção**
no topo; as seções em que tudo está OK se dobram em uma só linha.

Cada linha mostra o comando resolvido e a sua versão ou caminho. Quando algo não
está certo, a linha traz uma dica em linguagem simples e a sua correção:
**Instalar…** (o instalador integrado), **Ativar** para um recurso desligado,
**Como instalar**, e **Configurações…**, que vai direto para a página certa.
Enquanto uma instalação baixa, a linha de status diz quanto já chegou;
**Instalar: cancelar** (`install.cancel`) a interrompe, e um download que não
envia nada durante um minuto é abandonado. Atrás de um proxy, os downloads passam
pelo que `HTTPS_PROXY` indica. Todas as sondagens rodam fora da thread da
interface, e só quando você abre ou atualiza a tela.

Os botões de uma linha também são comandos, que agem sobre a linha em que o
teclado está:
**Doctor: Instalar ou atualizar a ferramenta da verificação** (`doctor.installRow`),
**Abrir as instruções de instalação da verificação** (`doctor.howToInstallRow`),
**Abrir as configurações da verificação** (`doctor.openRowSettings`) e **Limpar a
cache da verificação** (`doctor.clearRow`); **Copiar a verificação**
(`doctor.copyRow`), **Copiar o caminho da verificação** (`doctor.copyRowPath`) e
**Mostrar o caminho da verificação no gerenciador de arquivos**
(`doctor.revealRowPath`) ficam no menu do botão direito.

## Linhas dos servidores de linguagem

Sob o servidor de linguagem XML, a linha **Cache de esquemas XML** mostra quanto
o servidor já baixou (os esquemas e DTDs que os arquivos XML indicam) e onde ele
armazena isso, `cache/lemminx` na pasta de configuração do Editora, com um botão
**Esvaziar**. Com o servidor XML desligado, a linha fica sob o servidor do
`pom.xml` do Maven, e de qualquer forma ela acompanha o seu servidor para
**Requer atenção**. Sob o servidor do Maven, a linha **Armazenamento de artefatos
do lemminx-maven** mostra o tamanho da pasta `.lemminx-maven` onde o
lemminx-maven armazena o que resolve (ao lado do seu repositório Maven local:
`~/.m2/.lemminx-maven`, ou junto à pasta que `<localRepository>` indica em
`~/.m2/settings.xml`, com `${env.…}` expandido), com **Esvaziar**, e **Mostrar no
gerenciador de arquivos** no menu do botão direito. A linha do servidor XML
indica o recurso de reserva em Java (*Java lemminx 0.30.1 (fallback)*) quando o
XML roda nele, e é um erro quando o comando XML carregaria o lemminx-maven, que o
Editora se recusa a iniciar. Um servidor de linguagem que continua travando, ou
cujas requisições falham, é um aviso com um botão **Instalar…** que o instala de
novo e um botão **Reiniciar servidor**, que reinicia só esse servidor; o mesmo
vale para um servidor que esta janela deixou de reiniciar depois de ele travar
repetidamente, e para um servidor Node.js (bash-language-server, Pyright, os
servidores JSON, YAML e outros do npm) quando nenhum `node` é encontrado. As
linhas dos servidores instalados com o npm mostram a versão do pacote instalado.
Um servidor de linguagem que sai assim que inicia mostra o que ele imprimiu, em
vez de *OK*; para o lemminx em um Linux anterior à glibc 2.34, veja
[Instalar o lemminx](/docs/xml#installing-lemminx). Um servidor que continua
falhando enquanto roda um comando que você definiu nas configurações não recebe
**Instalar…**, já que instalar não mudaria esse comando: a dica diz para
corrigir o comando ou limpá-lo para usar o padrão, e depois clicar em
**Reiniciar servidor**.

A linha **HTML** avisa quando a cópia do vscode-langservers-extracted em uso não
consegue carregar as bibliotecas do TypeScript, o que acontece com qualquer cópia
instalada com o npm por conta própria: o JavaScript em `<script>` fica então sem
DOM nem biblioteca padrão, nada é completado depois de `document.` e não há ajuda
de parâmetros. **Atualizar…** instala a cópia do próprio Editora, que as tem, e
um comando HTML em branco a usa. Um comando que é só o texto padrão
(`vscode-html-language-server --stdio`) conta como em branco, então Atualizar
também é oferecido para ele. Quando o comando HTML é seu, a dica diz para limpar
o comando nas configurações e depois clicar em Atualizar. A cópia do próprio
Editora aparece na linha pelo seu programa, como
*vscode-html-language-server --stdio (Editora’s copy)*, em vez de pelo seu longo
caminho na pasta de configuração. Veja
[Instalação](/docs/html-language-server#installing-it).

A linha **Node.js** conta os servidores instalados com o npm que estão abertos
(HTML, CSS, JSON, YAML, Bash, Pyright…) como precisando do Node.js, e não só o
JavaScript e o TypeScript. Quando ele falta e um deles precisa dele, a dica
indica esse servidor, ou, quando vários precisam, indica-os e diz que são scripts
Node.js, e diz para instalar o Node.js ou escolher um no cartão **Node.js** em
**Configurações → Ferramentas de compilação**. A própria linha de um servidor que
não consegue iniciar sem o Node.js diz o mesmo: instale o Node.js (ou inicie o
Editora onde ele esteja no `PATH`), ou escolha um em Configurações → Ferramentas
de compilação → Node.js, e depois clique em **Reiniciar servidor**.

A linha **TypeScript / JavaScript** mostra o TypeScript que o servidor executa e
onde ele está. Ela avisa quando esse TypeScript é a versão 6 ou mais nova: o
TypeScript 6 deixa de fora o `@types/node` e os outros pacotes `@types`
instalados, a menos que um tsconfig os liste, e o TypeScript 7 não tem
`tsserver`, então o servidor não consegue iniciar nele. **Atualizar…** instala o
TypeScript 5.9 do próprio Editora, que o servidor passa a usar. Quando o comando
do servidor é seu, a dica diz para usar **Instalar…** no cartão TypeScript em
Configurações → LSP; o seu comando passa então a usar o TypeScript do Editora.
Veja
[Os recursos do TypeScript estão desligados ou mostram erros falsos](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors).


## ESLint, Prettier e Biome

Para um projeto com um `package.json` na raiz, **Formatação e análise** tem uma
linha **ESLint**, uma **Prettier** e uma **Biome**. Cada uma lê a ferramenta do
`node_modules` do próprio projeto e a sua versão do `package.json` da ferramenta;
nada é executado.

- **OK**: a ferramenta está instalada e a pasta é confiável. A linha mostra a
  sua versão e o seu caminho.
- **Não instalado** (não contado): o projeto não tem configuração do ESLint, ou
  não usa o Prettier nem o Biome.
- **Aviso**: o projeto tem uma configuração (ou o Prettier nas dependências, ou
  a ferramenta escolhida como **Formatador**), mas a ferramenta não está
  instalada; execute `npm install` no projeto. Ou a ferramenta está instalada mas
  a pasta não é confiável, e as ferramentas só rodam em pastas confiáveis.
- **Desativado**: **Verificar com o ESLint** está desligado nas configurações
  (só a linha do ESLint).

O botão **Configurações…** delas abre Configurações → LSP; veja
[ESLint](/docs/javascript-typescript#eslint) e
[Formatar JavaScript e TypeScript](/docs/javascript-typescript#formatting-javascript-and-typescript).

## Atualizar… para servidores mais antigos que os do Editora

O Editora instala alguns servidores e ferramentas na versão exata com que é
testado: jdtls (Java), o depurador JavaScript (js-debug), lemminx (XML), o
servidor do `pom.xml` do Maven (lemminx-maven), gls (Groovy), Metals (Scala), o
servidor Kotlin, clojure-lsp, bash-language-server, vscode-langservers-extracted
(os servidores HTML, CSS e JSON), ShellCheck e shfmt. Um Editora mais novo pode
passar para uma versão mais nova de um deles. Quando a cópia que você tem é mais
antiga que aquela com que este Editora é testado, a linha dela no Doctor é um
aviso que indica as duas versões, e o seu botão **Instalar…** passa a dizer
**Atualizar…**.

**Atualizar…** baixa a versão com que o Editora é testado, substitui a cópia
antiga e reinicia o servidor nela. Se o download falhar, o servidor inicia de
novo na cópia antiga. Instalar… nas configurações também substitui a cópia do
próprio Editora quando se sabe que ela é mais antiga.

O que o aviso diz depende de quem é a cópia:

- **O Editora a instalou.** Por exemplo, *Editora installed 0.10.0; this release
  of Editora is tested with 0.11.0.* Atualizar a substitui.
- **Instalada por um Editora anterior.** O Editora registra a versão de cada
  cópia que instala. Para uma cópia sem registro, o Doctor lê a versão dos
  arquivos dela, ou do que o programa imprime, onde consegue. Onde não consegue
  saber (um servidor Kotlin de um Editora anterior, por exemplo), a linha diz que
  a cópia pode ser mais antiga e oferece Atualizar, que instala a versão testada.
- **A sua própria cópia é mais antiga.** Um servidor de linguagem que você mesmo
  instalou, ou um ShellCheck ou shfmt encontrado no seu `PATH`: Atualizar instala
  a cópia do próprio Editora e a usa no lugar, e a sua cópia fica onde está. O
  Doctor só avisa sobre a sua cópia quando consegue saber a versão dela; caso
  contrário, a linha continua OK.
- **Um caminho do ShellCheck ou do shfmt definido nas configurações.** Você
  recebe o aviso mas não o Atualizar, já que as configurações indicam essa cópia
  de propósito. Atualize essa cópia você mesmo, ou limpe o caminho em
  **Configurações → LSP** para usar a do próprio Editora.

O bash-language-server é um pacote global do npm, e não uma cópia na pasta do
Editora. A linha dele avisa quando ele é mais antigo que a 5.7, a versão mais
antiga que funciona bem com o Editora, e Atualizar instala a 5.8.1 testada.

O vscode-langservers-extracted é instalado com o npm em `plugins/lsp/web` na
pasta de configuração do Editora, na versão 4.10.0. Para uma cópia sua, o Doctor
lê a versão do `package.json` dela.

## Procurar versões mais recentes

Muitos outros servidores e ferramentas o Editora instala na versão mais recente,
então não há versão testada para comparar. **Procurar versões mais recentes**, no
cabeçalho do Doctor, pergunta a cada lugar onde eles são publicados (npm, o proxy
de módulos do Go, GitHub e HashiCorp) qual é a versão mais recente. Ele cobre o
Pyright, os servidores YAML, Dockerfile, TOML e Astro, gopls, clangd,
lua-language-server, tinymist, terraform-ls e a CLI do Mermaid (`mmdc`), e só os
que estão instalados e funcionando. O typescript-language-server não é
consultado: o Editora o instala na versão 5.3.0 com o TypeScript 5.9.3 (veja
[TypeScript e JavaScript](/docs/javascript-typescript#language-server)), e
**Instalar…** substitui a cópia do próprio Editora quando ela é mais antiga que
isso.

Nada é consultado até você clicar no botão: abrir o Doctor ou clicar em
**Verificar novamente** nunca pergunta por versões novas. A barra de status diz então o
que a verificação encontrou: versões mais novas para alguns dos seus servidores
de linguagem e ferramentas, que todos estão na versão mais recente, ou que alguns
não puderam ser verificados (quando você está offline, por exemplo).

Uma linha com uma versão mais nova passa para **Atualizações disponíveis**, abaixo
de **Requer atenção**, e o resumo tem um link para lá. A linha continua OK, diz
qual versão está instalada e qual é a mais recente, e tem um botão **Atualizar…**
que instala a versão mais recente. O Editora mantém o que a verificação encontrou
até você fechar a janela, então um Verificar novamente ainda mostra o grupo.

Os servidores e ferramentas com versão fixada [acima](#update-for-servers-older-than-editoras)
nunca são consultados: uma nova versão do Editora traz as versões mais novas
deles, e **Atualizar…** nas linhas deles as instala. Os servidores que uma
toolchain mantém atualizados, como o rust-analyzer pelo rustup, também não são
consultados.
