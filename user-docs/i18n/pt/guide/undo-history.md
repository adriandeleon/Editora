---
title: Histórico de desfazer
description: "Volte a qualquer ponto de verificação de edição recente da sessão e recupere edições não salvas depois de uma falha."
source: 23a070508669
---

O Editora mantém, durante a sessão, uma **linha do tempo de pontos de verificação** enquanto você edita, um para cada
rajada de digitação. Ela é mais detalhada que o
[Histórico local](/docs/local-history), baseado em salvamentos, e vale só para a sessão
(não é persistida, e fica desativada no modo de arquivo grande e para documentos com mais de um
milhão de caracteres).

![Um arquivo Python com o painel Histórico de desfazer à direita, listando pontos de verificação com data e hora, cada um com a linha que alterou](/screenshots/features/undo-history.png "O painel Histórico de desfazer: um ponto de verificação por rajada de digitação.")

São mantidos até **50** pontos de verificação, dentro de um orçamento de memória, o limite que for
atingido primeiro: um arquivo comum fica com todos os 50, um grande mantém menos. O orçamento
é compartilhado por **todos os arquivos abertos juntos** (64 milhões de caracteres), e os pontos de verificação
mais antigos saem primeiro. Fechar uma aba libera os seus pontos de verificação imediatamente.

O desfazer comum (**Editar: Desfazer**, `C-/` no mapa de teclas do Emacs, `Ctrl+Z` nos
outros, `Cmd+Z` no macOS) desfaz uma palavra ou uma linha por vez, não uma rajada inteira
de digitação. Um passo de desfazer termina depois de uma digitação que acaba em um espaço ou em uma quebra
de linha, depois de apagar passando por um espaço e depois de uma pausa de 400 milissegundos. Uma
colagem, um trecho ou uma formatação é um passo próprio.

O desfazer comum é limitado da mesma forma que os pontos de verificação: um documento mantém até
300 passos de desfazer, e os passos de desfazer de todos os documentos abertos juntos não guardam
mais de 64 milhões de caracteres de texto. Acima disso, o documento editado há mais tempo abre mão primeiro dos seus
passos mais antigos, e todo documento mantém pelo menos o seu passo mais recente. Fechar
uma aba libera os seus passos de desfazer na hora.

## O popup (recomendado)

`undoHistory.jump` (`M-g v` no mapa de teclas do Emacs) abre os pontos de verificação do buffer ativo em um
popup filtrável, cada um com uma prévia da linha do cursor e a hora em que foi capturado. Digite para
filtrar e escolha um para voltar àquele estado. O salto é uma única restauração
que pode ser desfeita, então você pode desfazê-lo (`edit.undo`).

![O popup Histórico de desfazer sobre shelf.py: um campo de filtro e cinco pontos de verificação, os mais novos primeiro, cada um com a linha que alterou e a hora em que foi capturado](/screenshots/docs/undo-history-popup.png "O popup Histórico de desfazer: escolha um ponto de verificação para voltar a ele.")

## A janela de ferramentas

A janela de ferramentas **Histórico de desfazer** (`M-g u`) mostra a mesma linha do tempo; dê um clique duplo
ou pressione Enter em um ponto de verificação para voltar a ele. O menu de botão direito de um ponto de verificação (ou a
tecla Menu, ou Shift+F10) tem **Restaurar este estado**, que também é o comando
**Histórico de desfazer: restaurar este estado** (`undoHistory.restoreSelected`). O seu botão na faixa lateral fica desativado por padrão
(o popup é o ponto de entrada principal); ative-o em **Configurações → Painéis**
ou com `tool.undoHistory`.

## Arquivos sem desfazer

