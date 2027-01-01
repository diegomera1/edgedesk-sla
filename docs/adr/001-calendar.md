# ADR 001 · Calculate an auditable deadline from a bounded snapshot

**Accepted for local simulation.**

## Why a separate service

An EdgeDesk ticket carries messages with visibility and sender role. Subtracting timestamps alone would count non-working hours. The extension needs a reproducible result for a historical example even when the current time changes. A separate JVM implementation lets a reviewer test the clock without starting the Worker, writing another record or scheduling extra jobs.

The local [Spring Boot runtime](https://docs.spring.io/spring-boot/system-requirements.html) runs on Linux in a non-root container. [Java time zone rules](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/time/ZonedDateTime.html) resolve the beginning and end of each window on its own local date. The implementation does not reuse Friday’s UTC offset on Monday. The test oracle uses fixed UTC minutes and its own predicates. Production and oracle both rely on the JDK time-zone database.

## Policy first-reply.v1

| Queue | Zone | Staffed hours | Extra closures in 2026 |
| --- | --- | --- | --- |
| Kite | America/New_York | Mon–Fri 09:00–12:30, 13:30–17:00 | 16 March and 2 November |
| Tide | Europe/Madrid | Mon–Thu 08:30–14:00, 15:30–18:00. Friday morning only. | 30 March and 26 October |

The closure dates are synthetic. All weekends are closed. Urgent, high, normal and low tickets consume 30, 120, 240 and 480 minutes respectively. Intervals include the start and exclude the end. A budget that ends precisely at closing has the closing instant as its deadline. A new ticket at that instant waits until the next shift.

The first public agent or administrator reply at or after opening and at or before the supplied observation time stops measurement. Out-of-order or duplicate replies give the same minimum. Any reply at the deadline qualifies. One second after the deadline is late, even if the desk is now closed. Unanswered active tickets are overdue after that instant, due soon in the final 15 service minutes, otherwise waiting. Closed or resolved tickets without a qualifying reply are sent to manual review. No reply history is reconstructed.

The summary counts categories once. Used time can exceed the target. Remaining time is clamped to zero. The allotted windows show the full budget even after an early reply. A public response outside a staffed window can meet the deadline with zero service time used.

## Contract and tradeoffs

Only explicit UTC timestamps with whole seconds between 2020 and 2039 are accepted. Reject incomplete events, foreign ticket references, duplicate rows, unknown fields and history beyond 366 days. The service bounds work at 256 KiB, 200 tickets per batch and 100 activities per ticket. The actual byte ceiling may limit a batch before the row counts do. A generated deadline cannot search indefinitely. The current calendars and maximum budget fit in 21 days. An exhausted calendar would signal a policy configuration failure.

A snapshot is stateless and repeatable. It requires no idempotency store and sends no alerts. The caller must prove the data’s completeness. Without a historical role and priority log, later changes can reclassify the first reply. A queue-based event log and a versioned agreement would be preferable for binding service credits or long retention. No such action is allowed here.

[Jackson 3](https://docs.spring.io/spring-boot/reference/features/json.html) parses only the authenticated batch endpoint. Service identities select the allowed reference prefix. An authorized client can still fabricate data within its own namespace. The public example routes accept only a known team, clock and view. The [Thymeleaf template](https://www.thymeleaf.org/doc/tutorials/3.1/usingthymeleaf.html) never receives the submitted batches. The integration client verifies the test identities, scopes, ticket IDs and reply times against the separate local Worker.
