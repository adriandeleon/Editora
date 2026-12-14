---
title: "JavaScript & TypeScript"
description: "O servidor TypeScript, ESLint e formatação, executar scripts Node.js e Deno, testes Jest, Vitest, Deno e node:test, e depurar código Node.js, Deno e de navegador."
source: 4a2036cf0015
---

O JavaScript e o TypeScript recebem inteligência de código do `typescript-language-server`, rodam no Node.js (ou no Deno) a partir do gutter, executam testes com Jest, Vitest, Deno ou `node --test`, e depuram com o js-debug do VS Code, no Node.js ou em um navegador. O que todas as linguagens compartilham está nas páginas de [servidores de linguagem](/docs/lsp), de [execução](/docs/run-debug) e de [depuração](/docs/debugging); esta página trata do que é próprio do JavaScript e do TypeScript.

## Servidor de linguagem

Arquivos JavaScript e TypeScript usam o **typescript-language-server**, que executa
o `tsserver` do próprio TypeScript. **Instalar…** no cartão dele (ou *Instalar: suporte à linguagem TypeScript
/ JavaScript (Node.js)*, `install.jsSupport`) instala
o typescript-language-server **5.3.0** e o TypeScript **5.9.3** com npm em
`plugins/lsp/typescript`, dentro da pasta de configuração do Editora. Nada é instalado
globalmente, então o seu próprio `tsc` fica como está. Com o comando do servidor deixado
em branco, o Editora executa essa cópia. O servidor roda no mesmo Node.js que
[Executar](#running).

**Por que o TypeScript 5.9.** O TypeScript 6 deixa de fora os pacotes `@types`
instalados, como `@types/node`, a menos que um tsconfig os liste. O código Node.js
então mostra erros falsos como *Cannot find name 'process'*, e o JavaScript simples
fica sem tipos para as APIs do Node. O TypeScript 7 é um novo compilador
escrito em Go e não tem `tsserver`, então o typescript-language-server não consegue rodar
nele. O TypeScript 5.9 não tem nenhum dos dois problemas.

**Qual TypeScript roda**, nesta ordem:

1. O `node_modules/typescript` da própria pasta, em uma
   [pasta confiável](/docs/trusted-folders).
2. O TypeScript 5.9.3 do próprio Editora, quando está instalado, mesmo para um servidor
   que você mesmo instalou ou um comando que você definiu.
3. O TypeScript instalado ao lado do servidor.

A linha **TypeScript** do cartão mostra o que está em uso, como *o do próprio Editora,
…*. Enquanto um arquivo JavaScript ou TypeScript está ativo, o segmento LSP da barra de status
também o nomeia, por exemplo **LSP: TypeScript 5.9.3**.

Quando o único TypeScript encontrado é o 6 ou mais recente, a linha TypeScript do cartão e o
[Doctor](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors)
avisam: *TypeScript 6.0.3: deixa de fora os pacotes @types*, ou *TypeScript
7.0.2 não tem tsserver*. Sem nenhum TypeScript que tenha um `tsserver` (só um
TypeScript 7, ou nenhum), o Editora não inicia o servidor. A barra de status
avisa, com a correção primeiro: *Instale o TypeScript 5.9 (Configurações → LSP): o TypeScript
7.0.2 não tem tsserver*. O banner de instalação do arquivo oferece **Instalar**, que adiciona
o TypeScript 5.9.3 e o typescript-language-server 5.3.0 do próprio Editora à pasta dele
com npm; o seu próprio TypeScript não é alterado. O **Agora não** do banner
e a opção dos avisos de instalação funcionam como para um servidor ausente. O Editora
não tenta de novo cada vez que você abre outra aba.

**O TypeScript da própria pasta só roda depois que você confia na pasta.** Muitos projetos
têm o seu próprio `node_modules/typescript`. Isso é código da pasta, então
o Editora só o usa em uma pasta confiável, e o aviso de confiança pergunta sobre ele
(veja [o aviso](#a-folders-own-typescript-and-the-trust-prompt)). Até lá,
é usado o TypeScript do próprio Editora, senão o que está ao lado do servidor. Quando o
TypeScript da própria pasta tem outra versão principal que não a que está rodando, a
barra de status avisa uma vez, quando o servidor fica pronto: *Esta pasta tem o TypeScript
5.4.5, mas o Editora executa aqui o 5.9.3 até a pasta ser confiável*, já que os resultados
podem diferir do `tsc` da própria pasta. Quando a cópia da pasta é a única,
o servidor espera até você executar *Projeto: confiar nas configurações deste projeto*
(`lsp.trustProjectSettings`). Sem um projeto, a barra de status diz que só
um projeto pode ser marcado como confiável, e aponta para **Instalar…**. Em um host remoto, o
servidor continua escolhendo o TypeScript sozinho.

**As definições de tipos não são baixadas.** Por conta própria, o servidor baixa
pacotes `@types` do registro do npm para as bibliotecas que o seu JavaScript usa.
O Editora desliga isso. Para ligar, use **Baixar definições de tipos
automaticamente** no cartão TypeScript / JavaScript em **Configurações → LSP**. Quando
uma pasta não tem os tipos do Node.js, a barra de status sugere
`npm install --save-dev @types/node`, para que a documentação ao passar o ponteiro e o autocompletar conheçam as APIs do Node.
A dica substitui a linha de servidor pronto e fica na barra de status.

**O que ele acrescenta:**

- **LSP: organizar importações** (`lsp.organizeImports`) ordena as importações e remove
  as não usadas. Em uma linha com um problema, o menu de ações de código também oferece
  **Fix all**, **Add all missing imports** e **Remove unused**, e as correções
  rápidas seguem a indentação do próprio arquivo.
- **As importações acompanham os arquivos movidos.** Mover ou renomear um arquivo `.ts` ou `.js` na
  árvore Projeto atualiza as importações que o nomeiam, em arquivos abertos e fechados,
  e as salva. Uma pasta renomeada faz o mesmo, a não ser que um servidor Java
  a atenda.
- **Detalhes do autocompletar**: o painel de documentação ao lado de um autocompletar mostra
  a assinatura, como os parâmetros do método ou de onde vem uma importação
  automática.
- **Dicas inline** para nomes de parâmetros, tipos de retorno e valores de enum, quando as
  [dicas inline](/docs/lsp-navigation#reading-the-code) estão ativadas.
- **Lentes de código**: uma contagem de referências em cada função, quando as lentes de código estão
  ativadas.
- **Tags JSX em par**: em arquivos JSX e TSX, renomear `<div>` renomeia o seu
  `</div>` enquanto você digita, e vice-versa; digitar dentro de `<>` também nomeia o
  `</>` do fragmento. O servidor diz quais tags formam pares, um instante depois que o
  cursor para em um nome de tag. **Renomear automaticamente a etiqueta HTML/XML emparelhada**
  (Configurações → Editor → Edição) desliga isso, como faz para o
  [HTML](/docs/html).

Um `tsserver` que morre reinicia o servidor, dentro do
[limite de falhas](/docs/lsp#while-the-server-works), e a barra de status diz que ele parou
inesperadamente. Os arquivos JavaScript e TypeScript mantêm o servidor até
**50.000 linhas**, mesmo quando o limite **Desativar o servidor de linguagem acima de** está mais baixo.

**Um projeto grande demais para a memória do servidor.** O `tsserver` roda no Node.js, que
lhe dá um heap de 4 GB por padrão; um programa muito grande (o próprio repositório do
VS Code, 12.000 arquivos em um único `tsconfig.json`) precisa de mais. Quando a memória acaba,
o servidor não é reiniciado contra a mesma parede: a barra de status diz "O TypeScript
ficou sem memória em *projeto* (heap de 4 GB)", as abas do projeto perdem os seus
diagnósticos, e o Editora oferece dobrar a memória e reiniciar o servidor, até
a metade da memória do seu computador. **Configurações → LSP → TypeScript → Memória do servidor
TypeScript (MB)** define isso você mesmo, para todos os projetos (0 mantém o padrão do Node). Em um
projeto grande (2.000 arquivos TypeScript e JavaScript ou mais, sem contar
`node_modules`, `dist` e `out`), um servidor com mais memória que o padrão
conta como um dos
[servidores grandes que se revezam](/docs/lsp#workspace-roots-and-lifetime), na
proporção do seu tamanho: com 8 GB, ele pode esperar que um servidor Java pare primeiro. Um
projeto menor nunca enche essa memória, então o servidor dele inicia na hora.

**Raízes do espaço de trabalho.** Sem um projeto aberto, a raiz do servidor de um arquivo é a
pasta mais próxima com um `tsconfig.json` ou `jsconfig.json`, depois uma com um
`package.json`, depois o repositório Git. Um monorepo continua recebendo **um único servidor**:
a raiz se amplia até a pasta mais externa acima que seja a raiz de um workspace, uma
com um `package.json` que lista `"workspaces"`, um `pnpm-workspace.yaml` ou um
`tsconfig.json` com `"references"`. Ela nunca se amplia até a sua pasta pessoal ou
acima, nem para fora de um projeto aberto. Scripts sem nenhum desses arquivos acima
deles compartilham um único servidor, onde quer que estejam, em vez de iniciar um cada.

![main.ts com o cursor em checkout e o cartão de documentação do servidor TypeScript: (alias) checkout(shelf: readonly Item[], limit: number): Receipt, importado de ./shelf.ts; a barra de status mostra LSP: TypeScript 6.0.3](/screenshots/docs/ts-hover.png "A documentação do servidor TypeScript ao passar o ponteiro sobre uma função importada.")

### O TypeScript da própria pasta e o aviso de confiança

Quando uma pasta não traz nada para confiar além do seu próprio TypeScript, o aviso de confiança
pergunta só sobre isso: **Executar o TypeScript próprio da pasta *name*?** Ele diz que,
uma vez confiável, os recursos de JavaScript e TypeScript executam essa cópia em vez da
do Editora, e que o código dela roda com os seus privilégios. Cada cópia é listada em
uma linha, por exemplo *TypeScript 5.9.3 em node_modules/typescript, executado pelo
servidor de TypeScript / JavaScript*. Quando a pasta também tem um
`.editora/settings.json` com configurações para confiar, o aviso é o de sempre,
**Usar as configurações da pasta *name*?**, com as linhas do TypeScript na
lista.

O servidor do Astro também carrega um TypeScript. A linha dele (*… carregado pelo servidor
do Astro*) só aparece quando a pasta tem um `astro.config.*` ou um arquivo `.astro`
está aberto. A confiança é lembrada para a pasta e as pastas dentro dela;
revogue-a em Configurações → Avançado, em Pastas confiáveis.

### ESLint

O **ESLint** do próprio projeto verifica arquivos JavaScript e TypeScript (`.js`,
`.jsx`, `.mjs`, `.cjs`, `.ts`, `.tsx`, `.mts` e `.cts`) quando o projeto tem uma
configuração do ESLint (`eslint.config.*`, um arquivo `.eslintrc*` ou uma chave `eslintConfig`
no `package.json`) e o ESLint instalado em `node_modules`. Ele verifica um
arquivo quando a aba dele é exibida, 2 s depois que você para de digitar, e ao salvar. Os
problemas dele se juntam aos do servidor TypeScript nos sublinhados ondulados, no contador de problemas e
na janela Problemas, com **eslint** como origem. O ESLint roda a partir da pasta
da configuração dele, no Node.js do projeto, e só a partir do `node_modules`
do projeto: uma cópia global ou do `PATH` nunca é usada.

- **Ações de código** lista as correções e sugestões de cada problema, como *Fix
  this no-var problem*, e *Corrigir todos os problemas do ESLint corrigíveis automaticamente*. Elas aparecem
  enquanto o servidor TypeScript roda; a lâmpada não acende para uma linha
  só com problemas do ESLint.
- **ESLint: Corrigir todos os problemas** (`eslint.fixAll`) aplica todas as correções automáticas
  ao arquivo ativo. A barra de status diz quantos problemas sobram. Uma correção
  de uma verificação mais antiga que a sua última edição é recusada com *O arquivo mudou
  desde que o ESLint o verificou*; tente de novo em um instante.

O ESLint carrega a configuração e os plugins do projeto, que são código, então
só roda em uma [pasta confiável](/docs/trusted-folders). Em uma
pasta não confiável, o primeiro arquivo JavaScript ou TypeScript do projeto avisa isso
uma vez por janela, com **Confiar na pasta** e **Agora não**. Um projeto com uma
configuração mas sem o ESLint instalado fica em silêncio; a linha **ESLint** do Doctor
diz *Configuração do ESLint encontrada, mas o ESLint não está instalado*.

Os problemas do ESLint só aparecem enquanto **Ativar LSP (servidores de linguagem)** está ativado.
**ESLint: Corrigir todos os problemas**, as correções ao salvar e o Prettier ou o Biome funcionam com ele
desativado. Para parar o ESLint, desative **Verificar com o ESLint** (veja
[as configurações](#eslint-and-formatting-settings)).

### Formatar JavaScript e TypeScript

**Formatar documento** (`lsp.formatDocument`) em um arquivo JavaScript ou TypeScript
usa a configuração **Formatador**:

- **Automático** (o padrão): o **Prettier** do projeto quando o projeto o usa
  (um arquivo de configuração do Prettier, uma chave `prettier` no `package.json` ou
  o Prettier entre as dependências) e o tem instalado; senão o **Biome** dele
  quando tem um `biome.json` ou `biome.jsonc` e o Biome instalado; senão o
  servidor TypeScript.
- **Prettier** ou **Biome**: essa ferramenta, quando está instalada no projeto,
  diga a configuração o que disser.
- **Servidor TypeScript**: sempre o servidor.

O Prettier e o Biome rodam a partir do `node_modules` do projeto, no
Node.js do projeto, e só em uma pasta confiável. Com **Automático**, uma pasta não confiável
ou uma ferramenta ausente deixa o arquivo para o servidor. Com **Prettier** ou
**Biome**, uma ferramenta que não consegue rodar mostra o motivo na barra de status e deixa o
texto como está. O resultado é uma única edição que se pode desfazer, e a barra de status nomeia a
ferramenta, por exemplo *Formatado com Prettier*. Quando a ferramenta falha, a barra de status
mostra a primeira linha de erro dela e o texto fica como estava.

Com uma seleção, Formatar documento passa ao Prettier o intervalo da seleção. O Biome,
ou nenhuma ferramenta, deixa o intervalo para o servidor.

### Ações ao salvar

Três opções arrumam um arquivo JavaScript ou TypeScript depois que você o salva, nesta
ordem: **Organizar importações ao salvar**, **Aplicar correções do ESLint ao salvar** e
**Formatar ao salvar**. Elas rodam depois de um salvamento explícito, nunca depois do salvamento automático.
Quando alteram o arquivo, o Editora o salva de novo, e um único desfazer desfaz todas
as alterações delas. Uma etapa é pulada quando você digita no arquivo enquanto ela roda.
Organizar importações precisa do servidor TypeScript. As três vêm desativadas por padrão.

### Configurações de ESLint e formatação

O grupo **ESLint e formatação** no cartão TypeScript / JavaScript em
**Configurações → LSP** contém:

| Configuração | Valores | Padrão |
|---|---|---|
| **Verificar com o ESLint** | Ativado · Desativado | Ativado |
| **Formatador** | Automático · Prettier · Biome · Servidor TypeScript | Automático |
| **Organizar importações ao salvar** | Ativado · Desativado | Desativado |
| **Aplicar correções do ESLint ao salvar** | Ativado · Desativado | Desativado |
| **Formatar ao salvar** | Ativado · Desativado | Desativado |

Elas valem para todas as janelas de uma vez.

## Execução

<a id="running-nodejs-scripts"></a>Um arquivo `.js`, `.mjs`, `.cjs`, `.ts`, `.mts` ou `.cts` roda no Node.js, e
o mesmo vale para um script cujo shebang nomeia `node`. Um arquivo de declaração de tipos (`.d.ts`)
não tem código, então não recebe ▶. Arquivos JSX e TSX precisam de um bundler, então Executar não
os inicia.

**Qual Node.js roda.** Executar, as configurações de execução, Depurar, os scripts npm e o
servidor de linguagem TypeScript usam todos o mesmo Node.js. O primeiro destes vence:

1. o campo **Node.js** de uma configuração de execução;
2. a versão que um arquivo `.nvmrc` ou `.node-version` nomeia, quando o nvm tem essa
   versão instalada. O arquivo é procurado da pasta do script até a
   raiz do projeto, então o `.nvmrc` da raiz de um monorepo vale para cada um dos pacotes dele
   (sem projeto aberto, a busca para na pasta do pacote). As versões do nvm
   são procuradas em `$NVM_DIR` (ou `$XDG_CONFIG_HOME/nvm`), depois em
   `~/.nvm`. Uma versão como
   `20` ou `20.11` escolhe a instalação correspondente mais recente; um alias como `lts/*`
   não é seguido;
3. o campo **Node.js** no cartão **Node.js** em **Configurações → Ferramentas
   de compilação**;
4. o `node` do seu `PATH` (o `PATH` do shell de login, então o padrão do nvm, do fnm
   ou do Volta conta).

Quando um `.nvmrc` pede uma versão que o nvm não tem, a execução segue com
o próximo Node.js da lista, e o console de execução avisa isso primeiro, por exemplo
*.nvmrc pede o Node.js 18, que o nvm não tem: usando em vez disso configuração
Node.js*.

Em um host remoto, no WSL ou em um contêiner, Executar, o ▶ de um arquivo de teste e Depurar
escolhem na mesma ordem, com as respostas desse host. O `.nvmrc` ou o
`.node-version` é lido no host, da pasta do script até o projeto
(ou a pasta do pacote, sem projeto). A versão vem do nvm do host
(`$NVM_DIR`, senão `$XDG_CONFIG_HOME/nvm`, depois `~/.nvm` lá). O passo 3 é
o **Node.js** definido para esse host em Configurações → Remoto → Este host, e o passo 4,
o `node` do host. Uma versão que o nvm do host não tem, ou um alias como
`lts/*`, recai nesses dois, e o console de execução avisa isso.

Os outros servidores de linguagem npm do Editora (HTML, CSS, JSON, YAML, Bash, Pyright…)
pulam o passo 2: rodam na configuração **Node.js**, senão no `node` do seu `PATH`, então
um Node.js antigo fixado por um projeto não consegue quebrá-los.

A dica do chip de runtime da janela Executar termina com a origem da escolha desse Node.js,
como *Escolhido por: .nvmrc, via nvm*, também em um host.
O [Doctor](/docs/doctor) tem uma linha **Node.js** que nomeia o
Node.js em uso e por que ele foi escolhido, por exemplo *configuração Node.js* ou
*.nvmrc, via nvm*.

**Onde roda.** Um script roda na pasta do pacote dele: a pasta mais próxima acima
dele com um `package.json`, nunca uma dentro de `node_modules` e nunca a sua pasta
pessoal. Sem um `package.json`, ele roda na própria pasta do script.

**Como roda.** O Editora acrescenta `--enable-source-maps`, para que um stack trace de
código compilado nomeie o código-fonte original, e define `FORCE_COLOR=1`, para que o console
de execução mostre as cores do programa (a não ser que você defina `NO_COLOR`). Um shebang
`node` mantém as suas flags, como `#!/usr/bin/env -S node --no-warnings`, mas
roda no Node.js escolhido acima. Um shebang que nomeia `deno`, `bun`, `tsx`
ou `ts-node` roda com esse programa, como está escrito.

O **TypeScript** roda da primeira maneira que funcionar para o arquivo:

1. **O tsx do projeto.** Quando há um `node_modules/tsx` na pasta do arquivo ou em uma
   pasta acima dela (até a raiz do projeto), o Node.js executa o arquivo com
   `--import tsx`. Continua sendo o Node.js escolhido acima, com as flags dele.
2. **O arquivo compilado.** Quando o `tsconfig.json` mais próximo tem um `outDir` e
   o arquivo para o qual ele compila existe (`src/index.ts` → `dist/index.js`), esse arquivo
   roda, com source maps. A primeira linha do console avisa isso: *Executando o arquivo
   compilado dist/index.js (gerado a partir de src/index.ts)*. Quando o arquivo compilado é
   mais antigo que o código-fonte, a linha diz para compilar de novo para executar as suas últimas
   alterações.
3. **Node.js simples** 22.18 ou mais recente, que remove os tipos sozinho. Em um
   Node.js mais antigo, Executar diz que o arquivo precisa do 22.18 ou mais recente (ou do tsx) em vez
   de mostrar um erro de sintaxe. O Node.js simples não consegue associar uma importação de `./greet.js`
   a `greet.ts`, que é como um projeto com `"module": "NodeNext"` escreve as
   importações; quando essa importação falha, uma dica segue o erro: adicione o tsx ao
   projeto (`npm install -D tsx`), ou compile-o para que Executar use o arquivo compilado.

O ▶ de um arquivo de teste TypeScript segue o mesmo caminho.

**Arquivos de teste.** O ▶ de um arquivo de teste executa os testes dele, com Jest, Vitest, Deno
ou `node --test`; veja [Testes](#tests).

**Projetos Deno.** Um arquivo cujo arquivo de projeto mais próximo acima é um `deno.json`
ou `deno.jsonc` (antes de qualquer `package.json`) roda no Deno, como
`deno run --allow-all`, a partir da pasta desse `deno.json`. Todas as permissões
são concedidas porque o console de execução não consegue responder aos pedidos de permissão do Deno. Um
shebang que nomeia um programa, ou um Node.js definido em uma configuração de execução, continua
vencendo. O Editora encontra o `deno` no seu `PATH`, senão em `$DENO_INSTALL/bin`, senão em
`~/.deno/bin`; sem ele, Executar diz que o arquivo está em um projeto Deno e para
instalar o Deno a partir de deno.com.

Enquanto o programa roda, a janela Executar nomeia o runtime dele, como
**Node.js 24.18.1** (veja
[Em qual runtime um programa roda](/docs/run-debug#which-runtime-a-program-runs-under)).

## Testes

Um arquivo de teste é um arquivo `*.test.*` ou `*.spec.*`, ou qualquer script dentro de uma pasta `test/`,
`tests/` ou `__tests__/`. O ▶ dele e Executar arquivo executam os testes com o
executor do próprio pacote, e **Executar teste no cursor** (`test.runAtCaret`) executa só
o teste ou o bloco `describe` em que o cursor está. O teste no cursor é encontrado
a partir das chamadas `describe`, `context`, `suite`, `it` e `test` em volta dele (com
`.only`, `.skip`, `.each` e afins); quando um nome no caminho não é uma string
simples, como um template com `${…}`, o arquivo inteiro roda. Os resultados preenchem
[Resultados dos testes](/docs/test-runner), e **Reexecutar testes com falha** e
**Reexecutar este teste** os executam de novo com o filtro do próprio executor.

**Jest e Vitest.** Um pacote usa o Vitest quando tem um arquivo `vitest.config.*`
ou lista `vitest` nas dependências, senão o Jest quando tem um
arquivo `jest.config.*`, uma dependência `jest` ou `jest-cli`, ou uma chave `"jest"` no
seu `package.json`. O executor precisa estar instalado em `node_modules` (no
pacote ou em uma pasta acima dele, como em um workspace); antes do `npm install`, o
arquivo roda com `node --test`. O Editora executa o script do próprio executor no
Node.js escolhido [como para Executar](#running), a partir da pasta do pacote:
o Jest com `--runInBand`, o Vitest com `vitest run`, que roda uma vez em vez de
ficar observando. Um teste no cursor é passado pelo nome (`-t`).

**Deno.** Um arquivo de teste em um [projeto Deno](#running) (`test.ts`,
`*_test.ts`, `*.test.ts` e afins) roda com `deno test --allow-all`; um
teste no cursor roda sozinho com `--filter`. Uma chamada `Deno.test(…)` ou
`describe`, `it` ou `test` de nível superior é o teste no cursor, já que o filtro do Deno
só corresponde a testes de nível superior.

**node:test.** Sem nenhum dos dois executores, um arquivo de teste roda com `node --test`.
O console de execução mostra o relatório legível do próprio node, enquanto Resultados dos testes lê um
relatório TAP da mesma execução. Um arquivo de teste que não consegue carregar, por exemplo por um
módulo ausente, é uma linha com falha com o nome do arquivo, com o erro e o
stack trace. Um teste pulado ou todo aparece como pulado com o seu próprio nome, com ou
sem um motivo. Reexecutar testes com falha em um arquivo que não carregou executa o arquivo
inteiro de novo.

## Depuração

**Depurar** em um arquivo JavaScript ou TypeScript (`.js`, `.mjs`, `.cjs`, `.ts`,
`.mts`, `.cts`, ou um script com shebang `node`) o executa no vscode-js-debug,
iniciado exatamente como Executar o inicia: o mesmo Node.js, as mesmas flags, o mesmo ambiente e a mesma
pasta, e para TypeScript o tsx do projeto ou o arquivo compilado (veja
[Scripts Node.js](#running)). Esse Node.js é escolhido como descrito em
[Qual Node.js roda](#running): o da configuração, depois o
`.nvmrc` ou o `.node-version` do projeto, depois o cartão **Node.js** em **Configurações → Ferramentas
de compilação**, depois o `node` do seu `PATH`. A primeira linha do console de depuração é o comando que roda. Quando esse
é um arquivo compilado mais antigo que o código-fonte, uma linha vermelha avisa isso: compile o projeto
antes para depurar as suas últimas alterações. O cartão **JavaScript (Node.js)** em **Configurações →
Depuração** tem um link para o cartão Node.js, e a linha **Detectado** dele nomeia a
versão do vscode-js-debug e o Node.js em que ele roda, como *encontrado (1.117.0 ·
Node.js v24.18.1)*.

- Arquivos **TypeScript** sem tsx nem arquivo compilado são depurados no
  Node.js simples 22.18 ou mais recente. Com um Node.js mais antigo, Depurar avisa isso. Em um projeto
  que compila o TypeScript, um ponto de interrupção em um código-fonte `.ts` para ali quando
  o JavaScript compilado roda, através dos source maps.
- Arquivos **JSX e TSX** não podem ser executados pelo Node.js. Depure o JavaScript compilado
  em vez disso; um ponto de interrupção no arquivo `.jsx` ou `.tsx` continua parando ali através do
  source map.
- **Saída e entrada.** Toda a saída chega ao console de depuração na ordem em que o
  programa a escreveu, com as cores, incluindo `process.stdout.write` e os prompts de
  `readline`. A saída para o stderr não aparece em vermelho, porque compartilha
  o fluxo do stdout para manter essa ordem. O programa pode ler as linhas que você digita ali
  (veja
  [Entrada do programa no console de depuração](/docs/debugging#program-input-in-the-debug-console)).
- Os módulos do próprio Node.js são pulados, então Entrar não entra neles. Na
  pilha de chamadas, os quadros do próprio Node.js se dobram em uma única linha, como *… 7 quadros de
  código de runtime ou de biblioteca (clique para mostrar)*; clique nela para vê-los.
- Código executado por `eval` abre somente leitura onde para, e aceita
  pontos de interrupção durante a sessão (veja [Código sem arquivo](/docs/debugging-threads#code-without-a-file)).
  **Depurar: Fontes carregadas…** lista os scripts do programa
  ([Fontes e módulos carregados](/docs/debugging-threads#loaded-sources-and-modules)).
- Os [pontos de interrupção em lambdas](/docs/debugging-breakpoints#lambda-breakpoints) param dentro de arrow functions e de
  expressões de função cada vez que elas rodam.
- Todo ponto de interrupção é colocado antes de o programa começar a rodar, então um nas
  primeiras linhas do programa, ou em uma função que ele chama logo, também para na
  primeira execução.
- Uma condição de ponto de interrupção que não é JavaScript válido marca o ponto de interrupção como
  rejeitado, e o console diz por quê, uma vez.
- Processos filhos e worker threads mostram todas as suas threads. A linha de status
  nomeia o arquivo em que uma thread parou, como *Suspenso em worker.js —
  parent.js*.
- **Depurar teste no cursor** (`test.debugAtCaret`) executa o teste no cursor
  com o executor do pacote (veja [Testes](#tests)) e para nos
  pontos de interrupção dele: o Jest em um único processo (`--runInBand`), o Vitest com os workers
  anexados à medida que iniciam, ou `node --test` com um padrão de nome.
- **Deno.** Depurar em um arquivo de um [projeto Deno](#running) o executa com
  `deno run` (`deno test` para um teste, ou Depurar teste no cursor) com
  `--inspect-wait`, e o vscode-js-debug se anexa a ele.
- As [configurações de execução](/docs/run-debug#run-configurations) **Script Node.js** e **Script npm**
  podem ser depuradas, iniciadas como Executar as inicia.

**Aplicações Electron.** Em um pacote cujas dependências nomeiam `electron`, com
o Electron instalado em `node_modules`, Depurar no arquivo principal da aplicação (o
`main` do pacote) ou em qualquer arquivo que carrega `electron` (um módulo de janela, um
script de preload) depura a aplicação inteira, como as configurações *Electron: Main* e
*Electron: Renderer* do VS Code fazem juntas: o processo principal no
depurador, e as janelas da aplicação anexadas, em uma segunda sessão. Os pontos de interrupção
param tanto nos arquivos do processo principal quanto nos scripts das páginas, e **Parar**
encerra as duas sessões e a aplicação. Os argumentos definidos por **Arquivo: Executar com
argumentos…** vão para o Electron. *Executar arquivo* nos mesmos arquivos inicia a aplicação, como
`npm start` (`electron .`) faz. O Electron baixa o seu programa na primeira vez
que inicia, não no `npm install`; até lá o Editora avisa isso, e
`npx install-electron` na pasta da aplicação (ou um `npm start`) o baixa.

**Anexar a um programa em execução.** Inicie o Node.js com `--inspect` (por exemplo
`node --inspect server.js`), depois execute **Depurar: Anexar a um programa em execução…**
(`debug.attach`) em um arquivo JavaScript ou TypeScript. Ele pede o
`host:port` do inspector, como `localhost:9229`. Uma vez anexado, o console
nomeia o endereço, como *Anexado a 127.0.0.1:9229.* Um programa iniciado com `--inspect-brk` espera
antes da primeira linha; anexar não o inicia, então pressione Continuar. A
lista de endereços anteriores é só para uma JVM: em um arquivo JavaScript ou TypeScript,
Anexar e **Depurar: anexar novamente** pedem ambos o endereço do inspector.
[Anexar a um processo](/docs/debugging-sessions#attach-to-process) lista em vez disso os programas Node.js iniciados com
`--inspect`, para que você não precise do endereço.

O próprio vscode-js-debug precisa do Node.js 18 ou mais recente para rodar. Um Node.js mais antigo
escolhido para um projeto continua executando o programa, enquanto o vscode-js-debug roda no
Node.js 18 ou mais recente mais novo que o nvm tiver, senão no `node` do seu `PATH`. Quando o
vscode-js-debug não consegue iniciar, ou nenhum Node.js recente o bastante é encontrado, Depurar avisa isso
em vez de parar sem dizer nada. **Instalar…** no cartão JavaScript
instala só o vscode-js-debug v1.117.0, uma versão testada com o Editora.

## Depurar em um navegador

**Depurar: Depurar no navegador…** (`debug.browser`, em **Executar ▸ Iniciar e anexar**)
abre uma página web no Chrome, no Edge ou em outro navegador Chromium (Chromium, Brave,
Vivaldi) com o vscode-js-debug, ou no Firefox com o vscode-firefox-debug, como o VS
Code faz. Os pontos de interrupção nos scripts da
página a param, com as variáveis, a pilha de chamadas, a saída do console, a execução passo a passo e a
avaliação como para um programa Node.js, e, através dos source maps, um ponto de interrupção no
seu código-fonte TypeScript ou de framework também para. A lista oferece o arquivo HTML que está
no editor (*Esta página: …*), as páginas que você depurou antes, e **Outra
página…**, que pede uma URL, como o `localhost:5173` do seu servidor de desenvolvimento.

**Depurar: Iniciar / Continuar** (`debug.start`) em um arquivo HTML serve a pasta dele como a
[visualização em tempo real](/docs/html-live-preview) faz e abre a página no
navegador. Um arquivo HTML aceita pontos de interrupção nos scripts embutidos.

**Depurar: Anexar ao navegador…** (`debug.attachBrowser`, também em **Executar ▸ Iniciar
e anexar**), ou **Depurar: Anexar a um programa em execução…** em um arquivo HTML,
se anexa a um Chrome ou Edge iniciado com `--remote-debugging-port=9222`; ele
pede a porta. Com o Firefox escolhido, ele se anexa a um Firefox iniciado com
`-start-debugger-server 6000`, cujo `about:config` permite a depuração remota
(`devtools.debugger.remote-enabled` e `devtools.chrome.enabled` ativados,
`devtools.debugger.prompt-connection` desativado). Uma configuração `chrome`, `msedge` ou `firefox`
do [launch.json](/docs/debugging-sessions#launchjson-configurations)
inicia ou se anexa como faz no VS Code.

O navegador roda com um perfil próprio do Editora, mantido entre as sessões, então uma
página em que você fez login continua logada e o seu perfil do dia a dia fica intocado.
Parar fecha o navegador. **Depurar páginas web no**, no cartão JavaScript de
**Configurações → Depuração**, escolhe o navegador; **Automático** usa o navegador da
visualização HTML quando é um navegador Chromium, senão o primeiro entre Chrome, Edge,
Chromium, Brave e Vivaldi que estiver instalado, e o Firefox quando é o único.
Quando o navegador escolhido não é encontrado, outro é usado e a barra de status
avisa isso. O Safari não pode ser depurado dessa maneira.

O **Firefox** precisa do seu depurador, o vscode-firefox-debug (o adaptador do
*Debugger for Firefox* do VS Code), que roda no Node.js: o cartão **Firefox (vscode-firefox-debug)** de
**Configurações → Depuração** o encontra como definido ali, senão na instalação do próprio Editora,
senão na extensão do VS Code, e o **Instalar…** dele baixa a versão 2.15.0.
O Firefox também roda com um perfil próprio do Editora, mantido entre as sessões. Uma
instrução `debugger;` para no Firefox como no Chrome; os pontos de interrupção de exceção
dele são *Todas as exceções*, *Exceções não capturadas* e *Debugger
Statements*, o último ativado por padrão.

O navegador tem 30 segundos para iniciar; o `timeout` de uma configuração do launch.json
define outro limite. Quando o depurador desiste do navegador, ou o
navegador fecha enquanto inicia, a barra de status avisa isso e o console de depuração
mostra o erro do próprio depurador.
