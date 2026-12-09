---
title: Navegar e ler código
description: "Ir para a definição, referências, símbolos, hierarquia de chamadas e de tipos, documentação ao passar o ponteiro, ajuda de assinatura, dicas inline, lentes de código e diagnósticos de um servidor de linguagem."
source: f992b4dadda2
---

O que um [servidor de linguagem](/docs/lsp) acrescenta para você se orientar no código e lê-lo.

## Navegação

| Recurso | Comando | Tecla do Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Ir para a definição | `lsp.gotoDefinition` | `M-.` | CUA, Sublime Text, VS Code: F12; IntelliJ: Ctrl+B |
| Espiar definição | `lsp.peekDefinition` | (paleta) | VS Code: Alt+F12; IntelliJ: Ctrl+Shift+I |
| Ir para a definição em uma divisão | `lsp.gotoDefinitionInSplit` | (paleta) | — |
| Ir para a implementação | `lsp.gotoImplementation` | `C-c l i` | VS Code: Ctrl+F12; IntelliJ: Ctrl+Alt+B |
| Ir para a definição do tipo | `lsp.gotoTypeDefinition` | `C-c l d` | IntelliJ: Ctrl+Shift+B |
| Ir para a declaração | `lsp.gotoDeclaration` | (paleta) | — |
| Localizar referências | `lsp.findReferences` | `M-S-/` | CUA, VS Code: Shift+F12; IntelliJ: Alt+F7 |
| Ir para símbolo no espaço de trabalho | `lsp.gotoSymbol` | `M-g s` | Sublime Text: Ctrl+Shift+R; VS Code: Ctrl+T; IntelliJ: Ctrl+N |
| Hierarquia de chamadas | `lsp.callHierarchy` | `C-c l c` | IntelliJ: Ctrl+Alt+H |
| Hierarquia de tipos | `lsp.typeHierarchy` | `C-c l h` | IntelliJ: Ctrl+H |
| Próximo / anterior problema | `lsp.nextProblem`, `lsp.previousProblem` | `M-g M-n`, `M-g M-p` | CUA, Sublime Text, VS Code: F8; IntelliJ: F2 |
| Mostrar o problema no cursor | `lsp.problemAtCaret` | `C-c l e` | IntelliJ: Ctrl+F1 |

A coluna **Tecla do Emacs** é o mapa de teclas padrão do Emacs; **Outros mapas de teclas** traz
as combinações que os mapas de teclas CUA, Sublime Text, VS Code e IntelliJ IDEA associam (— onde
nenhum associa). No macOS, eles usam em geral ⌘ no lugar de Ctrl; a
[referência de atalhos](/keybindings) lista todos os mapas de teclas.

![Shelf.java com o cursor em discountFor e a janela de ferramentas Referências abaixo: 2 referências a discountFor em 2 arquivos, uma em Shelf.java em 48:41 com a sua linha, e uma em ShelfTest.java](/screenshots/docs/lsp-references.png "Localizar referências em um projeto Java, agrupadas por arquivo.")

Nas janelas de ferramentas Referências e Hierarquia, o menu de contexto de uma
linha (ou a tecla Menu, Shift+F10) tem Abrir e Copiar, e a tecla Copiar copia a
linha selecionada; os comandos são Referências: abrir referência / copiar linha
(`references.openSelected`, `references.copySelected`) e Hierarquia: abrir
declaração / copiar nome (`hierarchy.openSelected`, `hierarchy.copySelected`).

