# ADR-0006: Approval lifecycle as an enum State machine with compare-and-set transitions

## Context
FR4: calls to high-risk tools pause; approvers can approve, reject or edit arguments;
unanswered requests are rejected after a timeout; the agent gets a clear result in every
case. FR8: a kill switch cancels pending approvals. These actors can race on one request.

## Options
1. **Spring Statemachine**: rich, but heavy for seven states, adds persistence configuration
   and a dependency the team would have to learn and defend.
2. **Status column updated freely**: simple but allows illegal moves (e.g. EXPIRED -> EXECUTED)
   and lost updates between approver, sweeper and kill switch.
3. **`ApprovalState` enum that owns its legal transitions** (State pattern) plus SQL
   compare-and-set: `UPDATE ... SET status = :to WHERE id = :id AND status = :from`.

## Decision
Option 3. States: PENDING -> APPROVED | REJECTED | EXPIRED | CANCELLED; APPROVED -> EXECUTED |
FAILED | CANCELLED. Approval stores edited arguments and re-fingerprints them; execution
re-runs kill switch, health, schema and policy on the final arguments (an edit cannot exceed
policy). The agent polls `GET /api/gateway/calls/{approvalId}` or the MCP tool
`agentgate_call_status`. New requests are announced by the Observer `ApprovalNotifier`
beans (log, webhook) and on `approvals.html`.

## Consequences
- + Exactly one actor wins each transition; losers get 409 Conflict.
- + Illegal transitions are impossible by construction and unit-tested (`ApprovalStateTest`).
- − The agent must poll; there is no push to the agent (MCP server push is not offered, ADR-0002).

## Evidence
- `GatewayFlowIntegrationTest`: approve-with-edit executes edited arguments, reject, expiry,
  kill-switch cancellation, edited arguments over the limit end in FAILED.
- Measured approval round trip in the demo: **0.23 s** from approve to the agent seeing
  `EXECUTED`; holding the call took 181.8 ms (`qa/results/timings-20261209-235910.json`).
