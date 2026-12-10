---
title: Sincronização de configurações
description: "Mantenha trechos, abreviaturas, modelos, seu dicionário pessoal e seus atalhos iguais em todos os computadores, por meio de um repositório Git privado que é seu."
source: 10f8ed2b8623
---

A sincronização de configurações mantém cinco tipos de dados pessoais iguais em
todos os computadores em que você usa o Editora. Os dados passam por um
**repositório Git que é seu**; não existe conta do Editora nem servidor do
Editora. Ela vem **desligada por padrão**.

## O que é sincronizado

| Dados | Arquivo na [pasta de configuração](/docs/configuration) |
| --- | --- |
| Trechos | `snippets/<language>.json` |
| Abreviaturas | `abbreviations.json` |
| Modelos | `templates/<id>.json` |
| Dicionário pessoal | `dictionary.txt` |
| Atalhos | parte de `settings.json`; `keybindings.json` no repositório |

Cada um dos cinco tem sua própria chave em **O que sincronizar**, então você
pode deixar algum de fora.

Nada mais é sincronizado. Suas outras preferências em `settings.json`
(incluindo qual mapa de teclas você usa), macros, temas, plugins e o estado da
sessão ficam no computador em que foram criados. O cartão **O que sincronizar**
também diz isso.

### Atalhos

