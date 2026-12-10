---
title: Navegação e pesquisa
description: "Seletores de salto, o localizador de arquivos, o alternador de abas, a busca no arquivo, a pesquisa em todo o projeto e o AceJump."
source: 5e3acdff0514
---

Esta página trata dos seletores com correspondência aproximada e dos comandos de
pesquisa que levam você a qualquer lugar sem o mouse.

Para se mover especificamente pelo *código* (símbolos, definições, o escopo em
que você está), veja [Navegação no código](/docs/code-navigation).

## Paleta de comandos

A **Paleta de comandos** (`palette.show`) lista todos os comandos pelo nome.
Digite algumas letras (a correspondência é aproximada, veja
[Como a correspondência funciona](/docs/navigation#how-matching-works)),
pressione Enter e o comando é executado.

| Mapa de teclas | Combinação |
| --- | --- |
| Emacs | `M-x` |
| CUA, Sublime, VS Code | `Ctrl`/`Cmd`+`Shift`+`P` (o VS Code também `F1`) |
| IntelliJ | `Ctrl`/`Cmd`+`Shift`+`A` |

Cada linha mostra o atalho atual do comando, e a descrição da linha destacada
aparece abaixo da lista. A **tecla de documentação** abre a documentação desse
comando no navegador: `C-h` no mapa de teclas do Emacs, e `F1` ou `Shift+F1` nos
mapas de teclas que já usam `Ctrl+H` ou `F1` para outra coisa. A linha de dicas
na parte de baixo nomeia a tecla que vale.

Um comando também é encontrado pela primeira palavra do seu id quando o título
não a contém, então "markdown table" encontra os comandos *Tabela: …* do
Markdown. Essas correspondências ficam abaixo de todas as correspondências em um
título.

Um comando que não pode ser executado agora continua na lista, esmaecido, com
uma explicação do que o habilitaria, em vez de sumir.

Um leitor de tela anuncia a linha selecionada conforme as setas a movem, com o
título e as teclas do comando, e o motivo quando o comando não pode ser
executado. Os outros seletores anunciam a linha selecionada da mesma forma.

A paleta também alcança todas as configurações. A maioria das páginas de
Configurações tem um comando que lista as configurações da página com seus
valores e altera a que você escolher, como **Terminal: Alterar uma definição…**
ou **Depurar: Alterar uma definição…**; veja
[A janela Configurações](/docs/configuration#the-settings-window).

![A paleta de comandos sobre um arquivo Java com fold digitado: Exibir: Recolher, Recolher tudo, Alternar recolhimento e Recolher nível 1 a 5, cada um com sua combinação, a descrição da linha destacada abaixo e uma linha de dicas nomeando as teclas](/screenshots/docs/command-palette.png "A paleta depois de digitar fold: todos os comandos correspondentes, a tecla de cada um e o que faz o destacado.")

## Pesquisar em todos os lugares

**Pesquisar em todos os lugares** (`search.everywhere`) é um único seletor sobre
**comandos, arquivos do projeto e símbolos**, para que você possa digitar o
*nome* da coisa em vez de primeiro decidir em qual dos cinco seletores do
Editora, cada um com a sua combinação, ela está.

![Pesquisar em todos os lugares aberto sobre um arquivo Java com a consulta theme, listando os arquivos do projeto correspondentes e depois os símbolos correspondentes, cada um com seu caminho](/screenshots/features/search-everywhere.png "Pesquisar em todos os lugares: arquivos e símbolos a partir de uma única consulta.")

Com um servidor de linguagem Java rodando, os símbolos incluem as classes do JDK
e das suas dependências (`List`, `Assertions`), listadas depois das do próprio
projeto e abertas como código-fonte de biblioteca somente leitura.

Um símbolo no início restringe a pesquisa a uma única fonte quando você já sabe
qual é:

| Prefixo | Pesquisa |
| --- | --- |
| (nenhum) | comandos, arquivos e símbolos juntos |
| `>` | só comandos |
| `#` | só arquivos |
| `@` | só símbolos |

São os símbolos do VS Code, escolhidos porque a memória muscular para eles já
existe.

**Ir para arquivo…** (`nav.gotoFile`: Ctrl+P nos mapas de teclas do VS Code e
do Sublime, Ctrl+Shift+N no do IntelliJ, ⌘P e ⌘⇧O no macOS) o abre com `#` já
digitado, então o nome que você digita em seguida encontra um arquivo do projeto
onde quer que ele esteja. Em uma janela sem projeto, ele abre Localizar arquivo
(`file.find`). As fontes vêm primeiro: a saída da compilação (arquivos `.class`,
e arquivos em pastas como `target/` e `build/`) é listada depois de todos os
arquivos-fonte que correspondem.

Enquanto o primeiro índice de um projeto ainda está sendo criado, o seletor diz
**Indexando o projeto…** em vez de **Nada encontrado**, e um Enter pressionado
nesse momento abre o primeiro arquivo assim que o índice fica pronto.

Os resultados ficam **agrupados por fonte**, em vez de intercalados pela
pontuação bruta. As fontes diferem em tamanho por ordens de grandeza (dezenas de
milhares de símbolos, milhares de arquivos, algumas centenas de comandos), então
uma mistura simples encheria a lista com a fonte maior e empurraria as outras
duas para fora. Cada
fonte tem uma cota garantida (8 linhas, 24 no total), os grupos competem pelo
seu *melhor* resultado e não pelo volume, e o limite total corta a cauda de um
grupo em vez de descartar uma fonte inteira.

**Uma consulta de fonte única não tem limite.** Quando um símbolo restringe o
seletor a uma fonte, ou quando a consulta está vazia (o que lista comandos), não
há uma fonte menor para uma grande sufocar, então você recebe a lista inteira:
uma pesquisa com `>` lista tantos comandos quanto a paleta de comandos.

Uma **consulta vazia lista todos os comandos** e não toca em nenhum outro
conjunto, então abri-lo dá uma lista navegável em vez de uma caixa vazia. Um
símbolo sozinho é um *escopo*, e não uma consulta vazia: ele nomeia o que vai
pesquisar e não percorre nada.

Uma seleção de uma linha preenche a consulta, da mesma forma que a barra de
busca e Localizar em arquivos.

Os **resultados de arquivos** vêm da mesma lista de arquivos do projeto que a
pesquisa do [Mapa do projeto](/docs/project-map#searching-the-map) e o
[filtro da árvore do projeto](/docs/workspace#projects), mantida atualizada
enquanto você trabalha, e são ordenados da mesma forma: primeiro o nome como
você o digitou, depois o código-fonte do próprio projeto, depois o código
incorporado de terceiros, depois os testes. Assim, os três encontram o mesmo
arquivo primeiro. Os projetos são pesquisados até 200.000 arquivos e 64 níveis
de profundidade, e um caminho como
`core/v1/types.go` restringe um nome comum.

**Mostrar no mapa** seleciona o arquivo destacado, ou o arquivo de um símbolo,
no [Mapa do projeto](/docs/project-map), abrindo a janela do mapa se
necessário.
A tecla é `Alt-Enter` quando o mapa de teclas a deixa livre, senão `Shift-Enter`
ou `Alt-M`; a linha de dicas a nomeia.

A metade dos símbolos se apoia no próprio
[índice de símbolos do projeto](/docs/code-navigation#go-to-symbol-in-project)
do Editora, então funciona sem nenhum servidor de linguagem instalado.

Em um [projeto remoto](/docs/remote) cujo host
[pode executar comandos](/docs/remote#allowing-a-host-to-run-commands), o host
lista os arquivos do projeto em um único comando, então os arquivos são
oferecidos sem percorrer a pasta pela rede. Não há símbolos para um projeto
remoto: encontrá-los exigiria ler cada arquivo-fonte pela conexão.

### Comandos que você ainda não pode executar

Um comando cujo recurso está desligado é **listado, acinzentado, com uma
explicação que nomeia a configuração que o habilitaria**, do mesmo jeito que a
[paleta de comandos](/docs/navigation#command-palette) o trata, para que você
saiba que o comando existe. As linhas acinzentadas ficam depois de tudo o que
você pode executar, e tanto o cursor quanto o mouse passam por cima delas.

A **descrição** da linha destacada aparece abaixo da lista, e a tecla de
documentação (**`C-h`** no mapa de teclas do Emacs) abre a documentação desse
comando no navegador. As duas coisas são iguais às da paleta. A linha de dicas
na parte de baixo as nomeia, junto com `C-n`/`C-p`.

### Como abrir

| Mapa de teclas | Combinação |
| --- | --- |
| Emacs | `M-S-x` |
| CUA, Sublime, VS Code, IntelliJ | `Ctrl`/`Cmd`+`Shift`+`E` |

`M-S-x` foi escolhido porque fica ao lado de `M-x`.

Ele também pode **assumir o atalho da paleta de comandos**: ligue *O atalho da
paleta abre Pesquisar em todos os lugares* em **Configurações → Interface →
Seletores**, ou execute `view.togglePaletteSearchEverywhere`. Vem desligado por
padrão, porque o seletor que uma combinação abre é memória muscular e uma nova
versão não deveria mudar isso por você. Nada se perde ao trocar: uma consulta
vazia lista todos os comandos exatamente como a paleta, e digitar também alcança
os arquivos e símbolos do projeto. Pesquisar em todos os lugares mantém a sua própria
combinação de qualquer forma.

## Como a correspondência funciona

Todo seletor dá uma pontuação ao que você digitou, em vez de só testar se
correspondeu, e põe em negrito os caracteres responsáveis pela correspondência.

- **Continuidade, limites e maiúsculas.** Um caractere ganha um bônus quando cai
  em um limite de palavra (o início, depois de um separador, uma corcova de
  camelCase, uma passagem de letra para dígito) ou quando continua uma
  sequência. Correspondências espalhadas são penalizadas. Assim, um prefixo
  exato vence uma sigla, que vence uma subsequência dispersa.
- **O melhor alinhamento, não o primeiro.** A correspondência é calculada por
  programação dinâmica, e não de forma gulosa da esquerda para a direita, então
  `mc` corresponde às duas corcovas de `MainController`, e não ao primeiro `c`
  que aparecer.
- **Vários termos, em qualquer ordem.** Os espaços dividem a consulta em termos
  que precisam todos corresponder, em qualquer ordem, então `toggle git`
  encontra *Git: Alternar anotações de blame*.
- **Os caminhos conhecem o nome do arquivo.** O filtro da árvore do projeto, os
  arquivos de Pesquisar em todos os lugares e a pesquisa do Mapa do projeto
  correspondem ao nome de um arquivo, e uma consulta com uma `/` corresponde ao
  caminho relativo, então `core/v1/types.go` ou `cmd/kube-scheduler` pode nomear
  uma pasta tanto quanto um arquivo.

As listas agrupadas e estruturais (ações de compilação, ramos, a árvore
Estrutura) usam o mesmo mecanismo de correspondência, mas mantêm a sua própria
ordem, porque uma árvore que se reordena sob um filtro é mais difícil de ler.

## Seletores de salto

Cada um destes abre um seletor na própria janela com uma legenda das suas teclas
no rodapé. Digite para filtrar; Enter abre.

| Ir para | Comando | Tecla no Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Arquivos recentes | `recent.jump` | `C-x C-r` | VS Code: Ctrl+R; IntelliJ: Ctrl+E |
| Símbolos / estrutura do arquivo | `structure.jump` | `M-g i` | Sublime Text: Ctrl+R; VS Code: Ctrl+Shift+O; IntelliJ: Ctrl+F12 |
| Abas abertas | `buffer.jump` | `C-x b` | — |
| Janelas de ferramentas | `tool.jump` | `M-g t` | — |
| Marcadores (entre arquivos) | `bookmarks.jump` | `M-g b` | — |
| Notas (entre arquivos) | `notes.jump` | `M-g n` | — |
| Títulos Markdown, em todo o projeto ([mais](/docs/markdown#completion-and-navigation)) | `project.gotoMarkdownHeading` | (paleta) | — |

A coluna **Tecla no Emacs** é o mapa de teclas padrão do Emacs; **Outros mapas
de teclas** dá as combinações que os mapas de teclas CUA, Sublime Text, VS Code e
IntelliJ IDEA atribuem (— onde nenhum atribui). No macOS eles usam em geral ⌘ no
lugar de Ctrl; a [referência de atalhos](/keybindings) lista todos os mapas de
teclas.

Os seletores compartilham o estilo e as marcas de arquivo modificado, então um
buffer não salvo mostra o mesmo ponto que você vê na aba dele. Um seletor sem
nada para listar diz isso ("Nenhum marcador neste projeto"), e mostra "Nenhuma
ocorrência" quando o que você digitou não corresponde a nada.

## O localizador de arquivos

`C-x C-f` abre um localizador de caminhos no estilo do `find-file` do Emacs, com
autocompletar por prefixo. Digite e pressione Tab para completar, Enter para
entrar em uma pasta ou abrir (ou criar) um arquivo. Há um localizador de pastas
equivalente para escolher um diretório.

**`C-d` abre uma pasta como projeto**, o mesmo que
[*Projeto: Abrir pasta…*](/docs/workspace) (`project.open`), e fecha o
localizador.
A pasta que ele abre é:

- a pasta destacada, quando você a escolheu: digitou o nome dela ou moveu o
  destaque para ela;
- a pasta sendo listada, quando o campo termina em um separador de caminho e
  você não moveu o destaque (a primeira linha é só a primeira entrada da pasta,
  não uma escolha);
- em uma linha de arquivo, a pasta em que esse arquivo está.

A legenda de teclas o mostra como "C-d abrir como projeto". Ele só é oferecido
quando os projetos estão ligados (Configurações → Espaço de trabalho), não no
seletor *Projeto: Abrir pasta…* (cujo Enter já escolhe uma pasta) e não no mapa
de teclas IntelliJ para macOS, em que `C-d` inicia a depuração.

**Salvar como pelo teclado** (`file.saveAs`: `C-x C-w` no mapa de teclas do
Emacs, `Ctrl+Shift+S`, ou `Cmd+Shift+S` no macOS, nos outros)
usa o mesmo cartão. Ele começa pelo caminho atual do arquivo com o nome
selecionado, então digitar um nome novo o substitui. A pasta em que você está
digitando é listada, e Tab completa nomes de pastas e arquivos. Enter em uma
pasta entra nela e mantém o nome do arquivo, então um segundo Enter salva ali.
Fora isso, Enter salva exatamente com o que você digitou: a primeira linha está
só destacada, então digitar `notes` ao lado de `notes.txt` salva `notes`. Mova o
destaque para uma linha com as setas para escolher esse arquivo ou pasta. Um
nome relativo é salvo ao lado do arquivo atual, e `~` é a sua pasta pessoal.

## O alternador de abas

`C-x C-b` (`switcher.show`) abre um alternador no estilo do IntelliJ sobre os
arquivos abertos, listados na ordem das abas com a aba atual pré-selecionada.
`C-n` / `C-p` ou as setas percorrem a lista, soltar Ctrl ou pressionar Enter
troca de aba, e `C-g` ou Esc cancela. A combinação é a do mapa de teclas do
Emacs; os outros mapas de teclas deixam o comando sem tecla, então execute-o
pela paleta ou atribua uma tecla em Configurações → Mapas de teclas.

**Buffer: Próximo** (`buffer.next`) e **Buffer: Anterior** (`buffer.previous`)
vão para a aba depois ou antes da selecionada, voltando ao início nas pontas.
Os dois ficam no menu **Janela** e não têm tecla até você dar uma a eles.

## Localizar no arquivo atual

`C-s` / `C-r` abrem a barra Localizar/Substituir no topo do editor. Ela pesquisa
enquanto você digita (incremental), destaca todas as ocorrências e mostra uma
contagem "{n} de {total}". Repetir `C-s` / `C-r` passa para a ocorrência
seguinte ou anterior, assim como Enter e Shift+Enter no campo de busca; `C-g`
fecha a barra. As opções de maiúsculas, regex e palavra inteira ficam na barra,
junto com **`AB`** (preservar maiúsculas) e **`Sel`** (localizar na seleção); um
botão de limpar (`✕`) esvazia um campo com um clique.

**Preservar maiúsculas e minúsculas** ajusta as maiúsculas de cada substituição conforme o
texto que ela substitui, então substituir `foo` por `bar` reescreve `FOO` como
`BAR` e `Foo` como `Bar`, em vez de deixar tudo em minúsculas. `snake_case` e
`kebab-case` são ajustados por segmento. **Localizar na seleção** é ativado
automaticamente quando você abre a barra com uma seleção de *várias linhas*,
limitando a ela tanto a pesquisa quanto Substituir tudo e acompanhando a região
enquanto você edita; uma seleção de uma linha preenche a consulta em vez disso.

Substituir entende **grupos de captura de regex**: pesquise `(\w+)_(\w+)` e
substitua por `$2-$1`. No modo regex, `\n` e `\t` na substituição inserem uma
nova linha e uma tabulação, e `\\` e `\$` uma barra invertida e um cifrão. Uma
substituição que nomeia um grupo que o padrão não tem informa o erro e deixa o
buffer intacto. No modo literal (sem regex), `$` e `\` são inseridos tal como
estão.
**Alt+Enter** põe um cursor em todas as ocorrências de uma vez (veja
[Vários cursores](/docs/editing#multiple-cursors)).

Abra a barra no modo de substituição com `Ctrl+H` nos mapas de teclas CUA,
Sublime e VS Code ou `Ctrl+R` no IntelliJ (`Option+Cmd+F` e `Cmd+R` no macOS). O
**mapa de teclas do Emacs** não tem combinação para isso: ali `M-%` executa
[query-replace](/docs/editing#the-emacs-editing-model), o ciclo de substituição
com confirmação, e a substituição da própria barra de busca continua na barra e
na paleta.

As opções da barra de busca também são comandos, então uma tecla sua pode
alterná-las: **Localizar: ativar ou desativar Diferenciar maiúsculas**,
**Localizar: ativar ou desativar Expressão regular**, **Localizar: ativar ou
desativar Palavra inteira**, **Localizar: ativar ou desativar Preservar
maiúsculas** e **Localizar: ativar ou desativar Na seleção**.
**Editar: Limpar o campo de pesquisa** (`edit.clearSearchField`) esvazia o campo
de pesquisa ou de filtro em que o teclado está, como faz o seu `✕`.

## Localizar em um console

Os consoles Saída, Executar, Ferramentas externas e Depurar, a saída dos testes
em Resultados dos testes e o Registro da aplicação têm cada um uma barra de
busca. Pressione a tecla Localizar do seu mapa de teclas enquanto o console tem
o teclado (o Registro da aplicação também tem um botão **Localizar**), ou
execute o comando próprio do console pela paleta:

| Console | Comando |
| --- | --- |
| Saída (compilações) | `buildOutput.find` |
| Executar | `run.findInOutput` |
| Ferramentas externas | `externalTool.findInOutput` |
| Depurar | `debug.findInConsole` |
| Resultados dos testes | `test.findInOutput` |
| Registro da aplicação | `debugLog.find` |

Nenhum deles tem tecla padrão; atribua uma em Configurações → Mapas de
teclas. Cada um mostra o seu painel e abre a barra. A barra pesquisa enquanto
você digita, a partir de onde o cursor estava quando ela abriu, destaca todas as
ocorrências e mostra uma contagem. Enter vai para a ocorrência seguinte e
Shift+Enter para a anterior, voltando ao início, e pressionar Localizar de novo,
ou executar o comando de novo, também vai para a ocorrência seguinte. Escape
fecha a barra e devolve o teclado ao texto. No terminal também, pressionar
Localizar com a barra dele aberta vai para a ocorrência seguinte; veja
[Localizar no terminal](/docs/terminal#find-in-the-terminal).

## Occur

**Edição: Ocorrências…** (`edit.occur`; `M-s o` no mapa de teclas do Emacs) é
**Procurar ▸ Listar linhas correspondentes…** na barra de menus. Ele lista, em
um seletor de teclado, todas as linhas do buffer atual que correspondem a uma
expressão regular, e escolher uma salta até ela. É o equivalente, limitado ao
buffer, de Localizar em arquivos, e o filtro do próprio seletor restringe a
lista ainda mais enquanto você digita.

## Localizar em arquivos

`C-S-f` abre a janela de ferramentas **Localizar em arquivos** e põe o cursor
no campo de consulta; quando a janela já está aberta, ele move o cursor para
lá, e pressioná-lo de novo de dentro da janela a fecha. Ela pesquisa o projeto
ativo (ignorando pastas que começam com ponto, arquivos binários e arquivos com
mais de 2 MB) mais o texto em memória dos buffers abertos, então as edições não
salvas são incluídas. Os resultados são agrupados por arquivo; Enter ou um
clique duplo salta até uma ocorrência. Maiúsculas, regex e palavra inteira
também valem aqui. O menu de clique direito de uma ocorrência (ou a tecla Menu,
ou Shift+F10) tem **Abrir** e **Copiar**, e a tecla Copiar do seu mapa de teclas
copia a linha da ocorrência selecionada, ou o caminho do cabeçalho de um
arquivo. Como comandos, eles são
**Localizar em arquivos: abrir ocorrência** (`searchResults.openSelected`) e
**Localizar em arquivos: copiar linha** (`searchResults.copySelected`).

![A janela de ferramentas Localizar em arquivos ao lado de um arquivo Java: a consulta discountFor, as opções de maiúsculas, regex e palavra inteira, os campos de substituir, incluir e excluir, e depois 4 ocorrências em 4 arquivos agrupadas sob Pricing.java, Shelf.java, ShelfTest.java e README.md](/screenshots/docs/find-in-files.png "Localizar em arquivos: ocorrências agrupadas por arquivo, com um selo do ripgrep quando foi ele que fez a pesquisa.")

Enquanto **Excluir da pesquisa os arquivos e pastas do .gitignore** estiver
ligado (Configurações → Pesquisa, ligado por padrão), Localizar em arquivos
ignora o que o `.gitignore` do projeto exclui. Ele também ignora todas as pastas
`node_modules`, mesmo em um projeto ainda sem `.gitignore`, porque uma
`node_modules` muitas vezes tem dezenas de milhares de arquivos. O índice de
símbolos, Ir para arquivo, Pesquisar em todos os lugares, a janela TODO e o filtro da
árvore do projeto a ignoram da mesma forma. Para pesquisar dentro dela,
adicione `!node_modules/` ao `.gitignore`, ou nomeie-a em um glob de inclusão
como `node_modules/react/**`. Com a configuração desligada, o índice de símbolos
e Ir para arquivo pegam primeiro os arquivos do próprio projeto e a
`node_modules` depois deles, para que o limite de arquivos não se esgote antes
de chegar ao seu próprio código.

Localizar em arquivos para em 5.000 ocorrências, e avisa quando para ali. A
pesquisa embutida e o ripgrep ignoram arquivos com mais de 2 MB, como um
`dist/bundle.min.js` compilado, sem contá-los, então os resultados dizem
*(truncado)* só quando a pesquisa parou antes do fim: no limite de ocorrências
ou de arquivos, ou em uma pasta que não conseguiu ler.

**Substituir nos arquivos** reescreve as ocorrências em todo o projeto depois de
uma confirmação: os buffers abertos são editados em memória (com desfazer) e os
arquivos fechados são reescritos no disco, preservando os fins de linha. A
pesquisa roda de novo em seguida para atualizar o painel.

Há também um **pop-up de Localizar em arquivos** leve (`search.inFilesPopup`),
se você preferir uma pesquisa rápida, centrada no teclado, sem abrir a janela de
ferramentas.

Quando o ripgrep está instalado, Localizar em arquivos o usa para pesquisar
mais rápido (**Usar ripgrep quando disponível** em Configurações → Pesquisa,
ligado por padrão). Em uma
[pasta remota](/docs/remote), o próprio ripgrep do host faz a pesquisa em um
único comando quando o host
[pode executar comandos](/docs/remote#allowing-a-host-to-run-commands)
e tem o `rg`; caso contrário, cada arquivo é lido pela conexão. Se esta máquina
tem ripgrep ou não, não importa nesse caso.

## Dobramento

A margem traz uma seta de dobra ao lado de cada região que pode ser dobrada.
Além de clicar nela:

| Ação | Comando | Tecla no Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Dobrar no cursor | `view.fold` | `C-c C-f` | Sublime Text: Ctrl+Shift+[ |
| Desdobrar no cursor | `view.unfold` | `C-c C-u` | Sublime Text: Ctrl+Shift+] |
| Alternar a dobra no cursor | `view.toggleFold` | `C-c C-t` | — |
| Dobrar tudo | `view.foldAll` | `C-c f` | IntelliJ: Ctrl+Shift+- |
| Desdobrar tudo | `view.unfoldAll` | `C-c u` | Sublime Text: Ctrl+K Ctrl+0; IntelliJ: Ctrl+Shift+= |
| Dobrar por nível de aninhamento (1 a 7) | `view.foldLevel1` … `7` | (paleta) | — |
| Dobrar / desdobrar recursivamente | `view.foldRecursively` / `view.unfoldRecursively` | (paleta) | — |
| Ir para a dobra superior / seguinte / anterior | `view.gotoParentFold` … | (paleta) | — |
| Dobrar a seleção | `view.createFoldFromSelection` | (paleta) | — |
| Remover as suas dobras manuais | `view.removeManualFolds` | (paleta) | — |
| Dobrar todos os comentários de bloco | `view.foldAllBlockComments` | (paleta) | — |
| Dobrar / desdobrar todos os marcadores `#region` | `view.foldAllMarkerRegions` | (paleta) | — |
| Dobrar / desdobrar tudo exceto o cursor | `view.foldAllExcept` / `view.unfoldAllExcept` | (paleta) | — |

![Shelf.java depois de Recolher tudo: todos os métodos e os comentários javadoc dobrados em uma linha cada, com uma seta de dobra na margem ao lado de cada região](/screenshots/docs/fold-all.png "Recolher tudo fecha todas as regiões; as setas na margem as abrem uma de cada vez.")

**Recolher nível *n*** fecha tudo naquela profundidade de aninhamento, como o
`Ctrl+K Ctrl+1..7` do VS Code. **Recolher recursivamente** fecha a região no
cursor *e* tudo o que está aninhado dentro dela, e desdobrar recursivamente
revela a subárvore inteira. Os três comandos **Ir para a dobra …** movem o
cursor para o cabeçalho de uma dobra, revelando-o antes se estiver oculto.
Nenhum deles tem tecla padrão; atribua-as em Configurações → Mapas de
teclas.

### Suas próprias dobras

**Dobrar a seleção** cria um intervalo de dobra a partir das linhas que você
escolheu, sem base sintática. Ao contrário de uma região detectada, que é
recalculada a partir do texto enquanto você digita, um intervalo manual é
acompanhado através das suas edições e **persiste entre reinicializações** com o
resto da sua sessão. **Remover intervalos de dobra manuais** os apaga do
arquivo, depois de perguntar; o texto em si não muda.

**Dobrar todos os comentários de bloco** e **Dobrar todos os marcadores
`#region`** dobram exatamente isso. As famílias de marcadores reconhecidas são
`//#region`, `//region`, `#region`,
`# region`, `#pragma region`, `<!-- #region -->` e `--region`; Markdown e
Markwhen ficam de fora, já que `# region` ali é um título válido.
**Dobrar tudo exceto o cursor** fecha tudo menos o bloco em que você está.
Recolher tudo, Expandir tudo e os outros mantêm o cursor onde estava, ou o
colocam na dobra que agora o esconde.

Todos eles **se combinam** com as dobras que o Editora detecta, e com as que um
servidor de linguagem informa, em vez de substituí-las.

Onde um [servidor de linguagem](/docs/lsp-editing#folding-and-selection) está
rodando, as regiões de dobra vêm do servidor e não da varredura de chaves e
indentação, então os blocos de import e o javadoc se dobram como regiões
únicas. As regiões fechadas são salvas por arquivo e restauradas com a sua
sessão.

## Voltar e avançar

Salte pelo código e percorra o seu histórico de navegação com **Ir: Voltar**
(`nav.back`) e **Ir: Avançar** (`nav.forward`), como o voltar/avançar de um
navegador, mas para o cursor.

| Mapa de teclas | Voltar | Avançar |
| --- | --- | --- |
| Emacs | `M-,` | `C-M-,` |
| CUA | `Ctrl+Alt+Left` (`Cmd+[` no macOS) | `Ctrl+Alt+Right` (`Cmd+]` no macOS) |
| Sublime | `Alt+-` (`Ctrl+-` no macOS) | `Alt+Shift+-` (`Ctrl+Shift+-` no macOS) |
| VS Code | `Ctrl+Alt+-` (`Ctrl+-` no macOS) | `Ctrl+Shift+-` |
| IntelliJ | `Ctrl+Alt+Left` (`Option+Cmd+Left` ou `Cmd+[` no macOS) | `Ctrl+Alt+Right` (`Option+Cmd+Right` ou `Cmd+]` no macOS) |

### Locais recentes

**Ir: Locais recentes…** (`nav.recentLocations`) lista o percurso da sessão do
mais novo para o mais antigo, e cada linha mostra **a linha em que você
estava**. Um local como `Foo.java:214` não diz nada sobre por que você estava
ali, e o texto da linha geralmente diz.

Ele lê o mesmo percurso que Voltar percorre, em vez de manter um segundo
registro, então o seletor e Voltar nunca discordam sobre onde você esteve.

O seletor também **pré-visualiza**: a linha destacada é mostrada no editor
conforme a seleção se move, e fechar o seletor devolve tudo para onde estava.
Sem essa restauração, percorrer uma lista com as setas e pressionar Escape
deixaria você onde quer que o cursor tivesse parado. A pré-visualização navega
sem tomar o foco e sem registrar
histórico, então navegar por um seletor não pode, por si só, virar algo para o
qual voltar, e um local cujo arquivo não está aberto cai na
[aba de visualização](/docs/code-navigation#preview-tabs), então uma lista de
vinte locais custa uma aba, e não vinte.

## AceJump

`M-g j` rotula todas as ocorrências visíveis do próximo caractere que você
digitar. Digite um rótulo para levar o cursor até ali. **Esc** ou `C-g` cancela.
É a forma mais rápida de mover o cursor para algo que você está vendo. O **modo
de linha** (`nav.aceJumpLine`, `M-g S-l`) rotula todas as linhas visíveis para
que você possa saltar direto para uma.

## Entre o editor e as janelas de ferramentas

**Janela: Outra (editor / painel)** (`window.other`) move o teclado do editor
para a próxima janela de ferramentas aberta, e assim por diante até voltar ao
editor. **Janela: Outra, inverso (editor / painel)** (`window.otherReverse`) vai
no sentido contrário. Todos os mapas de teclas atribuem os dois, e os dois ficam
no menu **Janela**:

| Mapa de teclas | Outra | Outra, inverso |
| --- | --- | --- |
| Emacs | `C-x o` | `C-x S-o` |
| CUA, Sublime, VS Code, IntelliJ | `Alt+Page Down` (`Option+Page Down` no macOS) | `Alt+Page Up` (`Option+Page Up` no macOS) |

## Fechar janelas de ferramentas

`M-g` fecha uma janela de ferramentas com foco (qualquer uma) e devolve o foco
ao editor. *Exibir: fechar janela de ferramentas atual*
(`view.closeFocusedToolWindow`, `C-x 0`) faz o mesmo como um comando comum.
