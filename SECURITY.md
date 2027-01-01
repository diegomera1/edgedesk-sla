# Security policy for EdgeDesk SLA

This repository is intended for source review and isolated demonstrations. Run it on loopback. Never expose the demo server or its sample accounts to the internet. Use only local, synthetic fixtures. Do not paste credentials or real records into issues, logs, screenshots or pull requests. Keep local settings and generated data out of Git.

## Trust boundary

The dashboard serves only the built-in training cases. Keep the container listener behind a loopback mapping. The integration path requires a distinct, randomly generated bearer value per synthetic team. Only the in-memory client uses those values. A missing key disables that scope. Nobody should expose a local key, send service traffic through public HTTP or paste real tickets into the API. The connector permits only the local training services and refuses foreign origins. It omits titles, attachments, customers, names and message bodies. The code limits payload size, row count and event history. The service trusts the authenticated caller to supply honest metadata. It does not verify a historical record against EdgeDesk or establish identity for a production tenant.

## Reporting

Report concerns privately to the repository owner through an established private channel. If GitHub private vulnerability reporting is available, use it. Include the affected commit, expected and observed behavior, and a minimal synthetic regression case. Do not test anyone else’s service. If credentials are ever disclosed, notify their owner privately and arrange revocation before any cleanup.

Only the current development branch is maintained. Review security advisories and rerun negative cases before any release.