Os comandos de ir para, de referências e de documentação também ficam no menu de
contexto do editor enquanto um servidor está ativo, em um único submenu **LSP**,
e você pode fazer **Ctrl/Cmd-clique** em um símbolo para saltar para a sua
definição. **Ir para a implementação**
e **Ir para a definição do tipo** só entram nesse menu quando o servidor
os suporta, então ele nunca oferece uma entrada inútil. **Ir para o supermétodo** (menu
Navegar, e este submenu em Java) salta de qualquer ponto de um método, incluindo o
seu `@Override`
e o Javadoc, para o método que ele sobrescreve ou implementa. Isso inclui o
método de uma classe anônima, onde quer que a classe esteja escrita: em um método,
um campo, um inicializador ou uma constante de enum. A hierarquia de tipos
completa o que o servidor deixa passar, então o método default de uma interface
e um método que duas interfaces declaram têm ambos para onde ir; de dois em que
um sobrescreve o outro, o mais próximo é oferecido. Um método static ou private,
ou outra sobrecarga, não tem supermétodo. Em
uma lambda ele vai para o método da interface funcional, em um construtor para o
superconstrutor que ele chama (também através de `this(...)`), e de uma classe para os seus
supertipos, primeiro a superclasse e cada um nomeado pelo seu tipo (nunca
`java.lang.Object`, como no IntelliJ). Na própria classe anônima (no cabeçalho,
do nome do tipo até a sua `{`, ou em um campo dela) ele abre o tipo que a classe
instancia, também para um tipo aninhado escrito com `<>`, como
`new Outer.Mid.Sink<>() {…}` ou um `Map.Entry` importado. Um comentário logo acima de um
método, Javadoc ou `//`, conta como sendo do método. Vários destinos abrem um seletor,
e funciona do mesmo jeito em uma aba de código-fonte de biblioteca.

O submenu não muda quais ações um servidor contribui. Um
servidor completo oferece até oito. Agrupá-las mantém recortar, copiar, colar
e as sugestões de ortografia perto do topo do menu, e identifica entradas como
"Ir para a definição" como vindas do servidor de linguagem.

Quando uma implementação está no JDK ou em uma dependência, Ir para a
implementação lista todas as implementações em um seletor, cada uma com o seu
pacote e uma classe aninhada pelo seu próprio nome (`AbstractList.SubList`), e
abre a escolhida como código-fonte somente leitura.

**Localizar referências** e Ir para a implementação listam vários resultados em
uma janela de ferramentas navegável, **Referências** (`tool.references`), agrupados por arquivo com uma linha e
uma pré-visualização; um único resultado salta direto para lá. Quando o arquivo
tem uma aba aberta, a pré-visualização é a linha da referência com o realce de
sintaxe do editor, no tema de cores do editor ativo; para um arquivo sem aba, a
linha é lida do disco em segundo plano e preenchida um instante depois. O
cabeçalho de cada arquivo nomeia a sua pasta, para que dois `Main.java` em
pacotes diferentes possam ser distinguidos, o resumo nomeia o que foi pesquisado
("5 referências a area em 4 arquivos"), e uma referência
que escreve no símbolo (uma atribuição, `+=`, `++`) é marcada como **(escrita)**. A
própria declaração não é listada, então Localizar referências em um símbolo não
usado diz que não há nenhuma. Uma requisição que falha ou expira avisa isso em
vez de "Nenhuma referência".

