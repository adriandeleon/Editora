---
title: Macros de teclado
description: "Grave uma sequência de edições e repita-a, dê nome a macros e salve-as, e associe-as a teclas."
source: 93c381730e3f
---

O Editora grava e repete **macros de teclado**, no estilo do Emacs. A gravação captura
fielmente o fluxo intercalado de comandos invocados e de texto digitado literalmente, e
a repetição reproduz exatamente a mesma sequência, então a digitação repetida passa pelas mesmas
ajudas de fechamento automático e indentação automática que a digitação ao vivo.

## Gravar e repetir

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Iniciar a gravação | `macro.startRecording` | `F3` |
| Parar a gravação | `macro.stopRecording` | `F4` |
| Iniciar ou parar a gravação | `macro.toggleRecording` | (paleta) |
| Cancelar a gravação | `macro.cancelRecording` | (paleta) |
| Repetir a última macro | `macro.replayLast` | `C-x e` |
| Repetir N vezes | `macro.replayLastN` | (paleta) |

Os outros mapas de teclas associam um conjunto menor por padrão: **Ctrl+Shift+R** inicia ou
para uma gravação no mapa de teclas CUA, e **Ctrl+Shift+Q** repete a última macro
no mapa de teclas do Sublime Text. **Iniciar gravação**, **Parar gravação** e
**Repetir última** ficam no próprio menu **Ferramentas**; **Cancelar gravação**, **Repetir
última N vezes** e os comandos de macros salvas ficam no submenu **Macros**. Todo
comando de macro está na paleta de comandos e pode receber uma tecla em
[Configurações → Atalhos de teclado](/docs/keymaps).

Enquanto você grava, a barra de status mostra **● REC**; clique nele para parar. **Esc** (ou
`C-g` no mapa de teclas do Emacs) com o foco no documento cancela a gravação
e mantém a macro anterior. Uma gravação sem nada também deixa a
macro anterior no lugar.

### O que é gravado

- Os comandos que você invoca, por tecla, menu ou paleta.
- O texto que você digita, inclusive a digitação em vários cursores e o texto de um
  método de entrada.
- Teclas que agem em vez de digitar: Enter, Tab, Shift+Tab, Backspace, as setas,
  Escape. Elas são repetidas pelo mesmo caminho da tecla, então um Tab repetido
  expande um trecho ou indenta exatamente como faz ao vivo.
- **Prompts.** Texto e teclas digitados na barra de busca, em um prompt sobreposto ou em um
  seletor são gravados e repetidos nesse prompt. Gravar `C-s`, `foo`,
  Enter, Esc é repetido como uma busca por *foo*. Esc dentro de um prompt fecha o
  prompt e é gravado; não cancela a gravação.
- Um prefixo numérico: `C-u 5` seguido de uma tecla é gravado como foi digitado.

Cliques do mouse não são gravados, então mova o cursor com o teclado. Um comando
que abre um diálogo bloqueante não pode ser automatizado: o que você faz no diálogo
não é gravado, e uma repetição espera por você nesse passo. Os dois casos mostram uma dica na
barra de status enquanto você grava.

![Shelf.java enquanto uma macro é gravada: um comentário recém-digitado no fim de uma linha, A gravar macro… à esquerda da barra de status e um indicador vermelho REC à direita](/screenshots/docs/macro-recording.png "Enquanto você grava, a barra de status mostra REC; clique nele para parar.")

### Repetição

Uma repetição é **um único passo de desfazer**, assim como uma repetição com contagem: um único Desfazer
desfaz tudo o que ela fez. Informe uma contagem com **Macro: Repetir última N vezes**
ou com um argumento de prefixo (`C-u 50 C-x e`); a contagem é limitada a 10.000.

Uma repetição longa roda em fatias para que a janela continue respondendo. A barra de status
mostra o progresso (*A reproduzir macro… 120 de 500*), e **Esc** a interrompe. Quando
passos não puderam ser executados, a barra de status diz por quê: a digitação é ignorada em um
buffer somente leitura, e um passo cujo comando não existe é ignorado e nomeado.

## Salvar e reutilizar

| Ação | Comando |
| --- | --- |
| Nomear e salvar a última macro | `macro.nameAndSave` |
| Executar uma macro salva | `macro.runSaved` |
| Excluir uma macro salva | `macro.deleteSaved` |

![O prompt Macro: Nomear e guardar última sobre o editor com o nome mark-reviewed digitado, os botões Cancelar e Salvar, e Macro gravada (2 passos) na barra de status](/screenshots/docs/macro-save.png "Nomear e guardar última mantém a gravação sob um nome que você pode executar depois.")

As macros salvas persistem entre sessões (em `macros.json` na sua
[pasta de configuração](/docs/configuration)). Cada macro salva vira um comando próprio
da paleta, listado como **Macro: ‹nome›**, então você pode **associá-la a um atalho** em
[Configurações → Atalhos de teclado](/docs/keymaps) como qualquer outro comando. Salvar com um nome
que já está em uso pergunta antes de substituir, e excluir uma macro salva pergunta
antes e remove a sua associação de tecla.

**Configurações → Macros** lista as suas macros salvas, onde você pode renomear uma, editar
os seus passos, excluí-la ou atribuir o seu atalho. Os passos são editados por tipo: um
passo de comando com um seletor de comandos, um passo de texto como texto de várias linhas, e um passo de
tecla pressionando a tecla. Qualquer tecla pode ser um passo de tecla, inclusive Tab, Enter e Esc:
nesse campo, Esc é gravado e não fecha as Configurações. Um passo pode
ser marcado como digitado em um prompt em vez de no documento. **Mover para cima** e
**Mover para baixo** reordenam o passo selecionado, e **Remover passo** o exclui.

As suas edições são aplicadas quando você clica em **Salvar**, muda para outra macro ou fecha as
Configurações; **Reverter** as descarta. Duas macros não podem ter o mesmo nome: a página avisa
enquanto você digita, e a macro mantém o nome antigo. **Eliminar macro** pergunta antes,
com Cancelar como resposta padrão. Na linha **Atalho**, **Gravar** define o
atalho da macro e **Remover** o retira.

Uma macro pode executar outra macro salva como um dos seus passos. Uma macro que executaria
a si mesma, diretamente ou por meio de outra, para com uma mensagem.

`macros.json` é um arquivo versionado (versão 2). Cada macro é armazenada com um id
ao qual a sua associação de tecla se refere, então renomear uma macro mantém o seu atalho. Um arquivo
escrito por uma versão anterior do Editora é migrado na primeira leitura, e as associações de tecla
existentes são mantidas.

## Observações

Os ganchos de gravação ficam inertes quando você não está gravando, então não há custo
ocioso. As macros não fazem parte da [Sincronização de configurações](/docs/settings-sync). As suas
associações de tecla são sincronizadas com os seus outros atalhos, mas em um computador que não
tem a macro o atalho não faz nada.
