# Contributing to EdgeDesk SLA

Start with the English or Spanish README and the architecture decision records. Open a focused branch. Describe the failing case first, then implement the smallest change that fixes it. Include a negative test and a short note on the tradeoff. Keep user-facing changes keyboard accessible, verify a narrow viewport, and use fictional fixtures.

## Local gates

Use Node 24.22, Python 3.9 or later and a local Docker engine with Compose. Run `npm ci --ignore-scripts`, `npx playwright install chromium` and `bash scripts/check.sh`. The container build runs Maven tests, compilation and Spotless. The check also validates the resolved dependency graph against the committed list. The optional EdgeDesk connector needs the separate local test Worker.

Keep lockfiles in sync. Use a separate database or local state for tests. Never run cleanup scripts against shared resources. Document any AI assistance, the code you inspected yourself, the checks you ran, and what remains unverified. Commit messages should describe an actual change. Do not publish packages, data or deployments from CI.
