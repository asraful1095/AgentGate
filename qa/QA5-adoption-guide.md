# QA5 - Put a new REST tool behind AgentGate in under 10 minutes

**Who runs this:** a classmate who has never seen the code.
**Measure:** start a stopwatch at step 1 and stop it when step 5 prints `PASS`.
Record the time in `docs/evidence-report.md` (QA5 table). No code changes are allowed.

Prerequisite (not timed): the stack is running (`docker compose up -d --build`) and
`python3 scripts/bootstrap.py` has been run once.

## 1. Get an admin token (≈30 s)

```bash
export ADMIN=$(./scripts/token.sh agentgate-admin)
```

## 2. Import the REST API from its OpenAPI file (≈1 min)

The mock server offers a second API you have not used yet. Import only it:

```bash
curl -s http://localhost:8081/openapi.json > /tmp/shop.json
python3 - <<'PY'
import json, os, urllib.request
spec = open('/tmp/shop.json').read()
body = json.dumps({"spec": spec, "baseUrl": "http://mock-tools:8081", "namePrefix": "qa5"}).encode()
req = urllib.request.Request("http://localhost:8080/api/tools/import/openapi", data=body, method="POST",
      headers={"Authorization": "Bearer " + os.environ["ADMIN"], "Content-Type": "application/json"})
print(urllib.request.urlopen(req).read().decode()[:400])
PY
```

You now have tools such as `qa5_check_inventory` and `qa5_get_order`.
(Or open http://localhost:8080/swagger-ui.html, click *Authorize*, paste the token and use
`POST /api/tools/import/openapi`.)

## 3. Set the risk level (≈1 min)

Find the tool's id in http://localhost:8080/console.html (Tools) or with
`GET /api/tools`, then:

```bash
curl -s -X PATCH http://localhost:8080/api/tools/<id> -H "Authorization: Bearer $ADMIN" \
     -H 'Content-Type: application/json' -d '{"riskLevel":"LOW"}'
```

## 4. Add a policy rule (≈2 min)

Open http://localhost:8080/playground.html, paste the token, click
**Load current rules into draft**, add this rule to the array and click
**Publish draft as new version**:

```json
{"id": "qa5_inventory", "agentId": "demo-agent", "toolName": "qa5_check_inventory", "effect": "ALLOW"}
```

Optionally test it first with **Test against draft** (agent `demo-agent`, tool
`qa5_check_inventory`, arguments `{"sku": "ABC"}`).

## 5. Check it works (≈30 s)

```bash
python3 qa/qa5_check.py qa5_check_inventory demo-agent '{"sku": "ABC"}'
```

Expected: `EXECUTED` and `PASS`. Stop the stopwatch.