**Atalhos** sincroniza os atalhos de teclado que você alterou na
[página de mapas de teclas](/docs/keymaps#rebinding-commands): cada
reatribuição, cada atalho que você removeu e cada redefinição. Abrange as
alterações que você fez em **todos os mapas de teclas**: o Editora guarda um
conjunto por mapa de teclas para todos os sistemas, então uma combinação que
você altera em um Mac também é alterada no Linux e no Windows (Ctrl em um é Cmd
no outro, nos mapas de teclas que têm uma forma para macOS). Um
`keybindings.json` desta versão não é lido por um Editora mais antigo.

Qual mapa de teclas um computador usa é uma escolha dele e não é sincronizada.
Um computador que usa outro mapa de teclas guarda suas alterações no mapa de
teclas do Emacs, por exemplo, e as usa quando você muda esse computador para o
Emacs.

Um atalho de uma macro, de uma ferramenta externa ou de uma configuração de
execução é sincronizado como qualquer outro, mas a macro, a ferramenta ou a
configuração de execução em si não é. Em um computador que não a tem, o atalho
não faz nada.

## Como configurar

Você precisa do `git` instalado e de um repositório Git que esteja vazio ou que
já seja usado para sincronização por outro dos seus computadores. Use um
repositório **privado**: trechos e modelos podem conter texto privado.

1. Abra **Configurações → Sincronização**, ou execute **Sincronização de
   configurações: Configurar…** (`sync.setup`).
2. Cole o URL do repositório em **Repositório**, por exemplo
   `git@github.com:you/editora-sync.git`, e confira o **Ramo**.
   Quando a [CLI do GitHub](/docs/github) está instalada e com sessão iniciada,
   **Criar no GitHub…** pede um nome, cria um repositório privado e preenche o
   URL.
3. Clique em **Conectar**.

![A página Sincronização da janela Configurações: um campo de URL do Repositório, um campo Ramo com um botão Conectar, uma linha Status mostrando Não conectado com os botões Sincronizar agora e Abrir pasta de sincronização, e as primeiras chaves de O que sincronizar para trechos, abreviaturas, modelos e o dicionário pessoal](/screenshots/docs/settings-sync.png "Configurações → Sincronização antes de conectar.")

O campo **Repositório** não aceita um URL com uma senha ou um token
(`https://me:TOKEN@host/…`, ou um token usado como nome de usuário): o campo
fica vermelho, diz o motivo e nada é salvo. Um URL assim ficaria em texto puro
nas suas configurações. Em vez disso, autentique-se por um credential helper do
Git (no GitHub, `gh auth setup-git`) ou use um URL SSH. Um nome de **Ramo** que o
Git recusaria, como `a..b`, deixa esse campo vermelho da mesma forma e não é
salvo.

Conectar examina o repositório antes de qualquer alteração. Se ele já contém
dados, uma caixa de diálogo informa quantas entradas chegariam a este
computador, quantas este computador enviaria e quantas diferem dos dois lados.
Conectar não remove nada de nenhum dos lados. Enquanto ele examina,
**Cancelar** para de esperar; nada muda em nenhum dos lados.

Se Conectar não puder prosseguir (o repositório ou o ramo não existe, o
repositório não pode ser alcançado ou o GitHub informa um erro), a linha
**Status** diz o motivo. O motivo fica ali até você editar o repositório, tentar
de novo ou desconectar.

Repita os mesmos passos em cada um dos outros computadores, com o mesmo URL.
**Desconectar** para a sincronização neste computador e deixa o repositório e
seus arquivos locais como estão.

## Quando sincroniza

Com **Sincronizar automaticamente** ligado, o Editora sincroniza:

- alguns segundos após a inicialização,
- cerca de meio minuto depois que você altera um trecho, uma abreviatura, um
  modelo, o dicionário ou um atalho (uma reatribuição, uma redefinição ou uma
  troca de mapa de teclas), e
- no intervalo definido na página (15 minutos por padrão), enquanto uma janela
  do Editora tem o foco.

**Sincronização de configurações: Sincronizar agora** (`sync.now`) e o botão
**Sincronizar agora** executam uma sincronização sob demanda. Um arquivo que
você edita à mão na pasta de configuração é captado pela próxima sincronização
programada.

Enquanto uma sincronização roda, **Cancelar** na página Sincronização a
interrompe, até o momento em que ela começa a gravar os arquivos mesclados
neste computador. Uma sincronização cancelada não altera nada aqui, e a próxima
começa do zero. Quando os arquivos já estão sendo gravados, é tarde demais: a
página avisa e a sincronização termina.

A linha **Status** começa com uma etiqueta:

- verde **Conectado**, com quando sincronizou pela última vez (*sincronizado há
  5 min*, ou *ainda não sincronizado*);
- âmbar **Não conectado**: a sincronização não está configurada ou está
  desligada, outro Editora na mesma pasta de configuração faz a sincronização,
  ou o repositório não pôde ser alcançado e a próxima sincronização tenta de
  novo sozinha;
- vermelho **A sincronização está falhando**: ela precisa de você, por exemplo
  porque o login foi recusado, o repositório não existe, o `git` não está
  instalado ou uma remoção grande aguarda **Sincronizar mesmo assim**.

Enquanto uma sincronização roda, a etiqueta acrescenta *sincronizando…*. A
linha abaixo dela dá o motivo de uma falha, ou o que a última sincronização fez,
por exemplo "3 recebidas, 1 enviadas". As alterações que chegam são aplicadas a
todas as janelas abertas sem reiniciar.

## Como as alterações são mescladas

As alterações são mescladas **entrada por entrada**, não arquivo por arquivo:
um trecho, uma abreviatura, uma palavra do dicionário, um atalho. Dois
computadores que adicionaram cada um um trecho à mesma linguagem ficam ambos com
os dois, e dois computadores que reatribuíram cada um um comando diferente
mantêm ambas as reatribuições. Um modelo é mesclado como um arquivo inteiro.

Quando a **mesma entrada** foi alterada em dois computadores, o computador que
sincroniza mantém a sua versão. A outra versão não se perde: ela fica no
histórico Git do repositório. A linha de status nomeia as entradas em que isso
aconteceu.

Um arquivo que não pode ser lido em um dos lados, ou que foi gravado por um
Editora mais recente, é deixado como está nos dois lados e nomeado na linha de
status.

Uma sincronização que removeria mais da metade de uma categoria com dez ou mais
entradas para e pergunta antes: a página Sincronização mostra **Sincronizar
mesmo assim**. Isso impede que um arquivo danificado em um computador esvazie os
outros.

## Backups

Antes de uma sincronização substituir ou excluir um arquivo na sua pasta de
configuração, ela copia esse arquivo para `sync/backups/<timestamp>/` na pasta
de configuração. Os atalhos que ela substitui são salvos ali como
`keybindings.json`. Os dez últimos conjuntos são mantidos. **Abrir pasta de
sincronização** na página Sincronização abre a pasta.

## Credenciais e falhas

O Editora se autentica no repositório com **as suas próprias credenciais Git ou
chave SSH**, as mesmas que o `git` usa em um terminal, e não guarda nenhuma
credencial própria.

Quando o URL do repositório salvo contém uma senha ou um token, por exemplo um
escrito à mão em `settings.json`, a página Sincronização mostra um aviso acima
do repositório com dois botões. **Remover do URL** salva o URL sem o segredo; a
próxima sincronização se autentica com o seu credential helper ou chave SSH,
então configure um antes. **Manter por enquanto** oculta o aviso até o Editora
ser iniciado de novo. **Exportar configuração…** sempre deixa um segredo assim
fora do arquivo compactado.

Com mais de uma conta na [CLI do GitHub](/docs/github) (uma conta pessoal e uma
de trabalho, alternadas com `gh auth switch`), a sincronização não depende de
qual delas está ativa. Ela descobre qual das suas contas do `gh` consegue ler o
repositório, lembra o nome dessa conta neste computador e se autentica com ela
daí em diante; a linha **Status** em Configurações → Sincronização nomeia a
conta. Isso vale para um repositório `https://` em um host em que o `gh` tem
sessão iniciada. Um URL SSH ou outro credential helper se autentica do jeito
que o seu `git` faz. De qualquer forma, o Git pede o token ao `gh`, e o Editora
nunca o vê nem o guarda.

Uma configuração do Git que reescreve o URL do repositório (uma regra insteadOf,
por exemplo uma que transforma URLs HTTPS do GitHub em URLs SSH) não afeta a
sincronização: o repositório é reconhecido pelo URL que você digitou.

Uma sincronização automática nunca pede senha nem frase secreta e nunca abre uma
caixa de diálogo. Se ela falhar, o motivo aparece uma vez na barra de status e
um segmento **Sinc. ⚠** fica ali até uma sincronização dar certo; clicar nele
abre Configurações → Sincronização. Uma sincronização que você mesmo inicia com
Sincronizar agora pode usar o seu credential helper do Git.

Se uma sincronização não consegue alcançar o repositório, nada muda localmente
e a próxima sincronização tenta de novo. Uma sincronização interrompida no meio
é repetida por inteiro pela próxima.

Quando dois processos do Editora compartilham uma pasta de configuração (veja
[`--new-instance`](/docs/cli#one-editor-not-two)), só o primeiro sincroniza.

## Comandos

| Ação | Comando | Tecla padrão |
| --- | --- | --- |
| Abrir as configurações na página Sincronização | `sync.setup` | (paleta) |
| Sincronizar uma vez | `sync.now` | (paleta) |
| Ligar ou desligar a sincronização automática | `sync.toggleAuto` | (paleta) |

## Relacionado

- [Trechos e modelos](/docs/snippets-templates) e
  [Configuração](/docs/configuration) descrevem os arquivos que são
  sincronizados.
- [Mapas de teclas e atalhos](/docs/keymaps) descreve como reatribuir um comando.
- **Exportar configuração…** cria um arquivo compactado avulso de toda a pasta
  de configuração; veja [Exportar e redefinir](/docs/configuration#export-and-reset).
