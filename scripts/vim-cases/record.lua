-- Records what Neovim does for each case in the Vim engine's case file, so the engine's tests can hold Editora to
-- it without Neovim on the machine (VimNeovimCasesTest reads the answers back).
--
--   nvim -l scripts/vim-cases/record.lua src/test/resources/com/editora/vim/neovim-cases.json
--
-- Each case is {"name", "text", "keys"}: "text" has a | at the cursor, "keys" are in Vim's <> notation. The script
-- runs every case in a fresh `nvim --clean` (no state leaks from one case into the next) and writes the file back
-- with "expect" (the text after, | at the cursor) and "mode" (nvim_get_mode().mode) filled in. A case with
-- "differs" set is recorded too; the test then compares against its "editora" field instead and says why.

local script = debug.getinfo(1, 'S').source:sub(2)

local function run_one(input, output)
  local case = vim.json.decode(table.concat(vim.fn.readfile(input), '\n'))
  -- Vim's defaults where Neovim's differ, and the editor's indentation in the tests (4 spaces).
  vim.cmd('mapclear | mapclear! | silent! nunmap Y')
  vim.o.cpoptions = 'aABceFs_' -- Neovim's default: -l starts with cpo+=<, which reads <Esc> in a map literally
  vim.o.startofline = true
  vim.o.shiftwidth = 4
  vim.o.tabstop = 4
  vim.o.expandtab = true
  vim.o.autoindent = true
  vim.o.joinspaces = false
  vim.o.clipboard = ''
  vim.o.hlsearch = true
  vim.o.incsearch = true
  vim.o.nrformats = 'bin,hex'
  vim.o.lines = 24
  local text = case.text
  local at = text:find('|', 1, true)
  local before = text:sub(1, at - 1)
  text = before .. text:sub(at + 1)
  local lines = vim.split(text, '\n', { plain = true })
  -- Set the text with undo off, so the case's own u cannot undo the setup.
  vim.bo.undolevels = -1
  vim.api.nvim_buf_set_lines(0, 0, -1, false, lines)
  vim.bo.undolevels = 1000
  local before_lines = vim.split(before, '\n', { plain = true })
  vim.api.nvim_win_set_cursor(0, { #before_lines, #before_lines[#before_lines] })
  -- <lt> is <, as Vim's notation (and the engine's VimKeys.parse) reads it; replace_termcodes leaves it alone.
  local keys = vim.api.nvim_replace_termcodes(case.keys, true, false, true):gsub('<lt>', '<')
  vim.api.nvim_feedkeys(keys, 'xt', false)
  local mode = vim.api.nvim_get_mode().mode
  local out = vim.api.nvim_buf_get_lines(0, 0, -1, false)
  local cur = vim.api.nvim_win_get_cursor(0)
  local row, col = cur[1], cur[2]
  out[row] = out[row]:sub(1, col) .. '|' .. out[row]:sub(col + 1)
  vim.fn.writefile({ vim.json.encode({ expect = table.concat(out, '\n'), mode = mode }) }, output)
end

if arg[2] == '--one' then
  run_one(arg[1], arg[3])
  return
end

local path = arg[1]
local cases = vim.json.decode(table.concat(vim.fn.readfile(path), '\n'))
local tmp = vim.fn.tempname()
local lines = {}
for i, case in ipairs(cases) do
  local input, output = tmp .. '-in.json', tmp .. '-out.json'
  vim.fn.writefile({ vim.json.encode({ text = case.text, keys = case.keys }) }, input)
  vim.fn.delete(output)
  local done = vim.system({ vim.v.progpath, '--clean', '--headless', '-n', '-i', 'NONE', '-l', script, input, '--one', output }):wait(10000)
  if done.code ~= 0 or vim.fn.filereadable(output) == 0 then
    io.stderr:write(('case %d (%s) failed: %s\n'):format(i, case.name, done.stderr or ''))
  else
    local result = vim.json.decode(table.concat(vim.fn.readfile(output), '\n'))
    case.expect = result.expect
    case.mode = result.mode
  end
  -- One case per line, fields in a fixed order, so a re-recording diffs cleanly.
  local fields = {}
  for _, k in ipairs({ 'name', 'text', 'keys', 'expect', 'mode', 'differs', 'editora' }) do
    if case[k] ~= nil then
      table.insert(fields, vim.json.encode(k) .. ': ' .. vim.json.encode(case[k]))
    end
  end
  table.insert(lines, '  {' .. table.concat(fields, ', ') .. '}' .. (i < #cases and ',' or ''))
end
vim.fn.writefile(vim.list_extend({ '[' }, vim.list_extend(lines, { ']' })), path)
print(('recorded %d cases into %s'):format(#cases, path))
