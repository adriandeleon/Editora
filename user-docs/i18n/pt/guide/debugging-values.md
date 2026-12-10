---
title: Passo a passo e inspeção de valores
description: "Avançar passo a passo, executar até o cursor e voltar passos; a árvore Variáveis, as inspeções, a avaliação de expressões e as formas de ver um valor."
source: 6388f083492c
---

Parte de [Depuração](/docs/debugging), que inicia uma sessão, descreve a janela Depurar e lista todos os comandos do depurador.

## Passo a passo

Passar por cima, Entrar e Sair movem o programa uma linha por vez, Continuar
o executa até o próximo ponto de interrupção, e Pausar o para onde ele está; as teclas deles estão
em [Comandos e menus](/docs/debugging#commands-and-menus).

### Forçar execução até o cursor

**Executar até o cursor** (`debug.runToCursor`) executa o programa até a linha do cursor
e para ali, a menos que um ponto de interrupção no caminho o pare antes.
**Forçar execução até o cursor** (`debug.forceRunToCursor`) executa até a linha do cursor como Executar até o cursor faz, mas nenhum
ponto de interrupção ou logpoint no caminho o para, em nenhum arquivo. Os pontos de interrupção de exceção
ainda param o programa. Os pontos de interrupção voltam na próxima parada, seja ela
qual for: a linha do cursor, uma exceção ou Pausar. As teclas dele são `C-c C-d S-u` no
mapa de teclas Emacs e Ctrl+Alt+F9 (⌥⌘F9 no macOS) no mapa de teclas IntelliJ IDEA;
ele também está em **Executar ▸ Passo a passo** e, enquanto o programa está em pausa, no
menu de contexto do editor.

Enquanto o programa está em pausa, apontar para um número de linha o transforma em uma seta,
e a dica dela indica a linha: clique nela para executar até essa linha, como Executar até o cursor
faz, ou Shift+clique para chegar lá passando por todos os pontos de interrupção no caminho, como Forçar
execução até o cursor faz.

### Saltar para a linha

**Saltar para a linha** move o programa para outra linha sem executar o código no
meio. Precisa de um depurador que consiga fazer isso: o debugpy do Python consegue. Os depuradores
de Java e JavaScript não conseguem, e Saltar para a linha então diz que não é suportado.

### Tempo dos passos

Depois de um passo ou de Continuar, o tempo que o programa rodou até parar aparece
em tom apagado depois da linha em que ele parou, como os PerfTips do Visual Studio mostram.
**Mostrar quanto demorou cada passo**, no topo de **Configurações → Depuração** (ativado por
padrão), desativa isso.

### Não entrar

**Não entrar**, em **Configurações → Depuração**, lista código que Entrar
pula: um passo que cai ali sai na hora. Uma entrada pode indicar:

- uma classe ou um pacote: `com.shop.util.*`
- um módulo: `requests`
- uma função: `fmt.*`, `std::*`
- um arquivo: `**/vendor/**`

`*` representa qualquer texto. Cada entrada vale para uma linguagem ou para todas, e
tem o seu próprio botão de ligar e desligar. **Adicionar…**, **Editar…** e **Remover** alteram a lista.

Para adicionar o código em que você está, clique com o botão direito em um quadro da pilha de chamadas e escolha
**Não entrar aqui…** (`debug.dontStepIntoFrame`, também em
**Executar ▸ Passo a passo**). Ele oferece o código do quadro como a linguagem dele o nomeia: a
classe em Java, o arquivo em Python (ou o pacote npm em JavaScript), o
pacote em Go e C#, ou o namespace externo em C++ e Rust.

Um ponto de interrupção dentro de código da lista ainda para. Os depuradores de Java, Python e
JavaScript, e os das outras linguagens da JVM, pulam o código eles mesmos;
com Go, Rust, C e C++ e os demais, o Editora sai de volta quando um passo
cai ali.

### Voltar passos

Em uma sessão que consegue executar o programa para trás, a janela Depurar tem mais dois
botões: **Passo atrás** (`debug.stepBack`) volta sobre a última instrução, com as
variáveis como estavam antes dela, e **Continuar para trás**
(`debug.reverseContinue`) executa para trás até o ponto de interrupção anterior, ou até onde
o programa foi gravado. Os dois também estão em **Executar ▸ Passo a passo** e,
na janela Depurar, nas teclas `b` e Shift+C. Ao contrário do
[Histórico de depuração](/docs/debugging-threads#debug-history), que mostra uma parada como ela foi sem mexer
no programa, estes movem o próprio programa para trás, e você pode avançar
de novo a partir dali.

Para C e C++ depurados com o **GDB** (**Depurador de C e C++** no
[cartão Rust, C e C++](/docs/c-cpp#debugging) de **Configurações → Depuração**), ative
**Gravar a execução** (`debug.toggleRecording`, um botão de alternância na janela Depurar
e em **Executar ▸ Passo a passo**) enquanto o programa está em pausa. O GDB grava o programa a partir dali, a linha de
estado da janela Depurar diz *a gravar*, e Passo atrás e Continuar para trás voltam sobre
o que rodou desde então. Execute de novo para parar de gravar. Gravar deixa o programa
muito mais lento, então ative logo antes da parte que você quer repetir, não
no início. O gravador do GDB não precisa de nada instalado, e grava até
200.000 instruções de máquina por padrão. Em uma sessão GDB, Passo atrás e
Continuar para trás aparecem desde o início, mas desativados até Gravar a execução
estar ligado.

Um depurador que diz que consegue voltar passos sozinho é usado como é: os botões
aparecem nas sessões dele, e Gravar a execução não é necessário. Em uma sessão que
não consegue executar para trás, os comandos ficam acinzentados na paleta de comandos e dizem
por quê.

## Inspecionar valores

A linha em que o programa está parado fica âmbar, com uma seta no gutter, e
é rolada para a vista abaixo de qualquer cabeçalho fixo. Os valores em linha aparecem só nas
linhas até a linha parada. Quando o servidor de linguagem do arquivo consegue dizer
quais valores pertencem a quais linhas (valores em linha do LSP, que o servidor C# Roslyn
oferece quando você o define como servidor C#; a maioria dos servidores ainda não oferece),
o Editora mostra os valores do servidor em vez do próprio palpite.
As expressões que ele nomeia só são mostradas quando avaliá-las não pode alterar o seu
programa. Passar o mouse sobre um nome mostra o valor dele assim que o
mouse para; nomes em comentários e strings são ignorados. **Depurar: Mostrar valor no
cursor** (`C-c C-d v`) faz o mesmo pelo teclado.

Um valor simples, como um número, aparece em uma linha. Um objeto, array ou
coleção aparece como uma árvore que abre com o primeiro nível expandido; expanda uma
linha para ver os campos ou elementos dela. Uma `String` Java mostra o texto inteiro,
quebrado, abaixo de uma linha que dá o comprimento dela, com um botão **Copiar valor**. Um
array grande vem uma página por vez: a última linha dele é "Mostrar mais N…". Clique com o botão direito em uma
linha para **Copiar valor**, **Adicionar às inspeções** e **Fixar na linha**, que
[fixa](#pinned-values) a expressão dela na linha para a qual o popup abriu; o menu
de um valor de uma linha tem Copiar valor e Fixar na linha. O popup fecha com Esc ou quando o mouse sai dele. Quando você o abre
com Mostrar valor no cursor, o teclado o controla enquanto ele está aberto:

| Tecla | Ação |
| --- | --- |
| Up / Down | Mover entre as linhas |
| Right | Expandir a linha |
| Left | Recolher a linha, ou ir para a linha mãe |
| Enter | Expandir ou recolher a linha, ou carregar a próxima página em "Mostrar mais N…" |
| Shift+Enter | Adicionar a expressão da linha às inspeções |
| Ctrl+C (⌘C no macOS) | Copiar o valor da linha |
| Esc | Fechar o popup |

Qualquer outra tecla fecha o popup e faz o que costuma fazer no editor. Quando o
popup foi aberto pelo mouse, qualquer tecla o fecha.

Emojis e outros caracteres fora do Plano Multilíngue Básico aparecem como
escritos nos valores de string Java: em Variáveis, nas inspeções, no popup de hover e nos
valores em linha. Resta um limite, por causa de um bug no depurador do servidor de linguagem
Java: uma string que uma avaliação monta, como `name + "!"`, e o
texto dentro de um resultado de `toString()` ainda podem mostrar esses caracteres embaralhados.

Depois de um passo ou de qualquer outra parada, um valor em Variáveis ou Inspeções que mudou
desde a parada anterior fica **destacado**: a linha dele ganha um tom e o valor fica em
negrito, mantendo as cores. Cada quadro é comparado com o que esse mesmo quadro
mostrava na parada anterior, então depois que você sai de uma chamada, as
variáveis do chamador são comparadas com o que eram antes da chamada. Uma variável que
não estava lá antes, como uma recém-declarada, não é destacada, e uma nova
sessão começa sem nada para comparar. Escolher outro quadro e voltar,
ou definir um valor, mantém os destaques da parada atual.

### A árvore Variáveis

Na árvore Variáveis, o menu de contexto tem **Copiar valor** (uma string é
copiada sem as aspas e os escapes), **Copiar nome**, **Copiar como expressão**,
**Adicionar às inspeções**, que adiciona a expressão inteira da linha, como
`order.items`, **Definir valor…**, **Ir para o código do tipo**,
[Ir para o índice…](#long-lists-and-arrays) em uma lista ou um array longo, em Java
[Parar quando o valor mudar](/docs/debugging-breakpoints#method-breakpoints-and-field-watchpoints) em um
campo, [Marcar objeto…](#marking-objects) em um objeto,
[Ver como](#viewing-a-string-as-json-xml-or-text) em uma string, e **Mostrar
números em hexadecimal**. Ctrl+C (⌘C no macOS) copia o valor selecionado, e Delete remove a
[inspeção](#watches) ou o resultado de avaliação selecionado.

**Copiar como expressão** copia o que dá o valor no código parado, como o
próprio depurador o nomeia: `items.get(0)` em Java ou `d['k']` em Python, em vez
de `items[0]`. Adicionar às inspeções, Definir valor e Ver como usam a mesma
expressão. **Ir para o código do tipo** abre a classe que o valor realmente tem, que
pode ser uma subclasse do tipo da variável, no seu código ou no do JDK; ele é
oferecido onde o servidor de linguagem do arquivo consegue encontrar um tipo pelo nome.

Cada um desses itens também é um comando que age sobre a linha selecionada, então pode
receber uma tecla em Configurações → Mapas de teclas: **Depurar: Copiar o valor selecionado**
(`debug.copySelectedValue`), **Depurar: Copiar o nome selecionado**
(`debug.copySelectedName`), **Depurar: Copiar a variável selecionada como expressão**
(`debug.copySelectedExpression`), **Depurar: Adicionar o selecionado às inspeções…**
(`debug.watchSelected`) e **Depurar: Ir para o código do tipo do valor selecionado**
(`debug.jumpToSelectedType`); os comandos dos outros itens são citados nas
seções abaixo.

Em Java, **Definir valor…** define diretamente um número, um booleano, um caractere ou uma String,
e uma variável `Integer`, record ou enum atribuindo o que você digita como
expressão, como `Color.RED`.

Em Java, um objeto cuja classe tem o próprio `toString()`, como um record, um
enum ou uma data, mostra esse texto depois do tipo, por exemplo
`Main$Point@17 "Point[x=3, y=4]"`, e ainda se expande nos campos dele. Um número
empacotado, como um `Integer`, mostra só o valor: `42`. Uma lambda aparece como
`lambda@19`. Variáveis, inspeções, valores em linha e o popup de hover mostram todos os
valores assim. Uma linha de Variáveis mostra no máximo 200 caracteres de um valor; Mostrar
valor e Copiar valor dão o texto inteiro.

Cada `toString()` é código do seu próprio programa, executado uma vez por objeto em cada parada,
então uma parada lhes dá 1,5 segundo no total. Uma linha cujo `toString()` não
respondeu até lá diz *(toString() ainda não carregado: clique para carregar)*, e carrega
quando você clica nela, pressiona Enter nela ou a expande. Depois de Pausar, os objetos aparecem como
`Type@id` com *(toString() indisponível após Pausa)*. Enquanto um `toString()`
não retorna, o depurador não aceita nenhum outro pedido, e a barra de status
avisa: espere, ou pressione Parar. **Mostrar valores de toString()** no cartão Java de
**Configurações → Depuração** (ativado por padrão) desativa essas chamadas: os objetos então
aparecem como `Type@id`, a partir da próxima sessão de depuração.

### Automáticas

Em cada parada, o fim da visualização Variáveis tem uma lista **Automáticas**, como o Visual
Studio tem: abra-a para ver os valores das variáveis e dos campos usados na
linha em que o programa parou e na linha anterior. Depois que você a abre, ela fica
aberta de parada em parada. Funciona com todo depurador que o Editora executa.

### Valores de retorno

Quando um passo sai de uma função, Variáveis mostra o que a função retornou,
primeiro nas variáveis locais do chamador, como `(return) name`. Isso funciona em Python, e em
Kotlin, Groovy e Clojure no próprio depurador JVM do Editora, para a função de que você
sai. O depurador do JavaScript mostra um "Return value" próprio.

### A pilha de chamadas

A lista de threads deixa de fora as threads de manutenção da própria JVM e coloca a
thread parada primeiro, marcada "(em pausa)". A [visualização de threads](/docs/debugging-threads#threads-view)
mostra todas as threads de uma vez. Depois que o programa termina, a linha de estado
mantém "Terminado com o código N".

Uma pilha profunda lista primeiro os 50 quadros do topo, depois uma linha como
*… mais 250 quadros (clique para mostrar)*: escolhê-la lista os quadros abaixo,
até 1.000 no total. Avançar passos continua rápido em uma recursão profunda ou em uma pilha de framework.

**Copiar pilha de chamadas**, no menu de contexto da pilha de chamadas, copia a pilha inteira
da thread mostrada como texto (os quadros ainda não listados são buscados antes), pronta para colar em um relatório de bug ou em um chat.
Ctrl+C (⌘C no macOS) na pilha de chamadas faz o mesmo. Os quadros recolhidos em uma só
linha também são copiados. O texto se parece com um stack trace Java: o nome da thread,
depois uma linha por quadro, o quadro do topo primeiro:

```text
Thread "main"
    at Main.total(Main.java:12)
    at Main.main(Main.java:5)
```

Um quadro sem arquivo de código-fonte é copiado só com o nome.

### Avaliar expressões

Enquanto o programa está em pausa, uma expressão pode ser avaliada no quadro
selecionado na pilha de chamadas, como no IntelliJ IDEA: no campo no topo de
Variáveis, em uma janela Avaliar, ou com Alt+clique no editor. Uma
expressão pode chamar um método, como `items.add(7)`, e a chamada roda no
seu programa. Depois de uma avaliação, Variáveis, inspeções e valores em linha são
buscados de novo, então uma atribuição como `count = 5` aparece na hora. Uma
expressão que lança uma exceção diz o que lançou, como *A expressão lançou
NullPointerException em length()*.

As expressões só são avaliadas em uma parada. Enquanto você olha uma parada anterior no
[Histórico de depuração](/docs/debugging-threads#debug-history), os campos dizem para voltar antes à parada
atual. Um passo pressionado enquanto uma avaliação roda é recusado, e a barra de status
diz por quê.

#### O campo de avaliação em Variáveis

As Variáveis da janela Depurar começam com um campo de avaliação. Digite uma expressão
e pressione Enter: o resultado dela é a primeira linha da árvore, e um objeto, lista
ou mapa abre abaixo dela, uma linha por campo ou elemento. Essas linhas funcionam como qualquer
outra linha de Variáveis, com **Definir valor…**, **Copiar valor**, **Copiar nome** e
**Adicionar às inspeções** no menu de contexto. O resultado fica até o
programa seguir em frente; **Remover o resultado**, no menu da linha do resultado, ou Delete nela,
o remove antes (`debug.clearResult`).

O botão ao lado do campo adiciona a expressão às [Inspeções](#watches), para você
acompanhá-la em cada parada (`debug.watchEvaluated`). **Depurar: Ir para o campo de avaliação**
(`debug.focusEvaluate`) coloca o teclado no campo de qualquer lugar.

#### A janela Avaliar

**Depurar: avaliar expressão** (`debug.evaluate`: Alt+F8 no mapa de teclas IntelliJ
IDEA, `C-c C-d x` no Emacs, e no menu de contexto do editor enquanto o
programa está em pausa) abre uma janela **Avaliar**. Ela abre com a seleção,
ou a expressão no cursor, pronta para avaliar ou para digitar por cima. A janela
não é modal: mantenha-a ao lado do editor enquanto avança passos, ou abra várias de
uma vez, cada uma com a sua própria expressão.

Enter, ou o botão **Avaliar**, mostra o resultado abaixo como uma árvore, que
abre como a de Variáveis, com Copiar valor, Copiar nome e Adicionar às inspeções
nas linhas. Uma falha mostra o motivo do depurador no lugar. A linha
ao lado dos botões, *Avalia em …*, indica o quadro em que a janela avalia,
com a linha e o arquivo dele. Enquanto o programa roda, a linha diz que ele não está em pausa e Avaliar fica
acinzentado. **Adicionar às inspeções** adiciona a expressão às Inspeções, e o
botão Histórico ao lado do campo (`debug.evaluateHistory`) lista as suas últimas expressões; escolha uma para colocá-la
de volta no campo. Esc ou **Fechar** fecha a janela. Depois que o programa segue
em frente, o último resultado ainda pode ser lido, mas não expandido; avalie de novo para a
nova parada.

Para digitar no campo de avaliação em Variáveis em vez disso, use
[Ir para o campo de avaliação](#the-evaluate-field-in-variables).

#### Digitar uma expressão

O campo de avaliação e o campo da janela Avaliar são pequenos editores de código:

- Eles são **realçados** na linguagem em que o programa está parado.
- Eles aceitam as teclas de movimento e de edição do seu **mapa de teclas**. No mapa de teclas Emacs
  isso é `C-a` e `C-e`, `M-f` e `M-b`, `C-d`, `C-k`, `M-d`, `M-DEL`,
  `C-w`, `M-w` e `C-y`, e `C-/` para desfazer.
- O **autocompletar** lista o que o depurador consegue completar: pressione Ctrl+Space, ou
  digite `.` (veja abaixo).
- Eles compartilham um só **histórico**, mantido entre sessões. Up e Down trazem de volta
  as expressões que você avaliou antes; no Emacs, `C-p` e `C-n` também, na
  primeira e na última linha, e `M-p` e `M-n` também.
- **Shift+Enter**, ou o botão de expandir ao lado do campo, o transforma em um fragmento
  de código de várias linhas, em que Enter inicia uma nova linha e **Ctrl+Enter**
  avalia.

Java e JavaScript dão o valor de um fragmento: `int x = 2; return x * 3;` em
Java, ou `let x = 2; x * 3` em JavaScript, mostra 6. Python executa um fragmento, mas
não mostra valor; avalie uma expressão sozinha para ver um.

Enquanto o programa está em pausa, o **autocompletar** funciona no
[campo de avaliação](#the-evaluate-field-in-variables) sobre Variáveis, na
[janela Avaliar](#the-evaluate-window), no campo de entrada do console de depuração, nos
prompts Adicionar inspeção e Editar inspeção, e na condição e na mensagem de log de um ponto de interrupção.
Pressione Ctrl+Space, ou digite `.`, para listar o que o depurador consegue completar no
quadro parado. Continue digitando para estreitar a lista, use Up e Down para se mover nela,
Enter ou Tab para inserir o item selecionado, e Esc para fechá-la. Em um campo que
avalia, Enter insere o item e ainda não avalia. Em uma mensagem de log, só a parte `{expression}` no cursor é completada.
Quando o programa não está em pausa, Ctrl+Space diz abaixo do campo que o
autocompletar precisa de uma pausa. A condição de um ponto de interrupção é completada no
quadro em que o programa está parado, não na própria linha do ponto de interrupção.

#### Avaliação rápida

Enquanto o programa está em pausa, dê **Alt+clique** em uma expressão no editor para
avaliá-la na hora. Clicar em um nome o avalia com os nomes antes dele, como
o hover faz: `order.total` para o `total` de `order.total`, e `order`
sozinho para `order`. Clicar no nome de um método inclui a chamada e os
argumentos dela, então em `get` de `list.get(i + 1)` ele executa `list.get(i + 1)`, o que
o hover nunca faz. Alt+clique dentro de uma seleção avalia a seleção
em vez disso. O valor aparece no mesmo
popup que um [hover](#inspecting-values), como uma árvore para um objeto, e uma
expressão que falha mostra o motivo do depurador. Ao contrário do hover, a Avaliação
rápida executa código, então uma chamada que ela avalia tem os seus efeitos. **Depurar: Avaliação
rápida no cursor** (`debug.quickEvaluate`) faz o mesmo pelo teclado,
para a seleção ou a expressão no cursor.

#### Tempo limite

Uma expressão que chama uma função que nunca retorna, em uma inspeção, no
console de depuração ou em um hover, prenderia o programa em pausa para sempre. Com o GDB e
o depurador do Python, a chamada é interrompida depois de um tempo limite: o programa fica
em pausa na mesma linha, e a próxima expressão é avaliada ali. Defina-o
com **Tempo limite** em **Avaliar expressões** em
**Configurações → Depuração**: 10 s por padrão, ou 5 s, 30 s, 60 s, 300 s, ou
**O de cada depurador**. Vale a partir da próxima sessão.

O CodeLLDB interrompe essa chamada em uma inspeção ou em um hover sozinho. Os depuradores de Java,
JavaScript e Go não têm limite a definir: depois de 30 segundos o Editora
para de esperar e diz que o programa ainda está executando a expressão.

### Inspeções

Uma inspeção é uma expressão avaliada em cada parada e listada em **Inspeções**
em Variáveis. Adicione uma com **Adicionar às inspeções** no menu de uma linha de Variáveis, com o
botão ao lado do [campo de avaliação](#the-evaluate-field-in-variables), com a
janela Avaliar, com o menu de contexto do editor em pausa (**Depurar: Adicionar
a expressão no cursor às inspeções…**, `debug.addWatchAtCaret`), ou com
*Depurar: adicionar observação* (`C-c C-d w`). Delete, ou **Depurar: Remover a inspeção selecionada**
(`debug.removeSelectedWatch`), remove a inspeção selecionada, e
[Desfazer a última remoção](/docs/undo-history#undo-last-removal) a coloca de volta no lugar dela, em pausa
ou não. **Editar inspeção…** (`debug.editSelectedWatch`) altera a expressão dela.

O menu de contexto de uma linha de inspeção tem:

- **Pausar inspeção**: a inspeção continua listada, marcada *(em pausa)*, mas não é
  avaliada a cada parada. Use para uma expressão lenta ou de que você
  precisa só de vez em quando. **Retomar inspeção** a avalia de novo em cada parada.
  Uma inspeção em pausa continua em pausa nas sessões seguintes. Os dois são
  `debug.pauseSelectedWatch`.
- **Avaliar uma vez** (`debug.evaluateSelectedWatchOnce`), em uma inspeção em pausa
  enquanto o programa está em pausa: a avalia para a parada mostrada, e ela continua
  em pausa.
- **Definir valor…**, enquanto o programa está em pausa e a inspeção tem um valor: dá
  um novo valor à expressão da inspeção, como uma variável, um campo ou um
  elemento. O prompt começa com o valor atual, e todas as inspeções e todos os valores
  mostrados são avaliados de novo em seguida. Python e JavaScript definem a própria
  expressão; Java, Go e C e C++ definem a variável que a inspeção nomeia, e o Java
  avalia uma atribuição para um campo como `o.n`.
- **Remover todas as inspeções**, também no cabeçalho Inspeções: remove todas as inspeções.

### Valores fixados

Um valor fixado é uma expressão guardada em uma linha e mostrada no fim dessa
linha em cada parada, como os DataTips fixados do Visual Studio e as inspeções
em linha do IntelliJ, para você acompanhá-la ao lado do código em vez de em Inspeções.

**Depurar: Fixar valor na linha** (`debug.pinValue`, em **Executar ▸ Depurador**) fixa a
seleção, ou a expressão no cursor, na linha do cursor. Sem nenhuma das duas,
ele pede uma expressão. Executá-lo de novo na mesma expressão a desafixa.
**Fixar na linha** no menu de contexto do [popup de valor](#inspecting-values),
mostrado como *Fixar `total` na linha 12*, fixa a expressão do popup na linha para a qual ele
abriu (`debug.pinShownValue`). Uma linha guarda no máximo quatro valores fixados. **Depurar: Retirar os valores fixados
na linha** (`debug.unpinLine`) remove todos os valores fixados na linha do cursor. A
barra de status diz o que foi fixado ou retirado, e
[Desfazer a última remoção](/docs/undo-history#undo-last-removal) coloca de volta um valor, ou os
valores de uma linha, que você retirou.

Em cada parada, e quando você escolhe outro quadro, todo valor fixado nos arquivos
abertos é avaliado no quadro selecionado e pintado depois dos valores que o
editor mostra sozinho, na cor de informação:

```
◆ total = 3  ·  items.size() = 2
```

Um valor é cortado em 60 caracteres. Um que não pode ser avaliado ali, como uma
variável fora do escopo, mostra *indisponível:* e a mensagem do depurador. Os
valores são limpos enquanto o programa roda e quando a sessão termina.

![Shelf.java em pausa na linha 52 em checkout, com total, subtotal e item.name() fixados na linha 54, a chave de fechamento do laço, que mostra ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook", e a janela Depurar abaixo com a pilha de chamadas e Variáveis](/screenshots/docs/debug-pinned-values.png "Três valores fixados em uma linha, avaliados na parada.")

Os valores fixados são mantidos quando nenhuma sessão roda, embora só apareçam enquanto o programa está
em pausa. Eles acompanham a linha deles conforme você edita acima dela, são salvos com os
pontos de interrupção do projeto, e voltam à linha deles quando o arquivo abre de novo.

### Filtrar Variáveis

O campo **Filtrar** ao lado do cabeçalho Variáveis estreita cada escopo às
variáveis cujo nome contém o que você digita, sem diferenciar maiúsculas e minúsculas: `id` mantém `id`,
`userId` e `ID_PREFIX`. As linhas que chegam depois, como a próxima página de um
escopo, são filtradas à medida que chegam. As inspeções nunca são filtradas. No campo, Esc
o limpa e Down entra na árvore Variáveis.

### Listas e arrays longos

Uma lista ou um array abre 100 elementos por vez em Variáveis e Inspeções; a última
linha diz *Mostrar mais N… (M restantes)*. Depois que uma lista ou um array com mais de
100 elementos está aberto, o menu de contexto dele tem **Ir para o índice…**
(`debug.goToSelectedIndex`), que pede
um índice de 0 até o último e mostra os elementos a partir dali, ainda 100 por
vez. O índice pode ser escrito `250`, `[250]`, `1_000` ou `1,000`. Ir para o
índice 0 volta ao início. Enquanto você olha uma parte de uma lista desse jeito,
os outros filhos dela, como os campos de uma lista Java, ficam de fora.

### Valores hexadecimais

**Depurar: mostrar números em hexadecimal** (`debug.toggleHex`), também em
**Executar ▸ Depurador** e como item marcável no menu de contexto da árvore Variáveis,
mostra
os valores inteiros em hexadecimal em Variáveis, nas inspeções, no popup de hover e nos valores
em linha, então `255` aparece como `0xff`. Execute de novo para voltar ao decimal. Os valores
são buscados de novo na hora, e a opção vale para as sessões seguintes até você
desativá-la ou sair do Editora. Alternar não marca todos os números como
[alterados](#inspecting-values).

O depurador formata os números: os depuradores de Java e Python formatam,
o de JavaScript não, então os números de um programa JavaScript ficam em decimal. O CodeLLDB
e o Delve também ignoram isso; [Mostrar valor como](#show-value-as) funciona com todo
depurador.

### Mostrar valor como

Clique com o botão direito em um número inteiro em Variáveis ou em uma inspeção e escolha **Mostrar valor como ▸
Decimal**, **Hexadecimal**, **Binário**, **Octal** ou **Carácter** para ver esse
único valor desse jeito, enquanto os outros ficam como estão. **Como o depurador o
mostra** volta ao normal.

- Um número negativo aparece como o complemento de dois para o tipo dele: `-42` como
  `int` é `0xffffffd6`. Um `char` mostra o código dele.
- Escolhido em um array ou em um objeto, vale para os números dentro dele, exceto
  um que tenha a sua própria escolha.
- A escolha vale na próxima parada e na próxima sessão, até a janela
  fechar.
- **Copiar valor** copia o que está sendo mostrado.
- Em um valor que não é número, o submenu fica acinzentado e diz por quê.

Funciona com todo depurador. O GDB e o Delve não dão o tipo de um valor, então com
eles um número negativo mantém o sinal, como `-0x2a`.

### Marcar objetos

**Marcar objeto…**, no menu de contexto de uma linha de Variáveis, de inspeção ou de
[resultado de avaliação](#evaluating-expressions) que mostra um objeto, dá
a esse objeto um rótulo seu, como o Mark Object do IntelliJ IDEA. O
prompt começa com o nome da linha; digite outro, de até 40 caracteres, e
pressione Enter. O rótulo então aparece entre colchetes antes do valor do objeto
onde quer que esse objeto apareça na sessão: em Variáveis, nas inspeções, nos resultados
de avaliação, no popup de valor e no [Histórico de depuração](/docs/debugging-threads#debug-history). Assim, quando o mesmo
objeto aparece em outra variável, um campo ou uma coleção, você sabe que
é o que você marcou. Em uma linha marcada o menu tem **Editar marca…** e
**Remover marca**, e depois que qualquer coisa foi marcada, **Remover todas as marcas**. **Depurar:
Marcar o objeto selecionado…** (`debug.markSelectedObject`) e **Depurar: Remover a marca
do objeto selecionado** (`debug.unmarkSelectedObject`) fazem isso na linha selecionada.

![Shelf.java em pausa na linha 48 em checkout, e as Variáveis da janela Depurar abaixo: a inspeção items.get(0) e a variável local item mostram as duas [pencil] Item@11 "Item[sku=A-1, name=Pencil, quantity=12, price=0.4]"](/screenshots/docs/debug-mark-object.png "O objeto marcado como pencil, reconhecido em uma inspeção e em uma variável.")

Um objeto é reconhecido pela identidade que o depurador mostra para ele, então Marcar
objeto é oferecido onde o depurador mostra uma: objetos Java (`Item@11`),
objetos Python com endereço (`<Box object at 0x7f…>`) e ponteiros em
código nativo, como C e C++. O depurador JavaScript não mostra identidade para
um objeto, então objetos JavaScript e TypeScript não podem ser marcados, nem
um número ou uma string.

As marcas pertencem à sessão de depuração. Elas ficam depois de Parar, então o Histórico de depuração
ainda as mostra, e são limpas quando o programa é depurado de novo, já que um
objeto de uma execução não é o mesmo objeto na seguinte. Um rótulo só mostra o
objeto; não pode ser usado em uma expressão. O *Referring
Objects* do IntelliJ IDEA não é oferecido: o depurador Java não tem como descobrir quais objetos
fazem referência a outro.

### Ver uma string como JSON, XML ou texto

**Ver como ▸ JSON**, **Ver como ▸ XML** e **Ver como ▸ Texto**, no
menu de contexto de uma linha de Variáveis, de inspeção ou de resultado de avaliação que contém uma
string, abrem o texto inteiro da string em uma aba somente leitura, para você recolher,
pesquisar e copiá-lo. JSON e XML são formatados e realçados; Texto o abre como
está. A aba recebe o nome da linha, como *order (JSON)*. Uma string que
não é JSON ou XML válido abre como texto, e a linha de status diz por quê, como
*Não é JSON válido, por isso é mostrado como texto: …*. Os três também são
`debug.viewSelectedAsJson`, `debug.viewSelectedAsXml` e
`debug.viewSelectedAsText`, para a linha selecionada.

![Uma aba somente leitura chamada order (JSON) mostrando a string formatada como JSON recuado, com lines, sku, qty e total, e a janela Depurar abaixo com Variáveis filtradas por order, cuja linha diz '{"customer":"Ada","lines":[{"sku":"A-1","qty":12},…'](/screenshots/docs/debug-view-as-json.png "Uma string JavaScript aberta com Ver como ▸ JSON.")

O texto é o da própria string, sem as aspas e os escapes que o depurador mostra,
e é buscado de novo inteiro enquanto o programa está em pausa, então uma string
longa que uma linha corta (o JavaScript mostra cerca de 1.000 caracteres) abre
completa. Em uma parada anterior no Histórico de depuração, abre o que essa parada guardou.
O XML é lido sem o DTD dele e sem carregar nada de fora do texto.

### Ver uma coleção como tabela

**Ver como tabela** (`debug.viewSelectedAsTable`), no menu de contexto de uma
linha de Variáveis, de inspeção ou de resultado de avaliação que contém uma lista, um array, um slice, um conjunto
ou um mapa, abre a coleção em
uma janela própria, como fazem o IntelliJ IDEA e o Visual Studio: uma linha para cada
elemento e uma coluna para cada campo dele, então uma lista de pedidos aparece como uma
tabela com os ids, clientes e totais. A primeira coluna é o índice do elemento,
ou a chave de um mapa; um elemento sem campos, como um número, mostra o
valor. As linhas do próprio depurador sob uma coleção, como as *special
variables* do Python ou o `length` de um array, ficam de fora.

- Clique no cabeçalho de uma coluna para ordenar por ela. Os números são ordenados pelo valor, então `10` vem
  depois de `9`.
- O campo **Filtrar linhas** mantém as linhas que mencionam o que você digita em qualquer
  célula.
- **Copiar** (Ctrl+C) coloca as linhas selecionadas, ou todas as linhas mostradas, na
  área de transferência como texto separado por tabulações, pronto para colar em uma planilha.
- **Abrir como CSV** (`debug.openTableAsCsv`) abre as linhas mostradas em uma
  aba [CSV](/docs/csv).
- **Atualizar** (`debug.refreshTable`) avalia a coleção de novo na
  parada atual e mostra o que ela contém agora; precisa do programa em pausa.

A tabela mantém os valores da parada em que foi aberta, e a nota dela diz isso,
como *12 elementos, tal como nesta parada*, para você avançar e comparar. Uma
coleção grande mostra os primeiros 1.000 elementos, e a nota diz quantos
existem. Cada coleção abre a sua própria janela. Os [renderizadores de tipos](#type-renderers)
valem para as células. Verificado com Python, Java e Go.

#### DataFrames e arrays numpy

Em um programa Python, o item se chama **Ver como DataFrame** em um
DataFrame ou Series do pandas, e **Ver como array** em um array numpy, como faz o visualizador
de dados do PyCharm. Ele abre as linhas dos dados, não os atributos do objeto:

- As colunas mantêm os nomes, e passar o mouse sobre o cabeçalho de uma coluna mostra o dtype dela.
  O cabeçalho da janela diz o tipo e o formato.
- Uma Series, ou um array de uma dimensão, é uma única coluna de valores. Os
  campos de um array estruturado são as colunas dele.
- Um array de mais dimensões é disposto como linhas da última dimensão, cada linha
  nomeada pelos índices antes dela, como `(1, 2)`.
- As primeiras 1.000 linhas aparecem; **Carregar mais** traz as 1.000 seguintes.

Filtrar, ordenar, Copiar e Abrir como CSV funcionam como em qualquer tabela, e Atualizar lê
as primeiras linhas de novo enquanto o programa está em pausa.

### Renderizadores de tipos

Um renderizador de tipo escolhe como o depurador mostra um valor de um tipo, como os
type renderers do IntelliJ IDEA e o natvis do Visual Studio: um `Money` como `12.50 EUR`
em vez de `Money@1f3a` e, quando expandido, os campos ou as expressões que
importam em vez de todos os campos. Os filhos do próprio depurador ficam sob uma última
linha, **[Raw View]**.

Clique com o botão direito em um valor em Variáveis e escolha **Personalizar a apresentação…**
(`debug.customizeSelectedRendering`) para criar um para o tipo desse valor, ou para alterar o que ele tem. O formulário tem:

- **Tipo:** o nome do tipo, preenchido a partir da linha, como `com.shop.Money`
  ou `Money`.
- **Linguagem:** a linguagem depurada a que ele se aplica, ou **Qualquer linguagem**.
- **Valor:** uma expressão para o valor mostrado na linha, como
  `this.amount + " " + this.currency`. Vazio mantém o do próprio depurador.
- **Filhos:** um `name = expression` por linha, como
  `owner = this.owner.name`. Vazio mantém os filhos do próprio depurador.
- **Ativado**, para manter um renderizador sem usá-lo.

As expressões são escritas na linguagem do programa depurado e avaliadas onde
ele parou, com `this` (ou `self`) para o valor. Um valor de uma subclasse tem o
próprio tipo, então um renderizador para `Item` não se aplica a um `SpecialItem`. Um valor
ou filho que não pode ser avaliado mantém o valor do depurador, ou mostra a
mensagem dele.

Os renderizadores ficam listados em **Configurações → Depuração → Renderizadores de tipos**, onde
**Adicionar…**, **Editar…** e **Remover** os gerenciam. Eles valem em Variáveis,
nas [inspeções](#watches), na [janela Avaliar](#the-evaluate-window), no popup de
hover e em [Ver como tabela](#viewing-a-collection-as-a-table). Uma inspeção ou
avaliação cuja expressão chama um método ou faz uma atribuição não é avaliada uma segunda
vez para o renderizador dela, então nunca roda duas vezes. Definir o valor de um
filho de um renderizador faz uma atribuição à expressão dele.

**Silenciar os renderizadores de tipos** (`debug.muteRenderers`), no menu de contexto da árvore Variáveis
e em **Executar ▸ Depurador**, mostra todos os valores como o depurador os dá;
execute de novo para religar os renderizadores. Verificado com Java, Python e
Go.
