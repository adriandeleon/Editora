---
title: Temas e fontes
description: "Temas de cores do editor, fontes monoespaçadas incluídas e zoom do texto."
source: 3556a63ceb37
---

As configurações de aparência ficam em **Configurações → Aparência**, que inclui
uma visualização em tempo real que muda de cor conforme você altera as opções.

## Temas

**Editora Light** e **Editora Dark** são o par próprio do aplicativo, tirados da
paleta do seu ícone: um destaque azul-petróleo, um fundo azul-marinho cor de
tinta e um lilás-pervinca reservado para os atalhos de teclado. É com eles que
uma instalação nova começa.

São trinta temas no total:

- **Editora** (claro e escuro), o padrão
- **High Contrast Light** e **High Contrast Dark**, com fundos e texto pretos ou
  brancos, e destaques e cores de sintaxe com contraste de 7:1 ou melhor
- **Primer** (no estilo do GitHub), **Nord** e **Cupertino**, cada um em claro e
  escuro
- **Dracula**
- Um conjunto da comunidade com dezenove temas em doze famílias: Army, Autumn,
  Blacky, Blue, Browny, Fall, Navy, News, Spring, Summer, Winter e Yacht (sete
  delas em claro e escuro)

**Sistema**, o primeiro no seletor de tema do aplicativo, não é um tema próprio:
é o Editora Light enquanto o seu sistema está no modo claro e o Editora Dark
enquanto está no modo escuro, e ele troca assim que o sistema troca, sem
reiniciar.

Enquanto o modo de alto contraste do Windows está ativo, o Editora passa sozinho
para High Contrast Light ou High Contrast Dark, o que corresponder ao esquema do
Windows, e volta ao seu tema quando o modo termina.

A interface do aplicativo é estilizada pelo AtlantaFX; a área do editor, a
medianiz, os tokens de sintaxe e a árvore do projeto são estilizados à parte. O
seletor **Tema do editor** começa com **Automático**, que segue o tema do
aplicativo. Um tema que você escolhe ali permanece quando o tema do aplicativo
muda; escolha **Automático** de novo para voltar a segui-lo. O tema do editor
também pode ser definido como **Sistema** por conta própria, para seguir a
configuração clara ou escura do seu sistema seja qual for o tema do aplicativo.

Os dois seletores agrupam os temas sob os títulos **Claros** e **Escuros**, com
os membros de uma família lado a lado. Os seus próprios temas aparecem por
último, sob **Seus temas**. Os títulos são só títulos: o mouse e as setas passam
por cima deles.

![O seletor Definir tema do aplicativo sobre o editor: um campo de filtro acima de uma lista que começa com Editora Light, Editora Dark, Primer, Nord, Cupertino, Dracula e os temas Army e Autumn](/screenshots/docs/theme-picker.png "Definir tema do aplicativo lista todos os temas; digite para filtrar.")

