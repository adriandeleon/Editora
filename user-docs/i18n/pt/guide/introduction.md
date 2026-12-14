---
title: Introdução
description: "O que é o Editora e como a documentação está organizada."
source: 58cd23009fde
---

O **Editora** é um editor de texto para programadores rápido, guiado pelo
teclado e multiplataforma. Cada ação é um comando registrado, acessível pelo
mapa de teclas que você escolher (Emacs, CUA, Sublime Text, VS Code ou IntelliJ
IDEA) ou por uma paleta de comandos com busca aproximada. É gratuito e de código
aberto, sob a Licença MIT.

Ele roda no macOS, no Windows e no Linux, traz seu próprio runtime Java nos
instaladores nativos e mantém tudo local: sem contas, sem telemetria, sem
chamadas de analytics.

O Editora é escrito com o Claude Code, sob salvaguardas que o build impõe
(verificação de nulos como erro de build, regras de arquitetura como testes, um
teste de regressão para cada correção): o [README](https://github.com/adriandeleon/Editora#how-its-built)
explica como, com os números.

![A janela do Editora: a barra de menus e a barra de ferramentas, duas abas Java com ChordFormat.java no editor, o painel Estrutura à direita listando os campos e métodos da classe, a barra de janelas de ferramentas na parte de baixo e a barra de status com o ramo, a posição do cursor, a linguagem, a indentação e a codificação](/screenshots/docs/main-window.png "A janela principal: o editor no meio, as janelas de ferramentas nas laterais e embaixo, a barra de status abaixo delas.")

## Comece por aqui

- **[Primeiros passos](/docs/getting-started)**: instale o Editora e aprenda as
  poucas teclas que o tornam rápido.
- **[Configuração](/docs/configuration)**: a pasta de configuração, `settings.json`,
  e como as preferências e o estado da sessão são armazenados.
- **[Mapas de teclas e atalhos](/docs/keymaps)**: troque de mapa de teclas ou
  reatribua qualquer coisa.

## Por área

Estas seguem os grupos da barra lateral.

Primeiros passos:

- **[Primeiros passos](/docs/getting-started)**, **[Mapas de teclas e
  atalhos](/docs/keymaps)** e **[Configuração](/docs/configuration)**,
  listados em *Comece por aqui* acima.

Edição:

- **[Edição](/docs/editing)**: múltiplos cursores, indentação automática,
  colchetes, comentários e as pequenas operações de texto.
- **[Trechos e modelos](/docs/snippets-templates)**: expanda código repetitivo e
  crie a estrutura de novos arquivos.
- **[Markdown, Mermaid e visualização](/docs/markdown)**: a visualização em
  tempo real, a barra de formatação, o Mermaid e a exportação para PDF.
- **[EditorConfig](/docs/editorconfig)**: respeite o `.editorconfig` de um projeto.
- **[Macros de teclado](/docs/macros)**: grave e reproduza edições.
- **[Histórico de desfazer](/docs/undo-history)**: volte a qualquer ponto de
  controle recente e recupere edições não salvas após uma falha.
- **[Diagramas como código](/docs/diagrams)**: visualização e exportação de DOT e PlantUML.
- **[Visualizações inteligentes de arquivos](/docs/previews)**: árvores de
  JSON/YAML/TOML/XML, documentação OpenAPI e arquivos de configuração decodificados.

Inteligência de código:

- **[Realce, autocompletar e ortografia](/docs/languages)**: gramáticas,
  linguagens suportadas e autocompletar.
- **[Servidores de linguagem (LSP)](/docs/lsp)**: definições, referências,
  diagnósticos e autocompletar.

Navegação:

- **[Navegação e pesquisa](/docs/navigation)**: seletores de salto, busca e
  pesquisa em todo o projeto.
- **[Navegação no código](/docs/code-navigation)**: ir para símbolo, espiar a
  definição, rolagem fixa e arquivos relacionados.

Execução e depuração:

- **[Executar programas](/docs/run-debug)**: execute arquivos, a classe principal
  de um projeto e configurações de execução salvas, localmente, em um host
  remoto ou em um contêiner.
- **[Depuração](/docs/debugging)**: pontos de interrupção, execução passo a
  passo, valores, inspeções e threads em todas as linguagens com um adaptador de
  depuração, de Java, Python e JavaScript a Go, Rust, C e C++, C#, Ruby, PHP,
  Dart, Lua, Elixir, Bash e PowerShell.
- **[Ferramentas de compilação](/docs/build-tools)**: Maven, npm, Cargo, Go e Gradle.
- **[Cliente HTTP](/docs/http-client)**: envie requisições a partir de arquivos `.http`.
- **[Implantações](/docs/deployments)**: mantenha um projeto aqui e execute-o ou
  depure-o em um host SSH.

Linguagens:

- O que é específico de uma linguagem (seu servidor de linguagem, como ela
  roda, como é depurada, seus frameworks de teste) fica em uma página própria,
  como [Java](/docs/java), [Python](/docs/python), [JavaScript &
  TypeScript](/docs/javascript-typescript), [Go](/docs/go) e
  [Rust](/docs/rust).
- **[HTML](/docs/html)**: edição de tags, links, verificações de marcação, o
  servidor de linguagem HTML e uma visualização em tempo real no seu navegador.
- **[CSS & JSON](/docs/html-css-json)**: os servidores de linguagem de CSS e JSON.
- **[Typst](/docs/typst)**: uma visualização em tempo real e exportação para arquivos `.typ`.

Controle de versão:

- **[Git](/docs/git)**: a integração com o Git embutida.
- **[Diff e merge](/docs/diff-merge)**: o visualizador de diferenças e o
  resolvedor de merge.
- **[GitHub](/docs/github)**: pull requests, revisões e logs de CI pela
  CLI `gh`.

Espaço de trabalho:

- **[Projetos, janelas e arquivos](/docs/workspace)**: espaços de trabalho,
  abas, grupos de editores, modos de foco e Histórico local.
- **[Mapa do projeto](/docs/project-map)**: o projeto como colunas de pastas,
  arquivos e símbolos, com cartões de código que você pode abrir lado a lado.
- **[Marcadores e notas](/docs/bookmarks-notes)**: marque linhas e anote o código.
- **[Arquivos remotos (SFTP)](/docs/remote)**: edite via SSH e execute Git,
  builds, servidores de linguagem e depuradores no host.
- **[Realce de TODO](/docs/todo)**: realce e liste padrões TODO/FIXME.

Ferramentas:

- **[Terminal](/docs/terminal)**: shells em uma janela de ferramentas, no tema do editor.
- **[Visualizador de logs do servidor](/docs/log-viewer)**: realce por severidade, acompanhamento e filtragem para arquivos `.log`.
- **[CSV & TSV](/docs/csv)**: colunas coloridas em arco-íris e uma grade editável para arquivos de dados.
- **[Impressão e exportação para PDF](/docs/print-pdf)**: imprima ou exporte um
  arquivo, uma seleção, uma visualização ou uma tabela, com pré-visualização de
  impressão e configurações de página.
- **[Arquivos criptografados](/docs/encrypted-files)**: abra e salve arquivos
  criptografados com GnuPG como texto, e assine e verifique.

Personalização:

- **[Temas e fontes](/docs/themes-fonts)**: aparência e zoom.
- **[Sincronização de configurações](/docs/settings-sync)**: os mesmos trechos,
  abreviações, modelos, dicionário e atalhos em todos os computadores.
- **[Ferramentas externas](/docs/external-tools)**: execute seus próprios comandos de CLI.

Integrações:

- **[Assistência de IA](/docs/ai)**: ações de IA e um agente de programação embutido.
- **[ADE](/docs/ade)** (alfa): uma janela para executar sessões de agente lado a
  lado, cada uma no seu próprio worktree.
- **[Servidor MCP](/docs/mcp)**: deixe um agente LLM observar e controlar o editor.
- **[Plugins](/docs/plugins)**: instale e escreva extensões.

Ajuda:

- **[Perguntas frequentes](/docs/faq)**, **[Solução de problemas](/docs/troubleshooting)**,
  **[Doctor](/docs/doctor)** (o relatório de saúde das ferramentas que o Editora usa) e
  **[Linha de comando](/docs/cli)**.

Sobre:

- **[Conformidade com a Pauta](/docs/pauta)**: a edição da Pauta, as diretrizes
  que a família de aplicativos do Editora segue, até que ponto o Editora as
  cumpre e cada regra que ele não cumpre como está escrita.

## Este guia dentro do Editora

**Ajuda ▸ Documentação** (`help.documentation`) abre este guia no seu
navegador a partir da cópia que acompanha o Editora: as mesmas páginas do site,
com suas imagens, a busca e a página de cada comando, para a versão que você
está usando, e sem conexão de rede. A página de um comando na
Paleta de comandos (a tecla de ajuda que o rodapé indica, no comando selecionado), os
links *Ajuda sobre* em Configurações e Conformidade com a Pauta também o abrem. Links para páginas que ele
não contém, como as notícias, vão para o site. **Ajuda ▸ Documentação
online** (`help.onlineDocumentation`) abre a cópia do site para a sua
versão. Um build que não traz nenhuma cópia, como um compilado a partir do código-fonte
sem o site ao lado, abre o site para as duas.

## Referência

- **[Comandos](/commands)**: todos os comandos, agrupados por área.
- **[Atalhos de teclado](/keybindings)**: o mapa de teclas Emacs padrão e os outros quatro.

O Editora é desenvolvido abertamente. O código-fonte, as issues e o changelog
ficam no [GitHub](https://github.com/adriandeleon/Editora).
