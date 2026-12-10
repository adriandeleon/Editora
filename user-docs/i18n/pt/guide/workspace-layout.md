---
title: Disposição, janelas e modos de foco
description: "Grupos de editores e duas visões de um arquivo, a disposição das janelas de ferramentas, a página de boas-vindas, os modos de foco Zen e de interface simples, e os elementos da janela e a barra de ferramentas."
source: a4af86f17b1a
---

Parte de [Projetos, janelas e arquivos](/docs/workspace): como uma janela é disposta e quanto dela você vê.

## Grupos de editores: dois arquivos ao mesmo tempo

A área do editor se divide em **grupos de editores** independentes, cada um com
as suas abas e a sua seleção, para que um cabeçalho fique ao lado da sua
implementação ou um teste ao lado do que ele testa.

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Dividir o grupo à direita | `view.splitEditorRight` | (paleta) |
| Dividir o grupo para baixo | `view.splitEditorDown` | (paleta) |
| Mover o arquivo para o grupo seguinte | `view.moveToNextGroup` | (paleta) |
| Focar o grupo seguinte | `view.focusNextGroup` | (paleta) |
| Juntar todos os grupos de novo em um só | `view.unsplitEditorGroups` | (paleta) |

Os cinco podem receber atalhos em Configurações → Mapas de teclas, como
qualquer outro comando.

- As divisões se **aninham**, então um par lado a lado pode conter um par
  empilhado, e você pode montar uma disposição em L. Dividir duas vezes na
  **mesma** direção alarga a linha existente em vez de encadear, o que dá três
  colunas iguais em vez de uma coluna e um resto cada vez menor.
- **Arraste uma aba para outro grupo** para movê-la para lá, ou para a
  **borda** de um grupo para dividir esse grupo e soltar o arquivo naquele lado;
  um destaque translúcido mostra onde ela vai cair.
- Fechar o último arquivo de um grupo o **recolhe**, então você nunca fica
  olhando para um painel vazio.
- A disposição é **salva com a sessão** e restaurada na próxima inicialização.
  Um arquivo que deixou de existir não deixa um painel em branco para trás.

![Dois grupos de editores lado a lado: Shelf.java à esquerda e ShelfTest.java à direita, cada um com a sua faixa de abas, o seu cursor e a sua barra de rolagem](/screenshots/docs/editor-groups.png "Dividir o grupo do editor à direita: um teste ao lado do que ele testa, cada grupo com as suas abas.")

### Duas visões de um arquivo

Independentemente dos grupos de editores, você pode dividir o *arquivo atual*
em duas visões do mesmo buffer, o que é útil para ler uma parte enquanto edita
outra. As duas coisas podem ser combinadas.

As duas visões compartilham **um único histórico de desfazer**: uma edição feita
em um painel pode ser desfeita a partir do outro, exatamente uma vez, e o
desfazer move o cursor do painel em que foi pedido.

| Divisão | Comando | Tecla do Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Lado a lado | `view.splitVertical` | `C-x 3` | VS Code: Ctrl+\ |
| Empilhada | `view.splitHorizontal` | `C-x 2` | — |
| Desfazer a divisão | `view.unsplit` | `C-x 1` | — |

Estes comandos ficam desativados em abas que não são buffers de texto: as
páginas de boas-vindas e do Doctor e os visualizadores de imagem, hexadecimal,
PDF e diff.

## Disposição das janelas de ferramentas

As janelas de ferramentas ficam em três faixas (esquerda, direita e inferior), e
você pode reorganizá-las sem sair do teclado nem recorrer a uma preferência.

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Maximizar / restaurar a janela de ferramentas | `view.maximizeToolWindow` | `C-x f` |
| Desacoplá-la em uma janela própria | `view.floatToolWindow` | (paleta) |
| Abrir uma segunda janela em um lado | `view.splitToolWindow` | (paleta) |
| Fechar a janela de ferramentas com foco | `view.closeFocusedToolWindow` | `C-x 0`, ou `M-g` enquanto a janela de ferramentas tem o foco |

Maximizar e desacoplar também têm um botão cada no cabeçalho da janela de
ferramentas, e o menu de contexto do cabeçalho traz os três. Cada um age sobre a
janela de ferramentas com foco, ou sobre a única aberta; com duas abertas e o
foco em outro lugar, o comando diz isso em vez de adivinhar.

- **Maximizar** expande uma janela de ferramentas sobre a sua divisão e
  alterna de volta. Vale só para a sessão e nunca é salvo, então uma janela
  maximizada não pode reabrir na próxima inicialização cobrindo o editor.
