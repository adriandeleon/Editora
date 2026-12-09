---
title: Mapas de teclas e atalhos
description: "Alterne entre cinco mapas de teclas embutidos e reatribua qualquer comando."
source: 9460edf453f0
---

O Editora é feito para o teclado, e cada ação é um comando, então a camada de
teclado é inteiramente sua para mudar.

## Os cinco mapas de teclas

O Editora vem com cinco mapas de teclas completos, que você escolhe em
**Configurações → Atalhos de teclado** ou com `keymap.select`:

- **Emacs** (padrão)
- **CUA**
- **Sublime Text**
- **VS Code**
- **IntelliJ IDEA**

Nenhum deles é modal: são mapas diferentes de atalhos para comandos sobre os
mesmos ids de comando, então trocar muda os aceleradores sem deixar nenhum
recurso inacessível. Para a edição modal do Vim, ative o
[Modo Vim](/docs/vim) sobre qualquer um deles. A troca é **imediata, sem
reiniciar**, e todas as dicas de atalho acompanham: a barra de menus, os menus
de clique direito e as listas suspensas, as dicas da barra de ferramentas e dos
botões, a paleta de comandos, as dicas das janelas de ferramentas e os atalhos
da página de boas-vindas. As dicas são escritas na notação do mapa de teclas e
da plataforma ativos: `Ctrl+Shift+P`, `⇧⌘P`, ou a notação do Emacs no mapa de
teclas Emacs.

Desfazer e alternar comentário também têm atalhos que podem ser digitados em
teclados nos quais `/` exige Shift: `C-x u`, `C-_` e Ctrl+Shift+7 desfazem no
mapa de teclas Emacs, e Ctrl+Shift+7 ou a barra do teclado numérico alternam um
comentário nos outros mapas de teclas.

No macOS, os mapas de teclas que não são o Emacs usam em geral ⌘ onde a
[referência de atalhos](/keybindings) mostra Ctrl. Alguns atalhos diferem além
do modificador, onde o macOS reserva o óbvio: Substituir é ⌥⌘F em vez de Ctrl+H
nos mapas de teclas CUA, Sublime Text e VS Code, por exemplo. A paleta de
comandos sempre mostra o atalho que vale na sua máquina. O Emacs usa Control em
todas as plataformas.

A notação do Emacs lê `C-` como Ctrl, `M-` como Alt (Option no macOS) e `S-`
como Shift, e um espaço separa os passos de uma sequência: `C-x C-s` é Ctrl+X,
depois Ctrl+S.

## Teclas que podem seguir um prefixo

Pressione a primeira tecla de uma sequência, como `C-x` no mapa de teclas Emacs
ou `Ctrl+K` no do VS Code, e espere um instante: um cartão na parte de baixo da
janela lista todas as teclas que podem vir em seguida, com o comando que cada
uma executa. Uma tecla que leva adiante, como `C-x v`, mostra quantos comandos
há por trás dela, e pressioná-la lista essas teclas por sua vez. A lista segue o
mapa de teclas em vigor e os seus próprios atalhos, se distribui em colunas
quando é longa e some assim que a sequência é executada ou cancelada.

O cartão nunca toma o teclado: a próxima tecla faz o que teria feito sem ele.
Uma sequência digitada rapidamente, como `C-x C-s`, termina antes de o cartão
aparecer, então ele nunca é exibido.

![Shelf.java depois de C-x no mapa de teclas Emacs: um cartão na parte de baixo da janela lista, em quatro colunas, todas as teclas que podem vir em seguida com seu comando, como C-s Save, C-f Find File…, o Other (Editor / Tool Window) e v +11 commands para uma tecla que leva adiante](/screenshots/docs/keymap-prefix-card.png "O cartão depois de C-x: cada próxima tecla e o comando que ela executa.")

## Menus e botões pelo teclado

**Ver: focar a barra de menus** (`view.focusMenuBar`) abre o primeiro menu, e
as setas percorrem a barra de menus a partir dali. Fica em F10 nos mapas de
teclas Emacs e IntelliJ IDEA e em Ctrl+Shift+F10 nos mapas CUA, VS Code e
Sublime Text, onde F10 avança o depurador. No macOS, a barra de menus é a do
sistema, então o comando diz para usar o atalho do próprio sistema.

