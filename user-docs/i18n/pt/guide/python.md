---
title: "Python"
description: "O Pyright e o interpretador Python, subprojetos e formatação, execução de scripts e depuração de Python com o debugpy."
source: 17408a7a12e0
---

O Python recebe inteligência de código do Pyright, executa um script a partir da guarda `__main__` dele e depura com o debugpy. O que todas as linguagens compartilham está nas páginas de [servidores de linguagem](/docs/lsp), de [execução](/docs/run-debug) e de [depuração](/docs/debugging); esta página trata do que é próprio do Python.

## Servidor de linguagem

Os arquivos Python usam o **Pyright** (`pyright-langserver --stdio`). Se os servidores
de linguagem estiverem desativados (Configurações → LSP), o primeiro arquivo Python que uma janela abre pergunta
**Ativar a inteligência de código para Python?** com **Ativar** e **Agora não**. A oferta aparece
uma vez por janela e segue a mesma chave que os banners de instalação
(`view.toggleInstallPrompts`). Ela não aparece enquanto **Ativar Python (Pyright)**
estiver desativado em Configurações → LSP.

### O interpretador Python

O Pyright analisa o seu código com um interpretador Python, e só consegue resolver
os pacotes instalados nesse interpretador. O Editora escolhe um interpretador por
arquivo e o usa igualmente para Executar, Depurar, os testes, o Pyright e Formatar documento.
Vale a primeira correspondência:

1. o campo **Interpretador** de uma [configuração de execução](/docs/run-debug), para essa
   configuração;
2. o interpretador escolhido para este projeto (veja abaixo);
3. o ambiente a partir do qual o Editora foi iniciado (`$VIRTUAL_ENV`, depois
   `$CONDA_PREFIX`), então ativar um ambiente virtual antes de iniciar o
   Editora funciona;
