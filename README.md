# EdgeDesk SLA

**In development · Local integration lab · Java 25 / Spring Boot 4.2.1**

[Español](README.es.md) · [Recorded demo](docs/demo.mp4) · [Reproduced results](docs/evidence.md) · [Study guide](docs/study.md) · [API](contract/openapi.json)

[English captions](docs/demo.en.vtt) · [Subtítulos en español](docs/demo.es.vtt) · [EdgeDesk · Compatible source](https://github.com/diegomera1/edgedesk/tree/85a0251b1b4b5fb8899d421b0834c80ab3eccc90)

An urgent ticket arrives at 16:45 in New York on a Friday. The desk closes at 17:00 and the clocks move forward on Sunday. What time is a first public answer due for a 30-minute commitment? The dashboard shows the two service windows, the skipped dates and the deadline in New York and Quito. An internal note does not count as a public response.

![First response dashboard showing New York and Quito times](docs/images/queue.png)

## Run the demonstration

Use Linux containers through a local Docker engine with Compose, Bash and Python 3.9 or later. The first build downloads public base images and Maven dependencies. No payment account, external data, JDK installation or Cloudflare token is needed.

```sh
bash bin/demo
```

Open [the queue](http://127.0.0.1:6219/). The first build runs the Java tests and formatting check. Control+C stops the service. From this directory run `docker compose down` to remove its containers. Local ephemeral identities in `.local/service.env` are created once and never printed. The browser never receives them.

1. Inspect Kite Studio ticket 1048 and advance the clock by 15 minutes. The deadline stays put and the outcome changes.
2. Select **Replied** and compare a late reply with an on-time one. Open **For review** to see a resolved ticket with incomplete history.
3. Switch to Tide Works. A different ticket with the same number crosses a short Friday, a time change and a Monday closure. Download its complete synthetic report.

[Team closure](docs/images/madrid.png) · [Manual review](docs/images/review.png) · [Narrow layout](docs/images/mobile.png)

## Engineering walkthrough

![How long is a service minute?](docs/decision.en.svg)

The example starts at 16:45 on Friday in New York. Follow each working interval in its own local time zone. The service compares the projected deadline against an independent minute-by-minute calculation.

[Reproduce the checks](docs/evidence.md) · [Study guide](docs/study.md) · [AI assistance](docs/AI-ASSISTANCE.md)

## Architecture

```mermaid
flowchart LR
  Training[Built-in training cases] --> Page[Spring MVC controller]
  Page --> Engine[First-response projection]
  Engine --> HTML[Thymeleaf HTML or JSON]
  Worker[EdgeDesk local Worker] --> Client[Python fixture connector]
  Client -->|Metadata only| API[Credential and input checks]
  API --> Engine
  Engine --> Calendar[Regional shifts and closures]
  Calendar --> Engine
  Engine --> Report[Scoped response to the calling service]
```

The two inputs share the same calculation. Posted data is never saved, returned by a subsequent call or displayed by the training page. The service does not edit EdgeDesk, contact customers or schedule notifications. The source project remains independently runnable.

- `GET /api/health` identifies the local service.
- `GET /api/v1/examples/{team}?minutes=15` exports built-in cases at 0, 15 or 120 minutes.
- `POST /api/v1/queues/{tenant}/first-response` accepts a full JSON snapshot with the service bearer identity for that team. Reference scope, UTC seconds, event order constraints and payload limits are checked before returning decisions. The [contract](contract/openapi.json) defines all allowed fields.

## Optional integration with EdgeDesk

Use the linked EdgeDesk revision. The original integration at `eedfa6a` uses the same program files. Start its test Worker in that project, with a clean ephemeral D1 database. Keep the SLA demo running in another terminal.

```sh
npm ci --ignore-scripts
npm run build
node scripts/local.mjs test
```

Back in this repository run `python3 scripts/edgedesk.py`. This signs into the local test identity provider as the two synthetic administrators, reads fixture tickets and messages, then closes its sessions. Only a scoped reference, priority, state, timestamps, visibility and sender role cross to Java. The command checks replay, first replies, budget totals and wrong-team failures. It prints the aggregate counts and the redacted result for ticket 1048 in each team. Stop the test Worker with Control+C. [A captured run](results/bridge.json) is included.

## Verify independently

Use Node 24.22.3 for the browser tests. A local Chrome executable can be selected with `PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH` instead of downloading Chromium.

```sh
npm ci --ignore-scripts
npx playwright install chromium
bash scripts/check.sh
```

The check uses its own Compose project on port 6419, runs the Java suite during the image build, compares the exact resolved Maven list, exercises the connector and checks the browser and API. The real EdgeDesk round trip is a separate opt-in step. The check does not deploy or publish anything.

## Scope and costs

This is a simulated first-response policy for two teams with fixed closure dates. The role and priority are the values available at snapshot time. A production system would need historical policy and role records, audited event completeness, service identity management and protected transport. No public SLA, customer commitment or pricing guarantee is implied. Local cloud cost was USD 0. Hosting the JVM would require separately approved compute. Running the demo needs no paid Cloudflare product.

[Decision record](docs/adr/001-calendar.md) · [Security](SECURITY.md) · [Contributing](CONTRIBUTING.md) · [AI assistance](docs/AI-ASSISTANCE.md). Original code and synthetic training fixtures use the [MIT license](LICENSE). The included [Geist](src/main/resources/static/fonts/geist.txt) and [IBM Plex Mono](src/main/resources/static/fonts/ibm-plex-mono.txt) assets retain their font licenses.
