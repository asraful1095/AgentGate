"""Mock downstream tools for AgentGate demos and quality-attribute runs.

A tiny "shop" REST API (orders, customers, refunds, messages, inventory,
reports), one MCP server (Streamable HTTP, JSON responses) and a webhook
sink that records what AgentGate posts. Standard library only.

    python server.py            # listens on :8081
"""
import json
import os
import random
import threading
import time
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

PORT = int(os.environ.get("PORT", "8081"))
PUBLIC_URL = os.environ.get("PUBLIC_URL", f"http://mock-tools:{PORT}")

STATE = {"failing": False, "delay_ms": 0}
WEBHOOKS = []
LOCK = threading.Lock()


def customer_of(order_id):
    digits = "".join(ch for ch in order_id if ch.isdigit()) or "0"
    return f"cust-{1000 + int(digits) % 10}"


def openapi():
    def ref(name):
        return {"$ref": f"#/components/schemas/{name}"}

    return {
        "openapi": "3.0.3",
        "info": {"title": "Shop API", "version": "1.0.0"},
        "servers": [{"url": PUBLIC_URL}],
        "paths": {
            "/orders/{orderId}": {"get": {
                "operationId": "getOrder", "summary": "Look up an order",
                "x-agentgate-team": "support",
                "parameters": [{"name": "orderId", "in": "path", "required": True,
                                "schema": {"type": "string", "pattern": "^ORD-[0-9]{1,8}$"}}]}},
            "/customers/{customerId}": {"get": {
                "operationId": "getCustomer", "summary": "Read a customer's profile",
                "x-agentgate-team": "support",
                "parameters": [{"name": "customerId", "in": "path", "required": True,
                                "schema": {"type": "string", "pattern": "^cust-[0-9]{4}$"}}]}},
            "/refunds": {"post": {
                "operationId": "issueRefund", "summary": "Issue a refund to a customer",
                "x-agentgate-risk": "HIGH", "x-agentgate-team": "finance",
                "requestBody": {"required": True, "content": {"application/json": {
                    "schema": ref("RefundRequest")}}}}},
            "/messages": {"post": {
                "operationId": "sendMessage", "summary": "Send a message to a customer",
                "x-agentgate-risk": "MEDIUM", "x-agentgate-team": "support",
                "requestBody": {"required": True, "content": {"application/json": {
                    "schema": ref("MessageRequest")}}}}},
            "/inventory/{sku}": {"get": {
                "operationId": "checkInventory", "summary": "Check stock for a SKU",
                "x-agentgate-team": "warehouse",
                "parameters": [{"name": "sku", "in": "path", "required": True,
                                "schema": {"type": "string", "maxLength": 32}}]}},
            "/reports/sales": {"get": {
                "operationId": "salesReport", "summary": "Daily sales report (large)",
                "x-agentgate-team": "analytics",
                "parameters": [{"name": "days", "in": "query",
                                "schema": {"type": "integer", "minimum": 1, "maximum": 365}}]}},
            "/flaky": {"get": {
                "operationId": "flakyLookup", "summary": "A lookup that can be made to fail",
                "x-agentgate-team": "platform", "parameters": []}},
        },
        "components": {"schemas": {
            "RefundRequest": {"type": "object",
                              "required": ["orderId", "customerId", "amountBdt"],
                              "properties": {
                                  "orderId": {"type": "string", "pattern": "^ORD-[0-9]{1,8}$"},
                                  "customerId": {"type": "string", "pattern": "^cust-[0-9]{4}$"},
                                  "amountBdt": {"type": "number", "minimum": 1, "maximum": 1000000},
                                  "reason": {"type": "string", "maxLength": 200}}},
            "MessageRequest": {"type": "object", "required": ["customerId", "text"],
                               "properties": {
                                   "customerId": {"type": "string", "pattern": "^cust-[0-9]{4}$"},
                                   "text": {"type": "string", "minLength": 1, "maxLength": 1000}}},
        }},
    }


