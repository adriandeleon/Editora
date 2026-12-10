---
title: Configuração
description: "A pasta de configuração, o settings.json, o estado da sessão e como exportá-los ou redefini-los."
source: 865b15f87257
---

O Editora guarda as preferências e o estado da sessão em uma pasta de
configuração. A maioria das configurações tem uma interface na janela
Configurações; tudo o que está por baixo é texto simples que você pode editar à
mão.

## A janela Configurações

Abra-a com **Exibir: Configurações** (`view.settings`: `Ctrl+,` nos mapas de
teclas CUA, Sublime e VS Code, `Ctrl+Alt+S` no IntelliJ, `⌘,` nos quatro no
macOS). A barra lateral agrupa as páginas, cada uma com um ícone antes do nome
(as páginas que têm um ícone em outro lugar do Editora, como Git ou Terminal,
usam o mesmo); uma página cujo recurso ainda está em beta (IA, Agente de IA,
Ações de IA, Remoto, Sincronização, Servidor MCP, Plugins) traz uma etiqueta
**Beta** na barra lateral e ao lado do título, e o GitLab, que está em uma fase
ainda mais inicial, uma etiqueta **Alfa**. Todo
título de página tem um link **?** que abre a documentação dessa página para a
versão do Editora que você está usando. A janela cabe na sua largura mínima de
900 px em todos os idiomas.

![A janela Configurações na página Aparência: os botões de escopo Usuário e Projeto, um campo de pesquisa, uma barra lateral de páginas com ícones, e as configurações de idioma, fonte, tema e tema do editor da página acima de uma visualização ao vivo](/screenshots/docs/settings.png "A janela Configurações: as páginas na barra lateral, cada uma com seu ícone.")

