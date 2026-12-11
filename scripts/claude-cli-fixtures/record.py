# Records a real claude -p stream-json session the way ClaudeCodeAgent drives it.
#   python3 record.py <cwd> <scenario> <out.jsonl>
# The subagents scenario runs against fakeapi.py (a scripted Messages API), never a signed-in account:
#   python3 fakeapi.py 18766 api.log "$PWD/proj" &
#   cd proj && env -i PATH="$PATH" HOME="$SCRATCH_HOME" ANTHROPIC_API_KEY=sk-ant-fake-local \
#     ANTHROPIC_BASE_URL=http://127.0.0.1:18766 DISABLE_TELEMETRY=1 CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC=1 \
#     python3 ../record.py "$PWD" subagents raw.jsonl
# (proj holds note.txt with the line "hello"). Then sanitize.py turns the recording into a fixture.
import json, subprocess, sys, threading
cwd, scenario, outpath = sys.argv[1], sys.argv[2], sys.argv[3]
mode = {"edit-ask":"default", "write-accept":"acceptEdits", "interrupt":"default", "text":"default",
        "subagents":"default"}[scenario]
argv = ["claude","-p","--input-format","stream-json","--output-format","stream-json","--verbose",
        "--include-partial-messages","--permission-prompt-tool","stdio","--permission-mode",mode,
        "--disallowed-tools","AskUserQuestion","--model","haiku"]
p = subprocess.Popen(argv, cwd=cwd, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True)
log = open(outpath, "w")
def send(o):
    log.write(json.dumps({"dir":"in","line":o})+"\n"); log.flush()
    p.stdin.write(json.dumps(o)+"\n"); p.stdin.flush()
init = {"subtype":"initialize","hooks":{"PreToolUse":[{"matcher":"Edit|MultiEdit|Write|NotebookEdit","hookCallbackIds":["editora_before_write"]}]}}
if scenario == "subagents":
    init["forwardSubagentText"] = True  # as --forward-subagent-text: a subagent's text and thinking are sent too
send({"type":"control_request","request_id":"editora-1","request":init})
prompts = {
 "edit-ask": "Use the Edit tool to change the word hello to goodbye in note.txt. Then reply with exactly: done",
 "write-accept": "Use the Write tool to create notes/new.txt containing the single line: fresh. Then reply with exactly: written",
 "interrupt": "Count from 1 to 300, one number per line, nothing else.",
 "text": "Reply with exactly: Hello from Claude",
 "subagents": "MAIN-PROMPT: start the three agents.",
}
send({"type":"user","message":{"role":"user","content":[{"type":"text","text":prompts[scenario]}]}})
n=0; interrupted=False
started=set(); done=set()
timer = threading.Timer(120, p.kill); timer.start()
for line in p.stdout:
    d = json.loads(line); n+=1
    log.write(json.dumps({"dir":"out","line":d})+"\n"); log.flush()
    t = d.get("type")
    if t=="control_request":
        r=d["request"]
        if r.get("subtype")=="hook_callback":
            send({"type":"control_response","response":{"subtype":"success","request_id":d["request_id"],"response":{"continue":True}}})
        elif r.get("subtype")=="can_use_tool":
            send({"type":"control_response","response":{"subtype":"success","request_id":d["request_id"],"response":{"behavior":"allow","updatedInput":r["input"]}}})
    if t=="system" and d.get("subtype")=="task_started":
        started.add(d["task_id"])
    if t=="system" and d.get("subtype")=="task_notification":
        done.add(d["task_id"])
    if scenario=="interrupt" and t=="stream_event" and not interrupted and d["event"].get("type")=="content_block_delta" and n>8:
        interrupted=True
        send({"type":"control_request","request_id":"editora-2","request":{"subtype":"interrupt"}})
    # A background subagent reports after the turn's result, in a turn of its own: wait for every one to end.
    if t=="result" and started <= done:
        p.stdin.close(); break
timer.cancel()
p.wait()
