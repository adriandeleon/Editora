# Records a real claude -p stream-json session the way ClaudeCodeAgent drives it.
import json, subprocess, sys, threading, time
cwd, scenario, outpath = sys.argv[1], sys.argv[2], sys.argv[3]
mode = {"edit-ask":"default", "write-accept":"acceptEdits", "interrupt":"default", "text":"default"}[scenario]
argv = ["claude","-p","--input-format","stream-json","--output-format","stream-json","--verbose",
        "--include-partial-messages","--permission-prompt-tool","stdio","--permission-mode",mode,
        "--disallowed-tools","AskUserQuestion","--model","haiku"]
p = subprocess.Popen(argv, cwd=cwd, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True)
log = open(outpath, "w")
def send(o):
    log.write(json.dumps({"dir":"in","line":o})+"\n"); log.flush()
    p.stdin.write(json.dumps(o)+"\n"); p.stdin.flush()
send({"type":"control_request","request_id":"editora-1","request":{"subtype":"initialize","hooks":{"PreToolUse":[{"matcher":"Edit|MultiEdit|Write|NotebookEdit","hookCallbackIds":["editora_before_write"]}]}}})
prompts = {
 "edit-ask": "Use the Edit tool to change the word hello to goodbye in note.txt. Then reply with exactly: done",
 "write-accept": "Use the Write tool to create notes/new.txt containing the single line: fresh. Then reply with exactly: written",
 "interrupt": "Count from 1 to 300, one number per line, nothing else.",
 "text": "Reply with exactly: Hello from Claude",
}
send({"type":"user","message":{"role":"user","content":[{"type":"text","text":prompts[scenario]}]}})
n=0; interrupted=False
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
    if scenario=="interrupt" and t=="stream_event" and not interrupted and d["event"].get("type")=="content_block_delta" and n>8:
        interrupted=True
        send({"type":"control_request","request_id":"editora-2","request":{"subtype":"interrupt"}})
    if t=="result":
        p.stdin.close(); break
p.wait()
