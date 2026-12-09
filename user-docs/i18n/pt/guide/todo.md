---
title: Realce de TODO
description: "Realce TODO, FIXME e seus próprios padrões de regex no editor e reúna-os em uma janela de ferramentas."
source: 1b34f6e98c1a
---

O Editora realça **padrões no estilo TODO / FIXME** em todo lugar onde aparecem,
no estilo do IntelliJ, e os reúne em uma janela de ferramentas **TODO**. Vem
ativado por padrão.

![Um arquivo Java com comentários TODO realçados no editor e, abaixo, a janela de ferramentas TODO agrupada por arquivo](/screenshots/features/todo-highlighting.png "Comentários TODO realçados no editor e reunidos na janela de ferramentas TODO.")

## No editor e na janela de ferramentas

- As ocorrências são realçadas no próprio texto e listadas na janela de
  ferramentas **TODO** (`tool.todo`, `M-g o`), agrupadas por arquivo. Clique
  duas vezes em um resultado para ir até ele.
- Em uma janela de projeto, a janela de ferramentas varre a árvore do projeto,
  além de qualquer arquivo aberto fora dela. Ela ignora o que o `.gitignore` exclui, e toda
  pasta `node_modules`, enquanto **Excluir da pesquisa os ficheiros e pastas do
  .gitignore** estiver ativado (Configurações → Pesquisa).
- Na janela **Sem projeto**, a janela de ferramentas lista só a aba atual e
  acompanha suas edições. Ela fica oculta, botão da faixa lateral incluído,
  enquanto a aba não tem TODOs; um arquivo novo não salvo conta como sem
  nenhum. Se ela estava aberta quando foi ocultada, volta na próxima aba ou
  edição que tiver TODOs.
- As ocorrências também aparecem como **faixas de visão geral** sobre a barra
  de rolagem e na borda do minimapa, cada uma na cor do seu padrão. Clique em
  uma faixa para ir até ela; passe o mouse para ver a linha.

## Padrões

Configure os padrões em **Configurações → TODO → Realce de TODO**. Cada linha
tem uma caixa de ativação, um nome, uma regex, um seletor de cor, **Aa**
(diferenciar maiúsculas e minúsculas) e um botão de remover. Seis vêm por
padrão, cada um com sua cor: **TODO**, **FIXME**, **HACK**, **NOTE**, **XXX** e
**DONE**. Adicione um rapidamente pela paleta com **TODO: adicionar padrão…**
(`todo.addPattern`).

- **Adicionar padrão** acrescenta uma linha vazia com o cursor no nome. Digite
  um nome como `BUG` e a regex é preenchida como `\bBUG\b`, o nome como palavra inteira.
  Enquanto a regex ainda for a do próprio nome, renomear o padrão também a
  altera; uma regex que você mesmo escreveu é deixada como está.
- Uma linha precisa de um nome e de uma regex. Um nome em branco, uma regex
  vazia ou uma regex inválida deixa o campo vermelho, com o motivo na dica, e
  não é salva até você corrigi-la.
- O botão de remover pergunta antes de excluir um padrão; **Cancelar** é o
  padrão.

## TODOs estruturados

Uma ocorrência pode levar uma etiqueta e uma prioridade depois da palavra-chave:

```
// TODO [auth] (high) fix token refresh
```

A forma é `KEYWORD [tag] (priority) description`. Só a palavra-chave é
obrigatória; a etiqueta e a prioridade são opcionais e vêm nessa ordem. Dois-pontos
logo depois da palavra-chave não atrapalham (`TODO: fix it`). A prioridade é uma de
`critical`, `high`, `medium` ou `low`, em maiúsculas ou minúsculas. Cada parte
tem sua própria cor, definida em **Configurações → TODO → Cores das partes TODO** ou com
`todo.setPartColor`.

O seletor **Agrupar por** da janela de ferramentas agrupa as ocorrências por
**Ficheiro**, **Prioridade**, **Etiqueta** ou **Palavra-chave**. Clique com o
botão direito em uma ocorrência para editá-la no seu código-fonte:
**Marcar como concluído** reescreve a palavra-chave como `DONE` (**Reabrir** desfaz isso),
**Prioridade** define ou remove a prioridade, e **Editar descrição…** altera o
texto. As mesmas ações agem sobre a ocorrência selecionada a partir da paleta:
`todo.markSelectedDone`, `todo.reopenSelected`, `todo.setSelectedPriority` e
`todo.editSelectedDescription`.

## Comandos

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Alternar a janela de ferramentas TODO | `tool.todo` | `M-g o` |
| Atualizar a varredura | `todo.refresh` | (paleta) |
| Adicionar um padrão | `todo.addPattern` | (paleta) |
| TODO seguinte / anterior | `todo.next` / `todo.previous` | `M-g ]` / `M-g [` |
| Definir a cor de uma parte | `todo.setPartColor` | (paleta) |

O realce roda fora da thread da interface e com debounce, e a varredura do
projeto é preguiçosa (só quando a janela de ferramentas está aberta ou é
atualizada), então continua leve. Sem um projeto, `tool.todo` e `todo.refresh` em uma aba sem TODOs
avisam na barra de status em vez de abrir uma janela vazia. Use
*Exibir: alternar realce de TODO* para desativá-lo.
