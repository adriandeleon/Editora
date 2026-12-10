---
title: EditorConfig
description: "O Editora respeita o .editorconfig de um projeto para indentação, fins de linha, charset e correções ao salvar."
source: ec6f2e534037
---

O Editora lê o [`.editorconfig`](https://editorconfig.org) de um projeto para que os seus
arquivos sigam as convenções do projeto sem ajustes arquivo por arquivo. Ele fica **ativado por
padrão**; alterne-o em **Configurações → Editor → Indentação** ou com *Exibir:
Alternar suporte a EditorConfig*.

## Como a resolução funciona

Quando você abre um arquivo, o Editora procura o `.editorconfig` mais próximo subindo pela
árvore de diretórios até chegar a um arquivo com `root = true`. Diretórios mais próximos prevalecem,
então uma configuração aninhada substitui a de um diretório pai.

Um arquivo em um [host remoto](/docs/remote) segue os arquivos `.editorconfig` acima
dele nesse host. Cada pasta custa uma ou duas idas e voltas, então o que foi lido ali é
guardado por um minuto: uma configuração alterada no host por outra coisa chega aos
arquivos abertos dentro desse minuto, e uma que você salva no Editora chega a eles na hora.

## Chaves suportadas

| Chave | Efeito |
| --- | --- |
| `indent_style`, `indent_size`, `tab_width` | A indentação de Tab e Enter, e a indentação de [arquivos novos criados a partir de modelos](/docs/snippets-templates#file-templates) |
| `end_of_line` | LF / CRLF / CR, preservado ao salvar |
| `charset` | utf-8, utf-8-bom, latin1, utf-16le/be, preservado ao ler e ao salvar |
| `max_line_length` | Define a primeira régua; `off` oculta todas |
| `trim_trailing_whitespace` | Remove espaços no fim das linhas ao salvar |
| `insert_final_newline` | Garante uma quebra de linha no fim ao salvar |

As correções ao salvar (remoção de espaços, quebra de linha final) e a conversão de codificação se aplicam quando
o arquivo é gravado, para que o que está no disco corresponda à configuração.

Quando uma regra `charset` faz um salvamento gravar o arquivo em outra codificação, ou
adiciona ou remove a sua marca de ordem de bytes, a mensagem de salvamento na barra de status
avisa: ela nomeia a codificação antiga, a nova e a regra `charset` que causou
a mudança. Ela também avisa quando `insert_final_newline = false` deixou quebras de linha
finais de fora.

Uma codificação que você mesmo escolhe com *Buffer: Reabrir com codificação…* ou *Buffer:
Salvar com codificação…* prevalece sobre `charset`: o Editora lê e grava esse arquivo na
codificação escolhida e a lembra para o arquivo. Veja
[Codificações de arquivo](/docs/workspace#file-encodings).

### Réguas e max_line_length

Um `max_line_length` substitui apenas a **primeira**
[régua](/docs/editing#whitespace-and-the-column-ruler), então as outras ficam onde
você as colocou (sem réguas definidas, ele adiciona uma), e `max_line_length = off`
oculta todas nos arquivos cobertos pela regra.

![Um arquivo notes.txt em uma pasta cujo .editorconfig define max_line_length = 40 e end_of_line = crlf para arquivos de texto: a régua fica na coluna 40 e a barra de status mostra EditorConfig e CRLF](/screenshots/docs/editorconfig.png "Um max_line_length de 40 move a primeira régua para a coluna 40; a barra de status mostra que o arquivo segue um .editorconfig e os seus fins de linha CRLF.")

## Arquivos com fins de linha mistos

Um arquivo que usa mais de um tipo de fim de linha (um arquivo CRLF com algumas linhas só com
LF, por exemplo) aparece na barra de status como **Misturados**, com o seu fim de linha
dominante entre parênteses: "Misturados (LF)". Isso vale com ou sem um
`.editorconfig`.

- **Salvá-lo sem editar grava o arquivo de volta byte a byte.** Nada
  é normalizado.
- **Salvar uma edição** grava o fim de linha dominante em todas as linhas. A barra de status
  avisa, e os bytes que o arquivo tinha antes são primeiro copiados para
  `line-ending-originals/` na [pasta de configuração](/docs/configuration), que
  guarda os últimos 30.
- Se o arquivo também contiver **dados binários**, reescrever as suas quebras de linha alteraria
  esses dados, então o salvamento pergunta antes (**Reescrever e salvar**).

## Scripts de shell

O Bash não consegue executar um script com fins de linha do Windows (CRLF), e uma marca de ordem de bytes (BOM)
UTF-8 no início de um script esconde a sua linha `#!` e passa a fazer
parte do primeiro comando. Por isso, os scripts de shell têm duas regras especiais:

- **Um script de shell mantém LF e nenhum BOM.** Em um buffer de shell, uma regra
  `end_of_line = crlf` (ou `cr`) e uma regra `charset = utf-8-bom` não são
  aplicadas, nem ao abrir nem ao salvar. Todas as outras regras continuam valendo. Arquivos de shell novos
  criados com [modelos e Arquivo: Novo arquivo de tipo…](/docs/snippets-templates) também são
  gravados com LF.
- **Um aviso oferece corrigir um script que os tenha.** Quando um script de shell abre
  com fins de linha CRLF ou com um BOM, uma barra acima do editor avisa, com
  **Converter para LF** (ou **Remover BOM**) e **Manter assim**. A ação converte
  o buffer para LF sem BOM, e o próximo salvamento o grava. O aviso é
  decidido de novo cada vez que o arquivo é carregado, então ele some quando o arquivo é
  corrigido.

Outros arquivos com fins de linha CRLF não são afetados. Para converter qualquer arquivo
manualmente, use **Buffer: Converter fim de linha (LF/CRLF)…**
(`buffer.convertLineEndings`).

## Sem um .editorconfig

A unidade de indentação normalmente é inferida para cada arquivo. Você pode forçá-la com uma preferência global
**Estilo de indentação** (Detectar do arquivo / Espaços / Tabulações) em **Configurações → Editor →
Indentação**, ou
com o comando *Editor: definir estilo de indentação…*. Com um `.editorconfig` presente, o seu
`indent_style` tem precedência sobre a preferência global.

O comando *EditorConfig: abrir arquivo ativo* (`editorConfig.openActive`, também o
segmento EditorConfig da barra de status) abre o `.editorconfig` que rege o
arquivo atual.