MCP_TOOLS = [
    {"name": "kb_search", "description": "Search the help-centre knowledge base",
     "inputSchema": {"type": "object", "required": ["query"],
                     "properties": {"query": {"type": "string", "maxLength": 200}}}},
    {"name": "fx_rate", "description": "Exchange rate from BDT",
     "inputSchema": {"type": "object", "required": ["currency"],
                     "properties": {"currency": {"type": "string", "enum": ["USD", "EUR", "INR"]}}}},
]


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "mock-tools/1.0"

    def log_message(self, fmt, *args):
        if os.environ.get("QUIET") != "1":
            super().log_message(fmt, *args)

    # ---------------------------------------------------------------- utils
    def body(self):
        if "chunked" in (self.headers.get("Transfer-Encoding") or "").lower():
            raw = b""
            while True:
                size = int(self.rfile.readline().split(b";")[0].strip() or b"0", 16)
                if size == 0:
                    self.rfile.readline()
                    break
                raw += self.rfile.read(size)
                self.rfile.readline()
        else:
            length = int(self.headers.get("Content-Length") or 0)
            raw = self.rfile.read(length) if length else b""
        return json.loads(raw) if raw else {}

    def send(self, status, payload, headers=None):
        data = b"" if payload is None else json.dumps(payload).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        for key, value in (headers or {}).items():
            self.send_header(key, value)
        self.end_headers()
        if data:
            self.wfile.write(data)

    def maybe_slow_or_fail(self):
        if STATE["delay_ms"]:
            time.sleep(STATE["delay_ms"] / 1000)
        return STATE["failing"]

    # ---------------------------------------------------------------- GET
    def do_GET(self):
        url = urlparse(self.path)
        parts = [p for p in url.path.split("/") if p]
        query = parse_qs(url.query)
        if url.path == "/health":
            return self.send(200, {"status": "UP"})
        if url.path == "/openapi.json":
            return self.send(200, openapi())
        if url.path == "/webhook":
            with LOCK:
                return self.send(200, WEBHOOKS[-50:])
        if url.path == "/flaky":
            if self.maybe_slow_or_fail():
                return self.send(503, {"error": "downstream failure (simulated)"})
            return self.send(200, {"ok": True, "at": time.time()})
        if len(parts) == 2 and parts[0] == "orders":
            order = parts[1]
            return self.send(200, {"orderId": order, "customerId": customer_of(order),
                                   "status": "DELIVERED", "totalBdt": 2500})
        if len(parts) == 2 and parts[0] == "customers":
            cid = parts[1]
            n = cid[-4:]
            return self.send(200, {
                "customerId": cid, "name": f"Customer {n}",
                "email": f"customer{n}@example.com",
                "phone": f"+880171{n}000"[:14],
                "nid": f"19901234{n}9",
                "address": "House 12, Road 5, Dhanmondi, Dhaka"})
        if len(parts) == 2 and parts[0] == "inventory":
            return self.send(200, {"sku": parts[1], "quantity": random.randint(0, 50)})
        if url.path == "/reports/sales":
            days = int(query.get("days", ["30"])[0])
            rows = [{"day": d, "orders": 100 + d, "revenueBdt": 250000 + d * 17,
                     "topCustomerEmail": f"buyer{d}@example.com"} for d in range(days * 20)]
            return self.send(200, {"days": days, "rows": rows})
        if url.path == "/mcp":
            return self.send(405, None)
        return self.send(404, {"error": "not found"})

    # ---------------------------------------------------------------- POST
    def do_POST(self):
        url = urlparse(self.path)
        try:
            payload = self.body()
        except json.JSONDecodeError:
            return self.send(400, {"error": "invalid JSON"})
        if url.path == "/refunds":
            if self.maybe_slow_or_fail():
                return self.send(503, {"error": "refund service down (simulated)"})
            return self.send(201, {"refundId": "RF-" + uuid.uuid4().hex[:8], "status": "ISSUED",
                                   "orderId": payload.get("orderId"),
                                   "amountBdt": payload.get("amountBdt")})
        if url.path == "/messages":
            return self.send(201, {"messageId": "MSG-" + uuid.uuid4().hex[:8], "status": "SENT"})
        if url.path == "/webhook":
            with LOCK:
                WEBHOOKS.append({"receivedAt": time.time(), "payload": payload})
            return self.send(204, None)
        if url.path == "/admin/state":
            STATE.update({k: v for k, v in payload.items() if k in STATE})
            return self.send(200, STATE)
        if url.path == "/mcp":
            return self.mcp(payload)
        return self.send(404, {"error": "not found"})

    def mcp(self, message):
        mid = message.get("id")
        method = message.get("method")
        if mid is None:
            return self.send(202, None)
        if method == "initialize":
            return self.send(200, {"jsonrpc": "2.0", "id": mid, "result": {
                "protocolVersion": "2025-06-18", "capabilities": {"tools": {}},
                "serverInfo": {"name": "mock-kb", "version": "1.0.0"}}},
                {"Mcp-Session-Id": uuid.uuid4().hex})
        if method == "tools/list":
            return self.send(200, {"jsonrpc": "2.0", "id": mid, "result": {"tools": MCP_TOOLS}})
        if method == "tools/call":
            params = message.get("params") or {}
            name = params.get("name")
            args = params.get("arguments") or {}
            if name == "kb_search":
                text = f"Top article for '{args.get('query')}': How refunds work (contact help@shop.example)"
                return self.send(200, {"jsonrpc": "2.0", "id": mid, "result": {
                    "content": [{"type": "text", "text": text}], "isError": False}})
            if name == "fx_rate":
                rates = {"USD": 0.0082, "EUR": 0.0076, "INR": 0.69}
                return self.send(200, {"jsonrpc": "2.0", "id": mid, "result": {
                    "content": [{"type": "text", "text": str(rates[args["currency"]])}],
                    "structuredContent": {"currency": args["currency"], "rate": rates[args["currency"]]},
                    "isError": False}})
            return self.send(200, {"jsonrpc": "2.0", "id": mid,
                                   "error": {"code": -32602, "message": f"unknown tool {name}"}})
        return self.send(200, {"jsonrpc": "2.0", "id": mid,
                               "error": {"code": -32601, "message": "method not found"}})


if __name__ == "__main__":
    server = ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    server.daemon_threads = True
    print(f"mock-tools listening on :{PORT} (public URL {PUBLIC_URL})", flush=True)
    server.serve_forever()
