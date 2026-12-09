---
title: "CSS & JSON"
description: "Языковые серверы CSS и JSON из vscode-langservers-extracted, которые устанавливаются вместе с сервером HTML."
source: 51881141a9f8
---

Файлы CSS и JSON получают анализ кода от языковых серверов CSS и JSON.
HTML, его языковой сервер и живой предпросмотр описаны на странице
[HTML](/docs/html).

## Языковые серверы

Файлы CSS и JSON используют **vscode-css-language-server** и
**vscode-json-language-server** — два сервера, вынесенные из VS Code и
опубликованные вместе с сервером HTML в пакете npm
**vscode-langservers-extracted**. Это программы Node.js, поэтому им нужен
**Node.js**. Если языковые серверы выключены, первый файл CSS, открытый в окне,
спрашивает **Включить интеллектуальные функции для CSS?** с кнопками **Включить** и **Не сейчас**, как и
[предложение для Python](/docs/python#language-server).

Одна установка даёт серверы CSS, JSON и HTML. **Установить** на баннере,
**Установить…** на карточке CSS, JSON или HTML в **Настройки → LSP**,
**Установить…** в «Диагностике» или **Установка: Языковой сервер…** помещает vscode-langservers-extracted
**4.10.0** в собственную папку Editora; куда именно, какие npm и Node.js при этом
используются и как обновляется старая копия, описано в разделе
[Установка](/docs/html-language-server#installing-it) на странице HTML. Серверы CSS и JSON
работают на том же Node.js, что и сервер HTML: на выбранном в карточке
**Node.js** в разделе **Настройки → Инструменты сборки**, иначе на `node` из вашего `PATH`,
но никогда не на `.nvmrc` проекта.

Сервер CSS рисует маленький образец перед каждым цветом. Щёлкните образец или
выполните **LSP: Выбрать цвет…**, поставив курсор на цвет, чтобы выбрать другой; см.
[Выбор цвета](/docs/html-language-server#colour-picker) на странице HTML.

**JSON с комментариями.** В этих файлах разрешены комментарии и завершающие запятые:
`tsconfig.json` и `jsconfig.json` (и их варианты `tsconfig.*.json`),
`.eslintrc`, `.eslintrc.json`, `.babelrc`, `.babelrc.json`, `.swcrc`,
`deno.json`, `bun.lock`, любой файл `.json` в папке `.vscode`, а также файлы `*.jsonc`
и `*.code-workspace`. Остальные файлы `.json` — строгий JSON.

**package.json и tsconfig.json** проверяются и дополняются по схемам,
поставляемым с Editora, поэтому работают без сети. Сервер JSON отмечает опечатку
в параметре компилятора, например `"strictt"`, неверное значение, например `"type": "modul"`,
или `"scripts"`, который не является объектом, а также дополняет и объясняет ключи и
значения внутри `compilerOptions`. Схема tsconfig охватывает `tsconfig.json`,
`tsconfig.*.json`, `tsconfig-*.json`, `jsconfig.json` и `jsconfig.*.json`.
Неизвестные ключи верхнего уровня в `package.json` разрешены, поскольку инструменты добавляют свои.

![widget.css в редакторе и панель «Структура» со списком его правил и их строк: :root, body, .widget, .count, .count.negative и .buttons button](/screenshots/docs/lang-css.png "Правила таблицы стилей в панели «Структура».")
