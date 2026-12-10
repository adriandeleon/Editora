---
title: Diff e merge
description: "Revisões de arquivos, pastas, patches e do Git; resultados editáveis; ações por bloco; e resolução de merge em três vias."
source: 734d5d8b4c11
---

O Editora tem um visualizador de diff e um resolvedor de conflitos de merge
integrados. As comparações baseadas no Git precisam do [Git](/docs/git)
ativado; comparar dois arquivos quaisquer, não.

## Visualizador de diff

Compare arquivos em uma aba própria, **lado a lado** ou **unificado**, com
fundos por linha, ênfase nas palavras dentro da linha, faixas de alteração entre
blocos relacionados e uma visão geral do documento inteiro na borda direita.

![Um diff lado a lado de Themes.java, HEAD à esquerda e a árvore de trabalho à direita, com uma linha alterada destacada, ênfase por palavra dentro dela e as linhas sem alterações recolhidas](/screenshots/features/diff-merge.png "O visualizador de diff, lado a lado, com as linhas sem alterações recolhidas.")

| Comparar | Comando | Tecla do Emacs |
| --- | --- | --- |
| Com HEAD | `diff.vsHead` | `C-x v =` |
| Com um commit | `diff.vsCommit` | (paleta) |
| Com um ramo | `diff.vsBranch` | (paleta) |
| Com uma etiqueta | `diff.vsTag` | (paleta) |
| Com outro arquivo | `diff.compareWith` | (paleta) |
| A área de transferência ou um texto vazio com o arquivo ativo | `diff.compareClipboard` / `diff.compareBlank` | (paleta) |
| Duas pastas, recursivamente | `diff.compareDirectories` | (paleta) |
| Todas as alterações preparadas | `diff.reviewStaged` | (paleta / janela Commit) |
| Todas as alterações não preparadas e não rastreadas | `diff.reviewUnstaged` | (paleta / janela Commit) |
| Abrir um `.patch`/`.diff` no visualizador | `diff.openPatchFile` | (paleta) |

Os outros mapas de teclas não associam nenhum destes por padrão; a
[referência de atalhos](/keybindings) lista todos os mapas de teclas.

Quando um arquivo está aberto, o seu texto ao vivo (talvez não salvo) é usado
como o lado de trabalho. Um arquivo `.patch`/`.diff` unificado abre como uma
única revisão de vários arquivos navegável, com status e estatísticas por
arquivo, e cada bloco traz os números de linha que o seu cabeçalho indica, então
um bloco na linha 500 é numerado a partir de 500 e o intervalo entre dois blocos
fica visível. As revisões do Git oferecem a mesma navegação por todos os
arquivos preparados ou da árvore de trabalho. Os diffs abertos **se atualizam ao
vivo** quando os arquivos por trás deles mudam no disco ou depois de uma
alteração do Git, como um commit, um stage ou um checkout, preservando a
alteração selecionada, as posições de rolagem, o lado com foco e o divisor da
lista de arquivos.

Os controles da comparação podem ignorar espaços ou maiúsculas/minúsculas, usar
o alinhamento inteligente de linhas, recolher o contexto sem alterações, quebrar
as linhas longas, mudar a disposição, trocar os lados e exportar um patch.
Entradas binárias e muito grandes se reduzem a metadados seguros ou a
comparações de linhas limitadas, em vez de serem decodificadas ou exibidas como
texto comum, e essas comparações reduzidas ficam somente leitura. Em um bloco de
linhas reescritas, as linhas removidas vêm primeiro e as que as substituem
depois, com ou sem alinhamento inteligente.

Os controles também são comandos, que agem sobre o diff em que o teclado está:

| Ação | Comando |
| --- | --- |
| Comparar os espaços exatamente, aparados ou não compará-los | `diff.cycleWhitespace` |
| Recolher ou mostrar as linhas sem alterações | `diff.toggleCollapseContext` |
| Quebrar as linhas longas | `diff.toggleWrapLines` |
| Marcar as palavras alteradas dentro das linhas alteradas | `diff.toggleWordHighlight` |
| Arquivo seguinte / anterior de uma revisão de patch ou de pasta | `diff.nextFile` / `diff.previousFile` |
| Abrir o arquivo na linha alterada do cursor | `diff.openLineInEditor` |
| Exportar a comparação como patch | `diff.exportPatch` |

