---
title: Plugins
description: "Instale plugins do registro, conserte um que não funciona e escreva os seus próprios para estender o Editora."
source: 0f1f04b1462d
---

O Editora pode ser estendido com **plugins**, que acrescentam comandos, atalhos de teclado,
janelas de ferramentas, itens no menu do editor e segmentos na barra de status. Consulte o
[catálogo de plugins](/plugins) para ver o que existe, ou escreva o seu.

> Os plugins estão em **Beta**: a API está estável o bastante para construir em cima dela, e um plugin continua
> funcionando de uma versão para outra, mas espere novos pontos de extensão a cada versão. Os plugins vêm
> **desligados por padrão** e rodam com acesso total (sem sandbox). Instale apenas plugins em que você confia.

## Instalação

1. Ative os plugins em **Configurações → Plugins** (ou **Exibir: alternar plugins**,
   `view.togglePlugins`). Os plugins ficam desligados no modo de interface simples.
2. **Explorar plugins…** (ou o comando `plugins.browse`) instala a partir do
   registro oficial; **Instalar de arquivo…** (`plugins.installFromDisk`)
   instala um `.zip` local. Os dois botões ficam acinzentados enquanto os plugins estão desligados. A
   lista de plugins abre na janela principal: a janela Configurações sai da frente quando
   ela aparece e volta na página Plugins quando ela fecha.
