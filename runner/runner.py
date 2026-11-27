#!/usr/bin/env python3
"""
PlaceHub code runner: compiles and runs student code against test cases, in isolation.

Only the PlaceHub backend talks to it (shared token, private Docker network). It is meant to run in its own
container with no internet, a read-only file system, no Linux capabilities except the few listed in
docker-compose.yml, and memory/CPU/process limits. On top of that, every run:

  * executes as its own unprivileged user (one per parallel slot), never as the runner itself, so student code
    can't read the runner's token or signal it;
  * gets CPU-time, memory, process-count, open-file and output-size limits, plus a wall-clock timeout;
  * writes stdout/stderr to files capped at 1 MB (endless printing ends with "output limit exceeded");
  * has every process of its user killed after each test case (no orphans, no escaped fork bombs);
  * works in a fresh temporary folder that is deleted afterwards.

API (JSON):  POST /run  {language, code, tests: [{input, expected?}], timeLimitMs}
             -> {compile: {ok, output}, results: [{status, timeMs, stdout, stderr, passed?}]}
             GET /health -> {"status": "UP", "languages": [...]}
Statuses: OK, WRONG_ANSWER, TIME_LIMIT, RUNTIME_ERROR, OUTPUT_LIMIT, MEMORY_LIMIT (as reported by the program).
"""
import json, os, queue, resource, shutil, signal, subprocess, tempfile, time, hmac
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

TOKEN = os.environ.get("RUNNER_TOKEN", "")
PORT = int(os.environ.get("RUNNER_PORT", "8090"))
WORK = os.environ.get("RUNNER_WORKDIR", "/sandbox")
SLOTS = [int(u) for u in os.environ.get("RUNNER_UIDS", "10001,10002,10003,10004").split(",")]
MAX_CODE = 64 * 1024
MAX_TESTS = 60
MAX_INPUT = 2 * 1024 * 1024
OUT_LIMIT = 1024 * 1024          # bytes a program may write per test
SHOW = 4096                      # bytes of output returned per test
MEMORY_MB = 256

LANGS = {
    "python": {"file": "main.py", "compile": ["python3", "-m", "py_compile", "main.py"], "run": ["python3", "-S", "main.py"], "jvm": False},
    "c":      {"file": "main.c", "compile": ["gcc", "-O2", "-std=c17", "-o", "main", "main.c", "-lm"], "run": ["./main"], "jvm": False},
    "cpp":    {"file": "main.cpp", "compile": ["g++", "-O2", "-std=c++17", "-o", "main", "main.cpp"], "run": ["./main"], "jvm": False},
    "java":   {"file": "Main.java", "compile": ["javac", "-J-Xmx384m", "-J-XX:-UsePerfData", "-J-Djava.io.tmpdir=.", "-encoding", "UTF-8", "Main.java"],
               "run": ["java", "-Xmx%dm" % MEMORY_MB, "-Xss64m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-XX:-UsePerfData",
                       "-Djava.io.tmpdir=.", "-Xshare:auto", "Main"], "jvm": True},
}

slots = queue.Queue()
for u in SLOTS:
    slots.put(u)


def _pids(uid):
    out = []
    for pid in os.listdir("/proc"):
        if pid.isdigit():
            try:
                if os.stat("/proc/" + pid).st_uid == uid:
                    out.append(int(pid))
            except FileNotFoundError:
                pass
    return out


def kill_user(uid):
    """
    Kill every process owned by uid, including orphans and fork bombs. Killing one by one can't keep up with a
    fork bomb, so first freeze everything (a stopped process can't fork) until no new process appears, then kill.
    """
    stopped = set()
    for _ in range(500):
        new = [p for p in _pids(uid) if p not in stopped]
        if not new:
            break
        for p in new:
            try:
                os.kill(p, signal.SIGSTOP)
            except ProcessLookupError:
                pass
            stopped.add(p)
    for _ in range(50):
        left = _pids(uid)
        if not left:
            return
        for p in left:
            try:
                os.kill(p, signal.SIGKILL)
            except ProcessLookupError:
                pass
        time.sleep(0.01)


def limiter(uid, cpu_s, mem_mb, nproc, fsize):
    def apply():
        os.setsid()
        resource.setrlimit(resource.RLIMIT_CPU, (cpu_s, cpu_s + 1))
        if mem_mb:
            resource.setrlimit(resource.RLIMIT_AS, (mem_mb * 1024 * 1024, mem_mb * 1024 * 1024))
        resource.setrlimit(resource.RLIMIT_NPROC, (nproc, nproc))
        resource.setrlimit(resource.RLIMIT_FSIZE, (fsize, fsize))
        resource.setrlimit(resource.RLIMIT_NOFILE, (64, 64))
        resource.setrlimit(resource.RLIMIT_CORE, (0, 0))
        os.setgroups([])
        os.setgid(uid)
        os.setuid(uid)
    return apply


def execute(cmd, uid, cwd, stdin_bytes, cpu_s, wall_s, mem_mb, nproc, fsize):
    out_path, err_path = os.path.join(cwd, ".out"), os.path.join(cwd, ".err")
    env = {"PATH": "/opt/java/openjdk/bin:/usr/local/bin:/usr/bin:/bin", "HOME": cwd, "TMPDIR": cwd, "LANG": "C.UTF-8"}
    with open(out_path, "wb") as out, open(err_path, "wb") as err:
        os.chown(out_path, uid, uid); os.chown(err_path, uid, uid)
        start = time.monotonic()
        p = subprocess.Popen(cmd, cwd=cwd, stdin=subprocess.PIPE, stdout=out, stderr=err, env=env,
                             preexec_fn=limiter(uid, cpu_s, mem_mb, nproc, fsize), close_fds=True)
        timed_out = False
        try:
            p.communicate(stdin_bytes, timeout=wall_s)
        except subprocess.TimeoutExpired:
            timed_out = True
        except BrokenPipeError:
            p.wait(timeout=wall_s)
        finally:
            kill_user(uid)
            try:
                p.wait(timeout=2)
            except subprocess.TimeoutExpired:
                pass
        ms = int((time.monotonic() - start) * 1000)
    with open(out_path, "rb") as f:
        stdout = f.read(OUT_LIMIT + 1)
    with open(err_path, "rb") as f:
        stderr = f.read(SHOW)
    return p.returncode, timed_out, ms, stdout, stderr