**Exportar patch…** salva a comparação atual como um arquivo `.patch`
unificado. O patch mantém os finais de linha de cada lado, então um patch feito
a partir de um arquivo com finais do Windows (CRLF) se aplica a esse arquivo, e
preserva a falta de uma quebra de linha final em qualquer um dos lados
alterados. Um arquivo em uma codificação de um byte, como Latin-1 ou
Windows-1252, recebe o patch nessa codificação; caso contrário, o patch é UTF-8.
O patch é calculado em segundo plano, e dois textos que quase não têm nada em
comum são gravados como um único bloco. A exportação não fica disponível quando
um lado é binário ou grande demais para ser carregado.

Um `.patch`/`.diff` aberto para revisão pode ser aplicado a partir do
visualizador: **Diff: Aplicar o patch revisto à árvore de trabalho** (`diff.applyPatchToWorkingTree`)
ou **Diff: Aplicar o patch revisto ao índice** (`diff.applyPatchToIndex`).

Para criar um patch a partir das alterações preparadas, das não preparadas ou de
um commit, ou para aplicar um à árvore de trabalho ou ao índice, veja
[Patches do Git](/docs/git#patches).

### Inteligência de código em um diff

Quando um lado do diff é o seu arquivo (uma alteração da árvore de trabalho, ou
um arquivo comparado com HEAD, um ramo ou uma revisão), estes comandos
funcionam a partir desse lado, lado a lado:

- **Mostrar documentação (hover)** responde sobre o diff, no cursor.
- **Ir para a definição** e **Localizar referências** abrem o arquivo na linha
  e na coluna do cursor e são executados a partir dali.
- **Mostrar no mapa** (`projectMap.revealActiveFile`) mostra esse arquivo no
  Mapa do projeto.

Eles usam os seus atalhos de sempre e funcionam onde quer que o cursor esteja em
uma linha do seu arquivo: no lado dele, nas linhas sem alterações do outro lado
(são as mesmas linhas) e, na visão unificada, nas linhas sem alterações e nas
adicionadas.

Em uma linha que o seu arquivo não tem, como uma linha alterada da revisão ou
uma linha removida na visão unificada, **Mostrar documentação (hover)** e **Ir
para a definição** perguntam sobre a própria revisão. O Editora entrega o texto
da revisão ao servidor de linguagem do seu arquivo como um documento
temporário, ao lado do arquivo mas nunca gravado no disco, faz a pergunta e o
fecha de novo. Uma definição dentro da revisão leva o cursor do diff até lá;
uma definição em outro lugar abre como de costume. O servidor de linguagem do
arquivo precisa estar em execução (abra o arquivo uma vez, se não estiver), e uma
revisão grande demais para ele não é enviada. A maioria dos servidores responde
para um documento assim. O servidor Java só responde em uma pasta em que você
confia, onde carrega a sua build; nas demais, vê cada arquivo isoladamente. O gopls o lê como parte do pacote do arquivo, então por um momento
informa as declarações da revisão como declaradas duas vezes. O rust-analyzer
não dá resposta, porque o documento não faz parte do crate. **Localizar referências** e **Mostrar no mapa** dizem que a linha
não está no seu arquivo. Em um diff de duas revisões não há arquivo, e os
comandos funcionam como em qualquer outro lugar.

## Comparações de pastas

Clique com o botão direito em uma pasta na árvore do projeto para compará-la
recursivamente com HEAD, um ramo, uma etiqueta ou uma revisão escolhida.
`git.compareBranch` revisa todos os arquivos que diferem entre um ramo e o
atual, e o Git Log revisa um commit ou a diferença entre dois commits
selecionados (veja [Git Log](/docs/git#git-log)). Você também pode comparar
duas pastas quaisquer com
`editora --diff-ui DIR DIR`. A varredura roda em segundo plano, respeita as
regras de ignorar do Git nos dois lados, exclui `.git` e lista apenas os
arquivos alterados, só à esquerda ou só à direita, em uma revisão carregada sob
demanda.

`editora --diff-ui LEFT RIGHT` inicia um espaço de trabalho de comparação
isolado, sem restaurar uma sessão normal do Editora. Use o botão com a marca do
Editora na barra de ferramentas dele
(ou **Diff: Sair da janela só de diff**, `diff.exitDiffMode`) para restaurar a interface
completa sem fechar nem recarregar a comparação. Quando o Editora já está em
execução, a comparação abre em uma janela própria desse editor
(veja [Um editor, não dois](/docs/cli#one-editor-not-two)).

## Aplicar alterações

No lado editável, setas na margem permitem **aplicar as alterações bloco a
bloco**: uma seta simples em cada linha alterada e uma seta dupla no início de
um bloco inteiro. O botão **Aplicar todas as alterações** da barra de
ferramentas substitui o arquivo editável pelo outro lado por inteiro (depois de
uma confirmação). As comparações do Git também oferecem as ações Preparar,
Retirar e Reverter para o bloco ou a linha selecionados, além de Copiar bloco e
Abrir linha alterada no editor.

As aplicações passam por um buffer que pode ser desfeito, então **Desfazer** e
**Salvar** da barra de ferramentas agem sobre elas, e nada é gravado no disco
até você salvar. O lado editável depende da comparação (o arquivo de trabalho
para comparações com HEAD e com um commit, o seu arquivo local para Comparar
com). Os finais de linha e o estado da quebra de linha final são preservados, e
um conteúdo local desatualizado é recusado em vez de sobrescrito.

Em uma comparação local, **Editar resultado local** abre um rascunho do resultado, com realce de sintaxe, abaixo do diff. Editar o
rascunho refaz o diff depois de uma breve pausa; aplicá-lo altera o editor real
como uma única operação protegida e que pode ser desfeita. Ele nunca é salvo
implicitamente. Os rascunhos de resultado participam da proteção ao fechar abas
e janelas, então um resultado editado não pode sumir sem a mesma escolha entre
Salvar, Descartar e Cancelar que um buffer comum oferece. Blocos do Git ou do
índice desatualizados são recusados em vez de aplicados a uma árvore de
trabalho mais recente.

As mesmas ações funcionam pelo teclado:

| Ação | Comando |
| --- | --- |
| Aplicar a alteração do cursor, ou só a sua linha, ao arquivo local | `diff.applyChange` / `diff.applyLine` |
| Copiar a quebra de linha final do outro lado, ou a falta dela | `diff.applyFinalNewline` |
| Desfazer a última alteração aplicada | `diff.undoApplied` |
| Salvar o arquivo ao qual as alterações foram aplicadas | `diff.saveResult` |
| Preparar, retirar ou reverter só a linha do cursor | `diff.stageLine` / `diff.unstageLine` / `diff.revertLine` |
| Aplicar ou redefinir o resultado editado | `diff.applyResult` / `diff.resetResult` |

## Conflitos de merge

Quando o Git tem estágios do índice não mesclados, `merge.resolve` abre um
resolvedor em três vias que usa o ancestral comum, o nosso e o deles. Edições
independentes e idênticas se combinam automaticamente; as regiões divergentes
oferecem as escolhas Base, Nosso e Deles acima de um Resultado editável. A
aplicação pode ser desfeita e é protegida contra um buffer que tenha mudado
enquanto o resolvedor estava aberto. Depois que você edita o Resultado à mão,
escolher outra resolução não pode apagar essas edições em silêncio.

O resolvedor agrupa as alterações como o Git faz: edições em linhas vizinhas
são um só conflito, então toda região que o Git informou como conflito é
mostrada e nenhuma é combinada sem que você a veja. Cada conflito pode receber
**Aceitar o nosso**, **Aceitar o deles**, **Aceitar ambos** ou **Aceitar a
base**, e o cabeçalho conta quantos estão resolvidos. Um conflito que você deixa
sem resolver é gravado de volta exatamente como estava.

Se o arquivo difere do merge das três versões feito pelo Git, por exemplo
porque você já resolveu alguns conflitos à mão, o resolvedor trabalha a partir
dos marcadores de conflito que o arquivo ainda tem, e o que você resolveu
continua resolvido. Quando não consegue saber o que você quer, na maioria das
vezes porque o arquivo não tem mais marcadores e já parece resolvido, ele
pergunta: **Começar pelas versões do Git** mostra todos os conflitos de novo, e
aplicar esse resultado substitui o que o arquivo contém; **Usar os marcadores
do arquivo** é oferecido quando o arquivo ainda tem marcadores; Cancelar deixa
o arquivo como está.

Quando o arquivo é um dos arquivos em conflito do repositório e o resultado não
tem mais nenhum conflito, aplicá-lo também salva o arquivo e o prepara, o que o
remove do grupo Conflitos da janela Commit. Uma resolução parcial só é gravada
no buffer. A janela Commit é onde os arquivos em conflito são listados, com as
ações para manter um dos lados e Marcar como resolvido, e os controles
Continuar / Ignorar / Abortar da operação; veja
[Operações em andamento e conflitos](/docs/git#operations-in-progress-and-conflicts).
