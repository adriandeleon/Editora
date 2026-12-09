---
title: Marcadores e notas
description: "Marcadores e notas pessoais presos ao código ou a pastas do projeto, com navegação entre arquivos."
source: 02f6fa88ab9d
---

Duas formas de marcar o código. As duas valem por projeto e ficam guardadas
fora dos seus arquivos.

## Marcadores

Alterne um marcador em uma linha com `C-c m`, ou pelo menu do botão direito do
editor (**Adicionar marcador** / **Remover marcador**, que age na linha em que
você clicou). Ele mostra uma marca na margem e pode levar uma nota curta. A
marca em si serve só para exibição. Clicar na margem não alterna um marcador,
porque a faixa de pontos de interrupção e o ▶ de Executar são alvos estreitos
dentro dessa mesma margem, e um clique um pouco fora do lugar adicionaria um
marcador perdido em vez de acertar o que você mirou.

![A janela de ferramentas Marcadores ao lado de Shelf.java: marcadores agrupados sob o projeto atual e depois por arquivo, cada um com o texto e o número da linha; a margem do editor marca a linha com marcador](/screenshots/docs/bookmarks.png "A janela de ferramentas Marcadores agrupa os marcadores por projeto e por arquivo.")

Os menus da árvore do projeto e do Mapa podem adicionar um marcador à primeira
linha de um arquivo sem abri-lo antes, ou prender um marcador diretamente a uma
pasta. Os dois mostram um indicador compacto de marcador depois do nome do
arquivo ou da pasta.

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Alternar marcador | `bookmarks.toggle` | `C-c m` |
| Próximo / anterior no arquivo | `bookmarks.next` / `previous` | `C-c ]` / `C-c [` |
| Ir para (entre arquivos) | `bookmarks.jump` | `M-g b` |
| Definir um mnemônico | `bookmarks.setMnemonic` | (paleta) |

### Mnemônicos