- **Reacople arrastando o botão da faixa** para outra faixa. Soltá-lo sobre um
  botão existente o insere antes ou depois; soltá-lo em um espaço vazio da faixa
  o acrescenta àquele lado. Uma janela que estava aberta continua aberta no seu
  novo lado.
- **Duas janelas podem dividir um lado**, por exemplo Projeto sobre Estrutura.
  Use **Abrir dividido** no menu de contexto do botão da faixa, ou
  `view.splitToolWindow`, que lista só as janelas que poderiam entrar em um lado
  agora. Esquerda e direita se dividem na vertical; a parte inferior se divide
  **na horizontal**, para que dois consoles lado a lado continuem legíveis. Uma
  terceira janela desaloja a companheira, não a principal. Abrir uma janela de
  ferramentas de qualquer outra forma *substitui* a que está no seu lado.
- **Desacoplar** põe uma janela de ferramentas em uma janela própria, que
  pertence ao editor. Ela flutua sobre o editor, é minimizada com ele e fecha
  com ele. Os limites são lembrados e só são reutilizados quando ainda se
  sobrepõem a uma tela, então uma janela salva em um monitor que foi
  desconectado é centralizada de novo em vez de abrir em algum lugar que você
  não alcança. Fechar uma janela desacoplada fecha a janela de ferramentas;
  reabri-la pela faixa a acopla de novo.

Cada janela de ferramentas se lembra do **seu próprio tamanho**, em vez de
compartilhar um único número por lado, e a disposição inteira é salva com a
sessão.

O botão de uma janela de ferramentas na faixa executa o comando da janela, então
um botão cujo recurso está desligado, ou a janela TODO para um arquivo sem
correspondências, diz o motivo na barra de status em vez de abrir. Uma janela
na tela se oculta pelo seu botão, e todo comando Janela de ferramenta (incluindo
o Git Log e os das ferramentas de compilação) oculta a sua janela quando
executado de novo. A dica de um botão acompanha o título da sua janela.

**Configurações → Painéis** lista as janelas em **Esquerda**, **Direita** e
**Inferior**, na ordem em que os seus botões estão em cada faixa. Cada linha tem
um interruptor que mostra ou oculta o botão da janela na faixa, o lado em que
ela se acopla e ▲ ▼ para movê-la uma posição entre os botões mostrados naquele
lado; a lista acompanha cada alteração. O lado de uma janela oculta também pode
ser definido. Uma janela cujo recurso está desligado (Projeto, Commit, Notas
pessoais, Problemas, Depurar) tem a linha esmaecida, com a página de
Configurações que o liga. A linha **Disposição** diz que a disposição é salva
por projeto (ou por janela quando nenhum projeto está aberto), para que os
outros projetos mantenham a sua, e que **Restaurar padrões** não a altera. O
seu botão **Restaurar layout padrão** põe cada janela de volta no seu próprio
lado, mostrada ou oculta como em uma instalação nova, na ordem padrão; ele
pergunta antes, a menos que a disposição já seja a padrão.

![Configurações na página Painéis: uma linha Disposição com Restaurar layout padrão e, em seguida, as janelas listadas em Esquerda e Direita, cada linha com um interruptor, um menu de lado e setas para cima e para baixo](/screenshots/docs/settings-tool-windows.png "Configurações → Painéis: mostre ou oculte o botão de cada janela, escolha o seu lado e ordene as faixas.")

## A página de boas-vindas

Sem sessão para restaurar, o Editora abre uma **Página de boas-vindas** (uma
aba de verdade). Reabra-a em **Ajuda → Página de boas-vindas** (`view.welcome`). De cima para baixo, ela tem:

![A aba Bem-vindo com o logotipo do Editora, uma lista Início (Novo arquivo, Abrir arquivo, Abrir pasta como projeto, Clonar repositório Git, Paleta de comandos) com atalhos, e as listas Projetos recentes e Arquivos recentes](/screenshots/docs/welcome.png "A página de boas-vindas, com a janela de ferramentas Projeto aberta ao lado.")

- **Início**: Novo arquivo, Abrir arquivo, Abrir pasta (como projeto), Clonar
  repositório Git e a Paleta de comandos, cada um com o seu atalho quando o
  mapa de teclas associa um.
- **Projetos recentes**, os mais novos primeiro. Escolher um abre ou foca a
  janela desse projeto. Um projeto cuja pasta não existe mais fica de fora.
- **Arquivos recentes**. Cada linha mostra o nome do arquivo, o projeto a que
  ele pertence (ou o host de um arquivo remoto) e a sua pasta: relativa ao
  projeto ou começando com `~`. Uma pasta longa é encurtada a partir do início.
  Clique com o botão direito em uma linha para copiar o caminho ou removê-la da
  lista.