Um arquivo com 200.000 linhas ou mais (ou 16 MB ou mais), ou com uma linha de um milhão de caracteres ou mais, abre no
[Modo Visualização](/docs/editing#read-only-and-view-mode) e, quando você ativa a edição, no
[modo de arquivo grande](/docs/troubleshooting#performance), que não mantém nenhum passo de desfazer.
A digitação ali não pode ser desfeita. Uma **edição em massa** é tratada de outro jeito,
porque altera texto que você não está vendo: Substituir em arquivos, uma transformação
de linhas, a saída de uma ferramenta externa, uma reescrita por IA, uma edição feita pelo agente de IA,
pelo servidor MCP ou por um plugin, uma edição do servidor de linguagem e a aplicação de uma alteração vinda de
um diff.

Antes de uma edição assim, o Editora salva o texto atual do arquivo, com as alterações não salvas
incluídas, no [Histórico local](/docs/local-history) como uma
revisão rotulada "Antes de ‹operação› (sem anular)", e a barra de status diz onde
está a cópia. A edição espera um momento até a cópia chegar ao disco. Se a
cópia não puder ser feita (o Histórico local está desativado, o arquivo não tem título, é remoto ou
criptografado, ou a gravação falha ou não termina a tempo), a edição **não é
aplicada** e a barra de status diz por quê.

## Recuperação após falha

Os passos de desfazer e os pontos de verificação ficam na memória. Para proteger o texto não salvo contra uma
falha, o Editora também mantém em disco uma **cópia de recuperação** de cada aba que tem
alterações não salvas, inclusive buffers sem título, em todas as janelas. As cópias ficam na
pasta `recovery/` da [pasta de configuração](/docs/configuration).

Uma cópia é gravada um ou dois segundos depois de uma pausa na digitação, e pelo menos
a cada dez segundos enquanto você continua digitando; documentos muito grandes são copiados com menos
frequência. Ela é removida quando você salva o arquivo, o reverte, o edita de volta ao texto
salvo ou fecha a aba. Um encerramento normal não deixa nenhuma para trás.
Os [Arquivos criptografados](/docs/encrypted-files) não recebem cópia de recuperação, para que o texto deles
nunca chegue ao disco sem criptografia.

### Depois de um encerramento anormal

Se o Editora não fechou normalmente (uma falha, um kill, um logout, uma queda de energia), a
próxima inicialização abre **Recuperar alterações não salvas**. Ela lista cada buffer guardado com o seu
nome, a sua localização e a hora em que a cópia foi feita, e marca os que exigem
cuidado:

- o arquivo **mudou no disco** desde que as edições foram feitas,
- o arquivo **não existe mais**, ou
- o arquivo é **remoto**.

| Botão | Efeito |
| --- | --- |
| **Restaurar tudo** (Enter), **Restaurar selecionados** | Abre o texto guardado em abas não salvas |
| **Descartar selecionados…**, **Descartar tudo…** | Exclui as cópias, depois de uma confirmação |
| **Decidir depois** (Escape) | Não altera nada; a lista é oferecida de novo na próxima inicialização |

**Restaurar nunca grava nos seus arquivos.** O texto abre em uma aba marcada como
não salva, com a codificação e os fins de linha do arquivo, e nada chega ao
disco até você salvar. Um arquivo restaurado que mudou no disco nesse meio-tempo é
tratado como qualquer outro arquivo que mudou por baixo de edições não salvas: o Editora avisa você
e pergunta antes que um salvamento o sobrescreva. Se o arquivo já estiver aberto com alterações
não salvas próprias, ou for um arquivo remoto cuja conexão não está aberta, o
texto recuperado abre em um buffer separado sem título.

`file.recoverUnsavedEdits` (**Arquivo: Recuperar alterações não salvas…**) reabre a lista
a qualquer momento.

### Limites e a configuração

- Um buffer com mais de **16 milhões de caracteres** não recebe cópia de recuperação. A barra de status
  avisa uma vez; salve o arquivo para manter as suas alterações.
- Abas que não são editores de texto (visualizações de imagem, hex, PDF, diff e merge), um
  log acompanhado e um arquivo carregado só em parte não são cobertos.
- Uma cópia de recuperação é texto simples na sua pasta de configuração, legível apenas pela sua
  conta de usuário onde a plataforma permite.

A configuração é **Manter uma cópia de recuperação das alterações não salvas** em **Configurações →
Espaço de trabalho**, ativada por padrão; `view.toggleCrashRecovery` (**Exibir: Alternar recuperação
após falha**) também a alterna. Desativá-la remove as cópias atuais. As cópias
deixadas por uma execução anterior continuam sendo oferecidas.

Outras coisas que o Editora se oferece para recolocar no lugar depois de uma interrupção (um salvamento que não
terminou, uma refatoração interrompida) estão listadas em
[Solução de problemas](/docs/troubleshooting#after-a-crash-or-an-interrupted-save).

## Desfazer a última remoção

O Editora pergunta da mesma forma em todo lugar antes que algo se perca. A pergunta
nomeia o que vai embora, o seu botão de confirmação leva o nome da própria ação (Excluir, Descartar,
Substituir, Sobrescrever, Redefinir) em vermelho, e **Cancelar** é o botão padrão: Enter
mantém o que você tem, e só um clique no botão vermelho remove. Quando a
pergunta oferece uma ação segura ao lado da vermelha, como Salvar ao lado de Descartar,
a ação segura passa a ser a padrão. Todo diálogo desenha Cancelar à esquerda das
suas ações, no Windows, no macOS e no Linux.

Algumas coisas são removidas com uma tecla e sem pergunta, porque uma pergunta a cada
vez seria cansativa: uma inspeção; um ponto de interrupção com uma condição, uma mensagem de log ou
uma contagem de acertos; um grupo ou filtro de pontos de interrupção; um ponto de interrupção de método ou um ponto de vigilância
de campo com uma condição; um ponto de interrupção de exceção; um valor fixado em uma linha;
um marcador com mnemônico; uma associação de tecla que você removeu ou redefiniu; uma palavra do seu
dicionário pessoal; uma configuração devolvida ao padrão; e o valor de um projeto
retirado de uma configuração. A barra de status avisa quando uma dessas coisas vai embora, e
**Editar: Desfazer a última remoção** (`edit.undoRemoval`, no menu **Editar**) recoloca a
última como estava: no seu lugar na lista, com a sua condição, o seu
estado de pausa ou o seu mnemônico. Ele não tem tecla até você atribuir uma.

- Ele guarda as vinte remoções mais recentes de uma janela, até a janela fechar.
- Quando algo não pode mais voltar para onde estava (o arquivo foi fechado, a
  linha agora diz outra coisa, a tecla agora executa outro comando, há um novo ponto de interrupção
  na linha), ele avisa e não altera nada.
- Um ponto de interrupção ou marcador simples não é registrado: a tecla que o removeu
  o coloca de novo.
- Uma remoção feita nas Configurações é informada na barra de status da janela do editor e
  desfeita a partir da janela do editor.

## Relacionado

Isto complementa o **desfazer por palavra/linha**, em que um desfazer remove uma palavra ou linha
em vez de uma rajada contínua inteira. Para uma recuperação de longo prazo entre sessões,
veja o [Histórico local](/docs/local-history), que registra
salvamentos; a [recuperação após falha](#crash-recovery) é a única das três que
cobre texto que você não salvou.
