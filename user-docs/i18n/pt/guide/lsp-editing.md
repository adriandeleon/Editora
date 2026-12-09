---
title: Alterar código com um servidor
description: "Ações de código, correções rápidas, renomear com pré-visualização, refatorações Java, formatação e os intervalos de dobra e de seleção do servidor."
source: b0415fdb00d6
---

O que um [servidor de linguagem](/docs/lsp) acrescenta para alterar código.

## Alterar o código

| Recurso | Comando | Tecla do Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Ações de código / correções rápidas | `lsp.codeActions` | `C-c l a` | CUA, Sublime Text, VS Code: Ctrl+.; IntelliJ: Alt+Enter, Ctrl+. |
| Gerar (Java) | `lsp.generate` | `C-c l g` | IntelliJ: Alt+Insert |
| Refatorar isto (Java) | `lsp.refactorThis` | `C-c l t` | IntelliJ: Ctrl+Alt+Shift+T |
| Desfazer a última refatoração | `lsp.undoRefactoring` | `C-c l u` | — |
| Renomear símbolo | `lsp.rename` | `C-c l r` | CUA, Sublime Text, VS Code: F2; IntelliJ: Shift+F6 |
| Formatar documento (ou a seleção) | `lsp.formatDocument` | `C-c l f` | CUA, Sublime Text, VS Code: Alt+Shift+F; IntelliJ: Ctrl+Alt+L |
| Organizar importações | `lsp.organizeImports` | `C-c l o` | VS Code: Alt+Shift+O; IntelliJ: Ctrl+Alt+O |
| Limpar arquivo (Java) | `lsp.cleanUp` | (paleta) | — |
| Conclusão por tipo (Java) | `lsp.smartTypeCompletion` | (paleta) | IntelliJ: Ctrl+Shift+Space |
| Copiar nome totalmente qualificado | `lsp.copyQualifiedName` | (paleta) | IntelliJ: Ctrl+Alt+Shift+C |
| Recarregar configuração do projeto | `lsp.reloadProject` | (paleta) | — |
| Reindentar enquanto você digita | `view.toggleOnTypeFormatting` | (paleta) | — |
| Adicionar importações ao colar Java | `view.togglePasteImports` | (paleta) | — |
| Posicionamento inteligente do ponto e vírgula | `view.toggleSmartSemicolon` | (paleta) | — |