- **Sites remotos**: os seus sites SFTP salvos; escolher um abre o formulário
  de conexão preenchido.
- **Personalizar**: o mapa de teclas e o tema atuais; clique em qualquer um para
  mudá-lo. Com o mapa de teclas do Emacs, também explica a notação (`C-` é Ctrl, `M-` é Alt).
  Na primeira execução, antes de haver qualquer coisa recente, este bloco fica
  logo abaixo de Início.
- **Ajuda**: Documentação, Novidades (as notas de versão da versão que você
  executa) e Doctor.

Os nove primeiros projetos e arquivos são numerados: pressione **1**–**9** para
abrir um. Quando a página abre, a primeira entrada tem o foco, então Enter a
abre. Listas longas mostram cinco entradas e um link "Mostrar mais N".

Fechar a última aba não traz a página de boas-vindas de volta. A área do editor
mostra uma lista curta em vez disso (Abrir arquivo, Abrir pasta, Paleta de
comandos, Página de boas-vindas) com os seus atalhos.

## Modos de foco

- O **modo Zen** oculta os elementos da janela para uma escrita sem distrações,
  com um pequeno "Z" flutuante para sair. Alterne-o pela paleta (`view.toggleZen`), `C-c z`,
  ou inicie com a opção `--zen`.
- O **modo Expert** é um modo de foco mais leve que o Zen: ele remove só os
  elementos da janela (a barra de menus, a barra de ferramentas, a barra de
  abas, o breadcrumb, as faixas de ferramentas, as guias de espaços), mas
  **mantém a visão completa do editor**, os números de linha, a barra de status,
  o minimapa, as réguas, as guias de recuo e o realce da linha atual, para que
  você continue orientado. Alterne-o
  pela paleta (`view.toggleExpert`), `C-c C-e`, Configurações → Interface → Modos, o
  botão flutuante "E" ou a opção `--expert`. Expert e Zen são mutuamente
  exclusivos e, como o Zen, ele vale por janela e nunca altera as suas
  configurações salvas. Com a barra de menus junta à barra de título, só os
  menus saem; o título da janela e os botões ficam. Os comandos continuam nas
  suas teclas e na paleta.
- O **modo de interface simples** reduz o editor ao essencial: oculta os grupos
  extras da barra de ferramentas, a faixa de janelas de ferramentas, o
  breadcrumb, a margem e o minimapa, e desliga os recursos mais pesados (LSP,
  depuração, Git, múltiplos cursores) para uma superfície tranquila. Alterne-o
  em Configurações → Interface → Modos, pelo botão da barra de ferramentas na
  ponta direita, ao lado de Configurações (ele nunca vai para o menu de
  excedentes), pela paleta
  (`view.toggleSimpleMode`), ou pela opção `--simple` (só para a sessão). Desligá-lo
  restaura tudo.

  Ele **mantém uma barra de menus**, reduzida a Arquivo, Editar, Procurar, Exibir
  e Ajuda: os menus dos recursos que o modo desliga (inteligência de código,
  execução e depuração, controle de versão, janelas de ferramentas) são
  removidos. O menu Exibir reduzido mantém a opção do modo de interface simples,
  para que você possa sair do modo da mesma forma que entrou.

  Os menus de contexto são reduzidos da mesma forma:

  - **Aba:** Salvar, Salvar como, Criptografar… (Bloquear arquivo em um arquivo
    criptografado), Imprimir, Exportar para PDF, Fechar, Fechar outras abas,
    Fechar todas as abas, Mostrar no mapa (quando os projetos estão ligados),
    Mostrar no gerenciador de arquivos, Copiar caminho e Renomear. Desafixar
    aba continua em uma aba que já estava fixada.
  - **Editor:** Comentar / Descomentar, as sugestões de ortografia, Recortar,
    Copiar, Colar, Desfazer, Refazer, Selecionar tudo, Imprimir e Exportar para
    PDF.
  - **Árvore do projeto:** Novo (um arquivo ou uma pasta), Renomear, Desfazer
    movimentação, Excluir, Mostrar no mapa e Mostrar no gerenciador de arquivos.
  - **Visualização** (Markdown, Typst, Markwhen, diagramas): as ações de cópia,
    Ir para a linha de origem, Ver ampliado, Exportar para PDF e Imprimir.
    Copiar como HTML e os outros formatos de exportação ficam ocultos.

  O Git, o Histórico local, as ações de comparação, Abrir terminal aqui, Fixar
  aba, marcadores e notas, Ferramentas externas e os itens de plugins, e os
  submenus Executar, Depurar, servidor de linguagem, compilação, IA, Markdown e
  Typst ficam de fora. Desligar o modo simples traz todas as entradas de volta.

