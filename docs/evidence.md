# Local verification

Recorded 1 January 2027 UTC in a temporary Linux ARM64 environment. No remote build or public deployment was made. The independently exported code revision was `9a2a51f`. The parent help desk remained at `eedfa6a`.

| Layer | Result |
| --- | --- |
| Build | JDK 25.0.5.1, Maven 3.10.3, Spring Boot 4.2.1. Strict compiler warnings and Spotless passed in Docker. The runtime reported UID 10001. |
| Java | 23 JUnit tests, no failures, errors or skips. Includes 7 service calendar tests, 9 domain tests and 7 actual HTTP tests on an ephemeral port. |
| Independent oracle | One Java test checks 400 fixed-seed start times and quotas against a separate minute-by-minute implementation, plus sum and ordering invariants. |
| Team isolation | One HTTP test issued 24 concurrent requests across both teams. The same numeric reference produced its own deadline under each policy. Wrong credentials returned 401 and mixed scopes returned 422. |
| Connector | 6 Python unit tests. Includes identifier filtering, field minimization, visibility, timestamps, session cleanup and foreign redirect handling. |
| Contract and browser | 7 Playwright tests using Chrome. All three API operations, the download, View selection, keyboard-only navigation, no-JavaScript navigation, five viewport widths and sampled axe rules passed. No human screen reader audit. |
| Installation from source | Extracted a Git archive into a clean directory, installed Node packages from the lock and ran `bash scripts/check.sh` on a separate port. The same 36 tests passed. Local package and container caches were available. |
| Advisory checks | No matches in OSV for the [70 resolved Maven coordinates](../results/resolved-maven.json) and 22 npm package/version pairs at the review. npm audit returned zero advisories. Build plugins, OS packages and unknown issues are outside that claim. |

## Integration with the real local Worker

The [stored output](../results/bridge.json) comes from a disposable EdgeDesk Worker with local D1 and its local OIDC test provider. Both synthetic admin sessions were closed. The connector compared ten first-reply results with the source, checked that planned seconds add up to the target, repeated the exact batches and verified both rejection paths. It issued no ticket updates.

- Kite Studio returned eight rows. Five were waiting, one met its deadline and two required review. Ticket 1048 had a first reply before the service window opened.
- Tide Works returned two waiting rows. Its ticket 1048 had no public reply.

The demo browser uses separately defined, fixed March 2026 examples. EdgeDesk fixture creation is relative to the seed clock, so a fresh run can give a different distribution. The sample is too small for forecasting or customer SLA comparisons.

## What failed along the way

A removed Jackson setting initially prevented the HTTP context from starting. Removing the unused flag and exercising the running API verified strict input handling through the dedicated parser. The queue summary initially displayed all-team risks even under a review filter. A browser regression test now requires the summary to describe the selected group.

## Reproduce

Follow the [build and integration instructions](../README.md). No API key from a commercial provider is required. The [recording](demo.mp4) shows the simulation at 1440 × 980 plus a caption area. The functional checks did not measure load capacity, production traffic, cloud routing or data retention.