As **ações de código** perguntam ao servidor o que ele pode fazer no cursor ou na
seleção: correções rápidas para os diagnósticos ali, assistências e refatorações
de extrair e incorporar. A lista **abre no cursor**, onde você está olhando, com
as correções primeiro, depois as assistências, as refatorações e as ações de
código-fonte, cada linha identificada por extenso como **Correção**,
**Assistência**, **Refatoração** ou **Gerar**, e um título que o servidor
oferece duas vezes aparece só uma vez. As correções para o problema de uma linha
são oferecidas de qualquer ponto dessa linha, não só sobre o sublinhado ondulado.
Digitar estreita a lista aos títulos que contêm o que você digita (Backspace
volta a alargá-la) em vez de editar o código por trás dela; as setas ou
`C-n` / `C-p` movem, Enter aplica, Escape ou `C-g` fecha. Todas as formas de ação são suportadas, incluindo um comando do lado do servidor cujas
edições
chegam de volta por `workspace/applyEdit`. Uma edição no arquivo aberto é um só
passo de desfazer; uma que altera outros arquivos é aplicada e salva como uma só
[refatoração](/docs/java#java-refactorings-that-ask-a-question), desfeita em conjunto. `Ctrl-.` / `Cmd-.` está associado nos mapas de teclas VS Code, CUA, Sublime e IntelliJ,
e `C-c l a` no mapa de teclas Emacs; o comando está na paleta e
no menu de contexto em todos os mapas de teclas.

**Organizar importações** funciona do jeito que o servidor do arquivo faz: a
requisição própria do jdtls, o comando organize-imports do Pyright ou a ação de
código organize-imports do servidor. Se o servidor não tiver nenhuma dessas, a
barra de status avisa. Em um arquivo Python, **Formatar documento** usa Ruff ou
Black; veja [Formatar Python](/docs/python#formatting-python). O Pyright não
oferece correções rápidas próprias, então, em um arquivo Python, o Editora
acrescenta **Importar**, **Remover a importação não usada** e
**Ignorar nesta linha**; veja [Correções rápidas de Python](/docs/python#python-quick-fixes).

Uma edição em vários arquivos é aplicada **por completo ou não é aplicada**. Uma
ação que excluiria uma pasta ou substituiria um arquivo existente pergunta antes
e nomeia os caminhos, e tudo o que uma edição exclui ou substitui é copiado para o
[histórico local](/docs/local-history) antes (arquivos de texto de até 5 MB,
enquanto o Histórico local estiver ativado). Se o Editora
for interrompido no meio de uma edição que move ou exclui arquivos, na próxima
vez que o projeto for aberto uma caixa de diálogo **Refatoração interrompida**
oferece devolver os arquivos ao lugar.

![Shelf.java com o cursor em uma linha cujo tipo está errado e a lista de ações de código aberta no cursor: duas linhas Correção, Change type of label to double e Change type of total to String, depois uma linha Assistência, Add final modifier for label, cada uma identificada por extenso](/screenshots/docs/lsp-code-actions.png "As ações de código abrem no cursor: correções primeiro, depois assistências e refatorações.")

A **geração de código Java** tem a sua própria lista, **Gerar…** (`lsp.generate`,
Alt+Insert no mapa de teclas IntelliJ): **Generate toString()**, **Generate
hashCode() and equals()**, **Generate Constructors**, **Generate Getters and
Setters**, **Generate Delegate Methods** e **Override/Implement Methods**
(`lsp.overrideMethods`, Ctrl+O no mapa de teclas IntelliJ). Em Java, elas não
se repetem na lista de correções rápidas. Cada uma abre uma lista de caixas de
seleção para você escolher quais campos ou métodos incluir, com Space para
marcar ou desmarcar e Enter para gerar; hashCode() and equals() começa com todos
os campos marcados, e Enter sem nada marcado avisa disso. Delegate Methods pede
primeiro o campo para o qual delegar e depois lista os métodos desse campo. O
servidor só oferece essas opções quando o editor declara que consegue conduzir
o seletor, e o Editora consegue.

![A lista Gerar… sobre Shelf.java: Generate Getters, Generate Constructors…, Generate hashCode() and equals()…, Generate toString()…, Override/Implement Methods… e Generate Delegate Methods…, cada uma identificada como Gerar](/screenshots/docs/lsp-generate.png "Gerar… em uma classe Java.")

**As refatorações têm comandos próprios**, no submenu **Código ▸ Refatorar**
e na paleta: **Refatorar isto…** (`lsp.refactorThis`) lista as disponíveis no
cursor, e **Extrair variável**, **Extrair constante**, **Extrair campo**,
**Extrair método**, **Introduzir parâmetro**, **Incorporar (inline)**, **Mover…** e **Alterar
assinatura…** (`lsp.extractVariable`, `lsp.extractConstant`, `lsp.extractField`,
`lsp.extractMethod`, `lsp.introduceParameter`, `lsp.inline`, `lsp.move`,
`lsp.changeSignature`) executam, cada um, a refatoração que o jdtls oferece ali.

As refatorações de extração funcionam **com o cursor sem seleção**: sem nada
selecionado, o Editora pergunta ao servidor quais expressões estão ali e deixa
você escolher uma quando há várias. Extrair para campo e Converter local em
campo perguntam onde inicializar o campo quando há escolha. Depois de uma
extração, **Renomear abre no nome que o servidor escolheu** (`d`, `getTotal`),
para você dar o nome logo de uma vez.

O Java tem mais três refatorações que fazem uma pergunta antes (Mover, Extrair
interface e Alterar assinatura): veja
[Refatorações Java que fazem uma pergunta](/docs/java#java-refactorings-that-ask-a-question).

**Uma refatoração é uma só alteração entre arquivos.** Todo arquivo que uma
refatoração renomeia, move ou cria é salvo, para que o projeto compile na hora,
e um arquivo que ela abriu só para editar é salvo e a sua aba é fechada.
Renomear um arquivo `.java` na árvore do
Projeto, ou arrastá-lo (ou uma pasta de pacote) para outro pacote, também é uma
refatoração desse tipo: a classe é renomeada ou a sua linha de pacote muda junto,
e os arquivos que a usam são atualizados; **Desfazer movimentação** a move de volta do mesmo jeito.
Arrastar vários arquivos é uma só refatoração: **Desfazer movimentação** e **Desfazer a última
refatoração** trazem todos de volta, e qualquer um deles encerra o outro. Arrastar
só arquivos para os quais o jdtls não tem nada a alterar, como um arquivo de
texto, não é refatoração, então a anterior continua podendo ser desfeita. Um
arraste de cada vez: soltar enquanto outro está em andamento pede para soltar de
novo quando ele terminar, e Desfazer movimentação pede para desfazê-lo quando ele
terminar. Enquanto o jdtls ainda está carregando, ou
não responde, o Editora pergunta uma vez antes de mover arquivos Java sem
atualizar as suas linhas de pacote. **Desfazer** em um desses arquivos
oferece desfazer a refatoração em todos eles, e **Desfazer a última
refatoração** (`lsp.undoRefactoring`) faz isso de qualquer lugar, movendo os
arquivos renomeados de volta e removendo os criados. Uma renomeação para um nome
que já está em uso é informada depois de aplicada, com o caminho de volta.

Três comandos ficam fora do menu: **Organizar importações** ordena e poda
as importações de um arquivo diretamente (em Java, JavaScript e TypeScript), **Copiar nome totalmente qualificado** coloca o nome completo do
símbolo no cursor na área de transferência, e **Recarregar configuração do projeto** faz
o servidor reler o `pom.xml` ou o `build.gradle`, também a partir da própria aba
do `pom.xml`. Um arquivo de build que você salva é lido automaticamente, então
Recarregar raramente é necessário. Em Java, Organizar importações pergunta a
qual classe se refere um nome ambíguo como
`Date` ou `List`, e a correção rápida **Add all missing imports** também.
A pergunta espera por você: não expira enquanto está aberta, e some quando o
servidor para (um reinício). Um segundo Organizar importações enquanto ela está
aberta pede para respondê-la antes, e salvar não organiza o arquivo por baixo dela.
Se o arquivo mudar enquanto a pergunta está aberta, a resposta deixa de valer e
o status pede para executar Organizar importações de novo.
Depois de uma importação do Gradle que falhou, salvar o arquivo de build
corrigido importa o projeto de novo, como **Recarregar configuração do projeto** faz a partir de qualquer uma das suas abas.

**Renomear símbolo** renomeia em todo o espaço de trabalho. O campo vem
preenchido com o nome atual, e o servidor valida o ponto antes, então você fica
sabendo de cara quando algo não pode ser renomeado. Renomear uma classe Java
pública também **move o seu arquivo `.java`**, e a aba, o estado da sessão e o
servidor de linguagem acompanham o novo caminho. Renomear um arquivo `.java` ou
uma pasta de pacote na árvore do **Projeto** renomeia a classe ou o pacote
também, então as referências, as linhas
`package` e as importações acompanham. `F2` está associado nos mapas de teclas VS Code, CUA e Sublime,
`Shift+F6` no mapa de teclas IntelliJ, e `C-c l r` no mapa de teclas Emacs.

![A caixa Renomear símbolo sobre Shelf.java: um campo Novo nome preenchido com discountFor, o símbolo sob o cursor, com os botões Cancelar e OK](/screenshots/docs/lsp-rename.png "Renomear símbolo: o campo vem preenchido, e o servidor já verificou o ponto.")

<a id="rename-preview"></a>Uma renomeação que vai **além do arquivo que você está vendo** mostra o que
vai fazer antes: cada arquivo afetado, o seu número de alterações e para onde ele
vai, com uma marca ao lado de cada um para você deixar um arquivo de fora. A
pré-visualização também lista qualquer arquivo ou pasta que a renomeação
**excluiria** e qualquer arquivo existente que ela **substituiria**, cada um
marcado como tal. Uma renomeação restrita ao arquivo atual é aplicada na hora,
porque o resultado está na tela e a um desfazer de distância.

**Formatar documento** reformata o arquivo inteiro pelo servidor quando ele
anuncia formatação (pode ser desfeito, pela paleta ou pelo menu de contexto),
incluindo `.json`, `.css` e
`.html` (para HTML, veja [Formatação](/docs/html#formatting) na página de HTML:
`<pre>`, `<code>` e `<textarea>` ficam como foram escritos, e sem o servidor o Editora
formata por conta própria). Com uma seleção, formata só as linhas selecionadas. Ele informa ao servidor a indentação do próprio arquivo: o `indent_style` e
o `indent_size` do [EditorConfig](/docs/editorconfig) quando houver, senão
o que o arquivo já usa, não o tamanho de tabulação global. Um script com dois
espaços continua com dois espaços. Ele também passa o `trim_trailing_whitespace` e
o `insert_final_newline` do arquivo (ou as regras de salvamento do projeto), então o arquivo formatado
já fica como o salvamento o grava; o servidor XML só acrescenta a nova linha
final quando isso é pedido. Em uma linguagem cujo servidor suporta formatação de intervalo, **Tab** também ajusta
a indentação da linha atual à convenção do servidor.

<a id="format-on-save"></a>**Formatar ao salvar com o servidor de linguagem** (Configurações → LSP, desativado por padrão) executa
**Formatar documento** depois de cada salvamento seu, em todo arquivo cujo servidor formata: Go pelo gopls, Rust,
C e C++, scripts de shell pelo shfmt, TOML, YAML, XML, HTML, CSS, JSON, Lua, Dart, C#, Terraform e os
demais. A formatação e o seu salvamento são um só passo de Desfazer, e o arquivo é salvo de novo com a formatação. O salvamento
automático nunca formata, e digitar enquanto o servidor responde descarta a formatação em vez de salvar o que você digitou.
**LSP: Alternar formatar ao salvar para esta linguagem** (`lsp.toggleFormatOnSaveForLanguage`) deixa de fora a linguagem
do arquivo ativo, ou a inclui de novo; as linguagens deixadas de fora são a configuração *Linguagens não formatadas ao
salvar* (`lspFormatOnSaveOff` em `settings.json`), que a paleta também edita. Java,
JavaScript e TypeScript, e Python têm a sua própria formatação ao salvar, nos seus cartões, que esta configuração
não toca: [Java](/docs/java#java-only-assists),
[JavaScript e TypeScript](/docs/javascript-typescript#actions-on-save) e
[Python](/docs/python#formatting-python).

## Dobra e seleção

Onde um servidor está em execução, **a dobra de código vem do próprio
entendimento que o servidor tem do arquivo**, em vez de uma varredura de chaves
e indentação: um bloco de importações dobra como uma só região, javadoc e
comentários de bloco dobram, e expressões de várias linhas se aninham
corretamente. [Expandir e reduzir a
seleção](/docs/editing#expand-and-shrink-selection) usa a mesma fonte, então
respeita strings e comentários em vez de tentar adivinhar pelos colchetes.

Ambos voltam ao comportamento embutido sempre que o LSP está desligado, o arquivo
está em um [host remoto](/docs/remote) que não pode executar comandos, ou o
servidor não oferece nenhum dos dois, então um arquivo nunca fica menos dobrável
com um servidor do que sem ele.