A **tecla Menu** ou **Shift+F10** (também no macOS) abre o menu de clique
direito da linha selecionada em toda lista, árvore e tabela, naquela linha. Uma
linha de um menu de clique direito ou de uma lista suspensa mostra a tecla do
comando que executa, como faz a barra de menus, e uma linha que exclui, descarta,
reverte ou redefine algo é desenhada em vermelho.

Cada linha de um menu de clique direito e cada botão de um painel também é um
comando, então a paleta chega a ele e você pode lhe dar uma tecla em
[Reatribuir comandos](#rebinding-commands). Esse tipo de comando age sobre onde
o teclado está: a linha selecionada, o cartão ou a aba ativa. Sem nada ali, ou
em uma linha cujo menu não o ofereceria, a barra de status avisa e nada
acontece. A dica de um botão mostra a tecla do seu comando. Para as listas das
páginas de Configurações e das outras janelas, os comandos **Lista** fazem o que
o menu de uma linha faz: *Lista: Abrir*, *Lista: Copiar*, *Lista: Mudar o
nome…*, *Lista: Ativar ou desativar*, *Lista: Remover*, *Lista: Mover para
cima* e *Lista: Mover para baixo*.

Tab percorre o conteúdo de uma janela e pula a barra de ferramentas, as faixas
das janelas de ferramentas, os botões do cabeçalho de uma janela de ferramentas
e os botões de painel que um comando também executa; chegue a eles pelos seus
comandos, pela paleta ou pelos menus.

## Teclas em campos de texto

As teclas de edição do seu mapa de teclas também funcionam nos campos de texto
do Editora: o localizador de arquivos e todos os seletores e prompts, as barras
de busca do editor, os consoles, o terminal e os cartões do Mapa do projeto, e
os campos das caixas de diálogo. No mapa de teclas Emacs, isso é `C-a` e `C-e`,
`C-k` e `C-y`, e `M-DEL`, que apaga a palavra antes do cursor (uma pasta de
cada vez em um caminho); nos outros mapas de teclas, Ctrl+V, Ctrl+X, Ctrl+C e
Ctrl+Z (⌘ no macOS). Um campo continua tratando o próprio Enter, Tab e Esc.

## Teclas do depurador

Todos os mapas de teclas atribuem os comandos do depurador. Os do mapa de teclas
Emacs estão listados em [Depuração](/docs/debugging); além deles, `C-c C-d`
seguido de `r` reinicia, `v` mostra o valor no cursor, `x` avalia, `w` adiciona
uma inspeção, `l` lista os pontos de interrupção, `m` os silencia, `t` ativa ou
desativa o ponto de interrupção da linha do cursor, `1` alterna um ponto de
interrupção temporário, `s` entra de forma seletiva, `f` reinicia o frame e `h`
aplica as alterações de código. Com Shift, `C-c C-d S-u` executa até o cursor
passando por todos os pontos de interrupção, `C-c C-d S-a` se anexa de novo ao
último endereço e, em Java, `C-c C-d S-m` alterna um ponto de interrupção de
método, `C-c C-d S-w` um watchpoint de campo e `C-c C-d S-l` um
[ponto de interrupção de lambda](/docs/debugging-breakpoints#lambda-breakpoints).
Os outros mapas de teclas não têm teclas para pontos de interrupção de método e
watchpoints de campo.

Os mapas de teclas CUA e Sublime Text usam as teclas de função do VS Code:

| Tecla | Ação |
| --- | --- |
| F5 | Iniciar ou continuar |
| Shift+F5 | Parar |
| Ctrl+Shift+F5 | Reiniciar |
| F6 | Pausar (só no CUA: no Sublime Text, F6 é a verificação ortográfica) |
| F9 | Alternar ponto de interrupção |
| Shift+F9 | Alternar ponto de interrupção de lambda (Java) |
| F10 | Passar por cima |
| F11 | Entrar enquanto o programa está pausado; caso contrário, tela cheia |
| Shift+F11 | Sair |
| Ctrl+Shift+Y | Abrir a janela Depurar (⌘⇧Y no macOS) |

Como F11 só entra enquanto um programa está pausado, a tela cheia também tem
Ctrl+Alt+F nesses dois mapas de teclas (Ctrl+⌘F no macOS). O mapa de teclas
VS Code tem as mesmas teclas do depurador, com F11 sempre Entrar e
Ctrl+Shift+D (⌘⇧D) para a janela Depurar. Ele não tem tecla para tela cheia;
use **Janela ▸ Alternar tela cheia** ou a paleta.

O mapa de teclas IntelliJ IDEA acrescenta às suas teclas de depurador habituais
Ctrl+F5 Reiniciar, Alt+F8 Avaliar, Ctrl+Alt+F8 Mostrar valor no cursor,
Ctrl+Shift+F8 Pontos de interrupção, Ctrl+Alt+Shift+F8 Alternar ponto de
interrupção temporário (⌥⇧⌘F8 no macOS), Ctrl+Alt+F9 forçar execução até o
cursor (⌥⌘F9 no macOS), Shift+F7 Entrar de forma seletiva e Ctrl+F9 Aplicar
alterações de código.

Algumas teclas do depurador são as mesmas em todos os mapas de teclas. Enquanto
o programa está pausado, Ctrl+Space completa uma expressão no campo de
avaliação, na janela Avaliar, em um prompt de inspeção e na condição e na
mensagem de log de um ponto de interrupção, e digitar `.` abre a mesma lista.
Nos campos de avaliação, Shift+Enter começa um fragmento de várias linhas, que
Ctrl+Enter avalia; as teclas de edição do seu mapa de teclas também funcionam
ali. Alt+clique em uma expressão no editor a avalia
([Avaliação rápida](/docs/debugging-values#quick-evaluate)).
No popup de valor de Mostrar valor no cursor, as setas movem e expandem, Enter
expande uma linha ou carrega a próxima página, Shift+Enter adiciona a linha a
Inspeções, Ctrl+C (⌘C no macOS) copia seu valor e Esc fecha o popup. Veja
[Inspecionar valores](/docs/debugging-values#inspecting-values).

## Atalhos de Java

O mapa de teclas **IntelliJ IDEA** usa os atalhos do IntelliJ para as
ferramentas de Java:

| Atalho | Comando |
| --- | --- |
| Alt+Enter | Correções rápidas |
| Shift+F6 | Renomear |
| F2 / Shift+F2 | Problema seguinte / anterior |
| Ctrl+F1 | Mostrar o problema no cursor |
| Alt+Insert | Gerar (Novo na árvore do Projeto) |
| Ctrl+O / Ctrl+I | Sobrescrever / implementar métodos |
| Ctrl+Alt+L / Ctrl+Alt+O | Formatar / organizar imports |
| Ctrl+N, Ctrl+Alt+Shift+N | Ir para símbolo no espaço de trabalho |
| Ctrl+Alt+B / Ctrl+Shift+B | Ir para a implementação / definição de tipo |
| Ctrl+H / Ctrl+Alt+H | Hierarquia de tipos / de chamadas |
| Ctrl+P | Informações de parâmetros |
| Ctrl+Shift+I | Espiar a definição |
| Ctrl+Shift+T | Arquivo relacionado (teste ⇄ classe) |
| Ctrl+Alt+V / C / F / M / P / N | Extrair variável / constante / campo / método, introduzir parâmetro, inline |
| F6 / Ctrl+F6 | Mover / alterar assinatura |
| Ctrl+Alt+Shift+T | Refatorar isto |
| Ctrl+Alt+T | Envolver com |
| Ctrl+J | Inserir trecho |
| Ctrl+Shift+Enter | Completar instrução |
| Ctrl+Shift+Space | Autocompletar por tipo (Smart Type) |
| Ctrl+Alt+Left / Right | Voltar / avançar |
| Ctrl+Shift+F10 | Executar o contexto no cursor: o teste no cursor (a classe acima da sua declaração), senão o `main` da classe, senão o arquivo |
| Ctrl+U | Ir para o método da superclasse |
| Ctrl+Alt+Shift+C | Copiar o nome totalmente qualificado (o Copy Reference do IntelliJ) |
| Ctrl+Alt+F7 | Localizar usos |
| Ctrl+Shift+= / Ctrl+Shift+- (também no teclado numérico) | Expandir todas / recolher todas as dobras |

Então, nesse mapa de teclas, F2 não é Renomear (Shift+F6 é), e Alt+Insert é
Novo só na árvore do Projeto; Novo arquivo em outros lugares é Ctrl+Alt+Insert.
No macOS, o mapa de teclas segue o do IntelliJ: ⌘N é Gerar no editor e Novo na
árvore do Projeto, Novo arquivo é ⌃⌘N, ⌃I é Sobrescrever/implementar métodos, ⌘J
é Inserir trecho, ⌃⇧R executa o contexto no cursor, ⌘U vai para o método da
superclasse, ⌘⇧= / ⌘⇧- expandem e recolhem todas as dobras, e ⌘[ / ⌘] voltam e
avançam. O zoom do texto mantém Ctrl+= / Ctrl+- (⌘= / ⌘-). A paleta de comandos
também encontra os comandos pelos nomes que o IntelliJ e o VS Code dão a eles:
**Optimize Imports**, **Show Context Actions**, **Reformat Code**, **Find
Usages**, **Go to Test**, **Copy Reference**, **Show Call Hierarchy**, **Find
Action**, **Super Method** e outros; digitado por inteiro, esse nome vem
primeiro. Os menus nesse mapa de teclas mostram Alt+Enter para Ações de código.
O mapa de teclas **VS Code** atribui Ctrl+F12 Ir para a implementação, Alt+F12
Espiar a definição, Ctrl+T Ir para símbolo no espaço de trabalho, Shift+Alt+F
Formatar documento, Shift+Alt+O Organizar imports e Ctrl+Shift+Space Ajuda de
assinatura (⌘F12, ⌥F12, ⌘T, ⇧⌥F, ⇧⌥O e ⇧⌘Space no macOS). O mapa de teclas
**CUA** tem as mesmas teclas de servidor de linguagem do VS Code: F2 Renomear,
F12 Ir para a definição, Shift+F12 Localizar referências, Ctrl+. Ações de código
(⌘. no macOS) e Shift+Alt+F Formatar documento. Ctrl+Space abre a lista de
autocompletar em todos os mapas de teclas menos no Emacs, onde define a marca e
`C-M-i` ou `M-/` completa. O **Sublime Text** acrescenta Ctrl+Shift+R Ir para
símbolo no espaço de trabalho (⌘⇧R) e Shift+Alt+F Formatar documento. O mapa de
teclas padrão **Emacs** reúne os comandos de servidor de linguagem sob um
prefixo `C-c l` (`C-c l a` ações de código, `C-c l g` gerar, `C-c l t`
refatorar isto, `C-c l r` renomear, `C-c l f` formatar, `C-c l o` organizar
imports, `C-c l e` problema no cursor, `C-c l u` desfazer a última refatoração,
e outros), `M-g s` para Ir para símbolo no espaço de trabalho, com `M-g M-n` /
`M-g M-p` para o problema seguinte e anterior e `M-,` / `C-M-,` para voltar e
avançar. Todos os mapas de teclas atribuem Voltar e Avançar. A página
[Atalhos de teclado](/keybindings) lista todos eles.

## Reatribuir comandos

A página **Configurações → Atalhos de teclado** lista todos os comandos com seu
atalho atual. **Ajuda → Atalhos de teclado** (`help.keyboardShortcuts`,
*Atalhos de teclado* na paleta) a abre de qualquer lugar. Clique em uma linha,
ou vá até ela com as setas e pressione Enter, para mostrar seus botões:

- **Gravar** captura um novo atalho. Sequências de várias teclas como `C-x C-s`
  funcionam. O campo mostra o atalho na notação do mapa de teclas ativo
  (`Ctrl+Shift+K`, `⇧⌘K`, ou `C-S-k` no mapa de teclas Emacs), assim como a
  pergunta sobre um atalho em conflito e a mensagem da barra de status. Enter o
  salva e Esc cancela.
- **Redefinir** restaura o atalho padrão daquele comando. Se outro comando
  tiver pegado esse atalho, o Editora pergunta antes, porque o outro comando o
  perde.
- **Remover** desfaz a atribuição do comando. Delete ou Backspace em uma linha
  faz o mesmo. Um atalho que você removeu ou redefiniu volta com
  [Editar: Desfazer a última remoção](/docs/undo-history#undo-last-removal).
- **Redefinir todos os atalhos** limpa todas as substituições do mapa de teclas
  em uso. As substituições feitas em outro mapa de teclas ficam com esse mapa.

Um atalho não pode começar com uma tecla que digita um caractere, como uma
letra, um dígito, uma pontuação ou Space sem nenhum modificador além de Shift.
Atribuída, essa tecla executaria o comando em todo lugar onde você digita, então
o Editora a recusa e pede que você acrescente Ctrl, Alt ou outro modificador.
Quando um novo atalho colide com atribuições existentes, o Editora as lista e
pergunta antes de atribuí-lo.

![As Configurações na página Atalhos de teclado: o menu de mapa de teclas em Emacs e, abaixo dele, uma lista filtrável de todos os comandos com seu atalho ou Não atribuído](/screenshots/docs/settings-keymaps.png "Configurações → Atalhos de teclado: escolha um mapa de teclas e reatribua qualquer comando na lista abaixo.")

O campo **Filtrar comandos…** corresponde a cada palavra que você digita, em
qualquer ordem, então `save file` encontra **Arquivo: Salvar**. Você também pode
digitar um atalho em qualquer notação: `Ctrl+S`, `C-s`, `⇧⌘S` ou uma sequência
como `Ctrl+K Ctrl+W` lista os comandos desse atalho, escrito como o mapa de
teclas ativo o escreve.

As alterações valem na hora em todas as janelas. Suas substituições ficam
salvas em `settings.json` (o nome do `keymap` mais as entradas por comando) e se
sobrepõem ao mapa de teclas ativo, então você só guarda o que muda. As
substituições são mantidas **por mapa de teclas**: trocar de mapa de teclas não
desfaz atribuições de teclas não relacionadas, e voltar restaura as
reatribuições que você fez ali. Os atalhos de comandos que nenhum mapa de teclas
atribui por padrão (macros salvas, ferramentas externas e configurações de
execução), por outro lado, acompanham você até o novo mapa de teclas. Quando o
novo mapa de teclas já usa esse atalho, ou o atalho entraria em conflito com um
dos atalhos dele, o atalho fica com o mapa de teclas em que foi criado e volta
quando você troca de volta.

Suas substituições são **um único conjunto para todos os sistemas
operacionais**. Em um mapa de teclas com uma forma para macOS (CUA, VS Code,
IntelliJ IDEA e Sublime Text), um atalho que você grava com Ctrl é usado com ⌘
em um Mac, e um atalho gravado com ⌘ em um Mac é usado com Ctrl no Windows e no
Linux. Os atalhos do mapa de teclas Emacs são os mesmos em todo lugar. Um atalho
que só um Mac consegue digitar (a tecla Control em um mapa de teclas que põe ⌘
onde os outros têm Ctrl, ou ⌘ no mapa de teclas Emacs) continua sendo só do
Mac, e o Windows e o Linux mantêm o atalho que tinham para esse comando. A
[Sincronização de configurações](/docs/settings-sync#shortcuts) pode levar suas
substituições, de todos os mapas de teclas, para seus outros computadores; o
mapa de teclas que cada um usa continua sendo dele.

## As páginas de referência

- A página [Comandos](/commands) lista todos os comandos agrupados por área, com
  sua descrição e o atalho padrão em cada mapa de teclas.
- A página [Atalhos de teclado](/keybindings) mostra as atribuições de cada mapa
  de teclas agrupadas por área, com uma aba por mapa de teclas.

## Modo Vim

O [Modo Vim](/docs/vim) (alfa) não é um sexto mapa de teclas, mas uma camada
sobre o que você escolher: o Vim fica com as teclas de que precisa, e os atalhos
do mapa de teclas fazem todo o resto. **Configurações → Atalhos de teclado →
Vim** o ativa e diz quais teclas Control vão para o Vim e quais para o mapa de
teclas.