- As alterações valem assim que você as faz. Não há botão OK nem Salvar, e o
  rodapé diz isso. Cada configuração também é um comando da paleta; veja
  [Configurações pela paleta](#settings-from-the-palette).
- Na primeira vez, a janela abre centralizada sobre a janela do editor. Depois
  disso, ela fica onde você a colocou pelo resto da sessão.
- Um campo de texto é aplicado quando você pressiona Enter, quando sai dele e
  quando fecha a janela.
- Um campo numérico aceita um número inteiro dentro do seu intervalo. Um número
  fora do intervalo, ou qualquer outro texto, fica no campo, marcado em
  vermelho, com uma dica que mostra o intervalo; a configuração mantém o valor
  até você corrigir o texto ou usar as setas.
- Outras entradas que não podem ser usadas, como uma lista de réguas, um padrão
  de TODO, um host ou porta do Remoto, um URL de registro de plugins ou um ramo
  de sincronização, também deixam o campo vermelho com o motivo e mantêm o que
  você digitou.
- As linhas que só importam enquanto uma chave está ligada ficam acinzentadas
  enquanto ela está desligada, com a nota (Ative “…” para alterar estas
  configurações.) Isso vale em todas as páginas. Uma chave desligada é
  desenhada de modo a aparecer em todos os temas, e uma desativada fica cinza.
- Os editores de listas (Trechos, Modelos, Abreviaturas, Ferramentas externas e
  sites do Remoto) também salvam cada alteração assim que você a faz; só Macros
  mantém Salvar e Reverter. Excluir uma entrada de uma lista pergunta antes
  (Excluir “…”?), com Cancelar como botão padrão.
- Toda lista em uma página (Abreviaturas, Ferramentas externas, Macros e seus
  passos, Modelos, Trechos, o dicionário pessoal, Pastas confiáveis, as listas
  da barra de ferramentas, sites do Remoto, renderizadores de tipos e o resto)
  tem um menu de clique direito com o que seus botões fazem com uma linha:
  Editar…, Renomear…, Mover para cima e Mover para baixo, Remover, Desativar ou
  Ativar, e Copiar quando a linha tem texto. A tecla Menu ou Shift+F10 o abre na
  linha selecionada. Os comandos **Lista** (*Lista: Abrir*, *Lista: Copiar*,
  *Lista: Mudar o nome…*, *Lista: Ativar ou desativar*, *Lista: Remover*,
  *Lista: Mover para cima*, *Lista: Mover para baixo*) fazem o mesmo pela paleta
  ou por uma tecla sua, trazendo antes a janela Configurações para a frente.
- Os botões e links da janela que executam ações também são comandos, como
  **Configurações: Redefinir tudo nos valores padrão…**, **Configurações:
  Restaurar uma cópia das configurações…**, **Configurações: Abrir a ajuda da
  página mostrada** e **Configurações: Ativar ou desativar Só modificadas**.
- A página Editor é agrupada em Exibição, Edição, Área de transferência,
  Indentação e Salvamento, seguidos de Desempenho, Logs, CSV, Pré-visualizações
  de arquivos e Exportação e impressão. Atualizações, Pastas confiáveis e
  [Mostrar registro da aplicação…](/docs/troubleshooting#seeing-errors-in-a-packaged-build)
  ficam na página Avançado.
- O **Idioma** na página Aparência define o idioma da interface:
  **Automático (sistema)**, que segue o idioma do sistema e recorre ao inglês,
  ou inglês, espanhol, francês, alemão, italiano, português, neerlandês,
  polonês, russo, chinês simplificado ou hindi. Todo
  menu, caixa de diálogo e mensagem está traduzido em cada um deles. O hindi usa
  uma fonte que vem com o Editora; o chinês é desenhado com a fonte chinesa do
  seu sistema.
- Algumas configurações só valem quando o Editora inicia: o **Idioma** na página
  Aparência, a fusão da barra de menus com a barra de título e ligar ou
  desligar os plugins. Depois que você altera uma delas, a linha diz que ela
  vale após reiniciar, e o rodapé diz "Reinicie o Editora para aplicar N
  alterações." com um botão **Reiniciar agora**. Reiniciar agora, ou
  **Aplicativo: Reiniciar** (`app.restart`) na paleta, sai da forma habitual,
  perguntando sobre arquivos não salvos, e inicia o Editora de novo; cancelar a
  saída cancela a reinicialização.

### Configurações pela paleta

Toda configuração pode ser alterada sem abrir a janela. A maioria das páginas
tem um comando que lista as configurações da página pelo nome, com seus
valores: escolha uma para alterná-la, escolher entre as opções ou digitar o
valor.

| Comando | Abrange |
| --- | --- |
| **Terminal: Alterar uma definição…** | O shell, o tema, o tamanho do texto, o cursor, as notificações da área de trabalho e o resto da página Terminal |
| **Depurar: Alterar uma definição…** | A página Depuração |
| **LSP: Alterar uma definição de linguagem…** | ShellCheck e shfmt, formatação de XML e HTML, ESLint e os formatadores, as ações ao salvar |
| **Build: Alterar uma definição…** | O comando de cada ferramenta de compilação, o JDK padrão do Maven, o Node.js, compilar antes de executar |
| **Criptografia: Alterar uma definição…** | A página Criptografia |
| **Sincronização de configurações: Alterar uma configuração…** | A página Sincronização |
| **Web: Alterar uma definição…** | Os scripts do cliente HTTP e o navegador que ele abre |
| **Editor: Alterar uma definição de PDF…** | A orientação, as margens e o tamanho da fonte do código nos PDFs exportados e impressos |

As configurações isoladas têm um comando próprio, entre eles **Exibir: Alternar
uma pré-visualização de arquivo…**, **Exibir: Alternar quebra de linha na
prosa**, **Exibir: Alternar a lâmpada de correções**, **Exibir: Alternar o contador
de problemas**, **GitHub: Definir o comando gh…**, **Remoto: Definir o mecanismo de
contêineres…**, **Ortografia: Definir o idioma padrão…**, **IA: Definir a
chave de API…** (digitada em um campo de pontos), **Agente de IA: Definir o
comando de um cliente…** e **Markdown Lint: Definir a gravidade de uma
regra…**.

Cada um salva o que a linha correspondente em Configurações salvaria, e uma
janela Configurações aberta mostra a alteração na hora. A pergunta antes de
colar várias linhas em um terminal não tem comando: ela protege você, então só
a sua linha a desliga.

### Configurações que você alterou

Uma linha cujo valor difere do padrão tem uma marca na borda inicial, e um
leitor de tela a lê como "Modificado". A barra lateral mostra, ao lado de cada
página, quantas das suas configurações diferem do padrão.

Uma linha modificada tem um link **Redefinir para o valor padrão** abaixo do texto,
e o mesmo item no menu de clique direito. Ele devolve as configurações dessa
linha aos padrões e deixa todas as outras linhas como estão. As chaves de API e
os limites do Histórico local nunca são marcados nem redefinidos linha a linha.
Uma linha redefinida por engano volta com
[Editar: Desfazer a última remoção](/docs/undo-history#undo-last-removal),
executado na janela do editor.

A opção **Modificadas** ao lado da caixa de pesquisa lista só as configurações
que diferem dos padrões; digitar `@modified` na pesquisa faz o mesmo. Uma linha
que você devolve ao padrão sai da lista.

Em uma janela de projeto, a opção **Editar configurações de Todos os projetos |
Este projeto: nome** no topo da janela escolhe de quem são as configurações que
as páginas editam; veja [Dentro de um projeto](#inside-a-project).

![A janela Configurações com Modificadas ligado: a página Editor mostra só as suas quatro configurações alteradas, Mostrar minimapa e Deslocamento fixo desligados, Quebrar linhas longas em código ligado e Tamanho da tabulação 2, cada uma com Redefinir para o valor padrão, e as categorias sem alterações acinzentadas na barra lateral](/screenshots/docs/settings-changed.png "Configurações filtradas pelos valores que você alterou.")

### Pesquisa

A caixa de pesquisa no topo da barra lateral encontra uma configuração pelo
título, pela descrição, pelos nomes do cartão e da página, pelas opções de uma
lista e por palavras-chave extras. Cada palavra que você digita precisa
aparecer, em qualquer ordem. As páginas sem correspondência ficam acinzentadas
na barra lateral, e as linhas cujo título ou descrição corresponde ficam
destacadas.

A página com a melhor correspondência abre. Uma correspondência no título de
uma linha conta mais do que uma na descrição ou nas palavras-chave, e uma
palavra inteira mais do que parte de uma; palavras que nomeiam uma página
(*keymaps*, *build tools*) abrem essa página. Algumas configurações também são
encontradas por outros nomes: *zoom* encontra o tamanho da fonte, *line endings*
e *crlf* a linha do EditorConfig (fim de linha), *encoding* o seu charset,
*hotkey* e *keybinding* os atalhos, *colour scheme* os temas, *soft wrap* as
linhas de quebra de linha, e *gutter* os números de linha. O nome de um comando
encontra a página Mapas de teclas e coloca suas palavras no filtro de
atalhos dela.

- `Ctrl+F` (`Cmd+F` no macOS) vai para a caixa de pesquisa de qualquer lugar da
  janela. Digitar uma letra ou um dígito enquanto a barra lateral tem o foco
  inicia uma pesquisa, e Down na caixa de pesquisa volta para a barra lateral.
- Escape limpa a pesquisa; um segundo Escape fecha a janela.
- `@modified` na caixa de pesquisa mostra só as configurações que você alterou;
  veja [Configurações que você alterou](#settings-you-changed).
- Um comando que abre Configurações em uma página, como **Trecho: Gerenciar…**
  ou **Sincronização de configurações: Configurar…**, limpa a pesquisa antes.
  Abrir a janela de novo mantém a última pesquisa, selecionada para que digitar
  a substitua.

## Pasta de configuração

A pasta é escolhida por esta ordem de precedência:

| Origem | Local |
| --- | --- |
| `--config-dir <path>` (CLI) | esse caminho |
| opção `--dev` | `~/.editora-dev/` |
| `EDITORA_CONFIG_DIR` (variável de ambiente) | esse caminho |
| padrão | `~/.editora/` |

`--dev` tem precedência sobre a variável, então uma execução de desenvolvimento
nunca usa sua pasta do dia a dia; para rodar uma instância de desenvolvimento em
outra pasta, indique-a com `--config-dir`.

`~` é a sua pasta pessoal; no Windows é `%USERPROFILE%`, então a pasta padrão é
`%USERPROFILE%\.editora`.

Use `--dev` para rodar uma instância de desenvolvimento que nunca toca nas suas
configurações nem na sua sessão do dia a dia. O caminho em uso aparece em
**Sobre o Editora**. Veja a [referência da linha de comando](/docs/cli) para
todas as opções.

### Dois editores na mesma pasta de configuração

Uma segunda execução normalmente vai para o editor que já está rodando na mesma
pasta de configuração, então uma pasta tem um processo. Iniciar outro com
[`--new-instance`](/docs/cli#one-editor-not-two) resulta em dois processos que
compartilham a pasta. Isso é seguro: cada um grava só o que alterou, então as
configurações, sessões, projetos, notas, marcadores, pontos de interrupção,
macros, o dicionário e o Histórico local dos dois são mantidos.

O segundo processo mostra um aviso único na barra de status. Uma alteração feita
em um processo só aparece no outro depois que este reinicia, e quando os dois
alteram a mesma configuração ou entrada, vale a que foi salva por último.
A [Sincronização de configurações](/docs/settings-sync) roda só no primeiro
processo.

## Arquivos

| Arquivo | Contém |
| --- | --- |
| `settings.json` | Preferências: fonte, tema, mapa de teclas, tamanho da tabulação, opções de exibição, salvamento automático, atalhos alterados. Nunca chaves de API de IA |
| `workspace-state.json` | Sessão da janela sem projeto: arquivos abertos, dobras, disposição dos painéis, geometria da janela e o [interpretador Python](/docs/python#the-python-interpreter) escolhido para arquivos avulsos |
| `windows/<id>.json` | Sessão de cada janela adicional sem projeto |
| `recent-files.json` | Lista de arquivos recentes |
| `search-history.json` | Suas consultas recentes de [Localizar em arquivos](/docs/navigation#find-in-files) |
| `agent-sessions.json` | Suas conversas recentes com o [Agente de IA](/docs/ai#ai-agent), para que você possa retomá-las. O título de cada uma vem do primeiro prompt |
| `projects.json` + `projects/<id>.json` | Índice de projetos e a sessão de cada projeto, incluindo o [interpretador Python](/docs/python#the-python-interpreter) escolhido para ele |
| `bookmarks.json` | Marcadores (por projeto) |
| `notes.json` | Notas pessoais (por projeto) |
| `reviews.json` | Discussões de [revisão de código](/docs/code-review) (por repositório) |
| `breakpoints.json` | Pontos de interrupção do depurador (por projeto) |
| `debug-adapters.json` | Seus próprios [adaptadores de depuração](/docs/debugging-adapters#debug-adapters-of-your-own), abertos por **Depurar: Editar os adaptadores de depuração** |
| `languages.json`, `grammars/*.json` | Suas próprias [linguagens](/docs/languages#languages-of-your-own) e as gramáticas TextMate delas, abertas por **Linguagens: Editar suas linguagens** |
| `language-servers.json` | Seus próprios [servidores de linguagem](/docs/lsp#language-servers-of-your-own), abertos por **LSP: Editar servidores de linguagem** |
| `connections.json` | Conexões SFTP salvas (sem segredos), com a informação de se cada host pode [executar comandos](/docs/remote) e seus comandos de ferramentas, e quais contêineres e distribuições WSL podem executar as ferramentas de um projeto |
| `plugins.json` + `plugins/<id>/` | Plugins ativados e as pastas deles |
| `dictionary.txt` | As palavras que você adicionou à verificação ortográfica |
| `macros.json` | Macros de teclado salvas (formato versão 2; um arquivo mais antigo é convertido ao ser lido, e seus atalhos são mantidos) |
| `abbreviations.json` | Suas abreviaturas |
| `trusted-folders.json` | Pastas em que você confiou: suas compilações, configurações de projeto, ferramentas JavaScript e scripts HTTP podem rodar, e os servidores de linguagem podem carregar suas compilações ([o que a confiança permite](/docs/trusted-folders)) |
| `snippets/<lang>.json`, `templates/*.json` | Seus trechos e modelos de arquivo |
| `themes/*.css`, `editor-themes/*.css` | Seus [próprios temas](/docs/themes-fonts) |
| `history/` | [Histórico local](/docs/local-history) |
| `http-history/` | As últimas respostas do [cliente HTTP](/docs/http-client) e o ambiente escolhido para cada arquivo `.http` |
| `keys/secrets.enc` + `keys/secrets.key` | Chaves de API de IA, criptografadas com AES-256-GCM, só onde nenhum chaveiro do sistema responde (veja [onde as chaves de API são guardadas](/docs/ai#where-api-keys-are-kept)). A exportação de configurações deixa a pasta de fora |
| `cache/` | Dados que o Editora baixa ou gera e pode gerar de novo: esquemas XML, o catálogo de arquétipos do Maven, scripts Kotlin compilados, o executor de scripts do cliente HTTP. A exportação de configurações deixa isso de fora |

Preferências, sessões e arquivos de listas são **JSON**. Se o `settings.json`
não existe, o Editora converte automaticamente um `settings.toml` existente.
Depois que o JSON substituto é gravado com segurança, o arquivo antigo é
renomeado para `settings.toml.migrated` e mantido, porque o arquivo JSON não
leva os comentários dele.

### Cópias de segurança

Estas pastas e arquivos guardam cópias que o Editora faz antes de substituir
algo. Elas só são criadas quando necessário.

| Caminho | Contém |
| --- | --- |
| `recovery/` | O texto das abas com alterações não salvas, para a [recuperação após falha](/docs/undo-history#crash-recovery). Removido conforme você salva ou fecha |
| `save-backups/` | O conteúdo anterior de um arquivo que está sendo sobrescrito no lugar, até esse salvamento terminar. Um que tenha sobrado de um salvamento interrompido é oferecido na próxima inicialização |
| `line-ending-originals/` | Os bytes originais dos últimos 30 arquivos cujos [fins de linha misturados](/docs/editorconfig#files-with-mixed-line-endings) um salvamento reescreveu |
| `sync/` | A cópia de trabalho da [Sincronização de configurações](/docs/settings-sync) (`sync/repo/`) e cópias dos arquivos que uma sincronização substituiu (`sync/backups/`) |
| `settings.json.before-reset-<date>.bak` | As preferências como estavam antes de **Restaurar padrões** ou **Restaurar de cópia…** |
| `backups/config.before-import-<date>.zip` | A configuração inteira como estava antes de **Importar configuração…**, com o histórico HTTP (nunca as chaves de API de IA), legível só por você |
| `<name>.v<n>.bak` | Um arquivo gravado por um Editora mais recente, posto de lado por um mais antigo (veja [Versionamento do esquema](#schema-versioning)) |
| `<name>.corrupt.bak` | Um arquivo de configuração que estava vazio, danificado ou não era UTF-8 válido quando foi lido |

Um arquivo de configuração que não pode ser lido nunca é substituído em
silêncio pelos padrões: o original é copiado para `<name>.corrupt.bak` e o
problema é informado na barra de status na inicialização.

### Dentro de um projeto

Estes arquivos ficam no próprio projeto, e não na sua pasta de configuração,
para que possam ser versionados e compartilhados:

| Arquivo | Contém |
| --- | --- |
| `.editora/settings.json` | Os valores próprios deste projeto para como seus arquivos são editados, seus comandos de compilação, os programas do depurador e os servidores de linguagem (a lista vem a seguir) |
| `.editora/run-configurations.json` | [Configurações de execução](/docs/run-debug) exportadas para a equipe |
| `.editora/debug-adapters.json` | Os [adaptadores de depuração](/docs/debugging-adapters#debug-adapters-of-your-own) próprios do projeto, usados depois que a pasta é de confiança |

O `.editora/settings.json` de um projeto só pode definir estes itens:

| Configuração | No arquivo |
| --- | --- |
| Estilo de indentação (detectar, espaços ou tabulações) e tamanho da tabulação (1 a 16) | `editor` → `indentStyle`, `tabSize` |
| Réguas, e réguas por linguagem (colunas de 1 a 1000) | `editor` → `rulers`, `languageRulers` |
| Quebrar linhas longas em código, e em Markdown e texto simples | `editor` → `wordWrap`, `wordWrapProse` |
| Remover espaços no fim das linhas ao salvar, e terminar os arquivos com uma nova linha ao salvar | `editor` → `trimTrailingWhitespace`, `insertFinalNewline` |
| Idioma da verificação ortográfica (`en_US`, `en_GB`, `es`, `es_MX` ou `fr`) | `editor` → `spellLanguage` |
| O comando que cada ferramenta de compilação executa (Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, Clojure, Leiningen, Babashka) | `buildCommands`, por ferramenta |
| O programa dos depuradores de Java, Python, JavaScript, Go, Rust, C#, Ruby e PHP, e o GDB | `debugTools`, por depurador |
| Qual servidor de linguagem executar para uma linguagem, e se deve executá-lo | `lspCommands`, `lspEnabled`, por servidor |
| As [opções do servidor Bash](/docs/shell#bash-server-options) | `bashIde` |
| As [opções do servidor HTML](/docs/html-language-server#settings--lsp--html) (com os nomes `html.*` do VS Code) | `html`, ou as chaves `html.…` com pontos do VS Code no nível superior |

```json
{
  "version": 2,
  "editor": { "tabSize": 2, "rulers": [100], "trimTrailingWhitespace": true },
  "buildCommands": { "maven": "./mvnw" },
  "lspEnabled": { "rust": false }
}
```

Aparência, mapa de teclas e fontes continuam pessoais, porque fazer checkout de
um repositório não deveria rearrumar o editor de outra pessoa. Remover espaços
no fim das linhas e a nova linha final só existem por projeto: por conta
própria, ficam a cargo do `.editorconfig`. Um valor fora do intervalo é ignorado
em vez de ajustado.

- **Confiança.** Os valores do projeto só valem depois que você confia na pasta
  (*Projeto: confiar nas configurações deste projeto*, `lsp.trustProjectSettings`,
  ou **Confiar na pasta…** em Configurações). Sem confiança, um projeto ainda
  pode desligar um servidor de linguagem, já que isso só faz rodar menos coisa,
  definir as opções do servidor Bash que não sejam os caminhos de programas e o
  servidor do explainshell, e definir as opções do servidor HTML, nenhuma das
  quais executa um programa.
- **O `.editorconfig` prevalece** onde diz alguma coisa: os valores do projeto
  tomam o lugar dos seus, e as regras do `.editorconfig` de um arquivo continuam
  vindo primeiro.
- **Em Configurações.** Em uma janela de projeto, o topo de Configurações diz
  **Editar configurações de Todos os projetos | Este projeto: nome**. *Este
  projeto* nomeia o projeto (o nome que o título da janela mostra, com a pasta
  na dica);
  a dica de *Todos os projetos* diz que ele é usado em todas as janelas, a menos
  que um projeto defina o seu. Enquanto **Este projeto** está escolhido, a barra
  fica colorida, a janela se chama *Configurações — Projeto: nome*, e a nota
  abaixo da barra nomeia o projeto e o `.editora/settings.json` para onde vão as
  alterações. Em **Todos os projetos**, cada linha edita as suas próprias
  configurações, e uma linha
  que o projeto define diz "Substituído por este projeto". Em **Este projeto**,
  só as linhas listadas acima podem ser alteradas; cada uma mostra o valor do
  projeto, ou o seu como ponto de partida, e uma alteração é gravada no arquivo
  do projeto, mantendo o resto dele. Uma linha que o projeto define diz
  "Definido para este projeto" e tem **Usar a minha definição**, que remove o
  valor do projeto. Enquanto a pasta não é de confiança, a barra diz isso e tem
  **Confiar na pasta…**, e as linhas dizem que o valor não é aplicado até a
  pasta ser de confiança.
- Um arquivo gravado por um Editora mais recente não é alterado pelas
  Configurações; edite-o como arquivo. O arquivo de um projeto remoto não é
  lido.

**Projeto: editar as configurações do projeto…** (`project.editSettings`) cria o
arquivo com um exemplo. Um arquivo TOML de projeto existente continua legível e
é convertido quando você abre **Editar as configurações do projeto**. Veja
[projetos](/docs/workspace#settings-a-project-can-commit).

## Preferências (settings.json)

Edite na janela Configurações, ou diretamente:

```json
{
  "fontFamily": "JetBrains Mono",
  "fontSize": 14,
  "theme": "Editora Dark",
  "tabSize": 4,
  "autoSave": "afterDelay"
}
```

`autoSave` aceita `off`, `afterDelay` ou `onFocusChange`. O zoom do texto é
guardado à parte como `fontZoom` (ajustado com `C-=` / `C--` / `C-0` ou
Ctrl+roda do mouse). Enquanto ele não está em 100%, a página Aparência diz isso,
com um link **Redefinir zoom**.

### Editar o settings.json à mão

O link **Caminho** na página Avançado abre o `settings.json` em uma aba do
editor. Salvá-lo ali o aplica na hora em todas as janelas, inclusive nas janelas
Configurações, e a barra de status diz "O settings.json salvo foi aplicado."
Um arquivo que não é JSON válido não aplica nada; corrija-o e salve de novo. As
alterações feitas com outro programa valem na próxima vez que o Editora
iniciar.

Abaixo do caminho, a página Avançado lista os valores que não são usados tal
como estão escritos:

- uma chave que não é uma configuração: é ignorada e removida no próximo
  salvamento;
- um valor do tipo errado: é usado o padrão;
- um valor que foi ajustado para caber, como um tamanho de fonte -5, usado como
  6.

### Contêineres

`containerEngine` é o comando que o Editora executa para um projeto cujas
[ferramentas rodam em um contêiner](/docs/remote#tools-in-a-container): em
branco (o padrão) significa `docker`; `podman` também funciona, assim como uma
linha de comando como `flatpak-spawn --host docker`. É o campo **Mecanismo de
contêineres** em Configurações → Remoto. `containerBindings` lembra o contêiner
que você escolheu para cada pasta de projeto com *Contêineres: Executar as
ferramentas deste projeto em um contêiner…*, do caminho da pasta ao nome do
contêiner; *Contêineres: Executar as ferramentas deste projeto aqui* remove a
entrada da pasta. Se um contêiner ou uma distribuição WSL pode executar as
ferramentas de um projeto fica guardado em `connections.json`, com as respostas
dos hosts.

### Ferramentas de JavaScript e TypeScript

`nodePath` é o Node.js que Executar, as configurações de execução, Depurar, os
scripts de pacote, os servidores de linguagem e os scripts HTTP usam. É o campo
**Node.js** no seu próprio cartão em **Configurações → Ferramentas de
compilação**, ao lado do npm. Em branco (o padrão) significa automático: a
versão do `.nvmrc` ou `.node-version` de um projeto quando o nvm a tem, senão o
`node` do PATH.

ESLint e formatação são as linhas de **ESLint e formatação** do cartão
TypeScript em **Configurações → LSP**. ESLint, Prettier e Biome só rodam em uma
pasta de confiança:

| Chave | Linha em Configurações | Padrão |
| --- | --- | --- |
| `eslintEnabled` | Verificar com o ESLint | `true` |
| `jsFormatter` | Formatador: `auto` (Automático), `prettier`, `biome` ou `server` (servidor TypeScript) | `auto` |
| `jsOrganizeImportsOnSave` | Organizar importações ao salvar | `false` |
| `eslintFixOnSave` | Aplicar correções do ESLint ao salvar | `false` |
| `jsFormatOnSave` | Formatar ao salvar | `false` |

**Automático** formata com o Prettier ou o Biome do próprio projeto, quando ele
tem um, senão com o servidor TypeScript. As três ações ao salvar rodam nessa
ordem depois de um salvamento feito por você, nunca depois do salvamento
automático. Quando elas alteram o arquivo, ele é salvo de novo, e as alterações
delas se desfazem como um único passo. Veja
[Servidores de linguagem](/docs/lsp).

### Python

As configurações de Python ficam no cartão **Python** em **Configurações →
LSP**. O cartão continua editável com os servidores de linguagem e a depuração
desligados, já que Executar e os testes também usam o interpretador:

| Chave | Linha em Configurações | Padrão |
| --- | --- | --- |
| `pythonDebugCommand` | Interpretador Python (padrão para Executar, Depurar e inteligência de código) | em branco (o primeiro Python no `PATH`) |
| `pythonFormatOnSave` | Formatar ao salvar (Ruff/Black) | `false` |

O interpretador é o recurso de reserva: ele é usado quando um projeto não tem
ambiente virtual (`.venv` ou `venv`) e nenhum foi escolhido para ele. Funciona
um caminho ou um nome simples como `python3.12`; um nome simples é procurado no
`PATH`, tanto para Executar e Depurar quanto para o Pyright. O botão
**Escolher…** do cartão executa **Python: Selecionar interpretador**
(`python.selectInterpreter`), que escolhe o interpretador para o projeto da
janela; essa escolha é guardada com a sessão do projeto, não no
`settings.json`. Veja
[O interpretador Python](/docs/python#the-python-interpreter).

**Formatar ao salvar (Ruff/Black)** formata um arquivo Python com o Ruff ou o
Black (primeiro os do próprio projeto) depois de um salvamento feito por você,
e o salva de novo quando isso o alterou. O salvamento automático não formata.

### Depuração de Java

As configurações do depurador de Java ficam no cartão **Java** em
**Configurações → Depuração**:

| Chave | Linha em Configurações | Padrão |
| --- | --- | --- |
| `debugHotCodeReplace` | Aplicar alterações de código a um programa Java em execução: `auto` (Ao salvar), `manual` (Só com “Depurar: Aplicar alterações de código”) ou `off` (Nunca) | `auto` |
| `debugStepFilters` | Entrar ignora as classes do JDK e os métodos sintéticos | `true` |
| `debugShowStatics` | Mostrar os campos estáticos em Variáveis | `true` |
| `debugShowToString` | Mostrar valores de toString() | `true` |
| `debugSuspendAllThreads` | Suspender todas as threads quando uma para | `false` |
| `debugExceptionTypes` | Pontos de interrupção de exceção: só estas classes (separadas por vírgulas) | em branco (todas as exceções) |

**Mostrar valores de toString()** mostra o que o `toString()` de cada objeto
retorna, o que executa código do seu programa a cada parada; desligado, os
objetos aparecem como `Type@id`. Vale a partir da próxima sessão de depuração.
Veja [Inspecionar valores](/docs/debugging-values#inspecting-values).

**Suspender todas as threads quando uma para** faz um ponto de interrupção, uma
exceção ou um passo parar todas as threads do programa, e Continuar retomar
todas; desligado, só a thread que o atingiu para. Vale a partir da próxima
sessão de depuração. Veja
[Threads em um programa Java](/docs/java#threads-in-a-java-program).

### Depuração de Python

O cartão **Python** em **Configurações → Depuração** tem:

| Chave | Linha em Configurações | Padrão |
| --- | --- | --- |
| `debugPythonSubprocesses` | Depurar subprocessos do Python | `true` |
| `debugPythonTemplates` | Pontos de interrupção em templates: `auto` (Automático), `on` (Django e Jinja) ou `off` (Desativado) | `auto` |

Ligado, um processo que um programa Python em depuração inicia
(`multiprocessing`, um subprocesso Python) também é depurado, em uma sessão
própria; desligado, ele roda sem o depurador. **Pontos de interrupção em
templates** faz um ponto de interrupção em um template Django ou Jinja parar na
sua linha; Automático o liga para um projeto que usa Django ou Jinja. Veja
[Depurar Python](/docs/python#debugging).

### Depuração de Go

As linhas **Goroutines de Go** em **Configurações → Depuração** escolhem quais
goroutines a visão Threads lista:

| Chave | Linha em Configurações | Padrão |
| --- | --- | --- |
| `debugGoHideRuntimeGoroutines` | Ocultar as goroutines do runtime | `true` |
| `debugGoPprofLabels` | Etiquetas pprof nos nomes (`*` para todas as etiquetas, ou chaves como `job, region`) | `*` |
| `debugGoGoroutineFilter` | Filtro de goroutines, na sintaxe do Delve (`-with label job=*`) | em branco (todas as goroutines) |

Veja [Goroutines](/docs/go#goroutines).

### Avaliar expressões

**Avaliar expressões** em **Configurações → Depuração** tem:

| Chave | Linha em Configurações | Padrão |
| --- | --- | --- |
| `debugEvaluationTimeLimit` | Tempo limite, em segundos (`0` é o de cada depurador) | `10` |

O GDB e o depurador do Python interrompem a chamada de uma expressão depois
desse tempo, e o programa continua pausado onde estava. Veja
[Tempo limite](/docs/debugging-values#time-limit).

### Réguas e guias de recuo

Estas são as linhas em **Configurações → Editor → Exibição**:

| Chave | Linha em Configurações | Padrão |
| --- | --- | --- |
| `showColumnRuler` | Mostrar réguas | `true` |
| `rulers` | Réguas, como `80, 120` (em branco para nenhuma) | `[80]` |
| `languageRulers` | Réguas por linguagem, como `java: 100; python: 79, 88` | nenhuma |
| `showIndentGuides` | Mostrar guias de recuo | `true` |

`languageRulers` associa uma linguagem às suas próprias colunas, usadas em vez
de `rulers` para os arquivos dessa linguagem; uma lista vazia significa que essa
linguagem não tem réguas. As colunas vão de 1 a 1000. Um `max_line_length` do
`.editorconfig` substitui a primeira régua (veja
[EditorConfig](/docs/editorconfig#rulers-and-max_line_length)). No modo de
arquivo grande, as guias de recuo ficam desligadas, diga o que disser a
configuração.

Os comandos da paleta que as definem, e como as réguas e as guias de recuo são
desenhadas, estão em
[Espaços em branco e a régua de coluna](/docs/editing#whitespace-and-the-column-ruler).

```json
{
  "rulers": [80, 120],
  "languageRulers": { "java": [100], "python": [79, 88], "markdown": [] },
  "showIndentGuides": true
}
```

### Quebra de linha

Duas linhas em **Configurações → Editor → Exibição**, uma para código e outra
para prosa (veja [Quebra de linha](/docs/editing#word-wrap)):

| Chave | Linha em Configurações | Padrão |
| --- | --- | --- |
| `wordWrap` | Quebrar linhas longas em código | `false` |
| `wordWrapProse` | Quebrar linhas longas em Markdown e texto simples | `true` |

*Exibir: Alternar quebra de linha* (`view.toggleWordWrap`) alterna aquela das
duas que governa o arquivo em primeiro plano.

## Versionamento do esquema

Cada arquivo de configuração estruturado traz um `schemaVersion`. O Editora
migra automaticamente os arquivos mais antigos ao lê-los. Um arquivo gravado por
um Editora **mais recente** do que o que você está usando é copiado para
`<name>.v<n>.bak` e os padrões são carregados, para que uma versão mais antiga
nunca destrua uma configuração mais nova. Quando você volta para a versão mais
recente, ela devolve essa cópia, desde que o arquivo deixado no lugar dela ainda
contenha só padrões.

## Exportar e redefinir

- **Exportar configuração…** (Configurações → Avançado, ou `config.export`)
  compacta a pasta de configuração ativa em um arquivo zip com data e hora na
  sua pasta pessoal. As cópias `.bak` e os plugins instalados são incluídos. O
  Histórico local fica de fora, porque guarda o texto dos seus arquivos e não
  configuração. Uma caixa de diálogo pergunta antes de exportar quando há algo
  sensível a deixar de fora:
  - As chaves de API de IA nunca são exportadas: nem o chaveiro do sistema nem a
    pasta criptografada `keys/` que as guarda onde não há chaveiro (veja
    [Onde as chaves de API são guardadas](/docs/ai#where-api-keys-are-kept)).
  - O histórico de respostas do cliente HTTP fica de fora, a menos que você
    marque **Incluir o histórico de respostas HTTP**: as respostas salvas
    guardam os corpos das respostas e os URLs completos das requisições, que
    podem conter tokens ou chaves.

  Uma senha ou um token no URL do repositório da
  [Sincronização de configurações](/docs/settings-sync) é sempre removido da
  exportação. Os arquivos de execução nunca são incluídos:
  servidores de linguagem e adaptadores de depuração baixados, o ShellCheck e o
  shfmt instalados, a CLI do Typst, os workspaces do `jdtls`, a pasta `sync/`,
  os arquivos de bloqueio, o arquivo do endpoint MCP com o seu token ativo e o
  log da sessão.
- **Restaurar padrões** (o rodapé da janela, ou Configurações → Avançado)
  pergunta antes, e **Cancelar** é o botão padrão. A caixa de diálogo lista o
  que é redefinido e o que é mantido, e nomeia a cópia de segurança que está
  prestes a gravar.
  - Redefinido: configurações de aparência, do editor e de idioma, a escolha do
    mapa de teclas (volta para o Emacs), comandos de ferramentas e servidores,
    opções de IA e de servidores de linguagem, ferramentas externas, padrões de
    TODO, a disposição da barra de ferramentas e os plugins (desligados).
  - Mantido: chaves de API de IA, a conexão da Sincronização, os sites do
    Remoto salvos, o zoom do texto, seus atalhos personalizados (guardados com o
    mapa de teclas em que você os criou; os atalhos de macros, ferramentas
    externas e configurações de execução vão junto para o mapa de teclas
    padrão), trechos, modelos, abreviaturas, macros e o dicionário pessoal. Um
    limite do Histórico local maior que o padrão também é mantido, para que uma
    redefinição nunca exclua revisões.

  Antes de qualquer redefinição, as preferências atuais são salvas ao lado do
  `settings.json` como `settings.json.before-reset-<date>.bak`, e a barra de
  status nomeia esse arquivo. Se a cópia não puder ser gravada, nada é
  redefinido.
- **Importar configuração…** (Configurações → Avançado, ou *Configuração:
  Importar de ZIP*, `config.import`) lê um zip feito por Exportar configuração.
  A caixa de diálogo dela lista as partes: preferências, o mapa de teclas e os
  atalhos, ferramentas externas, trechos, modelos de arquivo, abreviaturas, o
  dicionário pessoal, macros, seus temas, sites do Remoto, marcadores, notas e
  pontos de interrupção, e plugins. Cada parte diz se o zip a tem e o que ela
  substituiria, adicionaria e removeria aqui. Desmarque uma parte para manter a
  sua. Marcadores, notas e pontos de interrupção (eles nomeiam os arquivos pelos
  caminhos do outro computador) e plugins (eles executam código) começam
  desmarcados.
  - Uma parte que você importa substitui a sua por inteiro. Uma chave de API de
    IA em branco no zip mantém a chave que você tem, e um plugin cuja cópia no
    zip não tem `data/` mantém aqui os dados dele.
  - As configurações de segurança nunca são importadas: o suporte a plugins, o
    URL do registro de plugins e a verificação da assinatura dele, o suporte a
    MCP, as aprovações de edições e comandos dele e os comandos que você
    permitiu, e a conexão de IDE do Claude Code ficam como estão aqui, diga o
    que disser o zip. A caixa de diálogo diz isso abaixo de preferências.
  - Os plugins importados que estavam ligados no zip também ficam ligados aqui,
    mas nenhum deles roda até você concordar de novo com o que ele faz:
    Configurações → Plugins mostra cada um como *Mudou desde que você o ativou*,
    e marcá-lo mostra o que ele pode fazer. Atualizações ou remoções que
    aguardavam uma reinicialização no outro computador nunca são importadas.
  - Disposições de janelas, arquivos recentes, projetos, pastas de confiança e
    o Histórico local pertencem ao outro computador e nunca são importados; a
    caixa de diálogo diz quantos arquivos deixa de fora.
  - Antes de qualquer substituição, a sua configuração atual é copiada para
    `backups/` na pasta de configuração.
  - Preferências, atalhos, ferramentas externas, trechos, modelos, abreviaturas
    e o dicionário valem na hora em todas as janelas abertas.
    Macros, temas, sites do Remoto, marcadores e plugins valem após reiniciar, o
    que a última caixa de diálogo oferece com **Reiniciar agora**.
  - Um arquivo que não é zip, um zip sem `settings.json` no nível superior, uma
    entrada fora da pasta de configuração, um zip maior do que uma exportação
    seria, ou uma exportação de um Editora mais recente é recusado, e nada é
    importado.
- **Restaurar de cópia…** (Configurações → Avançado, ao lado de **Restaurar
  padrões**) lista essas cópias de segurança, da mais nova para a mais antiga,
  em um seletor (digite para filtrar, Enter para escolher, Esc para cancelar), e
  devolve a que você escolher. As
  configurações em vigor são salvas antes como uma nova cópia de segurança,
  então uma restauração pode ser desfeita do mesmo jeito.

## Mais

- Mapas de teclas e reatribuição: [Mapas de teclas e atalhos](/docs/keymaps).
- Temas, fontes e zoom: [Temas e fontes](/docs/themes-fonts).
- Trechos e modelos: [Trechos e modelos](/docs/snippets-templates).
- Os mesmos trechos, abreviaturas, modelos, dicionário e atalhos em todos os
  computadores: [Sincronização de configurações](/docs/settings-sync).

Os detalhes internos completos ficam no
[README](https://github.com/adriandeleon/Editora/blob/master/README.md).
