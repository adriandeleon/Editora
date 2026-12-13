# Turns a raw recording into a test fixture: paths become ${CWD}/${HOME}, account and machine details are dropped.
import json, sys, re
src, dst, cwd = sys.argv[1], sys.argv[2], sys.argv[3]
home = sys.argv[4] if len(sys.argv) > 4 else None  # a scratch HOME the recording ran with
KEEP_CMDS = {"compact", "context", "init", "model", "usage"}
INIT_KEYS = ["type","subtype","cwd","session_id","tools","mcp_servers","model","permissionMode","apiKeySource","claude_code_version","output_style","uuid"]
RESULT_KEYS = ["type","subtype","is_error","api_error_status","duration_ms","duration_api_ms","num_turns","result","stop_reason","terminal_reason","session_id","total_cost_usd","usage","permission_denials","origin","uuid"]
DROP_SYSTEM = {"task_summary","post_turn_summary"}
DROP_TYPES = {"rate_limit_event","active_goal"}
out = []
for raw in open(src):
    rec = json.loads(raw); d = rec["line"]; t = d.get("type")
    if rec["dir"] == "out":
        if t == "stream_event" and d["event"].get("delta", {}).get("type") == "input_json_delta":
            continue  # a tool input's pieces split its paths; the whole input comes in the assistant message
        if t in DROP_TYPES or (t == "system" and d.get("subtype") in DROP_SYSTEM):
            continue
        if t == "system" and d.get("subtype") == "init":
            d = {k: d[k] for k in INIT_KEYS if k in d}
            d["tools"] = [x for x in d.get("tools", []) if x in ("Task","Bash","Edit","Glob","Grep","Read","Write","WebFetch","WebSearch","TodoWrite","NotebookEdit")]
        if t == "result":
            d = {k: d[k] for k in RESULT_KEYS if k in d}
            u = d.get("usage", {})
            d["usage"] = {k: u[k] for k in ("input_tokens","cache_creation_input_tokens","cache_read_input_tokens","output_tokens") if k in u}
        if t == "control_response" and isinstance(d["response"].get("response"), dict) and "models" in d["response"]["response"]:
            r = d["response"]["response"]
            r2 = {"commands": [c for c in r.get("commands", []) if c.get("name") in KEEP_CMDS],
                  "models": [{k: m[k] for k in ("value","displayName","description") if k in m} for m in r.get("models", [])],
                  "claude_code_version": r.get("claude_code_version"),
                  "current_permission_mode": r.get("current_permission_mode")}
            d["response"]["response"] = r2
        if t == "stream_event" and d["event"].get("type") in ("message_start","message_delta"):
            ev = d["event"]
            msg = ev.get("message", ev)
            u = msg.get("usage")
            if isinstance(u, dict):
                msg["usage"] = {k: u[k] for k in ("input_tokens","cache_creation_input_tokens","cache_read_input_tokens","output_tokens") if k in u}
        if t == "assistant" and isinstance(d["message"].get("usage"), dict):
            u = d["message"]["usage"]
            d["message"]["usage"] = {k: u[k] for k in ("input_tokens","cache_creation_input_tokens","cache_read_input_tokens","output_tokens") if k in u}
    s = json.dumps({"dir": rec["dir"], "line": d}, separators=(",", ":"))
    s = s.replace(cwd, "${CWD}").replace("/root/", "${HOME}/")
    if home:
        s = s.replace(home, "${HOME}")
    # a background task's output file sits in the CLI's temp folder, named after the machine's paths
    s = re.sub(r'/tmp/claude-\d+/[^"\\]*?/tasks/', '${TMP}/tasks/', s)
    s = re.sub(r'-tmp-claude-0-s-\d+-scratchpad-proj-[a-z-]+', '-project', s)
    out.append(s)
# The CLI answers initialize before it reads the prompt; the recorder wrote both at once. Put the answer (and what
# the CLI wrote before it) right after the request, so a replay never waits for a prompt that comes later.
first_in_user = next(i for i, l in enumerate(out) if json.loads(l)["dir"] == "in" and json.loads(l)["line"]["type"] == "user")
answer = next(i for i, l in enumerate(out) if json.loads(l)["line"].get("type") == "control_response" and json.loads(l)["dir"] == "out")
if answer > first_in_user:
    moved = [l for l in out[first_in_user + 1:answer + 1] if json.loads(l)["dir"] == "out"]
    rest = [l for l in out[first_in_user + 1:answer + 1] if json.loads(l)["dir"] == "in"]
    out = out[:first_in_user] + moved + [out[first_in_user]] + rest + out[answer + 1:]
open(dst, "w").write("\n".join(out) + "\n")
