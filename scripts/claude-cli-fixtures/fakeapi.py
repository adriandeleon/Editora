# A scripted stand-in for the Messages API, so the real claude CLI can be recorded without signing in to anything:
#   python3 fakeapi.py <port> <log> <cwd>
# then run record.py with ANTHROPIC_BASE_URL=http://127.0.0.1:<port>, a made-up ANTHROPIC_API_KEY and a scratch HOME
# (see record.py). Only what the CLI writes is recorded; this "model" only decides what it is asked to do.
# For the subagents scenario it starts two foreground subagents and one background one ("Agent" calls in one message),
# each doing one tool call (Alpha's needs a permission) and reporting, then answers the background one's notification.
import json, sys, time, threading, uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

LOG = open(sys.argv[2], "a") if len(sys.argv) > 2 else None

def log(*a):
    if LOG:
        LOG.write(" ".join(str(x) for x in a) + "\n"); LOG.flush()

def texts(content):
    if isinstance(content, str):
        return content
    out = []
    for b in content:
        if b.get("type") == "text":
            out.append(b.get("text", ""))
        elif b.get("type") == "tool_result":
            c = b.get("content")
            out.append(texts(c) if isinstance(c, list) else str(c))
    return "\n".join(out)

def agent_tool(req):
    for t in req.get("tools", []) or []:
        if t.get("name") in ("Agent", "Task"):
            return t["name"]
    return None

def plan(req):
    """What to answer: a list of blocks ("text", s) / ("tool", name, input), a stop reason, and a delay."""
    msgs = req.get("messages", [])
    first = texts(msgs[0]["content"]) if msgs else ""
    last = texts(msgs[-1]["content"]) if msgs else ""
    steps = sum(1 for m in msgs if m.get("role") == "assistant")
    if "ALPHA-TASK" in first:
        if steps == 0:
            return [("text", "Checking alpha."), ("tool", "Bash", {"command": "touch alpha.txt", "description": "Make alpha.txt"})], "tool_use", 0.5
        return [("text", "Alpha report: the shell said alpha.")], "end_turn", 0.3
    if "BETA-TASK" in first:
        if steps == 0:
            return [("text", "Reading the note."), ("tool", "Read", {"file_path": req["_cwd"] + "/note.txt"})], "tool_use", 0.8
        return [("text", "Beta report: the note says hello.")], "end_turn", 0.3
    if "GAMMA-TASK" in first:
        if steps == 0:
            return [("text", "Looking for text files."), ("tool", "Glob", {"pattern": "*.txt"})], "tool_use", 4.0
        return [("text", "Gamma report: one text file, note.txt.")], "end_turn", 2.0
    if "MAIN-PROMPT" in first:
        name = agent_tool(req) or "Agent"
        if steps == 0:
            return [("text", "Starting three agents."),
                    ("tool", name, {"description": "Alpha check", "prompt": "ALPHA-TASK: run echo alpha and report.", "subagent_type": "general-purpose", "run_in_background": False}),
                    ("tool", name, {"description": "Beta read", "prompt": "BETA-TASK: read note.txt and report.", "subagent_type": "general-purpose", "run_in_background": False}),
                    ("tool", name, {"description": "Gamma scan", "prompt": "GAMMA-TASK: list the text files and report.", "subagent_type": "general-purpose", "run_in_background": True})], "tool_use", 0.3
        if "task-notification" in last:
            return [("text", "Gamma is done too: it found note.txt.")], "end_turn", 0.2
        return [("text", "Alpha and Beta reported; Gamma runs in the background.")], "end_turn", 0.2
    return [("text", "ok")], "end_turn", 0.0

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a):
        pass
    def do_GET(self):
        log("GET", self.path)
        self.send_response(404); self.send_header("Content-Length", "0"); self.end_headers()
    def do_HEAD(self):
        self.send_response(200); self.send_header("Content-Length", "0"); self.end_headers()
    def do_POST(self):
        n = int(self.headers.get("Content-Length", "0"))
        body = self.rfile.read(n)
        try:
            req = json.loads(body or b"{}")
        except Exception:
            req = {}
        if not self.path.startswith("/v1/messages") or "count_tokens" in self.path:
            log("POST other", self.path)
            out = json.dumps({"input_tokens": 10}).encode()
            self.send_response(200); self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(out))); self.end_headers(); self.wfile.write(out); return
        req["_cwd"] = CWD
        blocks, stop, delay = plan(req)
        msgs = req.get("messages", [])
        log("POST", self.path, "stream" if req.get("stream") else "plain", "first=", texts(msgs[0]["content"])[:80].replace("\n", " ") if msgs else "", "->", [b[1] if b[0] == "tool" else b[1][:30] for b in blocks])
        time.sleep(delay)
        mid = "msg_" + uuid.uuid4().hex[:20]
        model = req.get("model", "claude-haiku")
        content = []
        for b in blocks:
            if b[0] == "text":
                content.append({"type": "text", "text": b[1]})
            else:
                content.append({"type": "tool_use", "id": "toolu_" + uuid.uuid4().hex[:20], "name": b[1], "input": b[2]})
        usage = {"input_tokens": 50, "output_tokens": 20, "cache_read_input_tokens": 0, "cache_creation_input_tokens": 0}
        if not req.get("stream"):
            out = json.dumps({"id": mid, "type": "message", "role": "assistant", "model": model, "content": content,
                              "stop_reason": stop, "stop_sequence": None, "usage": usage}).encode()
            self.send_response(200); self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(out))); self.end_headers(); self.wfile.write(out); return
        self.send_response(200)
        self.send_header("Content-Type", "text/event-stream")
        self.send_header("Cache-Control", "no-cache")
        self.send_header("Connection", "close")
        self.end_headers()
        def ev(name, data):
            self.wfile.write(("event: %s\ndata: %s\n\n" % (name, json.dumps(data))).encode()); self.wfile.flush()
        ev("message_start", {"type": "message_start", "message": {"id": mid, "type": "message", "role": "assistant", "model": model,
            "content": [], "stop_reason": None, "stop_sequence": None, "usage": {**usage, "output_tokens": 1}}})
        for i, c in enumerate(content):
            if c["type"] == "text":
                ev("content_block_start", {"type": "content_block_start", "index": i, "content_block": {"type": "text", "text": ""}})
                words = c["text"].split(" ")
                for j, w in enumerate(words):
                    ev("content_block_delta", {"type": "content_block_delta", "index": i, "delta": {"type": "text_delta", "text": (w if j == 0 else " " + w)}})
            else:
                ev("content_block_start", {"type": "content_block_start", "index": i, "content_block": {"type": "tool_use", "id": c["id"], "name": c["name"], "input": {}}})
                ev("content_block_delta", {"type": "content_block_delta", "index": i, "delta": {"type": "input_json_delta", "partial_json": json.dumps(c["input"])}})
            ev("content_block_stop", {"type": "content_block_stop", "index": i})
        ev("message_delta", {"type": "message_delta", "delta": {"stop_reason": stop, "stop_sequence": None}, "usage": {"output_tokens": 20}})
        ev("message_stop", {"type": "message_stop"})
        self.close_connection = True

CWD = sys.argv[3] if len(sys.argv) > 3 else "/"
srv = ThreadingHTTPServer(("127.0.0.1", int(sys.argv[1])), H)
srv.serve_forever()