O [terminal](/docs/terminal#colors-and-font) também segue o tema do editor, a
menos que você dê a ele um esquema de cores próprio em **Configurações →
Terminal → Tema**.

### O que as cores significam

As cores têm um significado fixo em toda a interface e acompanham o tema, em vez
de serem valores fixos que só combinam com um fundo:

| Cor | Significa |
| --- | --- |
| Âmbar | Ainda não salvo — uma aba não salva, um buffer somente leitura ou restrito, um snapshot |
| Vermelho | Com defeito |
| Verde | Verificado |
| Oliva / violeta | Não rastreado / renomeado no Git |
| Pervinca | Um atalho de teclado, e somente um atalho de teclado |

As etiquetas de teclas (na paleta de comandos, na página de boas-vindas, nos
menus, e na página Mapas de teclas e nos campos de atalho da janela de
Configurações) tiram suas cores do tema do aplicativo, seja qual for o tema do
editor, então continuam legíveis em todos os temas incluídos.

A visualização de Markdown pode ter um tema independente do aplicativo, com sua
própria alternância claro/escuro (um botão de sol/lua no controle de zoom da
visualização), para que você possa ler uma página clara no estilo do GitHub
dentro de um editor escuro.

**Temas do usuário**: coloque o CSS do seu próprio tema em uma pasta `themes/`
(tema do aplicativo + do editor) ou `editor-themes/` (só do editor) no seu
[diretório de configuração](/docs/configuration), e ele entra no seletor com o
nome do arquivo. A linha **Seus próprios temas** da página Aparência tem os
links **Abrir pasta de temas** e **Recarregar temas**; *Tema: Recarregar temas
do usuário* (`theme.reloadUserThemes`) faz o mesmo recarregamento pela paleta,
sem reiniciar.

## Fontes

Cinco famílias monoespaçadas vêm com o aplicativo, então nada precisa ser
instalado no sistema:

- **JetBrains Mono** (padrão)
- **Cascadia Code**
- **Fira Code**
- **IBM Plex Mono**
- **Source Code Pro**

Elas aparecem primeiro no seletor de fonte, marcadas com "(incluída)", antes das
famílias monoespaçadas do seu sistema. Só fontes monoespaçadas são listadas. Um
peso ou estilo que uma fonte instala como uma família própria (como "IBM Plex
Mono Light") fica de fora quando a própria família está listada, assim como as
fontes matemáticas e de símbolos.

A **própria interface** usa a fonte **Inter** em todas as plataformas, então o
Editora tem a mesma aparência onde quer que você o execute, em vez de herdar a
fonte de interface padrão de cada sistema. A visualização de Markdown e o texto
dos PDFs também usam Inter.

## Zoom do texto

Amplie o texto do editor independentemente do tamanho de fonte configurado:

| Ação | Tecla padrão |
| --- | --- |
| Ampliar | `C-=` |
| Reduzir | `C--` |
| Redefinir | `C-0` |

Os comandos são **Exibir: Ampliar texto**, **Exibir: Reduzir texto** e
**Exibir: Redefinir zoom do texto** (`view.textZoomIn`, `view.textZoomOut`,
`view.textZoomReset`), em **Exibir → Zoom** na barra de menus. Ctrl+roda do mouse
também aplica zoom, e a barra de status tem os botões `−` / `+`. Quando o buffer
ativo é uma visualização de Markdown, os mesmos gestos aplicam zoom na
visualização em vez do texto do editor, e com uma imagem ou um PDF na aba ativa
eles aplicam zoom nela, como fazem seus botões `−`, `+` e `1:1`. O nível de zoom
é salvo como `fontZoom`. Ele não tem campo nas Configurações, mas enquanto o
texto está ampliado a página Aparência avisa isso sob **Tamanho da fonte** ("O
zoom do texto é 160%, então o editor e a prévia mostram 29 px.") com um link
**Redefinir zoom**, e a visualização em tempo real usa o tamanho ampliado.

## Zoom da interface

O **zoom da interface** escala juntos os menus, a barra de ferramentas, as
abas, as janelas de ferramentas, as caixas de diálogo e a barra de status, de
80% a 200% em passos de 10%. O texto do editor mantém seu próprio
[zoom do texto](#text-zoom), então os dois podem ser ajustados separadamente.

| Ação | Comando |
| --- | --- |
| Ampliar | `view.uiZoomIn` (**Exibir: Ampliar interface**) |
| Reduzir | `view.uiZoomOut` (**Exibir: Reduzir interface**) |
| Redefinir para 100% | `view.uiZoomReset` (**Exibir: Redefinir zoom da interface**) |

Eles ficam em **Exibir → Zoom**, ao lado dos comandos do zoom do texto, e não têm
tecla padrão. **Zoom da interface** na página Aparência das Configurações define
o mesmo valor. Uma alteração vale para todas as janelas abertas de uma vez e é
mantida entre as execuções.

As páginas impressas e exportadas não são afetadas. A barra e o tamanho da
janela [Pré-visualização de impressão](/docs/print-pdf) seguem o zoom da
interface, enquanto sua página a 100% é desenhada tão grande quanto o texto em
volta e é impressa exatamente como antes.