## Elementos da janela

Cada linha dos elementos da janela pode ser ocultada separadamente em
**Configurações → Interface → Elementos da janela**: a barra de menus, a barra
de ferramentas, a barra de status, a barra de abas, o breadcrumb e a faixa de
janelas de ferramentas. (Ocultar a faixa de ferramentas oculta o botão de todas
as janelas de ferramentas, seja o que for que a página Painéis diga; as janelas
continuam abrindo pelos seus atalhos de teclado e pela paleta.)

**Juntar a barra de menus à barra de título** vai além: a janela é desenhada
sem uma barra de título do sistema, e os menus, o título da janela e os botões
do sistema dividem essa única linha, o que devolve ao editor uma barra inteira
de espaço vertical. Minimizar, maximizar, fechar, arrastar para mover, clique
duplo para maximizar, redimensionar pelas bordas e o encaixe continuam sendo os
da própria plataforma; só a posição dos menus muda. A janela pode ser arrastada
pelo título no meio da barra, além de pelas partes vazias.

Ela fica **ligada por padrão** e **é aplicada ao reiniciar**, porque o estilo de
uma janela fica fixo depois que ela é mostrada. Desligue-a para ter a barra de
título do sistema com a barra de menus abaixo dela. **Só no Linux e no
Windows:** no macOS os menus ficam na barra de menus do sistema, então a caixa
de seleção fica desativada, com uma nota explicando por quê. Também está na
paleta como `view.toggleExtendedWindow`.

O **breadcrumb** fica logo abaixo da área do editor, com a mesma largura do
editor. Ele escreve a sua pasta pessoal como um único elemento `~`, que continua
levando até lá. Em um arquivo Markdown, ele continua com o caminho de títulos
no cursor.

Na **barra de status**, o recuo, os finais de linha e a codificação são um único
segmento
(`Tab 4 · LF · UTF-8`). Cada parte é um alvo de clique próprio, com a sua dica e
o seu comando, e o segmento só aparece quando há um arquivo aberto. Em um
arquivo Python que mistura tabulações e espaços da forma que o Python rejeita, a
parte do recuo mostra
`Tab 4 · mixed indent` na cor de aviso (veja
[Edição](/docs/editing#python)). A codificação
é desenhada na cor de aviso quando o Editora teve de adivinhá-la; veja
[Codificações de arquivo](/docs/workspace#file-encodings). Um arquivo cujas
linhas não terminam todas da mesma forma mostra **Misturados** com o seu final
predominante, por exemplo
`Mixed (LF)`; veja
[Arquivos com finais de linha misturados](/docs/editorconfig#files-with-mixed-line-endings).

### A barra de ferramentas

**Configurações → Barra de ferramentas** adiciona, remove e reordena os ícones;
clique com o botão direito na barra de ferramentas e escolha *Personalizar barra
de ferramentas…* para arrastá-los diretamente na barra (arraste um para fora
para removê-lo). *Restaurar layout padrão* a põe de volta como era.

A barra são dois contêineres em uma linha. O **grupo de ícones** é o que você
personaliza, e é o que se recolhe na seta de excedentes quando a janela fica
estreita. A **cauda** fica presa à ponta direita e nunca transborda, então uma
janela estreita não pode esconder o controle que inicia uma execução. Ela contém
o seletor de configurações de execução com os botões Executar, Depurar e
Parar, o alternador de projetos, Abrir pasta, os indicadores de compilação e
Configurações. O seletor e os seus botões Executar, Depurar e Parar não são
itens arrastáveis em Configurações → Barra de ferramentas.

Um botão cujo comando não pode agir (Salvar como sem nenhum arquivo à frente,
Commit fora de um repositório) fica esmaecido, como a sua linha no menu. Cada
botão tem o nome do seu comando, com a tecla na dica, e Tab passa pelos botões
da barra.

**Arquivos recentes fica no grupo de ícones**, entre Salvar como e Desfazer, e
pode ser arrastado para outro lugar ou removido como qualquer outro ícone.

A lista suspensa dele tem a largura do nome de arquivo mais longo, até um
limite, com o rótulo do projeto de cada arquivo alinhado em uma coluna. Passe o
mouse sobre uma linha para ver o caminho completo do arquivo. O ícone de lixeira
de uma linha pergunta antes de remover esse arquivo da lista, e a pergunta
mostra o caminho completo, então dois arquivos com o mesmo nome são fáceis de
distinguir.

Recortar, copiar e colar não estão na disposição padrão. São itens do catálogo
que você pode arrastar para a barra.
