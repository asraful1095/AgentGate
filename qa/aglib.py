"""Shared helpers for AgentGate scripts (standard library only)."""
import base64
import json
import os
import pathlib
import time
import urllib.error
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
GATEWAY = os.environ.get("GATEWAY_URL", "http://localhost:8080")
AUTH = os.environ.get("AUTH_URL", "http://localhost:9000")
TOOLS = os.environ.get("TOOLS_URL", "http://localhost:8081")
TOOLS_INTERNAL = os.environ.get("TOOLS_INTERNAL_URL", "http://mock-tools:8081")
RESULTS = ROOT / "qa" / "results"

SECRET_ENV = {
    "demo-agent": "DEMO_AGENT_SECRET",
    "support-bot": "SUPPORT_BOT_SECRET",
    "analytics-bot": "ANALYTICS_BOT_SECRET",
    "rogue-agent": "ROGUE_AGENT_SECRET",
    "agentgate-approver": "APPROVER_SECRET",
    "agentgate-admin": "ADMIN_SECRET",
}
SCOPE = {"agentgate-admin": "agentgate.registry.admin", "agentgate-approver": "agentgate.approvals"}
for _agent in ("demo-agent", "support-bot", "analytics-bot", "rogue-agent"):
    SCOPE[_agent] = "agentgate.tools.read"
_tokens = {}


def env(name):
    if name in os.environ:
        return os.environ[name]
    env_file = ROOT / ".env"
    if env_file.exists():
        for line in env_file.read_text().splitlines():
            if "=" in line and not line.strip().startswith("#"):
                key, value = line.split("=", 1)
                if key.strip() == name:
                    return value.strip()
    raise SystemExit(f"{name} is not set (copy .env.example to .env)")


def token(client):
    cached = _tokens.get(client)
    if cached and cached[1] > time.time() + 60:
        return cached[0]
    secret = env(SECRET_ENV[client])
    basic = base64.b64encode(f"{client}:{secret}".encode()).decode()
    req = urllib.request.Request(
        AUTH + "/oauth2/token", data=f"grant_type=client_credentials&scope={SCOPE[client]}".encode(), method="POST",
        headers={"Authorization": "Basic " + basic,
                 "Content-Type": "application/x-www-form-urlencoded"})
    with urllib.request.urlopen(req, timeout=10) as resp:
        data = json.load(resp)
    _tokens[client] = (data["access_token"], time.time() + int(data.get("expires_in", 300)))
    return data["access_token"]


def request(method, url, client=None, body=None, headers=None, raw=None, timeout=30):
    """Returns (status, parsed JSON or text, elapsed seconds)."""
    all_headers = dict(headers or {})
    if client:
        all_headers["Authorization"] = "Bearer " + token(client)
    data = None
    if raw is not None:
        data = raw.encode() if isinstance(raw, str) else raw
        all_headers.setdefault("Content-Type", "application/json")
    elif body is not None:
        data = json.dumps(body).encode()
        all_headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, method=method, headers=all_headers)
    start = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            status, text = resp.status, resp.read().decode()
    except urllib.error.HTTPError as error:
        status, text = error.code, error.read().decode()
    elapsed = time.perf_counter() - start
    try:
        return status, (json.loads(text) if text else None), elapsed
    except json.JSONDecodeError:
        return status, text, elapsed


def call(agent, tool, arguments, on_behalf_of=None, raw=None):
    headers = {"X-On-Behalf-Of": on_behalf_of} if on_behalf_of else {}
    body = None if raw is not None else {"toolName": tool, "arguments": arguments}
    return request("POST", GATEWAY + "/api/gateway/calls", agent, body=body, headers=headers, raw=raw)


def admin(method, path, body=None):
    return request(method, GATEWAY + path, "agentgate-admin", body=body)


def wait_until_ready(timeout=240):
    deadline = time.time() + timeout
    while time.time() < deadline:
        try:
            status, _, _ = request("GET", GATEWAY + "/actuator/health/readiness", timeout=3)
            if status == 200:
                return True
        except OSError:
            pass
        time.sleep(2)
    raise SystemExit("AgentGate did not become ready in time")


def save(name, payload):
    RESULTS.mkdir(parents=True, exist_ok=True)
    stamp = time.strftime("%Y%m%d-%H%M%S")
    path = RESULTS / f"{name}-{stamp}.json"
    path.write_text(json.dumps(payload, indent=2, default=str))
    return path


def percentile(values, p):
    ordered = sorted(values)
    if not ordered:
        return None
    index = min(len(ordered) - 1, max(0, int(round(p / 100 * len(ordered) + 0.5)) - 1))
    return ordered[index]