**Ir para símbolo no espaço de trabalho** abre uma pesquisa ao vivo sobre todos
os símbolos do projeto, métodos incluídos, com os tipos do JDK e das bibliotecas
depois dos do próprio projeto, identificados pelo seu módulo ou jar. Onde o
servidor envia as correspondências à medida que as encontra (o Pyright faz
isso), a lista vai sendo preenchida enquanto a pesquisa ainda está em andamento,
e a linha para a qual você se moveu continua selecionada. Com um servidor Java em execução,
[Pesquisar em todos os lugares](/docs/navigation#search-everywhere) lista essas
classes de biblioteca também, na mesma ordem. Onde nenhum servidor está em
execução, o [índice de símbolos do projeto](/docs/code-navigation#go-to-symbol-in-project) próprio do Editora responde à
mesma pergunta.

**Espiar definição** mostra a definição sobre o editor em vez de levar você até
ela, deixando o seu lugar, a posição de rolagem e o número de abas como estavam;
Enter confirma o salto de verdade. **Ir para a definição em uma divisão** coloca a definição em
um novo grupo de editores ao lado do código que a referenciou. Ambos são tratados em
[Navegação no código](/docs/code-navigation).

**As definições dentro de bibliotecas também funcionam.** Uma definição Java que
está no JDK ou em uma dependência é buscada no servidor e aberta em uma aba
somente leitura, com realce, na declaração, não no início do seu Javadoc. Dentro
dessa aba o servidor de linguagem continua funcionando: Ir para a definição, a
documentação ao passar o ponteiro, Localizar referências
(que encontra as chamadas do seu projeto), Ir para a implementação, para a
definição do tipo e para a declaração, Espiar definição e as duas hierarquias,
seguindo para outra classe de biblioteca ou de volta ao seu próprio código.
Espiar definição em um membro de biblioteca mostra o seu código-fonte na janela
de espiar em vez de abrir uma aba.

**Hierarquia de chamadas e de tipos** abrem em uma janela de ferramentas
**Hierarquia**. A hierarquia de chamadas mostra quem chama o método sob o
cursor, ou o que ele chama (alterne com o botão
Chamadores / Chamados); um membro chamado mais de uma vez é uma só linha com a sua
contagem, como em `append(String) ×2`. A hierarquia de tipos mostra os
supertipos e subtipos de um tipo, e em uma interface abre nos subtipos, as suas
implementações. Cada nível é buscado no servidor à medida que você o expande, e
Enter ou um clique duplo salta para qualquer entrada, inclusive uma do JDK ou de
uma biblioteca.

**Próximo problema** e **Problema anterior** movem o cursor para o próximo erro
ou o erro anterior do arquivo, voltando ao início no fim (os seus avisos quando
não há erros), e dizem qual é; **Mostrar o problema no cursor** diz o problema
sob o cursor, ou o pior da sua linha. Em um arquivo de log eles percorrem os
avisos e erros dele (veja [o visualizador de logs](/docs/log-viewer)). Os mapas
de teclas CUA e Sublime os associam a F8 e Shift+F8, como o VS Code.

## Ler o código

| Recurso | Comando | Tecla do Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Documentação ao passar o ponteiro | `lsp.hover` | `C-c h` | VS Code: Ctrl+K Ctrl+I; IntelliJ: Ctrl+Q |
| Ajuda de assinatura | `lsp.signatureHelp` | `C-c l s` (também automática) | VS Code: Ctrl+Shift+Space; IntelliJ: Ctrl+P |
| Alternar dicas inline | `view.toggleInlayHints` | (paleta) | — |
| Alternar lentes de código | `view.toggleCodeLens` | (paleta) | — |

A **documentação ao passar o ponteiro** abre em uma janela flutuante no cursor. Uma documentação longa, como a
página de manual que o bash-language-server mostra para um comando como `ls`,
rola dentro de uma janela flutuante que não passa de uma parte da janela. **Page Down** e **Page Up** a
rolam pelo teclado (e `C-v` / `M-v` no mapa de teclas Emacs); Escape a fecha. Uma
página de manual ganha as suas 80 colunas completas.

![Uma janela flutuante de documentação sobre discountFor em Shelf.java mostrando a assinatura Discount com.example.shelf.Pricing.discountFor(Item item), o seu Javadoc e o seu parâmetro](/screenshots/docs/lsp-hover.png "Documentação ao passar o ponteiro: a assinatura e o Javadoc no cursor.")

A **ajuda de assinatura** mostra a lista de sobrecargas do servidor quando você digita `(` ou `,` em uma
chamada: a assinatura ativa com o parâmetro atual realçado, um contador de
sobrecargas *n/m* e a documentação da assinatura (em Java, o Javadoc do método,
começando pelo texto do próprio `@param` do parâmetro atual). Ela acompanha a sua digitação à medida que
os argumentos são inseridos, fica aberta em chamadas de várias linhas e permite
passar de uma sobrecarga a outra com `lsp.nextSignature` e `lsp.previousSignature`. Ela
fecha quando o cursor sai da chamada, com Escape ou ao rolar. Chamadas sem
argumentos já concluídas e referências de método não abrem uma janela de
assinatura irrelevante.

As **dicas inline** são as anotações de nome de parâmetro e de tipo inferido do
servidor, desenhadas em itálico cinza dentro da linha, na posição que descrevem. Elas ficam **desativadas por
padrão**; ative-as no cartão **Recursos do servidor de linguagem** de Configurações →
Conclusão de código ou com `Toggle Inlay Hints`. Uma dica mantém o espaço que o servidor
pede, então o tipo de uma lambda fica `String s ->`. Passar o ponteiro sobre uma dica mostra o que o
servidor diz dela (o rust-analyzer e o servidor TypeScript explicam um tipo
ali), e Ctrl-clique (Cmd-clique no macOS) em uma dica cujo tipo o servidor
localiza vai para a definição desse tipo. Uma dica que o servidor pode escrever no
código (o `: i32` do rust-analyzer depois de um `let`, as anotações de tipo do basedpyright)
avisa isso ao passar o ponteiro: dê um clique duplo e ela vira texto, como um só passo de desfazer. Por
padrão, uma dica de nome de parâmetro
aparece só onde o argumento é um literal; **LSP: Definir filtro de dicas inline**
(`lsp.setInlayHintMode`) alterna entre isso e dicas em todos os argumentos. As dicas de tipo nunca são filtradas; em Java
mostram o tipo inferido de um `var` e dos parâmetros de uma lambda. Argumentos
nomeados só por número (`List.of(e1: 1, e2: 2)`) não recebem dica. Elas não custam nada
enquanto estão desativadas. Nem todo servidor as fornece; o Pyright, por exemplo, não. Ativar as dicas
inline em um arquivo assim avisa na barra de status (*As dicas embutidas estão ativadas, mas
Pyright não fornece nenhuma para este arquivo.*), e **Definir filtro de dicas inline** diz que não há
nada para filtrar em vez de abrir a sua lista. Ativar **Exibir: Ativar/desativar
realce semântico** (`view.toggleSemanticHighlight`) dá o mesmo aviso
quando o servidor do arquivo não envia tokens semânticos, e o arquivo mantém as
cores da sua gramática.

As **lentes de código** são as contagens de referências e de implementações do servidor, desenhadas
depois de uma declaração (`3 references`, `2 implementations`). Uma lente se acende
sob o ponteiro, e um clique abre o que ela conta. Uma lente de referências sempre
abre a janela de ferramentas **Referências** com a primeira linha selecionada, também para uma
única referência e para `0 references`, que mostra a lista vazia. Uma
lente de implementações executa Ir para a implementação. Quando uma declaração tem
mais de uma lente, uma pequena lista pergunta qual delas. Elas ficam **desativadas por padrão**,
porque cada contagem é uma pesquisa no servidor; ative-as em Configurações → Conclusão
de código ("Lentes de código") ou com `view.toggleCodeLens` (**Exibir: Alternar lentes
de código**). Ativá-las em um arquivo cujo servidor não fornece nenhuma, como um arquivo
Python no Pyright, avisa na barra de status.

O **realce de ocorrências** não precisa de comando: deixe o cursor sobre um símbolo e
cada ocorrência no arquivo ganha um leve sombreado, com as escritas (atribuições) em tom
mais quente que as leituras. Ele é semântico e não textual, então um `x` local não
acende um campo `x` sem relação, e some no momento em que o cursor se move.

Os **diagnósticos** aparecem como sublinhados ondulados no texto, na janela de ferramentas **Problemas**
(`M-8`) e como marcas no minimapa e na barra de rolagem. Uma dica (o nível
"style" do ShellCheck, por exemplo) é desenhada como uma linha pontilhada fraca em vez de um sublinhado
ondulado completo, o código que o servidor marca como não usado, como uma variável que nada lê,
é desenhado esmaecido, e uma chamada que o servidor marca como obsoleta é riscada.
Essas marcas de não usado e de obsoleto não são listadas na janela Problemas nem
contadas pelo contador de problemas.

![Shelf.java com um sublinhado ondulado vermelho sob um erro de tipo na linha 44, um marcador vermelho na margem, o contador de problemas no canto superior direito do editor mostrando 1, e a janela de ferramentas Problemas abaixo: 1 problema em 1 arquivo, agrupado sob Java e Shelf.java](/screenshots/docs/lsp-problems.png "Diagnósticos: um sublinhado ondulado no editor, um contador no canto superior direito e a janela Problemas com a lista.")

O **contador de problemas** no canto superior direito do editor mostra os erros e
avisos do arquivo, e uma contagem discreta de notas (informações e dicas, como
os conselhos de aspas do ShellCheck). O visto verde significa que o servidor não
encontrou problema nenhum. Até o servidor ter
verificado o arquivo, ele diz **Analisando…** (em Java, até o projeto carregar,
e de novo depois de um reinício), e **Não verificado** quando o projeto do arquivo não
foi importado. As suas setas vão para o problema anterior e o próximo naquele
arquivo, notas incluídas, e clicar nas contagens mostra ou oculta Problemas. Enquanto
a janela Problemas está aberta, as suas setas e **Próximo problema** / **Problema
anterior** selecionam ali também o problema a que chegam, e o foco fica no
editor. Ele se oculta quando o painel de
código tem menos de 520 pixels de largura. Quando o cursor repousa em uma linha em que o
servidor pode **corrigir um erro**, uma **lâmpada** vermelha com um `!` aparece na
margem; uma âmbar marca outras ações rápidas, inclusive as correções de um aviso.
Clique nela para ver a lista que **Ações de código** (`C-c l a` no Emacs, `Ctrl+.` nos
outros mapas de teclas, e também `Alt+Enter` no IntelliJ) mostra, para a sua própria linha.
Refatorações, ações de código-fonte e Add Javadoc, que um servidor oferece quase
em toda parte, não acendem lâmpada, e a lâmpada some assim que você edita a sua linha. Em uma
divisão ela aparece só na vista em que você está digitando; uma aba à qual você volta a mantém;
e as suas cores vêm do tema do editor (em Summer Dark, Navy Dark, Fall
Dark e Blacky, cujo destaque é o amarelo dos marcadores, a lâmpada de ação rápida usa
a cor do texto). Ambas
podem ser desativadas em Configurações → Conclusão de código → Recursos do servidor de linguagem.
A **conclusão** é mesclada à
janela de [autocompletar](/docs/languages#autocomplete), que mantém todas as linhas que o
servidor envia (`os.` em Python lista todos os membros do módulo). Quando o
servidor não respondeu depois de 300 ms, como o Pyright pode não responder em um arquivo muito grande,
a janela mostra as linhas que o Editora tem sem ele, com **Aguardando Pyright…**
(ou o nome do servidor do arquivo) abaixo delas, e a resposta do servidor as substitui
quando chega. A janela de ferramentas **Estrutura**
monta o seu esboço a partir dos símbolos de documento do servidor, com tipos
reais, ícones por tipo e assinaturas de métodos. Um servidor que lista os seus símbolos
de forma plana, como o bash-language-server, tem-nos aninhados sob a função que
os contém, e uma variável atribuída várias vezes em um mesmo escopo é listada
uma vez. Em um `pom.xml`, o esboço nomeia o que o servidor XML lista só pelo
elemento: um `dependency`, `plugin`, `exclusion` ou `extension` pelo seu
`groupId:artifactId`, e um `profile`, `execution`, `repository` ou
`pluginRepository` pelo seu `id`, então cinco linhas "dependency" viram uma lista em que você consegue
escolher.

Cada linha da janela Problemas termina com o código da regra quando o servidor dá
um, por exemplo `[SC2086]` (mas não os ids numéricos de problema do jdtls, que não levam
a lugar nenhum). Clique com o botão direito em uma linha para **Abrir a documentação da regra**,
que abre a página da regra (o ShellCheck liga cada código à sua wiki), e
**Copiar código**, que coloca o código na área de transferência.

A conclusão Java reage imediatamente após o acesso a um membro e começa a conclusão
de identificadores após uma breve pausa. A sua janela de documentação mostra o Javadoc do item;
os tipos em **Excluídos de importação e conclusão (Java)** no cartão Recursos do servidor de linguagem (a lista do vscode-java,
`sun.*`, `com.sun.*`, `jdk.*` e afins, mais `java.awt.*` por padrão) não são
oferecidos, importados nem listados por Ir para símbolo e Pesquisar em todos os lugares; os métodos estáticos do JUnit e do Mockito
como `assertEquals` e `mock` são oferecidos sem importação, que
é então adicionada; e em um argumento ou atribuição ela também oferece uma cadeia de chamadas que
dá o tipo esperado, como `Collectors.toList()` dentro de `collect(`. A
lista compara o que você digita com o nome, não com a lista de parâmetros. Enter e Tab aceitam o item selecionado sem
inserir também uma nova linha ou indentação; listas de resultados completas filtram localmente,
e requisições obsoletas são canceladas enquanto você continua digitando. As sobrecargas continuam
distintas, os caracteres de confirmação e os intervalos do servidor são respeitados, e a conclusão
de métodos reaproveita os parênteses que já estão no arquivo antes de pedir a ajuda
de assinatura. As importações automáticas acompanham com segurança a digitação contínua e ficam agrupadas com
a conclusão para desfazer e refazer; uma resposta que já não pode ser reposicionada é
descartada em vez de mexer em texto mais novo.

A **conclusão por tipo** (Editar → Conclusão por tipo; Ctrl+Shift+Space nos
mapas de teclas IntelliJ) abre a lista só com o que serve ao tipo que o código espera
no cursor, e a barra de status nomeia esse tipo. O Editora lê o tipo de:

- uma declaração (`String s = `);
- uma atribuição, usando o tipo com que o nome foi declarado;
- `return`, usando o tipo de retorno do método;
- uma condição (`if (`, `while (`, depois de `&&`, `||` ou `!`), que espera
  `boolean`;
- o argumento de uma chamada, usando o parâmetro que a ajuda de assinatura mostra, em toda
  sobrecarga que a chamada possa ser: `System.out.println(` oferece um `int` além de um
  `char[]`, e a barra de status nomeia os outros tipos.

A variável de tipo de um método genérico assume o tipo que a linha declara, comparado
com o tipo de retorno do método: `List<String> l = List.of(` espera um `String`,
e `String[] a = names.toArray(` um `String[]`. Dentro do argumento de outra chamada
(`names.contains(requireNonNull(`) ela fica em aberto.

A lista mantém os campos, as variáveis e os métodos de um tipo adequado, `null` para
um objeto, e `true` e `false` para um booleano. Depois de `new`, ela mantém as
classes que implementam o tipo (`ArrayList` para um `List`). Uma classe sua
que implementa ou estende o tipo esperado também fica, porque o jdtls a classifica
como correspondência. Onde o código não espera nenhum tipo em particular, a lista completa abre e
a barra de status avisa.

As **sugestões em linha** (texto fantasma) vêm de um servidor que as ofereça, como
o servidor de linguagem do Copilot (LSP 3.18 `textDocument/inlineCompletion`). Depois de uma
breve pausa na digitação, a sugestão do servidor aparece em texto discreto no
cursor; uma que ocupa várias linhas mostra as outras linhas abaixo da linha do cursor,
por cima das linhas que estão ali, até ser aceita ou descartada. Nada dela está no
arquivo até você aceitá-la: o salvamento, o desfazer e os problemas não são afetados.

| Ação | Comando | Tecla |
| --- | --- | --- |
| Aceitar a sugestão | — | Tab |
| Descartá-la | — | Escape |
| Aceitar a próxima palavra dela | `edit.inlineCompletion.acceptWord` | Ctrl+Right (macOS: Option+Right) |
| Sugestão seguinte / anterior | `edit.inlineCompletion.next` / `.previous` | Alt+] / Alt+[ |
| Pedir agora | `edit.inlineCompletion` | Mapas de teclas VS Code: Alt+\ |
| Ativá-las ou desativá-las | `view.toggleInlineCompletion` | (paleta) |

Tab só aceita enquanto uma sugestão está visível; caso contrário, indenta, expande um
trecho ou pega a linha da lista de conclusão como antes. Com a lista de conclusão
aberta, a linha dela é enviada junto e a lista fica com Tab e Enter. O texto que você digita e que
corresponde à sugestão mantém o restante visível; qualquer outra coisa a descarta, e cada
tecla cancela a requisição em andamento. Uma sugestão aceita substitui o texto
que o servidor diz reescrever (um `)` fechado automaticamente, desenhado por cima enquanto o fantasma
aparece), expande como um trecho quando é um, e então executa o comando de
acompanhamento do servidor. No modo Vim ela aparece só no modo de inserção. Desative-as com
**Sugestões em linha (texto fantasma) do servidor de linguagem** em Configurações → Conclusão
de código; enquanto um servidor do arquivo as oferecer, elas substituem a
[conclusão em linha de IA](/docs/ai) ali.

A janela Problemas tem um seletor **Arquivos abertos / Projeto inteiro**
(`lsp.toggleProjectProblems`), mais um comando **Compilar projeto**
(`lsp.buildWorkspace`) que recompila o projeto Java e a preenche; ele avisa
quando a compilação encontrou erros. Com **Arquivos abertos** selecionado, os problemas vêm só
dos arquivos que você tem abertos, então um erro de compilação em um arquivo que você não tocou não é
listado. Arquivos abertos é o padrão, então a janela só lista mais quando você
pede. Com **Projeto inteiro** selecionado, salvar um arquivo Java executa uma
compilação incremental silenciosa, então um erro em um arquivo fechado some assim que a sua causa é corrigida.
Com Arquivos abertos, a mesma compilação é executada quando outro arquivo do projeto está aberto, nesta
janela ou em outra do mesmo projeto, então
um arquivo que chama um método que você acabou de renomear em outro lugar mostra o erro na hora.

Em Python, **Projeto inteiro** faz o Pyright verificar todos os arquivos Python do
projeto, abertos ou não, o que pode levar um tempo em um projeto grande; **Arquivos abertos**
faz ele verificar só os abertos. **Compilar projeto** em um arquivo Python passa
Problemas para Projeto inteiro e avisa na barra de status.

Um servidor de linguagem que informa o projeto inteiro sob pedido (os diagnósticos
de espaço de trabalho do LSP, oferecidos por servidores como basedpyright, vtsls e Roslyn) preenche
**Projeto inteiro** da mesma forma: os arquivos são listados à medida que o servidor os verifica,
um salvamento pede de novo o que ele mudou, e **Compilar projeto** em um dos seus arquivos
pede tudo de novo. Um arquivo aberto mantém os problemas que o servidor dá para o seu texto
atual. São listados no máximo 5.000 arquivos com problemas por servidor.

Os problemas do projeto e não de um arquivo, como uma versão do JDK que o build
espera e que a máquina não tem, são informados depois que um projeto Maven ou Gradle
é importado: ditos na linha de status e listados em Problemas em qualquer um dos
escopos.
