---
title: Ferramentas externas
description: "Defina seus próprios comandos de CLI e execute-os no arquivo ou buffer atual, com macros, envio para stdin e saída flexível."
source: 9aa8961caeef
---

Defina suas próprias ferramentas de linha de comando em **Configurações →
Ferramentas externas** e execute-as no arquivo ou buffer atual, no estilo do
IntelliJ. O recurso está disponível por padrão (a lista começa vazia até você
adicionar uma) e desativado no modo de interface simples.

A página lista suas ferramentas à esquerda e os campos da ferramenta
selecionada à direita: **Nome**, **Comando** (com **Procurar…**),
**Argumentos**, **Diretório de trabalho** (com **Procurar…**; vazio significa o
diretório do arquivo), **Entrada padrão**, **Saída** e um interruptor
**Ativada**. As alterações valem à medida que você as faz: um campo quando você
pressiona Enter, sai dele ou fecha as Configurações, e as listas e o
interruptor na hora. Não há botão Salvar. **Remover** pede confirmação primeiro
(Eliminar “nome”?), com Cancelar como padrão, e descarta o atalho de teclado da
ferramenta. Renomear uma ferramenta mantém seu atalho de teclado. Um nome que
geraria o mesmo comando que o de outra ferramenta é recusado.

![As Configurações na página Ferramentas externas com uma ferramenta, Prettier: Comando npx, Argumentos prettier --write $FilePath$, um diretório de trabalho vazio, Entrada padrão Nenhuma, Saída Mostrar na consola e Ativada ligado, com a lista de macros abaixo](/screenshots/docs/settings-external-tools.png "Uma ferramenta que executa o Prettier no arquivo atual.")

## Macros

O comando e os argumentos de uma ferramenta expandem macros `$Name$` a partir do
arquivo ativo:

| Macro | Valor |
| --- | --- |
| `$FilePath$` | Caminho completo do arquivo |
| `$FileDir$` | O diretório do arquivo |
| `$FileName$` | O nome do arquivo |
| `$FileNameWithoutExtension$` | O nome do arquivo sem a extensão |
| `$SelectedText$` | A seleção atual |
| `$LineNumber$` / `$ColumnNumber$` | Posição do cursor |
| `$ProjectFileDir$` | A raiz do projeto |

## Entrada e saída

Uma ferramenta pode enviar a **seleção** ou **todo o buffer** para o stdin do
comando. Depois, ela escolhe o que fazer com a saída:

- mostrá-la em uma janela de ferramentas de **console** somente leitura,
- **substituir a seleção**,
- **substituir todo o buffer** (pode ser desfeito), ou
- **inserir no cursor**.

Isso cobre tanto "executar um comando e ler a saída" quanto transformações de
texto com filtros como `jq`, `sort` ou `sed`.

**Substituir seleção** substitui o texto que estava selecionado quando a
ferramenta começou, para onde quer que o cursor ou a seleção tenham se movido
até ela terminar. Em um [arquivo grande sem desfazer](/docs/undo-history#files-without-undo),
o texto do arquivo é salvo no Histórico local antes que a saída de uma
ferramenta substitua qualquer parte dele.

## Execução

Cada ferramenta que você define vira um comando próprio da paleta (que pode
receber um atalho em [Configurações → Atalhos de teclado](/docs/keymaps)). Há
também **Ferramentas externas: Executar…** (`externalTool.run`, um seletor) e
**Ferramentas externas: Reexecutar última** (`externalTool.rerunLast`). As
ferramentas rodam fora da thread da interface, uma ferramenta que ainda está
rodando depois de 2 minutos é interrompida, e a saída de console aparece na
janela de ferramentas Ferramentas externas (`tool.externalTools`). Uma
ferramenta que escreve no console o abre ao iniciar, com um indicador que gira
até a ferramenta terminar; uma ferramenta que escreve no editor faz girar o
cabeçalho de Ferramentas externas.
Em um arquivo de uma [pasta remota](/docs/remote), uma ferramenta roda no host
desse arquivo, pela mesma conexão SSH: `$FilePath$`, `$FileDir$` e
`$ProjectFileDir$` são os caminhos do host, e um **Diretório de trabalho** que
você define é uma pasta no host. Isso exige *Executar comandos no host remoto*
ativado; com ele desativado, a linha de status avisa e nada é executado.
O mesmo vale para um projeto local cujas ferramentas rodam
[em um contêiner](/docs/remote#tools-in-a-container) ou
[no WSL](/docs/remote#tools-in-wsl-windows): uma ferramenta roda ali, com os
caminhos desse contêiner ou dessa distribuição, então uma ferramenta que abre um
programa nesta máquina (`open`, `code`, `explorer.exe`) não é encontrada ali.
Até você permitir esse contêiner ou essa distribuição, ou com o interruptor
desligado, as ferramentas rodam aqui.