4. um ambiente virtual no projeto: uma pasta `.venv`, `venv`, `env` ou `.env`
   com um `pyvenv.cfg`, procurada a partir da pasta do arquivo até a
   raiz do projeto. O Pyright e o item da barra de status procuram a partir da pasta em que o Pyright
   tem a raiz, então um [subprojeto Python](#python-sub-projects) encontra o seu próprio.
   Só em uma [pasta confiável](/docs/trusted-folders): o
   `python` do ambiente é o que quer que a pasta traga, e o Pyright executa o interpretador que lhe
   indicam. Até lá, respondem os passos seguintes, e a dica do item de status diz
   que o ambiente da pasta espera pela confiança;
5. **Configurações → LSP → Python → Interpretador Python (padrão para Executar, Depurar e
   inteligência de código)**, que pode ser um caminho ou um nome simples como python3.12,
   procurado no `PATH`;
6. o Python do sistema no `PATH` (`python3`, depois `python`; no Windows `py -3`,
   depois `python`, nunca o atalho da Microsoft Store).

Um item da barra de status nos arquivos Python mostra o resultado e o motivo, por exemplo
`Python 3.13.5 (.venv)`, `Python 3.12.4 (PATH)` ou `Python 3.13.5 (picked)`.
É o interpretador com que o Pyright analisa. Passe o mouse sobre ele para ver o comando completo.
Clique nele, pressione Enter sobre ele depois de chegar a ele com Tab, ou execute **Python: Selecionar
interpretador** (`python.selectInterpreter`), para escolher outro: **Detectar
automaticamente** (a ordem acima), o que está em uso, os ambientes do projeto,
todos os Pythons do `PATH`, ou **Procurar…** para qualquer arquivo. A linha de um ambiente cita
a pasta dele, por exemplo `Python 3.13.5 — .venv` ou
`Python 3.13.5 — services/api/venv`, com um caminho longo encurtado no meio, e digitar
filtra as linhas pelo caminho assim como pelo nome. Um interpretador encontrado duas vezes no
`PATH` aparece uma vez. **Procurar…** verifica se o arquivo responde a `--version` como
o Python faz e não altera nada quando não responde. A escolha guarda o comando
inteiro, argumentos incluídos. Ela é guardada por projeto; dentro da pasta do projeto
é guardada como caminho relativo. Em uma janela sem projeto, vale para
todos os arquivos Python avulsos dessa janela.

O cartão **Python** em Configurações → LSP reúne o interpretador padrão, uma
linha **Python: Selecionar interpretador** cujo botão **Escolher…** abre o mesmo
seletor para o projeto desta janela, e **Formatar ao salvar (Ruff/Black)**. O cartão
pode ser editado com os servidores de linguagem e a depuração desativados.

O Pyright recebe o interpretador, então os pacotes do `.venv` de um projeto são resolvidos
sem nenhum `pyrightconfig.json`. Uma escolha alterada chega de imediato ao servidor em execução.
O mesmo acontece com um ambiente virtual criado enquanto o projeto está aberto, assim que o
`pyvenv.cfg` dele é escrito, e com um pacote instalado nele com `pip install`:
as importações dele são resolvidas em segundos, sem reiniciar.
Um `pyrightconfig.json` ou uma seção `[tool.pyright]` com `venvPath` e `venv`
continua prevalecendo dentro do Pyright, e configurações como `pythonVersion` ou
`typeCheckingMode` também ficam ali.
O [Doctor](/docs/doctor) mostra o mesmo interpretador na linha
**Interpretador Python**, cujo botão **Configurações…** abre o cartão Python.

### Subprojetos Python

A raiz do servidor Python é a pasta mais próxima com um `pyproject.toml`,
`setup.py`, `setup.cfg` ou `pyrightconfig.json`, senão o repositório (`.git`),
senão o `requirements.txt` ou o `Pipfile` mais próximo. Um `docs/requirements.txt`
portanto não separa a documentação do pacote que ela documenta.

Em uma janela de projeto, a raiz do projeto é a raiz, exceto para um subprojeto
Python: uma pasta dentro do projeto com o seu próprio `pyproject.toml`,
`setup.py`, `setup.cfg` ou `pyrightconfig.json`, como um `backend/` ao lado de um
`frontend/`. Ele é uma pasta de espaço de trabalho própria, com o seu próprio `.venv`, o seu próprio
`src/` e as suas próprias configurações `[tool.pyright]`, e o item da barra de status nos arquivos
dele cita esse `.venv`. O projeto e os seus subprojetos compartilham um processo do
Pyright: cada subprojeto é acrescentado a ele como pasta de espaço de trabalho (veja
[Raízes do espaço de trabalho e ciclo de vida](/docs/lsp#workspace-roots-and-lifetime)). Um membro de um espaço de trabalho do uv (sob um `pyproject.toml` com
`[tool.uv.workspace]`) compartilha o servidor do espaço de trabalho e o seu único `.venv`.
Sem projeto, um membro de um espaço de trabalho do uv ainda encontra o `.venv` do espaço de trabalho.
Os projetos remotos mantêm um servidor na raiz do projeto.

### O que o Pyright acrescenta

- **Nomes não usados aparecem esmaecidos** (uma importação ou uma variável que nada lê) e
  **chamadas a uma função obsoleta aparecem riscadas**. Essas marcas são desenhadas
  no editor, mas não são listadas na janela Problemas nem contadas pelo contador de
  problemas, onde enterrariam os erros de verdade.
- **Organizar importações** (`lsp.organizeImports`) ordena e agrupa as importações
  com o próprio comando do Pyright. Ele deixa as não usadas no lugar; são as
  esmaecidas.
- **Localizar referências** a partir de uma chamada lista essa chamada junto com as outras, e na
  única chamada de uma função fica ali em vez de pular para a definição.
- **Ir para a definição** dentro da biblioteca padrão, de site-packages (incluindo o
  `.venv` do próprio projeto) ou dos stubs embutidos do Pyright abre esse arquivo no modo
  de visualização, no servidor do projeto, e sem os erros de tipo da própria biblioteca.
  A barra de status diz **Somente leitura**, e **Ativar edição** na barra do modo
  de visualização o torna editável.
- Um buffer **sem título** definido como Python também é analisado. Em uma janela de projeto, ele
  enxerga os módulos do projeto. Quando você o salva, o arquivo dele assume.
- Um arquivo Python mantém o servidor ativo até **50.000 linhas**, mesmo quando o
  limite **Desativar o servidor de linguagem acima de** (50.000 linhas por padrão) está
  mais baixo. O Pyright pode levar vários segundos para responder em um
  arquivo desse tamanho; enquanto isso, o autocompletar diz **Aguardando Pyright…**.

O Pyright não dá dicas inline, realce semântico nem lentes de código. Ativar uma
delas em um arquivo Python avisa isso na barra de status. O basedpyright, definido como
servidor Python abaixo, dá dicas inline e realce semântico.

Para usar outro servidor, defina o comando Python em **Configurações → LSP**, por exemplo
`basedpyright-langserver --stdio`. Se esse comando não for encontrado, o banner
o cita e oferece **Configurações…**, em vez de instalar o Pyright.

![shelf.py com o cursor em uma chamada a checkout e o cartão de hover do Pyright: def checkout(shelf: tuple[Item, ...], limit: int) -> tuple[list[str], float] e a docstring dela; a barra de status mostra LSP: pyright-langserver e Python 3.13.5 (PATH)](/screenshots/docs/python-hover.png "O hover do Pyright: a assinatura inferida e a docstring.")

### Correções rápidas para Python

O Pyright responde a um pedido de ações de código com nada, então o Editora acrescenta as
suas próprias a **Ações de código** e à lâmpada em um problema de Python:

- **Importar Path de pathlib** (ou **Importar os**) em um nome que não está
  definido. As sugestões de importação do próprio Pyright vêm primeiro; quando ele não tem nenhuma, uma
  lista embutida de nomes e módulos comuns da biblioteca padrão fornece a
  importação. A nova linha vai depois das importações do arquivo, ou para dentro da
  `from pathlib import …` de uma linha que já existe. Um módulo do seu projeto que nada no
  arquivo alcança ainda não é oferecido.
- **Remover a importação não usada sys** em uma importação esmaecida, um nome por vez.
- **Ignorar reportAssignmentType nesta linha**, listado em **Silenciar**, em
  um erro, aviso ou informação que cita a sua regra do Pyright. Ele acrescenta
  `# pyright: ignore[reportAssignmentType]` no fim da linha, ou acrescenta a
  regra ao comentário de ignore que a linha já tem. Não é oferecido em uma linha que
  termina dentro de uma string ou com uma barra invertida.

### Formatar Python

O Pyright não formata. **LSP: Formatar documento** (`lsp.formatDocument`) em um
arquivo Python executa o **Ruff** (`ruff format`) ou, na falta dele, o **Black**, passando
a eles o texto do editor com o nome do arquivo, para que leiam o
`pyproject.toml` do projeto. Cada um é procurado primeiro no ambiente do interpretador
(o `.venv` do projeto), depois no `PATH`, nesta ordem: o Ruff do ambiente,
o Black do ambiente, o Ruff do `PATH`, o Black do `PATH`. O resultado é uma única
edição que pode ser desfeita, e a barra de status cita a ferramenta, por exemplo
`Formatted with ruff`. Também funciona com os servidores de linguagem desativados.

Se nenhum deles estiver instalado, a barra de status avisa; instale um no
ambiente do projeto (`pip install ruff`). Um servidor Python que formata sozinho, como
o `ruff server`, fica com a tarefa. A linha **Formatador Python** do Doctor mostra qual
ferramenta Formatar documento vai usar. Um formatador ausente é opcional ali, e só
é um aviso enquanto Formatar ao salvar estiver ativado.

O texto fica como estava, e a barra de status diz por quê, quando:

- o formatador não imprime nada para um arquivo que não está em branco, o que geralmente significa
  que o arquivo corresponde à configuração `force-exclude` dele;
- o resultado tem mais de 10 MB;
- o buffer está estreitado (*Alargue o buffer para o formatar*) ou é somente leitura;
- o arquivo está em outra máquina (*O Ruff e o Black ainda não formatam um arquivo em
  outra máquina*). Um servidor Python que formata sozinho ainda formata
  arquivos remotos.

Um formatador que escreve finais de linha CRLF não acrescenta linhas em branco, e o arquivo é
salvo com os seus próprios finais de linha. Uma formatação que termina depois que você troca de aba
ainda vai para o arquivo dela.

**Formatar ao salvar (Ruff/Black)** no cartão Python de Configurações → LSP formata um
arquivo Python com o Ruff ou o Black depois que você o salva, e então o salva de novo. Vem
desativado por padrão, roda só depois de um salvamento explícito (nunca depois do salvamento automático) e
usa o Ruff ou o Black mesmo quando um servidor Python que formata está em execução. Sem
nenhum formatador encontrado, um salvamento avisa isso na barra de status.

## Execução

<a id="running-scripts"></a>Executar, as [configurações de execução](/docs/run-debug#run-configurations) de Python, o
[executor de testes](/docs/test-runner) e o depurador usam todos o mesmo
Python. O item da barra de status em um arquivo Python mostra qual e por quê, por
exemplo `Python 3.13.5 (.venv)`; clique nele, ou use **Python: Selecionar
interpretador** (`python.selectInterpreter`), para escolher outro para o projeto
(veja [O interpretador Python](#the-python-interpreter)). Vale o primeiro
destes:

1. o **Interpretador** de uma configuração de execução;
2. o interpretador escolhido para o projeto;
3. um ambiente que estava ativo quando o Editora iniciou (`$VIRTUAL_ENV`, depois
   `$CONDA_PREFIX`);
4. uma pasta `.venv`, `venv`, `env` ou `.env` que contenha um `pyvenv.cfg`, procurada
   a partir da pasta do script até a raiz do projeto;
5. o **Interpretador Python** no cartão Python de **Configurações → LSP**;
6. `python3`, depois `python`, no seu `PATH`. No Windows: o lançador `py`
   (`py -3`), depois `python`, nunca o atalho da Microsoft Store.

Um **shebang** que pede um Python específico é seguido, como `./script`
o seguiria. Um que indica `python` ou `python3` simples não pede nenhum
Python específico, então o do projeto executa o script, com as opções do shebang:

| Primeira linha | Executa |
| --- | --- |
| `#!/usr/bin/env python3` | o Python do projeto |
| `#!/usr/bin/python3 -O` | o Python do projeto com `-O` |
| `#!/usr/bin/env python3.12` | `python3.12` |
| `#!/usr/bin/env -S uv run --script` | `uv run --script script` |

Os shebangs de `pypy`, `pipx`, `poetry` e `pdm` são seguidos da mesma forma. Quando o
interpretador que um shebang pede não está instalado, o Python do projeto executa o
script, e o console e a linha de status avisam isso. O **Interpretador** de uma configuração
prevalece sobre qualquer shebang.

O script roda **na própria pasta**. Em um projeto, a raiz do projeto, e a pasta
`src/` dela quando existe, vão para a frente do `PYTHONPATH` (o que você definir
ali fica depois delas), então `from mypackage import x` funciona em um arquivo no fundo
do pacote. Sem projeto aberto, o `PYTHONPATH` fica como está.
A saída aparece à medida que o programa a imprime, não em um bloco no fim
(`PYTHONUNBUFFERED=1`), e em UTF-8 em todas as plataformas (`PYTHONIOENCODING`), então
`print("✓")` também funciona no Windows. O **Ambiente** de uma configuração pode definir
qualquer uma das duas variáveis de outro jeito.

Um stub `.pyi` não recebe ▶, nem `__init__.py` e `conftest.py`, a menos que
tenham uma guarda `__main__`. Uma guarda dentro de uma string ou docstring não
conta. Um arquivo de teste (`test_*.py`, `*_test.py`) recebe em vez disso um ▶ para cada teste,
e Executar nele executa os testes dele: veja [Executor de testes](/docs/test-runner).

## Aplicações web

Executar arquivo e Depurar arquivo no arquivo que inicia uma aplicação Django, Flask ou FastAPI
servem a aplicação, com o Python que [Executar](#running) usa:

| Arquivo | Executa |
| --- | --- |
| um `manage.py` que menciona Django | `manage.py runserver` |
| um módulo que cria `app = Flask(…)` | `python -m flask --app module:app run --reload` |
| um módulo que cria `app = FastAPI(…)` | `python -m uvicorn module:app --reload` |

A variável da aplicação pode ter qualquer nome, e um módulo dentro de pacotes (pastas
com um `__init__.py`) é nomeado com o seu pacote, como `shop.web:app`, e
servido a partir da pasta acima do pacote de topo, para que as importações dele funcionem. Uma aplicação criada
só dentro de uma função fábrica, como `create_app()`, não é reconhecida, e
também não é um arquivo com uma guarda `if __name__ == "__main__":`, que inicia o seu
próprio servidor: esses rodam como scripts. Os argumentos definidos por **Arquivo: Executar
com argumentos…** vêm depois do comando; em `manage.py` eles substituem `runserver`, então
`migrate` executa uma migração. Usa-se a porta padrão do próprio framework, e nenhum
navegador abre. Parar encerra o servidor e o recarregador dele.

O depurador acompanha o recarregador: o processo recarregado do servidor é depurado
em uma sessão própria (veja os subprocessos abaixo), então os pontos de interrupção continuam
parando depois que cada alteração de código o recarrega. Em um host remoto, no WSL ou em um
contêiner, o servidor é depurado sem o recarregador (`--noreload`,
`--no-reload`). Os pontos de interrupção em templates Django e Jinja são descritos em
[Depuração](#debugging).

**Executar: adicionar uma configuração de execução** (`run.addConfig`) em um arquivo assim sugere uma configuração com o nome
do framework, como `app.py (Flask)`.

## Testes

Os testes Python rodam com pytest, ou com `unittest` quando o pytest não está instalado,
com um ▶ em cada teste, Executar teste no cursor, e os resultados em Resultados dos testes;
veja [Testes Python](/docs/test-runner#python-tests). Depurar um teste é
descrito no fim de [Depuração](#debugging).

## Depuração

Depure um arquivo Python com **Depurar: Iniciar / Continuar** (`debug.start`:
`C-c C-d d` no mapa de teclas Emacs, F5 nos mapas de teclas VS Code, CUA e Sublime Text,
Shift+F9 (⌃D no macOS) no mapa de teclas IntelliJ IDEA), ou com
**Depurar arquivo** no menu de clique direito do editor, ao lado de **Executar arquivo**. O
programa roda do jeito que [Executar](#running) o executa: com o mesmo
interpretador (o ambiente virtual do projeto, o escolhido para o projeto,
ou o do shebang), na própria pasta do script, com a raiz do projeto e a pasta
`src/` dela na frente do `PYTHONPATH`, e com os argumentos definidos por
**Arquivo: Executar com argumentos…** (`file.runWithArgs`). A primeira linha do console
de depuração mostra o comando que roda. Quando o programa termina, o console mostra o
código de saída dele.

Um script cujo shebang o entrega a um executor (`uv run --script`, `pipx run`,
`poetry run python`, `pdm run python`) é depurado com o Python do projeto:
o depurador precisa de um interpretador, não de um executor.

O próprio depurador (debugpy) roda com o mesmo interpretador quando esse
interpretador consegue importar o debugpy, senão com o **Interpretador Python** definido
no cartão Python de Configurações → LSP.

Um processo que o programa inicia, com `multiprocessing` ou como subprocesso
Python, também é depurado, em uma sessão própria ao lado da do programa (veja
[Várias sessões](/docs/debugging-sessions#several-sessions)). A aba dele recebe o nome que o debugpy lhe dá,
como *Subprocess 1234*. Os pontos de interrupção dele param, e a janela Depurar o mostra
quando ele para. Parar o programa para os subprocessos dele, e a aba de um subprocesso
some quando ele termina, a menos que seja a que está sendo mostrada. Reiniciar não está disponível na
sessão de um subprocesso: reinicie o programa que o iniciou. Para executar
subprocessos sem o depurador, desative **Depurar subprocessos do Python** no
cartão Python de **Configurações → Depuração**. Um programa depurado em um
[host remoto](/docs/debugging-adapters#debugging-on-a-remote-host) executa os subprocessos dele sem o
depurador.

Um ponto de interrupção em uma linha de um **template Django ou Jinja** para nessa linha.
O frame do topo da pilha de chamadas é o template, e Variáveis mostra o
contexto do template, como o item de um laço e `forloop`. O Editora ativa isso para um
projeto que usa Django (um `manage.py`, ou Django nos requisitos) ou
Jinja (Jinja2, Flask ou Quart nos requisitos). **Pontos de interrupção em templates**
no cartão Python de **Configurações → Depuração** define isso para todos os projetos:
**Automático** (o padrão), **Django e Jinja** ou **Desativado**. Um projeto em uma
pasta remota não é detectado, então escolha Django e Jinja ali.

Um DataFrame ou Series do pandas, ou um array do numpy, abre como uma tabela das suas linhas
com [Ver como DataFrame ou Ver como array](/docs/debugging-values#dataframes-and-numpy-arrays).

Um teste pytest é depurado a partir do seu arquivo de teste:

- **Depurar teste no cursor** (`test.debugAtCaret`) depura o teste no cursor
  (o arquivo inteiro fora de qualquer teste).
- O menu de clique direito do editor em um teste tem **Depurar este teste** (ou **Depurar
  esta classe**).
- Em [Resultados dos testes](/docs/test-runner), o menu de clique direito
  de um teste Python tem **Depurar este teste** (em uma linha de classe: **Depurar esta classe**).

O teste roda como `python -m pytest` com o node id dele, a partir da raiz do projeto (a
pasta do arquivo quando não há projeto), sob o depurador. Quando o
interpretador não tem pytest, um teste `unittest.TestCase` roda com
`python -m unittest`; para qualquer outro teste, a barra de status cita o
interpretador ao qual falta o pytest. Uma
[configuração de execução](/docs/run-debug#run-configurations) Python roda, mas não pode ser depurada; depure o
arquivo dela.