def normalise(s):
    lines = [l.rstrip() for l in s.replace("\r\n", "\n").split("\n")]
    while lines and lines[-1] == "":
        lines.pop()
    return "\n".join(lines)


def text(b):
    return b[:SHOW].decode("utf-8", "replace")


def judge(req):
    lang = LANGS.get(req.get("language"))
    if not lang:
        return 400, {"error": "Unsupported language"}
    code = req.get("code") or ""
    tests = req.get("tests") or []
    if len(code.encode()) > MAX_CODE:
        return 400, {"error": "Code is longer than 64 KB"}
    if not 1 <= len(tests) <= MAX_TESTS or sum(len((t.get("input") or "").encode()) for t in tests) > MAX_INPUT:
        return 400, {"error": "Between 1 and 60 tests, at most 2 MB of input"}
    tl = max(200, min(int(req.get("timeLimitMs") or 2000), 10000))
    try:
        uid = slots.get(timeout=30)
    except queue.Empty:
        return 503, {"error": "The code runner is busy. Try again in a moment."}
    work = None
    try:
        work = tempfile.mkdtemp(dir=WORK)
        with open(os.path.join(work, lang["file"]), "w", encoding="utf-8") as f:
            f.write(code)
        os.chmod(work, 0o700)          # before handing it over: changing another user's folder needs more rights
        for name in os.listdir(work):
            os.chown(os.path.join(work, name), uid, uid)
        os.chown(work, uid, uid)

        rc, to, _, out, err = execute(lang["compile"], uid, work, b"", 20, 30, 0 if lang["jvm"] else 1024, 64, 64 * 1024 * 1024)
        if rc != 0 or to:
            msg = (text(err) or text(out)).replace(work + "/", "")
            return 200, {"compile": {"ok": False, "output": "Compilation took too long" if to else msg}, "results": []}

        results = []
        extra = 1.0 if lang["jvm"] else 0.0
        cpu_s = int(tl / 1000 + extra) + 1
        for t in tests:
            data = (t.get("input") or "").encode()
            rc, to, ms, out, err = execute(lang["run"], uid, work, data, cpu_s, tl / 1000 * 2 + extra + 0.5,
                                           0 if lang["jvm"] else MEMORY_MB, 64, OUT_LIMIT)
            run_ms = max(0, ms - int(extra * 600))   # don't count most of the JVM start-up
            e = text(err)
            if to or rc in (-signal.SIGXCPU, -signal.SIGKILL) and run_ms >= tl or run_ms > tl * 1.5:
                status = "TIME_LIMIT"
            elif rc == -signal.SIGXFSZ or len(out) >= OUT_LIMIT:   # Python ignores SIGXFSZ, so also check the size
                status = "OUTPUT_LIMIT"
            elif rc != 0:
                status = "MEMORY_LIMIT" if ("MemoryError" in e or "OutOfMemoryError" in e or "bad_alloc" in e) else "RUNTIME_ERROR"
            else:
                status = "OK"
            r = {"status": status, "timeMs": run_ms, "stdout": text(out), "stderr": e.replace(work + "/", "")}
            if "expected" in t and t["expected"] is not None:
                r["passed"] = status == "OK" and normalise(out.decode("utf-8", "replace")) == normalise(t["expected"])
                if status == "OK" and not r["passed"]:
                    r["status"] = "WRONG_ANSWER"
            results.append(r)
        return 200, {"compile": {"ok": True, "output": text(err)}, "results": results}
    finally:
        kill_user(uid)
        if work:
            shutil.rmtree(work, ignore_errors=True)
        slots.put(uid)


class Handler(BaseHTTPRequestHandler):
    server_version = "placehub-runner"

    def log_message(self, fmt, *args):
        pass

    def reply(self, code, body):
        data = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.path == "/health":
            return self.reply(200, {"status": "UP", "languages": list(LANGS)})
        self.reply(404, {"error": "not found"})

    def do_POST(self):
        if self.path != "/run":
            return self.reply(404, {"error": "not found"})
        if not TOKEN or not hmac.compare_digest(self.headers.get("X-Runner-Token", ""), TOKEN):
            return self.reply(401, {"error": "unauthorised"})
        n = int(self.headers.get("Content-Length") or 0)
        if n > 4 * 1024 * 1024:
            return self.reply(413, {"error": "too large"})
        try:
            req = json.loads(self.rfile.read(n) or b"{}")
        except ValueError:
            return self.reply(400, {"error": "bad JSON"})
        try:
            code, body = judge(req)
        except Exception as e:  # never leak a stack trace to the caller
            code, body = 500, {"error": "Runner error: %s" % type(e).__name__}
        self.reply(code, body)


if __name__ == "__main__":
    if not TOKEN:
        raise SystemExit("RUNNER_TOKEN is not set")
    os.makedirs(WORK, exist_ok=True)
    os.chmod(WORK, 0o711)   # runs can enter their own folder but can't create anything next to it
    print("placehub runner listening on %d with %d slots" % (PORT, len(SLOTS)), flush=True)
    ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