Um marcador pode levar um **único caractere**, e esse caractere vira um atalho
que leva até ele de qualquer lugar do projeto. Defina um com
`bookmarks.setMnemonic` na linha marcada; uma resposta vazia o remove. Em um
buffer [estreitado](/docs/editing#the-emacs-editing-model), o comando pede
que você o alargue antes.

Um mnemônico é **único dentro de um projeto**, então `3` significa um lugar no
projeto, e não um lugar por arquivo. Assim, o atalho dele sempre leva a um único
local. Atribuir um que já está em uso o move, sem mensagem de erro.

Cada um dos dez dígitos tem seu próprio comando, de `bookmarks.gotoMnemonic0` a
`bookmarks.gotoMnemonic9`, para que você possa associar cada um a uma única
combinação em **Configurações → Atalhos de teclado** e saltar com uma tecla só,
sem pergunta. Letras também funcionam como mnemônico e podem ser alcançadas
pelo seletor de marcadores; só os dígitos têm um comando próprio que pode ser
associado a uma tecla.

O painel mostra o mnemônico **no início da linha**, porque é a única parte de
um marcador que de outra forma fica invisível.

### A janela Marcadores

A janela de ferramentas **Marcadores** (`M-2`) os lista entre arquivos em uma
ordem que você controla: reordene um marcador ou um grupo de arquivo inteiro
com Alt+Up/Down, com Mover no menu do botão direito ou arrastando e soltando. Ela
agrupa por projeto, sempre mostrando o grupo **Geral** (sem projeto) mais o
**projeto atual**, com uma opção **Mostrar todos os projetos**
(`bookmarks.toggleAllProjects`) para revelar os marcadores de todos os outros
projetos e ir até eles. As ações das linhas também são comandos, que agem
sobre a linha selecionada: `bookmarks.moveSelectedUp` / `bookmarks.moveSelectedDown`,
`bookmarks.editSelectedNote`, `bookmarks.deleteSelected` e
`bookmarks.deleteAllInSelectedFile`. Os marcadores acompanham o
conteúdo durante as edições e são reancorados no texto salvo da linha quando um
arquivo muda fora do editor, então sobrevivem a edições externas. Eles ficam em
`bookmarks.json`.

## Notas pessoais

As notas pessoais prendem uma anotação a uma **palavra, linha, intervalo ou
pasta do projeto**, guardada *fora* do arquivo. Elas foram feitas para código
somente leitura, gerado ou compartilhado, e para contexto do projeto que não
pertence a um arquivo-fonte. As notas vêm **ativadas por padrão**; alterne-as
em **Configurações → Espaço de trabalho → Recursos** (*Ativar notas pessoais*).

![A janela de ferramentas Notas pessoais ao lado de Shelf.java listando uma nota na linha 48, Check the discount rounding before the release; a linha com nota fica tingida no editor e marcada na margem](/screenshots/docs/notes.png "Uma nota pessoal em uma linha: tingida no editor, listada na janela de ferramentas Notas pessoais.")

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Adicionar uma nota | `notes.add` | `C-c n` |
| Editar a nota no cursor | `notes.editNote` | `C-c e` |
| Resolver / reabrir a nota | `notes.toggleResolved` | (paleta) |
| Próxima / anterior | `notes.next` / `previous` | (paleta) |
| Ir para (entre arquivos) | `notes.jump` | `M-g n` |
| Pesquisa no texto completo | `notes.search` | (paleta) |
| Excluir a nota da linha | `notes.delete` | (paleta) |
| Exportar as notas para JSON | `notes.export` | (paleta) |

Adicione uma pelo menu do botão direito do editor (*Adicionar nota pessoal* /
*Adicionar nota à seleção*) ou com `C-c n`. Um trecho com nota ganha um realce
suave e uma marca âmbar de início em que você pode **clicar para editar**, e
passar o mouse sobre ele mostra o corpo da nota renderizado como Markdown. O
corpo das notas é editado em uma caixa de diálogo de várias linhas
(Ctrl/Cmd+Enter salva) que respeita as teclas de movimento do cursor do seu
mapa de teclas.

Você também pode adicionar uma nota na primeira linha de um arquivo, ou uma
nota diretamente a uma pasta, pelo menu da árvore do projeto ou do Mapa. Um
indicador depois do nome deixa os caminhos com nota visíveis enquanto você
navega. As notas de pasta aparecem como dicas na árvore do projeto; ativar uma
entrada de pasta na janela de notas abre o explorador do projeto com essa pasta
selecionada.

As notas acompanham a âncora durante as edições e se reposicionam pelo texto
ao redor quando um arquivo muda externamente, marcando-se como órfãs só se a
âncora desaparecer. A janela de ferramentas **Notas pessoais** (`M-5`) as agrupa
por arquivo com um filtro e, como a de Marcadores, agrupa por projeto, Geral
mais o atual, com uma opção **Mostrar todos os projetos** (`notes.toggleAllProjects`). As ações
das linhas também agem sobre a nota selecionada a partir da paleta: `notes.editSelected`,
`notes.toggleSelectedResolved`, `notes.deleteSelected` e
`notes.deleteAllInSelectedFile`. As linhas de arquivo e de pasta usam ícones
correspondentes, para que os alvos continuem claros. Elas ficam em `notes.json`. Uma segunda
opção, **Destacar o texto que tem uma nota pessoal** (**Configurações → Editor → Exibição**, ou
`view.toggleNoteIndicators`), oculta só o realce e a marca de início,
mantendo as notas ativadas. O realce cobre só o próprio texto da nota em cada
linha visual de uma linha quebrada, e uma nota em uma linha recolhida aparece
assim que o recolhimento é aberto.

As referências ao código na janela de notas usam o mesmo estilo compacto e
discreto de número de linha que Estrutura e Marcadores, deixando o texto da
nota em primeiro plano.