3. Leia a caixa de diálogo de consentimento (**Ativar** *plugin*?), que lista o que o plugin vai fazer
   (veja [O que a caixa de consentimento mostra](#what-the-consent-dialog-shows)), e
   escolha **Ativar**. Nada na sua pasta de plugins muda antes disso: se
   você cancelar, nada é instalado.
4. Reinicie o Editora para carregá-lo.

Você também pode copiar uma pasta de plugin para `plugins/<id>/` na sua pasta de configuração
por conta própria, clicar em **Recarregar plugins** e marcá-lo (passando pela mesma caixa de diálogo).

![As Configurações na página Plugins: Ativar plugins ligado, a seção Plugins instalados com Recarregar plugins e a pasta de plugins, os botões Explorar plugins e Instalar de arquivo, e a URL do registro](/screenshots/docs/settings-plugins.png "Configurações → Plugins com os plugins ligados e nenhum instalado ainda.")

A lista de exploração marca cada entrada do registro: **Instalar**, **Instalado**, **Atualização
disponível** (com a versão que você tem), **Versão mais nova instalada**,
**Requer a API de plugins** *N* (acinzentado, não instalável até o Editora ser atualizado) ou **Obsoleto**
com o motivo dado pelo registro. Antes de baixar, o Editora pergunta se deve
**Instalar**, **Atualizar** (versão antiga → nova), **Reinstalar** ou **Voltar** a uma versão anterior,
comparando versões no estilo semver: `1.10` é mais nova que `1.9`, `rc10` mais nova que
`rc2`, uma pré-versão é mais antiga que a sua versão final, e um `v` inicial e metadados `+build`
são ignorados. Uma entrada de um registro que não seja o embutido nomeia esse
registro na pergunta e, com **Exigir um registro assinado** desligado, a
pergunta diz quando o registro não está assinado pela chave confiável.

Os plugins instalados ficam na sua pasta de configuração, em `plugins/<id>/`, onde o
nome da pasta é o id do plugin, e o conjunto ativado é registrado em
`plugins.json`.

![A lista Explorar plugins sobre o editor: um campo de filtro e os plugins do registro, cada um com sua versão, Instalar, autor e descrição, como Example Plugin, Lorem Ipsum, Text Tools, Insert Tools, Scratchpad e Format Runner](/screenshots/docs/plugin-browse.png "Explorar plugins: os plugins do registro oficial.")

### Atualizar e remover

Uma atualização substitui a pasta do plugin, mas mantém `plugins/<id>/data/`, onde um
plugin guarda os seus próprios arquivos. Se você recusar uma atualização, a versão que você tinha
continua instalada, e ativada se estava.

Se um plugin diferente declarar o id de um que você já tem instalado, o Editora pergunta
**Substituir** *A* **por** *B*? antes: ele tomaria o lugar daquele plugin e dos
dados que ele salvou.

**Remover** em uma linha exclui o plugin dessa linha, depois de perguntar com o nome do
plugin e, quando ele tem dados salvos, avisar que os dados vão junto. O seu `plugin.json` é excluído
por último, então uma pasta que não pode ser excluída por inteiro continua listada e pode ser
removida de novo.

Pelo teclado, **Plugins: ativar plugin…**, **Plugins: desativar plugin…**
e **Plugins: remover plugin…** na paleta de comandos escolhem um plugin e fazem
o que a caixa de seleção e o **Remover** da linha dele fazem.

Exportar configuração deixa de fora os dados que os plugins salvaram, a menos que você marque
**Incluir os dados salvos pelos plugins** (isso só é perguntado quando algum plugin tem dados
salvos). A pasta de dados de um plugin pode guardar tokens, chaves ou anotações, então deixe isso desmarcado
em uma exportação que você vai compartilhar. As pastas de preparação do instalador nunca são
exportadas.

### Depois de uma atualização do Editora

Os plugins instalados continuam funcionando quando o Editora é atualizado: as pastas deles, as configurações e o seu consentimento ficam como
estavam. Um plugin só deixa de carregar se precisar de uma API de plugins mais nova do que a do seu Editora; a linha dele então diz
"needs plugin API N" (requer a API de plugins N), e atualizar o Editora o traz de volta.

### Quando as alterações valem

Os plugins são carregados uma vez, na inicialização, e toda janela de uma sessão roda os
plugins carregados no início, inclusive as janelas que você abre depois. Instalar,
atualizar, ativar, desativar ou remover um plugin vale a partir da próxima
inicialização. O jar de um plugin em execução fica aberto, então a atualização ou remoção dele é aplicada na
próxima inicialização, antes que qualquer coisa carregue.

As [linguagens e os servidores de linguagem](#languages-and-language-servers) de um plugin
são a exceção: eles acompanham na hora, em todas as janelas. Ativar ou instalar
o plugin dá aos arquivos abertos das extensões dele a sua linguagem e inicia o seu servidor quando
é preciso um; desativá-lo ou removê-lo os torna texto simples (ou a linguagem do próprio
Editora) de novo e para o seu servidor. Uma atualização que espera uma reinicialização mantém
as linguagens da versão em execução até lá.

Cada linha em **Plugins instalados** diz o que uma reinicialização vai mudar, com um
botão **Reiniciar agora** ao lado:

- **Reinicie para aplicar**: um plugin que você ligou ou desligou.
- **A versão** *N* **roda após reiniciar**: uma atualização esperando para substituir a
  versão em execução.
- **Removido quando o Editora reiniciar**: um plugin em execução que você removeu.
- **Mudou desde que você o ativou: marque-o para ver o que ele faz agora**: veja
  [Segurança](#security). Essa linha não tem Reiniciar agora; marque-a para concordar de novo.

### A página de Configurações

**Configurações → Plugins** tem três partes:

- O aviso de que os plugins rodam com acesso total, **Ativar plugins** e uma nota
  dizendo que as alterações valem depois de reiniciar.
- **Plugins instalados**: **Recarregar plugins**, a pasta de plugins e uma linha por
  plugin com a sua caixa de seleção, versão, id, **Remover**, qualquer reinicialização pendente e
  qualquer problema. Um plugin cujo `plugin.json` não pode ser lido aparece com o
  motivo (e a linha e a coluna onde a leitura parou, quando se sabe) e não pode
  ser marcado; o texto do próprio analisador aparece embaixo. Uma linguagem ou um servidor
  de linguagem do plugin que não pôde ser usado (uma gramática que não se consegue ler, um caminho
  fora da pasta dele, uma linguagem que outro plugin traz primeiro) também é citado sob a sua
  linha, e no registro de mensagens; as outras linguagens e contribuições dele continuam
  carregando. Sob um plugin que decora arquivos, **Mostrar decorações** desliga as suas
  cores, marcas e problemas (e liga de novo) sem desligar o
  plugin. As linhas ficam acinzentadas enquanto **Ativar plugins** está desligado.
- **Explorar e instalar**: **Explorar plugins…**, **Instalar de arquivo…**, a
  **URL do registro** e **Exigir um registro assinado**.

O resultado de uma exploração ou instalação iniciada aqui aparece sob os botões dela, e
também na barra de status. Os erros de instalação e de registro são frases no seu
idioma, em uma caixa de diálogo com o título **Plugins**; um plugin que não consegue iniciar, ou
cuja classe principal está faltando, é relatado no registro de mensagens e na sua linha.

## Segurança

Os plugins não rodam em sandbox: um plugin ativado roda com o mesmo acesso aos seus
arquivos e ao sistema que o próprio Editora. O que o Editora verifica é de onde um plugin
veio, e que você concordou com ele.

- **Registro assinado.** O `index.json` do registro é verificado com uma
  chave pública Ed25519 incluída no Editora. **Exigir um registro assinado**
  (Configurações → Plugins, ligado por padrão; **Plugins: Alternar exigência de assinatura**,
  `plugins.toggleRequireSignature`) bloqueia explorar e instalar a partir de um
  registro cuja assinatura está faltando ou não confere. Um `.zip` que você instala
  de um arquivo não é verificado. Um registro seu
  (`plugins.setRegistryUrl`) não pode ser assinado com essa chave, então usá-lo
  significa desligar essa exigência.
- **Checksum.** Um plugin baixado do registro precisa bater com o SHA-256
  listado no índice, e precisa ser o plugin e a versão que a sua entrada nomeia. O
  registro e os seus downloads são só HTTPS. O campo **URL do registro** e
  **Plugins: Definir URL do registro…** aceitam apenas um endereço `https://`: qualquer outra coisa
  é recusada (o campo fica vermelho) e o registro em uso continua. Um `.zip`
  instalado de um arquivo não tem checksum para conferir. A leitura do índice de um registro para
  depois de um minuto e a de um download depois de cinco minutos, então um servidor que
  trava não consegue travar a instalação; um arquivo compactado com mais de 128 MB é recusado, e um
  arquivo escolhido desse tamanho é recusado antes de ser lido.
- **Instalações preparadas.** Um arquivo compactado é extraído para uma pasta de preparação ao lado dos
  plugins, e nada em `plugins/` muda até você ter visto o que ele faz
  e escolhido **Ativar**. As pastas de preparação deixadas por uma falha são removidas na
  inicialização. Uma instalação sobre uma pasta de plugin que é um link para uma pasta em outro lugar
  (um plugin que você está desenvolvendo) é recusada.
- **Consentimento.** Antes de um plugin ser ativado, uma caixa de diálogo lista o que ele pode fazer. Cada
  plugin tem o seu próprio interruptor, e um plugin cujas capacidades não podem ser
  mostradas continua desativado.
- **O consentimento pertence à pasta.** O id de um plugin é o nome da pasta dele. Uma
  pasta cujo `plugin.json` declara outro id aparece com um erro ("renomeie
  a pasta para …") e nunca carrega, então uma segunda pasta não pode rodar sob o
  consentimento dado ao plugin cujo id ela copiou.
- **O consentimento pertence ao que mostraram a você.** O `plugins.json` guarda uma
  impressão digital do que foi exibido junto com cada consentimento: a classe principal, os nomes dos
  jars, cada comando, cada atalho e cada linguagem e servidor de linguagem (o seu
  comando e as suas linguagens), mas não o nome nem a versão. Um plugin
  cuja exibição difere daquilo com que você concordou (uma atualização que acrescenta código, um
  comando, um atalho, uma linguagem ou um servidor) não carrega; a linha dele diz **Mudou desde que você
  o ativou**, e marcá-lo mostra a nova exibição. Uma versão que só muda o seu
  número de versão mantém o seu consentimento. As entradas de plugins cuja pasta sumiu são
  descartadas na inicialização, então um consentimento antigo não pode habilitar o que aparecer com esse
  nome mais tarde.
- **Agentes.** Os clientes MCP não podem ligar plugins, mudar a exigência de registro
  assinado, definir o registro nem instalar ou remover plugins; veja
  [Servidor MCP](/docs/mcp#security).

Uma assinatura válida diz quem publicou o registro. Ela não torna um
plugin seguro.

### O que a caixa de consentimento mostra

A caixa de diálogo lista:

- se o plugin roda código executável: a sua **classe principal** e **todos os jars**
  que ele carrega;
- cada **comando externo**, com o seu título, os seus argumentos exatos (nunca
  encurtados) e a pasta em que roda;
- cada **atalho** que ele associa, na notação do seu mapa de teclas, com o comando que ele
  substitui ou o atalho que ele remove, inclusive atalhos para outros mapas de teclas e
  os que valem para todo mapa de teclas sem atalhos próprios. Um atalho que
  esconde um grupo de atalhos de várias teclas (como `C-c C-h` escondendo `C-c C-h p`)
  ou que nunca pode disparar porque um atalho mais curto roda primeiro (como
  `C-c C-e` quando `C-c` é Copiar) avisa isso;
- cada **servidor de linguagem**, com a sua linha de comando exata e as linguagens que ele
  atende: um servidor é um programa, iniciado quando você abre um arquivo de uma das suas linguagens;
- cada **linguagem**, com as suas extensões, nomes de arquivo e arquivo de gramática. Uma gramática
  é dado, não código;
- se ele acrescenta trechos ou modelos de arquivo.

O texto do manifesto é escapado (quebras de linha, tabulações, caracteres de controle e
bidirecionais são mostrados, não obedecidos), nomes e títulos são
encurtados quando longos, a
lista rola dentro de uma caixa de altura fixa, e **Cancelar** é o botão padrão.

![A caixa de diálogo Ativar Word Count 1.2.0?: Este plugin vai executar comandos externos, com o título do comando e os argumentos exatos, remapear atalhos de teclado, C-c w para o comando do plugin no lugar de Exibir: Alternar caracteres ocultos, e acrescentar trechos; uma nota de que os plugins rodam com acesso total, e Cancelar, o padrão, e Ativar](/screenshots/docs/plugin-consent.png "A caixa de consentimento de um plugin com um comando, um atalho e trechos.")

## O que um plugin pode fazer

Um plugin pode:

- **Registrar comandos** (eles aparecem na paleta, com os atalhos associados a
  eles) e **associar teclas** a eles.
- **Acrescentar uma janela de ferramentas** (esquerda / direita / inferior) com interface própria. O comando que a alterna
  se chama **Janela de ferramenta:** seguido do título da janela.
- **Acrescentar itens ao menu de clique direito do editor**, em um grupo próprio do menu, e
  **segmentos na barra de status**, que podem ser alcançados pelo teclado e nomeiam o seu
  plugin na dica.
- **Trazer trechos e modelos de arquivo** que se juntam aos conjuntos embutidos. A
  entrada de um plugin substitui uma incluída com o mesmo nome ou id, e a sua própria
  substitui as duas.
- **Executar ferramentas externas** (formatadores, executores de tarefas) por um subprocesso. O que um
  comando declarado imprime aparece na barra de status e no registro de mensagens.
- **Trazer uma linguagem**: uma gramática TextMate com as suas extensões, marcadores de comentário
  e indentação, e um servidor de linguagem para ela, como você pode fazer com
  [as suas próprias linguagens](/docs/languages#languages-of-your-own) e
  [servidores](/docs/lsp#language-servers-of-your-own). Veja
  [Linguagens e servidores de linguagem](#languages-and-language-servers).
- **Decorar arquivos** enquanto você digita: colorir palavras como palavras-chave, tipos ou strings,
  tingir um trecho com uma cor do tema, relatar problemas (sublinhados, na
  barra de rolagem e em **Problemas**, com o nome do plugin como origem), acrescentar
  notas na linha e pôr marcas clicáveis na margem. Elas acompanham
  o texto conforme você edita e são calculadas fora do caminho da sua digitação. As cores de um
  servidor de linguagem ganham das de um plugin quando os dois colorem a mesma palavra. Um
  plugin cujas decorações levam mais de dez segundos é citado na barra de status,
  e não é consultado de novo até terminar.

Os comandos e as janelas de ferramentas de um plugin ficam sempre no seu próprio namespace: os ids deles
são `plugin.<id>.<name>`, então um plugin não pode substituir um comando embutido nem o
de outro plugin. Um comando registrado sem título mostra o nome do plugin.
Um comando, item de menu ou segmento de status que falha é relatado com o nome do
plugin.

Os seus próprios atalhos de teclado sempre ganham dos de um plugin. Um atalho que um plugin tira de
outro comando é citado na barra de status quando o plugin carrega.

## Escrever um plugin

Um plugin é uma pasta com um manifesto `plugin.json` e, opcionalmente, um jar Java
e as pastas `snippets/` / `templates/`. Os plugins mais simples são puramente
**declarativos** (comandos que executam um comando de shell, atalhos de teclado, pastas de recursos);
os mais completos implementam a interface `Plugin` sobre a API exportada
`com.editora.plugin`.

O `id` do manifesto, se informado, precisa ser o nome da pasta: letras ASCII,
dígitos, `-`, `_` e `.`, começando com uma letra ou um dígito, sem terminar em ponto,
e que não seja um nome de dispositivo do Windows como `con` ou `com1`. O seu `keymap` associa
atalhos em todos os mapas de teclas; `keymaps` dá os atalhos de um único mapa de teclas
(`emacs`, `cua`, `vscode`, `intellij` ou `sublime`), usados **no lugar de**
`keymap` enquanto esse mapa de teclas está ativo:

```json
{
  "keymap": { "C-M-S-e": "insertStamp" },
  "keymaps": { "emacs": { "C-c C-x s": "insertStamp" } }
}
```

Um nome de comando simples (`insertStamp`) é um comando do próprio plugin; um id com pontos é
um comando embutido. Os atalhos significam coisas diferentes em cada mapa de teclas (`C-c` copia no CUA, mas
inicia um prefixo no Emacs), então um único mapa plano raramente serve para todos.

### Linguagens e servidores de linguagem

Um plugin traz linguagens com `"languages"` e servidores de linguagem com
`"languageServers"` no seu `plugin.json`, cada entrada escrita como em
[`languages.json`](/docs/languages#languages-of-your-own) e
[`language-servers.json`](/docs/lsp#language-servers-of-your-own). Nenhum código é
necessário:

```json
{
  "id": "gemtext",
  "name": "Gemtext",
  "version": "1.0.0",
  "languages": [
    {
      "id": "gemtext",
      "name": "Gemtext",
      "grammar": "grammars/gemtext.tmLanguage.json",
      "extensions": ["gmi", "gemini"],
      "indentation": "none"
    }
  ],
  "languageServers": [
    { "id": "gemini-ls", "command": ["bin/gemini-ls", "--stdio"], "languages": ["gemtext"] }
  ]
}
```

- Uma `grammar` é um caminho dentro da pasta do plugin. Um caminho absoluto, um `..`
  e um link que leva para fora da pasta são recusados.
- O `command` de um servidor é um programa no seu `PATH` (`"zls"`), um caminho para um
  (`"/usr/bin/zls"`) ou um que o plugin traz, como caminho relativo à pasta dele
  (`"bin/gemini-ls"`), que precisa ficar dentro dela.
- Um plugin acrescenta linguagens; ele não pode substituir as do Editora. A sua linguagem não pode tomar
  o id nem o escopo de gramática de uma das do Editora, nem uma extensão ou nome de arquivo que o
  Editora dá a outra linguagem, e o seu servidor não pode tomar uma linguagem que um dos
  servidores do Editora atende.
- As suas próprias entradas ganham: uma linguagem, extensão, nome de arquivo ou id de servidor seu
  substitui o do plugin. De dois plugins que trazem o mesmo id de linguagem,
  extensão, nome de arquivo ou servidor, fica com ele o primeiro pela ordem do id do plugin, e a linha do outro
  diz isso.
- Um escopo de gramática pertence a uma única linguagem: uma linguagem de plugin cuja gramática tem o
  escopo de uma das suas linguagens, ou da de um plugin anterior, fica de fora, e
  a linha dela diz isso.
- Versões mais antigas do Editora ignoram esses campos: um plugin assim carrega nelas sem as suas
  linguagens. Eles não precisam de um `apiVersion` mais novo.

O [`examples/gemtext-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/gemtext-plugin) do repositório
é um plugin com uma gramática e nada mais.

O `start` de um plugin Java roda na thread do JavaFX à medida que cada janela abre, então ele
precisa retornar rápido. O Editora mede o tempo: um que leve 250 ms ou mais é citado no
registro de mensagens, na sua linha das Configurações e no Doctor. Se o `start` lançar uma exceção, o que
ele tinha acrescentado (comandos, atalhos, janelas de ferramentas, itens de menu, segmentos de status) é
retirado e o seu `stop` é chamado. As chamadas da API de plugins pertencem à thread do
JavaFX: a partir de outra thread, uma escrita é repassada a ela e uma leitura lança uma exceção.

`activeEditor()` retorna o buffer que está ativo quando é chamado, e continua
nele: um formatador que termina em uma thread de trabalho escreve no arquivo em que
começou, nunca na aba que estiver na frente nesse momento. Depois que essa aba é
fechada, ela é lida como vazia e ignora escritas; peça de novo a aba atual.
`caretLine()` conta a partir do início do arquivo também em um buffer estreitado.

Comece pelo **[Example Plugin](https://github.com/adriandeleon/editora-plugins/tree/main/plugins/example)**,
que exercita todos os pontos de extensão. A cópia no repositório do Editora
([`examples/example-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/example-plugin))
associa Ctrl+Alt+Shift+E e Ctrl+Alt+Shift+Y, atalhos livres em todos os
mapas de teclas. Leia o guia completo de criação em
[`docs/plugins.md`](https://github.com/adriandeleon/Editora/blob/master/docs/plugins.md).

## Publicação

O registro oficial é
[adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins),
um `index.json` com curadoria, além do código-fonte de cada plugin e de um `.zip` para download
(verificado por sha-256 na instalação). Abra um pull request lá para acrescentar o seu. O
`id` e a `version` de cada entrada precisam bater com o `plugin.json` dentro do arquivo compactado.

Um plugin do registro cujo recurso passou a fazer parte do Editora é aposentado: uma cópia instalada
é removida na inicialização e o seu id nunca mais é listado, instalado nem carregado.
Aposentados até agora:

- o plugin GnuPG (`gpg-tools`), já que os
  [arquivos criptografados](/docs/encrypted-files) são embutidos; o caminho do gpg e o último
  destinatário dele são mantidos;
- o plugin Markdown TOC (`markdown-toc`), já que **Markdown: Inserir/atualizar
  índice** (`markdown.toc`) é embutido; ele não tinha nada a manter.

## Solução de problemas

### Um plugin não faz nada

Olhe primeiro a linha dele em **Configurações → Plugins**. Um plugin que não carregou
diz o motivo ali: o seu `plugin.json` não pôde ser lido, a sua classe principal não foi
encontrada, ele não conseguiu iniciar, ou ele mudou desde que você o ativou. Uma linha que diz
que uma reinicialização vai mudar algo significa que o plugin que você vê ainda não é o que
está rodando. A seção **Plugins** do Doctor (**Exibir: Doctor**) lista os
plugins que não conseguiram carregar ou iniciar, e um plugin que não consegue iniciar também é
citado no registro de mensagens.

### O atalho de um plugin não faz nada

Os seus próprios atalhos de teclado ganham dos de um plugin, então um atalho seu na mesma
combinação o encobre. Um plugin também pode dar atalhos para um único mapa de teclas (veja
[Escrever um plugin](#writing-a-plugin)), que não fazem nada em outro mapa de teclas.
Um atalho de várias teclas cuja primeira tecla executa um comando no seu mapa de teclas nunca dispara:
`C-c C-e` não faz nada em um mapa de teclas em que `C-c` é Copiar. A caixa de consentimento
e a barra de status avisam isso quando o plugin o associa. O comando continua na
paleta de qualquer forma.

### Se um plugin quebrar a inicialização

Inicie o Editora com [`--disable-plugins`](/docs/cli#flags) para não carregar nenhum plugin naquela
sessão; nada é salvo, e Configurações → Plugins e o Doctor dizem que a opção está
ligada. Depois desligue o plugin ou remova-o e reinicie. **Reiniciar agora** a partir
dessa sessão inicia o Editora sem a opção.

A seção **Plugins** do Doctor mostra quantos plugins rodam e quantos estão
instalados, e tem uma linha para cada plugin que não conseguiu carregar, não conseguiu iniciar
ou iniciou devagar, com um link para Configurações → Plugins.
